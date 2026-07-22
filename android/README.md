# Wheelet — Android (Kotlin + Jetpack Compose)

iOS(SwiftUI) 앱과 **같은 Supabase 백엔드**를 공유하는 네이티브 안드로이드 앱.
백엔드(DB·RLS·Edge Functions)는 저장소 루트 `../supabase/` 에서 공통 관리한다.

## 열기 / 실행
1. **Android Studio**(최신)로 **이 `android/` 폴더**를 연다.
2. Gradle Sync가 자동 실행된다. (Android Studio 내장 JDK 사용 권장)
3. Wrapper가 없다고 하면 Android Studio가 생성/다운로드한다. (또는 `gradle wrapper`)
4. 에뮬레이터 또는 실기기 선택 후 ▶ Run.

> CLI 빌드 검증됨: `assembleDebug` → `app-debug.apk` 정상 생성 (Gradle 8.14.3 / JBR21 / AGP 8.7.3).

## 구조
```
app/src/main/java/com/cnkim74/wheelet/
├─ MainActivity.kt              앱 진입점 — Session.init + RootScreen
├─ ui/RootScreen.kt             로딩 → 첫차량 등록 → 홈(+ 기록추가 FAB) 게이팅
├─ ui/home/HomeScreen.kt        홈 콕핏(HeroCard·배터리링·AI 인사이트·최근기록)
├─ ui/home/HomeViewModel.kt     상태/로드/차량·기록 추가
├─ ui/first/FirstVehicleScreen  첫 차량 등록
├─ ui/addrecord/AddRecordScreen 기록(충전/주유/정비/주행) 추가
├─ ui/common/Pills.kt           선택 알약 UI
├─ ui/theme/Theme.kt            다크+골드 테마(iOS와 동일 톤)
└─ data/
   ├─ Config.kt                 Supabase URL + anon 키(공개 안전)
   ├─ Session.kt                익명 세션(iOS ConsumerSession 대응) — owner_id 격리
   ├─ Net.kt                    공유 Ktor 클라이언트
   ├─ Models.kt                 Vehicle / VaultRecord / NewVehicle / NewRecord
   ├─ VaultRepository.kt        PostgREST 조회·삽입 (토큰 인증)
   └─ AIProxy.kt                Claude(ai-proxy edge function) — AI 인사이트
```

## 현재 범위
- ✅ **익명 세션** — 기기별 owner_id로 데이터 자동 격리 (iOS와 동일 방식)
- ✅ **첫 차량 등록** (이름·차종·연료·주행거리)
- ✅ **홈 콕핏** — 차량 요약, 배터리 링(전기차), AI 인사이트, 최근 기록
- ✅ **기록 추가** — 충전/주유/정비/주행 (제목·금액), Supabase에 저장
- ✅ CLI 빌드 성공 (`app-debug.apk`)
- ⬜ 다음: 기록 수정/삭제·통계·차고·리스차트·Fleet·테슬라 연동·**Google Play Billing(구독)**·정비 알림·다국어

## 출시 전 필요한 것 (사용자 작업)
- **Google Play Console**에 앱 등록 (계정 있음) → applicationId `com.cnkim74.wheelet`
- **Play Billing**으로 구독 상품 재생성 (iOS StoreKit과 별개 시스템):
  `premium.monthly` / `premium.yearly` 등 — 코드로 붙일 때 안내 예정
- **릴리스 서명 키(keystore)** 생성 → `signingConfigs` 설정
- 스토어 등록정보(아이콘·스크린샷·설명) — iOS 자산 재활용 가능
- (선택) 테슬라 OAuth 리다이렉트 URI에 안드로이드용 추가

## 참고
- `applicationId` = `com.cnkim74.wheelet` (iOS 번들 `com.cnkim74.vault`와 별개)
- 결제는 iOS StoreKit이 아니라 **Google Play Billing**으로 별도 구현.
- anon 키는 게시 가능(publishable) 키 — RLS로 데이터 보호되어 공개돼도 안전.
- `local.properties`(SDK 경로)와 `build/`는 git에서 제외됨.
