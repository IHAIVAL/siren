# Siren Next self test 2.10.2 · SM-F956N
2026-12-14 19:44:46 GMT+09:00, 117 s

**0 fail · 3 warn · 52 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.10.2 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-14 19:37:05 other (system) |  |
| INFO | device | speed | slow frames 2.6% of 26478, frame ms p50 12.0 / p95 21.0 / p99 28.0 (120 Hz) · start: first frame 0.53 s, home row 0.79 s, fresh row 0.85 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 106 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 175 frames · ok the player grew over 43 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 20 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| INFO | playback | in-app player | page worst stand-still 1000 ms, stalls 0, other Siren players: Computer/26d8, Computer/5f7d |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 183 today (97 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 95 |
| PASS | spotify | player state (/me/player) | answered | 297 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 301 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 197 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/60, albums 5/255, artists 5/147, public playlist 50 | 1515 |
| WARN | spotify | canvas | answered, no clip | 142 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=3.4 meanErr=299ms snaps=24 |  |
| PASS | spotify | home recent | seen 5 places (front spotify:album), app heard 20 songs, history asked 7 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 133 ms, songs 116 ms, page 883 ms, web motion 279 ms, photo 119 ms) | 3357 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (54 results); web: no album id; kept 8 | 2139 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 1 | 2091 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1054 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 650 |
| SKIP | youtube music | signed-in player (InnerTubeX) | signed in; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 2961 |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | youtube music | start times: last songs | 1 events |  |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| PASS | lyrics | providers: the playing song | 2 providers, 2 candidates | 5401 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 850 |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 43 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 713 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 74 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 3743 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 627 |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 3. unfolded: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| PASS | transitions | 4. landscape: split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 5. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. folded | 749x433dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 6. folded: player · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.10.2 (code 124, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Kenshi Yonezu - 春が灯り - When Spring Glows (SPOTIFY, 204 s, playing)
```

### INFO · device · crashes and freezes
```
12-14 19:37:05 · other (system) · importance 400 · [INVALID START] [INVALID START] killedByAm=true;No entry in mProcessNames;pendingStart=false;
12-14 19:20:11 · low memory · importance 400
12-14 18:56:56 · low memory · importance 400
12-14 18:45:35 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-14 18:45:35 · closed by the user · importance 125 · [REMOVE TASK] remove task
```

### INFO · device · speed
```
slow frames 2.6% of 26478, frame ms p50 12.0 / p95 21.0 / p99 28.0 (120 Hz)
recorded over 454 s, 2 not measured
slow frames, avg ms: delay=4.8 anim=1.6 draw=2.3 sync=0.4 issue=9.8 swap=0.5 gpu=5.4 total=25.0
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 26 (18.3 MB)
lyrics rasters: 0.06 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.2, 5.0, 28.1
  plateau.face: 0.1, 5.4, 10.3
  Lyrics.drawRow: 0.1, 6.7, 2.1
  stage.mirror: 0.0, 0.2, 1.4
  Lyrics.drawVertices: 0.0, 0.3, 0.6
  Lyrics.layerCache: 0.0, 0.1, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.53 s, home row 0.79 s, fresh row 0.85 s
last starts:
  12-14 12:48 first frame 0.39 s, home row 78.54 s, fresh row 78.54 s
  12-14 16:00 first frame 0.47 s, home row 0.60 s, fresh row 0.63 s
  12-14 16:01 first frame 0.44 s, home row 2.99 s, fresh row 2.99 s
  12-14 16:51 first frame 0.37 s, home row 0.53 s, fresh row 1.35 s
  12-14 19:37 first frame 0.53 s, home row 0.79 s, fresh row 0.85 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 26 (18.3 MB)
lyrics rasters: 0.06 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1037.9,391.1,1429.0
plateau: 8.0,1628.0,383.1,1828.0
strip: 8.0,1840.0,383.1,1912.0
sheet: -488.9,549.0,880.0,1917.9
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 106
further ahead: 15 of 17 songs' mirrors on the phone, 18 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 175 frames
ok the player grew over 43 frames
info largest move of the pane in one frame 985dp
info music bar 64–327dp → 64–327dp
```

### PASS · player · round · player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/r2_cover.jpg
mirror seams: top: across 2.6, around 2.1, mirror texture 20.3; bottom: across 4.9, around 3.8, mirror texture 17.6; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics.jpg
```

### PASS · player · round · player · queue
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,42.4,383.1,186.4
strip: 8.0,194.4,383.1,266.4
sheet: -488.9,-419.0,880.0,949.9
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,42.4,383.1,186.4
strip: 8.0,194.4,383.1,266.4
sheet: -488.9,-419.0,880.0,949.9
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 1 s of 204 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 20 songs
in-app player (streaming scope): true
last fades (in-app player): out 114ms 8 steps, in 195ms 13 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -259s answer Computer/26d8 playing=true | -256s new play to Computer/26d8 | -239s answer Computer/26d8 playing=false | -224s answer Computer/5f7d playing=true | -221s new play to Computer/5f7d | -207s new play to Computer/5f7d | -196s answer Computer/5f7d playing=false | -158s answer Computer/5f7d playing=true | -155s new play to Computer/5f7d | -28s answer Computer/26d8 playing=true
media keys and session (last 10): -282s connected io.github.ihaival.siren.next | -282s connected io.github.ihaival.siren.next | -282s connected com.samsung.wearable.watch7plugin | -256s connected io.github.ihaival.siren.next
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 2
  PHONE app 2.10.2 (playing)
  TABLET app 2.10.2 (playing)
remote of another Siren: false
```

### INFO · playback · in-app player
```
page heartbeat: last 3s ago, worst stand-still 1000ms, stalls over 1000ms: 0
heartbeats: -114s max gap 253ms [web: open.spotify] | -103s max gap 252ms [web: open.spotify] | -93s max gap 251ms [web: open.spotify] | -83s max gap 250ms [web: open.spotify] | -73s max gap 251ms [web: open.spotify] | -63s max gap 251ms [web: open.spotify] | -53s max gap 251ms [web: open.spotify] | -43s max gap 250ms [web: open.spotify] | -33s max gap 586ms [web: open.spotify] | -23s max gap 253ms [web: open.spotify] | -13s max gap 251ms [web: open.spotify] | -3s max gap 250ms [web: open.spotify]
states (last 40): -272s playing 0.0s 2IFq [web: open.spotify] | -272s playing 0.0s 2IFq [web: open.spotify] | -272s playing 0.0s 2IFq [web: open.spotify] | -272s playing 0.0s 2IFq [web: open.spotify] | -271s playing 1.0s 2IFq [web: open.spotify] | -271s playing 1.0s 2IFq [web: open.spotify] | -270s playing 9.9s 2IFq [web: open.spotify] | -270s playing 9.9s 2IFq [web: open.spotify] | -270s playing 9.9s 2IFq [web: open.spotify] | -270s playing 9.9s 2IFq [web: open.spotify] | -264s playing 0.0s 2IFq [web: open.spotify] | -264s playing 0.0s 2IFq [web: open.spotify] | -264s playing 0.0s 2IFq [web: open.spotify] | -264s playing 0.0s 2IFq [web: open.spotify] | -264s playing 0.0s 2IFq [web: open.spotify] | -264s playing 0.0s 2IFq [web: open.spotify] | -264s playing 0.0s 2IFq [web: open.spotify] | -264s paused 0.0s 2IFq [web: open.spotify] | -263s paused 0.1s 2IFq [web: open.spotify] | -263s paused 0.1s 2IFq [web: open.spotify] | -228s playing 0.0s 2IFq [web: open.spotify] | -228s playing 0.0s 2IFq [web: open.spotify] | -228s playing 0.0s 2IFq [web: open.spotify] | -228s playing 0.0s 2IFq [web: open.spotify] | -228s playing 0.0s 2IFq [web: open.spotify] | -228s playing 0.0s 2IFq [web: open.spotify] | -226s playing 1.2s 2IFq [web: open.spotify] | -226s playing 1.2s 2IFq [web: open.spotify] | -224s paused 3.6s 2IFq [web: open.spotify] | -224s paused 3.6s 2IFq [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -22s playing 0.0s 6YRb [web: open.spotify] | -20s playing 1.1s 6YRb [web: open.spotify] | -20s playing 1.1s 6YRb [web: open.spotify]
commands (last 40): -466s connect() by Handler.handleCallback:1095 | -465s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -283s sirenRestoreVol() by SpotifyPlayback.:746 [web: open.spotify] | -282s seek(7895) by SpotifyPlayback.seek:617 [web: open.spotify] | -272s pause() by SpotifyPlayback.toggle:580 [web: open.spotify] | -264s sirenFade(0, 110, 'out') by SpotifyPlayback.:746 [web: open.spotify] | -264s seek(16649) by SpotifyPlayback.seek:617 [web: open.spotify] | -264s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -228s sirenRestoreVol() by SpotifyPlayback.:746 [web: open.spotify] | -228s seek(3989) by SpotifyPlayback.seek:617 [web: open.spotify] | -224s pause() by SpotifyPlayback.toggle:580 [web: open.spotify] | -23s sirenRestoreVol() by SpotifyPlayback.:746 [web: open.spotify] | -22s seek(7041) by SpotifyPlayback.seek:617 [web: open.spotify]
Spotify answers (last 20): -467s Computer/26d8 playing=false 260.1s -> merged | -377s Computer/26d8 playing=false 260.1s -> merged | -314s Computer/26d8 playing=false 260.1s -> merged | -259s Computer/26d8 playing=true 0.2s -> merged | -254s Computer/26d8 playing=true 1.4s -> merged | -239s Computer/26d8 playing=false 0.4s -> merged | -224s Computer/5f7d playing=true 0.5s -> merged | -217s Computer/5f7d playing=true 1.3s -> merged | -205s Computer/5f7d playing=true 1.4s -> merged | -196s Computer/5f7d playing=false 12.7s -> merged | -158s Computer/5f7d playing=true 13.7s -> merged | -154s Computer/5f7d playing=true 1.3s -> merged | -134s Computer/5f7d playing=true 11.2s -> merged | -44s Computer/5f7d playing=true 21.8s -> merged | -39s Computer/5f7d playing=true 26.4s -> merged | -28s Computer/26d8 playing=true 2.9s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 2
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/26d8, Computer/5f7d
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 2 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 183 requests, 97 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  30  PUT /me/player/play
  29  GET /me/player
  22  GET /search
  18  GET /playlists/*
  15  GET /me/top/tracks
  10  GET /me/albums
  9  GET /me/top/artists
  8  GET /me/player/recently-played
  8  GET /me/following
  8  GET /me/player/queue
  7  GET /me/player/devices
  5  PUT /me/player/seek
  3  GET /me/tracks
  3  GET /me
  3  PUT /me/player
  2  PUT /me/player/pause
  1  POST /me/playlists
  1  POST /playlists/*/items
  1  GET /me/playlists
this run by kind:
  17  GET /me/player
  9  PUT /me/player/play
  5  PUT /me/player/seek
  5  GET /me/player/devices
  2  PUT /me/player/pause
  2  GET /me/top/artists
  1  GET /me/following
  1  GET /playlists/*
  1  GET /me/player/queue
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1181 kept, pages web 0 / developer API 0, whole reads 0, cut short 0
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
record: 24 with a clip, 13 none
last question: ok none ()
last skipped: none
clip player: opens 0, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 24 judged
  56T729MtBKjclAQx3rOeBK: none: one side only (top 0 / bottom 116 of 359 rows, 31 frames, wobble 0) [asked 202x360, got 202x359, read 31/31]
  5SjNA4XCvnggm47yCdNGYe: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  6kXNnS7JJz0nAv4XEwEmQJ: none: one side only (top 0 / bottom 48 of 359 rows, 28 frames, wobble 0) [asked 202x360, got 202x359, read 28/28]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 11) [asked 202x360, got 202x359, read 18/18]
  2HBBM75Xv3o2Mqdyh1NcM0: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  2IFqUmfW8oQoKn6ToxKsMs: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  1LY3GhF0zxIVgbYEQjCbUO: none: one side only (top 0 / bottom 21 of 359 rows, 29 frames, wobble 18) [asked 202x360, got 202x359, read 29/29]
  4tZDUt8vHpvjfOXcHwOvtq: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5hKE4hbAVMP38XWjRlXZPO: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  4i56EK3bIvwnrdpumuanEC: none: one side only (top 0 / bottom 116 of 359 rows, 31 frames, wobble 0) [asked 202x360, got 202x359, read 31/31]
  7xDd7gl6AGgpiOz5trz4dM: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  1QO4QjFDpibHdYoOlTGH6x: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  2Morv8EWzWFsfbqG8vdUfy: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  3dj4wgM3cPeuLwMNHDuBon: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  7nF9c1EmRF3BNAtKDCwUAK: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  2Wop6FEmIstWTMeQb0TXcw: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  6z9CufsaIqjivAx4aK6h7R: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  48eYAbFWCsSEs3oKMAlI0h: none: band under 3 % (top 37 / bottom 7 of 359 rows, 29 frames, wobble 309) [asked 202x360, got 202x359, read 29/29]
  6BOgN046AFobs2sZV7YlRy: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  4hfIVhq0F0zFUcrbecsYmo: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  6KmrCHbuNOsdoeDOpwetr7: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  5ophZLHA9mwSZhQSmboyDN: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4PPK3VK5iDF7Vqmey65li2: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  7eFJIjNXaC7LzDwloz9WIP: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  6H0PLsSYMzDOqhLgyOlzIj: plain (first song)
  2IFqUmfW8oQoKn6ToxKsMs: plain (player shut)
  6YRbYPBqvwosSDIak2jkS7: plain (player shut)
probe: ok none ()
```

### PASS · spotify · home recent
```
seen 5 places (front spotify:album), app heard 20 songs, history asked 7 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 5770 KB)
artist releases: none yet
last artist times: none since the app started
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Kenshi Yonezu — 春が灯り - When Spring Glows (SPOTIFY); stores in turn kr, us, jp; answer from jp
  apple motion: no album, album: no album with the same artist and name (54 results)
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
web player token: token read, ends in 82787 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 8 albums with a moving cover, 12 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 1 albums with notes, 1 without; language ko; last skip: -
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 96 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 46 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 37 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 109 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 17 ms; past 1 MB: OK
```

### SKIP · youtube music · signed-in player (InnerTubeX)
```
PO tokens: minted 0
```

### PASS · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 25 rows (0 without an id)
  'Coda - Bloody Stream Acousti' / 'Agunkinz • 조회수 27만회 • 4:27' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM - JoJo's Bizar' / 'Anime Pro - Anime on Piano • 조회수 24만' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream - Coda [Jojo’s' / 'Glasses Duck • 조회수 17만회 • 1:32' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'Dance with STEEL BALL RUN' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  '【JOJO'S BIZARRE ADVENTURE 】B' / '동영상 • makoto nakamura ⇄ makocchang's' row watch, title watch, item id yes, play none, type UGC -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'coda - bloody stream // slow' / '동영상 • Monica • 조회수 10만회' row watch, title watch, item id yes, play none, type UGC -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (JoJo's Bizarr' / 'HypuMusic • Anime Lofi • 2:28' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (From "Jojo`s ' / 'Onari Miu • Anime Love (Nightcore) •' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM +4Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -3Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM +3Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -1Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM(オルゴール)' / 'Mutsuhiro Nishiwaki • アニソンベスト Vol.12' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM +1Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
--- the same without the account ---
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 14 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.08만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2529만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 459회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'JoJo's Bizarre Adventure' / '재생목록 • YouTube Music • 79곡' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'SiIvagunner - Rips Featuring' / '재생목록 • Piksita • 조회수 1만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  '포포' / '프로필 • @포포-u7q' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: none yet
```

### PASS · youtube music · start times: last songs
```
-483s warm-up: visitor id yes 253 ms, InnerTubeX built 8 ms
```

### WARN · lyrics · now playing: what was found
```
Kenshi Yonezu - 春が灯り - When Spring Glows
```

### PASS · lyrics · providers: the playing song
```
Kenshi Yonezu - 春が灯り - When Spring Glows
NetEase: 1
Genius: 1
best: NetEase · 米津玄師 - 春が灯り - When Spring Glows (204 s, synced null)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (104 ms)
lyrics-api.binimum.org 200, 1 results (745 ms)
```

### WARN · lyric video reading · recent readings
```
12-14 19:40 · auto · ZAQ - ASEED · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 19:37 · auto · Mori Calliope - MERA MERA · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 17:52 · auto · Nijigasaki High School Idol Club - 夢が僕らの太陽さ · no lyric video · 0 search hits
  note: asked: nothing usable found: search "Nijigasaki High School Idol Club 夢が僕らの太陽さ 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 0 results, 0 lyric videos
12-14 17:51 · auto · Nijigasaki High School Idol Club - 夢が僕らの太陽さ · no lyric video · 0 search hits
  note: asked: nothing usable found: search "Nijigasaki High School Idol Club 夢が僕らの太陽さ 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 0 results, 0 lyric videos
12-14 17:47 · auto · B.E.R., Teen Titans Go! - Rise Up · no lyric video · 0 search hits
  note: asked: nothing usable found: search "B.E.R. Rise Up 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 0 results, 0 lyric videos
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

### PASS · transitions · 1. landscape: player · cover
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,113.1,895.3,309.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 1.7, around 1.7, mirror texture 24.9
```

### PASS · transitions · 1. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 16.0,321.1,391.1,374.8
strip: 423.1,321.1,944.0,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau -375.1 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. portrait: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/t2_cover.jpg
mirror seams: top: across 2.6, around 2.1, mirror texture 20.3; bottom: across 4.9, around 3.8, mirror texture 17.6; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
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
cover: 376.9,57.8,749.9,430.7
plateau: 384.9,589.7,741.9,772.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-408.4,1216.1,896.9
picture: shots/t3_cover.jpg
mirror seams: top: across 2.5, around 1.9, mirror texture 17.8; bottom: across 5.6, around 3.4, mirror texture 17.6; left: across 0.2, around 2.8, mirror texture 11.0; right: at the window's border
```

### PASS · transitions · 3. unfolded: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,641.7,741.9,824.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. landscape: split · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 441.0,29.9,870.0,458.9
plateau: 446.4,466.9,864.7,649.9
strip: 446.4,661.9,864.7,733.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -95.2,-506.4,1406.3,995.1
picture: shots/t4_cover.jpg
mirror seams: top: across 2.6, around 1.9, mirror texture 17.7; bottom: across 1.7, around 3.0, mirror texture 17.5; left: across 1.7, around 2.7, mirror texture 34.9; right: at the window's border
```

### PASS · transitions · 4. landscape: split · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,518.9,864.7,701.9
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
cover: 376.9,57.8,749.9,430.7
plateau: 384.9,589.7,741.9,772.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-408.4,1216.1,896.9
picture: shots/t5_cover.jpg
mirror seams: top: across 2.5, around 1.9, mirror texture 17.8; bottom: across 5.6, around 3.4, mirror texture 17.6; left: across 0.2, around 2.8, mirror texture 11.0; right: at the window's border
```

### PASS · transitions · 5. portrait: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,641.7,741.9,824.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t5_lyrics.jpg
```

### PASS · transitions · 6. folded: player · cover
```
window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,749.9,433.5
cover: 0.0,66.8,300.0,366.7
plateau: 332.0,155.5,717.9,351.5
strip: 332.0,363.5,717.9,417.5
clip box: 0.0,0.0,300.0,433.5 (melt 15.0, plateau 32.0 from its edge)
sheet: -374.9,-308.2,674.9,741.7
picture: shots/t6_cover.jpg
mirror seams: top: across 2.5, around 2.2, mirror texture 17.5; bottom: across 4.0, around 4.4, mirror texture 17.3; left: at the window's border; right: across 1.3, around 2.0, mirror texture 24.1
```

### PASS · transitions · 6. folded: player · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,641.7,741.9,824.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 97.8,0.0,293.3,195.6
plateau: 8.0,187.2,383.1,397.2
strip: 8.0,409.2,383.1,473.2
sheet: -146.7,-244.4,537.8,440.0
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 3.7, around 5.2, mirror texture 37.5; right: across 3.5, around 3.3, mirror texture 25.1
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,231.2,383.1,441.2
strip: 8.0,453.2,383.1,517.2 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t7_lyrics.jpg
```

### PASS · transitions · 8. whole screen: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/t8_cover.jpg
mirror seams: top: across 2.6, around 2.1, mirror texture 20.3; bottom: across 4.9, around 3.8, mirror texture 17.6; left: at the window's border; right: at the window's border
```

### PASS · transitions · 8. whole screen: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t8_lyrics.jpg
```
