# Self test next-26.1227.1 · SM-G986N · Android 13

**1 fail · 4 warn · 49 pass · 0 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 54개 항목 중 FAIL 1, WARN 4, PASS 49입니다. 크래시와 ANR은 없었습니다.

**FAIL: 화면 전환 후 커버가 안 뜸**
- `transitions · 2. portrait: player · cover`에서 가로에서 세로로 돌아온 뒤 커버 대신 "open + song info" 상태가 남았습니다.
- 앞선 round에서 곡 정보 시트(sheet=1.0)를 연 상태가 회전 뒤에도 남았을 가능성이 큽니다. 같은 전환의 가사 단계와 split screen, whole screen의 커버 단계는 모두 PASS였습니다.
- 회전(구성 변경) 때 sheet 상태가 초기화되는지 확인해 주세요. 테스트가 이 단계 전에 시트를 닫는지도 함께 보세요.

**WARN: 인앱 Spotify 플레이어 멈춤**
- 페이지가 최대 517 ms 멈췄습니다. 1초 넘는 stall은 0건입니다.
- 최악 구간에서는 숨은 WebView 두 개(google search, open.spotify)가 함께 돌고 있었습니다.
- 같은 계정에 다른 Siren 플레이어 3개가 있고, 출력도 PC Siren의 리모트 상태였습니다.
- 숨은 google search 페이지가 왜 살아 있는지, 메인 스레드를 얼마나 점유하는지 확인해 주세요.

**WARN 3건: YouTube Music 로그아웃 상태**
- up-next에서 3곡 중 영상이 붙은 곡이 0곡입니다.
- InnerTubeX는 128 kbps만 쓸 수 있고, PO token이 시작되지 않았습니다.
- 'BLOODY STREAM Coda' 검색에서 곡 행이 0개였고, 앨범 안 곡은 GREY_OUT으로 재생이 불가했습니다.
- 셋 다 로그아웃이 주원인으로 보입니다. YTM에 로그인한 뒤 다시 실행해 보세요.
- 로그인 후에도 songs 필터가 0행이면 검색 응답 파서(WEB_REMIX)를 점검해야 합니다.

리포트가 잘려서 transitions 상세 이후 내용은 확인하지 못했습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 517 ms, stalls 0, other Siren players: Speaker/506b (playing), Speaker/82db, Computer/f193 |  |
| WARN | youtube music | up-next: songs with their videos | signed out: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 531 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| WARN | youtube music | search answer: rows as they came | signed out: 0 song rows of 'BLOODY STREAM Coda'; last search: top ARTIST, songs 3, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [] | 1137 |
| FAIL | transitions | 2. portrait: player · cover | the cover did not come up: open + song info |  |

## 스크린샷 (15)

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
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
