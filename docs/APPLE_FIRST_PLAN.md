# 애플 싱크가사 최우선 계획 (APPLE_FIRST_PLAN)

사용자 요청(2026-12-24 13:39 KST): "싱크가사 최우선이 애플이어야 하는데 자꾸 리릭플러스부터 잡냐".
몇 분 전(13:33 KST)에 Vaundy의 イデアが溢れて眠れない에 "Apple Music (lrc.red)"를 손으로 연결했습니다.
분석과 계획만 한 문서입니다. 앱 코드는 바꾸지 않았습니다. 기준 코드는 `claude/project-thread-4ap90z` @ `ddd8150b`(3.16.0 b194)입니다.
코드는 Opus 스레드가 씁니다. 항목 번호는 AF0~AF7이고 테스트 이름에 그대로 씁니다.

## 0. 한 줄 요약

설정의 출처 순서는 지금 **마지막** 기준입니다. 길이, 단어 싱크, 첫 줄 시각이 먼저 판정하고, 애플 답이 다른 답보다 1.5초 늦으면 아예 버려지며,
그렇게 한 번 잡힌 가사는 30일 동안 다시 찾지 않습니다. 고치는 방법: 애플이 첫 출처이면 애플의 답(줄 싱크여도)을 바로 쓰고, 애플을 4초까지 기다리고,
애플 답 없이 잡힌 곡과 전에 잡힌 곡은 다음에 나올 때 **애플에만** 다시 물어봅니다. 재생 중에는 가사를 바꾸지 않습니다.

## 1. 확인한 것

### 1.1 실제 소스에 10곡 (GitHub Actions, 12-24)

클라우드 세션에서는 가사 서버가 막혀 있어서, 앱의 찾기 코드를 그대로 쓰는 시험(`core/siren-lyrics/tests/live_sync.rs`)을 Actions에서 돌렸습니다
(워크플로 `lyrics-probe.yml`, 실행 51512134984, 미국 러너, 보관된 것이 없는 상태). 가사 글은 찍지 않고 수와 시각만 찍습니다.

| 곡 | 애플 (lrc.red) | LyricsPlus | LyricsPlus가 준 것의 원래 출처 | 앱이 고른 것 |
|---|---|---|---|---|
| Vaundy イデアが溢れて眠れない | 605 ms, 단어 72줄 | 254 ms, 단어 72줄 | Apple (lrc.red 같은 파일, 72/72줄 같음) | 애플 |
| Vaundy 怪獣の花唄 - replica - | 361 ms, 단어 | 161 ms, 단어 | Apple (73/73) | 애플 |
| Vaundy odoriko | 307 ms, 단어 | 134 ms, **줄** | Deezer | 애플 |
| Vaundy 再会 | 362 ms, 단어 | 167 ms, 단어 | Apple (51/51) | 애플 |
| tuki. 晩餐歌 | 295 ms, 단어 | 133 ms, 단어 | Apple (58/58) | 애플 |
| 米津玄師 KICK BACK | 210 ms, 단어 | 130 ms, 단어 | Apple (46/46) | 애플 |
| 米津玄師, 宇多田ヒカル JANE DOE | 166 ms, 단어 | 203 ms, **줄** | Deezer | 애플 |
| YOASOBI アイドル | 228 ms, 단어 | 115 ms, 단어 | QQ Music | 애플 |
| ROSÉ, Bruno Mars APT. | 213 ms, 단어 76줄 | 141 ms, 단어 **29줄** | QQ Music (145초짜리 다른 녹음) | 애플 |
| 音田雅則 back shot | 218 ms, 단어 | 135 ms, 단어 | Apple (60/60) | 애플 |

읽을 것:
- **깨끗한 상태에서는 10곡 모두 애플이 뽑힙니다.** 이 곡(イデア)도 그렇습니다. 그러니 폰에서 LyricsPlus가 잡히는 것은 순서 설정 한 줄의 문제가 아니라 아래 2절의 경로들입니다.
- LyricsPlus는 거의 항상 애플보다 **먼저** 답합니다(요청 1번. 애플은 Deezer에서 곡 코드를 받고 lrc.red에 묻는 2번이 차례로).
- LyricsPlus가 주는 가사의 6/10은 **애플 파일 그대로**입니다(답의 `metadata.source` = Apple, `sourceUrl` = lrc.red의 같은 주소). 그런데 앱이 읽은 결과에는
  듀엣 좌우, 배경 보컬, 애플의 발음 줄이 없고, 출처 줄은 "LyricsPlus"라고만 나옵니다.
- LyricsPlus 거울 서버 6개 중 **1개만** 살아 있습니다(`lyricsplus.binimum.org`. 나머지는 404, 402, 402, 530, 연결 안 됨). 찾을 때마다 5번을 헛되이 보냅니다.
- 한 곡을 찾는 데 요청 19~20번.

### 1.2 폰에서 본 것

- 사용자 스크린샷(13:33 KST): 가사 직접 연결 시트에 "싱크 가사: Apple Music (lrc.red) · イデアが溢れて眠れない". 손 연결 목록은 규칙 없이 검색만 하므로 애플 파일을 바로 찾습니다.
- 3.16.0의 자가 진단 보고는 아직 없습니다(가장 새 것이 12-20의 2.8.7: 애플 9곡 중 7곡 표시, "기다리지 않음" 0). 가사 찾기는 3.10.0에서 Rust로 옮겼고(`dafd0ce4`), 판정 순서는 옛 Kotlin과 같지만 그 뒤의 실기기 시각은 본 적이 없습니다.
- 그래서 폰에서 2절의 어느 경로가 가장 잦은지는 **확인하지 못했습니다**. 계획은 찾은 경로를 모두 막고, 6절의 자가 진단 줄로 폰에서 확인합니다.

## 2. 왜 애플이 밀리나 (코드에서 확인)

1. **순서는 마지막 기준.** `core/siren-lyrics/src/rank.rs`의 `rank()`는 (한국어 섞임, 길이, 단어 싱크, 첫 줄 시각, 순서) 순으로 봅니다. 애플이 줄 싱크이고 남이 단어 싱크면 남이 이깁니다.
   `docs/PROGRESS.md`의 옛 시험에도 같은 일이 적혀 있습니다("chase": 길이를 주면 LyricsPlus, 안 주면 애플).
2. **1.5초 늦으면 버려짐.** `find/sync.rs`: 길이가 맞는 첫 답이 오면 나머지는 `GRACE_MS` 1.5초만 기다립니다. LyricsPlus는 요청 1번, 애플은 2번 이상이고 Deezer가 멈추면 4초까지 갑니다.
   바로 끝내는 예외(`decisive`)는 "곡 코드로 읽은 단어 싱크"뿐이고, 그것도 답이 **도착해야** 듣습니다.
3. **한 번 잡히면 30일.** `kept.rs` `FOUND_KEEP_MS`. 다시 찾는 표시(`ni`, L4)는 "곡 코드를 모를 때"만 붙는데, Deezer가 답하면(못 찾았다는 답 "-"도) 아는 것으로 쳐서 사실상 붙지 않습니다.
   그래서 애플이 한 번 늦은 곡은 틀 때마다 LyricsPlus입니다("자꾸").
4. **길이 판정이 한쪽에만 엄함.** LyricsPlus, BetterLyrics, Unison의 답은 물어본 길이를 그대로 받아(`more.rs` `with_length`) 항상 "길이 맞음"입니다. 다른 녹음이어도 그렇습니다(APT. 145초짜리).
   애플 파일은 자기 길이를 말하므로 3초 넘게 다르면 맨 뒤로 갑니다.
5. **없다는 답을 기억.** lrc.red 404는 7일, 검색 빈 답은 1일, Deezer "맞는 것 없음"은 3일. 그동안 애플은 묻지 않습니다. 새 곡에 애플 가사가 며칠 뒤에 올라와도 3번 때문에 30일 동안 남의 가사가 남습니다.
6. **검색으로 찾은 애플은 남의 커버일 수 있음.** 곡 코드가 없으면 제목 검색으로 가는데, 제목이 같고 길이가 3초 안이면 다른 가수의 것도 받습니다(`rank.rs` `judge`). 지금은 그런 것이 대개 줄 싱크라 순위에서 밀립니다.
7. **출처 줄.** LyricsPlus가 애플 파일을 넘겨줘도 "LyricsPlus"로 표시됩니다(`formats.rs` `lyrics_plus`가 `metadata`를 버림).

## 3. 고칠 것

"첫 출처"는 설정 > 가사의 싱크 출처 중 켜져 있는 맨 위입니다. 아래 규칙은 **애플이 첫 출처일 때** 움직입니다. 사용자가 애플을 아래로 내리면 지금처럼 12-05 규칙(길이, 단어 싱크, 첫 줄, 순서)만 씁니다.

### AF0. 저장된 순서에서 애플을 한 번 맨 위로

`ui/…/settings/LyricsPrefs.kt` `order(sync = true)`: 저장된 순서에 애플이 있지만 맨 위가 아니면 한 번만 맨 위로 올립니다(표시 키 하나, 예 `lyrics_apple_first`). 그 뒤 사용자가 끌어 옮긴 것은 그대로 둡니다.
스위치는 건드리지 않습니다. 근거는 사용자 말 "최우선이 애플이어야". 폰의 저장 순서는 볼 수 없어서 넣는 안전장치입니다.

### AF1. 애플의 답이 이 녹음의 것이면 바로 그것 (줄 싱크여도)

- `Provider::decisive`를 `sure`로 바꿉니다(뜻: "이 답은 이 녹음의 것이라고 출처가 보증"). 기본은 false, 애플만 구현합니다.
- 애플의 `sure`: 싱크 가사(줄이든 단어든)이고, 한국어 섞임이 아니고, 파일 길이가 곡과 3초 넘게 다르지 않고, **곡 코드로 읽었거나**(답 200) **검색인데 가수가 같은 것**.
  검색으로 찾은 다른 가수의 것(커버)은 `sure`가 아닙니다. 지금처럼 12-05 규칙으로 겨룹니다.
- `SyncPick::find`: 첫 출처의 답이 `sure`이면 순위를 매기지 않고 그것을 씁니다. `rank()`는 **그대로** 둡니다(12-05 규칙은 나머지 출처끼리).
- 줄 싱크 대 단어 싱크: 사용자 말을 "애플이 있으면 애플"로 읽었습니다. 애플이 줄 싱크뿐이고 남이 단어 싱크여도 애플입니다. 묻지 않고 이렇게 정했습니다.
- 달라지는 곳 하나: 애플을 아래로 내린 순서에서는 지금 "곡 코드 단어 싱크면 순서와 상관없이 애플"이었는데, 이제 순서를 따릅니다.

### AF2. 애플을 4초까지 기다림

`find/sync.rs`에 `TOP_WAIT_MS = 4000`(내 기본값)을 둡니다.

- 첫 출처가 애플이면, 애플이 답하거나 4초가 될 때까지는 끝내지 않습니다. 그동안 온 다른 답은 모아 둡니다.
- 애플의 `sure` 답이 오면 그 자리에서 끝(지금은 곡 코드 단어 싱크만 그랬고, 이제 줄 싱크와 검색 답도).
- 애플이 "없음"이라고 답하면 지금 규칙으로 돌아갑니다: 길이 맞는 첫 답 + 1.5초, 전체 6초. 이미 지났으면 바로 끝.
- 나중에 온 답으로 재생 중인 가사를 바꾸는 방식은 쓰지 않습니다(줄 수와 줄바꿈이 달라 화면이 튐).

속도: 애플이 있는 곡은 애플의 답 시각에 끝나므로 지금보다 빠르거나 같습니다(시험 0.17~0.6초, 12-20 폰 1.1초). 애플에 없는 곡은 404가 빨리 오므로 지금과 같습니다.
애플 서버가 멈춘 때만 최대 4초(지금은 약 2초)입니다. 다음 두 곡은 미리 찾으므로 이 기다림은 대개 보이지 않습니다.

### AF3. 애플 답 없이 잡힌 곡은 다음에 애플에만 다시 물음

- 고른 가사가 애플 것이 아니고, 애플이 **답하지 못한** 경우(4초 안에 안 옴, 연결 실패, 서버 오류, Deezer 무응답)에 보관 파일에 표시를 답니다(예 `fl`). "없음"이라는 답(404, 맞는 것 없음, 기억된 없음)은 표시하지 않습니다.
  - `SyncPick`이 곡마다 "첫 출처가 답하지 못함"을 기억하고(`top_missed(key)`), 애플은 `no_answer(q)`로 자기 요청이 답을 못 받았는지 알려 줍니다(`apple.rs`의 `Diag`에 이미 있는 값).
  - 표시는 기존 `ni`(L4)와 합칩니다. `LyricsStore`의 `isrcKnown`, `lateIsrc`, `relook`은 없애고 이 한 길만 남깁니다. 디스크의 옛 `ni`는 새 표시로 읽습니다.
- 표시된 곡이 다음에 대기열에 오르거나 시작할 때(`LyricsStore.look`, `ahead`가 같은 함수를 씀):
  1. 보관된 가사를 보여 주기 **전에** 애플 하나에만 묻습니다(`SyncPick::first_alone`, 요청 1~2번, 최대 4초). 그동안은 "찾는 중"입니다.
  2. 애플의 `sure` 답이 오면 번역·발음을 그 위에 다시 얹어 보관하고 그것을 보여 줍니다.
  3. 애플이 "없음"이라고 하면 보관된 것을 그대로 보여 주고 표시를 지웁니다(보관 시각 `at`은 그대로).
  4. 애플이 또 답하지 못하면 보관된 것을 보여 주고 표시를 둡니다. 앱을 켠 동안 곡마다 한 번만 다시 묻습니다.
- 어느 경우에도 화면에 한 번 나온 가사는 그 재생 동안 바뀌지 않습니다.
- `amend`(번역이 나중에 얹힐 때)는 읽은 표시를 그대로 다시 씁니다.

### AF4. 이미 LyricsPlus 등으로 보관된 곡

- 보관 규칙 번호 `RULES`를 5로 올립니다. 규칙 5 전에 보관됐고 싱크 출처가 애플이 아닌 곡은 AF3의 표시가 달린 것으로 읽습니다. 즉 다음에 나올 때 애플에만 한 번 묻고, 있으면 그때부터 애플, 없으면 그대로.
  전부를 한꺼번에 다시 찾지 않습니다(곡이 나올 때 1~2번씩).
- **손으로 연결한 가사는 건드리지 않습니다.** 연결은 `files/lyrics_pin`에 따로 있고 보관 파일보다 먼저 읽으므로(`linked(t)`) 이 길에 들어오지 않습니다. 다시 쓰는 곳에도 `linked(t) == null` 검사를 둡니다.
  "이 곡은 가사 표시 안 함"과 붙여 넣은 가사도 같습니다.
- 애플 것으로 보관된 곡은 그대로입니다(듀엣 정보용 `no_singers` 다시 찾기는 지금대로).
- 새 곡 대비(내 기본값): 애플이 아닌 가사로 보관된 곡은 **7일마다** 한 번 애플에만 다시 묻습니다(보관 파일에 마지막으로 물은 시각, 예 `fa`). lrc.red의 "없음" 기억이 7일이라 그 전에는 요청이 나가지 않습니다.
- `core`의 `kept::read`에 첫 출처 이름을 넘겨 "먼저 애플에 물을 것"을 한 값으로 돌려줍니다(표시가 있음 / 규칙 5 전 / 7일 지남, 그리고 출처가 애플이 아님).

### AF5. LyricsPlus가 어디서 받았는지 표시

`formats.rs` `lyrics_plus`가 `metadata.source`를 읽어 출처 이름에 붙입니다: "LyricsPlus (Apple)", "LyricsPlus (QQ Music)", "LyricsPlus (Deezer)". 없으면 "LyricsPlus".
서버가 준 글이므로 글자·숫자·공백만, 20자까지. 출처 줄과 "자세히 보기"가 사실대로 나옵니다. 이름으로 비교하는 곳(`kept.rs`, `SyncProviders`, 손 연결 목록)은 id로 비교하는지 확인합니다.

### AF6. 요청 수

- LyricsPlus(`more.rs`): 지난번에 답한 거울 서버 **하나만** 먼저 묻고, 실패하거나 1.2초 안에 답이 없으면 나머지에 한꺼번에 묻습니다. 앱을 켜고 첫 번째는 지금처럼 6개 모두. 찾을 때마다 5번이 줄어 약 15번이 됩니다.
- AF3, AF4의 다시 묻기는 애플 하나(1~2번)뿐입니다. 열 군데를 다 다시 찾지 않습니다.
- 애플에 먼저 묻고 나머지를 늦게 보내는 방식은 넣지 않습니다. 애플에 없는 곡이 그만큼 느려집니다.

### AF7. 폰에서 확인할 수 있게

- 자가 진단에 한 줄: 싱크 출처 순서(켜진 것)와 첫 출처, 그리고 "애플에 다시 물은 곡 수 / 그중 애플로 바뀐 수".
- "자세히 보기"(가사 출처 시트): 다시 물은 곡은 애플 한 줄(사용 / 없음 / 답 없음)이 나옵니다. 기존 문구를 씁니다.
- `core/siren-lyrics/tests/live_sync.rs`와 `lyrics-probe.yml`은 남겨 둡니다(`SIREN_LIVE`가 없으면 건너뜀). 코딩 뒤 같은 10곡으로 다시 돌려 표와 비교합니다.

## 4. 테스트

바뀌는 기존 테스트(규칙이 바뀌어서. 지우는 것이 아니라 새 규칙으로 다시 씀. 목록을 보고할 것):
- `LyricsLookupTest.l4FoundWithoutTheIsrcLookedUpOnceMoreForTheSongsNextStart`: "보관된 것을 보여 주고 다음 시작부터"에서 "먼저 애플에 묻고, 답이 없으면 보관된 것"으로. 아래 `af3…`들이 대신합니다.
- `LyricsLookupTest.l4LinkedByHandIsNeverLookedUpAgain`: 뜻 그대로, 생성자만 맞춤.
- `LyricsLookupTest.q2AppleByIsrcEndsTheWaitAtOnce`: `decisive`가 `sure`로. 뜻 그대로.
- `MoreSyncTest.lyricsPlusRacesTheMirrorsAndAsksTheLastGoodOneFirst`: AF6으로.
- 골든: `store.json`(보관 파일의 새 값, 옛 `ni` 읽기), `lyrics-plus.json`(출처 이름)을 다시 기록. `rank.json`과 `LyricsPickTest`는 **바뀌면 안 됩니다**(순위 함수는 그대로).

새 테스트(신고된 버그마다 하나 이상):
- `af0ASavedOrderGetsAppleOnTopOnce`: 애플이 아래에 저장된 순서가 한 번 올라가고, 그 뒤 끌어 옮긴 것은 남음.
- `af1AppleFirstWinsWithLineSyncOverAnothersWordSync`: LyricsPlus 단어 싱크가 먼저 와도 애플 줄 싱크.
- `af1ACoverFoundBySearchDoesNotWinOutright`: 검색으로 찾은 다른 가수의 것은 12-05 규칙대로.
- `af1AppleMovedDownHasNoPrivilege`: 애플이 둘째면 지금 순위 그대로, 기다림도 지금대로.
- `af2AppleIsWaitedForPastTheGrace`: LyricsPlus 50 ms, 애플 600 ms(시험용 값: 유예 200, 첫 출처 1000)에 애플이 뽑히고 600 ms쯤에 끝남.
- `af2AppleSayingNothingEndsTheWaitAsBefore`, `af2NeverLongerThanTheFirstSourcesLimit`.
- `af3LateAppleIsMarkedAndAskedAloneBeforeTheSongShowsNextTime`: 첫 번째는 LyricsPlus + 표시, 다음 실행에서 전체 찾기 0번, 애플만 1번, 애플 가사가 나오고 보관됨, 그다음은 0번.
- `af3AppleStillSilentShowsWhatWasKeptAndAsksOncePerRun`, `af3AppleSayingNothingClearsTheMark`(보관 시각 그대로).
- `af3NothingChangesWhileTheSongPlays`: 보관된 가사가 화면에 나온 뒤에는 애플 답이 와도 그 재생 동안 그대로.
- `af4KeptBeforeTheRuleNotFromAppleIsAskedOnce`(규칙 4, 출처 LyricsPlus인 파일을 만들어서), `af4KeptFromAppleIsLeftAlone`, `af4AfterSevenDaysAppleIsAskedAgain`.
- `af5LyricsPlusNamesWhereItsLinesCameFrom`, `af6LyricsPlusAsksTheLastGoodMirrorAlone`.
- Rust(`apple.rs`): `sure`가 곡 코드 줄 싱크 true, 길이 4초 다름 false, 검색·같은 가수 true, 검색·다른 가수 false, 싱크 없음 false. `no_answer`가 404 false, 연결 실패 true.
- 자가 진단 줄(`q6TheSourceSheetAndTheSelfTestHaveTheTimes` 옆에).

커밋 전: `core/`에서 `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo test`, 그리고 `:next:testDebugUnitTest`.

## 5. 바뀌는 파일과 다른 계획과 겹치는 곳

- Rust: `core/siren-lyrics/src/find/sync.rs`(기다림, 첫 출처, `first_alone`, `top_missed`), `find/mod.rs`(`Provider::sure`, `no_answer`), `find/apple.rs`(`sure`, `no_answer`, 검색 답의 가수 일치를 `Diag`에),
  `find/more.rs`(거울 서버), `formats.rs`(`lyrics_plus`의 `metadata`), `kept.rs`(`RULES` 5, 표시, 물은 시각, `read`에 첫 출처 이름), FFI 내보내기.
- Kotlin: `ui/…/lyrics/SyncPick.kt`, `SyncProviders.kt`, `LyricsStore.kt`(`look`, `ahead`, `early`, `write`, `amend`), `ui/…/settings/LyricsPrefs.kt`,
  `next/…/SirenApp.kt`(가사 배선 617~667행 근처), `desktop/…/PcApp.kt`(422~438행 근처), `next/…/selftest/SelfTest.kt`.
- 문자열은 새로 만들지 않습니다(출처 이름은 번역하지 않는 이름).
- 새 라이브러리 없음.

"Fix pronunciation shown as translation" 스레드의 계획(`docs/LYRICS_ROWS_PLAN.md`, `claude/project-thread-u0bskw` @ `2f964ff6`)과 같이 코딩될 때:
- `kept.rs`의 번호: 그쪽 A3도 `LAID`와 `RULES`를 5로 올립니다(`no_singers` 비교는 4 그대로). **번호는 한 번만 5로** 올리고 두 조건을 같이 겁니다.
  그쪽 조건(번역이 얹힌 파일은 규칙 5 전이면 없는 것으로 읽음)이 `read`에서 먼저이고, 그런 곡은 새로 찾으므로 AF1, AF2로 애플이 잡힙니다. AF4의 "애플에만 묻기"는 번역이 얹히지 않은 나머지 파일에만 옵니다.
  AF3에서 표시를 지우며 파일을 다시 쓸 때 번호가 5가 되는데, 그 길에 오는 파일은 이미 그쪽 조건을 지난 것이라 문제없습니다.
- 손 연결(핀): 그쪽은 핀에 규칙 번호를 넣어 한 번 다시 얹습니다. 이 계획은 핀을 읽지도 쓰지도 않습니다. 이 곡(イデア)은 손 연결이라 그쪽 길로만 고쳐집니다.
- 같은 파일: `kept.rs`, `LyricsStore.kt`(`look`, `read`, `write`), `golden/lyrics/store.json`, `LyricsLookupTest.kt`. 이 계획이 `look`의 틀을 바꾸므로 이쪽을 먼저 넣고 그 위에 그쪽을 얹는 순서를 권합니다.
- 애플 가사가 더 자주 잡히면 애플 파일의 발음 줄(`ja-Latn`)과 듀엣 좌우가 더 자주 나옵니다. 그쪽 A2(번역과 같은 발음은 안 보임)와 싱 자동 발음이 애플의 발음 줄과 겹치지 않는지 그쪽 테스트에 애플 가사 한 곡을 넣기를 권합니다.
- 줄바꿈(`LineWrap.kt`, 가사 라이브러리, 공유 그림)은 겹치지 않습니다. "Widen the lyrics link search field"는 손 연결 화면만 건드려서 겹치지 않습니다.

## 6. [실기기] 확인 (빌드 뒤 사용자에게)

1. 설정 > 가사의 싱크 출처 맨 위가 Apple Music인지.
2. 전에 LyricsPlus로 나오던 곡(손으로 연결하지 않은 곡)을 틀면 출처 줄이 "Apple Music (lrc.red)"이고, 재생 중에 가사가 바뀌거나 튀지 않는지.
3. 처음 듣는 곡 10개쯤: 출처와, 가사가 뜨기까지 느려지지 않았는지.
4. 손으로 연결한 イデアが溢れて眠れない가 그대로인지.
5. 듀엣 곡(APT.)에서 좌우와 배경 보컬이 나오는지(애플 파일을 직접 읽을 때만 나옴).
6. 자가 진단을 보내면 "synced sources over the last songs"에서 `apple_ttml`의 "not waited for"가 0에 가까운지.

지금 빌드(3.16.0)에서 LyricsPlus로 잡힌 곡을 튼 채 자가 진단을 한 번 보내 주면 2절의 어느 경로였는지(늦음 / 보관 / 없음 기억) 바로 알 수 있습니다. 없어도 계획은 그대로입니다.

## 7. 넣지 않은 것 (제안만)

- LyricsPlus의 줄에 들어 있는 가수·배경 보컬(`element`, `agents`) 읽기: 애플이 직접 답하면 필요 없습니다.
- LyricsPlus가 다른 녹음의 가사를 줄 때(APT. 145초짜리) 가려내기: 가사 끝 시각이 곡보다 20초 넘게 이르면 "길이 모름"으로. 애플이 없는 곡에서만 보이는 문제라 따로.
- 순위의 첫 줄 시각 규칙은 후보가 둘일 때 늦게 시작하는 쪽이 이깁니다(중앙값이 둘 중 뒤의 것). 0초에 제목 줄을 넣는 출처(QQ, Portato)를 거르는 효과가 있어 그대로 둡니다.
- "없음" 기억 기간(7일, 1일, 3일)은 그대로 둡니다.

## 8. 내가 정한 기본값 (바꾸기 쉬움)

| 값 | 기본 | 뜻 |
|---|---|---|
| `TOP_WAIT_MS` | 4초 | 애플을 기다리는 최대 시간 |
| 다시 묻는 간격 | 7일 | 애플이 아닌 가사로 보관된 곡에 애플을 다시 묻는 간격 |
| 거울 서버 먼저 묻기 | 1.2초 | LyricsPlus에서 지난번 서버만 먼저 기다리는 시간 |
| 출처 표시 | "LyricsPlus (Apple)" | LyricsPlus가 넘겨준 원래 출처 |
