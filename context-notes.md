# Context Notes

## 2026-11-19 — 요구사항 확정
- 용도: **자녀 PC 관리**. 대상 1~2대. 서버는 **클라우드/외부**.
- MVP: 입력 차단(잠금 화면), 앱/도메인별 차단, 네트워크 감시. (네트워크 전체 차단은 MVP 선택에서 빠짐 — 앱별 차단으로 대체 가능)

## 결정과 이유
- **에이전트가 서버로 아웃바운드 연결(SignalR)** — 클라우드 서버에서 가정 내 PC로 직접 접속하려면 포트포워딩이 필요하므로 역방향 구조 채택.
- **서비스 + 사용자 세션 UI 분리** — Windows 서비스(Session 0)는 사용자 화면에 창을 띄울 수 없음.
- **입력 차단은 `BlockInput` 대신 저수준 훅 + 잠금 창** — `BlockInput`은 호출 스레드 종료 시 풀리고 Ctrl+Alt+Del로 해제되며 안내 화면을 보여줄 수 없음.
- **도메인 차단은 hosts 파일로 시작** — 구현이 단순. DoH 우회 한계는 plan.md에 명시, 필요 시 WFP로 강화.
- **투명성 유지** — 자녀가 관리 중임을 알 수 있게 트레이 아이콘·안내 표시. 은닉 기능은 만들지 않음.
- **.NET 10** — 설치된 SDK 중 최신 LTS.

## 2026-11-19 — 호스팅 변경: 클라우드 → NAS Docker
- 사용자 NAS: UGREEN DXP2800 (Intel N100, x64). Docker와 다른 웹 서비스가 이미 운영 중.
- 서버는 ASP.NET Core 유지 — Linux 컨테이너 공식 지원, 메모리 부담 적음, `Latch.Shared`를 에이전트와 공유 가능.
- 외부 접속은 기존 웹 서비스와 같은 리버스 프록시 사용. TLS는 프록시가 처리하고 컨테이너는 HTTP만 연다.
- 리버스 프록시: **nginx-proxy 컨테이너(nas.conf 직접 편집)**. 프록시 호스트에서 "Websockets Support" 켜야 함.

## 2026-11-19 — 구현 착수
- Agent/Tests는 `net10.0-windows` (방화벽 COM, P/Invoke 사용). Shared/Server는 `net10.0` (Docker Linux).

## 2026-11-19 — 서버 구현
- NuGet 최신이 .NET 11용(11.0.0)이라 **10.0.15로 고정**.
- `Microsoft.Extensions.Identity.Core`는 ASP.NET Core 공유 프레임워크에 이미 포함 → 패키지 없이 `PasswordHasher` 사용.
- DB 스키마는 `EnsureCreated` (마이그레이션 없음). 스키마 변경이 생기면 EF 마이그레이션으로 전환할 것.
- 디바이스 토큰은 SHA-256 해시만 저장. 페어링 코드는 8자·10분·1회용.
- 로그인/초기설정/페어링에 **전역 10회/분** 레이트리밋 (부모 1명 기준이라 IP별 분리 안 함).
- 연결 목록은 디바이스당 **최신 스냅샷 1개만** 저장 (이력 없음).
- 시간 표시는 Asia/Seoul 고정.

## 2026-11-19 — 에이전트 구현
- **토큰 보호는 DPAPI 대신 폴더 ACL** (`%ProgramData%\Latch` = SYSTEM·Administrators 전용). LocalMachine DPAPI는 같은 PC의 아무 프로세스나 복호화 가능해서 실질 보호가 안 됨.
- LockUI와의 통신은 `%ProgramData%\Latch\ui\state.json` 파일 (Users 읽기 전용). IPC 서버 없이 단순·견고하게.
- 서버 재연결은 SignalR 자동 재연결 대신 **직접 루프 + 지수 백오프(3→60초)**. 첫 연결 실패도 같은 경로로 처리.
- 앱 차단: 이름 항목은 실행 중 프로세스 경로를 10초마다 찾아 규칙 추가. 이미 만든 규칙(같은 파일명)은 목록에서 빠질 때까지 유지 → 방화벽 자체가 영속 저장소 역할.
- hosts는 `0.0.0.0`과 `::` 둘 다 기록, `www.` 변형 자동 포함. 하위 도메인(m.youtube.com 등)은 직접 추가해야 함.
- 연결 감시는 Established/SynSent + 비루프백만, 최대 500건.

## 2026-11-19 — LockUI 구현
- **관리자 계정 세션은 잠그지 않음** (부모 비상 해제 경로). 서버·인터넷이 죽은 상태로 잠기면 웹 해제가 불가하므로. 자녀 계정은 표준 사용자 전제. UAC 제한 토큰도 관리자로 판별(TokenElevationType=Limited).
- 상태 파일 읽기 오류 시 **이전 상태 유지** — 일시적 오류로 잠금이 풀리지 않게. 파일이 없으면 해제.
- LockUI는 잠금이 아닐 때도 트레이로 상주 → 투명성 + 잠금 전환 지연 최소화.
- 실기 잠금 테스트는 개발 PC에서 하지 않음 (입력이 실제로 막힘). 통합 테스트 단계에서 표준 계정으로 확인.

## 2026-11-19 — 배포 구성과 통합 확인
- Docker 데이터는 **명명된 볼륨** 기본. 컨테이너가 비루트(uid 1654)라 NAS 폴더 바인드 시 소유권 문제가 생기기 쉬워서.
- 포트 8085 (NAS의 다른 서비스와 충돌 회피용 임의 값).
- 시간대: 컨테이너에 tzdata가 없어도 되도록 KST 고정 오프셋으로 대체.
- 에이전트 게시는 Agent·LockUI를 **self-contained win-x64**로 한 폴더에 (약 120MB). 자녀 PC에 .NET 설치 불필요.
- 설치 위치 `C:\Program Files\Latch` (표준 사용자 쓰기 불가 → 실행 파일 교체 방지). 서비스 실패 시 5초 후 자동 재시작.
- .ps1은 Windows PowerShell 5.1 한글 깨짐 방지로 **UTF-8 BOM** 저장.
- 개발 PC 통합 확인: 페어링 → 온라인 → 연결 44건 보고 → 잠금 v1/해제 v2 push 확인. hosts 무변경 확인 후 reset·데이터 삭제로 정리.
- 이 과정에서 버그 발견·수정: 빈 정책에서도 hosts를 재작성하던 문제.
- Docker 이미지 검증: 비루트(app) 실행, /data 쓰기, tzdata 존재, X-Forwarded-Proto 반영, 재시작 후 DB·로그인 쿠키 유지 확인.
- DataProtection "unencrypted key" 경고는 수용 — 키가 컨테이너 전용 볼륨에만 있음.

## 2026-11-19 — 배포 스크립트
- `C:\dev\dho\dbsql`의 deploy.bat/deploy.sh 패턴을 따름 (Git Bash 런처 + SSH 키 인증 + NAS에서 빌드).
- SSH 위 rsync는 UGREEN에서 "invalid path" 문제가 있어 제외. rsync 데몬 → 없으면 tar. 현재 Git Bash에는 rsync가 없어 tar 사용.
- NAS `/volume1/docker/latch`에 UGOS가 만든 root 소유 `docker-compose.yaml`이 있어, compose가 `.yml`보다 우선 읽음 → 스크립트에서 `-f docker-compose.yml` 명시.
- `deploy.config`(rsync 비밀번호 포함)는 git 제외. 실제 값은 dbsql 설정에서 경로만 latch로 바꿔 복사.

## 2026-11-19 — 설치 패키지 웹 다운로드
- 패키지는 **서버 Docker 빌드에서 함께 생성** (Linux에서 `EnableWindowsTargeting=true`로 win-x64 교차 빌드). 서버와 에이전트 버전이 항상 일치하고 deploy.bat 한 번으로 끝남. NAS에서 교차 빌드 경고·오류 없음 확인.
- zip 구조: `Latch\` 폴더 아래 exe·dll + install-agent.bat/ps1 + uninstall-agent.ps1.
- 다운로드는 **부모 로그인 필요** — 공개할 이유 없음. 자녀 PC 설정 시 어차피 로그인해서 페어링 코드를 받음.
- 패키지는 wwwroot(공개 정적 파일) 밖 `/app/downloads`에 둠. 경로는 `Latch:AgentPackagePath`로 변경 가능(테스트용).
- 서명 없는 bat/exe라 다운로드 후 보안 경고가 뜸 → 화면 안내에 "실행" 클릭 명시. 압축을 풀지 않고 zip 안에서 실행하면 실패하므로 안내에 포함.

## 2026-11-19 — 버그: 목록 화면 잠그기 무반응
- 원인: `value="@(!d.Locked)"`처럼 bool을 속성에 넣으면 Razor가 boolean 속성으로 처리 → true면 `value="value"`, false면 속성 제거. 서버가 "value"를 bool로 못 읽어 false로 처리.
- 수정: 문자열 `"true"/"false"`로 출력. **Razor 속성에 bool을 직접 넣지 말 것.**

## 2026-11-28 — 다중 계정 지원

- `/Register` 페이지 신규 추가 (자유 가입, 아이디 2~32자 + 비밀번호 8자 이상). `/Setup`은 하위 호환용 리다이렉트만 남김.
- `AdminAccount`에 `Username` 추가, `Device`·`PairingCode`에 `AccountId` FK 추가.
- 기존 NAS DB 호환: `EnsureCreated` 유지 + `ALTER TABLE ADD COLUMN ... DEFAULT` 로 없는 컬럼만 추가 (기존 계정 Username=`admin`, 기존 디바이스 AccountId=`1`). 이미 있는 컬럼은 예외를 무시.
- `LoginModel` 클레임에 `ClaimTypes.NameIdentifier = account.Id` 추가. 이전 쿠키는 무효화됨 — NAS 재배포 후 재로그인 필요.
- `DeviceService.UpdatePolicyAsync`에 `accountId` 파라미터 추가 → 다른 계정 디바이스 수정 불가.
- 테스트 헬퍼: `SeedAccountAsync`(DB 직접 삽입)·`LoginOnlyAsync`로 레이트리밋 소진 없이 다중 계정 준비.

## 2026-11-20 — 제거 프로그램 (uninstall-agent.bat)
- 설치 시 스크립트도 `C:\Program Files\Latch`에 복사되므로 **설치 폴더 안에서 실행되는 경우**를 기본으로 설계.
  - ps1: 시작 시 `Set-Location $env:TEMP` (작업 위치가 설치 폴더면 삭제 실패). 남은 폴더는 경고로 표시 (이전엔 SilentlyContinue로 조용히 실패).
  - bat: ps1을 `%TEMP%`에 복사해 실행. cmd는 bat을 한 줄씩 읽으므로 나머지 명령을 **한 괄호 블록**으로 묶음.
  - 마지막은 `exit /b`가 아닌 `exit` — `exit /b`는 지워진 폴더로 돌아가며 "지정된 경로를 찾을 수 없습니다"를 출력 (stderr 분리로 확인). `setlocal`은 원인이 아니었음.
- 실수 방지로 Y/N 확인.
- 2026-11-19 브랜치에는 PR #2가 열려 있어 섞이지 않도록 `2026-11-20` 브랜치에서 작업.

## 2026-11-29 — 버그: 이전 로그인 쿠키로 메인/상세 페이지 500
- NAS 로그: `Int32.Parse(null)` at `IndexModel.get_AccountId()`. 다중 계정 도입 전 쿠키(NameIdentifier 없음)가 14일 슬라이딩 만료로 계속 유효했음. 11-28 노트의 "이전 쿠키는 무효화됨"은 사실이 아니었다.
- 수정: 쿠키 `OnValidatePrincipal`에서 NameIdentifier 또는 `level` 클레임이 없으면 `RejectPrincipal` + SignOut → 로그인 화면으로 이동. 페이지별 방어 코드 대신 한 곳에서 처리.
- `level` 없는 쿠키(레벨 도입 전 발급)도 거부 — 그대로 두면 admin이 일반 사용자(1)로 보이기 때문.
- **앞으로 로그인 클레임을 추가하면 이 검증에도 반영할 것.**

## 2026-12-04 — Android 에이전트 착수
- 사용자 선택: **Kotlin 네이티브 / 일반 앱 + 권한 / 4개 기능 전부**.
- SignalR은 Microsoft Java 클라이언트(`com.microsoft.signalr`) 사용 — 서버 허브·토큰 인증을 그대로 재사용.
- 디바이스에 `Platform` 구분 추가. 이유: 앱 차단 정규화가 `.exe`만 허용해서 패키지명이 버려짐. 화면 문구도 달라야 함.
- 앱 차단은 PC(인터넷만 차단)와 달리 **실행 차단**. 안드로이드에선 앱별 네트워크 차단에 전체 VPN 터널이 필요해 더 무겁고, 부모 입장에서도 실행 차단이 기대 동작에 가까움.
- 사이트 차단은 VPN에 가짜 DNS 서버 IP 하나만 라우팅 → DNS 패킷만 앱으로 들어옴. 일반 트래픽은 VPN을 타지 않아 배터리·속도 영향 최소.
- 네트워크 감시는 DNS 조회 기록으로 대체 — 안드로이드 10부터 `/proc/net/tcp` 접근 불가, 전체 트래픽 VPN(tun2socks) 없이는 앱별 연결을 알 수 없음. 기존 `ConnectionInfo` 계약에 담아 서버 변경 없이 표시 (ProcessName="DNS", RemoteAddress=도메인, State=허용/차단).
- 잠금은 SYSTEM_ALERT_WINDOW 대신 **접근성 오버레이** — 권한 하나 줄고, 상태바 위까지 덮음.
- 패키지명 검증에서 `Discord.exe`는 문법상 유효한 패키지명이라 통과됨 → `.exe`로 끝나면 거부 (PC 항목 오입력 방지).
- **앱 안에 "관리 해제" 버튼을 두지 않음** — 자녀가 누를 수 있으면 우회 수단이 됨. 제거는 기기 관리자 해제 → 앱 삭제. 앱 삭제 시 VPN·접근성이 같이 사라져 PC(hosts·방화벽)와 달리 잔여 차단이 없음.
- 잠금 중에도 **기본 전화 앱·통화 화면에서는 오버레이를 내림** — 부모 전화를 받을 수 있어야 함. 홈으로 나가면 다시 덮음.
- 잠금 오버레이 사용 중 앱 차단은 생략 (어차피 가려짐). 알림창은 systemui 이벤트 때 닫음.
- FGS `specialUse`는 Android 14+에서만 타입 전달 — 13 이하에 넘기면 매니페스트 타입 불일치 예외 가능.
- `local.properties`는 `C\:/...` 형식 (역슬래시를 쓰면 lint PropertyEscape 오류). git 제외.
- 에뮬레이터 확인 결과: 페어링·SignalR 연결·정책 push 정상, `m.youtube.com`/`naver.com` 차단·`google.com` 허용, Chrome 실행 시 홈으로 복귀, 잠금 오버레이가 홈·뒤로 키에도 유지, 해제 시 제거, 웹에 DNS 기록 17건 표시.
- 이미 조회한 도메인(`youtube.com`)은 시스템 DNS 캐시 때문에 즉시 차단되지 않음 → README 한계에 명시. 캐시 만료(TTL) 후 차단됨.
- 테스트 중 curl(Git Bash)이 한글 폼 값을 CP949로 보내 메시지가 깨졌음 — 앱·서버 문제 아님 (UTF-8로 보내면 정상).
- `android/`는 서버 이미지와 무관 → `.dockerignore`·deploy.sh 전송 제외에 추가.

## 2026-12-04 — Play 내부 테스트 준비
- 갤럭시 설치 차단 원인은 삼성 자동 차단·Play 프로텍트 → 코드로 해결 불가, README 안내. 릴리스 서명은 Rummitimer 키 재사용 (local.properties, 키 없으면 서명 생략).
- 배포는 **내부 테스트 트랙**. 정책은 모든 트랙에 동일하게 적용되므로 정책 항목은 미리 반영.
- 패키지명 `dev.deitrihi.latch` → `com.deitrihi.latch` (사용자 결정, Play 업로드 후 변경 불가).
- **기기 관리자 삭제 방지 제거** — Play 악성코드 정책 "기기 관리자로 삭제 차단 금지". 이제 자녀가 앱을 지울 수 있음 → 서버에서 오프라인으로 보임. 대안(접근성으로 설정 화면 차단)은 정책상 부모 허용 시 가능하나 미구현.
- 접근성·VPN을 켜기 전 **고지·동의 대화상자**. 거부 시 설정으로 가지 않고 안내 토스트. 서버로 보내는 건 DNS 기록뿐이고 앱 이름은 기기 안에서만 씀 → 문구에 그대로 명시.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`는 Lint가 Play 정책 위반으로 경고 → 권한 제거, 설정 목록 화면(ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)으로 안내.
- 에뮬레이터 확인: 고지 대화상자 표시, 거부→토스트·화면 유지, 동의→접근성 설정/VPN 확인창, 배터리→설정 목록.
