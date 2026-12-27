# Siren Next self test 26.1227.2 · SM-F956N
2026-12-28 01:55:45 GMT+09:00, 225 s

**0 fail · 3 warn · 56 pass · 3 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1227.2 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 1 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-28 01:23:55 closed by the user |  |
| INFO | device | speed | slow frames 9.9% of 708, frame ms p50 10.5 / p95 26.0 / p99 127.0 (120 Hz) · start: first frame 0.42 s, home row 0.76 s, fresh row 9.38 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 2 photo crops of 1 photos (1.3 MB), 0 songs, 2 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 1 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 93 ms, film 2307 ms, 4549 KB, 1080x970, c2.qti.avc.encoder | 5211 |
| PASS | player | song share film: the playing song with its clip | 720x1280 -> 1080x1920, 13880 ms long, picture 71 ms, film 2444 ms, 10602 KB, c2.qti.avc.encoder | 2516 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 153 frames · ok the player grew over 38 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 2 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 19 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 2 |  |
| INFO | playback | Siren on the watch | inside: build 221, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/506b, Speaker/9d82 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 43 today (12 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 183 |
| PASS | spotify | player state (/me/player) | answered | 374 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 212 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 253 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1314 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 5, played again 0, put forward 26 | 699 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 605 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 393 ms, open in 350 ms, 29 s long | 743 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 126 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=4.7 meanErr=332ms snaps=7 |  |
| PASS | spotify | home recent | seen 34 places (front spotify:album), app heard 20 songs, history asked 1 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 8 ms, songs 26 ms, page 950 ms, web motion 273 ms, photo 86 ms) | 2626 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (3 results); web: no album id; kept 13 | 1790 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 3 | 1348 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 791 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 518 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 45 ms (11377 KB/s, 93 times what it needs) | 774 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 565 |
| SKIP | youtube music | signed-in player (InnerTubeX) | signed in; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 729 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 3, videos 0, artists 0, albums 1, playlists 3; plain: 1 card, shelves [], | 2170 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | 1 events |  |
| PASS | lyrics | now playing: what was found | Web · LyricsPlus (QQ Music): 49 lines synced, 48 translated |  |
| PASS | lyrics | providers: the playing song | 3 providers, 23 candidates | 2731 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 592 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 36 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 836 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1400 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 573 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 80 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2182 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 477 |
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
| SKIP | transitions | 6. folded | no change in 30 s |  |
| PASS | transitions | 7. split screen | 749x433dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 8. whole screen | no change in 45 s |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1227.2 (code 221, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 92 KB, now_playing_widget 1 KB, car 0 KB
same songs written down: 19 pairs
on-device sound (core): nothing played yet
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 391x960dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: Wi-Fi
playing: にしな - クランベリージャムをかけて (SPOTIFY, 169 s, paused)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 391x960dp
NowPlayingCard22 #1388: min 413x483, max 413x483 dp, sizes 414x484, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=32, hsCurrentOrientation=1, hsForcedOrientation=0, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@44a85f7, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@c967c64, semWidgetStyle=1
```

### INFO · device · crashes and freezes
```
12-28 01:23:55 · closed by the user · importance 300 · [REMOVE TASK] remove task
12-28 01:20:58 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-28 01:04:42 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-28 00:44:51 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-27 23:10:08 · low memory · importance 400 · [OOM KILL] oom
```

### INFO · device · speed
```
slow frames 9.9% of 708, frame ms p50 10.5 / p95 26.0 / p99 127.0 (120 Hz)
phone: thermal none; battery 30.5 → 30.5 °C; power saving off; app started 44 s ago
memory: graphics 162 MB, free 2.2 GB; most graphics 162 MB
graphics room: largest built-in display 1856 x 2160, of those on 968 x 2376, window 968 x 2376, largest drawn by this process 968 x 2376; a frame of the largest display's size: drawn, in 19.0 ms
as it stands: window 391 x 960 dp, phone; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify paused on this_phone; lyrics 49 lines, by the word, translated 48, pronunciation 47; clip 720 x 1280
behind the pages: colour, 100 %
recorded over 44 s, 0 not measured
slow frames, avg ms: delay=28.9 input=0.4 anim=5.3 layout=0.4 draw=6.2 sync=0.5 issue=9.7 swap=0.4 gpu=3.7 total=55.7
movements: none
over 50 ms in no movement:
  936.1ms/24.7 delay=913.8 input=0.8 anim=7.6 draw=2.7 issue=4.9 gpu=5.7, 3462 ms after the window came
  269.6ms/183.5 delay=209.0 anim=41.0 layout=7.0 draw=5.3 issue=5.3 gpu=1.8 [plateau.face 0.0] [page.rows 38.5] [root.compose 14.1], 234 ms after the window came
  259.1ms/75.1 delay=210.4 anim=9.2 draw=18.0 issue=17.9 swap=0.5 gpu=3.4 [page.rows 1.6], 709 ms after the window came
  227.6ms/133.5 delay=120.6 anim=7.7 draw=57.2 sync=0.6 issue=38.4 gpu=3.0 [page.rows 124.9], 425 ms after the window came
  157.8ms/116.8 delay=120.3 anim=14.9 draw=5.4 issue=7.6 gpu=9.2 [page.compose 0.7] [root.compose 1.8] [stage 6.8] [stage.mirror 0.6] [plateau.face 0.0] [page.rows 2.6], 2211 ms after the window came
  150.8ms/25.0 delay=42.8 anim=45.0 draw=38.9 sync=0.8 issue=14.2 gpu=9.0 [plateau.face 0.0] [stage 6.3] [stage.mirror 0.2] [page.rows 2.6] [page.compose 0.7] [root.compose 1.7], 2086 ms after the window came
  133.1ms/25.0 delay=8.0 anim=9.0 draw=108.4 issue=5.2 gpu=2.3 [page.rows 98.6] [plateau.face 0.0], 300 ms after the window came
  126.5ms/108.5 delay=108.4 input=2.2 anim=6.7 draw=3.5 issue=3.4 swap=0.5 gpu=1.9 [plateau.face 0.0] [stage 0.6] [stage.mirror 0.0] [page.rows 5.2] [page.compose 0.7] [root.compose 2.0], 2344 ms after the window came
  126.2ms/116.8 delay=64.8 anim=5.8 draw=3.7 sync=2.2 issue=20.9 gpu=3.4 [page.rows 26.3], 492 ms after the window came
  125.1ms/41.7 delay=18.9 anim=61.0 layout=11.8 draw=15.7 issue=9.6 gpu=7.5 [plateau.face 0.0] [stage 0.6] [stage.mirror 0.0] [page.rows 5.2] [page.compose 0.7] [root.compose 2.1], 2236 ms after the window came
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 3 times, 2.1 s)
work put off while something moved: 7 times, 2079 ms at most
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 1 (0.7 MB)
lyrics rasters: 0.02 lines / s, evicted before drawn 0; poured backgrounds blurred 3, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  927 ms 2547 ms after the window came, 64 stacks
    64x waits for work: MediaDrm.isCryptoSchemeSupportedNative < MediaDrm.isCryptoSchemeSupported < MediaDrmBridge.k (in MediaDrm.isCryptoSchemeSupportedNative)
  212 ms 21 ms after the window came, 55 stacks
    8x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    3x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda52.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in TextStringSimpleNode.measure-3p2s80s)
    2x compose: StripKt.NowStrip < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$126$4$BlockPart < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$126$4$281 (in AndroidParagraphIntrinsics.<init>)
    2x compose: UniffiLib.uniffi_siren_ffi_fn_method_spotifypages_get < SpotifyPages.get-ARK9YDc < SpotifyBrowse.get$lambda$0$0 (in UniffiLib.uniffi_siren_ffi_fn_method_spotifypages_get)
  212 ms 499 ms after the window came, 59 stacks
    39x other: SpotifyOpen.open < OpenReader.start < OpenReader.$r8$lambda$-a4ZZ5GZ4MU4JtF_GKmmO_cJCWI (in N.IZ)
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    8x other: SpotifyOpen$Page.load < OpenReader.start < OpenReader.$r8$lambda$-a4ZZ5GZ4MU4JtF_GKmmO_cJCWI (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 14.5, 98.6, 365.4
  root.compose: 0.9, 8.3, 34.4
  stage: 0.5, 6.3, 14.4
  page.compose: 0.4, 2.8, 10.9
  Lyrics.drawRow: 2.0, 3.9, 4.1
  Lyrics.drawVertices: 1.8, 3.6, 3.7
  stage.mirror: 0.1, 0.3, 0.9
  Lyrics.layerCache: 0.1, 0.1, 0.1
  plateau.face: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.42 s, home row 0.76 s, fresh row 9.38 s
last starts:
  12-27 18:36 first frame 0.39 s, home row 0.71 s, fresh row 0.73 s
  12-27 18:40 first frame 110.81 s, home row 111.29 s, fresh row 111.33 s
  12-27 20:59 first frame 0.50 s, home row 0.84 s, fresh row 4.97 s
  12-28 00:45 first frame 45.58 s, home row 46.11 s, fresh row 49.78 s
  12-28 01:55 first frame 0.42 s, home row 0.76 s, fresh row 9.38 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 1 (0.7 MB)
lyrics rasters: 0.02 lines / s, evicted before drawn 0; poured backgrounds blurred 3, 0 of them while drawing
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
further ahead: 0 of 0 songs' mirrors on the phone, 0 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 148 ms, film 1595 ms, 4466 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 67 ms, film 1000 ms, 3054 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 93 ms, film 2307 ms, 4549 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 153 frames
ok the player grew over 38 frames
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
Canvas: clip 720x1280, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 1.1, around 0.8, mirror texture 11.9; bottom: across 2.7, around 3.0, mirror texture 44.6; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,706.0,383.1,926.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,718.0,383.1,938.0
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
playing: true, position 126 s of 169 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 2 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 87, file true, key true, newer one waits false
  started again 0, rests 0, ready after 1735 ms, after a rest not yet
  listed: devices 3, of its name 1, usable 1 (Speaker)
  quality FLAC 24 bit 44.1 kHz, said lossless 24 bit
  sound: 44100 Hz, 8 s came, breaks 0, told 774 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is not measured
  controls: none; others: none; can pause seek seek_forward seek_backward skip_next add_to_queue shuffle set_repeat; its volume 100
Connect (last 10): -60s answer no session | -4s answer this phone playing=true
media keys and session (last 10): -58s connected io.github.ihaival.siren.next | -58s connected io.github.ihaival.siren.next | -58s connected com.samsung.wearable.watch7plugin
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): none
signal path:
  song: spotify, FLAC 44.1 kHz 24 bit 0 kbps
  came in: 44100 Hz float, 2 ch
  played by: core, handed over at 44100 Hz
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 4 of 15, -33.5 dB
  Siren: untouched
  wired lossless: off
  Android opened: 48000 Hz 24, 2 ch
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
  -1s 'クランベリージャムをかけて' (spotify) on local: not there
  -1s 'クランベリージャムをかけて' (spotify) on local: not there
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, paired: true, local network permission: true
looking on the Wi-Fi: true, found: 2
  PC app 26.1227.1 (playing)
  PC app 26.1227.1 (playing)
remote of another Siren: false
```

### INFO · playback · Siren on the watch
```
a watch's Siren last said it is build: nothing yet
last install from here: none in this run
last update over Bluetooth: none in this run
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

### INFO · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
▶ to playing (last 20): none
page at rest (last 20): never
states (last 40): none
commands (last 40): none
Spotify answers (last 20): -60s no session playing=null -> no session: paused | -4s this phone playing=true 126.6s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 0
Widevine: not held
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/506b, Speaker/9d82
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 5 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 43 requests, 12 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/1XpDYCrUJnvCo9Ez6yeMWh/top-tracks
today by kind:
  13  GET /me/player
  7  GET /me/player/devices
  6  GET /me/player/queue
  3  PUT /me/player/play
  3  GET /me/top/tracks
  3  GET /me/following
  2  GET /me/playlists
  2  PUT /me/player
  2  GET /me/top/artists
  1  GET /me/player/recently-played
  1  GET /me/albums
this run by kind:
  3  GET /me/following
  3  GET /me/player/devices
  2  GET /me/player
  2  GET /me/top/artists
  2  GET /me/top/tracks
  1  GET /me/player/queue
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
sections: HomeShortsSectionData: Album×7, Playlist daily-mix×1, Playlist artistsets×1; HomeGenericSectionData: Album×5, Playlist topic-mix×1, Playlist format-shows-shuffle×1, Playlist×1, Playlist release-radar×1; HomeGenericSectionData: Album×8; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Album×10; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist format-shows-shuffle×1, Album×3, Playlist editorial×2, Artist×2; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist editorial×2, Album×2, Artist×1, Playlist format-shows-shuffle×1; HomeGenericSectionData: Album×9; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; ids: daily-mix 37i9dQZF1E3, topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EV, artist-mix-reader 37i9dQZF1EI
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, home, libraryV3, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, home, libraryV3, profileAttributes
```

### PASS · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 424 with a clip, 1125 none
last question: none yet
last skipped: none
clip player: opens 1, errors 0, reopened 0, surface back 0
canvas now: clip 720x1280 pic 0,0,720,1280
canvas bands: 11 banded / 424 judged
  7pTwW5yCKRx6OkByY53jbz: top 30 / bottom 30 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  4oE7MyJhqSD3BaHRpNs8Nl: top 40 / bottom 67 of 359 rows, 32 frames, edge wobble 0, asym 7.5% [asked 202x360, got 202x359, read 32/32]
  75Yz67wlMsVyXTP3SlS2D9: top 78 / bottom 78 of 359 rows, 31 frames, edge wobble 12, asym 0.0% [asked 202x360, got 202x359, read 31/31]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  4pF1O7IU0GBh2lz14O6UE3: top 93 / bottom 93 of 358 rows, 32 frames, edge wobble 0, asym 0.0% [asked 165x360, got 165x358, read 32/32]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  0qniD6tjpPcGN9imRrBWLg: top 44 / bottom 44 of 359 rows, 33 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 33/33]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  4rNOFJdwQq0ulVDKOF447L: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  53ebRTyzbggMTx8bxp6IOk: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7xDd7gl6AGgpiOz5trz4dM: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  1RIqfWBH9FHwuDgNcqb8vQ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4pXqUELqAFyjlU2vx3BHRR: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  2Ppbl9UwcKfc7yaVgkBTNd: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6ToM0uwxtPKo9CMpbPGYvM: none: one side only (top 41 / bottom 0 of 359 rows, 28 frames, wobble 1) [asked 202x360, got 202x359, read 28/28]
  6Vg7cxsPsFSQHTu4jcDXjH: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  1AtGObI2IJtDzQRvPBAPYP: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1f6xYh2HSx8ttCjl4Pckep: none: one side only (top 43 / bottom 0 of 358 rows, 32 frames, wobble 102) [asked 165x360, got 165x358, read 32/32]
  1KKEV2FQlfiU7wjKwtbCRp: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  74oAk5kk9HxpnxYNViPUQw: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  2CbGuO0LtVvbh3umN3mDwM: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1VMBapbhHidf6ALFszT7w1: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3Hl1UWHrqipBVTEFls9WsO: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2rkHYobqK83HH92SAJI6dp: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  0Aq4HZ8wFxt8wcHmS79VVE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  4gGfwXhZtC6ZewI2En7514: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  6vCLIvOIabRk1XQfMb6RXi: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  57lCa95tmjJ8EYdNTex8Kk: none (19 frames) [asked 202x360, got 202x359, read 19/19]
  1AFkmHvCWnkVbzPsf4kg1i: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  73SmiOeuWZvajKrMAh4WB4: none (24 frames) [asked 165x360, got 165x358, read 24/24]
  1iNhNmEwrd2TP4XrV7pQBI: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1QO4QjFDpibHdYoOlTGH6x: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  5TD9DWILo3k2FG7GmxyXML: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  6TEftSkmWdTm1EpThnwqh6: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  3FdopY118eIYv5COjji7Sa: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  3IDF7N86lrcWaJEt9C1gbS: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  64sn7wgJfeQKY3Jisnl59w: none (30 frames) [asked 202x360, got 202x359, read 30/30]
canvas place: cover 50 %, main 0 %
stage changes:
  0c4fQm0qhQCeXd6zo7WqFB: plain (first song)
clip changes:
  0c4fQm0qhQCeXd6zo7WqFB: no slide, came in as still, first frame still, clip's first picture 140 ms at 8 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### PASS · spotify · home recent
```
seen 34 places (front spotify:album), app heard 20 songs, history asked 1 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: にしな: match: no artist with these songs (early, not kept)
my artists kept: 0 / 0, 52024 KB (others 16182 KB)
artist releases: none yet
last artist times: playing song, にしな (early): search us 60 ms, search jp 20 ms
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: にしな — 日々散漫 (SPOTIFY); stores in turn kr, us, jp; answer from jp
  apple motion: no album, album: no album with the same artist and name (3 results)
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
web player token: token read, ends in 67763 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 13 albums with a moving cover, 89 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 3 albums with notes, 4 without; language ko; last skip: album: kr: no album with the same artist and name (0 results); us: no album with the same artist and name (0 results); jp: no album with the same artist and name (3 results); kr web: no album with the same artist and name (3 results); us web: no album with the same artist and name (2 results)
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 81 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 39 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 15 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 73 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 18 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 18 ms (3555 KB/s, 29 times what it needs); past 1 MB: 524288 bytes in 45 ms (11377 KB/s, 93 times what it needs); three quarters in: HTTP 403 after 13 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 92 ms (5565 KB/s, 86 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 55 ms (9309 KB/s, 65 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 20 ms (3200 KB/s, 26 times what it needs); past 1 MB: 524288 bytes in 23 ms (22260 KB/s, 183 times what it needs); three quarters in: 65536 bytes in 43 ms (1488 KB/s, 12 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 11 ms (5818 KB/s, 47 times what it needs); past 1 MB: 524288 bytes in 21 ms (24380 KB/s, 201 times what it needs); three quarters in: 65536 bytes in 24 ms (2666 KB/s, 21 times what it needs)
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

### WARN · youtube music · YouTube Music answers
```
youtube sign-in: taken by YouTube, renewed 0
  search: HTTP 200, account taken, 55 KB, tabbedSearchResults 1 tab 2 sectionList 2 musicCardShelf 1 musicThumbnail 7 button 2 menu 7 menuNavigationItem 26 menuServiceItem 12 notificationText 12 toggleMenuServiceItem 13 itemSection 6 musicResponsiveListItem 6 musicItemThumbnailOverlay 4 (+6 kinds), greyed 0, 353 ms
  search (filtered): HTTP 200, account taken, 2 KB, tabbedSearchResults 1 tab 1 sectionList 1 itemSection 1 message 1 messageSubtext 1, greyed 0, 374 ms
  search (filtered): HTTP 200, account taken, 2 KB, tabbedSearchResults 1 tab 1 sectionList 1 itemSection 1 message 1 messageSubtext 1, greyed 0, 260 ms
  search: HTTP 200, account taken, 65 KB, tabbedSearchResults 1 tab 2 sectionList 2 musicCardShelf 1 musicThumbnail 8 button 2 menu 8 menuNavigationItem 27 menuServiceItem 14 notificationText 14 toggleMenuServiceItem 16 itemSection 7 musicResponsiveListItem 7 musicResponsiveListItemFlexColumn 14 (+6 kinds), greyed 0, 332 ms
  next: HTTP 200, account taken, 38 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideo 3 menu 3 menuNavigationItem 12 menuServiceItem 15 notificationText 9 toggleMenuServiceItem 7 toggleButton 1 musicQueueHeader 1 (+9 kinds), greyed 0, 555 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 112 ms
  browse FEmusic_new_releases: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 96 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 99 ms
  browse FEmusic_explore: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 95 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 101 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 116 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 93 ms
```

### WARN · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.11만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2537만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 480회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 3.9만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  '포포' / '프로필 • @포포-u7q' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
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
  '포포' / '프로필 • @포포-u7q' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top ALBUM, songs 3, videos 0, artists 0, albums 1, playlists 3; plain: 1 card, shelves [], 7 rows (0 without an id); songs filter: 0 card, shelves [], 0 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-17s album pages for 'クランベリージャムをかけて': 2 albums answered, opened none
-17s want 'クランベリージャムをかけて' / 'にしな' 169s on '日々散漫': none of 2 rows [ALBUM 'With Cranberry Jam' by '' 0s; PODCAST_EPISODE '【入門】サカナクション！20年かけて全盛期を更新する怪物バンド！' by '에피소드' 0s]
```

### PASS · youtube music · start times: last songs
```
-77s warm-up: visitor id yes 248 ms, InnerTubeX built 4 ms
```

### PASS · lyrics · now playing: what was found
```
にしな - クランベリージャムをかけて
source: Web · LyricsPlus (QQ Music), 49 lines, synced true, word timing true, translated lines 48, pronunciation true, of it by machine 0 lines
credit lines: 0, first sung line at 11661 ms, made for a 169 s recording (song 169 s)
linked by hand: no
last lines: 150085ms リバース可能なら無限大 | 152442ms ゲームオーバーしたとこから またせいはろ | 157206ms ゲームオーバーしたとこから またせいはろ
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyrics lookup times:
Set me free: first 5.3 s, all 9.6 s
synced sources asked: lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; none first; asked again for 0 kept songs, 0 of them its lyrics now
synced sources over the last songs:
apple_ttml: shown 0, answered 0, nothing 0, not waited for 0, skipped 0 (of 1 songs)
lyricsplus: shown 1, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
betterlyrics: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
portato: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
unison: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
ytm_lyrics: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
netease: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
lrclib: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
qq: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
kugou: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
```

### PASS · lyrics · providers: the playing song
```
にしな - クランベリージャムをかけて
NetEase: 10
QQ Music: 8
Genius: 5
best: NetEase · にしな - クランベリージャムをかけて (169 s, synced null)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (65 ms)
lyrics-api.binimum.org 200, 1 results (526 ms)
```

### INFO · lyric video reading · recent readings
```
12-28 01:55 · auto · Reiya Terakubo, REJAY - Set me free · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-28 01:55 · auto · Jeremy Quartus - BIG BUG BEAR · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-28 00:51 · auto · TiDE - Hotori · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 18:49 · auto · カレンチャン (CV. 篠原 侑), スティルインラブ (CV. 宮下早紀), フサイチパンドラ (CV. 佳原萌枝), アドマイヤグルーヴ (CV. 鈴木日菜), ラッキーライラック (CV. 中島由貴), ラヴズオンリーユー (CV. 久保田未夢), ステイゴールド (CV. 松田颯水) - めにしゅき♡ラッシュっしゅ！ · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 18:45 · auto · Bialystocks - 花束 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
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
[YOASOBI]「밤을 달리다/夜に駆ける」한국어 자막 (278 s)
YOASOBI「밤을 달리다」 Official Music Video (276 s)
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
「끝내고 싶어」라고 말하니, 네가 처음으로 웃었어: YOASOBI - 밤을 달리다(夜に駆ける) [가사/발음/한글 자막] (260 s)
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 0.8, around 0.4, mirror texture 15.6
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
mirror seams: top: across 0.9, around 0.6, mirror texture 22.5; bottom: across 7.8, around 6.1, mirror texture 69.8; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,706.0,383.1,926.0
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
mirror seams: top: across 0.4, around 0.4, mirror texture 20.2; bottom: across 1.4, around 1.4, mirror texture 46.5; left: across 0.0, around 0.8, mirror texture 0.0; right: at the window's border
```

### PASS · transitions · 3. unfolded: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,635.7,741.9,838.7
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
mirror seams: top: across 0.5, around 0.8, mirror texture 19.6; bottom: across 0.9, around 1.0, mirror texture 64.2; left: across 1.7, around 1.7, mirror texture 46.8; right: across 1.2, around 1.3, mirror texture 48.7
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
mirror seams: top: across 0.4, around 0.4, mirror texture 20.2; bottom: across 3.7, around 3.4, mirror texture 57.6; left: across 0.0, around 0.7, mirror texture 0.0; right: at the window's border
```

### PASS · transitions · 5. portrait: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,635.7,741.9,838.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t5_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,749.9,433.5
cover: 0.0,66.8,300.0,366.7
plateau: 332.0,221.5,717.9,417.5
clip box: 0.0,0.0,300.0,433.5 (melt 15.0, plateau 32.0 from its edge)
sheet: -374.9,-308.2,674.9,741.7
Canvas: clip 1080x1920, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: across 1.6, around 1.8, mirror texture 67.9; bottom: across 2.0, around 1.7, mirror texture 51.6; left: at the window's border; right: across 0.6, around 0.8, mirror texture 22.4
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,749.9,433.5
cover: 0.0,66.8,300.0,366.7
plateau: 16.0,363.8,300.0,417.5
clip box: 0.0,0.0,300.0,433.5 (melt 15.0, plateau -284.0 from its edge)
sheet: -374.9,-308.2,674.9,741.7
picture: shots/t7_lyrics.jpg
```
