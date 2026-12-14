# Siren Next self test 2.10.4 · SM-X826N
2026-12-14 23:19:31 GMT+09:00, 92 s

**1 fail · 2 warn · 42 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.10.4 · SM-X826N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-14 23:15:47 exited itself |  |
| INFO | device | speed | slow frames 0.3% of 33422, frame ms p50 10.5 / p95 16.5 / p99 21.5 (120 Hz) · start: first frame 0.33 s, home row 0.60 s, fresh row 0.66 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 61 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 180 frames · ok the player grew over 47 frames · ok the tabs stayed in place as the player opened beside the pages |  |
| PASS | player | round · split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · split · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · split · queue | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · split · song info | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · full · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · full · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| INFO | playback | state and output | this phone, up next 4 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| INFO | playback | in-app player | page worst stand-still 431 ms, stalls 0, other Siren players: Computer/1f1d, Computer/b732 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 122 today (19 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 171 |
| PASS | spotify | player state (/me/player) | answered | 180 |
| PASS | spotify | queue (/me/player/queue) | 10 songs | 304 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 194 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/61, albums 5/255, artists 5/147, public playlist 50 | 1394 |
| WARN | spotify | canvas | answered, no clip | 187 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=12.3 meanErr=169ms snaps=24 |  |
| PASS | spotify | home recent | seen 3 places (front spotify:album), app heard 5 songs, history asked 3 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 202 ms, songs 29 ms, page 991 ms, web motion 2544 ms, photo 110 ms) | 5187 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 1 | 2550 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 1669 |
| FAIL | youtube music | stream: video ci2lGX16f7Y (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 912 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 813 |
| SKIP | youtube music | what the playing song is | unknown (YouTube Music did not say) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video ci2lGX16f7Y: itag 141 AAC 258kbps 44.1kHz, 7279578 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 3052 |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | youtube music | start times: last songs | 13 events |  |
| WARN | lyrics | now playing: what was found | still looking |  |
| PASS | lyrics | providers: the playing song | 3 providers, 12 candidates | 6007 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 863 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 34 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 545 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 72 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 3032 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 374 |
| PASS | transitions | 1. portrait | 778x1244dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 1244x778dp, kept |  |
| PASS | transitions | 2. landscape: split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape: split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen | 618x778dp, kept |  |
| PASS | transitions | 3. split screen: player · cover | window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen: player · lyrics | window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 1244x778dp, kept |  |
| PASS | transitions | 4. whole screen: split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen: split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.10.4 (code 127, fast)
device: samsung SM-X826N (gts10p), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 1244x779dp, density 2.25, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica - (YTM, 227 s, playing)
```

### INFO · device · crashes and freezes
```
12-14 23:15:47 · exited itself · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-14 23:15:47 · closed by the user · importance 125 · [FORCE STOP] stop io.github.ihaival.siren.next due to from pid 10001 (com.android.settings)
12-14 23:13:29 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-14 23:13:29 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-14 19:37:01 · closed by the user · importance 125 · [REMOVE TASK] remove task
```

### INFO · device · speed
```
slow frames 0.3% of 33422, frame ms p50 10.5 / p95 16.5 / p99 21.5 (120 Hz)
recorded over 219 s, 0 not measured
slow frames, avg ms: delay=7.8 anim=1.8 draw=3.8 issue=8.0 swap=0.6 gpu=6.2 total=28.2
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 31 (20.0 MB)
lyrics rasters: 0.14 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.1, 4.7, 9.3
  plateau.face: 0.1, 1.7, 1.3
  stage.mirror: 0.0, 0.1, 0.1
  Lyrics.drawRow: 0.1, 0.7, 0.0
  canvas.ambient: 0.0, 0.0, 0.0
  Lyrics.drawVertices: 0.0, 0.3, 0.0
  Lyrics.layerCache: 0.0, 0.1, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.33 s, home row 0.60 s, fresh row 0.66 s
last starts:
  12-14 12:49 first frame 0.22 s, home row 65.08 s, fresh row 65.08 s
  12-14 15:59 first frame 0.43 s, home row 0.65 s, fresh row 0.74 s
  12-14 19:37 first frame 0.42 s, home row 0.68 s, fresh row 1.36 s
  12-14 23:13 first frame 0.42 s, home row 0.63 s, fresh row 0.73 s
  12-14 23:15 first frame 0.33 s, home row 0.60 s, fresh row 0.66 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 31 (20.0 MB)
lyrics rasters: 0.14 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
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
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 720x720
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 61
further ahead: 1 of 1 songs' mirrors on the phone, 0 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 180 frames
ok the player grew over 47 frames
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
mirror seams: top: across 0.7, around 2.3, mirror texture 26.3; bottom: across 2.5, around 8.3, mirror texture 86.3; left: across 0.4, around 0.4, mirror texture 29.6; right: at the window's border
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

### INFO · player · round · split · lyrics, controls gone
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
picture: shots/r2_lyrics_quiet.jpg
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
mirror seams: top: across 0.5, around 2.0, mirror texture 27.8; bottom: across 0.7, around 1.0, mirror texture 29.1; left: at the window's border; right: across 3.2, around 1.4, mirror texture 16.7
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
playing: true, position 23 s of 227 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 4 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -232s answer Computer/1f1d playing=false | -222s answer Computer/1f1d playing=true | -215s answer this phone playing=true | -208s answer Computer/b732 playing=true | -199s answer Computer/1f1d playing=true | -186s answer this phone playing=true | -181s answer Computer/b732 playing=true | -174s answer this phone playing=true | -171s answer this phone playing=false
media keys and session (last 10): -232s connected io.github.ihaival.siren.next | -232s connected io.github.ihaival.siren.next | -231s connected io.github.ihaival.siren.next | -231s connected com.widgets.music | -230s connected com.widgets.music | -217s connected io.github.ihaival.siren.next | -188s connected io.github.ihaival.siren.next | -177s connected io.github.ihaival.siren.next
output picks (last 10): none
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 2
  PHONE app 2.10.4
  FOLDABLE app 2.10.4
remote of another Siren: false
```

### INFO · playback · in-app player
```
page heartbeat: last 10s ago, worst stand-still 431ms, stalls over 1000ms: 0
heartbeats: -121s max gap 250ms [web: open.spotify] | -111s max gap 255ms [web: open.spotify] | -100s max gap 251ms [web: open.spotify] | -90s max gap 251ms [web: open.spotify] | -80s max gap 251ms [web: open.spotify] | -70s max gap 251ms [web: open.spotify] | -60s max gap 251ms [web: open.spotify] | -50s max gap 251ms [web: open.spotify] | -40s max gap 251ms [web: open.spotify] | -30s max gap 251ms [web: open.spotify] | -20s max gap 251ms [web: open.spotify] | -10s max gap 250ms [web: open.spotify]
states (last 40): -217s playing 0.0s 26H7 [web: open.spotify] | -217s playing 0.0s 26H7 [web: open.spotify] | -217s playing 0.0s 26H7 [web: open.spotify] | -217s playing 0.0s 26H7 [web: open.spotify] | -215s playing 0.0s 26H7 [web: open.spotify] | -215s playing 0.0s 26H7 [web: open.spotify] | -215s playing 0.0s 26H7 [web: open.spotify] | -215s playing 0.0s 26H7 [web: open.spotify] | -214s playing 1.2s 26H7 [web: open.spotify] | -214s playing 1.2s 26H7 [web: open.spotify] | -188s playing 0.0s 1pCc [web: open.spotify] | -188s playing 0.0s 1pCc [web: open.spotify] | -187s playing 0.0s 1pCc [web: open.spotify] | -187s playing 0.0s 1pCc [web: open.spotify] | -187s playing 0.0s 1pCc [web: open.spotify] | -187s playing 0.0s 1pCc [web: open.spotify] | -187s playing 0.0s 1pCc [web: open.spotify] | -187s playing 0.0s 1pCc [web: open.spotify] | -186s playing 1.2s 1pCc [web: open.spotify] | -185s playing 1.2s 1pCc [web: open.spotify] | -177s playing 0.0s 1pCc [web: open.spotify] | -177s playing 0.0s 1pCc [web: open.spotify] | -177s playing 0.0s 1pCc [web: open.spotify] | -177s playing 0.0s 1pCc [web: open.spotify] | -177s playing 0.0s 1pCc [web: open.spotify] | -177s playing 0.0s 1pCc [web: open.spotify] | -175s playing 1.1s 1pCc [web: open.spotify] | -175s playing 1.1s 1pCc [web: open.spotify] | -175s playing 145.8s 1pCc [web: open.spotify] | -175s playing 145.8s 1pCc [web: open.spotify] | -175s playing 145.8s 1pCc [web: open.spotify] | -175s playing 145.8s 1pCc [web: open.spotify] | -174s paused 146.4s 1pCc [web: open.spotify] | -174s paused 146.4s 1pCc [web: open.spotify] | -139s playing 146.4s 1pCc [web: open.spotify] | -139s playing 146.4s 1pCc [web: open.spotify] | -138s paused 147.4s 1pCc [web: open.spotify] | -138s paused 147.4s 1pCc [web: open.spotify]
commands (last 40): -231s activateElement() by Handler.handleCallback:1095 | -217s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -217s seek(5673) by SpotifyPlayback.seek:627 [web: open.spotify] | -210s pause() by SpotifyPlayback.toggle:590 [web: open.spotify] | -188s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -188s seek(2139) by SpotifyPlayback.seek:627 [web: open.spotify] | -177s sirenRestoreVol() by SpotifyPlayback.:775 [web: open.spotify] | -177s seek(137162) by SpotifyPlayback.seek:627 [web: open.spotify] | -175s seek(145840) by SpotifyPlayback.seek:627 [web: open.spotify] | -174s pause() by SpotifyPlayback.toggle:590 [web: open.spotify] | -140s resume() by SpotifyPlayback.toggle:590 [web: open.spotify] | -138s pause() by SpotifyPlayback.yieldToOther:193 [web: open.spotify]
Spotify answers (last 20): -232s Computer/1f1d playing=false 5.9s -> merged | -222s Computer/1f1d playing=true 1.4s -> merged | -220s Computer/1f1d playing=true 2.6s -> merged | -215s this phone playing=true 0.0s -> merged | -210s Computer/b732 playing=true 0.2s -> ignored (older than a command) | -208s Computer/b732 playing=true 1.0s -> merged | -199s Computer/1f1d playing=true 1.6s -> merged | -190s Computer/1f1d playing=true 0.8s -> merged | -188s Computer/1f1d playing=true 2.5s -> ignored (older than a command) | -186s this phone playing=true 0.8s -> merged | -181s Computer/b732 playing=true 0.2s -> merged | -174s this phone playing=true 146.3s -> merged | -171s this phone playing=false 146.4s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 0
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Computer/1f1d, Computer/b732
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
today: 122 requests, 19 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  57  GET /me/player
  20  PUT /me/player/play
  8  PUT /me/player/seek
  7  GET /playlists/*
  6  PUT /me/player
  5  GET /me/player/devices
  4  GET /me/player/queue
  3  GET /me/top/tracks
  3  PUT /me/player/pause
  2  GET /me/player/recently-played
  2  GET /me/following
  2  GET /me/albums
  1  GET /me/tracks
  1  GET /me
  1  GET /me/top/artists
this run by kind:
  13  GET /me/player
  3  PUT /me/player/play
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
setting: wifi, page usable: true, web signed in: true
record: 114 with a clip, 425 none
last question: none yet
last skipped: no Spotify song for this YouTube Music song
clip player: opens 1, errors 0, reopened 0, surface back 0
canvas bands: 2 banded / 114 judged
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  3dPtXHP0oXQ4HCWHsOA9js: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  6vboTivSzfQsMLFnZgR12k: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  7wunFA5oRHpZXKxltpgWJW: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  3Hl1UWHrqipBVTEFls9WsO: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1iNhNmEwrd2TP4XrV7pQBI: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7lvZfms8Bh8QnThBmFTD7a: none: one side only (top 0 / bottom 99 of 359 rows, 27 frames, wobble 16) [asked 202x360, got 202x359, read 27/27]
  7nF9c1EmRF3BNAtKDCwUAK: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  57AUWIPup8XFlQbj4ogLpp: none (32 frames) [asked 165x360, got 165x359, read 32/32]
  0RILico3Gbl5jxSNg3zLrJ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1IFyAcFGKEoAcdFa8WwLk0: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5yp4xemEsXX937vgrewsrx: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  3l8rIBKJUDQFqQfKvcpQ1w: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  0vHCmjN8pepvdu41r69gcB: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  44ZztYx4aODAFAC9bn9skL: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  3hldPPRljqXNjGyYDHFaPs: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  5jjXaYQqhTk1KorxvWMBXm: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  5EWPGh7jbTNO2wakv8LjUI: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  2Ozw7k5CLtM5W9SomrOyjw: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5Yj4AP0JGQWierBFKdKVyS: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  03By6gD02qhtvIQiK8KidK: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5ZqO8UI3rELw35xCb8oF7c: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  6qB3lZIfnDC8TE2245NDtO: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0JNZGIavoUrdup1NsgJOQs: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  4qmGedFQ2GJDVvIRN2p3qo: none: one side only (top 115 / bottom 0 of 359 rows, 32 frames, wobble 50) [asked 202x360, got 202x359, read 32/32]
  0ygrXuaDMiDkmQ79QQsRBd: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  16pAi17I31YI5blYUcM0lz: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  01oPwjIUEAtNdDPI1H09eh: none: one side only (top 0 / bottom 94 of 359 rows, 32 frames, wobble 0) [asked 202x360, got 202x359, read 32/32]
  5SxRfrzO9CpMSJLaX0AVtY: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  6BOgN046AFobs2sZV7YlRy: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  7BxQJTzBjhfpx8PVT1qASg: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  1CC9gpmBhKRr9SzYEfStct: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0KmWLURMOpAqYwetgdScXk: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0PEogXgSTxYjiL9oltS2Oc: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  1RIqfWBH9FHwuDgNcqb8vQ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  74oAk5kk9HxpnxYNViPUQw: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  2vZ5wePogwvshQLenCsl3w: none: one side only (top 115 / bottom 0 of 359 rows, 32 frames, wobble 50) [asked 202x360, got 202x359, read 32/32]
  09ezgACZuwWZt6CtQSSLRG: none (28 frames) [asked 202x360, got 202x359, read 28/28]
canvas place: cover 50 %, main 0 %
stage changes:
  16gZm9oeLtI: plain (first song)
  26H7pT0IHTko0AA3A35S73: plain (player shut)
  1pCcNaCodPssCc8Aq68gPS: dissolve
  LEr8Z1tCSmk: dissolve
  RhN3PZCgjiY: dissolve
  lpa-OXAukNg: dissolve
  ci2lGX16f7Y: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  1pCcNaCodPssCc8Aq68gPS: slide, came in as still, first frame still, clip's first picture 247 ms at 22 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · spotify · home recent
```
seen 3 places (front spotify:album), app heard 5 songs, history asked 3 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 50930 KB (others 405 KB)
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
web player token: token read, ends in 82573 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 1 albums with a moving cover, 5 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album: written down as none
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
ANDROID_VR 1.65.10 first range: 65536 bytes in 83 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 57 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 136 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 44 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 46 ms; past 1 MB: OK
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
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2529만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Coda' / '아티스트 • 구독자 7.08만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 459회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 3.9만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'JoJo's Bizarre Adventure' / '재생목록 • YouTube Music • 79곡' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'JOJO'S BIZARRE ADVENTURE -Th' / '앨범 • Coda • 2015년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Choomcherd Virapat' / '프로필 • @choomcherdvirapat2878' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: none yet
```

### PASS · youtube music · start times: last songs
```
-249s warm-up: visitor id yes 245 ms, InnerTubeX built 0 ms
-246s video 16gZm9oeLtI: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 3105 ms [visitor id 206 ms, InnerTubeX answered 2822 ms, range past 1 MB came 76 ms]
-153s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 1910 ms [visitor id 0 ms, InnerTubeX answered 1785 ms, range past 1 MB came 124 ms]
-153s video LEr8Z1tCSmk: player had the address after 1913 ms, ready to play 55 ms later
-131s video LEr8Z1tCSmk: player had the address after 0 ms, ready to play 57 ms later
-107s video RhN3PZCgjiY: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 1767 ms [visitor id 0 ms, InnerTubeX answered 1664 ms, range past 1 MB came 102 ms]
-106s video RhN3PZCgjiY: player had the address after 1768 ms, ready to play 38 ms later
-102s video lpa-OXAukNg: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 2005 ms [visitor id 0 ms, InnerTubeX answered 1895 ms, range past 1 MB came 109 ms]
-102s video lpa-OXAukNg: player had the address after 2006 ms, ready to play 51 ms later
-35s video ci2lGX16f7Y: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 141) after 2044 ms [visitor id 0 ms, InnerTubeX answered 1965 ms, range past 1 MB came 79 ms]
-35s video ci2lGX16f7Y: player had the address after 2043 ms, ready to play 56 ms later
-0s video z3GuB-0MRQE: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 140) after 1989 ms [visitor id 0 ms, InnerTubeX answered 1891 ms, range past 1 MB came 98 ms]
-0s video z3GuB-0MRQE: player had the address after 1990 ms, ready to play 34 ms later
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
lrc.red 200, 46 lines, word sync true (283 ms)
lyrics-api.binimum.org 200, 1 results (580 ms)
```

### INFO · lyric video reading · recent readings
```
12-14 23:18 · auto · Vaundy - 怪獣の花唄 - replica - - Kaiju no Hanauta - replica - · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 23:13 · auto · Vaundy - まぶた · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 19:48 · auto · King Gnu - 三文小説 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 19:42 · auto · Kenshi Yonezu - 毎日 - Every Day · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-14 19:37 · auto · Mori Calliope - MERA MERA · waits for charging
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
mirror seams: top: across 5.2, around 1.7, mirror texture 11.8; bottom: across 0.4, around 1.1, mirror texture 37.9; left: at the window's border; right: at the window's border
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

### PASS · transitions · 2. landscape: split · cover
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
picture: shots/t2_cover.jpg
mirror seams: top: across 0.4, around 3.2, mirror texture 12.2; bottom: across 1.8, around 2.1, mirror texture 79.1; left: across 0.4, around 7.2, mirror texture 29.6; right: at the window's border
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
mirror seams: top: across 0.4, around 3.2, mirror texture 12.1; bottom: under the plateau; left: across 11.0, around 7.6, mirror texture 52.5; right: across 2.8, around 3.6, mirror texture 27.2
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

### PASS · transitions · 4. whole screen: split · cover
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
picture: shots/t4_cover.jpg
mirror seams: top: across 0.4, around 3.2, mirror texture 12.2; bottom: across 1.8, around 2.1, mirror texture 79.1; left: across 0.4, around 7.2, mirror texture 29.6; right: at the window's border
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
