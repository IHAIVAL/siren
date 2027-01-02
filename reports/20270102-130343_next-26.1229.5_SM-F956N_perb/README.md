# Self test next-26.1229.5 · SM-F956N · Android 17

**0 fail · 1 warn · 66 pass · 0 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과: 실패 0 · 경고 1 · 통과 66 (26.1229.5, SM-F956N, release 빌드).**
리포트가 잘렸습니다. "8. whole screen: player · lyrics" 상세와 여러 항목의 뒷부분이 빠져 있습니다.

- **WARN · player / skip trace**: 다음 곡 넘기기 5번 중 1번이 다른 곡으로 갔습니다.
  - 5번째(slide)는 Spotify `5mFZipkX…`를 기대했지만 `ytm:7F5MKaJMxDc`가 나왔습니다. 이 곡은 마지막으로 재생된 YouTube Music 곡입니다.
  - 4번째와 5번째의 "기대 곡"과 "player next"가 똑같습니다. 4번째 넘기기 뒤에 대기열 상태가 갱신되지 않은 채 5번째가 실행된 것으로 보입니다. 5번째의 state는 63 ms로 유난히 짧습니다.
  - 통합 모드(spotify > ytm > local)에서 이전 YTM 세션이 끼어든 것인지, 단순히 상태가 늦게 반영된 것인지는 이 기록만으로 구분되지 않습니다.
  - 확인할 것: 연속 넘기기 사이에 기대 곡을 다시 계산하는지, 그리고 Spotify 대기열에 없는 곡이 나올 때 어떤 경로로 ytm 곡이 선택되는지.
  - 같은 항목의 4번째 넘기기(at once)는 화면 반영에 16668 ms가 걸렸습니다. 곡은 맞게 나왔지만 따로 볼 만합니다.

### 이전 빌드(26.1228.1)와 비교
- **YouTube Music 응답 시간: 914 ms → 1.8초**
  - 이전 실행은 sign-in은 받아들여졌지만 빈 페이지였습니다(home 0 shelves, 1~7 KB 응답). 이번에는 실제 내용이 왔습니다(home 384 KB, explore 905 KB 등). 받은 데이터 양이 크게 다르므로 느려진 것이 아닐 가능성이 큽니다.
  - 이전의 빈 응답은 당시 멤버십 상태 쪽이 더 유력한 원인입니다.
  - 네트워크도 달랐습니다(이전 모바일·종량제 → 이번 Wi-Fi).
  - 이 영역을 건드린 커밋은 보이지 않습니다.
  - 확인할 것: 응답 크기가 비슷한 조건에서 다시 시간을 재 보기.
- **apple motion 시간: 2.3초 → 4.6초**
  - 이전에는 재생 중인 곡이 YTM이었고 앨범 이름이 없어서 조회가 일찍 끝났습니다("no album").
  - 이번에는 Vaundy 앨범을 kr, us, jp 스토어 순서로 실제 조회했습니다. 같은 일을 한 비교가 아니므로 빌드 탓으로 볼 근거가 없습니다.
  - 관련 커밋은 없습니다(커밋은 대부분 UI 변경).
  - 확인할 것: 같은 곡으로 다시 측정하기.
- **시작 시간 610 s / 2213 s**: 화면 없이 먼저 켜졌던 시작으로 보입니다. 같은 날 0.39 s로 시작한 기록도 있어 회귀로 보지 않습니다.
- **사라진 "ordinary YouTube" 항목**: 90381a1이 이 항목을 테스트 빌드에서만 돌리도록 바꿨고, 이번 실행은 release 빌드이므로 예상된 결과입니다.
- **사라진 transitions 항목**: 순서와 이름만 바뀌었고 같은 검사는 모두 통과했습니다.
- 결론: 빌드 때문에 나빠졌다고 볼 항목은 없습니다.

## 이전 빌드와 비교 (26.1228.1 → 26.1229.5)

나빠진 것 2개

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| apple / apple motion: moving album cover on the public album page (no sign-in) | 오래 걸림 | 2.3초 | 4.6초 |  |
| youtube music / YouTube Music answers | 오래 걸림 | 914 ms | 1.8초 |  |

올랐지만 빌드 때문이라고 보기 어려운 숫자

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| device / speed | 첫 화면 | 1.2초 | 610.47초 | 너무 길어서 화면 없이 먼저 켜졌던 시작일 수 있음 |
| device / speed | 홈 목록 | 1.49초 | 611.11초 | 너무 길어서 화면 없이 먼저 켜졌던 시작일 수 있음 |
| device / speed | 홈 새 목록 | 6.94초 | 2213.99초 | 너무 길어서 화면 없이 먼저 켜졌던 시작일 수 있음 |

좋아진 것: youtube music / up-next: songs with their videos, youtube music / last stream that broke while playing, youtube music / YouTube Music answers, youtube music / search answer: rows as they came, lyrics / now playing: what was found

이번에 확인하지 못한 것: playback / Siren on the watch, youtube music / ordinary YouTube: official audio of 'BLOODY STREAM', youtube music / ordinary YouTube: official audio of 'Ditto', youtube music / ordinary YouTube: a lyric video, transitions / 1. portrait, transitions / 1. portrait: player · cover, transitions / 1. portrait: player · lyrics, transitions / 2. landscape, transitions / 2. landscape: player · cover, transitions / 2. landscape: player · lyrics

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | player | skip trace | 1 of 5 presses brought another song |  |

## 스크린샷 (22)

<table>
<tr>
<td align="center" valign="top"><a href="shots/r1_pages.jpg"><img src="shots/r1_pages.jpg" width="260"></a><br><code>r1_pages.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_cover.jpg"><img src="shots/r2_cover.jpg" width="260"></a><br><code>r2_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_lyrics.jpg"><img src="shots/r2_lyrics.jpg" width="260"></a><br><code>r2_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/r2_queue.jpg"><img src="shots/r2_queue.jpg" width="260"></a><br><code>r2_queue.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_song_info.jpg"><img src="shots/r2_song_info.jpg" width="260"></a><br><code>r2_song_info.jpg</code></td>
<td align="center" valign="top"><a href="shots/t1_cover.jpg"><img src="shots/t1_cover.jpg" width="260"></a><br><code>t1_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t1_lyrics.jpg"><img src="shots/t1_lyrics.jpg" width="260"></a><br><code>t1_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t2_cover.jpg"><img src="shots/t2_cover.jpg" width="260"></a><br><code>t2_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t2_lyrics.jpg"><img src="shots/t2_lyrics.jpg" width="260"></a><br><code>t2_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t3_cover.jpg"><img src="shots/t3_cover.jpg" width="260"></a><br><code>t3_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t3_lyrics.jpg"><img src="shots/t3_lyrics.jpg" width="260"></a><br><code>t3_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t4_cover.jpg"><img src="shots/t4_cover.jpg" width="260"></a><br><code>t4_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t4_lyrics.jpg"><img src="shots/t4_lyrics.jpg" width="260"></a><br><code>t4_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t5_cover.jpg"><img src="shots/t5_cover.jpg" width="260"></a><br><code>t5_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t5_lyrics.jpg"><img src="shots/t5_lyrics.jpg" width="260"></a><br><code>t5_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t6_cover.jpg"><img src="shots/t6_cover.jpg" width="260"></a><br><code>t6_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t6_lyrics.jpg"><img src="shots/t6_lyrics.jpg" width="260"></a><br><code>t6_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t7_cover.jpg"><img src="shots/t7_cover.jpg" width="260"></a><br><code>t7_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t7_lyrics.jpg"><img src="shots/t7_lyrics.jpg" width="260"></a><br><code>t7_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t8_cover.jpg"><img src="shots/t8_cover.jpg" width="260"></a><br><code>t8_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t8_lyrics.jpg"><img src="shots/t8_lyrics.jpg" width="260"></a><br><code>t8_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
