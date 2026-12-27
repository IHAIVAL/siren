# Self test next-26.1227.1 · SM-X826N · Android 17

**0 fail · 2 warn · 55 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 2, 통과 55, 건너뜀 1로 큰 문제는 없고 경고 두 건만 확인하면 됩니다.

**재생 · in-app player (WARN)**
- 페이지 하트비트의 최악 정지 시간이 487 ms였지만, 1초를 넘는 끊김은 0건입니다.
- 하트비트 간격은 평소 약 250 ms였는데, -72s부터 숨은 웹페이지에 youtube가 함께 올라오면서 283 ms, 405 ms로 늘었습니다.
- open.spotify와 youtube 두 WebView가 동시에 돌 때의 메인 스레드·렌더 부하가 원인일 가능성이 큽니다.
- 같은 시점(-72s)에 재생이 Speaker/506b로 넘어갔습니다. 같은 계정에 다른 Siren 플레이어 3대(Speaker/506b, Speaker/82db, Computer/c48b)가 있다는 사실도 경고 사유에 포함된 것으로 보입니다.
- 확인할 것:
  - youtube 숨은 페이지를 언제 만드는지, 재생 중에는 생성을 미룰 수 있는지 확인하세요.
  - 다른 기기에서 재생 중일 때 in-app 페이지 하트비트를 경고 판정에서 빼야 하는지 판단하세요.

**가사 영상 읽기 · recent readings (WARN)**
- 마지막 실행이 "충전 대기" 상태로 멈춰 있고, 5건 중 0건을 찾았습니다.
- 충전 중에만 도는 작업 조건 때문에 아직 실행되지 않은 것으로 보입니다. 모델 파일, 검색, 캡션, 프레임 읽기 테스트는 모두 통과했으므로 기능 자체의 결함은 아닐 가능성이 큽니다.
- 확인할 것:
  - 충전기를 연결한 상태에서 다시 측정해 보세요.
  - 충전 조건이 의도한 정책인지, 경고 대신 INFO로 표시하는 게 맞는지 검토하세요.

**참고:** YouTube Music 로그인 플레이어(InnerTubeX)는 아직 요청한 곡이 없어 건너뛰었습니다.

**리포트 잘림:** 리포트가 YouTube Music 검색 상세 부분에서 잘려, 그 뒤 세부 내용은 확인하지 못했습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 487 ms, stalls 0, other Siren players: Speaker/506b (playing), Speaker/82db, Computer/c48b |  |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |

## 스크린샷 (17)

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
<td align="center" valign="top"><a href="shots/r3_cover.jpg"><img src="shots/r3_cover.jpg" width="260"></a><br><code>r3_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/r3_lyrics.jpg"><img src="shots/r3_lyrics.jpg" width="260"></a><br><code>r3_lyrics.jpg</code></td>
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
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
