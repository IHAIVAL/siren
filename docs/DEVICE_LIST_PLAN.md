# 기기 목록 정리 계획

2026-12-26. 재생 화면의 기기 메뉴(소리가 나오는 기기를 고르는 목록)를 "한 기기에 한 줄"로 정리합니다.
이 문서는 원인과 할 일을 적은 지시서이고, 코드는 따로 코딩 스레드가 만듭니다.

- 기준: PC 줄 `claude/project-thread-h2ucww` `1a4ef51fb`(휴대폰 줄 `4ap90z`의 3.20.0을 다 품고 있음). 이 브랜치(`claude/project-thread-knvinj`)는 거기에 이 문서만 더한 것입니다.
- 들어갈 빌드: 휴대폰·태블릿 3.20.0 다음 테스트 빌드, PC 0.13.0 다음 빌드. 워치는 휴대폰의 목록을 그대로 받으므로 따로 할 일이 없습니다.
- 새 라이브러리 없음. 보안 규칙에 닿는 것 없음(링크로 보내는 값이 하나 늘 뿐이고, 링크는 지금처럼 암호화됨).
- 사용자 PC의 진짜 이름은 저장소 문서에 적지 않습니다. 아래의 `거실PC`, `MY-LAPTOP`은 지어낸 이름입니다.

## 1. 사용자가 본 것

사용자 12-26 20:17 KST, 탭 S10+의 테스트 앱 3.20.0 b211 스크린샷. 코디네이터가 세 가지를 짚었고 사용자가 "ㅇㅇ 그쪽 정리"라고 했습니다. 이어서 "아 갤북은 따로네": 노트북은 다른 PC와 별개의 기기이니 자기 줄을 그대로 갖습니다.

목록은 11줄이었습니다. 각 줄이 무엇이었는지(코드와 이름 규칙으로 확인):

| 보인 줄 | 실제로는 | 문제 |
|---|---|---|
| 이 태블릿 | 이 기기 | 없음 |
| 내 Siren 기기 | 제목 | 누를 수 있는 줄과 똑같이 생김. 누르면 메뉴만 닫힘 |
| (휴대폰 이름) | Siren 링크로 찾은 내 휴대폰 | 없음 |
| (폴드 이름) | Siren 링크로 찾은 내 폴드 | 없음 |
| `거실PC` + 휴대폰 아이콘 | Siren 링크로 찾은 내 PC의 Siren | PC인데 휴대폰 아이콘 |
| Web Player (Microsoft Edge) | 어딘가 열려 있는 Spotify 웹 페이지 | 쉬고 있는데 한 줄을 차지 |
| ✓ `Siren PC (6167)` + 휴대폰 아이콘 | **위의 `거실PC`와 같은 기기.** 그 PC의 Siren이 Spotify Connect에 올린 플레이어 | 한 기기가 두 줄, 휴대폰 아이콘 |
| `MY-LAPTOP` | 노트북에 깔린 Spotify 앱 | 없음(별개의 기기, 그대로 둠) |
| Siren Test + 휴대폰 아이콘 | 휴대폰의 "Soloist 시험" 앱이 올린 플레이어 | 스피커 종류인데 휴대폰 아이콘. 줄 자체는 그 앱을 끄면 사라지므로 할 일 없음 |
| Bluetooth 기기 찾기, Spotify 앱 열기 | 동작 | 없음 |

`Siren PC (6167)`이 `거실PC`라는 증명: PC의 Connect 이름은 `Pc.connectName`이 만드는데, Windows 이름이 영문·숫자·`-`·`_`가 아니면 `"Siren PC (%04X)"`에 `이름.hashCode() and 0xFFFF`를 넣습니다. 사용자 PC의 Windows 이름으로 계산하면 스크린샷의 네 글자와 똑같이 나옵니다(지어낸 `거실PC`로는 `6167`). 노트북은 이름이 영문이라 `Siren PC (MY-LAPTOP)`이 되므로 이 줄일 수 없습니다.

## 2. 원인

코드 위치는 기준 커밋의 것입니다.

**A. PC가 두 줄 (어느 빌드에도 고쳐지지 않음)**

1. `Outputs.rows`(`next/…/output/Outputs.kt`)는 링크의 기기가 알려 준 Spotify 기기 id(`Peer.spotifyDevice`)와 같은 Connect 기기만 목록에서 뺍니다.
2. PC는 그 id로 웹 플레이어 것만 알립니다: `PcLink.spotifyDevice = app.spotify.deviceId`(`desktop/…/link/PcLink.kt:28`, `app.spotify`는 `SpotifyPc`). 무손실(Soloist)을 쓰는 동안에는 `PcSpotifyDevice.begin(true)`가 `web.rest()`를 불러 그 id가 `null`이 되므로 PC는 빈 값을 알립니다.
3. PC의 웹 플레이어(종류 Computer)와 Soloist(종류 Speaker)는 이름은 하나(`Pc.connectName`)인데 id가 서로 다릅니다. id 하나로는 둘을 다 가릴 수 없습니다.
4. `Siren PC (…)`은 `DeviceNames.REGISTERED`(`Siren`, `Siren 테스트`, `Siren Next`)에 맞지 않아 "다른 Siren의 플레이어는 숨긴다"는 규칙에도 걸리지 않습니다.

**B. 휴대폰 아이콘 (원인 둘)**

1. 3.20.0의 `DeviceForm.Form`에는 `PC`가 없어서 링크가 알려 준 `"PC"`가 `PHONE`으로 떨어집니다. PC 줄의 `aa0c391f`가 이미 고쳤고 휴대폰 빌드에 아직 안 들어갔을 뿐입니다. 할 일 없음.
2. `DeviceForm.ofSirenName`은 이름이 `Siren`으로 시작하기만 하면 폴드나 탭이라는 말이 없을 때 `PHONE`을 돌려줍니다. 그래서 `Siren PC (…)`도 `Siren Test`도 휴대폰입니다. 어느 줄에도 고쳐지지 않았습니다. 목록뿐 아니라 재생 화면의 기기 이름표에도 같은 아이콘이 나옵니다.

**C. 제목이 줄처럼 보임 (휴대폰만)**

`next/…/PlayerMenus.kt`의 `output()`이 `Row.SirenHeader`를 보통 줄(`MenuEntry(link_title)`)로 넣고, `PopRow`는 모든 줄을 같은 높이·같은 글자·누를 수 있게 그립니다. "다른 기기가 없어요"와 "요청 한도" 안내(`Row.ConnectNote`)도 같은 식으로 누를 수 있는 줄입니다. PC의 메뉴는 이 제목을 이미 뺐습니다(`desktop/…/shell/PlayerMenus.kt`, `docs/DESIGN.md`의 12-26 규칙).

**D. 고치면서 같이 닫을 틈**

이 기기가 다른 Siren 자신의 플레이어를 Spotify Connect로 조종하는 중이면, 그 Connect 줄은 id로 숨겨지고 Siren 줄은 체크되지 않아 **아무 줄에도 체크가 없습니다**(`Row.Siren.current`는 링크로 조종 중이거나 이름이 링크 이름과 같을 때만 참).

**E. PC 앱의 기기 메뉴**

같은 `Outputs.rows`를 쓰므로 A(다른 PC가 두 줄)와 B-2(휴대폰 아이콘)가 똑같이 있습니다. C는 없습니다.

## 3. 정리한 뒤의 규칙

1. **한 기기는 한 줄.** 링크로 찾은 내 Siren이 있으면 그 기기의 Siren 자신의 Connect 플레이어는 줄이 되지 않습니다. 그 플레이어가 지금 소리를 내는 중이면 그 Siren 줄에 체크가 붙습니다.
2. **합치는 것은 증명되는 것만.** 잘못 합치면 진짜 기기 하나가 목록에서 사라지므로, 아래 셋 가운데 하나일 때만 합칩니다.
   - id: Connect 기기의 id가 그 Siren이 알린 id와 같음(지금도 있는 규칙).
   - 알린 이름: Connect 기기의 이름이 그 Siren이 알린 Connect 이름과 글자 그대로 같고, 그 이름을 알린 Siren이 목록에 **하나뿐**임.
   - 옛 PC 빌드(이름을 알리지 않는 0.13.0까지): 종류가 PC인 Siren의 링크 이름으로 PC의 이름 규칙을 그대로 계산한 값이 Connect 기기의 이름과 같고, 그런 Siren이 하나뿐임.
   나머지는 지금처럼 따로 둡니다. 같은 이름의 Siren이 둘이면 이름으로는 합치지 않습니다(id로만).
3. **별개의 기기는 그대로.** 다른 PC의 Spotify 앱(예: `MY-LAPTOP`)은 자기 줄입니다. 그 PC에서 Siren도 링크에 들어와 있으면 12-26의 기존 규칙(`d4ad9dd5`, 링크 이름과 Connect 이름이 같음)대로 그 PC의 Siren 한 줄이 됩니다. 어느 쪽이든 그 PC는 한 줄이고 다른 PC와 섞이지 않습니다.
4. **주인이 안 보이는 `Siren PC (…)`**(그 PC가 링크에 없음, 다른 Wi-Fi 등)은 지금처럼 Connect 줄로 남습니다. 휴대폰의 Siren 플레이어처럼 숨기지 않습니다. PC는 링크 없이도 Spotify로 고를 수 있어야 하기 때문입니다. 아이콘만 PC로 바뀝니다.
5. **아이콘.** `Siren PC` 또는 `Siren PC (…)`은 PC. 휴대폰·폴드·태블릿은 Siren이 실제로 올리는 이름(`DeviceNames.isRegistered`)일 때만 이름에서 읽고, 그 밖의 이름은 `Siren`으로 시작해도 Spotify가 알려 준 종류대로 그립니다(`Siren Test`는 스피커).
6. **제목 줄 없음.** 휴대폰의 목록도 PC처럼 한 목록입니다: 이 기기와 그 출력들, 내 Siren 기기, 다른 Spotify 기기, Bluetooth 기기 찾기, Spotify 앱 열기. 안내 문장은 누를 수 없는 작은 글로 그립니다.
7. **이름도 하나.** 소리가 내 Siren의 플레이어에서 나오는 동안 재생 화면의 기기 이름표는 목록의 그 줄과 같은 이름·같은 아이콘입니다(`Siren PC (6167)`이 아니라 `거실PC`).

사용자의 그 순간에 이 규칙을 적용하면 11줄이 7줄이 됩니다: 이 태블릿 / 휴대폰 / 폴드 / ✓ `거실PC`(PC 아이콘) / `MY-LAPTOP` / Bluetooth 기기 찾기 / Spotify 앱 열기. (`Siren Test`는 시험 앱이 켜져 있는 동안만 스피커 아이콘으로 한 줄 더.)
그림: 프로젝트 파일 `device-list/기기목록_정리.png`(진짜 앱 화면으로 만든 것. 사용자 PC 이름이 보이므로 저장소에는 넣지 않음).

## 4. 할 일

네 덩이이고 순서대로 합니다. S1이 가장 크고 나머지는 작습니다.

### S1. 한 기기 한 줄 (공용 목록 + 링크)

**S1-1. Siren이 자기 Connect 이름을 알립니다.**

- 코어 `core/siren-link`: `About`(`link.rs`)과 `Peer`(`wire.rs`)에 `spotify_name` 추가. 전선의 키는 `"spotifyName"`, 읽을 때 80자로 자름(`spotifyDevice`와 같은 방식). 쓸 때는 **비어 있지 않을 때만** 넣습니다(`put_if`, `files`와 같은 방식). 그래야 옛 빌드와 주고받는 글과 이미 적어 둔 골든 사례가 그대로입니다. `tell_of_me()`가 `About`의 값을 `Peer`에 옮깁니다.
- `core/siren-ffi/src/link.rs`: `Peer`에 `#[uniffi(default = "")] spotify_name`, `About`에 `spotify_name`.
- 골든: `golden/link/wire-peer.json`의 기존 사례는 바뀌면 안 됩니다. 이름이 있는 사례를 하나 더합니다. 코어 쪽 `core/siren-link/tests/golden.rs`의 `peer`, `peer_json`과 Kotlin 쪽(`next/src/test/…/golden/OtherTopics.kt`의 `link/wire-peer`, `link/old/LinkWire.kt`)이 새 값을 같이 알아야 합니다. 일부러 바꾼 것만 `GOLDEN_RECORD=1`로 다시 적습니다.
- `LinkHost`(`next/…/link/LinkHost.kt`)에 `val spotifyName: String`. `Link.about()`(`Link.kt:251`)이 넘깁니다.
  - 휴대폰 `PhoneLink`: `SpotifyWebDevice.connectName`(아직 정해지지 않았으면 빈 값).
  - PC `PcLink`: `Pc.connectName`.

**S1-2. PC는 지금 쓰는 플레이어의 id를 알립니다.**

- `PcLink.spotifyDevice`를 `app.device.deviceId.orEmpty()`로(`PcSpotifyDevice.deviceId`는 쓰는 중인 플레이어의 id, 없으면 마지막으로 안 것).
- 그 값이 바뀌는 때(무손실을 켜고 끔, 플레이어가 준비됨)에 다른 기기들이 새 값을 듣는지 확인합니다. 링크는 재생 상태가 바뀔 때만 자기 소개를 다시 보냅니다(`Link.install`의 `core.stateChanged()`). 그때 같이 가지 않으면 플레이어가 바뀌는 자리에서 `core.stateChanged()`를 한 번 부릅니다. 코어의 `hub.set_me`는 값이 달라졌을 때만 다시 보내므로 여러 번 불러도 됩니다.

**S1-3. PC의 이름 규칙을 한 곳으로.**

- `Pc.connectName(of)`의 계산을 공용 `DeviceNames`(`ui/…/spotify/DeviceNames.kt`)로 옮깁니다(예: `pcConnectName(windowsName)`). `Pc.connectName`은 그것을 부릅니다. 규칙은 한 글자도 바꾸지 않습니다(이미 쓰는 사람들의 Connect 이름이 바뀌면 안 됨). `%04X`는 `Locale.ROOT`.
- 같은 파일에 "PC의 Siren이 올린 이름인가"(예: `isPcName(name)`, `^Siren PC( \(.*\))?$`)도 둡니다. S2가 씁니다.

**S1-4. `Outputs`에 "이 Connect 기기의 주인" 규칙 하나.**

- 새 함수 하나(예: `ownerOf(id: String, name: String, sirens: List<Peer>): Peer?`)가 §3의 2번을 그대로 합니다: id가 같은 Siren, 없으면 알린 이름이 같은 Siren이 정확히 하나일 때 그 Siren, 없으면 이름을 알리지 않은 `form == "PC"`인 Siren 가운데 `DeviceNames.pcConnectName(p.name)`이 같은 것이 정확히 하나일 때 그 Siren. 이름 비교는 앞뒤 공백만 떼고 대소문자를 가립니다(Spotify는 올린 이름을 그대로 돌려줌).
- `rows()`:
  - 주인이 있는 Connect 기기는 줄이 되지 않습니다(지금의 `d.id !in sirenDevices`를 이 함수로 바꿈). 지금 소리가 거기서 나와도 줄이 되지 않고, 대신 주인의 줄이 체크됩니다.
  - `Row.Siren`의 체크: 링크로 조종 중(지금과 같음)이거나, Spotify로 조종 중인 기기의 주인이 이 Siren이거나, 그 기기의 이름이 이 Siren의 링크 이름과 같음(지금 있는 `on()` 규칙, Spotify 앱이 그 기기에서 재생 중).
  - `Row.Siren`에 "소리가 이 Siren 자신의 플레이어에서 난다"를 따로 실어 둡니다(예: `itself: Boolean`). 링크로 조종 중이거나 Connect 기기의 주인일 때 참, Spotify 앱이 재생 중일 때는 거짓.
- `pick(Row.Siren)`: `itself`이면 아무 일도 하지 않습니다(이미 거기서 나오는 중). 그 밖은 지금 그대로입니다: 그 기기의 Spotify 앱이 재생 중이면 넘기기(`Hand`), 여기 곡이 없고 저쪽에 곡이 있으면 리모컨(`Attach`), 아니면 넘기기.
- 12-26의 다른 규칙들(쉬는 웹 플레이어 숨김, 휴대폰 Siren 플레이어 숨김, "다른 기기가 없어요"를 내 Siren이 있으면 말하지 않음)은 그대로 둡니다.
- 휴대폰(`OutputPick.rows`)과 PC(`desktop/…/shell/PlayerMenus.kt`)는 부르는 방식이 그대로입니다. PC는 자기 자신의 플레이어를 이미 `app.device.owns`와 `Pc.isHere`로 뺍니다.

### S2. 아이콘

- `DeviceForm.ofSirenName(name)`: `DeviceNames.isPcName(name)`이면 `PC`. `DeviceNames.isRegistered(name)`이면 지금처럼 폴드·태블릿 낱말을 보고 없으면 `PHONE`. 그 밖은 `null`(그러면 `Outputs.connectGlyph`가 Spotify의 종류로 그림).
- PC 앱의 `PcApp.glyphOf(type)`는 `Outputs.connectGlyph`를 종류만으로 다시 쓴 것입니다. `Outputs.connectGlyph(o.type, o.name)`을 부르게 해서 구현을 하나로 합니다.
- **건드리지 않는 것:** `DeviceNames.isSirenName`을 쓰는 음질 판단(`ui/…/state/PlayerState.kt`의 `Quality.of`, `spotifyApp`)은 그대로 둡니다. 거기는 "Siren의 플레이어인가"를 묻는 것이고 아이콘과 상관없습니다.

### S3. 제목과 안내 (휴대폰)

- `next/…/PlayerMenus.kt` `output()`: `Row.SirenHeader`는 아무것도 넣지 않습니다(PC와 같음). `Row.ConnectNote`는 안내로 넣습니다.
- 안내는 누를 수 없고(눌러도 메뉴가 닫히지 않음) 작은 흐린 글입니다(팝오버 제목의 색 `popText2`, 13sp 안팎, 두세 줄까지). 체크 칸과 아이콘 자리를 비우지 않고 글 시작 선은 다른 줄의 이름과 맞춥니다.
- 구현은 하나로: `MenuEntry`(`ui/…/ui/GlassMenu.kt`)에 줄의 종류를 둡니다(예: `kind: ROW | HEAD | NOTE`). PC의 `menuHead`·`menuNote`(`desktop/…/design/Menus.kt`)는 지금 `run` 람다가 같은지로 가려내는데, 이 종류를 쓰도록 바꿉니다. PC의 모양은 바뀌지 않아야 합니다. 공용 `PopRow`는 `NOTE`와 `HEAD`를 누를 수 없게 그립니다.
- 모델의 `Row.SirenHeader`, `Row.ConnectHeader`는 이제 아무도 쓰지 않으면 지웁니다(쓰는 테스트는 같은 뜻으로 고쳐 씀: 줄의 순서를 보는 테스트이므로 약해지지 않음).
- `docs/DESIGN.md`의 기기 메뉴 규칙(지금은 PC 항목 아래에 있음)에 "휴대폰·태블릿도 같은 한 목록이고 제목 줄이 없다, 한 기기는 한 줄이고 무엇을 합치는지는 `Outputs.ownerOf`"를 더합니다.

### S4. 이름표

- `Outputs.label(output, systemRoute, phone)`에 내 Siren들을 넘길 수 있게 합니다(기본값 빈 목록). Spotify로 조종 중인 기기의 주인이 있으면 `OutputLabel(주인의 링크 이름, sirenGlyph(주인의 form))`.
- 부르는 곳: 휴대폰의 `outputLabel`(`next/…/PlayerOutputs.kt`)과 워치 창구(`next/src/watch/…/SirenWatch.kt`의 `output`)가 `app.link.peers.value`를 넘깁니다. 링크의 기기가 바뀌면 이름표도 다시 그려져야 합니다(워치는 이미 `outputsChanged`가 `link.peers`를 봄).
- PC의 `PcApp.output()`도 같은 함수로 이름과 아이콘을 정합니다(링크가 짝지어져 있을 때의 `link.peers`).
- **건드리지 않는 것:** 음질 줄과 그 팝오버의 "○○ 리모컨" 글, 신호 경로 카드, 자가 진단은 이번에는 Spotify가 준 이름 그대로 둡니다(공용 화면이 재생 상태의 이름을 직접 읽는 곳들이라 범위가 커짐, §8).

## 5. 테스트

고친 버그마다 되돌아오지 않게 하는 테스트를 하나씩 둡니다. 기존 테스트는 지우거나 약하게 하지 않습니다(S3에서 제목 줄이 빠지는 것만 같은 뜻으로 고쳐 씀).

`OutputsTest`(공용 모델):
1. PC인 Siren 하나와, 그 PC의 웹 플레이어(Computer)와 Soloist(Speaker)가 같은 이름·다른 id로 Connect에 있을 때: PC는 한 줄(Siren 줄)이고 Connect 줄은 없다. id만 알린 경우, 이름만 알린 경우, 둘 다 알린 경우 각각.
2. 그 가운데 어느 플레이어로 Spotify 조종 중이든 Siren 줄이 체크되고, 체크된 줄은 정확히 하나다(D의 틈).
3. 그 줄을 고르면 아무 일도 없다. Spotify 앱이 그 기기에서 재생 중일 때의 `Hand`와 링크로 조종 중일 때의 빈 목록은 그대로다.
4. 같은 Connect 이름을 알린 Siren이 둘이면 이름으로는 합치지 않는다(Connect 줄이 남음). id가 맞는 쪽은 합친다.
5. 이름을 알리지 않는 옛 PC: 링크 이름이 한글일 때(계산한 `Siren PC (XXXX)`)와 영문일 때(`Siren PC (이름)`) 합친다. 링크 이름을 사용자가 바꿔서 계산이 안 맞으면 합치지 않고 두 줄로 남는다(지금과 같음, 사라지는 기기 없음).
6. 주인이 없는 `Siren PC (X)`는 Connect 줄로 남고 PC 아이콘이다. 휴대폰의 `Siren 테스트 (…)`는 지금처럼 숨는다.
7. 다른 PC의 Spotify 앱(종류 Computer, 이름이 어느 Siren과도 무관)은 자기 줄로 남는다(사용자 "갤북은 따로").
8. `label`: Connect로 조종 중인 기기의 주인이 있으면 주인의 이름과 PC 아이콘, 없으면 지금과 같다.

`DeviceFormTest`: `Siren PC`, `Siren PC (ABCD)`, `Siren PC (MY-LAPTOP)`은 PC. `Siren Test`는 `null`(종류 Speaker면 스피커 아이콘). 기존 사례(`Siren Next (갤럭시 탭 S10+)`, `Siren 테스트 (…Fold…)`, `Siren`)는 그대로.

`DeviceNames`: `pcConnectName`의 세 갈래(빈 이름, 영문 32자 이하, 그 밖)가 지금 `Pc.connectName`의 값과 같다. 한글 이름 하나는 값을 박아 둔다(`거실PC` → `Siren PC (6167)`).

휴대폰 메뉴(Robolectric): 내 Siren이 있을 때 기기 메뉴의 줄에 `link_title` 글이 없다. "다른 기기가 없어요"는 누를 수 없고 눌러도 메뉴가 열려 있다. 메뉴를 그리는 화면 테스트가 아직 없으므로(`DeviceShotTest`는 재생 화면만) 메뉴가 열린 그림 한 장을 `build/outputs/ui-screens/`에 남기는 테스트를 더합니다.

PC(`desktop`): 무손실을 켠 상태에서 `PcLink.spotifyDevice`가 Soloist의 id이고 `spotifyName`이 `Pc.connectName`이다(`SoloistAppTest`의 가짜 Soloist로). 같은 파일의 기기 메뉴 테스트(12-26 "the list has this PC first, each device once…", 줄 이름과 체크를 비교함) 옆에 하나 더: 링크로 짝지은 다른 PC가 있고 Spotify의 기기 목록에 그 PC의 `Siren PC (…)`가 Computer와 Speaker로 둘 있을 때 메뉴에 그 PC가 한 줄이고, 그 플레이어가 재생 중이면 그 줄이 체크된다. `menuHead`·`menuNote`의 모양은 기존 화면 테스트가 그대로 통과한다.

코어: `Peer`의 `spotifyName` 왕복, 빈 값이면 키가 없음, 80자 자르기. `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo test`.

## 6. 손대지 않는 것

- 재생을 옮기는 규칙: 사용자가 고를 때만 옮깁니다. 이 작업은 목록에 무엇이 보이는지만 바꾸고, 체크된 줄을 다시 눌렀을 때 "아무 일 없음"이 하나 늘 뿐입니다.
- PC의 Connect 이름 자체(`Siren PC (…)`). 바꾸면 Spotify 쪽에 새 기기로 보입니다.
- `Siren Test` 줄: 시험 앱의 것이고 Siren의 코드가 아닙니다.
- `Web Player (…)`: 쉬는 동안 숨기는 것은 PC 줄(`40c39897a`)에 이미 있습니다.
- 휴대폰의 Now Bar·미디어 카드에 쓰는 기기 이름(`claude/project-thread-79jnfw`의 `output/RemoteRoute.kt`, 아직 이 줄에 없음): 그 브랜치가 합쳐질 때 빌드 스레드가 같은 `ownerOf`를 쓰게 맞춥니다. 여기서는 고치지 않습니다.
- PC의 무손실을 다른 기기에서 조종하는 방식은 스레드 "Fix controls during PC lossless"의 일입니다. 그쪽이 `PcLink`나 `Outputs.rows`를 고치면 서로 맞춥니다.

## 7. [실기기] 확인 (사용자에게 물을 것)

새 휴대폰 빌드와 새 PC 빌드가 둘 다 있어야 1–3이 완전합니다. 휴대폰만 새 빌드여도 1은 됩니다(옛 PC는 이름 계산으로 합침).

1. PC에서 Siren으로 Spotify 곡을 틀고 태블릿의 기기 메뉴를 엽니다: PC가 한 줄이고 PC 아이콘이며 체크되어 있는지. `Siren PC (…)` 줄이 따로 없는지.
2. PC에서 무손실(Soloist)을 켠 채로 같은 것: 그대로 한 줄인지.
3. 재생 화면 아래의 기기 이름이 목록의 그 줄과 같은 이름·아이콘인지.
4. 노트북의 Spotify 앱은 자기 줄(PC 아이콘)로 남아 있는지, 고르면 지금처럼 그리로 옮겨 가는지.
5. "내 Siren 기기" 줄이 없는지. 다른 기기가 하나도 없을 때의 안내를 눌러도 메뉴가 닫히지 않는지.
6. PC 앱의 기기 메뉴에서 다른 PC가 한 줄인지(PC가 두 대 켜져 있을 때).

## 8. 제안 (이번 범위 밖, 승인 뒤에)

- 음질 줄과 "○○ 리모컨" 글에도 주인의 이름 쓰기: 재생 상태(`OutputDevice`)에 "보여 줄 이름"을 따로 실어야 해서 공용 화면 여러 곳이 바뀝니다.
- 체크된 PC 줄을 눌렀을 때 Spotify 조종을 링크 조종으로 바꾸기: 조종 방식이 달라지는 일이라 무손실 조종 스레드의 결론을 본 뒤에.
- 기기 줄과 동작 줄(Bluetooth 기기 찾기, Spotify 앱 열기) 사이의 가는 선.
