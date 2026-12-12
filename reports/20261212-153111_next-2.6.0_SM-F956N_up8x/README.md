# Self test next-2.6.0 · SM-F956N · Android 17

**0 fail · 5 warn · 44 pass · 4 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 5, 통과 44, 건너뜀 4입니다. 크래시·ANR은 없고, 레이아웃과 폴드 전환은 모두 정상입니다.

**재생·Connect 관련**
- **in-app player (WARN):** 웹 플레이어 heartbeat가 1000ms 넘게 멈춘 경우가 3번 있었습니다(최대 1086ms). 모두 -120~-90초 구간에 몰려 있고, 이때 Spotify Connect가 Computer/3e49 ↔ 이 폰으로 전송을 주고받았습니다. 숨겨진 WebView의 타이머가 1초 단위로 스로틀링된 것으로 보입니다. 전송 중 페이지가 백그라운드로 취급되는지, 같은 계정의 다른 Siren 플레이어(Computer/8cfe, 3e49)와 경합하는지 확인해 보세요.
- **skip trace (WARN):** ⏭를 눌렀을 때 예상 곡(1pCc…)이 아니라 4XOb…가 재생됐습니다. ⏮ 결과는 판정할 수 없었고, 상태 반영에 약 2초가 걸렸습니다. Connect 전송 뒤 앱이 가진 다음 곡 예측과 실제 Spotify 큐가 어긋났을 가능성이 큽니다. 전송 후 큐를 다시 동기화하는 시점을 점검하세요.

**Canvas**
- **canvas (WARN):** 요청에는 응답했지만 현재 곡에 클립이 없었습니다. 기록상 26곡은 클립이 있고 6곡은 없으며, 재생기 오류는 0건입니다. 해당 곡에 원래 Canvas가 없는 경우일 가능성이 높으니 Spotify 앱에서 직접 확인해 보세요. 띠(band)가 생긴 클립 1건(0kdq…)도 함께 살펴볼 만합니다.

**가사·번역**
- **now playing (WARN):** SZA - SOS 가사는 Apple Music(lrc.red)에서 42줄을 단어 단위 싱크로 가져왔지만, 한국어 번역 줄이 0개입니다.
- **lyric video reading (WARN):** 한글 자막 영상을 찾지 못했습니다(검색 결과 0건). 그래서 OCR 번역 경로도 동작하지 않았습니다. OCR 모델과 YouTube 접근 테스트는 모두 통과했으므로 검색 단계의 문제입니다. 다음 두 가지를 확인해 보세요.
  - 검색어 "SZA SOS 한글 자막"이 두 번 반복된 것이 중복 버그인지
  - 다른 검색어나 다른 번역 출처로 대체할 수 있는지

이전 실행(13:26)에서는 "충전 중에만" 설정 때문에 검색 자체를 건너뛰었습니다.

보고서는 잘리지 않고 끝까지 포함되어 있습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1086 ms, stalls 3, other Siren players: Computer/8cfe, Computer/3e49 |  |
| WARN | spotify | canvas | answered, no clip | 284 |
| WARN | player | skip trace | 1 of 2 presses brought another song |  |
| WARN | lyrics | now playing: what was found | Apple Music (lrc.red): 42 lines synced, 0 translated (foreign lyrics without Korean lines) |  |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 2 found) |  |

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
