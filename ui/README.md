# ui/: 폰 앱과 PC판이 같이 쓰는 화면과 규칙

`docs/RUST_PC_PLAN.md`의 SU 단계. 화면마다 구현은 하나이고, 두 앱이 **같은 소스 폴더를 각자 빌드**합니다.

| 폴더 | 내용 | 빌드하는 곳 |
| --- | --- | --- |
| `src/commonMain/kotlin` | 화면과 규칙. 패키지는 `next/`에 있을 때 그대로 | 폰(`next/`)과 PC(`desktop/`) |
| `src/androidMain/kotlin` | 폰에서만 다른 부분 | `next/` |
| `src/desktopMain/kotlin` | PC에서만 다른 부분 | `desktop/` |

- `next/build.gradle.kts`가 앞의 두 폴더를 소스 폴더로 넣고 지금 쓰는 Jetpack Compose로 빌드합니다. 모듈도 라이브러리도 늘지 않으므로 **폰 APK에 들어가는 것은 바뀌지 않습니다**(Compose Multiplatform은 PC에만).
- `desktop/`은 `commonMain`과 `desktopMain`을 같은 방법으로 넣고 Compose Multiplatform으로 빌드합니다.
- `expect`/`actual`은 쓰지 않습니다. 둘이 다른 것은 `androidMain`과 `desktopMain`에 **같은 패키지, 같은 이름**으로 하나씩 둡니다(예: `browse/SawSong.kt`).
- 공용 화면이 쓰는 Android의 작은 이름(`android.graphics.Bitmap`, `org.json` …)은 `desktopMain`에 같은 이름의 클래스가 있습니다. 쓰는 것만 있고, Android의 답과 같아야 합니다. 화면 코드를 두 벌로 나누지 않으려는 것입니다.

## 규칙

- `commonMain`에는 PC에 답이 없는 Android 클래스를 쓰지 않습니다. PC 쪽이 되는지는 아래 명령으로 봅니다.
- 파일을 옮길 때는 `git mv`만 있는 커밋을 먼저, 고치는 커밋을 따로 만듭니다(다른 브랜치에서 고친 것이 따라오게).
- 폰 앱의 모양과 동작은 옮기기 전과 같아야 합니다.

## 확인

```
./gradlew -p ui test                 # PC 쪽 빌드와 테스트(Android SDK 필요 없음). 폰의 테스트 중 Android가 필요 없는 것도 같이 돕니다
./gradlew :next:testDebugUnitTest    # 폰 앱
```
