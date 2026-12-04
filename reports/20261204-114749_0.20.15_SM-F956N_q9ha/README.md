# Self test 0.20.15 · SM-F956N · Android 17

**16 fail · 5 warn · 56 pass · 0 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과: 16 FAIL · 5 WARN · 56 PASS. 리포트가 잘려서 frame 섹션 끝부분이 빠져 있습니다.**

**플레이어 레이아웃 (FAIL 13건)**
- 가사 화면 9건(세로, 접힘, 분할, 전체 화면, 펼침 split)은 "plateau 357~375dp but cover 64dp"로 실패했습니다. 가사 모드(mode=1)에서는 커버가 64dp 헤더 썸네일인데, 검사가 이를 plateau 기준 커버로 비교하고 있습니다. 가사 모드에서 이 규칙을 건너뛰거나 plateau를 숨겨야 하는지 먼저 정하세요.
- 같은 화면에서 2·5번 세로의 "cover only 33~34% of column"도 같은 원인입니다. 또 column 값(196/186dp)이 실제 column과 맞지 않아 twoCol 판정이 잘못된 것으로 보입니다.
- 1번 가로와 4번 가로(full)의 가사 화면에서는 plateau(336dp, 398dp)가 커버(391dp, 436dp)와 폭이 다릅니다. 가사 모드에서 plateau가 왼쪽 컬럼으로 옮겨질 때 커버 폭이 아닌 다른 값으로 크기를 계산하는지 확인하세요.
- 4번 가로 split 커버는 plateau 418dp가 커버 416dp보다 큽니다. plateau를 커버가 아닌 컬럼 폭(434−16)으로 계산하는 것으로 보입니다.
- 3·5번 펼침 full 가사에서는 strip이 미리보기 위치(가운데 375dp)가 아닌 왼쪽 8dp 컬럼에 붙어 있습니다. full 가사에서 strip 위치를 잡는 로직을 확인하세요.

**하단 바 (WARN 3건)**
- 1번 가로, 3번 펼침, 5번 세로에서 pill이 왼쪽에 있고 미니 플레이어가 오른쪽 절반에 있어 188~241dp 치우침으로 잡혔습니다. 두 바를 나란히 두는 의도된 레이아웃이라면 검사 기준을 바꾸고, 아니라면 pill 정렬을 확인하세요.

**재생, 배터리, Spotify (FAIL 3건)**
- 재생 19회 중 10회가 실패했습니다. 앱 시작 직후(10:48) 재생 버튼을 연타한 구간과 11:19, 11:31에 몰려 있고, Spotify 세션이 준비되기 전의 상태 처리가 의심됩니다.
- 백그라운드 CPU가 한 코어의 34.9%입니다. ThreadPoolSingl, siren-coverfill, siren-blur가 많이 썼으니 백그라운드에서도 커버/블러 작업이 도는지 확인하세요.
- 웹 플레이어 라이브러리(liked, playlists, albums, artists)가 모두 응답 없이 128초가 걸렸습니다. libraryV3와 fetchLibraryTracks의 응답 형식이나 인증이 바뀌었는지 확인하세요.

**검색, 가사 (WARN 2건)**
- Google 검색은 페이지는 받았지만 결과 링크가 /goto?url= 형식이라 추출이 0건입니다. 파서를 갱신해야 합니다.
- YouTube 가사는 0/4입니다. 업로더 자막이 없고 자동 자막만 있어서 생긴 결과로, 대체로 정상 동작으로 보입니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| FAIL | player | player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| WARN | transitions | 1. landscape: bottom bar | WARN off centre by 241dp to the left: bar 10–468dp in its area 0–960dp (10dp left, 492dp right) · ok largest move in one frame 14dp over 172 frames |  |
| FAIL | transitions | 1. landscape: player · lyrics | FAIL plateau 336dp but cover 391dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| FAIL | transitions | 2. portrait: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) · WARN cover only 33% of its column (64 of 196dp) |  |
| WARN | transitions | 3. unfolded: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 167 frames |  |
| FAIL | transitions | 3. unfolded: split · lyrics | FAIL plateau 357dp but cover 64dp wide · ok mirror on (1.00) |  |
| FAIL | transitions | 3. unfolded: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| FAIL | transitions | 4. landscape: split · cover | FAIL plateau 418dp but cover 416dp wide · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 4. landscape: split · lyrics | FAIL plateau 418dp but cover 64dp wide · ok mirror on (1.00) |  |
| FAIL | transitions | 4. landscape: full · lyrics | FAIL plateau 398dp but cover 436dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| WARN | transitions | 5. portrait: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 146 frames |  |
| FAIL | transitions | 5. portrait: split · lyrics | FAIL plateau 357dp but cover 64dp wide · ok mirror on (1.00) · WARN cover only 34% of its column (64 of 186dp) |  |
| FAIL | transitions | 5. portrait: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| FAIL | transitions | 6. folded: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| FAIL | transitions | 7. split screen: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| FAIL | transitions | 8. whole screen: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| FAIL | playback | plays since the app started | 10 of 19 plays went wrong: shows playing, but the position moved only 391 ms in 4 s (Spotify in-app player) |  |
| FAIL | battery | CPU while in the background | last time away 2 min: CPU 56.6 s (34.87% of one core), most: ThreadPoolSingl 9570 ms |  |
| FAIL | spotify | web player library (signed in) | liked failed, playlists failed, albums failed, artists failed, public playlist 50 | 128739 |
| WARN | lyrics | provider: YouTube | 0 of 4 songs | 3397 |
| WARN | web | search: google | answered, no links | 4870 |

## 스크린샷 (24)

<table>
<tr>
<td align="center" valign="top"><a href="shots/player_0_cover.jpg"><img src="shots/player_0_cover.jpg" width="260"></a><br><code>player_0_cover.jpg</code><br>✅ <b>player · cover</b><br><sub>ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirr…</sub></td>
<td align="center" valign="top"><a href="shots/player_1_lyrics.jpg"><img src="shots/player_1_lyrics.jpg" width="260"></a><br><code>player_1_lyrics.jpg</code><br>❌ <b>player · lyrics</b><br><sub>FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00)</sub></td>
<td align="center" valign="top"><a href="shots/player_2_queue.jpg"><img src="shots/player_2_queue.jpg" width="260"></a><br><code>player_2_queue.jpg</code><br>✅ <b>player · queue</b><br><sub>nothing to check</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/player_pages.jpg"><img src="shots/player_pages.jpg" width="260"></a><br><code>player_pages.jpg</code><br>ℹ️ <b>pages</b><br><sub>391x960dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_1_landscape_0_cover.jpg"><img src="shots/t_1_landscape_0_cover.jpg" width="260"></a><br><code>t_1_landscape_0_cover.jpg</code><br>✅ <b>1. landscape: player · cover</b><br><sub>ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
<td align="center" valign="top"><a href="shots/t_1_landscape_1_lyrics.jpg"><img src="shots/t_1_landscape_1_lyrics.jpg" width="260"></a><br><code>t_1_landscape_1_lyrics.jpg</code><br>❌ <b>1. landscape: player · lyrics</b><br><sub>FAIL plateau 336dp but cover 391dp wide · ok mirror on (1.00) · ok strip stays where the …</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_1_landscape_pages.jpg"><img src="shots/t_1_landscape_pages.jpg" width="260"></a><br><code>t_1_landscape_pages.jpg</code><br>ℹ️ <b>1. landscape: pages</b><br><sub>960x391dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_2_portrait_0_cover.jpg"><img src="shots/t_2_portrait_0_cover.jpg" width="260"></a><br><code>t_2_portrait_0_cover.jpg</code><br>✅ <b>2. portrait: player · cover</b><br><sub>ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirr…</sub></td>
<td align="center" valign="top"><a href="shots/t_2_portrait_1_lyrics.jpg"><img src="shots/t_2_portrait_1_lyrics.jpg" width="260"></a><br><code>t_2_portrait_1_lyrics.jpg</code><br>❌ <b>2. portrait: player · lyrics</b><br><sub>FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) · WARN cover only 33% of its…</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_2_portrait_pages.jpg"><img src="shots/t_2_portrait_pages.jpg" width="260"></a><br><code>t_2_portrait_pages.jpg</code><br>ℹ️ <b>2. portrait: pages</b><br><sub>391x960dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_3_unfolded_full_0_cover.jpg"><img src="shots/t_3_unfolded_full_0_cover.jpg" width="260"></a><br><code>t_3_unfolded_full_0_cover.jpg</code><br>✅ <b>3. unfolded: full · cover</b><br><sub>ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
<td align="center" valign="top"><a href="shots/t_3_unfolded_full_1_lyrics.jpg"><img src="shots/t_3_unfolded_full_1_lyrics.jpg" width="260"></a><br><code>t_3_unfolded_full_1_lyrics.jpg</code><br>❌ <b>3. unfolded: full · lyrics</b><br><sub>ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip …</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_3_unfolded_pages.jpg"><img src="shots/t_3_unfolded_pages.jpg" width="260"></a><br><code>t_3_unfolded_pages.jpg</code><br>ℹ️ <b>3. unfolded: pages</b><br><sub>750x873dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_3_unfolded_split_0_cover.jpg"><img src="shots/t_3_unfolded_split_0_cover.jpg" width="260"></a><br><code>t_3_unfolded_split_0_cover.jpg</code><br>✅ <b>3. unfolded: split · cover</b><br><sub>ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge &quot;A…</sub></td>
<td align="center" valign="top"><a href="shots/t_3_unfolded_split_1_lyrics.jpg"><img src="shots/t_3_unfolded_split_1_lyrics.jpg" width="260"></a><br><code>t_3_unfolded_split_1_lyrics.jpg</code><br>❌ <b>3. unfolded: split · lyrics</b><br><sub>FAIL plateau 357dp but cover 64dp wide · ok mirror on (1.00)</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_4_landscape_full_0_cover.jpg"><img src="shots/t_4_landscape_full_0_cover.jpg" width="260"></a><br><code>t_4_landscape_full_0_cover.jpg</code><br>✅ <b>4. landscape: full · cover</b><br><sub>ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
<td align="center" valign="top"><a href="shots/t_4_landscape_full_1_lyrics.jpg"><img src="shots/t_4_landscape_full_1_lyrics.jpg" width="260"></a><br><code>t_4_landscape_full_1_lyrics.jpg</code><br>❌ <b>4. landscape: full · lyrics</b><br><sub>FAIL plateau 398dp but cover 436dp wide · ok mirror on (1.00) · ok strip stays where the …</sub></td>
<td align="center" valign="top"><a href="shots/t_4_landscape_pages.jpg"><img src="shots/t_4_landscape_pages.jpg" width="260"></a><br><code>t_4_landscape_pages.jpg</code><br>ℹ️ <b>4. landscape: pages</b><br><sub>873x750dp: pages with the music bar (see the picture)</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_4_landscape_split_0_cover.jpg"><img src="shots/t_4_landscape_split_0_cover.jpg" width="260"></a><br><code>t_4_landscape_split_0_cover.jpg</code><br>❌ <b>4. landscape: split · cover</b><br><sub>FAIL plateau 418dp but cover 416dp wide · ok mirror on (1.00) · ok badge &quot;AAC 256kbps 44.…</sub></td>
<td align="center" valign="top"><a href="shots/t_4_landscape_split_1_lyrics.jpg"><img src="shots/t_4_landscape_split_1_lyrics.jpg" width="260"></a><br><code>t_4_landscape_split_1_lyrics.jpg</code><br>❌ <b>4. landscape: split · lyrics</b><br><sub>FAIL plateau 418dp but cover 64dp wide · ok mirror on (1.00)</sub></td>
<td align="center" valign="top"><a href="shots/t_5_portrait_full_0_cover.jpg"><img src="shots/t_5_portrait_full_0_cover.jpg" width="260"></a><br><code>t_5_portrait_full_0_cover.jpg</code><br>✅ <b>5. portrait: full · cover</b><br><sub>ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge &quot;AAC 256kbps 44.1kHz&quot;</sub></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t_5_portrait_full_1_lyrics.jpg"><img src="shots/t_5_portrait_full_1_lyrics.jpg" width="260"></a><br><code>t_5_portrait_full_1_lyrics.jpg</code><br>❌ <b>5. portrait: full · lyrics</b><br><sub>ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip …</sub></td>
<td align="center" valign="top"><a href="shots/t_5_portrait_pages.jpg"><img src="shots/t_5_portrait_pages.jpg" width="260"></a><br><code>t_5_portrait_pages.jpg</code><br>ℹ️ <b>5. portrait: pages</b><br><sub>750x873dp: pages with the music bar (see the picture)</sub></td>
<td align="center" valign="top"><a href="shots/t_5_portrait_split_0_cover.jpg"><img src="shots/t_5_portrait_split_0_cover.jpg" width="260"></a><br><code>t_5_portrait_split_0_cover.jpg</code><br>✅ <b>5. portrait: split · cover</b><br><sub>ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge &quot;A…</sub></td>
</tr>
</table>
