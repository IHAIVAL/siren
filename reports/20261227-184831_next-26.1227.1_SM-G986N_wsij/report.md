# Siren Next self test 26.1227.1 · SM-G986N
2026-12-27 18:46:35 GMT+09:00, 112 s

**1 fail · 4 warn · 49 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1227.1 · SM-G986N · Android 13 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-27 10:02:22 killed by signal |  |
| INFO | device | speed | slow frames 52.1% of 8690, frame ms p50 16.5 / p95 45.5 / p99 70.5 (120 Hz) · start: first frame 0.51 s, home row 1.02 s, fresh row 1.20 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 384x853 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 1 photo crops of 1 photos (0.7 MB), 0 songs, 1 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - |  |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 134 ms, film 4926 ms, 1359 KB, 1080x970, OMX.qcom.video.encoder.avc | 8311 |
| PASS | player | song share film: the playing song with its clip | 1080x1920 -> 1080x1920, 14672 ms long, picture 102 ms, film 4334 ms, 12122 KB, OMX.qcom.video.encoder.avc | 4438 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 174 frames · ok the player grew over 52 frames |  |
| PASS | player | round · player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | remote of another Siren (PC), up next 4 |  |
| INFO | playback | unified mode | spotify, queue: off, same songs kept: 2 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 2, remote |  |
| INFO | playback | Siren on the watch | inside: build 216, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 517 ms, stalls 0, other Siren players: Speaker/506b (playing), Speaker/82db, Computer/f193 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 100 today (12 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 86 |
| PASS | spotify | player state (/me/player) | answered | 318 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 282 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 243 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1122 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 21, played again 0, put forward 21 | 467 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 411 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 357 ms, open in 236 ms, 29 s long | 593 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 96 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=2.8 meanErr=327ms snaps=226 |  |
| PASS | spotify | home recent | seen 7 places (front spotify:album), app heard 17 songs, history asked 5 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 12 ms, songs 31 ms, page 924 ms, web motion 9 ms, photo 27 ms) | 2023 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (50 results); web: no album id; kept 1 | 1645 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 1 | 1695 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 920 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 552 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 27 ms (18962 KB/s, 156 times what it needs) | 798 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 8192x4320 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed out: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 531 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | search answer: rows as they came | signed out: 0 song rows of 'BLOODY STREAM Coda'; last search: top ARTIST, songs 3, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [] | 1137 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | no song started since the app started |  |
| PASS | lyrics | now playing: what was found | Web · Apple Music (lrc.red): 70 lines synced, 65 translated |  |
| PASS | lyrics | providers: the playing song | 5 providers, 47 candidates | 5376 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 424 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 72 |
| PASS | lyric video reading | YouTube search: a known song | 20 results, 17 lyric videos | 943 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1548 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 602 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 51 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2580 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 439 |
| PASS | transitions | 1. landscape | 853x384dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 384x853dp, kept |  |
| FAIL | transitions | 2. portrait: player · cover | the cover did not come up: open + song info |  |
| PASS | transitions | 2. portrait: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen | 384x435dp, kept |  |
| PASS | transitions | 3. split screen: player · cover | window 384x436 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 3. split screen: player · lyrics | window 384x436 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 384x853dp, kept |  |
| PASS | transitions | 4. whole screen: player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 4. whole screen: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1227.1 (code 216, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren 72 KB, AwOriginVisitLoggerPrefs 1 KB, car 1 KB, now_playing_widget 0 KB
same songs written down: 2 pairs
on-device sound (core): nothing played yet
device: samsung SM-G986N (y2q), Android 13 / API 33, One UI 5.1
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 384x853dp, density 2.8125, refresh 120 Hz, screen corners 24.2dp
battery saver: false
network: Wi-Fi
playing: King Gnu - AIZO (SPOTIFY, 215 s, playing)
```

### INFO · device · home screen widgets
```
density 2.8125, screen 384x827dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
12-27 10:02:22 · killed by signal · importance 400 · 455 MB · went to sleep (test app, not used)
12-27 10:02:22 · other (system) · importance 300 · 341 MB · isolated not needed
12-26 20:30:03 · killed by signal · importance 400 · 340 MB · went to sleep (test app, not used)
12-26 20:30:03 · other (system) · importance 300 · 377 MB · isolated not needed
12-26 13:26:56 · killed by signal · importance 400 · 254 MB · went to sleep (test app, not used)
```

### INFO · device · speed
```
slow frames 52.1% of 8690, frame ms p50 16.5 / p95 45.5 / p99 70.5 (120 Hz)
phone: thermal none; battery 26.9 → 27.9 °C; power saving off; app started 313 s ago
memory: graphics 40 MB, free 4.0 GB → graphics 40 MB, free 3.5 GB; most graphics 63 MB
as it stands: window 384 x 853 dp, phone; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 26/26/32/28/26 sp; spotify plays on siren; lyrics 70 lines, by the word, translated 65, pronunciation 65; clip 1080 x 1920
behind the pages: colour, 100 %
recorded over 312 s, 5 not measured
slow frames, avg ms: delay=4.7 anim=1.7 draw=1.4 sync=0.4 issue=8.5 swap=1.3 gpu=9.0 total=30.0
movements (missed: refreshes without a frame; late: past the deadline):
  page out of its tile x2: 124 frames, missed 3 (2.4 %), 2 in a row | avg wait 0.9, main 1.2 (input 0.0, anim 1.0, layout 0.1, draw 0.2), render 3.3, gpu 5.0, worst 47.0 ms, over 50 ms 0 | tap to start median 53, worst 87 ms, at the limit 0, first shown at median 1, worst 9 %, pages made 2, again 2 | line pictures 0, blurs 0 | web at work in 61 | 0.5 s after: 5 frames, late 4, over 2 refreshes 4, longest 39.6ms/16.6 delay=3.2 anim=0.6 issue=5.3 swap=11.8 gpu=24.3
    2 in a row at 0 to 9 % of its way, ended by 42.7ms/16.6 delay=24.6 anim=2.7 issue=9.9 swap=0.6 gpu=1.9, after 47.0ms/16.6 anim=2.6 draw=0.6 sync=0.7 issue=31.6 swap=0.5 gpu=11.0 [page.compose 0.0] [root.compose 0.0]
    RenderThread: ran 323 of 1037 ms, waited for a core 35, slept 680
  page into its tile x2: 123 frames, missed 3 (2.4 %), 1 in a row | avg wait 1.0, main 1.0 (input 0.0, anim 0.8, layout 0.0, draw 0.1), render 2.6, gpu 5.0, worst 37.8 ms, over 50 ms 0 | tap to start median 30, worst 36 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 0 a frame, player composed 1 | line pictures 0, blurs 0 | web at work in 61 | 0.5 s after: 47 frames, late 28, over 2 refreshes 30, longest 26.7ms/16.6 delay=10.1 anim=1.8 draw=0.5 issue=6.2 swap=0.6 gpu=7.5
    1 in a row at 1 to 9 % of its way, ended by 13.9ms/16.6 delay=8.8 anim=0.6 issue=1.3 gpu=2.3, after 24.9ms/16.6 delay=8.1 anim=1.0 issue=1.3 swap=12.6 gpu=13.9
    RenderThread: ran 350 of 1046 ms, waited for a core 43, slept 653
  player drawn ahead x2: 6 frames, missed 10 (62.5 %), 10 in a row | avg wait 16.3, main 1.7 (input 0.0, anim 0.9, layout 0.1, draw 0.7), render 26.8, gpu 7.2, worst 128.0 ms, over 50 ms 3 (issue 2, delay 1) | line pictures 0, blurs 0 | web at work in 3 | 0.5 s after: 4 frames, late 4, over 2 refreshes 4, longest 58.3ms/16.6 delay=13.6 anim=0.8 issue=17.2 swap=0.6 gpu=7.9
    10 in a row 12 to 103 ms from its start, ended by 128.0ms/16.6 delay=87.3 anim=2.1 draw=1.0 issue=18.3 swap=0.8 gpu=7.8, after 104.3ms/16.6 delay=0.6 draw=0.7 issue=96.5 swap=0.8 gpu=5.6
    RenderThread: ran 110 of 128 ms, waited for a core 2, slept 15
  player open x2: 88 frames, missed 37 (29.6 %), 6 in a row | avg wait 6.5, main 3.9 (input 0.0, anim 2.2, layout 0.1, draw 1.6), render 9.2, gpu 9.1, worst 99.2 ms, over 50 ms 10 (delay 5, issue 3, anim 1, swap/gpu 1) | tap to start median 12, worst 30 ms, at the limit 0, first shown at median 1, worst 9 %, pages made 0, again 0 | values worked out 13 a frame, player composed 5 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 114 frames, late 55, over 2 refreshes 55, longest 40.4ms/16.6 delay=21.5 issue=2.0 swap=4.3 gpu=10.7
    6 in a row at 20 to 59 % of its way, ended by 74.3ms/16.6 delay=52.7 anim=1.9 draw=1.4 issue=9.5 swap=0.6 gpu=6.7 [stage 0.5] [stage.mirror 0.0], after 99.2ms/16.6 delay=18.1 anim=7.7 draw=2.8 issue=58.0 swap=0.8 gpu=6.5
    RenderThread: ran 734 of 1032 ms, waited for a core 47, slept 251
  player held ready x5: 10 frames, missed 0 (0.0 %), 0 in a row | avg wait 5.2, main 3.1 (input 0.1, anim 1.4, layout 0.1, draw 1.4), render 9.2, gpu 6.8, worst 49.5 ms, over 50 ms 0 | line pictures 2, blurs 0 | web at work in 6 | 0.5 s after: 120 frames, late 60, over 2 refreshes 60, longest 98.0ms/16.6 delay=48.8 anim=11.0 draw=1.4 issue=26.6 swap=1.7 gpu=2.8 [Lyrics.prefetchTexture 0.0]
    RenderThread: ran 50 of 87 ms, waited for a core 8, slept 29
  player by finger x2: 32 frames, missed 7 (17.9 %), 1 in a row | avg wait 5.6, main 5.6 (input 0.2, anim 3.0, layout 0.2, draw 2.3), render 6.3, gpu 7.2, worst 42.9 ms, over 50 ms 0 | values worked out 4 a frame, player composed 0 | line pictures 3, blurs 0 | web at work in 32 | 0.5 s after: 0 frames
    1 in a row 17 to 34 ms from its start, ended by 42.2ms/16.6 delay=10.6 input=1.2 anim=2.5 draw=1.7 issue=8.2 swap=1.1 gpu=10.6 [stage 0.1] [stage.mirror 0.0], after 40.9ms/16.6 delay=8.0 input=0.5 anim=2.4 draw=1.8 issue=12.6 gpu=9.8 [stage 0.1] [stage.mirror 0.0]
    RenderThread: ran 75 of 117 ms, waited for a core 13, slept 29
  player close x2: 102 frames, missed 14 (12.1 %), 2 in a row | avg wait 3.3, main 4.8 (input 0.0, anim 2.5, layout 0.1, draw 2.2), render 5.3, gpu 4.4, worst 48.6 ms, over 50 ms 0 | values worked out 13 a frame, player composed 3 | line pictures 12, blurs 0 | web at work in 102 | 0.5 s after: 66 frames, late 6, over 2 refreshes 5, longest 34.7ms/16.6 delay=0.5 anim=6.4 draw=3.3 issue=6.4 swap=0.8 gpu=11.0 [root.compose 0.2]
    2 in a row at 100 to 100 % of its way, ended by 46.5ms/16.6 delay=19.7 anim=13.3 draw=3.4 sync=1.4 issue=3.2 swap=1.5 gpu=5.1 [stage 1.0] [stage.mirror 0.2], after 28.7ms/16.6 delay=7.3 anim=5.6 draw=2.8 sync=3.3 issue=4.7 swap=0.7 gpu=4.7 [stage 0.1]
    RenderThread: ran 549 of 968 ms, waited for a core 64, slept 355
    before it: stood 16018 ms, by finger, pages under it made | stood 29442 ms, by finger, pages under it made
    after it: 3 page effects started, the last 520 ms after it | 14 page effects started, the last 586 ms after it
over 50 ms in no movement:
  414.2ms/16.6 delay=295.5 anim=39.6 layout=20.9 draw=5.0 sync=0.6 issue=41.0 swap=2.3 gpu=11.6 [page.rows 15.6] [root.compose 3.1] [plateau.face 0.0], 453 ms after the window came
  205.2ms/16.6 delay=29.0 anim=3.8 draw=26.4 sync=0.8 issue=135.0 gpu=6.0 [page.rows 22.6], 569 ms after the window came
  194.7ms/16.6 delay=52.1 anim=2.4 draw=13.6 issue=21.6 swap=0.5 gpu=6.6 [page.rows 22.6], 627 ms after the window came
  185.1ms/16.6 delay=61.5 anim=7.5 draw=1.2 sync=1.1 issue=61.3 swap=3.6 gpu=6.6 [plateau.face 0.0] [page.wash 0.0] [Lyrics.measure 6.3], 53 ms after page.wash
  168.9ms/16.6 delay=114.0 anim=6.1 draw=1.9 issue=31.2 gpu=6.7, 744 ms after the window came
  163.4ms/16.6 delay=61.6 anim=2.7 draw=1.3 issue=40.7 swap=4.4 gpu=6.5 [Lyrics.measure 0.4] [plateau.face 0.0] [page.wash 0.0], 54 ms after page.wash
  152.4ms/16.6 delay=27.7 anim=2.7 draw=7.3 issue=55.3 swap=2.6 gpu=6.4 [Lyrics.measure 6.3] [plateau.face 0.0] [page.wash 0.0], 25 ms after page.wash
  151.6ms/16.6 delay=58.1 anim=5.1 draw=1.2 issue=46.7 swap=5.0 gpu=8.9 [plateau.face 0.0] [page.wash 0.0] [stage 0.1] [stage.mirror 0.0], 34 ms after page.wash
  149.8ms/16.6 delay=69.7 anim=2.2 draw=1.0 issue=37.7 swap=2.1 gpu=5.7 [plateau.face 0.0] [page.rows 0.8] [root.compose 0.7], 528 ms after the window came
  149.4ms/16.6 delay=31.0 anim=9.4 draw=2.2 issue=53.7 swap=2.2 gpu=14.1, 27 ms after page.wash
left out now: nothing
hidden web pages: google search, open.spotify (open.spotify at work 9 times, 3.7 s)
work put off while something moved: 45 times, 3000 ms at most
player standing, face off: 4604 frames, mean 23.2 ms (ui 2.0, render 6.9, gpu 7.8), late 47.4 %, late with a hidden web page at work 1664
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 20, lines rasterized 164 (159.4 MB)
lyrics rasters: 0.52 lines / s, evicted before drawn 0; poured backgrounds blurred 8, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  299 ms 159 ms after the window came, 64 stacks
    44x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    2x compose: StripKt.NowStrip < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$126$4$BlockPart < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$126$4$281 (in Paint.nGetFontMetricsInt)
    2x compose: PagesKt.$r8$lambda$XQNRS7qdMKkYk7u7n8NqSC6TLmU < PagesKt$$ExternalSyntheticLambda25.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in PagesKt.$r8$lambda$XQNRS7qdMKkYk7u7n8NqSC6TLmU)
    2x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in Paint.nGetRunAdvance)
  176 ms 960 ms after the window came, 46 stacks
    25x waits for work: MediaDrm.isCryptoSchemeSupportedNative < MediaDrm.isCryptoSchemeSupported < MediaDrmBridge.k (in MediaDrm.isCryptoSchemeSupportedNative)
    19x waits for work: MediaDrm.getPropertyString < MediaDrmBridge.g < MediaDrmBridge.getVersion (in MediaDrm.getPropertyString)
    1x waits for work: MediaDrm.native_setup < MediaDrm.<init> < MediaDrmBridge.<init> (in MediaDrm.native_setup)
    1x waits for work: MediaDrm.native_release < MediaDrm.release < MediaDrm.close (in MediaDrm.native_release)
  159 ms 0 ms after the window came, 43 stacks
    29x other: SpotifyWebDevice$KeepAliveWebView.<init> < SpotifyWebDevice.make < SpotifyWebDevice.start (in BinderProxy.transactNative)
    4x other: SpotifyWebDevice.make < SpotifyWebDevice.start < MainActivity.startDevice (in AwContents.b)
    2x waits for work: MessageQueue.nativePollOnce < MessageQueue.next < Looper.loopOnce (in MessageQueue.nativePollOnce)
    1x other: Nearby.watchWifi < Nearby.look < Link$Shell.look (in BinderProxy.transactNative)
  33 ms in page out of its tile, at 0 to 16 % of its way, 7 stacks
    5x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.next < Looper.loopOnce (in MessageQueue.nativePollOnce)
    1x other: CancellableContinuationImpl.getParentHandle < CancellableContinuationImpl.detachChild$kotlinx_coroutines_core < CancellableContinuationImpl.detachChildIfNonReusable (in Class.isAssignableFrom)
  96 ms in player drawn ahead, 13 to 109 ms from its start, 25 stacks
    23x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Choreographer.doCallbacks < Choreographer.doFrame < Choreographer$FrameDisplayEventReceiver.run (in Choreographer.doCallbacks)
    1x compose: PlayerScreenKt.PlayerScreen$lambda$121$19 < PlayerScreenKt.$r8$lambda$UuKj4kqOlD5ELMxb9f__VZ6DExI < PlayerScreenKt$$ExternalSyntheticLambda316.invoke (in GapComposer.startRestartGroup)
  58 ms in player open, at 23 to 62 % of its way, 14 stacks
    14x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  35 ms in player open, at 99 to 100 % of its way, 7 stacks
    3x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: StateChange.equals < CoreStateKt.changeFrom < PlayerStore.update (in StateChange.equals)
    1x coroutine: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.ffi_siren_ffi_rustbuffer_alloc (in HashMap.getNode)
    1x coroutine: UniffiLib.uniffi_siren_ffi_fn_func_apple_norm < Siren_ffiKt.appleNorm < ArtistArt.norm (in Cleaner.add)
  100 ms 540 ms after player open, 21 stacks
    12x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: UniffiRustCallStatus.<init> < UniffiLib.uniffi_siren_ffi_fn_method_spotifyplayer_page_state < SpotifyPlayer.pageState (in Native.malloc)
    1x other: UniffiLib.uniffi_siren_ffi_fn_method_spotifyplayer_page_state < SpotifyPlayer.pageState < SpotifyPlayback.onSdkState (in Native.setLong)
    1x other: UniffiLib.uniffi_siren_ffi_fn_func_apple_norm < Siren_ffiKt.appleNorm < ArtistArt.norm (in Class.getDeclaredConstructorsInternal)
  62 ms 846 ms after player open, 10 stacks
    2x other: UniffiLib.ffi_siren_ffi_rustbuffer_alloc < RustBuffer$Companion.alloc-VKZWuLQ$next < FfiConverterString.lower (in Field.set)
    2x other: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.uniffi_siren_ffi_fn_func_artist_title (in Cleaner.add)
    1x other: UniffiLib.ffi_siren_ffi_rustbuffer_alloc < RustBuffer$Companion.alloc-VKZWuLQ$next < FfiConverter.lowerIntoRustBuffer (in Structure.calculateSize)
    1x other: RustBuffer$ByValue.<init> < UniffiLib.uniffi_siren_ffi_fn_func_apple_norm < Siren_ffiKt.appleNorm (in RustBuffer$ByValue.<init>)
  74 ms 448 ms after player held ready, 14 stacks
    3x other: UniffiLib.uniffi_siren_ffi_fn_func_artist_title < Siren_ffiKt.artistTitle < ArtistArt.title (in Field.set)
    2x other: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.ffi_siren_ffi_rustbuffer_alloc (in Memory.<init>)
    2x other: UniffiLib.uniffi_siren_ffi_fn_func_apple_norm < Siren_ffiKt.appleNorm < ArtistArt.norm (in UniffiLib.uniffi_siren_ffi_fn_func_apple_norm)
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  66 ms 231 ms after player held ready, 13 stacks
    10x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: DisplayEventReceiver.nativeScheduleVsync < DisplayEventReceiver.scheduleVsync < Choreographer.scheduleVsyncLocked (in DisplayEventReceiver.nativeScheduleVsync)
    1x compose: PlayerWayKt.Own < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$126$4$BarShade < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$126$4$StagePart (in ArrayList.remove)
    1x apply: PlayerScreenKt.PlayerScreen$lambda$121$44$0 < PlayerScreenKt.$r8$lambda$ti6VcjBktuCxD2Z6LvuYnuf-X1k < PlayerScreenKt$$ExternalSyntheticLambda320.invoke (in ArrayList$Itr.next)
  65 ms 144 ms after player held ready, 11 stacks
    2x other: UniffiLib.ffi_siren_ffi_rustbuffer_alloc < RustBuffer$Companion.alloc-VKZWuLQ$next < FfiConverterString.lower (in Class.getDeclaredConstructorsInternal)
    1x other: UniffiRustCallStatusBuffer.get < Siren_ffiKt.artistTitle < ArtistArt.title (in ThreadLocal$ThreadLocalMap.getEntryAfterMiss)
    1x other: UniffiLib.uniffi_siren_ffi_fn_func_apple_norm < Siren_ffiKt.appleNorm < ArtistArt.norm (in UniffiLib.uniffi_siren_ffi_fn_func_apple_norm)
    1x other: UniffiLib.uniffi_siren_ffi_fn_func_artist_title < Siren_ffiKt.artistTitle < ArtistArt.title (in UniffiLib.uniffi_siren_ffi_fn_func_artist_title)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 1.4, 22.6, 365.8
  Lyrics.measure: 1.5, 16.4, 147.1
  stage: 0.2, 3.6, 57.3
  Lyrics.drawRow: 0.1, 1.1, 36.8
  page.compose: 0.2, 5.4, 25.9
  root.compose: 0.2, 2.4, 17.5
  Lyrics.drawVertices: 0.0, 0.3, 14.1
  stage.mirror: 0.0, 0.3, 5.2
  Lyrics.prefetchTexture: 0.0, 0.6, 0.6
  canvas.ambient: 0.0, 0.1, 0.4
main-thread log off (Settings > Debug)

this start: first frame 0.51 s, home row 1.02 s, fresh row 1.20 s
last starts:
  12-26 13:01 first frame -, home row 1.94 s, fresh row 2.38 s
  12-26 13:23 first frame -, home row 2.04 s, fresh row 2.04 s
  12-26 20:00 first frame 0.61 s, home row 1.07 s, fresh row 2.01 s
  12-27 09:35 first frame 0.53 s, home row 1.05 s, fresh row 2.00 s
  12-27 18:41 first frame 0.51 s, home row 1.02 s, fresh row 1.20 s
```

### INFO · device · lyrics page frames
```
player standing, face off: 4604 frames, mean 23.2 ms (ui 2.0, render 6.9, gpu 7.8), late 47.4 %, late with a hidden web page at work 1664
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 20, lines rasterized 164 (159.4 MB)
lyrics rasters: 0.52 lines / s, evicted before drawn 0; poured backgrounds blurred 8, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 384x853 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pages: 0.0,0.0,384.0,853.3
pane: 0.0,861.3,384.0,1714.7
cover: 0.0,887.3,384.0,1271.3
plateau: 8.0,1376.7,376.0,1596.7
strip: 8.0,1626.7,376.0,1698.7
sheet: -480.0,407.3,864.0,1751.3
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 1 of 1 songs' mirrors on the phone, 11 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 157 ms, film 1848 ms, 1077 KB, 1080x1800, OMX.qcom.video.encoder.avc
page: 278 frames, parts 82 ms, film 1162 ms, 590 KB, 1080x940, OMX.qcom.video.encoder.avc
with sound, glass: 278 frames, parts 134 ms, film 4926 ms, 1359 KB, 1080x970, OMX.qcom.video.encoder.avc
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 174 frames
ok the player grew over 52 frames
info largest move of the pane in one frame 879dp
info music bar 64–320dp → 64–320dp
```

### PASS · player · round · player · cover
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,515.3,376.0,735.3
strip: 8.0,765.3,376.0,837.3
sheet: -480.0,-454.0,864.0,890.0
Canvas: clip 1080x1920, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.3, around 0.3, mirror texture 16.1; bottom: across 0.7, around 0.7, mirror texture 49.0; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,599.3,376.0,819.3
sheet: -52.0,-42.0,172.0,182.0
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,611.3,376.0,831.3
sheet: -52.0,-42.0,172.0,182.0
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · player · queue
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,0.0,384.0,384.0
plateau: 8.0,121.1,376.0,265.1
strip: 8.0,273.1,376.0,345.1
sheet: -480.0,-480.0,864.0,864.0
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,0.0,384.0,384.0
plateau: 8.0,121.1,376.0,265.1
strip: 8.0,273.1,376.0,345.1
sheet: -480.0,-480.0,864.0,864.0
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 51 s of 215 s
shuffle false, repeat OFF
output: remote of another Siren (PC)
from: ALBUM, up next 4 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -334s test app awake: opened | -334s answer Speaker/82db playing=false | -272s answer this phone playing=true | -266s answer Speaker/506b playing=true | -191s answer Computer/f193 playing=true | -8s answer Speaker/506b playing=true
media keys and session (last 10): -274s connected io.github.ihaival.siren.next | -274s connected io.github.ihaival.siren.next
output switching: not on this Android; plays to speaker
output picks (last 10): none
signal path:
  song: away, format not known
  played by: none
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 5 of 15, -30.0 dB
  Siren: not known
  wired lossless: off
  Android opened: not known
  phone's general output: 48000 Hz
  goes to: this_phone
  without the mixer: nothing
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
looking on the Wi-Fi: true, found: 2
  FOLDABLE app 26.1227.1 (playing)
  PC app 26.1227.1 (playing) tells its Spotify quality: FLAC
remote of another Siren: true
shown from SIREN PC, its quality: FLAC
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
  io.github.ihaival.siren.next: empty list (not on the list)
car connected: false, Android Auto says: nothing
lists read (last 12): none
lyric line in the car: off
pictures handed over: 0, refused or not read: 0
in-app Spotify player without a window: allowed, last: never made
```

### WARN · playback · in-app player
```
page heartbeat: last 244s ago (only while a song plays), worst stand-still 517ms, stalls over 1000ms: 0
heartbeats: -324s max gap 352ms [web: open.spotify] | -314s max gap 253ms [web: open.spotify] | -264s max gap 517ms [web: google search, open.spotify] | -254s max gap 381ms [web: google search, open.spotify] | -244s max gap 342ms [web: open.spotify]
▶ to playing (last 20): -274s 187 ms (page awake, nothing played on it yet)
page at rest (last 20): never
states (last 40): -274s playing 0.0s 7z4L [web: open.spotify] | -274s playing 0.0s 7z4L [web: open.spotify] | -273s playing 0.0s 7z4L [web: open.spotify] | -273s playing 0.0s 7z4L [web: open.spotify] | -272s playing 0.0s 7z4L [web: open.spotify] | -272s playing 0.0s 7z4L [web: open.spotify] | -272s playing 0.0s 7z4L [web: open.spotify] | -272s playing 0.0s 7z4L [web: open.spotify] | -271s playing 0.6s 7z4L [web: open.spotify] | -270s playing 1.1s 7z4L [web: open.spotify] | -270s playing 1.1s 7z4L [web: open.spotify] | -267s paused 4.1s 7z4L [web: google search, open.spotify] | -267s paused 4.1s 7z4L [web: google search, open.spotify]
commands (last 40): -333s connect() by Handler.handleCallback:942 [web: open.spotify] | -332s activateElement() by Handler.handleCallback:942 [web: open.spotify] | -275s sirenRestoreVol() by SpotifyPlayback.pageSwitch-aPcrCvc:316 [web: open.spotify] | -271s sirenAsk() by SpotifyPlayback.pageAsk:321 [web: open.spotify] | -267s pause() by SpotifyPlayback.pageToggle:312 [web: google search, open.spotify] | -267s pause() by SpotifyPlayback.pageToggle:312 [web: google search, open.spotify]
Spotify answers (last 20): -334s Speaker/82db playing=false 0.0s -> merged | -272s this phone playing=true 0.2s -> merged | -266s Speaker/506b playing=true 6.9s -> merged | -244s Speaker/506b playing=true 29.2s -> merged | -191s Computer/f193 playing=true 80.1s -> merged | -154s Computer/f193 playing=true 117.3s -> merged | -67s Computer/f193 playing=true 2.8s -> merged | -8s Speaker/506b playing=true 45.9s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 1
Widevine: held, opened in 18 ms; asked now: true in 0 ms
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/506b (playing), Speaker/82db, Computer/f193
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 6 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 100 requests, 12 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  55  GET /me/player
  16  GET /me/player/queue
  9  GET /me/player/devices
  7  PUT /me/player/play
  3  GET /me/following
  2  GET /me/player/recently-played
  2  GET /me/albums
  2  GET /me/top/artists
  1  GET /me/top/tracks
  1  PUT /me/player
  1  GET /me
  1  GET /me/tracks
this run by kind:
  8  GET /me/player
  5  GET /me/player/devices
  3  GET /me/player/queue
  2  GET /me/following
  1  GET /me/albums
  1  GET /me/player/recently-played
  1  GET /me/tracks
  1  PUT /me/player/play
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1181 kept, pages web 0 / developer API 0, whole reads 0, cut short 0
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
sections: HomeShortsSectionData: Album×8, Playlist artistsets×1, Playlist topic-mix×1; HomeGenericSectionData: Playlist inspiredby-mix×1, Album×7, Playlist topic-mix×1, Playlist format-shows-shuffle×1; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1, Playlist release-radar×1; HomeGenericSectionData: Album×8; HomeGenericSectionData: Playlist topic-mix×7, Playlist artist-mix-reader×2; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Album×3, Playlist editorial×3, Artist×3; HomeGenericSectionData: Artist×10; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, home, libraryV3, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, home, libraryV3, profileAttributes
```

### PASS · spotify · canvas
```
setting: wifi, page usable: true, web signed in: true
record: 46 with a clip, 49 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 3, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 4 banded / 46 judged
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  59hVbgr8rfYkDbHfr8RcGI: top 43 / bottom 67 of 359 rows, 30 frames, edge wobble 0, asym 6.7% [asked 202x360, got 202x359, read 30/30]
  089TislOKbYb8ANVEhnCvN: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3Qb2QAsOn0GQEa3PF1YKRh: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  0xBlufYjHrtf8xk0QifNn1: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  4fZg2tFkmln0lraBWvpCzV: none (17 frames) [asked 202x360, got 202x359, read 17/17]
  5dSjBOtsr81bahTouvqXaH: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4ozmMfDdkrtUZhDzka92Xm: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  Day Trip / TiDE: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  2wXfd4Vz6pzJrrPvGhpYz0: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3ILqA18bPvS8YzM9MJldPQ: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  48N4QmxXPEzt3J9nDMaGP0: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  3Ltu1EsS0IiHNJcJYwfTkL: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  5KXp9E22MHunsS4W4PNBUf: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  59h6J25QnnT8xshPTFLkpe: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  39b1lskwYk9W0POCnYQufy: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  AIZO / King Gnu: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  1oFqKeepmT5S8BCGqJl7Ar: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  6XWnrtY8Y8UtHVrl1MoCWg: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5cvN2iAlXgvnoILev43kxQ: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  2aQpmTVc26tkNVChUYzZcS: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  7JcKgDATJsEXbX8m0BZgb4: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  19lIivP65x5W53WriQSCTd: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3E3xe7Lppr4LfNvD1ifLrJ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5ZexeTw2ZDhQDgVdITKKdM: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  6GC8uPAFLoe4FKjlHwBFam: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  0V8jyTvxnzeM4eL6uYaRmh: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  73PjaJWkRvlTqGekbZ3rjZ: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7fw70aWMuI2zr9EukkGmuF: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6IjINOLuPnJFOKBXt0XzC8: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0Uqg877m2zxsdLQsfZ5AtQ: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  4Qa2LME2vWWPXMLnFCGgxU: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4XdqhvEAFjRKCpHIZ9LFB2: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  烏 - Raven / Kenshi Yonezu: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  62lk71BlPo7f1KNEifisix: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0Aq4HZ8wFxt8wcHmS79VVE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  4GvJskA0Jn4NorP2YWxuaf: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 12) [asked 202x360, got 202x359, read 18/18]
canvas place: cover 50 %, main 0 %
stage changes:
  7z4LDuqnHFy9ownckU6uvf: plain (first song)
  5lFuwtcOrlNm7tt9GDygt7: plain (player shut)
  7z4LDuqnHFy9ownckU6uvf: iris
  65X2koe1LhDgQmRkNdJFv9: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  5lFuwtcOrlNm7tt9GDygt7: no slide, came in as still, first frame still, clip's first picture 160 ms at 7 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  65X2koe1LhDgQmRkNdJFv9: no slide, came in as cover, first frame cover, clip's first picture 197 ms at 3 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  65X2koe1LhDgQmRkNdJFv9: no slide, came in as still, first frame still, clip's first picture 187 ms at 15 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### PASS · spotify · home recent
```
seen 7 places (front spotify:album), app heard 17 songs, history asked 5 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: King Gnu: found 1258439196 circle no logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none)
my artists kept: 0 / 0, 0 KB (others 7241 KB)
artist releases: none yet
last artist times: playing song, King Gnu (early): search us 10 ms, songs 38 ms, page 880 ms, web motion 229 ms, colours drawn at 1125 ms, photo drawn at 1616 ms, no logo at 1617 ms
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: King Gnu — AIZO (SPOTIFY); stores in turn kr, us, jp; answer from jp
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
web player token: token read, ends in 68192 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 1 albums with a moving cover, 19 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 1 albums with notes, 0 without; language ko; last skip: album: kr: no album with the same artist and name (0 results); us: no album with the same artist and name (50 results); jp: no album with the same artist and name (50 results); kr web: no album with the same artist and name (50 results); us web: no album with the same artist and name (50 results)
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 62 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 38 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 51 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 65 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 28 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 12 ms (5333 KB/s, 43 times what it needs); past 1 MB: 524288 bytes in 27 ms (18962 KB/s, 156 times what it needs); three quarters in: HTTP 403 after 11 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 73 ms (7013 KB/s, 108 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 24 ms (21333 KB/s, 150 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 20 ms (3200 KB/s, 26 times what it needs); past 1 MB: 524288 bytes in 26 ms (19692 KB/s, 162 times what it needs); three quarters in: 65536 bytes in 22 ms (2909 KB/s, 23 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 33 ms (1939 KB/s, 15 times what it needs); past 1 MB: 524288 bytes in 19 ms (26947 KB/s, 222 times what it needs); three quarters in: 65536 bytes in 23 ms (2782 KB/s, 22 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
OMX.qcom.video.decoder.avc
OMX.qcom.video.decoder.vp9
```

### WARN · youtube music · signed-in player (InnerTubeX)
```
PO tokens: not started
```

### WARN · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.11만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2537만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 480회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 3.9만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top ARTIST, songs 3, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [], 16 rows (0 without an id); songs filter: 0 card, shelves [], 0 rows (0 without an id); signed out
```

### PASS · youtube music · fallback mode: last stand-ins
```
-13s album pages for 'AIZO': 3 albums answered, opened 'King Gnu Dome Tour THE GREATEST UNKN' 30 rows, 30 to play ['SPECIALZ (King Gnu Dome Tour' by 'King Gnu' 0s; '一途 (King Gnu Dome Tour THE G' by 'King Gnu' 0s; '千両役者 (King Gnu Dome Tour THE' by 'King Gnu' 0s] | 'AIZO(立体音響カラオケ)[原曲歌手:King Gnu）' 1 rows, 1 to play ['AIZO(立体音響カラオケ)[原曲歌手:King Gnu' by '歌っちゃ王' 0s] | 'AIZO(カラオケ) [原曲歌手:King Gnu]' 1 rows, 1 to play ['AIZO(カラオケ) [原曲歌手:King Gnu]' by '歌っちゃ王' 0s]
-13s want 'AIZO' / 'King Gnu' 215s on 'AIZO': none of 36 rows [ARTIST 'King Gnu' by '' 0s; PODCAST_EPISODE '主唱考上「東京藝術大學」一年就休學？因為米津玄師的「建議」成功走紅？〈咒術迴戰〉' by '에피소드' 0s; PODCAST_EPISODE 'King Gnu『ねっこ』を東京藝大卒が聴いたら……' by '에피소드' 0s; PODCAST_EPISODE '내한대비 킹누 스토리 알아보기 | King Gnu 이야기' by '에피소드' 0s; SONG 'SPECIALZ (King Gnu Dome Tour THE GREATES' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT'; SONG '一途 (King Gnu Dome Tour THE GREATEST UNKN' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT'; SONG '千両役者 (King Gnu Dome Tour THE GREATEST UN' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT'; SONG 'STARDOM (King Gnu Dome Tour THE GREATEST' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT']
```

### PASS · lyrics · now playing: what was found
```
King Gnu - AIZO
source: Web · Apple Music (lrc.red), 70 lines, synced true, word timing true, translated lines 65, pronunciation true, of it by machine 0 lines
credit lines: 0, first sung line at 9804 ms, made for a 215 s recording (song 215 s)
linked by hand: no
last lines: 195516ms HATE ME HATE ME 今日も無情いね | 198069ms LUV ME LUV ME 愛憎塗れで | 200556ms KILL ME KILL ME 心剥き出しで
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 85 lines, word sync true, 633 ms, isrc from deezer, tr=en-US tl=ja-Latn
lyrics lookup times:
Day Trip: first 1.2 s, all 30.5 s (translation)
meguri: first 1.4 s, all 16.5 s (translation)
AIZO: first 0.6 s, all 18.3 s (translation)
SPECIALZ - King Gnu Dome Tour : first 1.2 s, all 19.6 s (translation)
烏 - Raven: first 0.3 s, all 15.9 s (translation)
synced sources asked: apple_ttml, lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; Apple Music (lrc.red) first; asked again for 0 kept songs, 0 of them its lyrics now
sources for this song (this run):
unison: NONE · 0.4 s
ytm_lyrics: NONE · 0.0 s
netease: CUT
lrclib: CUT
qq: CUT
kugou: CUT
apple_ttml: USED · word · 0.6 s
lyricsplus: OTHER · word · 0.4 s
betterlyrics: OTHER · word · 0.2 s
portato: OTHER · word · 0.2 s
web: USED · blog.naver.com/seesawgame_- · 17.7 s
synced sources over the last songs:
apple_ttml: shown 5, answered 5, nothing 0, not waited for 0, skipped 0 (of 5 songs)
lyricsplus: shown 0, answered 5, nothing 0, not waited for 0, skipped 0 (of 5 songs)
betterlyrics: shown 0, answered 3, nothing 2, not waited for 0, skipped 0 (of 5 songs)
portato: shown 0, answered 2, nothing 3, not waited for 0, skipped 0 (of 5 songs)
unison: shown 0, answered 0, nothing 4, not waited for 1, skipped 0 (of 5 songs)
ytm_lyrics: shown 0, answered 0, nothing 5, not waited for 0, skipped 0 (of 5 songs)
netease: shown 0, answered 2, nothing 1, not waited for 2, skipped 0 (of 5 songs)
lrclib: shown 0, answered 1, nothing 1, not waited for 3, skipped 0 (of 5 songs)
qq: shown 0, answered 0, nothing 2, not waited for 3, skipped 0 (of 5 songs)
kugou: shown 0, answered 1, nothing 3, not waited for 1, skipped 0 (of 5 songs)
```

### PASS · lyrics · providers: the playing song
```
King Gnu - AIZO
Apple Music (lrc.red): 8
NetEase: 10
LRCLIB: 20
Kugou: 4
Genius: 5
best: Apple Music (lrc.red) · King Gnu - AIZO (216 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (60 ms)
lyrics-api.binimum.org 200, 1 results (364 ms)
```

### INFO · lyric video reading · recent readings
```
12-27 18:45 · auto · Bialystocks - 花束 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 09:54 · auto · luv - 37℃ · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 09:53 · auto · Bialystocks - Onigashima · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-26 20:23 · auto · goethe - moon · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-26 20:12 · auto · スピラ・スピカ - 燦々デイズ - From THE FIRST TAKE · waits for charging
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
[YOASOBI]「밤을 달리다/夜に駆ける」한국어 자막 (278 s)
「끝내고 싶어」라고 말하니, 네가 처음으로 웃었어: YOASOBI - 밤을 달리다(夜に駆ける) [가사/발음/한글 자막] (260 s)
YOASOBI「밤을 달리다」 Official Music Video (276 s)
요아소비 - 밤을 달리다(夜に駆ける) [가사/발음/해석] (259 s)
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
window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=24.177778, bottom=0.0, gesture=0.0, left=25.955555, right=0.0)
pane: 0.0,0.0,853.3,384.0
cover: 0.0,0.0,384.0,384.0
plateau: 435.2,106.0,821.3,302.0
strip: 435.2,314.0,821.3,368.0
clip box: 0.0,0.0,384.0,384.0 (melt 19.2, plateau 51.2 from its edge)
sheet: -480.0,-480.0,864.0,864.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 0.2, around 0.0, mirror texture 0.4
```

### PASS · transitions · 1. landscape: player · lyrics
```
window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=24.177778, bottom=0.0, gesture=0.0, left=25.955555, right=0.0)
pane: 0.0,0.0,853.3,384.0
cover: 0.0,0.0,384.0,384.0
plateau: 16.0,314.0,384.0,367.7
strip: 416.0,314.0,837.3,368.0
clip box: 0.0,0.0,384.0,384.0 (melt 19.2, plateau -368.0 from its edge)
sheet: -480.0,-480.0,864.0,864.0
picture: shots/t1_lyrics.jpg
```

### FAIL · transitions · 2. portrait: player · cover
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,0.0,384.0,384.0
plateau: 8.0,121.1,376.0,265.1
strip: 8.0,273.1,376.0,345.1
sheet: -480.0,-480.0,864.0,864.0
Canvas: clip 1080x1920, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: at the window's border; bottom: across 0.0, around 0.8, mirror texture 29.8; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,599.3,376.0,819.3
sheet: -52.0,-42.0,172.0,182.0
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. split screen: player · cover
```
window 384x436 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,435.6
cover: 96.0,0.0,288.0,192.0
plateau: 8.0,183.6,376.0,413.6
sheet: -144.0,-240.0,528.0,432.0
Canvas: clip 1080x1920, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 2.2, around 4.2, mirror texture 40.4; right: across 1.0, around 1.0, mirror texture 29.7
```

### PASS · transitions · 3. split screen: player · lyrics
```
window 384x436 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,435.6
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,183.6,376.0,413.6
sheet: -52.0,-42.0,172.0,182.0
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. whole screen: player · cover
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,515.3,376.0,735.3
strip: 8.0,765.3,376.0,837.3
sheet: -480.0,-454.0,864.0,890.0
Canvas: clip 1080x1920, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 0.8, around 0.5, mirror texture 9.7; bottom: across 0.7, around 0.7, mirror texture 45.7; left: at the window's border; right: at the window's border
```

### PASS · transitions · 4. whole screen: player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,599.3,376.0,819.3
sheet: -52.0,-42.0,172.0,182.0
picture: shots/t4_lyrics.jpg
```
