# Self test next-3.21.0 · SM-X826N · Android 17

**0 fail · 3 warn · 55 pass · 0 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 3, 통과 55. 치명적인 문제는 없고, 경고 3건 모두 환경이나 조건에 따른 것으로 보입니다.

**재생: 앱 내 플레이어 (WARN)**
- 웹 플레이어(open.spotify) 페이지의 최장 멈춤이 771 ms로 기록됐습니다. 1초 넘는 멈춤은 0회입니다.
- 이 771 ms는 앱 시작 직후(-939s)에 한 번 나왔고, 이후 간격은 약 250 ms로 안정적입니다.
- 시작 시 메인 스레드에서 `SpotifyWebDevice$KeepAliveWebView.<init>`이 약 177 ms를 쓴 것과 관련 있어 보입니다.
- 플레이어 열기 중 1.2초 프레임 정지는 INFO 항목이지만 확인할 가치가 있습니다. 원인은 메인 스레드의 `MediaDrm.isCryptoSchemeSupported`입니다. WebView DRM 확인이 UI 스레드에서 도는지 살펴보세요.
- 같은 계정에 다른 Siren 플레이어 3대가 있습니다(Speaker/506b 재생 중, Computer 2대). 현재 출력도 PC 원격이라 상태 경합이 있을 수 있습니다.
- 확인할 것: WebView 생성을 늦추거나 메인 스레드 밖으로 옮길 수 있는지, 다른 기기 없이 단독으로 재현되는지.

**Spotify Canvas (WARN)**
- 응답은 정상이지만 현재 곡(TiDE - Window)에는 클립이 없습니다.
- 클립 플레이어 오류는 0회이고, 기록상 43곡은 클립이 있고 39곡은 없습니다.
- 곡 자체에 Canvas가 없는 경우일 가능성이 높습니다.
- 확인할 것: Canvas가 있는 것으로 알려진 곡으로 다시 실행해 보세요.

**가사 영상 인식 (WARN)**
- 최근 인식이 "충전 대기" 상태로 미뤄졌습니다(0/5).
- 모델 파일, 검색, 캡션, OCR 테스트는 모두 통과했으니 기능 고장이 아니라 충전 조건 때문으로 보입니다.
- 확인할 것: 충전 중에 다시 돌려 보고, 충전 조건이 의도한 정책인지 확인하세요.

보고서가 Apple 항목 중간에서 잘려 이후 내용은 확인하지 못했습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 771 ms, stalls 0, other Siren players: Speaker/506b (playing), Computer/ecf1, Computer/7c54 |  |
| WARN | spotify | canvas | answered, no clip | 100 |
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
