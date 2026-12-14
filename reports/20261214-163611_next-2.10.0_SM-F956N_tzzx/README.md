# Self test next-2.10.0 · SM-F956N · Android 17

**1 fail · 9 warn · 47 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과:** FAIL 1, WARN 9, PASS 47, SKIP 1. 크래시와 ANR은 없고, 실제 문제는 YouTube Music 스트림과 커버 미러 경계 두 가지입니다.

**YouTube Music 스트림 (FAIL)**
- 재생 중인 `YsyMgK-Y_kw`를 시험한 클라이언트가 모두 첫 1MB 이후 HTTP 403을 받았습니다. ANDROID_VR 1.65.10과 IOS 20.10.4가 해당하고, ANDROID_VR 1.43.32는 아예 LOGIN_REQUIRED(봇 확인)로 막혔습니다.
- 다만 실제 재생은 InnerTubeX(WEB_REMIX, 로그인)로 받았고, 1MB 이후 구간도 정상으로 왔습니다. 따라서 당장 끊기는 문제라기보다 대체(fallback) 클라이언트가 이 곡에서 모두 막힌 상태로 보입니다.
- ANDROID_VR 1.65.10은 `dQw4w9WgXcQ`에서도 1MB 이후 403이 나왔습니다. 이 버전은 전반적으로 막힌 것으로 보입니다.
- 확인할 것: PO 토큰 발급 수가 0인 점, 대체 클라이언트의 순서와 버전 갱신, 그리고 자가 진단이 InnerTubeX 경로도 함께 검사하도록 할지 여부입니다.

**커버와 미러 경계의 경계선 (WARN 6건: round 1, transitions 2·3·4·5·8)**
- 모두 커버 **위쪽** 이음새에서만 걸렸습니다. 수치는 across 약 22~24, around 약 1이며, 아래·왼쪽 이음새는 정상입니다.
- 커버가 창 맨 위에서 떨어져 있는 PHONE과 FOLD_SPLIT 레이아웃에서만 발생합니다. 커버가 창 위 경계에 붙는 PHONE_SIDE와 SHORT_COVER는 통과했습니다.
- 확인할 것: 위쪽 미러의 블렌딩/페이드 처리, 그리고 FOLD_SPLIT에서 `melt 0.0`인 점입니다.

**Spotify 인앱 플레이어 (WARN)**
- 웹 페이지 하트비트가 1274ms 동안 한 번 멈췄습니다. 최근 하트비트 간격은 약 250ms로 정상입니다.
- 같은 계정에 `Computer/3171` 플레이어가 있고, `yieldToOther`에 의한 `pause()`가 반복됩니다.
- 확인할 것: 멈춤이 숨겨진 WebView의 스로틀링 때문인지, 다른 기기와 재생 제어를 주고받다 생긴 것인지입니다.

**Canvas (WARN)**
- 응답은 정상이지만 현재 곡에는 클립이 없습니다. 최근 기록도 클립 있음 6건, 없음 6건으로 나뉘고, Apple 움직이는 커버가 대신 쓰이고 있습니다.
- 곡 자체에 Canvas가 없는 것으로 보여 우선순위는 낮습니다.

**가사 (WARN)**
- Apple Music 싱크 가사 50줄은 정상이지만 한국어 번역 줄이 0개입니다.
- 가사가 저장된 사본에서 왔으므로, 가사 출처 시트에서 "다시 찾기"를 누른 뒤 다시 실행해 보세요.
- 가사 영상 읽기는 모바일 데이터라 Wi-Fi를 기다리는 중입니다.

리포트는 잘리지 않고 끝까지 있습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | player | round · player · cover | a hard line where the mirror meets the cover |  |
| WARN | playback | in-app player | page worst stand-still 1274 ms, stalls 1, other Siren players: Computer/3171 |  |
| WARN | spotify | canvas | answered, no clip | 122 |
| FAIL | youtube music | stream: video YsyMgK-Y_kw (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 1323 |
| WARN | lyrics | now playing: what was found | Apple Music (lrc.red): 50 lines synced, 0 translated (foreign lyrics without Korean lines) |  |
| WARN | transitions | 2. portrait: player · cover | a hard line where the mirror meets the cover |  |
| WARN | transitions | 3. unfolded: split · cover | a hard line where the mirror meets the cover |  |
| WARN | transitions | 4. landscape: split · cover | a hard line where the mirror meets the cover |  |
| WARN | transitions | 5. portrait: split · cover | a hard line where the mirror meets the cover |  |
| WARN | transitions | 8. whole screen: player · cover | a hard line where the mirror meets the cover |  |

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
