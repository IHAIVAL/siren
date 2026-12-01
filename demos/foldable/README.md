# FoldableMusicPlayer (폴더블 전환 데모)

폴더블 기기에서 접기·펴기·책 자세·테이블탑 자세에 따라 음악 플레이어 화면이 **이어지는 모프 애니메이션**으로
바뀌는 독립 데모 앱입니다. Siren 앱과는 연결되지 않은 별도 Gradle 프로젝트이고, 앱 ID가 달라
(`io.github.ihaival.foldabledemo`) Siren 옆에 함께 설치됩니다.

참고 자료는 Android 공식 문서(WindowManager, 폴더블 자세, 창 크기 클래스)와 사용자 화면 녹화뿐입니다.
다른 앱의 APK는 분석·디컴파일하지 않았습니다.

## 빌드

필요한 것: JDK 17 이상(21 권장), Android SDK platform 37.1, build-tools 36.0.0.

```
cd demos/foldable
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # 단위 테스트 + 화면 PNG (app/build/outputs/fold-screens/)
```

Windows는 `gradlew.bat`. 저장소의 GitHub Actions(`.github/workflows/foldable-demo.yml`)가 같은 명령으로 빌드하고
APK를 `u1-shots` 브랜치 `apk/foldable-demo-debug-ci-<커밋>.apk`에 올립니다.

| 항목 | 값 |
|---|---|
| Gradle / AGP / Kotlin | 9.9.3 / 9.5.1 / 2.4.21 (Siren과 같음) |
| Compose BOM | 2026.11.01 (ui 1.13.0, material3 1.5.0) → compileSdk 37.1 필요 |
| activity-compose / lifecycle-viewmodel-compose | 1.13.0 / 2.11.1 |
| kotlinx-coroutines-android | 1.11.0 |
| androidx.window | 1.4.0 (지시서 값. 최신 안정판은 1.5.1) |
| minSdk / targetSdk | 30 / 36 |

## 구조

```
fold/        FoldableObserver (WindowInfoTracker), FoldableLayoutInfo (FoldingFeature → 순수 값),
             FoldableLayoutResolver (자세·레이아웃 판별), FoldableState
layout/      HingeAwareLayout (힌지 기준 분할, 공통 치수), Compact/Expanded/Book/TabletopPlayerLayout (요소별 위치),
             PlayerLayouts (모드 → 레이아웃)
transition/  FoldTransitionManager (전환 상태, 중복 방지, 최신 목표로 수렴, 시간값), LayoutMorphTransition (모프),
             SharedArtworkTransition (앨범아트·반사·블러 배경), NavigationTransition (하단 바 ↔ 레일)
player/      PlayerViewModel (재생 상태, 아트워크 캐시), PlayerUiState
ui/          ArtworkView (커버·반사·블러), PlayerControls, PlayerInformation (곡 정보, 진행바, 사이드 패널)
res/xml/     fold_expand_scene.xml, fold_collapse_scene.xml (전환 시간값, FoldMotion.load가 읽음)
```

## 폴더블 API 사용과 힌지 감지

- `FoldableObserver.observe()`가 `WindowInfoTracker.windowLayoutInfo(activity)`를 반환하고, `MainActivity`가
  `repeatOnLifecycle(STARTED)` 안에서 수집합니다.
- `FoldingFeature`의 `state`, `orientation`, `isSeparating`, `occlusionType`, `bounds`를 `HingeInfo`로 복사합니다.
  `bounds`는 창 좌표라서 플레이어 루트의 창 위치(`positionInWindow`)를 빼서 플레이어 좌표로 바꿉니다.
- 창 크기는 `FoldingFeature`가 아니라 플레이어 루트를 직접 재서 씁니다. 분할 화면·팝업 창 크기 변화도 그대로 따라갑니다.
- **FoldingFeature가 없다고 일반 폰으로 단정하지 않습니다.** 힌지 센서(`FEATURE_SENSOR_HINGE_ANGLE`)가 있는 기기에서
  이 디스플레이가 허용하는 가장 큰 창(`computeMaximumWindowMetrics`)의 짧은 변이 600dp 미만이면 커버 화면, 즉 FOLDED로
  봅니다. 안쪽 화면의 분할 화면은 디스플레이가 크므로 FOLDED가 아닙니다.

## 레이아웃 변경 기준 (`FoldableLayoutResolver`)

| 조건 | 자세 | 레이아웃 |
|---|---|---|
| 접힘 정보 없음, 힌지 기기, 디스플레이 짧은 변 < 600dp | FOLDED | 너비 기준 |
| 접힘 정보 있음, FLAT | NORMAL | 너비 기준 (단, 분리형 세로 힌지는 BOOK) |
| HALF_OPENED, 세로, 창을 실제로 나눔 | BOOK | BOOK |
| HALF_OPENED, 가로, 창을 실제로 나눔 | TABLETOP | TABLETOP |
| HALF_OPENED지만 창을 나누지 않음 | HALF_OPENED | 너비 기준 |
| 너비 0–599 / 600–839 / 840dp+ | — | COMPACT / MEDIUM / EXPANDED |

"창을 실제로 나눔" = `isSeparating`(또는 `OcclusionType.FULL`)이고, 힌지 양쪽에 각각 200dp 이상이 남는 경우입니다.
너비만으로 BOOK/TABLETOP이 되는 일은 없습니다(테스트 `widthAloneNeverGivesBookOrTabletop`).

BOOK/TABLETOP의 분할 위치는 고정 비율이 아니라 `bounds`의 실제 좌표입니다. `OcclusionType.FULL`이면 가려지는 영역을
그대로 비우고, `NONE`(이음매만 있는 화면)이면 양쪽에 12dp 여백을 더 둡니다.

## 애니메이션 구조

지시서 8절의 `AnimatedContent`로 레이아웃 전체를 바꾸면, 레이아웃마다 앨범아트 컴포저블이 새로 만들어져
"이미지 재로딩 금지·Bitmap 유지" 조건을 지키기 어렵습니다. 그래서 이렇게 나눴습니다.

- **공유 요소는 한 번만 만듭니다.** 앨범아트(+반사+블러 배경), 곡 정보, 진행바, 재생 컨트롤, 내비게이션, 사이드 패널은
  화면 전체에서 하나씩만 있고, 각 레이아웃 파일은 이 요소들의 **위치 사각형만** 계산합니다(`PlayerLayoutSpec`).
- `MorphState`가 요소마다 `Animatable<Rect>`을 갖고, 목표가 바뀌면 지금 위치에서 새 목표로 움직입니다.
  애니메이션 중에 다시 접거나 펴도 멈추지 않고 그 자리에서 최신 목표로 이어집니다.
- 정렬 변화(가운데 → 시작)는 `contentBias` 값을 애니메이션해 배치 단계에서만 반영합니다(재구성 없음).
- 내비게이션은 같은 항목들이 하단 바 배치와 세로 레일 배치 사이를 보간해 움직입니다.
- 레이아웃마다 내용이 다른 부분(사이드 패널의 대기열 ↔ 보관함)에는 지시서의 `AnimatedContent` 사양
  (fadeIn 300 + slideIn 1/12 350 togetherWith fadeOut 180)을 그대로 씁니다.
- **Shared Artwork**: `SharedTransitionLayout`은 두 레이아웃의 서로 다른 컴포저블을 짝지어 주는 API입니다. 여기서는
  커버가 처음부터 하나뿐이라 짝지을 대상이 없고, 같은 `ImageBitmap`을 크기만 바꿔 그리므로 재로딩·복사가 원천적으로
  없습니다(지시서가 대안으로 든 animateBounds 방식과 같음). 반사와 블러 배경은 같은 `ArtworkState`와 같은 사각형을 같은
  프레임에 읽어 함께 움직입니다. 상태 표시줄의 `art N`은 아트워크를 만든 횟수로, 곡이 바뀔 때만 늘고 접기·펴기로는
  늘지 않습니다.

### 시간값 (`res/xml/fold_*_scene.xml`)

| 속성 | 펼침(expand) | 접힘(collapse) |
|---|---:|---:|
| 전체 / 사이드 패널 | 400 | 350 |
| 앨범아트 | 400 | 350 |
| 곡 정보·진행바·컨트롤 | 350 (30/45/60ms 순차 시작) | 300 (+40ms, 사이드 패널이 먼저 접힘) |
| 내비게이션 | 350 | 300 |
| Fade | 250 | 200 |
| Easing | FastOutSlowIn | FastOutSlowIn |

시스템 "애니메이션 제거"(animator duration scale 0)면 시간이 모두 0이 되어 즉시 바뀝니다.
저사양(low-RAM) 기기는 반사와 블러 배경을 그리지 않고 단색 배경을 씁니다.

### 액티비티 재생성

`configChanges="screenSize|smallestScreenSize|screenLayout|orientation"`만 직접 처리합니다. 접기·펴기·회전·분할 화면은
재생성 없이 모프되고, 언어·다크 모드·글꼴 크기·밀도 변경은 평소처럼 재생성됩니다. 재생성돼도 `PlayerViewModel`(재생),
`FoldTransitionViewModel`(마지막 레이아웃), `rememberSaveable`(선택 탭)이 남아, 새 화면은 마지막 레이아웃에서 이어 움직입니다.

## 재생

데모에는 음원이 없습니다. `PlayerViewModel`이 시계로 재생 위치·재생/일시정지·이전/다음·반복·셔플을 흉내 냅니다.
화면 전환은 이 ViewModel을 읽기만 하고, 다시 만들거나 위치를 바꾸지 않습니다.

## 기존 음악 플레이어(Siren 등)에 통합하는 방법

1. `fold/` 패키지는 그대로 가져갑니다. Compose가 아닌 View 기반 앱이면 `FoldableObserver.observe()`를 액티비티에서 수집하고
   `FoldableLayoutResolver.resolve()` 결과만 쓰면 됩니다.
2. 앱의 플레이어 요소마다 `PlayerLayoutSpec` 같은 "모드별 위치" 함수를 두고, 요소를 새로 만들지 말고 위치만 애니메이션합니다.
   View 시스템이면 `Animatable<Rect>` 대신 `ValueAnimator`로 `layout()`/`translationX/Y`·`scaleX/Y`를 움직이면 같은 효과입니다.
3. 재생 상태는 MediaController(또는 앱의 플레이어 객체)를 ViewModel이 들고, 화면은 읽기만 합니다.
4. 앨범아트·반사·블러는 하나의 아트워크 상태(원본 Bitmap + 작은 블러용 Bitmap)를 공유하고, 세 요소가 같은 사각형 값을
   같은 프레임에 읽게 합니다.
5. Siren에 넣는 일은 별도 작업입니다(Siren은 1차에 Compose를 쓰지 않는 규칙이 있음).
