# Self test next-2.11.0 · SM-F956N · Android 17

**1 fail · 4 warn · 53 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 1 FAIL · 4 WARN · 53 PASS · 1 SKIP. 크래시와 ANR은 없고 레이아웃·폴드 전환은 모두 통과했습니다.

**YouTube Music 스트림 (FAIL)**
- lpa-OXAukNg에서 익명 클라이언트가 모두 1MB 이후 403을 받았고, ANDROID_VR 1.43.32는 LOGIN_REQUIRED(봇 확인)로 거부됐습니다.
- 실제 재생은 로그인된 InnerTubeX WEB_REMIX__nopo(itag 251)로 되고 있었고, 1MB 이후 구간도 정상으로 받았습니다. "재생 중 끊긴 스트림 없음"과도 일치하므로 지금 당장 사용자 영향은 없을 가능성이 큽니다.
- 다만 익명 폴백은 사실상 죽어 있습니다. ANDROID_VR 1.65.10은 dQw4w9WgXcQ에서도 1MB 이후 403입니다.
- 확인할 것:
  - 테스트 프로브에 InnerTubeX 경로를 포함할지 정하기
  - ANDROID_VR 1.65.10에 PO 토큰이 필요한지 확인하기 (현재 minted 0)
  - 로그아웃 상태 폴백 순서 점검하기

**Spotify 인앱 플레이어 (WARN)**
- 최악 정지 1000ms는 임계값에 걸린 값이고, 1초 초과 정지는 0건, 하트비트 최대 간격은 476ms였습니다. 실제 끊김보다는 일시정지 구간이 측정된 것으로 보입니다.
- 실제 위험은 같은 계정의 Computer/0dc7, Computer/e9ef가 재생 중이라 Connect 응답이 기기 사이를 오간다는 점입니다. 재생 주도권 다툼이 있는지 확인하세요.
- 표에는 Siren link가 off로, 상세에는 on:true(2대 발견)로 나옵니다. 표시 불일치이니 확인이 필요합니다.

**Canvas (WARN)**
- 현재 곡이 YTM 곡이라 대응하는 Spotify 곡이 없어 clip도 없는 것으로, 예상된 동작입니다.
- 이 경우는 WARN 대신 INFO나 SKIP으로 분류하는 것을 검토하세요.

**가사 및 가사 영상 (WARN 2건)**
- 커버곡 제목이 "Kanade Ch. 音乃瀬奏 ‐ ReGLOSS - 「怪獣の花唄」 - 音乃瀬奏（cover）"처럼 지저분해 매칭에 실패한 것으로 보입니다. QQ 후보 8개 중 최선이 다른 가수 버전이었고 synced도 null이었습니다. 제목 정리와 원곡 폴백을 확인하세요.
- 가사 영상 검색어가 "노래 · Vaundy 怪獣の花唄 한글 자막"으로, 아티스트 앞에 "노래 ·" 접두어가 섞여 있습니다. 파싱 버그로 보입니다.
- Imagine Dragons 검색도 결과가 0건이므로, 검색 요청 자체가 실패하고 있는지 함께 점검하세요.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1000 ms, stalls 0, other Siren players: Computer/0dc7, Computer/e9ef (playing) |  |
| WARN | spotify | canvas | answered, no clip | 71 |
| FAIL | youtube music | stream: video lpa-OXAukNg (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 731 |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 2 found) |  |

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
