# Carage(카라지) — Android (Kotlin + Jetpack Compose)

iOS(SwiftUI) 앱과 **같은 Supabase 백엔드**를 공유하는 네이티브 안드로이드 앱.
백엔드(DB·RLS·Edge Functions)는 저장소 루트 `../supabase/` 에서 공통 관리한다.

> 2026-12-13 Wheelet(휠렛) → Carage(카라지)로 이름을 바꿨다. 바뀐 것은 표시 이름과 문구뿐이며
> applicationId(`com.cnkim74.wheelet`), 구독 상품 ID, 코드 식별자(Wheelet*)는 그대로 둔다.

## 빌드
저장소에 gradlew가 없으므로 Android Studio 또는 설치된 Gradle을 쓴다.
```
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
gradle assembleDebug        # 디버그 APK
gradle testDebugUnitTest    # 결산·약정거리 계산 단위 테스트
gradle bundleRelease        # 서명된 릴리스 AAB (keystore.properties 필요)
```
- 릴리스 서명: `keystore.properties` + `wheelet-upload.jks` (둘 다 gitignore, 커밋 금지)
- 디버그 빌드 전용 샘플 모드: `adb shell am start -n com.cnkim74.wheelet/.MainActivity --es sample 1`
  서버에 차량이 없을 때만 메모리 속 예시 차량·기록을 보여 준다(서버에 쓰지 않음, 릴리스 빌드에서는 꺼짐).
- 런처 아이콘: `scripts/gen_android_icon.swift`가 iOS AppIcon-1024.png로 적응형 아이콘과 Play 아이콘(512px)을 만든다.

## 구조
```
app/src/main/java/com/cnkim74/wheelet/
├─ MainActivity.kt              진입점 — Session.init + RootScreen
├─ ui/RootScreen.kt             로딩 → (실패 화면) → 첫 차량 등록 → 탭(홈·기록·통계·차고)
├─ ui/home/                     홈(차량 요약·AI 인사이트·결산 배너·약정거리 예측·정비·최근 기록)
├─ ui/records, ui/stats         기록 목록, 월별·종류별 통계
├─ ui/recap/YearRecapScreen     연말 결산 카드 + 이미지 공유(1080×1920)
├─ ui/vehicle/VehicleEditScreen 차량 정보·소유 형태(구매/리스/렌트)·약정 조건 수정
├─ ui/garage, ui/tesla          차고(차량 전환·추가), 테슬라 연동
├─ ui/paywall, billing/         Google Play Billing 구독(premium)
├─ widget/                      Glance 홈 화면 위젯(배터리 또는 누적 주행, 이번 달 지출)
└─ data/
   ├─ Session.kt                익명 세션 + Block Store 백업(재설치 시 같은 계정 복구)
   ├─ VaultRepository.kt        PostgREST 조회·삽입·수정 (실패는 null로 구분)
   ├─ Models.kt                 Vehicle(약정 필드) · LeaseProjection · VaultRecord
   ├─ YearRecap.kt              연말 결산 계산(iOS YearRecap.swift 이식)
   └─ AIProxy.kt                ai-proxy edge function — AI 인사이트
```

## 세션·데이터 보관
- 기록은 서버(Supabase)에 저장되고 기기별 익명 계정(owner_id)에 연결된다.
- 세션은 SharedPreferences(`wheelet.session.xml`)에 두되 자동 백업에서는 제외한다
  (회전되는 refresh 토큰이 오래된 값으로 복원되는 것을 막기 위해).
- 대신 refresh 토큰을 Google Play 서비스 Block Store에 보관해, 앱을 지웠다 다시 설치해도 같은 계정으로 돌아온다.
  기기 초기화나 Play 서비스 데이터 삭제 후에는 복구가 보장되지 않는다.
- 토큰 갱신은 400/401/403 응답일 때만 새 익명 계정으로 넘어가고, 네트워크 오류·429·5xx에서는 기존 토큰을 유지한다.

## 프리미엄
- 무료: 기록·통계·결산·위젯·약정거리 예측·AI 인사이트
- 프리미엄(`premium` 구독): 두 번째 차량부터 등록, 테슬라 계정 연결·슈퍼차저 충전 이력 가져오기
