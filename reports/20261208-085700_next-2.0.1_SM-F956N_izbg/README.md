# Self test next-2.0.1 · SM-F956N · Android 17

**0 fail · 3 warn · 43 pass · 4 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과: FAIL 0, WARN 3, PASS 43, SKIP 4로 큰 문제는 없습니다. 보고서는 끝까지 잘리지 않았습니다.**

**Spotify 캔버스**
- `canvas` WARN: 요청에는 응답했지만 클립이 없었습니다. 기록상 클립 있음 3, 없음 3이고 probe도 `ok none`이라, 대상 곡에 캔버스가 원래 없을 가능성이 큽니다.
- 캔버스 밴드 판정이 세 곡 모두 "0 frames"로 판정 자체가 안 됐습니다. 캔버스가 확실히 있는 곡으로 probe를 다시 돌려 클립과 밴드 판정이 정상인지 확인해 보세요.

**가사 영상 읽기(OCR) 모델**
- `models` WARN: 모델 3개가 아직 다운로드되지 않았습니다. 첫 읽기 때 받는 구조인데, 최근 읽기가 모두 "충전 대기" 설정 때문에 실행되지 않아 생긴 결과로 보입니다.
- 관련 SKIP(한글 줄 인식)도 같은 원인입니다. 다운로드 주소는 HTTP 206으로 정상 응답합니다.
- 충전 중에 재실행하거나 설정 > 가사에서 대기 조건을 바꿔 다운로드와 인식을 확인하세요.

**폴드 펼침 가로 화면 미러 경계**
- `4. landscape: split · cover` WARN: 커버 왼쪽 경계에서 across 74.9 대비 around 0.2로, 미러와 커버 사이에 뚜렷한 선이 생겼습니다.
- 같은 FOLD_SPLIT이라도 세로 화면(3·5번)의 왼쪽 경계는 정상이라, 가로 분할(pane x=438.4, 커버 상단 29.9)에서만 미러의 왼쪽 가장자리 샘플링이나 정렬이 어긋난 것으로 보입니다.
- `shots/t4_cover.jpg`를 확인하고, 가로 분할에서 왼쪽 미러 생성 좌표를 점검하세요.

**참고 (INFO 항목)**
- 시작 시 홈 행 표시까지 47.4초가 걸렸고, 가사 전체 조회도 22~37초로 느립니다. 따로 확인해 볼 만합니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | spotify | canvas | answered, no clip | 128 |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1007 |
| WARN | transitions | 4. landscape: split · cover | a hard line where the mirror meets the cover |  |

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
