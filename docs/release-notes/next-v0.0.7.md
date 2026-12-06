## Siren 0.0.7 (지인 배포용 알파)

폴드·태블릿용 음악 앱 Siren의 첫 알파입니다. 새로 다시 만든 앱(Siren Next)의 첫 공개판이고, 아는 분들께만 돌리는 시험판이라 버그가 있을 수 있습니다.

### 설치
1. 아래 `siren-0.0.7.apk`를 받아 엽니다. 처음이면 브라우저(또는 파일 앱)에 "알 수 없는 앱 설치"를 허용해 주세요.
2. 예전에 받은 시험용 Siren(0.20.0 등 "Siren"이라는 이름의 앱)이 깔려 있으면 먼저 지워야 설치됩니다. 서명 키가 다릅니다.
3. 다음 알파부터는 앱이 새 버전을 알려 주고 그대로 덮어 설치됩니다(계정 팝업 또는 설정의 "업데이트 확인").

### 처음 한 번: 내 Spotify 개발자 앱 만들기 (5분)
Siren은 각자 만든 Spotify 개발자 앱의 Client ID로 Spotify에 연결합니다. **한 사람당 하나씩** 만들어 주세요. 같은 Client ID를 여럿이 쓰면 하루 요청 한도를 나눠 쓰게 되어 금방 막힙니다.
앱의 설정 > Spotify 계정 > 개발자 앱 아래에 같은 순서가 적혀 있습니다.

1. [Spotify 개발자 대시보드](https://developer.spotify.com/dashboard)를 열고, Siren에서 쓸 Spotify 계정으로 로그인합니다. 처음이면 이메일 인증과 개발자 약관 동의를 하라고 나옵니다.
2. **Create app**을 누릅니다.
   - App name, App description: 아무거나 (예: Siren)
   - Redirect URIs: `sirenmusic://callback` 을 그대로 넣고 **Add** (앱의 설정 화면에서 눌러 복사할 수 있어요)
   - Which API/SDKs: **Web API**와 **Web Playback SDK** 체크
   - 약관 동의 후 **Save**
3. 만든 앱의 Settings에서 **Client ID**(32자리 영문·숫자)를 복사해, Siren의 설정 > Spotify 계정 > 개발자 앱 > Client ID에 붙여 넣습니다. Client Secret은 필요 없습니다.
4. "Spotify 연결"을 누르고 Spotify 로그인 화면에서 동의하면 끝입니다.
   - 앱을 만든 계정과 **다른** Spotify 계정으로 로그인하려면, 먼저 대시보드에서 그 앱의 User Management에 그 계정의 이름과 이메일을 추가하세요.
   - 전곡 재생은 Spotify Premium이 필요합니다.

**안 될 때**
- `INVALID_CLIENT: Invalid redirect URI` → Redirect URI가 정확히 `sirenmusic://callback`인지 확인
- `INVALID_CLIENT: Invalid client` → Client ID를 다시 복사해 붙여 넣기
- 로그인 뒤 "등록되지 않은 사용자"(403) → User Management에 계정 추가
- 곡이 30초만 나오거나 재생이 안 됨 → Premium 계정인지 확인

### 알아 둘 점
- Spotify와 관계없는 비공식 앱입니다.
- 가사 일부는 웹(나무위키, 벅스, Genius, 영상 자막, 블로그)에서 가져옵니다.
- 지원 기기: Android 12 이상.

### 알려진 제한
<!-- 태그를 찍기 전에 0.0.7 최종 상태로 채웁니다 -->
- Spotify 요청 한도에 걸린 동안은 일부 화면이 저장된 정보로만 보이거나 늦게 뜰 수 있습니다.
- 웹 검색으로 가사 찾기는 검색 사이트가 막으면 실패할 수 있습니다. 그럴 땐 가사 메뉴(Aa)의 "가사 직접 연결"을 써 주세요.

### 이번 알파에 들어간 것
<!-- 태그를 찍기 전에 0.0.7 최종 내용으로 채웁니다 -->
