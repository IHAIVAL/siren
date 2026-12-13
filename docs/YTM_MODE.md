# YouTube Music 모드 (YTM_MODE)

사용자 요청(12-12, 여러 번): 계정 팝업 소스 토글에서 **YouTube Music**을 고르면 Siren이 YouTube Music 클라이언트가 된다.
지금은 검색 칩에서 곡 하나를 스트림으로 재생하는 것뿐이다.

## 범위

| 부분 | 내용 | 스레드 |
|---|---|---|
| 핵심 (이 문서) | InnerTube 클라이언트 하나(`Ytm.catalog`), 로그인(WebView → 쿠키 → SecureVault), 소스 전환, 보관함(좋아요 곡·플레이리스트·앨범·아티스트), ＋용 플레이리스트 편집 API | n5aif5 |
| 홈·탐색 | 로그인 시 개인화 홈(`FEmusic_home`), 탐색·장르·차트 | c1hw1a |
| 페이지 | 앨범·플레이리스트·아티스트 페이지 | (페이지 스레드) |
| 재생 연결 | 목록 끝 라디오(`next`), 재시작 후 대기열 복원, ♡(YTM 좋아요)·＋ | mhsswv |

재생 연결(mhsswv): `YtmRadio`(`next` → `Ytm.catalog`), `LocalPlayback.radio`(목록 끝 자동 재생, `playRadio`), 대기열 저장 `y:<id>` + `lq_ytm`, `UnifiedPlaylists.Entry.SRC_YTM`, `YtmLikes`(로그인 때만 YTM 좋아요). 자세한 것은 PROGRESS "재생 연결".

재생은 지금 그대로: `YtmStream`(ANDROID_VR player 요청, 로그아웃, 메모리 버퍼만, 파일 저장 없음, DRM 없음) → `LocalPlayback`.
Siren 자체 플레이어라 Premium 없이 백그라운드 재생이 된다(한국 공식 앱은 Premium 필요).

## 지킬 선

- 클라이언트는 하나: 모든 YTM 화면은 `Ytm.catalog`(`YtmCatalog`)를 쓴다. 따로 InnerTube 클라이언트를 만들지 않는다.
- 요청 허용 목록(`YtmCatalog.ENDPOINTS`): search, browse, next, music/get_queue, like/like, like/removelike,
  browse/edit_playlist, playlist/create, account/account_menu. `player`는 여기에 없다(스트림은 `YtmStream`, 로그아웃).
- 로그인 쿠키는 `SecureVault`(키 `ytm_cookie`)에만. 로그·자가 진단·APK에 넣지 않는다. `YtmStream`에는 보내지 않는다.
- 로그인 창은 https의 Google/YouTube 페이지만 연다(`YtmLogin.isAllowed`). 비밀번호는 Google 페이지 안에서만 입력된다.
- 로그아웃은 Google/YouTube 쿠키만 지운다(같은 CookieManager의 Spotify 웹 플레이어 쿠키는 그대로).
- 새 라이브러리 없음. Echo Music·BitChord(GPL-3.0)는 InnerTube 방식 참고만, 코드 복사 없음.
- UI는 다른 소스와 같은 페이지·행·플래토를 쓴다(요소마다 구현 하나). 문자열은 en/ko/ja.

## API (핵심 스레드가 제공, 형제 스레드가 사용)

- `YtmAuth` — `init(prefs)`, `signedIn`, `account: StateFlow<Account?>`, `headers(): Map<String,String>?`
  (Cookie, `Authorization: SAPISIDHASH <ts>_<sha1(ts SAPISID origin)>`, X-Goog-AuthUser, X-Origin; 로그아웃이면 null), `save(cookie)`, `signOut()`.
- `YtmCatalog(http, hl, gl, auth: (() -> Map<String,String>?)?)` — 기존 search/home/charts/detail에 더해
  `signedIn`, `call(endpoint, body, query)`, `more(endpoint, token)`. 로그인 상태면 모든 요청에 계정 헤더가 붙는다
  (홈이 개인화되고, 계정 전용 browse id도 열린다).
- `Ytm.catalog`, `Ytm.library` — 앱 전체에 하나씩.
- `Ytm.item(YtmItem): BrowseItem` / `Ytm.ytmItem(BrowseItem)` / `Ytm.isYtm(item)` — 타입 `ysong`, `yvideo`, `yalbum`,
  `yartist`, `yplaylist`, uri `ytm:<id>`. 다른 소스와 같은 행·카드·페이지에 넣기 위한 다리.
- `YtmLibrary` — `likedSongs()`, `playlists()`, `albums()`, `artists()`, `account()`, `addToPlaylist(playlist, videoId)`, `createPlaylist(title, ids)`.
- `YtmLogin.open(activity, done)`, `YtmLogin.signOut()`.

## 라우팅 (모두 같은 규칙)

- `BrowseModel.openItem`: `ysong`/`yvideo` → `playYtm`(목록 그대로 대기열), `yalbum`/`yplaylist` → `Route.Detail(item)`, `yartist` → `Route.Artist(item)`.
- 페이지 스레드는 `BrowseHost.Page`에서 `Ytm.isYtm(r.item)`일 때 YTM 페이지를 그린다.
- 소스가 YTM일 때 각 탭: 홈·탐색은 홈 스레드가 `HomePage`/`ExplorePage` 안에서 가른다. 보관함 탭과 보관함 목록(좋아요 곡·플레이리스트·앨범·아티스트)은 핵심 스레드.

## 단계 (핵심)

1. K1 클라이언트: `YtmAuth`, `YtmCatalog` auth 훅·허용 목록·continuation 새 형식, `Ytm`, `YtmLibrary`. 테스트(SAPISIDHASH, 헤더 유무, 계정 엔드포인트 차단, 보관함 파싱·페이지 넘김).
2. K2 로그인·소스 전환: `YtmLogin`, 계정 카드(이름·사진, 로그인/로그아웃), 홈 아바타, `openItem` 분기.
3. K3 보관함: 소스가 YTM일 때 보관함 탭과 목록 탭이 YTM 보관함을 같은 행으로 보여 줌. 로그아웃이면 로그인 안내.
4. K4 문서·[실기기] 목록.

## [실기기] 확인

- 계정 팝업 → YouTube Music → 로그인 창에서 Google 로그인 → 창이 닫히고 카드에 이름·사진.
- 앱을 껐다 켜도 로그인 유지. 로그아웃 후 Spotify 로그인은 그대로인지.
- 보관함: 좋아요 곡, 플레이리스트, 앨범, 아티스트가 YouTube Music 앱과 같은지. 곡을 누르면 재생, 화면 끄고도 계속 재생.
- Google이 WebView 로그인을 막으면(“안전하지 않은 브라우저”) 알려 주기: 그때 대안을 정한다.
