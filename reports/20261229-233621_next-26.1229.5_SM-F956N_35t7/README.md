# Self test next-26.1229.5 · SM-F956N · Android 17

**0 fail · 6 warn · 54 pass · 5 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 6, 통과 54, 건너뜀 5입니다. 심각한 고장은 없고, 경고는 대부분 YouTube Music 계정 상태와 측정 상황에서 나온 것으로 보입니다.

- **리포트가 잘렸습니다.** 일부 세부(device/speed 등)가 "… more characters"로 끊겼고, transitions 8의 세부는 실리지 않았습니다.
- **YouTube Music 빈 응답 (YouTube Music answers, search answer, up-next)**
  - 로그인은 YouTube가 받아들였습니다("taken by YouTube, renewed 0", 정상).
  - 그런데 FEmusic_home/charts/explore 등이 HTTP 200에 2 KB짜리 message+button 페이지만 돌려줍니다.
  - 검색에서는 노래 행이 0개이고, 앨범 페이지의 곡은 GREY_OUT입니다. 로그아웃 상태와 결과가 같습니다.
  - 로그인이 받아들여졌으므로 이 계정에 유료 멤버십이 없는 것이 가장 유력한 이유입니다. 리포트도 "probably no Premium"이라고 적고 있습니다. 다시 로그인해도 나아지지 않으니 계정의 멤버십 상태를 확인하세요.
  - up-next의 "영상 0곡"도 같은 원인일 수 있지만, 이 리포트만으로는 분명하지 않습니다.
- **ordinary YouTube '唱':** 결과에 '【Ado】 Show（唱）'(190s)가 있는데도 "19행 중 해당 곡 없음"으로 판정했습니다. 제목에 괄호와 영문 표기가 섞인 경우를 매칭 로직이 놓치는지 확인하세요.
- **in-app player:** 같은 Spotify 계정에서 다른 Siren 플레이어(Speaker/d987)가 재생 중이라 나온 경고입니다. 이 기기는 태블릿 Siren의 리모컨 모드이므로 예상되는 상황일 수 있습니다. 리모컨 모드에서도 이 경고를 띄우는 것이 맞는지 검토하세요.
- **lyrics now playing "still looking":** 제공자 검사에서는 같은 곡(Vaundy - 呼吸のように)에 대해 34개 후보를 찾았고, Apple 싱크 가사를 골랐습니다. 그런데도 화면 쪽 상태가 "찾는 중"에 머물렀습니다. 측정 시점의 문제인지, 결과가 화면에 반영되지 않는 문제인지 잠시 뒤 다시 실행해 확인하세요.

### 이전 빌드(26.1228.1)와 비교

- **프레임 성능**
  - 수치: 느린 프레임 5.2% → 34.5%, p95 20 → 65 ms, p99 44 → 70.5 ms
  - 빌드 외에 다른 점이 많습니다.
    - 이번 측정은 발열 상태(thermal moderate)였고, 리포트 스스로 "다른 기록과 비교하지 말 것"이라고 표시했습니다.
    - 앱 시작 298초 만의 측정이며, 23:13에 업데이트로 앱이 종료된 직후였습니다.
    - 창이 폰 391x960에서 태블릿 873x655로 바뀌었습니다.
    - 가사가 줄 단위에서 단어 단위로 바뀌고 번역·발음이 켜졌습니다. 재생원도 YTM에서 Spotify로 바뀌었습니다.
  - 그래서 발열이 가장 유력해 보입니다. 다만 side pane out의 누락 51.6%와 page.rows 비용이 커서, 패널 옆 페이지 레이아웃을 바꾼 fa62624와 c7d50b4를 의심해 볼 만합니다.
  - 확인 방법: 기기를 식히고 앱을 오래 켜 둔 뒤, 같은 창 크기와 같은 곡으로 다시 측정하세요.
- **공유 영상 생성:** 5.7초 → 29.6초. 인코딩 단계(film)가 2.2초 → 9.7초로 늘었습니다. 위와 같은 발열 상태라 인코더 스로틀링 가능성이 큽니다. 맞는 커밋은 없어 이 리포트로는 원인을 알 수 없습니다. 식힌 뒤 다시 확인하세요.
- **Spotify 미리듣기:** 599 ms → 1.6초. 네트워크가 모바일에서 Wi-Fi로 바뀌었고 측정이 1회뿐입니다. 관련 커밋이 없어 원인을 알 수 없으니 반복 측정을 권합니다.
- **'BLOODY STREAM' 공식 오디오:** 1.7초 → 4.5초. 세부 구간(검색, 첫 범위 수신)은 이전과 비슷해 지연이 어디서 생겼는지 이 리포트로는 알 수 없습니다. 반복 측정을 권합니다.
- **변화 없음으로 보는 것:** in-app player의 INFO→WARN은 다른 Siren이 재생 중이었던 상황 차이입니다. 펼침 단계가 빠진 것은 측정 중 기기를 펼치지 않았기 때문입니다("no change in 30 s"). signed-in player SKIP은 YTM 곡을 재생하지 않았기 때문입니다. 셋 다 빌드 악화로 보지 않습니다.

## 이전 빌드와 비교 (26.1228.1 → 26.1229.5)

나빠진 것 7개

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| playback / in-app player | INFO → WARN | page worst stand-still 0 ms, stalls 0, other Siren players: none | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/d987 (playing) |  |
| device / speed | 느린 프레임 | 5.2% | 34.5% |  |
| device / speed | 프레임 p95 | 20 ms | 65 ms |  |
| device / speed | 프레임 p99 | 44 ms | 70.5 ms |  |
| player / moving share picture: a film of three lyric lines | 오래 걸림 | 5.7초 | 29.6초 |  |
| spotify / preview clip (a song's public 30 seconds) | 오래 걸림 | 599 ms | 1.6초 |  |
| youtube music / ordinary YouTube: official audio of 'BLOODY STREAM' | 오래 걸림 | 1.7초 | 4.5초 |  |

좋아진 것: youtube music / last stream that broke while playing

이번에 확인하지 못한 것: youtube music / signed-in player (InnerTubeX), transitions / 3. unfolded, transitions / 3. unfolded: split · cover, transitions / 3. unfolded: split · lyrics

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/d987 (playing) |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 679 |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 833 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 3, videos 0, artists 3, albums 3, playlists 4; plain: 1 card, shelves [], | 2722 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 608 |
| WARN | lyrics | now playing: what was found | still looking |  |

## 스크린샷 (17)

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
<td align="center" valign="top"><a href="shots/t5_cover.jpg"><img src="shots/t5_cover.jpg" width="260"></a><br><code>t5_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t5_lyrics.jpg"><img src="shots/t5_lyrics.jpg" width="260"></a><br><code>t5_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t8_cover.jpg"><img src="shots/t8_cover.jpg" width="260"></a><br><code>t8_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t8_lyrics.jpg"><img src="shots/t8_lyrics.jpg" width="260"></a><br><code>t8_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
