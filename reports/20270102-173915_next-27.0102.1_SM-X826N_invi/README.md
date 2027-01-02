# Self test next-27.0102.1 · SM-X826N · Android 17

**1 fail · 2 warn · 50 pass · 2 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 1 실패 · 2 경고 · 50 통과 · 2 건너뜀. 크래시와 ANR은 없고, Spotify·YouTube Music 로그인과 재생은 모두 정상입니다. 리포트의 일부 상세(device / speed 등)는 중간에서 잘려 있습니다.

- **[FAIL] 플레이어 큐가 열리지 않음**
  - 기록된 상태는 `open=1.0 sheet=0.0`입니다. 플레이어는 열렸지만 큐 시트는 올라오지 않았습니다.
  - 메시지 끝의 "open"은 뜻이 분명하지 않습니다. 플레이어가 열린 상태에 머물렀다는 뜻인지, 큐 버튼을 누르는 단계에서 실패했다는 뜻인지 이 리포트만으로는 알 수 없습니다.
  - 확인할 것: `shots/r2_queue.jpg`에서 큐 버튼이 보이는지, 눌렸는지 봐 주세요.
  - "playback / unified mode"에 `app queue: off`가 찍혀 있습니다. 이 설정에서 큐 시트가 아예 나오지 않는 구조인지도 확인해 주세요.
- **[WARN] 일반 YouTube에서 '唱' 공식 음원을 찾지 못함**
  - 검색 결과에는 `【Ado】 Show（唱）` 같은 행이 실제로 있었습니다. 로그인은 YouTube에 정상 수락된 상태입니다.
  - 제목 매칭이 괄호 속 원제(唱)와 영문 제목(Show)을 같은 곡으로 보지 못했을 가능성이 큽니다.
  - 확인할 것: 괄호 안 별칭·원제를 비교하는 매칭 규칙.
- **[WARN] 가사 영상 읽기: 최근 5곡 중 0곡 찾음**
  - TiDE는 14일 캐시 때문에 다시 묻지 않았습니다.
  - luv 두 곡은 "한글 자막"으로 검색했지만 가사 영상이 0개였습니다.
  - 나머지 두 곡은 "충전 중에만" 설정 때문에 실행되지 않았습니다.
  - 알려진 곡 검색, OCR, 캡션 점검은 모두 통과했으므로 기능 고장보다는 대상 곡에 한글 자막 영상이 없는 쪽으로 보입니다.
  - 확인할 것: 충전 대기 설정이 의도한 동작인지.
- **[SKIP] 분할 화면·전체 화면 전환:** 60초 동안 창 변화가 없어 건너뛰었습니다. 테스트 중 창을 바꾸는 조작이 없었던 것으로 보입니다.

### 이전 빌드(26.1229.5)와 비교
- **홈 목록·새 목록 표시: 0.91초 → 6.43초**
  - 두 값이 똑같이 늘어서 시작 단계의 공통 지연 하나로 보입니다.
  - 커밋 중 홈 로딩을 건드렸다고 적힌 것이 없어, 원인은 이 리포트로 알 수 없습니다.
  - 확인할 것: 업데이트 직후 첫 실행(캐시 비어 있음)이었는지, 네트워크나 Spotify 웹 플레이어 응답이 느렸는지. 같은 조건에서 콜드 스타트를 다시 재 보면 가려집니다.
- **프레임 p95: 20 ms → 26 ms**
  - 반면 p99는 81 → 32 ms, 느린 프레임은 0.3% → 0.0%로 나아졌습니다.
  - 표본도 크게 다릅니다. 이전은 2,214프레임/257초, 이번은 130,461프레임/638초입니다.
  - 이번에는 720×1280 캔버스 영상이 재생 중이었고 이전에는 없었습니다. 가사 방식도 "단어 단위"에서 "줄 단위"로 달랐습니다.
  - 따라서 빌드 탓이라고 보기 어렵습니다. 확인하려면 같은 곡, 캔버스 유무를 맞춰 다시 측정해 주세요.
- **Apple 아티스트 아트: 594 ms → 1.5초**
  - 이전 실행은 재생 중인 곡의 아티스트를 조회하지 않았고(`not asked`), 이번에는 jp 스토어 검색과 페이지 조회가 추가되었습니다.
  - 한 일이 달라서 생긴 차이로 보이며, 악화로 보지 않습니다.
- **분할·전체 화면 항목이 빠진 것:** 위 SKIP과 같은 이유이며 빌드 변화가 아닙니다.

## 이전 빌드와 비교 (26.1229.5 → 27.0102.1)

나빠진 것 4개

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| device / speed | 프레임 p95 | 20 ms | 26 ms |  |
| device / speed | 홈 목록 | 0.91초 | 6.43초 |  |
| device / speed | 홈 새 목록 | 0.91초 | 6.43초 |  |
| apple / artist art: Apple Music artist page (no sign-in) | 오래 걸림 | 594 ms | 1.5초 |  |

좋아진 것: lyrics / now playing: what was found

이번에 확인하지 못한 것: transitions / 3. split screen, transitions / 4. whole screen, transitions / 3. split screen: split · cover, transitions / 3. split screen: split · lyrics, transitions / 4. whole screen: player · cover, transitions / 4. whole screen: player · lyrics

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| FAIL | player | round · player · queue | the queue did not come up: open |  |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 733 |
| WARN | lyric video reading | recent readings | last: no video last time (kept 14 days) (0 of 5 found) |  |

## 스크린샷 (11)

<table>
<tr>
<td align="center" valign="top"><a href="shots/r1_pages.jpg"><img src="shots/r1_pages.jpg" width="260"></a><br><code>r1_pages.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_cover.jpg"><img src="shots/r2_cover.jpg" width="260"></a><br><code>r2_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_lyrics.jpg"><img src="shots/r2_lyrics.jpg" width="260"></a><br><code>r2_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/r2_lyrics_quiet.jpg"><img src="shots/r2_lyrics_quiet.jpg" width="260"></a><br><code>r2_lyrics_quiet.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_queue.jpg"><img src="shots/r2_queue.jpg" width="260"></a><br><code>r2_queue.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_song_info.jpg"><img src="shots/r2_song_info.jpg" width="260"></a><br><code>r2_song_info.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t1_cover.jpg"><img src="shots/t1_cover.jpg" width="260"></a><br><code>t1_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t1_lyrics.jpg"><img src="shots/t1_lyrics.jpg" width="260"></a><br><code>t1_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t2_cover.jpg"><img src="shots/t2_cover.jpg" width="260"></a><br><code>t2_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t2_lyrics.jpg"><img src="shots/t2_lyrics.jpg" width="260"></a><br><code>t2_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
