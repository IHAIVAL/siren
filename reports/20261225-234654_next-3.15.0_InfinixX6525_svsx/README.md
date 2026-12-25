# Self test next-3.15.0 · Infinix X6525 · Android 13

**0 fail · 4 warn · 15 pass · 14 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**결과:** 실패 0건, 경고 4건, 통과 15건, 건너뜀 14건입니다. 경고는 모두 미사용·미로그인 상태 때문으로 보이며, 실제 고장 신호는 없습니다. 재생 중인 곡이 없어 커버, 가사, 트랜지션 항목은 검사되지 않았습니다.

**재생 및 Spotify (곡 없음, 로그인 없음)**
- WARN playback · state and output: 재생 중인 곡이 없어서 생긴 경고입니다. 곡을 재생한 상태에서 다시 돌리면 출력 경로와 커버·가사 항목까지 함께 확인됩니다.
- WARN spotify · canvas: 페이지는 응답했지만 클립이 없었습니다. 웹 플레이어 미로그인에 재생 곡도 없어 Canvas를 실제로 요청한 기록이 0건이므로 정상 범위로 보입니다. 로그인하고 Canvas가 있는 곡을 재생한 뒤 다시 확인해 보세요.

**YouTube Music**
- WARN signed-in player (InnerTubeX): 로그아웃 상태라 128 kbps만 받을 수 있고, PO 토큰 생성도 시작되지 않았습니다. 로그인 후 토큰이 실제로 만들어지는지 확인해 보세요.
- 참고 (PASS 항목이지만 확인 권장): ANDROID_VR 1.65.10에서 dQw4w9WgXcQ의 1 MB 이후 구간이 HTTP 403을 반환했습니다. 또 일부 클라이언트(1.43.32, 1.62.27 등)에서 LOGIN_REQUIRED(봇 확인)가 나왔습니다. 지금은 다른 클라이언트로 폴백되어 통과했지만, 클라이언트 우선순위를 점검해 두는 것이 좋겠습니다.

**가사 영상 인식**
- WARN models: OCR 모델 3개(det_v3, rec_ko_v5, dict)가 아직 다운로드되지 않았습니다. 첫 인식 때 받도록 설계된 동작이고 CDN도 HTTP 206으로 응답했으니 정상입니다. 한 번 인식을 실행한 뒤 다운로드와 한국어 줄 인식 테스트를 재확인하세요.

**기타:** 첫 프레임까지 3.05초가 걸렸습니다. 릴리스 빌드라 프레임 데이터가 없으므로, 기기 사양에 비해 느린지 따로 비교해 볼 만합니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | state and output | nothing playing |  |
| WARN | spotify | canvas | answered, no clip | 312 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1052 |

## 스크린샷 (1)

<table>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
