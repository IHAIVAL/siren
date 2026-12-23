# 검색창 새 모습 계획 (2026-12-23, 시안만)

사용자가 Material의 새 입력창 문서(m3.material.io 텍스트 필드)를 보내고 "검색창 ㅇㅇ"이라고 해서, 그 느낌으로 Siren 검색창 시안을 먼저 그렸습니다.
**코딩함**(2026-12-23, 브랜치 `claude/project-thread-emraa5`): 한 일과 계획과 달라진 곳은 `docs/PROGRESS.md`의 "검색창 새 모습과 새 방식 입력창". 아래는 코딩 전의 계획 그대로입니다. 시안 때는 앱 코드를 바꾸지 않았습니다(바탕: `claude/project-thread-yn0kpx` `7c6287ab`).

## 1. 새 Material 입력창이 실제로 바꾼 것

developer.android.com의 "M3 Expressive update" 절과 Compose Material 3 1.6.0-alpha03 소스(`TextFieldDefaults.kt`)에서 확인.

| 항목 | 새 모습 | 지금 Siren 검색창 |
| --- | --- | --- |
| 모서리 | `roundedShape` = 중간 둥글기(12dp 토큰) | 이미 둥글음(71dp 높이에 20dp) |
| 밑줄 | 없음(`indicatorColor = Transparent`) | 원래 없음 |
| 바탕 | 주변보다 한 단계 밝은 회색(`SurfaceContainer`), 눌러도 같은 색 | 유리(흐림 + 회색 틴트). 곡이 나오면 커버 색이 번짐 |
| 라벨 | 칸 **안**에: 쉴 때는 큰 글씨, 누르면 작아져 위로 가고 입력이 그 아래 | 없음(안내 문구만) |
| 누른 표시 | 커서와 라벨 색뿐. 테두리 없음 | 커서뿐 |
| Compose에서 | 자동 아님. `shape`와 `colors`를 골라 줘야 함. Siren은 Material 라이브러리를 안 써서 해당 없음 | |

정리: 둥글기, 밑줄 없음, 톤 바탕은 Siren이 이미 갖고 있습니다. 가져올 만한 것은 **칸 안의 라벨**과 **상태 표현**입니다.
강조색을 바탕에 얇게 까는 것도 그려 봤는데, 기본 강조색이 빨강이라 오류 표시처럼 보여서 뺐습니다(Material의 오류 칸이 붉은 바탕).

## 2. 시안

그림: `/mnt/project-files/search-field/` (`1_cover_dark` `2_cover_light` `3_split_dark` `4_split_light` `5_whole_screens`, 장치 `src/`).
실제 앱의 하단 바와 검색 화면을 테스트로 그린 것. 폴드 울트라 커버 화면(391×960dp)과 펼친 화면 분할의 왼쪽 칸(373×872dp), 밝은·어두운 테마,
상태 넷(쉴 때 / 눌렀을 때 / 입력 중 / 검색한 뒤). 바의 자리, 크기, 모양, 탭에서 검색창으로 바뀌는 움직임은 셋 다 지금 그대로.

- **지금**: 돋보기와 ×가 늘 회색.
- **가 · 상태만 또렷하게**: 키보드가 올라온 동안 돋보기가 강조색, 유리가 한 톤 밝아짐. 글자가 있으면 ×가 둥근 네모 바탕 위에 올라감.
- **나 · 라벨이 안에**: 가 + 라벨. 쉴 때 빈 칸에는 "전체에서 검색"(찾는 범위)이 큰 글씨로, 누르거나 글자가 있으면 그 말이 작게 위로 가고
  입력 줄이 아래에 옴. 누른 동안 라벨은 강조색, 아니면 회색. 탭일 때 아이콘 + 이름 두 줄이던 71dp 바를 검색창일 때도 두 줄로 씀.

추천: **나**. 범위 칩("전체 ▾")은 화면 맨 위에 있어서, 아래에서 입력하는 동안 어디서 찾는지가 손 근처에 보이는 쓸모가 있습니다.
곡 고르기(공용 플레이리스트에 곡 추가) 때는 라벨을 "'드라이브'에 넣을 곡"처럼 쓸 수 있습니다.

### 시안에 넣은 내 판단 (사용자 확인 전)

- 라벨 문구: 범위 이름 + "에서 검색"(전체 / 내 기기 음악 / Spotify / YouTube Music). 세 언어 문자열 새로 필요.
- ×의 바탕은 "지울 것이 있다"는 뜻으로 그렸음. 지금 ×는 글자가 있어도 **지우고 검색 탭까지 닫음**. 바탕을 넣는다면
  "글자가 있으면 지우기만, 빈 칸에서 누르면 닫기"로 바꾸는 쪽이 모양과 맞음(동작 변경이라 따로 물을 것, Q2).
- 누른 동안 유리 밝기 +5%(어두운 테마), 밝은 테마는 흰색 30%.

## 3. 물을 것 (하나씩)

- Q1 방향: 가 / 나 / 지금 그대로. **답: 나 · 라벨이 안에** (사용자 카드 2026-12-23 09:51 KST).
- Q2 ×의 동작. **사용자에게 묻지 않고 추천대로 정함**(프로젝트 진행 세션의 판단 12-23, 나중에 쉽게 바꿀 수 있는 것이라. 사용자의 결정이 아님):
  글자가 있으면 ×는 글자만 지우고 키보드와 포커스는 그대로, 빈 칸에서 누르면 지금처럼 검색을 닫음. × 바탕은 글자가 있을 때만.
- Q3 다른 입력창. **같은 이유로 추천대로 정함**(사용자의 결정이 아님): 앱의 다른 입력창도 공용 부품 하나(`SirenField`)로 같은 모습을 씀.
  지금은 회색 둥근 네모(14dp)에 안내 문구만 있고 높이와 여백이 곳마다 조금씩 다름. 4.2에서 어차피 전부 손댐.
  - 모습: 지금의 바탕색(`look.chip`)과 14dp 둥근 네모는 그대로. 안내 문구가 라벨이 되어 쉴 때 빈 칸에는 큰 글씨, 누르거나 글자가 있으면
    작게 위로(누른 동안 강조색). 한 줄 칸의 높이는 56dp로 맞춤. 글자가 있으면 오른쪽에 지우기 ×(가린 칸은 보이기·가리기 눈이 그 자리).
  - 여러 줄 칸(가사 고치기, 가사 붙여넣기, 의견)은 라벨이 늘 위에 작게 있고 높이는 지금 값 그대로. 지우기 ×는 두지 않음(긴 글을 한 번에 날리지 않게).
  - 칸 옆의 "만들기"·"저장" 글자 버튼은 그대로.

## 4. 코딩 계획 (고른 뒤, Opus)

### 4.1 검색창 모습

- `ui/…/ui/BottomBar.kt`: 돋보기·×는 바의 Canvas가 그리므로 거기서 색과 × 바탕을 바꿈. 입력 글자와 포커스는 **그릴 때만** 읽음
  (검색 속도 계획 R10: 글자 하나가 바 전체를 다시 구성하지 않게).
- `SearchField`: 포커스는 `onFocusChanged`로. 라벨은 두 자리(가운데 큰 글씨 ↔ 위 작은 글씨) 사이를 150ms로 옮김
  (크기는 `graphicsLayer` 배율로, 글자 레이아웃을 다시 하지 않게).
- 바 크기와 탭 → 검색창 움직임(`Dock.SEARCH_MS`)은 그대로. 페이지 발치 계산도 그대로.
- ×(Q2): 바의 누름 처리에서 글자가 있으면 `clearText`만 하고 포커스와 키보드를 그대로 둠(곡 고르기 중이면 고르던 것도 그대로),
  비어 있으면 지금의 `closeSearch()`. 검색한 뒤(키보드 내림)에 ×를 누르면 지우고 키보드를 다시 올림. 뒤로 가기는 지금 그대로.
- 테스트: × 두 번(지움 → 닫음), 조합 중 ×, 상태 넷의 그림(시안 장치를 검사로 바꿈), 라벨이 범위를 따라가는지, 글자 하나에 바가 다시 구성되지 않는지(기존 R10 검사 유지).

### 4.2 예전 방식 입력창 옮기기 (Compose 1.13에서 지원 중단 예정)

오늘 센 곳: 값 기반 `BasicTextField` **10곳**, `VisualTransformation` **3곳**(12-19에는 9곳, 2곳. 그 뒤 음악 서버 화면이 늘었음).

| 파일 | 용도 | 옮길 때 볼 것 |
| --- | --- | --- |
| `ui/…/ui/BottomBar.kt` | 검색창 | 아래 "검색창" |
| `ui/…/browse/ItemSheet.kt` `NameRow` | 플레이리스트 이름 | 한 줄 |
| `next/…/browse/SharedPages.kt` | 공용 플레이리스트 이름 | 한 줄 |
| `next/…/browse/LyricsLinkSheet.kt` | 가사 주소·붙여넣기 | 여러 줄(`TextFieldLineLimits.MultiLine`) |
| `next/…/browse/LyricsEditSheet.kt` | 가사 고치기 | 여러 줄, 긴 글 |
| `next/…/settings/Feedback.kt` | 의견 | `.take(MAX_TEXT)` → `InputTransformation.maxLength` |
| `next/…/settings/SettingsPages.kt` `Field` | 키 입력 | 한 줄 |
| `next/…/settings/MachineTranslateSettings.kt` | 번역 키 | 가리기 → `BasicSecureTextField` |
| `next/…/settings/ScrobbleSettings.kt` | 계정·비밀번호 | 가리기 켜고 끔 → `BasicSecureTextField`(`textObfuscationMode`) |
| `next/…/settings/NetSettings.kt` `Input` | 서버 주소·비밀번호 | 위와 같음, 자동 고침 끔 유지 |

- 새 API: `BasicTextField(state: TextFieldState, …, lineLimits, onKeyboardAction, inputTransformation, outputTransformation, decorator)`.
  `ui/`는 PC와 같이 쓰는 폴더라 Compose Multiplatform 1.13.0에도 있는지 컴파일로 먼저 확인.
- **주된 위험: 한글·일본어 조합 중인 글자.** 조합 중에 밖에서 상태의 글자를 바꾸면 조합이 끊기거나 글자가 두 번 들어감.
  - 규칙: 입력창이 `TextFieldState`를 갖고, 앱은 `snapshotFlow { state.text }`로 **읽기만** 함. 밖에서 쓰는 경우(최근 검색어 누름,
    추천어 누름, × 지우기, 검색 닫기)는 글자가 실제로 다를 때만 `setTextAndPlaceCursorAtEnd` / `clearText`.
  - 입력 변환은 `InputTransformation` 안에서만(길이 제한). 값을 받아 고쳐서 되돌려 넣는 예전 방식은 쓰지 않음.
- 검색창: `SearchState.text`(문자열)는 그대로 두고 입력창의 상태에서 흘려 넣음. 미리보기 검색은 지금처럼 조합 중 글자까지 포함해 찾음
  ("ㅂ" → "바" → "반" 순서로 요청이 나가는 것은 지금과 같음, Spotify 요청 수 늘리지 않음). Enter는 `onKeyboardAction`.
- 비밀값: 가린 칸의 글자는 지금처럼 `SecureVault`로만. `BasicSecureTextField`는 복사·잘라내기를 막음(지금은 안 막음, 더 안전한 쪽).
- 커밋은 곳마다 하나. 화면 동작 테스트의 글자 넣기(`performTextInput` 등)는 새 방식에서도 도는지 곳마다 확인.

### 4.2b 공용 입력창 `SirenField` (Q3)

- `ui/…/ui/`에 하나(PC와 같이 씀). 4.2의 표에서 검색창을 뺀 9곳이 이것을 씀. 4.2와 같은 커밋 단위(곳마다 하나)로, 옮기면서 바꿈.
- 인자는 필요한 것만: 상태, 라벨, 한 줄/여러 줄, 가리기, 키보드 옵션, Enter 동작. 곳마다 다른 여백은 부르는 쪽 Modifier로.
- 그림 검사: 한 줄(빈 칸 / 누름 / 글자), 가린 칸, 여러 줄을 밝은·어두운 테마로. 시안은 검색창만 그렸으므로 이 부품의 그림은
  만든 뒤 사용자에게 보여 주고 확인받음.

### 4.3 [실기기] 확인할 것 (코드 뒤)

- 삼성 키보드 한글(쿼티, 천지인)과 일본어(플릭): 검색창에 조합 중인 글자가 끊기거나 두 번 들어가지 않는지, 지울 때 자모 단위로 지워지는지.
- 조합 중에 Enter / × / 추천어 누름 / 최근 검색어 누름 / 범위 칩 바꿈.
- 조합 중에 화면 돌리기, 접었다 펴기(글자와 커서 자리 유지).
- 가사 고치기에 긴 가사 붙여넣기, 스크롤, 커서 손잡이.
- 서버 비밀번호 칸: 눈 아이콘으로 보이기·가리기, 키보드가 추천어를 안 띄우는지.
- PC 창: 한글 입력기 조합(Windows IME)으로 검색.

## 5. 장치

- `src/mock-field.patch`: `BottomBar.kt`에 시안 스위치(`FieldMock.mode` 0 지금, 1 가, 2 나)를 넣는 패치. **앱에 넣지 않음.**
- `src/FieldMockTest.kt`: `next/src/test/…/browse/`에 넣고
  `./gradlew :next:testDebugUnitTest --tests 'com.oneuibook.siren.next.browse.FieldMockTest' -x :next:behaviourDebugUnitTest`
  → `next/build/outputs/ui-screens/field_<기기>_<테마>_<상태>_<모드>.png` 48장(1분).
- `src/sheets.py <그림 폴더> <출력 폴더> <NotoSansCJK-Regular.ttc> <NotoSansCJK-Bold.ttc>`.
- 테스트 창은 커서를 제때 그리지 않아 시안에서는 같은 자리에 같은 모양(강조색 2dp)으로 그려 넣었음. 유리의 흐림도 테스트에서는 안 그려짐.
