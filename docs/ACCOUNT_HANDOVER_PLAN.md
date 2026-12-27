# 로그인 넘겨받기 계획

2026-12-27. 한 기기에서 한 로그인을 사용자의 다른 Siren 기기(휴대폰, 태블릿, PC)가 넘겨받게 합니다.
이 문서는 조사 결과와 할 일을 적은 지시서이고, 코드는 따로 코딩 스레드가 만듭니다.

- 기준: PC 줄 `claude/project-thread-h2ucww` `25739b554`(코어·휴대폰·PC가 한 나무). 이 브랜치(`claude/project-thread-4jp30y`)는 거기에 이 문서만 더한 것입니다. 휴대폰 줄은 `claude/project-thread-4ap90z`.
- 들어갈 빌드: 26.1227.x 다음 휴대폰 테스트 빌드와 PC 빌드. **두 기기 모두 새 빌드여야** 됩니다. 워치는 할 일 없음.
- 새 라이브러리 없음(`ring`의 P-256, `webview2-com`은 이미 씀). 버전은 올리지 않음(빌드를 만드는 쪽이 올림).
- **규칙이 바뀝니다**: 로그인 값이 처음으로 기기 밖으로 나갑니다. §6의 문장을 첫 커밋에서 `CLAUDE.md`에 넣습니다.
- **만들었음**(브랜치 `claude/account-handover`). 이 계획과 달라진 다섯 가지와 까닭은 `docs/PROGRESS.md` "로그인 넘기기: H1·H2·H3". 특히 §5 H1의 "둘 이상이면 하나씩"은 하지 않음.
- 사용자의 진짜 로그인 값은 누구도(코딩 스레드, 테스트, CI) 다루지 않습니다. 테스트는 지어낸 값만 씁니다.

## 1. 사용자가 고른 것

- 12-27 19:26 KST "PC판, 폰 로그인할때 외부에서 못가져오나". 크롬·엣지의 로그인을 읽는 것은 하지 않기로 함(막혀 있고, 백신이 악성으로 봄).
- 카드 19:29 KST **"알아보고 되면 만들기"**: 폰과 PC끼리 로그인을 넘겨받기. 카드에 적힌 조건: 넘길 때마다 주는 기기에서 사용자가 직접 허락.
- 카드 19:35 KST **"Spotify 웹까지 시험"**: 확실한 것(§2의 가~다)에 더해 Spotify 웹 플레이어 로그인을 테스트 빌드에서 넘겨 봄. **YouTube Music은 넣지 않음**(기기마다 로그인).

## 2. 조사 결과

근거의 종류: **공식** = developer.spotify.com(12-27에 읽음), **코드** = 이 저장소, **실사용** = 사용자가 지금 그렇게 쓰고 있음, **시험** = 실기기로만 알 수 있음.

| | 무엇 | 어디에 있나 | 넘길 수 있나 | 근거 |
|---|---|---|---|---|
| 가 | Spotify Client ID | 평문 설정 `client_id`(백업에는 안 들어감) | 됨 | 코드. 비밀이 아닌 고정값(PKCE라 시크릿 없음) |
| 나 | Spotify 로그인(개발자 앱의 토큰) | `SecureVault` `refresh_token`, `access_token` | **복사는 안 됨. 새로 하나 받아서 넘기면 됨** | 공식 + 실사용. 아래 2.1 |
| 다 | 번역 키(DeepL, Google, Papago), Last.fm(키·시크릿·세션), ListenBrainz 토큰 | `SecureVault` | 됨 | 코드. 서비스가 바꾸지 않는 고정값 |
| 라 | Spotify 웹 플레이어 로그인(`sp_dc` 쿠키) | 브라우저 저장소에만. 폰은 WebView의 `CookieManager`, PC는 WebView2 프로필 `OPEN_SPOTIFY` | 될 가능성이 높음 | 시험. 아래 2.2 |
| 마 | YouTube Music(구글 쿠키) | `SecureVault` `ytm_cookie` + 브라우저 저장소 | **넣지 않음** | 아래 2.3 |
| 바 | 음악 서버 비밀번호 | `SecureVault` | 넣지 않음 | `CLAUDE.md`: 링크에 넣지 않는다고 적혀 있고, 사용자가 이번에 바꾸자고 하지 않음 |
| 사 | Soloist 키 | Siren은 저장하지 않음(Soloist가 가짐) | 넣지 않음 | Spotify 약관: 키 공유 금지 |
| 아 | Apple 익명 토큰 | 메모리 | 해당 없음 | 로그인이 아님 |

### 2.1 Spotify 로그인: 복사하면 안 되는 까닭

공식 문서 "Refresh Tokens": 갱신 응답에 새 refresh token이 오면 "store the new refresh token and use it next time, because the old one stops working", 그리고 이미 바뀐 토큰으로 물으면 `invalid_grant`. 두 기기가 같은 토큰을 들고 있으면 먼저 갱신한 쪽만 살고 다른 쪽은 "로그인이 풀렸어요"가 됩니다(`SpotifyAuth.renewed`가 그렇게 처리함).

그래서 **주는 기기가 로그인을 하나 더 받아서**(authorize를 한 번 더) 그것을 넘깁니다. 받는 기기는 자기만의 토큰을 갖고, 주는 기기의 토큰은 건드리지 않습니다.

- 한 Client ID로 여러 기기가 따로 로그인해 같이 쓰는 것: 실사용(사용자의 폰·태블릿·PC가 지금 그렇게 씀).
- 갱신에는 `client_id`와 refresh token만 들어감(공식). redirect 주소는 코드를 바꿀 때만 쓰이므로, 폰이 받은 토큰을 PC가 써도 됨. 문서로는 그렇고, 실기기 확인 ①에서 봄.
- 이미 허락한 앱은 `show_dialog`가 꺼져 있으면(기본) "may be redirected straight to your redirect_uri"(공식). 브라우저에 Spotify 로그인이 남아 있으면 비밀번호 없이 바로 돌아온다는 뜻이지만 "may"이므로, 동의 화면이 한 번 뜰 수 있다고 봄.
- 새 토큰의 180일은 넘겨준 날부터 셈(공식: 사용자가 허락한 때부터).

### 2.2 Spotify 웹 플레이어 로그인

`sp_dc`는 Spotify 웹의 긴 로그인 쿠키입니다(1년). 한 쿠키를 여러 곳에서 몇 달씩 쓰는 사례는 흔하지만 Spotify가 적어 둔 것은 아닙니다. Spotify가 기기에 묶거나 다른 기기에서 쓰이면 끊는지는 **실기기로만** 알 수 있습니다. 풀려도 그 기기에서 웹 플레이어 로그인을 다시 하면 끝이라(계정 자체에는 영향 없음) 사용자가 시험하기로 했습니다.

지금까지 이 쿠키는 "브라우저 엔진 밖으로 나가지 않는다"가 원칙이었습니다(`desktop/native/src/web.rs` 머리말, 폰의 `SpotifyOpen`). 이번에 넘기는 그 순간에만 엔진 밖으로 나옵니다(§5 H3).

Siren의 웹 플레이어 로그아웃은 그 기기의 쿠키만 지웁니다(코드: `SpotifyOpen.signOut`, `forget_site`). 그래서 한 기기에서 로그아웃해도 넘겨받은 다른 기기는 로그인된 채로 남습니다. 화면에 그렇게 적습니다(§4).

### 2.3 YouTube Music을 넣지 않는 까닭

- 구글은 계정 쿠키를 자주 바꿉니다. 한 번 떠 둔 사본은 낡습니다: 사용자의 PC에서 12-24에 겪었고 그래서 `YtmSession`이 Siren 자신의 브라우저 페이지에서 다시 읽습니다(코드). yt-dlp 위키도 같은 말을 합니다.
- 받는 기기의 브라우저 저장소에 쿠키를 심으면 두 브라우저가 한 세션을 각자 갱신하게 됩니다. 구글이 이것을 어떻게 다루는지는 공개된 것이 없고, 크롬은 세션을 기기에 묶는 중이며(Device Bound Session Credentials), 구글은 수상한 세션을 끊고 본인 확인을 요구합니다(Workspace 관리자 문서, 검색 결과로만 읽음: 그 주소는 이 세션에서 막혀 있었음).
- 시험하려면 사용자의 구글 계정 세션을 걸어야 합니다. 사용자가 빼기로 했습니다. 다시 제안하지 않습니다.

## 3. 방식

**주는 기기에서 시작하고, 거기 뜬 여섯 자리를 받는 기기에 입력합니다.** Siren 링크에 기기를 더할 때와 같은 방식이라 사용자가 이미 압니다.

이렇게 정한 까닭:
- 링크의 모든 말은 그룹 키 하나로 암호화됩니다(`seal.rs`). 그룹의 어느 기기든 다른 기기의 이름을 댈 수 있으므로 "○○에서 가져가려고 해요, 허락할까요?"라는 물음은 이름을 믿을 수 없습니다. 주는 쪽에서 시작하면 원하지 않은 물음이 뜰 일이 아예 없습니다.
- 여섯 자리는 `pair.rs`의 방식(P-256 키 합의 + 숫자를 한 비트씩 맞춰 봄)을 그대로 씁니다. 중간에 낀 기기가 맞힐 확률은 100만 분의 1이고 틀리면 그 숫자는 끝납니다. 넘기는 값은 그때 만든 키로 한 번 더 암호화되므로, 나중에 그룹 키가 새어도 녹음해 둔 통신에서 로그인이 나오지 않습니다.
- 두 기기는 이미 링크로 짝지어져 있어야 합니다(이 교환은 링크의 암호화된 통로 안에서만 오감). 새 포트를 열지 않고 새로 알리는 것도 없습니다: PC의 "포트를 열지 않는다"가 그대로입니다.

## 4. 화면

글은 영어·한국어·일본어 셋 다. 폰과 PC가 같이 쓰는 글은 `ui/`에.

**주는 기기**: 설정 > 계정에 줄 "다른 내 기기로 로그인 보내기"(링크가 꺼져 있거나 짝지은 기기가 없으면 흐리게, 까닭 한 줄). 누르면 시트:
1. 보낼 것을 고름. 이 기기에 있는 것만 보임: "Spotify 로그인"(가+나, 기본 켬), "번역 키", "Last.fm·ListenBrainz", 테스트 빌드에서만 "Spotify 웹 플레이어 로그인 (시험)". 아래 작은 글: "YouTube Music과 음악 서버 비밀번호는 기기마다 직접 넣어요."
2. "보내기". Spotify 로그인을 골랐으면 여기서 Spotify 페이지를 한 번 다녀옵니다(§5 H2). 그 전에 한 줄: "Spotify 페이지를 잠깐 다녀와요. 로그인이 남아 있으면 바로 돌아와요."
3. 여섯 자리와 남은 시간(3분, 링크의 `CODE_MS`). "받을 기기의 설정 > 계정 > 다른 기기에서 가져오기에 입력하세요."
4. 끝: "○○에 보냈어요: Spotify 로그인, 번역 키" 또는 못 간 것과 까닭. 시트를 닫거나 3분이 지나면 숫자는 끝나고 받아 둔 새 토큰은 버립니다.

**받는 기기**: 설정 > 계정에 "다른 기기에서 가져오기", 그리고 Spotify 로그인 카드(`SpotifyCard`, PC의 `FirstSetup`)에 같은 버튼. 여섯 자리 입력 → "○○에서 받았어요: …". 입력 칸 아래: "가져오면 이 기기의 같은 로그인은 바뀌어요." 짝지은 기기가 없으면 "먼저 설정 > 내 Siren 기기에서 연결해 주세요"와 그리로 가는 버튼.

**기기를 새로 짝지은 직후**: 숫자를 보여 준 기기(`Pairing::Done { added: true }`)에 버튼 "이 기기로 로그인도 보내기"(같은 시트를 엶). 저절로 보내지는 않습니다.

웹 플레이어 로그인을 고를 때 한 줄: "넘겨받은 기기는 한쪽에서 로그아웃해도 로그인된 채로 남아요. 모두 끊으려면 Spotify 계정 페이지의 '모든 기기에서 로그아웃'을 쓰세요."

## 5. 단계

### H1. 코어: 여섯 자리로 한 덩어리 보내기 (`core/siren-link`)

- 새 파일 `acct.rs`(또는 `link/acct.rs`): `pair::host` / `pair::join`의 절차를 다시 씀. 달라지는 것 셋.
  - 머리말 `SLA1`(짝짓기의 `SLP1`과 달라야 함: 짝짓기 말이 로그인 교환으로 읽히거나 그 반대가 없게). 키를 만드는 HKDF의 info에도 넣음.
  - 덩어리 크기 1바이트~64KiB(짝짓기는 16~64바이트). 그보다 크면 거절.
  - 길: 소켓이 아니라 두 기기 사이에 이미 있는 암호화된 통로. 새 말 `acct`(`wire.rs`): `{t: 교환 id, m: 절차의 한 메시지(base64)}`. `pair`의 함수가 `Read + Write`를 받으므로, 말을 넣고 빼는 막힌 관(pipe)을 하나 두고 짝짓기처럼 이름 붙인 일꾼 스레드에서 돌림. 말 하나를 기다리는 한도 15초.
- 주는 쪽이 숫자를 보이는 동안만 `here`에 `giving: true`. 받는 쪽은 숫자가 입력되면 닿아 있는 기기 가운데 `giving`인 하나와만 시작(둘 이상이면 하나씩, 숫자가 맞는 곳에서 끝남. 틀린 시도는 그 기기의 숫자를 끝냄: 한 숫자에 한 번).
- 끝나면 받는 쪽이 `acctdone` `{t, took: ["spotify", …], failed: […]}`(종류 이름뿐). 주는 쪽은 60초 기다리고, 안 오면 "받았는지 알 수 없어요".
- 옛 빌드의 기기는 `giving`을 모르고 `acct`를 버림: 받는 쪽은 20초 뒤 "숫자를 보여 주는 기기를 찾지 못했어요. 두 기기 모두 새 버전인지 확인해 주세요."
- FFI(`siren-ffi/src/link.rs`): `give_secrets(payload: Vec<u8>)`(숫자를 만들어 `Status`에 `Giving::Showing { code, until }`), `cancel_giving()`, `take_secrets(typed: String) -> bool`, `LinkShell::secrets_came(from: Peer, t: String, payload: Vec<u8>)`, `secrets_taken(t, took, failed)`. 덩어리의 속은 코어가 읽지 않음(JSON은 앱이 만들고 읽음: 금고는 앱에 있음).
- 덩어리는 쓰고 나면 0으로 덮음(Rust 쪽 `Vec`). 파일에 쓰지 않음. `trouble`·`LinkNote`·로그에는 종류 이름과 단계 이름만.
- 링크가 꺼지거나, 와이파이가 끊기거나, 페이지를 떠나면 교환은 끝남.

### H2. Spotify 로그인과 키 (폰 + PC)

덩어리(JSON): `{"v":1,"items":{"spotify":{"client_id","refresh_token","scope"},"translate":{"deepl","google","papago_id","papago_secret"},"lastfm":{"api_key","secret","session","user"},"listenbrainz":{"token","user"}}}`. 고르지 않았거나 없는 것은 넣지 않음. 모르는 항목은 받는 쪽이 버림. **이 목록에 없는 금고 키는 절대 넣지 않음**(테스트로 고정: §7).

- `SpotifyAuth`(`ui/…/spotify/SpotifyAuth.kt`)
  - `grantUrl()`: authorize 주소를 하나 더 만듦. verifier는 금고 `give_pkce_verifier`, state는 `give_pkce_state`(앞에 `g`를 붙여 구분). 자기 로그인의 `pkce_*`는 건드리지 않음.
  - `isGrant(uri)` / `grantFrom(uri): Grant`: state가 `g`로 시작하는 돌아온 주소를 코드로 바꿔 `Grant(refresh, scope)`를 돌려줌. **`store`를 부르지 않음**: 자기 토큰, `era`, `expires_at` 그대로. 한 번 쓰면 verifier와 state를 지움. 응답에 refresh token이 없으면 실패.
  - `take(clientId, refresh, scope)`: Client ID가 다르면 `switchClient`처럼 옛 로그인을 버리고 바꿈. 받은 토큰을 `keep`하고 `token()`을 한 번 불러 확인. `invalid_grant`면 `logout()`(그래서 "풀렸어요" 카드가 뜨지 않음)하고 실패로 답함. 그 밖의 실패(네트워크)는 토큰을 둔 채 성공으로 답함.
  - `SettingsBackup.EXCLUDED`에 `give_pkce_state`, `give_pkce_verifier`.
- 폰: `MainActivity`가 `sirenmusic://callback`을 받을 때 `isGrant`면 `grantFrom`으로(지금의 `handleRedirect` 앞에서 가름). 시스템 브라우저로 여는 것은 지금 로그인과 같음(`AppShell`의 `ACTION_VIEW`).
- PC: 지금 로그인 창은 사생활 보호 창(`with_incognito(true)`)이라 매번 비밀번호를 묻습니다. 넘겨줄 때는, 웹 플레이어에 로그인돼 있으면(`has_session`) 그 프로필(`OPEN_SPOTIFY`)의 창에서 authorize를 엶(동의만 누르면 됨), 아니면 지금의 창. 허용 호스트 목록(`may_sign_in_at`)은 그대로. 이 창에도 스크립트와 메시지는 없음.
- 받는 쪽이 `spotify`를 받으면 로그인 직후와 같은 일을 함(폰: `handleRedirect` 뒤에 하는 것, PC: `PcSpotifyAccount.returned`의 성공 쪽).
- 키들: 받는 쪽은 사용자가 설정에서 넣을 때와 같은 함수로 저장(`Translate`의 `KEYS`, `Scrobbler`의 `K_*`와 이름 설정). 온 것만 덮어씀.
- 리포트·자가 진단·"상태 복사": 한 줄 "sign-in handover: sent N, taken N"(횟수뿐). 값도 계정 이름도 넣지 않음.

### H3. Spotify 웹 플레이어 로그인 (테스트 빌드에서만, 시험)

- 덩어리에 `"spotify_web":{"sp_dc","sp_key"}`. **이 둘만**(`sp_key`는 있으면). `sp_t` 같은 기기 값과 다른 사이트의 쿠키는 넣지 않음.
- 폰 읽기: `CookieManager.getCookie("https://open.spotify.com")`에서 이름으로 고름. 심기: `setCookie(…, "sp_dc=…; Domain=.spotify.com; Path=/; Secure; HttpOnly; Max-Age=31536000")`, `flush()`, `signedCache`를 비우고 숨은 페이지를 로그인 직후처럼 다시 엶.
- PC 읽기·심기: `desktop/native/src/web.rs`에 `site_session(listener)`(프로필 `OPEN_SPOTIFY`의 `GetCookies`에서 두 쿠키)와 `site_session_put(sp_dc, sp_key)`(`CreateCookie` + `AddOrUpdateCookie`, HttpOnly·Secure, 1년). 머리말의 "of its cookie the app is told only whether there is one"을 "넘겨줄 때만 그 값이 앱을 지나감"으로 고침. 값은 설정·금고에 두지 않고 덩어리를 만든 뒤 버림.
- 문: 폰은 테스트 앱(`BuildConfig.DEBUG`)에서만 줄이 보이고, 정식 빌드는 `spotify_web` 항목을 보내지도 받지도 않음. PC는 지금 모든 빌드가 테스트 빌드이므로 상수 하나로 켜 두고, PC 정식판을 낼 때 정함(진행 기록에 적음).
- 실기기 확인 ⑤가 일주일 버티면 정식 빌드에도 넣을지 사용자에게 묻습니다. 그 전에 한쪽이라도 풀리면 H3를 뺍니다.

## 6. 규칙과 문서

`CLAUDE.md` "## 비밀값"에 넣을 문장(첫 커밋에서):

> - 예외(사용자 카드 2026-12-27 19:29 KST "알아보고 되면 만들기", 19:35 KST "Spotify 웹까지 시험"; `docs/ACCOUNT_HANDOVER_PLAN.md`): 사용자의 로그인을 자기 Siren 기기끼리 넘길 수 있습니다. Siren 링크로 짝지은 기기 사이에서만, 주는 기기에서 사용자가 시작해 그때 뜬 여섯 자리를 받는 기기에 입력했을 때만, 그 한 번을 위한 키로 암호화해서(`core/siren-link/src/acct.rs`). 넘기는 것: Spotify Client ID와 받는 기기 몫으로 새로 받은 로그인, 번역 키, Last.fm·ListenBrainz, 테스트 빌드에서만 Spotify 웹 플레이어의 로그인 쿠키. 넘기지 않는 것: YouTube Music 쿠키, 음악 서버 비밀번호, Soloist 키. 받은 값은 `SecureVault`(쿠키는 브라우저 저장소)에만 두고, 오가는 값은 파일·로그·리포트·자가 진단·백업에 남기지 않습니다.

- `docs/SIREN_LINK_PLAN.md`의 "YouTube Music 쿠키, Spotify 토큰은 절대 방으로 보내지 않는다" 옆에: 중계 서버를 쓰던 설계의 문장이고, 2026-12-27부터 위 예외가 있음(YouTube Music 쿠키는 여전히 보내지 않음).
- `docs/PROGRESS.md`에 절 하나. 이 문서의 실기기 확인을 맨 위에.

## 7. 테스트

지우거나 약하게 하는 것 없음. 새로 넣을 것:

- 코어: 맞는 숫자면 덩어리가 그대로 감 / 틀린 숫자는 실패하고 그 숫자는 끝남(같은 숫자로 다시 안 됨) / 녹음한 교환을 다시 틀어도 안 열림 / 한 바이트 바뀌면 실패 / 64KiB 넘으면 거절 / 짝짓기 쪽(`SLP1`)과 섞으면 실패 / 3분 뒤와 취소 뒤에는 `giving`이 꺼짐 / 옛 기기(말을 버림)에는 20초 뒤 포기.
- `SpotifyAuth`: `grantFrom` 뒤에도 자기 `refresh_token`·`access_token`·`expires_at`이 그대로 / state가 다르면 거절 / 같은 주소 두 번은 두 번째 거절 / `take`가 다른 Client ID를 바꿈 / `invalid_grant`면 로그아웃이고 `lapsed`가 아님.
- 덩어리: 고른 것만 들어감 / **표식을 넣은 `ytm_cookie`, 서버 비밀번호, 링크 비밀이 금고에 있어도 덩어리에 그 글자가 없음** / 모르는 항목은 버림.
- 흔적: 표식을 넣은 값으로 한 번 주고받은 뒤 리포트, 자가 진단, 상태 복사, 링크의 `trouble` 줄, 설정 백업 파일에 그 글자가 없음.
- H3: 쿠키 글에서 `sp_dc`·`sp_key`만 고름 / 정식 빌드에서는 줄이 없고 `spotify_web`을 받아도 버림.
- 화면(Robolectric, PC 테스트): 짝지은 기기가 없을 때의 줄, 숫자 화면, 끝 화면.

커밋 전에 `core/`에서 `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo test`.

## 8. [실기기] 확인 (사용자에게, 한 번에 하나씩)

① 폰 → PC, Spotify 로그인: PC는 로그아웃 상태. 폰에서 보내기 → 브라우저가 비밀번호 없이 돌아오는지 → 숫자를 PC에 입력 → PC에 보관함이 뜨는지. 한 시간 뒤와 다음 날 **두 기기 모두** 로그인이 그대로인지.
② PC → 폰, 같은 것.
③ 번역 키와 Last.fm: 받은 기기에서 번역과 스크로블이 되는지.
④ 틀린 숫자: 아무것도 안 넘어가고 숫자가 끝나는지.
⑤ (시험) 웹 플레이어 로그인을 넘긴 뒤 두 기기에서 캔버스가 나오는지: 당일, 다음 날, 일주일 뒤. Spotify에서 "새 기기 로그인" 메일이 왔는지.
⑥ 받은 기기에서 Spotify 로그아웃: 준 기기는 그대로인지.

결과를 받기 전에는 "된다"고 적지 않습니다.

## 9. 하지 않는 것

- YouTube Music 쿠키, 음악 서버 비밀번호, Soloist 키를 넘기는 것.
- 받는 쪽에서 요청해 주는 쪽에 허락 창을 띄우는 것(§3의 까닭).
- 저절로 넘기기(기기를 짝지을 때, 로그인이 풀렸을 때). 늘 사용자가 주는 기기에서 시작.
- 다른 사람과 나누기. 링크는 사용자 자신의 기기끼리입니다.
- 크롬·엣지 등 다른 앱의 로그인 읽기.
