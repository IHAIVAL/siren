# Self test next-26.1229.5 · SM-X826N · Android 17

**1 fail · 3 warn · 51 pass · 2 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 1 FAIL · 3 WARN · 51 PASS · 2 SKIP. 크래시와 ANR은 없습니다. 일부 세부 항목은 리포트에서 잘려 있습니다(`… more characters`).

- **FAIL · 플레이어 큐(TABLET_WIDE):** "the queue did not come up: open"이라고만 나옵니다. 큐를 여는 동작 자체가 안 된 것인지, 열렸는데 감지되지 않은 것인지는 이 문구로 알 수 없습니다. 레이아웃 값을 보면 sheet=0.0이고 sheet 좌표도 cover 상태와 똑같아서, 화면상 큐 시트가 올라오지 않은 것으로 보입니다. `shots/r2_queue.jpg`를 확인하고, 넓은 태블릿 화면에서 큐를 여는 경로가 붙어 있는지 점검하세요.
- **WARN · 일반 YouTube '唱' 공식 오디오:** 19개 행 중 공식이 9개인데, 정작 곡으로 고른 행은 없습니다. 상위 결과 제목이 'Show（唱）'처럼 영문 제목과 병기된 형태라 매칭 규칙이 이를 놓쳤을 가능성이 있습니다. 공식 Topic 행이 실제로 있었는지와 별칭 제목 처리 방식을 확인하세요.
- **WARN · 가사 "still looking":** 같은 곡(呼吸のように)에 대해 제공자 5곳에서 후보 34개가 나왔고, Apple Music의 synced 가사가 best로 잡혀 있습니다. 그런데 재생 상태는 297 s 곡의 2 s 지점이고, 폴백은 '走馬灯'을 가리킵니다. 테스트 도중 곡이 바뀐 시점에 걸린 것으로 보입니다. 곡을 고정한 상태에서 다시 돌려 보세요.
- **WARN · 가사 영상 읽기 0/5:**
  - 세 곡은 "한글 자막" 검색 결과에 가사 영상이 아예 없었습니다.
  - Hitsujibungaku 'Sugar'는 Maroon 5 'Sugar' 영상을 집어 엉뚱한 곡과 맞추려 했습니다. 동명곡을 거르는 로직을 보세요.
  - ANDROID_VR는 LOGIN_REQUIRED, 다운로드는 403이었지만, 웹 페이지 프레임으로 우회해 읽기는 됐습니다.
  - 이 기록들은 14:59~15:45의 것이라 이번 빌드에서 나온 것인지 확인이 필요합니다.

### 이전 빌드(26.1227.1)와 비교
- **가사 now playing (PASS → WARN):** 위에서 설명한 곡 전환 시점 문제로 보이며, 빌드 탓으로 보기는 어렵습니다. 재생 곡도 다릅니다(AIZO → 呼吸のように).
- **프레임 p99 (40.5 → 81 ms):** 이번 측정은 2,214프레임으로, 이전의 44,602프레임에 비해 표본이 아주 적습니다.
  - 50 ms 넘는 프레임은 모두 창이 뜬 직후(page.rows, page.wash)에 몰려 있습니다.
  - 나머지 지표는 오히려 좋아졌습니다(느린 프레임 2.0% → 0.3%, p95 27.5 → 20.0).
  - 레이아웃도 tablet_split → tablet_wide로 달라졌습니다.
  - 이것만으로는 원인을 판단할 수 없습니다. 같은 화면에서 더 오래 측정해 다시 비교하세요.
- **apple ttml 호스트 지연 (142 → 854 ms):** 거의 전부 lyrics-api.binimum.org 쪽 증가입니다(87 → 780 ms). lrc.red는 55 → 73 ms로 비슷합니다. 외부 서버나 네트워크 사정일 가능성이 크고, 관련 커밋은 보이지 않습니다. 재측정으로 확인하세요.
- **새로 생긴 검사:** 큐 FAIL과 '唱' WARN은 이번 리포트에 처음 들어간 검사라, 이전 빌드보다 나빠졌다는 근거는 없습니다.
- **사라진 split 라운드 검사:** 2c61e29에서 넓은 태블릿의 split 테스트를 뺀 데 따른 것으로, 겉으로만 달라 보이는 차이입니다.

## 이전 빌드와 비교 (26.1227.1 → 26.1229.5)

나빠진 것 3개

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| lyrics / now playing: what was found | PASS → WARN | Web · Apple Music (lrc.red): 70 lines synced, 65 translated | still looking |  |
| device / speed | 프레임 p99 | 40.5 ms | 81 ms |  |
| lyrics / apple ttml hosts | 오래 걸림 | 142 ms | 854 ms |  |

이전 리포트에 없던 검사의 경고 2개 (이번 빌드에서 나빠졌는지는 알 수 없음)

| 검사 | 달라진 것 | 이전 | 지금 | 참고 |
|---|---|---|---|---|
| player / round · player · queue | 새 검사, FAIL | 검사가 없었음 | the queue did not come up: open |  |
| youtube music / ordinary YouTube: official audio of '唱' | 새 검사, WARN | 검사가 없었음 | none of 19 rows is the song |  |

이번에 확인하지 못한 것: player / song share film: the playing song with its clip, transitions / 2. landscape, player / round · split · cover, player / round · split · lyrics, player / round · split · lyrics, controls gone, player / round · split · queue, player / round · split · song info, player / round · full · cover, player / round · full · lyrics, lyric video reading / player API: video TS4_gxBBhAE, transitions / 2. landscape: split · cover, transitions / 2. landscape: split · lyrics 외 4개

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| FAIL | player | round · player · queue | the queue did not come up: open |  |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 601 |
| WARN | lyrics | now playing: what was found | still looking |  |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 5 found) |  |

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
<td align="center" valign="top"><a href="shots/t3_cover.jpg"><img src="shots/t3_cover.jpg" width="260"></a><br><code>t3_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t3_lyrics.jpg"><img src="shots/t3_lyrics.jpg" width="260"></a><br><code>t3_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t4_cover.jpg"><img src="shots/t4_cover.jpg" width="260"></a><br><code>t4_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t4_lyrics.jpg"><img src="shots/t4_lyrics.jpg" width="260"></a><br><code>t4_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
