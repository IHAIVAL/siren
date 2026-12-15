# Siren Next self test 2.11.0 · SM-X826N
2026-12-15 09:05:53 GMT+09:00, 88 s

**1 fail · 6 warn · 38 pass · 2 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.11.0 · SM-X826N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-15 08:59:00 exited itself |  |
| INFO | device | speed | slow frames 0.2% of 52301, frame ms p50 10.5 / p95 16.5 / p99 24.5 (120 Hz) · start: first frame 0.16 s, home row 63.61 s, fresh row 63.61 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 13 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 138 frames · ok the player grew over 46 frames · ok the tabs stayed in place as the player opened beside the pages |  |
| PASS | player | round · split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · split · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · split · queue | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · split · song info | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · full · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · full · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| INFO | playback | state and output | this phone, up next 5 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| WARN | playback | in-app player | page worst stand-still 1005 ms, stalls 1, other Siren players: Computer/ad14, Computer/e9ef (playing) |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 33 today (10 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 23 / developer API 1, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 153 |
| PASS | spotify | player state (/me/player) | answered | 310 |
| PASS | spotify | queue (/me/player/queue) | 10 songs | 208 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 319 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/61, albums 5/255, artists 5/147, public playlist 50 | 1239 |
| WARN | spotify | canvas | answered, no clip | 181 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=9.1 meanErr=439ms snaps=26 |  |
| PASS | spotify | home recent | seen 1 places (front spotify:album), app heard 0 songs, history asked 6 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 89 ms, songs 48 ms, page 958 ms, web motion 272 ms, photo 137 ms) | 2582 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 1 | 3455 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 1359 |
| FAIL | youtube music | stream: video lpa-OXAukNg (playing) | the bytes were refused | 772 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 967 |
| SKIP | youtube music | what the playing song is | unknown (YouTube Music did not say) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video lpa-OXAukNg: itag 251 Opus 145kbps 48kHz, 3685412 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top SONG, songs 32, videos 0, artists 4, albums 3, playlists 4; plain: 1 card, shelves [], | 2644 |
| PASS | youtube music | fallback mode: last stand-ins | 6 events |  |
| PASS | youtube music | start times: last songs | 9 events |  |
| WARN | lyrics | now playing: what was found | no lyrics for this song |  |
| PASS | lyrics | providers: the playing song | 1 providers, 8 candidates | 1443 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 491 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 2 found) |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 819 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 575 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 86 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2383 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet |  |
| PASS | transitions | 1. portrait | 778x1244dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 1244x778dp, kept |  |
| WARN | transitions | 2. landscape: split · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 2. landscape: split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen | 618x778dp, kept |  |
| PASS | transitions | 3. split screen: player · cover | window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen: player · lyrics | window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 1244x778dp, kept |  |
| WARN | transitions | 4. whole screen: split · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 4. whole screen: split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.11.0 (code 132, fast)
device: samsung SM-X826N (gts10p), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 1244x779dp, density 2.25, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Kanade Ch. 音乃瀬奏 ‐ ReGLOSS - 「怪獣の花唄」 - 音乃瀬奏（cover） (YTM, 228 s, paused)
```

### INFO · device · crashes and freezes
```
12-15 08:59:00 · exited itself · importance 400 · stop io.github.ihaival.siren.next due to SPEG
```

### INFO · device · speed
```
slow frames 0.2% of 52301, frame ms p50 10.5 / p95 16.5 / p99 24.5 (120 Hz)
recorded over 411 s, 7 not measured
slow frames, avg ms: delay=13.9 anim=6.0 layout=0.9 draw=5.5 issue=8.0 swap=0.8 gpu=3.8 total=39.2
lyrics beside: 40029 frames, mean 10.8 ms (ui 1.7, render 4.2, gpu 3.7), late 0.0 %
lyrics drawing: captions drawn 7108 (reading the clock 6877), line layers now 0, lines rasterized 271 (284.4 MB)
lyrics rasters: 0.66 lines / s, evicted before drawn 1; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.1, 4.1, 2.5
  plateau.face: 0.1, 4.4, 0.3
  stage.mirror: 0.0, 0.3, 0.2
  lyrics.page: 0.0, 0.1, 0.0
  Lyrics.drawRow: 0.1, 3.0, 0.0
  Lyrics.measure: 1.4, 14.8, 0.0
  canvas.ambient: 0.0, 0.1, 0.0
  Lyrics.drawVertices: 0.0, 2.9, 0.0
  Lyrics.layerCache: 0.0, 0.0, 0.0
  Lyrics.rasterLineCacheHit: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.16 s, home row 63.61 s, fresh row 63.61 s
last starts:
  12-15 09:00 first frame 0.16 s, home row 63.61 s, fresh row 63.61 s
```

### INFO · device · lyrics page frames
```
lyrics beside: 40029 frames, mean 10.8 ms (ui 1.7, render 4.2, gpu 3.7), late 0.0 %
lyrics drawing: captions drawn 7108 (reading the clock 6877), line layers now 0, lines rasterized 271 (284.4 MB)
lyrics rasters: 0.66 lines / s, evicted before drawn 1; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,67.6,831.0,481.0
plateau: 433.5,528.7,815.0,758.7
strip: 847.0,692.7,1228.4,758.7
clip box: 417.5,0.0,831.0,778.7 (melt 12.0, plateau -397.5 from its edge)
sheet: -99.4,-449.3,1347.8,997.9
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 720x720
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 13
further ahead: 2 of 2 songs' mirrors on the phone, 6 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 138 frames
ok the player grew over 46 frames
info largest move of the pane in one frame 804dp
ok the tabs stayed in place as the player opened beside the pages
info music bar 653–1213dp → none
```

### PASS · player · round · split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,34.2,1244.4,447.7
plateau: 839.0,495.7,1236.4,678.7
strip: 839.0,690.7,1236.4,762.7
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-482.6,1761.3,964.6
picture: shots/r2_cover.jpg
mirror seams: top: across 0.3, around 1.6, mirror texture 11.0; bottom: across 1.3, around 1.9, mirror texture 6.9; left: across 0.4, around 2.7, mirror texture 29.6; right: at the window's border
```

### PASS · player · round · split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,67.6,831.0,481.0
plateau: 433.5,528.7,815.0,758.7
strip: 847.0,692.7,1228.4,758.7
clip box: 417.5,0.0,831.0,778.7 (melt 12.0, plateau -397.5 from its edge)
sheet: -99.4,-449.3,1347.8,997.9
picture: shots/r2_lyrics.jpg
```

### PASS · player · round · split · queue
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,34.2,1244.4,447.7
plateau: 839.0,38.2,1236.4,182.2
strip: 839.0,190.2,1236.4,262.2
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-482.6,1761.3,964.6
picture: shots/r2_queue.jpg
```

### PASS · player · round · split · song info
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,34.2,1244.4,447.7
plateau: 839.0,38.2,1236.4,182.2
strip: 839.0,190.2,1236.4,262.2
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-482.6,1761.3,964.6
picture: shots/r2_song_info.jpg
```

### PASS · player · round · full · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,827.0,778.7
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,149.6,497.8,647.3
plateau: 576.0,303.5,1166.2,533.5
strip: 576.0,545.5,1166.2,601.5
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-472.7,1120.0,1269.6
picture: shots/r3_cover.jpg
mirror seams: top: across 0.3, around 1.3, mirror texture 11.5; bottom: across 0.9, around 1.6, mirror texture 6.9; left: at the window's border; right: across 7.4, around 3.7, mirror texture 32.0
```

### PASS · player · round · full · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,827.0,778.7
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,34.2,497.8,532.0
plateau: 8.0,560.0,489.8,690.7 compact=1.0
strip: 8.0,702.7,489.8,758.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -622.2,-588.0,1120.0,1154.2
picture: shots/r3_lyrics.jpg
```

### INFO · playback · state and output
```
playing: false, position 9 s of 228 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 5 songs
in-app player (streaming scope): true
last fades (in-app player): out 117ms 8 steps, in 181ms 12 steps, cut 16ms 1 steps, cut 67ms 4 steps, out 115ms 8 steps, in 196ms 13 steps, out 115ms 8 steps, in 187ms 12 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -406s answer Computer/e9ef playing=false | -261s answer Computer/e9ef playing=true | -243s answer this phone playing=true | -237s answer Computer/ad14 playing=true | -228s answer Computer/e9ef playing=true | -219s answer this phone playing=true | -218s answer Computer/e9ef playing=true | -198s answer this phone playing=true
media keys and session (last 10): -245s connected io.github.ihaival.siren.next | -245s connected io.github.ihaival.siren.next | -245s connected com.widgets.music | -225s connected io.github.ihaival.siren.next | -200s connected io.github.ihaival.siren.next
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 2
  PHONE app 2.11.0
  FOLDABLE app 2.11.0
remote of another Siren: false
```

### WARN · playback · in-app player
```
page heartbeat: last 1s ago, worst stand-still 1005ms, stalls over 1000ms: 1
heartbeats: -113s max gap 251ms [web: open.spotify] | -103s max gap 253ms [web: open.spotify] | -93s max gap 251ms [web: open.spotify] | -82s max gap 252ms [web: open.spotify] | -72s max gap 252ms [web: open.spotify] | -62s max gap 251ms [web: open.spotify] | -52s max gap 251ms [web: open.spotify] | -42s max gap 251ms [web: open.spotify] | -31s max gap 251ms [web: open.spotify] | -21s max gap 254ms [web: open.spotify] | -11s max gap 251ms [web: open.spotify] | -1s max gap 259ms [web: open.spotify]
states (last 40): -222s playing 0.0s 5hKE [web: open.spotify] | -222s playing 0.0s 5hKE [web: open.spotify] | -222s playing 0.0s 5hKE [web: open.spotify] | -221s playing 1.1s 5hKE [web: open.spotify] | -221s playing 1.1s 5hKE [web: open.spotify] | -219s paused 2.9s 5hKE [web: open.spotify] | -219s paused 2.9s 5hKE [web: google search, open.spotify] | -200s playing 11.4s 4PPK [web: open.spotify] | -200s playing 11.4s 4PPK [web: open.spotify] | -200s playing 11.4s 4PPK [web: open.spotify] | -200s playing 11.4s 4PPK [web: open.spotify] | -200s playing 11.4s 4PPK [web: open.spotify] | -199s playing 11.4s 4PPK [web: open.spotify] | -199s playing 11.4s 4PPK [web: open.spotify] | -199s playing 11.4s 4PPK [web: open.spotify] | -199s playing 11.4s 4PPK [web: open.spotify] | -198s playing 12.6s 4PPK [web: open.spotify] | -198s playing 12.6s 4PPK [web: open.spotify] | -189s playing 0.8s 1pCc [web: open.spotify] | -189s playing 0.8s 1pCc [web: open.spotify] | -189s playing 0.8s 1pCc [web: open.spotify] | -189s playing 0.8s 1pCc [web: open.spotify] | -189s playing 0.1s 1pCc [web: open.spotify] | -189s playing 0.1s 1pCc [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -174s playing 0.1s 26H7 [web: open.spotify] | -173s playing 0.1s 26H7 [web: open.spotify] | -172s playing 1.3s 26H7 [web: open.spotify] | -172s playing 1.3s 26H7 [web: open.spotify] | -163s paused 10.8s 26H7 [web: open.spotify] | -163s paused 10.8s 26H7 [web: open.spotify]
commands (last 40): -405s connect() by Handler.handleCallback:1095 [web: google search, open.spotify] | -404s activateElement() by Handler.handleCallback:1095 [web: google search, open.spotify] | -245s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -237s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -225s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -223s sirenFade(0, 110, 'out') by SpotifyPlayback.skip:646 [web: open.spotify] | -223s nextTrack() by SpotifyPlayback.:646 [web: open.spotify] | -222s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -219s pause() by SpotifyPlayback.pauseOwn:223 [web: open.spotify] | -200s sirenRestoreVol() by SpotifyPlayback.:817 [web: open.spotify] | -189s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: open.spotify] | -189s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: open.spotify] | -189s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: open.spotify] | -189s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -180s pause() by SpotifyPlayback.yieldToOther:207 [web: open.spotify] | -175s sirenFade(0, 110, 'out') by SpotifyPlayback.:817 [web: open.spotify] | -174s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -163s pause() by SpotifyPlayback.yieldToOther:207 [web: open.spotify]
Spotify answers (last 20): -406s Computer/e9ef playing=false 34.7s -> merged | -334s Computer/e9ef playing=false 34.7s -> merged | -330s Computer/e9ef playing=false 34.7s -> merged | -261s Computer/e9ef playing=true 36.3s -> merged | -251s Computer/e9ef playing=true 46.2s -> merged | -243s this phone playing=true 51.5s -> merged | -237s Computer/ad14 playing=true 56.6s -> merged | -236s Computer/ad14 playing=true 56.9s -> merged | -228s Computer/e9ef playing=true 64.9s -> merged | -223s this phone playing=true 68.7s -> ignored (older than a command) | -219s this phone playing=true 2.6s -> merged | -218s Computer/e9ef playing=true 3.6s -> merged | -211s Computer/e9ef playing=true 1.1s -> merged | -198s this phone playing=true 12.6s -> merged | -186s this phone playing=true 3.1s -> merged | -171s this phone playing=true 2.7s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 5
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/ad14, Computer/e9ef (playing)
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 46 (failed 0)
web sign-in (last 30): -401s opened | -401s page accounts.spotify.com | -387s page open.spotify.com | -387s signed in
```

### INFO · spotify · requests (today and this run)
```
today: 33 requests, 10 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  16  GET /me/player
  6  PUT /me/player/play
  3  GET /me/top/tracks
  1  GET /me/tracks
  1  GET /me
  1  GET /me/player/recently-played
  1  GET /me/albums
  1  GET /playlists/*
  1  GET /me/top/artists
  1  GET /me/following
  1  GET /me/player/devices
this run by kind:
  16  GET /me/player
  6  PUT /me/player/play
  3  GET /me/top/tracks
  1  GET /me/albums
  1  GET /me/player/devices
  1  GET /me/player/recently-played
  1  GET /me
  1  GET /me/top/artists
  1  GET /me/following
  1  GET /playlists/*
  1  GET /me/tracks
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
record: 4 with a clip, 5 none
last question: ok none ()
last skipped: no Spotify song for this YouTube Music song
clip player: opens 4, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 4 judged
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5SjNA4XCvnggm47yCdNGYe: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  4PPK3VK5iDF7Vqmey65li2: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  2Morv8EWzWFsfbqG8vdUfy: none (21 frames) [asked 202x360, got 202x359, read 21/21]
canvas place: cover 50 %, main 0 %
stage changes:
  5hKE4hbAVMP38XWjRlXZPO: dissolve
  4PPK3VK5iDF7Vqmey65li2: dissolve
  1pCcNaCodPssCc8Aq68gPS: dissolve
  lYLa6zyjhSI: dissolve
  26H7pT0IHTko0AA3A35S73: dissolve
  lYLa6zyjhSI: dissolve
  LEr8Z1tCSmk: dissolve
  RhN3PZCgjiY: dissolve
  LEr8Z1tCSmk: dissolve
  lpa-OXAukNg: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  1741841621: no slide, came in as cover, first frame cover, clip's first picture 373 ms at 1 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  1741841621: slide, came in as cover, first frame cover, clip's first picture 109 ms at 18 ms
  4PPK3VK5iDF7Vqmey65li2: no slide, came in as old clip held, first frame old clip held, clip's first picture 155 ms at 1 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  1pCcNaCodPssCc8Aq68gPS: no slide, came in as cover, first frame cover, clip's first picture 89 ms at 2 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · spotify · home recent
```
seen 1 places (front spotify:album), app heard 0 songs, history asked 6 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Vaundy: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none)
my artists kept: 0 / 0, 0 KB (others 627 KB)
artist releases: none yet
last artist times: playing song, Vaundy (early): search us 587 ms, songs 39 ms, page 821 ms, web motion 210 ms, colours drawn at 1622 ms, photo drawn at 1754 ms, logo drawn at 1754 ms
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
store: 1 albums with a moving cover, 2 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album 1714599649: kr web: no editorialVideo; kr page: none on the page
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
ANDROID_VR 1.65.10 first range: HTTP 302
IOS 20.10.4 first range: HTTP 302
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 61 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 48 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 31 ms; past 1 MB: OK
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
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (Bounce Remix)' / 'jason miller • Accel+ • 4:15' row watch, title watch, item id yes, play none, type ATV -> SONG
  'The traitor Requiem (CPT Cov' / 'Coda Piano Trio • Coda Piano Trio • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda Piano Trio • ebony & ivory • 4:' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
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
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 459회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'SiIvagunner - Rips Featuring' / '재생목록 • Piksita • 조회수 1만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  '포포' / '프로필 • @포포-u7q' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top SONG, songs 32, videos 0, artists 4, albums 3, playlists 4; plain: 1 card, shelves [], 25 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-204s album pages for '怪獣の花唄': 3 albums answered, opened '怪獣の花唄' 1 rows, 1 to play ['怪獣の花唄' by 'Vaundy' 0s] | 'strobo' 11 rows, 11 to play ['Audio 001' by 'Vaundy' 0s; '灯火' by 'Vaundy' 0s; '東京フラッシュ' by 'Vaundy' 0s] | '怪獣の花唄(ガイド無しカラオケ)[原曲歌手:Vaundy]' 11 rows, 11 to play ['怪獣の花唄(原曲歌手:Vaundy)[ガイド無しカラオケ' by '歌っちゃ王' 0s; '怪獣の花唄+1Key(原曲歌手:Vaundy)[ガイド無' by '歌っちゃ王' 0s; '怪獣の花唄+2Key(原曲歌手:Vaundy)[ガイド無' by '歌っちゃ王' 0s]
-204s want '怪獣の花唄' / 'Vaundy' 248s: took ATV '怪獣の花唄' by 'Vaundy' 0s on '怪獣の花唄' (from its album's page)
-195s list: #0 stuck at its start 8 s while playing: Spotify can't play it here
-195s list #0 of 1 stands in (dir 1, Spotify went on, found out now)
-193s want 'Kaiju no Hanauta' / 'Vaundy' 224s on 'strobo': took OMV '怪獣の花唄 - Kaiju no Hanauta' by 'Vaundy' 227s
-177s list #0 of 1 stands in (dir 0, found out now)
```

### PASS · youtube music · start times: last songs
```
-187s video lYLa6zyjhSI: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 5981 ms [visitor id 218 ms, InnerTubeX answered 5675 ms, range past 1 MB came 86 ms]
-177s video lYLa6zyjhSI: player had the address after 0 ms, ready to play 148 ms later
-170s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 1671 ms [visitor id 0 ms, InnerTubeX answered 1567 ms, range past 1 MB came 103 ms]
-170s video LEr8Z1tCSmk: player had the address after 1670 ms, ready to play 61 ms later
-166s video RhN3PZCgjiY: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 1642 ms [visitor id 0 ms, InnerTubeX answered 1525 ms, range past 1 MB came 117 ms]
-166s video RhN3PZCgjiY: player had the address after 1644 ms, ready to play 58 ms later
-83s video LEr8Z1tCSmk: player had the address after 0 ms, ready to play 112 ms later
-52s video lpa-OXAukNg: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 1661 ms [visitor id 0 ms, InnerTubeX answered 1588 ms, range past 1 MB came 72 ms]
-52s video lpa-OXAukNg: player had the address after 1659 ms, ready to play 56 ms later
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
lrc.red 200, 46 lines, word sync true (67 ms)
lyrics-api.binimum.org 200, 1 results (423 ms)
```

### INFO · lyric video reading · recent readings
```
12-15 09:05 · auto · 바운디 - 怪獣の花唄 - Kaiju no Hanauta · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-15 09:02 · auto · Imagine Dragons - Fire in These Hills · waits for charging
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

### PASS · transitions · 1. portrait: player · cover
```
window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pane: 0.0,0.0,778.7,1244.4
cover: 0.0,45.8,778.7,824.4
plateau: 8.0,944.4,770.7,1144.4
strip: 8.0,1156.4,770.7,1228.4
sheet: -973.3,-927.6,1752.0,1797.8
picture: shots/t1_cover.jpg
mirror seams: top: across 2.0, around 0.8, mirror texture 12.1; bottom: across 0.4, around 1.0, mirror texture 6.9; left: at the window's border; right: at the window's border
```

### PASS · transitions · 1. portrait: player · lyrics
```
window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pane: 0.0,0.0,778.7,1244.4
cover: 28.0,46.2,92.0,110.2
plateau: 8.0,996.4,770.7,1196.4
strip: 8.0,1208.4,770.7,1280.4 content=0.0
sheet: -52.0,-33.8,172.0,190.2
picture: shots/t1_lyrics.jpg
```

### WARN · transitions · 2. landscape: split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,191.7,831.0,605.2
plateau: 847.0,298.5,1228.4,528.5
strip: 847.0,540.5,1228.4,606.5
clip box: 417.5,0.0,831.0,778.7 (melt 12.0, plateau 16.0 from its edge)
sheet: -99.4,-325.1,1347.8,1122.0
picture: shots/t2_cover.jpg
mirror seams: top: across 1.3, around 1.5, mirror texture 11.3; bottom: across 0.7, around 2.0, mirror texture 7.0; left: across 213.0, around 2.5, mirror texture 29.6 → hard line; right: across 5.2, around 4.8, mirror texture 29.8
```

### PASS · transitions · 2. landscape: split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,67.6,831.0,481.0
plateau: 433.5,528.7,815.0,758.7
strip: 847.0,692.7,1228.4,758.7
clip box: 417.5,0.0,831.0,778.7 (melt 12.0, plateau -397.5 from its edge)
sheet: -99.4,-449.3,1347.8,997.9
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. split screen: player · cover
```
window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pane: 0.0,0.0,618.2,778.7
cover: 86.9,34.2,531.3,478.7
plateau: 86.9,478.7,531.3,678.7
strip: 86.9,690.7,531.3,762.7
sheet: -468.7,-521.3,1086.9,1034.2
picture: shots/t3_cover.jpg
mirror seams: top: across 0.4, around 1.5, mirror texture 11.1; bottom: under the plateau; left: across 3.2, around 2.5, mirror texture 24.0; right: across 3.2, around 4.1, mirror texture 33.0
```

### PASS · transitions · 3. split screen: player · lyrics
```
window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pane: 0.0,0.0,618.2,778.7
cover: 28.0,46.2,92.0,110.2
plateau: 86.9,530.7,531.3,730.7
strip: 86.9,742.7,531.3,814.7 content=0.0
sheet: -52.0,-33.8,172.0,190.2
picture: shots/t3_lyrics.jpg
```

### WARN · transitions · 4. whole screen: split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,191.7,831.0,605.2
plateau: 847.0,298.5,1228.4,528.5
strip: 847.0,540.5,1228.4,606.5
clip box: 417.5,0.0,831.0,778.7 (melt 12.0, plateau 16.0 from its edge)
sheet: -99.4,-325.1,1347.8,1122.0
picture: shots/t4_cover.jpg
mirror seams: top: across 1.3, around 1.5, mirror texture 11.3; bottom: across 0.7, around 2.0, mirror texture 7.0; left: across 213.0, around 2.5, mirror texture 29.6 → hard line; right: across 5.2, around 4.8, mirror texture 29.8
```

### PASS · transitions · 4. whole screen: split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,67.6,831.0,481.0
plateau: 433.5,528.7,815.0,758.7
strip: 847.0,692.7,1228.4,758.7
clip box: 417.5,0.0,831.0,778.7 (melt 12.0, plateau -397.5 from its edge)
sheet: -99.4,-449.3,1347.8,997.9
picture: shots/t4_lyrics.jpg
```
