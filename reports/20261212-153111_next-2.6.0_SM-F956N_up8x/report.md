# Siren Next self test 2.6.0 · SM-F956N
2026-12-12 15:29:02 GMT+09:00, 126 s

**0 fail · 5 warn · 44 pass · 4 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.6.0 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-12 15:23:36 other (system) |  |
| INFO | device | speed | slow frames 4.2% of 29025, frame ms p50 17.5 / p95 36.0 / p99 52.0 (120 Hz) · start: first frame 0.50 s, home row 0.67 s, fresh row 0.75 s |  |
| INFO | device | lyrics page frames | lyrics page: 5506 frames, mean 25.3 ms (ui 2.1, render 6.0, gpu 9.8), late 7.7 %, late with a hidden web page 422 |  |
| INFO | player | layout now | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 22 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 176 frames · ok the player grew over 42 frames · ok the tabs stayed in place as the player opened beside the pages |  |
| PASS | player | round · split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · split · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · split · queue | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · split · song info | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · full · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · full · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| INFO | playback | state and output | this phone, up next 22 |  |
| WARN | playback | in-app player | page worst stand-still 1086 ms, stalls 3, other Siren players: Computer/8cfe, Computer/3e49 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 72 today (37 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 136 |
| PASS | spotify | player state (/me/player) | answered | 271 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 288 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 276 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/56, albums 5/255, artists 5/147, public playlist 50 | 1471 |
| WARN | spotify | canvas | answered, no clip | 284 |
| WARN | player | skip trace | 1 of 2 presses brought another song |  |
| INFO | player | lyric clock | lyricClock: reports/min=6.1 meanErr=365ms snaps=19 |  |
| PASS | spotify | home recent | seen 4 places (front spotify:album), app heard 2 songs, history asked 5 min ago, played since |  |
| SKIP | apple | web player, sign-in kept | Apple Music was never used on this phone |  |
| SKIP | apple | playback: last errors | Apple Music was never used on this phone |  |
| SKIP | apple | home: answer shapes (keys and counts) | Apple Music was never used on this phone |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, photo 197 KB (search jp 100 ms, songs 81 ms, page 1148 ms, photo 131 ms) | 1383 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1658650093, video on the page (motionDetailSquare, motionDetailTall), 29 variants, picked 1080x1080 avc1, one file .mp4, 23.0 s, 10769 KB; kept 0 | 4006 |
| WARN | lyrics | now playing: what was found | Apple Music (lrc.red): 42 lines synced, 0 translated (foreign lyrics without Korean lines) |  |
| PASS | lyrics | providers: the playing song | 5 providers, 77 candidates | 6752 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 1665 |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 2 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 28 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 619 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 82 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 5286 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 339 |
| PASS | transitions | 1. portrait | 749x872dp, kept |  |
| PASS | transitions | 1. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 872x749dp, kept |  |
| PASS | transitions | 2. landscape: split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. folded | 391x959dp, kept |  |
| PASS | transitions | 3. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 4. portrait | skipped |  |
| PASS | transitions | 5. landscape | 959x391dp, kept |  |
| PASS | transitions | 5. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 5. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. unfolded | 749x872dp, kept |  |
| PASS | transitions | 6. unfolded: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 6. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 749x433dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 749x872dp, kept |  |
| PASS | transitions | 8. whole screen: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.6.0 (code 84, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 873x750dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: SZA - SOS (SPOTIFY, 117 s, playing)
```

### INFO · device · crashes and freezes
```
12-12 15:23:36 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-12 15:23:36 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
```

### INFO · device · speed
```
slow frames 4.2% of 29025, frame ms p50 17.5 / p95 36.0 / p99 52.0 (120 Hz)
recorded over 318 s, 4 not measured
slow frames, avg ms: delay=9.4 anim=3.9 draw=4.0 sync=0.7 issue=9.8 swap=1.7 gpu=10.7 total=43.4
lyrics page: 5506 frames, mean 25.3 ms (ui 2.1, render 6.0, gpu 9.8), late 7.7 %, late with a hidden web page 422
lyrics beside: 557 frames, mean 16.7 ms (ui 3.2, render 4.8, gpu 5.9), late 3.9 %, late with a hidden web page 22
lyrics drawing: captions drawn 4876 (reading the clock 4667), line layers now 1, lines rasterized 300 (332.4 MB)
lyrics rasters: 0.94 lines / s, evicted before drawn 0; poured backgrounds blurred 32
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  Lyrics.measure: 3.2, 40.1, 428.1
  stage: 0.3, 8.2, 325.6
  plateau.face: 0.1, 2.3, 69.3
  Lyrics.drawRow: 0.1, 6.7, 45.5
  lyrics.page: 0.1, 18.3, 21.3
  Lyrics.drawVertices: 0.0, 3.6, 20.1
  canvas.ambient: 0.0, 2.0, 8.1
  stage.mirror: 0.0, 0.3, 3.7
  Lyrics.layerCache: 0.0, 0.1, 0.4
  Lyrics.prefetchTexture: 0.0, 0.2, 0.4
main-thread log off (Settings > Debug)

this start: first frame 0.50 s, home row 0.67 s, fresh row 0.75 s
last starts:
  12-12 13:20 first frame 0.33 s, home row 49.59 s, fresh row 49.61 s
  12-12 15:23 first frame 0.50 s, home row 0.67 s, fresh row 0.75 s
```

### INFO · device · lyrics page frames
```
lyrics page: 5506 frames, mean 25.3 ms (ui 2.1, render 6.0, gpu 9.8), late 7.7 %, late with a hidden web page 422
lyrics beside: 557 frames, mean 16.7 ms (ui 3.2, render 4.8, gpu 5.9), late 3.9 %, late with a hidden web page 22
lyrics drawing: captions drawn 4876 (reading the clock 4667), line layers now 1, lines rasterized 300 (332.4 MB)
lyrics rasters: 0.94 lines / s, evicted before drawn 0; poured backgrounds blurred 32
after lyrics seeks: none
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
mirrors kept on the phone: 22
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 176 frames
ok the player grew over 42 frames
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
Canvas: clip 1080x1920, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.0, around 0.0, mirror texture 0.0; bottom: across 4.2, around 4.4, mirror texture 41.5; left: across 0.1, around 0.2, mirror texture 26.2; right: at the window's border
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
Canvas: clip 1080x1920, shown 1.00
picture: shots/r3_cover.jpg
mirror seams: top: across 0.0, around 0.1, mirror texture 5.8; bottom: across 4.5, around 4.4, mirror texture 24.3; left: at the window's border; right: across 0.1, around 0.6, mirror texture 7.4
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
playing: true, position 1 s of 117 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 22 songs
in-app player (streaming scope): true
last fades (in-app player): out 117ms 8 steps, in 180ms 11 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -331s answer Computer/3e49 playing=true | -242s transfer to this phone play=true | -242s transfer answer ok | -232s answer Computer/8cfe playing=true | -94s transfer to Computer/3e49 play=true | -94s transfer answer ok | -93s answer Computer/3e49 playing=true | -91s transfer to this phone play=true | -91s transfer answer ok
media keys and session (last 10): -242s connected io.github.ihaival.siren.next | -242s connected io.github.ihaival.siren.next | -242s connected com.samsung.wearable.watch7plugin | -241s connected com.widgets.music | -240s session pause from io.github.ihaival.siren.next | -94s connected io.github.ihaival.siren.next
output picks (last 10): -91s to bluetooth: system route no route (1 listed) | -83s to speaker: system route sent | -81s to speaker: not moved, switcher
```

### WARN · playback · in-app player
```
page heartbeat: last 9s ago, worst stand-still 1086ms, stalls over 1000ms: 3
heartbeats: -120s max gap 1000ms [web: open.spotify] | -110s max gap 1002ms [web: open.spotify] | -100s max gap 1000ms [web: open.spotify] | -90s max gap 1000ms [web: open.spotify] | -80s max gap 252ms [web: open.spotify] | -70s max gap 252ms [web: open.spotify] | -60s max gap 252ms [web: open.spotify] | -50s max gap 253ms [web: open.spotify] | -39s max gap 619ms [web: google search, open.spotify] | -29s max gap 364ms [web: open.spotify] | -19s max gap 439ms [web: google search, open.spotify] | -9s max gap 334ms [web: open.spotify]
states (last 40): -240s paused 43.7s 1pCc [web: open.spotify] | -240s paused 43.7s 1pCc [web: open.spotify] | -91s playing 183.8s 1pCc [web: open.spotify] | -91s playing 183.8s 1pCc [web: open.spotify] | -90s playing 183.8s 1pCc [web: open.spotify] | -90s playing 183.8s 1pCc [web: open.spotify] | -90s playing 183.8s 1pCc [web: open.spotify] | -90s playing 183.8s 1pCc [web: open.spotify] | -90s playing 183.8s 1pCc [web: open.spotify] | -90s playing 183.9s 1pCc [web: open.spotify] | -88s playing 184.8s 1pCc [web: open.spotify] | -88s paused 184.8s 1pCc [web: open.spotify] | -88s paused 184.8s 1pCc [web: open.spotify] | -88s paused 184.8s 1pCc [web: open.spotify] | -86s playing 185.0s 1pCc [web: open.spotify] | -85s playing 185.0s 1pCc [web: open.spotify] | -62s playing 208.2s 1pCc [web: open.spotify] | -56s playing 213.9s 1pCc [web: open.spotify] | -56s playing 213.9s 1pCc [web: open.spotify] | -46s playing 0.0s 4XOb [web: open.spotify] | -46s playing 0.0s 4XOb [web: open.spotify] | -45s playing 0.0s 4XOb [web: open.spotify] | -45s playing 0.0s 4XOb [web: open.spotify] | -45s playing 0.0s 4XOb [web: open.spotify] | -45s playing 0.0s 4XOb [web: open.spotify] | -45s playing 0.0s 4XOb [web: open.spotify] | -45s playing 0.0s 4XOb [web: open.spotify] | -44s playing 1.0s 4XOb [web: open.spotify] | -44s playing 1.0s 4XOb [web: open.spotify] | -29s playing 0.0s 5xMw [web: open.spotify] | -29s playing 0.0s 5xMw [web: open.spotify] | -29s playing 0.0s 5xMw [web: open.spotify] | -29s playing 0.0s 5xMw [web: open.spotify] | -29s playing 0.0s 5xMw [web: open.spotify] | -28s playing 0.0s 5xMw [web: open.spotify] | -28s playing 0.0s 5xMw [web: open.spotify] | -28s playing 0.0s 5xMw [web: open.spotify] | -28s playing 0.0s 5xMw [web: open.spotify] | -27s playing 1.1s 5xMw [web: open.spotify] | -27s playing 1.1s 5xMw [web: open.spotify]
commands (last 40): -331s connect() by Handler.handleCallback:1095 [web: open.spotify] | -331s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -240s pause() by SpotifyPlayback.toggle:545 [web: open.spotify] | -86s resume() by SpotifyPlayback.toggle:545 [web: open.spotify] | -29s sirenFade(0, 110, 'out') by SpotifyPlayback.:711 [web: open.spotify] | -29s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify]
Spotify answers (last 20): -331s Computer/3e49 playing=true 238.9s -> merged | -308s Computer/3e49 playing=true 0.8s -> merged | -305s Computer/3e49 playing=true 1.2s -> merged | -232s Computer/8cfe playing=true 43.9s -> merged | -206s Computer/8cfe playing=true 69.4s -> merged | -152s Computer/8cfe playing=true 123.5s -> merged | -99s Computer/8cfe playing=true 176.8s -> merged | -93s Computer/3e49 playing=true 181.8s -> merged
hidden web pages now: google search, open.spotify
new web pages held for a song start: 2
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/8cfe, Computer/3e49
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
today: 72 requests, 37 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  12  GET /me/player
  12  GET /search
  7  GET /me/player/devices
  6  GET /me/albums
  6  GET /playlists/*
  6  PUT /me/player/play
  4  PUT /me/player
  3  GET /me/player/queue
  3  GET /me/top/artists
  3  GET /me/following
  3  GET /me/top/tracks
  1  GET /me/tracks
  1  GET /me
  1  GET /me/player/recently-played
  1  GET /me/playlists
  1  PUT /me/player/pause
  1  POST /me/player/next
  1  POST /me/player/previous
this run by kind:
  8  GET /me/player
  7  GET /me/player/devices
  3  PUT /me/player
  2  GET /playlists/*
  1  PUT /me/player/play
  1  POST /me/player/next
  1  POST /me/player/previous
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
record: 26 with a clip, 6 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 6, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 1 banded / 26 judged
  0kdqcbwei4MDWFEX5f33yG: top 16 / bottom 14 of 359 rows, 32 frames, edge wobble 1, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  3rWDp9tBPQR9z6U5YyRSK4: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3qoftcUZaUOncvIYjFSPdE: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  4XObDlhGp6sREJoZj2lFv2: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  0heeNYlwOGuUSe7TgUD27B: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  0A1JLUlkZkp2EFrosoNQi0: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  6WT1tWfxUQREmEwzc4TRMV: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  Kill Bill / SZA: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4D7BCuvgdJlYvlX5WlN54t: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0V3wPSX9ygBnCm8psDIegu: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  1YXot2MLAG9sttepCtBRM7: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  1xwAWUI6Dj0WGC3KiUPN0O: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  3Sgit2OAwwSJtktbEC61cE: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7KokYm8cMIXCsGVmUvKtqf: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  Nobody Gets Me / SZA: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1wtOxkiel43cVs0Yux5Q4h: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  3eX0NZfLtGzoLUxPNvRfqm: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  SOS / SZA: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1IFyAcFGKEoAcdFa8WwLk0: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5jQI2r1RdgtuT8S3iG8zFC: none (15 frames) [asked 202x360, got 202x359, read 15/15]
  Seek & Destroy / SZA: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3CIyK1V4JEJkg02E4EJnDl: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  1f1LjDKKjYlUnbQQLOhaG7: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  Snooze / SZA: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1r9xUipOqoNwggBpENDsvJ: none (31 frames) [asked 202x360, got 202x359, read 31/31]
canvas place: cover 50 %, main 0 %
stage changes:
  1IFyAcFGKEoAcdFa8WwLk0: plain (first song)
  4XObDlhGp6sREJoZj2lFv2: dissolve
  1pCcNaCodPssCc8Aq68gPS: dissolve
  4XObDlhGp6sREJoZj2lFv2: dissolve
  5xMw6qCcpd2gBXPGTegC4W: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  1IFyAcFGKEoAcdFa8WwLk0: no slide, came in as cover, first frame cover, clip's first picture 483 ms at 7 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  1pCcNaCodPssCc8Aq68gPS: no slide, came in as cover, first frame cover, clip's first picture 221 ms at 2 ms
  1pCcNaCodPssCc8Aq68gPS: no slide, came in as still, first frame still, clip's first picture 431 ms at 2 ms
  4XObDlhGp6sREJoZj2lFv2: slide, came in as still, first frame still, clip's first picture 356 ms at 22 ms
  5xMw6qCcpd2gBXPGTegC4W: slide, came in as cover, first frame cover, clip's first picture 311 ms at 18 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  5xMw6qCcpd2gBXPGTegC4W: no slide, came in as still, first frame still, clip's first picture 195 ms at 13 ms
probe: ok none ()
```

### WARN · player · skip trace
```
⏮ at once · asked 0 ms · state 1809 ms · screen - · art none · expected - · player next - · came spotify:1pCcNaCodPssCc8Aq68gPS (?)
⏭ at once · asked 0 ms · state 2034 ms · screen - · art whole · expected spotify:1pCcNaCodPssCc8Aq68gPS · player next - · came spotify:4XObDlhGp6sREJoZj2lFv2 (OTHER SONG)
```

### PASS · spotify · home recent
```
seen 4 places (front spotify:album), app heard 2 songs, history asked 5 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 2418 KB)
artist releases: none yet
last artist times: none since the app started
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: SZA — SOS (SPOTIFY)
  apple motion: album 1658650093, video on the page (motionDetailSquare, motionDetailTall), 29 variants, picked 1080x1080 avc1, one file .mp4, 23.0 s, 10769 KB
  motionDetailSquare: https://mvod.itunes.apple.com/itunes-assets/HLSMusic112/v4/17/dd/67/17dd6742-3912-6571-7b4a-0547d375f39f/P525453029_defa
  motionDetailTall: https://mvod.itunes.apple.com/itunes-assets/HLSMusic122/v4/43/cb/5a/43cb5ab0-b15e-c33f-5787-216453dbb6ab/P525436235_defa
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
store: 0 albums with a moving cover, 0 without; setting on; over Canvas (debug switch) on; song playing: no moving cover, Canvas said clip; last skip: album: no album with the same artist and name (0 results)
```

### WARN · lyrics · now playing: what was found
```
SZA - SOS
source: Apple Music (lrc.red), 42 lines, synced true, word timing true, translated lines 0, pronunciation false
credit lines: 0, first sung line at 13046 ms, made for a 117 s recording (song 117 s)
linked by hand: no
lyric video reading: asked: nothing usable found: search "SZA SOS 한글 자막": no lyric video
search "SZA SOS 가사 번역": no lyric video
search "SZA SOS 한글 자막": no lyric video
lyrics lookup times:
恋風邪にのせて: first 2.2 s, all 20.9 s (translation)
Kaiju no Hanauta: first 1.7 s, all 22.9 s (skipped past)
走れSAKAMOTO: first 1.1 s, all 18.6 s (translation)
Kaiju no Hanauta: first 0.0 s, all 3.3 s (translation)
Fukakoryoku: first 1.2 s, all 22.8 s (translation)
Bling-Bang-Bang-Born: first 1.7 s, all 17.2 s (translation) (skipped past)
Seek & Destroy: first 1.2 s, all 29.7 s (translation)
```

### PASS · lyrics · providers: the playing song
```
SZA - SOS
Apple Music (lrc.red): 20
NetEase: 10
LRCLIB: 20
Kugou: 20
Genius: 7
best: Apple Music (lrc.red) · SZA - SOS (118 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (704 ms)
lyrics-api.binimum.org 200, 1 results (960 ms)
```

### WARN · lyric video reading · recent readings
```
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
mirror seams: top: across 5.1, around 3.9, mirror texture 5.1; bottom: across 2.7, around 2.1, mirror texture 4.3; left: across 0.2, around 2.5, mirror texture 12.5; right: at the window's border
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
mirror seams: top: across 5.2, around 3.7, mirror texture 5.1; bottom: across 0.9, around 1.9, mirror texture 4.5; left: across 1.3, around 2.3, mirror texture 26.0; right: at the window's border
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
mirror seams: top: across 0.4, around 4.3, mirror texture 5.5; bottom: across 2.3, around 2.0, mirror texture 4.3; left: at the window's border; right: at the window's border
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 2.6, around 2.5, mirror texture 4.2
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
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,58.6,749.9,431.5
plateau: 384.9,593.7,741.9,776.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-407.6,1216.1,897.7
picture: shots/t6_cover.jpg
mirror seams: top: across 5.1, around 3.9, mirror texture 5.1; bottom: across 2.7, around 2.1, mirror texture 4.3; left: across 0.2, around 2.5, mirror texture 12.5; right: at the window's border
```

### PASS · transitions · 6. unfolded: split · lyrics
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
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,749.9,433.5
cover: 0.0,66.8,300.0,366.7
plateau: 332.0,159.5,717.9,355.5
strip: 332.0,363.5,717.9,417.5
clip box: 0.0,0.0,300.0,433.5 (melt 15.0, plateau 32.0 from its edge)
sheet: -374.9,-308.2,674.9,741.7
picture: shots/t7_cover.jpg
mirror seams: top: across 5.0, around 4.9, mirror texture 4.8; bottom: across 1.8, around 2.9, mirror texture 4.2; left: at the window's border; right: across 1.4, around 3.1, mirror texture 3.7
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,749.9,433.5
cover: 0.0,66.8,300.0,366.7
plateau: 16.0,363.5,358.9,417.2
strip: 390.9,363.5,733.9,417.5
clip box: 0.0,0.0,300.0,433.5 (melt 15.0, plateau -284.0 from its edge)
sheet: -374.9,-308.2,674.9,741.7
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
mirror seams: top: across 5.1, around 3.9, mirror texture 5.1; bottom: across 2.7, around 2.1, mirror texture 4.3; left: across 0.2, around 2.5, mirror texture 12.5; right: at the window's border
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
