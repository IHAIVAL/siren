# 진행 상황

다음 세션은 이 파일과 `docs/PLAN.md`, `CLAUDE.md`를 먼저 읽습니다.

## 현재 상태 (2026-11-29, 클라우드 세션)

- 단계: **M0 진행 중.** 빌드가 필요 없는 작업은 끝났고, 빌드·테스트·실기기 확인은 Windows 로컬 세션에서 해야 합니다.
- 작업 브랜치: `ccr-910953c9-4exz79` (태그 `fork-base` = `2cde1c7`에서 시작). 클라우드 세션은 이 이름의 브랜치에만 push할 수 있어 지시서의 `m0-gradle` 대신 이 이름을 씁니다.
- 원격 `main`: 이 세션 도중 누군가(이 세션이 아님) `2cde1c7`로 강제 갱신했습니다. 기존 `Initial commit`은 원격 `main`에서 빠졌습니다. 따라서 작업 브랜치는 `main`에서 바로 이어지고, M0 확인 뒤 일반 병합(fast-forward)하면 됩니다.

## M0 작업 현황

| # | 작업 | 상태 |
| --- | --- | --- |
| 1 | 포크, 클론, `upstream`, 태그 `fork-base` | 저장소 `IHAIVAL/Siren`은 이미 있음(GitHub 포크가 아닌 독립 저장소, 아래 참고). `upstream` 원격 추가(로컬), `fork-base` 태그는 로컬에만 생성. **클라우드에서 태그 push가 403으로 거부됨** → 로컬에서 `git tag fork-base 2cde1c7 && git push origin fork-base` |
| 2 | `fork-base`에서 브랜치 | 완료. 원본 `main`은 `2cde1c7` 그대로(앞선 커밋 없음) |
| 3 | 래퍼, `settings.gradle.kts`, `app/build.gradle.kts` | 작성 완료, **빌드 미검증** |
| 4 | 매니페스트 → Gradle 이동 | 작성 완료, **빌드 미검증** |
| 5 | 테스트 이동, JUnit·Robolectric, 시스템 속성, JVM 옵션 | 작성 완료, **실행 미검증**. 스크린샷 출력: `app/build/outputs/ui-screens/` |
| 6 | Kotlin 켜기, Kotlin 파일 + 테스트 | `KotlinInterop.kt` + `KotlinInteropTest.java`(Java 테스트가 Kotlin `object`를 `@JvmStatic`으로 호출). **빌드 미검증** |
| 7 | 일본어 `upl_*` 7개 | 완료. 세 언어 키 목록 일치 확인 |
| 8 | `.gitignore` | 완료 |
| 9 | `CLAUDE.md`, `docs/PLAN.md` | 완료 |
| 10 | README Gradle 안내, `build.ps1`·`run.ps1` 삭제 | 완료(옛 스크립트는 `git show fork-base:build.ps1`로 볼 수 있음) |

### 로컬 세션에서 할 일 (M0 완료 기준)

1. 클론: ASCII 경로에 `git clone https://github.com/IHAIVAL/Siren` 후 `git checkout ccr-910953c9-4exz79`. `upstream` 원격을 다시 추가하고 `git fetch upstream --tags`.
2. `local.properties`에 `sdk.dir=C:\\...` (ASCII 경로). SDK에 platform 35, platform-tools 설치. build-tools 36.0.0은 AGP가 받습니다.
3. `.\gradlew.bat wrapper --gradle-version 9.9.3 --distribution-type bin --gradle-distribution-sha256-sum 4f2135b741f272acc88c168a52202a0a63fceee0cd61ee753da79694cd2b1e4b`
   를 한 번 실행해 래퍼 JAR을 9.9.3 것으로 갱신합니다. 갱신 뒤 `gradle/wrapper/gradle-wrapper.jar`의 SHA-256이 공식값 `621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8`인지 확인하고 커밋(`M0: refresh wrapper jar`).
4. `.\gradlew.bat assembleDebug` — 실패하면 설정을 고칩니다. 특히 확인할 곳: `testOptions.unitTests.all { }` (AGP 9 새 DSL), `buildscript` KGP 고정, `android.useAndroidX`.
5. `.\gradlew.bat testDebugUnitTest` — 결과를 아래 "테스트 기준선"에 기록합니다.
6. 원본 매니페스트와 비교: `aapt2 dump badging`, `aapt2 dump xmltree --file AndroidManifest.xml` (원본 APK는 `fork-base`에서 `build.ps1`로 만들거나 기존 Prism 설치본 사용).
7. [실기기] 체크리스트(아래)를 사용자에게 요청합니다.

### [실기기] M0 체크리스트 (사용자 확인 전)

- [ ] 원본 Prism이 설치돼 있는지 확인. 설치돼 있으면 서명이 달라 덮어쓸 수 없음 → 지우면 통합 플레이리스트·리캡 데이터가 사라진다고 알리고 동의 후 삭제
- [ ] 폴드6: 기기 음악 재생
- [ ] 폴드6: Spotify 로그인(Client ID 입력, Redirect URI `prismmusic://callback`)과 재생
- [ ] 폴드6: 재생 중 접었다 펴기

## 테스트 기준선

아직 없음. 로컬에서 `testDebugUnitTest`를 처음 돌린 결과(통과/실패 메서드, 실패 원인 분류)를 여기에 적습니다.
테스트 메서드: `PrismUiTest` 18개 + `KotlinInteropTest` 1개.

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
2. **클라우드 네트워크**: 5절은 Maven Central과 Gradle 배포 서버도 거부된다고 적었지만, 이 세션에서는 Maven Central, `services.gradle.org`, `plugins.gradle.org`는 열려 있었고 `dl.google.com`(Google Maven)과 `downloads.gradle.org`(배포판 zip 실제 다운로드)가 거부됐습니다. 결론(클라우드에서 Gradle 빌드 불가)은 같습니다.
3. **build-tools**: 5절은 build-tools 35라고 했지만 AGP 9.5는 build-tools 36.0.0을 씁니다(자동 설치).
4. `MainActivity.onSaveInstanceState`는 4절에 적힌 것 외에, 전환 때 이전 화면을 페이드하기 위한 마지막 프레임 비트맵을 static 필드로 넘깁니다(`lastFrame`). M3 상태 유지 작업 때 참고.
5. README 제목의 버전 표기가 `9.5.2`로 오래돼 있습니다(코드는 9.5.31). M1의 README 정리 때 고칩니다.

## 다음 마일스톤 메모

- M1: `ytm_*` 외에도 YouTube Music을 언급하는 문자열이 있습니다: `source_ytm`, `recap_ytm`, `open_in_ytm`, `upl_subtitle`, `upl_empty`(세 언어). `upl_*` 두 개는 통합 플레이리스트 화면에 보이므로 문구를 "Spotify와 기기 음악"으로 바꿔야 합니다.
- M1: `Updater.isTrustedReleaseUrl`은 경로가 `/<REPO>/`로 시작하는지 소문자로 비교합니다. 테스트 1696·1698행의 URL을 새 저장소로 바꿉니다.
- M1: `Settings.applyAppIcon`(Settings.java 437행)이 `getPackageName()`으로 별칭 이름을 만듭니다. 다른 `getPackageName()` 사용처(`Player` referrer, `Settings` 설정 안내 문구, `Updater` 패키지 검증·설정 화면 이동)는 실제 패키지명이 맞는 곳입니다.

## 결정 필요

- 원격 `main`이 `2cde1c7`로 바뀐 것이 사용자의 의도인지 확인. 의도가 맞다면 지시서 M0-2의 "포크 `main`을 `fork-base`로 맞출지"는 이미 결정된 것으로 봅니다.

## 결정 기록

- 2026-11-29: 포크 저장소는 이미 있는 `IHAIVAL/Siren`을 그대로 씀(같은 이름으로 새 포크를 만들 수 없어서. Claude 판단, 사용자 확인 대기).
