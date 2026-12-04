# Checklist

## 0. 기반
- [x] 요구사항 확인 (자녀 PC 관리, 클라우드 서버, 1~2대)
- [x] plan / checklist / context-notes 작성
- [x] 솔루션 + 5개 프로젝트 생성, 빌드 확인

## 1. 공통 계약 (Latch.Shared)
- [x] 정책 DTO (`LockState`, `BlockedApps`, `BlockedDomains`)
- [x] 감시 DTO (`ConnectionSnapshot`)
- [x] 직렬화 단위 테스트

## 2. 서버 (Latch.Server)
- [x] EF Core + SQLite (Parent, Device, Policy)
- [x] 부모 로그인 (쿠키 인증, 비밀번호 해시)
- [x] 페어링 코드 발급 → 디바이스 토큰 교환 API
- [x] SignalR 허브 (디바이스 토큰 인증, 정책 push, 감시 데이터 수신)
- [x] 웹 UI: 디바이스 목록 / 잠금 토글 / 차단 목록 편집 / 연결 목록

## 3. 에이전트 (Latch.Agent)
- [x] Worker Service + Windows 서비스 등록
- [x] 페어링 + 토큰 저장 (ProgramData ACL 보호)
- [x] SignalR 클라이언트 (자동 재연결)
- [x] 마지막 정책 로컬 저장/복원
- [x] 방화벽 앱 차단 적용/해제
- [x] hosts 도메인 차단 적용/해제
- [x] TCP 연결 수집 + 전송
- [x] 사용자 세션에 LockUI 실행/감시

## 4. 잠금 화면 (Latch.LockUI)
- [x] 전체화면 topmost 창 + 안내 문구
- [x] 저수준 키보드/마우스 훅
- [x] 트레이 아이콘 (관리 중 표시)

## 5. 마무리
- [x] 로컬 통합 테스트 (서버 + 에이전트 1대, 빈 정책·잠금 push까지)
- [x] 실기 잠금 화면·앱/사이트 차단 테스트 (자녀 PC 또는 표준 계정)
- [x] 설치 가이드 README + 설치/제거 스크립트
- [x] 호스팅 결정 → UGREEN DXP2800 Docker
- [x] Dockerfile (linux/amd64) + docker-compose.yml (`/data` 볼륨) — 빌드·컨테이너 실행·재시작 후 유지 확인
- [x] ForwardedHeaders 설정 (리버스 프록시 뒤 HTTPS 인식)
- [x] NAS 배포 (deploy.sh, 192.168.0.200:8085 기동·LAN 접속 확인)
- [x] nginx(nas.conf) 연결 + DNS(latch.deitrihi.dev) + HTTPS 확인
- [x] 자녀 PC 설치·페어링, WebSocket(101) 실연결 및 60초 이상 유지 확인

## 6. 설치 패키지 다운로드
- [x] Docker 빌드에서 win-x64 패키지 zip 생성 (EnableWindowsTargeting, NAS에서 교차 빌드 확인)
- [x] /download/agent (로그인 필요) + 메인 화면 안내
- [x] NAS 배포 후 실제 다운로드·설치 확인

## 7. Android 에이전트 (2026-12-04)
- [x] 서버: Platform 필드(페어링·DB), 플랫폼별 앱 정규화, 상세 화면 문구 + 테스트
- [x] android/ Gradle 프로젝트 골격 (AGP 9.2.1, Gradle 9.4.1), 빌드 확인
- [x] 페어링 화면 + 토큰·정책 저장
- [x] AgentService: SignalR 연결·재연결·정책 수신·보고
- [x] 접근성 서비스: 앱 차단 + 잠금 오버레이
- [x] DnsVpnService: DNS 필터 + 조회 기록
- [x] 부팅 시 자동 시작 (기기 관리자는 Play 정책 때문에 제거)
- [x] 단위 테스트 (DNS 파싱·도메인 매칭) + assembleDebug
- [x] README 안드로이드 설치 안내
- [x] 에뮬레이터(Pixel 8, Android 15) + 로컬 서버 통합 확인: 페어링·연결·사이트/앱 차단·잠금/해제·DNS 기록
- [ ] 실제 자녀 기기 설치 확인 (Android 13+ 제한된 설정, 제조사별 배터리 정책)
- [x] NAS 재배포 (Platform 컬럼 추가)
- [x] 릴리스 서명 (Rummitimer 키, local.properties)
- [x] Play 정책 대응: 패키지명 com.deitrihi.latch, isMonitoringTool, 배터리 직접 요청 제거, 기기 관리자 제거, 접근성·VPN 고지·동의 화면
- [ ] Play Console 내부 테스트: 선언서(접근성·VPN·FGS)·데이터 보안·개인정보처리방침 URL
- [ ] (후속) 권한 꺼짐·앱 삭제 상태 서버 보고, 웹에서 APK 다운로드
