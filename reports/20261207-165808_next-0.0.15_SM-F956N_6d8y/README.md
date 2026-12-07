# Self test next-0.0.15 · SM-F956N · Android 17

**0 fail · 1 warn · 17 pass · 0 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 0 fail · 1 warn · 17 pass · 0 skipped. 35초 동안 실행됐고 리포트는 잘리지 않고 끝까지 있습니다.

**WARN 항목**
- **spotify · canvas (응답은 왔지만 클립 없음)**: 현재 곡 Vaundy - 裸の勇者에 대한 canvas 조회는 성공했지만 클립이 비어 있었습니다(probe: ok none). 이 곡에 Spotify Canvas가 원래 없을 가능성이 가장 큽니다.
  - 기록상 9곡은 클립이 있었고 13곡은 없었습니다. 직전 질의에서는 canvaz.scdn.co 클립을 정상으로 받았습니다. 웹 플레이어 로그인과 페이지 상태도 정상이라 기능 자체의 고장으로 보이지는 않습니다.
  - 다음에 확인할 것:
    - Spotify 공식 앱에서 이 곡에 Canvas가 실제로 나오는지 비교해 보세요.
    - Canvas가 있는데도 none이 나온다면 canvas 쿼리를 의심해야 합니다. 이 쿼리는 아직 `default` 상태이고 `learned`가 아니므로, 쿼리 해시나 응답 파싱이 바뀌었는지 점검하세요.
  - 참고로 웹 플레이어 fallback이 이번 실행에서 4번 실패했습니다(18번 중). 이 실패들이 canvas 요청과 관련이 있는지도 로그에서 함께 보면 좋겠습니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | spotify | canvas | answered, no clip | 218 |

## 스크린샷 (7)

<table>
<tr>
<td align="center" valign="top"><a href="shots/turn_1_landscape.jpg"><img src="shots/turn_1_landscape.jpg" width="260"></a><br><code>turn_1_landscape.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_2_portrait.jpg"><img src="shots/turn_2_portrait.jpg" width="260"></a><br><code>turn_2_portrait.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_3_unfolded.jpg"><img src="shots/turn_3_unfolded.jpg" width="260"></a><br><code>turn_3_unfolded.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/turn_4_landscape.jpg"><img src="shots/turn_4_landscape.jpg" width="260"></a><br><code>turn_4_landscape.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_5_portrait.jpg"><img src="shots/turn_5_portrait.jpg" width="260"></a><br><code>turn_5_portrait.jpg</code></td>
<td align="center" valign="top"><a href="shots/turn_6_folded.jpg"><img src="shots/turn_6_folded.jpg" width="260"></a><br><code>turn_6_folded.jpg</code></td>
</tr>
<tr>
<td align="center" valign="top"><a href="shots/window.jpg"><img src="shots/window.jpg" width="260"></a><br><code>window.jpg</code></td>
</tr>
</table>
