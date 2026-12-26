# Siren PC: 폰의 기능을 전부 들이는 계획

2026-12-25 09:40 KST. 사용자 말씀(09:23 KST): "직관성은 그냥 해본말인데 사실 나도 잘 몰라. 그거보단 pc에도 기능 다 넣는걸 우선으로 하자".
그 앞(09:17 KST): "지금 PC에서 캔버스 어케봄". 그래서 직관성 조사는 그만두었고, 움직임(애니메이션)은 기능 뒤로 미룹니다.
이 문서는 `docs/PC_FOUNDATION_PLAN.md`(기초 F0~F6, PC 0.9.0으로 나감) 다음 차례입니다. 앱 코드는 이 브랜치에서 바꾸지 않았습니다.
**2026-12-26**: 1~9장의 단계는 K1만 빼고 PC 0.11.1에 들어갔습니다. 그 뒤에 남은 것과 새 단계 다섯은 **10장**에 있습니다.

견준 것: 폰은 `claude/project-thread-4ap90z` @ ff70970a(3.17.1 b198)과 3.18.0으로 합쳐지는 중인 것, PC는 `claude/project-thread-7bgxui` @ 279388a2(PC 0.9.0 + 테스트·문서).
예전 검토(`docs/PC_REBUILD_PLAN.md` 1장)가 아니라 지금 코드를 파일 단위로 읽고 찾았습니다.

## 0. 결론

1. **캔버스와 움직이는 커버는 새 라이브러리 없이 됩니다.** 영상은 Windows에 들어 있는 Media Foundation으로 풉니다. 이미 승인된 `windows` 크레이트 0.62.2에
   기능 `Win32_Media_MediaFoundation`만 켭니다(크레이트 소스에서 `IMFSourceReader`, `MFCreateSourceReaderFromURL`이 있는 것을 확인). 승인 카드는 필요 없습니다.
2. **PC에 영상이 안 나오던 이유는 셋입니다.** ① PC의 영상 재생기가 빈 껍데기(`ui/src/desktopMain/…/playback/MediaClips.kt`), ② 폰 화면이 영상을 그리는 자리(`TextureView`)가 PC에서는 이름뿐,
   ③ `app/Making.kt`가 캔버스를 `Mode.OFF`로, 움직이는 커버와 앨범 설명을 `asking = { false }`로 꺼 둠. 캔버스는 하나 더: 폰은 숨은 open.spotify.com 페이지(`SpotifyOpen`)에서 주소를 받는데 PC에는 그 페이지가 없습니다.
3. **지금 바로 시작할 수 있는 단계는 둘**(C1 움직이는 커버, S1 설정 줄)이고 서로 같은 파일을 건드리지 않습니다. 나머지는 PC 줄기에 폰 3.18.0을 합친 뒤(P0)에 시작합니다:
   폰 파일을 `next/`에서 `ui/commonMain`으로 옮기는 단계들이라 합쳐진 바탕이 있어야 합니다.
4. **캔버스가 놓이는 자리는 C로 정해졌습니다**(사용자 카드 12-25 10:17 KST): 창 높이만큼 크게, 조작 카드는 영상 발치 위에(6장).
5. **YouTube 영상(16:9)이 놓이는 자리는 묻지 않고 정했습니다**(6.4절, 2026-12-25 11:45 KST): 가사 옆에서는 영상 전체가 카드 너비로, 가사를 닫으면 창 가득, 카드는 늘 있던 자리에서 영상 발치 위에.
   폰에서 고르신 영상 규칙(자르지 않고 전체)과 PC에서 고르신 C의 원칙(가장 크게, 카드와 가사는 제자리)을 겹치면 답이 하나라서입니다.
6. **새 라이브러리가 필요할 수 있는 곳은 가사 영상 읽기(OCR) 하나뿐**이고 맨 뒤 단계입니다(7장).

## 1. PC에 빠진 것

"나눔"은 폰과 같은 코드를 쓰는 정도입니다. 폰 전용 모듈 `next/`의 파일은 패키지가 `ui/`와 같아서(`com.oneuibook.siren.next…`), `ui/src/commonMain`으로 옮기기만 하면 부르는 쪽은 그대로입니다.

| 기능 | PC에 둘 가치 | 지금 PC | 나눔 | 필요한 것 | 단계 |
|---|---|---|---|---|---|
| Apple 움직이는 커버(플레이어, 앨범 페이지) | 큼(사용자 요청) | 꺼짐, 재생기 없음 | 받기·찾기·화면 전부(`MotionStore`, `AppleMotion`, `AppleWeb`, `AlbumMotion` 이미 공용) | 영상 풀기, 그리는 자리, `Making.kt` 연결 | C1 |
| 앨범 설명(Apple) | 큼 | 꺼짐 | 전부 공용(`AlbumNotes`) | `Making.kt` 연결만 | C1 |
| 아티스트 페이지의 움직이는 사진 | 중 | 없음 | 화면 공용(`ArtistHero`) | 주소(HLS)로 바로 트는 재생 | C1c |
| 내 움직이는 커버(직접 고른 영상) | 중 | 시트는 있으나 영상을 못 읽음 | 저장·시트 공용(`MyMotionStore`) | 영상 정보 읽기, 첫 장면, 소리 떼기 | C1b |
| Spotify 캔버스 | 큼(사용자 요청) | 꺼짐 | 저장·규칙 공용(`CanvasStore`), 주소 해석 공용(`SpotifyOpenMap`) | C1 + PC의 `SpotifyOpen` + 놓을 자리 | C2 |
| Spotify 웹 예비(공식 API가 기다리라 할 때) | 큼(같은 한도 문제) | 껍데기 | `SpotifyOpenMap` 공용, 페이지는 폰 전용 | C2의 페이지 | C2 |
| 스크로블(Last.fm, ListenBrainz) 설정 | 큼 | 엔진만 돎(`Scrobbler` 공용, `app/Following.kt`), 설정 없음 | 엔진 공용 | PC 설정 줄, 로그인 | S1 |
| 좌우 균형 | 중 | 없음(코어에 `gain.rs balance` 있음) | 코어 | 설정 줄 | S1 |
| 디스크 합치기, 언어 고르기 | 중 | 없음 | 설정값 공용 | 설정 줄 | S1 |
| 라이선스 화면 | 해야 함(PC 앱도 GPL-3.0 저작물) | Soloist 것만 | `Licenses`의 글 | PC 페이지 | S1 |
| 저장 공간(캐시 크기, 지우기) | 중 | 없음 | 저장소들 공용 | PC 페이지 | S1 |
| 가사 연결(다른 버전의 가사 붙이기) | 큼 | "아직 없는 기능" 안내만(`Shell.kt Follow`) | `LyricsLink.kt` 617줄, 시트 270줄: Android 것 거의 없음 | 옮기기 + PC 대화 상자 | L1 |
| 가사 고치기, 가사 정보 | 큼 | 같음 | `LyricsEdit.kt`, 시트 둘 | 같음 | L1 |
| 곡 옆의 `.lrc` 파일 | 큼(내 파일을 듣는 PC) | 없음 | `FileWords.kt` | 옮기기 + PC 파일 읽기 | L1 |
| 가사 설정(제공처 순서, 크기, 캐시 지우기) | 중 | 스위치 둘뿐 | `LyricsPrefs` 공용 | 설정 줄 | L1 |
| 기계 번역(DeepL, Google, Papago 키) | 큼 | 없음 | 엔진은 코어, 설정 107줄 | 키는 `SecureVault`(PC에 있음), 설정 줄 | L2 |
| 설정 백업·복원 | 중 | 없음 | `SettingsBackup.kt` 216줄 | 옮기기 + 파일 고르기 창 | B1 |
| 새 기능 안내, 피드백 | 중 | 없음 | `ReleaseNotesView` 공용, `Feedback`은 폰 전용 | PC 페이지 | B1 |
| Spotify 통계 파일 가져오기 | 중 | 껍데기 | `SpotifyHistory.kt` 169줄 | 옮기기 + 파일 고르기 | B1 |
| 가사·곡 공유 그림 | 중 | 꺼짐(`SHARE_PICTURES = false`) | `ShareCard`는 `android.graphics`로 그림(PC에 대역 있음), `ShareScreen` | 옮기기 + 저장·클립보드 | H1 |
| 공유를 움직이는 영상(MP4)으로 | 중 | 없음 | 장면 만들기 | 영상 만들기(Media Foundation, C1과 같은 기능 묶음) | H1 |
| 플레이어 안 YouTube 영상 | 중 | 없음 | 주소 받기는 코어 | C1의 풀기 + 소리와 맞추기 + 놓을 자리 | V1 |
| 가사 영상 읽기(OCR), 구글 가사 검색, 가사 브라우저 | 중 | 껍데기 | 기록·판정은 공용 가능, 엔진은 폰 전용(ONNX Runtime) | 웹 페이지(WebView2), OCR 엔진(7장) | L3 |
| 아티스트 미리 받기, 가사 미리 만들기 | 작음(PC는 그때그때 받아도 빠름) | 엔진 일부 공용 | `keep/` 공용 | 설정 줄, 돌리는 때 | K1 |
| 커버 바뀌는 모양 고르기, 홈 모양(선반 제목 아래, 아티스트 Apple 모양) | 작음 | 없음 | 설정값 공용 | 움직임 차례에 함께 | (뒤) |

3.18.0으로 들어오는 것 중 PC에 닿는 것: 홈의 믹스 두 줄(PC `HomeScreen.kt`가 새 줄을 그려야 함), 새 검색(PC는 자기 검색 화면이 있어, 폰의 새 검색과 기능을 견주는 일은 합친 뒤 P0에서),
YouTube 영상(V1), 공유 영상(H1), 설정 백업 고침(B1), 내 커버 기기 간 동기화(Siren 링크 스레드와 C1b).

## 2. 폰에만 있을 것 (만들지 않음)

워치, 위젯, Android Auto, 원격 알림 카드, 잠금 화면 가사, 나우바, 대기 화면, 반 접힘·펼침 플레이어, 태블릿 나눔 화면, 아래 막대 설정, 시스템 이퀄라이저, 유선 신호 경로와 블루투스 코덱,
유선 무손실 스위치, 이어폰 뽑으면 멈춤, 테스트 앱 잠자기, Android 기기 번역기, 배터리 줄이기, 시작할 때 디자인 고르기.
PC에서 같은 구실을 하는 것은 이미 있습니다: Windows 미디어 조작(SMTC)과 미디어 키, 트레이, 출력 장치 고르기.

## 3. 이미 PC에 있는 것, 다른 스레드가 하는 것

있는 것: Spotify(웹 플레이어, Connect 기기, Soloist 무손실), YouTube Music, 내 파일, ReplayGain·갭리스·크로스페이드·페이드, 폴백 모드, 재생 순서, 같은 곡 다른 소스, 섞인 대기열,
공용 플레이리스트, 통합 모드, 돌아보기, 라디오, 잠자기 타이머, 업데이트, 홈 줄 고르기, 커버 고치기, 곡 정보, 따라 부르기.
진행 중이라 이 계획에서 뺀 것: Siren 링크("Bring Siren link to the PC app"), 음악 서버("Add music servers to PC app").
탐색·아티스트·돌아보기·곡 정보가 아직 폰 화면인 것은 기능이 아니라 화면 일이라 여기 넣지 않았습니다.

## 4. 단계마다 지킬 것 (겹치지 않게)

- **글**: 단계마다 자기 파일 `desktop/res/values{,-ko,-ja}/strings_pc_<단계>.xml`을 만듭니다(`pcStrings`가 `res/*/*.xml`을 전부 읽음). `strings_pc.xml` 끝에 덧붙이지 않습니다. 세 언어 모두.
- **설정 줄**: 단계마다 자기 파일 `desktop/…/screens/settings/<이름>Rows.kt`에 `internal fun <이름>Rows(app: PcApp): List<Settings>`를 씁니다. `SettingsList.kt`의 주인은 S1이고, 다른 단계는 그 파일에 자기 함수를 부르는 한 줄만 넣습니다.
- **폰 파일 옮기기**: `git mv next/src/main/kotlin/… ui/src/commonMain/kotlin/…`, 패키지 그대로. Android에만 있는 이름은 `ui/src/desktopMain`의 대역으로 받고, 폰의 동작과 테스트는 그대로여야 합니다(테스트를 지우거나 약하게 하지 않음). 옮기는 단계는 P0 뒤에만.
- **시트**: 폰의 아래 시트는 PC에서 대화 상자입니다. `Shell.kt Follow()`의 "아직 없는 기능" 안내를 단계가 자기 것만 걷어 냅니다(한 요소에 구현 하나, 옛 길은 지움).
- **보안은 폰과 같은 수준**: 키·토큰은 `SecureVault`, 웹 페이지는 오리진 허용 목록과 nonce, 코어의 웹 요청은 `siren-net`으로만, https만. 로그·상태 복사에 키·쿠키·주소의 비밀 부분을 넣지 않습니다.
- **회귀 테스트**: 단계마다 Linux에서 도는 그림·동작 테스트(`PcDrawRig`)와, Windows에서만 되는 것은 `SelfCheck`의 한 단계.
- **PC 빌드**는 지금처럼 "Try the first PC test app"만 합칩니다.

## 5. 단계

```
진행 중:   C1 움직이는 커버 ─┬─ C1b 내 움직이는 커버 ── C1c 아티스트 사진
           S1 설정 줄        │
지금 시작: C2a Spotify 웹 페이지 ─┴─ C2b 캔버스 보이기(자리 C; C1과 C2a 뒤)
(P0 됨)    L1 가사 도구 ── L2 기계 번역 ── L3 가사 영상 읽기
           B1 백업·안내·통계
그 뒤:     H1 공유 (L1 뒤, 영상은 C1 뒤) · V1 YouTube 영상 (C2b 뒤) · K1 미리 받기
```

### P0. PC 줄기에 폰 3.18.0 합치기 (됨, 2026-12-25 10:18 KST)

`claude/project-thread-4ap90z` @ 92c4c9c4가 h2ucww(PC 0.9.0)와 3.18.0 전부를 담고 있습니다. 홈의 믹스 두 줄은 PC `HomeScreen.kt`에 이미 들어 있습니다(`UnifiedRow.MIXES`, `AGAIN`).
**새 단계의 바탕 = 92c4c9c4에 7bgxui(@ ee1595ca)를 먼저 합친 것.** 7bgxui의 새 커밋 넷(나가기 단추를 가까이 갈 때만, 테스트·문서)은 92c4c9c4에 없고, 합치면 충돌 없이 들어갑니다(여기서 해 봄: 파일 아홉, 그중 `shell/WholePlayer.kt`는 C1과 C2b가 고칠 파일이라 먼저 들어가 있어야 함).
`app/Making.kt`의 캔버스·움직이는 커버·앨범 설명 줄은 92c4c9c4에서도 꺼진 그대로입니다. C1과 S1은 자기 연결을 하기 전에 이 바탕을 합칩니다.

### 5.1 C1. 영상 재생기와 Apple 움직이는 커버 (지금 시작, Opus xhigh)

받는 파일은 이미 공용 코드가 정합니다: Apple의 움직이는 커버는 `<앨범>.mp4`, 너비 1080 이하의 H.264 한 파일(`MotionStore`). Windows의 H.264 풀기로 읽힙니다.

① **풀기** `desktop/native/src/clip.rs`(새 파일), `Cargo.toml`에 `Win32_Media_MediaFoundation`, `lib.rs`에 한 줄.
- Source Reader(`MFCreateSourceReaderFromURL`, 영상 줄기 하나만 고름, 소리 줄기는 열지 않음). 출력은 `MFVideoFormat_RGB32`, 보이는 크기로 줄여서(원본보다 크게는 안 함) 받습니다(`MF_SOURCE_READER_ENABLE_ADVANCED_VIDEO_PROCESSING`). 줄 방향은 `IMF2DBuffer::Lock2D`로 읽습니다.
- 영상마다 스레드 하나: 한 장면을 풀어 두고 그 장면의 시각까지 기다렸다가 내놓습니다. 끝나면 처음으로(`SetCurrentPosition(0)`) 돌아가 끊김 없이 돕니다. `play(false)`와 창이 안 보일 때는 스레드가 잠듭니다.
- 내보내는 것(모든 OS에 있어야 하므로 Windows가 아니면 "없음"을 돌려줌): `ClipReader.open(path, maxW, maxH)`, `width`, `height`, `length_ms`, `position_ms`, `play(on)`, `newest(addr, len): bool`, `close()`,
  새 장면이 준비됐음을 알리는 `ClipListener.frame()`, 그리고 한 번에 끝나는 `clip_probe(path)`(크기·길이·소리 유무), `clip_first_picture(path, maxPx)`, `clip_frames(path, everyMs, w, h)`.
- 장면 넘기기: UI 스레드가 그릴 때 `newest(addr, len)`을 불러, 가장 새 장면을 Skia 비트맵의 픽셀 자리에 바로 베껴 받습니다(UniFFI로 바이트 배열을 넘기면 장면마다 1~4 MB의 쓰레기가 생김). 주소를 받는 `unsafe`에는 `// SAFETY:`를 붙이고, 길이를 검사합니다.
- H.264 풀기가 없는 Windows(N 에디션)나 읽지 못한 파일: 오류를 돌려주고 화면은 멈춘 커버 그대로, 상태 복사의 `clips:` 줄에 이유.
- 하드웨어 풀기(DXVA)는 쓰지 않고 시작합니다. 쟀을 때 모자라면 그때.

② **그리는 한 곳** `ui/src/desktopMain/…/playback/ClipView.kt`(새 파일): 장면 하나를 든 비트맵과 `ClipView(target, modifier)`. PC에서 영상은 전부 여기서 그립니다. 새 장면이 왔을 때만 다시 그립니다(영상이 없으면 가만히 있는 화면은 0장 그대로).

③ **대역을 진짜로** `ui/src/desktopMain`: `android/view/Surfaces.kt`(`TextureView`가 `ClipView`의 대상을 듦, `Surface`가 그것을 가리킴), `android/graphics/SurfaceTexture.kt`, `androidx/compose/ui/viewinterop/AndroidView.kt`(`TextureView`면 `ClipView`를 그리고 `onSurfaceTextureAvailable`·`Updated`·`Destroyed`를 알림),
`playback/MediaClips.kt`(`needsSurface = true`, 엔진은 `desktop`이 시작할 때 넣어 줌: `ui`는 `desktop/native`를 모름), `art/Clips.kt`(`ClipStrip.firstPicture`, `ClipProbe.read`), `android/media/MediaMetadataRetriever.kt`.
이렇게 하면 공용 화면(`browse/AlbumMotion.kt`의 앨범 머리, `ui/CanvasLayer.kt`)과 폰 파일은 한 줄도 바꾸지 않고 PC에서 영상이 나옵니다.

④ **PC 플레이어의 커버 자리** `desktop/…/design/MovingCover.kt`(새 파일): 멈춘 커버 위에 영상을 얹고 첫 장면이 온 뒤 160 ms로 나타남, 재생·멈춤을 따름. 창 전체 플레이어(`shell/WholePlayer.kt`의 커버)와 오른쪽 패널(`shell/RightPanel.kt`의 커버)이 이 하나를 씁니다.
Apple의 움직이는 커버는 정사각이라 커버 자리에 그대로 들어가고 새 화면이 필요 없습니다. 네 변의 거울은 폰처럼 영상의 첫 장면으로 만든 그림(`motionArt`)에서 나오므로 영상이 얹힐 때 튀지 않습니다.

⑤ **연결** `desktop/…/PcClips.kt`(새 파일, 엔진을 `MediaClips`에 넣음), `app/Making.kt`의 `motion`·`notes`·`motionArt` 줄을 폰의 `SirenApp`과 같게(Apple 찾기는 `AppleMotion`·`AppleWeb`, 둘 다 공용), `PcApp.kt` 머리말의 "Not here yet"에서 지움.
설정: "움직이는 커버" 스위치 하나(기본 켬). `screens/settings/CoverRows.kt`.

⑥ **확인**
- 테스트용 영상은 우리가 만든 2~3초짜리 시험 무늬 영상 셋(정사각 720, 9:16 720×1280, 소리 줄기가 있는 480. 합쳐 0.4 MB, 장면마다 번호가 그려짐)을 `desktop/src/test/resources/`에 둡니다(`/mnt/project-files/pc-rebuild/clips/`에 만들어 둠). Apple이나 Spotify의 파일은 저장소에 넣지 않습니다.
- Linux: 가짜 재생기로 `ClipView`·`MovingCover`·앨범 머리의 그림 테스트, 대역이 `onSurfaceTextureAvailable`을 한 번만 부르는지, 화면을 떠나면 닫는지.
- Windows(`SelfCheck`): 그 영상을 열어 60장을 받고, 색과 순서가 맞는지, 한 바퀴 돈 뒤 이어지는지, 창을 최소화하면 장면이 0인지. CI의 Windows Server에 Media Foundation이 없으면 워크플로에 `Install-WindowsFeature Server-Media-Foundation` 한 줄(앱의 라이브러리가 아님). 그래도 안 되면 그 항목은 [실기기].
- 숫자: 움직이는 커버가 도는 동안 한 프레임 주기를 넘긴 장면 5 % 미만(기초 계획 3.3과 같은 숫자), 풀기 스레드의 장면당 시간과 받은 크기를 상태 복사에.
- [실기기] 갤럭시 북과 ROG Ally에서: 움직이는 커버가 있는 앨범을 틀어 플레이어와 앨범 페이지에서 도는지, 멈추면 멈추는지, 다음 곡에서 바뀌는지.

**C1b 내 움직이는 커버**(C1 뒤): `ClipProbe.read`로 고른 영상의 크기·길이를 읽고, `ClipStrip.videoOnly`는 다시 압축하지 않고 영상 줄기만 새 MP4로 옮깁니다(Sink Writer에 입력 형식 그대로). GIF는 폰이 하는 대로.
**C1c 아티스트 페이지의 움직이는 사진**(C1 뒤): `ClipPlayer.openUrl`(HLS 주소). Media Foundation이 주소를 직접 열게 되는지 먼저 Windows에서 재 보고, 안 되면 `siren-net`으로 받은 조각을 `IMFByteStream`으로 넘깁니다. https만, 요청에 키·쿠키 없음.

### 5.2 S1. 공용 엔진 위의 설정 줄 (지금 시작, Opus medium)

엔진은 이미 PC에서 돌거나 코어에 있고, 줄만 없습니다. S1은 `screens/settings/SettingsList.kt`의 주인입니다.

| 줄 | 엔진 | 폰의 화면(참고) |
|---|---|---|
| 스크로블: Last.fm 로그인, ListenBrainz 토큰, 켜기 | `ui/…/scrobble/Scrobbler.kt`, `core/siren-sources/src/scrobble.rs`. PC는 이미 `app/Following.kt`에서 부름 | `next/…/settings/ScrobbleSettings.kt` |
| 좌우 균형 | `core/siren-audio/src/gain.rs` `balance` | `SoundSettings.kt`의 DSP 쪽 |
| 디스크 합치기, 언어 | 설정값(`merge_discs`, 언어) | `SettingsPages.kt` General |
| 라이선스 | `Licenses.kt`의 목록과 글. PC 것(Compose Multiplatform, wry, tao, cpal, InnerTubeX, Ktor, UniFFI, JNA …)을 `desktop/…/Libraries.kt`와 맞춤 | `Licenses.kt` |
| 저장 공간: 캐시별 크기, 지우기 | 저장소마다 있는 폴더(`cacheDir`의 browse, motion, canvas, 가사 …) | `SettingsPages.kt` Storage |

- 토큰은 `SecureVault`에만. 상태 복사에는 "있음/없음"만.
- 파일: `screens/settings/ScrobbleRows.kt`, `SoundRows.kt`, `GeneralRows.kt`, `LicensesPage.kt`, `StoragePage.kt`, `strings_pc_settings.xml`. 새 부분(Part)이 필요하면 `Setting.kt`에.
- 기본 창에서 오른쪽 패널이 열리면 페이지가 610 dp라 두 칸 규칙(680 dp)에 못 미쳐 부분 목록이 펼침 단추 뒤로 숨습니다(8장 ③). 줄이 늘어나는 이 단계에서 문턱을 같이 봅니다.
- 확인: 줄마다 값이 바뀌고 다시 켜도 남는지(동작 테스트), 균형은 소리 엔진까지 닿는지(코어 테스트가 있는 값), 검색(`found`)에 새 줄이 잡히는지.

### 5.3 C2. Spotify 캔버스 (둘로 나눔)

#### C2a. Spotify 웹 페이지를 PC에: 캔버스 주소와 웹 예비 (지금 시작, Opus xhigh, 화면 없음)

폰은 숨은 WebView에 open.spotify.com을 띄워, 그 페이지가 스스로 보내는 것과 같은 질문(pathfinder)을 보내게 하고 답만 nonce가 맞는 다리로 받습니다(`next/…/spotify/SpotifyOpen.kt` 967줄, 사용자 승인 2026-12-02).
PC에는 껍데기뿐입니다(`ui/src/desktopMain/…/spotify/SpotifyOpen.kt`: `signed = { true }`).

- **범위는 폰과 같은 페이지, 같은 허용 목록, 같은 nonce까지**(코디네이터 12-25 09:35 KST: 이 안에서는 다시 여쭙지 않음). 넘어야 하면 멈추고 여쭙니다.
  - 맨 위 페이지는 `https://open.spotify.com/`만(폰의 `shouldAllowNavigation`). 다른 곳으로 가려 하면 막고 호스트만 적습니다.
  - 페이지의 말은 그 실행의 nonce가 붙은 것만 받습니다. 페이지의 토큰·쿠키는 페이지 밖으로 나오지 않고, 받는 것은 목록 답(아티스트, 앨범, 곡, 검색, 캔버스 주소)뿐입니다. 로그·상태 복사에는 상태 코드와 호스트까지만.
  - **익명으로만**: 숨은 페이지는 자기 프로필에서 띄웁니다(YouTube 로그인이 자기 프로필을 쓰는 것과 같은 방식). PC의 Spotify 로그인 창이 남긴 쿠키와 섞이면 페이지가 사용자 계정으로 뜨는데, 폰에서 그것은 사용자가 따로 고른 일(`signIn`)입니다. 로그인된 읽기는 이 단계에 넣지 않습니다.
- 한 벌만: 폰 파일에서 WebView와 상관없는 부분(훅 스크립트 글, 질문 만들기와 보내기, 해시 배우기, 식히기, 답 풀기 `SpotifyOpenMap`은 이미 공용)을 `ui/src/commonMain/…/spotify/`로 옮기고, 페이지는 작은 인터페이스(띄우기, 스크립트 실행, 말 받기, 닫기) 뒤에 둡니다.
  폰의 `SpotifyOpen`은 그 인터페이스의 WebView 구현만 남기고 공개 함수는 그대로, 폰 테스트는 한 줄도 바꾸지 않고 통과해야 합니다. 커밋을 둘로: ① 나누기(폰만, 동작 같음) ② PC 페이지.
  나누기가 폰 동작을 건드리지 않고는 안 되면 복사하지 말고 멈추고 보고합니다.
- PC 쪽: `desktop/native/src/web.rs`에 주소를 여는 숨은 페이지(지금의 `page`는 Siren의 글만 띄움), `desktop/…/PcSpotifyOpen.kt`(새 파일), `ui/src/desktopMain/…/spotify/SpotifyOpen.kt`를 진짜로.
  페이지는 폰처럼 10분 쓰지 않으면 내려놓습니다(웹 앱 하나가 메모리에 통째로 있음).
- 켜지는 것: `SpotifyOpen.canvas(uri)`(캔버스 주소), 공식 API가 기다리라 할 때의 목록·검색 읽기(`spotify_open_fallback`, 설정 줄 하나 `screens/settings/SpotifyWebRows.kt`), 라디오 주소.
- 이 단계는 `app/Making.kt`를 건드리지 않습니다(연결은 C2b).
- 확인: Linux에서는 가짜 페이지로 질문·답·nonce·허용 목록·식히기를 테스트(폰 테스트와 같은 것). Windows `SelfCheck`: 페이지가 뜨고 캔버스 질문에 답이 오는지(답의 호스트와 종류만 적음), 다른 호스트로 가려는 것이 막히는지.

#### C2b. 캔버스 보이기: 자리 C (C1과 C2a 뒤, Opus xhigh)

사용자 카드 2026-12-25 10:17 KST "C 창 높이만큼 크게". 치수와 규칙은 6장.
- `app/Making.kt`의 `canvas`를 폰의 `SirenApp`과 같게(`ask = SpotifyOpen.canvas`, `spotifyOf`: YouTube Music 곡은 Spotify의 같은 곡 것, 기록 파일, 좋아요한 곡의 영상 보관).
- `design/MovingCover.kt`(C1의 것)에 세로 영상의 자리를 더하고, `shell/WholePlayer.kt`의 `WholeSpot`과 `shell/RightPanel.kt`가 6장대로 놓습니다. 캔버스와 움직이는 커버가 둘 다 있으면 폰의 순서를 따릅니다.
- 설정 `screens/settings/CoverRows.kt`(C1이 만든 파일)에 캔버스 켬/끔. 더 보기 메뉴에 "커버로 보기 / 캔버스로 보기"(폰의 `ClipShow.want`).
- 확인: 그림 테스트(갤럭시 북 창, Ally 창, 가사 끔, 오른쪽 패널; 6장의 숫자와 비교), 캔버스가 없는 곡으로 넘어갈 때 카드와 가사가 1 px도 움직이지 않는지, [실기기] 두 PC에서 캔버스가 도는지.

### 5.4 L1. 가사 도구 (지금 시작, Opus medium)

- 옮길 것(`git mv`, 패키지 그대로, 92c4c9c4에서 모두 `next/`에 있음): `lyrics/{LyricsLink, LyricsEdit, FileWords, Loose, TransMemory}.kt`, `browse/{LyricsLinkSheet, LyricsEditSheet, LyricsInfoSheet}.kt`.
  Android 이름은 `Context`와 클립보드뿐이라 `ui/src/desktopMain`의 대역으로 받습니다. 폰 화면과 폰 테스트는 그대로.
- PC: 세 시트를 대화 상자로(`desktop/…/screens/lyrics/`, 폰의 내용을 PC 대화 상자 틀 `design/Dialog.kt`에. 새 화면은 아님), 내 파일 옆의 `.lrc` 읽기(`FileWords`),
  가사 설정 줄 `screens/settings/LyricsRows.kt`(제공처 순서, 글자 크기, 캐시 지우기), 글은 `strings_pc_lyrics.xml`.
- **`shell/Shell.kt`의 `Follow()` 끝 묶음(아직 없는 기능 안내)은 L1이 주인**: `linking`·`editing`·`lyricsInfo`를 각각 자기 대화 상자로 보내고, `sharing`만 안내로 남깁니다(H1이 그 한 줄을 가져감).
- 확인: 폰의 가사 연결·고치기 테스트가 옮긴 뒤에도 그대로 통과, PC 그림·동작 테스트(대화 상자 셋, `.lrc`가 있는 곡의 가사), 대화 상자가 Esc와 바깥 누르기로 닫히는지.

### 5.5 L2. 기계 번역 (L1 뒤, 같은 설정 부분)

엔진은 코어(`translateByLine`, `TranslateKeys`). 옮길 것: `settings/MachineTranslateSettings.kt`(Android 이름 없음), `lyrics/Translate.kt`에서 Android 기기 번역기를 뺀 부분.
키(DeepL, Google, Papago)는 `SecureVault`, 보낼 수 있는 호스트는 코어가 이미 적어 둔 것만.

### 5.6 B1. 백업·복원, 새 기능 안내, 피드백, Spotify 통계 (지금 시작, Opus medium)

- 옮길 것: `settings/SettingsBackup.kt`(3.18.0의 고침 포함: 이 기기만의 값은 싣지 않음), `browse/SpotifyHistory.kt`(`ui/src/desktopMain/…/browse/PhoneOnly.kt`의 껍데기는 지움. 그 파일의 `SHARE_PICTURES`는 H1의 것이라 그대로 둠).
  `android.util.JsonReader`는 대역이 없으면 대역을 만들지 말고 옮기는 파일을 공용 JSON 읽기로 바꿉니다(폰 테스트 그대로).
- PC: `screens/settings/BackupPage.kt`(내보내기·가져오기, 파일 고르기는 Windows의 창), `StatsImportPage.kt`, `NewsPage.kt`(공용 `ReleaseNotesView`), `FeedbackPage.kt`(폰 것은 Android 전용이라 새로: 상태 복사 글과 보낼 곳 열기), 글은 `strings_pc_backup.xml`.
- 백업에는 지금처럼 비밀번호·토큰·키가 들어가지 않습니다. PC에서 만든 백업을 폰이, 폰에서 만든 백업을 PC가 읽을 때 그 기기에 없는 설정은 건너뜁니다(테스트로 고정).
- 확인: 백업을 내보내고 지운 뒤 가져와 값이 같은지, 폰 백업 파일 하나를 PC가 읽는지(테스트 자료는 만든 것), 통계 파일 가져오기는 폰 테스트의 자료로.

### 5.7 H1. 공유 (P0 뒤, 영상은 C1 뒤)

`share/{ShareCard, ShareScreen, SharePlaces}.kt`를 옮깁니다(`android.graphics` 대역이 PC에 있음). PC에서 내보내기는 파일로 저장과 클립보드에 그림 복사(JDK 것).
움직이는 영상(MP4, 소리 없음)은 Media Foundation의 Sink Writer로 만듭니다(C1의 기능 묶음, 새 라이브러리 없음). 공유 창은 새 PC 화면이라 그때 그림 한 장을 먼저 보여 드립니다.

### 5.8 V1. 플레이어 안 YouTube 영상 (지금 시작할 수 있음, Opus xhigh)

범위와 승인은 폰의 V1 그대로입니다: 영상인 곡(YouTube Music의 동영상·뮤직비디오 항목)의 화면. 승인은 `CLAUDE.md`의 YouTube Music 예외 아래 줄(사용자 카드 2026-12-23 17:29 KST "영상인 곡부터")이고 조건도 같습니다:
메모리에서만(임시 파일도 없음), 암호화 형식은 건너뜀, 쿠키를 미디어 요청·로그·리포트에 넣지 않음, 봇 확인을 넘는 새 방법 없음. 이 조건 밖의 길(임시 파일, 로그인한 요청, 새 라이브러리)이 필요해지면 멈추고 알립니다.

이미 있는 것(92c4c9c4): 공용 `playback/SongVideos.kt`(단추·설정·화면이 안 온 곡), `layout/VideoPlace.kt`, `ui/VideoLook.kt`. 코어 `YtmFilm`(화질을 고르고 메모리에서 조각으로 읽음).
폰 전용 `next/…/ytm/{YtmVideos, YtmPlayer, PicturePace, HardwarePictures, PictureDecoders}.kt`. PC의 `SirenApp.videos`는 `SongVideos.none()`. PC의 풀기는 C1의 `desktop/native/src/clip.rs`(파일 경로로만 엶).

- ① 풀기에 "메모리에서 읽는 길": `clip.rs`에 `Clip.open_bytes(source)`(UniFFI 콜백 `size()`, `read(at, most)`; Kotlin이 `YtmFilm` 위에 구현). Media Foundation에는 `IMFByteStream`을 구현해 넘깁니다(`windows-core`의 `implement`, 이미 딸려 있음). 소리 줄기는 없습니다.
  **맨 먼저 Windows CI에서 셋을 확인**합니다(자료: `/mnt/project-files/pc-rebuild/clips/wide_1280x720_24fps_6s_pieces.mp4`, YouTube의 화면 스트림과 같은 짜임 `ftyp moov sidx (moof mdat)…`): 조각난 MP4가 이 길로 열리는지, 가운데로 자리 옮기기가 되는지, 읽기가 늦게 올 때 풀기 스레드만 기다리는지. 안 되면 멈추고 보고합니다(임시 파일로 물러서지 않음).
- ② 폰 파일 나누기: `YtmPlayer.kt`, `PicturePace.kt`, `YtmVideos.isVideo`를 `ui/commonMain`으로(그대로 옮기는 커밋, 고치는 커밋). 장면을 내주는 것(`Pictures`)만 주입합니다. `HardwarePictures`·`PictureDecoders`·요금제 망 감시는 폰에 남고, PC는 `desktop/…/PcPictures.kt`(①의 `Clip`, 그리기는 C1의 `ClipTarget`).
  PC는 H.264만 청합니다(`FilmWant.vp9 = false`; 1080p까지 있음). `most`는 그려지는 높이가 800 px을 넘으면 1080, 아니면 720. 노래의 시계에 맞추는 것은 폰의 `PicturePace` 그대로(소리는 기다리지 않음, 늦은 장면은 건너뜀).
- ③ 켜기: `app/Making.kt`에 `app.videos = SongVideos(…)` 한 줄(`metered = false`). 절전이면 받지 않고(C1의 `saving_battery`), 창이 가려지거나 최소화되면 풀기를 놓습니다(C1의 `ClipRest`).
- ④ 자리와 단추: 6.4절. `WholeSpot`에 영상 자리, 창 전체와 패널이 같이 쓰는 `design/VideoCover.kt` 하나, "영상" 단추 `design/VideoChip.kt` 하나. 이 부분은 `WholeSpot`·`RightPanel`·`PlayCard`를 고치므로 **C2b가 PC 줄기에 들어온 뒤 그 위에서** 합니다(①②③⑤⑥⑦은 지금 시작해도 겹치지 않음).
- ⑤ 설정: `screens/settings/VideoRows.kt`에 "동영상" 스위치 하나(끔 = `Mode.OFF`, 켬 = `Mode.ALWAYS`; PC에는 요금제 구분이 없음). 문자열 `strings_pc_video.xml`.
- ⑥ 화면이 꺼지지 않게: 영상의 장면이 보이고 재생 중일 때만 `SetThreadExecutionState`(`Win32_System_Power`, 이미 켜져 있는 기능). 멈춤, 영상 끔, 가려짐이면 바로 풉니다(폰의 규칙).
- ⑦ 자가 진단: `SelfCheck`에 한 단계. 만든 조각 영상을 메모리 창구로 열어 장면 번호의 순서, 자리 옮기기, 초당 장 수, 늦은 장 수를 `film.txt`에. 진짜 YouTube 영상은 `YtmFilm.open`의 화질 줄만 적습니다(주소 없음).
- 영상이 켜진 곡에서는 캔버스와 움직이는 커버가 보이지 않습니다(폰의 규칙). 공유, 잠금 화면, Siren 링크로 영상 상태 넘기기는 하지 않습니다(폰과 같음).
- 확인: Linux 테스트(가짜 `Pictures`로 자리·단추·카드가 사라지는 시계, 6.4의 숫자), Windows CI(①의 셋과 ⑦),
  [실기기] 두 PC에서 영상인 곡 하나: 입 모양이 소리와 맞는지, 자리를 옮긴 뒤 다시 맞는지, 창 가득으로 10분 뒤에도 맞는지, 상태 복사의 장 수.
- 아직 모르는 것: Media Foundation이 조각난 MP4를 바이트 창구로 여는지(①), 사용자 PC에서의 속도, 1080p H.264 한 곡의 크기(폰 조사에서 95 MB인 곡이 있었음: 크면 720p를 상한으로 하고 보고).

### 5.9 L3. 가사 영상 읽기, 구글 가사 검색, 가사 브라우저 (맨 뒤)

웹 페이지는 C2의 숨은 페이지 틀. 글자 읽기 엔진은 7장.

### 5.10 K1. 미리 준비 (S1·L1·C2b가 PC 줄기에 들어온 뒤, Opus medium)

둘입니다. 새 라이브러리 없음. 가치는 여전히 작아서(PC는 대개 좋은 망 위에 있음) 다른 단계가 다 들어온 뒤에 합니다.

**(가) 좋아요 곡 미리 준비** (`next/…/pregen/Pregen.kt`, 사용자 2026-12-02): 좋아요 곡의 가사(번역·발음 포함), 미러 판, 캔버스 클립을 미리 만들어 둡니다.
- 옮기기: `Pregen`의 `Env`, `run`, 상태 파일은 Android에 기대지 않으므로 `ui/commonMain/…/pregen/Pregen.kt`로(그대로 옮기는 커밋, 나누는 커밋). `JobService`·`schedule`·`AppEnv`·알림 막대는 폰에 `PregenJob.kt`로 남깁니다. 폰의 동작과 테스트는 그대로입니다.
- PC의 `Env`(`desktop/…/app/Ahead.kt`): 좋아요 목록 `app.browse.liked.list`, 가사 `app.lyrics.ahead`/`kept`, 미러 `app.art.ahead…`, 캔버스 `app.canvas.ahead…`(모두 공용에 이미 있음).
  캔버스는 C2b가 켠 뒤에만(익명 페이지, 폰과 같은 상한: 한 번에 100개, 1 GB). `videoOn() = false`(가사 영상 읽기 L3가 들어오면 그때). `network()`는 PC에 요금제 구분이 없으므로 늘 참.
- 언제 도는가: 앱이 떠 있는 동안(창이 열려 있든 트레이에 있든), 마지막 실행 뒤 6시간이 지났고, 전원이 연결돼 있고(끌 수 있음, 폰의 "충전 중에만"과 같은 키 `pregen_charging`), 절전이 아니고, 재생 중이 아니며 창이 앞에 있지 않을 때.
  뒤에서 돌던 실행은 재생이 시작되거나 창이 앞으로 오면 하던 곡까지만 하고 멈춥니다(폰의 규칙). 설정의 "지금 실행"은 한 곡씩 계속합니다. 앱을 끄면 멈추고 다음에 이어서 합니다.
  전원 상태는 `GetSystemPowerStatus`(`Win32_System_Power`, 이미 켜져 있는 기능), 절전은 C1의 `saving_battery`.
- 화면: `screens/settings/AheadRows.kt`(스위치, "전원 연결 중에만", 진행 줄과 "지금 실행/멈춤", 만든 것 목록은 폰의 `PregenMadePage`를 PC 대화 상자로). S1의 `StoragePage.kt`에 미리 만든 미러와 캔버스의 크기·지우기 한 줄(S1의 파일이라 줄을 내주는 함수만 더함).
  문자열은 폰의 `strings_pregen.xml` 그대로, PC에만 있는 말은 `strings_pc_ahead.xml`.

**(나) 듣는 곡의 아티스트 미리 준비** (`next/…/keep/ArtistSoon.kt`): 곡이 시작되면 그 곡과 다음 곡의 아티스트 기록(Apple의 색·사진·로고)을 미리 받아, 아티스트 화면이 바로 뜹니다. Spotify에는 묻지 않습니다.
- `ui/commonMain/…/keep/`으로 옮기고(Android 것은 `Build.FINGERPRINT`와 `Ci.on`뿐: 끄는 값을 주입), PC는 `app/Following.kt`에서 폰(`SirenApp.kt`의 플레이어 상태 따라가기)과 같이 부릅니다. 화면은 없습니다. 움직이는 사진은 C1의 "움직이는 커버" 스위치를 따릅니다.

- 확인: 폰의 Pregen·ArtistSoon 테스트가 옮긴 뒤 그대로 통과. PC 테스트(가짜 `Env`로: 재생이 시작되면 멈추는지, 전원이 빠져 있으면 시작하지 않는지, 끈 뒤 이어서 하는지). [실기기] "지금 실행" 뒤 좋아요 곡의 가사가 바로 뜨는지.

## 6. 캔버스가 놓이는 자리: C (사용자 카드 2026-12-25 10:17 KST "C 창 높이만큼 크게")

물은 것은 셋이었습니다(그림 `/mnt/project-files/pc-rebuild/canvas-place/`): A 커버 자리에서 정사각으로(추천했던 것), B 잘리지 않게 통째로 카드 위에 세워서, **C 창 높이만큼 크게, 카드는 영상 발치 위에**. 사용자가 C를 골랐습니다.

### 6.1 창 전체 플레이어 (`WholeSpot`에 더할 것, dp)

- 영상의 높이 = 위 줄 아래부터 창 끝까지(`h − Sizes.TOP`). 너비 = 높이 × 영상의 비(9:16이면 0.5625). 가운데 축은 커버와 같습니다(`left + cover / 2`).
- 조작 카드는 캔버스가 없을 때와 **같은 자리, 같은 크기**(`cardLeft`, `top + cover + GAP`, 높이 170). 그래서 캔버스가 있는 곡과 없는 곡 사이에서 카드와 가사는 움직이지 않고, 카드가 영상의 발치 위에 놓입니다.
- 너비가 카드 너비(`card`)를 넘는 넓은 영상은 좌우를 같게 잘라 카드 너비까지. 9:16보다 긴 영상은 위와 아래를 같게 자릅니다(폰의 규칙).
- 거울은 영상의 왼쪽과 오른쪽(커버의 거울과 같은 코드, 같은 거리). 위아래는 자리가 없습니다.
- 가사나 대기열을 닫아 커버가 창 가운데 설 때는 영상도 창 가운데, 같은 높이.
- F11 전체 화면과 창 크기 바꾸기에도 같은 규칙(높이를 따라 커짐).
- 캔버스가 없는 곡, 영상의 첫 장면이 오기 전, Apple의 움직이는 커버(정사각)는 지금처럼 커버 자리.
- 커버와 영상 사이는 겹쳐 넘깁니다(260 ms, 지금 커버가 바뀔 때의 값). 다듬는 것은 움직임 차례에.
- 숫자: 갤럭시 북 창(1186×754 dp) 영상 399×710, 카드 451×170이 영상의 아래 24 %를 가림. ROG Ally 창(1280×672 dp) 영상 353×628, 카드 398×170이 27 %.

### 6.2 오른쪽 패널 (`RightPanel.kt`의 "지금 재생")

- 영상은 패널 너비 그대로, 잘리지 않게(갤럭시 북 창에서 296×526 dp). 커버가 있던 자리에서 시작합니다.
- 곡 이름, 아티스트, 하트, 더 보기, 음질은 영상의 발치 위에(아래로 갈수록 어두워지는 바탕, 흰 글자).
- "다음 곡"은 영상 아래로 이어지고 패널이 스크롤됩니다(낮은 창에서는 제목 줄만 보임).

### 6.3 그림을 만든 방법

A는 0.9.0의 진짜 코드를 `PcAuditTest`로 그린 것 그대로입니다(틀고 있는 곡의 커버 자리에, 영상 장면을 대신하는 그림의 정사각 부분을 넣음). B와 C는 그 진짜 화면 위에 영상과 거울을 얹은 합성입니다.
조작 카드는 같은 화면을 검은 커버와 흰 커버로 두 번 그려서 카드만의 색과 투명도를 픽셀마다 구한 뒤 다시 얹었습니다(구한 판의 투명도 0.46 = 코드의 `PLATE` 값).
영상 장면은 틀고 있는 곡의 커버로 만든 대역이고, 모서리의 흰 표시는 영상 자리를 알리려고 그림에만 넣었습니다. 만든 스크립트와 바탕 그림은 `canvas-place/src/`.
C를 고른 뒤 같은 방법으로 두 장을 더 만들었습니다: `C_ROG_Ally_창.jpg`(1280×672 dp 창, 6.1의 숫자 그대로)와 `C_오른쪽_패널.jpg`(6.2; 곡 이름과 음질 표시는 창 전체 플레이어의 카드에서 떼어 온 진짜 글자). C2b의 그림 테스트는 이 두 장과 `C_창_높이만큼.jpg`에 견줍니다.
창 전체의 바탕으로 영상을 흐리게 까는 것(폰의 "캔버스 분위기")은 자리와 별개라 C2b 뒤로 미룹니다.

### 6.4 YouTube 영상(16:9)이 놓이는 자리 (2026-12-25 11:45 KST, 묻지 않고 정함)

두 가지가 이미 정해져 있어서 답이 하나로 좁혀집니다: 폰의 영상 규칙(사용자 카드 12-23: 영상은 자르지도 늘리지도 않고 **전체**, 자리는 커버의 가운데)과 C의 원칙(주어진 자리에서 가장 크게, 카드와 가사는 제자리, 카드는 영상 위에).
그래서 16:9에는 6.1의 "넓은 영상은 카드 너비로 잘라" 규칙을 쓰지 않습니다. 그림은 `/mnt/project-files/pc-rebuild/video-place/` 1~6.

- **가사나 대기열이 열려 있을 때**(`wholeTab != null`): 영상 전체가 카드 너비로 섭니다(`card` × `card ÷ 비율`). 가운데는 커버의 가운데. 커버는 폰처럼 제자리에서 줄며 영상이 됩니다(260 ms). 네 변의 미러는 영상을 따릅니다. 카드와 가사는 움직이지 않습니다.
  숫자: 갤럭시 북 창 451×254 dp, ROG Ally 창 398×224.
- **가사와 대기열을 닫으면**(`wholeTab == null`): 영상이 위 줄 아래의 창 전부에서 가장 크게 섭니다(너비 `min(w, (h − Sizes.TOP) × 비율)`, 창 가운데). 카드는 닫힌 상태의 제자리(가운데 아래)에서 영상 발치 위에 놓입니다.
  가사는 자막 한 줄(지금 줄과 번역)이 카드 바로 위(간격 10)에, 흰 글자 밑의 판(`PLATE`) 위에 놓입니다. 숫자: 북 1186×667(위아래로 21씩 미러), Ally 1117×628(좌우로 82씩 미러).
  "크게" 단추는 따로 두지 않습니다: PC에서는 카드의 가사 단추를 끄는 것이 폰의 "크게"입니다(`SongVideos.big`은 PC에서 쓰지 않음).
- 창 가득일 때, 재생 중이고 마우스가 2.7초(폰과 같은 시계) 가만히 있으면 카드, 닫기 단추, 마우스 포인터가 사라지고 자막 줄은 카드의 아래 끝 자리로 내려옵니다. 마우스를 움직이거나 키를 누르거나 화면을 건드리면 돌아옵니다. 멈춰 있을 때와 가사가 열려 있을 때는 사라지지 않습니다.
- F11 전체 화면: 같은 규칙이되, 영상은 위 줄 자리까지 써서 화면 가득(위 줄의 단추는 이미 마우스가 가까울 때만 보임).
- 영상 위에 놓이는 카드와 자막 줄 밑은 유리(그 자리의 영상을 흐리게)로 합니다. 흰 글자가 밝은 장면 위에서도 읽혀야 해서입니다. 장면당 그리는 시간이 눈에 띄게 늘면 판을 짙게 하는 것으로 물러서고 보고합니다.
  같은 카드가 캔버스(C) 위에도 놓이므로 구현은 하나입니다(`PlayCard`가 "움직이는 그림 위"인지 아는 것 하나). C2b가 판 그대로(0.46) 나가면 V1이 유리를 넣을 때 캔버스에도 같이 적용됩니다.
- **오른쪽 패널**: 커버의 정사각 자리는 그대로 두고 그 가운데에 영상 전체(패널 너비), 위아래는 정사각 안에서 영상의 미러. 이름 줄 아래는 움직이지 않습니다. 두 번 누르면 창 전체(지금 동작 그대로). 북 창에서 296×166.
- 아래 재생 줄의 작은 그림과 목록: 지금처럼 정지 그림(썸네일의 가운데 정사각).
- "영상" 단추: 영상인 곡에서만, 곡 이름 줄의 하트 왼쪽(카드와 패널 같은 자리, 한 구현). 처음은 꺼짐, 마지막 상태를 기억(폰과 같은 키 `song_video_on`).
- 세로나 4:3 영상: 같은 규칙(가사 옆에서는 카드 너비와 커버 높이 안에서 가장 크게, 닫으면 창 안에서 가장 크게).
- 달리 갈 수 있던 곳은 하나입니다: 가사 옆에서도 영상을 크게 하려고 가사 칸을 좁히는 것(창의 60 %까지). 영상인 곡과 아닌 곡을 오갈 때마다 가사 칸이 움직여서 택하지 않았습니다. 원하시면 한 줄로 바꿀 수 있습니다.
- 그림을 만든 방법은 6.3과 같습니다: 영상 썸네일의 가운데 정사각을 틀고 있는 곡의 커버로 넣어 진짜 화면을 다시 그리고(7bgxui ee1595ca, `PcAuditTest`), 그 위에 영상과 미러를 얹었습니다. 카드는 가사를 닫은 화면의 검은·흰 그림에서 구한 것입니다.
  영상 장면은 폰의 영상 계획 때 그린 대역(`video-play/src/frame169.jpg`)이고, "영상" 단추, 자막 줄, 유리는 그려 넣은 것입니다. 스크립트와 바탕 그림은 `video-place/src/`.

## 7. 새 라이브러리

- 영상 풀기·만들기: 없음. `windows` 0.62.2의 기능 `Win32_Media_MediaFoundation`.
- 가사 영상 읽기: 폰은 ONNX Runtime(`onnxruntime-android` 1.32.0)과 PaddleOCR 모델(약 16 MB, 한 번 받음)을 씁니다. PC는 먼저 Windows 자체의 글자 읽기(`Windows.Media.Ocr`, 같은 크레이트의 기능 `Media_Ocr`, 새 라이브러리 아님)를 CI의 Windows에서 재 봅니다.
  걸리는 점 둘: Microsoft 문서는 이 기능을 꾸러미로 설치된 앱에서만 지원한다고 적고 있고(실제로 되는지 재 봐야 함), Windows에 그 언어의 글자 읽기가 깔려 있어야 합니다.
  폰보다 못 읽으면 PC용 ONNX Runtime이 새 라이브러리로 필요하고, 그때 크기·라이선스와 함께 사용자께 카드로 여쭙니다.

## 8. 그만둔 직관성 조사에서 본 것 (계획 아님, 적어만 둠)

0.9.0을 여기서 빌드해 진짜 화면을 그려 본 데서 나온 것입니다. 기능 단계가 같은 곳을 지날 때 참고합니다.

① 곡 메뉴의 "재생목록에 추가"는 대기열에 넣는 것인데 패널은 "대기열"이라 부릅니다. ② 처음 홈(내 파일 모드)은 "폴더를 추가하거나 계정을 연결하세요"라면서 단추는 폴더 추가뿐.
③ 기본 창에서 패널이 열리면 설정의 부분 목록이 펼침 단추 뒤로 숨음. ④ 단추에 눌린 모습이 없음. ⑤ 왼쪽 메뉴 접힘과 페이지 너비 바뀜이 한 번에 튐.
⑥ 탐색·아티스트·돌아보기·곡 정보는 아직 폰 화면. ⑦ 내 파일을 틀 때 기기 메뉴에 "이 PC"뿐이고 이유를 말하지 않음. ⑧ 대기열의 ∞와 가사의 "Aa"에 말이 없음. ⑨ "새 플레이리스트" 대화 상자가 폰 양식.

## 9. 사용자께 여쭐 것

1. (정해짐) 캔버스가 놓이는 자리: C.
   YouTube 영상의 자리는 묻지 않고 정했습니다(6.4절). 가사 옆에서 영상이 작다고 느끼시면 가사 칸을 좁히는 쪽으로 바꿀 수 있습니다.
2. (전부터 열려 있음) 창 배치 셋 대신 틀 하나로 가도 되는지.

## 10. 2026-12-26 다시 견줌: PC 0.11.1에 아직 없는 것

2026-12-26 13:00 KST. 사용자 말씀(12:36 KST): "PC는 계속 모든 기능을 집어넣는 작업 시작".
1~9장의 단계는 K1(미리 준비, 스레드 "Get PC content ready ahead"가 하는 중)만 빼고 전부 PC 0.11.1에 들어갔습니다. 이 장은 그 뒤에 남은 것입니다. 옛 목록(1장)이 아니라 지금 코드로 다시 찾았습니다.

### 10.1 견준 것과 방법

- PC: `claude/project-thread-h2ucww` @ 4fffb5f6 (PC 0.11.1). 폰: `claude/project-thread-4ap90z` @ faa4468e (3.19.0 b206 뒤의 것까지: 코드 검토 여덟 묶음, 끊김 3차, 미니어처 홈 편집 `a1cf21c3`).
- **PC가 무엇을 가졌는지는 PC 줄기가 기준입니다.** PC 단계들이 폰 파일을 `next/`에서 `ui/commonMain`으로 옮긴 것(가사 도구, 공유, `YtmPlayer` 등)이 폰 줄기에는 아직 없습니다. PC 줄기는 폰 줄기를 c1875c4b까지 품고 있고 그 뒤 것(미니어처 홈 편집 등)은 PC 빌드 스레드가 합칩니다.
- 방법: ① 폰 설정의 모든 페이지(`SettingsPages.kt`의 33개 경로)를 줄 단위로 PC 설정(`SettingsList.kt`와 `…Rows.kt`)과 맞댐, ② 플레이어 ⋮, 곡 메뉴, 보관함, 옆 메뉴, 매니페스트의 인텐트 필터를 맞댐, ③ `ui/src/desktopMain`의 대역 파일을 전부 읽어 빈 껍데기를 찾음,
  ④ 폰 전용 코드에서만 쓰이는 문자열 620개를 머리말로 묶어 빠뜨린 기능이 없는지 다시 훑음, ⑤ PC 설정 줄마다 그 값을 읽는 코드가 있는지 확인.

### 10.2 결론

1. **큰 기능은 다 들어왔습니다.** 남은 것은 작은 구멍 여럿과, 폰에만 있다고 적어 두었지만 PC에도 같은 구실의 것이 있을 수 있는 것 둘(독점 출력, 스탠바이)입니다.
2. **껍데기만 있는 것은 셋**입니다(10.4절). 그중 하나는 버그에 가깝습니다: PC의 폴백 모드 스위치는 켜져 있어도 목록의 곡을 미리 알아보지 않습니다(`sawSong`이 아무것도 하지 않음).
3. **새 라이브러리는 하나도 필요 없습니다.** 독점 출력은 이미 승인되어 켜져 있는 `windows` 0.62.2의 `Win32_Media_Audio`로 됩니다(cpal 0.18.2는 공유 모드만 엽니다: 크레이트 소스 `host/wasapi/device.rs`에 `AUDCLNT_SHAREMODE_SHARED`가 박혀 있음).
4. **단계는 다섯**(G1, O1, L4, T1, A1)이고 **다섯 다 지금 시작할 수 있으며 나란히 돌릴 수 있습니다**(10.7절). 바탕은 `claude/project-thread-h2ucww`의 끝.
5. **사용자께 여쭐 것은 없습니다.** 묻지 않고 정한 것은 10.9절에 적었습니다.

### 10.3 아직 없는 것

| 기능 | 폰 | 지금 PC | 필요한 것 | 단계 |
|---|---|---|---|---|
| 폴백 모드가 목록의 곡을 미리 알아봄 | 목록의 줄이 그려질 때 `YtmFallback.saw(…)` (`ui/src/androidMain/…/browse/SawSong.kt`) | `ui/src/desktopMain/…/browse/SawSong.kt`가 `= Unit`. 재생 중인 곡과 Spotify의 다음 곡만 코어가 앎(`stand_in.rs`) | 폰의 파일을 `commonMain`으로(쓰는 것이 전부 공용) | G1 |
| Spotify로 보내기(좋아요·플레이리스트 곡) 설정 | 스위치, 상태(기다리는 수, 마지막으로 보낸 때, 실패 까닭), "지금 보내기" (`SyncGroup`) | 엔진은 돌고 있음(`SharedLikes`, `PcApp.kt:197`). 끌 수도, 상태를 볼 수도, 지금 보낼 수도 없음 | 설정 줄 | G1 |
| 곡 정보를 YouTube Music에서도 받기 | 스위치 `Looks.INFO_YTM` | 값은 공용 `SongInfoLoad`가 읽는데 줄이 없음 | 설정 줄 | G1 |
| Canvas 잠시 끄기 | ⋮ (`CanvasLook.toggleForNow`) | "커버로 보기 / 캔버스로 보기"(곡마다)만 있음 | ⋮ 한 줄 | G1 |
| 스탠바이 모드 | ⋮: 플레이어를 켜 둔 화면으로(화면 켜 둠, 막대 숨김) | 화면을 켜 두는 것은 영상이 나올 때뿐(`seen.rs stay_awake`) | 창 전체 플레이어의 ⋮ 한 줄(화면 켜 두기만) | G1 |
| 보관함의 최근 재생, 팟캐스트, 저장한 에피소드, 오디오북 | 보관함의 줄 넷(`browse/Library.kt`) | 보관함은 좋아요·플레이리스트·앨범·아티스트뿐. 검색에서는 팟캐스트가 나옴 | 보관함 화면에 들어가는 길(목록 화면은 공용에 이미 있음) | G1 |
| Spotify가 로그인을 끝냈을 때의 안내 | 공용 `SpotifyCard`가 "다시 연결"로 바뀜 | PC의 홈·보관함·옆 메뉴는 늘 같은 "Spotify 연결" | 그 세 곳의 글 | G1 |
| 음악 파일을 Siren으로 열기 | 다른 앱에서 연 음악 파일이 내 기기 음악으로 재생(`DefaultApp.kt`, 매니페스트 `audio/*`) | `Main.kt`가 파일 인자를 받지 않고 "연결 프로그램"에도 없음. 창에 끌어다 놓기는 됨 | 인자, 이미 떠 있는 Siren에 넘기기, 설치할 때 등록 | O1 |
| 가사: 구글 결과에서 찾기 | 숨은 WebView로 구글 결과의 링크를 읽음(`GoogleSearch.kt`) | `GoogleSearch.search = null`(네이버·다음·덕덕고·빙만) | PC의 숨은 페이지 | L4 |
| 가사: 앱 안 브라우저의 "이 가사 연결" | 자기 브라우저에서 찾은 페이지를 단추 하나로 연결(페이지에 그려진 그대로 읽음) | 사용자 브라우저로 검색을 열고 주소를 복사해 붙임. 스크립트로 채워지는 페이지는 읽지 못함 | PC의 자기 브라우저 창 | L4 |
| 앱 둘러보기(처음 켰을 때의 안내) | 카드로 한 장씩: 내 기기 음악, 기능, 메인 재생 고르기, 폴백 모드, 로그인(`settings/Tour.kt`) | 없음(`Tour.kt`는 CI의 화면 돌기). Client ID 안내만 계정 화면에 있음 | PC의 안내와 설정의 "앱 둘러보기" | T1 |
| 비트 그대로 내보내기 | 유선 무손실 스위치와 배지(USB DAC) | Windows 믹서를 거치는 공유 모드뿐(`output.rs`) | WASAPI 독점 모드 | A1 |
| 신호 경로 보기 | 설정 > 소리의 경로 카드와 신호 경로 확인 | "상태 복사" 글 속의 한 줄뿐 | 설정 > 소리의 카드 | A1 |
| 좋아요 곡 미리 준비, 아티스트 미리 준비 | `Pregen`, `ArtistSoon` | 없음 | 5.10절 | K1(하는 중) |

### 10.4 껍데기만 있는 것, 설정만 있고 뒤가 빈 것

- `ui/src/desktopMain/…/browse/SawSong.kt`: `internal fun sawSong(it: BrowseItem) = Unit`. 주석은 "PC에는 YouTube Music이 아직 없다(PC2 단계)"인데 PC에 YouTube Music이 들어온 지 오래입니다. 그래서 **설정의 "폴백 모드" 스위치는 반만 뒤가 있습니다**:
  재생하려는 곡은 코어가 대신 찾지만, 목록에서 Spotify가 못 트는 곡을 표시하거나 다음 곡의 대역을 미리 찾지 못합니다(`known.ahead()`가 목록의 곡마다 "틀 수 있음"으로 답함).
- `ui/src/desktopMain/…/lyrics/PhoneOnly.kt`: `GoogleSearch.search(q) = null`.
- `ui/src/desktopMain/…/browse/LyricsBrowser.kt`: 사용자 브라우저를 열 뿐(PC의 꼴이라 껍데기는 아니지만 폰의 것보다 못 읽는 페이지가 있음).
- 그 밖의 대역은 폰에만 뜻이 있는 것입니다: `OnDevice`(Android 기기 번역기), `SelfTest`·`Ci`·`LyricsProbe`·`Startup`(폰의 측정).
- PC 설정 줄 가운데 값을 읽는 코드가 없는 것은 찾지 못했습니다. `Shell.kt`의 "아직 없는 기능" 안내도 남은 것이 없습니다.
- 값은 PC가 읽는데 줄이 없는 것 가운데 **보임새에 관한 것**(커버 물들임 `AlbumWash.PREF`, `motion_over_canvas`, `artist_apple_look`, `shelf_titles_below`, 재생 막대의 `show_total`)은 꾸미기 스레드가 맡습니다(10.6절).

### 10.5 폰에만 있을 것 (2장에 더함, 만들지 않음)

2장의 목록에 더해 이번에 코드에서 확인한 것: 아래 막대 고치기와 눕힌 화면의 선 막대, 플레이어의 플래토 얼굴·볼륨 막대·띠, 캔버스 자르는 자리와 Wi-Fi에서만, 가사·곡 정보·다음 재생을 전체 화면으로 여는 설정, 통화 뒤 이어 재생,
업데이트 알림, 웹 로그인 요구 화면(`WebGate`), 음성 검색(`MEDIA_PLAY_FROM_SEARCH`), 휴대전화 소리 설정 열기, 블루투스 기기 찾기 권한, 서버를 모바일 데이터로, 차의 가사 줄, 워치 앱 설치와 업데이트, 위젯 탭.
**개발용 화면**(자가 진단, 검색 속도, 가사창 자동 측정, 프레임 기록 보내기, 출력 시험, "빼고 보기" 스위치들)은 사용자 기능이 아니라 만들지 않습니다. PC에는 같은 구실의 "상태 복사", 측정기, CI의 `SelfCheck`가 있습니다. 문제가 생겨 필요해지면 그때 만듭니다.

2장에서 **이번에 뺀 것 둘**: "대기 화면"(스탠바이)은 화면 켜 두기만 PC에 뜻이 있어 G1에, "유선 신호 경로와 유선 무손실 스위치"는 PC의 꼴(독점 출력)이 있어 A1에 넣었습니다. "이어폰 뽑으면 멈춤"은 PC에 이미 같은 동작이 있습니다(출력이 사라지면 멈춤, `PcVoice.onNoOutput`).

### 10.6 다른 스레드가 맡은 것 (여기서 계획하지 않음)

- **꾸미기**(스레드 "Expand customizing on phone and PC", 사용자 12:36 KST "모바일 pc 공통으로 커스터마이징 기능 확대"): PC 설정 > 화면의 색과 위 보임새 스위치들, 재생 막대·창 전체 플레이어·오른쪽 패널의 시크 물결·무지개 품질·**커버 바뀌는 모양**(`ui/ArtChange`), 앱 바탕 고르기와 커버 모양, 보임새 설정이 기기 사이를 오가는 것, 나중에 PC의 홈 보드와 옆 메뉴 고치기.
  캔버스 주변 빛의 세기와 따라오는 빠르기(`CanvasLook.PREF_GLOW`·`PREF_FOLLOW`)도 그쪽의 "앱 바탕"에 속합니다(PC는 클립의 평균색 하나를 창 바탕에 씀, `app/Following.kt`).
- **미리 준비** K1: "Get PC content ready ahead".
- **고장**: 캔버스와 움직이는 커버가 멈춰 있는 것("Get Spotify Canvas onto PC"), 커버 위에 뜨는 재생 단추가 듣지 않는 것("Make PC app feel like desktop"). 다음 PC 빌드로.
- **업데이트 서명**: 사용자의 12-23 결정으로 지금은 서명 없이.

### 10.7 단계 (다섯, 전부 지금 시작할 수 있음)

공통: 바탕은 `claude/project-thread-h2ucww`의 끝(지금 4fffb5f6). 4장의 규칙 그대로(자기 `strings_pc_<단계>.xml`을 세 언어로, 자기 `…Rows.kt`, `SettingsList.kt`에는 부르는 한 줄만, 보안은 폰과 같은 수준, 단계마다 회귀 테스트, 합치고 빌드하는 것은 PC 빌드 스레드만).
새 라이브러리·크레이트 없음. 필요해 보이면 멈추고 알립니다. 지시서에 없는 기능과 리팩터링은 제안만 합니다. 테스트를 지우거나 약하게 하지 않습니다.

| 단계 | 하는 일 | 모델·노력 | 자기 파일 | 남과 겹치는 곳 |
|---|---|---|---|---|
| G1 | 작은 구멍 일곱 | Opus medium | `browse/SawSong.kt`(공용으로), `screens/settings/GapRows.kt`, `shell/PlayerMenus.kt`, `shell/ShellState.kt`, `screens/library/*`, `strings_pc_gaps.xml` | `SettingsList.kt` 두 줄, `Shell.kt`·`HomeScreen.kt`·`SideMenu.kt` 몇 줄 |
| O1 | 음악 파일을 Siren으로 열기 | Opus medium | `Main.kt`, `PcFiles.kt`, `PcPlace*.kt`, `native/src/place.rs`, `build.gradle.kts`의 `handOver`(인자 파일), `strings_pc_open.xml` | `PcApp.kt` 함수 하나 |
| L4 | 구글 결과와 가사 브라우저 | Opus xhigh | `ui/desktopMain/…/lyrics/PhoneOnly.kt`, `ui/desktopMain/…/browse/LyricsBrowser.kt`, 새 `PcLyricsWeb.kt`, `native/src/web.rs`, `strings_pc_lyricsweb.xml` | `PcApp.kt` 한 줄 |
| T1 | 앱 둘러보기 | Opus medium | 새 `screens/tour/*`, `strings_pc_tour.xml` | `SettingsList.kt` 한 줄, `Shell.kt`·`PcApp.kt` 한 줄씩 |
| A1 | 독점 출력과 신호 경로 | Opus xhigh | `native/src/output.rs`와 새 `exclusive.rs`, `SongOut.kt`, `PcVoice.kt`, `screens/settings/SoundRows.kt`, `strings_pc_sound.xml` | 없음 |

겹치는 곳은 전부 "한두 줄을 다른 자리에 더하는" 것이라 합칠 때 손이 가지 않습니다. `shell/WholePlayer.kt`, `RightPanel.kt`, `PlayBar.kt`, `design/MovingCover.kt`는 **다섯 단계 어느 것도 건드리지 않습니다**(꾸미기와 캔버스 스레드의 자리).
먼저 할 차례를 정해야 한다면: G1(값이 싸고 반쯤 빈 스위치를 채움), A1(사용자가 무손실을 눈여겨 봄), O1, L4, T1.

#### G1. 작은 구멍 일곱 (Opus medium)

1. **`sawSong`**: `ui/src/androidMain/…/browse/SawSong.kt`를 `ui/src/commonMain`으로 `git mv`하고 `desktopMain`의 것을 지웁니다(한 요소에 구현 하나). `YtmFallback`은 이미 공용이고 PC는 `YtmFallback.finder = marker()`(`PcApp.kt:229`)를 이미 꽂아 두었습니다.
   회귀 테스트: Spotify가 못 트는 곡(`playable = false`)이 든 목록의 줄이 만들어지면 그 곡이 `YtmFallback`에 알려지고(대역 찾기가 불림), 폴백 모드가 꺼져 있으면 불리지 않음. 폰의 동작과 테스트는 그대로.
2. **Spotify로 보내기**: `GapRows.kt`의 `syncRows(app)`. 폰의 `SyncGroup`(`SettingsPages.kt:855`)과 같은 것: 스위치(`SpotifySync.PREF`, 켤 때 `backfillAsync()`), 상태 한 줄(`snapshot()`), "지금 보내기"(`flushAsync`). 문자열은 폰의 `sync_*` 그대로. 설정의 계정 부분, Spotify 계정 아래.
3. **곡 정보를 YouTube Music에서도**: 스위치 `Looks.INFO_YTM`(폰의 `info_ytm`, `info_ytm_note`). 설정의 일반 부분.
4. **Canvas 잠시 끄기**: PC의 ⋮(`shell/PlayerMenus.kt`)에 폰과 같은 줄(`CanvasLook.menuTitle()`이 주는 글, `toggleForNow()`). 캔버스가 꺼져 있으면 줄이 없습니다(폰과 같음).
5. **스탠바이 모드**: 창 전체 플레이어의 ⋮에만. 켜 있는 동안 화면을 켜 둡니다(`stayAwake`를 영상 때와 같은 간격으로 부름). 창 전체 플레이어를 나가면 저절로 꺼지고 저장하지 않습니다(폰의 `Standby`와 같은 규칙). 막대 숨기기는 PC에 뜻이 없어 넣지 않습니다.
   상태는 `ShellState`에, 부르는 곳은 `Shell.kt Follow()`. `WholePlayer.kt`는 건드리지 않습니다.
6. **보관함의 네 가지**: 보관함 화면(`LibraryScreen.kt`)의 탭 줄 끝에 "최근 재생", "팟캐스트", "에피소드", "오디오북". 화면이 Spotify를 보여 줄 때만(Spotify 모드, 통합 모드에서 Spotify에 로그인돼 있을 때). 누르면 공용 목록 화면(`Route.Listing`, 종류 `recent`·`shows`·`episodes`·`audiobooks`)이 열립니다.
   옆 메뉴에는 넣지 않습니다(길어지고, 옆 메뉴 고치기는 꾸미기 스레드의 일).
7. **로그인이 끝났을 때**: PC의 홈, 보관함, 옆 메뉴가 Spotify 연결을 권하는 세 곳에서 `auth.lapsed`이면 폰과 같은 글(`connect_again`). 글을 고르는 곳은 함수 하나로.

테스트: 위 1의 회귀 테스트, 설정 줄과 ⋮ 줄의 동작 테스트(`PcDrawRig`), 스탠바이가 플레이어를 나가면 꺼지는 것. [실기기] 폴백 모드를 켜고 Spotify가 못 트는 곡이 든 플레이리스트에서 그 곡이 이어서 나오는지, "지금 보내기".

#### O1. 음악 파일을 Siren으로 열기 (Opus medium)

- **무엇**: 탐색기에서 음악 파일을 "연결 프로그램 > Siren"으로 열면 그 파일이 바로 재생됩니다(폰: 다른 앱에서 연 파일이 내 기기 음악으로). 여러 개를 고르면 고른 차례로 대기열에. Siren이 이미 떠 있으면 그 Siren이 재생합니다(두 번째는 넘기고 끝남).
- **폴더는 더하지 않습니다.** 끌어다 놓기(`Dropped.kt`)는 파일의 폴더를 이 PC의 음악으로 더하지만, 열기는 그 파일만 한 번 재생합니다(다운로드 폴더의 파일 하나를 열었다고 폴더 전체가 들어오면 안 됨). 태그와 커버는 `siren-folders`가 읽는 그대로.
- **넘기기**: `OnlyOne`(`PcFiles.kt`)의 부름에 "열기"를 더합니다. 경로는 Siren 자기 폴더 안의 파일로 넘기고, 받는 쪽은 그것을 바깥에서 온 글로 다룹니다: 있는 보통 파일인지, 확장자가 PC가 읽는 음악 형식인지(`siren-folders`의 목록 하나를 같이 씀)를 다시 확인하고, 아니면 버립니다. 경로를 명령으로 실행하거나 셸에 넘기지 않습니다.
- **등록**: 설치할 때(`--place`, `native/src/place.rs`가 이미 쓰는 사용자 레지스트리 `HKCU`) 적고, 지울 때(`--uninstall`) 같이 지웁니다. 풀어서 쓰는 zip 실행은 등록하지 않습니다.
  **PC판에는 `Siren.exe`가 없습니다**(서명 없는 실행 파일을 Defender가 막아서 `javaw.exe @app\siren.args`로 뜸, `desktop/build.gradle.kts`의 `handOver`). 그래서 `Applications\Siren.exe` 방식은 쓸 수 없고,
  자기 이름의 형식(`HKCU\Software\Classes\Siren.Music`)을 만들어 여는 명령과 이름(`shell\open`의 `FriendlyAppName`)·아이콘(`app\siren.ico`)을 적고, 받는 확장자마다 `OpenWithProgids`에 그 이름을 올립니다.
  걸리는 것 둘을 **맨 먼저 CI의 Windows에서 확인**합니다: ① "연결 프로그램"에 뜨는 이름과 아이콘이 Java의 것이 아니라 Siren의 것인지(`AssocQueryStringW`의 `ASSOCSTR_FRIENDLYAPPNAME`으로 물어 볼 수 있음),
  ② 탐색기가 여는 명령은 시작 폴더가 파일의 폴더라서 `@app\siren.args`의 상대 경로가 맞지 않는 것(설치할 때 절대 경로로 쓴 인자 파일을 하나 더 두는 식으로 풂. `Siren.cmd`를 거치면 검은 창이 번쩍이므로 쓰지 않음).
  ①이 안 되면 멈추고 알립니다: 남는 길은 자기 실행 파일을 다시 만드는 것인데 그것은 서명(사용자의 12-23 결정)과 묶인 일이라 여기서 정하지 않습니다.
  **기본 앱으로 만들지 않습니다**(Windows도 앱이 스스로 못 하게 함): "연결 프로그램" 목록에 나타날 뿐이고 고르는 것은 사용자입니다. **`siren:` 같은 주소 형식은 등록하지 않습니다**(웹 페이지가 앱을 부를 수 있는 문을 만들지 않음).
- 테스트: 인자 읽기와 확인(없는 파일, 폴더, 음악이 아닌 확장자, 따옴표와 공백과 한글이 든 경로), 떠 있는 Siren에 넘기기, 등록 글자(명령의 따옴표). Windows에서만 되는 것은 `SelfCheck`의 한 단계(등록하고 지운 뒤 남은 키가 없는지). [실기기] 탐색기에서 열기, Siren이 꺼져 있을 때와 떠 있을 때.

#### L4. 가사 찾기의 남은 둘 (Opus xhigh)

5.9절에서 남은 것입니다. 웹 페이지를 앱 안에 띄우는 일이라 노력을 높게 잡았습니다. 창은 이미 있는 `native/src/web.rs`(wry, WebView2)를 씁니다.

- **구글 결과**(`GoogleSearch`): 폰과 같은 규칙. 숨은 페이지는 `https://www.google.com`에만 머물고(다른 주소는 거절), 그림을 받지 않고, 검색마다 버립니다. 페이지에서 앱으로 들어오는 다리는 없고, 결과 링크는 앱 쪽에서 스크립트의 답으로 읽습니다.
  로봇 확인이 뜨거나 9초 안에 답이 없으면 `null`(그러면 지금처럼 네이버·다음으로). 한 번에 하나.
  **자기 프로필에서 익명으로만**: YouTube 로그인 창의 프로필에는 구글 쿠키가 있으므로 절대 같이 쓰지 않습니다. Spotify 창의 프로필도 마찬가지입니다.
  `ui/desktopMain/…/lyrics/PhoneOnly.kt`의 `GoogleSearch`는 PC 앱이 꽂는 함수 하나를 부르는 꼴로(`MediaClips.engine`과 같은 방식).
- **가사 브라우저**(`LyricsBrowser.open`): PC의 자기 창. 위에 주소(읽기만), "이 가사 연결", 닫기. https만 열고, 다른 형식(앱 링크, 파일, `javascript:`)은 열지도 다른 프로그램에 넘기지도 않습니다. 새 창은 같은 창에서 열고, 내려받기와 파일 접근은 막습니다.
  페이지로 가는 다리는 없습니다. "이 가사 연결"을 누르면 앱 쪽에서 그 순간의 주소와 HTML을 읽어 폰과 같은 `link(url, html)`에 넘깁니다(HTML은 자료로만 다룸, 폰과 같은 크기 한도 `PAGE_MAX`).
  프로필은 로그인 창들과 따로이고 창을 닫으면 남기지 않습니다. WebView2가 없으면 지금의 방식(사용자 브라우저 + 주소 붙이기)으로 물러섭니다. 그 길은 남깁니다.
- 이 범위를 넘어야 되는 것(로그인한 구글, 다른 호스트, 페이지와의 다리)이 보이면 멈추고 알립니다.
- 테스트: 허용 주소 판정(폰의 `GoogleSearch.allowed`와 같은 표), 결과 링크 읽기(저장해 둔 결과 페이지로), 브라우저의 주소 규칙, 프로필이 로그인 창들과 다른 폴더인 것. Windows에서는 `SelfCheck`의 한 단계(자기 서버의 페이지로: 구글에는 CI에서 묻지 않음). [실기기] 스크립트로 가사를 채우는 페이지 하나를 연결해 보기.

#### T1. 앱 둘러보기 (Opus medium)

- **무엇**: 처음 설치해 켰을 때 한 번, 창 위의 대화 상자로 한 장씩(4장: 시트는 PC에서 대화 상자). 설정 > 정보의 "앱 둘러보기"에서 다시 볼 수 있습니다. 차례는 폰(사용자 12-12)과 같습니다:
  ① 이 PC의 음악(폴더 추가 단추, 끌어다 놓기) ② 기능 카드(PC에 있는 것만: 가사와 따라 부르기, 캔버스와 움직이는 커버, Siren 링크, 음악 서버, Spotify 무손실) ③ 메인 재생 고르기(Spotify / YouTube Music / 통합: 공용 `BrowseModel.pickSource`·`pickMode`, 폰의 `Accounts`가 부르는 그것)
  ④ Spotify면 Client ID 안내(계정 화면에 이미 있는 것을 그대로 엶)와 폴백 모드 ⑤ YouTube Music 로그인.
- **이미 쓰던 사람에게는 처음에 띄우지 않습니다**(설정 파일이 이미 있으면 본 것으로 표시). 새 기능 안내(`NewsPage`)와 겹치지 않게 폰의 규칙대로: 새로 설치한 날에는 둘러보기만.
- **디자인 고르기 카드는 지금 넣지 않습니다.** 꾸미기 스레드가 PC 설정 > 화면에 고를 것을 만든 뒤에, 그 설정과 같은 함수를 부르는 카드로 더합니다(그쪽의 부탁).
- 이름: `desktop/…/Tour.kt`(CI의 화면 돌기, `--tour`)는 그대로 두고 새 것은 `screens/tour/`에. 글은 PC의 말로 새로 씁니다(`strings_pc_tour.xml`, 세 언어).
- **그림 관문**: 새 화면이므로 빌드에 넣기 전에 갤럭시 북 창과 Ally 창의 그림(`PcAuditTest`)을 이 스레드("Rebuild the PC app properly")에 보내 디자인 규칙(스쿼클, 유리, 커버는 늘 전부, Material 없음)을 확인받습니다.
- 테스트: 새 설치에서만 뜨는 것, 건너뛰기와 다시 보기, 메인을 고르면 공용 값이 바뀌는 것, 그림 테스트.

#### A1. 독점 출력(비트 그대로)과 신호 경로 (Opus xhigh)

폰의 유선 무손실(W2)과 신호 경로의 PC 꼴입니다. 폰에서는 USB DAC로, PC에서는 WASAPI 독점 모드로 같은 것을 합니다.

- **스위치**: 설정 > 소리에 "독점 출력(비트 그대로)". **기본은 꺼짐.** 켜면 Siren의 엔진이 내는 소리(이 PC의 파일, 음악 서버, YouTube Music)가 Windows 믹서를 거치지 않고 곡의 원래 샘플 속도와 비트 깊이로 장치에 갑니다.
  그동안 다른 프로그램의 소리는 그 장치에서 나지 않습니다(스위치의 설명에 적음). 재생이 멈추면 장치를 놓습니다.
- **Spotify는 다릅니다**: PC의 Spotify 무손실은 Soloist라는 다른 프로그램이 직접 냅니다. A1은 건드리지 않고, 신호 경로 카드에 "Spotify가 직접 냄"이라고만 적습니다.
- **규칙은 폰의 W2 그대로**: 이 모드가 움직이는 동안 크로스페이드·페이드·ReplayGain·밸런스·잠자기 타이머의 줄어드는 소리가 쉽니다. 공용 재생기가 묻는 `WiredRules`(`local/LocalPlayback.kt`의 인터페이스, PC는 지금 빈 기본값)를 PC가 자기 것으로 채웁니다(폰의 것은 `output/WiredLossless.kt`). 새 규칙을 만들지 않습니다.
  "비트 그대로"라는 말은 코어의 섞기가 소리를 건드리지 않았다고 답할 때(`siren-audio/src/mixer.rs`의 `plain`)와 Siren의 음량이 100 %일 때만 붙이고, 아니면 "독점 출력"이라고만 적습니다.
- **장치가 그 형식을 못 받으면** 장치가 받는 것 가운데 가장 가까운 형식(같은 계열의 배수 속도 먼저)으로 엔진이 바꾸어 내고, 품질 줄과 카드에 그렇게 적습니다. 독점을 얻지 못하면(다른 프로그램이 쥐고 있거나 장치 설정이 막음) 공유 모드로 틀고 한 번 알립니다. **독점이라는 말은 실제로 그렇게 열렸을 때만** 씁니다.
- **만드는 법**: cpal 0.18.2는 공유 모드만 여므로 독점은 `windows` 크레이트의 `IAudioClient`(`AUDCLNT_SHAREMODE_EXCLUSIVE`, 이벤트 방식)로 `native/src/exclusive.rs`에. 공유 모드의 길(cpal)은 그대로 둡니다. 시작 전에 cpal의 새 릴리스 노트에서 독점 지원이 생겼는지 한 번 확인합니다(생겼어도 버전 올리기는 PC 빌드 스레드와 상의).
  소리 스레드의 규칙(CLAUDE.md): 잠금, 메모리 할당, 파일 접근, 패닉 없음. `unsafe`마다 `// SAFETY:`. f32에서 장치의 정수 형식으로 바꾸는 것은 미리 잡아 둔 버퍼에서.
- **신호 경로 카드**(설정 > 소리): 소스(형식·속도·비트) → Siren 엔진(바꾼 것이 있으면 무엇을) → 출력(공유: Windows 믹서의 속도 `mix_rate` / 독점: 장치가 연 형식) → 장치 이름. 글은 폰의 `bpa_*`를 쓸 수 있는 데까지.
  품질 줄은 **글을 만드는 곳만** 고칩니다(`SongOut.kt`의 보고, 품질 낱말). 그리는 파일(`PlayBar.kt`, `WholePlayer.kt`, `RightPanel.kt`)은 건드리지 않습니다.
- 테스트: 형식 고르기(가짜 장치 표로: 44.1/48/96/192 kHz, 16/24/32비트, 못 받는 형식), 독점 실패 때 공유로 물러서기, 규칙이 폰과 같은 답을 내는 것, 콜백에서 할당이 없는 것. CI의 Windows에는 소리 장치가 없을 수 있으므로 `SelfCheck`는 "장치가 없으면 건너뜀"을 적고 넘어갑니다.
  **[실기기]** 사용자의 PC와 DAC에서: 44.1 / 48 / 96 kHz 곡을 이어서, 재생 중 다른 프로그램 소리, 재생 중 DAC를 뽑기, 절전에서 돌아온 뒤, 스위치를 끈 뒤 공유로 돌아오는지, "상태 복사" 글. 클라우드에는 DAC가 없어 들어 볼 수 없습니다.

### 10.8 문서와 코드가 달랐던 곳

- 2장은 "대기 화면"과 "유선 신호 경로·유선 무손실"을 폰에만 있을 것으로 적었는데, 코드로 보면 PC에도 같은 구실의 것을 둘 수 있습니다(G1의 5, A1). 2장은 역사로 그대로 두고 이 장에서 고칩니다.
- 5.9절의 이름은 "가사 영상 읽기, 구글 가사 검색, 가사 브라우저"인데 들어간 것(L3)은 가사 영상 읽기뿐입니다. 남은 둘이 L4.
- `SawSong.kt`의 주석("PC에는 YouTube Music이 아직 없다")은 3.10.0 때의 것으로 지금 사실이 아닙니다.
- 코디네이터가 준 폰 기준(bfb8c2b0)보다 폰 줄기가 앞서 있습니다(faa4468e: 미니어처 홈 편집이 이미 합쳐짐, PC는 그 보드를 빼고 목록 편집을 유지하도록 906ad7fd).
- 메모(프로젝트 기억)에는 꾸미기 스레드의 이름이 "Plan design customization like ZYX"인데 지금 이름은 "Expand customizing on phone and PC"입니다.

### 10.9 묻지 않고 정한 것 (사용자가 원하면 바꿈)

1. 보관함의 네 가지는 옆 메뉴가 아니라 보관함 화면의 탭 줄 끝에.
2. 스탠바이 모드는 창 전체 플레이어에서만, 화면 켜 두기만.
3. 파일을 Siren으로 열면 그 파일만 재생하고 폴더는 더하지 않음. 기본 앱 등록은 하지 않고 "연결 프로그램"에만.
4. 둘러보기는 새로 설치한 사람에게만 처음에 뜸. 디자인 카드는 꾸미기 뒤에.
5. 독점 출력은 기본 꺼짐, 못 얻으면 공유로 물러섬.
6. 개발용 화면들은 PC에 만들지 않음.

### 10.10 그림 확인에서 새로 본 것 (2026-12-26 14:10 KST)

- **T1(앱 둘러보기)의 그림 확인 두 번, 통과.** 처음에 짚은 다섯(단계마다 강조 단추 하나, 첫 단계의 키보드 자리는 "다음", "설정 ›"에서 줄이 끊기지 않게, 너비 560, 옆을 눌러도 닫히지 않게)이 `claude/project-thread-p1hh39` @ 7d61a93e에서 고쳐졌고, 새로 설치한 사람이 보는 길 전체(한국어·영어·일본어)와 어두운 테마에서 겹치거나 잘리는 곳이 없습니다. 글에 적힌 설정 이름은 세 언어 모두 실제 이름과 같습니다. 그림은 `/mnt/project-files/pc-tour/`. 넘기기 전에 코딩 스레드가 볼 것 하나: 5단계에서 연 음악 서버 창 둘레로 둘러보기 창이 비치면 그동안 둘러보기를 그리지 않기.
- **제안(지시서에 없음, 만들지 않음): 한글이 낱말 중간에서 줄이 바뀝니다.** 둘러보기 그림에서 "나 / 와요", "있어 / 요.", "곡 / 은". PC의 글(`desktop/…/design/Design.kt`의 `Words`, 설정 줄의 설명)은 그냥 `BasicText`라 Compose의 기본 줄바꿈을 그대로 씁니다. 폰의 Compose 글도 같은 기본을 쓰고, 업데이트 창의 릴리스 노트만 3.16.0에서 `LineBreak.WordBreak.Phrase`로 낱말 사이에서 끊게 해 두었습니다(`next/…/settings/UpdateOffer.kt`). 그 방식은 Android에만 있습니다(PC의 `ui-text-desktop` 1.13.0에는 `WordBreak`가 없음을 jar에서 확인). 고친다면 폰은 공용 글 모양에 같은 줄바꿈을 넣고, PC는 글을 그리는 한 곳에서 낱말 안의 한글 사이에 줄바꿈 금지 문자(U+2060)를 넣는 식입니다. 모든 글의 줄이 달라져 그림 비교 테스트를 다시 떠야 하고, 사용자가 말한 적 없는 것이라 급하지 않습니다.
