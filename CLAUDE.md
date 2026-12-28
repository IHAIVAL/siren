# Siren — Claude Code 작업 규칙

폴드·태블릿용 음악 앱 Siren입니다. 앱 모듈은 `next/`(Kotlin + Compose), 워치 앱은 `wear/`(폰 앱의 동반 앱, `docs/WATCH_PLAN.md`)이고, 화면이 아닌 부분은 단계마다 `core/`(Rust)로 옮기는 중입니다(`docs/RUST_PC_PLAN.md`).
처음에는 Prism(MIT, `Bundelldebug/prism-music-android` 커밋 `2cde1c7`, 태그 `fork-base`)을 포크해 시작했고, 그 옛 앱(`app/`)은 2.8.7 뒤에 지웠습니다. 2026-12-21 포크 네트워크에서 분리해 지금은 독립 저장소입니다(Prism MIT 고지는 `LICENSE`·README에 유지).
설계는 `docs/APP_REWRITE.md`, 버전은 `docs/VERSIONING.md`, 진행 상황과 결정은 `docs/PROGRESS.md`에 있습니다. 작업 전에 읽습니다.
화면 규칙은 `docs/DESIGN.md`(지금 맞는 것만 모음), 빌드마다 확인할 것은 `.claude/skills/verify/SKILL.md`에 있습니다. 화면을 고치기 전과 빌드를 넘기기 전에 각각 봅니다.

## 진행

- 문서와 코드가 다르면 코드를 따르고 차이를 보고합니다.
- [실기기] 항목은 체크리스트로 사용자에게 요청하고, 결과를 받기 전에는 완료로 표시하지 않습니다.
- 테스트를 지우거나 약화하지 않습니다. 실패는 환경 차이 / 원본에도 있던 실패 / 내 변경으로 나눠 보고합니다. (예외: 지시서가 삭제하라고 한 기능의 테스트 정리. 목록을 보고)
- 지시서에 없는 기능 추가와 리팩터링은 하지 않고 제안만 합니다.
- 진행 상황과 결정은 `docs/PROGRESS.md`에 적습니다.

## 하지 않는 것

- Cider의 코드·아이콘·이미지·오디오 프리셋 사용, Cider APK 디컴파일 참고.
- DRM 우회, 스트리밍 음원 추출·저장, 프록시·VPN 지역 제한 우회.
  - 예외(사용자 결정 2026-12-12 13:28 KST "직접받기 bichird 참고"): Siren Next의 YouTube Music 곡은 YouTube에서 오디오 스트림 주소를 직접 받아 재생합니다(`core/siren-sources/src/ytm/stream.rs`, 앱 쪽 창구는 `next/…/ytm/YtmStream.kt`). 재생만 하고 파일로 저장하지 않으며(메모리 재생 버퍼뿐), 암호화(DRM) 형식은 건너뛰고, 로그아웃 상태로만(쿠키·남의 토큰 없음), 프록시·VPN 없이. BitChord·Echo 등 GPL 앱의 코드는 복사하지 않습니다(방식만 참고).
    - 추가 승인(사용자 카드 2026-12-12 23:39 KST "봇 확인 우회를 직접 승인"): 재생 요청에 익명 방문자 ID(visitorData)를 붙이고 iOS 클라이언트를 예비로 씁니다. 계정·쿠키는 여전히 쓰지 않습니다.
    - 변경(사용자 2026-12-13 "국내는 무료 없다니까?", "bitchord 구현법을 참고해 걍 안되는건 전부", 카드 02:12 KST "InnerTubeX 라이브러리 추가"): 재생 요청은 먼저 사용자 본인의 YouTube Music 로그인 쿠키로 InnerTubeX(`MetrolistGroup/innertubex`, GPL-3.0)를 통해 보내고(Premium 음질), PO 토큰은 숨은 WebView에서 YouTube BotGuard로 만듭니다(`ytm/YtmBotGuard.kt`). 쿠키는 미디어 요청·로그·리포트에 넣지 않습니다. 실패하면 로그아웃 클라이언트로. 이 라이브러리 때문에 Siren Next APK는 GPL-3.0 저작물입니다.
    - 추가(사용자 카드 2026-12-23 17:29 KST "영상인 곡부터", 계획 `docs/VIDEO_PLAN.md`): YouTube 영상의 화면(화면만 든 스트림)도 같은 조건으로 받아 플레이어에 보여 줍니다. 재생만 하고 저장하지 않으며(메모리 버퍼뿐, 임시 파일 없음), 암호화(DRM) 형식은 건너뛰고, 미디어 요청·로그·리포트에 쿠키를 넣지 않습니다. 봇 확인을 넘는 새 방법은 넣지 않습니다. 정해진 범위는 영상인 곡(동영상·뮤직비디오 항목)이고, 일반 노래·Spotify·내 기기 곡에 영상을 붙이는 것은 따로 정합니다.
    - 추가(사용자 2026-12-27 17:02 KST "어차피 폴백용 무료아이디용이니까 괜찮지 않나", 22:26 "아니 비공식으로 가다", 계획 `docs/YT_PLAIN_PLAN.md`): 폴백 모드에서 YouTube Music의 노래 검색이 한 줄도 주지 않고 앨범 페이지에도 그 곡이 없을 때만, 일반 YouTube 검색으로 찾은 영상의 소리를 같은 조건으로 틉니다. 검색에는 곡 제목과 가수만 보내고 계정·쿠키·방문자 ID는 붙이지 않습니다.
  - 예외(사용자 2026-12-25 03:25 KST "곡 공유할때 캔버스내 움직이는 커버로 영상 만들기"): 곡을 공유할 때 그 곡의 Canvas 클립이나 움직이는 커버(Apple Music의 것, 사용자가 넣은 것)로 소리 없는 MP4를 만들어 사용자가 고른 앱에 넘깁니다(`next/…/share/ShareVideo.kt`). 사용자가 공유를 누를 때와 자가 진단에서만 만들고(자가 진단의 것은 바로 지움), 소리는 넣지 않으며(03:26 KST "아 그러면 뭐 됐음"), 영상을 받는 주소와 토큰의 쓰임은 재생 화면과 같습니다. 암호화(DRM) 형식은 다루지 않습니다.
  - 공유(사용자 2026-12-26 12:52 KST "내 로컬곡 공유하면 음원 나오게", 12:54 "체크박스로 하지"): 공유 영상의 소리와 "음원 파일도 보내기"는 사용자의 파일인 곡(휴대폰 저장소, PC 음악 폴더, 자기 음악 서버)에만 있습니다. Spotify·YouTube Music 곡의 소리는 어떤 공유물에도 넣지 않습니다(같은 재생기로 트는 YouTube Music 곡 포함, `LocalSong.ytm`). 가사 영상도 그 곡의 클립 위에서 만듭니다(12:55 "가사공유할때 클립성도 되나?", 12:56 "ㅇㅇ").
  - 예외(사용자 카드 2026-12-26 14:23 KST "Spotify 30초 클립 쓰기", 계획 `docs/PREVIEW_FEED_PLAN.md`): 미리듣기 화면은 Spotify가 공개 임베드 페이지(`open.spotify.com/embed/track/…`)에 올려 둔 30초 미리듣기 MP3(`p.scdn.co/mp3-preview/…`)를 받아 들려줍니다. 재생만 하고 저장하지 않으며(메모리 버퍼뿐), 요청에 계정·토큰·쿠키를 넣지 않고, 30초 클립 말고 다른 소리는 받지 않습니다. 이 클립으로 곡 전체를 대신하지 않습니다.
- 남의 토큰 사용(Apple Music 웹 플레이어, Cider 서버 등).
  - 예외(사용자 결정 2026-12-12 "bitchord 구현법을 참고해 걍 안되는건 전부", 토큰 카드에 "항상"): Siren Next는 Apple Music
    웹 플레이어(music.apple.com) 스크립트에 들어 있는 익명 토큰(발급자 AMPWebPlay)으로 Apple 카탈로그(`amp-api.music.apple.com`)에서
    움직이는 커버·앨범 설명·아티스트 영상만 읽습니다(`core/siren-sources/src/apple/catalog.rs`, 창구는 `ui/…/art/AppleWeb.kt`). 토큰은 메모리에만 두고(파일·로그·자가진단에 없음)
    카탈로그 호스트에만 보내며, 로그인·사용자 토큰·재생에는 쓰지 않습니다. BitChord 코드는 복사하지 않습니다(방식만 참고).
- Spotify의 Soloist(PC판: 사용자 카드 2026-12-24 00:00 KST "만들기 시작", 설계 `docs/SOLOIST_PLAN.md`. 휴대폰은 테스트 빌드에만: 사용자 2026-12-26 20:16 KST "ㅇㅇ", 카드 20:19 KST "Siren 안에 넣기", 설계 `docs/SOLOIST_PHONE_SIREN_PLAN.md`)를 아래 밖으로 쓰는 것. 코드는 PC가 `desktop/…/SpotifySoloist.kt`, `SoloistFiles.kt`, `SoloistFetch.kt`, 휴대폰이 `next/…/spotify/soloist/`와 `soloist-runtime/`.
  - 프로그램 파일을 저장소·CI·PC zip·APK에 넣지 않습니다. Siren은 사용자가 단추를 누를 때만, Spotify의 주소 하나(`https://soloist-builds.spotifycdn.com/soloist_release_windows_x86_64.zip`)에서 사용자의 PC로 받습니다(사용자 카드 2026-12-24 17:18 KST "누르면 Siren이 받기". 같이 물은 "만료 전에 저절로 받기"는 고르지 않았으므로, 누르지 않은 때에 받는 코드는 두지 않음). 요청에 계정·토큰·키·PC 이름을 넣지 않고, 다른 서버로 넘기면 받지 않습니다. 사용자가 직접 받은 zip을 고르는 길도 남깁니다.
  - 받은 것이든 고른 것이든 Spotify의 서명을 확인하기 전에는 실행하지 않고, 서명이 없으면 쓰지 않습니다. 파일을 고치거나 뜯어보지 않습니다.
  - 문서에 있는 명령줄과 WebSocket 명령만 쓰고, 소켓은 `127.0.0.1:0`에만 엽니다. 문서에 없는 `prefs`나 Spotify 내부 서비스에는 쓰지 않습니다.
  - 사용자의 키는 `setup-api-key`의 표준 입력으로 한 번 넘기고 지웁니다. 저장·로그·리포트에 남기지 않고 `--api-key`는 쓰지 않습니다.
  - Soloist의 소리를 받거나 분석하거나 저장하지 않고(Windows의 프로그램별 음량만 움직임), Soloist가 쓰는 글은 읽고 버립니다. 로그인·Premium 확인·90일 만료를 우회하지 않습니다.
  - 기본은 꺼짐이고, Defender를 끄라고 안내하지 않습니다.
  - 휴대폰에서 다른 점: 받는 주소는 `https://soloist-builds.spotifycdn.com/soloist_release_arm64.tar.gz` 하나이고, 리눅스 파일에는 Spotify의 서명이 없어 사용자가 고른 파일은 받지 않습니다. Soloist의 소리는 Siren의 소리 엔진을 지나 출력으로만 가고(메모리에서 출력으로), 파일·로그·리포트로 쓰지 않으며 재생에 필요한 것 말고는 분석하지 않습니다. Soloist가 쓰는 글에서는 기기 알림에 필요한 줄만 쓰고 나머지는 읽고 버립니다. Soloist가 스스로 하는 통신과 오류 보고를 막지 않습니다. Android 14 이상에서만 켭니다.
- 원본 저장소 `Bundelldebug/prism-music-android`에 push 또는 PR.

## 비밀값

- 서명 키(`*.jks`)와 비밀번호는 저장소, APK, 로그 어디에도 넣지 않습니다.
- 앱에서 사용자가 입력하는 토큰·API 키는 `SecureVault`로 저장합니다.
  - 예외(사용자 카드 2026-12-27 19:29 KST "알아보고 되면 만들기", 19:35 KST "Spotify 웹까지 시험"; `docs/ACCOUNT_HANDOVER_PLAN.md`): 사용자의 로그인을 자기 Siren 기기끼리 넘길 수 있습니다. Siren 링크로 짝지은 기기 사이에서만, 주는 기기에서 사용자가 시작해 그때 뜬 여섯 자리를 받는 기기에 입력했을 때만, 그 한 번을 위한 키로 암호화해서(`core/siren-link/src/acct.rs`). 숫자 하나는 두 기기 사이에서 한 번만 쓰고, 받는 기기는 그 숫자를 다른 기기에 다시 대 보지 않습니다. 넘기는 것: Spotify Client ID와 받는 기기 몫으로 새로 받은 로그인, 번역 키, Last.fm·ListenBrainz, 테스트 빌드에서만 Spotify 웹 플레이어의 로그인 쿠키. 넘기지 않는 것: YouTube Music 쿠키, 음악 서버 비밀번호, Soloist 키. 받은 값은 `SecureVault`(쿠키는 브라우저 저장소)에만 두고, 오가는 값은 파일·로그·리포트·자가 진단·백업에 남기지 않습니다.
- 빌드용 로컬 값은 git이 무시하는 `local.properties`, `keystore.properties`에 둡니다.

## 보안 (약화 금지, 새 코드도 같은 수준)

- `allowBackup=false`, 평문 통신 금지(`network_security_config`)
  - 예외(사용자 2026-12-22 22:27 KST "일단 webdav랑 ftb랑 캐싱이랑 다 만들어서 줘", 계획 `docs/NETWORK_SOURCES_PLAN.md`의 추천대로): 사용자가 직접 추가한 FTP 서버만, 그 서버 화면에서 "암호화 없이 연결"을 켰을 때 평문 FTP로 연결합니다(`core/siren-sources/src/folders/ftp.rs`). 기본은 FTPS이고 저절로 평문으로 내려가지 않으며, 켠 동안 경고를 보여 줍니다. WebDAV는 https만. `network_security_config`는 그대로 둡니다.
  - 예외(사용자 카드 2026-12-26 20:19 KST "Siren 안에 넣기", 그 카드와 같이 알림): Soloist의 조종 소켓은 Spotify가 암호화 없이 만들어서, 휴대폰 안의 `127.0.0.1`로만, 주소가 루프백인지 확인하는 소켓 코드로 붙습니다. `network_security_config`는 그대로 둡니다.
  - 음악 서버의 TLS(`core/siren-net/src/server.rs`): 폰이 모르는 인증서(NAS가 스스로 만든 것)는 거부하고, 사용자가 지문을 보고 "이 서버만 신뢰"를 눌렀을 때만 그 서버의 그 인증서 하나를 받습니다. 바뀌면 다시 거부하고, 모든 인증서를 받는 코드는 두지 않습니다. 서버 비밀번호는 `SecureVault`에만 두고 링크·백업·로그·리포트에 넣지 않습니다.
  - 예외(사용자 2026-12-23 15:55 KST "ㅇㅇ"): 워치 앱 설치용 ADB 연결(`core/siren-adb`)에서만 워치의 인증서를 따지지 않습니다(무선 디버깅에서는 워치가 인증서로 자신을 증명하지 않음). 대신 6자리 코드로 짝을 맺고, 설치는 워치의 Siren이 블루투스로 같은 빌드라고 답해야 성공입니다. 보내는 것은 검사한 Siren 워치 앱과 정해진 명령뿐이고, 키는 Android Keystore에만 둡니다. 다른 연결은 모두 그대로 거부합니다.
- 내려받은 프로그램을 실행하는 것은 Soloist 하나뿐입니다(같은 카드 2026-12-26 20:19 KST): 사용자가 눌러 Spotify의 주소에서 받은 파일을, 앱에 든 실행기로, 앱의 환경 변수를 넘기지 않고 띄웁니다(`next/…/spotify/soloist/LinuxRuntime.kt`). 이 길로 띄우는 다른 것은 앱에 든 우리 확인 프로그램뿐이고, 다른 파일을 실행하는 코드를 두지 않습니다.
- WebView 오리진 허용 목록과 브리지 nonce (`SpotifyWeb`)
- API 호스트 허용 목록 (`SpotifyApi.isAllowedApiUrl`, 검사는 `core/siren-sources/src/spotify/api.rs`)
- 업데이트 APK의 패키지명·서명 인증서 검증 (`next/…/settings/Updater.kt`)

## 코드

- 새 Kotlin 파일은 패키지 `com.oneuibook.siren.next` 아래에 둡니다.
- 앱에 들어가는 라이브러리는 Kotlin 표준 라이브러리 외에는 추가 전에 이유를 알리고 승인받습니다. 승인된 것: Siren Next의 InnerTubeX(GPL-3.0)와 Ktor(사용자 카드 2026-12-13), InnerTubeX 0.14.0에 딸린 QuackJS 0.1.4(GPL-3.0; 사용자 2026-12-23 15:38 KST "ㅇㅇ"), 음악 서버 SMB용 smbj 0.15.0과 딸린 것(Bouncy Castle bcprov, mbassador, asn-one, slf4j-api; 사용자 카드 2026-12-21 23:55 KST "smbj 추가 승인", PC판에도 카드 2026-12-25 11:21 KST "넣기"), Rust 코어의 UniFFI·JNA·tokio·serde·serde_json(사용자 카드 2026-12-22 08:27 KST, 아직 직접 쓰는 것은 UniFFI와 JNA뿐). Rust 코어의 regex(regex-syntax가 딸려 옴)·unicode-normalization·quick-xml(사용자 카드 2026-12-22 21:04 KST). 그 뒤 단계의 크레이트는 `docs/RUST_PC_PLAN.md` §12의 목록대로 승인됨(사용자 2026-12-22 22:19 KST "러스트 그냥 묻지말고 전부 쭉 해", 이 목록은 카드 2026-12-23 12:54 KST "적기"; librespot 제외): 소리 symphonia·symphonia-adapter-libopus(libopus)·rubato, 링크 암호 ring, 네트워크 reqwest·rustls(ring)·rustls-platform-verifier·tokio. 워치 앱 설치의 6자리 코드(SPAKE2)용 curve25519-dalek 5.1.0(BSD-3-Clause, 사용자 2026-12-23 15:55 KST). 워치 연결용 play-services-wearable 20.0.1(사용자 카드 2026-12-22 22:41 KST "Google 것 넣기". 소스 비공개라 테스트 빌드에만 넣고 정식 빌드에는 없음, 사용자 카드 2026-12-23 21:03 KST "정식 버전에서는 빼기"). 워치 앱(`wear/`)에만 타일용 Wear Tiles 1.6.2와 ProtoLayout 1.4.2(Apache-2.0, 사용자 카드 2026-12-23 00:12 KST "넣기"), 나우바용 wear-ongoing 1.1.1과 시계 화면용 watchface-complications-data-source 1.3.0(Apache-2.0, 사용자 카드 2026-12-23 03:16 KST "둘 다 넣기"). 휴대폰 테스트 빌드에만(정식 빌드에는 없음) Soloist를 띄우는 리눅스 런타임: Debian 13의 glibc 2.41(LGPL-2.1-or-later, `libc.so.6`의 세 곳을 고침: `soloist-runtime/glibc/prepare.py`), libgcc_s와 libatomic(GPL-3.0 + GCC Runtime Library Exception, 그대로)(사용자 카드 2026-12-26 20:19 KST "Siren 안에 넣기"). PC판(`desktop/`)의 Compose Multiplatform·cpal·wry·tao(사용자 카드 2026-12-23 00:12 KST, 휴대폰 앱에는 넣지 않음)와 영상 속 가사를 읽는 ONNX Runtime 1.32.0(MIT, 휴대폰과 같은 것. zip에는 Java 부분만 넣고 Windows용 파일은 처음 쓸 때 Maven Central에서 받아 SHA-256을 확인함, 사용자 카드 2026-12-25 12:49 KST "휴대폰과 같은 방식"), InnerTubeX(GPL-3.0)·Ktor(사용자 카드 2026-12-23 04:31 KST, 그래서 PC 앱도 GPL-3.0 저작물). 테스트 전용(`testImplementation`)은 JUnit 4, Robolectric.
- UI는 Jetpack Compose이고, Material 라이브러리는 쓰지 않습니다.
- 문자열은 영어(`values`), 한국어(`values-ko`), 일본어(`values-ja`) 세 파일에 모두 넣습니다.

## Rust 코어 (`core/`)

- 크레이트를 새로 넣으려면 Kotlin 라이브러리와 똑같이 먼저 승인받습니다(`docs/RUST_PC_PLAN.md` §12에 단계별 목록).
- 툴체인은 `core/rust-toolchain.toml`에, 의존성은 `core/Cargo.lock`에 고정합니다. UniFFI는 정확한 버전(`=`)으로 둡니다(생성기와 라이브러리가 같아야 함).
- Kotlin 바인딩은 Gradle이 빌드할 때 만듭니다(패키지 `…next.core.ffi`). 만들어진 파일은 고치지도 커밋하지도 않습니다. Android와 PC가 같은 바인딩을 쓰므로 `#[uniffi::export]`한 것은 모든 OS에서 있어야 하고, OS마다 다른 부분은 그 안쪽에서 `cfg`로 나눕니다.
- 오디오 콜백 스레드에서는 잠금, 메모리 할당, 파일 접근, 패닉이 없게 합니다. `unsafe`에는 `// SAFETY:` 한 줄을 붙입니다.
- `network_security_config`는 Rust 소켓에 적용되지 않습니다. 그래서 코어의 웹 요청은 `siren-net`으로만 보냅니다: https만, 키·토큰·쿠키가 붙는 요청은 갈 수 있는 호스트를 적고, Android에서는 인증서를 폰이 판단합니다(`next/…/core/PhoneTrust.kt`).
- 코어 버전은 `core/Cargo.toml`의 `[workspace.package] version`(앱 버전과 별개). 설정 > 정보와 자가 진단에 보입니다.
- 커밋 전에 `core/`에서: `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo test`.

## Git과 라이선스

- 원격: `origin` = `IHAIVAL/siren`. Prism 원본은 참고로 읽기만 합니다(필요하면 `upstream` 원격으로 추가, push 금지).
- 작업 브랜치는 `main`에서 만들고, 배포한 커밋을 `main`에 올립니다(깃허브 첫 화면이 main의 README를 보여 줌).
- 커밋 하나에 변경 하나, 메시지 앞에 버전 번호. 예: `2.8.7: …`
- `LICENSE`의 원본 저작권 문구는 유지하고 포크 저작권 줄을 추가합니다.
- 앱 이름·아이콘에 Spotify, Apple Music, Cider 상표를 쓰지 않습니다(소스 이름 표시는 예외).

## 작업 환경

- 실기기 확인은 Windows PC의 로컬 Code 세션에서 합니다. 클라우드 세션은 개인 환경 `siren`(Google Maven·Gradle 배포판 허용)에서만
  빌드와 Robolectric 테스트가 됩니다. 기본 환경에서는 `dl.google.com`, `downloads.gradle.org`가 막혀 빌드할 수 없습니다.
  클라우드에서는 Maven Central 요청이 간헐적으로 404가 나므로 `docs/PROGRESS.md`의 "클라우드 빌드 환경 메모"를 따릅니다.
- 필요한 도구: JDK 21, [rustup](https://rustup.rs)(고정한 Rust와 Android 타깃은 첫 빌드 때 스스로 받음. Windows는 Visual Studio C++ 빌드 도구도 필요), Android SDK(compileSdk는 `next/build.gradle.kts`, platform-tools; AGP 9.5는 build-tools 36.0.0을 씀)와 NDK(`ndkVersion`은 `next/build.gradle.kts`), Git. NDK, CMake(libopus용), cargo-ndk는 없으면 첫 빌드가 받습니다.
- Soloist용 리눅스 런타임(`soloist-runtime/`)은 리눅스에서만 만들어집니다(`python3`, `gcc-aarch64-linux-gnu`, Debian 서버). 없으면 그것만 빠진 채 빌드되고 앱이 그렇다고 말합니다. CI의 테스트 빌드는 `-PsirenSoloistRuntime=require`라 못 넣으면 실패합니다.
- 프로젝트 경로, Android SDK 경로, `GRADLE_USER_HOME`은 ASCII 경로로 둡니다(한글 사용자 폴더 주의).
- 실기기: 폴드6, 탭 S10+를 USB 디버깅으로 연결하고 `adb devices`로 확인.
- 빌드 도구 버전은 기억으로 정하지 않고, 공식 릴리스 노트에서 확인해 고정합니다. 현재 고정값은 `docs/PROGRESS.md`에 있습니다.

표준 명령(PowerShell):

```
.\gradlew.bat :next:assembleDebug        # 테스트용 APK "Siren (테스트)" (정식 앱과 같이 설치됨). Rust 코어까지 같이 빌드
.\gradlew.bat :wear:assembleDebug        # 워치 앱(폰의 디버그 빌드와 같은 키로 서명돼야 서로 통함)
.\gradlew.bat :next:testDebugUnitTest    # 단위 + 동작(Robolectric) 테스트
adb install -r next\build\outputs\apk\debug\next-debug.apk
```

정식 APK는 GitHub Actions `next-release.yml`에서 서명해 만듭니다(서명 키는 저장소에 없음).
