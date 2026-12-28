# Siren Next self test 26.1228.1 · SM-F956N
2026-12-28 10:11:35 GMT+09:00, 112 s

**1 fail · 7 warn · 47 pass · 7 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1228.1 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 1 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-28 09:49:58 closed by the user |  |
| INFO | device | speed | slow frames 5.2% of 2591, frame ms p50 8.5 / p95 20.0 / p99 44.0 (120 Hz) · start: first frame 1.20 s, home row 1.49 s, fresh row 6.94 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 2 photo crops of 1 photos (1.3 MB), 0 songs, 2 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - |  |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 95 ms, film 2245 ms, 4667 KB, 1080x970, c2.qti.avc.encoder | 5667 |
| SKIP | player | song share film: the playing song with its clip | no clip for this song | 13 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 179 frames · ok the player grew over 55 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 3 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 30 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 0 |  |
| INFO | playback | Siren on the watch | inside: build 222, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: none |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 107 today (38 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 132 |
| PASS | spotify | player state (/me/player) | answered | 286 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 314 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 355 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1770 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 20, played again 0, put forward 26 | 684 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 46, played again 2, put forward 0 | 636 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 174 ms, open in 425 ms, 29 s long | 599 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 169 |
| WARN | player | skip trace | 1 of 1 presses brought another song |  |
| INFO | browse | search times | 2 lines |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.4 meanErr=164ms snaps=332 |  |
| PASS | spotify | home recent | seen 34 places (front ytm), app heard 20 songs, history asked 9 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 693 ms, songs 1010 ms, page 2310 ms, web motion 569 ms, photo 201 ms) | 6558 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 13 | 2263 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 3 | 2492 |
| FAIL | youtube music | stream: video fJZrmX9oWj4 (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 794 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1417 |
| SKIP | youtube music | what the playing song is | unknown (YouTube Music did not say) |  |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 81 ms (6320 KB/s, 52 times what it needs) | 1756 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button on, metered network, 3 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 470 |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video fJZrmX9oWj4: itag 140 AAC 130kbps 44.1kHz, 2202921 bytes, InnerTubeX WEB_CREATOR__po (signed in) |  |
| WARN | youtube music | last stream that broke while playing | video -_3efa5rC00, InnerTubeX WEB_CREATOR__po (signed in), itag 140: HTTP 302 at 0 KB of 1025 KB (0%), address for IPv4, 4869s after the address was asked, address asked again: no |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 914 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 0, videos 0, artists 0, albums 2, playlists 0; plain: 1 card, shelves [], | 1975 |
| PASS | youtube music | fallback mode: last stand-ins | 30 events |  |
| PASS | youtube music | start times: last songs | 30 events |  |
| PASS | youtube music | ordinary YouTube: official audio of 'BLOODY STREAM' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1743 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 829 |
| PASS | youtube music | ordinary YouTube: official audio of 'Ditto' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1930 |
| PASS | youtube music | ordinary YouTube: a lyric video | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1693 |
| WARN | lyrics | now playing: what was found | YouTube: 36 lines synced, 0 translated (foreign lyrics without Korean lines) |  |
| PASS | lyrics | providers: the playing song | 2 providers, 18 candidates | 3386 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 626 |
| INFO | lyric video reading | recent readings | last: waits for Wi-Fi (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 34 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 935 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1129 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 811 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 170 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 3118 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 285 |
| PASS | transitions | 1. portrait | 391x959dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 959x391dp, kept |  |
| PASS | transitions | 2. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 3. unfolded: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 4. portrait | skipped |  |
| SKIP | transitions | 5. landscape | skipped |  |
| SKIP | transitions | 6. folded | skipped |  |
| SKIP | transitions | 7. split screen | skipped |  |
| SKIP | transitions | 8. whole screen | skipped |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1228.1 (code 222, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 94 KB, now_playing_widget 1 KB, car 1 KB
same songs written down: 30 pairs
on-device sound (core): 44100 Hz, 119 ms ahead, 239 ms to the ear, 0 underruns
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 391x960dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: mobile, metered
playing: STOP!海賊版 - 【公式】漫画×Vaundy「ありがとう」 (YTM, 136 s, playing)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 391x960dp
NowPlayingCard22 #1388: min 413x483, max 413x483 dp, sizes 414x484, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=16, hsCurrentOrientation=1, hsForcedOrientation=0, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@32dd654, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@aca09fd, semWidgetStyle=1
```

### INFO · device · crashes and freezes
```
12-28 09:49:58 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-28 08:28:31 · low memory · importance 400
12-28 06:37:56 · low memory · importance 400
12-28 05:04:59 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-28 05:04:59 · low memory · importance 400
```

### INFO · device · speed
```
slow frames 5.2% of 2591, frame ms p50 8.5 / p95 20.0 / p99 44.0 (120 Hz)
phone: thermal none; battery 24.7 → 23.8 °C; power saving off; app started 5469 s ago
memory: graphics 172 MB, free 2.6 GB → graphics 172 MB, free 2.3 GB; most graphics 177 MB
graphics room: largest built-in display 1856 x 2160, of those on 968 x 2376, window 968 x 2376, largest drawn by this process 1856 x 2160; a frame of the largest display's size: drawn, in 9.7 ms
as it stands: window 391 x 960 dp, phone; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; ytm plays on this_phone; lyrics 36 lines, by the line, translated 0, pronunciation 0; no clip
behind the pages: colour, 100 %
recorded over 355 s, 18 not measured
slow frames, avg ms: delay=6.8 anim=2.9 draw=2.7 sync=0.6 issue=8.2 swap=0.5 gpu=4.9 total=26.8
movements (missed: refreshes without a frame; late: past the deadline):
  page out of its tile x1: 61 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.8, main 0.7 (input 0.0, anim 0.6, layout 0.0, draw 0.1), render 3.2, gpu 12.8, worst 24.4 ms, over 50 ms 0 | tap to start median 59, worst 59 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 1, again 1 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 4 frames, late 1, over 2 refreshes 2, longest 69.1ms/8.3 delay=39.2 anim=5.3 draw=3.8 issue=7.0 gpu=13.2
    RenderThread: ran 192 of 508 ms, waited for a core 1, slept 315
  player drawn ahead x1: 3 frames, missed 0 (0.0 %), 0 in a row | avg wait 2.3, main 1.0 (input 0.2, anim 0.3, layout 0.0, draw 0.5), render 11.0, gpu 2.4, worst 27.4 ms, over 50 ms 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 4 frames, late 0, over 2 refreshes 0, longest 14.1ms/33.3 delay=9.4 draw=0.9 issue=0.9 gpu=2.2
    RenderThread: ran 19 of 25 ms, waited for a core 1, slept 6
  player open x1: 60 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.3, main 1.5 (input 0.0, anim 0.7, layout 0.1, draw 0.7), render 3.7, gpu 2.5, worst 14.2 ms, over 50 ms 0 | tap to start median 17, worst 17 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 12 a frame, player composed 1 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 60 frames, late 0, over 2 refreshes 0, longest 9.1ms/25.0 delay=0.8 anim=2.6 draw=0.7 issue=2.0 gpu=2.7 [plateau.face 0.0]
    RenderThread: ran 156 of 504 ms, waited for a core 13, slept 334
  player held ready x1: 2 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.4, main 0.7 (input 0.3, anim 0.3, layout 0.0, draw 0.1), render 4.1, gpu 5.5, worst 10.9 ms, over 50 ms 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 52 frames, late 0, over 2 refreshes 2, longest 23.1ms/33.3 delay=5.3 anim=12.0 draw=1.0 issue=1.7 gpu=2.6
    RenderThread: ran 3 of 13 ms, waited for a core 0, slept 10
  player close x1: 60 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.5, main 1.8 (input 0.0, anim 0.7, layout 0.1, draw 0.9), render 3.7, gpu 1.7, worst 24.6 ms, over 50 ms 0 | tap to start median 22, worst 22 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 12 a frame, player composed 1 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 46 frames, late 3, over 2 refreshes 8, longest 47.7ms/25.0 delay=13.6 anim=5.5 draw=2.2 issue=22.3 gpu=3.6
    RenderThread: ran 216 of 501 ms, waited for a core 7, slept 278
    before it: stood 13445 ms, by tap or back, pages under it made
    after it: 1 page effects started, the last 506 ms after it
  page into its tile x1: 63 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.6, main 0.8 (input 0.0, anim 0.7, layout 0.0, draw 0.1), render 4.7, gpu 1.7, worst 43.9 ms, over 50 ms 0 | tap to start median 14, worst 14 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 0 a frame, player composed 1 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 53 frames, late 0, over 2 refreshes 18, longest 48.2ms/50.0 delay=23.0 anim=2.5 draw=0.6 issue=10.9 gpu=4.7
    RenderThread: ran 159 of 520 ms, waited for a core 14, slept 347
over 50 ms in no movement:
  280.1ms/216.7 delay=203.8 anim=32.6 layout=2.7 draw=5.7 issue=33.1 gpu=1.7 [plateau.face 0.0] [stage 0.6] [stage.mirror 0.5] [page.rows 1.7] [page.compose 5.9] [root.compose 2.0], 160455 ms after player close
  181.2ms/141.8 delay=133.6 anim=27.9 layout=1.7 draw=8.6 issue=7.7 gpu=1.2 [plateau.face 0.0] [stage 1.8] [stage.mirror 1.3] [page.rows 0.3] [page.compose 1.4]
  129.0ms/125.1 delay=117.3 anim=2.2 draw=3.1 issue=2.8 gpu=3.1 [plateau.face 0.0] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [stage 0.3] [stage.mirror 0.0]
  86.4ms/41.6 delay=43.1 anim=3.6 draw=29.9 issue=6.2 swap=2.0 gpu=3.0 [plateau.face 0.0], 160555 ms after player close
  81.7ms/16.7 delay=1.7 anim=3.2 draw=44.3 sync=0.9 issue=21.5 gpu=9.9 [page.rows 32.5] [page.compose 0.5] [root.compose 0.0], 3005 ms after page into its tile
  80.6ms/83.4 delay=19.9 draw=0.7 issue=10.2 gpu=3.0 [page.rows 17.9]
  79.2ms/8.3 delay=0.6 anim=2.8 draw=23.5 issue=47.8 gpu=4.1 [page.rows 17.9] [root.compose 1.7] [page.compose 0.0]
  79.1ms/83.4 delay=42.4 anim=1.3 layout=26.2 draw=0.7 issue=5.3 gpu=2.4 [plateau.face 0.0] [stage 0.5] [stage.mirror 0.4] [page.rows 1.7] [page.compose 5.9] [root.compose 2.0], 160505 ms after player close
  76.6ms/8.3 delay=0.5 anim=2.4 draw=43.3 issue=25.1 gpu=4.7 [page.rows 33.6] [page.compose 0.6] [root.compose 0.0]
  75.0ms/83.4 delay=42.4 issue=1.2 swap=8.0 gpu=9.5 [page.compose 0.0] [root.compose 0.0] [page.rows 32.5], 3055 ms after page into its tile
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 0 times, 0.0 s)
work put off while something moved: 7 times, 1019 ms at most
player standing, face off: 646 frames, mean 9.1 ms (ui 0.9, render 3.1, gpu 4.0), late 0.3 %
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 32 (28.5 MB)
lyrics rasters: 0.09 lines / s, evicted before drawn 0; poured backgrounds blurred 5, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  48 ms after nothing known, 11 stacks
    11x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  46 ms 445 ms after page out of its tile, 7 stacks
    1x input: LocalSong$Companion.ofYtm < YtmSongsKt.ofYtm < PlayActions.playYtm (in LocalSong$Companion.ofYtm)
    1x input: SongOut.pause$next < PipeVoice.sound < PipeVoice.pause (in AudioTrack.native_pause)
    1x input: SongOut.wake < SongOut.pause$next < PipeVoice.sound (in BinderProxy.transactNative)
    1x input: LocalVoice$Wifi.<init> < SongVoice$Companion.stream < SongVoice$Companion.openYtm (in WifiManager$WifiLock.<init>)
  35 ms 577 ms after page out of its tile, 7 stacks
    5x other: SongOut.play$next < PipeVoice.sound < PipeVoice.play (in AudioTrack.native_start)
    2x other: LocalVoice$Wifi.keep < SirenApp$losslessOf$7.invoke < PhoneLossless.sounds (in BinderProxy.transactNative)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 2.1, 33.6, 111.6
  page.compose: 0.4, 12.0, 27.4
  stage: 0.2, 3.8, 20.5
  root.compose: 0.2, 2.0, 8.9
  stage.mirror: 0.1, 0.8, 3.1
  Lyrics.drawRow: 0.1, 0.4, 0.9
  Lyrics.drawVertices: 0.0, 0.2, 0.3
  plateau.face: 0.0, 0.0, 0.0
  Lyrics.rasterLineCacheHit: 0.0, 0.0, 0.0
  Lyrics.prefetchTexture: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 1.20 s, home row 1.49 s, fresh row 6.94 s
last starts:
  12-27 18:40 first frame 110.81 s, home row 111.29 s, fresh row 111.33 s
  12-27 20:59 first frame 0.50 s, home row 0.84 s, fresh row 4.97 s
  12-28 00:45 first frame 45.58 s, home row 46.11 s, fresh row 49.78 s
  12-28 01:55 first frame 0.42 s, home row 0.76 s, fresh row 9.38 s
  12-28 08:40 first frame 1.20 s, home row 1.49 s, fresh row 6.94 s
```

### INFO · device · lyrics page frames
```
player standing, face off: 646 frames, mean 9.1 ms (ui 0.9, render 3.1, gpu 4.0), late 0.3 %
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 32 (28.5 MB)
lyrics rasters: 0.09 lines / s, evicted before drawn 0; poured backgrounds blurred 5, 0 of them while drawing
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
cover: 720x720
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 0 of 0 songs' mirrors on the phone, 21 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 145 ms, film 1925 ms, 4407 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 74 ms, film 1182 ms, 3723 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 95 ms, film 2245 ms, 4667 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 179 frames
ok the player grew over 55 frames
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
picture: shots/r2_cover.jpg
mirror seams: top: across 1.5, around 0.3, mirror texture 12.8; bottom: across 0.0, around 0.0, mirror texture 0.1; left: at the window's border; right: at the window's border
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
playing: true, position 19 s of 136 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 3 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 87, file true, key true, newer one waits false
  started again 0, rests 3, ready after 1757 ms, after a rest 1730 ms
  listed: devices 2, of its name 1, usable 1 (Speaker)
  quality FLAC 16 bit 44.1 kHz, said lossless 16 bit
  sound: 44100 Hz, 340 s came, breaks 0, told 1260 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is 169 ms from what is heard
  controls: play ok 8 ms, pause ok 30 ms, pause ok 25 ms, play ok 82 ms, pause ok 26 ms, play ok 76 ms, pause ok 18 ms, play ok 86 ms, pause ok 31 ms, pause ok 37 ms; others: seek 08:40:29, song 08:40:29, song 08:49:17; can play seek seek_forward seek_backward skip_next skip_prev add_to_queue; its volume 100
Connect (last 10): -5482s answer no session | -4952s answer this phone playing=true | -4948s answer this phone playing=false | -1627s answer no session
media keys and session (last 10): -5480s connected io.github.ihaival.siren.next | -5480s connected io.github.ihaival.siren.next | -5480s connected com.samsung.wearable.watch7plugin | -5446s connected com.samsung.wearable.watch7plugin | -3902s session pause from io.github.ihaival.siren.next | -2453s session pause from io.github.ihaival.siren.next
output switching: 2 system routes (speaker, bluetooth); plays to bluetooth
output picks (last 10): none
signal path:
  song: ytm, AAC 44.1 kHz 0 bit 130 kbps
  played by: core, handed over at 44100 Hz
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 8 of 15, -21.000002 dB
  Siren: untouched
  wired lossless: off
  Android opened: 48000 Hz 24, 2 ch
  phone's general output: 48000 Hz
  goes to: bluetooth, SSC (예상)
  without the mixer: nothing
  wired: nothing connected
```

### INFO · playback · unified mode
```
play order: spotify > ytm > local
app queue: off
looked for on another source (last 10): 
  -521s 'ポップス (Prod. n-buna from ヨルシカ)' (spotify) on local: not there
  -521s 'ポップス (Prod. n-buna from ヨルシカ)' (spotify) on local: not there
  -2s '【公式】漫画×Vaundy「ありがとう」' (ytm) on local: not there
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, paired: true, local network permission: true
looking on the Wi-Fi: true, found: 0
remote of another Siren: false
sign-in handover: sent 0, taken 0
```

### INFO · playback · Siren on the watch
```
a watch's Siren last said it is build: 222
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

### INFO · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
▶ to playing (last 20): none
page at rest (last 20): never
states (last 40): none
commands (last 40): none
Spotify answers (last 20): -5482s no session playing=null -> no session: paused | -4952s this phone playing=true 238.9s -> merged | -4948s this phone playing=false 0.0s -> merged | -1635s this phone playing=false 19.0s -> merged | -1627s no session playing=null -> no session: paused | -1542s no session playing=null -> no session: paused | -1496s no session playing=null -> no session: paused | -548s no session playing=null -> no session: paused
hidden web pages now: open.spotify
new web pages held for a song start: 0
Widevine: not held
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: none
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 68 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 107 requests, 38 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/1XpDYCrUJnvCo9Ez6yeMWh/top-tracks
today by kind:
  26  GET /me/player
  17  GET /me/player/devices
  15  GET /me/player/queue
  7  PUT /me/player/play
  7  GET /me/following
  6  GET /me/top/tracks
  6  GET /me/top/artists
  5  GET /me/player/recently-played
  4  GET /me/playlists
  4  PUT /me/player
  3  GET /me/albums
  2  GET /me
  2  GET /tracks/*
  2  GET /playlists/*
  1  GET /search
this run by kind:
  10  GET /me/player/devices
  9  GET /me/player
  7  GET /me/player/queue
  4  GET /me/following
  4  GET /me/player/recently-played
  4  PUT /me/player/play
  3  GET /me/top/artists
  3  GET /me/top/tracks
  2  GET /me/albums
  2  GET /me/playlists
  2  GET /playlists/*
  2  PUT /me/player
  1  GET /me
  1  GET /search
  1  GET /tracks/*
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
empty web answers not used: 2 (last /playlists/37i9dQZF1EYkqdzj48dyYq/items?limit=50)
```

### PASS · spotify · web player home: lists made for me (signed in)
```
sections: HomeShortsSectionData: Album×8, Playlist artistsets×1, Playlist inspiredby-mix×1; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist topic-mix×1, Album×6, Playlist format-shows-shuffle×1, Playlist release-radar×1; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist topic-mix×7, Playlist artist-mix-reader×2; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Album×9; HomeGenericSectionData: Playlist discover-weekly×1, Playlist×1, Playlist daily-mix×6, Playlist release-radar×1; HomeGenericSectionData: Album×3, Playlist inspiredby-mix×1, Artist×3, Playlist editorial×3; HomeGenericSectionData: Album×10; HomeGenericSectionData: Artist×10; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, discover-weekly 37i9dQZEVXc, - 37i9dQZF1EY, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, artist-mix-reader 37i9dQZF1EI
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist unknown×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist unknown×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist release-radar×1, Playlist discover-weekly×1; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, release-radar 37i9dQZEVXb, discover-weekly 37i9dQZEVXc
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 425 with a clip, 1131 none
last question: ok clip canvaz.scdn.co
last skipped: no Spotify song for this song
clip player: opens 19, errors 0, reopened 0, surface back 0
canvas bands: 11 banded / 425 judged
  4pF1O7IU0GBh2lz14O6UE3: top 93 / bottom 93 of 358 rows, 32 frames, edge wobble 0, asym 0.0% [asked 165x360, got 165x358, read 32/32]
  4oE7MyJhqSD3BaHRpNs8Nl: top 40 / bottom 67 of 359 rows, 32 frames, edge wobble 0, asym 7.5% [asked 202x360, got 202x359, read 32/32]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  0qniD6tjpPcGN9imRrBWLg: top 44 / bottom 44 of 359 rows, 33 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 33/33]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  7pTwW5yCKRx6OkByY53jbz: top 30 / bottom 30 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  75Yz67wlMsVyXTP3SlS2D9: top 78 / bottom 78 of 359 rows, 31 frames, edge wobble 12, asym 0.0% [asked 202x360, got 202x359, read 31/31]
  3O8cUTgeU37uII7wZotxLp: none (19 frames) [asked 202x360, got 202x359, read 19/19]
  7bitaJ4D5q4l7R1ZouvoNO: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3Qb2QAsOn0GQEa3PF1YKRh: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  5XDs31nS6TjhVbAOdnJDpu: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5ISHFvPLUqKz2JfDRtwnb2: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  5uYnVpwOGOaiXTJmhNd62P: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  5BC6kr6etk2Y9J62AyI4i3: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  1zB4vmk8tFRmM9UULNzbLB: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2fU2JyV7buCaZbB8Y2WpaZ: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  74oAk5kk9HxpnxYNViPUQw: none (21 frames) [asked 202x360, got 202x359, read 21/21]
  4yTwNrGLOD6tFH4a6BZiEc: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  3CIyK1V4JEJkg02E4EJnDl: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  2bnpgJonsRAvHUTMiKkL0Z: none (33 frames) [asked 166x360, got 166x360, read 33/33]
  6VS7wKwtvL2FvTupYSWZ9e: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  57AUWIPup8XFlQbj4ogLpp: none (32 frames) [asked 165x360, got 165x359, read 32/32]
  5MB2OxIOvIsb66y04LaKno: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  0pqnGHJpmpxLKifKRmU6WP: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6dxjfasDAe8v56M308tQdz: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3l8rIBKJUDQFqQfKvcpQ1w: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  16pAi17I31YI5blYUcM0lz: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1qAFyf50bDGt1PNyVBBgC4: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  6Wi8Byfq6xH0lEkqZbOZg9: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  4pxHVL0syMQwYK3BxDaTIs: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3u00vAhcIEuTbjbmKwHWfI: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6CFY0hlIdCrijNPhG6uHro: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  69gjQpIkp1ZA4XlCRAm67T: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  5Yj7eY0cs6wkGsn5mxy9j1: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  7pdG3g13RKtrCmKwnSDeO4: none (20 frames) [asked 202x360, got 202x359, read 20/20]
  2j7ueHNFtJJksshzE9RuL9: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  3hYBN5bDx11vbWt5Vft2ZC: plain (first song)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  3hYBN5bDx11vbWt5Vft2ZC: plain (player shut)
  cgVFGJGFSrE: plain (player shut)
  KK-7kALqM3Q: plain (player shut)
  fJZrmX9oWj4: plain (player shut)
  KK-7kALqM3Q: plain (player shut)
  -_3efa5rC00: plain (player shut)
  fJZrmX9oWj4: plain (player shut)
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 25 / 50 / 75 %
clip changes:
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 579 ms at 3 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 167 ms at 12 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 185 ms at 5 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 233 ms at 3 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 141 ms at 5 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### WARN · player · skip trace
```
⏭ slide · asked 0 ms · state 73 ms · screen 386 ms · art whole · expected spotify:5viPEz1dLOhTXNEeZEscGH · player next spotify:5viPEz1dLOhTXNEeZEscGH,spotify:0H6YIWFAP26G4b5Zj0lhAE · came ytm:U0TXIXTzJEY (OTHER SONG)
```

### INFO · browse · search times
```
keyboard: 27 of 121 frames dropped, longest 116 ms at 233 ms, mostly 120 Hz · over a frame: wait 7 max 113 ms, ui 1 max 8 ms, render 19 max 117 ms, gpu 1 max 8 ms · first opening, empty page, playing
4 letters · suggestions 230 ms · preview spotify 917 ms · Enter not sent · requests spotify 1, ytm 45 · web player waited 1 ms · tap to start -
```

### PASS · spotify · home recent
```
seen 34 places (front ytm), app heard 20 songs, history asked 9 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: ASTER: found 1548505863 circle no logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none)
my artists kept: 0 / 0, 52024 KB (others 17129 KB)
artist releases: none yet
last artist times: playing song, ASTER (early): search us 264 ms, songs 702 ms, page 785 ms, web motion 267 ms, colours drawn at 2031 ms, photo drawn at 2148 ms, no logo at 2153 ms
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: STOP!海賊版 —  (YTM); stores in turn kr, us, jp; answer from jp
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
web player token: token read, ends in 67267 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 13 albums with a moving cover, 91 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 3 albums with notes, 4 without; language ko; last skip: album: written down as none
```

### FAIL · youtube music · stream: video fJZrmX9oWj4 (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 2202921 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 2202921 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 31 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 37 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 160 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 109 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 58 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 64 ms (1000 KB/s, 8 times what it needs); past 1 MB: 524288 bytes in 81 ms (6320 KB/s, 52 times what it needs); three quarters in: HTTP 403 after 104 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 235 ms (2178 KB/s, 33 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 174 ms (2942 KB/s, 20 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 84 ms (761 KB/s, 6 times what it needs); past 1 MB: 524288 bytes in 81 ms (6320 KB/s, 52 times what it needs); three quarters in: 65536 bytes in 77 ms (831 KB/s, 6 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 30 ms (2133 KB/s, 17 times what it needs); past 1 MB: 524288 bytes in 66 ms (7757 KB/s, 63 times what it needs); three quarters in: 65536 bytes in 47 ms (1361 KB/s, 11 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.qti.avc.decoder
c2.qti.vp9.decoder
```

### INFO · youtube music · video picture: in the player
```
-3066s 720p H.264 748x720 30fps, 362kbps, 10 MB, ANDROID_VR 1.65.10, first picture after 1506 ms at 7533 ms, 11 pictures shown, 66 skipped, behind 0 times
-3055s 720p H.264 1280x720 30fps, 208kbps, 7 MB, ANDROID_VR 1.65.10, first picture after 450 ms at 867 ms, 287 pictures shown, 26 skipped, behind 0 times
-3040s 720p H.264 1280x720 30fps, 208kbps, 7 MB, ANDROID_VR 1.65.10, first picture after 222 ms at 10877 ms, 422 pictures shown, 7 skipped, behind 0 times
```

### PASS · youtube music · signed-in player (InnerTubeX)
```
songs: asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
PO tokens: minted 32
```

### WARN · youtube music · last stream that broke while playing
```
video -_3efa5rC00, InnerTubeX WEB_CREATOR__po (signed in), itag 140: HTTP 302 at 0 KB of 1025 KB (0%), address for IPv4, 4869s after the address was asked, address asked again: no
```

### WARN · youtube music · YouTube Music answers
```
youtube sign-in: taken by YouTube, renewed 0
  next: HTTP 200, account taken, 18 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideo 1 menu 1 menuNavigationItem 3 menuServiceItem 5 notificationText 3 toggleMenuServiceItem 2 toggleButton 1 musicQueueHeader 1 (+9 kinds), greyed 0, 454 ms
  browse a page: HTTP 200, account taken, 1 KB, message 1 messageSubtext 1, greyed 0, 137 ms
  browse a page: HTTP 200, account taken, 7 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 musicVisualHeader 1 subscribeButton 1 confirmDialog 1 button 3 musicThumbnail 2 menu 1 microformatData 1, greyed 0, 201 ms
  search: HTTP 200, account taken, 65 KB, tabbedSearchResults 1 tab 2 sectionList 2 musicCardShelf 1 musicThumbnail 8 button 2 menu 8 toggleMenuServiceItem 16 notificationAction 10 menuServiceItem 16 notificationText 16 menuNavigationItem 25 itemSection 7 musicResponsiveListItem 7 (+6 kinds), greyed 0, 795 ms
  next: HTTP 200, account taken, 38 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideo 3 menu 3 menuNavigationItem 12 menuServiceItem 15 notificationText 9 toggleMenuServiceItem 7 toggleButton 1 musicQueueHeader 1 (+9 kinds), greyed 0, 462 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 151 ms
  browse FEmusic_new_releases: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 136 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 113 ms
  browse FEmusic_explore: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 111 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 115 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 164 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 102 ms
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
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2538만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 480회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 4만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  '포포' / '프로필 • @포포-u7q' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top ALBUM, songs 0, videos 0, artists 0, albums 2, playlists 0; plain: 1 card, shelves [], 1 rows (0 without an id); songs filter: 0 card, shelves [], 0 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-4905s album pages for 'il vento d'oro': 3 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 26 rows, 26 to play ['il vento d'oro' by 'Yugo Kanno' 0s; 'alba' by 'Yugo Kanno' 0s; 'crepuscolo' by 'Yugo Kanno' 0s] | 'Jojo's Bizarre Adventure - Golden Wi' 3 rows, 3 to play ['Il Vento d'Oro (From "Jojo's' by 'Catch My Soul 및 ' 0s; 'Nella Cerniera (From "Jojo's' by 'Catch My Soul 및 ' 0s; 'Pace (From "Jojo's Bizarre A' by 'Catch My Soul 및 ' 0s] | 'JOJO'S BIZARRE ADVENTURE -Diamond is' 23 rows, 23 to play ['ダイヤモンドは砕けない～メインテーマ～ - Diamon' by 'Yugo Kanno' 0s; '平和な町角 - Heiwana Machikado' by 'Yugo Kanno' 0s; '現れた星屑の男 - Arawareta Hoshikuz' by 'Yugo Kanno' 0s]
-4905s want 'il vento d'oro' / 'Yugo Kanno' 295s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (vol.1': took SONG 'il vento d'oro' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4905s list #4 of 45 stands in (dir 0, found out now)
-4904s album pages for 'BLOODY STREAM': 3 albums answered, opened 'BLOODY STREAM' 2 rows, 2 to play ['BLOODY STREAM' by 'Coda' 0s; 'BLOODY STREAM (instrumental)' by 'Coda' 0s] | 'BLOODY STREAM(カラオケ)[原曲歌手:Coda]' 1 rows, 1 to play ['BLOODY STREAM(カラオケ)[原曲歌手:Cod' by '歌っちゃ王' 0s] | 'BLOODY STREAM(ガイド無しカラオケ)[原曲歌手:Coda]' 11 rows, 11 to play ['BLOODY STREAM (原曲歌手:Coda)' by '歌っちゃ王' 0s; 'BLOODY STREAM +1Key(原曲歌手:Cod' by '歌っちゃ王' 0s; 'BLOODY STREAM +2Key(原曲歌手:Cod' by '歌っちゃ王' 0s]
-4904s want 'BLOODY STREAM' / 'Coda' 261s on 'BLOODY STREAM': took SONG 'BLOODY STREAM' by 'Coda' 0s on 'BLOODY STREAM' (from its album's page)
-4903s list #4 of 45 stands in (dir 0, found out now)
-4902s album pages for '裏切り者のレクイエム - Diavolo Ver.': 2 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 28 rows, 28 to play ['裏切り者のレクイエム Diavolo Ver. - Ur' by 'Yugo Kanno' 0s; 'profezia' by 'Yugo Kanno' 0s; 'diavolo' by 'Yugo Kanno' 0s] | '裏切り者のレクイエム' 3 rows, 3 to play ['裏切り者のレクイエム' by 'ハセガワダイスケ' 0s; '裏切り者のレクイエム- English Ver.-' by 'ハセガワダイスケ' 0s; '裏切り者のレクイエム (Instrumental)' by 'ハセガワダイスケ' 0s]
-4902s want '裏切り者のレクイエム - Diavolo Ver.' / 'Yugo Kanno' 224s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (Vol.3': took SONG '裏切り者のレクイエム Diavolo Ver. - Uragirimonono ' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4901s list #5 of 45 stands in (dir 0, found out now)
-4901s list #5 of 45 stands in (dir 0, found out now)
-4901s album pages for 'incursione': 2 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 26 rows, 26 to play ['meraviglia' by 'Yugo Kanno' 0s; 'coercizione' by 'Yugo Kanno' 0s; 'puro' by 'Yugo Kanno' 0s]
-4901s want 'incursione' / 'Yugo Kanno' 145s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (Vol.2': took SONG 'incursione' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4899s album pages for '裏切り者のレクイエム - Giorno Ver.': 1 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 28 rows, 28 to play ['裏切り者のレクイエム Diavolo Ver. - Ur' by 'Yugo Kanno' 0s; 'profezia' by 'Yugo Kanno' 0s; 'diavolo' by 'Yugo Kanno' 0s]
-4899s want '裏切り者のレクイエム - Giorno Ver.' / 'Yugo Kanno' 219s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (Vol.3': took SONG '裏切り者のレクイエム Giorno Ver. - Uragirimonono R' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4898s album pages for 'ジョジョ〜その血の運命': 4 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -The anthol' 8 rows, 8 to play ['ジョジョ〜その血の運命〜 Archetype Mix V' by 'HIROAKI TOMMY TO' 0s; 'Fire of Soul' by 'HIROAKI TOMMY TO' 0s; 'ゴォ!ウエストォォォッ!(GO WEST)' by 'HIROAKI TOMMY TO' 0s] | 'ジョジョ～その血の運命～(カラオケ)[原曲歌手:富永TOMMY弘明]' 1 rows, 1 to play ['ジョジョ～その血の運命～(カラオケ)[原曲歌手:富永TO' by '歌っちゃ王' 0s] | 'ジョジョ～その血の運命～(ガイド無しカラオケ)[原曲歌手:富永TOMMY' 11 rows, 11 to play ['ジョジョ～その血の運命～ (原曲歌手:富永TOMMY弘明' by '歌っちゃ王' 0s; 'ジョジョ～その血の運命～ +1Key(原曲歌手:富永TO' by '歌っちゃ王' 0s; 'ジョジョ～その血の運命～ +2Key(原曲歌手:富永TO' by '歌っちゃ王' 0s]
-4898s want 'ジョジョ〜その血の運命' / 'Hiroaki Tommy Tominaga' 262s on 'ジョジョ〜その血の運命': none of 22 rows [ALBUM 'JOJO SONO CHINO SADAME' by '' 0s; PODCAST_EPISODE 'Episode 15 - Jojo’s Bizarre Adventure, P' by '에피소드' 0s; SONG 'ジョジョ〜その血の運命〜 Archetype Mix Ver.' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'Fire of Soul' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'ゴォ!ウエストォォォッ!(GO WEST)' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG '未来への遺産-Jonathan's Ballad-' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'ジョジョ〜その血の運命〜 Archetype Mix Ver. ORIGINAL' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'Fire of Soul ORIGINAL KARAOKE' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th']
-4895s list #4 of 45 stands in (dir 1, Spotify went on, found out now)
-4892s album pages for '高潔なる教皇': 1 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Stardust C' 23 rows, 23 to play ['旅立ち - Tabidachi' by 'Yugo Kanno' 0s; '紫の茨 - Murasakino Ibara' by 'Yugo Kanno' 0s; '銀のツイスト - Ginno Twist' by 'Yugo Kanno' 0s]
-4892s want '高潔なる教皇' / 'Yugo Kanno' 174s on 'ジョジョの奇妙な冒険 スターダストクルセイダース O.S': took SONG '高潔なる教皇 - Kouketsunaru Kyoukou' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -St' (from its album's page)
-4892s list #5 of 45 stands in (dir 0, found out now)
-4890s album pages for 'CRAZY NOISY BIZARRE TOWN': 2 albums answered, opened 'CRAZY NOISY BIZARRE TOWN' 4 rows, 4 to play ['CRAZY NOISY BIZARRE TOWN' by 'THE DU' 0s; 'CRAZY NOISY BIZARRE TOWN ～ED' by 'THE DU' 0s; 'CRAZY NOISY BIZARRE TOWN (IN' by 'THE DU' 0s]
-4890s want 'CRAZY NOISY BIZARRE TOWN' / 'THE DU' 186s on 'CRAZY NOISY BIZARRE TOWN': took SONG 'CRAZY NOISY BIZARRE TOWN' by 'THE DU' 0s on 'CRAZY NOISY BIZARRE TOWN' (from its album's page)
-4890s list #10 of 45 stands in (dir 0, found out now)
-4889s list #10 of 45 stands in (dir 0, found out now)
-4889s album pages for 'chase': 3 albums answered, opened 'chase' 4 rows, 4 to play ['chase' by 'batta' 0s; 'chase ～Acoustic Ver.～' by 'batta' 0s; 'chase (Instrumental)' by 'batta' 0s] | 'Bug's Bootleg II' 13 rows, 13 to play ['URBAN CROWS (2025.09.30 稲毛K'' by 'batta' 0s; '哀しみに唾を吐いて (2025.09.30 稲毛K's ' by 'batta' 0s; 'アフターライフ (2025.09.30 稲毛K's Dr' by 'batta' 0s] | 'Log (Live at Inage K's Dream, Chiba,' 8 rows, 8 to play ['Intro (Live at 稲毛K's Dream, ' by 'batta' 0s; '天気予報 (Live at 稲毛K's Dream, 千' by 'batta' 0s; 'ギビトゥミ (Live at 稲毛K's Dream, ' by 'batta' 0s]
-4889s want 'chase' / 'batta' 145s on 'chase': took SONG 'chase' by 'batta' 0s on 'chase' (from its album's page)
-4887s album pages for 'Great Days': 3 albums answered, opened 'Great Days' 3 rows, 3 to play ['Great Days' by 'Karen Aoki 및 Dai' 0s; 'Great Days -English Ver.-' by 'Karen Aoki 및 Dai' 0s; 'Great Days (Instrumental)' by 'Karen Aoki 및 Dai' 0s] | 'The Story of Karen Aoki - 10th Anniv' 16 rows, 16 to play ['Englishman In New York' by 'Karen Aoki' 0s; 'Sugar Cake' by 'Karen Aoki' 0s; 'Summertime' by 'Karen Aoki' 0s]
-4887s want 'Great Days' / 'Karen Aoki' 243s on 'Great Days': took SONG 'Great Days' by 'Karen Aoki 및 Daisuke Has' 0s on 'Great Days' (from its album's page)
-4884s album pages for 'YOU ARE MY WOMAN/アレックス・リード(Song by ハセガワダイスケ)': 2 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Diamond is' 23 rows, 23 to play ['ダイヤモンドは砕けない～メインテーマ～ - Diamon' by 'Yugo Kanno' 0s; '平和な町角 - Heiwana Machikado' by 'Yugo Kanno' 0s; '現れた星屑の男 - Arawareta Hoshikuz' by 'Yugo Kanno' 0s] | 'JOJO'S BIZARRE ADVENTURE -Diamond is' 25 rows, 25 to play ['ダイヤモンドは砕けない～スタンド発動～ - Diamon' by 'Yugo Kanno' 0s; '探求者 - Tankyusya' by 'Yugo Kanno' 0s; '友達!友達? - Tomodachi! Tomodach' by 'Yugo Kanno' 0s]
-4884s want 'YOU ARE MY WOMAN/アレックス・リード(Song by ハセガワダイスケ)' / 'Yugo Kanno' 84s on 'ジョジョの奇妙な冒険 ダイヤモンドは砕けない O.S.T': took SONG 'YOU ARE MY WOMAN/アレックス･リード(Song by ハセガワダ' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Di' (from its album's page)
```

### PASS · youtube music · start times: last songs
```
-4916s video -_3efa5rC00: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 140) after 464 ms [visitor id 0 ms, InnerTubeX answered 350 ms, range past 1 MB came 113 ms]
-4916s video -_3efa5rC00: player had the address after 460 ms, ready to play 19 ms later
-4915s video fJZrmX9oWj4: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 140) after 858 ms [visitor id 0 ms, InnerTubeX answered 391 ms, range past 1 MB came 466 ms]
-4915s video fJZrmX9oWj4: player had the address after 858 ms, ready to play 12 ms later
-4895s video U0TXIXTzJEY: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 399 ms [visitor id 0 ms, InnerTubeX answered 350 ms, range past 1 MB came 49 ms]
-4895s video U0TXIXTzJEY: player had the address after 389 ms, ready to play 52 ms later
-4892s video uz9NT98_ulk: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 379 ms [visitor id 0 ms, InnerTubeX answered 327 ms, range past 1 MB came 52 ms]
-4892s video uz9NT98_ulk: player had the address after 378 ms, ready to play 52 ms later
-4888s video xhGaCddig8k: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 476 ms [visitor id 0 ms, InnerTubeX answered 342 ms, range past 1 MB came 134 ms]
-4888s video xhGaCddig8k: player had the address after 478 ms, ready to play 21 ms later
-4866s video -_3efa5rC00: player had the address after 0 ms, ready to play 156 ms later
-4866s video fJZrmX9oWj4: player had the address after 0 ms, ready to play 66 ms later
-4800s video KK-7kALqM3Q: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 536 ms [visitor id 0 ms, InnerTubeX answered 391 ms, range past 1 MB came 144 ms]
-4800s video KK-7kALqM3Q: player had the address after 538 ms, ready to play 15 ms later
-4664s video cgVFGJGFSrE: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 539 ms [visitor id 0 ms, InnerTubeX answered 403 ms, range past 1 MB came 135 ms]
-4664s video cgVFGJGFSrE: player had the address after 540 ms, ready to play 20 ms later
-4230s video 7oH6bWi6cLE: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 1519 ms [visitor id 0 ms, InnerTubeX answered 728 ms, range past 1 MB came 790 ms]
-4230s video 7oH6bWi6cLE: player had the address after 1519 ms, ready to play 9 ms later
-3069s video cgVFGJGFSrE: player had the address after 0 ms, ready to play 122 ms later
-3068s video 7oH6bWi6cLE: player had the address after 0 ms, ready to play 157 ms later
-223s video KK-7kALqM3Q: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 1094 ms [visitor id 0 ms, InnerTubeX answered 795 ms, range past 1 MB came 299 ms]
-223s video KK-7kALqM3Q: player had the address after 1093 ms, ready to play 18 ms later
-222s video cgVFGJGFSrE: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 689 ms [visitor id 0 ms, InnerTubeX answered 352 ms, range past 1 MB came 337 ms]
-222s video cgVFGJGFSrE: player had the address after 689 ms, ready to play 23 ms later
-205s video fJZrmX9oWj4: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 140) after 1102 ms [visitor id 0 ms, InnerTubeX answered 359 ms, range past 1 MB came 742 ms]
-205s video fJZrmX9oWj4: player had the address after 1101 ms, ready to play 24 ms later
-205s video KK-7kALqM3Q: player had the address after 0 ms, ready to play 72 ms later
-68s video cgVFGJGFSrE: player had the address after 12 ms, ready to play 316 ms later
-45s video fJZrmX9oWj4: player had the address after 0 ms, ready to play 330 ms later
-44s video KK-7kALqM3Q: player had the address after 0 ms, ready to play 457 ms later
```

### PASS · youtube music · ordinary YouTube: official audio of 'BLOODY STREAM'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 450 ms
- 'BLOODY STREAM ORIGINAL KARAOKE' by 'Coda - Topic' 261s, official
- 'BLOODY STREAM' by 'Coda - Topic' 262s, official
- 'Bloody Stream (From "JoJo's Bizarre Adventure". ' by 'Release - Topic' 264s, official
taken: hmpJqJLsR48 'BLOODY STREAM' by 'Coda - Topic' 262s, official
InnerTubeX with a token: itag 251 Opus 138kbps 48kHz, 4208229 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 139 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 36 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 107 ms; past 1 MB: HTTP 403
```

### WARN · youtube music · ordinary YouTube: official audio of '唱'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 9 official, 827 ms
- '【Ado】 Show（唱）' by 'Ado' 190s
- '【LIVE映像】唱  日本武道館 2023.8.30【Ado】' by 'Ado' 204s
- 'Ado - Show [가사/발음/해석]' by '지구의 가사집 [J-POP]' 190s
```

### PASS · youtube music · ordinary YouTube: official audio of 'Ditto'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 582 ms
- 'Ditto' by 'NewJeans' 186s, official
- 'Ditto – 250 Remix' by 'NewJeans' 202s, official
- 'ETA' by 'NewJeans' 152s, official
taken: V6TEcoNUmc8 'Ditto' by 'NewJeans' 186s, official
InnerTubeX with a token: itag 251 Opus 148kbps 48kHz, 3203750 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 134 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 35 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 109 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · ordinary YouTube: a lyric video
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
InnerTubeX with a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 192 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 170 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 116 ms; past 1 MB: HTTP 403
```

### WARN · lyrics · now playing: what was found
```
STOP!海賊版 - 【公式】漫画×Vaundy「ありがとう」
source: YouTube, 36 lines, synced true, word timing false, translated lines 0, pronunciation false, of it by machine 0 lines
credit lines: 0, first sung line at 3743 ms, made for a 137 s recording (song 136 s)
linked by hand: no
last lines: 125654ms #I didn’t read pirated copies today eith | 127781ms STOP! PIRACY! | 129992ms Thank you!
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyric video reading: not asked: waits for Wi-Fi (a video is downloaded)
lyrics lookup times:
pain  /   Vaundy  ：MUSIC VIDEO: first 11.3 s, all 11.3 s
Vaundy pained: first 10.6 s, all 10.6 s
pain  /   Vaundy  ：MUSIC VIDEO: first 2.5 s, all 2.5 s (skipped past)
Vaundy pained: first 5.5 s, all 5.5 s
pain  /   Vaundy  ：MUSIC VIDEO: first 5.7 s, all 5.7 s
Theme of Stone Ocean: first 0.0 s, all 1.8 s (skipped past)
Dummy: first 1.9 s, all 10.7 s
pain  /   Vaundy  ：MUSIC VIDEO: first 3.4 s, all 3.4 s
Vaundy pained: first 3.5 s, all 3.5 s
霜焼/Vaundy: first 2.3 s, all 2.3 s (skipped past)
synced sources asked: lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; none first; asked again for 0 kept songs, 0 of them its lyrics now
synced sources over the last songs:
apple_ttml: shown 0, answered 0, nothing 0, not waited for 0, skipped 0 (of 15 songs)
lyricsplus: shown 5, answered 7, nothing 6, not waited for 2, skipped 0 (of 15 songs)
betterlyrics: shown 0, answered 4, nothing 11, not waited for 0, skipped 0 (of 15 songs)
portato: shown 1, answered 5, nothing 10, not waited for 0, skipped 0 (of 15 songs)
unison: shown 0, answered 1, nothing 14, not waited for 0, skipped 0 (of 15 songs)
ytm_lyrics: shown 0, answered 0, nothing 15, not waited for 0, skipped 0 (of 15 songs)
netease: shown 3, answered 7, nothing 6, not waited for 2, skipped 0 (of 15 songs)
lrclib: shown 1, answered 8, nothing 5, not waited for 2, skipped 0 (of 15 songs)
qq: shown 2, answered 4, nothing 4, not waited for 7, skipped 0 (of 15 songs)
kugou: shown 0, answered 4, nothing 11, not waited for 0, skipped 0 (of 15 songs)
```

### PASS · lyrics · providers: the playing song
```
STOP!海賊版 - 【公式】漫画×Vaundy「ありがとう」
NetEase: 10
QQ Music: 8
best: NetEase · KOKIA - ありがとう・・・ (248 s, synced null)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (80 ms)
lyrics-api.binimum.org 200, 1 results (545 ms)
```

### INFO · lyric video reading · recent readings
```
12-28 10:11 · auto · STOP!海賊版 - 【公式】漫画×Vaundy「ありがとう」 · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-28 10:08 · auto · nmnm - Vaundy「 極楽浄土 」 · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-28 10:02 · auto · TiDE - Ryuko · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-28 08:51 · auto · Yugo Kanno - incursione · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-28 08:50 · auto · Enigma - Modern Crusaders · waits for charging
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
「끝내고 싶어」라고 말하니, 네가 처음으로 웃었어: YOASOBI - 밤을 달리다(夜に駆ける) [가사/발음/한글 자막] (260 s)
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
YOASOBI「밤을 달리다」 Official Music Video (276 s)
[YOASOBI]「밤을 달리다/夜に駆ける」한국어 자막 (278 s)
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
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,62.2,391.1,453.3
plateau: 8.0,622.0,383.1,842.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-426.7,880.0,942.2
picture: shots/t1_cover.jpg
mirror seams: top: across 1.5, around 0.3, mirror texture 12.8; bottom: across 0.0, around 0.0, mirror texture 0.1; left: at the window's border; right: at the window's border
```

### PASS · transitions · 1. portrait: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,706.0,383.1,926.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. landscape: player · cover
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=38.383835, right=0.0)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,113.1,895.3,309.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t2_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 1.5, around 5.3, mirror texture 113.2
```

### PASS · transitions · 2. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=38.383835, right=0.0)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 16.0,321.1,391.1,374.8
strip: 423.1,321.1,944.0,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau -375.1 from its edge)
sheet: -488.9,-488.9,880.0,880.0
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
picture: shots/t3_cover.jpg
mirror seams: top: across 0.1, around 0.0, mirror texture 0.1; bottom: across 0.3, around 0.0, mirror texture 0.3; left: across 0.0, around 2.2, mirror texture 0.0; right: at the window's border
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
