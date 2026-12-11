# Siren Next P4 — YouTube Music 타당성 조사 보고서

- 작성일: 2026-12-11
- 기준 코드: `IHAIVAL/siren` 태그 `next-v2.5.0` (`6a6f10c`), `next/` 모듈 (읽기만 함)
- 근거 문서: `siren-next-2.5.0-integrated-analysis-and-roadmap-ko.md` 5장·8장·10장 P4, 저장소 `docs/APP_REWRITE.md` 5절, `docs/PLAYER_REWRITE.md`
- 상태: **조사만 완료**. YTM 코드는 구현하지 않았습니다.

---

## 0. 결론 요약

1. **YouTube Music 전용 공식 API는 없습니다.** 공식 경로는 YouTube Data API v3(영상·재생목록·검색·평가)와 IFrame Player API뿐이고, 곡/앨범/아티스트/보관함 같은 YTM 개념과 ISRC는 없습니다.
2. **공식 경로로는 Siren 같은 음악 플레이어 Provider를 만들 수 없습니다.** YouTube API 개발자 정책이 백그라운드 재생, 오디오만 분리, 캐시·오프라인 재생을 금지하고, 플레이어는 화면에 보여야 합니다.
3. **앱 안 WebView로 Google 로그인하는 옛 계획(`APP_REWRITE.md` 5절)은 Google이 막고 있습니다.** 2021년부터 내장 WebView의 Google 로그인·OAuth가 차단되고, User-Agent 위장도 차단 대상으로 명시돼 있습니다.
4. **Premium이 아닌 계정의 백그라운드 재생은 YouTube가 2026년 2월부터 서드파티 브라우저에서도 막았습니다.** YouTube는 이를 "Premium 전용 기능"이라고 밝혔습니다.
5. **비공식 구현(InnerTube, ytmusicapi, NewPipe 계열)은 기능은 풍부하지만** YouTube 약관(자동화 접근·우회 금지)과 API 정책(비공개 API 금지)에 걸리고, 서버 변경으로 수시로 깨지며, 재생 스트림은 PO Token 없이는 403·계정/IP 차단 위험이 있습니다. 로드맵 5.2의 금지 원칙(스트림 추출·쿠키 추출 금지)과도 충돌합니다.
6. **코드 쪽 준비는 절반입니다.** `Source.YTM`과 `ytm:` TrackId 접두어, 계정 팝업 토글은 이미 있지만, `UnifiedPlaylists.Entry`·`MixedQueue`·`PlayRouter`는 Spotify/Local(Apple) 고정 분기라 수정이 필요합니다.

**권장안:** YTM을 재생 Provider로 구현하지 않습니다. 원하시면 그 대신 공식 Data API로 **YouTube 좋아요·재생목록을 읽어 Spotify/Apple/Local 곡으로 매칭해 Siren 통합 플레이리스트로 가져오는 "가져오기 전용" 기능**(B안)을 별도 승인 후 검토합니다. 자세한 비교는 7장에 있습니다.

---

## 1. 공식적으로 허용되는 API와 데이터 범위

### 1.1 제공되는 공식 API

YouTube 개발자 사이트의 API 목록에는 IFrame Player API, iOS Helper, Data API, Analytics/Reporting API, Content ID API(파트너 전용) 등이 있고 **YouTube Music API는 없습니다.** [S1]

Android 전용 YouTube Android Player API는 "완전히 지원 중단"됐고 IFrame Player API를 쓰라고 안내합니다. [S2]

### 1.2 YouTube Data API v3로 가능한 것

| 기능 | 가능 여부 | 메서드·비용(할당량 단위) |
|---|---|---|
| 검색 | 가능(영상·채널·재생목록 단위) | `search.list` — 2026-06-01부터 별도 버킷, 계산기 기준 하루 100회 [S3][S4] |
| 영상 정보 | 가능 | `videos.list` 1 [S3] |
| 내 재생목록 읽기 | 가능(OAuth) | `playlists.list`·`playlistItems.list` 각 1 [S3] |
| 재생목록 만들기·곡 추가 | 가능(OAuth) | `playlists.insert`·`playlistItems.insert` 각 50 [S3] |
| 좋아요 표시/해제 | 가능(OAuth) | `videos.rate` 50, 상태 읽기 `videos.getRating` 1 [S3][S5] |
| 내가 좋아요한 영상 목록 | 가능(OAuth) | `videos.list?myRating=like` [S5] |
| 곡 vs 영상 구분, 앨범·아티스트 페이지, YTM 보관함(저장한 앨범·아티스트), YTM 가사 | **불가** | Data API 리소스 목록에 없음 [S6] |
| ISRC | **불가** | 리소스에 해당 필드 없음(확인한 범위) |

- 기본 할당량은 하루 10,000단위입니다(search·업로드 제외). [S3] 좋아요 쓰기는 50단위라 하루 약 200회가 한도입니다.
- 사용자 데이터는 30일마다 권한을 다시 확인해야 하고, 사용자 요청 시 7일 안에 삭제해야 합니다(정책 III.E.4). [S7]
- **YTM 앱에서 누른 좋아요가 YouTube "좋아요 표시한 동영상"과 같은 평가로 보이는지는 공식 문서로 확인하지 못했습니다.** 실계정 확인이 필요합니다.

### 1.3 공식 재생 경로(IFrame Player)의 정책 제한

YouTube API 서비스 개발자 정책 [S7]:

- III.I.7·8: 영상의 **오디오나 비디오를 분리·별도 홍보 금지**
- III.I.9: **백그라운드 플레이어에서 재생하는 기능 금지**
- III.E.1: 다운로드·캐시·저장, **오프라인 재생 금지**
- III.I.6: 플레이어 기능을 수정·차단 금지
- III.D.7: **문서화되지 않은 API 사용 금지**

필수 최소 기능(RMF) [S8]: 플레이어는 최소 200×200px로 **화면에 보여야** 하고, 위에 오버레이를 올리면 안 되며, 자동 재생은 플레이어가 절반 이상 보일 때만 됩니다.

→ Siren의 핵심 동작(화면 꺼짐·잠금 화면·알림에서 이어 재생, 커버/가사 화면이 플레이어를 덮는 구조)은 공식 IFrame 경로와 맞지 않습니다.

---

## 2. 로그인·인증·세션의 안전한 방법

### 2.1 막힌 방법

- **내장 WebView에서 Google 로그인:** 2021-01-04부터 내장 프레임워크의 Google 계정 로그인 차단, User-Agent 위장·자동화도 차단 대상 [S9]. OAuth 승인 화면도 2021-09-30부터 내장 WebView에서 차단 [S10].
  - `docs/APP_REWRITE.md` 5절·`PLAYER_REWRITE.md`의 "앱 안 WebView로 `music.youtube.com` 로그인, 쿠키는 `SecureVault`" 계획이 여기에 해당합니다. Apple Music의 WebView 로그인 방식은 YTM에 그대로 옮길 수 없습니다.
- **쿠키·세션 토큰 추출:** 로드맵 5.2에서 이미 금지.

### 2.2 가능한 방법(공식)

- OAuth 2.0 Authorization Code + PKCE를 **시스템 브라우저/Custom Tabs**로 진행(AppAuth 같은 방식). Spotify처럼 **사용자 본인 Client ID 입력** 방식이 맞습니다.
- 범위: 읽기는 `youtube.readonly`, 좋아요 쓰기는 `youtube`(또는 `youtube.force-ssl`).
- 주의: Google Cloud 앱이 "테스트" 상태면 테스트 사용자 100명 한도, **refresh token 7일 만료**입니다. 문서상 "Personal" 사용자 유형 앱은 7일 만료와 미인증 앱 화면에서 예외입니다(본인 계정만). [S11] 착수 때 실제 동작을 다시 확인해야 합니다.
- 토큰은 기존 `SecureVault`에 저장하고, 로그·진단에 남기지 않습니다(로드맵 8장 원칙 그대로).

### 2.3 비공식 구현의 인증

ytmusicapi는 브라우저 요청 헤더(쿠키) 복사 방식과 OAuth 방식을 제공합니다. OAuth는 2024년 11월 서버 변경 이후 **사용자 자신의 Client ID("TV 및 입력 제한 기기")가 필요**해졌고, 그 사이 OAuth 호출이 400 오류로 깨졌습니다. [S12][S13] 쿠키 방식은 Siren 원칙상 쓸 수 없습니다.

---

## 3. 음악 검색·라이브러리·좋아요·재생 가능 범위

| 항목 | 공식(Data API) | 비공식(InnerTube/ytmusicapi) |
|---|---|---|
| 곡 검색 | 영상 검색만. 공식 음원·뮤비·커버 구분 약함 | 곡/앨범/아티스트/재생목록 필터 검색 [S14] |
| 라이브러리 | 내 재생목록, 좋아요 영상 | 저장한 앨범·아티스트·업로드·기록까지 [S14] |
| 좋아요 | `videos.rate`(50단위) | 곡·앨범·재생목록 평가 [S14] |
| 재생 | IFrame(화면에 보여야 함, 백그라운드 금지) | 스트림 URL 추출 필요 → PO Token, 로드맵 원칙상 금지 |
| 가사 | 없음 | YTM 가사 읽기 가능 [S14] |
| 안정성·정책 | 문서화·할당량 있음 | 미지원·수시 고장·약관 위반 소지(4장) |

---

## 4. 비공식 구현의 유지보수·정책 위험

- **약관:** YouTube 서비스 약관은 로봇·스크레이퍼 등 **자동화 수단 접근**, 서비스 기능 **우회·방해**, 다운로드를 금지하고 개인·비상업 시청만 허용합니다. [S15]
- **API 정책:** 문서화되지 않은 API는 명시적 허락 없이 쓸 수 없고, YouTube API 서비스 외의 기술로 데이터를 가져오면 안 됩니다(III.D.7, III.I.14). [S7]
- **서버 변경으로 고장:** ytmusicapi는 "Google이 지원·보증하지 않음"이라고 밝히고 있고 [S14], 2024-11 OAuth 고장처럼 `yt-update` 라벨 장애가 반복됩니다. [S13] NewPipe는 2026년 1월 말 "content unavailable"로 며칠 동안 재생이 안 되다가 새 버전으로 고쳐졌습니다. [S16]
- **재생 스트림:** 웹·안드로이드·iOS 클라이언트 스트림 요청은 PO Token이 필요하고, 없으면 HTTP 403 또는 **계정·IP 차단**이 될 수 있습니다. [S17] 로드맵 5.2(스트림 추출·저장 금지)에 따라 이 경로는 제외합니다.
- **계정 위험:** 사용자 본인 Google 계정으로 비공식 요청을 보내므로, 차단되면 YouTube·Gmail 등 같은 계정에 영향이 갈 수 있습니다(위 [S17]의 계정 차단 언급 근거, 범위는 확인 불가).

이미 Siren에는 Spotify Web Player 내부 경로(`SpotifyOpen`)라는 비공식 계층이 있습니다. 로드맵 2.2는 이를 "더 확장하지 않는다"고 정했으므로, 같은 성격의 YTM 계층을 새로 여는 것은 그 원칙과도 맞지 않습니다.

---

## 5. 현재 `TrackId` / `BrowseItem` / `UnifiedPlaylists.Entry`와의 연결

코드는 태그 `next-v2.5.0` 기준으로 읽었습니다.

| 위치 | 현재 | YTM을 넣으려면 |
|---|---|---|
| `state/PlayerState.kt` `Source` | `YTM("ytm")` 이미 있음 | 그대로 사용 가능 |
| `TrackId` | `"ytm:<id>"` 형식 수용(접두어 검사만) | `ytm:<videoId>`(11자). 영상과 곡이 같은 ID 공간 |
| `browse/BrowseModel.kt` `sources`, `Account.kt`, `NavTabs.kt`, `Frame.kt` | 계정 팝업·탭에 **YouTube Music 토글과 로그인 문구(`ytm_signin`)가 이미 노출** | 미구현 상태 표시 정리 필요(아래 메모) |
| `browse/BrowseItem.kt` `Items.item()` | Spotify Web API JSON 전용 파서 | YTM 전용 파서 + `uri="ytm:video:<id>"` 같은 규칙. `type`에 "video"/"song" 구분 필요 |
| `playlist/UnifiedPlaylists.kt` `Entry` | `source`가 `spotify`/`local` 두 값. `trackId()`가 둘만 매핑 | `SRC_YTM` 추가, `trackId()`·`fromItem()`·`fromTrack()` 분기 추가 |
| `Entry.fromJson()` | `source=="ytm"` 또는 `uri`가 `ytm:`이면 **로드 때 버림** | 다시 저장되면 파일에서 사라지므로, 옛 YTM 항목은 이미 지워졌을 가능성이 큼. 복원 가정 금지 |
| `Entry.isrc` | Spotify가 준 ISRC로 정확 매칭 | YTM은 ISRC가 없어 제목·아티스트·길이 추정 매칭만 가능 → P3 신뢰도 표시 필수 |

메모: 현재 YTM이 Provider가 아닌데도 계정 팝업에 토글이 있습니다. 로드맵 2.5("YTM은 현재 UI 선택지에 넣지 않는다")와 어긋날 수 있어, P1(검색 소스 선택) 작업 쪽에서 함께 판단하면 좋습니다. 이 조사에서는 코드를 바꾸지 않았습니다.

---

## 6. Android 백그라운드 재생·MediaSession, 혼합 Queue

### 6.1 기술 구조로는 연결 가능

Apple Music이 이미 같은 모양입니다: 숨은 WebView 페이지(`apple/AppleMusic.kt`, 호스트 허용 목록·nonce 브리지)가 MusicKit으로 소리를 내고, `ApplePlayback`이 상태를 `PlayerStore`에 쓰며, `playback/StorePlayer.kt`(Media3 `SimpleBasePlayer`)가 그 상태를 `PlaybackService`의 `MediaSession`·알림에 보여 줍니다. YTM 웹 플레이어도 같은 구조로 **MediaSession·알림·잠금 화면 버튼 연결 자체는 가능**합니다.

### 6.2 그러나 허용된 백그라운드 재생 경로가 없음

- 공식 IFrame 경로: 백그라운드 재생 금지(III.I.9), 플레이어가 화면에 보여야 함. [S7][S8]
- YTM 웹 플레이어 경로: Premium이 아니면 YouTube가 서드파티 브라우저의 백그라운드 재생을 2026년 2월부터 막았고, "백그라운드 재생은 Premium 전용 기능"이라고 밝혔습니다. [S18] YouTube 고객센터도 백그라운드 재생을 Premium 계정의 모바일 앱 기능으로 설명합니다. [S19]
- Premium 계정이라도, 숨은 WebView로 웹 플레이어를 스크립트 조작하는 것은 약관의 "자동화 수단"·"방해" 조항에 걸릴 소지가 있고(4장), 애초에 그 WebView에 로그인하는 단계가 막혀 있습니다(2.1).
- MusicKit JS는 Apple의 공식 웹 SDK라 Apple Music 구조가 성립하지만, YTM에는 그에 해당하는 공식 웹 SDK가 없습니다.

### 6.3 혼합 Queue(Spotify·Apple·Local과 함께)

- `MixedQueue.Backend`는 `playLocal`/`playSpotify`/`findLocal`/`findOnSpotify`로 고정돼 있고, Apple도 아직 들어가 있지 않습니다. 새 Provider를 넣으려면 `playEntry(source)`처럼 Provider 일반화가 먼저 필요합니다.
- 곡 종료 감지는 Spotify 전용 `onSpotifyState()` 규칙뿐이라, YTM용 종료 판정을 따로 만들어야 합니다.
- `PlayRouter`는 `local → apple → spotify` 순서의 `when` 분기가 모든 명령에 하드코딩돼 있어, 네 번째 백엔드를 넣으면 모든 분기를 고쳐야 합니다.
- 결정적인 제약은 6.2입니다. 화면이 꺼진 상태에서 Spotify 곡이 끝나고 다음 곡이 YTM이면, 그 곡을 시작하는 것 자체가 백그라운드 재생이라 정책상·실제로 막힙니다. **그래서 혼합 Queue 운용은 YTM이 재생 Provider인 한 성립하지 않습니다.**

---

## 7. 선택지와 권장안

| 안 | 내용 | 정책 | 유지보수 | 판단 |
|---|---|---|---|---|
| **A** | YTM 재생 Provider를 만들지 않음. 미구현 토글 정리만 | 문제 없음 | 없음 | **권장** |
| **B** | 공식 Data API + 본인 Client ID + Custom Tabs OAuth로 **YouTube 좋아요·재생목록을 읽어 Spotify/Apple/Local 곡으로 매칭해 Siren 통합 플레이리스트로 가져오기**. 재생은 기존 Provider가 함 | 공식 API 범위 안(30일 재인증·삭제 규칙 지켜야 함) | 낮음 | 원하시면 별도 승인 후 |
| C | 옛 계획: 숨은 WebView로 YTM 웹 플레이어 조작 | 로그인 차단, 약관 소지, 무료 계정 백그라운드 불가 | 높음(웹 변경마다 고장) | 비권장 |
| D | InnerTube 스트림 추출 재생 | 약관·정책 위반, 로드맵 5.2 금지 | 매우 높음 | 제외 |

B안을 고르실 경우의 범위와 한계:

- 읽기 전용 시작: `youtube.readonly`로 좋아요 영상·내 재생목록 → 매칭 결과 미리보기 → 사용자가 확인한 곡만 Siren 플레이리스트에 저장.
- 매칭은 ISRC가 없어 추정 매칭이므로, P3의 "추정 매칭" 표시와 사용자 확인을 그대로 씁니다. 커버·라이브·리믹스 자동 치환 금지(로드맵 5.3).
- YTM 보관함의 저장한 앨범·아티스트, YTM 가사는 공식 API에 없어 가져올 수 없습니다.
- 좋아요를 YouTube 쪽으로 보내는 쓰기 동기화는 하루 약 200회 한도(50단위)라, 필요하면 2단계로 미룹니다.
- 첫 단계 전 확인할 것: Google Cloud 앱 "Personal" 유형에서 refresh token이 7일 뒤에도 살아 있는지, YTM 좋아요가 `myRating=like`에 나오는지.

### 실계정·실기기 확인이 필요한 항목(조사로 확정 못 함)

1. YTM 앱에서 누른 좋아요가 YouTube Data API `videos.list?myRating=like` 결과에 나오는지
2. Google Cloud "Personal" 유형 OAuth 앱의 refresh token 유지 기간
3. 현재 2.5.0 빌드에서 계정 팝업의 YouTube Music 토글을 눌렀을 때 무엇이 보이는지

---

## 8. 출처 (2026-12-11 확인)

- [S1] YouTube APIs and services — https://developers.google.com/youtube/apis
- [S2] YouTube Android Player API (지원 중단 안내) — https://developers.google.cn/youtube/android/player?hl=en
- [S3] Data API 할당량 계산기 — https://developers.google.com/youtube/v3/determine_quota_cost
- [S4] Data API 변경 이력(2026-06-01 search.list 별도 버킷 등) — https://developers.google.com/youtube/v3/revision_history
- [S5] Implementation: Ratings — https://developers.google.com/youtube/v3/guides/implementation/ratings
- [S6] YouTube Data API Overview — https://developers.google.com/youtube/v3/getting-started
- [S7] YouTube API Services Developer Policies — https://developers.google.com/youtube/terms/developer-policies
- [S8] Required Minimum Functionality — https://developers.google.com/youtube/terms/required-minimum-functionality
- [S9] Google 개발자 블로그: 보안이 약한 브라우저·앱 차단 안내 — https://developers.googleblog.com/en/guidance-to-developers-affected-by-our-effort-to-block-less-secure-browsers-and-applications/
- [S10] Google 개발자 블로그: 내장 WebView OAuth 차단 — https://developers.googleblog.com/en/upcoming-security-changes-to-googles-oauth-20-authorization-endpoint-in-embedded-webviews/
- [S11] Google Cloud: Manage App Audience — https://support.google.com/cloud/answer/15549945
- [S12] ytmusicapi OAuth 설정 — https://ytmusicapi.readthedocs.io/en/latest/setup/oauth.html
- [S13] ytmusicapi 토론 #682 (2024-11 OAuth 고장) — https://github.com/sigma67/ytmusicapi/discussions/682
- [S14] ytmusicapi 문서 — https://ytmusicapi.readthedocs.io/
- [S15] YouTube 서비스 약관 — https://www.youtube.com/terms
- [S16] PiunikaWeb: NewPipe "content unavailable" (2026-01-28) — https://piunikaweb.com/2026/01/28/newpipe-content-unavailable-error-fix/
- [S17] yt-dlp PO Token Guide — https://github.com/yt-dlp/yt-dlp/wiki/PO-Token-Guide
- [S18] 9to5Google: 서드파티 브라우저 백그라운드 재생 차단 (2026-02-02) — https://9to5google.com/2026/02/02/youtube-background-playback-workarounds-not-working-third-party-browsers/
- [S19] YouTube 고객센터: 백그라운드 재생 — https://support.google.com/youtube/answer/7356379

코드 근거(태그 `next-v2.5.0`): `next/src/main/kotlin/com/oneuibook/siren/next/` 아래 `state/PlayerState.kt`, `browse/BrowseItem.kt`, `browse/BrowseModel.kt`, `browse/Account.kt`, `playlist/UnifiedPlaylists.kt`, `playlist/MixedQueue.kt`, `playback/PlayRouter.kt`, `playback/PlaybackService.kt`, `playback/StorePlayer.kt`, `apple/ApplePlayback.kt`, `apple/AppleMusic.kt`, `lyrics/YouTube.kt`, `lyrics/VideoWeb.kt`; 문서 `docs/APP_REWRITE.md` 5·8절, `docs/PLAYER_REWRITE.md`, `docs/PLAN.md` M1.
