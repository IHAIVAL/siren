# Rust 코어 · 통합 UI · PC판 계획 (RUST_PC_PLAN)

사용자 요청(12-22 08:16 KST): "플레이어 코드 RUST 교체 및 통합UI 작업 개시 PC판 준비".
계획만 있는 문서입니다. 코드는 바꾸지 않았습니다. 기준 코드는 `main` @ c5892e7(3.7.0)입니다.
라이브러리 버전은 12-22에 crates.io와 Maven Central에서 직접 확인한 값입니다.

## 0. 한 줄 요약

화면(Compose)만 Kotlin으로 남기고, 그 뒤의 전부(소리 엔진, 대기열, 소스, 가사, 동기화, Siren 링크)를 **Rust 코어 하나**로 옮깁니다.
화면은 Compose Multiplatform으로 폰·태블릿·PC가 같은 코드를 쓰고, 통합 모드(U0~U8)의 규칙은 Kotlin으로 먼저 쓰지 않고
처음부터 Rust 코어에 만듭니다. PC판은 같은 코어 + 같은 화면 코드에 Windows 껍데기를 씌운 앱입니다.
한 번에 갈아엎지 않고 묶음 단위로 옮기며(RC0~RC7), 묶음마다 테스트 빌드가 나옵니다.

## 1. 결정 (사용자 카드, 12-22)

| # | 질문 | 답 |
|---|---|---|
| 1 | "통합UI"의 뜻 | **둘 다**(08:17 KST). 통합 모드(`docs/UNIFIED_MODE_PLAN.md`, U0~U8)를 만들되, 새 화면과 규칙을 처음부터 폰·PC가 같이 쓰는 코드로. |
| 2 | Rust로 어디까지 | **화면 빼고 전부**(08:19 KST). 계획 스레드의 추천은 "소리 엔진만"이었고, 카드에 "약 3만 줄을 다시 쓰고 새 기능이 오래 멈추며 고친 버그가 되살아날 수 있다"고 적었습니다. 사용자가 전부를 골랐으므로 이 문서는 그 위험을 줄이는 방법(§5)을 중심으로 짭니다. |

같이 바뀌는 옛 메모: 12-02 "PC는 공식 Spotify 데스크톱을 고쳐 쓰는 쪽, 지금은 안 만듦"은 12-13 "PC판 나중에 만들거야"와 이번 요청으로
대체됩니다. PC판은 따로 만드는 앱입니다.

## 2. 지금 구조 (코드에서 확인한 것)

`next/src/main/kotlin` 70,594줄, 테스트 247파일 `@Test` 1,634개(그중 169파일이 Robolectric).

| 덩어리 | 크기 | 내용 |
|---|---|---|
| Compose 화면 | 88파일 24,635줄 | `ui/`(플레이어·플래토·가사·Canvas), `browse/`(홈·검색·페이지), `settings/`. 27파일은 Android import 없음, 61파일은 `android.graphics`·`Context` 등을 같이 씀 |
| 화면 계산·모양 | `layout/` 2,370줄(Android 없음), `look/` 2,164줄 | 창 크기 → 배치, 미러·유리·색 |
| 화면 아닌 로직 | 약 30,000줄 | `lyrics/` 9.4천, `spotify/` 6.1천, `ytm/` 4.3천, `art/` 3.8천, `browse/`의 모델·저장 2.6천, `link/` 2.4천, `local/` 1.9천, `playback/` 1.3천, `playlist/` 1.2천, `state/`, `scrobble/` |
| Android에 묶인 껍데기 | 약 11,000줄 | 위젯, 서비스·미디어 세션, WebView 호스트, 자가 진단 실행기, 영상 가사 OCR, 미리 만들기 작업, 출력 기기 읽기 |

소리가 나는 길은 둘입니다.

- **휴대폰 플레이어**(`local/LocalPlayback.kt` 1,049줄 + `local/LocalVoice.kt`): 곡 하나 = `Voice` 인터페이스 하나, 실제 구현은
  `android.media.MediaPlayer`. 기기 파일은 주소로, YouTube Music은 `MediaDataSource`(`ytm/YtmRange.kt`, 작은 범위로 받아 메모리에만),
  3.8.0의 네트워크 폴더도 같은 방식(`net/NetRange.kt`). 끊김 없는 연결은 `setNextMediaPlayer`, 크로스페이드는 플레이어 둘의 음량을
  메인 스레드 타이머로 교차. ReplayGain은 음량을 내리는 쪽만 됨(MediaPlayer의 1.0이 파일 원래 크기라서).
- **Spotify**(`spotify/SpotifyWebDevice.kt`, `SpotifyPlayback.kt` 1,102줄): 숨은 WebView 안의 공식 Web Playback SDK. 소리는 암호화된
  스트림을 브라우저가 풀어서 냅니다. 앱은 상태를 받고 명령만 보냅니다.

명령은 `playback/PlayRouter.kt` 한 곳으로 모이고, 화면은 `state/PlayerState.kt`의 값 하나를 그립니다(`docs/APP_REWRITE.md` §2).
이 "상태 하나, 화면은 그 함수" 구조가 그대로 Rust 코어와 화면의 경계가 됩니다.

화면 쪽 라이브러리는 전부 데스크톱(JVM) 빌드가 있습니다(Maven Central 확인): Haze 2.3.0(`haze-jvm`, `haze-blur-jvm`),
capsule 2.1.1-patch2(`capsule-jvm`), lyrics-core 0.5.1(`-jvm`), lyrics-ui(원본이 멀티플랫폼, 앱은 소스를 `vendor/`에 둠),
Ktor, ONNX Runtime. InnerTubeX도 README에 "Android, JVM, iOS"로 적혀 있습니다. Compose Multiplatform 안정판은 1.13.0이고
앱의 Jetpack Compose(BOM 2026.12.00)와 같은 1.13 줄입니다.

## 3. 목표 구조

```
core/  (Rust, cargo 워크스페이스)
  siren-audio    디코딩 · 믹서(끊김 없는 연결, 크로스페이드, ReplayGain, 페이드) · 출력
  siren-play     PlayerState, 대기열, 재생 우선순위, 폴백, Spotify 제어, 수면 타이머
  siren-sources  Spotify · YouTube Music · 내 기기 · 네트워크 폴더의 목록과 검색
  siren-lyrics   가사 찾기 · 파싱 · 맞추기 · 번역
  siren-match    같은 곡 묶기(SongMatch, SongLinks)
  siren-sync     좋아요 · 플레이리스트 동기화, 통계
  siren-link     Siren 링크(내 기기끼리 넘기기 · 맞추기)
  siren-ffi      Kotlin 바인딩(UniFFI): Android와 PC가 같은 바인딩을 씀

ui/    (Kotlin, Compose Multiplatform: Android + 데스크톱)
  layout/ look/ player/ browse/ settings/   지금 화면 코드 그대로, android.* 의존만 걷어냄

next/     Android 껍데기: 액티비티, 서비스 · 미디어 세션 · 알림, 위젯, WebView 호스트, 권한, 업데이트 설치
desktop/  PC 껍데기: 창, 트레이, 미디어 키, WebView2 호스트, 설치 파일
```

경계의 규칙:

- 코어가 상태를 갖고, 화면은 바뀐 값을 받아 그립니다. 화면이 코어에 보내는 것은 명령뿐입니다(재생, 다음, 검색 등).
- 화면 전환의 진행값(`Progress`: open, expand, lyrics, sheet …)은 화면 것이라 Kotlin에 남습니다. `PlayerState`에서 이 부분만 떼어 냅니다.
- 재생 위치는 지금처럼 화면이 매 프레임 계산합니다(마지막 보고 + 흐른 시간). 코어를 매 프레임 부르지 않습니다.
- 플랫폼만 할 수 있는 일은 코어가 **인터페이스로 요청**하고 껍데기가 구현합니다: 비밀값 저장(`SecureVault`), 설정 저장, 시계,
  웹 플레이어 호스트, 봇 확인 토큰, 미디어 세션, 기기 음악 목록(MediaStore).

## 4. 옮기는 것과 남는 것

### 4.1 Rust로 가는 것 (약 30,000줄 + 그 테스트)

| 묶음 | 지금 파일 | 비고 |
|---|---|---|
| 소리 엔진 | `LocalVoice`(MediaPlayer), `LocalPlayback`의 페이드·크로스페이드, `LocalSound`, `ReplayGain`, `LocalQuality` | 새로 만드는 부분. MediaPlayer를 대체 |
| 재생 두뇌 | `PlayRouter`, `LocalPlayback`(대기열·셔플·반복·이어가기), `MixedQueue`, `ListFallback`, `YtmFallback`, `SpotifyPlayback`(상태 합치기·명령), `UpNext`, `SleepTimer`, `state/` | 통합 모드의 `PlayResolver`와 앱 대기열(U2, U3)을 여기서 바로 만듦 |
| 같은 곡 | `UnifiedPlaylists.match`, `YtmMatch`, `YtmFallback.pick`, `SirenApp.ytmSpotifyId`, `KanaReading` | 네 벌을 한 벌로(U0) |
| 소스 | `SpotifyApi`·`Browse`·`Open`·`OpenMap`·`Mapping`·`Auth`, `YtmCatalog`·`Feed`·`Library`·`Radio`·`Likes`·`Stream`·`Range`, `LocalLibrary`의 정리 부분, `net/`(3.8.0) | 주소 허용 목록과 쿠키 규칙을 같이 옮김(§5.5) |
| 가사 | `lyrics/` 중 OCR을 뺀 전부(찾기, TTML·LRC 파싱, 줄 맞추기, 번역, 저장) | 테스트 234개 |
| 그림·부가 | `art/`의 받기·저장(Canvas, 움직이는 커버, Apple 카탈로그), `TrackBpm`, 스크로블, Recap 집계 | 화면에 그리는 쪽은 Kotlin |
| 동기화·링크 | `SpotifySync`, `LikedList`, `LikeQueue`, `playlist/`, `link/` 전부 | |

### 4.2 Kotlin에 남는 것

- **화면**: Compose 88파일, `layout/`, `look/`, 가사 뷰(`vendor/lyrics-ui`), 아이콘, 문자열(en/ko/ja).
- **Rust로 만들 수 없거나 만들면 손해인 것**(코어가 인터페이스로 부름):

| 무엇 | 왜 남는가 |
|---|---|
| Spotify 웹 플레이어 호스트(`SpotifyWebDevice`) | 소리가 브라우저의 DRM 안에서 풀립니다. WebView가 있어야 합니다. 제어 로직(`SpotifyPlayback`)은 Rust로 갑니다 |
| 봇 확인 토큰(`YtmBotGuard`), 로그인 화면 | 실제 브라우저 엔진이 필요합니다 |
| YouTube Music 스트림 주소 받기(InnerTubeX) | Kotlin 라이브러리(GPL-3.0)가 클라이언트 목록과 플레이어 암호 풀이를 맡습니다. PC(JVM)에서도 그대로 돕니다. Rust 쪽 대안 `rustypipe`는 마지막 갱신이 2025-04라 지금은 맡기기 어렵습니다. RC5에서 다시 봅니다 |
| 영상 가사 OCR(`VideoOcr`) | 영상 디코딩이 Android MediaCodec입니다. 나중에 따로 |
| Android 시스템 연결 | 미디어 세션·알림·잠금 화면, 위젯, MediaStore, 오디오 포커스, 블루투스 코덱 읽기, 시스템 이퀄라이저, Keystore, 업데이트 설치 |
| SMB(smbj) | 12-21에 승인받아 3.8.0에 막 들어간 Java 라이브러리. RC6에서 Rust `smb`(0.13.0, MIT)로 바꿀지 판단 |

## 5. 원칙 (되살아나는 버그를 막는 방법)

12-05 Siren Next 첫 빌드(b19~b30)는 설명서만 보고 다시 써서 실패했습니다. 같은 일을 막는 규칙입니다.

1. **코드에서 옮긴다.** 설명이 아니라 지금 Kotlin 파일을 한 줄씩 옮깁니다. 값·순서·예외 처리를 그대로.
2. **테스트는 기대값 그대로.** 로직을 검사하는 Kotlin 테스트는 지우지 않고, 검사 대상만 Rust 바인딩으로 바꿉니다. 내부를 직접 건드려
   옮길 수 없는 테스트는 같은 기대값으로 Rust 테스트를 쓰고 목록을 보고합니다(CLAUDE.md의 테스트 규칙).
3. **쌍둥이 검사.** 옮긴 묶음은 지우기 전에 옛 Kotlin과 새 Rust에 같은 입력을 넣어 결과가 같은지 CI에서 비교합니다. 같아야 옛 것을
   지웁니다. 입력과 기대 결과는 저장소 루트의 `golden/<영역>/<주제>.json`에 둡니다(오늘의 Kotlin 동작을 받아 적은 것. 따로 도는
   스레드가 `claude/project-thread-fjb2do`에 만들었고(§5.1), 영역 이름은 §3의 크레이트 이름에서 `siren-`을 뗀 것: `play`, `match`,
   `lyrics`, `link`, `sources`, `sync`, `audio`). 상태가 있는 것(대기열, 폴백, 넘기기)은 단계 목록으로 적고, 시계와 난수는 값으로 넣습니다
   (Kotlin의 `Random` 씨앗은 Rust에서 같은 수열이 나오지 않으므로).
4. **구현 하나.** 바꾼 묶음의 Kotlin 원본은 그 빌드에서 지웁니다. 설정 스위치 뒤에 옛 길을 남기지 않습니다(12-03 회귀 규칙).
   되돌릴 길은 이전 릴리스 APK입니다.
5. **보안 규칙은 Rust에도 같은 수준.** Android의 `network_security_config`(평문 금지)는 Rust 소켓에 적용되지 않습니다. 코어의 HTTP는
   https만 허용하게 만들고, `SpotifyApi.isAllowedApiUrl`·미디어 주소 허용 목록·"쿠키는 미디어 요청·로그·리포트에 넣지 않는다"를
   테스트와 함께 옮깁니다. 토큰과 쿠키는 코어가 파일에 쓰지 않고 껍데기의 `SecureVault`(PC는 Windows 자격 증명 저장소)에 맡깁니다.
6. **저장 형식 유지.** 설치된 앱의 설정 키, 공용 플레이리스트, 가사 저장, 좋아요 대기열, 이어가기 파일을 코어가 그대로 읽습니다.
   실제 설치본에서 뽑은 파일로 읽기 테스트를 둡니다. 설정은 Android에서는 계속 SharedPreferences에 둡니다(코어는 인터페이스로 읽음).
7. **옮기는 중인 묶음은 기능 동결.** 옮기기 시작해서 바꿔 끼울 때까지 그 묶음에는 새 기능을 넣지 않습니다. 버그 수정은 옮기는
   스레드가 받아 같이 반영합니다. 화면 피드백 라운드는 계속합니다.
8. **묶음마다 테스트 빌드 + [실기기] 목록.** 사용자가 확인하기 전에는 릴리스하지 않습니다.

### 5.1 golden 기록에서 나온 규칙 (12-22, `claude/project-thread-fjb2do` @ f3eeccc)

오늘의 Kotlin 동작이 `golden/` 108개 파일, 4,268가지로 적혔습니다(3.7.2 기준, `golden/README.md`). 그 기록이 Rust 쪽에 요구하는 것입니다.

- **지금의 답을 그대로 낸다.** 기록은 "옳은 답"이 아니라 "지금의 답"입니다. 이상한 답 여섯 가지(그 브랜치의 `docs/PROGRESS.md`:
  "Single Version"을 다른 버전으로 봄, 기호뿐인 제목이 빈 글자가 됨, LRC 한 줄 가운데 시각, 단어별 LRC의 첫 글자, `spotify:null` 곡,
  붙여 쓴 "노래cover")도 옮길 때는 그대로 옮기고, 고치는 것은 바꿔 끼운 뒤 따로 합니다(커밋 하나에 변경 하나).
- **`onPhone`이 있으면 그 답.** 휴대폰의 정규식은 한글·가나를 글자로 보고 PC의 자바는 ASCII만 봅니다. Rust `regex`의 기본값이 휴대폰
  쪽이므로, 코어는 휴대폰과 같은 답을 내고 PC판도 그 답을 따릅니다. 지금 PC 테스트와 휴대폰이 다른 곳은 이 기록의 `onPhone`뿐입니다.
- **글자는 UTF-16 규칙.** 길이 제한, 글자 거르기, 글자열 크기 비교가 UTF-16 단위입니다. Rust의 `str`은 다르게 세므로 이 세 가지는
  전용 함수로만 합니다(`siren-ffi`가 아니라 공용 유틸 크레이트에 한 벌).
- **`org.json`의 너그러움.** 숫자를 글자로 적어도 읽고 JSON의 `null`을 글자로 읽으면 `"null"`입니다. `serde_json`은 엄격하므로
  응답·저장 파일을 읽는 곳은 같은 너그러움을 갖는 읽기 함수를 거칩니다.
- **기록에 없는 것은 옮기기 전에 먼저 적는다.** `SpotifyPlayback`의 명령 순서와 다시 시도, 폴백 모드를 앱에 잇는 `SirenApp`의 코드,
  링크의 소켓·짝 맺기, 가사 웹페이지 본문 뽑기는 기록이 없습니다. RC4(b), RC5, RC6는 그 부분의 기록(또는 바인딩을 부르게 바꾼 기존
  테스트)을 먼저 만든 다음 옮깁니다.

## 6. 기술 선택

| 영역 | 선택 | 버전(12-22) · 라이선스 | 이유 |
|---|---|---|---|
| Kotlin 바인딩 | UniFFI + JNA | uniffi 0.33.0 MPL-2.0, JNA 5.19.1 Apache-2.0/LGPL | 타입·콜백·비동기를 자동 생성. Android와 PC(JVM)가 같은 바인딩을 씀. 경계가 넓어서 JNI를 손으로 쓰면 관리가 안 됨 |
| Android 빌드 | cargo-ndk | 4.1.2 | Gradle이 arm64(테스트 빌드는 x86_64도) `.so`를 만들어 APK에 넣음 |
| 비동기 | tokio | 1.55.0 MIT | |
| HTTP | reqwest + rustls | reqwest 0.13.5 | https 전용, 리디렉션 끔(지금 `UrlHttp`와 같게), 시스템 인증서 사용 |
| JSON·XML | serde_json, quick-xml | 1.0.157, 0.43.0 | 지금의 `org.json` 파싱과 TTML |
| 디코딩 | Symphonia + libopus | symphonia 0.6.1 MPL-2.0, 어댑터 0.3.0 | FLAC·MP3·AAC-LC·ALAC·Vorbis·WAV는 순수 Rust, Opus는 libopus(BSD). YouTube Music의 AAC(itag 140/141)와 Opus(251/774) 모두 됨 |
| 리샘플 | rubato | 5.1.1 MIT | 크로스페이드에서 두 곡의 샘플레이트가 다를 때 |
| PC 출력 | cpal(WASAPI) | 0.18.2 Apache-2.0 | |
| Android 출력 | AudioTrack(Kotlin)이 코어의 PCM을 받아 씀 | Android API | 12-22 결정(§11 질문 6). 버린 안: Rust가 AAudio를 직접 엶(출력 전환 때 스트림을 새로 열어야 함) |
| 태그 | lofty | 0.26.0 MIT/Apache | PC의 폴더 스캔, ReplayGain·BPM 태그 |
| PC 미디어 키 | souvlaki | 0.9.3 MIT | Windows 미디어 컨트롤(SMTC) |
| 화면 | Compose Multiplatform | 1.13.0 Apache-2.0 | 지금 Compose 코드 24,635줄을 그대로 PC에서 씀. Material 없음 규칙 그대로 |

쓰지 않는 것: FDK AAC(GPL과 맞지 않는 라이선스. HE-AAC는 YouTube Music에서 맨 뒤 선택지라 스트림 고르기에서 뺌), Slint·Tauri(화면을
전부 다시 써야 함).

Symphonia가 못 읽는 형식(APE, WMA, DSD, AC-3)은 Android에서만 지금의 MediaPlayer가 `Voice` 하나로 남아 대신 틉니다. 이 한 곳이
"구현 하나" 규칙의 예외이고, PC에서는 "지원하지 않는 형식"으로 표시합니다.

이 APK는 InnerTubeX 때문에 이미 GPL-3.0 저작물이고, 위 라이선스(MPL-2.0, MIT, Apache-2.0, BSD)는 모두 함께 쓸 수 있습니다.

## 7. 소리 엔진이 바꾸는 것 (사용자가 느끼는 차이)

- 끊김 없는 연결이 형식·기기와 상관없이 샘플 단위로 됩니다(지금은 기기의 MediaPlayer가 받아 줄 때만).
- 크로스페이드가 믹서 안에서 한 스레드로 됩니다(지금은 플레이어 둘 + 메인 스레드 타이머라 화면이 바쁠 때 흔들림).
- ReplayGain이 올리는 쪽도 됩니다(리미터와 함께).
- 곡을 넘길 때의 "튓" 소리를 믹서의 램프로 없앱니다(휴대폰 플레이어 곡).
- PC와 폰이 같은 소리 처리를 씁니다.
- **바뀌지 않는 것**: Spotify 곡의 소리. 웹 플레이어가 내므로 엔진을 지나지 않습니다. Spotify 곡과 다른 소스 곡 사이의 크로스페이드는
  지금처럼 안 됩니다(§11 질문 5).
- **재 봐야 하는 것**: 배터리(MediaPlayer는 화면이 꺼지면 하드웨어 디코딩을 쓸 수 있고, 엔진은 CPU로 풉니다), 화면 꺼짐 상태의 긴 재생,
  YouTube Music 곡 시작 시간(자가 진단의 시작 시간 줄로 전후 비교).
- Rust로 옮겨도 화면의 끊김(프레임)은 나아지지 않습니다. 그건 Compose 그리기 쪽 일입니다.

## 8. 통합 UI

통합 모드의 설계와 결정(질문 1~8)은 `docs/UNIFIED_MODE_PLAN.md` 그대로입니다. 바뀌는 것은 **어디에 쓰느냐**입니다.

| 통합 모드 단계 | 규칙이 가는 곳 | 화면이 가는 곳 |
|---|---|---|
| U0 같은 곡 한 벌(`SongMatch`, `SongLinks`, `Sources`) | RC1(규칙) + RC2(저장) | 없음 |
| U1 통합 검색(`SearchMerge`) | 코어 | `ui/`의 검색 화면 |
| U2 재생 우선순위(`PlayResolver`) | RC4 | 설정 줄, 곡 메뉴 |
| U3 통합 대기열(앱 대기열, 묶어 넘기기, 편집) | RC4 | 대기열 화면 |
| U4 모드 스위치 + 통합 보관함(`LibraryMerge`) | 코어 | 계정 팝업, 보관함 |
| U5 홈·탐색, U6 아티스트·앨범, U7 동기화, U8 마무리 | 코어 | `ui/` |

- 통합 모드의 새 화면은 `android.*`를 import하지 않는 Compose 파일로만 씁니다(공용 모듈로 바로 옮길 수 있게).
- U0는 Rust 코어의 첫 실제 내용물입니다. 지금 네 벌인 같은 곡 찾기가 Rust 한 벌로 바뀌고, 기존 매칭 테스트 4종
  (`UnifiedMatchTest`, `YtmMatchTest`, `YtmHandoffTest`, `YtmFallbackTest`)이 기대값 그대로 통과해야 합니다.
- U2, U3는 Kotlin `MixedQueue`를 넓히는 대신 RC4에서 Rust로 옮기면서 같이 만듭니다(같은 코드를 두 번 쓰지 않음).

공용 화면 모듈(SU 단계)은 §9에 있습니다.

## 9. 단계

크기: S(다른 단계에 얹음), M(코드 스레드 하나), L(스레드 둘 이상으로 쪼갬). 모든 단계는 단위 테스트 + 쌍둥이 검사 + [실기기] 목록으로 끝납니다.

### Rust 코어 (RC)

- **RC0 뼈대 (M, 동작 변화 없음)**: `core/` 워크스페이스, UniFFI 바인딩, Gradle이 `.so`를 만들어 넣는 길, CI(`next.yml`에 Rust 설치·캐시,
  테스트용 호스트 빌드), 설정 > 정보와 자가 진단에 코어 버전 한 줄. Android 출력 방식 (가)/(나) 실기기 비교용 시험 화면(디버그 설정).
  CLAUDE.md에 Rust 규칙·명령 추가. 재는 것: APK 크기, 앱 시작 시간, CI 시간.
  [실기기] 앱이 전과 같이 뜨는지, 시험 화면에서 파일 하나가 두 방식으로 소리 나는지, 이퀄라이저·블루투스 전환.
  끝난 것으로 치는 조건: ① `./gradlew :next:assembleDebug` 한 번으로 Rust까지 빌드됨(Windows PC와 클라우드 둘 다) ② 기존 테스트
  전부 통과 + 바인딩을 부르는 JVM 테스트 하나(호스트용 라이브러리로) ③ 릴리스 APK는 arm64만, 테스트 빌드는 x86_64 포함(지금
  `abiFilters`와 같게) ④ R8 릴리스 빌드에서 바인딩이 지워지지 않음 ⑤ 크기·시작 시간·CI 시간의 전후 숫자를 `docs/PROGRESS.md`에 적음.
  출력 시험 화면에 쓰는 디코딩·출력 크레이트는 RC3에서 승인받을 것들이라, RC0의 시험 화면은 WAV 한 가지만 직접 읽어 소리 냅니다.
- **RC1 순수 규칙 (L)**: 입력 → 출력만 있는 것부터. 같은 곡 찾기 한 벌(U0 앞 절반), `KanaReading`, 가사 파싱·맞추기(`Ttml`, `Pairs`, `Fill`,
  `LyricsText` …), JSON 매핑(`SpotifyMapping`, `SpotifyOpenMap`, `YtmCatalog`의 파싱), 링크 전문(`LinkWire`, `LinkCrypto`, `LinkCode`).
  화면에 보이는 변화가 없어야 정상입니다.
  [실기기] 가사가 전과 같은 줄·같은 시각으로 나오는지(확인 곡 목록을 빌드와 함께 드림), 폴백 곡이 전과 같은 곡으로 잡히는지.
- **RC2 저장과 설정 (M)**: 플랫폼 인터페이스(설정, 비밀값, 파일, 시계, HTTP), `SongLinks`(U0 뒤 절반), 공용 플레이리스트·좋아요 저장,
  가사 저장, 통계 기록. 옛 파일을 그대로 읽는지가 통과 조건.
  [실기기] 업데이트 뒤 플레이리스트·좋아요·가사 연결·설정이 그대로인지.
- **RC3 소리 엔진 (L)**: `siren-audio`가 `Voice`를 대신함. 파일, YouTube Music 스트림, 네트워크 폴더. 끊김 없는 연결·크로스페이드·
  ReplayGain·페이드가 믹서로. MediaPlayer는 못 읽는 형식용으로만 남음.
  [실기기] 형식별 파일(FLAC 24bit, MP3, M4A, Opus), 라이브 앨범의 끊김 없는 연결, 크로스페이드, 화면 끄고 1시간, 통화 뒤 복귀,
  블루투스 전환, 이퀄라이저, 배터리.
- **RC4 재생 두뇌 (L, 가장 위험)**: `PlayerState`와 대기열이 코어로. `PlayRouter`, `LocalPlayback`, `MixedQueue`, `ListFallback`,
  `SpotifyPlayback`, 수면 타이머. U2(`PlayResolver`)와 U3(앱 대기열)를 같이 만듦. 미디어 세션·위젯·알림은 코어의 상태를 받아 그림.
  셋으로 쪼갬: (a) 상태와 휴대폰 플레이어 대기열 (b) Spotify 제어와 폴백 (c) 통합 대기열.
  [실기기] `UNIFIED_MODE_PLAN` U3의 목록 전부 + Connect 기기, Siren 링크 넘기기, 재시작 뒤 이어가기.
- **RC5 소스와 가사 찾기 (L)**: Spotify·YouTube Music 목록과 검색, 가사 찾기(나무위키, YouTube 자막, 웹 검색, Apple TTML, 번역),
  그림(Canvas, 움직이는 커버), BPM, 스크로블. 코어의 HTTP가 여기서 본격적으로 쓰임. 소스별로 스레드를 나눔.
  [실기기] 홈·검색·페이지가 전과 같은지, Spotify 요청 수가 늘지 않았는지(자가 진단의 요청 수 줄).
  코드 끝남(2026-12-23, `7frekz`), 휴대폰 확인 대기. 옮긴 것과 남긴 것은 `PROGRESS.md`의 "Rust 코어 RC5".
- **RC6 동기화 · 링크 · 네트워크 폴더 (L)**: `SpotifySync`, 좋아요 따라잡기, Siren 링크 전부, 네트워크 폴더(SMB는 Rust로 바꿀지 여기서 판단).
- **RC7 마무리 (M)**: 남은 Kotlin 로직 정리, 자가 진단 줄을 코어에서, 문서. 지운 파일과 옮긴 테스트의 목록 보고.
  RC2~RC7 코드 끝남(2026-12-23, `yn0kpx` 한 줄로 합침), 휴대폰 확인 대기. 목록과 크기는 `PROGRESS.md`의 "Rust 코어 RC7".

### 공용 화면 (SU)

- **SU0 (S)**: `ui/` 모듈(Compose Multiplatform, Android + 데스크톱 대상) 만들기, 빈 창이 PC에서 뜨는지.
- **SU1 (M)**: Android import가 없는 화면 27파일과 `layout/`을 옮김. Android 앱은 전과 같아야 함(behaviour 테스트 그대로 통과).
- **SU2 (L)**: 나머지 61파일에서 Android 의존을 걷어냄(`android.graphics.Bitmap` → Compose 그림, `RuntimeShader` → 양쪽에서 도는 셰이더,
  `Context`·`Toast`·클립보드 → 작은 인터페이스). 화면별로 나눠서, 플레이어 화면이 마지막.
- **SU3 (M → L)**: PC 창에 맞춘 입력(마우스 올림, 우클릭 메뉴, 스크롤 막대, 단축키)과 창 배치 세 가지. 만드는 순서:
  1. 배치 1: 지금의 태블릿 가로 규칙을 창 크기에 그대로 적용(새 코드 없음). PC1 첫 빌드는 이것으로 나온다.
  2. 배치 2(기본값): 위쪽 줄과 왼쪽 보관함 칸. 들어가면 처음 값이 2가 된다. 설정의 "창 배치"도 여기서.
  3. 배치 3: 한 줄 플라토와 오른쪽 판(가사·대기열·곡 정보). 미니 창의 한 줄도 같이.

### PC판 (PC)

- **PC0 확인 (S, 사용자 PC에서)**: ① 코어가 Windows에서 빌드되고 소리가 나는지 ② Compose 창이 뜨는지 ③ 숨은 WebView2에서 Spotify 웹
  플레이어가 소리를 내는지(DRM, 자동 재생 정책). ③의 결과가 질문 5를 정합니다.
  **결과(12-23 00:40 KST, 사용자 PC에서 한 번, 셋 다 통과. 코드 `desktop/`, 브랜치 `claude/project-thread-h2ucww`)**:
  ① 코어 0.3.0이 Windows용으로 빌드되고 PCM이 cpal/WASAPI로 나감: 첫 소리 64ms, 끊김 없음, 44.1kHz → 48kHz 믹스. 재생 중 출력 전환은 안 해 봄.
  ② Compose Multiplatform 1.13.0 창: Direct3D, 80fps.
  ③ 숨은 WebView2(159)의 공식 Web Playback SDK: Widevine 3초 뒤 준비, 요청 265ms 뒤 곡 시작, 페이지를 누를 필요 없음, 숨은 페이지가 느려지지 않음(가장 긴 멈춤 251ms).
- **PC1 첫 빌드 (L)**: 폴더의 음악 + 플레이어 화면 + 가사. RC3, RC4(a), SU2가 먼저 있어야 함.
- **PC2**: YouTube Music(로그인 창, 봇 확인 토큰용 WebView2, InnerTubeX의 JVM 빌드).
- **PC3**: Spotify. (a) 숨은 WebView2의 공식 웹 플레이어(기본값, PC0 ③에서 확인). (b) "Spotify 앱으로 재생" 옵션(§11 질문 5): 출력 시트의 줄,
  기본 꺼짐, 공식 데스크톱 앱이 소리를 내고 Siren은 리모컨. (a)가 실기기에서 확인된 뒤에 만든다. PC1보다 먼저 만들지 않는다.
- **PC4**: Siren 링크(폰 ↔ PC 넘기기), 미디어 키, 트레이, 설치 파일, 업데이트 확인.
- **PC5**: Canvas·움직이는 커버(PC용 영상 재생이 따로 필요), 그 밖.

## 10. 순서

```
RC0 ── RC1 ── RC2 ──┬─ RC3 ──┐
                    │         ├─ RC4 a·b·c ── RC5 ── RC6 ── RC7
SU0 ── SU1 ─────────┴─ SU2 ───┘      │
PC0                                   └─ PC1 ── PC2 ── PC3 ── PC4 ── PC5
U0 = RC1+RC2,  U2·U3 = RC4,  U1·U4·U5·U6·U7 = 각 코어 부분 뒤에 화면
```

- 동시에 두 스레드까지(사용량 규칙). 예: (RC0 ∥ PC0) → (RC1 ∥ SU0·SU1) → (RC2 ∥ RC3) → (RC4 ∥ SU2) → (RC5 ∥ PC1) → …
- 진행 중인 3.7.2(Canvas 라운드)와 3.8.0(네트워크 폴더)은 그대로 끝냅니다. RC0·RC1은 그 파일들을 건드리지 않습니다. 네트워크 폴더는
  Kotlin으로 완성된 뒤 RC6에서 옮깁니다.
- 처음으로 사용자가 차이를 느끼는 빌드는 RC3(소리)이고, 통합 모드가 눈에 보이는 첫 빌드는 U1(검색)입니다.
- 클라우드 세션에 Rust 1.97이 깔려 있어 코어의 빌드와 테스트는 클라우드에서 됩니다(12-22 확인). Windows 빌드는 GitHub Actions의
  Windows 러너에서 합니다.

## 11. 질문과 답

한 번에 하나씩 묻습니다.

1. ~~"통합UI"의 뜻~~ **둘 다**(§1).
2. ~~Rust 범위~~ **화면 빼고 전부**(§1).
3. ~~RC0 시작과 라이브러리 승인~~ **시작, 승인**(사용자 카드 12-22 08:27 KST): UniFFI, JNA, tokio, serde, serde_json을 넣고 RC0를 시작한다.
   뒤 단계의 라이브러리(§12의 RC1 줄부터)는 그 단계에서 다시 묻는다.
4. PC판의 대상: **Windows 10/11 64비트로 진행**(추천안. 사용자 12-22 22:19 KST "러스트 그냥 묻지말고 전부 쭉 해"에 따라 묻지 않고 추천안으로 감.
   사용자가 다르게 말하면 고침). PC0는 Windows 11(10.0.26320) x64, 150% 배율의 사용자 PC(ROG Ally)에서 통과. Windows 10은 아직 돌려 보지 않음.
   macOS·Linux는 계획에 없음.
5. Spotify 소리를 어떻게 낼지: **(가) 공식 웹 플레이어로 진행**(PC0 ③ 통과, 추천안. 사용자가 말로 고른 것은 아니고 위와 같은 지시에 따름).
   (나) librespot는 사용자가 직접 예외를 정할 때만.
   **더하는 것: "Spotify 앱으로 재생" 옵션(PC3b).** 사용자 12-22 19:52 KST의 물음(PC판을 Spotify 앱 위에 얹어 무손실로)에서 나온 안.
   휴대폰의 Siren으로 PC(ROG Ally)의 Spotify 앱에 곡을 틀었을 때 그 앱의 "무손실" 표시가 유지되는지 물었고, 사용자 12-23 00:49 KST "오 된다"
   (한 번 해 본 것, 곡은 말하지 않음. "된다"를 유지된다는 뜻으로 읽음). 그래서 계획에 넣는다:
   - PC의 출력 시트에 줄 하나, 기본 꺼짐. 켜면 PC의 Spotify 데스크톱 앱이 소리를 내고 Siren은 리모컨(Connect 대상이 그 앱).
     기본값은 그대로 공식 웹 플레이어.
   - Siren은 그 앱의 실제 음질을 읽을 수 없으므로 음질 줄에는 "Spotify 앱 설정에 따름"까지만 적는다(실제 값만 보여 주는 12-01 규칙).
     무손실·전용 모드는 Spotify 앱의 설정이 정한다.
   - Spotify 곡만 해당. YouTube Music·내 기기 곡은 Siren의 엔진이 낸다. 이 줄이 켜진 동안 다른 소스 곡으로 넘어가면 지금의 Connect 규칙
     (`UNIFIED_MODE_PLAN` §4.3: Siren이 아닌 Connect 기기에서는 Spotify 곡만)과 같게 다룬다.
   - 공식 앱이 꺼져 있으면 줄이 흐려지고 이유를 적는다(앱을 대신 켜지 않음). 새 라이브러리 없음.
   - (가) 지금처럼 공식 웹 플레이어(폰은 WebView, PC는 WebView2). 추천. 규칙 안, AAC 256kbps.
   - (나) librespot(0.8.0, MIT): Rust로 Spotify를 직접 재생. 엔진을 지나므로 크로스페이드·끊김 없는 연결이 Spotify 곡에도 되고
     Vorbis 320kbps. 하지만 비공식 프로토콜이라 Spotify가 막으면 멈추고, 계정 제재 위험이 있으며, CLAUDE.md의 "DRM 우회 금지"에
     사용자의 예외 결정이 따로 필요합니다.
   - (다) PC는 리모컨만(공식 Spotify 앱이 소리를 내고 Siren은 조종).
6. ~~Android 출력 방식~~ **결정(계획 스레드, 12-22 16:46 KST): (나) Kotlin의 AudioTrack이 코어에서 PCM을 받아 쓴다.**
   - 실기기 숫자(사용자 12-22 16:45 KST, 3.8.1 b170, 한 번씩): AAudio 시작 30ms / AudioTrack 시작 61ms, 지연 427 / 425ms, 둘 다 끊김·언더런 없음,
     44.1kHz, 같은 세션 id. 숫자로는 비김(에뮬레이터에서는 시작 시간이 반대였음: AAudio 145~161ms, AudioTrack 30~38ms).
   - 고른 이유: 재생 중 출력 기기를 바꿀 때 AudioTrack은 돌고 있는 트랙에 `setPreferredDevice`만 하면 되고, AAudio는 스트림을 새로 열어야
     함(에뮬레이터에서 약 130ms 무음). 세션 id(시스템 이퀄라이저), 오디오 속성, 경로 변경을 지금처럼 Android API가 맡음. 코어의 unsafe 코드가 적음.
   - 값: PCM이 Rust → Kotlin으로 넘어감(이번 측정에서 언더런 없음). 시작이 31ms 늦었던 것은 한 번 잰 값이라 RC3에서 다시 잼.
   - **RC3 전에 실기기로 확인할 것(하나라도 실패하면 이 결정을 다시 엶)**: 재생 중 블루투스 ↔ 휴대폰 스피커 전환, 시스템 이퀄라이저가 걸리는지,
     화면 끄고 켜기, 탭 S10+. 이번 숫자는 출력 전환 없이 잰 것(AAudio `reopened 0`)이라 전환은 아직 기기에서 재지 않았음.
   - 따라오는 설계: 코어의 믹서는 "PCM을 채워 주는 쪽"이고 출력은 껍데기가 엶(Android = AudioTrack, PC = cpal). 재생 위치는 넘긴 프레임 수에서
     출력 지연(`AudioTrack.getTimestamp`)을 뺀 값. 블루투스에서 지연이 약 0.4초라 가사 시각이 이 값에 달려 있음.
   - RC0(`claude/project-thread-ubu643`)는 tokio·serde·serde_json을 아직 넣지 않았고(쓰는 곳이 없어서) Rust를 1.100.1로 고정함.
7. 버전: 코어가 재생을 맡는 RC4 빌드를 4.0.0으로 할지, PC판의 버전을 폰과 같은 줄로 갈지. RC4 때.
8. ~~PC 창의 배치~~ **세 배치를 모두 넣고 설정에서 고른다**(사용자 12-22 23:37 KST "선택가능", 무엇이냐는 물음에 "PC"). 처음 값은 2
   (사용자가 처음 값을 따로 고르지는 않았고, 코디네이터가 2로 알림). 시안은 `/mnt/project-files/pc-design/`, 그리는 틀은 브랜치
   `claude/project-thread-8urjyg`(main에 합치지 않음).
   - 1 태블릿 배치(화면 2/3 + 아래 탭 줄 | 플레이어 1/3. 지금 규칙 그대로) / 2 왼쪽 보관함 + 화면(위쪽 줄) + 오른쪽 플레이어 / 3 왼쪽 보관함 + 화면(위쪽 줄) + 아래 재생 줄.
   - **2와 3의 메뉴(사용자 12-23 01:18 KST "스포티파이 Pc판 앱을 참고한 홈 탐색 메뉴도", 카드 02:16 KST "고친 안으로 바꾸기")**: 화면 칸 위에 뜬 유리 줄에
     뒤로·앞으로, 홈, 탐색, 넓은 검색 칸(Ctrl+K), 계정(설정은 그 안). 왼쪽 칸은 보관함(종류 칩, 좋아요 표시한 곡, 플레이리스트, 앨범). 다니는 방식만 참고하고 모양은 Siren 것.
     누르는 곳은 44dp 이상(사용자 PC는 ROG Ally, 화면 가득이 약 1280×720dp, 터치). 그림 `6_layout_2_revised.jpg`. 1에는 뒤로·앞으로(마우스 옆 단추, Alt+←/→)와 Ctrl+K만.
     새로 필요한 것: 화면 기록의 "앞으로"(`BrowseModel`에는 뒤로만), 보관함 목록을 보관함 화면 밖에서 읽기, `PageFrame`의 왼쪽·위 여백과 계정 단추 자리를 바깥에서 정하기.
   - 폭 규칙(2, 3): 1200dp 이상 보관함 펼침(280dp), 840~1200dp 커버만(72dp), 840dp 미만은 세 배치 모두 휴대폰 화면(설정의 차이 없음).
   - **설정 자리**: 설정 > 화면 꾸미기 맨 위 "창 배치", PC에서만 보임. 세 칸의 작은 그림(고른 칸에 강조 색 테두리)은 `settings/PlayerPreview.kt`처럼
     실제 배치 계산과 플레이어의 실제 부품으로 그림(화면 칸과 메뉴는 뼈대 모양). 누르면 바로 바뀜. Android에는 설정도 값도 없음(지금 규칙 그대로, behaviour 테스트 그대로).
   - **재생 중 전환**: 배치는 (창 크기, 배치 값)에서 나오는 계산일 뿐이라 재생·대기열·보던 화면·스크롤·열어 둔 가사는 그대로. 1·2의 가사 칸과 대기열 ↔ 3의 오른쪽 판.
     창 가득 연 플레이어는 세 배치가 같은 화면. 나눔 비율(`split_share_<w>`)은 배치마다 따로 기억, 3에는 없음.
   - **3의 재생 줄 = 플라토의 한 줄 모양**(요소마다 구현 하나): `Plateau`는 그대로 두고 `PlateauRows`에 자리 계산 하나(`Classic.Form`에 한 줄 종류)를 더한다.
     재생 중 줄을 끈 모양(`bare`: `Part.QUEUE`, `Part.DEVICE`)을 쓰고, 음량은 지금의 `Part.VOLUME`(3.6.4 설정). 새 부품은 작은 커버와 가사 단추 둘.
     모양 사이 섞기(`formTo`/`formK`)가 이미 있어 배치 전환 때 카드 ↔ 한 줄로 이어 움직일 수 있음. 따로 그린 재생 줄(시안의 `PlayBar`)은 그림용이라 쓰지 않는다.
   - 위쪽 줄의 홈·탐색과 아래 탭 줄은 같은 `NavTabs` 목록의 두 모양.
   - 미니 창: 카드(320×470, 지금 플레이어 그대로)와 한 줄(460×96). 지금 플레이어는 320×440보다 작거나 낮은 창에서 겹치므로 한 줄은 위의 한 줄 플라토를 쓴다.
   - 그 밖(마우스 올림, 우클릭 = ⋮ 메뉴, 스크롤 막대, 끌어 담기, 단축키, 제목줄, 트레이, "이 PC", 무손실 자리)은 시안 문서 "PC판 화면 시안"의 제안대로.
9. `UNIFIED_MODE_PLAN`의 남은 질문 9~11은 그 문서대로 해당 단계에서.

## 12. 승인이 필요한 라이브러리

CLAUDE.md 규칙(Kotlin 표준 라이브러리 외에는 추가 전에 승인)에 따라 단계별로 묻습니다.

| 단계 | 앱에 들어가는 것 |
|---|---|
| RC0 | UniFFI(생성된 Kotlin 코드), JNA 5.19.1(Kotlin 쪽 `.aar`), Rust: tokio, serde, serde_json. **승인됨(12-22 08:27 KST)** |
| RC1~RC2 | quick-xml, 암호(aes-gcm 등 링크가 지금 쓰는 것과 같은 알고리즘) |
| RC3 | symphonia, symphonia-adapter-libopus(+libopus), rubato, (PC) cpal, lofty |
| RC5 | reqwest, rustls, rustls-platform-verifier |
| SU0 | Compose Multiplatform 1.13.0(JetBrains 플러그인. Android에서는 지금의 Jetpack Compose와 같은 것으로 풀림). **PC용으로 승인됨(사용자 카드 12-23 00:12 KST)**. Android 앱에 넣는 것은 SU0에서 |
| PC0 | **승인됨(사용자 카드 12-23 00:12 KST, PC만)**: Compose Multiplatform 1.13.0, cpal 0.18.2, wry 0.58.2, tao 0.38.0 |
| PC1~PC4 | souvlaki, keyring 4.2.0 |

빌드 도구(cargo-ndk, Rust 툴체인)는 APK에 들어가지 않습니다.

## 13. 위험과 한계

- **가장 큰 위험은 되살아나는 버그**입니다. 약 30,000줄의 동작을 다시 쓰는 일이고, §5의 규칙(코드에서 옮김, 테스트 기대값 유지, 쌍둥이 검사)이
  유일한 방어입니다. RC4가 가장 위험합니다(Spotify 곡 끝 추정, 두 플레이어 겹침, 백그라운드).
- **새 기능이 느려집니다.** 옮기는 묶음은 동결됩니다. 화면 피드백과 Canvas·위젯 같은 화면 쪽 작업은 영향이 적습니다.
- **APK가 커집니다.** 코어 `.so`는 끝까지 가면 압축 기준 수 MB로 예상하지만 추정입니다. RC0와 RC5에서 실제로 잽니다.
  InnerTubeX가 Ktor를 쓰므로 HTTP 스택이 둘이 됩니다.
- **네이티브 크래시**는 Kotlin 스택이 없습니다. 패닉을 예외로 바꿔 자가 진단 기록에 남기고, 앱 종료 기록(이미 있음)에 코어 버전을 붙입니다.
- **시계**: Android의 화면용 시계와 Rust의 시계는 기기가 잠든 동안 다르게 갑니다. 시계는 껍데기가 하나만 주고 코어는 그것만 씁니다.
- **빌드**: Windows PC 로컬 세션에 Rust와 NDK가 필요해집니다(ASCII 경로 규칙 그대로). CI 시간이 늘어납니다(RC0에서 잼).
- **InnerTube, Spotify 웹 플레이어, Apple 카탈로그**는 예고 없이 바뀝니다. Rust로 옮겨도 이 점은 같습니다.
- PC판의 Canvas·움직이는 커버는 PC용 영상 재생이 필요해 뒤로 뺐습니다(PC5). 영상 가사 OCR은 PC판 계획에 없습니다.

## 14. 하지 않는 것

- 화면을 Rust로 그리는 것, 화면 디자인 변경(지금 규칙 그대로 옮김).
- iOS·macOS·Linux(질문 4에서 정하기 전까지).
- 옮기는 김에 하는 기능 추가와 구조 변경. 통합 모드(U 단계)에 있는 것만 예외입니다.
- BitChord·Echo 등 GPL 앱 코드 복사, Cider 참고(CLAUDE.md 그대로).
