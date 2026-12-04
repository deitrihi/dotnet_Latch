# Latch — 자녀 PC 원격 관리

부모가 웹에서 자녀 Windows PC와 안드로이드 기기를 **잠그고**, **앱·사이트를 차단**하고, **네트워크 연결을 확인**하는 도구입니다.
서버는 NAS(Docker)에서, 에이전트는 자녀 PC에서 Windows 서비스로, 안드로이드에서는 앱으로 실행됩니다.

```
[부모 브라우저] ─HTTPS─▶ Nginx Proxy Manager ─▶ Latch.Server (NAS Docker :8085)
                                                    ▲ SignalR(WebSocket)
                                    자녀 PC: Latch.Agent (서비스) + Latch.LockUI (잠금 화면·트레이)
                                    자녀 폰: Latch 앱 (android/)
```

자녀 기기가 서버로 먼저 접속하므로 자녀 쪽 포트 개방은 필요 없습니다.

## 1. 서버 배포 (UGREEN NAS)

### 이미지 빌드

**권장: 배포 스크립트** — `deploy.config.example`을 `deploy.config`로 복사해 NAS 접속 정보를 채운 뒤
`deploy.bat`을 더블클릭(또는 Git Bash에서 `./deploy.sh`). 로컬 빌드 검증 → 소스 전송 → NAS에서
`docker compose up -d --build`까지 한 번에 합니다. SSH 키 인증과 배포 계정의 docker 그룹 권한이 필요합니다.

**A. NAS에서 직접** (SSH 접속 후, 저장소를 NAS에 복사한 폴더에서)
```sh
docker compose up -d --build
```

**B. PC에서 빌드 후 옮기기**
```sh
docker build --platform linux/amd64 -t latch-server:latest .
docker save latch-server:latest -o latch-server.tar
# NAS로 복사 후: docker load -i latch-server.tar && docker compose up -d
```

컨테이너는 `8085` 포트(HTTP)로 열립니다. 데이터(DB·키)는 `latch-data` 볼륨에 저장됩니다.

### Nginx Proxy Manager 설정
- Proxy Host 추가 → Forward: `http://<NAS-IP>:8085`
- **Websockets Support 켜기** (필수 — 에이전트 연결)
- SSL 탭: Let's Encrypt 인증서 발급, **Force SSL** 켜기

### 첫 접속
`https://<도메인>` 접속 → 부모 비밀번호 설정 → 로그인.

## 2. 자녀 PC 설치

### 게시 (개발 PC에서)
```powershell
.\scripts\publish-agent.ps1
```
`publish\agent` 폴더가 만들어집니다 (.NET 포함, 자녀 PC에 별도 설치 불필요).

### 설치 (자녀 PC)
1. 웹에서 **페어링 코드 발급** (10분 유효, 1회용)
2. `publish\agent` 폴더를 자녀 PC로 복사한 뒤 **`install-agent.bat` 더블클릭**
   - 관리자 권한 요청 → 서버 주소(Enter = 기본값) → 페어링 코드 입력
   - PowerShell 실행 정책·다운로드 파일 차단은 bat이 알아서 우회

PowerShell에서 직접 실행할 때는 (관리자 권한):
```powershell
powershell -ExecutionPolicy Bypass -File .\install-agent.ps1 -ServerUrl https://<도메인> -Code <페어링코드>
```
`C:\Program Files\Latch`에 설치되고 `LatchAgent` 서비스가 자동 시작됩니다.
업데이트는 새 게시 폴더에서 `-Code` 없이 다시 실행하면 됩니다.

### 제거
`uninstall-agent.bat` 더블클릭 → 관리자 권한 요청 **예** → `Y` 입력.
압축 푼 `Latch` 폴더나 `C:\Program Files\Latch` 어디서 실행해도 됩니다.

서비스 중지·삭제 → 잠금 화면 종료 → **방화벽 규칙·hosts 차단 정리** → `C:\Program Files\Latch`, `C:\ProgramData\Latch` 삭제 순으로 진행합니다.
폴더만 손으로 지우면 차단이 남으므로 반드시 이 파일로 제거하세요. 제거 후 웹에서도 **이 PC 삭제**를 누르세요.

## 2-1. 자녀 안드로이드 설치 (Android 8.0 이상)

### 빌드 (개발 PC에서)
```sh
cd android
./gradlew assembleRelease   # JAVA_HOME = Android Studio의 jbr
```
`android/app/build/outputs/apk/release/latch-agent-release.apk`가 만들어집니다. Play 스토어 배포가 아니라 APK 직접 설치입니다.

릴리스 서명 키는 `android/local.properties`(Git 제외)에서 읽습니다. 업데이트 APK는 **같은 키로 서명해야** 덮어 설치됩니다.
```properties
KEYSTORE_FILE=C\:\\Users\\<사용자>\\.android\\<키 파일>
KEYSTORE_PASSWORD=...
KEY_ALIAS=...
KEY_PASSWORD=...
```
키가 없으면 서명되지 않은 APK가 나오므로 그때는 `assembleDebug`를 쓰세요.

### 설치 (자녀 기기)
1. APK를 기기로 옮겨 설치 (출처를 알 수 없는 앱 설치 허용 필요)
   - **갤럭시**: 설정 → 보안 및 개인정보 보호 → **자동 차단**이 켜져 있으면 설치가 막힙니다. 잠시 끄고 설치하세요.
   - **Play 프로텍트** 경고가 뜨면 세부정보 → **그래도 설치**. 버튼이 없으면 Play 스토어 → 프로필 → Play 프로텍트 → 설정에서 앱 검사를 잠시 끕니다.
   - 아래 권한을 모두 켠 뒤 자동 차단과 Play 프로텍트를 다시 켜세요. 설치된 앱은 지워지지 않습니다.
2. Latch 앱 실행 → 서버 주소 확인 → 웹에서 발급한 **페어링 코드** 입력 → 연결
3. 화면의 항목을 모두 **켜기**
   - **접근성 서비스**: 앱 차단·잠금. Android 13+에서 회색으로 막혀 있으면 설정 → 앱 → Latch → ⋮ → **제한된 설정 허용** 후 다시 켭니다.
   - **VPN**: 사이트 차단·접속 기록. 실제 인터넷 트래픽은 거치지 않고 DNS 조회만 거칩니다.
   - 접근성과 VPN은 켜기 전에 수집 정보 안내가 뜹니다. **동의**를 눌러야 설정으로 넘어갑니다.
   - **알림**, **배터리 최적화 제외**
4. 권장: 설정 → 네트워크 → VPN → Latch → **상시 VPN**과 **VPN 없는 연결 차단** 켜기

### 제거
일반 앱처럼 삭제합니다. 앱을 지우면 차단도 모두 풀립니다. 웹에서도 **이 기기 삭제**를 누르세요.

### PC와 다른 점
| 기능 | 안드로이드 동작 |
|---|---|
| 잠그기 | 전체화면 오버레이. **전화 앱·통화 화면은 잠금 중에도 사용 가능** |
| 앱 차단 | 패키지명(`com.discord`) 입력. 인터넷만이 아니라 **실행 자체를 막고** 홈으로 보냄 |
| 사이트 차단 | **하위 도메인까지 자동 차단** (`youtube.com` → `m.youtube.com` 포함) |
| 네트워크 연결 | 최근 5분간 **조회한 도메인과 허용/차단 결과**. 어떤 앱이 조회했는지는 알 수 없음 |

### 안드로이드 한계
- 자녀가 설정에서 **접근성·VPN을 끄거나 앱을 삭제하면 관리가 멈춥니다.** (Play 정책상 기기 관리자 삭제 방지는 쓰지 않음) 부모용 설정 잠금(예: 디지털 웰빙/Family Link의 설정 제한)과 함께 쓰세요.
- **비공개 DNS(엄격 모드)**, 다른 VPN 앱, 브라우저 자체 보안 DNS를 쓰면 사이트 차단이 우회될 수 있습니다.
- 방금 접속한 사이트는 기기의 DNS 캐시 때문에 차단이 몇 분 늦게 적용될 수 있습니다.

## 3. 사용

| 기능 | 동작 |
|---|---|
| 잠그기 | 전체화면 잠금 + 키보드·마우스 차단. 메시지 표시 가능 |
| 앱 차단 | `Discord.exe`처럼 이름 또는 전체 경로. 해당 앱의 인터넷 연결을 방화벽으로 차단 |
| 사이트 차단 | `youtube.com` 형태. `www.` 자동 포함 |
| 네트워크 연결 | 15초마다 갱신되는 프로세스별 외부 연결 목록 |

## 꼭 알아둘 점

- **자녀 계정은 표준 사용자**여야 합니다. 관리자 계정이면 서비스를 끌 수 있습니다.
- **관리자 계정 세션은 잠기지 않습니다.** 서버나 인터넷 장애로 원격 해제가 안 될 때 부모 계정으로 로그인하면 사용할 수 있습니다.
- 인터넷이 끊겨도 **마지막 정책이 유지**됩니다.
- 자녀 PC에는 트레이 아이콘으로 **관리 중임이 표시**됩니다.
- **Ctrl+Alt+Del**은 Windows가 막을 수 없습니다. 작업 관리자로 잠금 화면을 끄면 3초 안에 다시 뜹니다.
- 사이트 차단은 hosts 파일 방식이라 **브라우저 보안 DNS(DoH)·VPN·IP 직접 접속**으로 우회될 수 있고, 하위 도메인(`m.youtube.com` 등)은 따로 추가해야 합니다.
- 앱 차단은 **인터넷 연결만** 막습니다 (앱 실행 자체는 가능).

## 개발

```sh
dotnet build Latch.slnx
dotnet test tests/Latch.Tests
dotnet run --project src/Latch.Server   # http://localhost:5xxx, 데이터는 src/Latch.Server/data
```

| 프로젝트 | 역할 |
|---|---|
| `Latch.Shared` | 서버·에이전트 공통 메시지 계약 |
| `Latch.Server` | 웹 UI, 인증, SignalR 허브 (net10.0, Linux 컨테이너) |
| `Latch.Agent` | Windows 서비스: 방화벽·hosts·연결 감시·LockUI 관리 |
| `Latch.LockUI` | 잠금 화면·트레이 아이콘 (사용자 세션) |
| `Latch.Tests` | 단위·통합 테스트 |
| `android/` | 안드로이드 에이전트 앱 (Kotlin, Gradle). 테스트: `./gradlew testDebugUnitTest` |
