# Siren Next self test 2.11.0 · SM-G986N
2026-12-15 09:06:02 GMT+09:00, 95 s

**1 fail · 4 warn · 39 pass · 2 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.11.0 · SM-G986N · Android 13 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-15 03:41:31 other (system) |  |
| INFO | device | speed | slow frames 12.9% of 28333, frame ms p50 13.5 / p95 22.0 / p99 38.5 (120 Hz) · start: first frame 9.90 s, home row 10.19 s, fresh row 10.93 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 384x853 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 74 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 175 frames · ok the player grew over 41 frames |  |
| PASS | player | round · player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · player · queue | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 5 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| WARN | playback | in-app player | page worst stand-still 185338 ms, stalls 6, other Siren players: Computer/0dc7, Computer/ad14 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 198 today (8 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 81 |
| PASS | spotify | player state (/me/player) | answered | 294 |
| PASS | spotify | queue (/me/player/queue) | 10 songs | 255 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 185 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/61, albums 5/255, artists 5/147, public playlist 50 | 925 |
| WARN | spotify | canvas | answered, no clip | 106 |
| PASS | player | skip trace | 1 presses, each the song expected |  |
| INFO | player | lyric clock | lyricClock: reports/min=6.0 meanErr=331ms snaps=37 |  |
| PASS | spotify | home recent | seen 3 places (front spotify:album), app heard 4 songs, history asked 9 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 49 ms, songs 26 ms, page 1133 ms, web motion 52 ms, photo 116 ms) | 2071 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 1 | 2140 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 1 | 2781 |
| FAIL | youtube music | stream: video lpa-OXAukNg (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 882 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 747 |
| SKIP | youtube music | what the playing song is | unknown (YouTube Music did not say) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video lpa-OXAukNg: itag 251 Opus 145kbps 48kHz, 3685412 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top SONG, songs 29, videos 0, artists 4, albums 3, playlists 4; plain: 1 card, shelves [], | 2255 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | 7 events |  |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| PASS | lyrics | providers: the playing song | 1 providers, 8 candidates | 1009 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 550 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1048 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 560 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 60 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2475 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet |  |
| PASS | transitions | 1. landscape | 853x384dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 384x853dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen | 384x433dp, kept |  |
| PASS | transitions | 3. split screen: player · cover | window 384x433 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen: player · lyrics | window 384x433 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 384x853dp, kept |  |
| PASS | transitions | 4. whole screen: player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.11.0 (code 132, fast)
device: samsung SM-G986N (y2q), Android 13 / API 33, One UI 5.1
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 384x853dp, density 2.8125, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Kanade Ch. 音乃瀬奏 ‐ ReGLOSS - 「怪獣の花唄」 - 音乃瀬奏（cover） (YTM, 228 s, paused)
```

### INFO · device · crashes and freezes
```
12-15 03:41:31 · other (system) · importance 300 · 86 MB · isolated not needed
12-15 03:41:31 · closed by the user · importance 400 · 266 MB · kill background
12-15 02:32:11 · other (system) · importance 300 · 213 MB · isolated not needed
12-15 02:32:11 · closed by the user · importance 125 · 230 MB · stop io.github.ihaival.siren.next due to installPackageLI
12-15 00:37:53 · closed by the user · importance 300 · 82 MB · remove task
```

### INFO · device · speed
```
slow frames 12.9% of 28333, frame ms p50 13.5 / p95 22.0 / p99 38.5 (120 Hz)
recorded over 554 s, 0 not measured
slow frames, avg ms: delay=2.9 anim=1.2 draw=1.2 issue=6.7 swap=1.6 gpu=8.7 total=24.6
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 65 (55.6 MB)
lyrics rasters: 0.12 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  Lyrics.drawRow: 0.1, 1.5, 176.2
  stage: 0.1, 6.2, 166.4
  plateau.face: 0.1, 2.9, 154.3
  Lyrics.drawVertices: 0.0, 0.9, 59.7
  stage.mirror: 0.0, 0.1, 8.6
  canvas.ambient: 0.0, 0.2, 5.9
  Lyrics.layerCache: 0.0, 0.1, 0.1
main-thread log off (Settings > Debug)

this start: first frame 9.90 s, home row 10.19 s, fresh row 10.93 s
last starts:
  12-14 19:38 first frame 0.12 s, home row 68.92 s, fresh row 68.92 s
  12-14 23:14 first frame 39.82 s, home row 40.13 s, fresh row 40.22 s
  12-15 00:43 first frame 1.08 s, home row 1.28 s, fresh row 1.29 s
  12-15 02:32 first frame 0.32 s, home row 0.60 s, fresh row 0.73 s
  12-15 08:56 first frame 9.90 s, home row 10.19 s, fresh row 10.93 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 65 (55.6 MB)
lyrics rasters: 0.12 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 384x853 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pages: 0.0,0.0,384.0,853.3
pane: 0.0,861.3,384.0,1714.7
cover: 0.0,887.3,384.0,1271.3
plateau: 8.0,1378.7,376.0,1578.7
strip: 8.0,1590.7,376.0,1662.7
sheet: -480.0,407.3,864.0,1751.3
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 720x720
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 74
further ahead: 2 of 2 songs' mirrors on the phone, 3 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 175 frames
ok the player grew over 41 frames
info largest move of the pane in one frame 926dp
info music bar 64–320dp → 64–320dp
```

### PASS · player · round · player · cover
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,517.3,376.0,717.3
strip: 8.0,729.3,376.0,801.3
sheet: -480.0,-454.0,864.0,890.0
picture: shots/r2_cover.jpg
mirror seams: top: across 2.0, around 1.4, mirror texture 11.5; bottom: across 2.6, around 1.7, mirror texture 6.9; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,569.3,376.0,769.3
strip: 8.0,781.3,376.0,853.3 content=0.0
sheet: -52.0,-42.0,172.0,182.0
picture: shots/r2_lyrics.jpg
```

### PASS · player · round · player · queue
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,30.0,376.0,174.0
strip: 8.0,182.0,376.0,254.0
sheet: -480.0,-454.0,864.0,890.0
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,30.0,376.0,174.0
strip: 8.0,182.0,376.0,254.0
sheet: -480.0,-454.0,864.0,890.0
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: false, position 14 s of 228 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 5 songs
in-app player (streaming scope): true
last fades (in-app player): out 131ms 8 steps, in 183ms 12 steps, out 115ms 8 steps, in 195ms 13 steps, out 114ms 8 steps, in 190ms 12 steps, out 113ms 7 steps, in 193ms 9 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -248s answer Computer/0dc7 playing=true | -238s answer Computer/ad14 playing=true | -231s answer this phone playing=true | -228s answer Computer/0dc7 playing=true | -220s answer this phone playing=true | -203s answer Computer/0dc7 playing=true | -164s answer Computer/0dc7 playing=false | -128s answer this phone playing=true | -98s answer Computer/ad14 playing=true | -90s answer this phone playing=true
media keys and session (last 10): -577s connected io.github.ihaival.siren.next | -566s connected io.github.ihaival.siren.next | -232s connected io.github.ihaival.siren.next | -222s connected io.github.ihaival.siren.next | -152s connected io.github.ihaival.siren.next | -92s connected io.github.ihaival.siren.next | -92s connected io.github.ihaival.siren.next | -39s connected io.github.ihaival.siren.next
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 2
  TABLET app 2.11.0
  FOLDABLE app 2.11.0
remote of another Siren: false
```

### WARN · playback · in-app player
```
page heartbeat: last 5s ago, worst stand-still 185338ms, stalls over 1000ms: 6
heartbeats: -116s max gap 251ms [web: open.spotify] | -106s max gap 281ms [web: open.spotify] | -96s max gap 349ms [web: open.spotify] | -86s max gap 252ms [web: open.spotify] | -76s max gap 253ms [web: open.spotify] | -66s max gap 250ms [web: open.spotify] | -55s max gap 251ms [web: open.spotify] | -45s max gap 251ms [web: open.spotify] | -35s max gap 251ms [web: open.spotify] | -25s max gap 252ms [web: open.spotify] | -15s max gap 251ms [web: open.spotify] | -5s max gap 251ms [web: open.spotify]
states (last 40): -221s playing 3.4s 5hKE [web: open.spotify] | -220s playing 4.4s 5hKE [web: open.spotify] | -220s playing 4.4s 5hKE [web: open.spotify] | -216s playing 0.0s 4PPK [web: open.spotify] | -216s playing 0.0s 4PPK [web: open.spotify] | -216s playing 0.0s 4PPK [web: open.spotify] | -216s playing 0.0s 4PPK [web: open.spotify] | -216s playing 0.0s 4PPK [web: open.spotify] | -216s playing 0.0s 4PPK [web: open.spotify] | -215s playing 0.0s 4PPK [web: open.spotify] | -215s playing 0.0s 4PPK [web: open.spotify] | -214s playing 1.0s 4PPK [web: open.spotify] | -214s playing 1.0s 4PPK [web: open.spotify] | -204s paused 11.5s 4PPK [web: open.spotify] | -203s paused 11.5s 4PPK [web: open.spotify] | -141s playing 2.6s 1pCc [web: open.spotify] | -141s playing 2.6s 1pCc [web: open.spotify] | -141s playing 2.6s 1pCc [web: open.spotify] | -141s playing 0.7s 1pCc [web: open.spotify] | -141s playing 0.7s 1pCc [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -115s playing 0.7s 2NFg [web: open.spotify] | -115s playing 0.7s 2NFg [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -115s playing 0.0s 2NFg [web: open.spotify] | -113s playing 1.1s 2NFg [web: open.spotify] | -113s playing 1.1s 2NFg [web: open.spotify] | -110s playing 0.0s 1pCc [web: google search, open.spotify] | -110s playing 0.0s 1pCc [web: google search, open.spotify] | -110s playing 0.0s 1pCc [web: google search, open.spotify] | -110s playing 0.0s 1pCc [web: google search, open.spotify] | -100s playing 0.0s 1pCc [web: open.spotify] | -92s playing 16.7s 1pCc [web: open.spotify] | -92s playing 16.7s 1pCc [web: open.spotify] | -92s playing 16.7s 1pCc [web: open.spotify]
commands (last 40): -567s activateElement() by Handler.handleCallback:942 | -256s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: open.spotify] | -255s sirenFade(1, 180, 'in') by Handler.handleCallback:942 [web: open.spotify] | -249s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -233s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -228s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -222s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -216s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: google search, open.spotify] | -216s sirenFade(1, 180, 'in') by Handler.handleCallback:942 [web: open.spotify] | -204s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -141s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -141s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: open.spotify] | -141s sirenFade(1, 180, 'in') by Handler.handleCallback:942 [web: open.spotify] | -129s seek(97291) by SpotifyPlayback.seek:664 [web: open.spotify] | -116s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: open.spotify] | -115s sirenFade(1, 180, 'in') by Handler.handleCallback:942 [web: open.spotify] | -110s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: google search, open.spotify] | -110s sirenFade(1, 180, 'in') by Handler.handleCallback:942 [web: google search, open.spotify] | -101s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -92s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -78s pause() by SpotifyPlayback.yieldToOther:207 [web: open.spotify] | -72s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -72s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -65s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -42s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify]
Spotify answers (last 20): -262s this phone playing=true 37.7s -> merged | -254s this phone playing=true 46.1s -> merged | -248s Computer/0dc7 playing=true 51.7s -> merged | -238s Computer/ad14 playing=true 57.7s -> merged | -231s this phone playing=true 64.9s -> merged | -228s Computer/0dc7 playing=true 67.5s -> merged | -224s Computer/0dc7 playing=true 0.9s -> merged | -220s this phone playing=true 4.4s -> merged | -213s this phone playing=true 2.6s -> merged | -203s Computer/0dc7 playing=true 11.4s -> merged | -191s Computer/0dc7 playing=true 1.4s -> merged | -180s Computer/0dc7 playing=true 11.8s -> merged | -176s Computer/0dc7 playing=true 1.1s -> merged | -164s Computer/0dc7 playing=false 10.8s -> merged | -159s Computer/0dc7 playing=false 10.8s -> merged | -154s Computer/0dc7 playing=false 10.8s -> merged | -128s this phone playing=true 13.7s -> merged | -99s this phone playing=true 0.0s -> merged | -98s Computer/ad14 playing=true 10.2s -> merged | -90s this phone playing=true 16.7s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 5
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/0dc7, Computer/ad14
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 13 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 198 requests, 8 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  157  GET /me/player
  15  PUT /me/player/play
  6  GET /me/player/queue
  6  GET /me/player/devices
  3  PUT /me/player
  2  PUT /me/player/pause
  2  GET /me/player/recently-played
  2  GET /me/albums
  2  GET /me/following
  1  PUT /me/player/seek
  1  GET /playlists/*
  1  GET /me/tracks
this run by kind:
  22  GET /me/player
  9  PUT /me/player/play
  4  GET /me/player/queue
  1  GET /me/albums
  1  PUT /me/player
  1  GET /me/player/devices
  1  GET /me/player/recently-played
  1  GET /me/following
  1  GET /playlists/*
  1  GET /me/tracks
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
setting: wifi, page usable: true, web signed in: true
record: 13 with a clip, 12 none
last question: ok none ()
last skipped: no Spotify song for this YouTube Music song
clip player: opens 7, errors 0, reopened 0, surface back 0
canvas bands: 1 banded / 13 judged
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  5SjNA4XCvnggm47yCdNGYe: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  5hKE4hbAVMP38XWjRlXZPO: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  7xDd7gl6AGgpiOz5trz4dM: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  2Morv8EWzWFsfbqG8vdUfy: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  1QO4QjFDpibHdYoOlTGH6x: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  2Wop6FEmIstWTMeQb0TXcw: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  48eYAbFWCsSEs3oKMAlI0h: none: band under 3 % (top 37 / bottom 7 of 359 rows, 29 frames, wobble 309) [asked 202x360, got 202x359, read 29/29]
  6BOgN046AFobs2sZV7YlRy: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  6KmrCHbuNOsdoeDOpwetr7: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  7cWVqmQm6VGILugHa4jbBu: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4PPK3VK5iDF7Vqmey65li2: none (23 frames) [asked 202x360, got 202x359, read 23/23]
canvas place: cover 50 %, main 0 %
stage changes:
  5hKE4hbAVMP38XWjRlXZPO: dissolve
  4PPK3VK5iDF7Vqmey65li2: dissolve
  1pCcNaCodPssCc8Aq68gPS: dissolve
  26H7pT0IHTko0AA3A35S73: dissolve
  RhN3PZCgjiY: dissolve
  1pCcNaCodPssCc8Aq68gPS: dissolve
  2NFgZXeRjcqV91SaBIZ3cI: plain (player shut)
  1pCcNaCodPssCc8Aq68gPS: plain (player shut)
  LEr8Z1tCSmk: slide
  lpa-OXAukNg: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 25 / 50 / 76 %
clip changes:
  5hKE4hbAVMP38XWjRlXZPO: slide, came in as still, first frame still, clip's first picture 211 ms at 21 ms
  4PPK3VK5iDF7Vqmey65li2: slide, came in as cover, first frame cover, clip's first picture 267 ms at 35 ms
  1pCcNaCodPssCc8Aq68gPS: slide, came in as cover, first frame cover, clip's first picture 218 ms at 12 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  1pCcNaCodPssCc8Aq68gPS: slide, came in as cover, first frame cover, clip's first picture 197 ms at 20 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  1pCcNaCodPssCc8Aq68gPS: no slide, came in as still, first frame still, clip's first picture 235 ms at 35 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  1pCcNaCodPssCc8Aq68gPS: no slide, came in as still, first frame still, clip's first picture 147 ms at 19 ms
  -: slide, came in as no clip, first frame cover, clip's first picture -
probe: ok none ()
```

### PASS · player · skip trace
```
⏭ slide · asked 0 ms · state 77 ms · screen - · art whole · expected ytm:LEr8Z1tCSmk · player next spotify:2Morv8EWzWFsfbqG8vdUfy · came ytm:LEr8Z1tCSmk (as expected)
```

### PASS · spotify · home recent
```
seen 3 places (front spotify:album), app heard 4 songs, history asked 9 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 1085 KB)
artist releases: none yet
last artist times: none since the app started
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Kanade Ch. 音乃瀬奏 ‐ ReGLOSS —  (YTM); stores in turn kr, us, jp; answer from jp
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
web player token: token read, ends in 86052 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 1 albums with a moving cover, 8 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album: kr: no album with the same artist and name (0 results); us: search HTTP 429; jp: search HTTP 429; kr web: no album with the same artist and name (3 results); us web: no album with the same artist and name (3 results)
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 1 albums with notes, 0 without; language ko; last skip: -
```

### FAIL · youtube music · stream: video lpa-OXAukNg (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3679159 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3679159 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 139 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 41 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 60 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 45 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 36 ms; past 1 MB: OK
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
  'The traitor Requiem (CPT Cov' / 'Coda Piano Trio • Coda Piano Trio • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda Piano Trio • ebony & ivory • 4:' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Roundabout (2008 Remaster)' / 'Yes • Fragile • 8:36' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda • JOJO'S BIZARRE ADVENTURE -The' row watch, title watch, item id yes, play none, type ATV -> SONG
--- the same without the account ---
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 14 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.08만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2529만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'JoJo's Bizarre Adventure' / '재생목록 • YouTube Music • 79곡' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 459회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'SiIvagunner - Rips Featuring' / '재생목록 • Piksita • 조회수 1만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  '포포' / '프로필 • @포포-u7q' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top SONG, songs 29, videos 0, artists 4, albums 3, playlists 4; plain: 1 card, shelves [], 26 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-154s album pages for '怪獣の花唄': 3 albums answered, opened '怪獣の花唄' 1 rows, 1 to play ['怪獣の花唄' by 'Vaundy' 0s] | '怪獣の花唄(ガイド無しカラオケ)[原曲歌手:Vaundy]' 11 rows, 11 to play ['怪獣の花唄(原曲歌手:Vaundy)[ガイド無しカラオケ' by '歌っちゃ王' 0s; '怪獣の花唄+1Key(原曲歌手:Vaundy)[ガイド無' by '歌っちゃ王' 0s; '怪獣の花唄+2Key(原曲歌手:Vaundy)[ガイド無' by '歌っちゃ王' 0s]
-154s want '怪獣の花唄' / 'Vaundy' 248s: took ATV '怪獣の花唄' by 'Vaundy' 0s on '怪獣の花唄' (from its album's page)
```

### PASS · youtube music · start times: last songs
```
-590s warm-up: visitor id yes 294 ms, InnerTubeX built 73 ms
-162s video RhN3PZCgjiY: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 3162 ms [visitor id 0 ms, InnerTubeX answered 3060 ms, range past 1 MB came 101 ms]
-161s video RhN3PZCgjiY: player had the address after 3163 ms, ready to play 52 ms later
-89s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 2186 ms [visitor id 0 ms, InnerTubeX answered 2096 ms, range past 1 MB came 89 ms]
-89s video LEr8Z1tCSmk: player had the address after 2184 ms, ready to play 53 ms later
-50s video lpa-OXAukNg: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 1734 ms [visitor id 0 ms, InnerTubeX answered 1636 ms, range past 1 MB came 97 ms]
-50s video lpa-OXAukNg: player had the address after 1735 ms, ready to play 56 ms later
```

### WARN · lyrics · now playing: what was found
```
Kanade Ch. 音乃瀬奏 ‐ ReGLOSS - 「怪獣の花唄」 - 音乃瀬奏（cover）
```

### PASS · lyrics · providers: the playing song
```
Kanade Ch. 音乃瀬奏 ‐ ReGLOSS - 「怪獣の花唄」 - 音乃瀬奏（cover）
QQ Music: 8
best: QQ Music · メガテラ･ゼロ - 怪獣の花唄 (225 s, synced null)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (85 ms)
lyrics-api.binimum.org 200, 1 results (465 ms)
```

### INFO · lyric video reading · recent readings
```
12-15 09:02 · auto · Imagine Dragons, J Balvin - Eyes Closed (feat. J Balvin) · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-15 09:02 · auto · Imagine Dragons - Fire in These Hills · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-15 08:57 · auto · Imagine Dragons - In Your Corner · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-15 02:34 · auto · Imagine Dragons - Rise Up · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-15 02:33 · auto · Imagine Dragons - Rise Up · waits for charging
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
window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=24.177778, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,853.3,384.0
cover: 0.0,0.0,384.0,384.0
plateau: 435.2,106.0,821.3,302.0
strip: 435.2,314.0,821.3,368.0
clip box: 0.0,0.0,384.0,384.0 (melt 19.2, plateau 51.2 from its edge)
sheet: -480.0,-480.0,864.0,864.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 7.8, around 3.9, mirror texture 31.9
```

### PASS · transitions · 1. landscape: player · lyrics
```
window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=24.177778, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,853.3,384.0
cover: 0.0,0.0,384.0,384.0
plateau: 16.0,314.0,384.0,367.7
strip: 416.0,314.0,837.3,368.0
clip box: 0.0,0.0,384.0,384.0 (melt 19.2, plateau -368.0 from its edge)
sheet: -480.0,-480.0,864.0,864.0
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. portrait: player · cover
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,517.3,376.0,717.3
strip: 8.0,729.3,376.0,801.3
sheet: -480.0,-454.0,864.0,890.0
picture: shots/t2_cover.jpg
mirror seams: top: across 2.0, around 1.4, mirror texture 11.5; bottom: across 2.6, around 1.7, mirror texture 6.9; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,569.3,376.0,769.3
strip: 8.0,781.3,376.0,853.3 content=0.0
sheet: -52.0,-42.0,172.0,182.0
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. split screen: player · cover
```
window 384x433 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=0.0, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,433.4
cover: 96.0,0.0,288.0,192.0
plateau: 8.0,95.4,376.0,305.4
strip: 8.0,317.4,376.0,381.4
sheet: -144.0,-240.0,528.0,432.0
picture: shots/t3_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 5.7, around 5.7, mirror texture 20.2; right: across 12.3, around 8.3, mirror texture 40.9
```

### PASS · transitions · 3. split screen: player · lyrics
```
window 384x433 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=0.0, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,433.4
cover: 28.0,12.0,92.0,76.0
plateau: 8.0,139.4,376.0,349.4
strip: 8.0,361.4,376.0,425.4 content=0.0
sheet: -52.0,-68.0,172.0,156.0
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. whole screen: player · cover
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,517.3,376.0,717.3
strip: 8.0,729.3,376.0,801.3
sheet: -480.0,-454.0,864.0,890.0
picture: shots/t4_cover.jpg
mirror seams: top: across 2.0, around 1.4, mirror texture 11.5; bottom: across 2.6, around 1.7, mirror texture 6.9; left: at the window's border; right: at the window's border
```

### PASS · transitions · 4. whole screen: player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,569.3,376.0,769.3
strip: 8.0,781.3,376.0,853.3 content=0.0
sheet: -52.0,-42.0,172.0,182.0
picture: shots/t4_lyrics.jpg
```
