# Self test next-2.6.1 · SM-F956N · Android 17

**0 fail · 3 warn · 48 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 3, 통과 48, 건너뜀 1입니다. 크래시와 ANR은 없고, 보고서는 끝까지 온전합니다.

**재생: 인앱 플레이어(WARN)**
- 웹 플레이어 페이지가 최대 3183 ms 멈췄고, 1초를 넘는 정지가 5번 있었습니다. 최근 하트비트 간격은 250 ms 안팎으로 정상이라, 지금은 회복된 상태로 보입니다.
- 정지는 곡 전환 직후(-260~-250 s, -158 s)에 위치가 0.0 s에 머무르는 구간과 겹칩니다. 이 무렵 숨겨진 페이지에 google search가 잠깐 함께 떠 있었고, reconnect도 1회 있었습니다.
- 다음으로 확인할 것: 곡 시작 시 새 웹 페이지를 잡아 두는 동작("held for a song start: 2")과 fade 처리 중 메인 스레드나 WebView가 막히는지 봐 주세요. google search 페이지가 왜 열렸는지도 함께 확인이 필요합니다.

**Spotify Canvas(WARN)**
- 응답은 정상이지만 현재 곡(褪せたハナミドリ)에는 Canvas 클립이 없습니다. 기록상으로도 42곡은 클립이 있고 19곡은 없어서, 곡 자체에 Canvas가 없을 가능성이 큽니다.
- 띠(banding) 판정은 42곡 중 2곡입니다. 7C4pZa37…는 위아래 78행에 edge wobble 33으로 실제 레터박스처럼 보이니 크롭 처리를 확인해 주세요.
- 참고로 Apple 모션 커버도 이 앨범에는 없어서, 지금 곡은 정지 커버만 나오는 것이 정상입니다.

**가사 영상 읽기(WARN)**
- 최근 3번 중 가사 영상을 하나도 찾지 못했습니다. 두 번은 "…한글 자막" 검색 결과가 0건이었고, 한 번은 충전 대기 설정 때문에 실행되지 않았습니다.
- 모델, 플레이어 API, OCR 테스트는 모두 통과했으므로 파이프라인보다는 검색 단계가 문제로 보입니다.
- 결과 0건이 실제로 영상이 없어서인지, 아니면 검색 요청 자체가 차단되거나 실패한 것인지 확인해 주세요. 플레이어 API에서 ANDROID_VR 클라이언트가 LOGIN_REQUIRED를 받고 있어, 봇 차단 영향일 수 있습니다.
- 아티스트 이름이 긴 곡(CV 표기 7명)은 검색어를 줄여 보는 것도 검토해 볼 만합니다.

**건너뜀:** 전환 테스트 4번(portrait)은 30초 동안 화면 변화가 없어 건너뛰었습니다. 테스트하는 사람이 기기를 회전하지 않은 것으로 보입니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 3183 ms, stalls 5, other Siren players: none |  |
| WARN | spotify | canvas | answered, no clip | 137 |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 3 found) |  |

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
