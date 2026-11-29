# Siren 디자인 계획: Material 3 Expressive + 반투명 유리(frosted glass)

작성 2026-11-30. **계획 문서입니다. 이 문서만으로는 아무것도 구현하지 않습니다.** 각 단계는 사용자 확인을 받은 뒤 시작합니다.
작업 규칙은 `docs/PLAN.md` 1·3절과 `CLAUDE.md`를 그대로 따릅니다.

## 1. 목표

- 앱 전체의 디자인 언어를 **Material 3 Expressive**(이하 M3E)로 바꾸고, 표면(카드, 막대, 패널)은 지금 Siren의 **반투명 유리 효과**를 살려 M3E 모양에 맞춥니다.
- 플레이어는 사용자가 준 Cider 참고 그림의 배치와 느낌을 따릅니다(4절). Cider의 코드·아이콘·이미지는 쓰지 않습니다.
- 기능은 바꾸지 않습니다. 보이는 모양, 움직임, 배치만 바꿉니다.

## 2. M3E가 무엇인가 (확인한 사실)

- Material Design 3을 넓힌 것으로, 색·모양·글자·움직임·부품이 더 생기 있고 표현력 있게 바뀌었습니다. 동적 색(Material You)을 그대로 지원합니다. 2025-05-13 발표.
- **움직임**: 곡선(easing) 대신 **스프링 물리**를 씁니다. 6개 토큰(값은 MDC 1.14.0과 Compose 소스에서 확인):

  | 토큰 | Expressive (감쇠 / 강도) | Standard |
  |---|---|---|
  | FastSpatial | 0.6 / 800 | 0.9 / 1400 |
  | DefaultSpatial | 0.8 / 380 | 0.9 / 700 |
  | SlowSpatial | 0.8 / 200 | 0.9 / 300 |
  | FastEffects | 1.0 / 3800 | 1.0 / 3800 |
  | DefaultEffects | 1.0 / 1600 | 1.0 / 1600 |
  | SlowEffects | 1.0 / 800 | 1.0 / 800 |

  Spatial은 위치·크기·회전, Effects는 색·투명도에 씁니다.
- **모양**: 모서리 단계 4·8·12·16·28dp·완전 둥근 모양에 20·32·48dp가 추가. 35개 기본 도형(쿠키, 클로버, 해, 하트 등)과 도형 사이 **모양 바꾸기(morph)**.
- **글자**: 기본 15개 글자 스타일마다 더 굵은 "강조(Emphasized)" 스타일이 하나씩 추가(보통 → 중간, 중간 → 굵게).
- **색**: Expressive 색 체계. 화면 대비(표준·중간·높음) 단계 지원.
- **새 부품**: 버튼 그룹, 나뉜 버튼, 모양이 바뀌는 토글 버튼, FAB 메뉴, 떠 있는/붙은 도구막대, 로딩 표시(도형이 바뀜), **물결 진행 막대**, 넓은 내비게이션 레일, 짧은 내비게이션 막대, 강조 목록 항목, 캐러셀, 검색 막대 변형.

## 3. 만드는 방법: 추천과 선택지

Siren은 화면을 전부 직접 그리는 앱이라(외부 라이브러리 0개, AGSL 유리 효과), Google의 완성품 부품을 그대로 끼워 넣기 어렵습니다.

| 방법 | 장점 | 단점 |
|---|---|---|
| **A. 직접 구현 (추천)**: M3E 규칙(색 역할, 글자, 모양, 스프링)을 앱 안의 작은 "디자인 토큰" 층으로 만들고, 지금의 화면 그리기 코드가 그 값을 쓰게 바꿈 | 지금 구조와 유리 효과를 그대로 살림. 앱 크기 거의 그대로 | 규칙을 직접 옮겨야 함. Google이 값을 바꾸면 따라가야 함 |
| B. Material Components(MDC 1.14.0, View용) 도입 | M3E 테마·부품이 이미 있음 | AppCompat 등 여러 라이브러리가 딸려 옴(앱 크기 증가). Google 부품과 직접 그린 유리 화면이 섞여 어색해짐 |
| C. Jetpack Compose 1.5.0으로 다시 작성 | M3E가 가장 완전하게 들어 있음 | 화면을 사실상 전부 다시 만들어야 함 |

A로 가면 필요한 라이브러리(3절 규칙상 **사용자 승인 필요**):
- `androidx.graphics:graphics-shapes:1.1.0`: 도형과 모양 바꾸기. 127KB, Compose 없이 Canvas에 그릴 수 있음. Apache 2.0. 35개 기본 도형 정의는 공개 소스(Apache 2.0)에서 옮김.
- (선택) `androidx.dynamicanimation`: 스프링 계산. 대신 작은 스프링 계산기를 직접 써도 됨 → **직접 작성을 기본값으로 제안**.
- 색 계산(`material-color-utilities`, Apache 2.0)은 별도 배포판이 없어, 필요하면 소스를 그대로 가져와(라이선스 고지 포함) 씁니다.

## 4. 플레이어 (사용자가 준 참고 그림 기준)

플레이어 배치 변경은 M3 단계에서 먼저 만들고, M3E 색·글자·모양·움직임은 이 계획의 단계에서 덧입힙니다.

**폰(접은 화면)**
- 앨범 커버가 상태 표시줄까지 화면 위쪽을 꽉 채움(테두리 없음).
- 커버 아래로 **위아래가 뒤집힌 커버가 흐리게 이어지는 반사**. 설정 "반사": 자동 / 항상 / 끄기. 자동은 기본 켬, 배터리 절약 중이거나 커버 해상도가 낮으면 끔.
- 커버 영역을 좌우로 넘겨 커버 ↔ 가사(점 표시).
- 가사를 열기 전에도 **지금 부르는 가사 한 줄**이 표시됨.
- 제목·아티스트 + ☆·… / 가는 진행 막대(M3E 단계에서 **물결 진행 막대**) / 동그란 배경 없는 큰 재생 버튼(M3E 단계에서 버튼 그룹 규칙과 재생↔일시정지 모양 바꾸기).
- 아래 막대: "재생 중: (앨범·플레이리스트)" + 추가·가사·기기.

**펼친 화면·태블릿**
- 3단계: 한쪽 패널 → 가운데 정렬 전체화면 → 정보 표시(가사·다음 곡).
- 정보 표시: 커버가 왼쪽 절반을 위아래 끝까지 선명하게 채우고 오른쪽 가장자리에서만 배경색으로 스며듦. 배경은 커버에서 뽑은 색. 왼쪽 아래에 작은 반투명 정보 카드(제목·아티스트·음질·…). 재생 버튼은 카드나 커버를 누르면 나타남. 오른쪽에 다음 곡 또는 큰 글씨 가사, 아래에 전환 스위치.

## 5. 반투명 유리 규칙

M3E 공식 문서에서 흐림·반투명 표면에 대한 지침은 찾지 못했습니다(확인 못 함). 그래서 아래 규칙을 Siren이 정합니다.
- **표면 단계**: M3의 표면 단계(가장 낮음 ~ 가장 높음)를 유리의 "흐림 정도 + 색 입힘 정도"에 짝지음. 높은 표면일수록 덜 비치고 색을 더 입힘.
- **글자 대비**: 유리 위 글자는 가장 나쁜 배경(아주 밝거나 어두운 커버)에서도 작은 글자 4.5:1, 큰 글자 3:1 이상. 자동 테스트로 확인.
- **대비 설정**: Android 14 이상의 "대비" 설정(표준·중간·높음)을 따라 유리를 덜 비치게.
- **꺼질 때 대비**: AGSL 유리는 Android 13 이상에서만 됩니다(Siren 최소 지원은 12). 12·12L, 배터리 절약, 효과 줄이기 설정에서는 **불투명 표면**으로 그립니다(지금도 있는 대체 경로를 M3E 색으로 맞춤).

## 6. 화면별 적용

| 화면 요소 | M3E 기준 | 비고 |
|---|---|---|
| 아래 탭 막대(폰) | 짧은 내비게이션 막대 | 지금 떠 있는 유리 막대를 M3E 모양·움직임으로 |
| 펼친 화면·태블릿 | PC형 배치(사이드바 + 아래 재생 막대) 유지 | 사용자 결정. 사이드바를 넓은 레일 규칙으로 다듬음 |
| 미니 플레이어 | 떠 있는 도구막대 | |
| 플레이어 | 4절 | 물결 진행 막대, 버튼 그룹, 모양 바꾸기 |
| 목록(곡·앨범) | 강조 목록 항목 | 줄 간격·모서리 |
| 검색 | 넓은 화면은 붙은 검색 막대 | |
| 설정 | 강조 목록 + 세 갈래 선택(예: 반사 자동/항상/끄기) | |
| 불러오는 중 | 로딩 표시(도형 바뀜) | |
| 대화상자·메뉴 | 유리 메뉴를 M3E 모양으로 | 시스템 대화상자는 그대로 |

화면 크기 구분은 M3 기준과 맞춥니다: 폭 600dp 미만 좁음 / 600~839 중간 / 840~1199 넓음 / 1200~1599 큼 / 1600 이상 아주 큼. 지금 `ScreenClass`의 600×480 기준은 그대로 두고, 이 단계 구분은 간격·열 수에만 씁니다.

## 7. 단계

| 단계 | 하는 일 | 완료 기준 |
|---|---|---|
| D0 | 디자인 토큰 층(색 역할, 글자, 모양, 스프링, 간격) 만들기. 아직 화면은 그대로 | 토큰 값 단위 테스트, 기존 테스트 통과 |
| D1 | 색: 동적 색(시스템 팔레트, Android 14+는 역할 색 직접 사용, 12~13은 팔레트로 계산) + 대비 단계 | 밝은/어두운/대비 3단계 스크린샷, 대비 자동 검사 |
| D2 | 글자: 강조 스타일 포함 글자 단계를 Manrope로(M4 폰트 작업과 합침) | 다섯 굵기·강조 스타일 테스트 |
| D3 | 모양·움직임: 모서리 단계, 도형 바꾸기, 스프링으로 애니메이션 교체 | 실기기에서 끊김 없음 |
| D4 | 화면별 적용(6절) | 화면별 스크린샷 비교, 실기기 확인 |
| D5 | 유리 규칙(5절)과 대체 경로 | 배터리 절약·Android 12에서 불투명 확인 |
| D6 | 접근성 마무리(대비, 글자 크기 1.3배, 터치 영역) | 자동 검사 + 실기기 |

## 8. 순서 제안

지금 진행 중인 M3(화면 전환, 플레이어 3단계, 플레이어 배치 변경) → M4(폰트, 첫 배포) → **D0~D6** → M5(홈 화면 위젯, M3E 모양으로).
M4의 Manrope 작업은 D2와 겹치므로 M4에서 글꼴만 넣고, 강조 스타일은 D2에서 더합니다.

## 9. 시작 전에 정할 것

1. 만드는 방법 A(직접 구현) 승인, `graphics-shapes` 라이브러리 추가 승인.
2. 색: 휴대폰 배경화면 색을 따르는 동적 색만 쓸지, Siren 고유 색(지금의 강조색 목록)도 고를 수 있게 둘지.
3. 공식 디자인 사이트(m3.material.io) 확인: 이번 조사에서 그 사이트 접속이 막혀 일부를 확인 못 했습니다. 클라우드 환경에서 그 주소를 허용하면 착수 전에 다시 확인합니다.

## 10. 확인 못 한 것

- M3E 공식 "기둥" 목록과 각 부품의 정확한 치수(m3.material.io 접속 불가).
- 흐림·반투명 표면에 대한 공식 지침.
- 디자인 토큰 JSON 내보내기 지원 여부.
- Samsung One UI의 색 팔레트가 다른 앱에 전달되는 방식에 대한 Samsung 공식 문서.
- MDC 1.14.0에 FAB 메뉴(View용)가 없다는 점(없다고 보이지만 확정 아님).

## 11. 출처

- Material 3 in Compose(설명): https://developer.android.com/develop/ui/compose/designsystems/material3
- Compose Material 3 릴리스 노트(1.5.0, 2026-11-18): https://developer.android.com/jetpack/androidx/releases/compose-material3
- 스프링 토큰(Compose 소스): https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ExpressiveMotionTokens.kt
- MDC 1.14.0: https://github.com/material-components/material-components-android/releases/tag/1.14.0 , 움직임 문서 https://raw.githubusercontent.com/material-components/material-components-android/master/docs/theming/Motion.md
- graphics-shapes 1.1.0: https://developer.android.com/jetpack/androidx/releases/graphics
- material-color-utilities: https://github.com/material-foundation/material-color-utilities
- 동적 색: https://developer.android.com/develop/ui/views/theming/dynamic-colors , https://developer.android.com/reference/android/R.color , Samsung 조건(MDC 소스) https://github.com/material-components/material-components-android/blob/master/lib/java/com/google/android/material/color/DynamicColors.java
- 흐림 API: https://developer.android.com/reference/android/graphics/RenderEffect , https://developer.android.com/reference/android/view/WindowManager
- 접근성 대비: https://developer.android.com/guide/topics/ui/accessibility/apps , 대비 설정 https://developer.android.com/reference/android/app/UiModeManager
- 화면 크기 구분: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes , 큰 화면 배치 https://developer.android.com/guide/topics/large-screens/large-screen-canonical-layouts
