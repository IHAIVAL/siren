# FoldableMusicPlayer (스플릿 애니메이션 데모)

펼친 폴드·태블릿에서 **왼쪽 홈(탐색) + 오른쪽 재생 패널** 스플릿을 미니 플레이어에서 열고 닫는 움직임을 시험하는 독립 데모 앱입니다.
Siren에 넣기 전에 움직임을 정하는 용도이고(사용자 결정 2026-12-01 "데모에서 먼저 시험"), Siren 앱과는 연결되지 않은 별도 Gradle 프로젝트입니다.
앱 ID가 달라(`io.github.ihaival.foldabledemo`) Siren 옆에 함께 설치됩니다. 책·테이블탑 같은 힌지 모드는 사용자 결정으로 뺐습니다.

참고 자료는 Android 공식 문서(WindowManager, 창 크기 클래스)와 사용자 화면 녹화·피드백뿐입니다.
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

## 화면 구성 (`split/SplitLayouts.kt`)

창 너비로 모드를 정합니다(공식 창 크기 클래스): 0–599dp COMPACT, 600–839dp MEDIUM, 840dp 이상 EXPANDED.

| 모드 | 닫힘 | 스플릿 | 전체 |
|---|---|---|---|
| COMPACT (폰·커버) | 홈 + 미니 바 + 하단 탭 | 없음(바로 전체) | 재생 화면 전체 |
| MEDIUM (펼친 폴드) | 홈 위, 하단 줄 5:5 고정(왼쪽 탭, 오른쪽 음악 바) | 왼쪽 절반 홈 + 탭, 오른쪽 절반 재생 패널 | 재생 화면 전체 |
| EXPANDED (태블릿) | 메뉴 3 : 홈 7, 음악 바는 홈 아래 | 홈 3 : 재생 7(메뉴는 왼쪽으로 빠지고 홈 아래 탭 생김) | 재생 화면 전체 |

가운데 줄 4dp, 패널 안쪽 모서리만 10dp 라운드, 바깥 모서리는 기기에 맡깁니다(강제 라운딩 없음).
재생 패널은 가로가 넓으면 앨범아트 | 곡 정보 두 칸, 아니면 세로로 쌓습니다. 왼쪽 위 버튼: 닫기(아래 화살표), 전체 화면/스플릿으로 돌아가기.

## 비교할 수 있는 것 (홈 위 칩)

- **열기 방식**: 변신 + 페이드(기본값, 사용자 선택 2026-12-01: 음악 바가 패널로 커지고 앨범아트는 날아가되, 제목은 바에서 먼저 사라지고 글자·컨트롤은 패널 안 제자리에서 페이드로 나타남) / 재생바에서 변신(음악 바 자체가 커져 패널이 됨, 썸네일·제목·버튼이 제자리로 날아감) / 솟아오름(아래에서 드러남) /
  페이드(제자리에서 살짝 커지며 나타남) / 옆에서(오른쪽에서 밀려 들어옴, 비교용).
- **홈 화면**(기본값: 같이 줄이기, 사용자 선택): 그대로 두고 나중에 맞춤(패널이 열리는 동안 홈 격자는 폭을 유지하고, 다 열린 뒤 한 번에 다시 배치) /
  같이 줄이기(패널과 함께 폭이 줄며 격자가 계속 다시 배치됨).
- **홈 앨범 격자**: 닫힘(넓은 홈)과 스플릿(좁은 홈)의 열 수만 씁니다(폴드·태블릿 모두 4열 ↔ 2열, 넓은 쪽은 좁은 쪽의 배수로 맞춤). 중간 3열 단계 없이 타일이 두 개씩 묶여 새 자리로 미끄러집니다(사용자 요청 2026-12-01, `split/AlbumGrid.kt`).
- **속도**: 보통 / 느리게 ×5(움직임을 자세히 보기용).

## 구조

```
split/       SplitModel (패널 상태·열기 방식·컨트롤러·시간값), SplitLayouts (상태와 진행값 → 요소 위치, 순수 함수),
             SplitShell (화면: 요소는 하나씩만 만들고 위치만 레이아웃·그리기 단계에서 읽음), HomeParts (홈, 메뉴, 탭, 미니 바, 패널 버튼)
fold/        FoldableObserver (WindowInfoTracker), FoldableLayoutInfo, FoldableLayoutResolver (커버 화면 판별·너비 모드)
player/      PlayerViewModel (시계로 흉내 낸 재생, 아트워크 캐시), PlayerUiState
ui/          ArtworkView (커버·반사·블러), PlayerControls, PlayerInformation
res/xml/     fold_expand_scene.xml, fold_collapse_scene.xml (열기 400ms / 닫기 350ms, SplitMotion.load가 읽음)
```

## 애니메이션 구조

- 열림 정도 `open`(0 닫힘 → 1 스플릿)과 `full`(0 → 1 전체) 두 값만 애니메이션합니다(FastOutSlowIn). 각 요소의 위치는
  `SplitLayouts.frame()`이 이 두 값으로 계산하고, 화면은 그 값을 레이아웃·그리기 단계에서만 읽어 재구성이 없습니다.
- 애니메이션 중에 다시 누르면 그 자리에서 새 목표로 이어집니다.
- 접기·펴기·회전으로 창이 바뀌면, 보이던 프레임에서 새 창의 프레임으로 섞어 넘어갑니다.
- 앨범아트·반사·블러 배경은 같은 `ImageBitmap` 하나를 크기만 바꿔 그립니다. 상태 표시줄의 `art N`은 곡이 바뀔 때만 늘어납니다.
- 시스템 "애니메이션 제거"면 시간이 0이 되어 즉시 바뀌고, 저사양 기기는 반사·블러를 그리지 않습니다.
- `configChanges="screenSize|smallestScreenSize|screenLayout|orientation"`만 직접 처리해 접기·펴기·회전에도 재생성되지 않고,
  재생성돼도 `PlayerViewModel`과 `ShellViewModel`(패널 상태·선택한 방식)이 남습니다.

## 재생

데모에는 음원이 없습니다. `PlayerViewModel`이 시계로 재생 위치·재생/일시정지·이전/다음·반복·셔플을 흉내 냅니다.
화면 전환은 이 ViewModel을 읽기만 하고, 다시 만들거나 위치를 바꾸지 않습니다.

## Siren에 옮기는 방법 (움직임을 정한 뒤 별도 작업)

Siren은 1차에 Compose를 쓰지 않으므로 코드를 그대로 옮기지 않고 방식만 옮깁니다.
`SplitLayouts.frame()`처럼 "진행값 → 요소별 위치" 함수를 두고, `ValueAnimator` 하나로 진행값을 움직이며 각 View의
`layout()`/`translationX/Y`·`scaleX/Y`·`alpha`를 그 값으로 맞추면 같은 움직임이 됩니다.
