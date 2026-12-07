# Self test next-0.0.14 · SM-F956N · Android 17

**0 fail · 0 warn · 15 pass · 2 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0건, 경고 0건, 통과 15건, 건너뜀 2건으로 이번 자가 테스트는 문제없이 끝났습니다(SM-F956N, Android 17, 0.0.14 debug).

FAIL이나 WARN 항목은 없습니다. 참고할 만한 건너뜀 항목과 정보성 기록만 정리합니다.

- **건너뜀 (로그인 안 됨):** Spotify 웹 플레이어 라이브러리와 Apple Music 웹 플레이어 로그인 유지 검사는 각각 웹 플레이어 미로그인, Apple Music 미사용 때문에 실행되지 않았습니다. 이 경로를 검증하려면 해당 기기에서 로그인한 뒤 다시 돌려 보세요.
- **Spotify 웹 플레이어 폴백:** 상태는 PASS지만 이번 실행에서 응답 3회 중 2회가 실패했습니다. 미로그인 상태와 관련이 있을 수 있으니 실패한 요청이 무엇이었는지 로그로 확인해 보세요.
- **거부된 Spotify 경로:** artist top-tracks와 Spotify 생성 플레이리스트 2개가 거부 목록에 올라 7일간 요청하지 않습니다. 이 앱 클라이언트 ID로는 접근이 막힌 엔드포인트일 가능성이 높으니 의도된 처리인지 확인하면 됩니다.
- **종료 기록:** 지난 24시간 동안 크래시와 ANR은 없었습니다. 종료 기록은 모두 사용자 종료, 강제 종료, 패키지 업데이트에 의한 것이라 문제로 보이지 않습니다.


## 스크린샷 (7)

<table>
<tr>
<td align="center" valign="top"><a href="shots/turn_1_landscape.jpg"><img src="shots/turn_1_landscape.jpg" width="260"></a><br><code>turn_1_landscape.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_2_portrait.jpg"><img src="shots/turn_2_portrait.jpg" width="260"></a><br><code>turn_2_portrait.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_3_folded.jpg"><img src="shots/turn_3_folded.jpg" width="260"></a><br><code>turn_3_folded.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/turn_4_landscape.jpg"><img src="shots/turn_4_landscape.jpg" width="260"></a><br><code>turn_4_landscape.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_5_portrait.jpg"><img src="shots/turn_5_portrait.jpg" width="260"></a><br><code>turn_5_portrait.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_6_unfolded.jpg"><img src="shots/turn_6_unfolded.jpg" width="260"></a><br><code>turn_6_unfolded.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
