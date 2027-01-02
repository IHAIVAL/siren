---
name: verify
description: Siren 빌드마다 확인할 것. 앱 코드를 고친 뒤, 테스트 빌드를 만들거나 넘기기 전, 정식 배포 전에 이 순서대로 확인한다. (What to check for every Siren build: after changing app code, before handing over a test build, before a release.)
---

# Siren 빌드 확인 절차

2026-12-24에 그때까지의 결정과 CI가 실제로 하는 일을 맞춰 적었습니다. 괄호 안은 그 규칙을 정한 날(KST)입니다.
코드나 CI가 바뀌면 이 파일도 같은 커밋 묶음에서 고칩니다. 화면이 맞는지는 [docs/DESIGN.md](../../../docs/DESIGN.md)로 판단합니다.

**누가 무엇을 보나**: 자동 테스트와 CI는 Claude가, 실제 모습과 느낌은 사용자가 실기기에서 봅니다(12-03). 에뮬레이터 스크린샷 단계는 없습니다.

## 1. 고치는 동안

1. 신고된 버그마다 회귀 테스트를 하나 만들고, **고치기 전에 실패하는 것**을 먼저 봅니다(12-03).
2. 요소 하나에 구현 하나. 새 길을 만들었으면 옛 길을 같은 작업에서 지웁니다(12-03).
3. 바꾼 부분의 테스트만 돌립니다. 실패하면 고칠 때마다 실패한 것만 다시 돌립니다.

```
./gradlew :next:testDebugUnitTest --tests '*바꾼것Test' -x :next:behaviourDebugUnitTest     # 단위
./gradlew :next:behaviourDebugUnitTest --tests 'com.oneuibook.siren.next.ui.전체이름Test'    # 동작 (전체 이름이면 약 15초, '*X*'는 몇 분)
BEH_TABLET=panes ./gradlew :next:behaviourDebugUnitTest --tests '*.ui.BehaviourTest'          # 태블릿 창만
(cd core && cargo fmt --check && cargo clippy --locked --all-targets -- -D warnings && cargo test --locked)   # core/를 고쳤을 때
```

- `testDebugUnitTest`의 `--tests`는 뒤따르는 동작 테스트를 거르지 않습니다. 그래서 `-x`를 붙입니다.
- 클라우드에서는 `docs/PROGRESS.md`의 "클라우드 빌드 환경 메모"를 먼저 봅니다. 폰과 PC의 전체 테스트를 동시에 돌리면 메모리가 모자랍니다.

## 2. 무엇을 바꿨는지에 따라 더 볼 것

| 바꾼 것 | 더 볼 것 |
|---|---|
| 화면 배치, Canvas·움직이는 커버의 자리 | 동작 테스트 전체(`*.BehaviourTest`, 약 7분). 창 크기마다 따로 틀어질 수 있음 |
| 움직임 | 처음과 끝이 아니라 **매 프레임**을 보는 테스트. 되튐, 순간 이동, 번쩍임이 없는지 |
| 가사 화면 | PC의 `PcShellTest`도(`LC_ALL=C.UTF-8 ./gradlew -p desktop test`) |
| `ui/` 공용 코드 | PC 앱도 컴파일되는지 |
| `golden/`에 적힌 답이 달라짐 | 일부러 바꾼 것이 아니면 회귀. 일부러면 `GOLDEN_RECORD=1 ./gradlew :next:testDebugUnitTest -x :next:behaviourDebugUnitTest --tests '*GoldenTest'`로 다시 적고 바뀐 줄을 하나씩 봄 |
| 저장 형식, 설정 키, 업데이트 | `update-check`(아래 3) |
| `wear/`, 워치 연결·설치 | `watch-check`(아래 3) |
| `soloist-runtime/`, `LinuxRuntime.kt` | `soloist-runtime` 워크플로(올리면 저절로 돎): 실제 ARM에서 도는 테스트와, Android 17 에뮬레이터의 앱 안에서 뜨는 확인 프로그램. APK를 만들 때 `check…SoloistRuntime`이 테스트 빌드에는 다 있고 정식 빌드에는 하나도 없는지 봄 |
| 배경에서 도는 일 | `rest/Dormant.kt`를 거치는지(테스트 앱 잠자기). `DormantTest`가 직접 부른 것을 잡음 |
| 문자열 | `values`, `values-ko`, `values-ja` 셋 다 |
| 큰 화면 함수 | 메서드 하나가 10,000을 넘으면 Android가 컴파일하지 않아 끊김. APK를 만들 때 `check…MethodSizes`가 막음 |

테스트에 쓰는 영상·커버: 화면 UI가 찍힌 그림은 쓰지 않습니다. 움직임은 무늬가 자세한 진짜 커버로 봅니다.

## 3. 테스트 빌드를 만들 때

1. `next/VERSION`에 넘길 날의 날짜와 그날의 순번을 적습니다(`26.1227.1`, 한국 시간. 규칙은 `docs/VERSIONING.md`, 12-27부터). 자정을 넘기면 다시 적습니다.
2. 테스트 빌드는 **한 번에 하나**입니다. 만들고 있는 다른 빌드가 있으면 거기에 합칩니다(12-23).
3. `next.yml`을 그 브랜치에서 수동 실행합니다(`main`에 올리면 저절로 돎). 폰과 워치 APK가 같은 실행에서 나옵니다. APK(`apk`), 단위 테스트(`unit`), 동작 테스트 절반씩(`behaviour-1`, `behaviour-2`, `-PsirenBehaviourHalf`)은 나란히 도는 네 작업이라 APK가 먼저 올라옵니다. **같은 코드에서 테스트가 통과한 뒤에만** 넘깁니다(12-25).
4. 끝나면 알림에서 봅니다.
   - `next unit tests: N run, 0 failed`
   - `next behaviour-1 tests: N run, 0 failed; checks: N passed`, `behaviour-2`도 같은 줄. 실패는 까닭과 함께 오류 줄로 따로 나옵니다(2027-01-02부터).
   - 작업이 "lost communication"으로 끝나면 결과가 없는 것입니다. 통과한 것으로 치지 않고 그 작업만 다시 돌립니다.
   - 라이브러리 서버가 429로 거절하면 작업이 2~10분씩 쉬며 다섯 번까지 스스로 다시 합니다(2027-01-02부터).
   - `test build signer SHA-256` 이 `next-release.yml`의 `RELEASE_CERT_SHA256`과 같은지. 다르면 폰이 업데이트를 거절합니다(12-20).
   - 실행 번호(versionCode)가 지난 빌드보다 큰지. 작으면 설치되지 않습니다.
5. 앱 업데이트에 영향이 있는 빌드는 `update-check`: `.github/update-check/OLD`에 **마지막으로 넘긴 빌드의 커밋**을 적고 실행합니다. 예전 빌드에서 업데이트해 저장한 것이 남는지, 소스마다 한 곡씩 소리가 나는지 에뮬레이터로 봅니다. 화면 그림을 모으는 단계가 아닙니다.
6. 워치를 바꿨으면 `watch-check`. 워치 에뮬레이터 연결이 멈추면 실패한 작업만 한 번 다시 돌립니다.

## 4. 넘길 때

- "테스트용 빌드"라고 적고, 링크마다 **무엇이 바뀌었는지**와 **무엇을 해 보면 되는지**를 씁니다(12-02, 12-03).
- 테스트 결과는 지난 빌드에 없던 **새 실패가 있을 때만** 알립니다(12-03).
- 폰과 워치 APK는 같은 실행의 것을 함께 줍니다.
- 테스트 앱인지 확인: 이름 "Siren (테스트)", 회색 아이콘(12-23), 패키지 `io.github.ihaival.siren.next`.
- [실기기] 항목은 체크리스트로 부탁하고, 답을 받기 전에는 완료로 적지 않습니다. 해 보지 못한 것은 해 보지 못했다고 씁니다.
- 전에 신고된 문제를 "처음 발견"이라고 하지 않습니다.
- `docs/PROGRESS.md` 맨 위에 빌드 번호, 커밋, 넣은 것, 남은 확인을 적습니다.

## 5. 정식 배포에서만 더 할 것

공개, 태그, `main` 병합은 **사용자가 그때 직접 말해야** 합니다. 준비는 미리 해 둡니다.

1. 새 기능 안내와 시작 가이드를 이번 버전에 맞게 세 언어로 다시 씁니다(12-23, 배포마다). `News.CURRENT`(`settings/Tour.kt`)를 올립니다.
2. `docs/release-notes/next-v<버전>.md`. 그림 링크가 모두 열리는지, 그림에 개인 이름이 보이지 않는지. 3.15.0까지의 앱은 이 글을 꾸밈 없이 보여 주므로 그대로 읽어도 읽히게 씀(쓰는 법은 `docs/PROGRESS.md`의 "업데이트 창의 새 소식").
3. 태그 없이 `next-release.yml`을 수동 실행해 봅니다: `release key: OK`, 설치해서 켜 보는 단계(smoke)에 앱이 꺼진 기록이 없는지.
4. 정식 빌드에는 워치 연결을 넣지 않습니다(12-23, `withWatch`).
5. 정식 빌드에는 Spotify 웹 플레이어 로그인 넘기기를 넣지 않습니다(12-27, 테스트 앱에서만). 폰은 `BuildConfig.TEST_APP`이 저절로 빼고, PC는 공개용으로 만들면(`release`, `docs/PC_RELEASE.md`) 빠집니다.
6. 태그 `next-v<버전>`은 `next/VERSION`과 같아야 하고, **테스트를 마친 그 커밋**에 붙입니다. 브랜치 끝이 더 나아갔을 수 있습니다.

## 6. 실패했을 때

환경 차이 / 원본에도 있던 실패 / 내 변경으로 나눕니다. 테스트를 지우거나 느슨하게 하지 않습니다. 기록에 있는 흔들리는 테스트:

| 테스트 | 알려진 것 |
|---|---|
| `SearchFieldTest.theBarIsNotComposedForTheField` | 커버 그림이 늦게 끝나면 하단바를 다시 그림 |
| `StatusInkWindowTest.unfoldedOverADarkSong` | 가끔 실패. 원인은 추측뿐 |
| `LinkRemoteTest.anotherDevicesState…`, `SearchPeekPageTest`, `FlipShrinkArtTest` | 컴퓨터가 바쁠 때 |
| `SpotifyAuthApiTest.pkceSignInStoresTokensEncrypted` | 암호문의 아무 글자들 사이에 우연히 "AT1"이나 "RT1"이 생김(4,924번 가운데 2번, 평문이 저장된 적은 없음) |
| `CiderMotionUnderTest.thePageUnderStaysMade` | "home asks again"은 테스트가 앱의 스레드를 0.1초 남짓만 기다려서였고 3.22.0에서 고침. "nothing moves after 6 frames"는 컴퓨터가 바쁠 때 한 번, 원인은 추측뿐 |
| `SplitCornersShotTest.tabletSide`, `MoreSyncTest` | 가끔 실패 |
| 동작 테스트가 모두 통과한 뒤 `SIGABRT` | 끝날 때 꺼진 것. 결과 XML로 판단 |

목록에 있다고 넘기지 않습니다. 그 테스트만 다시 돌려 통과하는지 보고, 이번 변경과 닿아 있으면 원인을 찾습니다.

## 7. PC 앱

PC 묶음(zip)은 PC 빌드 브랜치의 `pc-probe.yml`이 만듭니다(휴대폰 빌드와 별개). 버전이 세 곳에 있어 테스트가 서로 맞춰 보고, 빌드마다 Windows 보안 검사를 돌립니다. GitHub는 100 MiB가 넘는 파일을 받지 않습니다. 사용자에게 Windows 보안을 끄라고 하지 않습니다.

## 이제 하지 않는 것

| 옛 규칙 | 바뀐 것 |
|---|---|
| 화면 크기마다 에뮬레이터 스크린샷 찍기 | 12-03에 뺌. 사용자가 실기기에서 봄 |
| 0.20.0과 나란히 비교해 차이가 없을 때만 빌드(12-05) | 12-06에 뺌. 옛 앱도 2.8.7 뒤에 지움 |
| 빌드마다 에뮬레이터에서 폴드 울트라·폰을 눌러 보고 녹화(12-05) | 12-06에 뺌. 지금은 동작 테스트와 필요할 때의 `update-check` |
| 매번 테스트 결과를 모두 보고 | 12-03부터 새 실패만 |
