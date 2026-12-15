# Self test next-2.11.0 · SM-X826N · Android 17

**1 fail · 6 warn · 38 pass · 2 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과: 1 FAIL, 6 WARN, 38 PASS, 2 SKIP. 리포트는 끝까지 온전합니다.**

**FAIL: YouTube Music 스트림 (lpa-OXAukNg, 재생 중인 곡)**
- ANDROID_VR 1.65.10과 IOS 20.10.4는 포맷을 받았지만, 첫 range 요청이 둘 다 HTTP 302로 끝나 바이트를 받지 못했습니다. ANDROID_VR 1.43.32는 LOGIN_REQUIRED(봇 확인)를 받았습니다.
- 실제 재생은 로그인된 InnerTubeX(WEB_REMIX__nopo)로 정상 시작되었습니다. 따라서 앱 재생 경로보다는 셀프 테스트의 range fetch가 리다이렉트를 따라가지 않는 문제일 가능성이 큽니다.
- 다음 확인: 302의 Location 대상, 테스트 HTTP 클라이언트의 리다이렉트 처리, 이 곡만 그런지 여부.
- 참고로 dQw4w9WgXcQ에서도 ANDROID_VR 1.65.10은 1 MB 이후 403이 나왔습니다. 이 클라이언트 자체도 함께 봐야 합니다.

**WARN: 분할 레이아웃 커버의 왼쪽 미러 경계선 (transitions 2. landscape, 4. whole screen)**
- 두 항목의 수치가 같습니다(left across 213.0, around 2.5). 전환 문제가 아니라 TABLET_SPLIT의 "커버 + 옆 plateau" 배치에서 재현되는 문제로 보입니다.
- 이 배치에서는 커버가 x=417.5로 페이지 열 바로 옆에 놓입니다. 이 왼쪽 가장자리에서 미러나 melt(12)가 제대로 이어지지 않는 것으로 추정됩니다.
- 다음 확인: shots/t2_cover.jpg, t4_cover.jpg 비교, 그리고 PASS였던 round split cover(커버가 오른쪽 끝)와의 차이.

**WARN: 인앱 플레이어 정지 1회 (1005 ms)**
- 임계값 1000 ms를 간신히 넘은 단발성 정지이고, 최근 heartbeat 간격은 약 250 ms로 정상입니다.
- 같은 계정에서 Computer/e9ef, ad14가 재생 중이라 Connect 전환(yieldToOther) 무렵에 생긴 것으로 보입니다.
- 다음 확인: 정지 시점과 Connect 응답 로그 대조.

**WARN: 콘텐츠 없음 (대부분 예상된 동작)**
- **Canvas 클립 없음:** 현재 곡이 YTM 곡이라 대응하는 Spotify 곡이 없어 건너뛴 것입니다. 정상 동작입니다.
- **가사 없음:** 커버곡(奏의 怪獣の花唄)이라 QQ Music 후보 8개가 모두 다른 아티스트(メガテラ・ゼロ 등)이고 synced도 없습니다. 커버곡일 때 원곡(Vaundy)으로 다시 검색하는 매칭 로직을 검토해 보세요.
- **가사 영상 OCR 모델 미다운로드(3개):** 첫 읽기 때 받도록 되어 있고, 현재 읽기는 "충전 대기" 설정 때문에 보류 중입니다. 호스트는 응답(206)하므로 충전 중에 다시 돌려 보면 됩니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | in-app player | page worst stand-still 1005 ms, stalls 1, other Siren players: Computer/ad14, Computer/e9ef (playing) |  |
| WARN | spotify | canvas | answered, no clip | 181 |
| FAIL | youtube music | stream: video lpa-OXAukNg (playing) | the bytes were refused | 772 |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 819 |
| WARN | transitions | 2. landscape: split · cover | a hard line where the mirror meets the cover |  |
| WARN | transitions | 4. whole screen: split · cover | a hard line where the mirror meets the cover |  |

## 스크린샷 (16)

<table>
<tr>
<td align="center" valign="top"><a href="shots/r1_pages.jpg"><img src="shots/r1_pages.jpg" width="260"></a><br><code>r1_pages.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_cover.jpg"><img src="shots/r2_cover.jpg" width="260"></a><br><code>r2_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_lyrics.jpg"><img src="shots/r2_lyrics.jpg" width="260"></a><br><code>r2_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/r2_queue.jpg"><img src="shots/r2_queue.jpg" width="260"></a><br><code>r2_queue.jpg</code></td>
<td align="center" valign="top"><a href="shots/r2_song_info.jpg"><img src="shots/r2_song_info.jpg" width="260"></a><br><code>r2_song_info.jpg</code></td>
<td align="center" valign="top"><a href="shots/r3_cover.jpg"><img src="shots/r3_cover.jpg" width="260"></a><br><code>r3_cover.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/r3_lyrics.jpg"><img src="shots/r3_lyrics.jpg" width="260"></a><br><code>r3_lyrics.jpg</code></td>
<td align="center" valign="top"><a href="shots/t1_cover.jpg"><img src="shots/t1_cover.jpg" width="260"></a><br><code>t1_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t1_lyrics.jpg"><img src="shots/t1_lyrics.jpg" width="260"></a><br><code>t1_lyrics.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/t2_cover.jpg"><img src="shots/t2_cover.jpg" width="260"></a><br><code>t2_cover.jpg</code></td>
<td align="center" valign="top"><a href="shots/t2_lyrics.jpg"><img src="shots/t2_lyrics.jpg" width="260"></a><br><code>t2_lyrics.jpg</code></td>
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
