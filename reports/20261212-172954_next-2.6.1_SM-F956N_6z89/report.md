# Siren Next self test 2.6.1 · SM-F956N
2026-12-12 17:27:25 GMT+09:00, 146 s

**0 fail · 3 warn · 48 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.6.1 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-12 17:19:51 other (system) |  |
| INFO | device | speed | slow frames 8.5% of 32422, frame ms p50 17.5 / p95 51.0 / p99 69.5 (120 Hz) · start: first frame 0.61 s, home row 0.84 s, fresh row 0.89 s |  |
| INFO | device | lyrics page frames | lyrics page: 11525 frames, mean 22.6 ms (ui 3.1, render 5.9, gpu 8.5), late 9.2 %, late with a hidden web page 1059 |  |
| INFO | player | layout now | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 34 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 181 frames · ok the player grew over 47 frames · ok the tabs stayed in place as the player opened beside the pages |  |
| PASS | player | round · split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · split · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · split · queue | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · split · song info | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · full · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · full · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| INFO | playback | state and output | this phone, up next 19 |  |
| WARN | playback | in-app player | page worst stand-still 3183 ms, stalls 5, other Siren players: none |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 138 today (54 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 291 |
| PASS | spotify | player state (/me/player) | answered | 137 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 581 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 285 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/56, albums 5/255, artists 5/147, public playlist 50 | 1569 |
| WARN | spotify | canvas | answered, no clip | 137 |
| PASS | player | skip trace | 7 presses, each the song expected |  |
| INFO | player | lyric clock | lyricClock: reports/min=8.8 meanErr=337ms snaps=38 |  |
| PASS | spotify | home recent | seen 6 places (front spotify:album), app heard 17 songs, history asked 7 min ago, played since |  |
| PASS | apple | web player, sign-in kept | page up and signed in |  |
| INFO | apple | playback: last errors | nothing played through Apple since the app started |  |
| PASS | apple | home: answer shapes (keys and counts) | answered 9/9; rows/items: recent 8, recs 10/99, playlists 1/31, heard 1/30, added 1/10, albums 1/100, artists 1/100, heavy 1/6, charts 3/60 |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, photo 197 KB (search jp 66 ms, songs 15 ms, page 821 ms, photo 351 ms) | 1240 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1665044874, none: no video address on the album page; kept 1 | 3676 |
| PASS | lyrics | now playing: what was found | Namuwiki · Apple Music (lrc.red): 42 lines synced, 42 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 17 candidates | 6163 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 719 |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 3 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 61 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 693 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 211 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2909 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 557 |
| PASS | transitions | 1. portrait | 749x872dp, kept |  |
| PASS | transitions | 1. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 872x749dp, kept |  |
| PASS | transitions | 2. landscape: split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. folded | 391x959dp, kept |  |
| PASS | transitions | 3. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 4. portrait | no change in 30 s |  |
| PASS | transitions | 5. landscape | 959x391dp, kept |  |
| PASS | transitions | 5. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 5. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. unfolded | 872x749dp, kept |  |
| PASS | transitions | 6. unfolded: split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 6. unfolded: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 872x372dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 873x372 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 873x372 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 749x872dp, kept |  |
| PASS | transitions | 8. whole screen: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.6.1 (code 87, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 873x750dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Hoshimachi Suisei - 褪せたハナミドリ (SPOTIFY, 217 s, playing)
```

### INFO · device · crashes and freezes
```
12-12 17:19:51 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-12 17:19:50 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-12 15:23:36 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-12 15:23:36 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
```

### INFO · device · speed
```
slow frames 8.5% of 32422, frame ms p50 17.5 / p95 51.0 / p99 69.5 (120 Hz)
recorded over 445 s, 43 not measured
slow frames, avg ms: delay=13.3 anim=3.8 draw=5.4 sync=0.7 issue=12.7 swap=1.1 gpu=10.9 total=53.9
lyrics page: 11525 frames, mean 22.6 ms (ui 3.1, render 5.9, gpu 8.5), late 9.2 %, late with a hidden web page 1059
lyrics beside: 14267 frames, mean 18.8 ms (ui 1.5, render 5.4, gpu 7.9), late 6.4 %, late with a hidden web page 915
lyrics drawing: captions drawn 18572 (reading the clock 17888), line layers now 1, lines rasterized 597 (793.1 MB)
lyrics rasters: 1.34 lines / s, evicted before drawn 1; poured backgrounds blurred 1089
after lyrics seeks: 1 seeks, 104 frames in the second after, late 6, over 50 ms 6, worst 73.8 ms
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 1.0, 71.7, 3172.4
  Lyrics.measure: 1.8, 24.8, 565.9
  plateau.face: 0.1, 2.2, 185.5
  Lyrics.drawRow: 0.1, 6.0, 163.3
  Lyrics.drawVertices: 0.0, 3.2, 69.9
  lyrics.page: 0.0, 10.7, 36.1
  stage.mirror: 0.0, 9.1, 35.2
  Lyrics.prefetchTexture: 0.0, 0.3, 1.0
  Lyrics.layerCache: 0.0, 0.1, 0.5
  canvas.ambient: 0.0, 0.1, 0.2
main-thread log off (Settings > Debug)

this start: first frame 0.61 s, home row 0.84 s, fresh row 0.89 s
last starts:
  12-12 13:20 first frame 0.33 s, home row 49.59 s, fresh row 49.61 s
  12-12 15:23 first frame 0.50 s, home row 0.67 s, fresh row 0.75 s
  12-12 17:20 first frame 0.61 s, home row 0.84 s, fresh row 0.89 s
```

### INFO · device · lyrics page frames
```
lyrics page: 11525 frames, mean 22.6 ms (ui 3.1, render 5.9, gpu 8.5), late 9.2 %, late with a hidden web page 1059
lyrics beside: 14267 frames, mean 18.8 ms (ui 1.5, render 5.4, gpu 7.9), late 6.4 %, late with a hidden web page 915
lyrics drawing: captions drawn 18572 (reading the clock 17888), line layers now 1, lines rasterized 597 (793.1 MB)
lyrics rasters: 1.34 lines / s, evicted before drawn 1; poured backgrounds blurred 1089
after lyrics seeks: 1 seeks, 104 frames in the second after, late 6, over 50 ms 6, worst 73.8 ms
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 439.0,29.9,872.0,462.9
plateau: 446.4,470.9,864.7,653.9
strip: 446.4,661.9,864.7,733.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -102.2,-511.4,1413.3,1004.1
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 34
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 181 frames
ok the player grew over 47 frames
info largest move of the pane in one frame 775dp
ok the tabs stayed in place as the player opened beside the pages
info music bar 452–857dp → none
```

### PASS · player · round · split · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 439.0,29.9,872.0,462.9
plateau: 446.4,470.9,864.7,653.9
strip: 446.4,661.9,864.7,733.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -102.2,-511.4,1413.3,1004.1
picture: shots/r2_cover.jpg
mirror seams: top: across 1.9, around 1.4, mirror texture 38.8; bottom: across 0.2, around 0.7, mirror texture 37.3; left: across 0.6, around 1.1, mirror texture 30.7; right: at the window's border
```

### PASS · player · round · split · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,522.9,864.7,705.9
strip: 446.4,713.9,864.7,785.9 content=0.0
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: 386.4,-38.1,610.4,185.9
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · split · lyrics, controls gone
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,534.9,864.7,717.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: 386.4,-38.1,610.4,185.9
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · split · queue
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 439.0,29.9,872.0,462.9
plateau: 446.4,33.9,864.7,177.9
strip: 446.4,185.9,864.7,257.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -102.2,-511.4,1413.3,1004.1
picture: shots/r2_queue.jpg
```

### PASS · player · round · split · song info
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 439.0,29.9,872.0,462.9
plateau: 446.4,33.9,864.7,177.9
strip: 446.4,185.9,864.7,257.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -102.2,-511.4,1413.3,1004.1
picture: shots/r2_song_info.jpg
```

### PASS · player · round · full · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 0.0,0.0,872.7,749.9
cover: 0.0,163.7,436.4,600.1
plateau: 452.4,289.0,856.7,519.0
strip: 452.4,527.0,856.7,583.0
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau 16.0 from its edge)
sheet: -545.5,-381.7,981.8,1145.5
picture: shots/r3_cover.jpg
mirror seams: top: across 1.2, around 1.1, mirror texture 39.0; bottom: across 0.7, around 0.7, mirror texture 37.1; left: at the window's border; right: across 2.8, around 2.3, mirror texture 26.6
```

### PASS · player · round · full · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 0.0,0.0,872.7,749.9
cover: 0.0,29.9,436.4,466.3
plateau: 16.0,499.9,420.4,729.9
strip: 452.4,673.9,856.7,729.9
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-515.6,981.8,1011.7
picture: shots/r3_lyrics.jpg
```

### INFO · playback · state and output
```
playing: true, position 30 s of 217 s
shuffle true, repeat OFF
output: this phone
from: ALBUM, up next 19 songs
in-app player (streaming scope): true
last fades (in-app player): out 115ms 8 steps, in 182ms 12 steps, out 117ms 8 steps, in 196ms 13 steps, out 256ms 3 steps, in 232ms 6 steps, out 116ms 8 steps, in 195ms 13 steps
in-app player reconnects: 1, pages made again: 0, last no-device recovery: -
Connect (last 10): -458s answer Computer/3e49 playing=true | -454s answer Computer/3e49 playing=false | -449s transfer to this phone play=false | -449s transfer answer ok | -446s answer this phone playing=false
media keys and session (last 10): -449s connected io.github.ihaival.siren.next | -449s connected io.github.ihaival.siren.next | -449s connected com.samsung.wearable.watch7plugin | -448s connected com.widgets.music
output picks (last 10): none
```

### WARN · playback · in-app player
```
page heartbeat: last 1s ago, worst stand-still 3183ms, stalls over 1000ms: 5
heartbeats: -113s max gap 251ms [web: apple music, open.spotify] | -103s max gap 250ms [web: apple music, open.spotify] | -93s max gap 254ms [web: apple music, open.spotify] | -82s max gap 256ms [web: apple music, open.spotify] | -72s max gap 252ms [web: apple music, open.spotify] | -62s max gap 253ms [web: apple music, open.spotify] | -52s max gap 252ms [web: apple music, open.spotify] | -42s max gap 251ms [web: apple music, open.spotify] | -31s max gap 252ms [web: apple music, open.spotify] | -21s max gap 253ms [web: apple music, open.spotify] | -11s max gap 250ms [web: apple music, open.spotify] | -1s max gap 252ms [web: apple music, open.spotify]
states (last 40): -260s playing 0.0s 0E0k [web: apple music, open.spotify] | -260s playing 0.0s 0E0k [web: apple music, open.spotify] | -259s playing 1.0s 0E0k [web: apple music, open.spotify] | -259s playing 1.0s 0E0k [web: apple music, open.spotify] | -258s playing 0.0s 1VMB [web: apple music, open.spotify] | -258s playing 0.0s 1VMB [web: apple music, open.spotify] | -258s playing 0.0s 1VMB [web: apple music, open.spotify] | -258s playing 0.0s 1VMB [web: apple music, open.spotify] | -258s playing 0.0s 1VMB [web: apple music, open.spotify] | -257s playing 0.0s 1VMB [web: apple music, open.spotify] | -257s playing 0.0s 1VMB [web: apple music, open.spotify] | -257s playing 0.0s 1VMB [web: apple music, open.spotify] | -257s playing 0.0s 1VMB [web: apple music, open.spotify] | -256s playing 1.0s 1VMB [web: apple music, open.spotify] | -256s playing 1.0s 1VMB [web: apple music, open.spotify] | -253s playing 0.0s 5VXc [web: apple music, google search, open.spotify] | -253s playing 0.0s 5VXc [web: apple music, google search, open.spotify] | -252s playing 0.0s 5VXc [web: apple music, google search, open.spotify] | -252s playing 0.0s 5VXc [web: apple music, google search, open.spotify] | -252s playing 0.0s 5VXc [web: apple music, google search, open.spotify] | -252s playing 0.0s 5VXc [web: apple music, google search, open.spotify] | -251s playing 0.0s 5VXc [web: apple music, google search, open.spotify] | -251s playing 0.1s 5VXc [web: apple music, google search, open.spotify] | -250s playing 1.3s 5VXc [web: apple music, google search, open.spotify] | -250s playing 1.3s 5VXc [web: apple music, google search, open.spotify] | -221s playing 30.2s 5VXc [web: apple music, open.spotify] | -221s playing 30.2s 5VXc [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -158s playing 0.0s 4YbC [web: apple music, open.spotify] | -157s playing 1.0s 4YbC [web: apple music, open.spotify] | -156s playing 1.0s 4YbC [web: apple music, open.spotify] | -127s playing 30.2s 4YbC [web: apple music, open.spotify] | -127s playing 30.5s 4YbC [web: apple music, open.spotify]
commands (last 40): -457s connect() by Handler.handleCallback:1095 [web: apple music] | -456s activateElement() by Handler.handleCallback:1095 [web: apple music, open.spotify] | -448s resume() by SpotifyPlayback.toggle:559 [web: apple music, google search, open.spotify] | -445s resume() by SpotifyPlayback.toggle:559 [web: apple music, open.spotify] | -440s resume() by SpotifyPlayback.toggle:559 [web: apple music, google search, open.spotify] | -427s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:578 [web: apple music, google search, open.spotify] | -427s nextTrack() by SpotifyPlayback.:578 [web: apple music, google search, open.spotify] | -426s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, google search, open.spotify] | -424s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:578 [web: apple music, google search, open.spotify] | -424s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, google search, open.spotify] | -424s previousTrack() by SpotifyPlayback.:578 [web: apple music, google search, open.spotify] | -423s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:578 [web: apple music, google search, open.spotify] | -423s previousTrack() by SpotifyPlayback.:578 [web: apple music, google search, open.spotify] | -423s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, google search, open.spotify] | -421s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:578 [web: apple music, google search, open.spotify] | -421s previousTrack() by SpotifyPlayback.:578 [web: apple music, google search, open.spotify] | -421s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, google search, open.spotify] | -421s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:578 [web: apple music, google search, open.spotify] | -420s previousTrack() by SpotifyPlayback.:578 [web: apple music, google search, open.spotify] | -420s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, google search, open.spotify] | -415s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:578 [web: apple music, open.spotify] | -415s nextTrack() by SpotifyPlayback.:578 [web: apple music, open.spotify] | -415s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, open.spotify] | -408s seek(35480) by SpotifyPlayback.seek:596 [web: apple music, open.spotify] | -284s connect() by Handler.handleCallback:1095 [web: apple music, open.spotify] | -265s sirenFade(0, 110, 'out') by SpotifyPlayback.:725 [web: apple music, open.spotify] | -264s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, open.spotify] | -261s sirenFade(0, 110, 'out') by SpotifyPlayback.:725 [web: apple music, open.spotify] | -261s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, open.spotify] | -258s sirenFade(0, 110, 'out') by SpotifyPlayback.:725 [web: apple music, open.spotify] | -258s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, open.spotify] | -253s sirenFade(0, 110, 'out') by SpotifyPlayback.:725 [web: apple music, google search, open.spotify] | -252s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, google search, open.spotify] | -158s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:578 [web: apple music, open.spotify] | -158s nextTrack() by SpotifyPlayback.:578 [web: apple music, open.spotify] | -158s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: apple music, open.spotify]
Spotify answers (last 20): -458s Computer/3e49 playing=true 27.7s -> merged | -454s Computer/3e49 playing=false 30.9s -> merged | -452s Computer/3e49 playing=false 30.9s -> merged | -447s Computer/3e49 playing=false 30.9s -> ignored (transfer) | -446s this phone playing=false 30.9s -> merged | -443s this phone playing=false 30.9s -> merged | -438s this phone playing=false 30.9s -> merged
hidden web pages now: apple music, open.spotify
new web pages held for a song start: 2
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: none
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
today: 138 requests, 54 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  22  GET /me/player
  17  PUT /me/player/play
  13  GET /me/player/queue
  13  PUT /me/player/repeat
  12  GET /search
  9  GET /me/player/devices
  7  GET /me/albums
  7  GET /playlists/*
  6  GET /me/top/artists
  6  GET /me/following
  6  GET /me/top/tracks
  5  PUT /me/player
  4  GET /me/player/recently-played
  2  GET /me/tracks
  2  GET /me
  2  GET /me/playlists
  2  PUT /me/player/pause
  1  POST /me/player/next
  1  POST /me/player/previous
  1  PUT /me/player/shuffle
this run by kind:
  7  GET /me/player
  4  PUT /me/player/play
  2  GET /me/player/devices
  2  GET /me/player/queue
  1  PUT /me/player
  1  PUT /me/player/pause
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
record: 42 with a clip, 19 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 3, errors 0, reopened 0, surface back 0
canvas bands: 2 banded / 42 judged
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  0kdqcbwei4MDWFEX5f33yG: top 16 / bottom 14 of 359 rows, 32 frames, edge wobble 1, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  1VMBapbhHidf6ALFszT7w1: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5zdyuqPOZ6oR6a4ZtqI1vl: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0heeNYlwOGuUSe7TgUD27B: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  0A1JLUlkZkp2EFrosoNQi0: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  Chatter Chatter / 宝鐘マリン, Hoshimachi Suisei: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  0bv6tutpCuYApSXTF0AKrP: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0V3wPSX9ygBnCm8psDIegu: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  1YXot2MLAG9sttepCtBRM7: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  1xwAWUI6Dj0WGC3KiUPN0O: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  3Sgit2OAwwSJtktbEC61cE: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7KokYm8cMIXCsGVmUvKtqf: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  1wtOxkiel43cVs0Yux5Q4h: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  65HcaAy1eQRr5pxVvVAqc5: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  3eX0NZfLtGzoLUxPNvRfqm: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  1IFyAcFGKEoAcdFa8WwLk0: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5ZqO8UI3rELw35xCb8oF7c: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  3rWDp9tBPQR9z6U5YyRSK4: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7iMmJciZihn8wrKGabtTLU: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  747LeNCUC3bF2h43E73rFh: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4ETc1oFREuqQss7VQ1Y4mj: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  1CC9gpmBhKRr9SzYEfStct: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  4GvJskA0Jn4NorP2YWxuaf: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6Sj8igey2JUWN6HtmiADtq: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  3qoftcUZaUOncvIYjFSPdE: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  6TEftSkmWdTm1EpThnwqh6: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  4XObDlhGp6sREJoZj2lFv2: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  6WT1tWfxUQREmEwzc4TRMV: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  3OHfY25tqY28d16oZczHc8: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4D7BCuvgdJlYvlX5WlN54t: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  0E0kxko3i9b5JxxMoGH3At: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5Y35SjAfXjjG0sFQ3KOxmm: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5xMw6qCcpd2gBXPGTegC4W: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5jQI2r1RdgtuT8S3iG8zFC: none (15 frames) [asked 202x360, got 202x359, read 15/15]
  6pdUfehrxvlrMaNBmNiaJb: none: edge not bright (top 17 / bottom 17 of 358 rows, 32 frames, wobble 0) [asked 165x360, got 165x358, read 32/32]
  6eT2V7nKXyMf47TwPbtgAD: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3CIyK1V4JEJkg02E4EJnDl: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  1f1LjDKKjYlUnbQQLOhaG7: none (30 frames) [asked 202x360, got 202x359, read 30/30]
canvas place: cover 50 %, main 0 %
stage changes:
  5nUfkXOhypzToRLwVrNNGE: slide
  0TzESxJHHhnRh1ukZMksG5: slide
  7xSZAq4mHQdPqm22TruVej: dissolve
  4YbCuzvaTKfUlK9YCIyoij: dissolve
  7xSZAq4mHQdPqm22TruVej: slide
  3CIyK1V4JEJkg02E4EJnDl: dissolve
  0E0kxko3i9b5JxxMoGH3At: dissolve
  1VMBapbhHidf6ALFszT7w1: dissolve
  5VXcsabCd3WBX6UahrAP2k: dissolve
  4YbCuzvaTKfUlK9YCIyoij: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  3CIyK1V4JEJkg02E4EJnDl: slide, came in as cover, first frame cover, clip's first picture 619 ms at 26 ms
  0E0kxko3i9b5JxxMoGH3At: slide, came in as still, first frame still, clip's first picture 265 ms at 20 ms
  1VMBapbhHidf6ALFszT7w1: slide, came in as still, first frame still, clip's first picture 243 ms at 6 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · player · skip trace
```
⏭ at once · asked 0 ms · state 219 ms · screen - · art whole · expected spotify:4YbCuzvaTKfUlK9YCIyoij · player next spotify:4YbCuzvaTKfUlK9YCIyoij · came spotify:4YbCuzvaTKfUlK9YCIyoij (as expected)
⏭ slide · asked 0 ms · state 239 ms · screen - · art whole · expected spotify:7xSZAq4mHQdPqm22TruVej · player next spotify:7xSZAq4mHQdPqm22TruVej · came spotify:7xSZAq4mHQdPqm22TruVej (as expected)
⏮ at once · asked 0 ms · state 533 ms · screen 787 ms · art none · expected - · player next spotify:0TzESxJHHhnRh1ukZMksG5 · came spotify:4YbCuzvaTKfUlK9YCIyoij (?)
⏮ at once · asked 0 ms · state 409 ms · screen - · art none · expected - · player next spotify:5nUfkXOhypzToRLwVrNNGE · came spotify:7xSZAq4mHQdPqm22TruVej (?)
⏮ at once · asked 0 ms · state 362 ms · screen - · art whole · expected spotify:0TzESxJHHhnRh1ukZMksG5 · player next spotify:7aDrJbO2oxuEKG9HMehSON · came spotify:0TzESxJHHhnRh1ukZMksG5 (as expected)
⏮ slide · asked 0 ms · state - · screen - · art whole · expected spotify:0TzESxJHHhnRh1ukZMksG5 · player next spotify:7aDrJbO2oxuEKG9HMehSON · came - (?)
⏭ slide · asked 0 ms · state 830 ms · screen - · art whole · expected spotify:5nUfkXOhypzToRLwVrNNGE · player next spotify:5nUfkXOhypzToRLwVrNNGE · came spotify:5nUfkXOhypzToRLwVrNNGE (as expected)
```

### PASS · spotify · home recent
```
seen 6 places (front spotify:album), app heard 17 songs, history asked 7 min ago, played since
```

### PASS · apple · web player, sign-in kept
```
MusicKit ready: true, problem: null
signed in now: true, signed in before: true, restoring: false
cookies (names only): geo, dslang, site, itre, vrep, media-user-token, mut-refresh, itua, pltvcid, pldfltcid, cmrc_shld_mk_ck, itspod, itspod
media-user-token cookie: true
Widevine: security level L1
```

### INFO · apple · playback: last errors
```
MusicKit ready: true, authorized: true, storefront: kr, problem: null
Apple owns the player: false, playback state from the page: never arrived
EME (Widevine) permission: granted (protected media)
last errors (newest first): none
```

### PASS · apple · home: answer shapes (keys and counts)
```
asked now: true
/v1/me/recent/played → {data:[10 {attributes:{artistName,artwork:{bgColor,hasP3,height,textColor1,textColor2,textColor3,textColor4,url,width},audioTraits:[4],contentRating,copyright,editorialNotes:{short,standard,tagline},genreNames:[2],isCompilation,isComplete,isMasteredForItunes,isPrerelease,isSingle,name,playParams:{id,kind},recordLabel,releaseDate,trackCount,upc,url},href,id,type}],next}
/v1/me/recommendations → {data:[10 {attributes:{display:{decorations:[0],kind},hasSeeAll,isGroupRecommendation,kind,nextUpdateDate,resourceTypes:[1],title:{stringForDisplay},version},href,id,meta:{cachePolicy:{updateDate},metrics:{Platform,moduleType,reco_additionalData,reco_algoId,reco_eligible,reco_id,reco_timeStamp}},relationships:{contents:{data:[5 {…}],href}},type}],meta:{metrics:{Platform,reco_additionalData,reco_algoId,reco_eligible,reco_id,reco_timeStamp}},next}
/v1/me/library/playlists → {data:[31 {attributes:{artwork:{hasP3,height,url,width},canDelete,canEdit,dateAdded,description:{standard},hasCatalog,hasCollaboration,isPublic,lastModifiedDate,name,playParams:{id,isLibrary,kind}},href,id,type}],meta:{total}}
/v1/me/recent/played/tracks → {data:[30 {attributes:{albumArtistName,albumName,artistName,artwork:{bgColor,hasP3,height,textColor1,textColor2,textColor3,textColor4,url,width},audioLocale,audioTraits:[4],composerName,contentRating,discNumber,durationInMillis,genreNames:[2],hasLyrics,hasTimeSyncedLyrics,isAppleDigitalMaster,isMasteredForItunes,isVocalAttenuationAllowed,isrc,name,playParams:{id,kind},previews:[1 {…}],releaseDate,trackNumber,url},href,id,type}],next}
/v1/me/library/recently-added → {data:[10 {attributes:{artistName,artwork:{hasP3,height,url,width},dateAdded,genreNames:[1],name,playParams:{id,isLibrary,kind},releaseDate,trackCount},href,id,type}],next}
/v1/me/library/albums → {data:[100 {attributes:{artistName,artwork:{hasP3,height,url,width},dateAdded,genreNames:[1],name,playParams:{id,isLibrary,kind},trackCount},href,id,type}],meta:{total},next}
/v1/me/library/artists → {data:[100 {attributes:{name},href,id,relationships:{catalog:{data:[1 {…}],href}},type}],meta:{total},next}
/v1/me/history/heavy-rotation → {data:[6 {attributes:{artwork:{bgColor,hasP3,height,textColor1,textColor2,textColor3,textColor4,url,width},isLive,kind,mediaKind,name,playParams:{format,hasDrm,id,kind,mediaType,stationHash},radioUrl,requiresSubscription,url},href,id,type}]}
/v1/catalog/{{storefrontId}}/charts → {meta:{results:{order:[3]}},results:{albums:[1 {chart,data:[20 {…}],href,name,next,orderId,shortName}],playlists:[1 {chart,data:[20 {…}],href,name,next,orderId,shortName}],songs:[1 {chart,data:[20 {…}],href,name,next,orderId,shortName}]}}
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: 音乃瀬奏: match: no artist with these songs (early, not kept)
my artists kept: 0 / 0, 0 KB (others 2815 KB)
artist releases: none yet
last artist times: playing song, 音乃瀬奏 (early): search us 69 ms, search jp 22 ms
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Hoshimachi Suisei — Specter (SPOTIFY)
  apple motion: album 1665044874, none: no video address on the album page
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
store: 1 albums with a moving cover, 1 without; setting on; over Canvas (debug switch) off; song playing: no moving cover, Canvas said none; last skip: -
```

### PASS · lyrics · now playing: what was found
```
Hoshimachi Suisei - 褪せたハナミドリ
source: Namuwiki · Apple Music (lrc.red), 42 lines, synced true, word timing true, translated lines 42, pronunciation true
credit lines: 0, first sung line at 20324 ms, made for a 217 s recording (song 217 s)
linked by hand: no
lyrics lookup times:
Chatter Chatter: first 2.6 s, all 14.2 s (translation)
Wanted, Wasted: first 1.6 s, all 24.3 s (skipped past)
Wrecked: first 0.0 s, all 12.7 s (translation) (skipped past)
synced sources over the last songs:
apple_ttml: shown 2, answered 2, nothing 0, not waited for 1, skipped 0 (of 3 songs)
netease: shown 0, answered 1, nothing 1, not waited for 1, skipped 0 (of 3 songs)
lrclib: shown 1, answered 2, nothing 0, not waited for 1, skipped 0 (of 3 songs)
qq: shown 0, answered 0, nothing 1, not waited for 2, skipped 0 (of 3 songs)
kugou: shown 0, answered 1, nothing 1, not waited for 1, skipped 0 (of 3 songs)
```

### PASS · lyrics · providers: the playing song
```
Hoshimachi Suisei - 褪せたハナミドリ
Apple Music (lrc.red): 1
LRCLIB: 6
NetEase: 9
Genius: 1
best: Apple Music (lrc.red) · Hoshimachi Suisei - 褪せたハナミドリ (217 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (255 ms)
lyrics-api.binimum.org 200, 1 results (464 ms)
```

### WARN · lyric video reading · recent readings
```
12-12 16:15 · auto · カレンチャン (CV. 篠原 侑), スティルインラブ (CV. 宮下早紀), フサイチパンドラ (CV. 佳原萌枝), アドマイヤグルーヴ (CV. 鈴木日菜), ラッキーライラック (CV. 中島由貴), ラヴズオンリーユー (CV. 久保田未夢), ステイゴールド (CV. 松田颯水) - めにしゅき♡ラッシュっしゅ！ · no lyric video · 0 search hits
  note: asked: nothing usable found: search "カレンチャン (CV. 篠原 侑) めにしゅき♡ラッシュっしゅ！ 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 0 results, 0 lyric videos
12-12 15:28 · auto · SZA - SOS · no lyric video · 0 search hits
  note: asked: nothing usable found: search "SZA SOS 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 0 results, 0 lyric videos
12-12 13:26 · auto · SZA - SOS · waits for charging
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

### PASS · transitions · 1. portrait: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,58.6,749.9,431.5
plateau: 384.9,593.7,741.9,776.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-407.6,1216.1,897.7
picture: shots/t1_cover.jpg
mirror seams: top: across 1.9, around 1.6, mirror texture 38.5; bottom: across 0.7, around 0.8, mirror texture 37.3; left: across 0.2, around 1.0, mirror texture 12.5; right: at the window's border
```

### PASS · transitions · 1. portrait: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,645.7,741.9,828.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. landscape: split · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 439.0,29.9,872.0,462.9
plateau: 446.4,470.9,864.7,653.9
strip: 446.4,661.9,864.7,733.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -102.2,-511.4,1413.3,1004.1
picture: shots/t2_cover.jpg
mirror seams: top: across 1.9, around 1.4, mirror texture 38.8; bottom: across 0.2, around 0.7, mirror texture 37.3; left: across 0.6, around 1.1, mirror texture 30.7; right: at the window's border
```

### PASS · transitions · 2. landscape: split · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,522.9,864.7,705.9
strip: 446.4,713.9,864.7,785.9 content=0.0
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: 386.4,-38.1,610.4,185.9
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. folded: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,70.7,391.1,461.8
plateau: 8.0,664.0,383.1,864.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-418.2,880.0,950.7
picture: shots/t3_cover.jpg
mirror seams: top: across 0.5, around 5.2, mirror texture 84.1; bottom: across 2.1, around 2.5, mirror texture 38.1; left: at the window's border; right: at the window's border
```

### PASS · transitions · 3. folded: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,716.0,383.1,916.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 5. landscape: player · cover
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,117.1,895.3,313.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t5_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 2.9, around 2.8, mirror texture 23.8
```

### PASS · transitions · 5. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 16.0,321.1,464.0,374.8
strip: 496.0,321.1,944.0,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau -375.1 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t5_lyrics.jpg
```

### PASS · transitions · 6. unfolded: split · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 439.0,29.9,872.0,462.9
plateau: 446.4,470.9,864.7,653.9
strip: 446.4,661.9,864.7,733.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -102.2,-511.4,1413.3,1004.1
picture: shots/t6_cover.jpg
mirror seams: top: across 6.4, around 3.6, mirror texture 83.2; bottom: across 0.9, around 2.4, mirror texture 37.6; left: across 2.0, around 3.7, mirror texture 34.4; right: at the window's border
```

### PASS · transitions · 6. unfolded: split · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,522.9,864.7,705.9
strip: 446.4,713.9,864.7,785.9 content=0.0
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: 386.4,-38.1,610.4,185.9
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 873x372 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,872.7,372.1
cover: 0.0,0.0,372.1,372.1
plateau: 422.7,98.1,840.7,294.1
strip: 422.7,302.1,840.7,356.1
clip box: 0.0,0.0,372.1,372.1 (melt 18.6, plateau 50.6 from its edge)
sheet: -465.2,-465.2,837.3,837.3
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 3.1, around 3.0, mirror texture 23.6
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 873x372 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,872.7,372.1
cover: 0.0,0.0,372.1,372.1
plateau: 16.0,302.1,420.4,355.8
strip: 452.4,302.1,856.7,356.1
clip box: 0.0,0.0,372.1,372.1 (melt 18.6, plateau -356.1 from its edge)
sheet: -465.2,-465.2,837.3,837.3
picture: shots/t7_lyrics.jpg
```

### PASS · transitions · 8. whole screen: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,58.6,749.9,431.5
plateau: 384.9,593.7,741.9,776.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-407.6,1216.1,897.7
picture: shots/t8_cover.jpg
mirror seams: top: across 6.2, around 4.3, mirror texture 83.8; bottom: across 2.6, around 2.3, mirror texture 38.2; left: across 0.2, around 4.2, mirror texture 12.5; right: at the window's border
```

### PASS · transitions · 8. whole screen: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,645.7,741.9,828.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t8_lyrics.jpg
```
