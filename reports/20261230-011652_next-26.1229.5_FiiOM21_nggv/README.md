# Self test next-26.1229.5 · FiiO M21 · Android 13

**2 fail · 6 warn · 16 pass · 17 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** FAIL 2, WARN 6, PASS 16, SKIP 17 (Siren Next 26.1229.5, FiiO M21, Android 13). 대부분 Spotify 미설정, YouTube Music 로그아웃, 재생 중인 곡 없음 상태에서 나온 결과로 보입니다.

**Spotify (FAIL 2)**
- 이 기기에는 Client ID가 입력된 적이 없고 Spotify에 로그인되어 있지 않습니다.
- **웹 플레이어 폴백(앨범):** 30초 만에 응답 없이 끝났고 `usable=false`로 기록됐습니다. 그런데 sign-in 상세에는 `usable true`로 나와 서로 맞지 않습니다. 로그인 없이도 이 경로가 동작해야 하는지, 시간 초과 원인이 네트워크인지 WebView(101.0.4951.61, 꽤 오래된 버전)인지 확인이 필요합니다.
- **미리듣기 클립:** 주소가 `null`입니다. Spotify 미설정 때문인지, 웹 플레이어 실패의 연쇄 결과인지는 보고서만으로는 불분명합니다. 웹 플레이어 폴백을 먼저 고친 뒤 다시 확인하세요.

**YouTube Music (WARN 4: 다음 곡, InnerTubeX, 응답, 검색)**
- `youtube sign-in: none` 상태로, 아무도 로그인하지 않았습니다. 따라서 멤버십 여부는 이 보고서로 판단할 수 없습니다.
- 홈, 신곡, 차트, 둘러보기, 무드 페이지가 모두 HTTP 200에 2 KB 크기의 message 하나만 담긴 빈 페이지입니다. 한국에서 로그인하지 않았을 때 나타나는 전형적인 모습입니다.
- 검색 결과에는 앨범, 플레이리스트, 채널 행만 있고 songs 필터 결과는 0행입니다. 앨범 페이지의 곡은 `GREY_OUT`에 `play none` 상태입니다.
- 다음 곡 목록의 영상 0개, InnerTubeX 128 kbps 제한, PO 토큰 미시작도 모두 로그아웃 상태와 맞아떨어집니다.
- 다음 단계: 로그인한 뒤 다시 측정하세요. 로그인이 받아들여졌는데도 같은 결과라면 유료 멤버십이 없는 쪽이 더 유력합니다.

**기타 WARN**
- **재생 상태:** 재생 중인 곡이 없어서 생긴 경고로, 문제 아님. 곡을 재생한 상태로 다시 돌리면 SKIP된 플레이어 및 가사 항목도 함께 확인할 수 있습니다.
- **가사 영상 OCR 모델:** 3개 모두 아직 다운로드 전입니다. 첫 사용 시 받는 방식이고 고정 주소가 HTTP 206으로 응답했으니 정상으로 보입니다.

참고로 일부 상세 섹션(apple motion, 뮤직비디오 화질)은 보고서 안에서 잘려 있지만, FAIL이나 WARN 항목과는 관련이 없습니다.


## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | state and output | nothing playing |  |
| FAIL | spotify | web player fallback (an album) | no answer from the web player (usable=false) | 30002 |
| FAIL | spotify | preview clip (a song's public 30 seconds) | no address: null |  |
| WARN | youtube music | up-next: songs with their videos | signed out: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 707 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| WARN | youtube music | YouTube Music answers | signed out: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 690 |
| WARN | youtube music | search answer: rows as they came | signed out: 0 song rows of 'BLOODY STREAM Coda'; last search: none yet | 1277 |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 766 |

## 스크린샷 (1)

<table>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
