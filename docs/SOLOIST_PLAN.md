# Spotify Soloist로 PC 사이렌에서 Spotify 무손실 재생 (조사와 계획)

12-23 KST, 계획 스레드(Fable, 브랜치 `claude/project-thread-hjonvn`, 기준 `claude/project-thread-h2ucww` @ `c12caa1` = PC 0.6.0). 코드는 쓰지 않았음.

- 사용자 요청(12-23 15:21 KST): 코디네이터의 "Soloist는 PC 사이렌에 붙일 수 있는지 약관과 방법부터 따로 조사해 볼까요?"에 "ㄱㄱㄱㄱ".
- **결정 대기**: §9의 질문(로갈리 확인부터 시작할지). 답이 오기 전에는 코드 없음.

## 1. 결론

1. **약관상 됨, 조건 셋.** 사용자가 자기 키로 자기 PC에서 Soloist를 돌리고 Siren이 그 옆에서 조종하는 것은 Spotify가 문서로 안내하는 쓰임("building your own DIY integrations").
   조건: ① Soloist 실행 파일을 Siren에 넣어 나눠 주지 않음 ② 키는 사람마다 자기 것, Siren에 넣거나 나눠 쓰지 않음 ③ 실행 파일을 고치거나 뜯어보지 않음.
2. **못 읽은 원문이 하나 있음.** 개발자 약관(`developer.spotify.com/terms`)의 Soloist 조항과 개발자 정책 III장. 클라우드 세션이 그 사이트를 막음. 위 결론은 Spotify 문서의 검색 발췌와 그 조항을 인용한 다른 앱 둘로 낸 것(§2).
3. **얻는 것**: Siren PC가 Spotify 앱 없이 Spotify를 FLAC(최대 24비트/44.1kHz)로 재생. 음질 줄에 실제로 온 형식을 표시(지금 계획한 "Spotify 앱으로 재생"은 "Spotify 앱 설정에 따름"까지만). 재생 위치가 이벤트로 와서 가사가 더 정확하고 Web API 호출이 줄어듦.
4. **아직 모르는 것**: 이 PC에서 정말 무손실이 오는지. Spotify 저장소에 "Lossless를 골라도 160kbps만 온다"(#3, Windows 포함), "Windows Insider에서 시작하자마자 죽는다"(#26), "Windows에서 페어링이 안 된다"(#54)가 답 없이 열려 있음. 그래서 **만들기 전에 로갈리에서 15분 확인(S0)**이 먼저.
5. **모양**: 웹 플레이어 옆의 선택 사항(기본은 꺼짐). 코어는 손대지 않음: 코어가 "앱 안 기기"로 아는 자리(`InAppDevice`)에 Soloist를 끼움. Soloist가 안 되면 웹 플레이어(AAC 256)로 돌아감.
6. **작업량**: PC 빌드 3~4번 분량(S0 확인 1, S1 재생 1~2, S2 관리 1). 폰 앱과 코어는 건드리지 않음. 새 라이브러리 없음.
7. **폰·워치**: Spotify가 Android용을 내놓지 않음. 폰은 리모컨으로만 덕을 봄(§8).

## 2. 약관

### 2.1 어디까지 읽었나

| 문서 | 읽은 방법 |
|---|---|
| `github.com/spotify/soloist` README | 원문 전체 |
| 같은 저장소의 라이선스 | **LICENSE 파일이 없음.** README와 행동 강령뿐(커밋 3개, 소스 없음). 실행 파일은 오픈소스가 아니고 Spotify의 약관이 전부 |
| `developer.spotify.com`의 Soloist 문서(개요, 시작하기, 인증, 기본 연동, WebSocket API, 명령줄, 내려받기와 업데이트) | 검색 발췌(쪽 전체는 아님) |
| 12-08 블로그 "Updates to Spotify for Developers" | 검색 발췌 |
| **Developer Terms, Developer Policy** | **못 읽음.** 조항 번호와 내용은 다른 앱의 인용으로만 |
| spotify/soloist 이슈 | 요약 도구를 거쳐 읽음(글자 그대로가 아닐 수 있음) |

### 2.2 결정하는 문장

README(원문):

> "Local WebSocket API: playback control, real-time events, and queue access for building your own DIY integrations"
>
> "If you are building a now-playing display, a hardware controller, or a home automation hook, start here"
>
> "A Premium account is needed to set up Spotify Soloist, but once it's running both Free and Premium users can connect. Premium unlocks lossless audio and mixing"
>
> "A Spotify for Developers account, used to download Spotify Soloist and issue your device credential."

Spotify 문서(검색 발췌):

> "Do not share your Spotify Soloist API key. Each user must generate their own key from Spotify for Developers."
>
> "Keep the API key private. Do not share it with other users. It is for the account that generated it. Spotify Soloist sends it during Spotify Connect login to prove that the device is allowed to use Spotify Soloist."
>
> "The account that generates the key must have Spotify Premium."
>
> "Do not redistribute Spotify Soloist archives or binaries directly. Link users to the official Downloads and updates page instead."
>
> "By using Spotify Soloist, you accept the Spotify Terms and Conditions of Use."

12-08 블로그(검색 발췌): Soloist는 "available for personal use, and gives you an official way to build with Spotify playback". 새 개발자 약관과 정책은 기존 개발자에게 2027-01-07부터 적용.

다른 앱의 인용(원문 확인 못 함):

- SpotOn(MIT) README: "In line with the Spotify Developer Terms (section V.11), Soloist must not be modified, decompiled, disassembled or reverse engineered, and its archives or binaries must not be redistributed."
- Parachord 이슈 #1765: 개발자 정책 III.5(다른 서비스의 콘텐츠와 통합), III.7(다른 소리와 섞거나 겹치기), III.10(개인·비상업 용도), II.5(재생 중 커버·제목·출처 표시), III.13(콘텐츠 분석 금지)을 듦. "Spotify says the key must not be shared or embedded in an app".

### 2.3 질문별 답

| 질문 | 답 | 근거 |
|---|---|---|
| 다른 앱이 Soloist를 시작하고 조종해도 되나 | **됨** | README의 DIY integrations, 공식 "Basic Integration" 안내(같은 기기 연동은 루프백에 묶으라고 함) |
| Siren에 넣어 같이 배포해도 되나 | **안 됨** | "Do not redistribute … archives or binaries directly" |
| Siren이 사용자 대신 Spotify 서버에서 내려받아도 되나 | **적힌 것 없음(회색)** | 문서는 "공식 내려받기 쪽으로 안내하라"까지만. Spotifast, Music Assistant, SpotOn, PyPI `spotify-soloist-client` 넷은 Spotify 서버에서 직접 받음. Parachord는 "Spotify가 말하기 전에는 안 함". Spotify 저장소의 같은 질문(#29)에는 답이 없음. Music Assistant는 12-08 개정 뒤 "약관이 허락하는지 불분명하다"는 경고를 뺌(이유는 안 적음) |
| 키는 무엇을 허락하나 | 그 키를 만든 계정이 Soloist를 쓰는 것. 사람마다 자기 키, 만드는 계정은 Premium | 위 발췌. 키 하나의 기기 수 한도는 못 찾음 |
| 개인 용도만인가 | 그렇게 보임 | 블로그 "available for personal use". 파는 기기는 별도 프로그램(Commercial Hardware)이라고 #29가 적음 |
| 고치기·역공학 | 안 됨 | V.11 인용 |

### 2.4 Siren이 지킬 것 (넣는다면 CLAUDE.md "하지 않는 것"에 올림)

1. Soloist 실행 파일과 압축 파일을 저장소, PC판 zip, 설치 파일, CI 산출물, 업데이트 어디에도 넣지 않음.
2. 키를 Siren에 넣지 않고, 친구에게 줄 때도 각자 자기 키. 키를 로그, 자가 진단, 링크, 백업에 넣지 않음.
3. 실행 파일은 받은 그대로. 문서에 있는 명령줄과 WebSocket 명령만 씀.
4. Soloist의 소리를 캡처, 분석, 저장하지 않음(EQ와 시각화는 Soloist 재생에 없음).
5. 인증, 구독 확인, 90일 만료를 돌아가지 않음.

### 2.5 Soloist와 상관없이 이미 있는 것

개발자 정책의 "다른 서비스와 통합"과 "다른 소리와 겹치기"는 웹 플레이어(Web Playback SDK)로 재생하는 지금도 똑같이 걸림(섞인 대기열, 소스 사이 크로스페이드). 12-01 결정("친구용 알파, ToS 우려는 무시") 아래 있는 것이고 Soloist가 새로 더하는 것은 아님. 원문을 읽게 되면 같이 확인.

## 3. Soloist가 Windows에서 하는 일

출처 표시: [문서] Spotify 문서 발췌, [S] Spotifast(MIT)의 코드와 문서, [이슈 #n] spotify/soloist.

- **무엇**: Spotify가 2026-08-13에 낸 화면 없는 Connect 수신기. "built on the same playback engine as the other Spotify apps". 1.3.10 → 1.4.0 → 2.0.0(12월, 최신 확인분 2.0.0.40, 12-18 빌드). 담당자가 이슈에 답함.
- **받기**: 개발자 사이트의 내려받기 쪽. 파일은 `https://soloist-builds.spotifycdn.com/soloist_release_windows_x86_64.zip`, 키 없이 받아짐 [S]. Spotify가 체크섬이나 서명 목록을 내지 않음 [이슈 #31].
- **시작** [문서]: `soloist.exe -n <기기 이름> -k <키> --ws 127.0.0.1:0`. 그 밖에 `--data-dir`, `--cache-dir`, `--cache-size` [S], `-i/--initial-volume`, `-s/--single-track`, `-p/--pair`, `--audio-device`(2.0.0) [이슈 #30], `--verbose`, `--version`.
  `--ws`가 없으면 API 포트를 열지 않음. 포트 0이면 OS가 고르고 출력에 `websocket server listening on 127.0.0.1:<포트>`가 나옴 [S].
- **키** [이슈 #12, 담당자 12-03]: 1.4.0부터 `soloist setup-api-key`가 표준 입력으로 키를 받아 저장하고, `--api-key`가 없으면 그 키를 씀. 그 전에는 명령줄뿐이라 같은 PC의 다른 프로그램이 명령줄에서 읽을 수 있었음.
- **페어링** [문서, S]: 처음 한 번, 같은 네트워크의 Spotify 앱(PC나 폰)에서 기기 목록의 그 이름을 고름. `--pair`는 Connect로 인증해 자격을 저장하고 끝남. 그 뒤로는 저장한 세션으로 스스로 로그인하고 계정의 기기 목록에 뜸. 폰이 목록에 안 보여 주면 PC의 Spotify 앱으로 [S].
- **출력** [문서]: WASAPI, 시스템 기본 출력. 2.0.0부터 기본 출력이 바뀌면 따라가고 `--audio-device`로 고정할 수 있음 [이슈 #30, 담당자]. 전용(exclusive) 모드는 문서에서 못 찾음. 로그의 출력 형식은 `32-bit-float-pcm, 44100 Hz` [S]: Windows 믹서를 거치므로 출력 기기가 48kHz로 잡혀 있으면 Windows가 바꿈(추정, S0에서 봄).
- **음량**: Connect 음량 0~100, 16단계로만 움직임 [이슈 #50].
- **음질 고르기**: Spotify 앱의 기기 메뉴 → 그 기기 → 음질 설정 → Lossless(Spotify 도움말: Connect 기기는 기기 설정에서 켬). Spotifast는 data 폴더의 `prefs`에 `audio.play_bitrate_enumeration=5`를 써 넣음 [S]: 문서에 없는 방법.
- **실제로 온 음질**: API에 없음 [이슈 #6, 답 없음]. `--verbose` 출력의 `codec: flac`, `bitrate: 1400000 bits/s`, `sample rate: 44100 Hz`, `FileStreamer file average bitrate: …` 줄로 앎 [S `quality.rs`].
- **만료** [문서]: 빌드 날짜 + 90일, 지나면 종료 코드 10. `--version`이 빌드 날짜를 줌. 새 파일로 바꾸고 다시 시작.
- **잠자기·네트워크 끊김**: 문서에서 못 찾음. Spotifast는 소켓이 끊기면 다시 붙고, 죽으면 2·10·30초 뒤 세 번까지 다시 띄우고, 20초 넘게 기기 목록에서 사라지면 페어링을 다시 안내함 [S]. S0에서 봄.
- **Defender**: 정보 없음. 실행 파일이 서명돼 있는지도 모름. S0에서 봄.

알려진 문제(모두 열려 있음, 12-23 기준):

| # | 내용 | Siren에 주는 영향 |
|---|---|---|
| 3 | Lossless를 골라도 Vorbis 160kbps만 옴. Linux, macOS, Windows(1.3.10). prefs를 써도 안 된다는 사람 있음. 담당자 답 없음 | **이게 되면 할 이유가 없음.** S0의 첫째 확인 |
| 26 | Windows 11 Insider(Dev 26340)에서 `--version`조차 못 하고 죽음(1.3.10) | 사용자 PC가 Insider. S0 |
| 54 | Windows에서 모든 Spotify 앱이 "사용할 수 없음"으로 보임(2.0.0.40) | 페어링. S0 |
| 28, 39 | Windows에서 재생 시작 때 죽음, IPv4 주소가 8개를 넘으면 죽음 | 다시 띄우기, 안 되면 웹 플레이어로 |
| 5, 46, 40 | 곡 중간에 조용히 멈춤, 다음 곡에서 멈춤, 여러 곡을 건너뜀 | 코어의 "소리가 안 남" 감시가 그대로 받음 |
| 50 | 음량이 16단계 | 페이드에 못 씀(§6.3) |
| 31 | 내려받은 파일의 진위 확인 수단 없음 | §5 |

## 4. 조종 API와 Siren이 필요한 것

명령 [문서, PyPI `spotify-soloist-client`]: `get_auth_state`, `get_state`, `get_queue`, `play(uri?)`, `pause`, `skip_next`, `skip_prev`, `seek(position_ms)`, `set_volume`, `set_shuffle`, `set_repeat_context`, `set_repeat_track`, `add_to_queue(uri)`, `activate`, `deactivate`.
이벤트: `auth_state`, `playback_state`, `track_changed`, `playback_changed`, `volume_changed`, `device_changed`, `context_changed`, `options_changed`, `position_sync`, `queue_changed`, `command_result`, `error`.

| Siren이 필요한 것 | Soloist | Siren에서 |
|---|---|---|
| 코어가 정한 목록을 넘기기 | 소켓에는 `play(uri)`와 `add_to_queue`뿐. 목록이나 시작 위치는 없음 | **지금처럼 Web API** `PUT /me/player/play?device_id=…`(uris 또는 context + offset). Soloist는 계정의 Connect 기기라 받음(Spotifast가 그렇게 함). 코어 `siren-play/spotify.rs`의 `play_uris`·`play_context`는 그대로 |
| 재생·멈춤·다음·이전·탐색 | 있음 | 소켓으로(지금 `page_*`가 웹 페이지에 하던 것). Web API 호출 없음 |
| 셔플·반복 | 있음 | 1단계는 지금의 Web API 그대로, 뒤에 소켓으로 |
| 재생 위치 | `position_sync`, `get_state`의 `position_ms` + `timestamp_ms` + `speed` | SDK 상태보다 정확. `SdkState`로 바꿔 코어에 줌 |
| 곡 끝 알기 | `track_changed`, `playback_changed` | 같음 |
| 다음 곡 준비, 끊김 없는 연결 | Soloist가 자기 대기열 안에서 스스로 함(조절하는 API는 없음) | Spotify 곡이 이어지는 구간은 지금도 목록째 넘기므로 Soloist가 이어 붙임. 얼마나 매끈한지는 S0 |
| 섞인 대기열(다음이 YouTube Music이나 파일) | 해당 없음 | 코어 그대로. Web API의 uris 재생은 context가 없어 곡 끝에서 멈춤(Spotifast 문서) → 코어가 다음 소스를 시작. 틈은 지금과 같음 |
| 소스 사이 페이드, 건너뛸 때 페이드 | `set_volume`은 16단계 | Windows의 프로그램별 음량(§6.3) |
| Siren 링크로 넘기기 | 해당 없음 | 코어 그대로(위치를 받아 `position_ms`로 시작) |
| 이어서 재생 목록 | `get_queue`, `queue_changed`(앞의 몇 곡만 제목이 있고 나머지는 URI) | 2단계에서 `/me/player/queue` 대신 쓸 수 있음(API 호출 절약) |
| 대기열 고치기 | 추가만 [이슈 #52] | Siren의 대기열은 코어가 가지므로 변화 없음 |
| 실제 음질 | 없음 | 출력 줄을 읽음(§6.4) |
| 기기 id(Web API에 쓸 것) | 소켓이 주는지 모름 | 로그인 뒤 `/me/player/devices`를 한 번 불러 이름으로 찾음(Spotifast 방식). S0에서 소켓이 주는지 봄 |

## 5. 보안

### 5.1 소켓

Spotify 문서: 로컬 WebSocket API에는 "no built-in client authentication, authorization, TLS, Origin validation, CSRF protection", "For same-device integrations, bind to loopback".

- Siren은 항상 `127.0.0.1:0`으로 띄움(주소는 코드의 상수, 설정으로 못 바꿈). 포트는 켤 때마다 달라지고 로그, 자가 진단, 링크에 쓰지 않음.
- **그래도 남는 것**: 같은 PC에서 도는 다른 프로그램(다른 Windows 사용자의 것 포함)과, 포트를 찾아낸 웹 페이지(Origin을 안 보므로)가 소켓에 붙을 수 있음.
  할 수 있는 것: 재생, 멈춤, 탐색, 음량, 셔플·반복, 아무 Spotify 곡 틀기, 대기열에 넣기, 지금 곡·대기열·기기 이름·로그인 여부 읽기.
  문서상 못 하는 것: 키, 계정 비밀번호나 토큰, 소리 데이터.
  Soloist에 인증을 붙일 방법이 없어 막을 수 없음. Soloist는 Siren이 켜져 있을 때만 돌고 Siren이 끝나면 같이 끝남(Job Object).

### 5.2 키

- 입력: 가린 입력칸(`SirenField`), 화면 저장 상태에 남기지 않음(`remember`만).
- 보관: 1.4.0+의 `soloist setup-api-key`에 표준 입력으로 넘기고 **Siren은 보관하지 않는 것**이 첫째 안. Soloist가 어디에 어떻게 두는지 S0에서 봄. 평문 파일이면 Siren의 `SecureVault`(DPAPI)에 두고 켤 때마다 주는 것과 견주어 정함(이 경우 명령줄에 키가 보임).
- 어디에도 쓰지 않음: 로그, 자가 진단, 링크, 백업, 저장소, CI. Soloist의 출력에는 키와 계정 이름이 섞여 나오므로 [S] 파일로 남기지 않고, 메모리에서 음질 줄만 읽음.

### 5.3 내려받은 실행 파일

https만, 호스트는 `soloist-builds.spotifycdn.com` 하나(다른 곳으로 넘어가면 버림), 크기 상한, zip 안의 경로 검사(밖으로 못 나감, 링크 거부), 기대한 파일만 풂. Authenticode 서명이 Spotify 것이면 확인(서명이 있는지는 S0). 받은 파일의 SHA-256을 기억해 바뀌면 다시 받음. Defender를 끄라고 하지 않음.

### 5.4 Soloist가 스스로 하는 것

Spotify에 직접 접속하고(Siren의 호스트 허용 목록 밖), 크래시 리포터가 있고 끌 수 없음 [이슈 #34]. 설정 화면에 한 줄로 알림. 페어링 때 mDNS(UDP 5353)와 Connect용 포트를 열어 Windows 방화벽 창이 뜰 수 있음.

## 6. Siren에 넣는 모양

### 6.1 자리

코어는 Spotify의 "앱 안 기기"를 `InAppDevice`(`next/…/spotify/SpotifyPlayback.kt`)로만 앎. PC에서는 지금 `SpotifyPc`(WebView2의 웹 플레이어)가 그 자리. 여기에 두 번째 구현 `SpotifySoloist`를 두고, 둘 중 지금 쓰는 것으로 넘겨 주는 얇은 `PcSpotifyDevice` 하나를 `SpotifyPlayback`에 줌.
코어(`core/`)와 폰(`next/`)은 바뀌지 않음. 기기 이름은 둘 다 `Siren PC`(한 번에 하나만 Spotify에 붙음: Soloist가 준비되면 웹 플레이어는 연결하지 않음).

| `InAppDevice` | Soloist로 |
|---|---|
| `deviceId`, `ready` | 로그인(`auth_state.logged_in`) 뒤 찾은 Connect 기기 id |
| `togglePlay`, `next`, `previous`, `seek`, `askState` | `play`/`pause`, `skip_next`, `skip_prev`, `seek`, `get_state` |
| `fade`, `restoreVolume`, `switchTrack`, `setLevel` | Windows의 프로그램별 음량(§6.3) |
| `wake`, `restart`, `failed`, `lastError` | 프로세스를 다시 띄움, 종료 코드와 `error` 이벤트 |
| `Listener.onState(SdkState)` | `playback_state`·`track_changed`·`position_sync`를 `SdkState`로 |

### 6.2 프로세스

`desktop/native`(Rust)가 Job Object 안에서 창 없이 띄움(Siren이 어떻게 끝나든 같이 끝남). 인자: `-n "Siren PC" --ws 127.0.0.1:0 --data-dir <앱 폴더>/soloist/data --cache-dir … --cache-size … --verbose`. 출력은 Rust가 줄 단위로 읽어 포트, 로그인, 음질 줄만 골라 넘기고 나머지는 버림.
소켓은 Kotlin에서 JDK의 `java.net.http.WebSocket`으로(새 라이브러리 없음). 상태 변환, 음질 줄 읽기, 만료 계산은 순수 함수로 두고 테스트.

### 6.3 페이드

Soloist의 `set_volume`은 16단계이고 다른 Spotify 앱에도 보이는 Connect 음량이라 쓰지 않음. 대신 Windows 음량 믹서의 프로그램별 음량(오디오 세션의 `ISimpleAudioVolume`)을 `soloist.exe`에 대해 움직임: 소리를 읽는 것이 아니라 음량만. 매끈한지는 S0에서 봄. 안 되면 Soloist 재생에서는 페이드 없이 바로 넘김(설정에 그렇게 적음).

### 6.4 음질 줄

출력의 `codec` / `bitrate` / `sample rate` 줄로 `Quality(codec, kbps, bits, khz)`를 만들어 음질 줄과 링크의 `q`에 씀("FLAC 24bit/44.1kHz"). 비트 수는 Spotifast처럼 평균 비트레이트로 판단(16비트 44.1kHz 무압축 1,411kbps를 넘으면 24). Soloist가 말하지 않은 것은 표시하지 않음. 재생 중인 곡의 것만.

### 6.5 사용자가 한 번 하는 일

설정 > 소리 > "Spotify 무손실 재생" (PC만, 기본 꺼짐)

1. Spotify 개발자 사이트의 Soloist 쪽에서 키를 만들어 복사(Premium 계정). Siren이 그 쪽을 열어 줌.
2. 키를 붙여 넣음.
3. Soloist 파일: Siren이 Spotify 서버에서 받거나(§2.3의 회색), 사용자가 받은 zip을 고름. S0는 뒤의 방식으로.
4. Spotify 앱에서 기기 목록의 `Siren PC`를 한 번 고르고, 그 기기의 음질을 Lossless로.

그 뒤로는 Siren을 켜면 같이 켜짐. 화면에는 상태, 버전, 남은 날, 끄기.

### 6.6 안 될 때

- 켜고 20초 안에 준비되지 않음, 세 번 다시 띄워도 죽음, 만료됐는데 새 파일이 없음, Spotify가 로그아웃시킴 → **웹 플레이어로 재생**(AAC 256). 음질 줄이 실제 형식을 보여 주고, 설정의 상태 줄이 이유와 "다시 시도"를 보여 줌. 노래가 멈추지는 않음.
- 재생 도중에 죽으면: 다시 띄우고(2·10·30초), 돌아오면 이어서. 그 사이 사용자가 곡을 고르면 웹 플레이어로.
- 만료 30일 전부터 하루 한 번 새 파일을 확인(자동 받기일 때), 쉬는 동안 바꿈. 직접 받기일 때는 14일 전부터 알림.
- 자가 진단에는 상태, Soloist 버전, 남은 날, 마지막으로 온 코덱만.

### 6.7 계획해 둔 "Spotify 앱으로 재생"(PC3b)과의 관계

S0가 통과하면 무손실의 길은 Soloist가 되고 PC3b는 만들지 않는 것을 제안. S0가 실패하면(#3, #26, #54) PC3b가 무손실의 길로 남음. S0 결과와 함께 물음.

## 7. 단계와 작업량

| 단계 | 내용 | 크기 |
|---|---|---|
| **S0 확인** | PC판 설정 > 정보에 "Soloist 확인"(확인용, 재생에는 안 씀). 사용자가 로갈리에서 키 만들기 → zip 받기 → 고르기 → Spotify 앱에서 기기 고르기 → 한 곡. 결과를 키 없이 보고서로 | 코드 약 500줄, PC 빌드 1번, 사용자 15분 |
| **S1 재생** | `SpotifySoloist`, `PcSpotifyDevice`, 설정 화면(세 언어), 웹 플레이어로 돌아가기, 음질 줄, 페이드. 가짜 Soloist(테스트용 소켓 서버)로 `SpotifyPlayback` 테스트를 그대로 돌림 | 약 1,500~2,000줄(테스트 포함), PC 빌드 1~2번 |
| **S2 관리** | 만료와 새 파일, 자가 진단, 링크의 `q`, 이어서 재생 목록을 소켓으로 | 약 500줄, PC 빌드 1번 |

S0가 답하는 것: ① 이 Windows(Insider)에서 뜨는가 ② 서명과 Defender ③ 페어링, 방화벽 창 ④ **FLAC이 실제로 오는가**(앱에서 Lossless를 고른 것만으로) ⑤ Siren의 Client ID로 Web API 재생이 그 기기에 닿는가, 한 곡짜리가 끝에서 멈추는가 ⑥ 프로그램별 음량 페이드 ⑦ 출력 형식과 `--audio-device` ⑧ `setup-api-key`가 키를 어디에 두는가 ⑨ 잠자기와 Wi-Fi 끊김 뒤(각 2분).

라이브러리: 새로 넣는 것 없음. 이미 쓰는 `windows` 크레이트에서 기능 둘(`Win32_System_JobObjects`, `Win32_Media_Audio`)을 더 켬.

## 8. 안드로이드와 워치

- Spotify가 내놓는 것은 Linux(ARMv7, AArch64, x86_64, PipeWire나 PulseAudio 필요), Apple Silicon Mac(macOS 13+), x86_64 Windows뿐 [README]. Android, iOS, Wear OS는 없음. Android 빌드를 묻는 이슈(#20)에 Spotify의 답이 없음.
- 다른 사람들이 64비트 폰에서 돌리는 방법은 Linux용 ARM64 파일을 루트 권한의 Linux 환경 안에서 돌리는 것. 되는 것과 허락된 것은 다름: Spotify가 지원하지 않는 환경이고, 앱에 그 파일을 넣으면 재배포 금지에 걸림. **Siren 폰·워치에는 넣지 않음.**
- 폰이 얻는 것: PC의 Soloist가 Connect 목록에 `Siren PC`로 뜨므로 폰의 Siren이 지금처럼 리모컨이 되고, 링크의 `q`로 PC가 실제로 받은 음질이 폰 화면에 보임.

## 9. 질문

한 번에 하나씩.

1. **지금 묻는 것**: 로갈리 확인(S0)부터 시작할지 / 약관 원문을 먼저 읽을지 / 하지 않을지.
2. S0 뒤: Soloist 파일을 Siren이 받게 할지(편함, 약관에 적힌 것 없음), 사용자가 직접 받을지(문서 그대로, 90일마다 손이 감).
3. S0 뒤: 앱에서 Lossless를 골라도 안 올 때 `prefs`를 써 넣는 방법(문서에 없음)을 쓸지.
4. S0 뒤: PC3b를 접을지(§6.7).

## 10. 출처

- `https://github.com/spotify/soloist` (README 원문, 이슈 #3 #5 #6 #12 #20 #26 #29 #30 #31 #50 #54)
- `https://developer.spotify.com/documentation/soloist` 아래 문서들과 `…/blog/2026-12-08-updates-to-spotify-for-developers` (검색 발췌)
- `https://developer.spotify.com/terms`, `https://developer.spotify.com/policy` (**못 읽음**)
- `https://github.com/crmne/spotifast` (MIT): `docs/_reference/soloist.md`, `src/soloist/{mod,install,protocol,quality}.rs`. 방식만 참고, 코드는 가져오지 않음
- `https://github.com/stiefenm/spoton` (MIT) README, `https://github.com/Parachord/parachord/issues/1765`, `https://pypi.org/project/spotify-soloist-client/`, Music Assistant의 PR(`music-assistant/server` #5810, `music-assistant.io` #1198)
