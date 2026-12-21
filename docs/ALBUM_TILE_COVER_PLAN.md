# 3.7.0 앨범 페이지에 다른 곡의 커버가 나옴: 원인과 수정 계획

- 기준: `main` @ `c5892e7` (3.7.0). 코드 작업 브랜치는 `main`에서 만듭니다.
- 기기: 폴드 울트라(Fold6) 커버 화면. 자료: 스크린샷 2장(12-21 20:00 KST).
- 사용자 말(12-21 20:01 KST): "버그있다 앨범 이미지 잘못나롬". 확인 질문 "홈의 최근 재생에서 여신 게 맞나요?"에 "ㅇㅇ"(20:08 KST).
- 이 문서는 계획입니다. 코드는 없습니다. 파일·줄 번호는 `c5892e7` 기준입니다(경로는 `next/src/main/kotlin/com/oneuibook/siren/next/` 아래).
- 코드를 읽어 찾은 원인입니다. 테스트나 기기에서 돌려 보지는 않았습니다. 추정은 추정이라고 적었습니다.
- 버전 제안: 3.7.1 (수정만). 정하는 것은 빌드하는 쪽입니다.

## 1. 증상

- 홈 "최근 재생"의 타일로 연 앨범 페이지 "僕らの事にさせて (Prod. Vaundy)"(Jeremy Quartus, 2026, 1곡)의 머리 그림이 Vaundy 공연 사진입니다. 그 사진은 그때 재생 중이던 곡 "hanauranai - DOME TOUR 2026 …"(Vaundy)의 커버입니다(하단 바의 썸네일과 같음).
- 제목, 아티스트, 연도, 곡 목록은 맞습니다. 그림만 틀립니다.
- 그 뒤 이 앨범을 재생하면 플레이어와 "재생 중" 줄은 진짜 커버를 보여 줍니다(두 번째 스크린샷).

## 2. 원인

잘못된 것은 앨범 페이지가 아니라 홈 "최근 재생" 타일에 저장된 그림입니다. 네 군데가 이어져 있습니다.

1. `browse/BrowseModel.kt:415~424` `onState`: 재생 위치(`s.context.uri`)가 `spotify:album:`이면 지금 나오는 곡의 `artUrl`을 그 앨범의 그림으로, 위치에 이름이 없으면 곡의 `t.album`을 그 앨범의 이름으로 `notePlaying`에 넘깁니다. 곡이 그 앨범의 곡인지는 보지 않습니다. 주석은 "only an album's songs carry its picture"라고 가정합니다(2.11.3에서 플레이리스트와 아티스트만 막음).
2. 위치가 앨범인데 곡은 그 앨범 곡이 아닌 경우가 실제로 있습니다.
   - Spotify 자동 재생: 앨범의 마지막 곡 뒤에 이어지는 추천 곡. 플레이어가 알려 주는 위치는 계속 그 앨범입니다(`spotify/SpotifyPlayback.kt:617`은 플레이어가 준 `contextUri`를 그대로 씀). 1곡짜리 싱글은 곧바로 이 상태가 됩니다.
   - 폴백 모드의 YouTube 대체곡: `SirenApp.kt:377~383` `standInOverlay`가 위치를 Spotify 앨범으로 두고 곡은 YouTube 것(제목, 썸네일이 YouTube 것, 앨범 이름 없음)입니다. 이때는 이름이 나중에 채워지면서(`SirenApp.kt:358~364`) 제목은 맞고 그림만 YouTube 썸네일인 타일이 됩니다.
   - Siren 링크로 넘겨받은 목록(`link/Link.kt:543`)과 다른 기기 보기(`link/LinkSessions.kt:128`)도 같은 모양이 될 수 있습니다.
3. `browse/BrowseModel.kt:338~351` `notePlaying`: 맨 앞 타일에 그림이 있으면 그대로 돌아가고(341), 같은 타일이면 `front.image ?: image`(343)라서 한번 들어간 그림은 바뀌지 않습니다. 맨 앞이 아니던 타일이 다시 올라올 때는 새 값으로 통째로 바뀝니다(344). 그래서 전에 맞게 저장된 타일도 자동 재생 곡이 나오는 동안 다시 올라오면 그 곡의 그림으로 덮입니다.
4. `browse/Home.kt:161` `HomeRows.recentPlaces`: 플레이리스트가 아닌 타일은 저장된 이름과 그림이 있으면 Spotify에 묻지 않고 그대로 씁니다(`known("album", …)`은 아티스트 목록만 뒤지므로 앨범에는 늘 null).
5. `browse/Detail.kt:240` `AlbumBody`: `cover = item.bigImage ?: item.image ?: 곡의 그림`. 연 쪽이 넘긴 그림이 먼저라서 앨범 자료를 읽은 뒤에도 틀린 그림이 남습니다.

앨범 페이지를 여는 다른 길은 깨끗합니다: 대기열의 "앨범으로 이동"은 `albumId`를 확인하고(`ui/PlayerScreen.kt:1513`), 커버 뒷면은 `/albums/{id}`의 그림을 쓰고(`ui/CoverBack.kt:322`), 곡 정보·곡 메뉴·공용 플레이리스트는 그림을 넘기지 않습니다. Spotify 목록에서 온 카드는 Spotify의 그림입니다.

추정(증명 못 함): 폰에서 저장된 순서. 가장 그럴듯한 것은 싱글이 끝나고 자동 재생으로 hanauranai가 나오는 동안 이 싱글의 타일이 새로 만들어진 경우입니다(예: 멈춘 채로 앱을 다시 열어 위치 이름이 먼저 채워진 뒤 재생, 또는 사이에 다른 곳을 재생했다가 돌아옴). 어느 순서였든 위 1번에 확인이 없는 것이 뿌리이고, 아래 수정은 순서와 상관없이 막습니다.

## 3. 수정

1. `BrowseModel.onState`: 위치가 `spotify:album:{id}`일 때 곡에서 그림과 이름을 가져오는 것은 곡이 그 앨범의 곡일 때만 합니다(`t.id.source == Source.SPOTIFY && t.albumId == id`). 아니면 그림은 `s.context.artUrl`(없으면 null), 이름은 `s.context.name`(없으면 "")만 넘깁니다. 기기 안 앨범(`lalbum…`)은 그대로 둡니다.
   - `albumId`는 인앱 플레이어(`spotify/SpotifyMapping.kt:80~83`)와 Web API(`SpotifyMapping.kt:54`) 양쪽에서 채워집니다. 비어 있으면 "모름"으로 보고 가져오지 않습니다.
2. `BrowseModel.notePlaying`: 맨 앞이 아니던 타일이 다시 올라올 때 새 이름이나 그림이 비어 있으면 저장돼 있던 것을 유지합니다(지금은 버림). 1번 때문에 빈 값이 늘어나므로, 이것이 없으면 맞게 저장된 그림을 잃고 Spotify에 다시 묻게 됩니다.
3. `HomeRows.recentPlaces`: Spotify 앨범 타일도 플레이리스트(2.11.3)처럼 Spotify의 이름과 그림을 씁니다(`look("album", id)`). 저장된 값은 그 조회가 실패할 때만 씁니다. 앨범은 `known(…)`을 건너뜁니다(아티스트 목록만 봄).
   - 이미 틀리게 저장된 타일이 업데이트만으로 고쳐집니다. 저장값을 옮기는 작업은 없습니다.
   - 요청 수: `/albums/{id}`는 7일 동안 다시 묻지 않고 60일 보관합니다(`spotify/SpotifyBrowse.kt:69, 83, 94`). 앨범 페이지, 곡 정보, 커버 뒷면이 같은 주소를 쓰므로 대부분 이미 저장돼 있습니다. 홈은 최대 8개, "최근 재생" 페이지는 최대 30개 타일입니다.
   - 아티스트 타일은 지금대로 둡니다(곡의 그림을 저장하지 않음, `known`이 답함).

하지 않는 것(제안만): 앨범 페이지가 자료를 읽은 뒤 머리 그림을 앨범 자신의 것으로 바꾸는 안전장치. 1~3으로 페이지에 틀린 그림이 넘어올 길이 없어지고, 읽은 뒤 그림이 바뀌면 커버가 한 번 깜빡일 수 있어서 넣지 않습니다.

## 4. 테스트 (`next/src/test/kotlin/…/browse/BrowseDataTest.kt`)

사용자가 본 상황을 그대로 넣습니다.

1. 다른 앨범의 곡: 맨 앞이 다른 곳일 때 `onState`(위치 = 이름 있는 `spotify:album:A`, 곡의 `albumId` = B, 그림 = B의 것, 재생 중) 뒤 `seen().first()`는 A, 이름은 위치의 이름, 그림은 null. 위치에 이름이 없으면 이름도 ""(B의 앨범 이름이 아님).
2. 제 앨범의 곡(`albumId` = A): 그림과 이름이 저장됩니다. 지금의 `aPlaylistTileIsSpotifysNotThePlayingSongsCover`(505줄 근처)는 곡에 `albumId`가 없어 이 수정 뒤 실패합니다. 곡에 `albumId = "al1"`을 주도록 고칩니다(확인하는 내용은 같음. 테스트 변경으로 보고).
3. YouTube 대체곡: 곡의 출처가 YTM, 위치가 Spotify 앨범, 위치의 이름과 그림이 나중에 오는 두 상태를 차례로 넣으면 저장된 그림은 위치의 것이고 YouTube 썸네일은 한 번도 저장되지 않습니다.
4. 다시 올라올 때 유지: (A, 이름, 그림)이 둘째 자리에 있을 때 `notePlaying(A, "", null)` 뒤 맨 앞은 (A, 이름, 그림).
5. 이미 틀리게 저장된 타일: `notePlaying("spotify:album:al1", "맞는 이름", "틀린 그림")` 뒤 `recentPlaces`의 그 타일은 Spotify 답의 이름과 그림. Spotify가 답하지 못하는 앨범은 저장값(지금의 `recentPlacesLeadWithSeenThenHistoryEachOnce`의 "Seen Album"이 이 경우이고 그대로 통과해야 함).
6. 요청 수: 5번에서 `/albums/al1`은 한 번만 나가고 두 번째 `recentPlaces`에서는 나가지 않습니다.

## 5. [실기기] 확인 (폴드 울트라)

- 업데이트 뒤 아무것도 하지 않아도 홈 "최근 재생"의 僕らの事にさせて 타일과 그 앨범 페이지가 진짜 커버를 보여 주는지.
- 1곡짜리 싱글을 끝까지 재생해 자동 재생이 이어지게 한 뒤, 멈추고 앱을 닫았다 열어 다시 재생. 그 싱글의 타일이 계속 싱글의 커버인지.
- 폴백 모드로 YouTube 대체곡이 나오는 앨범을 재생한 뒤 그 앨범 타일이 YouTube 썸네일이 아닌지.

## 6. 바꾸는 파일

- `browse/BrowseModel.kt` (`onState`, `notePlaying`)
- `browse/Home.kt` (`HomeRows.recentPlaces`)
- `next/src/test/kotlin/…/browse/BrowseDataTest.kt`
- `docs/PROGRESS.md`, `next/VERSION`, 릴리스 노트
