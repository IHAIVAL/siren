# PC 무손실(Soloist) 재생 중의 조작: 원인과 수정 지시서

2026-12-26, 스레드 "Fix controls during PC lossless". 코드는 쓰지 않고 읽기와 버리는 시험만 했습니다. 기준은 `claude/project-thread-h2ucww` @ `ef76b0d2`(PC 0.14.0의 줄)입니다. 12-26 23:59 KST에 온 사용자의 답으로 §1, §4, LC1의 6번, LC3의 6번, 순서를 고쳤습니다.

사용자(12-26 22:57 KST): "PC 무손실 켜둔 상태에서는 리모컨 및 가사 눌러서 이동 등이 안되는듯"

## 1. 한눈에

- 태블릿·폰이 무손실로 재생 중인 PC를 조작하는 길은 **Siren 링크가 아니라 Spotify의 Web API 하나뿐**입니다. PC 창의 단추는 Soloist의 소켓으로 바로 가므로 길이 다릅니다.
- 그 Web API 길에서 **Siren의 화면 규칙이 약합니다**(시험으로 확인, §3.2). 일시정지는 1.2초 뒤 한 번만 다시 묻고, 그 답이 아직 옛 상태면 화면이 "재생 중"으로 돌아가 최대 90초 그대로입니다. 탐색(가사 줄 누르기 포함)은 아예 다시 묻지 않습니다.
- PC는 **Soloist가 거절한 명령을 듣지 않습니다**(§3.3). 웹 플레이어에는 있는 "거절된 탐색을 한 번 다시"가 Soloist에는 없고, 화면에도 상태 복사에도 남지 않습니다.
- **사용자의 답(12-26 23:59 KST "ㅇㅇpc에선 됨")**: PC 창에서 직접 누르면 됩니다. 그러니 Soloist는 소켓의 명령을 받고, 끊긴 곳은 태블릿·폰이 Spotify를 거쳐 가는 길입니다(§4).
- **아직 모르는 것**: Spotify가 그 명령을 Soloist에 전하지 않는지, 전하는데 폰 화면만 되돌아가는지입니다. Spotify의 문서는 Soloist를 "Spotify 앱에서" 조작할 수 있다고만 하고 Web API로 일시정지·탐색·다음이 되는지는 적지 않았습니다. 12-23의 확인(S0)과 그 뒤 사용에서 본 것은 Web API의 **재생 요청**이 닿는다는 것뿐입니다.
- 고침의 중심은 **LC3**입니다(§5): 내 Siren의 플레이어에는 단추를 Siren 링크로 보내, 그 PC가 자기 Soloist에 직접 누릅니다. 사용자의 기기에서 되는 것이 확인된 바로 그 길입니다. LC2는 링크가 닿지 않아 Spotify로 보낼 때의 화면을 고치고(늦은 답을 버리고 다시 물음), LC1은 PC가 Soloist의 거절을 듣고 남기게 합니다(이번 신고의 원인은 아니고 곁의 빈 곳).

## 2. 조작이 가는 길 (코드로 확인)

| 누르는 곳 | 길 | 코드 |
|---|---|---|
| PC 창(재생 바, 가사 줄, 미디어 키) | `app.play`(라우터) → `Spotify::toggle/seek/skip` → `in_app_active`이면 `page_*` → `PcSpotifyDevice` → `SpotifySoloist.send` → 소켓 `pause`/`play`/`seek`/`skip_next`/`skip_prev` | `core/siren-play/src/spotify.rs` 1720, 1792, 1836 · `desktop/…/SpotifySoloist.kt` 476, 496~514 · 가사는 `shell/LyricsSide.kt` 107 |
| 링크 리모컨(폰에서 PC의 Siren 줄을 골라 넘긴 뒤) | 링크 `cmd` → PC의 `pressed()` → `here.press()` → 위와 같은 길 | `core/siren-link/src/link/hand.rs` 227, 254 |
| 태블릿·폰이 Spotify로 본 PC(Connect 줄에 체크) | `PUT /me/player/pause`·`play`·`seek?position_ms=`, `POST /me/player/next`·`previous`(기기 id 없이), 셔플·반복은 기기 id와 함께 | `spotify.rs` 1698 `command`, 1741, 1806, 1848 |

- 소켓 명령의 모양은 Spotify의 지금 문서(WebSocket API, 12-26에 다시 읽음)와 같습니다. 모양이 원인은 아닙니다.
- 무손실을 켠 PC는 링크로 자기 Spotify 기기 id를 말하지 않습니다(`desktop/…/link/PcLink.kt` 28: 웹 플레이어의 id만. Soloist를 쓰는 동안 웹 플레이어는 쉬고 있어 빈 값). 그래서 폰은 `Siren PC (…)`(종류 Speaker)를 보통의 Connect 기기로 압니다. 사용자의 12-26 20:17 태블릿 화면에서도 체크는 Connect 줄에 있었습니다. 이 부분은 스레드 "Merge duplicate rows in device list"(`claude/project-thread-8k2tqs`)가 고칩니다(§6).
- 무손실을 꺼도 폰이 PC를 Spotify로 조작하는 길은 같습니다(웹 플레이어가 Web API의 명령을 받음). 달라지는 것은 받는 쪽이 웹 플레이어냐 Soloist냐뿐입니다.
- 폰의 Spotify 앱 세션으로 단추를 보내는 길(`session_took`)은 12-05부터 앱에서 쓰지 않습니다(`AppSession.NONE`). 원인이 아닙니다.

## 3. 확인된 약한 곳

### 3.1 PC가 다른 기기의 조작을 되돌리는가: 아님

다른 기기가 Soloist를 멈추거나 옮기거나 넘기면 Soloist가 소켓으로 `playback_changed`·`position_sync`·`track_changed`를 말하고, PC는 그대로 보여 줍니다. `Spotify::page_state`는 시키지 않은 일시정지에 `/me/player`를 한 번 물을 뿐이고(`refresh_soon`), 앱의 대기열(`mixed.rs` `spotify_state`)은 곡의 끝 근처와 곡이 바뀔 때만 움직입니다. 읽은 범위에서 PC가 다시 재생하거나 자리를 되돌리는 코드는 없습니다. 실제 Soloist로 본 것은 아니므로 LC1의 테스트로 묶습니다.

### 3.2 Spotify로 조작할 때의 화면 (버리는 시험으로 확인)

코어의 시험 틀(`core/siren-play/tests/rig`)에 다른 기기(`Speaker`)가 재생 중인 상태를 만들고, 단추를 누른 뒤에도 Spotify가 옛 상태를 답하게 했습니다(시험 파일은 커밋하지 않음).

- **일시정지**: 화면이 멈춤 → `PUT /me/player/pause` → 1.2초 뒤 `GET /me/player` 한 번. 그 답이 아직 "재생 중"이면 화면이 재생 중으로 돌아가고, 그 뒤 21초 동안 다시 묻지 않았습니다(`poll_ms` 90000: 다음 물음은 최대 90초 뒤나 곡의 끝).
- **탐색**: `PUT /me/player/seek` 하나뿐, `GET`이 없습니다. 화면은 누른 자리에서 계속 가고, 기기가 실제로 옮겼는지는 다음 물음(최대 90초)까지 모릅니다. 가사 줄 누르기도 이 길입니다.
- 건너뛰기에는 이미 가드가 있습니다(`skip_from`, `skip_until`, `skip_recheck`: 떠난 곡을 아직 말하는 답은 버리고 다시 물음). 일시정지와 탐색에는 없습니다.

Soloist가 명령을 받고도 자기 상태를 Spotify에 1.2초보다 늦게 올리면(무손실은 파일이 커서 탐색이 느릴 수 있음), 폰에서는 "일시정지를 눌렀는데 다시 재생 중으로 돌아감"으로 보입니다. 실제로 그런지는 재지 못했습니다.

### 3.3 PC가 Soloist의 거절을 듣지 않음

- `SoloistNow.hears`(`desktop/…/SoloistNow.kt` 37~50)는 `error`와 `command_result`를 버립니다(`else -> this`). `available_actions`와 `volume`도 읽지 않습니다.
- `SpotifySoloist`는 `listener.onError`를 한 번도 부르지 않습니다. 그래서 `Playing.kt`의 `connect.retryRefusedSeek()`(웹 플레이어가 탐색을 거절하면 한 번 다시 보내는 코어의 규칙, `spotify.rs` 1990)가 Soloist에서는 돌지 않습니다.
- `send()`(476)는 실행 중인 Soloist가 없으면 아무 말 없이 끝납니다.
- 상태 복사(`app/Report.kt`)의 `soloist:` 줄에는 보낸 명령과 그 결과가 없습니다. 지금은 "거절됨"과 "보내지 않음"과 "답이 없음"을 가릴 수 없습니다.

Spotify의 문서: "For most commands, command_result confirms that Soloist dispatched the command. For seek, Soloist waits for the player to report success or failure. A failed seek also returns an error event." 오류는 명령을 보낸 쪽에만 옵니다.

### 3.4 곁에서 본 것 (이번 신고와는 다른 문제)

1. **링크가 알리는 음질**: `core/siren-link/src/session.rs` 282 `quality_of`는 이 기기가 Spotify 곡을 재생하면 늘 AAC 256을 말합니다. PC가 Soloist로 FLAC을 재생해도 링크 리모컨에는 AAC 256으로 보입니다. → LC4.
2. **음량**: 다른 기기가 Spotify로 음량을 바꾸면 Soloist 자신의 음량이 바뀝니다. Siren PC의 음량 바는 Windows의 프로그램별 음량이라 서로 모르고, PC는 `volume_changed`를 듣지 않아 되돌리지도 못합니다. Soloist의 음량이 100이 아니면 비트 그대로도 아닙니다. 읽기로만 본 것입니다. → §7의 제안.
3. **링크의 자리**: 링크가 리모컨에 새 상태를 보내는 조건(`link.rs` `Sent`)에 자리는 `seek_mark`(이 기기에서 누른 탐색)뿐입니다. 다른 기기가 Spotify로 자리를 옮기면 링크 리모컨에는 새 자리가 가지 않습니다. LC3 뒤에는 드문 경우라 적어만 둡니다.
4. **반복**: 폰과 PC가 같은 재생을 볼 때 각자 자기 설정의 반복을 Spotify에 맞추려 합니다(`fix_repeat`, 곡마다 두 번까지). 웹 플레이어에서도 같고 이번 신고와 무관합니다.

## 4. 사용자의 답과 아직 모르는 것

원인의 후보는 셋이었습니다.

- (가) Spotify가 Web API의 일시정지·탐색·다음을 Soloist 기기에 전하지 않거나 거절한다.
- (나) 전하지만 Soloist의 새 상태가 Spotify에 늦게 올라가, 폰 화면이 §3.2처럼 되돌아간다.
- (다) PC 창에서 직접 눌러도 안 된다(Soloist가 소켓 명령을 거절하거나 답하지 않음).

사용자에게 한 가지를 물었고(12-26 밤: PC 창에서 직접 누르면 되는지), 답은 **"ㅇㅇpc에선 됨"**(23:59 KST)입니다.

- **(다)는 아닙니다.** PC 창의 단추와 가사 줄은 Soloist의 소켓으로 가서 됩니다. §3.3(거절을 듣지 않음)은 이번 신고의 원인이 아니고, 그대로 남은 빈 곳입니다.
- 남은 것은 (가)나 (나)이고, 둘 다 태블릿·폰이 Spotify의 Web API로 보내는 길의 일입니다. 어느 쪽인지는 아직 모릅니다.
- **LC3는 둘 다 고칩니다.** 단추가 Spotify를 거치지 않고 Siren 링크로 PC에 가서, 사용자의 기기에서 되는 바로 그 길(PC가 자기 Soloist에 누름)로 들어갑니다.
- 링크가 닿지 않을 때(다른 네트워크, 짝짓지 않은 기기)는 Web API 길이 남습니다. (나)라면 LC2로 화면이 맞게 되고, (가)라면 Siren이 고칠 수 없는 Spotify 쪽의 한계라 LC2가 화면을 약 3.6초 뒤 사실로 돌려놓는 데까지입니다.
- (가)와 (나)는 LC1의 6번으로 가릴 수 있습니다: Spotify로 보낸 ⏯ 뒤 PC의 상태 복사에 "시키지 않은 변화"가 찍히면 (나), 없으면 (가)입니다. 사용자에게 따로 더 묻지는 않았습니다.

## 5. 지시서

공통: 테스트를 지우거나 약하게 하지 않습니다. 새 라이브러리 없음. 새 글자는 영어·한국어·일본어 세 파일에. `CLAUDE.md`의 Soloist 규칙 그대로: 문서에 있는 소켓 명령만, 소켓은 `127.0.0.1`만, Soloist가 쓰는 글은 읽고 버림(보관·표시·리포트 금지: 리포트에는 Siren 자신의 낱말만), 키·계정·기기 id·곡 이름은 리포트에 넣지 않음. `found`·`isThis`·`meets`와 기기 고르는 규칙(`PcSpotifyDevice.settle/change`)은 건드리지 않습니다.

### LC1. PC가 Soloist의 거절을 듣는다 (PC만)

바꾸는 곳: `desktop/…/SpotifySoloist.kt`, `SoloistNow.kt`, `PcSpotifyDevice.kt`(듣는 쪽으로 넘기기만), `app/Playing.kt`, `app/Report.kt`, 테스트와 `FakeSoloist`. 이 파일들은 스레드 "Share PC lossless rules with phone"(`claude/project-thread-byppya`)가 `next/…/spotify/soloist/`로 옮기는 중이므로 **있는 함수 안에서만 고치고 이름과 순서를 바꾸지 않습니다.** 커밋을 그 스레드에 알립니다.

1. 보낸 조작 명령(`play`, `pause`, `seek`, `skip_next`, `skip_prev`)마다 무엇이 돌아왔는지 압니다: `command_result`(받음), `error`(거절), 3초 안에 둘 다 없음(답 없음), 실행 중인 Soloist나 소켓이 없어 못 보냄. `error`에는 명령 이름이 없으므로 답을 기다리는 가장 오래된 명령의 것으로 봅니다(`get_state`는 `command_result`가 없으니 세지 않음).
2. **거절된 `seek`**: 웹 플레이어와 같게 `connect.retryRefusedSeek()`로 한 번 다시 보냅니다(그때는 아무 말 없음). 또 거절되면 웹 플레이어의 거절과 같은 말을 한 번 하고, `get_state`로 Soloist의 실제 자리를 물어 바가 돌아가게 합니다.
3. 거절되거나 답이 없는 `pause`·`play`·`skip_*`: `get_state`를 물어 화면이 Soloist의 실제 상태를 따르게 합니다. 화면의 말은 웹 플레이어가 같은 일을 당했을 때와 같게 합니다.
4. `playback_state`의 `available_actions`(이름만)와 `volume`, `volume_changed`를 기억합니다(동작은 바꾸지 않음, 상태 복사용).
5. 상태 복사에 한 줄: `soloist controls:` 뒤에 마지막 10개 명령의 이름과 결과(`ok` / `refused` / `no answer` / `not sent`)와 걸린 시간, 지금의 `actions`, Soloist의 음량. 그리고 PC의 단추가 지금 어디로 가는지(`소켓` / `Spotify`, 곧 `connect.inAppActive`).
6. (12-26 사용자의 답 뒤에 더함) **시키지 않은 변화**도 같은 줄에 남깁니다: 이 PC가 맞는 종류의 명령을 보낸 지 3초가 지났는데 Soloist가 말한 멈춤, 다시 재생, 자리 옮김(바가 있을 곳과 2.5초 넘게 다름), 곡이 끝나기 전의 곡 바뀜. 마지막 5개의 종류와 시각만(`others: pause 23:41:07, seek 23:41:15`), 곡 이름과 자리는 넣지 않습니다. 태블릿·폰이 Spotify로 보낸 단추가 Soloist에 닿았는지를 이 줄로 가립니다(§4의 (가)와 (나)). LC3 뒤에는 링크로 온 단추가 PC 자신의 명령으로 찍히므로, 단추가 어느 길로 왔는지도 여기서 보입니다.

테스트(가짜 Soloist, `SoloistAppTest`·`SpotifySoloistTest`의 틀):

- 무손실로 재생 중일 때 PC의 ⏯(페이드 뒤 `pause`, 다시 `play`), ⏭, ⏮, 탐색 바, 가사 줄(`app.play.seek`)이 각각 그 소켓 명령 하나를 보내고 Web API에는 `/me/player/pause`·`seek`·`next`·`previous`를 보내지 않음.
- 링크 리모컨(`phone()`으로 붙인 두 번째 앱)의 ⏯ ⏭ ⏮ 탐색이 PC의 소켓 명령이 되고, 가짜 Soloist가 답한 상태가 리모컨 화면에 옴.
- 탐색 거절 한 번: 한 번 다시 보내고 아무 말 없음. 두 번: 말 한 번, 바는 Soloist의 자리로.
- 다른 기기가 멈춤·자리 옮김·다음 곡(시키지 않은 `playback_changed`·`position_sync`·`track_changed`): PC가 그대로 보이고 아무 명령도 보내지 않음. 앱의 대기열이 켜진 때의 다음 곡도.
- 상태 복사: 거절 뒤 `seek refused`가 있고, Soloist의 글·곡 이름·기기 id·키가 없음.
- 시키지 않은 변화: 가짜 Soloist가 스스로 말한 멈춤과 자리 옮김은 `others:`에 찍히고, PC가 누른 ⏯와 탐색의 결과는 찍히지 않음.

### LC2. 다른 기기에 보낸 단추 뒤의 늦은 답 (코어, 폰과 PC 공통)

바꾸는 곳: `core/siren-play/src/spotify.rs`(`toggle`, `seek`, `answer`와 그 변수), 코어 테스트, 필요하면 `golden/play/spotify.json`.

1. 재생이 다른 기기에 있을 때(in-app 아님) ⏯나 탐색을 보내면 "기다리는 것"을 기억합니다: 재생 여부, 자리, 곡, 기한(누른 뒤 4초), 남은 확인 2번. 새 단추는 이것을 갈아 끼웁니다.
2. `answer`에서 기한 안에 같은 기기·같은 곡의 답이 기다리는 것과 다르면(재생 여부가 반대이거나, 자리가 화면의 바와 2.5초 넘게 다름) 건너뛰기 가드처럼 버리고(`ignored (not there yet)`) 1.2초 뒤 다시 묻습니다. 맞으면 지우고 합칩니다. 확인을 다 썼거나 기한이 지나면 Spotify의 답을 그대로 보여 줍니다(기기가 정말 안 따랐으면 약 3.6초 뒤 화면이 사실로 돌아감). 다른 기기나 다른 곡을 말하는 답은 곧바로 합칩니다.
3. 탐색에도 첫 확인을 넣습니다(지금은 없음): 보낸 뒤 1.2초.
4. 요청 수: 평소에는 ⏯ 그대로, 탐색에 1번이 늘고, 답이 늦을 때만 단추 하나에 최대 3번입니다(`docs`의 API 줄이기 규칙 안).

테스트(코어 틀): 늦게 따라오는 일시정지는 멈춘 채로 있다가 맞는 답에서 끝남 / 끝내 안 따르는 일시정지는 마지막 확인 뒤 한 번만 재생 중으로 돌아감 / 탐색 뒤 옛 자리의 답은 바를 되돌리지 않고 맞는 답에서 끝남 / 끝내 안 옮긴 탐색은 확인 뒤 실제 자리로 / 다른 기기로 넘어간 답은 곧바로 반영 / in-app 재생의 기존 동작과 건너뛰기 가드는 그대로.

### LC3. 내 Siren의 플레이어에는 단추를 Siren 링크로 (코어, 링크, 폰과 PC)

`claude/project-thread-8k2tqs`가 h2ucww에 들어온 뒤 그 위에서 합니다(`Outputs.ownerOf(id, name, sirens)`와, PC가 쓰는 플레이어의 id를 링크로 말하는 것이 거기서 옴).

1. 재생이 다른 기기에 있고 그 기기가 **지금 닿는 내 Siren의 플레이어**이면(`ownerOf`, 기기 id로), ⏯ ⏭ ⏮ 탐색 셔플 반복을 Web API 대신 링크의 `cmd`로 그 Siren에 보냅니다. 받는 쪽은 이미 `pressed()`로 자기 라우터에 누릅니다(PC면 Soloist의 소켓). 자리는 `session_took`과 같은 곳입니다: `SpotifyShell`에 "이 기기의 주인이 눌러 줌"을 묻는 길을 하나 더 두고, 안 되면(닿지 않음, 주인 없음) 지금처럼 Web API로.
2. 화면과 그 뒤의 확인은 LC2와 같습니다(낙관적으로 보이고, 답이 늦으면 다시 물음).
3. `toggle`은 바라는 상태를 실어 보냅니다(`arg` 1 재생, 2 멈춤, 0은 지금처럼 뒤집기). 받는 쪽이 이미 그 상태면 아무것도 하지 않습니다. 옛 빌드는 0으로 읽어 뒤집습니다.
4. 링크에 새 입구가 필요합니다: 리모컨이 아닌 때에도 한 기기에 `cmd`를 보내기(지금 `press()`는 `self.remote`에만). 받는 쪽의 규칙(짝지은 기기의 `cmd`를 받음)은 그대로입니다.
5. 기기 목록의 줄과 고르기(`Outputs.rows/pick`), `PcLink`는 8k2tqs의 것이고 여기서 바꾸지 않습니다. 재생은 옮기지 않습니다(누른 것만 링크로 감).
6. (12-26 사용자의 답 뒤에 더함) 단추가 어느 길로 갔는지를 보내는 쪽의 Connect 기록(`SpotifyPlayback.log`, 폰의 자가 진단 리포트 "Connect (last 10)"에 나옴)에 남깁니다: `toggle via link`, 링크로 못 보내 Web API로 갔으면 그 까닭 한 낱말(`no owner` / `unreachable`). 기기 이름과 id는 넣지 않습니다. 실기기에서 안 될 때 누른 기기의 이 기록과 PC의 `soloist controls:` 줄(LC1)로 끊긴 곳을 찾습니다. PC의 상태 복사에는 Connect 기록이 없으므로 더하지 않습니다(PC가 보내는 쪽일 때는 테스트로만 봄).

테스트: 코어(주인이 받으면 Web API 명령이 없고 화면은 LC2대로, 안 받으면 지금대로) / 링크(닿는 주인에게만 감, `toggle`의 `arg`, 이미 그 상태면 무시, 골든 `golden/link/`) / 앱(PC 테스트의 `phone()`: 폰 쪽 앱이 PC의 Soloist를 Connect 출력으로 볼 때 ⏯ ⏭ 탐색이 PC의 가짜 Soloist에 `pause`·`skip_next`·`seek`로 닿고 폰은 `/me/player/pause` 등을 보내지 않음. 링크가 끊기면 Web API로).

두 기기 모두 새 빌드가 필요합니다(폰은 보내는 쪽, PC는 자기 플레이어의 id를 말하는 쪽).

### LC4. 링크가 알리는 음질 (작음)

이 기기가 자기 플레이어로 Spotify 곡을 재생할 때 링크의 `q`는 그 플레이어가 실제로 받는 것입니다(`Quality.ofSpotify()`가 답하는 것: 웹 플레이어면 AAC 256, PC의 Soloist면 Soloist가 말한 것, 아직 모르면 보내지 않음). 지금은 늘 AAC 256입니다(`session.rs` `quality_of`). 테스트: 링크 골든에 Soloist 경우, PC 테스트에서 리모컨 화면의 음질 줄이 FLAC.

### 순서와 빌드

- 처음 적은 순서는 LC1 → LC2 → LC3 → LC4였습니다. 사용자의 답(§4) 뒤에는 **신고를 고치는 것이 LC3**이고, LC2가 그 받침, LC1은 곁의 고침입니다. LC1과 LC2는 이미 쓰는 중이므로 그대로 끝내고, 8k2tqs가 h2ucww에 들어오는 대로 LC3를 가장 먼저 합니다. LC4는 맨 뒤이고, 늦으면 다음 빌드로 넘겨도 됩니다.
- 신고가 고쳐지려면 **태블릿·폰과 PC 모두** LC3가 든 빌드가 있어야 합니다. LC2만 든 폰 빌드는 화면이 틀린 채로 남는 것만 고칩니다.
- LC1은 PC만이라 PC 빌드에 따로 먼저 들어가도 됩니다. LC2~LC4는 코어와 `next/`를 바꾸므로 PC 줄과 함께 폰 줄로 갑니다.
- 한 Opus 스레드(xhigh: 코어의 시간 규칙과 링크)로 충분합니다.
- 커밋 전에 `core/`에서 `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo test`. PC 테스트는 `LC_ALL=C.UTF-8`로.

### [실기기] 빌드가 나오면 사용자에게 물을 것

1. PC에서 무손실로 재생 중, 태블릿이나 폰에서 ⏯: PC 소리가 곧 멈추고 화면도 멈춘 채로 있는지.
2. 같은 상태에서 가사 줄을 누르면 PC 소리가 그 줄로 가는지. ⏭ ⏮도.
3. PC 창에서 같은 것(12-26에 된다고 답함. 그대로인지만 봄).
4. 안 되는 것이 있으면 그 직후 PC의 설정 > 정보 > 상태 복사(`soloist controls:` 줄)와, 누른 기기의 자가 진단 리포트(Connect 기록).

## 6. 다른 스레드와 나눈 것

- "Merge duplicate rows in device list"(`8k2tqs`): `PcLink`(쓰는 플레이어의 id와 `spotifyName`), `Outputs.rows/pick/label/ownerOf`, 기기 메뉴. 이 지시서는 그 파일들을 바꾸지 않고 LC3가 `ownerOf`를 씁니다.
- "Share PC lossless rules with phone"(`byppya`): `SoloistNow`, `SpotifySoloist`, `PcSpotifyDevice` 등을 `next/…/spotify/soloist/`로 옮김(동작 그대로). LC1은 옛 자리에서 함수 안만 고치고 커밋을 알립니다. 옮긴 뒤에 시작하면 새 자리에서 합니다.
  - 옮긴 것은 `claude/project-thread-byppya` @ `978ef956c`에 있습니다(12-27 00:10 KST에 알려 옴, `4ap90z e683038d2` 위, h2ucww에는 아직 없음). 새 자리: `next/src/main/kotlin/com/oneuibook/siren/next/spotify/soloist/`의 `SpotifySoloist.kt`(`send`, `hears`), `SoloistNow.kt`, `OneSpotifyDevice.kt`(옛 `PcSpotifyDevice.kt`, 넘겨 주는 듣는 쪽은 `InAppListener`), `SoloistText.kt`(`command(...)`가 JSON을 만듦). PC에 남은 것: `app/Playing.kt`, `app/Report.kt`, `SoloistSocket.kt`, `FakeSoloist`를 쓰는 테스트, 새 `PcSoloist.kt`.
  - 그 공유 파일에는 Windows나 Android의 것을 이름으로 쓰지 않고, 거기서 쓰는 글자는 폰의 `strings_soloist.xml`(세 언어)과 PC의 글자 양쪽에 있어야 합니다. LC1이 거절을 말하는 글자를 새로 쓰면 양쪽에 넣습니다.
  - 그쪽은 LC1의 몫(소켓의 `error`를 듣는 것, 실행 중인 플레이어가 없을 때의 `send()`)을 일부러 그대로 두었습니다. LC1의 커밋이 먼저 h2ucww에 들어가면 그 해시를 그 스레드에 알립니다.
- 코드는 스레드 "Make remote control work with lossless"가 씁니다(12-26 23:47 KST부터).
- PC 빌드는 "Try the first PC test app"만 만듭니다.

## 7. 제안만 (정해지면 따로)

- **음량**: Soloist를 `--volume-passthrough`(문서에 있는 옵션)로 띄우면 다른 기기가 바꾼 음량이 Soloist의 소리는 건드리지 않고 `volume_changed`로만 옵니다. Siren이 그 값을 자기 음량 바로 받고, 바를 움직이면 `set_volume`으로 알리면 폰·Spotify 앱의 음량과 PC의 바가 하나가 되고 비트 그대로도 지켜집니다. 사용자가 써 본 뒤의 말이 없어 제안으로만 둡니다.
- **저절로 리모컨 되기**: 재생 중인 기기가 닿는 내 Siren의 플레이어이면 고르지 않아도 그 Siren의 링크 리모컨이 되게 하면(붙기, 아무것도 옮기지 않음) 상태와 음질까지 링크로 옵니다. 링크가 끊길 때의 규칙(지금은 "멈춘 채로 두고 ▶는 여기서 재생")이 달라져야 해서 LC3보다 큽니다. LC3를 써 본 뒤에 정하면 됩니다.
