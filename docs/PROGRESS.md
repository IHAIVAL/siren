# 진행 상황

다음 세션은 이 파일과 `docs/APP_REWRITE.md`, `CLAUDE.md`를 먼저 읽습니다.

## PC판 Windows 다듬기 (2026-12-23, 브랜치 `claude/project-thread-bxj3am`, PC 0.6.0 `c12caa16` 위, 0.6.1 `42b79873`까지 합침)

사용자 "하이라이트 빼고 다 필요하긴 하네"(15:24 KST) 가운데 8번. PC 0.7.0으로 19:22 KST 전달(`claude/project-thread-h2ucww`, 8c96f7c. Windows에서 전체 테스트와 설치·교체·제거 확인 통과, Defender는 아무것도 찾지 않음). `next/VERSION`은 올리지 않음. 새 라이브러리 없음.
zip이 97.5MiB로 GitHub가 저장소 파일 하나에 받는 한도(100MiB)에 가까움. 더 커지면 다른 데 올리거나 줄여야 함.

- **작업 표시줄 미리보기의 이전 / 재생 / 다음 단추**: `desktop/native/src/taskbar.rs`(`ITaskbarList3`). 곡이 없으면 단추가 흐림. 탐색기가 다시 켜지면 다시 붙임.
- **트레이 아이콘**: 누르면 창이 나오고, 오른쪽 단추(손가락은 길게 누르기)로 메뉴(재생, 이전, 다음, 열기, 끝내기). 아이콘에 올리면 곡 이름.
  - 설정 "닫으면 트레이로"는 **기본 꺼짐**. 꺼져 있으면 창을 닫을 때 지금처럼 앱이 끝남.
  - Windows의 트레이 설정에는 "OpenJDK Platform binary"로 나옴. 실행 파일이 Eclipse가 서명한 `javaw.exe`라서이고, 이름을 바꾸면 서명이 깨짐.
- **창이 안 보일 때 커버 메모리 비우기**: 최소화하거나 트레이에 넣고 5초가 지나면 지금 곡의 커버만 남기고 비움. 안 보이는 동안에는 지금 곡의 것만 새로 받음. 다시 열면 디스크에서 다시 읽음. CI의 Windows에서 커버 30장(640px)으로 재니 숨긴 뒤 8초에 모두 비워지고 앱 메모리가 741MB → 672MB.
  - 그림의 메모리는 자바 밖에 있어 자바가 치울 때만 돌아옴. 그래서 한 번 치우게 하고, 소리가 끊기지 않게 음악 옆에서 치우도록 `-XX:+ExplicitGCInvokesConcurrent`.
- **첫 화면 빠르게**: 앱이 쓰는 클래스를 빌드할 때 미리 읽어 둔 파일(`app/siren.jsa`)을 같이 넣음. 자바에 원래 있는 기능(CDS). CI의 Windows에서 창에 그림이 나올 때까지 4.6초 → 2.9초(설치한 앱을 네 번씩 켜 첫 번을 뺀 값. 클래스 8782개 가운데 8616개를 이 파일에서 읽음).
  - 푼 폴더가 약 85MB, zip이 약 18MB 커짐. 파일이 없거나 안 맞으면 자바가 예전처럼 켬.
  - 자바는 jar의 날짜가 만들 때와 같아야 이 파일을 씀. 그래서 빌드가 jar를 모두 2020-01-01로 해 두고, 설치할 때와 푼 폴더에서 처음 켰을 때 앱이 같은 날짜로 맞춤(`PcPlace.dated`). zip을 풀면 날짜가 달라지므로 푼 폴더에서는 두 번째 켤 때부터 빠름.
  - (날짜를 0으로 두면 견주지 않는다는 길은 리눅스에서만 통했음. Windows의 자바는 말없이 파일을 안 썼고, 확인 스크립트가 켜지는 시간을 재서 찾음. 이제 빌드가 `-Xshare:on`으로 자바에 물어봄)
  - 만드는 길: `handOver` → `classArchive`. 앱이 `--tour <폴더>`로 켜져 화면들을 한 번 돌고 끝남(`Tour.kt`).
  - **셰이더 저장은 넣지 않음.** Skiko에는 그 길이 없고, 다른 앱의 방법은 실행 중에 DLL을 고치는 것이라 백신이 의심할 모양임.
- **라이선스**: PC 폴더에 `licenses/`가 생김(GPL-3.0 전문, Siren과 Prism의 MIT, Apache-2.0, MPL-2.0, 부품 251개의 고지 `NOTICES.txt`). 빌드가 실제로 든 것에서 만들고(`licenses/notices.gradle.kts`), 라이선스를 알 수 없는 부품이 들어오면 빌드가 멈춤.
  - 폰의 `siren-3.8.3.apk`에는 GPL-3.0 전문도 Siren·Prism의 MIT 고지도 없음. 폰 앱은 고치지 않음. 폰 빌드도 같은 것을 쓸 수 있게 `licenses/`에 둠(쓰는 법은 그 파일 머리글. 한 번 붙여 보니 부품 278개).
- **"이 PC에 설치"**(설정 > 정보, 압축을 푼 폴더에서 켰을 때): 앱이 자기 폴더를 `%LOCALAPPDATA%\Programs\Siren\current`로 복사하고 시작 메뉴와 Windows의 앱 목록에 넣음(`PcPlace.kt`, `native/src/place.rs`). 설치용 exe·msi는 없음. 서명 없는 새 실행 파일은 0.1.1 때처럼 막힐 수 있어서이고, 실행되는 것은 지금처럼 Eclipse가 서명한 `javaw.exe` 하나. 관리자 권한, PowerShell, 예약 작업, 자동 시작은 쓰지 않음.
  - 켜진 앱은 자기 파일을 바꿀 수 없어서, 새 폴더의 Siren이 `--place`로 켜져 작은 창을 보이고 옛것이 끝나기를 기다렸다가 바꿈. 새것이 창을 띄우지 못하면 전 버전을 되돌리고 알림.
  - Windows 사용자 이름에 그 PC의 언어로 쓸 수 없는 글자가 있으면 설치하지 않고 이유를 말함(자바가 그런 폴더에서 켜지지 않음).
- **제거**: 설정 > 정보의 "Siren 제거"나 Windows의 앱 목록. 작은 창이 먼저 묻고, "내 데이터도 지우기"는 따로 켜야 함(기본 꺼짐). 음악 파일은 건드리지 않음. 앱 폴더는 `Uninstall.cmd`가 지움(이름을 아는 폴더만).
- **업데이트**(`PcUpdate.kt`, 설정 > 정보와 계정 창의 "업데이트 확인"): 이 저장소의 GitHub 릴리스 `pc-v<버전>`에서만, https로만. zip의 SHA-256을 릴리스의 `.sha256` 파일과 GitHub가 따로 센 값에 모두 견줌. 누르기 전에는 받지도 바꾸지도 않음. 설치한 앱만 하루 한 번 새 버전이 있는지 봄(끌 수 있음).
  - 서명 확인(Ed25519)은 넣어 두고 꺼 둠: `PcUpdate.KEY`에 공개 키를 넣으면 그때부터 `.sig`가 없거나 틀린 릴리스를 거부함.
  - **PC 릴리스는 아직 없음**(사용자가 말할 때까지 공개하지 않음). 그래서 지금은 늘 "최신 버전이에요". 첫 릴리스에는 `siren-pc-<버전>.zip`(안에 `Siren/` 폴더)과 `siren-pc-<버전>.zip.sha256`을 올려야 함. 만드는 워크플로는 아직 없음.
  - Nucleus(MIT)는 쓰지 않음: 서명 없는 NSIS exe가 필요하고, 숨은 PowerShell을 `ExecutionPolicy Bypass`로 돌려 설치함.
- **PC 첫 릴리스를 올릴 때**: 태그 `pc-v<버전>`, "latest" 표시는 끔(폰의 업데이트는 `next-v`만 읽지만, 사람이 보는 "최신"은 폰 앱이어야 함).
- **확인한 것**: CI의 Windows Server 2025, 커밋 `f6884494`(실행 51294614225).
  - Rust 검사와 PC 전체 테스트 통과. Defender는 건네줄 폴더와 설치된 폴더에서 아무것도 찾지 않음(CI의 Defender는 0.1.1 때 막힌 파일도 통과시켰으므로 사용자 PC에서도 그렇다는 보장은 아님).
  - `desktop/place-check.ps1`: 푼 폴더에서 설치 11초, 시작 메뉴로 켜기, 켜 둔 채 새 버전(99.0.0)으로 바꾸기, 켜지지 못하는 버전에서 7.7초 만에 전 버전으로 되돌리기, 제거(먼저 묻고, 데이터는 남음).
  - 이 실행에서 YouTube Music 검색 하나가 YouTube 쪽에서 연결이 끊겨 실패. 같은 코드의 앞선 세 번은 통과해서 CI의 네트워크 탓으로 봄.
  - 진짜 GitHub 릴리스로 하는 업데이트는 해 보지 못함(릴리스가 없음). 받기와 견주기는 시험용 응답으로, 바꾸기는 위의 스크립트로 확인.
  - CI의 Windows에서 잡아 고친 것: 시작 메뉴 바로 가기의 인자가 `@`로 시작하면 Windows가 넘겨주지 않음(앞에 `-Xshare:auto`). 다른 Siren이 켠 Siren은 오류를 4KB 넘게 말하면 멈춰 있음(읽는 이가 없어서. 이제 버림). jar의 날짜(위).
[실기기: PC]
- [ ] 작업 표시줄의 Siren에 올리면(손가락은 길게) 미리보기에 단추 셋이 보이고, 눌러서 곡이 바뀜
- [ ] 트레이 아이콘이 보임. 처음에는 `^` 안에 숨어 있음. 누르면 창이 나오고, 길게 누르면 메뉴
- [ ] 설정에서 "닫으면 트레이로"를 켜고 창을 닫으면 음악이 이어지고, 트레이에서 다시 열림. 끄면 닫을 때 앱이 끝남
- [ ] Windows를 라이트·다크로 바꿔도 단추와 아이콘이 잘 보임
- [ ] 재생 중에 최소화하고 10초 넘게 두어도 소리가 끊기지 않고, 다시 열면 커버가 바로 돌아옴
- [ ] 처음 켤 때와 두 번째부터 켤 때가 전보다 빠르게 느껴짐
- [ ] 설정 > 정보 > "이 PC에 설치"를 누르면 다시 켜지고, 시작 메뉴에 Siren이 있음. 로그인과 설정이 그대로. 작업 표시줄에 고정하고 껐다가 고정한 아이콘으로 켜짐
- [ ] 설치한 뒤 Windows의 미디어 창에 이름이 Siren으로 나옴
- [ ] 새 테스트 zip에서 "이 PC에 설치"를 누르면 설치된 것이 그 버전으로 바뀜
- [ ] Windows 설정 > 앱에서 Siren을 제거하면 먼저 묻고, 데이터를 남기고 지운 뒤 다시 설치하면 로그인이 이어짐

## PC판 0.6.1: Soloist 확인 페이지 (S0) (2026-12-23, 브랜치 `claude/project-thread-h2ucww`)

사용자 카드 "로갈리 확인부터 시작"(15:37 KST). 계획은 `docs/SOLOIST_PLAN.md` §7.1(브랜치 `claude/project-thread-hjonvn`). S0만: 재생 경로, `core/`, `next/`, `ui/`는 그대로. 16:44 KST 전달(42b7987. Windows에서 전체 테스트 통과, Defender는 아무것도 찾지 않음). 진짜 Soloist로는 아직 돌려 보지 않음.

- **자리**: 설정 > 정보 > "Soloist 확인"(`SoloistPage.kt`). 단계 진행은 `SoloistCheck.kt`, zip 검사·글 읽기·이벤트는 `SoloistRules.kt`, 보고서는 `SoloistReport.kt`, Windows 부분은 `native/src/soloist.rs`.
- **Soloist 파일은 저장소, CI, zip 어디에도 없고 Siren이 받지도 않음.** 사용자가 Spotify 쪽에서 받은 zip을 고름. 확인 폴더는 `%LOCALAPPDATA%\Siren\soloist-probe`, "모두 지우기"가 통째로 지움.
- **키**: 가린 칸 → `setup-api-key`의 표준 입력으로 한 번 → 지움. Siren은 저장하지 않음. 그 명령이 한 말은 화면에도 보이지 않음(줄 수만).
- **보고서**: 결과 틀(`SoloistResults`)에 숫자, 예/아니요, 정해 둔 이름만 들어감. 키를 넣기 전의 `--version`·`--help`와 서명자만 글이고, 사용자 이름·주소·메일·링크를 가림. 테스트가 가짜 Soloist(`FakeSoloist.kt`, 문서대로 지어낸 것)에 키·계정·곡·포트·경로를 흘려 넣고 처음부터 끝까지 돌려 보고서에 없음을 봄.
- Soloist는 Job Object로 묶어 Siren이 어떻게 끝나든 같이 끝남. 묶지 못하면 켜지 않음.
- **지시서와 다르게 한 것**: ① 페이드를 Web API보다 앞에 둠(Web API 뒤에는 곡이 멈춰 다시 틀어야 함) ② `set_volume` 페이드는 100이 아니라 지금 음량에서 내렸다 그 음량으로 되돌림(줄여 듣던 사람에게 갑자기 커지지 않게) ③ zip의 "인터넷에서 받음" 표시를 푼 exe에도 붙임(탐색기가 푸는 것과 같게).
- 새 라이브러리 없음. `windows` 크레이트의 기능 여섯과 실행 이미지의 `java.net.http` 모듈만 더함.

[실기기: PC]
- [ ] 로갈리에서 페이지를 위에서부터 끝까지, 보고서를 계획 스레드로

## PC판 통합 모드 (2026-12-23, 브랜치 `claude/project-thread-os092p`, `4ap90z` `32bfd014` 위)

사용자 "ㄱㄱ"(12:33 KST, "PC에도 통합 모드(홈·보관함)를 넣을까요?"에 대한 답). 폰의 화면과 규칙을 그대로 씀(PC용 사본 없음). `next/VERSION`은 올리지 않음. PC판 0.6.0으로 15:12 KST 전달(`claude/project-thread-h2ucww`, e5b7c5a. Windows에서 전체 테스트 통과, Defender는 아무것도 찾지 않음, YouTube Music 곡은 이번에도 CI 컴퓨터에서 막힘). 사용자 PC에서 보기 전이라 끝난 것은 아님.

- **들어간 것**: 계정 창의 토글이 통합 / 내 기기 음악 / Spotify / YouTube Music 네 칸. 통합 홈, 보관함, 좋아요, 플레이리스트, 앨범, 아티스트, 탐색, 앨범·아티스트 페이지의 소스 칩, 전체 검색. 창 배치 1·2·3 모두.
  왼쪽 보관함 칸(배치 2·3)도 통합일 때 모든 소스의 목록을 보이고, ＋가 공용 플레이리스트를 만듦. 설정 > 홈·탐색 화면은 폰의 것(`settings/HomeRows.kt`로 떼어 같이 씀).
- **PC에 처음 온 것**: 공용 플레이리스트와 좋아요 저장. 폰과 같은 연결 코드 하나(`ui/…/playlist/SharedLikes.kt`)를 폰의 `SirenApp`과 PC의 `PcApp`이 같이 씀.
  그래서 전에 PC에 없던 YouTube Music 곡의 ♡와 ＋, 대기열을 공용 플레이리스트로 저장, 소스가 섞인 대기열을 다시 켰을 때 되살리기도 됨.
- 처음 모드는 바꾸지 않음(전에 쓰던 모드 그대로). 새 설치의 기본 모드는 아직 묻지 않은 것(Q11).
- `PcApp.kt`의 `startedAway`를 지우고 코어의 길(`dteces`)을 씀.
- PC 위쪽 줄의 새 검색칸(`emraa5`)을 그림으로 봄: 넓은 칸, 좁은 칸, 다크 모두 맞음. 가장 좁을 때 안내 글은 "Spotify에서 …"로 줄어듦.
- **찾아 고친 것(폰에도 있음)**: 목록이 끝난 뒤 ▶를 누르면 재생 중으로 보이면서 소리가 안 나는 일이 가끔 남음. `28e35718`이 곡을 처음으로 보내지만, 디코더가 처음으로 돌아가기 전에 출력이 다음 소리를 달라고 하면 다 쓴 옛 조각을 보고 다시 "끝"으로 침.
  끝나는 순간에 앞으로 끌어도 같음. 이제 다른 자리로 보낸 곡의 옛 조각이 떨어진 것은 끝으로 치지 않음(`core/siren-audio` `mixer.rs`).
  테스트 `a_song_sent_back_at_its_end_sounds_also_when_the_output_is_quicker`(고치기 전 실패, 뒤 통과). PC 테스트 `a list plays to its end without a gap`이 이 때문에 실패했음.
- **첫 Windows 빌드가 찾아 고친 것(폰에도 있음)**: Spotify를 처음 연결하면 좋아요가 한 페이지(50곡)뿐이어도 1분을 기다린 뒤에야 통합 좋아요에 들어옴. 이제 다음 페이지가 있을 때만 기다림(`LikedList`, 테스트 `aListOfOnePageIsThereAtOnceTheFirstTime`).
- **PC만의 것**: Windows에서는 `File.renameTo`가 이미 있는 파일을 바꾸지 못함(Java 문서, Windows에서 재현해 보지는 않음). 커버 색, 아티스트 사진, 좋아요 목록을 두 번째부터 저장하지 못했을 것이라 `keep/SwapIn.kt`로 바꿈.
- **아직 PC에 없는 것**: 음악 서버, 움직이는 커버와 Canvas, 영상 가사 읽기, Siren 링크.
- 테스트(클라우드): Rust 전체, fmt·clippy 깨끗함. PC 앱 60개(소리 고침과 설정 화면을 넣은 뒤에는 `PcPlayerTest`와 `PcUnifiedTest`만 다시), PC와 같이 쓰는 화면 191개, 폰 단위와 화면 동작 묶음 전체. 새 실패 없음.
  처음에 실패했다가 따로 다시 돌려 통과한 것 둘: `SplitCornersShotTest.tabletSide`(전부터 가끔 실패), `PcScreensTest.homeBesideThePlayer`(창을 닫을 때 Compose 안에서 `LayoutNode … not found in RectList`. 다른 테스트와 같이 돌던 한 번뿐이고 따로 두 번 통과. 원인은 모름).
  폰 단위 테스트는 메모리가 모자라 프로세스 하나가 죽어, 못 돈 19개 클래스를 따로 돌림(통과).
  그림은 `./gradlew -p desktop test`의 `PcUnifiedTest`가 `desktop/build/outputs/pc-shell/8_*.png`로 만듦(1280×720, 지어낸 계정과 곡).

[실기기: PC]
- [ ] 계정 창에서 통합을 고르면 홈과 보관함이 합쳐지고, 다른 칸으로 바꾸면 전과 같음. 껐다 켜도 고른 모드 그대로
- [ ] 진짜 Spotify·YouTube Music 계정으로 통합 홈이 뜨는 빠르기, 손가락 스크롤
- [ ] ＋로 좋아요를 누르면 Spotify·YouTube Music 계정에도 들어감(YouTube Music 곡 포함)
- [ ] 공용 플레이리스트를 만들고, 소스가 다른 곡을 섞어 넣고, 이어서 재생됨. 앱을 껐다 켜도 남음
- [ ] 앨범 페이지의 칩으로 소스를 바꾸면 그 소스로 재생됨
[실기기: 폰]
- [ ] 기기 곡 하나짜리 목록을 끝까지 듣고 ▶를 여러 번 되풀이해도 매번 처음부터 소리가 남

## 3.13.0 테스트 빌드: 합친 것 (2026-12-23, 브랜치 `claude/project-thread-4ap90z`)

사용자용 테스트 빌드(폰 + 워치). main 병합·태그·릴리스 없음. CI 182(`6a30b8b`)는 아래 문제가 있어 전달하지 않음. 전달본은 CI 183(`605e080d`): 단위 2,042개, 화면 동작 1,035개, 실패 0.

- 바탕: `claude/project-thread-yn0kpx` `7c6287ab`(3.12.0 + RC5·RC6·RC7 + U6)와 그 뒤 `28e35718`(끝난 목록에서 ▶를 누르면 소리가 안 나던 것).
- 사용자 09:24 KST "사이렌 테스트 아이콘 회색으로 만들자": 테스트 앱의 아이콘만 회색(폰·워치, `next/src/testapp`). 정식 아이콘은 그대로. `TestIconTest`.
- **찾아 고친 것: YouTube Music을 처음 검색할 때 앱이 꺼짐.** 코어가 만든 스레드가 Kotlin을 부르고, 그 Kotlin이 다시 코어를, 코어가 또 Kotlin을 부르면(새 HTTPS 연결의 인증서 확인)
  안쪽 부름이 끝날 때 JNA가 그 스레드를 자바에서 떼어 냄. 바깥 부름이 아직 도는 중이라 Android가 앱을 끝냄(PC의 자바는 "JNA: could not detach thread" 경고만).
  - 고침: 코어가 만든 스레드는 한 번 Kotlin을 부르면 끝날 때까지 붙어 있음(`Native.detach(false)`). 바인딩 생성기(`core/siren-ffi/src/bin/uniffi-bindgen.rs`)가 모든 콜백 앞에 넣음. UniFFI가 만드는 코드의 모양이 바뀌면 빌드가 멈춤.
  - 테스트 `CoreTest.aThreadOfTheCoresStaysTheSameThreadWhileItLives`(고치기 전 실패, 뒤 통과).
  - 3.12.0까지는 겹쳐 부르는 곳이 없음(코드로 봄). PC판은 경고만 나지만 같은 고침을 받을 것.
- 새 확인 장치 `.github/workflows/update-check.yml` + `.github/update-check/`: 진짜 릴리스 APK를 에뮬레이터에 깔고, 옛 빌드(`OLD`)에서 저장한 것이 업데이트 뒤에도 같은지, 곡이 나오는지, 앱을 새로 켜서 YouTube Music을 처음 검색하는 것을 30번 봄.
  앱의 코드에는 아무것도 더하지 않음(확인용 파일은 CI에서만 끼워 넣음).

고친 뒤 에뮬레이터에서 앱을 30번 새로 켜서 YouTube Music을 처음 검색: 30번 모두 됨(고치기 전에는 첫 번째에 꺼짐).

에뮬레이터에서 본 것(3.12.0 → 3.13.0; 업데이트는 꺼짐을 고치기 직전 코드로, 나머지는 고친 코드로): 재생목록, 좋아요, 기기 연결, 연결한 가사, "가사 없음", 가사 시간 조절, 음악 서버와 비밀번호, Spotify 로그인, 보내기를 기다리던 것이 그대로. mp3·flac·m4a 재생, 다음 곡으로 넘어감, 화면 끄고 75초, 섞인 목록, 여러 곳에서 가사 찾기.
**해 보지 못한 것**: YouTube Music 곡 재생(YouTube가 테스트 컴퓨터에는 소리 주소를 안 줌), 진짜 Spotify(계정 없음).

- [ ] [실기기] 3.12.0 위에 깔아도 재생목록·좋아요·기기 연결이 그대로(다시 연결하지 않아도 됨)
- [ ] [실기기] 화면 끄고도 이어서 재생
- [ ] [실기기] 여러 소스가 섞인 대기열
- [ ] [실기기] 가사가 전처럼 찾아짐
- [ ] [실기기] YouTube Music 검색, 곡을 1분 넘게
- [ ] [실기기] 통합 모드의 앨범·아티스트 페이지에서 소스 바꾸기
- [ ] [실기기] 워치 앱과 연결

## 대기열 패널: 멈춤 없애기, 스프링, 아래 3분의 2를 덮는 모양 (2026-12-23, 브랜치 `claude/project-thread-9bfyea`, `fvl0i9` `1e900399` 위)

`next/VERSION`은 올리지 않음(3.13.0 다음 빌드에 들어감). 계획과 잰 값: `docs/CIDER_MOTION_PLAN.md`(1~3단계의 결과는 8장).

- 사용자 10:07 KST "지금 참고용으로 CIDER 다시 보는데 애니메이션 쫀쫀함이 너무 달라 너무", "아래쪽 확장메뉴 이정도만 되면 좋겠네", 10:53 카드 "Cider처럼, Siren 줄 그대로"(이전/다음 버튼 없음).
- 올라오다 멈칫하던 것: 패널이 보이는 첫 프레임에 대기열 전체를 만들고 있었음. 이제 가만히 있을 때 첫 화면 분량을 미리 만들어 두고(`QueueAhead`), 나머지는 다 올라온 뒤에 만듦. 컴퓨터에서 잰 첫 프레임의 일 160 → 28 ms(35곡).
- 손을 떼면 손가락 속도를 이어받는 스프링으로 가고, 탭하면 0에서 속도를 올림(`PlayerMotion.SHEET_SPRING`). 끝을 넘지 않음. 이 패널에만.
- 패널은 칸 높이의 32 % 아래를 덮고(적어도 상태바 아래 156dp), 커버와 영상은 그 위에 그대로. 곡 정보 줄은 패널 바로 위, 뒤에 커버가 밝은 만큼만 그늘. 면은 커버 색에서 만든 불투명한 색(`SheetLook`).
  한 열 플레이어 모두 한 코드(커버 화면, 폰, 와이드 폴드, 세로 스플릿), 곡 정보 패널도 같음. 두 칸 화면은 그대로.
- 지운 것: 화면을 커버 색으로 덮던 `PlayerLayout.wash`와 `Stage.sheetWash`.
- 기대값을 바꾼 테스트(사용자가 모양을 고름): `LayoutTest.sheetRaisesTheBlockToTheTop` → `theSheetCoversTheLowerTwoThirdsWithTheBlockOverIt`(156dp → 32 %, 폰 하나 → 한 열이 되는 모든 창). `TopLightShotTest`는 없어진 인자 하나만 뺌.
  새 테스트: `QueueAheadTest`, `SheetSpringTest`, `SheetLookTest`.
  `BehaviourTest`의 노드 찾기는 화면에 놓인 것만 봄(미리 만들어 둔 대기열은 만들어졌지만 놓이지 않았는데, 테스트가 읽는 날것의 트리에는 옛 자리로 남아 있어 제목을 거기서 찾았음).
- 테스트(클라우드, 전체 한 번): 단위 2,021개 중 1개, 동작 77개 중 2개 실패, PC와 같이 쓰는 화면 185개 통과. 실패는 `SplitCornersShotTest.tabletSide`와 `AccountSwipeTest`(둘 다 전부터 가끔 실패, 따로 다시 돌려 통과. 뒤의 것은 `emraa5`에서 고침)와 `BehaviourTest`의 L6(위의 노드 찾기, 고친 뒤 다시 돌려 통과).

[실기기]
- [ ] 대기열 패널을 끌어 올리고 놓을 때, 눌러서 열 때 멈칫하지 않음(화면 녹화에서 같은 그림이 2프레임 넘게 이어지지 않음). 곡이 많은 대기열로, 플레이어를 연 직후에도
- [ ] 빠르게 튕겨도 끝에서 튀지 않음
- [ ] 패널 위로 커버나 Canvas가 그대로 보이고, 밝은 커버에서도 제목과 막대가 잘 읽힘
- [ ] 폴드 울트라 커버와 세로 스플릿, 와이드 폴드 커버에서 같은 모양
- [ ] 가사 화면에서 패널을 올렸다 내려도 겹치는 것이 없음

## 다른 기기에서 이 폰으로 Spotify를 틀면 넘겨주기 (2026-12-23, 브랜치 `claude/project-thread-dteces`, `28e35718` 위)

사용자 "ㅇㅇ"(10:14 KST, "PC판처럼 넘겨줄까요?"에 대한 답). `next/VERSION`은 올리지 않음(3.13.0 다음 빌드에 들어감). 휴대폰 확인 전이라 끝난 것은 아님.

- **증상**: 기기 음악이나 YouTube Music 곡이 나오는 동안 PC 등에서 이 폰을 골라 Spotify를 틀면, 숨은 웹 플레이어는 소리를 내는데 두뇌는 그 말을 버림(`Spotify::page_state`가 `yielded`면 돌아감).
  가짜 웹 플레이어와 가짜 폰을 붙인 테스트로 먼저 재현함: 둘 다 소리가 남. 진짜 폰에서는 오디오 포커스 때문에 원래 곡이 스스로 멈출 수도 있는데, 그때도 화면에는 멈춘 원래 곡이 남고 버튼이 Spotify에 닿지 않음(테스트로 확인).
- **규칙**(길은 하나, 코어 `Spotify::outside` → `Brain::spotify_came`): 밖에서 시작된 것이면 원래 곡을 멈추고, 공유 대기열과 폴백 목록을 끝내고, 이미 나오는 Spotify를 그대로 화면에 올림. Spotify에 새로 요청하는 것은 없음.
- **밖에서 시작한 것으로 치는 때**: 이 폰의 웹 플레이어가 스스로 재생 중이라고 하고, 0.7초 뒤 다시 물었을 때 곡이 앞으로 가 있을 때만. `/me/player`의 답은 쓰지 않으므로 다른 기기에서 나오는 Spotify는 폰의 곡을 멈추지 않음.
- **아닌 것**: 멈춘 채 넘어온 세션, 다시 연결됨, 재생 중이라면서 그 자리에 선 것, 리모컨으로 쓰는 동안, 폴백 모드에서 Spotify가 못 트는 곡을 지나 다음 곡으로 간 것, Siren 링크로 받은 곡.
  앱이 튼 Spotify가 늦게 시작한 것(20초 안)과 원래 곡이 시작한 지 3초 안에 저절로 이어진 것은 다시 멈춤.
- **같이 고쳐진 것**: Spotify 곡을 누르고 곧바로 기기 곡을 누르면 늦게 시작한 Spotify가 겹쳐 나오던 것. 아직 보내지 않은 재생은 이제 보내지 않고, 그 재생에 대한 "소리가 안 남" 알림도 뜨지 않음.
- **알고 받아들인 것**: 원래 곡을 튼 지 3초 안에 다른 기기에서 틀면 한 번 멈춤(다시 누르면 됨).
- **테스트**: `core/siren-play/tests/outside.rs` 12개(먼저 쓴 10개 가운데 넘겨주기와 늦은 시작을 보는 7개가 고치기 전 코드에서 실패), 앱을 통째로 쓰는 `StartedHereTest` 2개.
  `golden/play/router.json`의 두 단계를 다시 적음: "a run of anything, 31"은 바로 이 겹침이 적혀 있던 것(이제 Spotify를 멈춤), "37"은 대신 트는 곡이 나온 뒤에 뜨던 "소리가 안 남"(이제 안 뜸).
  결과(클라우드): Rust 전체 통과, fmt·clippy 깨끗함. 단위 2,011개 중 건너뜀 103, 실패 1(`SplitCornersShotTest.tabletSide`, 3.12.0에서도 한 번 있던 간헐 실패. 따로 돌리면 통과).
  화면 동작 묶음은 전체를 끝까지 돌리지 않음. 도중에 `AccountSwipeTest`가 한 번 실패했으나 따로 돌리면 통과(이 변경은 화면 파일을 건드리지 않음).
- PC판이 이 코어를 합치면 `PcApp.kt`의 `startedAway`는 지우고 이 길을 쓰면 됨.

[실기기] 확인할 것
- [ ] 기기 음악이 나오는 동안 PC나 다른 폰의 Spotify에서 이 폰을 골라 재생: Spotify만 들리고, 화면·알림이 그 곡으로 바뀌고, ⏸·⏭이 들음
- [ ] YouTube Music 곡이 나오는 동안 같은 것
- [ ] 화면이 꺼졌거나 다른 앱을 쓰는 동안 같은 것(숨은 웹 플레이어가 자고 있을 수 있음)
- [ ] 다른 기기에서만 Spotify를 틀면 이 폰의 곡은 그대로 나옴
- [ ] Spotify 곡을 누르고 곧바로 기기 곡을 누르면 기기 곡만 나옴
- [ ] 폴백 모드와 Siren 링크로 넘기기가 전과 같음

## 검색창 새 모습과 새 방식 입력창 (2026-12-23, 브랜치 `claude/project-thread-emraa5`, `yn0kpx` `28e35718` 위)

`next/VERSION`은 올리지 않음(다음 테스트 빌드에서). 휴대폰 확인 전이라 끝난 것은 아님(아래 목록). 계획: `docs/SEARCH_FIELD_PLAN.md`, 그림: `/mnt/project-files/search-field/built/`.

- **검색창**(사용자 카드 12-23 09:51 KST "나 · 라벨이 안에"): 비어 있으면 큰 글씨로 어디서 찾는지("전체에서 검색" 등), 누르면 그 글씨가 작아져 위로 가고 입력이 그 아래. 누르는 동안 돋보기와 라벨이 강조색, 유리가 조금 밝아짐. 바의 크기·자리·탭에서 바뀌는 움직임은 그대로.
- **×**(진행 세션이 정함, 사용자에게 알림): 글자가 있으면 지우기만 하고 키보드는 그대로, 빈 칸에서 누르면 검색을 닫음. 그래서 `BehaviourTest` B8의 × 부분을 이 동작에 맞게 바꿈(한 번에 닫히던 것을 두 번으로).
- **공용 입력칸 `SirenField`**(`ui/…/ui/SirenField.kt`): 같은 모습을 나머지 9곳에. 다른 칸에도 쓰는 것은 진행 세션이 정함(사용자의 결정 아님, 그림은 보여 드림). 한 줄은 56dp에 ×, 가린 칸은 × 대신 눈 단추, 여러 줄은 라벨이 늘 위에 있고 × 없음(긴 글이 한 번에 사라지지 않게).
- **값 기반 `BasicTextField` 10곳과 `VisualTransformation` 3곳을 모두 상태 방식으로 옮김.** 한글·일본어 조합이 끊기지 않게: 글자는 입력창의 `TextFieldState`에만 있고 앱은 읽기만, 밖에서 쓸 때는 글자가 다를 때만(`TextFieldState.put`). 검색창의 상태는 `SearchState.field`(문자열을 두 군데 두고 맞추지 않음).
- 계획과 다르게 한 것
  - 의견과 연결 코드의 길이 제한은 `maxLength` 대신 `CutAt`: `maxLength`는 넘치는 붙여넣기를 통째로 거절해서, 지금처럼 앞부분을 남기게.
  - 비밀번호와 키 칸은 `rememberTextFieldState`를 쓰지 않음(화면 저장 상태에 글자가 남으므로 `remember`만).
  - 서버 주소를 바꾸면 믿은 인증서를 버리는 것은 그대로이고, 저장·확인할 때 한 번 더 봄(그 인증서를 믿은 호스트·포트가 아니면 넣지 않음).
- 테스트: 새 것 `SearchFieldTest`(가상 키보드 연결로 한글 자모·일본어 조합, 조합 중 ×·Enter·검색어 고르기, 바가 다시 구성되지 않는지), `FieldShotTest`(검색창 상태 넷, 두 테마), `SirenFieldTest`. 클라우드에서 단위 2,009개(건너뜀 103), 화면 동작 90개, PC 공용 화면 182개. 내 변경으로 난 실패는 테스트 장치 하나뿐이라 고치고 그 묶음 12개를 다시 돌려 통과(아래 `NetSettingsPageTest`).
  처음에 남았던 실패 1개(`AccountSwipeTest`, 바탕 `28e35718`에서도 이 컴퓨터에서는 실패, CI 182에서는 통과)는 **테스트의 타이밍 문제**라 테스트를 고침: 계정 사진을 살짝 당기는 것은 앱에서 요청을 보내지 않음. 홈이 처음 열리며 다른 스레드에서 늦게 묻는 좋아요 목록(`/me/tracks?limit=50`, 최근 들은 곡의 ✓용)이 첫 당김과 겹쳐 보였음. 이제 홈이 다 열린 것을 확인한 뒤 당김. 검사는 그대로이고, 당길 때 일부러 요청을 넣으면 실패하는 것도 확인.
- 테스트 장치: `Frames.front`(창이 앞에 있다고 알림, 없으면 입력창이 키보드와 이어지지 않음), `BehaviourRig.likedIo`(좋아요 목록을 읽지 않는 검사는 시작이 1분 빨라짐), `NetSettingsPageTest`의 Android 17 검사는 버전 번호만 37로 바꾼 것이라 가린 칸이 부르는 Android 17 클래스의 답을 넣어 줌(확인하는 것은 그대로).

[실기기] 확인할 것
- [ ] 삼성 키보드 한글(쿼티, 천지인): 검색창에서 글자가 끊기거나 두 번 들어가지 않고, 지울 때 자모 단위로 지워짐
- [ ] 삼성 키보드 일본어(플릭): かな를 넣고 漢字로 바꿔도 그대로
- [ ] 조합 중에 Enter, ×, 추천어, 최근 검색어, 범위 칩을 눌러도 글자가 남거나 겹치지 않음
- [ ] 조합 중에 화면을 돌리거나 접고 펴도 글자와 커서 자리가 그대로
- [ ] ×를 누르면 글자만 지워지고 키보드가 그대로, 빈 칸에서 한 번 더 누르면 닫힘
- [ ] 가사 고치기: 긴 가사 붙여넣기, 스크롤, 커서 손잡이
- [ ] 서버 비밀번호 칸: 눈 단추로 보이기·가리기, 키보드가 추천어를 띄우지 않음
- [ ] PC 창: Windows 한글 입력기로 검색

## 검색창 새 모습 시안 (2026-12-23, 시안만, 브랜치 `claude/project-thread-9wrwnh`, `yn0kpx` `7c6287ab` 위)

앱 코드는 바꾸지 않음. 계획과 시안: `docs/SEARCH_FIELD_PLAN.md`, 그림 `/mnt/project-files/search-field/`.

- 사용자가 Material의 새 입력창 문서를 보내고 검색창 시안을 요청. 새 모습의 값은 Compose Material 3 1.6.0-alpha03 소스에서 확인(둥근 모서리, 밑줄 없음, 톤 바탕, 라벨이 칸 안).
- 둥글기·밑줄 없음·톤 바탕은 Siren 검색창이 이미 갖고 있어, 시안은 상태 표현(가)과 칸 안의 라벨(나) 둘. 강조색 바탕은 오류처럼 보여 뺌.
- **방향은 나 · 라벨이 안에로 정함**(사용자 카드 12-23 09:51 KST). ×의 동작(글자가 있으면 지우기만, 빈 칸에서 닫기)과 다른 입력창에도 같은 모습 쓰기(공용 `SirenField`)는 사용자에게 묻지 않고 추천대로 정함(진행 세션의 판단, 사용자의 결정 아님). 코딩 대기.
- 고른 뒤 코딩할 때 예전 방식 입력창도 같이 옮김: 오늘 세면 값 기반 `BasicTextField` 10곳, `VisualTransformation` 3곳. 한글·일본어 조합이 주된 위험(계획 4.2, [실기기] 4.3).

## Canvas: 바로 다음 선까지만, 짧은 화면은 가운데 맞춤 (2026-12-23, 브랜치 `claude/project-thread-fvl0i9`, `28e35718` 위)

`next/VERSION`은 올리지 않음(3.13.0 다음 빌드에 들어감). 시안: `/mnt/project-files/canvas-divider/new-lines/`.

- 사용자 09:08 KST "이건 저 아래까지 안내려도 되잖아", 09:28 "모든 선을 그 요소간에 중간위치로 적용하고 9:16 놨을때 넘으면 바로 다음 선까지 확장?", 09:56 "ㅇㅇ".
  - 선 다섯 개를 모두 두 요소의 한가운데로(`ClipPlace.linesOf`). 영상 끝은 흐려지며 끝나므로 흐려지는 폭의 가운데가 그 자리에 옴. 가사 위의 선은 위에 요소가 없어 그대로.
  - 영상은 화면 폭으로 놓았을 때의 끝에서 **바로 다음 선**까지만 커짐(`CanvasFit.toLines`; 전에는 양옆 12 % 안에서 가장 먼 선). 12 % 한도는 그대로.
  - 선을 영상 높이의 2 % 안쪽으로 넘으면 그 선에 닿은 것으로 봄(`LINE_SLACK`): 옆은 안 잘리고 끝만 그만큼 잘림.
  - 폴드 울트라 커버에서 양옆 잘림: 9:16 10.3 → 2.7 %, 9:18 5.3 → 1.0 %, 3:4 8.1 → 0 %. HERO는 크기 그대로, 8dp 아래.
- 사용자 09:51 "와이드는 9:16보다 긴건 다 짤리는데 어디부터 자르지?": 창보다 긴 영상은 Spotify 앱처럼 폭을 채우고 위아래를 똑같이 자름(`CanvasFit.tall`, `centresTall`; 폰과 커버 화면).
  와이드 폴드 커버(475 × 751dp): 9:16 5.5 %, 9:18 10.5 %, 9:19.5 13.5 %씩.
- 사용자 09:57 "스플릿뷰를 왜 자꾸어려워하는지 모르겠네. 세로는 커버랑 같잖아?": 세로로 든 안쪽 화면의 스플릿 플레이어는 커버 화면과 같은 코드(`ClipPlace.Rest.asCover`), 따로 두던 배치는 지움.
- 사용자 10:54 카드 "똑같이 자르기"(시안 `/mnt/project-files/canvas-divider/inner-screens/`): 안쪽 화면도 긴 영상은 위아래를 똑같이 자름. 12-07의 "맨 위부터"를 대신함.
  - 전체화면(`CanvasFit.centred`): 폭은 전처럼(3:4 이상). 폴드 울트라 9:16 아래 25 % → 위아래 12.5 %씩, 9:18 16.7 %, 9:19.5 19.3 %, 3:4 2.6 %, HERO 2.3 %씩.
    와이드 폴드 세로는 양옆에 13dp만 남던 것을 채움(9:16 12.7 %씩). 태블릿 세로 전체화면도 같은 코드(9:16 5.1 %씩).
  - 가로로 든 화면과 태블릿의 스플릿도 커버와 같은 코드(`Rest.split`), 스플릿만의 배치는 다 지움. 와이드 폴드 가로 9:16 아래 14.7 % → 위아래 7.4 %씩.
  - 두 칸 전체화면(가로)은 전부터 가운데 맞춤이라 그대로. 직접 넣은 커버 사진도 그대로.
- HERO가 내려가면서 어두운 장면에서 맨 위 띠가 살짝 밝아지던 것(영상 평균색이 15 % 섞임)을 `topBlurK`에서 막음.
- 기대값을 바꾼 테스트(사용자가 규칙을 바꿈): `CanvasLinesTest`의 선 위치와 "가장 먼 선" → "바로 다음 선", HERO의 제목 위 선, `ultraMainFullIsAtLeastThreeToFour`와 `aBandedPictureThatNearlyFillsTheWindowDoes`의 위아래 자리, `theSplitPaneZoomsABandedPictureToThePlateau`(커버의 규칙으로), `BehaviourTest` CV12(폰).
  새 테스트: `everyLineIsHalfWayBetweenItsTwoElements`, `aClipTallerThanAShortScreenIsCutAlikeAtTopAndFoot`, `aSplitPaneIsTheCoverScreen`, `CanvasEdgeCoverTest`의 새 자리.
- 알려 둘 것: 와이드 폴드 커버를 세로로 들면 HERO는 여전히 검은 띠째 나옴(전과 같음, 고치지 않음).

[실기기]
- [ ] 폴드 울트라 커버와 세로 스플릿: 9:16 영상이 아티스트와 진행 막대 사이에서 끝나고 양옆이 거의 안 잘림
- [ ] 폴드 울트라 커버와 세로 스플릿: HERO가 가사와 제목 사이에서 끝남, 어두운 장면에서 맨 위가 밝지 않음
- [ ] 와이드 폴드 커버(세로): 9:16보다 긴 영상이 위아래 똑같이 잘림
- [ ] 폴드 울트라 안쪽 전체화면: 9:16 영상이 위아래 똑같이 잘림, 스플릿에서 전체로 넓힐 때 튀지 않음
- [ ] 안쪽 화면을 가로로 든 스플릿: 긴 영상이 위아래 똑같이 잘림

## PC판 0.5.0: 휴대폰과 같은 재생 코어 (2026-12-23, 브랜치 `claude/project-thread-h2ucww`, 단계 RC4의 PC 쪽)

10:30 KST 전달(d267f75). CI의 Windows에서 테스트 통과, Defender는 아무것도 찾지 않음. 첫 빌드(c1cd7ff)는 테스트 하나가 실패함: 끄자마자 다시 켜면 음악 폴더 설정이 비어 있음. 설정 파일은 이제 Windows가 붙잡고 있으면 다시 써 보고, 앱은 다 쓴 뒤에 닫힘. YouTube Music 곡은 이번에도 CI 컴퓨터에서 막혀 소리를 확인하지 못함.

`yn0kpx`(RC4·RC5와 그 뒤)와 `bzbz45`(공용 화면)를 합치고, PC에만 있던 임시 플레이어(`PcPlay.kt`, `PcPlayer.kt`)를 지움. 새 라이브러리 없음.

- 무엇을 재생하고 다음에 무엇이 오는지는 이제 휴대폰의 코드가 정함: `LocalPlayback`, `SpotifyPlayback`, `PlayRouter`, `MixedQueue`, `SameSong`, `LocalSound`, `ReplayGain`, `YtmStream`(코어의 스트림)을 `next/`에서 그대로 빌드함(`phoneParts`). `next/`와 `core/`는 바꾸지 않음.
- PC가 대신 답하는 것은 셋뿐: 소리 하나하나(`PcVoice.kt`, 휴대폰의 `Voice`), Spotify 페이지(`SpotifyPc.kt`, 휴대폰의 `InAppDevice`), 앱에 묻는 것(`PcApp.host`).
- 그래서 새로 되는 것: 끈 뒤 다시 켜면 큐가 그 자리에 멈춘 채 돌아옴, 크로스페이드, 갭리스, 일시정지 페이드, ReplayGain, "다음에 재생"과 큐 끝에 넣기(출처가 달라도), 큐에서 빼고 옮기기, 폴백 모드(Spotify에서 못 트는 곡을 YouTube Music으로), 다른 출처에서 재생, 재생 우선순위. 설정에 "재생" 쪽.
- 다른 기기에서 나는 Spotify: 리모컨 표시와 기기 이름이 나오고, 기기 이름을 누르면 "이 PC"와 다른 Connect 기기 목록이 뜸. 다른 Siren의 등록된 이름은 휴대폰과 같이 재생 중일 때만 보임. 휴대폰의 Spotify가 재생 중이면 PC에서 고른 Spotify 곡은 그 휴대폰에서 나옴(휴대폰 규칙과 같음, 소리를 멋대로 옮기지 않음).
- 휴대폰에서 "Siren PC"를 골라 재생을 시작하면 PC의 파일 음악이 자리를 비켜 줌.
- 출력 장치가 없으면 곡을 넘기지 않고 그 자리에 멈춰서 알림. 열 수 없는 파일은 1분 동안 건너뜀.
- 휴대폰의 규칙을 따라 달라진 것: 목록 없이 고른 YouTube Music 곡의 출처 종류가 큐가 아니라 없음(`ContextKind.NONE`, 이름은 그대로 "YouTube Music").
- 찾은 것(고치지 않음, Rust 스레드에 알림): 목록이 다 끝난 뒤 ▶를 누르면 끝난 소리를 다시 시작하라고만 함. PC는 `PcVoice`가 처음으로 돌려서 됨. 휴대폰의 `SongVoice`에는 그것이 없음.
- 테스트: 임시 플레이어의 테스트는 기대값을 두고 새 플레이어로 옮김(`PcPlayerTest`, `PcYtmTest`). 지운 것 하나, 플레이어의 스레드를 붙잡아 두고 단추를 보던 부분(그 스레드가 없어짐, 단추 확인은 남김). 바꾼 것: `SpotifyPc`가 하던 재생 명령의 테스트는 앱 전체로 같은 요청을 확인. 새로: 다음 실행의 큐, 앱 음량, 다른 기기 표시와 목록, 곡 바꾸는 페이드.
- 아직 없는 것: YouTube Music 곡의 ♡와 ＋(통합 플레이리스트가 PC에 와야 함), 통합 모드, 음악 서버, 링크.

[실기기] 사용자의 Windows PC에서:
- [ ] 앱을 껐다 켜면 듣던 곡이 그 자리에 멈춰 있고, ▶로 이어짐
- [ ] Spotify 곡이 재생·일시정지·이전·다음에서 끊김 없이 먹힘 (0.4.0과 같거나 나음)
- [ ] 휴대폰에서 Spotify를 틀면 PC에 리모컨 표시와 휴대폰 이름이 보이고, "이 PC"를 고르면 소리가 옮겨 옴
- [ ] 크로스페이드를 켜면 파일 음악 두 곡이 겹치며 넘어감

## PC판 배치 3: 아래 재생 줄 + 오른쪽 가사 (2026-12-23, 브랜치 `claude/project-thread-1wjx22`, PC판 0.4.0에 들어감)

`docs/RUST_PC_PLAN.md` §11 Q8의 마지막 배치. 위쪽 줄과 왼쪽 보관함은 배치 2와 같은 것을 그대로 씀. 첫 선택은 그대로 배치 2이고, 배치 2 뒤의 따로 된 커밋이라 배치 2까지만 전달할 수도 있음(`claude/project-thread-h2ucww`).

- 재생 줄(`PcPlayRow.kt`): 하나뿐인 플래토를 한 줄로 놓은 모양(`Classic.Form.LINE`, `PlateauRows.line`). 작은 커버와 제목, ＋, ⋮ | 재생 단추와 재생바 | 음질, 가사, 이어서 재생, 출력, 음량. 단추는 모두 44dp 이상. 줄이 좁으면 음질, 음량 순서로 빠짐(음질은 창이 1280dp면 "PCM 16bit/44.1kHz"까지 들어감).
- 오른쪽 칸(`PcSidePanel.kt`): 가사 | 이어서 재생 | 곡 정보를 위의 이름으로 옮겨 다님. 시안은 이 자리에 커버와 제목이 있었는데, 바로 아래 줄에 같은 것이 있어 이름으로 바꿈. 뒤로를 누르면 페이지보다 이 칸이 먼저 닫힘.
- 커버를 누르면 줄에서 창 전체 플레이어로 커짐. 열려 있던 가사는 그대로 따라감. 뒤로를 누르면 줄로 돌아감.
- 배치를 바꿔도 노래, 페이지, 열린 가사가 그대로임. 창 전체로 보던 플레이어도 그대로 남음. 창이 840dp보다 좁으면 배치 3도 휴대폰 화면.
- 음량(`PcPlay.volume`): 기억하고, 파일 음악, YouTube Music, Spotify에 함께 적용. 배치 1·2에는 음량 막대가 없지만 같은 값으로 나옴.
- `ui/`에서 고친 것: 플래토의 한 줄 모양, 플레이어가 페이지 옆에 서지 않는 창(`Layout.compute(alone)`, `PlayerScreen(row)`), 페이지 오른쪽을 물리는 `PageHead(end)`, 아래 탭 대신 창의 줄이 있는 `Pages(rowRoom)`. 기본값은 모두 지금 휴대폰의 모양.
- 테스트: `LineRowTest`(824~1904dp에서 겹치거나 44dp보다 작은 단추가 없음), `PcShellTest`에 배치 3(재생, 칸 세 가지, 전체 화면, 음량, 배치 바꾸기, 다섯 창 크기, 라이트·다크).
- 안 만든 것: 작은 창(460×96)의 재생 줄.

[실기기] 사용자의 Windows PC에서:
- [ ] 설정 > 테마와 색 > "창 배치"에서 셋째 그림을 고르면 노래가 끊기지 않고 아래 줄로 바뀜
- [ ] 아래 줄의 단추와 재생바, 음량이 손가락으로 잘 눌리고 끌림
- [ ] 음량이 파일 음악, YouTube Music, Spotify에 모두 먹고, 앱을 다시 켜도 그대로임
- [ ] 가사를 열어도 홈과 보관함을 그대로 쓸 수 있음
- [ ] 커버를 누르면 전체 화면이 부드럽게 커지고, 뒤로로 줄에 돌아옴

## PC판 0.4.0: YouTube Music (2026-12-23, 브랜치 `claude/project-thread-h2ucww`, 단계 PC2)

06:05 KST 전달(fae4798, 0.3.0의 것과 배치 2·3까지). CI의 Windows에서 검색과 봇 확인 토큰은 됐고 Defender는 아무것도 찾지 않음. 곡은 YouTube가 CI 컴퓨터에 로그인을 요구해서 받지 못함: 소리는 사용자의 PC에서 처음 확인.

사용자 카드 04:31 KST "InnerTubeX와 Ktor 넣기". 새 라이브러리는 이 둘뿐이고 버전은 휴대폰과 같음(innertubex-desktop v0.7.0, Ktor 3.5.2). InnerTubeX가 GPL-3.0이라 PC 앱도 GPL-3.0 저작물.

- 휴대폰의 코드를 그대로 빌드함(`phoneParts`): `YtmStream`, `YtmRange`, `YtmItx`, `YtmBotGuard`, `YtmRadio`, `YtmLyrics`. `next/`는 바꾸지 않음. 이것들이 쓰는 Android 이름(`WebView`, `MediaDataSource`, `Log`, `SuppressLint`)은 `ui/src/desktopMain`에 둠.
- 규칙도 휴대폰과 같음: 재생만 하고 파일로 저장하지 않음(메모리만), DRM 형식은 건너뜀, 쿠키는 사용자 본인 것만이고 미디어 요청·로그·리포트에 넣지 않음, 프록시·VPN 없음.
- 로그인: Google의 로그인 창(`web.rs`의 `google`)이 정해진 호스트만 열고, YouTube Music 쿠키는 `SecureVault`(Windows DPAPI)로 잠가 보관. 창은 InPrivate라 브라우저 쪽에는 남지 않음.
- 봇 확인 토큰: 숨은 WebView2에 우리 페이지를 `https://www.youtube.com` 주소로 띄움(YouTube에서 받아 오는 것은 없음). 휴대폰의 `YtmBotGuard`가 그 안에서 돎.
- 재생: 코어의 `openSource`로 512KB씩 읽음. 앨범·플레이리스트·라디오·"다음에 재생"·목록이 끝나면 이어서(∞). 스트림이 끊기면 그 자리에서 한 번 더 받아 보고, 안 되면 멈춰서 알림. 고른 출력으로 나감.
- 화면: 홈·탐색·검색·보관함·계정 페이지와 왼쪽 보관함이 YouTube Music을 고르면 그 목록을 보임. 설정에 계정 줄.
- Java의 https는 "Origin" 헤더를 조용히 버려서 켤 때 허용함(`sun.net.http.allowRestrictedHeaders`): YouTube Music의 로그인 요청에 필요함.
- 아직 없는 것: YouTube Music 곡의 ♡(통합 플레이리스트가 온 뒤), Spotify를 대신하는 폴백 모드.
- 반복·셔플 단추가 눌린 직후 잠깐 옛 모양으로 돌아가던 것을 고침(CI의 Windows 테스트가 찾음).
- 테스트: `PcYtmTest`(새로), `PcPlayerTest`에 스트림 셋, `PcShellTest`에 YouTube Music 화면, `web.rs`의 호스트 규칙. CI의 `--check`는 로그인 없이 검색, 토큰 만들기, 한 곡 재생을 해 보고 `youtube.txt`에 적음.

[실기기] 사용자의 Windows PC에서:
- [ ] YouTube Music 로그인 창에서 로그인이 되고 창이 스스로 닫힘 (Google이 이 브라우저를 거절하지 않는지)
- [ ] 보관함의 플레이리스트가 보이고, 곡이 Premium 음질(Opus 256kbps 안팎)로 나옴
- [ ] 1분을 넘겨도 끊기지 않고, 목록이 끝나면 비슷한 곡이 이어짐

## PC판 0.3.0 준비: 미디어 키와 출력 고르기 (2026-12-23, 브랜치 `claude/project-thread-h2ucww`)

- 키보드의 미디어 키와 Windows의 재생 창(음량 옆, 잠금 화면)이 Siren의 곡을 보이고 조작함: 재생·일시정지, 이전·다음, 위치 옮기기, 커버(`desktop/native/src/controls.rs`, `MediaKeys.kt`). 계획의 souvlaki 대신 이미 쓰는 `windows` 크레이트의 기능만 더 켬(새 라이브러리 없음).
- Spotify 페이지(WebView2)는 미디어 키를 받지 않게 함: 그러지 않으면 Windows에 재생 창이 둘 뜸.
- CI의 확인: 다른 프로그램의 자리에서 Windows에 곡을 물어 제목과 가수가 맞는지, 거기서 누른 "다음"이 앱에 오는지.
- 출력 고르기: 플레이어의 "이 PC"를 누르면 이 PC의 출력 목록이 뜨고, 내 음악 파일은 고른 곳에서 나옴(재생 중에도 이어짐, 다음 실행에도 기억). 고른 것이 없어지면 Windows 기본 출력으로. Spotify는 숨은 브라우저가 소리를 내서 언제나 Windows 기본 출력.
- 모르는 것: 재생 창에 앱 이름이 "Siren"으로 나오는지. Java의 실행 파일로 켜서 다른 이름일 수 있음.

[실기기]
- [ ] 키보드나 이어폰의 재생·다음 단추가 폴더 곡과 Spotify 곡에서 먹힘
- [ ] Windows 음량 창에 곡이 하나만 뜨고 커버가 맞음
- [ ] "이 PC"에서 다른 출력을 고르면 파일 음악이 그쪽에서 이어짐

## PC판 배치 2: 위쪽 줄 + 왼쪽 보관함 (2026-12-23, 브랜치 `claude/project-thread-1wjx22`, 아직 전달 안 함)

`docs/RUST_PC_PLAN.md` §11 Q8의 고친 안. 다 만들었고 첫 선택(`pc_layout` 기본 2). PC 앱 스레드가 `claude/project-thread-h2ucww`에 합쳐 Windows에서 빌드하고 전달함.

- 위쪽 줄(`PcPlaces.kt`): 뒤로·앞으로, 홈, 탐색, 검색 칸(Ctrl+K), 계정. 자리가 450dp보다 좁으면(가사를 열었을 때) 검색 칸은 돋보기만 남고, 찾는 동안에는 홈·탐색 자리까지 씀.
- 왼쪽 보관함(`PcLibraryColumn.kt`): 페이지가 창 끝까지 깔리고 그 위에 유리로 놓여, 페이지 배경이 뒤로 이어짐. 종류 고르기, 좋아요 표시한 곡(곡 수는 전체 목록을 한 번 다 읽은 뒤에만. 처음 연결하면 1분쯤 뒤), 목록, ＋(파일 음악은 폴더 추가, Spotify는 새 플레이리스트), 커버만 남기기. 창이 1200dp보다 좁거나 페이지에 420dp가 안 남으면 스스로 접힘.
- 앞으로(`PcTrail.kt`): 브라우저처럼 탭과 페이지를 함께 기억함. 휴대폰의 뒤로는 그대로.
- 설정 > 테마와 색 > "창 배치": 작은 그림으로 고름(`PcLayoutTile.kt`). 창이 840dp보다 좁으면 두 배치 모두 휴대폰 화면.
- 고른 종류의 색은 시안(옅은 색 위에 강조색 글)과 달리 강조색 바탕에 흰 글. 어두운 화면에서 글이 거의 안 보여서.
- `ui/`에서 고친 것: `PageHead(start, startNow)`와 `Modifier.pageStart`(페이지 내용만 옆으로 물림), 계정 카드가 위쪽 줄 아래에서 열림, `BrowseModel.show()`(앞의 `forward()` 대신), `LikedSongs.whole`. 기본값은 모두 지금 휴대폰의 모양.
- 테스트: `PcShellTest`에 배치 2(1280×720, 1440×900, 900×700, 700×720, 다크), 가짜 Spotify 계정으로 보관함·＋·가사 상태, `PcTrailTest` 새로 만듦. 진짜 Spotify 계정으로는 아직 못 봄.

[실기기] 사용자의 Windows PC에서:
- [ ] 처음 켜면 위쪽 줄과 왼쪽 보관함이 보이고, 내 Spotify 플레이리스트가 나옴
- [ ] 보관함을 손가락으로 넘기고, ‹ 로 접었다 폄
- [ ] ＋로 새 플레이리스트가 만들어지고 바로 열림
- [ ] 뒤로·앞으로가 탭을 옮긴 뒤에도 맞음
- [ ] 가사를 열면 검색 칸이 돋보기만 남고, 눌러서 찾을 수 있음
- [ ] 설정의 "창 배치"를 바꿔도 노래가 끊기지 않음

## PC판: Windows가 SirenPc.exe를 막은 일 (2026-12-23)

사용자의 PC(Windows 11 Insider)에서 Defender가 0.1.1의 `SirenPc.exe`를 `Trojan:Win32/Ulthar.A!ml`로 막음.

- 확인한 것: 받은 압축 파일은 CI가 만든 그대로이고, `SirenPc.exe`는 JDK의 jpackage가 넣는 실행 파일에 이름과 버전 정보만 바꾼 것(서명 없음). 0.1.0, 0.1.1, 0.2.0에서 같은 파일이고 우리 코드는 들어 있지 않음. "!ml"은 기계 학습의 추정이라는 뜻. "무손실 표시 읽기" 시험은 이 파일에 없어서 원인이 아님.
- 바꾼 것: `SirenPc.exe`를 빼고, Eclipse 재단의 서명이 있는 Java 실행 파일(`javaw.exe`)로 켬. 켜는 파일은 `Siren.cmd`(`handOver` 작업). Java는 자기 파일을 PC의 코드 페이지로 찾아서, 그 언어에 없는 글자의 폴더에서는 켜지지 않음(CI의 영어 Windows에서 "새 폴더"로 확인, 짧은 이름으로도 안 됨). 한국어 Windows의 한글 폴더는 코드 페이지에 있는 글자라 될 것으로 보지만 아직 확인하지 못함.
- CI(`desktop/scan.ps1`)가 전달할 폴더를 Defender로 검사하고(클라우드 연결, 기본과 높음 두 단계), 걸리면 빌드가 실패함. 다만 CI의 Defender는 막혔던 파일도 통과시켰으므로, 통과가 사용자 PC에서의 통과를 보장하지는 않음.
- 제안만(사용자 결정 필요): Microsoft에 오진 신고, 코드 서명.

## PC판 0.2.0: 휴대폰의 진짜 화면 (2026-12-23, 브랜치 `claude/project-thread-h2ucww`)

임시 화면을 지우고 공유 `ui/`(브랜치 `claude/project-thread-bzbz45`의 `f1fd5b6`)의 화면을 그대로 씀. 배치 1(페이지 2/3, 플레이어 1/3). `next/`의 코드와 `core/`는 바꾸지 않음.

- 가져온 방법: 두 브랜치를 합치면 Rust 브랜치와 3.10.0이 `next/`에서 부딪혀서, `ui/`, `next/vendor`, 새 글(`next/src/main/res`)만 그대로 가져옴. Rust 브랜치가 3.10.0을 받으면 제대로 합치고 `ui/`는 그쪽 것을 씀.
- 되는 것: 홈·탐색·보관함·검색·앨범·아티스트 페이지, 미러와 플래토가 있는 플레이어, 큐, 가사, 곡 메뉴, 슬립 타이머, 셔플·반복, 음질 줄(파일은 코덱·비트·kHz·kbps), 테마와 색, 가사 설정. 파일 음악과 Spotify가 한 플레이어를 번갈아 씀(`PcPlay.kt`).
- 창(`PcShell.kt`): 손가락으로 끌면 목록이 넘어감(`Touch.kt`, Compose 데스크톱은 터치를 마우스로 받음). 뒤로는 Esc, Alt+←, 마우스 옆 단추.
- 0.1.x의 로그인과 폴더는 첫 실행 때 옮겨 옴(`takeOver`). 로그인은 `SecureVault`를 Windows DPAPI로 잠가 저장.
- 아직 없는 것: YouTube Music, 음악 서버, 통합 플레이리스트, Canvas·움직이는 커버, 가사 직접 연결·편집·공유, "다른 버전 가사", 출력 고르기, 링크, 배치 2·3. 화면에서 누르면 "PC판에는 아직 없는 기능"이라고 말함.
- `ui/`에서 고친 것 두 곳(ui 스레드에도 알림): 음악 서버가 없으면 서버 표시를 그리지 않음(`NetMark`), 앱이 자기 글로 휴대폰 글을 바꿀 수 있음(`strings.gradle.kts`).
- `next/`에서 바로 빌드하는 작은 규칙 파일 6개(`phoneParts`): ContextQueue, SleepTimer, SongStages, TrackBpm, PlayReasons, Controls. `ui/`로 옮기면 지움.
- 라이브러리: `ui/shared.gradle.kts`가 휴대폰 앱에 이미 있는 haze(와 haze-blur) 2.2.0, accompanist lyrics-core 0.5.1, gaze capsule 2.1.1-patch2를 PC 앱에도 넣음. 새로 고른 것은 없음(코루틴의 Swing 디스패처 대신 `WindowDispatcher.kt`).
- 테스트: Kotlin 24개 통과. `PcShellTest`는 창 전체를 1280×720으로 그림(`desktop/build/outputs/pc-shell`). 임시 화면과 함께 지운 테스트 3개: 그림 호스트 검사(`Covers`), "목록이 한 줄씩 옴", "로그인이 잠겨 있음"(같은 내용은 `takeOver` 테스트로). 나머지는 새 구조에 맞춰 옮김.

[실기기] 사용자의 Windows PC에서:
- [ ] 0.1.x에서 고른 폴더와 Spotify 로그인이 그대로 있음
- [ ] 손가락으로 목록이 넘어가고, 단추가 한 번에 눌림
- [ ] 폴더 곡과 Spotify 곡이 나오고, 가사가 맞춰 넘어감
- [ ] 화면이 끊기지 않음(플레이어 펼치기, 가사)

## PC판 PC1: 첫 앱, 이른 빌드 (2026-12-23, 브랜치 `claude/project-thread-h2ucww`, RC3 `799cd59` 합침)

사용자 00:51 KST 12-23 "PC 앱 빌드 속도 좀 붙이자". PC1 전체가 아니라, PC에서 실제로 음악을 틀 수 있는 가장 이른 빌드. `next/`와 `core/`는 바꾸지 않음. PC 앱 버전은 임시로 0.1.0(질문 7이 아직 열려 있음).

- 되는 것: PC 음악 폴더(앨범·곡 목록, 앨범 그림, 끊김 없이 이어 틀기, 이전·다음·위치 옮기기), Spotify(로그인을 기억함, 플레이리스트, 좋아요 표시한 곡, 재생 조작), 창 크기·폴더·마지막 소스 기억, 한 번만 실행(다시 켜면 있던 창이 앞으로), Space와 Ctrl+←→.
- 아직 없는 것: 휴대폰의 화면(미러, 플래토, 가사, 검색, 큐), YouTube Music, 네트워크 폴더, 링크, 배치 2·3. 화면은 임시이고 배치 1의 비율(페이지 2/3, 플레이어 1/3)만 따름. 진짜 화면은 다른 스레드의 공유 `ui/`(브랜치 `claude/project-thread-bzbz45`)가 오면 바꿔 끼움.
- 조각:
  - `desktop/native/folders`(`siren-folders`): 휴대폰의 `NetScanner`·`NetNames`·`NetSongs`·`NetIndex`를 옮긴 것. RC6에서 `core/`로 옮길 수 있음. 태그는 코어에 이미 있는 symphonia로 읽어서 계획의 lofty는 필요 없음. EUC-KR 태그는 고쳐 읽지만 Shift_JIS로 깨진 것은 못 고쳐 파일 이름을 씀. OneDrive의 온라인 전용 파일은 읽지 않음.
  - 소리: 코어의 `SoundEngine`이 섞고 `SongOut.kt`가 cpal(WASAPI)로 보냄. 휴대폰의 `local/SongOut.kt`와 같은 규칙. `PcPlayer.kt`는 RC4가 큐 규칙을 코어로 옮길 때까지의 대역.
  - Spotify: `SpotifyPc.kt`와 숨은 페이지. 접근 토큰은 페이지 안에만 있고, 다시 로그인하지 않기 위한 갱신 토큰만 Kotlin을 거쳐 Windows DPAPI로 잠가 저장(`PcVault`, 휴대폰의 `SecureVault` 역할). 페이지에 들어가는 값은 모두 형식을 검사하고, 그림은 `scdn.co`·`spotifycdn.com`의 https만 받음. 목록은 화면이 끝에 닿을 때 한 쪽(50개)씩만 부르고 스스로 다시 부르지 않음(429 대응).
- 라이브러리: 새로 받는 것은 없음. `windows` 0.62.2(cpal·tao가 이미 쓰는 것)를 폴더 고르기와 DPAPI 때문에 직접 적음.
- 테스트: Rust 42개(폴더 31, 앱 11), Kotlin 17개, 모두 통과. PC0의 `ProbeTest` 4개 중 코어 확인 1개는 그대로 두고, 나머지 3개는 지운 시험 화면의 것이라 같은 내용을 새 코드에 맞춰 `PcAppTest`로 옮김(Client ID 검사, 플레이어의 말, 결과 글에 곡 이름 없음).
  만들다 찾은 것: 첫 곡이 48kHz로 출력을 열었다가 제 비율로 다시 열던 것을 처음부터 제 비율로 열게 고침.
- 0.1.1: 설정에 "Spotify 앱의 무손실 표시 읽기" 시험(`desktop/native/src/label.rs`). Windows의 화면 읽기 기능(UI Automation)으로 화면에 보이는 글자에서 "Lossless/무손실/ロスレス"만 찾고, Spotify는 바꾸거나 누르지 않음. 결과에는 그 낱말과 창 안의 위치만 적음.
  믿을 만하게 읽히지 않으면 PC3b의 글은 "Spotify 앱 설정에 따름" 그대로. 새 크레이트 없음(`windows`의 기능만 더 켬).
- 글은 한국어뿐: 임시 화면이라서. 세 언어는 공유 화면과 같이 옴.

[실기기] 사용자의 Windows PC에서:
- [ ] 음악 폴더를 고르면 앨범이 나오고 곡이 끊김 없이 이어짐
- [ ] Spotify 로그인이 앱을 껐다 켜도 남아 있음
- [ ] 재생 중에 이어폰을 꽂거나 빼도 소리가 이어짐(계획이 PC1에서 재라고 한 것)
- [ ] 창을 최소화해도 소리가 이어짐
- [ ] (0.1.1) Spotify 앱에서 무손실 곡을 튼 채 설정의 "읽어 보기"를 눌렀을 때의 결과

## PC판 PC0: 시험판 (2026-12-23, 브랜치 `claude/project-thread-h2ucww`, RC2 `3070b96` 위)

계획 `docs/RUST_PC_PLAN.md`(브랜치 `claude/project-thread-4rkw81`)의 PC0. PC판이 아니라, 필요한 조각이 실제 Windows에서 되는지 보는 작은 창. `next/`와 `core/`는 바꾸지 않음.

- 새 폴더 `desktop/`: 휴대폰 앱과 따로 도는 Gradle 빌드(Android SDK 없이 됨). `.\gradlew.bat -p desktop run`.
  - ① 소리: 코어가 만든 시험 소리의 PCM(`WavFile.read`)을 cpal(WASAPI)이 받아 냄. 계획 §11 질문 6의 나눔 그대로. 출력 기기가 바뀌면 새로 열고 멈춘 자리에서 이어감.
  - ② 창: Compose Multiplatform(Material 없음). 그리는 방식, 초당 프레임, 배율을 적음.
  - ③ Spotify: 숨은 WebView2(wry·tao)에서 공식 Web Playback SDK. 휴대폰의 `SpotifyWebDevice` 페이지를 줄인 것. 이 결과가 질문 5를 정함.
- 라이브러리(사용자 카드 12-23 00:12 KST "셋 다 넣기"): Compose Multiplatform 1.13.0, cpal 0.18.2, wry 0.58.2·tao 0.38.0(wry가 쓰는 webview2-com·windows-core 포함). 휴대폰 앱에는 들어가지 않음.
- 보안(휴대폰 `WebPlaybackGuard`와 같은 규칙): 재생 페이지는 자기 주소 밖으로 못 나가고, 메시지마다 nonce, 권한 요청·새 창·내려받기 거절. 로그인 창은 https와 정한 호스트만 열고 닫으면 쿠키가 남지 않음.
  토큰은 숨은 페이지 안에만 있고 Kotlin·파일·결과 글에 없음. Client ID도 저장하지 않음. 돌아오는 주소는 휴대폰과 같은 `sirenmusic://callback`이라 Spotify 개발자 페이지에서 바꿀 것이 없음.
- 만들기와 확인: `.github/workflows/pc-probe.yml`(Windows 러너). 앱을 `--check`로 실제로 띄워 코어, 창, Widevine, SDK가 Spotify까지 가는지(틀린 토큰을 거절당하는지) 보고, zip과 결과를 `u1-shots`의 `pc/`에 올림.
- 글은 한국어뿐(버리는 시험판이라 세 언어 규칙을 적용하지 않음). 서명이 없어 처음 실행할 때 Windows가 경고함.

[실기기] 사용자의 Windows PC에서(사용자 결과 12-23 00:40 KST, ROG Ally, Windows 11 x64, 한 번):
- [x] 창이 뜨고(Direct3D, 80fps, 배율 1.5) 시험 소리가 끊기지 않음(첫 소리 64ms, 끊김 0, 48kHz 스피커)
- [x] 숨은 창에서 Spotify 곡이 나옴(Widevine yes, 누른 뒤 265ms, 클릭 없이). 창을 최소화해도 이어지는지는 따로 말하지 않았음
- [x] 질문 4(Windows 10/11 x64)와 질문 5(공식 웹 플레이어)는 이 결과로 계획의 추천대로 감. Windows 10과 재생 중 출력 바꾸기는 아직 해 보지 않음

Spotify 앱으로 무손실: 폰의 Siren이 PC의 Spotify 앱에서 곡을 틀어도 "무손실" 표시가 남음(사용자 12-23 00:49 KST "오 된다"). 그래서 PC판 출력 시트에 "Spotify 앱으로 재생"을 넣음:
기본은 꺼짐, 재생은 PC의 Spotify 앱이 하고 Siren은 리모컨. Siren은 실제 음질을 읽을 수 없으므로 글은 "Spotify 앱 설정에 따름"까지만. PC1 뒤, 계획이 정하는 단계에서.

## Rust 코어 RC7: 한 줄로 합치기와 정리 (2026-12-23, 브랜치 `claude/project-thread-yn0kpx`)

`next/VERSION`은 올리지 않음(3.12.0 그대로). 코어 0.5.0. 휴대폰 확인 전이라 끝난 것은 아님(확인할 것은 RC3·RC4·RC5·RC6·U4~U6 절에).

- **다음 빌드의 바탕은 이 브랜치 하나**: 3.12.0(`8cb519ab`), RC4, RC5(`claude/project-thread-7frekz`의 `f8effadd`까지, 끝까지 다), RC6, U6(`e0d5067f`)를 합침.
- 합치며 정한 것
  - YouTube Music 목록 끝까지 읽기(3.12.0에서 Kotlin에 생긴 것)와 Spotify가 잠시 막힌 상태를 보는 것도 코어로 옮김.
  - 같은 아티스트 가리기는 U6의 규칙(그 가수의 곡으로)과 RC5의 id 규칙을 함께 씀.
  - 공용 MD5, 웹 주소 다루기는 하나만 남김.
- 합치다 찾아 고친 버그: 리모컨으로 쓰던 기기가 끊기면 그 기기의 재생 알림이 남아 있었음(`core/siren-link`의 `lose_remote`, 커밋 `e06eafa9`).
- 자가 진단: 옮긴 부분의 줄은 코어가 줌(코어 버전, 기기 소리, 네트워크 서버, Spotify 요청 수, YouTube Music 시작 단계). 나머지는 휴대폰 자체의 값이라 Kotlin.
- 지운 것: 아무도 부르지 않게 된 Kotlin 함수 14개, 코어의 창구 함수 11개.

**남은 Kotlin**: 화면, Android 부분(미디어 세션과 알림, 오디오 포커스, 소리 출력 `AudioTrack`, 웹 플레이어, 로그인과 BotGuard의 WebView, `SecureVault`, 위젯, 워치 연결), 코어를 부르는 얇은 창구,
SMB(smbj), 로그인한 YouTube Music 재생(InnerTubeX), 영상 자막 읽기(ONNX), 코어가 못 읽는 형식의 `MediaPlayer`. RC0의 소리 출력 비교 화면은 실기기 확인이 끝날 때까지 둠.

**지운 파일**(3.8.3부터, 3.12.0에 있던 것까지; 같은 이름의 창구가 남은 파일은 빼고 셈)
- Kotlin 앱: `link/`의 `LinkCode` `LinkCrypto` `LinkHand` `LinkHub` `LinkNet` `LinkPair` `LinkPairNet` `LinkSessions` `LinkSync` `LinkWire` `LyricDocs` `NetDocs` `PlaylistDocs` `SyncDocs`,
  `net/`의 `NetCache` `NetIndex` `NetNames` `NetRange` `NetReach` `NetScanner` `NetSongs`, `DavFs` `DavHttp` `FtpFs` `FtpList` `NetCheck` `NetTls`, `playlist/PlaylistMerge`, `ytm/`의 `ListFallback` `YtmLyrics` `YtmRadio` `YtmRange`.
- Rust로 옮긴 테스트(기대값 그대로): `LinkSyncTest`, `NetCacheTest`, `NetIndexTest`, `NetNamesTest`, `NetRangeTest`, `NetReachTest`, `NetScannerTest`, `NetSongsTest`, `MixedQueueTest`, `PlaylistMergeTest`, `ListFallbackTest`, `YtmRangeTest`(와 RC2~RC6 절에 적은 것들).
- 화면 밖 Kotlin(재생, 소스, 가사, 링크, 저장 등): 33,360 → 20,328줄. 코어: Rust 62,050줄과 테스트 9,082줄.

**크기**(릴리스 APK, 서명 전, 같은 컴퓨터): RC3(3.9.0) 34,142,071 → 39,741,286바이트, +5,599,215바이트(+16.4%). `libsiren_ffi.so`가 압축해 2.4 → 5.8 MB(재생 두뇌, 링크, 가사 찾기, 소스, HTTPS), 나머지는 3.10.0~3.12.0의 새 기능과 바인딩.

**테스트**(클라우드, 합친 코드): 단위 2,089개(나중에 들어온 YouTube Music 소리와 그 뒤 고친 것은 관련 묶음 457개를 다시), 화면 동작 77개, PC 공용 화면 182개, Rust 452개. 실패 0(건너뜀 103: NAS 서버·실제 서비스가 있어야 하는 것), fmt·clippy 깨끗함.
화면 동작에서 처음에 실패한 둘은 테스트 장치의 문제라 장치를 고침: 검색 미리보기의 가짜 검색 제안(RC5), 대기열 줄 누르기(`BehaviourTest` Q1; 줄을 누르면 이제 링크를 거치는데 장치가 옛 플레이어를 쥔 링크를 그대로 두고 있었음). 기대값은 그대로.

뒤에 고친 것(2026-12-23, PC판 스레드가 찾음): 반복 없이 목록이 끝난 뒤 ▶를 누르면 재생 중으로 보이면서 소리가 안 났음(RC3부터; 전의 `MediaPlayer`는 끝난 곡을 스스로 처음부터 틀었음).
끝까지 들린 곡을 다시 틀면 처음부터 나오게 `siren-audio`의 `Voice::play`를 고침. 테스트 `a_song_that_ended_starts_again_from_its_first_frame`.
- [ ] [실기기] 기기 곡 하나짜리 목록을 끝까지 듣고 ▶를 누르면 처음부터 소리가 남

전부터 있던 것, 고치지 않고 적어 둠: 기기 곡이나 YouTube Music 곡이 나오는 동안 다른 기기에서 이 휴대폰을 골라 Spotify를 틀면, 앱이 웹 플레이어의 상태를 무시해 두 소리가 겹칠 수 있음(코드로만 봄, 3.8.3도 같음).
PC판은 이때 기기 곡을 멈추고 Spotify로 넘어감. 폰에도 넣음: 위의 "다른 기기에서 이 폰으로 Spotify를 틀면 넘겨주기" 절.

제안만(하지 않음): `CLAUDE.md`에 단계마다 들어온 크레이트와 CMake를 적고, 지운 `net/FtpFs.kt`·`net/NetTls.kt`의 자리를 `core/siren-sources/src/folders`, `core/siren-net/src/server.rs`로 고치기.

## Rust 코어 RC5: 가사 찾기와 음악 소스 (2026-12-23, 브랜치 `claude/project-thread-7frekz`, RC3 `799cd59`와 3.10.0 위)

사용자 22:19 KST 12-22 "러스트 그냥 묻지말고 전부 쭉 해", 03:30 KST 12-23 "하여간에 대기중인거 전부 돌려". 화면에 보이는 변화는 없어야 정상. `next/VERSION`은 올리지 않음. 휴대폰 확인 전이라 끝난 것은 아님(아래 목록).

- **옮긴 것**(같은 이름의 Kotlin 객체는 코어를 부르는 얇은 껍데기로 남음):
  - 네트워크 바탕 `siren-net`. https만(주소를 바꿔 보내도), 열쇠·토큰·쿠키가 실린 요청은 정한 호스트로만. 코어의 소켓에는 `network_security_config`가 적용되지 않아서, 서버 인증서는 앱이 넘긴 휴대폰의 신뢰 관리자가 판정함(없으면 연결하지 않음).
  - 가사 찾기 `siren-lyrics/find`: Apple TTML, LyricsPlus, BetterLyrics, Unison, NetEase, LRCLIB, QQ Music, Kugou, 다른 버전의 가사, 웹 검색, 나무위키, YouTube 자막, Genius, 채우는 순서. 번역 엔진과 줄 고르기 `translate`, BPM `find/tempo`. Bugs는 넣지 않음.
  - 음악 소스 `siren-sources`: YouTube Music 목록·검색·보관함·라디오·재생 주소와 소리 받기, Spotify 요청(횟수 제한 포함)·목록·웹 플레이어 답 읽기, Apple 카탈로그(움직이는 커버, 앨범 설명, 아티스트 사진), 그림, Canvas 기록, 검색 제안, 스크로블.
- **Kotlin에 남긴 것**: 로그인과 숨은 WebView(`SpotifyAuth`, `SpotifyOpen`, `YtmAuth`, `YtmLogin`), BotGuard와 InnerTubeX(`YtmItx`, 코어가 먼저 물어보는 자리), 영상 가사 읽기(OCR), 기기 안의 번역기, `SecureVault`, 커버를 그리고 흐리는 일,
  `MotionStore`·`CanvasStore`의 순서, 업데이트 확인, 자가 진단 보내기. 이 중 업데이트, 자가 진단, 웹 플레이어 스크립트, OCR의 영상은 연결도 전처럼 Android 것.
- **보안**: YouTube 소리 요청에는 쿠키·`Authorization`이 섞여 들어와도 코어가 빼고, `*.googlevideo.com`으로만 감. Apple 익명 토큰은 메모리에만, 카탈로그 호스트에만. Last.fm 등의 열쇠는 `SecureVault`에 있고 부를 때마다 넘김. 주소·토큰·쿠키는 로그와 리포트에 없음.
- **만들다 찾은 버그 둘**(둘 다 내보내기 전에 고침): `25e6280`에서 요청을 코어로 옮기며 Apple 움직이는 커버 파일의 호스트가 목록에서 빠져 받지 못하던 것(`57945f8`). `SearchPeekPageTest`가 가짜 검색 제안을 못 받던 것(테스트만의 문제).
- **옛 코드와 새 코드 비교**: 지우기 전에 옛 Kotlin과 새 Rust에 같은 답을 무작위로 바꿔 가며 넣어 견줌(커밋에는 없음). YouTube Music 목록 9,450개, 스크로블 61,342개, BPM 태그 99,580개, 번역 22,008번, YouTube Music 재생 주소 153,450개(요청 순서와 내용 포함)에서 차이 0. Spotify, Apple, 가사도 같은 방법으로 견주어 아래에 적은 것 말고는 차이 없음.
- **알고 받아들인 차이**: 반쪽 이모지가 든 글자, 이름에 `_`가 든 호스트, 잘못된 HTML 문자 번호(글자 그대로 둠), 읽을 수 없는 화질별 주소("not read"로 적힘). 자가 진단의 오류 이름이 Java 클래스 이름 대신 "timeout" 같은 말로 나옴.
  코어는 Wi-Fi에 손으로 넣은 프록시를 쓰지 않고 바로 연결함. 전처럼 남긴 이상한 점: 밀린 스크로블을 보내는 사이에 새로 밀린 곡은 빠질 수 있음.
- **라이브러리**(계획 §12의 RC5 줄): reqwest 0.13.5, rustls 0.23.49(ring), tokio 1.55.0. rustls-platform-verifier 0.7.1은 reqwest에 딸려 오지만 Android에서는 판정에 쓰지 않음: 그쪽 절반이 별도 Java 라이브러리라 앱에 닿지 않아, 위의 신뢰 관리자로 대신함. MD5(Last.fm 서명)는 직접 씀.
- **테스트를 옮긴 목록**(값은 그대로, 지우기만 한 것은 없음):
  - Rust로: `YtmRangeTest` 11개 → `siren-sources/tests/ytm_range.rs`, `YtmStreamTest`의 규칙 19개 → `tests/ytm_stream.rs`(Kotlin에는 앱이 부르는 길 5개), `YtmCatalogTest`·`YtmRadioTest`의 주소·읽기 규칙 → `tests/ytm.rs`, `LyricsLookupTest.q4…` → `find/web.rs`,
    `AppleWebTest.theTokenIsKept…` → `only_the_web_players_own_token_while_it_lasts`, `TrackBpmTest`의 Deezer 고르기와 호스트 → `find/tempo.rs`, `ScrobblerTest`의 듣기 규칙과 서명 → `scrobble.rs`, `MachineTranslateTest`의 언어 알아보기·호스트·웹 번역 → `translate.rs`, `translate/engines.rs`.
  - Kotlin 안에서: `ImagesCapTest` → `NetTest`(12MB는 받고 1바이트 넘으면 안 받음).
  - 부르는 이름만 바뀐 것: `SpotifyOpenTest`, `ArtistReleasesTest`, `SearchSpeedTest`, `SearchShotTest`, `SearchFlowPageTest`, `SearchPeekPageTest`, `YtmTapTest`, `VolumeBarTest`, `DeviceNamesTest`, `BrowseDataTest`.
  - `LocalVoiceOutputTest`는 기억해 둔 주소를 끼워 넣던 준비 단계를 뺌(검사하는 것은 출력 기기라 그대로).
  - `golden/sources/ytm-stream-pick.json`은 이제 코어의 `tests/golden.rs`만 읽음.
- **돌린 것**(클라우드): 이 브랜치에서 단위 1,984개 실패 0(네트워크·실제 서비스가 있어야 하는 것은 건너뜀), `SearchPeekPageTest` 통과, Rust 323개 통과, fmt·clippy 깨끗함. 화면 동작 테스트 전체는 이 브랜치에서 끝까지 돌리지 않았고, PC 테스트와 함께 RC4·RC6을 합친 줄(`yn0kpx`)에서 돌림.
  단위 테스트의 메모리를 512MB에서 2GB로 올림: 테스트마다 만드는 앱과 코어의 객체가 서로 붙잡아 870개가 메모리에 남음. 앱에서는 하나뿐이라 문제가 아님.
- **크기**(릴리스 APK, 서명 전): RC5만 따로 재지 않음. RC4·RC5·RC6과 3.12.0을 합친 줄에서 39,741,286바이트(RC3는 34,142,071).
- `CLAUDE.md`는 고치지 않음(사용자 확인을 받은 뒤에). 제안하는 문구: 승인된 라이브러리 줄에 "RC5의 reqwest, rustls(ring), tokio(계획 §12)", 예외 줄의 파일 위치를 `next/…/ytm/YtmStream.kt` → `core/siren-sources/src/ytm/stream.rs`, `next/…/art/AppleWeb.kt` → `core/siren-sources/src/apple/catalog.rs`, 보안 줄에 "코어의 요청은 `siren-net`으로만(https만, 호스트 목록)".

[실기기] 확인할 것(결과 전에는 RC5 완료 아님):
- [ ] Spotify와 YouTube Music의 홈, 검색, 앨범·아티스트·플레이리스트 페이지, 보관함이 전과 같음
- [ ] 자가 진단의 Spotify 요청 수가 전보다 늘지 않음
- [ ] 전에 가사가 나오던 곡에서 같은 가사가 나옴(싱크 가사, 나무위키, YouTube 자막, Genius), 번역도 됨
- [ ] 앨범 커버, 아티스트 사진, 움직이는 커버(Apple), Canvas가 나옴
- [ ] YouTube Music 곡이 바로 시작되고 1분을 넘겨 끝까지 나옴(로그인한 상태와 로그아웃한 상태)
- [ ] Last.fm·ListenBrainz를 쓰면 들은 곡이 올라감, BPM이 보임

## 통합 모드 U6: 앨범·아티스트 페이지에서 소스 바꾸기 (2026-12-23, 브랜치 `claude/project-thread-ven81b`, U4 `df5d6588` 위)

계획 `UNIFIED_MODE_PLAN.md` U6. 통합 모드에서만 보이고, 소스별 모드의 페이지는 전과 같음. `next/VERSION`은 올리지 않음. 휴대폰 확인 전이라 끝난 것은 아님.

- **페이지**(`browse/UnifiedPlaces.kt`): 앨범과 아티스트 페이지의 머리 아래에 소스 칩. 다른 칩을 누르면 같은 앨범·아티스트의 그 소스 페이지가 그 자리에서 열림(뒤로 가기는 처음 온 곳으로).
  곡과 재생은 고른 소스의 것. 아티스트 페이지에는 그 가수의 내 기기 곡이 한 줄("내 기기 음악 · N곡")로 있고, 누르면 기기 쪽 페이지.
  시안이 없던 화면이라 모양은 스레드가 정함: 보관함과 같은 칩, 가운데 정렬(넓은 앨범 페이지는 왼쪽).
- **짝 찾기**: 이미 읽은 보관함 목록과 기기 음악에서 아는 짝은 요청 없이. 모르는 것은 **칩을 눌렀을 때만** 그 서비스에 물음. 페이지를 여는 것만으로 Spotify 요청이 늘지 않음.
  앨범은 제목과 가수로 찾고, 판이 다르면(Deluxe 등) 다른 앨범. 가수 이름의 문자가 다르면(IU / 아이유) 수록곡을 견주어 정함.
  아티스트는 이름이 아니라 **그 가수의 곡**으로 찾음: 같은 곡을 부른, 같은 이름이거나 다른 문자로 적은 이름. 그래서 곡이 다른 동명이인은 잇지 않음. 규칙은 코어(`siren-match`의 `library.rs`: `maybe_album`, `same_tracks`, `artist_by_song`).
- **저장**: 아티스트 짝은 `ArtistKeep`의 기록에 소스별 id로 남음(껐다 켜도). 앨범 짝과 "없음"은 앱이 켜져 있는 동안만. 못 찾으면 "…에서 찾지 못했어요"라고 하고 칩이 흐려짐(다시 누르면 다시 찾음).
- 같이 고친 것: 표지 색을 입은 페이지에서 강조색이 흰색이면 고른 칩의 글자가 안 보임(아티스트 페이지의 앨범 종류 칩도 같았음). YouTube Music 앨범의 가수를 "앨범 • 아이유 • 2021"에서 읽을 때 앞의 "앨범"까지 이름으로 치던 것.
- 알려 둘 것: 보관함에서 이미 한 줄인 아티스트(U4의 규칙: 같은 이름)는 그 짝을 그대로 씀. 두 서비스에 이름만 같은 다른 가수를 각각 팔로우하면 잘못 이어질 수 있음. 앨범 제목 자체가 다른 문자로 적힌 것(꽃갈피 / A flower bookmark)은 찾지 않음.
- 테스트: 코어 2개, `ArtistKeepTest` 1개, 실제 페이지로 `UnifiedPlacesTest`(자기 JVM). 지우거나 고친 테스트 없음. 
  돌린 것(클라우드): 단위 2,066개 실패 0(건너뜀 103: NAS 서버·실제 서비스가 있어야 하는 것), 화면 동작 68개, PC 공용 화면(`-p ui test`), Rust fmt·clippy·241개 통과.

[실기기] 확인할 것(결과 전에는 U6 완료 아님):
- [ ] 통합에서 앨범을 열고 칩을 누르면 같은 앨범의 다른 소스가 열리고, 재생도 그 소스에서 됨. 뒤로 가기는 처음 온 곳
- [ ] 이름 표기가 다른 가수(아이유 / IU)가 이어짐
- [ ] 이름만 같은 다른 가수가 이어지지 않음
- [ ] 기기에 곡이 있는 가수의 페이지에 "내 기기 음악" 줄이 있음

## 3.12.0 테스트 빌드: 합친 것 (2026-12-23, 브랜치 `claude/project-thread-4ap90z`)

- 아래 "3.11.0 다음 빌드의 바탕"(`8a3554a`) 위에: 통합 보관함 U4(`ven81b`의 `df5d658`), 통합 홈과 탐색 U5(`ko1hxv`의 `dce8672`). Siren 링크를 코어로 옮긴 RC6는 넣지 않음.
- 겹친 곳: 계정 스와이프(`Account.kt`, `BrowseModel.kt`, `Frame.kt`, `AccountSwipeTest`)는 U4가 같은 것 위에서 네 자리로 고친 쪽을 씀. `SearchAllPageTest`는 프레임 간격(3.11.0)과 U4의 "세 소스 모두 재생할 수 있음"을 둘 다 씀. `SharedCopyPageTest`에도 `Frames.pace()`(커버를 못 받는 곳에서 끝나지 않던 것, 검사 내용은 그대로).
- **전달함**(2026-12-23 07:03 KST): CI 실행 180 = `8cb519a`, 단위 2,137개와 동작 1,035개 실패 0, 폰 36.3 MB, 워치 4.0 MB(워치 코드는 3.11.0과 같음), 서명 같음.
- 클라우드에서 전체를 돌릴 때 `SplitCornersShotTest.tabletSide`가 한 번 실패(가사를 연 태블릿 분할의 모서리가 검지 않음). 그 전 전체 실행 셋과 CI, 혼자 두 번은 통과. **원인은 못 찾음**: 다시 나오면 같은 JVM의 앞 테스트가 남긴 분할 비율부터 볼 것.
- 정식 배포 전에 물을 것: play-services-wearable(소스 비공개), 새 설치의 기본 모드(Q11).
- 테스트용 빌드일 뿐이고 main 병합·태그·배포 없음. [실기기] 항목은 아래 절들에 있고 결과 대기.

## 통합 모드 U5: 통합 홈과 탐색 (2026-12-23, 브랜치 `claude/project-thread-ko1hxv`, 통합 보관함 `df5d6588` 위)

- 사용자 03:30 KST "하여간에 대기중인거 전부 돌려". 홈은 시안의 **가(짧은 홈)**: 코디네이터가 고른 것이고 사용자의 답이 아님. 버전은 올리지 않음. 새 라이브러리 없음. 소스별 홈·탐색은 그대로.
- 홈(`browse/UnifiedHome.kt`): 최근 재생(모든 소스의 장소와 공용 플레이리스트, 타일 8개) → 최근·많이 들은 곡(앱 기록, 모든 소스) → 플레이리스트(공용, Spotify, YouTube Music) → 빠른 선곡(YouTube Music) → 오늘의 추천(Spotify) → 최근 추가한 음악(내 기기).
  줄의 목록과 기본값은 `UnifiedRow` 하나에 있어 바꾸려면 거기만 고치면 됨. 꺼 둔 줄 아홉 개는 설정 > 콘텐츠 > 홈·탐색 화면에서 켬(통합일 때만 그 목록이 보임).
- 소스 표시: 한 소스의 줄은 제목 옆에 한 번, 섞인 줄은 타일·카드 모서리, 공용 플레이리스트는 표시 대신 "공용", 곡에는 없음.
- 같은 곡은 한 줄: 보관함과 같은 규칙(코어의 `library_songs`, 폴백 모드가 적어 둔 짝). 플레이리스트의 순서와 합치기도 보관함 것을 그대로 씀.
- 로그인하지 않은 소스의 줄·타일·곡은 빠지고 번호가 당겨짐. 소스가 하나도 없을 때만 연결 카드.
- Spotify 요청(가짜 Spotify로 셈): 처음 열 때 7번(시안과 같음), 다시 열면 0번. YouTube Music 홈과 플레이리스트는 30분에 한 번 또는 당겨서 새로 고침할 때만 다시 물음.
- 탐색(`browse/UnifiedExplore.kt`): 칩(Spotify / YouTube Music / 내 기기)으로 한 번에 한 소스, 마지막 고른 것을 기억함. "새로 추천"은 줄 오른쪽 끝, 너비 400dp 미만이면 아이콘만.
- 내가 정한 것: YouTube Music 곡을 목록 없이 한 곡만 틀면 최근 재생 타일은 생기지 않고 최근·많이 들은 곡에만 들어감. Siren 링크 리모컨일 때 최근·많이 들은 곡의 곡은, 좋아요한 곡이면 그쪽 기기의 좋아요 목록에서, 아니면 그 한 곡만 틀음.
- 가장자리에서 좁아지는 카드는 사용자가 정한 세 줄(Spotify 홈의 앨범·플레이리스트 줄, 내 기기 앨범)뿐이라, 통합 홈의 플레이리스트 줄은 좁아지지 않음.
- PC에는 아직 통합 칸이 없어 이 화면이 보이지 않음(같은 파일이 컴파일되고 PC 테스트가 통과하는 것만 확인).
- 시안의 문서 커밋 둘(`edd6356`, `4013e17`)만 가져옴. 시안 브랜치는 합치지 않음.
- 테스트: 새로 `UnifiedHomeTest` 7개, `UnifiedHomePageTest` 9개(실제 페이지, 별도 JVM 묶음). 전체를 한 번 돌려 단위 2,027개 중 1개, 화면 동작 73개 중 1개 실패했고 둘 다 다시 돌려 통과.
  단위의 하나는 내 변경(좁아지는 카드 줄을 늘린 것)이라 코드를 고침. 화면 동작의 하나(`BehaviourTest` Q1)는 U3에서 온 테스트 장치의 문제로 `yn0kpx`의 `b0c4ec4`가 고친 것이고 그 수정이 든 `df5d6588`을 합침. 지운 테스트 없음.

[실기기] 확인할 것(결과 전에는 U5 완료 아님):
- [ ] 통합 홈을 처음 열 때와 다시 열 때의 빠르기, 스크롤이 끊기지 않음
- [ ] 여섯 줄의 순서와 소스 표시, 폴드 울트라 반쪽 칸과 탭 S10+에서의 모양
- [ ] 최근·많이 들은 곡에서 고르면 거기서부터 소스가 섞인 채로 이어짐
- [ ] 당겨서 새로 고침, 소스 하나를 로그아웃하면 그 줄이 빠지고 번호가 당겨짐
- [ ] 설정에서 꺼 둔 줄을 켜면 바로 보임
- [ ] 탐색의 칩이 바뀌고, 앱을 다시 열어도 마지막 소스가 그대로
- [ ] 자가 진단의 "API today"가 통합 홈을 여러 번 열어도 늘지 않음

## 통합 모드 화면 시안 (2026-12-23, 시안만, 브랜치 `claude/project-thread-7mvrlm`)

- 계획 `docs/UNIFIED_MODE_PLAN.md`의 U4b(보관함)·U5(홈, 탐색)와 열린 질문 9(홈의 줄)를 위한 그림. **앱 동작은 바뀌지 않음.**
  이 브랜치는 앱 코드에 그림용 훅(`UnifiedMock`, `GlassMock`, `strings_unified_mock.xml`)이 들어 있으므로 **합치지 않음.** 코딩은 통합 브랜치에서 시작하고 여기서는 크기·순서·문구만 가져감.
- 그리는 장치: `next/src/test/…/browse/UnifiedMockTest.kt`. 실제 `BrowseHost`·`PageFrame`·`BottomBar`·`AccountPopup`·`RecentTileGrid`·`TrackColumns`·`EntityRow`·`TrackRow`·`Chip`·`SourceMarks`로
  폰(411×891), 폴드 울트라 안쪽(707×823), 반쪽 칸(347×823), 태블릿 칸(933×876)을 그림. 테스트 하나를 Gradle 한 번에:
  `UNIFIED_MOCK_COVERS=<커버 폴더> ./gradlew :next:testDebugUnitTest --rerun --tests '…browse.UnifiedMockTest.phone' -x :next:behaviourDebugUnitTest`(다른 이름: `phoneWhole`, `fold`, `foldHalf`, `tablet`, `cost`).
  그림과 묶음 시트: `/mnt/project-files/unified-mode/`(`0_overview.jpg` … `5_extras.jpg`, `shots/`, `src/`).
- 계정 팝업: 토글이 통합 / 내 기기 음악 / Spotify / YouTube Music 네 칸(`PlaceToggle`). 통합일 때 카드는 지금 높이 그대로 세 줄(Spotify 계정, YouTube Music 계정, 내 기기 음악 N곡).
  프로필 버튼은 재생 순서의 첫 로그인 계정 사진 + 작은 통합 표시(다른 안: 두 사진 겹침. 작고 복잡해서 추천하지 않음).
- 보관함: 첫 화면은 지금 묶음(리캡, 좋아요 표시한 곡, 플레이리스트, 앨범, 아티스트, 최근 재생) + "Spotify" 묶음(팟캐스트, 저장한 에피소드, 오디오북) + 최근 저장한 곡.
  목록 네 가지는 같은 칩 줄(좋아요·앨범·아티스트: 전체 / Spotify / YouTube Music / 내 기기, 플레이리스트: 전체 / 공용 / Spotify / YouTube Music).
  줄의 둘째 줄 앞에 그 항목이 있는 소스 표시를 재생 순서대로(첫 표시 = 누르면 재생되는 소스). 플레이리스트는 공용 → Spotify(그쪽 순서) → YouTube Music(그쪽 순서), 공용에는 표시 없이 "공용 · Spotify 12 · YouTube Music 5". 앨범·아티스트는 이름순.
- 탐색: 합치지 않고 칩으로 소스 하나씩(Spotify / YouTube Music / 내 기기), 마지막 선택 기억. 좁은 칸(400dp 미만)에서는 "새로 추천"이 그림만 있는 버튼.
- 홈 두 안(질문 9, 사용자 카드로 물음):
  - 가(추천) 짧은 홈, 여섯 줄: 최근 재생(모든 소스) → 최근·많이 들은 곡 → 플레이리스트 → 빠른 선곡(YouTube Music) → 오늘의 추천(Spotify) → 최근 추가한 음악(내 기기). 폰에서 화면 두 장.
  - 나 전부 보이는 홈, 열일곱 줄(세 소스의 지금 줄 전부). 폰에서 화면 다섯 장.
  - 소스 표시 규칙: 한 소스에서 온 줄은 제목 옆에 한 번, 섞인 줄은 타일·카드 모서리에 작게, 곡에는 없음(붙여 본 그림 `5_extras.jpg`는 어수선함).
- Spotify 요청 수(`UnifiedMockTest.cost`, 실제 `HomePage`에 가짜 Spotify를 붙여 셈. 아무것도 보관하지 않은 첫 실행): 가 7번(/me, 최근 재생, 내 플레이리스트, 오늘의 추천 2번, 최근 재생한 곳의 이름 찾기 2번),
  나 19번(지금 Spotify 홈을 전부 켠 것과 같음. 그중 8번이 아티스트별 새 음반). 가에서 오늘의 추천을 "회원님을 위한 최신 음악"으로 바꾸면 14번. 다시 열면 둘 다 0번(목록 보관). YouTube Music 요청은 세지 않음(한도 문제 없음).
- 코딩 때 볼 것(그림을 그리다 찾음): ① `Chip`의 높이가 한글 글자와 영문 글자에서 2dp쯤 달라 한 줄에 섞이면 어긋남 → 높이를 고정. ② 토글 네 칸에서는 "YouTube Music" 이름표가 두 줄이 됨(폰, 폴드 모두). ③ `SectionTitle`·`TrackColumns`·`EntityRow`·`RecentTileGrid`에 소스 표시 인자가 필요.
- 답: 홈은 **가(짧은 홈)** 로 정함(12-23 04:07 KST). **코디네이터가 고른 것이고 사용자의 답이 아님**(사용자가 자리에 없고 "가능한 한 할수있는 전부 다 해놔"라고 함. 나머지 줄은 설정에서 켤 수 있어 쉽게 바꿈).
  사용자에게 낸 카드는 거둠. 나의 그림은 남겨 둠. 계획서 질문 9에 적음. 보관함·팝업·탐색·프로필 사진의 선택은 시안 스레드가 정한 것이고 사용자가 아직 보지 않음.

## 통합 모드 U4: 통합 보관함과 "통합" 자리 (2026-12-23, 브랜치 `claude/project-thread-ven81b`, `yn0kpx`의 U3 + 계정 스와이프 `jdinq2` + 공유 화면 `bzbz45` 위)

사용자 03:30 KST "하여간에 대기중인거 전부 돌려". 계획 `UNIFIED_MODE_PLAN.md` §4.4, 모양은 디자인 스레드의 그림. `next/VERSION`은 올리지 않음. 휴대폰 확인 전이라 끝난 것은 아님.

- **모드**: 계정 창의 토글이 통합 / 내 기기 음악 / Spotify / YouTube Music 네 칸. 소스별 모드는 전과 같고, 처음 값도 지금 모드 그대로(Q11: 새 설치의 기본값과 버전은 아직 안 물음).
  통합의 카드는 계정마다 한 줄(누르면 그 소스로), 페이지 오른쪽 위 사진은 재생 순서에서 처음으로 로그인한 계정 + 작은 통합 표시. 사진과 카드의 스와이프도 통합을 지나감.
- **보관함**(`browse/UnifiedPages.kt`, `UnifiedLibrary.kt`): 좋아요 표시한 곡, 플레이리스트, 앨범, 아티스트가 소스를 합친 한 목록. 같은 곡·앨범·아티스트는 한 줄이고 둘째 줄 앞의 표시가 어디에 있는지 보여 줌(맨 앞 표시가 눌렀을 때 재생되는 곳).
  위의 칩으로 한 소스만 봄. 플레이리스트는 공용이 먼저, 그다음 각 서비스가 주는 순서대로. 한 소스를 못 읽으면 나머지는 보여 주고 그 소스만 "다시 시도".
- **재생**: 좋아요 목록은 곡마다 있는 곳에서 이어서 재생(U3의 대기열). Siren 링크로 다른 기기를 조종하는 중에는 앱의 좋아요 목록으로만 넘길 수 있고, 거기 없는 곡은 재생하지 않음.
- **공식 앱에서 누른 좋아요**: Spotify와 YouTube Music에서 새로 누른 것이 앱의 좋아요로 들어옴. 빼는 것은 가져오지 않음(Q6), 들어온 것을 다시 서비스로 보내지 않음.
- **공용으로 가져오기**: Spotify·YouTube Music 플레이리스트의 ⋮ 메뉴. 같은 이름의 공용 플레이리스트로 곡을 복사함. 끝까지 읽지 못하면 아무것도 만들지 않음. 표지는 첫 곡의 그림(공용 플레이리스트의 규칙 그대로라 원래 표지는 가져오지 않음).
- 만들다 찾아 고친 버그(3.11.0에 들어갈 계정 스와이프): 밀다가 손가락을 멈춘 뒤 떼도 튕긴 것으로 쳐서 옆 계정으로 넘어감. 거리가 0인 움직임이 속도 계산에 들어가지 않았음. 전에는 첫 칸(내 기기 음악)에서 왼쪽으로 갈 곳이 없어 테스트에 안 걸림. 회귀 테스트는 `AccountSwipeTest`의 "given up".
- 아직인 것: "최근 재생"은 Spotify의 기록만(세 소스를 합친 기록은 U5). PC에는 통합 칸이 없음(공용 플레이리스트와 좋아요 저장이 PC에 아직 없음). 홈·탐색은 U5(`claude/project-thread-ko1hxv`)라 그 전에는 통합에서도 전의 홈이 보임.
- 기대값이 바뀐 테스트: `LibraryMergeTest`의 플레이리스트 순서(이름순 → 서비스 순서, 디자인대로), `AccountSwipeTest`(세 자리 → 네 자리). 지운 테스트 없음.
- 합친 것: `yn0kpx`의 `2a4b131`(3.11.0 테스트 빌드 + 링크 수정)까지. 그 위에서 돌린 것(클라우드): 단위 2,065개 실패 0(건너뜀 103: NAS 서버·실제 서비스가 있어야 하는 것), 화면 동작 테스트와 PC 공용 화면(`-p ui test`) 통과, Rust fmt·clippy·테스트 통과.
  `SearchAllPageTest`는 준비에 "세 소스 모두 재생할 수 있음"을 적음: 한 줄로 합쳐진 곡이 지금 재생할 수 있는 첫 소스에서 나오게 된 뒤(U2) Spotify에 로그인하지 않은 테스트 앱에서는 YouTube Music이 골라졌음(앱 동작은 맞음, 기대값은 그대로).
  이 테스트와 `SharedCopyPageTest`는 이 클라우드에서만 `Frames.pace()`를 임시로 넣고 돌림(커밋하지 않음).

[실기기] 확인할 것(결과 전에는 U4 완료 아님):
- [ ] 계정 창에서 통합을 고르면 보관함이 합쳐지고, 다른 칸으로 바꾸면 전과 같음. 앱을 껐다 켜도 고른 모드 그대로
- [ ] 좋아요 목록에 세 소스의 곡이 있고 같은 곡이 두 줄로 나오지 않음
- [ ] 좋아요 재생·셔플이 Spotify 곡 → YouTube Music 곡 → 기기 곡으로 끊기지 않고 이어짐
- [ ] Spotify나 YouTube Music 앱에서 좋아요를 누른 곡이 조금 뒤 Siren에도 보임
- [ ] 플레이리스트에 공용, Spotify, YouTube Music이 모두 있고 칩으로 나뉨
- [ ] "공용으로 가져오기"로 만든 플레이리스트의 곡 수가 맞음(100곡 넘는 것으로도)
- [ ] 사진과 카드를 밀어 네 칸을 지나감, 밀다가 멈추고 떼면 그대로

## 시작할 때 디자인 고르기 (2026-12-23, 브랜치 `claude/project-thread-9l1ju8`, 3.11.0 다음 빌드용)

사용자 03:03 KST "앱 시작할때 디자인 컨피규레이션 UI 넣었던가" → "ㅇㅇ", 03:30 "하여간에 대기중인거 전부 돌려". 계획 `docs/START_DESIGN_PLAN.md`. `next/VERSION`은 올리지 않음.

- 시작 가이드의 글 카드 "꾸미기 ①②③"이 고르는 카드 3장으로 바뀜: 색 고르기(테마, 강조 색), 플레이어 모양(글자만 / 유리 판 / 유리 판 + 커버 빛, 재생바 물결, 음량바), 하단바 고르기(검색 버튼 위치, 폰에서는 스크롤하면 탭 접기).
  누르는 즉시 설정과 같은 값에 저장되고, 열기만 하거나 건너뛰면 아무것도 바뀌지 않음. 파일은 `settings/DesignPick.kt`, `settings/Tour.kt`.
- 그림은 설정의 플레이어 미리보기(`PlayerPreview`)를 가까이 당긴 것이라 플레이어를 따로 그리지 않음. 재생한 곡이 없으면 견본 커버와 "미리보기 곡"을 보여 줌(설정의 미리보기도 같음).
  견본 커버(`drawable-nodpi/preview_cover.webp`, 640×640, 8KB)는 Siren용으로 직접 그린 그림.
- 이미 쓰는 사람에게는 저절로 뜨지 않음. 새 기능 페이지의 첫 카드와 설정 > 화면 꾸미기의 맨 위 줄 "디자인 고르기"로 엶. 거기서는 마지막 버튼이 "시작하기"가 아니라 "완료".
- 계획과 다른 점: 카드 이름은 "하단바"가 아니라 "하단바 고르기"(글 카드 "하단바"가 아직 옆에 있음). 나머지 글 카드는 정식 배포 때 다시 쓰므로 그대로 둠.
- 같이 고친 것: 가이드 카드 위에서 위아래로 밀면 카드가 먹어 페이지가 스크롤되지 않던 것(큰 글자에서 아래 버튼에 못 닿음). 이제 옆으로 미는 것만 카드가 받음.
- **다음 정식 배포 때 할 일**: `News.CURRENT`를 올리고 시작 가이드와 새 기능 글을 새로 씀(계획의 개요). "더 꾸미기" 카드도 그때: 옛 글 카드가 알려 주던 커버와 영상, 가사 글자 크기, 위젯의 위치가 지금 가이드에는 없음.
- 기대값을 바꾼 테스트: `TourTest`(카드 목록과 순서, 새 기능 첫 카드: 지시된 동작 변경). `SettingsRegroupTest`의 미리보기는 견본 커버와 배경이 다 그려진 뒤에 비교하도록 기다림만 늘림. 새 테스트 `DesignPickTest` 9개. 지운 테스트 없음.
- 테스트 결과: 다음 빌드의 바탕(yn0kpx @ `2a4b131`)과 합친 뒤 단위 2,054개 실패 0(103개 건너뜀), 화면 동작 65개 중 1개 실패. 공유 화면의 PC 쪽(`-p ui test`)은 합치기 전에 통과.
  실패 하나는 `SearchAllPageTest`(검색 줄을 누른 뒤 재생 목록이 빔)로, 이 변경이 없는 `2a4b131`에서도 똑같이 실패함. 여기서는 고치지 않음(바탕을 만드는 쪽이 이미 보고 있음). 릴리스 빌드는 돌리지 않음.

[실기기] 확인할 것(결과 전에는 완료 아님):
- [ ] 처음 설치(데이터 지우고): 견본 커버로 그림이 나오고, 칩과 스위치를 누르는 대로 그림이 바뀜
- [ ] 고른 값이 설정 > 화면 꾸미기의 각 페이지에 그대로 보이고, 실제 플레이어도 그 모양
- [ ] 폴드 울트라를 접고 펴면 카드가 좁은 모양과 넓은 모양으로 바뀌고 고른 값과 쪽 번호가 유지됨
- [ ] 태블릿 가로·세로, 와이드 폴드 커버 화면에서 카드가 잘리지 않음
- [ ] 라이트 테마로 바꾸면 페이지·카드·하단바가 같이 바뀜
- [ ] 업데이트 설치: 가이드가 다시 뜨지 않고 새 기능 페이지의 버튼으로 열림. 내 설정이 골라진 채로 나옴

## 3.11.0 다음 빌드의 바탕: 합친 것 (2026-12-23, 브랜치 `claude/project-thread-4ap90z`)

- Rust 스레드의 `2a4b131`(RC4 재생 두뇌와 U3, 3.11.0의 `bd788ade`, 링크가 끊긴 기기 `oq7bq5`) 위에: PC와 같이 쓰는 화면의 끝(`bzbz45`의 `2e8ad05`), 리모컨일 때의 알림과 나우바(`p4v4nu`의 `54e6047`), 계정 사진 밀기(`jdinq2`의 `fdc0db4`),
  탭 S10+의 나머지(`c5chzy`의 `8a37c73`), 3.11.0의 끝(`ab58e02`), 시작할 때 디자인 고르기(`9l1ju8`의 `3c73293`), Rust 스레드의 테스트 둘(`7058a3d`. 그 뒤의 RC6는 넣지 않음).
- 겹친 곳은 이 문서, `PlayerDriveTest`, `Pages.kt`의 막대 한 줄(둘 다 남김). 맞춘 것: 플레이어가 저절로 닫힐 때(`shut`) 탭의 단계 기억도 지움. `SearchAllPageTest`는 재생 우선순위(U2)를 스스로 정함(시험 환경은 Spotify에 로그인하지 않아 앱이 다음 소스로 넘김. 앱은 맞음).
- 단위 테스트(폰, 워치), `BehaviourTest`, `SearchAllPageTest` 실패 0. 버전은 올리지 않았고 APK 없음. CI에서는 아직.

## 탭 자동 전체화면은 한 번에 한 단계씩 (2026-12-23, 브랜치 `claude/project-thread-c5chzy`)

- 사용자 "태블릿에서 자동 전체화면 켜면 한단계씯이 아니라 한번에 전체로 가네", 제안(한 번 열 때마다 1/3 → 2/3 → 전체)에 "ㅇㅇㅇ".
- 설정 "가사·곡 정보·다음 재생을 열 때 전체화면으로"를 켰을 때, 선이 둘인 분할(탭)에서만: 플레이어가 1/3이면 2/3로, 2/3면 전체화면으로. 2/3에서 열린 것이 있으면 전체화면에서 새로 연 것과 나란히(1:1:1).
  닫거나 뒤로 가면 연 만큼 되돌아감. 그 사이에 핸들을 직접 옮겼으면 옮긴 자리에 그대로 둠(`PlayerMotion.lines`, `followPanels`).
- 폴드 울트라는 전과 같음(바로 전체화면, 닫아도 넓은 채). 설정 설명 글에 탭의 동작을 더함(세 언어).
- 대기열을 손으로 올리는 동안 플레이어가 2/3로 넓어져 두 칸이 되면 끌던 판이 튀지 않고 둘째 칸으로 건너감(`Layout.compute`의 `paneTwoK`).
- 테스트: `PlayerDriveTest.onTheTabletEachOpeningGoesOneStepAndClosingTakesItBack`, `LayoutTest.thePulledUpSheetGoesOverToTheSecondColumnWithoutAJump`, `BehaviourTest` S16.
- [실기기] 대기: 탭 S10+에서 설정을 켜고 가사 → 대기열 → 뒤로 → 뒤로.

## 탭 분할은 늘 정확히 1:2나 2:1에서 멈춤 (2026-12-23, 브랜치 `claude/project-thread-c5chzy`)

- 사용자 2026-12-23(분할 화면 사진, 페이지가 26%) "1대2아닌데".
- 원인: 두 선(페이지 2/3, 1/3)에 붙이는 일은 핸들을 놓을 때 전체화면 쪽이 아닐 때만 했음. 전체화면 쪽으로 조금 끌다 놓거나 전체화면에서 돌아오면 가장 넓은 비율(탭 S10+에서 0.742)에 남았고, 그 값이 저장돼 다음에도 그대로였음.
- 이제 손을 떼고 전체화면이 아니면 어디서 왔든 가까운 선으로 미끄러짐(`SplitShare.rest`, `PlayerScreen`). 이미 어긋나게 저장된 비율은 읽을 때 바로잡아 다시 저장함. 선이 없는 창(폴드, 폭 1200dp 미만)은 그대로.
- 테스트: `LayoutTest.tabletHandleSnapsToThirds`에 추가, `BehaviourTest` S15(핸들, 조금만 끌다 놓기, 전체화면에서 뒤로, 전체화면에서 핸들로, 잘못 저장된 비율 둘).
- [실기기] 대기: 탭 S10+에서 핸들을 여러 곳에 놓거나 전체화면에서 돌아왔을 때 늘 1:2인지.

## 탭 삼분할의 좁은 플레이어 줄: ⏯와 ＋만, 제목은 폰 크기 (2026-12-23, 브랜치 `claude/project-thread-c5chzy`)

- 사용자 03:16 KST(삼분할 화면 사진) "이거 이전곡 다음곡 빼고 플러스 라님? 제목 너무 큼". 큰 ⏮⏯⏭ 줄은 12-14 결정("이 레이아웃을 사이즈에 맞춰서", 1.375배)이고 한 패널(4:6)에서는 그대로 둠.
  1:1:1의 플레이어 칸은 폰 너비라 버튼이 줄의 반을 차지하고 큰 제목이 흘러야 했음.
- 1:1:1에서는 폰의 올린 블록 그대로(＋와 ⏯, 제목 30 → 22sp, 높이 131 → 95dp). 같은 플래토 하나이고 둘째 칸이 들어오는 만큼 바뀜(`PlateauRows.narrowForm`, `PlayerLayout.plateauNarrow`).
  아티스트 뒤의 음질도 자리가 생겨 "AAC 256kbps · 128 BPM"까지 나옴(전에는 자리가 없어 줄거나 빠진 것이지 빠뜨린 것이 아님).
- 이전 곡·다음 곡은 커버를 옆으로 밀어서(폰과 같은 `CoverMoves`, 커버는 자기 칸 안에서만 미끄러짐). 전에는 태블릿 전체화면에서 커버 밀기가 안 됐음. 한 패널에서는 여전히 버튼만.
- 테스트: `PlateauRowsTest.narrowIsThePhonesRaisedBlock`, `PlateauShotTest.theNarrowCardDrawsPlusAndPlayAlone`(긴 제목), `BehaviourTest` T13(버튼, 밀어서 다음·이전 곡, 옆 칸은 그대로). `LayoutTest`의 1:1:1 카드 높이는 새 높이로.
- [실기기] 대기: 탭 S10+ 삼분할에서 줄 모양과 제목 크기, 커버를 밀어 곡 넘기기.

## 계정 스와이프: 사진에서 바로, 카드는 상자 안에서 (2026-12-23, 브랜치 `claude/project-thread-jdinq2`, `6291119` 위)

- 사용자 03:26 KST(3.10.0 녹화) "메뉴 안열어도 계정 스와이프 되게", "열어서 스와이프 할때 옆에서 나타나지도 않고 박스 밖으로 사라짐". 버전은 올리지 않음(3.11.0 다음 빌드용).
- 원인: 카드의 내용만 손가락을 따라 옮겨지고 카드 상자로 자르지 않았으며, 다음 계정은 손을 뗀 뒤에야 그려졌음. 닫힌 사진에는 스와이프가 없었음.
- `browse/Account.kt`의 `AccountSwipe` 하나를 페이지 오른쪽 위의 사진과 계정 창의 카드가 같이 씀. 계정들이 나란히 서 있고(`AccountPages`) 상자나 동그라미로 자름. 소스가 아니라 자리 번호로 움직이므로 통합 모드의 네 번째 자리를 그대로 받음.
- 소스는 스와이프가 끝까지 간 뒤 한 번만 바뀜(0.2초). 그 전에는 뒤 화면도 그대로이고 Spotify에 묻지 않음. 움직이는 중에 또 넘기면 거기서 이어지고, 중간 소스의 페이지는 열지 않음. 양 끝에서는 조금 밀렸다 돌아옴.
- 넘어가는 기준: 48dp(사진에서는 반, 23dp) 또는 그쪽으로 빠르게 튕김. 위아래로 더 많이 움직이면 스와이프가 아님. 사진 위에서는 시스템 뒤로 가기 제스처를 받지 않음(사진 오른쪽 여백 16dp는 그대로 뒤로 가기).
- 검색 탭의 첫 화면에는 원래 계정 사진이 없어서 해당 없음.
- 테스트: 새로 `AccountSwipeTest`(실제 페이지를 터치로, 별도 JVM 묶음).
- [실기기] 대기: ① 홈·탐색·보관함에서 사진을 옆으로 밀면 바뀌는지 ② 사진 오른쪽 끝에서 왼쪽으로 밀 때 뒤로 가기가 되지 않는지 ③ 창을 열고 밀 때 옆 계정이 상자 안에서 들어오는지 ④ 빠르게 여러 번.



## 리모컨일 때 알림과 나우바 (2026-12-23, 브랜치 `claude/project-thread-p4v4nu`, 3.11.0 `6105351` 위, 끊긴 기기 처리 `oq7bq5` @ `8bb96ef` 병합)

- 사용자 03:03 KST "리모컨 띄우면 위에 알림 안오나? 나우바랑". `next/VERSION`은 올리지 않음(3.11.0 다음 빌드용).
- 다른 기기(Connect 기기 또는 Siren 링크의 다른 Siren)가 재생하고 이 폰은 조작만 할 때, 커버·제목·아티스트·재생 기기·이전/일시정지/다음 버튼이 있는 **일반 알림**이 뜸.
  미디어 세션은 만들지 않음(b83 11번: 재생 중인 로컬 세션을 버즈가 따라감). 볼륨 키도 이 폰 것 그대로. 세션이 있을 때(이 폰의 소리, 이 폰이 Connect 기기로 보낸 재생)는 이 알림이 없어서 늘 하나만 뜸.
- 규칙은 `playback/RemoteCard.kt`(순수), 그리기와 서비스는 `playback/RemoteCardService.kt`. 앱이 화면 밖에서 얼지 않게 `connectedDevice` 포그라운드 서비스를 씀(`mediaPlayback` 아님). 새 라이브러리 없음, 권한 셋 추가(`FOREGROUND_SERVICE_CONNECTED_DEVICE`, 그 조건인 `CHANGE_NETWORK_STATE`, `POST_PROMOTED_NOTIFICATIONS`).
- 사라지는 때: 저쪽이 10분 멈춰 있으면, 링크가 끊기면(`Remote.lost`, 재생 중 25초 소식이 없을 때), 이 폰에서 재생하면, 밀어서 지우면(그 기기에서는 다시 안 뜸), Spotify 기기의 소식이 곡이 끝난 뒤 60초 동안 없으면.
- **Spotify 요청**: Connect 기기를 조작할 때만, 앱이 화면에 없고 폰 화면이 켜져 있을 때 곡이 끝나면 `/me/player` 한 번(간격 최소 30초, 답이 없으면 다시 묻지 않음, 429로 쉬라는 말을 들은 동안은 안 물음). Siren 링크는 0번. 카드로 물었다가 조정자가 추천안으로 정함(사용자가 나중에 바꿀 수 있음).
- **나우바**: Android 16의 라이브 업데이트로 요청함(표준 모양 알림, MediaStyle은 자격이 없음: developer.android.com "Live updates"). One UI는 삼성 목록에 있는 앱만 받고, 아니면 개발자 옵션의 "Live notifications for all apps"를 켜야 한다고 함.
  삼성 공식 문서는 찾지 못했고 다른 앱 개발자들의 기록(One UI 8.5, 9)이 근거라 **폰에서 봐야 앎**. 그 목록을 피하는 비공개 키가 있지만 쓰지 않음(앱용이 아니고 One UI 9에서는 Gemini 이름으로 뜬다고 함).
- 설정 > 재생 > "다른 기기를 조작할 때": 끄는 스위치(기본 켜짐). 알림이 꺼져 있거나 나우바가 막혀 있으면 그 설정으로 가는 줄.
- 테스트 앱 휴면: 이 알림이 떠 있는 동안은 깨어 있음(보낸 재생과 같이 최대 1시간). `DormantTest`의 "찾기만 한 기기는 붙잡지 않는다"는 알림을 끈 상태로 바꾸고, 알림이 있을 때의 검사를 따로 더함.
- 테스트: 병합 전 단위 테스트 전체 실패 0, 병합 뒤 재생·링크·휴면·출력·Spotify·설정 묶음 실패 0(클라우드). 화면 동작 묶음(`BehaviourTest` 등)은 돌리지 않음(다음 CI 빌드가 돌림). 새로 `RemoteCardTest`, `RemoteCardAppTest`.
- 워치: `setLocalOnly`라 워치로 넘어가지 않음. 워치가 폰에서 보는 것은 전과 같음.

[실기기] 확인할 것(결과 전에는 완료 아님):
- [ ] 버즈를 끼고 탭에서 재생, 폰이 리모컨: 알림이 떠도 버즈가 폰으로 넘어가지 않음(앱을 열 때 넘어가는 것은 3.10.0에도 있던 일)
- [ ] 폰에서 앱을 닫고 탭의 곡이 바뀌면 알림도 바뀜, 버튼 셋이 탭을 움직임, 볼륨 키는 폰 볼륨
- [ ] 나우바에 뜨는지: 그냥, 안 뜨면 개발자 옵션을 켠 뒤
- [ ] 폰에서 탭으로 보냈을 때 알림이 하나뿐, 탭을 멈추고 10분 뒤 사라짐
- [ ] 한 시간 켜 두었을 때 배터리

## 넘긴 뒤 상대 폰이 Wi-Fi를 떠나면 탭 화면이 그대로 남던 문제 (2026-12-23, 브랜치 `claude/project-thread-oq7bq5`, 3.11.0 `bbe4127` 위)

- 사용자 03:16 KST(3.10.0 b176, 탭 S10+ → 폴드 울트라, 그다음 폰 Wi-Fi 끔) "재생은 잘 넘어감. 근데 탭이 안꺼짐?", "화면만", "뒤로가기하니꺼 꺼진다". 버전은 올리지 않음(3.11.0 다음 빌드용).
- 원인 둘: ① Wi-Fi가 꺼진 폰은 연결을 닫는다는 말 없이 조용해질 뿐이라, 탭(리모컨)은 50–65초 동안 폰이 재생 중이라고 보여 줌(`LinkHub.SILENT_MS` 50초, 15초마다 확인).
  ② 끊긴 것을 안 뒤에도 곡만 일시정지로 바뀌고, 열려 있던 플레이어를 닫는 코드는 없었음.
- 고침: 재생 중으로 보이는 상대는 10초마다 상태를 보내므로, 25초 동안 아무 말이 없으면 떠난 것으로 봄(`Link.QUIET_MS`, 5초마다 확인, `LinkHub.check`). 멈춰 있는 상대와 리모컨이 아닌 기기는 전처럼 50초.
  떠나면 재생 표시가 멈추고 열려 있던 플레이어가 스스로 닫힘(`Remote.left` → `AppShell` → `PlayerMotion.shut`). 곡은 하단 바에 일시정지로 남고, ▶를 눌러야만 여기서 이어 나옴(전과 같음).
- 떠났던 기기가 돌아온 뒤 기기 목록에서 다시 고르면 다시 그 기기의 리모컨이 됨(전에는 목록에 재생 중으로 체크되어 있어 눌러도 아무 일이 없었음: `Outputs.rows`의 `sirenLost`, `Remote.moveTo`). 고르기 전에는 저절로 다시 붙지 않음.
- 링크의 메시지는 그대로(예전 버전과도 됨). 바뀐 것은 받는 쪽이 기다리는 시간뿐.
- 확인한 것: 넘기는 기기는 받는 기기의 "got"을 듣고서만 멈춤. 바로 그 답이 오기 전에 연결이 끊기면 넘긴 기기도 계속 재생함("넘기지 못했어요"가 뜸). 답이 바로 오므로 그 틈은 아주 짧고, 이번에는 바꾸지 않음. 연결이 끊긴 뒤 탭이 스스로 소리를 내는 길은 없음.
- 테스트: `LinkHandOverTest` 둘(넘김 → 답 → 상태 → 조용해짐의 순서 그대로, 멈춰 있던 기기에서 ▶), `AppShellTest` 하나(열린 플레이어가 닫힘), `PlayerDriveTest` 하나.
  고친 두 줄을 빼면 앞의 둘(순서, 플레이어 닫힘)이 실패하는 것도 확인. 클라우드에서 단위 테스트 2,079개 실패 0(건너뜀 103). `BehaviourTest` 묶음은 돌리지 않음(다음 CI 빌드가 돌림).
- [실기기] 대기: 탭에서 폰으로 넘기고 탭의 플레이어를 연 채 폰 Wi-Fi 끄기 → 30초쯤 안에 탭의 플레이어가 닫히고 하단 바에 일시정지로 남는지. 폰 Wi-Fi를 다시 켜고 탭의 기기 목록에서 폰을 고르면 폰의 곡이 다시 보이고 조작되는지.

## 3.11.0 테스트 빌드: 합친 것 (2026-12-23, 브랜치 `claude/project-thread-4ap90z`)

- 3.10.0 뒤의 끝(`435793d`) 위에 하나씩: Rust 코어 RC2·RC3와 음악 서버의 저장 데이터(`yn0kpx`의 `50bc8ca`만. 그 뒤의 재생 코드 옮기기는 만드는 중이라 넣지 않음), 워치 출력 기기 고르기와 타일(`376b638`),
  "전체" 검색의 YouTube Music(`dd0ce9e`), 리모컨의 음질 표시(`f81a893`). 코드 충돌 없음, 이 문서와 CLAUDE.md의 승인된 라이브러리 줄만 겹쳐 둘 다 남김.
- 그 넷만 합친 `6105351`은 CI 실행 177 통과(전달하지 않음). 그 위에 탭 S10+ 삼분할(`c5chzy`의 `88ca7c4`)과 워치의 재생 소스·탐색·나우바·시계 화면(`t67e59`의 `4d64e2a1`)을 더함. 폰과 워치는 같은 CI 실행의 것끼리만 통하므로 둘 다 같이 설치.
- **전달함**(2026-12-23 05:24 KST): CI 실행 179 = `ab58e02`, 단위 2,122개와 동작 1,035개 실패 0, 폰 35.0 MB, 워치 4.0 MB, 서명 같음.
- `bd788ade`의 CI 실행 178은 `SearchAllPageTest` 하나로 실패해 전달하지 않음(단위 2,118개와 동작 1,014개는 통과). 앱의 잘못이 아니라 테스트가 프레임을 한꺼번에 받아, 기다리는 줄의 반짝임이 끝날 때까지 시계의 한 걸음이 안 끝나던 것(느린 소스의 대답이나 0.8초 기다림이 다 지나감).
  `Frames.pace()`로 고침(걸린 시간 79초 → 16초, 검사 내용은 그대로). 다시 만드는 김에 기다리던 탭 S10+의 나머지(`c5chzy`의 `8a37c73`, 위의 세 절)도 넣음.
- 코어 0.4.0. 처음으로 기기 파일·YouTube Music 스트림·네트워크 곡이 코어의 소리 엔진으로 나는 빌드. CI도 libopus용 CMake를 받음.
- 사용자가 폰에서 짚은 것도 넣음: ① 테스트 앱의 Connect 이름 "Siren Next (기기)" → "Siren 테스트 (기기)"(정식 앱은 "Siren (기기)" 그대로. 옛 이름도 계속 알아봄: `DeviceNames.isRegistered`. 저장해 둔 출력 기기는 이름을 쓰지 않아 영향 없음.
  3.10.0까지의 앱은 새 이름을 몰라, 그 앱의 출력 목록에는 테스트 앱이 Spotify Connect 기기로도 한 줄 더 보일 수 있음), ② 설정 > 저장 공간 관리 > 내 커버의 이름 칸(`GroupRow`: 오른쪽에 버튼이 있는 줄도 값이 제목 아래로. 이런 줄은 내 커버뿐이었음),
  ③ 서버 설정을 설정 첫 화면의 계정 바로 아래로(사용자 "서버 설정은 계정이랑 동격으로 올려", 그 전에 "서버기능은 어디야"). 이름은 "네트워크 폴더" → "음악 서버". 설정 > 일반에는 없음. 줄 아래에 서버 이름, 없으면 "NAS, PC 공유 폴더, WebDAV, FTP". 설정 안의 검색 기능은 원래 없음.
- 테스트용 빌드일 뿐이고 main 병합·태그·배포 없음. 정식 배포 전에 play-services-wearable을 다시 물음.
- CLAUDE.md의 승인된 라이브러리 줄에 RC3의 크레이트를 적는 일은 사용자 확인 대기(아래 RC3 절의 제안 문구).
- [실기기] 항목은 아래 절들에 있고 결과 대기. 소리 엔진이 먼저.

## 워치: 재생 소스와 탐색, 나우바, 시계 화면, 어두운 화면 (2026-12-23, 브랜치 `claude/project-thread-t67e59`, 3.11.0 `6291119a` 위)

- 갤럭시 워치7(480 px, 44 mm) 첫 실기기 확인, 사용자 02:59 KST: 설치·연결 됨, "디자인 제대로인대". 짚은 셋: 나우바를 누르면 시스템 미디어 컨트롤러가 뜸, 재생 소스 고르기 없음, 탐색 없음. 이 절은 **3.11.0 다음 빌드**에 들어감. 버전은 올리지 않음.
- **재생 소스와 탐색**(`docs/WATCH_PLAN.md` 7절): 곡 화면에서 위로 밀면 목록. 소스 셋, 좋아요, 플레이리스트, 앨범, 최근 재생. 메인 화면은 그대로.
  폰의 `ShellActions` 가운데 재생 함수들을 `PlayActions`로 나눠 워치가 폰과 같은 길로 재생(폰의 동작은 같음).
- **나우바**(8절): Wear OS 7.1 전에는 시스템이 만든 항목이 시스템 컨트롤러를 여는 것을 앱이 바꿀 수 없음. 그래서 Siren의 항목을 하나 더 올리고, 누르면 Siren. 시스템의 것과 나란히 뜸.
- **시계 화면의 곡 정보**(8절)와 **손목을 내렸을 때의 어두운 화면**(9절).
- 폰은 워치의 Siren이 한 번이라도 말을 건 뒤에만 곡 소식을 보냄(시작, 바뀜, 멈춤, 끝, 재생 중 10분마다). 워치가 없는 사용자에게는 아무 일도 없음.
- 새 라이브러리는 워치 앱에만: wear-ongoing 1.1.1, watchface-complications-data-source 1.3.0(카드 03:16 KST "둘 다 넣기"). 워치 APK(줄인 빌드) 2.9 → 4.0 MB. 폰 앱에는 없음.
- 사진에서 시스템 컨트롤러의 이전·다음 곡 버튼이 안 보인 것: 폰의 세션이 이전·다음·재생/멈춤을 내놓는 것을 `StorePlayerTest`로 확인. 보여 주는 모양은 워치의 시스템이 정함.
- 테스트(클라우드): 워치 28개, 폰의 워치 묶음 33개, 바꾼 폰 코드에 걸린 묶음(앱 뼈대, 위젯, 링크, 이어폰 분리, 미디어 버튼, 휴면, YouTube Music 누르기, 최근 재생) 실패 0. 폰 전체 테스트는 다음 CI 빌드가 돌림. 실제 워치에서는 아직 켜 보지 않음.
- 그림: `/mnt/project-files/watch/watch_browse.png`(실제 화면 코드로 그림, 커버는 지어낸 것).
- [실기기] 대기: ① 곡 화면에서 위로 밀어 목록이 뜨는지, 오른쪽으로 밀어 돌아오는지 ② 소스마다 곡을 눌러 나오는지. 폰 화면이 꺼져 있을 때와 Siren이 뒤에 있을 때도 ③ 처음 열 때 알림 권한을 묻는지
  ④ 시계 화면 아래 나우바에 Siren 항목이 뜨고 누르면 Siren이 열리는지, 시스템 것과 어느 쪽이 앞인지 ⑤ 곡을 바꾸면 항목도 바뀌는지, 멈추고 5분 뒤 사라지는지 ⑥ 시계 화면의 작은 칸에 Siren을 넣어 곡이 보이는지
  ⑦ 손목을 내렸을 때 어두운 화면에 시각과 곡이 보이고, 들면 있던 화면이 그대로인지 ⑧ 워치 배터리가 눈에 띄게 줄지 않는지.

## 3.11.0: 탭 S10+ 삼분할, 가사와 대기열이 순서와 상관없이 옆에 열림 (2026-12-23, 브랜치 `claude/project-thread-c5chzy`, `4ap90z` @ `6105351` 위)

- 사용자 02:56 KST(녹화) "탭 전체화면 이슈, 가사 펼치고재생중들어가면 삼분할이 아니라대체됨. 그후 가사 누르면 삼분할됨.근데가사쪽 버튼이 한줄 아래고 안눌림".
- 원인: 가사의 ☰(`PlayerMotion.openQueue`)만 옛 앱의 `setPanel(2)`를 그대로 옮겨 가사 자리에 대기열을 놓았고, 가사가 둘째 칸이면 아무것도 하지 않았음("안눌림").
  재생 중 줄과 대기열의 가사 캡슐은 처음부터 옆에 열었음(12-12 결정 "두개 띄워서 1:1:1"). 둘째 칸의 가사는 버튼을 자기 칸의 맨 위에 따로 놓아 ⋮보다 한 줄 아래였음.
- 이제 가사의 ☰는 대기열을 옆에 열고 다시 누르면 닫음(`lyricsQueue`). ⋮ 메뉴와 위젯의 "대기열"은 이미 떠 있으면 그대로 둠(`openQueue`). 둘째 칸 가사의 버튼은 첫 칸과 같은 자리 계산으로 ⋮ 줄에(`PlayerLayout.pane2Chips`), 가사 첫 줄과 부르는 줄의 높이도 첫 칸과 같음.
  태블릿 전체화면이 아닌 곳(폰, 폴드, 스플릿)은 전과 같이 대기열이 가사 자리를 대신함.
- 테스트: `BehaviourTest` T8–T12(탭 S10+ 크기: 가사→대기열, 대기열→가사, 곡 정보와 함께, ☰·Aa·Sing이 그려진 자리에서 눌리는지), `PaneRulesTest`, `PlayerDriveTest`, `LayoutTest`.
  고치기 전 코드로 돌리면 T8–T11이 실패함. **바뀐 기존 검사**(사용자가 바꾼 동작): `PaneRulesTest`의 "가사가 둘째 칸이면 ☰는 아무것도 안 함"과 `theQueueAskedForAsTheFirstMovesOver`,
  `BehaviourTest` L3의 태블릿 전체화면(☰가 가사 자리를 대신함 → 옆에 열림).
- [실기기] 대기: 탭 S10+ 가로 전체화면에서 ① 가사 → ☰ ② 대기열 → 가사 ③ 곡 정보와 함께, 셋 다 1:1:1인지 ④ 가사 쪽 ☰·Aa·Sing이 눌리는지.

## 리모컨일 때 음질 표시 (2026-12-23, 브랜치 `claude/project-thread-ew2mfp`, 3.10.0 `59cf5a6` 위)

- 사용자 00:50 KST "사이렌 커넥트 네트워크로 보내주면 되잖아", 01:10 "리모컨인건 구분 가능해야해". `next/VERSION`은 올리지 않음(3.10.0 다음 빌드에 들어감).
- 재생하는 Siren이 `state`에 지금 곡의 음질 `q`를 붙임(`LinkWire`, `LinkSessions.withQuality`). 음질은 곡이 시작되고 조금 뒤에 알게 되므로 그때 한 번 더 보냄. 예전 버전은 모르는 칸이라 무시함.
- 리모컨은 받은 값만 보여 줌. 곡이나 기기가 바뀌면 새 값이 올 때까지 비움(`Quality.of`에서 `SIREN` 출력은 추측하지 않음).
- 음질 줄 맨 앞에 리모컨 표시(`Glyph.REMOTE`)와 재생 기기 이름: "RogAlly · FLAC 24bit/44.1kHz". 좁으면 BPM → 긴 이름의 뒤 → 숫자 → 서비스 로고 → 글자 순으로 빠지고 리모컨 표시는 끝까지 남음.
  Spotify Connect 기기를 조작할 때도 같은 표시가 붙고, 공식 Spotify 앱(폰·태블릿·컴퓨터)이면 음질 자리에 "Spotify 앱 설정에 따름".
- 음질 줄을 누르면 나오는 메뉴도 리모컨일 때는 제목이 "RogAlly 리모컨"이고, 이 폰의 출력·믹서·볼륨 줄은 나오지 않음.
- 공유 플레이리스트의 곡을 YouTube Music으로 대신 튼 동안은 음질을 보내지 않음(대기열의 곡과 실제 곡이 달라 숫자가 다른 곡 것이 됨).
- 테스트: 단위 테스트 전체 통과(클라우드). `BehaviourTest`는 돌리지 않음(다음 CI 빌드가 돌림). `B105PolishTest`의 음질 줄 검사는 바뀐 코드 모양에 맞춤(검사 내용은 같음).
  비교 그림: `/mnt/project-files/remote-quality/remote_quality.png`.
- [실기기] 대기: 두 기기로 ① 음질이 뜨는지 ② 다음 곡으로 넘기면 지워졌다가 새로 뜨는지 ③ 다른 기기로 넘겼을 때 옛 음질이 남지 않는지.

## 검색 S3: "전체"에 YouTube Music, 같은 곡은 한 줄 (2026-12-22, 브랜치 `claude/project-thread-u9st1y`)

- 바탕: 3.10.0을 합치던 `claude/project-thread-4ap90z` @ `71c04c5`. 받은 기준은 3.9.0 `48891b1`이었으나, 같은 곡 판정을 Rust에서 부르려면 RC1이 있어야 해서 둘 다 든 커밋을 골랐음. 버전은 올리지 않음(3.10.0 다음 빌드용).
- **한 줄로 합치기** `browse/SearchMerge.kt`: 어느 줄이 같은 곡인지는 폴백 모드의 규칙(`YtmFallback.pick` → `core/siren-match` `fallback.rs`)을 부름. 새 규칙은 쓰지 않음.
  커버·라이브·리믹스는 따로, 길이 차이는 15초까지. 한 줄에 소스 마크가 여럿 붙고, 누르면 Spotify → YouTube Music → 내 기기 순서로 있는 것을 재생(사용자 12-13). 메뉴와 재생 중 표시도 재생될 쪽 것.
- **늦게 온 답이 화면을 밀지 않음**: 줄 순서는 누가 먼저 답하든 내 기기 → Spotify → YouTube Music. Spotify가 오면 바로 다 그리고, YouTube Music은 마크로 붙거나 뒤에만 더해짐
  (앨범·아티스트·플레이리스트 선반의 끝, 그쪽에만 있는 선반과 동영상, 실패 줄은 맨 아래). 마크가 하나 늘 때 그 줄의 둘째 줄 글자만 옆으로 미끄러짐.
- YouTube Music이 먼저 왔으면 Spotify를 0.8초까지만 더 기다리고(`SearchPlan.PATIENCE_MS`, Spotify가 실패했으면 0), 그 뒤에는 YouTube Music 줄이 앞, 늦게 온 Spotify 줄이 뒤.
- **요청 수**: Spotify는 그대로(`SearchSpeedTest`가 그대로 통과). YouTube Music은 Enter(또는 추천어 선택)에만 물음. 글자를 치는 동안 "전체"의 노래 세 줄은 그것 없이도 차고, 로그아웃 상태 미리보기 답에는 한국에서 곡이 없음.
  설계(통합 모드 U1 "미리보기도 같은 합치기")와 다른 점은 이것 하나. 내 기기와 Spotify는 치는 동안에도 합침. Spotify에 로그인하지 않았으면 YouTube Music이 칩에서와 같이 치는 동안에도 답함.
- **YouTube Music 로그인 안 함**: "전체"는 전과 같음(묻지 않음, 마크·동영상 칩 없음, 안내 줄 없음).
- 공유 플레이리스트에 넣을 곡 고르기는 합치지 않음(어느 소스의 곡을 넣을지가 고르는 것이므로). 앨범·아티스트·플레이리스트도 두 서비스의 것을 합치지 않고, 카드 모서리에 소스 마크.
- 합치는 계산은 답을 화면에 내기 전에 메인 스레드 밖에서. 최적화한 코어, 클라우드 JVM 중앙값: 파일 3,000곡이 걸리는 검색어 + Spotify 8곡 8.3 ms, Spotify 8 + YouTube Music 40곡 4.0 ms, 셋 모두 47 ms(이것은 YouTube Music이 붙을 때만). 폰에서는 재지 않음.
- 테스트: 새로 `SearchMergeTest` 9, `SearchAllPageTest` 1(실제 페이지에서 요청 수, 자리, 마크, 재생, 늦은 Spotify, 로그아웃), `SearchScopeTest` 1, `SearchShotTest` 그림 둘. **바뀐 기존 검사**(지시된 동작이 바뀐 것):
  - `SearchUiTest`의 노래 목록 11줄 → 8줄(같은 곡 셋이 합쳐짐) + 마크 검사 추가.
  - `SearchScopeTest.youTubeMusicChipIsLastAndNeverPartOfAll` → `…PartOfAllOnlyWhileSignedIn`: "전체"에 절대 안 들어감 → 로그인했을 때만 들어감.
- 돌린 것(클라우드): 단위 테스트 전체 1,932개 실패 0(건너뜀 18), 페이지·동작 테스트 15묶음 31개 실패 0(`BehaviourTest`와 검색 묶음 전부 포함. 늘 클라우드에서 끝나지 않는 `AlbumPageTest`·`SharedCopyPageTest`와 검색과 상관없는 나머지 묶음은 돌리지 않음). APK는 만들지 않음.
- 그대로 둔 것: Spotify 답 안에 같은 곡이 두 번 있으면(싱글과 앨범) 두 줄. 소스 하나 안의 중복은 S3의 범위가 아님.
- 그림: `/mnt/project-files/search-redesign/s3_1_all_sources.jpg`(커버는 그린 대역, 유리 흐림은 테스트에서 안 그려짐).
- [실기기] 대기: ① Enter 뒤 결과가 뜨는 시간이 3.9.0과 같은지(설정 > 디버그 > 검색 속도, 소스별 숫자) ② YouTube Music이 붙을 때 줄이 움직이지 않는지 ③ 마크가 여럿인 곡을 누르면 Spotify로 나오는지
  ④ 같은 곡이 두 줄로 남거나 다른 곡이 합쳐진 예 ⑤ YouTube Music 로그아웃 상태에서 전과 같은지 ⑥ 선반 카드의 마크가 거슬리지 않는지.

## 워치: 출력 기기 고르기와 타일 (2026-12-23, 브랜치 `claude/project-thread-t67e59`, 토대 `266e9df` 위)

- 3.10.0은 토대(`266e9df`)까지만 가져감. 이 절은 **그 다음 빌드**에 들어감. 버전은 올리지 않음.
- 워치에서 출력 기기 고르기: 폰의 목록과 고르기를 `PlayerMenus.kt`에서 `output/OutputPick.kt`로 옮겨 플레이어 메뉴와 워치가 같이 씀(폰의 동작은 같음). 사용자가 누른 기기로만 옮겨짐.
- 타일: Wear Tiles 1.6.2 + ProtoLayout 1.4.2(카드 00:12 KST "넣기", 워치 앱에만). `concurrent-futures` 1.3.0은 이 라이브러리가 이미 가져오는 것을 컴파일용으로 적은 것.
  이 라이브러리는 protolayout-material3도 끌고 오지만 쓰지 않음. 갱신 주기·알람 없음, 볼 때와 누를 때만 물음. 타일 미리보기 그림은 지어낸 커버.
- 크기: 워치 APK(줄인 테스트 빌드) 2.4 → 2.9 MB. 폰 앱에 새 라이브러리 없음.
- 테스트: `WatchDeskTest` 13, `WatchWireTest` 6, 폰의 출력·분리·휴면 묶음, 워치의 `WatchModelTest` 8, `WatchShotTest` 4, `TileTest` 6 실패 0. 폰 전체 테스트는 다음 CI 빌드가 돌림.
- [실기기] 대기: ① 워치에서 이 휴대폰 ↔ 버즈, Connect 기기로 옮겨지는지 ② 못 옮겼을 때 문구 ③ 타일을 넣고 보면 1–2초 안에 지금 곡이 되는지 ④ 타일의 ⏮ ▶ ⏭ 반응 시간, 빨리 두 번 누를 때 ⑤ 타일에서 앱 열기 ⑥ 자는 테스트 앱에서 타일의 문구.

## Rust 코어 RC6: Siren 링크, 기기끼리 맞추기, Spotify로 보내기, 네트워크 폴더 (2026-12-23, 브랜치 `claude/project-thread-yn0kpx`, RC4 + 3.11.0 위)

`next/VERSION`은 올리지 않음. 휴대폰 확인 전이라 끝난 것은 아님.

- 옮긴 것
  - `core/siren-link`: 연결, 암호화, 6자리 코드로 짝 맺기, 이어받기와 리모컨, 플레이리스트·좋아요·가사 연결·서버 목록 맞추기. 말하는 형식은 그대로라 3.8~3.11의 Siren과 서로 통함(옛 Kotlin을 `next/src/test/…/link/old`에 남겨 실제로 연결해 보는 `OldAndNewTest`).
  - `core/siren-sync`: 공용 플레이리스트와 좋아요를 Spotify로 보내는 순서와 다시 시도. 요청 자체는 앱의 허용 목록을 지남.
  - `core/siren-sources/src/folders`와 `core/siren-net/src/server.rs`: WebDAV, FTP·FTPS, 인증서 확인, 곡 찾기, 재생 캐시, 기기에 저장, 서버 상태, 자가 진단 줄. 네트워크 곡의 소리는 코어가 서버에서 바로 읽음(Kotlin을 거치지 않음).
- Kotlin에 남은 것: SMB(smbj), 옛 인코딩(cp949·Shift_JIS) 읽기, 그림 그리기, 비밀번호 보관(`SecureVault`), Wi-Fi 상태. SMB도 찾기·캐시·저장은 코어가 함.
- **SMB는 smbj를 그대로 씀(판단)**: Rust `smb` 0.13.0은 딸린 크레이트가 약 150개이고 암호 라이브러리가 정식판 전(rc)인 것이 있음. 지금 것은 실제 Samba에서 잘 됨.
- 보안은 같은 수준: WebDAV는 https만, FTP는 사용자가 그 서버에서 켠 때만 평문이고 저절로 내려가지 않음, 모르는 인증서는 거부하고 지문을 보고 믿은 그 하나만 받음(바뀌면 다시 거부), 비밀번호는 로그·리포트·링크에 없음.
- 크레이트: ring 0.17.14(Apache-2.0·ISC), rustls-platform-verifier 0.7.1(MIT·Apache-2.0, PC만, reqwest가 이미 씀). 새로 받는 것은 없음(rustls가 쓰는 것).
- **섞인 대기열을 다른 Siren으로 통째로 넘김**: 넘기기, 가져오기, 리모컨에서 틀기 모두. 받는 쪽이 옛 버전이면 전처럼 Spotify 곡만.
- 일부러 달라진 것
  - 리모컨에서 "셔플로 재생"하면 정말 섞임(전에는 켜졌다고만 나옴).
  - "연결이 끊겼어요"는 한 번만 말함. 공용 플레이리스트가 아닌 목록도 틀던 곳(이름)을 가지고 넘어감.
  - 네트워크 폴더 자가 진단에서 연결이 깨졌을 때 Java 클래스 이름 대신 `other`.
  - TLS 1.2의 오래된 방식(RSA 키 교환, CBC)과 2048비트보다 짧은 RSA 인증서는 받지 않음. 아주 오래된 NAS는 안 붙을 수 있음.

**확인**
- 실제 서버 프로그램 12가지에 연결 방식까지 14곳(Samba, Apache, nginx, WsgiDAV, vsftpd, ProFTPD, Pure-FTPd, 옛 한국어·일본어 FTP; `.github/net-lab/up.sh`)에서 앱으로 5,009곡을 찾고(0.2~6.5초) 읽음. 모두 통과.
- 기기의 로캘이 UTF-8이 아니면 그 테스트가 파일 이름을 못 읽음: 클라우드에서는 `LC_ALL=C.UTF-8`.
- `golden/link` 16개 주제를 옮기기 전에 적고 Rust가 직접 검사.
- Rust로 옮겨 적은 테스트(기대값 그대로): `LinkSyncTest`, `PlaylistMergeTest`, `NetCacheTest`, `NetIndexTest`, `NetKeepTest`, `NetNamesTest`, `NetRangeTest`, `NetReachTest`, `NetScannerTest`, `NetSongsTest`, `NetProtocolTest`의 FTP 목록·WebDAV 답·인증서.
  `LinkHandOverTest`의 기대값 하나는 위의 셔플에 맞춰 바꿈.

[실기기] 확인할 것(서버는 없으므로 네트워크 폴더는 "시험 중"으로 둠):
- [ ] 폰과 탭의 짝이 업데이트 뒤에도 그대로 이어짐(다시 짝 맺지 않음)
- [ ] 섞인 목록(Spotify, YouTube Music, 기기 곡)을 넘기고 가져오기, 리모컨으로 다음·셔플·순서
- [ ] 한쪽만 업데이트한 상태에서도 Spotify 목록이 전처럼 넘어감
- [ ] 한 기기에서 고친 공용 플레이리스트·좋아요·가사 연결이 다른 기기와 Spotify에 나타남

## Rust 코어 RC4: 재생 두뇌, 재생 우선순위(U2), 섞인 대기열(U3) (2026-12-23, 브랜치 `claude/project-thread-yn0kpx`, RC3 + 3.10.0 위)

사용자 22:19 KST 12-22 "러스트 그냥 묻지말고 전부 쭉 해". `next/VERSION`은 올리지 않음. 코어 0.5.0. 휴대폰 확인 전이라 끝난 것은 아님(아래 목록).

- 옮긴 것(크레이트 `core/siren-play`): 재생 상태(`PlayerState`의 주인이 코어), 기기 플레이어의 대기열(`LocalPlayback`), Spotify 재생(`SpotifyPlayback`), 폴백 모드의 규칙(`YtmFallback`, `StandIns`),
  공용 플레이리스트의 대기열(`MixedQueue`), 어디로 보낼지(`PlayRouter`), 슬립 타이머, 목록 폴백(`ListFallback`). Kotlin에는 얇은 창구와 Android 부분(웹 플레이어 페이지, 요청, 오디오 포커스)만 남음. 옛 구현과 스위치는 없음.
  알림·잠금 화면(`StorePlayer`), 위젯, 워치는 모두 그 상태 하나(`app.store`)에서 그림.
- 저장 형식: 기기 대기열과 공용 플레이리스트 대기열은 그대로 읽음. 곡을 끼우거나 순서를 바꾼 대기열은 곡까지 적는 형식 2(가까운 1,000곡). 반쯤 적힌 것은 버리고 아무것도 틀지 않음.

**U2 재생 우선순위**: 같은 곡이 여러 소스에 있으면 설정 > 재생의 순서(기본 Spotify, YouTube Music, 기기)대로 틈. 곡 메뉴에서 다른 소스로 틀기, "이 곡이 아니에요"는 다시 잡지 않음.
일부러 달라진 것: YouTube Music 줄을 넘기는 순서도 설정을 따름, 공용 플레이리스트에 YouTube Music 단계가 생김, 기기 파일도 대신 틀 수 있음(`router` 10개 경우 다시 적음).

**U3 섞인 대기열**
- 모든 소스의 곡 메뉴에 "다음에 재생"과 "대기열에 추가". 다른 소스의 곡을 끼우면 남은 곡을 앱 대기열이 이어받고, 나오던 곡은 끊지 않음.
- 이어진 곡이 한 플레이어 것이면 한 번에 넘김(기기 곡 사이는 끊김 없음, Spotify 요청이 줄어듦). 묶음이 끝날 때만 앱이 다음 묶음을 틀음.
- 대기열 화면: 소스가 섞이면 커버에 배지, 손잡이나 길게 눌러 순서 바꾸기, 왼쪽으로 밀어 빼기. ⋮ 메뉴에 "대기열을 공용 플레이리스트에 저장".
- Siren이 아닌 Connect 기기에서는 Spotify 곡만 이어지고 나머지는 흐리게, 누르면 안내. 기기를 끌어오지 않음.
- 목록이 끝나면 마지막 곡 소스의 자동 재생, 기기 곡이면 멈춤. 전체 반복은 앱이 들고 Spotify 쪽은 끔(한 곡 반복은 Spotify의 것을 씀). Spotify가 다른 곡으로 넘어가려 하면 끝 0.35초 앞에서 끊음.
- 통합 라이브러리(U4)가 쓸 `MixedQueue.play(곡들, PlayContext, 시작, 셔플)`: 공용 플레이리스트가 아닌 목록도 이 대기열로 틈.
- 다른 Siren으로 섞인 대기열을 통째로 넘기는 것은 링크를 옮기는 RC6에서.
- 가짜 Spotify로 찾아 고친 것: 재생이 끝난 Spotify 곡의 마지막 4초에 ⏮를 누르면 다음 곡으로 감(전부터 있던 버그), 공용 플레이리스트를 튼 뒤 Spotify 목록의 곡을 누르고 ⏭를 누르면 앞 플레이리스트로 돌아감(전부터),
  폴백 곡과 원래 곡이 서로를 끝없이 찾음(전부터, 커밋 `c8d4e7d`), 못 찾고 지나간 뒤 다음 곡까지 못 트는 곡으로 침(전부터).

**기록해 둔 답(golden)과 비교**
- `golden/play/router.json` 113개 경우(두 플레이어와 가짜 Spotify를 한꺼번에, 한 걸음씩), `spotify.json` 117개를 옮기기 전에 적어 두고 맞춤. U3 때문에 33개를 하나씩 보고 다시 적음, 18개는 새로. `mixed-queue.json`은 3개 다시 적고 1개 추가.
- 옛 Kotlin과 나란히 돌린 비교(끝난 뒤 지움): 기기 대기열 30,200걸음과 Spotify 24,156걸음 다른 답 0개. 전체 1,225벌 가운데 1,119벌이 같고, 나머지는 모두 일부러 바꾼 규칙 하나(부탁하기 전부터 보이던 곡은 Spotify의 대답으로 치지 않음).
- Rust로 옮겨 적은 테스트(기대값 그대로): `MixedQueueTest` 28개 → `tests/mixed_rules.rs`(그중 하나는 U3 규칙에 맞춰 기대값을 바꿈: 마지막 Spotify 곡이 끝나면 멈추라고 하지 않고 대기열이 끝남),
  `ListFallbackTest` 28개 → `tests/list_rules.rs`, 옛 저장 규칙 셋(`focusDecisions`, `savedIdsSkipSongsThatAreGone`, `theKeptQueueFindsServerSongsAgain`) → `tests/kept.rs`와 golden.
  `YtmSongMenuTest`는 이제 YouTube Music 곡의 메뉴에 "대기열에 추가"가 있다고 봄(전에는 없어야 한다고 봄).
- 속도(클라우드 JVM, 5,000곡 목록): 재생 1.5 → 13.8ms, 다음 1.9 → 2.6, 셔플 3.5 → 3.2, 대기열 전부 읽기 0.002 → 5.1ms, 저장 0.2 → 0.4ms.
- 크기: 위 RC7 절에 모아 적음(RC4만 있는 상태로는 재지 않음).
- 테스트: RC4까지 합친 코드에서 단위와 워치 2,045개, 화면 동작 65개, PC 공용 화면 180개, Rust 244개 실패 0(처음에 실패한 동작 테스트 하나는 테스트 장치의 문제라 장치를 고침).

제안만(하지 않음): 어디서도 못 찾은 곡에서 멈추는 대신 다음 곡으로 넘어가기.

[실기기] 확인할 것(결과 전에는 RC4 완료 아님):
- [ ] 한 소스 목록(Spotify 앨범, YouTube Music 플레이리스트, 기기 앨범)이 전처럼 재생됨: 다음, 이전, 셔플, 반복, 탐색, 폴백 곡
- [ ] Spotify → YouTube Music → 기기 곡이 섞인 목록에서 다음/이전/셔플/반복, 같은 소스 곡 사이는 끊김 없음, 두 소리가 겹치지 않음
- [ ] 화면을 끄고 있어도 소스가 바뀌며 다음 곡으로 넘어감(Spotify에서 다른 소스로, 다른 소스에서 Spotify로)
- [ ] 블루투스 버튼, 통화 뒤 복귀, 알림·잠금 화면·위젯의 곡과 버튼
- [ ] 앱을 완전히 끈 뒤 다시 열면 섞인 대기열이 그대로 있고 ▶로 이어짐
- [ ] Connect 스피커로 재생 중 섞인 목록: Spotify 곡만 이어지고 나머지는 흐림
- [ ] Siren 링크로 다른 기기에 넘기기·가져오기가 전처럼 됨
- [ ] 대기열에서 순서 바꾸기, 밀어서 빼기, "대기열을 공용 플레이리스트에 저장"
- [ ] 같은 곡이 기기와 Spotify에 있을 때 설정한 순서대로, 순서를 바꾸면 바뀜, 음질 줄의 소스가 실제 재생처와 같음, "이 곡이 아니에요" 뒤 다시 안 잡힘
- [ ] 설정 > 정보에 "코어 버전 (Rust)" 0.5.0

## Rust 코어 RC3: 소리 엔진 (2026-12-23, 브랜치 `claude/project-thread-yn0kpx`, RC2 위)

사용자 22:19 KST 12-22 "러스트 그냥 묻지말고 전부 쭉 해". `next/VERSION`은 올리지 않음. 휴대폰 확인 전이라 끝난 것은 아님(아래 목록).

- 바뀐 것: 기기 파일, YouTube Music 스트림, 네트워크 폴더의 곡을 코어(`siren-audio`)가 디코딩하고 섞고, 앱은 `AudioTrack` 하나에 흘려 넣음. 코어 0.4.0.
  끊김 없이 잇기, 크로스페이드, 페이드, 볼륨 맞추기(ReplayGain), 좌우 균형이 모두 샘플 단위로 코어 안에서 됨. 곡마다 `MediaPlayer`를 하나씩 띄우던 것이 없어짐.
  앱 쪽 파일은 `local/SongOut.kt`(출력 하나), `local/SongVoice.kt`(곡 하나). 이퀄라이저(시스템)는 그 출력에 붙고, 출력 기기 고르기는 전과 같음.
- `MediaPlayer`는 코어가 못 읽는 곡에만 남음(`local/LocalVoice.kt`): 길이의 절반 속도로 저장된 AAC(HE-AAC), 3채널 이상, AC-3·WMA 등 다른 형식, 192kHz 초과. 곡을 열 때 저절로 갈림.
- 일부러 달라진 것: 원본보다 크게 하라는 볼륨 맞추기 값(+dB)이 이제 실제로 커짐(전에는 `MediaPlayer`가 원본보다 키우지 못해 무시됨). 넘치는 소리는 코어가 눌러 깨지지 않게 함.
  이 때문에 `golden/audio/replay-gain-factor.json` 58개 중 12개를 다시 적음. 일시정지 페이드가 끝나는 때가 정확해져 `golden/play/local-queue.json`의 한 경우의 위치가 8ms 달라짐.
- 라이브러리(계획 §12의 RC3 줄): symphonia 0.6.1(MPL-2.0), symphonia-adapter-libopus 0.3.0(MIT/Apache-2.0)과 opusic-sys 0.7.9(libopus, BSD-3-Clause), rubato 5.1.1(MIT/Apache-2.0).
  libopus만 C라서 CMake 3.31.6으로 빌드함. NDK처럼 없으면 첫 빌드가 받음. PC용 cpal과 태그용 lofty는 PC1에서.
- 크기(릴리스 APK, 서명 전): 32,835,823 → 34,142,071바이트, +1,306,248바이트(+4.0%). `libsiren_ffi.so`가 압축해 2.4MB. R8을 거친 dex에 바인딩 함수 493개가 모두 남은 것을 확인.
- 만들다 찾은 버그 하나(내보내기 전에 고침): 앞 곡 뒤의 무음을 흘려보내는 동안 새 곡을 시작하면 출력이 그대로 멈춰 새 곡이 조용했음. 회귀 테스트 `SongVoiceTest.aSongStartedWhileTheOutputComesToRestPlays`.
- 테스트: 전체 1,968개를 한 번 돌려 9개 실패(네트워크 18개 건너뜀, 화면 동작 58개는 모두 통과). 9개 모두 내 변경 쪽이고, 고친 뒤 그 둘이 든 묶음(572개, 357개)을 다시 돌려 실패 0. 고친 뒤의 전체 실행은 RC4에서 함.
  `GoldenTest`의 위 8ms 하나, `SongVoiceTest` 8개는 테스트 환경(Robolectric이 샌드박스마다 바인딩을 다시 읽어 코어의 답이 마지막 샌드박스로만 감)이라 `core/OneCore.kt`가 한 번만 읽게 함
  (357개짜리 묶음이 이것 없이 9개 실패, 있으면 0개). 앱에는 없는 문제. Rust 127개 통과, fmt·clippy 깨끗함. 지운 테스트 없음.
- `CLAUDE.md`는 고치지 않음(사용자 확인을 받은 뒤에). 제안하는 문구: 승인된 라이브러리 줄에 "계획 §12의 단계별 크레이트(사용자 2026-12-22 22:19 KST; librespot 제외), 지금 쓰는 것은 symphonia, symphonia-adapter-libopus(libopus), rubato", 필요한 도구 줄에 "NDK, CMake(libopus용), cargo-ndk는 없으면 첫 빌드가 받음".
- 남겨 둔 것: 음질 표시(`LocalQuality`)는 아직 Android의 `MediaExtractor`가 읽음. 개발자 설정의 "소리 출력 비교"(RC0)는 아래 확인이 끝나면 지움.
  유선 무손실 전용 모드(O6)는 넣지 않았고, 출력이 `SongOut` 한 곳이라 그때 거기만 바꾸면 됨.

[실기기] 확인할 것(결과 전에는 RC3 완료 아님):
- [ ] FLAC 24bit, MP3, M4A, Opus 파일과 YouTube Music 곡이 전처럼 나고 곡 이동·탐색이 됨
- [ ] 라이브 앨범이 곡 사이에 끊기지 않음, 크로스페이드와 일시정지 페이드
- [ ] 재생 중 블루투스 ↔ 스피커 전환, 이퀄라이저가 들림, 화면 끄고 켜기, 화면 끄고 1시간, 통화 뒤에 이어짐
- [ ] 배터리가 전보다 눈에 띄게 닳지 않음, 탭 S10+에서도 위와 같음
- [ ] 설정 > 정보에 "코어 버전 (Rust)" 0.4.0

## Rust 코어 RC2: 저장 데이터 (2026-12-22, 브랜치 `claude/project-thread-yn0kpx`, RC1 `9dd036b` + 3.9.0 `48891b1` 위)

사용자 22:12 KST "ㅇㅇ", 22:19 KST "러스트 그냥 묻지말고 전부 쭉 해"(RC2부터 RC7까지 단계 사이에 묻지 않고 이어서). 화면에 보이는 변화는 없어야 정상. `next/VERSION`은 올리지 않음.

- 옮긴 것(파일 이름과 형식 그대로, 휴대폰에 있는 파일을 그대로 읽음): 공용 플레이리스트와 병합(`UnifiedPlaylists`의 저장, `PlaylistMerge`), Spotify로 보낼 것(`SpotifySync`의 상태, 기다리는 좋아요),
  재생 기록(`Recap`), 가사 저장·손으로 연결한 가사·번역·발음, 찾아 둔 제목과 ISRC. 크레이트 `siren-store`(파일 넣고 빼기), `siren-sync`(플레이리스트와 보내기), 코어 0.3.0. 옛 구현과 스위치는 없음.
- **파일을 지키는 법**: 새 내용을 `.tmp`에 다 쓴 뒤 이름만 바꿔 넣음. 사용자 데이터 파일이 깨져 있으면 읽을 수 있는 데까지 살리고 깨진 원본은 `.broken`~`.broken5`로 옆에 둠(빈 내용으로 덮지 않음).
  다시 만들 수 있는 것(가사 캐시, 연결 하나)은 깨졌으면 없는 것으로 침. 디스크까지 내리기(`sync_data`)는 따로 도는 스레드가 해서 좋아요를 누르는 순간은 기다리지 않음(전에는 아예 하지 않았음).
- 새로 생긴 것: `song_links_v1.json`(SongLinks). 폴백 모드가 "같은 곡"으로 확인한 Spotify 곡과 YouTube Music 곡의 짝을 적어 두기만 함. 지금은 읽는 곳이 없어 앱의 동작은 그대로이고, RC4의 통합 재생(U2)이 씀.
  자가 진단에 "saved files"(깨져서 치워 둔 파일)와 "same songs written down"(짝의 수) 두 줄.
- 아직 Kotlin인 저장: 대기열(`LocalPlayback`, `MixedQueue`: RC4), 그림·피드·BPM 캐시(RC5), 네트워크 폴더 목록(RC6), `VideoRecords`, `LyricOffsets`, `LyricDocs`의 시각(Android 설정 저장소에 있거나 RC6의 링크가 씀).
- 옛 Kotlin과 나란히 돌린 비교(끝난 뒤 지움), 다른 답 0개: 플레이리스트 조작 30벌 × 150번(파일이 바이트까지 같고 서로의 파일을 읽음), 병합 3,000번, Spotify 보내기 40벌 × 60단계(중간에 오류를 섞음, 부른 순서까지 같음),
  기다리는 좋아요 400, 재생 기록 12벌 × 120, 번역 300, 제목·ISRC 20벌 × 150, 가사 캐시와 연결 각 360(잘린 파일, 옛 규칙 번호 포함).
- 속도(클라우드 JVM, 최적화한 코어, 5,000곡): 좋아요 한 번 20~29 → 15~19ms, 처음 읽기 16~21 → 32~35ms(시작할 때 한 번), 좋아요인지 묻기는 같음(0.0002ms).
- 크기(릴리스 APK, 서명 전): RC1(3.8.3) 32,389,215 → 32,835,823바이트, +446,608바이트(+1.4%). 이 가운데 일부는 3.9.0의 새 검색 화면. R8을 거친 dex에 바인딩 함수가 모두 남은 것을 확인.
- 테스트: 단위 1,901개, 화면 동작 58개 실패 0(네트워크 18개 건너뜀), Rust 96개 통과, fmt·clippy 깨끗함. 지운 테스트 없음(없어진 함수를 부르던 것은 같은 기대값을 남은 함수로 확인).
  `AlbumPageTest`, `SharedCopyPageTest`는 이 클라우드에서만 `Frames.pace()`를 임시로 넣고 돌림(커밋하지 않음).

[실기기] 확인할 것(결과 전에는 RC2 완료 아님):
- [ ] 이전 버전 위에 설치한 뒤 공용 플레이리스트, 좋아요, 재생 기록(리캡), 손으로 연결한 가사와 싱크 조절, 설정이 모두 그대로
- [ ] 앱에서 누른 좋아요와 플레이리스트에 넣은 곡이 전처럼 Spotify에도 들어감
- [ ] 설정 > 정보에 "코어 버전 (Rust)" 0.3.0, 자가 진단의 "saved files"가 none broken

## 음악 서버의 저장 데이터도 Rust 코어로 (2026-12-23, 브랜치 `claude/project-thread-yn0kpx`, RC3 + 3.10.0 위)

- 3.10.0을 RC2·RC3 위에 합침. 음악 서버의 곡은 어느 기기에서나 같은 곡이라는 규칙(좋아요를 합칠 때)은 `core/siren-sync/src/merge.rs`에 넣음.
- 옮긴 것(`core/siren-sync/src/servers.rs`): 서버 목록과 바뀐 때(설정 값 `net_servers`, `net_servers_at`), 서버마다 찾아 둔 곡(`files/net/<서버>/index.json`),
  기기에 저장할 곡 목록(`net_keep/list.json`). 이름과 형식은 그대로이고 비밀번호는 전처럼 `SecureVault`에만 있음. 연결·찾기·캐시는 Kotlin 그대로(RC6).
- 좋아진 것: 깨진 파일에서 읽을 수 있는 곡까지 살리고 깨진 원본은 `.broken`으로 남김. 전에는 기기에 저장할 곡 목록이 깨지면 빈 목록이 되어 저장해 둔 파일까지 지워질 수 있었음.
- 전 Kotlin과 무작위로 8,000번 비교(이상한 값, 틀린 형 포함): 다른 답 0. 곡 2만 개 목록 쓰기 약 0.1초, 읽기 약 0.17초로 전과 비슷함(PC의 JVM).

[실기기] (서버가 있을 때만): 업데이트 뒤 서버 목록, 네트워크 곡, 기기에 저장한 곡이 그대로인지.

## 폰과 PC가 같이 쓰는 화면 `ui/` (2026-12-23 KST, 브랜치 `claude/project-thread-bzbz45`, 3.10.0 `59cf5a6` 위)

- 사용자 00:51 KST "PC 앱 빌드 속도 좀 붙이자". `docs/RUST_PC_PLAN.md`의 SU0~SU2를 PC 배치 1(지금의 태블릿 배치)에 필요한 만큼. **폰 앱의 동작·모양 변화 없음, 버전 올리지 않음.**
- 옮긴 것: 플레이어, 홈·탐색·보관함·검색과 그 안쪽 화면, 메뉴·시트, 유리·거울·배경, 가사 화면이 읽는 규칙 등 `next/`의 파일 약 130개를 `ui/src/commonMain`으로(패키지 그대로, `git mv`만 있는 커밋과 고친 커밋을 나눔).
  `AppShell.kt`에서 화면 쪽(`Pages`)을, `PlayerPreview.kt`에서 `PreviewHost`를 떼어 공용으로. 폰의 껍데기(`AppShell`, 설정, 재생, 소스 연결)는 `next/`에 그대로.
- 결정(계획과 다름): `ui/`는 라이브러리 모듈이 아니라 **소스 폴더**. `next/`와 PC가 같은 파일을 각자의 Compose로 빌드함. 그래서 폰 APK에는 모듈도 라이브러리도 더해지지 않음(Compose Multiplatform은 PC에만).
- 결정(계획 SU2와 다름): 공용 화면이 쓰는 Android의 작은 클래스(`Bitmap`, `Uri`, `SharedPreferences`, `org.json`, `LocalContext` …)는 PC 쪽에 **같은 이름의 대역**을 둠(`ui/src/desktopMain`). 화면 코드를 고치거나 두 벌로 나누지 않으려는 것.
- PC 쪽 라이브러리: Compose Multiplatform 말고는 폰이 이미 쓰는 것과 같은 버전(Haze, capsule, lyrics-core, JNA)뿐. 새로 고른 것은 없음.
- `WindowSpec.statusBar`(기본 `true`): PC 창에는 시스템 아이콘이 없어 위쪽 회색 막을 그리지 않음.
- 배치 2(위쪽 유리 줄 + 왼쪽 보관함)에 나중에 필요한 것은 손대지 않음: `PageFrame`의 여백과 계정 단추를 껍데기가 정하기, 보관함 목록을 화면 밖에서 읽기, 앞으로 가기 기록.
- PC에서 그려 본 것: `PcScreensTest`(1280×720)가 홈+플레이어, 보관함+가사, 검색, 전체 화면 플레이어를 폰과 같은 코드로 그림. 배경 그림은 폰과 PC의 차이가 255단계 중 최대 4.
- 돌린 것(클라우드): 폰 단위 테스트 2,045개 통과. 앱을 조작하는 테스트 묶음 62개 중 61개 통과, `YtmSearchOrderTest` 하나는 가끔 실패하던 것으로(3.10.0 쪽 `e61ffb39`가 고침) 그 수정을 합친 뒤 7개 모두 통과.
  PC 쪽 `./gradlew -p ui test` 통과, PC 앱 브랜치(`h2ucww` @ `49fcd7bc`)에 끼워 컴파일됨. **돌리지 않은 것**: 실기기, 정식 APK 만들기와 크기 비교, Windows에서 이 화면 띄우기.
- PC 앱 0.2.0이 이 화면으로 돌기 시작한 뒤(`h2ucww` @ `29a4871`): PC가 `next/`에서 바로 빌드하던 작은 파일 여섯(`ContextQueue`, `SleepTimer`, `SongStages`, `TrackBpm`, `PlayReasons`, `settings/Controls`)도 옮김.
  PC 쪽에서 고친 둘(음악 서버가 없으면 서버 표시를 그리지 않음, 앱이 자기 문자열로 폰 문자열을 바꿀 수 있음)을 받음. 폰은 서버가 늘 있어 그대로. PC 테스트 전체와 폰의 관련 테스트(설정, 네트워크, 옮긴 파일의 것) 통과, 폰 전체는 다시 돌리지 않음.
  `lyrics/Loose.kt`는 옮기지 않고 남김: `LyricsLink`를 나눠야 하는데 Rust로 옮길 파일(RC5)이라 그때 함께.
- PC 배치 2를 만들며 고친 공용 화면(`435e1e93`)도 받음: 화면 위에 둘 줄의 자리(`LocalPageHead`), 앞으로 가기, 보관함 목록을 화면 밖에서 읽기(`rememberListing`). 폰은 쓰지 않아 그대로이고, 폰의 화면·플레이어 단위 테스트와 화면별 테스트, 워치 컴파일, PC 테스트 전체 통과.
- 이어서 PC 쪽의 넷도 받음(`861f5139`, `a4c11aa8`, `1468291e`, `2c182f6a`): 화면 왼쪽에 보관함을 둘 자리, 좋아요 전체를 읽었는지, 모든 탭을 오가는 앞으로 가기, PC의 `WebView`·`MediaDataSource`·`Log` 대역. 폰의 같은 테스트 묶음(385개, 33개)과 PC 테스트 전체 통과.
- 배치 3과 PC 0.5.0까지 받아 이 브랜치가 `h2ucww` @ `430fac96`과 같아짐(Rust 코어 3.12.0 `7c6287a` 포함). 합친 코드에서 돌린 것(클라우드): 폰과 워치 빌드, 폰 단위 2,009개 통과, 화면 동작 77개 중 76개 통과. 그 뒤의 `c454754c`(PC 쪽만)까지 받아 PC 테스트 전체 통과.
  떨어진 하나는 `SearchPeekPageTest.typingShowsTopResultsAfterAPauseAndEnterUsesTheSameAnswer`이고 이 변경 때문이 아님: 따로 돌리면 세 번 중 두 번 통과하고, PC의 `ui/` 변경이 없는 `7c6287a`에서도 일곱 번 중 한 번 똑같이 떨어짐. 그때 재 보니 "Vaundy"를 넣은 뒤 화면 한 번 도는 데 786 ms가 걸려(보통 30 ms) 입력을 멈춘 0.4초가 이미 지나 있었음. 테스트가 실제 시계로 기다리는 탓이라 테스트를 고칠 일이고, 고치지 않고 적어만 둠.
  `yn0kpx`에는 PC의 `ui/` 변경(배치 2·3)이 아직 없음: 다음 폰 빌드 전에 이 브랜치를 합쳐야 함.
- PC 0.6.0까지 받아 이 브랜치가 `h2ucww` @ `c12caa16`과 같아짐(3.13.0 폰 빌드 `4ap90z` @ `32bfd014` 포함). 그 폰 빌드보다 폰에서 달라지는 동작은 `9a3eef64` 하나: Spotify를 처음 연결했을 때 좋아요가 한 쪽(50곡)을 넘지 않으면 1분을 기다리지 않고 바로 통합의 좋아요로 들어옴. 나머지(`SharedLikes`, `HomeRows`, 공용 플레이리스트 화면)는 자리만 옮긴 것.
  돌린 것(클라우드): 폰 단위 테스트에서 둘러보기·플레이리스트·설정·Spotify·YouTube Music 묶음 691개 실패 0(건너뜀 6; `LikedListTest`, `BrowseDataTest` 포함), 통합·곡 고르기·커버 화면 동작 14개 통과, PC 테스트 전체 191개 실패 0. 폰 전체는 다시 돌리지 않음. 실기기는 보지 않음.
  `PcScreensTest.homeBesideThePlayer`가 가끔 떨어지던 것을 고침(14번 중 3번, "LayoutNode … not found in RectList"): Compose가 자리 목록을 창의 스레드에서 스스로 정리하는데 테스트는 화면을 다른 스레드에서 그리고 닫고 있었음. 테스트도 창의 스레드에서 그리게 함(그 뒤 25번 모두 통과). PC 앱은 처음부터 그 스레드에서 그려서 해당 없음.
- 눈에 띈 것(고치지 않음): `look/BackgroundTransition.kt`는 쓰는 곳이 없어 보임.

## 3.10.0 테스트 빌드: 합친 것 (2026-12-22, 브랜치 `claude/project-thread-4ap90z`)

- 3.9.0(`48891b1`) 위에 하나씩: HERO의 스플릿 상단 블러와 와이드 폴드 커버 가로(`e19ab30`. 그 브랜치의 뒤 커밋인 5:5는 사용자가 4:6을 그대로 두어 넣지 않음),
  분할선 모서리(`c9024df`), Rust 코어 RC1(`9dd036b`), 워치 앱 토대(`7f32ec8`), 네트워크 폴더의 나머지(WebDAV, FTP·FTPS, 기기에 저장; `db65e06`, **시험 중**: 사용자에게 서버가 없어 실기기 확인을 부탁하지 않음). 각각 병합 커밋 하나. 겹친 곳은 이 문서와 CLAUDE.md의 승인된 라이브러리 줄뿐(둘 다 남김).
- 네 갈래를 합친 코드에서 돌린 것(클라우드): 단위 테스트 전체, 워치 테스트 9개, `BehaviourTest`, Rust fmt·clippy·테스트 통과. 폰과 워치의 fast APK가 만들어짐(32.96 MB, 2.42 MB).
- 네트워크 폴더까지 합친 뒤에는 네트워크·링크·플레이리스트·내 기기 음악·설정·워치 단위 테스트만 돌림(통과). 나머지는 CI가 돌림.
- `next.yml`의 제한 시간 60 → 80분: 테스트만 40분 넘게 걸리는데 워치 앱과 Rust 크레이트가 더해짐.
- 테스트용 빌드일 뿐이고 main 병합·태그·배포 없음. 정식 배포 전에 play-services-wearable을 다시 물음.
- 폰 앱과 워치 앱은 패키지와 키가 같음(그래야 서로 통함) → **워치 APK를 폰에 설치하면 폰의 테스트 앱을 덮어씀.**
- CI 실행 176(`59cf5a6`) 통과: 단위 2,054개, 동작 검사 994개 실패 0, 52분. 23일 01:35 KST 전달(폰 b176, 워치 b176, 서명 같음). 합친 코드의 에뮬레이터 실행(net-lab 5번)도 서버 12가지에서 실패 0.
- [실기기] 항목은 아래 절들에 있고 결과 대기. 사용자의 워치는 갤럭시 워치7.

## 네트워크 폴더 나머지: WebDAV, FTP, 기기에 저장, 맞물림 (2026-12-22, 브랜치 `claude/project-thread-037n34`, 3.9.0 `48891b1` 위)

사용자 22:27 KST "나 쓸수있는 환경 없어. 일단 webdav랑 ftb랑 캐싱이랑 다 만들어서 줘". 계획 `docs/NETWORK_SOURCES_PLAN.md`(답을 §12에 적음)의 NS4·NS5와 남은 NS3.
남아 있던 열린 질문은 계획의 추천대로 정함(평문 FTP는 서버마다 켤 때만, 인증서는 그 서버만 신뢰, 서버 목록은 링크로 맞춤, 모바일 데이터 기본 끔). 새 라이브러리 없음. VERSION 그대로.

- **방식**(`net/`): `DavFs`/`DavHttp`(https만, Basic·Digest, 다른 호스트로 넘기면 비밀번호를 보내지 않음), `FtpFs`/`FtpList`(FTPS 기본·990 암묵적 TLS·데이터 연결의 TLS 세션 재사용, MLSD 없으면 LIST, UTF-8 모르는 서버는 CP949·Shift_JIS),
  `NetTls`(폰이 모르는 인증서는 거부, 지문을 보고 "이 서버만 신뢰"), SMB는 암호화가 필수인 공유도 됨. 평문 FTP 예외와 인증서 규칙은 CLAUDE.md "보안".
- **훑기**: 도중에 서버가 끊기면 아무것도 지우지 않고 다음에 이어서, 못 읽은 하위 폴더는 전에 찾은 곡 유지, 옮긴 폴더는 파일 크기와 이름으로 이어 줌(2만 곡도 5초 안), 곡 옆 `.lrc`를 기억.
- **기기에 저장**(`NetKeep`): 앨범·아티스트 화면의 첫 칩, 곡 ⋮, 공용 플레이리스트 ⋮. Wi-Fi에서 앱이 살아 있는 동안 한 곡씩, 끊기면 이어서, 남은 공간이 500MB 아래로 내려가게 되면 멈추고 알림. 서버에서 사라져도 남음.
  설정 > 네트워크 폴더에 저장한 곡 수·크기·모두 지우기, "모바일 데이터에서도 재생"(기본 끔).
- **내 기기 음악**: 서버가 있으면 노래·앨범·아티스트 목록 위에 전체/이 기기/네트워크 칩, 서버 곡에 디스크 표시(저장한 곡은 내려받음 표시), 폰에도 있는 곡은 한 줄. 음악 권한이 없어도 서버 곡은 보임.
- **맞물림**: 서버 곡은 어느 기기에서나 같은 id(좋아요 합치기 `PlaylistMerge.song`, 플레이리스트, 넘겨받기), 서버 목록이 Siren 링크로 오감(`link/NetDocs.kt`, 비밀번호·인증서 신뢰 제외. 받은 기기에서 비밀번호를 넣기 전에는 접속을 시도하지 않음),
  `.lrc`가 가사 공급원보다 먼저(`lyrics/FileWords.kt`), 자가 진단에 서버마다 접속·목록·읽기 속도·탐색(`net/NetCheck.kt`, 주소·이름·계정 없음).
- 기존 재생 코드에서 고친 것: `LocalPlayback.kt` 한 줄(자동으로 이어지는 곡에서 겹친 곡 제외). `LocalVoice.kt`는 그대로.
- **진짜 서버로 확인**(`.github/net-lab`): Samba(일반·암호화 필수), Apache(Basic·Digest), nginx, WsgiDAV, vsftpd(평문·FTPS·암묵적), ProFTPD, Pure-FTPd, UTF-8을 모르는 FTP 둘(CP949, Shift_JIS).
  읽기 계층은 이 컨테이너에서 14가지 설정 84개(`NetLabTest`, `NET_LAB`이 없으면 건너뜀), 앱 전체는 R8로 줄인 APK를 GitHub 에뮬레이터(API 35)에서(`net-lab.yml`, `ci/CiNet.kt`):
  서버 설정 12가지에서 확인 214개가 통과. 여는 데 대개 0.2~0.7초(SMB는 1.6초까지), 탐색 뒤 소리까지 0.6~1.4초(SMB는 3.2초까지), 2,500곡 목록 2초쯤, 태그는 1초에 7~20곡. 틀린 비밀번호와 모르는 인증서는 거부.
  재생 중 서버가 사라지면 그 자리에서 멈춰 기다리고(▶는 다시 이음, 다음 곡은 저장한 곡이면 재생), 캐시에 다 받은 곡은 끝까지 재생, 그사이 훑어도 목록이 남음.
  마지막 실행(51095332466)의 실패 3개는 모두 Apache Digest 한 곳의 곡 이름·가수·표지: 훑기가 끝났다는 표시 바로 뒤에 라이브러리가 마지막 목록을 받는데(`LocalLibrary.setNet`, 다른 스레드) `CiNet`이 그 사이에 읽은 것으로 봄(코드로 판단, 재현은 안 함).
  `CiNet`이 목록을 기다리게 고침(고친 뒤에는 다시 돌리지 않음). 3.10.0에 합친 코드 `59cf5a6`에서 돌린 실행(51098514739)은 12가지 모두 실패 0. 앞선 실행의 ProFTPD 목록 실패는 1.3.9에서 따로 떨어진 모듈(mod_ls, mod_xfer)을 시험용 서버가 안 불러온 것.
- 테스트: 단위 2,064개 실패 0, 동작 검사 994개 실패 0(전체 실행 뒤 `NetScannerTest`에 1개를 더했고, 그 뒤로는 바뀐 테스트만 다시 돌림). `YtmSearchOrderTest`가 가끔 실패하던 것은 앞 테스트가 남긴 Compose 실행 예약 때문(바꾸기 전 코드 `48891b1`에서도 그 상태를 만들면 똑같이 실패). `Frames.fresh()`로 고침. 새로 `NetKeepTest`, `NetProtocolTest`, `NetLibraryPageTest`, `FileWordsTest`, `NetLabTest`; `NetScannerTest`, `NetRangeTest`, `NetMusicTest`, `NetSettingsPageTest`, `LocalLibraryTest`, `LinkSyncTest`, `PlaylistMergeTest`에 더함. 지우거나 약하게 한 것 없음.
- **확인 안 된 것**: 실제 NAS(시놀로지, QNAP)와 Windows 공유·IIS, 공유기의 FTP, 실제 폰의 Wi-Fi(신호가 약할 때, 화면이 꺼진 채 오래 재생, Wi-Fi ↔ 모바일 데이터 전환), 안드로이드 17의 로컬 네트워크 권한 창, 두 기기 사이의 서버 목록 맞추기(테스트로만).
  사용자에게 서버가 없으므로 [실기기]는 요청하지 않고, 배포 노트에는 "시험 중"으로 둠.
- 제안만: 다른 앱의 폴더 선택기(SAF) 방식, 서버 곡의 가사 파일을 폰에 있는 곡에도.

## 워치용 Siren 토대 (2026-12-22, 브랜치 `claude/project-thread-t67e59`, 3.9.0 `48891b1` 위)

- 사용자 22:37 KST "워치용 토대 시작". 계획 `docs/WATCH_PLAN.md`. 폰의 Siren을 보고 조작하는 Wear OS 동반 앱(`wear/`). 워치 혼자 재생은 없음. 폰 앱 버전은 올리지 않음.
- 라이브러리: play-services-wearable 20.0.1을 폰과 워치에(카드 22:41 KST "Google 것 넣기"). 소스 비공개라 **정식 배포 전에 다시 물음**.
- 폰 앱에 닿은 곳: `watch/`(새 폴더, 앱과 만나는 곳은 `SirenWatch.kt`의 `PhonePlayer` 하나), 매니페스트의 서비스 하나, 의존성 한 줄,
  `PlayerMenus.kt`의 좋아요 도우미 둘을 `playlist/AppLike.kt`로 옮김(동작 같음). 워치가 묻지 않으면 아무 일도 하지 않음.
- 휴면 모드: 자는 테스트 앱에서는 이 서비스도 꺼짐(`DormantTest`에 더함). 워치가 깨우지 못함.
- 워치 화면은 실제 코드로 그려 보여 줌(`/mnt/project-files/watch/`). 커버 전체(A, 폭 49 %)와 꽉 채움(B) 사이에서 **커버 폭 = 화면 지름의 85 %**로 정함(사용자 23:15 KST "지름의 85퍼센트가 폭이되게". 그 전에 중간인 74.5 %도 그려 봄). 어두운 정도는 둘의 중간.
  자리는 화면 정중앙(23:14 "중앙엔 맞춰", 23:15 "앨범이 네모니까"): 네 모서리가 똑같이 잘림.
- CI `next.yml`: 폰 테스트 빌드 옆에 `siren-watch-<버전>-b<번호>-<커밋>.apk`도 `u1-shots`의 `next/`에 올림(같은 키). 아직 CI에서 돌려 보지 않음. `next-release.yml`은 그대로.
- 크기: 워치 APK 2.4 MB(줄인 테스트 빌드). 폰 테스트 APK 31,665,515 → 32,165,317바이트(+0.5 MB, 앞은 CI b175, 뒤는 클라우드에서 만든 것).
- 테스트: 새로 `WatchWireTest` 6, `WatchDeskTest` 10(폰), `WatchModelTest` 6, `WatchShotTest` 3(워치, 192·216·225·240dp 둥근 화면). 모두 통과.
  폰의 관련 묶음(좋아요, 휴면, 미디어 버튼, 목록 등 11묶음 143개)도 실패 0. 폰 전체 테스트는 여기서 돌리지 않았고 다음 CI 빌드가 돌림.
- [실기기] 대기(사용자 워치는 갤럭시 워치7, 음량은 터치 베젤): ① 워치에 설치되고 폰과 연결되는지 ② 누른 뒤 반응 시간 ③ 가사가 소리와 맞는지 ④ 크라운·베젤 음량(이 휴대폰, 블루투스, Connect 기기) ⑤ 오른쪽으로 밀어 닫기
  ⑥ 폰의 Siren이 뒤에 있을 때 워치에서 재생 시작(Android 12부터의 제한에 걸릴 수 있음) ⑦ 자는 테스트 앱에서 안내 문구가 나오는지 ⑧ 배터리.

## Rust 코어 RC1: 곡 매칭과 가사 규칙 (2026-12-22, 브랜치 `claude/project-thread-my3qea`, 3.8.3 `12bb0df` 위)

사용자 19:57 KST "ㅇㅇ 개시". 화면에 보이는 변화는 없어야 정상. `next/VERSION`은 올리지 않음(3.9.0 다음 빌드에 들어감). 새 검색 화면과 Canvas 파일은 건드리지 않음
(`browse/YtmSearch.kt`만 한 줄: 없어진 인자를 뺌).

- 라이브러리(사용자 카드 21:04 KST "세 개 다 넣기"): regex 1.13.2(regex-syntax 포함), unicode-normalization 0.1.26, quick-xml 0.43.0.
- 옮긴 것: 같은 곡 찾기(`UnifiedPlaylists`, `YtmMatch`, `YtmFallback`, `YtmHandoff`의 규칙, `KanaReading`), 가사(`LyricsText`, `SyncPick`, `MoreSync`, `Ttml`, `Pairs`, `Fill`,
  `Romaji`, `LyricsTitle`, `LyricsBorrow`, `LyricsTimeline`의 규칙). 크레이트 `siren-text`(글자·숫자·org.json 읽기), `siren-match`, `siren-lyrics`, 테스트용 `siren-golden`. 코어 0.2.0.
  앱의 Kotlin은 같은 이름의 껍데기로 남아 코어를 부름(약 2,000줄이 300줄로). 옛 구현과 스위치는 없음.
- 아직 Kotlin: 가사 받아 오기와 응답 읽기(RC5), 저장 형식 `LyricsJson`(RC2), 지금 줄 찾기(`Lyrics.lineAt`, `LyricsTimeline.slot`: 매 프레임 부르는 것이라 경계를 넘지 않음), 한 줄짜리 글자 검사.
- **RC1 목록에서 뺀 것(제안: RC5·RC6에서 그것을 쓰는 코드와 함께)**: `SpotifyMapping`·`SpotifyOpenMap`·`YtmCatalog`의 JSON 읽기, `LinkWire`·`LinkCrypto`·`LinkCode`(암호 라이브러리 승인도 필요).
- 통합 모드 U0의 새 매칭 규칙은 넣지 않음. 답은 이상한 것까지 지금 그대로(`golden/README.md`).
- PC 테스트와 휴대폰에서 답이 갈리던 10개(`노래cover` 등, 정규식의 유니코드 차이)는 이제 어디서나 휴대폰 답. golden의 `onPhone` 칸은 없앰.
- 옛 Kotlin과 나란히 돌린 비교: golden 입력을 무작위로 바꾼 약 390만 건(끝난 뒤 비교용 코드는 지움). 찾아서 고친 것: 끊긴 TTML 파일, 곡 시작 전의 마지막 줄 끝, JSON 숫자의 다른 문자 숫자, TTML 이름 규칙(golden에 5개 추가).
  남긴 차이(실제 곡에서는 나오지 않음): `<?xml …?>` 머리가 깨졌거나 이름공간을 두 번 적거나 `&#0;`이 든 TTML, 다른 문자에 붙은 그리스 문자 Σ의 소문자, 이모지 가운데에서 잘린 로그 글.
- 속도(클라우드 JVM, 최적화한 코어, golden 입력 하나당 경계를 넘는 값 포함): 대부분 전보다 5~40µs 더 걸림(짧은 규칙은 경계를 넘는 값이 전부). 무거운 것은 비슷하거나 빠름:
  TTML 53 → 34µs, Apple 가사 고르기 127 → 70µs, 폴백 곡 고르기 87 → 78µs, 페이지 줄 맞추기 85 → 135µs. 목록에서 곡을 찾을 때는 한 번에 묶어 물음(`sameSongs`). 실기기에서는 재지 않음.
- 크기(릴리스 APK, 서명 전, 같은 컴퓨터): 31,606,247 → 32,389,215바이트, **+782,968바이트(+2.5%)**. `libsiren_ffi.so` 압축 200 → 933KB(풀면 430 → 2,215KB: 정규식 엔진과 유니코드 표가 대부분),
  dex +51KB. R8을 거친 dex에 바인딩 함수가 모두 남은 것을 확인.
- 테스트: 단위 1,905개 실패 0(네트워크 18개 건너뜀. 3.8.3과 같은 수), Rust 65개(golden 49개 파일 포함) 통과, fmt·clippy 깨끗함. 지운 테스트 없음. 없어진 함수를 부르던 6개 파일은 같은 기대값을 남은 함수로 확인.
- 3.9.0(`48891b1`)과 합쳐 본 것(올리지 않음): 코드 충돌 없음(이 파일만 둘 다 남기면 됨). 합친 코드에서 관련 단위 테스트 661개와 동작 테스트 58개 모두 실패 0.
  `SharedCopyPageTest`는 클라우드 세션에서 끝나지 않음: 3.8.3(`12bb0df`)도 같아 환경 문제이고, 합쳐 본 사본에서만 `Frames.pace()`를 먼저 불러(`AlbumPageTest`도) 돌림.
- 클라우드 세션(메모리 15GB)에서 릴리스 빌드와 단위 테스트를 같이 돌리면 테스트 프로세스가 메모리 부족으로 죽음(종료 137). 차례로 돌릴 것.

[실기기] 확인할 것(결과 전에는 RC1 완료 아님):
- [ ] 가사가 전과 같은 줄·같은 시각: 일본어 곡(번역 + 한글 발음), Apple Music의 단어별 가사, 한국어 LRC 곡, 웹 페이지 가사가 붙은 곡, 라이브나 리마스터에 원곡 가사를 빌린 곡
- [ ] 폴백 모드에서 전과 같은 곡이 잡힘(일본어 제목, "Live"·"Remix"가 붙은 곡 포함)
- [ ] 공용 플레이리스트에서 기기 음악과 Spotify 곡이 전과 같이 이어짐, YouTube Music 곡의 "Spotify에서 열기"가 같은 곡
- [ ] 설정 > 정보에 "코어 버전 (Rust)" 0.2.0

## 3.9.1 예정: 스플릿의 HERO에도 상단 블러, 블러는 지금 장면의 것 (2026-12-22, 브랜치 `claude/project-thread-fvl0i9`, 3.9.0 `48891b1` 위)

- 사용자 12-22 22:29 KST(b175, 폴드 울트라 커버와 스플릿, HERO): "접었을땬 상단 블러 둘어가는데 스플릿에선 없네".
- 스플릿 칸(폴드 울트라, 태블릿)과 가사 왼쪽 칸도 바형과 같은 규칙(`ClipPlace.toTitle`의 `seen`): 크기와 좌우 잘림은 그대로, 칸 폭의 6 %(폴드 울트라 스플릿 22dp) 아래로.
  가사 왼쪽 칸은 사용자가 말한 곳은 아니지만 같은 자리 규칙이라 함께 맞춤.
- 커버 스크린샷(2:51, 영상이 검은 장면)에서 상단바 블러만 회색 띠로 떠 보였음: 그 자리가 영상 전체의 평균색(b84, 사용자 12-12 "평균값 블러 하나만")이라서.
  이제 그 띠만 **지금 장면의 맨 위를 위로 뒤집어 블러**한 것(`TopBlur`, 반경 14dp). 재생 중인 `TextureView`를 레이어에 한 번 더 그리는 방식이고 화면을 읽어 오지 않음.
  영상 아래와 플래토 뒤의 앰비언트는 평균색 그대로. 위 빈칸이 넓은 영상(16:9, 사용자 사진)도 그대로(`topBlurK`).
- 재생 중인 영상으로 그리는 경로는 테스트에서 `TextureView`가 그려지지 않아, 임시로 다른 뷰를 넣어 확인(정지 그림과 같음).
- [실기기] 대기: 스플릿에서 상단 블러와 제목 바로 위의 발, 어두운 장면에서 위쪽 띠가 뜨지 않는지, 블러가 영상과 같이 움직이는지, 재생 중 끊김이 없는지.

## 다음 빌드: 와이드 폴드 커버 가로의 HERO는 왼쪽 칸을 채움 (2026-12-22, 브랜치 `claude/project-thread-5lcywt`, `fvl0i9` @ `ad93a7d` 위)

- 사용자 12-22 22:30 KST "폴드8 커버 가로 어떻게 뜨지 지금?" → 3.9.0을 그려 보니 이 화면(751×475dp)에서만 검은 띠가 든 영상이 띠째로 나왔음(그림 210×267dp, 위아래 검정).
  폰 가로는 Canvas를 끄지만 이 화면은 어느 규칙에도 없었음. 채우는 쪽은 사용자가 고른 것이 아니라 코디네이터의 판단(쉽게 되돌림).
- 고침(`CanvasFit.fillsColumn`, `ClipPlace.fillColumn`): 띠를 뺀 그림이 왼쪽 칸을 위에서 아래까지 채우고 좌우를 자름(HERO 한쪽 11.4 %, 정사각 18.4 %가 최대, 16:9는 12 %에서 멈추고 위아래는 블러).
  가사를 열어도 영상은 움직이지 않음. 띠 없는 영상과 다른 화면은 그대로.
- 칸 비율은 4:6 그대로(사용자 카드 12-22 23:37 KST "4:6 그대로"). 사용자가 "이거 4:6이 최적인가?"라고 물어 5:5도 만들어 실제 앱 코드로 나란히 보여 준 뒤의 선택.
  5:5 커밋(`cbf07cb`)은 되돌림. 비교 그림: `/mnt/project-files/fold8/cover-side-46-55/`.
- 돌린 것(클라우드): 배치 테스트 121개와 이 화면의 새 그림 테스트 둘. 단위 전체 1,902개와 `BehaviourTest`(모든 기기 크기)는 5:5를 얹은 `cbf07cb`에서 통과.
- [실기기] 대기: 와이드 폴드 커버를 가로로 들고 HERO, 가사 열고 닫기.

## 3.9.0 테스트 빌드: 합친 것 (2026-12-22, 브랜치 `claude/project-thread-4ap90z`)

- 정식 3.8.3(main `6d384fd`) 위에: 새 검색 화면 S2, 바형 화면의 HERO 자리(`4fcb46b`)(아래 두 절). 테스트용 빌드일 뿐이고, 배포는 사용자가 말할 때.
- [실기기] 항목은 아래 절들에 있고 결과 대기.
- CI 실행 174(`1721834`): 단위 1,901개, 동작 검사 994개 실패 0, 화면 테스트 `SearchPeekPageTest` 1개 실패(APK 없음). 앱이 아니라 테스트 문제:
  CI에서는 Google 추천어가 실제로 답해 친 글자 "V"가 추천어 줄에서 빠지는데(정한 규칙) 있기를 기대했음. 추천어 답을 테스트가 정하게 하고 두 경우를 모두 봄.

## 새 검색 화면 S2 (2026-12-22, 브랜치 `claude/project-thread-4ap90z`)

계획 `docs/SEARCH_REDESIGN_PLAN.md`의 S2. 사용자 "검색중에만 한 목록. 완료후에는 큰 카드", 카드 "B · 가로 선반". 기준은 3.8.1 테스트 빌드 앞의 `ec602c5`.
버전 3.9.0. 새 라이브러리 없음, Spotify 요청 수는 그대로(입력 중의 답을 Enter가 다시 씀).

- **입력 중**: 추천어 2개, 맨 위 결과, 노래 3곡, 앨범(한 소스만 찾을 때는 아티스트도)이 한 목록. 600dp 이상은 추천어·맨 위 결과 옆에 노래.
- **검색 완료**: 큰 카드(커버 색, 재생·셔플), 노래 4곡, "노래 모두 보기", 앨범·아티스트·플레이리스트 가로 선반, 그 아래 전에 있던 팟캐스트·에피소드·오디오북.
  600dp 이상은 카드 옆에 노래, 1000dp 이상(태블릿 가로)은 노래 두 단 8곡. 맨 위 결과는 Spotify·YouTube Music이 직접 고른 것(`topResultsV2`, 없으면 이름이 똑같은 아티스트·앨범, 없으면 첫 곡).
- **필터 한 줄**: 찾을 곳 칩(누르면 전체·내 기기·Spotify·YouTube Music 메뉴)과 종류 칩. 뒤로 가기는 메뉴 → 종류 → 검색 나가기 순서.
- **빈 화면**: 최근 검색어 줄(하나씩 ✕로 지움. 한 단에서는 6개까지), 장르 색 타일 격자. 장르는 사용자 16:43 KST "여기 왜 한줄이지"(3.8.1 스크린샷), 17:34 "ㅇ"로
  한 줄에서 격자로 바꿈: 폰은 두 칸씩 여러 줄, 넓은 화면은 타일이 그 크기에 가깝게 남는 만큼(폴드 울트라 4, 와이드 폴드 가로 5, 태블릿 가로 7). 커버 없음, Spotify 요청 0번 그대로.
- 같은 스크린샷에서 "검색", "최근 검색어", "장르 둘러보기"의 글자가 시작하는 자리가 달랐음(약 26, 19, 23dp) → 23dp에 맞춤(그림에서 재서 1dp 안, `SearchShotTest.checkGenres`).
  검색 화면의 큰 제목만 옮김(`PageFrame(titleStart)`). 홈 등 다른 화면의 큰 제목도 구획 제목보다 약 3dp 안쪽이지만 그대로 둠(제안만).
- 구조: `browse/SearchUi.kt`(무엇을 보일지, 그리기 없음), `SearchLoads.kt`(소스마다 묻기 하나. 입력 중과 완료가 같은 답을 씀), `SearchParts.kt`(그리기). RC5에서 앞의 둘이 코어로 갈 수 있음.
  줄마다 목록의 한 칸이라 화면 밖의 줄과 선반은 만들지 않음(R9). `SearchPeekList.kt`, `ScopeSegments.kt`, YouTube Music 전용 결과 화면(탭 포함)은 지움.
- 같이 고친 버그: 입력 중 목록에서 공용 플레이리스트에 넣을 곡을 고르면 가수가 "노래 · Vaundy"로 저장되던 것(`SearchFlowPageTest`).
- 정한 것(그림에 없던 것): "전체"는 내 기기 + Spotify만(YouTube Music을 합치는 것은 S3라 칩 표시도 둘), 네 곡 중 내 기기 곡은 둘까지(Spotify가 적으면 더), 같은 곡이 두 소스에 있으면 두 줄(합치기는 S3),
  맨 위 결과가 곡이면 재생만(셔플 없음), 동영상 칩은 YouTube Music에서만, 종류 목록은 받은 답 안에서만(Spotify 8개씩. 더 물으면 요청이 늘어남), 불러오는 동안 카드 자리를 비워 둠.
- 테스트: 새로 `SearchUiTest` 9개, `SearchFlowPageTest`, `SearchShotTest`(화면 7종을 실제 화면으로 그림, `SearchMockTest`를 바꾼 것).
  바뀐 배치에 맞춘 단언: `SearchPageTest`(칩 → 메뉴, 실패 문구, 소스 이름표 → 줄마다 표시), `SearchPeekPageTest`(구획 제목 → 큰 카드, 소스 이름표 → 줄 표시),
  `SearchPeekTest`(추천어는 친 말을 뺀 2개), `SearchSpeedTest`(친 말 대신 답의 주인을 봄), `YtmSearchOrderTest`(탭 → 종류 칩, 카드 아래 순서).
  지운 것: `B105PolishTest`의 소스 막대 테스트(그 막대를 지움). 골든 `sources/spotify-web-answer.json` 2개에 맨 위 결과 주소 `siren_top`이 더해짐(나머지 그대로).
- 그림: `/mnt/project-files/search-redesign/s2_1`~`s2_4`.
- [실기기] 대기: ① 폰과 폴드 울트라에서 입력 → Enter 때 목록이 카드로 바뀌는 느낌, 빈 화면이 끼지 않는지 ② 카드의 재생·셔플(아티스트, 앨범, 플레이리스트, YouTube Music 아티스트) ③ 카드 색이 실제 커버에서 어울리는지(밝은 테마 포함)
  ④ 찾을 곳 메뉴와 뒤로 가기 순서 ⑤ 폴드 울트라 분할 화면·와이드 폴드·태블릿의 단 나눔 ⑥ 선반을 빠르게 넘길 때 커버가 뜨는 속도 ⑦ 공용 플레이리스트 "곡 추가" ⑧ 설정 > 디버그 > 검색 속도 숫자를 b170과 비교 ⑨ 빈 화면의 장르 격자와 제목 세 줄의 왼쪽 맞춤.
- 돌린 것(클라우드): 3.8.3 `12bb0df`를 합친 코드에서 단위 테스트 전체 1,901개(실패 0, 건너뜀 18)와 `BehaviourTest` 통과.
  검색 화면 테스트 9묶음과 다른 페이지 10묶음은 3.8.2 `4d6a88a`를 합친 코드에서 통과(3.8.3은 검색 화면 파일을 바꾸지 않음).
- 이 클라우드에서만: `AlbumPageTest`, `SharedCopyPageTest`는 재생 표시의 끝없는 프레임 때문에 끝나지 않아 `Frames.pace()`를 임시로 넣고 돌림(넣은 것은 커밋하지 않음).
  `SharedCopyPageTest`는 손대지 않은 `ec602c5`에서도 7분 안에 안 끝남. CI에서는 끝남.
- 제안만: YouTube Music에 로그인한 사람의 Enter도 입력 중에 받은 로그아웃 답을 그대로 씀(3.8.1도 같음). 개인화된 답을 원하면 검색마다 YouTube 요청이 한 번 늚.

## 3.9.0에 들어간 것: 바형 화면의 HERO는 상단바 자리에 블러, 발은 제목 바로 위까지 (2026-12-22, 브랜치 `claude/project-thread-fvl0i9`, 3.8.3 `12bb0df` 위)

- 사용자 12-22 19:55 KST(b172, 폴드 울트라 커버, HERO): "어차피 짧으니까 위쪽 블러 좀 줘도 될듯", 19:56 "영상크기는 딱 좋고 상단바에 블러 넣어서 제목 바로 위까지 맞추자는거였으".
- 원인: 그림의 발은 제목 위 구분선(618dp)에 있지만 그 위 47dp에 걸쳐 흐려져서, 눈에 끝나 보이는 곳은 595dp쯤이라 제목(글자 위 끝 약 643dp)과 떠 보였음.
- 고침(`ClipPlace.toTitle`의 `seen`, 바형 화면만): **크기와 좌우 잘림은 그대로**(한쪽 11.4 %, 플래토 면을 켜면 13.7 %) 두고 흐림의 절반(화면 폭의 6 %, 23dp)만큼 내림.
  흐림의 가운데가 구분선에 오고 흐림은 제목 글자 위에서 끝남(641dp). 위에 생긴 23dp는 영상 색의 블러, 그 아래 47dp에 걸쳐 그림이 나타남(`Placed.top`, 발과 같은 너비).
- 제목 위 선까지 닿는 띠 영상(정사각까지) 모두 같음. 12 %에서 멈추는 넓은 영상(16:9)과 띠 없는 영상, 다른 화면, 가사 왼쪽 칸은 그대로.
- [실기기] 대기: 폴드 울트라 커버에서 HERO의 위쪽 블러와 상단바, 발이 제목 바로 위에서 끝나 보이는지.

## 3.8.3 공식 배포 준비 (2026-12-22, 브랜치 `claude/project-thread-i2mtph`)

- 사용자 17:50 KST "배포하기 적합해보이는 버전 찾아서 하나만 올리자" → 3.8.2를 골랐다가 17:56 KST "그럼 배포를 3.8.3으로"로 바뀜
  (버튼 아래 구분선을 "재생 중" 줄과의 중앙으로). 하나만 올림(3.7.0 뒤 첫 공식 배포). 앱 코드는 검사를 통과한 3.8.3 테스트 빌드와 같고, 더한 것은
  배포 노트 `docs/release-notes/next-v3.8.3.md`와 그 그림(`docs/readme/`: 사용자의 b170 폴드 울트라 화면 셋, 네트워크 폴더 화면은 테스트가 그린 예시), 이 문서뿐.
- [실기기] 확인됨(3.8.1 b170, 16:39~16:41 KST): 출력 전환("전환 잘 되고"), 폴드 울트라 메인 전체 화면의 HERO.
- [실기기] 확인 안 된 채 나가는 것은 아래 절들에 그대로 대기: 네트워크 폴더(실제 서버와 만난 적 없음, 노트에 적음), 업데이트 알림(정식 앱에서만 돌아 다음 버전에서 처음 확인됨),
  YouTube Music 다음 곡의 출력 유지, 이어폰 뽑기, 3.8.2의 세 가지(상단바 아이콘, 바형 화면 HERO, 키보드 끊김)와 3.8.3의 구분선 위치.
- 정식 앱에 안 보이는 것: 소리 출력 비교, 휴면 모드, 프레임 기록. 보이는 것: 설정 > 디버그의 자가 진단, 검색 속도(프레임 넷은 빠짐), 출력 전환 줄.
- 업데이트 뒤 "새 기능" 화면은 다시 열리지 않음(`d1bc969`).

## 3.8.3: Canvas의 마지막 분할선이 버튼과 그 아래 요소의 중앙에 (2026-12-22, 브랜치 `claude/project-thread-fvl0i9`, 3.8.2 `4d6a88a` 위)

- 사용자 12-22 17:56 KST: "분할선 말인데 버튼 아래보단 그 아래요소와의 중앙점이 더 맞지 않나". 17:56 "그럼 배포를 3.8.3으로"(정식판에 이것만 추가).
- 잰 것(플래토 면 끔): 폴드 울트라 커버에서 ⏯ 아래 끝 822dp, 재생 중 바 손잡이 875dp, 중앙 849dp. 선은 853dp로 중앙 근처였지만 영상은 선 **위** 47dp에
  걸쳐 흐려져서, 눈에 끝나 보이는 곳(흐림의 가운데)은 830dp로 버튼 바로 밑이었음. 분할 칸도 같음(740 / 787, 중앙 764, 보이는 끝 743).
- 고침(`ClipPlace.underButtons`, `linesOf`의 마지막 선): 흐림의 가운데가 중앙에 오게 발을 흐림의 절반만큼 아래로. 아래 요소의 위 끝은 넘지 않음.
  아래 요소 = 재생 중 바의 손잡이(한 줄 바는 커버 그림, 플래토 면을 켜면 유리의 위 끝). 음량 막대를 켜면 그 아래 끝부터. 재생 중 바를 끄면 있을 때와 같은 간격.
- 9:16 영상의 한쪽 잘림: 폴드 울트라 커버 9.3 → 10.2 %(853 → 872dp), 분할 칸 6.7 → 7.8 %(765 → 786dp), 가사 왼쪽 칸 6.9 → 8.0 %. 상한 12 % 그대로.
- 다른 선(제목 위, 아티스트 아래, 음질 줄 아래)은 그대로. [실기기] 대기: 커버·분할 칸에서 영상이 버튼과 재생 중 바의 중앙에서 끝나 보이는지.

## 3.8.3 테스트 빌드 겸 정식 배포 후보: 합친 것 (2026-12-22, 브랜치 `claude/project-thread-tdik4h`)

- 사용자 12-22 17:50 KST "배포하기 적합해보이는 버전 찾아서 하나만 올리자", 17:56 "그럼 배포를 3.8.3으로". 3.8.2는 따로 내지 않음(CI 실행 171에서 멈춤, 아래).
- 3.8.1 b170(`010c00c`) 위에: 키보드가 올라올 때의 하단 바와 검색 속도 화면(`901b378`), 상단바 아이콘(`6032649`), HERO의 바형 화면과 가사 왼쪽 칸(`983f513`),
  Canvas 마지막 분할선(`9d231ed`), "새 기능" 화면이 옛 카드로 다시 열리지 않음(`d1bc969`: 화면의 버전은 앱이 아니라 카드의 버전 3.7. 새 카드를 넣을 때 `News.CURRENT`를 올림).
  HERO의 가사 왼쪽 칸(`983f513`)은 사용자가 말하지 않은 것이라 따로 되돌릴 수 있음. 새 검색 화면(S2)은 없음.
- CI 실행 171(3.8.2, `4d6a88a`): 단위 1,904개 실패 0, 동작 검사 994개 중 CV12(폰) 1개 실패, APK 없음. 앱 문제가 아니라 검사가 바뀌기 전 자리(파일 통째로)를 기대 →
  화면 치수에서 바로 셈한 새 자리(맨 위부터 제목 위 구분선, 좌우 잘림)로 바꾸고 왼쪽과 폭도 봄(`26f22a0`).
- CI 실행 172(`12bb0df`) 통과: 단위 1,905개, 동작 검사 994개 실패 0. 공식 시험 빌드(`next-release.yml` 실행 40, `60b18ad`)도 통과.
- [실기기] 항목은 아래 절들에 있고 결과 대기.

## 3.8.2에 들어간 것: 키보드가 올라올 때의 끊김, 검색 속도 화면이 더 적는 것 (2026-12-22, 브랜치 `claude/project-thread-tdik4h`, b170 위)

- 실기기(b170, 폴드 울트라 커버, LTE): 키보드가 올라오는 1초에 8/120(최대 41 ms, 16:42), 다시 38/120(최대 100 ms, 16:44). Enter → 첫 줄 Spotify 1016 ms,
  YouTube Music 1017 ms, YouTube Music 곡 누름 → 218 ms.
- **잰 것(클라우드 JVM, 실제 앱 화면)**: 검색 탭을 열면 알약이 검색창으로 바뀌는 280 ms 동안 하단 바 전체를 매 프레임 다시 만듦(처음 1초 60프레임 중 19번).
  키보드가 바로 그때 올라옴. R8의 "하단 바 다시 만들기 0번"은 바뀜이 끝난 뒤에 키보드를 올려서 잰 것이라 이 겹침을 놓쳤음.
- 고침(`ui/BottomBar.kt`): 바뀌는 정도를 그릴 때만 읽음 → 19번이 1번. 올라오는 동안 프레임 하나의 메인 스레드 일이 JVM에서 약 2~3 ms → 1~2 ms. 모양과 시간은 그대로.
- **추정**: 38프레임의 전부가 이것인지는 모름. 100 ms 한 번은 이것으로 설명되지 않음(후보: 처음 여는 화면의 코드 준비, 키보드를 부르는 일, 흐림의 GPU, 화면 주사율이 스스로 내려감).
- 그래서 검색 속도 화면과 자가진단이 더 적음: 가장 긴 프레임이 나온 때, 화면이 그린 속도(Hz), 한 프레임을 넘긴 횟수와 최대를 넷으로(시작 대기·화면 만들기·그리기 넘기기·GPU,
  `FrameStats.between`), 그때 화면(처음/다시, 이전 결과/빈 화면, 재생 중/멈춤), 그 전 기록들. 정식판에서는 프레임 기록이 없어 넷은 안 보임.
- **218 ms는 "처음 받는 곡"의 시간이라고 말할 수 없음**: 재생 중인 곡의 다음 곡은 이미 열어 두고(`prepareNext`), 한 번 틀었던 곡의 주소도 기억하는데 화면이 그것을 구별하지 않았음.
  처음 받는 곡은 주소 요청과 512 KB 확인이 끝나야 시작함. 재는 끝도 소리가 아니라 플레이어가 준비된 때. 이제 곡마다 "(주소 준비됨)" / "(처음 받음)"을 최근 3곡 적음.
  Q4(첫 곡 미리 준비)는 "(처음 받음)" 숫자를 보고 정함.
- 테스트: `SearchStillTest`(탭을 여는 순간부터 키보드가 올라올 때, 옛 코드에서 실패하는 것 확인), `SearchTraceTest` 2개, `FrameStatsTest` 1개. 관련 단위·동작 테스트와 `BehaviourTest` 통과.
- 제안만: 앱 자체의 기준 프로필(baseline profile)이 없어 새로 설치한 직후에는 화면이 처음 열릴 때 느릴 수 있음.
- [실기기] 대기: 검색 탭을 세 번 열고(빈 화면, 이전 결과가 있을 때) 검색 속도 화면 스크린샷, 처음 트는 YouTube Music 곡 2~3개.

## 3.8.2에 들어간 것: 안쪽 화면의 상단바 아이콘이 검정으로 남음 (2026-12-22, 브랜치 `claude/project-thread-zgpswd`, `ec602c5` 위)

- 증상(b170 폴드 울트라 화면 사진, 코디네이터가 발견): 안쪽 화면에서 ⋮은 흰색이고 베일도 깔리는데 시스템 아이콘만 검정. 커버 화면은 맞음.
- 원인: `enableEdgeToEdge()`가 창에 넣어 둔 보이지 않는 뷰가 화면 구성이 바뀔 때마다(펴기, 접기, 돌리기) 아이콘 색을 **폰의 테마**대로 다시 씀.
  `StatusInk.Apply`는 원하는 값이 바뀔 때만 써서, 값이 그대로면 되돌려진 색이 남음. 접었다 펼 때 값이 잠깐 바뀌면 우연히 맞기도 함.
- 고침: 그 뷰가 색을 정할 때 `StatusInk`에 묻게 함(`StatusInk.barStyles`). 아이콘 색을 쓰는 두 곳이 늘 같은 값을 씀. 내비게이션 바도 같음(앱 테마).
- 테스트: `ui/StatusInkWindowTest` 2개. 실제 `MainActivity`를 펴고 돌리고 접으며 **창에 들어간 색**을 봄. b170 코드에서는 둘 다 실패.
- [실기기, 확인 전] 폴드 울트라, 라이트 테마, 어두운 커버나 Canvas: ① 커버 화면에서 플레이어를 연 채 펴기 ② 안쪽에서 돌리기 ③ 스플릿과 전체 화면에서 아이콘이 흰색.

## 3.8.2에 들어간 것: 검은 띠를 잘라 낸 Canvas가 바형 화면에서 제목 위 구분선까지 (2026-12-22, 브랜치 `claude/project-thread-fvl0i9`, 3.8.1 `010c00c` 위)

- 사용자 12-22 16:41 KST(3.8.1 b170, 폴드 울트라 커버의 HERO): "hero는 되긴 하는데 바형에서도 3:4로 하기보다던 구분선에 제목 위까진 븥여야할듯".
  폴드 울트라 메인 전체 화면의 HERO는 [실기기] 확인됨. 바형 화면에서 띠까지 통째로 보여 주던 12-07 결정("커버는 자르지 않고")을 바꿈.
- 바형 폰과 폴드 울트라 커버(`WindowKind.PHONE`)에서 띠 있는 영상은 그림만 화면 맨 위 ~ 제목 위 구분선(플래토 위쪽)을 채우고 좌우를 자름
  (`ClipPlace.toTitle`). 한쪽에서 잘리는 양: HERO 11.4 %(플래토 면을 켜면 13.7 %), 폰 360~412dp에서 0~8.9 %, 정사각형 18.4 %(20.2 %).
  정사각형보다 넓은 그림은 한쪽 12 %까지만 키우고 남는 자리는 "영상 세로 위치" 설정대로. 짧은 폰에서 이미 선을 지나는 그림은 보통 영상의 규칙.
- 따로 뺄 수 있는 커밋(사용자가 말한 것은 아님, 세 번째 스크린샷): 폴드 울트라 메인 가사 2단의 왼쪽 칸도 제목 위 구분선까지, 457 → 575dp.
  HERO 한쪽 10.2 %, 분할 칸처럼 최대 12 %. 자르지 않아도 선까지 닿는 창(메인을 눕힌 것, 태블릿)은 그대로.
- 띠 없는 영상, 와이드 폴드 커버, 옆으로 눕힌 폰은 그대로.
- 테스트: `CanvasLinesTest` 1개, 화면 렌더 `CanvasEdgeBandedCoverTest`, 가사 2단은 각각 1개씩 더. [실기기] 대기: 폴드 울트라 커버의 HERO, 그 위 가사 미리보기가 잘 읽히는지.

## 3.8.1 아이콘 색·폴백·이어폰·가사 (2026-12-22)

- 사용자 "ㅇㅇ"(코디네이터가 정리한 목록 1~4번). 브랜치 `claude/project-thread-zgpswd`(3.8.0 위, 골든 브랜치 `fjb2do` 포함). 버전은 안 올림: 3.8.1 테스트 빌드에 합칠 때.

### 폴백 모드: "Single Version" · "Original Mix" 원곡

- `YtmFallback.otherVersion`: 괄호 안이나 " - " 뒤가 통째로 "발매된 그대로"라는 말일 때만(single / album / original + version, ver, mix, edit …) 다른 버전으로 보지 않음.
  리믹스, 라이브, 커버, 사람 이름이 붙은 mix, "Extended Mix" 등은 전처럼 거름.
- 테스트: `YtmFallbackTest.theOriginalWithItsReleasesNameIsTheSong`(받을 것과 거를 것 목록).
- 바꾼 골든: `match/fallback-version.json` 3개("Song - Single Version", "Song (Original Mix)", "Song - Album Ver." → 다른 버전 아님).

### 가운데에 시각이 하나 더 있는 가사 줄

- `LyricsText.parse`: 줄 맨 앞에 이어진 시각만 그 줄이 불리는 때로 봄. 가운데·끝의 시각은 글자에서 지우고 줄은 온전히 둠. 단어 시각으로 쓰지는 않음(파일 하나가
  단어별 가사로 잘못 순위에 오르지 않게). 단어별 LRC에서 첫 단어 시각 앞의 글자도 줄의 시각부터 불리는 첫 단어로 살림("v1:" 같은 가수 표시는 뺌).
- 테스트: `lyrics/LrcMidTimeTest` 5개.
- 바꾼 골든: `lyrics/lrc.json` 2개(위 두 경우), `lyrics/any.json` 1개("four": 모르는 JSON 모양을 LRC로 읽은 것. 전에도 지금도 쓸 수 없는 답이고, 같은 줄이 세 번 나오던 것이 한 줄이 됨).

### 이어폰을 뽑으면 Spotify도 멈춤 (AUDIO_OUTPUT_PLAN O5)

- 계획서 3.3 ⑥의 "Spotify 곡은 멈추지 않음"은 **코드와 달랐음**: `PlayRouter.onNoisy`가 이미 멈추고 있었음(`UnplugTest`). 실제로 비어 있던 곳:
  부드러운 일시정지가 켜져 있으면 스피커로 소리가 새면서 서서히 멈췄고, Siren 안에서 출력을 바꿔도 멈출 수 있었음.
- `SpotifyPlayback.pauseHere`: 이 폰의 Siren에서 재생 중일 때만, 페이드 없이 바로 멈춤(다시 재생되는 일 없음). 다른 Connect 기기나 다른 Siren을 조종 중이면 그대로 둠.
- `LocalRoutes.switching`: Siren에서 고른 지 4초 안이고 고른 출력이 아직 목록에 있으면 뽑힌 것으로 보지 않음(Spotify, 내 기기 음악, YouTube Music 모두).
- 테스트: `playback/UnplugAppTest` 5개(앱 전체에 실제 시스템 신호를 보냄).

### 플레이어 위 아이콘 색

- 사용자(폴드 울트라 분할 화면 스크린샷): 짙은 보라 플레이어 위에서 상단바 아이콘과 ⋮가 검정. 원인: 영상이나 가사 화면이 아니면 앱 테마만 보고 정했고(라이트 테마 = 검정),
  분할 화면에서는 플레이어가 아예 말하지 않았음(`StatusInk`).
- `ui/TopLight`: 화면을 그리는 `Stage`로 아이콘 뒤 자리만 아주 작게 한 번 더 그려 평균 밝기를 잼(배경, 미러, 커버, 그 위 Canvas의 정지 화면). 곡이 바뀔 때(전환 중간),
  움직임이 멈춘 뒤, 배경이 만들어진 뒤에만 잼. 밝기 0.3(흰색 대비 3:1) 위면 검정. 두 테마 모두. 상단바와 ⋮는 따로 잼.
  가사 화면은 전처럼 흰색. Canvas는 재생 중 프레임이 아니라 정지 화면 기준.
- **분할 화면의 한계**: Android는 창 하나의 상단바 아이콘을 한 색으로만 그림. 배터리·시계가 있는 오른쪽, 곧 플레이어를 따르고, 흰 아이콘 밑의 밝은 창에는 위쪽에만
  옅은 막(탐색 창 0.30, 밝은 커버 0.46)을 깖. 두 창이 다 밝을 때만 검정.
- 테스트: `ui/TopLightShotTest` 7개(실제 플레이어 화면: 분할·폰·전체, 두 테마, 곡 넘김, Canvas), `StatusInkTest`에 2개.
- 실기기에서 잰 것은 아직 없음(잴 때 걸리는 시간 포함).

- [실기기] 대기: 분할 화면·폰에서 상단바 아이콘과 ⋮ 색(짙은 커버, 밝은 커버, Canvas, 곡 넘길 때), 분할 화면 탐색 창 위쪽의 옅은 막, Spotify 재생 중 이어폰을 뽑을 때 바로
  멈추는지, Siren에서 출력을 바꿀 때 안 멈추는지.

## 3.8.1 테스트 빌드: 합친 것 (2026-12-22, 브랜치 `claude/project-thread-tdik4h`)

- 검색 속도(아래 절) 위에 차례로, 병합 커밋 하나씩: 3.8.0 최종 `3669479`(b167), HERO Canvas 폭 `18f69e6`, Rust 코어 RC0 `49da71e`.
  "아이콘 색·폴백·이어폰 뽑기·가사" 수정 `406e0c4`, 홈 하단바 정리 `9597e20`.
- CI 실행 168은 단위 1,897개와 동작 검사 994개 실패 0이었지만 동작 테스트 JVM 하나가 중간에 죽어(`JniConstants: Class not found: java/nio/LongBuffer`,
  실행 164와 같음, 어느 클래스인지는 로그에 없음) APK가 안 올라감 → 첫 그림을 테스트 스레드에서 읽는 예방 코드를 모든 동작 테스트로 넓힘(`Frames.firstPicture`).
- CI 실행 169는 단위 1,897개 중 1개 실패(`TopLightShotTest.splitViewOnALightCover`), 동작 검사 994개 실패 0. 테스트 쪽 문제: 앞 테스트의 화면이 닫히지 않고 남아 있다가, 느린 기계에서
  늦게 온 배경에 다시 그려지며 상단바 아이콘 색을 덮어씀(작업 스레드를 붙잡아 재현하고, 화면을 닫으면 사라지는 것 확인). 앱에는 화면이 하나뿐이고, 배경이 늦어도 색은 맞음 → 테스트가 끝나면 화면을 닫음.
- 실행 170 통과(단위 1,897개, 동작 검사 994개 실패 0). 테스트용 빌드 `siren-3.8.1-b170-010c00c.apk`. [실기기] 항목은 각 절에 있고 결과 대기.
- 충돌은 목록·문서뿐: `next/build.gradle.kts`(테스트 목록, 라이브러리: smbj와 JNA 둘 다), `proguard-rules.pro`, `CLAUDE.md` 승인 라이브러리 줄, `SettingsPages.kt`의 화면 목록.
- 합치기 전 검색 속도 브랜치: 단위 1,734개, 동작 40개(창 4종의 검사 994개). 실패 2개는 고침: 장르가 한 줄이 된 `BrowseShotTest` 기준, 재생 중 하단 바 시계가 끼어들던 새 `SearchStillTest`.

## 3.8.1 검색 속도 손질 S0 + S1 (2026-12-22, 브랜치 `claude/project-thread-tdik4h`)

계획 `docs/SEARCH_REDESIGN_PLAN.md`의 "첫 빌드 지시: S0 + S1". 지금 화면 그대로 속도만(새 화면 S2는 다음 빌드). 기준은 3.8.0 통합 브랜치(`037n34` @2155a75)
+ 계획 브랜치. 항목마다 커밋 하나, 새 라이브러리 없음.

- S0 속도 재기: `browse/SearchTrace.kt`(글자 → 추천어·미리보기, Enter → 결과, 누름 → 소리, 요청 수, 키보드가 올라오는 1초의 놓친 프레임).
  설정 > 디버그 > "검색 속도" 화면(사용자가 스크린샷으로 봄)과 자가진단 "search times" 줄. 친 글자는 남기지 않고 글자 수만.
- R7: 빈 검색 화면의 장르는 가로 한 줄, 색만(커버 없음). 화면을 열 때 Spotify 검색 11번 → 0번.
- R1: 결과 위에서 글자를 고치면 새 미리보기가 올 때까지 이전 결과가 흐리게 남음(전에는 통째로 사라짐).
- R6: YouTube Music 미리보기 곡을 누르면 바로 재생(전에는 검색만 보내서 두 번 눌러야 했음).
- R5: 누른 YouTube Music 곡은 바로 재생 표시, 하단 바 제목·커버도 바로. 곡을 미리 준비하는 것은 하지 않음(카드: 재 보고 결정). 문구 `ytm_opening` 삭제.
- R4: YouTube Music 검색의 요청 두 개(전체, 노래)를 동시에. 먼저 온 전체 답을 보여 주고 노래 답이 오면 채움.
- R12: Enter 검색만 웹 플레이어를 1.5초까지 기다리고 그 뒤 개발자 API(카드). 미리보기와 다른 화면은 8초 그대로. 개발자 API가 대기·한도 중이면 넘어가지 않음.
- R3: 개발자 API로 갈 미리보기는 600 ms 뒤(웹 플레이어가 떠 있으면 400 ms 그대로). 앞 글자의 보관된 답에 지금 글자와 맞는 줄(제목·가수)이
  5개 이상이면 묻지 않고 그 줄을 보여 줌. "Vaundy"를 천천히 치면 검색 5번 → 1번. Enter는 항상 온전한 검색.
- R8: 검색 탭에서 키보드를 포커스와 함께 바로 부름(`delay(120)` 삭제). 키보드 높이는 배치할 때만 읽음(`FootPadding`, 하단 바는 `offset`):
  올라오는 동안 페이지·하단 바 다시 만들기 0번(전에는 프레임마다).
- R10: 친 글자는 검색창만 읽음(전에는 하단 바 전체). 내 기기 검색은 전용 스레드에서 마지막 글자 것만(`LocalLibrary.find`).
- R11: 그림 대기열에서 화면을 떠난 줄의 것은 아직 시작 전이면 뺌(`Images.cancel`). 나머지 순서는 그대로.
- Spotify 요청 수는 어디서도 늘지 않음. 예외는 R12의 앱을 막 켠 직후 Enter 한 번(+1, 카드로 정한 것).
- 테스트: 새 `SearchTraceTest`, `SearchWebWaitTest`, `ImagesQueueTest`(단위), `SearchSpeedTest`(계획의 `SearchSpeedProbeTest`를 통과 기준으로 바꿈),
  `YtmTapTest`, `SearchStillTest`(동작), 기존 `SearchPeekTest`·`YtmCatalogTest`·`LocalLibraryTest`에 추가. 장르 격자 때문에 고친 기존 확인은
  `BrowseShotTest`의 검색 페이지 한 줄뿐: 그려진 비율 기준 0.12 → 0.1(격자가 한 줄이 되어 0.113, 줄이 없으면 0.004라 여전히 걸러짐).
- [실기기] 대기: ① 설정 > 디버그 > 검색 속도 화면 스크린샷(Q4 "곡 미리 준비"를 이 숫자로 정함) ② 폰·폴드 울트라에서 키보드가 끊김 없이 올라오는지
  ③ 결과 위에서 글자를 고쳐도 비지 않는지 ④ YouTube Music 곡을 누르면 바로 표시되는지, 소리까지 걸리는 시간 ⑤ 앱을 막 켠 직후 Enter 검색.

## 3.8.1 다음 테스트 빌드에 들어갈 것: 하단 바 밑 정리 "가" (2026-12-22, 브랜치 `claude/project-thread-f1za63`, `d4c795d` 위)

- 신고(폴드 울트라 분할 화면 홈): 카드 글자("Imagine Dragons", "Kenshi Yonezu")가 떠 있는 하단 바 밑과 옆으로 보임. 시안 카드에서 사용자가
  12-22 11:17 KST "가 · 바 밑만 정리" 선택. 지시서와 시안: 프로젝트 파일 `bottom-bar-edge/BOTTOM_EDGE_PLAN.md`, 전후 그림 `bottom-bar-edge/result/before_after.jpg`.
- 고침: `browse/Frame.kt`의 `PageFrame`이 머리 쪽 바(`PageBar`)와 같은 방식으로 발 쪽에도 페이지 자신의 배경과 워시를 한 번 더 깖(`PageFoot`).
  필 윗변 6dp 아래에서 시작해 아랫변 8dp 위에서 완전히 배경, 그 아래 틈은 배경만. 스크롤 목록이 있는 페이지는 모두 `PageFrame`을 지나므로 전부 적용.
- 하단 바의 모양·흐림·위치, 폰의 재생 바는 그대로. 새 흐림 영역 없음. 레이어는 화면 전체가 아니라 발 쪽 띠만큼만(지시서와 다른 점, 결과 그림은 같음).
- 위치는 하단 바와 같은 값으로 계산: 접힘 값을 `rememberBarFold` 하나로 올려 바와 페이지가 같이 쓰고(`BottomBar`의 `folded` 인자가 `fold`로 바뀜),
  `Dock.pillPlace` → `LocalPillPlace`로 내려 줌. 접힘·키보드 높이는 배치·그리기 때만 읽어 페이지를 다시 만들지 않음. 바가 없는 곳은 그리지 않음.
- 테스트: `PageFootTest`(색 있는 목록의 픽셀: 폰, 접힘 0.25~1, 키보드, 분할 칸, 워시, 태블릿 줄, 마지막 줄), `PageFootShellTest`(실제 앱: 접히는 매 프레임과
  키보드 8단계에서 경계가 필을 따라감, 틈에 글자·커버 없음). 받침을 끄면 둘 다 실패하는 것을 확인. 둘 다 동작 묶음(테스트마다 새 JVM)에서 돎.
  전체 결과: 단위 1,768개 실패 없음(그중 18개는 원래 건너뜀), 동작 49개(창 4종의 검사 994개) 통과. `folded` → `fold`로 부르는 방법만 바뀐 기존 테스트:
  `AppShellShotTest`, `TouchThroughTest`, `SearchMockTest`(확인 내용은 그대로).
- 스크롤 부담이 늘지 않는다는 것은 코드로 본 판단이고 기기에서 잰 값은 없음.
- [실기기] 대기: ① 폴드 울트라 분할 화면 홈에서 바 밑과 옆에 글자가 없는지 ② 폰에서 재생 바가 펼쳐진 때와 스크롤해 접힌 때 ③ 밝은·어두운 테마
  ④ 스크롤이 전보다 무겁지 않은지 ⑤ 검색 탭에서 키보드가 올라온 때.

## 3.8.1에 들어갈 것: 검은 띠를 잘라 낸 Canvas가 메인 전체 화면을 채움 (2026-12-22, 브랜치 `claude/project-thread-fvl0i9`, 3.8.0 `3669479` 위)

- 사용자 12-22 10:14 KST(폴드 울트라 메인, Vaundy HERO): "hero는 자르고 나면 거의 풀스크린인데 이렇게 나옴".
- 원인: HERO 파일은 1080×2340이고 띠를 뺀 그림은 1080×1317. 상자는 그림 비율을 따르고 있었지만, 띠 있는 영상은 "플래토 위에 전부 보임"
  규칙(2.0.3 C3)이라 플래토 폭 544dp가 상한이 됨. 3.7.3의 3:4 폭은 띠 없는 영상에만 적용되던 것.
- 고침(`ClipPlace.nearlyFull`): 창 폭으로 놓은 그림의 발이 마지막 구분선을 지나면 보통 영상처럼 자기 비율로 놓음 → 750×915dp, 아래 4.7 %만 화면 밖.
  정사각형처럼 짧은 그림은 그대로 플래토 위에 전부 보임. 보통 세로 영상의 3:4도 그대로.
- 같이 고친 것: 분할이 없는 창(와이드 폴드 메인 세로, 태블릿 세로)이 `expand` 0에서 분할로 여겨지던 것(`Rest.split`), 분할 칸에서 좌우 8dp 틈(90 % 이상이면 채움).
  폴드 울트라 분할 화면과 가사 2단은 이미 칸 폭을 채우고 있어 그대로.
- 테스트: `CanvasLinesTest` 2개, 실제 화면 렌더 `CanvasEdgeBandedTest`. [실기기] 대기: HERO 전체 화면 폭, 분할 ↔ 전체 화면 전환.

## 3.8.0 테스트 빌드: 합친 것 (2026-12-22, 브랜치 `claude/project-thread-037n34`)

- 음악 서버(아래 절) 위에 차례로: 3.7.2 `441c60a`, 업데이트 알림 `5f84f07`, 테스트 앱 휴면 모드 `d83d1c8`, 3.7.3 `9582973`(+테스트 `4eae406`),
  분할 화면 경계 둥근 모서리 `ecb0cf1`, 3.7.4 출력 전환 `10fed4a`.
- 맞물린 곳: 서버 색인 읽기·훑기는 `dormant.whenAwake`에서 시작, 사용자가 시작한 훑기 중에는 휴면하지 않음(`NetMusic.scanningForUser` →
  `restHost.held`), 업데이트 확인 예약은 `Dormant.jobs`, 서버 곡도 고른 출력으로 나감(`LocalVoice.sourced`).
- [실기기] 대기: 네트워크 폴더(PC 공유 폴더), 재생 캐시, 휴면 모드, 분할 화면 모서리(Canvas 재생 중, 손잡이로 전체 화면 왕복), 출력 전환.

## 음악 서버(NAS·PC 공유 폴더) NS0 + SMB (2026-12-22, 브랜치 `claude/project-thread-037n34`)

계획 `docs/NETWORK_SOURCES_PLAN.md`(브랜치 `claude/project-thread-0w0ljd`), 사용자 "서버 진도". `main` + 3.7.1 계획 문서(78n34x)에서 시작.

- 새 패키지 `net/`: `NetFs`(list·stat·read 세 동작) + `SmbFs`(smbj, SMB 2/3만, 계정이면 서명 필수, 서버가 주면 SMB 3 암호화),
  `NetSources`(서버 목록 prefs JSON `net_servers`, 비밀번호는 `SecureVault` `net_password_<id>`), `NetScanner`(두 단계: 목록 → 태그,
  증분, 옮긴 파일은 이름+크기로, 이름 바뀐 파일은 태그+크기+길이로 같은 키 유지), `NetIndex`(filesDir/net/<id>/index.json),
  `NetSongs`(곡 id `local:net.<서버>.<키>`, 앨범 키 `lalbumn:<서버>:<해시>`, 태그 없으면 파일·폴더 이름, CD1/Disc 2 폴더 합침),
  `NetRange`/`NetDataSource`(512 KB 조각, 6개 미리 받기, 끊기면 4번 재시도), `NetArt`(filesDir/netart, 처음 보일 때 폴더 그림 → 내장 그림, 1200px JPEG 92),
  `NetMusic`(앱 쪽: 시작 때 저장된 색인 → 곡 표시, 하루 지난 서버는 다시 훑기, 재생·음질·ReplayGain 바이트, 커버 만들기).
- 붙인 곳: `LocalSong.net`·`streamed`, `LocalLibrary.setNet`(폰 곡과 합쳐 최신순, 권한 없어도 서버 곡은 보임), `LocalArt`(netart 파일 허용,
  없으면 서버에서 만듦), `LocalVoice.openNet`·`LocalQuality.read(MediaDataSource)`, `ReplayGain.loadNet`, `LocalPlayback`(스트림 곡 재시도·멈춤을
  서버 곡에도, 대기열 저장 토큰 `n:`), `SirenApp`(서버 색인을 먼저 읽고 폰 곡 읽기 → 대기열 복원).
- 아직 없음: 보관함의 서버 표시·거르기 칩, "기기에 저장"(NS3의 나머지), 좋아요·링크(NS4), WebDAV·FTP(NS5). [실기기] 확인은 NS2 뒤 첫 테스트 빌드에서(Windows 공유 폴더).
- 테스트: `net/` 7개 클래스 44개(가짜 서버 `FakeFs`), 기존 `local/` 74개 그대로 통과. 전체 단위 테스트 1,640개 실패 0(동작 테스트 묶음 제외).
- NS2(`settings/NetSettings.kt`): 설정 > 일반 > 내 기기 음악 묶음의 "네트워크 폴더" → 서버 목록(훑기 상태) + 서버 추가.
  서버 화면: 주소(`\\PC\공유\폴더`, `smb://`), 이름, 사용자(`도메인\사용자` 가능, 비우면 손님), 비밀번호(저장돼 있으면 비워 두면 유지),
  연결 확인 → 서버 폴더를 열어 음악 폴더 추가(고른 폴더 누르면 빠짐), 저장(바로 훑기), 다시 훑기, 지우기(두 번 눌러). 화면 테스트 5개.
- NS3 재생 캐시(사용자 카드 12-22 08:14 KST "캐시 켬, 기본 1GB"): `net/NetCache.kt`. 재생 중인 곡과 다음 곡을 `cacheDir/netcache`에 통째로 받음
  (한 번에 하나, 끊기면 멈춘 곳부터, 넘긴 곡은 버림). 상한은 설정 > 네트워크 폴더 > 재생 캐시(끔·512 MB·1·2·4·8 GB, pref `net_cache_mb`)와 "캐시 비우기".
  오래 안 들은 곡부터 지움, 폰에 300 MB는 남김, 서버를 지우면 그 서버 곡도 지움. 사용자 서버의 파일만 대상이고 YouTube Music 곡은 그대로 메모리만 씀.
- 서버가 없을 때(집 밖): `net/NetReach.kt`. Wi-Fi·유선·VPN이면 서버 포트에 1.5초 연결로 확인해 30초 사용, 모바일 데이터만이면 묻지 않고 없음으로 봄.
  곡은 목록·대기열에서 흐리게(캐시에 있는 곡은 그대로), 누르면 안내, 다음 곡·이전 곡·셔플·자동 재생·공용 플레이리스트에서 건너뜀(`LocalPlayback.playable`).
  재생 중에 끊긴 곡은 전처럼 그 자리에서 한 번 다시 열고, 안 되면 멈춰 기다림(다음 곡으로 넘기지 않음).
- 안드로이드 17 로컬 네트워크 권한(`ACCESS_LOCAL_NETWORK`): 서버 화면의 "연결 확인"·"저장"을 처음 누를 때 물음. 서버가 있는데 권한이 꺼져 있으면
  네트워크 폴더 목록 위에 "로컬 네트워크 접근 허용" 줄이 보이고, 허용하면 다시 훑음.
- 3.7.2(`441c60a`)를 합침. 충돌은 `LocalArt.load` 한 곳(서버 앨범 그림과 Apple 움직이는 커버의 첫 그림 폴더를 둘 다 허용).
- 테스트 도구: 앞 테스트가 남긴 Compose 디스패처 때문에 화면 테스트가 순서에 따라 실패하던 것 → `SettingsRegroupTest`의 해결 코드를 `ui/Frames.fresh()`로 옮겨 같이 씀.
- APK 크기(릴리스, 서명 전, 이 클라우드에서 같은 방법으로): 기준 `1578a17` 28,971,338 B → 이 브랜치 30,890,513 B, **+1.9 MB**(계획 추정 1.5~3 MB 안).
  R8은 mbassador의 쓰지 않는 EL 필터(`javax.el`) 때문에 처음에 실패해서 `-dontwarn javax.el.**`를 넣음.

## Rust 코어 RC0: 뼈대 (2026-12-22, 브랜치 `claude/project-thread-ubu643`, 3.7.2 @441c60a + 계획 문서 9b55cc1 위)

`docs/RUST_PC_PLAN.md` §9의 RC0만. 앱의 동작은 그대로, Kotlin 로직은 옮기지 않음. `next/VERSION`은 올리지 않음(3.7.2).

- `core/`: cargo 작업 공간 하나, 크레이트 `siren-ffi` 하나(코어 버전 0.1.0). 내보내는 것: `coreVersion()`, 시험용 WAV 만들기·읽기(`WavFile`), AAudio 출력(`AaudioPlayer`).
- 빌드(`next/build.gradle.kts` 끝): 변형마다 `build<변형>Core`(cargo-ndk로 `.so`, CPU 종류는 그 변형의 `abiFilters`), `generate<변형>CoreBindings`(UniFFI가 쓴 Kotlin,
  패키지 `com.oneuibook.siren.next.core.ffi`), `buildCoreHost`(이 컴퓨터용 라이브러리, 단위 테스트가 읽음), `installCargoNdk`. rustup만 깔려 있으면
  `:next:assembleDebug` 한 번으로 전부 됨(고정한 Rust는 rustup이, NDK와 cargo-ndk는 Gradle 작업 `installNdk`·`installCargoNdk`가 받음. NDK 없는 SDK에서 확인).
- 앱: `core/Core.kt`(버전, 못 읽으면 이유), 설정 > 정보 "코어 버전 (Rust)", 자가 진단 "phone and app"의 `core (Rust)` 줄. 앱을 켤 때는 코어를 읽지 않음(정보 화면이나 자가 진단이 처음 부를 때).
- 소리 출력 비교(설정 > 디버그, 릴리스 빌드에는 없음, `core/OutputTest.kt` + `settings/OutputTestPage.kt`): 코어가 만든 8초 WAV(44.1kHz 16bit 스테레오)를 (가) Rust가 연 AAudio,
  (나) 코어에서 PCM을 받는 AudioTrack으로 되풀이 재생. 둘 다 버퍼 1/4초, 저지연 모드 아님, 같은 오디오 세션. 재는 것: 눌러서 첫 소리까지, 100ms 이상 멈춘 곳과 그때의 출력 종류,
  지연, 언더런, 세션·기기 번호, AAudio를 다시 연 횟수. AAudio는 출력이 바뀌면 스트림이 끝나서 멈춘 자리부터 새로 엶. 숫자는 화면, "숫자 복사", 자가 진단에(기기 이름 없음). RC3에서 통째로 지움.
- R8: JNA를 통째로 유지(`proguard-rules.pro`), 바인딩은 앱 클래스 규칙이 유지. 릴리스 dex에 바인딩 클래스 108개와 JNA 클래스 전부가 남은 것을 확인.
- CI: `next.yml`에 `cargo fmt`·`clippy`·`test`, 두 워크플로에 Rust 캐시와 NDK. 릴리스 스모크(`smoke.sh`)가 설정 > 정보를 열어 코어 버전이 보이는지 검사(없으면 실패).
- 계획과 다른 점: tokio·serde·serde_json은 승인됐지만 RC0에서 쓰는 곳이 없어 넣지 않음(쓰는 단계에서). Rust는 클라우드에 깔린 1.97이 아니라 12-22의 안정판 1.100.1로 고정.
- 새 테스트: `core/CoreTest`(순수 JVM에서 바인딩으로 버전, WAV 객체·바이트, 예외), `core/OutputTestGapsTest`, `settings/CoreRowsTest`, Rust 6개.

전후 수치(전 = 3.7.2 @441c60a, 후 = 이 브랜치):

| 항목 | 전 | 후 | 차이 |
|---|---|---|---|
| 릴리스 APK(서명 전, 같은 컴퓨터) | 28,946,754바이트 | 29,464,112바이트 | +517,358바이트(+1.8%): dex 257KB, `libsiren_ffi.so` 200KB, `libjnidispatch.so` 40KB, 라이선스 글 12KB |
| 디버그 APK(arm64 + x86_64) | 82,519,970바이트 | 83,437,431바이트 | +917,461바이트 |
| 차가운 시작(CI 에뮬레이터, 릴리스 빌드, 번갈아 30번씩) | 중앙값 2,364ms(1,511~4,215) | 중앙값 2,393ms(1,600~3,778) | +29ms, 흔들림 폭 안이라 차이 없음으로 봄 |
| `next-release.yml` `assembleRelease` 단계 | 4분 01초 | 4분 15초(Rust 캐시 없음), 5분 15초(캐시 있음) | 같은 단계가 실행마다 1분쯤 흔들려 Rust 몫은 따로 못 가림 |
| `next-release.yml` SDK 단계(NDK 받기 추가) | 5초 | 25~26초 | +21초 |
| `next.yml` 테스트 + `assembleFast` | 43분 06초 | 42분 58초(실행 170, 3.8.1 전체) | 바로 앞 3.8.0(실행 167, Rust 없음)은 36분 34초. 3.8.1은 테스트도 늘어 Rust 몫은 따로 못 가림. 따로 는 것: NDK 받기 약 33초, Rust 검사 24초 |

- APK 안의 CPU 종류: 릴리스는 arm64-v8a만, 디버그는 arm64-v8a와 x86_64(둘 다 `libsiren_ffi.so`, `libjnidispatch.so`). `.so`는 16KB 정렬.
- 테스트: 단위 1,619개 실패 0(네트워크 18개 건너뜀), 동작 테스트 37개 실패 0(창 4종의 검사 994개 통과), Rust 6개 통과, fmt·clippy 깨끗함.
- CI 에뮬레이터(API 35): R8을 거친 정식 빌드의 설정 > 정보에 코어 0.1.0이 보임(`next-release.yml` 배포 없는 실행 50936913143). 소리 출력 비교(`fast` 빌드, 실행 50940096995)는 두 방식 모두 재생되고 오류 종료 없음:

| 에뮬레이터(참고용, 실기기 숫자가 아님) | 첫 소리까지 | 지연 | 끊김·언더런 | 재생 중 "이 휴대폰"을 고르면 |
|---|---|---|---|---|
| Rust가 연 AAudio | 145~161ms | 246~332ms(흔들림) | 없음 | 스트림을 다시 열며 130~133ms 끊김 |
| 코어에서 받는 AudioTrack | 30~38ms | 198~329ms(흔들림) | 없음 | 끊김 없음 |

완료 조건: ① 클라우드는 확인(새로 받은 저장소에서 한 명령), Windows PC는 [실기기] ② ③ ④ ⑤ 됨(⑤의 `next.yml` 시간은 3.8.1 빌드에서 적음).

[실기기] 확인할 것(결과 전에는 RC0 완료 아님):
- [ ] 앱이 전과 같이 켜지고 재생됨
- [ ] 설정 > 정보에 "코어 버전 (Rust)" 0.1.0
- [ ] 설정 > 디버그 > 소리 출력 비교: 두 방식 모두 소리가 남, 끊김 없음
- [ ] 두 방식에서 휴대폰 이퀄라이저를 바꾸면 소리가 바뀜
- [ ] 재생 중 블루투스로 바꿨다가 되돌려도 이어짐
- [ ] 재생 중 화면을 껐다 켜도 이어짐
- [ ] "숫자 복사"로 두 방식의 수치 보내기(폴드 울트라, 탭 S10+). RC3의 출력 방식을 이 숫자로 정함
- [ ] Windows PC에서 `.\gradlew.bat :next:assembleDebug` 한 번으로 빌드됨

## Rust 코어 · 통합 UI · PC판 계획 (2026-12-22, 계획만)

- 사용자 08:16 KST "플레이어 코드 RUST 교체 및 통합UI 작업 개시 PC판 준비". 계획서 `docs/RUST_PC_PLAN.md`(브랜치 `claude/project-thread-4rkw81`,
  `main` c5892e7에서 시작). 코드는 바꾸지 않음.
- 결정(사용자 카드): ① "통합UI" = 통합 모드(U0~U8)와 폰·PC 공용 화면 코드 **둘 다**(08:17). ② Rust 범위 = **화면 빼고 전부**(08:19.
  계획 스레드의 추천은 "소리 엔진만"이었음).
- 12-02 메모 "PC는 공식 Spotify 데스크톱을 고쳐 쓰는 쪽"은 대체됨: PC판은 같은 Rust 코어 + Compose Multiplatform 화면으로 만드는 앱.
- 단계: Rust 코어 RC0~RC7, 공용 화면 SU0~SU3, PC판 PC0~PC5. 통합 모드 U0는 RC1+RC2, U2·U3는 RC4에서 Rust로 바로 만듦.
- 문서와 코드의 차이(보고): `UNIFIED_MODE_PLAN.md` §8은 "U0~U3의 순수 Kotlin 부분을 PC판이 그대로 가져다 쓴다"고 적었으나, 이번 결정으로
  그 부분은 Kotlin이 아니라 Rust 코어에 씁니다. 그 문서의 설계와 질문 1~8의 답은 그대로입니다.
- 결정(사용자 카드 08:27 KST): ③ RC0 시작, 라이브러리 UniFFI·JNA·tokio·serde·serde_json 승인. 코드는 따로 여는 코드 스레드가 씀.
- 남은 질문은 계획서 §11(한 번에 하나씩, 해당 단계에서).

## 저장소 정리 (2026-12-21, 포크 분리 뒤)

- 사용자가 저장소를 Prism 포크 네트워크에서 분리함(API `fork: false`). Prism MIT 고지(`LICENSE`, README 출처 줄)는 유지.
- 12-13의 옛 앱 삭제(`app/`, `demos/`, 옛 워크플로·문서)는 `main`에만 있었고 배포 라인(next-v3.7.0, hf56vv)에는 없었음 →
  3.7.0에 `main`을 합치고(충돌 없음) `main`을 그 커밋으로 올림(사용자 카드 "올리기"). 앞으로 작업 브랜치는 `main`에서 시작.
- 워크플로의 push 대상 옛 브랜치 이름(nxjbhz, 7higg8, t2xq4m, lrksn9 …)을 정리: `next.yml`·`next-release.yml`(드라이런)은 `main` push,
  프로브·`selftest-relay`는 손으로만 실행. `prune-branches`는 기준 `main`, 손으로만 실행, 기본은 목록만(dry_run).
- 패키지 이름 `com.oneuibook.siren.next`(Prism 이름)는 그대로: 바꾸면 설치된 앱의 위젯·바로가기가 사라질 수 있음(제안만).

## 3.8.0 업데이트 알림 (2026-12-22)

- 사용자 "ㅇㅇ"(제안 3번: 앱을 열어야만 새 버전을 알려 줌 → 하루 한 번 확인해서 알림). 브랜치 `claude/project-thread-gq30h0`(기준 3.7.2 `fvl0i9` @441c60a).
  `next/VERSION`은 그대로: 3.8.0 테스트 빌드에 합칠 때 올림.
- `settings/UpdateNotice.kt`: `JobScheduler` 작업(라이브러리 없음) 하루 한 번(하루의 뒤쪽 절반), Wi-Fi 같은 무제한 네트워크 + 배터리 부족 아님.
  GitHub 릴리스 읽기·고르기는 `Updater.check` 그대로. 다시 켜도 이어지게 `RECEIVE_BOOT_COMPLETED`(묻지 않는 일반 권한) 추가.
- 같은 버전은 한 번만(`update_notified`, 설정 백업에서 제외): 알림이든 앱 안의 안내 창이든 먼저 나온 쪽. APK가 아직 안 올라온 릴리스는 다음 날.
- 알림 채널 "업데이트"(소리 없음). 누르면 설정 > 정보가 열리고 새 버전 안내 창이 뜸(플레이어가 열려 있으면 내림).
- 설정 > 정보: "자동으로 업데이트 확인" 아래 "새 버전 알림 받기"(`update_notify`, 기본 켬, 자동 확인을 끄면 같이 없어짐).
  권한은 새로 묻지 않음: Siren 알림이 꺼져 있으면 확인도 하지 않고, 그 아래 줄이 폰의 알림 설정을 열어 줌.
- 정식 앱에서만 돔(기존 자동 확인과 같음: 테스트 빌드에는 정식 APK가 덮어 깔리지 않음). 테스트 빌드에서는 스위치만 보임.
- 테스트: 새 `UpdateNoticeTest` 10개, `SettingsRegroupTest`에 스위치 1개, `AppShellTest`에 알림 누르기 1개.
- [실기기] 대기: 정식 3.8.0을 깐 뒤 다음 정식 버전이 나올 때 앱을 닫아 둔 채 알림이 오는지, 누르면 안내 창이 뜨는지. 삼성 "절전 예외/초절전 앱"에 들어가면 늦을 수 있음.

## 테스트 앱 휴면 모드 (2026-12-22, 3.8.0 테스트 빌드에 들어갈 것)

- 사용자 12-22 08:25 KST "앞으로 테스트 앱에 휴면모드 넣어 안쓸때는 아예 동작 안하게". 브랜치 `claude/project-thread-ab3z4l`(기준 3.7.2
  `fvl0i9` @441c60a). 버전은 안 올림. **정식 앱은 그대로**: `BuildConfig.TEST_APP`이 release에서 false, 새 리시버는 `src/testapp` 매니페스트
  (debug·fast)에만 있음.
- 게이트 하나: `rest/Dormant.kt`(`SirenApp.dormant`). 화면에 없고 재생 중이 아닌 채 3분(최근 앱에서 닫으면 5초) → 미디어 세션·내 Siren 기기·
  Connect 기기·숨은 웹페이지를 끄고, 예약 작업과 알람을 모두 취소하고, 위젯을 뺀 서비스·리시버를 모두 꺼서(매니페스트에서 읽으므로 나중에 생기는
  것도 포함) 다른 앱·시스템이 깨울 수 없게 한 다음 5초 뒤 **프로세스를 끝냄**(스레드·타이머·소켓·WebView·스캔이 함께 사라짐).
- 깨우는 것은 앱 열기와 위젯 버튼뿐(`wake`). 폰 재시작 뒤 위젯 그리기처럼 다른 이유로 시작된 프로세스는 잠든 채 시작: 스스로 시작하는 일은
  `dormant.whenAwake { }`에서 기다리고 10초 뒤 다시 끝남.
- 시스템이 앱을 얼리면(cached freezer) 타이머가 멈추므로 비깨움 알람 하나를 같이 걸어 둠(Android가 최대 10분쯤 미룰 수 있음). 잠들면 취소.
- 안 끊는 것: 이 폰 재생, 통화로 멈춘 곡, 자가 진단, 손으로 돌린 미리 준비, 기기 넘기기·연결 중, 여기서 다른 기기로 보낸 재생(카드가 따라가도록
  최대 1시간). 다른 기기에서 재생 중인 것을 발견만 한 경우는 잠듦.
- 새 백그라운드 일을 넣을 때: 예약은 `Dormant.jobs(ctx)`(휴면 모드면 null)로, 앱이 스스로 시작하는 일은 `dormant.whenAwake`로, 사용자가 시작한
  긴 일은 `SirenApp.restHost.held()`에. `DormantTest.nobodyPlansWorkPastTheGate`가 JobScheduler·AlarmManager 직접 사용을 막음.
- 설정 > 디버그 "휴면 모드 (테스트 앱)" 스위치(기본 켬): 앱을 닫아 둔 채 내 Siren 기기 연결이나 미리 준비를 시험할 때 끔. 자가 진단의 앱 종료
  목록에 "went to sleep (test app, not used)".
- 테스트: `DormantTest` 13개.
- [실기기] 대기: 3분 뒤 알림·기기 목록에서 사라지는지, 다시 열 때, 위젯 ▶, 재부팅 뒤 위젯, 정식 앱과 같이 있을 때.

## 검색 화면 새 틀·반응 속도 계획 (2026-12-22, 계획만)

- 사용자 "검색 ui 일신 및 반응성 개선". 계획서 `docs/SEARCH_REDESIGN_PLAN.md`(Fable, 브랜치 `claude/project-thread-k5dnny`, 기준 3.7.2
  `441c60a`). 앱 코드는 바꾸지 않음. 비교 시트는 `/mnt/project-files/search-redesign/`.
- 그림: `SearchMockTest`(Robolectric, 실제 앱 컴포넌트로 그림. 폰 411dp, 폴드 울트라 메인 707dp)가 지금 화면과 세 방향(1 지금 틀 다듬기,
  2 상위 결과 카드, 3 한 목록)을 빈 화면·입력 중·결과 상태로 `next/build/outputs/ui-screens/search_*.png`에 그림. 커버는 그려 넣은 대역
  (클라우드에서 이미지 호스트가 막힘, 환경 변수 `SEARCH_MOCK_COVERS` 폴더에 `sha1(주소)` 파일이 있으면 그것을 씀), 키보드는 자리 표시.
  합친 줄의 소스 배지는 U0·U1이 있어야 실제로 나옴.
- 측정(`SearchSpeedProbeTest`, 클라우드 JVM, 가짜 Spotify 응답, 단정 없음): 빈 검색 화면(Spotify)에서 장르 타일 때문에 검색 11번,
  "Vaundy"를 글자마다 0.6초 쉬며 치면 미리 보기 검색 5번, 미리 보기가 온 뒤 Enter는 새 요청 0번, 결과 화면에서 한 글자 더 치면 노래 줄이
  0개가 됐다가 다시 참, `LocalLibrary.search` 3만 곡 7.9 ms. **실기기 시간은 재지 않음**(S0에서 자가 진단에 검색 기록 줄을 넣자고 제안).
- 원인 R1–R12와 단계 S0 측정 → S1 빠른 손질(화면 그대로) → S2 새 화면 → S3 합친 결과(U0·U1 뒤)는 계획서에. Spotify 요청 수는
  늘리지 않는 쪽으로만. Rust 계획(RC5)에 맞춰 새 화면은 `SearchUiState` 하나만 읽게 함.
- 결정 1(사용자 09:03 KST 12-22, 카드 "방향 3 · 한 목록" + 채팅 "아 검색중에만 한 목록. 완료후에는 큰 카드"): 입력 중은 한 목록, Enter 뒤에는
  맨 위 결과가 큰 카드. 카드 아래(같은 줄 A / 가로 선반 B)를 그림으로 물음. `SearchMockTest.chosen*`가 그 모양을 일곱 화면 크기와 상태별로 그림.
- 결정 1b(사용자 카드 09:12 KST 12-22 "B · 가로 선반"): 카드 아래는 노래 4곡 줄 + 앨범·아티스트·플레이리스트 가로 선반.
- 결정 2(사용자 카드 09:13 KST 12-22 "한 줄로 줄임"): 빈 화면의 장르는 커버 없는 가로 한 줄(검색 0번).
- 결정 3(사용자 카드 09:21 KST 12-22 "속도 손질 먼저"): S0 측정 + S1 빠른 손질을 지금 화면 그대로 먼저 빌드, 새 화면(S2)은 다음 빌드.
- 결정 4(사용자 카드 09:25 KST 12-22 "재 보고 결정"): YouTube Music 맨 위 곡 주소 미리 받기는 넣지 않음. 누름→소리 시간을 실기기에서 잰 뒤 다시 물음.
- 결정 5(사용자 카드 09:45 KST 12-22 "1.5초 뒤 개발자 API로"): 켠 직후 Enter 검색만 1.5초 뒤 개발자 API로.
- 결정 다섯 개가 끝남. 계획서에 "첫 빌드 지시: S0 + S1" 절(11항목)을 넣음. 다음: Opus 코딩 스레드가 S0 + S1, 그 뒤 S2 새 화면.
  남은 것: 결정 4는 실기기 측정 뒤 다시 물음. S2 전에 YouTube Music만·실패 화면을 선반 모양으로 다시 그림.

## 분할 화면 모서리를 기기 화면 곡률로 (2026-12-22, 3.9.0 위)

- 사용자(22:29 KST, 폴드 울트라 메인): "이거 폰마다 다른데 이게 맞나, 지금 20dp는 폰이랑 엄청 다름". 브랜치 `claude/project-thread-26fg4c`.
- 20dp 고정 대신 지금 켜진 화면의 모서리 반지름(`Display.getRoundedCorner`, 네 모서리 중 가장 큰 값)을 씀: `AppShell.screenCorner` → `WindowSpec.corner` →
  `Layout.splitR`. 창을 잴 때마다 다시 읽음(접기, 회전). 창의 인셋(`WindowInsets.getRoundedCorner`)이 아니라 디스플레이 값이라 안드로이드 화면 분할 안에서도 있음.
- 기기가 값을 안 주거나 0이면 `Layout.SPLIT_R` 20dp, 아무리 커도 `SPLIT_R_MAX` 60dp. 전체 화면으로 갈 때 0으로 줄어드는 구간은 반지름의 4배.
- 자가 진단의 "window:" 줄에 "screen corners …dp" 추가(기기가 실제로 주는 값 확인용).
- 테스트: `SplitCornersTest`가 반지름 0(없음)·9·28·48dp로 돌고, 재생 중 줄 커버·플래토·가사 머리 커버·가사·하단바가 모서리에 안 잘리는지 봄. `SplitCornersShotTest.theScreensOwnRadius`.
- [실기기] 대기: 폴드 울트라 메인에서 바깥 모서리와 가운데 모서리가 같은 모양인지(클라우드에는 이 기기의 실제 값이 없음). 탭 S10+, 와이드 폴드.

## 3.8.0 분할 화면 가운데 모서리 라운딩 (2026-12-22)

- 사용자(09:25 KST, 폴드 울트라 메인 분할 화면): "가운데 분할선이 걍 직선이네. 라운딩이 없어". 브랜치 `claude/project-thread-26fg4c`(3.7.3 위).
- 분할선에 닿는 네 모서리(탐색 창 오른쪽 위·아래, 플레이어 왼쪽 위·아래)를 20dp로 둥글게(`Layout.SPLIT_R`, 하단바·플래토·카드와 같은 값). 바깥 모서리는 그대로.
- 창을 자르지 않고 검은 띠가 위·아래 끝에서 벌어지게 두 창 위에 그림(`PlayerScreen.SplitBand`, 옛 띠 Box는 지움). 배경, 하단바, 커버, 미러, Canvas 영상, 빛이
  모두 같은 곡선에서 끝나고, 영상(TextureView)에 클립을 걸지 않음.
- 전체 화면으로: 띠가 왼쪽 끝 80dp 안에 들어오면 반지름이 서서히 0(`Layout.bandR`). 재생바에서 열릴 때: 창 모서리가 20dp 아래로 안 내려가고(`paneRL`),
  마지막 20dp 구간에서 모서리 뒤가 검게 바뀜(`bandCorner`).
- 테스트: `layout/SplitCornersTest`(창 5종: 크기, 확장·열기 1000단계에서 튀는 값 없음), `ui/SplitCornersShotTest`(실제 플레이어 화면의 네 모서리 픽셀; 직각이면 실패).
- [실기기] 대기: 폴드 울트라 분할 화면 모양, Canvas가 나올 때 모서리, 손잡이로 전체 화면을 오갈 때.

## 3.7.3 Canvas 실기기 피드백 (2026-12-22)

- 사용자(08:28 KST, 3.7.2 b163 폴드 울트라 화면 4장): "캠버스 잘리는데 전환이 좀 어색하고, 전체화면 너무 좁다. 다시 3:4까진 확장.
  스플릿뷰에서 잘리는데 이상하네". 계획: `docs/CANVAS_ROUND_PLAN.md` 6장. 브랜치 `claude/project-thread-fvl0i9`, 순서 6-3 → 6-2 → 6-1.
- 6-3 영상의 제 발끝이 마지막 구분선과 칸 바닥 사이면 폭은 그대로, 마지막 선에서 아래를 자름(`CanvasFit.toLines`). 9:19.5 영상이 분할 화면에서
  808dp("재생 중" 줄 가운데) → 765dp. 메인 전체 화면에서 가사를 연 왼쪽 단도 812 → 774dp.
- 6-2 폴드 울트라 메인 전체 화면: 보통 영상의 최소 폭 = 창 높이의 3/4(`CanvasFit.fullWidth`, 544 → 654dp). 3.7.2 결정 2(플래토 폭)를 대신함.
  **대가**: 아래가 화면 밖으로 9:16은 25 %(전 10 %), 9:19.5는 38 %(전 26 %). 3:4는 전과 같이 690dp로 서고 5 %만 나감(계획서 표의 0 %는 얇은 옆을 채우는 F3 규칙을 빠뜨린 값).
- 6-1 조작부 뒤 어두운 막을 영상이 선 칸 전체, 바닥까지(`ClipVeil`). 구분선에 닿은 발끝의 띠 10dp → 칸 폭의 12 %.
  - 계획에 없던 것: 막이 칸 전체로 넓어져서, 곡을 넘길 때 한 프레임에 생기거나 사라지지 않게 들어오는·나가는·뒤집히는 영상에도 같은 막을 깖.
    영상 발끝이 플래토 위쪽을 지나 72dp 안에서는 막이 서서히 생김(멈춘 화면의 세기는 그대로).
  - 두 단 가사 화면: 영상 단과 가사 단 사이 빛 띠(`CanvasSeamBand`)가 막 없이 밝은 세로띠로 남아 같은 막을 깖. 같은 자리의 1px 밝은 세로줄은
    `meltRight`의 가장자리 반올림(전부터 있던 것)이라 따로 고침.
- 테스트: 새 `CanvasEdge*Test` 넷(폴드 울트라 커버·분할·메인·두 단 가사, 창마다 JVM 하나라 동작 테스트 쪽): 경계 양쪽 밝기 차이 6 이하. 막을 3.7.2
  상자로 돌리면 넷 다 실패(약 59 ↔ 154). `CanvasLinesTest`: 9:19.5 경우와 섞임 추가, 결정이 바뀐 값 셋(띠 폭, 544 → 654, 발끝이 마지막 선을 지난 영상) 고침.
- 한계: 분할 손잡이를 끄는 동안 영상 발끝이 칸 바닥에 닿는 순간 선에서 바닥으로 한 번에 옮겨 감(다른 선 사이 이동도 3.7.2부터 같은 방식).
- [실기기] 대기: 커버의 The Last Of The Real Ones·だって僕は 경계, 분할 화면 발끝, 메인 전체 화면 폭과 양옆, 두 단 가사 화면의 막. 3.7.2의 [실기기]
  가운데 Night Visions 이음매, Demons 뒤집기, ⋮ 끄기도 아직 답 없음.

## Rust로 옮기기 전 지금 동작 고정 (2026-12-22, 테스트만, 버전 그대로)

- 사용자 승인 "ㅇㅇ"(코디네이터 제안 1번). Rust 계획은 `docs/RUST_PC_PLAN.md`(브랜치 `claude/project-thread-4rkw81`) §5.3.
  브랜치 `claude/project-thread-fjb2do`(기준 3.7.2 441c60a). 앱 코드는 바꾸지 않음.
- `golden/<영역>/<주제>.json` 108개, 4,268가지(폴백·대기열은 그 안에 단계 약 1,900개): 오늘의 Kotlin이 내는 답. 형식·다시 적는 법·옮길 때 조심할 것은 `golden/README.md`.
  비교는 `next/src/test/…/golden/GoldenTest`(단위 테스트에 포함, 약 10초). `golden/`이 바뀌면 단위 테스트가 다시 돌게 `next/build.gradle.kts`에 입력으로 넣음.
- 확인: 답 하나를 일부러 바꾸면 그 경우의 이름과 함께 실패, 파일을 빼도 실패. 전체 단위 테스트 실패 0(동작 테스트 `behaviourDebugUnitTest`는 돌리지 않음).
- 적으면서 본 이상한 답(고치지 않음, 지금 답 그대로 적음):
  - `YtmFallback.otherVersion`: YouTube Music 제목에 "Single Version", "Original Mix", "Album Ver."가 붙으면 원곡인데도 다른 버전으로 보고 고르지 않음. (3.8.1에서 고침)
  - `UnifiedPlaylists.norm`: "①", "½", "Ⅳ"처럼 기호뿐인 제목은 빈 글자가 되어 같은 곡으로 짝지어지지 않음.
  - LRC 한 줄 가운데 시각이 또 있으면("[00:10.00]one [00:12.00]two") 앞부분 "one"이 사라짐. (3.8.1에서 고침)
  - 단어별 LRC에서 첫 단어 시각 앞의 글자가 사라짐. (3.8.1에서 고침)
  - `SpotifyMapping.track`: Spotify가 곡 id를 null로 주면(PC의 내 파일을 재생할 때) `spotify:null`이라는 곡이 됨.
  - 휴대폰의 정규식은 한글·가나도 글자로 보므로 "노래cover", "노래speed up", "애니ver."처럼 붙여 쓴 말을 휴대폰에서는 못 알아봄(PC 테스트에서는 알아봄).

## 3.7.2 Canvas·움직이는 커버 묶음 (2026-12-22)

- 계획: `docs/CANVAS_ROUND_PLAN.md`(Fable, 사용자 카드 다섯 개로 결정). 브랜치 `claude/project-thread-fvl0i9`(기준 `main` 3.7.0 +
  3.7.1 앨범 타일 `m0359l` + 계획 `knw5uo`). 순서 5 → 4 → 3 → 2 → 1, 커밋 하나에 한 항목.
- 5 ⋮ "Canvas 잠시 끄기"는 Canvas 영상만 멈춤(`CanvasLook.lists`). Apple 움직이는 커버와 사용자 움직이는 커버는 설정에서만.
  모바일 데이터에서 움직이는 커버는 Canvas가 "항상"일 때만 받는 규칙은 그대로(카드에서 묻지 않음).
- 4 영상 면을 앨범 쪽으로 뒤집을 때 뒤집는 구역 아래(영상 남은 부분과 빛)는 그대로(`FlipFrame.clipK` = 1). 첫 뒤집기 첫 프레임 뜀:
  뒤집기를 1°(`FlipFrame.PREP`)에 두고 판을 한 번 그린 다음 시계 시작, 길게 누르는 동안 바닥 블러와 장면 읽기를 미리 함.
  자가 진단 flip 줄에 "largest turn step".
- 3 Apple 움직이는 커버 전용 Art(`SirenApp.motionArt`, 첫 장면 `Clip.still`로 커버·색·미러): 플레이어 무대(배경, 커버·미러, 플래토 바닥,
  뒤집기 바닥)가 영상 세기로 건너감(`CrossArt`). 색(플래토 빛·배경)도 그 Art(`ClipColors.motionShown`). 하단 바·위젯·알림·목록은 앨범 커버.
- 2 폴드 울트라 메인 전체 화면: 보통 영상의 최소 폭 = 플래토 폭(544, 화면 밖 21 → 10%). **계획서와 다른 점**: 계획서는 `UPRIGHT_SINGLE`이라
  했지만 코드에서 폴드 울트라 안쪽 화면은 `FOLD_SPLIT`(전체 화면 = 펼친 끝)이고 `UPRIGHT_SINGLE`은 와이드 폴드 세로·태블릿 세로 →
  `FOLD_SPLIT`의 전체 화면 끝과 `WIDE_SINGLE`에 적용(`CanvasFit.plateFloor`). 와이드 폴드 메인 세로(23%)·태블릿 세로(10%)는 그대로.
- 1 구분선 다섯 개(가사 위, 제목 위, 아티스트 아래, 음질 줄 아래, 버튼 아래) 가운데 한쪽 12% 안에서 가장 먼 선에 영상 아래 끝(`CanvasFit.toLines`).
  맞는 선이 없으면 전과 같음. 띠가 구워진 영상, 사용자 세로 사진은 그대로. 플래토 판을 끈 상태에서 조작부 뒤 어둡게(0.62, 플래토 위 72dp부터).
- 테스트: 새 `CanvasLinesTest`, `MotionArtTest`, `FlipPrepTest`, `CanvasLookTest`/`FlipFrameTest`에 하나씩. 바꾼 기존 테스트 1개:
  `FlipFrameTest.surroundingsCrossOverWithTheTurn`의 "앨범 면에서 영상 0" → "1"(결정 4에 따름).
- [실기기] 대기: Night Visions 커버 아래 이음매, Demons 두 번 뒤집기(아래 그대로, 첫 프레임), ⋮ 끄기 뒤 움직이는 커버, 바형 폰·폴드 울트라
  커버의 9:16/3:4/1:1 영상이 선에서 끝나는지, 폴드 울트라 메인 전체 화면 폭.

## 3.7.1 앨범 타일 커버 (2026-12-21)

- 사용자 12-21 20:01 KST "버그있다 앨범 이미지 잘못나롬"(폴드 울트라 커버 화면, 홈 "최근 재생"에서 연 싱글 僕らの事にさせて에 자동 재생 곡의 Vaundy 공연 사진).
  원인과 계획: `docs/ALBUM_TILE_COVER_PLAN.md`. 브랜치 `claude/project-thread-m0359l`(계획 브랜치 78n34x에서 이어감, 기준 `main` 3.7.0).
- 고친 것: `BrowseModel.onState`는 Spotify 앨범 자리에서 곡의 그림·앨범 이름을 그 앨범 곡(`albumId` 같음, Spotify 곡)일 때만 저장.
  `notePlaying`은 다시 앞으로 오는 타일의 새 이름·그림이 비면 저장돼 있던 것을 유지. `HomeRows.recentPlaces`는 앨범 타일도 Spotify의
  이름·그림(`/albums/{id}`, 7일 보관, 앨범 페이지와 같은 주소), 실패할 때만 저장값 → 3.7.0에서 틀리게 저장된 타일도 업데이트로 고쳐짐.
- 테스트(BrowseDataTest) 새 5개 + 기존 `aPlaylistTileIsSpotifysNotThePlayingSongsCover`의 곡에 `albumId = "al1"`(검사 내용 같음, 테스트 변경).
- 하지 않은 것(제안만): 앨범 페이지가 읽은 뒤 머리 그림을 앨범 자신의 것으로 바꾸는 안전장치.
- [실기기] 대기: 계획서 5절 세 가지(업데이트만으로 타일·페이지 커버, 싱글 끝 자동 재생 뒤 타일, 폴백 YouTube 대체곡 뒤 타일).

## 현재 상태 (2026-11-29, 클라우드 세션)

- 2026-12-01 **브랜치 통합**(사용자 요청 "모든 브랜치 통합"): CI 브랜치 `claude/project-thread-nxjbhz`를 통합 브랜치로 씀(Actions 캐시가 브랜치별이라 이 브랜치에서만 같은 디버그 키로 APK가 덮어 설치됨). 이미 들어 있던 것: `main`, M3(`ccr-910953c9-4exz79`), `u1-ui`, `i1-icon`, 탐색 개편 `662beba`. 새로 합친 것: `l1-lyrics`(L1 1단계 + ML Kit), `demos/foldable`(폴더블 데모, 앱 빌드와 별개). 뺀 것: `claude/project-thread-fv2l95`(예전 탐색판 + CI 복사본, `662beba`로 대체), `claude/project-thread-6lgwnv`(I1 CI 복사본), `u1-shots`(APK 보관용). 충돌: `Lyrics` NetEase 검색은 U1의 관련 없는 결과 거르기(`unrelated`)를 L1의 `LyricsCandidate.artist`로 유지, PROGRESS는 두 절 모두 유지. 테스트: 합친 뒤 155개 중 16개 실패, 15개는 합치기 전(`662beba`)과 같은 실패. 새 1개(`LyricsL1Test.qqAndKugouLookupsStillWorkThroughTheSplitDownloads`)는 U1이 넣은 "곡명도 가수도 없는 결과는 버림" 규칙 때문에 Kugou 가짜 응답이 버려진 것: 가짜 응답에 실제 응답처럼 `song`·`singer`를 넣음(같은 파일 다른 Kugou 테스트와 같은 모양, 검사 내용은 그대로). `main`·`u1-ui`와 PR 브랜치는 건드리지 않음.
- 단계: **M3 진행 중.** M1까지 `main`에 병합(사용자 승인, 2026-11-29, fast-forward `4e1d8bd`).
- 2026-11-30: 플레이어 디자인 변경(Cider 참고, 폰 꽉 찬 표지·반사·넘김·지금 가사 줄·아래 막대, ③ 표지 색 배경·작은 카드·큰 가사) 구현, [실기기] 확인 대기(M3 "플레이어 디자인 변경").
- 2026-11-30 2차: A(G 스타일만), BCG(옆 패널 새 배치·부드러운 흐림·위쪽 쌓기), D(③ 표지 통째로 + 반사), HI(가사 저절로 전체 화면·표지 뒤집어 앨범), M(아래 막대를 올리면 대기열 시트), JK(재생 화면 설정·반사 크기), E(태블릿 아래 한 줄), F(사이드바 토글 자리 유지·대기열 안내 여백) 모두 완료, 87개 통과·`assembleRelease` 통과, [실기기] 확인 대기(M3 "G 스타일 단일화와 2차 배치 변경").
- 2026-11-30 2차 리뷰 수정: 리뷰어가 확인한 지적 중 시각·스타일·상태·성능 15개를 고침(M3 "2차 리뷰 수정"), 102개 통과, [실기기] 확인 대기.
- 2026-11-30 2차 리뷰 수정(테스트): 테스트 렌즈 지적 3개(옆 패널 G·L·C, 이음매 검사, 좋아요·… 범위)를 테스트로 막음(M3 "2차 리뷰 수정: 테스트"), 103개 통과·`assembleRelease` 통과, [실기기] 확인 대기. 탭 S10+ 옆 패널 위 띠는 사용자 결정 필요.
- 2026-11-30 **U1 진행 중** (`docs/UI_DIRECTIVE_U1.md`, 브랜치 `u1-ui`, `588cd14`에서 시작). 아래 "U1 작업 현황".
- 2026-12-01 I1(앱 아이콘 교체): `i1-icon`에서 완료, [실기기] 확인 대기("I1 작업 현황").
- 2026-11-30: **L1 시작**(가사 지시서 `docs/LYRICS_DIRECTIVE_L1.md`, 브랜치 `l1-lyrics`, `588cd14`에서 시작). 아래 "L1 가사 작업 현황".
- M1: 완료 기준 충족(실기기 포함).
- M0: 완료 기준 충족(실기기 포함). 사용자가 "시작"으로 M1 진행을 지시(2026-11-29).
- 작업 브랜치: `ccr-910953c9-4exz79` (태그 `fork-base` = `2cde1c7`에서 시작). 클라우드 세션은 이 이름의 브랜치에만 push할 수 있어 지시서의 `m0-gradle` 대신 이 이름을 씁니다.
- 원격 `main`: 이 세션 도중 누군가(이 세션이 아님) `2cde1c7`로 강제 갱신했습니다. 기존 `Initial commit`은 원격 `main`에서 빠졌습니다. 작업 브랜치는 `main`에서 바로 이어지므로, M0 확인 뒤 fast-forward로 병합하면 됩니다.

## U1 작업 현황 (2026-11-30~)

빌드 환경: 이 스레드는 기본 클라우드 환경이라 Android SDK와 Google Maven이 없습니다. 여기서는 kotlinc와
`android-all`(Robolectric, Maven Central) jar로 메인·테스트 코드의 **컴파일만** 확인하고, 테스트와 그림은
사용자 결정(2026-11-30)대로 Windows PC에서 Remote Control로 돌립니다.

### [실기기] U1 체크리스트 — 대기 (2026-11-30 "전부 통과"로 적었으나 사용자가 U1 APK를 아직 받지 못한 상태였음)

- 화면 dp(사용자 캡처): Fold6 커버 최소 너비 391dp(968×2376), 안쪽 약 750×872dp(같은 배율), Tab S10+ 최소 너비 746dp(2800×1752 → 가로 약 1192×746dp).
  7.1 2단(960dp, 1.2배)은 Tab 가로만, 7.2 전체 화면만(1.3배)은 Tab 세로만 해당해 지금 문턱값 그대로 둡니다.
- C5용 One UI 9 캡처(갤러리, 삼성 뮤직)는 Fold 커버·안쪽, Tab 가로로 받음.

### 배치 A — 삭제와 정리 (코드 완료, PC 테스트 대기)

- 한 일: 지시서 추가와 PLAN·CLAUDE.md 예외 문구(0절), AOD 기능 전체 삭제(3.1), 위쪽 알약 삭제(3.2).
- 저장값 `aod_on_screen_off`, `aod_auto_bright`, `aod_dim`은 앱 시작 때 지웁니다.
- 지시서와 다른 점: 3.1 완료 기준 "`app/src`에서 `aod` 0건"은 저장값을 지우는 코드 한 줄(키 이름 3개)과
  칩 PNG 안의 우연한 바이트 일치 때문에 0이 되지 않습니다. 그 밖에는 0건.
- 위 알약 자리 탭(`tapGrabber`)은 같은 좌표(상태 표시줄 아래 7dp + 2.5dp + 4dp, 가운데)를 탭합니다.

### 배치 B — 폰 배치 구성 (코드 완료, PC 테스트 대기)

- 3.3: 폰 배치는 시간 줄 가운데에 음질 배지, 출력 칩 없음. 하단 바 출력 버튼 옆에 기기 이름(96dp까지, 휴대전화
  스피커면 아이콘만). 넓은 화면은 배지를 시간 줄 가운데, 기기 이름은 가사·대기열 버튼 옆(두 단계 모두). 눕힌 폰은
  기기 이름을 맨 아래 줄(가사 버튼과 음량 사이)로. 배지 글자는 전체 → 등급+규격 → 등급만으로 줄입니다(`badgeSteps`).
- 3.4: 가사 줄 22sp, 폰 배치 3줄(넘치면 19 → 17sp, 그다음 말줄임), 아래 기준으로 위로 자람, 표지 위로 올라가면
  뒤에 어두운 띠. 빈 구간 `♪`, 싱크 없는 가사 "가사 보기", 가사 없는 곡은 줄·`…`의 가사 항목을 숨기고 넓은 화면
  가사 버튼은 흐리게·비활성, 표지 탭은 대기열. 시트 위 작은 플레이어의 가사 줄은 전처럼 한 줄(17sp).
  넓은 화면의 가사 줄 표시는 6.4와 함께 배치 F에서 합니다. 표지 크기 제한은 예전 2줄 기준 그대로입니다.
- 3.5: 물결 높이를 재생 구간 길이의 절반 이하로(`Seek.waveAmp`).
- 4.3: 제목 줄 전체 폭, ♡는 조작 줄 왼쪽 끝, …는 오른쪽 끝(48dp). 좁으면 ⏮⏭ 간격을 줄여 8dp 이상.
  시트가 올라오면 ♡·…는 조작 줄과 함께 올라가며 사라집니다.
- 페이지 점 삭제와 가사 줄을 제목 바로 위로 내리는 것은 배치 C에서 했습니다.

### 배치 C — 폰 배치 동작 (코드 완료, PC 테스트 대기)

- 4.4: 표지 화면에서 왼쪽 넘김 = 다음 곡, 오른쪽 = 이전 곡. 오른쪽은 3초 규칙 없이 항상 이전 곡
  (`Player.prevTrack`, `LocalMusic`·`UnifiedPlaylist`에도 같은 경로). ⏮는 그대로입니다.
- 넘기는 동안 표지·위쪽 띠·반사가 함께 손가락을 따라가고, 옆에 들어올 곡 표지(`Player.neighbor`: 기기 음악·합친
  재생목록의 목록, 보이는 대기열, 이 곡에서 받은 대기열의 첫 곡)를 그립니다. 모르면 지금 표지를 흐리고 어둡게.
  35% 또는 800dp/s 이상이면 곡을 바꾸고, 새 곡 표지가 그려질 때까지 들어온 표지를 자리에 둡니다(최대 3초).
  넘어갈 곡이 없다고 알 때는 폭의 1/8까지만 끌려옵니다. 시작 영역은 표지부터 가사 줄까지, 가장자리 제외는
  `getSystemGestureInsets()` 좌우 값(최소 24dp), 뒤집힌 상태·가사 화면·대기열에서는 넘김 없음.
- 페이지 점(`PageDots`)과 `np_page` 문자열(3개 언어)을 지웠습니다. 반사 세기와 표지 크기의 기준 줄(`dotsY0`)은
  그대로 두어 표지 크기는 바뀌지 않습니다. 가사 줄 아래 끝은 제목 10dp 위로 내렸습니다.
- 4.5: 표지 영역 길게 누르기(시스템 시간, slop 밖으로 움직이면 취소, 진동 한 번)로 뒤집기. 탭은 아무 동작 없음.
- 3.6: 뒤로 가기 3단계(가사·대기열 닫기)를 `backStep`에 추가. 가사 화면 안의 옆으로 넘김 넘겨주기 코드는 지웠습니다.

### 배치 D — 점진 반사 블러 (코드 완료, PC 테스트 대기)

- 4.2: 아래 반사는 두 부분입니다. 표지 가장자리 쪽은 표지가 그려지는 해상도 그대로(`nearStrip`), 그 뒤는
  1/4 해상도. 흐림 반경은 가장자리 0에서 끝의 폭/5까지 거리의 2제곱으로 연속으로 커집니다(`Blur.progressive`:
  반경 0, 1, 2, 3, 5, 8, …의 사본 사이를 줄마다 보간, 사본은 두 개씩만 들고 있음). 가까운 부분은 먼 부분의 흐림이
  자기 픽셀 1.2개를 넘는 곳까지이고 뒤쪽 절반에서 먼 부분으로 녹아듭니다.
- 0.85 밝기와 0.9 불투명도를 없앴습니다. 밝기는 가장자리 1.0에서 끝 0.9까지, 불투명도는 1.0에서 페이지 점 자리
  다음부터 배경으로 사라집니다. 위쪽 띠와 가사·대기열 화면 반사(`STAGE_STOPS` 삭제)도 같은 방식입니다.
- 만드는 시간은 `SirenMirror` 로그(`built WxH in N ms`)로 남깁니다. 중간 비트맵은 픽셀을 읽은 뒤 바로 놓습니다.
- 완료 기준 테스트(`reflectionIsSharpAtTheEdgeAndBlursWithoutSteps`)는 5개 기준을 그대로 씁니다. 다른 점: 선명도를
  16줄(체크무늬 한 주기) 평균으로 잽니다. 한 줄씩 재면 흐림이 커질 때 체크무늬 줄 경계마다 값이 출렁여 기준 2가
  어느 구현으로도 맞지 않습니다. 계산 모의(numpy)로 기준 3의 최대 차이 0.15를 확인했습니다(곡선 1.75면 0.18).
- PC 실행 뒤 조정(2026-12-01): 흐림 곡선을 `growth`로 바꿈. 가장자리 근처는 0.47·u²로 천천히, u=0.15 뒤에는
  300·(u−0.15)³를 더해 빨리 깊어집니다(u: 흐림이 다 차는 곳까지의 비율, 페이드의 65% 지점 `blurReach`). 가까운
  부분은 먼 부분 흐림이 자기 픽셀 4개(`NEAR_RADIUS`)를 넘는 곳까지, 뒤쪽 3/4에서 먼 부분으로 녹아듭니다. 옆 패널과
  가사·대기열 화면 절반은 1.6배 빨리 깊어집니다(`SIDE_BLUR_SPEED`). 위쪽 띠는 예전 곡선 그대로.

### 배치 E — 곡 정보 패널과 대기열 버튼 (코드 완료, PC 테스트 대기)

- 4.6: 폰 배치 하단 바는 `＋`, 대기열(`queueBtn`, `Icons.LIST`), 출력. 가사 버튼은 폰 배치에서만 뺐습니다.
  시트는 하나에 내용 둘(`sheetInfo`): 하단 바 탭·끌어올리기 = 곡 정보, 대기열 버튼 = 대기열. 올라와 있을 때
  대기열 버튼은 곡 정보 ↔ 대기열 전환(켜짐 표시). 접근성 설명은 하단 바·썸네일 "곡 정보", 버튼 "대기열".
- 5: 새 파일 `SongInfoPanel.kt`. 카드 자리 7개(아티스트, 참여 아티스트, 수록 앨범, 다른 앨범 10개, 공연 3개,
  같은 앨범의 다른 곡, 파일 정보)를 고정 순서로 두고 받아진 카드부터 보입니다(`LayoutTransition`). 전부 실패하면
  "정보를 불러오지 못했습니다" + 다시 시도. 기기 음악은 같은 앨범의 다른 곡과 파일 정보(`MediaExtractor`)만.
- 불러오기: 곡 정보로 올라올 때와 올라와 있는 동안 곡이 바뀔 때만. `Spotify.callCached`로 하나씩, 429 중이면
  요청 없이 숨김. 아티스트·앨범 탭은 `…` 메뉴와 같이 플레이어를 닫고 이동.
- 5.3 공연 일정 `app_id`(`prism_music`)는 바꾸지 않았습니다. Bandsintown 조건 확인은 11절 대기 6으로 보고합니다.

### 배치 F — 펼친 화면 (코드 완료, PC 테스트 대기)

- 6.1: 미니 재생 막대 오른쪽 끝에 전체 화면 버튼(`Icons.EXPAND`). 분할 화면이 있는 창(`ScreenClass.splitPlayer`:
  태블릿 크기이고 높이가 너비의 1.3배 미만)에만 있고, 누르면 `np.open()`.
- 6.2: 탐색 영역의 화면 종류를 창 대신 탐색 영역 너비로 정합니다(`ScreenClass.browseTablet`, `MainActivity.tabletUi`).
  Fold(약 350dp)에서는 패널을 열면 폰 탭 막대·폰 머리글·폰 페이지, 닫으면 태블릿 UI와 사이드바가 돌아옵니다. 막대는
  접기·펴기 때처럼 모양을 바꾸며 옮겨 가고, 페이지는 한 번만 다시 배치합니다. 창 자체의 판정은 `tabletWindow()`.
- 6.3: 탐색 영역과 패널 사이 8dp 검은 띠(`SplitBand.kt`)와 22dp 둥근 모서리. 후보 가(띠 쪽만 둥글게)·나(네 모서리 +
  바깥 4dp) 중 사용자가 2026-11-30 **나**를 골라 가와 `SplitBand.style`을 지움. 띠는
  `SplitHandle.kt`로 끌어 40/50/60%에 붙고 창 너비별로 기억(`SplitRatio.kt`). 허용 지점이 하나면 손잡이 없음.
  `panelWidth`가 바뀌어 Fold 패널은 360 → 약 350dp, 1280dp 창은 560 → 약 509dp입니다.
- 6.4: 전환 버튼은 `modeSide`만 오른쪽 위 확대 버튼 자리(`Icons.COLLAPSE`). `modeFull`, `modeInfo`, 강조 코드와
  쓰지 않게 된 `LAYOUT_*` 아이콘을 지웠습니다. 전체 화면에서 가사 줄이 표지와 제목 사이 가운데(2줄까지)에 나옵니다.
- 6.5: 가사·대기열 화면 카드는 항상 펼침(`cardCtl`, 숨김 타이머, `np_show/hide_controls` 삭제), 표지 탭은 전체 화면으로.
  경계를 끌어 표지 쪽 40/50/60%. 좁으면 버튼을 줄이고, 그래도 모자라면 카드의 셔플·반복을 숨깁니다.

### 배치 G — 태블릿 (코드 완료, PC 테스트 대기)

- 7.1: 너비 960dp 이상이고 높이의 1.2배 이상인 창(`ScreenClass.twoColumnPlayer`)은 전체 화면이 2단입니다. 왼쪽 절반
  가운데에 큰 정사각형 표지, 오른쪽 절반의 열(560dp까지)에 위에서부터 가사 줄, 제목, 진행 막대, 시간 줄(배지), 조작 줄,
  ♡·…, 음량, 맨 아래 가사·대기열 버튼과 기기 이름. 제목은 오른쪽 열에 한 번만(`infoTitle`은 카드에서만).
  테스트용 1280×800dp 창도 이 조건에 들어 2단이 됩니다. 실제 Tab S10+ dp는 실기기에서 재서 확정합니다.
- 7.2: 높이가 너비의 1.3배 이상인 태블릿 창(`ScreenClass.splitPlayer`가 거짓)은 분할 없이 전체 화면만. 미니 재생
  막대 탭이 바로 전체 화면, 분할로 돌아가기 버튼과 막대의 전체 화면 버튼 없음. 가로에서 분할을 연 채 세로로 돌리면
  전체 화면, 다시 가로면 분할(기존 `sideOnWide`).
- 7.3: 6.5와 같음(카드 항상 펼침).

### 배치 H — 배경 (2026-11-30 사용자가 8.1 A, 8.2 A 선택)

- 후보 코드는 `Backdrops.kt`, 선택 전까지 기본값은 지금 모습(`FULL_NOW`, `STAGE_NOW`). 고르면 나머지 후보 코드를 지웁니다.
- 8.1(전체 화면, `wide`일 때만): A 빛줄기 없음(색 덩어리와 도는 색 번짐), B 빛줄기를 자르지 않고 SweepGradient ×
  RadialGradient로 폭·길이 방향 모두 서서히 사라지게, 세기 절반, C 흐린 표지와 가장자리 어둡게만. 넓은 그라데이션에 디더.
  MASTER 연출은 그대로이고, 그 위 그림은 고른 뒤 1장 뽑습니다.
- 8.2(가사·대기열 화면): A 표지 색 2~3개의 대각선 그라데이션 + 표지 쪽 은은한 빛, B 흐린 표지를 크게 깔고 어둡게 누른 뒤
  오른쪽으로 단색. 두 후보 모두 색을 `Backdrops.forLyrics`로 눌러 가독성 기준을 맞춥니다.
- 지시서와 다른 점: "나머지 줄 3:1"은 다음 줄(흰색 36%) 기준으로 잽니다. 지난 줄(흰색 27%, `0x45FFFFFF`)은 완전한 검정
  배경에서도 약 2.2:1이라 배경으로는 맞출 수 없습니다. 맞추려면 가사 글자 불투명도를 바꿔야 합니다(제안만).
- 후보 때 그림: `u1_h_full_{A,B,C}_{fold,tab}_{light,dark,vivid}`, `u1_h_stage_{A,B}_{fold,tab}_{light,dark,vivid}`.
- 선택 뒤: 8.1 B·C, 8.2 B 코드(`softBeam`, `stageB`)와 후보 전환값을 지움. 넓은 화면의 전체 창은 빛줄기 없이, 가사·대기열 뒤는 `Backdrops.stage`.
  그림 `u1_h_full_{fold,tab}_*`, `u1_h_stage_{fold,tab}_*`, MASTER 연출 1장 `u1_h_full_master_tab`.

### 배치 I — 누수 점검 (코드 완료, 실기기 meminfo 대기)

| # | 위치 | 결과 |
|---|---|---|
| 1 | `Player.outputName` 장치 콜백 | 고침: 한 번 등록하고 해제하지 않는 콜백을 앱 Context의 AudioManager에 등록(Activity를 붙잡을 여지 제거) |
| 2 | `Player.activity` | 문제없음: 새 Activity가 먼저 덮어쓰고, `onDestroy`는 자기일 때만 지움 |
| 3 | `SpotifyWeb.web` | 문제없음: `detach`가 Context를 앱으로 바꾸고 뷰에서 떼며, `stop`이 `destroy` 후 null |
| 4 | `Img.appContext`, `LocalMusic.app` | 문제없음: 둘 다 `getApplicationContext()` |
| 5 | `NowPlaying` 비트맵 | 고침: 이전 곡의 표지·반사·세척·거터·3단계 반사(`prev…`)를 다음 곡까지 들고 있던 것을 교차 페이드가 끝나면 놓음(`dropPrevious`). `BLUR` 작업은 한 번에 하나, 끝나면 놓음 |
| 6 | 수신기 | `NowPlaying` 2개는 `onDetachedFromWindow`에서 해제(문제없음). 고침: `Updater` 다운로드 수신기가 다시 받기 때 앞의 것을 남기던 것 |
| 7 | 지연 실행 | 고침: `NowPlaying` 분리 때 `ticker`, `rebuildRefl`, `swapTimeout`, `swipeHoldTimeout`, `flipPress` 제거. `QueueWaveView`, `Dock.ProgressLine`은 스스로 멈춤(문제없음) |
| 8 | 곡 정보 패널 | 문제없음: 요청 결과는 `gen`으로 걸러지고, 이미지는 `Img` 캐시 |

- 디버그 빌드에서 `StrictMode` VM 정책(`detectActivityLeaks`, `detectLeakedClosableObjects`, `detectLeakedRegistrationObjects`, 로그)을 켭니다.
- 실기기 반복(접기·펴기·회전 20, 플레이어 30, 곡 넘기기 50, 분할 20) 뒤 `dumpsys meminfo` 비교는 체크리스트로 요청합니다.

### 배치 J — 준비 문서 (코드 변경 없음)

- 10.1: `DESIGN_M3E_PLAN.md` → `docs/DESIGN_PLAN.md`(git mv 후 다시 씀). One UI 9 모양 + M3E 색 역할 + 유리, 플레이어는 U1 기준. M3E 도형·물결 막대·버튼 그룹은 빼고 스프링은 Standard만 쓰는 안(승인되면 `graphics-shapes` 요청 철회).
- 삼성 One UI 문서는 버전 표시가 없고 수치가 그림에만 있음 → Fold6·Tab S10+ 캡처 요청(승인 항목 C5).
- 스포티파이 디자인 지침이 표지의 흐림·겹침·자르기·조작 버튼 덮기를 금지함. 반사, 표지 흐림 배경, 정보 화면 카드와 부딪힐 수 있어 승인 항목 C4로 올림.
- 10.2: 아이콘 현황표는 `DESIGN_PLAN.md` 부록 A. 런처 4종 모두 Prism 원본, 단색 레이어는 Classic에만. `Icons` 69 → 65종(AOD, LAYOUT 3개 삭제), 새 그림 없음. `Icons.SPOTIFY`가 로고를 닮게 직접 그린 것이라 결정 필요.
- 10.3 (보고만): ① `Lyrics.Line`(143행)에 `trans` 옆 발음 필드와 생성자 인자 추가 ② `Lyrics` 캐시 읽기·쓰기(1475·1512행 부근 JSON)에 발음과 출처 키 추가 ③ `Lyrics` 304~310행: 출처 번역을 지우는 단계(304행)와 기계 번역 단계 사이에 기기 폴더 자료 가져오기를 넣고, 채워지면 `transEngine`에 출처를 적음(304행이 지우지 않고, `hasTranslations`로 기계 번역도 건너뜀 = 외부 자료 우선) ④ `LyricsTranslate.translate`는 줄을 모두 덮어쓰므로(103행) 바꾸지 않고 ③의 순서로만 막음 ⑤ `NowPlaying` 가사 그리기(`transLayouts`, 6225행 부근)에 발음 줄 레이아웃을 하나 더 두고 3줄 높이를 계산.

### U1 사용자 피드백 1차 (2026-12-01, 폰·펼친 화면. 태블릿은 다음)

- 정보 카드: 라이트 테마에서 유리가 흰색이 되어 흰 글자가 안 보였음 → `Glass.Surface.rawTint`로 카드만 어두운 유리(0x8C141416).
- 넓은 화면 가사·대기열: 좌우 12dp(28), 가사 안쪽 16dp(28), 글자 26~36sp(30~42), 줄 간격 24dp.
- 커버 화면 가사 줄: 가운데 정렬, 단어 타이밍이 있으면 단어별로 채움(`NowPlaying.wordProgress`).
- 음질 배지: 비트퍼펙트 어시스트가 꺼져도 출력의 비트/샘플레이트를 표시(내장 스피커 포함, 값을 모르면 숨김).
- 커버 ↔ 가사(폰): 표지가 모서리로 줄어드는 대신 페이지 슬라이드(PixelCopy로 지금 화면을 찍어 함께 밀기, 380ms).
- 분할 패널: 미니 바에서 자라나는 대신 오른쪽 끝에서 밀려 들어오고 나감(Spotify 참고).
- 분할이 있는 창의 전체 화면: 아래로 끌어 닫기 없음. 미니 바 전체 화면 버튼은 분할을 연 뒤 전체 화면으로.
- 사용자 선택 "펼친 화면도 폰 화면처럼": 태블릿 UI는 긴 변 960dp 이상(`ScreenClass.tabletBrowseWindow`). Fold 안쪽은 폰 페이지·탭 바.

### 미러를 Cider 화면에 맞춤 (2026-12-01 11:13, 사용자 "Cider 구현된거랑 네거가 같냐")

- 지시서 숫자(반사 32%, 0.32)가 Cider 녹화와 달라서 버리고 녹화에 맞췄습니다. 표지는 상태바 뒤 맨 위부터(위쪽 워시·띠 없음), 반사는 표지 아래부터 플레이어 바닥까지 이어지며, 처음 22%는 선명하게 시작해 사라지고 그 아래는 점점 흐려지고(끝에서 `immBgBlur` 40dp) 검정 쪽으로 어두워집니다. 반사 투명도·높이 기본값은 1(100%)입니다. 둘 다 표지 비트맵에서 바로 만들어 동시 전환 구조는 그대로입니다.
- 스와이프·⏭로 들어오는 곡도 같은 층(배경, 표지, 반사)을 자기 표지로 그립니다(예전 미러 조각이 보이던 버그).
- 유리 카드: 어두운 칠을 줄이고(55% → 29%) 블러를 키워(28dp) 뒤의 반사가 비쳐 보이게 했습니다.

### 미러 지시서 (2026-12-01, 사용자 첨부 "Android Mirror Music Player" 지시서, "Siren 플레이어 안에 적용" 선택)

- 지시서는 별도 Compose 프로젝트(Compose·Coil·Media3)를 요구하지만, 사용자가 결정 카드에서 Siren의 기존 View 플레이어에 동작만 적용하기로 골랐습니다. 새 라이브러리는 없습니다. Cider APK는 규칙대로 열어 보지 않았습니다.
- 폰·사이드 패널 전체 화면 플레이어(`NowPlaying.IMMERSIVE`): 표지 아래 반사(표지 높이의 32%, 가장자리 0.32 → 중간 0.16 → 0, 약 1dp 블러), 플레이어 전체에 표지 블러 배경(40dp)과 어둡기(위 0.08, 가운데 0.25, 아래 0.85). 둘 다 표지로 그리는 비트맵 그 자체에서 바로 만들어 곡마다 한 번만 만들고, 다른 스레드를 기다리지 않습니다. 곡 전환은 옛 표지·반사·배경 위로 새 셋이 함께 겹쳐 나타납니다(350ms).
- 원본·반사·배경 불일치 방지: 반사·워시·배경은 자기 곡의 표지와 같은 비율로만 그립니다(`coverShare`, 태블릿 3단계 미러 포함). 빠른 연속 변경은 마지막 곡만 남고, 표지가 아직 없으면 이전 화면을 유지하며, 앨범아트가 없는 곡은 기본 그림(`NowPlaying.noArt`)입니다.
- 설정 > 플레이어 화면: 반사 투명도, 반사 높이, 배경 블러, 곡 전환 시간 4개 행 추가(3개 언어). 반사 모드(자동·항상·끔)는 원래 있던 설정을 씁니다.
- 태블릿 3단계(펼친 전체 창) 미러는 아직 예전 방식입니다.
- 테스트: `immersiveCoverMirrorAndBackgroundChangeTogether`(최초 재생, 다음·이전, 빠른 연속 변경, 표지 지연, 앨범아트 없음, seek), `immersiveSettingsRows`. 실기기 항목(화면 회전, 저사양 프레임)은 체크리스트로 요청합니다.

### 폴더블 지시서 (2026-12-01, "Compose 말고 지금 있는 것에 적용")

- Compose 데모는 별도 스레드에서 따로 진행 중이고, 여기서는 Siren의 View 플레이어에만 적용했습니다. 라이브러리는 추가하지 않았습니다. Spotify APK는 규칙대로 분석하지 않았습니다.
- 자세 감지(`Posture.kt`): 플랫폼 힌지 각도 센서(`Sensor.TYPE_HINGE_ANGLE`)로 반쯤 접힘(30~150°)을 읽고, 창이 화면 전체를 채우는 안쪽 화면(짧은 변 600dp 이상)에서만 접는 선을 화면 가운데로 봅니다. 세로로 세운 안쪽 화면이면 BOOK, 눕히면 TABLETOP입니다. AndroidX WindowManager가 주는 정확한 힌지 좌표는 쓰지 않으므로, 접는 선이 가운데가 아닌 기기는 평평한 것으로 처리됩니다.
- BOOK: 표지·반사·배경이 왼쪽 반, 제목·진행바·조작부가 오른쪽 반. TABLETOP: 표지가 접는 선 위, 제목·조작부가 아래. 접는 선 양쪽 24dp에는 아무것도 두지 않습니다(`NowPlaying.bookSlots`, `tabletopSlots`).
- 모핑(`NowPlaying.morphLayout`): 창 크기(접기·펼치기)나 자세가 바뀌면, 표지가 이전 자리(새 창 비율로 환산)에서 새 자리로 400ms 동안 움직이고, 조작부는 마지막 250ms에 페이드·슬라이드로 들어옵니다. 같은 비트맵을 계속 쓰고, 연속 변경은 그 순간 표지 위치에서 다시 시작합니다. 시스템 애니메이션이 꺼져 있으면 바로 바뀝니다. 탭 바·헤더는 기존 `morphFrom`을 그대로 씁니다.
- 테스트: `bookAndTabletopSplitThePlayerAtTheFold`, `foldAndUnfoldMorphThePlayer`. 실기기 항목(실제 힌지 각도, 프레임)은 체크리스트로 요청합니다.
- 2026-12-01 사용자: "힌지 모드는 필요 없어 좌우 스플릿 애니메이션만 잘 되면 되는거야". 자세 감지(`Posture.kt`), BOOK·TABLETOP 배치, 힌지 리스너를 다시 뺐습니다. 접기·펼치기 모핑(`morphLayout`)은 창 크기 변화용으로 남겼습니다. 테스트 `bookAndTabletopSplitThePlayerAtTheFold`는 없앤 기능의 테스트라 삭제했습니다.

### 2026-12-01 12:2x 태블릿·폴드 피드백

- 펼친 폴드 하단바: 패널이 열리고 닫힐 때 탭 묶음 가운데와 폭을 "지금까지 들어온 패널" 기준으로 계산해 중간에 오른쪽으로 부풀었다 돌아옴 → 열린 패널 기준 끝값으로 보간(`Dock.layoutGeometry0`).
- 패널 여닫은 뒤 탐색 화면: 옛 배치 사진이 늦게(320+220ms) 사라지며 스크롤과 겹쳐 보임 → 140+160ms, 화면을 만지면 바로 치움(`MainActivity.dispatchTouchEvent`).
- 태블릿 하단바의 사이드바(스플릿뷰) 버튼 삭제, 메뉴는 처음부터 펼침(`sidebarWanted` 기본 true). 플레이어를 열면 메뉴가 접히고 탐색:플레이어 3:7.
- 태블릿 70% 패널은 전체화면 배치(`wide`), 폴드 5:5 패널은 폰 배치 그대로. 두 단 전체화면 조건 960dp·1.2배 → 780dp·1.1배(폴드 가로 823×707, 태블릿 패널 약 980×876 포함).
- 두 단 ②: 가사 미리보기 3줄, 카드 위로(카드 위 끝 10dp 위에서 끝남), 어두운 띠 없음. 유리 카드에 ♡·…·볼륨 포함(가사 화면 카드와 같게).
- ③ 왼쪽 칸 채우기: 표지가 칸보다 좁으면 카드를 표지 아래 가운데, 표지 폭(최소 카드 폭)으로.
- 가사 검색: 제목도 아티스트도 다른 결과는 버림(LRCLIB·NetEase·QQ·Kugou·SimpMusic), 제목 정리에 tour·concert·session·acoustic 등 추가, 캐시 `lyrics_v8`.
- 줄 단위 시간만 있는 가사도 미리보기에서 글자 수로 나눠 채움(글자당 최대 0.45초).
- 전체화면 ②에서 위로 밀면 곡 정보 카드 시트(`SongInfoPanel` 재사용), 뒤로·아래로 끌기·위쪽 누르기로 내림. 지시서 결정 h(전체 화면에 곡 정보 없음)를 사용자 요청으로 바꿈. 테스트 `fullWindowSwipeUpShowsTheSongInfo`.
- 바뀐 테스트: `threeStagePlayerOnTabletWindows`의 "옆 패널은 wide 아님" → 1280에서는 wide.

### 2026-12-01 13:0x 피드백 (재생 바 카드·설정 이동·펼침 애니메이션)

- 재생 바(full-bleed strip): 플래토 폭(좌우 12dp) 카드, 아래 4dp 띄움. ☰(대기열) 버튼 삭제 → "재생 중" 글자 탭이 대기열, 썸네일·바 자체는 곡 정보. + 버튼 삭제(… 메뉴에 이미 있음).
- 재생 바·시트: 플래토와 같은 어두운 유리(라이트 테마에서도). 곡 정보 글자가 보이게.
- 전체화면 2단계: 아래 가운데 "곡 정보" 탭(누르면 곡 정보 시트). 빈 무대에서 위로 쓸어도 올라옴.
- 스와이프 곡 넘김: 들어오는 곡의 흐린 배경이 창 높이에 맞춰 넓게 그려져 나가는 곡을 덮던 것 → 각자 자기 페이지에만.
- Hi-Res 무지개: 어둡게 덮는 층 위로, 1.35배.
- 커버가 창보다 좁을 때(폴드 가로 측면 패널) 위·아래 미러 양옆을 페이드.
- 2단(폴드 가로, 태블릿 70% 패널): 카드 압축(♡·…를 제목 줄 오른쪽), 커버 가운데 높이에 맞춤, 커버 여백 32dp. 가사 미리보기는 현재 줄 + 다음 줄들(흐리게) 최대 3줄.
- 3단계: 가운데 녹는 폭 25%→12%, 카드 24dp 위로.
- 가사 미리보기 → 가사 전체: 미리보기 줄이 가사의 현재 줄 자리로 올라가며 커지고, 가사가 그 줄을 중심으로 위아래로 펼쳐짐.
- 탐색 탭: 폭이 바뀌어 다시 만들 때 보던 피드를 그대로 즉시 다시 그림(새 랜덤 피드·스피너 없음).
- 하단 탭에서 설정 제거(탭 3 스택은 유지), 우상단 프로필 메뉴 첫 항목 "설정". 사이드바에는 그대로.
- 우상단 프로필 버튼: Spotify 프로필 사진이 있으면 원형으로 표시. 프로필은 앱 시작마다 한 번 다시 읽음.
- 재생 바 카드의 아래 간격 10dp → 4dp(일반 폰에서 위쪽 반사 띠가 상태바 1.5배보다 작아지던 것). 태블릿 탭 알약 폭을 탭 3개 기준으로.
- 3단계: 카드를 올린 만큼 진행 바·조작·볼륨도 같이 올라가게(볼륨이 카드 밖으로 나가던 것).

### 2026-12-01 데모 분할 모션 이식 (사용자 "완벽해", 데모 3a69437)

- 옆 패널 열기·닫기 400/350ms, FastOutSlowIn(폰·전체창은 그대로).
- 재생 바 글자가 0~35% 동안 제자리에서 사라지고, 패널 글자·조작은 45%부터 제자리에서 나타남(24dp 아래에서 올라오며 0.92→1배).
- 페이지는 패널과 함께 매 프레임 폭이 줄고 늘어남(`MainActivity.squeezePlayer`/`squeezeFrame`). 새 폭으로 한 번에 다시 만들고, 탐색 그리드 타일은 예전 칸에서 새 칸으로 미끄러짐(FLIP). 사이드바는 왼쪽으로 빠짐. 띠는 페이지 오른쪽 끝을 따라감.
- 탐색 그리드: 열 수는 짝수만, 최대 4열(넓을 때 4, 패널 옆 2). 3열 단계 없음.
- 테스트(Robolectric)에서는 예전처럼 바로 폭을 바꿈.

### 2026-12-01 14:1x 기기 피드백 (d3a72b4)

- 스플릿 전환 버벅임: 영상에서 홈이 전환 중 빈 칸·스피너로 다시 불러오던 것이 원인. 이제 그 자리에서 바로 다시 그릴 수 있는 페이지(탐색)만 전환 시작에 새 폭으로 만들고(타일 이동), 나머지는 전환이 끝난 뒤 정지 화면 아래에서 다시 만듦.
- 2단(폴드 가로·태블릿): 가사 미리보기가 있으면 가사 줄과 카드를 합쳐서 커버 가운데에 맞춤. 곡이 가사를 얻거나 잃을 때 한 번 다시 배치.
- 전체화면 2단계(1단): 카드의 제목 줄–진행 바 간격 100 → 82dp(아티스트 줄이 진행 바 터치 영역에 겹치지 않는 최소). 커버 아래에 가사 두 줄 자리를 두고 커버를 위로. 전체화면에서는 커버 위 어두운 띠를 그리지 않음(커버 밖으로 삐져나오던 띠).
- 가사 기능(라이브 음원 가사, 단어 미리보기 버벅임, 발음, 번역)은 L1 스레드 담당.
- "홈" 큰 제목: 패널 옆(폰 UI)에서도 왼쪽 정렬(패널이 열리고 닫힐 때 가운데↔왼쪽으로 옮겨다니던 것).
- 태블릿 가로 3단계: "왼쪽 칸 채우기" 미러에서 커버가 칸 폭을 못 채우면(위가 잘린 작은 정사각형, 카드 뒤로 반사) 커버를 카드 위에 통째로.
- 사용자 결정(카드, 2026-12-01 14:16): "사이드 탭 완전삭제" = 왼쪽 사이드바. `Sidebar.java` 삭제, `MainActivity`의 열기·닫기·주차·폭 인셋(`contentInset`) 코드, `Dock`의 사이드바 폭·버튼·터치 영역, `Icons.SIDEBAR` 삭제. 태블릿은 아래 탭 줄만. 보관함 바로가기(`openLibrarySection`)는 메뉴에서 계속 씀.

### 2026-12-01 14:3x 기기 피드백 (e01f8e0)

- 홈 "나를 위한 추천 곡": 열 폭을 접은 폴드 페이지(369dp)에 꽉 차는 크기 하나로(`Widgets.trackColumnW`, 창 폭과 무관). 한 열씩 넘어가고(손을 떼면 가까운 열로), 아래에 페이지 점(`Widgets.PageDots`, 모두 보이면 숨김).
- 탐색 탭 새로고침: 줄과 가로 레일뿐인 페이지(`Page.rebuildsForWidth()`가 false)는 스플릿 전환 때 다시 만들지 않고 그대로 폭만 따라감. 다른 탭은 보일 때 다시 만듦. 기기 음악 탐색은 새로 만들 때마다 무작위로 다시 고르던 것을 같은 새로고침 안에서는 같은 결과로.
- 남은 일반 버벅임은 "Fix rendering jank on device" 스레드 담당.
- 넓은 전체화면 가사 미리보기 ↔ 전체 가사: 넓은 창 분기(`applyMode`)가 앞에서 끝나서 `unfoldFromLine`이 실행되지 않고 단순 슬라이드만 나오던 것을 `unfoldWide`로 고침. 커버 아래 줄이 오른쪽 가사의 현재 줄 자리(왼쪽 끝 맞춤)로 이동하며 커지고, 가사가 그 줄을 중심으로 위아래로 펼쳐짐. 가사 → 커버로 닫을 때 같은 길로 접힘.
- 전체화면 곡 정보가 기기에서 안 열리던 원인: 곡 정보 시트(`wideInfo`)와 "곡 정보" 탭(`wideHandle`)이 `NowPlaying` 자식인데, `NowPlaying.onMeasure/onLayout`이 `content`만 재고 배치해서 둘 다 0x0이었음(테스트는 상태값만 봐서 통과). 둘을 아래 가운데로 재고 배치. `fullWindowSwipeUpShowsTheSongInfo`에 크기·위치 단언과 탭으로 열기 추가.
- 폴드 커버화면 가로(폰 가로 배치 `layoutLand`) "통일성 있게": 오른쪽 열 전체를 유리 카드(`infoCard`)로 감싸고(제목 위 16dp ~ 아래 줄 아래 12dp), 제목·아티스트 왼쪽 정렬, ♡·…는 제목 줄 오른쪽(전체화면 카드와 같음). 가사·대기열을 열면 커버 썸네일이 카드 제목 줄로 오므로 카드는 그동안 흐려짐.
- 태블릿 가로 3단(커버 위 카드 배치) "앨범아트 크게, 플레이어 넓게": 카드 줄 간격을 줄이고(배지는 시간 줄 사이라 별도 줄 없음, 진행바→조작 66dp, 조작→볼륨 50dp), 커버 위 여백 8dp, 카드 아래 16dp. 남는 높이만큼 커버가 커지고 카드는 커버 폭을 따름(`TIGHT_TRANSPORT_DP`, `TIGHT_VOLUME_DP`).

### 2026-12-01 15:2x 기기 피드백 (258e4f1)

- 가사 전환 "CIDER 처럼"(화면 녹화 참고, 움직임만): 줄이 날아가 커지던 펼침 대신, 커버 아래 미리보기 줄이 처음 30% 동안 살짝 올라가며 사라지고 가사 전체가 36dp 아래에서 떠오르며 나타남(`lyricsIn`). 폰·넓은 창 모두, 미리보기 줄이든 버튼이든 가사를 열고 닫을 때 같음.
- 곡 정보 "가사처럼 사이드로": 넓은 창의 곡 정보는 아래 시트 대신 오른쪽 칸(가사·대기열과 같은 자리, `PANEL_INFO`=3)에 열림. 위로 쓸기나 "곡 정보" 탭으로 열고 뒤로 가기로 닫음. 탭은 아래 가운데(이 기기 칩과 겹침)에서 오른쪽 위로.
- 나를 위한 추천 곡: 접힌 폭 기준으로 들어가는 만큼의 열을 페이지 폭에 꽉 맞게 늘리고, 다음 페이지가 엿보이지 않게 페이지 단위로 넘김(`Widgets.trackPaging`). 점은 왼쪽 여백에 맞춤, 페이지당 하나.
- 폴드 가로 스플릿 5:5: 디스플레이 크기를 줄여 840dp를 넘는 폴드 안쪽 화면이 태블릿 3:7로 잡히던 것. 거의 정사각(긴 변/짧은 변 < 1.22) 화면은 태블릿 분할을 쓰지 않음(`SplitRatio.nearSquareScreen`). 5:5면 패널이 폰 배치라 커버가 칸 폭을 채움(3:7 패널에서는 폭에 비해 높이가 모자라 가운데 정사각형이 됐음).
- 홈 큰 카드 크기 줄임(`Widgets.posterW`). 사용자 선택(카드 "많이 들은 곡·최근 앨범"): 최근 앨범 카드 줄 아래 "최근 들은 곡", 나를 위한 추천 곡(4주 많이 들은 곡) 아래 "많이 들은 곡 · 6개월"을 작은 정사각 타일 줄로 추가(최근 앨범과 4주 곡은 이미 홈에 있어 겹치지 않는 것으로). 탐색 타일 96→136dp(`ExplorePage.SHELF_DP`, 통합 브랜치).

- 폰 하단 바 둘(탭 바, 음악 바): 창 옆 여백 16→10dp, 최대 폭 420→460dp, 탭 바 높이 60→66dp, 음악 바 54→60dp(`Dock.PHONE_*`).
- 검색 추천어: 결과 위에 최대 7줄 카드로 떠서 찾은 노래를 화면 밖으로 밀던 것을 한 줄 칩 레일로(`SearchPage.renderSuggestions`).
- 전체화면 곡 정보 축소 패널(사용자 선택 "맨 아래, 스플릿과 같게"): 넓은 창 맨 아래에 스플릿 화면 아래 줄과 같은 유리 띠(`wideStrip`, 64dp, 최대 760dp)로 커버 썸네일·곡 이름·앨범을 보여 줌. 누르면 오른쪽 곡 정보 칸이 열리고 다시 누르면 닫힘. 플레이어 카드는 띠 위 14dp까지.
- 플레이어 메뉴(더 보기 …, Hi-Res 오디오 배지, 이 기기/Spotify Connect) "전체 톤이랑 안맞아. 해당 버튼 주변에서 팝업으로": 창 아래 흰 시트(손잡이·가운데 제목) 대신 누른 버튼 위에 겹쳐 열리는 어두운 유리 카드(라이트 테마에서도, 흰 글자, 폭 248~340dp, 작은 제목은 글자 줄에 맞춤). 가운데 버튼(Hi-Res 배지)은 그 가운데에서, 가장자리 버튼은 그 모서리에서 자람(`GlassMenu.sheet`, `popTint`). 새 테스트 `playerMenusArePopoversAtTheirButton`.
- "하이래스 무지개 돌려줘": 커버 둘레 빛과 배지 테두리가 등급마다 금색·파란색 단색이던 것을 모든 Hi-Res 등급에서 도는 무지개로(세기만 금 80%, 파랑 90%, 마스터 100%, 반짝이는 마스터만). 등급 계산(`AudioInfo.evaluateHiResTier`)은 그대로.

### 2026-12-01 16:1x 기기 피드백 (229d5c6)

- 팝업이 밝은 유리 + 흰 글자로 안 보이던 것: `Glass.Surface`가 테마의 서리 색을 섞어 어두운 색이 옅어졌음. 팝업은 색을 그대로 쓰고(`rawTint`) 더 짙게(`popTint`).
- "플레이어 안 구성요소 어디든 통일. 그게 플래토 디자인의 핵심": 넓은 창 2단계(한 열)도 가사 카드·두 열과 같은 카드 하나로: 제목·아티스트 왼쪽, ♡·…는 제목 줄 오른쪽, 진행바, 조작, 볼륨(카드 안). 
- "재생띠 터치했을땐 재생중만 나오게. 곡 정보는 스크롤 업 했을때만": 띠(썸네일 포함)를 누르면 대기열(지금 재생 중), 위로 쓸면 곡 정보.
- "가사도 오른쪽에 내지 말라고", "가사 미리보기에서 확장되는 애니메이션!"(Cider 녹화): 전체화면(넓은 창)에서 가사·대기열을 오른쪽 칸(3단계)으로 나누지 않고 그 자리에서 펼침(`WIDE_INLINE`, `inlineK`). 커버는 카드 제목 줄 왼쪽 48dp 썸네일로 줄고 제목은 그만큼 오른쪽으로, 카드는 그대로, 가사는 카드 위 공간(두 열이면 커버가 있던 왼쪽 반)에 미리보기 줄이 사라지며 떠오름. 3단계 코드(`sideK`)는 남겨 두었지만 쓰지 않음.
- 곡 정보: 사용자 선택 후 정정("아니", 플레이어 아래로 이어짐): 위로 스크롤하면 플레이어(커버·카드)가 손가락을 따라 올라가고 곡 정보가 바로 아래에서 따라 올라와 창을 채움. 놓으면 1/4 넘거나 빠르게 튕기면 끝까지. 뒤로 가기·맨 위에서 아래로 끌면 내려감. 오른쪽 칸(`PANEL_INFO`) 사용 안 함.
- "가사 미리보기 번역까지는 보여주기": 미리보기 줄 아래에 그 줄의 번역(`Line.trans`, 한국어 자막 설정이 켜졌을 때)을 16sp로 흐리게, 최대 2줄. 번역이 있으면 원문은 2줄까지, 넓은 창 한 열은 미리보기 자리를 3줄로.
- "전체화면 가사버튼 필요없음": 넓은 창에서 가사 버튼 숨김(가사는 미리보기 줄이나 커버로), 띠가 카드 폭 전체.
- "최근재생중이 올라갔으니 글자 숨김", "재생 디바이스가 아닌 재생목록 제목 아니면 작은 글씨로 아랫줄": 넓은 창 띠에서 "재생 중" 라벨을 없애고 재생목록 제목을 첫 줄 전체 폭으로, 출력 이름은 그 아래 12sp로 작게. 출력 아이콘만 오른쪽 끝.
- "지금 재생 pill 곡률 one ui에 맞추기": 넓은 창 띠를 One UI Now Bar처럼 완전한 캡슐(높이의 절반)로(`GlassChip.capsule`). 전체 M3E·One UI·Frosted glass 정리는 별도 서브 브랜치(조정자 담당).
- 띠의 출력 이름은 이 기기여도 표시(칩이 하던 일). 폰 띠는 그대로 스피커일 때 아이콘만.
- 곡 정보 띠: 창 폭 대신 카드 폭(오른쪽에 가사 버튼), 예전 "이 기기" 칩이 있던 카드 아래 줄. 출력(Connect) 아이콘·이름이 띠 오른쪽 끝에 들어가 칩 삭제, 띠 글자가 대기열(지금 재생 중)을 열어 대기열 버튼 삭제. 3단계에서는 띠와 가사 버튼이 오른쪽 칸 아래로.

### U1 바뀐 테스트

| 테스트 | 처리 | 이유 |
|---|---|---|
| `PrismUiTest` AOD 열기·닫기(73_aod), (9) AOD 단언 묶음 | 삭제 | 3.1 |
| `PrismUiTest`·`ScreenChangeTest`의 `aodBtn` 단언(배치·겹침·시트·제목 줄) | AOD 부분만 삭제 | 3.1 |
| `ScreenChangeTest.otherStylesAndLayoutsKeepTheirPlayer`, `gPhoneHasTheNewLayoutAndGLook` | AOD 열기 단언 삭제 | 3.1 |
| `PrismUiTest` 9531 알약 위치 단언 2개 | 삭제 | 3.2 |
| `ScreenChangeTest.tapGrabber` | 알약 대신 같은 좌표 탭 | 3.2 |
| `assertBleedLayout` | ♡·… 제목 줄 → 조작 줄 양 끝, 제목 오른쪽 여백까지, 배지 시간 줄 가운데, 칩 없음 | 3.3, 4.3 |
| `otherStylesAndLayoutsKeepTheirPlayer`, `storedPrismStyleIsIgnored` | ♡·… 자리 단언을 조작 줄로 | 4.3 |
| `sheetMorphLeavesNothingBehind` | …가 조작 줄과 함께 올라감 | 4.3 |
| `phoneOutputNameIsAPlainLabel` → `phoneOutputNameIsInTheStrip` | 기기 이름이 하단 바로 | 3.3 |
| `PrismUiTest.wideFoldableUsesTabletLayout` | 800x600dp 폴드 가로: 커버가 왼쪽 절반 가운데(2단) | 사용자 2026-12-01 폴드 회전 좌우분할 |
| `threeStagePlayerOnTabletWindows` | 1280 패널(70%)이 2단이면 커버가 패널 왼쪽 절반 가운데 | 사용자 2026-12-01 3:7 플레이어를 전체화면 스타일로 |
| `infoStageLyricsAreLarge` | 1280 패널은 가사 크기 22~26sp(전체화면 기준) | 같음 |
| `sidePanelUsesTheNewLayout` | 1280: 전체화면 스타일인지만 확인, 폰 레이아웃 단언은 707에서만 | 같음 |
| `washMeetsTheGuttersWithoutASeam` | side1280 경우 삭제(그 화면에 거터가 더 이상 없음), w412dp는 유지 | 같음 |
| `tabletBottomRowHoldsTabsSearchAndMusicBar` | 사이드바 버튼 탭 → `openSidebar` (버튼 삭제된 기능) | 사용자 2026-12-01 스플릿뷰 전환 버튼 삭제 |
| `fullWindowSwipeUpShowsTheSongInfo` | 시트 크기·아래 가운데 단언 → 오른쪽 칸(패널 3)과 오른쪽 위 탭, 이 기기 칩과 안 겹침 | 사용자 2026-12-01 곡 정보 사이드로 |
| `fullWindowSwipeUpShowsTheSongInfo` (2차) | 오른쪽 위 탭 → 맨 아래 축소 띠가 보이고 칩과 안 겹치며 카드 아래, 띠 누르면 열림 | 사용자 2026-12-01 축소 패널 맨 아래 |
| `fullWindowSwipeUpShowsTheSongInfo` (3차) | 띠가 칩과 안 겹침 → 칩·대기열 버튼 없음, 출력이 띠 안, 띠가 카드 폭 안, ♡·…·볼륨이 카드 안 | 사용자 2026-12-01 플래토 통일 |
| `fullWindowSwipeUpShowsTheSongInfo` (3차) 띠 누르는 자리 | 띠 가운데 → 글자와 출력 사이 빈 곳(가운데에 글자가 옴) | 같은 변경 |
| `fullWindowSwipeUpShowsTheSongInfo` (4차) | 띠 누르면 곡 정보 → 누르면 대기열(패널 2), 띠에서 위로 쓸면 곡 정보 | 사용자 2026-12-01 재생띠 터치 |
| `fullWindowSwipeUpShowsTheSongInfo` (5차) | 오른쪽 칸(패널 3)·오른쪽 반 → 패널 없음, 곡 정보가 창 가운데를 채우고 플레이어가 창 높이만큼 위로 | 사용자 2026-12-01 플레이어 아래로 이어짐 |
| 새 테스트 `fullWindowLyricsOpenInPlace` | 추가 | 사용자 2026-12-01 가사 제자리 펼침 |
| 3단계(오른쪽 칸) 테스트 6개: `infoStageCardAlwaysHoldsTheControls`, `infoStageCoverStaysWholeWithoutReflection`, `threeStagePlayerOnTabletWindows`, `nonSquareCoverFitsWithoutHeavyCrop`, `infoStageBoundaryDragsTo40And60`, `infoStageGapMeetsTheCoverWithoutASeam` | 3단계에 들어가는 지점에서 제자리 펼침(3단계 없음, 커버 썸네일이 카드 위, 패널 표시)을 확인한 뒤 건너뜀(skipped). 그 앞의 2단계 단언은 그대로. `WIDE_INLINE`을 끄면 원래대로 실행 | 사용자 2026-12-01 오른쪽 칸 삭제 |
| `hiddenSongInfoTakesNoTapsFromLikeAndMore` 전제 | 숨은 아티스트 줄이 ♡·… 아래 → 아래에 있거나 버튼과 아예 안 겹침(♡·…가 제목 줄로) | 사용자 2026-12-01 플래토 통일 |
| `infoStageCardAlwaysHoldsTheControls` 출력 칩 | 칩이 오른쪽 아래·가사·대기열 옆 → 띠 안의 출력, 띠가 오른쪽 아래·가사 버튼 옆 | 사용자 2026-12-01 Connect·지금 재생 중 띠에 통합 |
| `threeStagePlayerOnTabletWindows` 707 제목 | 커버 아래 가운데 → 커버 아래 열 왼쪽 끝(두 열과 같음) | 사용자 2026-12-01 플래토 통일 |
| `tabletBottomRowHoldsTabsSearchAndMusicBar` 탭 바 여백·폭 단언 | 16dp·420dp → `Dock.PHONE_BAR_SIDE_DP`(10dp)·`PHONE_BAR_MAX_DP`(460dp) | 사용자 2026-12-01 하단바 넓게 |
| `currentLyricLineShowsBeforeOpeningLyrics` | 싱크 없는 가사 "가사 보기", 가사 없음 확인 단언 추가 | 3.4 |
| M3 폴드 단계 테스트의 출력 이름 단언 | 폰 배치는 `chipText`로 확인 | 3.3 |
| `PrismUiTest` 긴 제목(99a) | ♡ 왼쪽 대신 오른쪽 여백·♡와 겹치지 않음 | 4.3 |
| `PrismUiTest` 기기 메뉴 원천 숨김, G 겹침 검사 | `chip` 대신 `outBtn` | 3.3 |
| 새 테스트 `waveHasNoSpikeAtTheStart`, `qualityBadgeShortensInSteps`, `lyricLineGrowsUpAndClosesTheDoorsWithoutLyrics` | 추가 | 3.5, 3.3, 3.4 |
| `swipeCoverSwitchesBetweenCoverAndLyrics` → `swipeCoverChangesTheSong` | 가사로 넘김 → 다음·이전 곡, 문턱 미만 제자리, 가사·대기열에서 넘김 없음, 뒤로 가기로 가사 닫기 | 4.4, 3.6 |
| `rightwardSwipeOnTheCoverPageDoesNothing` → `coverSwipeIgnoresEdgesTheTurnedCoverAndNothingToGoTo` | 오른쪽 넘김은 이제 이전 곡. 가장자리·뒤집힘·곡 없음(고무줄) 확인 | 4.4 |
| `swipeTakesOverAPageTurn`, `pageDotsTurnThePageForTalkBack` | 삭제 | 지시서가 없앤 기능(가사 화면으로 넘기기, 페이지 점) |
| 앨범 뒤집기 테스트 3개(`touch` → `longPress`) | 탭 대신 길게 누르기, "탭으로는 뒤집히지 않음" 추가 | 4.5 |
| `reflectionIsSmooth` | 반사 매끄러움 검사 구간을 가장자리 16dp 아래 → 반사 중간부터, 위쪽 띠는 배경 쪽 40%로 | 4.2(가장자리는 일부러 선명) |
| 새 테스트 `reflectionIsSharpAtTheEdgeAndBlursWithoutSteps` | 추가(그림 4장: 체크무늬, 밝은·어두운·촘촘한 표지) | 4.2 |
| 페이지 점 위치를 쓰던 반사·배치·겹침 단언 8곳 | 점 대신 같은 줄(`dotsY0`) 또는 제목 기준. `assertBleedLayout`은 가사 줄이 제목 바로 위인지 확인 | 4.4, 4.1 |
| 시트 테스트(`assertPanelShown`, 시트 열기·대기열 확인 묶음) | 하단 바로 올리면 곡 정보, 대기열은 `queueBtn`으로. 하단 바 목록의 `lyricsBtn` → `queueBtn` | 4.6 |
| "시트가 내려가 있으면 표지 넘김" 단언 | 가사로 넘어감 → 다음 곡(`LocalMusic.index`) | 4.4 |
| `nothingQueuedLinesUpWithTheQueue`, 하단 바 버튼 목록 2곳 | `lyricsBtn` → `queueBtn` | 4.6 |
| 새 테스트 `sheetShowsSongInfoAndTheQueueButtonSwitches` | 추가(카드 표시·숨김, 기기 음악 구성, 429 때 요청 없음, 전환 버튼) | 4.6, 5 |
| `threeStagePlayerOnTabletWindows` 외 `modeFull`·`modeInfo` 클릭 9곳 | 가사·대기열 버튼(`showPane`, `centred`)으로 | 6.4 |
| 하단 바 버튼 묶음(`assertStrip` 류, `bottomStripShowsWhereItPlaysFrom`, `otherStylesAndLayoutsKeepTheirPlayer`, `sidePanelUsesTheNewLayout`, `queueSheetFollowsTheFinger`, `lyricsPageGoesFullScreen`, `PrismUiTest.deviceMusicAndPlayerStyles`) | `queueBtn`·`addBtn` 표시 단언 → 숨김(GONE) 단언, 대기열은 `fromName` 탭, 추가는 … 메뉴 | 사용자 2026-12-01 ☰ 삭제·+ 를 … 로 |
| `sheetShowsSongInfoAndTheQueueButtonSwitches` | 곡 정보는 썸네일(`fromArt`), 대기열은 글자(`fromName`, 대기열이 떠 있으면 내림) | 같음 |
| `swipeCoverChangesTheSong` 대기열 옆 끌기 | 끄는 줄을 글자 줄 → 손잡이 줄. 손잡이 탭으로 시트가 내려가는 것은 허용, 가사로 넘김·곡 바뀜은 여전히 실패 | 같음 |
| `queueSheetFollowsTheFinger`, `gPhoneHasTheNewLayoutAndGLook`, `bottomStripShowsWhereItPlaysFrom` | 글자 탭 = 대기열, ☰ 대신 글자 확인, 대기열 내리기는 뒤로 가기 | 같음 |
| `threeStagePlayerOnTabletWindows` 2단 제목 | 오른쪽 칸 가운데 → 칸 왼쪽 끝(칸 자체는 오른쪽 절반 가운데) | 사용자 2026-12-01 3:7 균형 |
| `tabletTwoColumnsOnItsSideAndNoSplitUpright` 순서 | ♡는 조작 아래 → 제목 줄 오른쪽 | 같음 |
| `infoStageCoverStaysWholeWithoutReflection` 무대 색 비교 | 커버 아래 24·48dp → 커버와 카드 사이 1/3·2/3 지점(최대 24·48dp) | 사용자 2026-12-01 카드 올림 |
| `sidebarToggleKeepsEveryPagesAnchor` | 열 수가 같거나 절반이면 그 줄이 그대로 맨 앞, 아니면 예전 단언 | 사용자 2026-12-01 데모(짝수 열) |
| 사이드바 테스트 `sidebarFollowsTheWindow`, `sidebarToggleKeepsEveryPagesAnchor`, `sidePanelWithTheSidebarKeepsTheExploreRow`, `parkedSidebarComesBackAfterSearch`, `SirenForkTest.sidebarHasNoYtmText` | 삭제 | 사용자 2026-12-01 사이드바 완전 삭제 |
| 사이드바 열기·닫기 호출과 사이드바 단언(`pagesBesideTheSidePanelFollowTheirOwnWidth`, `threeStagePlayerOnTabletWindows`, `foldUnfoldKeepsSearch`, `tabletBottomRowHoldsTabsSearchAndMusicBar`, `bottomRowTabsHaveNoHiddenSidebarButton`, `assertNoPlayerInset`, `PrismUiTest.screensWide`·`foldableAsTablet`·G 태블릿 그림) | 사이드바 부분만 삭제. 아래 줄이 창 왼쪽부터인지, 사이드바 클래스가 없는지 확인 추가 | 같음 |
| `pagesBesideTheSidePanelFollowTheirOwnWidth` 큰 제목 정렬 | 패널 옆 가운데 → 태블릿과 같은 왼쪽 | 사용자 2026-12-01 "홈 글자 옮겨다니는거" |
| `threeStagePlayerOnTabletWindows` 배치 단추 단언 | 왼쪽 위 3개 → 오른쪽 위 `modeSide` 하나. 패널 최소 360 → 320dp | 6.4, 6.3 |
| 3단계 표지 탭(조작부 보이기·숨기기) 단언 2곳 | 표지 탭 = 전체 화면으로 | 6.5 |
| `infoStageCompactCardShowsControlsWhenTapped` → `infoStageCardAlwaysHoldsTheControls` | 접힌 카드·타이머 대신 항상 펼친 카드 | 6.5 |
| `infoStageCardSpeaksItsState` | 삭제 | 지시서가 없앤 기능(카드 보이기·숨기기 안내) |
| `infoStageCompactCardHoldsTheQualityBadge` → `infoStageCardHoldsTheQualityBadge` | "접힘" 단언 → "펼침" | 6.5 |
| `assertBottomRowBesidePanel` | 폰 크기 영역이면 폰 탭 막대 확인 | 6.2 |
| 새 테스트 `musicBarFullScreenButtonAndTheFullWindowLyricLine`, `infoStageBoundaryDragsTo40And60`, `splitBandAndRatioBesideThePages`, `pagesBesideTheSidePanelFollowTheirOwnWidth`, `ScreenClassTest.splitPlayerOnlyInWindowsThatAreNotTall` | 추가 | 6.1~6.5, 7.2 |
| 2단계 표지·제목 가운데 단언 4곳 | 2단 창(1280dp)에서는 왼쪽 절반 가운데 표지, 오른쪽 열 제목 | 7.1 |
| 새 테스트 `tabletTwoColumnsOnItsSideAndNoSplitUpright` | 추가 | 7.1, 7.2 |
| 새 테스트 `backgroundCandidatePictures` | 추가(후보 그림 30장, 8.2 명암비 검사) | 8 |
| `backgroundCandidatePictures` → `backgroundPictures` | 이름 바꿈. 후보 대신 고른 A만 찍고(13장, MASTER 1장 포함) 8.2 명암비 검사는 그대로 | 8 |
| PC 실행 뒤 고친 넘김 테스트 5곳(`swipeCoverChangesTheSong`, `dragBesideTheSidePanelStaysThePages`, `sidePanelUsesTheNewLayout`, `slowPartWay`, 대기열 시트 넘김) | 곡이 바뀌는지 확인, 재생 길이를 주는 `ShadowMediaPlayer` 설정 추가. 대기열 "넘김 없음"은 시트 머리에서 끌기 | 4.4 |
| `currentLyricLineIsCurrentWhenSwipingBack` | 넘김 대신 뒤로 가기로 가사 닫기 | 4.4 |
| 카드 테스트, 미니 바 다음·재생 탭 좌표 | 기기 음악이면 ♡ 건너뜀, 전체 화면 단추가 있으면 40dp 왼쪽 | 6.1, 6.5 |
| `flippedAlbumEndsAboveTheLyricLine`, `coverFlipsToTheAlbum` | 가사 줄 위치를 뷰 윗변 대신 `nowLineTapTop`(줄의 탭 영역)으로, 가사 줄 탭은 그 안에서 | 10.3(가사 줄 3줄 높이) |
| 3단계 배경 단언(`infoStage…`) | 단색 대신 오른쪽 절반 명암비, 가장자리는 배경과 비교. 짧은 창에서 카드가 표지 아래를 덮으면 그 위에서 확인 | 8.2 A, 6.5 |
| `tabletBottomRowHoldsTabsSearchAndMusicBar`, `gPhoneHasTheNewLayoutAndGLook`, `bottomStripShowsWhereItPlaysFrom` | 707 패널 옆은 폰 탭 막대. 하단 바는 `queueBtn` 있고 `lyricsBtn` 없음 | 6.2, 4.6 |
| `splitBandAndRatioBesideThePages` | 두 번째 끌기 거리를 옮겨진 패널 위치에서 계산(테스트 버그) | 6.3 |
| `splitBandAndRatioBesideThePages` 띠 모양 반복 | 가·나 둘 → 고른 나만(그림 `u1_f_band_na_*`), 끌기 확인도 나로 | 6.3 |
| 테스트 도우미 `noLyrics` | 앞 테스트가 캐시에 넣은 가사도 지움(정적 캐시가 테스트 사이에 남음) | 3.4 |
| 실패 메시지 진단 추가 4곳(가사 없음, 반사 매끄러움, 띠, 뒤집기) | 단언은 그대로, 메시지만 | — |
| `sidePanelHasTheTopStackSmoothMirrorsAndLyricLine` 위쪽 띠, `infoStageShowsTheWholeCover` 반사 | 매끄러움 검사 구간을 `reflectionIsSmooth`와 같게(띠는 배경 쪽 40%, 반사는 중간부터) | 4.2 |
| `coverFlipsToTheAlbum` 길게 누르기 | 10ms씩 기다림. 애니메이터가 누르는 동안 끝나 버리는 환경(Windows Robolectric)에서는 중간 단계를 `setCurrentFraction`으로 재현 | 4.5 |
| `reflectionIsSmooth`, `sidePanelHasTheTopStackSmoothMirrorsAndLyricLine` 반사 구간 | 중간부터 → 3/4 지점부터(최소 높이 16 → 12dp). 폰의 "4dp마다 20%" 검사와 충돌해 사용자가 2026-11-30 선택 | 4.2 |
| `infoStageCoverStaysWholeWithoutReflection`, `infoStageShowsTheWholeCover` 오른쪽 끝·Never | 무대 단색 대신 바로 옆·위·아래 배경과 비교(표지 옆 틈은 16dp 위 픽셀) | 8.2 A |
| `sidePanelHasTheTopStackSmoothMirrorsAndLyricLine` 가사 줄 위치 | 뷰 윗변 대신 `nowLineTapTop` | 10.3 |
| `infoStageShowsTheWholeCover` 1280×800 | 반사 매끄러움: 카드(항상 펼침)와 그림자가 창 아래까지 덮으면 대신 그 사실을 확인, 창 아래 24dp(내비게이션 어둡게)는 제외. 2단 창은 표지가 2·3단계 모두 왼쪽 절반이라 "움직임" 대신 "미끄러지는 내내 왼쪽 절반 안" 확인. 1280×600 틈 검사는 카드·그림자와 창 아래 24dp 위까지, 2차 차분은 3×3 평균으로(틈이 8.2 A의 디더된 그라데이션으로 녹아 디더 두 겹의 잡음만으로 7/255) | 6.5, 7.1 |
| `topStackOrder` 반사 선명도 | 표지 아래 60dp → 44dp(60dp에서는 이미 다 흐림) | 4.2 |
| `sidePanelUsesTheNewLayout` 반사 만든 횟수 | 3 → 3+2(넘김 두 번이 곡을 바꿔 표지마다 새 반사) | 4.4 |
| `infoStageCoverAndColourBackground` 반사 위치 | 카드가 덮으면 카드 오른쪽 옆에서 확인 | 6.5 |
| `ScreenChangeTest.threeStagePlayerOnTabletWindows` "back to the split" 자리 | 오른쪽 위 → 왼쪽 위 | 사용자 피드백 2차(2026-12-01) |
| `sidePanelUsesTheNewLayout` "expand" 자리 | 오른쪽 위 → 왼쪽 위 | 사용자 피드백 3차(2026-12-01) |
| `PrismUiTest.screensWide`, `wideFoldableUsesTabletLayout`, `portraitFoldableUsesTabletLayout`, `SirenForkTest.unfoldedFoldableUsesTabletUi`, `ScreenClassTest` Fold6 inner | 펼친 폴드(707dp 등): 태블릿 UI → 폰 페이지·탭 바 | 사용자 피드백 1차: 태블릿 UI는 긴 변 960dp 이상에서만 |
| `PrismUiTest.foldableAsTablet` | 690dp는 폰 페이지 확인, 사이드바 부분은 1280×800 창에서 | 피드백 1차 |
| `ScreenChangeTest` 사이드바·탭 바 테스트(`sidebarToggleKeepsEveryPagesAnchor`, `sidePanelWithTheSidebarKeepsTheExploreRow`, `parkedSidebarComesBackAfterSearch`, `sidebarFollowsTheWindow`, `pagesBesideTheSidePanelFollowTheirOwnWidth`, `tabletBottomRowHoldsTabsSearchAndMusicBar`, `tabletMusicBarProgressMovesByItself`) | 707dp·800×600 창 → 1000×800·960×600 창(같은 단언) | 피드백 1차: 그 창들은 이제 폰 UI |
| `ScreenChangeTest` 707dp 사이드 패널 열기(10곳) | 태블릿 UI일 때만 `onMini()` → 항상 `onMini()`(폰 페이지에서도 사이드 패널은 그대로) | 피드백 1차 |
| `foldUnfoldKeepsStackScrollAndPlayer`, `threeStagePlayerOnTabletWindows`, `closingPlayerKeepsNoInset` | 707dp 단계의 "태블릿 UI" 단언 → 폰 UI, 사이드바 단언은 태블릿 UI일 때만 | 피드백 1차 |
| `musicBarFullScreenButtonAndTheFullWindowLyricLine` | 탭 뒤 1.2초 기다림(분할을 거쳐 전체 화면) | 피드백 2차 |
| `qualityBadgeShortensInSteps` "no badge" | 기본 출력(16bit/48kHz)은 배지에 bits/rate 표시, 모를 때만 배지 없음 | 사용자 피드백 1차(어시스트 꺼도 음질 표시) |
| `infoStageLyricsAreLarge` | 3단계 가사 30sp(1280은 36sp) 이상 → 22~26sp | 사용자 피드백 2차(가사 더 많이, 창 폭 가득) |
| `lyricsNoticeWrapsInsideThePane` 여백 | 큰 가사(여백 8dp)에서는 오른쪽 여백 20dp → 가사 여백 | 피드백 2차 |
| `ScreenClassTest` Tab S10+ 세로(824dp) | 태블릿 UI → 폰 페이지 | 사용자 피드백 4차(2026-12-01): 태블릿 UI는 안드로이드 창 크기 클래스 Expanded(폭 840dp 이상)에서만, 긴 변 960dp 규칙 대체 |
| sheetShowsSongInfoAndTheQueueButtonSwitches | 곡 정보 카드 개수를 원래 카드(슬롯 0~6)만 세도록 범위 지정, 시작할 때 리캡 기록 비움 | 사용자 2026-12-01 "다 넣고 빼보지 뭐": 곡 정보 아래 카드 8가지 추가(내 기록 카드는 리캡 기록에 따라 생김). 새 카드는 songInfoShowsYourHistoryAndDetails가 확인 |
| fullWindowSwipeUpShowsTheSongInfo 띠·음량 | 출력 이름이 제목 아래 → 같은 줄 오른쪽(아이콘 옆), 카드 안 vol 확인 → 기본 꺼짐 확인 | 사용자 2026-12-01 "두줄 쓰지 말고 각각", "볼륨은 일괄 선택사항으로. 난 필요없네" |
| tabletTwoColumns…, infoStageCardAlwaysHoldsTheControls, infoStageBoundaryDragsTo40And60, assertLandscapeFits | 음량 막대 검사는 옵션을 켠 상태에서(앞의 셋), 보일 때만(assertLandscapeFits) | 같은 이유(음량 막대 기본 꺼짐) |
| playerChoiceCards 언어별 초기화 | np_ctrl_pos·seek_style과 함께 player_volume도 지움(앞 언어에서 "올림, 음량"을 고른 값이 남지 않게) | 음량 막대가 별도 설정이 됨(2026-12-01) |

## 탐색 화면 정보량 개편 (2026-12-01~)

사용자 요청: 항목은 작게, 범주와 양은 많게. 한 번에 하나씩 묻고, 최대치로 만든 뒤 함께 깎아 나감.

- 사용자 선택: 칩 + 한 범주 대신 **작은 표지 가로 줄 여러 개**, 표지 **96dp**(96/112/128 중 가장 촘촘).
- 최대치 판(`Pages.ExplorePage.shelfSpecs`): 칩·큰 배너·곡 카드·격자 대신 29줄. 1 최근 들은 곡, 2 최근 들은 앨범, 3~5 많이 들은 곡(4주·6개월·전체),
  6 많이 들은 아티스트, 7 ○○ 기반 추천, 8 내 취향 장르, 9 팔로우한 아티스트의 최근 음반, 10 팔로우한 아티스트, 11 저장한 앨범,
  12 좋아요 표시한 곡, 13 새로 나온 앨범(`tag:new`), 14 올해의 곡, 15~25 장르 11개(`GENRE_QUERY`), 26~29 1980~2010년대.
- 줄 제목 앞 번호는 깎을 줄을 부르기 위한 임시 표시(정리 끝나면 뺌). 곡 줄은 탭하면 그 줄을 재생, 길게 누르면 곡 메뉴. 앨범·아티스트는 상세로.
- 호출: 화면 아래 두 화면 안의 줄만 불러옴(`loadNearShelves`, API 간격 260ms). 비면 줄을 숨김. 새로 추천은 검색 오프셋(0/10/20)과 무작위 선택을 바꿈.
- 너비가 바뀌어 다시 그릴 때(옆 패널, 사이드바) 이미 채운 줄은 그 자리에서 그대로 다시 그림(`shown`, 앞선 "탐색탭 리프레쉬" 피드백과 같은 동작). 새로 추천을 누를 때만 새로 불러옴.
- 쓰지 않는 것: 추천·관련 아티스트·카테고리·Spotify 플레이리스트(새 앱에 막힘), 팟캐스트(상세 화면이 show를 못 엶). 로컬 음원 탐색은 그대로.

## I1 작업 현황 (2026-12-01, 앱 아이콘 교체)

지시서 `docs/ICON_DIRECTIVE_I1.md`. 브랜치 `i1-icon`(`588cd14`에서 시작). U1(`u1-ui`)과 같은 파일(`Settings.java`, 문자열, 테스트 2개)을 고치지만 겹치는 줄은 없어 `u1-ui`(`34fe4ee`)에 충돌 없이 병합됨을 확인. U1 병합 뒤 `main` 위로 다시 올립니다.

| # | 작업 | 상태 |
| --- | --- | --- |
| 1 | 받은 파일 4개 그대로 넣기 | 완료. `drawable/ic_launcher_siren_bg·fg·mono.xml` 새 파일, `mipmap-anydpi/ic_launcher.xml` 교체. 받은 파일과 바이트 단위로 같음(`cmp`) |
| 2 | 별칭 3개 삭제, `MAIN`+`LAUNCHER`를 `MainActivity`에 | 완료. 별칭에는 아이콘·라벨·실행 필터 말고 다른 설정이 없었음. 아이콘은 `application`의 `@mipmap/ic_launcher`, 라벨은 같은 `@string/app_name` |
| 3 | 설정 "앱 아이콘" 항목·코드·저장 키, 문자열 6개 × 3개 언어 삭제 | 완료. `Settings.AppearancePage`의 그룹, `buildIconPicker`, `launcherAliasPrefix`, `applyAppIcon` 삭제. `app_icon` 키를 읽고 쓰는 코드 없음(이미 설치된 기기에 남은 값은 쓰이지 않음) |
| 4 | 예전 아이콘 파일 삭제 | 완료. 지시서 목록 9개 모두, 다른 사용처 없음 확인. `ic_stat_note`는 그대로. `Icons.java` 773행 주석이 `ic_launcher_fg`를 말하지만 주석일 뿐이라 그대로 둠 |
| 5 | 재생 알림 작은 아이콘(지시서 개정판) | 완료. `drawable/ic_stat_siren.xml` 그대로 넣음(`cmp` 같음), `LocalMusic.PlaybackService.post()`의 `setSmallIcon`을 `ic_stat_siren`으로. 알림을 만드는 곳은 이 한 곳뿐이고, 앱 안 Spotify 재생도 `Player.listeners`(`MainActivity`)와 `SpotifyWeb`의 `claimControl`로 같은 알림을 씀. 다른 기기에서 재생 중인 Spotify(Connect)는 Spotify 앱의 알림이라 해당 없음. `ic_stat_prism`은 다른 사용처가 없어 삭제. 이전·재생·다음·셔플·반복 아이콘은 그대로 |
| 6 | 테스트 정리 | 아래 |

### I1에서 정리한 테스트

- 삭제: `SirenForkTest.appIconSwitchUsesNamespaceAliases`(별칭 전환 검사, 기능과 함께 삭제).
- 삭제: `PrismUiTest.deviceMusicAndPlayerStyles`의 (b4) 블록, 아이콘 3개 미리보기 그림 `85_app_icons_preview.png`(단언 없음).
- 수정: `PrismUiTest.iconAndLocalMode`의 층 그림(`layers_1536.png`)이 지운 `ic_launcher_bg·fg` 대신 `ic_launcher_siren_bg·fg`를 그림. `40_icon.png`는 그대로 `R.mipmap.ic_launcher`라 새 아이콘이 나옴.
- 수정: `PrismUiTest.deviceMusicAndPlayerStyles` 끝의 알림 아이콘 그림(`62_notification_icon.png`)이 `ic_stat_prism` 대신 `ic_stat_siren`을 그림(같은 방식, 약하게 하지 않음).
- 새 테스트: `SirenForkTest.singleLauncherEntryUsesSirenIcon` — `MAIN`+`LAUNCHER` 항목이 정확히 하나, `MainActivity`, 아이콘 `R.mipmap.ic_launcher`, 적응형 아이콘에 단색 층이 있음.

### I1 빌드·테스트 (GitHub Actions)

- 곁가지 `claude/project-thread-6lgwnv`(= `i1-icon` + U1과 같은 워크플로, 이 브랜치 이름으로만 바꿈), 커밋 `a5a5980`.
- `assembleDebug` 통과. 벡터 그라디언트(`aapt:attr`) 오류 없이 빌드됨. APK: `u1-shots` 브랜치 `apk/siren-i1-debug-ci-a5a5980.apk`.
- `testDebugUnitTest`: **103개, 실패 0, 건너뜀 0**(`u1-shots`의 `tests/summary-a5a5980.txt`). M3 기준 103개에서 1개 삭제, 1개 추가.
- 서명: GitHub Actions 캐시는 브랜치별이라, 이 APK는 U1 시험 빌드(`claude/project-thread-nxjbhz`)와 다른 디버그 키로 서명됨(인증서 해시 다름 확인). 그래서 지금 기기에 있는 U1 빌드 위에 덮어 설치되지 않고, U1 화면 변경도 들어 있지 않음. 실기기 확인용 APK는 같은 키로 따로 만듦.

### [실기기] I1 체크리스트 (폴드6, 탭 S10+) — 대기

- [ ] 업데이트 설치 뒤 앱 서랍에 Siren 아이콘이 하나만, 새 모양으로 보임
- [ ] 설정 → 화면에 "앱 아이콘" 항목이 없음
- [ ] 홈 화면과 앱 서랍에서 아이콘이 잘리지 않고, 꼬리 끝이 가장자리에 닿지 않음
- [ ] 테마 아이콘(배경화면 색 따라가기)을 켜면 단색 아이콘이 나옴: 밝은 테마
- [ ] 같은 확인: 어두운 테마
- [ ] 음악을 틀면 알림 창과 상단 재생 패널에서 제목 옆 아이콘이 꼬리 모양, 상태 표시줄의 작은 아이콘도 같음(기기 음악, 앱 안 Spotify 재생 둘 다)
- 알려 둘 점: 별칭이 없어져 홈 화면에 꺼내 둔 아이콘은 업데이트 뒤 사라질 수 있음. 앱 서랍에서 다시 꺼내면 됨.

## L1 가사 작업 현황 (2026-11-30~)

지시서: `docs/LYRICS_DIRECTIVE_L1.md`. 1단계(L1-A~E)는 U1과 따로 진행, 2단계(L1-F~J)는 U1 병합 뒤.

| 배치 | 상태 |
| --- | --- |
| L1-A | 완료(클라우드, 아래 "테스트") |
| L1-B | 완료(화면 없이 동작만) |
| L1-C | 완료(지어낸 응답으로만 확인, 실제 응답 미확인) |
| L1-D | 완료(계산과 저장만) |
| L1-E | 완료(E2는 화면 없이 동작만. PC에서 `assembleRelease`·전체 테스트 확인, APK 크기는 사용자 결정으로 그대로) |
| L1-F~J | U1 병합 대기 |

### 테스트 (2026-11-30, 클라우드 기본 환경)

- 새 테스트 `LyricsL1Test.kt` 39개 모두 통과(E2 4개 포함). 클라우드 기본 환경에서 Robolectric을 직접 돌렸습니다(Google Maven이 막혀 `androidx.test:monitor` 대신 손으로 만든 대체 클래스를 썼고, 앱 리소스 병합이 없음). 이 방식은 저장소에 넣지 않았습니다.
- 2026-12-01 PC(별도 worktree `C:\siren-l1`, `2c64a0b`): `testDebugUnitTest` 142개 중 141 통과, 1 실패(`PrismUiTest.securityHardeningChecks`, 1479행 SecureVault 평문→암호화 이전 확인). 같은 테스트가 ML Kit 전 `a96fe35`에서도 같은 자리에서 실패하므로 L1 변경 때문이 아님(원래 있던 실패 또는 Windows 환경 차이, 원인 미조사). 전체 실행 47분 55초.
- 같은 날 `assembleRelease`: ML Kit 전 5,029,255 바이트 → 후 73,448,119 바이트(+68.4 MB). `libtranslate_jni.so`가 4개 ABI용으로 비압축(합계 62.6 MB, arm64-v8a 16.4 MB), `classes.dex` 3.1→8.2 MB. 8 MB 기준을 넘어 사용자에게 물었고, 2026-12-01 사용자 결정: **4개 ABI 그대로 둠**(abiFilters 없음, 약 73 MB).
- 병합된 매니페스트에 추가된 것: `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`(signature), `MlKitComponentDiscoveryService`, `MlKitInitProvider`, androidx.startup `InitializationProvider`, datatransport(CCT) 서비스·리시버, `JobInfoSchedulerService`, `GoogleApiActivity`, gms 버전 meta-data. 모두 `exported=false`. `allowBackup=false`, 평문 통신 금지, `networkSecurityConfig`는 그대로. datatransport는 구글 사용 통계 전송 라이브러리라, ML Kit이 사용 기록을 보내는지 실기기 확인 필요.
- 테스트는 모두 가짜 통로(`LyricsNet.transport`)와 지어낸 가사·응답만 씁니다.

### 한 일

- **L1-A1** `LyricsNet.kt`: 가사 요청이 모두 이곳을 지납니다(`Lyrics.getTextWithHeader()`가 위임). 연결 설정은 그대로(연결 4.5초, User-Agent, 200 외 null, 리디렉션 따름).
  스레드별로 "응답 받은 수/연결 실패 수"를 셉니다. 실패 예외는 URL 없이 다시 던집니다(키가 URL에 들어가므로).
- **L1-A2** `netEaseLyrics()`, `qqLyrics()`, `kugouLyrics()`를 동작 변경 없이 떼어 냄(별도 커밋).
- **L1-A3** `LyricsSearch.netEaseSongs()`: `api/search/get/web` → `result`가 객체가 아니거나 `songs`가 없으면 `api/cloudsearch/pc` 한 번. `duration`/`dt`, `artists`/`ar` 둘 다 읽음.
  첫 요청이 응답 없이 실패하면 두 번째를 부르지 않습니다(실패 요청 반복 금지). 디버그 빌드에서만 `SirenLyrics` 태그로 어느 주소였는지 한 줄(검색어·가사 없음).
- **L1-A4** 조회가 결과 없이 끝났고 응답이 하나도 없이 연결 실패만 있었으면 `MISSING`에 넣지 않고 `Lyrics.lastFailed(id)`가 참. 응답이 하나라도 있으면 지금처럼 10분 "없음".
- **L1-B1** `Result`에 `loose`, `pinned`, `srcDurationMs`, `copyright`, `trackingUrl`(디스크 키 `lz`, `pn`, `sd`, `cr`, `tk`, 값이 있을 때만 씀). 폴더 이름은 그대로 `lyrics_v7`, 예전 파일 읽힘.
  직렬화를 `Lyrics.toJson()`/`fromJson()`으로 모아 고른 가사 파일도 같은 형식을 씁니다.
- **L1-B2·B3** `LyricsSearch.searchNow()`/`search()`: LRCLIB, NetEase, QQ, Kugou, Musixmatch(키가 있을 때) 중 켜진 곳을 동시에(각 6초) 부르고 B3 점수로 정렬. 후보 클래스는 `LyricsCandidate`. `load()`가 후보 하나의 가사를 받아 `srcDurationMs`를 채웁니다.
- **L1-B4** `LyricsSearch.baseTitle()`, `isInstrumentalTitle()`, `loose()`. 설정 키 `lyr_loose`(기본 켬). 조회 흐름 연결은 L1-F.
- **L1-B5** `LyricsPin.kt`: `files/lyrics_pin/`에 저장. 읽기·쓰기·"표시 안 함"·지우기·있는지·개수·모두 지우기. 캐시 비우기 뒤에도 남는 것을 테스트로 고정.
- **L1-B6** `resolve()`가 디스크 캐시 다음에 고른 가사를 봄("표시 안 함"이면 제공처를 부르지 않고 null). `Lyrics.forget(ctx, id)` 추가.
- **L1-C** `Musixmatch.kt`로 옮김. ISRC(`Player.Track.isrc`, 없으면 스포티파이 곡만 `/tracks/<id>` 한 번, 앱 실행 동안 기억)로 `track_isrc` 호출, 404면 제목·가수로 한 번 더.
  상태 코드 401(키 오류, 키가 바뀔 때까지 중지)·402(6시간 중지)·자막 401/403+가사 200(싱크 권한 없음 7일)·404 구분, `mxm_state`에 키 SHA-256 앞 8자리와 함께 저장.
  곡당 최대 4번, 싱크 권한 없음을 안 뒤 최대 2번(보통 1번). `lyrics_copyright`→`copyright`, `pixel_tracking_url`→`trackingUrl`(http→https).
  후보(`track.search`)와 후보 가사(`track.subtitle.get`/`track.lyrics.get`), 키 확인(`checkNow`, 최대 2번). 무료 키 안내 줄 제거와 "Musixmatch (일부)" 표시는 그대로.
- **L1-D** `LyricsSync.kt`: 미세 조정(±60초로 넓힘, `Lyrics.setSyncOffsetMs()` 주석의 부호 설명 고침), 속도, 기준점(16개), 지문, 그대로 쓰기, 되돌리기(메모리, 50단계), 초기화, 조정됨 판정, 요약 문자열, 조정한 곡 수·모두 초기화.
  매 프레임 호출되는 `lyricsPos()`는 곡별 상태를 메모리에 두고 가사가 바뀔 때만 지문을 만듭니다. D6 표 전부를 테스트로 넣음.
- **L1-E1** `LocalTranslate.kt`(`LocalTranslator` 인터페이스, 줄 언어 판정, 언어별 묶음 번역). `LyricsTranslate`의 "기기 내" 엔진만 이 경로를 씀. DeepL·Google·Papago는 그대로.
- **L1-E2** `com.google.mlkit:translate:17.0.3`(릴리스 노트의 최신, minSdk 23) 추가(별도 커밋). `LyricsMlKit.kt`: 받은 모델 목록, 사용자 동작으로만 받기(설정 `mlkit_wifi_only`, 기본 Wi-Fi만), 지우기, 번역기. 묶음의 언어나 목표 언어의 모델이 없으면 그 묶음은 번역하지 않고 아무것도 받지 않습니다. 엔진 값 `mlkit`은 `LyricsTranslate`에 있지만 `ENGINES` 목록에는 L1-I(설정 화면, 모델 관리)에서 넣습니다. 실제 ML Kit는 Robolectric에서 돌지 않아 `LyricsMlKit.backend`를 가짜로 바꿔 테스트.

### 지시서와 다르게 한 것 / 결정

1. **클래스 공개 범위**: Kotlin은 Java의 패키지 범위 타입을 공개 함수의 매개변수로 받을 수 없어서 `Lyrics`, `Lyrics.Result`, `Player`, `Player.Track`을 `public`으로 넓혔습니다(이름은 그대로, 별도 커밋). 0.2절 표의 "`Player.java`(필드 1개)"보다 한 줄 더 고친 셈입니다.
2. **`Lyrics.forget()`**이 세대 번호를 올립니다. 그때 진행 중이던 다른 곡의 조회도 버리고 다시 합니다(고르기 직전에 돌던 조회가 고른 가사를 덮어쓰지 않게).
3. **번역 요청**(DeepL·Google·Papago의 POST)은 `LyricsNet`을 지나지 않습니다. A1의 "가사에 관한 요청"을 가사 조회 요청으로 읽었습니다.
4. **NetEase 검색 결과**에서 `id`가 없는 항목은 목록에서 빠지므로, 순서 가산점(`i * 150`)의 순번이 그만큼 당겨집니다. 실제 응답에서는 생기지 않는 경우로 봅니다.
5. **Kugou 후보**: 제목·가수를 `song`·`singer` 필드에서 읽고 제목이 없는 후보는 뺍니다. 클라우드에서는 Kugou·NetEase·QQ·LRCLIB·Musixmatch 모두 접속이 막혀 **실제 응답을 확인하지 못했습니다**(PC 확인 필요).
6. **Musixmatch 키 확인**에서 재생 중인 곡이 없으면 `track.search`의 검색어로 "love"를 씁니다.
7. **요약 문자열**의 단위 낱말("초", "기준점")은 부르는 쪽이 넘깁니다. 문자열 파일은 1단계에서 고치지 않으므로 L1-J에서 세 언어로 넣습니다.
8. **ML Kit 출처 표기(L1-I에서 지킬 것)**: ML Kit 번역 지침(developers.google.com/ml-kit/language/translation/translation-terms)이 Cloud Translation 표기 요건(cloud.google.com/translate/attribution)을 따르라고 합니다. 번역 결과 옆에 "powered by Google Translate" 그림(공식 배지 zip), 이름은 "Google Translate"만, 번역 버튼 문구는 "Translate with Google", 앱 설명·도움말에 Google Translate 사용을 적고 면책 문구를 넣습니다. 그래서 L1-I의 엔진 이름과 가사 아래 표기는 이 요건대로 만듭니다(지시서의 표기 문구와 다르면 보고).

### 기기 피드백 반영 (2026-12-01, APK d3a72b4, 통합 CI 브랜치)

- 라이브 음원이 "가사 없음": 느슨한 찾기(B4)가 조회 흐름에 아직 안 붙어 있었음. **L1-F3**을 앞당겨 `resolve()`에 연결. 길이가 다른 다른 버전 싱크 가사는 **F4**대로 싱크 없이 보여 주고 맨 위에 "(다른 버전의 가사예요)" 줄(`Lyrics.forDisplay`). 싱크 모드(L1-G)가 아직 없어 맞추는 길은 기존 미세 조정뿐. 스포티파이 제목이 로마자("Fukakoryoku")이고 제공처 제목이 일본어("不可抗力")면 바탕 제목이 달라 여전히 못 찾을 수 있음(실제 응답 미확인).
- 사용자가 ML Kit을 라이브 가사용 "로컬 AI"로 알고 있었음. ML Kit은 번역 전용이라고 설명.
- 표지 가사 줄의 단어 채움 버벅임: 100 ms 타이머로만 갱신되던 것을 가사 화면처럼 매 프레임 갱신, 작은 뒤로 튐은 그리지 않음.
- **가사 발음**(지시서 보류 항목 m을 사용자 요청으로 진행): `LyricsPron.kt`. 한국어 앱에서 일본어 가사 줄 아래 한글 발음. NetEase 로마자 가사(`romalrc`, 요청에 `rv=1` 추가, 다른 제공처 가사면 NetEase 검색 1번+요청 1번)에서 변환, 없으면 가나로만 된 줄만. 한자 읽기는 사전 없이 알 수 없어 붙이지 않음. 설정 > 가사 "발음 표시 (일본어)"(기본 켬). 디스크 키 `pr`. NetEase `rv` 파라미터와 `romalrc` 모양은 클라우드에서 확인 못 함.

- 2026-12-01 사용자 결정: 번역은 온라인(제공처 한국어 자막, DeepL·Google·Papago)을 먼저 쓰고, **ML Kit은 통합 브랜치에서 뺌**(APK 약 70 MB 감소). 의존성, `LyricsMlKit.kt`, `LyricsTranslate`의 `mlkit` 경우, 그 테스트 4개(`mlKit…`)를 삭제. `l1-lyrics` 브랜치에는 그대로 남아 있어 나중에 다시 넣을 수 있음. `LocalTranslate`(줄별 언어)는 "기기 내 번역" 엔진이 쓰므로 유지.

- 2026-12-01 사용자 요청 "원어 > 한국어 번역(가사 사이트) > 발음, 없는 것만 번역기": 가사 화면 순서를 원문, 번역, 발음으로 바꿈. 기계 번역은 예전엔 출처 번역이 한 줄이라도 있으면 전혀 돌지 않고, 돌면 모든 줄을 덮어썼음. 이제 출처 번역이 없는 줄만 채움. 번역기(DeepL·Google·Papago)는 설정에서 고르고 키를 넣어야 동작(기본 꺼짐).

- 2026-12-01 기기 화면(Google 번역 사용): 번역이 줄마다 따로, 언어 지정 없이 가서 문맥 없는 직역과 한자만 있는 줄의 중국어 오인이 생김. Google·DeepL도 줄 언어별 묶음(`LocalTranslate.byLine`)으로, 출발 언어를 지정하고 묶음을 한 텍스트(줄바꿈)로 보내 문맥을 보게 함. 돌아온 줄 수가 다르면 예전처럼 줄별로. 발음: NetEase 로마자가 음절마다 띄어 와서("me n do u") "메 응 도 우"로 보였음. 음절 단위면 이어 읽고("멘도우"), 로마자가 아닌 낱말은 그대로 둠.

- 2026-12-01 사용자 요청 "나무위키 버그 없으면 해봐": 나무위키를 **한국어 앱에서 기본 켜짐**으로 바꿈(다른 언어 앱은 그대로 꺼짐). 점검 중 찾은 문제: 나무위키가 켜져 있으면 "한국어 번역" 스위치를 꺼도 한국어 줄이 나왔음(`wantNativeKorean`/`showKoreanSubtitles`가 나무위키를 OR로 봄). 기본 켜짐이면 스위치가 무의미해지므로 그 스위치만 보게 고침. `PrismUiTest`의 "Namuwiki translation defaults OFF" 단언은 "한국어 앱이 아니면 꺼짐"으로 바꿈(사용자가 기본값을 바꾸라고 함, 테스트 앱 로케일은 영어라 같은 조건을 계속 확인).
- 2026-12-01 사용자 요청 "미러, 가사, 일부 싱크 등등을 전부 캐시해서 다음에는 잘되게": 미러·배경 렌더 캐시는 끊김 스레드가 맡음. 가사 쪽: ① 기계 번역을 엔진·언어·줄 글자로 `files/lyrics_trans_mem.json`에 보관(최대 6000줄, 오래된 것부터 지움). 설정 변경으로 가사 캐시가 비어도 남고, "가사 캐시 비우기" 버튼만 지움(`LyricsTransMemory.kt`). ② 지금 곡이 재생되는 동안 다음 곡 가사·번역·발음을 미리 찾음(`Lyrics.prefetch`가 있었지만 부르는 곳이 없었음). 가사·번역·발음·단어 타이밍은 원래 디스크 캐시(`cache/lyrics_v8`)에 있고, 곡별 싱크 조정(미세 조정·속도·기준점)과 고른 가사는 원래 설정·`files/`에 남음.

- 2026-12-01 사용자 요청 "같은 노래인데 라이브 버전이면 시작부만 맞추면 엥간한건 맞고든": **다른 버전 가사의 싱크를 빌려 씀**(`LyricsBorrow.kt`). F4(싱크 없이 보여 주기)를 바꿈. 길이가 다른 다른 버전 싱크 가사는 이제 싱크 있게 보여 주고 맨 위 줄이 "(다른 버전 가사 · 시간은 대략)". ① 느슨한 찾기에서 live·remix·acoustic 등 태그 없는 판(스튜디오)을 먼저 읽음. ② 첫 노래 줄(작사·작곡 크레딧 줄 제외)을 이 녹음의 시작 추정 위치로 옮김: 다른 판의 첫 줄 시간 + 늘어난 길이의 1/3(최대 10초), 짧거나 길이를 모르면 그대로. 줄 간격은 그대로(라이브는 박자가 거의 같고 늘어난 길이는 대부분 박수·멘트라 늘이면 오히려 어긋남). sped up·slowed·nightcore 제목만 두 길이 비율로 늘이거나 줄임. ③ 가사 화면 더보기 메뉴 "지금부터 가사 시작": 첫 줄이 불릴 때 누르면 그 위치(누르는 반응 0.25초 앞)를 곡별로 저장(`lyr_borrow_<id>`)하고 미세 조정은 0으로. "가사 시작 추정값으로 되돌리기"로 취소. 기존 ±0.25초 미세 조정은 그 위에 더해짐. 오디오는 보지 않음(스포티파이 음원은 보호돼 앱에 오지 않음). 메뉴 두 줄은 U1의 `NowPlaying.moreMenu`에 더함(배치·디자인 변경 없음). 테스트 `LyricsBorrowTest` 7개.

- 2026-12-01 사용자 제보 "로컬 파일 역광인데 다른 가사가 나옴"(Vaundy 「逆光」 라이브 앨범 로컬 파일, 4:06): 원인은 검색 결과 거르기(`Lyrics.unrelated`)가 "제목 **또는** 아티스트가 같으면" 받아 준 것. 같은 Vaundy의 다른 곡이 길이 ±4.5초 안이면 통과했음(퍼지 제목 검색이나 앨범·파일 태그 문제는 아님. 길이는 봤지만 우연히 가까웠음). 바꾼 규칙: 제목과 아티스트가 같은 문자 체계(라틴/한자·가나/한글)로 적혀 있는데 다르면 다른 곡. 제목 같고 아티스트 같음 → 받음. 제목 같고 아티스트가 비었거나 다른 문자 → 받음(예전과 같음). 제목 같고 아티스트가 같은 문자로 다름 → 제목이 정확히 같고 길이가 가까울 때만(커버는 가사가 같음). 아티스트 같고 제목이 다른 문자(로마자 제목 대 일본어 제목) → 길이가 가까울 때만. 아티스트 같고 제목이 같은 문자로 다름 → 버림. LRCLIB·NetEase·QQ·Kugou·SimpMusic 모두. 잘못 받은 가사가 디스크 캐시에 남아 있어 캐시 폴더를 `lyrics_v9`로 올림(고른 가사·번역 기억·싱크 조정은 그대로).

### 사용자 답

- 2026-12-01: 대기 3 → 폴드6·탭 S10+에 **시스템 번역 서비스 없음**("기기 내 번역" 엔진은 동작하지 않음). ML Kit(대기 1)은 이 결과를 보고 정하기로 함.
- 2026-12-01: 대기 1 → **ML Kit 넣기 승인**(E2 진행).
- 2026-12-01: ML Kit으로 APK +68.4 MB → **4개 ABI 그대로 두기**(arm64만 넣기 대신).
- 2026-12-01: 대기 2·4 → 사용자에게 Musixmatch 키가 없고 서비스를 잘 모름. Musixmatch는 선택 기능으로 두고 기본 꺼짐(키가 없으면 부르지 않음), 지시서 기본값 유지. 2단계는 이것 때문에 기다리지 않음.

### 실제 응답으로 확인하지 못한 것 (PC나 실기기에서 확인)

- NetEase 검색이 앱에서 어느 모양으로 오는지(실기기 체크리스트 2, `adb logcat -s SirenLyrics`).
- Kugou 검색 응답의 제목·가수 필드 이름.
- Musixmatch 전체(상태 코드, `lyrics_copyright`, `pixel_tracking_url`, `track_list`, `has_subtitles`). 사용자 키가 없어 지어낸 응답으로만 테스트.

## M3 작업 현황 (2026-11-29~)

사용자 결정(2026-11-29): ① 폴더블 레일 폐기, 펼친 화면도 태블릿과 같은 PC형 배치(PLAN 7절 새 행). Cider식 추가 배치는 2차.
② 접기·펴기·회전 때 화면 상태 유지 방식은 **Activity를 다시 만들지 않는 방식(`configChanges`)**. 이전 화면 사진을 덮어 흐리게 하던 전환 효과(`lastFrame` 크로스페이드, 페이지 축소)는 이 경우 없앰(사용자가 이상 동작으로 보고, 이 방식 선택으로 승인).

| # | 작업 | 상태 |
| --- | --- | --- |
| 1 | 실기기 dp 실측 | 대기(USB·adb가 있는 로컬 세션 필요). 지금은 420dpi 가정과 탭 S10+ 후보 밀도 2개로 테스트 |
| 2 | 판정 기대값 고정 테스트 | 완료: `ScreenClassTest`(폴드6 접힘·펼침, 탭 S10+ 가로·세로, 폰, 분할 7종, 경계값) |
| 3 | `ScreenClass`로 모으기 | 완료: `Dock.tabletFor`, NowPlaying 2곳, `Ui.cover`가 위임. `Ui.wideInner` 삭제. 레일 폐기로 `railFor`·`wideRailFor`·`isFoldable`은 삭제됨 |
| 4 | 배치 기준은 그대로 | 그대로 둠(`Pages.wideArtist`, `Player` 기기 이름, 카드 열 수, `AodOverlay`) |
| 레일 | 폴더블 레일·`unfold_ui` 설정 삭제 | 완료. 레일 전용 테스트 단언 정리(아래) |
| 5~6 | 상태 유지 | 구현·테스트 완료, [실기기] 확인 대기(아래) |
| 7 | 좁은 화면 잘림 점검 | 점검 완료(폴드6 접은 화면 369dp 스크린샷). 발견한 원래 문제 3개는 사용자 요청으로 고침(아래), [실기기] 확인 대기 |
| 8 | 실측 크기 스크린샷 테스트 | 대기(1번 뒤) |

### 5~6 상태 유지 (방식 B: `configChanges`)

- `MainActivity`에 `configChanges="screenSize|smallestScreenSize|screenLayout|orientation"`. 접기·펴기·회전·분할화면 크기 조절에서
  Activity를 다시 만들지 않음. 그래서 탭별 스택, 플레이어와 패널, 검색, Spotify 앱 내 플레이어(분리·`Player.stop/start`·`claimControl` 없음)가 그대로 남음.
- `density`는 넣지 않음: 밀도가 바뀌면 예전처럼 재생성(픽셀 크기가 곳곳에 고정돼 있음). `onConfigurationChanged`가 밀도 변화를 보면 `recreate()`.
  테마·언어 변경의 `recreate()`와 저장 필드(`tab`, `dock_geo`, `np_open`, `hdr_geo`, `lastFrame`)는 그대로.
- 새 크기는 창 메트릭(`getCurrentWindowMetrics`)과 다시 배치된 루트 크기로 `Ui.screenW/H`에 반영(앱 언어를 정하면 기본 컨텍스트 설정이 복사돼 옛 크기를 볼 수 있음).
- 루트가 새 크기로 배치되면: 헤더·인셋, 사이드바(폰 크기 창에서는 숨기되 "원함"은 유지, 태블릿 크기에서 새 폭으로 다시 열기, 검색 중에는 열지 않음),
  열린 유리 메뉴 닫기, 앞 페이지는 바로 다시 만들고 맨 위 항목으로 스크롤, 나머지 페이지는 표시될 때 다시 만듦(`NavStack.pop`이 아래 페이지 `show()` 호출),
  검색 결과는 그대로(입력이 없을 때만 장르 격자를 다시 만듦), 플레이어 재배치와 "이 휴대전화/이 기기" 표시 갱신. 독·헤더 모양 변환(morph)은 프로세스 안에서 그대로 씀.
- 화면 사진 크로스페이드와 페이지 축소·페이드(`lastFrame`)는 크기 변화에서는 더 안 돎(재생성 때만). 같은 크기 재생성(테마·언어)에서 쓰지 않은 사진을 해제하도록 고침.
- 스크롤 위치: `Page.captureAnchor()`가 헤더 아래 맨 위에 보이는 행(세로 목록을 따라 내려간 자식 번호 경로, 행의 글자, 위쪽 거리)을 기억하고,
  다시 만든 뒤 글자로 같은 행을 찾아 그 자리로 스크롤. 늦게 채워지는 내용에 대비해 1.5초 동안 배치가 바뀔 때마다 다시 맞추고, 사용자가 스크롤하면 멈춤.
- 플레이어: 열린 채 2단 기준을 넘으면 같은 패널을 유지(2단은 오른쪽 칸, 1단은 패널 모드). 전에는 1단이 아트워크 모드로 남고 2단이 작은 아트워크를 그렸음.
  패널 없이 연 플레이어가 2단이 되면 오른쪽 칸에 대기열을 띄움(태블릿에서 플레이어를 열 때와 같음). 사용자가 보고한 "펼친 화면 플레이어가 왼쪽으로 쏠리고 오른쪽이 빔"의 남은 경우.
  테스트 `ScreenChangeTest.unfoldingWithPlayerOpenFillsTheRightPane`(수정 전 실패 확인). 이에 따라 `PrismUiTest.deviceMusicAndPlayerStyles`의 표지 탭 검사 앞에
  패널을 "없음"으로 되돌리는 줄을 추가(그 시점 폰 Activity가 앞선 폴더블 크기 실행 탓에 690dp로 배치돼 있어서. 단언은 그대로).
- 테스트 `ScreenChangeTest`(폴드6 접은 크기 `w369dp-h905dp-420dpi`, 기기 음악 픽스처): 스크롤한 앨범 페이지 + 가사 패널을 연 플레이어로 펼침 → 접힘 → 접은 채 가로 → 세로,
  매번 같은 Activity, 스택 깊이·최상위 페이지, 맨 위 행, 플레이어·패널, 태블릿 UI 여부 확인. 검색어·결과 유지, 사이드바, 밀도 변경 재생성. 앞의 세 테스트는 옛 코드에서 실패 확인
  ("the activity is not re-created"). 맨 위 행 검사는 앵커 복원을 끄면 실패, 패널 모드 검사는 패널 유지를 끄면 실패하는 것도 확인.

### [실기기] 5~6 체크리스트 (폴드6, 탭 S10+)

- [ ] 접기·펴기·회전·분할화면 크기 조절을 홈, 탐색, 보관함, 상세(스크롤한 상태), 검색(결과 있는 상태), 설정, 플레이어(가사·대기열)에서: 같은 화면·스크롤·패널이 남는지
- [ ] 전환 중 Spotify·기기 음악 재생이 끊기지 않는지, 화면 사진이 겹쳐 보이거나 페이지가 줄었다 커지는 효과가 없는지
- [ ] 접힘↔펼침에서 Activity가 다시 만들어지지 않는지(다시 만들어지면 폴드의 접은·펼친 화면 밀도가 다르거나, `colorMode` 같은 다른 설정 변화가 함께 오는 것: 알려 주세요)
- [ ] 태블릿에서 사이드바를 연 채 분할화면을 좁혔다 넓히기

### 7 좁은 화면 점검 결과 (스크린샷 `70_fold6_cover_*`, `m3_fold_*`)

- 369dp(한국어·영어)에서 홈, 보관함, 플레이리스트, 설정·화면 설정, 검색·결과, 플레이어·대기열에 잘림·겹침 없음. 고친 것 없음.
- 말줄임(디자인상 의도된 처리, 고치지 않음): 영어 설정의 "Bit-Perfect Assist"가 오른쪽 값 "Unsupported SoC"에 밀려 "Bit-Perfect Ass…"(393dp에서는 다 보임). 리캡 카드 부제목.
- 원래 있던 문제(좁은 폭과 무관): ① 접은 화면을 가로로 돌리면(905×369dp) 1단 플레이어의 재생 버튼이 화면 밖으로 나가고 아래 버튼 막대가 진행 막대와 겹침.
  폰 가로 화면 전체의 문제로 배치 변경이 필요. ② 펼친 화면 2단 플레이어의 가사 칸 안내 문구("Online lyrics are turned off in Settings")가 오른쪽에서 잘림(새로 연 경우도 같음).
  ③ 독이 접힌(스크롤로 축소된) 상태에서 코드로 탭을 바꾸면 선택 표시가 이전 탭에 남음(393dp에서도 같음).
  → **세 개 모두 고침(2026-11-30 사용자 요청, 아래 "7에서 발견한 원래 문제 수정").**

#### 7에서 발견한 원래 문제 수정 (2026-11-30)

각 수정 전에 문제를 재현하는 테스트를 먼저 쓰고 옛 코드에서 실패를 확인한 뒤 고침. 커밋은 수정마다 하나.

- ③ 탭 선택 표시(`Dock`): 원인은 독이 접힌 동안 `select()`가 렌즈 목표를 접힌 알약 안의 칸 위치로 잡고, 펼쳐질 때 그 값이 그대로 남아
  렌즈가 첫 칸(홈) 쪽에 붙던 것. 독이 접히거나 펴지는 동안(스크롤 축소, 검색 전환) 렌즈가 지금 모양의 선택된 탭 칸을 따라가게 함(`keepLensOnTab`).
  손가락으로 렌즈를 끄는 중에는 건드리지 않음. 태블릿 독은 원래 접히지 않음(테스트에서 같이 확인).
  테스트 `ScreenChangeTest.tabHighlightFollowsTheTabWhileTheDockIsFolded`(393×852, 369×905, 1280×800dp: 접힌 채 `onTab`, 접힌 채 `select` 뒤 펼침).
  옛 코드에서 "렌즈가 탭 0 위치" 실패 확인. 기존 스크린샷 `32_explore_logged_in`, `70_fold6_cover_*_3_library`도 이제 현재 탭이 강조됨.
- ② 가사 칸 안내 문구(`NowPlaying.LyricsView`): 한 줄 `drawText`라 칸보다 길면 잘림. 같은 위치·크기·색으로 칸 폭(좌우 28dp 여백)에 맞춰 줄바꿈(`StaticLayout`).
  꺼짐·불러오는 중·가사 없음 문구가 모두 같은 경로. 테스트 `ScreenChangeTest.lyricsNoticeWrapsInsideThePane`(707dp 옆 패널·③, 1280dp 옆 패널·③,
  폰 369·393dp). 옛 코드에서 707dp ③ "글자가 칸 끝까지" 실패 확인. 옆 패널과 세로 폰은 옛 코드에서도 잘리지 않았음(문구가 한 줄에 들어감).
- ① 가로 폰 플레이어(`NowPlaying`, `ScreenClass.landscapePlayer`): 폭 ≥ 높이이고 높이 480dp 미만(태블릿 판정 창은 제외)이면 1단 플레이어를 두 칸으로:
  왼쪽 표지(높이에 맞춤), 오른쪽 칸에 제목·아티스트·좋아요/더보기, 진행 막대·시간·출력 칩, 재생 버튼(조금 작게), 볼륨, 아래 버튼 막대.
  One UI 스타일은 칩 줄·가운데 제목·물결·셔플/반복 포함 재생 줄·가사/볼륨/대기열 줄. 가사·대기열을 열면 표지 자리(왼쪽)에 칸이 열리고
  표지는 제목 옆 작은 그림으로 줄어듦(표지를 누르면 닫힘). 음질 배지는 표지 아래쪽 가장자리 위. 세로 폰, 옆 패널, 태블릿 ②·③ 배치는 그대로
  (기존 세로 플레이어 스크린샷이 수정 전과 같음을 비교로 확인). 테스트 `ScreenChangeTest.landscapePhonePlayerFitsTheWindow`
  (`w905dp-h369dp-land-420dpi`, `w852dp-h393dp-land-xxhdpi`: 모든 조작부가 창 안, 서로 겹치지 않음, 표지·칸이 조작부 왼쪽,
  상태 표시줄 32dp·제스처 막대 24dp를 가정한 경우, 대기열·가사 열기, One UI 스타일). 옛 코드에서 "재생 버튼이 창 밖" 실패 확인.
- 스크린샷: `fix_landscape_player_w905dp-h369dp`(`_queue`, `_lyrics`, `_oneui`, `_oneui_queue`), `fix_landscape_player_w852dp-h393dp`(같은 5장),
  `fix_lyrics_notice_side_w707dp-h823dp`, `fix_lyrics_notice_stage3_w707dp-h823dp`, `fix_lyrics_notice_side_w1280dp-h800dp`,
  `fix_lyrics_notice_stage3_w1280dp-h800dp`, `fix_lyrics_notice_phone_w369dp-h905dp`, `fix_lyrics_notice_phone_w393dp-h852dp`,
  `fix_tab_highlight_w393dp-h852dp`, `fix_tab_highlight_w369dp-h905dp`, `fix_tab_highlight_w1280dp-h800dp`.
- 테스트: `PrismUiTest` 17, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 10 — **38개 모두 통과**. `assembleRelease`(lint) 통과.
- 그대로 둔 것(원래 동작): 대기열이 빈 경우의 "Nothing queued" 글자가 칸 왼쪽 끝에 여백 없이 붙음(세로 폰에서도 같음).

#### [실기기] 원래 문제 수정 체크리스트 (폴드6 접은 화면 가로, 일반 폰 가로)

- [ ] 접은 화면·폰을 가로로 돌려 플레이어: 재생 버튼·버튼 막대·볼륨이 화면 안에 있고 겹치지 않는지(실제 상태 표시줄·내비게이션 막대 높이에서. 볼륨은 자리가 모자라면 숨겨짐)
- [ ] 가로에서 가사·대기열 열고 닫기, 표지 누르기, 아래로 밀어 닫기(가사·대기열 칸 밖에서), 세로↔가로 회전 중 열린 상태
- [ ] 펼친 화면 ③·옆 패널에서 가사 꺼짐 문구가 줄바꿈되어 다 보이는지
- [ ] 페이지를 내려 독을 접은 뒤 탭 바꾸기(뒤로 키로 홈 탭 이동 포함): 펼쳐진 독에서 현재 탭이 강조되는지

테스트(5~7 뒤): `PrismUiTest` 17(새 `screensFold6Cover`), `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 5 — **33개 모두 통과**. `assembleRelease`(lint) 통과.
기존 테스트 중 재생성에 기대던 것은 없었음(`spotifyCallbackIsNotReplayedOnRecreate`는 Robolectric `recreate()`로 직접 재생성하므로 그대로).

레일 삭제로 바뀐 테스트: `wideFoldableAppleMusicLayout` → `wideFoldableUsesTabletLayout`, `portraitFoldableUsesSameLayout` → `portraitFoldableUsesTabletLayout`(레일 단언을 태블릿 UI·2단 플레이어 단언으로 교체). 레일 자체를 검사하던 단언·스크린샷 삭제: 눌린 알약 라벨(9531j), 키보드 때 검색창 위치(9531o), 패널 미끄러짐(9531k, 9531i), "패널 닫으면 가운데 정렬". `screensWide`의 레일 헤더 높이 검사 → 태블릿 UI 검사. `foldableAsTablet`은 설정 없이 태블릿 UI인지 검사. 새 테스트 `SirenForkTest.unfoldedFoldableUsesTabletUi`(옛 코드에서 실패 확인).

### 펼친 화면·태블릿 플레이어 3단계 (PLAN 7절, 2026-11-30 사용자 요청)

태블릿 UI 창(600×480dp 이상)에서만 바뀜. 폰 크기 창(접은 폴드6 등)은 그대로 재생 막대를 누르면 전체화면 플레이어.

- ① 옆 패널: 재생 막대를 누르면 플레이어가 오른쪽 패널(창 폭의 절반, 360~560dp)로 열림. 패널 안은 1단(폰) 플레이어 그대로이고
  가사·대기열 버튼도 패널 안에서 열림. 오른쪽 위 확대 버튼(새 아이콘 `EXPAND`), 닫기는 기존 손잡이·아래로 밀기·뒤로 키.
  페이지와 헤더는 사이드바처럼 오른쪽 여백(`MainActivity.setPlayerInset`)을 받아 패널 밑에 가리지 않고, 패널 옆 페이지는 스크롤·터치 가능.
  독의 재생 막대는 숨기고, 탭 막대는 남은 영역 안에 둠. 남은 영역이 560dp보다 좁으면(폴드6 펼침 347dp 등) 헤더 줄에 탭과 헤더 버튼이 같이 들어가지 않아
  탭 막대가 아래(숨긴 재생 막대 자리)로 내려가고, 그때만 사이드바 버튼을 빼고 글자를 줄여 맞춤.
  사이드바: 패널 옆에 페이지 360dp 이상이 남으면 같이 둠(탭 S10+ 가로 1280dp). 아니면 "원함"은 유지한 채 잠시 숨기고(`sidebarParked`) 패널이 닫히면 다시 엶.
  패널이 열린 채 사이드바 버튼을 누르면 패널을 닫고 사이드바를 엶.
- ② 전체화면 가운데: 표지 크게 가운데, 그 아래 제목·아티스트, 진행 막대(양끝 아래 시간, 가운데 출력 기기 칩)와 재생 버튼 줄 가운데.
  왼쪽 아래 곡 정보·좋아요·더보기, 오른쪽 아래 가사·대기열 버튼과 볼륨(900dp 미만이면 이 모서리 줄이 재생 버튼 아래 따로 한 줄).
  왼쪽 위에 배치 버튼 3개(옆 패널 / 가운데 / 정보, 현재 배치 강조, 새 아이콘 `LAYOUT_SIDE`·`LAYOUT_FULL`·`LAYOUT_INFO`).
- ③ 전체화면 + 정보: 표지(또는 정보 버튼, 가사·대기열 버튼)를 누르면 표지가 왼쪽 절반을 꽉 채우고(오른쪽·아래 가장자리가 배경으로 흐려짐),
  왼쪽 아래 떠 있는 카드(어두운 유리)에 제목·아티스트·좋아요·더보기·음질 배지·진행 막대·출력 칩·재생 버튼·볼륨. 오른쪽 절반에 대기열 또는 가사,
  그 아래 가사·대기열 전환 알약. 표지를 다시 누르거나 "가운데" 버튼이면 ②로. ②↔③은 기존(00cd26c에서 지웠던) `sideK`/`sideAnim` 미끄러짐으로 모든 위치가 이어서 움직임.
  ①↔②는 카드가 패널 자리에서 창 전체로 커지고(표지는 제자리에서 새 자리로 날아감) 조작부는 새 배치에서 페이드인.
- 배치는 사용자가 보낸 Cider 스크린샷 3장을 참고(배치만). 코드·아이콘·이미지는 쓰지 않고 Siren의 아이콘·유리·배경을 씀. Cider의 세 번째 "기록" 탭은 넣지 않음.
- 접기·펴기·회전(Activity 유지): 옆 패널 → 접으면 폰 전체화면, 다시 펴면 옆 패널. ②·③ → 접으면 폰 전체화면(패널 유지), 펴면 ②·③.
  폰에서 열고 펴면 ②(가운데, 패널 없음). 가사·대기열 패널은 어느 방향이든 유지. 테마·언어 재생성 때는 `np_side`로 옆 패널 여부도 복원.
- 바뀐 원래 동작: 넓은 창에서 플레이어를 열 때 대기열을 바로 띄우던 것(`NowPlaying.open`의 `setPanel(2)`)과 ebb6e55의 "열린 채 2단이 되면 대기열 채우기"는 없앰(가운데 정렬로 대체).
  그에 따라 바꾼 테스트: `PrismUiTest.wideFoldableUsesTabletLayout`·`portraitFoldableUsesTabletLayout`, `SirenForkTest.unfoldedFoldableUsesTabletUi`의
  "대기열로 열림" 단언 → "패널 없이 열림 + 표지 가운데", `ScreenChangeTest.unfoldingWithPlayerOpenFillsTheRightPane` → `unfoldingWithPlayerOpenCentresIt`
  (패널 0, 옆 패널 아님, 표지 가운데). ebb6e55가 `PrismUiTest.deviceMusicAndPlayerStyles`에 넣은 `setPanel(0)` 준비 줄은 필요 없어져 원래대로 뺌.
- 새 테스트(`ScreenChangeTest`): `threeStagePlayerOnTabletWindows`(707×823dp, 1280×800dp, 사이드바 연 채 시작: 옆 패널 위치·폭, 페이지·헤더가 패널 밑에 없음,
  패널 옆 페이지 드래그 스크롤, 재생 막대 숨김, 사이드바 유지/잠시 숨김, ② 표지·제목 가운데와 배치 버튼, ③ 표지 왼쪽 절반·대기열 오른쪽 절반·카드 안 재생 버튼,
  두 배치 모두 재생 조작이 화면 안, 배치 버튼 전환, 옆 패널로 돌아가기, 닫으면 여백·재생 막대·사이드바 복구), `foldUnfoldKeepsPlayerStage`(폰 크기 동작 그대로,
  각 단계에서 접기·펴기). 바꾸기 전 코드(6dd4798, 임시 worktree)에서 같은 동작을 옛 API로만 검사한 임시 테스트 3개가 모두 실패함을 확인
  (페이지가 플레이어 밑, 열면 패널 2, 펴면 패널 2). 임시 테스트와 worktree는 지움.
- 스크린샷: `m3_stage_1_side_707`, `m3_stage_2_full_707`, `m3_stage_3_info_707`, `m3_stage_1_side_1280`, `m3_stage_2_full_1280`, `m3_stage_3_info_1280`,
  `m3_stage_2_full_1280_oneui`, `m3_stage_3_info_1280_oneui`(테스트에서 그린 임시 표지 사용).
- 테스트: `PrismUiTest` 17, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 7 — **35개 모두 통과**. `assembleRelease`(lint) 통과.

#### [실기기] 3단계 플레이어 체크리스트 (폴드6 펼침, 탭 S10+ 가로·세로)

- [ ] 재생 막대 → 오른쪽 패널. 패널 옆 페이지 스크롤·탭 전환·검색, 폴드6에서 아래로 내려간 탭 막대의 글자 크기
- [ ] 패널이 열린 동안 상태 표시줄 아이콘 색(페이지 기준 밝은 배경용이라 패널 위쪽 아이콘이 어두운 배경 위에 올 수 있음)
- [ ] 확대 → 가운데 전체화면, 표지·배치 버튼 → 표지가 왼쪽 절반 + 카드 + 가사/대기열, 다시 가운데로, 옆 패널로. 각 전환 애니메이션이 매끄러운지
- [ ] 탭 S10+ 가로에서 사이드바와 패널 동시 표시, 폴드6에서 사이드바가 잠시 숨었다 패널을 닫으면 돌아오는지
- [ ] 각 단계에서 접기·펴기·회전(같은 단계·패널 유지), AOD 진입·해제, 수면 타이머, One UI 플레이어 스타일
- ~~[ ] 가사 칸 글자 크기(③ 오른쪽 절반은 기존 가사 보기 그대로, Cider처럼 크게 키우지 않음)~~ → 2026-11-30 "플레이어 디자인 변경"으로 대체(③에서 큰 가사). 아래 그 절의 [실기기] 항목으로 확인

#### M3 리뷰에서 찾은 버그 수정 (2026-11-29)

리뷰에서 확인된 버그 8개를 테스트를 먼저 쓰고(옛 코드에서 실패 확인) 고침. 버그마다 커밋 하나.

- A (`9766f78`): 옆 패널이 열린 채 접고 펴면 `onWindowResized`가 플레이어의 여백이 바뀌기 전에 앞 페이지를 다시 만들어, 옛 여백 기준 폭(접으면 24px, 펴면 패널 밑까지)으로 만들어짐 → 플레이어(`np.screenChanged`)를 페이지보다 먼저 처리. 테스트 `foldUnfoldWithTheSidePanelBuildsThePageForItsWidth`.
- B (`f98a069`): 옆 패널을 열고 닫을 때(`setPlayerInset`) `ExplorePage`만 다시 만들어 다른 페이지는 다른 폭에 맞춘 배치(한 줄 제목 칸에서 잘리는 제목, 좁아진 2단 배치)를 유지 → 사이드바 처리 뒤 창 크기 변경과 같은 방식으로 앞 페이지는 그 자리에서 다시 만들고 뒤 페이지는 `stale`로 표시(창 크기 변경 중에는 `onWindowResized`가 한 번만). 테스트 `sidePanelRebuildsThePagesForTheWidthBesideIt`, `threeStagePlayerOnTabletWindows`에 내용 폭 검사 추가.
- B 보완 (`68632c0`): 사이드바가 열린 채 옆 패널을 열고 닫으면(`setPlayerInset`) `fitSidebarBesidePlayer`가 사이드바를 숨기거나 되돌리며 `setContentInset`에서 `ExplorePage`를 기준 행 없이 다시 만들고, 그 뒤 `screenChanged`가 아직 배치 전인 새 행에서 기준 행을 잡아(null) 탐색 페이지가 맨 위·옛 스크롤 위치로 돌아감 → 여백이 바뀔 때(창 크기 변경 중이 아니면) 사이드바 처리 전에 모든 페이지의 `keepAnchor()`. 테스트 `sidePanelWithTheSidebarKeepsTheExploreRow`(다른 탭에서 열기·앞에서 닫기·앞에서 열기 세 단계가 옛 코드에서 각각 실패).
- C (`6a66d28`): 900dp 미만 창의 ② 배치에서 곡 정보는 투명하게만 숨겨져, 그 자리에 놓인 좋아요·더보기(One UI는 AOD도)의 아래쪽을 누르면 아티스트 줄이 눌려 아티스트 페이지가 열림 → 투명할 때 `INVISIBLE`. 테스트 `hiddenSongInfoTakesNoTapsFromLikeAndMore`.
- D (`904cd45`): 옆 패널이 닫히는 460ms 동안 창 크기 변경(`screenChanged`)이나 옆 패널 버튼(`collapse`)이 보이는지만 보고 여백을 되돌려, 닫힌 뒤 오른쪽 빈 띠와 아래로 내려간 탭이 남음 → 둘 다 `isOpen()`으로 판단. 테스트 `closingPlayerKeepsNoInset`.
- E (`871b063`): 헤더 작은 제목의 오른쪽 한계가 가운데 탭 막대를 어림한 값이라, 옆 패널 옆에서 독이 탭 막대를 왼쪽으로 민 경우(1280dp에서 76dp) 제목이 탭 위에 그려짐 → 독이 실제로 둔 탭 막대 왼쪽 10dp 앞까지, 40dp도 안 남으면 제목을 그리지 않음. 테스트 `headerTitleStaysLeftOfTheTabsBesideTheSidePanel`.
- F (`69c93ee`): 아래 줄로 내려간 탭 막대에는 사이드바 버튼이 없는데 왼쪽 끝 6dp가 여전히 사이드바 버튼으로 눌려 플레이어가 닫히고 사이드바가 열림 → 탭이 위 줄일 때만. 테스트 `bottomRowTabsHaveNoHiddenSidebarButton`.
- G (`91b56d9`): 검색 중에 옆 패널이 닫히면 잠시 숨긴 사이드바 표시(`sidebarParked`)만 지우고 다시 열지 않아, 검색을 끝내도 사이드바가 돌아오지 않음 → 검색 중에는 표시를 남기고 `onExitSearch`에서 `fitSidebarBesidePlayer` 호출. 테스트 `parkedSidebarComesBackAfterSearch`.
- H (`17085bc`): 항상 통과하던 테스트 단언 2개 → "tabs in the top row again"에서 바로 앞 단언과 겹치는 OR 제거, `sidebarFollowsTheWindow`는 707·823dp 모두 232dp로 같아 1100dp 단계를 추가. 일부러 망가뜨려(`dock.setPlayerInset(0)` 생략, `openSidebar`의 폭 갱신 생략) 둘 다 실패하는 것을 확인하고 되돌림. 옆 패널 페이지 폭 검사는 틀만 보던 것을 내용이 만들어진 폭(큰 제목 글자 크기·잘림)까지 보도록 A·B에서 보강.
- 테스트: `PrismUiTest` 17, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 18 — **46개 모두 통과**. `assembleRelease` 통과.

### 플레이어 디자인 변경 (2026-11-30 사용자 결정, Cider 참고 그림 배치·느낌만)

사용자 결정(2026-11-30): 폰 플레이어는 표지가 상태 표시줄까지 위쪽을 꽉 채우고 그 아래로 흐린 반사, 표지↔가사 좌우 넘김(점 표시),
가사를 열기 전 지금 줄, 제목·아티스트 + ☆·…, 가는 진행 막대, 배경 없는 큰 재생 버튼, 아래 "재생 중"(앨범·플레이리스트, 곡 수) + 추가·가사·기기 막대.
설정 "반사"(자동 / 항상 / 사용 안 함, 자동 = 배터리 절약·저해상도 표지면 끔). ③(정보)은 표지가 왼쪽 절반 위아래 끝까지 선명하게, 오른쪽 가장자리만 배경색으로,
오른쪽 배경은 표지에서 뽑은 색, 왼쪽 아래 작은 어두운 유리 카드(제목·아티스트·음질·…), **재생 버튼은 카드나 표지를 누르면 나타나고 몇 초 뒤 사라짐**,
오른쪽 큰 가사 또는 대기열, 아래 전환 스위치. ①·② 동작, 접기·펴기 상태 유지(Activity 재생성 없음), 기존 테스트, AOD·기기 칩·One UI 스타일 유지.
Cider의 코드·아이콘·이미지는 쓰지 않고 Siren의 `Icons`·`Glass`·`Ui`로 그림(새 아이콘 `Icons.PLUS`도 직접 그림).

결정(빌드 지시서, Claude 판단 포함):
- 새 폰 배치(`NowPlaying.fullBleed = !wide && !land && !side && !oneui`)는 **기본(Prism, A) 스타일의 세로 폰 크기 창에서만**. One UI 폰, 가로 폰(1e101c2), 옆 패널, ②는 그대로.
  다른 스타일도 오류 없이 그려짐(테스트). 스타일을 바꾸면 다음 배치에서 `fullBleed`를 다시 정하고 열린 칸을 유지(`keepPanelAcrossLayouts`).
- ③ 변경은 공통 코드(`wideSlots`·`layoutWide`·`applyMode`)라 **두 스타일 모두** 새 ③. One UI는 카드 안에서 둥근 버튼·물결 진행 막대를 그대로 씀.
- **사용자가 보낸 "현재 Siren 폰 플레이어" 그림은 One UI 스타일**(달 모양 AOD 버튼, 둥근 재생 버튼 배경, 가운데 제목, 셔플·반복). 기본 스타일은 `prism`.
  새 폰 플레이어를 보려면 설정 > 화면 > 스타일을 "A 스타일 (글래스)"로 바꿔야 합니다.
- **수면 타이머는 앱에 없음**(코드 검색 결과 `Spotify.java`의 `Thread.sleep`뿐). "수면 타이머 유지"는 확인할 대상이 없음.
- 폰 아래 막대에는 셔플·반복·대기열 버튼과 볼륨 막대가 없음(셔플·반복은 대기열 칸의 토글에 그대로 있음, 볼륨은 하드웨어 키).
- 반사는 표지·표지 모양마다 한 번 만드는 작은 비트맵(약 160×110px, UI 스레드 약 1ms, `soft()`와 같은 방식). 매 프레임은 비트맵 한 장 + 캐시한 그라데이션 2개.
  RenderEffect·AGSL을 쓰지 않아 Android 12·배터리 절약도 같은 경로. 배경 오로라의 66ms 다시 그리기는 폰 표지 화면과 ③ 정지 상태에서 멈추고 시계를 멈춰 둠(다시 그려도 튀지 않음).
- 빼거나 미룬 것: 별도 스레드 반사 생성, 배터리 절약 때 유리 칩 단순화(M3E 5절 일), 가사 뷰 셰이더 정리, 옆 패널의 새 배치, 대기열 시트, 뒤로 키 변경.

지시서와 다르게 한 것(코드·테스트 기준):
- 폰 배치 수치: 제목 칸 34dp·아티스트는 제목 34dp 아래(24sp 제목이 30dp 칸에 맞지 않음), 짧은 16:10 표지 화면은 제목 줄 간격 72dp(지시서 64dp면 아티스트가 진행 막대와 겹침),
  출력 칩 높이 28dp·시간 줄은 진행 막대 터치 영역(24dp) 바로 아래(지시서 "지금처럼 timesY-2dp"면 진행 막대와 겹침), 짧은 표지 화면의 재생 64dp·이전/다음 56dp(76/64면 칩과 겹침).
  ☆·…는 제목·아티스트 두 줄의 가운데 높이.
- `Widgets.Segmented`의 선택 알약은 `Ui.chip()` 대신 `Ui.placeholder()`(어두운 Prism 테마에서 `Ui.chip()`이 카드 색과 같아 보이지 않음).
- 이전 반사 비트맵은 `recycle()`하지 않고 참조만 버림(하드웨어 표시 목록이 아직 잡고 있을 수 있음. 작아서 GC로 충분).
- `up_next` 설명은 아래 막대의 작은 표지에만(이름·개수 글자는 자기 글자를 읽고, 개수는 `n_tracks` 설명).
- 기존 `RectF fromArt`(①↔② 전환용)를 `stageFromArt`로 이름 변경(테스트에서 쓰지 않음 확인). 새 `Img.ArtView fromArt`와 이름이 겹쳐서.
- `UnifiedPlaylist`에서 기기 음악 곡을 틀 때 `LocalMusic.play`가 곡 수를 1로 덮어써서 바로 뒤에 공용 플레이리스트 곡 수로 다시 설정.
- 지금 줄은 `panel != 0` 대신 `panel == 2 || mode > 0.5`일 때 숨김(넘기는 동안 `1 - 2×mode`로 흐려지게).
- ③ 안에서 가사↔대기열을 바꿀 때는 카드 상태를 유지(②에서 칸을 열 때만 작은 카드로).
- 새 테스트는 지시서 4절대로 12개(C13 문구의 "13 new"와 다름). C2(lineAt)·C3(곡 수)·C4(아이콘)는 자체 테스트 없이 뒤 테스트(지금 줄, 아래 막대)에서 확인.
  배터리 절약 브로드캐스트 검사(테스트 3의 뒷부분)는 C7에서 넣었고, C5·C6 코드로 이미 통과.

커밋(각각 테스트 먼저 작성·옛 코드 실패 확인 → 구현 → 전체 테스트): `0c258ac` 비정사각 칸 가운데 자르기, `4446ebd` `Lyrics.lineAt`·가사 초기화 훅 하나,
`91d6d6a` 재생 중 곡 수(`Player.playingSourceCount`, `Track.albumTotal`, `contextTitle/contextCount`), `c906f32` `Icons.PLUS`, `5d40026` 반사 설정,
`a8bc62e` 폰 꽉 찬 표지 배치·아래 막대, `66fb037` 반사(표지마다 한 번), `de41867` 표지↔가사 넘김·점, `7ee635a` 지금 가사 줄, `9610454` ③ 위아래 꽉 찬 표지·표지 색 배경,
`418c536` ③ 작은 카드·누르면 재생 버튼, `815eda9` ③ 큰 가사, `0589e89` 다른 스타일·배치 유지 테스트.

바꾼 기존 테스트(사용자가 정한 동작 변경, C11 `418c536`):
- `ScreenChangeTest.threeStagePlayerOnTabletWindows` — ③ 진입(`tapCover`), `assertPlaybackControls(n + " stage 3", a)`, "transport in the card"는 그대로
  (표지를 눌러 들어가면 재생 버튼이 나타남). 그 뒤의
  `tapCover(a);` / `assertEquals(n + ": pane closed again", 0, panel(a));` 사이를 다음으로 바꿈:
  ```
  // (player redesign 2026-11-30: in stage 3 the cover shows / hides the playback controls; "centred" goes back)
  tapCover(a);
  assertTrue(n + ": the cover hides the controls again", !((View) field(a.np, "play")).isShown());
  assertEquals(n + ": still stage 3", 2, panel(a));
  tapCover(a);
  assertTrue(n + ": and shows them", ((View) field(a.np, "play")).isShown());
  modeFull.performClick(); idle(900);
  assertEquals(n + ": pane closed again", 0, panel(a));
  ```
  ("pane closed again", "cover centred again" 단언은 그대로.)
- `ScreenChangeTest.foldUnfoldKeepsPlayerStage` — `a.np.expand(); idle(1000);` 뒤 `assertTrue("stage 3", ...)` 다음에 추가:
  `assertTrue("stage 3: compact card, controls hidden", !((View) field(a.np, "play")).isShown());`
  "stage 2" 단언 앞의 `tapCover(a);`를 `((View) field(a.np, "modeFull")).performClick(); idle(900);`로 바꿈("stage 2" 단언은 그대로).
- `PrismUiTest.deviceMusicAndPlayerStyles`(16:10 표지 화면 블록, C6 `a8bc62e`) — 지운 것 없음. 셔플 버튼 검사 옆에 추가:
  ```
  // (player redesign: the portrait phone's bottom strip holds add / lyrics / output; shuffle is not on it)
  for (String f : new String[]{"lyricsBtn", "outBtn", "addBtn"}) { ... assertTrue("Fold8 16:10 A-style strip " + f + " shown and not clipped ...",
          sb.isShown() && sb.getBottom() <= wa.np.getHeight() - Ui.navInset - Ui.dp(6)); }
  ```
  **보고: 기존 셔플 버튼 검사("Fold8 16:10 A-style bottom active button not clipped")는 이제 Prism 스타일에서 항상 통과**(세로 폰에서 셔플이 GONE이라 배치되지 않은 위치를 봄).
  그래서 같은 자리를 새 아래 막대 버튼으로 검사함. 같은 블록의 One UI(G) 검사는 셔플이 보이므로 그대로 의미 있음.
- 그대로 통과(수정 없음): `PrismUiTest`의 기기 시트 동안 칩 숨김·복구(폰에서도 칩 유지), 표지 탭으로 칸 열기, 액션 알약 보임·폭(이제 아래 막대),
  `pulseAt` GIF(보이지 않는 버튼이면 무시), 99a 긴 제목이 ☆와 겹치지 않음, 넓은·세로 폴더블 ② 검사. `SirenForkTest` 9, `KotlinInteropTest`, `ScreenClassTest`,
  `ScreenChangeTest`의 나머지(출력 이름은 칩에서 읽음, 가로 폰, 가사 안내 문구 줄바꿈, 숨은 곡 정보 탭, 옆 패널·인셋·사이드바·탭 테스트).

새 테스트(`ScreenChangeTest`, 12개): `nonSquareCoverIsCentreCropped`, `reflectionSettingInPlayerScreenGroup`(영·한·일), `reflectionFollowsSettingBatterySaverAndArtSize`,
`phonePlayerCoverFillsTheTop`(369·393·412dp, 상태 표시줄 32dp·제스처 막대 24dp), `bottomStripShowsWhereItPlaysFrom`, `reflectionIsBuiltOnceAndDrawnBelowTheCover`,
`swipeCoverSwitchesBetweenCoverAndLyrics`(393·369dp, 접기·펴기 포함), `currentLyricLineShowsBeforeOpeningLyrics`, `infoStageCoverAndColourBackground`(707·1280dp),
`infoStageCompactCardShowsControlsWhenTapped`(707·1280dp × Prism·One UI, TalkBack, 접기·펴기), `infoStageLyricsAreLarge`, `otherStylesAndLayoutsKeepTheirPlayer`.
마지막 것 외에는 모두 옛 코드에서 실패 확인. 마지막 것은 지키는 테스트라 일부러 규칙을 망가뜨려(`fullBleed`가 스타일·가로를 무시) 실패하는 것을 확인하고 되돌림.

스크린샷(`app/build/outputs/ui-screens/`): `redesign_crop_stage3_1280`, `redesign_settings_reflection_en/_ko/_ja`, `redesign_phone_w369dp/_w393dp/_w412dp`,
`redesign_phone_insets_w393dp`, `redesign_phone_strip_w393dp`, `redesign_phone_queue_w393dp`, `redesign_phone_reflection_always/_never/_powersave/_lowres`,
`redesign_phone_android12`, `redesign_phone_lyrics_page_w393dp`, `redesign_phone_swipe_mid_w393dp`, `redesign_phone_now_line`, `redesign_stage3_colour_w707dp/_w1280dp`,
`redesign_stage3_compact_707/_1280/_707_oneui/_1280_oneui`, `redesign_stage3_controls_707/_1280/_707_oneui/_1280_oneui`, `redesign_stage3_lyrics_big_707/_1280`,
`redesign_oneui_phone_unchanged`, `redesign_side_panel_unchanged_707`. 참고 그림과 비교해 봄(배치·느낌 일치, Robolectric은 유리를 불투명 회색·흰색으로 그림).
일부러 바뀐 기존 스크린샷: Prism 세로 폰(`78_player_a_style_badge`, `80_wide_cover_16_10`, `91`·`92`·`97`, `99a`, 폰 `m3_fold_*`, `fix_lyrics_notice_phone_*`),
③(`m3_stage_3_info_*`, `fix_lyrics_notice_stage3_*`). `fix_landscape_player_*`, One UI 폰 스크린샷, ①·②는 배치가 이전과 같음(픽셀 비교: 차이는 진행 시간·배경 시계처럼
테스트 사이에 남는 정적 상태와 시간에 따른 것뿐. 예: 이전 실행은 `Player.progress`가 1:01, 지금은 0:00).

테스트: `PrismUiTest` 17, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 30(기존 18 + 새 12) — **58개 모두 통과, 실패 0**
(환경 차이 0 / 원본에도 있던 실패 0 / 내 변경 0). `assembleRelease`(lint vital 포함) 통과.

위험·남은 확인:
- 사용자의 그림은 One UI 스타일이라, 새 폰 모양은 기본 스타일에서만 보임.
- 16:10 표지 화면(412×659dp): 표지가 412×335dp로 가운데 잘리고 지금 줄·반사가 어두운 막(scrim) 위에 올라감. 실기기에서 확인 필요.
- 밝은 표지 위 흰 상태 표시줄 아이콘은 위쪽 막(32dp + 상태 표시줄)에 기댐.
- CPU 축소 흐림은 대비가 큰 표지에서 띠가 보일 수 있음(디더·160px로 완화, 보이면 240px로).
- ③ 707dp의 큰 가사(30sp, 약 300dp 폭)는 줄바꿈이 많음.
- Spotify는 재생 중인 목록의 곡 수를 모르는 경우가 많아 그때는 숫자를 숨김(앨범이면 `total_tracks`).
- 설정 부제목은 "모든 커버"지만 반사는 기본 스타일 세로 폰 플레이어에만 그려짐.
- Robolectric은 소프트웨어 그리기만 해서 하드웨어 `bgNode` 경로와 실제 프레임 간격은 실기기 gfxinfo로만 확인됨.

#### [실기기] 플레이어 디자인 변경 체크리스트 (폴드6 접은·펼친 화면, 탭 S10+)

- [ ] 설정 > 화면 > 스타일을 "A 스타일 (글래스)"로: 접은 화면에서 표지가 상태 표시줄 밑까지 꽉 차는지, 흰 표지 위 상태 표시줄 아이콘이 보이는지
- [ ] 반사: 자동·항상·사용 안 함 전환이 열린 플레이어에 바로 반영되는지, 플레이어를 연 채 배터리 절약을 켜고 끄기(자동이면 꺼졌다 켜짐), 기기 음악의 작은 표지에서 자동이면 없음, 대비 큰 표지에서 띠
- [ ] 표지 좌우 넘김 느낌(손가락을 따라오는지, 반쯤에서 놓기), 화면 가장자리 뒤로 가기 제스처와 겹치지 않는지, 아래로 밀어 닫기
- [ ] 지금 가사 줄이 노래와 맞는지(곡별 싱크 보정 포함), 누르면 가사, 가사 없는 곡에서 숨김
- [ ] 아래 막대: 재생 중 이름·곡 수, 누르기·위로 밀기 → 대기열, 추가(+) 메뉴, 가사 버튼 강조, 기기 버튼(Spotify 기기 목록)
- [ ] 16:10 표지 화면(폴드 계열 412×659dp)에서 겹침·잘림
- [ ] ③(펼친 화면, 탭 S10+ 가로·세로): 작은 카드, 카드·표지 누르면 재생 버튼, 4초 뒤 사라짐, 진행 막대 끌기·볼륨·메뉴 중에는 유지, TalkBack 켜면 항상 보임
- [ ] ③ 배경색이 표지 오른쪽 가장자리 색이고 흰 글자가 읽히는지, 큰 가사, 출력 칩이 스위치 옆
- [ ] 각 단계 접기·펴기(같은 단계·칸 유지, ③은 작은 카드로), AOD 진입·해제, One UI 스타일
- [ ] 플레이어를 연 채 가만히 둔 상태에서 `adb shell dumpsys gfxinfo <패키지>`: 폰 표지 화면과 ③ 작은 카드에서 프레임 수가 계속 늘지 않는지
- [ ] Android 12 기기가 있으면 같은 확인(셰이더 없는 경로)

#### 플레이어 디자인 변경 리뷰 수정 (2026-11-30)

리뷰에서 확인된 문제를 고침. 테스트를 먼저 쓰고 옛 코드에서 실패를 확인한 뒤 고침(테스트만 바꾼 커밋은 일부러 망가뜨려 실패하는지 확인). 수정마다 커밋 하나.

- `cae0c81` 반사 "자동" 기준: 표지의 짧은 변이 화면 표지 폭 px의 0.45배 이상이어야 해서, 393dp(3배) 폰의 480px 기기 음악 표지와
  1440px 폭 폰의 640px Spotify 표지(전부)에 반사가 없었음 → 원본 그림 기준 300px 이상(반사는 32px로 줄여 흐리므로 화면 밀도와 무관).
  `reflectionOn`에서 화면 폭 인자를 뺌. 이에 따라 같은 브랜치의 `reflectionFollowsSettingBatterySaverAndArtSize` 단언
  "auto: off for 480px art (less than 0.45 of 1179px)"를 "auto: 480px art"(켜짐)로 바꾸고 393dp 480px·1440px 폭 640px 열린 플레이어 검사 추가.
- `53d0c2f` 반사 길이: 표지 아래 약 90dp에서 사라져 점·제목·조작부가 그냥 배경 위에 있었음 → 진행 막대까지 그리고, 점 높이까지 진하게, 제목을 지나 smoothstep으로 사라짐.
  점 위치가 비트맵 캐시 키에 들어감(여전히 표지·배치마다 한 번). 테스트 `reflectionReachesTheTitleRow`(393·369dp: 점 옆 불투명도 ≥ 0.6, 제목 옆 ≥ 0.3, 재생 버튼 0).
- `bb46179` 일시정지: "일시정지 시 축소"(기본 켬)로 꽉 찬 표지가 둥근 카드로 돌아갔음 → 꽉 찬 폰 표지는 축소하지 않고 모서리도 각진 채. 다른 배치는 그대로 축소.
  테스트 `pausedPhoneCoverStaysEdgeToEdge`(One UI 폰은 여전히 축소).
- `f40ce2a` 출력 칩: 진행 막대 아래 흰 알약 → 꽉 찬 폰 플레이어에서는 아이콘·글자만(반투명 흰색, `GlassChip.flat`). 이름 표시·기기 메뉴는 그대로(기존 출력 이름 테스트 유지). 테스트 `phoneOutputNameIsAPlainLabel`.
- `63ddbba` ③ 흐려짐 테스트가 실패할 수 없었음(오른쪽 빨강이 이미 대비 4.5:1이라 흐리지 않아도 통과) → 오른쪽을 연노랑으로, 왼쪽·위·아래 가장자리가 그대로인지도 검사.
- `2f16600` ③ 707dp 이음매: 창 절반이 927.5px라 표지 마지막 열이 반만 지워져 세로 선이 보임 → 흐림이 가장자리 1px 앞에서 0이 되고 픽셀 단위로 넘어서 그림.
- `b73a408` ③ 흐려짐 폭: 표지의 38%, 두 점 직선 그라데이션이라 시작선이 보임 → 마지막 25%만, smoothstep 9단계.
- `897ef27` 곡이 바뀌면 지금 가사 줄을 바로 지움(새 곡 가사를 찾는 동안 이전 곡 가사를 새 곡 시간으로 읽던 문제). 테스트 `currentLyricLineClearsWhileTheNextSongsLyricsLoad`.
- `0b0a613` 넘기는 애니메이션(520ms) 도중 시작한 스와이프가 애니메이션과 싸움 → 넘기기 시작 때 취소. 테스트 `swipeTakesOverAPageTurn`
  (Robolectric은 520ms를 첫 프레임에 끝내므로 첫 프레임 전에 스와이프).
- `53e6856` 표지 화면에서 오른쪽 스와이프(왼쪽에 페이지 없음)가 동작 내내 가사 칸으로 바꾸고 가사 버튼을 깜빡임 → 무시. 테스트 `rightwardSwipeOnTheCoverPageDoesNothing`.
- `ac51e1c` 가사 화면에서 표지로 되돌아 넘길 때 예전 줄이 보임 → 가사 화면에서도 지금 줄을 따라감(줄이 바뀔 때만 배치). 테스트 `currentLyricLineIsCurrentWhenSwipingBack`.
- `237272d` 페이지 점: TalkBack 두 번 탭(ACTION_CLICK)으로 아무 일도 없었음 → 클릭 리스너(손가락은 닿은 점, 위치 없는 클릭은 다른 페이지). 테스트 `pageDotsTurnThePageForTalkBack`.
- `6cd8995` 배경 오로라가 가사·대기열 화면에서도 멈춰 있었음(위 설명은 "표지 화면"만이었음) → 표지 화면(mode 0)에서만 멈춤. 테스트 `phoneBackgroundMovesOnTheLyricsAndQueuePages`.
- `60818c1` ③ 배경색 캐시가 그림만 키로 써서 접기·펴기·회전 뒤 다른 잘림 모양의 색이 남음 → 칸 모양도 키에. 테스트 `stageColourFollowsTheCropAfterAWindowChange`(707 → 900×600dp).
- `5121357` "재생 중": Spotify 목록은 누른 곡 제목, 기기 음악은 누른 곡의 앨범 + 목록 길이, Spotify 앨범·플레이리스트 화면(`playContext`)은 이전 출처 이름이 남았음
  → `MainActivity.playList(items, idx, ctx, ctxTitle, ctxCount)`와 `Player.setSource`. 앨범·아티스트·플레이리스트 화면과 좋아요 표시한 곡은 자기 이름(곡 수는
  앨범 `total_tracks`·플레이리스트 `tracks.total`·기기 목록 길이, 좋아요는 모름), 이름 없는 목록(검색 결과, 곡 하나)은 곡의 앨범과 앨범 곡 수(기기 음악은 숫자 없음).
  테스트 `playingFromNamesTheListNotTheSong`.
- `82aa851` 지금 가사 줄을 TalkBack이 읽음(설명 = 그 줄, 클릭 동작 이름 "가사"). 테스트 `currentLyricLineReadsOutForTalkBack`.
- `26f755e` ③ 카드: 접근성 이름이 항상 "재생 버튼 보기" → 상태에 따라 보기/숨기기(새 문자열 `np_hide_controls` 세 언어)와 그대로 동작, TalkBack 터치 탐색 중에는
  카드 자체를 알리지 않음(안의 글자·버튼은 그대로), 4초 숨김은 접근성 "반응 시간" 설정(`getRecommendedTimeoutMillis`)을 따름. 테스트 `infoStageCardSpeaksItsState`.
- `16e74ba` 폰 배치 테스트(`assertBleedLayout`)에 배치 순서 검사: 표지 가장자리까지·각진 모서리, 점 → 제목/아티스트 왼쪽·☆/… 오른쪽 → 가는 진행 막대·양끝 시간 → 가운데 재생 줄 → 아래 막대.
- `292d5d9` ③ 작은 카드의 음질 배지 테스트 `infoStageCompactCardHoldsTheQualityBadge`(24bit/96kHz, 두 스타일·두 크기). 현재 코드로 통과(지키는 테스트).
- `d7fe24b` "재생 버튼 둥근 배경 없음" 검사가 옛 코드에서도 늘 참이었음 → 버튼 안쪽 가장자리와 바깥 픽셀 비교, 글리프 크기 검사 추가.

- `956dc04` 새 테스트 `currentLyricLineClearsWhileTheNextSongsLyricsLoad`가 전체 실행에서만 실패(앞 테스트가 두 번째 곡의 가사를 정적 캐시에 남김) → 다른 테스트가 쓰지 않는 곡으로.

스크린샷(새로): `redesign_phone_reflection_reach`, `redesign_phone_paused`, `redesign_phone_output_label`, `redesign_stage3_badge_prism/_oneui`. 기존 `redesign_*`도 모두 다시 찍음.
테스트: `PrismUiTest` 17, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 44(이전 30 + 새 14) — **72개 모두 통과, 실패 0**
(환경 차이 0 / 원본에도 있던 실패 0 / 내 변경 0). `assembleRelease`(lint vital 포함) 통과.

리뷰 지적 중 고치지 않은 것: 없음(전부 확인됨). 같은 지적의 중복(1440px 반사 2건, 페이지 점 TalkBack 2건, 배경 멈춤 2건)은 한 커밋으로 고침.
남은 제안(지적 밖, 고치지 않음): 아래 막대의 가사 버튼(`lyricsBtn`)에 접근성 이름이 없음(추가·기기 버튼은 있음).

[실기기] 추가 확인:
- [ ] 반사가 점·제목 뒤까지 보이고 진행 막대에서 사라지는지, 밝은 표지에서 제목 글자가 읽히는지
- [ ] 일시정지해도 폰 표지가 꽉 찬 채인지, ③ 707dp에서 표지 오른쪽 끝 세로 선이 없는지
- [ ] Spotify 플레이리스트·앨범·검색 결과에서 틀었을 때 "재생 중" 이름과 곡 수

#### 2차 A: A 스타일 삭제, G 폰 플레이어를 꽉 찬 배치로 (2026-11-30)

사용자 결정: "A 스타일 (글래스)" 삭제, G 스타일만. 커밋 3개(각각 전체 테스트 통과):
- `574fcff` G 폰 플레이어가 꽉 찬 배치(`fullBleed`)를 씀. G 모양 유지: 물결 진행 막대(막대와 그 위가 16dp 위로), 하트, 제목 줄 오른쪽에
  AOD(달)·하트·…(기기 음악은 하트 없이 AOD가 그 자리), 이전/재생/다음 둥근 배경(56/68dp, 짧은 표지 화면 52/64dp), 아래 막대의 가사 강조.
  꽉 찬 폰 표지는 일시정지에도 줄지 않아 "일시정지 시 축소"는 이제 가로 폰과 ②·③에만 적용. 셔플·반복은 대기열 칸, 볼륨은 하드웨어 키.
  옆 패널은 아직 이전 G 배치(2차 BCG에서 바꿈).
- `0f013b1` G만: `Ui.gStyle`은 항상 참, 저장된 `player_style=prism`은 읽지 않음(이전 없음). 설정 > 화면의 스타일 선택·설명, 설정 > 인터페이스의
  "탭바 항상 펼치기"(A 폰 독 전용) 삭제, 문자열 `player_style`·`player_style_prism`·`player_style_oneui`·`style_note`·`keep_expanded` 세 언어에서 삭제.
  새 테스트 `storedPrismStyleIsIgnored`(영·한·일, 폴드6 접은 화면): 옛 코드에서 "en: G style app-wide"로 실패 확인.
- `55ebff8` G 접기(동작 변화 없음): `Ui.gStyle ? g : a`를 g로 접고 필드 삭제, NowPlaying `oneui`와 A 분기 삭제.
  A 전용 삭제: 독 렌즈와 A 폰 막대(접기는 항상 0, `setCollapsed`·`isCollapsed`는 유지), 스위치·슬라이더 유리 손잡이, 헤더 유리 뒤로 버튼,
  메뉴의 헤더 알약 물방울 변형, AGSL 굴절 셰이더(G에서는 쓰지 않았음. `Glass.shadersOk`는 하드웨어 유리 경로 조건으로 남김).

**보고: `Ui.gStyle`은 앱 전체 설정이었음**(색, 모서리, 누름 동작, 페이지 전환, 메뉴, 설정 줄, 사이드바, AOD, 폰 독). 기본값 A를 쓰던 사람은 앱 전체가
G로 바뀜(접히지 않는 하나로 된 폰 독 포함). 사용자는 이미 G라 플레이어 밖은 그대로.

지시서와 다르게 한 것:
- 물결 위치: 지시서 식(`seekY - h/2 + 10dp`)이면 시간·출력 줄이 재생 버튼과 겹쳐서, G에서는 막대와 위 칸을 16dp 올리고 물결 선이 시간 줄 7dp 위에 오게 함.
- A1의 하트 변경: A1에서는 A 꽉 찬 배치의 별을 남김(테스트가 A2에서 하트로 바뀜). A2부터 하트만.
- `shufInPill`은 그대로(`!o && !wide`, G에서는 거짓). A3에서 삭제.
- 독 `drawTabs`의 접는 분기는 태블릿 검색 중에도 쓰여서 남김.
- `assertBuiltForPageWidth`: G에서 앨범 페이지 제목이 최상위 모양(34sp 상한)으로 만들어짐(뒤로 표시가 생성자 뒤에 정해져서). 원래 G 동작이라 테스트가 상한을 여백으로 판단. 앱 쪽은 고치지 않음(제안).

바꾼·지운 테스트(사용자가 A 삭제·G 폰 배치를 정함): `ScreenChangeTest` pausedPhoneCoverStaysEdgeToEdge(G도 꽉 찬 채), phoneOutputNameIsAPlainLabel(G도 글자만),
otherStylesAndLayoutsKeepTheirPlayer(G 폰 블록 반대로, 가사 화면 스타일 전환 블록 삭제), tabHighlightFollowsTheTabWhileTheDockIsFolded(G 독은 접히지 않음, 접힌 알약 선택 검사 삭제),
가로 폰 One UI 두 번째 회차 삭제, 스타일 반복 테스트는 G만, `shotOneUi`와 `_oneui` 스크린샷 삭제, assertBleedLayout(둥근 배경 그려짐·하트·물결·AOD/하트/… 순서),
foldUnfoldKeepsStackScrollAndPlayer(가로 G에서 칸이 열리면 출력 칩이 비켜서 칩 글자로 확인), assertLandscapeFits(G 목록 고정).
`PrismUiTest` A 스타일 배지·유리 알약 블록과 `78_player_a_style_badge` 삭제, 16:10 A 4버튼 알약 → 아래 막대 폭, A 셔플 잘림 검사 삭제, G 셔플 잘림 → 이전/재생/다음·AOD·하트·…,
G 배지·칩 위치 → 서로 겹치지 않음, 99a에 AOD 추가, `shaderCompiles` 삭제(A 전용 셰이더). `SirenForkTest` 화면 페이지 확인 문자열 `player_style` → `set_theme`.

스크린샷: `round2_g_phone_bleed`, `round2_g_phone_stored_prism`, `round2_settings_appearance_en/_ko/_ja`.
테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 45 — **72개 모두 통과**.

[실기기] 2차 A:
- [ ] 접은 화면 G 플레이어: 표지가 위까지 꽉 차고 물결·하트·달·…·둥근 버튼, 가사 화면으로 넘길 때 달·하트·…가 함께 움직이는지
- [ ] 설정 > 화면에 스타일 선택이 없고 앱 전체가 G 모양인지(이전에 A였던 기기에서도)

#### 2차 BCG: 옆 패널 새 배치, 부드러운 흐림, 위쪽 쌓기 (2026-11-30)

사용자 항목 B·C·G·L. 커밋 3개(각각 전체 테스트 통과, 새 테스트는 옛 코드에서 실패 확인):
- `1eed648` 옆 패널(①)이 폰과 같은 새 배치를 패널 폭으로 씀(`fullBleed = !wide && !land`). 옛 한 칸 G 배치(`computeSlots`의 일반 칸, `layoutOneUi`, `placeVolume`) 삭제.
  확대 버튼은 표지 위 오른쪽 위(s+8dp). 페이지 넘김은 패널 왼쪽 16dp(페이지와 맞닿은 곳)와 오른쪽 24dp(시스템 뒤로 가기)에서 시작하지 않음(폰에서도 같음).
  옆 패널 표지 화면도 배경을 멈춤(`animatesBackground`가 `fullBleed`를 따름). `panelWidth`·`setPlayerInset`·접기·펴기·②는 그대로.
- `7615f17` 새 `Blur`(CPU): 반씩 줄여 크롭 폭의 1/4(96~256px)로, 3회 박스 흐림(가우스에 가까움, 프리멀티플라이, 가장자리 고정), 4×4 바이어 디더.
  반사는 표지 아래 줄을 1:1로 비추고(늘이지 않음) 흐림이 위→아래로 깊어짐. 표지 마지막 줄을 선명하게 뒤집은 띠(`seamBmp`)가 처음 12dp에서 흐림으로 녹아 이음매 없음.
  배경 오로라(`soft()`, 96px r=8)와 AOD `frozenArt`도 같은 흐림. 여전히 표지·칸마다 한 번(`reflBuilds`).
- `fff6b14` 위쪽 쌓기(`coverFit`): 상태 표시줄 높이(s) = 표지의 흐린 색 띠(열마다 깊게 흐린 표지 평균, 20% 어둡게) → 2s 높이 띠 = 표지 위쪽을 위로 비춘 반사
  (표지 옆은 약하게, 위로 갈수록 깊게 흐려 색 띠로 녹음, 위 이음매도 선명한 띠) → 선명한 정사각 표지 → 아래 반사(제목까지 중간, 진행 막대 40dp 위부터 깊게,
  재생 버튼에서 가장 깊게, 재생 버튼 24dp 아래에서 사라짐) → 진행 막대·재생 버튼. 반사 "사용 안 함"·자동 꺼짐: 색 띠 + 표지 + 배경(거울 없음).
  기존 위쪽 어두운 막(topScrim)은 색 띠로 대체, 아래 막은 유지. 매 프레임은 비트맵 몇 장만 그림(색 띠는 `washes()`, 표지·칸마다 한 번, `washBuilds`).

`coverFit` 규칙(지시서대로): limit = 점 높이 − 64dp(16:10 표지 화면 40dp), 띠 = `reflTop()`(지금 2) × s.
s + 띠 + W ≤ limit이면 표지 (0, s+띠); 아니면 띠를 먼저 줄임; 그래도 모자라면 띠 0, 높이 limit − s가 W의 88% 이상이면 가운데 12% 이하 자르기, 그보다 작으면 통째 정사각 + 양옆 흐린 여백(`gutters`).
실제 수치(s 32dp, n 24dp; 지시서 표와 다른 것은 지시서의 limit 값이 지금 배치와 16dp 다름):

| 창 | 결과 |
|---|---|
| 폴드6 접은 화면 369×905 | limit 485, 띠 64, 표지 96..465 (3s) |
| 393×852 | limit 432, 띠 7, 표지 39..432 |
| 412×659 (16:10) | 높이 263 < 0.88W → 정사각 263, 양옆 여백 (전: 412×311 자르기) |
| 옆 패널 360×823 | limit 403, 띠 11, 표지 43..403 |
| 옆 패널 560×800 (1280 태블릿) | 정사각 약 425, 양옆 여백 |

**보고: 폰·옆 패널·짧은 표지 화면에서 표지를 12% 넘게 자르지 않음.** 그보다 짧으면 통째 정사각 + 흐린 여백(깊게 흐린 표지를 창 폭으로 깔고 반사처럼 아래로 사라짐,
가운데 반사는 양옆 12%를 녹임). **상태 표시줄 영역은 늘 흐린 색 띠이고 선명한 표지가 아님.** 선명한 표지는 이제 y=0에서 시작하지 않음.

지시서와 다르게 한 것:
- 반사 길이: 지시서 "M = reflBottom × (ctrlY − 표지 아래)이고 투명도는 ctrlY+24dp에서 0"은 서로 맞지 않아서, 그리는 길이를 ctrlY+24dp까지로(`reflBottom()` 곱함) 하고 끝에서 0.
- `ramp()`는 DST_IN 그라데이션 대신 픽셀 배열을 줄마다 smoothstep으로 섞음(결과 같음, 소프트웨어 테스트에서 정확).
- 위쪽 색 띠는 "표지 전체를 늘인 것" 대신 열마다 깊은 흐림의 평균(위아래로 같은 색): 빨강 위·파랑 아래 표지를 늘이면 색 띠 안에서 색이 위아래로 달라져서.
- 위쪽 반사·색 띠·여백은 아래 반사와 같은 캐시 키가 아니라 `washes()`(반사 꺼짐에서도 필요)와 `reflect()`(위쪽 반사 띠)로 나눔. `reflBuilds`는 반사만 셈, 색 띠는 `washBuilds`.
- `reflectionIsSmooth`는 BCG2에서 393dp, BCG3에서 폴드6 접은 화면으로 바꾸고 위쪽 띠 검사 추가(393dp는 위 띠가 7dp뿐이고 표지가 내려와 아래 검사 영역이 34dp).
- 가로 폰의 표지 모서리 30dp(`artRadius`의 `!wide` 분기)는 그대로 둠: 이제 그 분기는 가로 폰에만 쓰이고, 지우면 가로 폰 모양이 바뀜.

바꾼 기존 테스트(사용자 항목 C·G):
- `ScreenChangeTest.java:553` foldUnfoldKeepsPlayerStage: 옆 패널에서 `queueBtn.performClick()` → `fromName.performClick()`(대기열 버튼이 GONE이라 그대로면 아무 일 없이 지나갈 수 있었음).
- `ScreenChangeTest.java:1617` reflectionIsBuiltOnceAndDrawnBelowTheCover "side panel: moving background" → "background held still on the cover page".
- `ScreenChangeTest.java:3002-3006` otherStylesAndLayoutsKeepTheirPlayer 옆 패널 블록: "not the full-bleed layout" → full-bleed, "shuffle and queue in the pill" → 아래 막대의 추가·가사·출력 보임 + 셔플·대기열 안 보임 (표지 가운데 단언은 그대로).
- `ScreenChangeTest.java:1807-1818, 1868-1870` assertBleedLayout: "slot from the top left corner"·"cover drawn from the very top" → 색 띠 높이 = s, 표지 위 = s + 띠, 여백이 있으면 정사각·가운데,
  없으면 폭 전체·12% 이하 자르기, 그린 표지 = 칸; "edge to edge"와 모서리 검사는 여백이 있으면 표지 왼쪽 끝 기준.
- `ScreenChangeTest.java:1911-1919` phonePlayerCoverFillsTheTop: 시스템 막대 회차에 폴드6 접은 화면 추가, 표지 위 = 3s 단언 추가.
- `ScreenChangeTest.java:1328` nonSquareCoverIsCentreCropped → nonSquareCoverFitsWithoutHeavyCrop, 폰 블록 추가(412×659: 정사각·여백·여백은 흐림). ③ 부분은 그대로(Part D에서 바뀜).
- `ScreenChangeTest.java:1653, 1660` reflectionReachesTheTitleRow: "drawn down to the progress bar"(끝이 진행 막대 근처) → "drawn down behind the transport"(재생 버튼 가운데~아래+24dp),
  "gone by the transport ≤ 0.02" → "all but gone ≤ 0.06"(재생 버튼 높이에서 약 0.03: 깊게 흐린 반사가 버튼 뒤로 사라짐). 점 ≥ 0.6, 제목 ≥ 0.3은 그대로.
- 지운 단언: 없음.

새 테스트(옛 코드에서 실패):
- `sidePanelUsesTheNewLayout`(707·1280): "707: the side panel uses the new layout".
- `reflectionIsSmooth`(16px 체크 표지): 옛 코드 이웃 차 7/255(한도 6), 2차 차분 9(한도 4). 이음매 검사만은 옛 코드도 통과(13/255, 한도 24). 지표를 더 조이지 않음(전체로는 실패).
- `gPhoneHasTheNewLayoutAndGLook`(369·393·412dp): "w369dp: the status-bar area is a blurred wash (largest step 126)".
- `topStackOrder`(폴드6): "the cover at 3x the status bar expected 252 but was 0".
- `nonSquareCoverFitsWithoutHeavyCrop` 폰 블록: "the cover is a whole square RectF(0, 0, 824, 590)".

스크린샷: `round2_side_panel_707/_1280`, `round2_blur_mirror`, `round2_g_phone_w369dp/_w393dp/_w412dp`, `round2_top_stack_always/_never`, `round2_phone_gutters_w412dp`.
사용자 그림(941f5114: 32px 블록·이음매)과 비교: 블록·이음매 없음, 체크 표지는 고르게 회색으로 흐려짐.
테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 49 — **76개 모두 통과**.
`assembleRelease`는 클라우드에서 확인 못 함(오프라인 캐시에 `lint-gradle 32.5.1`이 없음, 환경 차이).

남은 것·제안(고치지 않음):
- 393dp 같은 보통 폰은 위 반사 띠가 7dp뿐(띠를 먼저 줄이는 규칙). 넓히려면 표지를 더 줄이거나 자르는 결정이 필요.
- 16:10 표지 화면에서 지금 가사 줄이 표지 아래쪽 위에 겹침(limit이 점 − 40dp, 이전부터 같음).
- `AodOverlay.frozenArt`는 만들기만 하고 그리지 않음(이전부터). 지우기 제안.
- 여백이 있을 때 색 띠와 여백 배경이 만나는 곳에 옅은 가로 경계가 보임(색 띠는 열 평균, 여백은 흐린 표지).

[실기기] 2차 BCG:
- [ ] 폴드6 접은 화면: 상태 표시줄에 선명한 표지가 없고 흐린 색 띠 → 위로 비친 띠 → 표지 순서, 흰 아이콘이 보이는지
- [ ] 아래 반사가 블록 없이 부드럽고 표지 아래 이음매가 없는지, 재생 버튼 쪽에서 깊게 흐려 사라지는지(대비 큰 표지 포함)
- [ ] 펼친 화면·탭 S10+ 옆 패널: 새 배치, 패널 안 넘김, 패널 옆 페이지 스크롤·탭, 확대 → ②, ② → 옆 패널, 접기·펴기 칸 유지
- [ ] 탭 S10+ 옆 패널(560dp)과 16:10 표지 화면: 정사각 표지 + 흐린 여백
- [ ] `dumpsys gfxinfo`: 표지 화면에서 가만히 두면 프레임이 늘지 않는지, 곡 바꿀 때 끊김(반사·색 띠 만들기 수 ms)

#### 2차 D: ③ 표지 통째로, 남는 곳은 반사로 (2026-11-30)

사용자 항목 D("확대 아님, 반사 활용해서 채울 것"). 커밋 2개(각각 전체 테스트 통과, 새·바뀐 테스트는 옛 코드에서 실패 확인):
- `ba60172` 반사 만들기를 한 단계로(`buildMirror`, 동작 변화 없음). `reflect()`의 몸통을 옮기고 캐시 키·필드(`reflBmp`·`seamBmp`·`topBmp`·`reflBuilds`)는 그대로.
  폰 반사 스크린샷(`round2_blur_mirror`, `redesign_phone_reflection_*`)은 바이트 단위로 같음.
- `d0602cd` ③이 표지를 통째로 보여 주고 왼쪽 절반의 나머지를 반사로 채움. ②는 그대로(`sideK` 0이면 새 코드가 돌지 않음, 스크린샷은 배경 빛줄기 시간 차이뿐).

배치(`wideSlots`의 `art3`, s = 상태 표시줄, half = 창 폭의 절반, 표지 비율 = 그림의 폭/높이):
- 띠 = min(`reflTop()`·s, H − s − half/비율). 표지 = (0, s+띠, half, s+띠+half/비율): 왼쪽 끝, 자르지 않음.
- 그 높이가 창에 안 들어가면(가로로 넓은 절반) 띠 0, 표지 높이 = H − s, 폭 = 높이×비율, 오른쪽은 빈 칸(`stageGap`).
- 표지 아래(`stageFill`)는 반사, 그림 비율이 바뀌면(다음 곡) 다시 배치.

| 창 (s 32dp) | 결과 |
|---|---|
| 707×823 (폴드6 펼침) | 띠 64, 표지 96..449.5 (353.5 정사각), 반사 449.5..823 |
| 1280×800 | 띠 64, 표지 96..736 (640), 반사 736..800 (대부분 정보 카드 밑) |
| 1280×600 | 띠 0, 표지 32..600 (568 정사각), 빈 칸 568..640 |
| 900×600 | 띠 64, 표지 96..546, 반사 546..600 |

그리기(`drawArt`, ③ = `sideK` > 0): 왼쪽 절반 전체(그리고 ②↔③ 미끄러지는 동안의 표지)를 레이어 하나로 그려서, 오른쪽 끝 마지막 25% smoothstep 흐려짐이
표지·띠·반사·빈 칸에 한꺼번에 걸림(2f16600의 픽셀 맞춤 그대로). 레이어 안:
- 반사 켜짐: 위에 색 띠(표지 열 평균) + 위로 비친 띠(폰과 같은 방식) + 그 위 옅은 막(배치 버튼·손잡이용, 0x40 → 0), 표지, 아래 반사(밝게 → 깊게:
  1/4·1/2·3/4 지점, 마지막 25%에서 배경 무대색으로 사라짐, 표지 아래 12dp 선명한 이음매), 빈 칸에는 표지 오른쪽 끝 색을 옆으로 이어 그림(표지 옆은 살짝,
  멀수록 깊게 흐림).
- 반사 꺼짐(사용 안 함·자동 꺼짐): 표지만, 표지 아래 30%가 무대색으로 흐려짐(이 경우에만). 표지 위·아래·옆은 무대색.
- 모두 `sideK`(②↔③)와 `reflA`(켜고 끄기) 배율.
- ③ 반사 캐시는 폰과 따로(`stageMir`, 키 = `art3` 크기·반사 높이·s·띠·빈 칸 + 단계 3). 미끄러지는 표지(`artBig`)가 아니라 `art3`로 정해서 ②↔③ 동안 다시 만들지 않고,
  접기(폰 반사를 만듦)·펴기 뒤에도 ③ 것이 남음. 만든 수는 `reflBuilds`에 같이 셈. 작은 사본 폭은 그려지는 폭의 1/4(96~256px): 480px 그림이 1280px로 그려지는 ③에서
  그림 폭 기준 1/4(120px)이면 1280×800의 짧은 반사에 꺾임이 보였음(2차 차분 5).
- `updateReflection`: 원함 = (꽉 찬 폰·옆 패널 또는 ③) 그리고 설정. `setPanel`이 부름(②에는 반사 없음).
- 무대색(`stageColorNow`): 표지 전체의 오른쪽 끝에서, 캐시 키는 그림만(창 모양 없음). 접기·펴기·회전해도 같은 색.
- ③에서 표지 누르기(재생 버튼 보이기/숨기기)는 왼쪽 절반 어디든(표지·띠·반사·빈 칸). 전에는 표지가 절반을 채워서 같았음.

지시서와 다르게 한 것:
- 반사 꺼짐일 때 "띠·반사 자리 = 무대색 + `soft()` 35%" 대신 무대색만(상태 표시줄 자리 포함). 사용자 말 "무대색으로 채움"과 새 테스트("Never: 무대색 ±12")에
  맞춤. 35% 흐린 표지를 얹으면 ±12를 넘음.
- 빈 칸은 "깊은 흐림을 늘인 것" 대신 표지 오른쪽 끝 열의 색을 옆으로 이은 것: 깊게 흐린 전체 표지(20% 어둡게)를 늘이면 표지 끝에 세로 경계가 보였음.
- `reflBmpPhone`/`reflBmpStage` 이름 대신 폰은 `reflBmp` 그대로(테스트가 이름으로 읽음), ③은 `stageMir`.
- `drawReflection`의 위쪽 막(topScrim)은 BCG에서 이미 색 띠로 대체돼 없음. ③에는 색 띠·띠 위에만 옅은 막을 새로 둠.
- 반사·위 띠는 표지의 반쯤 덮인 마지막·첫 줄부터 그림(707dp에서 표지 아래 끝 1179.5px 줄에 배경이 비쳐 옅은 가로선이 보였음).
- 바뀐 테스트의 "마지막 열 = 무대색" 이음매 검사(707dp 927.5px)는 그대로 두고, 바닥 끝 검사만 실제 표지 아래 끝 + 반사 검사로 바꿈.

바꾼 기존 테스트(사용자 항목 D):
(줄 번호: 옛 파일 → 새 파일)
- `ScreenChangeTest.nonSquareCoverFitsWithoutHeavyCrop` ③ 부분(`:1362` → `:1366-1368`): "stage 3: the slot is not square" → "the slot has the picture's shape, never cropped"(폭/높이 = 1)
  + "as wide as the left half or as tall as the window under the status bar". 가운데 초록 검사는 그대로. 4:3 다음 곡 표지 검사 추가(`:1375-1384`, 비율 4/3, 폭 = 절반).
- `ScreenChangeTest.infoStageCoverAndColourBackground`(`:2610-2611` → `:2627-2631`): "the cover fills the left half top to bottom" → "the whole cover at the top of the left half"
  (0, s+띠, 절반, s+띠+절반). `:2619`·`:2621`·`:2641`(→ `:2641`·`:2643`·`:2662`)의 H/2 검사 줄 → 표지 가운데 높이(H/2는 707dp에서 반사 자리).
  `:2646`(→ `:2667`) 가장자리 검사 {W/4, H−2} → 표지 아래 끝, {W/4, s+1} → 표지 위 끝. 반사 검사 추가(`:2672-2674`, 표지 아래 24dp에서 파랑).
  흐려짐 위치 검사의 잘림 계산은 그대로(정사각 칸이면 자르지 않는 값이 됨).
- `ScreenChangeTest.stageColourFollowsTheCropAfterAWindowChange`(`:2673-2694` → `:2710-2739`) → `stageColourComesFromTheWholeCover`: "707dp: the red right edge"(옛 좁은 잘림의 끝)
  → 표지 전체 기준 색 = `stageColorFor(b, 1)`이고 초록, "900x600dp: taken again for the new crop" + 초록 → "no crop, the same colour", 다음 곡 표지에서 다시 정함 추가.
- 지운 단언: 없음.

새 테스트 `infoStageShowsTheWholeCover`(`:3495`, 707×823, 1280×800, 1280×600, 상태 표시줄 32dp): 칸이 정사각·폭 = min(절반, H−s)·왼쪽 0·위 = s+띠, 그린 표지 = 칸,
표지 왼쪽 위 빨강·왼쪽 아래 파랑·왼쪽 열 초록(옛 코드는 왼쪽 열을 잘라 냄), 오른쪽 끝 = 무대색 ±40, 항상: 표지 아래 24dp 파랑·반사 부드러움(이웃 차 ≤ 6, 2차 차분 ≤ 4,
정보 카드 밑은 뺌; 측정값 707 3/3, 1280 6/3, 1280×600 빈 칸 3/4)·반사 오른쪽 끝도 무대색, 1280×600: 빈 칸 부드러움, 가만히 1초·②→③ 미끄러짐(`sideK` 0.1~1)·707 접기(폰이 자기 반사를 만듦)·펴기 뒤 `reflBuilds` 그대로,
사용 안 함: 표지 아래·위 띠·빈 칸 = 무대색 ±12.

옛 코드(`ba60172`)에서의 실패:
- `infoStageShowsTheWholeCover`: "707: the whole cover, square like the picture RectF(0.0, 0.0, 927.5, 2160.0) expected 1.0 but was 0.429"
- `infoStageCoverAndColourBackground`: "w707dp: the whole cover at the top of the left half RectF(0.0, 0.0, 927.5, 2160.0)"
- `nonSquareCoverFitsWithoutHeavyCrop`: "stage 3: the slot has the picture's shape, never cropped (RectF(0.0, 0.0, 1280.0, 1600.0)) expected 1.0 but was 0.8"
- `stageColourComesFromTheWholeCover`: "707dp: from the whole cover expected ff117f3a but was ffdc2626"

스크린샷: `round2_stage3_707_always`, `round2_stage3_707_never`, `round2_stage3_1280_always`, `round2_stage3_1280x600_always`. 사용자 그림(e54faf7c·33b8d741: 확대·잘림)과
비교: 표지 전체가 보이고 아래는 반사가 무대색으로 녹음, 오른쪽 끝 흐려짐 유지. 일부러 바뀐 기존 스크린샷: ③(`m3_stage_3_info_*`, `redesign_stage3_*`,
`redesign_crop_stage3_1280`, `fix_lyrics_notice_stage3_*`, `m3_fold_1_unfolded_player`).

테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 50(이전 49 + 새 1) — **77개 모두 통과, 실패 0**
(`ba60172`·`d0602cd` 각각 전체 실행). `assembleRelease`는 이번에도 클라우드에서 확인 못 함(오프라인 캐시에 `lint-gradle 32.5.1` 없음, 환경 차이).

남은 것·제안(고치지 않음):
- Robolectric은 상태 표시줄이 0이라, `bars()`를 부르지 않는 기존 ③ 테스트·스크린샷은 표지가 y=0에서 시작(색 띠·위 띠 없음). 실제 기기는 s+띠부터.
- 707dp처럼 세로로 긴 절반은 반사가 표지보다 길어(373.5dp) 표지 전체를 비추고 1.06배 늘임. 태블릿 세로(800×1280)는 약 2배 늘어남(깊은 흐림이라 티는 적을 것).
- 1280×800에서는 반사 자리(64dp)를 정보 카드가 대부분 덮음.
- 테스트들이 정적 이미지 캐시(`Img.MEM`)에 표지를 남겨 뒤 테스트의 스크린샷 표지가 실행 순서에 따라 바뀜(이전부터). 새 테스트는 끝에 기본 표지로 되돌림.

[실기기] 2차 D:
- [ ] 폴드6 펼침·탭 S10+ 가로·세로 ③: 표지가 잘리거나 확대되지 않고 통째로 위쪽에, 그 아래 반사가 무대색으로 자연스럽게 녹는지, 오른쪽 끝 흐려짐
- [ ] 반사 사용 안 함·배터리 절약(자동): 표지 위·아래가 무대색, 표지 아래 30%가 흐려짐
- [ ] 가로로 넓은 절반(분할 화면 등 1280×600 비슷한 창): 표지 높이에 맞춤, 오른쪽 빈 칸이 부드럽게 이어짐
- [ ] ②↔③ 미끄러짐이 매끄러운지(끊김 없음), 배치 버튼이 밝은 표지 위에서도 보이는지, ③ 왼쪽 절반 아무 데나 누르면 재생 버튼
- [ ] 접기·펴기·회전 뒤 ③ 무대색이 같은지, 곡이 바뀔 때 반사가 함께 바뀌는지

#### 2차 HI: 가사 화면 저절로 전체 화면, 표지 뒤집어 앨범 보기 (2026-11-30)

사용자 항목 H·I. 커밋 3개(각각 전체 테스트 통과, 새 테스트는 옛 코드에서 실패 확인):
- `fc3559c` 가사 화면(꽉 찬 폰·옆 패널)에서 마지막 터치 **5000ms** 뒤(접근성 "반응 시간"이 더 길면 그만큼, `getRecommendedTimeoutMillis`) 제목 줄(작은 표지·AOD·하트·…
  포함)·음질 배지·진행 막대·시간·출력 이름·재생 버튼·점·아래 막대가 420ms에 사라지고 가사가 화면 아래(제스처 막대 + 16dp 위)까지 내려옴. 아무 터치나 240ms에
  다시 보이게 하고, **그 터치는 아래 버튼을 누르지 않음**(동작 전체를 먹음). 다시 5초 뒤 숨김. 손으로 가사를 스크롤하면 `manualUntil`(마지막 스크롤 + 3초) + 1초까지 미룸,
  진행 막대 끌기·메뉴가 열려 있을 때도 미룸. TalkBack 터치 탐색 중에는 숨기지 않고, 켜지면 바로 보임(`TouchExplorationStateChangeListener`).
  다른 페이지·배치·창 바뀜·닫기는 바로 보이게 함. 표지 화면·대기열·②③·가로 폰은 그대로.
  가사 칸(`panelHost`)은 꽉 찬 배치에서 한 번 화면 아래까지 배치(대기열 스크롤은 칸 높이 그대로). 매 프레임은 가사 뷰의 보이는 범위(`LyricsView.setViewport`),
  칸의 잘라내기(`setClipBounds`), 버튼 투명도만 바뀜(다시 배치 없음). 보이는 가사 아래의 터치는 칸 밑 버튼으로 감. 지금 줄 자리(22%)는 보이는 범위 기준.
- `8da3719` Spotify 앨범 곡 불러오기(`/albums/{id}` → `/tracks` 두 가지 → 앨범 id·이름 검색)를 `Pages.loadAlbum(id, title, uri, image, fallback, AlbumCb)`로 옮김
  (같은 요청·결과·오류, `Spotify.get`/`getFirst`/`callCached` 그대로라 API 허용 목록·캐시·429 처리 유지). 앨범 화면과 플레이어 뒷면이 같이 씀. 동작 변화 없음.
- `3532301` 꽉 찬 폰·옆 패널 표지 화면에서 표지(또는 지금 가사 줄 4dp 위까지의 위쪽 전체: 색 띠·위 띠·표지·반사)를 누르면 그 영역이 카드처럼 **세로축 3D로 400ms에
  뒤집힘**. 앞면은 앞 절반 동안 돌아 사라지고(그리는 행렬), 뒷면(새 `AlbumBack` 뷰)은 뒤 절반 동안 -90도에서 0도로 들어옴. 카메라 거리는 영역 폭의 12배(`setCameraDistance`와 같은 환산).
  앞면 행렬은 보이지 않는 뷰의 `rotationY` 행렬(`getMatrix`)에서 가져와 뒷면과 똑같이 돎. 뒤에는 깊게 흐린 표지를 어둡게 깐 바탕, 영역 아래로 120dp 동안 흐려지며 이어짐
  (이음매 없음). 지금 가사 줄·제목 줄·진행 막대·재생 버튼·아래 막대는 움직이지 않음.
  뒷면: 작은 표지(누르면 돌아감, "커버로 돌아가기"), 앨범 이름(2줄)·아티스트·"연도 · 종류 · 장르"(아는 것만), 하트(Spotify만: 곡 좋아요와 같은 `/me/library?uris=`
  엔드포인트로 앨범 저장, 상태는 `/me/library/contains`), …(앨범으로·아티스트로·Spotify에서 열기), 그 아래 앨범 곡(번호·제목·길이, 다른 아티스트면 둘째 줄)과
  지금 곡 표시(대기열의 움직이는 막대 + 강조색 글자·테두리). 곡을 누르면 앨범에서 그 곡부터 재생(Spotify `setSource` + `playContext`, 기기 음악 `LocalMusic.play`)하고 바로 앞면.
  Spotify 앨범은 `Pages.loadAlbum`(UI 스레드 밖), 앨범마다 16개 캐시. 기기 음악은 앨범 묶음(`LocalMusic.tracksFor`, 디스크·트랙 순). 불러오는 중 스피너, 앨범이 없거나
  찾지 못하면 "이 곡의 앨범 정보가 없습니다", 네트워크·429 실패는 "불러오기 실패".
  돌아가기: 작은 표지·빈 곳·다시 누르기·뒤로 키는 애니메이션, 곡 바뀜·다른 페이지(넘기기 시작 포함)·창 바뀜·닫기는 즉시. 뒷면에서는 곡 목록만 위아래로 스크롤되고
  다른 끌기(페이지 넘김·닫기·아래 막대 끌기, 손을 뗀 곳의 곡 재생)는 아무 일도 없음. ②③ 표지 누르기는 그대로. TalkBack: 영역이 "앨범 보기" 노드(누르기 동작).
  새 문자열(세 언어): `np_album_none`, `np_show_album`, `np_show_cover`, `np_type_album`, `np_type_single`, `np_type_compilation`.

지시서와 다르게 한 것:
- 뒤집기 곡선: `Ui.EMPHASIZED` 대신 `Ui.ONEUI_SINE_80`. EMPHASIZED는 앞 절반(90도)이 80ms에 끝나 앞면이 거의 안 보이고 튀는 느낌이라, 90도가 약 130ms인 덜 쏠린 곡선을 씀.
- 앞면 회전에 `android.graphics.Camera`를 직접 쓰지 않고 보이지 않는 뷰의 `rotationY` 행렬을 씀(같은 계산. Robolectric에서 `Camera`는 단위 행렬이라 회전이 그려지지 않았고,
  이 방법이면 앞·뒷면 방향이 늘 같음).
- 뒤집는 영역 아래 끝 = max(지금 줄 위 − 4dp, 표지 아래). 옆 패널·393dp 폰은 표지 아래가 지금 줄 위와 같아 반사가 영역에 들어가지 않음(표지만 돎). 폴드6 접은 화면은 반사 20dp가 들어감.
- 기기 음악 앨범은 캐시하지 않음(매번 라이브러리에서 바로 읽음, 새 곡이 바로 보이게). 캐시는 Spotify 앨범만. 기기 음악은 연도를 모름(태그를 읽지 않음) → 표시 안 함.
- 하트: 앨범 저장 코드가 앱에 없어서, 곡 좋아요·아티스트 팔로우와 같은 `/me/library` 엔드포인트를 앨범 uri로 부름(새 Spotify 함수는 만들지 않음).
- 뒷면 위 여백: 상태 표시줄 + 24dp(옆 패널은 확대 버튼 때문에 52dp). 손잡이·확대 버튼은 뒷면 위에 그대로 있음.
- 숨는 컨트롤 목록에 작은 표지(가사 화면 왼쪽 위)도 넣음(제목 줄과 같이 사라져야 자연스러움). 가사 보이는 범위는 위쪽은 그대로, 아래쪽만 늘어남(지시서대로).
- 숨기기 조건 중 진행 막대 끌기·메뉴 열림은 예약할 때가 아니라 숨길 때 확인하고 다시 예약(메뉴를 닫은 뒤에도 숨겨지게).

바꾼 기존 테스트:
- `PrismUiTest.java:1558-1561, 1591` prism9530FeaturesAndRegressions(99a 긴 제목·AOD 배치 검사): 가사 화면을 여는 동안 `NowPlaying.LYRICS_HIDE_MS`를 1시간으로 두고 끝에 되돌림.
  이유: 곡이 재생 중이라 Robolectric 시계가 `idle(900)` 동안 약 6.9초 앞서 가서(측정값) 5초 숨김이 켜져 "AOD shown on the row"가 실패함(환경 차이). 단언은 그대로.
- `PrismUiTest` "(c) Tapping the album cover toggles lyrics/queue" (`:701-715`): **바꾸지 않음.** 지시서는 꽉 찬 폰이라 했지만, 그 앞에서 띄운 w690dp 창의 설정 때문에
  이 시점의 `a`는 1380×1682px·밀도 2 = 690×841dp, 즉 ② 두 칸 창(`wide=true, fullBleed=false`, 측정)이라 표지 누르기 → 가사/대기열 단언이 그대로 맞음. 꽉 찬 폰의
  뒤집기는 새 테스트가 검사. 다른 테스트의 표지 누르기(`tapCover`, `art.contains`)는 모두 ②③·가로 폰이라 바꿀 것 없음.
- 지운 단언: 없음.

새 테스트(`ScreenChangeTest`):
- `lyricsPageGoesFullScreen`(`:3680`, 폴드6 접은 화면·707dp 옆 패널, 상태 표시줄 32dp·제스처 막대 24dp): 4.4초에 보임, 6.4초에 진행 막대·재생 버튼·아래 막대·제목 INVISIBLE·`chromeK` 0,
  가사 보이는 범위 +100dp 넘게, 화면 아래까지. 재생 버튼 위를 누르면 다시 보이고 클릭은 안 됨, 다음 누르기는 클릭. 5초 뒤 다시 숨김. 손 스크롤 뒤(대기 1.5초로 줄여서) 3초에도 보임·5초에 숨김.
  터치 탐색 켜면 바로 보이고 12초 동안 안 숨김. 반응 시간 10초: 6초에 보임·10.6초에 숨김. 표지 화면은 안 숨김. 시간은 시계 기준(`idleUntil`, Robolectric 시계가 애니메이션 중 앞서 감).
  옛 코드: "folded: after 5 s without a touch seek is hidden (takes no taps) expected:<4> but was:<0>".
- `coverFlipsToTheAlbum`(`:3856`, 폴드6 접은 화면·707dp 옆 패널): 반사 부분(폴드6)이나 표지를 누르면 뒤집힘, 패널은 0. 영역 = 표지 전체를 포함하고 지금 줄 위에서 끝남.
  애니메이션 25%: 앞면 단계·뒷면 GONE·영역 왼쪽 끝 픽셀이 바뀜(앞면이 돌아감). 70%: 뒷면 VISIBLE·`rotationY` = (k−1)·180·카메라 거리 > 폭 2배. 끝: 평평, 지금 줄·제목·아티스트·
  진행 막대·재생 버튼·이전·다음·아래 막대의 `getTop`/`translationY` 그대로. 앨범 이름·아티스트·하트 없음·40곡·지금 곡 표시(막대·강조색). 옆으로 끌기는 아무 일 없음·목록은 스크롤·
  아래로 끌어도 안 닫힘. 2번째 곡 누르기 → 바로 앞면, `playingSourceUri` "lalbum:5"·이름·40곡 큐·그 곡부터. 곡 바뀜 → 애니메이션 없이 앞면. 뒤로 키(애니메이션, 플레이어는 열린 채)·작은 표지·빈 곳 →
  앞면. TalkBack "앨범 보기" 누르기 → 뒤집힘. 가사 버튼 → 바로 앞면. 접기/펴기 → 앞면. 옛 코드: `NoSuchFieldException: albumBack`(뒷면이 없음).
- `coverFlipsToASpotifyAlbum`(`:4058`, 폴드6, `/albums/alb1` 고정 응답): 요청함, "Night Drive"·"Prism Band"·"2025 · Single · synthpop"·저장됨 하트·3곡·지금 곡 표시. 다시 뒤집으면
  캐시에서 바로(두 번째 요청 없음). 못 찾는 앨범·앨범 없는 곡 → "이 곡의 앨범 정보가 없습니다". 옛 코드: "a tap on the cover no longer opens the lyrics or the queue expected:<0> but was:<2>".

스크린샷: `round2_lyrics_full`, `round2_lyrics_full_side_707`, `round2_flip_mid`, `round2_flip_local`, `round2_flip_side_707`, `round2_flip_spotify`, `round2_flip_none`.
Cider 녹화(뒤집기 중간·뒷면)와 비교: 카드처럼 원근이 있는 회전, 뒷면은 어두운 바탕에 흰 글자 머리글 + 곡 목록, 지금 가사 줄 아래는 그대로. 다른 점: 사용자 요청대로 반사까지 같이 돎.
테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 53(이전 50 + 새 3) — **80개 모두 통과, 실패 0**
(`fc3559c`·`8da3719`·`3532301` 각각 전체 실행). `assembleRelease`는 클라우드에서 확인 못 함(이전과 같은 이유).

남은 것·제안(고치지 않음):
- 원래 있던 문제: 곡이 바뀌어 아래 막대의 "재생 중" 이름이 길어지면 글자 뷰가 이전 폭으로 남아 끝이 잘림(예: "Gone Album" → "Gone Albur"). 측정은 새 폭인데 다시 배치되지 않음.
  이 커밋 전 코드에서도 같음(임시 검사로 확인). 고치려면 `syncStrip`에서 이름 뷰를 직접 다시 배치하거나 레이아웃을 강제하는 한 줄.
- `bars()` 테스트 도우미는 컨트롤을 다시 배치하지 않아(측정 캐시) 새 테스트는 `relayout()`을 따로 부름. 기존 테스트 일부는 상태 표시줄 0 배치로 검사하고 있을 수 있음.
- Robolectric 시계는 애니메이션·재생 중 `idle()`보다 크게 앞서 감(예: `idle(900)`에 6.9초). 시간에 기대는 새 기능 테스트는 시계 기준으로 써야 함.
- 가사 전체 화면에서 위쪽(상태 표시줄 + 약 120dp)은 비어 있음(보이는 범위는 아래로만 늘어남). 위까지 쓰려면 칸 위치를 옮기는 결정이 필요.
- 뒤집는 동안 앞면 카드의 가까운 쪽 끝이 영역 아래로 조금 나와 지금 줄 위를 지나감(실제 카드처럼). 실기기에서 거슬리면 영역으로 자를 수 있음.

[실기기] 2차 HI:
- [ ] 폴드6 접은 화면·펼친 화면 옆 패널 가사 화면: 5초 뒤 컨트롤이 부드럽게 사라지고 가사가 아래까지, 아무 곳이나 누르면 다시 보이고 그 누르기로 버튼이 눌리지 않는지
- [ ] 가사를 손으로 스크롤하는 동안·진행 막대 끄는 동안·메뉴가 열려 있는 동안 안 숨는지, TalkBack 켜면 늘 보이는지, 접근성 "반응 시간"을 길게 하면 그만큼 기다리는지
- [ ] 표지 누르기 → 카드 뒤집기(원근, 400ms 느낌, 끊김), 반사 부분 누르기도 뒤집히는지, 지금 줄·제목·버튼이 안 움직이는지, 영역 아래 이음매
- [ ] 뒷면: Spotify 앨범(연도·종류·장르, 저장 하트가 Spotify 라이브러리와 맞는지), 기기 음악 앨범, 지금 곡 표시, 곡 누르면 그 앨범에서 재생, 앨범 정보 없는 곡 문구
- [ ] 뒷면에서 목록 스크롤, 옆으로 끌기·아래로 끌기가 아무 일 없는지, 작은 표지·빈 곳·뒤로 키로 돌아가기, 곡이 바뀌면 바로 앞면, 접기·펴기

#### 2차 M: 아래 "재생 중" 막대를 올리면 대기열 시트로 펼쳐짐 (2026-11-30)

사용자 항목 M("맨 아래 재생중 바 올렸을때 펼쳐지도록 애니메이션"). 커밋 1개(`2c064b9`, 전체 테스트 통과, 새 테스트는 옛 코드에서 실패 확인):
- 꽉 찬 폰·옆 패널에서 아래 막대(`actionPill`과 그 줄)가 그대로 대기열 시트가 됨. 손가락을 따라 시트 위 끝이 올라오고(위 모서리 24dp, 36×5dp 손잡이는
  올라올수록 밝아짐), 막대 줄이 시트 머리줄(작은 표지·"재생 중"·이름·곡 수·+·가사·출력), 그 아래 기존 대기열(셔플·반복·계속 재생 토글,
  "현재 재생목록으로 이동", 곡 목록)이 시트 안에서 스크롤됨.
- 시트가 올라오는 동안 위 플레이어가 작은 묶음으로 바뀜(값마다 쉬는 자리와 작은 자리를 `sheetK`로 섞음): 지금 가사 줄은 맨 위(어두운 알약 안 가운데, 0.9배),
  제목·아티스트는 왼쪽 24dp·0.8배로 제목 줄 가운데, 이전·재생·다음은 0.62배(둥근 배경 포함)로 같은 줄 오른쪽(오른쪽 끝 24dp부터 44dp 간격),
  진행 막대(물결 높이 30%)와 시간은 그 아래. 점·AOD·하트·…·음질 배지·출력 이름·플레이어 손잡이(옆 패널은 확대 버튼)는 시트가 반쯤 오를 때까지 사라지고 INVISIBLE.
  표지·반사는 깊게 흐린 표지(`soft()`, 곡마다 한 번 만든 것) 85% + 옅은 어두운 막(28%)에 덮여 배경이 됨. 가사 화면 위에서 올리면 가사와 작은 표지가 사라짐.
- 수치(s = 상태 표시줄): 지금 줄 위 s+8dp(알약 40dp), 제목 줄 가운데 +74, 진행 줄 +38, 시간 가운데 = 진행 줄 +14, 시트 위 = 진행 줄 +36 = s+156dp
  (폴드6 접은 화면 s32: 188dp). 이동 거리 = 막대 위 − 시트 위(폴드6 629dp, 707dp 옆 패널 547dp).
- 놓으면 스프링(강성 380, 감쇠 0.86), 놓을 때의 속도를 이어받음: 초당 이동 거리 1.2배보다 빠르게 튕기면 그 방향, 아니면 반을 넘었는지로.
  막대(이름·작은 표지·빈 곳) 누르기, TalkBack 펼치기/접기도 같은 스프링.
- 내리기: 머리줄을 아래로 끌기, 목록이 맨 위일 때 아래로 당기기(아니면 목록 스크롤), 위 작은 묶음에서 아래로 끌기(플레이어는 안 닫힘),
  뒤로 키(시트 → 앨범 뒷면 → 플레이어 순, `NowPlaying.backStep()`). 내리면 올리기 전 페이지(표지 또는 가사)로 돌아감(`pageUnder`, `mode`는 그 페이지 값 유지).
  시트 머리줄의 가사 버튼·지금 줄은 시트를 내리며 가사 화면으로.
- 겹치지 않게: 동작 종류는 누른 곳으로 한 번 정함(머리줄·막대 / 목록 / 위 묶음). 시트가 올라와 있으면 페이지 넘김·플레이어 닫는 끌기·표지 누르기(뒤집기) 없음,
  진행 막대 끌기는 시트를 움직이지 않음, 가사 칸은 터치를 받지 않음. 시트를 올리면 가사 화면 숨김 타이머(`chromeK`)와 표지 뒤집기는 초기화.
- 매 프레임에는 이동·크기·투명도만 바뀜(다시 배치 없음). 대기열을 다시 읽어도 시트 목록만 스스로 배치(`SheetBody`). 시트 유리는 화면에 보이는 부분만
  (막대 때와 같은 크기) 그리고 이동한 자리의 배경을 샘플.
- 접기·펴기: 꽉 찬 배치끼리(폰 ↔ 옆 패널) 열린 시트 유지, 넓은 화면(③)은 오른쪽 칸에 대기열(시트 내림, `panel` 2 유지), 다시 접으면 표지 위로 시트가 열린 채.
  대기열 목록(`queueScroll`)은 꽉 찬 배치에서는 시트, 그 밖에서는 칸 안(배치가 바뀔 때 재기 전에 옮기고 다시 읽음).
- 새 문자열 `a11y_queue_handle`(세 언어). `MainActivity.onBackPressed`는 `np.backStep()`(HI의 `np.flipBack()` 대신, 그 메서드는 삭제).

지시서와 다르게 한 것:
- 시트 뷰의 배치 자리: 지시서 "시트 위에 두고 translationY = travel·(1−k)" 대신 막대 자리(닫힌 자리)에 두고 translationY = −travel·k. 그려지는 자리는 같음.
  닫힌 막대의 배치 상자를 읽는 기존 테스트(`assertBleedLayout` "the strip under the transport", `PrismUiTest` 16:10 "not clipped")가 의미를 잃지 않게.
  그래서 바뀐 `assertPanelShown`은 "translationY == 0" 대신 "막대 면 위 + translationY == sheetTop".
- `panel`은 놓을 때·누를 때 바로 목표 값(내려가는 중에는 아래 페이지). 스프링이 멈추면 칸 표시만 정리. 지시서 "onEnd(0)에서 panel = pageUnder"와 결과 같음.
- 목록 안에서 당기기는 1.5 슬롭이 아니라 1 슬롭에서 시작: `ScrollView`가 1 슬롭에서 동작을 가져가므로 같은 거리에서 먼저 잡음.
- 막대 면(`actionPill`)을 누를 수 있게 함: 빈 곳 누르기 = 올리기/내리기, 열린 시트의 빈 곳 터치가 뒤의 버튼으로 새지 않음.
- 이전·재생·다음의 누르기 애니메이션은 지금 크기 기준(`pressTransport`). `Ui.press`는 1배로 돌아가 작은 묶음에서 버튼이 커졌음.
- 지시서에 없던 것(작은 묶음이 겹치거나 읽기 어렵지 않게): 물결 높이 30%, 지금 줄의 어두운 알약(줄을 가운데로 옮기기만, 새 배치 없음), 흐린 배경 위 어두운 막 28%,
  옆 패널 확대 버튼·플레이어 손잡이 숨김, 가사 화면의 작은 표지·가사 칸 숨김, 그림이 아직 없을 때 음표 자리표시 숨김. 스프링 속도는 ±12 이동 거리/초로 제한.
- 놓을 때·올라갈 때 레이아웃이 생기지 않게: `syncModeButtons`는 넓은 화면에서 값이 바뀔 때만 배경을 바꿈(전에는 칸이 바뀔 때마다 새 배경 → 플레이어 전체 재배치),
  뒤집기 대상(`flipTarget`)과 지금 줄은 꽉 찬 배치에서 GONE 대신 INVISIBLE.

바꾼 기존 테스트(사용자 항목 M: 대기열이 그 아래 페이지 위의 시트가 됨. 줄 번호 옛 → 새):
- `ScreenChangeTest.assertPanelShown`(`:135-143` → `:139-157`): 꽉 찬 배치의 대기열(panel 2)은 "panel pane visible"·"layout mode 1" 대신 시트 검사
  (`sheetK` 1, `queueScroll`이 `sheetBody` 안에 보임, 막대 면 위 끝 = `sheetTop`). 약화가 아님: mode 1 검사를 더 센 시트 검사로 바꿈.
  다른 배치의 대기열에는 "대기열이 칸 안에 보임" 검사 추가. 가사·넓은 화면 검사는 그대로.
- `phoneBackgroundMovesOnTheLyricsAndQueuePages`(`:1786-1787` → `:1800-1804`), `swipeCoverSwitchesBetweenCoverAndLyrics`(`:2130-2131` → `:2150-2154`):
  가사 화면에서 연 대기열을 막대 이름으로 닫으면 `0`(표지) 대신 `1`(시트를 올리기 전의 가사 화면)로 돌아감. 그 뒤 가사 버튼으로 표지로 가서
  원래 다음 단언("back on the cover page: still again", 두 번째 점)은 그대로 표지 화면에서 확인.
- `bottomStripShowsWhereItPlaysFrom`(`:2030`, `:2034` → `:2048-2049`, `:2053-2054`): 위로 밀기 뒤 "시트가 끝까지 올라옴"(`sheetK` 1) 단언 추가.
- 지운 단언: 없음.

새 테스트 `queueSheetFollowsTheFinger`(`:4197`, 폴드6 접은 화면·707dp 옆 패널, 상태 표시줄 32dp·제스처 막대 24dp): 막대를 30% 끌기(손 안 뗌) → `sheetK` 0.3±0.05,
시트 위 끝 = 손가락, 제목·재생 버튼이 쉬는 자리와 작은 자리 사이, 이동마다 `content`·플레이어 `isLayoutRequested()` 거짓, 배치 상자 그대로 → 반 아래에서 빠르게
튕기고 놓기 → 열림(놓을 때도 재배치 없음), 작은 묶음 배치(제목 왼쪽 24dp·제목 줄 가운데, 이전·재생·다음 같은 높이·오른쪽 순서·작게, 제목이 이전 버튼과 안 겹침,
진행 줄 = `cSeekY`, 시간·모두 시트 위, AOD·…·점·출력 이름 숨김), 작은 재생 버튼이 탭을 받음, 진행 막대 끌기·옆으로 밀기는 시트·페이지 그대로, 머리줄 아래로 끌기 → 표지,
이름 누르기 → 스프링으로 열림(한 프레임씩 확인), 목록 10번째 줄로 스크롤 뒤 아래로 끌기 → 목록만 스크롤, 맨 위에서 당기기 → 닫힘, 위 묶음에서 아래로 끌기 → 닫힘·플레이어 열림,
가사 화면 위로 열고 닫기 → 가사 화면, 뒤로 키 → 시트 → 플레이어, TalkBack 펼치기·접기, (폴드6) 지금 가사 줄이 작은 묶음 맨 위, 시트 내림 상태에서 표지 옆으로 밀기 → 가사,
접기·펴기(폴드6: ③ 오른쪽 칸 → 다시 시트, 옆 패널: 폰 → 옆 패널 모두 열린 채), 닫는 끌기는 여전히 플레이어를 닫음.
옛 코드(`397a23e`, 문자열만 추가)에서: `NoSuchFieldException: sheetTop`(시트가 없음).

테스트 격리: 새 테스트는 앞 테스트가 남긴 `LocalMusic.mp`(Robolectric 미디어 플레이어)를 시작 때 풀어 줌. 전체 실행에서 진행 막대 끌기가 남은 플레이어에 `seekTo`를 불러
`ShadowMediaPlayer`가 NPE를 냈음(환경 차이, 앱 문제 아님). 대기열도 `LocalMusic.play` 대신 직접 채움(Robolectric은 곡을 열 수 없음).

스크린샷: `round2_sheet_mid`(30%), `round2_sheet_open`, `round2_sheet_lyric_line`, `round2_sheet_side_panel`. Cider 녹화(05b0, `cider_sheet_open`)와 비교: 위에 가사 알약,
그 아래 제목·아티스트 + 작은 이전/재생/다음 한 줄, 진행 막대·시간, 둥근 시트 + 손잡이 + 머리줄, 목록 — 배치 일치. 다른 점: G 모양(둥근 버튼 배경, 물결, 그림 강조색),
머리줄은 Siren 막대 그대로. 일부러 바뀐 기존 스크린샷: 폰·옆 패널에서 대기열을 연 것(`redesign_phone_queue_w393dp`, `12_player_queue`, `92_player_queue_9517`, `97_player_pill_glide.gif`).
테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 54(이전 53 + 새 1) — **81개 모두 통과, 실패 0**.
`assembleRelease`는 이번에도 클라우드에서 확인 못 함(오프라인 캐시에 `lint-gradle 32.5.1` 없음, 환경 차이).

남은 것·제안(고치지 않음):
- Robolectric은 Choreographer 프레임을 시계보다 촘촘히 돌리면서 프레임마다 1/30초로 계산해 스프링이 시계로 몇 ms 만에 끝남. 테스트는 한 프레임씩(`runOneTask`) 확인.
  실제 60~120fps 느낌과 유리 흐림 비용(끄는 동안 시트 유리를 프레임마다 다시 흐림)은 실기기 gfxinfo로만 확인됨.
- 끌어 올릴 때마다 대기열을 다시 읽음(기존 `setPanel(2)`과 같음). Spotify에서 `activeQueue`가 비어 있으면 끌기 시작 때 요청이 나감.
- 가사가 없는 곡은 작은 묶음 위(상태 표시줄 아래 약 48dp)가 비어 있음.
- Robolectric 소프트웨어 그리기에서는 시트가 불투명 회색(유리 대신)이라, 시트 뒤 흐린 배경은 실기기에서만 보임.

[실기기] 2차 M:
- [ ] 폴드6 접은 화면·펼친 화면 옆 패널: 막대를 위로 끌면 손가락을 따라 시트가 오르고 위 플레이어가 부드럽게 작은 묶음으로 바뀌는지(끊김 없이), 반 아래에서 빨리 튕겨도 열리는지, 천천히 놓으면 가까운 쪽으로 가는지
- [ ] 작은 묶음: 가사 알약·제목/아티스트·작은 버튼·진행 막대가 겹치지 않는지, 이전·재생·다음·진행 막대가 눌리는지, 시트 뒤·위 흐린 배경
- [ ] 머리줄 아래로 끌기·목록 맨 위에서 당기기·위 묶음에서 아래로 끌기·뒤로 키로 내려가는지, 목록 중간에서는 스크롤만 되는지, 막대 이름·빈 곳 누르기
- [ ] 가사 화면에서 열고 닫기(가사로 돌아감), 시트의 가사 버튼, 앨범 뒷면 상태에서 막대 끌기(앞면으로), 시트가 열린 채 곡 바뀜(목록 갱신)
- [ ] 열린 채 접기·펴기(폰 ↔ 옆 패널 열린 채, ③은 오른쪽 칸), TalkBack으로 막대 "펼치기/접기"
- [ ] `dumpsys gfxinfo`: 끄는 동안·스프링 동안 프레임 시간

#### 2차 JK: 재생 화면 설정(컨트롤 위치·탐색 막대), 반사 크기 (2026-11-30)

사용자 항목 J·K. 커밋 3개(각각 전체 테스트 통과, 새 테스트·검사는 옛 코드에서 실패 확인):
- `ea2da48` 설정 > 재생 > 재생 화면에 "컨트롤 위치"(아래 / 올림 / 올림, 볼륨)와 "탐색 막대"(물결 / 선)를 선택 카드로. 순서: 스위치 두 개 → 컨트롤 위치 →
  탐색 막대 → 반사 → 이퀄라이저. 새 위젯 `Widgets.ChoiceCards`(+ `ChoiceCard`): 같은 폭 카드(간격 10dp, 옆 16dp), 카드 색 둥근 카드 18dp + 가는 테두리,
  위에 코드로 그린 그림(안쪽 10dp), 아래 13sp 이름(두 줄까지), 고른 카드는 강조색 2dp 테두리·강조색 이름, `Ui.press` 0.96, TalkBack은 라디오 버튼(체크 상태, 이름이 설명).
  테두리는 `onDraw`에서 그려 강조색이 바뀌어도 따라감. 그림(`Settings.PlayerPictures`, 글자색의 투명도로 그려 밝은·어두운 테마 모두): 폰 윤곽, 위쪽 표지와 아래로 옅어지는 반사,
  제목·아티스트 막대, 진행 막대, 둥근 이전/재생/다음(고르면 강조색), 아래 막대. 올림은 묶음이 올라가고 표지가 작아져 양옆 여백(실제 배치처럼), 올림·볼륨은 재생 버튼 아래 볼륨 막대.
  탐색 막대 그림은 가까이 본 막대와 두 시간 자리(물결: 두 겹 물결 + 둥근 손잡이, 선: 평평한 선). Cider 그림·글은 쓰지 않음(문구에 Cider 없음).
  고르면 저장(`np_ctrl_pos` = `bottom`/`raised`/`raised_vol`, `seek_style` = `wave`/`line`)하고 열린 플레이어가 바로 따름(`NowPlaying.playerOptionsChanged`, 다시 열지 않음).
  - 올림: 꽉 찬 배치(폰·옆 패널)에서 재생 버튼과 그 위 모두(시간·진행 막대·제목·점·지금 줄) 72dp 위로, 아래 막대는 그대로. 표지는 `coverFit` 규칙대로(위 띠부터 줄임).
    시트의 작은 묶음 자리는 위에서부터 재므로 그대로. 가로 폰·②·③은 그대로.
  - 올림, 볼륨: 위와 같고 볼륨 막대(폭 창 − 48dp, 높이 32dp)를 재생 줄 가운데 + 52dp(막대 위 끝)에. 가사 전체 화면과 시트에서 다른 컨트롤처럼 사라짐.
  - 선: 모든 배치(폰·옆 패널·②·③ 카드)에서 평평한 선. 선은 물결의 기준선 자리(뷰 아래에서 7dp)에 그려서 배치는 두 모양이 같음(시트의 작은 묶음 포함).
- `52433c7` 반사 아래에 "위쪽 반사"(상태 표시줄 높이의 0~4배, 0.5 단위, 기본 2배, 0 = "끔": 색 띠만)와 "아래쪽 반사"(컨트롤까지 거리의 0~100%, 10% 단위, 기본 100%,
  0 = "끔": 표지 아래 거울 없음) 줄 + 슬라이더(설정의 기존 슬라이더 모양, `refl_top`·`refl_bottom`). 반사 "사용 안 함"이면 두 줄이 40%로 흐려지고 터치를 받지 않음
  (`GlassSlider`가 꺼져 있으면 터치 무시), 다른 값을 고르면 돌아옴. 슬라이더는 움직이는 대로 저장하고, 플레이어는 마지막 움직임 150ms 뒤에 크기를 다시 읽고 한 번 배치
  (`reflectionSizeChanged` → `rebuildRefl`). 그 사이에는 이전 비트맵을 그대로 그림. 반사 캐시 키가 바뀌어 한 번만 다시 만듦.
- `c9850c9` 크기에 따라 폰 표지 아래 끝이 픽셀 사이에 오면(폴드6 접은 화면 위쪽 4배: 1272.5px) 거울을 그 소수 위치부터 그려 반쯤 덮인 줄에 배경이 비쳐 밝은 가로선이 보였음
  (2차 D 보고의 "폰도 같은 반 픽셀 이음매"). ③처럼 그 줄의 위부터 그림. 사용자 항목 L(표지와 거울 사이 이음매 없음)이라 고침.

지시서와 다르게 한 것:
- `Seek`에는 `oneui` 필드가 이미 없음(2차 A에서 삭제). 이름 바꿀 것이 없고 `wave` 필드도 만들지 않음: `thin` 하나가 스위치(`syncBleedLook`이 `!seekWave()`로 정함, 테스트도 `thin`을 읽음).
- `measureWide`·`layoutWide`·`wideSlots`의 `seek2Y`는 2차 A 뒤로 스타일에 따라 달라지는 곳이 없음. 고칠 것 없음(선을 물결 기준선 자리에 그려서 같은 배치를 씀).
- 컨트롤 위치 카드의 그림 칸은 124dp(지시서 72dp). 369dp 화면에서 카드 폭이 약 93dp라 72dp 칸이면 폰 그림이 너무 작음. 탐색 막대 카드는 72dp. 위젯이 그림 높이를 받음.
- 가는 테두리 색은 `Ui.separator()` 대신 조금 더 진한 `0x26FFFFFF`/`0x1A000000`(같은 카드 색 위에서 카드가 보이게).
- 볼륨 막대 "ctrlY + 52dp"는 막대의 위 끝으로 봄(가운데로 두면 재생 버튼과 2dp만 떨어짐).
- `ctrlPos()`·`seekWave()`는 캐시 없이 배치 때마다 설정을 읽음(배치는 매 프레임이 아님).
- 아래쪽 반사는 ③에도 적용(왼쪽 절반의 표지 아래 길이 × 비율). 0이면 ③도 "사용 안 함"처럼 표지 아래 30%가 무대색으로 흐려짐(거울이 없는데 표지 끝이 딱 끊기지 않게).
- `reflect()`가 아래 거울 길이가 2px 미만이면 아무것도 만들지 않아 아래쪽 반사 "끔"에서 위쪽 띠까지 사라졌음 → 아래 거울은 길이 2px로 만들고 그리지 않음(위쪽 띠는 같이 만들어짐).
- `reflectionSizesSettings`의 플레이어 검사(크기 0·4배·아래 끔)는 영어 회차에서만(설정 검사는 세 언어 모두). 플레이어 동작은 언어와 무관.
- `reflectionBuiltOnceWhileDragging`은 시계를 손으로 10ms씩 옮기고(`ShadowSystemClock.advanceBy`) 걸음마다 창을 직접 배치·그림. Robolectric은 슬라이더 렌즈가 움직이는 동안
  프레임이 시계를 크게 앞당겨서(첫 시도: 10걸음에 650ms) `idle`을 쓸 수 없음. 첫 걸음(DOWN)도 시계를 15ms 옮겨서 "100ms 안"은 첫 변경부터 마지막 변경까지(90ms)로 잼.

바꾼 기존 테스트: 없음(`assertBleedLayout`의 물결 단언은 기본값 그대로). 지운 단언: 없음.

새 테스트(`ScreenChangeTest`):
- `playerChoiceCards`(`:4521`, 폴드6 접은 화면 영·한·일 + 707dp): 두 블록·부제목·카드 이름(세 언어), 순서(스위치 뒤·반사 앞), 기본 선택(아래·물결), 라디오 버튼 설명,
  고른 카드만 테두리 픽셀이 강조색(±10), 열린 플레이어에서 올림 → 진행 막대·재생 버튼 60dp 넘게 위로(같은 플레이어, 다시 열지 않음), 올림·볼륨 → 볼륨 막대가 재생 버튼과 아래 막대 사이,
  아래 → 제자리, 선 → `thin`, 물결 → 다시. 영어: 다시 만든 액티비티에서 볼륨 막대·선·카드 선택 유지. 707dp: 옆 패널(설정 옆)에서 선·올림, ② 선, ③ 카드(표지 눌러 컨트롤) 선, ③에서 물결로 바로.
  옛 코드(`1c4643c` + 문자열): "en: 'Controls position' in the player screen card".
- `reflectionSizesSettings`(`:4711`, 폴드6 접은 화면, 상태 표시줄 32dp·제스처 막대 24dp): 세 언어로 두 줄이 반사 아래·이퀄라이저 위, 기본 "2×"·"100%", 슬라이더, 사용 안 함 → 0.4·꺼짐·터치 무시,
  항상 → 돌아옴, "끔"·"1.5×"·"40%" 표시와 저장. 영어: 위 0 → 띠 0·표지 위 = s·전체 폭·상태 표시줄은 색 띠, 위 4배 → 띠 = min(4s, 남는 높이)(여기서 84dp > 2배)·표지 정사각·자르지 않음·여백 없음,
  표지 아래 끝 줄에 선 없음(`c9850c9`), 아래 100% → 표지 아래 파랑 반사, 아래 0 → 위쪽 띠는 남고 표지 아래 세 점이 "사용 안 함"과 ±10.
  옛 코드(`ea2da48` + 문자열): "en: 'Top reflection' in the player screen card". 이음매 검사는 `52433c7`에서 "row 1272 ff4d5f9b between ff1a48c8 and ff1b47c2"로 실패.
  아래 0에서 위쪽 띠 검사는 `reflect()`의 옛 조기 반환으로 되돌리면 "bottom 0: the top band stays (ff705564)"로 실패.
- `reflectionBuiltOnceWhileDragging`(`:4845`, 폴드6): 슬라이더 10걸음(90ms 안, 걸음마다 배치·그림) 동안 `reflBuilds`·띠 그대로, 150ms 뒤 띠 0·한 번 더 만듦, 그 뒤 더 없음.
  옛 코드: "the reflection size row is there". 기다리지 않고 바로 다시 읽게 바꾸면 "while dragging: not built again expected:<1> but was:<11>"로 실패(그래서 걸음마다 직접 배치함).

스크린샷: `round2_settings_player_en/_ko/_ja`, `round2_player_raised_vol`, `round2_settings_reflection_en/_ko/_ja`, `round2_reflection_top_4x`, `round2_reflection_bottom_off`.
Cider 그림(1437cf72)과 비교: 제목·부제목 아래 같은 폭 카드, 고른 카드 강조색 테두리 — 배치·느낌 일치. 그림·글은 Siren 것(폰 그림에 반사·둥근 버튼, 물결은 G 물결 모양).
일부러 바뀐 기존 스크린샷: 설정 > 재생(카드 두 블록과 슬라이더 두 줄이 들어감), 폰 표지 아래 끝이 소수 위치인 폰·옆 패널 스크린샷(`c9850c9`, 그 한 줄).
테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 57(이전 54 + 새 3) — **84개 모두 통과, 실패 0**
(`ea2da48`·`52433c7`·`c9850c9` 각각 `assembleDebug testDebugUnitTest` 전체 실행). `assembleRelease`는 클라우드에서 확인 못 함(오프라인 캐시에 `lint-gradle 32.5.1` 없음, 환경 차이).

남은 것·제안(고치지 않음):
- 393dp 같은 보통 폰에서 올림을 고르면 표지가 정사각 + 양옆 흐린 여백이 됨(남는 높이가 폭의 88%보다 작음, `coverFit` 규칙). 폴드6 접은 화면은 띠만 줄어듦(64 → 12dp).
- 위쪽 반사 크기는 남는 높이가 허락하는 만큼만 커짐: 393dp에서는 기본 2배도 7dp뿐이라 4배로 해도 같음(2차 BCG 보고와 같은 이유).
- 볼륨 막대는 Robolectric에서 값이 0으로 보임(오디오 없음). 실기기에서 실제 음량.
- 어두운 테마의 카드 그림은 테스트(밝은 테마)에서 보지 못함. 글자색 투명도로 그려서 같은 모양이어야 함.

[실기기] 2차 JK:
- [ ] 설정 > 재생 > 재생 화면: 카드 그림이 밝은·어두운 테마에서 잘 보이는지, 고른 카드 테두리, TalkBack이 "라디오 버튼, 선택됨"으로 읽는지
- [ ] 플레이어를 연 채(옆 패널은 설정 옆에서) 컨트롤 위치를 바꾸면 바로 올라가고 내려가는지, 올림·볼륨의 볼륨 막대 끌기(재생 위치·닫기 끌기와 겹치지 않는지)
- [ ] 탐색 막대 선: 폰·옆 패널·②·③ 카드에서 평평한 선, 끌 때 굵어지고 손잡이, 시트 작은 묶음에서 자리
- [ ] 위쪽·아래쪽 반사 슬라이더를 끄는 동안 플레이어가 끊기지 않는지(놓고 잠시 뒤 한 번 바뀜), "끔"에서 색 띠만·거울 없음, 사용 안 함이면 흐려짐
- [ ] 크기를 바꾼 뒤 표지 아래 끝에 밝은 가로선이 없는지(여러 크기)

#### 2차 E: 펼친 화면·태블릿 아래 한 줄(탭 알약 | 검색 원 | 음악 막대) (2026-11-30)

사용자 항목 E. 커밋 1개(`3b06457`, 전체 테스트 통과, 새 테스트는 옛 코드에서 실패 확인):
- 태블릿 크기 창(펼친 폴드6, 탭 S10+, 800×600 같은 작은 태블릿)에서 아래 한 줄: 탭 알약(사이드바 버튼 + 홈·탐색·보관함·설정, 폰 G 알약처럼 아이콘 + 10.5sp 글자)
  | 검색 원 | 음악 막대(왼쪽 끝 작은 표지 36dp·모서리 8dp, 제목 14.5sp·아티스트 12.5sp, 재생/일시정지, 다음, 아래 가는 진행 막대, 누르면 플레이어).
  위 머리줄에는 제목과 오른쪽 알약(소스·계정)만. 폰(접은 화면) 독은 그대로.
- 수치: 줄 높이 52dp, 간격 8dp, 가장자리 16dp. 탭 폭 = 줄 폭의 9%(56~96dp), 음악 막대가 220dp보다 좁아지면 탭을 52dp까지 줄임(`rowTabW`). 음악 막대 = 남는 폭(최대 560dp).
  묶음이 줄보다 좁으면 가운데, 아니면 왼쪽 16dp부터. 707dp: 탭 61dp·막대 318dp, 1280dp: 탭 96dp·막대 560dp(가운데), 800×600: 탭 69dp·막대 377dp.
- 검색: 탭 알약이 검색 원 위로 자라 한 칸(사이드바 버튼은 접힘), 음악 막대는 오른쪽에 그대로, 키보드가 오르면 줄 전체가 그 위로(`bottomY`). 검색 칸 폭은 같은 규칙으로 계산(0.42·440dp 상수 삭제).
- 사이드바 열림: 탭 알약·검색 원은 지금처럼 흐려지고(사이드바에 탭·검색이 있음) 음악 막대가 사이드바 오른쪽 줄 전체.
- 플레이어 옆 패널 열림: 줄은 남은 폭 안, 음악 막대는 숨김(그 폭만큼 줄이 다시 가운데로). 사이드바 자리가 없는 좁은 옆 패널(707dp, `MainActivity.roomForSidebar`와 같은 규칙) 옆에서는
  사이드바 버튼도 숨김(그 자리를 누르면 탭, 지금처럼).
- 페이지 아래 여백(`chromeHeight`): 태블릿은 제스처 막대 + 올림 + 52 + 16dp(이전에는 폰과 같은 제스처 막대 + 올림 + 137dp). 태블릿인지는 창 크기로 판단(독이 아직 배치 전이어도).
- 삭제: `Dock.lowP`, `TOP_ROW_MIN_DP`, `tabsInTopRow`, `tabletBtn`, `tabletRBtn`, `rCount`, `T_MINI_SHUF/PREV/REP/MORE/LYR/QUEUE`, `Dock.MINI_*`, `Listener.onMiniAction`,
  `MainActivity.onMiniAction`, `NowPlaying.trackMenuAt`(다른 호출 없음), 태블릿 15sp 글자 탭(`tabLabel`), `SLOT_PAD`. 머리줄의 `tabsHere/atTabs/maxTabLeft`(제목 오른쪽 끝 = 머리줄 알약 왼쪽 − 12dp).
  테스트에서 이 이름들을 리플렉션으로 쓰는 곳 없음(검색 확인).

보고(사용자 배치대로): **태블릿 음악 막대에서 셔플·이전·반복·더보기·가사·대기열 버튼과 시간 표시가 빠짐**(참고 그림처럼). 플레이어 안(시트의 셔플·반복 토글, 아래 막대의 가사,
제목 줄의 …)에 그대로 있음. 좁은 옆 패널 옆에서는 사이드바 버튼이 숨고 그 자리를 누르면 아무 사이드바도 열리지 않음(지금처럼).

지시서와 다르게 한 것:
- 음악 막대 보임 정도 `mv` = `miniShow > 0 && !miniHidden ? 1 − playerP : 0` 대신 `miniShow × (1 − playerP)`. `miniHidden`은 플레이어가 열리고 닫히는 동안 켜져 있는데,
  닫히는 플레이어가 줄어 들어갈 자리(`miniRect()`)는 그동안에도 음악 막대 자리여야 함(아니면 폭 0으로 줄어듦). 그리기·누르기만 `miniHidden`을 따름. 곡이 처음 생길 때는 줄이 부드럽게 자리를 내줌.
- 사이드바 버튼 자리(`lead`)는 `playerP > 0.5`에서 끊기지 않고, 자리가 없을 때 `1 − playerP`로 줄어듦(옆 패널이 열리는 동안 알약이 튀지 않게. 이전 `lowP`와 같은 방식). 끝 값은 같음.
  같은 이유로 탭 줄이기도 `mv`에 비례.
- 작은 음악 막대(220dp 미만): 고정 112dp 대신 남은 폭 그대로 두고 표지 + 재생만 그림. 600dp 이상 창에서는 쉬는 상태에서 생기지 않음(옆 패널이 열리는 중에만, 그때는 막대가 숨어 있음).
- 탭: 아이콘 22dp(폰 23dp), 글자 기준선 cy + 17dp(폰 18.5dp, 52dp 줄에 맞춤), 칸 안쪽 여백 5dp와 선택 알약 = 칸 폭(폰과 같음, 이전 태블릿 14dp·넓은 알약). 글자는 칸 − 6dp에 맞게 8sp까지 줄어듦.
- 새 테스트의 진행 막대 색은 `mini.bottom − 3dp` 대신 막대 가운데(`− 2.1dp`)에서 봄(420dpi에서 −3dp는 막대 위 끝 반 픽셀).

바꾼 기존 테스트(사용자 항목 E: 탭이 위 줄에서 아래 줄로 감. 줄 번호 옛 `5407bff` → 새 `3b06457`):
- `ScreenChangeTest.threeStagePlayerOnTabletWindows` `:462` "tabs moved down beside the panel" → `:463` `assertBottomRowBesidePanel`(줄이 아래 끝(`bottomY`), 검색 원 오른쪽 ≤ 패널 왼쪽,
  탭 알약 < 검색 원, 음악 막대 숨김). `:530` "tabs in the top row again" → `:531-534` "bottom row with the music bar shown again"(음악 막대 보임, 폭 > 200dp, 탭 알약과 같은 높이).
- `closingPlayerKeepsNoInset` `:1144`·`:1155`·`:1166` "... tabs in the top row" → `:1149`·`:1160`·`:1171` `assertTabsBelowWithMusicBar`(탭 알약 위 끝 > 창 높이 80%, `miniShow` > 0.5, `miniHidden` 거짓). 설명 문구도.
- `headerTitleStaysLeftOfTheTabsBesideTheSidePanel`(`:1199`) → 이름 `headerTitleStaysLeftOfTheHeaderPill`(`:1224`). `:1211` "tabs in the top row" → `:1237` "no tabs in the header's row"(탭 알약 위 끝 > 머리줄 아래 끝).
  `:1217` "title drawn"(패널 없을 때만) → `:1242` 두 경우 모두. `:1219` "title left of the tab pill" → `:1246` "title left of the header's pill"(이 페이지는 머리줄 알약이 없어 오른쪽 끝 − 16dp).
  `:1252` 새 단언 "the whole title, not cut off"(제목 폭 = 18sp 전체 이름 폭 ±4dp). 약화 없음: 옆 패널에서도 제목이 그려지는지 새로 확인.
- `bottomRowTabsHaveNoHiddenSidebarButton` `:1239` "tabs moved down beside the panel" → `:1274` `assertBottomRowBesidePanel`. 나머지(왼쪽 끝 탭 → 플레이어 그대로, 사이드바 안 열림)는 그대로.
- `PrismUiTest.screensWide` `:352` "tablet cover sits after the controls"(표지가 다섯 버튼 뒤) → `:353-355` "cover at its left end"(< 24dp), "right of the search circle, in the same row".
  `:392` "bar centred right of the sidebar"는 그대로 통과.
- `T_MINI_*`·`onMiniAction`을 쓰던 테스트: 없음. 지운 단언: 없음(모두 같은 자리의 아래 줄 검사로 바꿈).

새 테스트 `tabletBottomRowHoldsTabsSearchAndMusicBar`(`ScreenChangeTest:4981`, 707dp·1280×800·800×600, 상태 표시줄 32dp·제스처 막대 24dp): 한 줄(세 부분 높이 차 ≤ 1dp, 탭 알약 위 끝 > 높이 80%,
줄 아래 끝 = `bottomY`, 순서 탭 < 검색 < 음악 막대, 16dp 안), 검색 원 둥긂, 음악 막대 ≥ 220dp, 머리줄에 탭 없음·머리줄 알약 오른쪽 위, 음악 막대 표지 왼쪽 끝, 진행 80%에서 막대 가운데 픽셀 = 강조색(±48),
보관함 탭 누르기, 사이드바 버튼 → 사이드바(음악 막대가 오른쪽 줄 전체), 검색 원 → 검색(칸이 줄 안·자란 알약 안, 음악 막대 그대로), 키보드 300dp → 줄·칸이 그 위, 검색 닫기 → 제자리,
다음 → 대기열 다음 곡(`LocalMusic.index` 1), 재생/일시정지 → 스트리밍 곡에서 `Player.playing` 뒤집힘(두 번), 버튼은 플레이어를 열지 않음, 막대 가운데 → 옆 패널, 패널 옆: 음악 막대 숨김·줄이 패널 왼쪽 16dp 안,
닫으면 음악 막대 다시. 폰(폴드6 접은 화면): 검색 원 없음, 음악 막대가 알약 위, 알약 폭 그대로.
옛 코드(`5407bff`)에서: "707: the tab pill at the bottom (top 120.75 of 2160)".
테스트 도우미: 새 테스트는 `bars()` 뒤에 머리줄 높이도 맞춤(`fitHeaderToBars`, 기기에서 창 인셋이 하는 일). `bars()`는 그대로(다른 테스트 스크린샷 그대로).

스크린샷: `round2_bottom_bar_707`, `round2_bottom_bar_1280`, `round2_bottom_bar_800x600`, `round2_bottom_bar_search_1280`, `round2_bottom_bar_side_707`.
Cider 폴더블 홈 그림(882c1561)과 비교: 아래 한 줄 [탭 알약 | 검색 원 | 표지·제목·아티스트·일시정지·다음·가는 진행 막대] — 배치·느낌 일치. 다른 점: 알약 맨 앞 사이드바 버튼, 탭 네 개(Siren 탭),
선택 알약은 G 강조색, 아이콘은 Siren `Icons`. 일부러 바뀐 기존 스크린샷: 태블릿·펼친 화면의 홈·검색·사이드바·옆 패널 스크린샷 전부(위 줄 탭 알약이 사라지고 아래 줄로),
`fix_header_title_tabs_full/_side`(옆 패널에서도 제목이 보임).
테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 58(이전 57 + 새 1, 이름 바꾼 1 포함) — **85개 모두 통과, 실패 0**
(`assembleDebug testDebugUnitTest` 전체 실행). `assembleRelease`는 클라우드에서 확인 못 함(오프라인 캐시에 `lint-gradle 32.5.1` 없음, 환경 차이).

남은 것·제안(고치지 않음):
- 1280dp 사이드바를 연 채면 음악 막대가 약 970dp로 아주 넓음(지시서대로 줄 전체). 너무 비어 보이면 최대 폭(예: 860dp)을 둘 수 있음.
- 검색 중에는 사이드바 버튼(46dp)이 접혀 묶음이 다시 맞춰짐: 1280dp는 음악 막대가 23dp 옆으로, 707dp는 음악 막대가 46dp 넓어짐.
- Robolectric은 유리를 불투명하게 그려서, 실제 유리 위 가는 진행 막대·탭 글자 대비는 실기기에서 확인.

[실기기] 2차 E:
- [ ] 폴드6 펼친 화면·탭 S10+ 가로·세로: 아래 한 줄(탭 알약 | 검색 원 | 음악 막대)이 겹치거나 잘리지 않는지, 탭 글자(한·영·일), 위 머리줄에 탭이 없는지
- [ ] 탭 누르기·끌기(선택 알약이 따라옴), 사이드바 버튼, 검색 원 → 키보드 위로 줄이 오르는지, 검색 닫기
- [ ] 음악 막대: 재생/일시정지·다음, 빈 곳 누르기 → 옆 패널(표지가 막대의 작은 표지에서 커지고 닫으면 그 자리로), 위로 밀기, 진행 막대가 움직이는지
- [ ] 사이드바 열고 닫기(탭 알약·검색 원이 흐려지고 음악 막대가 줄 전체), 옆 패널 열고 닫기(줄이 남은 폭으로, 음악 막대 숨김), 접기·펴기(폰 알약 ↔ 아래 줄)
- [ ] 페이지 맨 아래 항목이 줄에 가리지 않는지(아래 여백이 줄어듦)

#### 2차 F: 남은 것 두 가지(사이드바를 켜고 꺼도 자리 유지, 대기열 안내 문구 여백) (2026-11-30)

사용자 항목 F. 커밋 2개(각각 `assembleDebug testDebugUnitTest` 전체 통과, 새 테스트는 옛 코드에서 실패 확인):
- `701454e` 사이드바 버튼으로 사이드바를 열고 닫을 때(`setContentInset`) `ExplorePage`만 바로, 기준 행 없이 다시 만들어 탐색 페이지가 맨 위로 가고 `stale` 표시가 지워졌으며,
  다른 페이지(앨범 목록 등)는 옛 폭에 맞춘 배치(제목 크기·2단)를 그대로 가졌음 → 옆 패널(`setPlayerInset`)과 같은 방식. 새 `reflowPagesForInsets()`: 모든 페이지와 검색 페이지(검색어 없을 때)의
  `keepAnchor()` → 앞 페이지는 그 자리에서 다시 만들고(`rebuildInPlace`, 기준 행으로) 나머지는 `stale`(보일 때 기준 행으로 다시 만듦). `setPlayerInset` 안에서 사이드바를 숨기거나
  되돌리는 동안(`insetBatch`)과 창 크기 변경 중(`resizing`)에는 `insetDirty`만 표시하고 끝에 한 번만. 그래서 옆 패널을 열어 사이드바가 숨어도 앞 페이지는 한 번만 만들어짐(전: 탐색 페이지 두 번).
  `onWindowResized`는 `keepSidebar()` 전에 `resizing`을 켬(사이드바·인셋·플레이어를 try/finally 안에), 페이지는 끝에서 한 번이고 여전히 플레이어 다음(M3 리뷰 버그 A 순서 그대로,
  `foldUnfoldWithTheSidePanelBuildsThePageForItsWidth` 통과).
  기준 행 보강(`Page.Anchor.cell`, `firstCell`, `findCell`): 707dp에서 탐색 그리드는 3열, 사이드바 옆(475dp)은 2열이라 맨 위 행을 글자로 다시 찾지 못하고 같은 순번 행(다른 앨범)으로 갔음
  → 칸이 나란한 행(글자 있는 칸 2개 이상)은 첫 칸의 글자도 기억하고, 행 글자로 못 찾으면 그 칸이 든 새 행을 맨 위로. 접기·펴기(707 ↔ 369dp, 3 ↔ 2열)에도 같이 적용됨.
  `Page.builds`(만든 횟수, 테스트용) 추가.
- `fc09779` 대기열의 "대기 중인 곡이 없어요"가 여백 0이라 시트와 ③ 오른쪽 칸의 왼쪽 끝에 붙어 있었음 → `NowPlaying.queueNote()`(14sp, 줄바꿈 가능, 좌우 24dp·위아래 10dp:
  토글·"계속 재생" 머리줄과 같은 24dp 시작). "대기 중인 곡이 없어요" 세 곳과 "불러오지 못했어요"(좌우 28 → 24dp, 위아래 8 → 10dp)에 씀. 시트(2차 M)와 ③ 칸 모두 같은 목록이라 둘 다 적용.

지시서와 다르게 한 것:
- 지시서 "첫 호출(`contentInset` −1)이면 `insetDirty`만"은 하지 않음. 세션에서 처음 사이드바를 여는 것이 바로 그 호출이라(새 테스트도 그 경우) 미루면 그때 페이지가 옛 폭으로 남음.
  대신 실제 내용 폭이 바뀔 때만(−1과 0은 같은 폭) 다시 배치. 앱 시작 때 사이드바가 기억돼 있으면 앞 페이지를 한 번 더 만듦(전에는 그때 탐색 페이지를 만들었음).
- 기준 행의 첫 칸 보강은 지시서에 없음. 지시서 테스트("Album 16이 맨 위")가 707dp에서 열 수가 바뀌어 이것 없이는 성립하지 않음(배치만 고친 상태에서
  "explore shown again beside the sidebar: the row of Album 16 (7014..7591) is the one at the top (5817)"로 실패).
- 새 테스트의 닫기 단계: 2열 → 3열이라 "Album 16의 행"([15, 16])이 더는 없음. "Album 16이 맨 위 행" 대신 "그 행의 첫 앨범(Album 15)이 맨 위 행이고 Album 16도 화면 안".
  여는 단계(3열 [16, 17, 18] → 2열 [15, 16])는 지시서대로 Album 16의 행이 맨 위.
- `insetDirty`는 `onWindowResized` 끝에서도 지움(창 크기 변경이 사이드바만 바꾸고 `setPlayerInset`을 부르지 않으면 표시가 남아, 다음 옆 패널 동작에서 쓸데없이 다시 만들어서).
- "불러오지 못했어요"는 위아래 여백도 8 → 10dp(지시서 `queueNote` 값).

바꾼 기존 테스트: 없음. 지운 단언: 없음.

새 테스트(`ScreenChangeTest`):
- `sidebarToggleKeepsEveryPagesAnchor`(`:1115`, 707×823, 앨범 30개 추가): 탐색(탭 1)을 Album 16 행(3열에서 그 행의 첫 앨범)까지, 보관함 앨범 목록을 Song 20(마지막 4px만 보이게)까지 스크롤 →
  목록 앞에서 사이드바 버튼(`onSidebar`): 목록이 새 폭으로 만들어짐(`assertBuiltForPageWidth`), Song 20이 맨 위, 탐색 `stale` → 탐색이 보이면 Album 16 행이 맨 위 →
  탐색 앞에서 닫기(`closeSidebar`): 탐색이 맨 위 행 유지, 목록 `stale` → 목록이 보이면 전체 폭·제목 크기·Song 20 →
  사이드바를 연 채 탐색 앞에서 옆 패널: 사이드바 숨음, 탐색 `builds` +1, Album 16 행이 맨 위.
  옛 코드(`701454e`의 앞 + 카운터만)에서 단언마다 확인한 실패: "sidebar opened: title size made for the page width 1246px expected:<84.0> but was:<89.25>",
  "sidebar opened: explore waits to be rebuilt", "explore shown again beside the sidebar: the row of Album 16 (7014..7591) is the one at the top (5546)",
  "sidebar closed: explore stays at its row: the row of Album 16 (5525..6106) is the one at the top (6824)", "sidebar closed: the list waits to be rebuilt",
  "side panel opened: the page in front built once expected:<6> but was:<7>". (Song 20 단언은 옛 코드도 통과: 다시 만들지 않아 행이 제자리.)
- `nothingQueuedLinesUpWithTheQueue`(`:5257`, 폴드6 접은 화면의 시트·707dp ③ 오른쪽 칸, 기기 음악·빈 대기열·상태 표시줄 32dp): 안내 문구 왼쪽 여백 = 토글 = 머리줄 = 24dp,
  오른쪽도 토글과 같음, 글자 시작 = 첫 토글 왼쪽 끝, 위아래 여백 > 0, 목록 폭 전체, 여러 줄 가능. 옛 코드(`701454e`): "w369dp: the note starts where the toggles do expected:<63> but was:<0>".

스크린샷: `round2_sidebar_toggle_list`(사이드바 옆 목록 맨 위 Song 20), `round2_sidebar_toggle_side_panel`(옆 패널 옆 탐색 맨 위 Album 15·16 행), `round2_queue_empty_w369dp`, `round2_queue_empty_707`
(안내 문구가 토글·"계속 재생"과 같은 왼쪽 선).
테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 60(이전 58 + 새 2) — **87개 모두 통과, 실패 0**
(`701454e`·`fc09779` 각각 전체 실행). `assembleRelease`(lint vital 포함) **통과**(아래 정리).

남은 것·제안(고치지 않음):
- 좁은 옆 패널(707dp)이 열린 채 사이드바 버튼을 누르면 `np.close()`(옆 패널 여백 0 → 다시 배치)와 `openSidebar`(사이드바 여백 → 다시 배치)가 따로 일어나 앞 페이지를 두 번 만듦
  (자리는 유지됨). `onSidebar`도 `insetBatch`로 묶으면 한 번.
- 열 수가 바뀌는 그리드의 기준은 맨 위 행의 첫 칸. 3열 → 2열이면 그 행의 둘째 칸부터는 다음 행으로 감(앞 칸이 화면 위로 사라지지 않게 고른 규칙).
- 탐색 그리드의 "1 songs"(단수·복수 구분 없음)는 원래 문자열(스크린샷에서 봄).

[실기기] 2차 F:
- [ ] 폴드6 펼친 화면·탭 S10+: 탐색을 아래로 내리고 앨범 목록을 연 채 사이드바 버튼으로 열고 닫기 → 앞 페이지가 같은 줄, 다른 탭으로 가도 같은 줄, 깜빡임
- [ ] 사이드바를 연 채 옆 패널 열기·닫기(사이드바가 숨었다 돌아옴)에서 같은 줄, 접기·펴기 뒤 탐색 그리드 줄
- [ ] 기기 음악에서 대기열이 빈 곡: 시트와 ③ 오른쪽 칸의 "대기 중인 곡이 없어요"가 토글과 같은 왼쪽 선

### G 스타일 단일화와 2차 배치 변경 (2차 정리: 2026-11-30 기기 피드백)

사용자 기기 피드백(갤럭시 Z 폴드6, 2026-11-30)과 그 뒤 피드백으로 한 2차 작업 전체(사용자 항목 A~M). 브랜치 `ccr-910953c9-4exz79`, 시작 `b9d07de`(72개 통과).
부분마다 자세한 내용은 위 "2차 A"~"2차 F". 참고 그림(Cider)은 배치·느낌만 썼고, 코드·아이콘·그림은 쓰지 않음(Siren `Icons`·`Glass`·`Ui`로 그림).

#### 커밋 (순서 A, BCG, D, HI, M, JK, E, F; 커밋마다 전체 테스트 통과)

| 부분 | 커밋 |
| --- | --- |
| A (G만) | `574fcff` G 폰 플레이어가 꽉 찬 배치, `0f013b1` G 스타일만, `55ebff8` G 접기(A 분기 삭제), `0acadb5` 기록 |
| BCG (옆 패널·흐림·위쪽 쌓기) | `1eed648` 옆 패널 새 배치, `7615f17` 부드러운 캐시 흐림, `fff6b14` 색 띠·위 반사·표지·깊은 아래 반사, `6305fe9` 기록 |
| D (③) | `ba60172` 반사 만들기를 한 단계로, `d0602cd` ③ 표지 통째로 + 반사로 채움, `cdad712` 기록 |
| HI (가사 전체 화면·앨범 뒷면) | `fc3559c` 가사 화면 컨트롤 숨김, `8da3719` Spotify 앨범 곡 불러오기 하나로, `3532301` 표지 뒤집어 앨범, `397a23e` 기록 |
| M (대기열 시트) | `2c064b9` "재생 중" 막대가 대기열 시트로, `1c4643c` 기록 |
| JK (재생 화면 설정·반사 크기) | `ea2da48` 컨트롤 위치·탐색 막대, `52433c7` 반사 크기, `c9850c9` 반 픽셀 이음매, `5407bff` 기록 |
| E (태블릿 아래 한 줄) | `3b06457` 탭 알약 \| 검색 원 \| 음악 막대, `47ba138` 기록 |
| F (남은 것) | `701454e` 사이드바 토글 자리 유지, `fc09779` 대기열 안내 문구 여백, 이 기록 |

#### 결정 (지시서 결정 목록)

- 순서: A, BCG, D, HI, M, JK, E, F를 이 브랜치에서 차례로. 커밋마다 전체 테스트 통과. 새 테스트는 먼저 옛 코드에서 돌려 실패를 확인하고 그 실패를 PROGRESS에 적음.
- A가 먼저지만 첫 커밋이 G 폰에 꽉 찬 배치(B의 핵심)를 줌. `fullBleed = ... && !oneui` 규칙이 남은 채 G만 남기면 꽉 찬 배치가 꺼져 테스트 약 30개가 깨짐. 설계 3의 순서(A1 먼저)는 이 이유로 택하지 않음.
- `Ui.gStyle`은 플레이어만이 아니라 앱 전체에 쓰임(색, 모서리, 메뉴, 설정 줄, 사이드바, AOD, 페이지 움직임, 폰 독). A를 지우면 기본값 A를 쓰던 사람은 앱 전체가 바뀜. 사용자는 이미 G라 플레이어 밖은 그대로.
- 저장된 `player_style=prism`은 다시 읽지 않음(이전 작업 없음). 플레이어 스타일 선택과 문자열 `player_style`, `player_style_prism`, `player_style_oneui`, `style_note`를 세 언어에서 삭제.
- "탭바 항상 펼치기"는 A 폰 독에만 효과가 있어 G에서는 아무 일도 하지 않음 → 문자열과 함께 삭제. A 전용 렌즈·AGSL 굴절 코드는 G가 쓰지 않을 때만 삭제(그래서 `shaderCompiles`도 함께 삭제).
- 새 배치에서도 G 모양 유지: 그림에서 뽑은 주황 강조색, 물결 탐색 막대(기본), HI-RES·NPU 배지, 하트 좋아요, 제목 줄의 AOD(달)·하트·… 순서. 이전/재생/다음은 둥근 배경.
- 셔플·반복은 폰·옆 패널 화면에서 빠져 대기열 시트 머리의 토글에 있음. 볼륨은 하드웨어 키("올림, 볼륨"을 고르면 볼륨 막대).
- "일시정지 시 축소"는 폰·옆 패널에는 더 적용되지 않음(표지가 줄지 않음). 가로 폰과 ②·③에는 그대로.
- 위쪽 쌓기: 상태 표시줄 자리는 표지의 흐린 색 띠, 그 아래 상태 표시줄 2배 높이 띠에 위로 비친 표지, 그 아래 선명한 정사각 표지(폴드6 접은 화면에서 상태 표시줄 3배 높이부터),
  그 아래 아래로 비친 반사(컨트롤에 닿는 곳은 훨씬 깊게 흐림). 자리가 모자라면 위 띠부터 줄임.
- 짧은 창의 표지: 폰·옆 패널 표지는 가운데로 최대 12%까지만 자름. 그보다 짧으면 통째 정사각 + 흐린 양옆 여백(16:10 표지 화면, 1280×800 태블릿의 560dp 옆 패널). 전에는 25~35% 잘렸음.
- 흐림: CPU 3회 박스 흐림(가우스에 가까움), 표지를 1/4(96~256px 폭)로 줄여서, 반사 아래로 갈수록 깊게, 띠 방지 디더. 표지·크기·설정마다 한 번 만들어 보관, 매 프레임 만들지 않음.
  Robolectric 테스트가 소프트웨어 그리기라 RenderEffect는 쓰지 않음. 블록이 보이던 오로라 배경 흐림도 같은 흐림으로 바꿈.
- ③: 표지 통째로, 자르지 않음, 왼쪽 끝·상태 표시줄 색 띠와 위 띠 아래. 왼쪽 절반의 나머지는 비친 반사가 무대색으로 녹으며 채움. 반사를 끄면 무대색.
  가로로 넓은 절반은 표지를 높이에 맞추고 빈 칸은 흐린 색으로. 무대색은 표지 전체에서 뽑아 창 모양에 따라 바뀌지 않음. ②는 그대로.
- 가사 전체 화면: 터치 없이 5000ms(접근성 반응 시간이 더 길면 그만큼) 뒤 컨트롤 숨김. 가사를 스크롤하면 미룸, TalkBack 터치 탐색 중에는 숨기지 않음. 컨트롤을 다시 부르는 누르기는 아무것도 누르지 않음.
- 폰·옆 패널에서 표지 누르기 = 앨범으로 뒤집기(400ms, 3D 카드). 도는 영역은 위쪽 전체(색 띠·표지·반사), 지금 가사 줄 바로 위까지. 가사는 넘기기·점·지금 줄·아래 막대 가사 버튼으로. ②③ 누르기는 그대로.
- 앨범 뒷면: 작은 표지, 앨범, 아티스트, 연도·종류·장르(아는 것만), 하트·…, 곡 목록과 지금 곡 표시. 곡을 누르면 앨범 문맥으로 재생. Spotify는 기존 앨범 불러오기(API 허용 목록·요청 제한 그대로),
  기기 음악은 앨범 묶음. 앨범마다 캐시(16개).
- 대기열 시트: "재생 중" 막대 자체가 시트로 자람. 막대 줄이 시트 머리줄이 되고, 기존 대기열 머리(셔플·반복·계속 재생 토글, "현재 재생목록으로 이동")는 목록 안에서 스크롤.
  위 플레이어는 작은 묶음으로 바뀜(맨 위 가사 알약, 제목과 작은 이전/재생/다음 한 줄, 그 아래 진행 막대). 스프링 강성 380, 감쇠 0.86. 빠르게 위로 튕기면(초당 시트 이동 거리의 1.2배 넘게)
  또는 반을 넘으면 열림. 뒤로 키는 플레이어보다 시트를 먼저 닫음. 열린 시트는 접기·펴기에도 열린 채.
- 재생 > 재생 화면의 새 설정: "컨트롤 위치"(아래 기본 / 올림 = 72dp 위 / 올림, 볼륨 = 재생 버튼 아래 볼륨 막대)와 "탐색 막대"(물결 기본 / 선, ②·③ 포함 모든 배치).
  둘 다 코드로 그린 그림의 선택 카드, 고른 카드는 강조색 테두리.
- 반사 아래 반사 크기: "위쪽 반사" 상태 표시줄 높이의 0~4배, 0.5 단위(기본 2배, 0 = 색 띠만), "아래쪽 반사" 컨트롤까지 거리의 0~100%, 10% 단위(기본 100%). 반사 "사용 안 함"이면 둘 다 흐림.
  마지막 슬라이더 움직임 150ms 뒤 반사를 한 번 다시 만듦.
- 태블릿 아래 한 줄: 탭 알약(사이드바 버튼 + 아이콘·글자 탭 4개) | 검색 원 | 음악 막대(표지, 제목, 아티스트, 재생/일시정지, 다음, 가는 진행 막대). 머리줄은 제목과 Spotify·계정 알약만.
  사이드바가 열리면 알약·원은 지금처럼 흐려지고(사이드바에 탭·검색이 있음) 음악 막대가 줄 전체. 옆 패널이 열리면 줄은 남은 폭, 음악 막대 숨김. 좁은 옆 패널 옆에는 사이드바 자리가 없어 그 버튼도 숨김.
- 태블릿 음악 막대에서 셔플·이전·반복·더보기·가사·대기열·시간 표시가 빠짐(`onMiniAction` 코드 삭제). 모두 플레이어 안에 있음.
- 남은 것: 사이드바를 켜고 꺼도 옆 패널처럼 모든 페이지의 스크롤 자리 유지. "대기 중인 곡이 없어요"는 대기열의 24dp 여백, "불러오지 못했어요"는 28 → 24dp.
- 테스트 화면 크기: 폴드6 접은 화면 = 기존 FOLDED `w369dp-h905dp-420dpi`(지시서의 904×2316px은 실제 폴드6 표지 화면과 맞지 않아 기존 값 유지). 펼친 화면 = `w707dp-h823dp-420dpi`(옆 패널 360dp),
  태블릿 = `w1280dp-h800dp-xhdpi`와 `w1280dp-h600dp`, `w800dp-h600dp`. 테스트의 상태 표시줄 32dp, 제스처 막대 24dp.
- 세 설계 판단: 최소 변경 설계는 NowPlaying 기존 코드를 가장 잘 다시 씀. 테스트 먼저 설계는 커밋 순서와 테스트 변경 목록이 가장 정확(숨은 컨트롤에서 그냥 통과할 테스트 포함).
  배치 설계는 표지 맞춤 수치, 동작 영역, "대기열 보임"을 같은 칸 상태로 둔 것을 줌. 그 설계의 ③ 가로 반사, ③ 정사각 표지만, 가사 4초 지연은 택하지 않음.
- 메모리에는 이 작업과 관련된 내용이 없었음(색인 비어 있음).

#### 바꾸거나 지운 기존 테스트 단언 (A~F)

줄 번호는 그 부분의 옛 커밋 → 새 커밋 기준(뒤 부분에서 줄이 밀림). 지운 테스트는 `PrismUiTest.shaderCompiles` 하나, 지운 단언은 모두 A(사용자가 지운 A 스타일의 모양).

A (`b9d07de` → `0acadb5`; 이유: 사용자가 A 스타일을 지우고 G 폰을 새 배치로 정함. A여서 돌던 테스트는 G로 같은 동작을 단언):
- 지움 `PrismUiTest.java:122-146` `shaderCompiles`: A 전용 AGSL 굴절 셰이더를 지움(G는 쓰지 않음).
- 지움 `PrismUiTest.java:1009-1024` "A-style Liquid Glass pill visible"·"A-style wide pill has width"와 `78_player_a_style_badge`: A 모양.
- 바꿈 `PrismUiTest.java:1040-1046` → `:996-997` 16:10 "A-style 4-btn pill visible/wide"·"A-style bottom active button not clipped"(셔플) → "strip shown and as wide as the window":
  A 4버튼 알약이 없어지고 `actionPill`은 폰 아래 막대, 셔플은 폰 화면에서 빠짐. `:1052` → `:1003` 문구만("A-style" 뺌).
- 바꿈 `PrismUiTest.java:1063-1067` → `:1012-1019` "G-style bottom active circle not clipped"(셔플) → 이전·재생·다음·AOD·하트·…가 보이고 잘리지 않음: G 폰도 꽉 찬 배치, 셔플이 화면에 없음.
- 바꿈 `PrismUiTest.java:1323-1325` → `:1272-1288` G 배지·칩 자리(배지가 두 시간 사이, 칩이 AOD 왼쪽) → 배지·시간·칩·AOD·하트·…가 서로 겹치지 않음: 새 배치에서 자리가 바뀜.
- 스타일 설정 줄(`Ui.gStyle = ...`, `player_style`) 삭제 `PrismUiTest.java:607`, `:1057`, `:1084`, `:1303`, `:1365`, `:1461`, `:1581`(단언 아님). `:1577-1583` 99a에 AOD 단언 추가.
- 바꿈 `ScreenChangeTest.java:256` → `:256-260` foldUnfoldKeepsStackScrollAndPlayer "output named": 가로로 칸이 열리면 G 출력 칩이 비켜서 칩 글자로 확인.
- 지움 `ScreenChangeTest.java:383-392` `shotOneUi`, `:480`·`:497` `_oneui` 스크린샷: 스타일이 하나.
- 바꿈 `ScreenChangeTest.java:714` → `:706` tabHighlightFollowsTheTabWhileTheDockIsFolded "folded" → "the G dock does not fold", 지움 `:725` "the selection sits on the folded pill": G 독은 접히지 않음.
- 바꿈 `ScreenChangeTest.java:814-822` → `:804-810` assertLandscapeFits: 스타일 분기 → G 목록 고정.
- 지움 `ScreenChangeTest.java:899-910` landscapePhonePlayerFitsTheWindow의 One UI 두 번째 회차: 첫 회차가 이제 G.
- 바꿈 `ScreenChangeTest.java:929` → `:905-909` assertBuiltForPageWidth: G 최상위 제목 모양(양옆 24dp)은 34sp 상한.
- 바꿈 `ScreenChangeTest.java:1106-1108` → `:1086` hiddenSongInfoTakesNoTapsFromLikeAndMore 스타일 반복 → G만.
- 바꿈 `ScreenChangeTest.java:1704-1705` → `:1679-1686` pausedPhoneCoverStaysEdgeToEdge "One UI: still shrinks when paused" → "G phone: edge to edge when paused" + 각진 아래 모서리.
- 바꿈 `ScreenChangeTest.java:1723-1742` → `:1703-1716` phoneOutputNameIsAPlainLabel: 스타일 반복 → G, "One UI phone: the pill is kept" → G도 글자만.
- 바꿈 `ScreenChangeTest.java:1832-1846` → `:1805-1817` assertBleedLayout "has no round background"·"nothing drawn behind" → "has a round background"·"round background drawn behind"(G 둥근 배경),
  지움 "a large glyph"(A의 배경 없는 큰 글리프). `:1851` → `:1822` "a star for like" → "a heart for like". `:1869-1873` → `:1841-1845` 좋아요·… → AOD·하트·…와 그 순서.
  `:1877` → `:1849` "a thin progress bar" → "the G wave progress bar".
- 바꿈 `ScreenChangeTest.java:2701-2723` → `:2673-2693` infoStageCompactCardShowsControlsWhenTapped, `:2851-2872` → `:2820-2838` infoStageCompactCardHoldsTheQualityBadge: 스타일 반복 → G만
  (G 회차의 단언 그대로), 스크린샷 이름 `_g`.
- 바꿈 `ScreenChangeTest.java:2956-2961` → `:2922-2935` otherStylesAndLayoutsKeepTheirPlayer One UI 폰 블록 → 반대로(G 폰 꽉 찬 배치, 표지 위 끝, 셔플·대기열 없음, 반사 만듦, 제목 줄 AOD·하트·…).
  지움 `:2963-2978` 가사 화면에서 스타일 바꾸기 블록: 스타일 전환이 없음.
- 바꿈 `SirenForkTest.java:274` 화면 설정 페이지 확인 문자열 `player_style` → `set_theme`: 문자열 삭제.

BCG (`0acadb5` → `fff6b14`; 사용자 항목 C·G):
- `ScreenChangeTest.java:553` foldUnfoldKeepsPlayerStage `queueBtn.performClick()` → `fromName.performClick()`(옆 패널에서 대기열 버튼이 GONE, 그대로면 아무 일 없이 지나감).
- `:1617` reflectionIsBuiltOnceAndDrawnBelowTheCover "side panel: moving background" → "background held still on the cover page"(옆 패널도 새 배치).
- `:3002-3006` otherStylesAndLayoutsKeepTheirPlayer 옆 패널: "not the full-bleed layout" → full-bleed, "shuffle and queue in the pill" → 아래 막대 추가·가사·출력 보임, 셔플·대기열 없음.
- `:1807-1818, 1868-1870` assertBleedLayout "slot from the top left corner"·"cover drawn from the very top" → 색 띠 높이 = s, 표지 위 = s + 띠, 여백이면 정사각·가운데, 아니면 폭 전체·12% 이하 자르기.
- `:1911-1919` phonePlayerCoverFillsTheTop: 폴드6 회차와 "표지 위 = 3s" 추가. `:1328` nonSquareCoverIsCentreCropped → nonSquareCoverFitsWithoutHeavyCrop(폰 블록 추가).
- `:1653, 1660` reflectionReachesTheTitleRow "drawn down to the progress bar" → "drawn down behind the transport", "gone by the transport ≤ 0.02" → "all but gone ≤ 0.06"(반사가 컨트롤 뒤로 깊게 흐려져 사라짐).

D (`ba60172` → `d0602cd`; 사용자 항목 D):
- nonSquareCoverFitsWithoutHeavyCrop ③ `:1362` → `:1366-1368` "the slot is not square" → "the picture's shape, never cropped"(+ 4:3 다음 곡 검사).
- infoStageCoverAndColourBackground `:2610-2611` → `:2627-2631` "fills the left half top to bottom" → "the whole cover at the top of the left half", `:2619`·`:2621`·`:2641` → `:2641`·`:2643`·`:2662`
  H/2 → 표지 가운데 높이, `:2646` → `:2667` 가장자리 점을 표지 위·아래 끝으로.
- stageColourFollowsTheCropAfterAWindowChange `:2673-2694` → stageColourComesFromTheWholeCover `:2710-2739`(무대색이 표지 전체에서, 창이 바뀌어도 같은 색).

HI (`fc3559c`; 사용자 항목 H): `PrismUiTest.java:1558-1561, 1591` prism9530FeaturesAndRegressions에서 가사 화면을 여는 동안 `NowPlaying.LYRICS_HIDE_MS` 1시간(Robolectric 시계가 앞서 가 5초 숨김이 켜짐, 환경 차이). 단언 그대로.

M (`397a23e` → `2c064b9`; 사용자 항목 M):
- assertPanelShown `:135-143` → `:139-157` 꽉 찬 배치의 대기열 = 시트 검사(`sheetK` 1, 목록이 시트 안, 막대 면 위 끝 = `sheetTop`). mode 1 검사를 더 센 검사로 바꿈.
- phoneBackgroundMovesOnTheLyricsAndQueuePages `:1786-1787` → `:1800-1804`, swipeCoverSwitchesBetweenCoverAndLyrics `:2130-2131` → `:2150-2154`: 가사 화면에서 연 시트를 닫으면 0 대신 1(올리기 전 페이지).
- bottomStripShowsWhereItPlaysFrom `:2030`·`:2034` → `:2048-2049`·`:2053-2054`: "시트가 끝까지 올라옴" 추가.

JK: 바꾼 것 없음.

E (`5407bff` → `3b06457`; 사용자 항목 E: 탭 알약이 위 줄에서 아래 줄로. **위 줄 탭 알약을 단언하던 태블릿 테스트**):
- threeStagePlayerOnTabletWindows `:462` → `:463` "tabs moved down beside the panel" → `assertBottomRowBesidePanel`, `:530` → `:531-534` "tabs in the top row again" → "bottom row with the music bar shown again".
- closingPlayerKeepsNoInset `:1144`·`:1155`·`:1166` → `:1149`·`:1160`·`:1171` "... tabs in the top row" → `assertTabsBelowWithMusicBar`.
- headerTitleStaysLeftOfTheTabsBesideTheSidePanel(`:1199`) → headerTitleStaysLeftOfTheHeaderPill(`:1224`): `:1211` → `:1237` "tabs in the top row" → "no tabs in the header's row",
  `:1217` → `:1242` 제목이 두 경우 모두 그려짐, `:1219` → `:1246` "title left of the tab pill" → "title left of the header's pill", `:1252` "the whole title, not cut off" 추가.
- bottomRowTabsHaveNoHiddenSidebarButton `:1239` → `:1274` → `assertBottomRowBesidePanel`.
- `PrismUiTest.screensWide` `:352` → `:353-355` "tablet cover sits after the controls" → "cover at its left end", "right of the search circle, in the same row".

F: 바꾼 것 없음(새 테스트와 도우미만).

#### 새 테스트와 옛 코드에서의 실패 (16개, 모두 `ScreenChangeTest`)

| 부분 | 테스트 | 옛 코드 실패 |
| --- | --- | --- |
| A | `storedPrismStyleIsIgnored` | "en: G style app-wide" |
| BCG | `sidePanelUsesTheNewLayout` | "707: the side panel uses the new layout" |
| BCG | `reflectionIsSmooth` | 이웃 차 7/255(한도 6), 2차 차분 9(한도 4) |
| BCG | `gPhoneHasTheNewLayoutAndGLook` | "w369dp: the status-bar area is a blurred wash (largest step 126)" |
| BCG | `topStackOrder` | "the cover at 3x the status bar expected 252 but was 0" |
| D | `infoStageShowsTheWholeCover` | "707: the whole cover, square like the picture ... expected 1.0 but was 0.429" |
| HI | `lyricsPageGoesFullScreen` | "folded: after 5 s without a touch seek is hidden (takes no taps) expected:<4> but was:<0>" |
| HI | `coverFlipsToTheAlbum` | `NoSuchFieldException: albumBack` |
| HI | `coverFlipsToASpotifyAlbum` | "a tap on the cover no longer opens the lyrics or the queue expected:<0> but was:<2>" |
| M | `queueSheetFollowsTheFinger` | `NoSuchFieldException: sheetTop` |
| JK | `playerChoiceCards` | "en: 'Controls position' in the player screen card" |
| JK | `reflectionSizesSettings` | "en: 'Top reflection' in the player screen card" |
| JK | `reflectionBuiltOnceWhileDragging` | "the reflection size row is there" |
| E | `tabletBottomRowHoldsTabsSearchAndMusicBar` | "707: the tab pill at the bottom (top 120.75 of 2160)" |
| F | `sidebarToggleKeepsEveryPagesAnchor` | "sidebar opened: title size made for the page width 1246px expected:<84.0> but was:<89.25>" 외 5개 |
| F | `nothingQueuedLinesUpWithTheQueue` | "w369dp: the note starts where the toggles do expected:<63> but was:<0>" |

#### 스크린샷 (`app/build/outputs/ui-screens/round2_*`, 47개)

- A: `round2_g_phone_bleed`, `round2_g_phone_stored_prism`, `round2_settings_appearance_en/_ko/_ja`
- BCG: `round2_side_panel_707/_1280`, `round2_blur_mirror`, `round2_g_phone_w369dp/_w393dp/_w412dp`, `round2_top_stack_always/_never`, `round2_phone_gutters_w412dp`
- D: `round2_stage3_707_always`, `round2_stage3_707_never`, `round2_stage3_1280_always`, `round2_stage3_1280x600_always`
- HI: `round2_lyrics_full`, `round2_lyrics_full_side_707`, `round2_flip_mid`, `round2_flip_local`, `round2_flip_side_707`, `round2_flip_spotify`, `round2_flip_none`
- M: `round2_sheet_mid`, `round2_sheet_open`, `round2_sheet_lyric_line`, `round2_sheet_side_panel`
- JK: `round2_settings_player_en/_ko/_ja`, `round2_player_raised_vol`, `round2_settings_reflection_en/_ko/_ja`, `round2_reflection_top_4x`, `round2_reflection_bottom_off`
- E: `round2_bottom_bar_707`, `round2_bottom_bar_1280`, `round2_bottom_bar_800x600`, `round2_bottom_bar_search_1280`, `round2_bottom_bar_side_707`
- F: `round2_sidebar_toggle_list`, `round2_sidebar_toggle_side_panel`, `round2_queue_empty_w369dp`, `round2_queue_empty_707`

#### 결과

- 테스트(`fc09779`, `assembleDebug testDebugUnitTest` 전체): `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 9, `ScreenClassTest` 1, `ScreenChangeTest` 60 — **87개 모두 통과, 실패 0**
  (환경 차이 0 / 원본에도 있던 실패 0 / 2차 변경 0). 시작 72개 − `shaderCompiles` 1 + 새 16 = 87.
- `assembleRelease`(lint vital 포함): **통과**(`app-release.apk`). A~E에서는 오프라인 캐시에 `lint-gradle 32.5.1`이 없어 확인하지 못했음(환경 차이). 이번에 컨테이너 전용 중계기(`mirror.py`)를 켜고
  받아서 돌림. 이제 이 컨테이너의 Gradle 캐시에 있음.

#### [실기기] 2차 전체 체크리스트 (폴드6 접은·펼친 화면, 탭 S10+)

부분마다 체크리스트는 위 "2차 A"~"2차 F"에 있음. 꼭 볼 것:
- [ ] 폴드6 접은 화면 G 폰 플레이어 위쪽 쌓기(흐린 색 띠 → 위로 비친 띠 → 표지 → 아래 반사)와 흐림이 부드러운지(블록 없음, 표지 아래 이음매 없음)
- [ ] 16:10 표지 화면(폴드 계열 412×659dp)과 탭 S10+ 560dp 옆 패널의 정사각 표지 + 흐린 양옆 여백
- [ ] 표지 뒤집기 느낌(원근·카메라 거리, 400ms), 반사 부분까지 같이 도는지
- [ ] 대기열 시트 끌기·튕기기가 120Hz에서 손가락을 따라오는지(`dumpsys gfxinfo` 프레임 시간)
- [ ] TalkBack을 켠 채 가사 화면이 저절로 숨지 않는지
- [ ] 707dp 아래 한 줄(탭 알약 | 검색 원 | 음악 막대)을 옆 패널 있을 때·없을 때, 키보드(IME)가 오를 때
- [ ] 탭 S10+ 가로(빈 칸 채움)·세로 ③
- [ ] 표지 하나당 흐림 만드는 시간(예상 2~5ms; 곡 바꿀 때 끊김이 없는지)
- [ ] Spotify 앨범 뒷면이 요청 제한(429) 중에도 "불러오기 실패"로 끝나고 다시 열면 캐시에서 바로 오는지
- [ ] 사이드바 켜고 끄기·옆 패널 열고 닫기에서 모든 페이지가 같은 줄(2차 F)

#### 2차 리뷰 수정: 시각·스타일·상태·성능 (2026-11-30)

리뷰어가 확인한 2차 지적(`review2/confirmed.json`) 중 테스트 렌즈가 아닌 15개. 커밋 16개(지적마다 하나, 그리고 2번을 고치다 찾은 터치 문제 하나), 모두 `M3:`.
새 테스트는 먼저 옛 코드에서 돌려 실패를 확인함(아래). 끝에 `assembleDebug testDebugUnitTest` 전체 실행.

| 지적 | 커밋 | 고친 것 |
| --- | --- | --- |
| 13 상태(높음) 천천히 반쯤 올린 시트가 멈춤 | `2a7c50e` | 막대에서 올리다 반 아래에서 천천히 놓으면 `panel`이 그대로라 `setPanel`이 아무것도 안 했음 → 시트만 스프링으로 내림(내려가던 시트를 잡았다 놓아도). 가사 화면에서 가사를 다시 읽지 않음 |
| 4 시각 "재생 중" 이름 잘림 | `994d7dd` | 글자 뷰(match_parent)가 setText에 옛 폭으로만 다시 배치되고 재측정을 요청하지 않음 → 이름이 바뀌면 이름·곡 수 뷰에 `requestLayout` |
| 11 스타일 선택 카드 높이 | `ff8b767` | 카드가 내용 높이 → 줄 높이(MATCH_PARENT, 가장 높은 카드에 맞춤). 영어 "Raised, volume" 두 줄에서도 같은 높이 |
| 10 스타일 글래스 설명 | `d88391a` | "굴절·렌즈 효과는 Android 13 이상" → 세 언어 모두 지금 동작(탭바·머리줄·메뉴 뒤를 흐리게, 끄면 단순한 반투명 채우기) |
| 1 시각 ③ 반사 끄면 표지 아래 30% 흐려짐 | `766c4f3` | 그 흐려짐 삭제: 사용 안 함·자동 꺼짐·아래쪽 반사 0에서도 표지 통째로, 그 아래 무대색(오른쪽 끝 흐려짐은 그대로) |
| 0 시각 가사 전체 화면 위쪽 빈 띠 | `65fd54e` | 가사 칸을 손잡이 아래(옆 패널은 확대 버튼 아래)부터 배치하고, 보이는 범위의 위·아래를 모두 `chromeK`로 바꿈: 숨으면 손잡이 아래~화면 아래, 보이면 제목 줄~진행 막대 사이. 보이는 가사 위의 터치는 제목 줄로 |
| (2번 중 발견) | `5b0715b` | 옆 패널 옆에서 시작한 터치는 DOWN만 거절하고 그 뒤 MOVE(테스트 도우미가 보냄)를 이전 동작의 시작점으로 받아 페이지를 넘겼음 → 옆에서 시작한 동작 전체를 받지 않음. 기존 `sidePanelUsesTheNewLayout`의 "옆 끌기" 검사가 끌기 거리 덕에 우연히 통과하고 있었음 |
| 2 시각 위 반사 띠가 7~11dp | `fe564b6` | `coverFit` 규칙 변경(아래 "결정") |
| 7 시각 여백 있을 때 색 띠와 배경 사이 가로 선 | `f633904` | 여백 배경을 상태 표시줄 맨 위부터 그려 색 띠까지 한 그림(따로 그리던 색 띠는 여백이 있으면 안 그림) |
| 8 성능 여백 배경이 곡 바뀔 때 튐 | `783a8b5` | 이전 곡 여백 배경(`prevGutterBmp`)을 남겨 새 것이 그 위로 나타남 |
| 5 시각 ③ 옆 빈 칸 세로 이음매 | `9c8325f` | 빈 칸을 빈 칸 픽셀당 한 열, 그려지는 높이당 한 줄로, 표지의 마지막 열 그대로에서 시작해 3.5dp 안에 가볍게, 그 뒤로 깊게 흐림 |
| 3 시각 시트 모핑 중 점·AOD·… | `ab6f570` | AOD·하트·…·음질 배지·점은 제목 줄과 함께 오르며 사라짐(가사 화면의 점은 진행 막대와 함께), 출력 이름은 시간 줄과 함께 오르고 재생 버튼이 닿기 전에 사라짐 |
| 14 상태 짧은 표지 화면 앨범 뒷면이 가사 줄 아래로 | `dffefbc` | 뒷면의 곡 목록 스크롤 영역이 지금 가사 줄 4dp 위에서 끝남(`AlbumBack.setBottomInset`). 영역·뒤집기·줄은 그대로, 줄 누르기는 가사 |
| 9 성능 태블릿 음악 막대 진행선이 안 움직임 | `2a1e1cf` | 진행선을 독 위의 작은 뷰로(`Dock.ProgressLine`): 재생 중에 진행 1픽셀쯤마다(50ms~1s) 스스로 다시 그림, 독과 그 유리 흐림은 다시 그리지 않음. 일시정지·숨김·분리되면 멈춤 |
| 12 스타일 A 전용 죽은 코드 | `cc7dda8` | 독 접기 장치(`setCollapsed`는 테스트가 불러서 빈 메서드, `isCollapsed`는 거짓), 스크롤 접기 누적, 헤더 `setPillHidden`·`drawGlyphs`, `Glass.Surface`의 굴절 전용 필드 15개와 할당 50곳, `Ui.Overshoot`, 쓰기만 하던 `touchX/Y`·`pulseX` 삭제. 동작 변화 없음 |
| 6 성능 흐림 만들기가 onDraw 안에서 | `54cf532` | 반사·색 띠·③ 반사를 배경 스레드 하나("siren-blur", 낮은 우선순위)에서 만듦(아래 "결정") |

결정:
- **위 반사 띠(지적 2)**: 원하는 띠 = 위쪽 반사 × s. 기본 2배까지는 표지가 창 폭을 지키며 가운데 12%까지 잘려 띠에 자리를 줌(그래도 모자라면 띠가 남는 만큼, 12%로도 안 되면
  띠 0 + 정사각 + 여백, 전과 같음). 2배보다 크게 고르면 띠는 고른 크기 그대로, 표지가 물러남(12%까지 자르고, 그다음 더 작은 정사각 + 여백, 폭의 60% 아래로는 안 줄임).
  여백이 있을 때의 띠는 양옆이 녹음. 띠 높이는 정수 픽셀(반 픽셀 줄에 밝은 선이 보였음).
  결과(s 32dp): 393×852 띠 7 → 54dp(기본), 3배 96·4배 128dp(정사각 304·272dp + 여백). 옆 패널 360×823 띠 11 → 54dp. 폴드6 접은 화면 기본 64dp 그대로, 4배 84 → 128dp(12% 자름).
  이전 지시서 규칙 "자리가 모자라면 위 띠부터 줄임"을 바꿈.
- **흐림 스레드(지적 6)**: `reflect()`·`washes()`·`stageMirror()`는 만들기를 요청만 하고 준비될 때까지 이전 비트맵(이전 곡 것, 또는 이전 크기 것을 새 칸에 늘여)을 그림. 같은 표지·칸 요청은 한 번,
  더 새 요청이 오면 늦게 끝난 옛 결과는 버림. 곡이 바뀌면 크로스페이드를 새 반사·색 띠가 준비될 때까지 멈춤(옛 표지가 그대로 보임, 최대 180ms), 준비되면 표지·색 띠·띠·반사가 함께 바뀜.
  흐림 계산 자체(Blur, 캐시 키)는 그대로. 단위 테스트는 요청한 바로 다음 프레임을 보므로 그 자리에서 만듦(시스템 속성 `siren.inlineBlur`, `app/build.gradle.kts`의 테스트 설정). 새 테스트는 이를 끄고 스레드 경로를 검사.
  남은 것: 표지 아래 반사와 색 띠가 같은 깊은 흐림을 두 번 계산함(배경이라 끊김은 없음), 시트 배경의 `soft()`(96px)는 그대로 그리기 중(1~2ms).
- 가사 전체 화면(지적 0): 2차 HI의 "보이는 범위 위쪽은 그대로"를 바꿈(사용자 항목 H "가사가 화면 전체").
- 시트 모핑(지적 3): 출력 이름이 사라지는 시점 = 재생 버튼 위 끝이 이름 아래 끝에 닿는 시트 값의 80%(배치에서 계산, 최대 0.5).
- 옆 패널 옆 터치(`5b0715b`): 실제 기기에서는 DOWN을 거절하면 MOVE가 오지 않지만, 동작 전체를 거절하는 편이 맞고 테스트 도우미와도 맞음.

바꾼 기존 테스트 단언(삭제 없음):
- `ScreenChangeTest.java:4935-4938` → `:4937-4941` reflectionSizesSettings "top 4x: as tall as the room lets it be"(min(4s, 남는 높이))·"never cropped"(정사각) →
  "the whole band asked for"(4s)·"the whole width, cropped by 12% at most". 이유: 지적 2가 바로 이 동작(위쪽 반사를 키워도 바뀌지 않음)을 문제로 확인함.
- `ScreenChangeTest.java:768` → `:768-770` assertLyricsNoticeFits "continues on the next line (ink down to y > 52dp)"를 보이는 범위 위 끝에서 잼(꽉 찬 배치의 가사 칸이 이제 손잡이 아래에서 시작).
  같은 52dp 검사, 약화 아님.

새 테스트 15개와 옛 코드에서의 실패(`ScreenChangeTest`, 하나는 `SirenForkTest`):
- `slowPartWaySheetDragSettlesDown`: "cover page: let go under half way, slowly: back down expected:<0.0> but was:<0.3>"
- `playingFromNameFollowsASongChange`(폴드6·707 옆 패널): "folded: laid out at its new width (74 for 232.0)"
- `choiceCardsShareOneHeight`(영·한·일): "en: card 0 fills its row expected:<438> but was:<398>"
- `SirenForkTest.glassNoteDescribesTheFrostedGlass`(세 언어): "en: the glass note has no 'Refraction'"
- `infoStageCoverStaysWholeWithoutReflection`(707, 사용 안 함·아래쪽 반사 0): "Never: the cover at 947 drawn whole (ffc7c1cb vs ffd4d4d8)"
- `fullScreenLyricsReachTheTop`(폴드6·707 옆 패널): "folded: the lyrics reach up to under the grabber (404.0, want <= 147.0; was 404.0)"
- `dragBesideTheSidePanelStaysThePages`: "move 12: the player does not take it"
- `topReflectionBandHasRoom`(폴드6·393·707 옆 패널, 1~4배): "folded 3.0x ... above the default the band keeps its size expected:<252.0> but was:<220.5>"
- `washMeetsTheGuttersWithoutASeam`(1280 옆 패널·412×659): "side1280: ... largest row step 201 at row 64"
- `gutterBackdropCrossFadesOnASongChange`(412×659): "half way: not the new song's gutter yet (ff163dab vs ff163dab)"
- `infoStageGapMeetsTheCoverWithoutASeam`(1280×600): "largest step across the cover's right edge 74 at row 232"
- `sheetMorphLeavesNothingBehind`(폴드6·707 옆 패널, 표지·가사 화면, 느린 끌기 25걸음): "folded cover page at 0.02: AOD rises with the title row expected:<34.5> but was:<66.27>"
- `flippedAlbumEndsAboveTheLyricLine`(412×659): "the album's list ends above the lyric line (590 vs 542)"
- `tabletMusicBarProgressMovesByItself`(707): `NoSuchFieldException: progressLine`(재생 중 3초에 3~60번 스스로 다시 그림, 일시정지 중 0번)
- `mirrorsAreBuiltOffTheUiThread`(폴드6): 옛 코드에서는 컴파일되지 않음(`inlineBuilds`·`swapHeld` 없음). 곡 바뀜 → 기다림(swap 0), 프레임 5번에 만들기 0번, "siren-blur"에서 한 번씩, 그 뒤 크로스페이드
- 지적 12(죽은 코드)는 동작이 같아 새 테스트 없음: 리플렉션으로 그 이름을 쓰는 테스트 없음(검색), 전체 테스트 통과.

결과: `assembleDebug testDebugUnitTest` 전체 — `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 10, `ScreenClassTest` 1, `ScreenChangeTest` 74 — **102개 모두 통과, 실패 0**.
`assembleRelease`는 클라우드에서 확인 못 함(이전과 같은 이유). 지적마다 고친 뒤에는 그 지적의 테스트와 관련 테스트만 돌림.

스크린샷(`round2_fix_*`): `strip_name`, `choice_cards_en`, `stage3_never_whole`, `lyrics_full_top`, `lyrics_full_top_side_707`, `top_band_w393dp`, `top_band_side707`,
`gutter_wash_side1280`, `gutter_wash_w412dp`, `stage3_gap_1280x600`, `sheet_mid`, `flip_short_cover`. 기존 `round2_*`도 다시 찍힘(같은 테스트, 이번 수정이 바뀐 것:
`round2_lyrics_full*`, `round2_side_panel_*`, `round2_g_phone_w393dp`, `round2_phone_gutters_w412dp`, `round2_reflection_top_4x`, `round2_sheet_*`, `round2_stage3_*`, `round2_settings_*`).

남은 것·제안(고치지 않음):
- 시트를 올린 작은 묶음 상태에서 반사가 꺼져 있으면(자동 꺼짐) 흐린 표지 배경의 아래 끝이 가로로 끊겨 보임(2차 M부터, Robolectric `round2_fix_sheet_mid`에서 보임). 반사가 켜져 있으면 반사가 이어 줌.
- 393dp 같은 보통 폰에서 위쪽 반사 2배를 넘기면 표지가 여백 있는 정사각이 됨(의도한 것). 너무 작아 보이면 상한을 3배로 낮추는 결정이 필요.
- 흐림 스레드는 실기기에서 `dumpsys gfxinfo`로 확인 필요(Robolectric은 시간을 재지 못함).

[실기기] 2차 리뷰 수정:
- [ ] 폴드6 접은 화면·옆 패널: 막대를 천천히 조금 올렸다 놓으면 시트가 내려가는지, 올리는 동안 점·달·…·출력 이름이 버튼 위에 겹치지 않는지
- [ ] 곡이 바뀔 때 끊김이 없는지(`dumpsys gfxinfo`), 표지·반사·색 띠가 함께 바뀌는지(바뀌기 전 0.2초 안의 멈춤이 느껴지는지)
- [ ] 가사 화면이 저절로 숨으면 가사가 손잡이 아래부터 화면 전체에 보이는지
- [ ] 일반 폰·펼친 화면 옆 패널에서 위로 비친 띠(약 54dp)가 보이는지, 위쪽 반사 1~4배가 실제로 바뀌는지
- [ ] 탭 S10+ 옆 패널·16:10 표지 화면: 상태 표시줄과 양옆 여백 사이 가로 선이 없는지, 곡이 바뀔 때 여백 색이 부드럽게 바뀌는지
- [ ] 탭 S10+ 아래 한 줄 음악 막대의 진행선이 재생 중 움직이는지
- [ ] ③ 반사 사용 안 함: 표지 통째로, 가로로 넓은 절반에서 표지 오른쪽 이음매 없음
- [ ] 설정 > 화면의 글래스 효과 설명(세 언어), 재생 화면 카드 높이(영어)

#### 2차 리뷰 수정: 테스트 (2026-11-30)

리뷰어가 확인한 2차 지적 18개(`review2/confirmed.json`) 중 테스트 렌즈 3개(15·16·17). 테스트만 바꿈: 더 센 테스트가 드러낸 앱 버그는 없음(아래 "본 것").
지적마다 커밋 하나, 모두 `M3:`. 기존 단언은 지우거나 약화하지 않음.

| 지적 | 커밋 | 고친 것 |
| --- | --- | --- |
| 17 테스트(낮음) `assertBleedLayout`이 좋아요·… 위치 범위를 AOD 때문에 함께 넓힘 | `83a36a4` | 하트·…는 다시 오른쪽 1/4(`getRight() > W * 3 / 4`, `0f013b1` 이전과 같음), 절반(`> W / 2`)은 2차에 새로 들어온 AOD(달)만 |
| 15 테스트(중간) 옆 패널의 위쪽 쌓기(G)·흐림(L)·지금 가사 줄(C)을 아무 테스트도 단언하지 않음 | `cac234b` | `assertBleedLayout`을 플레이어 content 좌표로 바꿔 옆 패널에서도 돌림(폰은 content = 창 전체라 같은 단언) + 새 테스트 `sidePanelHasTheTopStackSmoothMirrorsAndLyricLine` |
| 16 테스트(중간) 두 이음매 검사가 단단한 한 줄 단을 잡지 못함(사용자가 본 17~21/255 단이 통과) | `155bd82` | 새 도우미 `seamStep`(표지 위·아래 끝 ±3줄 안 이웃 두 줄의 가장 큰 차, 표지 자체의 세로 경계 열은 뺌)을 6/255(반사 안 이웃 차 한도와 같음)로: `reflectionIsSmooth` 아래·위 끝, `reflectionSizesSettings` 4배 아래 끝, 새 옆 패널 테스트 아래·위 끝 |

새 테스트 `sidePanelHasTheTopStackSmoothMirrorsAndLyricLine`(707dp 창의 360dp 옆 패널, 1280×800dp의 560dp 옆 패널 = 여백 있는 정사각 표지; 상태 표시줄 32dp):
- `assertBleedLayout` 전체(색 띠 = 상태 표시줄 높이, 표지 위 = 색 띠 + 위 띠, 제목 줄 AOD·하트·…, 물결 막대, 둥근 이전/재생/다음, 아래 막대 등)
- 패널의 상태 표시줄 자리가 흐린 색 띠(가장 큰 이웃 차 ≤ 8, 선명한 바둑판이 아님)
- 위 띠(707) 또는 여백 배경(1280)과 표지 아래 반사가 매끄러움(이웃 차 ≤ 6, 2차 차분 ≤ 4; 1280의 반사 양옆 녹는 부분·여백은 두 디더 층이 겹쳐 잡음만으로 2차 차분 5가 나와 둘 다 ≤ 6)
- 바둑판 칸 32px: 예전 방식(32px 사본을 키움)의 블록이 남아 보이는 크기(16px 칸은 그렇게 작은 사본에서 회색으로 평균나 블록을 못 봄)
- 가사가 있으면 지금 가사 줄: 부르는 줄 글자, 실제로 그려짐(글자 가장자리 > 40), 패널 안·표지 아래·점과 제목 줄 위, 누르면 가사 화면, 돌아오면 다시 보임

테스트가 실패하는지 앱을 일부러 고장 내 확인(모두 되돌림):

| 고장 | 실패한 테스트와 메시지 |
| --- | --- |
| 제목 줄 하트를 60dp 왼쪽으로 | `gPhoneHasTheNewLayoutAndGLook` "AOD / like / more on the right of the title (647 > 726)"(옛 W/2 단언은 통과) |
| 옆 패널에서 표지를 맨 위부터(상태 표시줄 밑까지 선명한 그림) | 새 테스트 "side707: the wash is the status bar's height" |
| 예전 흐림(32px로 줄였다가 128→48→160으로 키우는 사슬, 상자 흐림 없음) | 새 테스트 "side707: mirror: no blocks (largest second difference 6)"(기존 `sidePanelUsesTheNewLayout`은 통과) |
| 옆 패널에서 지금 가사 줄을 불러오지 않음 | 새 테스트 "side707: the line sung now" |
| 표지 아래 선명한 이음 띠(seam strip)를 안 그림 | 4배 38/255, 옆 패널 109/255(옛 4배 검사는 통과) |
| 표지 위 이음 띠를 안 그림 | 폰 124/255, 옆 패널 81/255(위 끝에는 검사가 없었음) |
| 이음 띠를 80%로(사용자가 본 크기의 단) | 폰 26/255, 4배 8/255, 옆 패널 22/255(옛 혼합 검사 24는 통과) |

바꾼 기존 테스트 단언(삭제·약화 없음, 줄 번호 `f12c0bc` → `155bd82`):
- `ScreenChangeTest.java:2066-2067` → `:2070-2075` assertBleedLayout: 하트·… `v.getRight() > W / 2` → `> W * 3 / 4`(강화, 지적 17), AOD는 `> W / 2` 그대로.
- `ScreenChangeTest.java:1984` → `:1983-1988` assertBleedLayout: W·H를 `a.np` 대신 플레이어 `content`에서(폰은 같은 값), "the player's content fills its height" 추가. 픽셀 위치에 content 왼쪽(X0)을 더함:
  `:2037` → `:2041`(둥근 배경 안·밖), `:2051-2052` → `:2055-2056`(표지 끝에서 끝/여백 사이), `:2054` → `:2058`(각진 모서리 비교점). 폰에서는 X0 = 0이라 같은 단언, 옆 패널에서도 쓰려고(지적 15).
- `ScreenChangeTest.java:3466` 뒤에 `:3501-3507` reflectionIsSmooth 이음매 단언 3개 추가(기존 "within 24 of a straight blend" 그대로).
- `ScreenChangeTest.java:4949-4954` 뒤에 `:4996-5000` reflectionSizesSettings 4배 이음매 단언 2개 추가(기존 "near the cover or the mirror" 그대로).
- 새 도우미: `seamStep`, `shiftedChecker`(첫 열과 가운데 열이 늘 같은 색인 바둑판: 각진 모서리 검사용), `textEdges`.

스크린샷: `round2_fix_side_panel_stack_side707`, `_side1280`, `round2_fix_side_panel_line_side707`, `_side1280`.

본 것(고치지 않음, 결정 필요):
- **탭 S10+ 옆 패널(1280×800, 560dp)과 16:10 표지 화면(412×659dp)에는 기본 2배에서 위 띠가 없음.** 표지가 12%를 잘라도 자리가 모자라 정사각 + 여백이 되고, `coverFit`은 이때 띠를 0으로 둠(지적 2 수정의 결정
  "12%로도 안 되면 띠 0, 전과 같음"). 2배를 넘겨도 표지 60% 하한 때문에 띠는 12dp(1280)·16dp(412)뿐이라 위쪽 반사 설정이 이 두 창에서는 거의 효과가 없음(지적 2와 같은 종류).
  띠를 주려면 표지를 더 줄여야 함(1280 옆 패널: 348dp → 2배 띠면 284dp, 패널 폭의 51%). 사용자 결정 필요. 그동안 새 테스트는 여백이 있으면 띠 대신 여백 배경이 매끄러운지 봄.
  (`topReflectionBandHasRoom`의 "2배 이하: 띠를 다 받거나 표지가 폭을 지킴" 규칙은 이 두 창에서는 성립하지 않음. 그 테스트는 폴드6·393·707 옆 패널만 돎)
- 여백이 있는 표지(1280 옆 패널)의 아래 반사는 표지 폭 안에서 양옆 12%에 걸쳐 녹아 없어짐. 그래서 표지 아래 모서리 근처는 표지 아래 끝이 배경과 바로 만남(정사각의 윤곽, 여백 옆면과 같음).
  가운데는 부드러움(4/255). 새 이음매 검사는 녹는 부분 사이만 봄. 모서리까지 반사가 이어지길 원하면 반사의 양옆 녹임을 표지 밖(여백)으로 옮기는 변경이 필요.
- 1280 옆 패널은 위 띠가 없어 손잡이(grabber)가 표지 위 끝에 겹쳐 그려짐(`round2_fix_side_panel_line_side1280`).

결과: `155bd82`에서 `assembleDebug testDebugUnitTest` 전체 — `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 10, `ScreenClassTest` 1, `ScreenChangeTest` 75 —
**103개 모두 통과, 실패 0**(102 + 새 테스트 1). `assembleRelease`(lint vital 포함)도 `--offline`으로 **통과**(`app-release.apk`; 위 "2차 리뷰 수정: 시각·…"의
"확인 못 함"은 그때의 일, 지금은 이 컨테이너 Gradle 캐시에 `lint-gradle 32.5.1`이 있어 중계기 없이 됨). 지적마다 고친 뒤에는 그 테스트와 관련 테스트만 돌림.

[실기기] 2차 리뷰 수정(테스트 쪽에서 볼 것):
- [ ] 펼친 폴드6 옆 패널(360dp): 상태 표시줄 자리 흐린 색 띠 → 위로 비친 띠 → 표지 → 아래 반사, 표지 위·아래 끝에 가로 이음매·블록 없음
- [ ] 탭 S10+ 옆 패널: 여백 배경과 아래 반사가 블록 없이 부드러운지, 표지 아래 모서리 근처가 괜찮아 보이는지, 위 띠가 없는 지금 모습을 그대로 둘지(위 "본 것" 첫째)
- [ ] 두 옆 패널에서 가사가 있는 곡: 표지 아래 지금 가사 줄이 보이고, 누르면 가사 화면으로 가는지
- [ ] 폴드6 접은 화면: 제목 줄 달·하트·…가 오른쪽에 그대로

#### 2차 리뷰 지적 18개 한눈에 (두 보고 합침)

| 지적 | 렌즈·심각도 | 커밋 |
| --- | --- | --- |
| 0 가사 전체 화면 위쪽 빈 띠 | 시각 중간 | `65fd54e` |
| 1 ③ 반사 끄면 표지 아래 30% 흐려짐 | 시각 중간 | `766c4f3` |
| 2 위 반사 띠 7~11dp, 설정 효과 없음 | 시각 중간 | `fe564b6`(이걸 고치다 찾은 터치 문제 `5b0715b`) |
| 3 시트 모핑 중 점·AOD·…가 남음 | 시각 중간 | `ab6f570` |
| 4 "재생 중" 이름 잘림 | 시각 낮음 | `994d7dd` |
| 5 ③ 옆 빈 칸 세로 이음매 | 시각 낮음 | `9c8325f` |
| 6 흐림 만들기가 onDraw 안 | 성능 중간 | `54cf532` |
| 7 색 띠와 여백 배경 사이 가로 선 | 성능 중간 | `f633904` |
| 8 곡 바뀔 때 여백 배경이 튐 | 성능 낮음 | `783a8b5` |
| 9 태블릿 음악 막대 진행선 멈춤 | 성능 낮음 | `2a1e1cf` |
| 10 글래스 설명이 A 스타일 굴절 | 스타일 낮음 | `d88391a` |
| 11 선택 카드 높이 다름 | 스타일 낮음 | `ff8b767` |
| 12 A 전용 죽은 코드 | 스타일 낮음 | `cc7dda8` |
| 13 천천히 반쯤 올린 시트가 멈춤 | 상태 높음 | `2a7c50e` |
| 14 짧은 표지 화면 앨범 뒷면이 가사 줄 아래로 | 상태 낮음 | `dffefbc` |
| 15 옆 패널 G·L·C 단언 없음 | 테스트 중간 | `cac234b` |
| 16 이음매 검사가 단단한 단을 못 잡음 | 테스트 중간 | `155bd82` |
| 17 좋아요·… 위치 범위 완화 | 테스트 낮음 | `83a36a4` |

기록: `f12c0bc`(시각·스타일·상태·성능), 이 커밋(테스트). 리뷰어가 틀렸다고 본 지적 없음.

## M1 작업 현황 (2026-11-29)

| # | 작업 | 상태 |
| --- | --- | --- |
| 1 | `applicationId` = `io.github.ihaival.siren` | 완료. `namespace`·소스 패키지는 `com.oneuibook.prism` |
| 2 | 아이콘 전환 별칭 이름을 namespace 기준으로 | 완료 + 테스트(옛 코드에서 실패 확인). 패키지명으로 클래스 이름을 만드는 다른 코드 없음 |
| 3 | 앱 이름·앱을 가리키는 문자열·Connect 이름·User-Agent·APK 파일 이름 → Siren | 완료. 아이콘·강조색 이름과 내부 식별자는 유지 |
| 4 | 리디렉션 스킴 `sirenmusic`, Gradle 한 곳에서 주입 | 완료(`manifestPlaceholders` + `BuildConfig.REDIRECT_SCHEME`). README 수정 |
| 4+ | 접기·회전 뒤 "state mismatch" 토스트(M0 실기기 보고) | 완료. 새로 만든 Activity는 콜백을 다시 처리하지 않음. 테스트(옛 코드에서 실패 확인) |
| 5 | 버전은 Gradle에서만, 1.0.0 / versionCode 1 | 완료. `MainActivity.VERSION = BuildConfig.VERSION_NAME` |
| 6 | 배포용 서명 | 완료. 아래 "배포용 서명 키" 참고. `assembleRelease` → `app-release.apk`, `apksigner verify` 통과 |
| 7 | `Updater.REPO` = `IHAIVAL/Siren`(BuildConfig) | 완료. 테스트 URL 수정 |
| 8 | `YouTubeMusic.java`, `YtmVpn.java` 삭제 | 완료 |
| 9 | 검색 추천 분리 | 완료: `SearchSuggest.kt`(Google Suggest만, 직접 연결). 테스트 |
| 10 | 참조 코드·화면 정리 | 완료. 지시서 목록 외에 `Dock`(미니플레이어의 YTM 광고 표시)도 정리 |
| 11 | 매니페스트 VPN 패키지, `ytm_*` 문자열 삭제, 저장된 `ytm` 소스 → 기기 음악 | 완료. 추가로 `source_ytm`, `recap_ytm`, `open_in_ytm`, `recap_official_playlists` 삭제, `upl_subtitle`·`upl_empty`·`mt_note` 문구에서 YouTube Music 제거. 공용 플레이리스트·리캡의 옛 `ytm:` 항목은 건너뜀 |
| 12 | 테스트 정리 | 완료(아래 목록) |
| 13 | Prism 기반(MIT) 고지 | 완료: 설정 → 정보 화면 문구(`about_based_on`, 세 언어) + 테스트, README, `LICENSE` 포크 저작권 줄 |

### M1 완료 기준 확인

- 금지어 검색: `app/src/` 전체에서 1건 남음 — `PrismUiTest.prism9531Fixes`의 `Lyrics.isJunkLine("https://www.youtube.com/watch?v=abc")`.
  가사 스크래핑에서 링크 줄을 걸러내는 필터 테스트이고 YouTube Music 기능과 무관해 그대로 둠(YTM과 무관한 테스트를 고치지 않기 위해). `ytm_*` 문자열 0건.
- 테스트: `PrismUiTest` 16, `KotlinInteropTest` 1, `SirenForkTest` 8 — **25개 모두 통과.** 새 실패 없음.
- `assembleRelease` + lint 통과. 서명은 위 6번 참고.
- 디버그 APK: `package io.github.ihaival.siren`, `versionName 1.0.0`, 라벨 `Siren`(en/ko/ja), 콜백 스킴 `sirenmusic`.

### M1에서 정리한 테스트 (기준선에서 뺀 것)

- 삭제한 메서드: `ytmWebPlayerEngine`(YTM 웹 플레이어·광고·큐·탐색), `ytmAlbumOpensDetailInsteadOfPlayingTrack`(YTM 앨범 파싱과 상세 화면).
- `deviceMusicAndPlayerStyles`: YTM 홈 데이터와 `90_ytm_home` 스크린샷, 리캡 시드의 `ytm:` 곡 3개와 `93b_recap_ytm` 스크린샷 삭제. 이후 단계용 화면은 `source=local`로 실행.
- `prism9527RegressionsAndUnifiedPlaylist`: YTM 선반 제목·앨범 커버·아티스트 ID 블록(1~3) 삭제. 4번 블록에서 YTM 항목과 그 단언 삭제(곡 수 기대값 2 → 1).
- `securityHardeningChecks`: SecureVault 왕복 검사는 `ytm_cookie` 대신 `access_token` 키로 유지. YTM 호스트 허용 목록 블록 삭제.
- `prism9530FeaturesAndRegressions`: YTM 검색 응답 파싱(2), VPN 분할 터널·차단 메시지·프록시 파서(3), 헤더 YTM 아이콘 단언과 스크린샷(5 일부), VPN 설정·한국 안내 스크린샷(6) 삭제.
- 새 테스트(`SirenForkTest`): 콜백 재처리 없음, 아이콘 별칭, 리디렉션 URI, 검색 추천, 저장된 `ytm` 소스 → 기기 음악, 소스 메뉴·리캡·설정(정보 포함)·사이드바에 "YouTube Music"/"YT Music" 없음, 옛 `ytm` 데이터 건너뜀. YTM 화면 검사 4개는 삭제 전 코드에서 실패하는 것을 확인함.

### [실기기] M1 체크리스트 — 2026-11-29 사용자 확인 "전부 문제 없음" (폴드6, 디버그 APK)

- [x] Spotify 대시보드에 Redirect URI `sirenmusic://callback` 추가
- [x] `io.github.ihaival.siren`으로 설치되고 런처에 `Siren`으로 보임
- [x] 기기 음악 재생, Spotify 재생
- [x] Spotify 로그인 뒤 Siren으로 돌아옴. 접기·회전 뒤 "로그인 실패" 토스트가 더 안 뜸
- [x] 설정 → 화면의 앱 아이콘 전환
- [x] 시험용 Prism(M0 APK)과 나란히 설치

### 배포용 서명 키 (2026-11-29 생성)

- 사용자 Google Drive 폴더 **"Siren 서명 키"**(비공개)에 `siren-release.jks`와 `siren-release-password.txt`(별칭·비밀번호)를 보관. 저장소·로그에는 비밀번호를 넣지 않음.
- 업로드본을 다시 받아 SHA-256이 원본과 같음을 확인.
- 키: PKCS12, RSA 4096, 별칭 `siren`, DN `CN=Siren, O=IHAIVAL`, 유효 10000일.
- 인증서 SHA-256(공개 정보, 업데이트 APK 검증 때 대조용): `8e7d0edd755ce869b232ee52e0e39c57ee819327d60edec78e6cc6d4fca43065`
- 배포 빌드 방법: Drive에서 두 파일을 받아 저장소 밖 ASCII 경로에 두고, 저장소 루트의 `keystore.properties`(git 무시)에
  `storeFile=<jks 경로>`, `storePassword=…`, `keyAlias=siren`, `keyPassword=…`를 적은 뒤 `assembleRelease`.
- 지금까지 폰에 깐 시험용 APK는 디버그 키로 서명돼 있어, 배포용 APK로 바꿔 깔 때 한 번 지워야 함(M4 첫 배포 때 안내).

### 배포용 서명 키 교체 (2026-12-01, 위 2026-11-29 키는 폐기)

- 이유: 2026-11-30 옛 키 비밀번호가 PC 세션 기록에 찍힘(아래 1893행 근처). 옛 키로 서명한 APK는 공개한 적 없음.
- 새 키: `siren-release-2026-12-01.jks`, PKCS12, RSA 4096, 별칭 `siren`, DN `CN=Siren, O=IHAIVAL`, 유효 10000일, store/key 비밀번호 같음(32자 무작위).
  클라우드 세션에서 만들었고 비밀번호는 화면·로그·저장소에 찍지 않음.
- 인증서 SHA-256(공개 정보): `21ee1b8dc60d1f7763e16dca4a1cc0c8e6b62c9b0e2d9bc52d43129ea8eeb747`. `release.yml`이 태그 빌드의 서명을 이 값과 대조.
- GitHub Actions 시크릿 2개: `SIREN_KEYSTORE_B64`(jks의 base64 한 줄), `SIREN_KEYSTORE_PASSWORD`. 클라우드 세션 프록시가 시크릿 API를 막아
  사용자가 저장소 Settings에서 직접 넣음.
- 보관: 사용자에게 키 파일과 비밀번호 파일 전달(방법은 사용자 선택 대기). Drive "Siren 서명 키"의 옛 파일은 폐기 표시 또는 삭제.

## M0 작업 현황

| # | 작업 | 상태 |
| --- | --- | --- |
| 1 | 포크, 클론, `upstream`, 태그 `fork-base` | 저장소 `IHAIVAL/Siren`은 이미 있음(GitHub 포크가 아닌 독립 저장소, 아래 참고). `upstream`은 로컬 원격. **`fork-base` 태그 push는 클라우드에서 403으로 거부됨** → 로컬에서 `git tag fork-base 2cde1c7 && git push origin fork-base` |
| 2 | `fork-base`에서 브랜치 | 완료. 원본 `main`은 `2cde1c7` 그대로(앞선 커밋 없음) |
| 3 | 래퍼, `settings.gradle.kts`, `app/build.gradle.kts` | 완료. 래퍼 JAR SHA-256 = 공식 9.9.3 값 `621008af…cdaf8` |
| 4 | 매니페스트 → Gradle 이동 | 완료. aapt2 비교 결과 아래 |
| 5 | 테스트 이동, JUnit·Robolectric, 시스템 속성, JVM 옵션 | 완료. 스크린샷 출력: `app/build/outputs/ui-screens/` (116장) |
| 6 | Kotlin 켜기, Kotlin 파일 + 테스트 | 완료. `KotlinInterop.kt` + `KotlinInteropTest.java` 통과 |
| 7 | 일본어 `upl_*` 7개 | 완료. `assembleRelease`의 `lintVitalRelease` 통과 |
| 8 | `.gitignore` | 완료 |
| 9 | `CLAUDE.md`, `docs/PLAN.md` | 완료 |
| 10 | README Gradle 안내, `build.ps1`·`run.ps1` 삭제 | 완료(옛 스크립트는 `git show fork-base:build.ps1`로 볼 수 있음) |

### 확인한 완료 기준 (클라우드, Linux)

- `./gradlew assembleDebug` 성공.
- `./gradlew testDebugUnitTest` 19/19 통과(아래 기준선).
- `./gradlew assembleRelease` 성공(서명 전 `app-release-unsigned.apk`, 서명은 M1). lint 통과.
- 매니페스트 비교: `fork-base` 소스를 `build.ps1`과 같은 `aapt2 compile`/`aapt2 link`로 만든 원본 리소스 APK와, Gradle 디버그 APK를 비교.
  - `aapt2 dump badging`: 패키지명·버전·minSdk·targetSdk·권한·컴포넌트 모두 같음. 다른 줄은 `application-debuggable`(디버그 빌드) 하나.
  - `aapt2 dump xmltree`: 줄 번호, 컴포넌트 이름의 전체 표기(`.MainActivity` → `com.oneuibook.prism.MainActivity`, 같은 뜻), `debuggable=true`(디버그), `extractNativeLibs=false`(AGP 기본값, 네이티브 라이브러리 없음), 런처 별칭 3개의 나열 순서만 다름.

### 남은 M0 일 (로컬 Windows 세션)

1. `fork-base` 태그 push(위 1번).
2. Windows에서 `.\gradlew.bat assembleDebug`가 되는지 한 번 확인(`local.properties`에 ASCII 경로 `sdk.dir`).

### [실기기] M0 체크리스트 — 2026-11-29 사용자 확인 (폴드6, 시험용 디버그 APK)

- [x] 설치 문제 없음
- [x] 폴드6: 기기 음악 재생
- [x] 폴드6: Spotify 로그인(Redirect URI `prismmusic://callback`)과 재생
- [x] 폴드6: 재생 중 접었다 펴기 (재생 유지)

### 실기기에서 사용자가 알려 준 문제 (원본 Prism 코드 그대로의 동작, M0 변경과 무관)

1. **접기·펴기·회전 뒤 "Spotify 로그인 실패: state mismatch" 토스트.** 로그인 자체는 성공함.
   원인: `MainActivity.onCreate`가 매번 `handleIntent(getIntent())`를 부르는데(182행), 로그인 때 받은 `prismmusic://callback?...` 인텐트가
   `setIntent`로 남아 있어 Activity가 다시 만들어질 때마다 같은 콜백을 또 처리합니다. 일회용 PKCE state는 이미 지워졌으니 mismatch가 납니다.
   → **M1 4번(리디렉션 스킴 변경, 같은 코드)에서 함께 고침**: 처리한 콜백 인텐트의 data를 비우고, `savedInstanceState != null`이면 다시 처리하지 않기. 테스트 추가.
2. **펼친 화면에서 회전·화면 전환 때 애니메이션 이상.** → M3(접힘↔펼침 상태 유지) 범위. 재현 조건을 실기기에서 다시 확인.
3. **플레이어에서 가사·대기열 패널을 닫으면 왼쪽으로 쏠린 채 오른쪽이 비는 비대칭.** 원래 의도(`NowPlaying.centreWhenClosed`)는
   폴더블 레일 화면에서 패널이 닫히면 커버와 컨트롤을 가운데로 되돌리는 것. 설정 `unfold_ui`(태블릿 UI)이면 이 가운데 정렬이 꺼지는 구조라 원인 후보.
   → M3 7번(좁은·넓은 화면 점검)에서 재현 테스트를 만들고 고침.
4. **디자인이 Prism과 같음.** 지시서대로입니다(1차는 디자인 변경 없음, 디자인은 2차).

## 테스트 기준선 (2026-11-29, 커밋 `M0: compile unit tests against the full JDK` 시점)

`testDebugUnitTest`: **19개 모두 통과, 실패 0.** (JDK 21, Linux, Robolectric 4.18.1, `@Config(sdk = 34)`)

- `PrismUiTest` 18개: shaderCompiles, screensKorean, screensLoggedIn, iconAndLocalMode, screensWide, foldableAsTablet, screensCover, screensEnglishDark, screensJapanese, deviceMusicAndPlayerStyles, ytmWebPlayerEngine, ytmAlbumOpensDetailInsteadOfPlayingTrack, prism9527RegressionsAndUnifiedPlaylist, securityHardeningChecks, prism9530FeaturesAndRegressions, prism9531Fixes, wideFoldableAppleMusicLayout, portraitFoldableUsesSameLayout
- `KotlinInteropTest` 1개: javaCallsKotlinObject

M1에서 `ytmWebPlayerEngine`, `ytmAlbumOpensDetailInsteadOfPlayingTrack`를 지우면 기준선은 17개가 됩니다.

전환 중 고친 실패(전환 실수): AGP는 단위 테스트를 android.jar로 만든 `java.base` 전용 JDK 이미지로 컴파일하는데,
`PrismUiTest`는 GIF 저장에 `javax.imageio`·`java.awt`(`java.desktop` 모듈)를 씁니다. 원래 `run.ps1`은 전체 JDK로 컴파일했으므로,
`app/build.gradle.kts`에서 단위 테스트 컴파일에 한해 `--system` 인자를 빼서 같은 조건으로 맞췄습니다(테스트 코드는 그대로).

## 클라우드 빌드 환경 메모

- 이 세션은 사용자 승인으로 만든 개인 클라우드 환경 `siren`(허용 호스트: `dl.google.com`, `maven.google.com`, `downloads.gradle.org`)에서 돌았습니다.
  새 클라우드 세션은 이 환경을 골라야 빌드할 수 있습니다. 환경 설치 스크립트가 Android SDK를 `/opt/android-sdk`에 깔고 `Siren/local.properties`를 만듭니다
  (이 세션에서 두 경로 모두 돌려 확인했지만, 새 컨테이너에서 실제로 돈 적은 아직 없음). 404 중계기와 Robolectric jar 사전 다운로드는 스크립트에 없으니 필요하면 아래처럼 다시 합니다.
- Android SDK: `/opt/android-sdk`에 cmdline-tools 23.0(SHA-1 확인), platform 35, platform-tools, build-tools 35.0.0·36.0.0.
- **세션 프록시를 거친 Maven Central 요청이 존재하는 파일에도 자주 404를 돌려줍니다**(같은 URL 반복 요청에서 40~75%). Gradle은 404를 재시도하지 않아 빌드가 매번 다른 의존성에서 실패했습니다.
  그래서 이 컨테이너에만 404를 재시도하는 로컬 중계기(scratchpad의 `mirror.py`, `127.0.0.1:18080`)와 `~/.gradle/init.d/relay.gradle`을 두었습니다. **저장소에는 넣지 않았고, 로컬 Windows 빌드에는 필요 없습니다.**
- Robolectric의 `android-all-instrumented:14-robolectric-10818077-i7`(151MB)은 중계기로도 받지 못해 curl 재시도로 `~/.m2/repository`에 직접 받았습니다(SHA-1 확인).
- 2026-11-30: `assembleRelease`의 lint vital이 쓰는 `com.android.tools.lint:lint-gradle:32.5.1`이 오프라인 캐시에 없어서(2차 A~E에서 확인 못 함) 중계기를 다시 켜고 `--offline` 없이 받았습니다.

## 고정한 버전 (2026-11-29 공식 자료에서 확인, 12-05 Next에서 올림, 12-19 표 맞춤)

| 도구 | 버전 | 근거 |
| --- | --- | --- |
| Gradle | 9.9.3 | services.gradle.org `versions/current`. 체크섬은 gradle.org/release-checksums |
| AGP | 9.5.3 | developer.android.com AGP 릴리스 노트. 최소 Gradle 9.6.0, JDK 17, build-tools 36.0.0, 최대 API 37 (11-29에 9.5.1, 12-05 Next `dba8e424`에서 9.5.3) |
| Kotlin (KGP) | 2.5.0 | Maven Central 최신 안정판(11-29에 2.4.21, 12-05 Next `dba8e424`에서 2.5.0). AGP 9의 내장 Kotlin 사용, `buildscript` classpath로 고정(공식 "Migrate to built-in Kotlin" 문서 방식). 고정하지 않으면 AGP 9.5는 2.2.10을 씀 |
| Compose BOM | 2026.12.00 | Google Maven. ui·foundation·animation·runtime 1.13.1 (12-19 확인: 최신 BOM, `docs/COMPOSE_113_PLAN.md`) |
| Rust | 1.100.1 | static.rust-lang.org 안정판 채널(2026-11-25), `core/rust-toolchain.toml` (12-22 RC0) |
| NDK | 28.2.13676358 | AGP 9.5의 기본값, `ndkVersion` (12-22 RC0) |
| UniFFI, JNA, cargo-ndk | 0.33.0, 5.19.1, 4.1.2 | crates.io, Maven Central (12-22 RC0) |
| regex, regex-syntax, unicode-normalization, quick-xml | 1.13.2, 0.8.12, 0.1.26, 0.43.0 | crates.io (12-22 RC1) |
| JUnit | 4.13.2 | Maven Central |
| Robolectric | 4.18.1 | Maven Central 최신 안정판. 테스트는 `@Config(sdk = 34)` |

## 지시서와 코드·환경의 차이 (확인 결과)

2~5절의 사실은 대부분 코드와 일치했습니다(Java 31개·26,902줄, 외부 라이브러리 없음, 테스트 18개, YTM·VPN 단언이 6개 메서드, 리플렉션 40곳, 일본어 `upl_*` 7개 누락, 구간 판정 위치, `Ui.wideInner` 호출처 없음, `prismmusic` 세 곳 + README, User-Agent·APK 파일 이름, `.gitignore` 붙은 줄). 다른 점:

1. **포크 저장소**: `IHAIVAL/Siren`은 GitHub 포크가 아니라 사용자가 만든 독립 저장소이고, 원본과 관계없는 `Initial commit`(README 2줄) 하나만 있습니다. 이름 표기는 `Siren`(대문자). GitHub는 대소문자를 구분하지 않으므로 `IHAIVAL/siren` 주소도 동작합니다. 독립 저장소라 PR 기본 대상이 원본으로 잡히지 않는 점은 오히려 3절 규칙에 유리합니다.
2. **클라우드 네트워크**: 5절은 Maven Central과 Gradle 배포 서버도 거부된다고 적었지만, 기본 환경에서는 Maven Central, `services.gradle.org`, `plugins.gradle.org`는 열려 있었고 `dl.google.com`(Google Maven)과 `downloads.gradle.org`(배포판 zip 실제 다운로드)가 거부됐습니다. 두 호스트를 허용한 환경 `siren`에서는 클라우드 빌드와 Robolectric 테스트가 됩니다(위 "클라우드 빌드 환경 메모"). 실기기 확인은 여전히 로컬에서만 됩니다.
3. **build-tools**: 5절은 build-tools 35라고 했지만 AGP 9.5는 build-tools 36.0.0을 씁니다(자동 설치).
6. **테스트 컴파일 조건**: `PrismUiTest`가 `java.desktop` 모듈(`javax.imageio`, `java.awt`)을 씁니다. 4절에는 없던 사실로, Gradle 전환 때 설정이 필요했습니다(위 "테스트 기준선").
4. `MainActivity.onSaveInstanceState`는 4절에 적힌 것 외에, 전환 때 이전 화면을 페이드하기 위한 마지막 프레임 비트맵을 static 필드로 넘깁니다(`lastFrame`). M3 상태 유지 작업 때 참고.
5. README 제목의 버전 표기가 `9.5.2`로 오래돼 있습니다(코드는 9.5.31). M1의 README 정리 때 고칩니다.

## 다음 마일스톤 메모

- M1: `ytm_*` 외에도 YouTube Music을 언급하는 문자열이 있습니다: `source_ytm`, `recap_ytm`, `open_in_ytm`, `upl_subtitle`, `upl_empty`(세 언어). `upl_*` 두 개는 통합 플레이리스트 화면에 보이므로 문구를 "Spotify와 기기 음악"으로 바꿔야 합니다.
- M1: `Updater.isTrustedReleaseUrl`은 경로가 `/<REPO>/`로 시작하는지 소문자로 비교합니다. 테스트 1696·1698행의 URL을 새 저장소로 바꿉니다.
- M1: `Settings.applyAppIcon`(Settings.java 437행)이 `getPackageName()`으로 별칭 이름을 만듭니다. 다른 `getPackageName()` 사용처(`Player` referrer, `Settings` 설정 안내 문구, `Updater` 패키지 검증·설정 화면 이동)는 실제 패키지명이 맞는 곳입니다.

## 대기 중인 요청

- 2026-11-30 사용자 요청: "여유가 날 때 디자인 언어 전체를 Material 3 + frosted glass 콘셉트로". 3단계 플레이어 뒤에 착수.
  시작 전에 사용자에게 정할 것: ① Google Material 라이브러리 도입(3절 규칙상 승인 필요) 또는 Material 3 규칙(색 역할·글자 크기·모양·간격)을 기존 방식대로 직접 구현,
  ② M4 폰트(Manrope)·3단계 플레이어와의 작업 순서. frosted glass는 기존 `Glass`(AGSL)를 Material 3 모양에 맞춰 쓰는 방향.
- ~~M3에서 발견한 원래 문제 3개(접은 화면 가로 플레이어 버튼 밖으로 나감, 2단 가사 칸 안내 문구 잘림, 독 축소 상태 탭 선택 표시)~~:
  사용자 요청으로 고침(2026-11-30, M3 "7에서 발견한 원래 문제 수정"). [실기기] 확인 대기.

## 결정 필요

- 원격 `main`이 `2cde1c7`로 바뀐 것이 사용자의 의도인지 확인. 의도가 맞다면 지시서 M0-2의 "포크 `main`을 `fork-base`로 맞출지"는 이미 결정된 것으로 봅니다.

## 결정 기록

- 2026-11-30: PC 세션이 배포 서명 키 비밀번호 한 줄을 그 세션의 대화 기록에 찍음(저장소·APK·빌드 로그에는 없음). 사용자 결정: **M4 첫 배포 전에 새 키와 새 비밀번호로 교체**하고 Drive "Siren 서명 키"를 바꾼 뒤 인증서 SHA-256을 이 문서에서 고침. 옛 키로 서명한 APK는 공개하지 않음.

- 2026-11-29: 업데이트 저장소 표기는 실제 이름 `IHAIVAL/Siren`(대소문자 무관). 검색 추천은 Google Suggest만 남김(YTM 자체 추천 제거). 금지어 검색의 가사 필터 테스트 1건은 예외로 둠(Claude 판단).

- 2026-11-29: 클라우드 빌드용 개인 환경 `siren` 생성(사용자 승인).

- 2026-11-29: 포크 저장소는 이미 있는 `IHAIVAL/Siren`을 그대로 씀(같은 이름으로 새 포크를 만들 수 없어서. Claude 판단, 사용자 확인 대기).

## 폴더블 전환 데모 (2026-12-01, 브랜치 `claude/project-thread-l8vqu0`)

- 사용자 결정: 지시서 "FOLDABLE TRANSITION ENGINE"을 Siren에 연결하지 않는 **독립 Compose 데모**로 만든다. 위치 `demos/foldable/`, 앱 ID `io.github.ihaival.foldabledemo`.
- Siren 규칙(Compose 금지, 외부 라이브러리 승인)은 Siren 앱 모듈에만 적용되고 이 데모에는 적용하지 않음. Siren 빌드에는 영향 없음(별도 Gradle 루트).
- 다른 앱 APK 분석·디컴파일은 하지 않음. Android 공식 문서와 사용자 녹화만 참고.
- 지시서와 다른 점: (1) 레이아웃 전체를 AnimatedContent로 바꾸지 않고, 공유 요소를 하나씩만 두고 위치만 모프(앨범아트 재생성·재로딩 방지). AnimatedContent는 사이드 패널 내용에만. (2) SharedTransitionLayout 대신 단일 요소 + 경계 애니메이션. (3) `res/xml/fold_*_scene.xml`은 MotionLayout 장면이 아니라 전환 시간값 파일(MotionLayout은 View용이라 Compose 데모에 맞지 않음). (4) 재생은 음원 없이 시계로 흉내. 자세한 이유는 `demos/foldable/README.md`.
- 빌드: Compose BOM 2026.11.01이 compileSdk 37.1을 요구해 데모만 37.1로 컴파일. CI는 `.github/workflows/foldable-demo.yml`(이 브랜치 push 시), APK는 `u1-shots` 브랜치 `apk/foldable-demo-debug-ci-<커밋>.apk`.
- 2026-12-01 사용자: 힌지 모드(책·테이블탑)는 필요 없고 좌우 스플릿 애니메이션만 잘 되면 됨 → BOOK/TABLETOP 레이아웃·판별 제거, 관련 테스트 6개 삭제·2개 통합(목록은 `demos/foldable/TEST_REPORT.md`). 레이아웃은 너비만으로 정함.
- 2026-12-01 사용자: 원하는 "좌우 스플릿"은 펼친 화면·태블릿에서 **홈(탐색) 왼쪽 + 재생 패널 오른쪽**을 미니 플레이어에서 여닫는 것. 결정 카드에서 "데모에서 먼저 시험" 선택 → 데모를 이 스플릿 시험장으로 바꿈(`split/`). 폴드는 하단 줄 5:5 고정 → 홈 | 재생 반반, 태블릿은 메뉴3:홈7 → 홈3:재생7 → 전체. 열기 방식 4가지(재생바에서 변신[새 제안], 솟아오름, 페이드, 옆에서[비교용]), 홈 처리 2가지(그대로 두고 나중에 맞춤 / 같이 줄이기), 느리게 ×5를 앱 안 칩으로 비교. 움직임이 정해지면 Siren(View 기반)으로 옮기는 건 별도 작업.
- 이전 "플레이어가 좌우로 갈라지는" 데모 코드와 테스트 10개(FoldTransitionManagerTest 4, PlayerLayoutsTest 3, FoldScreensTest 3) 삭제, 새 테스트 SplitLayoutsTest 12, SplitScreensTest 2. 합계 21개 통과(클라우드). 실기기 결과는 `demos/foldable/TEST_REPORT.md` 2절, 사용자 확인 대기.
- 2026-12-01 사용자(녹화 첨부): "재생바에서 변신" + "같이 줄이기"를 보고 "이거에 페이드 일부 적용" → 열기 방식 "변신 + 페이드" 추가하고 기본값으로(앨범아트만 날아가고 글자·컨트롤은 패널 안에서 페이드), 홈 기본값은 "같이 줄이기". 테스트 22개.
- 2026-12-01 사용자: 재생바 여는 움직임은 지금(변신 + 페이드)으로 확정. 홈 격자가 4→3→2열로 바뀌는 중간 단계 대신 "둘씩 이동" 요청 → 격자를 닫힘/스플릿 두 열 수(4↔2)만 쓰고 타일이 두 개씩 새 자리로 미끄러지게 바꿈(`AlbumGrid.kt`). 테스트 25개.
- 2026-12-01 사용자(녹화 첨부, 3a69437): "완벽해" → 스플릿 움직임 확정(변신 + 페이드, 홈 같이 줄이기, 격자 4↔2열 둘씩 이동). 다음은 Siren(View 기반)으로 옮기는 별도 작업.

## 렌더링 끊김 조사 (2026-12-01, 브랜치 `claude/project-thread-md7gq5` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자는 Vulkan 재작성 대신 실기기에서 실제로 끊기는 곳을 찾아 고치기로 했습니다(앱은 이미 HWUI로 GPU에서 그림).
PC가 없어 adb/Perfetto를 못 쓰므로, 디버그 빌드에만 프레임 기록기 `FrameStats`를 넣었습니다(릴리스는 아무것도 기록하지 않음).

- 프레임마다 `FrameMetrics`(UI 스레드 단계, sync, issue, GPU, 프레임 기한), 무거운 그리기 구간(`np`, `np.bg`, `np.glass`,
  `np.controls`, `np.measure`, `lyrics`, `header`, `dock`, `menu`, `page`, `predraw`, `reflow`, 표시 `player-move`),
  메인 스레드에서 8ms 넘게 걸린 메시지(Looper 로그)를 시간으로 맞춰 봅니다. 구간은 systrace 구간도 되어 시스템 추적에도 보입니다.
- 설정 > 정보 > 프레임 기록: 지난 기록 이후의 요약을 공유 시트로 보내고 새로 기록을 시작합니다.
- 사용자 화면 녹화 2개(e01f8e0, 폴드6 안쪽) 분석: 대부분 120Hz로 나오고, 눈에 띄는 멈춤은 사이드 패널이 뮤직 바에서
  커지는 도중 한 번 126ms(약 15프레임), 패널이 다 열린 뒤 195ms(페이지를 새 폭으로 다시 만드는 동안, 덮개 사진 아래),
  패널 열고 닫기 반복 중 134ms·141ms. 일시정지 상태 플레이어의 40~60ms 간격은 의도된 15fps 배경 흐름이라 끊김이 아닙니다.
- 다음: 실기기 프레임 기록을 받아 위 멈춤의 원인 구간을 확인하고 고칩니다.
- 2026-12-01 첫 프레임 기록(폴드6, 45초, 2827프레임 중 422개 14.9% 끊김): 끊긴 프레임 대부분이 플레이어 배경 그리기 `np.bg`
  (최대 312ms). 원인: 미러 지시서의 전체 화면 플레이어 미러(`immRefl`/`immTop` → `mirrorStrips`, 자바 픽셀 블러)를 그리기 안에서
  바로 만들었고, 크기 키가 바뀔 때(사이드 패널 ↔ 전체 화면, 카드의 짧은 미러와 긴 미러가 한 칸을 번갈아 씀) 매번 다시 만듦.
  수정: `immStrips`가 미러를 blur 스레드에서 만들고, 그동안은 같은 커버의 직전 미러를 늘려 그림. 크기별로 4개까지 보관해
  오가도 다시 만들지 않음. 새 곡은 `mirrorsReady`가 미러를 기다린 뒤(최대 450ms) 커버·미러·배경이 함께 바뀜.
  테스트 `immersiveMirrorsAreBuiltOffTheUiThread` 추가. 남은 것: 메인 스레드 Spotify 응답 처리(최대 34ms), 헤더 그리기 평균 3.6ms.
- 2026-12-01 사용자 요청 "미러 등을 캐시해서 다음에는 잘되게": 미러 조각을 앱 캐시 폴더 `mirrors_v1`에 PNG로도 저장(커버 그림 자체로
  이름을 정함, 240파일 넘으면 오래 안 쓴 것부터 지움). 전에 들은 곡은 다음에 만들지 않고 읽어 옴. `mirrorStrips`의 그림이
  바뀌면 폴더 버전을 올려야 함. 테스트 `MirrorDiskTest`. (가사·싱크 캐시는 L1 스레드 담당)
- 2026-12-01 두 번째·세 번째 기록(878402a): `np.bg` 최대 312ms → 25ms로 줄었음. 새로 보인 것:
  - SpotifyWeb `onState`(SDK 상태, 재생 중 초당 약 3번)가 매번 `Player.notifyAll0`로 플레이어 전체를 다시 그리고 배치하고(`np.measure`
    평균 3.3ms), `claimControl`이 알림과 커버 비트맵이 든 메타데이터를 즉시 한 번, 260ms 뒤 한 번 더 올림(합쳐 102회·69회, 각 최대 49ms).
    수정: 곡·재생 여부·셔플·컨텍스트·기기가 바뀌었거나 위치가 예상보다 1.5초 넘게 어긋날 때만 알림. 알림·메타데이터는 보이는 내용이
    바뀔 때만 다시 올리고 재생 위치만 매번 갱신. 세션 재확보(`claimControl`)는 곡·재생 상태가 바뀌거나 5초가 지났을 때만.
  - Spotify API 응답 처리(`Spotify.send` 콜백, 최대 113ms)와 헤더 그리기(평균 6.5ms): 원인을 좁히려고 요청 종류별 구간(`api /albums/{id}` 등)과
    헤더 하위 구간(`header.blur`, `header.title`, `header.pill`)을 기록기에 추가. 다음 기록으로 고칠 곳을 정함.
- 2026-12-01 네 번째 기록(630bd5a, 17.6%): 헤더의 `header.pill`이 평균 8.8ms(최대 37ms, 끊김 447프레임). 원인: 계정 버튼이 그릴 때마다
  `Spotify.loggedIn()` → `SecureVault.has` → Android Keystore로 토큰을 복호화. 수정: 복호화되는 것으로 확인한 저장값(암호문)을 기억해
  같은 값이면 다시 복호화하지 않음(평문은 남기지 않음, 값이 바뀌거나 지워지면 다시 확인). 홈 화면 `api /me/playlists` 처리(평균 44ms):
  카드 50장을 한 번에 만들던 것을 처음 10장은 바로, 나머지는 프레임마다 6장씩. 테스트 `SecureVaultHasTest`.
- 2026-12-01 다섯 번째 기록(caadaed, 62초, 8.0%): 첫 기록 14.9%에서 절반 가까이 줄었고 `np.bg`·헤더는 문제 구간에서 빠짐.
  가장 긴 메시지는 탐색 탭 선반 채우기(`ExplorePage.fillShelf`, 최대 78ms, 선반 카드를 한 번에 만듦). 수정: 홈 레일과 같은 방식을
  `Widgets.addCardsGradually`로 합쳐 탐색 선반에도 적용(처음 10장 바로, 나머지는 프레임마다 6장, 선반이 다시 채워지면 이전 작업은 멈춤).
  남은 것: 페이지 여는 탭(PerformClick 최대 81ms), API 응답 처리(`/me/top/tracks` 평균 25ms), 접기·펴기 때 화면 크기 리스너와 배치(98ms),
  `np.measure` 최대 36ms. 로컬 ScreenChangeTest 실패 15개는 변경 전과 같은 목록.
- 2026-12-01 여섯 번째 기록(85초, 13.6%, 최악 189ms로 줄었음): 가장 많은 메시지는 홈의 API 응답 처리(`recently-played` 평균 17ms,
  `top/tracks` 9ms)가 85초에 14번씩. 사이드 패널을 열고 닫을 때마다 홈을 새 폭으로 다시 만들고, 캐시된 응답 넷이 한꺼번에 와서 한 프레임에
  카드를 수십 장 만듦. 수정: 최근 재생 앨범과 작은 곡 타일 레일도 `addCardsGradually`로, 처음 만드는 수는 화면 폭에 들어가는 만큼+1(최대 10).
  무거운 구간 없이 RenderThread(issue·GPU)만 늦은 프레임 432개는 어느 화면인지 알 수 없어, 기록기에 프레임마다 화면 표시
  (`@player`/`@side`/`@pages` + 앞 페이지 + 재생 여부)를 더함. 다음 기록으로 그 화면을 확인해 고침.
- 2026-12-01 일곱 번째 기록(702ab9b, 77초, 8.6%): 화면 표시로 보니 끊긴 프레임 대부분이 재생 중인 플레이어(사이드 패널 + 홈 104개,
  전체 화면 139개)였고, UI 스레드는 가벼운데 RenderThread의 issue(평균 19ms, 최대 157ms)가 김 = GPU에 보내는 그림이 무거움.
  수정: 플레이어 글자·버튼 층(`Content.drawControls`)이 다 보일 때도 창 전체 크기의 화면 밖 레이어(`saveLayerAlpha`)를 그릴 때마다 만들던 것을,
  페이드 중일 때만 쓰게 함. 넓은 화면 무대 배경(`drawStage`)도 같은 방식. 남은 것: 접기·펴기 때 DisplayListener(57ms)·액티비티 재구성(60ms),
  가사 처음 그릴 때 최대 55ms.
- 2026-12-01 사용자 질문 "애니메이션들 120프레임 기준 맞아?": 애니메이션은 `Ui.Spring`(Choreographer, 실제 프레임 간격)·`postInvalidateOnAnimation`·
  ValueAnimator로 움직여 화면 주사율을 그대로 따름. 고정 60fps 타이머는 없음(일부러 낮춘 것: 멈춘 플레이어 배경 흐름 15fps, 대기열 막대 30fps,
  Hi-Res 빛 20fps). 앱은 주사율을 요청하지 않았고, 기록 7의 프레임 기한(16~33ms)을 보면 폰의 가변 주사율이 앱을 30~60Hz로 자주 돌림.
  수정: 프레임이 45ms 안에 이어서 오면(애니메이션·드래그·스크롤) 화면의 뷰들이 높은 프레임 속도 범주를 요청하고(Android 15+
  `setRequestedFrameRate`), 400ms 동안 끊기면 요청을 거둠(`MainActivity.noteFrameForRate`). 멈춘 화면과 15fps 배경 흐름은 요청하지 않아
  발열은 그대로. 처음엔 창 설정 `preferredRefreshRate`를 바꿨는데, 창 설정을 바꾸면 창이 다시 배치되고 인셋이 다시 와서(CI에서
  `gPhoneHasTheNewLayoutAndGLook`이 상태 표시줄 높이 0으로 실패) 뷰 단위 요청으로 바꿈. 테스트 `RefreshRateTest`(SDK 35).
- 2026-12-01 사용자 "미러 반응속도 문제"(커버 화면 녹화): ⏭로 곡을 넘기면 새 커버가 1초 넘게 미러 없이 서 있다가 미러가 나옴.
  원인: 미러를 만드는 스레드가 하나인데 (1) 넘겨 지나간 곡마다 작업이 줄을 섰고, (2) 다음 곡 미리 만들기가 지금은 그리지 않는 옛 방식
  미러·워시를 만들었고, (3) 디스크 저장(PNG)이 같은 스레드에서 다음 작업 앞을 막음. 수정: 앞뒤 곡 커버의 전체 화면 미러를 미리 만들고
  (`prefetchNeighbors` → `immMirrorsReady`, 보관 커버 3개→5개), 더 이상 보관하지 않는 커버 작업은 건너뛰고, PNG 저장은 별도 저우선 스레드.
  테스트 `ScreenChangeTest.neighboursGetTheirMirrorsAhead`(수정 전 실패 확인).
- 2026-12-01 사용자 "spotify connect 리모컨 쓸때 반응이 한박자씩 늦네"(탭에서 재생, 폰에서 ⏭: 탭은 넘어가는데 폰은 일시정지할 때까지 그대로):
  다른 기기에서 재생 중이면 SDK 상태가 오지 않아 `/me/player`만 보는데, 명령 1.5초 뒤 한 번 보던 것이 4초 조회 제한에 막히거나 탭이 아직
  넘어가기 전 답을 받았고, 다음 조회는 15~22초 뒤였음. 수정(`Player.followRemote`, `remoteSkip`): 명령 뒤 0.5·1.3·2.6·4.5초에 제한을 넘어
  다시 보고(재생·일시정지는 0.6·2초), 다음 곡이 확실하면(Spotify가 준 대기열, 셔플이 아닐 때 목록 순서) 바로 보여 주며, 4초 동안 떠난 곡을
  말하는 늦은 답은 무시. 테스트 `RemoteSkipTest`. 전체 테스트 178개 중 실패 14개는 기존 목록과 같음.

## 홈·탐색·검색 피드백 (2026-12-01, CI 브랜치 `claude/project-thread-nxjbhz`)

- "추천곡 2페이지 이상 안넘어가짐": `Widgets.trackColumns`의 페이지 넘김이 시작 위치를 `ACTION_DOWN`에서만 읽었는데,
  곡 줄 위에서 시작한 스와이프는 줄이 DOWN을 받아 스크롤 뷰의 리스너에 오지 않아 시작 위치가 늘 0이었습니다. 그래서 어디서
  넘기든 2페이지로만 돌아갔습니다. 터치마다 리스너가 처음 받는 이벤트에서 시작 위치를 읽도록 고쳤습니다.
  테스트 `ScreenChangeTest.madeForYouPagesTurnPastTheSecond`(곡 줄에서 시작하는 스와이프 4번 → 4페이지).
- 추천곡 페이지 점(스크롤바)을 제목 아래, 목록 위로 옮겼습니다(`Widgets.trackColumns`).
- 탐색 선반 표지: 넓은 화면(펼친 폴드·태블릿)에서 한 줄에 4개가 여백 사이를 채우는 크기(`ExplorePage.shelfPx`, 707dp에서 약 159dp),
  폰 화면은 그대로 136dp. 크기는 페이지를 만들 때의 폭으로 정해지고, 접기·펼치기 때 다시 만들어집니다. 옆 패널이 열릴 때(스퀴즈)는
  탐색을 다시 만들지 않기로 한 이전 결정대로 크기를 그대로 둡니다.
- 홈 재설계 1차(사용자 2026-12-01: 스포티파이 공식 앱 홈 참고, "인사말 삭제 격자 베끼지 말고 앨범아트로. cider 처럼 앨범안에 글자넣어 정보압축"):
  인사말 제거, 앨범·플레이리스트·곡 카드를 표지 안에 제목·부제를 얹은 `Widgets.coverCard`로(아티스트는 원형 그대로, 최근 재생 포스터는
  원래 표지 안 글자). 줄은 탐색처럼 최대한 넣고 번호를 붙여 사용자와 줄이는 중: 기존 다섯 섹션(설정의 홈 순서대로 그 자리에)
  사이에 회원님을 위한 최신 음악, 다시 들어보세요, 많이 듣는 아티스트 1·2위의 음반, 오늘의 추천(날짜마다 바뀜), 저장한 앨범,
  좋아요 표시한 곡, 새로 나온 앨범. 새 줄은 화면 가까이 올 때 불러옵니다. 스포티파이 앱의 편집 플레이리스트·믹스·라디오·영상은
  개발자 앱 API로 받을 수 없어 넣지 않았습니다.
- 홈 줄 순서(사용자 2026-12-01 "순서 배정 필요 ... 추천순", 줄은 그대로): 최근 재생·최근 들은 곡 → 다시 들어보세요 → 나를 위한 추천 곡·6개월
  → 오늘의 추천 → 최신 음악 → 내 플레이리스트 → 좋아요 표시한 곡 → 저장한 앨범 → 자주 듣는 아티스트 → 아티스트 1·2위 음반
  → 새로 나온 앨범 → 나의 차트. 설정에서 홈 순서를 바꾼 적이 있으면 그 순서가 다섯 섹션 자리를 차례로 채웁니다.
- 홈 최근 재생을 격자로(사용자 2026-12-01 "최근재생을 격자형으로 만들되 디자인은 내가 개선할것", 스포티파이처럼 플레이리스트·앨범·싱글을
  가리지 않고): 최근 재생 기록의 `context`(플레이리스트·앨범·아티스트·좋아요 표시한 곡)를 최신순으로 8개, 폰 2열·넓은 화면 4열의 작은
  가로 타일(사진 + 이름). 장소가 없거나 읽을 수 없는 재생(개발자 앱이 못 읽는 스포티파이 자체 플레이리스트 등)은 그 곡의 앨범으로 대신합니다.
  타일 꾸밈은 사용자가 정할 예정이라 최소로 두었습니다. 표지 포스터 가로줄은 이 격자로 바뀌었습니다.
  이어서 사용자 안("세로반, 커버 2×4 메인 4×2"): 타일 높이는 홈 표지 카드의 절반(`HomePage.recentTileH`), 접은 화면 2열×4행, 펼친 화면 4열×2행.
  다시 "두께 약 0.8배, 텍스트 영역 조금 더": 표지 카드의 0.4배 높이, 사진이 함께 좁아지고 글자 여백을 2dp씩 줄임.
- 상위 페이지 제목 줄(사용자 2026-12-01 "홈. 탐색 이 제목 글자들을 사용자 아이콘 열 좌측에 정렬해. 그러고 전체를 끌어올려", 예상 이미지
  `/mnt/project-files/home-search/mockups/` 승인 "매우 훌륭해"): 탭 맨 위 페이지의 큰 제목을 헤더 알약 줄 왼쪽에 알약 가운데 높이로
  두고(`Page.titleInHeaderRow`), 그 아래 빈 공간을 없애 페이지 전체를 올렸습니다. 폰 화면에서도 가운데 정렬을 하지 않으므로 옆 패널이
  열리고 닫힐 때 제목이 움직이지 않습니다. 작은 헤더 제목은 큰 제목이 상태 표시줄 밑으로 들어갈 때부터 나타납니다.
- 홈 2차(사용자 2026-12-01 "제목 안나옴 / 리캡 제목열에 pill로 / 최근 들, 다시들어보세요, 많이 들은 추천도 내 플레이리스트 아래로 /
  추천곡 이거 많이 들은 노래랑 같은거면 합치기"): 제목이 안 보이던 원인은 제목이 페이지 위쪽 여백 안으로 올라가 있는데 그 여백이
  잘라내고 있던 것(`content.setClipToPadding(false)`로 수정). 리캡은 큰 카드 대신 제목 줄의 알약(제목 바로 뒤). 나를 위한 추천 곡은
  `/me/top/tracks` 4주 결과 그대로였으므로 6개월 줄과 합쳐 "많이 들은 곡" 한 페이지 묶음으로(4주 먼저, 6개월 중 겹치지 않는 곡 뒤에).
  순서: 최근 재생 격자 → 오늘의 추천 → 최신 음악 → 내 플레이리스트 → 최근 들은 곡 → 다시 들어보세요 → 많이 들은 곡 → 좋아요 표시한 곡
  → 저장한 앨범 → 자주 듣는 아티스트 → 아티스트 음반 2줄 → 새로 나온 앨범 → 나의 차트.
- 홈: 최근 들은 곡·다시 들어보세요·많이 들은 곡을 한 줄로(사용자 카드 선택 "한 줄로 합치기"): "최근·많이 들은 곡" 페이지 넘김 한 줄에
  최근 재생, 4주, 6개월, 전체 기간 순으로 곡을 중복 없이 최대 45곡. 다시 들어보세요의 앨범 표지 줄은 없어졌습니다.
- 홈 최근 재생 격자 갱신(사용자 2026-12-01 "플레이리스트 두개 더 틀었는데 최근 재생에 추가 안됨"): 스포티파이의 재생 기록 API는 곡이
  어느 정도 재생된 뒤에야 올라오고 앱은 2분 캐시를 씁니다. 그래서 앱이 본 재생 장소(`Player.playingSourceUri`/`contextUri`)를
  `HomePage.RecentSeen`(최대 8개, prefs `home_seen`)에 최신순으로 적어 격자 맨 앞에 두고, 새 장소가 재생되면 격자를 곧바로 다시 그립니다.
  API가 못 읽는 장소(개발자 앱의 스포티파이 자체 플레이리스트)는 재생 중에 본 이름과 표지로 보여 줍니다.

## 디자인 정렬: M3 Expressive + One UI (2026-12-01, 브랜치 `claude/project-thread-1dj7zq`, `nxjbhz`에서 나눔)

> 2026-12-01 15:43 사용자: "D빌드 다 ditch 하고 일반 빌드에 개선점 넣어". Siren D 빌드는 중단. 일반 Siren(`nxjbhz`)에는
> frosted 글래스(블러 1/4 크기, 하이라이트 없음, 절전 모드 평면 채움), 탐색 탭 앨범색 번짐(AlbumTint), 가사 줄 테스트 격리 수정만 남김.
> One UI 스위치, M3E 스프링, 캡슐/카드 토큰은 넣지 않음(Widgets.java는 Siren 것, 스위치·토큰 테스트는 기능과 함께 뺌).
> 아래는 D 브랜치 기록.

사용자 2026-12-01: "지금 재생 pill 곡률 one ui에 맞추기. 전체 디자인 m3e, 원ui 맞추는 서브 브랜치 열기. 유리라는건 리퀴드 글라스가 아닌
Frosted glass blur". `docs/DESIGN_PLAN.md`의 방향(플레이어가 아닌 화면은 One UI 모양, M3E는 색 역할·글자·스프링)을 따르고, 플레이어
(`NowPlaying`, U1 담당)와 메뉴(`GlassMenu`, U1 담당)의 모양은 건드리지 않았습니다.

값의 출처(2026-12-01 읽음):
- One UI: SESL 오픈소스 이식 `tribalfs/sesl-androidx`(Apache 2.0)의 `appcompat/res/values/dimens.xml`, `colors.xml`, 스위치 drawable.
  값만 옮겼고 코드·그림은 쓰지 않았습니다. 떠 있는 부품 반경 `sesl_figma_floating_component_background_radius` = 999dp(완전한 알약),
  카드·대화상자·메뉴 26dp, 버튼 18dp, 흐림 없는 표면 불투명도 0.88/0.92/0.96/0.98, 스위치 트랙 32×20dp·손잡이 20dp(2dp 테두리 + 16dp 채움).
- M3E: androidx compose material3 `tokens/ShapeTokens.kt`, `ExpressiveMotionTokens.kt`, `StandardMotionTokens.kt`(토큰 버전 41.1.19).

| 커밋 | 내용 |
|---|---|
| D0 | `Design.kt`: One UI 모서리·스위치·선 굵기, M3E 모양 단계와 스프링, 유리 단계. `Ui.spring(token, precision)` |
| D5 | `Glass`: 위쪽 반사광 그라데이션 테두리 삭제(리퀴드 글라스처럼 보임), 0.5dp 가는 선만. 흐림은 배경을 1/4 크기로 그려서 흐린 뒤 늘림(GPU 채움 1/16). 절전 모드·유리 끔·소프트웨어 캔버스는 0.96 불투명 표면. `Ui.gOutlineTop` 삭제 |
| D3 | 음악 막대·탭 막대 모서리 20dp 카드 → One UI 떠 있는 부품 알약(높이의 절반). 선택 표시도 알약. 태블릿 음악 막대 표지 왼쪽 여백 8 → 12dp(알약 끝에서 표지 모서리 간격 유지) |
| D3 | `Dock`, `Header` 스프링을 M3E 토큰으로: 움직임은 Expressive spatial(380, 0.8), 누름은 Standard spatial(700, 0.9) |
| D3 | `Widgets.Toggle`: Kyant0 리퀴드 토글 → One UI 스위치(뷰 크기 64×36dp는 그대로, 스위치는 끝에 붙음). `GlassSlider` 확장 스프링도 토큰 |
| CI | 이 브랜치는 `Siren D`(`io.github.ihaival.siren.design`)로 빌드: 통합 빌드 옆에 따로 설치(브랜치마다 CI 키가 달라서). APK 이름 `siren-design-debug-ci-<sha>.apk` |

테스트: `DesignTokensTest`(알약 반경, 카드 26dp, M3E 스프링 값, 스위치 그림). 로컬은 Maven Central 429로 Robolectric을 받지 못해 CI 결과로 확인.

- 2026-12-01 20:32 사용자 결정: 모든 디자인 요소는 스퀴클, 알약 없음(Siren D 포함). 음악 막대·탭 막대 알약 커밋을 되돌려 20dp 카드
  모서리로 돌렸고, 스퀴클 모양은 U1의 스퀴클 변경을 통합 브랜치에서 합쳐 받습니다.

- 2026-12-01 Siren D 탐색 화면(사용자 "그래", 코디네이터 제안): 맨 위에 재생 중인 앨범의 포인트 색(네 모서리 색 중 가장 선명한 색)과
  서브 색(색상이 가장 먼 색)을 낮은 불투명도(어두움 0.34, 밝음 0.24)의 부드러운 원형 빛 두 개로 깔고 380dp 안에서 배경으로 녹임.
  곡이 바뀌면 1.2초 동안 천천히 바뀜. 페이지 내용의 배경이라 스크롤과 함께 올라감(`AlbumTint.kt`, `Pages.ExplorePage`).

남은 일(다음 묶음 후보): M3E 글자 단계(강조 스타일), 목록·설정 묶음 카드의 One UI 여백, 버튼 18dp, 대화상자 26dp 확인, 색 역할(C1 결정 뒤).
- 홈 최근 재생 격자 전환(사용자 2026-12-01 "최근 재생 드로워 바뀌는 애니메이션 뭔데. 이거 두개씩 묶어 바뀌기로 했잖아"): 홈이 보여 준
  내용을 부분별로 기억해(`HomePage.shown`, 당겨서 새로고침하면 비움) 새 너비로 곧바로 다시 그릴 수 있게 했고(`rebuildsInstantly`),
  최근 재생 타일을 `Page.TILES`에 등록했습니다. 그래서 옆 패널이 열리고 닫힐 때 홈은 압축 시작에 다시 만들어지고 타일은 원래 칸에서
  새 칸으로 미끄러집니다(2×4 ↔ 4×2에서 두 개씩 함께 움직임, 폴더블 데모에서 승인된 분할 동작). 실기기 확인 필요.
- "Spotify 로그인 실패: rate limited"(2026-12-01 스크린샷, 홈이 로컬 화면으로 남음): 재시도 대기(Retry-After, 재시작 뒤에도 유지)는
  이미 지키고 있었습니다. 로그인은 토큰을 저장한 뒤 `/me`가 대기 중이라 실패로 끝나 화면을 다시 만들지 않았습니다. 이제 `/me`의 429는
  로그인을 막지 않습니다(프로필은 나중 호출에서). 홈 최근 재생은 API가 읽지 못한 장소(403/404)를 한 번만 묻고
  (`HomePage.UNREADABLE`), 대기 중 당겨서 새로고침은 보여 준 내용을 지우지 않고 그대로 둡니다. 같은 클라이언트 ID를 쓰는 앱 두 개(Siren,
  Siren D)는 요청 한도를 함께 씁니다.
- 검색 "hero"가 "불러오지 못했어요"(2026-12-01, 음악은 재생 중): 재생 명령은 대기 중에도 나가지만 검색 같은 조회는 Spotify가 정한
  대기(429) 동안 막히는데, 검색 화면은 이를 연결 문제처럼 보여 줬습니다. 이제 429면 "잠시 기다려 달라고 했어요, N초 뒤 다시 검색"을
  보여 주고 대기가 끝나면 같은 검색을 다시 합니다. 다른 거절은 메시지 뒤에 코드를 붙여(예: "(400 ...)") 원인이 보이게 했습니다.
- 로컬 파일 소스 아이콘(사용자 2026-12-01 "로컬 파일 재생 아이콘 아직 프리즘이더라"): 헤더의 소스 버튼과 소스 메뉴에 그리던
  `Icons.PRISM`을 Siren 마크(런처·알림 `ic_stat_siren`과 같은 모양)로 다시 그렸습니다. 테스트가 이름을 쓰므로 상수 이름은 그대로.
- 통합 플레이리스트·홈 개선(2026-12-01 제안 중 사용자 승인 "ㄱㄱ": 통합 1번, 홈 1·2번):
  - 공용 플레이리스트: 앨범·플레이리스트 화면 메뉴에 "공용 플레이리스트에 모두 추가", 플레이리스트 곡 메뉴에도 추가(다른 곡 메뉴에는
    이미 있었음). 곡에 ISRC를 저장. 재생할 때 기기 음악 파일이 없으면 Spotify의 같은 곡(ISRC, 없으면 곡명+첫 가수)으로, 로그아웃
    상태의 Spotify 곡은 기기 음악의 같은 곡으로 재생(`UnifiedPlaylist.sameSong/findLocal/findOnSpotify`, 테스트 `UnifiedMatchTest`).
    곡별 소스 표시는 이미 있었음.
  - 홈 최근 재생 격자에 공용 플레이리스트(`upl:`)와 기기 음악 앨범·아티스트도 들어감(`RecentSeen`).
  - 마지막 홈 바로 띄우기: 홈의 요청은 `Spotify.QUICK`/`getQuick`으로 저장된 마지막 답(메모리·디스크, 오래돼도)을 곧바로 쓰고 새 답을
    뒤에서 받음. 새 답이 다르면 맨 위에 있을 때 홈을 다시 그림(`HomePage.freshArrived`). 오프라인·429 대기 중에도 마지막 홈이 보임.
- 아티스트 화면 싱글·EP(사용자 2026-12-01 "아티스트 들어가면 앨범만 보여주고 싱글 ep 안나오는데"): 그룹별로 따로 묻고 받은 것을 묻은
  그룹의 줄에 넣던 방식이라, Spotify가 `album_group`을 빼고 그룹 구분 없이 답하면 싱글이 앨범과 이름이 겹쳐 버려졌습니다. 이제 아티스트
  본인 발매(`album,single`)를 끝까지(최대 100개) 페이지로 받고, 각 발매를 `album_group`, 없으면 `album_type`으로 앨범 / 싱글·EP 줄에
  나눕니다. 참여 작품·컴필레이션은 따로(최대 20개). 테스트 `artistPageShowsSinglesAndEpsByTheirOwnType`.
- 아티스트 디스코그래피(사용자 2026-12-01 "앨범이라도 돔투어 앨범이 있어야 하는데", "디스코 그래피로 합쳐"): 앨범(라이브 포함)·싱글·EP·
  컴필레이션을 "디스코그래피" 한 줄로, 최신순, 위에 칩(전체 / 앨범 / 싱글 및 EP / 컴필레이션, 있는 종류만). 전체에서는 카드에 "2023 · 싱글"처럼
  연도와 종류. 참여 작품은 따로 한 줄. 직접 목록이 24개보다 적으면 `artist:"이름"` 앨범 검색(최대 50개)으로 빠진 발매를 보충합니다
  (주 아티스트로 맞는 것만). 시장(market)은 넣지 않음: 사용자 토큰의 국가가 이미 적용됩니다.
  테스트 변경: `PrismUiTest.deviceMusicAndPlayerStyles`의 "싱글 줄(슬롯 1)이 그려짐" 확인을 "디스코그래피 줄에 싱글 및 EP 칩이 있음"으로
  바꿈(사용자 지시로 싱글이 별도 줄에서 디스코그래피 줄로 옮겨짐, 확인하는 내용은 같음).
- 스플릿을 펼칠 때 탐색 새로고침(사용자 2026-12-01 "스플릿 뷰 펼칠때마다 탐색탭 리프레쉬 되는건"): 옆 패널이 열리고 닫힐 때(창 크기
  변화가 아닌 인셋 변화) 페이지는 `Page.insetChanged`를 받습니다(기본은 전과 같이 `screenChanged`). Spotify 탐색은 다시 만들지 않고
  이미 보여 준 표지 카드의 크기만 새 너비에 맞춥니다(`ExplorePage.resizeShelves`). 자리 표시 카드, 줄이 첫 카드로 돌아가는 것,
  새로 불러오는 것이 없어집니다. 탐색이 앞에 있을 때도 같은 크기 맞춤을 부릅니다.
- 태블릿 하단바(사용자 2026-12-01 "큰채로 고정", "지금 재생중 바 우측 고정"): U1 스레드의 5251b8c·b1b0559로 이미 들어가 있었음. 테스트
  `tabletBottomRowHoldsTabsSearchAndMusicBar`의 패널 옆 확인이 아직 `tabletUi()`(페이지 영역)로 갈라 폰 막대를 기대하고 있어서, 같은 파일의
  `assertBottomRowBesidePanel`처럼 `d.tablet`(창)으로 가르게 고침(사용자 지시로 바뀐 동작, 태블릿 줄 확인 내용은 그대로).
  크기를 고정한 줄은 1000dp 창에서 넓은 패널 옆에 16dp보다 가깝게(약 6dp) 붙으므로, 그 확인도 `assertBottomRowBesidePanel`과 같이 "패널과 겹치지 않음"으로 맞춤.
- 아티스트 디스코그래피와 Spotify 일일 한도(2026-12-02 스크린샷: Vaundy 3개, "일부 발매만 표시됨 (QUOTA_EXCEEDED (30573s))"): 개발 모드 앱의
  하루 요청 한도를 다 써서 약 8.5시간 대기. 이제 (0) 요청 없이 이미 저장된 답(메모리·디스크: 보관함 앨범, 재생·많이 들은 곡, 검색, 다른 화면)에서
  그 아티스트가 주 아티스트인 앨범을 모두 찾아 먼저 보여 줌(`Spotify.albumsInCache`). 발매 목록·앨범 답은 12시간 신선, 2주 보관
  (`Spotify.staleMaxMs`, 다른 답은 전처럼 24시간). 검색 보충은 최대 20개로 줄임. 원시 오류 문구(코드, 초)는 화면에 보이지 않고, 대기 중이면
  "Spotify가 잠시 기다려 달라고 해서 일부 발매만 보여요"를 보여 줌. 다시 불러오기 탭이 대기 시간을 0으로 지우던 것은 없앰(일찍 다시 물으면
  대기가 길어질 뿐). 웹 플레이어의 내부 토큰을 쓰는 방법은 CLAUDE.md("남의 토큰 사용")에 걸려 쓰지 않음.
### 2026-12-01 17:0x Cider 비교 정렬 검토 (7b5a8db, CI 165개 중 14개 실패 = 기존 실패 그대로, 6개 건너뜀)
- 전체 창 커버: 너비 60% 상한과 위 64dp 여백을 없애고 좌우 24dp 안에서 남는 만큼 커짐. 위는 16dp(분할 복귀 버튼 구석에 닿으면 56dp). 가사 미리보기가 없으면 그 자리도 커버가 씀.
- 전체 창 한 칸에서도 제목·가수는 카드 왼쪽 정렬(Cider). ♡ · … 는 제목 줄 높이에 맞춤.
- 열린 질문: 폰의 ♡ · … 는 U1 4.3대로 재생 줄 양끝. 제목 줄로 옮길지 사용자에게 물음(바꾸면 4.3 관련 테스트 5개 수정 필요).
- gPhoneHasTheNewLayoutAndGLook 실패(01de3f0~f318d30)는 jank 스레드의 화면 주사율 변경 탓이었고 그쪽에서 629a297로 고침.


### 2026-12-01 17:1x 곡 정보 패널 추가 정보 (사용자 "다 넣고 빼보지 뭐")
- 리캡이 Spotify 곡도 기록(재생 상태에서 처음 보일 때 한 번). 로컬 리캡 페이지는 기기 곡만 셈(`summaryForSource(..., "local")`가 spotify: 항목을 뺌).
- 곡 정보 아래 새 카드(SongInfoPanel 슬롯 7~12): 곡 상세(발매일, 디스크·트랙, 길이, 19금), 레이블과 저작권, 나와 이 곡(재생 횟수, 들은 시간, 처음 들은 달, 마지막 재생, 최근 12개월 막대), 내 순위(리캡 이번 달·올해 곡/아티스트 + Spotify Top 4주·6개월·전체), 내가 많이 들은 이 아티스트 곡 Top 5(탭하면 재생), 앨범 진행도.
- 폰 ♡ · … 위치는 사용자가 "지금처럼 재생 줄 양끝"(U1 4.3 유지)을 골랐음.

### 2026-12-01 17:2x 기기 피드백 (가사 꼬임, 음량, 재생 띠)
- 전체 창에서 가사·대기열이 제자리에서 열릴 때 커버(썸네일)를 카드 위에 그림. 전엔 카드의 유리 흐림 아래에 그려져 흐린 덩어리로 보였음. 가사·대기열은 커버가 반쯤 줄어든 뒤 나타남.
- 음량 막대: 설정 > 플레이어 화면 "플레이어에 음량 막대" 하나로 모든 레이아웃에 적용, 기본 꺼짐. 예전 "올림, 음량"을 고른 사람은 켜진 것으로 봄. 꺼지면 전체 창 카드가 음량 줄만큼 짧아짐.
- 전체 창 재생 띠: 재생목록 제목 왼쪽, 출력 이름은 오른쪽 아이콘 옆, 한 줄. 둘 다 안 들어가면 출력 이름을 접고 아이콘만.
- 폰·옆 패널: 가사가 미리보기 줄에서 펼쳐지는 전환(둥근 창이 줄에서 전체로). 실기기 확인 필요.
- 재생 띠의 "replica"는 지금 재생 중인 앨범(컨텍스트) 이름. 1リッター分の愛をこめて가 replica 앨범 수록곡이라 맞는 값.
### 2026-12-01 18:2x 넓은 화면 분할 복귀 (사용자 "앨범커버/플레이어 왼쪽 가사/재생중 오른쪽 분할은??")
- 펼친 폴드·태블릿 전체 창: 가사·대기열을 열면 다시 왼쪽에 커버와 플레이어 카드, 오른쪽에 가사·대기열(3단계). `WIDE_INLINE = false`. 미리보기 줄에서 펼쳐지는 움직임(lyricsIn)은 그대로 씀. 폰·접은 화면은 제자리 펼침 그대로.
- 테스트: `fullWindowLyricsOpenInPlace`는 WIDE_INLINE이 꺼져 있으면 건너뜀(Assume). `inlineInsteadOfStage3`로 건너뛰던 3단계 테스트 6개는 다시 돎.
- 재확인: 재생 띠 끝 가사 버튼 제거(전체 창 lyricsBtn GONE), 재생 띠 모서리 One UI 캡슐(h/2)은 ff4a25d에 들어 있음.

### 2026-12-01 18:4x 가로 화면 Cider식 배치, 곡 정보 분할, 가사 들썩임, 배경
- 사용자: "가사 애니메이션 잘 했는데 뭐가 들썩이는 느낌 없애기", "배경 ... 너무 뜬금없고 ... 앨범까지 강한 블러", "돌렸을때 정렬 이상", "곡 정보는 스플릿뷰로 보게 전체화면 말고", "돌렸을때 앨범 왜 자꾸 작게 나와. 이거처럼 해줘 가사 안나올때도"(Cider 가로 화면 사진).
- 들썩임: 가사가 펼쳐지는 동안 뷰포트가 바뀌면 현재 줄이 스프링으로 따라 내려와, 다 펼친 뒤에 줄이 한 번 더 움직였음. 펼치는 동안과 끝에서 바로 제자리(`LyricsView.settle`).
- 배경: 넓은 화면(wide)에서는 Hi-Res 스펙트럼 워시를 그리지 않고 흐린 앨범아트만(배지는 그대로). 폰은 그대로.
- 가로 두 칸(`landStage` = twoCol && 가로): 가사·대기열을 열지 않아도 항상 분할 배치. 왼쪽 절반을 위에서부터 앨범으로 채우고 카드는 앨범 아래쪽 위에 겹침(전체 열 채우기 미러 설정일 때). 패널이 없으면 오른쪽 가운데에 실시간 가사 줄.
- 곡 정보: 넓은 화면에서 위로 밀기·띠에서 밀기 → 오른쪽 패널(`PANEL_INFO`)로 열림. 플레이어가 위로 밀려나던 방식은 `WIDE_INFO_PANE=false`로 남김.
- 테스트 변경: `fullWindowSwipeUpShowsTheSongInfo`가 "패널 없음, 플레이어가 위로 밀림"을 확인하던 것을 사용자 새 결정에 맞춰 "곡 정보 패널, 오른쪽 절반, 플레이어 제자리"로 바꿈.
- 이어서: 가로 분할의 앨범은 자르지 않음(원래 "커버 자르지 않음" 결정 유지). 반 칸 폭만큼, 창 높이가 모자라면 높이에 맞추고 옆은 흐린 앨범. 곡 정보 패널은 오른쪽 칸에 배치(측정·배치에서).
- 테스트 변경(사용자 새 결정): `threeStagePlayerOnTabletWindows`의 가로 두 칸 2단계 확인을 "패널 없이도 왼쪽 열 + 카드 제목"으로, `stage2CoverX`는 가로 두 칸이면 왼쪽 끝에서 시작하는 앨범의 중심.
- 테스트 변경: `fullWindowSwipeUpShowsTheSongInfo`의 띠 위치 확인을 가로 두 칸에서는 "카드는 왼쪽 절반, 띠는 오른쪽 절반"으로. 가로 분할에서 앨범이 반 칸보다 좁으면 앨범 오른쪽 끝이 흐린 배경으로 녹아듦.

### 2026-12-01 19:0x 넓은 화면 한 칸(펼친 세로·태블릿 패널) v4 시안 적용
- 사용자: "플레이어 플래토를 조금 눌러서 짧게 만들고 좌우도 조금 줄이자. 그리고 앨범 커버는 키우고 (가사가 약간 침범해도 ㄱㄱ) 상하 미러는 커버화면거 그대로, 좌우는 메인 컬러 두개쯤 그라데이션 블러" → 시안 v4(`/mnt/project-files/wide-cover-mockups/`) 승인 "ㄱㄱ".
- `WIDE_COVER_V4`(한 칸 전체화면, 커버만 보일 때): 카드 좌우 각 38dp 좁게(띠도 같이), 줄 간격·여백 줄여 약 15% 낮게(아래 끝 고정). 커버는 상태바 바로 아래부터 부르는 가사 줄 위까지 정사각형, 모서리 각지게, 그림자 없음. 위아래 미러는 폰의 미러(`drawImmTop`/`drawImmRefl`, 옆 22% 페더). 양옆 배경은 커버의 주요 색 두 개(k-means 5, 흰색·검정 감점, 채도≥0.45, 명도 0.22–0.78) 대각 그라데이션 + 폰 어둡게(8/25/85%). 가사 줄 그림자 강화(넓은 화면).
- 시안의 "카드 안 내용 0.92배"는 아직 안 함(버튼 크기는 그대로).
- 카드 안 내용 0.92배(재생 버튼·작은 버튼·♡·…·제목·아티스트 글자)도 반영(`v4Scale`).

### 2026-12-01 19:2x 가로 미리보기 카드 오른쪽, 곡 정보 밀기 둔하게, 곡 정보 겹침 버그
- 사용자: "미리보기일때는 플래토 오른쪽인데 적용 안됨. 곡 정보 스크롤 반응 너무 민감함 플러스 버그"(4fd9135 스크린샷 3장).
- 가로 두 칸 미리보기(패널 없음): 왼쪽은 분할 때와 같은 큰 커버·미러·흐린 배경 그대로, 카드와 실시간 가사 줄은 오른쪽 칸(원래 2단계 자리). 패널을 열면 카드만 왼쪽으로 옮겨감(커버는 그대로). `landStage`가 sideK를 1로 고정하던 것은 되돌림.
- 곡 정보: 위로 72dp 이상, 거의 수직으로 밀어야 열림. 짧게 밀면 예전 방식(플레이어가 위로 밀리며 곡 정보가 전체를 덮음)이 여전히 돌던 경로가 있어 겹쳐 보였음 → 패널 방식일 때는 그 경로를 끔. 태블릿 분할(목록 옆 70% 패널)에서는 곡 정보 패널이 플레이어 영역 기준으로 오른쪽 칸에 놓이게 고침.
- 테스트: `threeStagePlayerOnTabletWindows`·`fullWindowSwipeUpShowsTheSongInfo`의 가로 두 칸 2단계 확인을 원래대로(오른쪽 칸 제목, 카드 아래 띠) 되돌림. 스와이프 테스트에 "40dp 살짝 밀기는 아무것도 안 열고 플레이어도 안 움직임" 추가.

### 2026-12-01 19:3x 가로 5:5에서 앨범이 반을 꽉, v4 미러 다시
- 사용자: "이거 5:5인데 실제론 5:5 아님. 앨범이 실제로 5를 잡고 블러가 그 밖으로 가게 할것" → 가로 두 칸에서 커버 오른쪽 12%가 반 칸 안에서 녹아들던 것을 없애고, 커버를 가운데 선까지 온전히 그린 뒤 커버 오른쪽 끝 10%를 좌우로 뒤집어 선 밖으로 이어 그리며 녹아들게(`drawLandBleed`).
- 사용자: "상하 미러 적용 이상함... 상하 미러는 커버 그대로 쓰고, 좌우로 반사하되 테두리부분만. 그후 앨범 주요컬러로 그라데이션 블러" → v4 한 칸: 위아래는 커버를 그대로 뒤집어 화면 끝까지(길이 방향으로 서서히 사라짐), 좌우는 커버 테두리 6%(최대 28dp)만 바깥으로 뒤집어 녹아들고, 그 밖은 두 색 그라데이션(`drawV4Mirror`).
- 사용자: "가사 배경도 이거 그냥 강한 블러 주던가 하자"(폰 가사 화면) → 가사 화면으로 넘어가는 만큼 Hi-Res 빛줄기·스펙트럼 물결(`drawImmHiRes`)을 걷어내고 흐린 앨범 배경만 남김.

### 2026-12-01 19:5x 태블릿 정렬, 위 반사는 상단바만, 가사 열면 플래토 접기
- 사용자: "태블릿 플래토 정렬 안맞는건 말 안해도 알지?" → 가로 두 칸: 분할에서 카드는 미리보기 때와 같은 폭으로 왼쪽 칸 가운데(양옆 여백이 오른쪽 칸과 같음), 오른쪽 칸의 띠·대기열 줄·곡 정보 카드도 같은 가장자리. 한 칸(v4): 커버·카드·띠를 한 폭으로(커버가 크면 카드를 v4 이전 폭까지 넓히고, 더 크면 커버를 그 폭으로).
- 사용자: "상단은 상단바만큼만 반사하고 하단 반사가 많아야해" → 넓은 화면(가로 두 칸, 왼쪽 칸 꽉 채우기, v4 한 칸)에서 커버는 상태바 바로 아래부터, 남는 높이는 아래 반사로. 폰은 다음 단계(반사 설정 정리와 함께).
- 사용자: "전체화면 가사 켜질땐 플래토 접자 ... 가릴때만 ... 플래토가 앨범을 가려서" → 가사가 옆 칸에 열려 있고 카드가 커버 위에 놓이면 카드를 제목 줄·진행 막대·재생 버튼만 남게 접음(시간·음질 배지·볼륨은 사라짐, 아래 끝 고정, 420ms). 카드를 탭하면 다시 펼침(패널이 바뀔 때까지).

### 2026-12-01 20:0x 반사 크기는 여유 공간 기준 자동, 설정 정리
- 사용자: "반사 비율 설정은 상하 여유공간을 보고 정해야 할거같은데", "상단 최소=상단바 두께고 증감에 따른 비율 변화는 너한테 맡긴다".
- 곡선(`NowPlaying.autoTopBand`): 위는 상태바(흐린 커버 띠)가 최소. 커버가 창 폭 그대로 들어가고 남는 높이(spare)의 1/3을 커버 위 반사 띠로, 2/3는 커버 아래 반사로. 위 띠는 상태바 3개 높이와 커버 높이의 60%를 넘지 않음. 남는 높이가 없으면 띠 없음(커버 12%까지 자르기, 그다음 양옆 흐린 여백). 넓은 화면(가로 두 칸, 왼쪽 칸 꽉, v4)은 위 띠 0(상태바만), 남는 높이는 모두 아래 반사.
- 설정: "위쪽 반사", "아래쪽 반사", "반사 높이" 행을 없앰(저장돼 있던 값은 읽지 않음). "반사 투명도"(한국어)는 실제로는 세기였으므로 "반사 세기"로 이름만 바꿈(값의 뜻은 그대로, 100%가 가장 진함). 반사 "사용 안 함"이면 v4 한 칸의 위아래·테두리 미러도 그리지 않음.
- 테스트 변경(사용자 새 결정, 기능 삭제): `reflectionSizesSettings`(위·아래 행 → 세기 행, 자동 크기 확인), `reflectionBuiltOnceWhileDragging`(위쪽 슬라이더 → 세기 슬라이더), `topReflectionBandHasRoom`(설정 배수별 띠 → 자동 곡선과 세 화면의 띠 상한), `immersiveSettingsRows`(반사 높이 값을 읽지 않음), `infoStageCoverStaysWholeWithoutReflection`("아래쪽 반사 0" 경우 삭제, Never만), 옆 패널 반사 테스트의 "기본 띠 ≥ 상태바 1.5배"를 "자동 띠 ≤ 상태바 3배"로, 띠가 10dp 미만이면 띠 거칠기 확인 생략.
- 테스트 변경(같은 결정): `topStackOrder`의 "상태바 영역은 커버 전체 색이 섞인 것(빨강 아님)" 확인 삭제(띠가 얇으면 상태바가 커버 윗부분을 비추므로 붉은 것이 맞음, 부드러움 확인은 유지), 위치 기준을 상태바 3배 → 실제 커버 위쪽으로. `phonePlayerCoverFillsTheTop`·`topStackOrder`의 "커버는 상태바 3배 높이에서 시작"을 "상태바 + 자동 띠(0 초과, 상태바 3배 이하)"로, `infoStageCoverAndColourBackground`·`infoStageShowsTheWholeCover`의 넓은 화면 위 띠 기대값을 0으로.

### 2026-12-01 20:2x 태블릿 가로 실기기 피드백(188a59a), 기존 실패 테스트 정리 시작
- 사용자(탭 S10+ 가로 스크린샷 3장): "볼륨 없애랬잖아 플래토 길어 미러 왜 안들어가 가사 확장했다고 앨범은 왜 작아져 미러 어디감". 원인: 가로 Cider식 배치(앨범이 왼쪽 반을 꽉, 미러)가 설정 > 전체 화면 미러 = "왼쪽 칸 꽉 채우기"일 때만 켜졌고, 기기는 "짧은 반사"였음 → 카드 위의 작은 앨범, 미러 없음. 고침: 가로 두 칸이면 설정과 상관없이 꽉 채우기. 넓은 화면 카드에는 볼륨 옵션이 켜져 있어도 볼륨 줄 없음(그만큼 카드가 낮아짐).
- 새 테스트 `tabletOnItsSideKeepsTheBigCoverWhateverTheMirrorSetting`(볼륨 켬 + 짧은 반사 설정에서 미리보기·가사·곡 정보 모두 같은 큰 앨범, 미러, 볼륨 없음, 가사 때 카드 접힘).
- 테스트 변경: `tabletTwoColumnsOnItsSideAndNoSplitUpright`·`infoStageCardAlwaysHoldsTheControls`에서 넓은 화면 볼륨 기대 → "볼륨 없음" 확인으로.
- 기존 실패 정리: `headerTitleStaysLeftOfTheHeaderPill`(패널 옆이 폰 UI면 제목 20sp, 테스트가 18sp로 고정돼 있었음), `pagesBesideTheSidePanelFollowTheirOwnWidth`(탭 S10+ 70% 패널 옆 30%는 폰 UI가 맞음: 사용자 "3대7 ... 전체화면 스타일" 결정), `gutterBackdropCrossFadesOnASongChange`(곡 전환 때 앞 커버를 prevBmp로 두는 지금 방식대로 테스트 설정). 앱 수정: 두 칸 미리보기 카드에서 진행 막대가 아티스트 줄과 4dp 겹치던 것(+4dp), 가사·대기열 뒤 흐린 커버 위 어둡게 하기를 고정 38%에서 커버 밝기에 맞춰(흰 줄 4.5:1, 흐린 다음 줄 3:1이 되게, 최소 38%·최대 88%).

### 2026-12-01 20:3x 폴드 펼친 화면 피드백(탭으로 곡 정보, 가사 칸, 대기열 가사 버튼, 분할 플래토)
- 사용자(폴드6 안쪽 화면 6장): "곡정보 터치로 올라와지는거 하지 말랬는데 아직 드럼 / 미러 이상함 가운데 블러때문에 가사 가려짐 약간 오른쪽으로 가게 하기(좌우 분할 경계 블러, 사용자 답 1번) / 다음 재생 표시중에는 가사로 넘어가는 버튼 표시, 가사/다음 재생 나와있을때 똑같이 스크롤로 곡 정보로 / 좌우 분할 플래토 너무 길다".
- 고침: 폰 재생띠(썸네일·띠) 탭은 이제 대기열(곡 정보는 밀어 올릴 때만, TalkBack 펼치기 동작은 그대로 곡 정보). 넓은 분할의 대기열 위 버튼 줄에 가사 버튼. 가사·대기열이 열린 상태에서 왼쪽 칸을 밀어 올리면 곡 정보, 대기열·가사는 끝까지 내린 뒤 더 밀면 곡 정보, 뒤로 가면 원래 칸으로. 넓은 가사 글줄 왼쪽 여백 8dp → 26dp(경계 블러 밖). 분할 플래토 빈 아랫부분은 327a27e의 볼륨 줄 제거로 없어짐(새 테스트가 카드 끝 ≤ 재생 버튼 아래 32dp 확인).
- 새 테스트 `foldSplitPanesSwipeToTheSongInfo`(750x872dp, 900x750dp).
- 테스트 변경: `songInfo...`(5190 근처)에서 곡 정보를 썸네일 탭으로 열던 곳 → `raiseSongInfo`(TalkBack 펼치기)로, 그 앞에 "탭은 대기열" 확인 추가.
- 327a27e CI: 183개 중 9개 실패, 전부 기존 실패 목록 안(새 실패 없음).
- 사용자(커버 화면): "나무위키 가사는 잘 작동함. 근데 가사 없어도 가사 나올부분 누르면 가사모드로 넘어가게". 고침: 가사 줄이 없을 때도 그 자리(줄 칸 아래 56dp) 탭 → 가사 화면("가사 없음" 표시). `currentLyricLineShowsBeforeOpeningLyrics`에 확인 추가.
- 미러(사용자 "미러 이상함", 폴드 가로): 커버 오른쪽 끝을 이어 그리는 번짐이 커버 높이에서만 그려져 커버 아래에서 딱 끊기는 밝은 사각형이 됐음 → 커버 아래 반사도 같은 폭만큼 오른쪽으로 이어 그려 위아래 한 덩어리로 녹게. 아래 반사 블러는 끝에서 배경 블러의 100% → 55%까지만(덜 흐리게).
- 사용자(커버 화면 스크린샷): "맨 하단 필 제스처랑 위치 겹치니 올리기". 원인: 기기가 내비게이션 바 인셋을 0으로 주고 제스처 핸들은 시스템 제스처 영역으로만 알려 줌. 고침: 폰 재생띠 아래를 max(내비게이션 바, 필수 시스템 제스처 영역)만큼 띄움.
- 사용자(폴드, 절전 모드): "절전모드 미러는 일부로 끄는건가? 이상하네 / 앨범 너무 위로 가있네. 상단바 바로 아래 붙어있는거 아니야? 여유 있으니 좀 줘도". 절전 모드에서 끈 건 원본 Prism의 자동 규칙이었음. 지금 미러는 곡마다 한 번 백그라운드에서 만들고 디스크에 두므로 그리는 비용이 작아 절전 모드에서도 유지. 넓은 화면 왼쪽 칸(세로 분할, 가로)도 남는 높이가 있으면 폰과 같은 autoTopBand만큼 커버를 상태바 아래로 내림(가로는 최대 40dp).
- 테스트 변경: `reflectionFollowsTheSetting...`(자동 + 절전 → 이제 켜짐), 배터리 세이버 방송 뒤 reflA 1, `tabletOnItsSideKeepsTheBigCoverWhateverTheMirrorSetting`의 "상태바 바로 아래" → "상태바 아래 8~40dp".
- `foldSplitPanesSwipeToTheSongInfo` 첫 실행 실패(뒤로 가기가 미리보기로 감) → 앱 수정: 가사·대기열에서 올라온 곡 정보는 뒤로 가기로 그 칸으로. `currentLyricLineShowsBeforeOpeningLyrics`: 가사 없는 곡 탭 확인을 테스트 끝으로 옮김(중간에 두면 뒤 단계의 재생 위치가 바뀜).

### 고정 규칙 (사용자 확정 2026-12-01, 바꾸지 말 것)
- **반사 비율 규칙**: 상태바 높이는 항상 비워 둠. 앨범을 뺀 남는 높이 F(상태바와 카드·아래 UI 사이) 중 위쪽 몫: 폰 세로와 폴드·태블릿 분할 1/3(위 1 : 아래 2), 커버 화면과 가로 1/2(1 : 1). 분할은 위쪽 최소 24dp. F < 48dp면 위는 상태바만, F 전부 아래 반사로. 아래 반사가 너무 얇으면 반사를 끄지 않고 앨범을 조금(최대 12% 잘라서) 줄여 최소 40dp 확보. 예외: 넓은 화면 분할의 앨범 크기 규칙(왼쪽 칸을 채우고 줄이지 않음)이 우선. 코드: `NowPlaying.autoTopBand`, `topShare`, `TOP_SHARE_MIN_FREE_DP`, `MIN_REFLECTION_DP`, `SPLIT_TOP_MIN_DP`.
- **플래토 폭 규칙**("플래토 크기는 앨범 좌우폭에 맞추는거야 외워"): 플래토(카드)는 모든 배치에서 위 앨범의 좌우 폭과 같고 같은 가장자리에 놓임. 앨범이 카드 최소 폭보다 좁을 때만 최소 폭으로 앨범 가운데에.
- 같은 묶음: 분할 카드 안쪽 여백 16 → 12dp("플래토 여백 너무 크지 않아? ... 좌우").
- 테스트 변경: `topReflectionBandHasRoom`의 곡선 확인을 새 규칙으로(1:2, 1:1, 48dp 미만 0, 분할 최소 24dp), 띠 "상태바 3개 이하" 상한 확인 제거(규칙에 상한 없음), 커버 화면 "아래가 위보다 많음" → "아래가 위보다 적지 않음"(1:1), 가로 미리보기 커버 위치 = 상태바 + F/2.
- **재생띠 위치 규칙**(사용자 "하단 필 우측으로 붙이지 말고 플래토 아래에 계속 두지? ... 좀 정해줘" → 결정): 넓은 화면 분할(가사·대기열·곡 정보)에서 재생띠는 오른쪽 칸이 아니라 왼쪽 칸 플래토 바로 아래 8dp에, 플래토·앨범과 같은 폭. 플래토가 접히면 접힌 플래토 바로 아래에 붙어 함께 움직임. 오른쪽 칸(가사·대기열·곡 정보)은 화면 아래까지. 폰은 그대로.
- 테스트 변경: `infoStageShowsTheWholeCover` 커버 위치 기대 s → s + stageBandH(고정 규칙), `foldSplitPanesSwipeToTheSongInfo` 가사 시작 위치를 창 좌표로(첫 실행은 부모 좌표를 써서 잘못 실패), 재생띠·카드·커버 폭 확인 추가.
- 93caaa7 CI: 새 실패 6개 정리. 앱 수정: 넓은 분할에서 앨범은 왼쪽 칸 폭을 항상 채움(카드가 올라간 만큼 앨범이 줄던 것, 경계 이음새 원인), 가로에서 커버 위 띠도 오른쪽으로 이어 그림(오른쪽 칸 위 어두운 홈). 테스트 변경(규칙 반영): `pausedPhoneCoverStaysEdgeToEdge`·`otherStylesAndLayoutsKeepTheirPlayer` 커버 위 = 상태바 + topBandH, `infoStageCoverAndColourBackground` 띠 = stageBandH, `infoStageCardAlwaysHoldsTheControls` 재생띠 = 카드 아래 같은 폭.
- 사용자("중간 블러 고칠거지? 아래 미러 고칠거지?", 태블릿 가로 예상 이미지): 가사·대기열 뒤 어둡게 하기를 화면 전체에 같은 세기로 깔던 것 → 넓은 화면에서는 분할 경계에서 0으로 시작해 커버 끝 번짐 폭 + 64dp에 걸쳐 차오르게(경계의 검은 번짐 제거). 아래 미러: 테스트 그림(아래쪽이 남색 띠인 커버)의 반사가 남색이라 비어 보인 것. 실기기 커버로는 반사가 보임(고정 규칙의 1:1 높이).
- 새 테스트 `bottomMirrorShowsWithADetailedCover`: 흰·빨강 체커 커버로 폰, 폴드 분할(미리보기·가사), 태블릿 가로(미리보기·가사)에서 커버 바로 아래 줄에 체커가 반사돼 보이는지(카드가 덮지 않은 곳) 확인, 사진 u1_mirror_check_*.
- 사용자("뮤직 가사 등등 블러에 안가려지지? 우측 안전영역을 조금 희생해도 됨"): 넓은 화면 분할에서 가사·대기열·곡 정보 칸이 경계 번짐에 걸리던 것. 고침: 어둡게 하기는 앨범이 녹아드는 폭(가로는 커버 오른쪽으로 이어 그린 10%, 세로 분할은 반쪽 안쪽 12%) 안에서 다 차오르게 해 경계 너머 밝은 세로 띠를 없앰. 오른쪽 칸은 번짐 끝에서 16dp 뒤에서 시작(`SEAM_CLEAR_DP`), 그만큼 오른쪽 여백을 8dp로 줄임(`paneInsetR`). 새 테스트 `rightColumnClearsTheSeam`(폴드 분할, 태블릿 가로 두 크기, 가사·대기열), 사진 u1_seam_clear_*.
- cd2317e CI 정리. 테스트 변경: `bottomMirrorShowsWithADetailedCover`의 reflA 확인은 넓은 미리보기에서 뺌(그 미러는 reflA 없이 drawWideMirrors가 그림, 픽셀 확인은 유지). `pausedPhoneCoverStaysEdgeToEdge` 두 번째 확인도 커버 위 = 상태바 + topBandH. `infoStageGapMeetsTheCoverWithoutASeam`: 가로에서 카드가 커버 아래쪽 위에 커버와 같은 폭으로 놓이므로(플래토 폭 규칙) 카드 자신의 가장자리를 경계로 잘못 잼 → 카드 위 줄까지만 재고, 그 줄이 80dp 이상인지 확인 추가.
- 사용자("모든 디자인요소 스퀘어클로 통일"): 필(높이의 절반 반경) 대신 접힌 하단 바 모양. 공통 규칙 `Ui.shapeR(w, h)` = 높이의 34%, 최대 20dp. 정사각형(둥근 아이콘 버튼)은 원 유지. `Ui.round(색, 40dp 이상)`(필 뜻)은 크기에 맞춰 반경을 정하는 `Ui.squircle`로. 바꾼 곳: 플레이어 아래 재생띠·액션 필, 곡 정보 탭, 가사 캡슐 렌즈, Sing 필, 헤더 아이콘 필, 그리고 Ui.round(…, 100)을 쓰던 칩·버튼·배지 전부. 하단 탭 바·뮤직 바(Dock)는 Siren D 디자인 스레드 담당이라 손대지 않음. 진행 막대·페이지 점·그랩 핸들 같은 선/점 표시는 그대로. 새 테스트 `pillsBecomeSquircles`.
- 사용자("커버 회전도 태블릿 처럼 만들기"): 폰·폴드 커버 화면 가로(640dp 이상, 가로가 세로의 1.5배 이상)는 한 칸짜리 가로 플레이어 대신 태블릿 가로와 같은 분할 플레이어(왼쪽 커버+카드+재생띠, 오른쪽 가사·대기열). `ScreenClass.phoneOnItsSide`, `splitPlayerWindow`, `twoColumnPlayer`에 포함. 더 좁은 짧은 창(분할 화면)은 기존 가로 플레이어 유지. 테스트 변경: `landscapePhonePlayerFitsTheWindow`는 옛 배치(커버 왼쪽, 컨트롤 오른쪽)를 확인하던 것을 새 배치 확인으로 바꿈(커버 왼쪽 끝·창 높이, 카드·재생 버튼·진행 막대가 왼쪽 칸 안, 가사·대기열 칸이 커버 오른쪽), 사진 u1_phone_side_*. 사이드 패널 테스트의 "가로 = 옛 가로 배치" 확인 → "가로 = 분할 플레이어". 새 테스트 `ScreenClassTest.phoneOnItsSideGetsTheSplitPlayer`.
- 기존 실패 정리 1: `backgroundPictures`(선명한 커버에서 다음 가사 줄 대비 2.8:1) → 앱 수정: 가사 뒤 어둡게 하기 목표 밝기 0.03 → 0.022(최대 0.88 → 0.9). `topStackOrder`(위 띠가 커버 쪽으로 더 빨개야 함) → 테스트 그림 변경: 빨간 윗부분 128px → 24px. 고정 규칙으로 띠가 낮아져 띠 전체가 빨간 부분만 반사하던 것이라 확인할 수 없었음(확인 내용은 그대로).
- 사용자 실기기 피드백(0fc87de, 스크린샷 6장·녹화 2개) 묶음:
  - 폴드 미리보기 미러("앨범커버에만 먹힌 좌우 블러를 모두 먹이기, 좌우 반사 짧음, 그라데이션 자연스럽게, 맨 바깥 블러"): 좌우 반사를 커버 옆뿐 아니라 위·아래 미러 옆까지 화면 높이 전체로, 폭 6%·28dp → 20%·120dp, 커버 작은 사본으로 그려 부드럽게(블러), 바깥은 두 색 그라데이션 대신 블러 커버 배경.
  - 가사 펼침 오른쪽 칸("배경 색이 없으니까 이상함"): 어둡게 하기 색을 검정 → 커버 색을 아주 어둡게 한 색(HSV 명도 0.13, 채도 0.55 이상).
  - 분할 플래토("너무 붙었음. 여유공간은 줄것"): 커버가 창 가장자리부터일 때 카드 양옆 16dp 여백, 커버 가운데. 테스트 변경: `foldSplitPanesSwipeToTheSongInfo`의 "카드 폭 = 커버 폭" → "커버 폭 − 여백 2개, 커버 가운데, 창 가장자리에서 16dp 이상".
  - 커버 화면 세로("플래토랑 필 바 조금 내리고 간격 좁히기"): 재생띠가 비켜 가는 제스처 영역을 최대 18dp로(`STRIP_GESTURE_MAX_DP`), 커버 화면 카드와 재생띠 간격 6dp 줄임.
  - 가사 미리보기 줄 바뀔 때 지나가는 그림자: 반투명 그림자 색은 글자 알파를 따르지 않아 사라지는 줄의 그림자가 그대로 올라가던 것 → 그림자도 같이 흐려지게(`NowLine.fadeShadow`).
  - 가사 전체화면 줄 넘김("너무 훅훅"): 스프링 160/0.9(약 0.35초) → 55/1.0(약 0.75초, 부드러운 시작, 튐 없음), 아래 줄들이 조금씩 늦게 따라오는 물결(`lagY`).












- 테스트 변경(같은 결정): `phonePlayerCoverFillsTheTop`·`topStackOrder`의 "커버는 상태바 3배 높이에서 시작"을 "상태바 + 자동 띠(0 초과, 상태바 3배 이하)"로, `infoStageCoverAndColourBackground`·`infoStageShowsTheWholeCover`의 넓은 화면 위 띠 기대값을 0으로.






### 2026-12-01 19:4x 나무위키 가사가 "문서 찾음, 0줄"로 나오던 것 (L1)
- 기기 진단(SPECIALZ): 차단은 아니고 문서는 읽었는데 가사를 못 꺼냄. 원인: 접기 상자를 `<details><summary>` 형태로만 찾았고, 접기 없이 "가사" 절에 바로(또는 표 한 칸에) 적힌 가사는 번역 쌍으로 읽지 않았음.
- 고침: 나무위키 접기 상자 `<dt>[ 가사 보기 ]</dt><dd>` 인식, 접기가 없거나 비면 "가사" 절의 줄을 순서대로 읽음, 표의 칸·행 끝도 줄 끝으로, 번역 배치 판정에서 번역 없는 짧은 영어 외침 허용(0.85→0.75). 진단에 "접기/절, 줄 수, 외국어·한국어 줄 수, 번역 배치 여부" 추가(문서 내용·URL은 안 남김).
- 테스트 4개 추가(`LyricsL1Test`): 절 안 표 칸(SPECIALZ 형식, 3줄+영어 2줄), dt 접기(美電球 형식), 한 줄에 한 행(1リッター分の愛をこめて 형식), 한국어 노래는 그대로 일반 가사. 실제 문서는 클라우드에서 namu.wiki에 접속할 수 없어 형식을 따라 손으로 쓴 HTML임.
- **가사 발음 규칙**(사용자 "가사 번역 규칙 추가. 발음은 sing 버튼 만들어서 눌렀을때만. sing은 노래가사 전체확장 모드에서만 표시되는 버튼"): 발음 줄은 기본으로 숨김. 가사 화면(전체 확장, 폰 가사 페이지와 넓은 화면 가사 칸)의 오른쪽 위에만 "Sing" 버튼, 발음이 있는 가사일 때만 보임. 켜면 발음 줄 표시(설정 키 `lyr_sing`, 기본 끔, 기억함). 번역 줄은 그대로. 미리보기 줄에는 버튼·발음 없음. 설정의 발음 켜기(`lyr_pron`)가 꺼져 있으면 버튼도 없음. 자동 테스트는 아직 없음(다음 묶음에서 추가).
- 사용자("번역 글씨 좀 키워줘 안보임"): 가사 번역·발음 줄이 14.5sp 고정에 지난/다음 줄 투명도 21~29%라 안 보이던 것 → 가사 줄 크기의 70%(폰 26sp → 약 18sp, 분할 22~26sp → 15~18sp), 밝기 현재 90%·다음 50%·지난 35%·싱크 없음 75%. 새 테스트 `translationLinesAreReadable`.

### 2026-12-01 21:2x 나무위키 다음 웹 가사 소스: Genius (L1, 브랜치 `claude/project-thread-l4tmo2`)
사용자: "나무위키 말고도 웹 가사들 좀 긁어봐. 어차피 캐싱 해두면 되는거잖아".
- 조사: 클라우드 세션과 웹 가져오기 도구 모두 후보 사이트(genius.com, lyricstranslate.com, vocaro.wikidot.com, thewiki.kr, librewiki.net, 일본 가사 사이트)에 접속하지 못했다. 그래서 구조를 알고 있는 Genius만 넣고, 나머지는 기기에서 페이지 구조를 확인한 뒤 판단한다.
  - Genius: 원문 가사가 거의 모든 곡에 있고, 일본어·영어 곡 다수에 사용자 한국어 번역(`translation_songs`, language `ko`)이 있다. 키 없는 웹 엔드포인트 `genius.com/api/search/multi`, `genius.com/api/songs/<id>`와 곡 페이지(`data-lyrics-container`)를 읽는다. 공식 API(api.genius.com)는 토큰이 필요하고 가사를 주지 않는다. **이용약관이 스크래핑을 금지한다** → 사용자에게 카드로 물었고 "한국어 앱에서 기본 켜기"를 골랐다(설정 안내문에 약관 내용 표시). 공개 배포(M4) 전에 다시 판단.
  - 다음 후보(미확인): LyricsTranslate(한국어 번역 있음, 약관·검색 경로 확인 필요), 보카로 가사 위키 vocaro.wikidot.com(원문·발음·번역 3줄, 주소 규칙 확인 필요), 더위키(나무위키 포크, 나무위키가 막힐 때 대안). 일본 가사 사이트(Uta-Net, J-Lyric, UtaTen)는 원문만 있고 약관이 복제를 금지해 제외.
- 동작(`LyricsGenius.kt`): 나무위키 다음, 기존 "다른 버전 가사"(loose) 다음에 묻는다.
  1. 다른 제공처의 가사에 한국어 번역이 없으면 Genius 번역 페이지를 원문 페이지와 구간([Verse 1] 등)별로 줄 맞춰 짝짓고, 짝을 가사 줄의 글자로 맞춰 입힌다(`applyNamuwikiPairs`). 1/4(최소 2줄) 미만이 맞으면 다른 곡으로 보고 아무것도 바꾸지 않는다. 출처 표시 "Genius · LRCLIB", 번역 출처 "Genius"(남은 줄을 기계 번역이 채우면 "Genius + 엔진").
  2. 어느 제공처에도 가사가 없으면 Genius 가사(싱크 없음)와 한국어 번역 줄.
  3. 이미 저장된 가사가 기계 번역이거나 번역이 없으면 실행마다 한 번 Genius에 다시 묻는다(나무위키 재질문 다음).
  - 제목이 로마자(Spotify)라 Genius의 일본어 제목과 안 맞을 때는 "가수 + 가사 한 줄"로 다시 검색한다(Genius 검색이 가사 본문도 찾음).
- 캐시: 찾은 결과는 가사 디스크 캐시(lyrics_v9)에 그대로 저장. Genius에 없던 곡은 `cache/lyrics_web_miss.json`에 적어 14일 동안 다시 묻지 않음(가사 캐시 지우기·제공처 설정 변경 때 비움).
- 진단: "가사 출처" 시트에 "Genius: …" 줄(검색 결과, 원문/번역 줄 수, 짝 수, HTTP 상태).
- 설정: 가사 제공처 목록에 Genius 스위치(나무위키와 lyrics.ovh 사이, 한국어 앱 기본 켬) + 안내문 3개 언어.
- 테스트: `LyricsGeniusTest`(10개, 가짜 응답). `PrismUiTest`의 제공처 개수 8 → 9로 바꿈(제공처 추가에 따른 갱신).
- [실기기] 확인 필요: 휴대폰에서 genius.com이 막히지 않는지(Cloudflare), 일본 곡·영어 곡에 Genius 번역이 붙는지. 안 붙으면 "가사 출처 > Genius" 줄을 알려 주세요.
- 사용자 가사 확장 사양서("Lyrics Expand Module 구현 명세", Compose 기준) + "cider 재 참조": Compose 금지 규칙에 맞춰 View로 같은 동작. Cider와 다른 점: 우리는 미리보기 줄이 사라진 뒤 가사가 따로 나타났고(중간에 끊김), Cider는 미리보기 줄 자체가 가사의 현재 줄이 되어 제자리로 이동·확대되고 나머지 줄이 그 줄에서 펼쳐짐. 바꾼 것: 공유 줄(`shareK`, `drawSharedLine`, `LyricsView.drawShared`)이 미리보기 위치·크기에서 가사 현재 줄 위치·크기로 이동, 다른 줄은 현재 줄에서 멀수록 늦게(줄당 7%, 최대 40%) 34dp 떨어져 나오며 나타남(`unfold`). 폰은 둥근 창 확장(420ms, 모서리 0~75% 구간에 0으로, 배경 어둡게 0~60%)과 함께, 넓은 화면은 커버 이동과 함께. 닫기는 같은 길을 거꾸로. 전환 중 미리보기 탭 무시. 새 테스트 `lyricsUnfoldOutOfThePreviewLine`. 독립 모듈 분리는 다음 단계.
  - 사양 8(곡 가드): 공유 줄이 움직이는 중에 다른 곡의 가사로 바뀌면 공유 줄을 바로 끝냄(`shareRes`). 사양의 뒤로가기(→미리보기), 사용자 스크롤 중 자동 스크롤 멈춤(`manualUntil` 3초), 줄 탭 이동(`Player.seek`)은 이미 있던 동작.
- 사용자("이거 가사 생각보다 안보임"): 폰 미리보기 줄이 커버 아래 밝은 미러 위에 있을 때 뒤 띠가 없었음 → 폰에서는 위치와 상관없이 부드러운 띠(가운데 55%), 번역 70% → 90% 불투명, 글자 그림자 6dp 40% → 8dp 60%.
- 사용자("이건 미러하니까 보기 좀 그런데", 인물 사진 커버의 아래 미러에 목·가슴이 거꾸로 보임): 미러를 그림이 아니라 색과 빛으로. 폰: 블러 곡선을 t^1.5(천천히) → 1-(1-t)^3(가장자리에서 빠르게), 선명한 시작 30% → 6%, 커버 줄을 2.2배 늘여 씀(`MIRROR_STRETCH`), 어둡게 하기도 같은 곡선이라 더 빨리 사라짐. 넓은 화면 v4: 위·아래 미러를 아주 작은 커버(가로 12px, 색과 빛만)로 그리고 가장자리 18dp만 선명한 커버가 빠르게 사라짐(`drawV4Flip`, `MIRROR_EDGE_DP`), 사라지는 길이 70%(`MIRROR_FADE_K`).
- 테스트 변경: `foldUnfoldKeepsStackScrollAndPlayer`의 3_folded_rotated(905x369dp)는 가로 폰 분할 이후(`phoneOnItsSide`) 두 칸 플레이어가 맞음 → 기대값을 두 칸으로. d841209 CI의 `lyricsPageGoesFullScreen`(접은 화면, 마지막 탭 4.4초 뒤 컨트롤이 이미 숨음)은 이번 묶음에서 새로 난 실패로 원인 확인 중.

### 2026-12-01 21:5x 로마자 제목 곡의 나무위키 문서 (L1, 사용자 "ado의 ibara면 등록명은 일본어라 못읽거든? 이거 좀 어케 해봐")
- Spotify는 제목을 로마자(Ibara)로 주는데 나무위키 문서는 일본어 제목(イバラ(Ado) 형식)이라 찾지 못했다.
- `LyricsTitle.kt`: 제목이 라틴 문자뿐이고 원래 제목으로 나무위키를 못 찾으면 원래 표기 제목을 찾는다. ① Genius(켜져 있을 때): "原題 (Romanized)" 꼴 제목에서 괄호 안이 이 제목이면 앞부분. ② NetEase, ③ QQ Music 검색: 같은 가수이고 제목이 가나·한자이며, 가나 제목은 읽는 소리(로마자·가나를 각각 한글로 바꿔 비교, `LyricsPron`)가 같거나, 길이가 2초 안으로 같은 곡. 찾은 제목으로 나무위키를 다시 묻는다.
- 캐시: 곡마다 `files/lyrics_titles.json`에 저장(못 찾음은 14일 뒤 다시). 다음부터는 저장된 제목으로 먼저 묻는다. 설정의 "가사 캐시 지우기"에서만 비운다.
- 진단: "가사 출처 > 나무위키" 아래에 "title: Ibara → イバラ (NetEase)" 줄.
- 테스트 4개 추가(`LyricsGeniusTest`): 읽는 소리 비교, 후보 고르기(다른 가수·다른 길이 제외), Genius 괄호 제목, 나무위키를 일본어 제목으로 다시 묻기. 실제 Ado "Ibara" 문서 이름은 클라우드에서 확인할 수 없어 [실기기] 확인 필요.

  - 곡 가드는 가사 객체가 아니라 곡 id로 비교(가사를 열 때 같은 곡의 가사를 다시 불러와 공유 줄이 바로 끝나던 문제, b555879의 `lyricsUnfoldOutOfThePreviewLine` 실패 원인).
  - b555879·47df207 스크린샷: 폰·넓은 화면 모두 커버 아래 줄무늬가 그대로 보였음. 원인은 미러 블러 최대치가 약했던 것(아래 0.55, 위 0.6, 160px 띠에서 반경 9px 정도). 아래 1.5, 위 1.2로 올림. 예전 "폴드 미러가 너무 흐림"(아래 0.55로 낮춘 이유)과 반대 방향이라 최신 요청을 따름. 기기 디스크에 남은 예전 미러는 `MIRROR_LOOK` 키로 버림.
  - b7cfdc3 스크린샷: 폰은 색과 빛으로 바뀜. 펼친 화면 미리보기는 커버 아래·위에 미러가 두 겹(v4 미러 + 무대 미러, 무대 쪽은 옆이 딱 잘림)이었음 → v4 미러가 보이는 동안 무대 미러는 sideK만큼만(`skM`), v4 위·아래 미러용 작은 커버는 샘플링이 아니라 평균(`Blur.downscale`)으로.
  - 테스트 변경: `mirrorsAreBuiltOffTheUiThread`의 "새 워시" 확인 → 전체 화면 플레이어는 Cider식 개편 뒤 워시를 만들지 않으므로 "새 배경(흐린 커버)"이 생겼는지와 워시를 만들지 않는지로 바꿈. 미러를 만든 커버를 `reflFor`에 기록(본 코드).

### 2026-12-01 22:0x 음질 배지는 실제 값만, NPU "비트퍼펙트 어시스트" 제거 (사용자 "그래", "비트퍼펙트 보정 기능 빼지? 그거 누르면 Eq랑 잡다한 설정 나오고")
- 배지(`AudioInfo`): 블루투스는 실제 코덱 설정(코덱 상태·HAL 값)에서 읽은 코덱·비트·샘플레이트만. 기기가 "지원하는" 최대치와 기기 이름(버즈3 → SSC-UHQ 24bit/96kHz로 올리던 것)은 더 쓰지 않음. 모르는 값은 표시하지 않음(기본 "AAC"도 없앰). USB DAC는 비트퍼펙트가 켜져 있을 때만 실제 형식, 아니면 "USB"만.
- 음원 품질(Spotify의 무손실/320kbps 등)은 Spotify API가 알려 주지 않아 넣지 않음.
- NPU "비트퍼펙트 어시스트"(칩셋 판정, 보정 프로파일, 상세 튜닝, 지원 칩셋 목록) 삭제: `NpuAudio.java`, 설정의 튜닝·칩셋 페이지, 디서·필터·크로스피드·모노(NPU에서만 쓰이던 값). Hi-Res 등급은 출력 값(24bit 초과, 96kHz 이상)과 실제 비트퍼펙트만으로 정함.
- 배지 누르면: 출력 상태, 이퀄라이저, 비트퍼펙트 재생(USB DAC가 있을 때), Hi-Res 빛 효과, "소리 설정 더 보기". 설정의 "비트퍼펙트 어시스트" 자리는 "소리" 페이지(신호 경로, EQ, USB DAC, 밸런스, 빛 효과)로 바꿈(클래스 이름 `BitPerfectAssistPage`는 테스트 때문에 유지).
- 지운 테스트(기능 삭제에 따른 정리): PrismUiTest의 SoC 판정 19개, 칩셋 이름·27종, NPU 파라미터·A/B 바이패스, ChipArtView 그리기, 칩 그림 24종, 칩셋 묶음, 스크린샷 79·9531a/b(지원 칩셋 페이지).
- 남은 것: 쓰이지 않게 된 bpa_/npu_ 문자열과 칩 그림 리소스는 아직 그대로(정리 제안).
  - 가로 폰 분할(`phoneOnItsSide`)이 1280x800dp 가로 태블릿까지 잡아 옆 패널 대신 분할이 되던 문제(`sidePanelHasTheTopStackSmoothMirrorsAndLyricLine` side1280 실패 원인) → 높이 480dp 이하만(`SIDE_SPLIT_MAX_H_DP`). 테스트에 1280x800 사례 추가.
- 사용자("가사배경 겁나 이상함", 밝은 커버): 폰 미리보기 줄 뒤 띠가 30dp 만에 55% 검정까지 올라가 위쪽 경계가 딱 보였음 → 줄 위 90dp부터 부드러운 곡선(smoothstep 7단계)으로 짙어지고 글자 아래 40dp에서 다시 0으로(카드 뒤), 경계 없음.
- 테스트 변경(미러 개편 반영): `reflectionReachesTheTitleRow` — 예전 미러의 불투명도(점 줄 0.6, 제목 0.3, 재생 버튼 0) 대신 Cider식 미러 기준(재생 버튼 뒤까지 그려짐, 점 줄에서 밝기 유지, 재생 버튼 옆이 커버 바로 아래보다 어두움). `reflectionIsSharpAtTheEdgeAndBlursWithoutSteps` — 더 이상 만들지 않는 reflBmp+seamBmp 대신 `drawImmRefl`로 그림, 규칙 (3) 계단 없음은 가장자리 24dp 안에서만 4dp당 45%까지(빠르게 흐려지라는 요청), 그 아래는 그대로 20%.
- 사용자("전체화면 이음매들 눈에 안띄게", 폴드 미리보기): 커버 아래 가로 1px 선, 커버 좌우 세로 선 → v4 미러가 커버 가장자리를 반 픽셀 덮도록(올림/내림한 경계 사이 틈). 옆 미러는 커버 옆 띠를 T~B로 맞춰 위·아래 뒤집은 띠와 틈 없이. 옆 미러 계단 → 작은 커버를 그냥 줄인 40px 대신 48px에서 살짝 블러(`Blur.soft`). 위아래 미러가 두 겹이던 것은 ffa09c8에서 정리.
- `lyricsPageGoesFullScreen` 원인: 커버 길게 누르기 판정(`flipPressGate`)이 터치를 먹으면 손을 뗄 때 컨트롤 숨김 타이머를 다시 걸지 않았음(앞선 터치 기준으로 일찍 숨음) → 그 경우에도 다시 검.
- 사용자("플래토 안 튀어나오게", 1안 선택): 가로 분할 미리보기에서 카드·필·가사 줄을 오른쪽 칸 안에(커버 번짐 끝 + 24dp ~ 창 끝 - 24dp, 최대 568dp, 가운데), 가사 줄 칸도 같은 가장자리(`LAND_COL_MARGIN_DP`). "카드 폭 = 커버 폭" 규칙은 커버 아래 카드에만 해당, 커버 옆 카드는 예외.
- 사용자("미러 이 세팅은 자연스러움이 너무 없어"): 커버 아래 경계가 선처럼 보이던 것 → 블러 곡선을 1-(1-t)^2로 완화, 선명한 시작 6% → 10%. 미러를 흐린 배경으로 녹이는 큰 개편(`MIRROR_MELT`)은 코드만 넣고 꺼 둠: 사용자가 목업(가장자리 늘이기 / AI 확장 / 하나의 흐린 배경)에서 고른 뒤 결정.
- 사용자("좌우 블러도 너무 계단"): 옆 미러용 작은 커버를 96px에서 반경 5px 블러(`Blur.soft`)로, 크게 늘여도 계단 없이.
- `backgroundPictures` 폴드 밝은 커버 다음 줄 2.81:1 원인: 어둡게 하기 양을 검정 기준 감마 추정으로 계산했는데 넓은 화면은 커버 색(명도 0.13) 베일이라 덜 어두웠음 → sRGB 값으로 베일 색 위에서 계산(최대 0.97).
- 사용자("플래토 이제 옵션이 아니라 기본", "전체화면 미러 선택창이랑 컨트롤 위치 선택창도 제거", "플레이어 버튼 뒤 동그란 배경 삭제"): 유리 카드(플래토) 항상 켬, 설정 3개(유리 카드, 전체화면 미러, 컨트롤 위치) 삭제(미러는 긴 미러, 컨트롤은 아래), 관련 문자열 3개 언어에서 삭제. 재생·이전·다음 버튼의 동그란 배경 삭제.
- 테스트 정리(삭제 기능): `playerChoiceCards` — 컨트롤 위치(아래/올림/올림+볼륨) 선택과 그 동작 확인 삭제, 탐색 막대(물결/선) 부분은 그대로 + 컨트롤 위치 항목이 없는지 확인 추가. `choiceCardsShareOneHeight` — 컨트롤 위치 줄 대신 탐색 막대·반사 줄로, "영어에서 두 줄 라벨" 확인 삭제(그 라벨이 컨트롤 위치에만 있었음). `tabletOnItsSideKeepsTheBigCoverWhateverTheMirrorSetting` — 미러 설정 저장 줄 삭제(설정 없음).
- 테스트 변경(가로 분할 결정 반영): `infoStageCoverAndColourBackground`의 w1280(landStage) "커버가 반쪽 오른쪽 끝(W/2)에서 녹아듦" → landStage는 커버를 끝까지 그대로 그리고 그 밖으로 커버 폭 10%만큼 거울로 녹아들게 바꿨으므로(사용자 "앨범이 실제로 5를 잡고 블러가 그 밖으로"), 녹아드는 끝을 `art.right + 커버 폭×0.10`에서 확인. w707은 그대로.

### 2026-12-01 22:2x Ibara 기기 확인 결과와 가사 직접 연결 (L1-H, 사용자 "이바라 나무위키 아닌데?", "일부 못찾아오는 노래들 내가 직접 후크할수 있게 해줘", "로컬파일들도 이 방식 하자. 인앱 브라우저(삼성 브라우저 호출)로 대체 가능?")

- Ibara: 기기에서 제목은 いばら(Genius)로 찾았고 나무위키 문서도 찾았습니다. 진단 창이 5줄만 보여 주어 いばら 조회 줄이 잘렸고, LRCLIB의 한 줄("もう この甘ったれた 浅い眠りに傷をつけてさ")이 나무위키의 두 줄이라 그 줄만 기계 번역이 붙었습니다.
  - `applyNamuwikiPairs`: 싱크 한 줄이 문서의 연속 2~3줄과 같으면 번역·발음을 이어 붙입니다.
  - 진단: 찾은 제목과 그 제목의 문서 조회를 맨 위에 두고, 11줄까지 보여 줍니다.
- 가사 직접 연결(`LyricsPick.kt`, `…` 메뉴 "가사 직접 연결"): 지시서 5.3의 가사 고르기에 사용자 요청을 더했습니다.
  - 제공처 후보(LRCLIB, NetEase, QQ, Kugou, Musixmatch) + Genius 페이지 후보, 검색어 수정.
  - 브라우저로 찾기: Custom Tab(삼성 인터넷이 있으면 삼성 인터넷)에 검색 결과를 열고, 툴바 버튼·메뉴 "이 가사 연결"이 페이지 주소를 앱으로 보냅니다(`LyricsPick$HookReceiver`, exported=false). 앱이 그 주소를 직접 다시 읽습니다. 나무위키·Genius만 받습니다(https만). 라이브러리 없이 Custom Tab 추가 정보 이름으로 엽니다.
  - 나무위키 문서 이름이나 주소 입력, 가사 붙여넣기(원문/발음/번역 3줄, 원문/번역 2줄 자동 인식).
  - 연결한 줄은 지금 곡의 싱크 가사와 맞으면 그 위에 번역을 붙이고, 아니면 연결한 가사를 그대로 보여 줍니다. 고른 가사(`LyricsPin`)로 저장되어 캐시를 비워도 남습니다. "자동으로 되돌리기", "이 곡은 가사 표시 안 함".
  - 로컬 파일은 가수·제목·길이(초)로 저장합니다(미디어 라이브러리 ID는 다시 스캔하면 바뀜).
  - 가사 출처 창에 "직접 연결: 나무위키 · 문서명"이 나옵니다.
- 지시서와 다른 점: 5.3은 후보 5곳만 적었지만 사용자 요청대로 Genius, 브라우저, 주소, 붙여넣기를 더했습니다. 2단계(U1 병합 뒤) 조건은 사용자 요청으로 먼저 했고 `NowPlaying.java`는 메뉴 한 줄과 진단 한 줄만 고쳤습니다.
- 테스트: `LyricsPickTest.kt` 7개, `LyricsGeniusTest.kt` 2개 추가.
- 실기기 확인 필요: 삼성 인터넷의 Custom Tab 버튼이 보이는지와 누르면 연결되는지.
- 테스트 정리(삭제 기능, "플레이어 버튼 뒤 동그란 배경 삭제"): `assertBleedLayout`(phonePlayerCoverFillsTheTop·bottomStripShowsWhereItPlaysFrom·gPhoneHasTheNewLayoutAndGLook·sidePanelHas… 공용)의 "prev/play/next에 둥근 배경이 있고 그려짐" → "둥근 배경 없음".
- 테스트 변경(사용자 1안 "플래토 안 튀어나오게"): `threeStagePlayerOnTabletWindows` 1280의 "오른쪽 열이 오른쪽 반 가운데(W×0.75)" → landStage는 커버 번짐 끝과 창 끝 사이 가운데. 코드: `LAND_COL_MARGIN_DP` 24 → 32dp (가사 줄이 칸 안 16dp에 있어 칸 자체가 번짐에서 16dp 떨어지도록, `rightColumnClearsTheSeam` w1400 실패 해결).
- 테스트 변경: `infoStageCoverAndColourBackground`의 "커버 아래 가장자리 안 흐려짐" 확인점이 카드 그림자(카드 아래 20dp) 안이면 카드 위로 옮김. `infoStageShowsTheWholeCover`의 "카드와 그림자가 창 아래까지" 확인은 카드가 미러를 덮는 경우에만(카드 위 그림자 때문에 볼 줄이 모자란 경우엔 해당 없음).
- 사용자(목업 비교, "B괜찮네. 기본은 C로 하고 인물 인식되면 B로"): 기본 C — 창 전체의 흐린 커버 배경 하나에 미러가 녹아듦(아래 미러는 길이 70%에서 사라짐, 위 미러는 전체 길이). `MIRROR_MELT` 0.7 / `MIRROR_MELT_TOP` 1. 커버 바로 아래 4%는 블러 없이 선명(`BLUR_HOLD`). B(인물이면 LaMa로 커버 늘리기, fp32 모델 APK 포함 — 사용자 "앱 용량 너무 아끼지 마")는 다음 묶음.

### 2026-12-01 F1 음악 앱 기본 기능 16개 (사용자 "1234568111516171819202529 나머지는 일단 보류", 브랜치 `claude/project-thread-k4jjv0`)
없는 기능 30개 목록 중 사용자가 고른 것만 만듦. 7, 9, 10, 12–14, 21–24, 26–28, 30은 보류.
- 1·5 페이드·크로스페이드(0–12초)·갭리스·일시정지 페이드: 기기 음악은 MediaPlayer 두 대(같은 오디오 세션, setNextMediaPlayer). 비트퍼펙트 켜짐이면 끔. 앱 안 Spotify는 겹칠 수 없어 끝 페이드아웃 + 다음 곡 페이드인.
- 2 수면 타이머(15–90분, 곡 끝에서, 마지막 8초 페이드). 3 이어폰 뽑으면 정지. 4 통화·안내 뒤 재개, 덕킹은 시스템 자동.
- 6 ReplayGain: 태그(ID3 TXXX, Vorbis, APE, MP4, Opus R128)를 읽어 곡/앨범 게인, 피크로 클리핑 방지. 0 dB 위는 못 올림. 고정 0.86 버그 수정.
- 8 기기 음악 대기열·위치 복원. 11 대기열을 Spotify 또는 통합 플레이리스트로 저장. 15 가사 글자 크기(0.8–1.5배).
- 16 가사 카드 이미지 공유, 17 링크 공유(open.spotify.com). 공유용 ContentProvider는 exported=false, 읽기 전용, cache/share만.
- 18 Last.fm·ListenBrainz 스크로블: 사용자 자기 키, SecureVault 저장, 호스트 2개만 허용. Spotify 곡은 기본 꺼짐(Spotify 자체 연동과 중복).
- 19 홈 화면 위젯, 20 앱 바로가기(검색, 좋아요, 기기 음악 셔플)·빠른 설정 타일.
- 25 보관함에 팟캐스트·저장한 에피소드·오디오북. 저장한 에피소드는 `user-read-playback-position` 권한이 필요해 SCOPES에 추가: 기존 로그인은 다시 연결해야 보임(안내 문구).
- 29 설정 백업·불러오기(저장공간 설정): 토큰·API 키·SecureVault 값·계정·client_id·대기열 상태는 내보내지도 받아들이지도 않음. 불러오기는 병합.
- 아직: 모노 스위치가 실제로 적용되지 않는 버그(감사에서 발견) 미수정, 추적 중.
- 테스트: `F1FeaturesTest`(Robolectric) 추가. 로컬은 Maven Central 429로 못 돌려 CI로 확인.
- 커버 채우기 B(사용자 "인물 인식되면 B로", ONNX Runtime·LaMa 승인은 그 선택으로): `CoverFill.kt` — 안드로이드 기본 `FaceDetector`로 얼굴이 있으면 LaMa(Carve/LaMa-ONNX fp32, Apache-2.0)로 커버 위·아래 여백을 늘려 그림(512 정사각 두 번: 위쪽, 아래쪽). 모델은 APK에 넣지 않고(사용자 "별도로 빼") 처음 필요할 때 Wi-Fi(비종량 네트워크)에서 한 번 내려받고 고정 SHA-256으로 확인. 결과는 앨범·크기별 캐시. 모델이 없거나 얼굴이 없으면 C. 그리기: 위 띠는 미러 대신 채운 그림, 아래는 커버 폭 60%까지 채운 그림이 미러 위로 녹아듦(`FILL_BELOW`, `FILL_FADE`). 의존성 추가: `com.microsoft.onnxruntime:onnxruntime-android:1.32.0`(Maven Central 최신, 2026-11-13). CI `lama-probe` 작업이 모델의 해시·입출력·연산자를 확인해 u1-shots `lama/probe.txt`에 기록 → 그 값으로 `MODEL_REV`/`MODEL_SHA256` 고정(고정 전에는 내려받지 않음).
- 새 테스트: `coverFillReplacesTheMirrorsWhereThereIsOne`(채운 그림이 있으면 커버 위·아래에 그것, 없으면 미러).
- 사용자("스플릿뷰 애니메이션 2종 이상함", 화면 녹화 2개): 열 때 페이지가 좁아지며 두 레이아웃이 겹쳐 보이는 크로스페이드, 닫을 때 패널이 사라질 때까지 페이지가 좁은 채 오른쪽이 검은 빈칸 → 끝나고 점프. 변경(`MainActivity.STILL_SPLIT`): 열 때는 지금 페이지 그대로의 정지 화면 위로 패널이 올라오고(그 아래서 페이지는 좁은 폭으로 미리 다시 만듦), 패널이 다 오면 정지 화면이 사라진 뒤 새 페이지가 나타남(검정 경유, 두 레이아웃 동시 노출 없음). 닫을 때는 시작하자마자 페이지가 전체 폭으로 다시 만들어지고 정지 화면이 곧바로 걷힘. 데모의 타일 이동 방식은 코드에 남김(`STILL_SPLIT=false`).
- 테스트 변경: `assertBleedLayout`의 "가사 줄이 제목 바로 위(20dp 이내)" → 플래토 기본(사용자 결정) 이후 카드가 제목 16dp 위에서 시작하고 가사 줄은 그 8dp 위("노래가사 미리보기 겹침")이므로 "제목 16dp 위 이하, 44dp 위 이상". `lyricsPageGoesFullScreen` — Robolectric 시계가 재생 시작 중 앞서 뛰어 4.4초 시점 확인이 실제로는 5.4초에 이뤄짐(진단: 마지막 탭 11176, 숨기 시작 16195 = 5019ms 뒤, 앱은 정상). 앱이 숨기기 시작한 시각(`chromeHideAt`)이 마지막 탭 5초 뒤 이상인지 확인 추가, 4.4초 확인은 시계가 그 시점 안일 때만. `infoStageCoverAndColourBackground` 커버 아래 가장자리 확인점을 카드 그림자 밖(카드 위 24dp)으로.
- 넓은 화면에서 커버가 두 자리 사이를 미끄러지는 동안(sideK 0~1) 미러를 매 프레임 다시 만들던 것 → 마지막 것을 늘려 그림(`infoStageShowsTheWholeCover` "not rebuilt while gliding" 8회 → 해결 기대).
- 미러 보정: 선명한 시작 띠의 마스크가 블러가 시작되는 지점(`BLUR_HOLD`)까지는 불투명(`reflectionIsSharp…` (2) 위로 갈수록 덜 선명해야 함), 녹아듦 그라디언트 32단계(`reflectionIsSmooth` 2차 차분), 카드가 가까운 짧은 미러는 전체 길이에 걸쳐 녹음(커버 폭 3/4까지).
- 테스트 변경(사용자 "3대7 플레이어 이상함 전체화면 스타일로"): `sidePanelHasTheTopStack…`의 side1280 — 태블릿 70% 패널은 전체 창 레이아웃(wide)이므로 그것만 확인하고 폰 레이아웃 확인은 side707에서만.
- LaMa 모델 고정(CI lama-probe 확인): Carve/LaMa-ONNX 리비전 c3c0c9e4…, `lama_fp32.onnx` 208,044,816바이트, SHA-256 1faef530…68d6, Apache-2.0, 입력 image/mask 512², 출력 0..255, CI CPU에서 2.5초. 이제 사람 얼굴이 있는 커버는 Wi-Fi에서 모델을 한 번 받은 뒤 B로 그림.
- APK는 64비트 ARM 네이티브만(ONNX Runtime이 네 가지 CPU용을 넣어 150MB가 되어 GitHub 100MB 제한에 걸림, 실기기 폴드6·탭 S10+는 arm64). 43MB.
- 테스트 변경: `lyricsUnfoldOutOfThePreviewLine` — Robolectric 시계가 앞서 뛰어 첫 16ms 단계에 이미 미끄러짐이 끝나 있음(진단: sliding true, sideK 1.0) → 미끄러짐 애니메이터를 중간(30/45/60%)으로 직접 놓고 확인. `reflectionIsSharp…` — 체커 한 주기(16줄)로 평균하던 것을 미러 늘림(`MIRROR_STRETCH`, 사용자 "이건 미러하니까 보기 좀 그런데")만큼 긴 주기로. `infoStageCoverAndColourBackground`·`infoStageShowsTheWholeCover` — 카드 아래 붙은 스트립(사용자 결정)을 카드와 한 덩어리로 보고 그 아래·옆에서 미러 확인, 덩어리가 창 끝까지 덮으면 볼 미러 없음.
- 새 테스트 `extremeAspectRatiosKeepThePlayerWhole`(사용자 "폴드8같은 극단적 화면비"): 21:9·22:9 커버 화면, 정사각·4:3 안쪽 화면, 가로·세로 8가지에서 컨트롤이 창 안, 버튼 안 겹침, 커버 아래 카드 = 커버 폭, 그림 `u1_aspect_*`.
- 극단적 화면비 확인(사용자 "폴드8같은"): 21:9·22:9 커버 화면 세로/가로, 정사각·4:3 안쪽 화면 세로/가로 8가지 그림(`u1_aspect_*`). 발견: 세로로 든 안쪽 화면(749x832, 720x960)에서 커버가 양옆 여백 있는 작은 정사각이 되는데 카드(플래토)와 컨트롤은 창 전체 폭 → 규칙 "플래토 너비 = 앨범 너비" 위반. 수정: 그 경우 카드·제목·탐색 막대·버튼을 커버 열 안에(`bleedColW/X`). 21:9·22:9 커버 화면은 카드가 창 양옆 12dp 안(폰 규칙)이라 그대로.
- 테스트 변경: `infoStageShowsTheWholeCover` 1280x600 — 가로 분할(landStage)에서는 커버 옆 틈이 커버를 거울로 이어 녹이는 부분(사용자 결정)이라 "틈이 부드러움" 대신 "커버 가장자리에서 이음매 없이 이어짐" 확인. `infoStageCoverAndColourBackground` — 카드 옆으로 옮긴 확인점이 커버 밖이면 확인 안 함. 미러의 블러 시작 지연 4% → 2%(`reflectionIsSharp…` (3) 24dp 이후 계단).


## Apple Music 비공식 연동 (2026-12-01, 브랜치 `claude/project-thread-l4xlmq` → CI 브랜치 `claude/project-thread-nxjbhz`)

- 배경: 폴드8 실기 테스터가 Apple Music만 씀. Apple 개발자 계정(연 $99)이 없어 공식 MusicKit 토큰을 만들 수 없음. 사용자가 프로젝트 채팅에서 "웹 버전이라도" 되는 비공식 방식을 개인 테스트용으로 받아들임(코디네이터 전달, 2026-12-01 23:25 KST 스레드 시작).
- **규칙과 다른 점(보고)**: `CLAUDE.md`·`PLAN.md`의 "남의 토큰 사용(Apple Music 웹 플레이어) 금지"와 "M2 보류"에 어긋나는 사용자 예외입니다. 그 대신 토큰을 페이지 밖으로 꺼내지 않습니다. Siren은 music.apple.com 페이지가 스스로 만든 MusicKit 인스턴스의 공개 함수(play, pause, setQueue, api.music …)만 부르고, 토큰·음원은 읽지도 저장하지도 않습니다. DRM 우회 없음(재생은 Apple 페이지가 WebView의 Widevine으로 함).
- 구조: `AppleMusic.kt`(숨긴 WebView, 브리지, 상태), `ApplePages.kt`(로그인 카드, 보관함, 최근 재생, 재생목록·앨범, 검색). `SpotifyWeb`과 같은 보안 수준: 최상위 이동은 https `apple.com`과 하위 도메인만, 보호 미디어(Widevine) 권한도 apple.com에만, 브리지는 세션 nonce가 맞는 호출만 받음. 페이지의 `navigator.mediaSession`은 막고 Siren의 미디어 세션이 잠금화면·알림을 맡음.
- UA: WebView 엔진 버전 그대로의 데스크톱 Chrome(Linux). MusicKit이 Android에서는 전곡 플레이어 대신 앱 연결로 빠지기 때문(같은 방식의 공개 Android TV 앱들 확인).
- 로그인: 소스 메뉴(오른쪽 위 소스 아이콘) → Apple Music → 로그인 카드. Apple 페이지를 전체 화면으로 띄우고 MusicKit `authorize()`의 Apple ID 창을 자식 WebView로 그 위에 띄움. 로그인되면 저절로 닫힘. 로그인은 페이지 저장소에 남아 다음 실행에도 유지.
- 재생: 목록의 곡 → `setQueue`(재생목록·앨범은 그 묶음 그대로, 검색·최근 재생은 곡 목록). 플래토의 재생·이전·다음·탐색·셔플·반복, 좋아요(= Apple의 "사랑해요" 평가), 대기열 목록과 넘김 미리보기, 알림·잠금화면이 Apple 재생을 따름. 다른 소스(Spotify, 기기 음악)를 틀면 Apple은 멈춤.
- 가사: 곡 제목·가수·길이(카탈로그 곡은 ISRC까지)로 기존 가사 찾기를 그대로 씀.
- 빠진 것: 크로스페이드·잠자기 타이머 페이드(Apple 페이지 볼륨 미연결), 다른 기기로 보내기, Apple 라디오 외 스테이션 목록, 음질 배지(웹은 AAC 256).
- 테스트: `AppleMusicTest`(호스트 허용 목록, nonce, UA, 곡 변환, 대기열 형식). 클라우드 세션에서는 Maven Central 429로 로컬 실행이 막혀 CI에서 돌림.
- [실기기] 체크리스트(폴드8 테스터 또는 폴드6): 아래가 모두 되어야 완료로 표시합니다.
  1. 소스 메뉴에 Apple Music이 있고, 고르면 로그인 카드가 나옴
  2. 로그인 카드 → Apple ID 로그인(2단계 인증 포함) → 창이 닫히고 보관함이 보임
  3. 보관함 노래를 누르면 소리가 남(30초 미리듣기가 아니라 전곡)
  4. 플래토의 재생/일시정지, 다음/이전, 진행 막대 끌기, 좋아요
  5. 앱을 나가거나 화면을 꺼도 계속 재생, 알림·잠금화면 조작
  6. 가사가 뜸
  7. 검색 결과에서 곡·앨범·재생목록 재생

- U1-fb (2026-12-01, aspect check fixes): stage-2 card alignment in `wideSlots` now runs on every stage-2 layout (was v4 only) so the
  plateau equals the cover width on upright 4:3 / square inner screens (w749x832, w720x960 had the card 196dp wider than the cover).
  Phone gutter column (`bleedColW`) only from 560dp wide, so 412dp phones keep the edge-to-edge layout (fixes the w412 title margin and
  prev/star overlap regressions from ff02c03). No test changes.
- U1-fb test changes (2026-12-01): `extremeAspectRatiosKeepThePlayerWhole` measures the cover at full size (undoes the paused
  0.86 `artScale` shrink; the test song is paused under Robolectric, so the drawn cover was 0.86 of its slot and of the card).
  `reflectionIsSmooth` failure message now names where the largest second difference is and saves a debug shot (diagnostics only,
  limits unchanged).
- 사용자 2026-12-01 ("반사를 왜꺼 반사 기본으로 만들어"): 반사 설정의 자동/항상/사용 안 함 선택을 없앰. 플레이어는 항상 반사(`NowPlaying.REFLECTION_PREF = "always"`, 저장된 값은 읽지 않음). 작은 커버(300px 미만)도 반사함. "반사" 제목·설명과 세기 슬라이더는 그대로. 문자열 `reflection_auto/always/never` 3개 언어에서 삭제.
- 테스트 정리(삭제 기능): `reflectionSettingInPlayerScreenGroup` — 3단 선택 확인 삭제, 선택이 없는지와 플레이어가 항상 반사하는지 확인으로. `reflectionIsBuiltOnceAndDrawnBelowTheCover` — Never 부분 삭제, 자동의 "120px 커버는 반사 안 함"을 "120px 커버도 반사"로. `topStackOrder` — Never 띠 확인 삭제(이전 실패 "the band is the wash"). 스테이지3 반사 테스트의 Never 블록 삭제. `reflectionSizesSettings` — Never 회색 처리/Always 복귀 확인 삭제. `infoStageCoverStaysWholeWithoutReflection` — Never 경우 루프 삭제(Always 부분은 유지).
- `reflectionIsSmooth` (second difference 5 across, at 274,1342: 112/114/111): since the mirrors melt into the blurred backdrop (C), the backdrop shows under the mirror's lower part; it was a 64px copy scaled ~34x, which bends at each source pixel on a busy cover. Backdrop now 128px across (`immBg`). Limits unchanged.
- `reflectionIsSmooth` again: the 128px backdrop did not change it (same 5 at the same pixel). The debug shot shows a 2px ±1 checker on a few rows of the melt: the strips' draw paint dithered pixels that `Blur.dither` had already dithered. `reflPaint` no longer has DITHER_FLAG (backdrop stays 128px). Limits unchanged.
- `reflectionIsSmooth`: with the double dither gone the mirror passes; the next check ("a top band to look at") had been hidden behind it and failed by one pixel (26px region, needed more than 26). Since the ratio rule the cover screen's band is 25dp, so 40% of it is exactly 10dp: the precondition is now ">= 10dp" (was "> 10dp"). The smoothness limits for the band (steps ≤ 6, second difference ≤ 4) are unchanged.

### 2026-12-01 사용자 피드백 묶음 (Siren D 폐기 후 일반 빌드에 반영)
- (a) "플레이어-미러 효과 이상한 블러(가사 강조때문에 생긴거) 원복": 폰 미리보기 가사 줄 뒤의 어두운 띠(5f61b50) 제거. 글자 그림자는 유지.
- (m) "곡정보 패널이 모든 정보를 상실함. 내 순위만 나온다": 요청 제한(429) 중이면 카드를 영영 안 불러오던 것을 대기 시간이 끝나면 다시 불러오게. 다른 소스(Apple Music·YouTube 등)로 재생 중인 곡은 Spotify id가 없어 카드가 안 나왔으므로 제목·아티스트로 Spotify에서 찾아 채움. (실기기 원인 확인 필요)
- (k) "sing을 누르면 현재 가사의 위치가 바뀜": Sing 전환 때 현재 줄의 화면 위치를 유지(위 줄들의 높이 변화만큼 오프셋 보정). 탭의 작은 움직임이 수동 스크롤로 잡혀 예전 오프셋이 남던 문제도 함께.
- (b) 비트/Hz 배지: 알약 배경·테두리 없이 시간 글자와 같은 평문(12sp). Hi-Res는 글자에 무지개. 탭하면 사운드 시트(그대로).
- (c) 이전·재생·다음 버튼 크게: 폰 재생 68→78dp, 이전/다음 56→64dp(커버화면 72/58), 와이드 카드 48/58→54/66dp.
- (d) 더보기 메뉴에서 앨범으로 이동, 아티스트로 이동, 좋아요 삭제.
- (f) 가사 싱크 미세조정(-/+0.25s)은 눌러도 메뉴가 닫히지 않고 현재 값이 갱신됨(`GlassMenu.Entry.stays`).
- (h) 컨텍스트 버그(빠르게 넘길 때 한 곡의 제목 + 다른 곡의 아티스트): 제목·아티스트 페이드가 늦게 끝나며 시작할 때의 곡으로 덮어쓰던 경쟁. 페이드는 항상 최신 곡으로 끝나고, 페이드 중에는 즉시 설정도 그 목표만 바꿈(`crossfade`/`setLabel`). 전송 아이콘도 키움(이전·다음 26→30dp, 재생 32→38dp, 폰 전체 34→40dp).
- (e) 전체 가사 Sing 왼쪽에 "Aa" 버튼: 가사 크기 −/+, 한국어 번역 켜기/끄기, 싱크 −/+0.25s(메뉴 유지), 가사 설정 페이지.
- (l) 넓은 화면 가사 옆에서 재생목록으로 가는 버튼("Aa" 왼쪽). 재생목록→가사 버튼과 같은 패널 전환.
- (n) "가운데 분할 블러 ... 앨범이 조금 넘어감. 약간 앨범이 작아지게": 가로 전체화면(landStage)의 커버를 왼쪽 위 기준 92%로(`LAND_COVER_SCALE`).
  - 대체(사용자 "반대로 가사쪽으로 블러를 보내. 앨범쪽은 가려지는거 없이 5를 모두 사용"): `LAND_COVER_SCALE` 다시 1. 커버의 녹아드는 가장자리(`landBleedW`, 커버 폭의 10%)를 커버 안쪽이 아니라 오른쪽(가사 칸) 위로 그림. 가로 스테이지뿐 아니라 세로 와이드 스테이지(카드·2단이 아닐 때, `outBleed()`)도 같음. 오른쪽 칸 내용은 번짐 끝 + `SEAM_CLEAR_DP` 뒤에서 시작.
- (o) 전체화면에서 앨범·아티스트로 이동(곡정보 카드, 아티스트 탭): 플레이어를 닫지 않고 스플릿으로 돌아가 왼쪽에 페이지를 엶(`leaveForPage`). 이미 스플릿이면 플레이어는 그대로.
- (g) 접기/펴기: 커버화면 플레이어에서 펴면 전체화면 플레이어(전에는 접기 전 스플릿으로 돌아감). 태블릿을 세웠다 다시 눕힌 경우는 전처럼 스플릿 복귀. 테스트 변경(설계 결정): `foldUnfold…`의 "unfolded again: side panel again"과 큐 시트 테스트의 "unfolded: the side panel again" 앞에 전체화면 확인 + `collapse()`로 스플릿 복귀를 넣음(이후 확인은 그대로).
- (p) "가사 전체화면 띄웠을때 맨 아래 컨트롤 버튼 필요함" + "커버화면만": 커버화면에서 가사 페이지가 전체화면이 될 때 이전·재생·다음은 숨기지 않고 아래에 남김(`KEEP_TRANSPORT`), 가사는 그 바로 위까지. 숨김 상태에서도 버튼은 바로 눌림. 테스트 변경(설계 결정): `lyricsPageGoesFullScreen` — 숨김 목록에서 prev/play/next 제외하고 남아 있는지 확인, 가사 끝을 "화면 아래"에서 "전송 버튼 바로 위"로, 컨트롤을 되돌리는 탭 위치를 재생 버튼에서 숨겨진 탐색 막대 자리로.
- 테스트 변경(설계 결정, 사용자 2026-12-01):
  - (g) 커버 화면에서 펼치면 전체 창 플레이어: `foldUnfoldKeepsPlayerStage`(큐), `foldUnfoldWithTheSidePanelBuildsThePageForItsWidth`, `sidePanelUsesTheNewLayout`(가사)에서 펼친 직후 "전체 창 + 패널 유지"를 확인하고 `collapse()` 뒤 기존 사이드 패널 검사를 그대로 함.
  - (p) 커버 화면 가사 전체화면에서 이전/재생/다음 유지: `lyricsPageGoesFullScreen` 접힘에서 늘어나는 높이 기준 100dp → 60dp(나머지 화면은 100dp 그대로, 접힘은 "재생 버튼 바로 위까지" 검사가 따로 있음), `fullScreenLyricsReachTheTop` 접힘의 아래 끝 기준을 화면 아래 → 재생 버튼 위.
- (p) 추가(사용자 "sing 이랑 기타 버튼도 그 위에 놓지?"): 커버 화면 가사 페이지에서 Sing·Aa(가사 설정) 버튼을 위가 아니라 가사 맨 아래, 이전/재생/다음 바로 위 한 줄에 둠. 컨트롤이 숨은 상태에서도 바로 눌림(`onTransport`). 테스트 `lyricsPageGoesFullScreen`에 "버튼이 재생 버튼 바로 위" 검사 추가.
- (q) "태블릿 모드에서 지금 재생중 바 좌측으로 이동시키지 말고 우측 고정": 태블릿 하단 줄에서 음악 바를 콘텐츠 영역 오른쪽 끝(여백 16dp)에 고정. 나타나고 사라질 때도 오른쪽 끝에서 늘고 줄며, 탭·검색은 들어가는 한 가운데에 그대로. 테스트 `PrismUiTest`에 "오른쪽 끝 고정" 검사 추가.
- (q) 테스트 변경: `tabletBottomRowHoldsTabsSearchAndMusicBar`의 "줄 전체가 창 가운데" → "음악 바 오른쪽 끝(16dp), 탭·검색은 왼쪽에서 바와 겹치지 않게"(설계 결정).
- (r) "스플릿 뷰 펼칠때마다 탐색탭 리프레쉬": 화면 녹화에서 사이드 패널이 열리고 닫힐 때 페이지가 한 번 검게 비었다가 다시 나타남(정지 화면 → 검정 → 페이드 인, `fadeThrough`). 데이터를 다시 받는 게 아니라 이 검은 전환이 새로고침처럼 보인 것. 이제 다시 만든 페이지로 한 프레임에 바로 바뀜(검정·페이드 없음).
- (i) "스플릿에서 전체화면 플레이어로 전환 … 미러 좌우 블러 이상함. 전체화면 느낌, 좌우가 이어지도록"(펼친 화면 전체화면 플레이어): (n)으로 커버가 절반을 다 쓰고 번짐이 가사 쪽으로 이어짐. 707dp처럼 절반이 정수 픽셀이 아닐 때 커버와 번짐 사이에 보이던 1px 세로선을 없앰(번짐을 커버의 마지막 온전한 픽셀 기준으로 뒤집음, `bleedPivot`). 테스트에 "커버와 번짐 사이 선 없음" 검사 추가.
- (p) 추가(사용자 폰 스크린샷: Aa·Sing이 마지막 가사 줄을 가림): 버튼이 아래에 있을 때 가사 줄은 버튼 줄(46dp, `SING_ROW_DP`) 위에서 끝남. 테스트 `lyricsPageGoesFullScreen`(접힘: 가사 끝 = 재생 버튼 위 − 버튼 줄, 가사가 버튼 위에서 끝남), `fullScreenLyricsReachTheTop`(접힘 아래 끝 기준에서 버튼 줄만큼 뺌).
- 같은 스크린샷: 번역 줄에 "&lsquo;…&rsquo;"가 그대로 보임. `Lyrics.decodeHtmlEntities`에 따옴표·말줄임표 등 이름 있는 엔티티 추가, 이미 저장된 번역도 표시할 때 풀어줌. 새 테스트 `LyricsEntitiesTest`.
- (s) "미리보기 상태에서 플레이어 버튼 맨 아래로 내리기": 커버 화면 가사 페이지에서 컨트롤이 숨을 때 이전/재생/다음이 제스처 바 바로 위(12dp)까지 내려가고, 가사와 Aa·Sing 줄도 따라 내려감(`transportDrop`). 숨은 동안 누르는 위치도 따라감. 테스트 `lyricsPageGoesFullScreen`(접힘: 재생 버튼이 화면 아래, 기준은 그려지는 위치), `fullScreenLyricsReachTheTop` 기준 위치를 그려지는 위치로.
- (t) "버튼 크기 좀 더 커도 되지 않아?": 폰 플레이어 이전/다음 아이콘 30→36dp, 재생 40→48dp(커버 34→42, 카드 38→44), 버튼 영역 78→88dp / 64→72dp(커버 72→80 / 58→64).
- (u) "더보기에서 가사기능 빼야지": 더보기에서 가사, 가사 공유, 싱크 미세 조정, 시작점 맞추기, 가사 직접 연결, 가사 출처를 빼고 Aa 메뉴로 옮김. 가사 줄이 없을 때(Aa 버튼이 없음)만 더보기에 "가사 직접 연결"을 남김.
- (v) "아티스트 화면 전환 개 븅신같은거"(녹화: 플레이어를 열 때 아티스트 페이지가 넓은 배치의 왼쪽 절반으로 남아 있다가 패널이 다 열린 뒤 좁은 배치로 바뀜): 열기 시작할 때 페이지가 바로 새 배치로 바뀌고, 패널이 덮어 올 오른쪽 부분만 이전 화면 사진이 남아 패널에 덮임. 끝에 다시 바뀌는 일 없음.
- (w) "아니 움직이는 애니메이션들 다 어디가고 이런거만 남았니?"(녹화: 정지 화면 방식 전환): 509c1ae의 정지 화면 방식(`STILL_SPLIT`)을 끄고 데모 방식으로 되돌림. 패널과 함께 페이지가 좁아지고 넓어지며 타일이 미끄러짐. 예전 문제(끝에서 정지 화면 아래 다시 만들며 두 배치가 겹쳐 보임, 닫을 때 검은 칸)는 페이지를 항상 시작 때 바로 다시 만들어서 피함(`squeezeReflowOwed` 경로 안 씀).
- 곡 정보 패널 복구 (사용자 12-02 "속정보 내용물이 왤케 줄었어?", "逆光 - replica -"에서 나와 이 곡·내 순위만 나옴): (1) 요청이 진행 중에 속도 제한에 걸리면 그 카드는 영영 빠졌음 → 기다림이 끝나면 다시 요청(`fetch`, 최대 3번). (2) Spotify id가 없는 곡을 찾을 때 제목의 " - replica -", "(Live)", "[...]", "feat. ..."를 빼고(`searchTitle`), `track:`/`artist:` 검색이 비면 일반 검색으로 한 번 더. 새 테스트 `SongInfoSearchTest.kt`.
- 스플릿 가사 전체화면 플레이어 (사용자 12-02 "스플릿 뷰에서도 가사 전체화면 아래쪽 플레이어 추가"): 커버 화면처럼 스플릿 오른쪽 패널의 가사 전체화면에서도 이전·재생·다음이 맨 아래로 내려가 남고, Aa·Sing은 그 위 줄로(`keepTransport()` = `!wide`). 넓은 전체 화면은 그대로 숨김. 테스트 변경(설계 결정): `lyricsPageGoesFullScreen`의 side707도 `keep` 쪽 기대값, `fullScreenLyricsReachTheTop`의 side707 아래 끝도 재생 버튼·Aa 줄 위까지.
- 가사 전체화면에서 버튼 눌러도 유지 (사용자 12-02 "이 상태에서 버튼 누르면 가사 전체화면 풀리는데 안그러게 수정. 버튼 위치에서 메뉴 나오게"): 아래에 남은 이전·재생·다음, Aa·Sing을 누르면 나머지 컨트롤이 돌아오지 않음(`dispatchTouchEvent`). 그래서 Aa 메뉴가 버튼 자리에서 열림. 테스트 추가: `lyricsPageGoesFullScreen`에 Aa 누름 후 전체화면 유지·메뉴 위치 확인.
- 가로 펼친 화면 앨범 위치 (사용자 12-02 "상단 미러 줄이고 앨범을 위쪽으로", "미러 로직 체크"): 규칙 점검 결과 어긋난 곳은 가로(`landStage`) 하나. 여유 높이를 카드 위까지가 아니라 화면 맨 아래까지로 셌음 → 카드 위까지로(규칙 문구대로). 카드가 앨범 아랫부분을 덮는 폴드 가로에선 여유 0이라 앨범이 상태바 바로 아래로. 나머지(상태바 확보, 폰·분할 1:2, 커버 화면 1:1, 48dp 미만이면 상태바만, 절전 모드에서도 켜짐)는 코드가 규칙과 같음. 테스트 변경(설계 결정): `tabletOnItsSideKeepsTheBigCoverWhateverTheMirrorSetting`의 여유 높이 계산을 카드 위까지로.
- 가사 배경 색 (사용자 12-02 "가사 배경 너무 어두워. 앨범색/보조색 블러 어디?"): 넓은 화면 가사 쪽 덮개가 앨범 가장자리 색 하나를 명도 0.13으로 깔아 거의 남색 단색이었음 → 위는 앨범 색, 아래로 갈수록 앨범의 가장 선명한 색(보조색)으로 바뀌는 세로 그라데이션, 명도 0.18로 밝힘(회색이어도 휘도 0.027, 다음 줄 3:1 기준 0.032 아래). 대비 테스트 `backgroundPictures`는 그대로.
- 스플릿 뒤로 가기 (사용자 12-02 "왜 탐색기 뒤로 가는데 스플릿뷰가 닫히지?"): 스플릿에서 뒤로 가기는 왼쪽 탐색기(검색 포함)부터 한 단계씩, 탐색기 첫 화면에서만 스플릿을 닫음. 새 테스트 `splitBackGoesBackInTheExplorerFirst`.
- 끝난 가사 포커스 (사용자 12-02 "끝난 가사 포커스 빠지는게 부자연 스러운건 그대로네", 녹화): 줄이 바뀌면 이전 줄이 크기 1.03→1, 흰색→흐림으로 한 프레임에 바뀌고, 새 줄은 한 번에 1.03으로 커졌음 → 줄마다 포커스 값(0..1)을 두고 시간 상수 120ms로 부드럽게 따라가게(`LyricsView.stepFocus`). 이전 줄이 빠지는 동안 새 줄이 같은 시간에 들어와 겹쳐 넘어감. 번역 줄 밝기도 같이.
- 스플릿 패널 끌어서 닫기 (사용자 12-02 "스플릿뷰 애니메이션 부자연스러움.탐색이 실시간으로 안움직임", "열고 닫을때 누르면 자동이 아니라 끌고가는거에 맞출수 있나?"): 패널을 아래로 끄는 동안 왼쪽 탐색 화면이 손가락을 따라 넓어짐(`MainActivity.splitDrag`, 다시 짓지 않고 폭만). 놓으면 닫힘/복귀가 그 자리에서 이어짐(`squeezePlayer`가 지금 여백에서 시작). 탭으로 여닫기는 그대로 자동. 끌어서 여는 동작은 아직 없음. 테스트: `splitBackGoesBackInTheExplorerFirst`에 반쯤 끈 폭 확인.
- 스플릿 패널 앨범·미러·플래토 (사용자 12-02 "미러 왜 자꾸 고장나는데 / 플래토 왜 저리 두꺼워", "앨범이 좌우 꽉 차야하는데", "작아지니까 그런거고", "플래토 높이를 좀 줄여야돼 지금 휑하잖아"): 원인은 커버 아래 요소(큰 재생 버튼, 72dp 띠)가 커질 때마다 폴드 스플릿 패널의 세로 여유가 모자라 커버가 "양옆 여백 있는 작은 정사각형"(gutters)으로 바뀌던 것. 그러면 미러가 빠지고 플래토가 앨범보다 넓어짐. → 스플릿 패널에서는 커버가 항상 패널 폭 전체(최대 12% 자르기), 모자라면 가사 줄·플래토 밑으로 이어짐(`coverFit`). 플래토 줄 간격도 패널에서 촘촘하게(전송 68→60, 시간 74→64, 제목 76→74dp; 68은 아티스트 줄이 진행 막대에 닿아 74로). 음질 배지: 시스템이 코덱·비트·레이트를 하나도 안 알려주는 블루투스는 배지가 사라졌음 → "Bluetooth"(USB/Wired)로 남김. 테스트 추가: `qualityBadgeShortensInSteps`에 블루투스 경우.
- 스플릿 가사 확장 애니메이션 (사용자 12-02 "스플릿뷰 가사 확장 애니메이션 이상한데서 나옴", 녹화): 확장 창이 창 전체(0..W)로 커지고, 화면 복사본(옆 탐색 화면 포함)이 창 가운데 기준으로 줄어들어 탐색 화면까지 같이 움직였음 → 패널 영역 안에서만 커지고 줄어들게(`drawRecorded`, 패널 왼쪽 P0로 자르기).
  - (n) 블러를 가사 쪽으로: `infoStageCoverAndColourBackground`, `infoStageShowsTheWholeCover`의 "오른쪽 가장자리에서 녹아듦" 검사 위치를 절반 경계 → 번짐 끝(`seamEndX`, 커버 오른쪽 + 폭 10%)으로. 색 차이 기준은 그대로.
- 가로 플래토 (사용자 12-02 "가로모드 플래토 확장축소에 의미가 없음 / 정보량 변동 없음*심지어 가려지는것도 없음", "가로모드시 플래토 오른쪽으로 보냈을때 폭이 달라짐-폭 좌든 우든 유지"): 가로(`landStage`)에서는 가사를 열어도 카드가 접히지 않고, 미리보기의 오른쪽 열 카드와 가사·곡 정보의 왼쪽 카드가 같은 폭(왼쪽 표지 폭, 오른쪽 열이 더 좁으면 그 폭에 맞춰 표지 아래 가운데). 띠도 같은 폭. 테스트 변경(설계 결정): `tabletOnItsSideKeepsTheBigCoverWhateverTheMirrorSetting`의 "가사에서 카드 접힘" → "접히지 않음, 미리보기와 같은 폭, 띠도 같은 폭, 카드 눌러도 안 접힘"; `foldSplitPanesSwipeToTheSongInfo`의 w900dp(가로) 카드 폭 기대값에 오른쪽 열 폭 상한.
- 전체화면 미러 (사용자 12-02 "전체화면 미러 이상함. 하단 미러 왜저래 좌우 미러도 너무 티나고"): 넓은 전체 화면(v4)의 위·아래 미러가 표지 아래쪽 1/6 전체를 평균한 색(테두리 안 그림 색이 섞여 갈색 띠)으로 이어져, 테두리를 그대로 이은 좌우 미러와 세로 경계가 보였음 → 위·아래 미러는 표지 가장자리 6% 띠만 평균한 색으로 이어감(`v4EdgeWash`). 좌우 미러는 표지 폭의 1/3(최대 200dp)에 걸쳐 녹고, 비추는 것은 표지 테두리 12%까지만. 테스트: 5aca89e의 `mirrorCarriesAFramedCoverOn`(액자 표지 위·아래 밝기 차 ≤24)이 아래쪽 27로 실패하던 것을 이 변경으로 맞춤(테스트 기준은 그대로).
- 가사 확장·축소 때 번역·발음 줄 (사용자 12-02 "가사 확장 축소 할때 한글 이상하게 움직임", 녹화 2개): 미리보기 줄에서 가사로 날아가는 현재 줄(`drawShared`)이 번역만 그리고 크기 1.03 포커스가 없어, 가사가 넘겨받는 순간 번역이 3% 튀고 발음 줄이 갑자기 나타났음 → 가는 동안 포커스 크기·번역 색을 가사와 같게 맞추고 발음 줄을 서서히 그림. 닫을 때는 가사 화면 복사본에도 현재 줄이 남아 날아가는 줄과 두 겹으로 보였음 → 닫기 직전에 현재 줄을 빼고(한 프레임 뒤) 복사. 테스트 변경 없음.
- 음질 배지 = 곡의 음질 (사용자 12-02 "비트레이트 정보가 아니라 블루투스 글자만 뜬다", "음질 말인데 파일 음질 보여줘. 코덱이랑"): Android는 일반 앱에 블루투스 코덱·비트레이트를 주지 않아 이름만 남았음 → 배지는 곡 자체의 음질(`SourceQuality.kt`). 기기 안 파일은 MediaExtractor로 코덱·비트·샘플레이트·비트레이트를 읽음(무손실은 비트/샘플레이트, 손실은 kbps 먼저). 앱 안 Spotify 웹 플레이어는 Spotify가 밝힌 웹 음질(프리미엄 AAC 256kbps, 무료 128kbps), Apple Music 웹은 AAC 256kbps. 다른 기기에서 재생 중인 Spotify는 그 기기 설정을 알 수 없어 예전처럼 출력 쪽 표시. 테스트 변경 없음(`badgeSteps`는 그대로, 테스트 환경의 기기 파일은 읽히지 않아 출력 표시로 돌아감).
- 소리 설정 시트 자세히 (사용자 12-02 "소리 설정도 좀 자세하게 넣기"): 곡 음질(근거: 파일 / 웹 플레이어 기준 / 재생 기기 설정을 따름), 출력(종류·알려진 코덱·비트), 휴대전화 출력(믹서 샘플레이트·버퍼), 미디어 볼륨, Hi-Res, 이퀄라이저(켜짐이면 프리셋 이름), 출력 기기 바꾸기(Android 14+ 시스템 출력 전환기, 아니면 블루투스 설정), 휴대전화 소리 설정, 소리 설정 더 보기. 문자열 3개 언어.
- 플래토 버튼 (사용자 12-02 "추가 버튼은 더보기에서 독립해서", 코디네이터 제안에 "그래", "더보기 메뉴를 세로 삼점으로 만들어서 공간차지 최소화"): 폰 플래토는 재생 줄 왼쪽 끝 추가(+), 오른쪽 끝 하트, 더보기는 세로 삼점(⋮, `Icons.MORE_V`)으로 제목 줄 오른쪽 위. 제목·아티스트는 ⋮ 앞에서 끝남. 넓은 화면·가로 폰은 제목 줄 오른쪽에 + ♡ ⋮. 더보기 메뉴에서 추가 항목은 뺌. 테스트 변경(설계 결정): `ScreenChangeTest`의 폰 배치 검사(하트 왼쪽·더보기 오른쪽 → 추가 왼쪽·하트 오른쪽·더보기 제목 줄), 줄 메뉴 검사(더보기에 "공유 재생목록에 추가" 있음 → 없음, + 버튼 메뉴에 있음). 이어서 (CI 0f833fb): 제목 폭 −44dp(⋮ 터치 영역과 겹치지 않게), `storedPrismStyleIsIgnored`·`otherStylesAndLayoutsKeepTheirPlayer`·`fullScreenLyricsReachTheTop`·`sheetMorphLeavesNothingBehind`의 "재생 줄 끝의 …" → "재생 줄 끝의 +".
- 스플릿 아티스트 창 (사용자 12-02 "스플릿뷰 아티스트 창 이상하게 움직임", 녹화): 스플릿이 열리고 닫힐 때마다 아티스트 페이지가 새 폭으로 바로 다시 지어져 두 열 ↔ 한 열 배치가 뒤바뀌고 목록에 로딩 표시가 잠깐 떴음 → 옛 배치에서 페이드아웃, 다시 지은 뒤(캐시에서 줄이 오는 동안) 페이드인. 두 열 배치가 그대로인 폭 변화는 다시 짓지 않음. 테스트 변경 없음.
- 재생목록 띠 고정 (사용자 12-02 "스플릿뷰 가사 띄우면 하단 재생바 옮기지 말랬잖아" → "재생목록 띠. 왜냐면 재생목록도 거기서 열리고 곡 정보도 거기서 열리잖아"): 넓은 화면에서 가사·재생 목록·곡 정보를 열어도 띠는 미리보기 때 자리와 폭 그대로, 플래토만 왼쪽 열로 감. 띠와 겹치는 오른쪽 창은 띠 위 8dp에서 끝남. (12-01의 "띠는 플래토 아래에 붙여 같이" 결정을 대신함.) 테스트 변경(설계 결정): `foldSplitPanesSwipeToTheSongInfo`, `infoStageCardAlwaysHoldsTheControls`의 "띠가 카드 바로 아래, 카드 폭" → "띠가 미리보기 폭 그대로, 카드보다 아래".
- 폰 미러 이어짐 (사용자 12-02 "미러 블러 관해서ㅡ 지금 너무 떠서 이어진다는 느낌은 아님"): 표지 아래 미러의 선명한 시작이 짧고(길이의 10%) 곧바로 블러로 넘어가 따로 떠 보였음 → 선명한 시작 20%, 블러 시작 4%부터(`SHARP_SHARE`, `BLUR_HOLD`). 테스트 변경(설계 결정): `infoStageCoverAndColourBackground`의 가로 w1280 "카드 옆 반사는 표지 노랑" 검사가, 카드가 좁아져(좌우 같은 폭) 표지 오른쪽 끝 미러의 어두워진 구간에 걸리므로 어두워진 노랑도 허용.
- 폰 앨범 위치 (사용자 12-02 "앨범 아트의 위치를 보기 좋게 선정해야 하는데, 지금 폴더블은 꽤 긴 편이라 일반 바형 폰에는 참고가 안될듯", "폴드 기준으로 말하면 조금 높은거같아"): 세로 폰의 표지 위 몫이 고정 1:2에서 남는 높이/폭 비율을 따라가게 바뀜(`phoneTopShare`). 남는 높이가 폭의 20% 이하(일반 19.5:9·20:9 바형 폰)는 1:2 그대로, 50% 이상(폴드 커버 화면처럼 긴 폰)은 1:1, 그 사이는 점점. 폴드 커버 화면에서 표지가 내려가고 표지 아래 빈 미러가 줄어듦. 테스트 추가: `topReflectionBandHasRoom`에 `phoneTopShare` 세 값. 또 `mirrorCarriesAFramedCoverOn`은 미러만 재도록 가사 미리보기 줄을 잠시 숨기고 잼(줄 글자 그림자가 표지 바로 아래에 있어 27 차이로 실패했던 것; 이 스레드에서 만든 테스트).
- 짧은 화면의 표지 폭 (가상 Fold8 검사 스레드, 커버 화면 10:16 475dp: 표지 413dp·플래토 450dp, 안쪽 스플릿 466dp 열: 표지 366dp·플래토 442dp): 높이가 모자라면 표지가 거터 사이 작은 정사각형이 되던 것을, 옆 패널처럼 어디서나 폭을 꽉 채우고(최대 12% 잘림) 남는 부분은 가사 줄·카드 아래로 이어지게 함. 테스트 변경 없음(`topReflectionBandHasRoom`은 거터가 없을 때의 조건을 이미 검사).
- 가사 미리보기 왼쪽 정렬 (사용자 12-02 "가사를 중앙정렬하지 말까 그냥?" → 코디네이터 제안에 "그래", "그러면 가사 미리보기 크기도 조금 조절"): 표지 아래 미리보기 줄·번역·다음 줄을 가운데에서 왼쪽 정렬로(가사 화면은 원래 왼쪽). 크기 22 → 20sp(길면 18, 16), 번역 16 → 15sp. 가사로 펼칠 때 왼쪽 끝이 그대로 이어짐. 테스트 변경(설계 결정): `lyricLineGrowsUpAndClosesTheDoorsWithoutLyrics`의 22sp → 20sp, 왼쪽 정렬 확인 추가.
- 미러 자리 없앰, 표지 최대 (사용자 12-02 "미러를 쪽 남기지 않아도 될거같은데. 자리가 없기도 하고 플래토 아래로 비쳐보이잖어", "메인화면 세로도 동일하게. 앨범 최대로 보여줘"): 휴대전화·커버 화면에서 표지와 최소 반사 40dp가 함께 들어가지 않으면 표지를 자르지 않고 폭 전체 정사각형으로 두고 가사 줄과 플래토 밑으로 이어지게 함(`coverFit`). 펼친 안쪽 화면 세로(v4 한 칸)도 표지를 창 폭 전체로, 상단바 바로 아래부터 그리고 플래토 폭 = 표지 폭(`wideSlots`). 테스트는 CI 결과를 보고 여기 적음.
- 짧은 화면 두 칸 가사 미리보기 (사용자 12-02, 커버 화면 가로 사진 "가사 잘리고 하는데 플래토 축소. 가사 줄 수 제한 넣어줘" → "정확히는 가로면 줄이는게 아니라 상하 사이즈를 보고 하자고"): 가로 여부가 아니라 높이로 판단. 카드 위에 가사 3줄 자리가 안 남으면 카드 줄 간격을 30dp 줄임(`SHORT_CARD_CUT_DP`). 가사 줄 영역은 상단바 아래에서 시작하고, NowLine은 높이에 들어가는 줄 수(`rowRoom`, 최대 3)만큼만 본문·번역·다음 줄을 보여 줌.
- 가사 화면에서도 음질 배지 유지 (Fold8 검사 스레드: 가사 열면 HI-RES 배지가 사라짐, 규칙 "음질 배지는 플래토에 항상"): 휴대전화 가사 페이지에서 배지가 시간 줄 가운데에 남음. 재생목록 시트가 올라올 때만 사라짐.
- 짧은 화면 보강 (사용자 12-02 코디네이터 피드백에 "그래"): 줄일 때 진행 막대와 재생 버튼 사이 빈 간격부터 30dp 줄임. 가사 미리보기는 부른 줄과 번역이 먼저, 다음 줄은 높이가 남을 때만. 짧을 때 아래 재생띠를 46dp로(`SHORT_STRIP_H_DP`).
- 휴대전화 가사 전체 화면의 … 위치 (사용자 12-02 "삼점메뉴 겹침. 가사 전체에선 맨 위로 보내자"): …가 제목과 함께 위 머리 줄 오른쪽으로 올라감(`moreDy`). Aa·Sing 칩과 겹치지 않음.
- 테스트 정리 (설계 결정): `washMeetsTheGuttersWithoutASeam`, `gutterBackdropCrossFadesOnASongChange`는 거터가 없어진 뒤("앨범이 좌우 꽉 차야") 거터가 없고 표지가 폭 전체임을 확인하고, 교차 페이드는 상단바 워시에서 잼. `reflectionIsSharpAtTheEdgeAndBlursWithoutSteps` (3)의 빠른 구간을 24dp → 32dp (미러 블러를 더 빨리 들어오게 한 사용자 결정 "너무 떠서").
- 펼친 안쪽 화면 세로 = 커버 화면 방식 (사용자 12-02 "메인화면 세로보기(길게)에서는 스플릿뷰, 태블릿전체화면 안쓰고 커버화면처럼 하면 어때?", 결정 카드에서 "폴드 안쪽 세로만" 선택): `ScreenClass.foldUpright` (가로보다 세로가 길고 1.45배 미만, 폴드6 707x823, 폴드8 704x933)이면 옆 패널 분할 없이 전체 화면, 휴대전화 플레이어(fullBleed). 탭 세로(약 1.6배)는 그대로.
- 가사 애니메이션 조정 (사용자 12-02 화면 녹화 "가사 야니메이션 추가 조정"): 녹화에서 본 것 ① 닫을 때 부른 줄이 약 0.5초 사라진 채 멈췄다가 애니메이션 없이 커버 화면으로 튐 ② 열 때 아래 줄이 부른 줄의 번역 위로 겹쳐 지나감. 고침: 닫을 때 한 프레임만 기다리고, 페이지 복사가 실패하거나 200ms 넘게 걸리면 튀지 않고 보통 전환(520ms)으로 감(`plainModeChange`, `SLIDE_COPY_WAIT_MS`). 펼칠 때 다른 줄이 미끄러지는 거리 34dp → 12dp(`UNFOLD_SLIDE_DP`).
- 끌어서 스플릿 열기 (사용자 12-02 "열고 닫을때 누르면 자동이 아니라 끌고가는거에 맞출수 있나?"의 여는 쪽, 코디네이터가 진행 요청): 스플릿 창에서 뮤직 바를 위로 12dp 넘게 끌면 패널이 손가락을 따라 열리고 옆 페이지도 같이 좁아짐(`Dock.onMiniDragStart/onMiniDrag/onMiniDragEnd`, `NowPlaying.beginOpenDrag/openDrag/endOpenDrag`, `MainActivity.splitOpenDrag`). 280dp가 끝까지. 놓으면 35% 넘거나 위로 빠르면 탭으로 열 때와 같은 움직임(같은 squeeze, 같은 곡선)으로 마저 열리고, 아니면 뮤직 바로 돌아감. 휴대전화 창은 그대로(24dp 끌면 열림).
- 자체 점검 0.9.53(폴드6 펼침 750x873) 반영: ① 가사·재생목록·곡 정보에서 "플래토 343dp, 표지 375dp" 실패는 표지가 창 끝에 닿을 때 플래토 양옆 16dp를 두는 사용자 규칙("플래토 너무 붙었음. 여유공간은 줄것")이라 점검이 이를 통과로 봄. 이 창은 5f6850b부터 휴대전화 방식이 됨. ② 소리 점검은 플레이어와 같이 곡 음질(SourceQuality)을 먼저 봄: "Bluetooth"는 곡 음질을 모를 때만. ③ 끊김: np.bg를 np.bg.stage / np.bg.moving / np.bg.art로 나눠 재서 다음 보고에서 느린 부분을 찾음.
- 가사 화면 머리 줄과 출처 줄 (사용자 12-02 "스플릿뷰 가사모드 맨 위에 그거 없다"): 가사 화면에서 컨트롤이 물러나도 맨 위 머리 줄(작은 표지, 제목, 아티스트, …)은 남고 가사는 그 아래에서 시작. 첫 가사 위에 출처 줄(`Lyrics.sourceLine`, 13sp, 가사와 함께 스크롤), 누르면 가사 정보(`lyricsInfo`).
- 플래토 = 표지 폭, 여백 없음 (사용자 12-02 폴드6 "플래토 작음"): 표지가 창 끝에 닿을 때 두던 양옆 16dp를 없앰. 테스트 `foldSplitPanesSwipeToTheSongInfo`의 여백 기대값도 정리, 자체 점검의 여백 예외도 되돌림.
- 테스트 창 크기 정리 (설계 결정, 결정 카드 "폴드 안쪽 세로만 커버 방식"): 분할·3단 플레이어를 검사하던 테스트의 707x823(폴드6 안쪽 세로), 750x872 창은 이제 휴대전화 방식이 되므로 같은 레이아웃이 남아 있는 707x700, 750x700 창으로 옮김(ScreenChangeTest 36곳, SirenForkTest 3곳). `ScreenClassTest`의 폴드6 안쪽 세로 분할 기대값을 false로, 새 테스트 `foldInnerUprightGetsTheCoverScreensPlayer`. `PrismUiTest.portraitFoldableUsesTabletLayout`은 700x820에서 휴대전화 플레이어(표지 폭 전체)를 확인. 새 테스트 `fold6DeviceSizesKeepThePlayerRules`: 폴드6 실제 크기 750x873/873x750(396dpi)에서 규칙 확인과 사진(u1_fold6dev_*).
- 휴대전화 플레이어(커버 화면, 폴드 안쪽 세로, 옆 패널)의 플래토도 양옆 12dp 여백 없이 표지(창) 폭 전체 (Fold8 검사 스레드 보고, 사용자 "플래토 작음"). 아래 재생띠도 같은 폭(`STRIP_IN_DP` 12 → 0).
- 가로 가사 화면 플래토 = 표지 폭 (사용자 12-02 폴드6 가로 가사 사진 "플래토 작음"): 가로(`landStage`) 3단에서 표지 아래 카드가 오른쪽 열 폭으로 좁아지던 규칙("폭 좌든 우든 유지")을 없애고 표지 폭과 같게 함. 미리보기의 오른쪽 열 카드는 그 열 폭 그대로(예외). 테스트 변경(설계 결정): `tabletOnItsSideKeepsTheBigCoverWhateverTheMirrorSetting` "가사: 미리보기와 같은 폭" → "표지 폭", `foldSplitPanesSwipeToTheSongInfo`의 가로 상한 제거.
- 남은 테스트 정리 (설계 결정, 1ee9c90 15개 실패): ① 머리 줄 유지 결정에 맞춰 `lyricsPageGoesFullScreen`(5초 뒤 숨는 목록에서 title 빼고 머리 줄이 남는지 확인), `fullScreenLyricsReachTheTop`(가사가 위 띠까지 올라가는 대신 머리 줄 아래에서 그대로 시작하는지 확인) ② 표지가 카드 아래로 이어지는 결정("앨범 최대로 보여줘")에 맞춰 `musicBarFullScreenButton…`(줄이 표지 아래쪽 위, 제목 위), `threeStagePlayerOnTabletWindows` 707과 `assertBleedLayout`(제목이 표지 아래 또는 표지 아래쪽 절반 위), `infoStageShowsTheWholeCover`·`infoStageCoverStaysWholeWithoutReflection`(파란 띠가 카드 밑이면 카드가 표지 발치를 덮는지 확인), `infoStageCoverAndColourBackground`(카드 가장자리 줄은 표지·번짐 경계 검사에서 제외), `mirrorCarriesAFramedCoverOn`(카드·띠와 그 그림자 밑은 미러 검사에서 제외) ③ 폴드 세로 결정에 맞춰 `SirenForkTest.unfoldedFoldableUsesTabletUi`(세로 펼침 크기는 휴대전화 플레이어), `PrismUiTest.deviceMusicAndPlayerStyles`(마지막 창이 690x841이라 표지 탭은 2단 플레이어에서만 패널을 엶, 커버 방식에서는 U1 4.5대로 무반응) ④ `reflectionIsSharp…` (1)은 2dp 근처 1dp 안의 가장 선명한 줄로(무늬 경계 줄 하나가 회색), 모서리 검사는 모서리 안쪽 8dp 점과 비교(그라디언트 표지).
- 테스트 정리 이어서 (설계 결정, 26594cd 3개 실패): `infoStageShowsTheWholeCover` 707은 표지 아래 미러 점이 카드 밑이면 건너뜀, `sidePanelHasTheTopStack…` side707은 표지가 컨트롤까지 내려와 미러가 안 보일 때 그 사실(표지가 정사각형 그대로 컨트롤까지)을 확인, `reflectionIsSharp…` (2)는 흐림이 시작되기 전 첫 32dp에서 무늬 주기 반올림으로 생기는 3% 출렁임 허용(그 뒤는 2% 그대로).
- 폴드 세로 단일 열은 길쭉한 안쪽 화면만 (사용자 12-02 03:14 "아예 스플릿뷰가 사라졌는데 / 폴드8처럼 세로로 길때만 없애라고", "일반 폴드는 쪼개 봐야지"): `ScreenClass.foldUpright`에 하한 `FOLD_UPRIGHT_MIN_RATIO` 1.25 추가(세로/가로 1.25 이상 1.45 미만). 폴드6 안쪽 세로(707x823, 750x873, 1.16)는 다시 좌우 분할, 폴드8 안쪽 세로(704x933, 1.33)만 커버 화면 방식. 테스트 변경(설계 결정): `ScreenClassTest` 폴드6 안쪽 분할 true·폴드8 false, `foldInnerUpright…` 폴드6 false·폴드8 true와 경계 사례, `PrismUiTest.portraitFoldableUsesTabletLayout` 2단 플레이어로 되돌림, `fold6DeviceSizesKeepThePlayerRules` 750x873은 2단, 커버 방식 검사는 704x933에서. 707x700으로 옮긴 테스트들은 그대로 둠.
- 스플릿에서 하단바 고정 (사용자 12-02 폴드6 가로 "5:5로 쪼개는데 하단바 왜이래", 태블릿 "하단바 위치 안바뀌게 고정하고 재생바 크기를 키워서 맞추기"): 태블릿 줄에서 재생바가 탭 옆 남는 폭을 모두 차지(상한 `MINI_MAX` 없앰)해서 탭은 왼쪽 여백에 붙고, 플레이어가 옆에 열려 재생바가 사라져도 탭은 그 자리에 그대로(가운데로 미끄러지지 않음). 새 테스트 `splitKeepsTheTabsInPlace`(873x750).
- 태블릿 분할 4:6 (사용자 12-02 "4:6이 적당한듯 37은 너무 가혹함"): `SplitRatio.TABLET_PANEL` 0.7 → 0.6. 테스트 변경(설계 결정): 1400x876 기대값 0.7 → 0.6.
- 폴드8 같은 긴 안쪽 세로 화면 정정 (사용자 12-02 04:14 "아니지 폴드8 메인같은 긴 비율에서 좌우 스플릿을 사용 안하는걸로. 전체화면은 사용"): `foldUpright`는 페이지 옆 분할(`splitPlayer`)만 끄고, 전체화면 플레이어는 커버 화면 방식이 아니라 원래의 넓은 화면 플레이어 그대로(`computeSlots`의 `!foldUpright` 제거). 테스트 변경: `fold6DeviceSizesKeepThePlayerRules` 704x933은 넓은 전체화면 플레이어, `SirenForkTest` 모두 2단 플레이어로 되돌림. `PrismUiTest.portraitFoldable…`는 이미 2단.
- 테스트 정리 (설계 결정): `sidePanelHasTheTopStack…` 줄은 표지 아래 또는 표지 아래쪽 절반 위, `infoStageShowsTheWholeCover` 1280x600에서 카드는 표지 아래쪽 70% 안에 걸침.
- 곡 제목이 플래토와 함께 이동 (사용자 12-02 폴드6 가로 녹화 "곡 제목이 플래토 있는걸 데려가지 않고 어디선가 솟아옴"): 2단(미리보기)에서 곡 정보를 카드의 큰 제목으로만 보이는 경우(`twoCol`, `cornersBelow`), 카드의 작은 제목(`infoTitle`)이 왼쪽 아래 구석이 아니라 큰 제목 자리에서 출발해 카드와 함께 움직이고, 큰 제목이 사라지는 순간(sideK 0.35) 바로 이어받음. 새 테스트 `titleTravelsWithThePlateau`(873x750, 미끄러지는 동안 제목 중심이 늘 카드 안).
- 곡 바뀔 때 표지 교차 (사용자 12-02 폴드6 가로 녹화 "미러 버그"): 넓은 플레이어에서도 표지가 열 끝까지 닿으므로, 이전 표지를 0.88로 줄이며 둘 다 반투명하게 섞던 방식 대신 이전 표지는 그대로 두고 새 표지가 그 위로 나타남(표지 안에 밝은 사각 테두리와 뒤 배경이 비치던 것 없앰).
- 폴드8 세로 가사 (사용자 12-02 결정 카드 "가사 전체화면"): 긴 안쪽 세로 화면(`foldUpright`)은 다시 휴대전화의 전체화면 플레이어(표지 폭 전체, 가사는 위 작은 머리 줄 아래 화면 폭 전체). 04:14 메시지("전체화면은 사용")는 당시 기기 빌드가 모든 세로 화면을 커버 방식으로 했던 것에 대한 정정으로 다시 읽음: 폴드6는 분할, 폴드8 같은 긴 화면만 커버 방식. 테스트 `fold6DeviceSizesKeepThePlayerRules` 704x933, `SirenForkTest`도 그에 맞춤.
- 화면 비율 모음 사진 (사용자 12-02 "조합 가능한 모든 화면 비율 예를 스크린샷 만들고 내가 응답할게"): 새 테스트 `screenMatrixPictures`가 폰, 폴드6, 폴드8, 탭 S10+의 18개 창(세로·가로·화면 분할 절반)마다 페이지, 재생바로 연 플레이어, 가사, 분할이면 전체화면과 그 가사까지 `u1_matrix_NN_*`로 번호 붙여 찍음. `infoStageShowsTheWholeCover` 1280x600은 카드가 표지 가운데를 덮으면 왼쪽 열 검사 대신 표지 윗부분이 카드 위로 보이는지 확인(설계 결정).
- `infoStageShowsTheWholeCover` 1280x600: 표지 오른쪽 끝 미러 이어짐 검사를 카드 위쪽 줄에서(카드가 표지 폭과 같아 가운데 줄에서는 카드 가장자리를 재게 됨, 설계 결정).
- 재생 띠 오른쪽 열로 (사용자 12-02 사진 17·51 "재생바 오른쪽으로 붙이기"): 미리보기의 띠가 창 전체 폭(한 열)이면 가사·재생목록을 열 때 오른쪽 열로, 같은 높이에서 창 폭 대신 오른쪽 열 폭. 옆으로 누운(landStage) 미리보기처럼 이미 오른쪽 열에 있으면 그대로. 테스트 변경(설계 결정): `foldSplitPanesSwipeToTheSongInfo`, 3단 카드 검사의 "띠는 미리보기 폭 그대로"는 한 열 미리보기에서 "오른쪽 열"로. 비율 모음 사진은 미러를 바로 만들어 찍음(기기에서는 뒤에서 만들어져 사진에 늦게 들어갔던 것).
- 넓은 전체화면 플래토 최대 560dp (사용자 12-02 결정 카드 "플래토만 최대 560dp", 사진 16 "전체화면 플래토 너무 늘어난것"): 한 열 전체화면(v4)에서 표지는 창 폭 그대로, 카드(와 미리보기 띠)는 `V4_CARD_MAX_DP` 560dp까지, 가운데. "플래토 = 앨범 폭"의 예외(미리보기). 자체 점검은 미리보기(panel 0)를 이미 예외로 보므로 그대로.

### 2026-12-02 14:3x 페이지 끝이 하단바 밑에 가려짐 (U1-fb)

- 보고: Fold8 에뮬레이터 실행에서 커버 화면 가로일 때 Apple Music 로그인 안내문 끝이 하단바 밑에 가려짐. 사용자도 설정 > 가사의 마지막 안내문에서 같은 현상을 봄.
- 원인 추정: 페이지 아래 여백(`MainActivity.bottomPadding` → `Dock.chromeHeight`)을 창 크기가 바뀌는 순간에 계산하는데, 그때 하단바는 아직 이전 창 크기라서 이전 배치 기준 여백이 남음.
- 수정: `Dock.onSizeChanged`에서 높이가 바뀌면 모든 페이지 여백을 다시 잡음(`MainActivity.padPagesForDock`). `chromeHeight`는 배치가 끝난 뒤에는 실제 탭·재생바 윗변보다 작게 잡지 않음.
- 테스트 추가: `ScreenChangeTest.pagesScrollClearOfTheBottomBar`. 폰, Fold8 커버 세로·가로, Fold6, Fold8 안쪽, 태블릿 세로·가로를 돌며 설정 > 가사를 끝까지 내린 마지막 줄이 하단바 위에서 끝나는지 확인함.

### 2026-12-02 14:4x 표지 아래 미러 양옆 얼룩 (U1-fb)

- 화면 예시 17번(Fold6 안쪽, 전체화면 + 가사)과 51번(태블릿 가로, 스플릿 + 가사): 왼쪽 칸을 채운 표지 아래 미러가 양옆에서 배경으로 녹아들어, 배경의 밝은 색이 얼룩처럼 보임.
- 수정: `NowPlaying.featherEnd`는 표지 옆에 여백이 있는 쪽만 녹임. 창 가장자리 쪽과 표지의 오른쪽 번짐이 가사 칸으로 이어지는 쪽은 녹이지 않음. 여백이 생기는 만큼 서서히 켜짐.

### 2026-12-02 15:0x 음질 표시에 블루투스 코덱·해상도, 무지개 옵션 (U1-fb)

- 사용자(14:56 KST, 스크린샷 "AAC 256kbps"): "aac 256부분, 블투 코덱(예상) 띄우기. 공간 여유 있으니 해상도도? 심심하니 무지개 옵션으로"
- 곡 음질 뒤에 이어폰 코덱을 붙임: 예) `AAC 256kbps 44.1kHz → SSC (예상)`. 연결이 코덱을 알려주지 않으면 갤럭시 폰 + 버즈는 SSC, 그 밖은 AAC로 추정하고 "(예상)"을 붙임(`AudioInfo.guessBluetoothCodec`). 연결이 비트·샘플레이트를 알려주면 함께 표시. 자리가 모자라면 짧은 단계로 줄어듦.
  (12-01의 "실제 값만" 결정을 사용자가 이번에 추정 표시로 바꿈. 추정은 항상 표시가 붙음)
- 해상도: Spotify·Apple Music 웹 스트림은 AAC 44.1kHz로 표시(공개된 값).
- 설정 > 사운드에 "음질 표시 무지개색" 스위치(기본 꺼짐): 켜면 음질 글자가 Hi-Res 때처럼 무지개로 흐름.
- 테스트 추가: `ScreenChangeTest.qualityBadgeNamesTheBluetoothCodec`.

### 2026-12-02 15:0x 플래토가 떠 있게 (U1-fb)

- 사용자(14:59 KST, 폰 스크린샷): "플래토 여유가 아예 없어지면 안돼지 떠 있어야지". 12-02 "플래토 작음" 뒤로 여백 0이라 화면 끝에 붙어 있었음.
- 플래토는 표지 폭에서 양쪽 8dp씩 안으로(`NowPlaying.PLATEAU_FLOAT_DP`): 폰, 왼쪽 칸 표지 아래(스테이지 3), 넓은 한 칸 전체화면(560dp 상한은 그대로). 아래 재생 막대는 화면 아래로 이어지는 시트라 그대로.
- 테스트 기대값 변경(사용자 결정): "카드 = 표지 폭" → "표지 폭 − 16dp" (`ScreenChangeTest` 4곳, `SelfTest` 판정, `SelfTestTest.plateauFloatingInsideTheCoverPasses` 추가).

### 2026-12-02 15:1x 전체화면 표지 크기, 가로 표지, 분할 띠, 가사 번역 튐 (U1-fb)

- "전체화면 앨범커버 너어어무 큼. 상하좌우 미러는 어디?": 넓은 한 칸 전체화면에서 표지도 최대 560dp로 가운데, 주변은 미러. 플래토는 그 안쪽 8dp씩.
- "우측 보낸 플래토 폭 작은거 여전함": 가로 화면에서 표지를 줄이는 방법(약 390dp까지)을 넣어봤다가 되돌림. 표지가 크게 바뀌고 "표지는 반쪽 폭 유지" 규칙과 부딪혀서 사용자에게 선택을 물음.
- 테스트 기대값 변경: 재생 막대가 오른쪽 칸에 있으면 "막대가 플래토 아래" 대신 "아래 끝이 같음"(`foldSplitPanes...`, `infoStageCardAlwaysHoldsTheControls`).
- "구분 바 우측에서 나오는거 거슬림 그냥 분할 후 나타나기만": 패널이 들어오는 동안 띠를 그리지 않고, 다 열린 뒤 제자리에서 페이드 인(`MainActivity.sideSlide`/`endSideSlide`).
- "원어가 두줄이면 번역이 튐": 가사↔미리보기 사이를 오가는 줄이 가사 폭에서 줄바꿈된 채 미리보기 자리로 와서, 미리보기(한 줄)로 바뀔 때 번역이 위로 튐. 오가는 동안 줄바꿈 폭을 미리보기 폭↔가사 폭으로 보간(`LyricsView.drawShared`, `rewrap`).

### 2026-12-02 15:2x 플래토 색, 재생 막대 한 줄 규칙, 아티스트 전환, 아래 정렬 (U1-fb)

- "플래토 뒤 컬러 그라데이션 더 세게": `PLATEAU_WASH` 2.2 → 3.4.
- "하단 지금 재생중 바 플리/재생 디바이스 ... 두개 다 합쳐서 한줄에 들어가면 한줄 안되면 디바이스가 작은 글씨": 폰 재생 막대에서 재생목록 이름과 출력 장치 이름이 한 줄에 다 들어가면 한 줄(장치는 오른쪽), 아니면 지금처럼 두 줄(장치가 위 작은 글씨). 테스트: `phoneOutputNameIsInTheStrip`에 한 줄 경우 추가.
- "아티스트 애니메이션 유동 이동으로": 분할이 열리고 닫힐 때 아티스트 페이지가 사라졌다 다시 나타나던 것을, 사진과 이름이 이전 자리에서 새 자리로 움직이고 나머지는 주변에서 페이드 인하게 바꿈(`DetailPage.insetChanged`).
- "플래토랑 재생중 바 정렬 아래로 맞추기": 재생 막대가 오른쪽 칸에 있을 때 왼쪽 칸 플래토의 아래 끝을 재생 막대 아래 끝에 맞춤.

### 2026-12-02 15:2x 다른 칸에 간 플래토 폭 (사용자 결정)

- 사용자: "플래토가 앨범과 다름 화면으로 갔을땐 1차 앨범보다 여유가 작으면 앨범폭과 동일 2차 여유가 앨범보다 크면 맞추기". 결정 카드에서 B "칸이 넓으면 칸에 맞춰 넓히기"를 골랐습니다.
- 가로 화면(landStage) 오른쪽 칸 플래토: 칸이 앨범 기준 폭보다 넓으면 칸 여백(32dp) 사이를 채우고, 좁으면 앨범 기준 폭을 칸 안에서 유지합니다. 이전 규칙 "폭 좌든 우든 유지"를 대신합니다.
- 테스트: `ScreenChangeTest`의 두 칸 확인에 "넓은 칸이면 칸을 채운다" 단정을 추가했습니다(약화 없음).

### 2026-12-02 15:2x 낮은 가로 화면에서 플래토 축소 (사용자 "이럴땐 플래토 축소를 쓰는거야")

- 폰 가로 분할에서 재생목록을 열면 플래토가 앨범을 거의 덮었습니다. 가로(landStage)에서도 플래토가 앨범 높이의 절반(`LAND_FOLD_SHARE`)보다 크면 가사·재생목록을 열 때 축소합니다. 태블릿·폴드처럼 높이가 넉넉하면 이전처럼 축소하지 않습니다("가로모드 플래토 확장축소에 의미가 없음" 규칙은 높은 화면에만 남습니다).
- 테스트: `landscapePhonePlayerFitsTheWindow`에 가사·재생목록에서 축소되고 앨범 절반 이하만 덮는지 단정을 추가했습니다.

### 2026-12-02 15:2x 미러를 자연스럽게 (사용자 "Cider와 다시 비교. 이렇게 자연스럽게 만들어")

- 비교 화면에서 Siren 미러는 커버 끝 행이 늘어나 세로 줄무늬처럼 번지고, 짧은 선명 구간 뒤에 블러 띠가 갑자기 시작했습니다.
- `MIRROR_STRETCH` 2.2 → 1: 커버 행을 1:1로 비춰 커버가 그대로 이어집니다(이전 결정 "이건 미러하니까 보기 좀 그런데"를 이 요청이 대신합니다).
- `blurCurve`: 빠르게 올라가던 곡선(1-(1-t)²)을 smoothstep 위주(75%)로 바꿔 블러가 천천히 시작해 점점 강해지고, 길이의 80%에서 블러가 다 찹니다(끝부분은 예전처럼 고른 블러. CI e3d7990의 매끄러움 테스트 실패로 조정).
- (CI 조정) `SHARP_SHARE`는 0.4로 늘렸다가 곡 전환이 느려져 0.2로 되돌렸고, 긴 띠 해상도도 160px 그대로 둡니다(넓히면 확대할 때 꺾임이 생김). `BLUR_HOLD` 0.04 → 0(완만한 곡선이라 따로 기다릴 필요 없음). 이전 메모: 선명 구간과 블러 구간이 넘어가는 곳이 보이지 않게 했습니다. `MIRROR_LOOK` 6으로 올려 디스크의 예전 미러는 다시 만듭니다.
- 테스트: `round2` 상단 스택 테스트의 커버 그림에서 파란 아래 띠를 4px → 10px로 바꿨습니다(늘림이 없어져서 같은 지점을 확인하려면 띠가 두꺼워야 합니다. 단정은 그대로).

### 2026-12-02 15:3x 인물 커버 확장 모델 설정 (사용자 "그거 어디서 받는데")

- LaMa 모델(약 200MB)은 인물 커버를 처음 재생할 때 Wi-Fi에서 몰래 받기만 했고, 받았는지 볼 곳이 없었습니다.
- 설정 > 저장공간에 "인물 커버 확장" 묶음을 추가했습니다. 상태(받지 않음 / 받는 중 n% / 받음 크기), 모델 받기(누르면 어느 망에서든 받음), 모델 삭제가 있습니다. 받는 곳과 SHA-256 확인은 그대로입니다(`CoverFill.downloadNow`, `deleteModel`, `progress`).
- 기능 추가는 사용자 질문에 따라 코디네이터가 진행을 요청했습니다(사용자 확인 대기). 문자열은 values / ko / ja 세 곳에 넣었습니다.
- 테스트: `storageShowsThePersonCoverModel`.

### 2026-12-02 15:3x 생성된 확장 인물 커버 관리 (사용자 "거기에 생성된 확장 인물커버 관리 넣고 재생성도 되게")

- 설정 > 저장공간 > 인물 커버 확장에 "생성된 확장 커버"(개수·용량) 항목을 추가했고, 누르면 목록 화면(`Settings.CoverFillPage`)이 열립니다.
- 커버마다 만들어진 그림, 이름(재생 중이던 곡의 앨범 · 아티스트, `<id>.label`), 용량과 함께 "재생성"(다음에 보일 때 새로 만듦, 재생 중이면 바로)과 "미러로 바꾸기"(`<id>.off`, 이 커버는 확장하지 않음)가 있습니다. 미러로 바꾼 커버는 목록에 남아 "다시 확장"할 수 있습니다. 위에 "모두 재생성", "모두 삭제"가 있습니다.
- `CoverFill.entries / forget / idOf / dir`, `get(..., label, ...)`을 추가했습니다. 문자열은 values / ko / ja.
- 테스트: `storageShowsThePersonCoverModel`에 목록·미러로 바꾸기·재생성·모두 삭제를 추가했습니다.

### 2026-12-02 16:1x 플래토 버튼 배치를 스포티파이처럼 (사용자 결정)

- 사용자: "버튼배치 스포티파이처럼 할까? +누르면 좋아요 하고 팝업으로 플리 추가 나오게 합쳐버려서 삼점 위치에 / 셔플, 반복 플레이어에 / 삼점 맨 위로" (스포티파이 스크린샷 참고, 시안 A/B/C는 모두 기각). 폰 플래토에 셔플·반복으로 갈 길이 없다는 지적에서 시작했습니다.
- ＋ 하나로 합침(`plusTap`): 좋아요가 아니면 좋아요를 누르고 재생목록 추가 메뉴를 엽니다. 좋아요가 된 곡은 ＋ 대신 체크(강조색)로 보이고, 메뉴 맨 위에 "좋아요 취소"가 있습니다. 기기 음악은 ＋(추가 메뉴)만. ♡(`star`)는 숨깁니다.
- ＋는 ⋮가 있던 자리(제목 줄 오른쪽 끝), ⋮는 플레이어 맨 위 오른쪽(상태 표시줄 아래, `placeMoreTop`). 폰·폰 가로·넓은 화면 모두 같습니다.
- 폰 재생 줄 양 끝은 ＋/♡ 대신 셔플·반복. 가사 화면·대기열 시트로 갈 때 다른 컨트롤과 함께 사라지고 돌아옵니다.
- 테스트(이 결정으로 기대값 변경, CI 5f1fe82에서 실패한 것): `assertBleedLayout`(♡·＋ 위치 → ＋는 제목 줄, ⋮는 맨 위, 셔플·반복은 재생 줄 끝), `otherStylesAndLayoutsKeepTheirPlayer`·`sidePanelUsesTheNewLayout`·`gPhoneHasTheNewLayoutAndGLook`(셔플 숨김 → 보임), `infoStageCardAlwaysHoldsTheControls`·`infoStageBoundaryDragsTo40And60`·`fullWindowSwipeUpShowsTheSongInfo`(카드 안 star/more → plus), `tabletTwoColumnsOnItsSideAndNoSplitUpright`(제목 줄 ♡ → ＋), `storedPrismStyleIsIgnored`·`fullScreenLyricsReachTheTop`·`sheetMorphLeavesNothingBehind`(재생 줄 앞 ＋ → 셔플), `PrismUiTest.deviceMusicAndPlayerStyles`(star → plus·셔플·반복). 확인 항목 수는 줄이지 않았습니다.
- 미러 끝부분 블러 `IMM_BOTTOM_BLUR_SHARE` 1.5 → 1.8(늘림이 없어져 끝부분에 더 촘촘한 줄이 비쳐 매끄러움 테스트가 5/4로 걸림).

### 2026-12-02 16:5x 한도 중 좋아요 실패 (사용자 "좋아요 누르니까 이러네")

- 원인: Spotify 개발자 앱의 하루 요청 한도(QUOTA_EXCEEDED, 429)가 다 찬 상태라 좋아요 요청이 거절됐고, 좋아요를 되돌리며 "문제가 생겼어요"를 띄웠습니다.
- 수정: 한도 중(또는 429)이면 좋아요를 되돌리지 않고 `pending_likes`에 저장해 두고, "한도를 다 썼어요… 약 n시간 뒤 보낼게요" 안내를 띄웁니다. 한도가 풀리면(앱을 다시 켜도) 차례로 보냅니다(`Player.queueLike / scheduleLikeFlush`). 기다리는 동안은 저장된 값을 좋아요 상태로 씁니다.
- 테스트: `likeWaitsForTheRequestLimit`.

### 2026-12-02 16:5x ＋는 앱 안 좋아요·재생목록만 (사용자 "그럼 저거 로컬 플레이리스트, 좋아요만 동작하게 하자")

- ＋의 좋아요는 Spotify에 보내지 않고 앱 안 "좋아요한 곡" 공용 재생목록(`UnifiedPlaylist.LIKED_ID`, 처음 좋아요할 때 만들어짐)에 넣습니다. 모든 소스(Spotify·기기·Apple)에서 같습니다. 좋아요 상태(체크 표시)도 이 목록 기준입니다.
- ＋ 시트 항목: (좋아요한 곡이면) "좋아요 취소", "공용 플레이리스트에 추가". Spotify 재생목록 추가 항목은 뺐습니다.
- 위의 "한도 중 좋아요 대기열"(`Player.queueLike`)은 다른 곳(곡 메뉴 등)의 Spotify 좋아요에 그대로 남습니다.
- 테스트(버튼 배치 후속): `PrismUiTest`의 G 스타일 겹침 확인 star → plus, `otherStylesAndLayoutsKeepTheirPlayer`의 재생 줄 끝 star/plus → 셔플/반복. 미러 `blurCurve`의 빠른 곡선 비중 0.25 → 0.1(가장자리 몇 dp 안에서 커버의 잔 줄이 너무 빨리 뭉개져 `reflectionIsSharpAtTheEdgeAndBlursWithoutSteps` (3)이 걸림).

### 2026-12-02 오후 U1-fb: 펼친 폴드 전체화면 피드백 4건

사용자(펼친 폴드 스크린샷 5장): "플래토 축소의 의미가 없음. 전체화면에선 굳이?", "전체화면 커버. 아래쪽 미러가 이상한건 그대로네",
"가사 배경 컬러. 이거 아까 따온 앨범아트 블러 사용할것", "우측으로 보낼때 플래토 크기. 이거 왜 작아져".

- 플래토 축소: 세로 와이드(펼친 폴드)에서 가사를 열어도 카드가 접히지 않음. 가로에서도 창 높이 480dp 미만(가로 폰)일 때만 접힘
  (`LAND_FOLD_MAX_H_DP`). 가로 폰 테스트는 그대로.
- 우측 열 플래토: 옵션 B의 앞 절반("여유가 앨범보다 작으면 앨범폭과 동일")을 가로 화면에도 적용. 열이 카드보다 좁으면 카드는
  앨범 기준 폭을 유지하고 오른쪽 여백에 붙어 왼쪽으로 커버의 녹아드는 부분 위까지 나감. 테스트(`threeStage…` stage 2)의 기대값을
  이 결정에 맞춰 바꿈: 좁은 열에서는 카드 폭 = 앨범 기준 폭, 열 중심 대신 오른쪽 여백 기준, 그때만 "제목이 커버 옆" 검사 생략.
- 전체화면(v4) 아래 미러: 가장자리 띠 12px 워시를 늘린 것(세로 줄무늬) 대신 폰·스플릿과 같은 `mirrorStrips`(커버 행을 따라
  점점 흐려짐). 만들어지는 동안만 예전 워시.
- 가사 배경: 와이드 가사 쪽 베일을 커버색(평평한 진한 청록) 대신 검정으로. 같은 대비 계산(`stageScrim`, tS=0)이라 글자 대비는
  같고, 앨범아트 블러와 글로우의 색이 비쳐 보임(`LYRICS_VEIL_TINT=false`).

### 2026-12-02 오후 U1-fb: 왼쪽 열 플래토를 보이는 커버(블러 포함) 기준으로

사용자: "블러 기준 좌우 대칭 안맞지 않나? 아 블러때문이면 블러도 포함시키고", "아까 그거 우측이 아니라 좌측", 오른쪽으로 보낸
플래토는 "좌측에 있을때 사이즈로 유지하고 앨범 조금 침범해도 문제 없지 않을까?"(직전 커밋에서 이미 그렇게 함).
- 커버가 오른쪽 가장자리 너머로 녹아드는 레이아웃(`outBleed`)에서 커버 아래 카드는 커버+녹는 부분(폭의 10%)을 보이는 커버로
  보고, 그 양 끝에서 `PLATEAU_FLOAT_DP`씩 들어와 가운데 정렬. 오른쪽 열 카드도 이 폭을 유지.
- 테스트 기대값(카드 폭 = 커버 폭 - 2×여백, 커버 중심)을 이 결정에 맞춰 녹는 폭 포함으로 바꿈(`meltW`).

### 2026-12-02 17:2x U1-fb: 가사 전체화면에서 ＋·셔플·반복 숨김

사용자(폴드 분할, 가사 전체화면): "가사 전체화면시 셔플 반복 플러스 남아있음" (＋가 Sing 칩 위에 겹침). full-bleed 가사 페이지로
넘어가면 ＋·셔플·반복이 페이지 전환에 맞춰 사라지고(터치도 안 받음) 이전·재생·다음만 남음.

### 2026-12-02 17:3x U1-fb: 전체화면 좌우 미러도 커버 열 기반

사용자: "전체화면 미러 위아래는 나아졌는데 좌우 문제"(왼쪽 회색 띠, 오른쪽 어두운 영역). 커버 옆 좌우 미러를 아래 미러와 같은
`mirrorStrips`로(커버를 90° 돌려 가장자리 열을 바깥으로 점점 흐리게, 끝 어둡게 0.3). 블러 스레드에서 만들고, 그 전과 위·아래 미러
옆 모서리는 기존 부드러운 테두리. 같은 메시지의 "우측 플래토 작아짐"은 이전 빌드 화면(0.9.163부터 같은 폭, CI 스크린샷 확인).

### 2026-12-02 17:4x U1-fb: 와이드 플래토 얇게, 접힘은 정보량 줄이기(Cider PC)

사용자(Cider PC 스크린샷): "1. 플래토 전체 디자인을 좀 얇게 고치자. 지금은 이유 없이 위로 높다. 2. 접하는건 지금처럼 여유를 줄이는게
아니라 cider pc판 보여줬던것처럼 정보량을 줄이는 식".
- 와이드 카드: 배지는 시간 사이에 있으므로 배지 줄 여백(28dp) 없앰(18dp), 진행바→재생 버튼 중심 74→66dp(`CARD_TRANSPORT_DP`).
  카드 약 18dp 낮아짐.
- 접힘: 제목·아티스트·＋만 남는 70dp 카드(`FOLD_CARD_DP`). 진행바·시간·배지·셔플·이전·재생·다음·반복은 카드 위쪽과 함께 움직이며
  사라지고 탭도 받지 않음. 카드를 탭하면 다시 펼쳐짐. 접히는 조건은 그대로(가로 폰처럼 낮은 창, 가사·대기열 열림).
- 폰(full-bleed) 플래토도 얇게: 시간→재생 버튼 74→66dp(사이드 패널 64→60), 제목→진행바 76→72dp(사이드 74→72; 70이면 진행바 터치 영역이 아티스트 줄에 겹침). 커버 화면은 그대로.

### 2026-12-02 17:5x U1-fb: 가로 화면 재생바 폭 = 플래토 폭

사용자: "아 그리고 아래 재생바 폭도 플래토랑 똑같게". 가로(landStage) 미리보기에서 아래 재생바가 오른쪽 열 카드와 같은 폭·같은 끝선
(카드가 열보다 넓으면 오른쪽 여백 기준). 가사·대기열을 열어도 미리보기 때 폭 그대로(`landStripW`, 재생바는 움직이지 않는 규칙).
실시간 가사 줄은 열 안에 그대로.

### 2026-12-02 17:5x U1-fb: 폰 가사 전체화면 한 줄 더

사용자: "aa, sing 조금 내리고 / 맨 위 곡 제목 올리면 한줄쯤 더 가능?". 헤더(작은 커버·제목) 10dp 위로, 가사 시작 4dp 위로,
Aa·Sing 줄은 재생 버튼 줄 바로 위(8→2dp), 그 줄 자리 46→40dp. 가사가 약 20dp(한 줄 남짓) 더 보임.

### 2026-12-02 18:4x U1-fb: 피드백 묶음(18:10~18:38) 1차

- 품질 줄: "SSC"만(“(예상)” 표시 안 함), 파일 음질과 블루투스 코덱 사이는 화살표 대신 " · "(`LINK_SEP`). 테스트 기대값을 이 결정에 맞춤.
- 축소 플래토인 채 회전하면 컨트롤이 사라지던 버그: 와이드에서 접힐 때 숨긴 진행바·버튼을 기록(`foldHidden`)해 다른 레이아웃에서는
  다시 보이게 하고 투명도도 되돌림, 접힘 상태도 0으로.
- 폴드 가로(거의 정사각 창, 가로) 분할 기본값 커버 4 : 6(사용자 결정 카드 "Album 4 : 6 in landscape"). 따로 저장(`stage_land`),
  끌어서 50·60%로 바꿀 수 있음. 오른쪽 열이 넓어져 플래토가 양쪽에서 같은 크기로 앨범을 안 덮음.
- 축소·와이드 카드 제목 폭: 오른쪽 버튼이 ＋ 하나뿐이라 버튼 셋 자리(38×3dp) 대신 하나 자리만 비움("공간 충분한데 곡 제목 줄이려고 하는거 시정").
- 하단 음악 바(독) 진행 표시: 아래 얇은 줄 대신 지나간 부분이 바 전체를 왼쪽부터 강조색으로 옅게 채움("재생바 전체를 채우는 스타일").
- 가사 화면 ⋮ 안 보임: ⋮가 이미 맨 위 오른쪽에 있는데 제목과 함께 더 올라가 화면 밖으로 나가던 것(`moreDy` 0).

### 2026-12-02 18:4x 곡 정보 창이 아래 재생 중 줄과 겹침 (사용자 "곡 정보 스크롤 ... UI 겹침")

- 분할 화면에서 곡 정보를 여는 위로 쓸기는 커버, 카드, 재생 중 줄에서 시작할 때만 받는다. 가사나 대기열 위에서 쓸어 올리면 그 목록만 스크롤된다. 옆 창이 없는 전체 화면 플레이어는 전처럼 어디서나 된다.
- 넓은 화면 분할에서 곡 정보 창 높이를 오른쪽 재생 중 줄 위 8dp까지로 제한했다. 전에는 패널 바닥까지 내려가 줄 밑으로 스크롤 내용이 비쳤다.

### 2026-12-02 18:5x 커버 화면 가로 가사: Aa·Sing을 ⋮ 줄로 (사용자 "aa, sing 등 토글 위치를 위 삼점메뉴랑 같은 줄에 맞춰 가사 공간 확보")

- 높이 480dp 미만인 넓은 창(커버 화면 가로 등)에서 가사를 열면, 가사 칸 위쪽을 ⋮ 줄까지 올리고 Aa·Sing·대기열 칩을 ⋮ 바로 왼쪽, 같은 높이에 둔다. 가사가 약 20dp 더 보인다.
- 큰 화면(폴드 안쪽, 태블릿)과 대기열 칸은 그대로다.

### 2026-12-02 18:5x 플래토 바탕 = 가사를 펼쳤을 때의 배경 (사용자 "가사를 펼쳤을때의 배경을 플래토에 적용")

- 플래토(넓은 화면 카드)는 뒤를 비추는 반투명 유리 대신, 가사를 열었을 때의 배경(앨범아트 블러와 글로우)을 카드 자리에 그대로 그린다. 다크 테마는 가사와 같은 어둡게 덮기, 라이트 테마는 기존 밝은 프로스트를 그 위에 얹어 검은 글씨를 유지한다(라이트 모드 결정 유지). 테두리는 기존 흰 테두리.
- `PLATEAU_LYRICS_BG` 하나로 되돌릴 수 있다.

### 2026-12-02 19:0x 분할선을 끌어 놓으면 전체 화면 (사용자 "스플릿뷰에서 확대버튼 누르는게 아니라 중간띠 끌어서 놓는걸로 전체화면 전환")

- 페이지와 플레이어 사이 검은 띠를 가장 넓은 단계(플레이어 60%)보다 왼쪽으로 더 끌 수 있다. 그 단계에서 창 폭 10%(최소 72dp) 넘게 더 끌고 놓으면 플레이어가 전체 화면으로 펼쳐진다(`expand()`). 덜 끌면 가장 가까운 단계로 돌아간다.
- 확대 버튼은 일단 남겨 두었다(테스트와 접근성). 빼려면 말해 달라고 보고.

### 2026-12-02 19:0x 커버 화면 세로: 자리가 없으면 앨범아트를 상단바까지 (사용자 "공간이 정말 없을땐 상단바까지 앨범아트 표시. 투명하게 해서 블러 무시")

- 커버 화면에서 상단바 아래에 폭 전체 커버와 최소 반사가 같이 들어가지 않으면, 커버를 화면 맨 위(투명 상단바 밑)부터 그린다. 상단바 블러 띠와 위쪽 반사 띠는 없다. 그만큼 아래 공간이 상단바 높이만큼 늘어난다.

### 2026-12-02 19:1x 테스트 기대값 갱신: 가로 분할의 재생 중 줄 (기록된 사용자 결정)

- `infoStageCardAlwaysHoldsTheControls`, `foldSplitPanesSwipeToTheSongInfo`의 "줄이 오른쪽 칸에" 검사: 가로(landStage)에서는 줄 폭 = 플래토 폭(사용자 "아래 재생바 폭도 플래토랑 똑같게")이고 플래토는 왼쪽 크기를 유지하며 앨범을 조금 침범해도 된다(사용자 결정)는 것에 맞춰, 줄의 가운데가 오른쪽 칸에 있고 창 안에 있으면 통과로 바꿨다. 세로 분할은 기존 조건 그대로.

### 2026-12-02 19:1x 스플릿뷰 전환 버벅임 (사용자 "모든 스플릿뷰 관련 애니메이션 재검토", "점검이라는건 개버벅인다는 뜻")

- 원인(코드로 확인): 전체 화면 좌우 미러(`v4SideStrips`)가 크기를 키로 캐시하는데, 분할로 미끄러지는 동안 커버 크기가 매 프레임 바뀌어 프레임마다 커버 전체 회전 2장 + 흐린 띠 4장을 BLUR 스레드에 쌓았다. 그동안 그릴 띠가 없어 매번 다시 대체 그림을 그렸고, CPU와 메모리(GC)를 계속 잡아먹었다. 위·아래 미러(`immStrips`)는 분할 슬라이드만 막고 있었고, 옆 패널↔전체 화면 전환, 열기, 끌어 닫기 중에는 똑같이 프레임마다 새로 만들었다.
- 수정: `stageMoving()`(분할 슬라이드, 옆 패널↔전체, 열기·닫기 중, 끌기) 동안에는 미러를 새로 만들지 않고 마지막 띠를 늘려 그린다. 멈춘 뒤 그 크기로 한 번만 만든다. 새 크기 띠가 나오기 전까지 좌우 미러도 이전 띠를 늘려 그린다(전에는 비었음).
- 기기 확인용으로 다음 APK에서 프레임 기록(설정 > 정보 > 프레임 기록)을 요청한다.

### 2026-12-02 19:1x 가사 배경 덮개를 옅게 (사용자 "너무 짙잖아, 좀 조절해 적어도 보라색은 보여야지")

- 가사 뒤 배경의 최대 밝기(휘도)를 0.016에서 0.11로 올렸다(`LYRICS_BG_MAX_L`). 형광 분홍 커버도 덮개가 0.97에서 약 0.4로 옅어져 보라가 보인다. 최소 덮개 0.38→0.30.
- 대신 글씨를 지키는 방법: 다음 줄 흰색 36%→60%(`Backdrops.DIM_LINE_ALPHA` 0x5C→0x99), 지난 줄 27%→45%, 가사·번역·발음 줄에 부드러운 그림자. 계산상 현재 줄 4.5:1, 다음 줄 3:1은 그대로 지켜서 `backgroundPictures` 기준은 바꾸지 않았다(테스트는 상수를 따라감).

### 2026-12-02 19:2x 사이드 패널 열고 닫기: 페이지는 한 번에 새 폭 (사용자 녹화 "사이드바 옆으로 쪼그라듬", 결정 카드 "한 번에 폭 변경, 패널이 덮기")

- 원인: `squeezePlayer`의 움직이는 분할이 매 프레임 페이지 오른쪽 여백을 바꿔 페이지 전체를 다시 배치하고, 카드(타일)를 옛 크기에서 새 크기로 늘였다 줄였다. 그래서 쪼그라들어 보이고 버벅였다.
- 수정: `STILL_SPLIT = true`. 열 때는 페이지가 시작할 때 한 번만 새 폭으로 바뀌고, 패널이 올라오는 자리만 옛 페이지 사본으로 가린다. 닫을 때는 페이지가 한 번에 전체 폭이 되고 사본이 바로 넘겨준다. 매 프레임 재배치와 타일 확대는 없다.

### 2026-12-02 19:2x 테스트 기대값 갱신: 음악 바 진행 표시 (기록된 사용자 결정)

- `tabletBottomRowHoldsTabsSearchAndMusicBar`의 "진행 실선이 강조색" 검사를 바 전체를 채우는 진행(사용자 "재생바 전체를 채우는 스타일")에 맞춰, 재생된 가운데 부분이 재생 안 된 끝 부분보다 강조색에 더 가까운지로 바꿨다.

### 2026-12-02 19:3x 가로: 플래토는 항상 앨범 칸에 (사용자 시안 1번 "1번이 역시 좋은데 플래토가 넘어가면 존나 못생김")

- `LAND_CARD_LEFT`: 가로(landStage)에서는 가사·대기열을 열지 않은 미리보기 때도 플래토가 오른쪽 칸으로 넘어가지 않고 앨범 아래 그 자리에 있다(배치 보간값 `layK()` = 1). 재생 중 바는 플래토 바로 아래, 같은 폭으로 앨범 칸에 둔다. 사용자가 지적한 "플래토와 재생바가 둘 다 길어 겹쳐 쌓임"도 이걸로 없어진다. 오른쪽 칸은 미리보기 가사 몇 줄, 또는 펼친 가사·대기열.
- 19:09 보류: 사용자가 "번호 헷갈렸어"라고 해서 `LAND_CARD_LEFT = false`로 꺼 두고 확인을 기다린다.
- 참고: 사용자 스크린샷(2800×1752)은 탭 S10+ 가로라 기본 분할 5:5다. 4:6 기본값은 폴드처럼 정사각형에 가까운 화면에만 적용된다.

### 2026-12-02 19:3x 탭 가로도 앨범 4 : 6 (사용자 "탭 도 4:6")

- 4:6 기본값을 정사각형에 가까운 폴드뿐 아니라 가로(landStage) 모든 화면에 적용. 끌어서 바꾼 비율도 같은 키(`stage_land`)에 저장.

### 2026-12-02 19:4x 가로: 오른쪽으로 넘어간 플래토는 접힌 플래토로 (사용자 "그럼 축소 플래토로 넘기면 되잖아!")

- 사용자 결론: 플래토는 지금처럼 오른쪽 칸으로 이동하는 게 좋고(시안 1번은 번호 착각, `LAND_CARD_LEFT=false`), 못생긴 건 넘어가면서 앨범을 침범하고 재생 중 바와 길게 쌓이는 것.
- `LAND_PREVIEW_FOLD`: 가로에서 가사·대기열을 열지 않은 미리보기 때 오른쪽 칸의 플래토는 접힌 플래토(제목·아티스트·＋만, Cider PC식, 높이 `FOLD_CARD_DP`)다. 폭은 오른쪽 칸 폭(녹는 블러 너머부터 창 끝 여백까지)이라 앨범을 침범하지 않고, 재생 중 바도 같은 폭·같은 가장자리로 바로 아래에 붙는다. 미리보기 가사 줄은 그 위.
- 가사·대기열을 열면 플래토는 앨범 아래로 가며 펼쳐지고(진행바·버튼이 나타남), 닫으면 오른쪽으로 오며 다시 접힌다(`prevFoldK`, 슬라이드에 맞춰).

### 2026-12-02 19:4x 테스트 기대값 갱신: 옆 패널 미러 이음매 (기록된 사용자 결정)

- `sidePanelHasTheTopStackSmoothMirrorsAndLyricLine`의 "커버와 미러 사이 이음매" 검사: 플래토가 커버 아래 끝을 덮고 있으면 건너뛴다. 플래토가 가사 배경을 그대로 그리게 되어(사용자 "가사를 펼쳤을때의 배경을 플래토에 적용") 더는 유리 너머로 미러가 비치지 않기 때문.

### 2026-12-02 19:4x 접힌 플래토에 시간이 겹쳐 보임 (CI 사진에서 발견)

- 커버 화면 가로 가사 사진(6ef6dcf)에서 접힌 플래토의 아티스트 위에 0:06 / -3:15가 겹쳐 있었다. 시간과 음질 줄은 투명도만 낮추고 있었는데 다른 단계가 다시 올려 놓았다. 접힐 때 진행바·버튼처럼 시간·음질 줄도 숨김(INVISIBLE) 목록에 넣었다.

### 2026-12-02 19:5x 음질 줄: BPM 추가, 블루투스 코덱 제거 (사용자 "bpm도 코덱 옆에 표시. 블루투스 코덱은 지워")

- 플레이어 가운데 음질 줄에서 이어폰 코덱(" · SSC" 등, `withLink`)을 뺐다. 곡 자체 음질을 모르고 출력이 블루투스면 코덱 없이 비운다. `withLink`는 단위 테스트가 있어 메서드는 남겨 두었다(호출 없음).
- 곡 템포를 코덱 옆에: "AAC 256kbps 44.1kHz · 128 BPM" (`withBpm`, 값은 가사 스레드의 `TrackBpm`: 파일 태그, 스트리밍은 Deezer). 모르면 숨기고, 곡이 바뀌면 `TrackBpm.request`로 찾아 오면 다시 그린다. 칸이 좁으면 BPM 없는 단계로 줄어든다. 배지가 단계를 3개보다 적게 받아도 되게 `update`를 고쳤다.

### 2026-12-02 19:2x 테스트: 커버가 상단바 밑까지 올라가는 짧은 화면 반영 (0.9.192 실패 둘)

- 사용자 결정("공간이 정말 없을땐 상단바까지 앨범아트 표시")으로 w412dp-h659dp 화면은 커버가 맨 위부터 그려져 상단바 블러 띠가 없다. 그래서 `gPhoneHasTheNewLayoutAndGLook`은 이 화면에서 블러 띠 대신 "커버가 맨 위부터"를 확인하고(다른 두 화면은 그대로 블러 띠 확인), `assertBleedLayout`도 이 경우(커버 화면, 띠 0)를 받아들인다. `gutterBackdropCrossFadesOnASongChange`는 띠가 남는 w393dp-h852dp 화면에서 같은 교차 페이드를 잰다. 실패 원인 분류: 내 변경(사용자 결정에 따른 기대값 변경).

### 2026-12-02 19:3x 가로 분할: 커버 오른쪽 녹아듦을 절반으로, 미러 조각 없앰 (사용자 "가운데 분할 블러가 좀 긴가?")

- 커버 오른쪽 가장자리 너머로 이어지는 녹아듦 폭을 커버 폭의 10%에서 5%로 줄임(`LAND_BLEED_SHARE`). 오른쪽 열·카드 위치 계산과 테스트도 같은 값을 쓴다(사용자 결정에 따른 기대값 변경).
- 가장자리 너머에 선명한 커버를 뒤집어 그려 글자 조각이 보이던 것을, 흐린 커버(`v4Soft`)를 뒤집어 그리고 선명한 것은 가장자리 바로 옆(녹아듦의 35%)에서만 흐린 쪽으로 넘어가게 바꿈. 이음새는 그대로 없다.

### 2026-12-02 19:3x 재생바 진행 채우기가 글자 색을 바꾸지 않게 (사용자 "진행바 색 채우기에 내부 글자 색은 안바뀌게")

- 진행 채우기(`Dock.ProgressLine`)가 다른 자식 뷰처럼 재생바 위에 덮여 그려져서, 지나가는 곳의 앨범·제목·아티스트·버튼 색이 강조색으로 물들었다. 이제 `drawMini`가 유리·앨범 띠 바로 다음, 앨범아트·글자·버튼보다 먼저 그 뷰를 그린다(`drawChild`로 그 자리에서만 그림). 뷰는 그대로 따로 있어 재생 중에는 독 전체를 다시 그리지 않고 혼자 움직인다.

### 2026-12-02 19:4x 움직이는 동안 미러 안 만들기: 즉시 빌드(테스트)에서도 마지막 것을 유지 (0.9.197 실패 `infoStageShowsTheWholeCover`)

- 0.9.196의 "움직이는 동안 새로 만들지 않음"이 즉시 빌드 모드(`inlineBuilds`, 테스트)에서는 빠져서, 2단계↔3단계로 미끄러지는 동안 프레임마다 다시 만들었다(1 → 11). 전처럼 마지막 미러가 있으면 즉시 빌드 모드에서도 그것을 그대로 쓰고, 아직 하나도 없을 때만 만든다. 원인 분류: 내 변경.

### 2026-12-02 19:4x 곡 정보 칸이 ⋮ 밑에서 시작 (사용자 "곡정보랑 삼점 겹침", 0.9.201 태블릿 가로)

- 분할의 오른쪽 곡 정보 칸이 상단바 바로 밑에서 시작해 첫 카드("아티스트") 머리가 ⋮ 밑에 깔렸다. ⋮가 칸 위에 있으면 칸을 ⋮ 아래(4dp 띄움)부터 시작한다(`infoPaneTop`).

### 2026-12-02 19:5x 사이드 패널: 하단 바도 한 번에 자리 잡기 (사용자 "사이드 바 쪼그라듬", 0.9.201)

- 페이지는 이미 한 번에 새 폭을 받는데(`STILL_SPLIT`), 하단 탭 바는 460ms 동안 좁아지며 모양을 바꿔 쪼그라드는 게 보였다. `STILL_SPLIT`일 때 바도 애니메이션 없이 바로 새 자리·모양을 잡는다.
- 탐색 옆에서 가사·곡 정보를 열 때의 세 칸(4:3:3) 문제는 시안 세 개(`u1-mockups/split3_options.png`)로 사용자에게 고르게 함. 고르기 전에는 배치를 바꾸지 않음.

### 2026-12-02 20:0x 태블릿 가로 분할: 탐색 1/3 : 플레이어 2/3, 가사·곡 정보를 열면 셋 다 1/3 (사용자 "3.3 6.6 해놓고 3.3 3.3 3.3 되면 어떰")

- `SplitRatio.TABLET_PANEL` 0.6 → 2/3. 탐색 옆 패널에서 가사·곡 정보를 열면 커버:가사를 반반(`stageShare` 0.5)으로 해 창의 1/3씩이 된다. 태블릿(`tabletSplit`)만. 폴드(거의 정사각)는 그대로.
- 탭 S10+ 가로(약 1400dp)에서 한 칸이 약 460dp라 폰 폭 플래토가 들어간다. 폴드처럼 좁은 창에 같은 규칙을 쓰면 한 칸이 300dp 아래로 내려가 너무 좁아서 넣지 않음.

### 2026-12-02 20:0x 1/3 규칙은 1200dp 이상 창만 (사용자 "그럼 폴드8에서는 어떻게 됨?")

- 이름 규칙(사용자): 폴드6 = 폴드 울트라, 폴드8 = 와이드 폴드.
- 와이드 폴드 가로(933x704dp)는 태블릿 분할 조건에 들어가서, 1/3 규칙이면 한 칸이 약 310dp로 너무 좁다. `SplitRatio.thirds`(창 1200dp 이상)일 때만 1/3씩, 그보다 좁은 태블릿 분할 창은 전처럼 탐색 4 : 플레이어 6(`TABLET_PANEL_NARROW`). 폴드 울트라 가로(거의 정사각)는 원래 규칙 그대로.

### 2026-12-02 20:1x 와이드 폴드 가로: 탐색 | 전체화면 가사 (사용자 "아니면 탐색/전체화면 가사를 띄워봐" → "이거 좋네")

- 1/3 규칙이 안 되는 좁은 태블릿 분할(와이드 폴드 가로 933dp, 탐색 4 : 플레이어 6)에서는 패널 안 플레이어를 둘로 나누지 않고 폰 플레이어로 둔다(`wide` 조건을 `SplitRatio.thirds`로). 가사를 열면 패널 전체 높이로 폰 가사 화면(위에 작은 앨범·제목 줄)이 된다. 시안: `u1-mockups/wide_fold_lyrics.png`.

### 2026-12-02 20:1x 태블릿에서도 띠를 끌어 전체화면 (사용자 "태블릿에서 해보는데 그거 안되는데?")

- 머물 자리가 하나뿐인 창(태블릿)은 띠의 손잡이를 숨겨서 끌기가 시작되지 않았다. 띠가 있으면 항상 손잡이를 보인다. 테스트(`splitBandAndHandle` 계열)의 "자리 하나면 손잡이 없음" 기대를 사용자 결정에 맞춰 "손잡이 있음"으로, 태블릿 1400dp 기본 폭을 2/3으로 바꿈.

### 2026-12-02 20:2x 태블릿 띠: 탐색 2/3 : 플레이어 1/3 자리 추가 (사용자 "태블릿은 탐색 6.6 플레이어 3.3으로 넘어갈수도 있게")

- 1/3 규칙 창(1200dp 이상)의 띠 자리: 탐색 1/3 : 플레이어 2/3(기본), 탐색 2/3 : 플레이어 1/3, 그리고 끝까지 끌면 전체화면. 마지막에 고른 자리는 창 폭별로 기억. 플레이어 1/3(약 465dp)에서는 폰 플레이어로 그린다(분할 플레이어 최소 600dp).

### 2026-12-02 20:2x 패널을 끄는 동안 띠가 따라다니지 않게 (사용자 녹화, "애니메이션에 띠 따라다녀 자꾸")

- 사이드 패널을 손가락으로 내려 닫거나(`splitDrag`) 재생바를 끌어 올려 여는(`splitOpenDrag`) 동안, 검은 띠가 페이지 가장자리를 따라 움직이며 작아지는 패널 위에 그어졌다. 움직이는 동안에는 띠를 숨기고, 분할이 자리 잡았을 때(`syncSplit`)만 그 자리에 보인다.

### 2026-12-02 20:3x 가사 위 버튼(목록·Aa·Sing) 밑으로 가사가 지나가지 않게 (사용자 "탭 세로 이거 좀 바보같은데")

- 버튼이 가사 칸 맨 위에 있을 때, 스크롤된 가사 줄이 버튼 밑으로 겹쳐 보였다. 가사의 위쪽 페이드를 버튼 아래(8+30+2dp)부터 시작해 그 위로는 줄이 안 보이게 함(`chipBand`). 버튼이 맨 아래나 ⋮ 줄에 있을 때는 그대로.

### 2026-12-02 20:3x 가로: 플래토 접힘·펼침 반대로 (사용자 "플래토 접힘 펼침 동작 반대고. 아래 정렬 안맞아")

- 가사를 안 펼쳤을 때는 큰 플래토가 앨범 밑(왼쪽 칸), 펼치면 오른쪽 칸에 접힌 플래토가 재생바 위로 간다(`LAND_SWAP`, `layK` = 1 - sideK). 펼친 가사는 접힌 플래토 위에서 끝난다.
- 앨범 밑 플래토의 맞춤은 사용자에게 시안(`u1-mockups/plateau_align_land.png`)으로 물음. 사용자가 A(플래토 아래 = 재생바 아래)를 고름. 가로에서는 카드가 앨범 녹아듦 위까지 넓어 정렬 조건(카드가 왼쪽 칸 안)에서 빠지고 있었다: 카드 가운데가 왼쪽 칸이면 맞추도록 고침.

### 2026-12-02 20:4x 탭 세로: 좌우 분할 없는 전체화면 플레이어 (사용자 "탭 세로 이거 좀 바보같은데" → 시안 → "그래 탭 세로 그렇게 해")

- 와이드 폴드 세로처럼, 폭 600dp 이상이고 세로가 폭의 1.25배 이상인 창(`ScreenClass.uprightSingle`, 탭 S10+ 세로 포함)은 플레이어 안을 둘로 나누지 않는다. 가사를 닫으면 앨범이 폭 전체, 열면 위에 작은 앨범·제목 줄이 있는 폰식 전체 폭 가사. 시안: `u1-mockups/tab_portrait.png`. `SirenForkTest`의 기대도 같은 함수로.

### 2026-12-02 20:5x 넓은 전체화면(사이드 패널 포함) 인물 커버: 위아래는 확장 커버 그대로, 좌우 미러는 그 전체 옆에 (사용자 "미러 상하좌우 전부 이상한걸, 일단 상하는 커버 그대로 써서 이상없어야 한텐데. 좌우도 상단바랑 안맞아")

- 가운데 놓인 커버(v4)는 폭이 창보다 좁아 B(인물 확장 커버)를 쓰지 않고 위아래를 뒤집은 미러로 그렸다. 이제 B가 있는 커버는 위아래에 확장 커버 자체를 그리고(`drawV4Fill`), 좌우 미러를 확장 커버의 위 끝부터 아래 끝까지 옆에 붙여 모서리가 맞게 한다. 아래 끝은 셋이 함께 녹아 사라진다.
- 일반 커버(미러)에서 상단바 띠와 좌우 미러 모서리가 어긋나는 것은 테스트 화면(`round2_side_panel_1280`)에서도 재현됨. 따로 손봄.

### 2026-12-02 21:0x 인물 커버 확장(B)을 모든 플레이어 배치에서 (사용자 "위생인 틀었는데 반응이 없어", 설정 화면 "폰 플레이어에서 확장해요")

- B는 커버가 플레이어 폭을 꽉 채울 때만 요청해서, 태블릿·폴드 분할, 가로, 넓은 전체화면, 사이드 패널에서는 만들지도 쓰지도 않았다. 위·아래 확장(`drawFillAbove`/`drawFillBelow`)과 넓은 전체화면(`drawV4Fill`) 모두 커버가 좁아도 요청한다.
- 설정 문구(`cover_model_note`, `cover_fills_empty`) 세 언어를 "어느 플레이어에서나"로 고침.

### 2026-12-02 21:1x 넓은 전체화면 미러: 상자 모서리 없애기 (사용자 탭 세로·사이드 패널 화면)

- 위·아래 미러가 커버 폭에서 딱 끊겨 상자처럼 보였다: 그 첫·끝 열을 좌우 미러 폭만큼 이어 그려(`sideExtend`), 기존 좌우 마스크로 녹아들게 함.
- 좌우 미러가 커버 아래 끝에서 가로로 잘렸다: 커버 옆은 흐린 열 띠(`v4SideStrips`), 위·아래 옆은 다른 부드러운 테두리를 썼기 때문. 위·아래 옆도 같은 띠를 뒤집어 그림.

### 2026-12-02 U1-fb 빌드 복구

- fc7b1d4부터 5e75dea까지 CI 빌드가 컴파일 오류로 실패했습니다(`NowPlaying.java` 3421행, 지역 변수 `side`(float)가 필드를 가려 `&&` 오류). `isSide()`로 바꿔 고쳤습니다. 그 사이 커밋들은 테스트 결과가 없어서 이 커밋의 CI로 함께 확인합니다.

### 2026-12-02 확장 커버 재생성은 바로 (사용자 "재생성 로직이 왜 다음에 보일때야, 그러면 걍 삭제잖아")

- 설정 → 확장 커버의 재생성/모두 재생성이 파일을 지우고 다음에 보일 때 만들던 것을, 기존 확장 그림 안의 커버(위 여백 아래 SIZE줄)를 꺼내 백그라운드에서 바로 다시 만들도록 바꿨습니다(`CoverFill.redo`). 새 그림이 나올 때까지 옛 그림은 그대로 있고, 목록에 "다시 만드는 중…"이 보이며 끝나면 알림이 뜹니다. 모델이 없으면 실패 안내. 미러로 바꾼 커버의 "다시 확장"은 그림이 없어 지금처럼 다음에 보일 때 만듭니다.

### 2026-12-02 폰 가사 화면 ⋮를 작은 앨범아트 가운데 높이로 (사용자 "이거 삼점메뉴 정렬 앨범아트랑 맞추자")

- 전체 화면 플레이어에서 가사 페이지로 넘어갈수록 ⋮가 `artSmall`의 세로 가운데로 내려옵니다(`moreDy`, 커버 페이지에서는 그대로 맨 위 오른쪽).

### 2026-12-02 폰 플레이어 아래 재생 바 폭 = 플래토 폭 (사용자 "아래 재생바 폭. 플래토랑 같아야해")

- 플래토가 양옆 8dp(`PLATEAU_FLOAT_DP`) 띄워진 뒤에도 아래 바는 화면 끝까지였습니다. `STRIP_IN_DP`를 같은 값으로 맞췄습니다. 큐 시트로 올라갈 때는 예전처럼 화면 폭으로 넓어집니다.

### 2026-12-02 20:3x 커버 위 미러를 Cider처럼 선명하게 (사용자 "미러 스타일이 CIDER처럼 자연스럽지 못하다는건 언제 수정되니", 같은 앨범의 Cider 스크린샷)

- Cider는 커버 위쪽을 커버 그대로 뒤집어 상태 표시줄까지 선명하게 잇습니다. Siren은 위쪽에도 아래쪽과 같은 '짧은 선명 구간 + 블러 띠'를 쓰고 끝을 녹여서, 번진 띠와 어두운 틈이 보였습니다.
- `drawImmTop`: 커버를 그리는 것과 같은 비트맵·크롭으로 커버 윗부분을 뒤집어 그립니다(블러·녹임 없음, 커버가 화면보다 좁을 때만 옆을 페더). 인물 커버 확장(B)은 그대로 우선합니다. 아래 미러는 이미 Cider식(1:1, 점점 흐려짐)이라 그대로 둡니다.

### 2026-12-02 20:4x 가로 플래토 전환 버그 (CI 0.9.233: 16개 실패 중 가로 카드 관련)

- 커버 아래 카드로 바꾼 뒤(LAND_SWAP) 카드는 커버 아래로 갔는데, 진행 바·재생 버튼 줄(`seekY`, `ctrlY`)은 여전히 `sideK`를 따라 오른쪽 칸 자리에 남아 카드 밖 위쪽에 떠 있었습니다(CI 화면 fold6_inner_land_full). 카드와 같은 `layK()`를 따르게 고쳤습니다.
- 가로 폰(높이 480dp 미만)에서는 커버 아래에 자리가 없어 카드가 커버 대부분을 가렸습니다. 거기서는 전환 전처럼(미리보기는 오른쪽 접힌 카드, 창이 열리면 커버 아래 카드) 둡니다(`landSwap`).
- 테스트(사용자 결정 "가로 앨범 4:6" 반영): `wideFoldableUsesTabletLayout`, `tabletTwoColumnsOnItsSideAndNoSplitUpright`의 커버 중심을 창 폭/4 대신 `stageShare`/2로.

### 2026-12-02 20:4x 음질 표시 무지개를 차분하게 (사용자 "aac256 저거 무지개 뭔가 촌스러... 좀 더 차분하게 햐줘")

- 설정(음질 표시 무지개색)을 켠 일반 곡의 음질 글자: 밝은 무지개 대신 앨범 색상(`stageColor`의 색조, 채도 0.32 이하)과 거의 흰색 사이를 천천히 오가는 부드러운 빛. Hi-Res 등급의 무지개는 그대로(사용자 "하이래스 무지개 돌려줘").
- 테스트: `calmQualityTextWithTheSettingOn`(글자 채도 0.5 미만, 스크린샷 u1_badge_calm).

### 2026-12-02 20:5x 곡 바꿀 때 미러 크로스페이드가 위쪽 미러를 기다리지 않음 (CI `mirrorsAreBuiltOffTheUiThread`, 0.9.179부터 실패)

- 곡이 바뀌면 새 커버의 아래·위 미러 띠가 둘 다 만들어질 때까지 크로스페이드를 잡아 두었는데, 위쪽 띠가 늦게 끝나 전환이 늦거나 시작하지 않았습니다. 위쪽 미러는 이제 커버를 그대로 뒤집어 그리므로(20:3x) 만들 것이 없어, `immMirrorsReady`에서 위쪽 대기를 뺐습니다.

### 2026-12-02 20:5x 위쪽 미러: 상태 표시줄 밑은 블러 (사용자 "맨위까지 선명히? 상단바에는 블러 들어간거 아님?")

- Cider 화면을 다시 보면 뒤집힌 커버는 커버 쪽에서 선명하고 상태 표시줄 밑에서는 흐립니다. 선명한 뒤집기 위에, 작게 줄였다 키운 흐린 사본(`softCover`)을 상태 표시줄 높이에서 불투명하게 깔고 그 아래 16dp에 걸쳐 사라지게 했습니다.

### 2026-12-02 20:5x 폰 플레이어 커버 위치를 Cider처럼 (사용자 결정 "Cider처럼 위로 (약 1:4)", 질문 "앨범 위치는?")

- 커버 위·아래 여백 비율: 일반 폰 1:2, 긴 폰과 폴드 커버 화면 1:1이던 규칙을 모든 세로 폰과 커버 화면에서 1:4(`CIDER_TOP_SHARE` 0.2)로 바꿨습니다. 커버가 상태 표시줄 바로 아래로 올라가고 남는 높이 대부분이 아래 미러로 갑니다. 가로·분할 규칙은 그대로.
- 테스트(이 결정으로 기대값 변경): `topReflectionBandHasRoom`의 `phoneTopShare` 단정 1:2/1:1 → 1:4.

### 2026-12-02 20:5x 플래토에 깊이감 있는 블러 (사용자 "플레이어 플래토에 깊이감있는 블러를 주려면" → "미러를 흐리게 보이게 하고 위쪽에 그라데이션 넣는걸로 어때")

- 폰 플레이어 플래토 배경: 예전 규칙(가사 화면과 같은 앨범 블러만)을 이 요청이 대신합니다. 플래토 뒤의 배경과 커버 미러를 그대로 그려 블러(`RenderEffect` 22dp, 하드웨어 캔버스)하고, 위쪽 36dp에 걸쳐 블러·어둡게 덮는 층·테두리가 0에서 차오르게 해 위 미러와 이어지게 했습니다(`PLATEAU_MIRROR_BG`). 어둡게 덮는 정도는 0.8배로 조금 옅게. 노이즈 없음. 가로·분할 화면 플래토는 그대로.

### 2026-12-02 21:0x 테스트 기준 갱신 1 (사용자 "16개 말인데 검사 기준 바꿔야지 그럼")

- `reflectionIsSmooth` 위쪽 이음새: 0.9.179부터 실패한 x=875는 ⋮ 버튼 자리입니다(⋮가 맨 위로 간 스포티파이식 배치에서 커버 윗변 위에 놓임). ⋮ 아래 열은 이음새 검사에서 뺐습니다. 기준값(6/255)은 그대로.
- 위쪽 미러의 상태 표시줄 블러를 상태 표시줄 높이 전체에서 불투명하게(그 아래 16dp에 걸쳐 사라짐). 0.9.238의 새 실패 3개(`gPhoneHasTheNewLayoutAndGLook`, `sidePanelHasTheTopStackSmoothMirrorsAndLyricLine`, `topStackOrder`: 상태 표시줄이 흐린 워시가 아님)는 블러가 없던 0.9.238 탓이라 기준은 바꾸지 않습니다.

### 2026-12-02 21:0x 미니 재생 바 남은 시간을 가운데 줄로 (사용자 "하단바 남은 시간 이제 아래 붙이지 말고 가운데줄에ㅡ 글자 크개 조금 키우기")

- 남은 시간(-0:22)을 아티스트 줄 높이에서 바의 세로 가운데로 옮기고 12sp → 14sp(태블릿 12.5 → 14.5)로 키웠습니다. 제목·아티스트가 쓰는 폭에서 빼는 자리도 48 → 58dp.

### 2026-12-02 21:1x 테스트 기준 갱신 2: 가로 4:6과 커버 아래 카드 (사용자 "16개 말인데 검사 기준 바꿔야지 그럼")

- 코드: 가로(높이 480dp 이상)에서 커버 위 여백을 셀 때 카드의 최종 자리(띠 아래 줄에 맞춘 A)까지로 셉니다. 그 전에는 옮기기 전 카드 높이로 세어 여백이 0이 됐습니다(`tabletOnItsSideKeepsTheBigCover…` 70 vs 0).
- 테스트 기준을 새 디자인으로 바꾼 것(사용자 결정: "가로 앨범 4:6", 가로 플래토 A "아래 줄 맞춤", 접힌 카드는 곡만). 확인 항목을 빼지 않고 새 배치의 같은 항목으로 바꿨습니다.
  - 커버 칸 폭 W/2 → `stageHalf`/`stageShare`: `wideFoldableUsesTabletLayout`, `tabletTwoColumns…`, `nonSquareCoverFitsWithoutHeavyCrop`, `infoStageCoverAndColourBackground`, `threeStagePlayerOnTabletWindows`.
  - 미리보기(창 닫힘)의 커버 아래 전체 카드(곡·＋·진행 바·재생 버튼이 카드 안, 카드 아래 = 띠 아래, 띠는 오른쪽 칸): `threeStage…`, `tabletTwoColumns…`, `fullWindowSwipeUpShowsTheSongInfo`(위로 밀기 동작 단정은 그대로 통과).
  - 창이 열린 3단계의 접힌 카드(오른쪽 칸, 곡만, 재생 버튼·배지 없음): `infoStageCardAlwaysHoldsTheControls`(재생 버튼 탭 확인은 미리보기에서), `infoStageCardHoldsTheQualityBadge`(배지는 미리보기 전체 카드에서), `foldSplitPanesSwipeToTheSongInfo`(스와이프 동작 단정은 그대로), `threeStage…`.
  - 가로 폰 접힌 카드에서 진행 바·재생 버튼은 사라졌는지만 확인: `landscapePhonePlayerFitsTheWindow`. `extremeAspectRatios…`는 화면 종류별로 보일 항목을 나눔.
  - `infoStageGapMeetsTheCoverWithoutASeam`: 1280x600dp는 4:6에서 커버 옆 틈이 없어져 1600x600dp로 바꿈(같은 이음새 검사).
  - `infoStageShowsTheWholeCover`: 가로 번짐이 절반(0.05)이 된 뒤, 비교 지점을 가장자리 밖 12dp 대신 번짐 폭의 40%로.

### 2026-12-02 21:1x 폰 가사 화면 머리줄을 위로 (사용자 0.9.218 화면, "앨범커버랑 제목 좀 더 위로 올려도 되지 않을까")

- 작은 커버·제목·아티스트 줄(`artSmall`)을 상태 표시줄 아래 30dp → 12dp로 올렸습니다. 가사는 그 아래 그대로 따라오고, ⋮는 0.9.235부터 작은 커버의 세로 가운데에 맞춰 함께 올라갑니다.

### 2026-12-02 21:2x 폰 가로 플래토: 음질 줄, 펀치홀, 접힌 높이 (U1-fb)

- 사용자: "이 플래토에서 음질 표기 안나오네. 펀치홀이랑 조금 겹침", "이상태에서 옆이랑 두께 다른건".
- 음질 줄: 카드가 접혔다 펴질 때 `applyFoldAlpha`가 시간·음질 줄 알파를 매 프레임 곱해 0으로 수렴했고, 넓은 배치에선 음질 줄 알파를 다시 1로 돌리는 곳이 없었음. 이제 자기 기준값에서 설정하고, 다 펴지면 한 번 되돌림.
- 펀치홀: `Ui.cutL/cutR`(displayCutout 인셋). 가로 카드 왼쪽, 오른쪽 칸(카드·재생 바·가사), ⋮가 컷아웃을 피함.
- 접힌 카드 높이 = 옆 재생 바 높이(56dp), 제목·아티스트는 가운데.
- 검증 스윕 `everyPanelOnEveryScreenUprightAndOnItsSide`: 12개 화면(폰, 폴드 울트라 커버·메인, 와이드 폴드 커버·메인, 태블릿 × 세로·가로), 스플릿·전체 각각 가사 → Sing → 재생 중 → 곡 정보를 열고 겹침·잘림·음질 줄 확인, 샷 `u1_sweep_*`.

### 2026-12-02 21:3x 실패 테스트 정리 (U1-fb)

- 상태 표시줄 아래 흐린 층: 커버를 한 번에 12px로 줄이던 방식이 줄무늬를 그대로 남김(CI topStackOrder, 스프레드 200). 반씩 단계적으로 줄여 진짜 블러로.
- 테스트 기준(사용자 결정 반영): 가로 4:6(`stageHalf`)로 nonSquareCover·tabletOnItsSide·infoStageCoverAndColour 기준 변경, 카드는 멜트까지 포함(landscapePhonePlayerFits, "블러도 포함시키고"), 1:4 배치로 위 띠가 10dp 미만이면 거칠기 검사 생략(reflectionIsSmooth).
- 남은 것: infoStageGapMeetsTheCoverWithoutASeam(오른쪽 경계 36 단계), infoStageShowsTheWholeCover 707(멜트 색 차이)는 실제 이음새 가능성이라 기준을 바꾸지 않음.

### 2026-12-02 21:4x 가사 펼침·접힘 애니메이션 겹침 (U1-fb)

- 사용자 녹화(0.9.218, "또 찾은 애니메이션 버그"): 열 때 올라오는 현재 줄이 주변 줄 위를 지나며 겹침, 닫을 때 가사 복사본이 끝까지 불투명해 줄어드는 상자 안 줄들이 카드 위에 겹치고 미리보기 줄 주위에 색 상자가 남음, 닫기 직전 한 프레임 현재 줄이 두 번 그려짐.
- 수정: 다른 줄은 펼침 후반(UNFOLD_WAIT 0.45 이후)에만 나타남, 닫을 때 복사본은 앞 절반에 사라짐, 가사 쪽이 아직 현재 줄을 그리는 동안엔 공유 줄을 안 그림.

### 2026-12-02 21:5x 셔플·반복 표시, 플래토 ＋ 정렬 (U1-fb)

- 사용자: "반복, 셔플 활성화 구현 방식이 별로야 ... 꺼질땐 톤 죽이고 안보이는 회색, 셔플은 빗금, 활성시 원형 테두리가 아니라 흰색이 되면서 조금 커지고, 한곡 반복은 1자가 포인트컬러 / 아니면 처음부터 포인트 컬러".
- 꺼짐: 35% 흰색, 셔플엔 빗금(Icons.SLASH_MARK). 켜짐: 원 배경 없음, 흰색, 1.12배. 한 곡 반복: 화살표 + 포인트 컬러 "1"(Icons.ONE_MARK). 대안(켜짐 = 포인트 컬러)은 `toggle_accent` 설정값, 기본 꺼짐. 샷 u1_toggles_on_white / on_accent / off, 사용자 선택 대기.
- ＋: 제목 위에서 17dp 고정 → 제목 대문자 가운데(baseline − 0.35×글자크기)에 맞춤, 폰과 넓은 카드 모두.

### 2026-12-02 22:0x 넓은 화면 가사 배경 = 커버 블러 (U1-fb)

- 사용자: "가사 배경 걍 커버랑 동일하면 안됨?" (폴드 스플릿, 오른쪽 가사가 어두운 회색). 오른쪽 칸의 검은 베일(SIDE_LYRICS_VEIL 0)을 없애 폰 가사 화면처럼 커버 블러 그대로. 줄 그림자는 유지.
- 테스트: U1 8.2 대비(4.5:1 / 3:1) 검사는 베일이 있을 때만(사용자 결정). backgroundPictures, infoStageCoverAndColourBackground.
- 셔플·반복 스윕 테스트 수정: 위젯 ⋮ 판정은 점 기둥만, 곡 정보는 showWideInfo로, 미니 플레이어에서 열어 스플릿 포함, 테스트 3개로 나눔, 테스트 힙 4 GB.

### 2026-12-02 22:1x 커버 확장 범위 넓힘 (U1-fb)

- 사용자: "3:4로 확장하는거 인물만이 아니면 어떨까?" → "ㄱㄱ". `CoverFill.suits` = 인물 있음 또는 큰 글자 위주 아님(`mostlyLettering`: 96px 회색 사본에서 밝기 차 90 넘는 경계가 10% 넘으면 글자 위주). 글자 위주 커버는 블러(C) 유지.
- 좋아요 곡 미리 확장은 충전 중일 때만(Pregen.chargingNow). 보는 곡은 바로.
- 설정 문구 3개 언어 갱신(cover_model_group/note, pregen_note). 테스트 coverExtensionSkipsBigLettering.
- 후속: 사용자가 모델 후보 비교 요청("모델도 좀 여러가지 골라봐").

### 2026-12-02 22:2x 확장 커버 바로 읽기, 커버 롱프레스 들림 (U1-fb)

- "바로 로딩이 안됨": 디스크에 있는 확장 커버를 만드는 스레드(낮은 우선순위, 다른 커버 생성 중이면 대기) 대신 별도 io 스레드에서 바로 읽음.
- "앨범아트 롱프레스로 넘어갈때 넘어가기 전에 살짝 들리는 애니메이션": 누른 지 110ms 뒤부터 롱프레스 시간까지 커버가 3.5% 커짐(LIFT_GROW), 손을 떼거나 움직이면 내려앉고, 확정되면 뒤집히며 내려앉음.
- 테스트: 스윕은 재생 중을 큐 버튼처럼 올림(sheetInfo 기본값이 곡 정보라서 setPanel(2)만으론 곡 정보가 떴음), 음질 줄 누락 이유 출력. lyricsPageGoesFullScreen 3.5초 기준. infoStageCoverAndColour·tabletOnItsSide 4:6/landSwap 기준.

### 2026-12-02 22:0x PrismUiTest.deviceMusicAndPlayerStyles 실패 (0.9.269)

- 실패 문구: "Album recovered tracks via search fallback expected:<1> but was:<0>". 가사 가림막 변경(546c62f, `SIDE_LYRICS_VEIL` 0)과는 무관합니다. 앨범 검색 대체는 `Spotify.IO` 실제 스레드에서 돌고, 테스트는 메인 루퍼 시계만 700ms 넘긴 뒤 바로 판정해서 CI가 바쁘면 스레드가 아직 안 끝납니다(타이밍 경합).
- 수정: 판정 전에 실제 시간으로 최대 5초까지 결과를 기다립니다. 기대값(1곡)은 그대로입니다.

### 2026-12-02 22:1x 3:4 커버 확장: 실험적 "모든 앨범 확장" 설정 (사용자 "3:4 확장기능에 실험적 으로 모든 앨범 적용하는 기능 넣자")

- 설정 → 저장공간 → 커버 확장 모델 묶음에 "모든 앨범 확장 (실험적)" 스위치를 추가했고, 기본값은 꺼짐입니다. 켜면 큰 글자 커버도 늘립니다(`CoverFill.PREF_ALL`, `suits(ctx, cover)`). 바꾸는 즉시 건너뛴 커버를 다시 판정합니다(`rejudge`).
- 좋아요한 곡을 미리 늘리는 작업은 여전히 충전 중일 때만 합니다. 끄더라도 이미 만든 확장은 "생성된 확장 커버"에서 지울 때까지 남습니다.
- 테스트: `coverExtensionSkipsBigLettering`가 기본값이 꺼짐인지, 켜면 글자 커버도 늘리는지 확인합니다.

### 2026-12-02 22:2x 버전 다시 정리 (사용자 "알파 1.0.0 안해도 되니까 다시 정리" → "그랴")

- `versionName`을 `주.부.수`로 바꾸고 0.1.0부터 다시 셉니다. 새 기능은 부, 고침은 수가 오릅니다(`.github/semver.py`, 시작점 `.github/version-base`).
  빌드 번호는 `versionCode`에만 둡니다(계속 커짐). APK 파일 이름은 `siren-<버전>-b<빌드>-<커밋>.apk`. 규칙은 `docs/VERSIONING.md`.
- 빌드 목록은 새 이름을 위에, 이전 빌드를 "이전 이름" 묶음으로 나눠 보여 줍니다.

### 2026-12-02 22:4x 넓은 화면 재생 띠: 기기 이름 공간 (사용자 "이정도면 버즈4 프로 전문 보여줄만 한데..." → "무조건 플리 우선이야. 버즈 아이콘을 조금 오른쪽으로 가도 공간확보는 되니까")

- 출력 아이콘(44dp 상자)을 띠 오른쪽 끝에서 8dp → 2dp(`WIDE_OUT_EDGE_DP`)로 옮기고, 기기 이름이 아이콘 상자의 빈 왼쪽 여백으로 8dp(`WIDE_OUT_INTO_ICON_DP`) 들어가게 했습니다(글리프와는 2dp 떨어짐). 플리 제목과의 간격은 16 → 12dp. 합쳐서 기기 이름 자리가 26dp 늘어납니다.
- 플리 우선: 공간이 모자라면 예전에는 플리 제목을 줄여 기기 이름에 최소 72dp를 줬는데, 이제 플리 제목은 줄이지 않고 남은 자리가 72dp보다 적으면 기기 이름을 접습니다(아이콘만).
- 테스트: 넓은 띠 테스트의 "이름은 아이콘 왼쪽" 기대값을 "글리프와 겹치지 않음 + 아이콘이 끝에서 2dp"로 바꿨습니다(사용자 결정).

### 2026-12-02 22:4x 버전: 빌드마다 한 걸음

- 처음 규칙이 커밋마다 올라가서 빌드 538이 0.1.9가 됐습니다. 이제 이전 빌드(목록) 기준으로 빌드 하나에 최대 한 걸음: 기능이 있으면 0.x+1.0, 고침만 있으면 끝 숫자 +1, 앱 변경 없으면 그대로. 535~538은 무시하고 다음 빌드는 0.1.1부터. APK 빌드는 한 번에 하나씩.

### 2026-12-02 22:5x 태블릿: 분할을 열면 하단바가 밀림 ("하단바 쏠림", 사용자 "아 그거 태블릿에서 분할 열면 밀리는 그거잖아")

- 원인: 태블릿 줄의 탭 너비(`rowTabW`)를 그때그때 페이지 영역 너비의 9%로 정해서, 플레이어가 옆에 열리면 탭이 좁아지고 막대가 줄어들며 탭 위치가 바뀌었습니다.
- 수정: 탭 너비를 플레이어 없는 창 전체 기준으로 고정합니다(`Dock.keptTabW`). 페이지 영역이 그 막대보다 좁을 때만 들어가는 만큼으로 줄이고, 왼쪽 끝은 그대로라서 오른쪽 끝만 들어옵니다.
- 테스트: `tabletSplitLeavesTheBottomBarInPlace`(1280dp, 1400dp 태블릿): 분할 전후 막대 왼쪽 끝과 높이가 같고, 들어가면 너비도 같음.

### 2026-12-02 23:0x CI 5faa1c4 실패 정리 (430개 중 5개 실패)

- `lyricsPageGoesFullScreen`: 내 변경(3.5초) 뒤 테스트의 5초 기대값이 남아 있었습니다. 사용자 결정("3.5초")대로 `NowPlaying.LYRICS_HIDE_MS` 기준으로 바꿨습니다.
- 패널 점검(폴드·와이드 폴드 전체 화면의 가사, Sing, 재생목록, 곡 정보): 재생 버튼은 보이는데 음질 줄이 숨은 채(INVISIBLE, 투명도 0)로 남는 경우. 앞서 접힐 때 숨긴 것이 돌아오지 않은 것으로 보입니다. 재생 버튼이 그려지는 동안에는 음질 줄도 같이 보이게 했습니다(`badgeWithTransport`).
- 남은 것: `infoStageGapMeetsTheCoverWithoutASeam`(이음새 36), `infoStageShowsTheWholeCover`(707 가장자리) — 실제 이음새일 수 있어 기대값을 바꾸지 않았습니다.
- 버전: 빌드 540이 0.1.1로 나와 한 단계씩 오르는 규칙이 동작합니다(539는 고치기 전이라 0.1.10).

### 2026-12-02 23:2x 확장된 커버인지 표시 (사용자 "확장된 앨범인지 아닌지 구분법이 뭐지?" → 제안 "ㅇㅇ")

- 플레이어 ⋮ 메뉴에 "확장된 커버"를 넣었습니다. 지금 커버가 확장되어 그려질 때만 보이고(`fillOnCover`), 누르면 재생성 / 미러로 바꾸기(설정 목록과 같은 동작)를 고릅니다.
- "생성된 확장 커버"가 비었을 때 안내문이 "사람이 있는 커버"만 말하던 것을 그림 커버 전부(큰 글자 제외)로 고쳤습니다.
- 테스트: `coverFillReplacesTheMirrorsWhereThereIsOne`가 확장일 때만 메뉴 항목 조건이 켜지는지 확인합니다.

### 2026-12-02 22:5x 플래토 위 블러, 가사 배경, 전체화면 회색 띠, 가로 플래토 반대로

- "플래토 위가 블러처리에 가려지는데?": 폰 미러의 블러가 너무 빨리 차올라 플래토 위를 덮었습니다. `mirrorSpeed`로 폰에서는 플래토 카드 위(제목 24dp 위)에서 블러가 MIRROR_BLUR_AT_CARD(0.45)만큼만 차도록 늦췄습니다.
- "가사의 배경 블러를 끼얹기로 했는데 딱히 없는둣": 폰 가사 화면 뒤에 표지+미러를 흐리게 만든 한 장(`drawPouredCover`, 96px, 0.9)을 깔았습니다.
- "전체화면 플래토 뒤에 이상한 블러 있음"(폴드 울트라 전체화면, 플래토 왼쪽 회색 띠): 넓은 화면의 플래토 바닥을 플레이어 전체 기준(`drawImmersiveBackWhole`)으로 그립니다.
- "가로화면 플래토 동작이 반대라니까? 가사 확장되면 좌측에 축소 플래토. 아닐땐 우측에 가사 미리보기와 확대 플래토": 키 큰 가로 창(landSwap)에서 패널이 닫혀 있으면 오른쪽 열에 전체 플래토(띠 바로 위), 가사·대기열·곡 정보가 열리면 왼쪽 표지 아래 축소 플래토. 이전 "A" 배치를 뒤집었고, 테스트 기대값도 사용자 결정으로 바꿨습니다(`assertSideWholeCardRight`, `assertSideFoldedCardLeft`).

### 2026-12-03 Accompanist만 추정 채우기로 다시 비교 (L1-H, 사용자 "가사 라이브러리가 둘 다 단어단위 지원을 안하는걸로 보였음" → "ㅇㅇ")

- 확인: amlv는 원래 줄 단위만. Accompanist는 단어 단위를 지원하지만, 사용자가 본 곡(飛ぶ時)은 줄 단위 가사라 단어 타이밍이 없었고, 우리 가사 화면은 줄 단위 가사도 글자 수로 채웁니다(`NowPlaying.estimatedProgress`, 12-01 "단어 단위"). 그 추정을 Accompanist에 넘기지 않아 줄만 밝아졌습니다.
- 이제 단어 타이밍이 없는 줄은 글자 하나당 음절 하나로, 우리 화면과 같은 시간에 채워지게 넘깁니다(`LyricsLab.estimatedSyllables`; 공백은 앞 글자에 붙임). 비교 화면은 Accompanist만(설정 > 디버그 > 가사 애니메이션 비교). amlv는 다시 넣지 않음.
- 테스트: `ScreenChangeTest.lyricsLabShowsAccompanistWithTheEstimatedFill`(음절 수·시간이 우리 화면의 채움과 같은지).

### 2026-12-03 가사 애니메이션 비교 정리: 둘 다 채택 안 함 (L1-H, 사용자 0.14.0에서 "둘 다 지금보다 별로 아니야?")

- 플레이어 가사 화면은 지금 방식 그대로. Accompanist lyrics-ui·lyrics-core 의존성, 소스로 넣었던 amlv(`com.dokar.amlv`), `LyricsLab.kt`, 설정 > 디버그의 비교 화면, 문자열(lyrics_lab_*, 3개 언어), `.github/shots.txt`의 lyrics_lab_ 항목을 뺐습니다.
- 테스트 정리(삭제한 기능의 테스트): `ScreenChangeTest.lyricsLabShowsBothViews` 1개.

### 2026-12-03 폰 가사 화면이 상태바 높이만큼 내려가던 문제 (L1-H, 사용자 "가사 사라지는게 빨라서 좁게 쓰네" → 1분 뒤 "?? 멀쩡해짐")

- 원인: 가사 전체 화면의 보이는 범위(`applyChrome`)를 그 순간의 상태바 높이로 계산한 칸 위치에서 잡았습니다. 레이아웃 전에 상태바 높이가 잠깐 다르면 범위·Aa/Sing이 36dp 아래로 밀린 채 다음 그리기까지 남았습니다.
- 이제 가사 칸이 실제로 놓인 위치(`panelHost.getTop()`)에서 계산하고, 레이아웃이 칸을 옮기면 한 번 다시 계산합니다(`chromeHost`).
- Aa·Sing 위치와 위쪽 페이드는 정상 상태(사용자 두 번째 스크린샷) 그대로.
- 테스트: `ScreenChangeTest.lyricsWindowFollowsThePaneNotTheStatusBarOfTheMoment`.

### 2026-12-03 분할 가사의 목록·Aa·Sing을 ⋮ 줄에 (L1-H, 사용자 "싱, aa 버튼 등 삼점메뉴랑 줄 맞추기", "삼점메뉴 실종")

- 원인: 키 큰 창의 분할 가사에서는 버튼이 ⋮ 한 줄 아래였고, Sing이 ⋮ 자리를 덮었습니다.
- 이제 모든 분할(폴드 울트라·태블릿 포함)에서 버튼이 ⋮ 줄 가운데에 맞고 ⋮ 왼쪽에서 끝납니다(`lyricsChipsOnMoreRow`). 짧은 창에서만 가사가 버튼 옆까지 올라옵니다. 커버 화면 전체 가사(아래 재생 버튼 유지)는 전처럼 재생 버튼 위.
- 테스트: `ScreenChangeTest.lyricsButtonsOnTheMoreRowAndMoreShows`.

### 2026-12-03 01:0x 폰 미러가 플래토 위까지 보이게, 축소된 재생바에서 열 때 플래토 옆 띠

- "아니 가려져..": 0.5.1에서도 표지 아래 100dp쯤부터 미러가 뿌연 안개가 되어 플래토 위 가사 미리보기 자리에 미러가 없었습니다. 앞서 바꾼 `mirrorSpeed`는 몰입형이 아닌 미러에만 걸려 있었고, 실제로 그려지는 몰입형 미러(`mirrorStrips`)는 그대로였습니다. `blurCurve`를 길이의 20%까지 기다렸다가(BLUR_WAIT) 90%에서 다 차도록 바꾸고, 폰에서는 미러가 길이 전체에 걸쳐 사라지게(MIRROR_MELT_PHONE 1) 했습니다. MIRROR_LOOK 7: 디스크에 남은 예전 미러는 쓰지 않습니다.
- "하단 재생바 축소(가운데로 쏙 들어감) 상태에서 열면 플래토 좌우 블러 이상해": 플래토가 뒤 배경을 플레이어가 좁은 바에서 올라오던 중에 마지막으로 그린 채 남아 있었습니다. 플레이어 rect, 표지, 미러 세기가 바뀌면 플래토를 다시 그립니다. 테스트 `plateauOpenedFromTheCollapsedBarTakesTheWholePlayerBehindIt`.

### 2026-12-03 01:1x 폴드 울트라 전체화면 미러 모서리 ("동그라미 미러 어색함")

- 위 모서리: 위 미러가 표지 가장자리를 넘어 옆 미러 위에 반쯤 겹쳐 그려지고, 옆 미러의 위쪽은 위로 갈수록 사라졌습니다. 그런데 표지를 그대로 뒤집은 위 미러(drawImmTop)는 끝까지 선명해서, 모서리가 잘리고 흰 빛이 도는 것처럼 보였습니다. 이제 위 미러는 표지 폭까지만 그리고, 모서리의 옆 미러는 위까지 그대로 올라갑니다.
- 플래토 옆: 아래 미러를 표지 가장자리에서 흐리게 지우고 그 끝 열을 옆으로 늘여 옆 미러와 겹쳤습니다. 그래서 표지 아래 선을 따라 계단이 생기고, 표지 모서리에서 아래로 기둥 경계가 생겼습니다. 이제 아래 미러는 표지 폭까지 온전히 그립니다. 모서리(`drawV4Corner`)에서는 표지 아랫선 쪽은 옆 미러를, 표지 옆선 쪽은 아래 미러의 끝 열을 쓰고, 그 사이를 모서리 기준 각도로 섞습니다.

### 2026-12-03 01:2x 폰 가로 플레이어 ("펀치홀 대응 없음 / 플래토 동작 망가짐 / 가사 이상하게 나옴")

- 폰 가로(키 480dp 미만)도 태블릿·폴드와 같은 규칙을 따릅니다(`landSwap` 높이 조건 제거). 가사가 닫혀 있으면 오른쪽 열에 전체 플래토(모든 버튼)가 재생바 바로 위에 있고, 가사 미리보기는 플래토 바로 위에 붙습니다. 가사·대기열·곡 정보를 열면 왼쪽 표지 아래에 축소 플래토가 나옵니다.
- `phoneSide`: 표지는 창 맨 위부터(상단바 밴드와 그 위 블러 없음, `stageWashH` 0) 그리고 펀치홀 오른쪽(`Ui.cutL`)부터 온전히 그립니다. 크기는 축소 플래토가 표지 아래에 들어갈 만큼으로 정해서, 플래토가 표지를 가리지 않습니다.
- 테스트 `landscapePhonePlayerFitsTheWindow`: 펀치홀 32dp를 두고 표지 위치, 전체 플래토의 버튼, 미리보기 위치, 패널을 연 상태(가사·대기열)의 축소 플래토 위치를 확인합니다.

### 2026-12-03 01:3x 폰 재생바 출력 이름 ("연결 없을때는 이 휴대폰 / 간격 좁히기 / 재생 중 사라짐")

- 폰 자체 스피커일 때도 아이콘 옆에 "이 휴대폰"을 표시합니다(`outDisp`). 한국어 `this_phone`도 "이 휴대전화"에서 "이 휴대폰"으로 바꿨습니다.
- 출력 이름을 아이콘 안쪽 여백으로 6dp 들였습니다(`STRIP_OUT_INTO_ICON_DP`).
- "재생 중"은 항상 윗줄에 남깁니다. 출력 이름이 재생목록 줄 오른쪽에 들어가면 거기에 표시하고, 들어가지 않으면 윗줄의 "재생 중 · 이름"으로 붙입니다. 테스트 `phoneOutputNameIsInTheStrip`도 이 규칙에 맞게 바꿨습니다(사용자 결정).

### 2026-12-03 01:4x 태블릿 하단바 크기, 폴드 울트라 분할 5:5 고정

- "태블릿은 하단바 사이즈가 달라짐": 탭 폭을 플레이어를 열었을 때 페이지 영역에 들어가는 폭으로 늘 맞춥니다(`Dock.keptTabW`). 그래서 플레이어를 열든 닫든 하단바의 크기와 위치가 같습니다. 테스트 `tabletSplitLeavesTheBottomBarInPlace`는 이제 폭이 항상 같아야 통과합니다.
- "폴드 울트라 가로는 4:6 분할일때만 잘 되고 5:5, 6:4일땐 고장남. 근데 이기능 없애고 폴울 가로 5대5 고정": 거의 정사각형인 화면(`nearSquareScreen`)은 페이지와 플레이어 분할이 5:5 한 곳뿐입니다(`SplitRatio.panelStops`). 핸들은 남겨서 끝까지 끌면 전체화면으로 갑니다. 테스트에서 823dp 창의 40%/60% 드래그는 5:5로 돌아오는지 확인하도록 바꿨습니다.

### 2026-12-03 01:30 피드백 8–14 묶음 (사용자 번호 목록)

- 8 패널 열고 닫기 버벅임: 움직이는 동안 크기마다 배경을 새로 요청하고 플래토 블러를 매 프레임 다시 그리던 것을 멈춤. 움직이는 동안은 있는 배경을 늘려 쓰고, 멈추면 한 번 맞춤.
- 9 분할 핸들: 손가락 아래에서 그립이 스프링으로 커졌다가(4x24dp → 6x48dp) 놓으면 돌아옴. 경계선도 함께 서서히 나타남. 테스트 `splitGripSwellsUnderTheFingerAndSettlesBack`.
- 12 Connect 목록의 Siren 기기: Web Playback SDK는 항상 Computer로 보고하므로 이름으로 폰/폴더블/태블릿 아이콘.
- Connect 자동 이동: 기기가 등록될 때 빈 세션인지 Spotify에 먼저 물어보고, 다른 기기에 세션(재생/일시정지)이 있으면 가져오지 않음.
- 13 랩드 카드: 기울어진 그림과 띠 제거, 아티스트 사진 한 장을 카드 오른쪽 절반에 위아래 꽉 찬 직사각형으로. 홈 제목은 글자 잉크 기준으로 계정 버튼 줄 가운데에 맞춤.
- 9 추가(사용자 01:37, Claude 앱 녹화): 녹화에서 Claude 앱은 핸들을 끄는 동안 양쪽 화면이 손가락을 따라 실시간으로 다시 배치됨(선만 움직이고 놓을 때 한 번 배치하던 방식과 다름). 페이지와 플레이어 패널이 끄는 동안과 스프링으로 미끄러지는 동안 매 프레임 따라옴. 취소되면 원래 자리로.
- 전체화면에서 뒤로 가기: 분할이 가능한 창이면 먼저 분할로 돌아가고, 다음 뒤로 가기에 닫힘.
- 전체화면 플래토 재정의(사용자 01:35, 01:36): 폴드 울트라·태블릿 가로에서 가사·대기열·곡 정보를 열면 플래토는 축소 없이 통째로 커버 아래 왼쪽, 발끝은 오른쪽 재생 중 바와 같은 줄. 폰·커버 화면 가로는 축소 유지. 폴드 울트라 세로 분할은 재생 중 바도 플래토와 함께 커버 아래(왼쪽 칸). 테스트 기대값을 이 결정에 맞게 바꿈(`assertSidePaneCardLeft`, 세로 분할의 바 위치 단언 2곳, `infoStageCardAlwaysHoldsTheControls`의 접힘 조건).
- 14 확장 커버(사용자 결정 01:30): 3:4 하나, 아래로만 확장. 위는 항상 미러, 확장 아래로 미러 계속. 한 번 만든 확장본을 모든 배치(전체화면, 가로)에서 바로 씀. 테스트 `coverFillReplacesTheMirrorsWhereThereIsOne` 기대값을 이 결정에 맞게 바꿈(위: 채움 → 미러, 요청 크기: 0 / 171).

### 2026-12-03 02:4x 0.7.0 피드백 묶음

- 오른쪽 열 시안 B(세로 가운데), 왼쪽 커버 B-2(왼쪽 폭 그대로, 아래 끝을 재생 띠에 맞춤, 3:4 확장도 같은 정렬, 가사 열면 위로) 사용자 선택. 이 화면 상단바 블러 없음. 가로 키 큰 창(폴드 울트라·태블릿)은 5:5 고정 (`landB()`).
- 커넥트 튐 원인: 태블릿의 Siren이 반복 상태가 자기 선택과 다르다고 보고 자기 인앱 플레이어 id를 붙여 반복을 다시 보냄 → 기기를 지정한 명령이 세션을 태블릿으로 옮김 → 폰도 똑같이 되돌림. `activeDeviceId`는 스포티파이가 알려준 재생 기기, 반복 복원은 재생 중인 기기만.
- 확장·분할 복귀 버튼 제거. 전체화면에서 핸들이 왼쪽 끝에 머무르고 오른쪽으로 끌면 분할로. 하단바 전체화면 버튼 제거, 커버 2초 길게 누르기로 전체화면.
- 라이브 드래그: 끄는 동안 페이지는 폭만 다시 배치, 재구성은 놓은 뒤 한 번. 분할 열고 닫을 때 타일이 새 칸으로 미끄러짐(배치 한 번, 변환만). 뒤로가기는 페이지를 플레이어 밑에서 먼저 재구성.
- 셸프 모션: Cider 녹화처럼 평평·같은 크기. 테스트 `cardPoseIsFullSizeInTheMiddle…`를 `cardPoseStaysFlatAndFullSizeLikeTheModelPlayer`로 바꿈(사용자 결정).
- 테스트 기대값 변경(사용자 결정): 반복 한 곡 '1' 흰색, 확장 버튼/분할 복귀 버튼 없음(핸들 확인으로), 하단바 전체화면 버튼 없음(커버 2초 누르기로).
- 보류: 펼칠 때 확대·새로고침은 안쪽·바깥 화면 밀도가 달라 액티비티가 다시 만들어지는 것이 원인(`onConfigurationChanged`의 `recreate()`). 고치려면 밀도 변경을 앱 안에서 처리하는 큰 변경이 필요. 자가 진단 화면 녹화는 MediaProjection 동의 창과 포그라운드 서비스가 필요해 다음 묶음으로.
- 폰 가로 오른쪽 세로 알약은 시스템 볼륨 패널(앱 요소 아님).

### 2026-12-02 00:5x Apple Music 로그인이 유지되지 않음 (사용자 "애플 뮤직 로그인을 기억하지 못함")

- 원인 후보 셋을 모두 막음: (1) WebView 쿠키가 디스크에 늦게 써져 앱을 빨리 닫으면 로그인 쿠키가 사라짐 → 로그인 직후, 화면을 떠날 때(`onPause`), 닫을 때 `CookieManager.flush()`. (2) 시작할 때 MusicKit 인스턴스가 로그인을 되살리기 전에 "로그인 안 됨"을 보고해 로그인 카드가 뜸 → 전에 로그인한 기기(`apple_signed_in`, 값은 참/거짓뿐)는 "로그인 복원 중"으로 기다리고, 11초 동안 몇 번 다시 확인. (3) MusicKit이 스스로 되살리지 못할 때 → 페이지 자체 저장소(localStorage `siren.am.mut`)에 둔 사용자 토큰으로 되살리고, 그래도 안 되면 조용한 `authorize()`(Apple 로그인이 살아 있으면 창 없이 끝남). 토큰은 페이지 안에만 있고 네이티브로 넘어오지 않음. 로그아웃하면 지움.
- 이 APK에서 한 번 더 로그인해야 "전에 로그인함"이 기록됩니다(예전 APK는 기록하지 않음).
- [실기기] 로그인 → 앱을 최근 앱에서 지우고 다시 열기 → 로그인 카드 없이 보관함이 보이는지. 휴대전화 재시작 뒤에도.
- CI 정리: 가사 "Aa"·재생목록 버튼은 가사가 있을 때만(알림 문구 위에는 없음). 시트의 작은 전송 버튼은 버튼이 커져도 예전 크기(약 40dp)로. 가로 폰 카드의 이전/재생 간격은 버튼 반폭 합 + 2dp 이상. 펴기 복귀: 커버화면에서 접힌 경우만 전체화면 유지(`sideOnWide = !Ui.cover()`).
- 테스트 변경: `topStackOrder` — 미러 줄무늬를 재는 구간을 이전·재생 버튼의 터치 영역 사이에서 그려진 아이콘 사이로(버튼이 커져 커버화면에서 터치 영역 사이가 몇 dp뿐; 기준값은 그대로). `choiceCardsShareOneHeight` — 설정에서 반사 블록이 없어졌으므로(다른 스레드 77246d4) 반사 행이 없으면 건너뜀.

### 2026-12-01 23:xx 나무위키 통째 재배치, 유튜브 공식 자막, 블로그·웹 가사 (L1-H, 사용자 "어차피 줄바꿈 문제니까 대충 맞는것만 싱크 찾아서 나무위키껄 통째로 때려박으면 되잖아", "일부 노래는 유튜브에 공식이 있고 거기에 자막이 있잖아", "지인배포용이니까 약관 무시", "구글에 서치를 해서 나무위키를 후크 하면 제목 차이는 살리겠는데", "나무위키 아닌 블로그, 웹에서도 가사 긁어오게")

- 나무위키 통째 재배치(`Lyrics.namuRetime`): 문서의 줄을 싱크 가사 글자 위치에서 차례로 찾아 시각을 정하고, 문서 줄을 그대로 씁니다(줄바꿈이 달라도 됨). 문서 줄의 절반 이상(글자 기준)이 맞아야 하고, 못 찾은 줄은 앞뒤 사이에 둡니다. 디스크 캐시 `lyrics_v10`. 예전에 저장한 "나무위키 + 기계 번역" 가사도 한 번 다시 묻습니다.
- 유튜브 공식 자막(`LyricsYouTube.kt`): 곡의 공식 영상(가수 채널이나 인증 채널, 제목 일치, 커버·반응 제외, 길이 −15초~+150초)의 업로더 자막만 씁니다(자동 생성·자동 번역 제외). 한국어 자막은 원어 자막과 시간으로 짝지어 번역으로, 가사가 아무 데도 없으면 원어 자막을 싱크 가사로 씁니다. 나무위키 다음, Genius 앞.
- 블로그·웹(`LyricsWeb.kt`, 제공처 "블로그·웹"): DuckDuckGo HTML 검색, 안 되면 Bing 검색으로 "가수 제목 가사 번역"을 찾아 블로그(네이버는 모바일 페이지, 티스토리 등)를 읽습니다. 원문 줄 아래 한글 1~2줄을 발음·번역으로 나누고(한국어에만 있는 모음·받침 비율로 판단, 페이지 전체 다수결), 가장 큰 가사 덩어리만 씁니다. 싱크 가사에는 나무위키와 같은 재배치로 붙이고 싱크 가사에 없는 블로그 줄은 버립니다. 나무위키·유튜브·Genius 다음, 기계 번역 앞.
- 웹 검색으로 나무위키 문서 찾기: 나무위키 문서 이름 후보가 모두 없을 때 "site:namu.wiki 제목 가수"로 검색해 나온 문서를 읽습니다(가수 이름이 문서에 있어야 함, 가수 문서 자체는 제외). 진단 첫 줄에 "web search: 문서명".
- 가사 직접 연결: 블로그 등 다른 https 페이지에서도 "이 가사 연결"이 됩니다(검색·영상 사이트 제외).
- 약관: 지인 배포용이라 사용자 지시로 유튜브·블로그·검색 모두 한국어 앱에서 기본 켜짐. 못 찾은 곡은 14일 동안 다시 묻지 않습니다(`cache/lyrics_yt_miss.json`, `cache/lyrics_blog_miss.json`, 캐시 비우기로 지움).
- 클라우드에서 유튜브·DuckDuckGo·Bing·나무위키에 접속이 안 되어 페이지 형식은 알려진 형식과 테스트용 가짜 페이지로만 확인했습니다. 실기기 확인 필요.
- 테스트: `LyricsYouTubeTest.kt` 6개, `LyricsWebTest.kt` 6개, `LyricsPickTest.kt` 재배치 2개. `PrismUiTest`의 제공처 수 10 → 11.

### 2026-12-02 01:5x yure.me 번역, HTML 기호 (L1-H, 사용자 "https://www.yure.me/translation/vaundy-replica 여기꺼 쓰고싶어", 美電球 스크린샷 "&lsquo;정말 부족해&rsquo;")

- yure.me(`LyricsYure.kt`, 제공처 "yure.me", 기본 순서 나무위키 바로 다음, 한국어 앱에서 기본 켜짐): 주소를 `translation/가수-제목`(소문자, 하이픈)으로 만들어 보고, 제목이 일본어 문자면 "site:yure.me 가수 제목" 웹 검색으로 찾습니다. 페이지 글(후리가나 제외, span 나란히 배치도 읽음) 또는 스크립트 데이터(JSON 문자열)에서 원문·발음·번역을 읽어 나무위키처럼 싱크에 맞춥니다. "이 가사 연결" 버튼도 yure.me 페이지를 받습니다.
- 클라우드에서 yure.me에 접속할 수 없어 실제 페이지 형식은 확인하지 못했습니다(두 가지 형식을 가정한 테스트만). 실기기 확인 필요.
- HTML 기호: 이름 있는 기호 전체(따옴표, 말줄임표 등)와 두 번 이스케이프된 것("&amp;lsquo;")까지 풀고, 모든 출처의 결과와 이미 저장된 가사를 읽을 때도 풉니다. 통합 브랜치의 같은 수정(3fa494b)과 합침.
- 테스트: `LyricsYureTest.kt` 6개. `PrismUiTest`의 제공처 수 11 → 12.

### 2026-12-02 홈 배경 앨범 색 (U1-fb, 사용자 "홈화면 배경에 앨범컬러 블러 넣는건 어디감")

- 확인: 앨범 색 그라데이션(`AlbumTint`)은 D4(2322be5)부터 탐색 화면에만 있었고, 홈에는 들어간 적이 없습니다(지워진 것 아님).
- 홈(`Pages.HomePage`)에도 탐색과 같은 방식으로 깔았습니다: 페이지 내용의 배경, 화면에 보일 때만 곡을 따라감. 설정 스위치는 같은 것 하나(`explore_album_wash`), 이름을 "홈·탐색 화면에 앨범 색"으로 바꿈(3개 언어).
- 테스트: `ScreenChangeTest.homeAlbumWashShows` 추가(스크린샷 `home_album_wash`).
- 테스트 변경(0c2395f에서 실패, 내 변경 때문): `PrismUiTest.deviceMusicAndPlayerStyles`의 "catalog TTL is 30 min"은 `/artists/abc/albums`로 쟀는데, 0c2395f에서 아티스트 발매 목록·앨범을 12시간으로 늘렸습니다(사용자 지시: 할당량 소진 대응). 30분 확인은 다른 카탈로그 경로(`/artists/abc/top-tracks`)로 옮기고, 발매 목록 12시간 확인을 새로 넣었습니다.

### 2026-12-02 앨범 색 전체 화면 (U1-fb, 사용자 "그라데이션 전체 화면으로 적용")

- 원인: 앨범 색은 페이지 내용 위쪽 380dp에만 그렸고, 태블릿처럼 넓은 화면에서는 반경이 커서 380dp 지점에서도 색이 남아 줄처럼 끊겼습니다.
- `AlbumTint`: 이제 화면 전체에 그립니다. 포인트 색은 왼쪽 위, 보조 색은 오른쪽 아래에서 번지고, 각각 반경 끝에서 정확히 0이 되어 어디에도 경계가 없습니다. `HEIGHT_DP` 삭제.
- 홈·탐색: 내용(`content`)이 아니라 스크롤 뷰(`scroll`)의 배경으로 옮겨, 스크롤해도 화면에 고정됩니다.
- 테스트 변경(사용자 지시로 동작이 바뀜): `AlbumTintTest.exploreTintWashesTheTopOnly` → `albumTintCoversTheScreenWithoutAnEdge`. "380dp 아래는 색 없음" 확인을 "아래쪽도 보조 색이 있음 + 세 세로줄에서 한 줄 차이가 알파 3 이하(경계 없음)"로 바꿈. `ScreenChangeTest`의 두 앨범 색 테스트는 배경 위치를 `content` → `scroll`로.


### 2026-12-02 유레 수정, 출처 창 줄이기, 유레를 웹 검색으로, 벅스 (L1-H, 사용자 "유레.미 연결 결과 왜이랴", "가사 출처 너무 길게 뜨는데 해결바람", "웹 검색 가사 기능 자동으로 묶이게 좀 해줘. 유레 강제가 아니라 웹 전체를 대상으로", "한글가사 벅스라던가 이런데선 못가져와?")

- 유레 "$L9 / J-POP 가사 번역 / 애니메이션" (83945e2, 먼저 APK 14180cd로 전달): 실제 페이지(클라우드에서 받음)는 Next.js App Router라 가사 HTML이 `self.__next_f.push([1,"…"])` 데이터 묶음의 텍스트 행(`3c:T…,`) 안에 원문 / 발음 / `<mark>`번역 순서로 들어 있습니다. 예전 코드는 스크립트 문자열을 읽어 메뉴와 `$L` 참조를 가사로 잡았습니다. `LyricsWeb.pagePairs`가 데이터 묶음을 풀어 HTML로 읽고 `$…`·JSON·클래스 목록 줄을 거릅니다. 디스크 캐시에 `$L9` 같은 줄이 있는 가사는 버리고, 직접 연결한 가사면 같은 주소로 한 번 다시 연결합니다(`Lyrics.hasJunkLines`).
- 출처 창(가사 정보 시트): 가사·번역·연결 줄 다음에 "출처: 사용함"인 것만 한 줄씩, 물어봤지만 못 찾은 곳은 "못 찾음: 이름들" 한 줄. 진행 중인 것(나무위키 찾는 중, 가사 영상 읽는 중)은 그대로 보입니다. "자세히 보기"로 예전처럼 전체 기록, 복사는 항상 전체 기록.
- 유레를 웹 검색으로: 제공처 "yure.me"와 `LyricsYure.kt`(주소를 이름으로 만들어 바로 찾던 것)를 없애고 "블로그·웹"을 "웹 검색"으로 이름을 바꿔 나무위키 바로 다음에 둡니다. 웹 검색 결과 중 블로그와 주소에 translation/lyric/가사가 들어간 페이지를 먼저 읽고, yure.me처럼 데이터 묶음에 가사가 있는 페이지도 같은 방식으로 읽습니다. "이 가사 연결"에 yure 주소를 넣으면 웹 페이지로 연결됩니다. 이미 저장된 "yure.me · …" 가사는 그대로 씁니다.
- 벅스(`LyricsBugs.kt`, 제공처 "벅스", QQ 다음, 기본 켜짐): 검색 페이지 → `player/lyrics/T/<id>`(싱크, "초|줄"을 "＃"로 이음) → `N/<id>`(일반). 클라우드에서 실제 형식 확인(아이유 좋은 날, YOASOBI 夜に駆ける). 첫 요청이 429와 쿠키를 주면 `LyricsNet`이 그 사이트 쿠키만 기억하고 한 번 더 요청합니다. 외국 곡은 일반 가사가 원문 / 발음 / 번역 3줄씩이고 싱크는 발음만인 경우가 있어, 싱크 발음 줄마다 원문과 번역을 찾아 붙입니다. 발음만 있고 짝을 못 찾으면 쓰지 않습니다. 일본 곡 제목이 로마자("Bidenkyu")로 올라가 있어 일본어 제목으로는 잘 안 맞습니다.
- 멜론·지니·바이브: 가사가 앱 안이나 로그인 뒤에만 있어 넣지 않았습니다.
- 테스트: `LyricsYureTest.kt` → `LyricsWebPageTest.kt`(yure 주소 만들기 테스트 `pageAddressFromTheNames`는 기능 삭제로 지움, yure 제공처 테스트는 웹 검색이 yure 페이지를 찾는 테스트로 바꿈), `LyricsBugsTest.kt` 5개. `PrismUiTest`의 제공처 수 13 → 12(벅스 추가, yure 삭제).
- 실기기 확인 필요: 출처 창 모양, 벅스 응답(폰 IP에서 429가 나는지), 웹 검색이 yure 페이지를 찾는지.

### 2026-12-02 재생 띠 이름 잘림 (사용자 12-01 11:30 "출력 기기이름 안잘리고 플레이리스트 이름도 안잘릴 방법 생각햐봐", 12-02 제안 승인 + "두께 조금 늘려야겠네")

- 폰 전체화면 플레이어 아래 재생 띠: 윗줄 "재생 중" 자리에 출력 기기 이름(이 휴대전화 스피커면 그대로 "재생 중"), 오른쪽에는 기기 아이콘만. 윗줄을 누르면 기기 메뉴.
- 아랫줄 플레이리스트 이름이 아이콘 앞까지 전체 폭을 씀. 두 줄 다 그래도 길면 천천히 흐름(marquee). 펼친 화면 띠는 기존 한 줄·접기 규칙 그대로.
- 띠 높이 64dp → 72dp (`STRIP_H_DP`, 커버 화면은 아래 버튼과 공간이 없어 64dp 유지). 띠는 위쪽 빈 공간으로만 커지고 재생 버튼·커버는 그대로. 흐르기는 커버 페이지에서만(가사·대기열 뒤에서는 멈춤).
- 테스트 `phoneOutputNameIsInTheStrip`는 U1 3.3(이름을 아이콘 옆 96dp)에서 새 요청대로 바꿈: 윗줄 이름, 아이콘과 겹치지 않음, 흐름 켜짐, 스피커면 "재생 중".
- [실기기] 버즈 연결 시 윗줄 이름, 긴 플레이리스트 이름 흐름, 띠 두께.

### 2026-12-02 웹 검색에 네이버·다음 블로그 검색 (L1-H, 사용자 "브라우저로 가사찾기에서 이게 구글 최상단에 떴는데 자동으로 연결이 안되어있움", j-pop-playlist.tistory.com/547 = Vaundy カーニバル)

- 원인: 클라우드에서 확인하니 DuckDuckGo HTML 검색은 봇 확인 페이지(HTTP 202, "anomaly")만 주고, Bing은 한국어 질의를 무시한 엉뚱한 결과를 줍니다. 티스토리 글 자체는 `<p>` 한 줄에 원문 / 발음(span) / 번역(span) 순서라 기존 읽기로 읽힙니다.
- 고침: 블로그 찾기(`LyricsWeb.blogSearch`)를 네이버 블로그 검색 → 다음 블로그 검색 → DuckDuckGo → Bing 순서로. 네이버는 결과마다 `data-url`, 다음은 공유 데이터 `"TH_WEB_URL_0"`에서 글 주소를 읽습니다(블로그 첫 화면 주소는 뺌). 둘 다 같은 곡에 티스토리 글과 네이버 블로그 글 10여 개를 돌려줬습니다. 읽는 페이지 수 4 → 5. 나무위키 문서 찾기는 그대로 DuckDuckGo/Bing.
- 출처 창: 가사·번역 줄의 "Web"을 사이트 이름(네이버 블로그는 블로그 아이디까지)으로 보여 주고, 요약의 "웹 검색: 사용함 · 사이트" 줄을 누르면 그 페이지가 열립니다(`Result.webPage`, 디스크 키 "wp"). 페이지가 기록되지 않은 예전 웹 가사는 한 번 다시 찾습니다.
- 클라우드 환경 허용 호스트 추가(사용자 환경 siren): j-pop-playlist.tistory.com, html.duckduckgo.com, www.bing.com, search.daum.net, search.naver.com.
- 테스트: `LyricsWebTest` + 2개(네이버·다음 결과 읽기, 네이버가 찾은 티스토리 글이 싱크 가사에 붙음).

### 2026-12-02 탐색 앨범 크기 고정 (U1-fb, 사용자 "탐색은 앨범 크기가 작아지네", 녹화)

- 원인: 탐색 칸 크기를 페이지 폭(창 − 플레이어 옆 패널)에 맞춰 한 줄에 4개가 들어가게 했기 때문에, 패널이 열리면 덮개가 작아졌습니다(1759757에서 제자리 크기 조정으로 바꾼 뒤에도 같음). 홈은 창 폭 기준(`Widgets.squareDp`)이라 그대로였습니다.
- `ExplorePage.shelfPageW()` = 창 폭. 패널이 열려도 덮개 크기는 그대로이고, 한 줄에 보이는 개수만 줄어듭니다. 폴드를 펴고 접을 때(창 폭이 바뀔 때)는 전처럼 새 크기.
- 테스트: `ScreenChangeTest.exploreCoversKeepTheirSizeWhenTheSidePanelOpens` 추가.

## 버전 관리 (2026-12-02, 브랜치 `claude/project-thread-et5off` → CI 브랜치 `claude/project-thread-nxjbhz`)

- 사용자 요청: 지금까지의 모든 APK와 앞으로의 APK에 버전 이름. 규칙은 `docs/VERSIONING.md`.
- 개발용 디버그 APK = `0.<묶음>.<번호>` (`.github/versions.tsv`, 사용자 "버전 좀 올려야 볼만한데"로 `0.1.0-dev.N`에서 바꿈),
  versionCode = debug-apk 실행 번호. `app/build.gradle.kts`는 알파 브랜치(`3i0urn`)와
  같은 `sirenVersionName`/`sirenVersionCode` 줄이라 나중에 병합할 때 충돌이 없습니다.
- `u1-shots`의 `builds/`에 버전 이름 붙은 APK와 목록(`builds/README.md`). 예전 `apk/` 이름도 계속 올립니다.
- 태그와 GitHub 릴리스는 만들지 않았습니다(알파는 나중에).

### 2026-12-02 Spotify 요청 한도 (U1-fb, 사용자 "1. 그럴 예정이었어. 2. 굳 3. 고": 친구별 Client ID, 비공식 웹 API 예비, 캐시 강화)

- 배경: 모든 친구가 같은 개발자 앱(Client ID)을 써서 하루 한도를 나눠 먹음 → QUOTA_EXCEEDED(약 8.5시간 대기).
- 친구별 Client ID: 입력 칸·Redirect URI 복사·대시보드 열기는 원래 있었음. Client ID를 다른 값으로 바꾸면 이전 앱의 로그인(새 ID에선
  refresh token이 거부됨)과 Spotify 대기를 지우고 바로 다시 로그인을 엶(`Spotify.switchClient`, 저장된 카탈로그는 유지). 입력 창에
  "대시보드" 버튼, 설정 아래 만드는 법을 5분 순서로 다시 씀(앱 만들기, Redirect URI, Web API·Web Playback SDK 체크, User Management,
  Client ID 복사). 하루 한도에 걸린 상태면 계정 설정에 "이 Client ID의 하루 한도를 다 썼어요, 약 N시간 뒤" 안내.
- 하루 한도 대기: QUOTA_EXCEEDED는 Spotify가 준 대기를 그대로(최대 하루) 지킴. 예전엔 5분마다 다시 물어 같은 답을 받았음. 짧은 429는 전처럼 최대 5분.
- 캐시 강화: 앨범·앨범 곡·곡은 7일 신선/60일 보관, 아티스트·발매 목록·인기곡·관련 아티스트는 1일/30일, 검색 6시간/30일, 나머지 카탈로그
  30분/24시간, 보관함·재생목록은 그대로 5분/24시간. 메모리 캐시 360 → 600개. 디스크 캐시는 시작 20초 뒤 60일 지난 것을 지우고 120MB를
  넘으면 오래된 것부터 100MB까지 지움(`Spotify.pruneDiskCache`).
- 웹 플레이어 예비(`SpotifyOpen.kt`, `SpotifyOpenMap.kt`, 설정 "한도에 걸리면 웹 플레이어에서 불러오기", 기본 켜짐): 사용자가 명시적으로
  승인한 예외(CLAUDE.md "남의 토큰 사용" 금지에 대한 예외, Apple Music 웹 플레이어와 같은 선). 공식 API가 429(짧은 대기든 하루 한도든)를
  주고 저장된 답도 없을 때만, 숨은 WebView의 open.spotify.com(로그인 없이 방문자 세션)이 자기 내부 질의(api-partner pathfinder,
  persisted query)를 보내고 그 답을 개발자 API 모양으로 바꿔 평소 캐시에 저장. 토큰은 페이지 밖으로 나오지 않음(브리지는 nonce, 페이지
  주소는 open.spotify.com만). 10분 안 쓰면 WebView를 닫음. 지원: `/artists/{id}`, `/top-tracks`, `/related-artists`, `/artists/{id}/albums`
  (본인 발매는 페이지별, 참여 앨범은 프로필에서 첫 페이지), `/albums/{id}`, `/albums/{id}/tracks`, `/search`. 미지원: `/tracks/{id}`,
  보관함·재생목록·재생(전과 같이 대기).
- CI 확인(`.github/workflows/spotify-web-probe.yml`, 결과 `u1-shots/probe/spotify-web/`): 웹 플레이어의 익명 토큰은 api.spotify.com/v1의
  모든 경로에서 바로 429라서 쓸 수 없음. pathfinder는 페이지 안에서 직접 보낸 질의가 200으로 답함(client-token 없이도). 질의 해시는
  2026-12-02 값을 기본으로 두고, 페이지가 스스로 보내는 질의에서 새 해시를 배워 저장. 해시가 바뀌어 PersistedQueryNotFound가 나면 그 질의를
  쓰는 화면으로 페이지를 보내 새 해시를 배운 뒤 한 번 더 물음. 폰 브라우저 UA로는 세션을 받지 못해(CI) 데스크톱 UA를 씀.
- 곡 정보 패널은 대기 중에도 웹 예비가 켜져 있으면 카드를 물음(`Spotify.catalogWaiting`).
- 테스트: `SpotifyOpenMapTest.kt` 8개(실제 응답 저장본 `src/test/resources/spotify-open/`, 색·공유 필드 잘라냄), `PrismUiTest` TTL 확인 변경.
- [실기기] 하루 한도 상태에서 아티스트·앨범·검색이 채워지는지, 새 Client ID로 바꾸면 바로 로그인 화면이 뜨고 한도가 풀리는지.

### 2026-12-02 구글 검색(숨은 브라우저), 나무위키 찾기도 네이버로, 폰 점검 함수 (L1-H, 사용자 "그럼 나무위키는?", "구글은 안됨?", "앱에 그런동작 확인 디버그 세팅을 넣어")

- 나무위키 문서 찾기도 DuckDuckGo/Bing이라 같은 이유로 막혀 있었습니다. 네이버 웹 검색은 "site:namu.wiki"를 지켜서(클라우드 확인: いばら, 怪獣の花唄, replica 문서가 나옴) 순서를 구글 → 네이버 웹 → DuckDuckGo/Bing으로. 가수 문서의 하위 문서("Vaundy/디스코그래피")는 뺍니다.
- 구글(`LyricsGoogle.kt`): 그냥 요청하면 "자바스크립트를 켜라" 페이지만 와서, 화면에 안 보이는 WebView로 검색하고 결과 제목(h3)의 링크를 스크립트로 읽습니다. 앱으로 통하는 브리지 없음, www.google.com 밖으로는 이동 금지, 이미지 안 받음, 검색마다 새로 만들고 버림, 9초 제한. 로봇 확인(/sorry/)이 뜨면 바로 다음 검색으로. 블로그 찾기 순서: 구글 → 네이버 블로그 → 다음 블로그 → DuckDuckGo → Bing. Custom Search API는 새 키 발급이 막혀 안 씀. 클라우드에서는 WebView를 돌릴 수 없어 실기기 확인 필요.
- 폰 점검: `LyricsWeb.probeReport(track, 검색어)`가 엔진별(구글, 네이버 블로그, 다음 블로그, DuckDuckGo, Bing, 나무위키용 구글·네이버 웹) 걸린 시간·응답·상위 링크와, 지금 곡에 대해 찾은 나무위키 문서, 읽을 페이지와 페이지별 가사 줄 수를 보고서로 돌려줍니다. 엔진 하나씩은 `LyricsWeb.probe(engine, query, log)`(`ENGINES` = google, naver, daum, ddg, bing, namu; 막히면 log에 "blocked:" 줄). 화면은 "Add one-tap on-device self test" 스레드의 원터치 점검이 이 함수들을 부릅니다. `LyricsGoogle.viewer`에 뷰를 넣으면 숨은 브라우저가 보이고, 로봇 확인을 직접 풀 수 있게 1분 기다립니다.
- 테스트: `LyricsWebTest` + 3개(구글 먼저, 네이버 웹으로 나무위키 문서, 점검 보고서). 기존 `nothingFoundIsNotAskedAgainSoon`의 요청 수 2 → 3(네이버 웹 검색이 하나 늘어서).
- 출처 이름(사용자 "주소로 쓰면 너무 길고 이름만 떼와"): 페이지의 `og:site_name`(네이버 블로그는 이게 "네이버 블로그"뿐이면 `naverblog:nickname`)을 `Result.webName`(디스크 키 "wn")에 저장, 출처 창과 가사 위 한 줄에서 주소 대신 이름. 이름이 없는 페이지는 주소(사이트). 가사 맨 위 한 줄(사용자 "가사 맨 위에 출처 표기하게 하자")은 `Lyrics.sourceLine(ctx, r)` = "가사 LRCLIB · 번역 짱짱이의 짱짱한 일상"; 가사 화면 배치는 U1 스레드가 넣습니다.

## 원터치 자가 진단 (2026-12-02, 브랜치 `claude/project-thread-iwi8ik` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 요청: "원 터치로 니가 필요한 검증동작 수행하고 자동 결과 레포트까지. 검색 뿐 아니라 앱에서 확인하는 모든걸 원터치로".

- 위치: 설정 맨 아래 "디버그" 그룹 > "자가 진단" (`SelfTestPage.kt`), 실행기는 `SelfTest.kt`.
- 한 번 누르면 차례로: 기기·앱 정보 → 플레이어 배치(커버·가사·대기열, 넓은 화면은 곡 정보까지 패널을 바꿔 가며 PixelCopy 캡처 + 규칙 검사: 플래토 폭 = 앨범 폭(반화면 미리보기 예외), 미러, 음질 배지, 커버가 열을 채우는지) → 접기·펴기 기록(앱 시작 후 창 크기 변화, 액티비티 재생성 여부, 새 크기 첫 프레임까지 시간) → 소리 출력(OutputSpec, 배지 문구, 출력 장치 목록, `AudioInfo.debugRaw`: 코덱 상태 원문·벤더 파라미터) → Spotify(Client ID 앞뒤 4자만, 로그인, 대기/쿼터, `/me` 한 번, 웹 플레이어 대체로 앨범 하나, 캐시 통계 `Spotify.stat*`) → Apple Music(쓴 적 있을 때만: 페이지 준비, 로그인 유지, 쿠키 이름만, Widevine 수준) → 가사(지금 곡 결과와 모든 진단 로그, 제공처별로 지금 곡 + 샘플 3곡, 나무위키 3곡) → 웹 검색(`LyricsWeb.ENGINES`/`probe`, 가사 스레드가 맞춰 줌, 지금 곡의 `probeReport`) → 영상 OCR 단계별(`LyricsVideoOcr.probe`: 모델, 그려 넣은 한글 줄 읽기, 디코더, 유튜브 검색, 스트림 클라이언트, 앞 3MB 다운로드와 프레임 디코드·OCR) → 프레임(FrameStats).
- 읽기 전용: 재생은 건드리지 않음. 가사 조회는 `selftest-<id>`로 돌려 실제 곡에 캐시·못 찾음 기록을 남기지 않음. 플레이어는 캡처 동안 열렸다가 원래 패널/닫힘으로 돌아감.
- 보고서: `files/selftest/report.md`, `report.json`, `shots/*.jpg`(반 크기). 화면에 항목별 결과(눌러서 상세·복사), zip 공유(ShareProvider가 `.zip`도 서빙), 텍스트 복사.
- 자동 업로드: 사용자가 넣은 GitHub fine-grained 토큰(SecureVault, `selftest_gh_token`, Contents 읽기·쓰기)으로 `IHAIVAL/siren`의 `selftest-reports` 브랜치 `reports/<시각>_<버전>_<모델>/`에 커밋 하나로 올리고 `reports/LATEST`를 갱신(Git data API). 스레드는 `git fetch origin selftest-reports`로 읽음. 저장소가 공개라 토큰·쿠키 값·계정 이름은 넣지 않음.
- 기존 코드에 넣은 것(동작 변경 없음): `Lyrics.probeProvider/probeNamu`, `NowPlaying.selfTestLayout/selfTestPanel/selfTestPanelShown`, `AudioInfo.debugRaw`, `Spotify` 캐시 카운터와 `diskCacheSize`, `MainActivity` onCreate·onWindowResized에서 화면 변화 기록, 설정 루트의 디버그 그룹.
- 테스트: `SelfTestTest` 6개(규칙 판정, 보고서, zip 서빙).
- [실기기] 미확인: 실제 실행, PixelCopy 캡처, GitHub 업로드.
- 12-02 05시 (사용자 "검사 항목도 이번에 비율별 스샷 만드는거 보고 확인"): CI의 화면 비율 모음(`screenMatrixPictures`)과 같은 상태를 기기에서도 차례로 찍고 검사. 처음과 각 안내 단계마다 페이지+재생바(`_pages`), 재생바로 연 플레이어(넓은 창이면 분할 `_split`), 분할이면 전체화면(`_full`)까지 커버·가사. 안내 단계 끝에 Android 화면 분할 들어가기·나오기(60/45초, 건너뛰기 가능) 추가. 0.9.81 보고서의 커버 비율 오탐(2단은 열 절반 기준, 1단 가사 머리 썸네일 제외)도 고침. [실기기] 다음 빌드에서 확인.

### 2026-12-02 자가 진단 보고서를 중계 서버로 자동 전송 (사용자 "이거 테스터들이 자동으로 너한테 전송하게 API키 사용 가능한가? 매월 100달러 어차피 있는데", "아무튼 그런식으로 부탁해", 브랜치 `claude/project-thread-ix3nug`)

- 키를 APK에 넣지 않고 작은 중계 서버 `relay/`(Cloudflare Worker, 무료 플랜)를 둠. GitHub 토큰과 Anthropic API 키는 Worker secret에만 있음.
- 흐름: 앱 `SelfTest.viaRelay` → `POST /v1/begin`(보고서 글, 서명된 ticket) → 스크린샷마다 `/v1/file`(base64) → `/v1/finish`.
  finish가 `selftest-reports`에 커밋 하나(보고서, 스크린샷, `summary.md`, `usage/<월>.json`, `reports/LATEST`)를 만들고 이슈를 엶.
  요청을 셋으로 나눈 이유: 무료 플랜의 요청당 CPU 시간(10ms) 안에 들게.
- 남용 방지: 앱 키(`X-Siren-Key`, CI가 계정 ID에서 만들거나 `SELFTEST_APP_KEY` secret), 하루 30개·모델당 10개(한국 시각), Claude 요약은 월 20달러 상한(사용액은 `usage/<월>.json`), 크기·장수·그림 형식 검사, ticket HMAC과 같은 폴더 재전송 거절.
- 요약: `claude-opus-5-5`, effort low, max_tokens 4000, 보고서 앞 6만 자, 서버 측 fallback(`fallbacks: "default"`). 보고서당 약 5~15센트. 모델은 `wrangler.toml`의 `SUMMARY_MODEL`.
- 개인정보: 앱 `SelfTest.scrub`가 보고서(md, json, 복사 텍스트)에서 토큰·Bearer·JWT·이메일·쿠키 값·32자리 ID·Spotify 사용자 ID·긴 문자열과 이번 실행에서 본 블루투스 기기 이름을 가림. 서버가 같은 패턴으로 한 번 더.
- 앱: 빌드에 중계 주소가 있으면 "개발자에게 보내기"(토큰 불필요, 검사 후 자동 전송 기본 켬). 중계가 안 되고 토큰이 있으면 토큰으로, 둘 다 없으면 zip 공유 그대로. 주소·키는 `BuildConfig.SELFTEST_RELAY_URL/KEY`(debug-apk.yml이 secret으로 채움, 로컬·테스트 빌드는 빈 값).
- 배포: `.github/workflows/selftest-relay.yml`(테스트, 번들 확인, secret이 있으면 `wrangler deploy` + `secret bulk`). 버전 고정: wrangler 4.165.0, @anthropic-ai/sdk 1.14.0 (npm 배포일 2026-11-18, 11-24).
- 사용자가 할 일: Cloudflare 계정·API 토큰·Account ID, GitHub fine-grained 토큰(Contents, Issues 읽기·쓰기), Anthropic API 키를 저장소 secret 4개로 (`relay/README.md`).
- 2026-12-02 11:4x KST 사용자가 secret 4개를 넣음 → 배포 성공. 배포 후 `relay/scripts/check.mjs`가 실제 서버를 점검(응답, 틀린 키 거절, begin). 커밋 메시지에 `[relay-e2e]`가 있으면 가짜 보고서를 끝까지 보내 커밋·요약·이슈까지 확인. 서버 주소(workers.dev 하위 도메인)는 로그에 가림.
- 2026-12-02 12:0x 예산 알림 (사용자 "토큰 바닥나면 안내"): 이번 달 요약 사용액이 상한의 80%를 넘을 때, 상한에 닿을 때(각각 한 달 한 번), Anthropic API가 크레딧·사용 한도 오류를 줄 때(하루 한 번) `[relay] …` 이슈를 엶. 표시는 `usage/<월>.json`의 `alerts`. finish 응답의 `notice`(budget80/budget/credit)를 앱이 "개발자에게 보내기" 줄에 덧붙여 보여 줌. 테스트 2개 추가/수정.
- 2026-12-02 14:0x 스크린샷 보기 (사용자 "웹 서버로 올라오는 스크린샷 내가 점검 가능하게"): 보고서 폴더마다 `README.md`(GitHub가 폴더 목록 아래에 보여 줌)에 요약, FAIL·WARN 표, 스크린샷 격자(3열, 눌러서 원본). 사진 밑에는 그 사진을 찍은 검사의 결과(report.json 항목 detail의 `shot: <이름>` 줄). 이슈 본문에도 FAIL·WARN 표와 작은 스크린샷.
- 테스트: `relay/test/relay.test.js` 8개(전체 흐름, 키, ticket 위조·재전송, 그림 검사, 일일 한도, 월 예산, 동시 커밋, scrub), `SelfTestTest`에 3개 추가(보고서 scrub, 일반 줄 보존, 테스트 빌드는 중계 없음).
- 2026-12-02 21:1x 자주 지적한 것도 진단 (사용자 "자동 진단 개선 필요ㅡ 내가 자주 지적하는것들도 확인"): 새 검사
  - 재생: `PlayWatch`가 ▶와 노래 시작을 기록하고 2~3초·6~8초 뒤 다시 봄(▶로 되돌아감, 위치가 안 움직임, 이 폰에서 재생인데 소리 없음 `isMusicActive`). 진단의 "재생" 섹션이 최근 기록으로 판정(최근 5번 중 하나라도 실패면 FAIL), 지금 재생 중이면 2.5초 동안 위치와 소리 확인.
  - 미러 이음새: 커버 화면 스크린샷을 찍을 때 커버 위·아래 경계의 픽셀을 비교(경계 한 줄의 변화가 주변 줄보다 3배 넘게 크면 "선", 미러 쪽이 평평한 줄로 시작하면 "띠"). WARN만, 숫자는 상세에.
  - 플래토: 커버와 폭이 같을 때 좌우 위치도 같아야 함(3dp 넘게 밀리면 FAIL).
  - 하단바: 상태마다 "bottom bar" 항목. 분할이 열려도 탭 바 자리가 그대로인지, 바가 자기 영역 가운데인지(8dp 넘으면 WARN), 열리는 동안 한 프레임에 48dp 넘게 뛰는지(`Dock.selfTestLayout`, Choreographer로 매 프레임 기록).
  - 가사: 일본어·영어 원문 줄 가운데 한국어 줄이 3줄 이상·10% 이상이면 "번역이 원문에 섞임"(지금 노래와 소스별 샘플 모두). 웹 가사는 읽은 페이지 중 번역 있는 가사가 0이면 WARN, 검색 응답이 없으면 FAIL.
  - 배터리: 백그라운드에 1분 넘게 있었던 마지막 구간의 CPU 시간과 많이 쓴 스레드(`/proc/self/task`), 1.5% 넘으면 WARN, 5% 넘으면 FAIL.
  - Spotify 요청 제한은 기존 "sign-in and request limit" 항목이 계속 봄.
- 2026-12-02 21:1x 테스터가 직접 올리기 (사용자 "진단 자동보내기 외에 테스터가 직접 불만 업로드 할수 있게"): 설정 > "의견·문제 보내기"(`FeedbackPage`, `Feedback`). 글 + 갤러리 사진 최대 8장(사진 선택기, 권한 없음, 긴 변 1600px JPEG) → 같은 중계 서버 `kind: "feedback"` → `selftest-reports` 브랜치 `feedback/<시각>_<버전>_<모델>/`(feedback.md, shots, README) + `[feedback] …` 이슈. 요약은 안 붙임, 하루 40개(`MAX_FEEDBACK_PER_DAY`, 보고서 한도와 따로), 이슈에서 @멘션 막음. 앱 버전·모델·화면 크기·최근 재생 기록·화면 변화가 함께 가고 scrub를 거침. 중계가 없는 빌드는 공유 시트로.
- 테스트: relay 2개 추가(피드백 흐름, 피드백 한도), `SelfTestTest` 5개 추가(번역 섞임, 미러 선·띠, 웹 페이지 집계, 하단바 규칙, 플래토 밀림).

### 2026-12-02 장르 둘러보기 아트 (U1-fb, 사용자 "장르 둘러보기 아트가 없네")

- 검색 화면 장르 칸(`SearchPage.genreTile`): 색 그라데이션과 이름은 그대로 두고, 오른쪽 아래에 그 장르 노래의 앨범 덮개를 25° 기울여 넣었습니다(72dp, 칸 밖으로 조금 나가게 잘림). 불러오면 서서히 나타나고, 로컬 음악이거나 로그인 전에는 전처럼 색만.
- 덮개는 탐색 화면 장르 줄과 같은 검색(`ExplorePage.GENRE_QUERY`, 첫 페이지)의 첫 앨범 덮개입니다. `Spotify.getQuick`이라 탐색을 한 번 봤으면 요청 없이 저장된 답으로 바로 나옵니다.
- 테스트: `ScreenChangeTest.genreTilesHaveArt` 추가.


### 2026-12-02 02:xx Apple Music 로그인이 튕김 (사용자 "애플뮤직 로그인 튕기는건 여전하네")

- 원인: Android WebView에서 Apple 로그인 팝업(`authorize.music.apple.com`)이 끝나면 세션 쿠키(`media-user-token`, `itre`, `itspod`, `itua`, `pldfltcid`, `pltvcid`)가 로그인 호스트(`.authorize.music.apple.com`, `.mediaauth.apple.com`)에만 남고 `music.apple.com`에는 오지 않음. 그래서 페이지가 `auth.music.apple.com/auth/v2/web`에서 403을 받고 1초쯤 뒤 MusicKit이 스스로 로그아웃함. 같은 증상과 해결: megarohas/apple-music-android-tv 이슈 #2(v1.0.7에서 해결). 앞서 넣은 flush/복원 대기는 이 문제를 고치지 못함.
- 수정: 로그인 창이 닫힐 때와 앱 시작 때, `music.apple.com`에 `media-user-token`이 없고 로그인 호스트에는 있으면 위 쿠키만 `Domain=.apple.com; Path=/; Secure`(180일)로 같은 WebView 쿠키 저장소 안에서 옮기고 flush 후 페이지를 다시 엶. 다른 쿠키는 옮기지 않음. 값은 로그·설정·파일 어디에도 남기지 않고 네이티브 코드가 보관하지 않음(CookieManager 안에서만 이동).
- 2c54dd7의 페이지 저장소 토큰 백업(`siren.am.mut`)과 `'restore'` 명령은 뺌(지금은 남은 값을 지우기만 함). MusicKit이 받은 토큰을 다른 경로로 되밀어 넣으면 오히려 403 뒤 로그아웃을 부를 수 있어서.
- 테스트: `AppleMusicTest.signInCookiesLeftOnTheSignInHostAreCopiedToAppleCom`, `cookieHeaderParsing`.
- [실기기] 이 APK에서 한 번 로그인 → 보관함이 계속 보이는지(1~2초 뒤 로그인 카드로 돌아가지 않는지) → 앱을 최근 앱에서 지우고 다시 열어도 로그인 상태인지.
- 2026-12-02 추가(사용자 "자가진단 이거 가로세로 전환이랑 폴더블 전환은 어케 해?"): 플레이어 점검 뒤 화면 아래 카드로 한 단계씩 안내(가로로 → 세로로, 접히는 폰은 펼치기/접기 후 다시 회전, 마지막에 처음 모양으로). 창 크기가 바뀌어 목표 모양이 되면 넘어가고, 30초 또는 "건너뛰기"면 건너뜀. 단계마다 액티비티 재생성 여부(재생성이면 실패), 새 크기 첫 프레임 ms, 커버·가사 패널 캡처와 규칙 검사. 접히는 폰은 `android.hardware.sensor.hinge_angle`로 판단. 밀도 변경으로 액티비티가 다시 만들어져도 지금 화면의 액티비티를 따라감.

### 2026-12-02 자가 진단 0.9.53의 가사·웹 검색 결과 고침 (L1-H, 사용자 자가 진단 보고서)

- 다음·Bing: 폰 브라우저 User-Agent로 물으면 결과 링크가 없는 모바일 페이지가 옴(HTTP 200, 0개). 앱 자신의 User-Agent로 물으면
  데스크톱 결과(다음 블로그 `TH_WEB_URL_0` 9개, Bing `b_algo` 10개, 클라우드에서 확인). 네이버·DDG는 그대로 브라우저 UA.
- 구글(숨은 WebView): 링크를 `h3` 안의 것만 읽었는데 폰 결과 화면은 `role="heading"`을 씀. 제목 링크 → `#rso/#search/#main` 안의
  외부 링크 → 페이지의 외부 링크 순으로 읽고, 0개면 진단에 페이지 제목·주소·링크 수를 남김. 화면 밖이어도 폰 크기로 배치.
  (google.com은 클라우드에서 못 열어 실기기 확인 필요)
- 나무위키 웹 검색: 검색이 같은 가수의 다른 곡 문서도 내놓아 "Vaundy - Gift"가 "1リッター分の愛をこめて"를 읽음. 문서 이름이 곡
  제목(또는 대체 제목)과 맞아야 쓰고(`Lyrics.namuDocNames`), 다른 문자로 된 이름은 제목이 일본어 로마자일 때만(`namuDocFits`,
  "Yuyake" → "夕焼け"). 자가 진단의 나무위키 항목은 자가 진단 스레드의 문서 이름 확인(같은 시각에 들어옴)을 씀.
  (실제 가사 화면에서는 줄 대조로 이미 걸러지고 있었음: "Namuwiki's lines did not match these lyrics")
- YouTube 가사·가사 영상 검색: 앱 UA의 "(Android)" 때문에 m.youtube.com으로 넘어가고, 그 페이지는 데이터를 `'\x7b…'` 문자열로
  담아 0개. www.youtube.com에는 "(Android)" 없이 묻고, 문자열 형태도 읽음. 클라우드에서 검색 결과(공식 MV 포함) 확인. 자막은
  클라우드 IP가 로그인 요구를 받아 확인 못 함(실기기 확인 필요).
- SimpMusic: API가 `403 "This API is only available to SimpMusic clients"`. 다른 앱에는 닫힘. 자가 진단 줄에 HTTP 코드를 보이게 함.
  출처를 뺄지는 사용자에게 제안.
- 테스트 추가: `aNamuwikiArticleOfAnotherSongIsNotTaken`, `daumAndBingAreAskedAsSirenNotAPhoneBrowser`, `thePhonePagesQuotedDataIsReadToo`.
- SimpMusic 출처 삭제 (사용자 결정 카드 "빼기", 02:43): 출처 목록·조회·설정 요약에서 뺌. 저장된 순서에 남은 "simpmusic"은 `order()`가 무시.
  `PrismUiTest`의 출처 수 12 → 11 (삭제한 기능의 테스트 정리).
### 2026-12-02 개발자 앱 여러 개를 역할별로 (U1-fb, 사용자 "spotify 한도말인데 계정 하나에 api 5개니까 그거 전부물리면 어떄", "그러면 뭐 재생이랑 검색이랑 에이전트 따로 두는 식이지")

- `SpotifyApps.kt`: 앱 최대 5개. 앱 1은 계정 설정의 Client ID(키 그대로), 앱 2~5는 같은 키에 `_<번호>`(`client_id_2`, `refresh_token_2` 등, 토큰은 SecureVault).
- 역할 4개: 재생 제어(`/me/player`), 검색(`/search`), 아티스트·앨범·곡(그 밖의 카탈로그), 보관함·재생목록(`/me`, `/playlists`, `/users`).
  역할마다 먼저 갈 앱을 정하고(기본 앱 1), 그 앱이 기다려야 하면(짧은 429든 하루 한도든) 로그인된 다음 앱으로 바로 다시 보냄.
  모든 앱이 기다릴 때만 `Spotify.cooldownUntil`(화면이 보는 대기)이 걸리고, 그 뒤에 저장된 답과 웹 플레이어 예비가 전처럼 대신함.
  재생 명령은 짧은 429면 같은 앱에서 기다리고(전과 같음), 그 앱이 하루 한도를 다 썼을 때만 다른 앱으로 감.
- 앱마다 대기를 따로 저장(`rate_cool_<n>`, `rate_quota_<n>`), 재시작 뒤 복원. 예전 빌드의 대기 하나는 앱 1의 것으로 봄.
- 로그인: 앱마다 PKCE 로그인(같은 Redirect URI, `pkce_slot`으로 어느 앱인지 구분). 앱 2~5는 로그인 뒤 그 앱으로 `/me`를 물어 앱 1과
  같은 계정인지 확인하고, 다르면 로그인을 지우고 "다른 계정" 안내. 계정에서 로그아웃하면 모든 앱의 로그인이 지워짐(Client ID·역할은 남음).
- 설정: 계정 > 개발자 앱 > "개발자 앱 여러 개 쓰기" 화면. 앱 목록(가린 ID · 정상/로그인 필요/약 N시간 대기), 탭하면 Client ID 입력,
  "저장하고 로그인", "지우기". 역할 나누기 4줄(탭하면 로그인된 앱 중 고르기). 설명 문구에 Redirect URI·체크할 API.
- 자가 점검: 설정된 앱마다 한 줄(로그인, 역할, 대기와 하루 한도 여부).
- 설정 백업: `client_id_<n>`, `expires_at_<n>`, `granted_scope_<n>`, `rate_cool*`, `rate_quota*`는 내보내지도 받지도 않음(토큰은 원래 제외).
- 웹 플레이어 SDK(앱 안 재생)는 전처럼 앱 1의 토큰을 씀.
- 테스트: `SpotifyAppsTest.kt` 7개.
- [실기기] 앱 2를 추가하고 로그인되는지, 앱 1이 하루 한도일 때 검색·아티스트가 앱 2로 채워지는지, 다른 계정으로 로그인하면 거부되는지.

### 2026-12-02 0.9.81 자가 진단 후속, 가사 직접 연결에 링크 붙여넣기 (L1-H)

- 자가 진단 0.9.81: 다음 15개, 가사 영상 검색 19개, 나무위키 문서 확인 정상. 남은 것:
  - 구글: 결과 페이지(링크 56~73개)는 받는데 결과 링크 0개. 숨은 WebView가 창에 붙어 있지 않아 그려지지 않으니, 그릴 때 결과를
    넣는 폰 페이지가 비어 있던 것으로 봄. 앱 창(content의 맨 아래, 투명, 터치·접근성 없음)에 붙여 그리게 하고 읽기 대기 5초로.
    또 0개면 링크 예시와 `#rso` 안 링크 수를 진단에 남김.
  - Bing: 64 KB 페이지에서 0개. `li`/`div`의 `b_algo` 블록(h2 없으면 블록의 첫 외부 링크), 없으면 페이지의 `/ck/a` 링크를 읽음.
    0개면 `b_algo`/`/ck/a`/`h2` 수와 링크 예시를 진단에 남김.
  - YouTube 자막 0곡: 이유가 안 찍혀서, 시청 페이지의 재생 가능 상태(`playabilityStatus`)와 자막 트랙 목록, 자막 응답 크기를
    진단에 남기고 자가 진단 줄에 보이게 함. 자가 진단은 14일 "없음" 기억을 무시하고 다시 물음(`LyricsYouTube.probing`).
  - 가사 영상 다운로드 403: YouTube의 봇 차단(재생 증명 토큰) 때문. 우회하지 않음(사용자에게 알림).
- 가사 직접 연결 (사용자 "가사 직접 연결할때 유튜브는 앱으로 넘어가져서 손택이 안됨", "아니면 링크 붙여넣기를 넣어줘"):
  "링크 붙여넣기" 줄 추가(클립보드의 주소를 미리 채움). 기존 줄은 "나무위키 문서 이름"으로 이름만 바꿈(주소도 그대로 받음).
  YouTube 링크(youtu.be, watch, shorts, live, embed)는 그 영상의 자막을 가사로 연결(`LyricsYouTube.timedForVideo`).
- 테스트 추가: `bingsOtherResultShapesAreRead`, `aVideoLinkPastedByHandGivesItsCaptions`.
- 가사 없는 곡 (사용자 "가사 없으면 버튼도 안보임", 스크린샷): "이 곡의 가사가 없어요" 아래에 "가사 직접 연결 ›"을 그리고 누르면
  직접 연결 창을 엶(전에는 더보기 메뉴 안에만 있었음). 플레이어 레이아웃은 그대로.
- 상태(02:54, 사용량 아끼려 일시 중지, 사용자 동의): 코드와 테스트는 통합 브랜치 9143a2f에 들어감. CI 테스트 334개 중 44개 실패는
  기준 커밋(eb1d05e, 45개 실패)과 같은 다른 스레드의 레이아웃 작업 것이고, 새 테스트 7개는 통과.
  남은 일: 위 [실기기] 확인, 확인 결과에 따른 수정. 웹 플레이어 SDK(앱 안 재생)와 재생목록 커버 올리기는 앱 1 토큰 그대로.
- 04:41 재개: 0.9.80(9143a2f) 전달함. 그 커밋 CI 테스트 337개 중 15개 실패, 전부 레이아웃 테스트(ScreenChangeTest 13, PrismUiTest 1,
  SirenForkTest 1)로 다른 스레드 작업이고 Spotify 관련 실패 없음. 클라우드에서 더 확인할 것은 없고 실기기 확인만 남음.
- 실기기 결과(0.9.81, 폴드6 자가 점검 12:54 KST, selftest-reports/reports/20261202-125425_0.9.81_SM-F956N_kskw): 앱 5개 모두
  하루 한도(QUOTA_EXCEEDED), 남은 시간 17063~17071초로 같은 시각에 풀림. 앱마다 자기 토큰으로 물었고 429 답이 정확히 5번(앱마다 1번)이라
  코드가 대기를 복사한 게 아니라 Spotify가 앱마다 같은 답을 준 것. 결론: 하루 한도는 앱이 아니라 계정(사용자) 단위로 같이 씀.
  한 계정에 앱을 늘려도 하루 한도는 늘지 않음. 그동안 앨범은 웹 플레이어 예비로 채워짐(PASS), 캐시 63%.
- 04:49 사용자 "그럼 제거해...": 앱 여러 개 기능 전부 되돌림(24e3663, 132b683 revert). 친구마다 Client ID 하나만 씀.
  지운 테스트(지시로 삭제한 기능의 테스트): `SpotifyAppsTest.kt` 7개. 예전에 저장된 `client_id_<n>`·`refresh_token_<n>` 등은
  `Spotify.init`에서 한 번 지움.

### 2026-12-02 한도 중 보관함·재생목록도 웹 플레이어로 (U1-fb, 사용자 선택 "웹 플레이어로 넓히기")

- 설정 > 계정 > 개발자 앱 아래 "웹 플레이어 로그인": Spotify 자체 로그인 페이지(accounts.spotify.com)를 전체 화면 WebView로 띄움.
  허용 주소는 https `*.spotify.com`만, 브리지 없음. open.spotify.com에 로그인 쿠키(`sp_dc`)가 생기면 닫히고 숨은 페이지를 다시 시작.
  로그아웃은 spotify.com 쿠키만 지움(Apple Music 쿠키는 그대로). 세션은 WebView 쿠키에만 있고 앱으로 넘어오지 않음.
- 웹 플레이어 예비가 새로 맡는 경로(개발자 API가 429이고 저장된 답이 없을 때만, 전과 같은 자리 `Spotify.callCached`):
  `/playlists/{id}`, `/playlists/{id}/items|tracks` → `fetchPlaylist`(로그인 없이도 공개 재생목록, CI에서 확인: 32c08a0, offset·limit 그대로 받음).
  로그인했을 때만: `/me/tracks` → `fetchLibraryTracks`, `/me/playlists`·`/me/albums`·`/me/following?type=artist` → `libraryV3`(필터 하나씩).
  다음 페이지는 개발자 API 모양의 `next` 주소로 주고, 그 주소도 같은 길로 감. `/me/playlists`의 답은 전처럼 `filterPlaylists`를 거침.
- 페이지가 직접 보낸 질의의 변수를 함께 배워(`open_vars_<op>`) 앱의 질의는 그 위에 필요한 값만 덮어씀(Spotify가 변수를 늘려도 따라감).
- 로그인한 답(보관함)은 CI에 계정이 없어 저장해 볼 수 없었음. 알려진 모양대로 읽고, 테스트는 그 모양으로 만든 답(재생목록 답의 곡을 씀).
  읽지 못하면 자가 점검의 "web player library" 항목에 답의 키 구조(값 없음)가 남아 리포트로 고칠 수 있음.
- 하지 않는 것: 저장·팔로우·재생 제어·최근 재생·많이 들은 곡은 개발자 API 그대로.
- [실기기] 웹 플레이어 로그인이 되는지, 한도 중 좋아요 곡·재생목록·저장한 앨범·팔로우 아티스트가 열리는지, 자가 점검 항목 결과,
  로그인한 숨은 페이지가 Spotify Connect 기기 목록에 "웹 플레이어"로 뜨는지.

### 2026-12-02 가사 출처 정리 (L1-H, 사용자 "가사 출처 정리좀 하자", 결정 카드로 하나씩)

- lyrics.ovh 삭제 (카드 "빼기", 05:32): 0.9.81 자가 진단에서 4곡 중 1곡, 나머지는 7초씩 대기. 일반 가사만 주고 Genius가 같은 역할.
  `PrismUiTest`의 출처 수 11 → 10 (삭제한 기능의 테스트 정리).
- 두 묶음 (카드 "두 묶음으로"): 설정 > 가사의 출처 목록을 "싱크 가사"(LRCLIB, NetEase, QQ, 벅스, Kugou)와
  "번역·발음 채우기"(나무위키, 웹 검색, YouTube, Genius) 두 그룹으로 나누고 각자 안에서만 끌어 순서를 바꿈.
  저장은 기존 `lyrics_order` 하나(`Lyrics.setGroupOrder`가 그룹 자리만 바꿈). `Lyrics.order`는 항상 싱크 묶음을 앞에 둠
  (예전에 나무위키를 맨 위로 끌어 둔 저장값도 싱크 묶음 뒤로). 옛 "먼저 물을 출처"(`lyrics_priority`, 끌어 본 적 없는 경우만)는 그대로.
  순서 안내 문구를 묶음 기준으로 고치고, 나무위키 설명의 "맨 위로 끌어 올리세요" 문장을 뺌. 안 쓰게 된 `lyrics_providers` 문자열 삭제.
  `ScreenChangeTest.lyricsProvidersAreDraggedIntoOrder`: 목록 두 개, 각 묶음 구성, 두 번째 묶음 끌기, 옛 저장값 정렬을 확인하도록 늘림.
- Musixmatch 삭제 (카드 "Musixmatch 빼기"): 본인 API 키가 있어야 하고 무료 키로는 가사 일부만, 싱크 없이 옴.
  `Musixmatch.kt`, 조회·후보 검색·자가 진단의 Musixmatch 분기, 설정의 API 키 줄과 설명, `mxm_key*` 문자열 삭제.
  남아 있던 키(암호화)와 상태값(`mxm_api_key`, `mxm_state`)은 시작할 때 `Lyrics.forgetRemoved`가 지움. 백업 제외 목록에는 키 이름을 남김.
  삭제한 기능의 테스트 정리: `LyricsL1Test`의 L1-C 묶음 8개(musixmatchSyncedByIsrcWithCopyrightAndTracking,
  musixmatchWithoutSyncedLyricsSkipsSubtitleCallsAfterwards, musixmatchQuotaPausesCallsForSixHours,
  musixmatchWrongKeyStopsUntilTheKeyChanges, musixmatchFallsBackToTitleWhenTheIsrcIsNotFound,
  musixmatchIsrcComesFromTheTrackOrOneWebApiCall, musixmatchCandidatesAndCheck, musixmatchRunsInTheLookupThroughLyrics),
  후보 동점 순서 검사에서 Musixmatch 후보 하나, `PrismUiTest`의 출처 수 10 → 9.
- 설명 한 줄로 (카드 "한 줄로"): 목록 아래 설명을 "손잡이를 끌어 묶음 안에서 순서를 바꿔요." 한 줄만 남기고
  나무위키·Genius 설명 문구(`lyrics_namuwiki_note`, `lyrics_genius_note`)는 삭제. 묶음 제목이 역할을 말해 줌.

### 2026-12-02 설정 백업에 가사 데이터 (사용자 "설정 저장할때 가사데이터도 저장 가능하게")

- 설정 > 백업에 "가사도 함께 저장" 스위치(기본 켬, `backup_lyrics`). 켜면 백업 파일의 `lyrics`에 파일 이름 → 내용으로 담음:
  찾은 가사(`cache/lyrics_v10`), 직접 고른·연결한 가사(`files/lyrics_pin`), 가사 영상 OCR 번역(`cache/lyrics_ocr`),
  기계 번역 기억(`files/lyrics_trans_mem.json`), 원제목(`files/lyrics_titles.json`). 실패 기록(miss 파일)은 안 담음.
- 불러올 때: 위 자리와 이름 규칙에 맞는 것만 씀(경로 탈출 불가). 곡 파일은 안의 id로 만든 이름과 같을 때만.
  번역 기억·원제목은 휴대폰 것과 합침(같은 키는 백업이 이김). 다 쓰면 메모리 캐시를 비워 바로 반영.
- 큰 파일을 위해 스트림으로 읽고 씀(`android.util.JsonReader`, 새 라이브러리 없음). 상한 4 MB → 512 MB, 파일 하나 4 MB.
  파일은 `format`으로 시작해야 하고, 예전 백업(설정만, 들여쓰기)도 그대로 읽힘.
- 테스트: `F1FeaturesTest.settingsBackupCarriesLyricsWhenAsked`.

### 2026-12-02 가사 영상 읽기 스위치 (사용자 "유튜브 가사 직접 읽기는 설정 접근법이 없나?")

- 가사 영상 속 한글 번역 OCR(`LyricsVideoOcr`)은 YouTube 출처 스위치에만 묶여 있고 자기 설정이 없었음.
  설정 > 가사 "번역·발음 채우기" 묶음 아래에 "가사 영상 속 번역 읽기 (Wi-Fi)" 스위치 추가(`lyr_video_ocr`, 기본 켬).
  YouTube 출처와 이 스위치가 둘 다 켜져야 읽음. 바꾸면 가사 캐시를 비워 바로 반영.
- 해석: "직접 읽기"를 영상 속 자막 읽기(OCR)로 봄. 영상 링크를 곡에 직접 연결하는 건 플레이어 ⋯ > 가사 직접 연결 > 링크 붙여넣기.

### 2026-12-02 유튜브 영상을 가사 출처로 + 앱 안 브라우저 (사용자 "유튜브 영상을 출처로 지정할 방법이 없다", "삼브 호출 하지 말고 그걸로 링크 따자고")

- 가사 직접 연결에서 유튜브 영상 링크(붙여넣기·브라우저의 "이 가사 연결"): 자막이 있으면 그 자막, 없으면 화면 속 한글 줄을
  OCR로 읽어 이 곡의 싱크 가사에 붙임(`LyricsVideoOcr.readNow`, 결과는 곡별로 저장돼 그 영상이 계속 출처). 싱크 가사가 없으면 안 됨.
- 가사 직접 연결 시트에 "영상 속 한글 번역 읽기" 줄: 복사한 유튜브 링크가 있으면 그 영상, 없으면 자동과 같은 검색. 손으로 부른 것이라
  모바일 데이터에서도, 14일 "없음" 기억이 있어도 읽음. 결과(붙임·영상 없음·유튜브가 막음·모델 실패·안 맞음)를 시트에 표시.
- "브라우저로 찾기": 삼성 인터넷 Custom Tab 대신 앱 안 전체 화면 WebView(구글 검색에서 시작). 아래 "이 가사 연결" 버튼이 화면의 주소를 연결.
  https만 열고, 앱 링크(intent:)는 https 대체 주소만 앱 안에서 열며, 유튜브 앱·스토어 등 다른 앱으로는 절대 안 넘김. JS 브리지 없음,
  파일 접근 끔, 혼합 콘텐츠 금지(SpotifyOpen 로그인 창과 같은 설정). Custom Tab 코드와 `LyricsPick$HookReceiver`(매니페스트 포함) 삭제.
- 주의: 0.9.81 기기 보고에서 유튜브 영상 받기가 403/LOGIN_REQUIRED(봇 차단)였음. 우회하지 않으므로 OCR은 막히면 "유튜브가 영상 받기를 막았어요"로 끝남.
- 테스트: `LyricsYouTubeTest.theInAppBrowserKeepsLinksInside`, `aLyricVideoReadByHandAnswers`.

### 2026-12-02 가사 영상 받기 403 해결 (사용자 "그럼 해결법 찾아")

- 0.9.81 자가 진단: 영상 파일 받기가 HTTP 403(ANDROID_VR은 LOGIN_REQUIRED, IOS는 주소는 주지만 받기 403).
- 해결: 파일을 받지 않고 보기. 앱 화면 뒤(투명, 터치 안 받음)의 WebView에서 유튜브 모바일 페이지(m.youtube.com/watch)로 영상을
  음소거 2배속 재생하고, 스크립트가 화면의 프레임을 캔버스에 그려 밝기값만 넘김(640×360 이하) → 기존 OCR(`LyricsVideoOcr`)로 읽음
  (`LyricsVideoWeb.kt`). 광고는 건너뛰기 버튼을 누르거나 끝날 때까지 기다리고, OCR이 밀리면 영상을 잠시 멈춤.
- 파일 받기가 실패할 때(스트림 없음·403)만 이 방법으로 넘어감. 유튜브 페이지 밖 주소는 거부, 앱으로 가는 브리지 없음(evaluateJavascript만),
  파일 접근 끔. 앱 이름으로 위장한 요청이 아니라 일반 방문자처럼 유튜브가 주는 페이지·플레이어를 그대로 씀. 영상은 저장하지 않음.
- 앱 화면이 열려 있어야 함(WebView가 그려지려면 창이 필요). 영상 길이의 절반쯤 걸림.
- 자가 진단에 "watch on YouTube's page" 단계 추가: 24프레임 재생해 크기와 한글 줄이 있는 프레임 수를 보고.
- 테스트: `LyricsYouTubeTest.theWatchedVideoStaysOnYouTube`.

### 2026-12-02 웹 가사 안 가져옴 (사용자 "가사 웹 땡겨오기 또 안된다", Vaundy "replica")

- 증상: 가사 LRCLIB + 번역 Google Cloud Translation, "못 찾음: 나무위키, 유튜브". 구글에는 yure.me·atama.co.kr 번역이 맨 위.
  웹 검색·Genius 줄이 아예 없음 = "not asked"(요약에서 숨김). 가장 그럴듯한 원인: 웹 검색이 고쳐지기 전에 실패해 남은 "못 찾음" 기억(14일).
- 고침: 웹 검색의 "못 찾음" 기억을 새 파일로(예전 기억 전부 버림), 유지 기간 14일 → 3일. 정보 시트 요약에 "지난번 못 찾음"으로 건너뛴
  출처도 "못 찾음"에 표시. 정보 시트에 "다시 찾기"(이 곡의 웹·Genius·YouTube 못 찾음 기억과 이번 실행의 재시도 표시를 지우고 가사를 다시 찾음).
- 확인 못 함: atama.co.kr 페이지 형식(클라우드에서 접속 불가). 기기에서 "다시 찾기" 후 자세히 보기 내용으로 확인 필요.
- `LyricsWebTest.nothingFoundIsNotAskedAgainSoon`: 문구 "kept 14 days" → "kept 3 days"(기간 변경), "다시 찾기" 뒤 다시 묻는지 확인 추가.

### 2026-12-02 가사 출처 시트 번쩍임 (사용자 "가사 출처 띄울때 번쩍임", 화면 녹화)

- 원인: 가사 출처 시트가 가사 뷰 전체(또는 그 위 큰 뷰)를 "시트로 빨려 들어가는 버튼"(`GlassMenu.sheet`의 source)으로 받아서,
  시트가 열려 있는 동안 가사·제목이 통째로 투명해졌다가 닫히면 다시 나타남.
- 고침: `NowPlaying.lyricsInfo`가 뷰 대신 연 자리(RectF)를 받고 source 없이 띄움. 가사 메뉴에서 열면 그 메뉴 버튼 자리, 가사 아래
  출처 줄을 누르면 그 줄 자리에서 펼쳐짐.

### 2026-12-02 영상 읽기 진행률 (사용자 "영상읽기 진도 정도는 알려줬으면 좋겠네", "이거 여기서 기다려야해?")

- `LyricsVideoOcr.progress(id)`(0–99, 없으면 -1)와 `onProgress`. 프레임을 읽을 때마다 영상 시간 / 영상 길이로 갱신, 끝나면 -1.
- 플레이어 가사 위 출처 줄 끝에 "· 영상 읽는 중 NN%"(시트 밖에서도 보임). 가사 직접 연결 시트에서도 1초마다 퍼센트 표시.
- 시트 안내 문구: 창은 닫아도 되고 앱만 열어 두면 끝나고 가사에 붙는다고 바꿈(WebView가 앱 창 뒤에서 재생하므로 앱이 열려 있어야 함).

### 2026-12-02 가사 영상 읽기 배터리 절약 (사용자 "배터리 소모 좀 빠른거같은데", 오늘 CPU 2시간 36분·백그라운드 2시간 54분 화면)

- 가장 무거운 일: 번역 없는 곡을 들을 때마다 앱이 스스로 가사 영상을 숨은 WebView에서 2배속으로 틀고 프레임마다 OCR(검출+인식 ONNX)을 돌림. 앱이 뒤로 가도 창이 살아 있으면 계속됨.
- 바꾼 것: 앱이 스스로 하는 영상 읽기는 충전 중일 때만(설정 > 가사 "가사 영상 자동 읽기는 충전 중일 때만", `lyr_video_ocr_charging`, 기본 켬). 읽는 도중 충전기를 빼거나 Wi-Fi를 벗어나면 멈추고 나중에 처음부터 다시(못 찾음으로 기록하지 않음). 직접 누른 읽기는 그대로.
- 페이지에서 볼 때 프레임 간격 0.5초 → 1초(`WATCH_STEP_MS`, OCR 횟수 절반). 플레이어 크기를 640×360px로 줄이고 360p 화질을 요청(데이터·디코딩 줄임).
- 좋아요한 곡 미리 준비는 이미 Wi-Fi·충전 중(기본)·배터리 여유일 때만 돎.

### 2026-12-02 좋아요한 곡 미리 준비 진행률 (사용자 "미러 일괄 생성. 가사 일괄생성 진도는?")

- 그전: 설정 > 저장 공간에 "N곡 중 M곡 준비됨"과 가사·미러·확장 커버 수가 있었지만 5곡마다만 갱신, 퍼센트·지금 곡·알림 없음.
- `Pregen.position`/`current`/`percent()`: 곡마다 갱신. 설정 줄: "… 준비됨 (P%)", 실행 중이면 "미리 준비 중: i / N"과 지금 곡.
- 실행 중 조용한 알림(채널 `pregen`, 중요도 낮음): 진행 막대(지나간 곡 / 전체), 준비된 수와 퍼센트, 지금 곡. 끝나면 사라짐. 알림 권한이 없으면 띄우지 않음.
- 문자열: `pregen_progress`에 퍼센트 인자 추가, `pregen_notify_title`, `pregen_now` (3개 언어).
- (같은 날, 사용자 "좋아요 한 곡들은 미리 몰아서 생성해두자는 뜻이었어") "가사·미러 미리 만들기" 기본값을 켬으로. 앱을 열면 작업이 잡히고, Wi-Fi·배터리 여유·충전 중(기본)일 때 바로 한 번, 그 뒤 6시간마다 새로 좋아요한 곡까지 만듭니다.
- (같은 날, 사용자 "싱크가사 못찾은놈, 정확한 번역 매치 못찾은 애들 모아서 알려줘") 곡마다 가사에 없는 것(`Song.gap`: 가사 없음, 싱크 없음, 번역 없음, 기계 번역만)을 저장. 찾을 때 한 번, 그 뒤 실행마다 저장된 가사로 다시 봄(영상·페이지·직접 연결로 채워졌을 수 있음). 정확한 번역 = 사이트·영상·제공자 자체 번역(번역 엔진 것만 있으면 "기계 번역만"), 한국어 곡과 번역을 안 쓰는 설정은 제외.
  설정 > 저장 공간 > "못 찾은 곡"(싱크 없음 N곡 · 정확한 번역 없음 M곡) → 두 묶음 목록, 곡을 누르면 가사 직접 연결 창. 실행이 끝나면 요약 알림(준비 수, 싱크 없음, 번역 없음). 새 파일 `PregenGaps.kt`, 테스트 `PregenTest.whatASongsLyricsLack`. `Lyrics.hasTranslations`는 package-private로.

### 2026-12-02 가사 직접 선택: 싱크 가사와 번역·발음 따로 (사용자 "가사 직접 선택할때 가끔 싱크용 가사를 못물어 오던데 둘 다 설정 가능하게")

- 원인: 페이지(나무위키·웹·Genius)나 붙여넣은 가사는 창을 열 때 보이던 가사에만 얹었습니다. 그 가사가 싱크가 아니거나(전에 고른 페이지 결과, 일반 가사) 줄이 맞지 않으면 페이지 줄이 싱크 없이 저장됐고, 반대로 싱크 가사 후보를 고르면 전에 고른 번역 페이지가 사라졌습니다. 다른 버전 가사는 화면용으로 시간을 옮긴 사본이 기준이 되기도 했습니다.
- `LyricsPin`: 고른 것을 둘로 따로 저장합니다. `sync`(싱크 가사 후보와 불러온 그대로의 가사 `syncLyrics`)와 `fill`(나무위키 문서, 페이지 주소, Genius 주소, 붙여넣은 글). 파일의 가사는 둘을 합친 것. 전 형식 파일은 provider로 어느 쪽인지 판단.
- 싱크 가사를 고르면 전에 고른 번역·발음을 다시 읽어 새 싱크 가사에 얹습니다(줄이 안 맞으면 싱크 가사만).
- 번역·발음을 고르면: 직접 고른 싱크 가사가 있으면 거기에(안 맞으면 바꾸지 않고 실패 표시), 없으면 지금 가사(고정된 것이 아니고 싱크일 때), 그것도 안 되면 제공자 싱크 가사를 바로 찾아서(`Lyrics.lookup`, package-private로 바꿈) 얹습니다. 기준 가사는 화면 사본이 아니라 저장된 가사(`Lyrics.current`).
- 창: "싱크 가사: (지금 고른 것 / 자동)" 아래 검색과 후보, "싱크 가사는 자동으로"; "번역·발음: …" 아래 브라우저·링크·영상·문서·붙여넣기, "번역·발음은 자동으로"; "둘 다" 아래 자동으로 되돌리기, 가사 표시 안 함. 문자열 6개 3개 언어.
- 새 테스트: `LyricsPickTest.syncedLyricsAndFilledLinesArePickedApart`, `aPageOnLyricsWithoutTimingLooksTheSyncedOnesUp`.

### 2026-12-02 BPM, 다른 버전 가사 싱크 (사용자 "가운데 비트레이트 정보에 bpm 추가. 가사 싱크 맞추는거 싱크가사랑 파일 시간 비교해서 /2로 맞추기. BPM 비교해서 간격 조정하기")

- 새 `TrackBpm.kt`: 기기 파일은 태그(ID3 `TBPM`, Vorbis `BPM=`/`TEMPO=`, MP4 `tmpo`), 나머지는 Deezer 공개 API(키 없음): ISRC가 있으면 `/track/isrc:`, 없으면 아티스트·제목 검색에서 길이 3초 안의 같은 아티스트 곡 → `/track/{id}`의 `bpm`. Deezer가 0이면 없음. `cache/bpm_v1.json`(못 찾은 것은 7일).
  플레이어 표시용 API: `TrackBpm.cached(id)`, `TrackBpm.request(c, track, done)`, `TrackBpm.label(bpm)`("128 BPM"). 품질 줄 표시는 플레이어 작업(U1)에서.
- 다른 버전 가사(길이가 다른 싱크 가사, `LyricsBorrow`): 첫 줄 위치 추정을 길이 차이의 1/3 → 1/2로(최대 10초 그대로). 테스트 기댓값 변경: `startGuessMovesTheFirstLineByHalf…`(24.0 → 26.0초), 다른 두 테스트는 10초 상한이라 값 같음(주석만).
- 줄 간격: 배속(sped up/slowed) 제목은 전처럼 길이 비율. 그 밖에는 두 녹음의 BPM 비율(이 곡 BPM / 가사 버전 BPM, 2배·절반 오검출은 접음, 2% 미만은 무시). 가사 버전 BPM은 느슨한 찾기·직접 고르기 때 그 후보의 아티스트·제목·길이로 구해 `Result.srcBpm`(디스크 "sb")에 둠. 이 곡 BPM이 아직 없으면 표시할 때 구하고 가사 창을 다시 그림.
- 비율이 있을 때 시작 추정: 가사 버전의 시간과 길이를 이 곡 시계로 바꾼 뒤 남는 길이의 절반.
- 새 테스트: `TrackBpmTest`(태그 3종, Deezer 검색 고르기, 표시 문구), `LyricsBorrowTest.otherVersionsAreSpacedByTheirTempos`.

### 2026-12-02 영상 OCR 발음·번역 나누기 (사용자 "OCR은 됐는데 발음과 번역을 구분 못하네")

- 원인: 프레임의 한글 상자들을 줄 구분 없이 공백으로 이어 붙여 발음 줄과 번역 줄이 번역 한 줄로 들어감.
- `Sample.rows`: 상자마다 화면의 줄(세로로 겹치면 같은 줄). 큐 텍스트는 같은 줄은 공백, 다른 줄은 줄바꿈으로 잇습니다.
- `applyCues`: 큐를 줄 단위(줄이 하나면 단어 단위)로 둘로 나누는 경우를 모두 보고, 원문 가사의 소리(발음 줄이 있으면 그것, 없으면 가나 부분을 한글로)와
  닮은 쪽을 발음으로 고릅니다. 비교는 초성(예사·된·거센소리 같게)+중성, 받침 무시(`sounds`), 순서 유지 LCS. 원문 길이로 예상한 음절 수(가나 1, 한자 1.7)와의 차이도 점수에 넣음.
- 노래 전체에서 확실한 나눔이 3개 이상일 때만 나눕니다(그 노래의 발음 위/아래 순서를 다수결로 정하고 애매한 줄은 그 순서를 따름). 아니면 전처럼 모두 번역.
- 발음은 줄에 발음이 없을 때만 넣고(나무위키·NetEase 발음 유지), 번역은 나머지.
- 전에 읽어 둔 큐(이어 붙은 것)도 단어 단위로 나뉘도록: OCR로 번역이 붙은 가사도 저장된 큐를 다시 붙일 수 있게 `addLateTranslation`과 요청 조건을 넓힘(`LyricsVideoOcr.reapplies`, 저장된 큐가 있을 때만, 네트워크 없음). 출처 "YouTube OCR"이 반복해 붙지 않게 함.
- 새 테스트: `rowsOnScreenStayApartInACue`, `aVideosPronunciationRowGoesOnThePronunciationLine`, `pronunciationUnderTheTranslationToo`, `linesReadBeforeAsOneAreSplitByWords`, `soundsIgnoreHowHardAConsonantIsAndTheFinal`.
### 2026-12-02 바형폰 하단바 접힘 (U1-fb, 사용자 "커버 위아래가 짧아서 탐색시 불편 ... 원본 prism에서는 스크롤 내리면 하단바 접히고 재생바가 아래로 들어갔는데 ... one ui 9.5 ... 검색창만 남기고 하단바가 접히는", "이건 폴드8 만이 아니라 전체 바형폰 적용")

- `Dock.setCollapsed`(M3 cc7dda8에서 빈 함수로 남겨 둔 것)를 다시 살렸습니다. 폰의 2단 바(일반 바형폰, 폴드 커버)에서만 접히고, 태블릿 줄과 넓은 폰 줄(재생바가 이미 탭 옆)은 접히지 않습니다.
- 접히면: 탭 알약이 오른쪽 끝의 정사각형 검색 버튼(재생바 높이, 카드 모서리)으로 줄고, 재생바가 그 왼쪽, 탭 줄 높이로 내려와 한 줄이 됩니다(340ms, EMPHASIZED). 노래가 없으면 검색 버튼만. 버튼을 누르면 검색(검색에 들어가면 펼침).
- `MainActivity.onPageScroll`: 원본 Prism 규칙 그대로 — 아래로 28dp 넘게 스크롤하면 접고, 위로 14dp 넘거나 맨 위 60dp 안이면 펼침. 탭 바꿈, 페이지 이동(push/pop), 검색에서도 펼침.
- 페이지 아래 여백(`chromeHeight`)은 펼친 바 기준 그대로라 접히고 펼쳐질 때 내용이 튀지 않습니다.
- 테스트 변경(사용자 지시로 동작이 바뀜): `tabHighlightFollowsTheTabWhileTheDockIsFolded`의 "the G dock does not fold" → "폰 바만 접힘". 새 테스트 `phoneBarFoldsWhileScrolling`(폰, 폴드6 커버, 폴드8 커버 크기; 스크린샷 `dock_folded_*`).

### 2026-12-02 하단바 편집 (사용자 "하단바 편집기능 개선", 다른 플레이어의 "Navigation Bar" 설정 화면을 예시로 "이런식으로 탭 추가하기(최대 네개), 로컬-스트리밍 전환 옵션도 추가", 브랜치 `claude/project-thread-nvyfdr`)

- 그전에는 하단바 편집 기능이 없었습니다(홈·탐색·보관함 + 검색 고정). 예시 화면은 무엇을 넣을지만 참고하고 모양은 Siren 설정 그대로입니다.
- 설정 → 하단바(`NavBarPage`, 새 Kotlin 파일 `NavBarSettings.kt`): 스크롤하면 접기 스위치(`nav_collapse`, 기본 켜짐), 검색 버튼 위치 왼쪽/오른쪽(`nav_search_left`), 탭 목록(최대 4개, 위·아래, 빼기; 하나는 남김), 탭 추가 메뉴(`GlassMenu`), 기본값으로 되돌리기.
- 고를 수 있는 곳(`NavTabs.kt`): 홈, 탐색, 보관함, 노래, 플레이리스트, 앨범, 아티스트, 공용 플레이리스트, 리캡, 설정, 로컬 ↔ 스트리밍 전환. 노래·플레이리스트·앨범·아티스트는 지금 소스의 보관함(Spotify: 좋아요 표시한 곡·내 목록, 로컬: 모든 노래·공용 플레이리스트·기기 앨범·아티스트, Apple Music: 보관함 목록; Apple 아티스트는 보관함 화면). 소스를 바꾸면 그 탭의 첫 화면을 새로 만듭니다.
- 전환은 화면이 아니라 버튼: 누르면 로컬과 마지막에 쓴 스트리밍 소스(`last_stream_source`, 없으면 Spotify)를 오가고 선택 표시는 그대로입니다. 아이콘과 이름은 지금 소스.
- `MainActivity.tabs`: 0~3(홈·탐색·보관함·설정)은 그대로, 다른 곳은 처음 고를 때 4번부터 만듭니다(`tabFor`, `extraKinds`). 재생성 때는 탭 종류(`tab_kind`)로 복원. 뒤로 가기의 마지막 단계는 홈 대신 바의 첫 탭.
- `Dock`: 칸 수가 고정(3+검색)에서 고른 탭 수(+폰은 검색 칸)로. 검색 표시는 4 → `Dock.SEARCH_TAB`(-2), 전환은 `SOURCE_TAB`(-3). 검색 왼쪽이면 폰 알약 안의 검색 칸이 맨 앞, 접힌 바는 검색 버튼이 왼쪽 끝, 태블릿 줄은 내용 영역 안에서 좌우를 뒤집어 검색 칸과 재생바가 왼쪽. 펼친 폰(넓은 줄)은 재생바가 옆 패널 쪽이라 재생바 자리는 그대로 두고 검색 칸만 앞으로.
- 새 테스트 `NavBarTest`(목록 정리, 순서·첫 탭·전환, 검색 왼쪽과 접힘, 접기 끄기, 태블릿 4탭과 좌우 뒤집기).
- (같은 날, 사용자 "하단바 축소 매끄럽게 잘 됨. 근데 왼쪽에 홈 탭 버튼도 남겨야 할듯?") 접히면 탭 알약이 두 정사각형으로 갈라집니다: 왼쪽 끝 첫 탭(홈, 선택 중이면 강조색) 버튼, 오른쪽 끝 검색 버튼, 그 사이에 재생바. 홈 버튼을 누르면 홈으로 가고 바가 펼쳐집니다. 첫 탭은 `tabOfSlot(0)`이라 하단바 편집으로 순서가 바뀌면 그 탭을 따릅니다. 테스트 `phoneBarFoldsWhileScrolling`에 홈 버튼 위치와 누르기 확인 추가.

### 2026-12-01 알파 배포 준비 (M4-α, 지인 배포, 브랜치 `claude/project-thread-3i0urn`)

사용자: "지인배포용이니까 약관 무시" (Genius 가사, 비공식 Apple Music 웹 연동 그대로 켬).
- 버전: `versionName` 기본 `0.1.0-alpha`. 릴리스 워크플로가 태그에서 `-PsirenVersionName=0.1.0-alpha.N`, `-PsirenVersionCode=100+실행번호`를 넘김.
- R8(minify/shrinkResources)은 끔: 축소 빌드를 기기에서 확인할 방법이 없고(WebView 브리지, ONNX Runtime JNI, 리플렉션), APK가 작으며, 오류 스택이 읽혀야 함.
- `.github/workflows/release.yml`: `v*` 태그 → 시크릿 키로 `assembleRelease` → apksigner로 서명·인증서·패키지·버전 확인 →
  `siren-<버전>.apk`와 `.sha256`을 GitHub 릴리스로 올림. 태그에 `-`가 있으면 pre-release. 시크릿이 없으면 서명 안 된 APK를 올리지 않고 실패.
  이 브랜치에 push하면 임시 키로 빌드만 하는 시험 실행(+ `UpdaterChannelTest`).
- 릴리스 노트: `docs/release-notes/<태그>.md`(없으면 제목만). `v0.1.0-alpha.1.md` 초안 있음, "들어간 것"은 태그 직전에 채움.
- 업데이트 확인: 알파 빌드(버전에 `-`)는 `releases?per_page=30`에서 초안이 아닌 가장 높은 버전(프리릴리스 포함)을 고르고,
  정식 빌드는 지금처럼 `releases/latest`만 봄. 버전 비교에 SemVer 프리릴리스 순서 추가(`alpha.2` > `alpha.1`, `0.1.0` > `0.1.0-rc.1`).
  디버그 빌드는 하루 1회 자동 확인을 건너뜀(디버그 키라 배포 APK가 덮어 설치되지 않음). 설정의 수동 확인은 그대로.
- 남은 것: 사용자 시크릿 입력, U1·가사·홈·Apple Music 작업이 통합 브랜치에 들어간 뒤 이 브랜치를 `claude/project-thread-nxjbhz`에 병합하고 `v0.1.0-alpha.1` 태그.
- 주의: 저장소가 공개라 GitHub 릴리스도 누구나 볼 수 있음(지인 한정은 링크를 아는 사람 기준).
- 2026-12-01 15:1x 사용자 "이제 siren d가 기본이다": 알파는 Siren D 디자인으로 나감. 디자인 브랜치(`claude/project-thread-1dj7zq`)를
  통합 브랜치에 병합하고(통합 브랜치의 `debug-apk.yml` 유지, D 쪽 이름 바꾸기 단계는 들어오지 않음) 태그는 통합 브랜치에서 찍음.
  앱 ID `io.github.ihaival.siren`, 이름 "Siren" 그대로. `release.yml`이 패키지와 앱 이름("Siren")을 확인하고 다르면 올리지 않음.
- 2026-12-01 15:4x 사용자 "그럼 D빌드 다 ditch 하고 일반 빌드에 개선점 넣어": 따로 된 "Siren D" 빌드는 없앰. 알파는 통합 브랜치의 일반 Siren 빌드.
  `release.yml`의 이름("Siren")·패키지 확인은 그대로 둠.

### 2026-12-02 지인용 첫 실행 안내 (알파 전, 사용자 "ㅇㅇ")

- `Settings.SetupGuidePage`: Spotify 처음 설정 단계별 화면. 1 대시보드 열기 → 2 앱 만들기(Redirect URI 눌러 복사, Web API·Web Playback SDK 체크) →
  3 Client ID 붙여 넣기(클립보드에서 32자리 16진수를 찾아 저장, 아니면 거절) / 직접 입력 → 4 Spotify 연결(다른 계정은 User Management 추가, 전곡은 Premium) →
  한도에 걸렸을 때(웹 플레이어 로그인) → 안 될 때(INVALID_CLIENT 두 가지, 403, 30초 재생).
- Client ID가 없을 때 홈·보관함 카드, 계정 메뉴, 계정 화면의 "Spotify 연결"은 이 안내로 감. 계정 화면 개발자 앱 묶음에 "처음 설정 안내" 줄 추가.
- 직접 입력 창도 같은 검사(`Settings.saveClientId`): 형식이 틀리면 저장 안 하고 알림. 빈 값은 지금처럼 지움.
- 테스트 `SetupGuideTest`(ID 찾기, 복사·거절·저장, 연결 카드가 안내를 엶), 스크린샷 `guide_setup_*`.
- 릴리스 노트 `v0.1.0-alpha.1.md`에 같은 설정 안내, 한도, 알려진 제한(영상 자막 가사, 웹 검색) 추가. 태그는 아직.

## 팝업 메뉴 정렬·색 (2026-12-02, 브랜치 `claude/project-thread-a19zmr` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 요청: "팝업 메뉴들 정렬에 관해서 안드로이드 공식 가이드라인대로 제작할것. 위치, 높이 제한, 스크롤", 이어서 "팝업 색들은 왜 검정인지? 다크모드 라이트모드 설정 따라가게 하고. 추가 버튼도 왜 혼자 색 다른지".

- 앱의 팝업 메뉴는 모두 `GlassMenu` 하나를 씁니다(`show` 메뉴 13곳, `sheet` 팝오버 9곳). 그래서 규칙을 이 한 곳에 넣었습니다.
- 위치: Android `PopupWindow`/`ListPopupWindow`의 오버플로 메뉴 방식. 버튼 위에 겹쳐 아래로 열리고(메뉴 위 = 버튼 위), 아래에 자리가 없으면 위로(메뉴 아래 = 버튼 아래), 양쪽 다 모자라면 더 넓은 쪽. 가로는 버튼 시작 가장자리에 맞추고, 화면 끝쪽 절반의 버튼이면 끝 가장자리에 맞춤. 이전에는 화면 55% 지점을 기준으로 방향을 정했고 높이를 보지 않았습니다.
- 안전 영역: 상태 바·내비게이션 바·디스플레이 컷아웃 안쪽, 위아래 8dp, 좌우 16dp(폭 600dp 이상 24dp, Material 메뉴 여백). 이전에는 일반 메뉴가 내비게이션 바를 무시했습니다.
- 높이 제한: 연 쪽의 남은 공간까지, 그리고 창 전체를 덮지 않게 한 줄(48dp)은 비워 둠(Material: 메뉴 최대 높이는 화면보다 한 줄 이상 작게).
- 스크롤: 넘치는 항목은 카드 안에서 스크롤(`ScrollView`), 스크롤될 때는 스크롤 바가 계속 보임. 팝오버의 제목은 고정.
- 색: 플레이어 팝오버가 두 테마 모두 검정이던 것을 테마를 따르게(다크: 짙은 유리 + 흰 글자, 라이트: 밝은 유리 + 검은 글자). 농도는 커버 위에서도 읽히게 이전과 같은 수준.
- 추가(+) 버튼 메뉴만 막대용 반투명 유리(`show`)였던 것을 ⋯·Hi-Res와 같은 팝오버(`sheet`, 제목 "재생목록에 추가")로 바꿈.
- 테스트: `playerMenusArePopoversAtTheirButton`의 "검은 유리 / 흰 글자" 검사를 새 요청에 맞춰 "테마에 맞는 유리 / 글자"로 바꾸고 두 테마와 + 버튼을 함께 검사. 새 테스트 `menusFollowAndroidPlacement`(위치·여백·높이 제한·스크롤).
- 2026-12-02 추가 요청(스포티파이 스크린샷, "삼점메뉴도 작게 팝업이 아니라 이런식 전체 메뉴로"): 플레이어 ⋯ 메뉴를 `GlassMenu.bottomSheet`(Material 3 모달 바텀 시트: 최대 폭 640dp 가운데, 위 모서리 28dp, 스크림 32%, 손잡이, 곡 아트·제목·아티스트 헤더와 구분선, 아이콘 앞에 큰 글자 56dp 행, 위로 72dp는 남기고 넘치면 스크롤, 헤더를 끌어내리거나 스크림/뒤로로 닫힘, 테마 색)로 바꿈. `playerMenusArePopoversAtTheirButton`의 ⋯ 검사는 "버튼 위 팝오버"에서 "바텀 시트" 검사로 바꿈. 다른 팝업을 어떻게 할지는 사용자 결정 대기.

## 좋아요한 곡 미리 준비 (2026-12-02, 브랜치 `claude/project-thread-kojgyo` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 요청(16:05 KST): "가사랑 미러를 좋아요 표기한 노래들은 미리 생성하게 하는 기능 놓자".

- `Pregen.kt`: Spotify 좋아요 목록(`/me/tracks`, 최신순, 최대 3000곡)을 한 곡씩 돌며
  - 가사: `Lyrics.fetch`를 재생할 때와 똑같이 불러 출처·번역·발음을 디스크 캐시에 남김(메모리는 `Lyrics.evict`로 비움). 못 찾은 곡은 7일 뒤 다시.
  - 가사 영상 읽기(`LyricsVideoOcr`): 조회 때 자동으로 큐에 들어가고, 실행이 끝날 때까지 기다림. 앱 창이 없어 영상을 볼 수 없었던 곡은
    "없음"(14일)으로 기억하지 않고 다음에 다시 읽음(`noWindow`).
  - 커버: `Img.loadSync`(재생 때와 같은 파일·디코드)로 받아
    - 미러: 이 기기 플레이어가 실제로 쓴 크기(두 커버 이상에서 쓰인 크기, 최근 4개)로 `NowPlaying.pregenMirror` → `mirrors_v1_liked`
      폴더(재생 중 만든 미러 240개 제한과 따로, 400MB 상한). 플레이어는 두 폴더 모두에서 읽음.
    - 확장 커버(LaMa): 인물 커버만, 플레이어가 쓴 채움 크기(최근 3개)로 `CoverFill.prepare`(채움 스레드에서 하나씩).
  - 상태는 `files/pregen/state.json`. 좋아요를 취소한 곡은 상태와 미리 만든 미러를 지움.
- 실행: `JobScheduler`(라이브러리 없음) 6시간 주기 + 켜자마자 한 번. 조건 Wi-Fi(비데이터), 배터리 부족 아님, 충전 중(설정에서 끌 수 있음).
  앱 시작 때 다시 등록. 설정 > 저장 공간 > "좋아요한 곡 미리 준비": 켜기, 충전 중일 때만, 진행(준비된 곡/가사/미러/확장 커버/남은 영상),
  지금 실행/멈추기(손으로 누르면 모바일 데이터에서도 가사·미러는 진행, 영상과 모델은 Wi-Fi), 미리 만든 미러 지우기. 기본값은 꺼짐.
- 테스트: `PregenTest`(크기 기록, 상태 저장, 미리 만든 미러를 플레이어가 읽음).
- [실기기] 확인 필요: 백그라운드 작업이 충전 중 Wi-Fi에서 도는지, 진행 숫자, 좋아요한 곡을 틀면 가사·미러가 바로 뜨는지, 인물 커버 확장.
- 같은 날, 추천안("항목 메뉴만 시트")으로 먼저 진행: 곡 ⋯(`MainActivity.trackMenu`), 통합 재생목록의 곡 행·재생목록 ⋯(`Pages`), Spotify 재생목록의 곡 ⋯, 앨범·재생목록 페이지 ⋯, 앨범 뒷면 ⋯(`AlbumBack.menu`)도 바텀 시트로. 소스 선택·프로필·정렬·출력 기기·수면 타이머·가사 Aa·Hi-Res 같은 짧은 선택은 버튼 옆 팝업 유지.
- 사용자가 팝업별 목록을 보고 "추천대로"(07:22Z): 추가(+) 재생목록, 가사 카드 줄 고르기, 가사 정보도 바텀 시트로. Hi-Res 배지, 출력 기기, 수면 타이머, 가사 Aa, 상단 소스 선택·프로필, 하단 바 탭 추가는 버튼 옆 팝업 유지. 시트 행은 긴 글이면 세 줄까지 접힘(최소 56dp).


## 삼성 뮤직 스타일 배경: Blur + Multi-Radial Glow + Tint (2026-12-02, 브랜치 `claude/project-thread-h0752h` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 지시서 "Samsung Music 스타일 Background Blur & Glow 구현"과 폴드8 삼성 뮤직 스크린샷 5장(커버 세로·가로, 메인 가로·분할·세로)을 기준으로 독립 구현. 삼성 APK는 받지 않았고 디컴파일·코드 참고 없음.

- 모듈 `app/src/main/java/com/oneuibook/prism/musicbackground/` (지시서 폴더 구조 그대로, 패키지는 작업 규칙대로 `com.oneuibook.prism`): `model/` BackgroundState·ExtractedColors·GlowConfig, `extractor/` AlbumColorExtractor, `blur/` AlbumBlurGenerator·BlurBitmapCache, `glow/` GlowGradientGenerator, `renderer/` MusicBackgroundRenderer·BlurBackgroundLayer·GlowBackgroundLayer·BackgroundTintLayer·MusicBackgroundView, `animation/` BackgroundTransition, 진입점 MusicBackgroundEffect.
- 지시서와 다른 점: **Compose 대신 View/Canvas** (작업 규칙 "Compose 1차 금지", 앱은 외부 라이브러리 0개 원칙). `MusicBackgroundRenderer(state, blurEnabled, glowEnabled, tintEnabled)`는 같은 이름의 클래스로, 자체 배경을 그리지 않는 화면용으로 `MusicBackgroundView`(터치·포커스·접근성 안 받음). 이미지 로딩 라이브러리 없음(기존 `Img`·`Blur` 사용). StateFlow 대신 콜백 + 요청 ID.
- 레이어 순서: 기본색 → 블러(커버를 화면 비율로 가운데 자르기, 긴 변 160px 작업본, 45dp, 디더) → 글로우 3개(primary/secondary/accent, (1−t²)² 감쇠로 경계 없음, 세로·가로 배치 따로) → 틴트(커버 전체 톤의 어두운 색, 배경을 작게 그려 띠마다 밝기를 재서 흰 글자 대비가 나오도록 세기 자동 결정, 라이트 테마는 더 밝게 허용).
- 시작값에서 바꾼 것(스크린샷 비교 후): 글로우 알파 0.45/0.35/0.25 → 0.62/0.54/0.40 (블러 평균색에 묻혀 한 가지 초록으로 보였음), 글로우 색은 커버 색을 같은 색상으로 밝게(V ≥ 0.86). 반경 0.9/0.75/0.55, 블러 45dp, 전환 400ms(독립 뷰)는 그대로. 플레이어 안에서는 기존 커버·미러 전환(350ms, U1)에 맞춰 같이 바뀜.
- 플레이어 연결(`NowPlaying`): `drawImmersiveBack`의 "블러 커버 + 검정 그라데이션"을 모듈 세 레이어로 교체. 새 곡의 배경이 준비될 때까지 전환을 미러와 함께 기다림(`mirrorsReady` → `fxReady`, 최대 450ms). 준비 전에는 기존 배경으로 그림. 전경 커버·미러·플라토·컨트롤은 손대지 않음. 가사 베일(`stageScrim`)은 글로우가 커버보다 밝을 수 있어 둘 중 밝은 값 기준으로 계산(가사 대비 규칙 유지). 가로 넓은 화면의 오른쪽 열은 가사·대기열이 없을 때만 베일을 35%로 낮춰 색이 이어지게(`PREVIEW_VEIL`), 가사·대기열이 열리면 원래 베일.
- 캐시: 블러는 바이트 한도 LruCache(힙의 1/32, 4~12MB), 색·글로우·틴트 96개, 상태 12개(커버 비트맵은 넣지 않음). 키는 커버 그림 해시(같은 앨범 다른 곡도 재사용) + 화면 비율 5% 단위 + 블러 반경 + 테마. 작업은 별도 스레드 하나(UI보다 낮은 우선순위), 같은 키 요청은 한 번만.
- 성능·메모리: 세로 화면 블러 72×160(46KB), 가로 160×72. 프레임당 비트맵 1장 + 원형 그라데이션 3장 + 선형 1장(전환 중 2배). 프레임마다 만드는 것 없음(셰이더도 크기별 캐시). 실기기 프레임 측정은 아직.
- 테스트 `MusicBackgroundEffectTest` 9개: 색 추출(커버 밖 색 없음, 중복 없음, 회색·검정·흰색·과포화 보정), 블러가 화면 전체·원본 커버 불변, 레이어 독립·글로우가 블러를 가리지 않음, 밝은 커버 틴트 대비, 캐시 재사용, A→B→C→D에서 D만, 준비 전 이전 배경 유지, 터치 통과, 비교용 미리보기(`bgfx_*.png`).
- [실기기] 미확인: 폴드8/폴드6 실제 색감, 빠른 곡 넘김, 접기·펼치기, 프레임 드롭.

### 2026-12-02 Web API는 중요한 데에만 (U1-fb, 사용자 "api 호출은 중요한거에만", 계획 카드에서 "전부 진행")

- 커넥트 기기 목록(`/me/player/devices`)은 누를 때만 묻고, 재생 명령처럼 둘러보기 대기에 막히지 않음. 한도로 막히면 지난 목록을 보여 주거나 한도 안내.
- 둘러보기(아티스트·앨범·검색·재생목록, 웹 로그인 시 보관함)는 한도 때가 아니라 항상 웹 플레이어 먼저, 안 될 때만 API.
- 캐시: 보관함·재생목록 30분(전 5분), 최근 재생 30분(전 2분), 많이 들은 곡 6시간. 이 앱에서 바꾸면 전처럼 바로 지움.
- 하루 예산: 보낸 요청을 날짜별로 셈(`api_day*`). 둘러보기 GET이 하루 1500번(`Spotify.BROWSE_BUDGET`)을 넘으면 보내지 않고
  저장된 답·웹 플레이어로. 재생 상태·대기열·기기·재생 명령·저장은 예산 밖. Spotify가 한도 크기를 알려 주지 않아 값은 임시, 자가 점검에 하루 사용량 표시.
- `SpotifySession`: 알림 접근을 켜면 폰 Spotify 앱의 미디어 세션으로 곡 바뀜·재생·일시정지를 알고, ⏯ ⏭ ⏮·탐색을 그쪽으로 보냄.
  세션이 보이는 곡과 같을 때 `/me/player`는 곡이 바뀔 때 한 번(+2.5초 뒤 한 번)과 5분마다만. 세션이 없으면 전과 같음. 알림 내용은 읽지 않음.
  설정 > 계정 > "Spotify 재생 알림으로 상태 읽기".
- CI(cd61bf6, 0.9.166): 375개 중 7개 실패, 모두 다른 스레드의 화면 배치·반사 테스트. Spotify 관련 실패 없음.
- [실기기] 알림 접근 켠 뒤 다른 기기 재생을 리모컨으로 쓸 때 곡·재생 상태가 따라오는지, ⏯ ⏭ ⏮·탐색이 되는지, 자가 점검의 "API today" 하루치 값.

- 2026-12-02 (U1 스레드 보고): `reflectionIsSmooth`가 미러가 배경에 녹아드는 구간에서 2차 차분 5(기준 4)로 실패. 원인은 이 배경:
  화면 전체 크기 방사형 그라디언트 3장 + 반투명 그림 + 디더링이 소프트웨어 렌더링에서 픽셀 단위 1-3 레벨 결을 남김(블러만 그린
  예전 배경으로 바꾸면 통과 확인). 블러와 글로우를 커버·크기마다 한 번 작은 그림(긴 변 160px)으로 합쳐 한 장으로 그리고, 틴트는
  예전 어둡게 하기처럼 디더링 없이 그림. 레이어는 따로 만들고 따로 끌 수 있는 그대로(합치는 건 그리기만). 프레임당 화면 채우기도 3번 줄어듦.
- 같은 날: `mirrorsAreBuiltOffTheUiThread`의 "the new background"는 예전 블러(`immBg`)를 찾고 있었음. 이제 새 곡 배경은 모듈 상태라
  그 상태(블러 포함, 플레이어 크기)를 확인하도록 테스트를 고침. 그다음 단계 "then the cross-fade starts"는 여러 테스트를 같이 돌릴 때만
  실패하고(단독 통과), 그때 기다리는 건 배경이 아니라 전체 화면 미러(`immMirrorsReady` false)라 U1에 넘김.
- 2026-12-02 (사용자 "탐색메뉴 앨범대표색 블러 ... 탐색창에서 하는 모든 인스턴스 배경에 적용"): 탐색 탭에서 연 모든 화면(앨범, 플레이리스트,
  아티스트, 카테고리, 그 안에서 또 연 화면)에 같은 앨범 색 워시. `Page.albumWash()`를 탐색 탭 스택에 push할 때 붙임(설정 스위치
  `AlbumTint.PREF`를 따름). 다른 탭에서 연 화면은 그대로. 테스트 `pagesOpenedFromExploreHaveTheAlbumWash`.
- 2026-12-02 (사용자 "탐색창 배경 블러 좀 더 과감하게.(삼성뮤직 원본만큼)"): `AlbumTint`를 화면 전체 색으로. 플레이어 배경과 같은
  색 추출(`AlbumColorExtractor`) 3색, 메인 색을 화면 전체에 깔고(밝은 테마 50%, 어두운 테마 55%) 그 위에 넓은 글로우 3개(85-90%).
  밝은 테마는 파스텔(상대 휘도 0.55 이상, 검은 글자 10:1+), 어두운 테마는 깊은 색(0.08 이하, 흰 글자 8:1+). 디더 외 노이즈 없음.
  `AlbumTintTest`의 "위쪽은 은은하게(알파 ≤ 50%)" 확인은 사용자 지시로 "위쪽은 진하게(≥ 70%), 가운데도 색(≥ 50%)"으로 바꾸고,
  글자 대비 테스트 `boldWashKeepsTextReadable`를 더함. 홈도 같은 워시라 같이 진해짐. 비교: /mnt/project-files/bg-effect/05_explore_wash_vs_samsung.jpg

## 앱 좋아요·플레이리스트를 Spotify로 묶어 보내기 (2026-12-02, 브랜치 `claude/project-thread-y9slm3` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 요청(20:49~20:50 KST): "로컬 좋아요 나중에 한번에 spotify에 연동", "플리에 추가도 로컬 음악파일 빼고 스포티파이에 올리게 하고 일정 쌓이면 그때마다 보내버려", "플레이리스트에 추가는 이미 있는 플리에 추가할수 있어야해. 그거는 요청 늘어나도 어쩔수 없고".

- `SpotifySync.kt`: 앱 좋아요(`UnifiedPlaylist.toggleLiked`, 좋아요 목록에서 빼기)와 앱 플레이리스트에 넣은 곡(`addEntry`/`addEntries`)을 파일(`spotify_sync_v1.json`)에 적어 두고, 20개가 모이면 한 번에 보냄. 1시간 넘게 기다린 것은 앱을 열거나 닫을 때(`onResume`/`onPause`) 보냄.
- 좋아요: `PUT/DELETE /me/library?uris=` 40개씩(2026 공식 한도), 거절되면 예전 `/me/tracks?ids=`. 보내기 전에 취소한 좋아요는 아예 안 보냄. 이미 보낸 좋아요를 취소하면 Spotify에서도 취소.
- 앱 플레이리스트: 처음 보낼 때 같은 이름의 비공개 Spotify 플레이리스트를 만들고 그때까지 든 Spotify 곡을 모두 넣음(이후엔 추가분만). `POST /playlists/{id}/items` 100개씩, 거절되면 `/tracks`. 앱 플레이리스트를 지워도 Spotify 쪽은 남김. 곡 빼기·순서 바꾸기·이름 바꾸기는 보내지 않음.
- 기존 Spotify 플레이리스트: 추가 목록(`addToUnifiedPlaylistDialog`) 아래에 내 Spotify 플레이리스트(`/me/playlists`, 저장된 답 우선)를 붙여, 고르면 같은 묶음으로 보냄. 앱 플레이리스트의 사본은 목록에서 뺌.
- 휴대폰 음악 파일(`content://`)은 어디에도 보내지 않음(짝 찾기 없음).
- 처음 한 번(설정을 다시 켤 때도): 기존 앱 좋아요 전부(오래된 순)와 Spotify 곡이 든 앱 플레이리스트 전부를 대기열에 넣음.
- 429면 멈추고 남겨 둠, 401/403이면 "다시 로그인" 안내. 설정 → Spotify 계정 → "Spotify로 보내기"(켜기/끄기, 대기 수, 지금 보내기).
- 테스트: `SpotifySyncTest`(Robolectric, 가짜 API).

## Web API·웹 플레이어 빠진 기능 1·2·4번 + 디스코그래피 펼쳐 보기 (2026-12-02, 브랜치 `claude/project-thread-uyqp78` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자가 빠진 기능 12개 목록에서 추천대로 1, 2, 4번을 고름("ㄱㄱㄱ"), 이어서 "아티스트에서 디스코 그래피 볼때 무한 옆 스크롤 이상함. 펼쳐보기 추가".

- 검색(4번): 한 번의 검색 요청에 `show,episode,audiobook`을 더함(`Pages.SearchPage.SEARCH_PATH`). 팟캐스트·오디오북은 카드 줄,
  에피소드는 5개까지 곡 줄처럼(누르면 재생). 웹 플레이어 검색(`searchDesktop`)의 `podcasts`·`episodes`·`audiobooks`도 개발자 API
  모양으로 바꿈(`SpotifyOpenMap.search`, 오디오북은 웹에서 `spotify:show:`라서 `spotify:audiobook:<같은 id>`로).
- 아티스트 페이지(2번): 개발자 API에서 없어진 진짜 인기곡·비슷한 아티스트와 정보(월간 청취자, 팔로워, 세계 순위, 소개, 많이 듣는 도시)를
  웹 플레이어 프로필 한 번(`queryArtistOverview`)에서 읽음. Siren 전용 경로 `/artists/{id}/overview`(`SpotifyOpenMap.overview`),
  `Spotify.callWeb`(개발자 API를 부르지 않고 웹 플레이어만, 저장은 다른 답과 같이: 하루 신선, 30일 보관). 저장된 답이 있으면 바로,
  없으면 지금처럼 검색 결과가 먼저 나오고 웹 답이 오면 인기곡을 바꾸고 "팬들이 좋아하는 다른 아티스트"·"정보"를 공연 아래에 붙임.
- 라디오(1번): 곡 ⋮(목록·플레이리스트·플레이어 더보기)에 "곡 라디오로 이동", 아티스트 ⋮에 "아티스트 라디오"(`SpotifyRadio`).
  웹 플레이어 페이지 안에서 페이지 세션으로 Spotify의 `inspiredby-mix/v2/seed_to_playlist/<uri>`(웹 플레이어의 "곡 라디오로 이동"과 같은 요청)를
  물어 라디오 재생목록 id를 받음. 페이지 쪽 호출(`__sirenG`)은 nonce와 이 주소 앞부분만 받음. 안 되면 플레이리스트 검색으로 Spotify가 만든
  "<아티스트> Radio"를 찾음. 찾으면 재생목록을 컨텍스트로 재생하고 그 페이지를 엶.
- 디스코그래피: 옆 스크롤은 최신 10개까지, 넘으면 아래 "모두 보기 N" → 새 화면 `Pages.ReleasesPage`(그리드, 같은 칩: 전체/앨범/싱글·EP/컴필레이션).
  참여 앨범 줄도 같게.
- 문자열 3개 언어. 테스트 `WebApiGapsTest`(웹 답 모양, 라디오 주소·대체, 아티스트 화면·모두 보기 그리드, 검색 화면).
- [실기기] (1) 곡·아티스트 라디오가 만들어지고 재생되는지(웹 플레이어 로그인 안 한 상태와 한 상태), (2) 아티스트 페이지 인기곡이 Spotify 앱과 같은지,
  정보·비슷한 아티스트가 나오는지, (3) 검색에서 팟캐스트·에피소드·오디오북이 나오고 에피소드가 재생되는지, (4) 디스코그래피 "모두 보기".

### 2026-12-02 앱 둘러보기 (사용자 "배포 전에 앱 튜토리얼 필요. 제작")

- `Settings.TourPage`: 카드 9장(환영, 플레이어·플래토, 가사·직접 연결, 곡 정보·대기열, 폴드·태블릿, 하단바, 플레이리스트·Spotify로 보내기, 자가 진단, 시작).
  다음/이전 버튼과 옆으로 밀기, 점 표시, 첫 카드에서 건너뛰기. 마지막 카드: Client ID가 없으면 "Spotify 설정" → 처음 설정 안내로 이어짐.
- 첫 실행(새 설치, 그리고 업데이트 후 한 번)에 자동으로 열림(`tour_seen_v1`). 설정 맨 아래 정보 묶음의 "앱 둘러보기"로 다시 봄.
- Robolectric에서는 자동으로 열리지 않음(`TourPage.autoInTests`로 켬). 테스트 `TourTest`, 스크린샷 `tour_01`~`tour_09`.
- [실기기] 문구가 실제 동작과 맞는지(플래토 버튼 위치, 위로 밀어 곡 정보, 대기열 줄 끌어올리기) 확인 필요.
### 2026-12-02 벅스는 웹 아래로, 번역이 원문 자리에 섞인 싱크 가사 거르기 (L1-H, 사용자 "벅스가사는 웹 아래 중요도로 빼ㅡ 여기 좀 퀄이", "걍 얘가 이상해", "cry baby 가사는 싱크 원본을 바꾸니까 멀쩡해짐")

- 벅스를 싱크 가사 묶음에서 채우기 묶음으로 옮기고 기본 순서를 나무위키 → 웹 검색 → **벅스** → 유튜브 → Genius로 바꿨습니다. 벅스는 이제
  (1) 아무 출처에도 가사가 없을 때 그 가사를, (2) 싱크 가사에 웹까지 번역이 없을 때 벅스의 한국어 줄을 원문 글자로 맞춰 붙입니다(타이밍은 원래 싱크 가사 것, 출처 "Bugs · LRCLIB").
  저장된 순서에 벅스가 웹 위에 있으면 한 번만 웹 바로 아래로 옮기고, 그 뒤 사용자가 다시 끌어 올리면 그대로 둡니다(`lyrics_order_bugs_moved`).
- 벅스 싱크 가사에서 한국어 줄이 따로 시간이 붙어 원문 자리에 나오던 것(Cry Baby): 앞 줄의 번역·발음이면 빼고, 본문 짝으로 설명되면 그 짝의 원문 줄로 바꾸고(원문이 빠진 줄 복구),
  설명 안 되는 줄은 앞 원문에 번역이 없으면 그 번역으로, 대부분 번역이 있으면 뺍니다(`LyricsBugs.tidy`).
- 어느 출처든 일본어·중국어(또는 거의 다 라틴 문자) 곡의 싱크 가사에 아래 줄 없이 한국어만인 줄이 2줄 이상·10% 이상이면 "섞인 가사"로 보고 다른 출처가 없을 때만 씁니다(`Lyrics.mixedKorean`). 영어 반 섞인 한국 노래는 해당 없음.
- 테스트: `LyricsBugsTest` 2개, `LyricsWebTest` 2개(웹 번역이 있으면 벅스는 묻지도 않음 / 웹이 없으면 벅스 번역). `ScreenChangeTest`의 두 묶음 단언은 벅스가 채우기 묶음으로 간 것에 맞추고 저장 순서 이전 확인을 더했습니다(사용자 요청에 따른 기대값 변경).

### 2026-12-02 로마자 표기 일본 가수의 웹 가사 (L1-H, 사용자 "웹가사 후킹 안되는거 꽤 많네", 星街すいせい "駆けろ", 구글 첫 결과 lushad.tistory.com)

- 원인(코드로 추정, 이 블로그는 클라우드에서 열리지 않아 실제 페이지는 못 봄): Spotify는 가수를 "Hoshimachi Suisei"로 주는데 한국 블로그는 "호시마치 스이세이(星街すいせい)"로 씁니다.
  웹 가사(싱크 가사가 없을 때)는 페이지에 가수 이름이 있어야 이 곡으로 쳤으므로 "다른 곡"으로 버렸고, 네이버·다음 블로그 검색은 로마자 이름으로 한국어 글을 잘 못 찾습니다.
- 로마자 이름을 일본어 읽기로 한글화(`Lyrics.artistReading`, 기존 `LyricsPron.romajiToHangul`, 영어 이름처럼 로마자가 아닌 부분이 있으면 안 함)해서
  (1) 페이지·나무위키 문서의 가수 이름 확인에 별칭으로 쓰고(두 단어면 순서 바꾼 것도), (2) 첫 검색 결과로 안 됐을 때만 한글 이름으로 한 번 더 검색합니다(`LyricsWeb.allPages`).
- 테스트: `LyricsWebTest.aJapaneseArtistInRomajiIsSearchedAndFoundInHangul`.

### 2026-12-02 가사 끝에도 출처 (L1-H, 사용자 "가사 끝날때도 출처 표기")

- 맨 위 출처 줄("가사 LRCLIB · 번역 …")과 같은 글을 마지막 가사 줄 아래 28dp에 작게(13sp, 50% 흰색) 두 줄까지 그립니다. 누르면 위 줄처럼 가사 정보가 열립니다(`NowPlaying.LyricsView.drawEndSource`).
  그림 그리기만 더한 것이라 자동 테스트는 없고 실기기 확인 항목입니다.

### 2026-12-02 간주까지 이어진 줄 끊기 (L1-H, 사용자 "가끔 싱크 가사중에 가사+간주를 합쳐놔서 가사 진도가 엄청 길어지는 애들이 있네")

- 원인: 끝 시간을 정리하는 `finalizeEndTimes`는 제공처 조회 결과에만 돌았고(웹·나무위키·빌린 가사·직접 고른 가사는 안 거침), 제공처가 준 줄 끝(YRC 줄 길이, 빈 줄 표시)과 마지막 단어 길이는 그대로 믿었습니다.
- `Lyrics.fitEnds`: 마지막 단어가 그 줄 다른 단어 길이 중앙값의 3배(최소 1.2초, 2.5초 이하는 그대로)를 넘으면 그만큼으로 자르고, 단어 시간 없는 줄의 끝이 글자 수로 잡은 예상 길이 + 3초를 넘으면 예상 길이에서 끝냅니다.
  그 뒤 `finalizeEndTimes`. 가사 화면에 넣을 때마다(`LyricsView.set`) 돌리므로 출처와 관계없이 적용되고, 남는 시간은 기존 간주 점(• • •)으로 보입니다. BPM은 쓰지 않았습니다(글자 수 기준 예상이 이미 있음).
- 테스트: `LyricsEndsTest` 2개.

### 2026-12-02 곡 시작 전 가사가 중간에 가 있던 것 (L1-H, 사용자 "곡이 아직 시작 안했는데 가사가 중간에 가있음", 화면 녹화)

- 원인 1: 새 가사를 넣을 때 스크롤을 0으로 두고, 첫 줄이 불리기 전(현재 줄 -1)에는 아무도 옮기지 않아 첫 몇 줄이 위쪽 머리(작은 커버 줄) 밑에 숨어 곡 중간처럼 보였습니다.
  이제 가사를 넣은 뒤 처음 그릴 때 현재 줄 자리(아직 없으면 첫 줄이 기준선)로 맞춥니다(`LyricsView.placePending`).
- 원인 2: 리모트에서 ⏭/⏮을 누르면 새 곡을 먼저 알리고 재생 위치는 그 뒤에 0으로 돌려서, 가사가 이전 곡의 위치로 잠깐 새 곡 중간에 갔습니다(녹화의 Fiction). `Player.remoteSkip`에서 곡을 바꿀 때 위치를 먼저 0으로 둡니다.
- 둘 다 화면 동작이라 자동 테스트는 없고 실기기 확인 항목입니다.

### 2026-12-02 싱크 가사 기본 순서 NetEase 먼저 (L1-H, 사용자 결정 카드 "NetEase 먼저로 변경")

- 기본 순서: NetEase → LRCLIB → QQ → Kugou, 채우기: 나무위키 → 웹 검색 → 벅스 → YouTube → Genius. 이유: 일본 곡이 많고 단어별 싱크(YRC)와 로마자 발음이 있음. LRCLIB는 사용자 업로드 줄 단위라 품질 편차가 큼.
- 순서를 직접 끌어 저장한 사용자는 그 순서를 그대로 씁니다. `ScreenChangeTest.lyricsProvidersAreDraggedIntoOrder`는 특정 출처 이름 대신 "첫째/둘째"로 쓰도록 바꿨습니다(같은 동작 확인).

### 2026-12-02 웹 가사 우선순위: 나무위키 → 티스토리 → 네이버 블로그 (L1-H, 사용자 "웹 가사 우선도 나무위키. 그다음 티스토리(어디든). 그다음 네이버 블로그(어디든)")

- 나무위키는 원래 웹 검색보다 먼저 묻습니다(기본 채우기 순서). 웹 검색이 찾은 페이지는 이제 티스토리(어느 블로그든) → 네이버 블로그 → 다른 블로그·가사 페이지(yure.me 등) → 나머지 순으로 읽습니다(`LyricsWeb.rank`). 같은 등급 안에서는 검색 순서.
- 테스트: `LyricsWebTest.tistoryThenNaverBlogsThenTheRest`.

### 2026-12-02 크레딧 줄에 포커스 안 감 (L1-H, 사용자 "가사 아닌부분에 포커스 안들어가게", 녹화: NetEase "作词 : なとり/Kobo Kanaeru")

- `Lyrics.lineAt`이 크레딧·저작권 줄(作词/作曲/编曲/制作人…, Composer:, Lyrics by…, "著作权")을 건너뜁니다. 첫 가사 전에는 현재 줄이 없고, 중간 크레딧에서는 앞 가사 줄이 그대로 현재 줄입니다. 크레딧 줄은 지우지 않고 흐리게 보입니다(`Lyrics.isCreditLine`, 줄마다 한 번 판정).
- 테스트: `LyricsEndsTest.creditLinesAreNeverTheSungLine`.

### 2026-12-02 Spotify Wrapped 카드 (사용자 "spotify wrapped 나왔던데 이 앱에선 못보나?", "ㅇㅇ 랩드 보고싶어", "랩드 카드 리캡자리에 넣고 디자인 좀 꽉 채워서")

- Web API에 Wrapped가 없어서, 시즌(12월 1일~1월 7일, `Wrapped.inSeason`)에는 Spotify 홈의 리캡 자리(제목 줄 pill)에 꽉 찬 Wrapped 카드를 넣음.
  카드는 진한 그라디언트(앨범 강조색 섞음)에 사용자의 많이 들은 아티스트 사진 3장을 기울여 오른쪽 끝까지, 연도를 크게. 시즌 밖에는 리캡 pill 그대로.
- 누르면 앱 안 전체 화면 창에서 `https://www.spotify.com/wrapped/`를 엶. 웹 플레이어 로그인과 같은 쿠키(로그인 다시 안 함), *.spotify.com만 안에서 열리고
  spotify:/intent: 링크는 Spotify 앱으로. 아래 "Spotify 앱에서 열기"·"닫기". Spotify가 2025년부터 Wrapped를 모바일 앱에서만 보여 준다는 보도가 있어
  웹 페이지가 안내만 보이면 앱 버튼으로 봄.
- 테스트 `WrappedTest`(시즌 날짜, 허용 주소, 12월엔 카드·6월엔 리캡).
- [실기기] 카드 모양, 웹 페이지에서 Wrapped가 보이는지(웹 플레이어 로그인 상태), "Spotify 앱에서 열기".

## 원본 Prism 9.5 A1A1–A1A9 가져오기 (2026-12-02, 브랜치 `claude/project-thread-o0ls2d` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 승인(“5번 빼고 모두 적용”). 원본 `upstream/main` 084f5e6까지 확인. 코드는 Siren 구조에 맞춰 옮겼고 원본 커밋을 주석에 적음(MIT).

- 1. 곡별 가사 직접 입력·편집 (A1A6 0158c90): `LyricsEdit.kt`. 가사 Aa 메뉴 “직접 입력·편집”/“내 가사 편집”, “가사 직접 연결” 창의 “둘 다” 아래에도 있음.
  `[mm:ss.xx]` 싱크 또는 일반 가사, `원문 || 번역`. 템플릿: NetEase·LRCLIB·QQ·Kugou·나무위키(NetEase 타이밍 위), 파일(.lrc/.txt, UTF-8 아니면 EUC-KR, 2MB까지), 지금 가사.
  저장은 `LyricsPin`의 손으로 고른 가사(provider `local`)로 해서 모든 온라인 소스보다 우선. 삭제 = 자동으로 되돌리기. 원본의 별도 `local_lyrics` 폴더는 쓰지 않음(설정 백업의 “가사도 함께 저장”이 핀을 이미 담음).
- 2. 탭 전환 속도 (A1A6): 한 번 만든 탭은 GONE 대신 INVISIBLE, 페이드는 `withLayer()`, 창 크기가 바뀌어 stale인 페이지는 페이드가 시작된 뒤 240ms에 다시 만듦.
- 3. 커넥트 기기 이름·아이콘 (A1A7 98f23bb, A1A8 캐시): `DeviceNames.java`(원본 표 그대로, Siren 이름 필터). 기기 메뉴 두 곳, 설정의 기기 목록, 출력 칩, Siren 자신의 Connect 이름. 아이콘 `Icons.DEVICE_PHONE/FOLDABLE/TABLET/PC`(124–127). 폴드8 모델 번호는 원본 표에 없음.
- 4. Recap (A1A4): 가장 많이 들은 아티스트를 순위 목록(1–3위 강조색)으로, Spotify 소유의 Wrapped·Your Top Songs·On Repeat 등 재생목록 줄(라이브러리의 `/me/playlists?limit=50` 캐시 재사용). 시즌에는 Recap 맨 위에도 홈과 같은 Wrapped 카드.
- 5. 와이드 커버 화면 오른쪽 버튼 열 (A1A9): 설명 그림(`/mnt/project-files/upstream-a1a9/item5_cover_right_rail.png`) 보고 사용자가 “넣지 않기” 선택.
- 6. 한 곡 반복·429 (A1A1 f40701a): Siren에도 같은 코드가 있어 같은 버그. 반복 PUT에 device_id, 재생 요청 성공 뒤 250ms에 반복 다시 적용(이전엔 900ms 뒤라 재생이 덮어씀), 곡마다 최대 2번 자가 복구, SDK가 반복을 놓쳐 곡이 끝나면 같은 곡을 다시 재생.
  429: 페이싱이 6초 넘는 대기를 건너뛰던 버그, Retry-After 없을 때 5초, 변경 시 해당 경로만 캐시 삭제(디스크 전체 스캔은 백그라운드), 팔로우 확인 엔드포인트 기억.
- 테스트: `UpstreamA1Test` (클라우드 Maven Central 429로 이 세션에선 못 돌림, CI에서 확인).
- 링크된 디시 글 두 개(커넥트·PC판, 가사)는 클라우드에서 접속이 막혀 아직 못 읽음.

## 폴더블 전환 애니메이션 정리 1~3단계 (2026-12-02, 브랜치 `claude/project-thread-xepb2r` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 요청("폴더블 UI 애니메이션 자연스럽게 만드는 법 조사하고 재정비"). 조사 요약·점검·계획 문서: https://claude.ai/artifact/FggsY972mGeTXxt4VPoKF5
레이아웃 규칙(분할 비율, 플래토 위치, 분할 열기·닫기 방식 STILL_SPLIT)은 그대로, 움직이는 방식만 바꿈.

- 1단계 `Motion.kt`: 창 크기 변화 타임라인(400ms, 끝 250ms 페이드), 공간 곡선(0.2,0,0,1), 구분선 스프링(520/0.9), 튕기기 기준(1000dp/s, 멈춤 위치 24dp 안이면 그 위치).
  `Ui.Spring.to`는 시스템 애니메이션 끄기(배율 0, 절전)일 때 바로 목표값(프레임워크 애니메이터와 같은 동작).
- 2단계: 접기·펼치기 때 플레이어 커버(`NowPlaying.morphLayout`, 0.4/0/0.2/1 → `Motion.SPATIAL`), 하단 바(`Dock.morphFrom`, 620ms → 400ms),
  헤더(`Header.startPendingMorph`, 페이지 전환 스프링 → 같은 400ms 트윈)가 같이 시작해 같이 끝남. 가사·대기열 패널은 이미 컨트롤과 함께 페이드됨(변경 없음).
  탐색 페이지 페이드는 넣지 않음(사용자가 예전에 "리프레쉬 되는 것처럼 보인다"고 함).
- 3단계 `SplitHandle`: 놓으면 경계가 스프링으로 멈출 위치까지 미끄러진 뒤 양쪽을 한 번 배치(이전: 순간 이동). 손 속도를 이어받고, 두 위치 사이에서 빠르게 튕기면
  그 방향 다음 위치로. 끝까지 끌어 전체 화면 전환은 그대로 즉시. `Owner.snapTarget` 추가(MainActivity 분할 구분선, NowPlaying 3단 구분선).
- 4단계(넓은 화면 패널 이동·패널 끌어 닫기의 매 프레임 레이아웃 제거)는 사용자 확인 뒤.
- [실기기] 폴드 울트라·와이드 폴드에서 접기·펼치기(플레이어 열림/닫힘), 분할 구분선 끌어 놓기·튕기기, 3단 구분선, 개발자 옵션 애니메이션 끄기.

## 코드 현대화 A안, 조각 1: 앱 크기 (2026-12-02, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 요청(23:52 KST): "앱의 코드를 가장 최신이고 가벼운 방법으로 뜯어고치기". 선택지 A(View 유지 + 조금씩 다듬기)로 정하고,
사용량이 초기화될 때마다 작고 동작이 바뀌지 않는 조각 하나씩 진행. 순서: 앱 크기 → 안 쓰는 코드 → 큰 Java 파일 쪼개기·Kotlin 옮기기(파일 하나씩).
`NowPlaying.java`는 재생 화면(U1) 작업이 잠잠해질 때까지 손대지 않음.

- 조사(nxjbhz b96eb6c6): 디버그 APK 44.3MB 중 `libonnxruntime.so` 36.3MB(압축 없이 저장), dex 5.3MB(R8 꺼짐), `chip_*.png` 23장 2.3MB.
- `1e38eb36` 칩 이미지 23장 삭제: 쓰던 곳(NPU Bit-Perfect Assist)이 `94ba3b6e`에서 지워져 참조 0개.
- `72c522b4` 네이티브 라이브러리를 APK 안에 압축해 넣음(`packaging.jniLibs.useLegacyPackaging = true`). 설치 때 한 번 풀어 두므로 폰 저장공간은 그만큼 더 씀.
- `a48c2d7f` 배포 빌드 R8 켬, 가장 조심스러운 설정(`app/proguard-rules.pro`): 앱 코드 전부 유지·이름 안 바꿈·최적화 없음. 라이브러리의 안 쓰는 부분만 빠짐.
- 결과: 디버그 APK 44.3MB → 20.5MB, 배포 APK(서명 전) 16.0MB(dex 5.3MB → 2.0MB). 테스트 434개 중 실패 6개는 nxjbhz 856653c와 같은 `ScreenChangeTest` 6개(내 변경과 무관).
- [실기기] 배포 빌드(R8)로 웹 로그인(Spotify/Apple Music 웹), 표지 채우기(ONNX), 영상 가사 인식이 되는지 알파 전에 한 번 확인 필요.

## 셸프 모션 + Jetpack Compose 도입 (2026-12-02, 브랜치 `claude/project-thread-xepb2r` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자 지시서 "Album Shelf Motion"과 "compose로 바꿀 예정이잖아. 걍 compose로 만들지"(Compose 승인). 다른 앱의 코드·자산은 쓰지 않고 움직임 아이디어만 재현.

- Compose 기반(cc6f859a): Kotlin compose 플러그인 2.4.21, BOM 2026.11.01(ui, foundation, animation만), Compose 1.13이 요구해서 compileSdk 37.1(targetSdk 35 유지),
  CI는 platforms;android-37.1 설치. `ComposeHost.install`이 일반 Activity 창에 LifecycleOwner·SavedStateRegistryOwner를 달아 View 화면 안에 ComposeView를 둠.
  코드 현대화 스레드도 같은 커밋을 기반으로 씀.
- 설정 > 화면 "앨범아트 아래 제목"(`shelf_titles_below`, 기본 켬). 켬 = 각 화면의 지금 카드 그대로. 끔 = 홈·탐색의 앨범·플레이리스트 줄(곡 줄 제외)이
  Compose 카드(제목은 앨범아트 위)로 바뀌고 `ShelfMotion.pose`로 움직임: 줄 가운데 카드 1.0, 끝으로 갈수록 0.88배·최대 8dp 아래·불투명도 0.9,
  줄 스크롤 속도로 좌우 기울기(최대 3°), 페이지 세로 스크롤 속도로 앞뒤 기울기(최대 4°), 속도는 지수 평활(12/s)로 줄어 멈추면 평평해짐. 시스템 애니메이션 끔이면 움직임 없음.
- 카드 열기: `MainActivity.openItemFrom` → `NavStack.pushFrom`: 상세 화면이 카드 자리·크기에서 둥근 모서리로 커지며(450ms) 아래 화면은 0.94배·흐려짐, 뒤로 가면 원래대로.
  변형·외곽선만 프레임마다 바꿈(레이아웃 없음). Compose 공유 요소 전환은 상세 화면이 View라 쓸 수 없어 View로 같은 효과를 냄.
- 테스트 `ShelfMotionTest` 4개(기본 켬·View 줄 유지, 끔·Compose 줄과 되돌리기, 자세 계산·제한·애니메이션 끔, 카드에서 열기와 뒤로). CI 5a8cce0: 449개 중 실패 2개(전부터 있던 infoStage*).
  비교 스크린샷: 프로젝트 파일 shelf-motion/shelf_on_off_compare.jpg.
- [실기기] 끔에서 스크롤 느낌(기울기 크기·정착), 카드에서 열기, 폴드 접기·펴기 뒤 줄 모양, APK 크기 변화.

### 2026-12-02 웹 검색이 나무위키보다 먼저, 검색 순위대로 (L1-H, 사용자 "나무위키보다 웹 검색 결과(순위순 우선으로)", 0.5.1 확인 후)

- 채우기 기본 순서: 웹 검색 → 나무위키 → 벅스 → YouTube → Genius. 저장된 순서에 나무위키가 웹 위에 있으면 한 번만 웹을 나무위키 바로 위로 옮깁니다(`lyrics_order_web_first`, 벅스는 둘 다의 아래).
- 웹 검색 페이지는 검색 엔진 순위 그대로 읽습니다(오늘 넣은 티스토리→네이버 재정렬과 그 전의 "블로그 먼저"도 뺌).
- 저장된 가사를 다시 묻는 재시도도 웹 검색을 나무위키보다 먼저 합니다.
- 테스트: `LyricsWebTest.theWebSearchComesFirstInItsOwnOrder`(앞선 `tistoryThenNaverBlogsThenTheRest`는 사용자 지시로 바뀐 동작이라 이것으로 교체), `ScreenChangeTest` 순서 단언 갱신.

### 2026-12-03 가사 애니메이션 오픈소스 2개 시험 (L1-H, 사용자 "이런느낌의 오픈소스중에 애니메이션 포크해올만한거 있나" / "다 써봐")

- 라이선스 확인: amlv(github.com/dokar3/amlv, LICENSE Apache-2.0, 마지막 커밋 2023-12), Accompanist lyrics-ui(github.com/6xingyv/accompanist-lyrics-ui, LICENSE Apache-2.0, 2.0.0 = 2026-12-02)와 lyrics-core(Apache-2.0).
- 앱 라이브러리 추가(사용자 승인 "다 써봐"): `com.mocharealm.accompanist:lyrics-ui:2.0.0`, `lyrics-core:0.5.1`(Maven Central 메타데이터로 확인). amlv는 Maven에 없어 소스를 `com.dokar.amlv`에 그대로 넣고(LICENSE 동봉) Material3·ripple·awaitFrame만 바꿈(“Siren:” 표시).
- 설정 > 디버그 > 가사 애니메이션 비교(`LyricsLab.kt`, `Settings.LyricsLabPage`): 재생 중인 곡의 가사를 두 뷰로. 싱크 미세 조정·다른 버전 시간 맞춤(`Lyrics.forDisplay`) 반영, 플레이어 위치를 따라감. 플레이어 가사 화면은 그대로이고, 사용자가 고르기 전엔 바꾸지 않음.
- 변환: 단어 타이밍 → Accompanist 음절, 번역·발음 줄 유지. amlv는 줄만.
- 테스트: `ScreenChangeTest.lyricsLabShowsBothViews`(변환 단언 + 스크린샷 lyrics_lab_*).

### 2026-12-03 미리 작업의 가사 찾기를 여러 곡 동시에 (L1-H, 사용자 "미러, 가사 미리 작업하는 속도 좀 빠르게 해줘 … 개느리던데")

- 미리 작업(`Pregen`)의 곡 루프는 U1 스레드가 4곡 동시로 바꿉니다. 가사 쪽은 `Lyrics.fetch`의 스레드 풀이 3개라 그 4곡과 재생 중인 곡이 줄을 서므로 6개로(`Lyrics.POOL_THREADS`). 곡마다 출처는 전처럼 순서대로 묻습니다.
- U1 스레드에 알림: `Pregen.lyrics`가 결과를 공유 변수 `lastLyrics`로 넘겨서, 4곡 동시면 다른 곡의 가사로 빈칸을 셀 수 있음 → 결과를 직접 돌려주도록.

### 2026-12-03 싱크 가사만 직접 골라도 번역은 자동으로 (L1-H, 사용자 "싱크 가사 고르기랑 번역가사 고르기 별도로 돌게. 지금은 싱크만 잡아도 번역이 날아감")

- 원인: 직접 고른 가사(`LyricsPin`)는 모든 자동 채우기(웹·나무위키·벅스·YouTube·Genius 번역)를 건너뛰었습니다. 그래서 싱크만 고르고 번역을 "자동"으로 두면 번역이 비었습니다.
- 이제 싱크만 직접 고르고 번역 쪽은 자동이면, 고른 가사에 자동 가사와 같은 순서(설정 > 가사)로 번역을 채웁니다(`Lyrics.fillTranslation`). 번역(페이지·붙여넣기)을 직접 골랐으면 전처럼 그것만 씁니다.
- 테스트: `LyricsWebTest.syncedLyricsPickedByHandKeepTheAutomaticTranslation`.

### 2026-12-03 Aa 메뉴의 "가사 여기서 시작"은 항상 (L1-H, 사용자 "aa 확장메뉴에서는 가사 여기서 시작 무조건 보여줘")

- Aa 메뉴: 싱크 가사면 항상 "가사 여기서 시작"이 있습니다. Aa 옆 "지금 시작" 칩은 그대로 다른 버전 가사(길이 4.5초 넘게 차이)일 때만.
- 다른 버전 가사: 전처럼 시작 위치를 저장(`LyricsBorrow.setStartHere`). 이 녹음의 가사: 첫 가사 줄이 지금(반응 0.25초 뺌) 나오도록 싱크 미세 조정 값을 맞춤(`LyricsBorrow.nudgeToStartAt`, ±60초 안).
- 테스트: `LyricsBorrowTest.ownLyricsStartHereByTheNudge`.

### 2026-12-03 가사 화면 스크롤이 손을 떼도 이어서 미끄러짐 (L1-H, 사용자 "가사 화면 스크롤 반응성 조금 개선 바람")

- 전에는 손가락을 떼는 자리에서 가사가 바로 멈췄습니다. 이제 빠르게 밀고 떼면 그 속도로 이어 움직이다 약 0.3초 동안 감속합니다(`LyricsView.stepFling`, 감쇠 `FLING_DECAY` 4.2/s, 시스템 최소 플링 속도의 2배 이상일 때만).
- 미끄러지는 중에 닿으면 멈추기만 하고, 그 터치는 줄 탭(그 줄로 이동)으로 치지 않습니다. 가사 처음이나 끝에 닿으면 멈춥니다. 미끄러지는 동안은 현재 줄 자동 따라가기를 미룹니다(기존 3초 규칙).
- 테스트: `lyricsStartButtonBesideAaOnlyForAnotherVersion`에 스와이프 후 이어 움직임과 잡기 단언 추가.

### 2026-12-03 "지금 시작" 버튼을 Aa 옆으로 (L1-H, 사용자 "그거는 aa옆에 버튼으로 빼라", "가사시작 출현 조건은 싱크 길이 많이 다를때만")

- 다른 버전 가사(곡 길이와 4.5초 넘게 다른 싱크 가사, `LyricsBorrow.applies`)일 때만 가사 화면 Aa 왼쪽에 "지금 시작" 칩이 보입니다. 한 번 누르면 지금 위치(반응 0.25초 뺌)에 첫 가사 줄을 맞춥니다.
- Aa 메뉴의 "지금부터 가사 시작"은 빼고, "가사 시작 추정값으로 되돌리기"는 메뉴에 남겼습니다. 문자열 `lyrics_start_here` → `lyrics_start_chip`(영·한·일).
- 계기: 라이브 호문클루스(3:57)에 스튜디오 가사(3:51)를 쓰면 자동으로 3초(차이의 절반)만 밀어 간주 중에 가사가 시작됨.
- 테스트: `ScreenChangeTest.lyricsStartButtonBesideAaOnlyForAnotherVersion`, 화면 점검(`sweepPanel`)에 `startRect` 추가.

### 2026-12-03 가사 출처를 표 하나로 (L1-H, 코드 정리, 동작 그대로; 사용자 "라이브러리 없이 정리")

- `LyricsProviders.kt`(새 파일): 출처마다 id, 이름, 싱크 묶음 여부, 자체 한국어 줄 여부, 한국어 앱 밖 기본 꺼짐 여부를 한 줄로. 표 순서가 기본 순서입니다.
  전에는 `PROVIDER_IDS`/`PROVIDER_NAMES` 두 배열과 `API`/`TRANSLATING` 두 집합을 손으로 맞췄고, 한쪽만 바꿔 이름이 어긋난 적이 있습니다.
- `Lyrics.askProvider`: 출처별 조회 호출이 `lookup`과 `lookupOne` 두 곳에 같은 switch로 있던 것을 한 곳으로. `isProviderEnabled` 기본값은 표의 `koreanOnly`로.
- `LyricsEdit`, `LyricsPick`, `SelfTest`의 `PROVIDER_IDS.indexOf` → `PROVIDER_NAMES[i]` 이름 찾기를 표 조회로.
- 코루틴 라이브러리는 넣지 않았습니다(결정 카드). 스레드 풀과 조회 순서, 화면은 그대로입니다.
- 테스트: `LyricsProvidersTest` 7개(기본 순서, 이름 짝, 싱크 묶음과 한국어 줄 묶음, 한국어 앱/그 밖의 기본 켜짐, 사용자 스위치 우선, 표에 없는 출처).

## 코드 현대화 조각 2: 설정 > 정보를 Compose로 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

사용자(00:36 KST 12-03): "compose로 바꿀 예정이잖아. 걍 compose로 만들지" → 다음 조각부터 따로 떨어진 화면을 Compose로 옮김.
Compose 기본 설정(BOM 2026.11.01, compileSdk 37.1, `ComposeHost`)은 폴더블 애니메이션 스레드의 `cc6f859a`를 그대로 씀(중복 설정 없음).

- `SettingsCompose.kt`: `Widgets.Group`·행·`Settings.toggleRow`·`Widgets.caption`과 같은 크기·색·글꼴·One UI 눌림을 그리는 Compose 부품.
  아이콘(`Icons.IconView`)과 One UI 스위치(`Widgets.Toggle`)는 기존 View를 그대로 얹음(다음 조각에서 Compose로).
  행 물결 효과용으로 `androidx.compose.material:material-ripple`(같은 BOM) 추가. Material 전체는 넣지 않음.
- `Settings.AboutPage.build()`가 `SettingsCompose.about()`을 씀. 클래스 이름은 그대로(테스트가 씀).
- `SettingsComposeTest`: 예전 View 정보 화면을 테스트 안에서 다시 만들어 Compose 화면과 비교. 같은 글자, 밝은·어두운 테마 모두
  픽셀 차이 1% 미만(CI 8355b01에서 0.17%, 글자 안티앨리어싱만 다름), 자동 업데이트 스위치 저장 확인. 스크린샷 `about_views*`/`about_compose*`.
  `SirenForkTest`의 글자 모으기가 Compose 글자도 읽음(`ComposeText`).
- 테스트 446개 중 실패 2개(`ScreenChangeTest.infoStage*`)는 nxjbhz에도 있던 실패.
- 크기: 배포 APK(서명 전) 16.0MB → 19.3MB(Compose 라이브러리). 디버그 APK는 R8이 없어 더 큼.

## 코드 현대화 조각 3: 스위치·아이콘 Compose, 설정 > 일반 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

- `OneUiSwitch`: `Widgets.Toggle`과 같은 트랙·손잡이·크기, 같은 `Ui.Spring`(손잡이 380, 눌림 460), 탭·끌기 처리 그대로. 접근성에 스위치로 알림.
- `SettingsIcon`: `Icons.draw`로 그려 설정 줄에 View를 더 얹지 않음. `SettingsOptionRow`: `Widgets.Group.option`(체크 표시).
- `Settings.GeneralPage`(앱 언어)를 Compose로. View `Widgets.Toggle`은 아직 View 화면들이 써서 그대로 둠.
- `SettingsComposeTest`: 일반 화면도 예전 View 화면과 비교(밝은 0.11%, 어두운 0.11%), 언어 고르면 저장되는지, 정보 화면 스위치는 Compose 스위치로 눌러 확인.
- CI 6fc87db: 453개 중 실패 4개(`ScreenChangeTest`의 split grip, reflection, infoStage 2개)는 nxjbhz 91e1823과 같은 기존 실패.

## U1-design: 디자인 스킬 검토의 작은 제안 적용 (2026-12-03, 사용자 선택 "작은 것 먼저 (2, 3, 5, 6)")

Jakub's Skills(better-typography, better-ui, better-motion)와 Taste Skill의 "한 체계" 규칙으로 검토한 제안 6개 중 4개.
- 2 최소 글자 12sp: 탭 라벨 10.5→12sp, 카드 부제·칩·배지·EQ 라벨 10.5~11.5→12sp. 태블릿 탭 라벨 자동 축소 하한 8→10.5sp.
- 3 하단 바 커버 모서리: 바 모서리에서 커버 안쪽 여백을 뺀 값(폰 7→10dp). 플레이어 열기/닫기 변형도 같은 값에서 시작(`Dock.miniArtRadius`).
- 5 누름 효과: `Ui.PRESS_ICON` 0.90, `PRESS_BUTTON` 0.96, `PRESS_ROW` 0.98 (값 9개 → 3개, 45곳).
- 6 플레이어 경과·남은 시간과 앨범 뒷면 곡 길이에 `tnum`.
- 보류: 1 글자 크기 8단계 정리, 4 앨범 아트 모서리 통일(화면 전체가 바뀜).
- CI 9e4388a: 461개 중 실패 4개는 기준 1d215b1과 같은 기존 실패(tablet bottom row, split band, infoStage 2개).

## 코드 현대화 조각 4: 설정 > 스크로블 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

- `Settings.ScrobblePage`를 Compose로(`SettingsCompose.scrobble`). Last.fm·ListenBrainz 로그인 창(AlertDialog + EditText)은 View 그대로,
  Compose 화면이 부르도록 `lastfmDialog()`/`listenBrainzDialog()`를 private에서 package-private으로(이름은 그대로).
- 고친 점: Compose 스위치가 켜고 끈 뒤 접근성에 새 상태를 알리지 않았음(상태를 semantics 블록 안에서만 읽어 다시 그리지 않음). 컴포지션에서 읽도록 고침.
- 테스트: 스크로블도 예전 View 화면과 비교(밝은 0.17%, 어두운 0.17%), Spotify 스위치 저장, "연결"이 로그인 창을 여는지.
  정보 화면 스위치는 같은 화면에서 다시 읽지 않고 화면을 다시 열어 새 상태를 확인(Robolectric에서는 Compose 프레임 시계가 첫 테스트의
  Choreographer에 남아 이후 테스트에서 다시 그리기가 돌지 않음. 기기와는 무관한 테스트 환경 차이).
- CI e76ce3b: 462개 중 실패 2개(`ScreenChangeTest.infoStage*`)는 nxjbhz와 같은 기존 실패. CI의 Maven Central 429는 실패한 job만 다시 돌려 해결.

## 코드 현대화 조각 5: 설정 > 사운드 세부 조정 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

- `OneUiSlider`: `GlassSlider`와 같은 트랙·손잡이·그림자를 같은 `Paint`로 그리고 같은 `Ui.Spring(520, 0.72)`로 움직임. 끌 때 부모 스크롤을 막는 것도 그대로.
- `Settings.BitPerfectDspPage`(ReplayGain 스위치, 좌/우 채널 밸런스)를 Compose로(`SettingsCompose.bitPerfectDsp`). 밸런스 값 표시·저장·중앙 맞춤(±5 이내 → 0)은 예전 그대로.
- 테스트: 예전 View 화면과 비교(밝은 0.18%, 어두운 0.19%), 슬라이더를 90% 위치에서 누르면 밸런스 R 90으로 저장, ReplayGain 스위치 저장.
- CI e53a049: 463개 중 실패 2개(`ScreenChangeTest.infoStage*`)는 nxjbhz와 같은 기존 실패.

## 이퀄라이저: 앱 안의 EQ를 빼고 휴대폰 EQ로 (2026-12-03, 사용자 "EQ말인데 걍 시스템으로 넘기고 앱애선 빼지?")

- 앱의 10밴드 이퀄라이저(`Eq`의 DynamicsProcessing, `Eq.Bands`, `Settings.EqPage`)를 지움. 조각 6(이퀄라이저 화면 Compose)은 내보내지 않고 되돌림.
- `Eq`는 이제 휴대폰 이퀄라이저로 가는 다리: `AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL`(삼성 SoundAlive 등)을 앱 패키지·로컬 재생 세션과 함께 엶.
  설정 > 재생, 음질 도우미, 플레이어의 소리 메뉴·더보기 메뉴의 "이퀄라이저" 줄은 휴대폰에 열 수 있는 이퀄라이저가 있을 때만 보임(매니페스트 `<queries>`에 그 동작 추가).
- 기기에 있는 노래는 재생할 때 오디오 세션을 시스템에 알림(`ACTION_OPEN/CLOSE_AUDIO_EFFECT_CONTROL_SESSION`). 비트퍼펙트 출력일 때는 닫음(효과가 붙으면 믹서로 돌아가므로).
  Spotify는 원래도 앱 EQ가 닿지 않았음(WebView의 DRM 오디오). SoundAlive처럼 기기 전체에 거는 EQ는 Spotify에도 적용됨.
- 쓰지 않게 된 문자열 15개 삭제(eq_use, eq_bands, eq_presets, eq_custom, eq_state_on, 프리셋 이름 9개, eq_note), `eq_system` 추가(영·한·일).
- 테스트 정리(기능 삭제에 따른 것): `PrismUiTest`의 EqPage 부분(프리셋 저장 확인, 스크린샷 `58_equalizer`)과 `SettingsComposeTest`의 Compose EQ 테스트를 지움.
  대신 `SystemEqTest`: 휴대폰 EQ가 없으면 줄이 없고, 있으면 줄이 보이고 패널을 앱 패키지·세션과 함께 여는지, 세션 알림이 한 번씩만 가는지.
- 예전 EQ 설정값(eq_on, eq_g0~9, eq_preset)은 쓰지 않을 뿐 그대로 남음(해가 없음).

## 코드 현대화 조각 7: Spotify 처음 설정 안내 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

- `Settings.SetupGuidePage`를 Compose로(`SettingsCompose.setupGuide`). 대시보드 열기, Redirect URI 복사, Client ID 붙여 넣기 확인·저장, 직접 입력 창(View 그대로), 로그인, 웹 로그인 줄 동작은 예전 그대로.
- 테스트: 예전 View 화면과 비교(밝은 0.17%, 어두운 0.15%). `SetupGuideTest`는 Compose 글자도 읽고, View 줄이 없으면 Compose 줄을 누르도록(검사 내용은 그대로).
- CI 9438e30: 470개 중 `ScreenChangeTest` 6개 실패는 nxjbhz bba2c5b와 같은 기존 실패. `SystemEqTest` 1개는 테스트용 가짜 이퀄라이저에 DEFAULT 범주가 없어서였고 고침.

## 코드 현대화 조각 8: 설정 첫 화면 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

- `Settings.SettingsPage`(설정 탭 목록: 계정, 애플리케이션 8줄, 정보·둘러보기·의견 보내기, 점검 2줄)를 Compose로(`SettingsCompose.main`). 줄을 누르면 여는 화면은 그대로.
- 테스트: 예전 View 화면과 비교(밝은 0.19%, 어두운 0.19%), "일반" 줄을 누르면 일반 화면이 열리는지. `TourTest`는 View 줄이 없으면 Compose 줄을 누르도록(검사 내용 그대로).
- CI 07ecbe8: 475개 중 실패 2개(`ScreenChangeTest.infoStage*`)는 nxjbhz와 같은 기존 실패.

## 코드 현대화 조각 9: 생성된 확장 커버 목록 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

- `Settings.CoverFillPage`(설정 > 저장 공간 > 생성된 확장 커버)를 Compose로(`SettingsCompose.coverFills`). 모두 재생성·모두 삭제, 커버마다 그림(최대 220dp, 여백 포함), 재생성/다시 확장, 미러로 바꾸기 동작은 그대로.
  `redo`/`changed`를 private에서 package-private으로(이름 그대로).
- 테스트: 예전 View 화면과 비교(밝은 0.12%, 어두운 0.12%), "미러로 바꾸기"를 누르면 그 커버가 꺼지는지. `ScreenChangeTest`의 확장 커버 목록 검사 3줄은 Compose 글자를 읽도록(`ComposeText.shows`, 검사 내용 그대로).
- CI a736857: 479개 중 실패 3개는 기준 6d04032와 같은 기존 실패(`tabletFullWindowOpensTwoPanesSideBySide`는 그 뒤 nxjbhz에서 고쳐짐, `infoStage*` 2개).

## 코드 현대화 조각 10: 설정 > 콘텐츠 (2026-12-03, 브랜치 `claude/project-thread-1dp5eu` → CI 브랜치 `claude/project-thread-nxjbhz`)

- `Settings.ContentPage`(홈 섹션 스위치, 디스크 합치기, 홈 순서 화살표, 순서 초기화)를 Compose로(`SettingsCompose.content`). 화살표는 같은 40dp 원 안의 18dp 꺾쇠, 맨 위·맨 아래는 회색이고 눌리지 않음.
  `homeRowIcon`/`moveHome`을 private에서 package-private으로(이름 그대로), View 전용 `moveButton`은 삭제.
- 테스트: 예전 View 화면과 위·아래(스크롤 끝) 비교(밝게 0.73%/0.43%, 어둡게 0.74%/0.45%, 글자 가장자리 차이), 첫 섹션 스위치 끄기, 아래 화살표로 순서 바꾸기, 회색 위 화살표는 그대로, 초기화.
  `ScreenChangeTest.contentSettingsListEveryHomeRow`는 Compose 글자를 읽도록(`ComposeText.shows`), `PrismUiTest`의 홈 섹션 스위치는 `ComposeText.tapSwitch`로(검사 내용 그대로).
- CI c22ffaf: 489개 중 실패 4개는 기준 19ffc63(nxjbhz)과 같은 기존 실패(`infoStage*` 2개, U1 쪽 새 테스트 `draggingTheSplitWider…`, `expandFromTheEdge…`).

## 분할 화면 열고 닫을 때 플레이리스트·아티스트 이미지 튐 (2026-12-03, 사용자 녹화 2개)

- 사용자: "플레이리스트 이미지 팅팅 튀는거 언제고쳐", "아티스트 페이지도 튀고". 녹화: 분할(플레이어 패널)이 열리고 닫힐 때 페이지가 새 폭으로 다시 만들어지며
  플레이리스트 커버·제목이 가운데 ↔ 왼쪽 칸 가운데로, 아티스트 사진이 큰 사진 ↔ 왼쪽 카드로 한 프레임에 넘어감(아티스트의 기존 모프는 화면에서 보이지 않았음).
- 수정: `Page.rebuild()`가 분할 때문에 폭이 바뀌어 다시 만들 때(창 크기 변화는 제외) `glideTags()`로 정한 뷰의 화면 위치를 기억했다가, 새 배치의 첫 프레임에
  그 자리에서 시작해 새 자리로 420ms 미끄러짐. 미끄러지는 중에 다시 만들어지면 지금 보이는 자리에서 이어감.
  플레이리스트·앨범(`DetailPage`, `UnifiedPlaylistDetailPage`): 커버(이동+크기), 제목·부제목(가운데 이동만). 아티스트: 사진·이름(기존 모프를 이쪽으로 옮김, 나머지는 페이드 인 그대로).
- 테스트: `ScreenChangeTest.playlistAndArtistHeadersGlideWhenTheSplitOpensAndCloses`(열기·닫기 각각 첫 프레임은 원래 자리, 끝은 새 자리). CI b8cbdce: 490개 중 실패 2개는 기존 실패(`infoStageShowsTheWholeCover`, `expandFromTheEdge…`).

## 재생 화면 Compose 이전 (2026-12-03 시작)

- 지시서 "PixelPlayer 스타일 Jetpack Compose 플레이어 마이그레이션"(사용자 12-03 18:31 KST). Phase 0 분석과 Phase별 범위·위험은 `docs/PLAYER_COMPOSE.md`. 기준: de3eb33, 478개 중 기존 실패 2개(`infoStage*`).
- Phase 1 완료(12-03, 0.18.0 b731): 코덱 배지·진행바·볼륨을 Compose로 그림. View와 픽셀 비교 테스트 통과, 483개 중 기존 실패 2개뿐. 보고는 `docs/PLAYER_COMPOSE.md` Phase 1.

## Siren Next 재제작 (2026-12-05 시작, 계획 `docs/APP_REWRITE.md`, 브랜치 `claude/project-thread-l26hjx`)

### N0 새 모듈 뼈대
- 모듈 `next/`: 앱 이름 Siren Next, 패키지 `io.github.ihaival.siren.next`(지금 Siren과 나란히 설치), 소스 패키지 `com.oneuibook.siren.next`. Kotlin + Compose(ui·foundation·animation, BOM 2026.11.01), `androidx.activity:activity-compose` 1.13.0(Google Maven 최신 안정판, 12-05 확인). Material 없음. 버전은 `next/VERSION`(0.0.1), CI 실행 번호가 versionCode.
- 보안: `allowBackup=false` + 백업·기기 이전 제외 규칙, `usesCleartextTraffic=false` + `network_security_config`(옛 앱과 같은 파일). 테스트 `AppShellTest`가 확인.
- `SecureVault`(Kotlin `object`): 옛 앱과 같은 AES-256-GCM·Keystore 방식, 별도 키 별칭. 옛 앱과 다른 점 두 가지: 암호화가 안 되면 평문으로 저장하지 않고 저장 자체를 하지 않음(false 반환), 평문 값 이전 없음(새 패키지는 빈 상태에서 시작). 테스트 `SecureVaultTest` 5개.
- CI: `.github/workflows/next.yml`, 이 브랜치에 `next/` 관련 변경을 올리면 단위 테스트 + 디버그 APK, APK는 `u1-shots` 브랜치 `next/`(목록 `next/index.tsv`). 서명은 기존 CI 디버그 키 캐시와 같은 키.
- 로컬(클라우드) 확인: `:next:testDebugUnitTest` 9개 통과, `:next:assembleDebug` 성공(패키지·이름 aapt2로 확인).
- 메모: Spotify 로그인 리디렉트(`sirenmusic://callback`)는 옛 앱과 겹치면 선택 창이 뜨므로 N2에서 새 앱 전용 스킴을 정한다.

### N1 상태 모델 + 레이아웃 함수
- `state/PlayerState.kt`: 곡 ID는 소스 접두어(`spotify:` `apple:` `ytm:` `local:`), 곡·팔레트·재생 위치(매 프레임 외삽 `positionAt`)·출력 기기·진행값 `Progress(open, expand, lyrics, sheet)`. Sing은 `singFor = 곡 ID`라서 다음 곡이면 저절로 꺼지고, 발음 없는 곡은 켜지지 않음. 곡 전환은 곡·팔레트·위치가 값 하나로 같이 바뀜, 미러 미리 만들기 대상 = 지금 곡 + 다음 두 곡. 태블릿 옆 패널 최대 2개(세 번째는 두 번째를 바꿈, 같은 것을 다시 누르면 닫힘).
- `layout/`: `WindowKind`(폰 / 짧은 커버 화면 / 폰 가로 / 와이드 폴드 바깥 가로 / 긴 세로 단일 / 폴드 분할 / 태블릿 분할, 옛 ScreenClass 기준값), `SplitShare`(폴드 울트라 5:5 고정, 태블릿 1200dp 이상 플레이어 1/3 기본·끌어 바꾼 비율 유지, 와이드 폴드 안쪽 가로 6:4, 양쪽 최소 320dp), `Layout.compute(창, 진행값, 분할 비율, 옆 패널)` → 탐색 판·플레이어 판·띠·핸들·커버·미러 한 장·플래토(전체↔축소)·미리보기·가사·칩 줄·시트 묶음·옆 패널 위치. 모든 요소가 항상 상자를 가져서 어느 두 상태 사이도 튀지 않음.
- 옮긴 규칙: 플래토 8dp 떠 있음·좌우 대칭, 위 여백 몫 1/3(커버 화면 1/2)·분할 최소 24dp·48dp 미만이면 위 없음, 폰 가로 커버 화면 높이 꽉·가운데 선에 붙임, 와이드 폴드 바깥 세로 커버 축소(플래토에 안 가림), 바깥 가로 4:6, 큰 창 가로 5:5 오른쪽 열 세로 가운데, 가사 열면 커버는 머리 줄 48dp 썸네일·플래토 축소, 시트를 올리면 플래토가 위로 올라간 묶음이 됨(배경 유지), 태블릿 패널 4:6·1:1:1, 확장 중 탐색 판 고정·핸들은 가장자리에 남음.
- 테스트 20개(LayoutTest 13, PlayerStateTest 7): 사용자 기기 12개 창(폰, 폴드 울트라·와이드 폴드 안·바깥, 탭 S10+, 각 세로·가로) × 진행값 0/0.25/0.5/0.75/1. 보류 버그 연결: 1(미리보기 왼쪽 가장자리 = 가사 페이지), 3(모든 배치에 미리보기, 플래토가 상단바와 떨어짐), 5·9(같은 창이면 같은 배치), 10(진행값마다 모든 가장자리가 한 방향으로만 움직임).
- 아직 추정값: 플래토 높이 248dp·축소 150dp·짧은 가로 창에서 46dp 줄임(옛 값 기준)은 N4에서 실제 내용으로 잰다. 와이드 폴드 안쪽 세로는 지금 규칙대로 커버가 폭 전체이고 플래토가 커버 아래쪽을 덮으며(미러가 비쳐 보임) 미리보기도 커버 아래쪽 위에 놓인다. 분할 ↔ 전체는 지금 요소별 직선 보간이고, 플래토를 비율 그대로 한 덩어리로 옮기는 것과 가사 오른쪽 고정은 N6에서 다듬는다.

### N2 Spotify 로그인 + 재생
- `spotify/SpotifyAuth`: PKCE(S256), 상태값 상수 시간 비교·한 번만 사용, 토큰·verifier는 SecureVault. 리디렉트는 옛 앱과 같은 `sirenmusic://callback`(사용자 개발자 앱에 이미 등록된 값). 두 앱이 같이 깔린 동안 로그인 끝에 어느 앱으로 열지 묻는 창이 뜨면 Siren Next를 고른다. Client ID를 바꾸면 로그인이 지워짐(옛 규칙).
- `spotify/SpotifyApi`: `https://api.spotify.com/`만 토큰을 받음(`isAllowedApiUrl`), 401이면 한 번 갱신 후 재시도, 429는 Retry-After 전부 대기·재시작해도 유지, QUOTA_EXCEEDED는 최대 하루, 재생 명령과 기기 목록은 따로 짧게 대기(탐색 한도가 ⏯⏭·Connect를 막지 않음). 아직 옮기지 않은 것: 탐색 캐시·하루 탐색 예산·웹 플레이어 대체 경로(N9 탐색에서).
- `spotify/SpotifyWebDevice`: Web Playback SDK 숨은 WebView(Connect 이름 "Siren Next (기기명)"; 교체 때 "Siren"). 오리진 허용 목록(메인 프레임은 `siren.local`만, 프레임은 Spotify https 호스트만), 페이지마다 새 브리지 nonce, 권한은 Spotify 호스트의 Widevine만, 파일 접근·혼합 콘텐츠 끔, 브라우저 미디어 세션 끔, SDK 스크립트 디스크 캐시, 곡 바꿀 때 110ms 페이드. 옛 앱의 크로스페이드·NPU 음향 효과는 설정과 함께 N10에서.
- `spotify/SpotifyPlayback`: 앱 안 기기가 재생 중이면 SDK로 직접, 아니면 Web API. Connect 규칙을 테스트로 고정: 명령은 Spotify가 알려준 재생 기기로(세션이 다른 기기에 있으면 내 기기 이름을 절대 넣지 않음, 12-03 폰↔탭 버그), 앱 안 기기는 아무 세션도 없을 때만 세션을 가져옴, 사용자가 고를 때만 옮김(고르면 기기 이름 즉시 바뀜), 공식 Spotify 앱 폰·태블릿은 목록에서 숨김, `/me/player`는 4초에 한 번, 명령보다 먼저 물은 답은 버림, ⏭/⏮ 직후 떠난 곡을 말하는 답은 4초 무시, 반복 설정은 곡마다 최대 2번 되돌림, 컨텍스트 재생 거절 시 곡 목록으로 다시, 기기가 없으면 앱 안 기기를 최대 8초 기다림.
- `playback/`: Media3 `MediaSessionService` + `StorePlayer`(SimpleBasePlayer, 상태 저장소를 그대로 보여주고 버튼은 소스로). 알림·잠금화면·블루투스 버튼. 원격 Connect 기기가 재생할 때는 세션 없음(옛 규칙, 볼륨 키). 오디오 포커스: 통화·다른 앱이면 멈춤, 짧은 알림은 20%로 줄임, 짧은 중단 뒤 다시 재생. 의존성 추가 `androidx.media3:media3-session:1.11.1`(AndroidX 허용 범위, Google Maven 최신 안정판 12-05 확인). 코루틴(`kotlinx-coroutines`)은 Compose가 이미 가져오는 것을 상태 흐름에 씀(새 라이브러리 아님).
- 아직 옮기지 않은 것: Spotify 앱 미디어 세션 읽기(알림 접근, 옛 `SpotifySession`; 다른 기기 재생 상태를 요청 없이 받기)는 N4 출력 기기 선택기와 함께. 반복 한 곡 안전망(SDK가 반복을 놓칠 때 같은 곡 다시)은 N5 전에.
- 확인용 화면 `DevShell.kt`(Client ID·로그인·재생 중·⏮⏯⏭·기기 목록·좋아요 곡 재생): 디자인 아님, N8에서 지움.
- 테스트 55개 모두 통과(새로: SpotifyAuthApiTest 9, WebPlaybackTest 5, SpotifyPlaybackTest 10, StorePlayerTest 2).

### N3 커버 + 미러 한 장
- `art/MirrorSheet`: 곡마다 한 번, 창 크기와 무관한 고정 크기(커버 256px + 사방 1.25배 미러 = 896px 정사각형, 약 3MB)로 커버 + 상하좌우 미러를 만든다. 가장자리에서 한 번만 뒤집고(두 번째 사본이 보이지 않게 그 뒤는 끝 줄을 늘임), 블러는 가장자리를 지나면 빠르게 세지고(사진이 아니라 색과 빛), 끝으로 갈수록 어두움: 아래 70%, 위 35%, 옆 40%. 커버 자리는 원본 그대로.
- `ui/CoverSheet`: 레이아웃의 커버 상자와 미러 상자(`Layout.sheetOf`)에 그리기만 한다. 미러 첫 18dp는 화면 해상도의 원본 커버를 뒤집어 그려서 커버와 미러 사이 이음새가 없음. 상자가 움직이거나 커져도 다시 만들지 않음(커버와 미러는 한 덩어리).
- `art/CoverPalette`: 옛 방식 그대로 커버 네 귀퉁이 색 → 가장 화려한 색(포인트)·색상이 가장 먼 색(보조), 채도 0.75 이하·밝기 0.35–0.85로 순하게. 플래토 글로우가 N4에서 이 색을 씀.
- `art/TrackArtStore`: 지금 곡 + 다음 두 곡의 커버·미러·색을 미리 만듦(https만, 디스크 캐시, 메모리는 6곡). `ShownTrack`: 새 곡은 아트가 준비된 순간 커버·미러·배경·제목이 한꺼번에 바뀌고, 그 전까지는 이전 곡이 그대로 보임. 1.5초 안에 안 오거나 커버가 없는 곡은 아트 없이.
- 외부 라이브러리 없이 구현(이미지 로더·블러 직접). 확인용 화면에 폰 비율 미리보기를 넣음.
- 테스트 61개 통과(새로 ArtTest 6: 크기 고정·커버 원본 유지, 가장자리 이어짐·멀어질수록 흐림, 아래가 가장 어둡고 한 방향으로만 어두워짐, 팔레트, 새 곡은 아트와 함께만 나타남, 두 곡 앞까지만 만들고 http는 받지 않음). 합성 커버로 만든 미러 한 장을 직접 보고 블러 곡선을 조정함(처음 것은 미러 속 모양이 너무 또렷했음).

### N4 플래토 + 출력 기기 선택기
- `layout/PlateauRows`: 플래토 안 배치를 너비와 진행값 두 개(축소 `compact`, 시트 `sheet`)의 함수 하나로. 전체(236dp: 제목 22sp·아티스트 16.5sp, 오른쪽 위 ＋ ♡ ⋮, 진행바 108dp, 시간·음질 줄, 버튼 다섯 개 194dp), 축소(150dp: 제목 없음, 물결 없는 진행바, 음질 왼쪽·출력 기기 오른쪽, 버튼 다섯 개; 진행바 선 위 여백 = 재생 아이콘 아래 여백 22dp, 음질 줄은 그 가운데), 시트를 올렸을 때 위로 올라간 묶음(156dp, 사용자 12-05 스크린샷 그대로 + 플래토 배경: 가사 알약, 제목·아티스트 0.8배와 그 오른쪽 작은 ⏮ ⏯ ⏭, 진행바, 시간과 그 사이 음질)이 모두 같은 함수에서 나옴. 없어지는 요소는 움직임 앞 40% 안에 사라지고 생기는 요소는 뒤 40%에 나타남. 크기는 옛 플래토(u1 스크린샷 7da2c71)에서 잼. 레이아웃의 `PlateauMetrics`가 이 높이를 씀(짧은 가로 창 46dp 줄임 그대로).
- `ui/Plateau`: 컴포저블 하나. 표면은 옛 승인안 그대로(어두운 One UI 카드 + 커버 네 귀퉁이 색 빛 네 개가 재생 중 천천히 흐름, 전체 80% 불투명, 1dp 테두리, 곡이 바뀌면 0.6초에 색이 바뀜, 밝은 테마는 밝은 바탕 + 잉크색 글자). 진행바는 옛 G 스타일 물결(전체 플래토에서만), 끌기·탭으로 이동. 셔플·반복 꺼짐은 흐린 색, 켜짐은 흰색 + 1.12배, 한 곡 반복 "1". 위로 올라간 묶음에도 플래토 배경(사용자 12-05).
- 음질 줄: 코덱 + BPM(`Quality`). Spotify 앱 안 재생은 문서대로 AAC 256kbps 44.1kHz(Web Playback SDK는 프리미엄 전용), 다른 Connect 기기는 알 수 없어서 비움. 공간에 맞는 가장 긴 문구를 고름. BPM 값은 출처가 붙는 N5부터.
- 출력 기기 선택기(`output/Outputs` 모델 + `ui/OutputPicker`): 이 휴대폰과 로컬 출력(블루투스·유선·USB, 같은 이어폰이 두 번 나오면 하나로) → Spotify Connect 기기(앱 자신의 기기는 "이 휴대폰"으로만) → "Bluetooth 기기 찾기". 로컬 출력 전환은 공식 문서·SDK api-versions로 확인한 `MediaRouter2.showSystemOutputSwitcher()`(API 34부터; 그 전이나 거부되면 블루투스 설정). Connect 기기에서 재생 중에 이 휴대폰 쪽을 고르면 앱 안 기기로 재생을 가져오고, 지금 시스템 출력과 다른 로컬 출력을 골랐으면 이어서 시스템 출력 창을 엶. 사용자가 고를 때만 재생을 옮김(옛 규칙). 축소 플래토의 기기 라벨은 지금 소리가 나는 곳(Connect 기기 이름, 아니면 시스템 출력 이름, 아니면 "이 휴대폰").
- `spotify/SpotifyAppSession`(옛 `SpotifySession`): 알림 접근을 허용하면 다른 기기에서 재생 중인 곡을 Spotify 앱 미디어 세션으로 따라가고 ⏯ ⏭ ⏮·이동도 세션으로 보냄. `/me/player`는 곡이 바뀔 때 한 번, 세션이 따라가는 동안 3분마다, 세션이 없으면 20초마다(앱이 화면에 있을 때만), 앱 안 기기가 재생 중이면 묻지 않음.
- 테스트 79개 통과(새로: 플래토 줄 7 — 모든 기기·진행값에서 레이아웃 상자 높이와 일치, 보이는 요소가 플래토 안, 버튼 겹침 없음, 축소 플래토 위아래 여백 같고 줄 간격 고름(보류 버그 회귀), 움직임 중 되돌아감 없음; 플래토 그림 4 — 전체·축소·올라간 묶음·밝은 테마·선택기; 출력 5; 세션 3). 그림은 `next/build/outputs/ui-screens/n4_*.png`.
- 아직: 버즈 모델별 아이콘(옛 BUDS 계열)은 설정과 함께 N10, 무지개 음질 색 설정·FLAC 글로우는 내 기기 음악(N11)과 함께. 플래토 ＋ ♡ ⋮의 동작은 N9(좋아요·플레이리스트)와 N10(메뉴). 알림 접근 허용 버튼은 지금 확인용 화면에만 있고 설정 화면은 N10.

### N5 가사
- 반복 1곡 안전장치: 앱 안 기기에서 Spotify가 반복 1곡을 놓치면(곡이 끝나 멈춤, 또는 스스로 다음 곡으로 넘어감) 같은 곡을 다시 틀고 repeat=track을 다시 보냄. 사용자가 넘긴 곡은 건드리지 않음.
- 싱크 가사(`lyrics/SyncProviders`, `SyncPick`): NetEase(YRC 단어 싱크·한국어 tlyric·romalrc) → LRCLIB(이중 언어 LRC를 번역으로) → QQ Music → Kugou를 한꺼번에 묻고(소스 순서는 사용자 12-02 "NetEase 먼저"), 12-05 새 순서로 고름: 1) 가사의 녹음 길이가 곡과 3초 안(모르면 그다음, 크게 다르면 뒤) 2) 단어 싱크 > 줄 싱크 3) 첫 줄 시작이 보컬 시작에 가까운 것 4) 소스 순서. 보컬 시작은 알려주는 곳이 없어서 후보들 첫 줄 시작의 중앙값으로 잡고, 0.5초 안 차이는 같은 것으로 봐서 소스 순서가 정함(근사, 실기기에서 어긋나면 다시). 한국어 줄이 원문 자리에 섞인 가사("Cry Baby")는 맨 뒤, 싱크 없는 가사는 아무도 싱크가 없을 때만.
- 채우기(`lyrics/Fill`): 싱크 가사에 한국어 줄이 없거나 가사가 아예 없을 때 웹 검색(구글 숨은 페이지 → 네이버·다음 블로그 → DuckDuckGo·Bing, 검색 순위 그대로) → 나무위키 → 벅스 → 유튜브 공식 영상 자막 → Genius 순서(사용자 12-02). 페이지 줄은 줄바꿈과 상관없이 싱크 가사 글자에 맞춰 시간을 얹음(옛 namuRetime). 다른 곡·다른 버전 페이지는 줄의 4분의 1이 안 맞으면 버림. 한 곳에서 못 찾으면 그 곡은 3일 동안 다시 묻지 않음. 벅스 첫 요청의 429 쿠키는 벅스 호스트만 보관.
- 발음(`lyrics/Romaji`): 옛 LyricsPron 그대로. NetEase 로마자 줄이 있으면 그것으로, 아니면 가나만 있는 줄만(한자는 읽기를 추측하지 않음). 블로그·나무위키가 준 발음 줄이 있으면 그것을 씀.
- 저장: 찾은 가사 30일, "없음" 1일. 지금 곡과 다음 곡을 미리 찾음.
- 렌더러 하나(`ui/LyricsView`, 사용자 12-05 카드 "직접 그리기"): 페이지와 미리보기가 같은 줄 그리기 함수를 씀. 지금 줄은 밝고 단어 싱크대로(없으면 글자 수대로, 글자당 최대 0.45초) 차오름, 나머지 줄은 통째로 흐림, 줄들은 감쇠비 0.9 스프링으로 조금씩 늦게 따라옴, 줄 탭 = 이동, 끌면 2.5초 뒤 지금 줄로 돌아옴. 번역이 먼저, 발음은 Sing일 때만 그 아래. 크레딧·앞 태그 줄은 페이지에서 흐리게(시간 폭 0, 강조 안 됨), 미리보기에서는 뺌. 5초 넘는 간주(첫 줄 전 포함)는 점 세 개. 미리보기: 지금 줄만, 아래 정렬, 왼쪽은 미리보기 칸 왼쪽에 딱 맞음, 칸보다 크면 글자를 줄여서(최소 70%) 잘리지 않음, 발음 없음.
- Sing: 발음 줄이 있는 곡에서만 켜지고, 그 곡에만 적용, 다음 곡이면 꺼짐(`PlayerState.withSing`/`withTrack`).
- 보류 버그 중 회귀 테스트로 묶은 것: 미리보기 왼쪽 정렬, 3줄 아래 잘림, 미리보기 간주 표시, 싱크 가사 순서, 크레딧 줄이 강조되지 않음.
- 테스트 106개 통과(새로: 싱크 선택 11, 타임라인 5, 가사 그림 2, 채우기 8). 그림 `next/build/outputs/ui-screens/n5_*.png`.
- 아직: 가사 페이지 둘레(위 헤더 커버·제목·＋ ⋮, 아래 큐·Aa·Sing 줄, Aa 메뉴의 "가사 여기서 시작", "지금 시작" 버튼, 수동 연결)와 가로·분할 배치는 N6~N7 전환·배치와 함께. 로마자 제목 곡의 원래 글자 제목 찾기(옛 LyricsTitle, Ado "Ibara")와 가사 출처 진단은 N8 전에. BPM 출처는 N10.

### N6 전환 + 플레이어 화면
- 도구 최신 안정판 (사용자 12-05 "최신 앱 환경이랑 언어로"): Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.3, Compose BOM 2026.12.00, Media3 1.11.1, next targetSdk 37 (dba8e424). Kotlin 2.5가 막는 한 줄 (old app LyricsVideoOcr.miss에 `: Unit`, 동작 같음).
- ui/PlayerMotion: 진행값 4개(open/expand/lyrics/sheet) Animatable, 손가락 drag + 놓으면 Settle(가까운 끝, 1.2/s 넘는 fling은 그쪽 끝, 420ms 비례, 최소 140ms, 넘침 없음). Back: 시트 → 가사 → 펼침 → 플레이어.
- ui/PlayerScreen: Layout.compute 하나로 전부 배치 (페이지, 띠, 커버 시트, 가사 배경·페이지·미리보기, 헤더, 칩 줄 queue·Aa·Sing, 큐 패널, 플래토, 핸들). AppShell: WindowSpec(인셋 + maximumWindowMetrics), 분할 창은 플레이어 열린 채 시작, 출력 선택기.
- 가사 연 채 펼치기 (§3.5): 헤더 커버·제목은 제자리에서 사라지고(처음 40%) 큰 커버는 제자리에서 나타남(마지막 40%), 칩은 아래에서 사라지고 위에서 나타남. 끝(e=1)에서는 진짜 헤더·칩으로 넘김.
- 테스트 160 (N9/N10 포함): SettleTest, LayoutTest.expandWithLyricsFadesInPlace / expandWithoutLyricsHasNoGhosts, PlayerShotTest(폰, 폰 가사, 폴드 울트라 분할, 가사 연 채 반쯤 펼침). 캡처 테스트는 Frames.pace(테스트 시계가 움직일 때만 프레임)로 — 매 프레임 시간을 읽는 가사가 Robolectric 즉시 vsync에서 끝나지 않던 문제.
- 둘러보기 스레드 N9·N10 병합 (3ed13503, de8570b5). N8에서 연결: BrowseHost, auth, 테마/accent/nav, RecapStore·Scrobbler onState, 가사 설정(LyricsPrefs 순서·크기), settingsRestored, 매니페스트 REQUEST_INSTALL_PACKAGES + EQ queries.
- 남음: Aa 메뉴(가사 여기서 시작, 지금 시작, 직접 연결), 큐 패널은 아직 upNext 목록만.

### N7 기기별 배치
- ui/DeviceShotTest: 폰·폴드 울트라(바깥·안)·와이드 폴드(바깥·안)·탭 S10+ 세로/가로 12개 창 × 상태(플레이어, 가사, 큐 시트 / 분할은 전체·전체+가사), 만든 커버·미러·가사로 그림. build/outputs/ui-screens/n7_*.png (모음 /mnt/project-files/next/n7/).
- 고친 것: 두 열(가로·4:6·펼친 전체) 가사 열면 커버가 축소 플래토 위 공간에 맞게 줄어듦(가리지 않음, LayoutTest.plateauNeverCoversTheCover). 가사 썸네일은 미러 없이 커버만(CoverSheet mirror 알파). 미러 시트 바깥 10%는 커버 색 배경으로 녹아듦 — 와이드 폴드 바깥 가로에서 오른쪽 검은 띠 없어짐. 큐 시트 올리면 미리보기 사라짐.
- 탭 S10+ 핸들: 끌면 먼저 분할 비율이 바뀌고(창 폭별로 기억), 최대 비율을 넘어 끌면 전체화면. 반대로 끌면 전체화면이 먼저 풀림. 폴드 울트라는 5:5 고정이라 핸들은 전체화면만(SplitShare.drag, 테스트).
- 예외(기존 규칙대로 둠): 와이드 폴드 안 화면 세로 = "앨범 최대로"(12-02) 커버 가장자리까지, 플래토가 아래를 덮음. 와이드 폴드 안 화면 가로 분할 = "넓은 분할에서는 커버를 줄이지 않음"(12-01) — 플래토가 커버 아래 약 1/4을 덮음. 사용자에게 물음(12-05) → 사용자 13:16 "울트라 가로처럼": 와이드 폴드 가로도 FOLD_SPLIT 5:5, 분할 칸은 커버를 플래토 위까지만 줄이고 양옆은 미러(458138bf).
- 테스트 174.

### N8 첫 테스트 빌드 (Spotify 플레이어 + 둘러보기)
- AppShell: BrowseHost(둘러보기·설정) + 플레이어 + ui/BottomBar(폰: 뮤직바 위·탭 아래, 스크롤하면 [첫 탭][뮤직바][검색] 한 줄로 접힘; 폭 700dp 이상은 한 줄; 분할에는 뮤직바 없음). 뮤직바: 누르기·위로 = 플레이어, 좌우 = 다음/이전. 좋아요 동기화, 리캡·스크로블 onState, 업데이트 자동 확인, 플래토 ＋ ⋮ = 곡 메뉴. DevShell 삭제.
- 가사 설정 연결: 싱크·채우기 순서와 한국어 번역 여부를 LyricsPrefs에서 읽고, 바뀌면 다시 찾음(LyricsStore.reset). 글자 크기(LyricsStyle.scaled).
- Aa 메뉴(글자 크기, 가사 여기서 시작, 싱크 되돌리기) + "지금 시작" 칩(길이 차이 4.5초 초과·오프셋 없을 때). 오프셋은 곡별(앱 실행 중).
- 매니페스트: REQUEST_INSTALL_PACKAGES, 시스템 EQ <queries>. 설정 > Spotify 계정에 "Spotify 앱 따라가기"(알림 접근) 줄.
- 사용자 12-05: 두 열 화면에서 가사 미리보기가 가운데 선을 넘어 커버 쪽에 붙음 → 가사·미리보기 글자 가장자리를 플래토 글자 가장자리에 맞춤(LayoutTest.previewStaysInThePlateauColumn). 와이드 폴드 바깥 세로에서 미리보기가 커버 아래쪽에 겹치는 것은 사용자 OK.
- 테스트 178.

### N9 둘러보기 (병렬 스레드, 브랜치 `claude/project-thread-1izdvq`, 사용자 12-05 승인)
- 패키지 `browse/` + `spotify/SpotifyBrowse.kt`. 셸은 `BrowseHost(model, actions, modifier, padding, accent, cover)` 하나만 넣으면 됨: 탭(홈·탐색·보관함·검색)마다 페이지 쌓기, 뒤로, 곡 메뉴·알림 줄까지 그 안에서(분할 화면에서도 왼쪽 칸 안). 재생은 `BrowseActions`(→ `SpotifyPlayback.playContext/playUris`), 플레이어 쪽은 `BrowseModel.notePlaying(contextUri, title, image)`로 홈 최근 칸을 바로 채움.
- `SpotifyBrowse`: 옛 캐시 규칙 그대로(신선 기간·보관 기간, 429·오류 땐 보관본), 메모리 + 디스크, 같은 요청은 한 번만 보냄, 처음엔 보관본으로 즉시 그리고(`fromSaved`) 새 답으로 바꿈. 당겨서 새로고침·변경(좋아요 등)이 버린 답은 재시작 뒤에도 디스크에서 돌아오지 않음. 2026 API 모양(`item`/`items`, 재생목록 50개, `/me/library`) 둘 다 읽음.
- 페이지: 홈(최근 재생 칸, 오늘의 추천, 새 음악, 플레이리스트, 추천, 좋아요, 저장 앨범, 아티스트, 아티스트 신보, 새 앨범, 차트; 번호; 당겨서 새로고침), 탐색(약 29개 선반 + 새로고침 칩), 보관함(One UI 행 + 최근 저장한 곡), 앨범·플레이리스트·쇼, 아티스트(사진 머리, 인기 곡, 디스코그래피 칩 + 전체), 목록(좋아요·차트·저장 앨범 등, 페이지 넘김), 검색(제안 120ms, 결과 420ms, 기록 10개, 장르 칸). 모든 곡 목록에 좋아요 ✓.
- 곡 메뉴(⋯, 카드는 길게 누르기; 옛 trackMenu 시트 모양): 재생, 대기열에 추가, 플레이리스트에 추가(내 것과 공동 편집, 새로 만들기), 앨범·아티스트로 이동, 곡 라디오(아티스트의 Spotify 라디오 재생목록; 곡별 라디오는 웹 플레이어 대체 경로와 함께), Spotify에서 열기, 공유. 플래토의 ＋ ⋮도 이 메뉴(`BrowseModel.menu`)를 쓰면 됨.
- 재생 중 커버 색 배경(옛 AlbumTint): 홈·탐색·탐색에서 연 페이지 뒤, 곡이 바뀌면 1.2초에 바뀜, 설정 키 `explore_album_wash`(기본 켬). 셸이 `cover`로 커버 색(주·보조·선명)을 넘김.
- 큐 대체(`ContextQueue.after`): Spotify 큐를 못 물을 때 재생 중인 앨범·재생목록에서 지금 곡 다음 곡들(최대 35).
- 테스트 22개(데이터 15, 곡 메뉴 6, 페이지 그림 1 — 그림 `next/build/outputs/ui-screens/n9_*.png`). Robolectric에서 Compose 효과는 첫 액티비티에서만 돌아서 페이지 그림은 한 테스트에서 차례로 찍음.
- 아직: 헤더의 진짜 블러(지금은 옛 비블러 대체 그라데이션), 넓은 창 아티스트 두 칸 배치, 웹 플레이어 대체 경로(SpotifyOpen), 보관함의 Recap·공유 재생목록 행, 여러 출처 재생목록(N11).

### N10 계정·설정·하단 탭 (병렬 스레드, 브랜치 `claude/project-thread-1izdvq`)
- 계정 팝업(`browse/Account.kt`): 계정 버튼에서 커지며 열림(옛 GlassMenu 팝오버 자리·크기 296dp). 맨 위 버즈식 소스 토글(내 기기 음악 / Spotify / Apple Music / YouTube Music, 네 개라 이름은 두 줄까지), 그 아래 **프로필 카드 한 장 = 고른 소스**(토글을 바꾸면 바뀌고, 좌우로 밀어도 소스가 바뀜, 펼쳐지지 않음), 맨 아래 슬립 타이머 | 업데이트 확인(새 버전이면 점) | 설정 타일. 로그아웃·기기 전환 없음. 분할 화면에서도 둘러보기 칸 안. 고른 소스는 저장(`source`), 홈 아바타는 고른 소스의 사진 + 배지.
- Wrapped: 12월~1월 7일에 홈 제목 줄(홈과 계정 버튼 사이)에 알약, 누르면 Spotify 앱의 Wrapped(옛 Wrapped.pill 그대로).
- 하단 탭 모델(`browse/NavTabs.kt`): 최대 4개, 순서 바꾸기, 빼기(마지막 하나는 남김), 초기화, 소스 전환 버튼(내 기기 음악 ↔ 마지막 스트리밍 소스), 스크롤 때 접기, 검색 왼쪽/오른쪽. 곡·플레이리스트·앨범·아티스트·설정도 탭이 됨. 바는 셸이 `model.nav.places`로 그리고 탭은 `model.go(kind)`. 공유 재생목록(N11)과 Recap 탭은 아직 목록에 안 보임.
- 설정(`settings/`): 옛 One UI 모양 그대로. Spotify 계정(이름·요금제, 다시 연결, 로그아웃, Client ID 바꾸기, Redirect URI 복사, 대시보드), 일반(언어: 안드로이드 13+ 앱별 언어), 화면(테마, 강조색 10가지 — 맞춤 RGB·앨범 색 포함, 앨범 색 배경 켜고 끄기), 하단바, 콘텐츠(홈 줄 켜고 끄기·순서), 재생(폰 이퀄라이저 — 없으면 숨김, Spotify 앱 열기), 저장공간(그림 캐시), 정보(버전, 업데이트 확인, 자동 확인). 테마·강조색은 `model.app`(셸도 같이 읽음).
- 업데이트(`settings/Updater.kt`): GitHub 릴리스 중 `next-v<버전>` 태그만(옛 앱 릴리스는 제외), 이 저장소 릴리스 HTTPS 주소만, 받은 APK의 패키지명·서명 인증서가 이 앱과 같아야 설치 화면으로 넘김(보안 규칙 그대로). 매니페스트에 `REQUEST_INSTALL_PACKAGES`와 이퀄라이저 `<queries>`가 필요(셸 쪽 파일이라 플레이어 스레드에 요청).
- 테스트 31개(설정 7 추가: 하단 탭 규칙·저장, 소스 전환, 테마·강조색, 버전 비교, 릴리스 고르기, 신뢰 주소). 그림 `n9_account/settings/appearance/navbar.png`.
- 아직: Recap 페이지, 하단바 "컨트롤 올리기" 슬라이더(바가 셸 쪽), 가사 설정 페이지(가사 기능 쪽과 함께), Last.fm 등 스크로블, 설정 백업, 피드백·자가 점검 페이지.

### N10 남은 것 (리캡, 가사 설정, 스크로블, 백업) — 병렬 스레드
- 리캡(`browse/RecapStore.kt`, `browse/Recap.kt`): 앱이 직접 세는 재생 기록(곡×월, 곡이 재생을 시작할 때 한 번, 모든 소스; `filesDir/recap_v1.json`, 600칸 넘으면 최근 500). 페이지 = 옛 RecapPage: Spotify / 로컬 리캡 전환, 기간 칩(4주·6개월·전체 / 이번 달·올해·전체), 요약 카드, 순위 아티스트, 많이 들은 곡, (로컬) 앨범 레일, (Spotify) Spotify 결산 재생목록. 홈 제목 줄 = Wrapped 시즌엔 Wrapped 알약, 아니면 리캡 알약(설정 > 콘텐츠의 "홈 화면에 리캡 표시"). 보관함 맨 위 줄, 하단 탭에도 넣을 수 있음. 곡 정보 패널용 `RecapStore.statsFor`(옛 SongStats) 포함. **플레이어가 할 일**: 재생 상태마다 `RecapStore.onState(ctx, track, playing)`.
- 가사 설정(`settings/LyricsPrefs.kt`, `settings/LyricsSettings.kt`): 온라인 가사, 한국어 번역 줄, 가사 크기(80–150%, 5%), 싱크 묶음(NetEase·LRCLIB·QQ·Kugou)과 채우기 묶음(웹 검색·나무위키·벅스·YouTube·Genius)을 각각 손잡이로 끌어 순서 + 스위치(한국어 웹 소스는 한국어 앱에서만 기본 켬), 가사 캐시 비우기. **플레이어가 할 일**: `model.lyrics.asked(sync)` 순서대로 묻기, `version`이 바뀌면 다시 찾기, `BrowseActions.lyricsChanged(clearCache)` 구현, 가사 크기 `scale()` 반영. 빠진 것: 옛 "발음 표시"(Sing이 대신, 12-05 결정), 기계 번역 엔진·키(새 앱에 번역기가 아직 없음), 동영상 OCR 스위치(N13).
- 스크로블(`scrobble/Scrobbler.kt`, `settings/ScrobbleSettings.kt`): Last.fm·ListenBrainz, 사용자 본인 키를 SecureVault에(비밀번호는 한 번만 쓰고 저장 안 함), 절반 또는 4분 규칙, 지금 재생 중 알림, Spotify 곡은 설정을 켰을 때만, 못 보낸 기록은 쌓았다가 다시 보냄, 두 HTTPS 호스트만. 설정 > 재생 > 스크로블(연결 양식은 그 자리에서 펼침). **플레이어가 할 일**: 재생 상태마다 `model.scrobbler.onState(track, playing)`.
- 백업(`settings/SettingsBackup.kt`, `settings/BackupSettings.kt`): 설정을 파일로 저장/불러오기(로그인·키·암호화 값·비밀 같은 이름은 안 넣고 안 받음, 합치기), "가사도 함께 저장"이면 `cacheDir/lyrics`의 SHA-1 이름 JSON만. 설정 > 저장공간 > 백업. 불러온 뒤 `BrowseActions.settingsRestored()` 후 액티비티 재생성. **플레이어가 할 일**: `settingsRestored`에서 설정을 다시 읽기(모델 다시 만들기), 가사 폴더 이름이 바뀌면 `LYRICS_DIR`도.
- 테스트: 브라우즈 39 + 스크로블 5 + 백업 4 = 48개 통과. 그림 `n9_recap`, `n9_recap_local`, `n9_lyrics_settings`, `n9_scrobble`, `n9_storage`. (Robolectric에서 비동기 로딩은 첫 페이지만 제때 끝나서 리캡을 맨 먼저 찍음.)
- 아직: 하단바 "컨트롤 올리기" 슬라이더(셸 쪽), 피드백·자가 점검 페이지.

### N8 b19 피드백 → 옛 코드 그대로 옮기기 (0.0.2)
- 방식(사용자 12-05 13:45): 스펙 글이 아니라 `app/`의 옛 코드 값·그림을 그대로 옮김. 빌드 전 같은 커버로 옛 0.20.0(`ScreenChangeTest.nextReferenceShots`, ref_*)과 Next(`ui/NextRefShotTest`, next_*)를 기기·상태별로 나란히 비교(비교 시트 `/mnt/project-files/next/compare/b20/`). 옛 그림 위치는 `ref_layout.tsv`(테스트 자원)로 `ClassicTest`가 1.5dp 안에서 확인.
- 미러·배경: `look/Mirror.kt`, `look/Stage.kt` = NowPlaying 미러/배경 코드 한 줄씩. 폰 가사 배경 = 옛 pourCover(커버 자리 그림을 흐리게 깔기), 폰 대기열 = 옛 drawSheetWash(흐린 커버 0.85 + 검정 0.28).
- 배치: `layout/Classic.kt` = 옛 computeSlots 쉬는 자리(창 종류 규칙도 옛 것: 분할은 W≥840 && H<1.3W && 접힌 세로 아님, 폴드 울트라 펼침 세로 = v4 한 칸). 플래토 줄 = 옛 카드 값(`PlateauRows.classic`). 사용자 계획 변경은 유지: 와이드 폴드 바깥 세로 커버 축소, 바깥 가로 4:6, 분할 5:5 / 태블릿 1/3.
- 하단 바 = 옛 Dock(탭 71, 뮤직바 71, 접힌 버튼 48, 340ms 접기, 태블릿 줄은 왼쪽 절반 탭 + 오른쪽 절반 뮤직바). 지금 재생 띠 = 옛 actionPill/wideStrip(`ui/Strip.kt`).
- 가사 화면: 옛 칩(30dp, ☰ · 지금 시작 · Aa · Sing, 오른쪽 끝), 머리말 = 옛 artSmall(64dp, 28 안쪽), 제목 0.75배. 두 칸 화면 가사 = 옛 값(와이드: 커버 왼쪽 위 + 카드 통째 + 오른쪽 가사, 사용자 항목 8).
- 대기열: 폰은 띠가 커져 어두운 시트, 옛 loadQueue 목록(셔플·반복 토글, 계속 재생, 곡 줄). 두 칸 화면(와이드·폰 가로·폴드 울트라 펼침 세로)은 가사처럼 오른쪽 칸에. 폴드 울트라 펼침 세로 가사·대기열 = 옛 layoutWide 3단(왼쪽 절반 위 커버, 212dp 카드·띠, 오른쪽 가사/대기열; `Classic.Form.STAGE`).
- 항목 1: Client ID가 없으면 "Spotify 연결"이 계정 설정을 엶(앱 종료 안 함). 항목 6: 핸들을 최소 너비 너머로 끌면 플레이어 닫힘 → 둘러보기 전체 + 뮤직바(`SplitShare.atMin`, LayoutTest.handleDragPastMinimumCloses).
- 상태 확인: 다른 기기 재생 중 `/me/player`는 지금 곡이 끝난 직후(+1.5초)에만, 최대 90초 간격, 앱 안 재생 중엔 0(`SpotifyPlayback.pollMs`).
- 옛 앱과 아직 다른 것: 대기열의 ∞(자동 재생, Next에 설정 없음)와 "현재 앨범으로 이동" 알약, 가사 줄 바꿈 폭이 조금 넓음, 옛 비교 그림의 시트는 Robolectric 비블러 대체라 실기기보다 어두움.
- 테스트 변경: 스펙 기준 LayoutTest/PlateauRowsTest 단언을 옛 앱 값으로 바꿈(옛 앱은 v4·두 칸 가사에서 카드가 커버에 겹침, 폰 가로 커버 왼쪽 끝, 미리보기 간격은 카드 위), MirrorSheet 테스트 → MirrorTest, rowsFillThePlateauBoxEverywhere는 대기열이 시트일 때만(lay.raise) 플래토가 작아지는 것 반영. 전체 204개 통과.


### N8 b25 → 동작 재검토 (0.0.3)

- b25 실기기 실패: 하단바가 화면 전체 터치를 가로챔, 폴드 울트라 스플릿 안 열림(840dp 규칙 잘못 옮김), 재생 실패가 조용히 묻힘, 핸들(4dp 폭, 전체화면에서 x=0이라 뒤로가기 제스처 아래).
- 고침: 하단바는 자기 띠에서만 터치, 스플릿 = 옛 ScreenClass.splitPlayer, 하단바 줄/접힘은 창 너비로(옛 Dock), 재생 실패 이유 토스트(기기 없음/코드/재생기 오류), 재생할 때마다 앱 안 재생기 깨움(옛 Player.play), streaming 권한 없으면 한 번 알림, 핸들 = 옛 SplitHandle(24dp, 전체화면 14dp에 대기, 제스처 제외 200dp, 누르면 커짐), 플레이어·핸들 휙 밀기 속도를 손가락 이동으로 계산(전에는 0이라 휙 내려도 안 닫힘).
- 검사: ui/BehaviourTest (태스크 behaviourDebugUnitTest, testDebugUnitTest 뒤 자기 JVM에서) — 폰·폴드 울트라·와이드 폴드·탭 S10+ 창마다 실제 터치로 217개 동작, 접기/펴기·회전 포함. 결과 docs/NEXT_BEHAVIOUR.md, 화면 build/outputs/behaviour/*_frames.png.
- Robolectric 메모: Compose는 JVM에서 처음 연 액티비티의 프레임 시계만 돌림 → 동작 검사는 한 테스트에서 모든 기기를 돌리고 별도 JVM 태스크로. 창 크기 바꾼 뒤에는 measureAndLayoutForTest로 레이아웃을 돌려야 효과(LaunchedEffect)가 실행됨. 텍스트 찾기는 RootForTest.semanticsOwner(updateSemanticsForTest 후).

### N8 b27 피드백 → 0.0.4 (b30)

- 분할 플레이어: 하단 음악 바에서 둥근 모서리로 올라오며 손가락을 따라 열림(옛 SPLIT_RISE, 400dp/s·0.35 규칙). 검사 S9.
- 재생: 곡 재생은 옛 Player.play처럼 항상 이 폰의 앱 안 재생기로, 6초 안에 소리가 없으면 이유 토스트(play_no_sound). 실기기 확인 필요.
- 미러: look/MirrorCanvas = 커버 + 네 면 + 네 모서리 3×3 한 장(곡마다 한 번), 거리만큼 블러·어둡게 한 번에. 화면마다 창만 잘라 씀.
- 곡 정보: ui/SongInfo = 옛 SongInfoPanel 카드 순서. 위로 밀면 곡 정보, 재생 중 줄 누르면 대기열(곡 정보가 떠 있으면 대기열로 전환). 검사 P8·I2.
- 가사 전환: layout/LyricsIn = 옛 lyricsFade(미리보기 0.3까지 14dp 올라가며 사라짐, 가사는 0.5부터 36dp 아래에서 올라옴, 520/380ms EMPHASIZED). 검사 L2(프레임마다 커버 이동량, 미리보기 잔상, 가사 겹침).
- 나우바 작은 아이콘 = Siren 로고(ic_stat_siren). ⋮ 하나가 가사·확장 내내 그대로(검사 L1).

### N8 b30 피드백 → 0.20.0 전체 비교 (0.0.5, 브랜치 `claude/project-thread-7zg12p`)

- 방법: 두 앱을 `-PsirenCiHooks=true`로 빌드해 같은 터치 스크립트(`.github/next-compare/drive.py`)로 에뮬레이터에서 나란히 구동, 화면 크기 6종(휴대폰, 폴드 울트라 커버·펼침, 와이드 폴드 커버·펼침, 탭 S10+) 세로·가로. 차이점 43개 목록(`docs/NEXT_FIX_PLAN.md`)을 모두 고친 뒤 Ally 에뮬레이터 QA를 6차까지 반복.
- 재생: 앱이 WebView 자신의 오디오 포커스 요청에 밀려 일시정지하던 것 수정(NoOwnFocusTest), 실제 APK에서 위치 증가 확인.
- 모양: 미러·배경·플래토·재생 중 줄·하단바·메뉴(GlassMenu 하나)·가사·대기열·곡 정보·제스처를 옛 코드 값으로. 6차에서 추가: 태블릿 전체화면 옆 패널(4:6, 1:1:1), 휴대폰 가로 접힌 카드(옛 FoldBar), 두 칸 화면의 커버 번짐(옛 drawLandBleed + edgeFade: 커버 너비 5%), 스플릿에서 뒤로가기 = 플레이어 닫힘, 전체화면에서 돌아올 때 끌기 전 비율, 커버를 짧게 누른 뒤 3.5% 커진 채 남던 버그.
- 결정(사용자 12-06 05:52 KST): 전체화면에서 접으면 플레이어 유지, 스플릿뷰에서 접으면 탐색 페이지 + 음악 바. 펴면 접기 전 상태.
- 계획대로 0.20.0과 다른 것: 와이드 폴드 커버 화면(커버 축소 + 옆 미러, 가로 4:6), 와이드 폴드 펼침 가로 5:5 스플릿, 태블릿 스플릿 2/3 : 1/3(핸들로 비율 조절, 끝까지 끌면 전체화면), 네 면 미러 한 장(선명한 복사 없음), 올린 미니 블록의 플래토 배경, 접힌 알약 48dp, 가로 두 칸의 오른쪽 칸이 정확히 화면 절반에서 시작, 통합 출력 메뉴.
- 옮기지 않은 것(Next에 기능 없음): 가사 공유 카드, 가사 수동 연결·편집, 출처 정보, 비트 퍼펙트 페이지.
- 검사: 동작 점검 540개(BehaviourTest), 단위 테스트 전부 통과.

### N8 b32 실기기 피드백 → 0.0.6 (브랜치 `claude/project-thread-7zg12p`)

- 방식(사용자 12-06 11:27 KST): 항목마다 원인과 변경 시안을 먼저 보고하고 답을 받은 뒤 수정. 답이 없던 항목은 시안대로.
- 고친 것: 뒤로 갈 때 홈이 번쩍임(BrowseHost가 나가는 페이지의 경로를 붙잡음, B6), 재생 중 "재생 요청 실패" 토스트(2xx 응답은 모두 성공, 기기 없음·401·403만 알림), 버즈 아이콘(옛 이름별 그림), 스플릿에서 가사 열린 채 뒤로가기는 가사부터(S11), 전체화면 대기열 버튼 줄이 ⋮ 왼쪽에서 끝남 + 가사 버튼이 대기열을 닫음(Q4·Q5), 올린 블록의 가사 한 줄은 플래토 배경 밖(R1), 설정 > 화면 > "펼쳤을 때 플레이어"(분할/전체, F6), 넓은 가사 칸(400dp 이상) 28sp(L5).
- 재생바 → 플레이어(2번, 커밋 223868fe): 여는 동작은 재생바 자리에서 플레이어 자리까지 자라는 한 개의 사각형(옛 NowPlaying.dispatchDraw 값: 모서리, 커버는 1.08p로 바의 썸네일에서, 바 글자는 0.35에서 사라짐). 스플릿에서는 플레이어가 다 올 때까지 페이지 폭을 유지하고 그 뒤 한 번만 다시 배치, 최근 타일은 400ms로 미끄러짐(AndroidX LookaheadScope/animateBounds). 폴드에서는 전체 페이지의 타일 폭 = 5:5 분할 페이지의 2열 타일 폭. 검사 P10·S12.
- 라이브러리(13·14번, 사용자 승인): 가사 줄과 움직임 = Accompanist lyrics-ui 2.0.0 / lyrics-core 0.5.1(자체 렌더러와 LyricsTimeline.filled 삭제, Compose material3가 따라 들어옴). 유리 효과 = Haze 2.2.0(`haze` + `haze-blur`; 시안에서는 1.7.x라 했으나 Maven Central 안정판이 2.2.0): 하단 탭 알약, 음악 바, 재생 중 줄, 메뉴, 곡 시트. Android 12·13에서 움직이는 면을 평면으로 그리는 규칙은 유지. 블러 입력 크기는 Haze가 주는 가장 작은 값(`HazePerformanceMode.Performance`, 한 변 0.5배): 기본값은 한 변 0.79배인데 Ally 에뮬레이터 프레임 시간(04dacc8b, phone 세로)에서 유리 면이 움직이는 전환이 0.20.0보다 느렸다(⋮ 메뉴 janky 40.8 % vs 15.3 %, 가사·대기열·곡 정보 25–28 % vs 12–15 %). 예전 직접 만든 Glass는 1/4 크기 사본을 흐렸다. 바꾼 뒤 재측정(a7eb7baf): 가사·대기열·곡 정보·홈 스크롤은 0.20.0과 같은 수준, ⋮ 메뉴만 조금 느림(p90 69 vs 53 ms).
- 가사 유실 버그(CI 41번 실행에서 폰 창 점검 5개 실패로 드러남): `LyricsStore.follow`가 맵을 읽고 쓰는 사이에 조회 스레드가 가사를 넣으면 그 가사가 지워지고, 이미 물어본 곡이라 다시 묻지 않아 계속 "찾는 중"으로 남았다. 맵 변경을 전부 원자적(`update`)으로 바꿈. 회귀 테스트 `LyricsStoreRaceTest`(고치기 전 300회 중 295회 유실).
- 라이브러리로 바꾸지 않은 것과 이유: SharedTransitionLayout(손가락을 따라가는 단일 진행값 전환에는 맞지 않아 배치 함수로 구현), HorizontalPager(커버와 미러가 한 덩어리라 페이지 단위로 못 나눔), AnchoredDraggable(시트·핸들의 문턱값이 0.20.0과 맞춰 검증된 상태라 유지), PredictiveBackHandler(새 동작이라 빌드 뒤 결정), Reorderable(두 앱 모두 대기열 순서 바꾸기가 없음: 손잡이는 그림뿐. 새 기능이라 빌드 뒤 결정).
- 가사 직접 연결(8번): 옛 LyricsPick / LyricsPin / LyricsSearch를 옮김. Aa 메뉴 > "가사 직접 연결" 시트: 싱크 가사(LRCLIB·NetEase·QQ·Kugou 후보 + Genius 페이지, 옛 점수 규칙), 번역·발음(링크 붙여넣기, 나무위키 문서 이름, 가사 붙여넣기)을 따로 고르고 서로 유지. 각각 자동으로 되돌리기, "이 곡은 가사 없음". 고른 가사는 캐시가 아닌 files/lyrics_pin에 보관. 아직 없는 것: 앱 안 브라우저에서 찾기, 유튜브 링크·가사 영상 읽기(가사 기능 묶음에서). 검사 M5, LyricsLinkTest.
- 사용자 요청으로 0.20.0과 달라진 것: 전체화면 대기열 줄이 ⋮와 같은 줄(0.20.0은 30dp 아래), 손잡이를 끝까지 끌어도 플레이어가 닫히지 않고 절반에서 멈춤(S6, b19 6번을 대체), 전체화면(V4) 커버가 카드 위에서 끝나도록 축소 + 옆 미러, 접힌 화면 플래토의 시간 줄과 버튼 간격 66 → 52dp, 스플릿도 재생바에서 자라남(0.20.0 스플릿은 시트가 올라옴), 넓은 칸 가사 28sp(0.20.0은 22sp).
- 하지 않기로 한 것(사용자 12-06 11:43 KST): 가사 화면의 작은 플래토를 올린 블록 디자인으로 통일(9번).
- 테스트 변경: Q4·S6·S9 기대값을 위 결정대로, LayoutTest 핸들·단조성 테스트(여는 동안 커버는 커지기만 하면 됨), 자체 렌더러의 채움 테스트는 라이브러리 입력 변환 테스트로, LyricsShotTest는 한 메서드로 묶어 동작 점검 태스크에서 JVM을 따로 씀(Compose가 JVM의 첫 액티비티 프레임 시계만 돌려 라이브러리의 비동기 배치가 다음 테스트에서 비어 보임).
- 검사: 동작 점검 622개(BehaviourTest), 단위 테스트 전부 통과. 실제 APK는 Ally 에뮬레이터에서 0.20.0과 비교(전환별 프레임 시간 포함).

### N8 b42 실기기 피드백 → 0.0.7 (브랜치 `claude/project-thread-7zg12p`)

- 범위(사용자 12-06 15:47 KST 선택): 피드백 수정 전부 + 앱 안 브라우저 가사 찾기 + 가사 출처 + 유튜브 가사 영상 읽기 + 자가 진단 전송. 나머지 고른 기능은 다음 빌드들. 검증은 사용자 요청(15:49 KST "일단 빌드만 빨리 올리게 검증 몇단계 빼자")으로 줄임: 자동 검사(CI)와 Ally 실제 APK 짧은 확인만 하고, 기기별 0.20.0 비교·프레임 시간·전체 스크린샷은 생략.
- 홈이 스플릿이 열릴 때 튐(1번): 페이지 폭은 플레이어가 다 설 때까지 그대로 두고, 최근 타일의 배치(4열 → 2열)·프로필·커버색 배경 폭을 `motion.open`에 맞춰 옮김(`SplitMove`, `LocalSplitMove`). 0.0.6의 "다 올라온 뒤 400ms 미끄러짐"(LookaheadScope/animateBounds)은 삭제. 검사 S12를 새 동작으로 다시 씀(수정을 끄면 실패 확인), P10은 스플릿에서 완화.
- 홈 최근·많이 들은 곡(2번): 페이지 간격 = 페이지 여백(옆 페이지가 10dp 비치던 것 없음).
- 커버 넘김 한 틱 튐(3번): 들어오는 커버를 대기열에서 매 프레임 읽던 것을 넘기기 시작할 때 고정(`CoverMoves.incoming`), 곡이 바뀐 그 프레임에 무대가 제자리(`landed`). 검사 G8(수정 전: 곡이 바뀐 뒤 한 프레임이 어두운 사각형).
- ⏭/⏮ 버튼(4번): 옛 skipByButton처럼 200ms로 커버가 밀림(되감기만 하는 ⏮, 가사·시트가 열린 때는 그대로). 검사 G9.
- 패널 여백(5번): 곡 정보·다음 재생 패널 좌우 8dp(플래토와 같음. 0.20.0은 16dp).
- 올린 블록의 가사 줄(6번): 라이브러리 줄 그대로, 캡슐 배경 없음, 플래토와 12dp(0.20.0은 3dp + 어두운 캡슐).
- 플래토 한 모양(7번): 커버 아래(가사 열림)와 오른쪽 칸의 카드가 같은 폭·같은 안쪽 여백(24dp). 태블릿은 그대로. 0.20.0은 두 모양.
- 와이드 폴드 4:3 세로(8번): 커버가 플래토 위에서 끝나게 줄이고 가운데 정렬, 옆은 미러, 플래토와 재생 중 줄은 커버 폭(사용자 12:18 KST 선택, 0.20.0은 가득 참).
- 폰 가사 화면(9·10번): 가사가 Aa 줄 아래 끝까지, 헤더 썸네일 둥글게.
- 곡 정보·다음 재생 진입(11번): 플래토·커버를 위로 = 곡 정보, 재생 중 줄을 위로 밀거나 탭 = 다음 재생만. 검사 I9·I10.
- 콜드 스타트 검은 화면(12번): 커버를 먼저 보여 주고 미러는 만들어지면 붙임. 만든 미러는 전부 디스크에 보관(cacheDir/mirrors_n1, 120장, 오래 안 쓴 것부터 삭제). ArtTest, MirrorDiskTest.
- 작사·작곡 줄(18·19번): 앱이 한국어면 词/曲/编曲/制作人·Lyrics by 등을 작사/작곡/편곡/프로듀서로. 곡 시작 때 밝게 나오던 원인: 길이 0인 줄을 라이브러리가 "지나간 줄"로 그림 → 글자의 시각만 오지 않는 때로 둠(줄의 길이 0은 유지, 초점 없음). LyricsShotTest가 3초 화면의 밝은 픽셀을 셈.
- 앱 안 브라우저 가사 찾기(13번): 옛 LyricsPick.openBrowser 그대로(전체 화면 WebView, https만, 앱 링크는 https 대체 주소만, 다른 앱으로 넘기지 않음, 브리지·파일 접근 없음). 가사 직접 연결 > "브라우저로 찾기" > "이 가사 연결". 검사 M6, LyricsBrowserTest.
- 가사 출처(14번): Aa > "가사 출처" 시트(가사·번역 출처, 직접 연결한 것, 다시 찾기, 복사). 옛 시트의 제공처별 기록("자세히 보기")은 없음: Next는 제공처별 기록을 아직 남기지 않음. 검사 M7, LyricsInfoTest.
- 자가 진단(16번): 설정 > 앱 정보 > 자가 진단. Next의 상태를 점검(기기·창, 지금 그려진 플레이어 배치와 화면 캡처, 커버·미러, 재생·출력, Spotify 로그인과 응답, 지금 곡 가사와 제공처)하고 옛 중계 서버(relay/)의 세 단계로 전송, 실행 뒤 자동 전송. next.yml이 debug-apk.yml과 같은 방식으로 중계 주소와 앱 키를 넘김. 옛 가림 규칙 그대로(토큰, 이메일, 계정 ID, 출력 기기 이름). 옮기지 않은 것: GitHub 토큰 경로, zip 공유(Next에 파일 제공자가 없음), 패널별 캡처와 회전·접기 안내. SelfTestTest.
- 유튜브 가사 영상 읽기(15번): 0.0.7에 넣지 못함(옛 코드 1,900줄 + ONNX Runtime, 클라우드에서 검증 불가). 다음 빌드.
- 커밋: 수정 1–12번은 PlayerScreen·PlayerLayout·BehaviourTest에서 겹쳐 한 커밋(c62f99e0)으로, 나머지는 기능별 커밋.
- 테스트 기대값을 요청 디자인에 맞춰 바꾼 것: LayoutTest 가사 상자(Aa 줄 끝까지), PlateauRowsTest 올린 블록(12dp)·커버 아래 카드(오른쪽 칸 카드와 같음), ClassicTest wideFoldInner(커버 맞춤), LayoutTest의 와이드 폴드 예외 삭제(이제 플래토가 커버를 가리지 않음), S12·P10.

### N8 유튜브 가사 영상 읽기 → 0.0.8 (브랜치 `claude/project-thread-7zg12p`)

- 범위(사용자 12-06 17:08 KST 선택 "0.0.7 지금, 영상 읽기는 0.0.8"): b42 피드백 15번만. ONNX Runtime은 사용자 승인(12-06 15:48 KST), 버전은 옛 앱과 같은 1.32.0.
- 옛 `LyricsVideoOcr.kt` → `lyrics/VideoOcr.kt`, `LyricsVideoWeb.kt` → `lyrics/VideoWeb.kt`로 값·규칙 그대로 옮김: 유튜브 검색에서 팬 가사 영상 고르기, 화면만 있는 480p 이하 스트림(`*.googlevideo.com`, https)을 캐시에 받아 초당 2장 읽기, PaddleOCR 감지 v3 + 한국어 인식 v5(모델 약 16MB는 처음 한 번 huggingface.co의 고정 리비전에서 받고 고정 SHA-256으로 확인, APK에는 없음), 읽은 줄을 동기 가사에 시간 차를 맞춰 올림, 발음 줄과 번역 줄 가르기. 받을 수 없는 영상은 보이지 않는 WebView(m.youtube.com만, 브리지 없음)에서 소리 없이 틀어 읽음. 읽은 줄은 cacheDir/lyrics_ocr에 보관, 못 찾은 곡은 14일 뒤 다시.
- 언제 읽나: (1) 자동: 다른 언어의 동기 가사에 한국어 줄이 없을 때, Wi-Fi에서, 기본은 충전 중에만(설정 > 가사에 스위치 둘, 옛 값 그대로 기본 켬). (2) 직접: 가사 직접 연결 > "가사 영상 읽기"(클립보드의 유튜브 링크 또는 같은 검색), 링크 붙여넣기·브라우저의 "이 가사 연결"에 유튜브 영상 주소(자막이 있으면 자막이 동기 가사, 없으면 화면을 읽음). 진행률은 연결 시트와 Aa > 가사 출처에 나옴.
- Next 쪽 연결: `LyricsStore.onFound`(가사가 나왔을 때 알림)와 `LyricsStore.amend`(보이는 가사를 원자적으로 바꾸고 디스크에도 씀), `LyricsLink.Outcome.READING`. 옛 규칙 그대로: 직접 연결한 가사와 자체 번역이 있는 가사에는 올리지 않음(`VideoOcr.takes`, 영상에서 읽은 줄 위에는 다시 읽어 올림).
- APK: ONNX Runtime 네이티브 라이브러리 때문에 커짐(테스트 빌드 약 45MB → 79MB). 기본은 arm64-v8a만, 테스트(debug) 빌드에만 x86_64 추가(같은 APK를 Ally의 x86_64 에뮬레이터에서 확인해야 함. ARM 변환기로는 옛 앱이 시작 때 죽었음, 12-05). 옛 앱처럼 압축해 넣음. 배포(release) 빌드는 arm64-v8a만.
- ONNX Runtime 1.32.0의 시작 프로바이더 제거(발견 12-06): AAR이 `ai.onnxruntime.TelemetryInitializer` ContentProvider를 매니페스트에 넣어, 앱을 켤 때마다 36MB 라이브러리를 올리고 라이브러리 자체의 사용 통계(Microsoft 1DS) 전송을 준비함. Next 매니페스트에서 `tools:node="remove"`로 빼고, 엔진을 만들 때 `OrtEnvironment.setTelemetry(false)`도 부름. 병합된 매니페스트에 프로바이더가 없는 것을 APK에서 확인. 옛 앱(0.20.0까지)은 같은 버전을 쓰면서 이 프로바이더가 그대로 들어가 있음(옛 앱 매니페스트에는 제거 줄이 없음).
- 옮기지 않은 것: 옛 자가 진단의 단계별 영상 읽기 점검(`probe`), 원어 제목으로 검색(`LyricsTitle`이 Next에 아직 없음), 좋아요 곡 미리 읽기(Pregen). 자가 진단의 가사 항목에는 마지막 읽기 기록만 넣음.
- 테스트: VideoOcrTest(옛 LyricsVideoOcrTest 15개 + 올릴 수 있는 가사 규칙), LyricsLinkTest(유튜브 주소: 자막 / 읽기 / 올릴 가사 없음), LyricsPickTest(나중에 온 줄이 화면과 디스크에). 기대값을 새 동작에 맞춰 바꾼 것: LyricsLinkTest.addresses와 검사 M6의 "연결할 수 없는 주소" 예시를 유튜브 영상에서 검색 페이지로(유튜브 영상은 이제 읽을 수 있는 주소). 실제 영상 읽기는 Robolectric에서 꺼져 있어(`off`) Ally의 실제 APK에서만 확인.
- 0.0.7 Ally 확인에서 나온 것(12-06 17:35 KST): 켠 직후 ⏭/넘기기에서 커버 자리가 회색 사각형 → 검게 몇 초. 원인: 커버 읽기와 미러 만들기가 한 스레드라 다음 곡 커버가 앞 곡들의 미러 뒤에서 기다림 → 커버는 따로 두 스레드에서 읽고 미러만 한 줄로 만듦(`TrackArtStore.quick`). MirrorDiskTest.aCoverDoesNotWaitForAnotherSongsMirror(수정을 끄면 실패 확인). 남은 것: 에뮬레이터에서 첫 화면이 0.0.6보다 늦음(약 6초 → 9~10초), 원인 미확인(Ally에 커밋별 측정 요청).

### N8 내 기기 음악 → 0.0.8 (브랜치 `claude/project-thread-7zg12p`)

- 범위(사용자 12-06 17:43 KST "ㅇㅇ 그리고 애플뮤직 보류"): 옛 `LocalMusic.java`와 `Pages.java`의 로컬 화면을 0.0.8에 넣음. Apple Music은 보류.
- 라이브러리(`local/LocalLibrary.kt`): MediaStore 한 번 조회(옛 컬럼·조건·정렬 그대로), 곡 id `local:<id>`, 디스크 표기("Disc 2", "CD1", "디스크 2", 로마 숫자)로 여러 장짜리 앨범을 하나로 묶기(설정 `merge_discs`, 기본 켬), 앨범 대표곡의 커버 하나를 앨범 전체가 씀. 권한: Android 13부터 `READ_MEDIA_AUDIO`, 그 아래 `READ_EXTERNAL_STORAGE`(maxSdk 32).
- 커버(`local/LocalArt.kt`): MediaStore 썸네일(앨범 → 대표곡 순) 또는 사용자가 고른 커버(`files/covers/`, 최대 1200px 가운데 정사각형, JPEG 92). 파일 키는 이 폴더 안의 것만 읽음. 플레이어 커버·미러(`TrackArtStore.local`)와 목록 그림(`Images.local`)이 같은 키를 씀.
- 재생(`local/LocalPlayback.kt`, `LocalVoice.kt`): MediaPlayer 한 개, 대기열·원래 순서·셔플(재생 중 곡은 그대로)·반복(끔/전체/한 곡)·곡 끝 자동 진행·자동 재생(끝나면 라이브러리 나머지 셔플)·오디오 포커스·이어폰 뽑힘·상태 저장과 복원(멈춘 채로)·수면 타이머의 "이 곡까지". 상태는 Spotify 쪽과 같은 `PlayerStore`에 씀.
- 한 길(`playback/PlayRouter.kt`, `app.play`): ⏯ ⏮ ⏭ 탐색 셔플 반복이 지금 곡의 주인(기기 / Spotify)으로 감. 기기 재생이 시작되면 Spotify는 멈추고 폴링이 기기 곡을 덮지 않음(`SpotifyPlayback.yielded`), Spotify 재생을 시작하면 기기 재생은 포커스를 놓고 멈춤. 화면 쪽의 `app.spotify.*` 직접 호출은 모두 `app.play`로 바꿈.
- 화면(`browse/LocalPages.kt`, 계정 창의 소스가 내 기기 음악일 때): 홈(인사말, 최근 추가 앨범 포스터 10장, 앨범 40, 모든 노래 30곡 칸, 아티스트 40), 보관함(로컬 리캡 · 모든 노래 · 앨범 · 아티스트 · 곡 수), 탐색(추천 트랙 5곡과 추천 앨범을 무작위로, "새로 추천"), 검색(제목·아티스트·앨범에 들어 있는 곡, 100줄까지), 앨범/아티스트/모든 노래 목록(재생 · 셔플, 정렬 칩, 앨범은 트랙 번호와 디스크 제목, 커버 변경 · 원래 커버), 권한 안내 카드, 계정 카드(곡 수 또는 권한 허용).
- 0.20.0과 다른 점: 로컬 탐색은 옛 큰 카드·격자 대신 Next의 줄 모양. 홈의 리캡 배너 없음(보관함의 로컬 리캡으로 감). 검색어 입력창은 Next에 아직 없어(0.0.7 피드백 11번) 로컬 검색도 최근 검색어로만 들어감.
- 아직 옮기지 않은 것: 로컬 곡의 좋아요와 곡 메뉴, 커버 뒷면의 앨범 곡 목록(로컬 곡은 "앨범 정보 없음"), 통합 플레이리스트, 음향 기능(크로스페이드, 갭리스, 일시정지 페이드, ReplayGain, 좌우 밸런스, 비트퍼펙트 USB).
- 테스트: LocalLibraryTest 10개(디스크 표기, 묶기, 행 읽기, 커버 키, 정렬, 검색, 권한 없으면 읽지 않음), LocalPlaybackTest 16개(가짜 재생기: 시작, 다음/이전, 곡 끝, 반복, 셔플, 포커스, Spotify로 넘김, 열 수 없는 파일, 복원, 커버 변경), 동작 검사 LM1–LM10(권한 안내, 홈, 곡 재생, 앨범 페이지 순서, 재생 버튼, 다음 곡, 정렬 칩, 보관함, 검색, Spotify로 되돌아감).
- 동작 검사 장치: `SirenApp.noSession`(Robolectric에는 묶을 미디어 서비스가 없어 이 폰 재생 때 세션을 만들지 않게 함), 검사용 라이브러리 5곡과 소리 없는 재생기.

### 인계: 0.0.7 (b44) 피드백 18개와 남은 일 (12-06 20:20 KST, 수정은 다른 스레드에서)

브랜치 `claude/project-thread-7zg12p`. 코드의 마지막 커밋은 8d7cb3c2(내 기기 음악: f659e0cc 라이브러리, 43467b38 재생, 8d7cb3c2 화면), 그 위에 이 문서 커밋. 그 상태에서 로컬 전체 실행: 단위 테스트 287개, 동작 검사 710줄, 실패 0. 이 메모를 쓴 스레드는 원인과 시안까지만 했고, 아래 18개는 **하나도 고치지 않았음**. 사용자에게 보고한 시안 그대로이며(12-06 20:00 KST 보고), 사용자가 답한 것은 3번뿐("넘길 때만", "0.20.0에서도 남"). 나머지는 "말씀 없는 항목은 시안대로 0.0.8에"라고 알렸고 반대는 없었음. 규칙: 항목마다 동작 검사나 단위 테스트를 넣고, 수정을 끄면 실패하는지 확인. 0.20.0과 달라지는 것은 배포 글에 적기.

| # | 사용자 말 | 원인 (코드 위치) | 시안 |
|---|---|---|---|
| 1 | 번역 가사는 추종 안 됨 | `ui/LyricsView.kt`: 번역을 라이브러리의 phonetic 자리(`showPhonetic = true`)에 넣어 채움 없이 그림. 0.20.0 `PlayerLineAcc.kt`도 같은 호출 | 번역 줄도 원문 줄의 진행률에 맞춰 왼쪽부터 밝아지게. 미리보기는 직접 그림, 가사 화면은 라이브러리 줄로 되는지 확인(lyrics-ui 2.0.0은 소스 jar 없음) |
| 2 | 세 줄째 줄바꿈 이상, 작아짐 | 작아짐: `LyricsView.Fitted`가 자리보다 큰 줄을 70%(`FIT_MIN`)까지 줄임. 줄바꿈: 라이브러리가 시간 조각 단위로 줄을 나눔(규칙 미확정) | 줄이지 않고 미리보기 자리를 세 줄까지 위로 늘림, 줄은 폭을 다 쓰고 넘김 |
| 3 | 곡 넘길 때 튀는 소리 (넘길 때만, 0.20.0도 같음) | `spotify/SpotifyWebDevice.switchTrack`: 110ms 페이드아웃을 시작하면서 같은 순간에 `send()`. SDK가 바로 끊으면 페이드 전에 잘림(추정, 기기에서 재지 않음). 옛 `SpotifyWeb.switchTrack`과 같은 코드 | 페이드아웃이 끝난 뒤(`Siren.faded(…, 'out')`, 시간 제한 포함) 곡을 바꿈. 넘김이 약 0.1초 늦어짐(0.20.0과 다름). 페이드 실제 시간과 단계 수를 자가 진단 보고서에 기록해 확인 |
| 4 | 상단 가사 원문만, 크게 | 올린 플래토 위 줄(`PlayerScreen`의 `pillLines` → `LyricsPreview`)이 원문 + 번역 | 번역을 빼고 그 높이만큼 원문을 키움 |
| 5 | 하단바로 축소할 때 메뉴 위치 튐 | `ui/BottomBar.kt` `Dock.geometry`: 접히는 순간 `beside`가 false가 되어 탭 중심이 `lerp(winW/2, half/2, mini)`, `mini`(재생 바 페이드 `miniShow`, 280ms)가 0에서 다시 시작 | 곡이 있으면 탭 묶음은 재생 바 페이드와 상관없이 왼쪽 자리(곡 유무만으로 정함). 태블릿 줄(`winW/4`)도 같음 |
| 6 | 이어서 재생 · 곡 정보 "중침" (폴드 울트라 두 칸) | 내 읽기: 오른쪽 패널이 중앙선을 침범. 패널 안쪽 여백이 8dp(`Layout.QUEUE_SIDE`, `SongInfo.PANEL_SIDE`, 0.0.7의 5번)라 커버의 번진 가장자리 위에 올라옴 | 두 칸에서 안쪽 16dp(0.20.0 값), 바깥쪽 8dp. 코디네이터는 "5:5가 아니라 플래토가 줄어듦"으로 읽었음: 사용자가 다르게 말하면 그쪽을 따름 |
| 7 | 전체화면 가사(미리보기)가 작음 | 미리보기는 `LyricsStyle.DEFAULT` 26sp 고정(`PlayerScreen` `previewStyle`) | 메인 디스플레이 미리보기 기본 32sp, 13번 설정으로 조절 |
| 8 | 전체화면 플래토 축소 시 새로고침, 요소 크기 바뀜 | 전체 창에 플래토 형태가 둘(`Classic.rest`의 `fit` 카드: 커버 폭 큰 카드 / 패널이 열렸을 때 커버 아래 두 칸 카드). 넘어갈 때 다시 배치됨 | 플래토 하나가 내용 크기를 유지하고 위치와 폭만 연속으로 이동(0.0.7 7번과 같은 원칙) |
| 9 | 자연스러운 에셋 이동, 앨범 커버 글로우 실종 | 이동: `SplitMove`가 홈(`Home.RecentGrid`)과 `Frame`의 아바타·배경만 따라옴. 앨범/플레이리스트/아티스트 페이지는 한 프레임에 좁은 배치. 글로우(내 읽기): 이 페이지들 배경이 검정(`BrowseHost`의 `washed`: 홈·탐색만. 0.20.0도 탐색에서 연 페이지만) | 세 페이지의 커버·제목·버튼이 분할을 따라 움직임. 어느 탭에서 열든 그 페이지 커버 색으로 배경 글로우(0.20.0과 다름) |
| 10 | 하단바 터치 시 강조 이동 | 옛 `Dock.lensX`(미끄러지는 강조)가 포팅되지 않음. 지금은 `pill.l + 5 + slotW * (selected + 0.5)`에 바로 그림 | 옛 값대로 포팅 |
| 11 | 검색 탭에 검색창 없음 | Next에 검색 입력이 없음(`SearchState.text`는 `submit`으로만 바뀜). 옛 `Dock.field`(EditText)와 `setSearchMode`(하단바가 검색창으로 바뀜) | 포팅. 로컬 검색(`LocalPages.SearchResults`)도 이 입력을 씀 |
| 12 | 가사 출처 자세히 | 0.0.7의 출처 시트(`browse/LyricsInfoSheet.kt`)에 제공처별 기록과 사이트 이름이 없음 | 제공처마다 찾은 결과와 실패 이유, 웹 페이지의 사이트 이름을 "자세히 보기"로 |
| 13 | 가사 크기 네 가지 따로 | `settings/LyricsPrefs.SCALE` 하나 | 커버 미리보기 / 커버 전체 / 메인 미리보기 / 메인 전체를 따로 저장. Aa 메뉴의 크기 조절은 보이는 화면 것만. 폴더블이 아니면 둘만 표시 |
| 14 | 전체 가사 좌우폭 (미리보기 한 줄이 전체에서 두 줄) | 가사 화면은 `LyricsLook.PAD` 28dp(펼친 화면 `FULL_IN` 34dp) + 라이브러리 자체 16dp, 미리보기는 24dp | 가사 화면도 한쪽 24dp(라이브러리 16dp 상쇄) |
| 15 | 커버 가로에서 음질 표기가 붙음 | `layout/PlateauRows.classic`: 짧은 창에서 `ctrl = seek + 82 − 30(SHORT_CARD_CUT) − 6(PHONE_SIDE)`, 버튼 윗끝이 시간·음질 줄(`seek + 22`)에 닿음 | 이 형태에서 버튼 줄 8dp 아래, 카드 8dp 높게 |
| 16 | 커버 가로에서 하단바 눌렀는데 가사 종료가 아니라 탐색으로 감 | 내 읽기: 가사가 열렸을 때 커버 아래 접힌 카드(옛 FoldBar, `PlayerLayout.plateauFold`)를 누름. 코드상 탭은 아무 동작이 없어야 함(`Plateau`의 `detectTapGestures { }`): **원인 미확정** | 먼저 동작 검사로 재현(폰 가로, 가사 열림, 접힌 카드 탭). 시안: 탭하면 가사가 닫히고 플레이어로 |
| 17 | 자가 진단에 돌리기·펴기 지시 | 옛 `SelfTest.transitions`(가로/세로, 접기/펴기는 `android.hardware.sensor.hinge_angle`이 있을 때만, 분할 화면)가 포팅되지 않음 | 포팅. 분할 화면 단계는 넣지 않음 |
| 18 | 웹 가사 우선도 티스토리, 나무위키, 블로그 | `lyrics/Fill.kt`: `WebFill`(검색 순위대로) → `NamuFill` → Bugs → YouTube → Genius | 티스토리 글 → 나무위키 → 나머지 블로그 → Bugs → YouTube → Genius (12-02 규칙을 바꿈) |

그 밖에 남은 일:

- **영상 읽기 99%**: Ally의 마지막 보고(e724dcc 훅 빌드, 12-06 18:01 KST에 세션이 `extra_usage_unavailable`로 멈춤): 붙여 넣은 유튜브 링크(https://youtu.be/jpq1jKNNPTo)를 0 → 99%까지 약 160초 읽은 뒤 결과 토스트가 없고 출처 줄이 "asked: nothing usable found"로 남음, OCR 스레드는 쉬는 상태. `lyrics/VideoOcr.kt`의 끝 처리와 `LyricsLink.readVideo`를 볼 것. 확인하지 않았음.
- **0.0.8 테스트용 빌드는 아직 전달하지 않음**. 들어 있는 것: 영상 읽기(cf617667까지), 내 기기 음악(이 커밋들). 전달할 때 적을 것: ONNX Runtime 텔레메트리 프로바이더 제거(옛 앱 0.20.0 이하에는 그대로 있음), 테스트 APK 크기 약 45 → 79MB, 포팅하지 않은 것(위 두 절), 바꾼 테스트 기대값(LyricsLinkTest.addresses, M6), 실제 APK 확인을 못 함(Ally 멈춤. 내 기기 음악은 에뮬레이터에 음악 파일을 넣고 확인해야 함: 권한 창, 재생 소리, 알림, 커버 변경).
- 0.0.7에서 나온 것으로 미확인: 콜드 스타트 첫 화면이 0.0.6보다 늦음(에뮬레이터 6초 → 9–10초, 원인 모름), Song_01 → Song_02 자동 진행 뒤 플레이어가 검게 남던 것(cf617667 전 빌드에서 관찰, 고쳐졌는지 미확인).
- 내 기기 음악에서 아직 없는 것: 위 "아직 옮기지 않은 것" + 재생 중 곡 커버를 바꾼 뒤 알림 그림 갱신 확인, 로컬 곡의 커버 넘기기에서 이전 곡 미리보기(지금은 Spotify와 같은 "앞 곡 기억" 방식).

### 0.0.8: 0.0.7 피드백 18개 수정 (12-06, Opus 스레드)

브랜치 `claude/project-thread-7zg12p`. 위 인계 표의 시안대로 18개 모두 고침. 로컬 전체 실행: 단위 테스트 297개, 동작 검사 744줄, 실패 0.

| # | 커밋 | 한 것 | 검사 |
|---|---|---|---|
| 3 | a07561d7 | 건너뛸 때 앱 안 플레이어의 페이드아웃(110ms)이 끝난 뒤(`Siren.faded('out')`, 최대 250ms) 곡을 바꿈. 자가진단 재생 항목에 마지막 페이드 8개의 실제 시간과 단계 수 | WebPlaybackTest.skipWaitsForTheFadeOut |
| 1, 2, 4, 7, 13, 14 | 885bea3f | 미리보기 번역 줄이 원문 진행을 따라 밝아짐(라이브러리는 캡션을 닦지 못해 미리보기만 직접 그림; 전체 가사 화면의 번역은 그대로 한 번에 켜짐), 단어 사이에서만 줄바꿈·축소 없음, 올린 블록은 원문 한 줄만 1.35배, 가사 크기 4개(커버 미리보기/커버 전체/메인 미리보기/메인 전체, 폴더블이 아니면 2개), 메인 미리보기 기본 32sp, 전체 가사 줄은 판에서 24dp | LyricsTimelineTest, LyricsShotTest, SettingsTest, LayoutTest, BehaviourTest M3/L5 |
| 6, 8, 15, 16 | e39b6242 | 커버 옆 패널 안쪽 16dp(바깥 8), 세로 전체 창의 플래토 한 모양(크기 그대로 자리만 이동), 폰 가로 짧은 카드 8dp 늘리고 버튼 8dp 아래, 가로 폰에서 가사 열린 채 접힌 카드 누르면 가사 닫힘 | LayoutTest 2개, ClassicTest, PlateauRowsTest, BehaviourTest P11 |
| 5, 9, 10, 11 | dc8eedd6 | 탭 자리가 곡 유무로 정해짐(플레이어를 바로 접을 때 튀지 않음), 탭 강조 캡슐이 옛 스프링으로 미끄러짐, 검색 탭에서 하단바가 검색창(옛 setSearchMode, ✕·뒤로가기로 나감, 키보드 위로 올라감, 접히지 않음), 앨범·플레이리스트·아티스트 머리가 분할을 따라 움직임(`Modifier.splitWidth`), 그 페이지들은 자기 커버 색 배경(어느 탭이든, 0.20.0과 다름) | BehaviourTest S13, B7, B8, S14, W1 |
| 18 | 7c83d5a0 | 채움 순서 티스토리 → 나무위키 → 다른 블로그·웹 → 벅스 → YouTube → Genius. 새 id `tistory`(검색은 한 번, `Found`가 나눠 씀). 0.0.7 기본 순서로 저장된 설정은 새 기본으로, 직접 바꾼 순서는 `web` 바로 앞에 티스토리 | FillTest, SettingsTest |
| 12 | 65e67f7e | `LyricsTrail`: 출처마다 이번 실행의 답(사용/찾았지만 안 씀/없음/시간 초과/최근 없어 건너뜀, 싱크 종류, 페이지 사이트). 출처 시트: 쓴 출처 + "결과 없음: …" 한 줄, "자세히 보기"에 전부와 영상 읽기 기록, 블로그 이름 표시와 페이지 열기. `Lyrics.page` 디스크에 저장 | LyricsTrailTest |
| 17 | 56ea2d9c | 자가진단 끝에 가로/세로 돌리기, 힌지 센서가 있는 기기만 접기·펴기와 그 화면에서 다시 돌리기(분할 화면 단계는 안 옮김) | SelfTestTest.turnsAlwaysFoldsOnlyOnAFoldable |
| 영상 99% | 1f14a8aa | 원인 추정(실기 미확인): 붙여 넣은 영상은 길이를 곡 길이로 잡아 곡보다 긴 영상은 오래 99%에 머묾 → 영상 자체 길이(videoDetails.lengthSeconds). 끝 메모에 이유(로그 마지막 줄). 번역이 이미 있는 가사면 읽기 전에 바로 알림(`Outcome.HAS_TRANS`) | VideoOcrTest, LyricsLinkTest |
| 내 기기 음악 | 4b22d150 | 커버 뒷면에 재생 중 곡의 앨범 곡(트랙 순), 누르면 그 곡부터 | BehaviourTest LM11 |

바꾼 테스트 기대값(의도한 변경): LayoutTest.tabletSidePanels와 BehaviourTest T1/T2(가사 줄 안쪽 26 → `BIG_PAD`), LyricsTimelineTest(한 덩어리 줄이 단어로 나뉨), SettingsTest(채움 순서), PlateauRowsTest.shortWindowClosesUp(글자 간격 ≥ 1), ClassicTest(PHONE_SIDE 카드 높이), BehaviourTest B1(검색 대신 둘째 탭), LyricsLinkTest(영상 링크 질문 한 번 더). 테스트 도구: `BEH_SPLIT=1`이면 폴드 울트라 안쪽 가로 창만 검사.

아직 없는 것(배포 글에 적기): 전체 가사 화면의 번역 줄 진행(라이브러리 한계), 내 기기 음악의 좋아요·곡 메뉴·통합 플레이리스트·음향 기능, 영상 읽기 실기 확인.

### 0.20.0 남은 기능 이식 계획 (12-06, 계획 스레드, 브랜치 `claude/project-thread-e5qy4l`)

- 계획 문서 `docs/PORT_PLAN.md`: 기능마다 옛 위치, 옛 동작과 값, Next에 넣는 자리, 테스트, 위험. 묶음 P1(안내·작은 설정) → P2(음향) → P3(소스) → P4(가사 1) → P5(가사 2) → P6(Spotify 웹 플레이어). 코드는 쓰지 않았음.
- 코드에서 확인한 것 중 목록과 다른 점: USB 비트퍼펙트는 0.20.0에서 이미 꺼져 있음(`BitPerfect.enabled()` 항상 false), "제목을 아트 아래"는 둘러보기 선반 설정(`shelf_titles_below`), 디스크 묶기는 Next에 로직이 있고 스위치만 없음, 가사 애니메이션 비교는 Next에서 비교할 상대가 없음, 옛 ♡는 앱 목록에 모았다가 보내고 Next ♡는 Spotify에 바로 보냄.
- 사용자 결정 대기: Q1 알림 상태 읽기(Play Protect), Q2 비트퍼펙트, Q3 좋아요 보내는 방식, Q4 가사 비교 화면. 답은 이 절에 이어 적음.
- Q1 답(사용자 카드 12-06 22:29 KST): 알림 상태 읽기는 넣지 않음.
- Q2 답(사용자 카드 12-06 22:39 KST): USB 비트퍼펙트는 0.20.0처럼 꺼둠(옮기지 않음).
- Q3 답(사용자 카드 12-06 22:40 KST): 좋아요는 0.20.0처럼. 코드를 다시 보니 0.20.0은 길이 둘(플래토 ♡는 Spotify에 바로·한도면 대기, ＋의 앱 좋아요와 플레이리스트 추가는 20개·1시간마다 묶음)이라 그대로 옮기는 것으로 계획에 적음.
- Q4 답(사용자 카드 12-06 22:41 KST): 가사 애니메이션 비교 화면은 옮기지 않음. 네 질문 모두 답을 받음. 남은 것: 시작 승인과 묶음 순서.
- 시작 승인(사용자 카드 12-06 22:42 KST): P1부터 순서대로. 코드는 Opus 스레드가 `docs/PORT_PLAN.md`를 받아 씀(이 브랜치 `claude/project-thread-e5qy4l`의 문서 커밋들을 작업 브랜치에 합칠 것).

### 0.0.9: P1 옮기기 (12-06, Opus 스레드 `claude/project-thread-7higg8`)

계획 `docs/PORT_PLAN.md`의 P1만. 브랜치는 e5qy4l(문서) + 7zg12p(0.0.8 @ 04e793ba) 위.

| 항목 | 커밋 | 확인 |
|---|---|---|
| Spotify Client ID 단계별 안내 (old SetupGuidePage) | b55389a9 | SetupGuideTest (ID 찾기, 붙여넣기, 다른 ID면 로그아웃) |
| 첫 실행 둘러보기 (old TourPage) | 41f1f206 | TourTest (첫 실행만, 스와이프, 끝나면 안내로) |
| 의견 보내기 페이지 (old Feedback, relay kind "feedback") | 84c32495 | FeedbackTest (relay 단계, 개인정보 지우기, 8000자) |
| 프레임 기록 (old FrameStats, 디버그 빌드) | 08ca87b5 | FrameStatsTest |
| 전체 길이 표시 (show_total) | 4e8678a1 | 단위 + 동작 테스트 통과 |
| 커버 아래 제목 (shelf_titles_below) | 707644c5 | 〃 |
| 이어폰 빼면 멈춤 / 통화 뒤 이어서 | ee335a70, b9e9c3ce | UnplugTest |
| 여러 디스크 앨범 합치기 (merge_discs) | c576f3f4 | 〃 |
| 음질 줄 무지개(차분) + 무손실 반짝임 (old PlayerBadge) | 0c1e56ce | PlateauShotTest (무지개 색 > 평범 +30, 24/96 FLAC 반짝임) |

로컬: 단위 309개, 동작 744줄, 실패 0. 실제 APK 에뮬레이터 확인은 못 함(Ally 연결 없음).

0.20.0과 다른 점:
- 둘러보기 글: Apple Music 빼고, ⋮ → Aa 메뉴, 플래토 위로 밀기 = 곡 정보, "재생 중" 줄 = 대기열(0.0.8 동작에 맞춤).
- 안내의 "한도에 걸리면 웹 플레이어로" 줄은 P6(웹 플레이어 대체) 때 넣음. 지금은 한도 설명만.
- 커버 아래 제목: Next에서 제목이 커버 위에 올라갈 수 있는 선반은 둘러보기뿐이라 거기만 바뀜.
- 통화 뒤 이어서: 기기 음악만 앱이 직접 처리. Spotify(앱 안 재생)는 0.0.8에서 앱이 오디오 포커스를 잡지 않게 바꿨으므로(재생 끊김 버그) WebView가 하는 대로 둠.
- 이어폰 빼면 멈춤: 기기 음악 + 앱 안 Spotify. 다른 기기(Connect)로 재생 중이면 건드리지 않음.
- 프레임 기록은 설정 > 디버그 묶음(자가 진단 옆), 디버그 빌드에서만 보임.
옮기지 않은 것(결정대로): 알림 상태 읽기, USB 비트퍼펙트, 가사 애니메이션 비교 화면.

### 0.0.8 b49 피드백 6개와 Spotify API 호출 줄이기: 원인과 시안 (12-06 23시대 KST, Fable 분석 스레드. 코드는 고치지 않음)

기준 코드: `claude/project-thread-7zg12p` @ 04e793ba(Next), `claude/project-thread-nxjbhz`(0.20.0). 사용자에게 보고(12-06 23:20 KST쯤)했고 "번호로 반대만, 나머지는 시안대로"라고 알림. 이 절을 쓸 때까지 반대는 없음. 사용자 결정(카드, 23:21 KST): **웹 플레이어에 먼저 묻기(포팅 P6)를 이 수정 빌드 바로 다음 빌드로 당김**(P2~P5는 한 칸씩 뒤로. `docs/PORT_PLAN.md`의 순서도 그렇게 고칠 것). 규칙은 전과 같음: 항목마다 동작 검사나 단위 테스트, 수정을 끄면 실패하는지 확인, 0.20.0과 달라지는 것은 배포 글에 적기.

#### 피드백

| # | 사용자 말 | 원인(코드 확인. 추정은 적음) | 시안 | 0.20.0 |
|---|---|---|---|---|
| 1 | 번역가사 단어추종이 미리보기에서만 작동 | 전체 가사 화면은 lyrics-ui의 `KaraokeLyricsView`가 그림. 줄 아래 캡션(번역)은 라이브러리 안쪽 `internal/rendering/PreparedLineText.kt`(2.0.0의 298~325행쯤)에서 `drawText` 한 번으로 칠하고, 밖에서 끼어들 슬롯이 없음. 2.0.1도 같음 | **권장**: 라이브러리 소스를 저장소에 넣고(Apache-2.0, 고지 유지. Maven Central에 `lyrics-ui-2.0.0-sources.jar`, `lyrics-ui-android-2.0.0-sources.jar`가 있음. 전에 "소스 jar 없음"이라 적은 것은 틀림) 캡션 그리는 그 한 곳만 줄 진행률(`LyricsAcc.progress`와 같은 값)로 왼쪽부터 밝아지게(미리보기의 `FollowingCaption`과 같은 모양: 안 부른 부분 0.4, 경계 14dp). 다른 동작은 그대로. 대안: 공개 부품(`LyricsLazyColumn`, `LyricsLineItem`, `KaraokeLineText`)으로 목록을 직접 짬. 자동 따라가기(`lyricsAutoScroll`)가 internal이라 다시 만들어야 해서 모양이 달라질 위험이 큼 | 같은 한계(`PlayerLineAcc.kt`도 같은 호출) |
| 2 | 확장 애니메이션 왜이래, 가사 아래에서 나오라고 했을텐데 (녹화: 폴드 울트라 분할 ↔ 전체, 가사 열림) | 녹화 장면: 핸들을 잡자마자 가사 줄이 사라지고 빈 판에 플래토만 움직임, 다 펼쳐진 뒤 약 0.4초 지나 가사가 다시 나타남(번역 줄 먼저). 코드: 가사가 둘임. 분할 한 열의 `LyricsPage`(`lay.lyrics`)와 전체화면 둘째 판의 `LyricsPage`(`lay.pane2`) (`ui/PlayerScreen.kt` 483~499). 확장 보간(`layout/PlayerLayout.kt` 295~303)이 앞의 것은 상자 폭을 프레임마다 바꾸며 `lyricsAlpha`를 0으로 내리고(폭이 바뀌면 라이브러리가 장면을 다시 준비해 그동안 아무것도 안 그림), 뒤의 것은 `pane2Alpha = if (e >= 1f) … else 0f`라 이동이 끝나야 나타나 새로 준비됨 | 가사는 하나. 5:5에서 분할 오른쪽 열과 전체화면 오른쪽 절반은 같은 자리이므로 같은 상자·같은 글자 크기·같은 기준선(anchor)으로 맞추고, 이동 내내 그대로 둠(다시 준비 없음, 알파 1). 커버 쪽 판이 그 밑(왼쪽)에서 나옴. §3.5 "가사는 오른쪽에 고정, 나머지가 따라옴, 흐려졌다 팅 없음". 사용자 말의 읽기("커버 쪽이 가사 밑에서 나온다")는 보고에 적었고 확인 답은 아직 없음. 검사: 이동 프레임마다 가사 첫 줄의 화면 좌표가 그대로이고 보이는지 | 가사 고정(같은 뷰) |
| 3 | 가사 크기 각각 조절, 퍼센트라 같은 100%여도 크기가 다름 | 네 개의 배율(`settings/LyricsPrefs.Size`, 80~150%)이 화면마다 다른 기준에 곱해짐: 가사 화면 26sp(`LyricsLook.SP`), 넓은 칸은 폭에 따라 22~26sp 또는 `ROOMY_SP`(`bigSp`), 미리보기는 커버 화면 26sp·메인 32sp(`MAIN_PREVIEW_SP`) | 퍼센트 대신 실제 크기(sp)로 보여 주고 정함. 화면별 기본값은 지금 보이는 크기 그대로(옮길 때 저장된 배율 × 기준을 sp로 환산). 메인 가사 화면은 폭 규칙(`bigSp`) 대신 정한 sp가 이김. Aa 메뉴도 같은 값 | 크기 하나(%) |
| 4 | (앨범 再会) 못불러옴 너무 자주 뜸 | **추정**(기기 기록 없음, 코드와는 맞음): 아래 5와 같은 429. `SpotifyApi.call`은 기다릴 시간이 2.5초를 넘으면 바로 429를 던지고, `rememberLoaded`는 저장분이 없으면 `Failed`, `DetailPage`는 "불러오지 못했어요"를 띄운 뒤 다시 시도하지 않음(키 = `item.uri`) | 아래 A1, A5, A6 | 간격 두기 + 웹 플레이어 먼저라 드묾 |
| 5 | 홈화면 다 띄우게 해놨는데 1,2,4,5,7,12만 뜸 | **추정**(위와 같음): 홈의 줄들이 `Dispatchers.IO`에서 한꺼번에 불러옴. 저장분이 없을 때 최대 33회(/me 1, 최근 재생 1 + 타일 조회 최대 8, 오늘 2, 새 음악 10, 플레이리스트 1, 많이 들은 곡 2, 좋아요 1, 아티스트 1, 아티스트 음반 2, 새 앨범 1, 좋아요 확인 3). Next의 `SpotifyApi`에는 0.20.0의 간격 두기가 없음. 보이는 줄 = 첫 묶음에 답을 받았거나(1, 2, 4) 그 답을 같이 쓰거나(5는 최근 재생, 7은 2의 /me/albums) 요청이 없는 줄(12). 빠진 줄 = 요청이 많거나(3) 뒤에 따로 요청하는 줄(6, 8, 9, 10, 11). 실패한 줄은 숨음(`ShelfRow`: `is Loaded.Failed -> return`). 당겨서 새로고침은 저장분을 전부 버려(`BrowseModel.pullRefresh` → `forget("/")`) 같은 묶음을 다시 보냄 | 아래 A1, A2, A5, A6, A7 | `Spotify.java` 238~268(동시 2개, 0.26초, 429 뒤 2분 0.7초), 당겨서 새로고침은 `/me/`·`/playlists/`만 |
| 6 | (커버 화면 가로 가사) aa, sing 버튼 삼점메뉴 가까이로 | `PlayerLayout.kt` 579: 버튼 줄 끝 = `min(칸 오른쪽 − 26 − 1, more.l + 4) + CHIP_END`, 즉 ⋮의 터치 칸 왼쪽이나 칸 안쪽 여백에서 끝남. 사용자 사진에서 Sing 오른쪽 끝과 ⋮ 점 사이 약 45dp | ⋮와 같은 줄에 서는 모든 배치에서 버튼 줄이 ⋮ 점(그림) 왼쪽 8dp에서 끝남(≡ Aa Sing 순서 그대로). ⋮의 터치 칸은 그만큼 왼쪽이 줄어듦(겹치지 않게) | "⋮의 점 바로 왼쪽에서 끝남" |

#### API 호출 줄이기 (사용자 12-06 23:09 KST "API호출 최소화 방법을 궁리해야")

지금 드는 횟수(코드에서 셈): 홈 처음 33회(한꺼번에), 홈 당겨서 새로고침 33회, 곡이 넘어갈 때 2회(`UpNext`의 /me/player/queue, `AppShell.kt` 95의 좋아요 확인), 앨범 페이지 2회(앨범, 좋아요 확인), 아티스트 페이지 약 8회, 곡 정보 처음 최대 10회. 0.20.0의 자가 진단(12-04, 0.20.15): 보낸 요청 113, 캐시 194, 429는 0.

| # | 무엇 | 지금 | 시안 | 0.20.0과 |
|---|---|---|---|---|
| A1 | 요청 간격 | 없음(`SpotifyApi.call`) | 재생 명령이 아닌 요청은 동시에 2개, 0.26초 간격, 429 뒤 2분은 0.7초(옛 `NET_SLOTS`, `paceRequest`, `elevatedPaceUntil`) | 같게 |
| A2 | 같은 목록은 주소 하나 | `/me/top/artists` limit 15(홈 아티스트, 리캡)·20(홈 새 음악, 아티스트 음반)·50(탐색, 곡 정보), `/me/top/tracks` 20·50, `/me/tracks` 20(보관함)·50, `/artists/{id}/albums` limit 3·5·10·20과 묶음별이 서로 다른 저장 키 | 목록마다 주소 하나(limit 50, 아티스트 음반은 한 주소)로 묻고 화면이 잘라 씀. 최근 재생 타일의 `/playlists/{id}?fields=…`도 페이지와 같은 주소 | 옛 앱도 일부 제각각. 더 줄임 |
| A3 | 좋아요 ✓ | 화면마다 `/me/library/contains`(40곡씩), 곡마다 1회. 저장 안 함(프로세스 동안만) | 좋아요 id 저장소(기기에 보관): 좋아요 목록을 읽을 때 배우고(`learn`), 앱에서 누르면 바로 고치고, 모르는 곡만 묻고 답은 하루 보관. 홈의 좋아요 줄은 묻지 않음(이미 좋아요) | 옛 목록의 ✓는 앱 좋아요(요청 없음), 하트는 곡마다 1회. 달라짐: 다른 기기에서 바꾼 좋아요가 최대 하루 늦음 |
| A4 | 대기열 | 곡마다 `/me/player/queue` 1회(700ms 뒤) | 받아 둔 목록에 다음 곡이 5곡 이상 남아 있고 셔플·반복·재생 장소가 그대로면 다시 묻지 않음. 대기열을 열 때(`shown`), 셔플·반복 변경, 대기열 추가, 남은 곡 5 미만일 때만 물음 | 옛 앱은 곡마다. **달라짐**: 다른 기기에서 바꾼 대기열은 대기열을 열 때 반영 |
| A5 | 당겨서 새로고침 | `forget("/")`: 앨범·아티스트 저장분(7일·1일)까지 버림 | 그 화면의 내 목록(`/me/…`, 자기 플레이리스트)만 버림 | 옛 `invalidateUserCache`와 같게 |
| A6 | 실패 처리 | 2.5초 넘는 대기는 바로 실패, 홈 줄은 숨고 페이지는 재시도 없음, 글은 "연결을 확인하고" | 대기 30초까지는 기다렸다가 자동으로 다시. 더 길면 "Spotify가 n분 기다리라고 함"(검색 화면의 `search_rate_limited`처럼)과 끝나면 자동 재시도, 눌러서 다시 시도. 홈 줄은 저장분이나 자리를 유지하고 대기가 끝나면 다시 | 옛 앱도 실패 글은 같음. 더 나아짐 |
| A7 | 최근 재생 타일 | 플레이리스트·아티스트마다 이름·그림 조회(최대 8회) | 이미 받은 목록(`/me/playlists`, 많이 들은·팔로우한 아티스트, 앱이 본 재생 장소 `home_seen`)에서 찾고 없을 때만 물음 | 옛 앱도 조회 |
| A8 | 곡의 앨범·아티스트 id | `Track`에 없어서 곡 정보, 커버 뒷면, 아티스트 이동이 `/tracks/{id}`를 물음(`SdkState`에는 `albumUri`, `artistUris`가 있음) | `Track`에 앨범·첫 아티스트 id를 실어 조회를 없앰(/me/player 답과 목록 항목에서도 채움) | 더 줄임 |
| A9 | 많이 들은 목록 | 6시간마다 | 24시간(Spotify 쪽도 자주 바뀌지 않음) | 6시간 |
| A10 | 기록과 예산 | Next 자가 진단에 요청 수 없음 | 오늘 보낸 요청 수(전체, 탐색), 종류별 횟수, 429 횟수, 마지막 대기 시간과 이유를 자가 진단에. 하루 탐색 예산 1500(옛 `BROWSE_BUDGET`: 넘으면 탐색 GET은 보내지 않고 저장분 사용, 재생·대기열·기기 목록은 계속) | 같게 |

A1~A10은 이번 수정 빌드에, 웹 플레이어 먼저 묻기(P6: 옛 `SpotifyOpen.kt`, `SpotifyOpenMap.kt`, `Spotify.callCached`의 순서 = 웹 플레이어 → 개발자 API → 저장분)는 그다음 빌드에(사용자 카드). Spotify 문서(12-06 23:25 KST, 클라우드에서는 막혀 있어 사용자 PC의 내장 브라우저로 읽음. https://developer.spotify.com/documentation/web-api/concepts/rate-limits , https://developer.spotify.com/documentation/web-api/tutorials/february-2026-migration-guide ): 한도는 "30초 구간에 보낸 요청 수" 기준이고 숫자는 없음, 개발 모드는 이와 별도로 할당량 제한도 있음, 429에는 보통 Retry-After, 개발자 대시보드의 앱 화면에 요청량 그래프가 있음, 권장은 지연 로딩과 플레이리스트 `snapshot_id`. 2026년 2월 개발 모드 변경: 여러 개 한 번에 받기(`GET /tracks`, `/albums`, `/artists` …) 없어짐(하나씩만), `GET /artists/{id}/top-tracks`·`/browse/new-releases`·`/browse/categories` 없어짐, `GET /playlists/{id}/items`는 **내가 만들었거나 같이 편집하는 플레이리스트만**(남의 플레이리스트는 정보만 오고 곡 목록 없음), 검색 limit 최대 10, `/me`에서 `product`·`country` 빠짐, 앨범 `popularity`·`label`, 아티스트 `followers`·`popularity` 빠짐. 여기서 나온 추가 시안:

| # | 무엇 | 지금 | 시안 |
|---|---|---|---|
| A11 | 없어진 주소에 계속 묻기 | 아티스트 페이지가 매번 `/artists/{id}/top-tracks`를 묻고(`browse/Artist.kt` 60), 남의 플레이리스트는 `/playlists/{id}` → `/items` → `/tracks` 세 번 묻고 실패("불러오지 못했어요"의 또 다른 원인. 0.20.0은 웹 플레이어 `fetchPlaylist`가 답함) | 403·404로 거절된 주소 종류는 7일 기억하고 묻지 않음. 남의 플레이리스트 곡과 아티스트 인기곡은 P6(웹 플레이어)에서 채움. 그 전까지 남의 플레이리스트 페이지는 "이 플레이리스트의 곡은 아직 볼 수 없음"으로 표시 |
| A12 | 내 플레이리스트 다시 받기 | `/playlists/{id}`는 30분마다 다시 | `/me/playlists` 답의 `snapshot_id`가 저장분과 같으면 다시 받지 않음 |

4·5번이 정말 429인지는 A10이 들어간 빌드의 자가 진단이나 그 전에 사용자가 보내는 자가 진단으로 확인.

### 0.0.10: 0.0.8 b49 피드백 6개 + API 호출 줄이기 (12-07, Opus 스레드 `claude/project-thread-7higg8`)

위 Fable 분석의 시안 그대로. 사용자 "ㅇㅇ"(코디네이터 전달). 0.0.9 체크 4번(하단바 전체 길이)과 0.0.9 에뮬레이터 QA의 기기 음악 곡 끝 멈춤도 같이.

| 항목 | 커밋 | 확인 |
|---|---|---|
| A1 A6 A10 A11: 간격(동시 2, 260/700ms), 짧은 대기는 기다림, 하루 예산, 거절된 경로 일주일, 자가 진단에 횟수 | 094de7a8 | ApiDietTest |
| A2 A3 A5 A7 A9 A12: 목록 주소 하나, 많이 들은 곡 하루, snapshot_id, 새로고침은 내 목록만, 최근 타일은 있는 목록에서, 좋아요 표시 하루 보관 | 4ab4c32e | BrowseDataTest 6개 |
| A4: 다음 곡 목록은 모자라거나 순서가 바뀌거나 추가했을 때만 | b0eaee77 | UpNextTest |
| A6 A8 A11 + 4·5: 기다릴 시간 안내, 다시 시도 버튼, 남의 플레이리스트 이유, 곡에 앨범·아티스트 id | 13a354b6 | ApiDietTest, BrowseDataTest |
| 0.0.9 체크 4: 하단바 시간도 전체 길이 스위치 따름 | 5fb652ce | LooksTest |
| 6: 가로 가사 Aa·Sing이 ⋮ 점 왼쪽 8dp에서 끝남 | d49e4d6f | BehaviourTest L4 (기대값 바뀜) |
| 3: 가사 크기 sp (저장된 % 옮김) | f068dc04 | LyricsSizeTest, SettingsTest·BehaviourTest M3 (기대값 sp로) |
| 1: 전체 가사 번역 줄도 단어 따라 밝아짐 (lyrics-ui 소스를 next/vendor/lyrics-ui에, Apache-2.0) | c85daf7b | PageCaptionTest |
| 2: 가사 펼칠 때 가사 고정, 커버가 가사 아래에서 왼쪽으로 나옴 | f595612b | LayoutTest expandingWithLyricsKeepsThemStill, 기대값 바뀜 2개 |
| QA: 기기 음악 곡 끝에서 멈춤, 재생 중 파일 오류 | a282df2b | LocalPlaybackTest 4개 |

로컬: 단위 333개, 동작 줄 전부, 실패 0. 실제 APK 에뮬레이터 확인은 QA 스레드에 맡김.

바뀐 테스트 기대값(규칙이 바뀐 것): L4(칩 끝 = ⋮ 점 − 8dp), M3·SettingsTest(크기 sp), BrowseDataTest Retry-After 30 → 60(30초는 이제 기다림), LayoutTest expandWithLyricsFadesInPlace·movementIsMonotonic(12-03 "커버가 제자리에서 나타남" → 가사 아래에서 나옴).

0.20.0과 다른 점: A3 좋아요 표시는 최대 하루 늦게 맞춰질 수 있음(다른 기기에서 누른 것). A4 다른 기기에서 바꾼 대기열은 대기열을 열 때 보임.
확인 안 된 것: 2번의 읽기(커버가 가사 밑에서 나온다), 4·5번이 몰린 429였다는 것.
기기 음악 곡 끝 멈춤: 원인은 못 봄(완료 신호가 안 옴). 1초마다 보고, 끝에서 멈췄거나 3번 그대로면 다음 곡으로. Last Train 뒤 다른 앨범 곡으로 간 것은 0.20.0과 같은 "자동 재생"(라이브러리를 섞어 이어 감).
다음: 0.0.11 = h2kejq(P6 + Apple Music) + z7fvaa(P2 음향, Voice 인터페이스 바뀜) 병합 → QA 스레드 스모크 → 전달.

### P3: 좋아요 + 공용 플레이리스트 + Spotify로 보내기 (12-07, Opus 스레드 `claude/project-thread-4eawoi`)

계획 `docs/PORT_PLAN.md`의 P3. 브랜치는 7higg8(0.0.10 @ 76882cf7) 위. APK는 만들지 않음(합칠 때 한 번에).
좋아요는 사용자 답(Q3, 12-06 "0.20.0처럼 모아서")대로 0.20.0의 두 길을 그대로: 플래토 ♡ = Spotify에 바로(한도에 걸리면 보관했다 나중에),
＋ = 앱 좋아요(어느 소스든) + 앱 플레이리스트 추가, SpotifySync가 모아서 보냄(20개 또는 1시간).

| 항목 | 커밋 | 확인 |
|---|---|---|
| 공용 플레이리스트 저장 (old UnifiedPlaylist: `files/unified_playlists_v1.json`, 앱 좋아요 `upl_liked`, 같은 곡 판정) + 문자열 35개 ×3 | f79e79a9 | UnifiedMatchTest (old 그대로) |
| 섞어 재생 (old mixed queue: 곡마다 제 소스로, 파일 없으면 Spotify에서, 로그아웃이면 기기에서) | 765cd507 | MixedQueueTest 10개 |
| 플래토 ♡ 대기열 (old queueLike, prefs `pending_likes`, 기다림 + 2초 뒤 보냄) | e2ab3a3d | LikeQueueTest 6개 |
| Spotify로 보내기 (old SpotifySync: 좋아요 40개/요청, 플리 100개/요청, 처음 한 번 예전 것까지, 앱 플리 → 같은 이름 비공개 Spotify 플리) | d8fce8a5 | SpotifySyncTest (old 경우 + 지운 앱 플리, 두 소스 앱 좋아요) |
| ＋ 시트, 공용 플레이리스트 탭·목록·상세, 곡 메뉴(기기 곡·Spotify 곡), 앨범/플리 ⋯ "모두 추가", 목록 ✓, 설정 > Spotify로 보내기 | 6204d4d2 | 동작 점검 ＋ 줄 갱신, SettingsTest 갱신 |

로컬: 단위 363개, 동작 744줄, 실패 0. 실제 APK 에뮬레이터 확인은 못 함.

바꾼 테스트 기대값 (기능이 바뀌어서):
- `SettingsTest`: "공용 플레이리스트 탭은 아직 없음" → 이제 있음(`shared`가 추가 가능, `Tab.SHARED`).
- `BehaviourTest` M4: "＋ 누르면 Spotify 좋아요 + Spotify 플리 시트" → "＋ 누르면 앱 좋아요 + 공용 시트(＋ 새 공용 플레이리스트)". 테스트용 모델에 앱의 공용 플레이리스트를 이어 줌.

0.20.0과 다른 점:
- 추가 창이 하나: 0.20.0은 시트(앱 플리) 다음 대화상자(Spotify 플리)였는데, Next는 시트 하나에 좋아요 취소 / ＋ 새로 / 앱 플리(곡 수) / 내 Spotify 플리를 차례로.
- 목록의 ✓ = Spotify 좋아요 ∪ 앱 좋아요(0.20.0 목록은 앱 좋아요만). Spotify 좋아요는 0.0.10의 저장된 목록(A3)이라 요청이 늘지 않음.
- Spotify 곡 끝 판정: old 규칙(1.5초 뒤, 재생을 본 다음 0에서 멈춤 또는 끝 1.5초 안 멈춤)에 더해, 반복이 켜져 있어 같은 곡이 처음으로 돌아가거나 Spotify 자동재생이 다른 곡으로 넘어가도 끝으로 봄. 한 곡 반복이면 Spotify 쪽 반복에 맡김.
- 보내기 시점: 0.20.0의 onResume/onPause 대신 onStart/onStop(앱을 열고 닫을 때).
- 앨범·플리 페이지의 "공용 플레이리스트에 모두 추가"는 셔플 옆 ⋯ 안에 둠(0.20.0 위치에 해당하는 메뉴가 Next 페이지에 없음).

[실기] 확인할 것:
- 섞인 공용 플레이리스트에서 Spotify 곡 → 기기 곡 → Spotify 곡이 저절로 넘어가는지(반복 끔 / 전체 반복 / 한 곡 반복).
- 한도에 걸린 동안 ♡: 채워진 채로 있고 "나중에 보낼게요" 안내, 풀린 뒤 Spotify에 들어가는지.
- ＋ 20번(또는 1시간 뒤 앱 열기) 뒤 Spotify 좋아요·플리에 들어가는지, 설정 > 지금 보내기.

### P2 음향 옮기기 (12-07 KST, 스레드 "Port sound features to Next", 브랜치 `claude/project-thread-z7fvaa`)

계획 `docs/PORT_PLAN.md` 5절 P2. 7higg8(0.0.10 @ 76882cf7) 위로 다시 올림. P3~P6과 동시에 진행(파일은 P2 것만).

| 항목 | 커밋 | 확인 |
|---|---|---|
| 기기 음악 소리 한 길: 좌우 밸런스(`bp_balance`) × ReplayGain(`bp_replaygain`, `bp_replaygain_mode`, 옛 ReplayGain.kt 그대로) × 수면 타이머 × 페이드. 일시정지·재생 페이드(`fade_pause`, 280 ms), 갭리스(`gapless`), 크로스페이드(`crossfade_s` 0–12초), 오디오 세션 하나 + 시스템 EQ에 알림(옛 Eq.attach) | d86dec9e | LocalSoundTest(옛 F1FeaturesTest의 ReplayGain 6개·곡선 1개 옮김 + 밸런스·키), LocalPlaybackTest 6개(갭리스 넘겨받기, 꺼짐·수면 타이머, 크로스페이드 시작·교차, 짧은 곡 1/3·건너뛰기, 부드러운 일시정지, 소리 곱하기) |
| 앱 안 Spotify: 일시정지 페이드 설정, 크로스페이드 끝 페이드(옛 SpotifyWeb endFadeTick/endFadeIn) | c789dc29 | SpotifyPlaybackTest 3개(설정 따라 280 ms, 끝 페이드 → 다음 곡 들어옴, 뒤로 탐색·끝에서 멈춤) |
| 음질 줄 BPM(옛 TrackBpm), 다른 녹음의 템포 `forVersion`(P4 빌려 온 가사용) | 24f9d646, 23a6d001 | TrackBpmTest(옛 3개 + ISRC·이름 검색·파일에 보관, 7일 재시도, 기기 곡은 네트워크 없이, forVersion) |
| 설정 > 소리: 신호 경로(소스 → 오디오 처리 → 출력 기기·형식), 시스템 EQ, 사운드 세부 조정(ReplayGain, 밸런스 20칸), 무지개 스위치. 설정 > 재생 > 듣기에 크로스페이드·갭리스·페이드·ReplayGain(곡/앨범). 음질 줄의 "더 보기"가 이 페이지로 | 89d3f6ab | AudioInfoTest(코덱 이름, 버즈 규칙, 예상 표시, 형식 줄) |

로컬(76882cf7 위로 다시 올린 뒤): 단위 363개(건너뜀 12, 실패 0), 동작 검사 4기기 744줄 실패 0. 실제 APK·실기 확인은 못 함.

0.0.10의 곡 끝 감시(a282df2b)와 합침: 감시는 넘겨받은 소리(갭리스로 이어진 곡, 크로스페이드로 들어온 곡)도 따라감. 완료 신호 없이 끝에 멈춘 곡은 미리 준비한 다음 곡을 넘겨받고 시작시킴(LocalPlaybackTest aStuckSongHandsTheGaplessNextOneOverAndStartsIt). 미리 준비한 곡이나 페이드아웃 중인 곡의 파일 오류는 그 소리만 버리고, 재생 중인 곡의 오류만 "다음 곡으로, 3번 연속이면 멈춤" 규칙을 따름. `SirenApp.tempo`(TrackBpm)를 속성으로 둬 P4가 `app.tempo.forVersion`을 부를 수 있음.

0.20.0과 다른 점:
- BPM의 ISRC는 이미 받아 둔 `/tracks/{id}` 답에서만 읽음(Spotify에 새로 묻지 않음, API 줄이기 A8). A8 뒤로 곡 정보도 `/tracks`를 묻지 않으므로 Spotify 곡은 대부분 Deezer 이름 검색으로 찾음(0.20.0은 없으면 Spotify에 물었음).
- 신호 경로의 소스 칸: 기기 곡은 파일 형식(예: "FLAC 24bit/96kHz"), 0.20.0은 비트퍼펙트가 꺼진 동안 "내 기기 음악"만 보였음. 출력 칸의 추정 코덱에 "(예상)"을 붙임(음질 줄 규칙, 0.20.0 카드에는 없었음). 다른 기기(Connect)로 재생 중이면 출력 칸은 그 기기 이름.
- 블루투스 코덱 읽기에 `BLUETOOTH_CONNECT`(근처 기기) 권한을 매니페스트에 추가. 소리 페이지의 "블루투스 코덱 보기" 줄을 누를 때만 묻고, 없으면 이름만(코덱 추정도 안 함).
- 크로스페이드 설명에서 "비트퍼펙트 출력이면 꺼짐" 문장을 뺌(비트퍼펙트를 옮기지 않음, Q2).
- 수면 타이머 "이 곡까지"를 켜면 미리 넘겨 둔 다음 곡을 버림(0.20.0은 버리지 않아, 갭리스로 다음 곡이 잠깐 시작될 수 있었음).
- 아이콘: Next에 볼륨 아이콘이 없어 "페이드" 줄은 재생 아이콘을 씀.
- 기존 LocalPlaybackTest의 `now`(지금 재생 중인 소리)는 마지막으로 연 소리였는데, 갭리스가 다음 곡을 미리 열므로 "화면에 보이는 곡의 소리"로 바꿈. 가짜 소리는 MediaPlayer처럼 끝날 때 넘겨받은 다음 곡을 스스로 시작. 기대값은 그대로.
옮기지 않은 것: USB 비트퍼펙트(Q2), 음질 줄의 "→ 블루투스 코덱" 표시(P2 목록 밖, 필요하면 따로).
[실기] 확인 항목: 크로스페이드 6초로 기기 음악 두 곡 겹침(끊김 없는지), 갭리스(라이브 앨범 이어짐), 일시정지·재생 페이드(기기 음악, 앱 안 Spotify), 밸런스 L/R, ReplayGain 태그 있는 곡, 소리 페이지 신호 경로(스피커/버즈/유선/USB), 근처 기기 권한 뒤 코덱, BPM 표시.

### P6: 웹 플레이어 대체 + Apple Music (12-07, Opus 스레드 `claude/project-thread-h2kejq`)

계획 `docs/PORT_PLAN.md`의 P6 + 사용자 "애플뮤직 웹버전 활성화"(Apple Music 보류 해제). 0.0.10 API 절약 작업(7higg8 @ 13a354b6) 위. APK는 이 스레드에서 내지 않음.

| 항목 | 커밋 | 확인 |
|---|---|---|
| 웹 플레이어가 먼저 읽기, 대기·거절 뒤 다시 웹 (old SpotifyOpen, SpotifyOpenMap, Spotify.callCached 순서) | 82370cd6 | SpotifyOpenTest 순서 테스트 5개 |
| 곡 라디오 = 웹 플레이어의 Spotify 라디오, 없으면 아티스트 라디오 (old SpotifyRadio) | d7ac4f49 | SpotifyOpenTest radio |
| 아티스트 페이지: 실제 인기곡, 비슷한 아티스트, 소개(월 청취자, 팔로워·순위, 소개글, 도시) (old overview) | db322d09 | SpotifyOpenTest overview |
| 설정 > 계정: 웹 플레이어 대체 스위치, 웹 플레이어 로그인 (안내 페이지에도) | fe761486 | 컴파일 |
| 자가 진단: 웹 플레이어 상태, 앨범 하나, 로그인한 보관함 | e54c77ef | 실기기에서 |
| 남의 플레이리스트 곡 = 웹 플레이어 (개발자 API는 안 물음, A11) | 7912d212 | SpotifyOpenTest |
| Apple Music 숨은 페이지 (old AppleMusic: 허용 목록, nonce, Widevine은 apple.com만, 로그인 창, 쿠키 옮기기), 재생을 플레이어 상태에, ♥ = 사랑 표시 | 4f509081 | AppleMusicTest |
| Apple Music 화면: 로그인 카드, 홈·보관함 줄, 목록, 검색, 계정 카드 (old ApplePages) | f45381cd | AppleMusicTest rows/routes |
| 자가 진단: Apple Music 페이지와 로그인 유지 (old SelfTest.apple) | 28188f5b | 실기기에서 |
| 테스트: 0.20.0 SpotifyOpenMapTest·WebApiGapsTest·AppleMusicTest + 새 순서·재생 테스트 | 2535f4dc, 2ca9e6ab | 26 + 19개 통과 |

0.20.0과 다른 점:
- 웹 플레이어로 다시 묻는 경우가 429뿐 아니라 403·404(개발자 모드에서 없어진 주소, 0.0.10의 "refused"/"budget")에도. 2026년 2월 개발자 모드 변경으로 남의 플레이리스트 곡, 아티스트 인기곡이 개발자 API로는 안 나오기 때문.
- 남의 플레이리스트는 개발자 API에 묻지 않고 바로 웹 플레이어로(0.0.10이 `not_own_playlist`로 비워 둔 곳).
- 아티스트 인기곡: 개요에서 받은 것이 있으면 `/artists/{id}/top-tracks`를 묻지 않음.
- 알림으로 Spotify 상태 읽기("Spotify 앱 따라가기")는 넣지 않음(Q1 답).
- 웹 플레이어와 Apple 페이지는 Robolectric·CI 빌드에서는 시작하지 않음(30초 대기, 실제 네트워크 방지).
- Apple 계정 카드: 로그인돼 있으면 누를 때 "Apple Music 로그아웃" 대화상자(옛 메뉴 한 줄 대신).
- Apple 반복 모드: 페이지가 알려 주는 MusicKit 값을 그대로 표시(옛 코드는 무시).
- Apple 재생은 0.20.0처럼 슬립 타이머 페이드 없음, 음질 줄 없음, 통합 플레이리스트에 없음.
- 이어폰을 빼면 Apple도 멈춤(설정 "이어폰을 빼면 일시정지"를 따름). 0.20.0은 Apple을 제외했음, 사용자 승인 12-07 01:16 KST.
- Apple은 탐색 탭이 없음(옛 앱도 없음): 탐색은 Spotify 탐색 그대로.

[실기기] 확인 목록:
1. Spotify 한도에 걸린 상태에서 앨범·아티스트·검색이 웹 플레이어로 열리는지, 자가 진단 "web player fallback (an album)"이 PASS인지.
2. 설정 > 계정 > 웹 플레이어 로그인 뒤 자가 진단 "web player library (signed in)"이 PASS인지, 숨은 페이지가 Connect 기기 목록에 뜨지 않는지.
3. 곡 메뉴 > 곡 라디오가 Spotify 라디오로 열리는지.
4. 아티스트 페이지에 비슷한 아티스트, 소개 카드가 나오는지.
5. Apple Music 고르기 → 로그인 → 보관함 곡이 끝까지 재생되는지(전곡 재생이 가장 큰 미지수).
6. 앱을 껐다 켜도 Apple 로그인이 유지되는지(자가 진단 "apple"이 PASS).
7. Apple 곡에서 ♥, 다음·이전, 셔플, 반복, 대기열 탭, Spotify/기기 음악으로 바꿀 때 Apple이 멈추는지.

### 0.0.11: P2 음향 + P6 웹 플레이어·Apple Music + P3 좋아요·공유 플레이리스트 합침 (12-07)

0.0.10(76882cf7) 위에 병합: P2 `claude/project-thread-z7fvaa` @ a52beaaa, P6 `claude/project-thread-h2kejq` @ 55f47a4a, P3 `claude/project-thread-4eawoi` @ 1c93e7ad. 각 항목과 확인 목록은 위의 "P2", "P6", "P3" 절.
충돌 정리: `LocalPlayback.onComplete` 순서 = 잠자기 타이머 → 갭리스 넘겨받기 → 공유 플레이리스트(ended) → 반복/다음/자동 재생(0.20.0 LocalMusic.onComplete 순서). `PlayRouter` = 공유 플레이리스트 재생 중이면 ⏭ ⏮ 셔플은 그 대기열, 아니면 기기 음악 → Apple Music → Spotify. Apple Music 재생도 공유 플레이리스트를 끔. `SirenApp`: 기기 음악이 소리를 내면 Spotify와 Apple 둘 다 놓음; 다음 곡 목록은 공유 플레이리스트면 그 목록, 기기 음악·Apple 곡이면 각자.
로컬: 단위 + 동작 443, 실패는 BehaviourTest G9(⏭ 200ms 타이밍, 411x891 폰) 1개뿐. 같은 코드로 다시 돌리면 통과(벽시계 타이밍, P6 스레드에서도 한 번 보임) → 불안정 테스트로 봄.

### P4 + P5: 가사 도구 (12-07, Opus 스레드 "Port lyrics tools to Next", 브랜치 `claude/project-thread-0l4fh7`)

계획 `docs/PORT_PLAN.md`의 P4, P5. 브랜치는 7higg8(0.0.11 @ d8b2e4eb) 위로 다시 올림. APK는 만들지 않음(합칠 때 한 번에).

| 항목 | 커밋 | 확인 |
|---|---|---|
| 원래 글자 제목 찾기 (old LyricsTitle, `files/lyrics_titles.json`, 설정 백업 포함) | 0bbef287, 5ccc51da | LyricsTitleTest (old LyricsGeniusTest 경우) |
| 다른 버전 가사 싱크 빌려 오기 (old LyricsBorrow: 길이 차이의 절반, 10초까지 = 0.0.9 피드백 2), 느슨한 찾기, 곡마다 싱크 이동·시작 저장 (`lyr_off_`, `lyr_borrow_`) | 0ed616ad | LyricsBorrowTest |
| 가사 직접 쓰기 (old LyricsEdit) + 가사 공유 카드 (old LyricsCard + ShareProvider) | 4da25727 | LyricsEditTest 8개 |
| 번역 엔진 (old LyricsTranslate: 끔/기기/DeepL/Google/Papago, 키는 SecureVault, 번역 메모리 `files/lyrics_trans_mem.json`) | 890c0028 | MachineTranslateTest 8개 |
| yure.me를 첫 출처로, 출처 순서대로 처음 60 % 넘게 번역한 곳 채택 (사용자 12-07, 가중치 없음) | 18cf131b | FillTest 새 3개 |
| 가사 맨 위·맨 아래 출처 줄 (old drawSourceLine / drawEndSource, 누르면 출처 시트), 들여온 lyrics-ui에 header/footer 자리 | b99f54e0 | LyricsShotTest (pageAndPreview 안) |
| 나무위키 한 줄 한 행 표를 칸 모양으로 읽기 (CHAINSAW BLOOD: 지금까지 한국어 노래로 읽혀 번역 0줄) | 47cd9286 | NamuAlignTest |
| 페이지 줄을 싱크 가사에서 찾기: 두 글 전체 정렬(LCS)로, 싱크보다 긴 페이지는 싱크의 60 %를 덮으면 채택 (花占い) | fb5344df | NamuAlignTest 5개 (옛 방식이면 2개 실패) |
| 좋아요한 곡 미리 준비 (old Pregen: 가사 + 미러, JobScheduler, 진행 알림, 설정 > 저장공간, 못 찾은 곡 목록) | 361f4514 | PregenTest 5개 |

나무위키 확인 자료: QA 스레드가 두 곡 문서의 가사 표를 글자만 가려서 `/mnt/project-files/namu/`에 저장(README에 두 모양 설명). 진짜 글자로는 확인 못 함(클라우드에서 namu.wiki 막힘, CI에서는 봇 확인). CI용 확인 도구는 `NamuLiveProbe`(`SIREN_LIVE=1`일 때만) + `.github/workflows/namu-probe.yml`.

0.20.0과 다른 점:
- 느슨한 찾기 설정 줄 없음(0.20.0에도 없었음, `lyr_loose` 기본 켬).
- 출처 정보의 BPM 줄(srcBpm)은 P2 TrackBpm에 맞춰 나중에.
- "가사 여기서 시작"은 반응 시간 250 ms를 뺌(old 그대로).
- 크레딧 줄(작사/작곡)은 기계 번역하지 않음. 엔진을 바꾸면 가사 캐시를 비우고 다시 찾음.
- 출처별 진단 기록은 Next에 없음(0.0.7부터).
- yure.me 출처와 60 % 규칙, 나무위키 표 읽기, LCS 정렬은 0.20.0에 없던 새 규칙(0.20.0은 엔진이 빈 줄을 채워서 덜 보였음).
- 미리 준비: 미러가 곡마다 한 장이라 "플레이어 크기 기억"이 없음, 확장 커버 없음(12-05 결정). 미러는 `files/mirrors_liked/`(400 MB), 플레이어가 캐시 옆에서 같이 읽음.

로컬: 단위 488개, 동작 744줄, 실패 0. 실제 APK 확인은 못 함.

[실기] 확인할 것:
- 花占い, CHAINSAW BLOOD에서 번역이 모든 줄에 붙는지(번역 엔진 끄고).
- 가사 화면 맨 위·맨 아래 출처 줄, 누르면 출처 시트.
- 설정 > 저장공간 > 좋아요한 곡 미리 준비 > 지금 실행: 진행 알림, 끝난 뒤 좋아요 곡 재생 때 가사·미러가 바로 나오는지.
0.0.11에 P4 + P5 가사 도구(`claude/project-thread-0l4fh7` @ 83ef2d42)도 합침(충돌 없음). 로컬 490개, 실패는 또 G9 하나(이번엔 와이드 폴드 704x933). 같은 타이밍 검사가 기기를 바꿔 가며 가끔 실패 → 불안정 테스트로 보고, 0.0.11 뒤에 따로 봄.

### Spotify Connect: Prism 최신판에서 가져오기 계획 (12-07 01시대 KST, Fable 계획 스레드, 브랜치 `claude/project-thread-d37wuz`. 코드는 고치지 않음)

- 사용자(12-07 01:25 KST): "spotify connect 구현은 그냥 엉망이다 지금. 차라리 프리즘껄 베겨오는게 나음".
- 계획 문서 `docs/CONNECT_PLAN.md`. Prism `259c566a`(9.5 A1C5, MIT) ↔ Next `76882cf7` 비교.
- 확인한 것: Next의 Connect는 포크 시점(`2cde1c7`) Prism 로직을 옮긴 것이고, Prism이 그 뒤 넣은 수정(백그라운드 유지, 다시 연결, 죽은 기기 id 복구, 재생 재시도)은 0.20.0에도 Next에도 없음. Next에만 있는 구멍 넷: 앱 기기 재생 중에는 `/me/player`를 한 번도 안 물음, 이 폰으로 넘어온 재생을 최대 90초 모름, 전송 뒤 1.5초 확인 한 번뿐이라 이름이 되돌아감, 기기 복구가 사용자가 고르지 않은 다른 기기를 고를 수 있음(Prism도 같음. 규칙 위반이라 뺌).
- 묶음: C1~C7(Prism에서 가져옴), S1~S2(Siren 규칙대로 다르게), N1~N4(Next 구멍). 0.0.11 병합 뒤 브랜치에서 시작.
- 사용자 결정 대기: 시작 승인 + 질문 1(풀 플레이어 열림 + 다른 기기 재생일 때 확인 간격 15초 / 지금 그대로). 답은 이 절에 이어 적음.
- 답(사용자 카드 12-07 01:32 KST): "승인, 확인 간격은 그대로". 계획 승인. 다른 기기 재생 확인 간격은 지금 값 유지(15초 확인은 넣지 않음), 앱 기기 재생 중 90초 안전 확인만 추가. 코드는 Opus 스레드가 0.0.11 병합 뒤 브랜치에서 `docs/CONNECT_PLAN.md`를 받아 씀(이 브랜치의 문서 커밋 둘을 합칠 것).

### Spotify Connect 고치기: 구현 (12-07, Opus 스레드 "Build Prism-based Spotify Connect fixes", 브랜치 `claude/project-thread-5mh3zy`)

`docs/CONNECT_PLAN.md` 6절 순서대로, 항목 하나에 커밋 하나와 회귀 테스트 하나. 0.0.11(`70854d3e`) 위. APK는 만들지 않음(빌드 스레드가 합침).
Prism `259c566a`(MIT)의 Java를 Kotlin으로 옮김. 저장소 `LICENSE`의 원본 저작권 줄 유지, `DeviceNames.kt` 머리에 출처 적음.

| 항목 | 내용 | 테스트 |
|---|---|---|
| S1 | 기기 없음 복구가 다른 기기(활성·스마트폰·아무거나)를 고르던 부분 삭제. 앱 기기만, 안 되면 "재생할 기기를 찾지 못했어요" | `SpotifyPlaybackTest.connectS1NoFallbackToAnotherDevice` |
| S2 | 다른 기기(TV·PC)로 보낸 명령이 404면 복구하지 않고 "〈이름〉에 연결할 수 없어요" + 상태 다시 읽음. 앱이 스스로 보내는 반복 설정·양보 일시정지는 조용히 | `connectS2VanishedRemoteIsSaidNotMoved` |
| C2 | `not_ready` → 3.5초 뒤 다시 연결(30초에 3번), 인증 오류 → 토큰 새로 받고 2.2초 뒤 다시(2번), 네트워크 바뀌면 다시 연결, `ready`가 실패 표시 지움. 자가 진단에 횟수 | `WebPlaybackTest.connectC2ReconnectCounts`, `connectC2PageConnectsAgain` |
| C3 | 목록에 없는 앱 기기 → 새 페이지(“플레이어를 시작하는 중이에요”) → 새 id로 재생 → 또 404면 전송(play=false) 뒤 350ms 후 다시. 8초 안에 등록 안 된 페이지도 새로 만들고, 그때 기기 없이 보내지 않음. 자가 진단에 다시 만든 횟수·마지막 복구 경로 | `connectC3StaleDeviceIsMadeAgain` |
| C4 | 재생 요청 순서: 404 → 250ms 뒤 한 번 더 → 곡 목록 → 복구. 다른 거절 → 곡 목록 → 누른 곡 하나. 성공 250ms 뒤 반복 설정 다시 | `connectC4PlayRetryOrder` |
| N1 | 페이지가 빈 상태를 주면, 또는 앱 기기에 ⏯·⏭·⏮·탐색을 보냈는데 1.5초 안에 상태가 안 오면 `/me/player` 한 번 | `connectN1PlaybackTakenAwayIsNoticed` |
| N2 | 다른 기기 재생 중인데 앱 기기가 재생 상태를 보내면 `/me/player` 한 번(4초 제한 안에서) | `connectN2PlaybackHandedHereIsNoticed` |
| N3 | 전송 뒤 1.5·4·8초 확인, 고른 기기를 말할 때까지 다른 기기 답은 무시, 8초에도 아니면 실제 상태 + "〈이름〉(으)로 옮기지 못했어요". 전송 실패도 같은 문구, 복구 안 돎 | `connectN3TransferIsConfirmed` |
| C5 | 앱 기기 재생 중 + 화면에 있을 때 90초마다 `/me/player` 한 번(85초 안에 물었으면 건너뜀). 다른 기기 간격은 그대로(사용자 결정) | `connectC5SafetyCheckWhileTheInAppDevicePlays` |
| C1 | `KeepAliveWebView`: 앱 기기 재생 중이거나 재생 요청 뒤 15초 동안 창이 숨어도 "보임"으로, `onPause` 무시. 재생 요청 때 타이머 다시 켬 | `WebPlaybackTest.connectC1PageKeptAwakeWhilePlaying` |
| C7 | 같은 곡 재생 중 답의 위치가 화면 시계와 1.2초 안이면 시계 유지(확인 때마다 진행 바·가사가 튀던 것) | `connectC7PositionKeepsItsClock` |
| C6 | `spotify/DeviceNames.kt`(Prism 규칙 181개 그대로): 출력 목록·재생 중 줄·앱 기기 이름을 정식 이름으로("SM-F956N" → "Galaxy Z Fold6"/"갤럭시 Z 폴드6"). Siren 기기 이름은 안 바꿈 | `DeviceNamesTest` 2개 |
| N4 | `is_restricted` 기기는 흐리게, 누르면 "이 기기는 여기서 조작할 수 없어요". 목록이 열려 있으면 5초 뒤 한 번 더 받아 줄만 바꿈(`MenuHost.update`, 다시 열리지 않음) | `OutputsTest.connectN4RestrictedDeviceIsNotTransferredTo` |

새 문구 4개 ×3(영·한·일): `play_remote_gone`(S2), `play_starting`(C3), `play_transfer_failed`(N3), `output_restricted`(N4).

로컬(70854d3e 위로 올린 뒤): 단위 503개(건너뜀 13, 실패 0), 동작 검사 통과. 바꾼 기존 테스트 기대값 없음.

계획과 다른 점·판단:
- C3: 앱이 꺼져 창이 없으면(활동이 기기를 띄운 적 없음) 페이지를 새로 만들 수 없어 복구는 "기기 없음"으로 끝남(Prism은 창 없이 앱 컨텍스트로 만듦. Next의 `start`는 활동이 필요).
- C4: Prism처럼 404의 대체는 곡 목록까지만, "누른 곡 하나"는 404가 아닌 거절에만.
- 앱 기기를 못 쓰는 폰(스트리밍 권한 없음)이나 앱 기기가 영구 실패(계정·초기화 오류)일 때는 지금처럼 기기 없이 보냄(Spotify 답으로 "Premium 필요" 같은 이유를 보이려고; 기존 테스트 `aPlayThatGoesNowhereSaysWhy`). 이 경우 Spotify의 활성 기기에서 소리가 날 수 있음.
- N1(a) 페이지의 빈 상태가 실제로 오는지는 공식 문서에 없어 실기기 확인 항목. 안 와도 (b)와 C5가 받침.
- `AppSession`은 건드리지 않음.

[실기기] 확인(확인 전, 폴드 울트라 + PC 또는 태블릿): `docs/CONNECT_PLAN.md` 6절 8개 그대로.

### 0.0.12: 0.0.11(b55, 전달 안 함) + Spotify Connect 고치기 (12-07)

b55는 QA 스모크 중이라 사용자에게 보내지 않았고, Connect 고치기(`claude/project-thread-5mh3zy` @ 1a34d8c3, 70854d3e 위)를 빨리 감기로 합쳐 이 빌드를 테스트용으로 냄. 사용자: Connect가 들어간 빌드를 시험한 뒤 1.0.0으로. 로컬 505개, 실패는 또 G9 하나(와이드 폴드). G9는 ⏭ 뒤 128 ms 안에 요청이 나갔는지 보는데, 기기를 바꿔 가며 가끔만 실패(P6 브랜치에서도 봄) → 불안정 테스트로 봄. 원인 확인은 다음에.

### 0.0.13: 0.0.9~0.0.12 기기 피드백 고치기 (12-07, Opus 스레드 "Fix 0.0.12 feedback for 0.0.13", 브랜치 `claude/project-thread-jvzv6r`, 7higg8 @ 15196bfd 위)

원인과 계획은 Fable 분석 `/mnt/project-files/next-009-feedback/0.0.9-0.0.12-feedback-analysis.md`(12-07 09시대 KST). 항목 하나에 커밋 하나, 각각 화면 결과를 보는 회귀 테스트.

| 항목 | 고친 것 | 테스트 |
|---|---|---|
| A 전체 가사 번역 단어 따라가기 | 앱이 번역을 넣는 줄은 라이브러리의 phonetic 줄. 그 줄 캔버스에도 같은 그리기(`drawCaption`: 불리는 동안 흐린 바탕 + 불린 만큼 밝게, 밖에서는 그대로) | `LyricsShotTest.pageAndPreview`: 가사 화면 그림에서 번역 줄 앞은 밝고 끝은 흐림(옛 함수 테스트는 계산만 봐서 놓쳤음) |
| 7 싱크만 직접 연결하면 번역 사라짐 | `LyricsLink.shown`: 싱크만 고르고 번역은 자동이면, 고른 싱크 가사에 자동 번역 채우기(설정의 출처 순서 + 기계 번역)를 한 번 돌려 고른 것과 같이 보관. 번역을 직접 골랐으면 그대로. `LyricsStore.pinnedTrack`으로 읽음 | `LyricsLinkTest.syncedLyricsPickedByHandKeepTheAutomaticTranslation`(0.20.0 테스트 옮김) |
| 3 스플릿 가사 크기 = 커버 값 | `LyricsPrefs.mainSizes`: 폴드 스플릿에서는 커버 화면 크기, 전체 화면에 다 펼쳐진 뒤에만 메인 크기(펼치는 동안 가사는 가만히) | `BehaviourTest` L12: 18sp/40sp로 두고 스플릿과 전체에서 지금 줄 글자 높이를 그림으로 잼 |
| 4 "최근·많이 들은 곡" 카드 크기 | `TrackGrid.grid`: 넓은 창에서 카드 폭 = 5:5 반쪽에서의 폭, 들어가는 만큼, 남는 폭은 사이로(최근 재생 타일과 같은 규칙). 반쪽 카드가 480dp보다 넓은 태블릿은 그대로 | `TrackColumnsTest`: 823dp 창의 전체 쪽과 반쪽에서 카드 폭이 같음, 폰은 쪽 폭 |
| C 무한 재생 때 다음 곡 한 박자 늦음 | 앱 안 플레이어 페이지가 `track_window.next_tracks`도 보냄 → `SdkState.next` → `UpNext.fromPlayer`가 요청 없이 이어서 재생 맨 앞에(목록이 비었거나 첫 곡이 다를 때). 미리 만들기(지금 + 다음 2곡)가 그대로 따라옴. 다른 기기 재생·공용 플레이리스트는 그대로 | `UpNextTest.thePlayersOwnNextSongsWithoutAskingSpotify`(429 중에도 요청 0번, prebuild에 두 곡) |
| 1 흰 커버에서 미리보기 안 보임 | 사용자 선택(12-07 09:14): 밝은 커버는 어두운 글자. `PreviewInk`: 커버 아래 30 %(미리보기 자리)의 8×3 칸 평균 밝기에서 흰 글자 대비가 4.5:1 미만이면 `Art.footLight`. 그때 미리보기 원문·번역·쉼표 점이 어두운 색, 보통 그리기, 그림자 없음. 커버와 같이 정해져 같이 바뀜 | `LyricsShotTest` 흰 바탕 미리보기 그림: 원문·번역 앞이 어둡게, 번역 끝은 옅게 |
| B/D/D+ 홈 빈 카드, 목록 "불러오지 못했어요" | 당겨서 새로고침·좋아요·플레이리스트 변경이 받아 둔 답을 디스크에서 지우지 않음(다시 묻기 표시만, 못 받으면 `lastKept`로 돌아감; 로그아웃만 `erase`). 줄은 429 대기 끝날 때마다 화면에 있는 동안 계속 다시 물음(4번 제한 없앰). 홈 위에 "n분 기다리라고 했어요" 한 줄 + 웹 플레이어 로그인 안 돼 있으면 그 버튼. 보관함 목록·최근 저장·리캡·상세: 한 모양 `LoadFailed`(이유 + 다시 시도, 대기 중엔 스스로) | `BrowseDataTest.aDroppedAnswerIsStillThereWhileSpotifyAsksToWait`, `BrowseShotTest` 목록 실패 → 다시 시도 버튼 → 목록 |
| B/D 원인 추정(Pregen) | 좋아요 목록을 하루 보관, 첫 쪽의 개수·맨 위 곡이 같으면 나머지 안 읽음, 쪽 사이 1.5초, 대기 중이면 시작 안 함·도중이면 멈춤(멈춘 목록으로 좋아요 해제를 판단하지 않음) | `PregenTest.theLikedListIsNotReadWholeEveryRun` |

분석과 다른 점·판단:
- 1번 밝기 판단은 분석의 "가장 밝은 칸" 대신 아래 30 %의 평균. 밝은 점 하나 있는 어두운 커버에서 어두운 글자가 어두운 바탕에 놓이는 걸 피하려고.
- B/D: 기존 테스트 `aDropOutlivesARestart`(새로고침 뒤 `saved`는 null)는 그대로 통과. 떨어진 답은 `saved`에는 안 나오고 실패 때만 `lastKept`로 씀.
- 5(굿락 원핸드 리모컨): 코드 안 바꿈. 0.0.12의 C1(페이지 깨워 두기)로 될 수 있어 사용자 재확인 대기. 안 되면 `adb shell cmd media_session dispatch pause`로 재현, 후보는 매니페스트의 MediaButtonReceiver / MediaBrowserService 액션.
- 2, 6은 0.0.11에 들어감(기기 확인만).

[실기기] 확인할 것: 흰 커버 미리보기(어두운 글자), 전체 가사 번역 따라가기, 폴드 스플릿 가사 크기(설정 > 가사 > 커버 크기), 홈 카드 크기(스플릿 ↔ 전체), 무한 재생 다음 곡 바로 바뀜, 싱크만 직접 연결 뒤 번역 유지, 429 때 홈 안내 줄·목록 다시 시도, 굿락 리모컨.

### 0.0.14 (작업 중): b62 "무거워지고 가끔 튕김" 뒤 작은 수정 (12-07, 같은 Opus 스레드, 브랜치 `claude/project-thread-jvzv6r`, 7higg8 @ 1a888c3b 위)

원인 분석은 Fable `/mnt/project-files/next-009-feedback/0.0.13-b62-heavy-first-launch.md`. 빌드는 Canvas·아티스트 페이지 작업과 합쳐서(코디네이터 지시까지 보류, `next/VERSION`은 그때 올림).

| 항목 | 고친 것 | 테스트 |
|---|---|---|
| 1 충돌·무응답 기록 없음 | `selftest/Exits`: 시스템의 최근 종료 5건(`getHistoricalProcessExitReasons`: 사유, 시각, 설명, ANR이면 trace의 main 스레드 스택 앞 40줄) + 앱이 잡히지 않은 예외 스택을 파일에 남김(최근 3개, 기존 핸들러로 넘김). 자가 진단 "crashes and freezes" 항목(지난 24시간에 충돌·ANR 있으면 WARN), 피드백 보고에도 요약 + 충돌·ANR 상세. 주소의 쿼리는 지움, 나머지는 기존 `scrub` | `ExitsTest` (Robolectric 종료 목록 + ANR trace, 예외 3개 보관, 쿼리 지움) |
| 2 당겨서 새로고침 두 번, 회색 카드 | 끌기가 목록을 움직였으면(맨 위에서 시작 안 함) 당김으로 안 셈. 직전 새로고침 1초 안, 또는 그 목록들이 아직 불러오는 중(최대 20초)이면 당겨도 되돌아가기만. 첫 그리기는 버려진 답도 씀(`fromSaved` → `lastKept`) → 새 답이 올 때까지 직전 행 유지 | `PullTest` 4개, `BrowseDataTest.aPullKeepsTheRowsItHadAndASecondPullWaitsForTheFirst` |
| 3 작은 것 | 홈 대기 안내의 웹 플레이어 로그인 쿠키 읽기를 IO로. `saved()`가 버려진 답 파일을 매번 다시 읽지 않게 경로별 시각 기억 | (기존 테스트) |

단위 테스트 전부, 화면 동작 검사 757개 통과.

### Canvas: 커버 대신 도는 짧은 영상 (12-07, Opus 스레드 "Build Spotify Canvas", 브랜치 `claude/project-thread-i4dm4y`, 7higg8 @ 1a888c3b = 0.0.13 위)

계획은 `docs/CANVAS_PLAN.md`(6fd3107, 10절 좋아요 곡 보관 420ddb4). 새 라이브러리 없음(플랫폼 `MediaPlayer` + `TextureView`).

| 단계 | 커밋 | 한 것 | 테스트 |
|---|---|---|---|
| V1 | d49aa0eb | `SpotifyOpen.canvas`: 숨은 웹 플레이어 페이지가 pathfinder `canvas` 질의(기본 해시 + 페이지 스크립트에서 배움, 해시 틀리면 한 번 다시 배움, 429면 쉼). 답은 https + `.mp4`만 | `SpotifyOpenTest` 3개 |
| V2·V2b | ec61e7e2 | `CanvasStore`: 받는 곳 `canvaz.scdn.co`만, 리디렉트 없음, 12 MB 상한, 소리 트랙 빼고 저장, 캐시 200 MB(오래된 것부터), 없음은 7일 기억, 데이터 요금제 망에서는 Wi-Fi만 모드면 안 받음. 좋아요 곡 폴더 `filesDir/canvas_liked`(1 GB) + 기록 `filesDir/keep/canvas.json` | `CanvasStoreTest` |
| V3 | 9ec56324 | `CanvasFit`: 폭 맞춤·위 정렬, 넓은 창은 세운 9:16 가운데, 가로 5:5는 위아래 4 % 미만만 잘림 | `CanvasFitTest` |
| V4 | d4ae76e6 | `ClipPlayer`: 소리 0, 오디오 포커스 안 잡음, 반복, 첫 프레임 뒤에만 보임 | (V7 CV 검사에서 가짜 재생기로) |
| V5·V6·V8 | ed47e93e | 무대 위 영상 + 앰비언트(영상 18×h 읽기 250 ms마다, 크게 흐림, 가장자리에서 어둡게), 커버는 영상이 보이는 만큼 사라짐(한 값 clipK), 탭 = 커버 ↔ 영상(그 곡만 기억), 미리보기 글자색은 영상 한 바퀴의 평균 밝기로. PlayerScreen에서 엉켜 있어 한 커밋 | `AmbientTest`, `PreviewInk` |
| V7 | b33fc6c5 | 설정 > 재생: Canvas 끔 / Wi-Fi만(기본) / 항상, 저장 크기 + 지우기, ⋮ 메뉴 "커버 보기/영상 보기", 문자열 3개 언어 | `BehaviourTest` CV0–CV9 |
| V7b | 573af3d1 | 미리 만들기(Pregen)가 좋아요 곡 영상도 받음: 최신 곡부터, 곡 사이 0.5초, 데이터 요금제 망에서는 안 함, 1 GB 차면 멈춤, 좋아요 해제하면 지움. 미리 만들기 설정에 "좋아요 곡 Canvas 지우기" | `PregenTest.aRunKeepsTheLikedSongsCanvasClips` |

열린 질문은 계획 기본값으로: Q1 커버/영상 전환 기억 = 그 곡만, Q2 기본 = Wi-Fi만, Q4 좋아요 곡 상한 = 1 GB.

[실기기] 확인할 것(계획 R1–R9): 로그인한 웹 플레이어로 Canvas가 실제로 오는지(자가 진단 없이 화면으로), 첫 프레임 전 깜빡임 없음, 반복 끊김, 탭 전환, 곡 바뀔 때 커버·영상 같이 바뀜, 앰비언트가 영상 따라감, 밝은 영상 위 미리보기 글자, 백그라운드·절전에서 멈춤, Wi-Fi만 모드에서 모바일 데이터로 안 받음.
### 가수 페이지(애플뮤직 스타일) + 데이터로 저장 (12-07, Opus 스레드 "Build Apple Music style artist page", 브랜치 `claude/project-thread-i4dm4y`)

`docs/ARTIST_PAGE_PLAN.md` A1–A8을 구현. Q1·Q2는 계획 기본값(원 버튼 세 개, 내 가수 = 팔로우 + 좋아요 곡의 첫 가수).

- A1 `browse/ArtistArt.kt`: iTunes 검색 → 후보의 곡 제목이 Spotify 인기 곡·음반 제목과 하나 이상 같으면 채택 → 공개 가수 페이지의 `serialized-server-data`에서 `artistLogo`를 가진 객체(사진·로고·bgColor·textColor1·keyColor·motionArtistSquare1x1). 호스트는 itunes/music.apple.com, 그림은 is1–5-ssl.mzstatic.com만, https, HTML 3 MB·그림 4 MB, 리다이렉트는 music.apple.com 안에서 한 번. Spotify 제목이 없으면 채택하지 않고 "없음"으로도 치지 않음.
- A2 `keep/ArtistKeep.kt`, `keep/ArtistFetch.kt`: 가수 기록(색, 크기, 24px 미리보기, 출처) + `hero.jpg`/`logo.png`/`spot.jpg`. 내 가수는 `files/keep/`(상한 300 MB, 넘으면 오래된 쪽부터 일반으로), 그 밖은 `cache/keep_seen/` 최근 200명. Apple 찾음 30일, 없음 14일 뒤 다시.
- A3–A5 `browse/ArtistHero.kt`, `browse/Artist.kt`: 사진 `min(폭×1.15, 창 높이×0.62)`, 위 기준으로 자름, 아래 35% 녹아듦, 로고(폭 78%, 최대 420dp·높이 120dp) 또는 36sp 이름, 아래 셔플·재생(72dp)·팔로잉 원 한 줄. 예전 알약 두 개와 오른쪽 아래 재생 원은 없앰. `Look.page`(페이지 배경), 글자는 대비가 더 좋은 쪽(흰/검정)의 Siren 규칙, 강조색은 keyColor→textColor1→흰/검정 중 3:1 이상. 배경은 62%까지 같은 색, 아래로 12% 어두워짐(사진 밑 선 없음). 상태 표시줄 아이콘은 창 전체 폭일 때만 사진 윗부분 밝기를 따름. 첫 화면은 기록만으로(색 → 미리보기 → 파일 150 ms). 가수 페이지만 앨범 번짐(PageWash) 대신 자기 색.
- A6 `keep/ColourKeep.kt`: 그림 주소 → 번짐 색 3개, 최근 2000개, `files/keep/colours.json`. PageWash가 첫 구성에서 씀.
- A7 `SpotifyBrowse.pinDir/pinned/pin/unpin`: 내 가수의 페이지 답을 `files/keep/browse/`에 한 벌 더(캐시가 없거나 30일이 지나도 페이지가 뜸, 보내는 요청 수는 같음). `keep/ArtistAhead.kt`: 좋아요 곡 미리 준비 작업 끝에 이어서, 이미 저장된 목록(좋아요 목록, 팔로우 목록)만 읽어 내 가수를 정하고 가수당 1초 간격으로 기록·그림을 만듦(Spotify에 새로 묻지 않음). 설정 > 저장 공간 > 가수 페이지(미리 받기, 저장 수·용량, 지우기), 설정 > 화면 > "가수 페이지에 Apple Music 사진·로고 쓰기"(기본 켬). 문자열은 `strings_artist.xml` 3개 언어.
- A8: 움직이는 사진은 Canvas의 `ClipPlayer`에 `openUrl`(https만, 저장 안 함)을 더해 HLS 주소를 바로 재생. Canvas 설정(끔/Wi-Fi만/항상)과 온라인일 때만. 첫 그림이 나온 뒤 300 ms로 겹침.
- 자가 진단: Apple 항목 아래 `artist art:` 줄(Vaundy를 실제로 찾아 보고, 단계·상태 코드·호스트, 이 폰의 마지막 찾기 결과, 저장 용량).
- 테스트: `ArtistArtTest` 7, `ArtistKeepTest` 6, `KeepDataTest` 4, `ArtistPageTest`(따로 JVM, behaviourDebugUnitTest에서): 로고·색·강조색·버튼 위치·동작·분할 폭 가운데·기록으로 첫 화면·Apple에 다시 묻지 않음·로고 없는 밝은 가수·번짐 기록·움직이는 사진. Apple 호스트는 클라우드에서 막혀 실제 답은 확인 못 함: 예시 페이지는 계획의 자료 모양대로 만든 것. 실기기 R1–R7 필요.

### Spotify 개발자 API 호출 최소화: 계획 (12-07, Fable 분석 스레드 "Cut Spotify API calls to the minimum", 7higg8 @ 1a888c3b 기준)

계획 문서: `docs/API_MIN_PLAN.md` (남은 호출 경로 전수, 방법 B1~F3, 절감 추정과 위험, 0.20.0과의 동작 차이). 코드 변경 없음.

- 사용자 결정(카드, 12-07 11:49 KST): **1단계 + 2단계 적용** (B1~B4, C1~C14). 3단계(D: 쓰기·최근 재생을 웹으로)와 4단계(E1: 재생 제어를 웹 내부 API로)는 하지 않음.
- 알아낸 것: 쿼터는 개발자 계정 단위이고 엔드포인트 묶음별 한도(공식 문서, 수치 비공개). "웹 플레이어 먼저"는 페이지를 시작 때 안 띄우고 라이브러리·플레이리스트 쿼리 해시를 429 뒤에야 배워서 평소엔 거의 안 탐. 0.20.15 실기기 보고에서 웹 로그인 라이브러리 읽기 4개 실패, 이후 미확인.
- 횟수는 코드 기준 추정(하루 150~250회 → 25~40회). C14(하루 단위 종류별 횟수)로 실측.
- 0.20.0과 달라지는 동작: 검색은 Enter·추천어에서만(C6), 다른 앱에서 바꾼 라이브러리가 최대 6시간 늦게 보임(C4), 셔플 중 대기열은 다음 2곡 이후를 대기열을 열 때 받음(C10).
- [실기기] B3(웹 로그인 후 자가 진단의 "web player library" 줄), C7(다른 기기가 재생을 가져갔을 때 플레이어가 알아차리는지).

### Spotify 개발자 API 호출 최소화: 1+2단계 구현 (12-07, Opus 스레드 "Cut Spotify API calls (steps 1+2)", 브랜치 `claude/project-thread-v11ll8`, cjecjz @ 0b6da280 위)

`docs/API_MIN_PLAN.md`의 B1~B4, C1~C14. 항목 하나에 커밋 하나(메시지 앞 `API min Bn/Cn`). D, E1은 하지 않음.

| 항목 | 한 것 | 테스트 |
|---|---|---|
| B1 | 로그인 상태로 앱이 화면에 오면 웹 플레이어 페이지를 바로 띄우고(`WebCatalog.foreground`), 화면에 있는 동안은 10분 유휴로 내리지 않음 | (WebView라 Robolectric에서 꺼짐: 실기기) |
| B2 | 웹이 답할 수 있는 읽기는 페이지가 뜨기를 최대 8초 기다린 뒤 개발자 API(`askSoon`, `SpotifyBrowse.WEB_WAIT_MS`). 기다림 시간초과는 페이지 실패로 치지 않음. 필터 검색(`tag:`, `year:`, `genre:`)은 개발자 API 먼저(§4) | `SpotifyOpenTest.aSearchWithFiltersAsksTheApiFirst` |
| B3 | 페이지가 뜨면 `fetchPlaylist`, (웹 로그인 시) `fetchLibraryTracks`, `libraryV3` 해시를 바로 배움: 먼저 페이지 스크립트에서 `"op","query","hash"`를 읽고, 없으면 그 화면으로 보내 배움. 배우다 실패한 쿼리는 30분 동안 다시 안 배움(12-04 기기 보고의 4×32초). GET으로 가는 쿼리도 훅이 읽음. 숨은 페이지에 1280×800dp 크기를 줌(추측: 0×0이면 보관함 목록이 행을 안 부를 수 있음). `fetchPlaylist` 기본 해시 = 12-02 CI 탐침에서 본 값. 자가 진단 "web player library"에 쿼리별 상태(learned/default/failed/none) | (실기기) |
| B4 | 설정 안내(첫 실행)의 웹 플레이어 로그인을 "5. 웹 플레이어 로그인 (권장)"으로, 이유 설명 | - |
| C1 | 좋아요 ✓: 곡마다 `/contains` 대신 좋아요 목록 전체를 하루 1번(첫 쪽의 개수·맨 위 곡이 같으면 첫 쪽만) | `BrowseDataTest.likedTicksComeFromTheLikedListNotAskedPerSong`, `theLikedListIsReadOnceADayAndWholeOnlyWhenItChanged` |
| C2 | 앨범 저장(커버 뒷면)·아티스트 팔로우: 보관한 `/me/albums`, `/me/following` 목록(모든 쪽)에서 판단 (`SavedLists`) | `savedAndFollowedComeFromTheKeptLists` |
| C3 | 좋아요·저장·팔로우를 누르면 보관 목록을 고쳐 씀(빼기는 모든 쪽에서, 넣기는 첫 쪽 맨 위에 보관된 그 곡·앨범·아티스트 답으로; 답이 없으면 그 첫 쪽만 다시 물음) | `aLikePutsItselfInTheKeptLikedSongs` |
| C4 | `/me/*`, 최근 재생 30분 → 6시간 | 시간 상수 바꾼 기존 테스트 |
| C5 | 탑 목록 6개월·전체 7일, 4주 1일, `/me` 7일 | `topListsAreKeptADayOrAWeek` |
| C6 | 검색은 Enter·추천어에서만(입력 중엔 이전 결과 유지). 탐색 필터 검색 선반 7일(`tag:new`는 1일) | `filteredShelfSearchesAreKeptLonger` |
| C7 | 앱 내 재생 중 90초 `/me/player` 확인 삭제(`safetyCheck`). SDK의 빈 상태(N1 a)와 명령 뒤 무응답(N1 b)은 그대로 | `noPeriodicCheckWhileTheInAppDevicePlays` |
| C8 | 화면에 올 때 앱 내 기기가 재생 중이고 5분 안에 상태를 보냈으면 `/me/player` 생략. 기기 등록 때 15초 안의 답을 다시 씀 | `foregroundAndDeviceReadyAskOnlyWhenNeeded` |
| C9 | 앱 내 기기 재생 뒤 반복 재전송은 SDK 상태의 반복이 다를 때만(원격 기기는 그대로 250ms 뒤) | `connectC4PlayRetryOrder` 고침 |
| C10 | 셔플 꺼짐 + 재생 위치(플레이리스트·앨범)가 있으면 대기열을 보관된 목록에서 계산. Spotify 대기열은 직접 추가, 셔플 켬·위치 바뀜, 계산 불가, 대기열 화면 열 때(60초 보관)만 | `UpNextTest.theListComesFromThePlaceItPlaysFromWithoutAsking` |
| C11 | 원격 ⏭/⏮ 뒤 확인 2회 → 1회(1.5초), 답이 아직 이전 곡이면 1회 더. 기기 이동은 이미 답이 맞으면 중단 | `aRemoteSkipIsCheckedOnce` |
| C12 | 좋아요 미리 만들기는 목록을 웹 플레이어로만(`SpotifyBrowse.webOnly`); 웹이 안 되면 그 회차는 건너뜀 | `webOnlyNeverAsksTheDeveloperApi` |
| C13 | QUOTA_EXCEEDED는 요청 종류(`SpotifyApi.bucket`: 경로 첫 부분)별로 대기. 다른 종류가 대기 중일 때 또 나면 전체 대기. 짧은 429는 전과 같이 전체 | `quotaWaitIsHonouredAndKeptButPlaybackStillWorks` 고침 |
| C14 | 하루 단위 종류별 요청 수와 QUOTA 난 종류를 prefs에 보관, 자가 진단 API 줄에 표시 | `theDaysCountsByKindOutliveARestart` |

테스트: 클라우드에서 `:next:testDebugUnitTest` 전체 516개, 실패 0, 건너뜀 13(원래 건너뛰던 것). APK는 이 스레드에서 만들지 않음(서명 키는 7higg8 CI).

바꾼 기존 테스트(계획이 바꾸라고 한 동작, 약화 아님):
- `BrowseDataTest.likedTicksAreAskedOncePerSong`, `likedTicksAreKeptADayAcrossRestarts` → C1의 두 테스트로 대체(곡마다 묻는 동작이 없어짐).
- `BrowseDataTest.aLikeDropsTheKeptLikedSongs` → `aLikePutsItselfInTheKeptLikedSongs`(C3).
- `SpotifyPlaybackTest.connectC5SafetyCheckWhileTheInAppDevicePlays` → `noPeriodicCheckWhileTheInAppDevicePlays`(C7, 90초 확인 삭제).
- `SpotifyPlaybackTest.connectC4PlayRetryOrder`: 재생 250ms 뒤 반복 전송 → SDK 상태가 다를 때만(C9). 404 재시도·대체 순서 부분은 그대로.
- `SpotifyAuthApiTest.quotaWaitIsHonouredAndKeptButPlaybackStillWorks`: 한 종류 QUOTA는 그 종류만, 두 번째 종류에서 전체 대기(C13). 재생 명령이 막히지 않는 확인은 그대로.
- 시간 상수: `keptAnswerIsUsedWhileFreshAndWhenSpotifyFails`, `pullToRefreshKeepsWhatWasKeptWhileSpotifyAsksToWait`, `aPlaylistIsAskedAgainOnlyWhenItsSnapshotChanged`(31분 → `freshMs`+1분), `cacheKeepsCatalogLonger`(`/me/*` 30분 → 6시간), `topListsAreKeptADay` → `topListsAreKeptADayOrAWeek`.

0.20.0과 달라지는 동작(전달 때 알림): 검색은 Enter·추천어에서만(C6), 다른 앱에서 바꾼 보관함·재생목록이 최대 6시간 늦게(C4), 셔플 중 대기열은 다음 2곡(앱 내 재생) 이후를 대기열을 열 때 받음(C10; 원격 기기에서 셔플 중이면 대기열을 열기 전까지 비어 있을 수 있음), 다른 기기에서 누른 좋아요·저장·팔로우는 최대 하루(좋아요)·6시간(저장·팔로우) 늦게(C1, C2).

판단·계획과 다른 점:
- B3 라이브러리 해시는 클라우드에서 open.spotify.com이 막혀 확인하지 못함. 기본값은 CI 탐침에 실제로 있던 `fetchPlaylist`만 넣음. 0×0 페이지 원인은 추측.
- C10: 셔플을 켠 순간은 새 순서를 위해 한 번 물음(계획엔 없음, 켠 뒤 곡이 바뀔 때는 안 물음).
- C11: 기기 이동 확인(1.5·4·8초)은 이미 답이 맞으면 멈추고 있어서 그대로.

[실기기] 확인할 것: B3(웹 로그인 후 설정 > 자가 진단의 "web player library" 줄과 `queries:` 줄), C7(앱 내 재생 중 PC Spotify가 재생을 가져가면 플레이어가 PC로 바뀌는지), 하루 사용 뒤 자가 진단 API 줄의 "today by kind"(실측).

### 0.0.15: b63 회귀 급한 수정 (12-07, Opus 스레드 "Fix 0.0.12 feedback for 0.0.13", 7higg8 @ 3624c875 위)

분석은 Fable `/mnt/project-files/next-009-feedback/0.0.14-b63-regressions.md`. 사용자 14:40–14:53 KST "렉 시발 미러 시발", "정작 캔버스는 전혀 안뜸", "spotify 계정에 있는 좋아요랑 플리 가져오기는 해야할거아니야", "다음곡은 랜덤재생이 제일 문제지".

| 항목 | 고친 것 | 테스트 |
|---|---|---|
| 1 ⏭ 렉 + 틀린 커버 + 미러 없음 | `UpNext`: 앱 안 플레이어의 다음 곡(`SdkState.next`)을 기억해 어떤 목록이 와도 항상 머리에. C10의 플레이리스트 줄 순서 목록은 SDK 다음 곡과 첫 곡이 같을 때만 쓰고, 다르면 Spotify 대기열을 한 번 물음. 셔플 중에는 줄 순서를 쓰지 않음(그대로) | `UpNextTest.thePlayersNextSongsStayFirstOverThePlaylistsOrder`, `shuffledTheNextSongIsThePlayersNeverThePlacesOrder` |
| 2 좋아요·플레이리스트·"Your Top Songs 2026" 빈 화면 | 내 목록(`/me/tracks`, `/me/playlists`, `/me/albums`, `/me/following`, `/playlists/`)은 개발자 API 먼저(b62처럼), 웹은 429·403·404 뒤에만. 웹의 빈 목록은 답으로 안 씀·안 보관(`webHollow`, `webOnly`·`web()`도). 빈 보관 답은 대신 보여 줄 것으로도 안 씀. 업데이트 첫 실행에 `/me/`, `/playlists/` 보관 답 한 번 버림. 빈 첫 쪽의 남의 플레이리스트는 웹으로 다시, 그래도 없으면 "읽을 수 없는 플레이리스트" + 웹 플레이어 로그인 버튼. 자가 진단 웹 보관함 줄: 항목 수/total, 비면 답의 뼈대, 안 쓴 빈 웹 답 수 | `BrowseDataTest.myListsAskTheApiFirstAndAnEmptyWebListIsNoAnswer` |
| 3 Canvas 안 뜸 | `trackUnion`이나 `canvas` 칸이 없으면 "답 없음"(다시 물음), `canvas: null`만 "없음". 영상이 아닌 주소(그림 제외), 허용 안 된 호스트, 받기·소리 빼기 실패는 "없음"으로 안 적고 나중에 다시. 업데이트 첫 실행에 "없음" 기록 지움. 자가 진단 `canvas` 항목: 설정, 페이지, 웹 로그인, 기록 수, 마지막 질문 결과(상태·뼈대·호스트), 마지막으로 안 받은 이유, 한 곡 실제로 물어봄. 허용 호스트는 그대로(`canvaz.scdn.co`): 실제 답을 본 뒤 고침 | `CanvasStoreTest.onlyAPlainNoneIsWrittenDownAndNonesCanBeForgotten`, `otherHostsAreRefused`·`SpotifyOpenTest.canvasAnswerTakesAnHttpsMp4Only` 기대 바꿈(분석 3.2) |

[실기기] 셔플·셔플 끔에서 ⏭ 커버·미러가 바로 맞는 곡, 좋아요·플레이리스트·Your Top Songs 2026, 자가 진단의 `canvas` 항목과 웹 보관함 줄.

### 가사 화면 컨트롤: 가사 위에 떴다가 5초 뒤 사라짐 (12-07, Opus 스레드 "Auto-hide lyrics page controls", 브랜치 `claude/project-thread-j14qum`, 7higg8 @ 3624c875 = 0.0.14 위)

계획: `docs/LYRICS_CONTROLS_PLAN.md` (Fable, i4dm4y @ b71ee27에서 가져옴). 사용자 12-07 14:33 KST 카드 "영상처럼 띄웠다가 가사만". 12-03 "아무것도 저절로 숨지 않음" 규칙을 대신함. 가사 화면은 여전히 하나, 값 하나(`Progress.controls`).

- `ui/ControlsClock.kt`: 열 때·누를 때 보임, 마지막 손가락을 뗀 뒤 5초에 사라짐. 일시정지, 메뉴·시트(Aa, ⋮, ＋, 출력, 음향, 가사 출처 등 `menus.open`), 대기열 시트, TalkBack(터치 탐색), 가사 없음이면 그대로. 붙잡던 것이 풀리면 그때부터 5초.
- `PlayerMotion.controls` (나갈 때 300 ms, 올 때 200 ms). 가사가 완전히 닫히면 1로. 회전·접기·분할 확장/축소 때 다시 "열림"부터.
- `PlayerLayout.oneColumn`: `h = 가사 × (1 − controls) × (1 − 시트)`. 작은 플래토와 대기열·Aa·Sing 줄이 `1 − h`로 흐려지며 12dp 내려감(줄도 같이). 가사 칸은 늘 바닥까지 배치(다시 배치 안 함), 새 `lyricsFoot`까지 그림: 컨트롤이 보일 때 작은 플래토 8dp 위, 사라지면 바닥. 끝 24dp는 서서히 사라짐. 부르는 줄 자리(anchor)는 그대로. 두 칸 화면은 바뀐 것 없음(`lyricsFoot` = null).
- `PlayerScreen`: 플레이어 전체에 터치 감시(Initial, 소비 안 함: 줄 탭은 그대로 이동). 절반 넘게 사라진 플래토·버튼 줄은 터치를 받지 않고(탭은 컨트롤만 다시 부름), 다 사라지면 그리지 않음(진행 바 물결 멈춤). 5초 대기는 메인 Handler 시계(`mainLater`)로: kotlinx `delay`는 테스트의 메인 루퍼 시간 밖에서 돌았음.
- 테스트: `ControlsClockTest` 7개, `LayoutTest.lyricsControlsLeaveOnOneColumnOnly`(모든 기기, 분할 0/1: 사라지면 알파 0·바닥까지, 가사 칸·부르는 줄·view 같음, 시트·닫힌 가사·두 칸은 값 무시), 동작 검사 **L13**(계획엔 L8이지만 L8은 이미 있음): 5초 뒤 Aa·플래토 없음·가사 바닥까지, 숨은 플래토 자리 탭 → 돌아오고 ⏯ 안 눌림, 숨은 상태 줄 탭 → 이동, 일시정지 10초 → 그대로. 기존 `lyricsPagePutsTheCoverInTheHeaderAndCompactsThePlateau`의 "가사가 버튼 줄 바닥까지"는 `lyrics.b` 대신 `lyricsFoot`로 봄(같은 뜻, 칸이 바닥까지 늘어서).
- 결과: 단위 577 통과, 동작 검사 4개 기기 통과(새 실패 없음). APK는 만들지 않음(7higg8에서 코디네이터가 합침).
- 기기 확인(계획 §5) 남음: 폰·폴드 울트라 커버·와이드 폴드 커버·폴드 울트라 분할에서 5초 뒤 사라짐, 탭/스크롤/줄 탭, 일시정지, Aa·⋮·출력 메뉴 5초 넘게, 사라진 채 뒤로/아래로 끌기/머리 탭, 핸들 확장·회전·접기, 두 칸 화면은 안 숨음.

### 0.0.16: 추가 수정 + 앱 속도 + 웹 플레이어 로그인 필수 (12-07, Opus 스레드, 7higg8 @ f60677c0 위)

속도 계획: Fable `/mnt/project-files/next-009-feedback/speed-plan.md` (사용자 15:32 KST "전체적인 앱 속도 관리 필요"). 웹 로그인 필수: 사용자 15:45 KST "웹 로그인하니까 됨. 이거 필수로 하게 만들자".

| 항목 | 고친 것 | 테스트 |
|---|---|---|
| 좋아요 곡 미리 만들기가 웹 로그인 없이 안 돎 (b63 자가 진단) | `Pregen.likedPage`: 웹 플레이어가 못 읽으면 개발자 API로 | 기존 `PregenTest` |
| Spotify가 만든 플레이리스트 빈 화면 | API가 403/404면 `not_own_playlist`: "읽을 수 없는 플레이리스트" + 웹 로그인 버튼 | `BrowseDataTest.spotifysOwnRefusedPlaylistIsSaidUnreadable` |
| S0 측정 | `FrameStats`: 0.5 ms 단위 프레임 시간, p50/p95/p99, `shortLine`/`summary`(느린 프레임 구간, 오래 걸린 메인 스레드 작업 5개). `ci/Startup`: 프로세스 시작 → 첫 프레임 → 홈 첫 줄(보관 답) → 첫 새 줄, 마지막 5번 파일에. 자가 진단 `device/speed` 항목, 피드백 보고 한 줄 | 없음(기기 값) |
| S1 빠른 테스트 빌드 | 빌드 종류 `fast`(Gradle이 test로 시작하는 이름을 거부): release 설정(R8, 비디버그) + CI 디버그 키 + Siren Next 패키지. next.yml이 `assembleFast`로 APK. 프레임 기록은 계속, 메인 스레드 메시지 기록은 설정 > 디버그 토글. 자동 업데이트 확인은 release에서만(`BUILD_TYPE`) | 로컬 `assembleFast` |
| S2 시작 때 겹치는 일 | 앱이 화면에 있으면 미리 만들기는 한 곡씩(`Env.onScreen`, 화면 밖이면 작업자 4), 아티스트 준비는 3초 간격. 웹 플레이어 페이지는 화면에 온 뒤 2.5초에(그 전에 웹이 필요한 질문이 오면 바로). 스크립트 읽기는 이미 값이 없을 때만(그대로) | `PregenTest.onScreenOneSongAtATime` |
| S3 메인 스레드 파일 읽기 | `rememberLoaded`의 첫 값은 `fromMemory`(메모리만), 파일은 IO에서 한 프레임 뒤. 홈은 열릴 때 모든 줄의 보관 답을 IO에서 메모리로 | 기존 동작 검사 |
| 가사 컨트롤 숨은 상태의 탭 (Ally QA b65, 3/3) | 숨은 상태의 탭은 컨트롤만 부르고 줄 이동 안 함(손가락을 뗄 때를 먼저 가져감). 끌기는 그대로 가사 스크롤, 보일 때 줄 탭은 이동 | 동작 검사 L13 바꿈: 숨은 상태 탭 → 이동 없음 + 돌아옴, 보일 때 탭 → 이동 |
| 웹 플레이어 로그인 필수 | `browse/WebGate`: Spotify 연결 뒤 웹 세션이 없으면 앱 전체를 덮는 카드 + 로그인 버튼(처음 설정 5단계 "(필수)", 나중에 로그아웃돼도). 2초마다 IO에서 쿠키 확인. 로그인 창을 두 번 실패로 닫으면 "이번만 나중에"(앱을 잠그지 않게). 웹 플레이어를 설정에서 끄면 안 뜸. 그동안 목록은 개발자 API로 계속 | `WebGateTest` |

[실기기] 빠른 빌드에서 웹 플레이어·Connect·Canvas가 그대로 도는지(R8), 처음 실행/로그아웃 때 웹 로그인 카드, 자가 진단 `speed` 항목 값.

### 0.0.17: b65 기기 피드백 + 끊김 + OCR + 곡 넘김 + 홈 최근 재생 (12-07, Opus 스레드, 브랜치 `claude/project-thread-spg75h`, 7higg8 @ 91737f8e 위)

분석(Fable): `/mnt/project-files/next-009-feedback/0.0.15-b65-feedback.md`(E, G1–G12), `0.0.15-frame-report-and-lyrics.md`(끊김 A·B, 가사 4), `0.0.15-video-ocr.md`(O1–O3), `0.0.15-skip-latency.md`(K1–K3), `0.0.15-home-recent.md`(R1–R4), `0.0.16-canvas-edge-and-push.md`(C1–C4). 사용자 결정: 미리보기는 커버·영상 모두 흰 글자 + 그림자(어두운 글자 경로 삭제), 폰 가로만 Canvas 끔, 영상 탭 = 플래토 작게(다시 탭 = 원래), 커버↔영상은 ⋮에서만, 가로는 위아래만 자름.

| 항목 | 고친 것 | 테스트 |
|---|---|---|
| E 분할 가운데 선이 툭 나타남 | 여는 동안에도 선·손잡이가 칸 왼쪽에 붙어 `bandAlpha`로 같이 들어옴, 손잡이는 열린 뒤에만 터치 | `B65LayoutTest.bandAndGripComeInWithThePane` |
| G9 줄 바뀔 때 반 줄 | Crossfade 대신 `SlotFade`: 박스 크기 레이어 없이 페이드 값을 줄 자신의 레이어(`Fitted`, 넘친 부분 포함)에 줌. 두 슬롯을 줄 번호로 key → 나가는 줄이 다시 조합되지 않아 가사 라이브러리의 비동기 레이아웃 동안 빈칸이 안 생김(시험에서 나가는 줄이 통째로 사라지던 것). 박스 크기 ModulateAlpha 레이어는 소프트웨어 그림에서 여전히 위를 잘랐음 | `LyricsShotTest` 중간 페이드(160 ms) 위쪽 넘친 줄 있음 |
| G3 영상 위 가사 | 항상 흰 글자 SrcOver + 줄 레이어의 드롭 섀도(`previewShadow`, RenderEffect; 라이브러리가 글자 그림자를 안 그려 흰 커버에서 노래 줄이 안 보였음). `PreviewInk`·`footLight`·클립 밝기 기록(`setLum`, 기록 "l") 삭제 | `LyricsShotTest` 흰·검은 바탕(그림자 모양은 소프트웨어 렌더에 안 나와 기기 확인) |
| G11 커버+미러 한 몸 | 커버만 있는 Art를 내보내지 않음: 저해상도 미러(셀 1/4)와 함께 바로, 전체 미러는 우선순위 줄(넘겨 받은 곡이 맨 앞, 필요 없어진 곡은 버림) | `MirrorDiskTest`(새 `aSkipsSongJumpsTheQueue…`), `ArtTest` |
| K1–K3 곡 넘김 지연 | ⏭/⏮ 누르는 순간 요청(슬라이드와 겹침, 도착이 빠르면 슬라이드 끝 프레임에 내려놓음), 미리 만들기 다음 3곡(Canvas는 2곡 그대로), `SkipTrace` 자가 진단 "player/skip trace"(요청·상태·화면 ms, 그림 준비, 예상/실제 다음 곡 id, 플레이어의 다음 곡) | 동작 검사 G9 바꿈(누르는 순간 요청), `PlayerStateTest`·`ArtTest` 3곡 |
| G4 최근 앱에서 돌아오면 커버 | 앱이 뒤로 가면 클립과 멈춘 재생기를 30초 유지, 표면이 새로 오면 다시 열지 않고 붙임(`attach`), 재생기 오류는 2번까지 다시 열기 + `ClipStats` 자가 진단 줄 | 기기 |
| G8 커버↔영상 | 영상 등장·선택 모두 400 ms 한 이징(`PlayerMotion.EASE`) | 기기 |
| G2 넘김·뒤집기 | 뒤집기·길게 누름은 영상을 400 ms로 빼고, 밀기는 무대와 같이 밀려 나감(하드 스위치 삭제) | 기기 |
| G5/G1 영상 탭 | 한 칸 플레이어에서 영상 탭 = 플래토가 올린 블록 모양(가사 줄 없음)으로 작아짐, 다시 탭 = 원래, 영상 없는 곡이면 원래로. 미리보기 가사가 같이 내려감. 커버↔영상은 ⋮만. `canvas_note` 3개 언어 | `B65LayoutTest.smallPlateau…`, 동작 검사 CV2/CV2b/CV3 |
| G6/G7 + C1 + 사용자 "가로는 위아래만" | `CanvasFit`: 언제나 무대 폭, 위에서부터(넘치면 아래가 잘림). 앰비언트는 판 전체에 한 번 만들어(두 단에서 가사 칸도 영상 색) 무대 이동을 따라 다시 만듦 | `CanvasFitTest` 바꿈, `B65LayoutTest.clipFoot…`·`clipPlaceMovesOn…` |
| 폰 가로 Canvas 끔 | `WindowKind.PHONE_SIDE`면 클립 없음 | 동작 검사 CV10 |
| C3/C4 경계 | 영상 아래 끝 6% 띠에 앰비언트를 smoothstep으로 겹침, `Ambient.NEAR` 0.8 → 1.0 | 기기 |
| 끊김 B | 화면에서 `TextureView.getBitmap` 읽기 삭제. 클립 파일에서 0.5초마다 작은 프레임을 IO에서 한 번 읽고(`ClipPlayers.frames`), 재생 위치로 고른 프레임의 앰비언트는 Default 스레드에서, 30 fps 페이드, 앰비언트는 자기 레이어. FrameStats `canvas.ambient` | 동작 검사 CV3b(파일에서 한 번만) |
| 끊김 A | 플래토: 시계는 그릴 때만 읽고 조합은 초 단위만, 빛은 30 fps(`glowNow`), 면·바 각자 레이어. 가사 시계: 멈추면 매 vsync 대신 100 ms마다 | 기존 |
| 가사 4 줄 빠짐 (裸の勇者, yure.me) | `Pairs.Keep`: yure.me는 찾은 줄 사이 2줄 이하 남김, 블로그는 거기에 가나·한자 줄만, Bugs는 그대로(NONE). 저장본 규칙 번호 `r`(1): 페이지로 얹은 가사는 한 번 다시 찾음 | `FillTest.aLineTheSyncedTextLacksBetweenFoundOnesStays` |
| O1–O3 OCR | 손으로 읽은 영상은 손 연결 곡의 번역 쪽으로 저장(싱크 선택 유지), 붙일 곳이 없으면 읽기 전에 말함, 결과 문구 구분, 번역이 있어도 손으로 읽기, 읽기 기록 10건(`VideoRecords`) + 자가 진단 "lyric video reading" | `VideoOcrHandTest`, `LyricsLinkTest` 한 줄 바뀜(HAS_TRANS → READING, O2) |
| G10 Apple Music 실패 | 오류 코드를 끝까지(queue/play, timeout, nokit), 테스트 빌드 토스트에 코드, 자가 진단 "apple/playback: last errors"(kit, 권한, storefront, EME 권한, 상태 수신 횟수). 토큰·쿠키 없음 | `AppleMusicTest` |
| G12 가수 페이지 | wideArtwork/wideVideoArtwork 있으면 전면 히어로, 없으면 원형 사진(circleArtwork `cc`) + 흐린 배경 + 로고. 600dp 이상: 최신 발매 + 인기곡 3줄 페이지, 앨범/싱글 레일. 옛 기록은 한 번 다시 받음. 테스트 자료는 Apple 실제 Vaundy 값 | `ArtistArtTest`, `ArtistKeepTest`, `ArtistPageWideTest`(따로 JVM) |
| R1–R4 홈 최근 재생 | `BrowseModel.onState`(SirenApp 구독): 재생 중인 곳을 바로 맨 앞(늦게 온 이름 채움), 30초 넘게 들은 곡 20개를 "최근·많이 들은 곡" 맨 앞, 재생 + 30분이면 홈이 보일 때 기록 다시 물음, 자가 진단 "home recent" | `BrowseDataTest` 연결 테스트 2개 |

바뀐 규칙에 맞춰 고친 테스트: `CanvasFitTest`(F2/F3 → 폭 맞춤), `ArtTest`·`PlayerStateTest`(미리 만들기 3곡), 동작 검사 G9(요청 시점)·CV2/CV3(탭 = 작은 플래토), `ArtistArtTest` 로고 크기(실제 3059×589), `LyricsLinkTest` HAS_TRANS, `LyricsShotTest` 검은 클립 검사 영역(노래 중인 첫 줄), `ArtistPageWideTest`(화면 800x2000dp, 옆 카드의 넷째 곡은 잘리지 않은 위치로 봄). 지운 테스트(지운 기능): `AmbientTest.previewInkOverAClipIsDecidedOnTheLoopsMean`, `CanvasStoreTest`의 밝기 기록 부분.

[실기기] 영상 탭 작은 플래토, 최근 앱 다녀오기, 흰 커버 위 미리보기 그림자, 영상↔앰비언트 경계, 자가 진단의 skip trace / apple playback / lyric video reading / home recent 줄.

### 2.0.0: b67 기기 피드백 + 가사 시계 + KWGT (12-07, Opus 스레드, 브랜치 `claude/project-thread-spg75h`, 7higg8 @ 8437021f 위)

이름(사용자): 테스트 빌드도 배포 번호를 이어 씀(2.0.0), 앱 이름 "Siren (테스트)", APK 파일 `siren-<ver>-b<run>-<sha>.apk`, 패키지 `.next` 그대로. 계획 문서: `/mnt/project-files/next-009-feedback/0.0.17-*.md`. Apple Music 홈·최근 재생 로컬, 가수 페이지 앨범·줄 제한, Apple 단어 싱크 가사(TTML)는 다른 스레드에서 병렬로 만들어 이 브랜치에 합침(아래에 따로).

| 항목 | 고친 것 | 테스트 |
|---|---|---|
| N1 영상 → 영상 넘김에 커버가 끼어듦 | 보이던 영상의 마지막 그림을 새 영상 첫 그림까지 잡아 둠(0.6초 안에 안 오면 커버로) | `ClipHoldTest` |
| N2/N3 넘길 때 새 영상이 늦게 | 영상마다 첫 장면 그림(`<id>.jpg`, 긴 변 720)을 받을 때 만들어 둠(옛 영상은 다음에 한 번). 곡이 바뀌는 순간 그 그림이 바로 나오고 재생기가 밑에서 열림, 밀어 넘길 때 들어오는 쪽도 그 그림. 두 번째 재생기를 미리 여는 대신(디코더 하나 더, 뒤로 갈 때 멈출 것 하나 더) 그림으로 함 | `ClipHoldTest` 2개, `CanvasStoreTest.aClipHasItsStillMadeOnceAndGoneWithIt` |
| N4 색이 따로 바뀜 | 플래토 바탕색(600 → 400 ms)과 영상 앰비언트(500 → 400 ms)가 커버·영상과 같은 400 ms 한 이징 | 기기 |
| 영상 위 작은 플래토 (사용자 "빼지 뭐") | 영상 탭 = 아무것도 안 함, 작은 플래토 삭제 | 동작 검사 CV2 바꿈 |
| 간격 (사용자 "스와이프 제스처-재생중바-플래토 사이 간격은 줄여") | 플래토 아래 ↔ 재생 중 바 8dp(모든 창), 재생 중 바 아래 16dp(STRIP_GESTURE_MAX 18 → 12, 넓은 창 20 → 16) | `B67LayoutTest`, `ClassicTest` 바꿈 |
| 가사 화면 축소 플래토 (사용자 "축소 플래토 안하기로 했잖아") | 가사 화면도 원래 플래토(제목 줄 포함), 5초 뒤 사라짐·터치로 다시·멈춤 중 유지는 그대로. Aa/Sing은 원래 플래토 위. 축소형 경로(`compactForm`, `plateauCompact`) 삭제 | `B67LayoutTest`, `LayoutTest`, 동작 검사 L5/L13/M7 |
| 가사 위쪽 블러 (사용자 "시작점 더 위로") | 위 페이드를 머리줄 바로 밑 56dp 띠로 | 기기 |
| 가사 → 전체 미러 약함 | 분할 → 전체 길의 처음 1/4에서 미러가 끝 세기가 됨(`MIRROR_WAY`) | `B67LayoutTest` |
| 플래토 높이 (사용자 "상하 좀 더 줄이지? 아티스트 탭 뒤로 재생바 물결") | 폰 모양 카드: 바를 제목 쪽으로 20dp(물결이 아티스트 줄 뒤로), 제목 위 20 → 14(옆 11 → 8), 버튼 아래 40 → 34(옆 32 → 28), 짧은 커버 창도 같은 규칙. 남은 높이는 커버가 가짐 | `ClassicTest` 바꿈 |
| C1–C5 가사 시계 | `LyricClock`: 프레임마다 스스로 흐르고 보고 쪽으로 ±5%까지 빠르게/느리게, 뒤로 안 감. 바로 맞춤: 사용자 탐색(`Playback.seekMark`), 곡 바뀜, 재생↔멈춤, 0.4초 넘게 뒤처짐, 1초 넘게 앞섬. 가사 화면·미리보기·번역 따라가기·줄 탭이 앱의 한 시계를 봄, 진행 바는 그대로. `/me/player` 답은 왕복 시간의 가운데 시각으로, 바가 자기 시계를 지킨 경우에도 가사는 실제 보고(`heardMs`)를 따름. 자가 진단 "player/lyric clock"(분당 보고, 평균 오차, 바로 맞춤 횟수) | `LyricClockTest` |
| KWGT 목록에 안 뜸 | 재생 서비스가 `android.media.browse.MediaBrowserService`에도 답함(Media3가 최소 루트로 답함). 원격 Connect 때 세션 없음 규칙 그대로 | `MediaBrowserListedTest` |

바뀐 규칙에 맞춰 고친 테스트: `ClassicTest`(아래 간격 lift/stripDown, 플래토 높이 trim/ft/su, 옆 커버가 그만큼 커짐), `LayoutTest`(가사 화면에 원래 플래토), `PlateauRowsTest`·`PlateauShotTest`(축소형 빠짐), 동작 검사 L5·L13·M7(Aa 위치에 따라 끌기 시작점)·CV2(탭 = 아무것도 안 함). 지운 테스트(지운 기능): `B65LayoutTest.smallPlateauKeepsItsFootAndThePreviewFollows`, 동작 검사 CV2b/CV3(작은 플래토), `PlateauRowsTest.compactRowsEvenAndSymmetric`, `PlateauShotTest`의 compact/half_compact 그림, `PlateauRowsTest.movementHasNoJumps`의 축소형 갈래.

[실기기] 재생 중 바 아래 16dp에서 위로 밀기가 홈 제스처에 먹히지 않는지, 가사 위 블러 시작점, 가사 → 전체 미러, 얇아진 플래토, 영상 → 영상 넘김(첫 장면 그림 → 재생), KWGT "선호하는 음악 플레이어"에 Siren (테스트), 자가 진단 lyric clock 줄.

### 0.0.17 묶음 C: Apple Music 단어 싱크 가사 T1–T9 (12-07, Opus 스레드 "Add Apple Music word-synced lyrics", 브랜치 `claude/project-thread-ht0w79`, spg75h @ 5c0c77dc 위)

계획: `/mnt/project-files/next-009-feedback/0.0.17-apple-ttml-lyrics-and-clock.md` A절(T1–T9). 가사 시계 C1–C5는 플레이어 스레드가 함. APK 없음.

- **규칙 예외(보고)**: `lrc.red`, `lyrics-api.binimum.org`는 Apple의 가사(TTML)를 자기 서버에서 내주는 비공식 커뮤니티 서비스입니다. CLAUDE.md "남의 토큰 사용(… Cider 서버 등) 금지"와 성격이 가깝지만, Siren은 토큰을 쥐지도 쓰지도 않고, 사용자가 비공식임을 듣고 넣기로 정했습니다(12-07 21:01 KST "난 이미 넣은줄"). Apple Music 웹 플레이어 때처럼 사용자 예외로 적습니다. 언제든 없어질 수 있어 선택 출처이고, 실패는 조용히 넘어갑니다.
- T3 `lyrics/Ttml.kt` `Ttml.parse`: `p` = 줄, `span` = 단어·음절(파일에 공백이 있을 때만 띄움, 줄바꿈 들여쓰기는 라틴 글자 사이에서만 공백), 시간 `11.783`·`1:01.557`·`h:mm:ss`·`12.5s`·`500ms`, `body dur` → `srcDurationMs`, `timing="Line"`이면 단어 없음, `ttm:role="x-bg"` 조각은 줄 글자에서 뺌, `ttm:agent`는 수만 셈. 512K자 넘거나 DOCTYPE·ENTITY가 있으면 읽지 않음(엔티티 처리 없음).
- T7 발음: `ja`로 시작하는 transliteration의 줄을 `key`로 붙여 `Romaji.romajiToHangul` → `Line.pron`(가나·한자가 있는 줄만). 남은 가나 줄은 `Romaji.fill`이 지금처럼 채움.
- T8 번역: `ko`로 시작하는 translation만 `Line.trans`(한국어 앱 + 번역 켬일 때). en-US 등은 보이지 않음.
- T2/T5 `AppleTtml`(같은 파일): ISRC가 있으면 `https://lrc.red/s/{ISRC}.ttml` 한 번, 없거나 못 받으면 BiniLyrics `?track=&artist=` 검색에서 제목 일치·길이 ±3초(초·ms 둘 다 받음)인 것의 `lyricsUrl`. 허용 호스트는 둘뿐, https·기본 포트·사용자 정보 없음일 때만 요청(검색 답의 다른 호스트 URL은 버림). 제한 시간 6초, 없음은 곡별 7일 기억(`cache/lyrics_ttml_miss.json`, "가사 다시 찾기"가 지움). 가사 연결 시트의 후보와 Loose도 같은 검색.
- T1 ISRC: `LyricsQuery.isrc` 추가. 앱에서는 `AppleTtml`이 곡 키로 묻습니다: Spotify 곡은 보관된 `/tracks/{id}` 답(곡 정보 패널 것, TrackBpm과 같은 길)에서, Apple Music 곡은 페이지가 상태 보고에 실어 보낸 값(`AppleMusic.isrcOf`, 재생 곡과 대기열, 600개까지). Spotify에 ISRC만을 위해 새로 묻지 않습니다. 내 기기 음악은 검색만.
- T4 순서: 싱크 출처 맨 앞(`LyricsPrefs.SYNC`, `SyncPick.default`), 기본 켬(한국어 앱 아니어도). 0.0.17 전에 저장된 순서에는 맨 앞에 끼움. 순위 규칙(`SyncOrder`)은 그대로라 길이가 크게 다르면 뒤로 감.
- T6/T9 표시: 출처 이름 "Apple Music (lrc.red)"(가사 출처 줄, 설정 목록, 연결 시트). 자가 진단 "now playing" 자세히에 `apple ttml: isrc yes/no, by isrc/search, host, answer 200/none, 줄 수, word sync, ms, tr=… tl=…`, 새 항목 "apple ttml hosts"(踊り子 ISRC로 두 호스트 점검, 비공식이라 실패도 WARN).
- 테스트(단위 619 + 동작 5클래스 통과): `AppleTtmlTest` 17개(시간 모양, 일본어 단어 싱크와 녹음 길이, 줄 열쇠 발음, en-US 번역 안 보임·ko 보임, 배경 보컬·들여쓰기, Line 타이밍, 엔티티·크기 거절, 허용 호스트, ISRC 모양, ISRC 경로 요청 1번, 검색 경로의 다른 호스트·길이 거절, ISRC 실패 → 검색 → 7일 기억, 초/ms, 연결 후보, 같은 길이면 TTML이 LRCLIB 앞·길이가 크게 다르면 뒤, 기본 순서 맨 앞). 저장해 둔 자료(`src/test/resources/apple-ttml`)는 12-07 사용자 PC에서 본 답의 모양을 따르고 가사 글자는 지어낸 것.
- 바뀐 규칙에 맞춰 고친 테스트: `SettingsTest.lyricsProvidersKeepEachGroupsOrderAndSwitches`의 싱크 기본 순서 기대값에 `apple_ttml` 맨 앞 추가(설계 결정 T4). 새 `aSyncedOrderSavedBeforeAppleTtmlGetsItOnTop`.
- 확인 못 한 것: 클라우드에서 두 호스트가 막혀 실제 답으로는 못 돌려 봄. 배경 보컬·두 사람·한국어 번역이 실제 파일에서 어떤 모양인지, 검색 답의 `duration` 단위.
- [실기기] 일본어 곡(踊り子 등)에서 단어 싱크와 Sing 한글 발음, 출처 줄 "Apple Music (lrc.red)", 자가 진단 `apple ttml:` 줄과 "apple ttml hosts" 항목.

### 2.0.0 묶음 A (Opus 스레드, 브랜치 `claude/project-thread-s02aul` @ 6d7a7022, spg75h 5c0c77dc 위): Apple Music 홈 + 최근 재생 로컬

Apple Music 홈을 Spotify 홈의 구역 배치로(H0–H4, 자세한 페이지 H5는 나중), 묶음 카드는 보관함 탭으로, Apple 답 보관(`AppleKeep`), 내 기기 앨범·아티스트가 홈 "최근 재생"에 재생 시각 순으로 섞임(L1–L4). 테스트 `AppleHomeTest`, `RecentLocalTest`. [실기기] 실제 계정으로 Apple 홈 구역과 제목, 자가 진단 "apple · home: answer shapes", Spotify 홈 최근 재생의 로컬 앨범 타일.

### 2.0.0 묶음 B: 가수 페이지 앨범 줄 + 움직임 (12-07, Opus 스레드 "Fix artist page album rows", 브랜치 `claude/project-thread-nyddhx`, spg75h @ 5c0c77dc 위)

- 원인(Fable 분석 `/mnt/project-files/next-009-feedback/0.0.17-artist-albums-missing.md`): 가수 페이지가 종류별(album/single/compilation)로 물었는데 웹 플레이어 쪽 계획이 종류를 안 보고 언제나 "종류 상관없는 최신 10개"를 돌려줌. 싱글이 잦은 가수(Vaundy)는 앨범 줄이 비거나 라이브 앨범 하나만 남음.
- A1: 페이지는 `ArtistLoad.allPath`(`include_groups=album,single,compilation&limit=50&offset=N`)를 `SpotifyBrowse.web`으로 50개씩, total까지(최대 `MAX_RELEASES` 200) 읽고 종류로 나눔. 개발자 API에는 보내지 않음.
- A2: `SpotifyOpenMap` 발매 답은 물은 종류만 담음. 한 종류만 물으면 최신 50개에서 찾아 자름(album+single은 예전처럼 그 쪽 그대로, 컴필만 빠짐).
- A3: 웹 플레이어가 못 답하면 예전처럼 개발자 API 종류별 10개(`kindPath`). `paths()`는 종류별 주소를 먼저 둠(개발자 API의 404는 경로 단위로 일주일 막히므로).
- A4: 업데이트 뒤 한 번 `forget("/artists/")`(`ArtistAhead.forgetOldReleases`, pref `artist_releases_reset`). 캐시 파일 이름이 해시라 앨범 목록만 골라 버릴 수 없어 가수 답 전체를 다시 묻게 함(한 번).
- 자가 진단 "artist art" 항목 상세에 `artist releases: all N (albums a, singles/EPs s, compilations c), from web|api`.
- 사용자 12-07 22:21 "앨범 분류 옆에 확장버튼을 넣어": 앨범/싱글 및 EP/컴필 줄은 최신 10개, 줄이 화면에 다 안 들어갈 때만 제목 옆 ">"(`MoreTitle`, `railFits`) → 그 종류로 걸러진 전체 격자. 줄 아래 "모두 보기" 줄은 없앰. 좁은 화면의 디스코그래피 제목도 같음.
- 사용자 12-07 22:22 Apple Music 녹화("동작 개선"), 22:26 "가수 폰트 따로 움직이는거만": 넓은 사진 머리에서 스크롤하면 로고/이름·버튼은 페이지와 같이, 사진은 `PHOTO_LAG` 0.7만큼 뒤처짐(graphicsLayer, 다시 그리기 없음). 당겨서 사진 늘리기는 안 함.
- 넓은 화면: 최신 발매와 인기곡 카드가 한 LazyRow로 같이 옆으로 넘어가고 카드마다 페이지 여백에 멈춤(멈춘 첫 모습은 예전과 같은 자리).
- 테스트: `ArtistReleasesTest`(새, 60개 목록에서 앨범 4개 모두, 웹 2페이지만 묻고 API 안 물음, 종류별 답에 다른 종류 없음, 실제 웹 답으로 싱글/EP 14개, API 대체, 한 번만 비우기), `ArtistPageWideTest`에 줄 10개·">" 하나·격자 15개·이름 300px/사진 90px 확인 추가.
- 실기기 확인 필요: Vaundy 앨범 줄에 strobo/replica, 싱글 및 EP ">" → 격자, 스크롤 때 사진이 뒤처지는 느낌, 폴드 울트라 안쪽에서 최신 발매+인기곡 한 줄 넘김.

### 2.0.0 b68 라운드 묶음 나: 가사 찾기 (8번 L1–L6, 12번 M1–M5, 18번 Q1–Q6) (12-08, Opus 스레드 "Fix 2.0.0 lyrics lookup feedback", 브랜치 `claude/project-thread-w9z5c4`, 7higg8 @ 4150621e 위)

계획: `/mnt/project-files/next-009-feedback/2.0.0-fix-list.md` 묶음 나, `2.0.0-apple-ttml-not-picked.md`, `2.0.0-items-12-18.md`. APK 없음.

- **새 호스트(사용자 승인 12-07 23:58 KST "ㅇㅇ")**: `api.deezer.com`(가사 쪽). 공개 검색이라 키·로그인 없음, 보내는 것은 제목과 가수뿐. TrackBpm이 이미 같은 호스트를 씀.
- L1 `lyrics/IsrcFind.kt`: 손에 ISRC가 없으면(보관된 `/tracks`, Apple 페이지 값) 곡별 보관(`files/lyrics_isrc.json`) → Deezer `search?q=가수 제목`. 가수 일치 + 길이 2초 안이면 제목 표기가 달라도(로마자) 받음, live/karaoke/cover 제외, 검색 결과에 isrc가 없으면 `/track/{id}`. "맞는 것 없음"은 3일 보관, 요청 실패는 보관 안 함. Spotify 개발자 API는 묻지 않음.
- L2 검색: 검색 답의 길이는 10초 안이면 후보, 받은 파일의 `body dur`가 곡과 3초 안이어야 채택(파일에 길이가 없으면 검색 길이 3초). 제목이 로마자이고 곡 제목은 아닐 때 가수가 맞으면 후보(파일 길이 필수). 파일은 최대 2개 읽음.
- L3 "없음" 기록: `LyricsHttp.answer`(상태 코드)를 새로 둠. 404/410만 "없음". ISRC 파일 없음 7일(`apple_ttml:isrc:{ISRC}`, ISRC가 바뀌면 다시 물음), 검색 없음 1일(`apple_ttml:search`), 시간 초과·연결 실패는 기록 안 함. ISRC 확인이 검색 기록보다 먼저.
- L4 늦은 ISRC: ISRC를 모를 때 찾은 가사는 저장 파일에 `ni` 표시. 다음 재생 때 ISRC가 생겼으면(보관·Deezer) 뒤에서 한 번 다시 찾아 파일만 바꿈, 화면은 그 곡이 다시 시작될 때부터. 직접 연결한 곡은 안 건드림.
- L5 2.0.0이 쓴 옛 "없음"(`apple_ttml` 키)은 첫 조회 때 한 번 지움.
- L6 자가 진단 `apple ttml:` 줄 끝에 `isrc from kept/saved/deezer/none (이유)`, `dropped "제목" version|length Ns|title|artist|file length Ns`.
- M1 `Pairs.lay`: 단어 싱크 가사는 줄·글자·단어 시각을 그대로 두고 페이지의 번역·발음만 얹음(`Pairs.overlay`: 정렬로 찾은 페이지 줄이 시작하는 싱크 줄에, 여러 줄이면 이어 붙임). 줄 싱크만 있는 가사는 예전처럼 `retime`. yure.me, 웹, 나무위키, Bugs 채움, 손 연결(나무위키) 모두 같은 함수.
- M2 `retime`: 싱크 줄 안에서 시작하는 페이지 줄의 시각은 그 줄의 구간(끝 시각이 있으면 거기, 없으면 다음 줄까지의 85 %, 짧은 쪽) 안에서 글자 비율로. 85 %는 분석 기본값(`Pairs.SPAN_SHARE`).
- M3 가사 출처 창: Apple 가사일 때 "Apple 번역: 영어"(파일이 가진 번역 언어, 없으면 "없음"). 이번 실행에서 읽은 곡만. 문자열 `strings_lyrics_201.xml`(영·한·일).
- M4 `LyricsStore.RULES` 1 → 2. 페이지로 채운 저장 가사(page 있음 또는 출처에 " · ")는 한 번 다시 맞춤. 손 연결 가사는 그대로.
- Q1 싱크 가사가 정해지면 바로 화면에(`LyricsStore.early`, 디스크엔 안 씀), 번역·발음은 채움이 끝나면 얹음. M1 덕분에 단어 싱크 가사는 줄이 안 바뀜.
- Q2 `SyncPick`: 다 기다리지 않음. ISRC로 읽은 Apple 단어 싱크(길이가 크게 다르지 않을 때)는 바로 결정, 그 밖에는 길이가 맞는 싱크 답이 처음 온 뒤 1.5초, 전체 9초 → 6초. 못 기다린 출처는 취소, 출처 창에 "기다리지 않음". 싱크 스레드 4 → 10(출처 5 × 조회 2).
- Q3 지금 곡 먼저: 미리 찾기는 자기 스레드(`aheadIo`). 미리 찾던 곡이 재생되면 시작 안 된 조회를 지금 곡 스레드로 옮김. 넘긴 곡은 싱크 고른 뒤·채움 출처 사이·기계 번역 전에 멈추고 찾은 것은 `part` 표시로 저장(다음 재생 때 바로 보이고 끝까지 다시 찾음).
- Q4 채움(Tistory·웹·yure.me) 페이지를 3개씩 같이 받고 순위대로 읽음, 페이지 한도 7초 → 4초(`Pages`).
- Q5 미리 찾기 다음 1곡 → 2곡(`LyricsStore.AHEAD`).
- Q6 출처 창 자세히 보기의 출처마다 걸린 시간, 자가 진단 "now playing" 자세히에 최근 10곡 "first / all" 시간.
- 기본값(분석이 고른 값, 사용자 답 없음): M2 85 %, Q2 1.5초·6초, Q4 4초·3개, Q5 2곡, L1 Deezer 없음 3일.
- 테스트: `AppleTtmlTest` +11(L1 4, L2 2, L3 2, L5, L6, M3), 새 `LyricsLookupTest`(L4 2, M1, M2, M4, Q1, Q2 3, Q3 2, Q4, Q5, Q6). 기존 테스트는 고치지 않음.
- 확인 못 한 것(클라우드에서 lrc.red·Deezer가 막힘): Deezer 검색이 한국·중국 곡에서도 잘 맞는지, 실제 404/200 모양, 融解sink 페이지 줄바꿈.
- [실기기] 花占い·しわあわせ가 새로 깐 뒤 Apple Music 가사로 뜨는지(자가 진단 `isrc from deezer`), 融解sink 싱크가 노래와 맞는지·출처 창 "Apple 번역" 줄, 곡 넘길 때 싱크 가사가 먼저 뜨고 번역이 나중에 붙는지, 출처 창 시간·자가 진단 "lyrics lookup times".

### 2.0.0 b68 묶음 마: 가수 페이지 빨리 뜨기 R1–R6 + 28번 (12-08, Opus 스레드 "Speed up the artist page", 브랜치 `claude/project-thread-3143np`, 7higg8 @ 4150621e 위)

계획: `/mnt/project-files/next-009-feedback/2.0.0-items-12-18.md` 17번. 커밋 하나에 하나씩.
- R4 사진 크기: 확인해 보니 넓은 사진은 1280px로 받는데, 머리 높이에 맞춰 잘리므로 폰에서도 화면보다 크게(16:9면 약 2200px) 그려집니다. 더 작게 받으면 흐려질 뿐이라 그대로 둡니다. 둥근 사진(최대 280dp)과 로고(최대 420dp)만 화면 밀도에 맞춰 요청(`ArtistArt.Px.of`, 지금보다 커지지는 않음). 크기는 느린 원인이 아닙니다.
- R3 나란히: 같은 이름의 가수가 한 명뿐이면 곡 200개 조회와 페이지 HTML을 동시에(두 명 이상이면 예전처럼 차례로, 다른 가수 페이지는 읽지 않음). 사진과 로고도 동시에.
- R2 단계마다: Spotify 사진 → Apple 페이지를 읽은 순간 색과 모양(넓은/둥근) 저장해 그림(Apple 사진이 올 때까지 Spotify 사진을 밑에) → 사진 → 로고. Apple을 물어본 것으로 치는 `appleAt`은 사진이 왔을 때만 적으므로, 사진 전에 멈추면 다음에 다시 묻습니다.
- R1 먼저 시작: Spotify 목록 셋을 다 기다리지 않고, 아는 제목(재생 중인 곡과 앨범 R5, 저장된 답, 먼저 온 목록)이 하나라도 있으면 Apple을 바로 묻습니다. 그때 Apple의 "이 가수 없음"은 저장하지 않고, 목록과 가수 이름이 다 오면 한 번 더 묻습니다(제목이 적거나 이름이 다른 곳에서 온 것이라 틀릴 수 있어서).
- R5 미리 받기 (`keep/ArtistSoon.kt`, `SirenApp` 한 줄): 곡이 바뀌면 이 곡과 다음 곡의 첫 가수 기록을 기한이 됐을 때 받아 둡니다. Apple 페이지와 사진만, Spotify API는 쓰지 않음(저장된 답만). Canvas와 같은 네트워크 규칙, Apple 모양 설정이 켜져 있을 때. 한 가수는 30분에 한 번, 한 명씩 1초 간격. 여기서도 "없음"은 저장하지 않습니다.
- R6 자가 진단: `artist art:` 항목의 상세에 "last artist times:"(누가, 페이지 연 뒤 몇 ms에 물었는지, search/songs/page 걸린 시간, 색·사진·로고가 그려진 시각), Vaundy 실시간 확인 줄에도 단계별 시간.
- 28번(사용자 02:30 KST "최신발매랑 인기곡 위아래 폭은 맞춰야지. 간격도 좀 더 붙여"): 넓은 화면 가수 페이지의 최신 발매 표지를 옆 인기 곡 카드 높이와 같게(위아래 끝 맞춤), 카드와의 간격은 카드끼리 간격과 같은 12dp. 카드는 남은 폭을 씁니다.
- 테스트: `ArtistArtTest`(R3, R4), 새 `keep/ArtistFetchTest`(R1, R2, R6), 새 `keep/ArtistSoonTest`(R5), `ArtistPageWideTest`(28번 위아래 끝과 간격).
- 기기 확인: 처음 여는 가수에서 색이 먼저, 사진·로고가 뒤따라 오는지; 자가 진단 "last artist times"로 어느 단계가 긴지. Apple 호스트는 클라우드에서 막혀 실제 응답 시간은 보지 못했습니다.

### 2.0.0 묶음 다+라: 첫 Spotify 연동 부하(9번 F1–F7) + Spotify 청취 통계(10번 T1–T3) (12-08, Opus 스레드 "Ease first Spotify sync and add stats", 브랜치 `claude/project-thread-c8pxt2`, 7higg8 @ 4150621e 위)

계획: `/mnt/project-files/next-009-feedback/2.0.0-first-sync-load.md`, `2.0.0-spotify-listening-stats.md`. 기본값은 분석 문서 것 그대로(200곡, Canvas 100곡, 30초).

- F3 `spotify/LikedList.kt`(새): 좋아요 목록을 읽는 곳 하나. ✓(`LikedSongs`)와 미리 준비(`Pregen`)가 같은 인스턴스(`app.browse.liked.list`)와 같은 파일(`files/pregen/liked_list.json`, 예전 Pregen 파일 그대로)을 씀. 첫 장은 웹 플레이어(또는 신선한 보관 답) 먼저, 아니면 개발자 API. 첫 장의 개수·최신 곡이 보관 목록과 같고 7일 안이면 보관 목록(그 한 장만 물음). 아니면 웹 플레이어 장은 1.5초 간격, 개발자 API만 되는 장은 앞 개발자 API 장에서 30초 뒤. 429 중이면 아무것도 안 물음, 도중에 끊기면 읽은 장 + 예전 목록 나머지(안 좋아요로 치지 않음). ✓는 장마다 채워짐. 읽기는 전용 스레드 `siren-liked`(30초 간격이 browse 스레드를 막지 않게). 예전 LikedSongs의 "같으면 첫 장만" 규칙은 보관 목록 기준으로 바뀜(최초 한 번은 다시 전체를 읽을 수 있음).
- F4 처음 연동(LikedSongs에 읽은 적 없음): 첫 장의 ✓ 바로, 나머지는 1분(`FIRST_REST_MS`) 뒤.
- F1 미리 준비 작업 조건에 기기 쉬는 중(`setRequiresDeviceIdle`) 추가(예전 작업은 조건이 없으면 다시 등록). 백그라운드 실행은 Siren이 화면에 오거나 재생하면 하던 곡까지만 하고 멈춤(`STOP_BUSY`, 설정에 "앱을 쓰는 동안 멈췄어요"). 가수 미리 받기(ArtistAhead)도 같이 멈춤. "지금 실행"은 그대로(화면에 있으면 한 곡씩).
- F2 백그라운드 실행은 할 일이 있는 곡 중 최신 200곡(`RUN_SONGS`)만, 나머지는 다음 실행(`STOP_MORE`, JOB_SOON은 다시 잡힘). Canvas는 실행당 100곡(`CANVAS_PER_RUN`, 지금 실행에도 적용). "지금 실행"은 곡 수 제한 없음.
- F5는 이미 코드에 있음(문서와 다름): 12-07 15:45 사용자 요청으로 Spotify 연동 뒤 웹 플레이어 로그인 카드(`WebGate`)가 필수. 손대지 않음.
- F6 자가 진단 spotify 묶음에 "liked list and songs made ahead"(웹/개발자 API 장 수, 전체 읽기·끊긴 횟수, 429 수, Pregen 상태와 마지막 실행: 백그라운드/수동, 고른 곡 수, Canvas 수, 만든 MB, 걸린 초, 멈춘 이유). 프레임 보고서 머리에 `pregenNow`, `jankyWhilePregen`, 느린 프레임 줄 끝에 `| pregen running`.
- T1 "Spotify 청취 통계 열기": 설정 > Spotify 계정 > Spotify 청취 통계, Spotify 리캡 화면 hero 카드 아래. 청취 통계로 바로 가는 링크는 확인 못 해서 Spotify 앱을 열고 "프로필 사진 › 청취 통계" 안내 토스트, 앱이 없으면 Spotify 도움말 페이지.
- T3 리캡 저장 한도 600/500 → 6000/5000(곡·달 칸).
- T2 `browse/SpotifyHistory.kt`(새): ZIP 또는 JSON 여러 개를 골라 기기 안에서만 읽음(`android.util.JsonReader`, 라이브러리 추가 없음). 확장 스트리밍 기록(`ts`, `ms_played`, `spotify_track_uri`, `master_metadata_*`), 계정 데이터의 짧은 기록(`endTime`, `msPlayed`, `artistName`, `trackName`; 이름으로 다른 파일의 id를 찾고, 없으면 `spotifyname:` id), 영상 기록·팟캐스트는 뺌. 30초 이상이 재생 1회(Spotify의 스트림 기준, 제 기본값), 들은 시간은 모든 재생. `RecapStore`가 `recap_spotify.json`에 곡·달 단위로 보관, 다시 가져오면 바꿈. Siren이 센 것과 같은 곡·달은 큰 쪽만(두 번 세지 않음). 리캡에 세 번째 칸 "청취 기록"(가져온 뒤에만): 이번 달/올해/전체 + 지난 해마다. 곡 정보 창 통계에도 들어감. 설정에 요청 페이지(spotify.com/account/privacy), 가져오기, 지우기, 설명.
- F7 같은 가져오기에서 `YourLibrary.json`의 `tracks[].uri`로 좋아요 ✓를 바로 채움(목록 읽기는 그대로 뒤에서). 플레이리스트 파일은 안 씀(Spotify 플레이리스트 id가 없어 맞출 수 없음).
- 테스트: `LikedListTest`(새, 5), `SpotifyStatsTest`(새, 2), `SpotifyHistoryTest`(새, 5), `PregenTest`에 F1·F2(+F6 줄) 2개, `BrowseDataTest`에 F4 1개와 기존 좋아요 목록 테스트에 보관 파일·30초 간격 확인, `RecapTest`의 600/500 테스트를 새 한도로(파일을 미리 채워 확인).
- 실기기 확인 필요: 새로 연동한 뒤 버벅임/429가 줄었는지(자가 진단 "liked list and songs made ahead"의 개발자 API 장 수), 앱을 쓰는 중 미리 준비 알림이 안 뜨는지, 밤새 충전 중에 미리 준비가 이어지는지, 실제 Spotify ZIP으로 가져오기(필드 이름이 문서와 맞는지), Spotify 청취 통계 열기.
- 31번(사용자 12-08 "미리만든 가사 미러 캔버스 조회 가능하게"): 설정 > 저장공간 > 좋아요한 곡 미리 준비 > "미리 만든 것 보기"(`settings/PregenMadePage.kt`, route `pregen_made`). 곡마다 가사/미러/Canvas ✓(만듦)·✗(못 찾음)·…(아직), 100곡씩 더 보기. 곡을 누르면 아래에 보관된 가사 글, 미러 시트 그림, Canvas 클립(반복, 소리 없음). `Pregen.made()`, `TrackArtStore.aheadFile()`, `CanvasStore.aheadFile()` 추가. 테스트: `PregenTest`에 `made()` 확인, `BrowseShotTest`에 Spotify 계정 설정 화면(통계 묶음) 추가. 이 목록 화면은 파일을 백그라운드에서 읽어 Robolectric에서 끝나지 않으므로(못 찾은 곡 화면과 같음) 화면 테스트에 넣지 않음. 기기 확인 필요.
- 전체 테스트(31번 전, `:next:testDebugUnitTest` + behaviour): 675개 실패 0, 건너뜀 13. 31번 뒤 PregenTest, BrowseShotTest 통과.

### 2.0.0 묶음 사: 커넥트와 바깥 조작 (12-08, Opus 스레드 "Fix Spotify Connect device handling", 브랜치 `claude/project-thread-6uaux0`, 7higg8 @ 4150621e 위)

계획: `/mnt/project-files/next-009-feedback/2.0.0-items-23-25.md`(23~25), `2.0.0-items-19-22.md`(20). 커넥트는 에뮬레이터에서 볼 수 없어(가짜 재생기) 테스트와 코드로만 확인했고, 아래 [실기기] 항목은 확인 전입니다.

- 23 (사용자 "커넥트로 타 기기에 보내놓고 … 다른 앨범, 플리 등을 틀면 조작 기기로 사운드 나옴"): `SpotifyPlayback.startPlay`가 다른 기기가 재생 중(앱이 아는 상태, Spotify 곡)이면 `playThere`로: 그 기기 `device_id`로 보내고 이 휴대폰 재생기는 깨우지 않음. 마지막 `/me/player` 답이 10초보다 오래됐으면 한 번 물어서, 지금 재생 중인 기기(바뀌었으면 바뀐 기기, 25번)로 보내고, 아무 데서도 재생 중이 아니면 예전처럼 이 휴대폰(b27 보호). 대체 목록·한 곡 재시도도 같은 기기로. 404이거나 1.5초·4초에 그 기기에서 재생 중이 아니면 "〈기기〉에 연결할 수 없어요"(Siren 기기면 30번 문구), 옮기지 않음. 판단: 계획 A2의 "아니면 이 휴대폰" 중 "다른 기기가 재생 중"인 경우는 그 기기로 보냄(묻지 않고 옮기지 않는다는 규칙 쪽).
- 25 (기기 세 대, A에 B가 남음): 출력 선택 창의 기기 목록 답에서 활성 기기가 앱이 아는 것과 다르면 바로 출력 표시를 고치고 `/me/player` 한 번(`onDeviceList`; 넘기는 중, 다른 출처 재생 중에는 안 함). 플레이어를 열거나 펼칠 때 다른 기기 재생 중이면 `/me/player` 한 번(`onPlayerShown`, 4초 제한, `AppShell`의 snapshotFlow). 확인 간격은 그대로(사용자 12-07). 탐색 뒤 1.5초 확인(계획 O2 일부)과 30초 간격(O3)은 넣지 않음. O4(웹 플레이어 기기 알림)는 안 봄.
- 24 (PC로 넘기다 "사용 불가"): E2 넘기기 확인 1.5/4/8/15초(8초→15초), 실패로 친 뒤 30초에 한 번 더 보고 그 기기면 조용히 받아들임. E3 앱이 혼자 보낸 명령(반복 다시 넣기)의 401/403은 알림 없이 상태만 다시 읽음, Spotify의 "이미 그 상태"(ALREADY_PAUSED 등)도 알림 없음, 넘기는 중엔 반복 다시 넣기 안 함. E4 `PlayReasons`: 조작할 수 없는 기기("Restriction violated" 포함), 프리미엄, 요청 많음, 재생 중인 기기 없음, 재생할 수 없는 목록, 넘길 곡 없음, 로그인 풀림을 세 언어 문구로, 모르는 이유는 예전처럼 코드. 넘기기 실패도 이유를 알면 덧붙임. "사용 불가"가 어느 화면의 글인지는 여전히 모름: 다음에 뜨면 스크린샷 + 자가 진단 한 번.
- 30 (사용자 "커넥트 화면 꺼진 기기로는 안보내짐"): 받는 쪽 Siren의 재생기 페이지가 창과 함께 멈춰 있었음. Siren이 맨 위에 있는 채 화면이 꺼지면(`onStop` 때 `isInteractive == false`) 다시 화면에 올 때까지 페이지를 깨워 둠(`SpotifyWebDevice.onScreenOff`, C1 keep-alive와 같은 길). 다른 앱 뒤로 간 Siren은 시스템이 프로세스를 얼릴 수 있어 그대로(상주 알림을 띄우는 포그라운드 서비스가 필요, 배터리·알림 문제라 사용자 결정 필요). 대신 Siren 기기로 넘기기·재생이 안 되면 "〈기기〉이(가) 응답하지 않아요. 그 기기의 Siren이 다른 앱 뒤에서 쉬고 있을 수 있어요. 그 기기에서 Siren을 열어 주세요".
- 20 (굿락 리모컨, 알림창 ⏸는 됨): 0.20.0의 `MediaButtons` 받개를 Next에 옮김(`playback/MediaButtons.kt`, 매니페스트 `MEDIA_BUTTON`, exported). 곡이 있을 때만 알림창과 같은 길(`PlayRouter`), 없으면 무시(재생 이어 하기 없음). Media3의 `MediaButtonReceiver`는 Android 8+에서 ▶ 외 키를 버려서 쓰지 않음. Media3는 이 받개를 세션의 미디어 버튼 받개로 시스템에 알림. G2(토글 대신 명시적 재생/일시정지)는 알림창이 되므로 넣지 않음.
- 26 (태블릿에서 "이 휴대폰", 폴드가 PC 아이콘): `output/DeviceForm`: 경첩 센서 또는 Galaxy Z Fold(SM-F9…) = 폴더블, 화면 짧은 변 600dp 이상 = 태블릿, 그 밖 = 휴대폰. 출력 목록 첫 줄과 플래토·재생 중 띠의 이름이 태블릿이면 "이 태블릿"(아이콘도). Spotify는 웹 재생기(Siren 포함)를 모두 "Computer"로 알려 줘서, 이름이 Siren으로 시작하는 기기는 이름으로 모양을 정함(Fold/폴드 = 폴더블, Tab/탭/Pad/패드 = 태블릿, 그 밖 = 휴대폰). 다른 기기는 Spotify의 종류 그대로.
- 기록(자가 진단용, 이름 없이 종류와 id 앞 4글자): `playback/EventLogs` 커넥트 최근 10건(넘기기와 답, 바뀐 `/me/player` 답, 다른 기기로 보낸 재생, 띄운 알림), 미디어 키 최근 10건(받개로 온 키, 세션 명령과 보낸 앱, 연결된 앱). 자가 진단 "playback" 항목 줄 두 개는 따로 커밋(자가 진단 스레드 뒤에 합칠 것).
- 테스트: `SpotifyPlaybackTest` 새 8개(item23 셋, item25 둘, item24 셋 + 기록), `PlayReasonsTest`, `MediaButtonsTest`(받개 등록, 키 대응, 곡 없으면 무시), `WebPlaybackTest.item30…`, `DeviceFormTest`. 바뀐 규칙에 맞춰 고친 테스트: `connectN3TransferIsConfirmed`의 실패 시점 8초 → 15초(E2), 30초 늦은 도착 확인 추가.
- [실기기] 체크리스트:
  1. 23: 폴드 울트라에서 PC(또는 태블릿)로 넘겨 재생 → 플레이어 닫고 다른 앨범·플레이리스트·이어서 재생 목록의 곡 누르기 → 소리가 PC에서 나고 출력 표시 그대로.
  2. 23: PC를 끈 뒤 앨범 누르기 → "〈PC〉에 연결할 수 없어요", 휴대폰에서 소리 안 남.
  3. 25: 기기 세 대(A→B, 그 뒤 C에서 C로) → A에서 출력 선택 창을 열면 바로 C로 바뀜 / 플레이어를 펼치면 몇 초 안에 C.
  4. 24: PC 스포티파이로 넘기기(PC 앱을 한동안 쉬게 둔 뒤) → 15초 안에 넘어가면 아무 알림 없음; 알림이 뜨면 그 화면 스크린샷 + 자가 진단.
  5. 30: 다른 폴드/태블릿에서 Siren을 연 채 화면 끄기 → 이쪽에서 그 기기로 넘기기 → 소리 남. Siren을 다른 앱 뒤로 보낸 뒤 화면 끄기 → 넘기기가 안 되면 "그 기기에서 Siren을 열어 주세요" 문구.
  6. 20: 굿락 원핸드 오퍼레이션+ 리모컨으로 ⏸ ▶ ⏭ → 되는지, 안 되면 바로 자가 진단(미디어 키 줄에 무엇이 왔는지).
  7. 26: 탭 S10+ 출력 선택 창 첫 줄 "이 태블릿" + 태블릿 아이콘, "Siren Next (… Fold6)" 줄은 폴드 아이콘, ROG Ally는 PC 아이콘.

### 2.0.1 테스트 빌드: 2.0.0 b68 라운드 여섯 묶음 합침 (12-08, Opus 스레드 "Build 2.0.1 test from six fix bundles", 브랜치 `claude/project-thread-dn31kd`, 7higg8 @ 4150621e 위)

합친 차례(하나씩): 나 가사 찾기 `w9z5c4` @ 1728caa8 → 마 가수 페이지 `3143np` @ c26cd0a3 → 다+라 첫 연동·청취 통계 `c8pxt2` @ 5b43a5b5 → 사 커넥트 `6uaux0` @ 224302cf(자가 진단 커밋 b2b77d1f 빼고) → 가 플레이어 화면 `uzmhht` @ 8615260e → 바 자가 진단 `sr0760` @ fc25b17e → 사의 b2b77d1f.
- 충돌: `docs/PROGRESS.md`(각 묶음 절 모두 둠), `ci/FrameStats.kt`(다+라의 `pregenNow`/`jankyWhilePregen`와 가의 `pageLines()` 둘 다). `SirenApp.kt`, `selftest/SelfTest.kt`는 자동으로 합쳐짐(가의 "apple motion" 줄, 사의 커넥트·미디어 키 줄, 바의 자동 순회 모두 있음).
- `next/VERSION` 2.0.0 → 2.0.1. 30번(다른 앱 뒤에 있는 Siren으로 커넥트 받기)은 사용자 답을 기다리는 중이라 들어가지 않음.
- 가 묶음의 실기기 확인(가 스레드 메모): 가사창 조작부 3초 뒤 숨김, 가사 화면 띠 20dp만 남김, 클립 넘김 뒤 예전 클립이 안 돌아오는지, 꾹 눌러 뒤집을 때 미러가 안 끼는지, 저절로 넘어갈 때 번지며 바뀜, 태블릿 핸들 1/3·2/3, 가사창 프레임(자가 진단 "lyrics page" 줄), 자가 진단 "apple motion:" 줄.

### 2.0.1 b69 라운드 묶음 가: 가사 화면 속도, 앱 안 플레이어 (2, 3, 8번) (12-08, Opus 스레드 "Fix lyrics page jank and playback loop", 브랜치 `claude/project-thread-srowps`, 7higg8 @ fb2b4bef 위)

계획: `/mnt/project-files/next-009-feedback/2.0.1-fix-list.md`(묶음 가), `2.0.1-items-2-3.md`, `2.0.1-items-4-8.md`(8번). `PlayerScreen.kt`는 건드리지 않음(묶음 나).
- L1 (2번): 번역 줄은 자기 줄이 노래되는 동안만 시계를 읽음. 타임라인이 줄의 첫 음절 시작~끝 음절 끝에 `LinePlaybackState.captionSung`을 켜고 끔(`captionWindows`), `captionK`가 그때만 시계를 읽음. 검사 `CaptionClockTest`: 번역 달린 줄 6개가 보일 때 프레임당 시계를 읽는 자막 수, 고치기 전 7.0 → 고친 뒤 2 이하(노래되는 줄의 번역 줄 + 발음 줄). 그림 테스트처럼 따로 JVM에서 돎(`behaviourDebugUnitTest`).
- L2 (2번, 8번 T2): 켜진 부분을 레이어 없이. 글줄마다 그 줄만 잘라 켜진 색 → 흐린 색 가로 그라데이션으로 한 번 그림(14dp 경계 그대로). 흐린 글 + 레이어 + DstIn 마스크가 없어짐. 검사 `CaptionLitTest`(saveLayer 0번, 앞 글자 밝음, 뒤 글자 흐림, 측정 스위치 "번역 채움"이면 안 켜짐), `LyricsShotTest`의 번역 따라 켜지기 검사 그대로 통과.
- T1 (8번): 측정 스위치를 `ci/LyricsProbe`가 Compose 상태로 들고, 켜져 있으면 가사 화면 오른쪽 위에 "측정 중: 번역 채움 끔"(작게), 프레임 보고를 공유하면 "없음"으로. `LyricsHooks.probe`도 Compose 상태라 화면에 있는 줄도 바로 따름.
- L4 (2번): (a) 프레임 보고·자가 진단에 "lyrics drawing:" 줄(그린 번역 줄 수와 그중 시계 읽은 수, 지금 줄 레이어 수, 줄 래스터 수와 MB), 화면별 줄에 "late with a hidden web page", 최악 프레임에 "web: …". 숨은 웹페이지는 `ci/WebPages`(구글 검색, YouTube, open.spotify, Apple Music)가 셈. (b) 설정 > 디버그 "가사창 자동 측정": 가사 화면이 보이는 동안만 시간을 세어 없음 / 번역 고정 / 위아래 페이드 레이어 / 줄 레이어 / 글로우 / 새 웹 조회를 5초씩 두 바퀴(60초), 끝나면 "없음". 10분 지나면 끝난 것과 같이 꺼짐. 계획의 "플래토와 띠 숨김", "무대 정지"는 `PlayerScreen.kt` 일이라 넣지 않음(8개 → 6개, 90초 → 60초). (c) 자동 측정이 가사 화면에서 시작할 때 `ProfilingManager` 스택 표본 10초(API 35+, 매개변수 없이 요청하고 10초 뒤 취소). 결과는 "그리기 스레드 표본" 줄, 누르면 zip으로 공유. 시스템이 거절하면 이유 코드가 그 줄에.
- P1-3 (3번): 플레이어 페이지에 재생/일시정지를 명시(`pause()` / `resume()`, 페이드는 원래도 명시). SDK `togglePlay()`는 이제 안 보냄(페이드 0일 때, 다른 재생 엔진에 양보할 때, 한 곡 반복 안전망에서 보내던 것). 검사 `PlayScriptTest`.
- P1 (3번): 자가 진단 "in-app player" 줄(`spotify/InAppTrace`): 페이지 심장박동(0.25초 틱, 10초마다 가장 긴 멈춤, 1초 넘는 멈춤 수), 페이지 상태 40개, 페이지에 보낸 명령 40개와 보낸 곳(호출 스택의 첫 바깥 함수), `/me/player` 답 20개와 처리(merged / ignored 이유), 각 줄에 그때 살아 있던 숨은 웹페이지, 다른 Siren 앱 설치 여부(매니페스트 `<queries>`에 두 패키지), 같은 Spotify 계정의 다른 Siren 재생기(기기 목록에서 이름이 Siren으로 시작하는 다른 id, 종류와 id 앞 4글자만). 멈춤이 있거나 다른 Siren이 재생 중이면 WARN. 같은 폰에서 다른 앱이 "살아 있는지"는 권한 없이 알 수 없어서 기기 목록으로 대신함.
- P2 (3번): `playback/HeavyPages`: 앱 안 플레이어에서 곡이 시작(새 곡, 또는 멈췄다 다시 재생)한 뒤 5초 동안 새 숨은 웹페이지를 미룸. 구글 검색·YouTube 읽기는 작업 스레드에서 최대 6초 기다림, open.spotify는 미리 띄우기를 남은 시간 뒤로 미루고 질문이 기다리는 시작은 같은 대기. 일반 요청은 그대로. 자가 진단 줄에 기다린 횟수.
- 새 테스트: `CaptionClockTest`, `CaptionLitTest`, `LyricsFramesTest` 1개 추가, `WebPagesTest`, `LyricsAutoTest`, `PlayScriptTest`, `InAppTraceTest`, `HeavyPagesTest`. 기존 테스트는 바꾸지 않음.
- [실기기] 체크리스트:
  1. 폴드 울트라 커버·메인에서 가사 화면 1분 → 프레임 보고 공유: "lyrics page" 늦은 프레임(목표 5 % 이하, L6), "lyrics drawing" 줄.
  2. 설정 > 디버그 > 가사창 자동 측정 누르고 가사 화면 60초 → 프레임 보고 공유(측정별 줄), "그리기 스레드 표본" 줄이 saved면 눌러 zip 공유.
  3. 번역 있는 곡에서 가사 화면의 번역이 원문 따라 켜지는지(8번), 측정 스위치를 켜면 오른쪽 위 표시, 보고 공유 뒤 꺼지는지.
  4. 노래가 같은 자리로 돌아가며 재생/멈춤을 반복하면 그 자리에서 자가 진단 전송("in-app player" 줄). 다른 Siren 앱을 강제 중지하면 멈추는지.
  5. 곡을 넘긴 직후 5초 동안 끊김이 줄었는지(가사 찾기는 조금 늦게 뜰 수 있음).

### 2.0.1 b69 묶음 나: Canvas 무대와 곡 전환 (12-08, Opus 스레드 "Fix 2.0.1 Canvas and player screen", 브랜치 `claude/project-thread-dqv6sj`, 7higg8 @ fb2b4bef 위)

계획: `/mnt/project-files/next-009-feedback/2.0.1-fix-list.md`, `2.0.1-item-1-canvas-flip.md`, `2.0.1-items-4-8.md`. 분석 스레드의 기본값 그대로.
- 7 (자동전환 1초 튐): D8 디졸브마다 자기 진행값(`Dissolve.k`), 곡이 바뀐 프레임은 0이라 새 커버가 한 프레임 먼저 보이지 않음. D9 그림마다 노이즈의 9분위를 CPU에서 같은 식으로 구해(`Dissolve.knots`) 셰이더에서 고르게 펴고, 문턱은 고르게 퍼진 값의 t만큼 지우는 값(`Dissolve.threshold`) → 진행 25/50/75 %에서 지운 넓이 25/50/75 %(±8, 테스트에서 최대 1 %p 차이). 길이 1.4초, 얼룩 크기 그대로. 진행 = 곡선(D5)을 거친 값.
- 4 (상단바): `ui/StatusInk` 한 곳에서 플레이어(창 위 전체를 덮을 때) > 페이지(아티스트 사진, C3) > 앱 테마(S3, 시스템 테마 아님) 순으로 아이콘 색을 정함. 영상이 상단바 밑에 보이거나 가사 화면이면 흰색, ⋮도 영상 위면 흰색. S2 영상 맨 위 검정 28 %→0 베일(상단바 + 16dp, ⋮가 영상 위면 ⋮ 아래 끝까지). 플래토는 라이트 모양 그대로.
- 5 (영상 폭): `CanvasFit.box(minW)`, `plateauFloor` = 영상 칸 안에 선 플래토의 폭. 폴드 울트라 메인 490 → 543dp, 위 맞춤, 아래만 잘림.
- 6 + L3: 2단에서 영상이 보이면 무대의 녹는 띠가 영상 칸 끝에서 끝남(`CanvasSeam`), 그 너머(녹는 띠 폭)는 가사 칸 배경(커버 색)만, 영상 칸 오른쪽의 앰비언트 띠 없음. L3 `meltRight`가 무대를 프레임당 한 번만 그림(층 하나).
- 1 (꾹 눌러 뒤집기): `ui/FlipFrame`에서 그 프레임의 뒤집기 값으로 계산. R1 영상 그림이 돌 때는 `clipAwayK`를 쓰지 않음 → 판이 사라지는 프레임에 영상이 그대로 보임. R2/R3 판 밖(구역 아래)의 영상과 앰비언트, 판 뒤 바닥의 앰비언트가 1 − 뒤집기로 같이 바뀜(400 ms), 돌던 그림에도 부드러운 가장자리(`CanvasEdges`). R4 그림을 파일 크기로 읽고(`TextureView.getBitmap(w, h)`) 보통 필터. R5 1° 아래면 판 대신 진짜 영상, 재생 이어감.
- 음질 줄(코디네이터 요청): 라이트 플래토에서 무지개 50 % 섞기(분홍 바탕 최악 대비 2.26 → 3.66), 기본 글자는 아티스트 줄만큼(70 %).
- 자가 진단 줄(묶음 가 합친 뒤 합칠 것, 커밋 둘): D11 "last dissolve: first frame covered …, wiped at 25 / 50 / 75 % = …", R6 "flip: face = …, frames …, cover frames …, one-frame jumps …".
- [실기기] 체크리스트:
  1. 자동으로 두 곡 이상 넘어가게 두기 → 새 커버 번쩍임 없음, 얼룩이 1.4초 동안 고르게 번짐. 자가 진단 "last dissolve" 줄.
  2. 어두운 Canvas와 밝은 Canvas(라이트 테마): 상단바 아이콘·⋮ 흰색으로 보임, 영상 꺼지면 원래대로. 설정의 테마를 시스템과 다르게 두고 상단바·내비게이션 바 아이콘.
  3. 폴드 울트라 메인 전체 화면: 영상 좌우 끝 = 플래토 좌우 끝.
  4. 2단 가사(세로·가로) Canvas: 경계 띠 바깥쪽이 움직이지 않는 가사 색.
  5. Canvas 꾹 눌러 넘기기·되돌리기: 커버 번쩍임 없음, 주변 색이 한 번에 안 바뀜, 판 아래 끊긴 선 없음, 그림 선명. 자가 진단 "flip:" 줄.
  6. 라이트 테마 분홍 플래토에서 음질 줄(무지개 켜고 끄고).

### 2.0.2 테스트 빌드: 2.0.1 b69 라운드 두 묶음 합침 (12-08, Opus 스레드 "Build 2.0.2 test from two fix bundles", 브랜치 `claude/project-thread-6gy6jr`, 7higg8 @ fb2b4bef 위)

합친 차례: 가 가사 화면 속도·앱 안 플레이어 `srowps` @ a3c15ed1(빨리 감기) → 나 Canvas·플레이어 화면 `dqv6sj` @ 514b2a10(병합) → 나의 자가 진단 커밋 4fd58810(D11), e5a70e1f(R6)을 체리픽.
- 충돌: `docs/PROGRESS.md`만(두 묶음 절 모두 둠). `SelfTest.kt`, `FrameStats.kt`는 자동으로 합쳐짐.
- `next/VERSION` 2.0.1 → 2.0.2. 로컬 `:next:testDebugUnitTest` 817개 실패 0(13개 건너뜀), 동작 검사 실패 0.

### 2.0.3 테스트 빌드: 2.0.2 b70 라운드 (Canvas 폭·전환, 가사 이동 뒤 버벅임) (12-08, Opus 스레드 "Fix 2.0.2 Canvas and lyrics stutter, build 2.0.3", 브랜치 `claude/project-thread-l8uu6r`, 7higg8 @ 486ce1ce 위)

계획: `/mnt/project-files/next-009-feedback/2.0.2-item-canvas-width-transition.md`, `2.0.2-rt-sample.md` 8절 (Fable 분석).

Canvas (1번):
- C1 `ClipBands.SYMMETRY` 0.02 → 0.15 (위아래 띠 차이 높이의 15 %까지, ドライフラワー 25.7 % / 17.9 %). 나머지 엄격한 규칙 그대로.
- C2 기록에 판정 규칙 버전(`bv`, `ClipBands.RULES` = 2)을 적고, 옛 규칙으로 판정한 영상은 한 번 다시 판정.
- C3 (사용자 카드 14:27 "플래토 위에 전부 보임") 메인 화면에서 플래토가 영상 칸에 있으면 검은 띠 영상의 그림은 맨 위에 붙이고, 아래 끝이 플래토 위쪽을 넘지 않는 가장 큰 크기. C4 플래토 폭보다 좁지 않음 (분석 기본값). C5 무대 폭보다 넓지 않음. 옆 흐림은 (그림 − 플래토)/2로 좁혀 선명한 부분이 플래토 폭이 되게 함 (최소 12dp).
- G1 보통 영상은 선명한 부분(상자 − 양옆 흐림)이 플래토 폭 이상: 폴드 울트라 메인 543 → 약 618dp.
- K1/K2 가사·대기열/정보·분할↔전체·태블릿 둘째 칸이 움직이는 동안 영상 자리는 양 끝의 멈춘 자리를 같은 진행 값으로 곧게 섞은 값 (`ClipPlace`). 완충 구간과 플래토 바닥은 멈춘 상태와 손잡이 끌기 때만.
- 흐림 폭 상수(EDGE, OPEN_EDGE)는 `CanvasFit.SOFT`, `OPEN_SOFT` 하나로 옮기고, 자리 계산이 흐림 폭까지 정함 (`Placed.soft`, `Placed.foot`).
- 테스트: `B203CanvasTest` (위 규칙, 가사 열고 닫을 때 폭 되돌아가는 프레임 0), `ClipBandsTest.unequalBandsWithinFifteenPercentAreBanded`, `CanvasStoreTest.aClipJudgedUnderOlderRulesIsJudgedOnceAgain`.
- 바꾼 기존 테스트: `ClipBandsTest.lopsidedBandsAreNotBanded` (20/10 → 30/10, 규칙이 15 %로 바뀌어서), `B68LayoutTest.standingClipAtLeastThePlateauWide` (가장자리 대신 선명한 부분이 플래토와 맞음).

가사 이동 뒤 버벅임 (2번, R1–R4):
- R1 줄 그림 캐시가 미리 준비 범위(지금 줄 −1 ~ +6)를 버리지 않고, 예산을 범위 × 1.5로 늘림 (`RasterCachePolicy`, 테스트 `RasterCachePolicyTest`).
- R2 b 글자 조각 여백: 빛나는 묶음만 32px, 나머지 4px. R2 a (알파 1바이트 마스크)는 하지 않음: 하드웨어 `drawVertices` + ALPHA_8 셰이더의 색이 기기에서만 확인되고, 틀리면 가사가 안 보임. 기기 확인 뒤 다음 빌드 후보.
- R3 줄 그림을 화면에 내는 것은 12ms 안에 두 번이면 다음 프레임으로 미룸 (이동 직후 한 프레임에 한 줄씩).
- R4 프레임 기록·자가진단에 "lyrics rasters: 초당 줄 수, 그려지기 전에 버린 수, 흐린 배경 만든 횟수"와 "after lyrics seeks: 이동 뒤 1초의 프레임, 늦은 수, 50ms 넘은 수, 최악".
- M1 `Stage.poured`의 캐시 키를 표지 자리 − 판 자리로 (플래토가 움직여도 다시 흐리지 않음). 테스트 `StagePouredTest`. M2(공유)는 하지 않음.

### 2.5.0 조각: Canvas 앰비언트 강도·색 응답 속도, 플레이어 ⋮ "Canvas 잠시 끄기" (12-08, Opus 스레드 "Add Canvas ambient and off options", 브랜치 `claude/project-thread-3949l5`, 7higg8 @ 8ee9be05 위)

사용자 12-08: "캔버스 주변 앰비언트 강도/응답속도 조절 옵션 추가", "플레이어에서 캔버스 끄기 삼점매뉴 안에(일시적)".
- 설정 > Spotify의 Canvas 묶음 바로 아래 새 묶음 "영상 주변 앰비언트"(`CanvasAmbientGroup`, Canvas가 꺼져 있으면 숨김). 기존 Canvas 묶음과 `Looks.kt`는 건드리지 않음(릴리스 스레드의 위치 슬라이더와 충돌 피함).
  - 앰비언트 강도 0–200 %(10 % 단위, 기본 100 % = 전과 같음): 영상에서 먼 곳의 밝기(`Ambient.FAR` × 강도). 영상 가장자리는 어느 값에서도 영상 자체 밝기(`NEAR`)라 경계에 계단 없음. 값을 바꾸면 다음 틱에 바로 다시 그림.
  - 색 응답 속도 5단계(아주 느리게 3초 / 느리게 1.5초 / 차분하게 0.8초 / 보통 0.4초 = 기본, 전의 `GLOW_FADE_MS` / 빠르게 0.2초): 새 색이 번지는 시간. 한 색이 다 들어온 뒤 다음 프레임 색을 읽으므로 느릴수록 색이 덜 자주 바뀜. 프레임은 여전히 0.5초마다 읽어 두므로 "빠르게"는 바뀔 때 더 또렷해지는 정도.
  - 저장: `canvas_glow_pct`, `canvas_glow_follow` (`CanvasLook`, 앱 시작 때 `MainActivity`에서 읽음).
- 플레이어 ⋮: Canvas 설정이 꺼짐이 아니면 모든 곡에 "Canvas 잠시 끄기" → 누르면 플레이어의 모든 곡이 커버로(보이던 영상은 마지막 그림이 커버로 페이드, b67 N1 경로), 같은 자리에 "Canvas 다시 켜기". 저장하지 않으므로 앱 프로세스가 새로 뜨면 다시 켜짐. 끈 동안 곡별 "커버 보기/영상 보기"는 숨김. 영상 받기·아티스트 화면 영상은 그대로(플레이어만).
- 테스트: `CanvasLookTest`(기본값 = 전 동작, 저장·읽기, 범위, ⋮ 제목·토글, 저장 안 됨), `AmbientStrengthTest`(100 % = 전 그림과 픽셀 같음, 가장자리 같음, 먼 곳만 바뀜).
- 하지 않은 것: 자가 진단 줄에 두 값 기록(`SelfTest.kt`를 다른 스레드도 고칠 수 있어 뺌, 필요하면 한 줄 추가 제안). [실기기] 확인: 강도·속도 슬라이더가 영상 주변 빛에 보이는지, ⋮ 끄기/켜기가 커버↔영상으로 부드럽게 바뀌는지, 앱 재시작 뒤 다시 켜져 있는지.

### 2.5.0: 2.0.3 b71 라운드 1~3번 + 배포 (12-08, Opus 스레드 "Fix last Canvas items and release 2.5.0", 브랜치 `claude/project-thread-07br2t`, 7higg8 @ 8ee9be05 위)

계획: `/mnt/project-files/next-009-feedback/2.0.3-round.md` (Fable 분석). 사용자: "그거만 가볍게 수정하고 2.5로 바로 배포가자".

블랙바 (2번 "블랙바 반대로 자르고 있는데?", D1–D4):
- 원인: 반대로 자른 게 아니라 띠 판정이 기기에서 프레임을 한 장도 못 읽음. 202×360을 요청하고 정확히 그 크기만 받았는데 Android는 비율을 지켜 202×359를 줌. 2.0.1 자가 진단의 판정 3곡 모두 "0 frames".
- D1 첫 프레임의 크기를 그대로 씀 (`ClipBands.Sizer`), 다른 크기는 세어서 뺌. D2 프레임 0장·못 읽음은 판정이 아님: 기록에 안 적고 다음 실행에 다시 (최대 `CanvasStore.READ_TRIES` = 3, 기록 키 `bx`). 규칙 버전 `RULES` 3: 보관 중인 영상 모두 한 번 다시 판정. D3 자가 진단 `canvas bands UNREAD`, 판정 줄 끝에 요청·받은 크기와 읽은 장수. D4 경계 규칙 3 완화: 밝은 프레임의 60 % 이상이 가장 얕은 경계에서 1줄 안이면 통과 (자르는 줄은 여전히 모든 프레임에서 검은 줄뿐).
- 위쪽 띠 하나만 있는 영상은 이번에도 자르지 않음 (계획에 없음).

세로 위치 (3번, V1–V5):
- `CanvasFit.shift`: 그림이 화면 꼭대기와 플래토 위쪽 사이 빈 공간의 설정값 자리에 섬. 공간보다 큰 그림은 맨 위 (띠 있는 영상은 위 띠가 화면 위로). 보통의 9:16 영상은 그대로.
- 설정 > 재생 > "영상 세로 위치" 두 줄: 커버 화면·폰 기본 50 % (`POS_COVER`, HERO 그림 186 → 104dp), 메인 화면 기본 0 % (`POS_MAIN`, 2.0.3 그대로). 5 % 단위. 자가 진단 `canvas place:`.

가운데 블러 반반 (1번, S1–S4):
- 영상 그림은 2.0.1처럼 열 가장자리 C에서 끝남. 그 아래에 C ± 녹는 폭(22dp) 띠 하나(`CanvasSeamBand`)로 영상 앰비언트를 그려 C−폭 100 %, C 50 %, C+폭 0 % (smoothstep). 띠 색은 2초에 걸쳐 따라감 (`ClipShow.seamGlow`, `SEAM_FADE_MS`).

같이 들어간 것: 스레드 "Add Canvas ambient and off options" (`claude/project-thread-3949l5` @ 7727f7a7, 앰비언트 강도·색 응답 속도 설정, ⋮ Canvas 잠시 끄기) 병합, 충돌 없음.

테스트: `B250CanvasTest` (세로 위치, 반반 띠), `ClipBandsTest.framesARowShortOfTheSizeAskedAreRead`, `noFrameReadIsNoVerdict`, `anEdgeHeldInMostFramesIsBanded`, `CanvasStoreTest.aClipWithNoFrameReadIsJudgedAgainOnLaterRuns`.
바꾼 기존 테스트 (의도한 동작 변경): `CanvasFitTest.bandedClipsShowTheirPictureOnTheMainScreens`의 커버 화면 단언 (0 %에서 그림이 맨 위, 위 띠는 화면 위로), `CanvasStoreTest.bandsAreJudgedOnceAndKept`의 "could not read" (판정으로 안 적고 unread 목록에).

### 2.5.0 로드맵 P0 버그 2건 + P2 좋아요 동기화 가시성 (12-11, 스레드 "Siren Next 로드맵 버그 수정과 P1~P4 진행", 브랜치 `claude/siren-next-p0-fixes` → `claude/siren-next-p2-like-sync`, `claude/siren-next-p0-stability` @ 9a754e6f 위)

로드맵 문서: `siren-next-2.5.0-integrated-analysis-and-roadmap-ko.md` (사용자 업로드). P1 검색·P4 YTM 조사는 다른 스레드. PR·병합 없음(사용자 12-11 "쭈우우욱 실행", 브랜치 push까지).

버그 2건 (P0 점검에서 나온 후보):
- A `SpotifySync.library`: `/me/library`가 거절되면 옛 `/me/tracks`·`/me/episodes`로 종류별로 보냄. 옛 엔드포인트가 받지 않은 곡은 지우지 않고 다음 전송까지 남김(전에는 에피소드가 묶음째 사라짐).
- B `MixedQueue`: 셔플을 끌 때 지금 곡의 원래 자리(`slots`)로 돌아감(같은 곡이 두 번 든 목록에서 첫 자리로 가던 문제).

P2:
- `SpotifySync.likeState(uri)`: APP_ONLY(휴대폰 파일 또는 보내기 꺼짐) / WAITING(보낼 좋아요·취소가 남음, 첫 backfill 전 포함) / SENT. Siren 내부 좋아요(`UnifiedPlaylists.LIKED_ID`)가 기준이고 Spotify 상태는 표시만.
- 다시 보내기: `SpotifySync.onNetworkBack`(마지막 전송이 네트워크·서버 오류로 멈췄을 때만; 429·로그인 권한은 그대로), `LikeQueue.onNetworkBack`(♡ 대기분, 전에는 다음 앱 시작이나 다음 ♡까지 기다림). `SirenApp.wireShared`가 기본 네트워크 콜백으로 부름.
- 설정 > Spotify로 보내기 > 지금 보내기 줄: 대기 개수 뒤에 마지막 전송 시각, 또는 곡이 남았을 때 지난번 실패 이유. 안내문에 네트워크 복구 시 재전송 한 문장.
- ＋ 시트 부제목: "Siren에 저장됨 · Spotify 대기 중/동기화 완료/앱에만 보관" (사용자 12-11 선택 1번).

테스트(Gradle 아님, 이 세션의 Maven+Robolectric 임시 환경, `SpotifySyncTest`·`LikeQueueTest`·`MixedQueueTest`만): 68개 통과. 새 테스트 20개(버그 7, P2 13). Compose·`SirenApp` 변경은 여기서 컴파일 못 함 → 로컬 `:next:testDebugUnitTest :next:assembleFast` 필요.
[실기기]: 비행기 모드로 ＋·♡ 후 다시 켜면 전송되는지, 설정 줄 문구, ＋ 시트 부제목, 에피소드 좋아요, 중복 곡 셔플 끄기.
결정 남음: ♡(Spotify 좋아요)와 ＋(Siren 좋아요)는 따로 저장되고 서로 덮어쓰지 않음(P0 테스트 `theAppLikeAndSpotifysHeartAreKeptApart`). 하나로 합칠지는 사용자 결정.

### 2.5.0 로드맵 P3 Hybrid Playlist 보강 (12-11, 같은 스레드, 브랜치 `claude/siren-next-p3-hybrid`, `claude/siren-next-p2-like-sync` 위)

- 대체 곡 정확도: `UnifiedPlaylists.match/best`(ISRC 일치 → 같은 녹음, 아니면 제목·첫 아티스트가 같고 길이를 둘 다 알면 15초 이내). Spotify 검색 결과 10개를 다 읽고 ISRC 일치를 이름 일치보다 먼저 고름(전에는 둘 중 처음 걸린 것). 기기 음악 대체도 같은 규칙.
- 안내 문구: ISRC 일치는 기존 "같은 곡으로 재생해요", 이름만 맞으면 "이름이 같은 … 곡으로 재생해요. 다른 버전일 수 있어요"(새 문자열 2개, en/ko/ja). 바꾼 기존 테스트: `MixedQueueTest.aFileGoneIsPlayedFromSpotifyAndSignedOutFromThePhone`의 문구 기대값(공통 ISRC가 없는 데이터라 이름 일치 문구, 의도한 변경).
- 재생할 수 없는 파일: `UnifiedPlaylists.unplayable`(휴대폰에서 지워짐, 또는 음악 권한이 없어 파일 전부). 통합 플레이리스트 행의 제목·아티스트만 옅은 색(`look.text3`), 배지·배치 그대로(사용자 12-11 "흐리게 표시").
- 이미 있던 것 확인: 소스 배지(`SharedRow`), Spotify 플레이리스트로 보낼 때 휴대폰 파일 안내(`sync_local_only`, `sync_skipped_files`), 늦게 온 대체 곡 응답 무시(`playGen`, P0 테스트).
- 재시작: 플레이리스트 순서·중복·이동·삭제는 유지(새 테스트). 재생 중이던 통합 대기열의 현재 곡은 저장하지 않아 재시작하면 처음부터임(새 저장 형식이 필요해 손대지 않음, 사용자 결정 사항).
- 하지 않은 것: 이름만 맞는 대체 곡 재생 전 확인 창(새 UI라 보류, 지금은 문구로만 구분).

테스트(같은 임시 환경): 79개 통과(`MixedQueueTest` 19, `UnifiedMatchTest` 6, `UnifiedPlaylistsRestartTest` 4, `LikeQueueTest` 11, `SpotifySyncTest` 39). Compose·`SirenApp` 변경은 컴파일 확인 못 함.
[실기기]: 휴대폰에서 지운 파일이 든 통합 플레이리스트가 흐리게 보이는지, 음악 권한을 끈 뒤 모든 파일이 흐려지는지, 로그아웃 상태에서 Spotify 곡 → 기기 곡 대체 문구, 지운 파일 → Spotify 대체 문구(ISRC 있는 곡과 없는 곡).

### 2.5.0 로드맵 P1: 검색 소스 선택과 통합 검색 (12-11, Opus 스레드 "Siren Next P1 검색 소스 선택과 통합 검색", 브랜치 `claude/siren-next-p1-search`, `claude/siren-next-p0-stability` @ 9a754e6 위)

기준: 로드맵 2.5, 10장 P1, 11장 검색. 사용자: "쭈우우욱 실행", "진도, 병렬 작업" (버그 2건·P2·P3, P4는 다른 스레드).

- 조사: 검색 결과가 둘러보기 소스(`BrowseModel.source`, 계정 팝업 토글)에 묶여 있었음. Spotify는 `SearchState.PATH` 한 번, Apple Music은 `ApplePages.SearchResults`, 내 기기는 `LocalPages.SearchResults`. 결과 행은 이미 각자 소스로 재생(`playUris` / `playApple` / `playLocal`).
- `browse/SearchScope.kt`: `SearchScope`(전체·내 기기·Spotify·Apple Music, YTM 없음), `SearchPlan`(물을 소스, 줄 수, 장르 칸, 결과 키, Spotify 실패 이유). 순수 Kotlin.
- `SearchState.picked`: 검색 페이지의 칩으로 고른 소스, prefs `search_source`. 고르기 전에는 둘러보기 소스를 따름(2.5.0 동작 그대로, YTM이면 전체). 고른 뒤에는 둘러보기 소스와 무관.
- 검색 페이지 맨 위에 기존 `Chip`으로 소스 칩 줄. 전체: 쓸 수 있는 소스(내 기기 권한 있음, Spotify 로그인, Apple Music을 쓴 적 있음 또는 지금 소스)마다 따로 항목, 각자 동시에 로드, 실패는 그 자리에만. 소스 이름 작은 머리글. 전체에서는 소스마다 처음 5줄(재생은 찾은 전체 목록에서).
- 오래된 결과: 항목 키에 검색어·검색 번호(`run`)·칩·소스가 들어가 새 검색이나 칩 변경 때 이전 로드가 같이 버려짐. 입력 중 자동 검색은 C6대로 없음(Enter·추천어만), 추천어는 그대로 120ms 대기.
- 오류: Spotify는 로그인(로그아웃·401) / 대기(429) / 하루 한도(budget) / 그 밖(연결 포함)을 나눠 표시, 429 재시도는 Spotify 항목만 다시 로드(전에는 검색 전체 다시 제출). Apple 검색 실패가 "결과 없음"으로 보이던 것을 실패 문구로.
- 문자열: `search_all`, `search_no_source` (en/ko/ja).
- 테스트: `SearchScopeTest`(JVM), `SearchPageTest`(Robolectric Compose, `behaviourDebugUnitTest` 쪽 JVM에 추가).

### 2.5.0: YTM 카탈로그 실험 어댑터 (12-11, 스레드 "Prism에서 빠진 YouTube Music 기능 중 되살릴 수 있는 부분 복구", 브랜치 `claude/siren-next-ytm-restore`, next-v2.5.0 @ 6a6f10c8 위)

사용자 12-11: "prism에서 제거한 유튜브 뮤작 복구".
- 언제·왜 빠졌나: Prism 업스트림은 지금도 YTM이 있음. 지운 것은 Siren M1(11-29, bdbbfa2f 등). 이유는 PLAN.md 8절 "Apple Music을 보류해, 세 번째 소스의 본보기로 남겨 둘 이유가 없어졌습니다"와 프록시 우회(YtmVpn) 제거.
- 되살린 것: `next/.../ytm/` 패키지만. 앱 어디에도 연결하지 않음(로드맵 5.2 "실험 어댑터에 격리").
  - `YtmCatalog`: 로그인 없는 InnerTube `search`·`browse`만(검색, 홈·차트, 앨범·플레이리스트·아티스트 상세, 아티스트 id 찾기). 옛 `YouTubeMusic.java`의 파싱 규칙을 Kotlin으로 옮김. 쿠키·Authorization 헤더 없음, `player`·`next` 등 다른 주소는 거절(`isAllowedUrl`), 계정 화면 id(FEmusic_liked 등)는 묻지 않음.
  - `YtmMatch`: 곡·영상을 Spotify/Apple/로컬의 같은 곡으로 넘기는 규칙(`track:"T" artist:"A"`, 영상 제목의 MV·Official 꼬리 정리, 길이 차 15초 안). 재생은 기존 경로가 함.
- 되살리지 않은 것: 숨은 WebView 재생·백그라운드 가시성 속임(Premium 우회), 스트림/player 주소, 쿠키·SAPISIDHASH·로그인 WebView·보관함·좋아요·Recap, 광고 차단, YtmVpn.
- 위험: InnerTube는 지원 계약 없는 내부 API라 예고 없이 깨질 수 있음(P4 보고서 참고).
- 테스트: `YtmCatalogTest`(11), `YtmMatchTest`(4), 응답 견본 `next/src/test/resources/ytm/`. 이 환경은 Google Maven이 막혀 Gradle 대신 임시 JVM 프로젝트(android-json, Robolectric 러너 자리표시, `UnifiedPlaylists.sameSong` 원문 복사)에서 15개 통과. 실제 응답은 이 환경에서 music.youtube.com이 막혀 확인 못 함.

### 2.5.0 로드맵 통합 브랜치 + YouTube Music 검색 칩 (12-11, 스레드 "Siren Next 로드맵 브랜치를 하나로 합쳐 빌드", 브랜치 `claude/siren-next-integration`)

사용자 12-11: "지금 논의한 기능들 실제 빌드에 반영". PR·main 병합·버전 코드·태그·서명은 건드리지 않음.

- 합친 브랜치(next-v2.5.0 @ 6a6f10c8 위): `claude/siren-next-p3-hybrid`(P0 테스트, 버그 A·B, P2, P3를 이미 포함)에서 시작해 `claude/siren-next-p1-search`, `claude/siren-next-ytm-restore`, `claude/siren-next-p4-ytm-research`를 merge. 코드 충돌 없음, 이 파일의 기록 세 개만 겹쳐 모두 남김(P2·P3 → P1 → YTM 어댑터 순).
- YouTube Music 칩: `SearchScope.YTM`(칩 맨 끝, 키 "ytm"). 고르면 `YtmCatalog.search`(로그인 없는 InnerTube search만)의 곡·영상을 보여 줌. 전체(ALL)에는 넣지 않음(실험 어댑터라 다른 소스 결과를 늦추지 않게, 묻지 않은 YouTube 요청도 없게).
- 누르면 `ytm/YtmHandoff`: 내 기기 음악(권한·로드된 경우) → Spotify(로그인 시, `track:"제목" artist:"첫 아티스트"` 10개) 순으로 `YtmMatch.pick`(UnifiedPlaylists.sameSong + 길이 15초). 찾으면 `playLocal` / `playUris`, 못 찾으면 행 아래에 이유: 같은 곡 없음 / 내 기기에 없고 Spotify 로그아웃 / Spotify 검색 실패 / 곡 이름 없음. Apple Music은 묻지 않음(WebView 검색을 새로 띄우지 않으려고).
- 넣지 않은 것: 스트림·player 요청, 쿠키·로그인 토큰, 숨은 WebView 재생, 프록시(CLAUDE.md, 로드맵 5.2). YTM 앨범·아티스트·플레이리스트는 목록에 안 보임(상세 화면 연결은 별도 작업).
- 계정 팝업 YTM 토글은 그대로. 칩을 고르기 전 둘러보기 소스가 YTM이면 검색은 여전히 "전체"(2.5.0 동작, `SearchScope.following`). 칩으로 YouTube Music을 따로 골라야 YTM 검색.
- 문자열 7개(en/ko/ja): `ytm_search_note`, `ytm_finding`, `ytm_miss_*` 4개, `ytm_search_failed`.
- 바꾼 기존 테스트(의도한 동작 변경): `SearchScopeTest.noYouTubeMusicChipUntilItHasASearch` → `youTubeMusicChipIsLastAndNeverPartOfAll`(칩 순서에 YTM 추가, 전체에 없음, 장르 칸 없음), `keptKeysReadBack`의 모르는 키 예시 "ytm" → "tidal". 새 테스트 `YtmHandoffTest` 8개.
- 테스트(Gradle 아님, 이 세션의 Maven Central 전용 JVM 임시 환경): `SearchScopeTest` 10, `YtmHandoffTest` 8, `YtmMatchTest` 4, `YtmCatalogTest` 11, 모두 통과. Compose(`YtmSearch.kt`, `Search.kt`)와 Robolectric 테스트는 여기서 못 돌림(Google Maven 차단) → CI `next.yml` 수동 실행 또는 로컬 `:next:testDebugUnitTest :next:assembleFast`.
[실기기]: YouTube Music 칩 검색 결과가 뜨는지, 내 기기에 있는 곡을 누르면 기기 곡 재생, 없는 곡은 Spotify 재생, 로그아웃 상태에서 없는 곡의 안내 문구, MV 영상 행을 누를 때 곡 이름으로 찾는지.
- CI(`next.yml` 수동 실행, 워크플로 변경 없음): 1차(run 48711668411)는 컴파일·`assembleFast` 성공, 테스트는 Maven Central 429로 한 번 재실행. 재실행에서 단위 테스트 923개 중 P1의 `SearchPageTest.chipsPickWhereSearch…` 1개와 behaviour CV12가 실패.
  - `SearchPageTest`: Spotify 실패를 404로 흉내 냈는데, `SpotifyApi`는 403/404 받은 경로를 7일 동안 다시 묻지 않아 뒤의 정답 픽스처가 불리지 않음. 같은 단언 그대로 500으로 흉내 내게 바꿈. 2차(run 48715930896)에서 단위 테스트 923개 모두 통과.
  - CV12: 태그 next-v2.5.0부터 있던 실패(앱은 커버 화면 Canvas 위치 설정을 따르는데 점검은 무대 맨 위를 기대). `claude/project-thread-7higg8`의 3d19d8cb(점검 기대값을 설정값 위치·높이로 바꾼 커밋)를 cherry-pick. 앱 코드 변경 없음.
- YTM 복구 스레드 검토 반영: Spotify를 `track:"제목" artist:"이름"` → "제목 이름" → "제목" 순으로 최대 3번 찾고, 아티스트 표기가 달라도(아이유 / IU) 제목이 같고 길이 차가 3초 안이면 같은 곡(`YtmMatch.spotifyQueries`, `acceptsNamedApart`, `pickAllowingNamedApart`). 길이를 모르면 제목만으로는 받지 않음. 내 기기 곡에도 같은 허용. 검색·핸드오프에서 코루틴 취소는 다시 던져 검색어를 빨리 바꿀 때 "검색 실패"가 깜빡이지 않게. `YtmHandoffTest` 7개 추가(임시 환경 40개 통과).
[실기기]: 한국 가수 곡(예: YouTube Music의 아이유 곡이 Spotify에 IU로 올라 있는 경우)을 Spotify에서 찾아 재생하는지, 검색어를 빠르게 바꿀 때 "검색 실패"가 안 보이는지.
- P3 브랜치 결정 3건(790ff359까지: c03f637c, bb097847, 64f54745, 790ff359)을 다시 merge. 코드 충돌 없음(SirenApp·BrowseHost는 P3만 바꿈, P1·YTM 칩은 안 건드림). `BehaviourTest`는 CV12(위 cherry-pick)와 M4(P3 의도적 변경)가 다른 곳이라 자동 병합. 이 파일만 겹쳐 둘 다 남김.
- CI 최종: run 48719866079(0a6c23c) 재실행에서 단위 테스트 936개·behaviour 828개 모두 통과, APK `siren-2.5.0-b77-0a6c23c.apk`(u1-shots/next). 첫 시도에서 `PregenTest.aBackgroundRunStopsWhenSirenIsInUse`가 1번 실패(19곡 뒤 멈춤, 기대 ≤ 3+WORKERS): 기준 태그 이후 Pregen 코드·테스트 변경 없음, 앞 두 실행은 통과, 여러 작업 스레드가 `busy`를 늦게 보는 타이밍 문제로 보임 → 실패 작업만 재실행해 통과. 테스트는 그대로 둠(따로 고칠 후보).

### 2.5.0 로드맵 결정 3건 반영 (12-11, 같은 스레드, 브랜치 `claude/siren-next-p3-hybrid`)

사용자 답 "1. ㅇㅇ 2. 이어가 3. ㅇㅇ", ♡/＋ 나누는 방식은 "♡ 좋아요, ＋ 플리 추가".

- 이름만 같은 대체 곡(c03f637c): ISRC가 같으면 바로 재생, 이름만 맞으면 시트("이름만 같은 곡이에요", 곡명 · 아티스트, "… 곡으로 재생" / "재생하지 않기")를 띄우고 예일 때만 재생. 닫기·뒤로가기는 아니오. 답을 기다리는 동안 다른 곡으로 넘어갔으면 늦은 예는 무시(`playGen`). `MixedQueue.Backend.confirm`(기본값: 예), `ItemMenu.Ask/asking`, 새 문자열 5개(en/ko/ja).
- 통합 대기열 이어가기(bb097847): 새 저장 항목 `mixed_queue`(설정, 한 줄 형식: 버전·플레이리스트 id·셔플·위치·순서·곡 uri). 곡이 바뀔 때마다 저장, 다른 걸 재생하면 지움. 앱 시작 때 기기 음악을 읽은 뒤 재생하지 않고 되살림: 기기 곡이면 기존 로컬 복원이 보여 준 곡을 ▶로 이어서(위치 포함), Spotify 곡이면 그 곡을 일시정지 상태로 보여 주고 ▶에 처음부터 재생. 플레이리스트가 그사이 바뀌었으면 같은 곡부터 지금 순서로, 곡이 빠졌거나 플레이리스트가 없으면 버림. `PlayRouter.toggle`이 먼저 `mixed.resume()`.
- ♡/＋ 나누기(64f54745): ♡ = 앱 좋아요(모든 소스, Apple Music은 기존 love 그대로), Spotify에는 `SpotifySync`가 모아서 보냄. ＋ = 공용 플레이리스트 시트만(좋아요 안 함, ＋ 아이콘은 늘 ＋). ♡ 채움은 앱 좋아요 기준. Spotify에 이미 있던 좋아요는 ✓용으로 원래 읽던 좋아요 목록을 다 읽은 뒤 한 번만 앱 좋아요 뒤에 붙임(요청 추가 없음, Spotify로 다시 보내지 않음, 설정 `likes_taken_from_spotify`). `SpotifySync`·`LikeQueue` 클래스는 그대로(남은 ♡ 대기분은 LikeQueue가 계속 보냄). ＋ 시트 부제목의 동기화 상태는 이제 앱에서 좋아요한 곡이면 표시. 바꾼 기존 검사: `BehaviourTest` M4(＋가 좋아요하던 동작 → ＋는 시트만, ♡가 좋아요/취소, 의도한 변경).

테스트(같은 임시 환경): 85개 통과(`MixedQueueTest` 24, `UnifiedMatchTest` 6, `UnifiedPlaylistsRestartTest` 5, `LikeQueueTest` 11, `SpotifySyncTest` 39). Compose·`SirenApp`·`PlayRouter`·`LikedSongs`·`BehaviourTest` 변경은 여기서 컴파일·실행 못 함.
[실기기]: 이름만 같은 대체 곡 시트(예/아니오/뒤로가기), 통합 플레이리스트 재생 중 앱 종료 → 다시 열기 → ▶(기기 곡·Spotify 곡 각각, 셔플 켠 상태), ♡로 Spotify 곡·기기 곡 좋아요/취소와 1시간 안에 Spotify 반영, 처음 실행 뒤 Spotify 좋아요가 앱 좋아요로 들어오는지, 플래토 버튼이 하나만 들어가는 좁은 화면에서 ♡가 안 보이는지(＋가 먼저 들어감), 가사 화면 머리의 ＋가 시트만 여는지.

### 2.5.2 리뷰 수정 + 2.5.0 보류 항목 (12-12, 스레드 "Fix 2.5.2 review and held items", 브랜치 `claude/project-thread-ys1lez`, `claude/siren-next-2.5.2` @ bb84ca5b 위)

계획: `/mnt/project-files/next-009-feedback/2.5.2-review-and-fix-plan.md`. 사용자 결정(12-12 10:44 카드): "＋를 예전처럼 되돌리기". VERSION·태그·PR·main 병합은 건드리지 않음.

- R1+R2 (7a62a1f6): ＋ = 바로 좋아요(✓) + 플레이리스트 시트, 시트 첫 줄 "좋아요 취소". ✓는 목록과 같은 한 값(`BrowseModel.checks`). 취소하면 Spotify 좋아요(`LikedSongs.drop`)도 즉시 내림. 계획과 다른 점: `LikedSongs.set`/`LikeQueue`는 남김(예전에 쌓인 좋아요를 보내는 경로, 테스트 있음).
- R3 (cf7552d1): 복원된 공유 플레이리스트 대기열(`MixedQueue.follow`)은 다른 곡이 재생되면 치움 → ⏸/▶가 폰 재생을 시작하지 않음.
- PG1 (38eb2649): 재생바를 제목 72dp 아래로(`BLEED_SEEK_UP` 삭제).
- 레이아웃 (d57d50ff): T1 태블릿 분할 칸 두 열, T3/T4·5 `TABLET_ONE_PANE` 0.5(12-03 "4:6"을 뒤집음), Q1 두 열 여백 16dp 하나·멜트 12dp, Q2, P1/P2 폰 가로 작은 플래토 + 미리보기 상태바 아래로 제한. 448f004c: 폰 가로 작은 플래토에 "제목 · 아티스트"와 ＋(계획의 미정 항목, 분석 기본안).
- TR1+TR2 (82cb60c7), BB1 (0d2e3e36), LB1 (48fc832d): 가사 버튼 줄은 컨트롤이 숨어도 맨 아래에 남고, 그 줄의 터치·메뉴는 플래토를 부르지 않음.
- CA1 + 1번 (4faadebb): 폰 모양 창(PHONE, SHORT_COVER, 그 가로)은 Canvas 실시간 앰비언트 없음(커버 미러, 클립 가장자리 페이드, 플래토 커버 색). 분할 칸(FOLD_SPLIT, TABLET_SPLIT)은 띠 있는 그림을 플래토에 닿을 때까지 키움(한쪽 최대 12 %).
- S1 (3f4509e0) ⋮ "스탠바이 모드", C1 (0ce69b3a) 커넥트 중에도 세션 유지(로컬 유형), L1 (e50d3984) 로그인 창 단계 기록(호스트만) + 다른 로그인 제공자 안내(허용 목록 그대로), R4 (44d61d94) 홈 카드는 멈춘 워시를 블러, 숨쉬는 워시는 그 위 별도 층. 하단바는 여전히 페이지 전체를 블러하므로 숨쉬기 때 다시 그려짐(기기 측정 필요).
- 테스트: 로컬 `:next:testDebugUnitTest`(단위 + behaviour) 1011개 통과, 13 skip. 바꾼 기존 테스트(의도한 동작 변경): BehaviourTest M4·L13·CV1–CV8·T1/T5/T6, LayoutTest(태블릿·두 열·가사 칩), ClassicTest, B68LayoutTest, PlateauRowsTest, LyricsLookupTest m1, WaveLiftTest(PG1로 물결이 이름 아래에서 눌리지 않음). 연결 세션이 생겨 Robolectric 바인드가 없는 샷 테스트 4개에 `noSession = true`.
[실기기]: 계획 "마. 기기 확인 목록" 전부.
- 태블릿 1:2 (72a9cef8, 사용자 12-12 "계속 1:2 연속성으로"): 위 T3의 0.5를 다시 뒤집음. `TABLET_ONE_PANE` = 1/3, 전체 폭 플레이어에서 패널 하나 = 커버 1 : 패널 2, 둘 = 1:1:1, 분할 칸(2/3)에서 가사 = 페이지 | 커버 | 가사 1:1:1. 57849448: S7b 검사 기대값을 칸의 절반으로.
- Apple Music 움직이는 커버 (계획 `/mnt/project-files/next-009-feedback/bitchord-apple-motion-cover.md` M1–M6, 사용자 12-12 "ㅇㅇ 다 추가해"): 33a6108b `art/MotionStore.kt` + `AppleMotion` 추가 함수(공개 앨범 페이지의 정사각 영상 → H.264 1080 이하 한 파일 → 소리 트랙 제거, 앨범 id별 보관, 없음 7일·오류 10분 뒤 재시도). f661dcb1 표시: Canvas 먼저(Canvas가 "없음"이라 한 Spotify 곡과 Apple Music 곡만), 커버 자리·크기·모서리 그대로, 커버 미러와 색 유지, 앰비언트 없음. 설정 > Canvas "Apple Music 움직이는 커버" 스위치(기본 켬, Canvas 끔·Wi-Fi 규칙 따름), ⋮ 커버/영상 전환 동일, 보관 영상 용량·지우기에 포함, 자가 진단 apple motion 줄에 보관 수·마지막 건너뜀. 웹 플레이어 토큰은 어디서도 읽지 않음: 공개 페이지가 없으면 Apple Music 페이지 자체 MusicKit(켜져 있을 때만), Spotify 곡 앨범은 ISRC(그 MusicKit) 또는 iTunes 검색에서 가수·앨범 이름이 둘 다 같을 때만. 조각 여러 개인 재생 목록, 3:4 영상, 로컬 곡은 이번에 뺌. 행동 검사 CV13.
- 테스트(위 두 묶음 뒤): 단위 + behaviour 전부 통과(실패 0).

### b83 피드백 묶음 가 → 2.6.0 (12-12, 같은 스레드, 브랜치 `claude/project-thread-ys1lez`)

계획: `/mnt/project-files/next-009-feedback/b83-round.md`(분석 스레드). 사용자 결정(12-12 13:50 카드) "수정만 먼저 2.6.0 배포": 묶음 가만. 나(앨범 페이지 움직이는 커버, 8 에디터 노트, 9 공용 플리 커버, 2 검색 미리보기)와 다(3 YTM 스트리밍)는 다음 버전.

- 11 (189ffd23): 미디어 세션은 소리가 이 기기에서 나거나 이 기기가 Connect로 보냈을 때만(`SpotifyPlayback.sentAway`). 다른 기기에서 재생 중인 걸 찾기만 한 기기는 세션 없음.
- 10 (58faaca2, bcab2045): 재생 중 넘긴 기기가 "재생 안 함"으로 답하면 2·5·10초에 다시 물음. 다른 Siren 기기로 나갈 때 음질 줄은 AAC 256kbps.
- 12 (efd725f2): 앱으로 돌아오면 출력을 다시 읽고 5초 동안 1초마다 확인. 폰 음악은 `MediaPlayer.setPreferredDevice`(시스템 창 없음), 웹 소스는 MediaRouter2 시스템 경로 전환 먼저(API 34), 안 되면 시스템 전환 창. 고른 기록은 종류만 `EventLogs.output`·자가 진단.
- 1 (f8427322, a98be77c): 올라온 블록은 시간 줄 없음, 음질은 아티스트 바로 뒤(흐리게, 먼저 줄임), 제목 1.0배. 폰 가로는 P2 이전처럼 전체 플래토, 미리보기 대신 한 줄 가사 알약(카드 12dp 위, 37dp, 상태바 + 4dp를 넘으면 줄이고 24dp 미만이면 생략, ♪ / "가사 보기", 누르면 가사). 바뀐 기존 테스트(의도): `LayoutTest.previewEverywhere`(PHONE_SIDE는 알약), P1/P2 테스트 → `phoneOnItsSideRestsOnTheFullCardWithThePill`, `PlateauRowsTest.raisedBlock`.
- 13 (c98c8ef8): 가사 찾는 중에는 미리보기 자리에 "가사 찾는 중…"(누르면 가사창), 가사창은 찾는 중·못 찾음(+ 가사 직접 연결 버튼)에서도 열림.
- 4 (3f0b28a6): 설정 > 디버그 "Canvas 대신 움직이는 커버 우선"(기본 꺼짐).
- 6 + 6b (9d1f1f5a): 앨범면 곡 목록은 미리보기 줄이 그려지는 위치 8dp 위에서 끝나고 마지막 24dp는 흐려짐. 큐·곡 정보·가사가 열리면 즉시 커버로 돌아감.
- 5 + 7 (9d1ec250): 앨범면의 앨범 이름 → 앨범 페이지, 아티스트 이름 → 아티스트 페이지. 플레이어에서 앨범으로 가는 길은 커버 주소를 넘기고, 앨범 페이지는 없으면 곡들의 그림을 씀.
- 테스트: 로컬 `:next:testDebugUnitTest` 단위 1020개 통과, behaviour 전부 통과(새 검사 B83-1, B83-5, B83-6, B83-6b, B83-13, B83-13b).
[실기기]: 계획 문서 끝의 기기 확인 목록.

### b84 피드백 → 2.6.0에 합침 (12-12, 같은 스레드, 브랜치 `claude/project-thread-ys1lez`)

2.6.0 태그 전에 들어온 b84 기기 피드백 세 가지를 같은 버전에 넣음(코디네이터 요청).

- 태블릿 (f4b7cc69): "1:1:1 사라짐, 전체화면 2분할시엔 4:6으로". `PlayerLayout.TABLET_ONE_PANE` 1/3 → 0.4(패널 하나 = 커버 4 : 패널 6), 패널 둘은 그대로 1/3씩. 12-12 "계속 1:2 연속성으로"(72a9cef8)를 사용자가 다시 바꾼 것. 바뀐 기존 테스트(의도): `LayoutTest.tabletSidePanels`(560dp 칸, 반쯤 열린 상태는 4:6과 1/3 사이).
- Canvas (8d12b905): "캔버스 이정도면 좌우 블러넣지 말고 위아래를 잘라". 플래토가 없는 칸(펼친 화면의 커버 칸)에서 세로로 긴 영상이 칸 너비의 `CanvasFit.COLUMN_FILL_AT` 0.75 이상이면 칸 너비로 채우고 위아래를 가운데 기준으로 자름. 플래토 위·한 칸 화면은 그대로 0.92(FILL_AT). 0.75는 내가 정한 값(사용자 스크린샷 ~0.78). 테스트 `CanvasFitTest.aColumnCropsTopAndFootInsteadOfBlurredSides`.
- 시스템 출력 창 (ece228ef): "이 그지같은건 왜 자꾸 뜨는데?". 원인: b83 12번의 대비책이 웹 소스(Spotify/Apple 앱 안 플레이어) 경로 전환을 Android가 막거나 2초 뒤에도 안 바뀌면 시스템 전환 창을 열었음(자가 진단 15:33 "to speaker: not moved, switcher"). 이제 Siren은 시스템 창을 열지 않음: 이미 나오는 곳은 아무 일 없음, 폰 음악은 조용히 전환, 웹 소스는 시스템 경로 전환을 시도하고 막히면 짧은 안내(`output_cannot_switch`, en/ko/ja). 소리 메뉴 "출력 기기 바꾸기"도 Siren 선택 창. `LocalRoutes.showSystemSwitcher` 삭제, `Outputs.Step.SystemSwitcher` → `SystemRoute`. 테스트 `LocalRoutesTest.aRefusedSwitchNeverOpensTheSystemSheet`.
- 자가 진단 12-12 15:33(reports/20261212-153111_next-2.6.0_SM-F956N_up8x): 실패 0, 경고 5(앱 안 플레이어 심박 1초 끊김, Canvas "답 있음·영상 없음", ⏭ 다른 곡, 번역 0줄, 가사 영상 없음). 새 실패 없음.
- 릴리스 노트(074b8674)에 세 가지 반영.

### 2.6.1 (12-12, 같은 스레드): 2.6.0은 787a6569로 게시됨(사용자 "이미게시했어. 2.6.1로 가")

위 b84 세 가지에 더해:
- 번역: 주석 표시 지움(09b2cf52), 번역 없는 영어 줄이 페이지를 자르지 않음(9f543633, yure.me replica), 같은 원문 줄 번역 반복 + 페이지 줄이 살짝 걸친 줄에는 안 붙임(78b7358f), 花占い 사비 테스트(a5bc9edd).
- Apple TTML: Spotify가 일본 곡 제목을 한국어·로마자로 줘서 Deezer 제목 검색이 빗나감 → 아티스트 + 길이 검색(aa168684). Spotify API로 ISRC를 묻지 않는 규칙은 그대로.
- 전환 T1 + T2(dd979d1e, Fable 계획 b84-transitions.md). T3, T4, T6은 다음 빌드, T5는 사용자 확인 필요, T7 재현 못 함.
- 웹 번역 한 차례(WebTop, 4aef592c): 검색 상위 6쪽, 한국어 줄이 가장 많이 덮는 쪽.
- 한 폰의 정식 앱 ↔ 테스트 앱 Connect(2d83c036): 이름 "Siren (…)" / "Siren Next (…)", 같은 폰의 다른 Siren은 재생 중이 아니면 대상이 아님.
- 자가 진단 싱크 출처 집계(d90ecfe9). 출처 삭제는 사용자 결정 대기.
- 테스트: 34d576d4에서 전체(단위 + behaviour) 통과, 그 뒤 lyrics·spotify·selftest 테스트 통과.
- HERO 프레이밍(5fb65658): 두 칸 화면 한 칸(436×750)에서 좁은 영상이 가사 열면 플래토 바닥 기준 404dp 위 정렬, 닫으면 436dp 가운데였음 → 칸 안 Rest(inColumn)는 플래토가 있어도 칸 너비 채우기 규칙을 씀. 한 칸(세로 전체) 화면은 그대로.
- 앰비언트(b4cc1224): 모든 화면에서 실시간 빛 제거. 처음 읽은 프레임들을 평균 한 장으로 만들어 블러 하나. 속도 설정 줄과 문자열 삭제(CanvasLook.follow 값은 첫 페이드 시간에 남음). 폰 모양 창(liveGlow false)은 원래대로 커버 색.

### 애플뮤직 재생 클라이언트 제거 (12-12, Opus 스레드 "Remove Apple Music playback", 브랜치 `claude/project-thread-jjrwae`, `claude/project-thread-ys1lez` @ 787a6569 위)

사용자 12-12 "애플뮤직의 재생 클라이언트 기능을 제거".

- 지움 (eabb2e0c): 숨은 웹 플레이어 페이지(`AppleMusic`, 로그인·쿠키), `ApplePlayback`과 `PlayRouter`의 애플 분기, 애플 홈·보관함·목록·검색(`ApplePages`, `AppleKeep`), 계정 팝업 소스 토글·프로필 카드의 Apple Music, 검색 칩, 내비 소스 아이콘, 소스 배지, 자가 진단의 애플 웹 플레이어·재생 줄, `Source.APPLE`.
- 남김(로그인 없음): ISRC로 찾는 TTML 가사, 움직이는 커버(이제 iTunes 앨범 검색 + 공개 앨범 페이지만. 로그인한 MusicKit 경로는 페이지와 함께 사라짐: Spotify 곡을 ISRC로 앨범에 잇던 길이 없어져 아티스트·앨범 이름이 다르면 못 찾을 수 있음), 아티스트 페이지의 애플 사진·로고.
- 저장된 값: 예전 소스 "apple" → Spotify로 열림, 예전 검색 칩 "apple" → 고른 것 없음, 최근 재생의 애플 장소는 읽을 때 빠짐, "apple:" id는 TrackId가 아님(읽는 곳은 이미 모르는 접두어를 건너뜀). 공용 플레이리스트는 원래 로컬·Spotify 곡만 받아 애플 곡이 없음.
- 문자열 (a90dca1e): 애플 재생에만 쓰던 17개와 `strings_apple_home.xml`을 영·한·일에서 지움. 검색 빈 화면 문구에서 Apple Music 연결 안내 뺌.
- 기능과 함께 지운 테스트: AppleMusicTest(22), ApplePlaybackOrderTest(14), AppleHomeTest(7), UnplugTest.pausesAppleMusicThatPlays, AppleMotionTest.appleSongUsesItsOwnAlbum, AppleMotionTest.musicKitAnswersAreRead. 다른 소스로 옮긴 테스트: SearchScopeTest, SearchPageTest, SettingsTest, BrowseDataTest, MotionStoreTest, CanvasStoreTest, ScrobblerTest, RecentLocalTest. 새 테스트: BrowseDataTest.appleMusicKeptFromBeforeIsLeftOut.
- 테스트: 로컬 `:next:testDebugUnitTest` 단위 976개 통과(첫 실행 실패 2개 = "apple:" id를 쓰던 CanvasStoreTest·ScrobblerTest, 내 변경, 고친 뒤 통과), `behaviourDebugUnitTest` 7개 묶음 전부 통과.
[실기기]: 애플뮤직을 쓰던 폰에서 업데이트 후 앱이 열리는지, 계정 팝업 소스가 내 기기 음악 / Spotify / YouTube Music 셋인지, 검색 칩에 Apple Music이 없는지, 홈 최근 재생에 애플 타일이 없는지, 가사(Apple TTML)와 움직이는 커버가 그대로 나오는지.

### YouTube Music 직접 스트림 재생 (12-12, 브랜치 `claude/project-thread-0tpi08`, `ys1lez` 787a6569 2.6.0에서 시작)

- 사용자 결정 (12-12 13:28 KST, 조정자 질문 "직접 받기 vs 숨은 공식 웹 플레이어"에 "직접받기 bichird 참고"): YouTube Music 곡은 스트림을 직접 받아 재생합니다. `CLAUDE.md` "하지 않는 것"의 "스트리밍 음원 추출"과 12-04 계획(숨은 공식 웹 플레이어), 12-11 `YtmHandoff`("player 요청 없음")를 이 기능에 한해 뒤집는 결정이며, `CLAUDE.md`에 예외로 적었습니다.
- 지킬 선: 재생만(파일 저장 없음, 메모리 재생 버퍼뿐), DRM 형식 건너뜀, 로그아웃 상태(쿠키·토큰 없음), 프록시·VPN 없음, GPL 코드 복사 없음(BitChord의 접근 방식만 참고: 클라이언트별 player 요청, 클라이언트와 같은 User-Agent로 미디어 요청, 작은 범위 단위로 받기).
- 계획: `/mnt/project-files/next-009-feedback/b83-round.md` 3번(Y0 탐침 → Y1 `YtmStream` → Y2 재생 → Y3 연결).
- 커밋: `a185e32d` Y1 `YtmStream`(로그아웃 상태 `player` 요청, ANDROID_VR 1.65.10 → 1.43.32 순, 오디오 고르기 AAC-LC → Opus → HE-AAC, DRM·서명 필요·DRC·더빙 트랙 제외, 주소는 만료 10분 전까지 기억) + `YtmRange`(512 KB 범위로 받기, 2개 앞서 받기, 메모리에 6개까지, 403/404/410이면 주소를 한 번 다시 받음, `*.googlevideo.com` https만), `3f699875` Y0 자가 진단 "youtube music" 칸(클라이언트별 형식 줄, 첫 64 KB를 재생과 같은 방식으로 받아 봄, 주소는 적지 않음), `b618f4f6` Y2 내 기기 음악 플레이어(`LocalPlayback` + MediaPlayer, `MediaDataSource`)가 YTM 곡을 재생(`LocalSong.ytm`, 트랙 id `ytm:<videoId>`, 같은 대기열·세션·출력 선택·음질 줄; `Source.phonePlayer`), `8245d1b9` Y3 검색의 YouTube Music 칩: 누르면 YTM에서 바로 재생, 목록의 다음 곡들이 대기열; 스트림이 없으면 기존 `YtmHandoff`(내 기기 → Spotify)로 대체.
- 새 라이브러리 없음(ExoPlayer·추출 라이브러리 안 씀). 클라우드에서 확인한 것: `www.youtube.com/youtubei/v1/player`가 ANDROID_VR 두 버전 모두 오디오 형식 4개를 평문 주소로 줌(12-12). googlevideo.com은 클라우드에서 막혀 있어 실제 바이트와 재생은 기기에서만 확인됩니다.
- 이번 범위 밖(제안만): 앱을 다시 켰을 때 YTM 대기열 복원(지금은 로컬 곡만 복원), 목록 끝의 YTM 자동 재생(라디오), YTM 앨범·플레이리스트 페이지(앱에 화면이 없음), YTM 곡의 ＋/공용 플레이리스트(`Entry.fromTrack`이 YTM을 받지 않아 ＋는 아무것도 안 함), `VideoOcr`의 player 요청과 클라이언트 목록을 `YtmStream`과 하나로 합치기.
- [실기기] 확인 목록: 자가 진단 "youtube music" 두 줄이 PASS인지 / 검색 YouTube Music 칩에서 곡을 누르면 몇 초 안에 소리가 나는지 / 탐색(앞뒤로 이동) / 다음 곡 / 화면 끄고 5분 이상 재생 / 음질 줄(AAC 130kbps 등) / 출력 전환(버즈 ↔ 휴대폰) / 알림·잠금화면 컨트롤.

### b83 묶음 나 9: 공용 플레이리스트 커버 편집 (12-12, 스레드 "Add cover editing to shared playlists", 브랜치 `claude/project-thread-8jcan7`, `claude/project-thread-ys1lez` @ 787a6569(2.6.0) 위)

계획: `/mnt/project-files/next-009-feedback/b83-round.md` 9번. 사용자 12-12 "공용플리 커버 편집기능 추가", 다른 기능 스레드와 동시에.

- 830bd3d5: `UnifiedPlaylists.Playlist.cover`(JSON `cover`). 비면 첫 곡 그림(예전 그대로). 사진은 `files/covers/<id>.jpg`(폰 앨범 커버와 같은 폴더, LocalArt가 읽는 유일한 `file://` 폴더라 허용 범위를 넓히지 않음), 키는 `file://…?v=<시각>`이라 바꿀 때마다 메모리 캐시가 새로 읽음. 곡 그림은 이 플리 곡들의 그림만 고를 수 있음. 기본으로 되돌리기·곡 그림 고르기·플리 삭제 때 사진 파일도 지움. 다시 시작했을 때 파일이 없으면 첫 곡 그림. 커버를 읽는 곳은 모두 `coverArt()` 하나(목록 줄, 상세 헤더, ⋯ 시트, 추가 시트, 공용 플리 재생 컨텍스트).
- 6f901ea9: `playlist/CoverImage.kt`: 시스템 사진 선택기 결과를 줄여 읽고(짧은 변 1024 이상 유지) 가운데 정사각형, 1024px 이하 JPEG 90, 임시 파일 뒤 교체. 권한·라이브러리 추가 없음.
- b1862c19: 상세 페이지 ⋯ > "커버 변경" 시트: 사진에서 고르기 / 곡 커버에서 고르기(가로 줄, 고른 것은 테두리) / 기본 커버로 되돌리기(고른 게 있을 때만). 문자열 en/ko/ja.
- 정하지 않은 것: 자르기 위치는 가운데 고정(사용자가 영역을 옮기는 편집기는 없음). 설정 백업에는 공용 플리 자체가 들어가지 않으므로 사진 파일도 없음.
- 테스트: 로컬 `:next:testDebugUnitTest` 단위 전부 통과(새 `UnifiedPlaylistsCoverTest` 10, `CoverImageTest` 5, `SharedCoverSheetTest` 1), behaviour 전부 통과.
[실기기]: 공용 플리 ⋯ > 커버 변경 > 사진 고르기 → 목록·상세·⋯ 시트 커버가 바뀌는지, 곡 커버 고르기, 기본으로 되돌리기, 플리 삭제.

### b83 묶음 나 7·8 + 앨범 페이지 디자인 (12-12, 브랜치 `claude/project-thread-u8qc78`, 2.6.0 `787a6569` 위)

계획: `/mnt/project-files/next-009-feedback/b83-round.md` 7(앨범 페이지 움직이는 커버, 정사각만), 8(Apple Music 앨범 소개). 사용자 12-12 "움직이는 커버 안옴. 앨범창 디자인"(Apple Music 폰·폴드 울트라 앨범 페이지 스크린샷).

- 7 (16f3f6c8, 2afb0b2d): `MotionStore.followPage`/`pages` — 앨범 페이지 키(`page:` + 앨범 uri)로 Apple 앨범을 찾아 곡과 같은 파일(앨범당 하나)을 씀. Spotify 앨범은 아티스트 + 앨범 이름이 같을 때만, Apple 카탈로그 앨범은 id. 설정(Canvas 끔·Wi-Fi만·"Apple Music 움직이는 커버")을 그대로 따름. 플레이어가 페이지를 덮으면 멈춤(`LocalPagesCovered`).
- 8 (6b376d4b, 2afb0b2d, 8a8ce538): `AppleMotion.pageNotes` — 공개 앨범 페이지(`?l=` 기기 언어)에서 `editorialNotes`{short, standard}(Apple Music API의 문서화된 이름), 없으면 `modalPresentationDescriptor.paragraphText`(웹 페이지 이름, 실제 페이지로 확인 못 함), 그래도 없으면 Apple 페이지의 MusicKit `albums/{id}`. 웹 플레이어 토큰은 쓰지 않음. `AlbumNotes`가 Apple 앨범당 보관(30일, 없음 7일, 오류는 10분 뒤 재시도). 앨범 찾기는 움직이는 커버 기록과 공유(`MotionStore.appleAlbum`, 한 번에 하나). 두 줄 + "더 보기" → 전체는 시트("Apple Music 앨범 소개"). Apple 앨범 목록 페이지에도 노트만. 자가 진단 `apple notes:` 줄은 키 이름과 글자 수만(본문 없음).
- 원인 수정 (bdb78459, 사용자 "움직이는 커버 안옴" Mercury): Spotify 곡의 아티스트 줄은 모든 아티스트("Imagine Dragons, JID, Arcane, League of Legends")라 Apple 앨범 아티스트와 같지 않았음. 검색은 첫 아티스트로, 비교는 전체가 같거나 첫 이름이 같으면(`AppleMotion.sameArtist`).
- 앨범 페이지 디자인 (사용자 "앨범창 디자인"): `AlbumHead` — 페이지를 커버 색으로(`ArtistLook` 규칙). 좁은 페이지: 커버를 위 가장자리까지 가득(움직이는 커버 그 위), 둥근 뒤로·공유·⋮, 가운데 제목·아티스트·장르·연도, 셔플 · 짧은 재생 · ＋(공용 플레이리스트에 모두 추가, 예전 ⋯), 노트, 얇은 선, 곡 줄 사이 얇은 선(앨범 아티스트와 다른 곡만 아티스트 표시). 넓은 페이지(600dp부터, 아티스트 페이지와 같은 규칙): 커버 왼쪽, 제목·아티스트·장르 연도·노트·버튼 오른쪽, 곡 줄에 아티스트 칸과 길이. 재생·셔플이 화면 폭 전체로 늘어나던 것 없어짐. 플레이리스트·쇼 페이지는 그대로. "디스크 1" 머리는 곡에 디스크 번호가 없어 넣지 않음.
- 테스트: MotionStoreTest(+2), AppleMotionTest(+6), AlbumNotesTest(3), BehaviourTest B83-7·B83-8, AlbumPageTest/AlbumPageWideTest(그림: `build/outputs/ui-screens/album_*.png`, behaviour JVM).
- 새 배치에 맞춰 측정 위치만 옮긴 기존 검사(같은 의도): ArtistPageTest A6(커버 아래 페이지 색), BehaviourTest S14(머리 위치를 커버에서; 머리는 플레이어가 열리는 동안 끝 폭으로 한 번만 배치 — 넓은 머리 커버 크기가 끝에서 바뀌던 것 수정), B4(목록을 한 번 내린 뒤 누름: 폴드 커버 화면에서 곡 줄이 펼친 하단바 밑에 있었음), B83-8(노트 클릭 동작). 전체 unit + behaviour 통과.
[실기기]: Mercury 플레이어와 앨범 페이지에 움직이는 커버, 노트가 뜨는지(안 뜨면 자가 진단 `apple notes:`·`apple motion:` 줄), 앨범 페이지 폰·폴드 울트라 펼침 모습, 플레이어를 열면 앨범 페이지 영상이 멈추는지.

### 2.7.0 통합 (12-12, 브랜치 `claude/siren-next-2.7.0`, 2.6.1 `a6c1e859`에서)

사용자 12-12 "버전 꼬였네" → "ㅇㅇ": 2.6.1은 따로 내지 않고 2.7.0 하나로. 병합 순서(조정자): 검색 미리보기 c5h8e9 @ c44f6eab, Apple Music 재생 제거 jjrwae @ 261f998d, YTM 직접 스트림 0tpi08 @ 14fd0bd6, 공용 플리 커버 8jcan7 @ 89470b1b, 앨범 페이지 u8qc78 @ f64fc592.
- 충돌 정리: 검색 미리보기의 Apple 줄(PeekApple, SearchPeek.apple)은 Apple 재생과 함께 지움. YTM 쪽 AppShell의 playApple/signIn/startApple, 대기열 규칙의 Source.APPLE 지움. 앨범 페이지: ApplePages 삭제 유지, `AppleMotion.album(artist, album, country)`(Apple 곡 id 경로 없음) + 첫 아티스트 검색·sameArtist 유지, 앨범 소개는 공개 페이지만(MusicKit 대체 경로와 `notesIn`·그 테스트 삭제), 자가 진단은 apple notes 줄만 남기고 웹 플레이어 줄 없음, MotionStoreTest 새 앨범 페이지 테스트는 Canvas 없는 Spotify 곡으로.
- 웹 번역의 맨 주석 표시(`*`, `※`, `†`, `(주1)`, `¹`) 제거(11a26761, 168e1ebc; 사용자 風神 "여기도 주석 딸려옴"). 라틴 단어 안의 별표(f*ck)는 그대로.
- 風神 번역 누락(사용자 12-12 "누락", Apple TTML + pepperminto.tistory.com): 誰よりも·ジリジリ·トクトク·喉元つたって만 번역 없음. 원인은 Pairs.overlay가 아니라 웹 페이지 읽기(WebPage.extractPairs): 누구보다도·찌릿찌릿·콩닥콩닥처럼 일본어에도 있는 음절로만 된 짧은 번역을 koreanScore < 0.12로 발음 줄로 보고 그 줄을 통째로 버림. 이제 원문 가나의 한글 소리(Pairs.kanaSound, 60% 이상 겹치면 발음 줄, SOUND_SHARE 내 숫자)로 먼저 판단하고, 가나가 2음절 미만이면 예전 규칙. 報われていたい / はず…는 페이지 자체가 "보답 받고 싶었을-" / "-거야..."로 나눠 둬서 문제없었음.
- 같은 김에 overlay: 맞출 때 가타카나를 히라가나로 읽고(ジリジリ ↔ じりじり), 찾은 두 페이지 줄 사이에서 못 찾은 페이지 줄은 그 사이 번역 없는 Apple 줄에 순서대로(개수가 같을 때만, 2줄까지). 여러 Apple 줄이 한 페이지 줄이면 기존 TR1(한 줄로 합침, 안 되면 각 줄에 번역) 그대로. 테스트: PairsOverlayTest 風神 3개 + 빈 줄 추측 금지 1개.
- 風神 마지막 줄 "はず…だから" 번역 없음(b92, 사용자 12-12 "맨막줄 잘림"): 블로그가 마지막 줄 번역 뒤에 바로 자기 한글 글(공감·구독하기·출처·#태그)을 붙이면 한글 줄이 세 줄 이어져서 extractPairs가 그 줄을 통째로 버림. 이제 "출처·번역…"으로 시작하는 줄과 #태그 줄은 번역 줄로 세지 않고, 세 줄이 이어지면 그 페이지에서 흔한 개수(1 또는 2)만 그 줄의 것으로. 테스트 PairsOverlayTest.fujinLastLineKeepsItsTranslationBeforeThePagesOwnText. 블로그 원문은 클라우드에서 못 열어 원인은 추정(네이버 검색 미리보기에 "거야, 그러니까 출처..."처럼 끝에 붙은 글이 보임).
- SharedCoverSheetTest: 전체 실행에서 1개 실패(혼자 돌리면 통과) → 다른 페이지 테스트처럼 behaviour JVM에서 실행(59e1abc7).
- 노트: docs/release-notes/next-v2.7.0.md(2.6.1 내용 포함).

### 잠금 화면 가사: 줄마다 앨범아트가 다시 그려짐 (12-12, 브랜치 `claude/project-thread-iyle9j`, 2.7.0 `26298e95`에서)

사용자 12-12 17:34 KST(2.6.1): "가사 바뀔때마다 앨범아트가 다시 로딩됨".
- 앱 쪽 확인: `StorePlayer`는 줄이 바뀌어도 같은 그림 주소(`artworkUri`, `#song=` 앞)와 같은 곡 id를 보냄 → 곡 바뀜 없음. Media3 1.11.1 `MediaSessionLegacyStub.updateMetadataIfChanged`는 세션의 `CacheBitmapLoader`에서 같은 주소에 같은(이미 끝난) 결과를 받아 같은 Bitmap을 바로 붙임(그림 없는 중간 단계 없음). 알림 큰 아이콘도 같은 캐시.
- 원인(시스템): AOSP SystemUI `MediaControlPanel.bindPlayer`가 `bindSongMetadata`(제목·아티스트·explicit 셋)가 바뀌면 `isSongUpdated = true`로 보고 `bindArtworkAndColors(updateBackground = true)` → 같은 그림이라도 333 ms 크로스페이드로 다시 그림(android14/15/16-release, main 모두 같음). 가사를 아티스트 자리에 넣는 한 줄마다 "새 곡"으로 취급됨. 삼성 One UI 잠금화면 코드는 볼 수 없어 같은 방식으로 추정.
- 앱에서 막을 방법 없음(제목·아티스트 말고 카드에 보이는 글자 칸이 없음). 대안(제안만): 가사를 미디어 카드가 아닌 별도 조용한 알림으로.
- 테스트: `StorePlayerTest.aNewLyricLineKeepsTheSameArtAndTheSameSong`(줄 바뀜·빈 줄·기기 음악 키에서 그림 주소·곡 id 같음, 곡 바뀜 이벤트 없음).
- 전환 뒤 가사 리프레시(사용자 12-12 "업데이트하고 전환시 가사 리프레시?", b87 녹화, 폴드 울트라 안쪽 분할 ↔ 전체, 가사 열림; 스레드 "Stop lyrics refreshing on transitions"): 원인은 Fable 계획 T4 그대로. 분할은 커버 화면 크기, 전체는 메인 크기(L12)라 끝에서 글자 크기가 바뀌고, 가사 라이브러리가 같은 가사를 다시 준비하는 동안 장면이 null이 되어 칸이 비고(번역 줄까지), 그 뒤 줄이 프레임마다 하나씩 다시 나왔다. 수정: vendor/lyrics-ui `rememberLyricsScene`이 같은 가사의 새 장면이 준비되고 보일 줄의 래스터가 만들어질 때까지 지금 장면을 유지, 한 프레임에 바꿈(엇갈림 없음). 가사 찾기·고르기(Apple ISRC, 웹 순위, miss 캐시)는 곡이 바뀔 때만 돌고 배치 변경과 무관함 확인. 레이아웃의 `lyricsView`는 쉬는 상태에서도 같은 상자라 상자 크기 변화는 없음. 새 검사 BehaviourTest LT1(분할 창마다 양방향, 이동 중과 끝난 뒤 0.8 s 프레임마다 가사 글자 양): 수정 전 4개 중 3개 실패(0 프레임 연속, 0↔362 깜빡임), 수정 후 통과. 남은 것: 끝에서 크기는 한 프레임에 바뀜(설정한 두 크기가 다를 때), 두 칸 전체 화면에서 줄 합성이 SrcOver→Plus로 바뀌는 작은 밝기 차, 이동 중 커버가 가사 밑을 지나며 글자가 옅어 보이는 것(T5, 사용자 결정 대기).

### YouTube Music 메인 소스 모드 — 핵심 (12-12, 스레드 "Build full YouTube Music mode", 브랜치 `claude/project-thread-n5aif5`, `claude/siren-next-2.7.0` 26298e95 위)

사용자 12-12 "그거 해달라고 3만년 말하는데": 소스 토글에서 YouTube Music을 고르면 YTM 클라이언트가 됨. 사용자 "작업 병렬 스레드화" → 핵심(이 스레드) + 홈·탐색(c1hw1a) + 앨범·플레이리스트·아티스트 페이지(qehpi8) + 라디오·대기열 복원·좋아요(mhsswv). 계획 `docs/YTM_MODE.md`.

- ce83d373 K1: 클라이언트 하나 `Ytm.catalog`(`YtmCatalog` + `auth` 훅), `YtmAuth`(쿠키는 `SecureVault` `ytm_cookie`, SAPISIDHASH 헤더), `YtmLibrary`(좋아요 곡·플레이리스트·앨범·아티스트, 계정 이름·사진, 플레이리스트에 추가·새로 만들기), `Ytm.item`/`Ytm.ytmItem`(BrowseItem 타입 ysong/yvideo/yalbum/yartist/yplaylist, uri `ytm:<id>`). 허용 목록: search, browse, next, music/get_queue, like/like, like/removelike, browse/edit_playlist, playlist/create, account/account_menu. `player`는 여전히 없음(스트림은 `YtmStream`, 로그아웃 상태). `YtmParse.continuation`이 새 형식(`continuationCommand.token`)도 읽음.
- 6f3e08ed K2+K3: `YtmLogin`(Google 로그인 페이지를 전체 화면 WebView로, https Google/YouTube만, UA의 "; wv" 제거, 로그아웃 때 Google/YouTube 쿠키만 지움), 계정 카드·홈 아바타(이름·사진), 설정 > 계정 > YouTube Music(로그인·로그아웃), `openItem` YTM 분기, 보관함 탭과 목록 탭(좋아요 곡·플레이리스트·앨범·아티스트)이 소스 YTM일 때 계정 보관함을 같은 행으로(`YtmLibraryPages`).
- 바꾼 기존 테스트(의도): `YtmCatalogTest`가 `next`를 막힌 요청으로 검사 → 이제 허용, `player`는 그대로 막힘. 새 `YtmAccountTest` 6개.
- 테스트: 로컬 `:next:testDebugUnitTest` 1043개 통과.
- 새 라이브러리 없음. GPL 코드 복사 없음.
[실기기]: 계정 팝업 YouTube Music 카드 → Google 로그인 → 창이 닫히고 이름·사진 / 앱 재시작 후 로그인 유지 / 보관함 4목록이 YouTube Music 앱과 같은지 / 곡 재생·화면 끄고 계속 재생 / 설정에서 로그아웃 후 Spotify 로그인 그대로인지 / Google이 WebView 로그인을 막는지(막으면 알려 주기).

### YouTube Music 홈·탐색 (12-12, 스레드 "Build YouTube Music home and explore", 브랜치 `claude/project-thread-c1hw1a`, `claude/project-thread-n5aif5` @ 7eda60f2 위)

- 소스가 YouTube Music이면 홈·탐색 탭이 YTM 자체 화면(`browse/YtmHome.kt`)을 보입니다. 갈림은 BrowseHost 한 줄(`ytm && YtmHome.root(tab)`), 무드·장르·칩 상세는 `Route.Listing` kind `ytmfeed:<browseId>|<params>`.
- 홈: 홈 칩(무드 필터: FEmusic_home + params, 팟캐스트 칩 제외) → 선반들. 빠른 선곡처럼 곡이 목록 행으로 오는 선반은 TrackColumns, 나머지(믹스·앨범·플레이리스트·아티스트·뮤비)는 홈의 Rail+CoverCard. 끝에 닿으면 continuation 다음 페이지. 곡 탭 = 그 선반의 곡들로 `a.playYtm`, 앨범/플레이리스트/아티스트 탭 = `m.openItem(Ytm.item(y), a)`(코어 스레드의 페이지 라우트).
- 탐색: 분위기·장르 그룹(FEmusic_moods_and_genres; 응답이 없으면 홈 칩으로 대신) = GradientTile, 그다음 탐색 선반(최신·인기·새 뮤직 비디오)과 차트(FEmusic_charts, formData = 폰 국가) 선반을 탐색의 번호 제목 + SmallCard로. ExploreTitle/SmallCard는 Explore.kt에서 internal로 꺼내 같이 씀(한 구현).
- 데이터: `ytm/YtmFeed.kt` — YtmFeedParse(선반 종류: carousel / immersive / musicShelf / grid 버튼 / continuationItem, 팟캐스트·tastebuilder·카드 선반 제외), YtmFeeds(home / more / explore / page, 모두 `Ytm.catalog.call("browse")`·`more("browse")`만 씀), YtmKeep(cache/ytm_keep, 계정별 키, 로그아웃 시 `YtmAuth.signOut`이 비움). 홈이 얇으면(음악 선반 3개 미만: 로그아웃 새 방문자) 최신 음악·차트 선반으로 채움.
- 공용 변경: `BrowseItem.isArtist`가 `yartist`도 포함(YTM 아티스트도 둥글게, 아티스트 페이지로). YTM 레일은 커버 확대 없음(확대 레일은 사용자가 정한 세 개뿐, HomeMotionTest).
- 실제 응답 확인(12-12, 클라우드 = 미국 IP, 로그아웃): 홈 = 팟캐스트 선반 + 취향 카드 + 무드 칩뿐, FEmusic_moods_and_genres 404, FEmusic_new_releases_albums 404, 차트 KR = 동영상 차트·인기 아티스트. 픽스처 feed_home_signedout / feed_explore / feed_charts는 그 응답을 줄인 것, 로그인 홈·무드 페이지 픽스처는 같은 모양으로 만든 것.
- 테스트: YtmFeedTest 14개 추가, 전체 `:next:testDebugUnitTest` 통과. [실기기] 확인 필요: 한국 로그아웃 홈에 선반이 얼마나 오는지, 로그인 홈(빠른 선곡·믹스), 칩 전환, 무드 타일 → 상세, 홈 끝 스크롤 다음 페이지, 곡 탭 재생, 앨범·아티스트 탭 → 페이지.

### YouTube Music 모드 — 앨범·플레이리스트·아티스트 페이지 (12-12, 스레드 "Build YouTube Music album and artist pages", 브랜치 `claude/project-thread-qehpi8`, `claude/project-thread-n5aif5` 7eda60f2 위)

`docs/YTM_MODE.md` "페이지" 몫. 클라이언트는 핵심 스레드의 `Ytm.catalog` 하나(browse만), 항목은 `Ytm.item`(`yalbum`·`yplaylist`·`yartist`, 곡 `ysong`/`yvideo`, uri `ytm:<id>`).

- 페이지는 새로 그리지 않고 기존 것을 씀(요소마다 구현 하나): YTM 앨범 = Spotify 앨범과 같은 `DetailPage` → `AlbumBody`/`AlbumHead`(2.7.0 Apple 스타일), YTM 플레이리스트 = 같은 목록 페이지, YTM 아티스트 = 같은 `ArtistPage`(헤더 사진·Apple 사진/로고 흐름 그대로, 인기곡, 최신 발매, 앨범·싱글 레일, 디스코그래피, 비슷한 아티스트, 소개). 데이터만 `YtmPages`(`browse/YtmPages.kt`)가 InnerTube browse 답에서 채움.
- 앨범: 헤더의 제목·아티스트(strapline)·연도·커버(1080px로), 곡에 번호·앨범·아티스트 id. 플레이리스트는 `VL` + id로 읽음. 아티스트: 곡은 "노래" 목록 선반에서(답에서 먼저 오는 동영상 캐러셀이 아님, `YtmParse.parseDetail` 수정), 그 선반 제목의 "모든 노래" 재생목록을 뒤에서 20곡까지 읽어 인기곡으로, 싱글 선반("싱글"/Singles/EP)이나 카드 종류로 앨범/싱글 구분, 최신순, "팬들이 좋아할 만한" 아티스트, 설명을 소개 카드로. 팔로우(구독)는 Spotify 것이라 YTM 아티스트에는 버튼 자리만 비움. ⋮(Spotify 항목 메뉴)·＋는 YTM 페이지에 없음(＋는 재생 연결 스레드 몫). 공유는 music.youtube.com 주소.
- 재생: 재생·셔플·행 탭 → `a.playYtm(곡들, i, 페이지 uri, 제목)` → `LocalPlayback`이 YTM 앨범/플레이리스트/아티스트를 재생 출처(ContextKind)로 표시. 곡에 앨범·아티스트 id를 실어(`LocalSong.ytmAlbum`/`ytmArtist` → `Track.albumId`/`artistId`) 플레이어의 아티스트 탭(플래토)과 커버 뒷면 앨범(이름·아티스트 탭, 곡 탭 재생)이 YTM 페이지로. 곡 정보는 YTM 아티스트 id를 Spotify에 묻지 않음.
- 검색의 YouTube Music 칩: 아티스트·앨범·플레이리스트 줄을 곡 위에(누르면 위 페이지). 홈 스레드와 정한 진입점 `BrowseModel.openYtm(YtmItem)`(= `openItem(Ytm.item(it))`).
- 읽은 페이지는 이번 실행 동안 메모리에 40개(다시 열면 바로 그리고 뒤에서 다시 읽음). 메인 스레드에서 묻지 않음(`rememberLoaded`의 첫 값은 메인 스레드에서 load를 부르므로 YTM에는 쓰지 않고 `rememberYtmPage`).
- 테스트: `YtmPagesTest` 9개(앨범 머리·번호·id, 다시 열기, 아티스트 노래 선반·사진·소개, 앨범/싱글 최신순·비슷한 아티스트, 모든 노래 목록 한 번만, VL id, 연도·종류·카드 아티스트·그림 크기, 공유 주소, 소개 글), `AlbumPageTest`/`AlbumPageWideTest`에 YTM 앨범 그림 2개(`album_ytm_narrow.png`, `album_ytm_wide.png`: 같은 머리, 헤더의 아티스트, 재생 → YTM 곡 4개·앨범 uri). 픽스처는 InnerTube 모양으로 손으로 씀: 클라우드에서 `www.youtube.com/youtubei/v1`(WEB_REMIX)은 답하지만 이 지역에는 노래·앨범이 없음(동영상·재생목록만), `music.youtube.com`은 막힘.
- 범위 밖(제안): 긴 플레이리스트 다음 페이지(지금 첫 답의 곡만, 보통 100곡), 아티스트 전체 디스코그래피 페이지(지금 선반의 카드만), YTM 아티스트 구독, 동영상 선반.
[실기기]: 검색 YouTube Music 칩 → 아티스트(예: Vaundy) 페이지에 사진·인기곡·앨범·싱글·비슷한 아티스트가 나오는지 / 앨범을 열면 커버·제목·아티스트·연도·곡 번호 / 재생·셔플·곡 탭이 YTM으로 재생되고 재생 중 표시에 앨범 이름 / 플레이리스트 페이지 / 플레이어에서 아티스트 이름 탭, 커버 뒷면의 앨범·아티스트 탭이 YTM 페이지로 / 공유가 music.youtube.com 주소.

### YouTube Music 메인 소스 모드 — 재생 연결 (12-12, 스레드 "Add YouTube Music radio and queue restore", 브랜치 `claude/project-thread-mhsswv`, `claude/project-thread-n5aif5` @ 7eda60f2 위)

범위: 목록 끝 자동 재생·곡 라디오, 재시작 후 YTM 대기열 복원, YTM 곡 ＋/좋아요, 화면 꺼짐 재생·스트림 주소 재해석. 요청은 모두 `Ytm.catalog` 하나로(핵심 스레드 요청).

- `ytm/YtmRadio.kt`: InnerTube `next`(`playlistId` = `RDAMVM` + 곡 id, 이어서는 `Ytm.catalog.more("next", token)`). 행은 제목·아티스트(채널 이름의 " - 주제/Topic" 뗌)·앨범 링크·길이·사진. 재생 불가 행·자동 믹스 미리보기는 뺌. 응답 모양은 12-12 www.youtube.com으로 확인(music.youtube.com은 클라우드에서 막힘), 픽스처 `next_radio.json`/`next_more.json`.
- `LocalPlayback`: `radio` 훅. YTM 목록의 마지막 곡이 시작되면 바로 다음 곡들을 물어 대기열 뒤에 붙임(대기열에 미리 보임, 이미 있는 곡 빼고 25곡까지). 붙은 곡이 재생되면 `ContextKind.AUTOPLAY`("다음 자동 재생"). 조건: 대기열 ∞(pref `autoplay`) 켜짐, 반복 꺼짐, 공용 플레이리스트 재생 중 아님(`foreign`), 파일 곡 아님. 답이 오기 전에 목록이 끝나면 멈춰 있다가 답이 오면 첫 곡 재생. 새 목록을 틀면 늦은 답은 버림.
- 곡 라디오: 플레이어 ⋮ "곡 라디오로 이동"(YTM 곡일 때, 기존 문자열 `radio_song`) → 지금 곡은 계속 재생, 뒤가 라디오로 바뀜, 이름 `ytm_radio_name`("%s 라디오", en/ko/ja), 장소 키 `ytmradio:<id>`(PLAYLIST). 끝 2곡 전에 다음 페이지. `PlayRouter.playYtmRadio`.
- 대기열 복원: 저장 id에 YTM 곡은 `y:<videoId>`, 곡 정보(제목·아티스트·앨범·길이·사진·자동 재생 여부)는 pref `lq_ytm`(JSON). 재시작 때 파일 곡과 함께 같은 순서로, 일시정지 상태·위치 그대로. ▶이면 스트림을 새로 열어 그 위치부터.
- ＋/좋아요: `UnifiedPlaylists.Entry`에 `SRC_YTM`(uri `ytm:<id>`, `phone` = 파일 또는 YTM). 공용 플레이리스트·앱 좋아요에 YTM 곡이 들어가고 재시작 뒤에도 남음(예전에 지워진 YTM 소스 항목도 영상 id가 온전하면 다시 살림). 공용 플레이리스트 재생 중 YTM 곡은 `MixedQueue` → `Backend.playYtm`(이 폰 플레이어). `YtmLikes`: 앱 좋아요가 YTM 곡이면 YTM 로그인 상태에서만 `like/like`·`like/removelike`(못 보낸 것은 pref에 두었다가 다음에), 로그아웃이면 앱 좋아요만. Spotify 일괄 전송은 그대로(YTM uri는 원래 안 보냄).
- 화면 꺼짐·주소 만료: `YtmRange` 앞당겨 받기 4조각(약 2분)·보관 8조각(4 MB), 만료 1분 전이면 미리 새 주소, 403/404/410이면 다시(마지막 요청 1분 넘었으면 여러 번, 같은 itag로: `YtmStream.resolve(itag=)`), 네트워크 오류는 0.4 s·0.8 s 쉬고 다시, 읽을 때 실패한 조각은 한 번 더(거절·짧은 응답 제외). `LocalVoice.openYtm`은 재생 중 Wi-Fi 잠금(gapless로 넘어간 곡도). 곡 중간에 스트림이 끊기면 그 위치에서 한 번 다시 열기(두 번째면 파일처럼 다음 곡).
- 계정 헤더는 `player` 요청에 안 보냄(그대로).
- 새 라이브러리 없음. GPL 코드 복사 없음.
[실기기]: YTM 앨범/검색 목록 끝까지 듣기 → "다음 자동 재생"으로 이어지는지 / 곡 ⋮ "곡 라디오로 이동" / YTM 곡 재생 중 앱 강제 종료 → 다시 열면 같은 곡·위치에서 일시정지 / 화면 끄고 30분 이상 재생(Wi-Fi·LTE) / 일시정지 6시간 뒤 ▶ / YTM 로그인 상태에서 ＋ → YouTube Music 앱 좋아요에 보이는지 / 공용 플레이리스트에 YTM 곡 넣고 재생.

### 2.8.0 테스트 빌드: YouTube Music 메인 모드 (12-12, 브랜치 `claude/siren-next-2.8.0`, 2.7.0 `4a7f43e5` 위)

코디네이터 요청 순서로 합침: n5aif5 @7eda60f2(핵심), c1hw1a @781a2ad1(홈·탐색), qehpi8 @bf45894e(앨범·아티스트 페이지), mhsswv @c8a93510(라디오·대기열 복원·좋아요).
- 충돌(코드): `LocalSong.ofYtm(YtmItem)`(mhsswv)이 페이지 스레드의 albumId·artistId도 넘김. `AppShell.playYtm`은 페이지의 placeUri/placeTitle 서명을 유지. `LocalPlayback.contextOf`(mhsswv)의 마지막 갈래가 `placeKind`(페이지: 기기 앨범 / ytm 앨범·플레이리스트·아티스트)를 씀, 라디오 키는 그대로 PLAYLIST.
- 전체 테스트 1111개 실패 0, behaviour FAIL 0. VERSION 2.8.0(2.7.0은 따로 태그; 이 브랜치는 그 다음).
[실기기]: Google WebView 로그인 / KR 로그아웃·로그인 홈 / 아티스트·앨범 열기와 재생 / 자동 재생 라디오 / 대기열 복원 / 화면 꺼짐 30분 / ♡ → YTM.

### BitChord에서 가져온 네 가지 (12-12, 스레드 "Add BitChord-inspired touches to Siren Next", 브랜치 `claude/project-thread-ir1cdv`, 2.7.0 `4a7f43e5`에서)

사용자 12-12 "ㄱㄱ"(BitChord 분석 결과 적용). BitChord는 GPL-3.0이라 코드는 보지 않고 분석 메모의 방식·수치만 참고해 새로 씀.
1. 키 없는 Google 기계 번역 엔진 `gweb`(설정 > 가사 > 번역 엔진 "Google 번역 (키 없음)", 기본 꺼짐): `translate.googleapis.com/translate_a/single`에 폼 POST(client=dict-chrome-ex, sl=auto, tl=앱 언어 ko/ja/en, dt=t), 줄마다 뒤에 `\n` + U+E000 + 4자리 번호 + U+E001 + `\n`. 한 번에 3,500자, 두 묶음씩 동시에, 전체 12 s. 답은 root[0][i][0]을 이어 표시에서 나눔(닫는 표시가 U+E000으로 와도 받음), 줄 수가 다르면 그 묶음 전체를 버림. 이미 앱 언어인 줄은 보내지 않음. 엔진 호스트 허용 목록(`MachineTranslate.HOSTS`, https만, 리디렉션 없음). 동기 가사가 먼저 보인 직후 기계 번역 줄을 얹어 보여주고(`LyricsStore.earlyMore`, 출처 시트 "Google 기계 번역"), 웹 번역 찾기는 번역 없는 가사로 계속해 끝나면 사람 번역이 그 줄을 대신함(끝난 뒤 늦게 온 기계 번역은 덮지 않음). `TransMemory`는 엔진별 키. 키 쓰는 엔진(DeepL 등)은 할당량 때문에 먼저 보여주기를 하지 않음.
2. 햅틱(`ui/Haptics.kt`, 의미별 한 곳): 재생/일시정지(플레이트와 하단 바), 곡 넘기기(버튼·커버 스와이프·하단 바 스와이프), 좋아요(＋), 하단 바 탭 바꿈, 분할 핸들 자리잡기(태블릿 3분할선, 전체 ↔ 분할). 시스템 짧은 클릭(`performHapticFeedback`, 전역 설정 무시 플래그 없음 → 휴대폰 "터치 진동" 끄면 안 남). 미디어 키·원격 조작에는 없음. 검사 BehaviourTest P5H.
3. 스켈레톤 로딩(`browse/Skeleton.kt`): 페이지 스피너를 실제 줄과 같은 패딩·그림 크기·글자 스타일의 회색 자리로 바꿈(곡 줄, 라이브러리 카드, 목록 줄, 앨범 곡 줄, 발매 레일, 홈 최근 타일). 빛 지나감 1.4 s는 그리기에서만 읽어 재구성 없음, 시스템 애니메이션 끄면 멈춤. 시트 안 56dp 스피너(ItemSheet, 공용 플레이리스트)는 그대로. 검사 `SkeletonTest`(진짜 줄과 높이 같음, 밝게·어둡게).
4. 곡 바뀐 뒤 앞 곡 준비 늦추기(`playback/SongStages.kt`): 확인해 보니 Next는 곡이 바뀌면 지금 곡·앞 곡 그림/미러, 앞 곡 가사, 아티스트 페이지를 한꺼번에 요청했음(나눠 하는 것 없음). 이제 지금 곡과 바로 다음 곡은 즉시, 그다음 곡들의 커버·미러는 0.6 s 뒤, 앞 곡 가사 찾기와 아티스트 페이지는 1.25 s 뒤. 앱 시작 첫 곡은 기다리지 않음. 큐는 열려 있을 때만 그려지고 큐 데이터는 늦추지 않으므로(다음 곡 표시가 늦지 않게) 세 번째 단계는 없음. 검사 `SongStagesTest`, `LyricsStoreEarlyTest`.

### 2.8.0: 첫 실행 안내, 설정 > 계정 C안, 폴백 모드 (12-12)

사용자 12-12 "내기기 음악은 기본 기능이니 첫 창에 소개하고 / 로그인 스텝에서 메인 재생 고르게 한뒤 / 스포티파이면 폴백모드 안내 후 유튜브 로그인 / 유튜브는 그냥 그대로 진행"(+ "ㅇㅇ"), 계정 탭은 카드로 C안(그림 /mnt/project-files/account-tab/C_phone_states.jpg).
- 폴백 모드(`ytm/YtmFallback.kt`, 새 기능): Spotify 곡을 YouTube Music에서 같은 곡으로 찾아 재생(YtmStream, 로그아웃). 무료 계정(product가 premium이 아님)은 처음부터, 그 밖엔 방금 누른 재생이 Spotify에서 실패하면(STARTING·다른 기기 사라짐/전달 실패 제외) 그 자리에서. 곡 이름은 목록 행에서(`BrowseItem` init → `saw`), 누른 곡부터 8곡을 제목+첫 아티스트로 검색, 같은 곡(UnifiedPlaylists.sameSong, 15초 이내) > 길이 비슷한 곡 > 첫 곡. 기본 켬(`ytm_fallback`).
- 설정 > 계정(`settings/Accounts.kt`): 루트는 "계정 · 메인 재생: …" 한 줄 → 카드 두 장. 카드를 누르면 메인(= 둘러보기 소스, BrowseModel.pickSource). 폴백 스위치는 Spotify가 메인일 때 Spotify 카드 안. "계정 관리"는 기존 Spotify / YouTube Music 페이지.
- 첫 실행 안내(`settings/Tour.kt`): 1장 = 내 기기 음악, 기능 카드 6장, 그다음 메인 재생 고르기 → (Spotify) 폴백 모드 → YouTube Music 로그인. 끝: Spotify 메인 + Client ID 없음이면 Spotify 설정 안내로. `tour_seen_v2`라 업데이트한 사람에게도 한 번 다시 뜸.
- 테스트: YtmFallbackTest 5, TourTest 2개 추가, BrowseShotTest에 accounts·tour 화면.
[실기기]: 무료 계정 / 한도 초과 때 Spotify 곡 → YouTube Music으로 재생, 폴백 끄면 기존 안내 / 계정 카드 눌러 메인 바꾸면 홈·탐색·보관함·검색이 따라감 / 첫 실행 안내 두 갈래.

### b92 YouTube Music "재생을 시작하지 못했어요" (12-12 23:32 KST)

- 원인(자가 진단 12-12 17:29 KST, 2.6.1): 사용자 폰에서 ANDROID_VR 두 버전 모두 `LOGIN_REQUIRED` "로그인하여 봇이 아님을 확인하세요". 앱의 YouTube Music 로그인은 목록 읽기에만 쓰이고 재생 요청(`YtmStream`, 로그아웃)에는 안 쓰임.
- 수정(사용자 카드 23:39 KST "봇 확인 우회를 직접 승인"): 재생 요청에 익명 방문자 ID(`youtubei/v1/visitor_id`, 6시간 보관, 로그인 요구 시 한 번 새로 받음)와 클라이언트 번호 헤더, 세 번째 클라이언트 IOS 20.10.4(폰에서 답을 준 클라이언트). 클라우드에서 같은 영상이 방문자 ID 없이 LOGIN_REQUIRED, 있으면 OK(VR, IOS)인 것을 확인. 자가 진단 "youtube music"에 "last song that did not start"(클라이언트별 답, 주소 없음).
- Prism 검토 스레드 제안(조정자 전달): Prism은 우회하지 않고, 스트림 중간·끝이 실제로 받아지는지 확인한 뒤 3번 연속 거절이면 15분 동안 로그인한 공식 웹 플레이어로 재생. 이번 수정에는 넣지 않았고, 기기에서 이 수정이 막히면 다음 단계로 제안.

### b97 YouTube Music 1분쯤에서 끊김 + 로그인 계정 재생(InnerTubeX) (12-13 KST)

- 사용자 "유튜브 뮤직 1분 넘어가면 끊기는거였네"(녹화: 怪獣の花唄 AAC 130kbps가 0:59에 다음 곡으로, "재생을 시작하지 못했어요"). 130kbps에서 1MB ≈ 1분. BitChord가 측정한 "일부 클라이언트 주소는 처음 1MiB만 주고 그 뒤 403"과 같음(방식만 참고). 수정 `e0f6ed42`: 재생 전에 1MiB 지점부터 512KB 한 구간을 받아 보고(`YtmStream.reaches`), 거절한 클라이언트는 그 곡에서 20분 건너뛰고 30분 동안 맨 뒤로. 재생 중 끊기면(`YtmRange` broke → `YtmStream.noteBreak`) 위치·HTTP 코드·초·재요청 여부를 남기고 그 클라이언트를 건너뜀. 자가 진단: 클라이언트별 첫 구간 + 1MB 이후 구간, "what the playing song is", "last stream that broke while playing".
- 사용자 "유튜브를 가져온건지 유튜브 뮤직이 맞는지": 목록은 music.youtube.com(WEB_REMIX), 소리는 그 영상 ID를 www.youtube.com 재생 요청으로. 목록의 "노래"에 영상(OMV/UGC)도 섞여 있었음. `307d22d1`: 행의 `musicVideoType`을 `YtmItem.videoType`으로 보관, 자가 진단에 표시. 검색에서 노래/영상 나누기는 미결정.
- 사용자 "국내는 무료 없다니까?", "bitchord 구현법을 참고해 걍 안되는건 전부" → 카드(12-13 02:12 KST) "InnerTubeX 라이브러리 추가". `MetrolistGroup/innertubex` v0.7.0(JitPack, **GPL-3.0**: 이 라이브러리가 든 Siren Next APK는 GPL-3.0 저작물. 저장소는 공개라 소스는 열려 있음; LICENSE 문구는 사용자 확인 뒤 정리) + Ktor 3.5.2(android 엔진, content-negotiation, kotlinx-json). `ytm/YtmItx.kt`: 로그인 쿠키(`YtmAuth.playerCookie`, 사용자 본인 것)로 InnerTubeX 추출, 로그인이면 Premium 힌트 + `AudioQuality.HIGH`(Opus 774 ≈ 256kbps), HLS·SABR 제외, 결과를 `YtmAudio`로(쿠키·Authorization 헤더는 미디어 요청에 안 붙임), 1MB 확인 동일, 실패하면 기존 로그아웃 클라이언트. `ytm/YtmBotGuard.kt`: PO 토큰을 숨은 WebView에서 YouTube BotGuard로(att/get → 인터프리터(InnerTubeX가 믿는 호스트만) → 실행 → GenerateIT → 민터, 방문자 ID용 1개 + 곡마다 1개, 브리지 호출은 페이지 nonce 확인). 플레이어 암호 해제 표는 zemer-cipher 공개 표(raw.githubusercontent)와 cacheDir 캐시. 자가 진단 "signed-in player (InnerTubeX)"(클라이언트·형식·로그인 여부, PO 토큰 수·마지막 오류).
- 클라우드에서 jitpack.io·www.google.com·googlevideo.com이 막혀 있어 InnerTubeX는 같은 태그를 소스에서 빌드해 mavenLocal(`-PGROUP=com.github.MetrolistGroup.innertubex`)로 컴파일·테스트. CI는 JitPack에서 받음. BotGuard·서명 해제·Premium 음질은 기기에서만 확인 가능.

### b92 앨범 페이지: 열림 애니메이션 + 움직이는 커버 (12-12, 브랜치 `claude/project-thread-u8qc78`, 2.8.0 `da8cd836` 위)

사용자 12-12 23:24 KST(폴드 울트라 녹화) "앨범 펼쳐지는 애니메이션 고장났다. 움직이는 커버 아직도 안오는듯?"
- 애니메이션 원인: 스플릿이 열리고 닫히는 동안 앨범 머리는 좁은 모양(위 가득 커버)으로 남고 폭만 `splitWidth`로 커져서, 커버가 창 폭만큼(화면보다 크게) 커졌다가 다 닫힌 뒤 넓은 모양(왼쪽 커버)으로 바뀜. 고침: `AlbumHead.Head` 하나로, 창 전체에서 넓고 플레이어 옆에서 좁은 페이지는 플레이어 움직임(k)에 맞춰 좁은↔넓은 모양 사이를 이어서 변함(커버 크기·위치·모서리·그림자, 이름·버튼·노트 위치, 이름 줄 정렬). 좁은 모양은 플레이어 옆 폭 기준이라 커버는 한 방향으로만 줄거나 늚. 양 끝이 같은 모양이면 그대로. `Narrow`/`Wide` 두 구현은 지움. 페이지는 늘 fullBleed(넓은 모양의 위 여백은 머리가 가짐).
- 움직이는 커버·노트 둘 다 안 온 원인(추정, 클라우드에서 Apple 막힘): Mercury - Acts 1 & 2를 Apple 앨범으로 찾지 못함. 검색어에 "-"·"&"가 그대로 들어갔고 한 번만 찾음. 고침: `AppleMotion.searchTerms` — 글자·숫자만으로 (가수 + 앨범) → (앨범만) → (가수 + " - " 앞 이름) 차례로, 결과는 여전히 가수와 전체 이름이 같을 때만. 예전 검색이 적은 "없음"(`MotionRecord.Song.v` < 2)은 한 번 다시 물음(그전엔 7일 동안 안 물음).
- 테스트: AppleMotionTest +1, MotionStoreTest +1, BehaviourTest S14(작은 이동도 부드러우면 통과) + S14b(움직이는 동안 커버가 양 끝보다 커지지 않음).
[실기기]: 폴드 울트라 펼침에서 앨범 페이지 열고 플레이어 열기/닫기 — 커버가 화면만큼 커지지 않고 이어서 변하는지 / Mercury - Acts 1 & 2 페이지에 움직이는 커버와 앨범 소개(안 오면 자가 진단 `apple motion:`·`apple notes:` 줄).
- 아티스트 머리 움직이는 영상(사용자 "bitchord, 애플뮤직은 imagine dragons 아티스트 피드 움직이는 영상인데 사이렌은 정적"): 공개 아티스트 페이지에서 `videoArtwork.motionArtistSquare1x1` 하나만 읽었음. 고침: `ArtistArt.pickMotion` — 머리 객체에서 이름에 video가 든 모든 키(`videoArtwork`, `wideVideoArtwork` …)의 Apple HLS 주소, 정사각 먼저 그다음 가로형, 키 이름의 "16x9"에서 비율(`Rec.motionAspect`, 머리에서 그 비율로 덮게 그림). 예전에 읽은 페이지(`Rec.pageRead` < 2)는 한 번 다시 읽음(그전엔 30일). 자가 진단 `artist art:` 줄에 머리의 영상 키 이름(예: `wideVideoArtwork=null`)이 나와서, 실제 페이지에 무엇이 있는지 확인 가능. 토큰 없이 공개 페이지만. 실제 키 이름은 클라우드에서 Apple이 막혀 확인 못 함.
- 아티스트 로고 한 박자 늦음(사용자 "빗코드는 아티스트 폰트 바로바로 뜨는데 왜 우리만 한박자 느리지"): 저장된 로고도 큰 사진과 같은 한 줄 스레드에서 사진 뒤에 디코드되고 150 ms 페이드로 나옴. 고침: 로고는 자기 스레드에서 읽고 바로 그림(페이드 없음), 재생 중인 곡과 다음 곡 가수의 로고·사진을 미리 메모리에 읽어 둠(`ArtistSoon` → `KeptPics.warm`). 처음 여는 가수는 Apple 페이지와 로고를 받아야 해서 그만큼은 늦음.
- 테스트: ArtistArtTest +1(어느 영상 키든, 정사각 먼저, Apple 호스트만), ArtistKeepTest(예전 페이지 다시 읽기, 비율 저장; 기존 "찾은 기록 30일" 검사의 기록에 새 필드 pageRead를 채움 — 같은 의도).

### 원본 Prism 새 기능 네 가지 (12-12, 스레드 "Port four Prism features to Siren Next", 브랜치 `claude/project-thread-rkhbo8`, `claude/siren-next-2.8.0` b93c53a4 위)

사용자 12-12 "프리즘도 재탐구 · 신기능도", 검토 카드에서 "추천 4개(1~4번)". 원본 `Bundelldebug/prism-music-android` 2787891(9.5 B1A7)에서 MIT로 옮김(LICENSE의 원본 저작권 줄 유지). 새 라이브러리 없음, 문자열은 `strings_prism.xml` 세 언어.

1. 가사 출처(`lyrics/MoreSync.kt`, `ytm/YtmLyrics.kt`): LyricsPlus(`/v2/lyrics/get`, 미러 6곳 동시 요청, 마지막에 답한 곳 먼저), BetterLyrics(`lyrics-api.boidu.dev/getLyrics`, Apple TTML), BL Portato(`/qq/getLyrics`, QQ 카라오케), Unison(`unison.boidu.dev/lyrics`), YouTube Music 곡 자체 가사 탭(`next` → `MPLY…` browse, `timedLyricsData`는 LRC로, 없으면 일반 가사; `ytm:` 곡만). 싱크 순서: apple_ttml 다음에 다섯, 그 뒤 NetEase·LRCLIB·QQ·Kugou. 예전에 저장한 순서는 apple_ttml 바로 뒤에 끼움, 모두 기본 켜짐. 길이를 안 주는 답은 요청한 길이로 봄(서버가 길이로 맞춤). 조회 스레드 10 → 20.
   - **규칙 예외(보고)**: 다섯 중 넷은 lrc.red와 같은 비공식 커뮤니티 서버입니다. 토큰·계정 없이 제목·아티스트·앨범·길이만 보내고, 허용 호스트(`MoreSync.HOSTS`)·https만, 실패는 조용히 넘어갑니다. 사용자가 고른 기능이라 lrc.red 때와 같은 예외로 적습니다.
2. 재생 중 표시(`browse/PlayingBars.kt`): 지금 곡의 줄(목록 `TrackRow`, 앨범 페이지 `AlbumHead.Song`)에 막대 4개. 번호 자리(또는 사진 위, 어두운 판)에, 제목은 강조색. 재생 중에만 움직이고 일시정지면 멈춘 높이. 원본 RowWaveView와 같은 크기·주파수.
3. YTM 아티스트 구독·싫어요: 로그인했을 때만 YTM 아티스트 머리의 팔로우 자리가 "구독/구독 중"(`subscription/subscribe|unsubscribe`, 실패하면 되돌림). 플레이어 ⋮에 YTM 곡이면 "싫어요": 로그인 상태면 YTM에 `like/dislike`, 어느 쪽이든 다음 곡으로. 세 엔드포인트는 로그인 전용 목록에.
4. 기본 음악 앱(`DefaultApp.kt`, 매니페스트): APP_MUSIC, MUSIC_PLAYER, `audio/*`·Ogg 파일 열기(라이브러리에 있으면 그 곡, 없으면 태그나 파일 이름으로 한 곡 만들어 내 기기 음악으로 재생, 플레이어 열림), MEDIA_PLAY_FROM_SEARCH(검색 탭을 열고 말한 것을 검색, 원본처럼 자동 재생은 안 함).
- 덤: 탐색 화면 이미지 다운로드 12MB 상한(`Images.capped`).
- 테스트: 새 `MoreSyncTest`, `PlayingBarsTest`, `YtmSubscribeTest`, `DefaultAppTest`, `ImagesCapTest`. `SettingsTest`의 싱크 순서 목록 4곳에 새 id 다섯을 넣음(기본 순서가 바뀐 것, 약화 아님).
- 전체 테스트(클라우드, 12-12): 단위 1142개 중 실패 1 + 동작 테스트 15개 모두 통과. 남은 실패 `DesignCGlassTest.barsAndHomeCardsUseItAndNothingOfTheirOwn`(Home.kt의 `.frosted(` 1개 기대, 0개)는 기준 커밋 b93c53a4 "home's recently played tiles on a lighter plate"부터 있던 실패로 이 작업과 무관(그 커밋이 최근 재생 타일을 유리에서 회색 판으로 바꿈). 테스트를 새 디자인에 맞출지는 그 스레드 몫.
- 안 한 것(사용자 선택 밖): 리캡 스토리, Spotify 지역 언어, TIDAL, YTM 다운로드, Override.
- [실기기] 일본·한국 곡에서 새 출처가 가사 출처 줄에 뜨는지(설정 > 가사 목록 순서), YTM 곡 가사 탭, 재생 중 막대(목록·앨범·검색), YTM 아티스트 구독 버튼(로그인 상태), ⋮ 싫어요 후 다음 곡, 내 파일 앱에서 mp3 열기 → Siren 선택 → 재생, 설정 > 애플리케이션 > 기본 앱에서 음악 앱으로 보이는지, Bixby/어시스턴트 "Siren에서 … 틀어줘".

### b97: 앨범·공용플리 펼침 프레임 검사, Apple 웹 플레이어 토큰, YouTube Music 곡의 Canvas (12-12, 같은 브랜치)

사용자 12-12 "이갓더 장난치냐"(b97 녹화), "공용플리에 이 … 애니메이션 남아있네", "bitchord 구현법을 참고해 걍 안되는건 전부", "움직이는 커버는 그냥 아직도 작동을 처 안해", 토큰 카드에 "항상", "유튜브 뮤직모드에서 canvas 왜 안떠? 움직이는 머시깽이도 안뜨고".
- 앨범 머리: 태블릿에서 넓은 커버 크기가 창 폭 기준 → 반 페이지 기준으로 움직임 첫 프레임에 8dp 튀던 것, 움직임과 함께 이어서 바뀌게. 공용 플레이리스트 머리는 `splitWidth`가 없어 움직이는 동안 창 폭 가운데에 있다가 끝에 튐 → 페이지 폭을 따라감. 검사 BehaviourTest S14c(앨범 커버 크기 29단계에서 한 방향·양 끝 넘지 않음), S14d(공용플리 머리 가운데가 움직임과 같이, 반쯤에서 반쯤).
- Apple 웹 플레이어 익명 토큰(`art/AppleWeb.kt`, CLAUDE.md 예외 추가): music.apple.com/{cc}/browse의 /assets 스크립트(index 먼저)에서 발급자 AMPWebPlay인 JWT를 찾아 메모리에만 둠. `amp-api.music.apple.com`에만 보냄(Origin music.apple.com). 401/403이면 한 번 다시 읽음, 실패하면 30분 쉼. 쓰는 곳: 앨범 `extend=editorialVideo`의 정사각 움직이는 커버(motionDetailSquare 등)와 editorialNotes, 앨범 검색(iTunes 검색이 못 찾을 때), 아티스트 `extend=editorialVideo`(아티스트 머리 영상). 순서는 늘 토큰 경로 먼저, 공개 페이지는 그다음. 예전 경로가 적은 "없음"(곡·앨범·노트, 아티스트 페이지)은 한 번 다시 물음(`MotionRecord.LOOK_V` 3, `AlbumNotes.NONE_V` 2, `ArtistKeep.PAGE_READ` 3). 자가 진단 `apple motion:` 줄에 토큰 상태(읽었는지, 남은 분; 토큰 자체는 없음)와 카탈로그가 준 영상 키·노트 길이. BitChord 코드는 보지 않음.
- YouTube Music 곡: Canvas는 같은 곡의 Spotify 곡으로(제목·아티스트·길이, 웹 플레이어 검색 `/search`, 손넘김과 같은 `YtmMatch` 검색어와 판정, 한 실행에 한 번) 받아서 YTM 곡에 보여줌. 짝이 없으면 Canvas 없음으로 보고 Apple 움직이는 커버를 찾음(앨범 이름이 있는 곡만). 로그아웃이거나 검색 실패면 10분 뒤 다시.
- 테스트: AppleWebTest 8(토큰은 웹 플레이어 것만·카탈로그 호스트에만, 만료 토큰 안 씀, 401 한 번 다시, 실패 뒤 쉼, 앨범 영상·노트·Apple 영상 호스트만, 검색, 아티스트 영상, 카탈로그 호스트는 영상 호스트 아님), MotionStoreTest +2, ArtistArtTest +1, CanvasStoreTest +1.
[실기기]: 자가 진단 `apple motion:` 줄에 "web player token: token read"와 영상 키가 나오는지 / Mercury·Midnights 플레이어와 앨범 페이지에 움직이는 커버 / Imagine Dragons 아티스트 머리가 움직이는지 / YouTube Music 곡에 Canvas.
### 곡 전환 커버 애니메이션 종류 (12-13, 스레드 "Build cover transition styles", 브랜치 `claude/project-thread-s3io4l`, `claude/siren-next-2.8.0` 8d81255f에서 시작, 49dfb5c2 위로 rebase)

계획: `/mnt/project-files/cover-transitions/COVER_TRANSITIONS_PLAN.md`(Fable, 확정). 사용자 카드 12-13 02:39 KST "6종 모두 넣기", "둘을 따로 설정". 새 라이브러리 없음.

- `ui/ArtChange.kt`: 종류 `blotch`(얼룩 번짐, 기존 1400) `fade`(겹쳐 바뀜 600) `push`(밀어내기 320) `zoom`(줌 520, 두 면 모두 1.00 이상) `iris`(원형 퍼짐 700, 띠 12 %) `wipe`(쓸어 넘김 600, 띠 18 %) `none`, 버튼 전용 `slide`. 숫자는 출발값. 낮은 사양 규칙 하나: 절전이거나 blotch인데 Android 12 이하 → fade 400. `pick`은 계획 3장 표 그대로.
- 설정 `Looks.artChangeAuto`(`art_change_auto`, 기본 blotch), `artChangeButton`(`art_change_button`, 기본 slide). 모르는 값은 기본값. 설정 백업은 prefs 전체를 다루므로 두 키도 들어감(비밀값 패턴에 걸리지 않음).
- 곡이 바뀐 프레임(PlayerScreen): 3초 안의 ⏭ ⏮ 누름(밀지 않은 것만, ⏮가 처음으로 돌리기만 할 때는 적지 않음)이 있으면 버튼 설정, 아니면 저절로 설정. 방향은 누른 쪽, 아니면 새 곡이 바로 전 곡일 때만 이전. `none`이면 `Dissolve`를 만들지 않음. 길이는 종류의 ms. 자가 진단 `canvas:` 경로 줄에 `dissolve`/`cross-fade`/`fade`/`push`/`zoom`/`iris`/`wipe`(+ ` (button)`) 또는 `plain (none chosen)`.
- 버튼 설정이 `slide`가 아니면 한 칸에서도 밀지 않고 곡을 바로 요청 → 그 종류.
- 그림: 나가는 면(배경+커버+미러, 클립이면 마지막 장) 한 장을 오프스크린 레이어로 두고 종류별 alpha·scale·translationX와 마스크(iris = 방사형, wipe = 선형, `BlendMode.DstIn`, 셰이더 없음). 새 무대 레이어에는 push의 들어옴과 zoom의 줄어듦을 더하고, 두 칸의 잘림과 녹는 경계는 그 이동·배율을 되돌려 화면에서 제자리. 나가는 면은 부모 레이어에 대한 상대 변환이라 화면에서는 계획의 값 그대로. 나가는 면은 자기 무대 칸으로 잘림(push에서 오른쪽 칸 배경이 새 무대를 덮지 않게).
- 플래토 색: 전환이 도는 동안 그 종류의 ms로 섞음(`ArtChange.blendMs`), 없을 때 400 그대로.
- 설정 > 재생 > 재생 화면 > "곡 전환 애니메이션"(값: 두 이름) → 하위 페이지 묶음 둘, `Option` 줄 7개씩, 아래 설명. 문자열 `strings_p1.xml` 세 언어.
- 테스트: 새 `ArtChangeTest`(12개: 시작 전부 덮음/끝 전부 걷힘/되돌아가지 않음, 새 무대 끝 제자리, zoom ≥ 1, push 정확히 한 폭 두 방향, wipe·iris 방향, 낮은 사양, `pick` 네 줄, 기본값 = 지금과 같음, 모르는 키, 버튼 누름 한 번·3초). `DissolveTest`는 그대로(자가 진단 줄 형식 유지).
- 전체 테스트(클라우드, 12-13): 같은 커밋을 8d81255f 위에서 돌려 단위 1187개 + 동작 테스트 모두 통과. rebase한 49dfb5c2 위는 이 환경에서 jitpack.io(InnerTubeX)가 막혀 빌드하지 못함. rebase는 코드 충돌 없었음(PROGRESS만 이어 붙임). CI로 한 번 확인 필요.
- **확인만 한 것(계획 4장, 고치지 않음)**: 두 칸에서 오른쪽 칸(가사·대기열 뒤) 배경은 무대 밖의 `StageBack(shown.art)`라 곡이 바뀐 프레임에 바로 바뀜. 왼쪽 무대만 전환 진행도를 따름. 이건 2.8.0 이전 얼룩 번짐 때부터 같음. 플래토 안쪽 바탕(`StageGround`)도 전환을 따르지 않음.
- 제안(넣지 않음): 버튼 = 밀기일 때 두 칸·가사 화면에서도 push로 밀기(지금 동작이 바뀜), 설정 화면 안 미리보기.
- [실기기] 계획 8장: 기본값 그대로(버튼 = 밀기, 곡 끝 = 얼룩 번짐), 저절로 설정 7가지를 곡 끝 가까이로 넘겨 확인(커버·미러·배경 함께, 플래토 색 같은 속도), 버튼 설정을 한 칸·가사 열림·두 칸에서 ⏭ ⏮, Canvas 곡에서 곡으로, 폴드 울트라 메인·커버 화면, 와이드 폴드, 폰, 자가 진단 `canvas:` 줄.

### 2.8.1: 폴백 모드 다시 짬 — 못 트는 그 한 곡만 YouTube Music, 나머지는 플리 그대로 (12-13, 스레드 "Fix fallback and YTM playback bugs", 브랜치 `claude/project-thread-lrksn9`, `claude/siren-next-2.8.0` 48714c78 위)

사용자 12-13 b104(녹화 2개): "풀백 안하고 스킵됨", "곡 누르면 정식곡 안나오고 다른거 나옴"/"같은곡같냐", "플리에서 풀백곡 누르면 다음재생이 플리가 아님". 12-12에도 같은 종류("넘기기 했을때 폴백이 안되고 걍 건너뛰어버림", "풀백되는 노래 가끔 딴거 나옴")를 받았고 b102의 `FallbackWatch`가 막지 못함.

원인(b104 코드와 녹화 정지 화면 대조):
- 스킵: `FallbackWatch`는 Spotify가 못 트는 곡을 잠깐이라도 띄워야 알아챔. 녹화에선 ⏭ 뒤 Spotify가 il vento d'oro·BLOODY STREAM을 띄우지도 않고 Heaven's falling down으로 갔고, ⏭는 "사용자가 옮긴 것"이라 아무것도 안 함.
- 다른 곡: `YtmFallback.resolve`가 확실히 못 찾은 곡을 조용히 빼고(`filterNotNull`) 그다음 찾아진 곡을 누른 곡 자리에서 틂.
- 플리 아님: 폴백이 걸리면 찾아진 곡만 모은 "YouTube Music" 목록으로 바꿔 틂(`play.playLocal(found, …)`).

실제 YouTube Music 검색 답(CI 프로브 `ytm-probe.yml` + `FallbackLiveProbe`, 클라우드 세션은 노래 줄을 못 받아 GitHub 러너에서): 모든 줄이 "노래"로 오고 아무나 올린 것(커버, slowed + reverb)도 섞임. 구분은 영상 종류뿐(ATV = 음원, OMV = 공식 MV, UGC = 사용자 업로드). 그냥 검색의 노래 줄은 길이가 없고, 노래 필터(`PARAMS_SONGS`) 검색은 "가수 • 앨범 • 4:22"로 길이가 옴. 같은 길이 함정도 있음(Heaven's falling down의 Instrumental·English Ver. 둘 다 216초).

바꾼 것:
- `ytm/ListFallback.kt`(새, 순수 클래스): Spotify에 재생을 청한 목록과 순서를 가짐. Spotify가 못 트는 곡을 순서로 판단 — 누른 곡 대신 목록의 다른 곡이 시작됨 / ⏭ ⏮ 또는 곡 끝 뒤에 다음 곡보다 멀리 감(사이 곡 전부) / 띄웠다가 한 번도 안 틀고 스스로 넘어감 / 처음에서 8초 멈춤 / 방금 청한 재생을 거절(`refused`). 그 한 곡만 YouTube Music(`Act.StandIn`), 끝나거나 ⏭면 목록의 다음 곡을 Spotify에(`Act.Spotify`), 이미 못 트는 걸로 아는 곡이면 바로 YouTube Music. ⏮도 같은 식. 곡 하나의 거절은 다음 곡과 무관(연달아 두 곡이 없어도 셋째는 Spotify에 물음). 요청 한도(429)·Premium 없음·플레이어 없음은 10분 동안 Spotify에 안 물음(`YtmFallback.wholesale`). 스탠드인 뒤 Spotify가 예전 곡을 멈춘 채 먼저 보여 주는 건 답으로 안 침. 재생 버튼(곡을 안 고른 재생) + 셔플은 어느 곡으로 시작해도 정상.
- 누른 곡이 YouTube Music에도 없으면 다른 곡을 틀지 않고 "‘곡명’: YouTube Music에도 정식 음원이 없어요"(검색 자체 실패는 `fallback_failed`). 넘기다 만난 곡이면 그 방향으로 계속.
- 스탠드인이 재생되는 동안 플레이어 상태에 그 플레이리스트(이름·그림)와 플리의 다음 곡들을 얹음(`SirenApp.standInOverlay`, 공용 플레이리스트의 `overlay`와 같은 방식). 이어서 재생의 줄을 누르면 그 곡이 Spotify(또는 YouTube Music)로.
- 공용 플레이리스트 안의 Spotify 곡이 스탠드인이 되면 재생 위치와 다음 곡은 그 공용 플레이리스트 것(`MixedQueue.place`), 끝나면 그 대기열의 다음 곡.
- 곡 찾기(`YtmFallback.pick`/`lookup`): 노래 검색 먼저, 없을 때만 그냥 검색. UGC·팟캐스트는 절대 안 씀, 제목에 cover/live/remix/slowed/inst/ver. 등(원곡 제목에 없는 것)이 있으면 안 씀, ATV 먼저. ① 제목·가수 같고 길이 15초 이내 ② 길이 3초 이내 + (제목 같고 가수가 다른 문자) 또는 (가수 같고 제목이 다른 문자) — 千葉雄喜 / Yuki Chiba ③ 같은 가수의 영상 제목에 곡명이 들어 있고 15초 이내(공식 MV). 찾은 곡과 "없음"(10분)을 기억.
- 곡 이름은 목록 행에서 그림·앨범까지 기억(`BrowseItem` → `YtmFallback.saw`), 재생 중인 곡과 다음 곡도.
- 자가 진단 `youtube music` > "fallback mode: last stand-ins": 최근 24줄(무슨 곡을 찾았고 YouTube Music이 뭘 줬는지, 어느 곡이 왜 스탠드인이 됐는지, Spotify 거절 코드). 계정 정보 없음.
- `PlayRouter`: `listAsked`(목록 재생을 청할 때), `moved(dir)`, `standIn`(⏭ ⏮가 스탠드인 중이면 목록 기준). 예전 `fallback`/`skipFallback`/`takeAsked` 삭제.

지운 것과 테스트(보고): `FallbackWatch`, `YtmFallback.resolve`/`wants`/`AHEAD`/`LIST_MAX`, `LocalPlayback.append`/`listToken`(예전 폴백 전용). 테스트: `FallbackWatchTest` 삭제(4개 경우는 `ListFallbackTest`로 옮김), `YtmFallbackTest`에서 지운 목록 찾기 검사 3개(`theSongsToFindAreTheShownOnesFromTheTappedOn`, `theFoundSongsKeepTheListsOrder`, `theWholeListIsLookedUpNotOnlyTheFirstSongs`), `LocalPlaybackTest.songsLookedUpLaterJoinTheListStillPlaying`(지운 `append`의 검사). 새 테스트: `ListFallbackTest` 19(녹화 두 개의 순서 그대로 포함), `YtmFallbackTest` +5.

한계(알고 둔 것):
- 판단은 Spotify가 이 휴대폰의 앱 안 플레이어에서 재생할 때만. 다른 기기(Connect) 재생은 건드리지 않음.
- Spotify 셔플이 켜져 있으면 순서로는 판단 못 함(누른 곡·띄우고 안 튼 곡·거절만). 스탠드인 뒤에는 목록 순서의 다음 곡으로 이어감.
- 플레이리스트 페이지가 읽은 곡까지만 목록으로 앎(아주 긴 플리의 뒤쪽은 Spotify가 알려 주는 다음 곡으로 이어 붙임).
- 플리 페이지의 "재생 중" 막대는 스탠드인 곡 줄에 안 뜸(곡 id가 YouTube Music 것).
- 앱 연결부(`SirenApp.goList`/`standIn`)는 자동 테스트가 없음(가짜 Spotify 플레이어가 필요). 판단·곡 찾기는 테스트로, 연결은 실기기와 자가 진단 줄로 확인.
- 한국에서 YouTube Music이 BLOODY STREAM 등에 뭘 주는지는 모름(프로브는 미국 러너). 자가 진단 줄로 확인 가능.

[실기기] JOJO 플리에서: ① Theme of Stone Ocean 재생 중 ⏭ → il vento d'oro가 YouTube Music으로(품질 줄에 스탠드인 표시), 끝나면 BLOODY STREAM, 그다음 Heaven's falling down은 Spotify ② BLOODY STREAM을 직접 누름 → 그 곡 또는 "정식 음원이 없어요"만, 다른 곡 안 나옴 ③ 스탠드인 재생 중 이어서 재생이 그 플리의 다음 곡들, 재생 중 띠에 플리 이름 ④ ⏮로 되돌아가기 ⑤ 실패하면 자가 진단 보내기.
- 전체 테스트(클라우드, 12-13, 549e7b24+b6479863): 단위 1221개 + 동작 테스트 17개(검사 959) 모두 통과. 그 뒤 고친 것(공용 플레이리스트 자리)은 폴백·MixedQueue 테스트 54개로 확인, 전체는 CI에서.

### 2.8.2: b105 제보 — 폴백은 미리 찾아 두고 바로, 목록에 미리 표기, YouTube Music 검색, 움직이는 커버, Canvas 평균색, 가사 한 줄 (12-13, 스레드 "Fix fallback and b105 feedback", 브랜치 `claude/project-thread-lrksn9`, 2.8.1 c7ca6a48 위)

사용자 12-13 b105(녹화 1, 화면 3, 자가 진단 `20261213-123314_next-2.8.1_SM-F956N_ibu5`): "당연히 있는 노래를 못찾고 있음", "넘겨놓고 찾는건 어색", "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴"(로그인해도 같음), "움직이는 커버는 아직도 작동을 안해", "앰비언트 캔버스 평균값 안들어감"(폰 모양 창), "여기 누락"(NEO JAPAN ディストピア 줄), "재생 안되는 곡좀 미리 표기", "풀백 작동도 미리 표기", "ytm 수정은 빗코드 보라고". 설정 > 가사 목록, 레일 글자·스플릿 뷰 카드 크기, 검색 필터, 재생처 로고는 다른 스레드가 이 브랜치 위에서 작업("작업 멀티스레딩").

원인과 바꾼 것:
- 넘겨놓고 찾음(c5e95509): 2.8.1은 Spotify가 그 곡을 지나친 뒤에야 YouTube Music에서 찾기 시작했고, 그동안 Spotify의 다음 곡이 들림. 이제 ① 목록이 이미 "재생 불가"라고 알려 주는 곡(Spotify 응답의 `is_playable=false` → `BrowseItem.playable`)과 한 번 못 튼 곡(`YtmFallback.noteCant`)은 차례가 오기 전에 찾아 둠(`ListFallback.ahead` 다음 2곡, `SirenApp.lookAhead`) ② 그런 곡으로 넘어갈 때는 Spotify에 묻지 않고 바로 YouTube Music(`PlayRouter.beforeMove`), 곡 끝에서는 끝나기 1.5초 전에 넘겨받음(`HANDOVER_MS`) ③ 그래도 찾는 동안이면 Spotify를 멈추고 "찾는 중"을 보임(`showLooking`/`endLooking`), 못 찾으면 그 방향의 다음 곡 ④ 양쪽 다 없는 걸로 아는 곡은 Spotify가 지나치듯 지나감.
- 있는 노래를 못 찾음(c5e95509, f217cb78): 사용자의 휴대폰에서는 YouTube Music 검색 답에 노래 줄이 없음(아래 "모르는 것"). 검색에 노래 줄이 하나도 없으면 "그 곡이 없다"로 적지 않고(60초 뒤 다시), 답에 있는 그 가수의 앨범 페이지(최대 3개)를 열어 곡 목록에서 찾음(`YtmFallback.lookup(…, albums)`, 자가 진단 줄에 "(from its album's page)"). 로그인하면 "없음" 기억을 지움(`forgetMisses`).
- YouTube Music 검색(f217cb78): 빗코드(`InnertubeParser.parseSearchPage`, 방식만 참고) 순서로 줄을 읽음 — 줄 자체가 여는 페이지(`navigationEndpoint.browseEndpoint`)가 있으면 앨범·가수·플리, 없으면 줄이 이름 붙인 곡(`playlistItemData.videoId`, 없으면 재생 버튼의 `watchEndpoint`), 그다음에야 제목 글자의 링크. 예전에는 제목 글자가 앨범으로 이어지는 노래 줄을 앨범으로 읽을 수 있었음. 답에 노래가 없으면 그 답의 앨범들의 곡을 노래 자리에 보임. 로그인 상태가 바뀌면 다시 검색. 자가 진단 `youtube music` > "search answer: rows as they came": 고정 검색어(`BLOODY STREAM Coda`)의 줄 모양(계정 있음/없음 둘 다), 검색어·계정 정보 없음.
- 움직이는 커버(852f9041): 자가 진단에 "web player token: no token (browse page: HTTP 301)", "album: written down as none". Apple이 웹 플레이어 페이지를 옮겼는데 따라가지 않아 토큰이 없었고, 토큰 없음이 "이 앨범엔 없음"으로 적혀 다시 묻지 않았음. 이제 같은 호스트 안의 이동은 따라감(`AppleWeb.MAX_HOPS = 2`), 토큰 없음은 고장(다시 시도), 예전 기록은 다시 물음(`MotionRecord.LOOK_V = 4`). 계정 나라 스토어에 앨범이 없으면 미국, 일본 스토어 순으로(`AppleMotion.stores`), 앱과 자가 진단이 같은 나라·순서를 씀(`SirenApp.appleCountry`).
- Canvas 평균색(5df70bed): 폰 모양 창에서는 일부러 꺼 두었던 것(`CanvasFit.liveGlow`)을 지움. 모든 창에서 Canvas 둘레에 평균색.
- 가사 한 줄(4191552c): 가타카나뿐인 외래어 줄(ディストピア)의 번역(디스토피아)을 "발음"으로 보고 버렸음. 외래어 줄은 번역이 곧 발음이므로 둠(`WebPage.isLoanword`).
- 미리 표기(e7dadfc4): 플레이리스트·앨범 페이지·이어서 재생의 줄에, 폴백으로 나올 곡은 YouTube Music 로고(`TAG_AHEAD_YTM`), 양쪽 다 없는 곡은 흐리게 + "재생 불가"(`TAG_AHEAD_CANT`), 아직 찾는 중인 곡은 흐리게만(`YtmFallback.ahead`, `browse/Parts.kt aheadOf`/`AheadMark`). 찾기는 한 번에 한 곡씩, 기다리는 건 6곡까지(`lookForMark`).

테스트 변경(보고):
- 지움: `CanvasFitTest.noLiveGlowOnThePhoneShapedWindows`(사용자 요청으로 뒤집은 동작).
- 바꿈: `BehaviourTest` CV1·CV1b(폰). 12-09 CA1("폰은 Canvas 둘레에 앰비언트 없이 거울만")을 확인하던 두 줄을, 이번 요청(폰 화면 캡처 "여기 앰비언트 캔버스 평균값 안들어감")대로 "폰도 영상 평균색"을 확인하게 뒤집음. CA1은 이로써 폐기.
- 바꿈: `YtmFallbackTest`의 "양쪽 다 없음" 경우 — 줄이 하나도 없는 답은 이제 "없음"이 아니라서, 다른 곡의 줄만 온 답으로.
- 새로: `ListFallbackTest` +4, `YtmFallbackTest` +3, `YtmCatalogTest` +4, `BrowseDataTest` +1, `AheadMarkTest` 2, `AppleMotionTest` +2, `AppleWebTest` +1, `PairsOverlayTest` +1.

모르는 것(고쳤다고 하지 않음):
- 사용자의 휴대폰에서 YouTube Music 검색에 노래가 왜 안 오는지. 두 번 틀리게 짐작해 보고함(방문자 ID·`gl` 없음 → 클라우드에서 같은 답이라 되돌림 / 로그아웃 → 사용자 "로그인해도 똑같단다"). 줄 읽는 순서는 세 번째 가설일 뿐. 자가 진단 "search answer: rows as they came" 줄이 실제 답을 보여 줌. 앨범 페이지 길은 원인과 무관하게 동작.
- NEO JAPAN 1:56 화면에서 ディストピア 뒤 줄이 통째로 없는 것. `Pairs.overlay`는 줄을 지우지 않으므로 `retime`(줄 싱크 + 블로그 글) 또는 NetEase 답 쪽. 클라우드에서 blog.naver.com·NetEase가 막혀 재현 못 함.
- Apple 호스트는 클라우드에서 막혀 옮겨진 페이지의 토큰 위치를 못 봄. Canvas가 있는 곡은 Canvas가 먼저(이전 결정).
- 앱 연결부(`lookAhead`, 넘겨받기, `beforeMove`, `lookForMark`)는 자동 테스트 없음.

[실기기] ① JOJO 플리 목록에서 il vento d'oro·BLOODY STREAM 줄에 YouTube Music 로고 또는 "재생 불가" ② 그 앞 곡에서 ⏭ → Spotify의 다른 곡이 들리지 않고 바로 그 곡 ③ 앞 곡이 끝날 때도 같음 ④ YouTube Music 검색에 노래가 나오는지, 안 나오면 자가 진단 ⑤ 움직이는 커버(Canvas 없는 곡) ⑥ 폰·커버 화면이 아닌 폰 모양 창에서 Canvas 둘레 색 ⑦ NEO JAPAN ディストピア 줄.
- 실제 답으로 확인(GitHub 러너, 미국, `FallbackLiveProbe.rowsAndAlbumRoute`, 실행 49068369324): 새 순서로 읽은 검색 줄이 노래는 노래로, 앨범 줄(`row browse ALBUM`)은 앨범으로 나옴. 앨범 길만으로 BLOODY STREAM(Coda 싱글 페이지 → 262초 ATV), il vento d'oro(Golden Wind O.S.T vol.1 페이지), 夜に駆ける(THE BOOK 페이지)를 모두 찾음. 한국 휴대폰의 답은 여전히 못 봄.
- 전체 테스트(클라우드, 12-13): 단위 1238개 통과, 동작 테스트 17개 중 `BehaviourTest` CV1·CV1b만 실패(위의 뒤집은 규칙) → 고친 뒤 통과.

### 2.8.2: 설정 가사 출처 목록, 가사 화면에서 위로 쓸 때 겹침, NEO JAPAN 잘림 기록 (12-13, 스레드 "Fix missing lyrics lines and source list", 브랜치 `claude/project-thread-7wl1xi`, lrksn9 3840eeec 위)

사용자 12-13: "가사 출처 다시 정리했을텐데 여기 안바뀜"(설정 > 가사 화면), "가사화면에서 스크롤 업 했을때 겹침"(폰, 화면 2장), NEO JAPAN "여기 누락"(1:56 화면에서 목록이 ディストピア에서 끝나고 바로 출처 줄).

원인과 바꾼 것:
- 출처 목록(73876b4e): b84부터 yure.me·티스토리·다른 블로그는 `Fill`이 한 차례(`WebTop`, 셋 중 첫 자리)로 묻는데, 설정 목록은 셋을 따로 보여 줌. 이제 한 줄 "웹 (yure.me·티스토리·블로그)", 스위치 하나(`LyricsPrefs.WEB_ROW`, `rows`/`rowOn`/`setRow`/`setRowOrder`). 저장은 예전처럼 세 id라 이전 순서·스위치 그대로. 셋 중 하나만 꺼져 있었으면 줄은 켜짐으로 보이고, 줄을 끄고 켜면 셋 다 바뀜.
- 겹침(b1a16d2a): 가사 화면에서 위로 쓸면 작은 플래토가 맨 위(머리줄 자리)로 가는데, 머리줄(작은 커버, 제목, ＋)은 그대로 그려짐(⋮만 사라졌음). 이제 시트가 오르는 만큼 머리줄(`headerAlpha`)과 작은 커버(`PlayerLayout.thumbK` → `CoverStage` `coverK`)가 사라짐. 배경·미러·플레이어 쪽 시트의 큰 커버는 그대로.
- NEO JAPAN 잘림(06a86cbf, 고친 것 아님): NetEase·blog.naver.com이 클라우드에서 막혀 데이터를 못 봄. `Pairs.retime`은 페이지에 없는 싱크 줄을 남기므로(30% 미만 덮인 줄), 코드로는 NetEase 답 자체가 거기서 끝났을 가능성이 큼(추정). 자가 진단 "lyrics: now playing"에 ① 보이는 가사의 마지막 3줄과 시간 ② 이번 실행의 페이지-싱크 맞춤 최근 4번(`Pairs.Log`: 싱크 줄 수와 마지막 줄, 페이지 줄 수·찾은 수, 뺀 페이지 줄, 결과 끝)을 적음. 저장된 가사면 맞춤이 안 돌아 "none"이라 적고 "가사 출처 > 다시 찾기 뒤 다시"를 안내.

테스트(새로, 지우거나 약화한 것 없음): `SettingsTest.theWebPagesAreOneRowInTheSettingsList`, `LayoutTest.sheetFromTheLyricsLeavesNothingUnderTheRaisedBlock`(모든 기기의 한 칸 가사 화면, 시트 0~1 21단계: 작은 플래토 상자가 머리줄·작은 커버에 닿으면 둘 다 0.25 이하, 다 올라가면 0), `FillTest.eachRetimeIsDescribedForTheSelfTest`.

[실기기] ① 설정 > 가사 > 번역·발음 채우기에 "웹 (yure.me·티스토리·블로그)" 한 줄 ② 폰 가사 화면에서 위로 쓸 때 머리줄·작은 커버가 작은 플래토 밑에 안 보임 ③ NEO JAPAN을 가사 출처 > 다시 찾기 후 1:56 지나서 자가 진단 보내기(잘림 원인 확인용).

### 2.8.2: b105 제보 — 레일 글자, 스플릿 카드 크기, 검색 소스 세그먼트, 재생처 로고, 앨범 곡 줄 전환 (12-13, 스레드 "Polish rails, search filter and source logo", 브랜치 `claude/project-thread-dy671a`, lrksn9 3840eeec 위)

- 레일 글자(사용자 "글자를 실시간으로 줄여서 어색해짐"): 접히는 카드를 좁은 폭으로 다시 재서 글자가 매 프레임 줄바꿈됐음. `FoldingRail`이 카드에 `LocalRailCard`(원래 폭)를 주고, `CoverCard`·`SquareCard`의 글자는 `keepRailText`로 원래 폭에 배치, 카드가 자기 모양으로 잘라냄(`clipRailCard`). 커버만 가운데 기준으로 잘림(이전과 같음). 접히지 않는 레일은 그대로.
- 스플릿 카드 크기(사용자 "커버화면보다 커서 보이는 정보가 너무 적음"): 카드 크기가 창 폭 기준(폴드 울트라 안쪽 184dp)이라 스플릿 왼쪽 칸(~351dp)에 두 장. `Win.railDp(pageW)`: 같은 규칙을 칸 폭에(→ ~133dp, 커버 화면 140dp와 비슷), 창 전체면 `squareDp` 그대로, 태블릿은 상한 156dp라 변화 없음. `rememberRailDp()`가 스플릿으로 가는 동안 `SplitMove`로 창 크기→칸 크기로 함께 줄어듦(최근 타일과 같은 방식, 1dp 바뀔 때만 다시 그림). 홈(Spotify·YTM·내 기기), 아티스트 레일, 리캡 레일. 최근 타일·탐색·그리드는 그대로. (12-02의 "창 기준이라 스플릿에서 안 바뀜" 규칙을 이번 요청으로 바꿈)
- 검색 소스(카드 A안 "한 줄 세그먼트 + 미끄러지는 강조"): `browse/ScopeSegments.kt` `SegmentedPicker`. 반투명 트랙 하나에 네 칸, 칸 폭 = 글자 + 여백(좁으면 14→6dp), 남는 폭은 고르게. 고른 칸은 옅은 강조색 캡슐(하단 바 탭과 같은 색 농도), 하단 바 탭 스프링(`Dock.LENS_*`)으로 미끄러짐, 글자는 강조색. 탭·선택 의미(Role.Tab, selected) 유지.
- 재생처 로고(사용자 "글자로 하지 말고 걍 로고로"): 품질 줄 앞의 "Spotify · "를 소스 동그라미 로고로(`SourceMark`, 계정 팝업 `SourceBadge`와 같은 색·글리프). 글자 높이 정도(sp×1.1dp), 5dp 띄우고 글자와 함께 가운데 정렬. 이름은 TalkBack 설명으로만(폴백이면 "YouTube Music (폴백)"). `Quality.line(s, name)` 함수와 그 테스트는 그대로 둠.
- 앨범 곡 줄(사용자 "앨범아트 전환은 좋아졌는데 곡 줄바꿈이 튐", 13:17 녹화 프레임으로 확인: 스플릿↔전체 전환에서 곡 줄이 반쪽 모양인 채로 넓은 폭에 매 프레임 다시 배치되다 끝에 한 줄짜리 넓은 모양으로 한 번에 바뀜): `AlbumRowMorph`. 두 모양을 각자 끝 폭(반쪽 = `toW`, 넓은 쪽 = 페이지 폭)에 한 번만 배치하고 전환 동안 머리와 같은 `wideness`로 교차 페이드, 줄 높이도 사이 값. 멈춰 있을 땐 한 모양만 그림. `AlbumHead.Song`은 손대지 않음(폴백 표시와 충돌 방지). 코디네이터는 "곡이 바뀔 때 제목"으로 전달했지만 녹화는 스플릿 전환의 곡 목록이라 그쪽으로 고침.
- 테스트: `RailTextTest`(접힌 카드 글자 폭·높이 = 온전한 카드), `B105PolishTest`(칸 폭 카드 크기, 전환 중 계단 없음, 세그먼트 폭·캡슐 위치·화면 배치·선택, 검색 페이지가 세그먼트 사용, 품질 줄 로고, 곡 줄 교차 페이드). 기기 확인 전.

### 2.8.3: b106 제보 — 폴백이 다른 곡을 틂, YouTube Music 검색의 곡이 레일 아래, 폴백 중 재생 표시·가사·재생목록 이름 (12-13, 스레드 "Fix fallback and b105 feedback", 브랜치 `claude/project-thread-lrksn9`, b106 e5972685 위)

제보(12-13 15:46~16:02 KST, b106, 자가 진단 `reports/20261213-155009_next-2.8.2_SM-F956N_wqna`):
"블러디 스트림 대체곡인데 왜 죠죠 그 피의 운명이 나오는거야", "검색하면 나오는구만", "풀백 재생중에 현재 재생중 표기 안해줌",
"유튜브 풀백에 대해서 번역 가사가 안붙는 경향이 있음", "풀백에서 재생목록 이름 안뜨는 문제",
"그럼 지금 사이렌 구현은 유튜브 무직 로그인이 필수가 아니야?" → (필수로 하자는 제안에) "ㅇㅇ".
("번역가사 붙이면 싱크 날아가는 경우도 있음"과 "나무위키 가사 있는데 못불러옴"은 가사 스레드 몫.)

자가 진단과 코드로 확인한 것:

- **다른 곡이 나온 까닭** = `YtmFallback.pick`의 "같은 아티스트 + 3초 안 + 제목이 다른 문자"(일본어 제목의 로마자 표기를
  받으려던 규칙). 한국 YouTube Music의 곡 검색 답에는 Coda의 'BLOODY STREAM' 줄이 없고 같은 가수·비슷한 길이의
  'JoJo Sonochino Kioku…'가 있어 그 규칙에 걸렸다(b106 코드에서 테스트로 재현). 곡 검색에서 맞았으니 앨범 길은 가 보지도 않았다.
  기록에 같은 종류가 더 있었다: 가라오케('原曲歌手:…', 歌っちゃ王), 'Giorno Ver.' 자리에 'Diavolo Ver.',
  'EDM ARRANGE VER.' 자리에 원곡.
- **검색에 곡이 없어 보인 까닭** = 답에는 곡이 20줄 왔는데(로그인 상태) `browse/YtmSearch.kt`가 아티스트·앨범·재생목록
  레일 셋을 먼저 그리고 곡을 그 아래에 그렸다. 로그아웃 상태의 한국 답에는 곡 줄이 정말 없다(곡 필터 0줄).
  앞서 말한 세 추정(방문자 ID, 로그아웃이라서, 줄 읽는 순서)은 틀렸거나 일부였다. 화면 배치를 안 봤다.
- **재생목록 이름** = Spotify는 재생 위치를 이름 없이 주고 이름은 그 곡이 재생되는 동안 `UpNext`가 묻는다.
  `startStandIn`은 위치를 아예 모를 때만 이름을 물어서, 주소만 아는 위치는 이름 없이 남았다(코드로 확인. 기기에서
  Spotify 요청 실패로 빈 것일 가능성은 남음).
- 스크린샷의 'BLOODY STREAM ～mito remix ver.～'(5:10)는 플리의 곡 그대로다(기록: want '… - 〜mito remix ver.〜' 309s).
- 움직이는 커버: "web player token: token read"(2.8.2의 고침이 기기에서 됨).

바꾼 것:

- `YtmFallback.pick`: 다른 문자 제목은 **같은 앨범일 때 하나뿐이면**만. 다른 문자 아티스트는 같은 앨범이거나 후보의
  아티스트가 하나일 때만. 제목에 든 버전 표시(Giorno Ver., EDM ARRANGE VER., remix…)가 찾은 줄에 없으면 버림
  (`lacksVersion`; 'Single Version' 같은 뜻 없는 표시는 봐줌). 버전 낱말에 mix, orgel, music box, lofi, arrange, edit, demo,
  표시에 原曲歌手·オルゴール·ガイド·インスト·リミックス·アレンジ. 마지막 규칙(영상)은 같은 아티스트 + 제목 낱말이 통째로 든 줄만.
  근거가 없으면 안 틀고 "재생 불가"다.
- `YtmFallback.albumTracks`가 연 앨범과 읽은 줄을 기록(자가 진단 "fallback mode: last stand-ins"), 기록 24줄 → 60줄.
- 자가 진단 "search answer"가 첫 앨범 페이지의 줄 모양도 적음(로그인 상태의 앨범 줄에 길이가 0으로 읽히는 까닭을 보려고).
- `YtmSearch.kt`: 곡이 맨 위, 레일은 그 아래. 로그아웃이고 곡이 없으면 "설정 > 계정에서 로그인" 한 줄(세 언어).
- 폴백 곡이 재생 중이면 그 곡이 대신하는 목록의 줄에 재생 표시(`NowPlaying.standsFor`, `YtmFallback.stoodFor`).
- 폴백 곡의 가사는 목록의 원래 곡 이름·앨범·길이로 찾고 그 곡의 것으로 저장·연결(`LyricsStore.asks`). 길이 없이 온
  폴백 곡은 목록 곡의 길이를 씀.
- `StandInPlace`(ListFallback.kt): 이름 없는 위치는 항상 이름을 물음.
- **폴백 모드는 YouTube Music 로그인이 필수**(사용자 결정 12-13 16:05 KST): `YtmFallback.on` = 스위치(`chosen`) + 로그인.
  로그아웃 상태에서 설정 > 계정의 스위치를 켜면 로그인 창이 뜨고(`YtmFallback.turn`) 로그인할 때까지 꺼진 채로 보임.
  로그아웃하면 `YtmAuth.signOut` → `YtmFallback.signedOut` → 안내 한 줄, 새 대역은 찾지도 시작하지도 않음(재생 중이던
  대역은 끝까지). 다시 로그인하면 스위치가 켜져 있던 대로 돌아옴. 첫 실행 안내의 폴백 단계와 로그인 단계에 한 줄씩.
  Premium이 아닌 계정 + 로그아웃이면 폴백이 없으니 Spotify 곡은 재생되지 않음(로그인 안내가 스위치 아래에 보임).

일부러 바꾼 테스트: `YtmFallbackTest.theSameSongIsTakenOverAVideoOrAnotherVersion`의 '夜に駆ける → Racing into the Night
(같은 가수, 길이 같음)'는 이제 null(같은 앨범이 아님: 실제로 다른 녹음), `aStrangersVideoOrAnotherSongIsNeverTaken`의 로마자
경우는 양쪽에 같은 앨범을 준 것으로. 새 테스트: `anotherSongOfTheArtistsAtTheSameLengthIsNotTheSong`(b106 기록의 줄 그대로),
`YtmSearchOrderTest`, `PlayingBarsTest`의 대역 경우, `LyricsLookupTest.aStandInsLyricsAreAskedForAndKeptAsTheListsSong`,
`ListFallbackTest.aPlaceKnownWithoutItsNameStillHasItsNameAsked`, `TourTest.fallbackModeNeedsYouTubeMusicsSignIn`.

확인 안 된 것([실기기]):

- [ ] JOJO 플리의 BLOODY STREAM: 진짜 곡이 나오거나 "재생 불가". 다른 곡은 안 나옴. (한국 답에서 앨범 길이 Coda의 싱글을
      찾는지는 기기에서만 알 수 있음. 못 찾으면 자가 진단의 "album pages for 'BLOODY STREAM'" 줄이 까닭을 말함)
- [ ] YouTube Music 검색(로그인): 곡이 맨 위
- [ ] 폴백 곡 재생 중: 목록 줄의 재생 표시, "재생 중" 줄의 재생목록 이름
- [ ] chase(batta) 폴백: 번역 가사가 붙는지 (이 변경으로 고쳐진다는 확인은 없음)
- [ ] 로그아웃 상태에서 폴백 스위치 켜기 → 로그인 창, 로그인 뒤 켜짐. 로그아웃 → 안내가 뜨고 폴백이 멈춤
- 앱 배선(`SirenApp.startStandIn`, `lyrics.asks`, 설정의 스위치 줄)은 자동 테스트가 없음.

#### 2.8.3 추가: YouTube Music 검색 구성, 곡 줄의 ⋮ 메뉴, 커버 화질 (12-13 16:22~16:30 KST 제보)

제보: "똑같은 괴꽃 검색시 뜨는 정보 차이."(Siren 검색 화면 + YouTube 앱 화면), "빗코드 검색결과도 참고"(BitChord의 Videos 탭),
"유튭뮤 검색 결과에도 삼점메뉴 넣기"(검색 줄과 YouTube Music 재생목록 페이지의 줄), "썸네일로 만든 앨범커버 화질은 이게 최선이야?".

확인한 것:

- 사용자 화면(16:21)의 "노래" 목록에는 팬이 올린 가사 영상·라이브 영상·커버가 위에 있고 노래(常熱 등)는 그 아래였다.
  로그인 상태의 한국 답은 선반 없는 한 목록으로 오고(자가 진단 15:50 "shelves [], 25 rows") 줄마다 종류는 `videoType`
  (ATV = 음원, OMV = 공식 영상, UGC = 올린 영상)로만 구분된다. 앱은 그 줄을 전부 SONG으로 읽어 한 목록에 그렸다.
- BitChord의 방식(코드 복사 없음, `/home/user/ref/BitChord` 읽기만): 종류마다 필터 하나를 붙인 검색 요청(전체/노래/동영상/앨범/
  아티스트/재생목록), 전체 탭은 종류별로 묶음.
- 커버: 곡의 커버(googleusercontent)는 주소에 크기가 들어 있고 544×544로 받고 있었다. 영상 줄의 그림(i.ytimg.com)은 줄에 실린
  것 그대로나 480×360(4:3, 위아래 검은 띠)이었다.

바꾼 것:

- `YtmItem.isVideo` / `official`. `browse/YtmSearch.kt`: 답의 줄을 **노래**(`ytmSongs`)와 **동영상**(`ytmVideos`, 공식 영상 먼저)으로
  나눠 노래를 위에, 동영상은 제 제목 아래 따로. 동영상 줄(`YtmVideoRow`)은 16:9 그림(mqdefault), 제목, "올린 이 • 조회수"
  (`ytmVideoLine`: 앞의 "동영상" 낱말과 길이를 뺌), 끝에 길이(`ytmLength`), ⋮. YouTube Music만 검색할 때(검색 범위 = YouTube Music)
  위에 **전체 / 노래 / 동영상 / 앨범 / 아티스트** 탭(`YtmTab`, `SegmentedPicker`; 탭마다 `YtmCatalog.searchList(q, params)` 한 번,
  `PARAMS_VIDEOS`, `PARAMS_ALBUMS` 새로). 전체 탭은 노래 8줄 + 동영상 5줄에 "모두 보기"가 그 탭으로. 다른 소스와 함께 볼 때는
  탭 없이 노래 5줄 + 동영상 3줄.
- `YtmCatalog.searchOnce`: 곡 필터의 줄을 먼저(YouTube Music이 곡에 매긴 순서), 그다음 일반 답의 줄. 같은 곡이 양쪽에 있으면 자리는
  그대로 두고 빈 칸(앨범, 길이 등)만 다른 쪽 줄에서 채움(`SearchBuilder.filled`).
- ⋮ 메뉴: `ItemMenu.isYtmSong`(검색 줄 `YTM_ROW`, 페이지 줄 ysong/yvideo). `TrackRow`와 앨범 페이지의 `Song` 줄에 ⋮, `ItemSheets`에
  YouTube Music 곡의 메뉴: 재생, **다음에 재생**(`LocalPlayback.playNext`: 재생 중인 곡 바로 뒤. 폰 플레이어가 재생 중일 때만 되고
  Spotify가 재생 중이면 "지금은 넣을 수 없어요" 안내), 공용 플레이리스트에 추가, 앨범으로 이동, 아티스트로 이동, 곡 라디오, 공유.
  Spotify 대기열·Spotify 재생목록 추가·"Spotify에서 열기"는 넣지 않음(Spotify 곡만 받음).
- 커버: `ytm/YtmArt.kt`(주소만 다루는 순수 함수). 플레이어 커버(`TrackArtStore.cached`)는 곡이면 1200×1200, 영상이면
  maxresdefault(1280×720) → hq720 → (줄에 실린 것) → sddefault → hqdefault 순서로 받아지는 첫 번째. 영상 그림은 가운데 정사각형으로
  자름(4:3이면 검은 띠 없는 16:9 띠의 높이, `YtmArt.square`). 디스크에는 가장 큰 주소의 이름으로 저장해 전에 받은 작은 것을 쓰지 않고,
  거울 시트도 같은 이름을 씀(`sheetKey`). 페이지 머리 그림(`YtmPages.bigThumb`)도 영상이면 가장 큰 것부터(`Images.bytes`가 없으면
  아래로). `Track.artUrl` 자체는 그대로(잠금 화면·알림은 그 주소를 그대로 씀).

일부러 바꾼 테스트: `YtmCatalogTest.searchKeepsSongsVideosAndCardsApartAndSkipsPodcasts`의 곡 순서
(`6ZUIwj3FgUY, Y8JFxS1HlDo, KkW4bJ9C0eA` → `Y8JFxS1HlDo, KkW4bJ9C0eA, 6ZUIwj3FgUY`: 곡 필터의 줄이 먼저), `YtmPagesTest`의 bigThumb
(영상 그림은 이제 가장 큰 것을 물음. 영상 주소가 아닌 것은 그대로라는 줄은 남김). 새 테스트: `YtmArtTest`, `ArtTest`의 YouTube 커버 둘,
`YtmSearchOrderTest`의 다섯(사용자 화면의 줄 그대로), `YtmSongMenuTest`, `LocalPlaybackTest`의 다음에 재생 둘, `FallbackLiveProbe.kindFilters`.

테스트를 쓰다 알게 된 것: Robolectric에서 화면을 띄운 채 테스트가 끝나기 직전에 전역 상태(`ytmTab`)를 바꾸면, 메인 루퍼에 남은
한 단계가 버려져 그 JVM의 뒤 테스트들이 전부 "불러오는 중"에 멈춘다(앱의 문제가 아님). 화면을 내린 뒤 상태를 되돌리고 루퍼를 비운다.

확인 안 된 것([실기기]):

- [ ] YouTube Music 검색(로그인): 노래가 위, 동영상은 따로 16:9 줄, 공식 영상이 먼저
- [ ] 검색 범위를 YouTube Music으로: 전체/노래/동영상/앨범/아티스트 탭이 각각 줄을 보여 줌
- [ ] 검색 줄과 YouTube Music 재생목록·앨범 페이지의 줄에 ⋮, 메뉴의 각 항목(특히 "다음에 재생")
- [ ] YouTube Music 곡·영상의 플레이어 커버가 선명하고 영상 커버에 검은 띠가 없음
- 인증 표시와 올린 날짜는 넣지 않음: 사용자 화면의 YouTube Music 줄에는 "올린 이 • 조회수"만 있고 날짜가 없다. 인증 표시가 답에
  오는지는 확인하지 않았다.
- 앱 배선(`AppShell.ytmNext/ytmRadio`, `PlayRouter.playNext`)은 자동 테스트가 없음.

### 2.8.2: b106 chase(batta) — 나무위키 손 연결 실패, 번역 붙이면 싱크 사라짐 (12-13, 스레드 "Fix missing lyrics lines and source list", 브랜치 `claude/project-thread-7wl1xi`, lrksn9 e5972685 위)

사용자 12-13: "나무위키 가사 있는데 못불러옴"(내장 브라우저에 chase 문서와 가사가 보이는데 '이 가사 연결'이 "가사를 불러오지 못했어요"), "번역가사 붙이면 싱크 날아가는 경우도 있음", "싱크도 chase였음 풀백"(폴백 YouTube Music 곡, 길이 0).

- 조사(클라우드·CI): namu.wiki는 GitHub 러너에 403(12-06 실행도 문서 없음), 클라우드에선 닿지 않음 → 문서 모양은 못 봄. `NamuLiveProbe`(SIREN_LIVE=1, namu-probe.yml 푸시 트리거에 이 브랜치 추가): LRCLIB chase 대부분 145 s·37줄, 앱 싱크 선택은 길이 145 s → LyricsPlus 34줄, 길이 0 → Apple Music(lrc.red) 35줄 145.4 s 일본어. 길이 0은 싱크 선택을 틀리게 하지 않음.
- 추정(기기 확인 전): ① 앱이 직접 보낸 나무위키 요청이 봇 확인에 막혀 빈손 → "불러오지 못했어요". ② 페이지 줄이 보이는 싱크 가사와 맞지 않으면 예전 `link()`가 싱크 없는 페이지 줄로 바꿔 저장 → "싱크 날아감".
- 수정: 내장 브라우저 버튼이 화면 페이지 HTML(`evaluateJavascript` outerHTML, 최대 4 MB, 3 s)을 함께 넘기고, 앱 요청이 빈손이면 그걸 읽음(`Namuwiki.fromHtml`, `webMatchOf`). 화면이 봇 확인이면 읽지 않음(우회 아님: 사용자가 브라우저에서 직접 연 페이지). 보이는 싱크 가사가 있는데 줄이 안 맞으면 저장하지 않고 `Outcome.NO_FIT` "이 페이지 가사가 지금 싱크 가사와 줄이 맞지 않아 붙이지 않았어요 (싱크는 그대로예요)". 싱크 가사가 없는 곡은 예전처럼 페이지 줄 그대로.
- 자가진단 "lyrics: now playing"에 "last link by hand (this run)": 출처, HTTP 코드, 페이지 줄 수, 무엇 위에 놓았고 결과, 거절 이유. `Pairs.Log`에 맞추지 못한 retime(찾은 줄·글자 비율)도 남김.
- 테스트: LyricsLinkTest 3개 추가(화면 페이지로 연결, 안 맞으면 싱크 유지·NO_FIT, 브라우저 답 해독). `anotherSongsLinesDoNotReplaceTheSyncPickedByHand`의 기대값 NOTHING → NO_FIT(같은 거절, 이유를 말함).
- 확인 필요(기기): chase에서 '이 가사 연결' → 결과 문구, 바로 자가진단 → "last link by hand"와 "page on synced lines" 줄. NO_FIT이 나오면 그 줄에 왜 안 맞았는지 숫자가 있음.

### 공용플리 직접 곡 추가: 검색에서 체크해서 한 번에 추가 (12-13 KST, 브랜치 `claude/project-thread-wufme2`)

사용자 12-13 16:19 KST "공용플리 직접 곡추가 기능=> 바로 검색메뉴 호출해서 체크후 추가하기", 16:20 "영상으로 올라오는 라이브 버전도 추가 가능하게".

- 공용플리 페이지: 곡 목록 맨 위에 "곡 추가" 줄(＋ 스퀘어클, 강조색), ⋯ 메뉴에도 "곡 추가". 누르면 검색 탭이 바로 열리고
  검색창이 키보드를 받음(`BrowseModel.pickSongsFor`).
- 선택 모드(`browse/SongPick.kt`, `LocalSongPick`): 검색 탭과 거기서 연 페이지(앨범·아티스트·플리)의 모든 곡 줄(`TrackRow`)이
  ⋯ 자리에 체크 상자(스퀘어클, 체크하면 강조색 + 흰 ✓)를 달고, 탭하면 재생 대신 체크/해제. 내 기기·Spotify·YouTube Music
  곡과 영상 모두. 앨범·아티스트 줄은 그대로 페이지를 엶. 플리에 이미 있는 곡은 흐린 ✓, 탭하면 "이미 이 플레이리스트에 있는 곡이에요".
- 아래 바(`PickBar`): 하단바와 같은 유리(`frosted`), ✕(취소, 플리로 돌아감) · "<플리>에 추가" / "N곡 선택됨" · 강조색 "추가".
  추가 → 체크한 순서대로 `UnifiedPlaylists.addEntries`(Spotify 사본은 기존 배치로), 검색이 닫히고 플리 페이지로, "N곡을 추가했어요".
  검색창 ✕, Back, 다른 탭으로 가면 선택 모드가 끝남(추가 없음).
- 라이브 영상: YouTube Music 검색 결과 아래, 선택 모드에서만 "영상·라이브 버전" 줄들(`YtmCatalog.searchVideos`, 동영상
  필터 `PARAMS_VIDEOS` = 노래 필터 형식의 "IQ"). 업로드(UGC)·공식 영상 모두 `ytm:` 항목으로 들어감. 검색 범위 "전체"에는
  원래 YouTube Music이 없으므로 영상은 YouTube Music 칸을 골랐을 때 보임.
- 검색 코드는 다른 스레드가 고치는 중이라 `Search.kt` 한 줄(YouTube Music 칸 뒤에 `PickVideos`)만 바꿈. `YtmSearch.kt`는 안 건드림.
- 테스트: `SongPickTest`(모델: 세 출처 + 영상 순서대로 추가, 중복 안 됨, 떠나면 끝남), `SongPickPageTest`(동작 JVM: 체크 상자,
  탭은 재생 안 함, 앨범 줄은 그대로, 추가 바, 공용플리의 "곡 추가" 줄), `YtmCatalogTest.videoSearchAsksTheVideosFilterAndKeepsEachVideoOnce`.

확인 안 된 것([실기기]):

- [ ] 공용플리 > 곡 추가 → 검색이 열리고 키보드가 뜸, 체크 → 추가 → 플리에 순서대로 들어감
- [ ] YouTube Music 칸에서 "영상·라이브 버전"이 나오고 추가한 라이브 영상이 공용플리에서 재생됨 (동영상 필터 값은 기기에서만 확인 가능)
- [ ] 키보드가 올라온 상태에서 추가 바가 하단바 위에 보임

### 2.8.3 병합 메모 (12-13, `claude/project-thread-lrksn9`)

가사 쪽(`7wl1xi` @39870af5)과 공용플리 곡 추가(`wufme2` @8b7b4670)를 병합. 겹친 곳과 정한 것:

- `YtmCatalog.PARAMS_VIDEOS`는 양쪽이 따로 만들었다. 곡 추가 쪽 값(곡 필터 꼴)을 남기고 검색 탭도 그것을 씀. 다른 꼴(아티스트 필터 꼴)은
  `FallbackLiveProbe.kindFilters`가 같이 물어 본다.
- `TrackRow`: 곡 고르기 중이면 체크 줄(`PickRow`), 아니면 YouTube Music 곡에도 ⋮.
- 곡 고르기 중의 YouTube Music 결과: 전체 탭의 "동영상" 묶음은 그리지 않고 아래의 `PickVideos`(체크 가능, 20줄)가 대신한다.
  동영상 탭의 줄(`YtmVideoRow`)은 곡 고르기 중이면 체크 줄로 그린다. 종류 탭을 골랐을 때는 `PickVideos`를 덧붙이지 않는다.
- `next/build.gradle.kts`의 따로 도는 테스트 목록에 `SongPickPageTest`와 `YtmSearchOrderTest` 둘 다.

### 2.8.3 추가: Spotify 모드에서 공용 플리의 YouTube Music 곡이 안 보임 (12-13 17:36 KST 제보)

제보: "풀백모드 개선-spotify모드에서 spotify만 띄우지 말고 유튜브도 같이 띄우게", "이런 이야기야"(화면 둘: YouTube Music 모드의 공용 플리
'괴' = "Spotify 3 · YouTube Music 5", Spotify 모드의 '괴' = IHAIVAL의 Spotify 재생목록 "3곡 · 11분").

까닭(화면과 코드): Spotify 모드에서 연 것은 공용 플리가 아니라 `SpotifySync`가 만든 **Spotify 쪽 사본**이다. 사본에는 Spotify 곡만
들어가므로(`sendable`) YouTube Music 곡이 없다. 사본은 "곡 추가" 대상 목록에서만 빼고 있었고(`linkedSpotifyIds`), 여는 길은 그대로였다.

바꾼 것: `SpotifySync.appPlaylistOf(spotifyId)`, `SharedPages.sharedOf`, `BrowseHost.Page`의 `Route.Detail`에서 사본이면
`SharedDetailPage`(공용 플리 화면: 모든 곡과 소스 배지, 재생은 `playShared`로 목록 순서대로)를 그림. 어디서 열든(보관함, 홈, 검색,
"재생 중" 줄) 같은 길. 공용 플리가 지워졌으면 사본은 다시 보통 Spotify 재생목록.

테스트: `SharedCopyPageTest`(따로 도는 묶음), `SpotifySyncTest`의 `appPlaylistOf`.

확인 안 된 것([실기기]): Spotify 모드에서 '괴'를 열면 8곡이 배지와 함께 보이고 순서대로 재생되는지. 보관함 목록의 사본 줄 자체(커버,
곡 수)는 그대로 Spotify 것. 페이지를 열지 않고 사본을 바로 재생하는 길(있다면)은 Spotify 3곡만 재생.

### 2.8.3: b106 — 플리 스크롤 때 제목 겹침, 곡 전환 애니메이션 랜덤·데모 (12-13, 스레드 "Polish rails, search filter and source logo", 브랜치 `claude/project-thread-dy671a`, lrksn9 위)

- 제목 겹침(사용자 "플리 스크롤할때 위에 제목 겹쳐지네", 폰 스크린샷): 스크롤하면 상단 바 뒤 받침이 테마 단색이 바 아래끝까지 옅어지는 그라데이션이라 제목 줄에선 반쯤 비쳐 곡 줄이 제목과 겹쳐 보였고, 앨범 색이 깔린 페이지에선 색도 안 맞았음. `PageFrame`이 스크롤 시 페이지 자기 배경(색 + 앨범 워시, 같은 위치의 같은 빛)을 목록 위에 다시 그려 상태바~바 아래끝(+60dp)까지 꽉 채우고 그 아래 18dp에서 사라지게(`PageBar`, 마스크). 모든 페이지 공통. `PageBarTest`(실제 화면 픽셀: 제목 줄 = 페이지 색, 바 아래 = 곡 줄; 예전 코드에선 실패 확인).
- 랜덤(사용자 "곡 전환 애니메이션 랜덤모드 추가(토글로 넣고 빼기)"): `ArtChange.Style.RANDOM`을 자동·버튼 둘 다에. 바뀔 때마다 풀에서 하나(풀에 둘 이상이면 직전 것 제외, `ArtChange.resolve`). 풀은 얼룩 번짐·겹쳐 바뀜·밀어내기·줌·원형 퍼짐·쓸어 넘김, 처음엔 전부, 둘 중 하나라도 랜덤이면 "랜덤에 넣을 애니메이션" 그룹에 스타일마다 스위치. 마지막 하나는 못 뺌. 저장 키 `art_change_pool`.
- 데모(사용자 "애니메이션 데모 추가"): 설정 > 곡 전환 애니메이션 맨 위에 샘플 커버 두 장(두 색 대각 + 링, 사진 없음). 스타일을 누르면 그 애니메이션이 플레이어와 같은 규칙(`ArtChange`의 페이드·크기·이동·원형·쓸기 마스크, Android 13+ 얼룩 셰이더)으로 재생, 그림을 누르면 다시. 밀기는 밀어내기 모양으로, 랜덤은 풀에서 골라 보여 줌. `ArtChangeRandomTest`.
- 기기 확인 전.
- 재생 중 줄(사용자 "이 화면들에서 재생기기가 왼쪽으로 붙는것, 폰트 바뀌는것 수정", 폴드 울트라 전체 화면·스플릿 가사·가로): 넓은 줄(한 줄 캡슐)에서 플리 이름과 기기 이름이 둘 다 `weight(fill = false)`라 짧은 이름("괴") 바로 뒤에 기기 이름이 붙었고, 기기 이름은 14sp 보통 굵기라 폰 줄(13sp 세미볼드)과 달랐음. 예전 measureWide대로 `StripWide.fit`: 플리 왼쪽(잘리지 않음), 기기 이름은 오른쪽 끝 아이콘 옆에 오른쪽 정렬(아이콘 상자 8dp 안까지), 남는 폭이 72dp 미만이면 접힘. 글자는 폰 줄의 두 스타일 그대로(플리 16sp, 기기 13sp, 둘 다 세미볼드). `StripWideTest`(예전 코드에선 기기 이름 끝이 71dp, 기대 562dp로 실패 확인).

### 카드 위젯 (12-13, `claude/project-thread-11kh9x`, 기준 `lrksn9` @bb22ecc7)

사용자 "위젯 구현 시작하자" + 기준 그림(흐린 커버 배경의 어두운 카드, 가운데 커버, 제목·아티스트, 버튼 줄, 아래 양끝 시간)
"이거 베이스에 버튼 다 사이렌걸로 바꾸고 다음재생,가사버튼 추가". 카드(17:47 KST): 가사·계속 재생 버튼은 버튼 줄 양끝.
**정정(18:04 KST "뭔가 이해를 잘못했는데 / 위젯에서 가사랑 재생중이 나오는거야")**: 두 버튼은 앱을 여는 게 아니라 위젯 자체를
가사 면·계속 재생 면으로 바꾼다(처음엔 앱의 가사 화면·대기열을 여는 버튼으로 잘못 만들었음). 카드(18:03 KST): 막대 위젯도 같은 모양으로.

- 위젯 둘: 2.5.2의 막대(4x1, `NowPlayingWidget`)와 새 카드 `NowPlayingCard`(4x4, 3x3쯤까지 줄일 수 있음). RemoteViews만 씀
  (새 라이브러리 없음, Glance 안 씀). 곡·커버·▶/⏸는 같은 `WidgetSnapshot`, 그리는 곳도 같은 `NowPlayingWidget.follow`.
- 모양(`widget/CardLook.kt`, 앱 상태를 모르는 순수 코드): 버튼은 플레이어의 `Glyphs`를 비트맵으로 그린 것(모양 구현은 하나),
  ▶ 뒤 원 없음. 커버는 256px 이하 + 둥근 모서리, 배경은 커버 가운데를 1.75배로 키워 카드의 어두운 바탕(#24272A) 아래 13%만
  비치게. 제목은 곡 제목 그대로(대문자로 안 바꿈). 모서리는 런처의 위젯 모서리 값. 막대 위젯도 같은 바탕·배경·글리프
  (`CardLook.bar`; Material You 색과 ▶ 뒤 원, 옛 벡터 아이콘 8개와 `values-night/colors_widget.xml` 삭제).
- 카드의 세 면(`CardMode`, 위젯 설정에 저장, 모든 카드 공통): 커버 / 가사 / 계속 재생. 양끝 버튼이 자기 면으로 바꾸고 다시 누르면
  커버로(`WidgetActions`의 `ACTION_LYRICS`·`ACTION_QUEUE`; 켜진 쪽 버튼은 흰색 + 1.12배, 플래토의 켜짐 표시와 같음). 가사·계속 재생
  면은 `widget_now_playing_card_panel.xml`: 위에 작은 커버 + 제목·아티스트, 가운데 내용, 아래 버튼·시간은 커버 면과 같은 것
  (`widget_card_controls.xml`).
- 가사 면: 지금 부르는 줄이 맨 위(17dp 굵게 흰색 + 번역 13dp), 그 뒤 줄들은 작고 흐리게(번역 포함), 넘치면 잘림. 크레딧 줄·빈 줄은
  뺌(`CardLines.of`, 미리보기와 같음). 발음(Sing)은 안 보임. 재생 중에는 300ms마다 줄을 보고 줄이 바뀔 때만 그 글자만 보냄
  (`partiallyUpdateAppWidget` + `CardLook.lyricStep`): 텍스트 뷰 두 개를 번갈아 쓰는 `ViewFlipper`라 새 줄이 아래에서 올라오며
  바뀜(`anim/widget_lyric_in·out`). 시각은 가사 화면과 같이 `heardAt` − 곡별 오프셋. 시간 정보 없는 가사는 스크롤 목록.
  찾는 중 / 못 찾음 / 곡 없음은 글자로.
- 계속 재생 면: "계속 재생 · <재생 출처>" 아래 다음 곡 목록(제목·아티스트, 30줄까지, 스크롤). 줄을 누르면 그 곡 재생
  (`ACTION_ROW` → `SirenApp.playFromQueue`, 앱의 대기열 줄과 같은 동작). 커버는 안 넣음(곡마다 비트맵이 필요).
- 시간: 왼쪽은 `Chronometer`(재생 중 혼자 감), 오른쪽은 곡 길이. `WidgetSnapshot`에 길이·위치·그 위치의 시계를 더함. 플레이어의
  주기 보고로는 다시 그리지 않고(`DRIFT_MS` 1.5초 안이면 그대로), 탐색·⏸·곡 바뀜은 바로 반영. 시계 값은 저장하지 않음.
- 앱 열기: 커버(다른 면에서는 위의 곡 줄) = 플레이어, 가사 글자 = 가사 화면, "계속 재생" 글자 = 대기열(`WidgetOpen` →
  `MainActivity.handle` → `AppShell`). 탭으로 앱이 막 켜졌으면 지난 대기열이 돌아오길 3초까지 기다림. 곡이 없으면 ⏮ ▶/⏸ ⏭는 앱 열기.
- 위젯 목록의 미리보기: Android 15+에서는 마지막 곡으로 그린 실제 카드(`setWidgetPreview`, 앱 시작마다 한 번).
- **글리프는 메인 스레드에서만**: `Glyphs`는 페인트·패스 하나를 같이 쓴다. 처음엔 미리보기를 IO 스레드에서 그려, 전체 테스트에서
  `CardLookTest`의 글리프 픽셀이 비는 실패로 드러남(빌드 스레드 보고). 미리보기도 메인에서 그리게 고침(커버 파일만 IO에서 읽음).
- `HomeMotionTest.scaledRailsAreOnlyTheThreeAskedFor`가 소스에서 `scaled =`를 찾으므로 `CardLook.cover`의 변수 이름을 `fit`으로.
- 테스트: `CardLookTest` 14개(커버 면, 가사 면·줄 넘김, 시간 없는 가사, 계속 재생 면, 막대, 면 전환, 줄 고르기, 앱 상태 → 면),
  `WidgetSnapshotTest`에 시간 3개. 이 클라우드에서는 InnerTubeX(JitPack) 때문에 `:next` 전체를 못 돌려, 위젯 파일과 테스트만 따로
  떼어 Robolectric으로 돌림(22개 통과). 전체 빌드·테스트는 빌드 스레드에서.

확인 안 된 것([실기기]):

- [ ] 위젯 목록에 "Siren 플레이어 카드"가 보이고 4x4로 놓임, 크기 조절해도 안 깨짐(3x3 ~ 폴드 울트라 안쪽 화면 폭)
- [ ] 가사 버튼 → 카드가 가사 면으로, 재생 중 줄이 따라 넘어감(넘어갈 때 아래에서 올라오는 움직임), 다시 누르면 커버로
- [ ] 계속 재생 버튼 → 다음 곡 목록, 스크롤, 줄을 누르면 그 곡 재생
- [ ] 곡이 바뀌면 커버·배경·제목·가사·목록이 같이 바뀌고, 왼쪽 시간이 재생 중 혼자 가고 ⏸·탐색에 맞춰짐
- [ ] 커버 탭 → 플레이어, 가사 글자 탭 → 앱의 가사 화면 (앱이 꺼진 상태에서도)
- [ ] ⏮ ▶/⏸ ⏭ 동작, Connect 기기에서 재생 중일 때도
- [ ] 막대 위젯이 카드와 같은 모양으로 보임(이미 놓아 둔 막대 위젯 포함)
- [ ] One UI에서 카드 모서리와 배경이 런처 모서리에 맞게 잘림
- [ ] 가사 면을 켜 둔 채 오래 재생해도 배터리·끊김 문제 없음(줄마다 위젯 갱신)
- [ ] 가사 면에서 자리에 다 못 들어간 마지막 줄이 아래로 흐려지며 사라짐(가운데가 잘려 보이지 않음). 가사 글자에
  `requiresFadingEdge="vertical"` 26dp를 넣었고 뷰는 흐리게 그릴 준비가 됨(테스트), 그러나 여기 렌더(소프트웨어 캔버스)는
  이 흐림을 그리지 않아 그림으로는 확인 못 함.

### 2.8.4: 화면 다듬기 쪽과 카드 위젯 병합 (12-13, `claude/project-thread-lrksn9`)

2.8.3(b108 @bb22ecc7, 18:23 KST 전달) 위에 `dy671a` @db48b5fc(페이지 상단 바 뒤판, 커버 전환 랜덤·데모, 넓은 "재생 중" 줄의 출력 기기
이름)와 `11kh9x` @1ff07b9f(카드 위젯: 커버·가사·대기열 세 면, 4x1 바 새 모양)를 병합. 겹친 곳은 PROGRESS뿐. 병합한 나무에서 단위
1308개, 따로 도는 화면 테스트(ArtChangeDemo, SharedCopyPage, YtmSearchOrder, SongPickPage) 13개 통과. 위젯의 `SirenApp`·
`NowPlayingWidget` 배선은 여기서 처음 전체 컴파일됨(통과). 각 항목의 [실기기] 목록은 위 두 절.

### 2.8.5: 동영상 커버의 좌우, 폴백이 못 잡던 곡, YouTube Music 재생 시작 (12-13, `claude/project-thread-lrksn9`)

사용자 12-13 (b108 뒤): "미러 예외: 동영상 / 좌우를 그냥 원본 이미지 쓰자"(폴드 울트라 전체 화면, YouTube Music 동영상: 커버
좌우에 가수가 뒤집혀 서 있음), "b108 걍험 아주 좋음. 유튜브 뮤직 관련 프로세스 반응속도만 좀 더 빨라졌으면", "걍 유튜브 뮤직 컨텐츠를
누르고 재생까지 오래걸림", "없는건 아닌데 못잡네"(플레이리스트에서 裏切り者のレクイエム - Giorno Ver.와 ジョジョ～その血の運命이 "재생
불가", YouTube 앱에는 둘 다 가수의 Topic 채널 곡으로 있음).

- **동영상 커버의 좌우**: 동영상 커버는 16:9 그림의 가운데 정사각형이므로, 미러 시트를 만들 때 커버 좌우에 커버를 뒤집은 것 대신 그림
  자신의 왼쪽·오른쪽을 그대로(선명하게, 어둡게 하지 않고) 놓고, 미러(뒤집기·흐림·어두워짐, 같은 규칙)는 그림의 끝에서 시작
  (`MirrorCanvas.buildWide`, `at(u, v, beside)`; 만드는 법은 `sheet` 하나). 위아래는 그대로. 4:3 그림은 검은 띠를 뺀 16:9 띠를 씀.
  `TrackArtStore`가 동영상이면 그림 전체를 같이 넘김. 동영상의 시트 파일 이름을 따로 둬(`#sides`) 예전 빌드가 만든 시트를 쓰지 않음.
  미러 구현이 둘이 된 것이 아님: 시트 한 장을 만드는 한 함수의 입력이 다름. 테스트: `MirrorTest` 2, `ArtTest` 1.
- **폴백이 못 잡던 곡**. 확인(미국 러너 실조회, run 49096664320, `FallbackLiveProbe.missed`): 두 곡 모두 검색 첫 줄로 오는데
  이름이 `'JOJO SONO CHINO SADAME' by '富永TOMMY弘明'`(263 s), `'Uragirimonono Requiem Giorno Ver.' by '菅野祐悟'`(220 s). 제목은
  로마자, 가수는 한자여서 Spotify 목록(제목 일본어, 가수 로마자)과 어느 이름도 같지 않았고, 2.8.3에서 조인 규칙("같은 가수 + 같은 앨범")
  에도 안 걸림. 한국 폰이 받는 줄은 직접 보지 못했음(b106 자가진단에는 같은 로마자 제목 줄이 있었음).
  새 규칙 2b(`YtmFallback.pick`, `KanaReading`): 로마자 제목이 일본어 제목의 "읽기"일 수 있을 때만 같은 제목으로 봄. 사전 없이
  확인할 수 있는 것만 봄: 일본어 제목의 히라가나 읽기와 영문 단어가 로마자 제목에 같은 순서로 있고, 그 사이·뒤에 한자와 가타카나가
  채울 수 있는 만큼만 글자가 남아야 함(확인되는 글자가 4자 미만이면 판단 안 함). 여기에 길이 3초 이내, 가수가 같거나 "다른 문자로 쓴
  한 명"(가수 수가 같아야 함), 후보가 한 곡일 때(여럿이면 같은 앨범 것, 없으면 안 고름). その血の記憶("JoJo Sonochino Kioku～end of
  THE WORLD～", 가수 4명)은 その血の運命의 읽기가 아니고, 일본어 제목은 BLOODY STREAM의 읽기가 아님(b106의 틀린 곡이 다시 안 나옴).
  의도해서 바꾼 테스트(`YtmFallbackTest.aStrangersVideoOrAnotherSongIsNeverTaken`): 死ぬか生きるか → 'Shinuka Ikiruka'(같은 가수,
  같은 길이)는 이제 앨범 이름 없이도 잡힘(읽기가 맞으므로); "앨범의 두 곡이 같은 길이"는 읽기가 맞는 쪽을 고름, 둘 다 읽기가 아니면
  전처럼 안 고름. 자가진단 "fallback mode" 줄에 원하는 곡의 앨범과, 못 고른 경우 받은 줄 8개(앨범 포함)를 남김.
- **YouTube Music 재생 시작**. 어디서 시간이 드는지 폰에서 잰 값은 아직 없음(자가진단에 그런 줄이 없었음). 코드에서 확실한 것만 줄임:
  1) 첫 소리 전에 512 KB 조각 둘을 차례로 받고 있었음: 1 MB 뒤 조각 확인(`reaches`, 받고 버림) → 그다음 플레이어가 첫 조각.
     이제 확인하는 동안 첫 조각을 같이 받고, 둘 다 주소와 함께 플레이어에 넘김(`YtmStream.checked`/`head`, `YtmRange(head=)`).
     확인은 그대로 함(1분 뒤 끊기는 주소를 거르는 b97 규칙). 2) 앱을 켤 때(YouTube Music 로그인 상태) 방문자 ID와 InnerTubeX 부품을
     미리 만듦(`YtmStream.warm`; 곡에 대한 요청은 없음). 3) 자가진단 "youtube music · start times: last songs": 곡마다 주소를 받기까지
     각 단계(방문자 ID, InnerTubeX, 클라이언트별, 1 MB 확인)와 플레이어 준비까지 ms. 영상 ID와 클라이언트 이름만(주소·쿠키·토큰 없음).
     InnerTubeX 안에서 드는 시간(클라이언트 고르기, 암호 풀이, PO 토큰)은 이 줄을 폰에서 본 뒤에 판단.
  테스트: `YtmStreamTest` 2(첫 조각이 주소와 같이 옴·한 번만 넘김·주소 없음, 실패한 첫 조각은 플레이어가 다시 받음).
- 플레이리스트를 스크롤할 때 제목이 곡 줄과 겹치는 것(같은 보고의 첫 스크린샷, 19:06): 2.8.4(b109, 19:05 전달)에 들어간 `PageBar`
  수정이 이 경우임(모든 페이지 공통, `PageBarTest`). 스크린샷이 b108인지 b109인지는 확인 못 함.

확인 안 된 것([실기기]):

- [ ] 폴드 울트라 전체 화면에서 YouTube Music 동영상: 커버 좌우가 원본 그림의 이어지는 부분으로 보이고, 그 바깥만 흐려짐
- [ ] 정사각형 커버(노래)는 전과 같음
- [ ] 그 플레이리스트에서 裏切り者のレクイエム - Giorno Ver., ジョジョ～その血の運命이 "재생 불가" 대신 YouTube Music 표시로 바뀌고 맞는 곡이 나옴
- [ ] 폴백으로 틀린 곡이 나오는 경우가 새로 생기지 않음
- [ ] YouTube Music 곡을 눌러 소리가 나기까지가 b108보다 짧아졌는지(특히 앱을 켠 뒤 첫 곡), 재생 중 끊김이 새로 생기지 않는지
- [ ] 자가진단에 "start times: last songs" 줄이 들어옴

### 카드 위젯 2차 (12-13 20:30–20:48 KST 피드백, `claude/project-thread-11kh9x`, 기준 `lrksn9` @157756c6)

폴드 울트라 안쪽 화면에서 2.8.5 위젯을 써 보고 준 항목 8개. 커밋 3개(가사 크기 / 가사 목록·전환·싱크 / 소스·채우기·글자·시간).

| 사용자 말 | 원인 또는 판단 | 한 일 |
|---|---|---|
| "가사크기 조절좀" (스크린샷) | 지금 줄이 17로 고정 | 설정 > 가사 > 가사 글자 크기에 "홈 화면 위젯" 줄(12–32, 기본 20). `CardLyricSize`(위젯 prefs `card_lyric_sp`), 다른 줄들은 비율(`LYRIC_NEXT` 등)로 따라감 |
| "전환 애니메이션도" (녹화) | 커버 면과 가사·목록 면이 서로 다른 레이아웃이라 런처가 카드를 새로 만들어 뚝 끊김 | 모든 면을 한 레이아웃(`widget_now_playing_card`)의 ViewFlipper 자식으로. 면이 바뀔 때만 `setDisplayedChild`(플리퍼의 in/out 애니메이션), 그 외 갱신은 visibility만(같은 자식을 다시 보이라고 하면 들어오는 애니메이션이 또 돌아 깜빡임). `CardLook.Shown`, `views(from=…)` |
| "가사 띄웅때도 스크롤 되게" | 가사가 TextView 두 개(지금 줄부터 8줄)라 스크롤 불가 | 가사 전체를 ListView로(최대 300줄), 지금 줄만 크고 흰색. 줄이 바뀌면 줄 목록을 다시 보내고 `setScrollPosition`. 위젯 목록은 "이 줄이 보이게"만 되므로 지금 줄보다 몇 줄 뒤(`CardLook.ahead`: 카드 높이·글자 크기로 들어갈 줄 수 계산)를 요청해 지금 줄이 위쪽에 오게 함. 줄이 바뀔 때만 움직이고 그 사이는 사용자가 스크롤한 그대로. 가사 줄은 탭 없음(스크롤 중 오작동 방지), 위의 작은 곡 줄이 앱의 가사 화면을 엶 |
| "위젯 가사 싱크 이상해" (金字塔 - Masterpiece, 앱은 僕が心を亡くす…, 위젯은 두 줄 뒤 世界をちょっと…) | 길이가 다른 버전의 가사: 가사 화면은 `LyricsBorrow.forTrack`으로 시간을 옮겨 보여 주는데(화면에 "지금 시작" 버튼이 보이는 경우) 위젯은 찾은 그대로의 시간을 씀 | 위젯도 같은 `forTrack`을 거친 줄을 씀(`NowPlayingWidget.cardLyrics`, `follow(shownAs=…)`, SirenApp). 회귀 테스트 `theCardsLineIsThePagesLineWhenTheLyricsAreAnotherVersions` |
| "위젯에서도 지금 재생소스 보이게" | | 플래토 품질 줄의 둥근 소스 마크(`SourceMark` + `BIcons`, 한 모양)를 아티스트 앞에: 커버 아래, 작은 곡 줄, 막대 위젯. 규칙은 `Quality.source`, 폴백 대역은 `FROM_FALLBACK`(마크는 YouTube Music, 이름은 접근성 설명). `WidgetSnapshot.from` |
| "레퍼런스 위젯은 우리 하단바 동작처럼 앨범색 채우기로 재생 시간 보여줌" | | 카드·막대 표면이 왼쪽부터 커버 색(`palette.glow` 첫 색, `playedInk`: 어두운 카드에서 보이게 밝기 0.62–0.90, 30 %)으로 참. ProgressBar 한 겹(`widget_played`). 위젯에는 혼자 가는 진행이 없어 재생 중·화면 켜짐일 때 1초마다 채움 길이만 부분 갱신(`playedStep`) |
| "곡이름, 아티스트 글자 좀 더 키워도" | | 커버 면 15.5/13.5 → 18/15sp, 작은 곡 줄 14.5/12.5 → 16/13.5sp, 막대 15/13 → 16/14sp |
| "남은 시간 지금 재생시간 위치 좀 어색한데" | 두 시간이 카드 아래 양쪽 모서리에 떨어져 있었음 | 처음엔 ▶/⏸ 아래 한 줄 "00:47 / 02:03"(내 판단). 사용자 21:08 KST "그냥 남은 시간만 어디 한쪽에 표기하는게" → 버튼 줄 아래 오른쪽에 남은 시간만 "-01:16" (아래 "남은 시간만") |

같이 드러난 것(고치지 않음, 제안): 잠금화면 가사 줄(`LockLyrics`)도 찾은 그대로의 시간을 써서 같은 경우에 어긋남.

여기서 확인한 것: 위젯 파일만 담은 임시 프로젝트의 Robolectric(CardLookTest 21, WidgetSnapshotTest 7 통과)과 렌더 그림. 전체 `:next` 빌드·테스트는 빌드 스레드에서(`LyricsSettings`, `SirenApp`의 변경은 여기서 컴파일 못 함). Robolectric의 ViewFlipper는 애니메이션을 돌리지 않아, 테스트는 "면이 바뀔 때만 플리퍼에 전환을 시키는지"까지만 봄.

[실기기] 확인:
- [ ] 가사 버튼·목록 버튼을 누르면 면이 부드럽게 넘어가고, 곡 진행 중 다른 갱신(1초 채움, 줄 넘김) 때 깜빡이지 않음 (2.8.6 b112에서 실패: 매초 깜빡임. 아래 "카드가 1초마다 깜빡임")
- [ ] 가사 면: 손으로 스크롤되고, 줄이 넘어가면 지금 줄 근처로 부드럽게 돌아옴. 지금 줄이 화면 위쪽(한 줄 아래)에 옴
- [ ] 金字塔 - Masterpiece 같은 "지금 시작"이 뜨는 곡에서 위젯 줄 = 앱 가사 화면 줄
- [ ] 설정 > 가사 > 홈 화면 위젯 크기를 바꾸면 위젯 가사가 바로 바뀜
- [ ] 채움이 곡 진행에 맞게 차고(1초 단위), 탐색·일시정지·곡 변경에 맞춰짐. 화면을 껐다 켜도 맞음
- [ ] 소스 마크: Spotify 곡, YouTube Music 곡, 내 기기 곡, 폴백 대역
- [ ] 남은 시간이 아티스트 줄 오른쪽 끝에 "-01:16"처럼 보이고(커버 면, 가사·목록 면의 작은 곡 줄) 1초씩 줄어듦. 일시정지에서 멈추고, 탐색·곡 변경에 맞춰짐

#### 남은 시간만 (사용자 12-13 21:08 KST "그냥 남은 시간만 어디 한쪽에 표기하는게")

- 카드의 시간 글자는 하나: 버튼 줄 아래 오른쪽의 남은 시간(`widget_card_left`, 거꾸로 세는 `Chronometer`, 형식 `CardLook.LEFT_FORMAT` = "-%s"). 지금 위치는 표면 채움이 보여 주므로 글자로 쓰지 않음. 4x1 바는 원래 시간 글자가 없음(그대로).
- 재생 중에는 런처가 스스로 1초씩 줄임(앱이 글자를 다시 보내지 않음). 일시정지면 멈춘 값. 곡이 없거나 길이를 모르면 숨김.
- 형식을 기준 시각보다 먼저 넣음: `Chronometer`는 기준 시각을 받을 때 글자를 쓰고 형식을 받을 때는 안 써서, `RemoteViews.setChronometer`(기준 → 형식 순)로는 레이아웃에서 막 만든 멈춘 카드에 "-"가 빠졌음(테스트로 잡음).
- 없앤 것: `CardLook.time()`과 그 테스트 `theTimesAreWrittenAsTheRunningOneIs`(지운 기능의 테스트), 두 시간 줄. `theTimesAreTogetherUnderThePlayButton` → `onlyTheTimeLeftIsWrittenAtTheRightCountingDown`.
- 여기서 확인한 것: 임시 프로젝트 Robolectric(CardLookTest 20, WidgetSnapshotTest 7 통과)과 렌더 그림. 실제 런처에서 거꾸로 세는 모습은 [실기기].

#### 남은 시간을 아티스트 줄로 (사용자 12-13 21:14 KST "시간 아티스트 줄로")

- 버튼 줄 아래에 있던 남은 시간을 아티스트 줄 오른쪽 끝으로 옮김(앱 하단바와 같은 자리). 커버 면: 아티스트는 그대로 카드 가운데, 줄 양쪽에 같은 여백(50dp)을 두어 시간과 겹치지 않음(`widget_card_left`). 가사·목록 면: 작은 곡 줄의 아티스트 뒤(`widget_card_small_left`). 두 곳 모두 같은 거꾸로 세는 `Chronometer`(`CardLook.left`).
- 버튼 줄 아래 시간 줄이 없어져 커버와 가사·목록 자리가 18dp쯤 늘어남(`PANEL_CHROME_DP` 148 → 130).
- 글자는 "-01:16"(런처의 `Chronometer`가 쓰는 모양이라 앱 하단바의 "-1:16"과 달리 분이 두 자리). 설정의 "전체 길이 표시" 스위치는 따르지 않음(사용자가 남은 시간만이라고 함).
- 테스트: `onlyTheTimeLeftIsWrittenAtTheRightCountingDown` → `onlyTheTimeLeftIsWrittenAtTheEndOfTheArtistsLineCountingDown`. 임시 프로젝트에서 CardLookTest 20, WidgetSnapshotTest 7 통과.

#### 2.8.6 b112: 카드가 1초마다 깜빡임 (사용자 12-13 22:15 KST 녹화 "야야야야…", 22:19 "야 그냥 자꾸 깜빡인다고")

- 증상(녹화 스틸 20fps로 확인): 커버 면이 1초 주기로 통째로 사라졌다가 0.3초쯤에 걸쳐 다시 나타남. 뒤 배경, 채움, 버튼은 그대로.
- 원인(내 변경, 2차의 "전환 애니메이션"): 런처는 작은 갱신(`partiallyUpdateAppWidget`)만 받지 않음. 시스템이 그 갱신을 카드의 마지막 전체 그림에 합쳐서 **전체를 다시** 건넴. 그래서 마지막 전체 그림에 들어 있던 "하라"는 명령이 1초 채움 갱신마다 다시 실행됨. 2차에서 면이 바뀔 때 넣은 `setDisplayedChild`가 그것이고, 플리퍼는 이미 보이는 자식을 다시 보이라고 하면 들어오는 애니메이션을 또 돌림. 면을 한 번 넘긴 뒤 다음 전체 갱신(곡 변경·일시정지)까지 매초 깜빡임. 테스트 환경의 플리퍼는 애니메이션을 안 돌리고, 테스트가 "합쳐진 그림을 다시 받는 경우"를 보지 않아 놓침.
- 같은 원인으로 가사 목록의 `setScrollPosition`도 매초 다시 실행되어, 손으로 넘긴 목록이 1초 안에 제자리로 끌려갔음(같이 고침).
- 고친 것:
  - 면 전환: `ViewFlipper` 두 개를 `animateLayoutChanges`를 켠 `FrameLayout`으로 바꿈. 카드는 visibility만 말하고(`CardLook.show`), 나가는 면이 사라진 뒤 들어오는 면이 나타나는 것은 틀이 스스로 함. 같은 visibility를 다시 받으면 아무 일도 없음. `setDisplayedChild`, `views(from=…)`, `anim/widget_face_in·out.xml` 삭제.
  - 가사 따라가기: 스크롤이 든 그림을 보낸 뒤 0.7초(`NowPlayingWidget.SETTLE_MS`) 뒤에 스크롤 없는 전체 그림을 한 번 더 보내, 남아 있는 그림에서 스크롤을 뺌(`settleSoon`). 다음 줄로 넘어갈 때까지 목록은 사용자의 손에 있음.
  - 규칙(`CardLook.show` 주석): 카드의 그림이 말하는 것은 전부 다시 말해도 되는 것이어야 함.
- 테스트: `aFaceComesInOverTheOtherOnlyWhenTheCardShowedAnotherOne`(플리퍼 전환을 보던 테스트) → `aFaceFadesInByItselfAndACardHandedOverAgainDoesNothingAgain`: 모든 면과 바의 그림에 채움 갱신을 합친 것(`mergeRemoteViews`, 런처가 받는 그대로)에 "하라"는 명령이 없음, 창에 붙은 카드에서 면이 바뀌면 틀의 전환이 돌고 같은 그림을 다시 받으면 돌지 않음, 스크롤은 요청한 그림에만 있음.
- 여기서 확인한 것: 임시 프로젝트 Robolectric(CardLookTest 20, WidgetSnapshotTest 7 통과). `settleSoon`의 시간 흐름은 테스트가 없음(컴파일만).
- 전환 모양이 바뀜: 전에는 새 면이 살짝 올라오며 겹쳐 들어왔고, 이제는 나가는 면이 흐려진 뒤 새 면이 나타남(약 0.6초, 틀의 기본 전환이라 시간은 못 바꿈).

[실기기] 확인:
- [ ] 가사·목록으로 넘겼다 돌아온 뒤에도 카드가 깜빡이지 않음(커버 면, 가사 면, 목록 면 각각 10초 이상)
- [ ] 면이 넘어갈 때 흐려졌다 나타나는 전환이 보임
- [ ] 재생 중 가사 목록을 손으로 넘기면 다음 줄로 넘어갈 때까지 그 자리에 있음
- [ ] 재생 중 다음 곡 목록을 손으로 넘겨도 제자리로 돌아가지 않음
- [ ] 오래 켜 둬도 배터리·런처 버벅임 없음(1초마다 부분 갱신)

### 2.8.6: 앨범 강조색을 테마에 맞춤, 긴 제목이 흐름, 카드 위젯 2차 (12-13, `claude/project-thread-lrksn9`)

사용자 12-13 (b110 뒤): "그...앨범 컬러 픽해서 강조색 쓰는거중에 일부 다크모드나 라이트모드 배경이랑 조합이 안좋은게 있음"(스크린샷:
폴드 울트라 분할, 다크. STAND PROUD 재생 중인 플레이리스트 페이지에서 셔플 글자와 홈 탭이 어두운 남회색이라 묻힘),
"제목 길때 스크롤이 없네"(플래토 제목 'CRAZY NOISY BIZARRE …').

- **앨범 강조색**. 원인(코드): "앨범" 강조색은 재생 중 커버의 왼쪽 위 색(`palette.corners` 첫 색, 밝기 0.28–0.72)을 그대로 썼음
  (`AppPrefs.accent`). 이 색은 어두운 칩·카드·하단바 위의 글자와 아이콘으로도, 흰 글자 밑의 버튼 색으로도 쓰이는데 맞춤이 없었음.
  스크린샷의 색(약 #484B66)은 다크 칩 위 대비가 2.5:1 미만. 고침(`settings/AccentFit.fit`): 색조는 그대로, 밝기만 테마에 맞춤.
  다크: 휘도 0.18–0.30(아래면 밝힘: 명도를 올리고, 짙은 파랑처럼 그래도 모자라면 채도를 필요한 만큼만 낮춤. 위면 흰 글자가 3:1이
  되게 낮춤). 라이트: 0.235 이하(밝은 칩 위 3:1). 이미 범위 안인 색(앱의 빨강·파랑·보라 포함)은 그대로. 맞춤 RGB·기본 7색·시스템
  색은 건드리지 않음. 커버의 어느 색을 고르는지(왼쪽 위)는 바꾸지 않음.
  테스트: `AccentFitTest` 6(스크린샷의 남회색, 라이트의 옅은 노랑, 다크의 밝은 노랑, 짙은 파랑, 그대로 두는 색, 색조·채도·명도
  전 범위를 두 테마의 `Look` 표면에 대해 3:1). 의도해서 바꾼 테스트: `SettingsTest.themeAndAccentAreKept`의 "앨범 색은 커버 색
  그대로(#112233)" → 테마가 받을 수 있는 색은 그대로, 어두운 색은 다크에서 밝혀짐, 라이트에서는 그대로.
- **긴 제목**. 플래토 제목(`Label(flow = true)`)이 줄보다 길면 "…" 대신 흐름(`layout/TitleFlow`): 처음 자리에서 2초 쉬고, 초당
  32dp로 왼쪽으로, 48dp 뒤에 따라오는 다음 사본이 처음 자리에 오면 다시 쉼. 줄의 양 끝 14dp는 옅어짐(왼쪽은 제목이 떠난 뒤에만).
  줄에 들어가는 제목은 전과 같은 그림. 쉬는 동안은 프레임을 요청하지 않음(타이머 하나). 곡이 멈춰 있어도 흐름. 아티스트 줄,
  하단바, 가사 화면 머리 줄은 그대로("…"). 테스트: `PlateauShotTest.aTitleTooLongForItsRowFlows`(실제 그림: 쉴 때 처음 자리,
  움직임, 줄 밖으로 안 나감, 한 바퀴 뒤 다시 처음 자리, 들어가는 제목은 안 움직임), `aTitlesFlowRestsThenMovesToItsNextCopy`.
  테스트 장치 메모: 끝없는 `withFrameMillis` 루프는 Robolectric의 `idleMainLooper`를 끝나지 않게 함(프레임마다 시계가 가서 계속
  돌음). 쉬는 시간은 메인 루퍼 타이머로, 프레임은 움직이는 동안만.
- 합침: `11kh9x` @695e2474 카드 위젯 2차(바로 위 절).
- [실기기] 앨범 강조색: 어두운 커버(다크)와 밝은 커버(라이트)에서 셔플 글자, 하단바 탭, 재생 버튼이 읽히는지, 색이 너무 옅어 보이지
  않는지. 긴 제목: 폴드 울트라 분할·전체, 폰에서 흐르는 속도와 쉬는 시간이 괜찮은지, 곡이 바뀔 때·가사 화면에서 돌아올 때 튀지
  않는지. 위젯 2차 항목은 위 절의 목록.

### 2.8.7: 배포 후보 — 위젯 깜빡임, Canvas 설정 자리, 아티스트 영상, 스플릿뷰 자동 확장 옵션 (12-13, `claude/project-thread-lrksn9`)

사용자 12-13 (b112 뒤): "야 그냥 자꾸 깜빡인다고"(카드 위젯), "아티스트 영상 아직도 안됨"(스크린샷: b112의 Imagine Dragons 페이지,
머리 사진이 멈춰 있음), "근데 위치는 캔버스 설정 안으로 옮기고. 이번거 빌드되면 체크 한번만 하고 바로 배포하자", "지금 작업중인거
모두 말하는거야", "폴드에서도 "가사, 곡정보, 다음재생 누를때 자동확장"이거 옵션으로". 이 빌드는 테스트용으로 먼저 나가고, 태그와 배포는
사용자가 확인하고 말한 뒤에만.

- 합침: `11kh9x` @71a73681 카드 위젯이 1초마다 깜빡이지 않음(그 스레드의 절).
- **Canvas 설정 자리**. "Canvas 대신 움직이는 커버 우선"(`motion_over_canvas`, `Looks.MOTION_FIRST`) 스위치를 설정 첫 화면의 진단
  묶음에서 Canvas 설정(`CanvasGroup`)의 "움직이는 커버" 스위치 바로 아래로 옮김. 값과 동작은 그대로. 옮길 스위치가 이것이라는 것은
  읽기(코디네이터와 같음): 그런 스위치가 이것 하나뿐.
- **아티스트 영상**. 확인한 사실: (1) 빌드 서버(미국)에서 실제 Apple 페이지를 읽는 탐침(`ArtistVideoLiveProbe`, 실행 49114831941):
  Imagine Dragons(358714030)의 공개 페이지에 움직이는 사진 주소가 있음(`motionArtistSquare1x1`, `motionArtistWide16x9`,
  `motionArtistFullscreen16x9`). 주소는 `mvod.itunes.apple.com`의 HLS 재생목록, 변형 29개, 고른 1080x1080 H.264는 .mp4 파일 하나를
  바이트 범위로 나눈 것(29.5초, 13.7 MB). Taylor Swift, Vaundy는 페이지에 영상 자체가 없음. (2) 폰의 12:33 자가진단(2.8.1)도
  "Imagine Dragons: found 358714030 wide with logo, motion"이라고 적음: 폰은 주소를 이미 찾고 있었고, 멈춘 것은 그 뒤 단계.
  어느 단계인지는 폰에서 확인하지 못함(자가진단의 아티스트 줄은 영상이 없는 Vaundy만 시험했음). 지금까지 재생기(`MediaPlayer`)에는
  HLS 재생목록 주소를 그대로 줬음. 플랫폼 재생기가 이 모양(fMP4 바이트 범위 HLS)을 못 튼다는 것은 추정이고 폰에서 본 것이 아님.
  고침(`ArtistMotion.source`): 앨범의 움직이는 커버가 받는 그 .mp4 하나(`AppleMotion.oneFile`: H.264, 너비 1080 이하)의 주소를
  재생기에 줌(주소에서 바로 재생, 저장 안 함). 한 파일이 아니면 전처럼 재생목록. 그림이 `TextureView`에 실제로 그려진 것
  (`onSurfaceTextureUpdated`)도 "보임"으로 침(재생기의 첫 그림 신호가 안 와도 사진 위에 올라옴). 자가진단 "artist art" 줄에 추가:
  "moving photo, last page"(마지막 아티스트 페이지의 기록에 영상이 있었는지), "moving photo, last one"(요청 → 열림 → 첫 그림까지
  ms, 또는 그림 없이 떠남 + 재생기 통계; 주소는 안 적음), "known artist (Imagine Dragons, us)"(영상이 있는 아티스트로 찾기부터
  재생기에 줄 것까지). Canvas 설정이 꺼져 있거나 데이터 요금 망이라 안 튼 경우도 "not played: …"로 적힘.
  테스트: `ArtistMotionTest` 3(한 파일이면 그 .mp4, 조각이거나 답이 없으면 재생목록, 단계 기록에 주소 없음).
- **스플릿뷰 자동 확장 옵션**. 기존 코드에는 어느 기기에도 이런 동작이 없었음(새 기능). 설정 > 화면에 "가사·곡 정보·다음 재생을 열 때
  전체화면으로"(`Looks.PANEL_EXPAND`, 기본 꺼짐). 켜면 페이지 옆에 선 플레이어(스플릿뷰: 폴드 울트라·와이드 폴드·태블릿)에서
  가사 버튼, 다음 재생(스트립 누름·가사의 ☰), 곡 정보(위로 쓸기)를 열 때 플레이어가 전체화면으로 넓어지면서 열림
  (`PlayerMotion.growForPanel` / `grow()`: `toggleLyrics`, `queueUp`, `openInfo`, 손으로 끌어올려 놓은 `release`). 닫아도 다시
  좁아지지 않음(손잡이나 뒤로). 자가진단이 도는 동안은 꺼 둠(스플릿 자체를 재는 단계가 있어서).
  테스트: `PlayerDriveTest.thePlayerBesideThePagesGrowsAsAPanelOpensOnlyWhenAskedTo`(여섯 가지 여는 길 × 한 칸·두 칸, 꺼져 있으면
  그대로, 닫아도 유지, 도로 내려놓은 끌기는 아무것도 안 함).
- **커넥트로 보낸 뒤 상단바의 곡이 안 바뀜** (사용자 12-13 22:45 KST "아. 커넥트로 타기기에 보낸 후 곡 넘어갔을때 상단바에서 안바뀌는게
  그대로네"; 처음 제보 12-09, 2.5.0 C1). 원인(코드로 확인): C1은 다른 기기가 재생하는 동안에도 미디어 세션을 유지하게 했고 세션은
  스토어의 곡을 그대로 보여 줌(`StorePlayer`). 그런데 다른 기기의 곡이 넘어간 것을 스토어가 아는 길은 `/me/player`를 묻는
  `MainActivity`의 poll 하나뿐이고, 이 poll은 `onStop`에서 꺼짐. 그래서 앱이 화면에 없으면 상단바·잠금화면·위젯의 곡은 마지막 답의
  곡에서 멈춰 있었고 앱을 다시 열어야 바뀌었음. 사용자가 본 것이 앱이 화면에 없을 때였는지는 직접 확인하지 못함(앱이 화면에 있을 때는
  곡 끝 1.5초 뒤에 묻는 길이 이미 있음). 고침(`spotify/AwayFollow`, `SpotifyPlayback.awayPollMs`): 이 폰이 재생을 다른 기기로 보낸
  경우(`sentAway`, 세션을 유지하는 바로 그 경우)에 한해, 앱이 화면에 없고 폰 화면이 켜져 있는 동안 화면에 있을 때와 같은 규칙으로 계속
  물음(곡 끝 1.5초 뒤, 길어도 90초 간격). 폰 화면이 꺼져 있으면 묻지 않고, 켜지는 순간 한 번 바로 물음(`ACTION_SCREEN_ON`).
  API 호출: 화면이 켜져 있고 다른 기기가 재생 중일 때만 시간당 최대 40번(앱이 화면에 있을 때와 같음).
  테스트: `AwayFollowTest` 3, `SpotifyPlaybackTest.offScreenTheDeviceIsFollowedOnlyWhenThisPhoneSentThePlaybackThere`.
- **이어서 재생의 곡은 좋아요가 아니어도 미러를 미리** (사용자 12-13 22:46 KST "계속 재생중에 있는거정도눈 좋아요 아니어도 미러 미리
  처리해"). 전: 재생 곡과 다음 3곡만 커버·미러를 만들어 두고(`PlayerState.prebuild`), 그 뒤는 좋아요 곡만 미리 만들었음(Pregen).
  이제 다음 3곡 뒤의 20곡까지(`TrackArtStore.followFar`, `FAR_MAX`) 커버를 받고 미러 시트를 디스크에 만들어 둠: 가까운 곡부터 한
  번에 하나, 전용 스레드(최저 우선순위, 시트 사이 250 ms 쉼)에서, 재생 곡 쪽 작업을 막지 않음. 메모리에는 두지 않고, 그 곡이 가까워지면
  `follow`가 디스크의 시트를 읽어 커버와 온전한 미러가 같이 나옴. 목록이 바뀌면 지나간 곡은 만들지 않음. 곡 넘김 직후 0.6초는 시작하지
  않음(`SongStages.ART_AHEAD_MS`). 자가진단 "cover and mirror" 줄에 "further ahead: N of M …" 추가.
  테스트: `MirrorDiskTest.theSongsFurtherAheadGetTheirSheetOntoTheDisk`.
- [실기기] 아티스트 영상: Wi-Fi에서 Imagine Dragons 페이지의 머리 사진이 움직이는지. 여전히 멈춰 있으면 그 페이지를 본 뒤 자가진단을
  보내면 위 세 줄로 어느 단계인지 나옴. 자동 확장: 폴드 울트라 스플릿뷰에서 옵션을 켜고 가사·다음 재생·곡 정보를 각각 열 때 넓어지는
  움직임이 어색하지 않은지(넓어짐과 열림이 동시에 감), 닫은 뒤 좁아지지 않는 것이 맞는지. Canvas 설정 안의 스위치 자리. 위젯 깜빡임.
  커넥트: 다른 기기로 보낸 뒤 홈 화면이나 다른 앱에서 곡이 넘어갈 때 상단바·잠금화면·위젯의 곡이 몇 초 안에 따라오는지, 화면을 껐다 켰을
  때 바로 맞는지. 미러: 플리를 틀고 1분쯤 뒤 빠르게 여러 곡을 넘길 때 미러가 흐린 것에서 선명한 것으로 바뀌는 순간이 안 보이는지.

### 2.9.0: Siren 링크 L1·L2 — 내 Siren끼리 재생 넘기기와 리모컨 (12-14, `claude/project-thread-cnjdz6`)

사용자 12-14 00:14~00:16 KST: "PC는 몰라도 사이렌 앱끼리는 이거 소통 되야하지 않나. 유튜브 뮤직도 커넥트로...", "로컬곡도", "일단 지금거에
바로 반영", "아니 내 사이렌끼리...멀티 디바이스 앱이세요". 계획: `docs/SIREN_LINK_PLAN.md`(브랜치 `claude/project-thread-olvq0a`,
사본 `/mnt/project-files/unified-mode/SIREN_LINK_PLAN.md`). 기준: `claude/project-thread-lrksn9` 6930edee(2.8.7).

**계획과 다른 점(사용자 결정)**: 계획은 Cloudflare 중계(`relay/`)에 방을 더하는 길이었으나 사용자가 "이걸 중계서버로 구현한다고?" 뒤
코디네이터의 제안(넘기기 = 같은 Wi-Fi에서 기기끼리 직접, 동기화 = 사용자 본인 Google Drive 앱 폴더)에 "ㅇㅇ". 그래서 **중계 서버는
건드리지 않았고** 서버 없이 같은 Wi-Fi에서만 됨. 밖의 폰과 집의 태블릿처럼 다른 네트워크면 안 보임.

- **L1 묶기와 연결** (`link/`): 연결 코드 20자(헷갈리는 0·O·1·I 뺀 32글자, 100비트, `LinkCode`). 코드에서 HKDF-SHA256으로 그룹
  표시(12자, Wi-Fi 서비스 이름에 들어감)와 AES-256 키를 만듦. 코드는 `SecureVault`에만(`link_code`), 자가진단·로그에 없음.
  메시지는 전부 AES-256-GCM(메시지마다 무작위 nonce, 보낸 기기 id를 덧붙임 자료로, `LinkCrypto`), 1분 넘은 것과 이미 본 것은 버림.
  찾기는 `NsdManager`(DNS-SD `_sirenlink._tcp`, 이름 `siren-<그룹>-<기기 id>`), 연결은 TCP(기기 id가 작은 쪽이 검), 프레임은 길이 4바이트
  + 봉인한 내용, 1 MiB까지(`LinkNet`). 기기·종류·되틀기 처리는 전송과 무관한 `LinkHub`. 앱이 화면에 있거나 재생 중이거나 리모컨일 때만
  켜져 있고 그 뒤 60초에 끔. 완전히 닫힌 Siren은 안 보임(계획과 같음).
- **Android 17 로컬 네트워크 권한**: targetSdk 37이라 `ACCESS_LOCAL_NETWORK`(NEARBY_DEVICES 묶음)가 없으면 시스템이 같은 Wi-Fi 통신을
  막음(developer.android.com "Local network permission" 12-14 확인). 매니페스트에 넣고 설정 화면에서 요청. Android 16 이하는 필요 없음.
  같은 묶음의 Bluetooth 권한을 이미 줬으면 따로 묻지 않음(문서).
- **설정 > 내 Siren 기기** (`settings/LinkSettings.kt`): 켜기, 권한, 연결 코드(만들기 / 다른 기기의 코드 입력 / 보기 / 새 코드), 이 기기 이름
  (기본: 폰 이름), 이 Wi-Fi에서 찾은 기기(재생 중인 곡). 설정 첫 화면 계정 아래 줄. 문자열 3개 언어(`strings_link.xml`). 자가진단 "Siren link" 줄.
- **L2 넘기기·리모컨**: 출력 기기 목록에 "내 Siren 기기" 머리글과 찾은 Siren 줄(`Outputs.Row.Siren`), 같은 기기의 Spotify Connect 줄은 숨김.
  고르면: 여기에 곡이 있으면 넘김(`LinkSession`을 보내고 상대가 8초 안에 상태를 보내면 여기를 멈추고 리모컨이 됨, 아니면 "○○에서
  시작하지 못했어요"), 여기에 곡이 없으면 붙기(리모컨만). 리모컨에서 "이 휴대폰" = 돌려받기. 다른 기기가 사라지면 마지막 상태로 멈춰
  보이고 ▶를 누르면 여기서 이어 재생.
  - 세션 만들기(`LinkSessions`): 공용 플레이리스트(`MixedQueue`의 큐 순서, 플레이리스트 id), 이 폰의 플레이어(기기 곡·YouTube Music,
    라디오), Spotify(곡과 다음 곡들, 재생 위치 uri). 200곡까지(재생 곡 앞 20곡).
  - 받는 쪽은 있는 입구만 부름: Spotify = `PlayRouter.playContext/playUris`(받는 기기의 폴백 모드가 그대로 일함), 기기 곡·YouTube Music =
    `playLocal`/`playYtmRadio`, 공용 플레이리스트 = `MixedQueue.play`(임시 플레이리스트 `link.<id>`). 곡이 재생되면 위치·멈춤·반복을 맞춤.
    폴백 모드와 YouTube Music 재생 길은 고치지 않음.
  - 기기 곡("로컬곡도"): 받는 기기에 같은 파일(제목·아티스트 같고 길이 2초 안, `LinkMatch`)이 있으면 그것, 없으면 재생 곡과 그 뒤 10곡은
    YouTube Music에서 같은 곡(폴백 모드의 찾기 `SirenApp.ytmSame`), 그 밖은 건너뜀. 보낸 기기에서 파일을 받아 가며 재생(L4)은 아직.
  - 리모컨(`Link.Remote`): `PlayerStore.pin`이 다른 기기의 곡·대기열·위치·셔플·반복·출력을 모든 쓰기 위에 덮음(이 폰의 플레이어가 보고해도 안
    보임, 화면 배치 값은 그대로). `PlayRouter`의 세 번째 길: ⏯ ⏭ ⏮ 탐색 셔플 반복은 명령으로, 새 재생(Spotify 목록, 기기 곡, 라디오,
    공용 플레이리스트, 이어서 재생 줄 누르기)은 그 기기에서. 출력 표시는 그 기기 이름과 모양(`OutputDevice.Kind.SIREN`).
- 테스트(새로): `LinkCodeTest` 4(고정값은 Python hmac으로 따로 계산해 맞춤), `LinkCryptoTest` 4, `LinkHubTest` 6(두 기기, 다른 코드의 기기,
  되틀기, 끊김, 겹친 연결, 세션 왕복), `LinkSessionsTest` 8(세 주인, 자르기, 리모컨 보기, pin, 파일 찾기, 서비스 이름), `LinkRemoteTest` 2
  (라우터 세 번째 길, 리모컨 표시), `OutputsTest` +3. 전체 단위 테스트 1,367개 통과(동작 테스트는 CI). 처음 한 번 `BrowseShotTest`가
  실패: 설정 화면의 `return@key`가 잘못된 클래스를 만듦(내 변경, 고침).
- 하지 않은 것: L3(동기화, Google Drive 앱 폴더로 바뀜), L4(파일 보내기), 리모컨의 좋아요·＋ 동작과 "넘겨받음" 알림(계획 질문 3, 빌드 뒤).
  리모컨인 동안 이 폰의 `SpotifyPlayback` 폴링은 줄이지 않았음(화면에는 안 보임).
- [실기기] 폴드 울트라와 탭 S10+를 같은 Wi-Fi에 두고: 한쪽에서 코드 만들기 → 다른 쪽에 입력 → 서로 "찾은 기기"에 뜨는지 / 출력 목록에 뜨고
  Spotify 줄과 겹치지 않는지 / YouTube Music 곡 넘기기와 위치 이어짐 / Spotify 플레이리스트 넘기기 / 공용 플레이리스트 넘기기 / 기기 곡
  넘기기(같은 파일이 있는 경우, 없는 경우) / 리모컨에서 ⏯ ⏭ 탐색·다른 곡 누르기·이어서 재생 줄 / 돌려받기 / 받는 기기 화면이 꺼진 채
  재생 / Android 17 기기라면 권한 요청.

### 2.9.0 병합 메모 (12-14, `claude/project-thread-lrksn9`)

2.8.7(next-v2.8.7, 6930edee, 12-13 23:48 KST 배포) 위에 `cnjdz6` @e739f91c(Siren 링크 L1+L2, 위 절)를 그대로 올림(fast-forward, 충돌 없음).
VERSION 2.9.0(새 기능). 연결 코드는 `SecureVault`에, 기능은 기본 꺼짐. 새 권한 `ACCESS_LOCAL_NETWORK`.
2.9.0 b115(CI run 49134242804: 단위 1,367, 동작 959) 12-14 02:13 KST 전달.

### 2.9.1 (12-14, `claude/project-thread-lrksn9`)

- **가로 폰·커버 화면의 움직이는 커버** (사용자 12-14 "커버 가로화면에서는 애니메이션 커버 작동 안하네", 코디네이터의 "움직이는 커버만
  가로에서도 켜면 될까요?"에 "ㅇㅇ"). 원인(코드): `PlayerScreen`의 `clipOpen`이 `WindowKind.PHONE_SIDE`에서 영상을 전부 껐음(b65 "폰
  가로만!!"은 Canvas에 대한 것). 고침: PHONE_SIDE에서는 Apple 움직이는 커버(`app.motion.ready`)만 보이는 영상 후보(`clipsHere`), Canvas는
  그대로 없음. 동작 테스트 CV14(891×411에서 움직이는 커버가 커버 자리 그대로), CV10(Canvas 없음) 유지. [실기기] 폴드 울트라 커버 화면
  가로, 움직이는 커버가 있는 곡.
- 태블릿 가사 화면 축소 플래토: 사용자가 처음 시안들을 물리고 "원래 지금 재생중 올리면 나오는 축소 꺼내봐" → 올린 블록(`PlateauRows.mini`)
  모양의 시안을 실제 렌더로 만들어 카드로 물음(/mnt/project-files/mockups/tablet-compact-plateau-raised.jpg). 답 전에는 코드 안 바꿈.
- 폰 가로 가사 화면 "지금 재생중 정렬": 무슨 정렬인지 아직 모름(접힌 카드는 12-12 "하단바는 앨범 크기만!"대로 커버 폭, 재생 중 줄은 오른쪽
  반의 가운데 기준). 시안으로 물을 예정.


### 카드 위젯: 버튼을 누르면 홈 페이지가 밀림, 면이 겹치거나 빔 (12-14, `claude/project-thread-wke561`, 기준 `lrksn9` @40a0c1cd)

사용자 12-14 01:13 KST 녹화(2.8.7, One UI 홈) "이건 또 새로운 지랄이군", 01:46 "아니 그게 아니라 버튼 누르면 홈 페이지를 밀어내잖아".

- 녹화에서 본 것(스틸 30fps, 화면 띠별 가로 이동량 측정): 카드 양 끝 버튼(가사·목록)을 누를 때마다 위젯들과 검색창이 있는 홈 페이지가 통째로 옆으로 밀렸다가(1080px 화면에서 수십 px) 약 1초에 걸쳐 제자리로 돌아옴. 하단 독·상태바는 그대로. 같은 녹화에서 면 전환도 어긋남: 가사 → 커버는 커버가 한 번에 튀어나오고 가사가 그 위에 겹쳐 흐려짐, 커버 → 목록은 커버가 한 번에 사라지고 카드가 0.3초 빈 뒤 목록이 나타남.
- 원인(2.8.7 깜빡임 수정, `animateLayoutChanges` 틀):
  - 페이지 밀림: 숨기는 면을 `GONE`으로 했음. `LayoutTransition`은 자식이 `GONE`에서/으로 바뀌면 레이아웃 변화로 보고 크기·위치·스크롤 애니메이션을 준비하는데, 기본값(`animateParentHierarchy`)이 위로 거슬러 올라가 **런처의 페이지 뷰까지** 같은 애니메이션을 검. 그래서 런처 페이지의 위치·스크롤이 움직임. RemoteViews로는 이 기본값을 끌 수 없음.
  - 겹침·빈 카드: 두 면이 한 틀에 있었음. 한 틀의 `LayoutTransition`은 자식 하나가 나타날 때 진행 중인 사라짐을 끝내 버리고, 사라질 때 진행 중인 나타남을 끝내 버림. `CardLook.show`가 커버 → 패널 순으로 바꾸므로, 커버가 나타나면 패널이 숨겨지는 순간 커버의 페이드인이 끝나 버림(튀어나옴), 커버가 사라지면 패널이 나타나는 순간 커버의 페이드아웃이 끝나 버림(빈 카드). 패널 안 가사·목록·안내도 같은 구조.
  - 2.8.7 테스트는 "틀의 전환이 돈다"만 보고 위쪽 뷰와 다른 자식의 애니메이션을 보지 않아 놓침.
- 고친 것:
  - 숨기는 면·부분은 `INVISIBLE`(`CardLook.show`, 레이아웃의 기본값도 `invisible`). 모든 면이 같은 틀을 채우므로 자리를 비울 필요가 없음. 페이드만 돌고 레이아웃 애니메이션은 준비되지 않음.
  - 면(`widget_card_open`, `widget_card_panel`)과 패널의 부분(가사 목록, 다음 곡, 안내)을 각자 자기 틀(`widget_card_*_frame`, `animateLayoutChanges`)에 하나씩. 서로 끊지 않아 나가는 면이 0.3초 흐려지고, 이어서 들어오는 면이 0.3초 나타남(기본 지연 300ms).
- 테스트 `aTurnFadesOnlyTheFacesOneAfterTheOtherAndMovesNothingAroundTheCard`(카드를 페이지 역할 FrameLayout 안에 둠, 전환 7가지): 각 면·부분이 혼자 틀에 있고 `GONE`이 아님, 전환 직후 틀들이 준비한 크기·위치 애니메이션 0개(옛 코드: 32~40개), 나가는 면은 사라짐 애니메이션 중, 들어오는 면은 나타남 애니메이션 대기 중이고 알파 0(옛 코드: "→ 커버"·"목록 → 가사"에서 바로 1), 나타남 지연 ≥ 사라짐 길이, 끝나면 알파 1. 옛 코드에서 이 검사들이 실패하는 것을 확인(구조 검사를 뺀 임시 실행으로 동작 검사 값까지 확인). Robolectric은 레이아웃 전환 애니메이터를 첫 프레임에 끝내서 중간 알파는 읽지 못함(그래서 시작 상태로 검사). 기존 테스트의 숨김 기대값은 `GONE` → `INVISIBLE`로 바꿈(같은 검사, 숨기는 방식만 바뀜).
- 여기서 확인한 것: 로컬 Gradle `:next:testDebugUnitTest --tests 'com.oneuibook.siren.next.widget.*'` CardLookTest 21, WidgetSnapshotTest 7 통과. 이 파일들을 쓰는 다른 테스트 없음. 전체 스위트와 BehaviourTest는 여기서 돌리지 않음(빌드 CI에서).

[실기기] 확인:
- [ ] 카드의 가사·목록 버튼을 눌러도 홈 페이지(다른 위젯, 검색창)가 움직이지 않음
- [ ] 면이 바뀔 때 나가는 면이 흐려진 뒤 새 면이 나타남(겹치지 않고, 빈 카드가 오래 남지 않음): 커버 ↔ 가사, 커버 ↔ 목록, 가사 ↔ 목록
- [ ] 2.8.7에서 고친 1초 깜빡임이 다시 생기지 않음

### 2.9.2 축소 플래토 = 재생 중 블록 모양 (12-14, 카드 답 전에 미리 만듦)

사용자 12-14 01:28 KST "태블릿 축소 플래토 정보 표시 잘못됨. 제목, 아티스트 보여줘야지 재생 기기는 중복중임", "축소 플래토 작업 전에
시안 표시". 첫 시안들(제목·아티스트 한 줄 + 음질, 다른 스레드의 A/B)은 "아니 다 별론데... 원래 지금 재생중 올리면 나오는 축소
꺼내봐"로 물림. 재생 중 블록(`PlateauRows.mini`) 모양 시안(실제 렌더)에 "더 고칠 게 있음" → "공간 여유가 있어서 조금 제목 폰트와 재생
표시를 키워도 됨" → 제목 줄 34 → 44dp, ⏮⏯⏭ 0.62 → 0.9(간격도 같은 비율) 시안(/mnt/project-files/mockups/tablet-compact-plateau-raised-2.jpg)을
카드로 물음.

- 코드: `PlateauRows.compactForm` = `raised(w, f, big = true)`(재생 중 블록과 한 구현, `mini`도 `raised(big = false)`). 큰 쪽은 위의
  가사 줄 없이 면이 맨 위, 제목 줄 `COMPACT_TITLE_H` 44, 버튼 `COMPACT_TRANSPORT_SCALE` 0.9, 줄 18dp 아래, 막대 20dp 아래, 높이
  `COMPACT_H` = 115dp(예전 `compactH(form)` 147dp). 출력 기기, 셔플·반복, 시간 없음, 음질은 아티스트 뒤. 제목은 ⏮ 상자 4dp 앞에서 끝남.
- 테스트: `PlateauRowsTest.compactIsTheRaisedBlockWithTitleAndArtistLarger`(예전 `compactRowsEvenAndSymmetric` 대체: 바뀐 동작),
  `PlateauShotTest.theSmallPlateauDrawsTitleAndArtistNotTheOutput`(픽셀). 일부러 바꾼 기대값: `LayoutTest` 태블릿 카드 높이
  `COMPACT_H`, 1:1:1에서 카드 위치(차이만큼 아래)와 커버 위치(차이의 반만큼 아래). 전체 단위 1,369 통과.
- [실기기] 탭 S10+ 가로 가사 화면, 다음 재생·곡 정보 칸: 제목·아티스트·음질, 큰 ⏮⏯⏭, 기기 이름 없음, 커버와 겹치지 않음.

### 위젯 하나로: 크기에 따라 바 ↔ 카드 (12-14, `claude/project-thread-emjyj6`, 기준 `lrksn9` @3d1ec01)

사용자 12-14 10:18 KST "위젯...4×1 4×4가 따로가 아니라 걍 사이즈 변경으로 되게".

- 위젯 목록에는 Siren 위젯 **하나**(`NowPlayingCard`, 이름 "Siren 지금 재생 중")만 나옴. 놓으면 4×4 카드, 세로로 줄여 한두 줄 높이가 되면
  바(`CardLook.bar`), 다시 늘리면 카드(`CardLook.views`). 가로·세로 모두 크기 조절, 최소 180×40dp(한 칸 높이).
- 기준: 위젯의 **세운 상태 높이**(`OPTION_APPWIDGET_MAX_HEIGHT`)가 `WidgetShape.CARD_MIN_DP` = 200dp 이상이면 카드, 아래면 바. 200은
  카드의 예전 최소 크기(그보다 작으면 커버·글자·버튼이 안 들어감). 폰을 눕혀도 모양이 바뀌지 않게 세운 높이만 봄. 런처가 크기를
  안 알려 주면 예전대로(카드 위젯은 카드, 바 위젯은 바).
- 방식: 앱이 위젯마다 크기를 보고 한 레이아웃을 골라 그림(`WidgetShape.split`). 크기를 바꾸면 런처가 부르는
  `onAppWidgetOptionsChanged` → 앱이 돌고 있으면 플레이어에서 바로 다시 그림(`nudge`, 새로 카드가 된 위젯은 가사를 지금 줄로 맞춤),
  아니면 저장해 둔 스냅샷으로 그림(`NowPlayingWidget.stored`). 크기별 RemoteViews 맵(Android 12)은 쓰지 않음: 1초 재생 부분·가사
  줄은 한 레이아웃의 작은 업데이트이고, 런처는 그 작은 업데이트를 마지막 전체 그림에 합쳐서 받으므로(깜빡임 버그) 위젯 하나에 레이아웃
  하나가 단순함. 남겨 두는 동작(one-shot) 추가 없음.
- 이미 홈 화면에 놓인 위젯: 옛 바 위젯(`NowPlayingWidget`)은 매니페스트에 그대로 두고 `widgetFeatures="hide_from_picker"`로 목록에서만
  숨김. 리소스 모양도 가로·세로 크기 조절로 바꿔서, 옛 바를 늘리면 카드가 되고 옛 카드를 줄이면 바가 됨(같은 규칙).
- 문자열: `widget_card_name` 지움(세 언어), `widget_card_description`을 하나 된 위젯 설명으로.
- 테스트 `WidgetShapeTest` 6개: 높이 기준, 카드 위젯을 줄이면 바·늘리면 카드(실제 앱의 follow 경로로), 옛 바를 늘리면 카드·줄이면 바,
  두 제공자 위젯이 모양별로 나뉨, 스냅샷 그림도 크기를 따름, 목록에는 카드만·둘 다 양방향 크기 조절·최소 40dp.
- 여기서 확인: 로컬 `:next:testDebugUnitTest --tests 'com.oneuibook.siren.next.widget.*'` 34개 통과(CardLook 21, WidgetShape 6,
  WidgetSnapshot 7), 전체 단위 1,375 통과(18 건너뜀: 네트워크). 동작(behaviour) 스위트는 빌드 CI에서. 이 클라우드에서는 InnerTubeX를 JitPack 대신 태그 v0.7.0을 직접 빌드해 mavenLocal에 둠(저장소 밖).

[실기기] 확인:
- [ ] 위젯 목록에 Siren 위젯이 하나만 보임
- [ ] 놓으면 카드, 세로로 한 줄까지 줄이면 바, 다시 늘리면 카드 (폰, 폴드 울트라 안쪽 화면)
- [ ] 예전에 놓은 바·카드 위젯이 그대로 보이고, 크기를 바꾸면 위처럼 바뀜
- [ ] 두 줄 높이에서 바/카드 중 어느 쪽이 나오는지 (200dp 기준이 맞는지)

### 2.9.4 폰 가로 가사 화면의 재생 중 줄 (12-14)

사용자 12-14 01:28 KST "지금 재생중 정렬"(폰 가로 가사 화면 스크린샷). 시안(/mnt/project-files/mockups/phone-landscape-strip-A.png: 재생 중
줄이 커버 바로 옆에서 시작, 가운데 빈칸 없음)에 11:39 KST "ㅇㅇ". `PlayerLayout` 폰 가로(PHONE_SIDE) 가사: 재생 중 줄 왼쪽 =
min(접힌 카드 오른쪽 + 2 × TWO_COL_M, 가운데 + TWO_COL_M), 오른쪽 끝은 그대로. 가사 줄(`lyricsBox`)과 Aa·Sing은 예전처럼 오른쪽 반
(가운데 + TWO_COL_M)에서 시작. 가사를 닫은 화면은 바뀌지 않음. 테스트 `LayoutTest.phoneOnItsSideLyricsBarsMatch` 기대값을 일부러
바꿈(줄 시작 자리, 가사는 오른쪽 반). 전체 단위 1,375 중 `MoreSyncTest.lyricsPlusRacesTheMirrorsAndAsksTheLastGoodOneFirst`가 한 번
ConcurrentModificationException으로 실패, 다시 돌리니 통과(이 변경과 무관한 가사 미러 경주 테스트, 흔들림으로 봄). 동작 테스트 960 통과.
[실기기] 바 폰 / 폴드 울트라 커버 화면을 눕혀 가사 열기: 재생 중 줄이 접힌 카드 바로 옆에서 시작하고 가사 줄과 겹치지 않음.

### 2.9.5 링크 6자리 짝짓기, 캔버스 곡의 움직이는 커버, 태블릿 축소 플래토 (12-14)

1. Siren 링크 짝짓기(사용자 12:54 KST "링크 1,2단계 됨. 코드 6자리까지 줄여도 뭐..."). 그룹 비밀은 32바이트 난수(`LinkCode.newSecret`,
   SecureVault `link_secret`, Base64). 설정 > 내 Siren 기기의 "기기 추가"가 3분짜리 일회용 6자리 숫자를 띄우고(`LinkPair.CODE_MS`),
   다른 기기에서 "다른 기기의 코드 입력"에 넣으면 같은 Wi-Fi에서 `_sirenpair._tcp`로 찾아 붙어 비밀을 넘겨받음(`LinkPairNet`).
   방식은 블루투스 LE의 passkey entry: P-256 ECDH(minSdk 31에서 X25519는 API 33부터라 P-256), 코드 20비트를 한 비트씩 커밋 후 공개,
   전체 대화 해시로 세션 키(HKDF), 받는 쪽이 키를 증명한 뒤 비밀을 AES-GCM으로 봉해 보냄. 코드 한 개에 시도 한 번(맞든 틀리든 그 뒤
   닫힘), 가운데서 가로채려면 2^20분의 1. "새 그룹 만들기"는 새 비밀(다른 기기 모두 다시 짝짓기). 2.9.0의 20자 코드 그룹은 그대로
   이어짐(코드 글자가 곧 비밀, 같은 그룹 태그·키). 연결 코드 만들기·보기·새 코드 줄과 그 문자열은 지움, `LinkCode.make/format` 지움
   (테스트 `codesAreTwentyOfTheThirtyTwo`는 알파벳 검사만 남김). 테스트 `LinkPairTest` 7개, `LinkCodeTest.anOldCodeAsASecretIsTheSameGroup`.
2. 움직이는 커버(사용자 13:00 KST "지금 캔버스 있으면 움직이는 커버를 아예 안가져와서 가로에서 움직이는 커버가 안뜨고, 영상 끄면
   그것도 꺼지는거야"). 원인 확인: `MotionStore.follow`가 Spotify 곡은 Canvas가 "없음"이라고 답한 뒤에만 물었고(`canvasSaid`),
   `SirenApp`의 `shows`가 Canvas 설정 끔이면 꺼졌으며, `PlayerScreen`이 모든 클립을 `CanvasLook.clipsOn()`으로 막았음. 이제
   Canvas 답을 기다리지 않고 묻고(`canvasSaid`, `first` 인자와 `canvas.onAsked` 연결 지움), 움직이는 커버 스위치만 따름(모바일
   데이터에서는 Canvas가 "항상"일 때만 받음). 화면은 Canvas는 Canvas 설정, 움직이는 커버는 제 스위치로 거르고, 세로 화면은
   예전처럼 Canvas 먼저, 폰 가로는 움직이는 커버. ⋮ "Canvas 잠시 끄기"는 예전처럼 둘 다. 테스트: `MotionStoreTest.canvasFirst`,
   `theDebugSwitchAsksOverCanvas`를 `aSongWithACanvasGetsItsMovingCoverToo` 하나로 바꿈(일부러 바꾼 동작), BehaviourTest CV13은 바탕
   사진을 두 스위치 모두 끄고 찍음, CV15 추가(Canvas 있는 곡, 폰 가로에서 움직이는 커버가 커버 자리).
3. 태블릿 축소 플래토(사용자 13:10 KST "B인데 재생바를 제 위치로", 재생바를 아래로 내린 시안에 "이것도 아니야", 13:17 KST
   "이 레이아웃을 사이즈에 맞춰서" + 폰의 올린 플래토 사진). 폰의 올린 블록(제목, 아티스트 뒤 음질, 오른쪽 ⏮⏯⏭, 아래 재생바)을
   `COMPACT_SCALE` 1.375배(한 패널 카드 544dp / 폰 395dp)로 글자·버튼까지 통째로 키움(`PlateauRows.compactForm`), 높이 `COMPACT_H`
   ≈ 130.6dp. 2.9.2의 큰 제목·버튼 상수(`COMPACT_GROW` 등)는 지움. 너비마다 다르게 키우면 패널이 움직일 때 높이가 바뀌어
   한 배율로 고정. 시안 /mnt/project-files/mockups/tablet-compact-plateau-scaled.jpg. 테스트 `PlateauRowsTest.compactIsTheRaisedBlockScaledUp`
   (이전 `compactIsTheRaisedBlockWithTitleAndArtistLarger` 대체).
[실기기] 두 기기에서 짝짓기(맞는 코드, 틀린 코드, 3분 지남), 2.9.0 코드로 묶인 기기 그대로 보이는지; Canvas 있는 곡 폰 가로 움직이는
커버, Canvas 끔 + 움직이는 커버 켬; 탭 S10+ 가사 화면 축소 플래토.

### 2.10.0 (예정): Siren 링크 L3·L3b — 내 Siren끼리 같은 Wi-Fi에서 동기화 (12-14, `claude/project-thread-fartz8`)

사용자 12-14 "ㅇㅇ"(링크 3단계 시작). 처음엔 Google Drive 앱 데이터 폴더로 만들었으나 사용자 14:16 KST "근데 너무 복잡한디" → "1":
**Google 로그인·Cloud 설정 없이 링크 자체로**(L1+L2와 같은 같은 Wi-Fi 직접 연결, 같은 그룹 키로 암호화). Drive 코드(로그인, 매니페스트 스킴,
Gradle 클라이언트 id, 설정 줄)는 들어가지 않음. 기준 코드 lrksn9 388428d(2.9.5). 링크 짝짓기(`LinkCode`/`LinkPair`)는 건드리지 않음.

- **무엇이 맞춰지나**: 공용 플레이리스트(이름·설명·커버·곡·순서), 앱 좋아요, 곡별 가사 연결(손으로 고른 가사·번역, "가사 없음")과 싱크 보정
  (Aa ±, "가사 여기서 시작"). 설정은 기기마다 따로(계획 질문 1의 답). 직접 고른 커버 사진 파일은 그 기기에만(계획 L5).
- **언제**: 짝지은 기기가 서로 보이면(링크가 켜져 있고 같은 Wi-Fi) 서로 목록(`dig`: 문서 이름 → 해시)을 보내고, 해시가 다르거나 상대에 없는
  문서(`doc`, gzip)를 보냄. 받은 쪽은 자기 것과 합쳐 저장하고, 합친 결과가 받은 것과 다르면 되돌려 보내 둘이 같아짐. 서로 보이는 동안 바꾸면
  2초 뒤 바뀐 문서만 보냄(`LinkShare.SOON_MS`). 서버가 없어 한쪽이 꺼져 있으면 다음에 만날 때 맞춰짐. 문서 하나 gzip 700 KB 넘으면 안 보냄
  (링크 프레임 1 MiB). 받는 문서는 이름 형식 검사, 풀었을 때 16 MB 상한.
- **합치기 규칙**(`playlist/PlaylistMerge.kt`, 순수 함수): 줄마다 무작위 id `rid`(10자)와 넣은 시각; 줄 = 양쪽 합집합 − 지운 줄(`gone`:
  rid → 지운 시각); 순서 = 마지막으로 순서를 바꾼 쪽(같으면 기기 id, 줄 수, 줄 목록 순)이 기준, 다른 쪽 새 줄은 그쪽에서 바로 앞이던 줄
  뒤에(없으면 맨 위); 이름·설명, 커버 = 나중에 정한 쪽; 지운 플레이리스트는 그 뒤에 고친 것이 없으면 지워진 채. 앱 좋아요는 같은 곡을
  한 번만(rid 작은 쪽, 다른 줄은 지운 줄로 남겨 되살아나지 않게). 순서 바꿔 합쳐도·두 번 합쳐도 같음(무작위 테스트).
- **기존 파일과의 관계**: `unified_playlists_v1.json` 그대로, 필드만 더함(`rid`, `at`, `dev`, `oid`, `ouri`, `nameAt`, `coverAt`, `orderAt`,
  `orderBy`, `gone`). 옛 파일은 읽을 때 줄 id를 한 번 붙여 다시 씀. 지운 플레이리스트 표시는 `{"id","gone"}` 항목(이름이 없어 이전
  Siren은 건너뜀). 파일 상한 2 MB → 8 MB. `Entry`의 같음 비교는 곡 내용만(동기화 표시는 뺌): 예전 테스트와 동작 그대로.
- **기기 곡 줄**: 보낼 때는 만든 기기의 파일 번호와 기기 id(`dev`)로, 받은 기기에서는 같은 곡(제목·첫 아티스트·길이 3초 안)의 이 기기 파일로
  바꿔 둠(원래 값은 `oid`/`ouri`). 없으면 아무것도 안 트는 자리표시(`x…`, 흐리게). 만날 때마다 다시 찾음. 파일 스트리밍은 L4.
- **다른 기기에서 온 변경은 Spotify·YouTube Music으로 다시 보내지 않음**(만든 기기가 이미 보냄). 공용 플레이리스트의 Spotify 사본 id도
  함께 다녀서(`spotify` 필드, `SpotifySync.spotifyCopyOf/adoptCopy`) 두 번째 기기가 사본을 또 만들지 않음. 앱 좋아요 이름은 기기 언어대로.
- **가사**: 연결 파일(`files/lyrics_pin`)은 그대로 실어 나르고, 연결을 뗀 시각과 보정한 시각은 `files/link_sync_lyrics_v1.json`에. 연결과
  보정은 따로 "나중 쪽". 지금 듣는 곡의 연결이 바뀌면 가사를 다시 읽음.
- **새 파일**: `link/LinkSync.kt`(목록·문서 주고받기), `link/SyncDocs.kt`, `link/PlaylistDocs.kt`, `link/LyricDocs.kt`, `link/LinkShare.kt`(앱 연결,
  자기 스레드), `playlist/PlaylistMerge.kt`. 고친 곳: `LinkWire`(`dig`, `doc`), `LinkHub`(`onSync`), `Link`(새로 보인 기기 알림, `sendSync`),
  `UnifiedPlaylists`(필드·시각 기록·`applyRemote`), `LyricsPins`/`LyricOffsets`(바뀜 알림, 원본 읽기·쓰기), `SpotifySync`, `SirenApp`,
  설정 > 내 Siren 기기(짝지은 뒤 안내 한 줄 + "마지막으로 받은 기기·시각"), 문자열 2개 × 3개 언어.
- **테스트(새로)**: `PlaylistMergeTest` 9(양쪽 새 줄, 지운 줄, 순서, 이름, 지운 플레이리스트, 좋아요 한 번, JSON, 세 기기 무작위 편집 40회 수렴,
  무작위 쌍 교환·흡수 60회), `LinkSyncTest` 9(두 기기와 그 사이 줄: 만나면 전달·다시 만나면 목록 둘만, 함께 있을 때 바로 전달, 떨어져 있던
  동안의 편집 수렴, 좋아요 한 번·취소 전파, 삭제 전파, 기기 곡 대체·흐림·나중에 찾음, 가사 연결·보정 왕복, 깨진·남의 문서 버림, 옛 파일 줄 id).

[실기기] 확인 (두 기기 모두 링크 켬, 짝지음, 같은 Wi-Fi):
- [ ] 폰에서 공용 플레이리스트를 만들고 곡 추가 → 몇 초 안에 태블릿에도 같은 목록
- [ ] 앱 좋아요(＋)가 다른 기기에도 ✓로 뜸, 한쪽에서 취소하면 다른 쪽도 취소
- [ ] 한 기기의 Wi-Fi를 끄고 둘 다 같은 플레이리스트를 고친 뒤 다시 켬 → 앱을 열면 같은 목록
- [ ] 한쪽에서 플레이리스트를 지우면 다른 쪽에서도 사라짐
- [ ] 기기 곡 줄: 같은 파일이 있는 기기에서는 재생, 없는 기기에서는 흐림
- [ ] 가사 직접 연결과 Aa 보정이 다른 기기의 같은 곡에 그대로
- [ ] 설정 > 내 Siren 기기에 "마지막으로 받은" 기기와 시각

### 2.10.1 링크 코드 띄우기 고장, 위젯 크기별 목록 (12-14)

1. 사용자 16:00 KST "코드띄우기 고장"(녹화: 기기 추가를 여러 번 눌러도 코드가 안 뜸). 원인(코드 확인 + 재현 테스트): 기기 추가 탭이
   `changed()`로 `key(tick)`을 바꿔 그 안의 화면을 새로 만들었고, 그 안에 있던 `DisposableEffect { onDispose { cancelPairing() } }`가
   옛 화면이 떠날 때 방금 만든 코드를 지움. 탭에서 `changed()`를 빼고, 페이지를 떠날 때만 지우도록 `key(tick)` 밖으로 옮김. 테스트
   `LinkSettingsPairTest.addingADeviceShowsTheCodeAndKeepsIt`(고치기 전 코드에서 "Idle"로 실패하는 것 확인, 고친 뒤 통과).
2. 사용자 16:03 KST "같은 위젯인데 걍 사이즈별로 호출할 수 있게 하자"(4×4 기본이라 앱 아이콘의 위젯 팝업에 안 들어감; 중간의 "기본 34로",
   "높이가 3"은 "아아니다"로 취소). 같은 위젯을 위젯 목록에 4×1(`NowPlayingWidget`, 다시 보이게), 4×3(`NowPlayingCard43`, 새 항목,
   minHeight 200dp = 카드), 4×4(`NowPlayingCard`)로. 그리는 코드와 크기별 모양 규칙(`WidgetShape`)은 하나. 4×2는 넣지 않음(그 높이는
   어차피 바 모양). 테스트 `WidgetShapeTest.theWidgetIsListedAtThreeSizes…`(이전 `onlyTheCardIsInTheWidgetList…`를 일부러 바꿈),
   `theFourByThreeEntryIsTheSameWidget`.
[실기기] 기기 추가를 누르면 6자리가 뜨고 3분 남은 시간이 줄어듦; 앱 아이콘 길게 눌러 위젯 팝업에 4×1·4×3이 보이고 놓으면 각각 바·카드.

### 2.10.2 Spotify 곡이 갑자기 유튜브 폴백으로, 폰 가로 가사 칸, 앨범 ＋의 Spotify 좋아요 (12-14)

2.10.1은 CI에서 새 테스트 하나(`LinkSettingsPairTest`)가 느린 기기에서 화면 갱신을 덜 기다려 실패해 전달하지 않았고, 그 내용은 이 빌드에 함께.
원인: Robolectric에서 Compose 화면은 다른 UI 테스트 뒤에 프레임이 안 넘어감(앨범·아티스트 페이지 테스트와 같은 이유). 이 테스트를 그것들처럼
동작 검사 JVM(`behaviourDebugUnitTest`)으로 옮김(앱 코드는 그대로).

1. 사용자 16:34 KST "스포티파이 재생되는걸 갑자기 넘겨버림", "유튜브 폴백으로"(스크린샷: LOOM, 2~9번 줄에 유튜브 표시, Nice to Meet You가
   유튜브로 재생). 16:36 자가진단: 폴백 기록이 잘려 첫 판단은 남지 않았고, 곡 ID도 줄과 맞출 수 없어 정확한 경로는 확정 못 함. 확인된 것:
   LOOM은 전곡이 Spotify에서 재생되는 앨범이고, 2~9번처럼 여러 곡이 한꺼번에 표시되는 것은 `ListFallback.spotify()`가 "Spotify가 다음 곡보다
   더 멀리 갔다"(⏭·곡 끝·요청한 곡 대신 다른 곡 시작)로 사이 곡을 모두 "건너뜀"으로 넘기는 경로뿐. Spotify가 순서와 다르게 가는 이유는 직접
   넣은 곡, Spotify 자체 셔플, 늦게 온 상태 등 여러 가지라 순서만으로는 증거가 안 됨. 고침: 목록이 재생 가능하다고 직접 밝힌 곡
   (`YtmFallback.Want.listed`, 웹 플레이어의 playability / API의 is_playable)이 사이에 하나라도 있으면 그 이동으로는 아무것도 넘기지 않음.
   한 번도 재생 안 하고 떠난 곡도 같은 규칙. 시작에서 8초 멈춘 곡과 Spotify의 거절은 그대로 폴백. 웹 플레이어 목록에 playability가 없는
   줄은 이제 "모름"(전에는 재생 가능으로 채움). 판단마다 이유를 자가진단의 폴백 기록에 "list: …"로 남김. 테스트
   `ListFallbackTest.spotifyLandingFarOnPlayableSongsTakesNothingToYouTubeMusic`,
   `aSongTheListSaysCantPlayOrThatSticksIsStillStoodInFor`.
2. 사용자 16:52 KST "이제 가로 가사칸 먹는게 이상한데"(폰 가로 가사 화면). 2.9.4에서 재생 중 바를 앨범 바로 뒤로 당겼는데 가사 줄은 오른쪽
   절반에 남겨 둬 앨범과 가사 사이가 비었음. 가사 칸을 바의 폭으로, 첫 글자를 바 안 앨범 썸네일(바 왼쪽 끝에서 12dp)과 같은 세로줄에
   (`Layout.STRIP_ART_IN`, 가사 뷰의 줄 안쪽 여백 `LyricsLook.LINE_IN` 16dp 반영). 테스트 `LayoutTest.phoneOnItsSideLyricsBarsMatch` 바꿈
   (전: 가사가 오른쪽 절반).
3. 사용자 16:55 KST "플러스 눌렀을때 스포티에 좋아요 넣는건 어디가고"(앨범 페이지 ＋ 시트에 공용 플레이리스트 항목만). Spotify 앨범의
   ＋ 시트 맨 위에 "Spotify에 좋아요 / Spotify 좋아요 취소"(보관함 저장, `/me/library`, 상태는 저장한 앨범 목록에서). ＋는 공용 플레이리스트가
   없어도 Spotify 앨범이면 보임. 테스트 `AlbumPageTest.narrowAlbumPage`/`AlbumPageWideTest.wideAlbumPage`에 ＋ → 좋아요 → PUT 확인 추가.
[실기기] LOOM처럼 Spotify에 다 있는 앨범을 듣는 동안 유튜브로 안 넘어감(넘어가면 바로 자가진단); 폰 가로 가사 첫 글자가 바의 앨범 썸네일과
같은 줄; 앨범 ＋에서 좋아요 → Spotify 앱 보관함에 앨범.

### 2.10.3 Siren끼리 Spotify 넘기기, 넘길 때 처음부터 재생, "이 기기"에 멈춘 표시 (12-14, 브랜치 `claude/project-thread-2fxw6r`, lrksn9 f552232 위)

사용자 19:43 KST: S20에서 탭 S10+로 넘긴 뒤 S20에서 폴드로 넘기려 하자 "이 휴대폰 재생기 오류: The operation is not allowed." 토스트,
그 뒤로는 어디로 넘겨도 S20에서만 소리가 남; 넘길 때마다 곡이 처음부터; 출력 창에 Siren 기기가 보이는데 "다른 기기가 없어요"; 19:52~19:54
"다른 기기에서도 실시간으로 바뀌질 않음", "이 기기가 한번 뜨면 안바뀌네". 목록의 두 줄은 Spotify Connect가 아니라 내 Siren 기기(Siren 링크)
줄. 근거: 폴드 자가진단 19:47(selftest-reports 5ab9af2)의 커넥트 기록 "new play to Computer/26d8", "new play to Computer/5f7d" ×3(받은 곡을
다른 기기로 보냄), 앱 안 재생기 seek(3989) 바로 뒤 "playing 0.0s", 넘긴 직후 Spotify 답 0.2~2.9초. S20 기록은 없어 토스트를 낸 명령은 특정 못 함.
사용자 카드(19:49 KST) "Spotify 넘기기로".
1. Spotify 곡은 받는 Siren의 앱 안 재생기로 Spotify 넘기기(`PUT /me/player`, 그 Siren이 알려 준 기기 id `Peer.spotifyDevice`): 위치·목록·셔플을
   Spotify가 그대로 옮김. 받는 쪽에 상태를 달라고(`watch`) 하고 답이 오면 그 Siren의 리모컨이 됨. 바로 거절되면(기기 id가 낡음) 예전처럼 곡 목록을
   보냄. "이 휴대폰"으로 돌려받기도 Spotify 넘기기(`takeHere`). 규칙 `LinkHand.bySpotify`.
2. 곡 목록을 받은 Siren은 Spotify 곡을 자기 재생기에서(`playContext/playUris(here = true)`, 2.0.0 23번 "다른 기기 재생 중이면 그 기기로"를
   타지 않음) 위치를 재생 요청 안에(`position_ms`) 넣어 시작. 따로 보내던 이동은 앱 안 재생기가 그 곡을 재생한다고 말한 뒤에만(공용
   플레이리스트의 Spotify 곡). 공용 플레이리스트의 첫 곡도 자기 재생기로(`playNextHere`, 10초).
3. 곡 파일·YouTube Music: 스트림이 열리기 전에 온 이동을 기억했다가 준비되면 적용(`LocalPlayback`; 전에는 재생기가 버림).
4. 넘긴 뒤 이전 Siren에 보내는 "일시정지"는 그 기기 자기 소리만 멈춤(`pauseHere`). 전에는 Spotify `/me/player/pause`라 한 계정의 재생, 곧 방금
   넘겨받은 기기를 멈췄음. Spotify 넘기기에서는 아예 보내지 않음(Spotify가 이미 멈춤).
5. 출력 창 "다른 기기가 없어요"는 Siren 기기 줄도 없을 때만(요청 한도 문구는 그대로).
6. 앱 안 재생기 오류: "The operation is not allowed"는 말로("재생기가 그 명령을 받지 않았어요 …", 3개 언어), 이 휴대폰이 재생 중이 아닐 때의
   playback_error는 띄우지 않고 커넥트 기록에만.
7. "이 기기"에 멈춘 표시: 다른 기기가 곡을 가져가면 앱 안 재생기가 빈 상태 대신 "일시정지"만 알리고, 자기 재생 중에는 아무것도 묻지 않아
   그대로였음. 이 앱이 보낸 명령 없이(3초) 일시정지가 오면 `/me/player` 한 번. 같은 Wi-Fi의 다른 Siren이 재생을 시작·멈추거나 곡이 바뀌면
   (`LinkHand.playbackMoved`) 1.5초 뒤 `/me/player` 한 번(리모컨일 때는 안 함).
테스트: `SpotifyPlaybackTest.handedOverSongPlaysHereFromItsPlace`, `refusedTransferGoesToTheCaller`, `aPauseNobodyAskedForAsksWhereItWent`,
`LinkHandTest`(2), `LocalPlaybackTest.aSeekWhileOpeningIsMadeOnceReady`, `OutputsTest.noOtherDevicesIsNotSaidUnderMySirens`,
`PlayReasonsTest.ownPlayerRefusal`. `Link` 자체(앱 전체가 필요)는 단위 테스트 없음.
[실기기] (세 대, 모두 같은 Wi-Fi·같은 Spotify 계정, Siren 링크 켬) 1. S20 재생 → 탭으로 넘김: 탭에서 같은 위치부터, S20 조용, S20 표시는 탭.
2. S20에서 다시 폴드로: 폴드에서 같은 위치부터, 탭 조용, 토스트 없음. 3. S20에서 "이 휴대폰": S20에서 같은 위치부터. 4. 각 단계에서 넘기기에 끼지
않은 기기의 표시가 몇 초 안에 새 기기로. 5. 유튜브 곡도 1~2를 해서 위치 유지. 6. 출력 창에 "다른 기기가 없어요"가 Siren 기기 아래에 안 보임.
안 되면 그 기기에서 바로 자가진단.

### 2.10.4 폰 가로 플레이어의 가사 미리보기 글자 크기 (12-14)

- 사용자 (폰 가로 플레이어 사진) "요건 글자 너무 작네ㅡ 이것도 조절기능?", 제안(기본은 다른 미리보기와 같게 + 설정 항목)에 "ㅇㅇ".
- 원인: 플레이어 카드 위 가사 미리보기(`LyricPill`)가 세로 화면 가사 블록의 줄 크기(약 21sp)를 빌려 쓰고, 칸 높이가 `MINI_PILL_H`로 낮아 `Fitted`가 글자를 더 줄였다.
- 수정: 설정 > 가사 크기에 '가로 화면 미리보기'(`LyricsPrefs.Size.SIDE_PREVIEW`, 기본 26sp = 커버 화면 미리보기와 같음). 칸은 카드 위에서 상태바 아래(top + 4dp)까지 (`PlayerLayout` `pillT`). 글자가 칸보다 크면 전처럼 아래 맞춤으로 줄여 넣는다.
- 테스트: LayoutTest.phoneOnItsSideRestsOnTheFullCardWithThePill(칸이 상태바 아래까지), LyricsSizeTest(기본값 26, 설정 반영). 동작 검사(behaviour)는 이 클라우드 환경에서 네이티브 그래픽 충돌(FloatBuffer)로 끝까지 못 돌아 CI에 맡김.
- 2.10.3(Connect 스레드 2fxw6r @34b2ed3e, CI 49274887706 green)을 병합한 위에 빌드.
- [실기기] 폰 가로 플레이어에서 미리보기 글자 크기, 설정에서 바꿨을 때 반영, 긴 줄이 칸 안에 맞는지.

### 2.10.5 (Connect 부분) 넘길 때 0초로 돌아감 + 토스트, 두 기기 동시 재생, 리모컨으로 넘긴 곡이 안 옮겨감 (12-14, 브랜치 `claude/project-thread-2fxw6r`, lrksn9 ac7b8f66 위)

사용자 23:16 KST(2.10.4, S20 "이 휴대폰"): "이 휴대폰 재생기 오류: 재생기가 그 명령을 받지 않았어요…" 토스트와 함께 곡이 0:00으로; "가끔 하나는
유튜브 폴백되면서 둘이 동시에 뜸"; "s20에서 s10 재생중인걸 리모컨으로 넘길 때, 폴드6는 안넘어감". 근거: 자가진단 3종 23:19(selftest-reports
bc0bfb5 S20, 11570c9 탭, 619c1da 폴드). 재생 중이던 것은 공용 플레이리스트 "괴꽃"(Spotify 곡 + YouTube Music 곡)이라 넘김은 Spotify
넘기기(2.10.3)가 아니라 곡 목록 보내기(`sendOver`) 길로 갔다.
- 원인 1 (0초 + 토스트): 받은 기기는 공용 플리를 0초부터 틀고, 재생기가 "playing 0.0s"를 처음 말하자마자(아직 불러오는 중) 위치로 seek.
  재생기는 이 seek를 거절("The operation is not allowed" → 토스트)하고 곡은 0초부터 감(S20 seek(8253) 뒤 1.1s, 탭 seek(5673) 뒤 1.2s,
  폴드 seek(4991) 뒤 1.2s. 2초 뒤 보낸 탭의 seek(145840)는 먹힘).
- 원인 2 (동시 재생, 안 옮겨감): 넘겨 준 기기의 공용 플리 대기열이 그대로 켜져 있어, Spotify가 계정 재생을 새 기기로 옮기며 이 기기 재생기를
  멈춘 것(0에서 멈춤)을 곡의 끝으로 읽고 다음 곡을 틀었다. 다음 곡이 YouTube Music이면 두 기기가 같이 울리고(탭·S20·폴드 셋 다
  LEr8Z1tCSmk 시작, 탭·S20이 RhN3PZCgjiY를 같이 시작), Spotify 곡이면 새 기기에서 재생을 도로 가져와 "안 넘어감".
- 수정: 공용 플리의 첫 Spotify 곡은 재생 요청 자체에 위치(`position_ms`)를 실어 시작(`MixedQueue.play(…, startMs)`, `Link.startResolved`),
  seek 없음. 넘긴 곡이 이 기기에서 재생 중인지는 재생기가 위치가 실제로 흘렀다고 말한 뒤로 판단(`SpotifyPlayback.playsHere`의 `movedAt`).
  거절된 seek(3초 안)는 1초 뒤 한 번 다시 보내고 토스트 없음(`retryRefusedSeek`). 넘겨 준 기기는 "pause"/"back"을 받거나 새 기기의 첫
  상태를 받으면 소리를 멈추고 공용 플리 대기열과 폴백 대신 곡 목록을 내려놓음(`Link.letGo`). 공용 플리의 Spotify 곡이 0에서 멈춘 것은
  시계로 곡 끝 8초 안까지 들었을 때만 끝(`MixedQueue.END_SLACK_MS`); 곡 중간이면 다른 기기가 가져간 것.
- 테스트: SpotifyPlaybackTest.aSongStillLoadingIsNotPlayingYetAndARefusedSeekGoesAgainOnce, MixedQueueTest.aPauseAtZeroMidSongIsAnotherDeviceTakingItNotTheEnd,
  aHandedOverSpotifySongStartsAtItsPlace, LinkRemoteTest.aSharedPlaylistHandedAwayIsPutAwayHere. MixedQueueTest.spotifyThenAFileThenSpotifyHandOverAtEachEnd는
  "0에서 멈춤 = 끝" 앞에 곡이 끝까지 흐른 시간(190초)을 넣음(규칙 변경에 맞춘 것, 검사 내용은 같음).
- [실기기] 공용 플리를 S20→탭, 탭을 리모컨(S20)으로 폴드에 넘기기, 이 휴대폰으로 돌려받기: 매번 이어서 재생(0초로 안 감), 토스트 없음,
  넘겨 준 기기에서 다음 곡이 따로 시작하지 않음, YouTube Music 곡일 때도 한 기기만 울림.

### 2.10.5 Sing 켰을 때 번역·발음 추종, 공용 플리 재생 중 표시와 머리 (12-14)

- 사용자 21:04 KST "sing 켰을때 번역이랑 새트로 단어추종됨", "번역이랑 발음줄을 하나로 봐서 추종함"(가사 페이지 사진: 번역줄이 다 밝아진 뒤 발음줄 첫 글자부터 밝아짐).
  원인: `LyricsTimeline.shown`이 번역과 발음을 줄바꿈으로 이어 한 캡션으로 만들고, 라이브러리(`vendor/lyrics-ui` `drawCaptionLit`)가 그 캡션 전체 글자 수에 진행 비율을 곱해 밝혔다.
  수정: 캡션의 각 문단(번역, 발음)이 같은 비율로 따로 밝아짐(`captionLitAt`). 테스트 CaptionLitTest.translationAndPronunciationFollowEachOnTheirOwn(수치 + 그림).
- 사용자 22:19 KST "공용 플리에 재생중 표기 없음, 커버 보여주는 UI가 구버전"(폴드 울트라 스플릿, 2.10.4).
  1. 재생 중 표시: 공용 플리 곡 줄(`SharedRow`)은 `LocalNowPlaying`을 아예 읽지 않았다. 다른 목록(`TrackRow`)과 같은 표시(커버 위 어둡게 + 막대 네 개, 제목 강조색). 테스트 SharedCopyPageTest.theSongPlayingWearsThePlayingMark.
  2. 머리: 앨범 페이지(b83)만 새 모양이었고 공용 플리는 예전 가운데 커버 그대로. 앨범 페이지 모양으로(페이지가 커버 색, 커버가 위에 꽉, 넓으면 왼쪽, 둥근 뒤로·⋮, 셔플·재생). 앨범 페이지의 틀을 `CoverPageFrame`으로 빼서 둘이 같이 씀(스플릿 이동 중 형태 바뀜 포함). 곡 줄은 공용 플리 것 그대로(출처 배지). 해석 확인 카드를 올려 둠(추천안으로 미리 반영); 사용자가 다른 부분을 뜻했으면 되돌림.
- Connect 2.10.5(2fxw6r @55e64161, CI 49309919258 green) 병합.
- [실기기] Sing 켜고 번역·발음 줄이 같이 차오르는지; 공용 플리에서 재생 중 곡 표시; 공용 플리 머리 모양(폰, 폴드 울트라 스플릿 열고 닫기, 태블릿).

### 2.11.0 (Connect 부분) 내 Siren 넘기기를 Prism 방식으로 다시, 리모컨은 재생기 없는 화면 (12-15, 브랜치 `claude/project-thread-2fxw6r`, lrksn9 83bf8a79 위)

사용자 02:35 KST 12-15(2.10.5): "넘기기 그냥 개좆강네… 이건 프리즘꺼 넘기기 좀 봐야할거같은데", "리모컨이 존재하는한 답이 없나? 안 쓰는 기기
리모컨으로 쓰고 싶을 뿐인데", 제안(넘기기 = Prism 방식, 리모컨 = 재생기 없는 화면)에 "ㅇ". 자가진단 앱은 지움(보고서 없음).
- 참고: Prism 최신(upstream 5874c74) `Player.java` Override. 곡·대기열·위치·재생 여부를 한 번에 보내고, 받은 기기가 곧바로 답하면 보낸
  기기는 그때 자기 소리만 멈추고 비운다(`finishOverrideSenderIdle`). 받은 기기는 자기 앱 안 재생기에 위치를 실은 재생, 재생기가 없으면
  기기 없이 보내지 않음(`overrideStartGuardUntil`). 같은 넘기기는 한 번만(nonce). Prism에는 리모컨이 없다.
- 바뀐 것:
  - 넘기기는 출처 상관없이 한 길: `take`에 넘기기 id(`hid`)와 `watch`. 받은 기기는 무엇보다 먼저 `got`으로 답하고(같은 id는 한 번만 재생),
    보낸 기기는 `got`을 받아야 멈추고 비운다(`Link.emptyHere`: 자기 재생기만 멈춤, 공용 플리 대기열·폴백 목록 내려놓음). 5초 안에 답이
    없으면 아무것도 안 바뀌고 "넘기지 못했어요". 2.10.3의 Siren끼리 Spotify Connect 넘기기(`handSpotify`, `LinkHand.bySpotify`)와 그 테스트는
    삭제(사용자 결정으로 길을 하나로). PC 등 다른 Connect 기기로의 넘기기는 그대로.
  - 받은 기기의 "여기서만" 재생: 앱 안 재생기가 없으면 실패로 끝내고 기기 지정 없는 재생을 보내지 않음(`SpotifyPlayback.startHere(only)`).
  - 리모컨: 시작할 때 자기 재생을 전부 비우고(`Remote.begin` → `emptyHere`), 폴백 감시도 쉼. 리모컨에서 다른 Siren을 고르면 재생 중인
    기기에 `hand`(to)를 보내고, 그 기기가 넘기기를 끝내면 `hand`(done)로 알려 리모컨이 새 기기를 따라감(`Remote.moveTo`/`followed`).
    "이 휴대폰"(돌려받기)은 `back` → 재생 중인 기기가 같은 넘기기로 보내고 답을 받으면 비움. 2.10.x의 "pause" 명령은 없어짐.
  - 자기 재생기 멈춤은 `SpotifyPlayback.pauseOwn`(SDK pause만, Web API 없음), 그 뒤 4초 동안 재생기 오류 토스트 없음.
- 호환: 2.10.x와 섞이면 `got`이 오지 않아 넘기기가 5초 뒤 실패로 끝난다(모든 기기를 같은 빌드로).
- 테스트: LinkHandOverTest(답 받기 전엔 안 멈춤·받으면 비우고 리모컨, 답 없으면 그대로, 같은 넘기기 두 번 → 답 두 번, 리모컨이 재생 중인
  기기에 넘기기를 시키고 따라감, back), LinkHubTest.aHandOverItsAnswerAndARemotesAskArrive. LinkRemoteTest의 2.10.5 "pause/back이 대기열을
  내려놓음" 검사는 LinkHandOverTest의 back 검사로 옮김("pause" 명령이 없어짐).
- [실기기] 공용 플리·Spotify·YouTube Music 각각: S20→탭 넘기기(이어서, 한 기기만 소리), S20을 탭의 리모컨으로 두고 폴드로 넘기기(리모컨이
  폴드를 따라감), 리모컨에서 "이 휴대폰"으로 가져오기, 안 쓰는 기기를 재생 중인 기기에 붙여 리모컨으로 쓰기.

### 2.11.1 (Connect 부분) 넘겨받은 곡을 "시작에서 멈춤"으로 잘못 보고 폴백하던 것 (12-15, 브랜치 `claude/project-thread-2fxw6r`, lrksn9 487f04fa 위)

사용자 12-15 09:28 KST (2.11.0): "strobo의 괴꽃을 넘겨줄때 풀백 넘어가려던거 외에는 잘 되는듯". 자가진단 3종(S20 63f5096, 탭 45e59c2,
폴드 ee5f539) 중 탭 기록: 공용 플리 괴꽃의 strobo판 怪獣の花唄(1pCc…)를 받아 재생했고 Spotify 응답도 1.4 s, 11.8 s로 흘러갔는데, 앱 안
재생기 페이지의 보고가 "playing 0.8s", "playing 0.1s"에서 끊겼습니다(이 SDK는 상태가 바뀔 때만 보고). `ListFallback`은 재생기가
1초 넘게 들려준 적 없는 곡이 8초 "재생 중"이면 여기서 못 트는 곡으로 보므로 "#0 stuck at its start 8 s while playing" → 유튜브 대신
재생으로 넘어갔고, 그 곡은 "여기서 못 트는 곡"으로 남아 다음에도 폴백으로 갔습니다.

수정: 1초를 못 넘긴 곡이 3초째부터 8초 전까지 2초마다 재생기에 지금 상태를 묻습니다(`ListFallback.check` → `SpotifyPlayback.askState`
→ 페이지 `window.sirenAsk` = SDK `getCurrentState`, 답은 보통 상태처럼 들어와 `heardMs`를 채움). 정말 멈춘 곡은 그대로 8초에 폴백
(로그에 물어본 횟수). 테스트: `ListFallbackTest.aSongWhoseReportsStopInItsFirstSecondIsAskedWhereItIsAndPlaysOn`,
`aSongStillAtItsStartAfterThePlayerWasAskedStandsIn`; 기존 멈춤 테스트는 그대로.

- [실기기] 공용 플리 괴꽃에서 strobo판 怪獣の花唄을 다른 Siren으로 넘기기(받은 쪽이 Spotify로 이어서, "유튜브에서 찾는 중" 없음).
- [실기기] Spotify에서 정말 안 나오는 곡은 여전히 8초쯤에 유튜브로 대신 재생.

**2.11.1 더하기 (사용자 12-15 09:47–09:48 KST, 2.11.0)**

- "갑자기 소리 안나" + 토스트 "이 휴대폰 재생기 오류: Cannot perform operation; no list was loaded." (Eyes Closed, 이 휴대폰, 화면은 재생 중):
  앱 안 재생기가 듣던 곡을 잃어버린 것(와이파이를 벗어나 연결이 다시 맺어질 때 등). 이제 그 오류(`PlayReasons.Kind.LOST_LIST`)가 오고
  화면이 이 휴대폰에서 Spotify 곡을 재생 중이면, 같은 곡을 그 재생기에서 막대 위치부터 다시 틉니다(플리·앨범이면 그 안에서;
  `SpotifyPlayback.relist`, 20초에 한 번). 토스트 없이 연결 기록에만 남깁니다. 다시 실패하면 "재생기가 듣던 곡을 놓쳤어요" 안내.
  테스트 `SpotifyPlaybackTest.aSongThePlayerLostIsPlayedOnItAgainFromWhereItWas`. 이 오류가 정확히 어떤 순간에 나는지(네트워크 전환
  자체인지, 그 뒤 명령인지)는 기록이 없어 추정입니다.
- "와이파이 없는데 저새끼가 왜 떠" (폴드, 모바일 데이터, 출력 목록에 "Siren Next (승원의 S20+)"): 링크에 안 잡힌 다른 Siren의 Spotify
  Connect 기기가 Connect 줄로 나왔습니다. Siren끼리는 링크로만 넘기므로(2.11.0) 다른 Siren의 Connect 기기는 지금 그곳에서 재생 중일
  때만 보입니다(`Outputs.sirenDevice`). 테스트 `OutputsTest.anotherSirensConnectDeviceIsNotListedOutOfTheLinksReach`.
- [실기기] 재생 중 와이파이를 끄거나 벗어나기 → 잠깐 끊겨도 같은 곡이 같은 자리에서 다시 나옴, 오류 토스트 없음.
- [실기기] 와이파이 없이 출력 목록: 다른 Siren 줄이 없음.
- "이 휴대폰 재생기 오류: Authentication failed" 토스트가 홈 화면·다른 앱 위에 계속 뜸 (사용자 12-15 10:14 KST, Spotify 앱으로 재생 중,
  Siren은 뒤에서 재생 안 함): 앱 안 재생기의 로그인 오류도 여기서 재생 중이 아닐 때는 연결 기록에만 남깁니다
  (`PlayReasons.quietPlayerError`). 그리고 네트워크 콜백이 같은 네트워크의 세부 정보 변화(속도 추정 등, 수시로 옴)마다 재연결하면서
  로그인 재시도 횟수를 0으로 돌려, 토큰이 안 먹는 동안 오류가 끝없이 반복될 수 있었습니다. 이제 네트워크가 바뀌거나 인터넷 확인이
  새로 될 때만 재연결합니다. 로그인 자체가 왜 실패했는지(토큰)는 기록이 없어 못 짚었습니다.
- [실기기] Spotify 앱으로 재생하는 동안 Siren을 뒤에 둬도 "Authentication failed" 토스트 없음.

### 2.11.1 홈 최근 재생: 공용 플리 다시 들어감, 모두 보기 (12-15)

- 사용자 09:39 KST "메인 홈에 통합 플리 안나오는거 아직도 그러네": 원인은 `BrowseModel.placeKept`가 공용 플리(`upl:`)를 기록 대상에서 뺀 것(0.20.0 `RecentSeen`은 넣었음, Next로 옮기며 빠짐). 이제 틀면 최근 재생에 들어가고(이름·커버는 지금 것, 지운 플리는 빠짐, `sharedPlace`), 누르면 공용 플리 화면(`Route.Shared`). 테스트 RecentLocalTest.aSharedPlaylistPlayedIsARecentTile.
- 사용자 09:40 "최근재생 8개도 꽤 적은거 같은데 모두 보기 창 넣어서", "이건 시안 보여줘" → 시안(/mnt/project-files/mockups/home-recent-show-all.jpg, 실제 렌더) 카드에 "이대로". 홈 "최근 재생 ›"(`MoreTitle`에 번호), 누르면 같은 타일로 최대 30개(`Route.Recent`, `RecentAllPage`, `RECENT_ALL`), 앱이 본 곳 보관 16 → 30(`SEEN_KEEP`). 페이지는 열 때 읽음(홈은 8개 그대로라 API 호출 늘지 않음). 테스트 RecentAllPageTest(따로 도는 묶음).
- Connect 2.11.1(2fxw6r @802ddd4e, CI 49437083694 green) 병합.
- [실기기] 공용 플리 틀고 홈 최근 재생 첫 칸, 눌러서 공용 플리 화면; "최근 재생 ›" 페이지 개수·누르기; 폴드 울트라 스플릿에서 페이지 타일 열 수.

### 2.11.2 까만 커버의 배경이 분홍·보라로 나오던 것 (12-15)

- 사용자 11:13 KST (폰 가로, Spider-Verse 사운드트랙: 검은 바탕에 빨간 테두리·연보라 눈) "블러 색 확인좀. 내 생각엔 까만톤이 되어야 하는데...": 배경이 분홍·보라.
- 원인(실제 커버 크롭으로 확인): ① 가로 배경의 블러는 커버 가운데 띠를 화면 모양으로 잘라 흐리게 하므로 이 커버에선 눈 부분이 거의 전부; ② 그 위 빛 세 개(`GlowGradientGenerator`)는 커버 색을 밝기 0.86까지 끌어올려 62/54/40 % 세기로 깔고, 색 고르기(`AlbumColorExtractor`)는 어두운 픽셀(밝기 0.10 미만)을 "색 없음"으로 빼서 커버의 74 %인 검정이 아니라 빨강·연보라에서 골랐음. 
- 수정: 커버에서 거의 검은 픽셀(밝기 0.16 미만) 비율 `ExtractedColors.dark`를 재고, 40 %부터 75 %까지 빛 세기와 밝기를 줄임(`GlowGradientGenerator.lit`, 75 % 이상은 12 %), 블러도 같은 만큼 커버 전체 톤의 어두운 색(`AlbumBlurGenerator.deep`, 밝기 0.08 이하) 쪽으로 섞음(`toward`). 검은 부분이 40 % 미만인 커버는 전과 같음. 전후 그림(실제 커버, 폰 가로): /mnt/project-files/mockups/dark-cover-blur-before-after.jpg (오른쪽 반 평균 157,119,157 → 57,43,54). 테스트 `DarkCoverTest`(검은 커버는 어둡게, 색 있는 커버는 빛 그대로).
- 플래토 빛(코너 4색, `CoverPalette`)은 손대지 않음. 이 스크린샷의 밝은 플래토는 밝은 테마의 면.
- [실기기] 같은 커버 가로·세로에서 배경이 검은 톤인지, 평소 색 있는 커버 배경이 그대로인지.

### 2.11.3 두 줄 번역이 동시에 칠해지던 것, 홈에서 연 믹스의 커버 (12-15)

- 사용자 14:10 KST 녹화(LOST IN PARADISE, 가사 페이지) "번역이 두줄인걸 왜 동시에 싱크 따라가고": 프레임에서 번역 첫 줄 "것보"까지, 둘째 줄 "틀렸"까지 같은 비율로 동시에 칠해짐. 원인(2.10.5 내 변경): 라이브러리가 긴 캡션을 두 줄로 맞추려고 줄바꿈 문자를 넣는데(`wrapTextWithBalancedLineBreaks`), `captionLitAt`이 모든 줄바꿈을 번역/발음 경계로 봤음. 수정: 앱이 발음 앞에만 표시 `CAPTION_PART`(U+200B)를 넣고(`LyricsTimeline.Shown.pronFrom`, `LyricsAcc.caption`), 그 표시로만 나눔. 두 줄 번역은 첫 줄 → 둘째 줄, 번역과 발음은 여전히 각자. 테스트 CaptionLitTest.aTranslationOnTwoRowsFillsItsFirstRowThenItsSecond(그린 픽셀로 확인).
- 사용자 14:11 "웹 플리를 가져오나 커버 실종" (홈 최근 재생의 J-Pop Mix: King Gnu 앨범 커버, 영어 이름, 설명 줄 없음; 검색에서 연 "J-Pop 믹스"는 정상): 원인은 웹 플레이어가 아니라 홈 최근 재생 기록. 재생 중인 곳이 플리인데 플레이어가 그림을 안 주면 재생 중 곡의 커버를 그 플리 그림으로 저장했고(`BrowseModel.onState`), 저장된 이름·그림이 있으면 Spotify에 묻지 않았음. 수정: 앨범일 때만 곡 커버를 쓰고, 플리 타일은 늘 Spotify의 이름·그림(내 플리 목록, 없으면 `/playlists/{id}`, 캐시됨), 실패할 때만 저장된 것. 테스트 BrowseDataTest.aPlaylistTileIsSpotifysNotThePlayingSongsCover.
- [실기기] Sing 끄고/켜고 두 줄 번역이 첫 줄부터 차례로 칠해지는지; 홈 최근 재생의 J-Pop Mix 커버·이름·설명.

### 3.0.0 정식 배포 (12-17)

사용자 12-17 09:45 KST "일단 이걸로 정식 3.0 올려": 테스트 빌드 2.11.3 b138(`lrksn9` @0933962)을 그대로 정식 3.0.0으로. 앱 코드 변경 없음,
`next/VERSION` 3.0.0과 릴리스 노트 `docs/release-notes/next-v3.0.0.md`(2.8.7 이후 2.9.0–2.11.3 정리)만 더함. 브랜치
`claude/project-thread-3myx1z`(0933962 위)에서 next-release 시험 실행 뒤, 사용자가 next-v3.0.0 릴리스를 Publish.

### 3.0.1 가사 가져오기: 영상 OCR · 나무위키 (12-19, 묶음 A·B·D)

사용자 12-19 12:47–12:50 KST "OCR이 이상하게 가져오는 경우 있음", "나무위키 가사있는데 못가져올때 있음", "back shot이 OCR에서도, 나무위키도 오류남".
분석(Fable)은 `/mnt/project-files/lyrics-fetch/3.0.0-lyrics-fetch-analysis.md`(O1–O11, N1–N9, P1–P7). 이 묶음은 A·B·D이고, C(출처 고르는 순서, P1–P7·N2·N8)는 사용자 카드 답을 기다림.

- A (O1, N1, N3, N9): 영상 읽기의 유튜브 검색이 앱 기본 UA로 나가 m.youtube.com을 받고 0건이던 것 → 자막용과 같은 `YouTube.searchPage`(UA `SirenNext`).
  검색이 깨진 동안 쌓인 `cache/lyrics_ocr/*.miss`는 한 번 지움(`dropSearchMisses`, 표시 파일). 자가 진단 "lyric video reading"에 "YouTube search: a known song".
  나무위키는 싱크 가사가 있으면 가수 이름을 찾지 않고 가사 글자가 맞는지로 판단(`Namuwiki.find(accept=)`), 안 맞는 문서는 건너뛰고 다음 후보.
  싱크가 없으면 이름을 공백·기호 빼고 비교(`namesArtist`). 봇 확인·응답 없음·403/429/5xx·검색 무응답·예외는 3일 미스로 저장하지 않음(`FillWhy.failed`),
  "정말 없음"만 저장. 3.0.1 전에 쌓인 `namu:ko`·`namu:plain`·`web:ko` 미스는 앱 시작 때 한 번 지움(`Misses.dropBefore301`). 출처가 없음으로 끝난 이유를
  출처 시트(자세히 보기)와 자가 진단 "now playing: what was found"의 "sources for this song"에 남김.
- B (N4–N7): 가사 접기가 여러 개(TV ver./Full ver.)면 모두 읽고 싱크 줄을 가장 많이 덮는 것(`Match.options`). `[Intro]` 같은 구간 표시는 메타 줄,
  일본어 줄 아래 로마자 줄은 발음, 일본어 가사 속 번역 없는 영어 줄은 번역 배치 판단에서 세지 않음. 검색이 찾은 다른 이름 문서(앨범·"…/음악")는
  곡 이름의 구간이 있을 때만, 가사 글자로 판단. 싱크 없는 가사에도 1/4 규칙으로 나무위키 번역을 얹음.
- D (O2–O10, 기록): 한글 줄 판정에서 라틴·숫자 제외(한글 ≥ 가나+한자, 한글 2자 이상), 글자 최저 확률 0.5, 직전 프레임 재사용은 신뢰도 0.9 이상만·비교 그림 64×16·
  너비 6px 넘게 다르면 다시 읽기, 행별 투표(동률은 신뢰도), 붙은 두 줄을 검출 지도의 가로 골로 나눔, 480p 이상은 검출 지도 960,
  고정 글자는 같은 자리(±6px)·80% 닮음까지, 채택은 노래 줄 50% 이상·시작 차 중앙값 0.4초 이하, 발음 줄이 있는 영상은 발음이 맞는지로 밀림 확인,
  한자 줄은 영상의 행 순서로 발음/번역, 영상 고르기는 제목·채널에 한글이나 한글 가사 표시가 있을 때만(`lyrics` 단독 제외)·`ver.`/`version`/`歌詞付`/`covered` 제외.
  기록(자가 진단 recent readings)에 이유별로 버린 상자 수, 앞 5줄과 신뢰도, 채택한 시간차·맞은 줄 수.
- 하지 않은 것: O4의 "새 줄 0.5초 뒤 한 번 더 읽기"와 O8의 "먼저 5장 읽어 보기"(프레임 읽는 흐름을 바꿔야 함), O11 색 읽기(분석 문서도 후순위).
- 테스트: `LyricsFetchTest`(A·B), `VideoOcrQualityTest`(D). 기존 테스트 변경 없음.
- [실기기] back shot: 출처 시트에 나무위키, 끝 줄까지 번역; Aa > 가사 직접 연결 > "영상 속 한글 번역 읽기"가 영상을 찾고 "your back shot" 줄에 번역,
  줄 밀림 없음; 자가 진단의 검색 결과 수·나무위키 이유 줄; 전에 OCR이 이상했던 다른 곡 하나.

### 3.0.1 가사 가져오기: 웹 출처 고르는 순서 (12-19, 묶음 C)

사용자 카드 12-19 13:59 KST "yure·나무위키 먼저": 나무위키를 웹 묶음에 넣어 페이지들과 같이 판단하고, 거의 같으면 yure.me = 나무위키 → 티스토리 →
네이버 블로그 → 기타. 12-12 b84 순서(웹 먼저, 나무위키 다음)를 대신함.

- P1·N2: 웹 차례(`WebTop`)가 나무위키 문서도 같이 읽음. 싱크 줄을 가장 많이 덮는 답, 5%p 안이면 위 순서, 같은 순서면 검색 순. 60%를 덮는 페이지가 있어도
  나무위키가 더 많이 덮으면 나무위키. 95% 이상 덮는 페이지에서 읽기를 끝내되, 그 페이지가 yure.me가 아니면 같이 출발한 나무위키 답(최대 15초)을 보고 고름.
  설정 > 가사의 나무위키 줄은 그대로 켜고 끄기·위치에 쓰이고(웹 줄들과 나무위키 중 앞선 자리에서 한 차례), 웹 줄이 모두 꺼지면 나무위키만 따로 물음.
  웹 차례가 나무위키를 쓰면 출처 시트·자가 진단 단계 이름은 "나무위키"(`namu.wiki` 표시, 결과 `page`에 문서 주소).
- P2·N8: 검색은 한 번(`가수 제목 가사 번역`, 로마자 가수는 한글 읽기로 한 번 더). namu.wiki 주소는 나무위키 후보로(`Namuwiki.find(searched=)`), 나머지는
  페이지 후보. 그 목록에 나무위키가 없을 때만 `site:namu.wiki` 검색. (YouTube 주소를 자막·OCR에 넘기는 것은 하지 않음.)
- P3: 구글 목록에 읽을 페이지가 3개 미만이면 네이버(또는 다음) 블로그 결과를 뒤에 합침. P4: 네이버 블로그 검색은 PC UA(모바일 페이지로 넘어가지 않게).
- P6: 싱크 가사가 없을 때 페이지는 제목(`<title>`/첫 제목)에 곡 제목, 가수 이름(공백 뺀 비교), 12쌍 이상, 원문 절반 이상 6글자 이상일 때만(`WebTop.plainFits`).
- P7: 나무위키 이름 후보는 검색과 동시에 출발(공용 스레드 풀 "lyrics-pool").
- 테스트: `LyricsPoolTest` 7개. 전체 단위 테스트 1457개 통과(네트워크 18개 건너뜀), behaviour는 CI.

### 3.0.1 유튜브 자막 가사 (12-19, 브랜치 `claude/project-thread-cqy9ts`, adf1d5 @5d7a0b1 위)

사용자 12-17 10:44 KST "유튜브 자막을 못가져오던데 그거 고쳐달라고 안했네", "OCR말고 자막말하는거야 알지? 그건 싱크도 될걸".

- 원인 1 (자막이 비어서 옴): `YouTube.tracks`는 영상 페이지(`/watch`)의 `captionTracks` 주소를 읽었는데, YouTube가 이 주소에 자기 플레이어가 만든
  토큰(pot)을 요구하게 바뀌어 토큰 없이 받으면 HTTP 200에 0바이트가 옴(공개 보고: youtube-transcript-api #592, yt-dlp #13075). 모든 영상이 "자막 없음"이 되고
  3일 미스로 저장됨. 클라우드에서는 `/watch`가 봇 확인으로 막혀 이 경로를 직접 재현하지 못했고, 기기 확인은 아래 자가 진단 줄로 함.
- 고침: 자막 목록을 재생과 같은 플레이어 API 요청(`YtmStream.details`: 로그아웃, 익명 방문자 ID, ANDROID_VR → IOS 순서, 주소·`streamingData`는 넘기지 않음)에서
  받음. 이 주소는 토큰 없이 그대로 옴(12-19 클라우드 확인: 米津玄師 Lemon `SX_ViT4Ra7k` 자막 5개, 한국어 43줄). 플레이어 API가 답이 없을 때만 예전처럼 페이지.
  CLAUDE.md의 재생 요청 예외(방문자 ID·예비 클라이언트)와 같은 요청을 자막 목록에도 쓰는 것이며 계정·쿠키는 쓰지 않음.
- 원인 2 (형식): 플레이어 API의 주소는 `fmt=srv3`을 이미 달고 있어 뒤에 `&fmt=json3`을 붙여도 srv3이 오고, 앱은 srv3(`<p t= d=>`)을 읽지 못했음.
  → 주소의 `fmt`를 json3으로 바꿔 요청(`withFormat`), srv3도 읽음. 예전 XML(`<text start= dur=>`)은 `dur`를 한 번도 읽지 못하던 정규식도 고침.
- 원인 3 (한국어 자막만 있는 영상): Lemon 공식 영상은 자막이 en·zh·ko뿐이고 일본어가 없음. 한국어 줄을 가사에 붙이는 방법이 "원어 자막 글자가 가사와 같은지"뿐이라
  붙지 않았음. → 글자로 안 맞으면 한국어 자막을 시간으로 얹음(`YouTube.byTime`): 영상이 곡보다 늦게 시작하는 만큼(-15초~+90초)을 자막 시작 시각들에서 찾고,
  자막의 60 % 이상이 가사 줄 시작(±0.5초)과 맞을 때만. 12-19 실제 확인: 벅스 싱크 가사 45줄 + Lemon 한국어 자막 43줄 → 번역이 붙은 줄 87 %, 줄 밀림 없음.
  자막 한 줄이 가사 두 줄을 덮으면 첫 줄에만 붙음.
- 미스: 목록에는 있는데 비어 온 자막, 답 없는 검색은 미스로 저장하지 않음(`FillWhy.failed`). 3.0.1 전의 `youtube:ko`·`youtube:plain` 미스는 `dropBefore301`에서 함께 지움.
- 자가 진단 "lyric video reading"에 "YouTube captions: a known video": 플레이어 API 쪽과 페이지 쪽의 자막 수·한국어 줄 수, 어떤 클라이언트가 답했는지.
- 테스트: `YouTubeCaptionsTest` 11개(새 파일), `YtmStreamTest.thePlayerAnswerBesideItsAudio`. 기존 테스트 변경 없음.
  이 세션은 InnerTubeX를 받을 수 없어(다른 저장소 접근 거부) Gradle 전체 스위트를 돌리지 못함. 바뀐 클래스와 새 테스트는 kotlinc 2.4.21 + JUnit으로 따로 컴파일해 통과,
  `SirenApp.kt`·`SelfTest.kt`의 호출 3줄은 컴파일하지 못함 → 3.0.1 빌드 CI에서 확인.
- 하지 않은 것(제안): 가사가 하나도 없을 때 자막 언어 고르기(영어 곡에 일본어 번역 자막이 먼저 잡힐 수 있음), 검색에서 인증 배지 채널의 커버 영상 제외,
  플레이어 API가 모두 거절될 때 페이지 주소에 BotGuard 토큰 붙이기.
- [실기기] ① 자가 진단 "YouTube captions: a known video"가 PASS이고 player API 줄에 "Korean cues 43" 근처, watch page 줄은 0(served empty)인지.
  ② 米津玄師 Lemon(다른 출처 번역이 없을 때) 또는 공식 MV에 한국어 자막이 있는 곡: 출처 시트에 YouTube, 번역 줄이 밀리지 않는지.
  ③ Aa > 가사 직접 연결에 공식 MV 유튜브 링크: 자막이 싱크 가사로 들어오는지.

### 3.0.2 Compose 1.13 A·B·C (12-19, 브랜치 `claude/project-thread-t6se88`, adf1d5 @f0477b5 위)

계획 `docs/COMPOSE_113_PLAN.md`(zg4g15) 5절. 사용자 카드 12-19 17:48 KST "터치음 끄기", 17:49 KST "A·B·C 함께 다음 테스트 빌드". 도구 변경 없음(이미 Compose 1.13.1).

- A 터치음 끄기: `ui/Tap.kt`의 `QuietTaps` = `SoundEffectOnInteraction(enabled = false)`, `MainActivity`의 `setContent`가 `AppShell`을 한 번 감쌈.
  `clickable`·`combinedClickable`(`tap`, `pressable`)이 휴대폰 "터치 소리"를 내던 것이 없어짐. 앱의 다른 창(가사 브라우저·로그인 Dialog)은 Compose 클릭이 아님.
  테스트 `ui/QuietTapsTest` 2개: 감싸면 `tap`·`pressable` 두 번 눌러 소리 요청 0회, 안 감싸면 2회(테스트가 실패할 수 있음을 확인).
- C `derivedStateOf` → `computedStateOf`: 계획의 목록 그대로(AppShell 2, Detail 2, AlbumMotion, AlbumHead, Library, Frame 2, Artist, LyricsView 2, Plateau, Parts 2).
  Plateau(초 단위로 자른 재생 위치), Parts(레일 폭, 트랙 페이지 점)도 산술 몇 개라 바꿈. LyricsView의 `slot`은 줄 목록을 한 번 훑는 계산이지만 매 프레임 확인 때 한 번,
  다시 그리기(줄이 바뀔 때만) 때 두 번이라 차이 없음. `vendor/lyrics-ui`는 그대로. 남은 `derivedStateOf`는 앱 코드에 없음.
  계산 안에서 상태를 쓰는 곳 없음(쓰면 예외). 그리기·배치 단계의 읽기도 `SnapshotStateObserver`가 `IndirectState`로 같은 조건부 무효화를 함(1.13.1 소스 확인).
- B 목록 미리 그리기: `browse/Frame.kt`의 `PAGE_CACHE = LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = 0.5f)`를 페이지 `LazyColumn`의 `cacheWindow`로.
  1.13에서는 `rememberLazyListState(cacheWindow)`가 지원 중단이고 `LazyColumn` 인자가 맞는 자리. 레일은 기본값.
  클라우드(Robolectric, 에뮬레이터 없음: KVM 없음)에서는 성능 차이를 잴 수 없음: 버린 탐침 테스트에서 지나간 줄이 남는 것(13 → 20줄)은 확인했지만
  멈춘 상태의 앞쪽 미리 만들기는 Robolectric에서 돌지 않았고, 스크롤 프레임의 메인 스레드 시간은 기본값과 같았음(p50 1.6~2.1ms 둘 다).
  → **B의 득실은 [실기기] 프레임 기록으로 판단. 나아지지 않거나 페이지 여는 게 느려지면 B 커밋(`058b61b`)만 되돌림.**
- 문서: 위 "고정한 버전" 표를 실제 값(AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00)으로 맞춤(계획 4절).
- 클라우드 빌드 메모: jitpack.io가 막혀 InnerTubeX v0.7.0을 소스에서 `publishToMavenLocal -PGROUP=com.github.MetrolistGroup.innertubex -PPOM_ARTIFACT_ID=innertubex -PVERSION_NAME=v0.7.0 -x dokkaGeneratePublicationHtml`로 빌드.
  Gradle 테스트 실행이 결과 XML을 쓴 뒤에도 끝나지 않는 일이 있어 결과는 XML로 읽음.
- [실기기] ① 휴대폰 설정에서 "터치 소리"를 켜고 무음·진동이 아닌 상태로, 홈 카드·목록 줄·설정 항목·플레이어 버튼을 눌러 딸깍 소리가 하나도 없는지.
  ② 폴드 울트라 펼친 화면과 태블릿에서 홈과 긴 플레이리스트를 위아래로 빠르게 스크롤: 설정 > 디버그 > 프레임 기록을 3.0.1과 이 빌드에서 같은 동작으로 받아 느린 프레임 비율 비교,
  페이지를 열 때 늦어진 느낌이 없는지.

### 위젯 개선 계획: Music Widget 참고 (12-19, `claude/project-thread-pfnhky`, 기준 `adf1d5` @f0477b5)

사용자 12-19 17:48 KST Music Widget(`Uraaaaan/music-widget`) 릴리스 링크 + "위젯 참고". 계획만, 코드 없음: `docs/WIDGET_PLAN.md`.
그 앱은 재사용 라이선스가 없어 README·릴리스 노트의 동작과 크기만 참고(소스·APK는 보지 않음).

- 없는 것 중 권하는 것: A 2줄 모양(막대 + 지금 가사 한 줄, 간주 표시), B 2×2 작은 정사각 모양(최소 폭 낮춤), C 안정성·배터리
  (채우기 간격 1~5초, 화면 켜짐·절전 복귀 때 다시 맞춤, 버튼 방송 전경 플래그).
- 사용자 18:08 KST "참고 이미지", "색도 고려해", "모양도": G 색(바탕 5종, 투명도, 글자색 자동 대비), H 모양(틀·커버·버튼, 장식 모양은 빼고 줄인 가짓수),
  설정 > 화면 > 위젯 화면(미리보기, 홈 화면에 추가)을 권하는 범위에 넣음. 1차 빌드 C·A·B, 2차 빌드 설정 화면·G·H.
- 선택: D 커버 전체 모양, E 곡 바뀔 때 커버 페이드. 보류: 잠금 화면 위젯.
- 사용자 18:11 KST "아니 뭔지를 모른다고 글로 하면": 선택지를 그림 3장으로 그림(프로젝트 파일 `widget-plan/1_sizes.jpg`, `2_colors.jpg`, `3_shapes.jpg`; 레이아웃 값을 옮겨 그린 시안, 실기기 렌더 아님).
  틀 모양에서 알약은 뺌(막대 기본이 이미 알약에 가까움).
- **결정(사용자 카드 19:22 KST): "크기 + 색 + 모양 전부".** 1차 빌드 C·A·B, 2차 빌드 설정 화면·G·H. Opus 스레드가 구현.

### 3.1.0 위젯 1차: C 안정화, A 두 줄, B 2칸 폭 (12-19, 브랜치 `claude/project-thread-r0dmwu`, 3.0.2 t6se88 @430c8a7 위)

계획 `docs/WIDGET_PLAN.md` 7절 1~6. 사용자 카드 12-19 19:22 KST "크기 + 색 + 모양 전부". Music Widget의 코드는 보지 않음(README 동작만).

- C 안정화
  - 채우기 간격: 가장 넓은 위젯의 폭(px)과 곡 길이로 "한 픽셀 움직이는 시간"을 1~5초로(`CardLook.playedTickMs`), 새 픽셀이 없으면 보내지 않음(`playedPx`). 4분 곡·넓은 위젯은 전과 같이 1초.
  - 화면 켜짐(`ACTION_SCREEN_ON`)과 절전 모드 변경 때 모든 위젯을 플레이어에서 다시 그림(`NowPlayingWidget.RESYNC`). 화면이 꺼져 있을 때는 가사 줄 틱도 보내지 않음(채우기 틱은 전부터 그랬음).
  - 위젯 버튼 방송(재생·이전·다음·가사·대기열·대기열 줄)에 `FLAG_RECEIVER_FOREGROUND`(`NowPlayingWidget.button`).
- 모양 판정(`WidgetShape`): 세운 폭(최소 폭)과 세운 높이(최대 높이)로 BAR / LINE / SQUARE / MINI / CARD. 폭 200dp 미만은 2칸 폭(높이 110 이상 SQUARE, 미만 MINI),
  넓으면 높이 110 미만 BAR, 110~199 LINE, 200 이상 CARD. 계획의 "폭 약 180"을 200으로: One UI 휴대폰의 2칸이 190dp 가까이 될 수 있어서(실기기 값 미확인).
  위젯 목록: 4×1, 4×2(새 `NowPlayingCard42`), 4×3, 4×4, 2×2(새 `NowPlayingCard22`). 모든 항목 최소 크기 조절 폭 180 → 110dp. Android 15+ 목록 미리보기는 항목마다 그 모양으로.
  모양마다 레이아웃 하나(`CardLook.layout`), 채우기 단계도 그 레이아웃으로(`playedStep(shape)`).
- A 두 줄(`widget_now_playing_line.xml`, `CardLook.line`): 막대 줄(같은 id) + 아티스트 줄 끝 남은 시간 + 아래 지금 가사 한 줄.
  줄은 플레이트 위 미리보기와 같은 목록(`LyricsTimeline.shown(preview)`, 크레딧 줄 없음, 번역이 캡션)에서 `CardLook.lineAt`: 부르는 줄, 5초 넘는 간주(또는 늦게 시작하는 첫 줄 앞)는 점 세 개(지난 1/3마다 하나씩 흰색),
  줄 사이 짧은 틈은 방금 부른 줄, 첫 줄 전은 첫 줄. 싱크 없는 가사·가사 없음은 가사 칸 GONE으로 막대가 가운데(이 레이아웃엔 움직이는 틀이 없음).
  크기 `CardLook.lineFit`: 설정 "홈 화면 위젯" 가사 크기가 상한, 높이에서 막대 76dp를 뺀 자리에 맞춤, 번역은 둘 다 13dp 이상 들어갈 때만, 11dp도 안 되면 가사 칸 없음.
  가사 줄을 누르면 앱 가사 화면, 위 줄은 앱. 가사는 두 줄 위젯이 있을 때만 따라감(`linesPlaced`). 틱은 카드 가사 면과 같은 300ms 확인을 같이 쓰고 줄·점이 바뀔 때만 `lineStep`(텍스트·보이기만).
- B 2칸 폭: SQUARE(`widget_now_playing_square.xml`, `CardLook.square`) 커버가 위젯 전체(centerCrop), 아래쪽 어둡게, 제목·소스 마크·아티스트, ▶/⏸·⏭, 아래 가장자리 4dp 띠가 채우기(`bandInk`, 커버색 90%).
  MINI(`widget_now_playing_mini.xml`, `CardLook.mini`) 막대 바탕(흐린 커버·채우기) 위에 커버 + ▶/⏸ + ⏭.
- 규칙 지킴: 위젯마다 레이아웃 하나, 저장되는 RemoteViews엔 다시 해도 같은 것만(새 단계 모두 setText·보이기·진행값), 움직이는 틀이 있는 카드는 그대로.
  테스트 `WidgetLineTest`(줄 고르기, 크기 맞춤, 모양, 합친 RemoteViews에 "하는" 동작 없음, 4×2 항목 크기 바꾸기), `WidgetSmallTest`, `WidgetShapeTest`(폭 판정, 화면 켜짐·절전 재그리기, 목록 5개),
  `CardLookTest`(간격, 전경 방송). 바뀐 기대값 1개: `WidgetShapeTest.belowTheCardsSmallestHeight…` 199dp는 이제 LINE(110 미만이 BAR).
- [실기기]
  - [ ] 위젯 목록에 2×2, 4×1, 4×2, 4×3, 4×4가 보이고 놓으면 각각 정사각/막대/두 줄/카드/카드로 나옴
  - [ ] 크기를 바꾸면 모양이 따라 바뀜(폴드 울트라 커버 화면·안쪽 화면, 탭). 특히 4×1이 두 줄로, 2×2가 카드로 잘못 잡히지 않는지(One UI 칸 크기 기준값 확인)
  - [ ] 두 줄 모양의 가사 줄이 앱 플레이트 위 미리보기 줄과 같고, 번역이 함께 나오고, 간주에 점 세 개가 차례로 켜짐
  - [ ] 2×2에서 ▶/⏸·⏭가 손가락으로 누르기에 충분하고 아래 띠가 재생 위치를 보여 줌
  - [ ] 어떤 모양에서도 깜빡이거나 홈 페이지가 밀리지 않음
  - [ ] 화면을 10분 껐다 켠 뒤 채우기·남은 시간·가사 줄이 바로 맞음, 절전 모드를 켜고 꺼도 맞음
  - [ ] 앱을 최근 앱에서 지운 뒤 위젯 버튼(재생·다음·가사·대기열)이 듣는지

### 3.1.0 위젯 2차: 설정 화면, G 색, H 모양 (12-19, 같은 브랜치)

계획 7절 7~10. 1차와 묶어 테스트 빌드 하나로(코디네이터 12-19: 사용자가 3.0.2를 아직 안 써 봐서 따로 내지 않음).

- 설정 > 화면 > 홈 화면 위젯(`settings/WidgetSettings.kt`): 위에 크기 탭(2×2, 4×1, 4×2, 4×4)과 그 크기의 실제 위젯 그림(위젯 코드가 그린 RemoteViews를 `AppWidgetHostView`에 붙임, 마지막 곡을 멈춤 상태로, 4×2는 예시 가사 줄),
  "홈 화면에 추가"(`requestPinAppWidget`, 지원 안 하는 홈 화면이면 안내 문구), 색, 틀·커버·버튼 모양, 위젯 가사 크기(설정 > 가사에서 옮김). 모든 Siren 위젯 공통.
- G 색(`WidgetStyle`, `WidgetLook`): 바탕 어둡게(기본, 전과 같음) / 앨범 색(곡 색의 색상, 채도 ≤0.55, 밝기 0.22~0.40) / 밝게 / 휴대폰 색(시스템 accent2, 다크 모드 800·라이트 100) / 직접(RGB).
  불투명도 0~100%(바탕과 흐린 커버만, 글자·커버·버튼은 그대로), 흐린 커버 켜기/끄기. 글자·글리프는 흰색과 어두운 색 중 실제 바탕(색 + 흐린 커버 + 채우기)과 대비가 높은 쪽,
  4.5:1이 안 되면 바탕을 12%씩 어둡게/밝게(불투명도 50% 이상일 때). 밝은 바탕에서 채우기는 더 짙은 앨범색(`playedInk(tint, ink)`).
  바탕은 루트 드로어블의 틴트(`setBackgroundTintList`), 흐린 커버는 투명 위 커버 가운데만. 기본 스타일이면 예전 그림 그대로(`WidgetLook.DEFAULT`).
  투명도가 100% 미만일 때 대비 계산에 배경화면의 대표색(`WallpaperManager.getWallpaperColors`)을 씀. 계획의 "글자 그림자"는 RemoteViews로 못 줘서 빠짐.
- H 모양: 틀 = 기본(런처 모서리) / 스쿼클(28dp 둥근 모서리: Android 12에서 위젯은 둥근 사각까지만 잘림) / 각지게(6dp 안쪽, 모서리 0).
  틀은 루트 배경 드로어블을 바꾸고(`setBackgroundResource`) 루트가 그 윤곽으로 자름(clipToOutline): 흐린 커버와 채우기가 틀 밖으로 안 나감. 계획의 "비트맵 마스크" 대신 이 방식이라 채우기 틱에 비트맵을 보내지 않음.
  커버 = 둥근 사각(기본) / 스쿼클(초타원 n=4) / 원 / 레코드(검은 판, 홈, 커버가 지름 52% 라벨, 가운데 구멍; 돌지 않음). 2×2는 커버가 바탕이라 커버 모양은 안 씀.
  버튼 바탕 = 없음(기본) / 스쿼클·원, 재생 버튼만 또는 전부(글리프 색 18%, 글리프의 1.38배).
- 모든 그리기에서 틀·틴트·글자색·패딩을 매번 말함(기본도): 런처가 같은 레이아웃 위에 새 그림을 덮으므로, 되돌린 설정이 남지 않게. 전부 값 설정이라 깜빡임 규칙에 맞음.
- 테스트: `WidgetColourTest`(5종 바탕 × 커버 7 × 시스템 2 × 직접 6 × 흐린 커버 on/off 모두 4.5:1 이상, 기본 = 예전 값), `WidgetFrameTest`(커버 모양 픽셀, 버튼 바탕, 틀 바꿨다 되돌리기, 틀×커버 조합마다 합친 RemoteViews에 "하는" 동작 없음),
  `WidgetSettingsPageTest`(행동 테스트 JVM: 크기 탭 → 그림이 바뀜, 가사 크기 줄).
- [실기기]
  - [ ] 설정 > 화면 > 홈 화면 위젯 그림이 실제 홈 화면 위젯과 같아 보이고, "홈 화면에 추가"로 고른 크기가 놓임
  - [ ] 바탕 색 5종과 불투명도를 바꾸면 홈 화면 위젯이 바로 바뀌고 글자가 어떤 커버에서도 읽힘(밝게·앨범 색·휴대폰 색)
  - [ ] 불투명도 0~50%에서 밝은 배경화면 위 글자가 읽히는지
  - [ ] 틀·커버·버튼 모양을 바꿔도 채우기가 틀 밖으로 나가지 않고 깜빡이지 않음, 기본으로 되돌리면 예전 모습 그대로
  - [ ] 각지게 틀이 One UI에서 모서리가 잘리지 않음, 스쿼클 틀이 기본과 구별됨

### 내 움직이는 커버: 계획만 (12-19, 브랜치 `claude/project-thread-tmijkd`, adf1d5 @f0477b5 위)

사용자 12-19 18:15 KST "움직이는 커버-특정 규격 만족하면 셀프로 코스텀 가능하게?". 계획 `docs/CUSTOM_MOTION_PLAN.md`, 코드는 쓰지 않음.

- 내 영상은 Canvas·Apple 움직이는 커버와 같은 길(`Clip` → `ClipShow`)의 세 번째 출처. 새 그리기 코드 없음, 새 라이브러리 없음.
- 규격 제안: 정사각형(커버 자리) 또는 세로 9:16~3:4(Canvas 자리), MP4 H.264/HEVC SDR, 3~40초, 60 fps까지, 소리 뺀 뒤 24 MB까지.
- 붙이기: 곡 / 같은 곡의 다른 출처(이름 + 길이) / 앨범. 파일은 `files/my_motion`, 기록 `files/keep/my_motion.json`.
- 기기 사이 동기화는 Siren 링크에 파일 조각 전송을 새로 넣어야 함. 결정(사용자 카드 12-19 18:47 KST): 첫 빌드는 기기별, 동기화는 다음 빌드. 결정(카드 19:21 KST): 내 영상이 Canvas·Apple보다 먼저. 결정(카드 20:27 KST): 정사각형 영상을 붙인 곡은 플레이어의 커버·미러·배경을 영상 첫 장면으로. 코드 시작 승인(카드 22:02 KST "지금 시작"): 첫 빌드 = 계획 C1~C6(MP4 정사각형·세로), GIF·WebP(C8)와 동기화(C7)는 뒤에.

### 3.2.0 내 움직이는 커버 C1~C6 (12-19, 브랜치 `claude/project-thread-ucutdd`, 3.1.0 `r0dmwu` @71c99405 위 + 계획 `tmijkd`)

계획 `docs/CUSTOM_MOTION_PLAN.md` 8장 C1~C6. 사용자 카드 12-19 22:02 KST "지금 시작". C7(링크 동기화)·C8(GIF·WebP)은 없음.

- C1 `art/MyMotionGate.kt`(규격 줄마다 판정, 순수), `art/MyMotionStore.kt`(파일 `files/my_motion/<sha1 24자>.mp4`·`.jpg`, 기록 `files/keep/my_motion.json`, 키 `t:`/`n:`/`a:`, 주인 없는 파일 정리, `ClipProbe`로 코덱·크기·회전·길이·프레임 수·HDR 읽기). `ClipStrip.firstPicture`에 크기 인자(기본값 그대로).
- C2 `PlayerScreen`: `ClipOrder.shown`(내 것 > Canvas > Apple, 폰 가로는 커버 자리 것만). `TrackArtStore.artOf`: 정사각형 영상의 첫 장면(`files/covers/mm_<id>.jpg`, 1080px)이 플레이어 커버·미러·배경·하단 바 그림. `Art.plain`: 위젯은 곡 원래 커버. 알림·잠금화면은 `artUrl` 그대로라 원래 커버. 붙이거나 빼면 지금·다음 곡 그림을 다시 만듦.
  ⋮ "Canvas 잠시 끄기"는 내 영상도 멈춤. 설정의 Canvas·움직이는 커버 스위치는 내 영상을 끄지 않음(계획 4장).
- C3 ⋮ "내 움직이는 커버" 시트(`browse/MyMotionSheet.kt`): 이 곡에 / 이 앨범 전체에 넣기, 바꾸기, 빼기. 갤러리(사진 선택기 영상만)·파일(문서 선택기 `video/*`), 권한 없음. 확인 화면에 규칙 8줄(형식·모양·크기·길이·프레임·색·소리 뺀 용량·이 기기 재생)과 파일 값, 실제 모양으로 반복 미리 보기, 모두 ✓일 때만 "넣기". 1 GB 넘으면 거절 안내.
  behaviour CM0~CM5(폰 세로·가로, 폴드 울트라 안쪽 전체): 정사각형이 Canvas가 있어도 커버 상자 자리·크기, 세로는 영상 모양(Canvas 자리), 빼면 Canvas로 돌아오고 파일 없음.
- C4 앨범의 ⋮ 메뉴 "움직이는 커버 넣기"(앨범만, 정사각형만), 앨범 페이지는 내 정사각형 영상을 Apple 것보다 먼저.
- C5 설정 > 저장 공간 "내 움직이는 커버": 곡·앨범 이름, 모양·용량, ✕로 빼기, 합계. Canvas "보관한 영상" 지우기는 안 건드림(테스트).
- C6 자가 진단 `my motion:` 줄(영상·곡·앨범 수, 용량, 지금 곡의 것, 마지막 거절 이유. 파일·곡 이름 없음).
- 기본값으로 둔 것(묻지 않음): 40초·24 MB·1 GB 상한, 앨범 키는 첫 가수 + 괄호 뺀 앨범 이름(같은 앨범의 디럭스판도 같은 영상), 앨범 메뉴의 가수 이름은 항목의 가수(없으면 부제).
- 하지 않은 것(제안만): 내 기기 음악 앨범 페이지의 메뉴(플레이어 ⋮의 "이 앨범 전체에 넣기"로는 됨), 파일 하나를 여러 곡에 고르는 일괄 넣기.
- [실기기] (계획 9장)
  - [ ] 정사각형 영상을 곡에 넣기: 폰, 폴드 울트라 커버·분할·전체, 태블릿에서 커버 자리에 딱 맞고 미러가 같은 그림
  - [ ] 분할↔전체, 가사 열기, 접기·펴기, 곡 넘기기에서 영상과 미러가 한 덩어리로 움직이고 깜빡임 없음
  - [ ] 세로 영상: Canvas와 같은 자리, 주변 색이 영상 색. 폰 가로에서는 안 나오고 커버만
  - [ ] 앨범에 넣은 영상이 그 앨범 다른 곡과 앨범 페이지에 나옴
  - [ ] 규격에 안 맞는 파일(60초, 16:9, 4K, HDR)에서 어느 줄이 안 맞는지 보임
  - [ ] Canvas가 있는 곡에 넣으면 내 영상, 빼면 Canvas로 돌아옴
  - [ ] 내 기기 음악 곡에 넣기, 앱을 껐다 켜도 남음, Canvas "지우기" 뒤에도 남음
  - [ ] 반복 지점의 멈칫이 거슬리는지

### 커버 편집(사진·영상, 비율 자유): 계획만 (12-20, 브랜치 `claude/project-thread-tmijkd`, ucutdd @5a6760c 3.2.0 위)

사용자 12-20 01:21 KST "내 움직이는 커버를 넘어서, 걍 커버 자체를 편집으로. 그리고 사진도 비율 좀 자유롭게". 계획 `docs/COVER_EDIT_PLAN.md`, 코드는 쓰지 않음.

- 3.2.0의 내 움직이는 커버(저장·키·순서)를 그대로 두고 사진과 자르기 화면을 얹음. 새 라이브러리 없음.
- 세로 사진은 세로 영상과 같은 자리(정지 그림 `Clip`), 가로 사진은 영상 커버의 넓은 그림 길(`buildWide`)로 보여 주는 안(B)과 정사각형으로만 자르는 안(A).
  커버 상자 자체의 비율을 바꾸는 방식은 하지 않음(레이아웃과 미러 판을 모두 다시 짜야 함).
- 선택지 그림: `/mnt/project-files/custom-motion/cover-edit/`(실제 기기 화면 위 합성, 빌드 화면 아님). 질문은 계획 7장, 하나씩 묻는 중. 결정(카드 12-20 01:41 KST): B, 세로·가로 사진을 모양 그대로도 보여 줌. 결정(카드 01:54 KST): 바꾼 커버는 재생 중 표시 전부(위젯·알림·잠금 화면 포함)에, 앨범에 넣은 것은 목록·검색·앨범 페이지에도. 코드 시작 승인(카드 01:55 KST "지금 시작"): 계획 E1~E7, 영상 자르기·가로 영상은 없음.

### 3.3.0 커버 편집 E1~E7 (12-20, 브랜치 `claude/project-thread-ucutdd`, 3.2.0 b142 @5a6760c8 위 + 계획 `tmijkd` @e438028)

계획 `docs/COVER_EDIT_PLAN.md` 6장 E1~E7. 사용자 카드 12-20 01:55 KST "지금 시작". 영상 자르기·가로 영상·GIF 움직임·링크 동기화는 없음.

- E1 `MyMotionGate`: 세로 영상이 9:16부터 정사각형 바로 아래까지(4:5 받음). `art/MyCoverGate.kt`: 사진 틀 9:16~16:9, 짧은 변 480px, 파일 30MB, 대표 네모(가로는 늘 가운데), `CropMath`(틀 맞추기·옮기기·확대·모서리 끌기·네모 옮기기).
- E2 `MyMotionStore`: 사진 원본 `files/my_motion/<src>.src.jpg`(긴 변 2560, EXIF 없음, 다시 자르기용), 자른 것 `files/covers/my_<id>.jpg`와 대표 네모 `my_<id>_sq.jpg`(id = 두 파일의 SHA-1). 기록 `my_motion.json` v2에 `pics`, 앨범 그림 주소 `arts`. 3.2.0 기록 그대로 읽음(테스트). 1GB 한도는 영상+사진 합.
- E3 `browse/CoverEditor.kt` 편집 화면(옮기기·두 손가락 확대·틀 줄: 정사각형/세로 3:4/세로 9:16/가로 16:9/원본·네 모서리 끌기·세로 틀의 "대표 네모 옮기기"). ⋮ "커버 편집" 시트: 사진 고르기/영상 고르기, 다시 자르기, 사진으로/영상으로 바꾸기, 원래 커버로.
- E4 세로 사진 = 재생기 없는 정지 `StillClip`(Canvas 자리, `ClipShow`가 그림을 붙잡아 보여 줌, 빛은 그 그림에서). 가로 사진 = 가운데 네모가 커버, 미러 판은 사진 전체로(`TrackArtStore.wideOf` → `buildWide`). 사진이 있는 곡은 Canvas·Apple 영상을 안 틀음(`MyMotionStore.hides`, `ClipOrder.shown(hide)`), 색도 사진에서. 폰 가로는 대표 네모. behaviour CE1~CE5.
- E5 위젯·알림·잠금 화면도 내 그림(`StorePlayer.artOf`; 3.2.0의 `Art.plain`은 지움). 앨범에 넣은 그림은 목록·검색·앨범 페이지에서 그 앨범 그림 주소 대신(`Images.swap`, Spotify 그림은 크기마다 주소가 달라 그림 id로 묶음). 곡 하나에만 넣은 것은 목록에 안 나옴(결정 그대로).
- E6 설정 > 저장 공간 "내 커버": 사진/영상과 모양, 합계는 둘 다. 자가 진단 `my motion:` 줄에 사진 수·용량, 지금 곡의 것(사진/영상, 모양, Canvas 가림).
- E7 공용 플레이리스트 커버: 사진 고르기 → 같은 편집 화면(정사각형만) → 고른 네모(전에는 가운데만). 쓰지 않게 된 `CoverImage.make` 지움.
- 바꾼 테스트(결정이 바뀐 것): `MyMotionGateTest` 1000×1040과 4:5가 이제 세로(E1 계획), `MyMotionPlayerTest` 위젯이 원래 커버를 받는다는 확인을 뺌(사용자 카드 12-20 01:54 KST "재생 표시 전부", 테스트 이름도 바꿈).
- 기본값으로 둔 것(묻지 않음): 새 사진의 첫 틀은 가운데 정사각형, 사진 원본은 이 기기에만, 앨범 그림 주소는 2000개까지 기억.
- 하지 않은 것(제안만): 곡 하나에 넣은 커버를 목록 줄마다 보이기(목록이 곡을 넘겨야 함), 편집 화면의 회전.
- [실기기] (계획 8장)
  - [ ] 정사각형으로 자른 사진: 폰, 폴드 울트라 커버·분할·전체, 태블릿에서 커버 자리에 맞고 미러가 같은 그림
  - [ ] 세로 사진: 사진 전체가 보이고 아래 빛이 사진 색, 폰 가로와 하단 바에서는 고른 네모
  - [ ] 가로 사진: 폴드 울트라 펼친 화면과 태블릿에서 양옆이 사진 그대로 이어짐, 폰 세로에서는 네모
  - [ ] 편집 화면에서 옮기기·확대·틀 바꾸기가 손가락을 따라옴, 다시 자르기가 앞의 상태에서 시작
  - [ ] 곡 넘기기, 분할↔전체, 가사 열기에서 깜빡임이나 원래 커버가 잠깐 보이는 일이 없음
  - [ ] 위젯·알림·잠금 화면에 내 그림, 앨범에 넣은 것은 목록·검색·앨범 페이지에도
  - [ ] "원래 커버로" 뒤에 Canvas나 원래 커버로 돌아옴, 3.2.0에서 넣어 둔 영상이 그대로 남음

### 3.2.0 벅스 가사 출처 삭제 (12-20, 사용자 "웹 출처에 벅스 지우라니까")

- 채우기 출처에서 벅스를 뺌: `lyrics/Bugs.kt`(Bugs, BugsFill) 삭제, `Fill.default`에서 제외, 설정 > 가사 목록(`LyricsPrefs.FILL`)과 이름·문자열
  `lyr_src_bugs`(3개 언어) 삭제, 출처 정보의 "Bugs" 표시 삭제, 벅스만 쓰던 쿠키 보관(`LyricsHttp.URL`) 삭제. 저장된 순서에 `bugs`가 있어도 무시되고,
  0.0.7 기본 순서로 저장된 것은 여전히 새 기본으로 바뀜(`FILL_007`은 벅스 빼고 비교).
- 전에 벅스가 주거나 채운 저장 가사(`Bugs`, `Bugs · …`)는 한 번 다시 찾음(`LyricsStore.fromBugs`). 웹 검색 결과에서 벅스 페이지는 전처럼 건너뜀.
- 테스트: 새 `FillTest.bugsIsNoLongerASource`, `LyricsLookupTest.keptBugsLyricsAreLookedUpAgain`. 지운 기능의 테스트 정리: `FillTest.bugsSyncedWithKoreanUnderTheOriginal`,
  `LyricsInfoTest`의 Bugs 한 줄. 기대값 변경(사용자 요청): `SettingsTest` 3개(순서·줄·켜기에서 bugs 대신 다른 출처), `FillTest` 기본 출처 목록.
  전체 단위 테스트 1,516개 통과(네트워크 18개 건너뜀).

### 3.2.1 플래토가 중간에 멈춤: 끌다 빼앗긴 손가락 (12-20, 브랜치 `claude/project-thread-ivwj3t`, 3.2.0 `ucutdd` @5a6760c8 위)

와이드 폴드(SM-F971N) 첫 실기기 자가 진단(`selftest-reports` `reports/20261220-015307_next-2.8.7_SM-F971N_u8ij`, 정식 2.8.7)에서 곡 시트 값이 0이 아닌 곳에 멈춰 있었음(시작 0.10, 분할 화면 뒤 0.013). 플래토와 "재생 중" 줄이 38dp(5dp) 위에 떠서 가사 미리보기 3번째 줄·커버 아래를 가림. 자가 진단은 이걸 잡지 못했음. 분석(Fable)대로 고침, 사용자 승인 12-20 02:03 KST "일단 이대로 수정만".

- 원인(코드): `ui/PlayerScreen.kt` 플레이어의 `detectVerticalDragGestures`에 `onDragStart`/`onDragEnd`만 있고 `onDragCancel`이 없었음. 끄는 동안 `motion.drag`가 값을 옮기고 `motion.release`는 손을 뗄 때만 불림. 시스템이 손가락을 가져가면(아래 가장자리 홈·최근 앱 제스처: 와이드 폴드 안쪽 가로에서 재생 중 줄이 613–685dp, 제스처 영역 32dp 안) 또는 창이 바뀌어 `pointerInput(kind)`가 다시 시작되면 값이 그 자리에 남음. 계기(홈 제스처)는 분석의 추정이고 기기에서 확인 안 함.
- 고침: 끌던 값(시트 또는 열림)을 가까운 끝으로 보냄(속도 0으로 놓은 것과 같음, `motion.release(t, 0f)`). `onDragCancel`과, 창이 바뀌어 감지가 다시 시작될 때(`try … finally`) 둘 다. 놓은 뒤에는 `target`을 비워 두 번 보내지 않음.
- 동작 테스트: I13 재생 중 줄에서 위로 60dp 끌다 취소(ACTION_CANCEL) → 시트 0, 줄 제자리. I14 커버를 12% 내리다 취소 → 다시 끝까지 열림. F7 재생 중 줄을 끄는 중에 접기(창 종류 바뀜) → 시트 0, 그 뒤 손을 떼도 그대로. 한 칸 창마다(I13·I14)와 두 폴드(F7)에서.
- 자가 진단: "layout now"와 라운드·전환 단계마다 open / expand / lyrics / sheet가 0과 1 사이(0.001 안쪽은 끝으로 봄)에 멈춰 있으면 FAIL "the player rests part-way: sheet=0.1". "layout now"는 0.8초 뒤 다시 읽어 그대로일 때만(움직이는 중 제외). 라운드는 원래 멈춘 뒤 잼(`Round.settle`).
- 자가 진단: Client ID를 한 번도 넣은 적 없는 기기(`client_id` 키 없음, `SpotifyAuth.everConfigured`)는 "spotify sign-in" FAIL 대신 SKIP. 넣었다 비운 경우는 그대로 FAIL.
- [실기기]
  - [ ] 와이드 폴드 안쪽 가로: 재생 중 줄 위에서 아래 가장자리로 홈·최근 앱 제스처를 여러 번 해도 플래토·재생 중 줄이 제자리
  - [ ] 같은 곳에서 분할 화면을 열고 닫아도 제자리
  - [ ] 자가 진단에서 player · layout now가 sheet=0.0

### 3.4.0 위젯: 3.1.0 실기기 피드백 (12-20, 브랜치 `claude/project-thread-r0dmwu`, 3.3.0 `ucutdd` @2339f7d 위, 계획 `WIDGET_PLAN.md` 10장)

사용자 12-20(폴드 울트라 펼친 화면): "4×2에선 앨범이 왼쪽으로 빠져서 공간 확보", "3×2까진 2×2처럼", "위젯 설정 메뉴를 별도로 분리", "내 폰 그리드 5×6",
"4×2 가사 없으면 제목 내려야지". 배경화면 블러는 사용자 카드 "이번엔 빼기"(계획 10.5)라 하지 않음. VERSION 파일은 그대로(3.3.0): 빌드하는 쪽에서 올림.

- (라) 설정 첫 화면에 "홈 화면 위젯" 줄(화면 다음), 화면 안의 줄은 지움 (a8339f8). `WidgetSettingsPageTest`에 검사 추가.
- (마) 자가진단 "home screen widgets" 줄: 밀도, 화면 dp, 위젯마다 런처가 주는 크기 전부(min/max, `OPTION_APPWIDGET_SIZES`, 그 밖의 키) (f9bb8e1). 키 값을 실기기 값으로 다듬는 데 씀.
- (나) 커버 왼쪽 모양 `SIDE`(3.1.0의 두 줄 막대 `LINE`을 대신, 그 레이아웃·코드는 지움, 589148f): 왼쪽 커버(높이 − 24dp, 폭의 42%까지), 오른쪽에 제목, 소스 표시·아티스트·남은 시간,
  지금 가사 한 줄(자리가 있으면 번역 줄, 간주는 점 셋), ⏮ ⏯ ⏭. 싱크 가사가 없으면 가사 줄을 없애고 나머지를 세로 가운데로, 글리프를 26·32dp로 키움. 채우기는 커버 오른쪽만.
  커버·제목은 앱, 가사 줄은 앱 가사 화면. `WidgetLineTest` → `WidgetSideTest`(줄 맞춤 높이를 새 기둥에 맞게 옮김: 130→173, 110→130, 100→120, 80→105).
- (가) 크기별 RemoteViews: 위젯마다 `WidgetShape.KEYS` 10개 키의 모양을 다 담은 한 그림(`NowPlayingWidget.sized`)을 주고, 런처가 실제로 그리는 크기로 고름(AOSP `findBestFitLayout`:
  들어가는 키 중 가장 가까운 것). 키(dp): MINI 60×40, BAR 230×40, SQUARE 60×110, SIDE 230×110·300×110·230×150·300×150, SQUARE 230×200, SIDE 250×200, CARD 250×260.
  - 폴드 펼친 화면(10.2에서 잰 값): 2×2·3×2 SQUARE, 4×2·5×2 SIDE, 4×3·5×3·6×3 CARD, 1줄은 3칸까지 MINI, 4칸부터 BAR.
  - 5×6 휴대폰(어림: 칸 n×82−16, 줄 n×115−16): 2×2·3×2·3×3 SQUARE, 4×2·5×2 SIDE, 4×3 이상 CARD.
  - 4×5 휴대폰(어림: 칸 n×103−16, 줄 n×140−16): 2×2 SQUARE, 3×2·4×2 CARD(두 줄이 124+140=264dp로 폴드 세 줄과 거의 같음), 1줄(124dp)은 2칸 SQUARE·4칸 SIDE. 실제 값은 자가진단 줄로 확인 뒤 키를 다듬음.
  - 아주 넓고 낮은 세 줄(폭 > 높이 × 2.2 − 176, 예: 400×260)은 SIDE. 카드 키를 하나만 둔 대가(가사 목록 최대 300줄을 한 번만 실음).
  - SIDE 가사 줄 크기는 키 높이 + 20dp로 맞춤(`BAND_DP`), 번역 줄은 키 높이 150부터(`TRANS_FROM_DP`).
  - 모든 갱신이 전체 그림: 채우기(1~5초, 그대로), 가사 줄, 카드 가사 줄 이동, 설정 바꿈 모두 `updateAppWidget(ids, sized(...))`. `partiallyUpdateAppWidget`, `playedStep`, `lineStep`, `lyricStep`,
    `WidgetShape.of/heightDp/widthDp/placed/Placed`, `NowPlayingWidget.resized`, 프로바이더의 `onAppWidgetOptionsChanged`, `NowPlayingCard.ids/PROVIDERS`를 지움.
    앱은 어떤 모양이 화면에 있는지 모르므로 가사 따라가기는 위젯이 있고 재생 중이고 싱크 가사가 있으면 돎. 카드 가사 목록 이동은 줄이 바뀔 때 + 0.7초 뒤 그 동작 없이 다시 그림(그대로).
    크기를 바꿔 카드가 막 된 위젯은 다음 줄이 바뀔 때 목록이 그 줄로 감(예전엔 바로).
  - 그림 비트맵은 `CardLook`이 48개까지 들고 있다가 같은 객체를 씀(커버·흐린 커버·글리프·소스 표시): 한 그림 안에 비트맵이 한 번씩만 실림. `RemoteViews(RemoteViews)` 복사는 비트맵을 다시 실어서 키마다 새로 그림.
  - 한 번 보내는 양(테스트에서 잼, 가사 300줄 + 번역, 커버 256px): 비트맵 빼고 약 110KB, 비트맵 약 680KB(밀도 1 기준; 폴드는 글리프가 커서 약 0.8MB 어림). 비트맵은 공유 메모리로 감.
    예전에도 작은 갱신마다 시스템이 합친 전체를 런처에 넘겼으므로 런처 쪽 일은 같고, 앱 → 시스템으로 매초 보내는 양만 늘어남.
- 테스트: `WidgetShapeTest`를 키 표 검사로 바꿈(표의 모든 칸, 폴드 실측 크기, 5×6·4×5 어림, 프레임워크 `getRemoteViewsToApply`가 표와 같게 고르는지 9×7dp 간격 전 범위,
  모든 키의 모양에 "하는" 동작 없음(카드 목록 이동만 요청할 때), 전송량 상한, 모든 프로바이더가 같은 그림을 받음). 지운 옛 기대: 높이만으로 모양, 크기 모를 때 프로바이더의 모양,
  모양별로 위젯 나누기, 옵션이 바뀌면 새 모양으로 다시 그림, 4×3 minHeight ≥ 200. `CardLookTest`·`WidgetFrameTest`·`WidgetSmallTest`의 "작은 갱신을 합친 것" 검사는 "다음 전체 그림을 다시 입힘"으로 바꿈.
- [실기기]
  - [ ] 폴드 울트라 펼친 화면: 2줄 높이에서 폭을 2칸부터 늘리면 3칸까지 커버 바탕, 4칸부터 커버 왼쪽 모양
  - [ ] 같은 위젯을 3줄로 늘리면 카드, 1줄로 줄이면 막대(3칸까지는 작은 막대)
  - [ ] 커버 화면(접은 상태)과 5×6 휴대폰에서도 2×2·3×2는 커버 바탕, 4×2는 커버 왼쪽 모양
  - [ ] 접었다 펴거나 돌린 직후 모양이 그 크기에 맞음(곡이 멈춰 있을 때도)
  - [ ] 재생 중 어떤 모양에서도 깜빡이거나 홈 페이지가 밀리지 않음, 카드 가사 면이 줄을 따라가고 손으로 올린 목록이 매초 끌려가지 않음
  - [ ] 커버 왼쪽 모양에서 가사 줄·간주 점·남은 시간이 맞고, 싱크 가사 없는 곡에서 제목·버튼이 가운데로 오고 버튼이 커짐
  - [ ] 설정 첫 화면에 "홈 화면 위젯"이 있고 화면 안에는 없음
  - [ ] 자가진단 리포트에 위젯 크기 줄이 있음(이 값으로 키를 다듬음)
  - [ ] 와이드 폴드, 태블릿에서 4×2가 커버 왼쪽 모양
  - [ ] 재생 중 위젯을 둔 채 배터리 사용량이 3.1.0과 크게 다르지 않음

### 지금 재생 중 바 개선 메모 (12-20, 브랜치 `claude/project-thread-cyxxxj`, 3.2.0 `ucutdd` @5a6760c 위, 코드 없음)

메모와 시안 목록은 `docs/NOW_PLAYING_BAR_PLAN.md`, 시안 그림은 프로젝트 파일 `now-playing-bar/`.

- 사용자 12-20 02:02 KST: 바를 끌 수 있게(끄면 대기열 버튼은 ＋ 옆, 재생 기기는 음질 옆). 02:03 KST: 재생바 물결도 끌 수 있게. 플래토 끄기는 하지 않음.
- 사용자 02:20 KST: 음질과 재생 기기를 같은 줄에 두는 것은 안 됨. 기기 자리 시안 가(가수 줄 오른쪽)·나(음질 줄 아래)·다(플래토 맨 아래)를 보여 줌. 결정(카드 02:23 KST): 가, 가수 줄 오른쪽 끝.
- 사용자 02:06 KST: 가로 2단에서 오른쪽 묶음이 세로 가운데인 것이 어색함. 시안 1~3안을 보여 줌. 결정(카드 02:20 KST): 1안, 바 아래를 커버 아래 선에 맞춤(12-03 "오른쪽 단 = B" 규칙을 바꿈).
- 사용자 02:25 KST: 바 표시를 화면 길이를 보고 자동으로 바꾸기. 결정(카드 02:27 KST): 설정 값은 자동 / 항상 켬 / 항상 끔. 02:26 KST "폰가로도 엥간하면 표시해도 됨. 와이드 폴드 커버랑 스플릿뷰만 걱정이라...": 자동은 와이드 폴드 커버 화면과 분할 화면에서만 끄고 나머지는 켬. 02:31 KST "둘다지 뭐 짧잖아": 스플릿뷰는 앱 안의 분할과 휴대폰의 화면 분할(멀티 윈도) 둘 다. 기본값 자동은 사용자에게 알렸고 반대 없음.
- 사용자 02:32 KST "플래토 끄기도 넣어줘"(02:07 KST의 "플래토 끄는건...굳이고"를 바꿈). 뜻을 두 가지로 그려 물음: 가 = 판만 끔(조작부는 그 자리), 나 = 조작부까지 숨김(건드리면 나옴). 결정(카드 02:40 KST): 가, 판만 끔. 이어서 물음: 판을 껐을 때 지금 재생 중 바의 판은 같이 끔(카드 02:55 KST, 스위치 하나). 메모는 코드 작업으로 넘길 수 있는 상태.
- 사용자 02:55 KST "근데 이리 보니까 재생 기기 중앙 정렬 아니지 않냐?": 지금 앱이 그런 것(`ui/Strip.kt`의 `oneLine`에서 기기 이름과 아이콘을 아랫줄 가운데에 둠, 실기기 화면에서 바 가운데보다 19px 아래). 바의 세로 가운데로 옮기는 시안 `strip-device-center.jpg`를 보여 줌. 결정(02:59 KST "ㅇㅇ"): 판을 켠 상태에도 가운데로.

### 3.2.0 지금 재생 중 바 1~5 코드 (12-20, 같은 브랜치 `claude/project-thread-cyxxxj`, 위 메모 위)

결정된 다섯 가지를 계획(`docs/NOW_PLAYING_BAR_PLAN.md`)대로 넣었습니다. 한 항목에 커밋 하나, 문자열은 `strings_npbar.xml`(영·한·일). 버전은 올리지 않음(다음 빌드는 커버 편집 스레드가 냄).

- 5 (`ccec29f`): 바의 기기 이름과 아이콘을 바의 세로 가운데에(`StripOut.cy`), 아이콘 터치 상자는 44dp 그대로. 판 켬·끔 같음. 테스트 `StripOutCentreTest`.
- 2 (`4be649c`): 설정 > 재생 > 플레이어 화면 "재생바 물결"(키 `seek_wave`, 기본 켬). 끄면 막대와 손잡이만, `WaveLift` 계산도 건너뜀(`SeekWave.k`). 테스트 `SeekWaveTest`.
- 3 (`52bea44`): 같은 그룹 "플래토 판"(키 `plateau_face`, 기본 켬) + 설명 줄. 끄면 플래토의 유리 판·커버 색 빛·테두리와 판 밑 바탕(`ground`), 바의 유리 판이 함께 없어지고, 글자·버튼은 그 자리에 흰색으로, 가사 미리보기와 같은 글자 그림자(`previewShadow`)를 묶음 층에 씌움. 밝은 테마도 흰색. 접힌 막대(휴대폰 가로 가사)의 자기 바탕은 그대로. 가사 화면의 플래토·올린 묶음도 같은 컴포저블이라 같이 적용. 테스트 `PlateauFaceOffTest`(픽셀: 판 자리에 배경이 그대로, 제목·재생 버튼은 그려짐).
- 4 (`04e7dd6`): `Classic.twoCol` landB: 커버를 상태 표시줄 아래~바 아래 선 사이 가운데에 두고, 바 아래 = 커버 아래, 플래토는 바 바로 위, 가사 미리보기는 플래토 바로 위(12 dp). 창이 낮아 묶음이 상태 표시줄 + 8dp를 넘으면 그 선에서 멈추고, 바 아래 선(창 아래 − 16dp)보다 내려가지 않음. `ClassicTest`의 2단 세 화면(폴드 울트라 안쪽 가로, 와이드 폴드 안쪽 가로, 태블릿 가로)은 높이 기대값을 새 규칙으로 바꿈(가로 위치·크기는 그대로 옛 값). 새 테스트 `LandRightBlockTest`.
- 1 (`83d6306`): 설정 > 재생 "지금 재생 중 바" 그룹, 자동 / 항상 켬 / 항상 끔(키 `now_strip`, 기본 자동) + 설명 줄. `layout/StripShow`: 자동은 앱 안 분할 칸(`inSplit`), 멀티 윈도(`WindowSpec.multiWindow` = `Activity.isInMultiWindowMode`), 와이드 폴드 커버 꼴(`WindowKind.SHORT_COVER`, 폭 600dp 미만에 높이/폭 1~1.75)에서 끔. 막대형 폰(2.17)과 폴드 울트라 커버(2.45)는 켬 쪽.
  - 끄면 `Classic.Rest.stripOn = false`: 플래토와 미리보기가 바 높이 + 12dp 내려가 플래토 아래 = 바 아래 자리, 커버는 그대로(와이드 폴드 커버 화면은 플래토가 내려간 만큼 커버가 커짐). 2단(landB)은 플래토 아래 = 커버 아래 선. 바의 상자는 플래토 밑에 숨은 채 따라 다녀서, 분할 ↔ 전체 전환에서 플래토와 같이 움직이며 서서히 나타나고 사라짐.
  - 대기열 시트(폰): 바는 시트 머리로만 나타나 플래토 밑에서 올라옴(`stripAlpha = sheet`). 가사 화면에서는 바가 없으니 플래토를 내리지 않음.
  - 플래토(`PlateauRows.Form.bare`): ＋ 왼쪽에 같은 크기 대기열 버튼(`Part.QUEUE`, `Glyph.LIST`, 탭 = `motion.openQueue()`), 제목 줄은 그만큼 짧아짐. 가수 줄에 기기(이름 13sp + 아이콘, 오른쪽 끝 = 남은 시간 오른쪽 끝, 줄의 45 %부터 오른쪽까지가 자리, 탭 = 출력 선택). 가수 이름은 기기 8dp 앞에서 말줄임. 물결 낮추기(`WaveLift`)는 가수 이름과 기기 이름 둘 다 아래에서(`WaveLift.and`). 올린 묶음·접힌 막대·축소 플래토에는 둘 다 없음.
  - 테스트 `StripShowTest`(자동 규칙, 폰·폴드 울트라 커버·폰 가로·태블릿·분할에서 플래토 자리, 시트 머리, 분할 ↔ 전체 중간값, 와이드 폴드 커버 커버 크기, 행 배치), `PlateauBareTest`(대기열 버튼 탭, 기기 자리와 탭, 긴 가수 이름, 설정 저장).
- 가정(사용자 확인 전, 계획서와 같음): "항상 끔"은 모든 화면 형태에 적용. 끈 상태에서 플레이리스트 이름·"다음 자동 재생"은 플레이어에 안 보이고 대기열 머리에만. 플래토 판 끔은 밝은 테마도 흰 글자.
- [실기기] 확인 대기: 계획서 끝의 체크리스트 + 판 끔에서 밝은 커버 위 글자 읽힘, 다른 앱과 화면 분할 들어가고 나올 때 바 전환.

### 3.5.1 b151 실기기 피드백 10건: 원인과 계획만 (12-20, 브랜치 `claude/project-thread-rvx41y`, `r0dmwu` @cf9591e 위, 코드 없음)

계획: `docs/ROUND_351_PLAN.md`. 폴드 울트라에서 본 10건(재생바 색, 분할 화면의 지금 재생 중 바 자동, 기기 음악 앨범의 커버 편집, 판을 껐을 때 곡 넘김, 꺼진 판 다듬기와 기본값, 둘러보기의 꾸미기 설명, 새 기능 설명, ＋ 정렬, 무지개 음질 기본값, 올릴 때 음질 표시)의 원인을 코드에서 찾았습니다.

- 결정(내가 정함, 싼 선택): 자동 규칙은 분할 여부가 아니라 칸 모양(세로/가로 1.75 미만이면 숨김). ＋는 획 오른쪽 끝을 재생바 끝 줄에. 꺼진 판 다듬기는 흐린 글자 올리기 + 밝은 바탕에서만 최대 25% 어둡게(값은 실기기에서 조절).
- 확인한 사실: GitHub의 마지막 릴리스는 `next-v2.8.7`(12-20 API). `next-v3.0.0` 태그·릴리스는 없고 노트 파일만 있음.
- 읽은 뜻(사용자 확인 전): "미리보기" = 보관함·홈의 앨범 타일, "꾸미기 메뉴" = 흩어진 꾸미기 설정들(앱에 그 이름의 메뉴는 없음), "＋ 정렬" = 오른쪽 줄에서 8dp 안쪽인 것.

### 3.6.0: 3.5.1 b151 실기기 피드백 10건 수정 (12-20, 브랜치 `claude/project-thread-hf56vv`, `rvx41y` @05f52cb 위, 계획 `ROUND_351_PLAN.md`)

계획서 순서대로 한 커밋에 한 항목(6·7번은 같은 틀을 써서 한 커밋).

- 10 음질 표시: `PlateauRows.Part.QUALITY_NAME`(가수 이름 뒤) 추가, 올린 모양의 `QUALITY`는 자기 줄에서 사라짐. `qualityOnArtist` 삭제.
- 8 ＋: 획 오른쪽 끝(`PLUS_INK_HALF` = 7.5dp × 크기/24)이 재생바 오른쪽 끝 줄에. BLEED의 ＋ 상자 48 → 47dp(카드 안에 들도록).
- 1 강조색: 플레이어의 재생바·물결·손잡이, 접힌 카드 색, ＋의 ✓, 커버 뒷면, 플레이어 메뉴가 `LocalLook.accent`(설정 > 화면 > 강조 색상). 플래토는 `PlayerAccent.animated`(앨범 색이면 곡마다 섞여 바뀜).
- 4 판 끔 곡 넘김: Canvas 자리 정지 그림(들어오는 것, 기다리는 것, 나가는 면, 뒤집기)을 `StillFace` 하나로: 클립처럼 빛 번짐과 부드러운 가장자리.
- 5 꺼진 판: 흐린 글자 올림(`BareInk`), 빈 재생바 흰색, 밝은 커버에서만 줄 아래 최대 25% 어둡게(`BareShade`), 무지개·그림자는 어두운 바탕 기준.
- 9 기본값: `Looks.PLATEAU_FACE_DEFAULT = false`, `RAINBOW_DEFAULT = true`. 행동·스크린샷 테스트는 옛 값을 명시.
- 2 자동 바: `StripShow.shows(…, pane, twoCol)`: 분할·다른 앱과 분할에서 한 단 칸이 세로/가로 1.75 미만이면 숨김, 두 단 칸은 표시.
- 3 기기 앨범 커버: `MyMotionStore.Keys.local` = `l:<앨범 키>`로 묶음(곡마다 가수가 달라도), 3.3.0의 `a:` 묶음도 읽음. `LocalLibrary` 그림 순서 = 커버 편집 → 옛 "커버 변경" 파일 → MediaStore, 바뀌면 `remakeArt`. 앨범 페이지 "커버 변경" 칩은 커버 편집 시트를 열고, "원래 커버로"는 둘 다 지움.
- 6 둘러보기에 꾸미기 카드 3장(하단바 뒤). `tour_seen_v2`는 그대로.
- 7 "새 기능" 페이지(`Route.Settings("news")`): 업데이트 뒤 첫 실행에 한 번(`news_seen` = "3.6"), 새 설치는 안 띄우고 본 것으로. 설정 > 앱 둘러보기 아래 줄. 마지막 카드 → 꾸미기 카드(`Route.Settings("decor")`).
- 테스트에서 바꾼 단언(약화 아님, 새 규칙에 맞춤): `PlateauRowsTest` 올린 모양 음질 단언을 `QUALITY_NAME`으로, `ClassicTest` ＋ 가로 기준을 획 끝으로, `PlateauFaceOffTest` 기본값, `StripShowTest` "다른 앱과 나눈 폰"을 실제 반쪽 창(411×440)으로 + 긴 창은 표시. 새 테스트: `StillFaceTest`, `LocalAlbumCoverTest`, `TourTest` 2건, 행동 CE6.
- [실기기] 확인 대기: `ROUND_351_PLAN.md` 끝의 체크리스트.

### 3.6.1: 올린 플레이어 버튼, 커버와 빛 사이 선, 세로 사진 위쪽 빛, 화면별 자르기 (12-20, 브랜치 `claude/project-thread-hf56vv`, 3.6.0 b153 @1a897ed 위)

사용자 12-20(b153을 보고): "올린 플레이어에서 플러스, 재생 버튼만 나오게. 그러고 정식배포", "블러랑 커버 사이 선 보여? 저거 좀 수정",
"커스텀 커버 3:4이미지인데 맨 위부터 시작하네. 위쪽 미러도 있어야할듯", "폴드 메인에선 3:4가, 커버에선 9:16이 더 잘받는데 이거까지 모두 고려한 커팅"
(카드 "자르기까지 넣고 배포").

- 올린 플레이어(`PlateauRows.raised`, faceTop 아님): ＋(40dp, 획 끝이 재생바 끝 줄)와 ⏯(＋ 왼쪽 44dp)만, ⏮ ⏭는 ⏯ 양옆에서 사라짐(글리프 크기 유지).
  제목 칸은 ⏯ 왼쪽 8dp까지. 태블릿 작은 플래토(`compactForm`)는 그대로 ⏮ ⏯ ⏭. `Plateau.onTitle`은 제목 줄 가운데에 선 버튼만 옮김(올린 ＋는 ⏯ 줄).
- 선: `edgeBands`의 부드러운 띠가 그림 가장자리 밖 1.5dp까지(그 부분은 빛 그대로). 그림 상자와 띠 상자가 픽셀로 따로 반올림돼 그림의 마지막 줄이 밝은 선으로 보였음.
  화면 가장자리에 붙은 쪽으로는 넓히지 않음.
- 세로 사진 위쪽: `ClipPlace.stillCol`: 재생기 없는 사진(`stillOnly`)은 커버 윗선부터 놓음(폴드 울트라 분할 칸 39dp, 커버 화면 49.5dp). 위쪽에도 부드러운 띠(`Side.TOP`, `fadeEdges` 위).
  Canvas 영상은 그대로 맨 위부터(F1).
- 화면별 자르기: `PicRec.alt`(+ 크기), 파일 `my_<id>_n.jpg`(`NARROW_END`), 기록 키 `n`. id는 세 파일 모두로. `MyMotionStore.narrow`(플레이어가 PHONE·PHONE_SIDE일 때 참)면
  `stillOf`가 좁은 화면용 그림. 편집 화면(`CoverEditJob.doneBoth`, `startNarrow`): 세로 자르기면 "펼친 화면·태블릿 / 커버 화면·폰" 탭, 좁은 쪽 기본은 본 자르기 가운데의 9:16
  (본 자르기가 9:16이면 없음, `NarrowCrop`), 좁은 쪽 틀은 3:4·9:16. 앱 안 "새 기능" 커버 카드 문구에 한 줄.
- 테스트: `PlateauRowsTest.raisedBlock`(＋·⏯ 자리, 바뀐 단언: 제목 칸 끝 `395+16−156`, `704−16−16−3×44` → ⏯ 왼쪽 8dp, ⏮ ⏭ 보임 → 숨김, ＋ 숨김 → 보임, `NEXT.cx = 395−38` → ⏯ ± 44),
  `compactIsTheRaisedBlockScaledUp`(작은 플래토는 올린 모양의 세로 자리·크기와 같고 가로 자리는 자기 것: 바뀐 단언, 가로 자리를 따로 검사),
  새 `StillPhotoTopTest`, `StillFaceTest.theSoftBandsReachPastThePictureEdges`·`aPhotoUnderThePanesTopMeltsIntoTheGlowAbove`,
  `MyCoverStoreTest.aTallPhotoKeepsANarrowCropForThePhoneAndTheCoverScreen`, `CoverEditorTest.aTallCropHasACropForTheNarrowScreens`.
- 검토(스레드 y8fq6g) 반영: 탭 이름을 "넓은 화면(펼친 화면·태블릿) / 좁은 화면(폰)"으로(와이드 폴드 커버 화면은 넓은 쪽, PHONE·PHONE_SIDE만 좁은 쪽),
  좁은 쪽 자르기가 세로가 아니거나 작으면 그 탭에 빨간 안내(`cover_edit_narrow_bad`), 두 단의 한 칸(inColumn)에서는 사진 가운데를 커버 가운데에(`ClipPlace.onCoverMiddle`, 칸 안).
- [실기기] 올린 플레이어에 ＋·⏯만; 세로 사진 아래·Canvas 아래에 선 없음; 3:4 사진 위에 빛; 세로 사진을 넓은·좁은 화면용으로 다르게 잘라 접고 펴기(바뀔 때 깜빡임·페이드가 거슬리는지);
  폴드 울트라 펼쳐 가로에서 세로 사진이 커버 높이 가운데.

### 3.6.2: 판을 끈 플레이어의 줄 간격 (12-20, 브랜치 `claude/project-thread-hf56vv`, 배포된 next-v3.6.1 @4fdd450 위, 테스트 빌드만)

사용자 12-20(배포 직후, 폴드 울트라 커버 화면, 판 끔): "플래토 껐을땐 플레이어 UI가 조금 더 위아래로 퍼져도 될거같은데... 아래 블러랑 걸려서 별로네".

- 원인: 세로로 긴 Canvas 영상(예: 720×1560)은 F1로 맨 위부터 폭에 맞춰 놓여 발이 799dp 근처, 그 아래 부드러운 띠(22dp)가 버튼 줄(744–812dp)을 지남. 판이 켜져 있으면 판이 가림.
- 판 끔(`Looks.plateauFace` 거짓)일 때 폰 모양 카드(BLEED, BLEED_SIDE: 폰, 커버 화면, 분할 칸)만: 버튼 줄 `Classic.BARE_LIFT` 18dp 위로(재생 중 바 위 여백 커짐, 바를 끈 경우 화면 아래 위 여백),
  시간 줄과 버튼 사이 `BARE_CTRL_GAP` 10dp, 제목과 재생바 사이 `BARE_TITLE_GAP` 10dp 더. 제목·가사 미리보기·카드 위끝은 38dp 위로, 카드는 20dp 커짐.
  커버는 늘 하던 대로 카드 위에 맞춤(긴 화면은 위 여백이 조금 줄 수 있음). 커버가 카드 위끝에서 끝나게 맞추는 창(와이드 폴드 안쪽 세로, `fit`)과
  펼친 화면·태블릿 카드(V4, TWO_COL, PHONE_SIDE, STAGE)는 그대로(커버가 통째로 작아지지 않게).
- 연결: `Layout.compute(face)` → `Classic.rest(face)` → `Rest.faceOff` → `PlateauRows.Form.spread`(BLEED 행 간격). 플레이어 화면이 `Looks.plateauFace`를 넘김.
- 스크린샷 1의 제목 두 개("…ark (Light Em Up)"와 "My Song…")는 긴 제목이 흘러가는 표시(`TitleFlow`, 사본 사이 48dp)로 의도된 동작.
- 테스트: 새 `FaceOffSpreadTest`(창 9종 × 분할/전체 × 바 켬/끔: 바·커버·다른 카드는 그대로, 버튼·재생바·제목·미리보기가 정한 만큼 위로, 모든 줄이 카드 안, 커버가 제목 아래로 안 감).
- [실기기] 판 끔에서 버튼이 아래 블러 띠에 덜 걸리는지, 간격이 과하지 않은지(폰, 폴드 울트라 커버·분할).

### 3.6.3: 플래토 판의 커버 빛 스위치 (12-20, 테스트 빌드만)

사용자 12-20: "플래토 안에 앨범커버 글로우를 토글로 만들자. 그래서 구려보였던걸지도...".

- `Looks.plateauGlow`(키 `plateau_glow`, 처음엔 켬 = 지금 모습). 설정의 "플래토 판" 바로 아래 "플래토 판의 커버 빛"(판이 켜져 있을 때만 보임).
  끄면 판은 어두운(밝은 테마는 밝은) 기본 판에 커버 평균색을 조금 섞은 한 색(`glowFace(lights = false)`), 움직이는 네 귀퉁이 빛 없음. 재생 중 바 유리의 커버 색 물들임(`wash`)도 같이 꺼짐.
- 테스트: `PlateauFaceOffTest.theGlowHasItsOwnSwitch`(켜면 왼쪽 위·오른쪽 위 색이 다르고, 끄면 같음, 설정 저장).
- [실기기] 판 켬 + 커버 빛 끔이 나은지.

### 3.6.4: 플레이어 음량바 옵션 (12-20, 테스트 빌드만)

사용자 12-20: "플레이어에 음량바 넣을수 있는 옵션".

- 설정 "플레이어 음량바"(`Looks.volumeBar`, 키 `player_volume`, 처음엔 끔), 재생 화면 묶음의 재생바 물결 아래.
- 자리: 버튼 줄 아래, 재생바와 같은 폭. 카드가 `Classic.VOL_ROW` 36dp 커지고(카드 발·재생 중 바는 그대로) 버튼부터 위가 36dp 올라감.
  선은 카드의 옛 발(버튼 가운데 + 34/28/40/44dp) 아래 `PlateauRows.VOL_IN` 16dp. BLEED·BLEED_SIDE·V4·TWO_COL만, 폰 가로(PHONE_SIDE)·STAGE·올린 플레이어·작은 플래토·접힌 바는 없음.
  와이드 폴드 안쪽 세로(커버가 카드 위끝에서 끝나는 창)는 커버가 한 줄만큼 작아짐(가려지지 않게).
- 모양: 🔈 선 🔊(옛 Icons VOLUME_LOW / VOLUME을 `Glyph`로), 선 두께 4dp(끌 때 6), 채운 부분 강조 색, 흰 동그라미. 300ms마다 음량을 읽음(볼륨 키, Connect 기기), 끄는 동안은 안 읽음.
- 음량: `playback/PlayerVolume`: 이 폰(모든 소스, 블루투스 등)은 미디어 음량(STREAM_MUSIC), Spotify Connect 기기는 그 기기의 `volume_percent`
  (`Device.volume`, `SpotifyPlayback.remoteVolume` / `setRemoteVolume`: 끄는 동안 150ms마다, 놓을 때 꼭 `PUT /me/player/volume`), 다른 Siren(링크)은 없음(흐리게, 터치 안 받음).
- 테스트: `VolumeBarLayoutTest`(창 9종 × 분할/전체 × 판 켬/끔), `VolumeBarTest`(그림: 채운 부분, 음량 없음; 폰 음량 설정·읽기, Connect 보내기, `volume_percent` 읽기).
- [실기기] 음량바 켜고 폰·폴드 울트라 커버·분할·펼친 화면에서 자리와 간격, 볼륨 키로 바꾸면 따라오는지, Connect 기기 음량 조절.

## 설정 분류 재검토와 플레이어 미리보기: 계획만 (2026-12-20)

- 사용자 19:39 KST "플래토나 재생중 이런건 다 화면 꾸미기로… 설정 분류 재검토", 19:41 KST "플래토, 음량바, 재생중 바같은거 선택할때 미리보기 추가".
- 계획: `docs/SETTINGS_REGROUP_PLAN.md` (기준 hf56vv @ ebed57d, 3.6.2). 코드 없음.
- 추천안: 설정 첫 화면을 "화면 꾸미기(테마와 색, 플레이어 화면, 커버와 영상, 홈·탐색 화면, 하단바, 홈 화면 위젯) / 재생과 소리(재생, 소리, 가사) / 앱(일반, 저장 공간 관리)" 세 묶음으로. 설정 키는 그대로.
  모양은 사용자 카드 20:06 KST "첫 화면에 묶음으로"로 확정.
- 미리보기: "플레이어 화면" 위에 고정, 플레이어의 조각(`Layout.compute`, `StageGround`, `Plateau`, `NowStrip`)을 그대로 줄여 그림. `PlayerScreen`을 두 번 세우지 않음.
- 3.6.3의 볼륨 바·플래토 글로우 토글 자리: 플래토 판 아래(글로우), 재생바 물결 아래(볼륨 바). `Looks`의 Compose 상태로.

### 3.7.0: 설정 분류 재검토와 플레이어 미리보기 (12-20, 브랜치 `claude/project-thread-hf56vv`, 3.6.4 @6f8495e 위, 테스트 빌드만)

계획 `docs/SETTINGS_REGROUP_PLAN.md`(사용자 카드 20:06 KST "첫 화면에 묶음으로") 대로. 설정 키는 하나도 바꾸지 않음.

- S1 페이지: "화면" → "테마와 색"(테마, 강조 색상만). 새 페이지 `look_player`(플레이어 화면), `look_cover`(커버와 영상), `look_home`(홈·탐색 화면, 옛 `content`도 여기로 열림).
  "재생"은 스크로블, 재생 동작, Spotify 앱 열기만. 재생 화면 묶음의 이퀄라이저 줄은 지움(소리 페이지의 같은 줄만 남김). 무지개색은 소리에서 플레이어 화면으로.
  "여러 디스크 앨범 하나로 묶기"는 일반으로.
- S2 첫 화면: "화면 꾸미기"(테마와 색, 플레이어 화면, 커버와 영상, 홈·탐색 화면, 하단바, 홈 화면 위젯) / "재생과 소리"(재생, 소리, 가사) / "앱"(일반, 저장 공간 관리).
- S3 문자열: 새 제목들, 경로를 적은 투어·새 기능 카드(tour_10_b, tour_11_b, news_2_b) 세 언어.
- S4 미리보기: `settings/PlayerPreview.kt`. 플레이어의 조각(`Layout.compute`, `StageBack`/`CoverStage`, `StageGround`, `Plateau`, `NowStrip`)을 이 창 모양 그대로
  `LocalDensity` × k로 줄여 그림. 재생 중(물결 움직임), 곡의 1/3에 멈춤, 음량바 반. 터치·TalkBack 없음(`clearAndSetSemantics`), `ciMark`는 `LocalCiQuiet`로 기록 안 함.
  자리: `PageFrame`의 새 `pin`: 좁은 페이지는 목록 위 띠(페이지 높이의 40 %, 최대 320dp), 600dp 이상은 왼쪽 42 % 열. 셸이 `LocalPreviewHost`(창, 플레이어가 옆에 있는지)를 주고,
  분할로 진짜 플레이어가 옆에 보이면 미리보기 없음.
- S5 새 기능: 카드 "설정 정리"(news_6) 맨 앞, 3.6 카드 다섯 장은 뒤에. `news_seen` 키는 버전에서 나오므로 3.7로 바뀜.
- S6 테스트: `SettingsRegroupTest`(옮긴 줄이 계획의 페이지 한 곳에만, 스위치가 옛 키를 씀, 미리보기가 재생 중 바·판·커버 빛·음량바마다 바뀌고 되돌아옴, 안에 노드 없음,
  목록 스크롤에 고정, 플레이어가 옆이면 없음). 기대값 고침(약화 아님): `WidgetSettingsPageTest`(위젯 줄이 하단바 바로 다음), `TourTest`(새 기능 카드 6장).
  `BrowseShotTest`에 새 세 페이지.
- 계획과 다른 점: 미리보기 안의 노드는 TalkBack이 보는 합친 트리에는 없지만 합치지 않은 트리에는 남음(`clearAndSetSemantics`의 한계). 미리보기는 자기 페이지에만 있어 플레이어와 같이 그려지지 않음.
- 테스트 메모: 미리보기의 물결(재생 중)은 매 프레임 시간을 읽어서 Robolectric이 vsync를 끝없이 줌(메모리 초과·화면 멈춤). 미리보기를 그리는 테스트는 `ui/Frames.pace()` + `Frames.run`.
  앞선 테스트가 남긴 Compose 메인 디스패처의 멈춘 상태는 `SettingsRegroupTest`의 `@Before`가 풀어 줌.
- [실기기] 설정 첫 화면 묶음, 플레이어 화면 미리보기(폰·폴드 울트라 커버·펼친 화면, 분할로 플레이어가 옆일 때 숨김), 토글마다 바로 바뀌는지.

### 3.7.4: 이 휴대폰의 출력 기기 전환 (12-22, 브랜치 `claude/project-thread-768vgb`, 3.7.3 @9582973 위, 테스트 빌드만)

사용자 12-22 "이 디바이스 내에서 출력기기 전환은 여전히 안됨". Siren에서 기기를 고르면 소리가 그쪽으로 옮겨지게 함.

- 원인 1(Spotify, 숨은 웹 플레이어 소리): 안드로이드 14+는 "근처 기기" 권한 둘(`BLUETOOTH_CONNECT` + `BLUETOOTH_SCAN`)을 모두 가진 앱에만 휴대폰의 출력 목록을 보여 주고 전환을 받아 줌
  (AOSP `MediaRouter2ServiceImpl`, 공식 문서에는 없음). Siren은 `BLUETOOTH_SCAN`이 없어서 기본 경로 하나만 보였음(12-12 기록 `no route (1 listed)`).
- 원인 2(YouTube Music): 고른 출력을 주소(데이터 소스)를 놓기 전에 플레이어에 줘서 말없이 버려짐. 다음 곡부터 풀리는데 라벨은 고른 기기로 남았음.
- 고침:
  - `output/SystemRoutes.kt`(새): 플랫폼 `MediaRouter2`의 시스템 경로를 앱이 살아 있는 동안 들음(전에는 누를 때마다 잠깐). 휴대폰 전체의 미디어 출력이 옮겨지므로 모든 소스가 같은 길. 연결만 되어 있고 쉬는 블루투스 기기도 목록에 나옴.
    성공 판단은 시스템이 말하는 선택된 경로(4초 안). `onTransfer`는 안 옮겨져도 불리므로 믿지 않음.
  - `LocalRoutes`: 그 길이 열려 있으면 목록·현재 출력·전환이 모두 거기서. 아니면 전처럼 내 기기 음악·YouTube Music은 그 플레이어만, Spotify는 안내 문구(시스템 출력 창은 열지 않음, 12-12 결정 그대로).
  - 권한은 출력 기기를 처음 고를 때 한 번 물음. 허용하면 고른 기기로 바로 이어서 옮김. 거절하면 다시 묻지 않고 무엇이 필요한지 문구로 말함. 스캔은 하지 않음(`neverForLocation`).
  - `LocalVoice`: 데이터 소스를 놓은 뒤 출력을 줌. 라벨은 재생 중인 플레이어가 실제로 나가는 기기(`getRoutedDevice`, 바뀌면 바로). 거절되면 고른 것으로 표시하지 않음. 새 출력 기기가 연결되면 예전 선택을 풂.
  - 소리 페이지의 출력 칸도 실제 출력 기준(전에는 연결된 것 중에서 추측).
  - 설정 > 디버그 "출력 전환": 권한, 보이는 출력 수, 마지막 전환 결과(스크린샷 확인용). 자가 진단에도 한 줄(종류만, 기기 이름 없음).
- 테스트: 새 `SystemSwitchTest` 10개, `LocalVoiceOutputTest` 4개, `LocalRoutesTest`·`OutputsTest`에 하나씩. 바꾼 기존 테스트: `aRefusedSwitchNeverOpensTheSystemSheet`의 호출 인자(화면을 안 받음)와 확인 한 줄 추가.
- 새 라이브러리 없음. 고음질(USB bit-perfect) 모드는 Rust 소리 엔진 뒤.
- [실기기, 확인 전] 삼성이 이 길을 열어 두었는지는 폴드 울트라에서 처음 확인됨: Spotify 곡 재생 중 이 휴대폰 ↔ 버즈, YouTube Music에서 고른 뒤 다음 곡, 블루투스 기기 둘 사이, 설정 > 디버그 "출력 전환" 줄.
