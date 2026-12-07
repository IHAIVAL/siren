# Self test next-2.0.0 · SM-F956N · Android 17

**0 fail · 1 warn · 24 pass · 3 skipped** · [report.md](report.md) · [report.json](report.json)

## 요약

**전체 결과:** 실패 0, 경고 1, 통과 24, 건너뜀 3으로 전반적으로 정상입니다. 보고서는 끝까지 잘리지 않았습니다.

- **WARN · spotify · canvas (응답은 왔으나 클립 없음)**
  - 웹 플레이어는 로그인된 상태로 정상 응답했고, probe 결과도 `ok none`입니다.
  - 따라서 현재 곡(Vaundy - 常熱)에 Canvas 영상이 원래 없을 가능성이 높습니다. 기록상으로도 클립 있음 64건, 없음 293건이라 "없음"은 흔한 결과입니다.
  - 다만 마지막으로 건너뛴 항목의 사유가 `download failed`입니다. 클립이 있는 곡에서 canvaz.scdn.co 다운로드가 실패한 적이 있다는 뜻입니다.
  - **다음 확인:**
    - Canvas가 있는 것으로 알려진 곡으로 다시 테스트해 클립이 뜨는지 봅니다.
    - 다운로드 실패 로그에서 HTTP 상태, 타임아웃, Wi-Fi 조건 설정의 영향 여부를 확인합니다.
    - 실패가 반복되는지 재시도 동작과 함께 점검합니다.

## FAIL · WARN

| | section | check | result | ms |
|---|---|---|---|---|
| WARN | spotify | canvas | answered, no clip | 266 |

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
