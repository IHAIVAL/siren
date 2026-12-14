# Siren Next self test 2.10.0 · SM-F956N
2026-12-14 16:34:18 GMT+09:00, 109 s

**1 fail · 9 warn · 47 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.10.0 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-14 16:01:40 other (system) |  |
| INFO | device | speed | slow frames 2.5% of 19648, frame ms p50 12.0 / p95 25.0 / p99 47.5 (120 Hz) · start: first frame 0.44 s, home row 2.99 s, fresh row 2.99 s |  |
| INFO | device | lyrics page frames | lyrics page: 491 frames, mean 12.9 ms (ui 2.5, render 3.1, gpu 6.1), late 1.0 %, late with a hidden web page 5 |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 10 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 177 frames · ok the player grew over 44 frames |  |
| WARN | player | round · player · cover | a hard line where the mirror meets the cover |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 8 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| WARN | playback | in-app player | page worst stand-still 1274 ms, stalls 1, other Siren players: Computer/3171 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 92 today (61 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 316 |
| PASS | spotify | player state (/me/player) | answered | 641 |
| PASS | spotify | queue (/me/player/queue) | 18 songs | 642 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 652 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/60, albums 5/255, artists 5/147, public playlist 50 | 2237 |
| WARN | spotify | canvas | answered, no clip | 122 |
| PASS | player | skip trace | 1 presses, each the song expected |  |
| INFO | player | lyric clock | lyricClock: reports/min=1.3 meanErr=388ms snaps=25 |  |
| PASS | spotify | home recent | seen 1 places (front spotify:album), app heard 7 songs, history asked 1 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 509 ms, page 964 ms, songs 1278 ms, web motion 622 ms, photo 343 ms) | 5575 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1741841621, video on the page (motionDetailSquare, motionDetailTall), 28 variants, picked 1080x1080 avc1, one file .mp4, 15.0 s, 6844 KB; web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (904 chars); kept 1 | 5176 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1741841621: notes from modalPresentationDescriptor.paragraphText (short 0, whole 44 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(44), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(63); kept 1 | 4170 |
| FAIL | youtube music | stream: video YsyMgK-Y_kw (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 1323 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1318 |
| PASS | youtube music | what the playing song is | YouTube Music song (official audio) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video AGYX8O5PpwQ: itag 774 Opus 275kbps 48kHz, 5895652 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 29, videos 0, artists 4, albums 4, playlists 3; plain: 1 card, shelves [] | 3104 |
| PASS | youtube music | fallback mode: last stand-ins | 26 events |  |
| PASS | youtube music | start times: last songs | 8 events |  |
| WARN | lyrics | now playing: what was found | Apple Music (lrc.red): 50 lines synced, 0 translated (foreign lyrics without Korean lines) |  |
| PASS | lyrics | providers: the playing song | 5 providers, 43 candidates | 6351 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 741 |
| INFO | lyric video reading | recent readings | last: waits for Wi-Fi (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 28 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 765 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 171 |
| SKIP | lyric video reading | YouTube's page: 3 frames | the app is not in front |  |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 193 |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1080, shown 1.00 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| WARN | transitions | 2. portrait: player · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 2. portrait: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| WARN | transitions | 3. unfolded: split · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 3. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| WARN | transitions | 4. landscape: split · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 4. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| WARN | transitions | 5. portrait: split · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 5. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. folded | 391x476dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1080, shown 1.00 |  |
| PASS | transitions | 6. folded: player · lyrics | window 391x665 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x474dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x474 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1080, shown 1.00 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x474 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| WARN | transitions | 8. whole screen: player · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.10.0 (code 121, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: mobile, metered
playing: Imagine Dragons - Nice to Meet You (YTM, 190 s, paused)
```

### INFO · device · crashes and freezes
```
12-14 16:01:40 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-14 16:01:40 · closed by the user · importance 125 · [FORCE STOP] stop io.github.ihaival.siren.next due to from pid 5380 (com.android.settings)
12-14 13:17:27 · low memory · importance 400
12-14 13:16:17 · other (system) · importance 400 · [ISOLATED NOT NEEDED] isolated not needed
12-14 13:16:17 · frozen by the system · importance 300 · [FREEZER BINDER TRANSACTION] Sync transaction while frozen
```

### INFO · device · speed
```
slow frames 2.5% of 19648, frame ms p50 12.0 / p95 25.0 / p99 47.5 (120 Hz)
recorded over 1952 s, 5 not measured
slow frames, avg ms: delay=14.1 anim=5.0 layout=1.1 draw=6.3 sync=0.6 issue=14.2 swap=0.7 gpu=4.7 total=50.2
lyrics page: 491 frames, mean 12.9 ms (ui 2.5, render 3.1, gpu 6.1), late 1.0 %, late with a hidden web page 5
lyrics drawing: captions drawn 300 (reading the clock 195), line layers now 0, lines rasterized 154 (138.7 MB)
lyrics rasters: 0.08 lines / s, evicted before drawn 0; poured backgrounds blurred 3
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.1, 6.1, 47.3
  Lyrics.measure: 0.6, 14.1, 46.1
  plateau.face: 0.1, 4.9, 34.4
  Lyrics.drawRow: 0.1, 8.9, 20.8
  Lyrics.drawVertices: 0.0, 2.3, 3.3
  stage.mirror: 0.0, 0.3, 3.0
  lyrics.page: 0.0, 0.8, 1.3
  canvas.ambient: 0.0, 0.3, 1.0
  Lyrics.layerCache: 0.0, 0.1, 0.1
  Lyrics.rasterLineCacheHit: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.44 s, home row 2.99 s, fresh row 2.99 s
last starts:
  12-14 12:48 first frame 0.39 s, home row 78.54 s, fresh row 78.54 s
  12-14 16:00 first frame 0.47 s, home row 0.60 s, fresh row 0.63 s
  12-14 16:01 first frame 0.44 s, home row 2.99 s, fresh row 2.99 s
```

### INFO · device · lyrics page frames
```
lyrics page: 491 frames, mean 12.9 ms (ui 2.5, render 3.1, gpu 6.1), late 1.0 %, late with a hidden web page 5
lyrics drawing: captions drawn 300 (reading the clock 195), line layers now 0, lines rasterized 154 (138.7 MB)
lyrics rasters: 0.08 lines / s, evicted before drawn 0; poured backgrounds blurred 3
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
cover: 1200x1200
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 10
further ahead: 1 of 1 songs' mirrors on the phone, 5 made since the app started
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

### WARN · player · round · player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
Canvas: clip 1080x1080, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 22.4, around 1.1, mirror texture 9.4 → hard line; bottom: across 1.1, around 0.9, mirror texture 15.6; left: at the window's border; right: at the window's border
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
playing: false, position 1 s of 190 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 8 songs
in-app player (streaming scope): true
last fades (in-app player): in 195ms 13 steps, out 114ms 8 steps, in 195ms 13 steps, out 114ms 8 steps, cut 98ms 6 steps, in 195ms 13 steps, cut 108ms 6 steps, in 183ms 12 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -1965s answer no session
media keys and session (last 10): -1962s connected io.github.ihaival.siren.next | -1962s connected io.github.ihaival.siren.next | -1962s connected com.samsung.wearable.watch7plugin
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 0
remote of another Siren: false
```

### WARN · playback · in-app player
```
page heartbeat: last 4s ago, worst stand-still 1274ms, stalls over 1000ms: 1
heartbeats: -115s max gap 253ms [web: open.spotify] | -105s max gap 250ms [web: open.spotify] | -95s max gap 251ms [web: open.spotify] | -85s max gap 252ms [web: open.spotify] | -75s max gap 255ms [web: open.spotify] | -65s max gap 288ms [web: open.spotify] | -55s max gap 251ms [web: open.spotify] | -45s max gap 253ms [web: open.spotify] | -35s max gap 258ms [web: open.spotify] | -25s max gap 258ms [web: open.spotify] | -15s max gap 251ms [web: open.spotify] | -4s max gap 251ms [web: open.spotify]
states (last 40): -57s playing 0.0s 6Kmr [web: open.spotify] | -56s playing 1.0s 6Kmr [web: open.spotify] | -56s playing 1.0s 6Kmr [web: open.spotify] | -53s paused 4.0s 6Kmr [web: open.spotify] | -53s paused 4.0s 6Kmr [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -52s playing 0.0s 2Wop [web: open.spotify] | -51s playing 1.1s 2Wop [web: open.spotify] | -51s playing 1.1s 2Wop [web: open.spotify] | -50s paused 2.5s 2Wop [web: open.spotify] | -49s paused 2.5s 2Wop [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -48s playing 0.0s 2Mor [web: open.spotify] | -47s playing 1.1s 2Mor [web: open.spotify] | -47s paused 1.1s 2Mor [web: open.spotify] | -46s paused 1.1s 2Mor [web: open.spotify] | -39s playing 0.0s 6Kmr [web: open.spotify] | -39s playing 0.0s 6Kmr [web: open.spotify] | -39s playing 0.0s 6Kmr [web: open.spotify] | -39s playing 0.0s 6Kmr [web: open.spotify] | -38s playing 0.0s 6Kmr [web: open.spotify] | -38s playing 0.0s 6Kmr [web: open.spotify] | -38s playing 0.0s 6Kmr [web: open.spotify] | -38s playing 0.0s 6Kmr [web: open.spotify] | -37s playing 1.0s 6Kmr [web: open.spotify] | -37s playing 1.0s 6Kmr [web: open.spotify] | -35s paused 3.3s 6Kmr [web: open.spotify] | -35s paused 3.3s 6Kmr [web: open.spotify]
commands (last 40): -1964s connect() by Handler.handleCallback:1095 | -1963s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -1946s sirenRestoreVol() by SpotifyPlayback.:746 [web: open.spotify] | -1659s resume() by SpotifyPlayback.toggle:580 [web: open.spotify] | -136s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:599 [web: open.spotify] | -136s nextTrack() by SpotifyPlayback.:599 [web: open.spotify] | -136s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -76s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:599 [web: open.spotify] | -76s nextTrack() by SpotifyPlayback.:599 [web: open.spotify] | -75s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -72s sirenFade(0, 110, 'out') by SpotifyPlayback.:746 [web: open.spotify] | -71s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -61s sirenFade(0, 110, 'out') by SpotifyPlayback.:746 [web: open.spotify] | -60s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -59s sirenFade(0, 110, 'out') by SpotifyPlayback.:746 [web: open.spotify] | -59s sirenFade(0, 110, 'out') by SpotifyPlayback.:746 [web: open.spotify] | -59s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -58s pause() by SpotifyPlayback.yieldToOther:189 [web: open.spotify] | -53s pause() by SpotifyPlayback.yieldToOther:189 [web: open.spotify] | -53s sirenRestoreVol() by SpotifyPlayback.:746 [web: open.spotify] | -50s pause() by SpotifyPlayback.yieldToOther:189 [web: open.spotify] | -50s sirenRestoreVol() by SpotifyPlayback.:746 [web: open.spotify] | -47s sirenFade(0, 110, 'out') by SpotifyPlayback.:746 [web: open.spotify] | -47s pause() by SpotifyPlayback.yieldToOther:189 [web: open.spotify] | -47s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify]
Spotify answers (last 20): -1965s no session playing=null -> no session: paused
hidden web pages now: open.spotify
new web pages held for a song start: 8
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/3171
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
today: 92 requests, 61 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  15  PUT /me/player/play
  13  GET /playlists/*
  12  GET /me/top/tracks
  11  GET /search
  9  GET /me/player
  6  GET /me/top/artists
  6  GET /me/following
  5  GET /me/player/recently-played
  4  GET /me/albums
  3  GET /me/player/queue
  2  GET /me/tracks
  2  GET /me
  1  POST /me/playlists
  1  POST /playlists/*/items
  1  PUT /me/player
  1  GET /me/player/devices
this run by kind:
  8  PUT /me/player/play
  4  GET /playlists/*
  3  GET /me/top/artists
  3  GET /me/top/tracks
  3  GET /me/following
  2  GET /me/player/recently-played
  2  GET /me/player/queue
  1  GET /me/albums
  1  GET /me/player/devices
  1  PUT /me/player
  1  GET /me
  1  GET /me/player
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
record: 6 with a clip, 6 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 30, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 6 judged
  6BOgN046AFobs2sZV7YlRy: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  In Your Corner / Imagine Dragons: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  7jwDuO7UZvWs77KNj9HbvF: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  Gods Don’t Pray / Imagine Dragons: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  Fire in These Hills / Imagine Dragons: none (21 frames) [asked 202x360, got 202x359, read 21/21]
canvas place: cover 50 %, main 0 %
stage changes:
  2jP56WTCglcD8lBh9wwTUA: slide
  6BOgN046AFobs2sZV7YlRy: plain (player shut)
  2jP56WTCglcD8lBh9wwTUA: plain (player shut)
  7xDd7gl6AGgpiOz5trz4dM: plain (player shut)
  2Wop6FEmIstWTMeQb0TXcw: plain (player shut)
  2Morv8EWzWFsfbqG8vdUfy: plain (player shut)
  sTRVgOOKWWY: plain (player shut)
  qSNX3DwwXJA: plain (player shut)
  6KmrCHbuNOsdoeDOpwetr7: plain (player shut)
  YsyMgK-Y_kw: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 75 %
clip changes:
  6BOgN046AFobs2sZV7YlRy: no slide, came in as cover, first frame cover, clip's first picture 150 ms at 16 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  1741841621: no slide, came in as still, first frame still, clip's first picture 137 ms at 15 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  1741841621: no slide, came in as still, first frame still, clip's first picture 269 ms at 5 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  1741841621: slide, came in as still, first frame still, clip's first picture 344 ms at 4 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  1741841621: no slide, came in as still, first frame still, clip's first picture 218 ms at 17 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · player · skip trace
```
⏭ slide · asked 0 ms · state 166 ms · screen 15703 ms · art whole · expected spotify:2jP56WTCglcD8lBh9wwTUA · player next spotify:2jP56WTCglcD8lBh9wwTUA · came spotify:2jP56WTCglcD8lBh9wwTUA (as expected)
```

### PASS · spotify · home recent
```
seen 1 places (front spotify:album), app heard 7 songs, history asked 1 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Imagine Dragons: found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9)
my artists kept: 0 / 0, 0 KB (others 405 KB)
artist releases: none yet
last artist times: playing song, Imagine Dragons (early): search us 75 ms, songs 58 ms, page 861 ms, web motion 872 ms, colours drawn at 1816 ms, photo drawn at 2514 ms, logo drawn at 2515 ms
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Imagine Dragons — LOOM (YTM); stores in turn kr, us, jp; answer from us
  apple motion: album 1741841621, video on the page (motionDetailSquare, motionDetailTall), 28 variants, picked 1080x1080 avc1, one file .mp4, 15.0 s, 6844 KB
  motionDetailSquare: https://mvod.itunes.apple.com/itunes-assets/HLSVideo221/v4/63/f8/36/63f836ca-76fc-bf2f-2235-7dd94a8cf8c4/P855032180_defa
  motionDetailTall: https://mvod.itunes.apple.com/itunes-assets/HLSVideo211/v4/61/51/85/615185c5-9397-0466-efcb-e2b6d2bb5a2b/P855012135_defa
  variant 768x768 avc1.64001f
  variant 768x768 hvc1.2.20000000.L123.B0
  variant 360x360 avc1.64001f
  variant 408x408 avc1.64001f
  variant 456x456 avc1.64001f
  variant 486x486 avc1.64001f
  variant 486x486 avc1.64001f
  variant 486x486 avc1.64001f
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
web player token: token read, ends in 82978 min
  song playing: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (904 chars)
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 1 albums with a moving cover, 3 without; setting on; over Canvas (setting) off; song playing: moving cover kept, Canvas said none; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: album 1741841621: notes from modalPresentationDescriptor.paragraphText (short 0, whole 44 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(44), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(63)
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 1 albums with notes, 1 without; language ko; last skip: -
```

### FAIL · youtube music · stream: video YsyMgK-Y_kw (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3088936 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3088936 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 228 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 158 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 197 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 144 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 36 ms; past 1 MB: OK
```

### PASS · youtube music · what the playing song is
```
MUSIC_VIDEO_TYPE_ATV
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
  'BLOODY STREAM - JoJo's Bizar' / 'Anime Pro - Anime on Piano • 조회수 24만' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream - Coda [Jojo’s' / 'Glasses Duck • 조회수 17만회 • 1:32' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Op ' / '동영상 • Idk Pochiツ • 조회수 50만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream – Coda - JoJo'' / '동영상 • Irale - Music • 조회수 1천회' row watch, title watch, item id yes, play none, type UGC -> SONG
  '【JOJO'S BIZARRE ADVENTURE 】B' / '동영상 • makoto nakamura ⇄ makocchang's' row watch, title watch, item id yes, play none, type UGC -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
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
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM(オルゴール)' / 'Mutsuhiro Nishiwaki • アニソンベスト Vol.12' row watch, title watch, item id yes, play none, type ATV -> SONG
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
  'BLOODY STREAM by Coda - Topi' / '재생목록 • lianaperhaps • 조회수 19회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  '포포' / '프로필 • @포포-u7q' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top ALBUM, songs 29, videos 0, artists 4, albums 4, playlists 3; plain: 1 card, shelves [], 22 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-83s list #2 of 10 stands in (dir 1, Spotify went on, found out now)
-79s list #3 of 10 stands in (dir 0, Spotify went on, found out now)
-78s album pages for 'Eyes Closed': 5 albums answered, opened 'LOOM' 10 rows, 10 to play ['Wake Up' by 'Imagine Dragons' 0s; 'Nice to Meet You' by 'Imagine Dragons' 0s; 'Eyes Closed' by 'Imagine Dragons' 0s] | 'Eyes Closed' 1 rows, 1 to play ['Eyes Closed' by 'Imagine Dragons' 0s] | 'Imagine Dragons (Live in Vegas)' 23 rows, 23 to play ['My Life (Live in Vegas)' by 'Imagine Dragons' 0s; 'Believer (Live in Vegas)' by 'Imagine Dragons' 0s; 'Las Vegas, Our Home (Live in' by 'Imagine Dragons' 0s]
-78s want 'Eyes Closed' / 'Imagine Dragons' 200s on 'LOOM': took ATV 'Eyes Closed' by 'Imagine Dragons' 0s on 'LOOM' (from its album's page)
-78s list #2 of 10 stands in (dir 0, found out now)
-77s list #2 of 10 stands in (dir 0, found out now)
-76s list #2 of 10 stands in (dir 0, found out now)
-75s list #8 of 10 stands in (dir 0, Spotify went on, found out now)
-74s album pages for 'Take Me to the Beach': 6 albums answered, opened 'Take Me to the Beach (feat. Ado)' 1 rows, 1 to play ['Take Me to the Beach (feat. ' by 'Imagine Dragons' 0s] | 'Take Me to the Beach (feat. Baker Bo' 1 rows, 1 to play ['Take Me to the Beach (feat. ' by 'Imagine Dragons' 0s] | 'LOOM' 10 rows, 10 to play ['Wake Up' by 'Imagine Dragons' 0s; 'Nice to Meet You' by 'Imagine Dragons' 0s; 'Eyes Closed' by 'Imagine Dragons' 0s]
-74s want 'Take Me to the Beach' / 'Imagine Dragons' 167s on 'LOOM': took ATV 'Take Me to the Beach (feat. Ado)' by 'Imagine Dragons' 0s on 'Take Me to the Beach (feat. ' (from its album's page)
-74s looked up ahead 'Take Me to the Beach': found
-74s want 'Fire in These Hills' / 'Imagine Dragons' 219s on 'LOOM': took ATV 'Fire in These Hills' by 'Imagine Dragons' 220s
-73s list #2 of 10 stands in (dir 0, found out now)
-72s list #1 of 10 stands in (dir 0, Spotify went on, found out now)
-71s list #1 of 10 stands in (dir 0, found out now)
-68s album pages for 'Nice to Meet You': 6 albums answered, opened 'LOOM' 10 rows, 10 to play ['Wake Up' by 'Imagine Dragons' 0s; 'Nice to Meet You' by 'Imagine Dragons' 0s; 'Eyes Closed' by 'Imagine Dragons' 0s] | 'Mercury : Acts 1 & 2' 25 rows, 25 to play ['Enemy (from the series Arcan' by 'Imagine Dragons,' 0s; 'My Life' by 'Imagine Dragons' 0s; 'Lonely' by 'Imagine Dragons' 0s] | 'Imagine Dragons (Live in Vegas)' 23 rows, 23 to play ['My Life (Live in Vegas)' by 'Imagine Dragons' 0s; 'Believer (Live in Vegas)' by 'Imagine Dragons' 0s; 'Las Vegas, Our Home (Live in' by 'Imagine Dragons' 0s]
-68s want 'Nice to Meet You' / 'Imagine Dragons' 190s on 'LOOM': took ATV 'Nice to Meet You' by 'Imagine Dragons' 0s on 'LOOM' (from its album's page)
-63s album pages for 'In Your Corner': 6 albums answered, opened 'LOOM' 10 rows, 10 to play ['Wake Up' by 'Imagine Dragons' 0s; 'Nice to Meet You' by 'Imagine Dragons' 0s; 'Eyes Closed' by 'Imagine Dragons' 0s] | 'Origins' 12 rows, 12 to play ['Natural' by 'Imagine Dragons' 0s; 'Boomerang' by 'Imagine Dragons' 0s; 'Machine' by 'Imagine Dragons' 0s] | 'Mercury : Acts 1 & 2' 25 rows, 25 to play ['Enemy (from the series Arcan' by 'Imagine Dragons,' 0s; 'My Life' by 'Imagine Dragons' 0s; 'Lonely' by 'Imagine Dragons' 0s]
-63s want 'In Your Corner' / 'Imagine Dragons' 239s on 'LOOM': took ATV 'In Your Corner' by 'Imagine Dragons' 0s on 'LOOM' (from its album's page)
-63s want 'Gods Don’t Pray' / 'Imagine Dragons' 169s on 'LOOM': took ATV 'Gods Don’t Pray' by 'Imagine Dragons' 170s
-58s album pages for 'Don’t Forget Me': 6 albums answered, opened 'LOOM' 10 rows, 10 to play ['Wake Up' by 'Imagine Dragons' 0s; 'Nice to Meet You' by 'Imagine Dragons' 0s; 'Eyes Closed' by 'Imagine Dragons' 0s] | 'Mercury : Acts 1 & 2' 25 rows, 25 to play ['Enemy (from the series Arcan' by 'Imagine Dragons,' 0s; 'My Life' by 'Imagine Dragons' 0s; 'Lonely' by 'Imagine Dragons' 0s] | 'Reflections (From The Vault Of Smoke' 14 rows, 14 to play ['Woke (Demo)' by 'Imagine Dragons' 0s; 'The Ghost Intervention (Demo' by 'Imagine Dragons' 0s; 'Monica (Demo)' by 'Imagine Dragons' 0s]
-58s want 'Don’t Forget Me' / 'Imagine Dragons' 178s on 'LOOM': took ATV 'Don’t Forget Me' by 'Imagine Dragons' 0s on 'LOOM' (from its album's page)
-58s looked up ahead 'Gods Don’t Pray': found
-58s looked up ahead 'Don’t Forget Me': found
-55s album pages for 'Kid': 6 albums answered, opened 'LOOM' 10 rows, 10 to play ['Wake Up' by 'Imagine Dragons' 0s; 'Nice to Meet You' by 'Imagine Dragons' 0s; 'Eyes Closed' by 'Imagine Dragons' 0s] | 'Children of the Sky (a Starfield son' 1 rows, 1 to play ['Children of the Sky (a Starf' by 'Imagine Dragons' 0s] | 'Mercury : Acts 1 & 2' 25 rows, 25 to play ['Enemy (from the series Arcan' by 'Imagine Dragons,' 0s; 'My Life' by 'Imagine Dragons' 0s; 'Lonely' by 'Imagine Dragons' 0s]
-55s want 'Kid' / 'Imagine Dragons' 159s on 'LOOM': took ATV 'Kid' by 'Imagine Dragons' 0s on 'LOOM' (from its album's page)
```

### PASS · youtube music · start times: last songs
```
-1991s warm-up: visitor id yes 354 ms, InnerTubeX built 15 ms
-67s video p7DnxRRuqzM: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 7078 ms [visitor id 0 ms, InnerTubeX answered 6729 ms, range past 1 MB came 348 ms]
-66s video sTRVgOOKWWY: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 7556 ms [visitor id 0 ms, InnerTubeX answered 7244 ms, range past 1 MB came 311 ms]
-65s video qSNX3DwwXJA: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 7074 ms [visitor id 0 ms, InnerTubeX answered 6732 ms, range past 1 MB came 342 ms]
-61s video YsyMgK-Y_kw: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 2616 ms [visitor id 0 ms, InnerTubeX answered 2251 ms, range past 1 MB came 364 ms]
-61s video YsyMgK-Y_kw: player had the address after 2618 ms, ready to play 79 ms later
-56s video e58eK2jatB4: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 2788 ms [visitor id 0 ms, InnerTubeX answered 2112 ms, range past 1 MB came 675 ms]
-55s video AGYX8O5PpwQ: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 3388 ms [visitor id 0 ms, InnerTubeX answered 2988 ms, range past 1 MB came 399 ms]
```

### WARN · lyrics · now playing: what was found
```
Imagine Dragons - Nice to Meet You
source: Apple Music (lrc.red), 50 lines, synced true, word timing true, translated lines 0, pronunciation false
credit lines: 0, first sung line at 19024 ms, made for a 190 s recording (song 190 s)
linked by hand: no
last lines: 178939ms True believer | 179941ms To meet again | 180701ms Anyway, it's nice to meet you
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyric video reading: not asked: waits for Wi-Fi (a video is downloaded)
lyrics lookup times:
Nice to Meet You: first 0.8 s, all 19.7 s
Eyes Closed: first 0.7 s, all 18.0 s
In Your Corner: first 0.0 s, all 4.2 s
Gods Don’t Pray: first 1.5 s, all 7.2 s (translation)
Don’t Forget Me: first 3.3 s, all 22.6 s
Kid: first 1.9 s, all 6.1 s (translation)
Fire in These Hills: first 1.8 s, all 22.3 s
Eyes Closed (feat. J Balvin): first 0.4 s, all 18.3 s
Machine: first 1.8 s, all 11.8 s (skipped past)
Machine: first 0.0 s, all 1.8 s (skipped past)
synced sources over the last songs:
apple_ttml: shown 5, answered 10, nothing 0, not waited for 1, skipped 0 (of 11 songs)
lyricsplus: shown 3, answered 10, nothing 0, not waited for 1, skipped 0 (of 11 songs)
betterlyrics: shown 0, answered 10, nothing 0, not waited for 1, skipped 0 (of 11 songs)
portato: shown 2, answered 9, nothing 0, not waited for 2, skipped 0 (of 11 songs)
unison: shown 0, answered 0, nothing 6, not waited for 5, skipped 0 (of 11 songs)
ytm_lyrics: shown 0, answered 0, nothing 11, not waited for 0, skipped 0 (of 11 songs)
netease: shown 1, answered 5, nothing 0, not waited for 6, skipped 0 (of 11 songs)
lrclib: shown 0, answered 6, nothing 0, not waited for 5, skipped 0 (of 11 songs)
qq: shown 0, answered 0, nothing 2, not waited for 9, skipped 0 (of 11 songs)
kugou: shown 0, answered 10, nothing 0, not waited for 1, skipped 0 (of 11 songs)
```

### PASS · lyrics · providers: the playing song
```
Imagine Dragons - Nice to Meet You
Apple Music (lrc.red): 1
NetEase: 10
LRCLIB: 17
Kugou: 9
Genius: 6
best: Apple Music (lrc.red) · Imagine Dragons - Nice to Meet You (191 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (112 ms)
lyrics-api.binimum.org 200, 1 results (629 ms)
```

### INFO · lyric video reading · recent readings
```
12-14 16:33 · auto · Imagine Dragons - Nice to Meet You · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-14 16:33 · auto · Imagine Dragons - In Your Corner · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-14 16:33 · auto · Imagine Dragons - Eyes Closed · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-14 16:33 · auto · Imagine Dragons - Fire in These Hills · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-14 16:33 · auto · Imagine Dragons, J Balvin - Eyes Closed (feat. J Balvin) · waits for Wi-Fi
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
Canvas: clip 1080x1080, shown 1.00
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 1.8, around 1.2, mirror texture 25.7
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

### WARN · transitions · 2. portrait: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
Canvas: clip 1080x1080, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 22.6, around 1.3, mirror texture 9.4 → hard line; bottom: across 1.5, around 1.0, mirror texture 15.6; left: at the window's border; right: at the window's border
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

### WARN · transitions · 3. unfolded: split · cover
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
Canvas: clip 1080x1080, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 22.0, around 1.0, mirror texture 7.8 → hard line; bottom: across 1.1, around 0.9, mirror texture 15.6; left: across 0.2, around 1.0, mirror texture 11.0; right: at the window's border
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

### WARN · transitions · 4. landscape: split · cover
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
Canvas: clip 1080x1080, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 23.8, around 1.1, mirror texture 7.9 → hard line; bottom: across 1.1, around 0.9, mirror texture 15.6; left: across 0.2, around 1.4, mirror texture 21.2; right: at the window's border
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

### WARN · transitions · 5. portrait: split · cover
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
Canvas: clip 1080x1080, shown 1.00
picture: shots/t5_cover.jpg
mirror seams: top: across 22.0, around 1.0, mirror texture 7.8 → hard line; bottom: across 1.1, around 0.9, mirror texture 15.6; left: across 0.2, around 1.0, mirror texture 11.0; right: at the window's border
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
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,476.8
cover: 97.8,0.0,293.3,195.6
plateau: 8.0,186.8,383.1,396.8
strip: 8.0,408.8,383.1,472.8
sheet: -146.7,-244.4,537.8,440.0
Canvas: clip 1080x1080, shown 1.00
picture: shots/t6_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 8.4, around 1.4, mirror texture 18.9; right: across 2.0, around 1.5, mirror texture 25.7
```

### PASS · transitions · 6. folded: player · lyrics
```
window 391x665 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,665.5
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,419.5,383.1,629.5
strip: 8.0,641.5,383.1,705.5 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 391x474 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,474.3
cover: 97.8,0.0,293.3,195.6
plateau: 8.0,184.3,383.1,394.3
strip: 8.0,406.3,383.1,470.3
sheet: -146.7,-244.4,537.8,440.0
Canvas: clip 1080x1080, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 8.3, around 1.4, mirror texture 19.0; right: across 2.1, around 1.5, mirror texture 25.5
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x474 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,474.3
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,228.3,383.1,438.3
strip: 8.0,450.3,383.1,514.3 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t7_lyrics.jpg
```

### WARN · transitions · 8. whole screen: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
Canvas: clip 1080x1080, shown 1.00
picture: shots/t8_cover.jpg
mirror seams: top: across 22.4, around 1.1, mirror texture 9.4 → hard line; bottom: across 1.1, around 0.9, mirror texture 15.6; left: at the window's border; right: at the window's border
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
