# Self test next-2.10.4 · SM-F956N · Android 17

**1 fail · 2 warn · 53 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과:** Siren Next 2.10.4, SM-F956N(Android 17)에서 1 FAIL · 2 WARN · 53 PASS · 1 SKIP입니다. 레이아웃, 폴드 전환, 가사, Spotify API는 모두 정상입니다.

**FAIL: YouTube Music 스트림 (ci2lGX16f7Y, 재생 중인 곡)**
- 무엇이 문제인가: 비로그인 클라이언트로는 첫 1MB만 받을 수 있습니다.
  - ANDROID_VR 1.65.10과 IOS 20.10.4는 1MB 이후 요청에서 HTTP 403을 받습니다.
  - ANDROID_VR 1.43.32는 LOGIN_REQUIRED(봇 확인)로 아예 거절됩니다.
  - 이 경로로 재생하면 곡이 약 1분 뒤 멈춥니다.
- 같은 테스트에서 dQw4w9WgXcQ는 1.43.32와 IOS로 1MB 이후 구간도 받아집니다. 따라서 곡별 제한(봇 확인 대상)에 IOS도 막힌 경우로 보입니다.
- 실제 재생은 로그인된 InnerTubeX WEB_REMIX__nopo(itag 141)로 1MB 이후까지 정상 수신됐습니다. 지금 당장 사용자 영향은 적을 수 있습니다.
- 확인할 것:
  - 로그인 경로가 실패할 때의 폴백 순서
  - PO 토큰 발급이 0회인 점
  - 1.43.32 클라이언트 교체 여부

**WARN: 앱 내 플레이어 (Spotify 웹 페이지)**
- 페이지 정지가 최대 1650ms, 1초 넘는 정지가 7회 있었습니다. 최근 하트비트 간격은 약 250ms로 정상입니다.
- 같은 계정에서 Computer/1f1d와 Computer/6422가 번갈아 재생 응답을 보냈습니다. 일부 응답은 명령보다 오래된 것으로 무시됐습니다.
- 확인할 것:
  - 정지가 발생한 시점이 다른 기기의 재생 전환 시점과 겹치는지
  - WebView가 백그라운드에서 스로틀링되는지

**WARN: Spotify Canvas**
- 응답은 왔지만 현재 곡에 클립이 없습니다. 지금 곡이 YTM 곡이라 매칭되는 Spotify 곡이 없어서 건너뛴 것으로 보여 기능 오류일 가능성은 낮습니다.
- Spotify 곡을 재생한 상태에서 다시 확인해 보세요.

**참고 (SKIP)**
- YouTube Music이 재생 중인 곡 정보를 주지 않아 해당 항목은 건너뛰었습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1650 ms, stalls 7, other Siren players: Computer/1f1d, Computer/6422 (playing) |  |
| WARN | spotify | canvas | answered, no clip | 90 |
| FAIL | youtube music | stream: video ci2lGX16f7Y (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 911 |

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
