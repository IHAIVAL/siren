# Siren Next self test 3.21.0 · SM-F956N
2026-12-27 09:50:31 GMT+09:00, 137 s

**0 fail · 3 warn · 64 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 3.21.0 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 1 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-27 09:29:36 other (system) |  |
| INFO | device | speed | slow frames 3.6% of 7737, frame ms p50 13.5 / p95 27.0 / p99 40.5 (120 Hz) · start: first frame 0.69 s, home row 0.96 s, fresh row 5.14 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 2 photo crops of 1 photos (1.3 MB), 0 songs, 2 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 5 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 115 ms, film 2875 ms, 4552 KB, 1080x970, c2.qti.avc.encoder | 6181 |
| PASS | player | song share film: the playing song with its clip | 1080x1920 -> 1080x1920, 13930 ms long, picture 110 ms, film 1982 ms, 10189 KB, c2.qti.avc.encoder | 2093 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 167 frames · ok the player grew over 48 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | Spotify Connect (Speaker), up next 19 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 18 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| INFO | playback | Siren on the watch | inside: build 213, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 1076 ms, stalls 1, other Siren players: Speaker/506b (playing), Computer/ecf1, Computer/5be5 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 70 today (16 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 69 |
| PASS | spotify | player state (/me/player) | answered | 297 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 275 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 351 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1200 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 5, played again 0, put forward 16 | 683 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 381 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 234 ms, open in 271 ms, 29 s long | 505 |
| WARN | spotify | canvas | answered, no clip | 94 |
| PASS | player | skip trace | 1 presses, each the song expected |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.8 meanErr=67ms snaps=186 |  |
| PASS | spotify | home recent | seen 30 places (front spotify:album), app heard 20 songs, history asked 21 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 269 ms, page 920 ms, songs 1311 ms, web motion 277 ms, photo 83 ms) | 4581 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (50 results); web: no album id; kept 11 | 2721 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 3 | 1699 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 784 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 564 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 22 ms (23272 KB/s, 191 times what it needs) | 910 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| PASS | youtube music | up-next: songs with their videos | signed in: 50 songs, 44 with a video, 44 with a table of its parts (at most 1 parts) | 959 |
| SKIP | youtube music | signed-in player (InnerTubeX) | signed in; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 2557 |
| PASS | youtube music | fallback mode: last stand-ins | 1 events |  |
| PASS | youtube music | start times: last songs | 1 events |  |
| PASS | lyrics | now playing: what was found | Web · Apple Music (lrc.red): 72 lines synced, 64 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 31 candidates | 4345 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 548 |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 34 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 871 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1110 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 567 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 72 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2746 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 598 |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 3. unfolded: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 3. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| PASS | transitions | 4. landscape: split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 4. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 5. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 5. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. folded | 391x959dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 6. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 3.21.0 (code 213, fast)
core (Rust): 0.7.0
saved files: none broken
settings files: siren_itx 162 KB, siren 90 KB, now_playing_widget 1 KB, AwOriginVisitLoggerPrefs 1 KB
same songs written down: 17 pairs
on-device sound (core): nothing played yet
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 391x960dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: Wi-Fi
playing: TiDE - Window (SPOTIFY, 273 s, playing)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 391x960dp
NowPlayingCard22 #1388: min 413x483, max 413x483 dp, sizes 414x484, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=16, hsCurrentOrientation=1, hsForcedOrientation=0, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@7c531ff, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@e6c2bcc, semWidgetStyle=1
```

### INFO · device · crashes and freezes
```
12-27 09:29:36 · other (system) · importance 400 · [INVALID START] [INVALID START] killedByAm=true;No entry in mProcessNames;pendingStart=false;
12-27 08:36:24 · low memory · importance 400
12-27 08:29:38 · low memory · importance 400
12-27 07:48:30 · low memory · importance 400
12-27 07:33:40 · low memory · importance 400
```

### INFO · device · speed
```
slow frames 3.6% of 7737, frame ms p50 13.5 / p95 27.0 / p99 40.5 (120 Hz)
phone: thermal none, light after 194 s; battery 34.8 → 36.6 °C; power saving off; app started 1253 s ago
behind the pages: colour, 100 %
recorded over 509 s, 0 not measured
slow frames, avg ms: delay=10.4 anim=1.4 draw=2.0 sync=0.5 issue=10.6 swap=0.4 gpu=4.7 total=31.7
movements: none
over 50 ms in no movement:
  273.2ms/275.1 delay=65.2 anim=1.2 issue=16.2 gpu=3.5 [page.rows 52.1] [page.compose 7.0]
  268.7ms/8.3 delay=0.9 anim=10.8 draw=59.6 sync=1.7 issue=187.7 gpu=7.8 [page.rows 52.1] [page.compose 7.1] [root.compose 0.1]
  241.9ms/183.4 delay=174.5 anim=29.9 layout=1.5 draw=2.6 issue=25.5 gpu=7.5 [root.compose 2.7] [stage 0.9] [stage.mirror 0.5] [page.wash 0.0] [plateau.face 0.0], 58 ms after page.wash
  208.2ms/216.7 delay=188.4 anim=3.1 draw=1.8 issue=2.3 swap=0.7 gpu=2.4 [page.compose 0.0] [root.compose 0.0]
  110.9ms/100.0 delay=74.7 anim=4.2 draw=14.8 sync=0.6 issue=11.8 gpu=4.6
  103.5ms/108.4 delay=13.8 anim=2.2 draw=6.1 issue=8.3 gpu=5.2 [page.compose 0.1]
  102.0ms/8.3 delay=0.9 anim=16.2 draw=2.2 sync=0.7 issue=77.6 gpu=4.2 [page.compose 0.1]
  85.4ms/83.3 delay=47.4 anim=0.6 draw=1.5 issue=16.2 gpu=2.9
  81.1ms/58.4 delay=37.5 input=1.7 anim=5.8 draw=8.0 sync=0.7 issue=20.3 gpu=6.5
  79.8ms/50.0 delay=21.1 draw=2.2 sync=0.8 issue=46.8
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 8 times, 2.6 s)
work put off while something moved: 1 times, 500 ms at most
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 21 (13.6 MB)
lyrics rasters: 0.04 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  189 ms after nothing known, 55 stacks
    55x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  77 ms after nothing known, 21 stacks
    21x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  47 ms after nothing known, 11 stacks
    11x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  42 ms 1138 ms after page.wash, 8 stacks
    2x other: NowPlayingWidget$Companion.open < NowPlayingWidget$Companion.smallTaps < NowPlayingWidget$Companion.look$next (in BinderProxy.transactNative)
    1x other: WidgetShape$Companion.ids < NowPlayingWidget$Companion$follow$1.invokeSuspend$draw < NowPlayingWidget$Companion$follow$1.invokeSuspend$again (in BinderProxy.transactNative)
    1x other: CardLook.back < CardLook.barRow < CardLook.side (in Bitmap.nativeCopyAshmem)
    1x other: NowPlayingCard$Companion.open$next < NowPlayingWidget$Companion.look$next < NowPlayingWidget$Companion.sized$next (in BinderProxy.transactNative)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 1.4, 52.1, 153.2
  page.compose: 0.2, 7.0, 10.4
  root.compose: 0.2, 2.3, 6.4
  stage: 0.1, 0.4, 1.0
  Lyrics.drawRow: 0.1, 0.3, 0.8
  stage.mirror: 0.0, 0.3, 0.5
  Lyrics.drawVertices: 0.0, 0.1, 0.3
  Lyrics.layerCache: 0.0, 0.0, 0.0
  plateau.face: 0.0, 0.0, 0.0
  page.wash: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.69 s, home row 0.96 s, fresh row 5.14 s
last starts:
  12-26 11:03 first frame 0.61 s, home row 0.82 s, fresh row 42.64 s
  12-26 18:26 first frame 0.60 s, home row 0.95 s, fresh row 6.69 s
  12-26 20:16 first frame 0.54 s, home row 0.88 s, fresh row 5.08 s
  12-26 22:53 first frame 5.05 s, home row 6.49 s, fresh row 10.51 s
  12-27 09:29 first frame 0.69 s, home row 0.96 s, fresh row 5.14 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 21 (13.6 MB)
lyrics rasters: 0.04 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1030.2,391.1,1421.3
plateau: 8.0,1590.0,383.1,1810.0
strip: 8.0,1840.0,383.1,1912.0
sheet: -488.9,541.3,880.0,1910.2
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 15 of 15 songs' mirrors on the phone, 8 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 167 ms, film 1824 ms, 4213 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 75 ms, film 1122 ms, 3449 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 115 ms, film 2875 ms, 4552 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 167 frames
ok the player grew over 48 frames
info largest move of the pane in one frame 1064dp
info music bar 10–381dp → 10–381dp
```

### PASS · player · round · player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,62.2,391.1,453.3
plateau: 8.0,622.0,383.1,842.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-426.7,880.0,942.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 1.4, around 1.1, mirror texture 33.4; bottom: across 3.5, around 3.0, mirror texture 28.4; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,674.0,383.1,894.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,686.0,383.1,906.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · player · queue
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,0.0,391.1,391.1
plateau: 8.0,155.2,383.1,299.2
strip: 8.0,307.2,383.1,379.2
sheet: -488.9,-488.9,880.0,880.0
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,0.0,391.1,391.1
plateau: 8.0,155.2,383.1,299.2
strip: 8.0,307.2,383.1,379.2
sheet: -488.9,-488.9,880.0,880.0
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 105 s of 273 s
shuffle false, repeat OFF
output: Spotify Connect (Speaker)
from: ALBUM, up next 19 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -1086s seek via link | -1081s toggle via link | -1080s toggle via link | -681s answer no session | -675s answer Computer/ecf1 playing=true | -673s answer Speaker/506b playing=true | -644s answer Computer/5be5 playing=true | -598s answer Speaker/506b playing=true | -490s answer this phone playing=true | -484s answer Speaker/506b playing=true
media keys and session (last 10): -1267s connected io.github.ihaival.siren.next | -1267s connected io.github.ihaival.siren.next | -1267s connected com.samsung.wearable.watch7plugin
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): none
signal path:
  song: away, format not known
  played by: none
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 3 of 15, -39.0 dB
  Siren: not known
  wired lossless: off
  Android opened: not known
  phone's general output: 48000 Hz
  goes to: this_phone
  without the mixer: {ENCODING_MP3, sampling rates=[11025, 16000, 22050, 32000, 44100, 48000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_AAC_LC, sampling rates=[11025, 16000, 22050, 32000, 44100, 48000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_AAC_HE_V1, sampling rates=[11025, 16000, 22050, 32000, 44100, 48000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_AAC_HE_V2, sampling rates=[11025, 16000, 22050, 32000, 44100, 48000], channel masks=0x04, 0x0C, 0x2C, 0xCC, 0xDC, 0xFC, 0x4FC, 0x18FC, encapsulation type=0}; {ENCODING_AAC_ADTS_LC, sampling rates=[11025, 16000, 22050, 32000, 44100, 48000], channel masks=0x04, 0x0C, encapsulation type=0}; {ENCODING_AAC_ADTS_HE_V1, sampling rates=[11025, 16000, 22050, 32000, 44100, 48000], channel masks=0x04, 0x0C, encapsulation type=0}; {ENCODING_AAC_ADTS_HE_V2, sampling rates=[11025, 16000, 22050, 32000, 44100, 48000], channel masks=0x04, 0x0C, encapsulation type=0}; {ENCODING_OPUS, sampling rates=[8000, 12000, 16000, 24000, 48000], channel masks=0x04, 0x0C, encapsulation type=0}
  wired: nothing connected
```

### INFO · playback · unified mode
```
play order: spotify > ytm > local
app queue: off
looked for on another source (last 10): 
  -2s 'Window' (spotify) on local: not there
  -2s 'Window' (spotify) on local: not there
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 3
  PHONE app 3.21.0 (playing)
  TABLET app 3.21.0
  PC app 0.16.0 (playing)
remote of another Siren: false
```

### INFO · playback · Siren on the watch
```
a watch's Siren last said it is build: 213
last install from here: none in this run
last update over Bluetooth: Done
```

### INFO · playback · Android Auto
```
callers:
  com.samsung.wearable.watch7plugin: empty list (not on the list)
  io.github.ihaival.siren.next: empty list (not on the list)
car connected: false, Android Auto says: nothing
lists read (last 12): none
lyric line in the car: off
pictures handed over: 0, refused or not read: 0
in-app Spotify player without a window: allowed, last: never made
```

### WARN · playback · in-app player
```
page heartbeat: last 462s ago (only while a song plays), worst stand-still 1076ms, stalls over 1000ms: 1
heartbeats: -1260s max gap 322ms [web: open.spotify] | -1250s max gap 251ms [web: open.spotify] | -1240s max gap 251ms [web: open.spotify] | -482s max gap 1076ms [web: open.spotify] | -472s max gap 251ms [web: open.spotify] | -462s max gap 251ms [web: open.spotify]
▶ to playing (last 20): -492s 226 ms (page awake, nothing played on it yet)
page at rest (last 20): never
states (last 40): -1267s paused 116.4s 5Zex [web: open.spotify] | -1267s paused 116.4s 5Zex [web: open.spotify] | -1267s paused 116.4s 5Zex [web: open.spotify] | -1267s paused 116.4s 5Zex [web: open.spotify] | -1266s paused 116.4s 5Zex [web: open.spotify] | -1266s paused 116.4s 5Zex [web: open.spotify] | -1266s paused 116.4s 5Zex [web: open.spotify] | -1266s paused 116.4s 5Zex [web: open.spotify] | -492s playing 38.9s 7z4L [web: open.spotify] | -492s playing 38.9s 7z4L [web: open.spotify] | -492s playing 38.9s 7z4L [web: open.spotify] | -492s playing 38.9s 7z4L [web: open.spotify] | -491s playing 38.9s 7z4L [web: open.spotify] | -491s playing 38.9s 7z4L [web: open.spotify] | -491s playing 38.9s 7z4L [web: open.spotify] | -491s playing 38.9s 7z4L [web: open.spotify] | -491s playing 38.9s 7z4L [web: open.spotify] | -489s playing 40.1s 7z4L [web: open.spotify] | -489s playing 40.4s 7z4L [web: open.spotify] | -485s paused 44.3s 7z4L [web: open.spotify] | -485s paused 44.3s 7z4L [web: open.spotify]
commands (last 40): -1268s connect() by Handler.handleCallback:1095 [web: open.spotify] | -1267s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -493s sirenRestoreVol() by SpotifyPlayback.pageSwitch-aPcrCvc:308 [web: open.spotify] | -485s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify]
Spotify answers (last 20): -679s no session playing=null -> no session: paused | -675s Computer/ecf1 playing=true 1.7s -> merged | -673s Speaker/506b playing=true 3.5s -> merged | -669s Speaker/506b playing=true 7.7s -> merged | -648s Speaker/506b playing=true 28.7s -> merged | -644s Computer/5be5 playing=true 0.3s -> merged | -598s Speaker/506b playing=true 44.7s -> merged | -576s Speaker/506b playing=true 66.7s -> merged | -562s Speaker/506b playing=true 80.6s -> merged | -555s Speaker/506b playing=true 87.9s -> merged | -536s Speaker/506b playing=true 1.6s -> merged | -531s Speaker/506b playing=true 2.3s -> merged | -490s this phone playing=true 39.2s -> merged | -485s Speaker/506b playing=true 45.1s -> merged | -464s Speaker/506b playing=true 65.8s -> merged | -307s Speaker/506b playing=true 28.1s -> merged | -113s Speaker/506b playing=true 1.3s -> merged | -111s Speaker/506b playing=true 2.7s -> merged | -21s Speaker/506b playing=true 92.8s -> merged | -8s Speaker/506b playing=true 105.8s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 0
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/506b (playing), Computer/ecf1, Computer/5be5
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
today: 70 requests, 16 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/1XpDYCrUJnvCo9Ez6yeMWh/top-tracks
today by kind:
  40  GET /me/player
  8  GET /me/player/queue
  4  GET /me/player/devices
  4  GET /me/top/tracks
  3  GET /me/player/recently-played
  3  GET /me/playlists
  3  GET /me/albums
  3  GET /me/top/artists
  1  PUT /me/player
  1  PUT /me/player/play
this run by kind:
  40  GET /me/player
  8  GET /me/player/queue
  4  GET /me/player/devices
  4  GET /me/top/tracks
  3  GET /me/albums
  3  GET /me/player/recently-played
  3  GET /me/playlists
  3  GET /me/top/artists
  1  PUT /me/player
  1  PUT /me/player/play
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1182 kept, pages web 0 / developer API 0, whole reads 0, cut short 0
pregen: idle, job no run this start
stopped: no
```

### PASS · spotify · web player library (signed in)
```
queries: browsePage=learned, canvas=default, fetchLibraryTracks=learned, fetchPlaylist=default, getAlbum=default, home=learned, libraryV3=learned, queryAlbumTracks=default, queryArtistDiscographyAll=default, queryArtistOverview=default, searchAlbums=default, searchDesktop=default, searchTracks=default
empty web answers not used: 0
```

### PASS · spotify · web player home: lists made for me (signed in)
```
sections: HomeShortsSectionData: Album×7, Playlist artistsets×1, Playlist topic-mix×1, Playlist format-shows-shuffle×1; HomeGenericSectionData: Album×8, Playlist release-radar×1, Playlist inspiredby-mix×1; HomeGenericSectionData: Album×9; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist editorial×2, Album×2, Artist×3, Playlist format-shows-shuffle×1; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist format-shows-shuffle×1, Album×3, Playlist editorial×2, Artist×3; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Album×9; HomeGenericSectionData: Album×10; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, home, libraryV3, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, home, libraryV3, profileAttributes
```

### WARN · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 402 with a clip, 1095 none
last question: ok none ()
last skipped: none
clip player: opens 19, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 9 banded / 402 judged
  4pF1O7IU0GBh2lz14O6UE3: top 93 / bottom 93 of 358 rows, 32 frames, edge wobble 0, asym 0.0% [asked 165x360, got 165x358, read 32/32]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  7pTwW5yCKRx6OkByY53jbz: top 30 / bottom 30 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  75Yz67wlMsVyXTP3SlS2D9: top 78 / bottom 78 of 359 rows, 31 frames, edge wobble 12, asym 0.0% [asked 202x360, got 202x359, read 31/31]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  0qniD6tjpPcGN9imRrBWLg: top 44 / bottom 44 of 359 rows, 33 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 33/33]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  535x8FTM99UR6ZhZN8BM4A: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  5irgmb9J5otkmiJkbu5T8Y: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  1cQD1VqZZMmdBJj0AnoGa5: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3O8cUTgeU37uII7wZotxLp: none (19 frames) [asked 202x360, got 202x359, read 19/19]
  5BC6kr6etk2Y9J62AyI4i3: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  4deAcev969KEs1YrSgnhmS: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0KmWLURMOpAqYwetgdScXk: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  2CbGuO0LtVvbh3umN3mDwM: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4pxHVL0syMQwYK3BxDaTIs: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  1I8TmjlLd5e7cikLHmcZNk: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0EyViwXzoKDRKUtLczjJwL: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  3IDF7N86lrcWaJEt9C1gbS: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  5WaZtrNloyJpX2w5fwYYEL: none (19 frames) [asked 202x360, got 202x359, read 19/19]
  6nRZv8OBfMcCxkK4ULR0WS: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  73PjaJWkRvlTqGekbZ3rjZ: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0gWvVB4bGvADocoPMEDy3K: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7pDJrk9G101OlL9CWyhVFL: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5x4GoDuk4wUSmPQR951RAU: none: edge not bright (top 38 / bottom 32 of 359 rows, 32 frames, wobble 1) [asked 165x360, got 165x359, read 32/32]
  1pkwfVSTFT4vFyPtlpx1Nq: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2UKARCqDrhkYDoVR4FN5Wi: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  5JTVqUGrdV4CqdybU6Mnx9: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  5tyMcTOY694WtYB8gpWDB8: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  4a48lWUd64bZgHUDx0GZlj: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3l8rIBKJUDQFqQfKvcpQ1w: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  69gjQpIkp1ZA4XlCRAm67T: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  5iQJmTNXRv6FFCcOx0v2AL: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5TD9DWILo3k2FG7GmxyXML: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  0vHCmjN8pepvdu41r69gcB: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3VWFolbrJzoVHgGUFuaW8I: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7wprXakU2eFc3lVku4zPcN: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1v4W1B2Qq29MTVXZA26Jhj: none (31 frames) [asked 202x360, got 202x359, read 31/31]
canvas place: cover 50 %, main 0 %
stage changes:
  5ZexeTw2ZDhQDgVdITKKdM: plain (first song)
  3mjqoMavGRKBfLiiKuV267: plain (player shut)
  6ULUwLmQAATrbmF0WPs32h: plain (player shut)
  3fczfDo9KlJZ9f7QqzitoH: plain (player shut)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  5ZexeTw2ZDhQDgVdITKKdM: slide
  7z4LDuqnHFy9ownckU6uvf: dissolve
  5ZexeTw2ZDhQDgVdITKKdM: slide
  7z4LDuqnHFy9ownckU6uvf: slide
  5ZexeTw2ZDhQDgVdITKKdM: plain (player shut)
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 25 / 50 / 75 %
clip changes:
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as still, first frame still, clip's first picture 149 ms at 20 ms
  7z4LDuqnHFy9ownckU6uvf: slide, came in as still, first frame still, clip's first picture 168 ms at 14 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 131 ms at 13 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 123 ms at 16 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as still, first frame still, clip's first picture 266 ms at 14 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · player · skip trace
```
⏭ slide · asked 1 ms · state 1687 ms · screen 597008 ms · art whole · expected spotify:5ZexeTw2ZDhQDgVdITKKdM · player next spotify:6ULUwLmQAATrbmF0WPs32h · came spotify:5ZexeTw2ZDhQDgVdITKKdM (as expected)
```

### PASS · spotify · home recent
```
seen 30 places (front spotify:album), app heard 20 songs, history asked 21 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Eve: found 1080967231 circle no logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none)
my artists kept: 0 / 0, 51885 KB (others 14022 KB)
artist releases: none yet
last artist times: playing song, Eve (early): search us 360 ms, songs 1818 ms, songs 1410 ms, page 940 ms, web motion 177 ms, colours drawn at 4718 ms, photo drawn at 6538 ms, no logo at 6541 ms
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: TiDE — Window (SPOTIFY); stores in turn kr, us, jp; answer from jp
  apple motion: no album, album: no album with the same artist and name (50 results)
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
web player token: token read, ends in 68728 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 11 albums with a moving cover, 74 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 3 albums with notes, 3 without; language ko; last skip: -
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 76 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 39 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 19 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 76 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 19 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 8 ms (8000 KB/s, 65 times what it needs); past 1 MB: 524288 bytes in 22 ms (23272 KB/s, 191 times what it needs); three quarters in: HTTP 403 after 21 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 93 ms (5505 KB/s, 85 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 156 ms (3282 KB/s, 23 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 20 ms (3200 KB/s, 26 times what it needs); past 1 MB: 524288 bytes in 24 ms (21333 KB/s, 175 times what it needs); three quarters in: 65536 bytes in 43 ms (1488 KB/s, 12 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 13 ms (4923 KB/s, 40 times what it needs); past 1 MB: 524288 bytes in 19 ms (26947 KB/s, 222 times what it needs); three quarters in: 65536 bytes in 25 ms (2560 KB/s, 21 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.qti.avc.decoder
c2.qti.vp9.decoder
```

### SKIP · youtube music · signed-in player (InnerTubeX)
```
songs: asked without a token, as Premium's are
PO tokens: minted 0
```

### PASS · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 24 rows (0 without an id)
  'Coda - Bloody Stream Acousti' / 'Agunkinz • 조회수 27만회 • 4:27' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Coda - bloody stream (Slowed' / 'Dera • 조회수 76만회 • 5:01' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM - JoJo's Bizar' / 'Anime Pro - Anime on Piano • 조회수 25만' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'Dance with STEEL BALL RUN' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Reina • 조회수 18만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Crazy my Beat' / '노래 • Coda' row watch, title watch, item id yes, play none, type ATV -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (JoJo's Bizarr' / 'HypuMusic • Anime Lofi • 2:28' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM +4Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -3Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (From "Jojo`s ' / 'Onari Miu • Anime Love (Nightcore) •' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -1Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM(オルゴール)' / 'Mutsuhiro Nishiwaki • アニソンベスト Vol.12' row watch, title watch, item id yes, play none, type ATV -> SONG
--- the same without the account ---
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.11만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2537만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 480회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 3.9만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: none yet
```

### PASS · youtube music · fallback mode: last stand-ins
```
-20s want 'Window' / 'TiDE' 273s on 'Window': took ATV 'Window' by 'TiDE' 274s
```

### PASS · youtube music · start times: last songs
```
-1289s warm-up: visitor id yes 253 ms, InnerTubeX built 9 ms
```

### PASS · lyrics · now playing: what was found
```
TiDE - Window
source: Web · Apple Music (lrc.red), 72 lines, synced true, word timing false, translated lines 64, pronunciation true, of it by machine 0 lines
credit lines: 0, first sung line at 696 ms, made for a 273 s recording (song 273 s)
linked by hand: Apple Music (lrc.red) · Window
last lines: 261138ms 風誘う Window | 263013ms (Let the music open your window) | 268575ms 風誘う Window
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyrics lookup times:
Orbital Period: first 1.8 s, all 4.4 s (translation) (skipped past)
Damn Good Day: first 2.3 s, all 5.8 s (translation)
Damn Good Day: first 1.7 s, all 3.1 s (translation)
輝夜姫: first 2.5 s, all 5.8 s (skipped past)
synced sources asked: lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; none first; asked again for 0 kept songs, 0 of them its lyrics now
synced sources over the last songs:
apple_ttml: shown 0, answered 0, nothing 0, not waited for 0, skipped 0 (of 3 songs)
lyricsplus: shown 1, answered 2, nothing 0, not waited for 1, skipped 0 (of 3 songs)
betterlyrics: shown 0, answered 1, nothing 2, not waited for 0, skipped 0 (of 3 songs)
portato: shown 1, answered 1, nothing 2, not waited for 0, skipped 0 (of 3 songs)
unison: shown 0, answered 0, nothing 3, not waited for 0, skipped 0 (of 3 songs)
ytm_lyrics: shown 0, answered 0, nothing 3, not waited for 0, skipped 0 (of 3 songs)
netease: shown 1, answered 2, nothing 1, not waited for 0, skipped 0 (of 3 songs)
lrclib: shown 0, answered 2, nothing 1, not waited for 0, skipped 0 (of 3 songs)
qq: shown 0, answered 1, nothing 1, not waited for 1, skipped 0 (of 3 songs)
kugou: shown 0, answered 0, nothing 3, not waited for 0, skipped 0 (of 3 songs)
```

### PASS · lyrics · providers: the playing song
```
TiDE - Window
Apple Music (lrc.red): 5
NetEase: 10
QQ Music: 8
Genius: 8
best: Apple Music (lrc.red) · TiDE - Window (273 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (58 ms)
lyrics-api.binimum.org 200, 1 results (489 ms)
```

### WARN · lyric video reading · recent readings
```
12-27 09:31 · auto · luv - 37℃ · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 09:31 · auto · TiDE - Oyuwai · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 08:25 · auto · Nicki Minaj, Anuel AA, Bantu - Familia (with Anuel Aa, feat. Bantu) - Spider-Man: Into the Spider-Verse · no lyric video
  note: asked: nothing usable found: search: no answer
  search: no answer
  search: no answer
12-27 08:25 · auto · mabanua - Fade to the Unknown · no lyric video
  note: asked: nothing usable found: search: no answer
  search: no answer
  search: no answer
12-27 08:24 · auto · KARUT - Fade Out · no lyric video
  note: asked: nothing usable found: search: no answer
  search: no answer
  search: no answer
```

### PASS · lyric video reading · models
```
ocr_det_v3.onnx: 2429873 bytes, SHA-256 as pinned
ocr_rec_ko_v5.onnx: 13401252 bytes, SHA-256 as pinned
ocr_rec_ko_v5_dict.txt: 47451 bytes, SHA-256 as pinned
```

### PASS · lyric video reading · YouTube search: a known song
```
요아소비 - 밤을 달리다(夜に駆ける) [가사/발음/해석] (259 s)
「끝내고 싶어」라고 말하니, 네가 처음으로 웃었어: YOASOBI - 밤을 달리다(夜に駆ける) [가사/발음/한글 자막] (260 s)
YOASOBI「밤을 달리다」 Official Music Video (276 s)
[YOASOBI]「밤을 달리다/夜に駆ける」한국어 자막 (278 s)
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
```

### PASS · lyric video reading · YouTube captions: a known video
```
player API: 5 tracks (en, id (auto), zh-Hans, zh-Hant, ko), Korean cues 43 [ANDROID_VR 1.65.10: OK]
watch page: 5 tracks (en, id (auto), zh-Hans, zh-Hant, ko), Korean cues 0 (served empty)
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
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=38.383835, right=0.0)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,113.1,895.3,309.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 1.3, around 1.4, mirror texture 30.8
```

### PASS · transitions · 1. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=38.383835, right=0.0)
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
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,62.2,391.1,453.3
plateau: 8.0,622.0,383.1,842.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-426.7,880.0,942.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 1.5, around 1.2, mirror texture 33.4; bottom: across 3.7, around 2.9, mirror texture 28.4; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,674.0,383.1,894.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. unfolded: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,50.5,749.9,423.5
plateau: 384.9,551.7,741.9,754.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-415.7,1216.1,889.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 0.3, around 0.3, mirror texture 33.5; bottom: across 3.6, around 4.0, mirror texture 44.5; left: across 0.0, around 1.4, mirror texture 0.0; right: at the window's border
```

### PASS · transitions · 3. unfolded: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,603.7,741.9,806.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. landscape: split · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 460.0,29.9,851.0,420.9
plateau: 446.4,512.9,864.7,715.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -28.7,-458.9,1339.8,909.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 0.3, around 0.3, mirror texture 33.4; bottom: across 2.7, around 2.7, mirror texture 40.2; left: across 0.4, around 0.4, mirror texture 98.5; right: across 10.1, around 9.6, mirror texture 72.3
```

### PASS · transitions · 4. landscape: split · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,512.9,864.7,715.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: 386.4,-38.1,610.4,185.9
picture: shots/t4_lyrics.jpg
```

### PASS · transitions · 5. portrait: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,50.5,749.9,423.5
plateau: 384.9,551.7,741.9,754.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-415.7,1216.1,889.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/t5_cover.jpg
mirror seams: top: across 0.4, around 0.3, mirror texture 33.6; bottom: across 3.6, around 3.9, mirror texture 44.4; left: across 0.0, around 0.7, mirror texture 0.0; right: at the window's border
```

### PASS · transitions · 5. portrait: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,603.7,741.9,806.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t5_lyrics.jpg
```

### PASS · transitions · 6. folded: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,62.2,391.1,453.3
plateau: 8.0,622.0,383.1,842.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-426.7,880.0,942.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/t6_cover.jpg
mirror seams: top: across 1.4, around 1.2, mirror texture 33.5; bottom: across 3.6, around 3.0, mirror texture 28.6; left: at the window's border; right: at the window's border
```

### PASS · transitions · 6. folded: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,674.0,383.1,894.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 83.0,0.0,308.1,225.2
plateau: 8.0,225.2,383.1,455.2
sheet: -198.5,-281.5,589.6,506.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 2.2, around 2.8, mirror texture 107.0; right: across 3.4, around 4.3, mirror texture 56.6
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,225.2,383.1,455.2
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t7_lyrics.jpg
```

### PASS · transitions · 8. whole screen: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,62.2,391.1,453.3
plateau: 8.0,622.0,383.1,842.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-426.7,880.0,942.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/t8_cover.jpg
mirror seams: top: across 1.4, around 1.2, mirror texture 32.4; bottom: across 3.5, around 2.9, mirror texture 28.4; left: at the window's border; right: at the window's border
```

### PASS · transitions · 8. whole screen: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,674.0,383.1,894.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t8_lyrics.jpg
```
