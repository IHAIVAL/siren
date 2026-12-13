# Self test next-2.8.2 · SM-F956N · Android 17

**1 fail · 4 warn · 53 pass · 0 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 58개 항목 중 FAIL 1, WARN 4, PASS 53, 건너뜀 0입니다. 레이아웃과 폴드 전환은 모두 정상이고, 문제는 YouTube Music 스트림과 대체 재생 쪽에 몰려 있습니다.

**FAIL: YouTube Music 스트림 (재생 중인 xP6iYISIocw)**
- 비로그인 클라이언트 모두 첫 1 MB 이후 HTTP 403을 받아 곡이 약 1분에서 끊길 상황입니다. ANDROID_VR 1.43.32는 아예 LOGIN_REQUIRED(봇 확인)를 받았습니다.
- 대조용 dQw4w9WgXcQ에서는 1.43.32와 IOS가 1 MB 이후도 받아졌습니다. 따라서 영상별 봇 검사 또는 PO 토큰 요구로 보입니다. ANDROID_VR 1.65.10은 두 영상 모두 1 MB 이후 403입니다.
- 로그인 경로(InnerTubeX WEB_REMIX)는 같은 영상에서 Opus 스트림을 받았고, "끊긴 스트림 없음"으로 나옵니다. 실제 재생은 이 경로로 된 것으로 보입니다.
- 확인할 것:
  - 비로그인 클라이언트가 403일 때 로그인 경로로 확실히 넘어가는지
  - ANDROID_VR 1.65.10을 후보에서 빼거나 뒤로 미룰지
  - PO 토큰이 0개 발급된 것이 의도인지

**WARN: 대체 재생(fallback) 관련 (스킵 추적, Canvas)**
- 스킵 추적: 다음 곡 버튼 3번이 모두 예상한 Spotify 곡 대신 YTM 대체곡(xP6iYISIocw, U0TXIXTzJEY)으로 넘어갔습니다.
  - 대체 재생 중이라 ID 비교가 어긋난 오탐일 가능성이 큽니다. 비교할 때 Spotify ID와 대체곡 매핑을 고려하는지 확인하세요.
  - 다만 1·3번째는 예상 곡(3qzk…)과 플레이어의 다음 곡(5viP…) 자체도 달랐습니다. 큐 동기화도 함께 보세요.
- Canvas "응답은 왔으나 클립 없음": 현재 곡이 YTM 대체곡이라 대응하는 Spotify 곡이 없어 건너뛴 것입니다. 정상 동작으로 보이며, 판정 기준을 조정할지만 검토하면 됩니다.

**WARN: 앱 내 플레이어 멈춤**
- open.spotify 웹 페이지 하트비트가 한 번 1136 ms 멈췄습니다. 최근 하트비트 간격은 모두 약 250 ms로 정상입니다.
- -199 s, -107 s의 `yieldToOther` 일시정지나 WebView 백그라운드 전환 시점과 겹치는지 확인하세요.

**WARN: 가사 영상 읽기 (최근 5건 중 0건 성공)**
- 4건은 "충전 중에만" 설정 때문에 요청 자체를 하지 않았습니다.
- 1건(Theme of Stone Ocean)은 검색 결과가 0건이었습니다. 연주곡이라 자막 영상이 없는 것이 자연스럽습니다.
- 모델과 OCR 테스트는 통과했으므로 기능 이상으로 보이지 않습니다.

참고(INFO): 12:30 시작 때 홈 행 표시가 42.5 s 걸린 기록이 있으니 별도로 확인해 볼 만합니다. 리포트는 잘리지 않았습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1136 ms, stalls 1, other Siren players: none |  |
| WARN | spotify | canvas | answered, no clip | 93 |
| WARN | player | skip trace | 3 of 3 presses brought another song |  |
| FAIL | youtube music | stream: video xP6iYISIocw (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 830 |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 5 found) |  |

## 스크린샷 (23)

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
<td align="center" valign="top"><a href="shots/t5_cover.jpg"><img src="shots/t5_cover.jpg" width="260"></a><br><code>t5_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t5_lyrics.jpg"><img src="shots/t5_lyrics.jpg" width="260"></a><br><code>t5_lyrics.jpg</code></td>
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
