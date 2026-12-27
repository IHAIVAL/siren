# Self test next-26.1227.1 · SM-F956N · Android 17

**0 fail · 4 warn · 62 pass · 1 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과:** 0 fail · 4 warn · 62 pass · 1 skip(InnerTubeX, 아직 요청한 곡이 없음). 리포트는 잘리지 않았습니다.

**재생 (in-app player)**
- 경고 원인은 오류가 아닐 가능성이 큽니다. 출력이 Spotify Connect 스피커(Speaker/506b)이고 같은 계정의 다른 Siren 플레이어들이 재생을 주고받고 있어서, 숨은 open.spotify 페이지의 heartbeat가 한 번도 오지 않았습니다.
- 확인할 것: 이 폰에서 직접 재생으로 바꾼 뒤 다시 돌려서 heartbeat와 상태가 기록되는지 보세요. 원격 Connect 재생 중이라면 이 항목을 WARN이 아닌 INFO로 내리는 것도 검토해 볼 만합니다.

**YouTube Music 검색·up-next (관련 항목 2건)**
- 'BLOODY STREAM Coda' 검색의 songs 필터 결과가 0행이고, 앨범 페이지의 곡 2개는 모두 GREY_OUT, 재생 엔드포인트 없음, 0s로 나옵니다. 로그인 여부와 관계없이 같아서, KR 지역 제한이나 라이선스 문제로 보입니다.
- up-next는 3곡 중 영상이 0곡이고 파트 표도 없습니다. 같은 지역 제한이거나 응답 파싱이 바뀌었을 수 있습니다.
- 확인할 것: 다른 테스트 곡이나 gl=US로 재시험해 보세요. WEB_REMIX 1.20250317 클라이언트 버전이 오래돼 응답 형식이 달라졌는지도 점검하세요.
- 참고(PASS 항목): ANDROID_VR 1.65.10에서 1MB 이후 HTTP 403, 1.43.32에서 LOGIN_REQUIRED가 산발적으로 보입니다. 클라이언트 우선순위를 다시 볼 필요가 있습니다.

**가사 영상 읽기**
- 최근 자동 실행 대부분이 "충전 중에만" 설정 때문에 건너뛰어졌습니다. 기능 고장이 아니라 설정에 따른 대기입니다(모델·OCR 테스트는 통과).
- 확인할 것: 충전 중에 실행되는지 보고, 충전 대기를 WARN으로 셀지 다시 판단해 보세요.

**참고 (INFO)**
- 이번 시작의 첫 프레임이 110.8초로 찍혔는데, 직전에 패키지 업데이트로 종료된 기록이 있어 측정 오류일 수 있습니다.
- 가사 페이지 프레임 데이터가 없습니다. 가사 화면을 1분쯤 띄운 뒤 다시 실행하세요.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/506b (playing), Computer/f193, Computer/c48b |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 600 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ARTIST, songs 3, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [] | 2859 |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |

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
