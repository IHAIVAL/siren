# Self test next-2.11.0 · SM-G986N · Android 13

**1 fail · 4 warn · 39 pass · 2 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과:** 1 fail · 4 warn · 39 pass · 2 skip. 핵심 문제는 지금 재생 중인 YouTube Music 곡의 스트림이 1MB 이후 끊기는 것입니다.

**YouTube Music 스트림 (FAIL)**
- 재생 중인 영상 lpa-OXAukNg는 ANDROID_VR 1.65.10과 IOS 클라이언트 모두 첫 범위는 받지만, 1MB 이후 요청에 HTTP 403이 돌아옵니다. ANDROID_VR 1.43.32는 LOGIN_REQUIRED(봇 확인)로 아예 막혔습니다.
- 반면 실제 재생은 로그인된 InnerTubeX WEB_REMIX__nopo(itag 251) 주소로 이뤄졌고, 이 경로에서는 1MB 이후 범위도 정상으로 왔습니다. 따라서 이 FAIL은 테스트가 쓰는 비로그인 클라이언트 경로의 문제일 가능성이 큽니다.
- 다음 확인할 것:
  - InnerTubeX 주소로 재생한 곡이 실제로 1분 이후에도 이어지는지 확인하세요.
  - 대체 클라이언트의 PO token 처리를 점검하세요. 현재 발급 0입니다.
  - 대조 영상 dQw4w9WgXcQ에서도 ANDROID_VR 1.65.10이 1MB 이후 403을 받았습니다. 해당 클라이언트 버전이 서버에서 차단되기 시작했을 수 있습니다.

**Spotify 인앱 플레이어 / 캔버스 (WARN)**
- 숨은 웹 플레이어 페이지가 최대 185초 멈췄고, 1초 넘는 정지가 6회 있었습니다. 최근 하트비트 간격은 약 250ms로 정상이라, 과거 백그라운드 구간에서 생긴 정지로 보입니다.
- 같은 계정에서 Computer/0dc7, ad14가 함께 재생 상태를 주고받고 있고, `yieldToOther`에 의한 pause도 찍혀 있습니다. 기기 간 재생 경쟁이 영향을 줬는지 확인하세요.
- 캔버스 "answered, no clip"은 현재 곡이 YTM 곡이라 대응하는 Spotify 곡이 없어서 생긴 것으로, 정상 동작에 가깝습니다.

**가사 (WARN)**
- 현재 곡(커버곡)에 쓸 가사가 없습니다. QQ Music 후보 8개 중 최선은 다른 아티스트의 225초 버전이고 동기화 정보도 없습니다.
- 커버곡 제목을 원곡(Vaundy - 怪獣の花唄)으로 매칭하는 로직을 검토하세요.

**가사 영상 읽기 모델 (WARN)**
- OCR 모델 3개가 아직 다운로드되지 않았습니다. "충전 중에만" 설정 때문에 첫 읽기가 실행되지 않은 것이라 의도된 동작입니다.
- 모델 주소 응답은 HTTP 206으로 정상이니, 충전 중에 다시 테스트하면 됩니다.

**참고 (INFO)**
- 이번 시작에서 첫 프레임까지 9.9초가 걸렸고, 과거에는 40초와 69초 기록도 있었습니다. 콜드 스타트 지연을 따로 살펴볼 만합니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 185338 ms, stalls 6, other Siren players: Computer/0dc7, Computer/ad14 |  |
| WARN | spotify | canvas | answered, no clip | 106 |
| FAIL | youtube music | stream: video lpa-OXAukNg (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 882 |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1048 |

## 스크린샷 (14)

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
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
