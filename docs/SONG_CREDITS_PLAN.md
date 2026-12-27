# 곡을 만든 사람들과 샘플·커버: 재 본 것과 지시서

- 사용자(2026-12-27, Spotify의 SongDNA 이야기 끝에): "일단 뭐 이거라도 참고해보지". 참고할 것은 공개 프로젝트 `Bazhart/song-dna`(MIT)의 **방식**입니다: ISRC로 MusicBrainz에서 곡을 찾아 만든 사람들과 샘플·커버 관계를 읽음. 코드는 가져오지 않습니다(README와 요청 주소만 읽음).
- 기준: `claude/project-thread-4ap90z` @ `422fb98be`. PC 줄(`claude/project-thread-h2ucww`)도 같은 곡 정보 화면(`ui/…/ui/SongInfo.kt`)을 씁니다. 경로는 `…/com/oneuibook/siren/next/` 아래.
- 이 문서는 계획입니다. 앱 코드는 바꾸지 않았습니다. 재는 일은 사용자의 PC 브라우저에서 MusicBrainz와 Deezer의 공개 주소로 했고, 요청에 사용자나 프로젝트에 관한 것은 넣지 않았습니다.
- 코드는 Opus(보통 작업, medium). 새 라이브러리 없음. 새 호스트 하나: `musicbrainz.org`(계정·키·쿠키 없이 읽기만). 버전과 빌드는 빌드하는 쪽이 정합니다.
- 그림(실제 화면 코드로 그린 것, KICK BACK의 실제 답): `/mnt/project-files/song-credits/kickback_cards.png`. 왼쪽이 처음 모습, 오른쪽이 "더 보기"를 누른 뒤. 그린 코드는 `/mnt/project-files/song-credits/src/`에만 있고 합치지 않습니다.
- 테스트에 쓸 실제 답 4개: `/mnt/project-files/song-credits/fixtures/`(8번).

## 1. 재 본 것 (MusicBrainz, 80곡, 2026-12-27)

사용자가 듣는 종류로 골랐습니다: 일본 56곡(Vaundy 12, 米津玄師 8, ヨルシカ 6, King Gnu 6, 藤井風 6, 그 밖 18), 한국 12곡, 서양 12곡.

| 곡 정보에 나올 것 | 일본 56곡 | 한국 12곡 | 서양 12곡 |
|---|---|---|---|
| 작사·작곡 | 55 (98 %) | 9 (75 %) | 12 (100 %) |
| 편곡 | 35 (63 %) | 5 | 2 |
| 프로듀서 | 21 (38 %) | 4 | 10 (83 %) |
| 연주자(악기별) | 29 (52 %) | 4 | 5 |
| 믹싱·녹음 | 23 (41 %) | 3 | 9 (75 %) |
| 이 곡에 쓰인 샘플 | 1 | 0 | 4 |
| 다른 아티스트가 부른 버전 | 42 / 49 (86 %) | 5 / 10 | 10 / 12 |
| 아무것도 없음 | 1 | 3 | 0 |

- **일본 곡이 잘 나옵니다.** 작사·작곡은 거의 전부, 편곡은 셋 중 둘, 연주자와 엔지니어는 절반쯤. 米津玄師·藤井風·King Gnu의 큰 곡은 악기별 연주자와 믹싱·녹음까지 있습니다. 한국 곡은 넷 중 하나가 비어 있습니다.
- **샘플은 드뭅니다.** 일본 곡은 KICK BACK(モーニング娘。의 「そうだ! We're ALIVE」) 하나뿐이었고, 서양 힙합·팝에서만 셋 중 하나꼴입니다(Stronger → Daft Punk, First Class → Fergie, Paint The Town Red → Dionne Warwick, Not Like Us 둘).
- **커버는 많지만 순서를 매길 근거가 없습니다.** 인기도가 없어서 오르골·8비트 커버와 유명한 커버가 섞여 나옵니다. 그래서 처음에는 셋만 보여 줍니다.
- **곡 찾기**: ISRC가 있으면 46곡 중 46곡을 찾았습니다(100 %). ISRC 없이 제목과 아티스트로 찾아도 70곡 중 68곡(97 %)이었고, 놓친 둘은 표기 차이(Hachikō의 장음 기호, 붙임표의 종류)입니다. YouTube Music 곡처럼 ISRC가 없는 곡도 됩니다. 다만 같은 제목의 다른 녹음이 흔합니다(재녹음, 라이브, 영상, replica 판, 리믹스). 길이로 가려야 합니다(3번).
- **MusicBrainz는 자주 "지금 바쁨"(503)으로 답합니다.** 725번 중 약 58 %. 1.2초 간격이든 2.5초 간격이든 같았으므로 우리 속도 탓이 아닙니다. 브라우저로 쟀기 때문에 앱 이름을 밝힌 요청에서도 그런지는 재지 못했습니다. 앱은 다시 묻기와 "실패는 저장하지 않기"가 꼭 있어야 합니다(4번).
- `isrc/{ISRC}`는 관계를 같이 주지 않습니다(`inc`에 관계를 넣으면 400). 그래서 새 곡 하나에 요청이 셋입니다.

## 2. Genius

재지 못했습니다. 재는 데 쓴 브라우저는 사용자가 직접 말한 사이트만 열 수 있는데 Genius는 사용자가 말한 적이 없습니다. 아래는 코드와 문서로 아는 것입니다.

- Genius의 곡 답에는 샘플, 인터폴레이션, "이 곡을 샘플링한 곡", 프로듀서, 작사·작곡이 있습니다. 강한 곳은 서양 힙합·팝의 샘플이고, 일본 곡의 관계는 얇을 것으로 봅니다(추정).
- 토큰: `song-dna`는 Genius 공식 API를 서버에 둔 토큰으로 부릅니다. Siren에는 서버가 없습니다.
  - 앱에 토큰을 넣기: 공개 APK에서 그대로 새고 약관에도 어긋납니다. 하지 않습니다.
  - 사용자가 자기 토큰을 설정에 넣기(`SecureVault`): 친구들이 각자 Genius 개발자 계정을 만들어야 합니다. 권하지 않습니다.
  - 토큰 없이: Siren은 이미 한국어 번역 가사를 Genius 사이트의 답(`genius.com/api/songs/{id}`, `core/siren-lyrics/src/find/genius.rs`)에서 읽고 있고, 같은 답에 위의 관계가 들어 있습니다. 새 호스트도 토큰도 필요 없습니다. 다만 약관이 긁어 가기를 막는다는 점은 가사 때와 같습니다(사용자 12-01 결정, 공개 배포 전에 다시 볼 것).
- 권고: **1차는 MusicBrainz만.** Genius는 샘플 칸을 서양 곡에서 채워 줄 뿐이고 일본 곡에는 보탬이 작을 것으로 봅니다. 넣는다면 "토큰 없이"의 길로, 재 본 뒤에 따로 단계(CR3)로. 사용자에게 한 번 물었습니다.

## 3. 무엇을 보여 주나

곡 정보(`SongInfo.kt`)의 "크레딧" 카드 자리에 카드 둘. 폰, 태블릿, PC가 같은 화면 코드라 한 번 만들면 셋 다 나옵니다.

### 3.1 "만든 사람들" (지금의 "크레딧" 카드를 바꿈)

- 줄: 왼쪽에 역할(112dp, 지금의 `Pair`와 같은 글자), 오른쪽에 이름들. **이름 하나하나가 누를 수 있는 글자**입니다(한 글 안의 링크로. 줄바꿈과 높이가 보통 글과 같음).
- 순서(없는 줄은 없음):
  1. 작사·작곡(작사와 작곡이 같은 사람들이거나 MusicBrainz가 `writer`로만 적었을 때), 아니면 작사, 작곡
  2. 편곡, 프로듀서, 보컬, 코러스
  3. 연주: 악기 이름이 역할 자리에 옴(기타, 베이스, 드럼, 키보드…). 한 사람이 두 악기면 두 줄
  4. 프로그래밍, 믹싱, 녹음, 엔지니어, 마스터링
- 줄이 6개를 넘으면 1과 2만 보이고 "더 보기"(지금의 `np_more`/`np_less`)로 나머지를 엽니다. 6개까지는 다 보입니다.
- 한 줄 안의 이름 순서: 이 곡의 아티스트가 먼저, 나머지는 MusicBrainz가 준 순서. 같은 사람은 한 줄에 한 번.
- 이름은 MusicBrainz의 아티스트 이름 그대로(`artist.name`). 번역하거나 로마자로 바꾸지 않습니다.
- 맨 아래에 "MusicBrainz 제공"(지금의 `From` 글자).
- 역할과 악기의 표(재 본 80곡에 나온 것 전부):

| MusicBrainz | 줄 |
|---|---|
| 작품의 `composer` / `lyricist` / `writer` | 작곡 / 작사 / 작사·작곡 |
| `arranger`, `instrument arranger`, `vocal arranger`, `orchestrator`, 작품의 `arranger` | 편곡 |
| `producer` | 프로듀서 |
| `vocal`: 속성 없음, `lead vocals`, 그 밖 | 보컬 |
| `vocal`: `background vocals` | 코러스 |
| `instrument`: 속성이 악기 | 그 악기 |
| `performer`(악기 없음) | 연주 |
| `programming` / `mix` / `recording` / `engineer` / `mastering` | 프로그래밍 / 믹싱 / 녹음 / 엔지니어 / 마스터링 |
| 그 밖(`instrument technician`, `misc`, `video director`, `editor`, `mix-DJ`, `phonographic copyright`, `field recordist` …) | 보여 주지 않음 |

  악기 이름은 세 언어 문자열로: guitar, electric guitar, acoustic guitar, bass·bass guitar·electric bass guitar(셋 다 "베이스"), double bass, drums (drum set), percussion, piano, Rhodes piano, keyboard, synthesizer, bass synthesizer, organ, violin, viola, cello, strings, flute, trumpet, trombone, saxophone, drum machine, talkbox, other instruments("그 밖의 악기"). 표에 없는 악기는 MusicBrainz의 영어 이름 그대로 보여 줍니다(지어내지 않음).

- **지금의 줄(YouTube Music의 크레딧, 파일 태그의 작곡가)과의 관계**: MusicBrainz가 한 줄이라도 주면 MusicBrainz의 줄만 보이고 출처도 그것 하나입니다. 아무것도 못 받았으면(없음, 실패, 꺼 둠) 지금 그대로입니다. 섞지 않습니다(역할 이름이 서로 달라 같은 사람이 두 번 나옴).
- 카드 이름은 한국어만 "크레딧" → "만든 사람들"(`np_info_song_credits`). 영어 "Credits", 일본어 "クレジット"는 그대로.

### 3.2 "샘플·커버" (바로 아래, 새 카드)

묶음 넷, 있는 것만. 하나도 없으면 카드가 없습니다.

1. **이 곡에 쓰인 샘플**: 녹음의 `samples material`, 방향 forward. 줄 = 곡 제목(굵게) + 아티스트.
2. **이 곡을 샘플링한 곡**: 같은 관계, backward. 셋까지 + "N개 더 보기".
3. **리믹스**: `remix` backward 중 **아티스트 표기에 이 곡의 아티스트가 든 것만**(공식 리믹스는 원곡 아티스트 이름으로 올라옴. 남이 만든 부틀렉은 빠짐). 셋까지 + 더 보기.
4. **다른 아티스트의 버전**: 작품(work)의 `performance` 중 아티스트 표기에 이 곡의 아티스트가 없는 것. 줄 = 아티스트(굵게), 그 아래는 제목이 이 곡과 다를 때만 제목, 그리고 "라이브"·"연주곡"(속성 `live`·`instrumental`). 순서: 스튜디오 버전, 라이브와 영상, 연주곡. 그 안에서는 MusicBrainz가 준 순서. 셋까지 + "N개 더 보기"(누르면 그 자리에서 다 열림).

- 보여 주지 않는 관계: `mashes up`, `DJ-mix`, `karaoke`, `music video`, `edit`, `a cappella`, `commentary`, 작품끼리의 `lyrical quotation`·`other version`·`based on`. 서양 곡 하나에 매시업이 스무 개씩 달려 있습니다.
- 이 곡이 남의 곡을 부른 것일 때(녹음의 `performance`가 전부 `cover`): 4번 대신 **"원곡"** 한 줄. 작품의 `performance` 중 `cover`가 아닌 것의 아티스트. 여럿이면 보여 주지 않습니다.
- 맨 아래 "MusicBrainz 제공". 커버 그림은 없습니다(MusicBrainz의 이 답에는 그림이 없고, 맞는지 모르는 그림을 찾아 붙이지 않음).

### 3.3 누르면

- 사람 이름: 플레이어를 떠나 **Siren의 검색이 그 이름으로** 열립니다(`BrowseModel`의 `search.type(…)`과 검색 탭 고르기, `pickSongsFor`가 하는 것과 같은 길). 지금 고른 소스의 검색입니다.
- 곡 줄(샘플, 리믹스, 커버): 검색이 "제목 아티스트"로 열립니다.
- 맞는 곡을 Siren이 골라서 바로 틀지 않습니다. 고르는 것은 사용자입니다.

### 3.4 언제 묻나

- 그 곡의 곡 정보를 **열었을 때만**(`SongInfoLoad.run`의 새 갈래). 열려 있는 동안 곡이 바뀌면 새 곡을 묻습니다. 미리 받아 두는 일(재생 대기열, 미리 만들기)에는 넣지 않습니다.
- 저장된 답이 있으면 첫 화면부터 그것이 보이고 아무것도 묻지 않습니다.
- 처음 여는 곡은 1초에서 수 초 뒤에 옵니다. 그동안은 지금의 카드(YouTube Music·태그의 줄)가 보이다가 답이 오면 그 자리에서 바뀝니다(높이는 부드럽게). "샘플·커버" 카드는 커버까지 다 알았거나 그 요청이 끝내 안 됐을 때 한 번에 나옵니다(`Shown`).
- 설정 스위치 하나: "곡 정보에 만든 사람들 보기"(`Looks`에 `INFO_CREDITS`, 기본 켬, `info_ytm` 옆. PC 설정에도). 설명 글: 곡 정보를 열 때 그 곡의 ISRC나 제목·아티스트를 MusicBrainz에 묻는다는 것. 끄면 묻지 않고 지금의 카드 그대로.

## 4. 어떻게 읽나 (코어)

새 모듈을 Rust 코어에. 곡 견주기(`same_artist`, `version_mismatch`, `whole_title`, `written_otherwise`)와 `Http`·`Clock`·`only_on`·`hold`가 `siren-lyrics`에 있으니 그것을 **복사하지 않고 쓸 수 있는 자리**에 둡니다(권고: `core/siren-lyrics/src/credits/`, `find/isrc.rs`와 같은 짜임. 크레이트 이름과 안 맞는 것이 걸리면 `siren-sources`에 두고 의존을 하나 더하는 것도 됨). JSON은 `siren_text::json`, 요청은 `siren-net`으로만. 창구는 `siren-ffi`, Kotlin 쪽은 `IsrcFind.kt`처럼 얇게.

### 4.1 요청 (새 곡 하나에 셋, 많아야 넷)

1. **녹음 찾기**
   - ISRC를 이미 알면(Spotify 곡의 저장된 `/tracks/{id}` 답, 좋아요 목록, `IsrcFind.saved`): `GET https://musicbrainz.org/ws/2/isrc/{ISRC}?inc=artist-credits&fmt=json`. ISRC를 알려고 Deezer에 새로 묻지는 않습니다.
   - 모르거나 404면: `GET …/ws/2/recording?query=recording:"{제목}" AND artist:"{아티스트}"&limit=10&fmt=json`. 제목은 "(feat. …)" 같은 꼬리를 뗀 것.
   - 받아들이는 녹음: 아티스트가 같고, `video`가 아니고, 길이가 곡과 3초 안이고(곡의 길이를 알 때), 제목이 같거나 같은 제목의 다른 표기이고, 판이 어긋나지 않음(라이브, 리믹스, 연주곡…). 길이가 없는 후보는 ISRC로 온 것만 받습니다.
   - 둘까지 고릅니다. 검색에서는 ISRC가 있는 것, 그다음 먼저 나온 것(`first-release-date`).
2. **녹음 읽기**: `GET …/ws/2/recording/{id}?inc=artist-credits+isrcs+artist-rels+work-rels+work-level-rels+recording-rels&fmt=json`. 첫째를 읽고, 거기에 사람 관계가 하나도 없고 둘째가 있으면 둘째도 읽어 합칩니다.
3. **작품 읽기**(커버): 녹음의 `performance` 관계 중 `cover` 속성이 **없는** 첫 작품. `GET …/ws/2/work/{id}?inc=recording-rels+artist-credits&fmt=json`.

- 작사·작곡은 그 작품의 것만. **`cover` 속성이 붙은 작품의 사람은 쓰지 않습니다**(실제 답: KICK BACK의 녹음에 누군가 패러디 편곡 작품을 `cover`로 걸어 두어서, 가리지 않으면 "房"이 작사·작곡으로 나옴). 전부 `cover`면 그 곡은 커버이고 그 작품의 사람을 씁니다.
- 받아들이지 못한 녹음의 것은 아무것도 보여 주지 않습니다. 비슷한 곡에서 짐작해 채우지 않습니다.

### 4.2 예의와 실패

- 호스트는 `musicbrainz.org` 하나, https만(`only`). 쿠키, 키, 계정 없음. 보내는 것은 ISRC나 제목·아티스트뿐.
- 앱 전체에서 **한 번에 하나, 앞 요청이 끝나고 1.1초 뒤에**(문 하나: 코어의 전역 잠금과 시계. MusicBrainz의 규칙은 초당 하나).
- `User-Agent`는 이 요청에만 따로: `Siren/{앱 버전} ( https://github.com/IHAIVAL/siren )`. MusicBrainz가 앱 이름과 연락할 곳을 요구합니다. 기본값(기기 이름이 든 Dalvik 문자열)은 보내지 않습니다. **저장소 주소를 넣을지는 코디네이터가 정합니다**(공개된 주소이지만 밖으로 나가는 값). 빼면 `Siren/{앱 버전}`만.
- 503(바쁨)이나 답 없음: 2초, 4초 뒤 다시(요청 하나에 세 번까지, `Retry-After`가 있으면 그만큼, 10초까지만). 그래도 안 되면 그 단계에서 멈추고 **받은 데까지만 보여 줍니다**. 다음에 열면 멈춘 단계부터 다시 묻습니다(10분 안에는 다시 묻지 않음).
- 그 밖의 답(400, 404, 깨진 JSON): 404는 "없음", 나머지는 실패. 화면에는 아무 말도 없습니다(카드가 지금 그대로일 뿐).

### 4.3 저장

- 곡마다 파일 하나, 캐시 폴더 `song_credits/`(`YtmFactsKeep`의 짜임: 날짜, 개수 한도). 열쇠는 ISRC, 없으면 곡의 id.
- 다 받은 답 30일. "MusicBrainz가 답했고 맞는 녹음이 없음" 3일. 실패는 저장하지 않음. 중간까지 받은 것(녹음 id, 사람들)은 저장하고 남은 단계만 다시.
- 500개까지. 저장하는 것은 화면에 필요한 것(줄, 묶음, MusicBrainz id)이지 답 전체가 아닙니다.
- 백업, 링크, 리포트에 넣지 않습니다. 자가 진단에 한 줄(몇 번 물었고 몇 번이 바쁨이었는지, 마지막 결과): 503이 실제로 얼마나 오는지 이것으로 압니다.

## 5. 단계

| 단계 | 내용 | 커밋 |
|---|---|---|
| **CR1** | 코어: 읽기, 고르기, 문(1.1초), 다시 묻기, 저장, UniFFI 창구 | 하나 |
| **CR2** | 화면: 카드 둘, 누르면 검색, 스위치, 문자열 세 언어, PC 설정, 자가 진단 한 줄 | 하나 |
| CR3 (나중, 사용자가 정하면) | Genius의 샘플·인터폴레이션을 "토큰 없이"의 길로 보태기. 먼저 재 볼 것 | |
| CR4 (나중, 제안) | 사람을 누르면 그 사람이 만든 곡들의 페이지(MusicBrainz의 아티스트 관계). 검색으로 충분한지 써 본 뒤에 | |

CR1과 CR2는 한 스레드가 이어서 합니다. 폰 줄(`4ap90z`) 위에서 만들고, PC 줄은 빌드하는 쪽이 합칠 때 같이 받습니다(화면 코드가 공용이라 PC에서 따로 만들 것은 설정 한 줄).

## 6. 테스트 (지금은 실패해야 함)

코어(8번의 실제 답으로):

- `recording_kick_back.json` → 줄이 순서대로: 작사·작곡 米津玄師 / 편곡 米津玄師, 常田大希 / 프로듀서 米津玄師, 常田大希 / 보컬 米津玄師 / 코러스 halca / 기타 常田大希 / 베이스 常田大希 / 드럼 石若駿 / 오르간 宮川純 / 바이올린 常田俊太郎 / 첼로 村岡苑子 / 그 밖의 악기 放生多加男, 石川猛 / 믹싱 小森雅仁 / 녹음 安中龍磨, 小森雅仁. **房, 北村優一(드럼 테크니션)은 없음.** 연주 줄의 악기 순서는 3.1의 표 순서.
- 같은 답 → 쓰인 샘플 1(「そうだ! We’re ALIVE」, モーニング娘。), 리믹스 3, `music video`는 없음. 고를 작품은 `c81cf639…`(`cover`가 붙은 `5e0c26b1…`이 아님).
- `work_kick_back.json` → 다른 아티스트의 버전 14. 앞의 셋은 Studio Megaane, J‐POP CHANNEL PROJECT, Unnämed. Sou와 Rosco Graves(라이브)와 Dizzy…(영상)는 스튜디오 버전 뒤, Piano Echoes(연주곡)는 맨 뒤. 米津玄師 자신의 셋(원곡, 영상, ANIME edit)은 없음. "Dizzy, Bibi, Airi & Erina"처럼 이음말로 이은 표기, 길이가 `null`인 것도 읽힘.
- `search_kaiju_no_hanauta.json` + 곡(怪獣の花唄, Vaundy, 224초) → `ffa02d1d…`만. 235초면 `54d15780…`(2026년 재녹음). 제목이 "怪獣の花唄 - replica -"면 `f40c38ac…`. "Vaundyが語る…"는 어느 때도 아님.
- `isrc_JPU902203702.json` → `d3b47582…`. ISRC 조회가 404면 검색으로 넘어감.
- 문: 요청 둘 사이가 1.1초 이상(시계를 넣어서). 503 두 번 뒤 성공하면 답이 옴. 세 번 다 503이면 실패이고 **저장된 것이 없음**. 사람들까지 받고 작품에서 실패하면 사람들은 저장되고, 다음에는 작품만 묻음.
- 저장: 받은 뒤 다시 부르면 요청 0. "없음"은 3일 뒤 다시 물음.
- 호스트: `http://musicbrainz.org/…`, `https://evil.example/musicbrainz.org/` 거절(`tempo.rs`의 `deezer_only`처럼). 요청에 쿠키·인증 헤더 없음, `User-Agent`가 정한 그것.

화면(`SongInfoPanelTest`, `SongInfoLoadTest`의 짜임, 가짜 답으로):

- "만든 사람들" 카드가 "크레딧"이 있던 자리(아티스트·함께한 아티스트 다음, 수록 앨범 앞)에 있고, 그 바로 아래에 "샘플·커버".
- 줄이 7개 이상이면 앞의 줄과 "더 보기", 누르면 전부와 "접기". 6개면 단추 없음.
- MusicBrainz가 준 것이 없으면 지금의 줄과 지금의 출처 글(`np_from_ytm` 등). 준 것이 있으면 YouTube Music의 줄은 없고 출처는 "MusicBrainz 제공" 하나.
- 묶음이 다 비면 "샘플·커버" 카드가 없음. 커버 14개면 셋과 "11개 더 보기".
- 이름을 누르면 플레이어를 떠나고(`leave` 1번) 검색어가 그 이름. 곡 줄은 "제목 아티스트".
- 곡 정보를 연 적 없는 곡은 묻지 않음. 닫았다 다시 열면 요청 0. 스위치를 끄면 요청 0이고 카드는 지금 그대로.
- 문자열: 새 것은 `values`, `values-ko`, `values-ja` 셋 다.
- PC: 오른쪽 패널에 같은 카드가 나오고(좁은 폭에서 이름이 줄바꿈됨), PC 설정에 스위치가 있음.

## 7. 하지 않는 것

- Spotify의 SongDNA를 사용자의 로그인한 Spotify에서 꺼내 오지 않습니다.
- `song-dna`의 코드를 가져오지 않습니다. 미리듣기(iTunes), 그래프 화면, AI 설명도 만들지 않습니다.
- 앨범 단위 크레딧(마스터링, 아트워크, 레이블)은 1차에 없습니다. 릴리스를 또 물어야 합니다.
- 사람의 사진, 소개, 로마자 이름은 없습니다.
- 맞는 곡을 추측해 자동으로 틀지 않습니다.

## 8. 실제 답 (테스트용)

`/mnt/project-files/song-credits/fixtures/`. MusicBrainz가 2026-12-27에 준 답입니다. `recording_*`, `work_*`, `search_*`는 파서가 읽지 않는 필드(`type-id`, `attribute-ids`, `sort-name`, `releases` 등)를 뺀 것이고 나머지는 그대로입니다(브라우저에서 만든 글과 SHA-256이 같음을 확인). `isrc_*`는 답 그대로.

| 파일 | 요청 |
|---|---|
| `isrc_JPU902203702.json` | `isrc/JPU902203702?inc=artist-credits` |
| `recording_kick_back.json` | `recording/d3b47582-8395-4b55-b428-b64eca7761d0?inc=artist-credits+isrcs+artist-rels+work-rels+recording-rels+work-level-rels` |
| `work_kick_back.json` | `work/c81cf639-6e92-4132-bd5d-c460a71f72b0?inc=recording-rels+work-rels+artist-credits` |
| `search_kaiju_no_hanauta.json` | `recording?query=recording:"怪獣の花唄" AND artist:"Vaundy"&limit=8` |

클라우드 환경에서는 `musicbrainz.org`가 막혀 있습니다. 답을 더 받아야 하면 환경에 그 호스트를 더해 달라고 요청하고, 테스트는 네트워크 없이 이 파일들로 돕니다. 코어의 테스트 자료 폴더로 옮겨 커밋합니다.

## 9. 열려 있는 것

1. Genius를 넣을지(사용자에게 물음, 2번).
2. `User-Agent`에 저장소 주소를 넣을지(코디네이터, 4.2).
3. 커버의 순서: 인기도가 없어 MusicBrainz 순서입니다. 써 보고 거슬리면 "다른 아티스트의 버전"을 처음에는 개수만 보이게 바꾸는 것이 가장 쉽습니다.
4. [실기기] 처음 여는 곡에서 카드가 오기까지 걸리는 시간과 503의 빈도(자가 진단의 한 줄로).
