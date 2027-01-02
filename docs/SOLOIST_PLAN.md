# Spotify Soloist로 PC 사이렌에서 Spotify 무손실 재생 (조사와 계획)

12-23 KST, 계획 스레드(Fable, 브랜치 `claude/project-thread-hjonvn`, 기준 `claude/project-thread-h2ucww` @ `c12caa1` = PC 0.6.0). 이 스레드는 코드를 쓰지 않음.

- 사용자 요청(12-23 15:21 KST): 코디네이터의 "Soloist는 PC 사이렌에 붙일 수 있는지 약관과 방법부터 따로 조사해 볼까요?"에 "ㄱㄱㄱㄱ".
- **사용자 결정(12-23 15:37 KST, 카드)**: "로갈리 확인부터 시작". 다음은 S0(§7.1)를 코드 스레드가 만드는 것.
- **S0 통과(12-23 23:44 KST, §7.2)**: 로갈리에서 뜨고, 서명되고, 페어링되고, **무손실이 옴(FLAC 24비트)**. 첫 보고서의 160kbps는 기기 음질이 기본값 "자동"이어서였음.
- **사용자 결정(12-24 00:00 KST, 카드)**: "만들기 시작". S1(§7.3 지시서, §7.4 사용자에게 달라지는 것)을 코드 스레드가 만듦.
- **S1 코드가 나옴(12-24 02:27 KST, §7.5)**: 브랜치 `claude/project-thread-9ietl9` @ `d9f36b31`. 가짜 Soloist로만 돌려 봄. 진짜 Soloist와 Windows에서는 로갈리 확인이 처음.
- **S1 첫 사용(12-24 15:06 KST, 사용자의 갤럭시 북, PC 0.8.1, §7.6)**: **무손실로 재생됨.** 다만 Siren이 자기 Soloist를 남의 기기로 봄(리모컨 표시, 음질 없음). 고침은 `claude/project-thread-9ietl9` @ `715b1724`, 아직 PC 빌드에 없음. 기기 이름은 하나로(`Siren PC (PC이름)`), `Siren PC Hi-Fi`는 없어짐. 설정 화면은 새 PC 기초(`docs/PC_FOUNDATION_PLAN.md`) 위에서 다시 만듦.
- **사용자 결정(12-24 17:18 KST, 카드)**: "누르면 Siren이 받기". Soloist 파일은 사용자가 단추를 누를 때 Siren이 Spotify 서버에서 받음(§7.7의 ①). 묻지 않고 받는 것(②)은 고르지 않음.
- 12-23 15:40 KST쯤 사용자가 작업 환경 `siren`에 `developer.spotify.com`을 허용함. 그 뒤로 약관, 정책, Soloist 문서를 **원문으로 읽어** 이 문서를 고침(처음 판은 검색 발췌로 썼음).

## 1. 결론

1. **약관상 됨, 조건 셋.** 사용자가 자기 키로 자기 PC에서 Soloist를 돌리고 Siren이 그 옆에서 조종하는 것은 Spotify 문서가 그대로 적은 쓰임("Your app or script can control it through the optional WebSocket API or soloist ctl").
   조건: ① Soloist 파일을 Siren에 넣어 나눠 주지 않음 ② 키는 사람마다 자기 것, Siren에 넣거나 나눠 쓰지 않음 ③ 실행 파일을 고치거나 뜯어보지 않음.
2. **원문을 읽은 뒤에도 결론은 같음.** 달라진 것: 개발자 약관 본문은 Soloist를 이름으로 부르지 않음(일반 조항이 걸림). 금지 문장은 Soloist 문서에 있고 처음 판의 인용과 글자까지 같음. Spotify 자기 약관(일반 이용 약관, `www.spotify.com`)만 아직 못 읽음: 키를 만들 때 사용자가 직접 동의하는 문서(§2.1).
3. **얻는 것**: Siren PC가 Spotify 앱 없이 Spotify를 무손실(최대 24비트/44.1kHz)로 재생. 2.1.0부터 실제로 온 음질을 Soloist가 직접 알려 줌(`audio_quality`). 전용 출력(`--exclusive`)도 2.1.0에 생김. 재생 위치가 이벤트로 와서 가사가 더 정확하고 Web API 호출이 줄어듦.
4. **로갈리에서 확인함(S0, §7.2)**: Windows Insider에서 뜸, Spotify AB 서명, 페어링, 페이드, 잠자기 뒤 모두 됨. 무손실은 휴대폰 Spotify 앱에서 그 기기의 오디오 품질을 "무손실"로 한 번 바꾼 뒤 FLAC 24비트로 옴. 아직 안 본 것: Siren이 Web API로 곡을 보내는 것, 전용 출력의 소리.
5. **모양**: 웹 플레이어 옆의 선택 사항(기본은 꺼짐). 코어가 "앱 안 기기"로 아는 자리(`InAppDevice`)에 Soloist를 끼움. `core/`와 `next/`는 그대로이고, 공유 화면 코드 `ui/`에는 음질 표시 규칙 두 줄만 들어감. Soloist가 안 되면 웹 플레이어(AAC 256)로 돌아감.
6. **작업량**: S0는 끝남. 남은 것은 S1(재생, PC 빌드 1~2번)과 S2(관리, 1번). 새 라이브러리 없음.
7. **폰·워치**: Spotify가 Android용을 내놓지 않음. 폰은 리모컨으로만 덕을 봄(§8).

## 2. 약관

### 2.1 어디까지 읽었나

| 문서 | 읽은 방법 |
|---|---|
| `github.com/spotify/soloist` README | 원문 전체 |
| 같은 저장소의 라이선스 | **LICENSE 파일이 없음.** README와 행동 강령뿐(커밋 3개, 소스 없음). 실행 파일은 오픈소스가 아님 |
| Developer Terms (`developer.spotify.com/terms`, "Last Updated: December 8, 2026") | **원문 전체** |
| Developer Policy (`…/policy`, "Effective as of 7 January, 2027") | **원문 전체** |
| Soloist 문서 12쪽(`…/personal/documentation/soloist` 아래: 첫 쪽, 개요, 인증, 소리 출력, 시작하기, 기본 연동, 기능, 명령줄, WebSocket API, soloist ctl, 내려받기와 업데이트, 바뀐 내용) | **원문 전체** |
| 블로그 08-13 "Introducing Spotify Soloist", 12-08 "Updates to Spotify for Developers", Personal 등급 소개 쪽 | **원문 전체** |
| Spotify Terms and Conditions of Use(일반 이용 약관, `www.spotify.com`) | **못 읽음**(작업 환경이 그 사이트를 막음). Soloist 문서: "By using Spotify Soloist, you accept the Spotify Terms and Conditions of Use." 키를 만들 때 사용자가 직접 읽고 동의하는 문서 |
| spotify/soloist 이슈 | 요약 도구를 거쳐 읽음(글자 그대로가 아닐 수 있음) |

### 2.2 결정하는 문장 (모두 원문)

Soloist 문서:

> "Spotify Soloist runs as a command-line application on your device. Your app or script can control it through the optional WebSocket API or soloist ctl." (첫 쪽)
>
> "This guide shows how to observe and control Spotify Soloist from another local process. Use this pattern for local displays, buttons, automations, and dashboards that run on the same device." (기본 연동)
>
> "Do not share your Spotify Soloist API key. Each user must generate their own key from Spotify for Developers." (첫 쪽)
>
> "Do not redistribute Spotify Soloist archives or binaries directly. Link users to the official Downloads and updates page instead." (첫 쪽, 내려받기 쪽에도 같은 문장)
>
> "The key is for the person who generated it. Do not share it with other users, publish it, embed it in client-side applications, or include it in distributed scripts." (인증)
>
> "Generate a key from Spotify Soloist API Key. The account that generates the key must have Spotify Premium." (인증)
>
> "To override the saved key for one run, use --api-key. Command arguments can appear in process listings and logs." (인증)
>
> "--integrator-name NAME: Optionally identify your integration to help Spotify understand how people use Soloist." (명령줄)
>
> "By using Spotify Soloist, you accept the Spotify Terms and Conditions of Use." (첫 쪽)

12-08 블로그:

> "We launched an official Spotify headless client for personal use - Spotify Soloist."
>
> "It’s available for personal use, and gives you an official way to build with Spotify playback."
>
> "…effective for existing developers as of January 7, 2027. All your new and existing applications must be compliant as of this date."

Personal 등급 소개 쪽(Spotify가 AI 도구에 주라고 적어 둔 예시 지시문 안): "Download Soloist … from the official downloads page. Do not bundle or redistribute the binary."

Developer Terms. 본문에 "Soloist"라는 낱말은 없음(쪽 옆 메뉴의 "Third-party licenses" 목록에만 있음). Soloist는 개발자 사이트가 내주는 도구이므로 약관의 "Spotify Platform"에 들어감:

> "“Spotify Platform” means our developer tools and materials (e.g. APIs, SDKs, Widgets, Sample Materials) and Documentation made available or described on our Developer Website…" (II)
>
> "Use the Spotify Platform to develop and distribute Streaming SDAs and Non-Streaming SDAs that comply with the Branding Guidelines: (i) for private personal use by you or your end users; (ii) on Approved Devices; and (iii) in accordance with the Developer Policy." (III. Approved Devices는 "desktop computers, laptops, netbook PCs, tablets, mobile, and other similar devices")
>
> "modifying, editing, altering, creating derivative works, disassembling, decompiling, reverse-engineering, or extracting source code from the Spotify Platform (including any client libraries), Spotify Service, or Spotify Content…" (IV, 하지 말 것)
>
> "distributing or making copies of the Spotify Platform or making the Spotify Platform available to any person, except as expressly provided in these Developer Terms" (IV, 하지 말 것)
>
> "You may not sell, transfer, sublicense or otherwise disclose your account, account credentials or Security Codes to any other party…" (VI)

V장의 열한째 항목은 "최종 사용자 약관에 고치기와 역공학 금지를 넣으라"는 것. SpotOn(MIT)의 README가 "section V.11"이라고 부른 조항이 이것.

### 2.3 질문별 답

| 질문 | 답 | 근거 |
|---|---|---|
| 다른 앱이 Soloist를 시작하고 조종해도 되나 | **됨** | "Your app or script can control it…", 기본 연동 안내, 연동한 쪽의 이름을 알리는 `--integrator-name`(Spotify가 다른 프로그램이 Soloist를 띄우는 것을 전제로 둔 인자) |
| Siren에 넣어 같이 배포해도 되나 | **안 됨** | "Do not redistribute … archives or binaries directly", 약관 IV의 배포 금지 |
| Siren이 사용자의 PC에서 Spotify 서버의 파일을 받아 와도 되나 | **적힌 것 없음. 처음 판보다는 좁아짐** | 금지된 것은 파일을 "넣거나 다시 나눠 주는 것". Spotify의 시작하기 문서 자체가 `curl`로 `soloist-builds.spotifycdn.com`에서 받게 함. 다만 다른 사용자에게는 "내려받기 쪽으로 안내하라"고 적음: 글자 그대로는 Siren이 그 쪽을 열어 주고 사용자가 받는 것. Spotifast, Music Assistant, SpotOn은 Spotify 서버에서 직접 받고 Parachord는 안 함. Spotify 저장소의 같은 질문(#29)에는 답이 없음. S0 뒤에 물음(§9) |
| 키는 무엇을 허락하나 | 그 키를 만든 사람이 Soloist를 쓰는 것. 사람마다 자기 키, 만드는 계정은 Premium. 앱이나 나눠 주는 스크립트에 넣으면 안 됨 | 인증 쪽. 키 하나로 몇 대까지인지는 문서에 없음 |
| 개인 용도만인가 | **그렇다고 적혀 있음** | 12-08 블로그 "for personal use", 문서가 Personal 등급 아래에 있음, 약관 III "(i) for private personal use by you or your end users" |
| 고치기·역공학 | **안 됨** | 약관 IV |

### 2.4 Siren이 지킬 것 (S1을 만들 때 CLAUDE.md "하지 않는 것"에 올림)

1. Soloist 실행 파일과 압축 파일을 저장소, PC판 zip, 설치 파일, CI 산출물, 업데이트 어디에도 넣지 않음.
2. 키를 Siren에 넣지 않음. 친구에게 줄 때도 각자 자기 키. 키는 Siren이 보관하지도 않음(§5.2). 로그, 자가 진단, 링크, 백업에 없음. `--api-key` 인자는 쓰지 않음(명령줄은 다른 프로그램이 읽을 수 있음).
3. 실행 파일은 받은 그대로. 문서에 있는 명령줄과 WebSocket 명령만 씀.
4. Soloist의 소리를 캡처, 분석, 저장하지 않음(EQ와 시각화는 Soloist 재생에 없음).
5. 인증, 구독 확인, 90일 만료를 돌아가지 않음.

### 2.5 Soloist와 상관없이 이미 있는 것

원문으로 확인함. 웹 플레이어(Web Playback SDK)로 재생하는 지금도 똑같이 걸리고, 12-01 결정("친구용 알파, ToS 우려는 무시") 아래 있는 것. Soloist가 새로 더하는 것은 아님.

- 정책 III: "Do not create any product or service which is integrated with streams or any other content from another service, including but not limited to song lyrics." (섞인 대기열, 통합 모드, 가사)
- 정책 III: "Do not permit any device or system to segue, mix, re-mix, or overlap any Spotify Content with any other audio content (including other Spotify Content)." (크로스페이드)
- 정책 III: "Do not build products or services that mimic, or replicate or attempt to replace a core user experience of Spotify…"
- 정책 II: 재생 중에는 커버, 제목, Spotify 출처 표시가 있어야 함.
- 약관 V: 최종 사용자 약관과 개인정보 처리방침을 보여 주고, Spotify 연결을 끊는 방법을 둘 것.
- Personal 등급: 앱 하나에 사용자 5명까지(12-08 블로그).
- 약관 IV(새 조항): 개발에 쓰는 AI 도구에는 Spotify의 문서와 API만 넣을 수 있고, 그 밖의 Spotify 콘텐츠(곡 정보, 사용자의 재생 목록 등)는 넣지 못함. 이 조사는 문서만 읽었음.
- 새 약관과 정책은 기존 개발자에게 2027-01-07부터 적용.

## 3. Soloist가 Windows에서 하는 일

출처 표시: [문서] Spotify 문서 원문, [S] Spotifast(MIT)의 코드와 문서, [이슈 #n] spotify/soloist.

- **무엇** [문서, 블로그]: Spotify가 2026-08-13에 낸 화면 없는 Connect 기기(10월에 Mac과 Windows 추가). "built on the same powerful playback engine as the Spotify desktop and mobile apps". 문서의 바뀐 내용은 1.3.8 → 1.4.0 → 2.0.0 → **2.1.0**까지. 지금 받는 파일이 몇 판인지는 S0의 `--version`이 말해 줌.
- **받기** [문서]: 내려받기 쪽의 `https://soloist-builds.spotifycdn.com/soloist_release_windows_x86_64.zip`. 안에 `soloist.exe`, `CHANGELOG.md`, 오픈소스 고지. Spotify가 체크섬이나 서명 목록을 내지 않음 [이슈 #31].
- **시작** [문서]: `soloist.exe -n <기기 이름> --ws 127.0.0.1:0`. 이름과 키가 있어야 뜸.

| 인자 [문서] | 뜻 |
|---|---|
| `-n, --device-name` | Connect에 보이는 이름(필수) |
| `-k, --api-key` | 이번 실행에만 쓰는 키. Siren은 쓰지 않음 |
| `--integrator-name` | 연동한 쪽의 이름을 Spotify에 알림(선택). 쓰면 페어링 때를 포함해 늘 같은 이름으로 |
| `-D, --data-dir` | 기기 정체, 저장한 키, Connect 세션. Windows 기본 `%LOCALAPPDATA%\soloist\data` |
| `-C, --cache-dir`, `-z, --cache-size MB` | 재생 캐시. 기본 `%LOCALAPPDATA%\soloist\cache`, 크기는 0(한도 없음, 기본)이나 100 이상 |
| `-d, --audio-device` | 출력 고정. Windows는 WASAPI의 Endpoint ID |
| `-e, --exclusive` | 전용 출력(2.1.0). 다른 프로그램은 그 출력을 못 쓸 수 있음 |
| `-i, --initial-volume` | 시작 음량 0~100. **기본 40** |
| `--volume-passthrough` | 음량을 알리기만 하고 소리 크기는 바꾸지 않음(2.1.0). 음량과 음소거는 연동한 쪽이 맡음 |
| `--volume-normalization` | `off`, `quiet`, `normal`, `loud`, `auto`(기본, 저장된 설정 유지). 고르면 저장됨(2.1.0) |
| `-p, --pair` | 페어링만 하고 끝남 |
| `-s, --single-track URI` | 한 곡만 틀고 끝남(곡, 에피소드). Spotify 앱에서 조종하거나 옮길 수 없음 |
| `-w, --ws ADDR:PORT` | 로컬 WebSocket API. 포트 0이면 OS가 고름. 못 열면 API 없이 뜨고 경고만 남김 |
| `-v, --verbose`, `-V, --version`, `-h, --help` | |

- **실행 중 파일** [문서]: data 폴더에 `soloist.pid`, `ws.addr`, `ws.port`(끝날 때 지움). 포트는 `ws.port`에서 읽음(출력을 읽지 않아도 됨). 같은 data 폴더로 둘을 띄우면 둘째는 코드 1로 끝남.
- **종료 코드** [문서]: 0 정상, 1 일반 실패(인자, 폴더, 같은 폴더를 쓰는 다른 Soloist, 시작 실패 등), 10 빌드 만료.
- **키** [문서]: `soloist setup-api-key [--data-dir …]`가 표준 입력에서 한 줄(공백 없는 ASCII 1~4096자)을 받아 data 폴더에 저장. 화면에 보이지 않음. Spotify에 확인하지는 않음(틀린 키는 로그인 때 드러남). 키를 바꾸면 Soloist를 끄고 다시 저장.
- **페어링** [문서]: 브라우저나 비밀번호 없이 Connect로. 같은 네트워크의 Spotify 앱에서 기기 목록의 그 이름을 고르면 세션이 data 폴더에 저장되고, 그 뒤로는 스스로 로그인. 안 보이면 같은 네트워크인지, 공유기·VPN·방화벽이 기기 찾기를 막는지 봄.
- **출력** [문서]: 시스템 기본 출력(WASAPI). 재생 중 기본 출력이 바뀌면 따라감(2.0.0, `--audio-device`를 주면 고정). 원본의 샘플레이트를 그대로 요청하고 **안에서 바꾸지 않음**. 32비트 부동소수점 PCM을 먼저 요청하고 안 되면 다른 형식. 공유 모드에서는 Windows 출력 설정이 48kHz면 Windows가 바꿈(추정, S0에서 봄). `--exclusive`면 기기에 직접.
- **음량** [문서]: Soloist의 소프트웨어 음량 0~100(Spotify 앱의 음량 막대). 16단계로만 움직인다는 보고가 있음 [이슈 #50].
- **음질 고르기**: Soloist에는 음질을 정하는 인자도 소켓 명령도 없음(2.1.1.8의 `--help`로 확인). 12월 중순부터 기기의 음질은 Spotify 서버에 저장되고(다른 앱들이 "playback settings"라고 부름) Soloist는 data 폴더의 `prefs` 값을 무시함 [spotify/soloist #3, spotifast #1630]. 새 기기의 기본은 High(Vorbis 160kbps).
  바꾸는 곳은 **Spotify 앱의 기기 메뉴**: 재생 중에 기기 아이콘 → 그 기기 → "Change quality settings" → Lossless [Spotify 도움말 "Lossless audio quality": "To play in lossless, you must use the Device settings while connected via Spotify Connect", 다른 회사 기기는 휴대폰 앱에서]. Windows의 Spotify 앱 기기 메뉴에서도 됐다는 보고가 12-23에 있음 [spotifast #1630]. 바꾼 뒤 **다음 곡부터** 적용됨. 이 메뉴가 안 보인다는 사람도 있음 [#3].
  **사용자의 휴대폰에서 본 것(12-23 23:42)**: Spotify 앱 → 기기 아이콘(Connect) → 기기 이름 옆의 `>` → "오디오 품질". 맨 위에 "변경 사항은 이 기기에만 적용됩니다", "다음 트랙부터 음질이 변경됩니다". 고를 것은 자동(기본, "연결 상태에 맞게 음질(무손실 제외)을 조정합니다"), 낮음 24kbps, 보통 96kbps, 높음 160kbps, 매우 높음 320kbps, 무손실("최대 24비트/44.1kHz • FLAC"). 무손실로 바꾸면 Connect 화면의 기기 이름 옆에 "무손실"이 붙음. Windows의 Spotify 앱 설정 쪽에는 이 항목이 없음.
- **실제로 온 음질** [문서, 2.1.0]: `playback_state.audio_quality` = `{ "tier": low|normal|high|very_high|lossless|unknown, "source_bit_depth": 16|24|null }`. 비트 수는 재생이 시작된 뒤에 올 수 있음. 처음 판이 쓰려던 `--verbose` 출력 읽기는 필요 없어짐.
- **만료** [문서]: 빌드 날짜 + 90일. 시작할 때 남은 날을 적고, 지나면 코드 10. `--version`이 빌드 시각을 줌. 새 파일로 바꾸고 다시 시작.
- **그 밖** [블로그]: Jam, 스마트 셔플, 자동 재생, 음량 평준화, 크로스페이드와 오토믹스(Premium)가 Soloist 안에 있음.
- **잠자기·네트워크 끊김, Defender, 서명**: 문서에 없음. S0에서 봄.

알려진 문제(12-23에 읽은 상태):

| # | 내용 | Siren에 주는 영향 |
|---|---|---|
| 3 | Lossless를 골라도 Vorbis 160kbps만 옴. Linux, macOS, Windows(1.3.10). 담당자 답 없음 | **이게 되면 할 이유가 없음.** S0의 첫째 확인 |
| 26 | Windows 11 Insider(Dev 26340)에서 `--version`조차 못 하고 죽음(1.3.10) | 사용자 PC가 Insider. S0 |
| 54 | Windows에서 모든 Spotify 앱이 "사용할 수 없음"으로 보임(2.0.0.40) | 페어링. S0 |
| 28, 39 | Windows에서 재생 시작 때 죽음, IPv4 주소가 8개를 넘으면 죽음 | 뒤의 것은 1.4.0에서 고침 [문서]. 죽으면 다시 띄우고, 안 되면 웹 플레이어로 |
| 5, 46, 40 | 곡 중간에 조용히 멈춤, 다음 곡에서 멈춤, 여러 곡을 건너뜀 | 코어의 "소리가 안 남" 감시가 그대로 받음 |
| 50 | 음량이 16단계 | 페이드(§6.3). S0에서 잼 |
| 6 | 실제로 온 음질이 API에 없음 | **2.1.0에서 해결** [문서] |
| 12, 30 | 키를 명령줄로만 줌, 기본 출력을 안 따라감 | 1.4.0, 2.0.0에서 해결 [문서] |
| 31 | 내려받은 파일의 진위 확인 수단 없음 | §5.3 |
| 34 | 크래시 리포터를 끌 수 없음 | §5.4 |

## 4. 조종 API와 Siren이 필요한 것

명령 [문서]: `get_auth_state`, `get_state`, `get_queue(limit)`, `play(uri?)`, `pause`, `skip_next`, `skip_prev`, `seek(position_ms)`, `set_volume(volume)`, `set_shuffle(enabled)`, `set_repeat_context(enabled)`, `set_repeat_track(enabled)`, `add_to_queue(uri)`, `activate`, `deactivate`. 보내는 것은 모두 `{"type":"command","command":…}`.
이벤트: `auth_state`(`logged_in`, `is_active`, `device_name`), `playback_state`(전체 상태), `track_changed`, `playback_changed`, `volume_changed`, `device_changed`, `context_changed`, `options_changed`, `position_sync`, `queue_changed`, `command_result`, `error`.
`playback_state`: `status`(idle·playing·paused·buffering), `audio_quality`, `item`, `context`, `position{position_ms, timestamp_ms, speed}`, `volume`, `is_active`, `options{shuffle, repeat, playback_speed, modes}`, `available_actions`. 곡 정보는 `item.decorations`의 `identity.name`, `playback.duration_ms`, `creators[]`, `parent.entity`(앨범), `visual_identity.cover[]`.

| Siren이 필요한 것 | Soloist | Siren에서 |
|---|---|---|
| 코어가 정한 목록을 넘기기 | 소켓의 `play(uri)`는 곡·앨범·재생 목록·에피소드 하나. 곡 목록이나 시작 위치는 없음 | **지금처럼 Web API** `PUT /me/player/play?device_id=…`(uris 또는 context + offset). Soloist는 계정의 Connect 기기라 받음(Spotifast가 그렇게 함, S0에서 확인). 코어 `siren-play/spotify.rs`의 `play_uris`·`play_context`는 그대로 |
| 재생·멈춤·다음·이전·탐색 | 있음. `seek`만 실제 결과를 기다려 답하고 나머지는 "보냈다"는 답 | 소켓으로(지금 `page_*`가 웹 페이지에 하던 것). Web API 호출 없음 |
| 셔플·반복 | 있음(반복은 명령 둘을 순서대로) | 1단계는 지금의 Web API 그대로, 뒤에 소켓으로 |
| 재생 위치 | `position_sync`, `playback_state`의 `position_ms` + `timestamp_ms` + `speed` | SDK 상태보다 정확. `SdkState`로 바꿔 코어에 줌 |
| 곡 끝 알기 | `track_changed`, `playback_changed` | 같음 |
| 다음 곡 준비, 끊김 없는 연결 | Soloist가 자기 대기열 안에서 스스로 함(조절하는 API는 없음) | Spotify 곡이 이어지는 구간은 지금도 목록째 넘기므로 Soloist가 이어 붙임. 얼마나 매끈한지는 S1 |
| 섞인 대기열(다음이 YouTube Music이나 파일) | 해당 없음 | 코어 그대로. Web API의 uris 재생은 context가 없어 곡 끝에서 멈춤(Spotifast 문서, S0에서 확인) → 코어가 다음 소스를 시작. 틈은 지금과 같음 |
| 소스 사이 페이드, 건너뛸 때 페이드 | `set_volume`(몇 단계인지 S0) | §6.3 |
| Siren 링크로 넘기기 | 해당 없음 | 코어 그대로(위치를 받아 `position_ms`로 시작) |
| 이어서 재생 목록 | `queue_changed`는 앞뒤 10곡씩, `get_queue`는 `limit` 0이면 전부(블로그: 다음 80곡까지 곡 정보) | 2단계에서 `/me/player/queue` 대신 쓸 수 있음(API 호출 절약) |
| 대기열 고치기 | 추가만(곡 URI) | Siren의 대기열은 코어가 가지므로 변화 없음 |
| 실제 음질 | `audio_quality` (2.1.0) | §6.4 |
| 기기 id(Web API에 쓸 것) | **소켓이 주지 않음**(`auth_state`에는 이름뿐) | 로그인 뒤 `/me/player/devices`를 한 번 불러 이름으로 찾음 |

## 5. 보안

### 5.1 소켓

Spotify 문서: "The Spotify Soloist WebSocket API is a local integration surface. It has no built-in client authentication, authorization, TLS, Origin validation, CSRF protection, browser-facing security controls, or network exposure policy." "For local-only integrations, bind it to 127.0.0.1."

- Siren은 항상 `127.0.0.1:0`으로 띄움(주소는 코드의 상수, 설정으로 못 바꿈). 포트는 켤 때마다 달라지고 로그, 자가 진단, 링크에 쓰지 않음.
- **그래도 남는 것**: 같은 PC에서 도는 다른 프로그램(다른 Windows 사용자의 것 포함)과, 포트를 찾아낸 웹 페이지(Origin을 안 보므로)가 소켓에 붙을 수 있음.
  할 수 있는 것: 재생, 멈춤, 탐색, 음량, 셔플·반복, 아무 Spotify 곡 틀기, 대기열에 넣기, 지금 곡·대기열·기기 이름·로그인 여부 읽기.
  문서상 못 하는 것: 키("The Spotify Soloist API key is only used to start the Spotify Soloist daemon"), 계정 비밀번호나 토큰, 소리 데이터.
  Soloist에 인증을 붙일 방법이 없어 막을 수 없음. Soloist는 Siren이 켜져 있을 때만 돌고 Siren이 끝나면 같이 끝남(Job Object).

### 5.2 키

- 입력: 가린 입력칸(`SirenField`), 화면 저장 상태에 남기지 않음(`remember`만).
- 보관: **Siren은 보관하지 않음.** 받은 키를 `soloist setup-api-key --data-dir <Siren의 Soloist 폴더>`의 표준 입력으로 한 번 넘기고 메모리에서 지움(Spotify가 스크립트용으로 적어 둔 방법). 그 뒤로는 Soloist가 자기 data 폴더의 키를 씀. `--api-key` 인자는 쓰지 않음.
  CLAUDE.md의 "사용자가 입력하는 토큰·API 키는 `SecureVault`로 저장"과의 관계: Siren이 저장하는 것이 없어 `SecureVault`에 들어갈 것이 없음. 키가 놓이는 곳은 Soloist의 data 폴더(사용자 프로필 안, 문서: "Keep the data directory private"). 그 파일에 키가 글자 그대로 있는지는 S0가 "있음/없음"만 봄. 있더라도 같은 Windows 사용자의 프로그램만 읽을 수 있는 자리이고, 이는 DPAPI로 싼 `SecureVault`도 같음. 결과를 보고 S1 전에 사용자에게 한 줄로 알림.
- 어디에도 쓰지 않음: 로그, 자가 진단, 링크, 백업, 저장소, CI. data 폴더는 Siren의 백업·링크 대상이 아님.
- Soloist의 출력에는 계정 이름 등이 섞여 나올 수 있어 [S] 파일로 남기지 않음. `audio_quality`가 생겼으므로 S1부터는 `--verbose`를 주지 않고, 출력은 읽고 버림(종료 코드와 "만료까지 n일"만 씀).

### 5.3 내려받은 실행 파일

S0와 "사용자가 직접 받기"에서는 Siren이 받지 않음: 사용자가 고른 zip을 풀 때 크기 상한, zip 안의 경로 검사(밖으로 못 나감, 링크 거부), 일반 파일만. Authenticode 서명과 서명자를 보여 줌(서명이 있는지는 S0). zip과 exe의 SHA-256을 기억해 바뀐 것을 앎.
Siren이 받게 되면(§9의 질문 뒤): https만, 호스트는 `soloist-builds.spotifycdn.com` 하나(다른 곳으로 넘어가면 버림), 위와 같은 검사. Defender를 끄라고 하지 않음.

**12-24에 본 빈틈(고른 zip)**: 지금 검사는 `soloist.exe` 하나의 서명만 봄. 진짜 `soloist.exe`에 다른 DLL을 끼워 넣은 zip을 사용자가 어디선가 받아 고르면, 서명 검사를 지나고 Windows가 그 DLL을 `soloist.exe`와 같은 폴더에서 먼저 읽어 실행함. 그래서 **고른 zip**은 안의 프로그램 파일(첫 두 바이트가 `MZ`인 것) 모두가 Spotify 서명이어야 받는 것으로 지시서를 보탬(§7.7 끝). Spotify 문서는 묶음에 "the executable"과 CHANGELOG.md, 서드파티 고지가 들어 있다고 하므로 진짜 파일은 걸리지 않을 것으로 보지만 **안을 본 적은 없음**. Siren이 Spotify 서버에서 https로 받은 zip은 지금처럼 `soloist.exe`만 봄(그 길에는 끼워 넣을 틈이 없고, 진짜 파일이 새 규칙에 걸려 첫 사용이 막히는 일을 피함).

### 5.4 Soloist가 스스로 하는 것

Spotify에 직접 접속하고(Siren의 호스트 허용 목록 밖), 크래시 리포터가 있고 끌 수 없음 [이슈 #34]. 설정 화면에 한 줄로 알림. 같은 네트워크에서 찾을 수 있게 기기 찾기(mDNS)를 하므로 Windows 방화벽 창이 뜰 수 있음. `--integrator-name`을 주면 "Siren"이라는 이름이 Spotify에 감: 주지 않는 것이 기본이고, 줄지는 사용자에게 물음(§9).

## 6. Siren에 넣는 모양

### 6.1 자리

코어는 Spotify의 "앱 안 기기"를 `InAppDevice`(`next/…/spotify/SpotifyPlayback.kt`)로만 앎. PC에서는 지금 `SpotifyPc`(WebView2의 웹 플레이어)가 그 자리. 여기에 두 번째 구현 `SpotifySoloist`를 두고, 둘 중 지금 쓰는 것으로 넘겨 주는 얇은 `PcSpotifyDevice` 하나를 `SpotifyPlayback`에 줌.
`core/`와 `next/`는 바뀌지 않음. 기기 이름은 **둘 다 `Siren PC (PC이름)`**(`Pc.connectName`, 12-24부터. PC가 둘이어도 나뉨. 코드는 이름이 같고 종류가 "Computer"가 아닌 것을 Soloist로, "Computer"를 웹 플레이어로 앎). 처음 계획은 웹 플레이어 `Siren PC`, Soloist `Siren PC Hi-Fi`였고 S1의 첫 판(PC 0.7.2~0.8.2)이 그랬음. 사용자가 써 보고 "된 후에도 난잡해 이거"라고 해서 하나로 합침(§7.6). 한 번에 하나만 재생에 씀: Soloist가 준비되면 웹 플레이어는 연결하지 않고 대기.

| `InAppDevice` | Soloist로 |
|---|---|
| `deviceId`, `ready` | 로그인(`auth_state.logged_in`) 뒤 `/me/player/devices`에서 이름으로 찾은 Connect 기기 id |
| `togglePlay`, `next`, `previous`, `seek`, `askState` | `play`/`pause`, `skip_next`, `skip_prev`, `seek`, `get_state` |
| `fade`, `restoreVolume`, `switchTrack`, `setLevel` | §6.3 |
| `wake`, `restart`, `failed`, `lastError` | 프로세스를 다시 띄움, 종료 코드와 `error` 이벤트 |
| `Listener.onState(SdkState)` | `playback_state`·`track_changed`·`position_sync`를 `SdkState`로 |

### 6.2 프로세스

`desktop/native`(Rust)가 Job Object 안에서 창 없이 띄움(Siren이 어떻게 끝나든 같이 끝남). 인자: `-n "Siren PC" --ws 127.0.0.1:0 --data-dir <%LOCALAPPDATA%\Siren>\soloist\data --cache-dir …\cache --cache-size <설정> --initial-volume 100`(기본 40이라 꼭 줌). data 폴더는 Siren의 것을 따로 씀(사용자가 Soloist를 따로 쓰는 경우와 겹치지 않게).
포트는 data 폴더의 `ws.port`에서 읽음. 소켓은 Kotlin에서 JDK의 `java.net.http.WebSocket`으로(새 라이브러리 없음). 상태 변환, 음질 표시, 만료 계산은 순수 함수로 두고 테스트.
설정으로 둘 것(S1): 전용 출력(`--exclusive`), 음량 평준화(`--volume-normalization`. 2027-01-02부터 설정 > 소리의 스위치이고 늘 `off`나 `normal`로 명시함: 안 주면 저장된 값이 쓰여서 폰과 달라질 수 있었음).

### 6.3 페이드와 음량

후보 셋. S0가 재고 S1에서 정함.

1. **Windows의 프로그램별 음량**(오디오 세션의 `ISimpleAudioVolume`)을 `soloist.exe`에 대해 움직임: 소리를 읽는 것이 아니라 음량만. 다른 Spotify 앱의 음량 막대는 그대로. 전용 출력에서는 Windows 믹서를 거치지 않아 듣지 않을 것(추정).
2. **`set_volume`**: Soloist의 음량. 다른 Spotify 앱에도 보이고, 16단계라면 계단이 들림 [이슈 #50].
3. **`--volume-passthrough`**: Soloist는 늘 원음 크기로 내고, Spotify 앱의 음량 막대가 움직이면 `volume_changed`로 알려 줌. Siren이 그 값을 1번으로 적용.

**S0 뒤에 정함**: S1은 1번(Windows 프로그램별 음량). 로갈리에서 매끈했고 다른 Spotify 앱의 음량 막대를 건드리지 않음. 2번도 매끈했으므로(51단계가 모두 돌아옴) 전용 출력을 넣을 때(S2) 그쪽의 페이드로 씀. 3번은 안 해 봄.

### 6.4 음질 줄

`audio_quality`로 `Quality(codec, kbps, bits, khz)`를 만들어 음질 줄에 씀(S2에서 링크의 `q`에도).

- `lossless` → `FLAC`, 비트 수는 `source_bit_depth`, 44.1kHz. 근거: Spotify 앱의 표기("무손실, 최대 24비트/44.1kHz • FLAC")와 S0의 출력 줄(flac, 44100 Hz, 24 bit). 화면에는 "FLAC 24bit/44.1kHz".
- `high` → `Vorbis 160kbps`(S0에서 봄). `very_high` 320, `normal` 96, `low` 24는 Spotify 앱이 적은 수치이고 코덱은 같은 엔진이라 Vorbis로 봄(로갈리에서 본 것은 `high`뿐).
- `unknown`이거나 아직 안 왔으면 표시하지 않음. 재생 중인 곡의 것만.
- 지금 `ui/`의 `Quality.of`는 Spotify 곡이면 늘 `AAC 256`(웹 플레이어)이라고 답함. Soloist로 재생할 때는 Soloist가 말한 값이 이기게 하고, 폰이 `Siren PC Hi-Fi`의 리모컨일 때는 `AAC 256`이라고 하지 않게 함(모름으로 둠. 실제 값은 S2의 링크 `q`로). 폰에서 지금 보이는 것은 달라지지 않음.

### 6.5 사용자가 한 번 하는 일

설정 > 소리 > "Spotify 무손실 재생" (PC만, 기본 꺼짐)

1. Spotify 개발자 사이트의 Soloist 키 쪽(`developer.spotify.com/dashboard/soloist`)에서 키를 만들어 복사(Premium 계정, Spotify 약관 동의). Siren이 그 쪽을 열어 줌.
2. 키를 붙여 넣음.
3. Soloist 파일: 사용자가 내려받기 쪽에서 받은 zip을 고름(S0는 이 방식). Siren이 받게 할지는 §9.
4. Spotify 앱에서 기기 목록의 `Siren PC`를 한 번 고르고, 그 기기의 음질을 Lossless로(§3의 메뉴. Siren이 대신 바꿀 공식 방법은 없음). Siren은 `audio_quality`가 무손실이 아니면 설정 화면에 그 메뉴를 안내함.

그 뒤로는 Siren을 켜면 같이 켜짐. 화면에는 상태, 버전, 남은 날, 끄기, 지우기(파일, 키, 세션).
S0에서 쓴 폴더(`soloist-probe`)가 남아 있으면 그대로 이어받음(파일, 키, 페어링). 기기의 음질 설정까지 따라오는지는 S1 첫 빌드에서 봄.

### 6.6 안 될 때

- 켜고 20초 안에 준비되지 않음, 세 번 다시 띄워도 죽음, 만료됐는데 새 파일이 없음, Spotify가 로그아웃시킴 → **웹 플레이어로 재생**(AAC 256). 음질 줄이 실제 형식을 보여 주고, 설정의 상태 줄이 이유와 "다시 시도"를 보여 줌. 노래가 멈추지는 않음.
- 재생 도중에 죽으면: 다시 띄우고(2·10·30초), 돌아오면 이어서. 그 사이 사용자가 곡을 고르면 웹 플레이어로.
- 만료 14일 전부터 알림(직접 받기). Siren이 받게 되면 30일 전부터 하루 한 번 새 파일을 확인하고 쉬는 동안 바꿈.
- 자가 진단에는 상태, Soloist 버전, 남은 날, 마지막으로 온 음질 등급만.

### 6.7 계획해 둔 "Spotify 앱으로 재생"(PC3b)과의 관계

S0가 통과하면 무손실의 길은 Soloist가 되고 PC3b는 만들지 않는 것을 제안. S0가 실패하면(#3, #26, #54) PC3b가 무손실의 길로 남음. S0 결과와 함께 물음.

12-24에 달라진 것: `715b1724`부터 이 PC의 Spotify 앱은 따로 고르는 기기가 아니라 "이 PC"의 한 모습임. 그 앱이 소리 내고 있으면 "이 PC"에 "Spotify 앱 설정에 따름"이 나오고, 스위치가 꺼져 있으면 Siren이 빼앗지 않음(§7.6). PC3b가 하려던 것(Spotify 앱이 소리 내고 Siren은 리모컨, 음질은 그 앱 설정대로)이 이 모양으로 들어온 셈이라, 출력 메뉴에 "Spotify 앱으로 재생" 줄을 따로 만들 일은 없어 보임. §9의 4는 이 말로 물음.

## 7. 단계와 작업량

| 단계 | 내용 | 크기 |
|---|---|---|
| **S0 확인** (끝남) | PC판 설정 > 정보에 "Soloist 확인"(확인용, 재생에는 안 씀). 지시서는 §7.1, 결과는 §7.2 | PC 0.6.1~0.7.0에 들어감 |
| **S1 재생** | `SpotifySoloist`, `PcSpotifyDevice`, 설정 화면(세 언어), 웹 플레이어로 돌아가기, 음질 줄, 페이드. 지시서는 §7.3. S0의 코드(프로세스, 소켓, zip, 서명, 음량)를 그대로 씀 | 약 1,500줄(테스트 포함), PC 빌드 1~2번 |
| **S2 관리** | 만료와 새 파일, 자가 진단, 링크의 `q`, 이어서 재생 목록을 소켓으로, 전용 출력 설정 | 약 500줄, PC 빌드 1번 |

라이브러리: 새로 넣는 것 없음. 이미 쓰는 `windows` 크레이트(0.62.2)에서 기능을 더 켬: `Win32_System_JobObjects`, `Win32_Media_Audio`, 서명 확인을 Rust로 하면 `Win32_Security_WinTrust`.

### 7.1 S0 지시서 (코드 스레드용)

**목적**: 사용자의 로갈리(Windows 11 Insider)에서 아래 ①~⑩의 답을 얻음. 재생 경로에는 아무것도 붙이지 않음(`SpotifyPlayback`, `SpotifyPc`, `core/`, `next/`, `ui/`는 손대지 않음). 코드는 `desktop/`에만.

**지킬 것**

- Soloist 파일을 저장소, CI, PC판 zip에 넣지 않음. S0에서는 Siren이 내려받지도 않음: 사용자가 받은 zip을 고름.
- 키: 가린 입력칸 → `soloist.exe setup-api-key --data-dir <확인 폴더>\data`의 표준 입력으로 한 줄 → 입력칸과 변수에서 지움. Siren은 저장하지 않고 `--api-key`를 쓰지 않음. 키는 로그, 보고서, 예외 메시지, 테스트 자료 어디에도 없음.
- Soloist의 출력(표준 출력·오류)은 메모리에서 줄 단위로만 읽고 파일로 쓰지 않음.
- 소켓은 `127.0.0.1:0`만(코드의 상수). 포트는 `ws.port` 파일에서 읽고 보고서에 쓰지 않음.
- 실행 파일은 그대로 실행만 함. 고치거나 안을 읽지 않음. 문서에 없는 `prefs` 파일을 쓰지 않음.
- 기기 이름은 `Soloist test`("Siren"으로 시작하면 Siren이 자기 기기로 여겨 감춤: `SpotifyWebDevice.NAME_PREFIX`). `--integrator-name`은 주지 않음.
- 확인 폴더는 `%LOCALAPPDATA%\Siren\soloist-probe\`(`PcApp`의 `dataDir` 아래)에 `bin`, `data`, `cache`. "지우기"가 Soloist를 끄고 폴더를 통째로 지움(저장된 키와 세션 포함).
- Defender를 끄라고 안내하지 않음. 막히면 그 사실을 결과로 적음.
- 새 라이브러리 없음: JDK `java.net.http.WebSocket`, 이미 있는 `windows` 크레이트의 기능 추가만. 더 필요하면 멈추고 알림.
- 문자열은 PC판이 지금 쓰는 방식대로 세 언어.

**화면의 순서** (설정 > 정보 > "Soloist 확인", 단계마다 결과 한 줄, 어느 단계든 건너뛸 수 있음)

1. **키 만들기**: 버튼이 브라우저로 `https://developer.spotify.com/dashboard/soloist`를 엶. 안내: Premium 계정으로 로그인, Spotify 약관을 읽고 동의, 키 만들기, 복사.
2. **파일 받기**: 버튼이 `https://developer.spotify.com/documentation/soloist/reference/downloads-and-updates`를 엶. 안내: "x86_64 Windows"의 zip을 받음. 이어서 "받은 zip 고르기".
3. **풀기와 키 없이 보는 것**: zip 검사(일반 파일만, 경로가 밖으로 나가면 거부, 합계 300MB 상한, `soloist.exe`가 있어야 함) 뒤 `bin`에 풂. zip과 exe의 SHA-256. Authenticode 상태와 서명자 이름. `soloist.exe --version`과 `--help`를 돌려 종료 코드, 출력 전문(키와 계정이 생기기 전이라 그대로 보고서에 넣음. 경로의 사용자 이름만 가림), 빌드 날짜로 남은 날 계산. 풀고 난 뒤 파일이 사라졌거나 실행이 거부되면(Defender) 그 오류 코드.
4. **키 넣기**: 위 "지킬 것"대로. 끝난 뒤 `data` 폴더의 파일 가운데 키가 글자 그대로 들어 있는 것이 있는지 메모리에서 견주어 "있음/없음"만 기록(파일 이름이나 내용은 기록하지 않음).
5. **켜기**: `soloist.exe -n "Soloist test" --ws 127.0.0.1:0 --data-dir … --cache-dir … --cache-size 500 --initial-volume 100 --verbose`를 Job Object(닫히면 같이 끝남) 안에서 창 없이. `ws.port`가 생길 때까지 20초 기다려 소켓을 열고 `auth_state`를 받음. 걸린 시간, 방화벽 창이 떴는지(사용자가 누름: 떴음/안 떴음).
6. **페어링**: 안내 "Spotify 앱(폰이나 이 PC)의 기기 목록에서 Soloist test를 고르세요". `auth_state.logged_in`이 참이 될 때까지 3분. 됐는지와 걸린 시간.
7. **무손실**: 안내 "Spotify 앱에서 그 기기의 음질을 무손실로 바꾸고 무손실 표시가 있는 곡을 하나 트세요". 30초 동안 `playback_state.audio_quality`(등급, 비트 수)를 기록하고, `--verbose` 출력에서는 코덱, 비트레이트, 샘플레이트, 출력 형식 줄의 **숫자와 형식 이름만** 뽑아 둘이 맞는지 봄. 무손실이 아니면 그대로 적고 끝(다른 방법을 시도하지 않음).
8. **Web API**(Siren에 Spotify 로그인이 돼 있을 때만, 아니면 건너뜀): `GET /me/player/devices`에서 이름으로 찾아 찾았는지, 기기 종류, 음량 지원 여부를 기록. 지금 곡을 `PUT /me/player/play?device_id=…`에 `uris` 하나와 끝 15초 전 `position_ms`로 보내 그 기기에서 나는지, 곡이 끝난 뒤 멈추는지(다른 곡으로 넘어가는지)를 기록. 호출은 서너 번.
9. **페이드**: 재생 중에 2초씩 두 번 내렸다 올림. (가) Windows 프로그램별 음량을 20ms 간격으로 (나) `set_volume`을 2씩 40ms 간격으로, 받은 `volume_changed` 값이 몇 가지인지 셈. 끝나면 100으로 되돌림. 사용자가 각각 "매끈함 / 계단이 들림 / 변화 없음"을 누름.
10. **더 보기**(각 2분, 안 해도 됨): (가) `--exclusive`로 다시 켜서 뜨는지, 소리가 나는지, 출력 형식, 프로그램별 음량이 듣는지 (나) `--volume-passthrough`로 다시 켜서 Spotify 앱의 음량 막대를 움직이면 값은 오는데 소리 크기는 그대로인지 (다) PC를 1분 재웠다 깨운 뒤, Wi-Fi를 30초 껐다 켠 뒤 로그인과 소켓이 살아 있고 재생이 이어지는지.

같이 적는 것: Windows 빌드 번호, 기본 출력의 형식(샘플레이트, 비트. cpal이 이미 아는 값), Siren PC 버전.

**이 확인이 답하는 것**: ① 이 Windows에서 뜨는가(#26) ② 서명과 Defender ③ 페어링과 방화벽 창(#54) ④ **무손실이 실제로 오는가**(#3) ⑤ Siren의 Web API 재생이 그 기기에 닿고, 한 곡짜리가 끝에서 멈추는가 ⑥ 페이드를 무엇으로 할 수 있는가(#50) ⑦ 출력 형식, 전용 출력 ⑧ 키가 어떻게 놓이는가 ⑨ 음량 넘겨받기 ⑩ 잠자기와 Wi-Fi 끊김 뒤.

**보고서**: 화면에 글로 보여 주고 "복사"와 확인 폴더의 파일 하나. 넣는 것은 위에 적은 결과뿐(단계별 됨/안 됨/건너뜀, 시간, 종료 코드, 버전, 남은 날, 해시, 서명자, 음질 값, 형식 숫자, 누른 답, `--version`·`--help` 출력).
**넣지 않는 것**: 키, 계정 이름·메일·id, 기기 id, 곡·재생 목록의 이름과 URI, 포트, IP 주소, Windows 사용자 이름이 든 경로, 키를 넣은 뒤의 Soloist 출력 원문. 키를 넣은 뒤에 실패하면 종료 코드와 줄 수만 적고, 원문은 "자세히 보기"로 그 화면에서만 보여 줌(저장·복사 안 됨).

**테스트**(CI에는 Soloist도 키도 없음): 순수 함수로 zip 검사, `--version` 읽기와 90일 계산, 출력 줄에서 숫자 뽑기, 문서의 JSON 예시로 이벤트 읽기, 그리고 **보고서 가리기**(가짜 키, 계정, URI, 포트, 경로를 모든 길로 흘려 넣고 보고서에 없음을 확인). 진짜 Soloist와의 연결은 로갈리에서 [실기기].

**끝난 뒤**: 결과는 사용자가 붙여 준 보고서로 이 계획 스레드가 읽고, 통과하면 S1의 지시서를 씀. 실패한 항목이 ①③④면 Soloist는 접고 PC3b가 남음.

### 7.2 S0 결과 (12-23 23:39 KST, 로갈리, Siren PC 0.7.0)

확인 코드는 `claude/project-thread-h2ucww`의 `desktop/…/Soloist*.kt`와 `desktop/native/src/soloist.rs`(스레드 "Try the first PC test app"). 받은 Soloist는 **2.1.1.8, 12-23 빌드**(문서의 바뀐 내용은 2.1.0까지). Windows 11 10.0.26320(Insider), 기본 출력 48kHz 2채널 f32.

| | 물음 | 결과 |
|---|---|---|
| ① | 이 Windows에서 뜨는가(#26) | **뜸.** `--version`, `--help` 종료 코드 0. 켠 뒤 0.2초에 포트, 0.4초에 응답 |
| ② | 서명과 Defender | **Spotify AB 서명, 검증 통과**(0x00000000). 풀고 실행하는 데 막힘 없음 |
| ③ | 페어링과 방화벽(#54) | **됨.** Spotify 앱에서 고르고 24초. 그 뒤 다시 켜면 0.5초에 스스로 로그인. 방화벽 창은 처음에 한 번 뜸 |
| ④ | 무손실이 오는가(#3) | **옴(둘째 보고서, 23:44).** 첫 보고서에서는 `audio_quality`가 30초 내내 `high`, 출력 줄도 Vorbis 160kbps였음: 기기의 음질이 기본값 "자동"(무손실 제외)이었기 때문(사용자의 휴대폰 화면 23:42). 23:43에 무손실로 바꾸고 새 곡을 틀자 `audio_quality`가 `lossless`, 24비트. 출력 줄은 flac, 평균 1,798kbps, 등급 1,400kbps. 소켓의 값과 출력 줄이 서로 맞음. 다시 켰을 때 0.6초에 스스로 로그인 |
| ⑤ | Web API가 그 기기에 닿는가 | 기기 목록에 있음(종류 speaker, 음량 받음). **곡을 보내 끝에서 멈추는지는 안 해 봄** |
| ⑥ | 페이드(#50) | **둘 다 매끈함.** Windows 프로그램별 음량: 소리 1개를 찾음. `set_volume`: 2씩 보낸 51가지 값이 모두 돌아옴(16단계 문제는 이 판에 없음) |
| ⑦ | 출력 형식, 전용 출력 | Soloist는 44.1kHz 32비트 부동소수점으로 냄. Windows 출력이 48kHz라 공유 모드에서는 Windows가 바꿈. `--exclusive`로 켜지고 로그인도 됨. **소리가 나는지는 답이 없음** |
| ⑧ | 키가 어떻게 놓이는가 | data 폴더의 파일에 **글자 그대로는 없음** |
| ⑨ | 음량 넘겨받기 | 켜지기만 함. 안 해 봄 |
| ⑩ | 잠자기, Wi-Fi 끊김 뒤 | **소켓과 로그인이 살아 있음.** 재생은 멈춘 상태(다시 `play`를 보내면 됨) |

**판단**

- 막힐까 걱정한 셋(①, ③, ④)이 모두 이 PC에서 됨. **S0 통과.**
- ④에서 배운 것(§3 "음질 고르기"): 새 기기의 음질 기본값은 "자동"이고 자동은 무손실을 빼고 고름. 무손실은 휴대폰 Spotify 앱의 그 기기 "오디오 품질"에서 기기마다 한 번 고르고, 다음 곡부터 적용됨. Siren이 대신 바꿀 공식 방법은 없으므로 S1의 설정 화면이 이 한 번을 안내하고, 실제로 온 음질을 보여 줌.
- 아직 안 본 것(S1 첫 빌드의 [실기기]): ⑤의 뒷부분(Siren이 Web API로 곡을 보내고 끝에서 멈추는지), 전용 출력의 소리, 음량 넘겨받기. ⑤는 Spotifast와 spotatui가 같은 방법으로 쓰고 있고 기기가 계정의 목록에 보통 기기로 떠 있어 될 것으로 봄. 안 되면 목록을 소켓의 `play(uri)`와 `add_to_queue`로 보내는 길로 바꿈.
- 로갈리의 Windows 출력이 48kHz라, 지금은 Soloist가 낸 44.1kHz를 Windows가 48kHz로 한 번 바꿈. 그대로 내려면 Windows 소리 설정에서 출력을 44.1kHz로 두거나 전용 출력(S2)을 씀.
- **쓰지 않는 방법**: spotatui(12-22)는 Spotify의 문서에 없는 내부 서비스에 기기 음질을 직접 씀. 공식 Web API가 아니고 비공식 클라이언트의 세션 토큰으로 부르는 것이라 Siren의 규칙(문서에 있는 것만, 남의 토큰 금지) 밖. 필요도 없어짐.
- 추천: **S1을 만듦.** PC3b("Spotify 앱으로 재생")는 S1이 로갈리에서 확인될 때까지 계획에 남겨 두고, 그 뒤에 접을지 물음.

### 7.3 S1 지시서 (코드 스레드용. 사용자 12-24 00:00 KST "만들기 시작")

(12-24 16:00 KST에 덧붙임: 아래는 만들 때의 지시서 그대로임. 그 뒤 코드에서 달라진 것은 §7.5와 §7.6. 특히 **기기 이름 `Siren PC Hi-Fi`는 없어지고 `Siren PC (PC이름)` 하나**, 기기 id는 글자와 숫자만이 아님, 설정 화면은 새 기초에서 `docs/SOLOIST_SCREENS.md`대로 다시 만듦.)

**목적**: Siren PC에서 Spotify 곡을 Soloist로 재생(선택 사항, 기본 꺼짐). 안 되면 웹 플레이어로. 기준은 `claude/project-thread-h2ucww`의 최신(S0의 코드가 있는 곳).

**손대는 곳**: `desktop/`(Kotlin, `desktop/native`), `desktop/res`의 문자열 셋, 그리고 `ui/`의 `Quality.of` 규칙 두 줄과 그 테스트. `core/`와 `next/`는 손대지 않음. 코어를 고쳐야 풀리는 것이 나오면 멈추고 알림.

**정해 둔 것**

1. **자리**: `SpotifySoloist : InAppDevice`와, 지금 쓰는 쪽으로 넘겨 주는 `PcSpotifyDevice : InAppDevice`. `PcApp`은 `SpotifyPlayback`에 `PcSpotifyDevice`를 주고, `SpotifyPc.Listener`가 받던 것(`onReady`, `onState`, `onNoState`, `onError`)을 두 기기가 같은 모양으로 냄.
2. **어느 쪽을 쓰나**: 설정이 켜져 있고 Soloist가 준비됐으면(프로세스가 살아 있고, `auth_state.logged_in`, Web API 기기 목록에서 이름으로 id를 찾음) Soloist. 아니면 웹 플레이어. 바꾸는 때는 재생 중이 아닐 때와 새 재생 명령을 보낼 때뿐이고, 곡 도중에 저절로 옮기지 않음. 코어에는 "앱 안 기기가 새 id로 다시 등록됨"(지금의 `onReady(deviceId)`)으로 보이게 함.
3. **이름**: `Siren PC Hi-Fi`(상수). 웹 플레이어는 `Siren PC` 그대로.
4. **폴더**: `%LOCALAPPDATA%\Siren\soloist\{bin,data,cache}`. 처음 켤 때 `soloist-probe`가 있으면 옮겨서 이어받음.
5. **켜는 인자**: `-n "Siren PC Hi-Fi" --ws 127.0.0.1:0 --data-dir … --cache-dir … --cache-size 1024 --initial-volume 100`. 주지 않는 것: `--api-key`, `--verbose`, `--integrator-name`, `--exclusive`, `--volume-passthrough`(`--volume-normalization`은 2027-01-02부터 줌). Job Object 안에서 창 없이(S0의 `Leash`), Siren의 Spotify 로그인이 있을 때 앱과 같이 켜고 로그아웃하면 끔.
6. **조종**: 재생·멈춤·다음·이전·탐색·상태 묻기는 소켓으로. 목록 보내기, 셔플, 반복은 코어가 하던 Web API 그대로(기기 id만 Soloist 것).
7. **상태**: `playback_state`, `track_changed`, `playback_changed`, `position_sync`, `queue_changed`를 `SdkState`로(순수 함수, 문서의 JSON 예시와 S0의 가짜 Soloist로 테스트). 위치는 `position_ms + (지금 - timestamp_ms) × speed`. 커버는 `size` 이름을 너비로(small 64, default 300, large 640, xlarge 1000). `next`는 `queue_changed.upcoming`의 앞 두 곡. 이 기기가 활성 기기가 아니게 되면(`is_active` 거짓) `onNoState`.
8. **음량과 페이드**: `setLevel`, `fade`, `restoreVolume`, `switchTrack`, `togglePlay`의 부드러운 멈춤은 Windows 프로그램별 음량으로(S0의 `fade_programs`를 "지금 값에서 목표까지"로 넓힘). Soloist의 음량은 100에 둠. Windows가 프로그램별 음량을 기억하므로 켤 때마다 Siren의 음량으로 되돌림. 소리를 읽지는 않음.
9. **음질**: §6.4. `ui/`에서는 Soloist로 재생 중일 때만 그 값이 `AAC 256`을 이기고, `Siren PC Hi-Fi`를 폰이 리모컨으로 볼 때는 모름. 폰의 지금 동작이 그대로임을 테스트로 묶음.
10. **설정 화면**(설정 > 소리 > "Spotify 무손실 재생", 세 언어): 켜기/끄기, 상태 한 줄(준비됨, 켜는 중, 페어링 필요, 계정이 다름, 만료됨, 꺼짐과 이유), Soloist 버전과 남은 날, 지금 온 음질, 단계(키 페이지 열기와 키 넣기, 내려받기 페이지 열기와 zip 고르기, 기기 고르기 안내, **"휴대폰 Spotify 앱 → 기기 → Siren PC Hi-Fi 옆 `>` → 오디오 품질 → 무손실, 다음 곡부터"** 안내), 다시 페어링, 모두 지우기. 무손실이 아닌 음질이 오면 그 안내를 다시 보여 줌. Soloist가 Spotify에 직접 접속하고 오류 보고를 보낸다는 한 줄.
11. **안 될 때**: §6.6 그대로. 준비 20초, 다시 띄우기 2·10·30초 세 번, 종료 코드 10이면 "새 파일 필요". 어느 경우든 재생은 웹 플레이어로 이어지고 음질 줄이 실제 값을 보임.
12. **만료**: 남은 날이 14일 아래면 설정 화면과 앱 안 알림 한 번(하루 한 번까지). 새 zip을 고르면 쉬는 동안 바꾸고 다시 켬. Siren이 스스로 내려받지는 않음(§9의 질문).
13. **S0의 확인 화면**: 없앰. 그 코드(zip, 서명, `Leash`, 소켓, 줄 읽기, 가리기)는 실제 기능이 쓰고, 쓰지 않게 된 것은 지움. 지운 테스트가 있으면 목록을 보고.
14. **자가 진단**: 상태, Soloist 버전, 남은 날, 마지막 음질 등급만. CI에는 Soloist가 없으므로 꺼진 상태로 통과.

**지킬 것**: §2.4와 §7.1의 "지킬 것" 전부(파일을 저장소·CI·zip에 넣지 않음, 키는 `setup-api-key`의 표준 입력으로 한 번만 넘기고 저장·기록하지 않음, 소켓은 `127.0.0.1:0`만, Soloist의 출력은 읽고 버림, 문서에 없는 `prefs`나 내부 서비스에 쓰지 않음, Defender를 끄라고 하지 않음, 새 라이브러리 없음). 커밋 전에 CLAUDE.md "하지 않는 것"에 Soloist 규칙을 올림.

**테스트**: 가짜 Soloist로 `SpotifySoloist`의 상태 변환, 준비와 실패와 다시 띄우기, 기기 바꾸는 때, 키가 어디에도 남지 않음, `Quality.of`의 세 경우(웹, Soloist, 폰 리모컨). `SpotifyPlayback`의 기존 테스트는 그대로 통과.

**[실기기] (로갈리, S1 첫 빌드)**: 곡이 Soloist로 나고 음질 줄이 "FLAC 24bit/44.1kHz", 목록이 끝에서 멈추고 다음 소스로 넘어감, 건너뛸 때 페이드, 멈춤과 이어 듣기, 잠자기 뒤, 작업 관리자에서 soloist.exe를 끝냈을 때 돌아오거나 웹 플레이어로 이어짐, 설정을 끄면 웹 플레이어로, 폰의 Siren에서 `Siren PC Hi-Fi`로 보내기, S0의 키와 페어링과 음질 설정을 이어받았는지.

### 7.4 S1이 사용자에게 바꾸는 것

- **켜지 않으면 아무것도 달라지지 않음.** 지금처럼 웹 플레이어(AAC 256)로 재생.
- **처음 한 번**: 설정에서 켬. 로갈리는 S0 때 넣은 파일, 키, 페어링을 이어받으므로 다시 할 일이 없을 수 있음("모두 지우기"를 눌렀다면 키 붙여 넣기, zip 고르기, Spotify 앱에서 기기 고르기를 다시). 그리고 휴대폰 Spotify 앱에서 `Siren PC Hi-Fi`의 오디오 품질을 무손실로 한 번.
- **키**: 사람마다 자기 것(Premium 계정으로 Spotify 개발자 사이트에서 만듦). 친구도 각자 만들어야 함. Siren은 키를 보관하지 않고 Soloist에 한 번 넘기기만 함.
- **90일마다**: Soloist 파일은 만든 날부터 90일 뒤에 멈춤(지금 받은 것은 2027-03-23까지). Siren이 14일 전부터 알리고, 내려받기 페이지에서 새 zip을 받아 고르면 됨(2분). 놓치면 그동안 웹 플레이어로 재생됨.
- **얻는 것**: Spotify 무손실(로갈리에서 FLAC 24비트/44.1kHz), 음질 줄에 실제로 온 값, 더 정확한 재생 위치.
- **웹 플레이어로 돌아가는 때**: 기능을 끔, 파일이나 키가 없음, 20초 안에 준비가 안 됨, 세 번 다시 띄워도 죽음, 만료됨, Spotify가 로그아웃시킴, Siren의 Spotify 계정과 Soloist에 연결한 계정이 다름. 음질 줄이 그때그때 실제 값을 보여 줌.
- **그대로인 것**: 대기열, 가사, 섞인 재생, 통합 모드, 폰에서 PC로 보내기. Spotify 기기 목록에는 `Siren PC Hi-Fi`가 하나 더 보임.
- **알아 둘 것**: Soloist는 Spotify가 만든 프로그램이라 Spotify에 직접 접속하고 오류 보고를 보냄(끌 수 없음). 처음 켤 때 Windows 방화벽 창이 한 번 뜸.

### 7.5 S1을 만든 결과와 검토 (12-24 02:27 KST)

코드: `claude/project-thread-9ietl9` @ `d9f36b31`(PC 0.7.1 `8949f13c` 위. 커밋 `1e708088` 규칙, `c858e3cf` 음질 규칙, `5e3d465e` 본체). 빌드와 전달은 "Try the first PC test app" 스레드. 이 문서의 사본(`33304f0`)이 그 브랜치에도 있음. 고치는 곳은 여전히 이 브랜치(`claude/project-thread-hjonvn`).

**규칙을 코드에서 확인함(읽어서 확인, 돌려 본 것 아님)**
- Soloist 파일: 저장소와 CI 워크플로에 없음. 내려받는 코드 없음. 사용자가 고른 zip만 풀고(`SoloistZip.unpack`), 서명 코드 0에 서명자가 "Spotify…"일 때만 씀(`SoloistFiles.look`. 폐기 확인은 네트워크 없이, `WTD_REVOKE_NONE`).
- 키: 글자 칸은 가려짐(`secret = true`), 넣은 뒤 칸과 되돌리기 기록을 비움. `setup-api-key --data-dir …`의 표준 입력으로 한 번 넘기고 바이트를 0으로 덮음. 키를 넘길 때 Soloist가 쓴 글은 담지 않음. `--api-key` 없음. 자가 진단과 상태 복사에는 단계·오류 번호·버전·남은 날·음질 단어만.
- 소켓: `--ws 127.0.0.1:0`, `ws.port` 파일에서 포트를 읽어 `ws://127.0.0.1:포트/`로만, 시스템 프록시를 거치지 않음.
- 명령줄: `-n "Siren PC Hi-Fi" --ws 127.0.0.1:0 --data-dir … --cache-dir … --cache-size 1024 --initial-volume 100`, 연결할 때 `--pair`. `--verbose`, `--exclusive`, `--integrator-name`, `--volume-passthrough` 없음(`--volume-normalization off`나 `normal`은 2027-01-02부터 줌).
- 소켓 명령은 `play`, `pause`, `skip_next`, `skip_prev`, `seek`, `get_state`뿐. 곡 고르기와 셔플·반복은 Web API.
- Soloist가 쓰는 글은 읽고 버림(`Program.drop`). 문서에 없는 `prefs`나 내부 서비스에 쓰는 코드 없음.
- 화면 글: 키 페이지에서 "Spotify 약관을 읽고 동의한 뒤", "보안 기능은 끄지 말고", 무손실은 휴대폰 Spotify 앱의 오디오 품질에서 고른다는 안내가 들어 있음.
- CLAUDE.md "하지 않는 것"에 Soloist 규칙 여섯 줄이 올라감.
- 지운 S0 테스트는 목록이 그 브랜치의 PROGRESS에 있고, zip·버전·오류 번호 테스트는 `SoloistRulesTest`로 옮겨 남음.

**지시서와 달라진 것 여섯 가지와 판단(모두 받아들임)**

| 달라진 것 | 판단 |
|---|---|
| Spotify 서명이 없는 zip은 표시만 하지 않고 거부 | 받아들임. 더 안전함. Spotify가 서명 없이 내는 날이 오면 그때 다시 봄 |
| 곡 도중에 Soloist가 꺼지면 2초 뒤 한 번 다시 켜서 그 자리에서 이어 감. 그것도 안 되면 웹 플레이어가 그 곡을 이어받고, 10초·30초 재시도는 뒤에서 | 받아들임. 둘 다 이 PC의 플레이어라서 "기기 사이로 재생을 옮기지 않는다"는 규칙과 부딪치지 않음. 웹 플레이어로 넘어간 뒤 Soloist가 돌아와도 재생 중에는 바꾸지 않음(지시서대로) |
| 스위치를 곡 도중에 끄면 잠깐 끊긴 뒤 웹 플레이어가 이어 감 | 받아들임. 사용자가 직접 끈 것 |
| `soloist-probe`를 스위치를 처음 켤 때가 아니라 앱을 처음 켤 때 `soloist`로 옮김 | 받아들임. S0 화면이 없어져 옛 폴더를 쓸 곳이 없음. **프로그램 경로가 바뀌므로 Windows 방화벽 창이 한 번 더 뜰 수 있음**(확인 목록에 넣을 것) |
| 웹 플레이어로 듣는 중에 폰에서 `Siren PC Hi-Fi`로 보내면 바로 Soloist로 바뀜 | 받아들임. 사용자가 고른 것이고, Spotify가 이미 그 기기로 소리를 옮긴 뒤임 |
| 이름이 같은 PC가 둘이면 지난번 기기 번호로만 가름. 번호가 없으면 "다른 계정" 안내 | S1에서는 받아들임(사용자의 PC는 하나). 안내 글이 사실과 다르므로 PC가 둘이 되는 때에 고칠 것으로 남김: 기기 이름에 PC 이름을 붙이는 길(이름을 정할 때 같이 물음, §9의 6) |

**이 검토가 놓친 것(12-24에 드러남)**: `found()`가 기기 id를 `SpotifyPc.isDevice`(글자와 숫자만)로 거르는 것을 읽고도 "Soloist의 id도 그럴 것"이라고 근거 없이 넘어감. S0 보고서의 ⑤에서 기기는 찾았는데 재생 칸이 비어 있던 것이 같은 규칙 때문이었을 수 있다는 것을 그때 맞춰 보지 않았음. 결과는 §7.6.

**읽다가 본 것(막을 일은 아님, S2 때 같이 봄)**
- 서명자 확인이 "Spotify"로 시작하는지만 봄(S0에서 본 값은 "Spotify AB"). Windows가 인정한 서명이어야 하므로 지금은 충분함.
- Spotify 앱에서 `Siren PC Hi-Fi`의 음량을 움직이면 Soloist 자신의 음량이 바뀌는데 Siren은 따라가지 않음(Siren의 음량은 Windows의 프로그램별 음량). 소리가 작게 남으면 이것부터 봄.
- `ui/`의 `Quality.ofSpotify`는 바꿀 수 있는 전역 값. 폰은 건드리지 않아 전과 같음(`PlayerStateTest`).

**로갈리에서 볼 것**(그 브랜치 PROGRESS 맨 위의 [실기기] 9개. 결과가 오기 전에는 끝난 것으로 치지 않음): 켜면 S0 때 넣은 것 그대로 준비됨 / 곡이 나고 음질 줄이 FLAC(기기 이름이 바뀌어 휴대폰에서 무손실을 다시 골라야 할 수 있음) / 목록 끝에서 멈춤 / 건너뛰기·멈춤의 페이드 / 멈춤·이어 듣기·자리 옮기기 / 잠자기 뒤 / `soloist.exe`를 끝냈을 때 / 스위치를 껐을 때 / 폰의 Siren에서 `Siren PC Hi-Fi`로 보내기.

### 7.6 S1 첫 사용 결과와 그 뒤 고친 것 (12-24)

코드 스레드 "Build Spotify lossless into PC app"가 전한 것과 그 브랜치(`claude/project-thread-9ietl9` @ `715b1724`, PC 0.8.2 위)의 코드·PROGRESS를 읽고 적음. S1의 첫 판은 PC 0.7.2~0.8.2에 들어 나갔음.

**사용자가 본 것**(갤럭시 북, PC 0.8.1, 15:06~15:09 KST): "무손실이긴 한데". 소리는 그 노트북에서 무손실로 나는데 화면에는 리모컨 표시와 `Siren PC Hi-Fi`, 스피커 그림이 나오고 음질이 없음. 같은 노트북의 Spotify 앱은 또 다른 기기로 보임. "조금 설정이 난해하네 이거", "된 후에도 난잡해 이거", "일단 앱 기초를 다시 쌓는게 먼저일것 같다".

- **확인된 것**: 진짜 Soloist로, 로갈리가 아닌 두 번째 PC에서도 무손실이 옴. Siren은 그 기기를 리모컨처럼 조종하는 모습이었음. 곡을 Siren에서 골라 보냈는지 Spotify 앱에서 틀었는지는 듣지 못했으므로, "Siren의 재생 요청이 Soloist에 닿는다"(S0에서 못 본 것)는 아직 확인된 것으로 치지 않음.
- **까닭**(코드 스레드의 추정. id 자체를 본 것은 아님): Siren이 Spotify의 기기 목록에서 자기 Soloist를 이름과 id로 찾는데, id를 글자와 숫자로만 된 것만 받았음(웹 플레이어의 id가 페이지 스크립트에 들어가서 둔 규칙을 그대로 씀). 그래서 영영 "목록에 없음"이 되어 남의 기기로 보이고 음질을 몰랐음.
- **고침**(`88007fd0`): 이름이 `Siren PC (PC이름)`이고 종류가 "Computer"(웹 플레이어)가 아니면 id의 모양은 따지지 않음(공백과 제어 문자만 거름. id는 Web API로만 감). 여럿이면 지금 소리 내는 것, 전에 쓰던 것, Spotify가 모른다고 하지 않은 것 순서. `/me/player`가 먼저 이름을 대면 그것으로 바로 앎.
- **이름**: 웹 플레이어와 Soloist가 같은 이름 `Siren PC (PC이름)`. 휴대폰 Spotify 앱의 기기 목록에 이 이름으로 보이고 무손실도 여기서 고름. 기기의 신분은 Soloist의 data 폴더에 있어 무손실 선택이 이어질 것으로 보지만 **확인 전**. §9의 6(이름)은 이것으로 닫음: 사용자가 이름을 말로 고른 것은 아니고, "난잡해"라는 말에 코드 스레드가 하나로 합친 것. §7.5 표의 여섯째 줄(이름이 같은 PC 둘)도 이것으로 풀림.
- **이 PC는 하나**(`b748b969`): 이 PC의 Spotify 앱은 출력 메뉴에 따로 나오지 않음. 그 앱이 소리 낼 때는 "이 PC"에 "Spotify 앱 설정에 따름". 휴대폰의 표시는 전과 같음.
- **무손실 쪽은 저절로**: 스위치가 켜져 있고 준비됐으면, 이 PC의 Spotify 앱이 재생을 갖고 있어도 Siren에서 고른 곡과 ▶는 Soloist로 옴. 꺼져 있으면 그 앱에서 이어짐(그 앱이 무손실일 수 있고 웹 플레이어는 AAC 256이라 빼앗지 않음). TV나 휴대폰에서 나는 것은 건드리지 않음. "기기 사이로 재생을 옮기지 않는다"는 규칙과는 같은 PC 안의 일이라 부딪치지 않는다고 봄.
- **출력이 바뀔 때**: Soloist 2.0.0부터 Windows의 기본 출력을 따라감 [문서 "Audio output"]. Siren은 `--audio-device`를 주지 않으므로 그대로. 만들 것 없음. Siren의 출력 메뉴에서 이 PC의 출력 하나를 고르는 것은 내 파일과 YouTube Music에만 듣고, Spotify 곡에도 듣게 하려면 `--audio-device`로 다시 켜야 함(S2의 전용 출력 설정과 같이 정함).
  - **12-27에 만듦**: 사용자가 출력을 고른 때에만 `--audio-device <Endpoint ID>`를 주고, 고르지 않으면 전처럼 주지 않음(Windows의 기본 출력을 따라감). 바꾸면 Soloist를 다시 켬(`SpotifySoloist.anew`). 고른 출력을 열지 못해 켜자마자 끝나면(문서에 없는 동작) 다음에는 그 인수 없이 켜고 화면에 그렇게 씀. 전용 출력(`--exclusive`)은 쓰지 않음.
- **설정 화면**: 지금의 `SoloistPage.kt`는 새 PC 기초가 생기면 `docs/SOLOIST_SCREENS.md`(그 브랜치, 사본 `/mnt/project-files/soloist/`)대로 다시 만들고 지움. 요점: 평소 화면에 "Soloist"라는 말이 없음, 처음 설정은 창 하나에 네 걸음(파일 → 키 → 연결 → 무손실 고르기), 순서는 파일이 먼저. 이 문서 §7.3의 10번(설정 화면)과 §7.4의 `Siren PC Hi-Fi`라는 말은 그것으로 바뀜.

[실기기: 이 고침이 든 첫 PC 빌드, 갤럭시 북. 결과 전에는 끝난 것으로 치지 않음]
- [ ] 무손실로 틀면 음질 줄에 리모컨 표시 없이 "FLAC …", 기기 자리에 "이 PC"
- [ ] 출력 메뉴에 이 PC의 Spotify 앱과 "Siren PC …"가 따로 나오지 않음
- [ ] Spotify 앱에서 틀어 둔 채 Siren에서 곡을 고르면 Siren의 무손실로 옮겨 옴
- [ ] 이름이 바뀐 뒤에도 무손실이 그대로 오는지, 휴대폰에서 한 번 더 골라야 하는지
- [ ] 재생 중에 이어폰을 꽂고 빼거나 블루투스를 켜도 소리가 따라가고 갑자기 커지지 않음
- [ ] (§7.5에서 넘어온 것, 아직 답이 없음) 목록 끝에서 멈춤, 건너뛰기·멈춤의 페이드, 잠자기 뒤, `soloist.exe`를 끝냈을 때, 스위치를 껐을 때

### 7.7 파일을 Siren이 받는 것 (사용자 12-24 17:18 KST 카드 "누르면 Siren이 받기": 아래 ①을 만듦)

**Spotify의 글**(§2.2, §2.3): 금지는 "redistribute … directly"(넣거나 다시 나눠 주기)이고, 다른 사용자에게는 "Link other users to Downloads and updates instead". 시작하기 문서는 리눅스에서 `curl --fail --location -o soloist.tar.gz https://soloist-builds.spotifycdn.com/soloist_release_<arch>.tar.gz`로 받게 함. 주소는 판 번호가 없는 고정 주소이고 로그인 없이 받아짐. Siren이 사용자의 PC에서 그 주소로 받는 것은 Spotify 서버에서 사용자에게 바로 가는 것이라 다시 나눠 주기는 아니지만, 글자 그대로의 안내("페이지로 보내라")와는 다름. 된다는 말도 안 된다는 말도 없고, Spotify 저장소의 같은 질문(#29)에는 답이 없음.

**고른 것**: ① 단추를 누르면 받기. (물은 것: ① 단추를 누르면 받기(추천) ② ①에 더해 만료가 가까우면 묻지 않고 새 판 받기 ③ 지금처럼 사용자가 페이지에서 받아 고르기.) 카드에는 "Spotify 문서에 된다는 말은 없어요"와 "문서 글자는 '페이지로 안내'"를 적어 물었음.

**① 지시서**(`desktop/`만, 새 라이브러리 없음. `java.net.http`)
- 주소는 `https://soloist-builds.spotifycdn.com/soloist_release_windows_x86_64.zip` 하나를 코드에 둠. https만, 호스트는 이것 하나, 다른 호스트로 넘기면 버림, 시스템 프록시 설정은 Windows의 것을 따름.
- 요청에는 계정, 토큰, 키, PC 이름을 넣지 않음. 평범한 GET.
- 크기 상한(지금 zip 검사의 300MiB)을 넘으면 끊음. `soloist\download.part`에 받고, 다 받은 뒤에만 지금의 `SoloistFiles.take()`로 넘김(zip 검사, **Spotify 서명 확인**, `--version`). 통과하지 못하면 지움. 서명 확인 전에는 아무것도 실행하지 않음.
- 받은 zip에 Windows의 "인터넷에서 받음" 표시(`Zone.Identifier`, ZoneId 3)를 브라우저처럼 붙임. Windows와 백신이 평소처럼 보게 하려는 것. Defender를 끄라고 안내하지 않음.
- 사용자가 단추를 누른 때에만 받음. 단추 옆에 "Spotify의 서버에서 받아요"와 내려받기 페이지 링크, 서드파티 고지 링크를 둠. [다른 파일 고르기]는 남김(오프라인, 주소가 바뀐 날).
- 만료 14일 전 알림의 [새로 받기]도 같은 단추. 받은 새 파일은 지금처럼 곡이 멈춘 뒤에 바꿔 넣음.
- 받다가 끊기면 이유 한마디와 [다시 시도], 그리고 페이지에서 직접 받는 길.
- CLAUDE.md "하지 않는 것"의 Soloist 줄 "Siren이 내려받지도 않습니다"를 사용자의 결정과 날짜를 적어 고침: "사용자가 단추를 누를 때만, Spotify의 그 주소 하나에서".
- 테스트: 다른 호스트로 넘기는 답, http, 너무 큰 답, 서명 없는 zip, 중간에 끊김, 요청에 헤더 외의 것이 없음. CI는 진짜 주소로 받지 않음(가짜 서버).
- ②(묻지 않고 받기)는 고르지 않았으므로 만들지 않음. 사용자가 누르지 않은 때에 받는 코드는 두지 않음.

**만든 결과와 검토(12-24 17:50 KST, 읽어서 확인, 돌려 본 것 아님)**: `claude/project-thread-9ietl9` @ `23901fbe`(`SoloistFetch.kt`, `SoloistFiles.fetch/takeFetched`, `SpotifySoloist.fetch/stopFetching`). 아직 PC 빌드에 없고, Spotify의 진짜 주소로는 한 번도 받아 보지 않음(첫 진짜 받기는 사용자의 것).
- 지시서대로인 것: 주소 하나, https만, 넘기는 답은 같은 호스트·같은 포트·https일 때만 네 번까지 따라감, 헤더를 보태지 않은 GET, 크기 상한(서버가 말한 크기와 실제로 온 크기 둘 다), `download.part`에 받고 다 온 뒤에만 `take()`로, 서명 확인이 `--version` 실행보다 먼저, 받은 zip과 푼 프로그램에 `Zone.Identifier`(ZoneId 3), `fetch()`를 부르는 곳은 설정 화면의 단추 하나, 만료 알림은 스스로 받지 않음, CLAUDE.md 줄 고침, 세 언어 글, 가짜 서버 테스트 7개.
- **지시서와 다른 것 하나, 받아들임**: "시스템 프록시를 따름"은 하지 않음. 자바에서는 프로그램 전체에 한 번 정하는 설정이라 YouTube Music 요청(CLAUDE.md가 프록시 없이 하라고 한 것)까지 바뀜. Siren PC의 다른 요청도 모두 바로 나감. 프록시가 있어야 하는 PC에서는 단추가 "서버에 연결하지 못했어요"라고 하고, 브라우저로 받아 [다른 파일 고르기]가 남음.
- 보탠 것: 끊기거나 거부된 파일은 디스크에 남지 않고 앱이 꺼지며 남긴 것은 다음에 켤 때 지움. 상태 복사에 마지막 실패의 단어(주소 없음).
- **보탠 것(12-24 17:55 KST, `7ea02e0b`, 읽어서 확인)**: 고른 zip은 안의 프로그램 파일(`MZ`로 시작하는 것, 읽을 수 없는 파일도 프로그램으로 침) 모두가 Spotify 서명이어야 받고, 아니면 아무것도 실행하기 전에 거부(§5.3의 빈틈). 받은 zip은 전처럼 `soloist.exe`만. 상태 복사에 "program files N, not signed by Spotify M"(이름 없이, 거부된 zip도). 테스트: 끼워 넣은 DLL, 깊은 폴더의 `.txt` 이름을 한 것, 그냥 글 파일, Spotify가 서명한 라이브러리.
- **하지 않는 것, 받아들임**: 0.8.3까지의 빌드로 이미 골라 넣은 파일은 다시 보지 않고 그대로 씀. 사용자의 파일은 Spotify 페이지에서 받은 것이고, 진짜 zip의 안을 모르는 채로 다시 검사하면 잘 되던 것이 막힐 수 있음. 그 파일의 수는 상태 복사에 나오므로, 진짜 PC의 상태 복사에서 "not signed by Spotify 0"을 본 뒤에 켤 때마다 다시 보는 것을 넣을지 정함.

[실기기: 이 코드가 든 첫 PC 빌드] 단추로 받아짐(진행 표시, 끝나면 버전과 남은 날) / 받는 중에 "그만 받기" / 받은 파일로 무손실 재생이 그대로 됨 / Windows나 백신이 막지 않음.

## 8. 안드로이드와 워치

- Spotify가 내놓는 것은 Linux(ARMv7, AArch64, x86_64, PipeWire나 PulseAudio), Apple Silicon Mac(macOS 13+), x86_64 Windows뿐 [문서]. Android, iOS, Wear OS는 없음. Android 빌드를 묻는 이슈(#20)에 Spotify의 답이 없음.
- 다른 사람들이 64비트 폰에서 돌리는 방법은 Linux용 ARM64 파일을 루트 권한의 Linux 환경 안에서 돌리는 것. 되는 것과 허락된 것은 다름: Spotify가 지원하지 않는 환경이고, 앱에 그 파일을 넣으면 재배포 금지에 걸림. **Siren 폰·워치에는 넣지 않음.**
- 폰이 얻는 것: PC의 Soloist가 Connect 목록에 `Siren PC`로 뜨므로 폰의 Siren이 지금처럼 리모컨이 되고, 링크의 `q`로 PC가 실제로 받은 음질이 폰 화면에 보임.

## 9. 질문

한 번에 하나씩.

1. ~~로갈리 확인(S0)부터 시작할지~~ → **시작**(사용자 12-23 15:37 KST).
1-1. ~~S1을 만들기 시작할지~~ → **만들기 시작**(사용자 12-24 00:00 KST).
2. ~~Soloist 파일을 Siren이 Spotify 서버에서 받게 할지~~ → **누르면 Siren이 받기**(사용자 12-24 17:18 KST 카드). 만들 것은 §7.7의 ①. 직접 받은 zip을 고르는 길도 남김.
3. ~~`prefs`를 써 넣는 방법을 쓸지~~ → 물을 것 없음. Soloist가 그 값을 더는 읽지 않음(§3).
4. §7.6의 확인이 끝난 뒤: 출력 메뉴의 "Spotify 앱으로 재생" 줄(PC3b)을 따로 만들지 않기로 할지(§6.7. 이 PC의 Spotify 앱은 이미 "이 PC"로 다뤄짐).
5. ~~S1 전~~ S2 전: `--integrator-name`으로 "Siren"이라는 이름을 Spotify에 알릴지(선택 사항. S1은 알리지 않음).
6. ~~기기 이름 `Siren PC Hi-Fi`(가칭)를 그대로 둘지~~ → 물을 것 없어짐. 12-24에 코드가 `Siren PC (PC이름)` 하나로 바뀜(§7.6).

## 10. 출처

12-23에 읽음.

- `https://github.com/spotify/soloist` (README 원문, 이슈 #3 #5 #6 #12 #20 #26 #29 #30 #31 #34 #50 #54는 요약으로)
- `https://developer.spotify.com/terms`, `https://developer.spotify.com/policy` (원문)
- `https://developer.spotify.com/personal/documentation/soloist`와 그 아래 `concepts/{overview,authentication,audio-output}`, `tutorials/getting-started`, `howtos/basic-integration`, `features`, `reference/{command-line,websocket-api,soloist-ctl,downloads-and-updates,changelog}` (원문)
- `https://developer.spotify.com/blog/2026-08-13-introducing-spotify-soloist`, `…/blog/2026-12-08-updates-to-spotify-for-developers`, `https://developer.spotify.com/personal` (원문)
- 음질 저장 위치가 바뀐 것: `https://github.com/spotify/soloist/issues/3`(12-21까지의 글), `https://github.com/crmne/spotifast/issues/1630`, `https://github.com/LargeModGames/spotatui/pull/1349`(요약으로 읽음), Spotify 도움말 "Lossless audio quality"(검색 발췌)
- `https://github.com/crmne/spotifast` (MIT): `docs/_reference/soloist.md`, `src/soloist/{mod,install,protocol,quality}.rs`. 방식만 참고, 코드는 가져오지 않음
- `https://github.com/stiefenm/spoton` (MIT) README, `https://github.com/Parachord/parachord/issues/1765`, `https://pypi.org/project/spotify-soloist-client/`, Music Assistant의 PR(`music-assistant/server` #5810, `music-assistant.io` #1198)
