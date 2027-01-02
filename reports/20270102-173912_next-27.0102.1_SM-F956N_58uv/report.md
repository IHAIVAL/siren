# Siren Next self test 27.0102.1 · SM-F956N
2027-01-02 17:35:15 GMT+09:00, 233 s

**0 fail · 6 warn · 58 pass · 4 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | playback | buds | 30 events |  |
| INFO | device | phone and app | 27.0102.1 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 1 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 01-02 17:27:12 low memory |  |
| INFO | device | speed | slow frames 12.9% of 22623, frame ms p50 20.5 / p95 43.5 / p99 64.0 (120 Hz) · start: first frame 0.71 s, home row 1.29 s, fresh row 1.29 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 873x750 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 3 photo crops of 1 photos (1.9 MB), 0 songs, 3 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 1 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 307 ms, film 8634 ms, 4561 KB, 1080x970, c2.qti.avc.encoder | 19191 |
| PASS | player | song share film: the playing song with its clip | 720x1280 -> 1080x1920, 8000 ms long, picture 269 ms, film 4412 ms, 5621 KB, c2.qti.avc.encoder | 4684 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 143 frames · ok the player grew over 42 frames |  |
| PASS | player | round · player · cover | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | Spotify Connect (Speaker), up next 19 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 34 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 1 |  |
| INFO | playback | Siren on the watch | inside: build 239, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/d987 (playing) |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 65 today (9 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 80 |
| PASS | spotify | player state (/me/player) | answered | 302 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 248 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 239 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/59, albums 5/255, artists 5/146, public playlist 50 | 1612 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 20, played again 0, put forward 43 | 880 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 471 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 511 ms, open in 274 ms, 29 s long | 785 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 303 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=2.1 meanErr=164ms snaps=156 |  |
| PASS | spotify | home recent | seen 34 places (front spotify:album), app heard 20 songs, history asked 8 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 54 ms, songs 33 ms, page 1132 ms, web motion 239 ms, photo 94 ms) | 2960 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 6817601939, none: no video address on the album page; web: no video, no notes; kept 15 | 3295 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 3 | 1574 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 924 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 790 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 71 ms (7211 KB/s, 59 times what it needs) | 1143 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting always, button on, network not metered, 0 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 796 |
| SKIP | youtube music | signed-in player (InnerTubeX) | signed in; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 839 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 0, videos 0, artists 0, albums 1, playlists 2; plain: 1 card, shelves [], | 2510 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | 1 events |  |
| PASS | youtube music | ordinary YouTube: official audio of 'BLOODY STREAM' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 4606 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 686 |
| PASS | youtube music | ordinary YouTube: official audio of 'Ditto' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1798 |
| PASS | youtube music | ordinary YouTube: a lyric video | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1321 |
| PASS | lyrics | now playing: what was found | Tistory · BetterLyrics: 32 lines synced, 32 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 22 candidates | 3995 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 475 |
| WARN | lyric video reading | recent readings | last: no video last time (kept 14 days) (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 57 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 16 lyric videos | 985 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1367 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 403 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 85 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 3294 |
| SKIP | lyric video reading | models: a drawn Korean line | a reading is going on (not read now) | 90001 |
| PASS | transitions | 1. portrait | 749x872dp, kept |  |
| PASS | transitions | 1. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 872x749dp, kept |  |
| PASS | transitions | 2. landscape: player · cover | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape: player · lyrics | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. folded | 391x959dp, kept |  |
| PASS | transitions | 3. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 4. portrait | skipped |  |
| SKIP | transitions | 5. landscape | skipped |  |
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

### INFO · playback · buds
```
buds: -441.3s session playing, here
buds: -440.7s session paused, here
buds: -438.9s session playing, here
buds: -425.7s session paused, here
buds: -421.1s session playing, here
buds: -420.4s session paused, here
buds: -419.0s session playing, here
buds: -406.0s session paused, here
buds: -399.3s session playing, here
buds: -398.8s session paused, here
buds: -394.5s session playing, here
buds: -389.2s session paused, here
buds: -389.1s session playing, remote
buds: -387.7s session paused, remote
buds: -384.5s session playing, remote
buds: -383.6s session paused, remote
buds: -329.6s Bluetooth output left: LE headset
buds: -328.7s Bluetooth output left: A2DP
buds: -298.0s session playing, remote
buds: -293.6s session paused, here
buds: -293.6s session playing, here
buds: -290.2s session paused, here
buds: -288.9s session playing, remote
buds: -286.4s session playing, here
buds: -283.9s session paused, here
buds: -282.6s session playing, remote
buds: -276.9s session playing, here
buds: -271.8s session paused, here
buds: -270.7s session playing, remote
buds: -127.6s clip started, muted
```

### INFO · device · phone and app
```
app: Siren Next 27.0102.1 (code 239, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 95 KB, now_playing_widget 1 KB, AwOriginVisitLoggerPrefs 1 KB
same songs written down: 34 pairs
on-device sound (core): 44100 Hz, 498 ms ahead, 87 ms to the ear, 0 underruns
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 873x750dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: Wi-Fi
playing: Billyrrom - Mirror Ball (SPOTIFY, 244 s, playing)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 873x750dp
NowPlayingCard22 #1388: min 402x448, max 402x448 dp, sizes 402x448, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=16, hsCurrentOrientation=1, hsForcedOrientation=1, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@ed12fe9, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@2e0946e, semWidgetStyle=1
```

### INFO · device · crashes and freezes
```
01-02 17:27:12 · low memory · importance 400
01-02 17:27:07 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
01-02 17:27:07 · closed by the user · importance 125 · [FORCE STOP] stop io.github.ihaival.siren.next due to from pid 7054 (com.android.settings)
01-02 17:25:58 · closed by the user · importance 400 · [REMOVE TASK] remove task
01-02 17:25:58 · closed by the user · importance 400 · [REMOVE TASK] remove task
```

### INFO · device · speed
```
slow frames 12.9% of 22623, frame ms p50 20.5 / p95 43.5 / p99 64.0 (120 Hz)
뜨거움: 다른 기록과 견주지 말 것 (HOT, thermal severe: not to be compared with other records)
phone: thermal severe, moderate after 217 s, severe after 417 s; battery 39.3 → 39.7 °C; power saving off; app started 480 s ago
memory: graphics 146 MB, free 3.1 GB → graphics 232 MB, free 3.2 GB; most graphics 313 MB
graphics room: largest built-in display 1856 x 2160, of those on 968 x 2376, window 2160 x 1856, largest drawn by this process 1856 x 2160; a frame of the largest display's size: drawn, in 75.2 ms
drawn by (hints): debug.hwui.renderer empty, ro.hwui.use_vulkan true, ro.hardware.vulkan adreno, ro.hardware.egl adreno; drivers here: libEGL.so, libEGL_adreno.so, libGLESv1_CM.so, libGLESv1_CM_adreno.so, libGLESv2.so, libGLESv2_adreno.so, libGLESv3.so, libvulkan.so, vulkan.adreno.so
as it stands: window 873 x 750 dp, tablet_wide; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify plays on connect; lyrics 32 lines, by the line, translated 32, pronunciation 32; clip 720 x 1280
behind the pages: colour, 100 %
recorded over 480 s, 122 not measured
slow frames, avg ms: delay=11.7 anim=2.3 draw=2.3 sync=0.6 issue=8.5 swap=3.3 gpu=13.0 total=46.2
movements (missed: refreshes without a frame; late: past the deadline):
  page out of its tile x2: 34 frames, missed 156 (82.1 %), 95 in a row | avg wait 42.8, main 14.2 (input 0.0, anim 8.8, layout 0.9, draw 4.5), render 6.9, gpu 3.5, worst 904.3 ms, over 50 ms 5 (delay 4, anim 1) | tap to start median 142, worst 166 ms, at the limit 0, first shown at median 1, worst 5 %, pages made 2, again 5 | values worked out 5 a frame, player composed 2 | line pictures 0, blurs 0 | web at work in 34 | 0.5 s after: 10 frames, late 6, over 2 refreshes 10, longest 211.7ms/166.8 delay=179.7 anim=14.8 draw=5.3 sync=1.4 issue=9.1 swap=1.2 gpu=0.9 [plateau.face 0.0] [stage 0.9] [stage.mirror 0.0] [page.rows 16.1] [page.compose 1.3] [root.compose 4.6]
    95 in a row at 21 to 100 % of its way, ended by 904.3ms/16.4 delay=796.8 anim=27.9 draw=46.9 sync=0.6 issue=16.8 swap=0.8 gpu=15.1 [page.rows 28.7] [page.compose 0.3] [root.compose 3.3], after 11.6ms/16.4 delay=3.0 anim=1.6 issue=4.2 gpu=2.1
    gpu ms: p50 2.0, p90 8.0, p99 15.1, longest 15.1
    RenderThread: ran 202 of 1576 ms, waited for a core 17, slept 1357
    the system says of late frames: app 15, composer 3, other 0 of 34
  page into its tile x1: 28 frames, missed 36 (56.3 %), 12 in a row | avg wait 13.0, main 6.2 (input 0.0, anim 3.8, layout 0.1, draw 2.3), render 14.5, gpu 6.1, worst 83.6 ms, over 50 ms 8 (issue 5, delay 3) | tap to start median 38, worst 38 ms, at the limit 0, first shown at median 64, worst 64 %, pages made 0, again 0 | line pictures 0, blurs 0 | web at work in 28 | 0.5 s after: 8 frames, late 7, over 2 refreshes 8, longest 115.2ms/75.1 delay=26.4 anim=5.8 draw=3.1 issue=60.6 swap=0.6 gpu=1.1 [page.wash 0.0] [root.compose 0.9]
    12 in a row at 0 to 64 % of its way, ended by 77.3ms/41.7 delay=48.1 anim=4.7 draw=4.4 issue=11.3 gpu=8.2 [page.wash 0.0], after 78.3ms/41.7 delay=13.6 anim=18.4 draw=13.9 sync=1.0 issue=24.1 gpu=6.9 [page.wash 0.0] [root.compose 0.1] [page.compose 0.2]
    gpu ms: p50 7.0, p90 9.3, p99 9.8, longest 9.8
    RenderThread: ran 371 of 557 ms, waited for a core 33, slept 153
    the system says of late frames: app 19, composer 8, other 0 of 28
  player drawn ahead x5: 10 frames, missed 9 (47.4 %), 3 in a row | avg wait 22.8, main 5.5 (input 0.5, anim 3.1, layout 0.1, draw 1.8), render 20.8, gpu 5.7, worst 183.6 ms, over 50 ms 6 (issue 4, delay 2) | values worked out 2 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 10 frames, late 2, over 2 refreshes 8, longest 52.4ms/50.2 delay=29.9 anim=7.0 draw=6.1 issue=3.9 gpu=5.0 [plateau.face 0.0]
    3 in a row 0 to 33 ms from its start, ended by 92.6ms/75.0 delay=25.8 input=1.8 anim=10.4 draw=8.2 issue=35.1 gpu=3.1 [plateau.face 0.0], after 183.1ms/58.4 delay=39.5 anim=77.0 layout=14.9 draw=17.1 sync=13.3 issue=16.9 gpu=4.3 [plateau.face 0.0] [stage 1.1] [stage.mirror 0.0] [page.rows 7.3] [page.compose 1.6] [root.compose 4.2]
    gpu ms: p50 5.0, p90 10.5, p99 11.9, longest 11.9
    RenderThread: ran 185 of 222 ms, waited for a core 29, slept 7
    the system says of late frames: app 9, composer 3, other 0 of 10
  player open x4: 122 frames, missed 50 (29.1 %), 7 in a row | avg wait 9.4, main 6.9 (input 0.0, anim 3.4, layout 1.0, draw 2.5), render 6.4, gpu 5.6, worst 636.2 ms, over 50 ms 11 (delay 6, anim 3, issue 1, draw 1) | tap to start median 68, worst 131 ms, at the limit 1, first shown at median 1, worst 100 %, pages made 1, again 6 | values worked out 18 a frame, player composed 13 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 83 frames, late 5, over 2 refreshes 19, longest 81.4ms/83.3 delay=67.4 anim=4.6 draw=1.8 issue=3.9 gpu=3.5 [plateau.face 0.0] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [canvas.ambient 0.0] [root.compose 3.8] [stage 0.1] [page.rows 1.9]
    7 in a row at 59 to 85 % of its way, ended by 107.9ms/83.4 delay=63.7 anim=25.6 draw=7.6 issue=5.3 gpu=5.2 [plateau.face 0.0] [stage 0.1], after 128.0ms/50.0 delay=26.9 anim=23.1 draw=23.7 issue=51.2 gpu=2.1 [stage 0.4] [plateau.face 0.0] [stage.mirror 0.1]
    gpu ms: p50 5.8, p90 8.0, p99 11.3, longest 13.6
    RenderThread: ran 649 of 1728 ms, waited for a core 239, slept 840
    the system says of late frames: app 28, composer 10, other 0 of 122
  player held ready x10: 23 frames, missed 15 (39.5 %), 8 in a row | avg wait 10.7, main 4.8 (input 0.6, anim 1.3, layout 0.1, draw 2.9), render 9.2, gpu 7.5, worst 106.2 ms, over 50 ms 8 (delay 4, issue 2, draw 1, swap/gpu 1) | values worked out 0 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 3 | 0.5 s after: 321 frames, late 23, over 2 refreshes 142, longest 113.7ms/66.7 delay=53.6 anim=8.4 draw=27.7 issue=18.5 swap=0.5 gpu=4.5
    8 in a row 28 to 103 ms from its start, ended by 100.4ms/83.4 delay=71.5 anim=7.7 draw=2.4 sync=3.4 issue=12.7 gpu=2.5, after 92.3ms/24.9 delay=0.5 anim=1.4 draw=24.8 sync=0.5 issue=53.2 gpu=11.5
    gpu ms: p50 5.5, p90 16.0, p99 19.0, longest 19.0
    RenderThread: ran 111 of 281 ms, waited for a core 48, slept 122
    the system says of late frames: app 8, composer 1, other 0 of 23
  player by finger x5: 254 frames, missed 174 (40.7 %), 10 in a row | avg wait 8.5, main 5.9 (input 1.3, anim 2.6, layout 0.1, draw 2.0), render 8.4, gpu 5.8, worst 180.0 ms, over 50 ms 40 (issue 20, delay 13, swap/gpu 4, anim 3) | values worked out 12 a frame, player composed 9 | line pictures 1, blurs 0 | web at work in 0 | 0.5 s after: 87 frames, late 7, over 2 refreshes 71, longest 75.7ms/58.3 delay=32.5 anim=5.5 draw=0.5 sync=5.8 issue=18.4 swap=1.2 gpu=11.7
    10 in a row 489 to 581 ms from its start, ended by 114.5ms/108.3 delay=88.4 input=3.0 anim=3.9 draw=2.4 sync=1.0 issue=8.9 gpu=6.7 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [stage 0.1] [canvas.ambient 0.0], after 180.0ms/16.7 delay=13.1 input=12.9 anim=2.1 draw=1.8 issue=136.8 gpu=11.5
    gpu ms: p50 4.8, p90 11.0, p99 17.5, longest 19.8
    RenderThread: ran 1713 of 3283 ms, waited for a core 473, slept 1097
    the system says of late frames: app 126, composer 47, other 0 of 254
  player close x2: 97 frames, missed 9 (8.5 %), 2 in a row | avg wait 2.5, main 4.2 (input 0.0, anim 2.0, layout 0.0, draw 2.1), render 4.2, gpu 4.4, worst 41.4 ms, over 50 ms 0 | values worked out 13 a frame, player composed 4 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 25 frames, late 4, over 2 refreshes 24, longest 45.4ms/41.7 delay=11.3 issue=4.3 swap=6.7 gpu=18.9 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [root.compose 0.3]
    2 in a row at 100 to 100 % of its way, ended by 32.6ms/33.4 delay=17.1 anim=2.3 draw=1.7 issue=6.7 gpu=2.4 [stage 0.3] [stage.mirror 0.1], after 34.4ms/25.0 delay=0.5 anim=9.2 draw=3.7 issue=18.6 swap=0.6 gpu=2.0 [stage 0.2] [stage.mirror 0.1]
    gpu ms: p50 2.8, p90 11.0, p99 12.2, longest 12.2
    RenderThread: ran 402 of 880 ms, waited for a core 34, slept 445
    the system says of late frames: app 16, composer 6, other 0 of 97
    before it: stood 73702 ms, by finger, pages under it made | stood 269 ms, by finger, pages under it not made
    after it: 4 page effects started, the last 527 ms after it | 15 page effects started, the last 1944 ms after it
  panel by finger x1: 10 frames, missed 6 (37.5 %), 2 in a row | avg wait 10.2, main 9.7 (input 0.2, anim 4.8, layout 0.1, draw 4.6), render 8.1, gpu 3.4, worst 62.0 ms, over 50 ms 2 (issue 1, delay 1) | values worked out 13 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames
    2 in a row 0 to 23 ms from its start, ended by 62.0ms/58.4 delay=24.0 anim=7.0 draw=5.5 issue=11.3 gpu=3.2 [Lyrics.drawRow 0.3] [Lyrics.drawVertices 0.2] [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.1], after 56.3ms/33.4 delay=0.6 input=2.0 anim=12.7 draw=12.8 sync=0.5 issue=26.1 gpu=1.4 [Lyrics.drawRow 0.3] [Lyrics.drawVertices 0.2] [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.1]
    gpu ms: p50 3.8, p90 4.2, p99 4.2, longest 4.2
    RenderThread: ran 6 of 32 ms, waited for a core 0, slept 26
    the system says of late frames: app 5, composer 2, other 0 of 10
  panel down x1: 22 frames, missed 6 (21.4 %), 1 in a row | avg wait 8.4, main 7.1 (input 0.0, anim 3.5, layout 0.1, draw 3.6), render 5.5, gpu 3.5, worst 62.0 ms, over 50 ms 1 (delay 1) | values worked out 125 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 25 frames, late 0, over 2 refreshes 0, longest 11.0ms/16.7 delay=0.7 anim=0.8 draw=0.8 sync=0.7 issue=5.0 swap=0.8 gpu=2.1 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.1]
    1 in a row at 0 to 0 % of its way, ended by 43.3ms/50.1 delay=23.1 anim=4.8 draw=4.7 issue=4.5 gpu=4.1 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [plateau.face 0.0] [canvas.ambient 0.1], after 56.3ms/33.4 delay=0.6 input=2.0 anim=12.7 draw=12.8 sync=0.5 issue=26.1 gpu=1.4 [Lyrics.drawRow 0.3] [Lyrics.drawVertices 0.2] [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.1]
    gpu ms: p50 3.8, p90 4.2, p99 4.2, longest 4.2
    RenderThread: ran 136 of 225 ms, waited for a core 10, slept 79
    the system says of late frames: app 9, composer 5, other 0 of 22
  side info by finger x7: 247 frames, missed 36 (12.7 %), 4 in a row | avg wait 3.0, main 2.9 (input 0.8, anim 1.3, layout 0.1, draw 0.7), render 6.6, gpu 7.1, worst 59.9 ms, over 50 ms 7 (delay 3, draw 2, issue 2) | values worked out 1 a frame, player composed 0 | line pictures 1, blurs 0 | web at work in 4 | 0.5 s after: 101 frames, late 18, over 2 refreshes 48, longest 49.4ms/50.0 delay=18.1 anim=0.5 sync=0.7 issue=10.0 gpu=11.7
    4 in a row 22 to 63 ms from its start, ended by 59.9ms/58.3 delay=39.2 input=0.9 anim=3.2 draw=2.6 issue=6.8 swap=0.5 gpu=6.7, after 55.0ms/25.0 delay=2.4 input=1.0 anim=17.8 draw=21.3 issue=5.0 gpu=7.0
    gpu ms: p50 7.0, p90 9.0, p99 14.8, longest 17.0
    RenderThread: ran 1081 of 1846 ms, waited for a core 187, slept 579
    the system says of late frames: app 38, composer 15, other 0 of 247
  side info up x2: 67 frames, missed 1 (1.5 %), 1 in a row | avg wait 1.4, main 2.1 (input 0.0, anim 1.4, layout 0.1, draw 0.7), render 6.6, gpu 6.5, worst 76.8 ms, over 50 ms 1 (anim 1) | values worked out 2 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 1 | 0.5 s after: 98 frames, late 8, over 2 refreshes 66, longest 66.1ms/75.0 delay=48.4 anim=2.5 issue=4.1 swap=2.7 gpu=7.9
    1 in a row at 100 to 100 % of its way, ended by 76.8ms/41.7 delay=9.9 anim=22.6 draw=21.5 sync=3.1 issue=12.5 gpu=6.9, after 31.1ms/25.0 delay=0.7 anim=1.1 sync=2.0 issue=13.1 gpu=6.7
    gpu ms: p50 6.8, p90 7.3, p99 8.2, longest 8.2
    RenderThread: ran 387 of 610 ms, waited for a core 44, slept 179
    the system says of late frames: app 2, composer 0, other 0 of 67
  side info down x3: 114 frames, missed 7 (5.8 %), 2 in a row | avg wait 2.3, main 2.1 (input 0.0, anim 1.6, layout 0.1, draw 0.4), render 5.9, gpu 7.2, worst 48.7 ms, over 50 ms 0 | values worked out 2 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 140 frames, late 0, over 2 refreshes 34, longest 23.2ms/33.4 delay=1.8 sync=0.8 issue=7.1 gpu=7.1
    2 in a row at 33 to 56 % of its way, ended by 45.1ms/41.7 delay=24.3 anim=3.9 draw=1.2 sync=0.7 issue=7.2 gpu=6.5, after 48.7ms/41.7 delay=11.9 anim=16.2 sync=0.8 issue=14.0 swap=0.6 gpu=5.3
    gpu ms: p50 7.3, p90 8.3, p99 9.5, longest 9.5
    RenderThread: ran 675 of 1011 ms, waited for a core 59, slept 277
    the system says of late frames: app 7, composer 3, other 0 of 114
  side pane out x4: 57 frames, missed 188 (76.7 %), 10 in a row | avg wait 32.1, main 27.3 (input 0.1, anim 8.7, layout 0.1, draw 18.4), render 16.0, gpu 12.9, worst 212.5 ms, over 50 ms 42 (delay 32, draw 5, anim 3, issue 2) | tap to start median 0, worst 2 ms, at the limit 0, first shown at median 26, worst 33 %, pages made 0, again 27 | values worked out 1 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 47 frames, late 24, over 2 refreshes 47, longest 113.9ms/41.7 delay=13.3 anim=0.8 draw=1.4 issue=72.9 gpu=19.4
    10 in a row at 75 to 94 % of its way, ended by 182.8ms/141.7 delay=80.3 anim=21.6 draw=44.2 sync=1.0 issue=22.1 swap=0.5 gpu=13.3 [Lyrics.drawRow 0.5] [Lyrics.drawVertices 0.1] [page.rows 53.6], after 212.5ms/108.3 delay=75.7 anim=24.8 draw=48.8 sync=0.8 issue=48.4 swap=0.6 gpu=13.7 [Lyrics.drawRow 0.7] [Lyrics.drawVertices 0.2] [page.rows 45.5]
    gpu ms: p50 13.3, p90 14.5, p99 16.7, longest 16.7
    RenderThread: ran 846 of 2073 ms, waited for a core 57, slept 1170
    the system says of late frames: app 50, composer 6, other 0 of 57
  side pane in x3: 49 frames, missed 137 (73.7 %), 11 in a row | avg wait 30.7, main 27.4 (input 0.1, anim 8.7, layout 0.1, draw 18.6), render 14.5, gpu 11.8, worst 149.6 ms, over 50 ms 33 (delay 25, draw 6, anim 2) | tap to start median 2, worst 13 ms, at the limit 0, first shown at median 26, worst 26 %, pages made 0, again 23 | values worked out 1 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 41 frames, late 12, over 2 refreshes 41, longest 71.6ms/75.0 delay=38.5 anim=1.3 draw=1.0 sync=0.6 issue=5.8 swap=4.7 gpu=15.0 [page.rows 4.5] [root.compose 4.2]
    11 in a row at 99 to 100 % of its way, ended by 134.5ms/133.3 delay=98.4 anim=2.2 draw=9.3 sync=0.6 issue=12.5 gpu=10.1 [page.rows 34.4], after 136.9ms/50.0 delay=12.1 anim=46.3 draw=49.2 sync=0.8 issue=17.9 swap=0.6 gpu=9.5 [page.rows 34.1]
    gpu ms: p50 12.0, p90 13.5, p99 15.1, longest 15.1
    RenderThread: ran 645 of 1549 ms, waited for a core 33, slept 871
    the system says of late frames: app 43, composer 7, other 0 of 49
over 50 ms in no movement:
  788.6ms/200.0 delay=195.7 anim=17.2 layout=38.3 draw=53.7 sync=1.8 issue=477.6 swap=0.6 gpu=4.2 [plateau.face 0.0] [stage 4.4] [stage.mirror 0.6] [page.rows 38.7] [root.compose 1.6] [page.compose 2.1], 211 ms after the window came
  752.2ms/25.0 delay=737.7 anim=0.9 draw=1.4 issue=3.3 swap=0.7 gpu=8.2, 6028 ms after player held ready
  639.4ms/599.9 delay=123.3 anim=6.6 draw=6.4 sync=35.8 issue=9.0 gpu=8.5 [page.rows 31.5] [root.compose 4.1] [page.compose 0.8] [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0], 336 ms after the window came
  464.3ms/300.3 delay=300.2 anim=114.6 layout=13.4 draw=24.5 issue=8.8 swap=0.5 gpu=1.6 [page.rows 59.7] [root.compose 14.9] [plateau.face 0.0], 399 ms after the window came
  452.2ms/233.4 delay=273.5 anim=28.5 draw=68.4 sync=1.2 issue=77.6 gpu=3.0 [plateau.face 0.0] [page.rows 39.5] [root.compose 4.7] [page.compose 5.7] [stage 0.2] [stage.mirror 0.1], 31 ms after player open
  373.8ms/83.4 delay=291.3 anim=15.5 draw=9.1 issue=56.0 swap=0.8 gpu=1.5 [page.rows 2.8], 1200 ms after the window came
  342.4ms/191.9 delay=176.9 anim=13.4 draw=75.8 sync=0.7 issue=71.8 gpu=3.7 [page.rows 192.5], 800 ms after the window came
  320.4ms/24.9 delay=188.9 anim=50.7 draw=45.5 sync=2.4 issue=16.8 gpu=12.8 [plateau.face 0.0] [stage 7.4] [stage.mirror 0.1], 1150 ms after page out of its tile
  267.6ms/150.0 delay=133.2 anim=5.7 draw=2.0 sync=1.0 issue=121.0 swap=0.5 gpu=4.6 [stage 1.0] [stage.mirror 0.1] [page.rows 0.5], 281 ms after player open
  258.3ms/191.7 delay=111.1 anim=65.8 draw=67.4 sync=0.8 issue=5.5 gpu=6.9 [stage 1.1] [page.rows 7.6] [stage.mirror 0.1] [plateau.face 0.0] [root.compose 1.5] [page.compose 0.7], 147 ms after player open
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 9 times, 7.1 s)
work put off while something moved: 45 times, 2676 ms at most
player standing, face off: 9648 frames, mean 14.5 ms (ui 2.0, render 4.4, gpu 5.4), late 2.3 %, late with a hidden web page at work 12
lyrics drawing: captions drawn 1117 (reading the clock 1073), line layers now 18, lines rasterized 107 (114.1 MB)
lyrics rasters: 0.22 lines / s, evicted before drawn 0; poured backgrounds blurred 19, 0 of them while drawing; drawn before their page was there: 0 on a neighbour's, 0 on none
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  303 ms 104 ms after the window came, 64 stacks
    8x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    5x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in Paint.nGetRunCharacterAdvance)
    3x apply: PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw < PlayerWayKt$$ExternalSyntheticLambda7.invoke < PlayerScreenKt.$r8$lambda$B9ZEpH4GBt0BvUg8uaYUmxYoY7U (in NodeChain.createAndInsertNodeAsChild)
    2x compose: StripKt.NowStrip < PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$BlockPart < PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$282 (in Typeface.createWeightStyle)
  296 ms 911 ms after the window came, 64 stacks
    50x other: SpotifyOpen.open < OpenReader.start < OpenReader.$r8$lambda$5MAmEKSDZL0fu18jdIhhTCc97T8 (in BinderProxy.transactNative)
    10x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    3x other: SpotifyOpen$Page.load < OpenReader.start < OpenReader.$r8$lambda$5MAmEKSDZL0fu18jdIhhTCc97T8 (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
    1x draw: AlbumWashKt.albumWash < AlbumWashKt.$r8$lambda$vWCIyPmx705aUriDoIBSg0GKe20 < AlbumWashKt$$ExternalSyntheticLambda10.invoke (in Color.unbox-impl)
  200 ms 15 ms after the window came, 33 stacks
    15x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    1x compose: PaneRests.px$next < CoverStageKt.restsOf < CoverStageKt.StageBack (in PaneRests.px$next)
    1x compose: UniffiLib.uniffi_siren_ffi_fn_func_timeline_shown < Siren_ffiKt.timelineShown < LyricsTimeline.shown (in UniffiLib.uniffi_siren_ffi_fn_func_timeline_shown)
    1x compose: StripKt.NowStrip < PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$BlockPart < PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$282 (in InspectableValueKt.getNoInspectorInfo)
  802 ms in page out of its tile, at 23 to 100 % of its way, 64 stacks
    43x waits for work: MediaDrm.native_setup < MediaDrm.<init> < MediaDrmBridge.<init> (in MediaDrm.native_setup)
    20x waits for work: MediaDrm.isCryptoSchemeSupportedNative < MediaDrm.isCryptoSchemeSupported < MediaDrmBridge.k (in MediaDrm.isCryptoSchemeSupportedNative)
    1x waits for work: MediaDrm.isCryptoSchemeSupportedNative < MediaDrm.isCryptoSchemeSupported < MediaDrmBridge.create (in MediaDrm.isCryptoSchemeSupportedNative)
  177 ms in page out of its tile, at 92 to 100 % of its way, 40 stacks
    6x other: ArtistKeep.load < ArtistKeep.file < ArtistSoon.$r8$lambda$hWgmBvHamBhO97hRAzzfgF77UdA (in String.fastSubstring)
    3x other: UniffiLib.uniffi_siren_ffi_fn_constructor_canvasfile_open < CanvasFile$Companion.open < CanvasRecord.$r8$lambda$ut9wYpJoXlj5d7QoIhzYyTG_URA (in UniffiLib.uniffi_siren_ffi_fn_constructor_canvasfile_open)
    2x other: SirenApp.gate < SirenApp.access$gate < SirenApp$onCreate$132$1.emit (in SirenApp.gate)
    2x other: UniffiLib.uniffi_siren_ffi_fn_method_sirenlink_state_changed < SirenLink.stateChanged < Link$install$4$1.emit (in UniffiLib.uniffi_siren_ffi_fn_method_sirenlink_state_changed)
  171 ms in page out of its tile, at 100 to 100 % of its way, 44 stacks
    7x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    7x other: PlaybackService.onCreate (in BinderProxy.transactNative)
    2x draw: Blur.boxV < Blur.box3 < Blur.soft (in Blur.boxV)
    2x notices: Lives.changed < Lives.$r8$lambda$SMmV8rgmOG2R-EI04dCF90Kqua4 < Lives$$ExternalSyntheticLambda3.invoke (in ScatterSetWrapper$iterator$1.create)
  189 ms 966 ms after page out of its tile, 27 stacks
    11x other: LocalVoice$Wifi.keep < SirenApp$losslessOf$7.invoke < PhoneLossless.sounds (in BinderProxy.transactNative)
    2x other: StorePlayer.changed < SirenApp.gate < SirenApp.access$gate (in ContainerHelpers.binarySearch)
    2x other: UniffiLib.uniffi_siren_ffi_fn_func_apple_norm < Siren_ffiKt.appleNorm < ArtistArt.norm (in UniffiLib.uniffi_siren_ffi_fn_func_apple_norm)
    1x other: LocalFocus.request < PhoneLossless.sounds < PhoneLossless.heard (in BinderProxy.transactNative)
  122 ms 78 ms after page out of its tile, 26 stacks
    10x other: BinderProxy.transactNative < BinderProxy.transact < INotificationManager$Stub$Proxy.enqueueNotificationWithTag (in BinderProxy.transactNative)
    1x compose: PartsKt.FoldingRail_z_eaty8$lambda$5$0$0 < PartsKt.$r8$lambda$WBI_Mxz7nK4Ud8s6CZqItZTdrsc < PartsKt$$ExternalSyntheticLambda79.invoke (in SlotTableKt.search)
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in MeasureAndLayoutDelegate.getRemeasureCanAffectParentSize)
    1x layout: PlayerWayKt.$r8$lambda$XCdU67s_2SAsV61rKAvAZW2lpSA < PlayerWayKt$$ExternalSyntheticLambda0.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in NodeCoordinator.getDensity)
  54 ms 911 ms after page out of its tile, 10 stacks
    10x other: HandlerThread.getLooper < WearableListenerService.getLooper < WearableListenerService.onCreate (in Object.wait)
  54 ms in page into its tile, at 36 to 68 % of its way, 10 stacks
    4x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    3x waits for work: HandlerThread.getLooper < y92.c < xf2.get (in Object.wait)
    1x other: InnerNodeCoordinator.<init> < NodeChain.<init> < LayoutNode.<init> (in InnerNodeCoordinator.<init>)
    1x other: NodeCoordinator.<init> < InnerNodeCoordinator.<init> < NodeChain.<init> (in NodeCoordinator.<init>)
  39 ms in page into its tile, at 100 to 100 % of its way, 5 stacks
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: CancellableContinuationImpl.trySuspend < CancellableContinuationImpl.getResult < BufferedChannel$BufferedChannelIterator.hasNextOnNoWaiterSuspend (in AtomicIntegerFieldUpdater$AtomicIntegerFieldUpdaterImpl.get)
    1x coroutine: NodeCoordinator.isTransparent < SemanticsNode.isTransparent$androidx_compose_ui_ui < SemanticsOwnerKt.isHidden (in NodeCoordinator.isTransparent)
    1x apply: NodeCoordinator.releaseLayer < NodeCoordinator.onRelease < LayoutNode.onRelease (in NodeCoordinator.releaseLayer)
  85 ms 535 ms after page.wash, 12 stacks
    3x apply: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke (in LayoutNode$$ExternalSyntheticLambda0.invoke)
    2x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke (in CompositionImpl.createSlotStorage)
    1x other: ScatterMap.get < SnapshotStateObserver$ObservedScopeMap.recordInvalidation < SnapshotStateObserver.drainChanges (in ScatterMap.get)
    1x compose: FrameKt.PageFrame-24LpK50 < DetailKt.CoverPageFrame$lambda$5$4$0 < DetailKt.$r8$lambda$iliacrXEVVQwwhPfrzXkQcSAFYM (in SlotWriter.moveGroupGapTo)
  71 ms 4 ms after page.wash, 17 stacks
    13x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: MotionDurationScale$DefaultImpls.fold < MotionDurationScaleImpl.fold < CombinedContext.fold (in MotionDurationScale$DefaultImpls.fold)
    1x compose: SlotTableKt.auxIndex < SlotTableKt.access$auxIndex < SlotReader.aux (in SlotTableKt.auxIndex)
    1x compose: HomePartsKt.homeItems < UnifiedHomeKt.UnifiedHomePage$lambda$6$0 < UnifiedHomeKt.$r8$lambda$e2IDV1f_YeSJZZ6WRCxGtr9oLzQ (in ArrayList.toArray)
  49 ms 10 ms after page.wash, 7 stacks
    2x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    2x coroutine: UnifiedHomeKt$rememberSpotifyHomeState$2$1.invokeSuspend (in Thread.nativeCreate)
    1x other: SemanticsModifierNode.getShouldMergeDescendantSemantics < SemanticsNode.findSemanticsModifierNodeToGetBounds < SemanticsNode.findCoordinatorToGetBounds$androidx_compose_ui_ui (in SemanticsModifierNode.getShouldMergeDescendantSemantics)
    1x coroutine: UnifiedHomeKt$rememberRowState$2$1.invokeSuspend < UnifiedHomeKt$rememberRowState$2$1.invoke < PageLifeKt$PageEffect$3$1$1$1.invokeSuspend (in Thread.nativeCreate)
  468 ms in player open, at 100 to 100 % of its way, 64 stacks
    63x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x draw: BIcons.render < BIcons.draw < BottomBarKt.BottomBar$lambda$35$12$0$tabs (in Path.nOp)
  277 ms in player open, at 100 to 100 % of its way, 53 stacks
    17x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    4x other: HardwareRenderer.nPause < HardwareRenderer.pause < ViewRootImpl.relayoutWindow (in HardwareRenderer.nPause)
    2x apply: PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw < PlayerWayKt$$ExternalSyntheticLambda7.invoke < PlayerScreenKt.$r8$lambda$B9ZEpH4GBt0BvUg8uaYUmxYoY7U (in Operations$OpIterator.getInt)
    2x layout: HomeKt$RecentTilesLayout$1$1$2$1.measure-3p2s80s < FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke (in Path.nInit)
  83 ms in player open, at 66 to 90 % of its way, 17 stacks
    6x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Page.<init> < SpotifyPlayback$Phone.page < uniffiCallbackInterfaceSpotifyShell$page.$r8$lambda$yxc6fkgKHutyovUXwsSqPiOx0Us (in Page.<init>)
    1x other: MyMotionStore$Keys.firstArtist < MyMotionStore$Keys.name < MyMotionStore.songBind (in String.indexOf)
    1x other: NowPlayingWidget$Companion$follow$1.invokeSuspend$none < NowPlayingWidget$Companion$follow$1.access$invokeSuspend$none < NowPlayingWidget$Companion$follow$1$5.emit (in LimitedDispatcher$Worker.<init>)
  138 ms 150 ms after player open, 23 stacks
    8x apply: HardwareRenderer.nDetachSurfaceTexture < HardwareRenderer.detachSurfaceTexture < TextureLayer.detachSurfaceTexture (in HardwareRenderer.nDetachSurfaceTexture)
    8x layout: BottomBarKt$WhileSeen$2$1.measure-3p2s80s < LibrarySideKt.$r8$lambda$vMfYg6ydBZgkvAUAvDpoexaXK3A < LibrarySideKt$$ExternalSyntheticLambda20.invoke (in Paint.nGetRunCharacterAdvance)
    1x coroutine: NodeCoordinator.isTransparent < SemanticsNode.isTransparent$androidx_compose_ui_ui < SemanticsOwnerKt.isHidden (in NodeCoordinator.isTransparent)
    1x coroutine: ColumnFold$Runs$1$1$1$2.invokeSuspend < ColumnFold$Runs$1$1$1$2.invoke (in TwoWayConverterImpl.getConvertFromVector)
  128 ms 298 ms after player open, 13 stacks
    12x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: NodeCoordinator.isTransparent < SemanticsNode.isTransparent$androidx_compose_ui_ui < SemanticsOwnerKt.isHidden (in NodeCoordinator.isTransparent)
  112 ms 37 ms after player open, 15 stacks
    3x draw: PlateauKt.Plateau_TWEBen0$lambda$32$5$0 < PlateauKt.$r8$lambda$AHiP6ZitD7CSBRjdsieRMRB1Dw4 < PlateauKt$$ExternalSyntheticLambda36.invoke (in PlateauKt.Plateau_TWEBen0$lambda$32$5$0)
    1x compose: CompositionLocalKt.CompositionLocalProvider < SaveableStateHolderImpl.SaveableStateProvider < LazySaveableStateHolder.SaveableStateProvider (in CompositionLocalKt.CompositionLocalProvider)
    1x compose: PartsKt.CoverCard-DzVHIIc < UnifiedPickRowsKt.MarkedCard-rAjV9yQ < UnifiedPickRowsKt.MixesRow_0vH8DBg$lambda$2$4 (in ComposablesKt.getCurrentCompositeKeyHashCode)
    1x apply: PlayerScreenKt.PlayerScreen$lambda$68 < PlayerScreenKt.PlayerScreen$lambda$126$26$0 < PlayerScreenKt.$r8$lambda$S3DbPBStgK72Bbn6Mbpvg8-4uPI (in SnapshotKt.current)
  81 ms in player held ready, 0 to 6 ms from its start, 16 stacks
    12x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: PhoneLossless$device$1.getDeviceId < SpotifyPlayback$Phone.page < uniffiCallbackInterfaceSpotifyShell$page.$r8$lambda$yxc6fkgKHutyovUXwsSqPiOx0Us (in PhoneLossless$device$1.getDeviceId)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x input: NodeCoordinator.ancestorToLocal-S_NoaFU < NodeCoordinator.localPositionOf-S_NoaFU < NodeCoordinator.localPositionOf-R5De75A (in NodeCoordinator.ancestorToLocal-S_NoaFU)
  75 ms in player held ready, 32 to 108 ms from its start, 16 stacks
    13x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x input: UniffiLib.uniffi_siren_ffi_fn_clone_playbrain < PlayBrain.uniffiCloneHandle < PlayBrain.sleep (in UniffiLib.uniffi_siren_ffi_fn_clone_playbrain)
    1x input: StorePlayer.changed < SirenApp.gate < SirenApp.access$gate (in MessageStack.messageMatches)
    1x input: RustBuffer.asByteBuffer < FfiConverterString.lower < Siren_ffiKt.appleNorm (in DirectByteBuffer.<init>)
  68 ms 484 ms after player held ready, 15 stacks
    3x apply: LyricsLazyColumnKt$LyricsLazyColumn$5$1.measure-0kLqBqw (in Operation.executeWithComposeStackTrace)
    2x apply: LyricsRevealKt.LyricsReveal_PHj0pqA$lambda$2$0 < LyricsRevealKt.$r8$lambda$jEmMUCJ5XRcikUZd_7-FkZqb9es < LyricsRevealKt$$ExternalSyntheticLambda1.invoke (in PersistentHashMap.<init>)
    2x layout: LyricsVisualBoundsKt.$r8$lambda$T_AOBt-Xxs0y52f-lHEoUNw0SO0 < LyricsVisualBoundsKt$$ExternalSyntheticLambda0.invoke < LyricsLazyColumnKt$LyricsLazyColumn$5$1.measure-0kLqBqw (in AndroidComposeViewAccessibilityDelegateCompat.notifySubtreeAccessibilityStateChangedIfNeeded)
    1x compose: LyricsRevealKt.LyricsReveal-PHj0pqA < PreparedLineTextKt.PreparedLineContent-eHTjO5g < PreparedLineTextKt.$r8$lambda$MCtU4TeMeiMTH2SVfnANfI6JhB0 (in ScatterMapKt.unloadedCapacity)
  66 ms 965 ms after player held ready, 8 stacks
    2x other: StorePlayer.changed < SirenApp.gate < SirenApp.access$gate (in BinderProxy.transactNative)
    1x other: CanvasStore.takes < CanvasStore.follow < SirenApp$onCreate$132$1.emit (in MatcherNative.matchesImpl)
    1x other: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.ffi_siren_ffi_rustbuffer_alloc (in Structure.layoutChanged)
    1x other: FfiConverterString.toUtf8 < FfiConverterString.lower < Siren_ffiKt.artistTitle (in NativeConverter.setCallbackEncode)
  63 ms 965 ms after player held ready, 7 stacks
    3x other: UniffiLib.ffi_siren_ffi_rustbuffer_alloc < RustBuffer$Companion.alloc-VKZWuLQ$next < FfiConverterString.lower (in UniffiLib.ffi_siren_ffi_rustbuffer_alloc)
    1x other: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.ffi_siren_ffi_rustbuffer_alloc (in ReferenceQueue.poll)
    1x other: StorePlayer.getState < StorePlayer.changed < SirenApp.gate (in SimpleBasePlayer$PositionSupplier.getConstant)
    1x other: UniffiLib.uniffi_siren_ffi_fn_method_motionfile_album_of < MotionFile.albumOf < MotionStore.known (in UniffiLib.uniffi_siren_ffi_fn_method_motionfile_album_of)
  37 ms in side info up, at 100 to 100 % of its way, 4 stacks
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x compose: SongInfoLoad.details < SongInfoLoad.cards < SongInfoKt.SongInfo (in CollectionsKt__CollectionsJVMKt.createListBuilder)
    1x compose: SongInfoKt.$r8$lambda$qBHuscpusOD1OzAPAtBS9rmmQOY < SongInfoKt$$ExternalSyntheticLambda75.invoke < SongInfoKt.Card (in BMPSet.contains)
    1x apply: MutableScatterMap.initializeMetadata < MutableScatterMap.initializeStorage < MutableScatterMap.<init> (in MutableScatterMap.initializeMetadata)
  35 ms in side info up, at 100 to 100 % of its way, 4 stacks
    1x layout: Paint.nGetRunCharacterAdvance < Paint.getRunCharacterAdvance < TextLine.getRunAdvance (in Paint.nGetRunCharacterAdvance)
    1x draw: PlateauKt.FitLabel$lambda$12$0 < PlateauKt.$r8$lambda$lu7yQrxxt9kzjLnNimhixZeEAwg < PlateauKt$$ExternalSyntheticLambda25.invoke (in AndroidParagraph.getLastBaseline)
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Choreographer.doCallbacks < Choreographer.doFrame < Choreographer$FrameDisplayEventReceiver.run (in Choreographer.doCallbacks)
  38 ms 871 ms after side info up, 5 stacks
    1x layout: Paint.getFlags < TextLine.handleText < TextLine.handleRun (in Paint.getFlags)
    1x layout: StateListStateRecord.getModification$androidx_compose_runtime_runtime < SnapshotStateListKt.attemptUpdate < SnapshotStateList.add (in StateListStateRecord.getModification$androidx_compose_runtime_runtime)
    1x layout: Paint.nGetRunCharacterAdvance < Paint.getRunCharacterAdvance < TextLine.getRunAdvance (in Paint.nGetRunCharacterAdvance)
    1x draw: BaseRecordingCanvas.nDrawText < BaseRecordingCanvas.drawText < TextAndroidCanvas.drawText (in BaseRecordingCanvas.nDrawText)
  37 ms 357 ms after side info up, 7 stacks
    1x layout: Paint.nGetRunCharacterAdvance < Paint.getRunCharacterAdvance < TextLine.getRunAdvance (in Paint.nGetRunCharacterAdvance)
    1x layout: LineBreaker.nComputeLineBreaks < LineBreaker.computeLineBreaks < StaticLayout.generate (in LineBreaker.nComputeLineBreaks)
    1x layout: MeasurePassDelegate.getParentData < RowColumnImplKt.getRowColumnParentData < RowColumnMeasurePolicyKt.measure (in MeasurePassDelegate.getParentData)
    1x layout: AndroidComposeView$$ExternalSyntheticLambda9.invoke < MeasureAndLayoutDelegate.measureAndLayout < AndroidComposeView.measureAndLayout (in AndroidComposeView$$ExternalSyntheticLambda9.invoke)
  34 ms 410 ms after side info up, 3 stacks
    2x other: Choreographer$FrameData.setInCallback < Choreographer$CallbackRecord.run < Choreographer.doCallbacks (in Choreographer$FrameData.setInCallback)
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  34 ms in player drawn ahead, 8 to 43 ms from its start, 7 stacks
    6x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Choreographer$FrameData.setInCallback < Choreographer$CallbackRecord.run < Choreographer.doCallbacks (in Choreographer$FrameData.setInCallback)
  93 ms in player by finger, 499 to 592 ms from its start, 21 stacks
    17x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: AppCompatCallbacks.changeIdInChangeList < AppCompatCallbacks.isChangeEnabled < Compatibility.isChangeEnabled (in Arrays.binarySearch0)
    1x other: NodeCoordinator.touchBoundsInRoot < SemanticsNode.getTouchBoundsInRoot < SemanticsOwnerKt.getAllUncoveredSemanticsNodesToIntObjectMap$lambda$0$findAllSemanticNodesRecursive (in NodeCoordinator.touchBoundsInRoot)
    1x other: DisplayEventReceiver.nativeGetLatestVsyncEventData < DisplayEventReceiver.getLatestVsyncEventData < Choreographer$FrameData.update (in DisplayEventReceiver.nativeGetLatestVsyncEventData)
  64 ms in player by finger, 434 to 499 ms from its start, 12 stacks
    11x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: SemanticsNodeKt.SemanticsNode < SemanticsNode.fillOneLayerOfSemanticsWrappers < SemanticsNode.unmergedChildren$androidx_compose_ui_ui (in SemanticsNodeKt.SemanticsNode)
  47 ms in player by finger, 848 to 895 ms from its start, 4 stacks
    2x apply: HardwareRenderer.nDetachSurfaceTexture < HardwareRenderer.detachSurfaceTexture < TextureLayer.detachSurfaceTexture (in HardwareRenderer.nDetachSurfaceTexture)
    1x compose: GapComposerKt.nearestCommonRootOf < GapComposerKt.access$nearestCommonRootOf < GapComposer.recordUpsAndDowns (in GapComposerKt.nearestCommonRootOf)
    1x compose: PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$BlockPart < PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$282 < PlayerScreenKt.$r8$lambda$UxcoTlyk4R333-UZ6MzTYLmbGkM (in AssetManager.nativeGetResourceValue)
  38 ms 36649 ms after player by finger, 8 stacks
    2x compose: PartsKt.aheadOf < QueueRowsKt.Song-yrwZFoE < QueueRowsKt.QueueRow (in GapComposer.updateRememberedValue)
    1x layout: LineBreaker.nComputeLineBreaks < LineBreaker.computeLineBreaks < StaticLayout.generate (in LineBreaker.nComputeLineBreaks)
    1x layout: MeasurePassDelegate.$r8$lambda$cebfX5DBNAxSyK2YIrn2fQUBpbE < MeasurePassDelegate$$ExternalSyntheticLambda1.invoke < SnapshotStateObserver.observeReads (in MeasurePassDelegate.$r8$lambda$cebfX5DBNAxSyK2YIrn2fQUBpbE)
    1x draw: SidePane.Panel$lambda$4$0$1$4$0 < SidePane.$r8$lambda$vR_c5lUgaC8csXhlHqAVpkto8QI < SidePane$$ExternalSyntheticLambda16.invoke (in RenderNode.endRecording)
  38 ms 14 ms after player by finger, 3 stacks
    2x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Trace.beginSection < Recomposer$runRecomposeAndApplyChanges$2.$r8$lambda$sdKIQuFT6MpOW8QdHT9yWSawFoM < Recomposer$runRecomposeAndApplyChanges$2$$ExternalSyntheticLambda0.invoke (in Trace.beginSection)
  36 ms 12461 ms after player by finger, 6 stacks
    1x apply: LyricsLazyColumnKt$LyricsLazyColumn$5$1.measure-0kLqBqw (in Modifier$Node.setParent$androidx_compose_ui_ui)
    1x layout: PathSegmentsBuilder.cubicTo < G2Continuity.createStandardRoundedRectanglePathSegments < AdvancedContinuity.createStandardRoundedRectangleOutline-_93gMUo (in PathSegmentsBuilder.cubicTo)
    1x layout: LyricsVisualBoundsKt.lyricsVisualLayer$lambda$0$0 < LyricsVisualBoundsKt.$r8$lambda$F30hwauPJHFfGFdmttO2xtqWf90 < LyricsVisualBoundsKt$$ExternalSyntheticLambda1.invoke (in Path.nComputeBounds)
    1x draw: PreparedLineTextKt.drawCaption-XO-JAsU < PreparedLineTextKt.PreparedLineContent_eHTjO5g$lambda$5$3$0$2$0 < PreparedLineTextKt.$r8$lambda$o95qlM7fm1sk0LRqTZ2tqm3ukrQ (in BaseRecordingCanvas.nDrawText)
  90 ms in side pane out, at 44 to 84 % of its way, 21 stacks
    2x draw: TileNode.draw (in LayoutNodeDrawScope.draw-eZhPAX0$androidx_compose_ui_ui)
    1x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda65.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in MeasuredText.<init>)
    1x compose: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda46.invoke (in ComposableLambdaImpl.invoke)
    1x compose: PartsKt.keepRailText-una6rus < PartsKt.CoverCard-DzVHIIc < UnifiedPickRowsKt.MixCard-6a0pyJM (in PartsKt.keepRailText-una6rus)
  84 ms in side pane out, at 84 to 96 % of its way, 19 stacks
    2x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda65.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in BoringLayoutFactory33.isBoring)
    1x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda46.invoke (in MeasurePassDelegate.forEachChildAlignmentLinesOwner)
    1x compose: ImagesKt.ArtPicture < ImagesKt.Art < UnifiedPickRowsKt.MixArt-ziNgDLE (in LayerOutsets.equals)
    1x layout: UnifiedPickRowsKt.$r8$lambda$zN-OAVBsqbC8f2__iTplmcVu5is < UnifiedPickRowsKt$$ExternalSyntheticLambda19.invoke (in AndroidComposeView.forceMeasureTheSubtree)
  83 ms in side pane out, at 42 to 81 % of its way, 18 stacks
    2x compose: PartsKt.CoverCard-DzVHIIc < UnifiedPickRowsKt.MarkedCard-rAjV9yQ < UnifiedPickRowsKt.MixesRow_0vH8DBg$lambda$2$4 (in Shadow.<init>)
    2x draw: TileNode.draw (in LinearGradient.<init>)
    1x compose: FrameKt.Badge < FrameKt.SourceBadge < SearchPartsKt.SourceMarks-uFdPcIQ (in CombinedModifier.equals)
    1x apply: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda46.invoke (in Operation$UpdateValue.execute)
  93 ms in side pane in, at 0 to 4 % of its way, 25 stacks
    19x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x input: PlayerMotion.toggleAside < PlayBar.invoke$lambda$15$0$0$0$1$1$0 < PlayBar.$r8$lambda$q_-fuaZKE9n0QTYaTw7vUrzbH50 (in PlayerMotion.toggleAside)
    1x coroutine: GraphicsLayerOwnerLayer.updateMatrix < GraphicsLayerOwnerLayer.getMatrix-sQKQjiQ < GraphicsLayerOwnerLayer.mapBounds (in GraphicsLayerOwnerLayer.updateMatrix)
    1x coroutine: AccessibilityEvent.getEventType < ViewRootImpl.requestSendAccessibilityEvent < ViewGroup.requestSendAccessibilityEvent (in AccessibilityEvent.getEventType)
  69 ms in side pane in, at 40 to 76 % of its way, 16 stacks
    3x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda65.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in MutableVector$MutableVectorList.get)
    1x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda46.invoke (in Placeable.onMeasuredSizeChanged)
    1x compose: PartsKt.FoldingRail_z_eaty8$lambda$5$0$0 < PartsKt.$r8$lambda$WBI_Mxz7nK4Ud8s6CZqItZTdrsc < PartsKt$$ExternalSyntheticLambda79.invoke (in GapComposer.currentCompositionLocalScope)
    1x compose: SearchPartsKt.SourceMarks-uFdPcIQ < UnifiedPickRowsKt.MarkedCard-rAjV9yQ < UnifiedPickRowsKt.MixesRow_0vH8DBg$lambda$2$4 (in ContextThemeWrapper.getResources)
  68 ms in side pane in, at 99 to 100 % of its way, 16 stacks
    2x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda46.invoke (in Placeable.onMeasuredSizeChanged)
    2x draw: TileNode.draw (in AndroidColor_androidKt.toSupportedColorLong-8_81llA)
    1x layout: HomeKt$RecentTilesLayout$1$1$2$1.$r8$lambda$24Y3AT8gOM8zaaREIN91jT7S1ac < HomeKt$RecentTilesLayout$1$1$2$1$$ExternalSyntheticLambda0.invoke < FrameKt.rowsTimed$lambda$0$0 (in GraphicsLayerOwnerLayer.updateMatrix)
    1x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0$1 < PartsKt.$r8$lambda$K1An-NQyEZLQvaUpEIDxaAvnCkw < PartsKt$$ExternalSyntheticLambda80.invoke (in RectManager.hasPositionalLayerTransformations)
  51 ms 13821 ms after side info by finger, 8 stacks
    1x compose: QueueRowsKt.Song-yrwZFoE < QueueRowsKt.QueueRow < QueueRowsKt.QueueRows$lambda$10$0$0$2 (in PaddingElement.<init>)
    1x layout: GapComposer$CompositionContextImpl.getStackTraceEnabled$androidx_compose_runtime_runtime < GapComposer.getErrorContext$androidx_compose_runtime_runtime < GapComposer.<init> (in GapComposer$CompositionContextImpl.getStackTraceEnabled$androidx_compose_runtime_runtime)
    1x compose: Images.getVersion < ImagesKt.rememberPicture < ImagesKt.Art (in SnapshotMutableStateImpl.getValue)
    1x layout: AccessibilityManager.isEnabled < ComposeViewContext.isAccessibilityEnabled$androidx_compose_ui_ui < AndroidComposeViewAccessibilityDelegateCompat.isAccessibilityEnabled (in AccessibilityManager.isEnabled)
  34 ms 13895 ms after side info by finger, 5 stacks
    2x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: Recomposer.getHasSchedulingWork < Recomposer.awaitWorkAvailable < Recomposer.access$awaitWorkAvailable (in Recomposer.getHasSchedulingWork)
    1x notices: NodeCoordinator$$ExternalSyntheticLambda3.invoke < SnapshotStateObserver.observeReads < NodeCoordinator.updateLayerParameters (in NodeCoordinator$$ExternalSyntheticLambda3.invoke)
    1x compose: PlateauKt.Plateau_TWEBen0$lambda$23$0 < PlateauKt.$r8$lambda$LyIjwIPChoyDqRLC5X7BnbRrLG4 < PlateauKt$$ExternalSyntheticLambda60.invoke (in PlateauKt.Plateau_TWEBen0$lambda$23$0)
  65 ms 5875 ms after side pane out, 17 stacks
    16x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x notices: SnapshotStateObserver$ObservedScopeMap.getValueToScopes-afanTW4 < SnapshotStateObserver$ObservedScopeMap.recordInvalidation < SnapshotStateObserver.drainChanges (in SnapshotStateObserver$ObservedScopeMap.getValueToScopes-afanTW4)
  56 ms 2030 ms after side pane out, 14 stacks
    13x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: CombinedContext.get < DispatchedTask.run < AndroidUiDispatcher.performTrampolineDispatch (in CombinedContext.get)
  45 ms 5962 ms after side pane out, 10 stacks
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Region.nativeOp < Region.op < SemanticRegionImpl.intersect (in Region.nativeOp)
    1x coroutine: UniffiLib.uniffi_siren_ffi_fn_method_spotifyplayer_remote_volume < SpotifyPlayer.remoteVolume < SpotifyPlayback.getRemoteVolume (in UniffiLib.uniffi_siren_ffi_fn_method_spotifyplayer_remote_volume)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 12.0, 145.2, 3142.1
  Lyrics.measure: 3.8, 45.8, 308.8
  root.compose: 1.2, 9.6, 111.8
  Lyrics.drawRow: 0.1, 7.7, 70.7
  stage: 0.2, 8.3, 69.6
  page.compose: 1.0, 20.0, 62.6
  Lyrics.drawVertices: 0.0, 6.7, 32.6
  stage.mirror: 0.1, 0.3, 5.5
  Lyrics.prefetchTexture: 0.1, 0.2, 1.8
  canvas.ambient: 0.0, 0.2, 1.0
main-thread log off (Settings > Debug)

this start: first frame 0.71 s, home row 1.29 s, fresh row 1.29 s
last starts:
  12-29 20:08 first frame 1.84 s, home row 2.29 s, fresh row 7.08 s
  12-29 23:14 first frame 0.46 s, home row 0.94 s, fresh row 1.05 s
  12-29 23:26 first frame 0.59 s, home row 0.80 s, fresh row 0.90 s
  12-29 23:39 first frame 0.55 s, home row 0.84 s, fresh row 0.96 s
  01-02 17:27 first frame 0.71 s, home row 1.29 s, fresh row 1.29 s
```

### INFO · device · lyrics page frames
```
player standing, face off: 9648 frames, mean 14.5 ms (ui 2.0, render 4.4, gpu 5.4), late 2.3 %, late with a hidden web page at work 12
lyrics drawing: captions drawn 1117 (reading the clock 1073), line layers now 18, lines rasterized 107 (114.1 MB)
lyrics rasters: 0.22 lines / s, evicted before drawn 0; poured backgrounds blurred 19, 0 of them while drawing; drawn before their page was there: 0 on a neighbour's, 0 on none
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 873x750 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,872.7,749.9
pane: 0.0,757.9,872.7,1507.8
cover: 0.0,921.6,436.4,1358.0
plateau: 452.4,1060.0,856.7,1290.0
strip: 452.4,1302.0,856.7,1358.0
clip box: 0.0,757.9,436.4,1507.8 (melt 12.0, plateau 16.0 from its edge)
sheet: -545.5,376.2,981.8,1903.4
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 16 of 16 songs' mirrors on the phone, 8 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 527 ms, film 4954 ms, 4365 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 219 ms, film 4543 ms, 2876 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 307 ms, film 8634 ms, 4561 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 143 frames
ok the player grew over 42 frames
info largest move of the pane in one frame 758dp
info music bar 387–740dp → 387–740dp
```

### PASS · player · round · player · cover
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,163.7,436.4,600.1
plateau: 452.4,302.1,856.7,532.1
strip: 452.4,544.1,856.7,600.1
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau 16.0 from its edge)
sheet: -545.5,-381.7,981.8,1145.5
Canvas: clip 720x1280, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.0, around 0.0, mirror texture 13.9; bottom: across 0.1, around 0.2, mirror texture 17.7; left: at the window's border; right: across 2.0, around 1.8, mirror texture 8.0
```

### PASS · player · round · player · lyrics
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,29.9,436.4,466.3
plateau: 16.0,499.9,420.4,729.9
strip: 452.4,673.9,856.7,729.9
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-515.6,981.8,1011.7
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,29.9,436.4,466.3
plateau: 16.0,499.9,420.4,729.9
strip: 452.4,673.9,856.7,729.9
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-515.6,981.8,1011.7
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · player · queue
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,29.9,436.4,466.3
plateau: 16.0,499.9,420.4,729.9
strip: 452.4,673.9,856.7,729.9
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-515.6,981.8,1011.7
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,29.9,436.4,466.3
plateau: 16.0,499.9,420.4,729.9
strip: 452.4,673.9,856.7,729.9
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-515.6,981.8,1011.7
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 162 s of 244 s
shuffle false, repeat OFF
output: Spotify Connect (Speaker)
from: ALBUM, up next 19 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 82, file true, key true, newer one waits false
  started again 0, rests 0, ready after 2286 ms, after a rest not yet
  listed: devices 2, of its name 1, usable 1 (Speaker)
  quality not known, said lossless 24 bit, loudness as it comes
  sound: 44100 Hz, 59 s came, breaks 0, told 0 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is not measured
  controls: play ok 43 ms, pause ok 30 ms, play ok 24 ms, pause ok 32 ms, play ok 32 ms, pause ok 73 ms, pause ok 57 ms, pause ok 20 ms, pause ok 22 ms, pause ok 28 ms; others: none; can pause seek seek_forward seek_backward skip_next skip_prev add_to_queue; its volume 100
Connect (last 10): -513s answer no session | -491s answer Speaker/d987 playing=true | -490s other device followed over the link | -479s other device followed by asking Spotify | -479s answer this phone playing=false | -421s answer Speaker/d987 playing=true | -418s other device followed over the link
media keys and session (last 10): -510s connected io.github.ihaival.siren.next | -510s connected io.github.ihaival.siren.next | -510s connected com.samsung.wearable.watch7plugin
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): -500s to bluetooth: asked the system | -499s to bluetooth: moved
signal path:
  song: away, format not known
  played by: none
  settings: crossfade 3 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 2 of 15, -46.0 dB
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
  -155s 'Mirror Ball' (spotify) on local: not there
  -150s 'Mirror Ball' (spotify) on local: not there
  -149s 'Mirror Ball' (spotify) on local: not there
  -149s 'Mirror Ball' (spotify) on local: not there
  -2s 'Mirror Ball' (spotify) on local: not there
  -2s 'Mirror Ball' (spotify) on local: not there
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, paired: true, local network permission: true
looking on the Wi-Fi: true, found: 1
  TABLET app 27.0102.1 (playing) tells its Spotify quality: FLAC
remote of another Siren: false
sign-in handover: sent 0, taken 0
shown from CONNECT Speaker, its quality: FLAC
```

### INFO · playback · Siren on the watch
```
a watch's Siren last said it is build: 239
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
in-app Spotify player without a window: off, last: never made
```

### WARN · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
▶ to playing (last 20): none
page at rest (last 20): never
states (last 40): none
commands (last 40): none
Spotify answers (last 20): -513s no session playing=null -> no session: paused | -491s Speaker/d987 playing=true 13.5s -> merged (its Siren's word) | -479s this phone playing=false 23.0s -> merged | -422s Speaker/d987 playing=false 54.7s -> merged (its Siren's word) | -323s Speaker/d987 playing=true 63.8s -> merged (its Siren's word) | -316s Speaker/d987 playing=true 68.5s -> merged (its Siren's word) | -304s Speaker/d987 playing=true 79.0s -> merged (its Siren's word) | -162s Speaker/d987 playing=true 1.4s -> merged (its Siren's word)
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
web player fallback: on, usable true, signed in true, answers this run 6 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 65 requests, 9 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/2IUl3m1H1EQ7QfNbNWvgru/top-tracks, kind:/artists/*/top-tracks
today by kind:
  22  GET /me/player
  18  GET /me/player/devices
  8  PUT /me/player/play
  4  GET /me/player/queue
  4  PUT /me/player
  3  GET /me/following
  1  GET /me/player/recently-played
  1  GET /me/playlists
  1  GET /me/albums
  1  GET /playlists/*
  1  GET /me/top/tracks
  1  GET /me/top/artists
this run by kind:
  8  GET /me/player
  8  GET /me/player/devices
  5  PUT /me/player/play
  3  GET /me/following
  2  GET /me/player/queue
  1  GET /me/top/artists
  1  GET /me/top/tracks
  1  PUT /me/player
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
sections: HomeShortsSectionData: Album×8, Playlist artistsets×1, Playlist×1; HomeGenericSectionData: Album×7, Artist×1, Playlist×2; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist format-shows-shuffle×3, Playlist editorial×2; HomeGenericSectionData: Playlist editorial×8, Playlist release-radar×1, Playlist format-shows-shuffle×1; HomeGenericSectionData: Playlist editorial×8, Playlist format-shows-shuffle×2; HomeGenericSectionData: Episode×10; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Playlist topic-mix×8, Playlist artist-mix-reader×2; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; ids: release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, artist-mix-reader 37i9dQZF1EI
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, fetchPlaylistMetadata, home, libraryV3, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, browsePage, fetchLibraryTracks, fetchPlaylistMetadata, home, libraryV3, profileAttributes
```

### PASS · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 454 with a clip, 1178 none
last question: ok none ()
last skipped: none
clip player: opens 12, errors 0, reopened 0, surface back 0
canvas now: clip 720x1280 pic 0,0,720,1280
canvas bands: 15 banded / 454 judged
  7pTwW5yCKRx6OkByY53jbz: top 30 / bottom 30 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  6SyvPeEmj4yBblsKIyiGqT: top 28 / bottom 28 of 359 rows, 32 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  4oE7MyJhqSD3BaHRpNs8Nl: top 40 / bottom 67 of 359 rows, 32 frames, edge wobble 0, asym 7.5% [asked 202x360, got 202x359, read 32/32]
  7k5lX8I2ogkKCULOV7NuPb: top 43 / bottom 43 of 359 rows, 28 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 28/28]
  2g6ZL3rolmHp260ai5aAwC: top 45 / bottom 44 of 359 rows, 30 frames, edge wobble 25, asym 0.3% [asked 202x360, got 202x359, read 30/30]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  75Yz67wlMsVyXTP3SlS2D9: top 78 / bottom 78 of 359 rows, 31 frames, edge wobble 12, asym 0.0% [asked 202x360, got 202x359, read 31/31]
  7AMGgAPFczs3wJgMqu6Eqi: top 26 / bottom 26 of 358 rows, 33 frames, edge wobble 4, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  4pF1O7IU0GBh2lz14O6UE3: top 93 / bottom 93 of 358 rows, 32 frames, edge wobble 0, asym 0.0% [asked 165x360, got 165x358, read 32/32]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  0qniD6tjpPcGN9imRrBWLg: top 44 / bottom 44 of 359 rows, 33 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 33/33]
  1zB4vmk8tFRmM9UULNzbLB: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6dv0pc1669i3zk5GrWf1T7: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  0E0kxko3i9b5JxxMoGH3At: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5ihqyte3hZEibOp2xFDAkm: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  1v4W1B2Qq29MTVXZA26Jhj: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  1IFyAcFGKEoAcdFa8WwLk0: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0LtkAAEpEp1lkLX1ZvjHZb: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  1f6xYh2HSx8ttCjl4Pckep: none: one side only (top 43 / bottom 0 of 358 rows, 32 frames, wobble 102) [asked 165x360, got 165x358, read 32/32]
  5uUB3W0R5M3dh3iXLPsiK7: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  5JTVqUGrdV4CqdybU6Mnx9: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  57AUWIPup8XFlQbj4ogLpp: none (32 frames) [asked 165x360, got 165x359, read 32/32]
  4vEPfqkEgL3ARGLS3Qdq2H: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  2MpDc3LoAxLh4ntwODVAYI: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  0xBlufYjHrtf8xk0QifNn1: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  3Q54nMCZWAZnw0sxff9oVh: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  2Q0LpnMDXazZk49AWEiHE2: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  4PPK3VK5iDF7Vqmey65li2: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  7A9tpogI4hJOYFY9NLzw7z: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  38dshpsYpjnzQBUqzsrAcP: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  5DerNWKZt27S4dD6jjgg92: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7FgREJuv19tJqf8qXtfvjH: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7iMmJciZihn8wrKGabtTLU: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0pqnGHJpmpxLKifKRmU6WP: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0fnWzgyB1W9HgVNnr2kJEd: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3FgvBg0X20xbF0Dfq0N01E: none: edge not bright (top 45 / bottom 78 of 359 rows, 32 frames, wobble 205) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  5VXcsabCd3WBX6UahrAP2k: plain (first song)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  7z4LDuqnHFy9ownckU6uvf: plain (first song)
  4egd48Iq4Mkx9msvpRL60g: plain (player shut)
clip changes:
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture -
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  4egd48Iq4Mkx9msvpRL60g: no slide, came in as still, first frame still, clip's first picture 266 ms at 16 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  4egd48Iq4Mkx9msvpRL60g: no slide, came in as still, first frame still, clip's first picture 192 ms at 7 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  4egd48Iq4Mkx9msvpRL60g: no slide, came in as still, first frame still, clip's first picture 256 ms at 8 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  4egd48Iq4Mkx9msvpRL60g: no slide, came in as still, first frame still, clip's first picture 345 ms at 32 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### PASS · spotify · home recent
```
seen 34 places (front spotify:album), app heard 20 songs, history asked 8 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 52123 KB (others 20780 KB)
artist releases: none yet
last artist times: none since the app started
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Billyrrom — P‘I’CTUS (SPOTIFY); stores in turn kr, us, jp; answer from jp
  apple motion: album 6817601939, none: no video address on the album page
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
web player token: token read, ends in 59623 min
  song playing: web: no video, no notes
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 15 albums with a moving cover, 105 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 3 albums with notes, 6 without; language ko; last skip: album 6817601939: none
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 124 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 43 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 17 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 203 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 45 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 51 ms (1254 KB/s, 10 times what it needs); past 1 MB: 524288 bytes in 71 ms (7211 KB/s, 59 times what it needs); three quarters in: HTTP 403 after 29 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 128 ms (4000 KB/s, 61 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 148 ms (3459 KB/s, 24 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 92 ms (695 KB/s, 5 times what it needs); past 1 MB: 524288 bytes in 22 ms (23272 KB/s, 191 times what it needs); three quarters in: 65536 bytes in 58 ms (1103 KB/s, 9 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 12 ms (5333 KB/s, 43 times what it needs); past 1 MB: 524288 bytes in 22 ms (23272 KB/s, 191 times what it needs); three quarters in: 65536 bytes in 22 ms (2909 KB/s, 23 times what it needs)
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
  browse a page: HTTP 404, account not told, 1 KB, no parts, greyed 0, 225 ms
  browse a page: HTTP 200, account taken, 207 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicCarouselShelf 5 musicCarouselShelfBasicHeader 5 musicTwoRowItem 31 thumbnail 31 musicThumbnail 32 menu 32 menuNavigationItem 115 menuServiceItem 42 notificationText 42 toggleMenuServiceItem 64 musicItemThumbnailOverlay 21 (+8 kinds), greyed 0, 333 ms
  browse a page: HTTP 200, account taken, 159 KB, sectionList 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicTwoRowItem 25 thumbnail 25 musicThumbnail 33 menu 25 menuNavigationItem 95 menuServiceItem 30 notificationText 30 toggleMenuServiceItem 50 musicItemThumbnailOverlay 15 musicPlayButton 15, greyed 0, 336 ms
  browse a page: HTTP 200, account taken, 93 KB, twoColumnBrowseResults 1 sectionList 2 musicShelf 1 musicResponsiveListItem 1 musicResponsiveListItemFlexColumn 3 notificationAction 1 musicShelfDivider 1 musicCarouselShelf 1 musicCarouselShelfBasicHeader 1 musicTwoRowItem 10 thumbnail 10 musicThumbnail 13 menu 11 menuNavigationItem 55 (+9 kinds), greyed 1, 357 ms
  next: HTTP 200, account taken, 38 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideo 3 menu 3 menuNavigationItem 12 menuServiceItem 15 notificationText 9 toggleMenuServiceItem 7 toggleButton 1 musicQueueHeader 1 (+9 kinds), greyed 0, 789 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 149 ms
  browse FEmusic_new_releases: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 112 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 106 ms
  browse FEmusic_explore: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 113 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 111 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 131 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 103 ms
```

### WARN · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.12만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2540만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 484회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 4만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Ricky20' / '프로필 • @Ricky20' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
--- the same without the account ---
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 13 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.12만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2540만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 484회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 4만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'JOJO'S BIZARRE ADVENTURE -Th' / '앨범 • Coda • 2015년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Nasci_' / '프로필 • @SFFF-1990' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rei' / '프로필 • @luobingrei5520' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'Rae- P' / '프로필 • @rae-p2266' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top ALBUM, songs 0, videos 0, artists 0, albums 1, playlists 2; plain: 1 card, shelves [], 2 rows (0 without an id); songs filter: 0 card, shelves [], 0 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-174s album pages for 'Mirror Ball': 3 albums answered, opened 'Mirror Ball' 1 rows, 1 to play ['Mirror Ball' by 'Billyrrom' 0s] | 'P‘I’CTUS' 11 rows, 11 to play ['Towards the Frontier' by 'Billyrrom' 0s; 'SALTARE' by 'Billyrrom' 0s; 'WGMM' by 'Billyrrom' 0s] | 'mirror ball' 1 rows, 1 to play ['ミラーボール - mirror ball' by 'shounennoyouni' 0s]
-174s want 'Mirror Ball' / 'Billyrrom' 244s on 'P‘I’CTUS': took SONG 'Mirror Ball' by 'Billyrrom' 0s on 'Mirror Ball' (from its album's page)
```

### PASS · youtube music · start times: last songs
```
-534s warm-up: visitor id yes 286 ms, InnerTubeX built 17 ms
```

### PASS · youtube music · ordinary YouTube: official audio of 'BLOODY STREAM'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 662 ms
- 'BLOODY STREAM' by 'Coda - Topic' 262s, official
- 'BLOODY STREAM (JOJO BIZARRE'S ADVENTURE)' by 'Tuuh - Topic' 93s, official
- 'BLOODY STREAM (instrumental)' by 'Coda - Topic' 261s, official
taken: hmpJqJLsR48 'BLOODY STREAM' by 'Coda - Topic' 262s, official
InnerTubeX with a token: itag 251 Opus 138kbps 48kHz, 4208229 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 70 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 52 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 42 ms; past 1 MB: HTTP 403
```

### WARN · youtube music · ordinary YouTube: official audio of '唱'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 8 official, 684 ms
- '【Ado】 Show（唱）' by 'Ado' 190s
- '【LIVE映像】唱  日本武道館 2023.8.30【Ado】' by 'Ado' 204s
- 'Ado - Show [가사/발음/해석]' by '지구의 가사집 [J-POP]' 190s
```

### PASS · youtube music · ordinary YouTube: official audio of 'Ditto'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 741 ms
- 'Ditto' by 'NewJeans' 186s, official
- 'Ditto – 250 Remix' by 'NewJeans' 202s, official
- 'ETA' by 'NewJeans' 152s, official
taken: V6TEcoNUmc8 'Ditto' by 'NewJeans' 186s, official
InnerTubeX with a token: itag 251 Opus 148kbps 48kHz, 3203750 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 85 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 15 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 54 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · ordinary YouTube: a lyric video
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
InnerTubeX with a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 83 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 175 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 44 ms; past 1 MB: HTTP 403
```

### PASS · lyrics · now playing: what was found
```
Billyrrom - Mirror Ball
source: Tistory · BetterLyrics, 32 lines, synced true, word timing false, translated lines 32, pronunciation true, of it by machine 0 lines
credit lines: 0, first sung line at 8833 ms, made for a 244 s recording (song 244 s)
linked by hand: no
last lines: 198222ms ふたりなら夜を越えていける | 203198ms 今日だけは帰らないで | 207145ms 朝が来てもまだ踊りたい
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
synced sources asked: lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; none first; asked again for 0 kept songs, 0 of them its lyrics now
```

### PASS · lyrics · providers: the playing song
```
Billyrrom - Mirror Ball
Apple Music (lrc.red): 1
NetEase: 10
LRCLIB: 1
Kugou: 10
best: Apple Music (lrc.red) · Billyrrom - Mirror Ball (244 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (77 ms)
lyrics-api.binimum.org 200, 1 results (397 ms)
```

### WARN · lyric video reading · recent readings
```
01-02 17:27 · auto · luv - 37℃ · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
01-02 17:27 · auto · Jeremy Quartus - BIG BUG BEAR · no lyric video · 27 search hits
  note: asked: nothing usable found: search "Jeremy Quartus BIG BUG BEAR 한글 자막": no lyric video
  search: 15 results, 0 lyric videos
  search: 12 results, 0 lyric videos
12-30 18:18 · auto · Masayoshi Oishi - Sugar Salt · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-29 23:57 · auto · Jeremy Quartus - BIG BUG BEAR · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-29 22:16 · auto · SawanoHiroyuki[nZk], ななみ - Next 2 U -eUC- · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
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
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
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

### PASS · transitions · 1. portrait: split · cover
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
picture: shots/t1_cover.jpg
mirror seams: top: across 0.4, around 0.8, mirror texture 4.0; bottom: across 7.3, around 5.9, mirror texture 7.0; left: across 0.0, around 1.7, mirror texture 0.0; right: at the window's border
```

### PASS · transitions · 1. portrait: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,635.7,741.9,838.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. landscape: player · cover
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,163.7,436.4,600.1
plateau: 452.4,302.1,856.7,532.1
strip: 452.4,544.1,856.7,600.1
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau 16.0 from its edge)
sheet: -545.5,-381.7,981.8,1145.5
picture: shots/t2_cover.jpg
mirror seams: top: across 0.5, around 0.4, mirror texture 4.5; bottom: across 6.3, around 4.4, mirror texture 6.9; left: at the window's border; right: across 3.8, around 1.4, mirror texture 22.5
```

### PASS · transitions · 2. landscape: player · lyrics
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,29.9,436.4,466.3
plateau: 16.0,499.9,420.4,729.9
strip: 452.4,673.9,856.7,729.9
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-515.6,981.8,1011.7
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
picture: shots/t3_cover.jpg
mirror seams: top: across 0.7, around 0.6, mirror texture 5.5; bottom: across 6.5, around 6.4, mirror texture 7.7; left: at the window's border; right: at the window's border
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

### PASS · transitions · 6. unfolded: split · cover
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
picture: shots/t6_cover.jpg
mirror seams: top: across 0.4, around 0.8, mirror texture 4.0; bottom: across 7.3, around 5.9, mirror texture 7.0; left: across 0.0, around 1.7, mirror texture 0.0; right: at the window's border
```

### PASS · transitions · 6. unfolded: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,635.7,741.9,838.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,749.9,433.5
cover: 0.0,66.8,300.0,366.7
plateau: 332.0,221.5,717.9,417.5
clip box: 0.0,0.0,300.0,433.5 (melt 15.0, plateau 32.0 from its edge)
sheet: -374.9,-308.2,674.9,741.7
picture: shots/t7_cover.jpg
mirror seams: top: across 0.6, around 0.5, mirror texture 4.5; bottom: across 5.0, around 7.4, mirror texture 7.4; left: at the window's border; right: across 2.0, around 1.8, mirror texture 22.7
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 750x434 kind SHORT_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,749.9,433.5
cover: 0.0,66.8,300.0,366.7
plateau: 16.0,363.8,300.0,417.5
clip box: 0.0,0.0,300.0,433.5 (melt 15.0, plateau -284.0 from its edge)
sheet: -374.9,-308.2,674.9,741.7
picture: shots/t7_lyrics.jpg
```

### PASS · transitions · 8. whole screen: split · cover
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
picture: shots/t8_cover.jpg
mirror seams: top: across 0.4, around 0.8, mirror texture 4.0; bottom: across 7.3, around 5.9, mirror texture 7.0; left: across 0.0, around 1.7, mirror texture 0.0; right: at the window's border
```

### PASS · transitions · 8. whole screen: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,635.7,741.9,838.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t8_lyrics.jpg
```
