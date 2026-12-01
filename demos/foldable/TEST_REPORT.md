# TEST_REPORT

작성: 2026-12-01. 기기 테스트 칸은 사용자가 폴드6·탭 S10+에서 확인한 뒤 채웁니다.

## 1. 자동 테스트 (클라우드, JDK 21, `./gradlew testDebugUnitTest`)

| 테스트 클래스 | 수 | 결과 | 확인 내용 |
|---|---:|---|---|
| FoldableLayoutResolverTest | 7 | 통과 | 커버 화면 = FOLDED/COMPACT, 안쪽 분할 화면은 FOLDED 아님, 일반 폰, 너비 경계 600/840dp, 편 폴드 = MEDIUM, 반쯤 접어도 레이아웃 유지, 펼침 = COMPACT→MEDIUM |
| FoldTransitionManagerTest | 4 | 통과 | 같은 목표 중복 무시, 이전/현재 상태 유지, 빠른 연속 변경이 마지막 목표로 수렴(늦게 온 이전 완료 보고 무시), 방향 판정 |
| PlayerLayoutsTest | 3 | 통과 | 컴팩트 가운데 정렬, 펼침 시 좌우 배치·시작 정렬·레일, 앨범아트 가운데 크롭 |
| FoldScreensTest (Robolectric) | 3 | 통과 | 실제 화면을 4개 창(커버, 안쪽, 안쪽 가로, 태블릿)과 대기열 패널로 렌더링, 펼침·접힘 모프의 0/100/200/300/600ms 프레임 저장 |

합계 17개, 실패 0. 힌지 모드를 빼면서 지운 테스트 6개: bookKeepsEverythingOffTheFold, tabletopUsesTheRealFoldPosition,
bookWithoutFoldFallsBackToExpanded, foldNearTheEdgeDoesNotSplit, flatDualScreenWithGapUsesSplitLayout,
widthAloneNeverGivesBookOrTabletop. halfOpenedVerticalIsBook·halfOpenedHorizontalIsTabletop은 "반쯤 접어도 레이아웃 유지"
테스트 하나로 바꿈. 화면 PNG는 `app/build/outputs/fold-screens/`(프로젝트 파일 `foldable/screens/`에도 복사).

## 2. 실기기 테스트 (대기)

| 테스트 | 기대 결과 | 폴드6 | 탭 S10+ |
|---|---|---|---|
| 접힌 상태(커버)에서 실행 | COMPACT, 상단 칩 `FOLDED · COMPACT` | | — |
| 펼치기 | 앨범아트 확대·이동, 제목이 가운데→왼쪽, 하단 바→세로 레일 | | — |
| 다시 접기 | 반대로 자연스럽게 축소 | | — |
| 애니메이션 중 다시 접기/펴기 | 멈추지 않고 마지막 자세로 이어짐 | | — |
| 화면 회전 | 탭·재생 위치 유지 | | |
| 곡 재생 중 전환 | 재생 시간이 끊기지 않음 | | |
| 접기·펴기 반복 | 상단 칩 `art N` 숫자가 늘지 않음(곡을 바꿀 때만 증가) | | |
| 빠른 연속 자세 변경 | 최종 레이아웃으로 수렴, 깨진 화면 없음 | | — |
| 분할 화면 / 팝업 창 | 창 크기에 맞게 재배치 | | |
| 개발자 옵션 "애니메이션 제거" | 전환이 즉시 바뀜 | | |

## 3. 성능·프레임

미측정. 기기에서 개발자 옵션 → "GPU 렌더링 프로필"(막대)로 펼치기·접기 중 16ms 선을 넘는지 보면 됩니다.
클라우드에서는 측정할 기기가 없습니다.
