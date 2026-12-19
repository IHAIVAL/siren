# Compose 1.13 (2026년 11월 릴리스) 영향 분석과 계획

12-19 17:30 KST, 계획 스레드(Fable, 브랜치 `claude/project-thread-zg4g15`). 코드는 쓰지 않았음.

- 사용자 요청(12-19 17:31 KST): 릴리스 글 링크 + 영향 분석 "ㅇㅇ"
- **결정(사용자 카드 12-19 17:48 KST): 터치음 "끄기".** 5절 A를 넣음.
- **결정(사용자 카드 12-19 17:49 KST): "터치음 + 목록 미리 그리기 + 상태 계산".** 5절 A·B·C를 다음 테스트 빌드 하나에 넣음. B는 프레임 기록으로 전후를 비교해 나아지지 않으면 B만 되돌림. D는 넣지 않음. Opus 스레드가 구현.
- 본 판: Siren Next `f0477b5`(3.0.1, `claude/project-thread-adf1d5`)
- 근거: 릴리스 글(developer.android.com, 11-18), Google Maven의 BOM pom, Compose 1.13.1 소스 jar(`foundation`, `ui`, `ui-graphics`, `ui-text`, `animation`, `runtime`)를 직접 읽음

## 1. 결론

1. **올릴 것이 없음. Siren Next는 처음(12-05, `dba8e424`)부터 Compose 1.13.1로 빌드되고 있음.**
   `next/build.gradle.kts`가 BOM `2026.12.00`을 쓰고, 그 BOM은 ui·foundation·animation·runtime `1.13.1`임(BOM `2026.11.01` = `1.13.0`). Google Maven의 최신 BOM도 `2026.12.00`.
   Kotlin `2.5.0`(2.2 이상 필요), compileSdk `37.1`, AGP `9.5.3`, Gradle `9.9.3`도 이미 맞음. InnerTubeX, Haze, lyrics-ui, CI 모두 이 조합으로 이미 빌드되고 배포됨.
2. 그래서 릴리스 글의 "동작 변화"는 **이미 지금 앱에 들어와 있음.** 그중 Siren에 닿는 것은 터치음 하나(2절).
3. 새 기능 중 지금 Siren에 실제로 이득인 것은 **목록 미리 그리기 범위(cache window) 조정**과 **`computedStateOf` 교체** 둘. 점진 블러, `CapturedAnimatedVisibility`, 줄마다 줄 높이는 지금 구조에는 맞지 않음(3절).

## 2. 이미 들어와 있는 동작 변화

| 항목 | Siren 상태 | 조치 |
|---|---|---|
| 누를 수 있는 요소의 시스템 터치음 | **지금 나고 있음.** `Modifier.clickable`·`combinedClickable`이 누를 때마다 `View.playSoundEffect(CLICK)`을 부름(`foundation/Clickable.kt` 1688). Siren의 버튼은 거의 전부 `tap`(`ui/Tap.kt:10`, 29곳)과 `pressable`(`browse/Look.kt:104`, 87곳)을 거치므로 해당됨. 휴대폰의 "터치 소리"가 켜져 있고 무음·진동이 아닐 때만 들림. 반면 `pointerInput`으로 직접 받는 탭(플레이어 화면, 하단 바, 플래토 일부)은 소리가 없어서 **지금은 버튼마다 소리가 나기도 하고 안 나기도 함** | **끄기로 결정(사용자 카드 12-19 17:48 KST).** 끄는 법: `MainActivity.kt:39`의 `AppShell`을 `SoundEffectOnInteraction(enabled = false) { … }`로 한 번 감쌈. 한 줄, 화면 변화 없음 |
| `Modifier.onFocusedBoundsChanged` 구현 제거 | 앱 코드와 `vendor/lyrics-ui`에서 쓰는 곳 없음 | 없음 |
| 값 기반 `BasicTextField` 지원 중단 예고 | 9곳에서 씀(검색창 `ui/BottomBar.kt:452`, 시트·설정 입력칸 8곳). 동작은 그대로이고 컴파일 경고만 남 | 급하지 않음. 5절 D |
| `VisualTransformation` 지원 중단 예고 | 비밀번호 가리기 2곳(`settings/MachineTranslateSettings.kt:110`, `settings/ScrobbleSettings.kt:120`). 경고만 | D와 같이 |
| ConstraintLayout·MotionLayout, FlowRow 지원 중단 | 쓰지 않음 | 없음 |
| 아이콘 캐시 공유, `Modifier.border` 속도 개선, 목록의 창 기반 미리 그리기 기본값 | 자동으로 이미 적용됨 | 없음 |

## 3. 새 기능을 Siren에 쓸 수 있는가

| 기능 | 판단 | 이유 |
|---|---|---|
| 점진 블러 `Modifier.blur { blurRadiusSpec = … }` | **미러에는 쓰지 않음** | (1) 위치마다 다른 블러는 반경 상한이 150px(`ProgressiveBlur.kt` 문서). 미러 끝의 블러는 커버 폭의 0.26배(`MirrorCanvas.BLUR_MAX`), 실기기에서 약 270~310px라 그대로는 못 냄. (2) 위치별 블러는 Android 13 이상만 되고, 그 아래에서는 블러 없이 그려짐. minSdk가 31이라 옛 방식도 남겨야 해서 미러 구현이 둘이 됨("선명한 복사본 금지", "구현 하나" 규칙 위반). (3) 지금 미러는 곡마다 한 장을 미리 만들어 두고(두 곡 앞까지, 디스크 캐시) 전환 때는 그 그림의 창만 옮김. 점진 블러는 그릴 때마다 GPU가 흐리므로 전환 중 프레임 비용이 늘어남. (4) 흐림 방식이 달라(가우스 대 상자 블러 단계 혼합) 모양이 미세하게 바뀜 |
| `CapturedAnimatedVisibility` | **쓸 곳 없음** | Siren은 `AnimatedVisibility`를 쓰지 않음. 가사·대기열·곡 정보 칸은 진행값 하나로 움직이는 자체 전환(`ui/PlayerMotion.kt`)이고 커버와 미러가 한 덩어리로 같이 움직여야 해서 "마지막 화면 스냅샷"으로 바꿀 수 없음. 메뉴·시트·계정 팝업은 닫히는 동안 내용을 스스로 들고 있음(`ui/GlassMenu.kt:100`, `browse/ItemSheet.kt:379`, `browse/Account.kt:107`). 페이지 전환은 `AnimatedContent`에 경로를 키로 넣어 이미 해결(b32) |
| `LazyLayoutCacheWindow` | **쓸 만함 (B)** | 모든 페이지가 `browse/Frame.kt:131`의 `LazyColumn` 하나를 씀. 기본값은 "스크롤 방향으로 화면의 10~50%만 미리, 지나간 줄은 버림, 멈춰 있을 때는 미리 안 함". 앞쪽을 넓히고 지나간 줄을 남기면 홈·플레이리스트에서 줄이 화면에 들어올 때 새로 조립하는 일이 줄어듦. 대가는 메모리와 페이지를 연 직후의 추가 작업 |
| `LineHeightStyle.Mode.PerLine` | **효과 없음** | 한 문단 안에 글자 크기나 문자가 섞이고 줄 높이를 고정했을 때만 의미가 있음. 가사는 원문·번역·발음이 각각 따로 배치되고, 가사 라이브러리는 줄 높이를 지정하지 않음(`KaraokeLyricsView.kt:63` 등 `TextUnit.Unspecified`). 겹침·잘림이 다시 보고되면 그때 해당 줄에만 검토 |
| `computedStateOf` | **쓸 만함 (C)** | `derivedStateOf` 27곳 중 앱 코드 24곳이 대부분 "진행값이 0.5를 넘었나", "스크롤이 어디를 지났나" 같은 가벼운 판정. 이런 곳은 캐시를 안 하는 `computedStateOf`가 더 가벼움. 이득은 작지만 위험도 작음 |
| Dialog·Popup 블러 속성, PolygonShape, FlexBox·Grid, Styles, WebContent(알파) | 쓰지 않음 | Compose Dialog·Popup을 쓰지 않고(유리 효과는 Haze), 도형·배치는 지금 것으로 충분. WebContent는 알파라 보류 |

## 4. 빌드·도구

- 바꿀 것 없음. 위험도 없음(이미 이 조합으로 3.0.1까지 나옴).
- 문서만 낡음: `docs/PROGRESS.md` "고정한 버전" 표가 11-29 값(Kotlin 2.4.21, AGP 9.5.1)임. 실제 값은 같은 문서 3917줄과 빌드 파일(Kotlin 2.5.0, AGP 9.5.3, BOM 2026.12.00). 코드 작업 때 표를 맞춤.

## 5. 할 일 (Opus 스레드용, 커밋 하나에 변경 하나)

| # | 변경 | 파일 | 확인 |
|---|---|---|---|
| A | 터치음 끄기(결정됨) | `MainActivity.kt:39` | 테스트: `LocalSoundEffect`를 가짜로 바꿔 `tap`을 눌렀을 때 호출 0회. [실기기] 터치 소리를 켠 상태에서 버튼을 눌러 소리가 없는지 |
| B | 페이지 목록의 미리 그리기 범위 | `browse/Frame.kt:131`에 `cacheWindow = LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = 0.5f)`부터. 레일(`browse/Parts.kt:239`, `:528`)은 그대로 두고 결과를 본 뒤 | 기존 `ci/FrameStats`로 홈·긴 플레이리스트 스크롤의 느린 프레임 비율을 바꾸기 전후로 비교. 나아지지 않거나 페이지 여는 시간이 늘면 되돌림. [실기기] 폴드 울트라, 태블릿 |
| C | `derivedStateOf` → `computedStateOf` | 앱 코드의 가벼운 판정만: `AppShell.kt:100,258`, `browse/Detail.kt:344,345`, `browse/AlbumMotion.kt:46`, `browse/AlbumHead.kt:122`, `browse/Library.kt:148`, `browse/Frame.kt:98,103`, `browse/Artist.kt:271`, `ui/LyricsView.kt:334,387`. `ui/Plateau.kt:161`, `browse/Parts.kt:163,522`는 계산 내용을 보고 정함. `vendor/lyrics-ui`는 건드리지 않음 | 기존 단위·동작 테스트 그대로 통과 |
| D | (나중) 입력칸을 `TextFieldState` 방식으로, 비밀번호 칸은 `BasicSecureTextField`로 | 2절의 9곳 + 2곳 | 지금은 경고뿐이라 Compose가 실제로 지울 때까지 미뤄도 됨. 검색창은 한글 조합 입력을 [실기기]로 확인해야 함 |

하지 않는 것: 미러를 점진 블러로 바꾸기, `CapturedAnimatedVisibility` 도입, `PerLine` 적용, BOM·Kotlin·SDK 변경.

## 6. 사용자에게 물을 것 (하나씩)

1. ~~터치음을 Siren에서 끌지~~ → 끄기(12-19 17:48 KST).
2. ~~B·C를 다음 테스트 빌드에 넣을지~~ → A·B·C 모두(12-19 17:49 KST).
