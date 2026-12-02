# 버전 관리

2026-12-02 사용자 요청("지금까지 모든 개선/apk들 버전 이름 붙여서 버전관리")으로 정한 규칙입니다.

## 이름

| 빌드 | 버전 이름 (`versionName`) | `versionCode` | 만드는 곳 |
|---|---|---|---|
| 개발용 디버그 APK | `0.1.0-dev.<N>` | `N` | `.github/workflows/debug-apk.yml` |
| 알파 배포 APK | `0.1.0-alpha.<M>` (태그 `v0.1.0-alpha.M`) | `100 + 릴리스 실행 번호` | `release.yml` (알파 브랜치, 아직 병합 전) |
| 로컬 빌드 (값을 안 줬을 때) | `0.1.0-alpha` | `1` | `app/build.gradle.kts` 기본값 |

- `N`은 GitHub Actions `debug-apk` 워크플로의 실행 번호(`github.run_number`)입니다. 실행마다 1씩 커지고 브랜치가 달라도 겹치지
  않아서, 여러 스레드가 동시에 올려도 이름이 하나씩만 나옵니다. 커밋 수(`git rev-list --count`)는 병렬 브랜치에서 같은 값이
  나와서(예: 566이 두 빌드) 쓰지 않았습니다.
- 버전 이름은 `app/build.gradle.kts`의 `sirenVersionName` / `sirenVersionCode` Gradle 속성으로 들어갑니다(알파 브랜치와 같은 줄).
  앱 안에서는 `MainActivity.VERSION`(= `BuildConfig.VERSION_NAME`)으로 설정 > 정보, 업데이트 화면, User-Agent에 보입니다.
- 디버그와 배포 APK는 서명 키가 달라서 서로 덮어 설치되지 않으므로 `versionCode` 범위가 겹쳐도 문제없습니다.
  디버그 APK는 업데이트 자동 확인을 하지 않습니다.

## APK 파일과 목록 (`u1-shots` 브랜치)

- `builds/siren-<버전>[-<꼬리표>]-<커밋>.apk`: 버전 이름이 붙은 APK. 링크: `https://github.com/IHAIVAL/siren/raw/u1-shots/builds/<파일>`
- `builds/README.md`: 모든 빌드의 버전, 시각(한국 시간), 커밋, 요약, 링크. 최신이 위. `builds/index.tsv`에서 만듭니다.
- `apk/siren-u1-debug-ci-<커밋>.apk`: 예전 이름. 이미 나간 링크가 깨지지 않게 계속 같이 올립니다(내용이 같아 git에는 한 번만 저장).
- CI의 apk 작업이 빌드마다 위 세 가지를 갱신합니다(`.github/builds_index.py`).

## 버전 관리 이전 APK (2026-11-30 ~ 2026-12-02)

- 그 전에 올라간 APK 245개(Siren)는 앱 안에 `1.0.0`으로 보입니다. 다시 빌드하면 다른 APK가 되므로 파일은 그대로 두고,
  만든 실행 번호로 이름을 나중에 붙여 `builds/`에 같은 내용으로 넣었습니다.
- 꼬리표: `design` = 디자인(D) 브랜치 빌드(D 빌드는 2026-12-02 중단), `i1` = 아이콘 브랜치 빌드,
  `local` = PC에서 만든 빌드(실행 번호가 없어 `0.1.0-local.1`, `.2`).
- 폴더블 데모(`foldable-demo-debug-ci-*.apk`, 별도 앱)는 Siren 버전에 넣지 않았습니다.

## 앞으로

- 알파 태그를 달면 `0.1.0-alpha.1`, 다음 개발 빌드는 그대로 `0.1.0-dev.<N>`입니다. 0.1.0을 정식으로 내면 개발 빌드의 앞부분을
  다음 목표 버전(예: `0.2.0-dev.<N>`)으로 바꿉니다. 바꿀 곳은 `debug-apk.yml`의 `VER=` 한 줄입니다.
