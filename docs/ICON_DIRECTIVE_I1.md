# Siren 아이콘 지시서 I1 — 앱 아이콘 교체

- 기준 코드: `IHAIVAL/siren` 커밋 `588cd14` (M3)
- 작성일: 2026-12-01
- 저장 위치: `docs/ICON_DIRECTIVE_I1.md`
- U1(`docs/UI_DIRECTIVE_U1.md`), L1(`docs/LYRICS_DIRECTIVE_L1.md`)과 별개입니다. `Settings.java`의 아이콘 고르기 부분만 U1과 같은 파일이므로 U1 병합 뒤에 하는 것을 권합니다.

## 1. 할 일 (배치 I1-A 하나)

같이 받은 파일 5개를 그대로 넣습니다. 모양과 색을 고치지 않습니다.

| 받은 파일 | 넣는 곳 | 비고 |
|---|---|---|
| `drawable/ic_launcher_siren_bg.xml` | `app/src/main/res/drawable/` | 새 파일. 바다 그라디언트와 울림 원 3겹 |
| `drawable/ic_launcher_siren_fg.xml` | `app/src/main/res/drawable/` | 새 파일. 꼬리, 거품 2겹, 모래 |
| `drawable/ic_launcher_siren_mono.xml` | `app/src/main/res/drawable/` | 새 파일. 테마 아이콘용 단색 |
| `mipmap-anydpi/ic_launcher.xml` | `app/src/main/res/mipmap-anydpi/` | **기존 파일을 바꿉니다.** 세 층이 위 파일을 가리킵니다 |
| `drawable/ic_stat_siren.xml` | `app/src/main/res/drawable/` | 새 파일. 재생 알림의 작은 아이콘(흰색 꼬리 실루엣) |

- 브랜치 `i1-icon`, 커밋 메시지 앞에 `I1-A:`.

### 예전 아이콘과 아이콘 고르기 기능을 없앱니다 (사용자 결정)

홈 화면에 보이는 아이콘은 `ic_launcher`가 아니라 `AndroidManifest.xml`의 `activity-alias` 세 개(`.LauncherClassic`, `.LauncherNeon`, `.LauncherBloom`)가 정하고, 설정의 "앱 아이콘"(`Settings.java` 241행 근처, 312~319행의 `setComponentEnabledSetting`)이 이 별칭을 켜고 끕니다. Siren 아이콘 하나만 남기므로 이 구조를 통째로 없앱니다.

1. 별칭 세 개를 지우고, 홈 화면 실행 항목(`MAIN` + `LAUNCHER`)을 `MainActivity`에 직접 답니다. 별칭에 다른 설정(바로가기, 다른 인텐트 필터 등)이 붙어 있으면 `MainActivity`로 옮깁니다. 이렇게 하면 예전에 어떤 아이콘을 골랐든 실행 아이콘이 반드시 하나 남습니다.
2. 설정의 "앱 아이콘" 항목과 그 코드, 저장 키를 지웁니다. 문자열 `set_app_icon`, `app_icon_classic`, `app_icon_neon`, `app_icon_bloom`, `app_icon_note`, `app_icon_changed`를 3개 언어에서 지웁니다.
3. 예전 아이콘 파일을 지웁니다: `mipmap-anydpi/ic_launcher_classic.xml`, `ic_launcher_neon.xml`, `ic_launcher_bloom.xml`, `drawable/ic_launcher_bg.xml`, `ic_launcher_fg.xml`, `drawable-nodpi/ic_launcher_neon_*.png`, `ic_launcher_bloom_*.png`. 지우기 전에 다른 곳에서 쓰는지 찾아보고, 쓰는 곳이 있으면 지우지 말고 보고합니다. `ic_stat_note`는 알림에서 쓸 수 있으므로 건드리지 않습니다.
4. 아이콘 고르기를 검사하던 테스트는 기능과 함께 지웁니다(지시서로 없애는 기능이므로 `CLAUDE.md` 규칙에 맞습니다). 지운 테스트 목록을 보고합니다.
5. `Settings.java`는 U1도 고치는 파일입니다. 고치는 곳을 아이콘 고르기 부분으로만 한정합니다. U1이 병합된 뒤에 하면 충돌이 없습니다.
- 알려 둘 점: 별칭이 없어지므로 홈 화면에 꺼내 둔 아이콘은 업데이트 뒤 사라질 수 있습니다. 앱 서랍에서 다시 꺼내면 됩니다.
- 벡터 파일은 그라디언트(`aapt:attr`)를 씁니다. minSdk 31이라 문제없습니다. 빌드에서 경고나 오류가 나면 모양을 고치지 말고 보고합니다.

### 재생 알림의 작은 아이콘

재생 알림(미디어 알림) 제목 옆에 예전 프리즘 아이콘이 그대로 나옵니다. `LocalMusic.java` 684행의 `.setSmallIcon(R.drawable.ic_stat_prism)`을 `R.drawable.ic_stat_siren`으로 바꿉니다.

- `ic_stat_prism`을 쓰는 다른 곳이 없으면 `ic_stat_prism.xml`을 지웁니다. `PrismUiTest.java` 1430행 근처의 테스트가 이 아이콘을 보므로 새 아이콘 이름으로 고칩니다(약하게 하지 않습니다).
- 알림의 이전, 재생, 다음, 셔플, 반복 아이콘(`ic_stat_prev` 등)은 이번에 건드리지 않습니다.
- 스포티파이로 재생할 때의 알림도 같은 코드를 타는지 확인하고, 다른 곳에서 작은 아이콘을 따로 정하면 거기도 같이 바꿉니다.

## 2. 확인

- `testDebugUnitTest` 통과. `ic_launcher`를 직접 보는 테스트가 있으면 결과가 달라진 것만 고치고 목록을 보고합니다.
- 테스트 추가: 실행 항목(`MAIN` + `LAUNCHER`)이 정확히 하나이고 아이콘이 `ic_launcher`인지.
- 실기기(폴드6, 탭 S10+): 업데이트 설치 뒤 앱 서랍에 아이콘이 하나만, 새 것으로 보이는지. 설정에 "앱 아이콘" 항목이 없는지. 홈 화면과 앱 서랍에서 아이콘이 잘리지 않는지, 꼬리 끝이 가장자리에 닿지 않는지. 설정에서 테마 아이콘(배경화면 색 따라가기)을 켰을 때 단색 아이콘이 나오는지, 밝은 테마와 어두운 테마 둘 다.
- 실기기: 음악을 틀고 알림 창과 상단 재생 패널에서 제목 옆 아이콘이 꼬리 모양으로 나오는지, 상태 표시줄의 작은 아이콘도 같은지.
- `docs/PROGRESS.md`에 기록합니다.

## 3. 결정 기록 (이 문서에서는 작업하지 않음)

앱 안 아이콘은 방향만 정했습니다. 작업은 U1 10.2의 아이콘 현황표가 나온 뒤 별도 지시서로 합니다.

- 기본 스타일: 외곽선형. 출처는 Lucide(ISC 라이선스, 일부는 Feather에서 온 MIT). 필요한 것만 벡터 파일로 넣고 라이브러리는 추가하지 않습니다.
- 선택·켜짐 표시: 강조색. 플레이어 안은 앨범 색, 그 밖은 M3E 고정색.
- 예외 두 가지: 좋아요는 켜지면 속을 채움, 재생 조작(이전, 재생·일시정지, 다음)은 채움형. 이 둘은 직접 그립니다.
