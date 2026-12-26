# ui/: 폰 앱과 PC판이 같이 쓰는 화면과 규칙

`docs/RUST_PC_PLAN.md`의 SU 단계. 화면마다 구현은 하나이고, 두 앱이 **같은 소스 폴더를 각자 빌드**합니다.

| 폴더 | 내용 | 빌드하는 곳 |
| --- | --- | --- |
| `src/commonMain/kotlin` | 화면과 규칙. 패키지는 `next/`에 있을 때 그대로 | 폰(`next/`)과 PC(`desktop/`) |
| `src/androidMain/kotlin` | 폰에서만 다른 부분 | `next/` |
| `src/desktopMain/kotlin` | PC에서만 다른 부분 | `desktop/` |
| `src/sharedTest/kotlin` | 두 앱의 테스트가 같이 쓰는 것(테스트용 폰트) | `next/`와 `desktop/`의 테스트 |

- `next/build.gradle.kts`가 앞의 두 폴더를 소스 폴더로 넣고 지금 쓰는 Jetpack Compose로 빌드합니다. 모듈도 라이브러리도 늘지 않으므로 **폰 APK에 들어가는 것은 바뀌지 않습니다**(Compose Multiplatform은 PC에만).
- `desktop/`은 `commonMain`과 `desktopMain`을 같은 방법으로 넣고 Compose Multiplatform으로 빌드합니다.
- `expect`/`actual`은 쓰지 않습니다. 둘이 다른 것은 `androidMain`과 `desktopMain`에 **같은 패키지, 같은 이름**으로 하나씩 둡니다(예: `browse/SawSong.kt`).
- 공용 화면이 쓰는 Android의 작은 이름(`android.graphics.Bitmap`, `org.json` …)은 `desktopMain`에 같은 이름의 클래스가 있습니다. 쓰는 것만 있고, Android의 답과 같아야 합니다. 화면 코드를 두 벌로 나누지 않으려는 것입니다.

## 규칙

- `commonMain`에는 PC에 답이 없는 Android 클래스를 쓰지 않습니다. PC 쪽이 되는지는 아래 명령으로 봅니다.
- 파일을 옮길 때는 `git mv`만 있는 커밋을 먼저, 고치는 커밋을 따로 만듭니다(다른 브랜치에서 고친 것이 따라오게).
- 폰 앱의 모양과 동작은 옮기기 전과 같아야 합니다.

## PC 앱(`desktop/`)이 쓰는 법

1. `desktop/build.gradle.kts`에 `apply(from = "../ui/shared.gradle.kts")` 한 줄. 소스 폴더, 문자열(`next/`의 세 언어에서 만듦), 가사 화면, 필요한 라이브러리가 들어옵니다. 코어 바인딩(`…next.core.ffi`)은 `desktop/`이 만드는 것을 씁니다.
2. `SirenApp`(`src/desktopMain/kotlin/…/SirenApp.kt`)을 상속한 앱 하나를 만들어 저장소들을 채우고 창에 `CompositionLocalProvider(LocalContext provides app)`로 줍니다. 채우는 본보기는 `src/desktopTest/…/ui/PcScreensTest.kt`.
3. 창에는 `PlayerScreen(app, win, motion, …) { mod, _ -> Pages(app, mod, win, …) }`. `WindowSpec(…, statusBar = false)`(PC 창 위에는 시스템 아이콘이 없음).
4. PC 앱이 끼우는 곳:

| 이름 | 하는 일 |
| --- | --- |
| `SecureVault.seal` | 토큰을 잠그는 방법(DPAPI). 넣기 전에는 아무것도 저장하지 않고 `put`이 `false` |
| `BackStack.back()` | Esc, 마우스 뒤로 단추. 닫을 것이 없으면 `false` |
| `Toast.shown` | 짧은 알림을 창에 보이기 |
| `PcSettings.page` | 설정 화면 |
| `SpotifyOpen.init` | 숨은 open.spotify.com 페이지를 만드는 브라우저 엔진. 넣기 전에는 아무것도 묻지 않음 |
| `BuildConfig.VERSION_NAME`, `SirenApp.output()` | 버전, 출력 이름 |
| `MediaClips.engine` | 움직이는 커버와 Canvas를 푸는 것(Windows의 Media Foundation). 넣기 전에는 멈춘 커버뿐이고 어디에도 묻지 않음 |

아직 PC에 없는 것: 음악 서버, 영상 가사 읽기, 구글 로그인.

## 확인

```
./gradlew -p ui test                 # PC 쪽 빌드와 테스트(Android SDK 필요 없음). 폰의 테스트 중 Android가 필요 없는 것도 같이 돕니다
./gradlew :next:testDebugUnitTest    # 폰 앱
```
