# Siren: View(Java) → Jetpack Compose 전환 가이드 (외부 에이전트용)

기준일 2026-12-03. 이 문서 하나만 읽고 작업을 이어갈 수 있게 썼습니다.

## 1. 요약

- Siren은 폴더블·태블릿용 Android 음악 클라이언트입니다(Prism `Bundelldebug/prism-music-android`의 MIT 포크).
- 화면 코드는 Android View(대부분 Java)로 되어 있고, 이것을 Jetpack Compose로 **한 화면씩** 옮기는 중입니다.
- 지금까지 설정 화면 7개를 옮겼습니다. 옮긴 화면은 예전 View 화면과 스크린샷 비교에서 다른 픽셀이 0.2% 이하입니다(모양을 바꾸지 않는 것이 목표).
- 남은 것: 설정 화면 8개 → 유리 메뉴 → 라이브러리·홈·검색. 재생 화면(플레이어) 전환은 2026-12-03부터 다른 작업자가 **따로 동시에** 진행 중입니다(7절).

## 2. 저장소와 빌드

| 항목 | 값 |
| --- | --- |
| 저장소 | https://github.com/IHAIVAL/siren (공개) |
| 통합 브랜치 | `claude/project-thread-nxjbhz` (모든 작업이 여기로 모임. `main` 아님) |
| 패키지(소스) | `com.oneuibook.prism` (applicationId는 `io.github.ihaival.siren`) |
| 코드 위치 | `app/src/main/java/com/oneuibook/prism/` (Java 31개 약 4만 줄, Kotlin 69개 약 1.9만 줄) |
| 테스트 위치 | `app/src/test/java/com/oneuibook/prism/` (Robolectric, 약 480개) |

준비물

- JDK 21
- Android SDK: platform `android-37.1`(compileSdk 37.1), build-tools 36.0.0, platform-tools
- `local.properties`에 `sdk.dir=<SDK 경로>` 또는 환경 변수 `ANDROID_HOME`. 경로는 ASCII로.

명령 (Windows는 `gradlew.bat`)

```
./gradlew assembleDebug                      # 디버그 APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest                  # 전체 테스트, 스크린샷은 app/build/outputs/ui-screens/
./gradlew testDebugUnitTest --tests 'com.oneuibook.prism.SettingsComposeTest'   # 한 클래스만
./gradlew compileDebugUnitTestJavaWithJavac  # 테스트까지 컴파일만
```

고정 버전 (기억으로 바꾸지 말고 공식 릴리스 노트로 확인한 뒤에만 변경)

| 항목 | 값 |
| --- | --- |
| minSdk / targetSdk / compileSdk | 31 / 35 / 37.1 |
| AGP / Gradle / Kotlin | 9.5.1 / 9.9.3 / 2.4.21 |
| Java 대상 | 11 |
| Compose BOM | 2026.11.01 (ui·foundation 1.13.0) |
| Compose 의존성 | `ui`, `foundation`, `animation`, `material-ripple` 만. Material/Material3 없음 |
| 테스트 | JUnit 4.13.2, Robolectric 4.18.1 |

릴리스 빌드는 R8을 켜되 가장 보수적으로 씁니다(`app/proguard-rules.pro`: `-dontobfuscate`, `-dontoptimize`, `com.oneuibook.prism.**` 전부 유지). 이 규칙은 느슨하게 하지 마세요.

## 3. 앱 구조

Activity는 `ComponentActivity`가 아닌 일반 `Activity` 하나(`MainActivity.java`)입니다. 화면은 이렇게 쌓입니다.

```
MainActivity (android.app.Activity)
└─ root (FrameLayout)                     ← ComposeHost.install(this, root): Compose용 Lifecycle·SavedState 소유자
   ├─ 탭 4개, 각각 NavStack (FrameLayout)  ← MainActivity.NavStack, push/pop으로 Page를 쌓음
   │   └─ Page (abstract, FrameLayout)    ← Page.java: 머리줄, ScrollView(scroll), content(LinearLayout)
   │       └─ build()에서 content에 View를 붙임
   │          └─ (옮긴 화면) ComposeView 하나  ← SettingsCompose.xxx(...)
   ├─ Dock (FrameLayout)                  ← 하단 바·미니 플레이어
   └─ NowPlaying (FrameLayout)            ← 재생 화면 전체, root 위에 겹쳐 놓임
```

주요 파일

| 파일 | 내용 |
| --- | --- |
| `MainActivity.java` (약 2,800줄) | 창, 탭(`NavStack`), `push(Page)`, `np`(플레이어), `dock` |
| `Page.java` | 모든 화면의 바탕 클래스. `build()`, `rebuild()`, `content`, `scroll` |
| `Settings.java` (약 1,700줄) | 설정 화면들. 각 화면이 `Settings.<이름>Page` 중첩 클래스 |
| `Widgets.java` | View 부품: `Widgets.Group`(카드+줄), `Toggle`, `GlassSlider`, `caption` |
| `Ui.java` | 색(`Ui.ACCENT`, `Ui.text()`, `Ui.text2()`, `Ui.card()`), 치수(`Ui.dp`), 글꼴, `Ui.Spring` |
| `Icons.java` | 아이콘을 코드로 그림(`Icons.draw`), 설정 아이콘 색(`Icons.settingsColor`) |
| `Pages.java` (약 4,300줄) | 홈·라이브러리·검색·앨범 등 화면 |
| `GlassMenu.java` | 유리 느낌의 팝업 메뉴 |
| `NowPlaying.java` (약 13,800줄) | 재생 화면 |
| `ComposeHost.kt` | 일반 Activity 창에서 ComposeView가 돌도록 Lifecycle을 달아 줌 |
| `SettingsCompose.kt` | 지금까지 옮긴 설정 화면과 공용 Compose 부품 |
| `ShelfMotion.kt` | 앨범·재생목록 선반 움직임(이미 Compose, View 화면 안에 ComposeView로) |

## 4. 지금까지 옮긴 것

`Settings.java`의 각 페이지 클래스는 그대로 두고 `build()`만 Compose 화면 하나를 붙이도록 바꿨습니다.

| 화면 | 페이지 클래스 | Compose 함수 (`SettingsCompose.kt`) | 예전 화면과 차이 (밝은/어두운) |
| --- | --- | --- | --- |
| 설정 탭 첫 목록 | `Settings.SettingsPage` | `main(page)` | 0.19% / 0.19% |
| 정보 | `Settings.AboutPage` | `about(m)` | 0.17% |
| 일반 (앱 언어) | `Settings.GeneralPage` | `general(m)` | 0.11% / 0.11% |
| 스크로블 | `Settings.ScrobblePage` | `scrobble(page)` | 0.17% / 0.17% |
| 사운드 세부 조정 (ReplayGain, 좌우 밸런스) | `Settings.BitPerfectDspPage` | `bitPerfectDsp(m)` | 0.18% / 0.19% |
| Spotify 처음 설정 안내 | `Settings.SetupGuidePage` | `setupGuide(page)` | 0.17% / 0.15% |
| 생성된 확장 커버 목록 | `Settings.CoverFillPage` | `coverFills(page)` | 0.12% / 0.12% |

함께 한 일: 쓰지 않는 PNG 삭제, 네이티브 라이브러리 압축, 릴리스 R8(디버그 APK 44.3 → 20.5 MB). 앱 안의 이퀄라이저는 사용자 결정으로 없앴고, 이퀄라이저 줄은 이제 휴대폰의 시스템 이퀄라이저를 엽니다(`Eq.java`, 없으면 줄을 숨김).

공용 Compose 부품 (`SettingsCompose.kt`, 모두 예전 View 부품과 같은 치수·색·스프링)

| 부품 | 대신하는 View | 메모 |
| --- | --- | --- |
| `SettingsGroup(header) { … }` | `Widgets.Group` | 머리글 13.5sp, 카드 둥근 모서리 `Ui.cardRadius()` |
| `SettingsRow(icon, title, value, onClick)` | `Widgets.Group.row` | 값+클릭이면 제목 아래 강조색, 값만 있으면 오른쪽 회색, 누르면 0.99배 |
| `SettingsToggleRow(icon, title, key, def, after)` | `Settings.toggleRow` | 설정값 키를 바로 읽고 씀 |
| `OneUiSwitch(checked, onChange)` | `Widgets.Toggle` | `Ui.Spring` 380/460, 접근성 Role.Switch |
| `SettingsOptionRow(title, checked, sep, onClick)` | `Widgets.Group.option` | 체크 표시 |
| `OneUiSlider(value, steps, modifier, onChange)` | `Widgets.GlassSlider` | 같은 Paint로 그림, `Ui.Spring(520, 0.72)` |
| `SettingsCaption(text)` | `Widgets.caption` | 13sp |
| `SettingsIcon(icon, size, color, modifier)` | `Icons.IconView` | Canvas에 `Icons.draw` |

## 5. 옮기는 방법과 비교 테스트

화면 하나를 옮기는 순서

1. 최신 `claude/project-thread-nxjbhz`에서 브랜치를 만듭니다.
2. 대상 페이지의 `build()`를 읽고, 그 페이지를 쓰는 테스트를 찾습니다: `grep -rn "<클래스명>" app/src/test`. 테스트가 View를 직접 찾는 곳(`findText`, `TextView`, 특정 View 타입)을 미리 파악합니다.
3. `SettingsCompose.kt`에 그 화면의 `@Composable`과 Java 입구 함수를 추가합니다. 모양·순서·문구·동작은 예전 `build()`와 똑같이.
4. 페이지의 `build()`를 한 줄로 바꿉니다.

```java
// Settings.java
@Override void build() {
    content.addView(SettingsCompose.coverFills(this), Widgets.MW);
}
```

```kotlin
// SettingsCompose.kt, internal object SettingsCompose 안
@JvmStatic @JvmName("coverFills")
internal fun coverFills(page: Settings.CoverFillPage): ComposeView =
    ComposeView(page.main).apply { setContent { CoverFills(page) } }
```

5. `SettingsComposeTest.java`에 비교 테스트를 추가합니다.
   - 예전 `build()`를 그대로 옮긴 `View<이름>` 클래스(누르기 동작만 빈 람다)를 테스트 안에 둡니다.
   - 같은 창(`ko-w393dp-h852dp-xxhdpi`)에서 예전 화면과 Compose 화면을 밝은·어두운 테마로 찍고 `assertSamePicture`로 비교합니다. 기준: 밝기 차이 48 넘는 픽셀이 1% 미만.
   - 핵심 동작 하나 이상을 Compose로 눌러 확인합니다(`ComposeText.tapText`, `tapSwitch`, `tapTag`).
6. 그 화면을 View로 읽던 기존 테스트는 **검사 내용을 그대로 두고 읽는 방법만** 바꿉니다.
   - 글자: `ComposeText.of(view)`(그 컴포지션의 글자 전부), `ComposeText.shows(root, text)`(아래 모든 컴포지션 중 하나라도)
   - 누르기: View가 없으면 `ComposeText.find(page)`로 컴포지션을 찾아 `ComposeText.tapText(compose, text)`
7. `.github/shots.txt`에 스크린샷 이름 접두사를 추가합니다(CI가 그 이름의 스크린샷을 올림).
8. 전체 테스트를 돌려 실패를 "원래 있던 실패 / 내 변경"으로 나눕니다. 같은 기준 커밋에서 바뀌기 전 결과와 비교하세요.

Compose 코드 규칙

- Java에서 부를 Kotlin API는 `object` + `@JvmStatic`. package-private Java 타입을 받는 함수는 `@JvmStatic @JvmName("이름") internal fun`.
- 확인 창(AlertDialog), 로그인 창 같은 것은 View 그대로 두고 Compose에서 부릅니다. 페이지의 private 메서드가 필요하면 이름은 그대로 두고 package-private으로만 바꿉니다.
- 상태가 바뀌면 `page.rebuild()`로 화면을 다시 만듭니다(예전 View 페이지와 같은 흐름).
- 색·치수·글꼴은 `Ui`의 값을 그대로 씁니다. 새 디자인 값을 만들지 않습니다.

## 6. 남은 화면별 다음 단계

강도: 하 = 작음, 중 = 보통, 상 = 큼(여러 번에 나눔).

| 순서 | 화면 (클래스) | 강도 | 같이 고칠 테스트 | 할 일 |
| --- | --- | --- | --- | --- |
| 1 | 콘텐츠 (`Settings.ContentPage`) | 하~중 | `ScreenChangeTest.contentSettingsListEveryHomeRow`(홈 줄 제목을 `findText`로 찾음), `PrismUiTest` | 홈 줄 켜기·순서 줄을 Compose로. 테스트는 `ComposeText.shows`로 |
| 2 | 계정 (`Settings.AccountPage`) | 중 | `PrismUiTest`, `SirenForkTest`(설정 글자 검사) | 로그인 상태, Client ID 줄. Client ID 입력 창은 View 그대로 |
| 3 | 음질 도우미 (`Settings.BitPerfectAssistPage`) | 중 | `PrismUiTest` | 신호 경로 카드(`buildSignalPathCard`)는 처음엔 `AndroidView`로 감싸고 나중에 따로 |
| 4 | 재생 (`Settings.PlaybackPage`) | 중 | `ScreenChangeTest`(`set_player_screen` 그룹을 `Widgets.Group`으로 찾음), `PrismUiTest`, `SirenForkTest`, `SystemEqTest` | 수면 타이머·크로스페이드 줄, 플레이어 옵션 블록(`playerChoiceBlocks`) |
| 5 | 저장 공간 (`Settings.StoragePage`) | 중 | `ScreenChangeTest`(표지 모델 줄을 `TextView`로 찾음) | 캐시 크기 계산, 지우기 확인 창 |
| 6 | 화면 모양 (`Settings.AppearancePage`) | 중~상 | `ScreenChangeTest` 여러 곳, `PrismUiTest`, `SirenForkTest` | 옵션이 가장 많음. 플레이어 모양을 바로 바꾸는 줄이 있어 재생 화면 작업과 겹치기 쉬움 |
| 7 | 가사 (`Settings.LyricsPage`) | 상 | `ScreenChangeTest`(`Settings.ProviderOrder` View를 타입으로 찾음) | 끌어서 순서를 바꾸는 목록 `ProviderOrder`를 Compose로 새로 만들어야 함 |
| 8 | 앱 둘러보기 (`Settings.TourPage`) | 상 | `TourTest` | 카드를 옆으로 넘기는 애니메이션을 똑같이 |
| 9 | 유리 메뉴 (`GlassMenu.java`) | 상 | 많음 | 재생 화면 메뉴가 많이 씀. 재생 화면 전환과 동시에 진행되므로 공개 API를 바꾸지 말 것 |
| 10 | 라이브러리·홈·검색 (`Pages.java`) | 상, 여러 번 | `ScreenChangeTest`, `PrismUiTest` | 화면별로 나눠서. 선반 움직임은 이미 Compose |
| 별도 진행 중 | 재생 화면 (`NowPlaying.java`, `Dock.java`) | 상 | `ScreenChangeTest`, `PrismUiTest` | 다른 작업자 담당. 이 목록의 작업에서는 손대지 않음 |

Kotlin으로 이미 만들어진 View 화면도 같은 방법으로 옮길 수 있습니다: `NavBarSettings.kt`(`NavBarPage`), `FeedbackPage.kt`, `SelfTestPage.kt`, `Settings.LyricsLabPage`.

## 7. 재생 화면(플레이어)과 Compose가 붙을 자리

**상태 (2026-12-03): 재생 화면 전환은 다른 작업자가 이미 시작했습니다.** 이 문서로 설정·메뉴·라이브러리 화면을 옮기는 사람은
`NowPlaying.java`와 그 안쪽 부품(`AudioBadge`, `GlassChip`, `Seek`, `VolumeBar`, `SheetBody`, `LyricsView`, `NowLine` 등)과
`Dock.java`를 고치지 마세요. 아래는 그 작업의 배경 설명입니다.

- `NowPlaying.java`(약 13,800줄)는 `FrameLayout` 하나이고 `MainActivity`가 `root.addView(np, match())`로 모든 화면 위에 겹쳐 둡니다.
- 직접 그리는 부분이 많습니다: `dispatchDraw`(커버 반사·흐림 배경), `onInterceptTouchEvent`/`onTouchEvent`(끌기 제스처), 애니메이터·스프링이 70곳 가까이.
- 안쪽 부품이 클래스로 나뉘어 있습니다: `Content`, `SheetBody`(곡 정보·대기열 시트), `LyricsView`, `NowLine`(가사 한 줄 미리보기), `Seek`, `VolumeBar`, `AudioBadge`, `GlassChip`, `QueueWaveView`, `FoldBar`, `Mirror`/`MirrorDisk`(반사).
- 테스트가 플레이어 내부를 이름으로 많이 봅니다: `ScreenChangeTest`에서 `getDeclaredField`/`field(a.np, ...)` 류가 약 680곳, `PrismUiTest` 약 30곳. 필드·메서드 이름을 바꾸면 컴파일은 되지만 실행 때 깨집니다.

권장 순서

1. **잎 부품부터 하나씩**: `AudioBadge`, `GlassChip`, `Seek`, `VolumeBar`처럼 그리기만 하는 View를 같은 크기의 `ComposeView`로 바꾸되, 바깥 필드 이름과 공개 메서드(테스트가 부르는 것)는 남겨 둡니다.
2. **패널**: `SheetBody`(곡 정보·대기열), 가사 패널 안쪽을 Compose로. 바깥 위치·애니메이션은 기존 `NowPlaying` 코드가 계속 맡습니다.
3. **틀**: 끌기 제스처·반사·흐림 배경(`dispatchDraw`)은 마지막. 이 부분을 옮길 때 `NowPlaying` 전체를 `ComposeView` 하나로 바꾸는 자리는 `MainActivity`의 `np = new NowPlaying(this, dock); root.addView(np, match());` 입니다. 그 전에 테스트의 리플렉션 의존을 공개 API로 바꾸는 작업이 먼저 필요합니다.

재생 화면 전환을 맡지 않았다면 위 파일들은 읽기만 하세요. 유리 메뉴(`GlassMenu.java`)를 옮길 때는 재생 화면이 그 메뉴를 많이 쓰므로, 메뉴의 공개 메서드와 이름을 그대로 두세요.

## 8. 지켜야 할 규칙

- 화면을 옮기면서 디자인·배치·애니메이션을 바꾸지 않습니다. 바꾸려면 따로 요청을 받습니다.
- 재생 화면(`NowPlaying.java`, 그 안쪽 부품, `Dock.java`)은 다른 작업자가 옮기는 중이므로 고치지 않습니다.
- 테스트를 지우거나 약하게 하지 않습니다. 실패는 "환경 차이 / 원래 있던 실패 / 내 변경"으로 나눠 보고합니다. 기능 자체가 없어진 경우만 그 테스트를 정리하고 목록을 보고합니다.
- 기존 멤버 이름을 바꾸기 전에 테스트에서 그 이름을 검색합니다(리플렉션 때문).
- 큰 Java→Kotlin 변환을 한 번에 하지 않습니다. 필요하면 동작 변경 없는 별도 커밋 + 테스트 통과.
- 새 Kotlin 파일은 패키지 `com.oneuibook.prism`.
- 앱에 들어가는 새 라이브러리는 이유를 알리고 승인을 받은 뒤에만 추가합니다(지금 승인된 것: Compose ui·foundation·animation·material-ripple, ONNX Runtime). 테스트 전용은 JUnit 4, Robolectric.
- 문자열은 `values`(영어), `values-ko`(한국어), `values-ja`(일본어) 세 파일 모두에.
- 커밋 하나에 변경 하나. 한 번에 화면 하나씩.
- 보안을 약하게 하지 않습니다: `allowBackup=false`, 평문 통신 금지(`network_security_config`), `SpotifyWeb`의 WebView 오리진 허용 목록과 브리지 nonce, `Spotify.isAllowedApiUrl` 호스트 허용 목록, `Updater.verifyDownloadedApk`의 패키지명·서명 검증.
- 서명 키·비밀번호·토큰을 저장소나 로그에 넣지 않습니다. 사용자가 입력하는 토큰은 `SecureVault`로 저장합니다.
- 원본 저장소 `Bundelldebug/prism-music-android`에는 push나 PR을 하지 않습니다.

## 9. 알려진 문제와 함정

| 문제 | 대응 |
| --- | --- |
| Robolectric에서 한 JVM 안 두 번째 Compose 테스트부터 다시 그리기(recomposition)가 돌지 않음 | 상태를 바꾼 뒤에는 화면을 다시 열거나 `rebuild()` 뒤 새 컴포지션에서 확인. 실제 기기와는 무관 |
| 처음 테스트 실행 때 Maven Central이 429를 줄 수 있음(Robolectric `nativeruntime-dist-compat`) | 잠시 뒤 다시 실행 |
| `ScreenChangeTest`에 원래부터 실패하는 테스트가 있음(예: `infoStageGapMeetsTheCoverWithoutASeam`, `infoStageShowsTheWholeCover`) | 바꾸기 전 같은 커밋의 결과와 비교해 내 변경 실패만 고침 |
| `ImageView`의 `maxHeight`는 패딩을 포함함 | Compose로 옮길 때 높이 상한에서 패딩을 빼야 예전과 같음(확장 커버 목록에서 실제로 겪음) |
| 스위치 접근성 상태를 `semantics {}` 안에서만 읽으면 갱신되지 않음 | 상태를 컴포지션에서 읽어 `semantics`에 넘김(`OneUiSwitch` 참고) |
| Compose 추가로 릴리스 APK가 16.0 → 19.3 MB | Material/Material3를 넣지 않아 더 늘지 않게 |
| 릴리스(R8) APK는 실제 기기에서 아직 확인 안 됨 | 웹 로그인, 표지 채우기(ONNX), 영상 가사 인식을 기기에서 한 번 확인 |
