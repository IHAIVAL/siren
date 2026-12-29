# PC 앱을 공개하는 법

공개와 태그는 **사용자가 그때 직접 말해야** 합니다. 여기 있는 것은 준비입니다(2026-12-28에 처음 적음. 아직 한 번도 공개하지 않음. 4번까지는 시험으로 끝까지 해 봤고, `pc-release.yml`은 진짜 태그로 돌려 본 적이 없음).

## 휴대폰과 나누는 법

- 릴리스를 따로 냅니다. 태그는 `pc-v<버전>`, 파일은 `siren-pc-<버전>.zip`과 `siren-pc-<버전>.zip.sha256`.
- PC 앱은 `pc-v` 태그만, 휴대폰 앱은 `next-v` 태그만 봅니다(`PcUpdate.pick`, `Updater.pick`).
- GitHub의 "Latest"는 휴대폰 릴리스에 둡니다. README가 `releases/latest`로 APK를 안내하기 때문입니다. `pc-release.yml`이 끝에 휴대폰 것으로 돌려놓습니다.

## 순서

1. 테스트용 빌드를 사용자가 써 보고 "공개"라고 말함.
2. 버전 세 곳(`desktop/build.gradle.kts`, `Main.kt`, `pc-probe.yml`)과 새 소식 세 언어. 버전은 사용자의 PC에 있는 테스트용 빌드보다 커야 그 PC에서도 업데이트로 보임(같으면 "최신"이라고 나옴).
3. `docs/release-notes/pc-v<버전>.md`.
4. `pc-probe.yml`을 그 커밋에서 `release`로 수동 실행. 테스트, 보안 검사, 설치 검사는 같고, `-PsirenRelease=true`로 만든 zip을 그 실행에 보관함(30일). 그 커밋의 메시지에 `[skip ci]`를 쓰지 않음: 태그가 그 커밋을 가리키면 `pc-release.yml`도 건너뛰어짐. 저장소 브랜치에는 올리지 않아서 100 MiB 제한이 걸리지 않음(릴리스 파일의 제한은 2 GiB).
5. 실행 전체가 초록인지 보고, 사용자에게 미리 채운 링크를 줌: `https://github.com/IHAIVAL/siren/releases/new?tag=pc-v<버전>&target=<그 커밋>&title=Siren%20PC%20<버전>`. "Set as the latest release"는 끔.
6. 사용자가 누르면 태그가 생기고 `pc-release.yml`이 돎: 그 커밋에서 초록으로 끝난 `release` 실행의 zip만 붙이고, 없으면 멈춤.
7. 업데이트 확인이 새 릴리스를 찾는지 봄(설치한 앱만 하루 한 번 스스로 봄. 켜고 끄기는 설정 > 정보).

## zip에 든 것

- `licenses/`: `GPL-3.0.txt`(전문), `NOTICES.txt`(든 라이브러리마다 이름, 버전, 라이선스, 고지), `Siren-MIT.txt`, `Apache-2.0.txt`, `MPL-2.0.txt`. Java의 고지는 `runtime/legal/`. 앱에서는 설정 > 정보 > 라이선스. 26.1227.3의 zip을 열어 확인함.
- C++ 런타임(`msvcp140.dll`, `vcruntime140.dll`)이 같이 있어 따로 깔 것이 없음. WebView2는 넣지 않음: Windows 11에는 들어 있고, Windows 10에는 보통 있음. 없으면 Spotify 웹 플레이어와 YouTube Music 로그인이 되지 않음.
- Soloist, 서명 키, 토큰은 없음.

## 새 사용자가 보는 것

1. zip을 받아 압축을 풀고 `Siren.cmd`를 엶. 압축 창 안에서 바로 열면 되지 않음.
2. 서명이 없는 앱이라(사용자 카드 2026-12-23 15:42 KST "서명 없이") Windows가 처음 한 번 확인을 물을 수 있음. **그 창의 글은 기록된 적이 없음**: 사용자에게 한 번 물어 그대로 적을 것. Windows 보안을 끄라고 하지 않음.
3. 앱이 첫 안내(투어)를 보여 줌. Spotify는 자기 Client ID를 만들어 로그인.
4. 설정 > 정보 > "이 PC에 설치". 그래야 시작 메뉴에 생기고 앱 안에서 업데이트됨.

지원: Windows 11 64비트에서 써 봄(ROG Ally, 갤럭시 북). Windows 10은 목표지만 돌려 본 적이 없음. ARM Windows는 만들지 않음.
