# Self test next-26.1227.2 · SM-F956N · Android 17

**0 fail · 3 warn · 56 pass · 3 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 3, 통과 56, 건너뜀 3. 경고 3건은 모두 YouTube Music 쪽입니다.

리포트 일부 세부 항목(속도, 재생 상태, Spotify 홈 등)은 중간에 잘려 있습니다.

**YouTube Music 로그인 세션 문제 (경고 3건이 한 원인으로 묶임)**
- **YouTube Music answers:** 모든 응답이 HTTP 200이지만 "account taken" 상태이고, 갱신은 0회였습니다.
  - home, new_releases, charts, explore, moods가 모두 2 KB짜리 message 하나만 돌려줬습니다.
  - YouTube가 앱의 로그인 세션을 무효화했는데, 자동 갱신(b2fabe9에서 추가)이 동작하지 않은 것으로 보입니다.
  - 확인할 것: message 렌더러의 실제 문구, 갱신 경로가 왜 호출되지 않았는지, 수동 재로그인 후 결과.
- **up-next:** 3곡 중 영상이 있는 곡이 0곡입니다. 같은 세션 상태의 영향일 가능성이 큽니다. 재로그인 후 다시 확인해 보세요.
- **search answer ('BLOODY STREAM Coda'):** 노래 행이 0개입니다.
  - 로그아웃 상태에서도 결과가 같으므로, 세션보다는 콘텐츠 쪽 문제로 보입니다.
  - 앨범 페이지의 두 곡이 GREY_OUT(재생 불가) 상태이고 songs 필터 결과도 비어 있습니다. KR 지역(gl KR)의 라이선스 제한일 가능성이 큽니다.
  - 확인할 것: 다른 gl 값이나 다른 곡으로 검색했을 때 노래 행이 나오는지.

### 이전 빌드(26.1227.1)와 비교
- 나빠진 항목은 없습니다.
- 프레임 p99가 68 ms에서 127 ms로 올랐지만, 실행 조건 차이로 보입니다.
  - 측정한 프레임 수가 다릅니다(176장 → 708장).
  - 이번에는 앱 시작 44초 만에 측정했습니다(이전은 445초 후).
  - 재생 곡도 달랐습니다.
- 접힘(6) 전환과 전체 화면(8) 전환은 이번에 화면 변화가 없어 건너뛰었으므로 비교할 수 없습니다.

## 이전 빌드와 비교 (26.1227.1 → 26.1227.2)

나빠진 것이 없습니다.

올랐지만 빌드 때문이라고 보기 어려운 숫자

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| device / speed | 프레임 p99 | 68 ms | 127 ms | 잰 프레임이 적음(176장 → 708장) |

이번에 확인하지 못한 것: transitions / 6. folded, transitions / 8. whole screen, transitions / 6. folded: player · cover, transitions / 6. folded: player · lyrics, transitions / 8. whole screen: player · cover, transitions / 8. whole screen: player · lyrics

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 565 |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 729 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 3, videos 0, artists 0, albums 1, playlists 3; plain: 1 card, shelves [], | 2170 |

## 스크린샷 (19)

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
<td align="center" valign="top"><a href="shots/t7_cover.jpg"><img src="shots/t7_cover.jpg" width="260"></a><br><code>t7_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t7_lyrics.jpg"><img src="shots/t7_lyrics.jpg" width="260"></a><br><code>t7_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
