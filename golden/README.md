# golden: 오늘의 Kotlin 동작을 받아 적은 것

Rust로 옮길 때(`docs/RUST_PC_PLAN.md`) 고친 버그가 되살아나지 않게, 3.7.2(441c60a)의 Kotlin 코드가 내는 답을 입력과 함께 적어 둔 파일입니다.
Kotlin과 Rust가 같은 파일로 검사합니다. Kotlin 쪽은 `next/src/test/…/golden/GoldenTest`가 단위 테스트와 함께 돌고, Rust로 옮긴 폴더는
`core/<crate>/tests/golden.rs`가 `cargo test`로 직접 검사합니다. 옮긴 뒤의 `GoldenTest`는 앱이 부르는 그대로(Kotlin 껍데기 → Rust)를 봅니다.

- 옮김: 폴더 모두. Rust가 직접 돌리지 않고 앱의 `GoldenTest`로만 보는 것: 화면이 매 프레임 부르는 `lyrics/line-at`(Kotlin), 폴백 모드의 `match/unplayable`과 `play/`의 `fallback-*`·`refusal-reason`·`player-error-quiet`·`unplug-spotify`·`sleep-fade`·`connect-target`,
  두 플레이어와 가짜 Spotify를 한꺼번에 돌리는 `play/router`와 `play/spotify`.

**여기 적힌 답은 "옳은 답"이 아니라 "지금의 답"입니다.** 이상해 보이는 답도 그대로 적었습니다. 고치고 싶으면 옮기는 일과 따로 고치고 그때 다시 적습니다.

| 폴더 | Rust crate | 내용 |
|---|---|---|
| `match/` | siren-match | 같은 곡인지 가리기: 공유 플레이리스트, YouTube Music, 폴백 모드의 곡 고르기, 가나 읽기 |
| `lyrics/` | siren-lyrics | 가사 파일 해석(LRC, YRC, TTML …), 가사 웹페이지와 YouTube 자막 읽기, 고르는 순서, 번역·발음 줄 짝, 한글 발음, 다른 녹음의 시간 맞추기 |
| `play/` | siren-play | 폴백 모드(`list-fallback`, `fallback-*`), 공유 플레이리스트 대기열(`mixed-*`), 기기 음악 플레이어(`local-*`), 오디오 포커스, 취침 타이머 |
| `link/` | siren-link | Siren 링크: 주고받는 JSON, 코드와 키, 넘길 곡 자르기, 리모컨 화면 |
| `sync/` | siren-sync | 두 기기의 플레이리스트·가사 연결 합치기, 저장 파일 형식 |
| `audio/` | siren-audio | 좌우 균형, 페이드 곡선, ReplayGain |
| `sources/` | siren-sources | Spotify·YouTube Music 응답 읽기, 접속해도 되는 주소 |

`search-quality/`는 다른 폴더와 다릅니다. 받아 적은 답이 아니라 **검색이 얼마나 잘 찾는지 재는 문제집**이고, `next/…/browse/SearchQualityTest`가 봅니다.

- `cases.json`: 검색어 50개(12가지 상황과 다른 글자로 쓴 아티스트)와 첫째로 나와야 할 곡(`want`)이나 아티스트(`artist`), Spotify가 냈다고 칠 곡(`spotify`).
- `songs.json`: 그 곡들. `file`이 있으면 기기 음악이자 좋아요에 있는 곡(위가 최근), `spotify`는 Spotify 표기(**손으로 적은 것**), `ytm`은 같은 녹음인 YouTube Music 줄, `maybe`는 같은 곡이지만 같은 녹음인지 확실하지 않은 줄(첫째로는 맞다고 치고, 합치기에서는 세지 않음).
- `answers.json`: YouTube Music이 2027-01-02에 실제로 준 답(로그인 없이, 한국어·한국으로 물음, 미국 주소에서). 사람이 올린 영상의 올린 이름과 일반 프로필은 뺐습니다. 새로 받으면 `<검색어 UTF-8의 16진수>.json`으로 한 폴더에 두고 `SEARCH_QUALITY_RAW=<폴더>`로 `readTheAnswersAnew`를 돌립니다.
- `now.json`: 오늘의 점수. 자리는 1 첫째, 2 다섯째 안, 3 더 아래, 4 답에 없음. 맞던 것이 틀리거나, 잘못 합친 것·두 번 보인 것이 새로 생길 때만 실패합니다. 나아지면 알려만 주고, `GOLDEN_RECORD=1`로 다시 적습니다.

## 형식

파일 하나가 주제 하나(`<폴더>/<주제>.json`)입니다. `kotlin`은 답을 낸 함수 이름입니다.

```json
{"format": 1, "area": "link", "topic": "window", "kotlin": "LinkSessions.window …", "tolerance": 0.002,
 "cases": [{"name": "…", "in": {…}, "out": …}]}
```

상태가 있는 것은 `out` 대신 `steps`입니다. `in`으로 하나를 만들고, 단계를 차례로 하고, 단계마다 `then`과 비교합니다.

```json
{"name": "…", "in": {…}, "steps": [{"do": "next", "at": 200, "then": {"calls": [["playLocal", "22"]], "index": 1}}]}
```

- 데이터 클래스는 속성 이름 그대로 적습니다. **`null`, `false`, `0`, 그리고 null이 될 수 없는 속성의 빈 글자·목록은 생략**합니다(serde의 `default`).
  그래서 Kotlin 기본값이 `true`인 속성(`YtmFallback.Want.playable`)도 없으면 `false`입니다. `then`·`out`의 바깥 칸은 null이나 false여도 적혀 있을 수 있습니다.
- enum은 이름, 짝(Pair)은 두 칸 목록입니다. 객체의 키 순서는 비교하지 않습니다.
- 숫자는 똑같아야 합니다. `tolerance`가 있는 파일에서 소수는 그만큼 달라도 됩니다. Float는 Float의 가장 짧은 자릿수로 적었습니다.
- `json` 칸은 앱이 저장하거나 보내는 JSON 그대로입니다. 형식이 바뀌면 안 되므로(기존 파일을 읽어야 함) 없는 칸을 채워 비교하지 않습니다.
- `sources/`의 `file`은 저장소 루트 기준 경로입니다(`next/src/test/resources/…`의 응답을 두 번 두지 않으려고).
- 시각은 `at`(ms)과 `wall`·`clock`으로 줍니다. 코드가 시계를 직접 읽으면 안 됩니다.
- 섞기는 씨앗이 아니라 뽑힌 수 `draws`로 줍니다. `java.util.Collections.shuffle` 순서로, i = 크기 … 2 마다 `0 ≤ 수 < i`를 하나 뽑아 i-1번과 바꿉니다. 남거나 모자라면 실패입니다.
- 늦게 오는 답은 단계로 옵니다. `mixed-queue`의 `found`·`answer`·`later`는 `nth`번째로 물은 것의 답이고, `local-queue`의 `ready`·`ended`·`broke`는 그 곡의 소리가 보낸 신호입니다.
- 단계의 뜻은 Kotlin의 `next/src/test/…/golden/PlayTopics.kt`가 기준입니다. Rust에서도 같은 가짜(곡을 트는 쪽, 시계, 검색)를 만들어 돌립니다.
  `mixed-queue`의 가짜는 곡을 틀 때마다 `clearActive`를 부릅니다(앱의 PlayRouter가 그렇게 함).

## 옮길 때 조심할 것

- 정규식의 `\b \w \s \d`는 휴대폰(ICU)에서는 모든 문자에, PC의 자바에서는 ASCII에만 맞습니다. `노래cover`의 `\bcover`가 그 예입니다.
  적어 둔 답은 휴대폰 쪽입니다. Rust `regex`의 기본값(유니코드)이 그쪽이라 그대로 쓰면 되고, 줄 끝(`.`, `$`)만 `siren_text::DOT`·`END`를 씁니다.
  (3.8.3까지 갈리던 10개에는 PC 답 `out`과 휴대폰 답 `onPhone`이 같이 있었는데, 이제 PC와 휴대폰이 같은 Rust를 쓰므로 휴대폰 답 하나만 남겼습니다.)
- 글자는 UTF-16 단위로 다룹니다. 글자마다 거르는 함수는 BMP 밖의 글자(이모지, 𠮷)를 버리고, 길이 제한(`Peer`의 이름 60자)도 UTF-16으로 셉니다.
  이모지 가운데가 잘리는 경우는 JSON으로 적을 수 없어 뺐습니다. Rust는 글자 경계에서 자르면 됩니다.
- 글자열 크기 비교(`sync/playlist-merge`)도 UTF-16 순서입니다. Rust의 `str` 비교와 BMP 밖에서 다릅니다.
- `org.json`은 너그럽습니다. 숫자를 글자로 적어도 읽고, JSON의 `null`을 글자로 읽으면 `"null"`이 됩니다.

## 돌리기와 다시 적기

```
./gradlew :next:testDebugUnitTest -x behaviourDebugUnitTest --tests '*GoldenTest'
GOLDEN_RECORD=1 ./gradlew :next:testDebugUnitTest -x behaviourDebugUnitTest --tests '*GoldenTest'
(cd core && cargo test)
```

둘째 줄은 비교하지 않고 답(`out`, `then`)을 지금 코드로 다시 적습니다. **동작을 일부러 바꾼 때만** 쓰고, 바뀐 줄을 커밋에서 하나씩 확인합니다.
경우를 더하려면 `in`(과 `do`, `at`)만 적고 둘째 줄을 돌립니다.
새 주제는 `MatchTopics`·`LyricsTopics`·`PlayTopics`·`OtherTopics` 가운데 하나에 넣습니다. 주제 없는 파일, 파일 없는 주제는 실패합니다.

## 없는 것

- 폴백 모드를 앱에 잇는 `SirenApp`의 코드. 기존 단위 테스트가 지킵니다.
- `match/ytm-spotify-id`는 `SirenApp` 안의 비공개 반복을 테스트에서 다시 만든 것이라, 그 반복 자체가 바뀌면 모릅니다.
- 영상 화면의 글자 읽기(OCR), 실제 소리.
- 실제 노래의 가사와 실제 웹페이지는 넣지 않았습니다. 가사 줄과 페이지는 지어낸 것입니다.
