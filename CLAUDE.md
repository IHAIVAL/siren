# Siren — Claude Code 작업 규칙

Prism(MIT, `Bundelldebug/prism-music-android` 커밋 `2cde1c7`, 태그 `fork-base`)을 포크한 폴드·태블릿용 음악 클라이언트입니다.
전체 지시서는 `docs/PLAN.md`, UI 개선 지시서는 `docs/UI_DIRECTIVE_U1.md`(PLAN과 다르면 이쪽이 우선), 진행 상황과 결정은 `docs/PROGRESS.md`에 있습니다. 작업 전에 셋 다 읽습니다.

## 진행

- 마일스톤 순서: M0 → M1 → M3 → M4 → M5 (M2 Apple Music은 보류). 완료 기준을 모두 채우고 사용자 확인을 받은 뒤 다음으로 넘어갑니다.
- 문서와 코드가 다르면 코드를 따르고 차이를 보고합니다.
- [실기기] 항목은 체크리스트로 사용자에게 요청하고, 결과를 받기 전에는 완료로 표시하지 않습니다.
- 테스트를 지우거나 약화하지 않습니다. 실패는 환경 차이 / 원본에도 있던 실패 / 내 변경으로 나눠 보고합니다. (예외: 지시서가 삭제하라고 한 기능의 테스트 정리. 목록을 보고)
- 지시서에 없는 기능 추가와 리팩터링은 하지 않고 제안만 합니다.
- 진행 상황과 결정은 `docs/PROGRESS.md`에 적습니다.

## 하지 않는 것

- 1차에서 화면 디자인, 레이아웃, 애니메이션 변경. 기능에 필요한 설정 항목만 기존 스타일로 추가합니다. 예외: `docs/UI_DIRECTIVE_U1.md`에 적힌 항목.
- Cider의 코드·아이콘·이미지·오디오 프리셋 사용, Cider APK 디컴파일 참고.
- DRM 우회, 스트리밍 음원 추출·저장, 프록시·VPN 지역 제한 우회.
  - 예외(사용자 결정 2026-12-12 13:28 KST "직접받기 bichird 참고"): Siren Next의 YouTube Music 곡은 YouTube에서 오디오 스트림 주소를 직접 받아 재생합니다(`next/…/ytm/YtmStream.kt`). 재생만 하고 파일로 저장하지 않으며(메모리 재생 버퍼뿐), 암호화(DRM) 형식은 건너뛰고, 로그아웃 상태로만(쿠키·남의 토큰 없음), 프록시·VPN 없이. BitChord·Echo 등 GPL 앱의 코드는 복사하지 않습니다(방식만 참고).
    - 추가 승인(사용자 카드 2026-12-12 23:39 KST "봇 확인 우회를 직접 승인"): 재생 요청에 익명 방문자 ID(visitorData)를 붙이고 iOS 클라이언트를 예비로 씁니다. 계정·쿠키는 여전히 쓰지 않습니다.
    - 변경(사용자 2026-12-13 "국내는 무료 없다니까?", "bitchord 구현법을 참고해 걍 안되는건 전부", 카드 02:12 KST "InnerTubeX 라이브러리 추가"): 재생 요청은 먼저 사용자 본인의 YouTube Music 로그인 쿠키로 InnerTubeX(`MetrolistGroup/innertubex`, GPL-3.0)를 통해 보내고(Premium 음질), PO 토큰은 숨은 WebView에서 YouTube BotGuard로 만듭니다(`ytm/YtmBotGuard.kt`). 쿠키는 미디어 요청·로그·리포트에 넣지 않습니다. 실패하면 로그아웃 클라이언트로. 이 라이브러리 때문에 Siren Next APK는 GPL-3.0 저작물입니다.
- 남의 토큰 사용(Apple Music 웹 플레이어, Cider 서버 등).
  - 예외(사용자 결정 2026-12-12 "bitchord 구현법을 참고해 걍 안되는건 전부", 토큰 카드에 "항상"): Siren Next는 Apple Music
    웹 플레이어(music.apple.com) 스크립트에 들어 있는 익명 토큰(발급자 AMPWebPlay)으로 Apple 카탈로그(`amp-api.music.apple.com`)에서
    움직이는 커버·앨범 설명·아티스트 영상만 읽습니다(`next/…/art/AppleWeb.kt`). 토큰은 메모리에만 두고(파일·로그·자가진단에 없음)
    카탈로그 호스트에만 보내며, 로그인·사용자 토큰·재생에는 쓰지 않습니다. BitChord 코드는 복사하지 않습니다(방식만 참고).
- 원본 저장소 `Bundelldebug/prism-music-android`에 push 또는 PR.

## 비밀값

- 서명 키(`*.jks`)와 비밀번호는 저장소, APK, 로그 어디에도 넣지 않습니다.
- 앱에서 사용자가 입력하는 토큰·API 키는 `SecureVault`로 저장합니다.
- 빌드용 로컬 값은 git이 무시하는 `local.properties`, `keystore.properties`에 둡니다.

## 보안 (약화 금지, 새 코드도 같은 수준)

- `allowBackup=false`, 평문 통신 금지(`network_security_config`)
- WebView 오리진 허용 목록과 브리지 nonce (`SpotifyWeb`)
- API 호스트 허용 목록 (`Spotify.isAllowedApiUrl`)
- 업데이트 APK의 패키지명·서명 인증서 검증 (`Updater.verifyDownloadedApk`)

## 코드

- 새 Kotlin 파일은 패키지 `com.oneuibook.prism`에 둡니다(기존 Java 멤버가 대부분 package-private).
- Java에서 부를 Kotlin API는 `object` + `@JvmStatic`.
- Java→Kotlin 대량 변환 금지. 필요하면 동작 변경 없는 별도 커밋 + 테스트 통과 확인.
- 기존 멤버 이름을 바꾸기 전에 테스트에서 그 이름을 검색합니다. `PrismUiTest`가 `getDeclaredField/Method`로 이름 리플렉션을 40군데에서 하므로, 이름이 바뀌면 컴파일은 되고 실행 때 깨집니다.
- 앱에 들어가는 라이브러리는 Kotlin 표준 라이브러리 외에는 추가 전에 이유를 알리고 승인받습니다(원본은 외부 라이브러리 0개). 승인된 것: Siren Next의 InnerTubeX(GPL-3.0)와 Ktor(사용자 카드 2026-12-13). 테스트 전용(`testImplementation`)은 JUnit 4, Robolectric.
- Jetpack Compose는 1차에 넣지 않습니다.
- 문자열은 영어(`values`), 한국어(`values-ko`), 일본어(`values-ja`) 세 파일에 모두 넣습니다.

## Git과 라이선스

- 원격: `origin` = `IHAIVAL/siren`, `upstream` = 원본(읽기 전용).
- 마일스톤마다 브랜치에서 작업하고 사용자 확인 뒤 `main`에 병합합니다.
- 커밋 하나에 변경 하나, 메시지 앞에 마일스톤 번호. 예: `M1: remove YtmVpn`
- `LICENSE`의 원본 저작권 문구는 유지하고 포크 저작권 줄을 추가합니다.
- 앱 이름·아이콘에 Spotify, Apple Music, Cider 상표를 쓰지 않습니다(소스 이름 표시는 예외).

## 작업 환경

- 실기기 확인은 Windows PC의 로컬 Code 세션에서 합니다. 클라우드 세션은 개인 환경 `siren`(Google Maven·Gradle 배포판 허용)에서만
  빌드와 Robolectric 테스트가 됩니다. 기본 환경에서는 `dl.google.com`, `downloads.gradle.org`가 막혀 빌드할 수 없습니다.
  클라우드에서는 Maven Central 요청이 간헐적으로 404가 나므로 `docs/PROGRESS.md`의 "클라우드 빌드 환경 메모"를 따릅니다.
- 필요한 도구: JDK 21, Android SDK(platform 35, platform-tools; AGP 9.5는 build-tools 36.0.0을 씀), Git.
- 프로젝트 경로, Android SDK 경로, `GRADLE_USER_HOME`은 ASCII 경로로 둡니다(한글 사용자 폴더 주의).
- 실기기: 폴드6, 탭 S10+를 USB 디버깅으로 연결하고 `adb devices`로 확인.
- 빌드 도구 버전은 기억으로 정하지 않고, 공식 릴리스 노트에서 확인해 고정합니다. 현재 고정값은 `docs/PROGRESS.md`에 있습니다.

표준 명령(PowerShell):

```
.\gradlew.bat assembleDebug        # 디버그 APK
.\gradlew.bat testDebugUnitTest    # Robolectric 테스트 (스크린샷: app\build\outputs\ui-screens\)
.\gradlew.bat assembleRelease      # 서명된 배포 APK (keystore.properties 필요, M1부터)
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
