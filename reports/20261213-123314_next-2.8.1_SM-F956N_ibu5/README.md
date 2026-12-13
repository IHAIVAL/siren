# Self test next-2.8.1 · SM-F956N · Android 17

**0 fail · 5 warn · 48 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 5, 통과 48, 건너뜀 1입니다. 치명적인 문제는 없고, 보고서는 끝까지 온전히 들어왔습니다.

**재생 · 화면**
- **앱 내 플레이어 정지(1146 ms, 1회):** 숨은 Spotify 웹 페이지의 하트비트가 -84s에 1초 넘게 끊겼습니다. 큰 간격(926/1146/768 ms)은 모두 `google search` 페이지가 함께 떠 있을 때 생겼고, -83s 웹 로그인 시점과도 겹칩니다. 로그인과 곡 시작 중에 WebView 두 개가 메인 스레드를 다투는 것으로 보입니다. google search 페이지를 계속 붙잡아 둘 필요가 있는지, 로그인 직후 정지가 반복되는지 확인해 보세요.
- **분할 화면 커버의 미러 경계선:** SHORT_COVER(391x477) 레이아웃의 왼쪽 이음새 값이 across 11.8, texture 60.5로 hard line 판정을 받았습니다. 오른쪽은 0.4로 정상이라, 가운데 정렬된 작은 커버(x 97.8~293.3)의 왼쪽 미러 오프셋이나 블렌딩 계산이 어긋났을 가능성이 큽니다. `shots/t7_cover.jpg`와 함께 확인해 보세요.

**Spotify Canvas**
- **"answered, no clip":** 프로브 자체는 정상 응답했지만 클립이 없었습니다. 실제 재생 곡은 클립이 잘 나왔고(3곡 클립, 오류 0), 프로브 대상 곡에 Canvas가 없을 뿐인 것으로 보입니다. 프로브 곡을 Canvas가 확실히 있는 곡으로 바꾸는 것을 검토해 보세요.

**YouTube Music**
- **로그인 플레이어(InnerTubeX):** 로그아웃 상태라 128 kbps만 쓸 수 있고 PO 토큰도 시작되지 않았습니다. 의도한 상태라면 무시해도 되고, 아니라면 로그인과 토큰 초기화 흐름을 점검하세요.

**가사 영상 인식**
- **OCR 모델 미다운로드(3개 모두):** 첫 인식 때 받는 구조인데, 최근 인식이 "충전 대기" 설정 때문에 실행되지 않았습니다. CDN은 HTTP 206으로 정상 응답하므로 네트워크 문제는 아닙니다. 건너뛴 한국어 줄 인식 테스트도 같은 원인입니다. 충전 중에 한 번 인식시킨 뒤 다시 실행해 보세요.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1146 ms, stalls 1, other Siren players: none |  |
| WARN | spotify | canvas | answered, no clip | 127 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1192 |
| WARN | transitions | 7. split screen: player · cover | a hard line where the mirror meets the cover |  |

## 스크린샷 (23)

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
<td align="center" valign="top"><a href="shots/t3_cover.jpg"><img src="shots/t3_cover.jpg" width="260"></a><br><code>t3_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t3_lyrics.jpg"><img src="shots/t3_lyrics.jpg" width="260"></a><br><code>t3_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t4_cover.jpg"><img src="shots/t4_cover.jpg" width="260"></a><br><code>t4_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t4_lyrics.jpg"><img src="shots/t4_lyrics.jpg" width="260"></a><br><code>t4_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t5_cover.jpg"><img src="shots/t5_cover.jpg" width="260"></a><br><code>t5_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t5_lyrics.jpg"><img src="shots/t5_lyrics.jpg" width="260"></a><br><code>t5_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t6_cover.jpg"><img src="shots/t6_cover.jpg" width="260"></a><br><code>t6_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t6_lyrics.jpg"><img src="shots/t6_lyrics.jpg" width="260"></a><br><code>t6_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t7_cover.jpg"><img src="shots/t7_cover.jpg" width="260"></a><br><code>t7_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t7_lyrics.jpg"><img src="shots/t7_lyrics.jpg" width="260"></a><br><code>t7_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t8_cover.jpg"><img src="shots/t8_cover.jpg" width="260"></a><br><code>t8_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t8_lyrics.jpg"><img src="shots/t8_lyrics.jpg" width="260"></a><br><code>t8_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
