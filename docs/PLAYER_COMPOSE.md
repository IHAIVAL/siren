# 재생 화면 Compose 이전 + PixelPlayer식 전환

지시서: 사용자 2026-12-03 18:31 KST "Siren — PixelPlayer 스타일 Jetpack Compose 플레이어 마이그레이션 지시서"(Phase 0~6).
PixelPlayer는 비공개 라이선스(Proprietary License: 개인 비상업적 열람만 허용, 파생물 배포 금지)라서 코드는 보지도 가져오지도 않고, 지시서에 적힌 동작만 보고 새로 작성합니다.

## Phase 0 — 사전 분석 (2026-12-03)

### 0.1 브랜치와 담당

- 통합 브랜치 `claude/project-thread-nxjbhz`, 기준 커밋 `51467bb`.
- 플레이어 파일(`NowPlaying.java`, `Dock.java`의 재생바 부분)은 이 스레드만 고칩니다. 현대화 스레드(A9 커밋)는 설정·커버 채우기 작업 중이고, 플레이어 파일에서 손을 떼기로 했습니다(코디네이터 12-03).
- CI 촬영 스레드가 `CiHooks.kt`를 고칩니다. `CiHooks`는 `NowPlaying`의 `ci*` 메서드만 부릅니다. 그래서 이 메서드 이름은 유지합니다.

### 0.2 기준 테스트 (변경 전)

- `de3eb33`: 478개 중 2개 실패, 1개 건너뜀.
- 실패 2개(`infoStageGapMeetsTheCoverWithoutASeam`, `infoStageShowsTheWholeCover`)는 0.16.2(b714) 이전부터 실패하던 테스트입니다. 이번 작업으로 생긴 실패가 아닙니다.

### 0.3 현재 구조

`MainActivity.root`(FrameLayout) 위에 `NavStack`(페이지), `Dock`(탭과 재생바), `NowPlaying`이 겹쳐 있습니다.

`NowPlaying.java`(13,820줄)는 FrameLayout 하나이고, 안에 다음이 들어 있습니다.

| 부분 | 위치 | 하는 일 |
|---|---|---|
| `Content` (FrameLayout) | 4796 | 컨트롤 View들을 담고, 전환 중에 통째로 크기와 위치를 바꿔 그림(`drawControls`) |
| `GlassChip` (LinearLayout) | 11381 | 플래토 카드(`infoCard`). 뒤 배경을 흐리게 깔고 제목·버튼을 담음 |
| `Seek` (View) | 12350 | 진행바(파형, 드래그) |
| `VolumeBar` (View) | 12541 | 볼륨(옵션, 전체 화면에서는 숨김) |
| `AudioBadge` (View) | 11250 | 코덱·BPM 배지 |
| `NowLine` (View) | 11759 | 커버 아래 가사 한 줄 |
| `LyricsView` (View) | 12712 | 가사 패널 |
| `SheetBody` (FrameLayout) | 6682 | 폰의 대기열·곡 정보 시트 |
| `QueueWaveView` | 9564 | 대기열의 재생 중 막대 |
| `FoldBar` | 13696 | 접힌 카드의 손잡이 |
| `Mirror`, `MirrorDisk`, `Imm` | 899, 1624, 1425 | 커버 반사(미러)와 그 캐시 |
| `dispatchDraw` | 6905~7060 | 배경, 흐림, 커버, 반사를 직접 그림 |

곡 정보 패널은 `SongInfoPanel.kt`(ScrollView)입니다. 앨범 뒷면은 `AlbumBack.java`입니다. 이미 Compose인 것은 `SettingsCompose.kt`, `ShelfMotion.kt`, `LyricsLab.kt`이고, `ComposeHost.kt`가 일반 Activity 창에 Lifecycle과 SavedState를 붙여 줍니다.

### 0.4 지금의 열기/닫기 전환

진행도는 이미 하나입니다: `openP`(0이면 재생바, 1이면 전체). 모든 부분이 이 값으로 그려집니다.

- **틀:** `rect`가 재생바(`miniR`)에서 전체 화면으로 보간되고, 모서리도 함께 보간됩니다. 유리 재질도 재생바 유리에서 플레이어 배경으로 진해집니다(`bgMix`, `gk`).
- **커버:** 재생바 썸네일(`miniArt`, `miniArtR`)에서 제자리로 이동합니다(`ap = p × 1.08`). 모서리 반경도 같이 보간됩니다. 이미지는 하나라서 교체하지 않습니다.
- **재생바 글자:** 제자리에서 `BAR_TEXT_GONE`까지 흐려집니다(`drawBarTextFading`).
- **플레이어 글자와 버튼:** 커지는 틀 안에서 0.45~1 구간에 나타납니다. 24dp 위로 떠오르고, 92%에서 100%로 커집니다.
- **시간:** 열기는 시간 고정 커브입니다(560ms DECEL). 닫기는 460ms이고, 분할 화면은 400/350ms FAST_OUT_SLOW_IN입니다.
- **재생바 위로 끌기:** 분할 화면이 있는 창에서만 됩니다(`beginOpenDrag`, 280dp, 0.35 / 400dp/s).
- **아래로 끌어 닫기:** 별도 값(`dragY`)으로 움직입니다. 12% 줄며 내려가다가, 놓으면 시간 커브로 닫힙니다. 즉 열기의 역경로가 아닙니다.
- **뒤로 가기:** `backStep`(시트, 패널) → 분할로 접기 → 닫기 순서입니다. Predictive Back은 없습니다(매니페스트에 `enableOnBackInvokedCallback` 없음).

재생바는 View가 아니라 `Dock.drawMini`가 캔버스에 직접 그립니다. 유리, 커버 색 띠, 진행 채움(`ProgressLine` View), 썸네일, 제목·아티스트, 재생 아이콘이 있습니다. 위치는 `Dock.miniRects()`에서 나옵니다.

### 0.5 테스트의 리플렉션 의존

- `ScreenChangeTest`: 737곳, `PrismUiTest`: 37곳.
- `field(a.np, …)`로 읽는 NowPlaying 필드는 129개입니다. 많은 순서로 `content`, `infoCard`, `art`, `fullBleed`, `artBig`, `landStage`, `lyricsBtn`, `nowLine`, `lyrics`, `play`, `stageHalf`, `reflBuilds`, `title`, `seek`, `audioBadge`, `panelRect` 등입니다.
- `getDeclaredMethod`로 부르는 메서드는 27개입니다. 테스트는 `NowPlaying.Seek.class` 타입도 직접 씁니다.
- 테스트는 `field()`로 View를 얻어 `performClick`, `getLeft`, `isShown`, `draw`를 부르고 그린 픽셀을 검사합니다.

이 이름들은 그대로 둡니다. Compose로 바꾸는 부분은 같은 이름의 View(ComposeView 또는 그 안을 감싸는 View)로 남깁니다. 검사 방식을 바꿔야 하는 테스트는 내용은 유지하고 접근만 바꿉니다(`ComposeText` 방식). 바꾼 목록은 매 Phase마다 보고합니다.

### 0.6 Phase별 범위

| Phase | 범위 |
|---|---|
| 1 | `AudioBadge` → `Seek` → `VolumeBar`. 각각 같은 크기의 ComposeView로 바꾸고, 같은 화면에서 View와 픽셀 비교 |
| 2 | 곡 정보(`SongInfoPanel`) → 대기열 목록 → `SheetBody` → 가사 패널 안쪽. 바깥 위치와 애니메이션은 `NowPlaying`이 계속 맡음 |
| 3 | 플래토 카드(`GlassChip`)와 제목·아티스트·재생 컨트롤, 커버, 배경 |
| 4 | 하나의 진행도 + 드래그 + 속도 + 스프링, 커버·글자·컨트롤 공유 이동 |
| 5 | 최상위 교체, 뒤로 가기, Predictive Back |
| 6 | 프레임 측정, 기기 확인 |

**지시서와 다르게 한 점:** `GlassChip`을 Phase 1에서 3으로 옮겼습니다. `GlassChip`은 플래토 카드 자체입니다. 뒤 배경 흐림을 깔고 제목과 버튼 View를 자식으로 담고 있어서 독립된 작은 부품이 아닙니다. 카드만 먼저 옮기면 안의 View를 ComposeView 밖에 다시 겹쳐야 해서, 일만 두 번이 됩니다.

### 0.7 미리 알릴 위험

1. **Robolectric 애니메이션:** Robolectric에서는 애니메이터가 바로 끝납니다. 그래서 전환 중간 상태는 진행도를 직접 정해 그려서 확인합니다. 실제 시간에 따른 움직임은 에뮬레이터 녹화가 초당 1프레임 정도라 쓸 수 없어서, 실기기 녹화나 System Trace가 필요합니다(Phase 6).
2. **유리와 흐림:** 플래토와 재생바의 유리는 `Glass`가 뒤쪽 화면(`main.backdrop`)을 흐려 그립니다. Compose로 옮겨도 같은 `Glass` 그리기를 `drawWithContent`/`drawIntoCanvas`로 불러 결과를 같게 유지합니다. 새 흐림 방식은 넣지 않습니다.
3. **Predictive Back:** `android.app.Activity`에서 Predictive Back을 받으려면 매니페스트의 `enableOnBackInvokedCallback`을 켜야 합니다. 켜면 `onBackPressed()`가 더 이상 불리지 않아서 앱 전체 뒤로 가기를 `OnBackInvokedCallback`으로 옮겨야 합니다. Phase 5에서 따로 커밋하고 따로 확인합니다.
4. **분량:** `NowPlaying`이 1만 3천 줄이고, CI 테스트 한 번에 15~20분이 걸립니다. 그래서 Phase 하나가 여러 번의 작업 시간에 걸칩니다. 한 커밋에 부품 하나씩 넣고, 매번 같은 화면 픽셀 비교를 거칩니다.

### 0.8 Phase 0 보고 (21장 형식)

1. 수정한 파일: `docs/PLAYER_COMPOSE.md`(이 문서), `docs/PROGRESS.md` 한 줄. 코드 변경 없음.
2. 변경한 클래스/Composable: 없음.
3. 기존 View에서 가져온 기능: 해당 없음(분석).
4. Compose로 바꾼 부분: 없음.
5. 테스트 호환성: 위 0.5. 유지할 이름 목록을 확보했습니다.
6. 새 테스트: 없음.
7. 빌드: 코드 변경 없음(기준 `de3eb33` APK b723 빌드 성공).
8. 테스트: 기준 478개 중 2개 실패(기존 실패), 1개 건너뜀.
9. 애니메이션 성능: 측정 전(Phase 6).
10. 남은 문제: 0.7의 위험 네 가지.
