# Self test next-2.10.4 · SM-G986N · Android 13

**1 fail · 4 warn · 39 pass · 2 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 94초 동안 실행해 1 FAIL, 4 WARN, 39 PASS, 2 SKIP이 나왔습니다. 핵심 문제는 YouTube Music 스트림 하나가 1분쯤에서 끊기는 것입니다.

**YouTube Music 스트림 (FAIL)**
- 지금 재생 중인 영상 ci2lGX16f7Y는 ANDROID_VR 1.65.10과 IOS 20.10.4 모두 첫 1MB 이후 요청에서 HTTP 403을 받습니다. ANDROID_VR 1.43.32는 LOGIN_REQUIRED(봇 확인)로 거절됩니다. 그래서 곡이 약 1분 뒤에 멈춥니다.
- 대조 영상 dQw4w9WgXcQ는 1.43.32와 IOS에서 1MB 이후도 정상입니다. 따라서 영상별 또는 세션별 제한으로 보입니다. 1.65.10은 두 영상 모두 403이므로 이 클라이언트는 이미 막힌 것으로 보입니다.
- 로그인된 InnerTubeX(WEB_REMIX) 경로는 다른 곡에서 잘 동작했습니다. 반면 PO 토큰 발급은 0건입니다.
- 확인할 것:
  - 이 영상을 InnerTubeX 경로로 받으면 정상인지
  - 익명 클라이언트에 PO 토큰이 필요한지
  - 1.65.10을 대체 목록에서 빼야 하는지

**Spotify 인앱 플레이어 (WARN)**
- 숨겨진 open.spotify 웹페이지의 heartbeat가 약 -65초부터 -24초 사이에 1초씩 멈췄습니다(5회, 최대 1031ms).
- 같은 계정에 Computer/6422(재생 중)와 b732가 함께 붙어 있습니다. 이 폰은 TABLET Siren의 리모컨 모드라서, 재생 기기 경쟁이나 백그라운드 WebView 스로틀링이 원인일 가능성이 큽니다.
- 확인할 것: 멈춘 구간에 다른 기기로 재생이 넘어갔는지, 그리고 WebView가 백그라운드에서 타이머를 제한하는지

**Spotify Canvas (WARN)**
- 현재 곡이 YTM 곡이고 대응하는 Spotify 곡이 없어서 클립이 없습니다. 정상 동작으로 보이며 조치가 필요하지 않습니다.

**가사 (WARN)**
- 가사 제공자 검사에서는 LRCLIB의 싱크 가사(223초)를 찾았지만, 재생 중 상태는 아직 "still looking"입니다.
- 확인할 것: 검색 결과가 재생 상태로 넘어가지 않는 원인. 중복된 "- replica -"가 들어간 제목 파싱으로 매칭 키가 어긋났는지, 타임아웃이 있었는지

**가사 영상 읽기 모델 (WARN, 관련 SKIP 포함)**
- OCR 모델 3개가 아직 다운로드되지 않았습니다. "충전 중에만" 설정 때문에 최근 읽기 4건이 모두 대기했으므로 예상된 상태입니다.
- 다운로드 주소는 응답했습니다(HTTP 206). 충전 중에 한 번 실행해서 받아지는지만 확인하면 됩니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1031 ms, stalls 5, other Siren players: Computer/6422 (playing), Computer/b732 |  |
| WARN | spotify | canvas | answered, no clip | 102 |
| FAIL | youtube music | stream: video ci2lGX16f7Y (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 702 |
| WARN | lyrics | now playing: what was found | still looking |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1021 |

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
