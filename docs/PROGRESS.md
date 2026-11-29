# 진행 상황

다음 세션은 이 파일과 `docs/PLAN.md`, `CLAUDE.md`를 먼저 읽습니다.

## 현재 상태 (2026-11-29, 클라우드 세션)

- 단계: **M0 — 완료 기준 충족(실기기 포함). `main` 병합과 M1 시작에 대한 사용자 확인 대기.**
- 작업 브랜치: `ccr-910953c9-4exz79` (태그 `fork-base` = `2cde1c7`에서 시작). 클라우드 세션은 이 이름의 브랜치에만 push할 수 있어 지시서의 `m0-gradle` 대신 이 이름을 씁니다.
- 원격 `main`: 이 세션 도중 누군가(이 세션이 아님) `2cde1c7`로 강제 갱신했습니다. 기존 `Initial commit`은 원격 `main`에서 빠졌습니다. 작업 브랜치는 `main`에서 바로 이어지므로, M0 확인 뒤 fast-forward로 병합하면 됩니다.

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

## 고정한 버전 (2026-11-29 공식 자료에서 확인)

| 도구 | 버전 | 근거 |
| --- | --- | --- |
| Gradle | 9.9.3 | services.gradle.org `versions/current`. 체크섬은 gradle.org/release-checksums |
| AGP | 9.5.1 | developer.android.com AGP 릴리스 노트. 최소 Gradle 9.6.0, JDK 17, build-tools 36.0.0, 최대 API 37 |
| Kotlin (KGP) | 2.4.21 | Maven Central 최신 안정판. AGP 9의 내장 Kotlin 사용, `buildscript` classpath로 고정(공식 "Migrate to built-in Kotlin" 문서 방식). 고정하지 않으면 AGP 9.5는 2.2.10을 씀 |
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

## 결정 필요

- 원격 `main`이 `2cde1c7`로 바뀐 것이 사용자의 의도인지 확인. 의도가 맞다면 지시서 M0-2의 "포크 `main`을 `fork-base`로 맞출지"는 이미 결정된 것으로 봅니다.

## 결정 기록

- 2026-11-29: 클라우드 빌드용 개인 환경 `siren` 생성(사용자 승인).

- 2026-11-29: 포크 저장소는 이미 있는 `IHAIVAL/Siren`을 그대로 씀(같은 이름으로 새 포크를 만들 수 없어서. Claude 판단, 사용자 확인 대기).
