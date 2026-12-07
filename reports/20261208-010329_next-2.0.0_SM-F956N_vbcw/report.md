# Siren Next self test 2.0.0 · SM-F956N
2026-12-08 01:02:46 GMT+09:00, 40 s

**0 fail · 1 warn · 24 pass · 3 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.0.0 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-08 00:21:25 closed by the user |  |
| INFO | device | speed | no frames recorded (release build) · start: first frame 0.48 s, home row 0.75 s, fresh row 0.79 s |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 2 mirrors kept |  |
| INFO | playback | state and output | this phone, up next 29 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 32 today (23 browsing), 429 × 0 |  |
| PASS | spotify | Web API answer (/me) | answered | 139 |
| PASS | spotify | player state (/me/player) | answered | 249 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 562 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 194 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/56, albums 5/255, artists 5/146, public playlist 50 | 1084 |
| WARN | spotify | canvas | answered, no clip | 266 |
| PASS | player | skip trace | 1 presses, each the song expected |  |
| INFO | player | lyric clock | lyricClock: reports/min=1.2 meanErr=436ms snaps=27 |  |
| PASS | spotify | home recent | seen 2 places (front spotify:album), app heard 0 songs, history asked 5 min ago, played since |  |
| SKIP | apple | web player, sign-in kept | Apple Music was never used on this phone |  |
| SKIP | apple | playback: last errors | Apple Music was never used on this phone |  |
| SKIP | apple | home: answer shapes (keys and counts) | Apple Music was never used on this phone |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, photo 197 KB | 1128 |
| PASS | lyrics | now playing: what was found | yure.me · Apple Music (lrc.red): 48 lines synced, 48 translated |  |
| PASS | lyrics | providers: the playing song | 6 providers, 34 candidates | 5123 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 810 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 37 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 388 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 105 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2936 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 307 |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 6. folded | 391x959dp, kept |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.0.0 (code 1017, release)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Vaundy - 常熱 (SPOTIFY, 239 s, playing)
```

### INFO · device · crashes and freezes
```
12-08 00:21:25 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-08 00:21:24 · closed by the user · importance 125 · [FORCE STOP] stop io.github.ihaival.siren due to from pid 11783 (com.android.settings)
```

### INFO · device · speed
```
no frames recorded (release build)

this start: first frame 0.48 s, home row 0.75 s, fresh row 0.79 s
last starts:
  12-07 23:53 first frame 0.30 s, home row 93.19 s, fresh row 93.19 s
  12-08 00:21 first frame 0.48 s, home row 0.75 s, fresh row 0.79 s
```

### INFO · player · layout now
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1042.7,391.1,1433.9
plateau: 8.0,1652.0,383.1,1832.0
strip: 8.0,1840.0,383.1,1912.0
sheet: -488.9,553.9,880.0,1922.7
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 2
```

### INFO · playback · state and output
```
playing: true, position 125 s of 239 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 29 songs
in-app player (streaming scope): true
last fades (in-app player): out 115ms 8 steps, in 190ms 12 steps, out 114ms 8 steps, in 184ms 12 steps, out 114ms 8 steps, in 181ms 12 steps
in-app player reconnects: 1, pages made again: 0, last no-device recovery: -
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 23 (failed 1)
```

### INFO · spotify · requests (today and this run)
```
today: 32 requests, 23 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 3
last wait: none
refused (not asked for 7 days): /playlists/37i9dQZEVXgvuLLK4005a0
today by kind:
  6  GET /me/top/tracks
  4  GET /me/top/artists
  3  PUT /me/player
  3  GET /me/tracks
  3  GET /me/player/recently-played
  3  PUT /me/player/play
  2  GET /me/player
  2  GET /me/playlists
  2  GET /me/albums
  2  GET /me/following
  1  GET /search
  1  GET /me/player/queue
this run by kind:
  6  GET /me/top/tracks
  4  GET /me/top/artists
  3  GET /me/player/recently-played
  3  GET /me/tracks
  3  PUT /me/player
  3  PUT /me/player/play
  2  GET /me/albums
  2  GET /me/following
  2  GET /me/playlists
  2  GET /me/player
  1  GET /me/player/queue
  1  GET /search
```

### PASS · spotify · web player library (signed in)
```
queries: canvas=default, fetchLibraryTracks=learned, fetchPlaylist=default, getAlbum=default, libraryV3=learned, queryAlbumTracks=default, queryArtistDiscographyAll=default, queryArtistOverview=default, searchAlbums=default, searchDesktop=default, searchTracks=default
empty web answers not used: 0
```

### WARN · spotify · canvas
```
setting: wifi, page usable: true, web signed in: true
record: 64 with a clip, 293 none
last question: ok clip canvaz.scdn.co
last skipped: download failed
clip player: opens 3, errors 0, reopened 0, surface back 0
probe: ok none ()
```

### PASS · player · skip trace
```
⏭ slide · asked 0 ms · state 192 ms · screen - · art whole · expected spotify:1CC9gpmBhKRr9SzYEfStct · player next spotify:1CC9gpmBhKRr9SzYEfStct · came spotify:1CC9gpmBhKRr9SzYEfStct (as expected)
```

### PASS · spotify · home recent
```
seen 2 places (front spotify:album), app heard 0 songs, history asked 5 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 0 KB)
artist releases: none yet
```

### PASS · lyrics · now playing: what was found
```
Vaundy - 常熱
source: yure.me · Apple Music (lrc.red), 48 lines, synced true, word timing false, translated lines 48, pronunciation true
credit lines: 0, first sung line at 29153 ms, made for a 239 s recording (song 239 s)
linked by hand: no
```

### PASS · lyrics · providers: the playing song
```
Vaundy - 常熱
Apple Music (lrc.red): 1
NetEase: 10
LRCLIB: 5
QQ Music: 8
Kugou: 7
Genius: 3
best: Apple Music (lrc.red) · VAUNDY - 常熱 (240 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (258 ms)
lyrics-api.binimum.org 200, 1 results (551 ms)
```

### INFO · lyric video reading · recent readings
```
12-08 01:01 · auto · UVERworld - earthy world · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-08 00:58 · auto · Carly Rae Jepsen - E·mo·tion · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-08 00:57 · auto · Straightener - Dry Flower · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-08 00:54 · auto · Dio - Don't Talk To Strangers · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-08 00:54 · auto · PAWSA - DOUBLE C · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
```

### PASS · lyric video reading · models
```
ocr_det_v3.onnx: 2429873 bytes, SHA-256 as pinned
ocr_rec_ko_v5.onnx: 13401252 bytes, SHA-256 as pinned
ocr_rec_ko_v5_dict.txt: 47451 bytes, SHA-256 as pinned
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

### PASS · lyric video reading · models: a drawn Korean line
```
drawn: 너의 목소리가 들려
read: 너의 목소리가 들려
```

### PASS · transitions · 1. landscape
```
window 960x391 kind PHONE_SIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,960.0,391.1
pane: 0.0,399.1,960.0,790.2
cover: 0.0,399.1,391.1,790.2
plateau: 475.3,520.2,895.3,712.2
strip: 475.3,720.2,895.3,774.2
sheet: -488.9,-89.8,880.0,1279.1
picture: shots/turn_1_landscape.jpg
```

### PASS · transitions · 2. portrait
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1042.7,391.1,1433.9
plateau: 8.0,1652.0,383.1,1832.0
strip: 8.0,1840.0,383.1,1912.0
sheet: -488.9,553.9,880.0,1922.7
picture: shots/turn_2_portrait.jpg
```

### PASS · transitions · 3. unfolded
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,62.6,749.9,435.6
plateau: 384.9,613.7,741.9,776.7
strip: 384.9,784.7,741.9,856.7
sheet: -89.2,-403.6,1216.1,901.8
picture: shots/turn_3_unfolded.jpg
```

### PASS · transitions · 4. landscape
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 438.4,29.9,872.7,464.3
plateau: 446.4,490.9,864.7,653.9
strip: 446.4,661.9,864.7,733.9
sheet: -104.6,-513.1,1415.7,1007.2
picture: shots/turn_4_landscape.jpg
```

### PASS · transitions · 5. portrait
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,62.6,749.9,435.6
plateau: 384.9,613.7,741.9,776.7
strip: 384.9,784.7,741.9,856.7
sheet: -89.2,-403.6,1216.1,901.8
picture: shots/turn_5_portrait.jpg
```

### PASS · transitions · 6. folded
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1042.7,391.1,1433.9
plateau: 8.0,1652.0,383.1,1832.0
strip: 8.0,1840.0,383.1,1912.0
sheet: -488.9,553.9,880.0,1922.7
picture: shots/turn_6_folded.jpg
```
