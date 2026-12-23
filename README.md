# Siren

**폴드와 태블릿에 맞춘 안드로이드 음악 앱.** Spotify, YouTube Music, 폰에 있는 음악을 한 앱에서 듣고,
펼친 화면에서는 둘러보기와 플레이어를 나란히 씁니다. 싱크 가사와 한국어 번역·발음을 여러 곳에서 찾아 붙여 줍니다.

[**최신 버전 받기 →**](https://github.com/IHAIVAL/siren/releases/latest) · Android 12 이상 · 한국어 / English / 日本語

<img src="docs/readme/split-dark.jpg" width="49%" alt="펼친 화면: 홈과 단어 싱크 가사"> <img src="docs/readme/split-light.jpg" width="49%" alt="펼친 화면: 홈과 플레이어">

<sub>갤럭시 Z 폴드 펼친 화면. 왼쪽은 둘러보기, 오른쪽은 플레이어예요. 가운데 손잡이를 끌면 플레이어가 전체 화면이 됩니다.</sub>

> 아는 분들께 돌리는 개인 프로젝트이고, Spotify · Google(YouTube) · Apple과 관계없는 비공식 앱입니다.

---

## 플레이어

<img src="docs/readme/player-video-cover.jpg" width="49%" alt="전체 화면 플레이어: 영상 커버"> <img src="docs/readme/phone-canvas.jpg" width="24%" alt="커버 화면 플레이어"> <img src="docs/readme/phone-motion.jpg" width="24%" alt="움직이는 앨범 커버">

- **Canvas와 움직이는 커버**: Spotify 곡의 짧은 반복 영상(Canvas)을 커버 자리에 띄우고, 영상이 없으면 Apple Music의 움직이는 앨범 커버를 소리 없이 틀어 줘요. Wi-Fi에서만 / 항상 / 끔을 고를 수 있어요.
- **커버를 이어 그리는 배경**: 커버 둘레를 비춰 늘린 배경과 커버 색으로 빛나는 플래토(재생 조작부). 곡이 바뀌면 커버·배경·조작부 색이 한꺼번에 넘어가요.
- **어느 화면에서나 같은 플레이어**: 폰, 폴드 커버 화면, 펼친 화면, 가로 화면, 태블릿. 접고 펼쳐도 듣던 화면이 이어져요.
- **다음 재생 · 곡 정보 · 가사**를 옆 칸으로 열어요. 태블릿에서는 세 칸을 나란히 펼칠 수 있어요.
- **소리 나가는 곳**: Spotify Connect 기기, 블루투스, 이 휴대폰을 한 목록에서 골라요. 고른 기기로만 보내고, 묻지 않고 재생을 옮기지 않아요.

## 가사

<img src="docs/readme/lyrics-replica.jpg" width="49%" alt="가로 화면: 단어 싱크 가사와 번역"> <img src="docs/readme/lyrics-hero.jpg" width="49%" alt="가로 화면: 가사와 한국어 번역">

<img src="docs/readme/phone-lyrics.jpg" width="24%" alt="커버 화면 가사">

- **단어 단위로 밝아지는 싱크 가사**를 먼저 찾고, 없으면 줄 단위 싱크 가사를 붙여요(Apple Music, LRCLIB, NetEase, QQ 등).
- **한국어 번역과 발음**: 블로그·yure.me·티스토리·나무위키 등 웹에서 가사 줄에 가장 잘 맞는 번역을 골라 붙여요. 일본어 곡은 Sing을 켜면 한글 발음도 나와요.
- 줄을 눌러 그 위치로 이동, 글자 크기 조절, 가사 시작 위치 맞추기, 직접 찾아 연결하기.
- 가사를 열면 조작부가 잠시 뒤 사라지고 가사만 남아요. 화면을 누르면 다시 나와요.
- 어디서 가져온 가사·번역인지 아래에 출처가 표시돼요.

## 둘러보기

<img src="docs/readme/artist.jpg" width="24%" alt="가수 페이지"> <img src="docs/readme/search.jpg" width="24%" alt="검색"> <img src="docs/readme/shared-playlist.jpg" width="24%" alt="소스가 섞인 공용 플레이리스트">

- **홈**: 최근 재생, 오늘의 추천, Spotify Wrapped 바로가기. 최근 재생은 지금 듣는 재생목록·앨범이 바로 맨 앞에 와요.
- **검색**: 전체 · 내 기기 · Spotify · YouTube Music 중에서 골라 찾고, 치는 동안 상위 결과를 바로 보여 줘요.
- **가수 · 앨범 페이지**: 큰 사진과 로고, 앨범 색 배경, 앨범 소개(에디터 노트), 움직이는 커버.
- **공용 플레이리스트**: Spotify, YouTube Music, 내 기기 곡을 한 목록에 섞어 담고, 커버도 바꿀 수 있어요.

## 음악 소스

| 소스 | 하는 일 |
|---|---|
| **Spotify** | Spotify 앱 없이 Siren 안에서 재생(Premium 필요), 보관함 · 재생목록 · 좋아요, Connect 기기로 보내기 |
| **YouTube Music** | 로그인해서 홈 · 보관함 · 라디오, 바로 재생. 파일로 저장하지 않아요 |
| **내 기기 음악** | 폰에 있는 음악 파일 재생. FLAC 등 원본 음질 표시 |
| **폴백 모드** | Spotify에서 재생할 수 없는 곡만 YouTube Music의 같은 곡으로 대신 틀어 줘요(목록은 Spotify 그대로) |

## 그 밖에

<img src="docs/readme/widgets.jpg" width="24%" alt="홈 화면 위젯: 카드 위젯과 4×1 바 위젯">

- **홈 화면 위젯**: 큰 커버에 가사 · 다음 재생 버튼까지 있는 카드 위젯, 한 줄짜리 4×1 바 위젯.
- **잠금 화면 가사**: 지금 부르는 가사 한 줄을 잠금 화면에 띄울 수 있어요(기본 꺼짐).
- **소리**: 크로스페이드, 갭리스, ReplayGain, 휴대폰 기본 이퀄라이저 연결, 수면 타이머.
- **앱 안 업데이트**: 새 버전이 나오면 알려 주고, 패키지와 서명을 확인한 뒤 설치해요.
- **자가 진단 · 의견 보내기**: 설정에서 누르면 상태를 개발자에게 보내요(토큰 · 이메일은 가려서 보냄).

---

## 설치

1. [Releases](https://github.com/IHAIVAL/siren/releases/latest)에서 `siren-<버전>.apk`를 받아 엽니다. 처음이면 "알 수 없는 앱 설치"를 허용해 주세요.
2. 앱을 처음 열면 나오는 안내를 따라 Spotify를 연결합니다. 한 사람당 하나씩 **Spotify 개발자 앱**을 만들어 Client ID를 넣는 방식이에요(5분, 안내 화면에 순서가 나와요). 웹 플레이어 로그인도 같이 해 주세요.
3. YouTube Music과 폴백 모드를 쓰려면 계정 화면에서 YouTube Music에 로그인합니다.
4. 그다음부터는 앱이 새 버전을 알려 줍니다.

지원 기기: Android 12 이상, 64비트 ARM(arm64-v8a). 폴드·태블릿에 맞췄지만 일반 폰에서도 씁니다.

## 알려진 제한

- Spotify 개발자 앱은 하루 요청 수가 정해져 있어서, 많이 쓰면 몇 시간 동안 일부 화면이 늦게 뜰 수 있어요.
- YouTube Music, Spotify 웹 플레이어, Apple Music 가사 · 움직이는 커버는 공식 API가 아닌 방식이라 상대 쪽이 바뀌면 멈출 수 있어요.
- 웹에서 가사 · 번역 찾기는 검색 사이트가 막으면 실패할 수 있어요. 그럴 땐 Aa > "가사 직접 연결"을 써 주세요.

## 빌드

JDK 21과 Android SDK가 필요합니다. 앱 모듈은 `next/`예요.

```
./gradlew :next:assembleDebug        # 테스트용 APK (Siren Next, 정식 앱과 같이 설치됨)
./gradlew :next:testDebugUnitTest    # 단위 테스트
```

릴리스 APK는 GitHub Actions(`.github/workflows/next-release.yml`)에서 서명해 만듭니다. 서명 키는 저장소에 없습니다.

## 라이선스

이 저장소의 소스 코드는 MIT입니다([`LICENSE`](LICENSE)).
초기 코드와 Spotify Connect 처리 등 일부는 [Prism](https://github.com/Bundelldebug/prism-music-android)(MIT)에서 가져왔고, 원 저작권 고지는 `LICENSE`에 함께 있습니다.

배포 APK에는 YouTube Music 재생에 쓰는 [InnerTubeX](https://github.com/MetrolistGroup/innertubex)(GPL-3.0)가 들어 있어서, **APK 전체는 GPL-3.0 조건을 따릅니다**(PC 앱도 같아요). InnerTubeX가 YouTube 플레이어를 읽는 데 쓰는 [QuackJS](https://github.com/MetrolistGroup/quackjs)(GPL-3.0)도 함께 들어 있어요. 그 소스는 이 저장소와 두 라이브러리의 저장소에 모두 공개돼 있어요. Rust 코어를 부르는 데에는 [UniFFI](https://github.com/mozilla/uniffi-rs)(MPL-2.0)와 [JNA](https://github.com/java-native-access/jna)(Apache-2.0)를 써요. 코어가 글과 가사 파일을 읽는 데에는 [regex](https://github.com/rust-lang/regex)와 [unicode-normalization](https://github.com/unicode-rs/unicode-normalization)(둘 다 MIT/Apache-2.0), [quick-xml](https://github.com/tafia/quick-xml)(MIT)을 씁니다. 음악 파일을 소리로 푸는 데에는 [Symphonia](https://github.com/pdeljanov/Symphonia)(MPL-2.0), [libopus](https://opus-codec.org)(BSD-3-Clause)와 [symphonia-adapter-libopus](https://crates.io/crates/symphonia-adapter-libopus)(MIT/Apache-2.0), [rubato](https://github.com/HEnquist/rubato)(MIT/Apache-2.0)를 씁니다.
가사 화면은 [Accompanist Lyrics UI](https://github.com/6xingyv/accompanist-lyrics-ui)(Apache-2.0)를 고쳐 씁니다(`next/vendor/lyrics-ui`).

Spotify는 Spotify AB, YouTube Music은 Google LLC, Apple Music은 Apple Inc.의 상표입니다.

만든 사람: [IHAIVAL](https://github.com/IHAIVAL)
