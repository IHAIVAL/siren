# TEST_REPORT

작성: 2026-12-01. 기기 테스트 칸은 사용자가 폴드6·탭 S10+에서 확인한 뒤 채웁니다.

## 1. 자동 테스트 (클라우드, JDK 21, `./gradlew testDebugUnitTest`)

| 테스트 클래스 | 수 | 결과 | 확인 내용 |
|---|---:|---|---|
| FoldableLayoutResolverTest | 7 | 통과 | 커버 화면 = FOLDED/COMPACT, 안쪽 분할 화면은 FOLDED 아님, 일반 폰, 너비 경계 600/840dp, 편 폴드 = MEDIUM, 반쯤 접어도 레이아웃 유지, 펼침 = COMPACT→MEDIUM |
| SplitLayoutsTest | 13 | 통과 | 변신 + 페이드(앨범아트는 변신과 같이 이동, 제목은 바에서 사라졌다가 패널 안에서 나타남), 펼친 폴드 하단 줄 5:5 고정, 스플릿 = 홈 왼쪽·패널 오른쪽·가운데 줄 4dp, 태블릿 메뉴3:홈7 → 홈3:재생7, 전체 화면, 폰 너비는 바로 전체, 변신 방식은 음악 바에서 시작·끊김 없이 이동, 다른 방식은 숨은 상태에서 시작, 홈 "그대로 두기"·"같이 줄이기", 창 변경 섞기 연속성, 앨범아트 가운데 크롭 |
| AlbumGridLayoutTest | 3 | 통과 | 넓은 열 수는 좁은 열 수의 배수(폴드 4↔2, 태블릿 5→4↔2), 양 끝은 두 격자 그대로, 중간에 3열 없이 두 개씩 묶여 이동하고 폭 안에 머묾 |
| SplitScreensTest (Robolectric) | 2 | 통과 | 폴드·태블릿·커버 크기에서 닫힘/스플릿/전체 화면 PNG, 폴드·태블릿에서 열기 방식 5가지의 0/100/200/300ms 프레임 PNG |

합계 25개, 실패 0. 화면 PNG는 `app/build/outputs/fold-screens/`(프로젝트 파일 `foldable/split-screens/`에도 복사).

### 지운 테스트 (사용자 결정으로 없어진 기능)

- 힌지 모드 제거(2026-12-01 "힌지 모드는 필요 없어"): bookKeepsEverythingOffTheFold, tabletopUsesTheRealFoldPosition,
  bookWithoutFoldFallsBackToExpanded, foldNearTheEdgeDoesNotSplit, flatDualScreenWithGapUsesSplitLayout,
  widthAloneNeverGivesBookOrTabletop. halfOpenedVerticalIsBook·halfOpenedHorizontalIsTabletop은 "반쯤 접어도 레이아웃 유지" 하나로 통합.
- 스플릿 방향 변경(2026-12-01 "좌우 스플릿" = 홈 왼쪽 + 재생 패널 오른쪽, "데모에서 먼저 시험"): 접기·펴기 때 플레이어 한 화면이
  좌우로 갈라지던 기능과 그 전환 관리자를 지우면서 FoldTransitionManagerTest(4), PlayerLayoutsTest(3), FoldScreensTest(3)를 지움.
  새 화면은 SplitLayoutsTest와 SplitScreensTest가 확인함.

## 2. 실기기 테스트 (대기)

| 테스트 | 기대 결과 | 폴드6 | 탭 S10+ |
|---|---|---|---|
| 펼친 화면에서 음악 바 누르기 | 고른 열기 방식으로 오른쪽 재생 패널이 열림, 홈은 왼쪽 | | |
| 패널 닫기(아래 화살표·뒤로 가기) | 반대로 음악 바로 돌아감 | | |
| 전체 화면 버튼 | 재생 화면이 화면 전체로, 다시 누르면 스플릿 | | |
| 열기·닫기 중 다시 누르기 | 멈추지 않고 그 자리에서 이어짐 | | |
| 홈 "그대로 두기" / "같이 줄이기" 비교 | 격자 재배치가 덜 거슬리는 쪽 고르기 | | |
| 스플릿 상태에서 접기 → 펴기 | 커버에서는 전체, 다시 펴면 스플릿으로 섞여 넘어감 | | — |
| 곡 재생 중 전환 | 재생 시간이 끊기지 않음, `art N`이 늘지 않음 | | |
| 개발자 옵션 "애니메이션 제거" | 즉시 바뀜 | | |

## 3. 성능·프레임

미측정. 기기에서 개발자 옵션 → "GPU 렌더링 프로필"(막대)로 열기·닫기 중 16ms 선을 넘는지 보면 됩니다.
