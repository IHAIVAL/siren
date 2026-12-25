# Siren Next self test 3.15.0 · Infinix X6525
2026-12-25 22:46:50 GMT+08:00, 221 s

**0 fail · 4 warn · 15 pass · 14 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 3.15.0 · Infinix X6525 · Android 13 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) |  |
| INFO | device | speed | no frames recorded (release build) · start: first frame 3.05 s, home row -, fresh row - |  |
| INFO | device | lyrics page frames | not recorded (release build) |  |
| INFO | player | layout now | window 385x863 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| SKIP | player | cover and mirror | no song playing |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 0 photo crops of 0 photos (0.0 MB), 0 songs, 0 albums; song playing: -; last refused: - |  |
| SKIP | player | round | no song playing: play a song and run again for the player's pictures |  |
| WARN | playback | state and output | nothing playing |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: not asked (not signed in) |  |
| SKIP | spotify | sign-in and request limit | Spotify not set up on this phone (no Client ID ever entered) |  |
| INFO | spotify | requests (today and this run) | 0 today (0 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| SKIP | spotify | Web API answer (/me) | not signed in |  |
| SKIP | spotify | player state (/me/player) | not signed in |  |
| SKIP | spotify | queue (/me/player/queue) | not signed in |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 414 |
| SKIP | spotify | web player library (signed in) | web player not signed in |  |
| WARN | spotify | canvas | answered, no clip | 149 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.0 meanErr=0ms snaps=0 |  |
| INFO | spotify | home recent | seen 0 places, app heard 0 songs, history asked not yet this run |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 7 ms, songs 36 ms, page 93 ms, web motion 23 ms, photo 410 ms) | 1862 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1649434996, video on the page (motionDetailSquare, motionDetailTall), 29 variants, picked 1080x1080 avc1, one file .mp4, 22.7 s, 10468 KB; web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars); kept 0 | 189 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 3858 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(3915), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(57); kept 0 | 167 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1048 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 793 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed out: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 1191 |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | youtube music | start times: last songs | no song started since the app started |  |
| SKIP | lyrics | now playing: what was found | no song playing |  |
| SKIP | lyrics | providers: the playing song | no song playing |  |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 282 |
| INFO | lyric video reading | recent readings | no reading kept yet |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 328 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 11 lyric videos | 787 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1492 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 295 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 14 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2906 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet |  |
| SKIP | transitions | 1. landscape | no change in 30 s |  |
| SKIP | transitions | 2. portrait | no change in 30 s |  |
| SKIP | transitions | 3. split screen | no change in 60 s |  |
| SKIP | transitions | 4. whole screen | no change in 45 s |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 3.15.0 (code 1044, release)
core (Rust): 0.5.0
saved files: none broken
same songs written down: 0 pairs
on-device sound (core): nothing played yet
device: INFINIX Infinix X6525 (Infinix-X6525), Android 13 / API 33
WebView: com.google.android.webview 159.0.8154.107
language: en_US
window: 385x863dp, density 1.86875, refresh 60 Hz, screen corners 0.0dp
battery saver: false
network: Wi-Fi
playing: nothing
```

### INFO · device · home screen widgets
```
density 1.86875, screen 385x772dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
system: no exits recorded
```

### INFO · device · speed
```
no frames recorded (release build)

this start: first frame 3.05 s, home row -, fresh row -
```

### INFO · player · layout now
```
window 385x863 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=42.809364, bottom=48.160534, gesture=48.160534)
pages: 0.0,0.0,385.3,862.6
pane: 0.0,870.6,385.3,1733.2
cover: 0.0,913.4,385.3,1298.7
plateau: 8.0,1397.1,377.3,1597.1
strip: 8.0,1609.1,377.3,1681.1
sheet: -481.6,431.8,866.9,1780.3
picture: shots/window.jpg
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
  volume: 9 of 15, -19.428572 dB
  Android's output: 48000 Hz
  goes to: this_phone
  without the mixer: {ENCODING_MP3, sampling rates=[8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000], channel masks=0x04, 0x0C, encapsulation type=0}
  wired: nothing connected
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: false, code set: false, local network permission: true
looking on the Wi-Fi: false, found: 0
remote of another Siren: false
```

### INFO · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
states (last 40): none
commands (last 40): none
Spotify answers (last 20): none
hidden web pages now: open.spotify
new web pages held for a song start: 0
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

### WARN · spotify · canvas
```
setting: wifi, page usable: true, web signed in: false
record: 0 with a clip, 0 none
last question: ok none ()
last skipped: none
clip player: opens 0, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 0 judged
canvas place: cover 50 %, main 0 %
probe: ok none ()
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
song playing: none; stores in turn us, jp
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
web player token: token read, ends in 70772 min
  song playing: -
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 0 albums with a moving cover, 0 without; setting on; over Canvas (setting) off; song playing: none; last skip: -
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no song
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 3858 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(3915), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(57)
store: 0 albums with notes, 0 without; language en-US; last skip: -
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 49 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 35 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 155 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 18 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 39 ms; past 1 MB: OK
```

### WARN · youtube music · signed-in player (InnerTubeX)
```
PO tokens: not started
```

### PASS · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed out, client WEB_REMIX 1.20250317.01.00, hl en, gl US
plain: 1 card, shelves [], 25 rows (0 without an id)
  'Coda - Bloody Stream Acousti' / 'Agunkinz • 278K views • 4:27' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM (FULL version!' / 'Jonathan Young • 6.2M views • 4:22' row watch, title watch, item id yes, play none, type OMV -> SONG
  'Coda - bloody stream (Slowed' / 'Dera • 758K views • 5:01' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / 'Single • Coda • 2013' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM - Coda Live - ' / 'Video • Jorge Caiza • 46K views' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream - CODA & Niji ' / 'Video • GrupoNIJI • 3K views' row watch, title watch, item id yes, play none, type UGC -> SONG
  '【JOJO】BLOODY STREAM cover / ' / 'Video • Houshou Marine • 4.3M views' row watch, title watch, item id yes, play none, type OMV -> SONG
  'BLOODY STREAM' / 'Song • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / 'Song • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Fighting Gold' / 'Song • Coda' row watch, title watch, item id yes, play none, type ATV -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [Songs 20], 20 rows (0 without an id)
  'BLOODY STREAM' / 'Coda • BLOODY STREAM • 4:22' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Roundabout (2008 Remaster)' / 'Yes • Fragile • 8:36' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (Bounce Remix)' / 'jason miller • Accel+ • 4:15' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶～END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'chase ～Acoustic Ver.～' / 'batta • chase • 3:23' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda • JOJO'S BIZARRE ADVENTURE -The' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda & 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'awake' / '岩崎琢 • ジョジョの奇妙な冒険 O.S.T Battle Tenden' row watch, title watch, item id yes, play none, type ATV -> SONG
last search by the app: none yet
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (104 ms)
lyrics-api.binimum.org 200, 1 results (178 ms)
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
[YOASOBI]「밤을 달리다/夜に駆ける」한국어 자막 (278 s)
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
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
