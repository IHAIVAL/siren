# Siren Next self test 0.0.14 · SM-F956N
2026-12-07 15:33:02 GMT+09:00, 35 s

**0 fail · 0 warn · 15 pass · 2 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 0.0.14 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-07 14:43:29 closed by the user |  |
| INFO | player | layout now | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 24 mirrors kept |  |
| INFO | playback | state and output | this phone, up next 11 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 260 today (146 browsing), 429 × 0 |  |
| PASS | spotify | Web API answer (/me) | answered | 220 |
| PASS | spotify | player state (/me/player) | answered | 184 |
| PASS | spotify | queue (/me/player/queue) | 19 songs | 296 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 263 |
| SKIP | spotify | web player library (signed in) | web player not signed in |  |
| SKIP | apple | web player, sign-in kept | Apple Music was never used on this phone |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 with logo, photo 197 KB | 3881 |
| PASS | lyrics | now playing: what was found | yure.me · NetEase: 50 lines synced, 34 translated |  |
| PASS | lyrics | providers: the playing song | 5 providers, 60 candidates | 2915 |
| PASS | transitions | 1. landscape | 872x749dp, kept |  |
| PASS | transitions | 2. portrait | 749x872dp, kept |  |
| PASS | transitions | 3. folded | 391x959dp, kept |  |
| PASS | transitions | 4. landscape | 959x391dp, kept |  |
| PASS | transitions | 5. portrait | 391x959dp, kept |  |
| PASS | transitions | 6. unfolded | 749x872dp, kept |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 0.0.14 (code 63, debug)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 750x873dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Vaundy - 踊り子 (SPOTIFY, 229 s, playing)
```

### INFO · device · crashes and freezes
```
12-07 14:43:29 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-07 14:43:29 · closed by the user · importance 125 · [FORCE STOP] stop io.github.ihaival.siren.next due to from pid 8023 (com.android.settings)
12-07 14:39:23 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-07 14:39:23 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-07 11:37:35 · other (system) · importance 400 · [ISOLATED NOT NEEDED] isolated not needed
```

### INFO · player · layout now
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,55.8,749.9,428.7
plateau: 384.9,576.7,741.9,766.7 compact=0.0
strip: 384.9,778.7,741.9,850.7
sheet: -89.2,-410.4,1216.1,894.9
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 24
```

### INFO · playback · state and output
```
playing: true, position 33 s of 229 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 11 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in false, answers this run 3 (failed 2)
```

### INFO · spotify · requests (today and this run)
```
today: 260 requests, 146 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 2
last wait: none
refused (not asked for 7 days): /artists/2IUl3m1H1EQ7QfNbNWvgru/top-tracks, /playlists/37i9dQZEVXgvuLLK4005a0, /playlists/37i9dQZF1E8M8Sru8zCiPq
today by kind:
  11  GET /search
  7  GET /me/tracks
  6  PUT /me/player/play
  5  GET /me/player
  3  PUT /me/player
  3  GET /me/top/tracks
  2  GET /me/player/queue
  1  GET /me/player/recently-played
  1  GET /me/albums
  1  GET /me/top/artists
  1  GET /me/following
  1  GET /me/playlists
this run by kind:
  11  GET /search
  4  GET /me/player
  2  PUT /me/player
  1  PUT /me/player/play
  1  GET /me/player/queue
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 0 KB)
```

### PASS · lyrics · now playing: what was found
```
Vaundy - 踊り子
source: yure.me · NetEase, 50 lines, synced true, word timing false, translated lines 34, pronunciation true
credit lines: 1, first sung line at 1250 ms, made for a 230 s recording (song 229 s)
linked by hand: no
```

### PASS · lyrics · providers: the playing song
```
Vaundy - 踊り子
NetEase: 10
LRCLIB: 20
Kugou: 20
QQ Music: 8
Genius: 2
best: NetEase · Vaundy - 踊り子 (230 s, synced null)
```

### PASS · transitions · 1. landscape
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 447.5,29.9,863.5,445.9
plateau: 446.4,453.9,864.7,643.9 compact=0.0
strip: 446.4,655.9,864.7,727.9
sheet: -72.5,-490.1,1383.5,965.9
picture: shots/turn_1_landscape.jpg
```

### PASS · transitions · 2. portrait
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,55.8,749.9,428.7
plateau: 384.9,576.7,741.9,766.7 compact=0.0
strip: 384.9,778.7,741.9,850.7
sheet: -89.2,-410.4,1216.1,894.9
picture: shots/turn_2_portrait.jpg
```

### PASS · transitions · 3. folded
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1033.9,391.1,1425.0
plateau: 8.0,1602.0,383.1,1814.0 compact=0.0
strip: 8.0,1834.0,383.1,1906.0
sheet: -488.9,545.0,880.0,1913.9
picture: shots/turn_3_folded.jpg
```

### PASS · transitions · 4. landscape
```
window 960x391 kind PHONE_SIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,960.0,391.1
pane: 0.0,399.1,960.0,790.2
cover: 0.0,399.1,391.1,790.2
plateau: 475.3,516.2,895.3,708.2 compact=0.0
strip: 475.3,716.2,895.3,770.2
sheet: -488.9,-89.8,880.0,1279.1
picture: shots/turn_4_landscape.jpg
```

### PASS · transitions · 5. portrait
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1033.9,391.1,1425.0
plateau: 8.0,1602.0,383.1,1814.0 compact=0.0
strip: 8.0,1834.0,383.1,1906.0
sheet: -488.9,545.0,880.0,1913.9
picture: shots/turn_5_portrait.jpg
```

### PASS · transitions · 6. unfolded
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,55.8,749.9,428.7
plateau: 384.9,576.7,741.9,766.7 compact=0.0
strip: 384.9,778.7,741.9,850.7
sheet: -89.2,-410.4,1216.1,894.9
picture: shots/turn_6_unfolded.jpg
```
