# Siren

**폴드와 태블릿에 맞춘 안드로이드 음악 앱.** Spotify, YouTube Music, 폰과 집 서버에 있는 음악을 한 앱에서 듣고,
펼친 화면에서는 둘러보기와 플레이어를 나란히 씁니다. 싱크 가사와 한국어 번역·발음을 여러 곳에서 찾아 붙여 줍니다.

[**최신 버전 받기 →**](https://github.com/IHAIVAL/siren/releases/latest) · Android 12 이상 · 한국어 / English / 日本語

<img src="docs/readme/split-canvas.jpg" width="49%" alt="펼친 화면: 홈과 Canvas 영상 플레이어"> <img src="docs/readme/full-canvas-hero.jpg" width="49%" alt="전체 화면을 채우는 Canvas 영상과 가사">

<sub>갤럭시 Z 폴드 펼친 화면. 왼쪽 사진은 둘러보기와 플레이어를 나란히 연 모습이고, 가운데 손잡이를 끌면 오른쪽 사진처럼 플레이어가 전체 화면이 됩니다.</sub>

> 아는 분들께 돌리는 개인 프로젝트이고, Spotify · Google(YouTube) · Apple과 관계없는 비공식 앱입니다.

---

## 음악 소스

| 소스 | 하는 일 |
|---|---|
| **Spotify** | Spotify 앱 없이 Siren 안에서 재생(Premium 필요), 보관함 · 플레이리스트 · 좋아요, Connect 기기로 보내기 |
| **YouTube Music** | 로그인해서 홈 · 보관함 · 라디오, 바로 재생. 파일로 저장하지 않아요 |
| **내 기기 음악** | 폰에 있는 음악 파일 재생. FLAC 등 원본 음질 표시 |
| **음악 서버** (시험 중) | PC 공유 폴더와 NAS(SMB), WebDAV, FTP의 음악을 내 기기 음악에서 함께 재생. **기기에 저장**해 두면 서버가 꺼져 있어도 들을 수 있어요 |

### 통합 모드

내 기기 음악, Spotify, YouTube Music을 한 화면에 모아 봐요. 화면 위쪽의 프로필 사진을 누르고 **통합**을 고르면 켜지고, 한 서비스만 따로 볼 수도 있어요.

- 홈, 탐색, 보관함, 좋아요, 플레이리스트, 앨범, 아티스트가 합쳐져요. 같은 곡은 한 줄로 나오고, 어디에 있는 곡인지 옆에 표시돼요.
- 여러 서비스의 곡을 한 대기열에 섞어도 이어서 재생돼요.
- 같은 곡이 여러 곳에 있으면 내가 정한 **재생 우선순위**대로 골라요. 곡 메뉴의 **다른 소스로 재생**으로 그 곡만 바꿀 수도 있어요.

### 함께 쓰는 기능

- **공용 플레이리스트**: Spotify, YouTube Music, 내 기기 곡을 한 목록에 섞어 담아요. 쓰던 플레이리스트를 **공용으로 가져오기**로 복사해 와도 돼요.
- **폴백 모드**: Spotify에서 재생할 수 없는 곡만 YouTube Music의 같은 곡으로 대신 틀어 줘요. 목록은 Spotify 그대로예요.

## 플레이어

<img src="docs/readme/player-video-cover.jpg" width="49%" alt="전체 화면 플레이어: 영상 커버"> <img src="docs/readme/phone-canvas.jpg" width="24%" alt="커버 화면 플레이어"> <img src="docs/readme/phone-motion.jpg" width="24%" alt="움직이는 앨범 커버">

<sub>조작부 뒤에 유리 판을 켠 모습이에요. 처음에는 맨 위 사진처럼 글자와 버튼만 나와요.</sub>

- **Canvas와 움직이는 커버**: Spotify 곡의 짧은 반복 영상(Canvas)을 커버 자리에 띄우고, 영상이 없으면 Apple Music의 움직이는 앨범 커버를 소리 없이 틀어 줘요. Wi-Fi에서만 / 항상 / 끔을 고를 수 있어요.
- **커버를 이어 그리는 배경**: 커버 둘레를 비춰 늘린 배경이 화면을 채우고, 곡이 바뀌면 커버 · 배경 · 조작부 색이 함께 넘어가요.
- **어느 화면에서나 같은 플레이어**: 폰, 폴드 커버 화면, 펼친 화면, 가로 화면, 태블릿. 접고 펼쳐도 보던 곳에서 이어져요.
- **대기열 · 곡 정보 · 가사**: 폰에서는 대기열과 곡 정보를 열어도 커버와 지금 가사가 위에 보여요. 태블릿에서는 셋 가운데 둘을 플레이어 옆에 함께 열 수 있어요. 커버를 꾹 누르면 앨범 수록곡이 나와요.
- **소리 나가는 곳**: Spotify Connect 기기, 블루투스, 이 휴대폰, 내 Siren 기기를 한 목록에서 골라요. 묻지 않고 재생을 다른 기기로 옮기지 않아요.

## 가사

<img src="docs/readme/lyrics-replica.jpg" width="41%" alt="가로 화면: 단어 싱크 가사와 번역"> <img src="docs/readme/lyrics-hero.jpg" width="41%" alt="가로 화면: 가사와 한국어 번역"> <img src="docs/readme/phone-lyrics.jpg" width="14%" alt="커버 화면 가사">

- **단어 단위로 밝아지는 싱크 가사**를 먼저 찾고, 없으면 줄 단위 싱크 가사를 붙여요(Apple Music, NetEase, LRCLIB, QQ Music 등).
- **한국어 번역과 발음**: yure.me · 티스토리 · 나무위키 · 블로그 같은 웹 페이지와 유튜브 자막에서 가사 줄에 가장 잘 맞는 번역을 골라 붙여요. 일본어 곡은 Sing을 켜면 한글 발음도 나와요. 기계 번역은 처음에 꺼져 있고, 원하면 켤 수 있어요.
- **듀엣 가사**: 둘이 부르는 곡은 부르는 사람에 따라 왼쪽과 오른쪽으로 나뉘고, 뒤에서 함께 부르는 부분은 그 아래에 작게 나와요(가사에 그 정보가 있는 곡만).
- **가사 공유**: 고른 줄부터 몇 줄을 커버와 함께 그림 한 장으로 만들어 보내요(Aa > 가사 공유).
- 줄을 눌러 그 위치로 이동하고, 글자 크기와 가사 시작 위치를 맞춰요. 틀린 가사는 Aa > **가사 직접 연결**에서 바꿔요. 어디서 가져온 가사 · 번역인지도 볼 수 있어요.

## 둘러보기와 검색

<img src="docs/readme/split-dark.jpg" width="49%" alt="펼친 화면: 홈과 단어 싱크 가사"> <img src="docs/readme/artist.jpg" width="23%" alt="아티스트 페이지">

- **홈**: 최근 재생, 오늘의 추천, 최신 음악. 어떤 줄을 어떤 순서로 볼지 설정에서 정해요.
- **검색**: 입력하는 동안에는 결과가 한 줄씩 나오고, 검색을 누르면 가장 잘 맞는 결과가 큰 카드로 나와서 바로 재생할 수 있어요. **전체**는 내 기기, Spotify, YouTube Music 가운데 연결한 곳을 한 번에 찾고, 같은 곡은 한 줄로 합쳐요.
- **아티스트 · 앨범 페이지**: 큰 사진과 로고, 앨범 색 배경, 앨범 소개, 움직이는 커버.

## 내 기기끼리: Siren 링크

- 폰, 폴드, 태블릿에 깔린 Siren을 6자리 코드로 한 번 연결해 두면, **같은 Wi-Fi**에서 재생을 주고받아요. 서버를 거치지 않고, 주고받는 내용은 암호화돼요.
- 출력 기기 목록에서 다른 기기를 고르면 듣던 곡이 같은 위치부터 이어지고, 이 기기는 리모컨이 돼요.
- 공용 플레이리스트, 앱 좋아요, 직접 연결한 가사와 싱크 보정, 음악 서버 목록이 기기끼리 같아져요. 서버 비밀번호는 보내지 않아요.

## 꾸미기

<img src="docs/readme/widgets.jpg" width="24%" alt="홈 화면 위젯: 카드 모양과 한 줄 막대 모양">

- **디자인 고르기**: 색, 플레이어 모양(글자만 / 유리 판 / 유리 판 + 커버 빛), 하단바를 그림을 보면서 골라요. 첫 안내와 설정에 있어요.
- **커버 편집**: 내 사진이나 영상을 곡이나 앨범의 커버로 넣어요. 세로 사진은 펼친 화면용과 커버 화면용을 따로 자를 수 있어요.
- **홈 화면 위젯**: 위젯 하나가 크기에 따라 한 줄 막대, 정사각형, 가사와 이어서 재생이 있는 카드로 바뀌어요. 바탕 색과 불투명도, 커버와 버튼 모양도 골라요.

## 그 밖에

- **소리**: 크로스페이드, 갭리스, ReplayGain, 휴대폰 이퀄라이저 열기, 슬립 타이머. **신호 경로 확인**에서 지금 곡이 어떤 음질로 어디를 거쳐 나가는지 볼 수 있어요.
- **잠금 화면 가사**: 지금 부르는 가사 한 줄을 잠금 화면에 띄울 수 있어요(처음에는 꺼짐).
- **기록**: 많이 들은 곡과 아티스트를 모은 리캡, Last.fm · ListenBrainz 스크로블.
- **앱 안 업데이트**: 새 버전이 나오면 알려 주고, 패키지와 서명을 확인한 뒤 설치해요.
- **백업**: 설정과 가사를 파일로 저장하고 불러와요. 로그인과 API 키는 파일에 넣지 않아요.
- **자가 진단 · 의견 보내기**: 직접 눌러야 보내요. 보낸 내용(폰 모델, 앱 버전, 듣던 곡, 앱 화면 사진 등)은 누구나 볼 수 있는 이 GitHub 저장소에 올라가요. 비밀번호 · 로그인 정보 · 계정 이름은 빠져요.

---

## 설치

1. [Releases](https://github.com/IHAIVAL/siren/releases/latest)에서 `siren-<버전>.apk`를 받아 엽니다. 처음이면 "알 수 없는 앱 설치"를 허용해 주세요.
2. 앱을 처음 열면 나오는 안내를 따라 쓸 서비스를 연결합니다. 폰에 있는 음악은 로그인하지 않아도 바로 들을 수 있어요.
   - **Spotify**: 한 사람당 하나씩 **Spotify 개발자 앱**을 만들어 Client ID를 넣는 방식이에요(5분쯤, 안내 화면에 순서가 나와요). 웹 플레이어 로그인도 같이 해 주세요.
   - **YouTube Music**: 안내 화면이나 설정 > 계정에서 로그인합니다. 폴백 모드를 쓸 때도 필요해요.
3. 그다음부터는 앱이 새 버전을 알려 줍니다.

지원 기기: Android 12 이상, 64비트 ARM(arm64-v8a). 폴드 · 태블릿에 맞췄지만 일반 폰에서도 씁니다. 재생 중에 블루투스와 휴대폰 스피커를 앱 안에서 바꾸는 기능은 Android 14부터 돼요.

## 알려진 제한

- Spotify 개발자 앱은 요청 수가 정해져 있어서, 많이 쓰면 몇 시간 동안 일부 화면이 늦게 뜰 수 있어요.
- YouTube Music, Spotify 웹 플레이어, Apple Music 가사 · 움직이는 커버는 공식 API가 아닌 방식이라 상대 쪽이 바뀌면 멈출 수 있어요.
- 웹에서 가사 · 번역 찾기는 검색 사이트가 막으면 실패할 수 있어요. 그럴 땐 Aa > **가사 직접 연결**을 써 주세요.
- 음악 서버는 아직 실제 NAS로는 써 보지 못했어요. 안 되면 설정 > 의견·문제 보내기로 알려 주세요.

## 빌드

JDK 21, Android SDK, [rustup](https://rustup.rs)이 필요합니다. 나머지(고정한 Rust 버전, NDK, CMake, cargo-ndk)는 없으면 첫 빌드가 받습니다.
앱 모듈은 `next/`, 화면 코드는 `ui/`, 재생 · 가사 찾기 · 저장 같은 화면이 아닌 부분은 `core/`(Rust)에 있어요.

```
./gradlew :next:assembleDebug        # 테스트용 APK "Siren (테스트)", 정식 앱과 같이 설치됨
./gradlew :next:testDebugUnitTest    # 단위 테스트
```

릴리스 APK는 GitHub Actions(`.github/workflows/next-release.yml`)에서 서명해 만듭니다. 서명 키는 저장소에 없습니다.

## 라이선스

이 저장소의 소스 코드는 MIT입니다([`LICENSE`](LICENSE)).
초기 코드와 Spotify Connect 처리 등 일부는 [Prism](https://github.com/Bundelldebug/prism-music-android)(MIT)에서 가져왔고, 원 저작권 고지는 `LICENSE`에 함께 있습니다.

배포 APK에는 YouTube Music 재생에 쓰는 [InnerTubeX](https://github.com/MetrolistGroup/innertubex)(GPL-3.0)와 거기에 딸린 [QuackJS](https://github.com/MetrolistGroup/quackjs)(GPL-3.0)가 들어 있어서, **APK 전체는 GPL-3.0 조건을 따릅니다**. 소스는 이 저장소와 두 라이브러리의 저장소에 모두 공개돼 있어요.

그 밖에 쓰는 주요 라이브러리입니다. 버전과 고지까지 담은 전체 목록은 앱의 설정 > 정보 > **오픈소스 라이선스**에 있어요.

| 쓰는 곳 | 라이브러리 |
|---|---|
| 가사 화면 | [Accompanist Lyrics UI](https://github.com/6xingyv/accompanist-lyrics-ui)(Apache-2.0, 고쳐서 `next/vendor/lyrics-ui`에 둠) |
| 음악 파일 재생 | [Symphonia](https://github.com/pdeljanov/Symphonia)(MPL-2.0), [libopus](https://opus-codec.org)(BSD-3-Clause), [symphonia-adapter-libopus](https://crates.io/crates/symphonia-adapter-libopus)(MIT/Apache-2.0), [rubato](https://github.com/HEnquist/rubato)(MIT/Apache-2.0) |
| 음악 서버(SMB) | [smbj](https://github.com/hierynomus/smbj)(Apache-2.0) |
| Rust 코어 연결 | [UniFFI](https://github.com/mozilla/uniffi-rs)(MPL-2.0), [JNA](https://github.com/java-native-access/jna)(Apache-2.0) |
| 글과 가사 파일 읽기 | [regex](https://github.com/rust-lang/regex)와 [unicode-normalization](https://github.com/unicode-rs/unicode-normalization)(둘 다 MIT/Apache-2.0), [quick-xml](https://github.com/tafia/quick-xml)(MIT) |

Spotify는 Spotify AB, YouTube Music은 Google LLC, Apple Music은 Apple Inc.의 상표입니다.

만든 사람: [IHAIVAL](https://github.com/IHAIVAL)
