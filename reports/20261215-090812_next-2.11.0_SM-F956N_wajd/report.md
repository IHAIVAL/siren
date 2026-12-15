# Siren Next self test 2.11.0 · SM-F956N
2026-12-15 09:06:10 GMT+09:00, 119 s

**1 fail · 4 warn · 53 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.11.0 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) |  |
| INFO | device | speed | slow frames 1.4% of 31292, frame ms p50 11.0 / p95 20.0 / p99 33.5 (120 Hz) · start: first frame 0.30 s, home row 66.46 s, fresh row 66.46 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 19 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 177 frames · ok the player grew over 44 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 5 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| WARN | playback | in-app player | page worst stand-still 1000 ms, stalls 0, other Siren players: Computer/0dc7, Computer/e9ef (playing) |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 55 today (12 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 23 / developer API 1, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 90 |
| PASS | spotify | player state (/me/player) | answered | 305 |
| PASS | spotify | queue (/me/player/queue) | 10 songs | 248 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 259 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/61, albums 5/255, artists 5/147, public playlist 50 | 1225 |
| WARN | spotify | canvas | answered, no clip | 71 |
| PASS | player | skip trace | 3 presses, each the song expected |  |
| INFO | player | lyric clock | lyricClock: reports/min=5.3 meanErr=398ms snaps=47 |  |
| PASS | spotify | home recent | seen 1 places (front spotify:album), app heard 1 songs, history asked 6 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 70 ms, songs 19 ms, page 112 ms, web motion 55 ms, photo 127 ms) | 537 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 1 | 109 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 66 |
| FAIL | youtube music | stream: video lpa-OXAukNg (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 731 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 657 |
| SKIP | youtube music | what the playing song is | unknown (YouTube Music did not say) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video lpa-OXAukNg: itag 251 Opus 145kbps 48kHz, 3685412 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top SONG, songs 29, videos 0, artists 4, albums 3, playlists 4; plain: 1 card, shelves [], | 2461 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | 4 events |  |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| PASS | lyrics | providers: the playing song | 1 providers, 8 candidates | 1330 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 474 |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 2 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 38 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 585 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 57 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2768 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 318 |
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
app: Siren Next 2.11.0 (code 132, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Kanade Ch. 音乃瀬奏 ‐ ReGLOSS - 「怪獣の花唄」 - 音乃瀬奏（cover） (YTM, 228 s, paused)
```

### INFO · device · crashes and freezes
```
system: no exits recorded
```

### INFO · device · speed
```
slow frames 1.4% of 31292, frame ms p50 11.0 / p95 20.0 / p99 33.5 (120 Hz)
recorded over 438 s, 0 not measured
slow frames, avg ms: delay=10.3 anim=4.9 draw=4.7 sync=0.6 issue=11.3 swap=0.6 gpu=3.6 total=38.3
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 88 (55.3 MB)
lyrics rasters: 0.20 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.2, 15.9, 115.4
  Lyrics.drawRow: 0.1, 24.2, 65.4
  Lyrics.drawVertices: 0.0, 24.0, 54.1
  plateau.face: 0.1, 5.9, 20.9
  stage.mirror: 0.0, 0.6, 2.1
  canvas.ambient: 0.0, 0.1, 0.4
  Lyrics.layerCache: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.30 s, home row 66.46 s, fresh row 66.46 s
last starts:
  12-15 08:59 first frame 0.30 s, home row 66.46 s, fresh row 66.46 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 88 (55.3 MB)
lyrics rasters: 0.20 lines / s, evicted before drawn 0; poured backgrounds blurred 0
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
mirrors kept on the phone: 19
further ahead: 2 of 2 songs' mirrors on the phone, 9 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 177 frames
ok the player grew over 44 frames
info largest move of the pane in one frame 986dp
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
mirror seams: top: across 2.0, around 1.8, mirror texture 14.7; bottom: across 2.0, around 1.8, mirror texture 7.0; left: at the window's border; right: at the window's border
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
playing: false, position 7 s of 228 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 5 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -254s answer Computer/0dc7 playing=true | -248s answer this phone playing=true | -241s answer Computer/e9ef playing=true | -232s answer Computer/0dc7 playing=true | -218s answer Computer/e9ef playing=true | -177s answer Computer/0dc7 playing=true | -164s answer Computer/0dc7 playing=false | -113s answer Computer/e9ef playing=true | -104s answer this phone playing=true | -101s answer Computer/e9ef playing=true
media keys and session (last 10): -250s connected io.github.ihaival.siren.next | -250s connected com.samsung.wearable.watch7plugin | -110s connected io.github.ihaival.siren.next | -108s connected io.github.ihaival.siren.next | -108s connected io.github.ihaival.siren.next | -108s connected com.samsung.wearable.watch7plugin | -104s connected io.github.ihaival.siren.next | -104s connected io.github.ihaival.siren.next | -104s connected com.samsung.wearable.watch7plugin | -74s connected io.github.ihaival.siren.next
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 2
  PHONE app 2.11.0
  TABLET app 2.11.0
remote of another Siren: false
```

### WARN · playback · in-app player
```
page heartbeat: last 0s ago, worst stand-still 1000ms, stalls over 1000ms: 0
heartbeats: -111s max gap 476ms [web: open.spotify] | -101s max gap 263ms [web: open.spotify] | -91s max gap 262ms [web: open.spotify] | -81s max gap 251ms [web: open.spotify] | -70s max gap 251ms [web: open.spotify] | -60s max gap 251ms [web: open.spotify] | -50s max gap 257ms [web: open.spotify] | -40s max gap 252ms [web: open.spotify] | -30s max gap 251ms [web: open.spotify] | -20s max gap 251ms [web: open.spotify] | -10s max gap 251ms [web: open.spotify] | -0s max gap 251ms [web: open.spotify]
states (last 40): -250s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -249s playing 56.6s 2Wop [web: open.spotify] | -247s playing 57.7s 2Wop [web: open.spotify] | -247s playing 57.7s 2Wop [web: open.spotify] | -242s paused 63.3s 2Wop [web: open.spotify] | -242s paused 63.3s 2Wop [web: open.spotify] | -108s playing 10.2s 1pCc [web: open.spotify] | -108s playing 10.2s 1pCc [web: open.spotify] | -108s playing 10.2s 1pCc [web: open.spotify] | -108s playing 10.2s 1pCc [web: open.spotify] | -107s playing 10.2s 1pCc [web: open.spotify] | -107s playing 10.2s 1pCc [web: open.spotify] | -107s playing 10.2s 1pCc [web: open.spotify] | -107s playing 10.2s 1pCc [web: open.spotify] | -107s playing 10.2s 1pCc [web: open.spotify] | -107s playing 10.2s 1pCc [web: open.spotify] | -106s playing 11.3s 1pCc [web: open.spotify] | -106s playing 11.3s 1pCc [web: open.spotify] | -101s paused 16.1s 1pCc [web: open.spotify] | -101s paused 16.1s 1pCc [web: open.spotify]
commands (last 40): -413s activateElement() by Handler.handleCallback:1095 [web: google search, open.spotify] | -250s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -242s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -242s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -108s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -101s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -101s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify]
Spotify answers (last 20): -414s Computer/e9ef playing=false 34.7s -> merged | -354s Computer/e9ef playing=false 34.7s -> merged | -344s Computer/e9ef playing=false 34.7s -> merged | -277s Computer/e9ef playing=false 34.7s -> merged | -274s Computer/e9ef playing=true 35.8s -> merged | -273s Computer/e9ef playing=true 36.3s -> merged | -271s Computer/e9ef playing=true 37.7s -> merged | -254s Computer/0dc7 playing=true 52.8s -> merged | -248s this phone playing=true 57.6s -> merged | -241s Computer/e9ef playing=true 64.0s -> merged | -232s Computer/0dc7 playing=true 2.0s -> merged | -218s Computer/e9ef playing=true 6.0s -> merged | -177s Computer/0dc7 playing=true 9.0s -> merged | -164s Computer/0dc7 playing=false 10.8s -> merged | -113s Computer/e9ef playing=true 0.0s -> merged | -108s Computer/e9ef playing=true 0.0s -> merged | -108s Computer/e9ef playing=true 0.0s -> merged | -104s this phone playing=true 12.8s -> merged | -101s Computer/e9ef playing=true 16.7s -> merged | -100s Computer/e9ef playing=true 16.7s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 0
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/0dc7, Computer/e9ef (playing)
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 46 (failed 0)
web sign-in (last 30): -413s opened | -413s page accounts.spotify.com | -389s page open.spotify.com | -389s signed in
```

### INFO · spotify · requests (today and this run)
```
today: 55 requests, 12 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  20  GET /me/player
  12  GET /me/player/devices
  7  GET /me/player/queue
  4  PUT /me/player/play
  3  GET /me/top/artists
  3  GET /me/top/tracks
  1  GET /me/tracks
  1  GET /me
  1  GET /me/player/recently-played
  1  GET /me/albums
  1  GET /playlists/*
  1  GET /me/following
this run by kind:
  20  GET /me/player
  12  GET /me/player/devices
  7  GET /me/player/queue
  4  PUT /me/player/play
  3  GET /me/top/artists
  3  GET /me/top/tracks
  1  GET /me/albums
  1  GET /me/player/recently-played
  1  GET /me/following
  1  GET /playlists/*
  1  GET /me/tracks
  1  GET /me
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
setting: wifi, page usable: true, web signed in: true
record: 5 with a clip, 7 none
last question: ok none ()
last skipped: no Spotify song for this YouTube Music song
clip player: opens 5, errors 0, reopened 0, surface back 0
canvas bands: 1 banded / 5 judged
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5SjNA4XCvnggm47yCdNGYe: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  4PPK3VK5iDF7Vqmey65li2: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  2Morv8EWzWFsfbqG8vdUfy: none (21 frames) [asked 202x360, got 202x359, read 21/21]
canvas place: cover 50 %, main 0 %
stage changes:
  1pCcNaCodPssCc8Aq68gPS: plain (player shut)
  26H7pT0IHTko0AA3A35S73: plain (player shut)
  1pCcNaCodPssCc8Aq68gPS: slide
  LEr8Z1tCSmk: slide
  RhN3PZCgjiY: slide
  1pCcNaCodPssCc8Aq68gPS: plain (player shut)
  2NFgZXeRjcqV91SaBIZ3cI: plain (player shut)
  1pCcNaCodPssCc8Aq68gPS: plain (player shut)
  LEr8Z1tCSmk: dissolve
  lpa-OXAukNg: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 75 %
clip changes:
  1741841621: no slide, came in as still, first frame still, clip's first picture 638 ms at 3 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  1741841621: slide, came in as still, first frame still, clip's first picture 187 ms at 2 ms
  4PPK3VK5iDF7Vqmey65li2: no slide, came in as old clip held, first frame old clip held, clip's first picture 268 ms at 9 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  1pCcNaCodPssCc8Aq68gPS: slide, came in as still, first frame still, clip's first picture 253 ms at 4 ms
  -: slide, came in as no clip, first frame cover, clip's first picture -
  1pCcNaCodPssCc8Aq68gPS: no slide, came in as still, first frame still, clip's first picture 205 ms at 16 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · player · skip trace
```
⏭ slide · asked 0 ms · state 413 ms · screen - · art whole · expected ytm:RhN3PZCgjiY · player next spotify:5hKE4hbAVMP38XWjRlXZPO · came ytm:RhN3PZCgjiY (as expected)
⏭ slide · asked 0 ms · state 413 ms · screen - · art whole · expected ytm:LEr8Z1tCSmk · player next spotify:5hKE4hbAVMP38XWjRlXZPO · came ytm:LEr8Z1tCSmk (as expected)
⏭ slide · asked 4 ms · state 398 ms · screen - · art whole · expected spotify:1pCcNaCodPssCc8Aq68gPS · player next spotify:5hKE4hbAVMP38XWjRlXZPO · came spotify:1pCcNaCodPssCc8Aq68gPS (as expected)
```

### PASS · spotify · home recent
```
seen 1 places (front spotify:album), app heard 1 songs, history asked 6 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Yuuri: found 1489331027 circle no logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none)
my artists kept: 0 / 0, 0 KB (others 489 KB)
artist releases: none yet
last artist times: playing song, Yuuri (early): search us 8 ms, songs 32 ms, songs 8 ms, songs 21 ms, search jp 116 ms, songs 726 ms, page 992 ms, web motion 174 ms, colours drawn at 2103 ms, photo drawn at 2237 ms, no logo at 2239 ms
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
store: 1 albums with a moving cover, 0 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: -
```

### FAIL · youtube music · stream: video lpa-OXAukNg (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3679159 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3679159 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 54 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 52 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 51 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 48 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 9 ms; past 1 MB: OK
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
  'BLOODY LARP - A Parody of BL' / '동영상 • thefirstshade • 조회수 1.6만회' row watch, title watch, item id yes, play none, type UGC -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (From "Jojo`s ' / 'Onari Miu • Anime Love (Nightcore) •' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (JoJo's Bizarr' / 'HypuMusic • Anime Lofi • 2:28' row watch, title watch, item id yes, play none, type ATV -> SONG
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
  'JoJo's Bizarre Adventure' / '재생목록 • YouTube Music • 79곡' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 459회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Bloody Stream ?‽?' / '재생목록 • Underverse Swap sans • 조회수 14' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Nasci_' / '프로필 • @SFFF-1990' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top SONG, songs 29, videos 0, artists 4, albums 3, playlists 4; plain: 1 card, shelves [], 26 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-115s album pages for '怪獣の花唄': 3 albums answered, opened '怪獣の花唄' 1 rows, 1 to play ['怪獣の花唄' by 'Vaundy' 0s] | 'strobo' 11 rows, 11 to play ['Audio 001' by 'Vaundy' 0s; '灯火' by 'Vaundy' 0s; '東京フラッシュ' by 'Vaundy' 0s] | '怪獣の花唄(ガイド無しカラオケ)[原曲歌手:Vaundy]' 11 rows, 11 to play ['怪獣の花唄(原曲歌手:Vaundy)[ガイド無しカラオケ' by '歌っちゃ王' 0s; '怪獣の花唄+1Key(原曲歌手:Vaundy)[ガイド無' by '歌っちゃ王' 0s; '怪獣の花唄+2Key(原曲歌手:Vaundy)[ガイド無' by '歌っちゃ王' 0s]
-115s want '怪獣の花唄' / 'Vaundy' 248s: took ATV '怪獣の花唄' by 'Vaundy' 0s on '怪獣の花唄' (from its album's page)
```

### PASS · youtube music · start times: last songs
```
-72s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 9155 ms [visitor id 236 ms, InnerTubeX answered 8817 ms, range past 1 MB came 101 ms]
-72s video LEr8Z1tCSmk: player had the address after 9163 ms, ready to play 47 ms later
-66s video lpa-OXAukNg: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 2212 ms [visitor id 0 ms, InnerTubeX answered 2084 ms, range past 1 MB came 127 ms]
-66s video lpa-OXAukNg: player had the address after 2207 ms, ready to play 50 ms later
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
lrc.red 200, 46 lines, word sync true (160 ms)
lyrics-api.binimum.org 200, 1 results (312 ms)
```

### WARN · lyric video reading · recent readings
```
12-15 09:03 · auto · 노래 · Vaundy - Kaiju no Hanauta · no lyric video · 0 search hits
  note: asked: nothing usable found: search "노래 · Vaundy 怪獣の花唄 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 0 results, 0 lyric videos
12-15 09:02 · auto · Imagine Dragons - Fire in These Hills · no lyric video · 0 search hits
  note: asked: nothing usable found: search "Imagine Dragons Fire in These Hills 한글 자막": no lyric video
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 4.0, around 4.3, mirror texture 32.4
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
mirror seams: top: across 2.0, around 1.8, mirror texture 14.7; bottom: across 2.0, around 1.8, mirror texture 7.0; left: at the window's border; right: at the window's border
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
mirror seams: top: across 2.0, around 1.5, mirror texture 11.4; bottom: across 2.3, around 1.9, mirror texture 7.0; left: across 0.2, around 2.8, mirror texture 11.0; right: at the window's border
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
mirror seams: top: across 1.9, around 1.4, mirror texture 11.5; bottom: across 0.8, around 1.6, mirror texture 6.9; left: across 2.8, around 2.5, mirror texture 25.1; right: at the window's border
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
mirror seams: top: across 2.0, around 1.5, mirror texture 11.4; bottom: across 2.3, around 1.9, mirror texture 7.0; left: across 0.2, around 2.8, mirror texture 11.0; right: at the window's border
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
mirror seams: top: across 2.0, around 1.8, mirror texture 14.7; bottom: across 2.0, around 1.8, mirror texture 7.0; left: at the window's border; right: at the window's border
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
mirror seams: top: at the window's border; bottom: under the plateau; left: across 5.6, around 4.8, mirror texture 23.6; right: across 8.7, around 8.1, mirror texture 34.1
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
mirror seams: top: across 2.0, around 1.8, mirror texture 14.7; bottom: across 2.0, around 1.8, mirror texture 7.0; left: at the window's border; right: at the window's border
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
