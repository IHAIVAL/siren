# Soloist, Siren 링크, Web API의 역할 나누기: 조사와 단계

2026-12-27, 스레드 "Divide work between Soloist and Web API". 코드는 쓰지 않고 읽기만 했습니다. 기준은 폰 줄 `claude/project-thread-4ap90z` @ `cc027224a`, PC 줄 `claude/project-thread-h2ucww` @ `25739b554`입니다. Spotify 재생 규칙(`core/siren-play/src/spotify.rs`)과 링크(`core/siren-link`)는 두 줄이 같은 파일이라 아래는 폰과 PC 모두에 맞습니다. Soloist의 소켓은 Spotify의 문서(WebSocket API, 12-27에 다시 읽음)로 확인했습니다.

사용자(12-27 19:30 KST): "솔로이스트랑 웹api가 서로 침범하는 영역은?", 19:33 "아니 걍 효율적 배치땜에."

요청 수는 모두 **코드로 센 값**이고 기기에서 잰 값이 아닙니다. Web API의 하루 한도는 개발자 계정 하나가 나눠 씁니다(`docs/API_MIN_PLAN.md`).

## 1. 한눈에

- 이 기기가 스스로 재생할 때(웹 플레이어든 Soloist든)는 이미 잘 나뉘어 있습니다. ⏯ ⏭ ⏮ 탐색과 지금 곡 상태는 플레이어에 직접 가고, `/me/player`는 묻지 않습니다.
- 낭비는 **다른 Siren이 재생하는 것을 볼 때**에 몰려 있습니다. 그 Siren은 링크로 이미 닿아 있는데도 상태는 `/me/player`로 묻습니다. 곡 하나에 3번, 멈춰 있으면 90초마다, 단추 하나에 1~3번, 음량 막대는 끄는 동안 초당 6번까지입니다.
- Soloist가 직접 할 수 있는데 Web API로 보내는 것이 셋 남아 있습니다: 셔플, 반복, 대기열. Soloist의 기기 id를 찾느라 기기 목록도 시작마다 1~6번 묻습니다.
- 옛 답이 새 상태를 덮을 수 있는 곳이 둘 있습니다(§4). 둘 다 "더 잘 아는 쪽이 있는데 Web API의 답을 그대로 받는" 곳입니다.
- 추천: **아는 쪽이 말한다.** 이 기기의 플레이어 > 링크로 닿는 Siren > Web API 순서로 믿고, Web API는 목록·검색, 재생 시작, 기기 옮기기, 링크가 닿지 않을 때만 씁니다. 단계는 §6의 SW1~SW6입니다.

## 2. 지금 누가 무엇을 하나

"내 플레이어"는 이 기기의 `OneSpotifyDevice`(뒤에 웹 플레이어나 Soloist)입니다.

| 일 | 이 기기가 재생할 때 | 다른 Siren이 재생할 때 | 그 밖의 기기 |
|---|---|---|---|
| ⏯ ⏭ ⏮ 탐색 | 내 플레이어에 직접(`page_toggle` 등, 1876~2017행). Soloist면 소켓 `play` `pause` `skip_next` `skip_prev` `seek` | 링크 `cmd`(spotify)로 그 Siren이 직접 누름(`owner_took`, 987행). 닿지 않으면 Web API | Web API |
| 셔플, 반복 | **Web API**(`/me/player/shuffle`, `/repeat`, 2019~2047행). Soloist도 같음 | 링크, 닿지 않으면 Web API | Web API |
| 셔플·반복 바로잡기 | **Web API**(`fix_shuffle`, `fix_repeat`, 곡마다 각각 2번까지) | 같음 | 같음 |
| 음량 | 기기 자체 | **Web API**(`/me/player/volume`, 끄는 동안 150 ms마다, 2049행) | Web API |
| 재생 시작 | Web API `PUT /me/player/play`(기기 id와 함께) | Web API | Web API |
| 지금 곡, 위치, 재생 중 | 내 플레이어의 말(`page_state`). Soloist는 이름·아티스트·앨범·커버·위치·셔플·반복·음질·다음 곡까지 말함(`SoloistNow`) | **`/me/player`를 물음**(`poll_ms`, 1003행). 링크는 제목·아티스트·재생 중·곡 id·길이·음질을 이미 말함(`Peer`, `Sounds`) | `/me/player` |
| 대기열 | 목록에서 계산, 내 플레이어의 다음 2곡. 셔플을 켤 때·대기열을 열 때 `/me/player/queue`(`UpNext`) | `/me/player/queue` | 같음 |
| 기기 목록 | 출력 메뉴를 열 때 `/me/player/devices` | 같음 | 같음 |
| 내 기기 id | 웹 플레이어는 스스로 말함. **Soloist는 말하지 않아 `/me/player/devices`에서 이름으로 찾음**(`SpotifySoloist.find`, 0.5·1·2·4·8초 뒤 다시, 못 찾으면 1~10분마다) | | |
| 세션 가져오기 | 아무 데도 재생이 없을 때 `GET /me/player` 뒤 `PUT /me/player`(`page_ready`) | | |
| 목록, 검색 | 숨은 웹 페이지 먼저, 다음에 Web API(`SpotifyOpen`, `SpotifyBrowse`). Soloist와 겹치지 않음 | | |
| 무손실 설정, 키, 로그인 | 겹치지 않음 | | |

링크의 리모컨(출력 목록에서 Siren 줄을 골라 넘긴 뒤)은 상태도 단추도 모두 링크로 가고 Web API를 쓰지 않습니다. 위 표의 가운데 칸은 넘기지 않고 Spotify Connect로 본 경우입니다.

## 3. 두 번 묻는 곳, 알면서 묻는 곳

1. **다른 Siren의 곡이 바뀔 때 두 번.** 화면의 주기 확인이 곡 끝 1.5초 뒤에 묻고(`poll_ms`), 링크가 "저쪽 재생이 바뀌었다"를 듣고 1.5초 뒤에 또 묻습니다(`Due::AskMoved`, `link.rs` 788행, 4초 규칙을 무시하는 강제 요청). 거의 같은 때입니다.
2. **주기 확인.** 재생 중에는 90초를 넘기지 않게 물어 3분 반짜리 곡에 3번, 한 시간에 약 50번입니다. 멈춰 있으면 90초마다, 한 시간에 40번입니다. 그 Siren은 링크로 바뀔 때마다 말하고 있습니다.
3. **단추 뒤 확인.** 링크로 보낸 ⏯와 탐색도 1.2초 뒤 `/me/player`를 묻고, 답이 옛것이면 2번 더 묻습니다(`await_there`가 `owner_took`보다 먼저, 1896행). ⏭ ⏮는 1.5초 뒤 1~2번입니다.
4. **링크의 "바뀌었다"는 이 기기가 스스로 재생 중이어도 묻습니다.** 조건이 "리모컨이 아니고 Spotify 곡이 보인다"뿐입니다. 멈춘 Spotify 곡을 띄워 둔 태블릿은 PC의 곡이 바뀔 때마다 한 번씩 묻습니다.
5. **음량.** 다른 Siren의 음량 막대를 3초 끌면 Web API 요청이 20번쯤 나갑니다. 링크에는 음량 단추가 없습니다.
6. **반복 단추를 링크로 받은 쪽.** 원하는 상태까지 1~2번 누르는데(`spotify_pressed`), 누를 때마다 그 기기가 Web API로 반복을 보냅니다. Soloist는 소켓 `set_repeat_context` `set_repeat_track`으로 바로 할 수 있습니다.
7. **Soloist의 기기 id.** 켤 때마다, 폰에서는 쉬다 깰 때마다 기기 목록을 1~6번 묻습니다. 지난번 id는 이미 보관합니다(`lastId`).
8. **대기열.** Soloist는 다음 10곡을 스스로 말하고 `get_queue`로 전부 줍니다. 지금은 앞의 2곡만 쓰고 나머지는 `/me/player/queue`로 묻습니다.

## 4. 옛 답이 새 상태를 덮을 수 있는 곳

1. **내 플레이어가 재생 중인데 온 `/me/player`의 답.** `answer`(1156행)는 "마지막 명령보다 먼저 물은 답"과 "방금 넘긴 곡"만 거릅니다. 답이 이 기기의 플레이어를 가리켜도 곡·재생 중·위치·셔플을 그대로 받습니다. Soloist가 다음 곡으로 넘어간 직후에 3의 4번 같은 요청이 옛 곡을 답하면 화면이 옛 곡으로 돌아가고, Soloist는 바뀔 때만 말하므로 다음 말이 올 때까지 그대로일 수 있습니다. 코드로 읽은 것이고 기기에서 본 적은 없습니다.
2. **다른 Siren의 곡이 스스로 넘어간 직후.** 1.5초 뒤 물었을 때 Spotify가 아직 옛 곡을 말하면 그대로 받고, 다음 확인(최대 90초)까지 옛 곡입니다. 링크는 새 곡의 id를 이미 말했습니다. 지금의 4초 보호(LC2)는 이 기기에서 누른 단추 뒤에만 있습니다.

## 5. 추천하는 배치

| 일 | 맡는 쪽 |
|---|---|
| 이 기기의 재생 조작과 상태 전부(셔플, 반복, 대기열 포함) | 내 플레이어. Soloist면 소켓 |
| 다른 Siren의 조작(음량 포함)과 상태 | 링크. 닿지 않을 때만 Web API |
| 재생 시작, 기기 옮기기, 기기 목록 | Web API(지금대로) |
| 목록, 검색, 보관함 | 숨은 웹 페이지와 Web API(지금대로) |
| Siren이 아닌 기기 | Web API(지금대로) |

재생 시작을 소켓 `play`로 옮기는 것은 추천하지 않습니다. 소켓은 URI 하나만 받아 "이 재생목록의 이 곡부터", "이 위치부터", 곡 여러 개를 말할 수 없고, 재생 시작은 누를 때 한 번뿐이라 아낄 것도 적습니다.

**아끼는 것**(다른 Siren을 화면에 띄워 둔 기기 하나, 코드로 센 값): 재생 중 한 시간에 약 65번 → 약 17번(곡이 바뀔 때 한 번), 멈춤 중 40번 → 0, 단추마다 1~3번 → 0, 음량 끌기 20번쯤 → 0. Soloist를 쓰는 기기는 시작마다 기기 목록 1~6번 → 0~1번, 셔플·반복과 그 바로잡기 → 0.

**위험**: 링크가 조용히 끊겼는데 닿는다고 믿으면 화면이 멈춘 채 남습니다. 링크의 말이 25초(`QUIET_MS`) 없으면 Web API로 돌아가게 해서 막습니다. Soloist의 소켓이 거절하면 그 명령만 Web API로 한 번 보냅니다. 두 길이 섞이는 순간(링크가 막 끊길 때)의 순서는 테스트로 고정합니다.

## 6. 단계 (작은 것부터, 각각 따로 합칠 수 있음)

진행 중인 일과 겹치지 않게: `/me/player`를 묻는 방식 자체(언어, `SpotifyMapping.fromPlayer`)는 "Show song names in Korean everywhere"가, PC의 Connect 이름과 기기 목록 줄은 "Merge duplicate rows in device list"가 고치고 있습니다. 아래 단계는 **언제 묻는가**만 바꾸고 그 두 곳은 건드리지 않습니다.

### SW1. 내 플레이어가 말하는 동안 Web API의 답이 덮지 못하게 (§4의 1, §3의 4)

- `core/siren-play/src/spotify.rs` `answer`: 답의 기기가 이 기기의 플레이어이고, 그 플레이어가 재생 중이며 마지막 말(`page_at`)이 10초 안이면 곡·재생 중·위치·셔플을 받지 않습니다(자취는 "ignored (own player knows)"). 답이 **다른 기기**를 가리키면 지금대로 받습니다(재생이 옮겨 간 것).
- `core/siren-link/src/link.rs` `Due::AskMoved`: 이 기기의 플레이어가 재생 중이면 묻지 않습니다.
- 테스트: 내 플레이어가 새 곡을 말한 뒤 옛 곡을 가리키는 답이 와도 화면이 새 곡. 다른 기기를 가리키는 답은 받음. 다른 Siren의 곡이 바뀌어도 재생 중인 기기는 요청 0.
- 위험: 낮음. 플레이어가 죽어 말이 없으면 10초 뒤부터 답을 다시 받습니다.

### SW2. Soloist의 셔플과 반복을 소켓으로 (§3의 6)

- 코어의 셸에 `page_shuffle(on) -> bool`, `page_repeat(mode) -> bool`을 더합니다(false: 못 함, Web API로). `toggle_shuffle`, `send_repeat`, `fix_shuffle`, `fix_repeat`이 내 플레이어가 재생 중일 때 먼저 그것을 부릅니다.
- `SpotifySoloist`: `set_shuffle {enabled}`, 반복은 문서의 순서대로 두 명령(끔: track false → context false, 전체: track false → context true, 한 곡: context false → track true). `available_actions`에 `shuffle`·`set_repeat`이 없으면 false. 웹 플레이어(`SpotifyWebDevice`, `SpotifyPc`)는 늘 false(Web Playback SDK에 없음).
- 거절(`SoloistControls.refused`)이면 그 명령만 Web API로 한 번.
- 테스트: Soloist가 재생 중일 때 셔플·반복에 Web API 요청 0, 웹 플레이어일 때는 지금과 같음, 거절 뒤 Web API로 한 번.
- [실기기] PC 무손실 재생 중 셔플과 반복 세 가지가 PC 창에서도, 폰에서 눌러도 되는지.

### SW3. 다른 Siren의 상태를 링크로 (§3의 1~3, §4의 2). 가장 많이 아낌

- `Sounds`(`wire.rs`)에 `pos`(지금 위치 ms), `shuffle`, `repeat`을 더합니다(옛 버전은 모르는 값을 지나침). 탐색과 셔플·반복이 바뀔 때도 `here`를 다시 말합니다(지금의 250 ms 묶음 그대로). 위치는 받는 쪽이 받은 때로 찍습니다.
- 받는 쪽 코어에 `Spotify::told_by_owner(device, song, playing, pos, shuffle, repeat)`: 화면의 곡과 같은 곡이면 재생 중·위치·셔플·반복을 그것으로 놓습니다. 다른 곡이면 `/me/player`를 한 번 묻고(곡의 이름·커버·목록을 얻는 유일한 요청), 그 답이 링크가 말한 곡이 아니면 "아직"으로 보고 1.5초 뒤 한 번 더 묻습니다.
- 링크가 그 기기의 말을 25초 안에 들었으면 `poll_ms`는 0(주기 확인 없음), `await_there`·⏭ 뒤의 확인도 하지 않습니다. 25초가 지나면 지금의 규칙 전부로 돌아갑니다.
- `Due::AskMoved`는 위의 "다른 곡이면 한 번"과 하나로 합칩니다(두 번 묻지 않게).
- 테스트(링크의 두 기기 테스트 `core/siren-link/tests/link.rs` 식): 곡 하나에 `/me/player` 1번, 멈춤·탐색·셔플에 0번, 링크가 끊기면 25초 뒤 주기 확인이 돌아옴, 옛 곡을 가리키는 답은 버려짐, 옛 버전의 `here`(새 값 없음)에는 지금과 같음.
- [실기기] PC가 무손실로 재생 중일 때 폰 화면: PC 창에서 멈춤·탐색·다음을 누르면 폰이 1초 안에 따라오는지, 폰의 Wi-Fi를 끄면(다른 망) 예전처럼 따라오는지.
- 위험: 중간. 기기 둘이 모두 새 빌드여야 아낍니다(한쪽만이면 지금과 같음).

### SW4. 다른 Siren의 음량을 링크로 (§3의 5)

- 링크 `cmd` `volume`(spotify, `arg` 0~100). 받는 쪽: Soloist면 소켓 `set_volume`, 웹 플레이어면 그 플레이어의 음량. 자기 음량은 SW3의 `Sounds`에 `vol`로 말합니다.
- 닿지 않을 때의 Web API는 끄는 동안 150 ms → 500 ms, 놓을 때는 늘 보냄.
- [실기기] 폰의 음량 막대로 PC(무손실, 일반 둘 다)의 소리가 바뀌는지.
- 열린 질문(사용자에게 하나): PC의 Soloist를 `--volume-passthrough`로 돌려 Spotify의 음량이 Siren의 음량 막대가 되게 할지. 폰은 이미 그렇게 합니다. 이 단계는 그것 없이도 됩니다.

### SW5. Soloist의 대기열 (§3의 8)

- `SoloistNow.next`를 10곡까지 두고, 대기열을 열 때·셔플을 켤 때 `get_queue`를 보냅니다. 받은 항목 모두에 이름이 있으면 그것을 `UpNext`에 놓고 `/me/player/queue`를 묻지 않습니다. 이름 없는 항목이 있으면 지금대로 묻습니다(이름을 따로 물으면 요청이 더 듦).
- 위험: Soloist가 대기열 항목에 이름을 얼마나 채우는지 모릅니다(문서: "when known"). 기기에서 `get_queue`의 답을 한 번 본 뒤에 합칩니다. 상태 복사에 "대기열 n곡, 이름 있는 것 m곡" 한 줄을 먼저 넣는 것이 첫 걸음입니다.

### SW6. Soloist의 기기 id를 목록 없이 (§3의 7). 마지막, 선택

- 로그인된 Soloist가 뜨면 보관한 `lastId`로 바로 준비됨으로 두고, 첫 `/me/player`의 답이나 재생 요청의 404가 틀렸다고 할 때만 지금의 찾기를 합니다. 세션 가져오기(`page_ready`의 `PUT /me/player`)는 Soloist면 소켓 `activate`로.
- 위험: 높음. 12-24에 Siren이 자기 Soloist를 남의 기기로 본 일이 이 id 규칙에서 났습니다. Soloist의 id가 다시 켜도, 다시 짝지어도 같은지를 기기 리포트(`looked`, `lastId`가 바뀐 횟수)로 먼저 확인합니다. 확인 전에는 하지 않습니다.

순서: SW1 → SW2 → SW3 → SW4. SW5와 SW6은 기기에서 본 값이 있어야 합니다. SW1~SW4는 코어와 공유 파일을 고치므로 폰과 PC가 같은 빌드를 받아야 하고, 폰 줄에 먼저 넣어 PC 줄로 합칩니다.

## 7. 지키는 것

- Soloist: 키는 보관하지 않고, 파일은 나눠 주지 않으며, 문서에 있는 소켓 명령만 씁니다(§2의 명령은 모두 문서에 있음). Spotify의 문서에 없는 내부 서비스는 쓰지 않습니다(무손실 설정은 여전히 Spotify 앱에서).
- 재생은 사용자가 고르지 않으면 다른 기기로 옮기지 않습니다. 링크의 단추는 그 기기의 플레이어가 재생 중일 때만 듣습니다(지금대로).
- 새 라이브러리 없음. 링크의 새 값은 봉인된 말 안에만 갑니다.

## 8. 모르는 것

- Spotify가 Web API의 멈춤·탐색·다음을 Soloist에 전하는지(링크가 닿지 않을 때만 문제). PC의 상태 복사 `others:` 줄이 말해 줍니다.
- Soloist의 대기열 항목에 이름이 얼마나 있는지(SW5), id가 얼마나 그대로인지(SW6).
- 실제 하루 요청 수. 자가 진단의 "API today"로 SW3 앞뒤를 견주면 됩니다.
