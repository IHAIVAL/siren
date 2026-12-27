# YouTube Music이 음악을 주지 않을 때: 원인과 계획 (2026-12-27)

원인을 찾고 계획만 세운 문서입니다. 앱 코드는 바꾸지 않았고, 버전·APK도 없습니다. 코딩은 Opus 스레드가 §6의 단계대로 합니다.
바탕: `claude/project-thread-4ap90z` `b29e4c3eb`(3.22.0 b214). 줄 번호는 그 커밋 기준입니다.

## 1. 신고

- 사용자 2026-12-27 13:42 KST "뮤직 구독 없는 계정" + 화면(폴드 울트라 안쪽, YouTube Music 모드, 두 번째 계정으로 로그인): 홈에 미리듣기 카드와 "YouTube Music이 아직 여기에 보여 줄 음악이 없어요."만 있음. 분위기 칩 줄도 없음.
- 사용자 14:15 KST "그냥 암것도 안됨" + 화면(커버 화면, 14:14): "다시보기 믹스" 페이지에 커버와 제목은 있는데 목록은 "아직 아무것도 없어요". 아래 바에는 다른 곡이 재생 중 표시(⏸)로 있음.

## 2. 원인

### 2.1 코드가 증명하는 것

1. **홈의 그 문구는 "요청 실패"가 아닐 때만 뜹니다.** `ui/…/browse/YtmHome.kt:100-104`: 실패면 다시 시도 카드, 성공인데 선반이 0개면 `ytm_feed_empty`. 코어 `core/siren-sources/src/ytm/feed.rs:351-366`(`Feeds::home`)은 홈이 얇으면(선반 3개 미만) 새 음악과 차트 페이지를 더 묻고, 하나라도 실패한 채 끝까지 비면 `Err`를 돌려줍니다. `catalog.rs:165-190`(`post`)은 HTTP 400 이상·빈 몸·JSON 아님을 모두 `Err`로 만듭니다. 그러니 그 화면은 **홈, 새 음악, 차트 세 요청이 모두 HTTP 200 JSON으로 왔고 그 안에서 Siren이 읽을 수 있는 선반이 하나도 없었다**는 뜻입니다. 네트워크 오류나 거절이 아닙니다.
2. **칩도 오지 않았습니다.** 칩 줄은 답에 칩이 있을 때만 그립니다(`YtmHome.kt` `moods.chips.isNotEmpty()`). 로그인하지 않은 사람의 홈에는 칩이 옵니다(§2.2). 그래서 이 답은 "모르는 사람에게 주는 홈"과도 다른 모양입니다.
3. **믹스 페이지의 제목과 커버는 답에서 온 것이 아닐 수 있습니다.** `YtmPages.kt`의 `list()`는 답에 제목·커버가 없으면 누른 카드의 것을 씁니다. 요청이 실패했으면 실패 카드가 떴을 것이므로, 그 화면은 **HTTP 200이고 곡 줄이 0개로 읽혔다**는 뜻입니다(`Detail.kt:296,345`의 `R.string.empty`).
4. **폰은 YouTube가 요청을 누구의 것으로 받았는지 한 번도 읽지 않습니다.** 모든 답에는 `responseContext.serviceTrackingParams`의 `logged_in`(0/1)이 들어 있습니다. PC는 이것을 읽고 쿠키를 되살리고 "로그인이 풀렸어요"라고 말합니다(`desktop/…/PcYtmSession.kt`, PC 0.7.2). 폰에는 이 코드가 없고, 쿠키를 로그인 때 한 번 복사한 뒤 다시 읽지도 않습니다(`next/…/ytm/YtmLogin.kt`).
5. **폰의 자가 진단에는 홈·목록 답의 모양이 없습니다.** 검색 줄, 재생 줄, 다음 곡 줄만 있습니다(`next/…/selftest/SelfTest.kt:1270-1390`).
6. 그래서 Siren은 HTTP 200으로 온 답이면 무엇이든, 읽을 것이 없을 때 **"아직 없어요"라고만 말합니다.** 로그인이 안 먹힌 답, 계정에 음악을 안 주는 답, Siren이 모르는 모양의 답, 정말 빈 목록이 모두 같은 문구입니다.

### 2.2 확인한 것

| 무엇 | 결과 |
|---|---|
| 오늘 아침 자가 진단, 폴드 울트라(Premium 계정 로그인, `selftest-reports`의 `20261227-095252_next-3.21.0_SM-F956N_5emw`) | 로그인한 검색: 곡 24줄, 앨범 곡 재생 가능. **같은 검색을 계정 없이**: 13줄, 곡 0줄, 앨범 곡은 모두 `GREY_OUT`(누를 수 없음) |
| 오늘 아침 자가 진단, S20+(로그아웃, 한국) | 검색 "0 song rows", 앨범 곡 `GREY_OUT`, 폴백 기록 "4 albums answered, opened none". 정해 둔 영상 두 개의 스트림 검사는 통과 |
| 12-25 리포트, 한국 밖의 폰(로그아웃, `gl=US`) | 검색에 "19 song rows" |
| 클라우드에서 로그아웃으로 직접 물어봄(미국 IP, `gl=KR hl=ko`) | 홈: 칩 11개와 선반들. 탐색·새 음악·차트·분위기: 모두 내용 있음. 답마다 `logged_in` = 0 |
| PC 12-24 기록(`docs/PROGRESS.md` "PC 0.7.2") | **Premium 계정인데** 홈에 칩만 있고 선반 없음, 검색에 곡 없음, 곡이 시작되지 않음. 원인: YouTube가 저장된 쿠키를 더는 받지 않음 |
| 공개 자료 | 한국의 YouTube Music은 2020-09-02부터 유료 전용(멤버십이 없으면 앱·웹 플레이어를 쓸 수 없음). 사용자도 12-13 "국내는 무료 없다니까?" |

사용자의 두 번째 계정으로 직접 물어볼 수는 없었습니다(클라우드는 계정이 없고 한국 IP도 아님. 사용자 PC를 거친 요청은 그쪽 네트워크 정책이 막음). 13:42 뒤에 온 자가 진단 리포트도 없습니다.

### 2.3 추정 (정황은 강하지만 이 계정으로 증명하지는 못함)

**원인은 하나로 보입니다.** 한국에서 YouTube Music은 멤버십이 있는 계정에만 음악을 줍니다. 멤버로 보지 않는 요청(로그아웃, 더는 받지 않는 로그인, 멤버십 없는 계정)에도 HTTP 200으로 답하지만 그 안에는 곡이 없거나 회색입니다. Siren은 그 답을 오류가 아니라 "빈 것"으로 읽고, 홈·목록·보관함이 모두 "아직 없어요"가 됩니다.

- 이 계정은 로그인 직후 프로필 이름을 읽어 왔고(`AppShell.kt:432`, `account/account_menu`), 홈에 칩조차 없었습니다. 그래서 "쿠키가 안 먹혔다"보다 **"계정은 받았지만 음악을 주지 않았다"** 쪽이 더 그럴듯합니다. 그 답이 어떤 모양(가입 안내 화면 같은 것)인지는 본 적이 없습니다.
- "다시보기 믹스" 카드의 커버는 Premium 계정의 곡들입니다. 그 카드는 기기에 남아 있던 것(최근 재생 등)으로 보이고, 두 번째 계정으로 그 목록을 물으니 줄이 오지 않은 것으로 보입니다. 어느 화면에서 눌렀는지는 사진으로 알 수 없습니다.
- **곡이 실제로 나오는지는 모릅니다.** 두 번째 사진의 바는 재생 중 표시입니다. 이미 아는 곡(영상 id가 있는 곡)은 로그아웃 방식으로 나올 가능성이 높습니다(S20+의 스트림 검사 통과). 목록에서 곡을 찾을 수 없는 것이 "아무것도 안 됨"의 몸통으로 보입니다.

### 2.4 Premium 계정도 겪는가: 예

1. YouTube가 저장된 로그인을 더는 받지 않을 때. PC에서 12-24에 실제로 겪었습니다. 폰은 알아채지도 되살리지도 못합니다.
2. 멤버십이 끝났을 때.
3. 한 번 빈 답이 온 뒤. 빈 답을 붙들어 두는 잘못이 있어서(§3), 그 뒤 정상이 돼도 30분에서 24시간까지 빈 채로 보일 수 있습니다.

### 2.5 모르는 것 (NM1의 기록이 한 번에 가려 줌)

- 두 번째 계정의 답이 "계정으로 받음 + 음악 없음"인지 "계정으로 받지 않음"인지.
- 그 답의 모양(어떤 렌더러가 오는지). 그래서 Siren이 못 읽는 모양일 가능성도 0은 아닙니다.
- 이 계정으로 검색에 곡이 오는지, 곡이 재생되는지.

## 3. 같이 드러난 잘못 (모두 코드로 확인)

| # | 어디 | 무엇 |
|---|---|---|
| F1 | `YtmHome.kt:104, 217, 282`, `Detail.kt:296, 345`, `YtmLibraryPages.kt:121, 145` | 읽을 것이 없는 HTTP 200 답은 이유와 상관없이 "아직 없어요" |
| F2 | `YtmHome.kt:332` (`rememberFeed`) | 빈 피드도 `YtmKeep.put`으로 저장. 다음에 그 화면을 열면 빈 것이 먼저 보이고 다시 묻는 동안 스피너도 없음 |
| F3 | `YtmHome.kt:176, 194, 198` (`minds = false`) | 통합 홈이 쓰는 홈 피드·새 음악·분위기는 **빈 답도 "새 것"으로 쳐서** 30분, 6시간, 24시간 다시 묻지 않음. 뒤의 둘은 파일로도 남아 앱을 다시 켜도 유지 |
| F4 | `YtmPages.kt:65` (`load`) | 줄이 0개인 목록 페이지도 30분 동안 새 것으로 치고 `kept`에 둠. 이 화면에는 당겨서 새로 고침이 없음 |
| F5 | `feed.rs:370-382` (`explore`), `:385-387` (`page`) | 탐색은 분위기·차트·칩 요청이 실패해도 삼키고(`unwrap_or_default`), `page`는 다음 페이지의 실패를 버림. 실패했는데 "없어요"가 될 수 있음. `home`은 이미 옳음(§8) |
| F6 | `YtmAuth.kt:85-97` (`signOut`), `YtmPages.kt:52` | 로그아웃이 `YtmPages.kept`(이번 실행에 읽은 페이지 40개)를 비우지 않음. 앱 코드에서 `YtmPages.clear()`를 부르는 곳이 없음(테스트뿐). 다른 계정으로 들어가면 앞 계정의 페이지가 잠깐 보임 |
| F7 | `YtmAuth.kt:61-74` (`save`) | 새 쿠키를 저장하면서 **앞 계정의 이름·사진**을 그대로 올림(`setProfile`이 올 때까지). 피드 열쇠가 그 이름을 쓰므로 그동안 앞 계정 열쇠로 묻고 저장 |

## 4. 지킬 것

- 새 라이브러리·크레이트·권한 없음.
- 쿠키는 지금처럼 `SecureVault`에만, `music.youtube.com`으로만, 로그·리포트·자가 진단에 넣지 않음. 기록에는 제목, 검색어, 계정 이름, id도 넣지 않음(YouTube가 쓰는 부품 이름과 개수만).
- 봇 확인을 넘는 새 방법, 프록시·VPN, 회색 곡을 억지로 트는 길은 넣지 않음. **재생 쪽 코드는 이 작업에서 건드리지 않음.**
- 개인 것이 아닌 것을 개인 것처럼 보이게 하지 않음. YouTube가 주지 않은 줄을 다른 것으로 채워 "추천"처럼 보이게 하지 않음.
- 폰은 쓰지 않는 동안 아무것도 하지 않음(테스트 앱 규칙). 쿠키 되살리기는 화면이 낸 요청의 답이 "모르는 사람"으로 왔을 때만, 타이머 없이.
- 하나의 구현: PC에 있는 것을 폰이 같이 씀. 폰용으로 또 만들지 않음.

## 5. 음악이 오지 않을 때의 홈에 대해

지시는 "기록이 없어도 되는 것(차트, 새 음악, 분위기, 인기 목록)과 기기에 있는 것으로 쓸모 있는 홈"이었습니다. 찾은 것:

- **YouTube Music의 차트·새 음악·분위기로는 채울 수 없습니다.** 그 화면의 문구가 뜨려면 새 음악과 차트 요청도 이미 빈 채로 왔어야 합니다(§2.1의 1). 한국에서는 로그아웃으로 물어도 곡이 오지 않습니다(§2.2). Siren에는 YouTube Music 말고 다른 목록 창구가 없습니다(`catalog.rs`의 호스트는 `music.youtube.com` 하나).
- 기기에 있는 것(최근 재생, 내 기기 음악, Siren이 만든 믹스)은 **통합 모드의 홈이 이미 보여 줍니다.** YouTube Music 모드의 홈에 그것을 "비었을 때만" 끼워 넣으면 화면이 둘이 되고, 새로 설치한 사람(이 경우의 진짜 대상)에게는 어차피 비어 있습니다.

그래서 계획은 **사실을 말하는 카드 하나와 갈 길 두 개**입니다(NM3). 다른 줄은 만들지 않습니다. 모양이 취향을 탈 만한 것이 아니어서 그림은 여기서 만들지 않았고, 코딩 스레드가 실제 화면을 찍어 붙입니다(§7).

## 6. 단계 (커밋 하나에 변경 하나, 차례대로)

### NM1. YouTube가 누구로 받았는지와 답의 모양을 폰도 기록

1. `desktop/src/main/kotlin/…/desktop/PcYtmSession.kt`를 `ui/src/commonMain/kotlin/…/ytm/YtmSession.kt`(`class YtmSession`)로 옮깁니다. 동작은 그대로. 플랫폼 몫은 생성자 인자로: `ask`(네트워크), `renew`, `over`, `now`, 그리고 PC의 `Meter.start.mark("YouTube answered")`를 대신할 `answered: () -> Unit = {}`. `PcYtmSessionTest`도 같이 옮겨 폰·PC 테스트에서 모두 돌게 합니다(없애거나 약하게 하지 않음). PC는 `PcYtmAccount.kt:25`와 `PcApp.kt:259`만 새 이름으로.
2. `Ytm`(`ui/…/ytm/Ytm.kt`)에 `session: YtmSession?`을 두어 화면과 자가 진단이 `isOver`와 `report()`를 읽게 합니다. "풀렸음"은 Compose가 따라 그리도록 `StateFlow<Boolean>`으로도 냅니다.
3. 기록을 넓힙니다. 지금의 `kinds()`는 아는 이름만 셉니다(`SHELF`). 모르는 모양을 보려면 **이름이 `Renderer`로 끝나는 모든 열쇠**를 세어, 처음 나온 차례로 14가지까지와 "+N가지"를 적습니다. 덧붙여 몸 크기(KB)와 회색 줄 수(`musicItemRendererDisplayPolicy`의 개수). 예:
   ```
   youtube sign-in: taken by YouTube, renewed 0
     browse FEmusic_home: HTTP 200, account taken, 38 KB, sectionList 1 message 1, greyed 0, 412 ms
     browse FEmusic_new_releases: HTTP 200, account taken, …
     account/account_menu: HTTP 200, account taken, multiPageMenu 1 activeAccountHeader 1 compactLink 7, 180 ms
   ```
4. 폰에 겁니다. 폰은 지금 `Ytm.http`의 기본값(`UrlHttp`)을 그대로 씁니다. 앱이 시작할 때(`next/…/SirenApp.kt`) `Ytm.http = YtmSession(ask = UrlHttp, renew = { YtmLogin.renewed(app) }, over = …)`로 정합니다. NM2 전까지 `renew`는 "없음"(`null`)을 돌려줘도 됩니다. 테스트가 `Ytm.http`를 바꾸는 방식은 그대로 둡니다.
5. 자가 진단(`SelfTest.kt`의 YouTube Music 구역)에 한 항목: "YouTube Music answers". 그 자리에서 홈과 탐색을 30분 규칙 없이 한 번씩 묻고(`Ytm.catalog.feedHome`, `feedExplore`), **읽은 수**(선반, 카드, 칩, 다음 페이지 유무 또는 오류 코드)와 `session.report()`의 줄을 적습니다. 로그인했는데 "NOT taken"이거나 선반이 0이면 WARN. PC의 `SelfCheck.kt:1042` 근처도 같은 함수를 쓰게 합니다(공용 `ytm/` 아래 하나).
6. 테스트: 옮긴 세션 테스트, 기록에 제목·검색어·쿠키가 없다는 테스트(모르는 렌더러 이름이 든 가짜 답으로), 자가 진단 항목이 생긴다는 테스트.

이 단계만으로 **두 번째 계정에서 자가 진단 한 번이면 §2.5가 가려집니다**: 계정으로 받았는지, 무엇이 왔는지, Siren이 몇 개를 읽었는지.

### NM2. 폰: 풀린 로그인을 알아채고 한 번 되살리기

PC 0.7.2와 같은 일입니다. 새 허락이 필요한 일이 아닙니다(사용자 본인의 쿠키를 앱 자신의 WebView 저장소에서 다시 읽음).

1. `next/…/ytm/YtmLogin.kt`에 `renewed(ctx): String?`(작업 스레드에서 부름, 길어야 15초):
   - 먼저 `CookieManager.getCookie(YtmCatalog.ORIGIN)`. SAPISID가 있고 저장된 것과 다르면 그것을 돌려줌.
   - 같으면 숨은 WebView로 `https://music.youtube.com/`을 한 번 열고(메인 스레드에서 만들고 끝나면 `destroy`), `flush` 뒤 다시 읽음. 로그인 창과 같은 규칙: `isAllowed`가 아닌 주소는 열지 않음, 파일·콘텐츠 접근 끔, JS 브리지 없음, 같은 사용자 에이전트.
   - 아무도 로그인해 있지 않으면 `null`, 페이지를 열지 못했으면 예외(로그인에 대해 아무 말도 아님. `YtmSession`이 그렇게 다룸).
2. 그 뒤는 `YtmSession`이 이미 합니다: 1분에 한 번까지만, 안 되면 `over`.
3. 폰의 `over`: 토스트를 되풀이하지 않고, 화면의 카드(NM3)가 말합니다.
4. 테스트: `renewed`의 세 갈래(Robolectric의 `CookieManager`), 숨은 WebView가 허용 목록 밖 주소를 열지 않는다는 테스트.

### NM3. 사실대로 말하기

코어:

1. `Feed`(`feed.rs`)에 `came: u32`: 답에 온 **선반 꼴 부품의 수**(Siren이 읽는 네 가지와, 이름에 `Shelf`가 든 모르는 것). 여러 요청을 합친 피드는 더합니다. `ytm_feed_saved`는 이 칸이 없는 옛 파일도 읽어야 합니다.
2. 목록·앨범 답(`parse.rs`의 `detail`)에 `listed: bool`(목록 부품이 왔는가)과 `rows_came: u32`(줄이 몇 개 왔는가, 회색 포함).
3. F5: 여러 요청으로 만든 피드는 **끝까지 비었고 그 요청 중 하나라도 실패했으면 `Err`**(`home`이 하는 대로). `explore`와 `page`를 고칩니다.

화면(공용 `ui/`), 판단은 한 함수에서:

| 경우 | 조건 | 카드 |
|---|---|---|
| 로그인이 풀림 | 로그인 상태이고 `session.isOver` | "YouTube Music 로그인이 풀렸어요" + [다시 로그인] |
| 음악을 주지 않음 | 선반 꼴 부품이 하나도 오지 않음(`came == 0`). 목록이면 줄은 왔는데 읽을 곡이 0(`rows_came > 0`) | 로그인: "YouTube Music이 이 계정에 음악을 보내 주지 않아요" + [다시 시도] [다른 계정으로 로그인]. 로그아웃: "YouTube Music이 음악을 보내 주지 않았어요" + [로그인] |
| 읽지 못함 | 선반 꼴 부품은 왔는데 읽은 것이 0 | "YouTube Music의 답을 Siren이 읽지 못했어요" + [다시 시도] |
| 열 수 없는 목록 | 목록 페이지인데 `listed`가 아님 | "이 목록은 지금 계정으로 열 수 없어요" + [다시 시도] |
| 정말 빔 | 목록 부품이 왔고 줄이 0. 보관함의 빈 목록 | 지금의 "아직 아무것도 없어요" |

- 카드는 하나의 컴포저블(`Parts.kt`의 `LoadFailed` 옆, 같은 생김새)로 만들어 F1의 자리 모두에 씁니다: YouTube Music 홈(`YtmHome.kt:104`. 미리듣기 카드는 그대로 위에), 탐색(`:217`), 분위기 목록(`:282`), 보관함(`YtmLibraryPages.kt:121, 145`. 여기는 "풀림"과 "정말 빔"만), 앨범·목록 페이지(`Detail.kt:296, 345`의 YouTube Music 쪽만. Spotify 쪽은 그대로).
- [다른 계정으로 로그인]과 [로그인]은 지금 있는 로그인 동작을, 폰과 PC 각자의 것으로 부릅니다. 새 화면을 만들지 않습니다.
- 통합 홈의 줄은 지금처럼 비면 숨습니다(카드 없음). 붙들기 규칙만 NM4대로.

문구(한국어와 영어. 일본어는 같은 말투로 `values-ja`에):

| 이름 | 한국어 | 영어 |
|---|---|---|
| `ytm_lost_title` | YouTube Music 로그인이 풀렸어요 | YouTube no longer takes your sign-in |
| `ytm_lost_body` | 다시 로그인하면 음악이 나와요. | Sign in again to get your music back. |
| `ytm_none_title` | YouTube Music이 이 계정에 음악을 보내 주지 않아요 | YouTube Music sends no music to this account |
| `ytm_none_body` | YouTube Music 멤버십(YouTube Premium)이 없는 계정이면 한국에서는 음악이 나오지 않아요. | In Korea, an account without a YouTube Music membership (YouTube Premium) gets no music. |
| `ytm_none_out_title` | YouTube Music이 음악을 보내 주지 않았어요 | YouTube Music sent no music |
| `ytm_none_out_body` | 로그인하면 달라질 수 있어요. | Signing in may change that. |
| `ytm_unread_title` | YouTube Music의 답을 Siren이 읽지 못했어요 | Siren could not read YouTube Music's answer |
| `ytm_unread_body` | 다시 해도 같으면 설정의 자가 진단을 보내 주세요. | If it stays like this, send the self test from Settings. |
| `ytm_closed_title` | 이 목록은 지금 계정으로 열 수 없어요 | This list cannot be opened with this account |
| `ytm_closed_body` | 다른 계정의 목록이거나, YouTube Music이 이 계정에 보여 주지 않는 목록이에요. | It belongs to another account, or YouTube Music does not show it to this one. |
| `ytm_other_account` | 다른 계정으로 로그인 | Sign in with another account |

`ytm_none_body`의 멤버십 문장은 공개된 사실을 조건문으로 적은 것입니다. NM1의 기록으로 멤버십 없는 계정의 답이 따로 구별되면(전용 부품 이름 등) 그때 "이 계정에는 멤버십이 없어요"로 좁힐 수 있습니다. 지금은 단정하지 않습니다. 지금의 `ytm_feed_empty`는 쓰는 곳이 없어지면 지웁니다.

테스트(신고마다 하나):

- 첫 사진: 홈·새 음악·차트가 모두 선반 없이 온 답 → "아직 없어요"가 아니라 "음악을 보내 주지 않아요" 카드. 같은 답에 `logged_in` 0이고 되살리기도 실패 → "로그인이 풀렸어요".
- 둘째 사진: 목록 부품이 없는 목록 답 → "열 수 없어요". 제목과 커버는 누른 카드의 것 그대로.
- 선반 꼴 부품은 왔는데 읽은 것이 0 → "읽지 못했어요".
- 코어: `explore`와 `page`가 실패를 삼키지 않음. `came`, `listed`, `rows_came`.
- 가짜 답은 손으로 씁니다(이 계정의 진짜 답은 본 적이 없음. 테스트 주석에 그렇게 적음).

### NM4. 빈 답을 붙들지 않기

1. F2: `rememberFeed`는 빈 피드를 `YtmKeep`에 쓰지 않고, 저장돼 있던 빈 피드는 없는 것으로 칩니다.
2. F3: 빈 답은 `minds`와 상관없이 **길어야 1분** 동안만 다시 묻지 않습니다(화면을 오갈 때마다 묻지는 않게). 파일로 남기지 않습니다. `session.isOver`인 동안 온 답도 남기지 않습니다.
3. F4: 아무것도 없는 페이지(곡, 음반, 관련 항목 모두 0)는 `YtmPages.kept`에 두지 않고 새 것으로 치지 않습니다. 다시 열면 다시 묻습니다.
4. F6: 로그아웃이 `YtmPages.kept`와 보관함 페이지(`YtmLibraryPages.forget()`)도 비웁니다(`YtmAuth.onSignOut` 같은 갈고리로. `ytm`이 `browse`를 직접 부르지 않게).
5. F7: 로그인 창에서 온 쿠키면(되살린 쿠키가 아니면) 앞 계정의 이름·사진을 올리지 않고, 프로필이 올 때까지 이름 없는 계정으로 둡니다. 프로필의 이름이 앞의 것과 다르면 붙들어 둔 것을 비웁니다. `renew`로 온 쿠키는 같은 계정이므로 아무것도 비우지 않습니다.
6. 테스트: F2, F3, F4, F6, F7 각각 하나(`YtmAgainTest`와 `YtmPagesTest` 옆에). PC는 `YtmAges.againMs = 0`이라 늘 다시 묻습니다. 그 줄을 지키는지 확인.

## 7. 넘길 때

- `core/`에서 `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo test`. 폰은 단위와 동작 테스트, PC는 컴파일과 옮긴 테스트. 실패는 환경 / 원래 있던 것 / 내 변경으로 나눠 보고.
- **실제 화면 사진 세 장**(Robolectric, `BrowseShotTest` 방식): 폴드 울트라 안쪽 화면의 홈에 "음악을 보내 주지 않아요" 카드, 커버 화면의 "열 수 없어요" 목록 페이지, 홈의 "로그인이 풀렸어요" 카드. 사용자에게 보여 줄 것입니다.
- `docs/PROGRESS.md`에 한 것과 못 한 것, `docs/DESIGN.md`에 "YouTube Music의 빈 화면은 이유를 말한다" 한 줄.
- PC가 같이 쓰는 파일이 바뀝니다(`ui/`, `core/`, `desktop/`의 세션). PC 줄(`h2ucww`)의 세션 파일 셋은 지금 이 바탕과 글자 그대로 같습니다. 폰 빌드와 PC 빌드 양쪽에 알립니다.

**[실기기]** (받기 전에는 완료로 적지 않음. 한 번에 하나씩 물음)

1. 멤버십 없는 계정으로 YouTube Music 홈: 어떤 카드가 뜨는가.
2. 그 상태로 자가 진단을 한 번 보내기 → "YouTube Music answers" 줄로 §2.5가 가려짐.
3. 다른 계정의 "다시보기 믹스"를 열면 "열 수 없어요"인가.
4. Premium 계정으로 돌아왔을 때 홈이 바로 채워지는가.
5. PC: 로그인 풀림 안내와 상태 복사의 줄이 0.7.2 때와 같은가.

## 8. 문서와 코드의 차이

`docs/PROGRESS.md`의 "PC 0.7.2" 항목은 "홈이 얇을 때 채우는 요청과 다음 페이지가 실패해도 코어는 '음악이 없어요'로 보임(`Feeds::home`)"이라고 적었습니다. 그 항목은 "여기서 고치지 않음"이라고 했지만, 지금 코드의 `home`은 그 경우 `Err`를 돌려줍니다(`feed.rs:361-364`, 주석에 12-24). 아직 그런 것은 `explore`와 `page`입니다(F5).

## 9. 제안만 (이 작업에 넣지 않음)

- **멤버십 없는 계정에서도 곡이 나오게 하기.** YouTube Music의 목록으로는 안 되므로, 일반 YouTube 검색에서 곡을 찾아 지금의 로그아웃 방식으로 트는 새 길이 필요합니다. 요청 호스트가 늘고 앨범·가사 연결이 약한 큰 작업이며, Siren이 하는 일을 바꾸므로 사용자가 정할 일입니다. NM1의 기록으로 원인이 확정된 뒤에 묻습니다.
- 로그인이 풀린 동안 곡을 틀 때 로그인 요청을 건너뛰기(PC의 `sure`와 같은 것). 재생이 실제로 늦다는 것이 확인되면.
- 보관함·앨범·아티스트 화면의 당겨서 새로 고침(전부터 있던 제안).
- 검색에 곡이 한 줄도 없을 때의 안내(같은 카드).
