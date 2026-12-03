**전체 결과:** 12 FAIL · 11 WARN · 56 PASS · 1 SKIP (SM-F956N, 0.11.0 debug). 레이아웃 문제와 백그라운드 CPU 과다 사용이 핵심입니다.

- **full·lyrics 스트립 위치 (FAIL 5건: player, 전환 2·6·8):** 750dp 폭 full 가사 화면에서 strip이 미리보기 위치(가운데 375dp)를 따르지 않고 왼쪽 커버 열(8dp)로 붙습니다. twoCol=false인데 가사 모드에서만 커버를 반쪽으로 줄이는 분기를 확인하세요. strip 좌표가 previewStrip이 아니라 plateau를 따라가는 것으로 보입니다.
- **가사 모드 plateau 폭 ≠ 커버 폭 (FAIL 3건: 전환 1·4·7):** twoCol 가로 화면에서 plateau 폭이 커버와 다릅니다(398/436, 297/261, 252/295dp). 4·7번은 plateau가 strip 높이로 내려와 있습니다. 가사 모드의 plateau 크기 계산이 커버 크기가 아니라 다른 기준을 쓰는지 확인하세요.
- **전환 1 split·cover (FAIL):** plateau가 커버보다 438dp 왼쪽에 있습니다. 회전 직후 column 값(1085px~)이 art(2188px~)와 맞지 않으니, 회전 후 오래된 레이아웃 값이 남는지 확인하세요.
- **가사 모드 커버 비율 (WARN 2건: 전환 2·5):** 열 폭이 186/196dp로 절반 크기인데 twoCol=true로 표시됩니다. 접기·회전 후 twoCol 플래그가 갱신되지 않는 것으로 의심됩니다.
- **하단 바 중앙 정렬 (WARN 6건: 750dp 화면 5곳, 960dp 가로 1곳):** tablet=false인 넓은 창에서 탭 바가 왼쪽 절반에, 뮤직 바가 오른쪽에 나란히 놓입니다. 의도된 배치라면 검사 기준을 고치고, 아니라면 넓은 창의 tablet 판정을 확인하세요.
- **백그라운드 CPU (FAIL):** 백그라운드 1분 동안 CPU 83초를 썼고, 이 중 siren-blur가 61.6초입니다. 화면이 보이지 않을 때 블러·미러(siren-mirror-di) 렌더링을 멈추는지 확인하세요.
- **Spotify 라이브러리 (FAIL):** 웹 플레이어의 liked·playlists·albums·artists가 모두 응답 없음(128초)입니다. libraryV3·fetchLibraryTracks 요청이나 토큰을 확인하세요.
- **Spotify 쿼터 (WARN, /me는 SKIP):** 일일 쿼터를 모두 써서 약 6시간 대기 중입니다. 오늘 API 요청 566건의 출처를 점검하세요.
- **영상 OCR (FAIL 2건):** YouTube 페이지 시청은 40초 동안 0프레임, 다운로드는 HTTP 403입니다. IOS 클라이언트 스트림 URL에 PO 토큰이나 헤더가 필요해진 것으로 보입니다.
- **YouTube 가사 (WARN):** 4곡 모두 실패했습니다. 업로더 자막이 없고, 자막 응답이 비어 있으며 proof token을 요구합니다.
- **Google 검색 (WARN):** 페이지는 받지만 결과 링크를 0개로 파싱합니다. 결과 링크가 `/goto?url=` 형식으로 바뀐 듯하니 파서를 확인하세요.

보고서가 잘려 있어 마지막 FAIL 항목(영상 OCR) 세부 내용 일부가 빠져 있습니다.
