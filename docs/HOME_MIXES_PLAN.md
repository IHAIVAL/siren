# 홈 화면 믹스 계획 (HOME_MIXES_PLAN)

사용자(12-25 00:14 KST, 3.17.0 테스트 빌드): "메인화면 기능 추가 좀. 스포티파이 공앱은 데일리 믹스랑 다시 듣기 믹스앙 그런것도 있는데..."

**HM1~HM3은 만들었습니다**(12-25, 브랜치 `claude/project-thread-g8h5ia`, `docs/PROGRESS.md` 맨 위). 아래는 만들기 전의 계획이고, 기준 코드는 `claude/project-thread-4ap90z` @ `d313fee`(3.17.1)이고,
코드는 Opus 스레드가 씁니다. 스레드 "Add stretching covers to unified home"이 통합 홈의 줄(카드가 가장자리에서 접히는 것)을 고치는 중이라
그 결과 위에 얹습니다(같은 파일 `UnifiedPickRows.kt`, `UnifiedHome.kt`).

그림(실제 앱 화면 코드로 그림, 곡·목록은 지어낸 예시): 프로젝트 폴더 `home-mixes/`
`1_통합홈_커버화면.jpg`, `2_Spotify홈_커버화면.jpg`, `3_펼친화면.jpg`, `4_통합홈_끝까지.jpg`. 다시 뽑는 도구는 `home-mixes/src/`(앱에 합치지 않음).

## 0. 한 줄 요약

- Daily Mix 같은 Spotify의 "나를 위해 만든 것"은 **통합 홈의 "나를 위한 믹스" 줄에 이미 들어옵니다**(사용자 태블릿에서 확인, 1절).
  그런데 ① Siren 것·Spotify 것·YouTube Music 것이 **한 줄에 번갈아 섞여** 있어 Spotify 카드는 석 장에 한 장꼴이고, ② Spotify가
  홈 첫 화면에 실어 준 것만(구역마다 10개까지) 들어와 **Daily Mix 1~6이나 On Repeat가 다 온다는 보장이 없고**, ③ **Spotify 모드 홈에는
  이 줄이 아예 없습니다.**
- 제안: 두 홈 모두 최근 재생 바로 아래에 **"나를 위한 믹스"**(서비스가 나를 위해 만든 것)와 **"다시 듣기 믹스"**(내가 들어 온 곡으로 만든 것)
  두 줄. Spotify의 Made For You 묶음을 앱 안 웹 플레이어로 한 번 더 물어 빠진 것을 채웁니다.
- Spotify가 주지 않는 날에도 "다시 듣기 믹스"는 **Siren이 재생 기록으로 만든 믹스**로 섭니다. 이것들은 Siren 것이라고 적고, Spotify의
  이름(Daily Mix, On Repeat)을 붙이지 않습니다.
- Spotify 개발자 API 요청 +0(오히려 Spotify 플레이리스트를 열 때 1개 줄어듦). 새 라이브러리 없음.

## 1. 지금 (모드별)

| 모드 | 홈의 믹스 | 코드 |
|---|---|---|
| 통합 | 2번 줄 "나를 위한 믹스" 한 줄에 Siren 자체 믹스 4종(많이 들은 곡 믹스, 오랜만에 듣는 곡, {아티스트} 믹스, 밤에 듣던 곡), Spotify가 만든 것, YouTube Music 믹스를 번갈아 | `UnifiedPickRows.kt` `MixesRow`, `UnifiedPicks.mixes`·`mixesOf`, `UnifiedHome.kt:268` |
| Spotify | **없음.** 가까운 것은 "오늘의 추천", "회원님을 위한 최신 음악", 차트 타일 | `Home.kt` `HomePrefs.ROWS`(열두 줄), `homeSpecs` |
| YouTube Music | 그 서비스의 홈 피드 그대로(믹스 선반 포함) | 이 계획 밖 |
| 내 기기 | 없음 | 이 계획 밖 |

통합 홈의 Spotify 카드는 앱 안 웹 플레이어(사용자 본인 로그인)의 홈 답에서 옵니다: 길 `/me/home` → 질의 `home`
(`core/siren-sources/src/spotify/web.rs:304`), 읽는 곳 `home()`(`web.rs:1094`). 주인이 Spotify(`spotify:user:spotify`)이고 id가
`37i9dQZF1E`·`37i9dQZEVX`로 시작하는 플레이리스트를 `made`로 모읍니다(`put_forward`, `web.rs:1075`). 6시간 보관, 개발자 API 요청 0.

**확인한 것**

- 사용자가 보낸 태블릿(탭 S10+) 녹화, 12-25 00:24 KST, 3.17.0, 통합 홈. "나를 위한 믹스" 줄에 왼쪽부터 많이 들은 곡 믹스(Siren),
  **J-Pop 믹스(Spotify 표시)**, 다시보기 믹스(YouTube Music 표시), Jeremy Quartus 믹스(Siren), **신곡 레이더(Spotify 표시)**, 그 뒤는 화면 밖.
  최근 재생에 Daily Mix 3. → 웹 플레이어 홈 길은 사용자 계정에서 **실제로 됩니다**. `docs/PROGRESS.md` UG3에 열려 있던
  [실기기] 확인("나를 위한 믹스에 Daily Mix 같은 카드가 보이는지")은 이것으로 답이 났습니다.
- 그 줄의 뒤쪽에 Daily Mix 1~6이나 On Repeat가 있는지는 녹화로 알 수 없습니다. Spotify 카드 순서(J-Pop 믹스, 신곡 레이더)로 보면
  홈 답이 Made For You 구역을 통째로 싣지 않고 여러 구역에 흩어진 것을 준 것으로 보입니다(추정).
- 자가 진단 리포트(`selftest-reports`)는 12-20(2.8.7)이 마지막이라 "web player home" 줄이 든 것이 없습니다.

**왜 부족해 보이나 (코드)**

1. 한 줄에 세 묶음을 번갈아 놓음(`UnifiedPicks.inTurn`). 커버 화면은 한 번에 두 장 반이라 Spotify 카드가 첫 화면에 한 장.
2. `home` 질의는 `sectionItemsLimit: 10`이고 홈의 첫 쪽 구역만 받습니다. `home()`은 구역 제목을 버리고 전부 한 목록으로 폅니다.
3. Spotify 모드 홈은 `/me/home`을 묻지 않습니다.

## 2. Spotify가 만든 것을 받는 길

**공식 Web API** (developer.spotify.com, 2026-12-24~25에 읽음)

- 2024-11-27 공지: 개발 모드 앱에서 알고리즘·에디토리얼 플레이리스트, 추천, featured·category 플레이리스트가 빠짐.
- 플레이리스트 개념 문서: "Playlists owned by Spotify return `404` for their items, and Get Playlist returns only their details."
- 2026-02 변경: browse 계열 제거, 검색 `limit` 최대 10. 2026-12 변경: Development Mode → Personal tier(사용자 5명),
  쿼터는 개발자 계정 단위(`QUOTA_EXCEEDED`).
- 남아 있는 것: `/me/top/{type}`, `/me/player/recently-played`, 저장한 목록, `GET /playlists/{id}`(Spotify 것은 details만), 재생 제어.

→ 개발자 API로는 Daily Mix·On Repeat·Repeat Rewind의 **목록도 곡도 받을 수 없습니다.** 남는 길은 지금 쓰는 길 하나, 앱 안 웹 플레이어
(사용자 본인 로그인, `SpotifyWeb` 오리진 허용 목록과 브리지 nonce 그대로)입니다. 남의 토큰이나 PC 브라우저 세션 흉내는 쓰지 않습니다
(`docs/UNIFIED_GAPS_PLAN.md` §4의 선 그대로).

| 항목 | 받는 길 | 상태 |
|---|---|---|
| Daily Mix 1~6, Discover Weekly, 신곡 레이더, daylist, 즐겨 듣는 믹스(장르·아티스트·연대) | 웹 플레이어 홈 `home`(지금) + Made For You 묶음(HM2, 새로) | 홈: 사용자 태블릿에서 일부 확인. 묶음: **본 적 없음, 폰에서만 알 수 있음** |
| On Repeat, Repeat Rewind, "20xx년 내가 많이 들은 곡", 타임캡슐 | 같은 두 길 | **본 적 없음.** 홈 답이나 묶음 답에 실리는지 폰에서만 알 수 있음 |
| 카드 안의 곡 목록 | 웹 플레이어 `fetchPlaylist` | 됨(지금은 개발자 API를 먼저 묻고 404 뒤에 웹으로 가서 요청 1개가 헛나감 → HM3에서 고침) |
| 카드 재생 | 지금처럼 컨텍스트 uri | 됨(사용자 최근 재생에 Daily Mix 3) |
| 못 받을 때 | Siren이 재생 기록(`RecapStore`)으로 만든 믹스 | 이미 있음: 많이 들은 곡 믹스(최근 3개월, On Repeat 격), 오랜만에 듣는 곡(다섯 번 이상 듣고 두 달 넘게 안 들은 곡, Repeat Rewind 격) |

폰에서만 알 수 있는 것(6절의 [실기기]로): 묶음 질의가 답하는지, On Repeat·Repeat Rewind가 어디에 실리는지, 그 `format` 값.

## 3. 제안: 줄과 순서

**통합 홈** (열두 줄 → 열세 줄)

1 최근 재생 · **2 나를 위한 믹스** · **3 다시 듣기 믹스(새 줄)** · 4 기분에 맞춰 · 5 최근·많이 들은 곡 · 6 빠른 선곡 · 7 추천 플레이리스트 ·
8 플레이리스트 · 9 새로 나온 음악 · 10 오늘의 추천 · 11 좋아할 만한 아티스트 · 12 차트 · 13 최근 추가한 음악

**Spotify 홈** (두 줄이 새로 생김)

1 최근 재생 · **2 나를 위한 믹스(새)** · **3 다시 듣기 믹스(새)** · 4 오늘의 추천 · 5 회원님을 위한 최신 음악 · … (그 뒤는 지금 순서 그대로)

| 줄 | 담는 것 | 표시 |
|---|---|---|
| 나를 위한 믹스 | 서비스가 나를 위해 고른 것. Spotify: Daily Mix, Discover Weekly, 신곡 레이더, daylist, 즐겨 듣는 믹스. YouTube Music(통합만): 내 슈퍼믹스, 디스커버 믹스, 새 음악 믹스, 나만의 믹스. Siren 것은 이 줄에서 빠짐 | 통합에서는 재생 순서의 소스 차례로 번갈아, 카드마다 소스 표시. Spotify 홈은 표시 없음 |
| 다시 듣기 믹스 | 내가 들어 온 곡으로 만든 것. Siren 자체 4종, Spotify: On Repeat, Repeat Rewind, "20xx년 내가 많이 들은 곡", 타임캡슐. YouTube Music(통합만): 다시보기 믹스 | Siren 것 먼저, 서비스 것과 번갈아. Siren 것은 소스 표시 없이 줄에 "Siren · …"(지금 카드 그대로) |

- 무엇인지 가려내지 못한 Spotify 플레이리스트는 "나를 위한 믹스"에 둡니다(틀려도 사라지지 않게).
- 줄 이름은 사용자 말 그대로 "다시 듣기 믹스". 영어 "Replay mixes", 일본어 "リプレイミックス".
- Spotify가 아무것도 주지 않으면: 통합은 "나를 위한 믹스"에 YouTube Music 것만(그것도 없으면 줄 없음), Spotify 홈은 그 줄 없음.
  "다시 듣기 믹스"는 Siren 것으로 섭니다(곡이 5개 못 되는 믹스는 지금처럼 없음).

**정해짐 (사용자 카드 2026-12-25 02:51 KST "믹스 두 줄")**: ① 믹스 두 줄. 만드는 것은 HM1~HM3입니다.
고르지 않은 것: ② 두 줄 + Spotify 홈의 다른 추천 줄(즐겨 듣는 믹스, 추천 스테이션 등을 Spotify가 붙인 이름 그대로) ③ 지금처럼 한 줄.
HM4는 ②를 위한 것이라 만들지 않습니다(나중에 원하면 그때).

## 4. 만드는 법 (코드 쓰는 스레드용)

### HM1 코어: 홈 답을 둘로 가름 (`core/siren-sources/src/spotify/web.rs`)

- `put_forward`에 `Put::Again`을 더하고 `home()`의 답에 `again` 목록을 더합니다(`made`, `lists`, `shape`는 그대로).
- 가르는 차례(주인이 Spotify인 플레이리스트만): ⓐ `format`이 그것을 말하면 그대로. 실제 값은 **본 적이 없으므로** 표 하나로 두고
  모르는 값은 건너뜁니다. ⓑ id가 `37i9dQZF1Ep`로 시작하면 `Again`(On Repeat·Repeat Rewind의 id가 이렇게 시작한다는 것은 Spotify
  커뮤니티 글들에서 본 것이고 공식 문서가 아님). ⓒ 그 밖의 `37i9dQZF1E`·`37i9dQZEVX`는 지금처럼 `Made`.
- 자가 진단용 `shape`에 만든 것마다 `format`과 id 앞 11자를 더합니다. 이름과 전체 id는 넣지 않습니다(리포트는 공개 브랜치).

### HM2 코어: Made For You 묶음을 한 번 더 물음

- 새 길 `/me/made` → `Plan::library`(로그인 필요). 질의 이름 `browsePage`, 변수
  `{uri: "spotify:page:0JQ5DAt0tbjZptfcdMSKl3", pagePagination: {offset: 0, limit: 10}, sectionPagination: {offset: 0, limit: 20}}`,
  `learn: "/genre/0JQ5DAt0tbjZptfcdMSKl3"`. 기본 해시는 없고, 보관함 질의처럼 페이지가 스스로 물을 때 배웁니다.
- **질의 이름·변수·답 모양은 본 적 없는 추정입니다**(그 id가 Made For You 카테고리라는 것만 커뮤니티 글에서 확인). 그래서 읽는 코드는
  "구역 → 항목 → Playlist"를 느슨하게 찾고, 아니면 조용히 빈 답을 냅니다. 못 배우거나 모양이 다르면 화면은 지금과 같습니다(오류 표시 없음).
- 가르는 것은 HM1과 같은 함수. `browse.rs`: `is_web_first`에 넣어 개발자 API로 가지 않게 하고, 보관은 `/me/*` 규칙 그대로 6시간.
- 홈 답과 합칠 때 uri로 한 번씩, 묶음의 순서를 앞에 둡니다(Daily Mix가 1번부터 차례로 오게).
- 자가 진단에 "web player made-for-you" 줄(PASS 하나 이상, WARN 0개, 구역 `shape`).

### HM3 화면

- `UnifiedPicks.kt`: `SpotifyHome(made, again, lists)`. `mixesOf`는 서비스 것만. 새 `againOf(p, s)` = Spotify `again` + YouTube Music의
  다시보기 믹스. YouTube Music 쪽을 가려낼 id는 녹화된 피드(`next/src/test/resources/ytm/`)에 없어 **모릅니다**: 실제 피드에서 그 믹스의
  id를 본 뒤에 가르고, 그 전에는 YouTube Music 것을 전부 "나를 위한 믹스"에 둡니다(이름 글자로 가르지 않음).
- `UnifiedHome.kt`: `UnifiedRow.AGAIN`(`R.string.home_again`)을 `MIXES` 바로 뒤에, 기본 켬. 순서를 바꿔 둔 사용자(`uhome_order`)에게도
  `MIXES` 바로 뒤에 끼웁니다. 줄을 그리는 것은 `MixesRow` 하나로 두 줄 다(구현 하나): `MIXES`는 `own` 없이, `AGAIN`은 `own` + `againOf`.
- `Home.kt`(Spotify 홈): `HomePrefs.ROWS`에 `"made"`, `"again"`을 `"recent"` 뒤에 넣고 `HomePage`의 `when (key)`에 두 줄.
  데이터는 통합과 같은 곳(`UnifiedPicks.spotifyHome`, `mixes`)에서. Spotify 홈의 Siren 믹스는 Spotify 곡만으로 만듭니다
  (`mixes(ctx, only = Source.SPOTIFY)`). 카드에 소스 표시 없음.
- `browse.rs`: Spotify가 주인인 플레이리스트 쪽(`/playlists/{id}`, id가 `37i9dQZ`로 시작)은 웹 플레이어 먼저. 공식 문서가 곡을 주지
  않는다고 하므로 `is_mine`에서 빼고 `is_web_first`로 → 열 때마다 개발자 요청 1개 절약. 웹이 못 주면 지금처럼 개발자 API(details).
- 설정 > 홈의 줄 스위치·순서에 새 줄. 문자열은 영어·한국어·일본어 세 파일.

**요청 수**

| | 개발자 API | 웹 플레이어 질의 |
|---|---|---|
| 통합 홈 첫 열기 | 7 이하 그대로(+0) | `home` 1(지금) + `browsePage` 1, 6시간에 한 번 |
| 통합 홈 다시 열기 | 0 그대로 | 0 |
| Spotify 홈 | +0 | 위와 같음(통합과 보관을 같이 씀) |
| Spotify가 만든 플레이리스트 열기 | 1 → 0 | 1 그대로 |

### HM4 (만들지 않음: ②를 고르지 않음) Spotify 홈의 다른 구역

`home()`의 답에 `sections: [{title, uri, items}]`(제목은 `data.title.transformedLabel`, 모양은
`next/src/test/resources/spotify-open/home.json`). 통합은 지금 꺼져 있는 `YTM_REST`와 같은 방식의 `SPOTIFY_REST`, Spotify 홈은 믹스 두 줄
아래. 제목은 Spotify가 준 그대로, 줄 제목에 Spotify 표시. 믹스 두 줄과 최근 재생에 이미 나온 것은 뺍니다.

## 5. 시험

- 코어: 가르기(`format` 표, id 접두 셋, 모르는 `format`, 주인이 Spotify가 아닌 것), `browsePage` 읽기(지어낸 답, 모양이 다른 답은 빈 답),
  홈과 묶음 합치기(순서, 중복 없음), `is_web_first`·`fresh_ms`.
- 화면(`UnifiedHomePageTest`): 열세 줄과 순서, `AGAIN`에 Siren 것이 먼저이고 서비스 카드에 표시, 웹이 아무것도 안 줘도 `AGAIN`이 Siren
  것으로 서는지, `MIXES`가 YouTube Music 것만으로 서거나 없어지는지, 순서를 바꿔 둔 사용자에게 새 줄이 `MIXES` 뒤에 끼는지.
  "첫 열기 7개 이하, 다시 열기 0"은 그대로 지킵니다. 열두 줄을 적어 둔 시험은 열세 줄로 고칩니다(줄이 늘어서 바뀌는 것, 약화 아님).
- 화면(Spotify 홈): 두 줄, 웹이 로그아웃이면 "나를 위한 믹스" 없음과 "다시 듣기 믹스"는 Siren 것만, Siren 믹스에 다른 소스 곡이 없음.
- 사용자가 본 것의 회귀 시험: 홈 답에 J-Pop 믹스·신곡 레이더만 있어도 묶음 답의 Daily Mix 1~6이 "나를 위한 믹스" 앞에 차례로 섬.

## 6. [실기기] (빌드를 받은 뒤, 한 번에 하나씩)

1. 통합 홈과 Spotify 홈에 두 줄이 보이는지, Daily Mix가 1번부터 차례로 있는지.
2. On Repeat·Repeat Rewind가 "다시 듣기 믹스"에 있는지(없으면 "나를 위한 믹스"에 섞였는지, 아예 없는지).
3. 카드를 눌러 곡 목록이 열리고 재생되는지.

자가 진단은 먼저 부탁하지 않습니다. 2가 "아예 없음"일 때만 한 번 부탁합니다("web player home", "web player made-for-you" 두 줄).

## 7. 하지 않는 것

- 남의 토큰, 남의 세션 헤더, 프록시·VPN 없음. 개발자 API로 돌아가는 길(추천 엔드포인트 등)도 없음.
- Siren이 만든 믹스에 Spotify의 이름(Daily Mix, On Repeat, Repeat Rewind)을 붙이지 않음. Spotify가 준 카드에만 그 이름이 보임.
- 새 라이브러리·크레이트 없음. YouTube Music 모드와 내 기기 모드의 홈은 그대로.
- 제안만(이번 범위 밖): 재생 기록이 얕은 새 설치에서 Spotify의 `/me/top/tracks`(홈이 이미 묻는 것)로 "요즘 자주 듣는 곡" 믹스를 만드는 것.
