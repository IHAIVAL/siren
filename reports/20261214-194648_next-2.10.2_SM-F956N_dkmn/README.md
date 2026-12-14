# Self test next-2.10.2 · SM-F956N · Android 17

**0 fail · 3 warn · 52 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과: 실패 0, 경고 3, 통과 52, 건너뜀 1 (SM-F956N, Android 17, 2.10.2). 큰 문제는 없습니다.**

**지금 재생 중인 곡 관련 (Kenshi Yonezu - 春が灯り)**
- **lyrics · now playing (WARN)**: 이 곡의 가사를 표시하지 못했습니다. 그런데 providers 항목에서는 NetEase와 Genius가 후보를 하나씩 찾았고, 최선 후보는 NetEase였지만 `synced null`이었습니다.
  - 가능성: 후보는 찾았지만 싱크 가사가 비어 있어 버려졌거나, 일반 텍스트 가사로 넘어가는 처리가 동작하지 않았을 수 있습니다.
  - 확인할 것: 싱크 없는 가사의 처리 경로, 그리고 이 곡에 Apple TTML(lrc.red 등)을 실제로 조회했는지.
- **spotify · canvas (WARN)**: Spotify가 정상적으로 응답했지만 이 곡에는 Canvas 클립이 없었습니다(`ok none`). Apple 쪽에서도 같은 아티스트·제목의 앨범을 찾지 못해 움직이는 커버가 없었습니다.
  - 가능성: 앱 오류가 아니라 이 곡에 원래 클립이 없을 가능성이 큽니다.
  - 확인할 것: Canvas가 있는 다른 곡으로 다시 실행해서 재생이 되는지.

**가사 영상 인식**
- **lyric video reading · recent readings (WARN)**: 최근 두 번은 "충전 중에만 실행" 설정(Settings > Lyrics) 때문에 대기했고, 최근 5건 모두 결과가 없었습니다.
  - 모델, 플레이어 API, OCR 테스트는 모두 통과했으므로 기능 자체는 정상으로 보입니다.
  - 그 전의 3건은 "한글 자막" 검색에서 결과가 0건이었습니다. 니치한 곡이라 영상이 없을 수 있지만 검색어 구성도 한번 확인해 보세요.
  - 확인할 것: 충전 중에 다시 테스트하거나 설정을 끈 상태에서 재확인.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | spotify | canvas | answered, no clip | 142 |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |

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
