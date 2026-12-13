# Siren 디자인 계획: One UI 9 모양 + M3E 색 + 반투명 유리

작성 2026-11-30(U1 10.1, `DESIGN_M3E_PLAN.md`를 고쳐 씀). **계획 문서입니다. 이 문서만으로는 아무것도 구현하지 않습니다.** 각 단계는 사용자 확인을 받은 뒤 시작합니다.
작업 규칙은 `CLAUDE.md`, `docs/PLAN.md`, `docs/UI_DIRECTIVE_U1.md`(우선)를 따릅니다.

## 1. 방향 (U1 2절, 사용자 결정)

| 영역 | 모양·배치 | 색 | 재질 |
|---|---|---|---|
| 플레이어(폰 배치, 분할 패널, 전체 화면, 가사·대기열) | Cider와 스포티파이 공식 앱 기준. U1 결과가 출발점(5절) | M3E 색 역할 + 표지 색 | 유리 |
| 플레이어가 아닌 화면(홈, 탐색, 보관함, 설정, 검색, 목록, 메뉴) | **One UI 9** | **M3E 동적 색 역할** | 유리 |

예전 계획의 "앱 전체를 M3E 부품·모양·움직임으로"는 버립니다. M3E에서 가져오는 것은 **색 역할과 글자 단계**이고, 모양과 배치는 One UI를 따릅니다.

## 2. One UI 9 모양 규칙

### 2.1 확인한 사실

- One UI 9: Android 17 기반, 2026년 7월 Z Fold8과 함께 출시, Fold6에는 2026년 가을 한국부터 배포(부록 B).
- 알약 모양의 떠 있는 하단 탭과 유리 느낌은 One UI 8.5에서 들어왔고, 9에서 흐림을 쓰는 곳이 늘었습니다(부록 B, 언론 보도).
- 미디어 플레이어의 진행 막대 색이 표지 색을 따릅니다(부록 B).
- 삼성 공식 One UI 문서(developer.samsung.com/one-ui, 2026-11-30 읽음). **버전 표시가 없어** One UI 9 기준인지 알 수 없습니다.
  - 앱 바: 표준(줄어든) 높이와 확장 앱 바 두 가지. 아래로 스크롤하면 확장 앱 바가 표준 높이로 줄고, 위로 스크롤하면 다시 펼쳐짐. 제목 줄의 동작 버튼은 2개까지, 한 화면에 버튼 3개 이하 권장.
  - 하단 탭: 글자만, 4개 미만 권장, 필요하면 5개까지. **탭 사이를 좌우로 넘겨 이동하지 않음.**
  - 버튼: 평면(낮은 강조)과 채운 버튼(중간·높은 강조). 한 화면에는 버튼 모양 한 가지만.
  - 목록: 주 글자는 31자 안으로(두 줄로 넘치지 않게). 스위치는 그 줄의 오른쪽 끝.
  - 기본 배치: 위쪽은 넓은 여백의 "보는 영역", 아래쪽은 "조작 영역". 초점 블록은 카드, 목록, 그림.
  - 수치(dp)는 글에 없고 그림에만 있어 아직 뽑지 못했습니다.

### 2.2 기기 화면에서 뽑을 것 (사용자 캡처 필요)

Fold6(커버·안쪽)와 Tab S10+의 One UI 9 기본 앱 캡처로 아래 값을 잽니다. 캡처를 받기 전까지 이 표는 비어 있습니다.

| 항목 | 볼 화면 | 잴 값 |
|---|---|---|
| 모서리 반경 | 설정 목록 묶음 카드, 갤러리 앨범 카드, 대화상자 | dp |
| 목록과 카드 | 설정 첫 화면, 삼성 뮤직 곡 목록 | 줄 높이, 좌우 여백, 묶음 사이 간격, 구분선 유무 |
| 하단 탭(알약) | 삼성 뮤직, 갤러리 | 높이, 아래·좌우 여백, 선택 표시 모양, 흐림 |
| 큰 제목 머리글 | 설정, 삼성 뮤직 보관함 | 펼친 높이, 제목 글자 크기, 줄어든 높이 |
| 버튼·스위치 | 설정 세부 화면, 대화상자 | 버튼 높이·반경, 스위치 크기 |
| 글자 크기 | 위 화면 전부(기본 글꼴 크기 설정에서) | 제목, 본문, 보조 글자 sp |
| 흐림·투명 | 하단 탭, 빠른 설정, 알림 창, 대화상자 뒤 | 어디에 쓰는지, 비치는 정도 |

Siren의 지금 값(비교용): 카드 반경 26dp(`Ui.cardRadius`), 유리 흐림 ≥22dp(`Glass`), 하단 알약 막대와 줄어드는 큰 제목 머리글은 이미 있음(`Dock`, `Header`).

## 3. 색 토큰: M3 색 역할 ↔ One UI 모양의 부분

| One UI 모양의 부분 | M3 역할 | 비고 |
|---|---|---|
| 화면 바탕 | surface | 어두운 모드 surfaceDim 쪽 |
| 목록 묶음 카드 | surfaceContainer | 묶음 안 선택된 줄은 surfaceContainerHigh |
| 떠 있는 하단 탭(유리 색 입힘) | surfaceContainerHigh + 투명 | 선택 탭 표시: secondaryContainer / 글자 onSecondaryContainer |
| 큰 제목 머리글 | 바탕은 surface, 제목 onSurface | 줄어든 상태 바탕은 유리(4절) |
| 주 글자 / 보조 글자 | onSurface / onSurfaceVariant | |
| 채운 버튼(높은 강조) | primary / onPrimary | 한 화면에 한 가지(One UI 규칙) |
| 평면 버튼 | 글자 primary | |
| 스위치 켬 | 손잡이 onPrimary, 홈 primary | 끔: outline / surfaceContainerHighest |
| 구분선, 테두리 | outlineVariant | |
| 대화상자·메뉴 | surfaceContainerHigh(유리) | |
| 강조 배지, 선택 칩 | tertiary / tertiaryContainer | |
| 오류 | error / onError | |
| 플레이어 | 역할 이름은 같이 쓰되 원천은 표지 색(5절) | One UI 9 미디어 플레이어도 표지 색을 따름 |

대비 단계는 Android 14 이상의 대비 설정(표준·중간·높음)을 따릅니다. 유리 위 글자는 작은 글자 4.5:1, 큰 글자 3:1을 자동 테스트로 확인합니다.

**승인 항목 C1 — 색의 원천**: (가) 배경화면 동적 색, (나) Siren 고유 강조색(지금의 강조색 목록), (다) 재생 중인 표지의 색. 추천: 플레이어가 아닌 화면은 (가), 고유 강조색 (나)는 설정에서 고를 수 있게, 플레이어만 (다).

## 4. 유리

| 표면 단계 | 쓰는 곳 | 흐림 | 색 입힘 | 테두리 |
|---|---|---|---|---|
| 낮음 | 큰 제목 머리글이 줄었을 때, 목록 위에 겹친 머리글 | 지금 값 유지(≥22dp) | 지금 `glassTint` 0x5C(약 36%) | 없음 |
| 중간 | 하단 탭, 미니 플레이어(음악 막대), 사이드바 | ≥22dp | 지금 `gTint` 최소 불투명도 유지 | 위쪽 밝은 선(`gOutlineTop`) |
| 높음 | 메뉴, 대화상자, 시트 | ≥22dp | 더 진하게(제안: 불투명도 +15%p) | 위쪽 밝은 선 + 그림자 |

- 지금 Siren은 모든 떠 있는 표면이 같은 유리(설정 "유리 정도" 하나)입니다. 단계 구분은 메뉴·대화상자를 한 단계 진하게 하는 것만 더하는 안입니다.
- One UI 9과의 비교는 2.2의 캡처를 받은 뒤 값을 맞춥니다.
- 대체 경로는 그대로: 흐림은 API 33 이상(`Glass.shadersOk`), Android 12·12L과 절전 모드에서는 불투명 표면.

## 5. 플레이어

- U1 결과(폰 배치, 분할 패널 40/50/60, 띠, 2열 전체 화면, 가사·대기열 배경 후보)가 기준입니다. One UI와 M3E의 모양 규칙(모서리, 부품 모양, 스프링 움직임)을 플레이어에 강제하지 않습니다.
- 함께 쓰는 것: 색 토큰(3절)과 글꼴(M4의 Manrope).
- **확인 필요 — 스포티파이 디자인 지침**(developer.spotify.com/documentation/design, 2026-11-30 읽음)
  - "Artwork must be kept in its original form. Don't animate or distort it in any way. This includes applying overlays and blurring."
  - "Don't crop the artwork in any way." / "Don't overlay images or text on top of the artwork. Don't cover the artwork with playback controls."
  - 표지 모서리: 작은·중간 기기 4px, 큰 기기 8px.
  - 스포티파이 콘텐츠는 로고로 출처를 표시하고(최소 70px), 메타데이터는 스포티파이로 돌아가는 링크를 둠.
  - 재생 화면 배경은 표지에서 뽑은 색(없으면 #191414).
  - 지금 Siren과 부딪힐 수 있는 것: 표지 반사(뒤집어 흐림), 표지를 흐린 배경(전체 창, 8.2 B 후보), 정보 화면에서 표지 위에 겹친 카드와 조작 버튼, 상태 표시줄까지 꽉 채운 표지(잘림), 둥근 모서리 값. 배경을 **표지와 별도로 그린 흐림**으로 볼지 "표지를 흐리게 한 것"으로 볼지는 지침 글만으로 판단할 수 없습니다. → **승인 항목 C4**.

## 6. 화면별 적용

| 화면 요소 | 기준 | 바꿀 것 |
|---|---|---|
| 하단 탭(폰, 분할 화면 왼쪽) | One UI 떠 있는 알약 탭 | 모양은 지금 것 유지, 값만 2.2에 맞춤. 탭 넘김 없음(지금도 없음) |
| 펼친 화면·태블릿 | PC형 배치(사이드바 + 아래 음악 막대) 유지 | 사이드바 목록 줄을 One UI 목록 규칙으로 |
| 큰 제목 머리글 | One UI 확장 앱 바 | 동작 버튼 2개까지(지금 대기열·프로필 2개로 맞음) |
| 목록(곡·앨범) | One UI 목록 | 줄 높이, 여백, 묶음 카드 |
| 설정 | One UI 설정(묶음 카드, 오른쪽 스위치) | 3갈래 선택은 목록 + 체크 |
| 검색 | One UI 검색 | 2.2 이후 정함 |
| 미니 플레이어 | 플레이어 쪽 | U1 6.1 결과 유지 |
| 대화상자·메뉴 | One UI 대화상자 모양 + 높은 단계 유리 | 시스템 대화상자는 그대로 |
| 불러오는 중 | One UI 진행 표시 | M3E 도형 로딩 표시는 쓰지 않음 |

화면 폭 구분은 지금 `ScreenClass`(태블릿 600×480, U1의 `splitPlayer`, `browseTablet`, `twoColumnPlayer`)를 그대로 씁니다.

### M3E에서 줄이거나 빼는 것

| M3E 요소 | 안 |
|---|---|
| 스프링 움직임 6토큰 | **줄임**: 지금 애니메이션 길이를 유지하고, 탄성(넘치는 반동)이 보이는 Expressive 값은 쓰지 않음. 쓰게 되면 Standard 값(감쇠 0.9)만 |
| 35개 도형·도형 바꾸기 | **뺌**: One UI에 없는 모양. `graphics-shapes` 라이브러리도 필요 없어짐 |
| 물결 진행 막대 | **뺌**(플레이어는 U1 진행 막대) |
| 버튼 그룹, FAB 메뉴, 떠 있는 도구막대 | **뺌** |
| 강조(Emphasized) 글자 스타일 | **남김**: 글자 단계에만 씀(M4 Manrope 작업과 합침) |
| 색 역할, 대비 단계 | **남김**(3절) |

## 7. 단계

| 단계 | 하는 일 | 완료 기준 |
|---|---|---|
| D0 | 토큰 층: 색 역할, 글자 단계, 모서리·간격(One UI 값), 유리 단계. 화면은 그대로 | 토큰 단위 테스트, 기존 테스트 통과 |
| D1 | 색: 동적 색(Android 14+ 역할 색 직접, 12~13은 팔레트로 계산) + 대비 단계 + C1 결정 | 밝음/어두움/대비 3단계 스크린샷, 대비 자동 검사 |
| D2 | 글자: Manrope + 강조 스타일 | 굵기·강조 스타일 테스트 |
| D3 | 모양: One UI 모서리·여백·목록·머리글 값(2.2 캡처 뒤) | 화면별 스크린샷 비교 |
| D4 | 화면별 적용(6절) | 화면별 스크린샷, 실기기 확인 |
| D5 | 유리 단계(4절)와 대체 경로 | 절전·Android 12에서 불투명 확인 |
| D6 | 접근성 마무리(대비, 글자 크기 1.3배, 터치 영역) | 자동 검사 + 실기기 |

예전 D3(도형 바꾸기·스프링)는 6절의 "줄이거나 빼는 것"에 따라 One UI 모양 값 적용으로 바뀌었습니다.
순서: U1 → M4(글꼴, 첫 배포) → D0~D6 → M5(홈 화면 위젯).

## 8. 승인받을 것

1. **C1 색의 원천**(3절).
2. **C2 M3E 축소안**(6절 표): 도형·물결 막대·버튼 그룹을 빼고 스프링은 Standard 값만. 승인되면 `graphics-shapes` 추가 요청은 철회.
3. **C3 유리 단계**(4절): 메뉴·대화상자를 한 단계 진하게.
4. **C4 스포티파이 표지 지침과 지금 표현**(5절): 반사, 표지 흐림 배경, 표지 위 카드·버튼, 꽉 채운 표지, 모서리 반경을 어떻게 할지. 개인 사용 앱이라도 Web API 이용 약관이 디자인 지침을 따르게 하는지 함께 확인해야 합니다.
5. **C5 캡처 요청**: Fold6(커버·안쪽)와 Tab S10+의 One UI 9 설정, 삼성 뮤직, 갤러리 화면(2.2 표).

## 9. 확인하지 못한 것

- One UI 9 전용 공식 디자인 문서가 있는지. developer.samsung.com/one-ui에는 버전 표시가 없고, 수치는 글이 아닌 그림에만 있습니다. 구조, 그리드, 색, 아이콘, 움직임, 큰 화면·폴더블 하위 문서는 아직 읽지 않았습니다.
- 스포티파이 디자인 지침이 반사·흐림 표현에 주는 제약의 범위(5절, C4). 지침 글은 "흐림 금지"이지만 표지와 따로 그린 배경에도 해당하는지 명시되어 있지 않습니다.
- One UI 9의 실제 dp 값(캡처 전).
- M3E 공식 사이트(m3.material.io) 내용: 이 환경에서 접속이 막혀 있습니다.
- Samsung의 동적 색 팔레트가 다른 앱에 전달되는 방식에 대한 Samsung 공식 문서.

## 10. 출처

- 삼성 One UI 디자인 문서: https://developer.samsung.com/one-ui/index.html , 앱 바 https://developer.samsung.com/one-ui/comp/app-bar.html , 하단 탭 https://developer.samsung.com/one-ui/comp/bottom-navigation.html , 버튼 https://developer.samsung.com/one-ui/comp/button.html , 목록 https://developer.samsung.com/one-ui/comp/list.html , 기본 배치 https://developer.samsung.com/one-ui/layout/basic.html
- One UI 9 보도: `docs/UI_DIRECTIVE_U1.md` 부록 B의 출처 목록
- 스포티파이 디자인 지침: https://developer.spotify.com/documentation/design
- Material 3 in Compose: https://developer.android.com/develop/ui/compose/designsystems/material3
- 스프링 토큰(Compose 소스): https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ExpressiveMotionTokens.kt
- 동적 색: https://developer.android.com/develop/ui/views/theming/dynamic-colors , https://developer.android.com/reference/android/R.color
- 흐림 API: https://developer.android.com/reference/android/graphics/RenderEffect
- 대비 설정: https://developer.android.com/reference/android/app/UiModeManager , 접근성 https://developer.android.com/guide/topics/ui/accessibility/apps
- 적응형 아이콘: https://developer.android.com/develop/ui/views/launch/icon_design_adaptive

## 부록 A. 아이콘 현황 (U1 10.2, 2026-11-30, 그림은 바꾸지 않음)

### 지금 있는 것

| 종류 | 파일 | 모양 | 출처 |
|---|---|---|---|
| 런처 기본(`ic_launcher`) | `mipmap-anydpi/ic_launcher.xml` | 적응형: 배경 `ic_launcher_bg`(벡터) + 전경 `ic_launcher_fg`(벡터 108dp). **단색 레이어 없음** | Prism 원본 |
| 런처 "Classic"(기본으로 켜진 별칭 `.LauncherClassic`) | `ic_launcher_classic.xml` | 위와 같은 배경·전경 + 단색 레이어 `ic_stat_note`(음표, 24dp 벡터) | Prism 원본 |
| 런처 "Neon"(별칭, 꺼짐) | `ic_launcher_neon.xml` | 배경·전경 PNG 432px(`drawable-nodpi`). 단색 레이어 없음 | Prism 원본 |
| 런처 "Bloom"(별칭, 꺼짐) | `ic_launcher_bloom.xml` | 배경·전경 PNG 432px. 단색 레이어 없음 | Prism 원본 |
| 알림 작은 아이콘 | `drawable/ic_stat_prism.xml` | 24dp 단색 벡터(`LocalMusic` 690행) | Prism 원본 |
| 알림 조작 버튼 | `ic_stat_play/pause/next/prev/shuffle_on/off/repeat_on/off/one` 10개 | 24dp 단색 벡터 | Prism 원본 |
| 앱 안 아이콘 | `Icons.java` | **65종**, 그림 파일 없이 `Canvas`에 24 단위 격자로 직접 그림(선 굵기·둥근 끝) | Prism 원본 + U1 변동 |
| 기기 칩 그림 | `drawable-nodpi/chip_*.png` 23개 | 음질 정보 화면의 칩셋 그림 | Prism 원본 |

런처 모양은 설정의 아이콘 선택(`Settings` 306행 부근, 별칭 켜고 끄기)으로 바뀝니다.

### 바꿔야 할 것과 규격

- **Siren 고유 런처 아이콘**: 지금은 모두 Prism 그림입니다. 적응형 아이콘 규격은 108dp 캔버스, 안쪽 72dp가 보이는 영역, 가운데 66dp 원이 안전 영역(마스크 모양과 관계없이 잘리지 않는 곳)입니다. 전경·배경은 벡터를 권합니다(지금 Neon/Bloom은 PNG 432px = 108dp × 4).
- **테마 아이콘용 단색 레이어**: 기본 `ic_launcher`, Neon, Bloom에 없습니다. Classic의 단색 레이어는 런처 그림과 다른 음표입니다. 새 아이콘은 전경과 같은 실루엣의 단색 레이어가 필요합니다.
- **알림 아이콘**: 24dp, 흰색 단일 색, 투명 배경. 새 런처 그림에 맞춰 `ic_stat_prism`을 바꿔야 합니다(파일 이름의 "prism"도 바꿀지 결정).
- **`Icons.PRISM`**: 런처 전경을 단색으로 옮긴 앱 안 로고(로컬 음원 출처 표시). 런처가 바뀌면 함께 바뀝니다.
- **`Icons.SPOTIFY`**: 원 안의 소리 곡선 3개로 스포티파이 로고와 닮게 직접 그린 그림입니다. `CLAUDE.md`는 소스 이름 표시를 예외로 두지만, 스포티파이 지침은 공식 로고 파일을 쓰고 변형하지 말라고 합니다. 공식 로고로 바꿀지, 글자 "Spotify"만 둘지 결정이 필요합니다.
- 이름 정리 제안(코드 변경 없음): `Icons.QUEUE`는 "플레이리스트에 추가"와 머리글 버튼에, `Icons.LIST`가 대기열 버튼에 쓰여 이름과 쓰임이 엇갈립니다. 그림을 정할 때 이름도 정리하는 안을 냅니다.

### U1로 생긴 변동

| 변동 | 내용 |
|---|---|
| AOD 삭제(3.1) | `Icons.AOD`(50) 삭제 |
| 보기 모드 단추 정리(6.4) | `LAYOUT_SIDE`(67), `LAYOUT_FULL`(68), `LAYOUT_INFO`(69) 삭제 |
| 음악 막대의 전체 화면 단추(6.1) | 새 그림 없이 `Icons.EXPAND` 재사용 |
| 분할로 돌아가기 단추(6.4) | `Icons.COLLAPSE` 재사용 |
| 대기열 단추 | `Icons.LIST` 재사용 |

69종 → 65종. 새로 그린 아이콘은 없습니다.
