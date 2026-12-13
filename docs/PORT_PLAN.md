# 0.20.0 남은 기능을 Siren Next로 옮기는 계획 (PORT_PLAN)

작성 2026-12-06. 계획만 담은 문서이고, 코드는 이 문서를 받은 다른 스레드가 씁니다.

- 기준: Next 0.0.8 b49 (`claude/project-thread-7zg12p` @ 04e793ba), 옛 앱 0.20.0 (`claude/project-thread-nxjbhz` @ 6d4fea04).
- 경로 줄임: **O/** = nxjbhz의 `app/src/main/java/com/oneuibook/prism/`, **N/** = `next/src/main/kotlin/com/oneuibook/siren/next/`.
- 범위(사용자 12-06 12:24 KST 선택에서 이미 끝난 것을 뺀 나머지): 소스(Spotify로 보내기, 통합 플레이리스트), 가사(편집, 공유 카드, 기계 번역, 원어 제목, 다른 버전 가사, 좋아요 곡 미리 준비), 음향 전부, 플레이어 설정 3개, Spotify(웹 플레이어 대체, 알림 상태, Client ID 안내), 기타(피드백, 둘러보기, 개발자 설정).
- 범위 밖: 위젯, 빠른 설정 타일, 앱 바로가기, 미디어 브라우저, YouTube Music, Apple Music(보류), 커버 확장(12-05 삭제), 앱 안 EQ(12-03 삭제).

## 1. 원칙

1. 옛 코드의 동작과 값을 그대로 옮깁니다. 새로 설계하지 않습니다. 설정 키 이름도 옛 것과 같게 둡니다(설정 백업 호환).
2. 옛 파일에 테스트가 있으면 그 테스트를 같이 옮깁니다(아래 기능마다 적음). 기능마다 동작 검사나 단위 테스트를 넣고, 구현을 끄면 실패하는지 확인합니다.
3. 0.20.0과 달라지는 것은 PROGRESS와 배포 글에 적습니다.
4. 문자열은 `values`, `values-ko`, `values-ja` 세 파일에. 옛 문자열을 그대로 가져옵니다.
5. 사용자가 넣는 키·토큰은 `SecureVault`. 새 네트워크 호스트는 https만, 호스트 허용 목록을 둡니다. WebView는 오리진 허용 목록과 브리지 nonce(옛 `SpotifyOpen`의 규칙 그대로).
6. 새 라이브러리는 없습니다(이 계획의 어느 기능도 필요로 하지 않음).
7. 커밋 하나에 변경 하나, 묶음이 끝나면 PROGRESS에 표로 정리.

## 2. 코드에서 확인한 것 중 목록과 다른 점

| # | 목록에 적힌 것 | 0.20.0 코드의 실제 | 계획 |
|---|---|---|---|
| 1 | USB 비트퍼펙트 | `O/BitPerfect.java:60` `enabled()`가 항상 false(주석: "removed (user 2026-12-01)"). 설정 줄도 없음. 남아 있는 것은 ReplayGain·좌우 밸런스(`BitPerfectDspPage`)와 신호 경로 카드뿐 | 결정 필요(3절 Q2). 기본안: 0.20.0처럼 꺼진 채, 신호 경로에 USB DAC의 형식만 표시 |
| 2 | "제목을 아트 아래" (플레이어 설정으로 분류됨) | 플레이어가 아니라 둘러보기 선반 설정 `shelf_titles_below`(`O/ShelfMotion.kt:86`, 설정 > 화면). 기본 켬 = 지금 Next 모양. 끄면 제목이 커버 위에 얹힌 선반 | P1에서 스위치와 "끔" 모양을 옮김 |
| 3 | 여러 디스크 앨범 하나로 | 로직은 Next에 이미 있음(`N/local/LocalLibrary.kt:70`, 키 `merge_discs`, 기본 켬). 설정 스위치만 없음 | P1에서 스위치만 |
| 4 | 개발자 설정(디버그, 프레임 기록, 가사 애니메이션 비교) | 디버그 묶음 = 자가 진단(이미 옮김) + 가사 애니메이션 비교. 프레임 기록은 설정 > 정보, 디버그 빌드에서만. 가사 비교는 옛 자체 렌더러와 Accompanist를 나란히 보는 화면인데, Next 가사 화면은 이미 Accompanist | 프레임 기록만 옮김. 가사 비교는 결정 필요(Q4), 기본안: 옮기지 않음 |
| 5 | 좋아요를 Spotify로 보내기 | 옛 앱에는 길이 둘: 플래토 ♡(`O/Player.java:1194` `toggleLike`)는 Spotify에 바로 보내고 한도에 걸리면 대기(`queueLike`), ＋(`O/NowPlaying.java:9245` `plusTap`)는 앱 좋아요 목록(`upl_liked`, 모든 소스)에 적고 20개·1시간마다 묶어 보냄. Next는 ♡도 ＋도 Spotify에 바로 보내고 거절되면 되돌림 | Q3 답대로 옛 두 길을 그대로(3.1, 3.3) |
| 6 | Spotify 알림으로 상태 읽기 | Next에서 e3cbbe0d로 뺌(Play Protect가 알림 리스너가 있는 사이드로드 설치를 막음). 이음매 `N/spotify/AppSession.kt`는 남아 있고 앱은 `AppSession.NONE`을 넘김 | 결정 필요(Q1) |
| 7 | 이어폰 빼면 일시정지 / 통화 뒤 다시 재생 | Next `LocalPlayback`이 키(`pause_on_unplug`, `resume_after_focus`)를 읽지만 설정 줄이 없음 | P1에서 스위치 두 개. Spotify 쪽(`playback/AudioFocus`)이 같은 키를 읽는지 확인하고 맞춤 |
| 8 | 일시정지 페이드 | Next 웹 기기에 부드러운 ⏯(`SpotifyWebDevice.togglePlay(wasPlaying, fadeMs)`)와 `setLevel`이 이미 있음. 설정과 호출만 없음 | P2 |
| 9 | (목록에 없음) 가사 싱크 ±0.25초 | 옛 앱은 곡별로 저장(`lyr_off_<id>`). Next는 실행 중에만 기억(`SirenApp.lyricOffsets`) | P4에서 저장하게 함(다른 버전 가사의 시작점 저장과 같은 자리) |

## 3. 사용자 결정이 필요한 것 (한 번에 하나씩 묻기)

- **Q1 알림 상태 읽기**: 넣으면 Play Protect가 설치를 막거나 경고할 수 있음("민감한 정보에 대한 액세스", b19). 알림 리스너 없이 다른 앱의 미디어 세션을 읽는 공개 방법은 없음(`MEDIA_CONTENT_CONTROL`은 시스템 앱 전용). 선택지: 넣지 않음(추천) / 테스트용 Siren Next 빌드에만 넣고 알파(Siren)에는 뺌 / 둘 다 넣음.
- **Q2 USB 비트퍼펙트**: 0.20.0처럼 꺼둠(추천, 옮길 것이 없음) / 다시 살림(옛 `BitPerfect.prepare`를 켜고 실기 DAC로 확인해야 함).
- **Q3 좋아요 보내는 방식**: Spotify 곡 ♡는 지금처럼 바로 보내고, 한도에 걸려 거절된 것만 대기열에 두었다가 나중에(추천) / 옛 앱처럼 전부 모았다가 20개·1시간마다.
- **Q4 가사 애니메이션 비교 화면**: 옮기지 않음(추천, 비교할 상대가 없음) / 그래도 옮김.
- 답이 없으면 추천안으로 진행합니다.
- **답**: Q1 = 넣지 않음(사용자 카드 12-06 22:29 KST). 6.2는 하지 않고, `AppSession.NONE` 그대로 둡니다. Q2 = 0.20.0처럼 꺼둠(사용자 카드 12-06 22:39 KST). `BitPerfect`의 출력 전환 코드는 옮기지 않고, 신호 경로의 엔진 단계는 항상 "기본", 무손실 빛의 조건은 파일의 비트·kHz만 봅니다. Q3 = 0.20.0처럼(사용자 카드 12-06 22:40 KST). 0.20.0의 실제 동작은 길이 둘임(아래 3.1): 플래토 ♡는 Spotify에 바로(한도면 대기), ＋의 앱 좋아요와 플레이리스트 추가는 모아서. 그대로 옮깁니다. Q4 = 옮기지 않음(사용자 카드 12-06 22:41 KST). 가사 애니메이션 비교 화면(`O/LyricsLab.kt`)은 옮기지 않고, 디버그 묶음에는 자가 진단과 프레임 기록만 둡니다. 네 질문 모두 답을 받음.

## 4. 묶음과 순서

| 묶음 | 내용 | 크기 | 먼저 하는 이유 |
|---|---|---|---|
| P1 | Client ID 단계별 안내, 첫 실행 둘러보기, 피드백 페이지, 프레임 기록, 설정 스위치들(전체 길이, 선반 제목, 디스크 묶기, 이어폰·통화), 음질 줄 무지개와 무손실 빛 | 작음 | 지인 알파에 필요한 안내가 여기 있음. 위험이 낮음 |
| P2 | 음향: 좌우 밸런스, ReplayGain, 일시정지·재생 페이드, 갭리스, 크로스페이드, BPM, 신호 경로 페이지 | 중간 | 내 기기 음악의 남은 절반. P4의 다른 버전 가사가 BPM을 씀 |
| P3 | 소스: 로컬 곡 좋아요와 곡 메뉴, 통합 플레이리스트, Spotify로 묶어 보내기 | 큼 | 내 기기 음악을 끝냄. P5의 미리 준비가 좋아요 목록을 씀 |
| P4 | 가사 1: 싱크 값 저장, 원어 제목, 다른 버전 가사(빌려 온 싱크), 편집, 공유 카드 | 중간 | P5 전에 가사 찾기 결과가 최종 모양이어야 함 |
| P5 | 가사 2: 기계 번역(엔진, 키, 번역 기억), 좋아요 곡 미리 준비 | 중간 | P4 뒤(미리 준비한 가사를 다시 만들지 않게) |
| P6 | Spotify 웹 플레이어 대체 경로(+ 곡 라디오, 아티스트 개요), Q1이 승인되면 알림 상태 | 큼, 위험 높음 | 비공식 경로라 가장 잘 깨짐. 다른 묶음과 파일이 겹치지 않아 순서를 앞당겨도 됨 |

묶음 하나가 테스트용 빌드 하나입니다. 버전 번호는 전달할 때 `docs/VERSIONING.md`대로 정합니다.

**순서 변경(사용자 카드 12-06 23:21 KST)**: P1(0.0.9) → 0.0.8 피드백 6개 + API 호출 줄이기 수정 빌드 → **P6** → P2 → P3 → P4 → P5. 웹 플레이어에 먼저 묻기를 앞당김(P2~P5는 한 칸씩 뒤로).

## 5. 기능별 상세

각 항목: **옛 위치** → **옛 동작과 값** → **Next에 넣는 자리** → **테스트** → **위험**.

### P1

**1.1 Client ID 단계별 안내**
- 옛 위치: `O/Settings.java:232` `SetupGuidePage`, 내용 `O/SettingsCompose.kt:468` `SetupGuide`, 문자열 `guide_*`, 테스트 `SetupGuideTest`.
- 동작: 1 대시보드 열기(`https://developer.spotify.com/dashboard`) → 2 앱 만들기(Redirect URI 눌러 복사) → 3 Client ID 붙여 넣기(클립보드, 32자리 영숫자 검사, 직접 입력) → 4 Spotify 연결. 아래에 "요청 한도에 걸렸을 때", "안 될 때". Client ID가 없으면 로그인 버튼·둘러보기 끝이 이 페이지로 감.
- Next: `N/settings/SetupGuide.kt`, 경로 `Route.Settings("guide")`. 설정 > Spotify 계정에 "처음 설정 안내 (단계별)" 줄(`guide_open`). 로그인 전 화면(홈의 로그인 카드, 계정 카드)의 버튼이 Client ID가 없으면 이 페이지로. Client ID 저장은 기존 `SpotifyAuth` 경로를 그대로 씀(바꾸면 로그인이 지워지는 옛 규칙 유지).
- "요청 한도에 걸렸을 때"의 웹 플레이어 로그인 줄은 P6 전까지 숨김.
- 테스트: 옛 SetupGuideTest의 검사(형식 틀린 ID 거절, 빈 클립보드, 저장 뒤 4번 활성).

**1.2 첫 실행 둘러보기**
- 옛 위치: `O/Settings.java:253` `TourPage`, `O/MainActivity.java:359`, 문자열 `tour_*`, 테스트 `TourTest`.
- 동작: 카드 9장(아이콘 64dp 원, "n / 9", 제목 21sp, 본문 15sp, 점 표시, 왼쪽 건너뛰기/이전, 오른쪽 다음/시작하기), 옆으로 넘기면 넘어감(48dp 이상, 가로 속도가 세로의 1.5배 이상). 첫 실행에 한 번(`tour_seen_v1`), 설정에서 다시. 마지막 장: Client ID가 없으면 버튼이 "Spotify 설정"이고 닫히면 1.1로 이어짐. 카드 폭 min(440dp, 화면 − 36dp).
- Next: `N/settings/Tour.kt`, `Route.Settings("tour")`, `AppShell`에서 첫 실행 때 연다(Robolectric에서는 자동으로 열지 않음: 옛 `autoInTests`).
- 본문 문구를 Next에 맞게 고침(사용자에게 보고할 변경): Apple Music 언급 삭제(보류), "플레이어에서 위로 밀면 곡 정보"는 Next 규칙(플래토 위로 = 곡 정보, 재생 중 줄 = 대기열)으로.
- 테스트: 옛 TourTest(첫 실행에만, 넘기기, 끝에서 안내로).

**1.3 피드백 페이지**
- 옛 위치: `O/Feedback.kt`, `O/FeedbackPage.kt`, `O/ShareProvider.kt`, 설정 첫 화면 줄 `feedback_title`.
- 동작: 글 상자(최대 8000자, 페이지를 떠나도 초안 유지), 갤러리 사진 최대 8장(긴 변 1600px로 줄여 `files/feedback/`), 보내기. 자가 진단과 같은 중계 서버로 `/v1/begin`(kind "feedback") → 사진마다 `/v1/file` → `/v1/finish`, GitHub 이슈가 열림. 글 뒤에 앱 버전, 기종, 안드로이드 버전, 창 크기, 재생 상태, 마지막 자가 진단 요약, 최근 재생 8건, 창 변화 8건을 붙이고 `SelfTest.scrub`. 중계가 없는 빌드는 공유 시트로.
- Next: `N/settings/Feedback.kt`(+ 페이지). 중계 호출은 `N/selftest/SelfTest.kt`의 것을 같이 씀(지금 private이면 internal로). 앱 이름은 SelfTest가 쓰는 Next 이름 그대로. 사진 고르기는 `ActivityResultContracts.PickMultipleVisualMedia`(권한 없음). 옛 `PlayWatch`(최근 재생 기록)는 Next에 없으므로 그 줄은 자가 진단이 가진 재생 기록으로 대신하고, 없으면 뺌.
- 보안: 계정 이름·토큰·기기 이름이 들어가지 않는지 scrub 테스트.
- 중계 서버(`relay/src/index.js`)는 "feedback" 종류를 이미 받음(확인함).

**1.4 프레임 기록 (개발자 설정)**
- 옛 위치: `O/FrameStats.kt`, 설정 > 정보 줄 `frame_report`(`O/SettingsCompose.kt:335`), 테스트 `FrameStatsTest`.
- 동작: 디버그 빌드에서만 FrameMetrics, 구간 표시, 8ms 넘는 메인 스레드 메시지를 기록. 줄을 누르면 요약을 공유하고 새로 기록.
- Next: `N/ci/FrameStats.kt`, `MainActivity`에서 install/uninstall, 설정 > 정보에 디버그 빌드일 때만 줄. 구간 표시(`begin/end`)는 Next의 무거운 그리기(미러 만들기, 가사 줄 그리기) 두세 곳에만.
- 설정에 "디버그" 묶음을 만들고 자가 진단 줄(지금 정보 페이지에 있음)과 프레임 기록을 그 안에(옛 배치).

**1.5 설정 스위치**
- 남은 시간 대신 전체 길이: 키 `show_total`(기본 끔), 옛 `O/NowPlaying.java:9296`. 켜면 오른쪽 시간이 "-남은 시간" 대신 곡 길이. Next: `N/ui/Plateau.kt:206`의 REMAIN 라벨(전체·축소·올린 묶음 모두 같은 값을 읽게). 설정 > 재생 > 플레이어 화면 묶음.
- 선반 제목(표 2번): 키 `shelf_titles_below`(기본 켬). 끄면 `O/ShelfMotion.kt`의 Compose 선반(제목이 커버 위, 카드는 평평하고 같은 크기: `MAX_SCALE` 1, 기울임 0, 가라앉음 0). Next: `N/browse/Home.kt`의 `CoverCard`/`Rail`에 "제목을 커버 위에" 모양 추가, 설정 > 화면에 스위치와 설명(`shelf_titles_below_note`). 옛 ShelfMotionTest 중 모양 검사만.
- 디스크 묶기: 키 `merge_discs`. 설정 > 콘텐츠(내 기기 음악 묶음)에 스위치와 설명, 바꾸면 `LocalLibrary` 다시 읽기.
- 이어폰 빼면 일시정지, 통화·안내 뒤 다시 재생: 키 `pause_on_unplug`, `resume_after_focus`(둘 다 기본 켬). 설정 > 재생 > 듣기 묶음(P2의 줄들이 들어갈 자리). 설명 `listening_note`.

**1.6 음질 줄 무지개와 무손실 빛**
- 옛 위치: `O/PlayerBadge.kt`(그리기), 키 `badge_rainbow`(기본 끔, `O/NowPlaying.java:9429`), 설정 > 사운드.
- 값: 무지개 = 색상 0, 30, 55, 130, 190, 225, 275, 320, 360도를 채도 0.5, 밝기 1.0(밝은 플래토에서는 0.7까지)으로 만들어 글자 색과 0.8로 섞은 가로 그라데이션(폭 1.2배, 반복), 초당 폭의 0.35만큼 흐름, 50ms마다 한 프레임. 무손실 빛 = 글자 색 사이에 밝은 띠(0.38–0.5–0.62 지점, 색 #FFF4DC, 밝은 플래토 #6B5A2E)가 초당 폭의 0.25로 지나가고 5dp 그림자(#55FFF4DC). 둘 다 아니면 60% 흰색.
- Next: `N/ui/Plateau.kt`의 `FitLabel`(음질 줄, 396행 근처)에 같은 셰이더. 무손실 여부는 `Quality.lossless`(옛 tier는 비트퍼펙트·Hi-Res 조건이 섞여 있었으나 0.20.0에서 실제로 켜지는 것은 파일의 비트 > 16 또는 96kHz 이상: `AudioInfo.evaluateHiResTier` 그대로 옮기되 비트퍼펙트 조건은 Q2에 따름).
- 테스트: 옛 PlayerComposeTest의 배지 그림 비교를 PlateauShotTest에 한 장(시계 고정).

### P2 음향

Spotify에 적용되는 범위(사용자 질문에 대한 답):

| 기능 | 내 기기 음악 | Siren 안의 Spotify(이 기기) | 다른 기기·Spotify 앱 |
|---|---|---|---|
| 크로스페이드 | 두 곡이 겹침 | 겹치지 않음: 끝이 줄어들고 다음 곡이 커짐 | 안 됨 |
| 갭리스 | 됨 | SDK가 알아서(설정 영향 없음) | 안 됨 |
| 일시정지·재생 페이드 | 됨 | 됨 | 안 됨 |
| ReplayGain | 됨(파일 태그) | 안 됨(Spotify 자체 음량 평준화) | 안 됨 |
| 좌우 밸런스 | 됨 | 안 됨(웹 플레이어는 음량 값이 하나) | 안 됨 |
| 신호 경로 페이지 | 됨 | 됨(소스 "Spotify", 출력 형식) | 출력만 |
| BPM | 파일 태그 | Deezer(ISRC, 없으면 이름) | 됨(곡 정보만 있으면) |
| 무지개 음질 색 | 됨 | 됨 | 음질 줄이 있을 때 |

**2.1 소리 크기 한 길 (밸런스, ReplayGain, 수면 타이머, 페이드가 같이 곱해짐)**
- 옛 위치: `O/LocalMusic.java:684–706` `gains`, `applyChannelBalance`, `level`, `mixK`.
- 동작: 왼쪽·오른쪽 = 밸런스 × ReplayGain × `level`(수면 타이머) × `mixK`(페이드). 밸런스 −100…100: 오른쪽으로 가면 왼쪽이 `1 − bal`, 반대도 같음(`O/BitPerfect.java:76`).
- Next: `Voice.setLevel(k)`를 `setVolume(left, right)`로 바꾸고(`N/local/LocalPlayback.kt:19`, `LocalVoice.kt`), 새 `N/local/LocalSound.kt`가 네 값을 곱해 재생 중인 Voice에 넣음. `LocalPlayback.setLevel`(수면 타이머)도 이 길로.
- 모든 로컬 재생기가 오디오 세션 하나를 씀(옛 `session()`: `AudioManager.generateAudioSessionId`) → 크로스페이드·갭리스로 넘어간 곡도 같은 시스템 EQ를 탐. `SystemEq`가 이 세션 번호를 넘기는지 확인(옛 `Eq.attach`, `LocalMusic.audioSession()`).

**2.2 좌우 밸런스**: 키 `bp_balance`. 설정 > 사운드 > 세부 조정(옛 `BitPerfectDspPage`, `O/SettingsCompose.kt:451`): 줄 "L 20%" / "가운데" / "R 20%"와 20칸 슬라이더.

**2.3 ReplayGain**
- 옛 위치: `O/ReplayGain.kt`(136줄, 그대로 옮김), 키 `bp_replaygain`(기본 끔), `bp_replaygain_mode`(track/album, 기본 track), 테스트는 `F1FeaturesTest` 안.
- 동작: 파일 앞 512KB와 뒤 256KB만 읽어 ID3v2 TXXX, Vorbis, APEv2, MP4 `----`, Opus R128(−23 LUFS 기준, +5dB)을 찾음. 음량은 낮추기만(0dB 초과는 0dB), 피크로 클리핑 방지, 태그 없는 곡은 그대로. 곡이 시작할 때와 다음 곡을 미리 읽음.
- Next: `N/local/ReplayGain.kt`. 설정 줄은 듣기 묶음(스위치 + 곡별/앨범별 선택)과 세부 조정 페이지 두 곳(옛 배치). 설명 `rg_note`.

**2.4 일시정지·재생 페이드**: 키 `fade_pause`(기본 끔), 280ms(`PAUSE_FADE_MS`), 곡선 `k²(3−2k)`, 16ms마다. 로컬: 멈출 때 줄인 뒤 pause(상태는 바로 "멈춤"), 재생할 때 0에서 올림. 멈춘 자리에서 곡을 시작할 때도(seekTo > 0) 올림. Spotify: `SpotifyPlayback`의 ⏯가 `togglePlay(wasPlaying, 280)`을 부름(옛 `O/SpotifyWeb.java:50–58`).

**2.5 갭리스**: 키 `gapless`(기본 켬). 곡이 재생을 시작하면 다음 곡 재생기를 열어 `setNextMediaPlayer`. 다음 곡 = 옛 `nextIndex()` 규칙(한 곡 반복·수면 타이머 "이 곡까지"·통합 플레이리스트 재생 중이면 없음, 전체 반복이면 처음으로). 대기열·셔플·반복이 바뀌면 다시 준비(`queueChanged`). 크로스페이드가 0보다 크면 갭리스는 쉬어 감. Next: `Voice`에 `follow(next: Voice?)` 추가, `LocalPlayback.onComplete`가 이미 넘어간 재생기를 받아들임(옛 `adoptNext`).

**2.6 크로스페이드**
- 키 `crossfade_s`(0…12초, 기본 0). 설정 > 재생 > 듣기: 줄 + 12칸 슬라이더, 설명 `crossfade_note`.
- 로컬(`O/LocalMusic.java:556–643`): 250ms마다 확인(`FadeTicker`), 남은 시간이 `min(설정, 곡 길이/3)` 이하이고 그 길이가 1초 이상이면 다음 곡을 0에서 시작해 겹침, 40ms마다 곡선대로 올리고 내림, 끝나면 옛 재생기 해제. 건너뛰기·일시정지는 페이드를 바로 끝냄.
- Spotify(`O/SpotifyWeb.java:438–474`): 같은 조건에서 남은 시간이 300ms 이상이면 `fade(0, max(200, 남은 시간 − 250))`. 곡이 바뀌면 `fade(1, clamp(설정/2, 300, 4000))`. 뒤로 탐색해 페이드 구간을 벗어나면(남은 시간 > 길이 + 1500ms) 300ms에 원래 크기로. 끝에서 멈추면 조용히 원래 크기로. Next: `N/spotify/SpotifyWebDevice.kt`의 `sirenFade`를 씀, 0.0.8의 "건너뛰기는 페이드아웃이 끝난 뒤"와 겹치지 않게 태그를 따로('end').
- 테스트: LocalPlaybackTest에 가짜 Voice로(겹침 시작 시점, 짧은 곡은 1/3, 건너뛰면 끝남, 갭리스와 같이 켜지지 않음), WebPlaybackTest에 끝 페이드 호출.
- 위험: MediaPlayer 두 개가 겹칠 때 일부 기기에서 끊김. 실기 확인 항목.

**2.7 BPM**
- 옛 위치: `O/TrackBpm.kt`(222줄), 테스트 `TrackBpmTest`. 음질 줄에 붙이는 곳 `O/NowPlaying.java:9404–9411`.
- 동작: 로컬 = 파일 태그(ID3v2 `TBPM`, Vorbis `BPM=`, MP4 `tmpo`; 앞 512KB). 그 밖 = Deezer 공개 API(`https://api.deezer.com`, 키 없음): ISRC로, 없으면 `artist:"…" track:"…"` 검색 → 일반 검색, 길이 3초 안에서 가장 가까운 곡. Spotify 곡의 ISRC는 `/tracks/{id}`의 저장된 답(곡 정보 패널이 묻는 것과 같은 답, 한도에 걸렸으면 묻지 않음). 못 찾은 곡은 7일 뒤 다시. 저장 `cache/bpm_v2.json`.
- Next: `N/playback/TrackBpm.kt`. `PlayerState.bpm`은 이미 있고 `Quality.line`이 읽음(채우는 곳만 없음) → `SirenApp`에서 곡이 바뀔 때 요청하고 답이 오면 `store.update`. `forVersion`(다른 버전의 템포)은 P4가 씀.
- 새 호스트: api.deezer.com(https). 곡의 ISRC·이름만 보냄.

**2.8 오디오 신호 경로 페이지**
- 옛 위치: `O/Settings.java:706` `BitPerfectAssistPage`(이름만 그렇고 내용은 "사운드" 페이지), `buildSignalPathCard`, `O/AudioInfo.java`(출력 장치의 코덱·비트·kHz, 블루투스 코덱 읽기).
- 동작: 카드에 세 단계: 소스(파일 형식 또는 "Spotify") → 엔진(기본 / Direct / Bit-Perfect) → 출력(장치 이름, 형식). 그 아래 시스템 EQ, 세부 조정(ReplayGain·밸런스, 켜진 개수), 무지개 스위치.
- Next: `N/settings/SoundSettings.kt`, `Route.Settings("sound")`, 설정 첫 화면에 "사운드". 음질 줄을 눌렀을 때 뜨는 창(`N/PlayerMenus.kt:36` `sound()`)의 "사운드 설정 더 보기"가 지금 재생 페이지로 가는데 이 페이지로 바꿈. `AudioInfo`는 `N/output/AudioInfo.kt`로 옮기되 Next에 이미 있는 `Outputs`/`LocalRoutes`와 겹치는 부분(장치 이름, 종류)은 그쪽 것을 쓰고 형식(비트, kHz, 코덱)만 옮김. 블루투스 코덱 읽기는 `BLUETOOTH_CONNECT` 권한을 씀: 옛 앱 매니페스트에는 있고 Next에는 없음. Next에 추가하면 "근처 기기" 권한 창이 뜨므로, 권한이 없을 때는 코덱 없이 장치 이름과 형식만 보이게 하고 권한 요청은 이 페이지의 줄을 눌렀을 때만(사용자에게 보고할 새 권한).
- 엔진 단계는 Q2가 "꺼둠"이면 항상 "기본".

### P3 소스

**3.1 앱 좋아요와 로컬 곡 메뉴**
- 옛 위치: `O/UnifiedPlaylist.java:267–313`(`upl_liked`, `toggleLiked`, `isLiked`), 로컬 곡 메뉴 `O/MainActivity.java:2303–2315`(재생, 플레이리스트에 추가, 앨범으로, 아티스트로).
- 옛 동작(Q3 답: 그대로): **＋** = 앱 좋아요(`UnifiedPlaylist.toggleLiked`, Spotify 요청 없음, 모든 소스) 뒤 추가 시트(좋아요 취소, 앱 플레이리스트에 추가). ＋는 앱 좋아요가 있으면 강조색 ✓. **♡** = Spotify 곡만(`Player.toggleLike`, 로컬 곡에서는 동작 없음): 화면에 바로 반영하고 `PUT/DELETE /me/library`, 한도 중이거나 429면 되돌리지 않고 대기했다가 한도가 풀리면 보냄(`queueLike`, `pendingLike`). 목록의 ✓ = 앱 좋아요(`Widgets.likedItem`).
- Next: `N/PlayerMenus.kt:116`의 ＋가 지금 Spotify 좋아요(`like()`)를 부르는 것을 앱 좋아요로 바꿈. ♡는 `LikedSongs.set` 그대로 두되 거절(429·한도) 때 되돌리지 않고 대기열에 넣어 다시 보냄(옛 `queueLike`, 저장해서 재시작 뒤에도). 목록의 ✓는 Next가 이미 보여 주는 Spotify 좋아요에 앱 좋아요를 더한 것(0.20.0은 앱 좋아요만: 다른 점으로 보고). 로컬 곡 ⋯ 메뉴를 `N/browse/ItemSheet.kt`에 추가. 앱 좋아요 목록은 통합 플레이리스트 목록 안의 `upl_liked`(옛 배치).

**3.2 통합 플레이리스트**
- 옛 위치: `O/UnifiedPlaylist.java`(692줄), 화면 `O/Pages.java:1949–2140`(`UnifiedPlaylistsPage`, `UnifiedPlaylistDetailPage`), 대화 상자 `O/MainActivity.java:2660–2800`, 테스트 `UnifiedMatchTest`.
- 저장: `files/unified_playlists_v1.json`(임시 파일에 쓰고 바꿔치기), 항목 = 소스, id, uri, 제목, 아티스트, 앨범, 그림, ISRC, 길이.
- 화면: 보관함 줄(개수 배지), 목록 페이지(만들기 알약, 빈 안내 카드), 상세(이름·설명, Spotify n곡 · 내 기기 n곡, 재생·셔플, 곡 줄마다 소스 아이콘, 줄 메뉴: 재생, 위로, 아래로, 빼기; 페이지 메뉴: 재생, 셔플, 편집, 삭제). 곡 메뉴의 "플레이리스트에 추가" 선택 창: 새로 만들기, 앱 플레이리스트들, 내 Spotify 플레이리스트들(이미 앱 플레이리스트의 사본인 것은 숨김: `linkedSpotifyIds`). 앨범·플레이리스트 페이지 메뉴의 "전체 추가".
- 섞인 재생(`O/UnifiedPlaylist.java:400–600`): 대기열을 앱이 들고 한 곡씩 각 소스에 맡김. 로컬 곡은 `LocalPlayback`에 한 곡짜리 목록으로, Spotify 곡은 `playUris([uri])`. Spotify 곡의 끝은 SDK 상태로 알아냄: 시작 1.5초 뒤부터, 재생 중(위치 > 500ms)을 한 번 본 뒤 `paused`이고 위치가 0이거나 끝 1.5초 안이면 다음 곡. 반복·셔플·이전(3초 규칙은 각 소스 것)·점프. 재생 중 표시 "upl:<id>" + 이름 + 곡 수.
- 대체 재생: 로컬 파일이 없어졌으면 Spotify에서 같은 곡(ISRC, 없으면 `track:"…" artist:"…"` 검색 10개 중 `sameSong`), Spotify에 로그인하지 않았으면 내 기기에서 같은 곡. `norm`·`sameSong` 규칙 그대로(괄호·feat.·" - " 뒤 제거, 첫 아티스트 포함 관계).
- Next: `N/playlist/UnifiedPlaylists.kt`(저장), `N/playlist/MixedQueue.kt`(재생), `N/browse/UnifiedPages.kt`(화면). `N/playback/PlayRouter.kt`가 섞인 대기열이 켜져 있으면 ⏭ ⏮·곡 끝을 그쪽으로 넘김(옛 `Player.next`의 `UnifiedPlaylist.isActive()` 분기, `LocalMusic.onComplete`의 `onBackendTrackEnded`). 큐 패널은 섞인 대기열을 보여 줌(옛 `MainActivity.java:2501`, 500곡까지). 다른 곳에서 재생을 시작하면 섞인 대기열은 꺼짐(`clearActive`, 넘기는 중에는 예외: `dispatching`).
- 테스트: 옛 UnifiedMatchTest, 새 MixedQueueTest(가짜 두 소스: 순서, 끝 감지, 반복, 대체 재생, 다른 재생이 끄는 것), 동작 검사에 만들기·추가·재생.
- 위험: Spotify 한 곡 재생의 끝 감지가 SDK 상태에 기대므로 Spotify 자동 재생이 다음 곡을 먼저 틀 수 있음(옛 앱은 한 곡 URI 재생이라 멈춤). Next `SpotifyPlayback`의 "기기가 없으면 최대 8초 기다림", "반복 1곡 안전장치"와 부딪히지 않는지 확인. 실기 확인 항목.

**3.3 Spotify로 묶어 보내기**
- 옛 위치: `O/SpotifySync.kt`(396줄, 거의 그대로 옮길 수 있음), 설정 `O/Settings.java:142–170`, 테스트 `SpotifySyncTest`.
- 값: 20개가 쌓이면(`THRESHOLD`) 또는 가장 오래된 것이 1시간 지났으면(앱을 열고 닫을 때 확인) 보냄. 좋아요 40개씩 `PUT/DELETE /me/library`, 플레이리스트 곡 100개씩 `POST /playlists/{id}/items`. 앱 플레이리스트는 처음 보낼 때 같은 이름의 Spotify 플레이리스트를 만들고(그 안의 Spotify 곡 전부) 그 뒤로는 추가분만. "sp:<id>"로 고른 Spotify 플레이리스트에는 곡만. 로컬 파일 곡은 보내지 않음. 429·한도면 멈추고 다음에. 저장 `files/spotify_sync_v1.json`. 스위치를 처음 켜면(또는 다시 켜면) 이미 있는 것들을 한 번 채워 넣음(`backfill`).
- 설정 > Spotify 계정: 스위치 `sync_toggle`(기본 켬), "지금 보내기" 줄(대기 n개 / 보낼 것 없음, 결과 토스트: 보냄 n·남음 n, 한도면 남은 시간), 설명 `sync_note`.
- Next: `N/spotify/SpotifySync.kt`, API는 `SpotifyBrowse.change`. 플레이리스트 수정 권한(scope)이 Next 로그인에 들어 있는지 `SpotifyAuth`에서 확인(옛 `pl_relogin_scope` 안내 포함).
- 좋아요: 앱 좋아요(＋)의 추가·취소가 `SpotifySync.liked`로 대기열에 들어감(Spotify 곡만). ♡의 대기는 3.1의 것으로 따로(옛 앱도 따로였음). 같은 곡이 두 길에 다 걸려도 `PUT /me/library`는 여러 번 보내도 결과가 같음.

### P4 가사 1

**4.1 싱크 값 저장**: `SirenApp.lyricOffsets`(메모리)를 곡별 저장으로(옛 키 `lyr_off_<id>`, ±60초 한도). "가사 여기서 시작"으로 정한 값도 같이. 옛 `LyricsSync`의 속도·기준점 도구는 0.20.0 화면에 나오지 않으므로 옮기지 않음.

**4.2 원어 제목 찾기**
- 옛 위치: `O/LyricsTitle.kt`(162줄), 쓰는 곳: 나무위키(`O/Lyrics.java:1518–1532`), 웹 검색(`O/LyricsWeb.kt:173, 244, 507`), 유튜브(`O/LyricsYouTube.kt:191`), 영상 읽기(`O/LyricsVideoOcr.kt:231, 333`), 직접 연결 검색어(`O/LyricsPick.kt:534`). 테스트는 `LyricsL1Test`·`LyricsGeniusTest` 안.
- 동작: 제목이 라틴 문자뿐일 때 한 번 찾음: 1) Genius의 "原題 (Romanized)" 2) NetEase → QQ에서 같은 아티스트의 가나·한자 제목 중 읽기가 같거나(`readsSame`: 둘 다 한글 발음으로 바꿔 비교) 길이가 2초 안(`SAME_MS`). 저장 `files/lyrics_titles.json`, 못 찾으면 14일 뒤 다시.
- Next: `N/lyrics/LyricsTitle.kt`. 넣는 자리: `Namuwiki`, `WebSearch`, `YouTube`, `VideoOcr`(253행에 `val alt: String? = null` 자리가 이미 있음), `LyricsLink.defaultQuery`. 가사 캐시 비우기 버튼이 이것도 비움. 설정 백업에 포함.

**4.3 다른 버전 가사 (빌려 온 싱크)**
- 옛 위치: 찾기 `O/LyricsSearch.kt:297–340` `loose`(키 `lyr_loose`, 기본 켬), 시간 맞추기 `O/LyricsBorrow.kt`(186줄), 부르는 곳 `O/Lyrics.java:654–708, 827–832`, 화면 `O/NowPlaying.java:13267–13276, 14226–14245`, 테스트 `LyricsBorrowTest`.
- 동작: 같은 길이의 가사가 없으면 길이와 상관없이 같은 곡의 다른 버전 가사를 가져옴(노래방·연주곡 제목은 제외). 길이가 4.5초 넘게 다르면 "느슨한" 가사로 표시. 첫 줄을 이 녹음의 노래 시작으로 추정한 곳에 옮김: 늘어난 길이의 절반만큼, 최대 10초(`GUESS_SHARE` 2, `GUESS_MAX_MS`). 사용자가 "가사 여기서 시작"을 누르면 그 위치 − 250ms(`REACTION_MS`)가 시작점으로 곡별 저장(`lyr_borrow_<id>`), "추정 시작점으로" 메뉴로 되돌림. 줄 간격: 배속 버전(sped up, slowed, nightcore, 배속 등)은 길이 비율, 그 밖은 두 템포가 다 알려져 있고 2% 이상 다르면 템포 비율(2.7의 `forVersion`). 가사 맨 위에 "시간이 대략 맞춰진 가사" 안내 줄.
- Next: `N/lyrics/Loose.kt`(찾기: `SyncPick`의 길이 묶음 규칙과 맞춤), `N/lyrics/LyricsBorrow.kt`. `Lyrics`에 `loose`, `srcBpm` 필드와 디스크 저장. Next에 이미 있는 "지금 시작" 칩(길이 차 4.5초 초과)과 Aa 메뉴 "가사 여기서 시작"이 느슨한 가사에서는 Borrow의 시작점을 씀. 가사 설정에 스위치.
- 테스트: 옛 LyricsBorrowTest 전부.

**4.4 가사 편집**
- 옛 위치: `O/LyricsEdit.kt`(251줄), Aa 메뉴 `O/NowPlaying.java:13283`, 테스트 `UpstreamA1Test` 안.
- 동작: 편집기는 저장해 둔 가사 또는 지금 보이는 가사로 시작. `[mm:ss.xx] 줄`이 하나라도 있으면 싱크 가사(시간 없는 줄은 뺌), `원문 || 번역`으로 번역 줄. .lrc/.txt 파일 불러오기, 제공처 하나의 가사를 틀로 불러오기(NetEase, LRCLIB, QQ, Kugou, 나무위키). 저장하면 직접 고른 가사(제공처 "local")가 되어 모든 온라인 가사보다 우선, 삭제하면 자동으로 돌아감. 입력 중 줄 수·싱크 여부 표시.
- Next: `N/lyrics/LyricsEdit.kt`(parse/toText) + `N/browse/LyricsEditSheet.kt`. 저장은 `LyricsPins`(직접 연결과 같은 저장소, provider "local"). Aa 메뉴에 "가사 편집"/"저장한 가사 편집". 출처 시트는 "직접 쓴 가사"(`lyrics_local_label`).

**4.5 가사 공유 카드**
- 옛 위치: `O/LyricsCard.kt`(170줄), 고르는 창 `O/NowPlaying.java:10555–10572`, `O/ShareProvider.kt`.
- 동작: Aa 메뉴 "가사 공유" → 지금 줄 2줄 앞부터 10줄까지 목록 → 고른 줄부터 최대 4줄(`MAX_LINES`)을 1080px 폭 그림으로(커버, 제목, 아티스트, 커버 색을 어둡게 한 배경, 여백 84px) → 공유 시트. 곡 링크 공유(`shareLink`, open.spotify.com 주소)는 Next 곡 메뉴에 이미 있음.
- Next: `N/lyrics/LyricsCard.kt`, 파일 공유는 Next에 FileProvider가 있는지 확인하고 없으면 옛 `ShareProvider`를 옮김(피드백의 공유 대체 경로와 같이 씀).

### P5 가사 2

**5.1 기계 번역**
- 옛 위치: `O/LyricsTranslate.java`(366줄), `O/LocalTranslate.kt`(줄별 언어), `O/LyricsTransMemory.kt`(98줄), 설정 `O/Settings.java:1048–1095`, 부르는 곳 `O/Lyrics.java:802`.
- 동작: 기본 끔(`lyr_mt_engine` = off). 엔진: 기기 내 번역(android.view.translation, 안드로이드 12+, 기기에 서비스가 있을 때만), DeepL, Google Cloud Translation, Papago(NAVER Cloud). 자체 번역이 없는 줄만, 앱 언어(ko/ja, 그 밖은 en)로, 이미 그 언어인 줄은 건너뜀. 줄마다 언어를 판별해(일본 곡의 영어 줄은 영어로) 묶음별로 보냄. 번역된 줄은 "기계 번역"으로 표시. 번역 기억: `files/lyrics_trans_mem.json`, 엔진·대상 언어·원문이 키, 최대 6000줄, 가사 캐시를 비워도 남고 "가사 캐시 비우기" 버튼만 비움.
- 키: DeepL 키, Google 키, Papago ID·Secret. 옛 앱도 `SecureVault`에 둠(`O/LyricsTranslate.java:237`), Next도 SecureVault에만. 각 키는 해당 서비스의 공식 https 호스트로만 보냄(호스트 고정).
- Next: `N/lyrics/Translate.kt`, `TransMemory.kt`. `Fill`이 끝난 뒤(자체 번역·웹 번역이 없을 때만) 적용, `Lyrics`에 `transBy`(엔진 이름) 필드. 가사 설정에 "기계 번역" 묶음(엔진 고르기, 엔진별 키 줄, 기기에 서비스가 없으면 안내 `mt_device_unavailable`, 설명 `mt_note`). 출처 시트에 "번역: 기계 번역(엔진)". 영상 읽기 규칙 "번역이 있는 가사에는 올리지 않음"은 기계 번역 줄은 번역이 없는 것으로 봄(옛 `allTranslated`·`transEngine` 판정 그대로 확인).
- 테스트: 줄별 언어, 이미 번역된 줄 건너뜀, 번역 기억(용량, 비우기), 키가 없으면 보내지 않음, 호스트 고정.

**5.2 좋아요 곡 미리 준비**
- 옛 위치: `O/Pregen.kt`(631줄), `O/PregenGaps.kt`, 설정 `O/Settings.java:1252–1325`(저장공간 페이지), 테스트 `PregenTest`.
- 동작: Spotify 좋아요 곡(최신 순, 최대 3000곡)마다 가사 찾기(번역·발음·영상 읽기 포함)와 커버 받기·미러 만들기를 백그라운드에서. JobScheduler(라이브러리 없음): 요금제 없는 네트워크, 배터리 낮지 않음, 기본은 충전 중에만(`pregen_charging`). 설정에서 "지금 실행"/"중지". 가사 4곡 동시(`WORKERS`), 미러 2개 동시. 진행 알림(n / 전체, 지금 곡), 설정에 진행률과 "가사 n · 미러 n", 빠진 것 목록(가사 없음, 싱크 없음, 번역 없음). 상태 `files/pregen/state.json`(멈췄다가 이어감), 가사 없는 곡은 7일 뒤 다시. 미러는 따로 보관하고 400MB 한도.
- Next에서 달라지는 것: 미러가 곡마다 한 장(`MirrorCanvas.Sheet`, 창 크기와 무관)이라 옛 "이 기기의 미러 크기 기억"(`noteMirror`, `shapesOf`)과 커버 확장은 필요 없음. `TrackArtStore`의 디스크 캐시는 120장 한도(`MAX_SHEETS`)이고 cacheDir이라 좋아요 곡용 보관소를 따로 둠(`files/mirrors_liked/`, 옛 `likedDir`, 400MB 한도).
- Next: `N/pregen/Pregen.kt` + JobService(매니페스트 선언, `BIND_JOB_SERVICE`), 가사는 `LyricsStore`와 같은 찾기 길을 화면 없이 부름, 설정 > 저장공간에 옛 줄들. 좋아요 목록은 `SpotifyBrowse`의 `/me/tracks` 페이지(저장된 답 우선, 한도에 걸렸으면 멈춤 `STOP_LIST`).
- 위험: API 요청 수(좋아요 목록 페이지), 배터리(영상 읽기 포함: 0.0.8의 충전 중·Wi-Fi 규칙을 그대로 따름), 알림 채널 추가.

### P6 Spotify

**6.1 웹 플레이어 대체 경로**
- 옛 위치: `O/SpotifyOpen.kt`(577줄), `O/SpotifyOpenMap.kt`(618줄), 끼우는 곳 `O/Spotify.java:786–860`, 곡 라디오 `O/SpotifyRadio.kt`, 설정 `O/Settings.java:118–135`, 자가 진단 `O/SelfTest.kt:866–920`, 테스트 `SpotifyOpenMapTest`, `WebApiGapsTest`.
- 동작: 숨은 WebView에서 open.spotify.com을 열고, 그 페이지가 스스로 쓰는 조회(`api-partner.spotify.com/pathfinder/v2/query`, 저장된 해시)를 페이지에게 보내게 해 답을 개발자 API 모양으로 바꿈. 페이지의 토큰은 페이지 밖으로 나오지 않음. 답은 브리지 nonce가 맞을 때만 받음. 동시에 2개, 10분 안 쓰면 페이지를 내림. 해시는 페이지가 실제로 쓴 것을 배워 저장(`open_hash_<op>`), 기본 해시 7개.
- 다루는 경로: 아티스트(프로필, 인기 곡, 관련 아티스트, 앨범), 앨범과 곡 목록, 검색(곡·아티스트·앨범·플레이리스트 등), 공개 플레이리스트. 웹 플레이어에 로그인했으면 `/me/tracks`, `/me/playlists`, `/me/albums`, `/me/following`. 읽기만(저장·팔로우·재생은 개발자 API).
- 쓰는 순서(12-02 "api 호출은 중요한거에만"): 웹이 답할 수 있는 경로는 웹에 먼저 짧게 묻고, 안 되면 개발자 API, 429면 웹에 다시(길게), 그것도 안 되면 보관본.
- 로그인: Spotify 로그인 페이지를 앱 안 창에서(`accounts.spotify.com/login?continue=open.spotify.com`), 이동 허용 목록 `allowedInSignIn`. 설정 > Spotify 계정: 스위치 `spotify_open_fallback`(기본 켬), 웹 플레이어 로그인/로그아웃 줄, 설명 `open_fallback_note`.
- 같이 오는 것: 곡 라디오(`spclient.wg.spotify.com/inspiredby-mix/v2/seed_to_playlist/`, 지금 Next는 아티스트 라디오로 대신함), 아티스트 페이지의 진짜 인기 곡·관련 아티스트·소개(`/artists/{id}/overview`, `Spotify.callWeb`).
- Next: `N/spotify/SpotifyOpen.kt`, `SpotifyOpenMap.kt`. 끼우는 곳은 `N/spotify/SpotifyBrowse.kt:97` `get()` 한 곳. `SpotifyApi.isAllowedApiUrl`(개발자 API 토큰은 api.spotify.com에만)은 건드리지 않음: 웹 경로는 토큰을 다루지 않고 페이지가 보냄. 1.1의 "요청 한도에 걸렸을 때" 줄을 켬. 자가 진단에 옛 점검 3개(대체 경로, 앨범 한 장, 로그인했으면 보관함).
- 테스트: 옛 SpotifyOpenMapTest 전부(모양 바꾸기), 순서 테스트(가짜 웹: 먼저 웹, 429 뒤 웹, 둘 다 실패면 보관본), 이동 허용 목록, nonce.
- 위험: 비공식 경로라 Spotify가 페이지를 바꾸면 깨짐(해시 학습과 `sane` 검사로 틀린 답은 버림. 깨져도 개발자 API로 돌아감). WebView 하나가 메모리를 씀(10분 뒤 내림). 재생용 숨은 WebView(`SpotifyWebDevice`)와 쿠키 저장소를 같이 쓰므로 로그아웃이 재생에 영향이 없는지 확인. 약관 문제는 사용자가 12-01에 지인 알파 범위에서 감수하기로 함.

**6.2 알림으로 상태 읽기 (하지 않음: 사용자 12-06 "넣지 않음". 아래는 기록용)**
- 옛 위치: `O/SpotifySession.kt`(164줄), 매니페스트의 NotificationListenerService. Next에서 지운 커밋 e3cbbe0d를 되돌리면 대부분 돌아옴(`SpotifyAppSession`, 설정 줄 "Spotify 앱 따라가기", 테스트 3개).
- "테스트 빌드에만"이면 Gradle에서 빌드 종류별 매니페스트로 서비스 선언을 나눔(알파 패키지 `io.github.ihaival.siren`에는 선언 자체가 없게).

## 6. 위험 요약

| 위험 | 묶음 | 대응 |
|---|---|---|
| 크로스페이드·갭리스가 기기마다 끊김 | P2 | 실기 확인 항목, 문제면 해당 스위치 기본값은 옛 값 유지(크로스페이드 0, 갭리스 켬) |
| 섞인 대기열에서 Spotify 곡의 끝을 놓치거나 Spotify가 다음 곡을 스스로 틂 | P3 | 가짜 SDK 상태로 테스트, 실기 확인 |
| 묶어 보내기의 플레이리스트 권한 부족 | P3 | 로그인 scope 확인, 부족하면 다시 로그인 안내(옛 문구) |
| 미리 준비가 요청 한도·배터리를 씀 | P5 | 옛 조건(요금제 없는 네트워크, 충전 중) 그대로, 한도에 걸리면 멈춤 |
| 번역 키 유출 | P5 | SecureVault, 호스트 고정, 로그·자가 진단에 넣지 않음(scrub 테스트) |
| 웹 플레이어 경로가 깨짐 | P6 | 틀린 답 버리기, 개발자 API로 복귀, 자가 진단 점검 |
| Play Protect 설치 차단 | P6 | Q1 답 전에는 넣지 않음 |
| 실제 APK 확인 수단(Ally 에뮬레이터)이 지금 닿지 않음 | 전부 | 묶음마다 "실기 확인 항목" 목록을 배포 글에 넣어 사용자에게 요청 |

## 7. 묶음마다 끝낼 때

1. 단위 테스트와 동작 검사 전체를 로컬에서 한 번(푸시 전).
2. PROGRESS에 표(항목, 커밋, 한 것, 검사), 0.20.0과 다른 점, 바꾼 테스트 기대값, 옮기지 않은 것.
3. 테스트용 빌드 전달 글: 바뀐 것, 해 볼 것, [실기] 확인 항목.
