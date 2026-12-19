# Self test next-2.8.7 · SM-F971N · Android 17

**2 fail · 3 warn · 41 pass · 7 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 2 FAIL · 3 WARN · 41 PASS · 7 SKIP이며, 크래시와 ANR은 없고 폴더블 레이아웃과 전환 테스트는 모두 통과했습니다. 리포트는 잘리지 않고 끝까지 있습니다.

**Spotify (FAIL 1 + WARN 1)**
- FAIL `sign-in and request limit`: Client ID가 설정되지 않아 로그인되지 않은 상태입니다. 그래서 /me, /me/player, queue 검사가 모두 SKIP되었습니다. 이 기기의 설정에 Client ID가 들어 있는지, 빌드에 값이 주입되는지 확인하세요.
- WARN `canvas`: 요청에는 응답했지만 클립이 없었고, 기록도 0건이며 web 로그인도 false입니다. Spotify 미로그인과 같은 원인일 가능성이 큽니다. 로그인 후 재검사하고, 그래도 비어 있으면 곡 매칭 쪽을 보세요.

**YouTube Music 스트림 (FAIL 1 + WARN 1)**
- FAIL `stream: oZpYEEcvu5I`: 비로그인 클라이언트로는 첫 1MB까지만 받을 수 있습니다.
  - ANDROID_VR 1.65.10과 IOS 20.10.4는 1MB 이후 HTTP 403을 받았고, ANDROID_VR 1.43.32는 LOGIN_REQUIRED(봇 확인)로 거부되었습니다.
  - 그대로 두면 이 경로로 재생할 때 약 1분 후 곡이 끊깁니다.
- 실제 재생은 로그인된 InnerTubeX(WEB_REMIX)에서 정상 동작했습니다. 따라서 영향은 비로그인 폴백 경로에 한정됩니다.
- 참고로 dQw4w9WgXcQ에서도 ANDROID_VR 1.65.10은 1MB 이후 403이었습니다. 이 클라이언트 버전은 전반적으로 막힌 것으로 보입니다.
- 다음으로 확인할 것:
  - PO 토큰 처리 상태(minted 0)
  - 폴백 클라이언트 우선순위에서 1.65.10을 빼거나 교체하는 방안
  - 1.43.32의 봇 확인 빈도
- WARN `what the playing song is`: 재생 곡이 공식 뮤직비디오(OMV)입니다. 인트로나 아웃트로 때문에 음원과 길이가 다를 수 있습니다. 실제로 가사는 217초 녹음 기준이고 곡은 220초입니다. 가사 싱크 오프셋과 음원(ATV) 대체 매칭 여부를 확인하세요.

**가사 영상 읽기 (WARN 1)**
- WARN `models`: OCR 모델 3개가 아직 다운로드되지 않았습니다. 최근 읽기가 "충전 대기" 설정에 걸려 실행되지 않았기 때문이고, CDN 응답(HTTP 206)은 정상이라 예상된 상태로 보입니다. 충전 중에 한 번 실행해서 다운로드와 한국어 인식(SKIP된 항목)을 확인하세요.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| FAIL | spotify | sign-in and request limit | no Client ID |  |
| WARN | spotify | canvas | answered, no clip | 104 |
| FAIL | youtube music | stream: video oZpYEEcvu5I (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 674 |
| WARN | youtube music | what the playing song is | official music video |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1121 |

## 스크린샷 (20)

<table>
<tr>
<td align="center" valign="top"><a href="shots/r1_pages.jpg"><img src="shots/r1_pages.jpg" width="260"></a><br><code>r1_pages.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_cover.jpg"><img src="shots/r2_cover.jpg" width="260"></a><br><code>r2_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_lyrics.jpg"><img src="shots/r2_lyrics.jpg" width="260"></a><br><code>r2_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/r2_queue.jpg"><img src="shots/r2_queue.jpg" width="260"></a><br><code>r2_queue.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_song_info.jpg"><img src="shots/r2_song_info.jpg" width="260"></a><br><code>r2_song_info.jpg</code></td>
<td align="center" valign="top"><a href="shots/r3_cover.jpg"><img src="shots/r3_cover.jpg" width="260"></a><br><code>r3_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/r3_lyrics.jpg"><img src="shots/r3_lyrics.jpg" width="260"></a><br><code>r3_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t1_cover.jpg"><img src="shots/t1_cover.jpg" width="260"></a><br><code>t1_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t1_lyrics.jpg"><img src="shots/t1_lyrics.jpg" width="260"></a><br><code>t1_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t2_cover.jpg"><img src="shots/t2_cover.jpg" width="260"></a><br><code>t2_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t2_lyrics.jpg"><img src="shots/t2_lyrics.jpg" width="260"></a><br><code>t2_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t3_cover.jpg"><img src="shots/t3_cover.jpg" width="260"></a><br><code>t3_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t3_lyrics.jpg"><img src="shots/t3_lyrics.jpg" width="260"></a><br><code>t3_lyrics.jpg</code></td>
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
