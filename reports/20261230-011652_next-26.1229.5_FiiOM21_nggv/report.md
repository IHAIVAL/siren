# Siren Next self test 26.1229.5 · FiiO M21
2026-12-30 01:15:40 GMT+09:00, 71 s

**2 fail · 6 warn · 16 pass · 17 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1229.5 · FiiO M21 · Android 13 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) |  |
| INFO | device | speed | no frames recorded (release build) · start: first frame 0.92 s, home row -, fresh row - |  |
| INFO | device | lyrics page frames | not recorded (release build) |  |
| INFO | player | layout now | window 375x667 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| SKIP | player | cover and mirror | no song playing |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 0 photo crops of 0 photos (0.0 MB), 0 songs, 0 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: -; last refused: - |  |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 170 ms, film 7532 ms, 4257 KB, 1080x970, c2.qti.avc.encoder | 11501 |
| SKIP | player | song share film: the playing song with its clip | no song |  |
| SKIP | player | round | no song playing: play a song and run again for the player's pictures |  |
| WARN | playback | state and output | nothing playing |  |
| INFO | playback | unified mode | spotify, queue: off, same songs kept: 0 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: not asked (not signed in) |  |
| SKIP | spotify | sign-in and request limit | Spotify not set up on this phone (no Client ID ever entered) |  |
| INFO | spotify | requests (today and this run) | 0 today (0 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| SKIP | spotify | Web API answer (/me) | not signed in |  |
| SKIP | spotify | player state (/me/player) | not signed in |  |
| SKIP | spotify | queue (/me/player/queue) | not signed in |  |
| SKIP | spotify | a song's name in the app's language (Web API) | not signed in, or Spotify asks to wait |  |
| FAIL | spotify | web player fallback (an album) | no answer from the web player (usable=false) | 30002 |
| SKIP | spotify | web player library (signed in) | web player not signed in |  |
| FAIL | spotify | preview clip (a song's public 30 seconds) | no address: null |  |
| SKIP | spotify | canvas | web player page off |  |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.0 meanErr=0ms snaps=0 |  |
| INFO | spotify | home recent | seen 0 places, app heard 0 songs, history asked not yet this run |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 89 ms, page 785 ms, songs 1005 ms, web motion 1510 ms, photo 79 ms) | 6090 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1649434996, video on the page (motionDetailSquare, motionDetailTall), 29 variants, picked 1080x1080 avc1, one file .mp4, 22.7 s, 10468 KB; web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars); kept 0 | 1459 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 1247 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 959 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 608 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 44 ms (11636 KB/s, 95 times what it needs) | 748 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 1920x1088; VP9 up to 1920x1088 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed out: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 707 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | YouTube Music answers | signed out: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 690 |
| WARN | youtube music | search answer: rows as they came | signed out: 0 song rows of 'BLOODY STREAM Coda'; last search: none yet | 1277 |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | youtube music | start times: last songs | no song started since the app started |  |
| SKIP | lyrics | now playing: what was found | no song playing |  |
| SKIP | lyrics | providers: the playing song | no song playing |  |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 1667 |
| INFO | lyric video reading | recent readings | no reading kept yet |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 766 |
| PASS | lyric video reading | YouTube search: a known song | 20 results, 14 lyric videos | 1034 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1637 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 564 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 64 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 4194 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet | 1 |
| SKIP | transitions | 1. landscape | skipped |  |
| SKIP | transitions | 2. portrait | skipped |  |
| SKIP | transitions | 3. split screen | skipped |  |
| SKIP | transitions | 4. whole screen | skipped |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1229.5 (code 1050, release)
core (Rust): 0.8.0
saved files: none broken
settings files: siren 1 KB, now_playing_widget 0 KB, WebViewChromiumPrefs 0 KB
same songs written down: 0 pairs
on-device sound (core): nothing played yet
device: QUALCOMM FiiO M21 (bengal_515), Android 13 / API 33
WebView: com.android.webview 101.0.4951.61
language: ko_KR
letters: 100%
window: 375x667dp, density 2.0, refresh 60 Hz, screen corners 0.0dp
battery saver: false
network: Wi-Fi
playing: nothing
```

### INFO · device · home screen widgets
```
density 2.0, screen 375x643dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
system: no exits recorded
```

### INFO · device · speed
```
no frames recorded (release build)

this start: first frame 0.92 s, home row -, fresh row -
```

### INFO · player · layout now
```
window 375x667 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=24.0, bottom=24.0, gesture=32.0, left=0.0, right=0.0)
pages: 0.0,0.0,375.0,667.0
pane: 0.0,675.0,375.0,1342.0
cover: 0.0,699.0,375.0,1074.0
plateau: 8.0,992.0,367.0,1212.0
strip: 8.0,1242.0,367.0,1314.0
sheet: -468.8,230.3,843.8,1542.8
picture: shots/window.jpg
```

### PASS · player · moving share picture: a film of three lyric lines
```
page: 278 frames, parts 19 ms, film 3779 ms, 846 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 170 ms, film 7532 ms, 4257 KB, 1080x970, c2.qti.avc.encoder
```

### WARN · playback · state and output
```
playing: false, position 0 s of 0 s
shuffle false, repeat OFF
output: this phone
from: NONE, up next 0 songs
in-app player (streaming scope): false
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): none
media keys and session (last 10): none
output switching: not on this Android; plays to speaker
output picks (last 10): none
signal path:
  song: none, format not known
  played by: none
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 15 of 120, -53.5 dB
  Siren: not known
  wired lossless: off
  Android opened: not known
  phone's general output: 44100 Hz
  goes to: this_phone
  without the mixer: {ENCODING_PCM_16BIT, sampling rates=[48000], channel masks=0x0C, encapsulation type=0}; {ENCODING_PCM_16BIT, sampling rates=[8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000, 128000, 176400, 192000, 352800, 384000, 705600, 768000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_PCM_FLOAT, sampling rates=[8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000, 128000, 176400, 192000, 352800, 384000, 705600, 768000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_PCM_24BIT_PACKED, sampling rates=[8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000, 128000, 176400, 192000, 352800, 384000, 705600, 768000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_PCM_32BIT, sampling rates=[8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000, 128000, 176400, 192000, 352800, 384000, 705600, 768000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_DSD_16_BIT, sampling rates=[44100, 48000, 88200, 96000, 176400, 192000, 352800, 384000, 705600, 768000], channel masks=0x0C, encapsulation type=0}; {ENCODING_DSD_NATIVE, sampling rates=[44100, 48000, 88200, 96000, 176400, 192000, 352800, 384000, 705600, 768000], channel masks=0x0C, encapsulation type=0}; {ENCODING_PCM_16BIT, sampling rates=[8000, 16000, 32000, 48000], channel masks=0x04, 0x0C, encapsulation type=0}
  wired: nothing connected
```

### INFO · playback · unified mode
```
play order: spotify (can't now) > ytm (can't now) > local (can't now)
app queue: off
looked for on another source (last 10): none since the app started
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: false, paired: false, local network permission: true
looking on the Wi-Fi: false, found: 0
remote of another Siren: false
sign-in handover: sent 0, taken 0
```

### INFO · playback · Android Auto
```
callers: none since the app started
car connected: false, Android Auto says: nothing
lists read (last 12): none
lyric line in the car: off
pictures handed over: 0, refused or not read: 0
in-app Spotify player without a window: off, last: never made
```

### INFO · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
▶ to playing (last 20): none
page at rest (last 20): never
states (last 40): none
commands (last 40): none
Spotify answers (last 20): none
hidden web pages now: none
new web pages held for a song start: 0
Widevine: not held
other Siren apps installed: none
other Siren players on this Spotify account: not asked (not signed in)
```

### SKIP · spotify · sign-in and request limit
```
client ID: not set
signed in: false, streaming scope: false
waiting: no
web player fallback: on, usable true, signed in false, answers this run 0 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 0 requests, 0 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
this run by kind:
```

### INFO · spotify · liked list and songs made ahead
```
liked list: none kept, pages web 0 / developer API 0, whole reads 0, cut short 0
pregen: idle, job no run this start
stopped: no
```

### SKIP · spotify · canvas
```
setting: wifi, page usable: false, web signed in: false
record: 0 with a clip, 0 none
last question: none yet
last skipped: none
clip player: opens 0, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 0 judged
canvas place: cover 50 %, main 0 %
```

### INFO · spotify · home recent
```
seen 0 places, app heard 0 songs, history asked not yet this run
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 0 KB)
artist releases: none yet
last artist times: none since the app started
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: none; stores in turn kr, us, jp
  apple motion: no song
known album (Taylor Swift — Midnights, us):
  apple motion: album 1649434996, video on the page (motionDetailSquare, motionDetailTall), 29 variants, picked 1080x1080 avc1, one file .mp4, 22.7 s, 10468 KB
  variant 768x768 avc1.64001f
  variant 768x768 hvc1.2.20000000.L123.B0
  variant 360x360 avc1.64001f
  variant 408x408 avc1.64001f
  variant 456x456 avc1.64001f
  variant 486x486 avc1.64001f
  variant 486x486 avc1.64001f
  variant 486x486 avc1.64001f
web player token: token read, ends in 64922 min
  song playing: -
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 0 albums with a moving cover, 0 without; setting on; over Canvas (setting) off; song playing: none; last skip: -
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no song
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: -
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 63 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 50 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 42 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 64 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 51 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 17 ms (3764 KB/s, 31 times what it needs); past 1 MB: 524288 bytes in 44 ms (11636 KB/s, 95 times what it needs); three quarters in: HTTP 403 after 7 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 67 ms (7641 KB/s, 118 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 26 ms (19692 KB/s, 139 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 14 ms (4571 KB/s, 37 times what it needs); past 1 MB: 524288 bytes in 31 ms (16516 KB/s, 136 times what it needs); three quarters in: 65536 bytes in 45 ms (1422 KB/s, 11 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 11 ms (5818 KB/s, 47 times what it needs); past 1 MB: 524288 bytes in 25 ms (20480 KB/s, 168 times what it needs); three quarters in: 65536 bytes in 16 ms (4000 KB/s, 32 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.qti.avc.decoder
c2.qti.vp9.decoder
```

### WARN · youtube music · signed-in player (InnerTubeX)
```
PO tokens: not started
```

### WARN · youtube music · YouTube Music answers
```
youtube sign-in: none, renewed 0
  next: HTTP 200, signed out, 39 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideo 3 menu 3 menuNavigationItem 12 menuServiceItem 15 notificationText 9 toggleMenuServiceItem 3 modalWithTitleAndButton 12 button 14 (+9 kinds), greyed 0, 690 ms
  browse FEmusic_home: HTTP 200, signed out, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 100 ms
  browse FEmusic_new_releases: HTTP 200, signed out, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 85 ms
  browse FEmusic_charts: HTTP 200, signed out, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 103 ms
  browse FEmusic_explore: HTTP 200, signed out, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 83 ms
  browse FEmusic_moods_and_genres: HTTP 200, signed out, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 86 ms
  browse FEmusic_home: HTTP 200, signed out, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 93 ms
  browse FEmusic_charts: HTTP 200, signed out, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 95 ms
```

### WARN · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.11만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2538만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 480회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 4만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: none yet
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (676 ms)
lyrics-api.binimum.org 200, 1 results (989 ms)
```

### WARN · lyric video reading · models
```
ocr_det_v3.onnx: not downloaded
ocr_rec_ko_v5.onnx: not downloaded
ocr_rec_ko_v5_dict.txt: not downloaded
pinned address (first bytes of detection/v3/det.onnx): HTTP 206, 1024 bytes from us.aws.cdn.hf.co
```

### PASS · lyric video reading · YouTube search: a known song
```
요아소비 - 밤을 달리다(夜に駆ける) [가사/발음/해석] (259 s)
YOASOBI「밤을 달리다」 Official Music Video (276 s)
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
YOASOBI (요아소비) - 夜に駆ける (밤을 달리다) [가사/Lyrics] (259 s)
💙요아소비 노래 중 원탑 : 요아소비(YOASOBI) - 밤을 달리다(夜に駆ける) [가사/해석/번역] (260 s)
```

### PASS · lyric video reading · YouTube captions: a known video
```
player API: 5 tracks (en, id (auto), zh-Hans, zh-Hant, ko), Korean cues 43 [ANDROID_VR 1.65.10: OK]
watch page: 5 tracks (en, id (auto), zh-Hans, zh-Hant, ko), Korean cues 0 (served empty)
```

### PASS · lyric video reading · player API: video jNQXAC9IVRw
```
ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
IOS 20.10.4: HTTP 200 OK, 3 picture streams
```

### PASS · lyric video reading · picture file: first 64 KB
```
IOS 20.10.4, 240p video/mp4
```

### PASS · lyric video reading · YouTube's page: 3 frames
```
watching: stopped after 3 frames
```
