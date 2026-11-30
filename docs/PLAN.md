# Prism 포크 음악 클라이언트 지시서

기준일 2026-11-29

이 문서는 Claude Code가 그대로 따라 실행하는 작업 지시서입니다. Prism(MIT)을 포크해 폴드·태블릿용 음악 클라이언트 Siren을 만들며, 1차 목표는 화면 디자인을 바꾸지 않고 기능만 갖추는 것입니다.

## 1. 진행 방법

Claude Code는 아래 규칙으로 작업합니다.

1. 2~5절을 읽고 저장소에서 사실 관계를 직접 확인합니다. 문서와 코드가 다르면 코드를 따르고 차이를 보고합니다.
2. 6절의 마일스톤을 순서대로 진행합니다. 완료 기준을 모두 채우고 사용자 확인을 받은 뒤 다음 마일스톤으로 넘어갑니다.
3. 7절에서 기본값이 "없음(필수)"인 항목은 임의로 정하지 않고 묻습니다. 나머지는 "결정" 칸이 비어 있으면 기본값으로 진행합니다.
4. 완료 기준의 [실기기] 항목은 체크리스트로 정리해 사용자에게 요청합니다. 결과를 받기 전에는 완료로 표시하지 않습니다.
5. 테스트가 실패하면 테스트를 지우거나 약화하지 않습니다. 원인이 환경 차이, 원본에도 있던 실패, 내 변경 가운데 무엇인지 가려 보고합니다. 이 문서가 삭제하거나 숨기라고 한 기능의 테스트를 정리하는 것은 예외이고, 정리한 목록을 보고합니다.
6. 이 문서에 없는 기능 추가나 리팩터링은 하지 않습니다. 필요해 보이면 제안만 합니다.
7. 진행 상황과 결정 사항을 `docs/PROGRESS.md`에 적어, 다음 세션이 이어받을 수 있게 합니다.

## 2. 목표와 범위

1차는 YouTube Music을 뺀 원본 기능이 포크에서 그대로 동작하고, 아래 네 가지가 추가된 상태까지입니다.

- 포크 독립: 자체 패키지, 서명, 업데이트 경로 (M1)
- 접힘↔펼침 전환 때 보던 화면 유지 (M3)
- Manrope 폰트와 사용자 폰트 (M4)
- 홈 화면 위젯 (M5)

| 항목 | 결정 |
| --- | --- |
| 용도 | 본인과 지인 몇 명. 스토어 없이 APK를 GitHub Releases로 배포 |
| 음원 소스 | 기기 음악과 Spotify. YouTube Music은 삭제하고 Apple Music은 보류 (8절) |
| 대상 기기 | Galaxy Z Fold6(접은 화면, 펼친 화면), Galaxy Tab S10+(가로, 세로) |
| 언어 | 새 코드는 Kotlin. 기존 Java는 그대로 두고 필요할 때만 변환 |
| 폰트 | Manrope Variable 내장, 사용자 폰트 불러오기 |
| 유지 기능 | 비트퍼펙트(DAC 설정, Bit-Perfect Assist 포함) |
| 1차에서 하지 않는 것 | Cider 스타일 디자인 이식, 레이아웃 재배치, 새 화면 효과, Apple Music (8절) |

## 3. 지켜야 할 규칙

아래 규칙은 모든 마일스톤에 적용됩니다.

**하지 않는 것**

- 1차에서는 화면 디자인, 레이아웃, 애니메이션을 바꾸지 않습니다. 기능에 필요한 설정 항목만 기존 스타일로 추가합니다. 예외: `docs/UI_DIRECTIVE_U1.md`에 적힌 항목.
- Cider의 코드, 아이콘, 이미지, 오디오 프리셋을 가져오지 않습니다. Cider APK를 디컴파일해 구현을 참고하지도 않습니다.
- DRM을 우회하거나 스트리밍 음원을 추출·저장하는 기능을 만들지 않습니다.
- 프록시나 VPN으로 지역 제한을 우회하는 코드를 넣지 않습니다.
- 남의 토큰을 가져다 쓰지 않습니다. Apple Music 웹 플레이어나 Cider 서버의 토큰이 여기에 해당합니다.
- 원본 저장소 `Bundelldebug/prism-music-android`에 push하거나 PR을 열지 않습니다.

**비밀값**

- 서명 키(`*.jks`)와 비밀번호는 저장소, APK, 로그 어디에도 넣지 않습니다.
- 사용자가 앱에서 입력하는 토큰과 API 키는 기존 `SecureVault`로 저장합니다.
- 빌드에 필요한 로컬 값은 git이 무시하는 `local.properties`, `keystore.properties`에 둡니다.

**보안**

원본의 보안 장치를 약화하지 않고, 새로 만드는 코드에도 같은 수준을 적용합니다.

- `allowBackup=false`, 평문 통신 금지(`network_security_config`)
- WebView 오리진 허용 목록과 브리지 nonce (`SpotifyWeb`)
- API 호스트 허용 목록 (`Spotify.isAllowedApiUrl`)
- 업데이트 APK의 패키지명·서명 인증서 검증 (`Updater.verifyDownloadedApk`)

**코드**

- 새 Kotlin 파일은 기존과 같은 패키지 `com.oneuibook.prism`에 둡니다. 기존 Java 멤버가 대부분 package-private이라 다른 패키지에서는 접근할 수 없습니다.
- Java에서 호출할 Kotlin API는 `object`와 `@JvmStatic`으로 노출합니다.
- Java 파일을 Kotlin으로 대량 변환하지 않습니다. 변환이 필요하면 동작 변경 없는 별도 커밋으로 하고 테스트 통과를 확인합니다.
- 기존 멤버의 이름을 바꾸기 전에 테스트에서 그 이름을 검색합니다. 테스트가 private 멤버를 이름으로 리플렉션하는 곳이 약 40군데라, 이름이 바뀌면 컴파일은 되고 실행 때 깨집니다.
- 앱에 포함되는 라이브러리는 Kotlin 표준 라이브러리 외에는 추가 전에 이유를 알리고 승인받습니다. 원본은 외부 라이브러리가 없습니다.
- Jetpack Compose는 1차에 넣지 않습니다(7절).
- 문자열을 추가하면 영어, 한국어, 일본어 세 파일에 모두 넣습니다.

**Git과 라이선스**

- 원격은 `origin`이 사용자 포크, `upstream`이 원본(읽기 전용)입니다.
- 마일스톤마다 브랜치(`m0-gradle` 등)에서 작업하고, 사용자 확인을 받은 뒤 `main`에 병합합니다.
- 커밋 하나에는 한 가지 변경만 담고, 메시지 앞에 마일스톤 번호를 붙입니다. 예: `M1: remove YtmVpn`
- `LICENSE`의 원본 저작권 문구를 유지하고 포크 저작권 줄을 추가합니다.
- 앱 이름과 아이콘에 Spotify, Apple Music, Cider 상표를 쓰지 않습니다. 소스 이름으로 표시하는 것은 예외입니다.

## 4. 기준 코드

포크 기준은 [Prism](https://github.com/Bundelldebug/prism-music-android) 커밋 `2cde1c7`(v9.5.31, versionCode 254, 2026-11-28)입니다. 아래는 이 커밋에서 확인한 사실입니다.

**구조**

- Java 파일 31개, 약 2.7만 줄이 패키지 `com.oneuibook.prism` 하나에 있습니다. AndroidX를 포함해 외부 라이브러리가 없습니다.
- 소스 배치는 이미 Gradle 표준과 같습니다: `app/src/main/java`, `app/src/main/res`, `app/src/main/AndroidManifest.xml`
- minSdk 31, targetSdk 35, Java 11 수준으로 컴파일하고, 코드 축소(R8)는 쓰지 않습니다.
- UI는 XML 레이아웃 없이 커스텀 View와 AGSL 셰이더로 직접 그립니다.
- 탭은 홈, 탐색, 보관함, 설정 네 개이고 검색은 별도 버튼입니다.
- 문자열은 영어(기본), 한국어, 일본어 세 벌입니다. 일본어 파일에는 `upl_*` 7개가 빠져 있습니다.

**빌드와 테스트**

- `build.ps1`은 Gradle 없이 aapt2, javac, d8, zipalign, apksigner를 차례로 부릅니다. Windows 전용이고 툴체인 경로(`PRISM_TOOLCHAIN` 또는 `toolchain.path`)가 필요합니다.
- `tests/ui/PrismUiTest.java`에 Robolectric 테스트 18개가 있습니다. 화면 크기별 스크린샷과 보안 점검을 포함합니다. 스크린샷은 PNG로 저장만 하고 비교하지 않습니다.
- `tests/ui/run.ps1`은 저장소 밖 폴더(`../OneUI_Viewer_Android/tests/ui/.cache`)의 의존성을 쓰므로, 이 저장소만으로는 테스트가 실행되지 않습니다.
- YouTube Music과 VPN 단언은 테스트 18개 중 6개 메서드에 섞여 있습니다.

**코드 지도**

| 영역 | 파일 | 1차에서 |
| --- | --- | --- |
| 앱 골격, 탭별 페이지 스택, 소스 전환 | `MainActivity` | 수정 (M1, M3) |
| 홈·탐색·보관함·상세·검색 화면 | `Pages`, `Page`, `Widgets` | 최소 수정 |
| 설정 화면 | `Settings` | 수정 (M1, M3, M4) |
| 플레이어, 가사·대기열 패널 | `NowPlaying`, `Lyrics`, `LyricsTranslate` | 최소 수정 (M3) |
| 탭바, 미니플레이어, 사이드바, 헤더, 유리 효과 | `Dock`, `Sidebar`, `Header`, `Glass`, `GlassMenu` | 판정 위임만 (M3) |
| 테마, 치수, 폰트 | `Ui` | 수정 (M3, M4) |
| 기기 음악, 재생 서비스, 미디어 세션 | `LocalMusic` | 유지. M5 위젯이 여기에 연결 |
| Spotify API와 인증(PKCE), 재생 상태 | `Spotify`, `Player` | 수정 (M1) |
| Spotify 재생: 숨긴 WebView + Web Playback SDK | `SpotifyWeb` | 유지 |
| YouTube Music과 프록시 우회 | `YouTubeMusic`, `YtmVpn` | 삭제 (M1) |
| 비트퍼펙트, 오디오 정보, Bit-Perfect Assist | `BitPerfect`, `AudioInfo`, `NpuAudio` | 유지 |
| 이퀄라이저, AOD 화면 | `Eq`, `AodOverlay` | 그대로 둠 (7절) |
| 통합 플레이리스트, 청취 리캡 | `UnifiedPlaylist`, `Recap` | 유지 |
| 토큰 암호화 저장 | `SecureVault` | 유지 |
| 앱 내 업데이트 | `Updater` | 수정 (M1) |
| 이미지 캐시, 아이콘 | `Img`, `Icons` | 유지 |

`YouTubeMusic`을 삭제할 때(M1)는 "유지"나 "최소 수정"으로 적힌 파일에서도 해당 분기를 걷어냅니다. 이 클래스를 참조하는 파일은 `LocalMusic`, `MainActivity`, `NowPlaying`, `Pages`, `Player`, `Settings`, `SpotifyWeb`, `UnifiedPlaylist`이고, `Recap`, `Sidebar`, `Icons`, `Widgets`에는 `ytm` 분기가 있습니다.

**이미 구현돼 있는 것**

아래는 새로 만들지 않고 검증만 합니다.

- 화면 구간별 레이아웃이 있습니다. 펼친 폴더블은 오른쪽 세로 탭 레일(기본) 또는 태블릿 UI(설정 `unfold_ui`)이고, 태블릿은 상단 탭과 사이드바입니다.
- 플레이어는 폭 600dp, 높이 480dp 이상에서 2단(왼쪽 커버와 컨트롤, 오른쪽 가사나 대기열)입니다. 태블릿은 대기열을 연 채 시작하고, 폴더블 레일 화면은 가사나 대기열을 열기 전까지 가운데 정렬입니다.
- 구간 판정은 여러 곳에 흩어져 있습니다: `Dock.railFor`, `Dock.wideRailFor`, `Dock.tabletFor`, `NowPlaying`의 600×480 조건 두 곳, `AodOverlay`의 같은 조건, `Ui.cover`, `Settings.isFoldable`. `Ui.wideInner`는 호출하는 곳이 없습니다.
- 접거나 펴면 Activity가 다시 만들어집니다. `MainActivity.onSaveInstanceState`는 현재 탭, 플레이어 열림 여부, 탭바와 헤더 위치만 넘깁니다. 탭 안의 페이지 스택과 스크롤 위치는 복원되지 않습니다.
- 알림·잠금화면 제어와 백그라운드 재생(`LocalMusic$PlaybackService`), 가사 제공자와 우선순위, 통합 플레이리스트가 있습니다.
- Spotify 코드는 2026-02 개발자 모드 규칙에 맞춰져 있습니다. 새 엔드포인트를 먼저 부르고 옛 엔드포인트로 대체합니다.
- 폰트는 `Ui.init`의 `regular`, `medium`, `semibold`, `bold`, `heavy` 다섯 필드(굵기 400~800)로 모여 있고, 텍스트 뷰는 `Ui.text`로 만듭니다.

**없는 것**

- 홈 화면 위젯은 없습니다(M5에서 새로 만듭니다). `Widgets.java`는 화면 안의 카드, 행, 칩 컴포넌트입니다.
- Gradle 설정, Kotlin 코드, CI가 없습니다.

## 5. 작업 환경

빌드와 실기기 확인이 필요하므로 Windows PC의 로컬 Code 세션에서 진행합니다.

- 필요한 도구는 JDK 21, Android SDK(platform 35, build-tools 35, platform-tools), Git입니다. Gradle 래퍼를 처음 만들 때는 Gradle도 필요합니다. 없으면 설치 방법을 제안하고 승인받은 뒤 설치합니다.
- 프로젝트 경로에 한글 등 비ASCII 문자가 없게 클론합니다. 사용자 폴더 이름이 한글이면 Android SDK 경로와 `GRADLE_USER_HOME`도 ASCII 경로로 둡니다. 원본 `build.ps1`도 같은 이유로 ASCII 경로에 복사해서 빌드합니다.
- 클라우드 Code 세션은 코드 읽기와 문서 작업에만 씁니다. 2026-11-29에 확인했을 때 Google Maven(`dl.google.com`), Maven Central, Gradle 배포 서버 접속이 거부되어 Gradle 빌드를 할 수 없었습니다.
- 실기기는 폴드6과 탭 S10+를 USB 디버깅으로 연결하고 `adb devices`로 확인합니다.
- GitHub 작업(포크, 클론, 릴리스)은 Claude Code가 직접 처리하고, 사용자가 해야 하는 클릭은 하나씩 안내합니다.
- Gradle, AGP, Kotlin, Robolectric 버전은 기억으로 정하지 않습니다. 착수 시점의 안정 버전을 공식 릴리스 노트에서 확인해 고정합니다.

M0 이후의 표준 명령입니다(PowerShell).

```
.\gradlew.bat assembleDebug        # 디버그 APK
.\gradlew.bat testDebugUnitTest    # Robolectric 테스트
.\gradlew.bat assembleRelease      # 서명된 배포 APK (keystore.properties 필요)
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## 6. 마일스톤

순서는 M0 → M1 → M3 → M4 → M5입니다. M2(Apple Music)는 보류되어 번호를 비워 두었습니다(8절).

| 단계 | 하는 일 | 사용자 준비물 |
| --- | --- | --- |
| M0 | Gradle 전환, Kotlin 사용 준비. 앱 동작 변경 없음 | 도구 설치 승인, Spotify 개발자 앱(이름 `Siren`, Client ID, Redirect URI `prismmusic://callback` 등록) |
| M1 | 자체 패키지·서명·업데이트 경로, YouTube Music과 `YtmVpn` 삭제 | 서명 키 백업 위치, Spotify 대시보드에 Redirect URI `sirenmusic://callback` 추가 |
| M3 | 화면 구간 검증, 접힘↔펼침 상태 유지 | 폴드6과 탭 S10+ USB 연결 |
| M4 | Manrope와 사용자 폰트, 첫 배포 | 지인 기기 1대 |
| M5 | 홈 화면 위젯 | 없음 |

### M0. Gradle 전환

빌드를 Gradle로 옮기고 Kotlin을 쓸 수 있게 합니다. 앱 동작은 바꾸지 않습니다. Kotlin 컴파일, 테스트 의존성, 이후 라이브러리 추가를 한 도구로 관리하기 위한 단계입니다.

작업

1. 사용자 GitHub 계정 `IHAIVAL`에 원본을 `siren`이라는 이름으로 포크하고 클론합니다. `upstream` 원격을 추가하고 기준 커밋 `2cde1c7`에 태그 `fork-base`를 답니다.
2. 작업 브랜치는 `fork-base`에서 만듭니다. 원본 `main`이 `2cde1c7`보다 앞서 있으면 차이를 보고하고, 포크의 `main`을 `fork-base`로 맞출지 확인받습니다.
3. Gradle 래퍼, `settings.gradle.kts`, `app/build.gradle.kts`를 추가합니다. 이 단계에서는 `namespace`와 `applicationId`가 모두 `com.oneuibook.prism`입니다.
4. 매니페스트의 `package`, `versionCode`, `versionName`, `<uses-sdk>`를 Gradle 설정으로 옮깁니다. 원본과 같게 Java 11, minSdk 31, targetSdk 35, compileSdk 35, `isMinifyEnabled = false`로 둡니다.
5. `tests/ui/PrismUiTest.java`를 `app/src/test/java/com/oneuibook/prism/`로 옮기고 JUnit 4와 Robolectric을 `testImplementation`으로 추가합니다. `isIncludeAndroidResources = true`, 시스템 속성 `prism.output`, `run.ps1`이 넘기던 JVM 옵션 `--add-opens=java.base/java.io=ALL-UNNAMED`를 설정합니다.
6. Kotlin을 켜고, 앱 동작에 영향이 없는 Kotlin 파일 하나와 그 단위 테스트를 추가해 Java와 Kotlin 혼용 빌드를 확인합니다.
7. 일본어 문자열 파일에 빠진 `upl_*` 7개를 채웁니다. Gradle release 빌드의 lint가 누락 번역을 오류로 막을 수 있습니다.
8. `.gitignore`에 Gradle 산출물, `local.properties`, `keystore.properties`를 추가합니다. 주석과 한 줄로 붙어 버린 `tests/ui/.cache/` 항목도 고칩니다.
9. 3절과 5절을 요약한 `CLAUDE.md`를 저장소 루트에 만들고, 이 문서를 `docs/PLAN.md`로 넣습니다.
10. README의 빌드 안내를 Gradle 명령으로 바꾼 뒤 `build.ps1`과 `tests/ui/run.ps1`을 삭제합니다.

완료 기준

- `.\gradlew.bat assembleDebug`가 성공합니다.
- `.\gradlew.bat testDebugUnitTest` 결과를 기준선으로 `docs/PROGRESS.md`에 기록합니다. 전환 실수로 생긴 실패는 고치고, 남은 실패는 원인 분류와 함께 적습니다. 이후 마일스톤은 이 기준선보다 실패가 늘지 않아야 합니다.
- 빌드된 APK의 패키지명, minSdk, targetSdk, 권한, 컴포넌트가 원본 매니페스트와 같습니다. `aapt2 dump badging`과 `aapt2 dump xmltree`로 비교합니다.
- [실기기] 폴드6에서 기기 음악 재생, Spotify 로그인과 재생, 접었다 펴기가 동작합니다.
- [실기기] 원본 Prism이 설치돼 있으면 서명이 달라 덮어쓸 수 없습니다. 지우면 그 앱의 데이터(통합 플레이리스트, 리캡)가 복구되지 않으니, 먼저 알리고 동의를 받은 뒤 지웁니다.

### M1. 포크 독립과 정리

원본과 나란히 설치되는 독립 앱으로 만들고, YouTube Music과 프록시 우회 코드를 걷어냅니다.

작업

1. `applicationId`를 `io.github.ihaival.siren`으로 바꿉니다. `namespace`와 소스 패키지는 `com.oneuibook.prism`으로 두어 원본 변경을 나중에 가져오기 쉽게 합니다.
2. `Settings.applyAppIcon`은 `getPackageName()`으로 런처 별칭 이름을 만들어, 1번 뒤에는 아이콘 전환이 조용히 실패합니다. 별칭 이름을 `namespace` 기준으로 만들도록 고치고 테스트를 추가합니다. 패키지명으로 클래스 이름을 만드는 다른 코드가 없는지도 확인합니다.
3. 앱 이름(`app_name`)을 세 언어 모두 `Siren`으로 바꿉니다. 원본 값은 `Prism`, `프리즘`, `プリズム`입니다. 앱을 가리키는 다른 문자열(`about_note`, `upd_allow`, `prism_player_starting`, `aod_auto_screen_off` 등), Spotify Connect 기기 이름(`SpotifyWeb.formatConnectName`, 테스트가 값을 단언), 외부 요청의 User-Agent(`Prism/9.5 (Android)`, `Prism-Android-Updater`), 업데이트 APK 파일 이름(`Prism-<버전>.apk`)도 `Siren`으로 맞춥니다. 원본 아이콘과 강조색의 이름(`app_icon_classic`, `accent_red` 등)과 내부 식별자(설정 저장소 이름 `prism`, JS 브리지 이름, `player_style` 값)는 그대로 둡니다.
4. Spotify 리디렉션 스킴 `prismmusic`을 `sirenmusic`으로 바꿉니다. Redirect URI는 `sirenmusic://callback`입니다. `AndroidManifest.xml`, `Spotify.REDIRECT`, `MainActivity`의 콜백 검사 세 곳에 있으니 빌드 설정 한 곳에서 주입하고, README의 안내도 고칩니다. 원본과 스킴이 같으면 로그인 뒤 돌아올 앱이 겹칩니다. Spotify는 커스텀 스킴을 계속 지원하지만 HTTPS(App Links)를 권장합니다. 대시보드가 등록을 거부하거나 로그인에서 `Insecure redirect URI` 오류가 나면 방식을 바꾸지 말고 멈춰서 보고합니다.
5. 버전을 Gradle 한 곳에서 관리합니다. `MainActivity.VERSION`은 `BuildConfig.VERSION_NAME`을 쓰게 하고, 포크 버전은 1.0.0부터 시작합니다.
6. 배포용 서명 키를 새로 만들어 `keystore.properties`로 연결합니다. 키 파일과 비밀번호의 백업 위치를 사용자에게 확인받습니다. 키를 잃으면 설치된 앱을 업데이트할 수 없습니다.
7. `Updater.REPO`를 포크 저장소 `IHAIVAL/siren`으로 바꾸고(빌드 설정에서 주입) 테스트의 URL을 맞춥니다.
8. `YouTubeMusic.java`와 `YtmVpn.java`를 삭제합니다. Apple Music을 보류해, 세 번째 소스의 본보기로 남겨 둘 이유가 없어졌습니다.
9. 삭제 전에 검색 추천을 별도 클래스로 옮깁니다. 검색 추천은 소스와 무관하게 `YouTubeMusic.fetchSuggestions`를 쓰고 있습니다.
10. 참조하던 코드와 화면을 정리합니다. 대상은 4절 코드 지도 아래에 적은 파일의 분기, 소스 메뉴, 설정의 계정과 옵션, 사이드바, 리캡 화면의 "YT Music" 탭과 로그인 안내, 정보 화면의 음악 서비스 행입니다.
11. 매니페스트 `<queries>`의 VPN 앱 패키지 4개와 문자열 리소스 `ytm_*`(세 언어)를 지웁니다. 저장된 소스 값이 `ytm`이면 기기 음악으로 되돌립니다.
12. 테스트를 정리합니다. YouTube Music 전용 메서드 2개(`ytmWebPlayerEngine`, `ytmAlbumOpensDetailInsteadOfPlayingTrack`)는 삭제합니다. 다른 메서드에 섞인 YouTube Music·VPN 단언은 그 블록만 지우고, 지운 범위를 보고합니다.
13. 설정의 정보 화면과 README에 "Prism 기반(MIT)" 고지를 넣고, `LICENSE`에 포크 저작권 줄을 추가합니다.

완료 기준

- `app/src` 전체에서 `YtmVpn`, `YouTubeMusic`, `youtube.com`, `proxyscrape`, `geonode`, `api.country.is`, `ipwho.is`, `nordvpn`, `protonvpn`, `mullvad`, `wireguard` 검색 결과와 문자열 리소스 `ytm_*`가 0건입니다.
- 테스트로 확인합니다: 소스 메뉴, 사이드바, 리캡, 설정(정보 포함)에 "YouTube Music"과 "YT Music" 글자가 없고, 저장된 소스가 `ytm`이면 기기 음악으로 시작하며, 검색 추천이 동작합니다.
- 테스트로 확인합니다: 아이콘 전환이 `namespace` 기준 별칭 이름을 씁니다.
- 테스트에 M0 기준선 대비 새 실패가 없습니다. 삭제한 테스트는 기준선에서 빼고 목록을 남깁니다.
- `.\gradlew.bat assembleRelease`가 서명된 APK를 만들고 `apksigner verify`를 통과합니다.
- [실기기] `io.github.ihaival.siren`으로 설치되어 런처에 `Siren`으로 보이고, 기기 음악과 Spotify 재생, Spotify 로그인 뒤 Siren으로 돌아오기, 설정의 앱 아이콘 전환이 동작합니다. 원본 Prism이 설치돼 있으면 나란히 유지되는지도 확인합니다.

### M3. 화면 구간 검증과 상태 유지

폴드6과 탭 S10+에서 기존 레이아웃이 깨지지 않게 하고, 접거나 펼 때 보던 화면을 유지합니다. 레이아웃 재배치는 하지 않습니다.

작업

1. 실기기에서 `adb shell wm size`와 `adb shell wm density`로 화면별 dp 크기를 재서 아래 표의 "dp 크기"를 실측값으로 바꿉니다.
2. 기존 판정 메서드의 결과를 고정하는 테스트를 먼저 만듭니다. 입력은 아래 표의 네 화면과 분할화면 크기 몇 가지이고, 기대값은 리팩터 전 코드가 내는 값입니다.
3. 구간 판정을 Kotlin 한 곳(예: `ScreenClass`)으로 모으고 기존 메서드는 그쪽으로 위임합니다. 대상은 `Dock.railFor`, `Dock.wideRailFor`, `Dock.tabletFor`, `NowPlaying`의 600×480 조건 두 곳, `Ui.cover`, `Settings.isFoldable`입니다. 호출하는 곳이 없는 `Ui.wideInner`는 삭제합니다.
4. 화면별 배치 기준은 위임하지 않고 그대로 둡니다. `Pages.wideArtist`, `Player`의 기기 이름 표시, 카드 열 수, `AodOverlay`의 조건이 여기에 해당합니다.
5. 접힘↔펼침, 회전, 분할화면에서 다음을 유지합니다: 탭별 페이지 스택, 페이지의 스크롤 위치, 플레이어 열림 여부와 패널(가사, 대기열), 검색어. 스크롤 위치는 "전환 전에 맨 위에 보이던 항목이 전환 뒤에도 화면에 보인다"로 정의합니다.
6. 5번의 방법은 조사한 뒤 제안하고 승인받습니다. 후보는 재생성을 유지하고 상태를 저장하는 방법과, `configChanges`로 재생성 없이 처리하는 방법입니다.
7. 폴드6 접은 화면처럼 폭이 좁은 화면에서 잘림과 겹침을 점검하고 고칩니다. 기존 테스트의 최소 폭은 393dp입니다.
8. 실측한 크기를 Robolectric qualifiers에 추가해 스크린샷 테스트를 늘립니다.

| 화면 | 해상도(px) | dp 크기 | 기대 구간 |
| --- | --- | --- | --- |
| 폴드6 접은 화면 | 968 × 2376 | 약 369 × 905 (420dpi 가정, 실측 필요) | 폰 |
| 폴드6 펼친 화면 | 1856 × 2160 | 약 707 × 823 (420dpi 가정, 실측 필요) | 태블릿(PC형 배치, 7절 결정으로 레일 폐기), 2단 플레이어 |
| 탭 S10+ 가로 | 2800 × 1752 | 실측 필요 | 태블릿, 2단 플레이어 |
| 탭 S10+ 세로 | 1752 × 2800 | 실측 필요 | 태블릿, 2단 플레이어 |

분할화면은 창 크기로 판정합니다. 레일 폐기(7절) 전에는 약 700×880dp 창이 태블릿에서도 폴더블 레일로 판정됐지만, 이제는 폭 600dp·높이 480dp 이상이면 태블릿 배치입니다. 이 판정을 기대값으로 고정합니다.

완료 기준

- 단위 테스트: 2번의 기대값 테스트가 위임 뒤에도 그대로 통과합니다.
- Robolectric: 상세 페이지를 열고 스크롤한 상태에서 화면을 접힘 크기에서 펼침 크기로 바꿨을 때, 스택 깊이와 최상위 페이지가 같고 맨 위에 보이던 항목이 화면에 있습니다.
- [실기기] 접기, 펴기, 회전, 분할화면을 홈, 탐색, 보관함, 상세, 검색, 설정, 플레이어에서 확인합니다. 전환 중 재생이 끊기지 않습니다.

### M4. 폰트와 첫 배포

Manrope와 사용자 폰트를 넣고, 지인 기기에 설치와 업데이트가 되는지까지 확인합니다.

작업

1. [google/fonts](https://github.com/google/fonts/tree/main/ofl/manrope)의 `Manrope[wght].ttf`를 `assets/fonts/`에 넣고 OFL 1.1 전문을 함께 넣습니다.
2. `Ui.init`의 다섯 굵기를 Manrope로 만듭니다. 이 폰트는 `wght` 축이 200~800이고 기본값이 200이므로, 굵기마다 `'wght'` 값을 지정합니다.
3. Manrope에는 한글, 가나, 한자가 없습니다. 이 글자들이 시스템 폰트로 대체되는지 확인하고, 안 되면 `Typeface.CustomFallbackBuilder`로 대체 순서를 명시합니다. CJK 폰트는 내장하지 않습니다.
4. 앱이 직접 그리는 화면에서 `Ui`의 폰트 필드를 거치지 않는 텍스트를 정리합니다. 대상은 검색 입력란과, typeface를 지정하지 않고 글자를 그리는 `Paint`입니다. 시스템 대화상자(AlertDialog)와 그 안의 입력란, 토스트, 알림은 대상이 아닙니다.
5. 설정의 화면 페이지에 폰트 항목을 추가합니다. 기본(Manrope)과 불러온 파일(TTF, OTF) 중에서 고르고, 기본으로 되돌릴 수 있습니다.
6. 불러온 파일에 `wght` 축이 있으면 굵기마다 그 값을 지정합니다. 축이 없으면 다섯 굵기에 같은 파일을 쓰고, 굵은 단계는 시스템의 합성 굵기에 맡깁니다.
7. 불러온 폰트 파일은 앱 전용 저장소에 복사합니다. 읽을 수 없는 파일이면 기본 폰트로 돌아갑니다.
8. 비트퍼펙트 회귀를 확인합니다. 관련 설정 화면이 열리고 기존 테스트가 통과해야 합니다.
9. release APK를 GitHub Release에 올리고, 지인용 안내문(설치, Spotify Client ID 입력, 업데이트)을 한국어로 씁니다.

완료 기준

- 테스트: 폰트 선택이 재시작 뒤에도 유지되고, 깨진 폰트 파일을 불러와도 앱이 죽지 않고 기본 폰트로 돌아갑니다.
- 테스트: `wght` 축이 있는 파일과 없는 파일 모두에서 다섯 굵기의 Typeface가 만들어집니다.
- [실기기] 라틴 문자와 숫자는 Manrope로, 한글과 일본어는 대체 폰트로 보입니다. 네모 글자가 없습니다. 스크린샷 테스트는 비교를 하지 않으므로 이 항목은 눈으로 확인합니다.
- [실기기] 버전을 하나 올린 릴리스를 만든 뒤, 이전 버전이 설치된 기기에서 앱 내 업데이트로 설치됩니다.
- [실기기] 지인 기기 1대에 설치해 기기 음악과 Spotify 재생을 확인합니다. USB DAC이 있으면 비트퍼펙트 출력도 확인합니다.

### M5. 홈 화면 위젯

재생 중인 곡을 보여 주고 제어하는 홈 화면 위젯을 새로 만듭니다. 모양은 기능 확인에 필요한 최소한으로 하고, 디자인은 2차에서 다룹니다.

작업

1. 위젯 제공자(`AppWidgetProvider`, Kotlin), 위젯 정보 XML, 위젯 레이아웃 XML을 추가하고 매니페스트에 등록합니다. 위젯은 XML 레이아웃이 있어야 하므로 이 프로젝트의 첫 XML 레이아웃이 됩니다.
2. 앨범 아트, 제목, 아티스트와 이전, 재생·일시정지, 다음 버튼을 보여 줍니다. 버튼이 아닌 곳을 누르면 앱이 열립니다.
3. 버튼은 알림과 같은 경로를 씁니다. `LocalMusic$PlaybackService`가 받는 `toggle`, `next`, `prev` 액션입니다.
4. 갱신은 알림을 갱신하는 시점(`PlaybackService`의 `post`)에 함께 합니다. 주기적으로 깨우는 방식은 쓰지 않습니다.
5. 재생 중인 곡이 없으면 빈 상태를 보여 주고, 누르면 앱이 열립니다.
6. 크기는 한 종류로 시작합니다. 가로 4칸, 세로 1~2칸에 크기 조절을 허용합니다.

완료 기준

- 테스트: 곡이 있을 때와 없을 때, 재생 중과 일시정지일 때 위젯 내용이 맞게 만들어집니다.
- [실기기] 폴드6(접은 화면, 펼친 화면)과 탭 S10+ 홈 화면에서 기기 음악과 Spotify 재생 모두 곡 정보와 아트가 바뀌고 세 버튼이 동작합니다.
- [실기기] 앱을 최근 앱 목록에서 닫은 뒤에도 재생 중이면 버튼이 동작합니다. 재생이 끝난 상태에서는 위젯을 누르면 앱이 열립니다.
- [실기기] 미디어 정보를 읽는 다른 앱(시스템 미디어 컨트롤, KWGT 등)에도 제목, 아티스트, 아트가 표시됩니다.
- 버전을 올려 릴리스하고, 지인 기기가 앱 내 업데이트로 받는지 확인합니다.

## 7. 확인이 필요한 결정

기본값이 "없음(필수)"인 항목은 답을 받아야 해당 마일스톤을 시작합니다. 나머지는 "결정" 칸이 비어 있으면 기본값으로 진행합니다.

| 항목 | 기본값 | 시점 | 결정 |
| --- | --- | --- | --- |
| 포크 저장소 이름과 공개 여부 | 이름은 포크 기본값 `prism-music-android`로 만들고, M1에서 앱 이름에 맞춰 바꿈 | M0 | 공개. `IHAIVAL/siren`. 이름이 정해져 M0에서 바로 이 이름으로 포크 |
| 앱 이름, `applicationId`, 리디렉션 스킴 | 없음(필수) | M1 | 앱 이름 `Siren`(세 언어 모두 같은 표기), `applicationId` `io.github.ihaival.siren`, 리디렉션 스킴 `sirenmusic` |
| Apple Developer Program 가입 | 가입 전에는 Apple Music을 다루지 않음 | 보류 | 가입 안 함. Apple Music 보류 (8절) |
| Spotify Premium | 본인이 유지. 개발자 앱 소유자의 Premium이 끊기면 그 Client ID의 연동이 멈춤 | M0 | 유지 |
| 지인의 Spotify 사용 | 본인 Client ID에 지인을 등록(앱당 5명)하고, 지인은 앱에 그 Client ID를 입력. 더 필요하면 앱을 추가(계정당 25개) | M4 |  |
| UI 프레임워크 | 1차는 기존 View와 AGSL 유지. Compose 도입은 2차 디자인 착수 때 결정 | M0 |  |
| 앱 아이콘 | 1차는 원본 아이콘 유지. 2차 디자인에서 교체 | M1 |  |
| 이퀄라이저, AOD 화면 | 유지 목록에 없지만 1차에서는 그대로 둠. 제거는 2차에서 결정 | M1 |  |
| 홈 화면 위젯 | 원본에 없는 기능 | M5 | 1차에 추가 (M5) |
| YouTube Music 코드 | Apple Music 보류에 따라 M1에서 삭제. 검색 추천은 유지 | M1 |  |
| 원본(upstream) 변경 반영 | 1차 동안 기준 커밋 고정. 1차 완료 뒤 결정 | M0 |  |
| 폰트 커스텀 범위 | 앱 전체에 폰트 파일 1개 적용. 굵기 조절과 가사 전용 폰트는 없음 | M4 |  |
| 펼친 화면·태블릿 플레이어 3단계 (2026-11-30 추가) | 원본: 2단(왼쪽 표지·조작, 오른쪽 가사·대기열), 패널을 닫으면 오른쪽이 빈 채 왼쪽으로 쏠림 | M3 | 사용자 요청. ① 재생 막대를 누르면 플레이어가 화면 오른쪽에 패널로 열리고 왼쪽 화면은 계속 사용 ② 전체화면 버튼: 표지·조작이 가운데 정렬된 전체화면 플레이어 ③ 전체화면에서 표지나 가사·대기열 버튼을 누르면 오른쪽에 다음 곡/가사가 나타나는 2단. 접은 화면(폰)은 그대로. Cider 폴더블 UI의 배치만 참고하고 코드·아이콘·이미지는 쓰지 않음 |
| 펼친 폴더블 배치 (2026-11-29 추가) | 오른쪽 세로 탭 레일(기본) 또는 태블릿 UI | M3 | 폴더블 레일 폐기. 펼친 화면도 태블릿처럼 원본의 PC형 배치(왼쪽 사이드바 + 아래 재생 막대)를 씀. 설정 `unfold_ui` 삭제. Cider식 추가 배치 변경은 2차 디자인에서 |

## 8. 2차로 미룬 것

아래는 1차에서 손대지 않고, 관련 코드를 미리 준비하지도 않습니다.

- Cider 스타일 디자인: 탭바와 미니플레이어 합체, 풀블리드 플레이어, 글자 단위 가사, 커버 전환, 유리 효과 조정
- 펼친 화면과 태블릿의 레이아웃 재배치(왼쪽 사이드바 등, 아이패드 Apple Music 참고)
- 비트퍼펙트 화면과 위젯의 디자인, 앱 아이콘
- 효과 줄이기(저사양, 발열 시 자동 전환)와 성능 목표
- Compose 도입 여부, 이퀄라이저와 AOD 제거 여부

**Apple Music (보류)**

Apple Developer Program에 가입하지 않기로 해 1차에서 다루지 않습니다. 다시 검토할 때를 위해 조사한 내용만 남깁니다.

- 가입(연 $99)이 있어야 개발자 토큰을 만들 수 있습니다. 토큰은 ES256으로 서명한 JWT이고 최대 6개월 유효합니다([Apple 문서](https://developer.apple.com/documentation/applemusicapi/generating-developer-tokens)).
- 먼저 검증할 방식은 숨긴 WebView에서 MusicKit on the Web(v3)을 돌리는 것입니다. `SpotifyWeb`과 같은 구조이고, 로그인은 Apple의 [Native WebViews 기술 노트](https://developer.apple.com/musickit/web/?path=/story/tech-notes-native-webviews--page)를 따릅니다.
- MusicKit for Android SDK는 권하지 않습니다. 인증이 기기의 Apple Music 앱에 의존하고, 재생 라이브러리(1.1.1, 2020년경)가 ID 2,147,483,647을 넘는 최신 곡에서 소리를 내지 못한다는 보고가 2026-09 기준 미해결입니다([Apple 포럼](https://developer.apple.com/forums/thread/838633)).
- 추가 여부는 여섯 가지로 판정합니다: 로그인, 전체 길이 재생(최근 발매곡 포함), 보관함 읽기, iCloud에 올린 곡 재생, 화면을 끈 채 30분 연속 재생, 알림·잠금화면 제어.
- 세 번째 소스가 연결되던 지점은 태그 `fork-base`의 `YouTubeMusic` 코드를 참고합니다.

## 9. 참고

- [Prism 원본 저장소](https://github.com/Bundelldebug/prism-music-android)
- [Spotify: 개발자 모드 변경 공지 (2026-02)](https://developer.spotify.com/blog/2026-02-06-update-on-developer-access-and-platform-security)
- [Spotify: 2026-02 마이그레이션 가이드](https://developer.spotify.com/documentation/web-api/tutorials/february-2026-migration-guide)
- [Spotify: Web API 변경 (2026-07, 계정당 앱 25개)](https://developer.spotify.com/documentation/web-api/references/changes/july-2026)
- [Spotify: 보안 요건 강화 공지 (2025-02, 커스텀 스킴 Redirect URI 유지)](https://developer.spotify.com/blog/2025-02-12-increasing-the-security-requirements-for-integrating-with-spotify)
- [Spotify: Developer Policy (앱 이름 규정)](https://developer.spotify.com/policy)
- [Apple: Generating Developer Tokens](https://developer.apple.com/documentation/applemusicapi/generating-developer-tokens)
- [Apple: User Authentication for MusicKit](https://developer.apple.com/documentation/applemusicapi/user-authentication-for-musickit)
- [Apple: MusicKit on the Web, Native WebViews](https://developer.apple.com/musickit/web/?path=/story/tech-notes-native-webviews--page)
- [Apple 포럼: MusicKit SDK for Android 문제](https://developer.apple.com/forums/thread/838633)
- [Manrope (OFL 1.1)](https://github.com/google/fonts/tree/main/ofl/manrope)
