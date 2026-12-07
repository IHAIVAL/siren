# Siren Next self test 2.0.1 · SM-F956N
2026-12-08 08:55:21 GMT+09:00, 96 s

**0 fail · 3 warn · 43 pass · 4 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.0.1 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-08 08:49:23 exited itself |  |
| INFO | device | speed | slow frames 0.4% of 726, frame ms p50 6.5 / p95 10.0 / p99 18.5 (120 Hz) · start: first frame 0.22 s, home row 47.41 s, fresh row 47.42 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 6 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 179 frames · ok the player grew over 45 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 31 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 27 today (21 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 23 / developer API 1, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 107 |
| PASS | spotify | player state (/me/player) | answered | 352 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 193 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 188 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/56, albums 5/255, artists 5/146, public playlist 50 | 1363 |
| WARN | spotify | canvas | answered, no clip | 128 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=2.2 meanErr=221ms snaps=13 |  |
| PASS | spotify | home recent | seen 2 places (front spotify:album), app heard 0 songs, history asked 5 min ago, played since |  |
| SKIP | apple | web player, sign-in kept | Apple Music was never used on this phone |  |
| SKIP | apple | playback: last errors | Apple Music was never used on this phone |  |
| SKIP | apple | home: answer shapes (keys and counts) | Apple Music was never used on this phone |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, photo 197 KB (search jp 125 ms, songs 18 ms, page 637 ms, photo 154 ms) | 919 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (0 results) | 3350 |
| PASS | lyrics | now playing: what was found | Web · Apple Music (lrc.red): 66 lines synced, 51 translated |  |
| PASS | lyrics | providers: the playing song | 5 providers, 47 candidates | 1393 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 808 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 3 found) |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1007 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 620 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 123 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2510 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet | 2 |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 3. unfolded: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 3. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| WARN | transitions | 4. landscape: split · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 4. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 5. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 5. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. folded | 391x959dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 6. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.0.1 (code 69, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Imagine Dragons, JID, Arcane, League of Legends - Enemy (with JID) - from the series Arcane League of Legends (SPOTIFY, 173 s, playing)
```

### INFO · device · crashes and freezes
```
12-08 08:49:23 · exited itself · importance 400 · stop io.github.ihaival.siren.next due to SPEG
```

### INFO · device · speed
```
slow frames 0.4% of 726, frame ms p50 6.5 / p95 10.0 / p99 18.5 (120 Hz)
recorded over 10 s, 0 not measured
slow frames, avg ms: delay=15.8 anim=5.1 draw=1.1 issue=10.2 swap=0.4 gpu=1.2 total=33.9
sections (avg ms, max ms, ms in slow frames):
  stage: 0.5, 3.0, 0.1
  Lyrics.drawRow: 0.1, 0.8, 0.1
  plateau.face: 0.1, 1.3, 0.0
  Lyrics.drawVertices: 0.0, 0.5, 0.0
  stage.mirror: 0.0, 0.0, 0.0
  Lyrics.layerCache: 0.0, 0.0, 0.0
longest main-thread work (count, total ms, max ms):

this start: first frame 0.22 s, home row 47.41 s, fresh row 47.42 s
last starts:
  12-08 08:50 first frame 0.22 s, home row 47.41 s, fresh row 47.42 s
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
mirrors kept on the phone: 6
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 179 frames
ok the player grew over 45 frames
info largest move of the pane in one frame 986dp
info music bar 64–327dp → 64–327dp
```

### PASS · player · round · player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,74.7,391.1,465.9
plateau: 8.0,684.0,383.1,864.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-414.1,880.0,954.7
Canvas: clip 720x1280, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.4, around 0.4, mirror texture 26.7; bottom: across 1.3, around 1.3, mirror texture 23.9; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,736.0,383.1,916.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,748.0,383.1,928.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · player · queue
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,74.7,391.1,465.9
plateau: 8.0,42.4,383.1,186.4
strip: 8.0,194.4,383.1,266.4
sheet: -488.9,-414.1,880.0,954.7
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,74.7,391.1,465.9
plateau: 8.0,42.4,383.1,186.4
strip: 8.0,194.4,383.1,266.4
sheet: -488.9,-414.1,880.0,954.7
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 158 s of 173 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 31 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -333s answer no session
media keys and session (last 10): -332s connected io.github.ihaival.siren.next | -332s connected io.github.ihaival.siren.next | -332s connected com.samsung.wearable.watch7plugin | -331s connected com.widgets.music | -125s connected com.samsung.android.sidegesturepad
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 36 (failed 0)
```

### INFO · spotify · requests (today and this run)
```
today: 27 requests, 21 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /playlists/37i9dQZF1E8M8Sru8zCiPq
today by kind:
  6  GET /me/albums
  3  GET /me/top/artists
  3  GET /me/following
  3  GET /me/top/tracks
  2  PUT /me/player/repeat
  2  GET /playlists/*
  1  GET /me/player
  1  PUT /me/player
  1  GET /me/tracks
  1  GET /me/player/queue
  1  GET /me
  1  GET /me/player/recently-played
  1  GET /me/playlists
  1  PUT /me/player/play
this run by kind:
  6  GET /me/albums
  3  GET /me/top/artists
  3  GET /me/following
  3  GET /me/top/tracks
  2  PUT /me/player/repeat
  2  GET /playlists/*
  1  GET /me/player/recently-played
  1  GET /me/tracks
  1  PUT /me/player
  1  PUT /me/player/play
  1  GET /me/playlists
  1  GET /me
  1  GET /me/player
  1  GET /me/player/queue
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1181 kept, pages web 23 / developer API 1, whole reads 1, cut short 0
pregen: idle, job no run this start
stopped: no
```

### PASS · spotify · web player library (signed in)
```
queries: canvas=default, fetchLibraryTracks=learned, fetchPlaylist=default, getAlbum=default, libraryV3=learned, queryAlbumTracks=default, queryArtistDiscographyAll=default, queryArtistOverview=default, searchAlbums=default, searchDesktop=default, searchTracks=default
empty web answers not used: 0
```

### WARN · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 3 with a clip, 3 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 4, errors 0, reopened 0, surface back 0
canvas now: clip 720x1280 pic 0,0,720,1280
canvas bands: 0 banded / 3 judged
  My Life / Imagine Dragons: none: no frames (top 0 / bottom 0 of 360 rows, 0 frames, wobble 0)
  Enemy (with JID) - from the series Arcane League of Legends / Imagine Dragons, JID, Arcane, League of Legends: none: no frames (top 0 / bottom 0 of 360 rows, 0 frames, wobble 0)
  Lonely / Imagine Dragons: none: no frames (top 0 / bottom 0 of 360 rows, 0 frames, wobble 0)
stage changes:
  7qh0x2jx6JFjEPtMminC8X: plain (first song)
  3CIyK1V4JEJkg02E4EJnDl: plain (player shut)
flip: face = clip picture
clip changes:
  3CIyK1V4JEJkg02E4EJnDl: no slide, came in as cover, first frame cover, clip's first picture 275 ms at 1 ms
  3CIyK1V4JEJkg02E4EJnDl: no slide, came in as still, first frame still, clip's first picture 391 ms at 1 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  3CIyK1V4JEJkg02E4EJnDl: no slide, came in as still, first frame still, clip's first picture 260 ms at 32 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  3CIyK1V4JEJkg02E4EJnDl: no slide, came in as still, first frame still, clip's first picture 194 ms at 15 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · spotify · home recent
```
seen 2 places (front spotify:album), app heard 0 songs, history asked 5 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Imagine Dragons: found 358714030 wide with logo, motion
my artists kept: 0 / 0, 0 KB (others 539 KB)
artist releases: none yet
last artist times: playing song, Imagine Dragons (early): search kr 122 ms, songs 38 ms, page 1646 ms, colours drawn at 1773 ms, photo drawn at 1933 ms, logo drawn at 1933 ms
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Imagine Dragons, JID, Arcane, League of Legends — Mercury - Acts 1 & 2 (SPOTIFY)
  apple motion: no album, album: no album with the same artist and name (0 results)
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
```

### PASS · lyrics · now playing: what was found
```
Imagine Dragons, JID, Arcane, League of Legends - Enemy (with JID) - from the series Arcane League of Legends
source: Web · Apple Music (lrc.red), 66 lines, synced true, word timing true, translated lines 51, pronunciation false
credit lines: 0, first sung line at 4302 ms, made for a 173 s recording (song 173 s)
linked by hand: no
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 66 lines, word sync true, 872 ms, isrc from deezer, tr=- tl=-
lyrics lookup times:
Tokyo Drift: first 34.8 s, all 34.8 s
Terminal Rangers - Original Mi: first 1.8 s, all 35.5 s
Jumpin` Jumpin: first 1.7 s, all 31.7 s
Enemy (with JID) - from the se: first 0.9 s, all 25.7 s (translation)
My Life: first 2.2 s, all 36.8 s (translation)
Lonely: first 1.4 s, all 22.1 s (translation)
```

### PASS · lyrics · providers: the playing song
```
Imagine Dragons, JID, Arcane, League of Legends - Enemy (with JID) - from the series Arcane League of Legends
Apple Music (lrc.red): 4
NetEase: 10
LRCLIB: 20
QQ Music: 8
Genius: 5
best: Apple Music (lrc.red) · Imagine Dragons, JID, Arcane, League of Legends Music - Enemy (from the series Arcane League of Legends) (173 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (293 ms)
lyrics-api.binimum.org 200, 1 results (514 ms)
```

### INFO · lyric video reading · recent readings
```
12-08 08:51 · auto · ATMOX - Jumpin` Jumpin · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-08 08:51 · auto · Epiik, SixThema, Arkins - Terminal Rangers - Original Mix · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-08 08:51 · auto · ASTER - Tokyo Drift · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
```

### WARN · lyric video reading · models
```
ocr_det_v3.onnx: not downloaded
ocr_rec_ko_v5.onnx: not downloaded
ocr_rec_ko_v5_dict.txt: not downloaded
pinned address (first bytes of detection/v3/det.onnx): HTTP 206, 1024 bytes from us.aws.cdn.hf.co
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

### PASS · transitions · 1. landscape: player · cover
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,117.1,895.3,313.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 2.6, around 2.5, mirror texture 4.2
```

### PASS · transitions · 1. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 24.0,321.1,360.0,374.8
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau -367.1 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. portrait: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,74.7,391.1,465.9
plateau: 8.0,684.0,383.1,864.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-414.1,880.0,954.7
Canvas: clip 720x1280, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 0.0, around 0.1, mirror texture 6.3; bottom: across 0.4, around 0.3, mirror texture 23.5; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,736.0,383.1,916.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. unfolded: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,62.6,749.9,435.6
plateau: 384.9,613.7,741.9,776.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-403.6,1216.1,901.8
Canvas: clip 720x1280, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 0.1, around 0.3, mirror texture 7.3; bottom: across 0.5, around 0.7, mirror texture 27.5; left: across 0.2, around 1.2, mirror texture 18.6; right: at the window's border
```

### PASS · transitions · 3. unfolded: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,665.7,741.9,828.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t3_lyrics.jpg
```

### WARN · transitions · 4. landscape: split · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 438.4,29.9,872.7,464.3
plateau: 446.4,490.9,864.7,653.9
strip: 446.4,661.9,864.7,733.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -104.6,-513.1,1415.7,1007.2
Canvas: clip 720x1280, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 0.3, around 0.4, mirror texture 12.1; bottom: across 3.2, around 1.6, mirror texture 51.7; left: across 74.9, around 0.2, mirror texture 28.8 → hard line; right: at the window's border
```

### PASS · transitions · 4. landscape: split · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,542.9,864.7,705.9
strip: 446.4,713.9,864.7,785.9 content=0.0
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: 386.4,-38.1,610.4,185.9
picture: shots/t4_lyrics.jpg
```

### PASS · transitions · 5. portrait: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,62.6,749.9,435.6
plateau: 384.9,613.7,741.9,776.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-403.6,1216.1,901.8
Canvas: clip 720x1280, shown 1.00
picture: shots/t5_cover.jpg
mirror seams: top: across 7.5, around 5.1, mirror texture 44.0; bottom: across 2.5, around 3.3, mirror texture 42.8; left: across 0.2, around 1.6, mirror texture 18.6; right: at the window's border
```

### PASS · transitions · 5. portrait: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,665.7,741.9,828.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t5_lyrics.jpg
```

### PASS · transitions · 6. folded: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,74.7,391.1,465.9
plateau: 8.0,684.0,383.1,864.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-414.1,880.0,954.7
Canvas: clip 720x1280, shown 1.00
picture: shots/t6_cover.jpg
mirror seams: top: across 0.1, around 0.3, mirror texture 9.9; bottom: across 0.4, around 0.5, mirror texture 98.6; left: at the window's border; right: at the window's border
```

### PASS · transitions · 6. folded: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,736.0,383.1,916.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 90.0,0.0,301.1,211.2
plateau: 8.0,211.2,383.1,401.2
strip: 8.0,409.2,383.1,473.2
sheet: -174.0,-264.0,565.1,475.1
Canvas: clip 720x1280, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 1.2, around 1.2, mirror texture 50.3; right: across 1.0, around 1.3, mirror texture 43.5
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,255.2,383.1,445.2
strip: 8.0,453.2,383.1,517.2 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t7_lyrics.jpg
```

### PASS · transitions · 8. whole screen: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,74.7,391.1,465.9
plateau: 8.0,684.0,383.1,864.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-414.1,880.0,954.7
Canvas: clip 720x1280, shown 1.00
picture: shots/t8_cover.jpg
mirror seams: top: across 0.6, around 0.6, mirror texture 42.2; bottom: across 0.9, around 0.8, mirror texture 57.5; left: at the window's border; right: at the window's border
```

### PASS · transitions · 8. whole screen: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,736.0,383.1,916.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t8_lyrics.jpg
```
