# Self test next-27.0102.1 · SM-F956N · Android 17

**0 fail · 6 warn · 58 pass · 4 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** FAIL 0, WARN 6, PASS 58, SKIP 4입니다. 실패는 없고, 경고는 대부분 YouTube Music 응답이 비어 있는 문제에 몰려 있습니다.

리포트 일부가 잘렸습니다. 여러 Details 항목이 "… more characters"로 끊겼고, transitions 세부는 공간 부족으로 빠졌습니다.

- **YouTube Music 응답, 검색, 다음 곡 (WARN 3개, 한 원인으로 보임)**
  - 로그인은 YouTube가 받아들였습니다("taken by YouTube, renewed 0", 정상).
  - 그런데 FEmusic_home/explore/charts 등이 HTTP 200이면서 2 KB짜리 message+button 페이지만 옵니다.
  - 검색 결과에 노래 행이 0개이고, 앨범 곡은 GREY_OUT입니다. 다음 곡도 3곡, 영상 0개입니다.
  - 로그아웃 상태의 결과도 똑같고, 리포트 스스로 "probably no Premium"이라고 적고 있습니다.
  - 가장 그럴듯한 이유는 계정에 유료 멤버십이 없는 것입니다. 다시 로그인해도 나아지지 않습니다.
  - 확인할 것: 이 계정의 YouTube Music Premium 상태(만료 여부).
- **ordinary YouTube: '唱' 공식 오디오 (WARN)**
  - 19개 행 중 곡으로 맞는 것이 없다고 나옵니다.
  - 그런데 목록에는 Ado의 '【Ado】 Show（唱）'가 있습니다.
  - 제목 맞추기('唱' 대 'Show（唱）')가 실패한 것인지, 공식 곡 판정이 실패한 것인지는 리포트만으로는 분명하지 않습니다.
  - 확인할 것: 이 행이 왜 탈락했는지 매칭 로그.
- **lyric video reading / recent readings (WARN)**
  - 최근 5곡 중 찾은 것이 0곡입니다. "한글 자막 가사 영상이 없음"이라는 결과가 14일간 보관된 곡들입니다.
  - 곡 자체에 영상이 없을 가능성이 큽니다.
  - 확인할 것: 한글 자막 영상이 있는 곡으로 다시 시험.
- **in-app player (WARN)**
  - 같은 Spotify 계정의 다른 Siren(Speaker/d987, 태블릿)이 재생 중입니다. 출력도 Spotify Connect(Speaker)입니다.
  - 의도한 구성이라면 문제가 아닙니다.
  - 확인할 것: 두 Siren이 서로 재생을 빼앗지 않는지.

### 이전 빌드(26.1229.5)와 비교
- **YouTube Music 응답/검색/다음 곡 (PASS → WARN)**
  - 홈 선반 6개, 카드 71개 → 0개. 노래 행 19개 → 0개. 다음 곡 50곡 → 3곡.
  - 26.1228.1에서도 WARN이었으므로 빌드에 따라 오락가락하는 셈이고, 계정 쪽 원인일 가능성이 큽니다. 위에서 말한 멤버십이 가장 유력합니다.
  - 그 사이 커밋 중 YouTube Music을 건드린 것은 없어서, 커밋 원인으로는 볼 수 없습니다.
  - 확인할 것: 두 실행 시점의 멤버십 상태.
- **공유 영상 만들기 시간**
  - 가사 세 줄 영상: 4.8초 → 19.2초. 곡 공유 영상: 1.2초 → 4.7초. 단계별로 약 4배씩 고르게 느려졌습니다.
  - 이번 실행은 thermal severe 상태였습니다. 리포트도 "HOT: 다른 기록과 견주지 말 것"이라고 적고 있습니다.
  - 앱은 시작한 지 480초였고, 직전에 강제 종료와 메모리 부족 종료가 있었습니다. 빌드 종류도 다릅니다(fast 대 release).
  - 발열 탓으로 보이며, 빌드 탓인지는 이것만으로 알 수 없습니다.
  - 확인할 것: 기기를 식힌 뒤 같은 조건에서 다시 측정.
- **models: a drawn Korean line (611 ms → 90.0초, SKIP)**
  - 다른 읽기가 진행 중이어서 기다리다 끝난 것이지, 느려진 것이 아닙니다.
  - 확인할 것: 읽기가 없을 때 다시 실행.
- **lyric video reading (INFO → WARN)**: 곡이 다르고, 이전에는 Wi-Fi 대기로 아예 검색하지 않았습니다. 빌드와는 관계없어 보입니다.
- **in-app player (INFO → WARN)**: 이번에만 다른 Siren 플레이어가 켜져 있었습니다. 구성 차이이지 빌드 차이가 아닙니다.
- **새 검사**: '唱' 경고는 이번 리포트에 처음 들어온 검사라 악화로 볼 근거가 없습니다.

## 이전 빌드와 비교 (26.1229.5 → 27.0102.1)

나빠진 것 8개

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| playback / in-app player | INFO → WARN | page worst stand-still 0 ms, stalls 0, other Siren players: none | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/d987 (playing) |  |
| youtube music / up-next: songs with their videos | PASS → WARN | signed in: 50 songs, 43 with a video, 43 with a table of its parts (at most 1 parts) | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 26.1228.1에서도 WARN |
| youtube music / YouTube Music answers | PASS → WARN | account taken: home 6 shelves read of 6 sent, 71 cards, 10 chips, 0 moods, a next page; explore 7 shelves rea… | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read… | 26.1228.1에서도 WARN |
| youtube music / search answer: rows as they came | PASS → WARN | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top SONG, songs 33, videos 0, artists 5, albums… | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 0, videos 0, artists 0, albums … | 26.1228.1에서도 WARN |
| lyric video reading / recent readings | INFO → WARN | last: waits for Wi-Fi (0 of 5 found) | last: no video last time (kept 14 days) (0 of 5 found) |  |
| player / moving share picture: a film of three lyric lines | 오래 걸림 | 4.8초 | 19.2초 |  |
| player / song share film: the playing song with its clip | 오래 걸림 | 1.2초 | 4.7초 |  |
| lyric video reading / models: a drawn Korean line | 오래 걸림 | 611 ms | 90.0초 |  |

이전 리포트에 없던 검사의 경고 1개 (이번 빌드에서 나빠졌는지는 알 수 없음)

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| youtube music / ordinary YouTube: official audio of '唱' | 새 검사, WARN | 검사가 없었음 | none of 19 rows is the song |  |

이번에 확인하지 못한 것: youtube music / signed-in player (InnerTubeX), lyric video reading / models: a drawn Korean line, transitions / 1. landscape, transitions / 1. landscape: player · cover, transitions / 1. landscape: player · lyrics, transitions / 2. portrait, transitions / 2. portrait: player · cover, transitions / 2. portrait: player · lyrics, transitions / 3. unfolded, transitions / 3. unfolded: split · cover, transitions / 3. unfolded: split · lyrics, transitions / 4. landscape 외 10개

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/d987 (playing) |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 796 |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 839 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 0, videos 0, artists 0, albums 1, playlists 2; plain: 1 card, shelves [], | 2510 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 686 |
| WARN | lyric video reading | recent readings | last: no video last time (kept 14 days) (0 of 5 found) |  |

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
<td align="center" valign="top"><a href="shots/t6_cover.jpg"><img src="shots/t6_cover.jpg" width="260"></a><br><code>t6_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t6_lyrics.jpg"><img src="shots/t6_lyrics.jpg" width="260"></a><br><code>t6_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t7_cover.jpg"><img src="shots/t7_cover.jpg" width="260"></a><br><code>t7_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t7_lyrics.jpg"><img src="shots/t7_lyrics.jpg" width="260"></a><br><code>t7_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t8_cover.jpg"><img src="shots/t8_cover.jpg" width="260"></a><br><code>t8_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t8_lyrics.jpg"><img src="shots/t8_lyrics.jpg" width="260"></a><br><code>t8_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
