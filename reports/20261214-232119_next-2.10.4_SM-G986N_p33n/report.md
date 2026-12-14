# Siren Next self test 2.10.4 · SM-G986N
2026-12-14 23:19:41 GMT+09:00, 94 s

**1 fail · 4 warn · 39 pass · 2 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.10.4 · SM-G986N · Android 13 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-14 23:13:40 other (system) |  |
| INFO | device | speed | slow frames 10.7% of 22341, frame ms p50 13.5 / p95 22.0 / p99 37.0 (120 Hz) · start: first frame 39.82 s, home row 40.13 s, fresh row 40.22 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 384x853 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 63 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 180 frames · ok the player grew over 45 frames |  |
| PASS | player | round · player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | remote of another Siren (TABLET), up next 4 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| WARN | playback | in-app player | page worst stand-still 1031 ms, stalls 5, other Siren players: Computer/6422 (playing), Computer/b732 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 119 today (18 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 412 |
| PASS | spotify | player state (/me/player) | answered | 225 |
| PASS | spotify | queue (/me/player/queue) | 10 songs | 178 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 291 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/61, albums 5/255, artists 5/147, public playlist 50 | 1369 |
| WARN | spotify | canvas | answered, no clip | 102 |
| PASS | player | skip trace | 5 presses, each the song expected |  |
| INFO | player | lyric clock | lyricClock: reports/min=12.1 meanErr=301ms snaps=40 |  |
| PASS | spotify | home recent | seen 2 places (front spotify:album), app heard 2 songs, history asked 5 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 77 ms, songs 16 ms, page 1465 ms, web motion 44 ms, photo 113 ms) | 2888 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 0 | 1561 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 1238 |
| FAIL | youtube music | stream: video ci2lGX16f7Y (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 702 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 738 |
| SKIP | youtube music | what the playing song is | unknown (YouTube Music did not say) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video RhN3PZCgjiY: itag 141 AAC 258kbps 44.1kHz, 7365487 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 2791 |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | youtube music | start times: last songs | 7 events |  |
| WARN | lyrics | now playing: what was found | still looking |  |
| PASS | lyrics | providers: the playing song | 3 providers, 12 candidates | 5521 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 621 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 4 found) |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1021 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 590 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 53 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2687 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet |  |
| PASS | transitions | 1. landscape | 853x384dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 384x853dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen | 384x411dp, kept |  |
| PASS | transitions | 3. split screen: player · cover | window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen: player · lyrics | window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 384x853dp, kept |  |
| PASS | transitions | 4. whole screen: player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.10.4 (code 127, fast)
device: samsung SM-G986N (y2q), Android 13 / API 33, One UI 5.1
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 384x853dp, density 2.8125, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica - (YTM, 227 s, playing)
```

### INFO · device · crashes and freezes
```
12-14 23:13:40 · other (system) · importance 400 · 124 MB · isolated not needed
12-14 23:13:39 · closed by the user · importance 400 · 372 MB · stop io.github.ihaival.siren.next due to installPackageLI
12-14 19:37:38 · closed by the user · importance 100 · stop io.github.ihaival.siren.next due to SPEG
```

### INFO · device · speed
```
slow frames 10.7% of 22341, frame ms p50 13.5 / p95 22.0 / p99 37.0 (120 Hz)
recorded over 319 s, 0 not measured
slow frames, avg ms: delay=3.3 anim=1.3 draw=1.4 issue=7.0 swap=1.3 gpu=8.8 total=25.2
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 2, lines rasterized 58 (36.2 MB)
lyrics rasters: 0.18 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  Lyrics.drawRow: 0.1, 3.9, 147.1
  stage: 0.2, 5.0, 137.5
  plateau.face: 0.1, 0.8, 86.3
  Lyrics.drawVertices: 0.0, 3.9, 50.3
  stage.mirror: 0.0, 0.3, 8.6
  canvas.ambient: 0.0, 0.1, 0.2
  Lyrics.layerCache: 0.0, 0.1, 0.1
main-thread log off (Settings > Debug)

this start: first frame 39.82 s, home row 40.13 s, fresh row 40.22 s
last starts:
  12-14 19:38 first frame 0.12 s, home row 68.92 s, fresh row 68.92 s
  12-14 23:14 first frame 39.82 s, home row 40.13 s, fresh row 40.22 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 2, lines rasterized 58 (36.2 MB)
lyrics rasters: 0.18 lines / s, evicted before drawn 0; poured backgrounds blurred 0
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
mirrors kept on the phone: 63
further ahead: 1 of 1 songs' mirrors on the phone, 6 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 180 frames
ok the player grew over 45 frames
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
mirror seams: top: across 2.9, around 2.1, mirror texture 27.7; bottom: across 1.7, around 1.0, mirror texture 28.8; left: at the window's border; right: at the window's border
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

### INFO · player · round · player · lyrics, controls gone
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=48.0, gesture=48.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,581.3,376.0,781.3
sheet: -52.0,-42.0,172.0,182.0
picture: shots/r2_lyrics_quiet.jpg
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
playing: true, position 25 s of 227 s
shuffle false, repeat OFF
output: remote of another Siren (TABLET)
from: PLAYLIST, up next 4 songs
in-app player (streaming scope): true
last fades (in-app player): out 114ms 8 steps, in 180ms 12 steps
in-app player reconnects: 1, pages made again: 0, last no-device recovery: -
Connect (last 10): -278s answer Computer/f557 playing=true | -266s answer this phone playing=true | -262s answer this phone playing=false | -226s answer this phone playing=true | -222s answer Computer/6422 playing=true | -208s answer Computer/b732 playing=true | -205s answer this phone playing=true | -193s answer Computer/6422 playing=true | -183s answer Computer/b732 playing=true | -146s answer Computer/6422 playing=false
media keys and session (last 10): -269s connected io.github.ihaival.siren.next | -269s connected io.github.ihaival.siren.next | -229s connected io.github.ihaival.siren.next | -229s connected io.github.ihaival.siren.next | -207s connected io.github.ihaival.siren.next | -207s connected io.github.ihaival.siren.next | -139s connected io.github.ihaival.siren.next | -139s connected io.github.ihaival.siren.next | -109s connected io.github.ihaival.siren.next | -109s connected io.github.ihaival.siren.next
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 2
  TABLET app 2.10.4 (playing)
  FOLDABLE app 2.10.4
remote of another Siren: true
```

### WARN · playback · in-app player
```
page heartbeat: last 4s ago, worst stand-still 1031ms, stalls over 1000ms: 5
heartbeats: -116s max gap 251ms [web: open.spotify] | -105s max gap 251ms [web: open.spotify] | -95s max gap 251ms [web: open.spotify] | -85s max gap 251ms [web: open.spotify] | -75s max gap 251ms [web: open.spotify] | -65s max gap 1010ms [web: open.spotify] | -55s max gap 1002ms [web: open.spotify] | -44s max gap 1000ms [web: open.spotify] | -34s max gap 1000ms [web: open.spotify] | -24s max gap 1001ms [web: open.spotify] | -14s max gap 251ms [web: open.spotify] | -4s max gap 250ms [web: open.spotify]
states (last 40): -265s paused 2.8s 26H7 [web: open.spotify] | -265s paused 2.8s 26H7 [web: open.spotify] | -264s playing 3.1s 26H7 [web: open.spotify] | -263s playing 3.1s 26H7 [web: open.spotify] | -263s paused 3.9s 26H7 [web: open.spotify] | -262s paused 3.9s 26H7 [web: open.spotify] | -255s playing 4.2s 26H7 [web: open.spotify] | -255s playing 4.2s 26H7 [web: open.spotify] | -253s paused 5.9s 26H7 [web: open.spotify] | -253s paused 5.9s 26H7 [web: open.spotify] | -229s playing 0.0s 26H7 [web: open.spotify] | -229s playing 0.0s 26H7 [web: open.spotify] | -229s playing 0.0s 26H7 [web: open.spotify] | -229s playing 0.0s 26H7 [web: open.spotify] | -229s playing 0.0s 26H7 [web: open.spotify] | -229s playing 0.0s 26H7 [web: open.spotify] | -229s playing 0.0s 26H7 [web: open.spotify] | -228s playing 1.1s 26H7 [web: open.spotify] | -227s playing 1.4s 26H7 [web: open.spotify] | -223s paused 6.2s 26H7 [web: open.spotify] | -223s paused 6.2s 26H7 [web: open.spotify] | -207s playing 0.0s 26H7 [web: open.spotify] | -207s playing 0.0s 26H7 [web: open.spotify] | -207s playing 0.0s 26H7 [web: open.spotify] | -207s playing 0.0s 26H7 [web: open.spotify] | -207s playing 0.0s 26H7 [web: open.spotify] | -207s playing 0.0s 26H7 [web: open.spotify] | -205s playing 1.1s 26H7 [web: open.spotify] | -205s playing 1.1s 26H7 [web: open.spotify] | -197s playing 0.0s 1pCc [web: open.spotify] | -197s playing 0.0s 1pCc [web: open.spotify] | -197s playing 0.0s 1pCc [web: open.spotify] | -197s playing 0.0s 1pCc [web: open.spotify] | -197s playing 0.0s 1pCc [web: open.spotify] | -196s playing 0.0s 1pCc [web: open.spotify] | -196s playing 0.0s 1pCc [web: open.spotify] | -196s playing 0.0s 1pCc [web: open.spotify] | -196s playing 0.0s 1pCc [web: open.spotify] | -195s playing 1.0s 1pCc [web: open.spotify] | -195s playing 1.0s 1pCc [web: open.spotify]
commands (last 40): -327s connect() by Handler.handleCallback:942 [web: open.spotify] | -327s activateElement() by Handler.handleCallback:942 [web: open.spotify] | -323s connect() by Handler.handleCallback:942 [web: open.spotify] | -290s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -269s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -268s seek(1783) by SpotifyPlayback.seek:627 [web: open.spotify] | -265s pause() by SpotifyPlayback.toggle:590 [web: open.spotify] | -264s resume() by SpotifyPlayback.toggle:590 [web: open.spotify] | -263s pause() by SpotifyPlayback.toggle:590 [web: open.spotify] | -255s resume() by SpotifyPlayback.toggle:590 [web: open.spotify] | -253s pause() by SpotifyPlayback.toggle:590 [web: open.spotify] | -229s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -229s seek(4960) by SpotifyPlayback.seek:627 [web: open.spotify] | -223s pause() by SpotifyPlayback.toggle:590 [web: open.spotify] | -207s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -207s seek(8253) by SpotifyPlayback.seek:627 [web: open.spotify] | -197s sirenFade(0, 110, 'out') by SpotifyPlayback.:775 [web: open.spotify] | -197s sirenFade(1, 180, 'in') by Handler.handleCallback:942 [web: open.spotify]
Spotify answers (last 20): -328s no session playing=null -> no session: paused | -299s Computer/b732 playing=false 0.0s -> merged | -286s this phone playing=true 2.1s -> merged | -278s Computer/f557 playing=true 0.2s -> merged | -266s this phone playing=true 1.8s -> merged | -262s this phone playing=false 3.9s -> merged | -258s this phone playing=false 3.9s -> merged | -226s this phone playing=true 2.6s -> merged | -222s Computer/6422 playing=true 0.0s -> merged | -208s Computer/b732 playing=true 6.9s -> merged | -205s this phone playing=true 1.6s -> merged | -194s this phone playing=true 2.4s -> merged | -193s Computer/6422 playing=true 0.2s -> merged | -183s Computer/b732 playing=true 135.8s -> merged | -146s Computer/6422 playing=false 146.4s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 1
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/6422 (playing), Computer/b732
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 15 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 119 requests, 18 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  41  GET /me/player/devices
  39  GET /me/player
  14  PUT /me/player/play
  6  GET /me/top/tracks
  4  GET /me/player/queue
  2  GET /me/tracks
  2  GET /me/player/recently-played
  2  GET /me/top/artists
  2  GET /me/albums
  2  GET /me/following
  2  PUT /me/player
  1  GET /playlists/*
  1  GET /me
  1  PUT /me/player/seek
this run by kind:
  15  GET /me/player
  12  GET /me/player/devices
  5  PUT /me/player/play
  2  GET /me/player/queue
  1  PUT /me/player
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
record: 3 with a clip, 8 none
last question: ok none ()
last skipped: no Spotify song for this YouTube Music song
clip player: opens 2, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 3 judged
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  7cWVqmQm6VGILugHa4jbBu: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  48eYAbFWCsSEs3oKMAlI0h: none: band under 3 % (top 37 / bottom 7 of 359 rows, 29 frames, wobble 309) [asked 202x360, got 202x359, read 29/29]
canvas place: cover 50 %, main 0 %
stage changes:
  of5l0st1kA8: plain (first song)
  2TUKLEXyjtKOmTjJupAexh: plain (player shut)
  26H7pT0IHTko0AA3A35S73: plain (player shut)
  1pCcNaCodPssCc8Aq68gPS: slide
  LEr8Z1tCSmk: slide
  RhN3PZCgjiY: slide
  lpa-OXAukNg: slide
  ci2lGX16f7Y: slide
clip changes:
  1pCcNaCodPssCc8Aq68gPS: slide, came in as still, first frame still, clip's first picture 222 ms at 1 ms
  1pCcNaCodPssCc8Aq68gPS: no slide, came in as still, first frame still, clip's first picture 215 ms at 3 ms
  -: slide, came in as no clip, first frame cover, clip's first picture -
probe: ok none ()
```

### PASS · player · skip trace
```
⏭ slide · asked 0 ms · state 532 ms · screen - · art whole · expected ytm:ci2lGX16f7Y · player next - · came ytm:ci2lGX16f7Y (as expected)
⏭ slide · asked 0 ms · state 488 ms · screen - · art whole · expected ytm:lpa-OXAukNg · player next - · came ytm:lpa-OXAukNg (as expected)
⏭ slide · asked 0 ms · state 126 ms · screen - · art whole · expected ytm:RhN3PZCgjiY · player next - · came ytm:RhN3PZCgjiY (as expected)
⏭ slide · asked 0 ms · state 412 ms · screen - · art whole · expected ytm:LEr8Z1tCSmk · player next - · came ytm:LEr8Z1tCSmk (as expected)
⏭ slide · asked 1 ms · state 365 ms · screen - · art whole · expected spotify:1pCcNaCodPssCc8Aq68gPS · player next - · came spotify:1pCcNaCodPssCc8Aq68gPS (as expected)
```

### PASS · spotify · home recent
```
seen 2 places (front spotify:album), app heard 2 songs, history asked 5 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 680 KB)
artist releases: none yet
last artist times: none since the app started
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
web player token: token read, ends in 82572 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 0 albums with a moving cover, 7 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album 1714599649: kr web: no editorialVideo; kr page: none on the page
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: -
```

### FAIL · youtube music · stream: video ci2lGX16f7Y (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3661179 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3661179 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 45 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 45 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 46 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 45 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 43 ms; past 1 MB: OK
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
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Hayan Oh - Anime • 조회수 45만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'bloody stream but absolute d' / '동영상 • titty tunga • 조회수 115만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream - CODA & Niji ' / '동영상 • GrupoNIJI • 조회수 2.7천회' row watch, title watch, item id yes, play none, type UGC -> SONG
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
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 3.9만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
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
-380s warm-up: visitor id yes 438 ms, InnerTubeX built 82 ms
-365s video of5l0st1kA8: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 15413 ms [visitor id 320 ms, InnerTubeX answered 14917 ms, range past 1 MB came 175 ms]
-150s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 2502 ms [visitor id 0 ms, InnerTubeX answered 2423 ms, range past 1 MB came 79 ms]
-150s video LEr8Z1tCSmk: player had the address after 2503 ms, ready to play 60 ms later
-122s video LEr8Z1tCSmk: player had the address after 0 ms, ready to play 88 ms later
-116s video RhN3PZCgjiY: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 2321 ms [visitor id 0 ms, InnerTubeX answered 2194 ms, range past 1 MB came 127 ms]
-116s video RhN3PZCgjiY: player had the address after 2323 ms, ready to play 36 ms later
```

### WARN · lyrics · now playing: what was found
```
Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica -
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
lrc.red 200, 46 lines, word sync true (85 ms)
lyrics-api.binimum.org 200, 1 results (537 ms)
```

### INFO · lyric video reading · recent readings
```
12-14 23:18 · auto · 아이리 칸나 - 怪獣の花唄 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 23:14 · auto · Vaundy - まぶた · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 19:43 · auto · Kenshi Yonezu - 毎日 - Every Day · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 19:39 · auto · Mori Calliope - MERA MERA · waits for charging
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 7.5, around 3.3, mirror texture 26.0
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
mirror seams: top: across 5.2, around 2.7, mirror texture 11.9; bottom: across 3.2, around 1.8, mirror texture 79.0; left: at the window's border; right: at the window's border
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
window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,384.0,411.7
cover: 96.0,0.0,288.0,192.0
plateau: 8.0,121.7,376.0,331.7
strip: 8.0,343.7,376.0,407.7
sheet: -144.0,-240.0,528.0,432.0
picture: shots/t3_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 15.7, around 15.5, mirror texture 57.1; right: across 7.0, around 5.5, mirror texture 23.1
```

### PASS · transitions · 3. split screen: player · lyrics
```
window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,384.0,411.7
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,165.7,376.0,375.7
strip: 8.0,387.7,376.0,451.7 content=0.0
sheet: -52.0,-42.0,172.0,182.0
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
mirror seams: top: across 5.2, around 2.7, mirror texture 11.9; bottom: across 3.2, around 1.8, mirror texture 79.0; left: at the window's border; right: at the window's border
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
