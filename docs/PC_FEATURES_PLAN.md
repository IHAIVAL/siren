# Siren PC: 폰의 기능을 전부 들이는 계획

2026-12-25 09:40 KST. 사용자 말씀(09:23 KST): "직관성은 그냥 해본말인데 사실 나도 잘 몰라. 그거보단 pc에도 기능 다 넣는걸 우선으로 하자".
그 앞(09:17 KST): "지금 PC에서 캔버스 어케봄". 그래서 직관성 조사는 그만두었고, 움직임(애니메이션)은 기능 뒤로 미룹니다.
이 문서는 `docs/PC_FOUNDATION_PLAN.md`(기초 F0~F6, PC 0.9.0으로 나감) 다음 차례입니다. 앱 코드는 이 브랜치에서 바꾸지 않았습니다.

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
