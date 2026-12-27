# Self test next-3.21.0 · SM-F956N · Android 17

**0 fail · 3 warn · 64 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 3, 통과 64, 건너뜀 1이며 심각한 문제는 없습니다. (리포트가 잘려서 transitions 6번 이후 상세 내용은 확인하지 못했습니다.)

**재생 · 앱 내 Spotify 플레이어 (WARN)**
- 숨김 open.spotify 웹 페이지에서 1076 ms 정지가 1회 있었습니다(약 482초 전).
- 같은 시점에 재생이 이 폰과 Speaker/506b 사이를 오갔고 pause() 명령도 있었습니다. Connect 기기 전환 중 WebView가 잠시 멈췄을 가능성이 큽니다.
- 같은 계정에 Speaker 1대와 Computer 2대가 있고, Siren link에서도 다른 Siren(PHONE, PC)이 재생 중입니다.
- 1회성이라 급하지는 않습니다. 기기 전환 직후 heartbeat 간격이 반복해서 길어지는지 확인해 보세요.
- 백그라운드 WebView가 스로틀링되는지도 함께 보면 좋습니다.

**Spotify Canvas (WARN)**
- 지금 곡(TiDE - Window)에는 Canvas 클립이 없다는 응답이 정상적으로 왔습니다. 기록상으로도 클립 없는 곡이 대부분(1095곡 vs 402곡)이라 곡 자체의 특성으로 보입니다.
- 다만 "canvas now"에는 1080x1920 클립이 남아 있고, Apple motion 항목에는 "Canvas said clip"이라고 되어 있습니다.
- 이전 곡의 클립이 화면에 남아 있는 건 아닌지 상태 갱신을 확인해 보세요.

**가사 영상 읽기 (WARN)**
- 최근 2곡은 "충전 중에만" 설정(설정 > 가사) 때문에 대기 상태입니다. 버그가 아니라 설정에 따른 동작입니다.
- 08:24~08:25의 3곡은 YouTube 검색이 아무 응답도 주지 않았습니다.
- 이번 테스트의 알려진 곡 검색은 통과했으므로 당시의 일시적 네트워크 문제나 차단이었는지 확인해 보세요.

**참고 (SKIP)**
- 로그인 플레이어(InnerTubeX)는 아직 요청한 곡이 없어 건너뛰었습니다. YouTube Music 곡을 하나 재생한 뒤 다시 실행하면 확인됩니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1076 ms, stalls 1, other Siren players: Speaker/506b (playing), Computer/ecf1, Computer/5be5 |  |
| WARN | spotify | canvas | answered, no clip | 94 |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |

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
