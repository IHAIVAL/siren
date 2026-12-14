# Siren Next self test 2.10.4 · SM-F956N
2026-12-14 23:19:35 GMT+09:00, 114 s

**1 fail · 2 warn · 53 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.10.4 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-14 23:13:34 closed by the user |  |
| INFO | device | speed | slow frames 0.7% of 22200, frame ms p50 10.0 / p95 13.5 / p99 19.5 (120 Hz) · start: first frame 0.73 s, home row 1.04 s, fresh row 1.08 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 177 frames · ok the player grew over 44 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 4 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| WARN | playback | in-app player | page worst stand-still 1650 ms, stalls 7, other Siren players: Computer/1f1d, Computer/6422 (playing) |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 355 today (145 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 131 |
| PASS | spotify | player state (/me/player) | answered | 347 |
| PASS | spotify | queue (/me/player/queue) | 10 songs | 185 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 342 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/61, albums 5/255, artists 5/147, public playlist 50 | 1233 |
| WARN | spotify | canvas | answered, no clip | 90 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=4.6 meanErr=325ms snaps=21 |  |
| PASS | spotify | home recent | seen 5 places (front spotify:album), app heard 20 songs, history asked 6 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 97 ms, songs 29 ms, page 69 ms, web motion 172 ms, photo 114 ms) | 613 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 9 | 2439 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 1 | 1667 |
| FAIL | youtube music | stream: video ci2lGX16f7Y (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 911 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 810 |
| SKIP | youtube music | what the playing song is | unknown (YouTube Music did not say) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video ci2lGX16f7Y: itag 141 AAC 258kbps 44.1kHz, 7279578 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 3250 |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | youtube music | start times: last songs | 7 events |  |
| PASS | lyrics | now playing: what was found | BetterLyrics: 72 lines synced, 72 translated |  |
| PASS | lyrics | providers: the playing song | 3 providers, 12 candidates | 5893 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 772 |
| INFO | lyric video reading | recent readings | last: no video last time (kept 14 days) (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 32 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 664 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 63 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2988 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 546 |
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
| PASS | transitions | 6. folded | 391x959dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 6. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.10.4 (code 127, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica - (YTM, 227 s, paused)
```

### INFO · device · crashes and freezes
```
12-14 23:13:34 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-14 23:13:34 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-14 19:37:05 · other (system) · importance 400 · [INVALID START] [INVALID START] killedByAm=true;No entry in mProcessNames;pendingStart=false;
12-14 19:20:11 · low memory · importance 400
12-14 18:56:56 · low memory · importance 400
```

### INFO · device · speed
```
slow frames 0.7% of 22200, frame ms p50 10.0 / p95 13.5 / p99 19.5 (120 Hz)
recorded over 359 s, 0 not measured
slow frames, avg ms: delay=10.6 anim=6.2 layout=0.4 draw=4.4 sync=0.3 issue=7.1 swap=0.4 gpu=3.6 total=32.9
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 47 (21.2 MB)
lyrics rasters: 0.13 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.1, 4.4, 39.4
  plateau.face: 0.2, 1.2, 7.3
  Lyrics.drawRow: 0.1, 1.4, 3.0
  stage.mirror: 0.0, 0.3, 1.5
  Lyrics.drawVertices: 0.0, 0.9, 1.1
  Lyrics.layerCache: 0.0, 0.1, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.73 s, home row 1.04 s, fresh row 1.08 s
last starts:
  12-14 16:00 first frame 0.47 s, home row 0.60 s, fresh row 0.63 s
  12-14 16:01 first frame 0.44 s, home row 2.99 s, fresh row 2.99 s
  12-14 16:51 first frame 0.37 s, home row 0.53 s, fresh row 1.35 s
  12-14 19:37 first frame 0.53 s, home row 0.79 s, fresh row 0.85 s
  12-14 23:13 first frame 0.73 s, home row 1.04 s, fresh row 1.08 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 47 (21.2 MB)
lyrics rasters: 0.13 lines / s, evicted before drawn 0; poured backgrounds blurred 0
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
cover: 720x720
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 1 of 1 songs' mirrors on the phone, 0 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 177 frames
ok the player grew over 44 frames
info largest move of the pane in one frame 1059dp
info music bar 10–381dp → 10–381dp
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
mirror seams: top: across 3.0, around 2.7, mirror texture 30.0; bottom: across 1.0, around 1.2, mirror texture 29.2; left: at the window's border; right: at the window's border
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
playing: false, position 5 s of 227 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 4 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -265s answer Computer/1f1d playing=true | -263s answer Computer/1f1d playing=false | -252s answer Computer/1f1d playing=true | -251s answer Computer/1f1d playing=false | -227s answer Computer/1f1d playing=true | -220s answer Computer/6422 playing=true | -213s answer this phone playing=true | -206s answer Computer/1f1d playing=true | -191s answer Computer/6422 playing=true | -177s answer Computer/6422 playing=false
media keys and session (last 10): -372s connected io.github.ihaival.siren.next | -372s connected io.github.ihaival.siren.next | -372s connected com.samsung.wearable.watch7plugin | -215s connected io.github.ihaival.siren.next | -186s connected io.github.ihaival.siren.next | -131s connected io.github.ihaival.siren.next
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 2
  PHONE app 2.10.4
  TABLET app 2.10.4 (playing)
remote of another Siren: false
```

### WARN · playback · in-app player
```
page heartbeat: last 6s ago, worst stand-still 1650ms, stalls over 1000ms: 7
heartbeats: -117s max gap 253ms [web: open.spotify] | -107s max gap 254ms [web: open.spotify] | -97s max gap 251ms [web: open.spotify] | -87s max gap 251ms [web: open.spotify] | -77s max gap 251ms [web: open.spotify] | -67s max gap 250ms [web: open.spotify] | -57s max gap 259ms [web: open.spotify] | -46s max gap 250ms [web: open.spotify] | -36s max gap 250ms [web: open.spotify] | -26s max gap 251ms [web: open.spotify] | -16s max gap 251ms [web: open.spotify] | -6s max gap 251ms [web: open.spotify]
states (last 40): -370s paused 184.7s 2TUK [web: open.spotify] | -370s paused 184.7s 2TUK [web: open.spotify] | -370s paused 184.7s 2TUK [web: open.spotify] | -369s paused 184.7s 2TUK [web: open.spotify] | -369s paused 184.7s 2TUK [web: open.spotify] | -369s paused 184.7s 2TUK [web: open.spotify] | -368s paused 184.7s 2TUK [web: open.spotify] | -367s paused 184.7s 2TUK [web: open.spotify] | -297s paused 184.7s 2TUK [web: open.spotify] | -297s paused 184.7s 2TUK [web: open.spotify] | -215s playing 0.0s 26H7 [web: open.spotify] | -215s playing 0.0s 26H7 [web: open.spotify] | -215s playing 0.0s 26H7 [web: open.spotify] | -214s playing 0.0s 26H7 [web: open.spotify] | -214s playing 0.0s 26H7 [web: open.spotify] | -214s playing 0.0s 26H7 [web: open.spotify] | -214s playing 0.0s 26H7 [web: open.spotify] | -214s playing 0.0s 26H7 [web: open.spotify] | -213s playing 1.2s 26H7 [web: open.spotify] | -213s playing 1.2s 26H7 [web: open.spotify] | -206s paused 7.9s 26H7 [web: open.spotify] | -206s paused 7.9s 26H7 [web: open.spotify] | -186s playing 0.0s 1pCc [web: open.spotify] | -186s playing 0.0s 1pCc [web: open.spotify] | -185s playing 0.0s 1pCc [web: open.spotify] | -185s playing 0.0s 1pCc [web: open.spotify] | -185s playing 0.0s 1pCc [web: open.spotify] | -185s playing 0.0s 1pCc [web: open.spotify] | -185s playing 0.0s 1pCc [web: open.spotify] | -185s playing 0.0s 1pCc [web: open.spotify] | -184s playing 1.3s 1pCc [web: open.spotify] | -184s playing 134.8s 1pCc [web: open.spotify] | -184s playing 134.8s 1pCc [web: open.spotify] | -184s playing 134.8s 1pCc [web: open.spotify] | -184s playing 134.8s 1pCc [web: open.spotify]
commands (last 40): -371s connect() by Handler.handleCallback:1095 | -370s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -215s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -215s seek(4991) by SpotifyPlayback.seek:627 [web: open.spotify] | -206s pause() by SpotifyPlayback.toggle:590 [web: open.spotify] | -186s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -186s seek(6005) by SpotifyPlayback.seek:627 [web: open.spotify] | -184s seek(134801) by SpotifyPlayback.seek:627 [web: open.spotify] | -181s pause() by SpotifyPlayback.toggle:590 [web: google search, open.spotify]
Spotify answers (last 20): -251s Computer/1f1d playing=false 5.9s -> merged | -245s Computer/1f1d playing=false 5.9s -> merged | -227s Computer/1f1d playing=true 1.5s -> merged | -225s Computer/1f1d playing=true 2.6s -> merged | -220s Computer/6422 playing=true 0.0s -> merged | -213s this phone playing=true 1.0s -> merged | -211s this phone playing=true 2.5s -> merged | -206s Computer/1f1d playing=true 0.3s -> merged | -205s Computer/1f1d playing=true 0.5s -> merged | -204s Computer/1f1d playing=true 1.3s -> merged | -195s Computer/1f1d playing=true 0.9s -> merged | -193s Computer/1f1d playing=true 2.4s -> merged | -191s Computer/6422 playing=true 0.9s -> merged | -181s Computer/6422 playing=true 0.2s -> ignored (older than a command) | -181s Computer/6422 playing=true 0.6s -> ignored (older than a command) | -181s Computer/6422 playing=true 0.8s -> merged | -177s Computer/6422 playing=false 146.4s -> merged | -141s Computer/6422 playing=false 147.4s -> merged | -137s Computer/6422 playing=false 147.4s -> merged | -134s Computer/6422 playing=false 147.4s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 2
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/1f1d, Computer/6422 (playing)
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 0 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 355 requests, 145 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  80  GET /me/player
  71  PUT /me/player/play
  30  GET /me/top/tracks
  23  GET /search
  23  GET /me/player/queue
  21  GET /me/player/devices
  19  GET /playlists/*
  16  GET /me/player/recently-played
  15  GET /me/albums
  15  GET /me/following
  14  GET /me/top/artists
  6  GET /me/tracks
  5  PUT /me/player/seek
  4  GET /me
  4  PUT /me/player
  3  GET /me/playlists
  2  POST /me/playlists
  2  POST /playlists/*/items
  2  PUT /me/player/pause
this run by kind:
  30  GET /me/player
  2  PUT /me/player/play
  1  PUT /me/player
  1  GET /me/player/devices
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
record: 37 with a clip, 29 none
last question: none yet
last skipped: no Spotify song for this YouTube Music song
clip player: opens 0, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 37 judged
  15JINEqzVMv3SvJTAXAKED: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  1LY3GhF0zxIVgbYEQjCbUO: none: one side only (top 0 / bottom 21 of 359 rows, 29 frames, wobble 18) [asked 202x360, got 202x359, read 29/29]
  4tZDUt8vHpvjfOXcHwOvtq: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1v7L65Lzy0j0vdpRjJewt1: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5hKE4hbAVMP38XWjRlXZPO: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  1QO4QjFDpibHdYoOlTGH6x: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  2Morv8EWzWFsfbqG8vdUfy: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  0bv6tutpCuYApSXTF0AKrP: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  7nF9c1EmRF3BNAtKDCwUAK: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  48eYAbFWCsSEs3oKMAlI0h: none: band under 3 % (top 37 / bottom 7 of 359 rows, 29 frames, wobble 309) [asked 202x360, got 202x359, read 29/29]
  6BOgN046AFobs2sZV7YlRy: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  4hfIVhq0F0zFUcrbecsYmo: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  6KmrCHbuNOsdoeDOpwetr7: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  3PwP6EYIGpE87iXiNVKSJY: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5ophZLHA9mwSZhQSmboyDN: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4PPK3VK5iDF7Vqmey65li2: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  56T729MtBKjclAQx3rOeBK: none: one side only (top 0 / bottom 116 of 359 rows, 31 frames, wobble 0) [asked 202x360, got 202x359, read 31/31]
  5SjNA4XCvnggm47yCdNGYe: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  6kXNnS7JJz0nAv4XEwEmQJ: none: one side only (top 0 / bottom 48 of 359 rows, 28 frames, wobble 0) [asked 202x360, got 202x359, read 28/28]
  1CC9gpmBhKRr9SzYEfStct: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  7lQ8MOhq6IN2w8EYcFNSUk: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 11) [asked 202x360, got 202x359, read 18/18]
  2HBBM75Xv3o2Mqdyh1NcM0: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  2IFqUmfW8oQoKn6ToxKsMs: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  6Sj8igey2JUWN6HtmiADtq: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  1DIXPcTDzTj8ZMHt3PDt8p: none (17 frames) [asked 202x360, got 202x359, read 17/17]
  4i56EK3bIvwnrdpumuanEC: none: one side only (top 0 / bottom 116 of 359 rows, 31 frames, wobble 0) [asked 202x360, got 202x359, read 31/31]
  7xDd7gl6AGgpiOz5trz4dM: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  3dj4wgM3cPeuLwMNHDuBon: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  2YaiY5Cr8IFv0X0YRZDNzV: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2Wop6FEmIstWTMeQb0TXcw: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  6y3ZWLQTlgRUqqNKBt3WgO: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  6z9CufsaIqjivAx4aK6h7R: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  6pdUfehrxvlrMaNBmNiaJb: none: edge not bright (top 17 / bottom 17 of 358 rows, 32 frames, wobble 0) [asked 165x360, got 165x358, read 32/32]
  7FIWs0pqAYbP91WWM0vlTQ: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7eFJIjNXaC7LzDwloz9WIP: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  2TUKLEXyjtKOmTjJupAexh: plain (first song)
  26H7pT0IHTko0AA3A35S73: plain (player shut)
  1pCcNaCodPssCc8Aq68gPS: plain (player shut)
  LEr8Z1tCSmk: plain (player shut)
  lpa-OXAukNg: dissolve
  ci2lGX16f7Y: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 75 %
probe: ok none ()
```

### PASS · spotify · home recent
```
seen 5 places (front spotify:album), app heard 20 songs, history asked 6 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: 노래 · Vaundy: match: no artist with these songs (early, not kept)
my artists kept: 0 / 0, 0 KB (others 6381 KB)
artist releases: none yet
last artist times: playing song, 노래 · Vaundy (early): search us 222 ms, search jp 27 ms
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Vaundy —  (YTM); stores in turn kr, us, jp; answer from jp
  apple motion: no album, album: no artist or album name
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
web player token: token read, ends in 82573 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 9 albums with a moving cover, 18 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 1 albums with notes, 1 without; language ko; last skip: -
```

### FAIL · youtube music · stream: video ci2lGX16f7Y (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3661179 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3661179 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 160 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 46 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 86 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 52 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 39 ms; past 1 MB: OK
```

### PASS · youtube music · signed-in player (InnerTubeX)
```
PO tokens: minted 0
```

### PASS · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 25 rows (0 without an id)
  'Coda - Bloody Stream Acousti' / 'Agunkinz • 조회수 27만회 • 4:27' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream - Coda [Jojo’s' / 'Glasses Duck • 조회수 17만회 • 1:32' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM - JoJo's Bizar' / 'Anime Pro - Anime on Piano • 조회수 24만' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'JoJo's Bizarre Adventure Op ' / '동영상 • Idk Pochiツ • 조회수 50만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  '【JOJO'S BIZARRE ADVENTURE 】B' / '동영상 • makoto nakamura ⇄ makocchang's' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Hayan Oh - Anime • 조회수 45만회' row watch, title watch, item id yes, play none, type UGC -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (Bounce Remix)' / 'jason miller • Accel+ • 4:15' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda Piano Trio • ebony & ivory • 4:' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Roundabout (2008 Remaster)' / 'Yes • Fragile • 8:36' row watch, title watch, item id yes, play none, type ATV -> SONG
  'The traitor Requiem (CPT Cov' / 'Coda Piano Trio • Coda Piano Trio • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (From "Jojo`s ' / 'Onari Miu • Anime Love (Nightcore) •' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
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
-385s warm-up: visitor id none 4 ms, InnerTubeX built 8 ms
-139s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 3840 ms [visitor id 241 ms, InnerTubeX answered 3531 ms, range past 1 MB came 67 ms]
-139s video LEr8Z1tCSmk: player had the address after 3840 ms, ready to play 124 ms later
-90s video lpa-OXAukNg: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 2388 ms [visitor id 0 ms, InnerTubeX answered 2293 ms, range past 1 MB came 94 ms]
-90s video lpa-OXAukNg: player had the address after 2389 ms, ready to play 53 ms later
-86s video ci2lGX16f7Y: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 1955 ms [visitor id 0 ms, InnerTubeX answered 1821 ms, range past 1 MB came 134 ms]
-86s video ci2lGX16f7Y: player had the address after 1956 ms, ready to play 26 ms later
```

### PASS · lyrics · now playing: what was found
```
Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica -
source: BetterLyrics, 72 lines, synced true, word timing true, translated lines 72, pronunciation true
credit lines: 0, first sung line at 521 ms, made for a 224 s recording (song 227 s)
linked by hand: no
last lines: 205205ms 落ちてく過去は鮮明で | 208515ms 見せたい未来は繊細で | 211637ms すぎてく日々には鈍感な君へ
page on synced lines (this run):
retime NetEase: synced 46 lines, last 208776ms 見せたい未来は繊細で | 212003ms すぎてく日々には鈍感な君へ | 220129ms -
  page 66 lines, found 66, last 眠くないまだね | そんな夜に歌う | 怪獣の歌
  page lines left out 0
  synced lines kept without page text 6; result 72 lines, last 205575ms 落ちてく過去は鮮明で | 208776ms 見せたい未来は繊細で | 212003ms すぎてく日々には鈍感な君へ
lyric video reading: not asked: no lyric video with Korean lines when last asked (kept 14 days)
apple ttml: skipped (nothing there lately), isrc from none
lyrics lookup times:
怪獣の花唄 - replica -: first 0.3 s, all 0.6 s (translation)
Kaiju no Hanauta: first 0.3 s, all 6.2 s (translation)
怪獣の花唄 / 常闇トワ (cover): first 7.2 s, all 7.2 s
怪獣の花唄 - Kaiju no Hanauta: first 2.7 s, all 5.7 s (translation)
「怪獣の花唄」 - 音乃瀬奏（cover）: first 10.6 s, all 10.6 s
怪獣の花唄 - replica - - Kaiju no H: first 1.8 s, all 1.8 s (translation)
【hololive歌曲翻譯/星街彗星】怪獸の花唄 - Vau: first 1.5 s, all 1.5 s (skipped past)
【hololive歌曲翻譯/星街彗星】怪獸の花唄 - Vau: first 6.9 s, all 6.9 s
怪獣の花唄: first 18.5 s, all 18.5 s (translation)
synced sources over the last songs:
apple_ttml: shown 2, answered 2, nothing 6, not waited for 0, skipped 0 (of 8 songs)
lyricsplus: shown 0, answered 0, nothing 6, not waited for 2, skipped 0 (of 8 songs)
betterlyrics: shown 1, answered 1, nothing 5, not waited for 2, skipped 0 (of 8 songs)
portato: shown 0, answered 0, nothing 6, not waited for 2, skipped 0 (of 8 songs)
unison: shown 0, answered 0, nothing 6, not waited for 2, skipped 0 (of 8 songs)
ytm_lyrics: shown 0, answered 2, nothing 6, not waited for 0, skipped 0 (of 8 songs)
netease: shown 1, answered 2, nothing 4, not waited for 2, skipped 0 (of 8 songs)
lrclib: shown 0, answered 1, nothing 4, not waited for 3, skipped 0 (of 8 songs)
qq: shown 0, answered 0, nothing 4, not waited for 4, skipped 0 (of 8 songs)
kugou: shown 0, answered 0, nothing 7, not waited for 1, skipped 0 (of 8 songs)
```

### PASS · lyrics · providers: the playing song
```
Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica -
LRCLIB: 1
NetEase: 10
Genius: 1
best: LRCLIB · Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica - (223 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (82 ms)
lyrics-api.binimum.org 200, 1 results (688 ms)
```

### INFO · lyric video reading · recent readings
```
12-14 23:19 · auto · 아이리 칸나 - 怪獣の花唄 · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
12-14 23:18 · auto · Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica - · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
12-14 23:15 · auto · Vaundy - 怪獣の花唄 - replica - · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
12-14 23:13 · auto · King Crimson - 극락정토 - Vaundy / Live at 武道館 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 22:22 · auto · Vaundy - 1リッター分の愛をこめて · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 1.7, around 1.6, mirror texture 16.8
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
mirror seams: top: across 3.0, around 2.7, mirror texture 30.0; bottom: across 1.0, around 1.2, mirror texture 29.2; left: at the window's border; right: at the window's border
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
mirror seams: top: across 2.9, around 2.4, mirror texture 27.5; bottom: across 1.2, around 1.4, mirror texture 29.1; left: across 0.2, around 0.3, mirror texture 11.0; right: at the window's border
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
mirror seams: top: across 2.9, around 2.1, mirror texture 27.8; bottom: across 0.6, around 1.1, mirror texture 29.2; left: across 0.6, around 0.4, mirror texture 10.8; right: at the window's border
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
mirror seams: top: across 2.9, around 2.4, mirror texture 27.5; bottom: across 1.2, around 1.4, mirror texture 29.1; left: across 0.2, around 0.3, mirror texture 11.0; right: at the window's border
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
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/t6_cover.jpg
mirror seams: top: across 3.0, around 2.7, mirror texture 30.0; bottom: across 1.0, around 1.2, mirror texture 29.2; left: at the window's border; right: at the window's border
```

### PASS · transitions · 6. folded: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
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
mirror seams: top: at the window's border; bottom: under the plateau; left: across 1.6, around 1.3, mirror texture 18.9; right: across 4.0, around 3.0, mirror texture 17.3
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
mirror seams: top: across 3.0, around 2.7, mirror texture 30.0; bottom: across 1.0, around 1.2, mirror texture 29.2; left: at the window's border; right: at the window's border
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
