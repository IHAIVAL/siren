# Self test next-26.1228.1 · SM-F956N · Android 17

**1 fail · 7 warn · 47 pass · 7 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 1, 경고 7, 통과 47, 건너뜀 7. 리포트가 일부 잘려 있습니다(device / speed 등 세부 일부와 transitions 2·3 세부 누락).

**YouTube Music 재생**
- **FAIL · fJZrmX9oWj4 스트림:** ANDROID_VR 1.65.10과 IOS 클라이언트가 1MB 이후 HTTP 403을 받았고, ANDROID_VR 1.43.32는 LOGIN_REQUIRED였습니다. 같은 곡을 로그인 InnerTubeX(PO 토큰)로 받으면 정상이고 실제 재생도 그 경로였습니다. 토큰 없는 대체 클라이언트가 Premium 없이 막힌 것으로 보입니다. InnerTubeX가 실패할 때 남는 대체 경로가 없는지 확인해 보세요.
- **WARN · 재생 중 끊긴 스트림:** -_3efa5rC00이 주소를 받은 지 4869초 뒤 0KB에서 HTTP 302를 받았고, 주소를 다시 요청하지 않았습니다. 만료된 주소를 재사용한 것으로 보입니다. 302나 만료 시 주소를 새로 받는 로직을 확인해 보세요.

**YouTube Music 계정·검색**
- **WARN · YTM 응답 / 다음 곡 목록:** 로그인이 "taken by YouTube" 상태이고 갱신 0회입니다. 그래서 홈·탐색 셸프가 0개이고, 다음 곡 3곡 모두 영상이 없습니다. 계정 세션 갱신 흐름을 점검해 보세요.
- **WARN · 'BLOODY STREAM Coda' 검색:** 곡 행이 0개이고, 앨범 안 두 곡 모두 GREY_OUT입니다. 로그아웃 상태에서도 같으므로 앱보다는 KR 지역 카탈로그 문제로 보입니다.
- **WARN · 일반 YouTube '唱':** 상위 결과가 '【Ado】 Show（唱）'인데도 매칭에 실패했습니다. 괄호 안 별칭을 처리하는 제목 매칭 규칙을 확인해 보세요.

**기타**
- **WARN · 스킵 추적:** Spotify 5viPEz…를 기대했는데 ytm:U0TXIXTzJEY가 재생됐습니다. 통합 모드에서 다음 곡을 정하는 경로를 확인해 보세요.
- **WARN · 가사:** 재생 중인 곡이 실제 노래가 아닌 해적판 방지 홍보 영상이라 YouTube 자막만 잡혔고 번역이 없습니다. 후보 중 최선이 KOKIA 곡으로 잘못 잡힌 점만 참고하시면 됩니다.

### 이전 빌드(26.1227.2)와 비교
- **스킵 추적 (INFO → WARN):** 이전 빌드는 스킵을 누른 적이 없어 비교 기준이 없습니다. 다만 스킵 전 버튼 확인과 자체 플레이어 우선 판단을 바꾼 5ce81d6이 의심됩니다. 같은 Spotify 재생목록에서 이전 빌드와 스킵을 반복해 비교하면 확인할 수 있습니다.
- **재생 중 끊긴 스트림 (PASS → WARN):** 이전에는 앱 시작 44초 후, 이번에는 5469초 후 측정했습니다. 오래 켜 둔 탓에 주소가 만료됐을 가능성이 커서 빌드 탓으로 보기 어렵습니다. 이전 빌드도 오래 켜 둔 뒤 같은 상황을 재현해 보세요.
- **시작 시간 (첫 화면 0.42→1.2초, 홈 목록 0.76→1.49초):** 이번에는 모바일 데이터였고 이전에는 Wi-Fi였습니다. 이전 실행은 업데이트 직후였을 수 있고, 이번에는 그 전에 메모리 부족 종료가 여러 번 있었습니다. 맞는 커밋이 없어 이 자료로는 원인을 알 수 없습니다. 같은 네트워크에서 콜드 스타트를 여러 번 측정해 비교해 보세요.
- **Apple 아티스트 아트 (2.6→6.6초)와 YT 영상 확인 (774ms→1.8초):** 전송 속도가 전반적으로 떨어졌습니다(예: IOS 24380→7757 KB/s). 모바일과 Wi-Fi 차이로 보입니다. Apple은 이전 곡이 매칭에 실패해 작업량 자체도 적었습니다. Wi-Fi에서 다시 측정해 보세요.
- **가사 (PASS → WARN):** 곡이 다르기 때문에 생긴 차이일 뿐, 나빠진 것이 아닙니다.

## 이전 빌드와 비교 (26.1227.2 → 26.1228.1)

나빠진 것 7개

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| player / skip trace | INFO → WARN | no ⏭ / ⏮ pressed since the app started | 1 of 1 presses brought another song |  |
| youtube music / last stream that broke while playing | PASS → WARN | none since the app started | video -_3efa5rC00, InnerTubeX WEB_CREATOR__po (signed in), itag 140: HTTP 302 at 0 KB of 1025 KB (0%), addres… |  |
| lyrics / now playing: what was found | PASS → WARN | Web · LyricsPlus (QQ Music): 49 lines synced, 48 translated | YouTube: 36 lines synced, 0 translated (foreign lyrics without Korean lines) |  |
| device / speed | 첫 화면 | 0.42초 | 1.2초 |  |
| device / speed | 홈 목록 | 0.76초 | 1.49초 |  |
| apple / artist art: Apple Music artist page (no sign-in) | 오래 걸림 | 2.6초 | 6.6초 |  |
| youtube music / video picture: a known music video | 오래 걸림 | 774 ms | 1.8초 |  |

이번에 확인하지 못한 것: player / song share film: the playing song with its clip, transitions / 7. split screen, youtube music / stream: video jNQXAC9IVRw, transitions / 1. landscape, transitions / 1. landscape: player · cover, transitions / 1. landscape: player · lyrics, transitions / 2. portrait, transitions / 2. portrait: player · cover, transitions / 2. portrait: player · lyrics, transitions / 4. landscape, transitions / 4. landscape: split · cover, transitions / 4. landscape: split · lyrics 외 5개

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | player | skip trace | 1 of 1 presses brought another song |  |
| FAIL | youtube music | stream: video fJZrmX9oWj4 (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 794 |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 470 |
| WARN | youtube music | last stream that broke while playing | video -_3efa5rC00, InnerTubeX WEB_CREATOR__po (signed in), itag 140: HTTP 302 at 0 KB of 1025 KB (0%), address for IPv4, 4869s after the address was asked, address asked again: no |  |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 914 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 0, videos 0, artists 0, albums 2, playlists 0; plain: 1 card, shelves [], | 1975 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 829 |
| WARN | lyrics | now playing: what was found | YouTube: 36 lines synced, 0 translated (foreign lyrics without Korean lines) |  |

## 스크린샷 (13)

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
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
