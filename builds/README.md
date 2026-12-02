# Siren 빌드 목록

모든 디버그 APK의 버전 이름과 내려받기 링크입니다. 최신이 위에 있습니다. 시각은 한국 시간입니다.

- 버전 이름: `0.<묶음>.<번호>`. 큰 작업 묶음마다 가운데 숫자가 오르고, 그 안에서 빌드마다 끝 숫자가 오릅니다.
  끝 숫자는 빌드 번호에서 나오므로 실패한 빌드 자리는 건너뜁니다.
- 빌드 번호: GitHub Actions debug-apk 실행 번호(앱의 versionCode). 겹치지 않고 계속 커집니다.
- 앱 안에서는 설정 > 정보(About)와 업데이트 화면에 버전 이름이 보입니다. 0.9.32(빌드 283)부터입니다. 그 전 APK는 앱 안에 1.0.0(빌드 271까지) 또는 0.1.0-dev.<빌드>(빌드 272~282)로 보이고, 여기 이름은 나중에 붙인 것입니다.
- 꼬리표: `design` = 디자인(D) 브랜치 빌드(중단됨), `i1` = 아이콘 브랜치 빌드, `local` = PC에서 만든 빌드, 그 밖의 꼬리표 = 그 작업 브랜치에서 따로 돌린 빌드. 꼬리표 없음 = 통합 브랜치 빌드.
- 요약은 그 빌드에 들어간 가장 최근 커밋의 제목입니다.


## 0.9 — 영상 자막·블로그 가사, 분할 화면 다듬기, 버전 관리

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.9.58 | 309 | 12-02 11:12 | `3b4bfa4` | U1-fb: short two-column windows cap the lyric preview rows and close up the card; badge stays on the lyrics page | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.58-3b4bfa4.apk) |
| 0.9.57 | 308 | 12-02 11:11 | `17f65eb` | U1-fb: clearer frost: about half the tint over a 1.5x saturated, lifted blur; wash colours held bright; no moving blur on Android 12/13 | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.57-17f65eb.apk) |
| 0.9.56 | 307 | 12-02 11:10 | `ea1e074` | U1-fb: cover fills the width with no mirror reserve, cover screen and inner upright | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.56-ea1e074.apk) |
| 0.9.55 | 306 | 12-02 11:06 | `602556e` | U1-fb: title stops short of the ⋮ button; tests follow + at the transport row's end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.55-602556e.apk) |
| 0.9.54 | 305 | 12-02 11:01 | `09486ca` | U1-fb: the now-playing strip follows the light theme; the plateau's cover wash is stronger | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.54-09486ca.apk) |
| 0.9.53 | 304 | 12-02 11:00 | `ac44fdd` | U1-fb: the preview lyric line is left-aligned and a step smaller (20sp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.53-ac44fdd.apk) |
| 0.9.52 | 303 | 12-02 10:59 | `8313570` | U1-fb: the preview lyric line is left-aligned and a step smaller (20sp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.52-8313570.apk) |
| 0.9.51 | 302 | 12-02 10:58 | `bebb072` | U1-fb: the phone cover always spans its column (no smaller square between gutters on short screens) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.51-bebb072.apk) |
| 0.9.50 | 301 | 12-02 10:58 | `d049105` | U1-fb: a tall phone's cover sits lower (the share above it follows the free height for the width); mirror frame test measures the mirror without the lyric line | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.50-d049105.apk) |
| 0.9.49 | 300 | 12-02 10:57 | `16f3119` | U1-fb: a tall phone's cover sits lower (the share above it follows the free height for the width); mirror frame test measures the mirror without the lyric line | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.49-16f3119.apk) |
| 0.9.48 | 299 | 12-02 10:54 | `0f833fb` | U1-fb: the strip keeps the preview's place when a pane opens; only the card moves | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.48-0f833fb.apk) |
| 0.9.47 | 298 | 12-02 10:52 | `d4c6451` | U1-fb: the artist page fades through its rebuild when the split opens or closes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.47-d4c6451.apk) |
| 0.9.46 | 297 | 12-02 10:51 | `a3e6675` | U1-fb: quality badge shows the song's own codec and quality; a fuller sound sheet; add gets its own button, more becomes a vertical ⋮ on the title row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.46-a3e6675.apk) |
| 0.9.45 | 296 | 12-02 10:51 | `5d6d7d0` | U1-fb: quality badge shows the song's own codec and quality; a fuller sound sheet; add gets its own button, more becomes a vertical ⋮ on the title row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.45-5d6d7d0.apk) |
| 0.9.44 | 295 | 12-02 10:47 | `ec2ffc8` | U1-fb: search's genre tiles get a tilted cover from the genre's songs (same search as Explore's genre row) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.44-ec2ffc8.apk) |
| 0.9.43 `l4tmo2` | 294 | 12-02 10:47 | `37dac45` | L1-H: per-engine LyricsWeb.probe for the self test, pages named by their site (og:site_name) instead of the address, Lyrics.sourceLine for the line above the lyrics | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.43-l4tmo2-37dac45.apk) |
| 0.9.42 | 293 | 12-02 10:45 | `b9b6ad4` | U1-fb: wide mirrors go on in the cover's edge colour, the side ones melt over a longer run | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.42-b9b6ad4.apk) |
| 0.9.40 | 291 | 12-02 10:40 | `79b43d3` | U1-fb: no grain on any glass (blur, tint and the cover's wash only) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.40-79b43d3.apk) |
| 0.9.39 | 290 | 12-02 10:32 | `5aca89e` | U1-fb: test that the mirror carries a framed cover's edge on (Fold unfolded, preview and lyrics) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.39-5aca89e.apk) |
| 0.9.38 | 289 | 12-02 10:30 | `c76d2b3` | U1-fb: side panel title row keeps clear of the progress bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.38-c76d2b3.apk) |
| 0.9.37 | 288 | 12-02 10:30 | `3dfed63` | U1-fb: side panel title row keeps clear of the progress bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.37-3dfed63.apk) |
| 0.9.36 | 287 | 12-02 10:22 | `2725cc8` | U1-fb: the plateau follows the theme: light frost with dark controls in the light theme | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.36-2725cc8.apk) |
| 0.9.35 | 286 | 12-02 10:19 | `0c982ff` | U1-fb: in the side panel the lyrics grow within the panel; the pages beside it stay still | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.35-0c982ff.apk) |
| 0.9.34 | 285 | 12-02 10:18 | `0ed1699` | U1: build list says from which build the app shows its milestone version | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.34-0ed1699.apk) |
| 0.9.33 | 284 | 12-02 10:17 | `fae8b01` | U1-fb: the bottom bar keeps its height in search (it dropped from 66 to 58dp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.33-fae8b01.apk) |
| 0.9.32 | 283 | 12-02 10:17 | `932c5ce` | U1: debug APK versions by milestone (0.<minor>.<patch>, .github/versions.tsv), build list grouped by milestone | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.32-932c5ce.apk) |
| 0.9.31 | 282 | 12-02 10:16 | `b389797` | U1-fb: explore covers keep their size when the player's side panel opens, as home's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.31-b389797.apk) |
| 0.9.30 | 281 | 12-02 10:14 | `282d68b` | U1-fb: side panel lyrics full screen test ends above the transport too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.30-282d68b.apk) |
| 0.9.29 | 280 | 12-02 10:14 | `a170ae6` | U1: record the strip change's final shape in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.29-a170ae6.apk) |
| 0.9.28 | 279 | 12-02 10:13 | `e24e2b8` | U1-fb: tablet row's search sits in the tab pill as its last slot, not a circle beside it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.28-e24e2b8.apk) |
| 0.9.27 | 278 | 12-02 10:10 | `691b7cf` | U1-fb: test that the side panel's cover spans the panel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.27-691b7cf.apk) |
| 0.9.26 | 277 | 12-02 10:11 | `5fcbb8f` | U1-fb: test that the side panel's cover spans the panel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.26-5fcbb8f.apk) |
| 0.9.23 | 274 | 12-02 10:08 | `1957d6c` | U1-fb: glass grain is a faint film grain at screen resolution, the blur lifts saturation | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.23-1957d6c.apk) |
| 0.9.22 | 273 | 12-02 10:06 | `d303e2e` | U1-fb: dragging the side panel down widens the pages with the finger; the close runs on from there | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.22-d303e2e.apk) |
| 0.9.21 | 272 | 12-02 10:05 | `ac32cda` | U1: version every debug APK as 0.1.0-dev.<run> and keep a build list on u1-shots | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.21-ac32cda.apk) |
| 0.9.20 | 271 | 12-02 10:05 | `e9d0107` | U1: strip lines scroll only on the cover page; cover screen keeps the 64dp strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.20-e9d0107.apk) |
| 0.9.19 | 270 | 12-02 10:04 | `da3c717` | U1-fb: a sung line lets go of its focus over a moment while the next one takes it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.19-da3c717.apk) |
| 0.9.18 `daswm8` | 269 | 12-02 10:04 | `715e352` | U1-fb: own Client ID per friend (switching signs in again and drops the old app's wait, 5-minute guide), web player as a stand-in for catalog answers while Spotify asks the app to wait | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.18-daswm8-715e352.apk) |
| 0.9.17 | 268 | 12-02 09:59 | `4ca8c37` | U1-fb: album colour wash covers the whole screen behind home and explore, fixed while scrolling, no edge | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.17-4ca8c37.apk) |
| 0.9.16 | 267 | 12-02 09:58 | `6456b72` | U1-fb: in the split, back goes back in the explorer before closing the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.16-6456b72.apk) |
| 0.9.15 | 266 | 12-02 09:56 | `f3f48f4` | U1: the taller strip grows into the room under the transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.15-f3f48f4.apk) |
| 0.9.14 | 265 | 12-02 09:56 | `e46f110` | L1-H: lyrics info names the web page's site (blog id) instead of "Web", in the short list too; its line opens the page | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.14-e46f110.apk) |
| 0.9.13 | 264 | 12-02 09:55 | `1cae31a` | U1-fb: SongInfoPanel compiles again (idOf's doc and @JvmStatic back on idOf) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.13-1cae31a.apk) |
| 0.9.8 | 259 | 12-02 09:48 | `1ae5951` | U1: phone strip names the output on its top line, lines scroll, strip 72dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.8-1ae5951.apk) |
| 0.9.7 | 258 | 12-02 09:37 | `527ce30` | U1-fb: test: catalog TTL checked on top tracks (30 min) and release lists (12 h, since 0c2395f) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.7-527ce30.apk) |
| 0.9.6 | 257 | 12-02 09:27 | `76e31f0` | L1-H: wip: compact lyrics info sheet, Bugs, yure.me folded into the web search | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.6-76e31f0.apk) |
| 0.9.5 | 256 | 12-02 09:22 | `ca751e6` | U1-fb: test: catalog TTL checked on top tracks (30 min) and release lists (12 h, since 0c2395f) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.5-ca751e6.apk) |
| 0.9.4 | 255 | 12-02 09:20 | `14180cd` | L1-H: yure.me lyrics read from the page's Next.js data stream, not its script strings ($L9 and the menu were shown) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.4-14180cd.apk) |
| 0.9.3 | 254 | 12-02 09:19 | `4f13bbe` | U1-fb: home gets the playing album's colour wash, same as Explore (one Settings switch) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.3-4f13bbe.apk) |
| 0.9.2 | 253 | 12-02 09:18 | `c921001` | U1-fb: home gets the playing album's colour wash, same as Explore (one Settings switch) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.2-c921001.apk) |
| 0.9.1 | 252 | 12-02 09:15 | `fdedf56` | L1-H: Korean lines burned into a fan lyric video, read on the phone (PaddleOCR via ONNX Runtime) and put on synced lyrics by time | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.9.1-fdedf56.apk) |

## 0.8 — D 빌드 중단, 유리 카드·반사 상시, 거울 배경

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.8.52 | 251 | 12-02 09:12 | `0c2395f` | U1-fb: artist discography starts from albums already saved (no requests), release lists kept two weeks, no raw quota text, retry keeps Spotify's wait | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.52-0c2395f.apk) |
| 0.8.51 | 250 | 12-02 08:55 | `2a6ab1a` | U1-fb: test: the kept tablet row beside a wide panel is checked clear of it, as assertBottomRowBesidePanel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.51-2a6ab1a.apk) |
| 0.8.50 | 249 | 12-02 08:48 | `1759757` | U1-fb: the side panel opening resizes explore's covers in place instead of building the rows again; tablet row test follows the kept tablet row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.50-1759757.apk) |
| 0.8.49 | 248 | 12-02 02:16 | `115dd8c` | U1-fb: test: singles are looked for in the merged discography rail | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.49-115dd8c.apk) |
| 0.8.48 | 247 | 12-02 02:15 | `a1d1578` | U1-fb: the moving split is back: pages narrow and widen with the panel, tiles glide; every page rebuilt at the start | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.48-a1d1578.apk) |
| 0.8.47 | 246 | 12-02 02:16 | `cf6d683` | U1-fb: split opening: the pages take their new layout at once; only the area the panel comes over keeps the old still | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.47-cf6d683.apk) |
| 0.8.46 | 245 | 12-02 02:11 | `9f1cb4f` | U1-fb: where the melt runs on past the cover, the cover ends on a whole pixel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.46-9f1cb4f.apk) |
| 0.8.45 | 244 | 12-02 02:09 | `ab35f61` | U1-fb: a narrow player gives play back some of its new size so like / more keep 8dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.45-ab35f61.apk) |
| 0.8.44 | 243 | 12-02 02:08 | `16b4271` | L1-H: &sim; reads as ~ (how lyrics use it) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.44-16b4271.apk) |
| 0.8.43 | 242 | 12-02 02:06 | `72c7537` | U1-fb: the artist's releases are one Discography rail, newest first, with kind chips; a short list is topped up by search | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.43-72c7537.apk) |
| 0.8.42 | 241 | 12-02 02:04 | `83c9fa7` | U1-fb: artist singles and EPs go to their own rail by each release's type; the artist's releases are paged to the end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.42-83c9fa7.apk) |
| 0.8.41 | 240 | 12-02 02:01 | `acfce38` | U1-fb: the mirror's melt past the cover samples inside its half-covered last column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.41-acfce38.apk) |
| 0.8.40 | 239 | 12-02 02:00 | `4f6027c` | U1-fb: cover screen lyrics: transport comes down to the foot; bigger phone transport; lyrics actions move from More to the Aa menu | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.40-4f6027c.apk) |
| 0.8.39 | 238 | 12-02 01:59 | `e450804` | L1-H: yure.me translations as a lyrics source (after Namuwiki) and every entity in a source's lines decoded | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.39-e450804.apk) |
| 0.8.38 | 237 | 12-02 01:56 | `3fa494b` | U1-fb: lyric lines end above the foot's Aa / Sing row; translations decode named HTML entities | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.38-3fa494b.apk) |
| 0.8.37 | 236 | 12-02 01:53 | `5a3bf27` | U1-fb: no thin line where the cover meets its mirrored melt on a half that is not a whole pixel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.37-5a3bf27.apk) |
| 0.8.36 | 235 | 12-02 01:43 | `8ddb88f` | U1-fb: album accent on a dark theme stays at or above 75% brightness after 8-bit rounding (AccentTest: 0.749) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.36-8ddb88f.apk) |
| 0.8.35 | 234 | 12-02 01:40 | `c46c0d9` | U1-fb: split open/close swaps the still for the rebuilt pages in one frame, no black (looked like a reload) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.35-c46c0d9.apk) |
| 0.8.34 | 233 | 12-02 01:36 | `5a84206` | U1-fb: the lyrics buttons test reads them after a frame is drawn | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.34-5a84206.apk) |
| 0.8.33 | 232 | 12-02 01:35 | `3c0399a` | U1-fb: tablet bottom row stays the same size: as tall as the phone's tab bar (66dp, wider tabs) and kept beside the player's side panel instead of turning into the phone bar (user 2026-12-01, "태블릿 모드 하단바 크기변경하지 말고 큰채로 고정") | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.33-3c0399a.apk) |
| 0.8.32 | 231 | 12-02 01:31 | `1b065e8` | U1-fb: tablet music bar fixed at the bottom row's right end | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.32-1b065e8.apk) |
| 0.8.31 | 230 | 12-02 01:29 | `61bebe4` | U1-fb: album accent on a light theme stays at or under 78% brightness after 8-bit rounding (AccentTest failed at 0.7804) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.31-61bebe4.apk) |
| 0.8.30 | 229 | 12-02 01:28 | `cf043e9` | U1-fb: bottom bar follows the One UI 9.5 recording: the selection jumps to the tapped tab in one frame (no fade, no press mark) and the search morph takes 280 ms (user 2026-12-01, "우측 9.5 하단바 참고") | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.30-cf043e9.apk) |
| 0.8.29 | 228 | 12-02 01:27 | `3a33492` | U1-fb: cover screen lyrics: Sing and the lyrics buttons sit in a row just above the kept transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.29-3a33492.apk) |
| 0.8.28 | 227 | 12-02 01:22 | `f2b574d` | U1-fb: melt tests look where the melt now ends, past the cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.28-f2b574d.apk) |
| 0.8.27 | 226 | 12-02 01:22 | `e22a208` | U1-fb: bottom bar tabs behave like One UI's: a tap switches at once (no lens sliding across the bar) with a short fade, a soft press highlight under the finger, sliding off a tab chooses nothing (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.27-e22a208.apk) |
| 0.8.26 | 225 | 12-02 01:17 | `f7cec16` | U1-fb: tests follow unfold-to-whole-window and the cover screen's kept transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.26-f7cec16.apk) |
| 0.8.25 | 224 | 12-02 01:16 | `75770dd` | U1-fb: tests follow unfold-to-whole-window and the cover screen's kept transport | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.25-75770dd.apk) |
| 0.8.24 | 223 | 12-02 01:15 | `5e6f9eb` | U1-fb: no line between settings rows with icons, like One UI; lists without icons keep their lines (user 2026-12-01 picked B) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.24-5e6f9eb.apk) |
| 0.8.23 | 222 | 12-02 01:14 | `f2f9efe` | U1-fb: the cover's melt goes over the lyrics' side; the cover keeps its whole half | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.23-f2f9efe.apk) |
| 0.8.22 | 221 | 12-02 01:14 | `0c54987` | U1-fb: settings icons are One UI's: a full circle in the item's own colour with a white icon (user 2026-12-01 picked B) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.22-0c54987.apk) |
| 0.8.21 | 220 | 12-02 01:11 | `3eb4240` | U1-fb: card transport never closer than the buttons' halves | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.21-3eb4240.apk) |
| 0.8.20 | 219 | 12-02 01:10 | `9ecde1b` | U1-fb: settings rows show their current value under the title in the accent colour, no chevron (One UI; user 2026-12-01 picked B); a slider's number stays at the right | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.20-9ecde1b.apk) |
| 0.8.19 | 218 | 12-02 01:10 | `f4b8067` | L1-H: web search diagnostic line compiles (nullable log) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.19-f4b8067.apk) |
| 0.8.18 | 217 | 12-02 01:07 | `cbd2d0b` | U1-fb: kept transport on the phone-size lyrics page; unfold restore decided by the screen's width | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.18-cbd2d0b.apk) |
| 0.8.17 | 216 | 12-02 01:06 | `343bd23` | U1-fb: the settings switch is One UI's: 32x20dp capsule track, plain 16dp thumb 2dp inside, no ring or shadow (user 2026-12-01, "원ui 실제 토글 사용") | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.17-343bd23.apk) |
| 0.8.15 | 214 | 12-02 01:04 | `3b9fe4d` | U1-fb: CI fixes after the feedback batch: lyrics buttons only with lyrics, compact sheet transport keeps its size, landscape card spacing, unfold restore only after a rotation; tests follow | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.15-3b9fe4d.apk) |
| 0.8.14 | 213 | 12-02 01:05 | `edd2418` | U1-fb: lyrics providers in a list dragged by the handle into the order they are asked, each with its switch (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.14-edd2418.apk) |
| 0.8.12 | 211 | 12-02 00:59 | `ad97686` | U1-fb: the lyrics page's full screen keeps previous / play / next at its foot | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.12-ad97686.apk) |
| 0.8.11 | 210 | 12-02 00:58 | `2c54dd7` | U1-fb: Settings > Content lists every home row with a switch (recap, recently played, today's picks, new music, playlists, heard, liked, saved albums, artists, artists' records, new albums, charts) (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.11-2c54dd7.apk) |
| 0.8.10 | 209 | 12-02 00:57 | `38a4651` | U1-fb: Settings > Content lists every home row with a switch (recap, recently played, today's picks, new music, playlists, heard, liked, saved albums, artists, artists' records, new albums, charts) (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.10-38a4651.apk) |
| 0.8.9 | 208 | 12-02 00:57 | `a9238a5` | U1-fb: unfolding from the cover screen's player keeps the player full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.9-a9238a5.apk) |
| 0.8.8 | 207 | 12-02 00:56 | `4efaef3` | U1-fb: accent colour gets Custom (RGB sliders with a swatch and hex code) and Album (follows the playing cover's colour, readable on the theme; grey covers keep the default) (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.8-4efaef3.apk) |
| 0.8.7 | 206 | 12-02 00:56 | `1f764c8` | U1-fb: cover on its side a little smaller; album/artist from the full window open beside the player in the split | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.7-1f764c8.apk) |
| 0.8.6 | 205 | 12-02 00:54 | `33c271c` | U1-fb: quick skips no longer mix one song's title with another's artist; lyrics settings button beside Sing; lyrics-to-queue button beside the cover; bigger transport icons | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.6-33c271c.apk) |
| 0.8.5 | 204 | 12-02 00:55 | `b49e688` | U1-fb: remove the paused cover shrink, the reflection sliders (strength, background blur, song change), bit-perfect USB output and the Hi-Res cover glow (user 2026-12-01: tuning aids and unwanted features); stored values are no longer read; tests follow (the slider-drag rebuild test goes with the slider) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.5-b49e688.apk) |
| 0.8.4 | 203 | 12-02 00:52 | `d003e06` | U1-fb: feedback batch: preview line band removed, song info refills after a rate limit and finds other-source songs, Sing keeps the line in place, flat badge, bigger transport, leaner more menu, sync tuning keeps the menu open | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.4-d003e06.apk) |
| 0.8.3 | 202 | 12-02 00:51 | `50e093b` | U1-fb: glass is always the frosted blur: no transparency or glass effect setting, the tab capsule and the switch thumb no longer swell like liquid glass (user 2026-12-01); the glass note's test goes with the note | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.3-50e093b.apk) |
| 0.8.2 | 201 | 12-02 00:49 | `084bf86` | U1-fb: reflectionIsSmooth looks at a 10dp top band (ratio rule); limits unchanged | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.2-084bf86.apk) |
| 0.8.1 | 200 | 12-02 00:48 | `82e4b93` | D: Siren D is dropped (user 2026-12-01 15:43): Siren keeps only the frosted glass, the Explore album wash and the lyrics test isolation; the One UI switch and the D-only tokens go back out (switch and token tests removed with them) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.8.1-82e4b93.apk) |

## 0.7 — Apple Music 비공식 연동

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.7.18 | 199 | 12-02 00:47 | `023dca4` | D3: bottom bar and header springs back to Siren's tuned values (the softer M3E springs read as lag on device) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.18-023dca4.apk) |
| 0.7.17 `design` | 198 | 12-02 00:47 | `64ad593` | D3: bottom bar and header springs back to Siren's tuned values (the softer M3E springs read as lag on device) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.17-design-64ad593.apk) |
| 0.7.16 `design` | 197 | 12-02 00:46 | `40bb33c` | D: lyrics line test: no device player left from an earlier test reports position 0 into the test's song (the 22 s player poll read it) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.16-design-40bb33c.apk) |
| 0.7.15 `design` | 196 | 12-02 00:40 | `3494528` | D: lyrics line test: no device player left from an earlier test reports position 0 into the test's song (the 22 s player poll read it) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.15-design-3494528.apk) |
| 0.7.14 | 195 | 12-02 00:34 | `6a03d86` | U1-fb: draw the pre-dithered mirror strips without a second dither | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.14-6a03d86.apk) |
| 0.7.13 `design` | 194 | 12-02 00:31 | `835b863` | D: the reload check also says where the song position went on the way (lyrics off, cache cleared, device player) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.13-design-835b863.apk) |
| 0.7.12 | 193 | 12-02 00:26 | `dbdef65` | U1-fb: blurred backdrop at 128px so the melted mirror's lower part stays smooth | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.12-dbdef65.apk) |
| 0.7.11 `design` | 192 | 12-02 00:22 | `c2570e1` | D: the reload check after a cleared lyrics cache says what the line was read from (position, offset, lines) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.11-design-c2570e1.apk) |
| 0.7.10 | 191 | 12-02 00:19 | `d4905c4` | U1-fb: reflection always on; remove the Automatic/Always/Never choice | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.10-d4905c4.apk) |
| 0.7.9 | 190 | 12-02 00:15 | `7918ddf` | U1-fb: aspect test measures the cover unpaused; diagnostics for reflectionIsSmooth | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.9-7918ddf.apk) |
| 0.7.8 | 189 | 12-02 00:10 | `d5fcf3a` | U1-fb: plateau = cover width on upright inner screens; phone column only from 560dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.8-d5fcf3a.apk) |
| 0.7.7 | 188 | 12-02 00:04 | `f3bee29` | U1-fb: plateau = cover width on upright inner screens; phone column only from 560dp | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.7-f3bee29.apk) |
| 0.7.6 | 187 | 12-02 00:02 | `e48a0d1` | L1: a fresh Genius / YouTube translation lookup counts as this run's ask (no second ask overwriting its diagnostic) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.6-e48a0d1.apk) |
| 0.7.5 `design` | 186 | 12-01 23:58 | `589c439` | M2: record the unofficial Apple Music route and its device checklist in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.5-design-589c439.apk) |
| 0.7.4 | 185 | 12-01 23:56 | `7def615` | L1: the retry test's article lists its credits like a song article | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.4-7def615.apk) |
| 0.7.3 | 184 | 12-01 23:52 | `9a247cf` | L1: official YouTube captions as lyrics and translation (after Namuwiki, before Genius) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.3-9a247cf.apk) |
| 0.7.2 | 183 | 12-01 23:51 | `ff02c03` | U1-fb: tall-gutter covers keep the card and controls in the cover's column (plateau width = album width on 4:3 / square inner screens held upright); tests for the side-on melt and the extreme shapes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.2-ff02c03.apk) |
| 0.7.1 | 182 | 12-01 23:50 | `a514b31` | M2: record the unofficial Apple Music route and its device checklist in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.7.1-a514b31.apk) |

## 0.6 — 16개 기능 추가: 수면 타이머, 크로스페이드, 스크로블, 팟캐스트 등

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.6.19 `design` | 181 | 12-01 23:48 | `c3e57b4` | U1-fb: shared playlists take whole albums and play the same song from another source; home mixes sources and shows the last home at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.19-design-c3e57b4.apk) |
| 0.6.18 | 180 | 12-01 23:47 | `e701c24` | L1: Namuwiki's own lines put on the synced times whatever the line breaks; saved lyrics with engine lines ask again | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.18-e701c24.apk) |
| 0.6.17 | 179 | 12-01 23:38 | `7cf4638` | U1-fb: shared playlists take whole albums and play the same song from another source; home mixes sources and shows the last home at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.17-7cf4638.apk) |
| 0.6.16 | 178 | 12-01 23:36 | `3dcc9ac` | U1-fb: LaMa model pinned (revision, SHA-256); tests: glide set mid-way, sharpness over the stretched period, card and strip as one block | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.16-3dcc9ac.apk) |
| 0.6.15 `design` | 177 | 12-01 23:34 | `9b4f978` | U1-fb: the local-files source icon is the Siren mark, not Prism's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.15-design-9b4f978.apk) |
| 0.6.14 | 176 | 12-01 23:29 | `4088308` | U1-fb: the local-files source icon is the Siren mark, not Prism's | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.14-4088308.apk) |
| 0.6.12 | 174 | 12-01 23:24 | `dae91c3` | U1-fb: APK with the 64-bit ARM native code only (ONNX Runtime made it 150MB) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.12-dae91c3.apk) |
| 0.6.8 `design` | 170 | 12-01 22:59 | `1d816a9` | F1: media button receiver so music widgets (KWGT) list Siren as a player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.8-design-1d816a9.apk) |
| 0.6.7 | 169 | 12-01 22:58 | `c37627a` | F1: media button receiver so music widgets (KWGT) list Siren as a player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.7-c37627a.apk) |
| 0.6.6 | 168 | 12-01 22:56 | `5f474d5` | U1-fb: cover fill C: the mirrors melt into the one blurred backdrop; sharp first 4% of the mirror; tests for the removed button discs and the right column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.6-5f474d5.apk) |
| 0.6.5 `design` | 167 | 12-01 22:52 | `e103215` | U1-fb: search says when Spotify asks to wait and searches again after it; other refusals show their code | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.5-design-e103215.apk) |
| 0.6.4 | 166 | 12-01 22:50 | `aee9130` | U1-fb: search says when Spotify asks to wait and searches again after it; other refusals show their code | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.4-aee9130.apk) |
| 0.6.3 | 165 | 12-01 22:48 | `88cb21d` | U1-fb: search says when Spotify asks to wait and searches again after it; other refusals show their code | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.3-88cb21d.apk) |
| 0.6.2 | 164 | 12-01 22:44 | `00b787e` | U1-fb: test: on its side the cover's melt is checked where it ends past the cover, not at the half | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.2-00b787e.apk) |
| 0.6.1 | 163 | 12-01 22:42 | `5818655` | F1: save settings to a file and restore them (sign-ins and keys left out) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.6.1-5818655.apk) |

## 0.5 — 사운드 설정 정리, 웹 가사(나무위키) 출처

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.5.15 | 162 | 12-01 22:39 | `b1e7c7a` | U1-fb: no discs behind the transport buttons; PROGRESS for the removed settings | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.15-b1e7c7a.apk) |
| 0.5.14 `design` | 161 | 12-01 22:38 | `cd637e4` | U1-fb: no discs behind the transport buttons; PROGRESS for the removed settings | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.14-design-cd637e4.apk) |
| 0.5.13 | 160 | 12-01 22:36 | `8a2f043` | U1-fb: no discs behind the transport buttons; PROGRESS for the removed settings | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.13-8a2f043.apk) |
| 0.5.12 | 159 | 12-01 22:33 | `e268433` | U1-fb: the glass card (plateau) is always on; its setting is removed | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.12-e268433.apk) |
| 0.5.11 | 158 | 12-01 22:33 | `fcebb80` | U1-fb: side mirrors from a 96px blurred copy (no stair steps); the lyrics veil's strength is worked out over its own tint in sRGB | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.11-fcebb80.apk) |
| 0.5.10 | 157 | 12-01 22:32 | `9fa0f7a` | L1-H: keep the two NamuMatch helpers module-internal (Kotlin visibility) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.10-9fa0f7a.apk) |
| 0.5.7 | 154 | 12-01 22:26 | `8ed02d6` | U1-fb: wide mirrors overlap the cover's edges (no 1px lines), side strips aligned with the flips, soft copy blurred (no stair steps); the lyrics page re-arms its timer after a touch the flip gate took | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.7-8ed02d6.apk) |
| 0.5.6 | 153 | 12-01 22:19 | `e079dc2` | L1: Namuwiki lines joined when one synced line holds two or three of them; diagnostic shows the found title first | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.6-e079dc2.apk) |
| 0.5.5 | 152 | 12-01 22:15 | `180726a` | U1-fb: wide preview draws one mirror (stage mirrors give way to the v4 ones), its wash averaged | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.5-180726a.apk) |
| 0.5.4 | 151 | 12-01 22:09 | `41ee386` | U1-fb: mirrors blur much further (bottom 1.5, top 1.2 of the background blur); disk mirrors keyed by look | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.4-41ee386.apk) |
| 0.5.3 `design` | 150 | 12-01 22:08 | `4d83b60` | D: record the Explore album wash in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.3-design-4d83b60.apk) |
| 0.5.2 | 149 | 12-01 22:03 | `b7cfdc3` | U1-fb: mirrors blur much further (bottom 1.5, top 1.2 of the background blur); disk mirrors keyed by look | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.2-b7cfdc3.apk) |
| 0.5.1 | 148 | 12-01 21:59 | `a55b0a0` | U1-audio: remove the NPU "Bit-Perfect Assist"; badge tap opens the sound settings (EQ, bit-perfect USB, glow, sound page) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.5.1-a55b0a0.apk) |

## 0.4 — 디자인 정렬(D) 시작, 가사 피드백, 플레이어 다듬기

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.4.58 | 147 | 12-01 21:55 | `47df207` | U1-fb: mirrors: shorter sharp start, wide mirrors from a 12px wash; track guard by song id (lyrics reload on open) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.58-47df207.apk) |
| 0.4.57 | 146 | 12-01 21:55 | `f013f71` | L1: fix nullable log appends in LyricsTitle | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.57-f013f71.apk) |
| 0.4.55 | 144 | 12-01 21:47 | `b555879` | U1-fb: mirrors read as colour and light: fast blur from a short sharp edge, stretched rows, quicker fade (phone and wide); shared lyric line track guard; fold-rotated test expects the split player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.55-b555879.apk) |
| 0.4.54 | 143 | 12-01 21:36 | `d841209` | U1-fb: device feedback batch: v4 side mirrors full height and soft, blurred outside; tinted lyrics veil; card margins; cover-screen strip lower; preview line shadow fades; softer lyric scroll | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.54-d841209.apk) |
| 0.4.53 `design` | 142 | 12-01 21:36 | `94ac6a3` | Merge fix: keep both tests in ScreenChangeTest (conflict markers left by the previous merge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.53-design-94ac6a3.apk) |
| 0.4.52 | 141 | 12-01 21:32 | `c5e0ed9` | Merge fix: keep both tests in ScreenChangeTest (conflict markers left by the previous merge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.52-c5e0ed9.apk) |
| 0.4.51 | 140 | 12-01 21:30 | `544a0fc` | Merge fix: keep both tests in ScreenChangeTest (conflict markers left by the previous merge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.51-544a0fc.apk) |
| 0.4.50 `design` | 139 | 12-01 21:32 | `47695cf` | D3: switch track takes the squircle rule (Ui.shapeR) instead of a capsule | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.50-design-47695cf.apk) |
| 0.4.49 | 138 | 12-01 21:28 | `45fe7d0` | U1-fb: phone and cover screen on their side get the tablet's split player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.49-45fe7d0.apk) |
| 0.4.48 `design` | 137 | 12-01 21:28 | `b97a8f3` | D: record the squircle decision in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.48-design-b97a8f3.apk) |
| 0.4.47 | 136 | 12-01 21:24 | `9e7da78` | L1: Genius as the web lyrics fallback after Namuwiki (Korean translations, plain lyrics, cached) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.47-9e7da78.apk) |
| 0.4.46 `design` | 135 | 12-01 21:24 | `de10e7d` | U1-fb: right column clears the seam melt; veil whole by the end of the cover's melt; test fixes for cd2317e | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.46-design-de10e7d.apk) |
| 0.4.45 | 134 | 12-01 21:15 | `0fc87de` | U1-fb: right column clears the seam melt; veil whole by the end of the cover's melt; test fixes for cd2317e | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.45-0fc87de.apk) |
| 0.4.44 | 133 | 12-01 21:03 | `cd2317e` | U1-fb: screenshot test of the bottom mirror with a checker cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.44-cd2317e.apk) |
| 0.4.43 | 132 | 12-01 21:02 | `7b1ab3c` | U1-fb: the veil behind lyrics/queue ramps in across the seam (no dark smear at the cover's edge) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.43-7b1ab3c.apk) |
| 0.4.42 | 131 | 12-01 20:59 | `b02e1cd` | L1: pronunciation lines only with the Sing button on the lyrics page (off by default) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.42-b02e1cd.apk) |
| 0.4.41 | 130 | 12-01 20:58 | `b6d0df5` | U1-fb: wide split cover always fills the column; landscape edge melt covers the band; tests follow the fixed rules | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.41-b6d0df5.apk) |
| 0.4.40 | 129 | 12-01 20:49 | `93caaa7` | U1-fb: wide strip docks under the card (same width, moves with the fold); panes reach the foot | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.40-93caaa7.apk) |
| 0.4.39 | 128 | 12-01 20:46 | `0b5ff16` | U1-fb: fixed reflection share rule (1:2 phone/split, 1:1 cover/landscape); plateau as wide as the cover; tighter card inset | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.39-0b5ff16.apk) |
| 0.4.38 | 127 | 12-01 20:39 | `aa9b7da` | U1-fb: mirror kept in battery saver; wide cover comes down from the status bar where there is room | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.38-aa9b7da.apk) |
| 0.4.37 | 126 | 12-01 20:36 | `5a06944` | U1-fb: back from the song info swiped up from lyrics/queue returns there; no-lyrics tap check at the end of its test | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.37-5a06944.apk) |
| 0.4.36 | 125 | 12-01 20:33 | `3dffe5e` | U1-fb: the phone strip clears the gesture handle (mandatory system gesture inset) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.36-3dffe5e.apk) |
| 0.4.35 | 124 | 12-01 20:28 | `c196bcd` | U1-fb: the landscape edge melt runs down the mirror too (no hard block); bottom mirror less blurred | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.35-c196bcd.apk) |
| 0.4.34 | 123 | 12-01 20:24 | `256758f` | U1-fb: PROGRESS for the Fold split feedback | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.34-256758f.apk) |
| 0.4.33 | 122 | 12-01 20:17 | `327a27e` | U1-fb: tablet on its side always fills the half; no volume row in the full window; baseline test fixes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.33-327a27e.apk) |
| 0.4.32 `design` | 121 | 12-01 20:08 | `937bf29` | U1-fb: topStackOrder follows the automatic band | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.32-design-937bf29.apk) |
| 0.4.31 | 120 | 12-01 20:07 | `3140b32` | U1-fb: topStackOrder follows the automatic band | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.31-3140b32.apk) |
| 0.4.30 | 119 | 12-01 20:00 | `188a59a` | U1-fb: tests follow the automatic reflection band | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.30-188a59a.apk) |
| 0.4.29 | 118 | 12-01 19:56 | `fb89fc5` | U1-perf: remote control follows a command until the other device has moved; known next song shown at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.29-fb89fc5.apk) |
| 0.4.28 | 117 | 12-01 19:54 | `4cb53e0` | U1-fb: on a short window the split card stays under the cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.28-4cb53e0.apk) |
| 0.4.27 | 116 | 12-01 19:52 | `437a254` | U1-fb: reflection sizes follow the room around the cover; Settings keeps one strength slider | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.27-437a254.apk) |
| 0.4.26 | 115 | 12-01 19:48 | `4d455a6` | U1-fb: tablet card/strip/pane edges aligned, top mirror only the status bar on wide screens, card folds over the cover while lyrics are open | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.26-4d455a6.apk) |
| 0.4.25 | 114 | 12-01 19:28 | `0b389db` | U1-fb: landscape preview keeps the card on the right beside the big cover; song info needs a clear swipe and no longer draws over the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.25-0b389db.apk) |
| 0.4.24 | 113 | 12-01 19:14 | `4fd9135` | U1-fb: v4 card contents at 0.92 (buttons, title and artist) in the one-column full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.24-4fd9135.apk) |
| 0.4.23 | 112 | 12-01 19:06 | `e072701` | U1-fb: one-column full window follows the approved v4 mock-up (bigger square cover, phone mirrors, two-colour sides, shorter narrower card) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.23-e072701.apk) |
| 0.4.22 | 111 | 12-01 19:00 | `ad3520a` | U1-fb: a landscape cover narrower than its half melts into the blurred cover at its right edge | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.22-ad3520a.apk) |
| 0.4.21 | 110 | 12-01 18:53 | `48c04cc` | U1-fb: landscape split keeps the whole cover (never cropped) and lays the song info pane out in the right column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.21-48c04cc.apk) |
| 0.4.20 | 109 | 12-01 18:45 | `eb9fcf7` | U1-fb: landscape full window keeps the Cider-like split (big cover, card over its foot), song info opens as the right pane, lyrics no longer settle after expanding, wide background is the blurred cover only | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.20-eb9fcf7.apk) |
| 0.4.19 | 108 | 12-01 18:25 | `e8205ac` | U1-perf: mirrors for the songs either side are made ahead; skipped covers are not built; PNGs written off the blur thread | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.19-e8205ac.apk) |
| 0.4.18 | 107 | 12-01 18:24 | `12aa137` | U1-fb: the unfolded / tablet full window splits again: cover and player on the left, lyrics or the queue on the right | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.18-12aa137.apk) |
| 0.4.17 | 106 | 12-01 18:18 | `1566d51` | L1: lyrics … menu shows where the lyrics and translation came from and what Namuwiki answered (HTTP status, bot check, article match) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.17-1566d51.apk) |
| 0.4.16 `design` | 105 | 12-01 18:15 | `98420bb` | U1-fb: the volume bar setting is read as it is now, like the controls position | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.16-design-98420bb.apk) |
| 0.4.15 | 104 | 12-01 17:46 | `ff4a25d` | U1-fb: the volume bar setting is read as it is now, like the controls position | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.15-ff4a25d.apk) |
| 0.4.14 | 103 | 12-01 17:42 | `9d1f090` | L1-fb: a search hit by the same artist with another title is no longer taken as the song | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.14-9d1f090.apk) |
| 0.4.13 | 102 | 12-01 17:38 | `0730746` | U1-fb: playerChoiceCards clears the volume bar setting between languages too | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.13-0730746.apk) |
| 0.4.12 | 101 | 12-01 17:38 | `869226a` | L1-fb: lyrics of another version are shown timed, the first sung line moved to where this recording starts | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.12-869226a.apk) |
| 0.4.11 | 100 | 12-01 17:31 | `c0eb3d3` | U1-fb: the controls position choice sets the volume bar setting with it (Bottom brings the bar back down) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.11-c0eb3d3.apk) |
| 0.4.10 | 99 | 12-01 17:25 | `2a677aa` | U1-fb: a rate-limit wait on the profile no longer fails the Spotify login; home asks unreadable places once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.10-2a677aa.apk) |
| 0.4.9 | 98 | 12-01 17:24 | `8bc23d4` | U1-fb: the thumbnail over the card, lyrics in after it; the volume bar is one setting, off by default; the full window strip on one row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.9-8bc23d4.apk) |
| 0.4.8 | 97 | 12-01 17:18 | `43379c2` | L1: Namuwiki's pronunciation line is kept and wins over the app's; every cached song not from Namuwiki asks it once per run | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.8-43379c2.apk) |
| 0.4.7 | 96 | 12-01 17:16 | `db01180` | U1-fb: home rebuilds at once for a new width so the recent tiles glide two by two | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.7-db01180.apk) |
| 0.4.6 | 95 | 12-01 17:16 | `0930463` | L1: a cached machine translation asks Namuwiki again; the site's Korean translation replaces it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.6-0930463.apk) |
| 0.4.5 | 94 | 12-01 17:11 | `29e9586` | Fix the merge of u1-ui: keep both sides' strings and notes (conflict markers were committed by mistake in 0425e8d) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.5-29e9586.apk) |
| 0.4.3 | 92 | 12-01 16:59 | `7b5a8db` | U1-fb: full window title at the card's left in one column too; the cover takes the lyric room when there are no lyrics | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.3-7b5a8db.apk) |
| 0.4.2 | 91 | 12-01 16:57 | `629a297` | U1-perf: the high frame-rate ask is a vote on the views, not a window setting that relays the window out | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.2-629a297.apk) |
| 0.4.1 `design` | 90 | 12-01 16:57 | `de1e6f3` | D: record the design alignment branch in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.4.1-design-de1e6f3.apk) |

## 0.3 — 끊김(버벅임) 개선과 플레이어 피드백 반영

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.3.42 | 89 | 12-01 16:53 | `f318d30` | CI: keep the phone player shots | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.42-f318d30.apk) |
| 0.3.41 | 88 | 12-01 16:46 | `01de3f0` | U1-perf: ask for the display's highest refresh rate while frames run back to back | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.41-01de3f0.apk) |
| 0.3.40 | 87 | 12-01 16:47 | `a412488` | U1-fb: fix the capsule flag clashing with an existing field | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.40-a412488.apk) |
| 0.3.38 | 85 | 12-01 16:45 | `4041e69` | U1-fb: the full window's strip shows the playlist title with the output small under it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.38-4041e69.apk) |
| 0.3.37 | 84 | 12-01 16:44 | `c79d866` | U1-fb: the lyrics preview shows the line's translation; no lyrics button in the full window | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.37-c79d866.apk) |
| 0.3.36 | 83 | 12-01 16:42 | `38b2619` | U1-fb: recent tiles 0.8 times as tall, more room for the name | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.36-38b2619.apk) |
| 0.3.35 | 82 | 12-01 16:41 | `1200466` | U1-fb: what starts playing goes to the front of the home recent grid at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.35-1200466.apk) |
| 0.3.34 | 81 | 12-01 16:38 | `5808747` | U1-fb: home recently heard, most played and jump-back-in songs in one paged row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.34-5808747.apk) |
| 0.3.33 | 80 | 12-01 16:37 | `b1e04c4` | U1-fb: full window opens lyrics in place and scrolls the song info up under the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.33-b1e04c4.apk) |
| 0.3.32 | 79 | 12-01 16:35 | `bf69f02` | U1-fb: home title shown, recap as a pill in its row, most played merged and the listening rows under my playlists | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.32-bf69f02.apk) |
| 0.3.31 | 78 | 12-01 16:31 | `d3511ef` | U1-perf: player controls and stage draw without a full-size offscreen layer when nothing fades | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.31-d3511ef.apk) |
| 0.3.30 | 77 | 12-01 16:29 | `6d26c9e` | U1-fb: a tap on the strip shows what plays now; only a swipe up opens the song info | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.30-6d26c9e.apk) |
| 0.3.29 | 76 | 12-01 16:27 | `e225727` | U1-fb: top page titles sit at the left of the header pill's row; the page starts under that row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.29-e225727.apk) |
| 0.3.28 | 75 | 12-01 16:28 | `c7a6194` | U1-fb: the strip names the output; tests follow the plateau card and the strip | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.28-c7a6194.apk) |
| 0.3.27 | 74 | 12-01 16:23 | `cf859e6` | U1-fb: recent tiles half a cover tall, 2x4 on the cover screen and 4x2 on the main screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.27-cf859e6.apk) |
| 0.3.26 | 73 | 12-01 16:23 | `62fecb4` | U1-fb: home recently played as a grid of the places played from (playlists, albums, artists, liked songs) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.26-62fecb4.apk) |
| 0.3.25 | 72 | 12-01 16:20 | `58cf0d0` | U1-fb: home rows in the recommended order | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.25-58cf0d0.apk) |
| 0.3.24 | 71 | 12-01 16:19 | `29ec229` | U1-fb: one plateau card in the full window, the strip under it holds the output and the queue; popovers keep their dark tint | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.24-29ec229.apk) |
| 0.3.23 | 70 | 12-01 16:15 | `d70d3a7` | U1-fb: home rebuilt after Spotify's home: no greeting, titles on the covers, numbered rows to trim | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.23-d70d3a7.apk) |
| 0.3.22 | 69 | 12-01 16:09 | `b458f15` | U1-fb: made-for-you page dots under the title; explore covers four across a wide page | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.22-b458f15.apk) |
| 0.3.21 | 68 | 12-01 16:03 | `229d5c6` | U1-fb: every Hi-Res tier wears the turning rainbow halo and badge rim | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.21-229d5c6.apk) |
| 0.3.20 | 67 | 12-01 15:59 | `702ab9b` | U1-perf: home recent rails fill gradually, first batch sized to the screen, frame report tags the screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.20-702ab9b.apk) |
| 0.3.19 | 66 | 12-01 15:54 | `ea78b9d` | U1-fb: made-for-you pages turn past the second when a swipe starts on a song row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.19-ea78b9d.apk) |
| 0.3.18 | 65 | 12-01 15:52 | `ebf8bb1` | U1-fb: bottom-row test follows the wider phone bar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.18-ebf8bb1.apk) |
| 0.3.17 | 64 | 12-01 15:45 | `795c8bc` | U1-perf: explore shelves and home rails make the first cards at once and the rest a few per frame | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.17-795c8bc.apk) |
| 0.3.16 | 63 | 12-01 15:45 | `85fa73f` | U1-fb: tests follow the song info pane and the 10dp bar margin | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.16-85fa73f.apk) |
| 0.3.15 | 62 | 12-01 15:44 | `ec5bcfa` | U1-fb: search suggestions are one row of chips so the songs found show under them | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.15-ec5bcfa.apk) |
| 0.3.14 | 61 | 12-01 15:39 | `205555f` | U1-fb: phone tab bar and music bar taller and wider (10dp side margins) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.14-205555f.apk) |
| 0.3.13 | 60 | 12-01 15:36 | `226bc6d` | U1-fb: home adds recently played songs and six-month most played as small tile rails | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.13-226bc6d.apk) |
| 0.3.12 | 59 | 12-01 15:34 | `f02c2cc` | Explore: bigger shelf tiles (136dp) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.12-f02c2cc.apk) |
| 0.3.11 | 58 | 12-01 15:26 | `caadaed` | U1-perf: record the fourth frame report in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.11-caadaed.apk) |
| 0.3.10 | 57 | 12-01 15:23 | `3f79785` | U1-fb: song info test draws a frame before it looks for the tab | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.10-3f79785.apk) |
| 0.3.9 | 56 | 12-01 15:13 | `630bd5a` | U1-perf: record the second and third frame reports in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.9-630bd5a.apk) |
| 0.3.8 | 55 | 12-01 14:58 | `5f6e30a` | L1: record the Namuwiki default and the lyrics caching in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.8-5f6e30a.apk) |
| 0.3.7 | 54 | 12-01 14:57 | `878402a` | U1-perf: record the mirror disk cache in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.7-878402a.apk) |
| 0.3.6 | 53 | 12-01 14:54 | `809cd8c` | U1-perf: record the first frame report and the mirror fix in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.6-809cd8c.apk) |
| 0.3.5 | 52 | 12-01 14:53 | `258e4f1` | U1-fb: phone on its side holds the song and controls in the glass card, title left with like / more on its row | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.5-258e4f1.apk) |
| 0.3.4 | 51 | 12-01 14:52 | `80ea41b` | U1-fb: full-window song info sheet and its tab are measured and laid out (they were 0x0 on the device) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.4-80ea41b.apk) |
| 0.3.3 | 50 | 12-01 14:49 | `6cae081` | L1: record the translation and pronunciation fixes in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.3-6cae081.apk) |
| 0.3.2 | 49 | 12-01 14:46 | `bb7c8e2` | U1-fb: wide lyric line unfolds into the lyrics pane and folds back; tablet stage-3 card tighter so the cover is bigger and the card wider | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.2-bb7c8e2.apk) |
| 0.3.1 | 48 | 12-01 14:44 | `57ca426` | U1-perf: record the jank investigation and the screen-recording findings in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.3.1-57ca426.apk) |

## 0.2 — 브랜치 통합: 아이콘(I1), 가사(L1), 탐색 화면, M3 기능을 한 빌드로

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.2.11 | 47 | 12-01 14:41 | `1a84f98` | Explore: rails follow the split width without a rebuild; device-music picks stay the same across rebuilds | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.11-1a84f98.apk) |
| 0.2.10 | 46 | 12-01 14:41 | `8dd3237` | L1: the site's translation first, the engine only fills lines without one; pronunciation under the translation | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.10-8dd3237.apk) |
| 0.2.9 | 45 | 12-01 14:33 | `a12bd0c` | U1-fb: title-to-progress gap 82dp so the artist clears the bar; bottom-row test checks the row is centred without a sidebar | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.9-a12bd0c.apk) |
| 0.2.8 | 44 | 12-01 14:26 | `e01f8e0` | L1: take ML Kit out of the build for now (the user chose online translation first) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.8-e01f8e0.apk) |
| 0.2.7 | 43 | 12-01 14:23 | `7e5e02b` | L1: record the device feedback fixes in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.7-7e5e02b.apk) |
| 0.2.6 | 42 | 12-01 14:22 | `774a2df` | U1-fb: remove the tablet sidebar; big title stays left beside the panel; tablet stage-3 cover whole above the card when the column cannot hold it | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.6-774a2df.apk) |
| 0.2.5 | 41 | 12-01 14:17 | `eb53730` | U1-fb: split squeeze rebuilds loading pages after the motion, two-column lyrics and card centred together, room for the lyric lines under the full-window cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.5-eb53730.apk) |
| 0.2.4 | 40 | 12-01 13:59 | `d3a72b4` | I1-A: record the notification icon change in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.4-d3a72b4.apk) |
| 0.2.3 `i1` | 39 | 12-01 13:57 | `bb11790` | I1-A: record the notification icon change in PROGRESS | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.3-i1-bb11790.apk) |
| 0.2.1 | 37 | 12-01 13:51 | `c02218d` | Integrate: the L1 Kugou test fixture names its song and singer, as U1's unrelated-hit filter expects | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.2.1-c02218d.apk) |

## 0.1 — 첫 빌드: 폴드·태블릿 플레이어 레이아웃(U1) 1차

| 버전 | 빌드 | 시각 | 커밋 | 요약 | APK |
|---|---|---|---|---|---|
| 0.1.36 | 36 | 12-01 13:44 | `c04971a` | U1-fb: Explore page as rows of small covers: 29 shelves (your listening, followed artists, new albums, genres, decades), 96dp cards, rows load as they near the screen; a rebuild for a new width redraws the filled rows at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.36-c04971a.apk) |
| 0.1.35 | 35 | 12-01 13:41 | `662beba` | U1-fb: Explore page as rows of small covers: 29 shelves (your listening, followed artists, new albums, genres, decades), 96dp cards, rows load as they near the screen; a rebuild for a new width redraws the filled rows at once | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.35-662beba.apk) |
| 0.1.34 | 34 | 12-01 13:28 | `87d9e5e` | U1-fb: remaining strip tests follow the text-opens-queue design; even grid columns keep the row leader | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.34-87d9e5e.apk) |
| 0.1.33 | 33 | 12-01 13:19 | `da5d5a9` | U1-fb: tests follow the requested strip (no ☰ or +, text opens the queue, cover opens song info), left-aligned two-column title, even grid columns | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.33-da5d5a9.apk) |
| 0.1.32 | 32 | 12-01 13:07 | `02fef47` | U1-fb: lyrics unfold from the preview line, settings in the profile menu, account picture | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.32-02fef47.apk) |
| 0.1.31 | 31 | 12-01 13:08 | `2a4679a` | CI: debug APK and tests for this branch (copy of the CI branch workflow) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.31-2a4679a.apk) |
| 0.1.30 | 30 | 12-01 12:54 | `5bc9675` | U1-fb: swipe up from the bare stage raises the song info; tests follow the tablet layout decisions | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.30-5bc9675.apk) |
| 0.1.29 | 29 | 12-01 12:42 | `939c990` | U1-fb: song info sheet on a swipe up in the full-window player; notes | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.29-939c990.apk) |
| 0.1.28 | 28 | 12-01 12:39 | `aa437e0` | CI: publish selected screenshots to u1-shots | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.28-aa437e0.apk) |
| 0.1.27 | 27 | 12-01 12:25 | `c08cd15` | U1-fb: Hi-Res badge keeps the bits / rate under NPU assist; Hi-Res songs get the spectrum light back over the blurred cover | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.27-c08cd15.apk) |
| 0.1.26 | 26 | 12-01 12:17 | `7ebae6d` | U1-fb: info card in stage 2 too, darker glass with a sheen and shadowed type; the mirror's sharp start blurs along the same curve | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.26-7ebae6d.apk) |
| 0.1.25 | 25 | 12-01 12:06 | `88f391b` | U1-fb: Settings > Full-screen mirror: short reflection, none, or the cover filling the left column | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.25-88f391b.apk) |
| 0.1.24 | 24 | 12-01 12:04 | `529e6bf` | U1-fb: tablet split is menu 3 : pages 7, then pages 3 : player 7; the menu and the pages move a column over as the player opens | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.24-529e6bf.apk) |
| 0.1.23 | 23 | 12-01 11:34 | `ddbcd7f` | U1-fb: lyric line clears the glass card; phone-row bar laid out as the 50:50 split; music bar shows the progress line and time left | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.23-ddbcd7f.apk) |
| 0.1.22 | 22 | 12-01 11:22 | `51c461e` | U1-fb: info card rim and shadow; the immersive reflection counts as the player's reflection | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.22-51c461e.apk) |
| 0.1.21 | 21 | 12-01 11:20 | `d2ae6b8` | U1-fb: blurred cover behind lyrics / queue; lyrics start at the current line when they come on screen | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.21-d2ae6b8.apk) |
| 0.1.20 | 20 | 12-01 11:19 | `873fb34` | U1-fb: lyric line band follows the drawn cover; blurred cover background on the full window and side panel | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.20-873fb34.apk) |
| 0.1.19 | 19 | 12-01 11:17 | `13ad317` | U1-fb: Cider-style reflection (cover from the top edge, long mirror blurring and darkening), swipe-in page uses the same layers, lighter glass card | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.19-13ad317.apk) |
| 0.1.18 | 18 | 12-01 11:03 | `263e3ba` | U1-fb: book / tabletop player at the fold, and fold / unfold morph the player | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.18-263e3ba.apk) |
| 0.1.17 | 17 | 12-01 10:58 | `93061c8` | CI: keep one debug signing key across builds | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.17-93061c8.apk) |
| 0.1.16 | 16 | 12-01 10:50 | `60cae2d` | U1-fb: immersive full-screen player per the mirror directive (reflection, blurred background, settings, tests) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.16-60cae2d.apk) |
| 0.1.13 | 13 | 12-01 10:36 | `8944bde` | U1-fb: tests follow the stage-3 card layout and the 1000dp grid rows | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.13-8944bde.apk) |
| 0.1.12 `i1` | 12 | 12-01 10:32 | `a5a5980` | I1: CI build and tests for the icon branch (side branch only) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.12-i1-a5a5980.apk) |
| 0.1.11 | 11 | 12-01 10:22 | `b3913c2` | U1-fb: tablet UI follows Android's Expanded width class (840dp) instead of a 960dp long side (user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.11-b3913c2.apk) |
| 0.1.10 | 10 | 12-01 10:19 | `e6da4c2` | U1-fb: home's track columns follow the page's width, not the screen's (split screen, user 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.10-e6da4c2.apk) |
| 0.1.9 | 9 | 12-01 10:12 | `625ab0d` | U1-fb: tests follow the feedback decisions (Fold keeps phone UI, badge, lyric size) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.9-625ab0d.apk) |
| 0.1.8 | 8 | 12-01 10:00 | `0034eee` | U1-fb: a wide window with the phone's bar (the unfolded Fold) has the music bar beside the tabs in one row (user pick 2026-12-01) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.8-0034eee.apk) |
| 0.1.7 | 7 | 12-01 09:58 | `b18a148` | U1-fb: the song coming in on a swipe is a whole page with its own wash and mirrors; ⏮ / ⏭ slide the cover the same way; the next song is asked for ahead; no shrink-and-fade on the edge-to-edge cover (user feedback 2026-12-01, round 3) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.7-b18a148.apk) |
| 0.1.6 | 6 | 12-01 09:45 | `3ea10ea` | U1: CI writes a test summary to u1-shots (side branch only) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.6-3ea10ea.apk) |
| 0.1.0-local.2 `local` | 0 | 12-01 09:12 | `ec327b3` | U1-fb: the side panel slides in from / out to the right edge with the pages (user feedback 2026-12-01, like Spotify) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.0-local.2-ec327b3.apk) |
| 0.1.0-local.1 `local` | 0 | 12-01 08:47 | `855f095` | U1-J: the device checklist is still pending (no U1 build on the devices yet) | [받기](https://github.com/IHAIVAL/siren/raw/u1-shots/builds/siren-0.1.0-local.1-855f095.apk) |
