**결과:** 1 FAIL · 2 WARN · 42 PASS · 1 SKIP. 실제 재생과 레이아웃은 정상이고, 문제는 YouTube Music 비로그인 스트림 경로와 "지금 재생 중인 곡" 판정에 몰려 있습니다.

**YouTube Music 스트림 (FAIL)**
- `ci2lGX16f7Y`에서 ANDROID_VR 1.65.10과 IOS 20.10.4는 첫 range만 받고, 1 MB를 넘으면 HTTP 403이 납니다. ANDROID_VR 1.43.32는 LOGIN_REQUIRED(봇 확인)로 포맷을 하나도 받지 못했습니다.
- 실제 재생은 로그인된 InnerTubeX(WEB_REMIX)로 하고 있고, 이 곡도 1 MB 이후 range가 정상으로 왔습니다. 그래서 지금 당장 곡이 끊기지는 않았을 가능성이 큽니다. 다만 폴백 경로는 이 곡에서 약 1분 뒤 끊깁니다.
- ANDROID_VR 1.65.10은 PASS인 `dQw4w9WgXcQ`에서도 1 MB 이후 403이 났습니다. 이 클라이언트는 영상과 관계없이 막힌 것으로 보입니다.
- 확인할 것: PO 토큰이 한 번도 발급되지 않았습니다(minted 0). PO 토큰 적용 여부, 폴백 클라이언트 순서, 클라이언트 버전 갱신을 점검하세요.

**재생 중인 곡 판정 (WARN·SKIP, 서로 관련 있음)**
- 가사 WARN은 "still looking"입니다. 그런데 providers 항목에서는 LRCLIB의 동기화 가사가 이미 최선 후보로 선택돼 있습니다(223 s, 곡 길이 227 s). 후보 선택 결과가 now-playing 상태에 반영되지 않은 것으로 보입니다.
- SKIP "what the playing song is"는 YTM이 곡 정보를 주지 않아 unknown입니다.
- 테스트 직전(-0s)에 `z3GuB-0MRQE`로 곡이 바뀌었는데, FAIL 항목은 `ci2lGX16f7Y`를 "playing"으로 표시합니다. 곡 전환 시점의 경쟁 상태로 now-playing 정보가 늦게 갱신됐을 수 있습니다. 곡 변경 이벤트와 가사 확정 흐름을 확인하세요.

**Spotify Canvas (WARN)**
- 결과는 "answered, no clip"입니다. 지금 곡은 YTM 곡이고 대응하는 Spotify 곡이 없어서("no Spotify song for this YouTube Music song") 클립이 없는 게 정상입니다.
- 이런 경우는 WARN 대신 INFO로 낮추는 게 맞아 보입니다.
