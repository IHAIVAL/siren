# Self test next-26.1228.1 · SM-F956N · Android 17

**0 fail · 5 warn · 66 pass · 0 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 26.1228.1 / SM-F956N에서 FAIL 0, WARN 5, PASS 66입니다. 기기가 테스트 중 뜨거운 상태(thermal moderate)였습니다.
보고서 일부가 잘렸습니다. 속도 상세 약 37KB와 transitions 6~8의 상세가 빠졌습니다.

- **스킵 추적 (player / skip trace)**
  - ⏭를 1회 눌렀습니다. 기대한 곡은 Spotify `5viPEz1dLOhTXNEeZEscGH`였고 Spotify 플레이어의 다음 곡도 같았습니다. 그런데 실제로는 `ytm:U0TXIXTzJEY`라는 다른 곡이 왔습니다.
  - 통합 모드(spotify > ytm > local)에서 다음 곡을 YTM 대체곡으로 잘못 고른 것으로 보입니다.
  - 스킵 시점의 통합 큐와 앱 큐를 어떻게 합치는지, 그리고 대체 곡 선택 로그를 확인해 보세요.
- **YouTube Music 계정 응답 (YTM answers, up-next)**
  - FEmusic_home / explore / charts / new_releases / moods가 모두 2KB짜리 `message+button` 응답만 돌려줍니다. 페이지 하나는 HTTP 404입니다. up-next도 3곡이 왔지만 영상 정보가 없습니다.
  - 상태는 "taken by YouTube, renewed 0"입니다. 계정 세션이 YouTube 쪽에서 무효화됐는데 갱신되지 않은 것으로 보입니다.
  - 쿠키/세션 갱신 경로와 메시지 본문(로그인 요구 여부)을 확인해 보세요.
- **YTM 검색 (search answer)**
  - 'BLOODY STREAM Coda' 검색에서 곡 행이 0개입니다. 앨범 안의 곡은 `GREY_OUT`으로 나옵니다.
  - 로그아웃 상태에서도 결과가 같으므로 계정 문제가 아니라 KR 지역의 권리 제한으로 보입니다.
  - 같은 곡을 다른 gl 값으로 조회해 보고, GREY_OUT 곡을 일반 YouTube로 넘기는 경로를 확인해 보세요.
- **일반 YouTube '唱' 검색**
  - 검색 결과 19행 중 해당 곡으로 판정된 행이 없습니다. 실제 결과는 '【Ado】 Show（唱）'처럼 영어/한자 병기 제목입니다.
  - 곡 판정(c90e6cb)이 괄호 안 별칭을 매칭하는지 확인해 보세요.

### 이전 빌드(26.1227.2)와 비교
- **스킵 추적 INFO → WARN**
  - 이전 실행에서는 스킵을 한 번도 누르지 않았습니다. 따라서 이번 빌드에서 나빠졌다고는 단정할 수 없습니다.
  - 다만 5ce81d6(자체 플레이어의 신호를 Spotify 응답보다 우선시하고 스킵 전 버튼 확인을 없앤 변경)이 원인일 가능성을 의심해 볼 만합니다.
  - 이전 빌드에서 같은 스킵을 재현해 보면 확인할 수 있습니다.
- **첫 화면 0.42 → 1.2초, 홈 목록 0.76 → 1.49초**
  - 두 실행의 조건이 다릅니다.
    - 이번: 모바일 데이터, 기기 발열 상태, 앱 실행 후 4948초 경과, 직전에 low memory 종료가 여러 번 있음
    - 이전: Wi-Fi, 업데이트 직후
  - 이 차이만으로는 원인을 빌드라고 판단할 수 없고, 이에 맞는 커밋도 없습니다.
  - Wi-Fi에서 기기가 식은 상태로 콜드 스타트를 다시 측정해 보세요.
- **영상 측정 774ms → 2.2초**
  - 모든 클라이언트에서 전송 속도가 3~10배 낮습니다(예: 11377 → 1350 KB/s).
  - 이전 Wi-Fi, 이번 모바일 데이터라는 네트워크 차이로 보는 것이 가장 자연스럽습니다. Wi-Fi에서 다시 측정하면 확인할 수 있습니다.

## 이전 빌드와 비교 (26.1227.2 → 26.1228.1)

나빠진 것 4개

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| player / skip trace | INFO → WARN | no ⏭ / ⏮ pressed since the app started | 1 of 1 presses brought another song |  |
| device / speed | 첫 화면 | 0.42초 | 1.2초 |  |
| device / speed | 홈 목록 | 0.76초 | 1.49초 |  |
| youtube music / video picture: a known music video | 오래 걸림 | 774 ms | 2.2초 |  |

올랐지만 빌드 때문이라고 보기 어려운 숫자

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| device / speed | 프레임 p95 | 26 ms | 36 ms | 잰 프레임이 적음(708장 → 38611장) |

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | player | skip trace | 1 of 1 presses brought another song |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 608 |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 862 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 0, videos 0, artists 0, albums 2, playlists 0; plain: 1 card, shelves [], | 3282 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 603 |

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
