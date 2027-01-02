# Siren 링크: 내 Siren끼리 재생 넘기기와 기기 간 동기화 (계획)

계획 스레드 "Plan unified all-sources mode"(Fable), 브랜치 `claude/project-thread-olvq0a`. 기준 코드: `claude/project-thread-lrksn9`
6930edee(2.8.7). **코드는 고치지 않은 계획 문서**이고, 코드는 Opus 스레드가 단계별로 쓴다.

사용자 12-14 00:14~00:16 KST:
- "PC는 몰라도 사이렌 앱끼리는 이거 소통 되야하지 않나. 유튜브 뮤직도 커넥트로..."
- "일단 지금거에 바로 반영" (통합 모드 단계 U0~U8을 기다리지 않고 지금 앱에 넣음)
- "로컬곡도"
- "그리고 공용플리를 공유할 방법" / "공유랄까 동시에 쓰기?" / "아니 내 사이렌끼리...멀티 디바이스 앱이세요"
  (여러 사람의 공동 편집이 아니라, **한 사람의 여러 기기에 깔린 Siren이 같은 내용을 갖는 것**)

## 0. 한 줄 요약

한 사람의 Siren들을 **연결 코드 한 번**으로 묶어 "방" 하나에 들어가게 한다. 방은 이미 있는 Cloudflare 중계(`relay/`)에 새로 넣는
WebSocket 방이고, 내용은 기기끼리만 풀 수 있게 암호화한다. 이 방 하나로 두 가지를 한다.

1. **넘기기·리모컨**: 출력 기기 목록에 다른 Siren이 뜨고, 고르면 지금 듣던 목록이 그 기기에서 이어진다. Spotify 곡뿐 아니라 YouTube
   Music 곡, 공용 플레이리스트, 기기 곡도 간다. 넘긴 기기는 리모컨이 된다.
2. **내 기기끼리 동기화**: 공용 플레이리스트와 앱 좋아요가 모든 기기에서 같아진다(한쪽에서 고치면 다른 쪽에 반영, 꺼져 있던 기기는 켜질 때 따라옴).

## 1. 지금 상태 (코드에서 확인)

| 항목 | 지금 | 파일 |
|---|---|---|
| Siren끼리 보이는 길 | 같은 Spotify 계정이면 서로 Spotify Connect 기기로 보임(이름이 "Siren…"으로 시작: `DeviceNames.isSirenName`). **Spotify 곡만** 넘어감 | `spotify/DeviceNames.kt`, `output/Outputs.kt` |
| 출력 기기 목록 | 줄 종류 `Local`, `Connect`, `ConnectHeader`, `ConnectNote`, `FindBluetooth`. 고르면 `TakeHere`, `Transfer(device)` 등 | `output/Outputs.kt` |
| 재생 상태 | `PlayerState` 하나. `output: OutputDevice(kind = THIS_PHONE/BLUETOOTH/WIRED/USB/CONNECT)` | `state/PlayerState.kt` |
| 재생 명령 | `PlayRouter` 하나로 감(`toggle/next/previous/seek/toggleShuffle/repeat`, `playContext/playUris/playLocal/playNext/playYtmRadio`) | `playback/PlayRouter.kt` |
| 대기열 주인 | Spotify, `LocalPlayback`(파일 + YouTube Music), `MixedQueue`(공용 플레이리스트), `ListFallback`(폴백 모드) | 각 파일 |
| 공용 플레이리스트 | 기기 안 파일 `files/unified_playlists_v1.json` 하나. 줄에 고유 id가 없고 자리 번호로 고침(`removeTrack(id, index)` 등). 앱 좋아요는 `upl_liked` | `playlist/UnifiedPlaylists.kt` |
| 중계 서버 | 자가진단용 Cloudflare Worker `siren-selftest`(`POST /v1/begin` 등, 앱 키 `X-Siren-Key`). 방·저장소 기능은 없음 | `relay/src/index.js`, `relay/wrangler.toml` |
| 앱 설정 | `minSdk 31`, `targetSdk 37`, 평문 통신 금지. 권한에 로컬 네트워크 없음. Ktor는 Android 엔진만(WebSocket 안 됨) | `next/build.gradle.kts`, 매니페스트 |

## 2. 방식 고르기

| 안 | 되는 범위 | 걸리는 것 | 판단 |
|---|---|---|---|
| A. 같은 Wi-Fi에서 기기끼리 직접 | 같은 Wi-Fi일 때만 | `targetSdk 37`이라 Android 17에서 `ACCESS_LOCAL_NETWORK` 권한 필요(없으면 연결이 조용히 시간 초과). 암호화·기기 찾기를 전부 직접 만들어야 함. 밖에 있는 폰과 집 태블릿은 안 됨. 꺼져 있던 기기에 동기화를 전해 줄 곳이 없음 | 뒤로 미룸(파일 전송 속도용, L5) |
| **B. 중계 방(지금 있는 Cloudflare Worker에 추가)** | 어느 네트워크든(Spotify Connect처럼) | 서버 한도(아래), WebSocket 클라이언트를 앱에 넣어야 함 | **이걸로 함** |
| C. Spotify Connect·Spotify 플레이리스트에 실어 보내기 | - | YouTube Music·기기 곡 id를 못 실음, Spotify 한도 | 안 함 |
| D. Google Cast·Nearby | - | 새 라이브러리, 받는 쪽이 Siren이 아님 | 안 함 |

B를 고른 이유: 넘기기와 동기화를 길 하나로 하고, 꺼져 있던 기기도 켜질 때 서버에 남은 최신 상태를 받아 따라온다. 로컬 네트워크 권한이 필요 없다.

**서버 한도(Cloudflare 문서 12-14 확인)**: Durable Object는 무료 요금제에서 하루 요청 100,000회(WebSocket 메시지는 20개가 1회), 하루
13,000 GB-s(방이 깨어 있는 시간, 방 하나 기준 약 28시간분), 저장 5 GB. WebSocket Hibernation을 쓰면 가만히 연결만 돼 있는 동안은 시간이
세지 않는다. 받는 메시지 하나는 32 MiB까지. 한 사람 + 친구 몇 명 규모면 무료 안에 든다. 한도를 넘으면 방이 거절하고, 앱은 "연결 서버
한도"를 알리고 그 기기 혼자 재생은 그대로 된다.

**WebSocket 클라이언트**: 라이브러리를 늘리지 않고 직접 쓴다(`link/WsClient.kt`: `SSLSocket` 위 RFC 6455, wss만, 텍스트·바이너리
프레임, ping/pong, 조각 프레임, 닫기). 지금도 HTTP를 직접 쓰는 코드(`UrlHttp`)가 있어 같은 결이다. 막히면 대안은 `ktor-client-cio` +
`ktor-client-websockets`(Ktor 3.5.2 같은 버전) 추가인데, 이건 라이브러리 추가라 사용자 승인을 먼저 받는다.

## 3. 묶기와 보안

- **연결 코드**: 첫 기기에서 "연결 코드 만들기" → 20자(4자씩 5묶음, 헷갈리는 글자 뺀 32글자 = 100비트 무작위). 다른 기기의 설정에서 한 번
  입력. 계정을 새로 만들지 않고, Spotify·Google 로그인과도 무관하다(Spotify 사용자 id는 비밀이 아니고, 토큰을 서버로 보내는 것은 비밀값 규칙에 어긋남).
- 코드에서 HKDF(HmacSHA256, 플랫폼 `javax.crypto`)로 셋을 만든다: 방 id(서버가 아는 유일한 값), 암호 키(AES-256-GCM), 기기 서명용 키.
  코드와 키는 `SecureVault`에만 둔다(설정 백업·자가진단·로그에 없음. `SettingsBackup.allowed`가 `enc:` 값과 key 이름을 이미 거름).
- **서버는 암호문만 본다**: 곡 제목·플레이리스트·명령·파일 조각 전부 기기에서 암호화. 메시지마다 무작위 12바이트 nonce, 덧붙임 자료에 방 id·종류·보낸 기기.
  명령에는 보낸 시각과 번호를 넣어 30초 넘은 것·이미 본 번호는 버린다(되틀기 막기).
- `wss`만, 호스트는 빌드에 든 중계 주소 하나만 허용(지금 `BuildConfig.SELFTEST_RELAY_URL`과 같은 Worker). 평문 통신 금지·호스트 허용 목록 규칙 그대로.
- YouTube Music 쿠키, Spotify 토큰은 **절대 방으로 보내지 않는다**. 받는 기기는 자기 로그인으로 튼다.
  (중계 서버의 방을 쓰던 설계의 문장. 2026-12-27부터 사용자가 여섯 자리로 자기 기기에 로그인을 넘길 수 있음: `docs/ACCOUNT_HANDOVER_PLAN.md`, `CLAUDE.md` "비밀값"의 예외. YouTube Music 쿠키는 여전히 보내지 않음)
- 기기 빼기: "새 코드 만들기"(방을 새로 만듦, 남길 기기에 다시 입력). 코드가 새면 남이 재생을 조종하고 플레이리스트를 볼 수 있으므로 이 버튼이 대책이다.
- 서버 쪽 남용 막기: 방마다 연결 8개까지, 프레임 1 MiB까지, 보관 자료 방마다 8 MB까지, 파일 조각 방마다 하루 2 GB까지, 180일 조용한 방은 지움,
  하루에 새로 생기는 방 수 상한(`wrangler.toml` 값). 기존 앱 키(`X-Siren-Key`) 검사도 그대로 통과해야 함.

## 4. 방 프로토콜 (작게)

서버(`relay/src/link.js`, Durable Object `LinkRoom`, `GET /v1/link/<방 id>` + `Upgrade: websocket`)가 하는 일은 넷뿐이다.

1. 들어온 기기 목록을 알려 줌(`peers`, 들어옴·나감).
2. 메시지를 방의 다른 기기(전부 또는 한 기기)에게 그대로 넘김.
3. `keep` 표시가 붙은 메시지는 **열쇠 이름별로 최신 하나**를 번호(`seq`)와 함께 저장하고, 기기가 "`seq` N 뒤로 달라진 것"을 물으면 돌려줌(동기화용).
4. ping에는 깨어나지 않고 자동 응답(`setWebSocketAutoResponse`), 한도 검사.

기기끼리 주고받는 것(암호문 안, 종류 이름):

| 종류 | 내용 |
|---|---|
| `here` | 기기 id·이름·기기 종류, 앱 버전, 되는 것(Spotify 로그인·Premium, YouTube Music 로그인, 음악 권한), Spotify 기기 id(중복 줄 지우기용), 지금 재생 요약 |
| `take` | 재생 넘김: `LinkSession`(아래) |
| `got` | `take`를 받음(그 번호 `hid`). 보낸 기기는 이것을 듣고 멈춤 |
| `went` | `hid`로 받은 곡이 여기서 실제로 재생되기 시작함, 또는 못 함(`ok`, 2027-01-02부터). 못 하면 보낸 기기가 이어서 재생함. 이 말을 하는 기기는 제 `here`에 `went: true`를 실음. 모르는 버전은 무시하고, 그런 기기로 넘긴 것은 전처럼 `got`만 믿음 |
| `state` | 재생 중인 기기의 상태: 곡, 재생/멈춤, 위치와 그 시각, 셔플·반복, 다음 곡들(50개까지), 어디서 재생 중인지, 재생 중인 곡의 음질 `q` = `{"codec", "kbps", "bits", "khz"}`(2026-12-23부터. 아는 때만 붙이고, 모르는 숫자는 0이나 생략), 그 기기의 음량 `vol`(0~100, 2027-01-02부터, 아는 때만). 2027-01-02부터 차례도 말함: `boot`(앱을 켤 때마다 새로 정하는 말), `rev`(그 기기가 말한 상태의 번호, 올라가기만 함), `ack`(듣는 리모컨의 버튼 중 마지막으로 한 것의 `n`). 같은 `boot`에서 `rev`가 크지 않은 상태는 늦게 온 것이라 버림 |
| `q` | "그 대기열(`q`)의 `from`번째부터 `count`곡을 달라"(2027-01-02부터). `more`를 들은 기기만 물음 |
| `qs` | 그 곡들(`q`, `from`, `songs`, 200곡까지, 섞였으면 `ord`). 비어 있으면 그 대기열을 더는 모른다는 뜻 |
| `cmd` | 리모컨 명령: toggle, next, previous, seek, shuffle, repeat, jump(대기열의 몇 번째), give-back(돌려받기), yield(끊겼던 기기의 곡을 다른 기기에서 이어 듣는 중이거나, 넘긴 기기에서 그사이 다른 곡을 튼 때: 제 소리면 멈추고, 아직 시작하지 않은 넘겨받은 곡이면 시작하지 않음. 모르는 버전은 무시), volume(0~100, 재생 중인 기기의 음량). 2027-01-02부터 toggle과 shuffle은 `arg` 1(재생, 켬)이나 2(멈춤, 끔), repeat은 1~3(없음, 전체, 한 곡)으로 원하는 것을 말하고, 이미 그러면 아무것도 안 함. 0이나 없음: 반대로(옛 리모컨). `n`은 그 리모컨의 버튼 번호이고, `state`의 `ack`로 돌아옴 |
| `need` / `chunk` | 기기 곡 파일 조각 요청과 응답(L4) |
| `dig` | 이 기기가 가진 동기화 자료의 이름과 해시(`d`). 들은 기기는 다른 것을 `doc`으로 보냄. `long`: 긴 것을 조각(`docp`)으로 받음. `again`(2027-01-02부터): 들은 기기의 `dig`도 달라는 뜻. 모르는 버전은 무시하고 제 것만 보냄 |
| `doc` | 동기화 자료(`keep`, 열쇠 이름 `pl:<플레이리스트 id>` 등, L3) |

`LinkSession` = 어느 기기에서든 다시 시작할 수 있는 재생 한 벌: 주인(`spotify` / `device` / `mixed`), 재생 위치(플레이리스트·앨범 uri와 이름),
곡 목록 `LinkSong`(소스, id, 제목, 아티스트, 앨범, 길이, 커버, ISRC. 지금 곡 앞뒤 200곡까지), 몇 번째, 위치(ms), 재생 중 여부, 셔플·반복.
섞였으면 `ord`: 곡마다 처음 고른 순서에서의 자리(2027-01-02부터, 앱의 대기열일 때만. 없거나 곡 수와 다르면 모르는 것). 전체 대기열에서의 자리라 곡 수보다 클 수 있음.
세션의 이름 `gen`(2027-01-02부터, `take`와 `state`에)은 시작한 기기가 정하고 넘겨도 그대로임. 새로 튼 재생은 다른 이름임. 리모컨은 이름이 바뀌면 전 세션에서 안 것(나머지 곡, 기다리던 버튼)을 잊음.

대기열에 실은 곡보다 곡이 더 있으면 `more` = `{"q": 대기열 이름, "n": 전체 곡 수, "at": 첫 곡의 자리}`(2027-01-02부터, `take`와 `state`에). 같은 곡이 같은 순서면 이름이 같음. 넘긴 대기열은 10분 동안(마지막 세 개) 물을 수 있음.

Spotify가 재생하는 목록이 200곡보다 길면 `take`의 세션에 `list` = `{"ids": 쉼표로 이은 곡 id 전부(10,000곡까지), "at": 지금 곡의 자리}`(2027-01-02부터). 그 목록은 한 번에 틀어야 해서 나중에 물을 수 없음. `songs`는 그 둘레 200곡이고, 옛 Siren은 그것만 읽음.
순수 Kotlin으로 쓰고 Android에 기대지 않는다(나중 PC판이 같은 말을 쓰게).

## 5. 넘기기와 리모컨 (지금 코드에 끼우는 자리)

**보이기**: `Outputs`에 줄 종류 `Siren`(머리글 "내 Siren 기기")과 단계 `Hand(peer)`, `Attach(peer)`를 더한다. 방에 있는 다른 Siren이 줄로 뜬다.
같은 기기가 Spotify Connect 목록에도 있으면 그 줄은 숨긴다(`here`의 Spotify 기기 id로 맞춤, 없으면 이름).

**고르면**:
- 이 기기가 재생 중(또는 멈춘 곡이 있음) → **넘김**: `LinkSession`을 만들어 `take`로 보냄. 받은 기기의 `state`가 8초 안에 오면 이 기기는 멈추고 리모컨이 됨.
  안 오면 이 기기 재생을 그대로 두고 "○○에서 시작하지 못했어요".
- 이 기기에 재생이 없고 고른 기기가 재생 중 → **붙기**: 넘기지 않고 리모컨만 됨.
- "이 휴대폰" 줄 → **돌려받기**: `give-back`을 보내고, 받은 `LinkSession`으로 이 기기에서 이어 재생.
- 사용자가 고르지 않으면 재생은 어느 쪽으로도 옮겨 가지 않는다(Connect 규칙 그대로). 상대가 사라지면(20초 무응답) 마지막 상태로 멈춘 화면만 남긴다.

**`LinkSession` 만들기(보내는 쪽, `link/LinkHandoff.kt`)**: 지금 주인별로 하나씩.
- Spotify 재생 중(폴백 모드의 대신 재생 중 포함: `ListFallback`이 들고 있는 원래 목록과 자리) → 주인 `spotify`, 재생 위치 uri + 곡 uri 목록.
- `LocalPlayback` 재생 중(YouTube Music 곡·기기 곡, 라디오 포함) → 주인 `device`, 대기열 그대로.
- `MixedQueue` 재생 중(공용 플레이리스트) → 주인 `mixed`, 플레이리스트 id + `MixedQueue.Saved`와 같은 내용(곡, 섞인 순서, 자리).

**`LinkSession` 시작하기(받는 쪽)**: 새 재생 길을 만들지 않고 **있는 입구만** 부른다.
- `spotify` → `PlayRouter.playContext(...)` 또는 `playUris(...)` 뒤 위치 이동. 받는 기기의 폴백 모드(`listAsked`)가 그대로 일하므로, 그 기기에서
  Spotify가 못 트는 곡은 그 기기의 YouTube Music으로 대신 나온다.
- `device` → YouTube Music 곡은 `LocalSong.ofYtm(...)`, 기기 곡은 6절 규칙으로 바꿔 `PlayRouter.playLocal(...)` 뒤 위치 이동.
- `mixed` → 받는 기기에 같은 플레이리스트가 있으면(L3 뒤) 그것으로, 없으면 `LinkSession`의 곡으로 임시 `Playlist`를 만들어 `MixedQueue`에 넣음
  (`MixedQueue`가 재생 중에 저장소에서 플레이리스트를 id로 다시 찾는 곳이 있는지 코드 스레드가 먼저 확인).
- 받는 기기에 로그인이 없는 소스의 곡: 그 기기의 폴백 규칙대로 대신 찾고, 못 찾으면 건너뛰고 `state`에 "못 튼 곡"으로 알려 보낸 쪽에서 흐리게 보임.

**리모컨이 된 기기**(`link/LinkRemote.kt`):
- `OutputDevice.Kind.SIREN`을 더하고, 켜져 있는 동안 `PlayerState`는 `LinkRemote`만 쓴다(받은 `state`를 그대로 옮김, 위치는 받은 시각부터 이어 셈).
  그동안 `SpotifyPlayback`의 원격 상태 반영·폴링은 쉰다(Spotify 곡이면 Spotify도 같은 재생을 원격으로 알려 와서 둘이 겹쳐 쓰게 됨. API 호출도 줄어듦).
- `PlayRouter`에 세 번째 길: `remote`가 켜져 있으면 `toggle/next/previous/seek/toggleShuffle/repeat`는 `cmd`로, 새 재생
  (`playContext/playUris/playLocal/playNext/playYtmRadio`, 공용 플레이리스트 시작, 대기열 곡 누르기)은 **그 기기에서 틀 `LinkSession`을 만들어 `take`로**
  보낸다. 즉 리모컨 상태에서 다른 곡을 누르면 그 곡이 상대 기기에서 나온다(Spotify Connect와 같은 느낌).
- 플레이어 화면·대기열·가사는 `PlayerState`만 보므로 고칠 것이 없어야 한다. 출력 기기 표시는 상대 기기 이름.

**연결이 살아 있는 때**: 앱이 화면에 있거나 `PlaybackService`가 돌 때 방에 붙고, 둘 다 끝나면 60초 뒤 끊는다. 끊기면 1초에서 60초까지 늘려 가며 다시 붙는다.
그래서 **완전히 닫힌 Siren은 목록에 안 뜬다**(지금 Spotify 기기로도 같음). 닫힌 앱을 깨우려면 푸시(FCM, 새 라이브러리)가 필요해 넣지 않는다.

## 6. 기기 곡("로컬곡도")

기기 곡의 id(`local:<번호>`)는 그 기기 안에서만 뜻이 있다. 그래서 넘길 때는 제목·아티스트·앨범·길이와 "어느 기기의 곡인지"를 같이 보내고,
받는 기기는 곡마다 이 순서로 튼다.

1. **받는 기기에 같은 파일이 있으면 그 파일**(제목·아티스트가 같고 길이 2초 안. 지금 있는 같은 곡 규칙을 씀, 통합 모드 U0의 `SongMatch`가 나오면 그걸로 바꿈).
2. 없으면 **보낸 기기에서 파일을 받아 가며 재생**(L4): 받는 기기가 필요한 구간을 `need`로 묻고 보낸 기기가 256 KB 조각(`chunk`, 암호화)으로 답함.
   YouTube Music 스트림과 같은 틀(`YtmRange` / `YtmSource`의 `MediaDataSource`)로 재생하고 **파일로 저장하지 않는다**(메모리 버퍼만).
   보낸 기기의 Siren이 살아 있고 온라인일 때만. 설정 "기기 곡 보내기"(기본: Wi-Fi에서만).
   **만든 것(12-26, 12-14에 바뀐 대로 같은 Wi-Fi 직접)**: 곡 바이트는 말하는 연결 옆의 따로 연 암호화 연결로 오가고(`core/siren-link/src/lane.rs`), 받는 쪽은 음악 서버 곡과 같은 길로 읽는다
   (`siren-sources/folders`). 사용자 자신의 파일이라 그 재생 캐시도 같이 쓴다(메모리만 쓰려던 것에서 바뀜). 따로 설정은 없다: 짝지은 기기끼리만, 라이브러리의 곡 번호로만 묻는다.
3. 그것도 안 되면 **YouTube Music·Spotify에서 같은 곡**(폴백 모드의 고르는 규칙 `YtmFallback`: 공식 음원, 길이 3초 안). 못 찾으면 건너뛰고 흐리게.

내 파일을 내 기기끼리만 옮겨 재생하는 것이라 "스트리밍 음원 추출·저장"에 해당하지 않는다(YouTube Music·Spotify 음원 바이트는 방으로 보내지 않는다).

## 7. 내 기기끼리 동기화 ("멀티 디바이스 앱")

**무엇을**: 1차는 `UnifiedPlaylists`의 전부 = 공용 플레이리스트(이름·설명·커버 주소·곡)와 앱 좋아요(`upl_liked`).
2차는 가사 연결·싱크 보정(사용자 카드 12-14 00:28 KST "가사 연결·보정까지", L3b). 설정은 기기마다 따로 둔다(지금의 백업 파일이 옮기는 길).

**어떻게**: 명령을 하나하나 보내는 방식이 아니라 **플레이리스트 하나를 통째로 합치는 규칙**으로 한다(구현과 테스트가 훨씬 단순하고, 꺼져 있던 기기도 같은 길로 따라옴).

- `Entry`에 줄 id `rid`(무작위 8자)와 넣은 시각을 더한다(JSON에 필드 추가뿐, 옛 파일은 읽을 때 채움). 자리 번호로 고치는 지금 API는 그대로 두고 안에서 `rid`로 기록.
- 플레이리스트마다 같이 들고 다니는 것: 줄들, 지운 줄 표시(`rid` → 지운 시각, 90일 뒤 정리), 순서(`rid` 목록 + 그 순서를 정한 시각·기기), 이름·설명·커버
  각각의 고친 시각, 플레이리스트를 지운 시각.
- 합치기 `PlaylistMerge.merge(a, b)`(순수 함수): 줄 = 양쪽 합집합에서 지운 줄 빼기. 순서 = 더 나중에 정한 쪽을 쓰고, 거기 없는 새 줄은 상대 쪽에서의
  앞줄 뒤에(없으면 끝에) 끼움. 이름·설명·커버 = 더 나중에 고친 쪽. 지운 플레이리스트는 그 뒤에 고친 것이 없으면 지워진 채.
  두 기기가 서로 모르는 사이에 각각 넣은 같은 곡은 한 줄(2027-01-02부터. 한 기기에서 두 번 넣은 것은 두 줄).
  성질(테스트로 고정): 순서를 바꿔 합쳐도 같고, 두 번 합쳐도 같다. 그래서 두 기기가 동시에 고쳐도, 오프라인에서 고쳐도 결국 같은 결과로 모인다.
- 보내기: 플레이리스트가 바뀌면 그 플레이리스트의 상태를 압축·암호화해 `doc`(`keep`, 열쇠 `pl:<id>`)로 보냄. 다른 기기는 받은 것을 자기 것과 합쳐 저장하고,
  합친 결과가 받은 것과 다르면 다시 올림. 켜질 때는 "마지막으로 본 `seq` 뒤로 달라진 열쇠"를 받아 같은 일을 함. 오프라인에서 고친 것은 다음에 붙을 때 올라감.
- **처음 묶을 때**: 플레이리스트 id가 기기마다 따로 만들어져 있으므로 양쪽 플레이리스트가 전부 양쪽에 생긴다(이름이 같아도 둘로 남음, 하나를 지우면 됨).
  앱 좋아요는 id가 같아(`upl_liked`) 합집합이 된다.
- **기기 곡 줄**: `local:<번호>`는 다른 기기에서 다른 파일이므로, 줄에 "어느 기기의 번호인지"를 적고 다른 기기에서는 같은 파일을 찾아 자기 번호로 이어 둔다.
  없으면 "이 기기에 없음"으로 흐리게(그 기기가 방에 있으면 6절 2번 방식으로 재생, L4 뒤).
- **공식 앱으로 나가는 동기화와 겹치지 않게**: 다른 기기에서 온 변경을 적용할 때는 `UnifiedPlaylists.Sync`(`SpotifySync`, `YtmLikes`)를 다시 부르지 않는다
  (그 변경을 만든 기기가 이미 보냄). `SpotifySync`가 든 "공용 플레이리스트 ↔ Spotify 사본" 짝(`links`)도 `doc`으로 맞춰 두 기기가 사본을 따로 만들지 않게 한다.
- 크기: 곡 2,000개 플레이리스트가 압축 뒤 약 150 KB로 어림(코드 스레드가 재서 확인). 보관 한도(방마다 8 MB)에 걸리면 앱에 알림.
  - 12-25: 한 번에 보내는 말(1 MiB)을 넘는 문서는 조각(`docp`)으로 나눠 보냄, `dig`에 `long`을 적은 기기에만. 지운 줄 표시의 90일 정리는 코드에 없고 넣지 않음(까닭은 `docs/PROGRESS.md` "점검 묶음 7").

## 8. 단계 (Opus 스레드용, 한 번에 둘까지)

| 단계 | 내용 | 주로 고치는 곳 | 크기 |
|---|---|---|---|
| **L1 방** | 중계에 `LinkRoom`(wrangler 설정·한도·테스트) + 앱 `link/`(`LinkCode`, `LinkCrypto`, `WsClient`, `LinkClient`, `LinkWire`) + 설정 "내 Siren 기기"(켜기, 코드 만들기·입력, 기기 이름, 기기 목록, 새 코드) + 자가진단 줄 | `relay/`, `link/`(새), 설정 화면, 문자열 3개 언어 | M |
| **L2 넘기기·리모컨** | `LinkSession`, 넘김·붙기·돌려받기, `OutputDevice.Kind.SIREN`, `Outputs` 줄, `PlayRouter`의 세 번째 길, `LinkRemote`. Spotify·YouTube Music·공용 플레이리스트. 기기 곡은 6절 1번·3번만 | `link/`, `playback/PlayRouter.kt`, `output/Outputs.kt`, `state/PlayerState.kt`, `SirenApp.kt` | L |
| **L3 기기 간 동기화** | `rid`, `PlaylistMerge`, `doc` 주고받기, 처음 묶을 때 합치기, 기기 곡 줄, `SpotifySync` 짝 | `playlist/UnifiedPlaylists.kt`, `playlist/PlaylistMerge.kt`(새), `spotify/SpotifySync.kt` | M~L |
| **L3b 가사 연결·보정 동기화** | 곡마다 손으로 한 가사 연결(가사·번역 출처 고름)과 싱크 보정을 `doc`(열쇠 `ly:<곡>`)으로 맞춤. 곡별 값이라 합치기는 "더 나중에 고친 쪽". 옮겨도 되는 항목은 `SettingsBackup`이 가려 둔 목록(곡별 가사 파일, `SHARED`)에서 가사 연결·보정만 고름. 설정 값은 넣지 않음 | `lyrics/`의 연결·보정 저장하는 곳, `link/` | S~M |
| **L4 기기 곡 파일 보내기** (12-26 만듦) | 넘긴 곡을 보낸 기기의 파일로 재생, 그리고 "다른 기기로 보내기"로 파일을 옮겨 남기기(사용자 12-26 "로컬곡 사이렌 링크로 보내는건"). 만든 모습은 `docs/PROGRESS.md` | `core/siren-link/src/lane.rs`, `link/parcel.rs`, `ui/…/link/Giving.kt`, `ui/…/browse/GiveSheet.kt`, `local/KeptSongs.kt` | M |
| L5 (나중) | 직접 고른 커버 사진, 같은 Wi-Fi 직접 전송, PC판과 같은 말 쓰기 | - | - |

순서: L1 → (L2 ∥ L3: 고치는 파일이 겹치지 않음) → L3b → L4. 첫 테스트 빌드는 L1 + L2("YouTube Music 곡이 다른 Siren에서 이어 나옴").
폴백 모드(`ListFallback`)와 YouTube Music 재생 길은 **부르기만 하고 고치지 않는다**(사용자 12-13 "b108 걍험 아주 좋음").

**중계 배포**: `selftest-relay.yml`은 `claude/project-thread-nxjbhz` push 또는 수동 실행 때만 배포한다. 살아 있는 중계(자가진단이 쓰는 것)를 바꾸는
일이라 L1 코드 스레드가 **배포 전에 사용자에게 카드로 묻는다**. 기존 자가진단 경로는 건드리지 않고 테스트로 고정.

**테스트(지우거나 약하게 하지 않음, 새로 더함)**: `LinkCodeTest`(코드 ↔ 키 고정값), `LinkCryptoTest`(왕복, 한 바이트 바뀌면 거절, 되틀기 거절),
`WsClientTest`(테스트 안 서버 소켓과 악수·마스킹·ping·조각 프레임·닫기·다시 붙기), `LinkWireTest`, `LinkHandoffTest`(주인 셋의 `LinkSession` 만들기와 시작,
가짜 플레이어), `PlayRouterTest`에 리모컨 길, `OutputsTest`에 Siren 줄·중복 숨김, `PlaylistMergeTest`(순서 바꿔도 같음·두 번 합쳐도 같음·지운 줄·동시에 옮김),
`UnifiedPlaylistsTest`에 옛 파일 읽기, 중계 `relay/test`에 방 규칙(한도, 보관, `seq`).

**[실기기] 확인(각 빌드에서)**: 두 기기를 코드로 묶기 / 출력 목록에 서로 뜨고 Spotify 줄과 겹치지 않기 / YouTube Music 곡 넘기기와 위치 이어짐 /
Spotify 플레이리스트 넘기기(폴백 곡 포함) / 공용 플레이리스트 넘기기 / 리모컨에서 ⏯ ⏭ 탐색·다른 곡 누르기 / 돌려받기 / 받는 기기 화면이 꺼진 채 재생 /
한쪽 Wi-Fi·한쪽 데이터 / 공용 플레이리스트를 한쪽에서 고치면 다른 쪽에 뜸 / 비행기 모드에서 고친 뒤 합쳐짐 / 기기 곡이 없는 기기에서 재생(L4).

## 9. 질문 (하나씩)

1. ~~기기끼리 무엇까지 맞출지~~ **결정(사용자 카드 12-14 00:28 KST): "가사 연결·보정까지".** 공용 플레이리스트 + 앱 좋아요(L3)에 더해 곡마다 손으로 한
   가사 연결과 싱크 보정도 맞춘다(L3b). 설정은 기기마다 따로 둔다(화면 크기마다 가사 크기 등이 달라야 함, 옮길 때는 지금의 백업 파일).
   (버린 안: 플레이리스트·좋아요만 / 설정까지 전부.)
2. (L1 때, 코드 스레드가) 살아 있는 중계에 방 기능을 배포해도 되는지.
3. (L2 테스트 빌드 뒤) 리모컨 상태에서 좋아요·＋ 같은 버튼의 동작, 받는 기기에 "○○에서 넘겨받음" 알림을 띄울지.

## 10. 한계와 위험

- 받는 Siren이 켜져 있어야 한다(화면에 있거나 재생 중). 완전히 닫힌 기기는 못 깨운다.
- 명령이 서버를 거쳐 0.1~0.3초쯤 늦는다(어림, 실기기에서 잼).
- 받는 기기는 자기 계정으로 튼다: YouTube Music Premium 음질·Spotify Premium 여부는 받는 기기의 로그인에 달림.
- 직접 쓴 WebSocket 클라이언트의 버그 위험 → 테스트로 덮고, 안 되면 Ktor 모듈 추가를 사용자에게 물음.
- 무료 요금제 한도: 파일 보내기(L4)가 가장 많이 씀. 한도에 가까우면 같은 Wi-Fi 직접 전송(L5, Android 17에서 로컬 네트워크 권한 필요)을 앞당김.
- 통합 모드 로드맵과의 관계: `docs/UNIFIED_MODE_PLAN.md` 질문 4의 "건너뛰기"는 **Siren이 아닌 Connect 기기**(스피커, 공식 앱)에만 남는다.
  U3(앱 대기열 하나)이 되면 `LinkSession` 만들기가 주인 셋에서 하나로 줄고, U0의 `SongMatch`/`SongLinks`가 6절 1번의 같은 곡 찾기를 맡는다.
- PC판(사용자 "PC판 나중애 만들거야"): 방 프로토콜과 `LinkSession`을 순수 Kotlin·JSON으로 두어 PC판이 같은 방에 들어올 수 있게 한다.
