**결과:** FAIL 0, WARN 6, PASS 49입니다. 크래시나 ANR은 없지만 화면 프레임 지연과 YouTube Music 로그아웃 관련 경고가 있습니다. 보고서가 중간에 잘려 뒷부분(lyric video reading 이후)은 확인하지 못했습니다.

**프레임 지연**
- **가사 페이지 프레임 (WARN):** 120Hz에서 평균 19.9 ms, late 22.8%입니다. 전체 slow frames도 41%이고, 플레이어 대기 상태가 late 39.3%로 더 나쁩니다. 가사 페이지만의 문제가 아니라 앱 전반에서 delay와 RenderThread 대기가 큰 것으로 보입니다.
  - 가사 열기 중 7프레임 연속 누락(최대 118 ms, delay 64 ms)이 있었습니다. 래스터화된 가사 라인이 410 MB로 큰 점도 의심됩니다.
  - 확인할 것: 이번에 실행되지 않은 "lyrics auto measurement"와 RenderThread 샘플을 돌려 보세요. `Lyrics.drawRow`의 slow frame 누적이 1.7 s, `page.rows`의 최대값이 88 ms인 부분도 살펴보세요.

**Spotify**
- **in-app player (WARN):** 페이지가 1156 ms 멈춘 적이 1회 있습니다. 앱 시작 직후(-931 s) google search 페이지와 open.spotify가 함께 떠 있던 시점이라 WebView 초기화 부담일 가능성이 큽니다.
  - 이후 heartbeat 간격은 251 ms로 안정적이었습니다. 시작 시점에만 재현되는지 확인하세요.
  - 같은 계정에 다른 Siren 플레이어(Speaker, Computer 2대)가 있어 Connect 응답이 오갔습니다. 이것도 영향이 있었는지 함께 보세요.
- **canvas (WARN):** "answered, no clip"은 현재 곡(TiDE – Window)에 Canvas가 없다는 뜻으로 보입니다. 기록상 39곡은 클립이 있고 43곡은 없으며, 에러는 0입니다. Canvas가 확실히 있는 곡으로 재확인하면 됩니다.

**YouTube Music (모두 로그아웃 상태가 원인)**
- **up-next, signed-in player(InnerTubeX), search (WARN 3개):**
  - up-next 3곡 중 영상이 있는 곡은 0곡입니다.
  - InnerTubeX는 PO token이 시작되지 않아 128 kbps만 가능합니다.
  - 'BLOODY STREAM Coda' 검색에서 곡 행이 0개였고, 앨범 페이지의 곡은 GREY_OUT으로 나왔습니다.
  - 먼저 YTM 로그인 후 다시 테스트해 보세요. 로그인 후에도 songs filter가 0행이면 KR 지역 제한이나 파서 문제를 의심해 볼 만합니다.

**참고:** Siren link는 표에서 "off"로 나오지만 상세에는 `on: true, found: 3`으로 되어 있어 표시가 서로 맞지 않습니다.
