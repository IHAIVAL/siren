# Self test next-3.15.0 · Infinix X6525 · Android 13

**0 fail · 4 warn · 15 pass · 14 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 4, 통과 15, 건너뜀 14입니다. 경고는 모두 재생 중인 곡이 없거나 로그인하지 않은 상태 때문으로 보이며, 실제 고장 징후는 없습니다.

**재생 상태와 Spotify 관련 경고**
- `playback · state and output`: 테스트 시점에 재생 중인 곡이 없어서 생긴 경고입니다. 출력 경로(폰 스피커, 48 kHz)는 정상입니다. 곡을 재생한 뒤 다시 실행하면 이 항목과 함께 건너뛴 커버·가사 항목도 확인할 수 있습니다.
- `spotify · canvas`: 응답은 정상(ok)이지만 클립이 없습니다. Spotify Client ID가 없고 웹 로그인도 안 된 상태라 질의한 곡에 Canvas가 없었을 가능성이 큽니다. 로그인 후 Canvas가 있는 곡으로 다시 확인해 보세요.

**YouTube Music 로그인 관련 경고**
- `signed-in player (InnerTubeX)`: 로그아웃 상태여서 128 kbps만 가능하고, PO 토큰은 시작되지 않았습니다. 고음질이 필요하면 로그인 후 PO 토큰 생성 여부를 확인하세요.
- 경고는 아니지만 참고할 점이 있습니다.
  - dQw4w9WgXcQ: ANDROID_VR 1.65.10에서 1 MB 이후 구간 요청이 HTTP 403을 받았습니다.
  - jNQXAC9IVRw: ANDROID_VR 1.43.32와 1.62.27이 LOGIN_REQUIRED(봇 확인)를 받았습니다.
  - 대체 클라이언트 덕분에 통과했지만, 클라이언트 선택 순서를 점검해 둘 만합니다.

**가사 영상 인식 모델 경고**
- `lyric video reading · models`: OCR 모델 3개가 아직 다운로드되지 않았습니다. 첫 인식 때 받도록 설계된 동작이고, CDN 응답(HTTP 206)도 정상이므로 문제는 아닙니다. 실제로 한 번 인식을 실행해 다운로드와 한국어 줄 인식을 확인하세요.

보고서는 잘리지 않고 끝까지 있습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | playback | state and output | nothing playing |  |
| WARN | spotify | canvas | answered, no clip | 149 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 328 |

## 스크린샷 (1)

<table>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
