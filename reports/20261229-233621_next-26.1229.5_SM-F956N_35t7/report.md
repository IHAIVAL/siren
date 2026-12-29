# Siren Next self test 26.1229.5 · SM-F956N
2026-12-29 23:31:46 GMT+09:00, 272 s

**0 fail · 6 warn · 54 pass · 5 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1229.5 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 1 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-29 23:26:47 closed by the user |  |
| INFO | device | speed | slow frames 34.5% of 24753, frame ms p50 37.5 / p95 65.0 / p99 70.5 (120 Hz) · start: first frame 0.59 s, home row 0.80 s, fresh row 0.90 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 873x655 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 2 photo crops of 1 photos (1.3 MB), 0 songs, 2 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 1 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 196 ms, film 9670 ms, 4661 KB, 1080x970, c2.qti.avc.encoder | 29623 |
| SKIP | player | song share film: the playing song with its clip | no clip for this song | 3 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 165 frames · ok the player grew over 52 frames |  |
| PASS | player | round · player · cover | window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | remote of another Siren (TABLET), up next 9 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 32 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 1, remote |  |
| INFO | playback | Siren on the watch | inside: build 236, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/d987 (playing) |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 401 today (45 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 75 |
| PASS | spotify | player state (/me/player) | answered | 372 |
| PASS | spotify | queue (/me/player/queue) | 9 songs | 193 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 431 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1282 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 12, played again 0, put forward 27 | 789 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 498 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 447 ms, open in 1181 ms, 29 s long | 1628 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 108 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=1.1 meanErr=7ms snaps=284 |  |
| PASS | spotify | home recent | seen 34 places (front spotify:playlist), app heard 20 songs, history asked 5 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 319 ms, page 846 ms, songs 1218 ms, web motion 1656 ms, photo 77 ms) | 6131 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1714599649, none: no video address on the album page; web: no video, no notes; kept 13 | 4016 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1714599649: no notes read; keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle}, containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(101); kept 3 | 2619 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 978 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 629 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 26 ms (19692 KB/s, 162 times what it needs) | 1128 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting always, button on, network not metered, 0 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 679 |
| SKIP | youtube music | signed-in player (InnerTubeX) | signed in; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 833 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 3, videos 0, artists 3, albums 3, playlists 4; plain: 1 card, shelves [], | 2722 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | 1 events |  |
| PASS | youtube music | ordinary YouTube: official audio of 'BLOODY STREAM' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 4452 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 608 |
| PASS | youtube music | ordinary YouTube: official audio of 'Ditto' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1596 |
| PASS | youtube music | ordinary YouTube: a lyric video | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1226 |
| WARN | lyrics | now playing: what was found | still looking |  |
| PASS | lyrics | providers: the playing song | 5 providers, 34 candidates | 4052 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 549 |
| INFO | lyric video reading | recent readings | last: no video last time (kept 14 days) (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 43 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 15 lyric videos | 1034 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1732 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 428 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 120 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 3259 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 936 |
| PASS | transitions | 1. portrait | 654x872dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 655x873 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 655x873 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 872x654dp, kept |  |
| PASS | transitions | 2. landscape: player · cover | window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | transitions | 2. landscape: player · lyrics | window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. folded | 391x959dp, kept |  |
| PASS | transitions | 3. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | transitions | 3. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 4. portrait | skipped |  |
| PASS | transitions | 5. landscape | 959x391dp, kept |  |
| PASS | transitions | 5. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 5. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 6. unfolded | no change in 30 s |  |
| SKIP | transitions | 7. split screen | no change in 60 s |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1229.5 (code 236, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 94 KB, now_playing_widget 1 KB, AwOriginVisitLoggerPrefs 1 KB
same songs written down: 32 pairs
on-device sound (core): 44100 Hz, 119 ms ahead, 4 ms to the ear, 0 underruns
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 873x655dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: Wi-Fi
playing: Vaundy - 呼吸のように (SPOTIFY, 345 s, playing)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 873x655dp
NowPlayingCard22 #1388: min 457x406, max 457x406 dp, sizes 458x406, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=32, hsCurrentOrientation=2, hsForcedOrientation=1, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@35f4159, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@94e211e, semWidgetStyle=1
```

### INFO · device · crashes and freezes
```
12-29 23:26:47 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-29 23:26:47 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-29 23:13:54 · low memory · importance 400
12-29 23:13:37 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-29 23:13:37 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
```

### INFO · device · speed
```
slow frames 34.5% of 24753, frame ms p50 37.5 / p95 65.0 / p99 70.5 (120 Hz)
뜨거움: 다른 기록과 견주지 말 것 (HOT, thermal moderate: not to be compared with other records)
phone: thermal none, light after 63 s, moderate after 144 s; battery 34.4 → 36.9 °C; power saving off; app started 298 s ago
memory: graphics 187 MB, free 2.2 GB → graphics 191 MB, free 2.1 GB; most graphics 191 MB
graphics room: largest built-in display 1856 x 2160, of those on 1856 x 2160, window 2160 x 1620, largest drawn by this process 2160 x 1620; a frame of the largest display's size: not needed
as it stands: window 873 x 655 dp, tablet_wide; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify plays on siren; lyrics 41 lines, by the word, translated 35, pronunciation 35; no clip
behind the pages: colour, 100 %
recorded over 297 s, 0 not measured
slow frames, avg ms: delay=10.1 anim=0.9 draw=0.7 sync=0.3 issue=5.6 swap=8.1 gpu=22.2 total=51.6
movements (missed: refreshes without a frame; late: past the deadline):
  side pane out x1: 30 frames, missed 32 (51.6 %), 6 in a row | avg wait 41.2, main 13.8 (input 0.0, anim 4.7, layout 0.1, draw 9.0), render 6.2, gpu 10.0, worst 947.1 ms, over 50 ms 9 (delay 8, draw 1) | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 20, worst 20 %, pages made 0, again 10 | values worked out 1 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 12 frames, late 11, over 2 refreshes 0, longest 14.8ms/8.3 delay=1.6 anim=0.5 draw=1.7 sync=0.5 issue=4.2 swap=0.5 gpu=5.9
    6 in a row at 20 to 59 % of its way, ended by 111.9ms/100.0 delay=51.5 anim=13.9 draw=30.6 issue=6.3 gpu=9.0 [page.rows 33.5], after 128.1ms/74.9 delay=41.3 anim=13.9 draw=35.3 issue=28.7 gpu=8.3 [page.rows 30.0] [plateau.face 0.0] [root.compose 1.9]
    RenderThread: ran 183 of 504 ms, waited for a core 5, slept 317
    the system says of late frames: app 12, composer 2, other 0 of 30
  player drawn ahead x1: 1 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.5, main 1.7 (input 0.1, anim 0.2, layout 0.1, draw 1.3), render 49.6, gpu 5.8, worst 57.7 ms, over 50 ms 1 (issue 1) | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 1 frames, late 0, over 2 refreshes 1, longest 46.3ms/50.0 input=1.2 anim=0.8 draw=1.0 issue=2.5 swap=2.9 gpu=8.1
    RenderThread: ran 5 of 10 ms, waited for a core 0, slept 5
    the system says of late frames: app 1, composer 0, other 0 of 1
  side pane in x1: 44 frames, missed 16 (26.7 %), 2 in a row | avg wait 7.4, main 8.5 (input 0.0, anim 2.6, layout 0.1, draw 5.8), render 5.8, gpu 7.4, worst 51.6 ms, over 50 ms 1 (delay 1) | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 4, worst 4 %, pages made 0, again 16 | values worked out 1 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 15 frames, late 11, over 2 refreshes 3, longest 35.1ms/33.4 anim=15.6 draw=7.1 issue=6.0 gpu=5.5 [page.rows 4.0] [root.compose 2.2]
    2 in a row at 4 to 20 % of its way, ended by 48.1ms/41.7 delay=21.6 anim=4.4 draw=11.2 issue=6.1 gpu=4.3 [page.rows 13.1], after 48.6ms/33.3 delay=15.0 anim=9.7 draw=12.1 issue=6.9 gpu=4.3 [page.rows 6.9] [Lyrics.drawRow 0.3] [Lyrics.drawVertices 0.1]
    RenderThread: ran 251 of 503 ms, waited for a core 5, slept 247
    the system says of late frames: app 19, composer 6, other 0 of 44
over 50 ms in no movement:
  337.4ms/233.3 delay=246.8 anim=61.9 layout=15.2 draw=4.5 issue=5.1 gpu=3.8 [page.rows 38.4] [root.compose 22.9] [plateau.face 0.0], 310 ms after the window came
  205.2ms/91.7 delay=74.7 anim=48.4 draw=56.6 sync=0.6 issue=16.1 gpu=8.8 [stage 4.1] [page.wash 0.0] [page.rows 10.3] [root.compose 2.8] [plateau.face 0.0], 1735 ms after the window came
  197.4ms/66.7 delay=21.9 anim=24.8 draw=89.3 sync=0.5 issue=43.7 gpu=16.8 [Lyrics.drawRow 0.4] [Lyrics.drawVertices 0.1] [page.rows 70.8] [page.compose 4.6] [root.compose 1.6], 284751 ms after side pane in
  188.6ms/141.7 delay=119.3 anim=38.1 layout=6.8 draw=3.8 issue=10.4 gpu=10.0 [plateau.face 0.0] [page.wash 0.0] [stage 4.3] [stage.mirror 0.2] [page.rows 11.2] [root.compose 3.1], 1 ms after page.wash
  184.6ms/183.3 delay=115.8 anim=2.7 draw=1.0 issue=4.0 swap=12.0 gpu=24.1 [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.0] [page.rows 70.8] [page.compose 4.6] [root.compose 1.6], 284867 ms after side pane in
  154.6ms/66.7 delay=42.7 anim=15.1 draw=76.5 issue=15.5 gpu=4.5 [page.rows 63.8], 452 ms after the window came
  150.4ms/116.7 delay=93.5 anim=10.9 draw=21.8 issue=15.8 gpu=7.9 [page.rows 64.4], 552 ms after the window came
  146.3ms/100.0 delay=88.3 anim=7.2 draw=36.4 issue=9.7 gpu=4.4 [plateau.face 0.0] [page.rows 5.8] [root.compose 17.3], 402 ms after the window came
  121.4ms/41.7 delay=68.5 anim=23.2 draw=7.5 issue=10.3 swap=0.6 gpu=11.4 [plateau.face 0.0], 154848 ms after side pane in
  119.9ms/25.0 delay=34.9 anim=50.5 draw=12.4 issue=13.5 gpu=8.2 [plateau.face 0.0] [page.rows 0.4] [root.compose 1.4], 1660 ms after the window came
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 1 times, 1.6 s)
work put off while something moved: 2 times, 985 ms at most
lyrics drawing: captions drawn 1184 (reading the clock 1167), line layers now 9, lines rasterized 56 (82.6 MB)
lyrics rasters: 0.19 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  250 ms 65 ms after the window came, 64 stacks
    12x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    2x apply: PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw < PlayerWayKt$$ExternalSyntheticLambda7.invoke < PlayerScreenKt.$r8$lambda$B9ZEpH4GBt0BvUg8uaYUmxYoY7U (in Color.equals-impl0)
    2x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke < FrameKt.$r8$lambda$rnoqUKQDPMXIH4uIugUwkIxRjn4 (in Paint.nGetFontMetricsInt)
    2x layout: PartsKt.$r8$lambda$qFbnX9h7D_lvc-QEB7WF1toHpn4 < PartsKt$$ExternalSyntheticLambda7.invoke < FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY (in Paint.nGetRunCharacterAdvance)
  100 ms 453 ms after the window came, 27 stacks
    13x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda64.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in Paint.nGetRunCharacterAdvance)
    2x apply: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda45.invoke (in JobSupportKt.access$getEMPTY_ACTIVE$p)
    2x layout: FrameKt.rowsTimed$lambda$0$0 < FrameKt.$r8$lambda$Fad8fRku3UdJtNGhd_RsPxEGXhA < FrameKt$$ExternalSyntheticLambda1.invoke (in IntOffset.plus-qkQi6aY)
    2x other: InputEventSender.nativeInit < InputEventSender.<init> < InputMethodManager$ImeInputEventSender.<init> (in InputEventSender.nativeInit)
  91 ms 315 ms after the window came, 20 stacks
    1x compose: BrowseHostKt.BrowseHost_lTLRUEk$lambda$11$17$6$0$0$0 < BrowseHostKt.$r8$lambda$FwUSH4KKvNtntRHaTFdnSOnKVwo < BrowseHostKt$$ExternalSyntheticLambda21.invoke (in DynamicValueHolder.equals)
    1x compose: FrameKt.PageFrame-24LpK50 < UnifiedHomeKt.UnifiedHomePage < BrowseHostKt.BrowseHost_lTLRUEk$lambda$11$17$6$0$0$0$1 (in StaticValueHolder.equals)
    1x compose: CardsFrameKt.CardsFrame < BrowseHostKt.$r8$lambda$UlQyzbG8F0crJy3hQM5wvCb_ZPI < BrowseHostKt$$ExternalSyntheticLambda29.invoke (in ComposerChangeListWriter.realizeNodeMovementOperations)
    1x compose: SidePane.Panel$lambda$4$0 < SidePane.$r8$lambda$xFyvI4aNX3DEOC4rm__aI3nUdbs < SidePane$$ExternalSyntheticLambda10.invoke (in IntStack.push)
  51 ms in side pane out, at 36 to 67 % of its way, 12 stacks
    1x compose: ImagesKt.ArtPicture < ImagesKt.Art < UnifiedPickRowsKt.MixArt-ziNgDLE (in TransformOrigin$Companion.getCenter-SzJe1aQ)
    1x compose: ImagesKt.rememberPicture < ImagesKt.Art < PartsKt.CoverCard-DzVHIIc (in GapComposer.nextSlot)
    1x layout: HomeKt$RecentTilesLayout$1$1$2$1.$r8$lambda$24Y3AT8gOM8zaaREIN91jT7S1ac < HomeKt$RecentTilesLayout$1$1$2$1$$ExternalSyntheticLambda0.invoke < FrameKt.rowsTimed$lambda$0$0 (in NodeCoordinator.getPosition-nOcc-ac)
    1x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0$1 < PartsKt.$r8$lambda$K1An-NQyEZLQvaUpEIDxaAvnCkw < PartsKt$$ExternalSyntheticLambda79.invoke (in SnapshotStateObserver.ensureMap)
  44 ms in side pane out, at 67 to 83 % of its way, 9 stacks
    2x draw: TileNode.draw (in MutableScatterSet.addAll)
    1x compose: PartsKt.CoverCard-DzVHIIc < UnifiedPickRowsKt.MarkedCard-rAjV9yQ < UnifiedPickRowsKt.MixesRow_0vH8DBg$lambda$2$4 (in Color.box-impl)
    1x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda45.invoke (in MutableVector$MutableVectorList.get)
    1x layout: HomeKt$RecentTilesLayout$1$1$2$1.$r8$lambda$24Y3AT8gOM8zaaREIN91jT7S1ac < HomeKt$RecentTilesLayout$1$1$2$1$$ExternalSyntheticLambda0.invoke < FrameKt.rowsTimed$lambda$0$0 (in DelegatableNodeKt.pop)
  44 ms in side pane out, at 6 to 36 % of its way, 10 stacks
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke < FrameKt.$r8$lambda$rnoqUKQDPMXIH4uIugUwkIxRjn4 (in MeasurePassDelegate.requestLayoutIfCoordinatesAreUsedAndNotifyChildren)
    1x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0$1 < PartsKt.$r8$lambda$K1An-NQyEZLQvaUpEIDxaAvnCkw < PartsKt$$ExternalSyntheticLambda79.invoke (in RenderNode.nCreate)
    1x draw: AndroidParagraph.getTextPaint$androidx_compose_ui_ui_text < AndroidParagraph.paint-LG529CI < Paragraph.paint-LG529CI$default (in AndroidParagraph.getTextPaint$androidx_compose_ui_ui_text)
    1x draw: TileNode.draw (in BaseRecordingCanvas.nDrawText)
  38 ms in side pane in, 0 to 1 ms from its start, 9 stacks
    7x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x input: InputEventReceiver.nativeFinishInputEvent < InputEventReceiver.finishInputEvent < ViewRootImpl.finishInputEvent (in InputEventReceiver.nativeFinishInputEvent)
    1x other: InputEventReceiver.nativeConsumeBatchedInputEvents < InputEventReceiver.consumeBatchedInputEvents < ViewRootImpl.doConsumeBatchedInput (in InputEventReceiver.nativeConsumeBatchedInputEvents)
  53 ms 289436 ms after side pane in, 13 stacks
    12x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x waits for work: DisplayEventReceiver$VsyncEventData.copyFrom < Choreographer$FrameDisplayEventReceiver.onVsync < DisplayEventReceiver.dispatchVsync (in DisplayEventReceiver$VsyncEventData.copyFrom)
  41 ms 289806 ms after side pane in, 9 stacks
    3x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Message.obtain < Handler.getPostMessage < Handler.post (in Message.obtain)
    1x compose: TileGrowKt.GrownPage < BrowseHostKt.BrowseHost_lTLRUEk$lambda$11$17$6 < BrowseHostKt.$r8$lambda$UBwuIErt7ydsbegiR9QaqpcPB_o (in SlotReader.groupSize)
    1x apply: Modifier$Node.onDetach < Modifier$Node.runDetachLifecycle$androidx_compose_ui_ui < DelegatingNode.runDetachLifecycle$androidx_compose_ui_ui (in Modifier$Node.onDetach)
  40 ms 284877 ms after side pane in, 9 stacks
    9x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 7.3, 70.8, 713.7
  Lyrics.drawRow: 0.2, 5.7, 164.4
  root.compose: 2.1, 17.3, 59.6
  Lyrics.drawVertices: 0.0, 1.3, 44.3
  Lyrics.measure: 1.7, 15.2, 39.4
  stage: 0.2, 4.1, 14.5
  page.compose: 0.4, 4.6, 14.3
  stage.mirror: 0.1, 0.2, 1.6
  Lyrics.layerCache: 0.0, 0.3, 0.3
  plateau.face: 0.0, 0.1, 0.3
main-thread log off (Settings > Debug)

this start: first frame 0.59 s, home row 0.80 s, fresh row 0.90 s
last starts:
  12-29 14:14 first frame 0.45 s, home row 0.77 s, fresh row 0.93 s
  12-29 17:08 first frame 0.56 s, home row 0.96 s, fresh row 12.49 s
  12-29 20:08 first frame 1.84 s, home row 2.29 s, fresh row 7.08 s
  12-29 23:14 first frame 0.46 s, home row 0.94 s, fresh row 1.05 s
  12-29 23:26 first frame 0.59 s, home row 0.80 s, fresh row 0.90 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 1184 (reading the clock 1167), line layers now 9, lines rasterized 56 (82.6 MB)
lyrics rasters: 0.19 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 873x655 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pages: 0.0,0.0,872.7,654.5
pane: 0.0,662.5,872.7,1317.1
cover: 0.0,763.6,436.4,1200.0
plateau: 452.4,902.0,856.7,1132.0
strip: 452.4,1144.0,856.7,1200.0
clip box: 0.0,662.5,436.4,1317.1 (melt 12.0, plateau 16.0 from its edge)
sheet: -545.5,218.2,981.8,1745.5
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 1 of 1 songs' mirrors on the phone, 0 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 407 ms, film 10201 ms, 4539 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 162 ms, film 8984 ms, 3831 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 196 ms, film 9670 ms, 4661 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 165 frames
ok the player grew over 52 frames
info largest move of the pane in one frame 663dp
info music bar none → none
```

### PASS · player · round · player · cover
```
window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,654.5
cover: 0.0,101.1,436.4,537.5
plateau: 452.4,239.5,856.7,469.5
strip: 452.4,481.5,856.7,537.5
clip box: 0.0,0.0,436.4,654.5 (melt 12.0, plateau 16.0 from its edge)
sheet: -545.5,-444.4,981.8,1082.9
picture: shots/r2_cover.jpg
mirror seams: top: across 2.4, around 1.5, mirror texture 6.4; bottom: across 2.2, around 1.4, mirror texture 4.9; left: at the window's border; right: across 3.0, around 2.8, mirror texture 2.6
```

### PASS · player · round · player · lyrics
```
window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,654.5
cover: 0.0,0.0,436.4,436.4
plateau: 16.0,404.5,420.4,634.5
strip: 452.4,578.5,856.7,634.5
clip box: 0.0,0.0,436.4,654.5 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-545.5,981.8,981.8
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,654.5
cover: 0.0,0.0,436.4,436.4
plateau: 16.0,404.5,420.4,634.5
strip: 452.4,578.5,856.7,634.5
clip box: 0.0,0.0,436.4,654.5 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-545.5,981.8,981.8
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · player · queue
```
window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,654.5
cover: 0.0,0.0,436.4,436.4
plateau: 16.0,404.5,420.4,634.5
strip: 452.4,578.5,856.7,634.5
clip box: 0.0,0.0,436.4,654.5 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-545.5,981.8,981.8
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,654.5
cover: 0.0,0.0,436.4,436.4
plateau: 16.0,404.5,420.4,634.5
strip: 452.4,578.5,856.7,634.5
clip box: 0.0,0.0,436.4,654.5 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-545.5,981.8,981.8
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 0 s of 297 s
shuffle false, repeat OFF
output: remote of another Siren (TABLET)
from: PLAYLIST, up next 9 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 86, file true, key true, newer one waits false
  started again 0, rests 0, ready after 1453 ms, after a rest not yet
  listed: devices 2, of its name 1, usable 1 (Speaker)
  quality not known, said lossless 24 bit
  sound: 44100 Hz, 156 s came, breaks 0, told 0 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is not measured
  controls: play ok 23 ms, pause ok 87 ms, pause ok 69 ms, pause ok 84 ms, pause ok 83 ms; others: none; can pause seek seek_forward seek_backward skip_next skip_prev add_to_queue shuffle set_repeat; its volume 100
Connect (last 10): -336s answer no session | -173s answer Speaker/d987 playing=true | -87s other device followed over the link
media keys and session (last 10): -335s connected io.github.ihaival.siren.next | -335s connected io.github.ihaival.siren.next | -335s connected com.samsung.wearable.watch7plugin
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
play order: spotify > ytm (can't now) > local (can't now)
app queue: off
looked for on another source (last 10): none since the app started
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, paired: true, local network permission: true
looking on the Wi-Fi: true, found: 1
  TABLET app 26.1229.5 (playing) tells its Spotify quality: FLAC
remote of another Siren: true
sign-in handover: sent 0, taken 0
shown from SIREN TABLET, its quality: FLAC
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

### WARN · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
▶ to playing (last 20): none
page at rest (last 20): never
states (last 40): none
commands (last 40): none
Spotify answers (last 20): -336s no session playing=null -> no session: paused | -173s Speaker/d987 playing=true 173.7s -> merged (its Siren's word) | -166s Speaker/d987 playing=true 179.6s -> merged (its Siren's word)
hidden web pages now: open.spotify
new web pages held for a song start: 0
Widevine: not held
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/d987 (playing)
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
today: 401 requests, 45 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/1XpDYCrUJnvCo9Ez6yeMWh/top-tracks, /artists/2IUl3m1H1EQ7QfNbNWvgru/top-tracks, kind:/artists/*/top-tracks
today by kind:
  169  GET /me/player
  68  GET /me/player/devices
  55  PUT /me/player/play
  38  GET /me/player/queue
  18  PUT /me/player
  10  GET /me/following
  8  PUT /me/player/seek
  7  GET /me/player/recently-played
  6  GET /me/top/tracks
  6  GET /me/top/artists
  6  GET /playlists/*
  4  GET /me/playlists
  4  GET /me/albums
  1  GET /artists/*/top-tracks
  1  GET /artists/*
this run by kind:
  8  GET /me/player/devices
  3  GET /me/player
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
sections: HomeShortsSectionData: Album×5, Playlist×2, Playlist artistsets×1, Playlist format-shows-shuffle×1, Playlist inspiredby-mix×1; HomeGenericSectionData: Album×5, Playlist inspiredby-mix×2, Playlist topic-mix×1, Playlist release-radar×1; HomeGenericSectionData: Album×9; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist×9; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist editorial×3, Album×3, Artist×3; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Artist×1, Album×2, Playlist format-shows-shuffle×1; HomeGenericSectionData: Playlist discover-weekly×1, Playlist daily-mix×6, Playlist×1, Playlist release-radar×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, discover-weekly 37i9dQZEVXc, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI
the page's own queries: accountAttributes, browsePage, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, libraryV3, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, browsePage, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, libraryV3, profileAttributes
```

### PASS · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 450 with a clip, 1170 none
last question: none yet
last skipped: none
clip player: opens 1, errors 0, reopened 0, surface back 0
canvas now: clip 590x1280 pic 0,0,590,1280
canvas bands: 15 banded / 450 judged
  7AMGgAPFczs3wJgMqu6Eqi: top 26 / bottom 26 of 358 rows, 33 frames, edge wobble 4, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  7k5lX8I2ogkKCULOV7NuPb: top 43 / bottom 43 of 359 rows, 28 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 28/28]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  4oE7MyJhqSD3BaHRpNs8Nl: top 40 / bottom 67 of 359 rows, 32 frames, edge wobble 0, asym 7.5% [asked 202x360, got 202x359, read 32/32]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  4pF1O7IU0GBh2lz14O6UE3: top 93 / bottom 93 of 358 rows, 32 frames, edge wobble 0, asym 0.0% [asked 165x360, got 165x358, read 32/32]
  0qniD6tjpPcGN9imRrBWLg: top 44 / bottom 44 of 359 rows, 33 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 33/33]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  6SyvPeEmj4yBblsKIyiGqT: top 28 / bottom 28 of 359 rows, 32 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  2g6ZL3rolmHp260ai5aAwC: top 45 / bottom 44 of 359 rows, 30 frames, edge wobble 25, asym 0.3% [asked 202x360, got 202x359, read 30/30]
  75Yz67wlMsVyXTP3SlS2D9: top 78 / bottom 78 of 359 rows, 31 frames, edge wobble 12, asym 0.0% [asked 202x360, got 202x359, read 31/31]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  7pTwW5yCKRx6OkByY53jbz: top 30 / bottom 30 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  2Lz03NspvyxfiCjgdtpEVR: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  08mG3Y1vljYA6bvDt4Wqkj: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  5Ij88F5dK7yib1RoNA8wGV: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  535x8FTM99UR6ZhZN8BM4A: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  6SFTYQSczxhBNKR5bYjGMD: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  60nwK1iMgnFCznF6FiNfts: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  7lvZfms8Bh8QnThBmFTD7a: none: one side only (top 0 / bottom 99 of 359 rows, 27 frames, wobble 16) [asked 202x360, got 202x359, read 27/27]
  2XNMG5FlJvFSnn6PiHnvjk: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2E43WFS4rRc09za2r2GmZl: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  2bnpgJonsRAvHUTMiKkL0Z: none (33 frames) [asked 166x360, got 166x360, read 33/33]
  6NBgJwC9aeAX8zl5EMIfwA: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  走馬灯 / Vaundy: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  3Q54nMCZWAZnw0sxff9oVh: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  1oFqKeepmT5S8BCGqJl7Ar: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  6vCLIvOIabRk1XQfMb6RXi: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0MeIQlWZIDJeRlOgRuYJsU: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  6l9uVfPEhdfE50mTPgnE0W: none (32 frames) [asked 202x360, got 202x360, read 32/32]
  2j7ueHNFtJJksshzE9RuL9: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  75SixhsPWyRRmtqHeffiXr: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  1zB4vmk8tFRmM9UULNzbLB: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  72DgxjgUvTmbcUTSihVh34: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6pjEIAEvpZ9nl6Hjuyv3Mv: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3IDF7N86lrcWaJEt9C1gbS: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  73PjaJWkRvlTqGekbZ3rjZ: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2Ppbl9UwcKfc7yaVgkBTNd: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  419L5Vb2jXSEm19LH9IbmV: plain (first song)
  6Sj8igey2JUWN6HtmiADtq: plain (player shut)
clip changes:
  6Sj8igey2JUWN6HtmiADtq: no slide, came in as still, first frame still, clip's first picture -
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### PASS · spotify · home recent
```
seen 34 places (front spotify:playlist), app heard 20 songs, history asked 5 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 52123 KB (others 20682 KB)
artist releases: none yet
last artist times: none since the app started
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Vaundy — replica (SPOTIFY); stores in turn kr, us, jp; answer from us
  apple motion: album 1714599649, none: no video address on the album page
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
web player token: token read, ends in 65026 min
  song playing: web: no video, no notes
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 13 albums with a moving cover, 104 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: -
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: album 1714599649: no notes read; keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle}, containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(101)
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 3 albums with notes, 5 without; language ko; last skip: album 1714599649: none
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 89 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 78 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 43 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 114 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 10 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 34 ms (1882 KB/s, 15 times what it needs); past 1 MB: 524288 bytes in 26 ms (19692 KB/s, 162 times what it needs); three quarters in: HTTP 403 after 14 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 117 ms (4376 KB/s, 67 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 99 ms (5171 KB/s, 36 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 16 ms (4000 KB/s, 32 times what it needs); past 1 MB: 524288 bytes in 31 ms (16516 KB/s, 136 times what it needs); three quarters in: 65536 bytes in 83 ms (771 KB/s, 6 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 42 ms (1523 KB/s, 12 times what it needs); past 1 MB: 524288 bytes in 76 ms (6736 KB/s, 55 times what it needs); three quarters in: 65536 bytes in 39 ms (1641 KB/s, 13 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.qti.avc.decoder
c2.qti.vp9.decoder
```

### SKIP · youtube music · signed-in player (InnerTubeX)
```
songs: asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
PO tokens: minted 0
```

### WARN · youtube music · YouTube Music answers
```
youtube sign-in: taken by YouTube, renewed 0
  browse a page: HTTP 404, account not told, 1 KB, no parts, greyed 0, 123 ms
  browse a page: HTTP 200, account taken, 301 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicShelf 1 musicResponsiveListItem 1 musicThumbnail 45 musicResponsiveListItemFlexColumn 3 notificationAction 3 musicShelfDivider 1 musicCarouselShelf 5 musicCarouselShelfBasicHeader 5 musicTwoRowItem 43 thumbnail 43 menu 44 (+12 kinds), greyed 1, 318 ms
  browse a page: HTTP 200, account taken, 93 KB, twoColumnBrowseResults 1 sectionList 2 musicShelf 1 musicResponsiveListItem 1 musicResponsiveListItemFlexColumn 3 notificationAction 1 musicShelfDivider 1 musicCarouselShelf 1 musicCarouselShelfBasicHeader 1 musicTwoRowItem 10 thumbnail 10 musicThumbnail 13 menu 11 menuNavigationItem 55 (+9 kinds), greyed 1, 358 ms
  browse a page: HTTP 200, account taken, 148 KB, sectionList 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicTwoRowItem 24 thumbnail 24 musicThumbnail 25 menu 24 menuNavigationItem 90 menuServiceItem 28 notificationText 28 toggleMenuServiceItem 48 musicItemThumbnailOverlay 14 musicPlayButton 14, greyed 0, 367 ms
  next: HTTP 200, account taken, 38 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideo 3 menu 3 menuNavigationItem 12 menuServiceItem 15 notificationText 9 toggleMenuServiceItem 7 toggleButton 1 musicQueueHeader 1 (+9 kinds), greyed 0, 674 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 127 ms
  browse FEmusic_new_releases: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 110 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 100 ms
  browse FEmusic_explore: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 112 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 108 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 160 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 107 ms
```

### WARN · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.11만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2538만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 480회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 4만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
--- the same without the account ---
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.11만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2538만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 480회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 4만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Nasci_' / '프로필 • @SFFF-1990' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'moez' / '프로필 • @moez_imsomniac' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top ALBUM, songs 3, videos 0, artists 3, albums 3, playlists 4; plain: 1 card, shelves [], 13 rows (0 without an id); songs filter: 0 card, shelves [], 0 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-25s album pages for '呼吸のように': 6 albums answered, opened '呼吸のように' 1 rows, 1 to play ['呼吸のように' by 'Vaundy' 0s] | 'replica' 35 rows, 35 to play ['Audio 007' by 'Vaundy' 0s; 'ZERO' by 'Vaundy' 0s; '美電球' by 'Vaundy' 0s] | '偉生人' 1 rows, 1 to play ['偉生人' by 'Vaundy' 0s]
-25s want '呼吸のように' / 'Vaundy' 345s on 'replica': took SONG '呼吸のように' by 'Vaundy' 0s on '呼吸のように' (from its album's page)
```

### PASS · youtube music · start times: last songs
```
-362s warm-up: visitor id yes 314 ms, InnerTubeX built 5 ms
```

### PASS · youtube music · ordinary YouTube: official audio of 'BLOODY STREAM'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 520 ms
- 'BLOODY STREAM' by 'Coda - Topic' 262s, official
- 'BLOODY STREAM (instrumental)' by 'Coda - Topic' 261s, official
- 'BLOODY STREAM (JOJO BIZARRE'S ADVENTURE)' by 'Tuuh - Topic' 93s, official
taken: hmpJqJLsR48 'BLOODY STREAM' by 'Coda - Topic' 262s, official
InnerTubeX with a token: itag 251 Opus 138kbps 48kHz, 4208229 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 120 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 75 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 43 ms; past 1 MB: HTTP 403
```

### WARN · youtube music · ordinary YouTube: official audio of '唱'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 10 official, 607 ms
- '【Ado】 Show（唱）' by 'Ado' 190s
- '【LIVE映像】唱  日本武道館 2023.8.30【Ado】' by 'Ado' 204s
- 'Ado - Show [가사/발음/해석]' by '지구의 가사집 [J-POP]' 190s
```

### PASS · youtube music · ordinary YouTube: official audio of 'Ditto'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 577 ms
- 'Ditto' by 'NewJeans' 186s, official
- 'Ditto – 250 Remix' by 'NewJeans' 202s, official
- 'ETA' by 'NewJeans' 152s, official
taken: V6TEcoNUmc8 'Ditto' by 'NewJeans' 186s, official
InnerTubeX with a token: itag 251 Opus 148kbps 48kHz, 3203750 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 60 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 10 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 44 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · ordinary YouTube: a lyric video
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
InnerTubeX with a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 97 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 105 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 107 ms; past 1 MB: HTTP 403
```

### WARN · lyrics · now playing: what was found
```
Vaundy - 呼吸のように
```

### PASS · lyrics · providers: the playing song
```
Vaundy - 呼吸のように
Apple Music (lrc.red): 1
NetEase: 10
LRCLIB: 8
Kugou: 14
Genius: 1
best: Apple Music (lrc.red) · VAUNDY - 呼吸のように (345 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (105 ms)
lyrics-api.binimum.org 200, 1 results (444 ms)
```

### INFO · lyric video reading · recent readings
```
12-29 22:16 · auto · SawanoHiroyuki[nZk], ななみ - Next 2 U -eUC- · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
12-29 21:06 · auto · Romantic Mode - DREAMS · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
12-29 20:40 · auto · Hiroko Moriguchi - ETERNAL WIND～Hohoemi wa Hikaru-Kaze no Naka～ · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
12-29 20:14 · auto · Megumi Shiina - Itsuka Sora ni Todoite · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
12-29 17:43 · auto · Hitsujibungaku - Burning · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
```

### PASS · lyric video reading · models
```
ocr_det_v3.onnx: 2429873 bytes, SHA-256 as pinned
ocr_rec_ko_v5.onnx: 13401252 bytes, SHA-256 as pinned
ocr_rec_ko_v5_dict.txt: 47451 bytes, SHA-256 as pinned
```

### PASS · lyric video reading · YouTube search: a known song
```
[YOASOBI]「밤을 달리다/夜に駆ける」한국어 자막 (278 s)
「끝내고 싶어」라고 말하니, 네가 처음으로 웃었어: YOASOBI - 밤을 달리다(夜に駆ける) [가사/발음/한글 자막] (260 s)
YOASOBI「밤을 달리다」 Official Music Video (276 s)
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
요아소비 - 밤을 달리다(夜に駆ける) [가사/발음/해석] (259 s)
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

### PASS · transitions · 1. portrait: player · cover
```
window 655x873 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,654.5,872.7
cover: 59.9,38.0,594.6,572.7
plateau: 59.9,572.7,594.6,772.7
strip: 59.9,784.7,594.6,856.7
sheet: -608.5,-630.5,1263.1,1241.2
Canvas: clip 590x1280, shown 1.00
picture: shots/t1_cover.jpg
mirror seams: top: across 0.2, around 0.2, mirror texture 36.2; bottom: under the plateau; left: across 0.2, around 0.4, mirror texture 20.7; right: across 0.2, around 0.3, mirror texture 40.8
```

### PASS · transitions · 1. portrait: player · lyrics
```
window 655x873 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,654.5,872.7
cover: 28.0,50.0,92.0,114.0
plateau: 59.9,656.7,594.6,856.7
sheet: -52.0,-30.0,172.0,194.0
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. landscape: player · cover
```
window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,654.5
cover: 0.0,101.1,436.4,537.5
plateau: 452.4,239.5,856.7,469.5
strip: 452.4,481.5,856.7,537.5
clip box: 0.0,0.0,436.4,654.5 (melt 12.0, plateau 16.0 from its edge)
sheet: -545.5,-444.4,981.8,1082.9
Canvas: clip 590x1280, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 0.4, around 0.2, mirror texture 45.5; bottom: across 0.1, around 0.1, mirror texture 6.3; left: at the window's border; right: across 1.1, around 1.4, mirror texture 14.7
```

### PASS · transitions · 2. landscape: player · lyrics
```
window 873x655 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,654.5
cover: 0.0,0.0,436.4,436.4
plateau: 16.0,404.5,420.4,634.5
strip: 452.4,578.5,856.7,634.5
clip box: 0.0,0.0,436.4,654.5 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-545.5,981.8,981.8
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. folded: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,62.2,391.1,453.3
plateau: 8.0,622.0,383.1,842.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-426.7,880.0,942.2
Canvas: clip 590x1280, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 0.7, around 0.3, mirror texture 15.2; bottom: across 0.4, around 0.3, mirror texture 18.7; left: at the window's border; right: at the window's border
```

### PASS · transitions · 3. folded: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,706.0,383.1,926.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 5. landscape: player · cover
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=38.383835, right=0.0)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,113.1,895.3,309.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t5_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 2.4, around 2.2, mirror texture 2.8
```

### PASS · transitions · 5. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=38.383835, right=0.0)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 16.0,321.1,391.1,374.8
strip: 423.1,321.1,944.0,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau -375.1 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t5_lyrics.jpg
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
Canvas: clip 590x1280, shown 1.00
picture: shots/t8_cover.jpg
mirror seams: top: across 0.6, around 0.3, mirror texture 16.0; bottom: across 0.3, around 0.3, mirror texture 17.9; left: at the window's border; right: at the window's border
```

### PASS · transitions · 8. whole screen: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,706.0,383.1,926.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t8_lyrics.jpg
```
