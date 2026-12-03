# Self test 0.11.0 · SM-F956N · Android 17

**12 fail · 11 warn · 56 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 12 FAIL · 11 WARN · 56 PASS · 1 SKIP (SM-F956N, 0.11.0 debug). 레이아웃 문제와 백그라운드 CPU 과다 사용이 핵심입니다.

- **full·lyrics 스트립 위치 (FAIL 5건: player, 전환 2·6·8):** 750dp 폭 full 가사 화면에서 strip이 미리보기 위치(가운데 375dp)를 따르지 않고 왼쪽 커버 열(8dp)로 붙습니다. twoCol=false인데 가사 모드에서만 커버를 반쪽으로 줄이는 분기를 확인하세요. strip 좌표가 previewStrip이 아니라 plateau를 따라가는 것으로 보입니다.
- **가사 모드 plateau 폭 ≠ 커버 폭 (FAIL 3건: 전환 1·4·7):** twoCol 가로 화면에서 plateau 폭이 커버와 다릅니다(398/436, 297/261, 252/295dp). 4·7번은 plateau가 strip 높이로 내려와 있습니다. 가사 모드의 plateau 크기 계산이 커버 크기가 아니라 다른 기준을 쓰는지 확인하세요.
- **전환 1 split·cover (FAIL):** plateau가 커버보다 438dp 왼쪽에 있습니다. 회전 직후 column 값(1085px~)이 art(2188px~)와 맞지 않으니, 회전 후 오래된 레이아웃 값이 남는지 확인하세요.
- **가사 모드 커버 비율 (WARN 2건: 전환 2·5):** 열 폭이 186/196dp로 절반 크기인데 twoCol=true로 표시됩니다. 접기·회전 후 twoCol 플래그가 갱신되지 않는 것으로 의심됩니다.
- **하단 바 중앙 정렬 (WARN 6건: 750dp 화면 5곳, 960dp 가로 1곳):** tablet=false인 넓은 창에서 탭 바가 왼쪽 절반에, 뮤직 바가 오른쪽에 나란히 놓입니다. 의도된 배치라면 검사 기준을 고치고, 아니라면 넓은 창의 tablet 판정을 확인하세요.
- **백그라운드 CPU (FAIL):** 백그라운드 1분 동안 CPU 83초를 썼고, 이 중 siren-blur가 61.6초입니다. 화면이 보이지 않을 때 블러·미러(siren-mirror-di) 렌더링을 멈추는지 확인하세요.
- **Spotify 라이브러리 (FAIL):** 웹 플레이어의 liked·playlists·albums·artists가 모두 응답 없음(128초)입니다. libraryV3·fetchLibraryTracks 요청이나 토큰을 확인하세요.
- **Spotify 쿼터 (WARN, /me는 SKIP):** 일일 쿼터를 모두 써서 약 6시간 대기 중입니다. 오늘 API 요청 566건의 출처를 점검하세요.
- **영상 OCR (FAIL 2건):** YouTube 페이지 시청은 40초 동안 0프레임, 다운로드는 HTTP 403입니다. IOS 클라이언트 스트림 URL에 PO 토큰이나 헤더가 필요해진 것으로 보입니다.
- **YouTube 가사 (WARN):** 4곡 모두 실패했습니다. 업로더 자막이 없고, 자막 응답이 비어 있으며 proof token을 요구합니다.
- **Google 검색 (WARN):** 페이지는 받지만 결과 링크를 0개로 파싱합니다. 결과 링크가 `/goto?url=` 형식으로 바뀐 듯하니 파서를 확인하세요.

보고서가 잘려 있어 마지막 FAIL 항목(영상 OCR) 세부 내용 일부가 빠져 있습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | player | bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 137 frames |  |
| FAIL | player | full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| FAIL | transitions | 1. landscape: split · cover | FAIL plateau as wide as the cover but 438dp to the left of it · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 1. landscape: full · lyrics | FAIL plateau 398dp but cover 436dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| WARN | transitions | 2. portrait: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 141 frames |  |
| WARN | transitions | 2. portrait: split · lyrics | ok mirror on (1.00) · WARN cover only 34% of its column (64 of 186dp) |  |
| FAIL | transitions | 2. portrait: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| WARN | transitions | 4. landscape: bottom bar | WARN off centre by 241dp to the left: bar 10–468dp in its area 0–960dp (10dp left, 492dp right) · ok largest move in one frame 13dp over 137 frames |  |
| FAIL | transitions | 4. landscape: player · lyrics | FAIL plateau 297dp but cover 261dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| WARN | transitions | 5. portrait: player · lyrics | ok mirror on (1.00) · WARN cover only 33% of its column (64 of 196dp) |  |
| WARN | transitions | 6. unfolded: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 140 frames |  |
| FAIL | transitions | 6. unfolded: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| WARN | transitions | 7. split screen: bottom bar | WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 14dp over 87 frames |  |
| FAIL | transitions | 7. split screen: player · lyrics | FAIL plateau 252dp but cover 295dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| WARN | transitions | 8. whole screen: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 107 frames |  |
| FAIL | transitions | 8. whole screen: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| FAIL | battery | CPU while in the background | last time away 1 min: CPU 83.4 s (128.80% of one core), most: siren-blur 61580 ms |  |
| WARN | spotify | sign-in and request limit | daily quota used up, 7 h left |  |
| FAIL | spotify | web player library (signed in) | liked failed, playlists failed, albums failed, artists failed, public playlist 50 | 128666 |
| WARN | lyrics | provider: YouTube | 0 of 4 songs | 2785 |
| WARN | web | search: google | answered, no links | 4860 |
| FAIL | video | lyric video OCR: watch on YouTube's page | 0 frames , 0 with Korean lines (40 s) |  |
| FAIL | video | lyric video OCR: video download | HTTP 403, 0 KB in 135 ms (0 Mbit/s) |  |

## 스크린샷 (24)

<table>
<tr>
<td align="center" valign="top"><a href="shots/player_full_0_cover.jpg"><img src="shots/player_full_0_cover.jpg" width="260"></a><br><code>player_full_0_cover.jpg</code><br>✅ <b>full · cover</b><br><sub>ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
<td align="center" valign="top"><a href="shots/player_full_1_lyrics.jpg"><img src="shots/player_full_1_lyrics.jpg" width="260"></a><br><code>player_full_1_lyrics.jpg</code><br>❌ <b>full · lyrics</b><br><sub>ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip …</sub></td>
<td align="center" valign="top"><a href="shots/player_pages.jpg"><img src="shots/player_pages.jpg" width="260"></a><br><code>player_pages.jpg</code><br>ℹ️ <b>pages</b><br><sub>750x873dp: pages with the music bar (see the picture)</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/player_split_0_cover.jpg"><img src="shots/player_split_0_cover.jpg" width="260"></a><br><code>player_split_0_cover.jpg</code><br>✅ <b>split · cover</b><br><sub>ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge &quot;A…</sub></td>
<td align="center" valign="top"><a href="shots/player_split_1_lyrics.jpg"><img src="shots/player_split_1_lyrics.jpg" width="260"></a><br><code>player_split_1_lyrics.jpg</code><br>✅ <b>split · lyrics</b><br><sub>ok mirror on (1.00)</sub></td>
<td align="center" valign="top"><a href="shots/player_split_2_queue.jpg"><img src="shots/player_split_2_queue.jpg" width="260"></a><br><code>player_split_2_queue.jpg</code><br>✅ <b>split · queue</b><br><sub>nothing to check</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_1_landscape_full_0_cover.jpg"><img src="shots/t_1_landscape_full_0_cover.jpg" width="260"></a><br><code>t_1_landscape_full_0_cover.jpg</code><br>✅ <b>1. landscape: full · cover</b><br><sub>ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
<td align="center" valign="top"><a href="shots/t_1_landscape_full_1_lyrics.jpg"><img src="shots/t_1_landscape_full_1_lyrics.jpg" width="260"></a><br><code>t_1_landscape_full_1_lyrics.jpg</code><br>❌ <b>1. landscape: full · lyrics</b><br><sub>FAIL plateau 398dp but cover 436dp wide · ok mirror on (1.00) · ok strip stays where the …</sub></td>
<td align="center" valign="top"><a href="shots/t_1_landscape_pages.jpg"><img src="shots/t_1_landscape_pages.jpg" width="260"></a><br><code>t_1_landscape_pages.jpg</code><br>ℹ️ <b>1. landscape: pages</b><br><sub>873x750dp: pages with the music bar (see the picture)</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_1_landscape_split_0_cover.jpg"><img src="shots/t_1_landscape_split_0_cover.jpg" width="260"></a><br><code>t_1_landscape_split_0_cover.jpg</code><br>❌ <b>1. landscape: split · cover</b><br><sub>FAIL plateau as wide as the cover but 438dp to the left of it · ok mirror on (1.00) · ok …</sub></td>
<td align="center" valign="top"><a href="shots/t_1_landscape_split_1_lyrics.jpg"><img src="shots/t_1_landscape_split_1_lyrics.jpg" width="260"></a><br><code>t_1_landscape_split_1_lyrics.jpg</code><br>✅ <b>1. landscape: split · lyrics</b><br><sub>ok mirror on (1.00)</sub></td>
<td align="center" valign="top"><a href="shots/t_2_portrait_full_0_cover.jpg"><img src="shots/t_2_portrait_full_0_cover.jpg" width="260"></a><br><code>t_2_portrait_full_0_cover.jpg</code><br>✅ <b>2. portrait: full · cover</b><br><sub>ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_2_portrait_full_1_lyrics.jpg"><img src="shots/t_2_portrait_full_1_lyrics.jpg" width="260"></a><br><code>t_2_portrait_full_1_lyrics.jpg</code><br>❌ <b>2. portrait: full · lyrics</b><br><sub>ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip …</sub></td>
<td align="center" valign="top"><a href="shots/t_2_portrait_pages.jpg"><img src="shots/t_2_portrait_pages.jpg" width="260"></a><br><code>t_2_portrait_pages.jpg</code><br>ℹ️ <b>2. portrait: pages</b><br><sub>750x873dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_2_portrait_split_0_cover.jpg"><img src="shots/t_2_portrait_split_0_cover.jpg" width="260"></a><br><code>t_2_portrait_split_0_cover.jpg</code><br>✅ <b>2. portrait: split · cover</b><br><sub>ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge &quot;A…</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_2_portrait_split_1_lyrics.jpg"><img src="shots/t_2_portrait_split_1_lyrics.jpg" width="260"></a><br><code>t_2_portrait_split_1_lyrics.jpg</code><br>⚠️ <b>2. portrait: split · lyrics</b><br><sub>ok mirror on (1.00) · WARN cover only 34% of its column (64 of 186dp)</sub></td>
<td align="center" valign="top"><a href="shots/t_3_folded_0_cover.jpg"><img src="shots/t_3_folded_0_cover.jpg" width="260"></a><br><code>t_3_folded_0_cover.jpg</code><br>✅ <b>3. folded: player · cover</b><br><sub>ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirr…</sub></td>
<td align="center" valign="top"><a href="shots/t_3_folded_1_lyrics.jpg"><img src="shots/t_3_folded_1_lyrics.jpg" width="260"></a><br><code>t_3_folded_1_lyrics.jpg</code><br>✅ <b>3. folded: player · lyrics</b><br><sub>ok mirror on (1.00)</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_3_folded_pages.jpg"><img src="shots/t_3_folded_pages.jpg" width="260"></a><br><code>t_3_folded_pages.jpg</code><br>ℹ️ <b>3. folded: pages</b><br><sub>391x960dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_4_landscape_0_cover.jpg"><img src="shots/t_4_landscape_0_cover.jpg" width="260"></a><br><code>t_4_landscape_0_cover.jpg</code><br>✅ <b>4. landscape: player · cover</b><br><sub>ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
<td align="center" valign="top"><a href="shots/t_4_landscape_1_lyrics.jpg"><img src="shots/t_4_landscape_1_lyrics.jpg" width="260"></a><br><code>t_4_landscape_1_lyrics.jpg</code><br>❌ <b>4. landscape: player · lyrics</b><br><sub>FAIL plateau 297dp but cover 261dp wide · ok mirror on (1.00) · ok strip stays where the …</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_4_landscape_pages.jpg"><img src="shots/t_4_landscape_pages.jpg" width="260"></a><br><code>t_4_landscape_pages.jpg</code><br>ℹ️ <b>4. landscape: pages</b><br><sub>960x391dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_5_portrait_0_cover.jpg"><img src="shots/t_5_portrait_0_cover.jpg" width="260"></a><br><code>t_5_portrait_0_cover.jpg</code><br>✅ <b>5. portrait: player · cover</b><br><sub>ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirr…</sub></td>
<td align="center" valign="top"><a href="shots/t_5_portrait_1_lyrics.jpg"><img src="shots/t_5_portrait_1_lyrics.jpg" width="260"></a><br><code>t_5_portrait_1_lyrics.jpg</code><br>⚠️ <b>5. portrait: player · lyrics</b><br><sub>ok mirror on (1.00) · WARN cover only 33% of its column (64 of 196dp)</sub></td>
</tr>
</table>
