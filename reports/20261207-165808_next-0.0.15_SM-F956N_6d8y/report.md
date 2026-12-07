# Siren Next self test 0.0.15 · SM-F956N
2026-12-07 16:57:29 GMT+09:00, 35 s

**0 fail · 1 warn · 17 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 0.0.15 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-07 15:39:18 closed by the user |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 43 mirrors kept |  |
| INFO | playback | state and output | this phone, up next 16 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 298 today (165 browsing), 429 × 0 |  |
| PASS | spotify | Web API answer (/me) | answered | 229 |
| PASS | spotify | player state (/me/player) | answered | 193 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 304 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 248 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/56, albums 5/255, artists 5/146, public playlist 50 | 1741 |
| WARN | spotify | canvas | answered, no clip | 218 |
| PASS | apple | web player, sign-in kept | page up and signed in |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 with logo, photo 197 KB | 1232 |
| PASS | lyrics | now playing: what was found | yure.me · Kugou: 57 lines synced, 56 translated |  |
| PASS | lyrics | providers: the playing song | 5 providers, 59 candidates | 2401 |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 6. folded | 391x959dp, kept |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 0.0.15 (code 65, debug)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Vaundy - 裸の勇者 (SPOTIFY, 202 s, playing)
```

### INFO · device · crashes and freezes
```
12-07 15:39:18 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-07 15:39:18 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-07 14:43:29 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-07 14:43:29 · closed by the user · importance 125 · [FORCE STOP] stop io.github.ihaival.siren.next due to from pid 8023 (com.android.settings)
12-07 14:39:23 · closed by the user · importance 125 · [REMOVE TASK] remove task
```

### INFO · player · layout now
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1033.9,391.1,1425.0
plateau: 8.0,1602.0,383.1,1814.0 compact=0.0
strip: 8.0,1834.0,383.1,1906.0
sheet: -488.9,545.0,880.0,1913.9
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 300x300
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 43
```

### INFO · playback · state and output
```
playing: true, position 2 s of 202 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 16 songs
in-app player (streaming scope): true
last fades (in-app player): out 114ms 8 steps, in 184ms 12 steps, out 115ms 8 steps, in 182ms 12 steps, out 115ms 8 steps, in 182ms 12 steps, out 118ms 8 steps, in 191ms 12 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 18 (failed 4)
```

### INFO · spotify · requests (today and this run)
```
today: 298 requests, 165 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 8
last wait: none
refused (not asked for 7 days): /artists/2IUl3m1H1EQ7QfNbNWvgru/top-tracks, /playlists/37i9dQZEVXgvuLLK4005a0, /playlists/37i9dQZF1E8M8Sru8zCiPq
today by kind:
  13  GET /me/player
  11  GET /search
  9  PUT /me/player/play
  8  GET /me/tracks
  8  PUT /me/player
  7  GET /me/top/artists
  7  GET /me/top/tracks
  4  GET /me/player/queue
  4  GET /me/following
  3  GET /me/player/recently-played
  2  GET /me/albums
  2  GET /me/playlists
  1  GET /me
  1  GET /me/player/devices
this run by kind:
  7  GET /me/player
  5  PUT /me/player
  3  GET /me/top/artists
  3  GET /me/top/tracks
  3  GET /me/following
  3  PUT /me/player/play
  1  GET /me/albums
  1  GET /me/player/devices
  1  GET /me/player/recently-played
  1  GET /me/tracks
  1  GET /me/playlists
  1  GET /me/player/queue
```

### PASS · spotify · web player library (signed in)
```
queries: canvas=default, fetchLibraryTracks=learned, fetchPlaylist=learned, getAlbum=default, libraryV3=learned, queryAlbumTracks=default, queryArtistDiscographyAll=default, queryArtistOverview=default, searchAlbums=default, searchDesktop=default, searchTracks=default
empty web answers not used: 0
```

### WARN · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 9 with a clip, 13 none
last question: ok clip canvaz.scdn.co
last skipped: none
probe: ok none ()
```

### PASS · apple · web player, sign-in kept
```
MusicKit ready: true, problem: null
signed in now: true, signed in before: true, restoring: false
cookies (names only): geo, dslang, site, cmrc_shld_mk_ck, itspod, media-user-token, mut-refresh, itua, pltvcid, pldfltcid, itre, vrep
media-user-token cookie: true
Widevine: security level L1
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Danny Baranowsky: found 470383010 no logo
my artists kept: 0 / 0, 0 KB (others 1350 KB)
```

### PASS · lyrics · now playing: what was found
```
Vaundy - 裸の勇者
source: yure.me · Kugou, 57 lines, synced true, word timing false, translated lines 56, pronunciation true
credit lines: 2, first sung line at 549 ms, made for a 201 s recording (song 202 s)
linked by hand: Kugou · 裸の勇者
```

### PASS · lyrics · providers: the playing song
```
Vaundy - 裸の勇者
NetEase: 10
LRCLIB: 18
Kugou: 20
QQ Music: 8
Genius: 3
best: NetEase · Vaundy - 裸の勇者 (201 s, synced null)
```

### PASS · transitions · 1. landscape
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,117.1,895.3,309.1 compact=0.0
strip: 475.3,317.1,895.3,371.1
sheet: -488.9,-488.9,880.0,880.0
picture: shots/turn_1_landscape.jpg
```

### PASS · transitions · 2. portrait
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,65.9,391.1,457.0
plateau: 8.0,634.0,383.1,846.0 compact=0.0
strip: 8.0,866.0,383.1,938.0
sheet: -488.9,-423.0,880.0,945.9
picture: shots/turn_2_portrait.jpg
```

### PASS · transitions · 3. unfolded
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,55.8,749.9,428.7
plateau: 384.9,576.7,741.9,766.7 compact=0.0
strip: 384.9,778.7,741.9,850.7
sheet: -89.2,-410.4,1216.1,894.9
picture: shots/turn_3_unfolded.jpg
```

### PASS · transitions · 4. landscape
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 447.5,29.9,863.5,445.9
plateau: 446.4,453.9,864.7,643.9 compact=0.0
strip: 446.4,655.9,864.7,727.9
sheet: -72.5,-490.1,1383.5,965.9
picture: shots/turn_4_landscape.jpg
```

### PASS · transitions · 5. portrait
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,55.8,749.9,428.7
plateau: 384.9,576.7,741.9,766.7 compact=0.0
strip: 384.9,778.7,741.9,850.7
sheet: -89.2,-410.4,1216.1,894.9
picture: shots/turn_5_portrait.jpg
```

### PASS · transitions · 6. folded
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,65.9,391.1,457.0
plateau: 8.0,634.0,383.1,846.0 compact=0.0
strip: 8.0,866.0,383.1,938.0
sheet: -488.9,-423.0,880.0,945.9
picture: shots/turn_6_folded.jpg
```
