# CHANGELOG

## 2026-12-04 | 8b10e75

- src/Latch.Server/Pages/Privacy.cshtml — 개인정보처리방침 공개 페이지 신규 (/Privacy, Play 등록용)
- src/Latch.Server/Program.cs — /Privacy 로그인 없이 허용
- tests/Latch.Tests/ServerTests.cs — /Privacy 비로그인 접근 테스트

## 2026-12-04 | aeda96f

- android/ — 패키지명 dev.deitrihi.latch → com.deitrihi.latch (applicationId·namespace·소스 경로)
- android/ — 기기 관리자 삭제 방지 제거 (AdminReceiver·device_admin.xml·권한 항목, Play 악성코드 정책)
- android/MainActivity.kt, strings.xml — 접근성·VPN 켜기 전 데이터 고지·동의 대화상자, 배터리 안내 줄 분리
- src/Latch.Server/Pages/Device.cshtml — 안드로이드 삭제 안내에서 기기 관리자 해제 단계 제거
- README.md — 기기 관리자 항목 제거, 동의 안내·삭제 방법·한계 갱신
- plan.md, checklist.md, context-notes.md — Play 내부 테스트 준비 결정 기록

## 2026-12-04 | 3d2b701

- android/AndroidManifest.xml — Play 감시 앱 정책용 isMonitoringTool=child_monitoring 표시 추가, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 권한 제거
- android/MainActivity.kt — 배터리 최적화 제외를 직접 요청 대신 설정 목록 화면으로 안내 (Play 정책)

## 2026-12-04 | 82e2c2b

- android/app/build.gradle.kts — local.properties의 키로 릴리스 APK 서명 (키 없으면 서명 생략)
- README.md — 릴리스 빌드·서명 키 설정, 갤럭시 자동 차단·Play 프로텍트 설치 안내 추가

## 2026-12-04 | 5e04f96

- android/ — Kotlin 안드로이드 에이전트 앱 신규 (페어링, SignalR 연결, 접근성 앱 차단·잠금 오버레이, DNS VPN 사이트 차단·조회 기록, 기기 관리자, 부팅 자동 시작, 단위 테스트)
- src/Latch.Server/Pages/Device.cshtml — 안드로이드 기기 삭제 안내를 실제 제거 절차로 수정
- README.md — 안드로이드 설치·제거·PC와 다른 점·한계 안내 추가
- .dockerignore, deploy.sh — android/ 폴더를 Docker 컨텍스트와 NAS 전송에서 제외
- .gitattributes — gradlew LF 고정
- checklist.md, context-notes.md — Android 진행 상황·결정 기록

## 2026-12-04 | 7947ea4

- src/Latch.Shared/Contracts.cs — PairRequest에 Platform(기본 windows) 추가, DevicePlatform 상수·정규화 추가
- src/Latch.Shared/PolicyRules.cs — 안드로이드 패키지명 정규화(NormalizeAndroidPackage)와 플랫폼별 AppNormalizer 추가
- src/Latch.Server/Data/LatchDb.cs, Program.cs — Devices.Platform 컬럼 추가 (기존 행은 DEFAULT 'windows')
- src/Latch.Server/Services/DeviceService.cs — 페어링 시 Platform 저장, 안드로이드 기본 이름 "자녀 폰"
- src/Latch.Server/Pages/Device.cshtml(.cs) — 플랫폼별 앱 항목 검증과 안내 문구, 안드로이드는 DNS 기록 표로 표시
- src/Latch.Server/Pages/Index.cshtml — 기기 종류 표시, 안드로이드 추가 안내
- tests/Latch.Tests — 패키지명·플랫폼 정규화, 안드로이드 페어링·목록 저장 테스트 추가
- plan.md, checklist.md, context-notes.md — Android 에이전트 계획 추가

## 2026-11-29 | a258869

- src/Latch.Server/Program.cs — 계정 ID·level 클레임 없는 이전 로그인 쿠키를 거부해 재로그인 유도 (Index/Device 500 에러 수정)
- tests/Latch.Tests/ServerTests.cs — OldCookieWithoutAccountClaims_RedirectsToLogin 테스트 추가

## 2026-11-28 | dd4613d

- src/Latch.Server/Data/LatchDb.cs — AdminAccount에 Level 필드 추가 (0=admin 권한체크 없음, 1=일반 사용자 기본값)
- src/Latch.Server/Program.cs — ApplySchemaUpdates에 Level 컬럼 추가 (기존 admin 계정은 DEFAULT 0)
- src/Latch.Server/Pages/Login.cshtml.cs — 로그인 클레임에 level 추가
- src/Latch.Server/Services/DeviceService.cs — GetDevicesAsync·UpdatePolicyAsync accountId를 int?로 변경 (null이면 소유자 체크 없음)
- src/Latch.Server/Pages/Index.cshtml.cs — Level 0 계정은 모든 디바이스 조회
- src/Latch.Server/Pages/Device.cshtml.cs — Level 0 계정은 소유자 체크 우회
- tests/Latch.Tests/ServerTests.cs — SeedAccountAsync level 파라미터 추가, Admin_Level0_CanAccessOtherAccountDevice 테스트 추가

## 2026-11-28 | 4a7ab84

- src/Latch.Server/Program.cs — ApplySchemaUpdates에서 NOT NULL 제거 (SQLite ALTER TABLE 호환성 버그 수정)

## 2026-11-28 | 5e357ec

- checklist.md — 실기 테스트·다운로드 설치 확인 완료 표시
- src/Latch.Server/Data/LatchDb.cs — AdminAccount에 Username 추가, Device·PairingCode에 AccountId FK 추가
- src/Latch.Server/Services/DeviceService.cs — CreatePairingCodeAsync·UpdatePolicyAsync에 accountId 파라미터 추가, GetDevicesAsync 신규
- src/Latch.Server/Program.cs — ApplySchemaUpdates(기존 DB 컬럼 추가), /Register 익명 허용
- src/Latch.Server/Pages/Login.cshtml(.cs) — 아이디 필드 추가, 클레임에 계정 ID 포함
- src/Latch.Server/Pages/Register.cshtml(.cs) — 신규: 자유 가입 페이지
- src/Latch.Server/Pages/Setup.cshtml(.cs) — /Register로 리다이렉트 (하위 호환)
- src/Latch.Server/Pages/Index.cshtml.cs — 로그인 계정의 PC만 조회
- src/Latch.Server/Pages/Device.cshtml.cs — 소유자 확인 추가
- src/Latch.Server/Pages/Shared/_Layout.cshtml — 헤더에 로그인 아이디 표시
- tests/Latch.Tests/ServerTests.cs — 계정 분리 테스트 추가, SeedAccountAsync·LoginOnlyAsync 헬퍼 도입

## 2026-11-20 | 17fef1f

- scripts/uninstall-agent.bat — 더블클릭 제거: 관리자 상승, Y/N 확인, 임시 복사본으로 uninstall-agent.ps1 실행 (설치 폴더 안에서도 동작)
- scripts/uninstall-agent.ps1 — 작업 위치를 TEMP로 옮겨 설치 폴더 삭제 실패 방지, 남은 폴더 경고
- Dockerfile, scripts/publish-agent.ps1 — 패키지에 uninstall-agent.bat 포함
- README.md, src/Latch.Server/Pages/Device.cshtml — 제거 방법 안내
- context-notes.md, claude_logs — 결정 기록

## 2026-11-19 | e0d1b06

- src/Latch.Server/Pages/Index.cshtml — 목록의 잠그기 버튼이 locked=value를 보내던 버그 수정 (Razor boolean 속성 처리)
- tests/Latch.Tests/ServerTests.cs — 목록 화면 잠금·해제 버튼 회귀 테스트
- context-notes.md, claude_logs — 원인 기록

## 2026-11-19 | dcfc734

- claude_logs/자녀-PC-관리-설계.md — 설치 패키지·배포·push 기록 추가

## 2026-11-19 | 9c723e2

- scripts/install-agent.bat, deploy.bat — 줄바꿈을 CRLF로 변환 (LF 전용 bat 파싱 오류 방지)
- .gitattributes — .bat CRLF 고정

## 2026-11-19 | 73c424c

- Dockerfile — 이미지 빌드 시 Agent+LockUI(win-x64)와 설치 스크립트를 latch-agent-win-x64.zip으로 묶어 /app/downloads에 포함
- src/Latch.Server/Services/AgentPackage.cs — 설치 패키지 위치·정보 제공
- src/Latch.Server/Program.cs — /download/agent 다운로드 엔드포인트 (로그인 필요)
- src/Latch.Server/Pages/Index.cshtml(.cs), wwwroot/site.css — PC 추가 카드에 다운로드 버튼과 설치 순서 안내
- tests/Latch.Tests/ServerTests.cs — 다운로드 로그인 요구·패키지 제공 테스트, 로그인 헬퍼
- checklist.md, context-notes.md — 배포 패키지 결정 기록

## 2026-11-19 | c175501

- checklist.md — 자녀 PC 설치·WebSocket 실연결 확인 표시

## 2026-11-19 | 21b2550

- scripts/install-agent.bat — 관리자 권한 상승·실행 정책 우회·파일 차단 해제 후 서버 주소/코드를 물어 install-agent.ps1 실행
- scripts/publish-agent.ps1 — 게시 폴더에 install-agent.bat 포함
- README.md — bat 더블클릭 설치 방법으로 안내 변경

## 2026-11-19 | bea4e38

- checklist.md — nginx·DNS·HTTPS 외부 접속 확인 표시
- context-notes.md — 리버스 프록시가 NPM이 아닌 nginx-proxy 컨테이너임을 정정

## 2026-11-19 | 6db63db

- checklist.md — NAS 배포 완료 표시

## 2026-11-19 | f4f9269

- deploy.sh — 로컬 빌드 검증 → NAS 전송(rsync 데몬 또는 tar) → docker compose 빌드·기동 배포 스크립트
- deploy.bat — Git Bash로 deploy.sh를 실행하는 더블클릭 런처
- deploy.config.example — NAS 접속 정보 템플릿
- .gitignore — deploy.config 제외
- .gitattributes — .sh 파일 LF 고정
- README.md — 배포 스크립트 사용법 추가
- context-notes.md — 배포 스크립트 결정 기록

## 2026-11-19 | 3e221f8

- src/Latch.Server/Pages/Login.cshtml.cs — 정렬 없는 FirstOrDefault EF 경고 제거
- checklist.md, context-notes.md — Docker 이미지 검증 결과 기록

## 2026-11-19 | 92205fb

- Dockerfile, .dockerignore, docker-compose.yml — NAS용 서버 이미지 (linux/amd64, 비루트, /data 볼륨, 8085 포트)
- src/Latch.Server/Pages/Index.cshtml.cs — tzdata 없는 환경에서도 KST 표시되도록 대체 처리
- scripts/publish-agent.ps1 — Agent+LockUI self-contained 단일 폴더 게시
- scripts/install-agent.ps1, uninstall-agent.ps1 — 서비스 설치·페어링·자동 재시작 설정, 정리 후 제거
- README.md — 배포·설치·사용·한계 안내
- checklist.md, context-notes.md — 5단계 진행 및 결정 기록

## 2026-11-19 | 7eca0ef

- src/Latch.Agent/Enforcement/HostsFile.cs — 차단 목록이 비고 관리 구역이 없으면 hosts 파일을 건드리지 않도록 수정
- src/Latch.Agent/Commands.cs — pair 시 서버 연결 실패를 예외 대신 메시지로 안내
- src/Latch.Server/Pages/Device.cshtml — 하위 도메인은 따로 추가해야 한다는 안내 추가
- tests/Latch.Tests/AgentTests.cs — hosts 무변경 테스트 추가

## 2026-11-19 | 6d65a25

- src/Latch.LockUI/Program.cs — 세션당 단일 실행 트레이 앱 진입점
- src/Latch.LockUI/TrayContext.cs — 관리 중 트레이 표시, 상태 파일 감시로 잠금 화면 전환
- src/Latch.LockUI/LockForm.cs — 모니터별 전체화면 잠금 창 (사용자 닫기 차단)
- src/Latch.LockUI/InputBlocker.cs — 저수준 키보드·마우스 훅으로 입력 차단
- src/Latch.LockUI/UserCheck.cs — 관리자 계정 판별 (비상 해제용으로 잠금 제외)
- src/Latch.LockUI/Form1* — 템플릿 폼 제거
- checklist.md, context-notes.md — 4단계 완료 및 결정 기록

## 2026-11-19 | 6a02bda

- src/Latch.Shared/LocalUiState.cs — 에이전트↔LockUI 로컬 잠금 상태 파일 계약
- src/Latch.Agent/AgentStore.cs — 권한 제한된 ProgramData에 설정·정책·UI 상태 저장
- src/Latch.Agent/Enforcement/HostsFile.cs — hosts 관리 구역으로 도메인 차단 + DNS 캐시 비우기
- src/Latch.Agent/Enforcement/FirewallBlocker.cs — 방화벽 COM API로 앱 아웃바운드 차단 규칙 동기화
- src/Latch.Agent/Enforcement/LockUiLauncher.cs — 활성 사용자 세션에 LockUI 실행·감시
- src/Latch.Agent/Monitoring/TcpConnections.cs — 프로세스별 외부 TCP 연결 수집
- src/Latch.Agent/PolicyEnforcer.cs, AgentWorker.cs — 정책 적용, 서버 연결 유지·재시도, 주기 보고
- src/Latch.Agent/Commands.cs, Program.cs — pair/reset 명령, Windows 서비스 호스트
- tests/Latch.Tests/AgentTests.cs — hosts·방화벽 대상 계산·TCP 파싱 테스트
- checklist.md, context-notes.md — 3단계 진행 및 결정 기록

## 2026-11-19 | bc5b123

- src/Latch.Server/Data/LatchDb.cs — 부모 계정·디바이스·페어링 코드 SQLite 모델
- src/Latch.Server/Services/* — 페어링·토큰 해시·정책 push 서비스, 디바이스 토큰 인증 핸들러, 온라인 추적
- src/Latch.Server/Hubs/DeviceHub.cs — 에이전트용 SignalR 허브 (정책 조회, 연결 보고)
- src/Latch.Server/Program.cs — DB·인증·레이트리밋·ForwardedHeaders·허브 구성
- src/Latch.Server/Pages/* — 초기 설정, 로그인, 디바이스 목록·잠금·차단 목록·연결 조회 화면
- src/Latch.Server/wwwroot/site.css — 모바일 우선 스타일
- src/Latch.Agent/Latch.Agent.csproj — SignalR 클라이언트·WindowsServices 패키지 추가, Hosting 10.0.15
- tests/Latch.Tests/ServerTests.cs — 페어링·허브 인증·정책 push·로그인 요구 통합 테스트
- checklist.md — 2단계 완료 표시
- context-notes.md — 서버 구현 결정 기록

## 2026-11-19 | 607ad9d

- src/Latch.Shared/Contracts.cs — 정책·연결 감시·페어링 메시지와 허브 이름 정의
- src/Latch.Shared/PolicyRules.cs — 도메인·앱 차단 항목 정규화 규칙
- tests/Latch.Tests/SharedTests.cs — 정규화·직렬화 테스트
- checklist.md — 1단계 완료 표시

## 2026-11-19 | d8a544b

- Latch.slnx, src/*, tests/Latch.Tests — 솔루션과 5개 프로젝트 생성 (Agent/Tests는 net10.0-windows)
- .gitignore — dotnet 기본 gitignore 추가
- checklist.md — 0단계 완료 표시
- context-notes.md — 리버스 프록시(Nginx Proxy Manager) 기록

## 2026-11-19 | 53a9e9d

- plan.md — 배포 대상을 클라우드에서 NAS(UGREEN DXP2800) Docker로 변경
- checklist.md — Docker 배포 작업 항목 추가
- context-notes.md — 호스팅 변경 결정과 이유 기록
- claude_logs/자녀-PC-관리-설계.md — 호스팅 변경 내용 추가

## 2026-11-19 | fed4c13

- plan.md — 자녀 PC 원격 관리(Latch) 아키텍처 및 MVP 계획 작성
- checklist.md — MVP 작업 체크리스트 작성
- context-notes.md — 요구사항 및 설계 결정 기록
- claude_logs/자녀-PC-관리-설계.md — 세션 로그 생성
