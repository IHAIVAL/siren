# Siren Next self test 26.1227.1 · SM-X826N
2026-12-27 18:46:45 GMT+09:00, 167 s

**0 fail · 2 warn · 55 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1227.1 · SM-X826N · Android 17 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-27 10:02:17 unknown (0) |  |
| INFO | device | speed | slow frames 2.0% of 44602, frame ms p50 12.5 / p95 27.5 / p99 40.5 (120 Hz) · start: first frame 0.40 s, home row 0.68 s, fresh row 5.11 s |  |
| INFO | device | lyrics page frames | lyrics page: 3966 frames, mean 13.6 ms (ui 2.3, render 6.3, gpu 3.5), late 0.0 % |  |
| INFO | player | layout now | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 1 photo crops of 1 photos (0.7 MB), 0 songs, 1 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 3 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 147 ms, film 3813 ms, 4243 KB, 1080x970, c2.mtk.avc.encoder | 6964 |
| PASS | player | song share film: the playing song with its clip | 1080x1920 -> 1080x1920, 14672 ms long, picture 112 ms, film 2577 ms, 12366 KB, c2.mtk.avc.encoder | 2690 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 178 frames · ok the player grew over 54 frames · ok the tabs stayed in place as the player opened beside the pages |  |
| PASS | player | round · split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · split · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · split · queue | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · split · song info | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · full · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · full · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| INFO | playback | state and output | Spotify Connect (Speaker), up next 20 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 19 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 2 |  |
| INFO | playback | Siren on the watch | inside: build 216, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 487 ms, stalls 0, other Siren players: Speaker/506b (playing), Speaker/82db, Computer/c48b |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 81 today (7 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 24 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 74 |
| PASS | spotify | player state (/me/player) | answered | 285 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 354 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 221 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1246 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 13, played again 0, put forward 28 | 568 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 397 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 122 ms, open in 324 ms, 29 s long | 446 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 153 |
| PASS | player | skip trace | 1 presses, each the song expected |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=7.8 meanErr=372ms snaps=8 |  |
| PASS | spotify | home recent | seen 6 places (front spotify:album), app heard 20 songs, history asked 6 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 53 ms, songs 22 ms, page 63 ms, web motion 11 ms, photo 83 ms) | 392 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (50 results); web: no album id; kept 2 | 198 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 230 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 811 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 591 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 24 ms (21333 KB/s, 175 times what it needs) | 787 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 8192x4320 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| PASS | youtube music | up-next: songs with their videos | signed in: 50 songs, 43 with a video, 43 with a table of its parts (at most 1 parts) | 1574 |
| SKIP | youtube music | signed-in player (InnerTubeX) | signed in; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top SONG, songs 33, videos 0, artists 6, albums 3, playlists 5; plain: 1 card, shelves [], | 2662 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | 1 events |  |
| PASS | lyrics | now playing: what was found | Web · Apple Music (lrc.red): 70 lines synced, 65 translated |  |
| PASS | lyrics | providers: the playing song | 5 providers, 47 candidates | 5309 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 142 |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 35 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 831 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1644 |
| PASS | lyric video reading | player API: video TS4_gxBBhAE | 1 of 3 clients gave picture streams | 485 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 46 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 50710 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 178 |
| PASS | transitions | 1. portrait | 778x1244dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 1244x778dp, kept |  |
| PASS | transitions | 2. landscape: split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 2. landscape: split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen | 618x778dp, kept |  |
| PASS | transitions | 3. split screen: player · cover | window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 3. split screen: player · lyrics | window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 1244x778dp, kept |  |
| PASS | transitions | 4. whole screen: split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 4. whole screen: split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1227.1 (code 216, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 83 KB, AwOriginVisitLoggerPrefs 0 KB, now_playing_widget 0 KB
same songs written down: 19 pairs
on-device sound (core): nothing played yet
device: samsung SM-X826N (gts10p), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 1244x779dp, density 2.25, refresh 120 Hz, screen corners 12.9dp
battery saver: false
network: Wi-Fi
playing: King Gnu - AIZO (SPOTIFY, 215 s, playing)
```

### INFO · device · home screen widgets
```
density 2.25, screen 1244x779dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
12-27 10:02:17 · unknown (0) · importance 300
12-27 10:02:17 · killed by signal · importance 125 · went to sleep (test app, not used)
12-26 20:29:30 · unknown (0) · importance 300
12-26 20:29:30 · killed by signal · importance 125 · went to sleep (test app, not used)
12-26 19:14:51 · unknown (0) · importance 300
```

### INFO · device · speed
```
slow frames 2.0% of 44602, frame ms p50 12.5 / p95 27.5 / p99 40.5 (120 Hz)
phone: thermal none; battery 23.6 → 24.8 °C; power saving off; app started 341 s ago
memory: graphics 129 MB, free 3.3 GB → graphics 456 MB, free 2.6 GB; most graphics 456 MB
as it stands: window 1244 x 779 dp, tablet_split, the player beside the pages; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 26/26/22/28/26 sp; spotify plays on connect; lyrics 70 lines, by the word, translated 65, pronunciation 65; clip 1080 x 1920
  for 6 of the lyrics' ways: window 1244 x 779 dp, tablet_split, the player beside the pages; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 26/26/32/28/26 sp; spotify plays on this_phone; lyrics 43 lines, by the line, translated 43, pronunciation 43; clip 1080 x 1920
  for 3 of the lyrics' ways: window 1244 x 779 dp, tablet_split, the player beside the pages; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 26/26/22/28/26 sp; spotify plays on this_phone; lyrics 43 lines, by the line, translated 43, pronunciation 43; clip 1080 x 1920
  for 5 of the lyrics' ways: window 1244 x 779 dp, tablet_split, the player all over it; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 26/26/22/28/26 sp; spotify plays on this_phone; lyrics 43 lines, by the line, translated 43, pronunciation 43; clip 1080 x 1920
behind the pages: colour, 100 %
recorded over 341 s, 92 not measured
slow frames, avg ms: delay=1.7 anim=0.6 draw=1.4 sync=0.4 issue=16.4 swap=0.8 gpu=2.6 total=23.9
movements (missed: refreshes without a frame; late: past the deadline):
  player open x4: 314 frames, missed 85 (21.3 %), 3 in a row | avg wait 9.0, main 5.5 (input 0.0, anim 1.8, layout 0.1, draw 3.6), render 12.0, gpu 2.4, worst 60.9 ms, over 50 ms 18 (delay 12, issue 6) | tap to start median 10, worst 48 ms, at the limit 0, first shown at median 4, worst 20 %, pages made 0, again 30 | values worked out 8 a frame, player composed 9 | line pictures 0, blurs 0 | web at work in 4 | 0.5 s after: 445 frames, late 0, over 2 refreshes 103, longest 49.2ms/369.9 delay=28.5 anim=2.3 draw=2.3 issue=12.7 gpu=2.8 [page.wash 0.0]
    3 in a row at 94 to 96 % of its way, ended by 59.0ms/21769.9 delay=26.9 anim=1.3 draw=5.3 issue=13.5 gpu=3.2 [stage 0.1] [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.1] [canvas.ambient 0.0], after 60.3ms/21778.3 delay=14.0 anim=1.2 draw=3.3 issue=15.2 gpu=2.7 [stage 0.0] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0]
    RenderThread: ran 1693 of 1997 ms, waited for a core 100, slept 205
    the system says of late frames: app 97, composer 40, other 0 of 157
  player held ready x6: 26 frames, missed 6 (18.8 %), 3 in a row | avg wait 6.9, main 7.2 (input 0.0, anim 3.5, layout 0.0, draw 3.6), render 7.1, gpu 3.6, worst 73.4 ms, over 50 ms 4 (anim 2, delay 2) | values worked out 12 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 127 frames, late 0, over 2 refreshes 55, longest 56.7ms/111586.5 delay=24.2 anim=12.5 draw=8.5 sync=0.7 issue=6.9 gpu=3.4
    3 in a row 2 to 35 ms from its start, ended by 73.4ms/2828.3 delay=32.4 anim=3.4 draw=13.9 sync=0.5 issue=16.7 gpu=2.2 [Lyrics.measure 0.2] [page.rows 5.2] [root.compose 0.9], after 64.7ms/2828.3 delay=1.2 anim=27.9 draw=9.3 issue=23.0 gpu=2.7 [page.rows 5.2] [root.compose 0.9]
    RenderThread: ran 39 of 56 ms, waited for a core 0, slept 17
    the system says of late frames: app 5, composer 2, other 0 of 13
  lyrics open x7: 758 frames, missed 19 (2.4 %), 3 in a row | avg wait 1.3, main 4.5 (input 0.1, anim 2.0, layout 0.1, draw 2.3), render 6.3, gpu 3.5, worst 73.4 ms, over 50 ms 8 (anim 4, delay 4) | tap to start median 0, worst 9 ms, at the limit 0, first shown at median 2, worst 14 %, pages made 0, again 6 | values worked out 70 a frame, player composed 0 | line pictures 1, blurs 0 | web at work in 0 | 0.5 s after: 797 frames, late 0, over 2 refreshes 34, longest 20.4ms/13869.9 delay=0.9 anim=3.2 draw=3.0 issue=10.4 gpu=2.4 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.1]
    3 in a row at 0 to 14 % of its way, ended by 73.4ms/2828.3 delay=32.4 anim=3.4 draw=13.9 sync=0.5 issue=16.7 gpu=2.2 [Lyrics.measure 0.2] [page.rows 5.2] [root.compose 0.9], after 64.7ms/2828.3 delay=1.2 anim=27.9 draw=9.3 issue=23.0 gpu=2.7 [page.rows 5.2] [root.compose 0.9]
    RenderThread: ran 2170 of 3305 ms (user 1940, kernel 220), waited for a core 24, slept 1111; page faults 9128 small, 2 large; not readable: syscall
    threads at work, ms: RenderThread 2207, ival.siren.next 1903, mali-cpu-comman 393, mali-event-hand 316, ThreadPoolSingl 180, siren-render 148
    the system says of late frames: app 15, composer 10, other 0 of 379
    lyric lines' layers, from and to: 12 → 12, 14 → 16, 15 → 15, 17 → 11, 12 → 9, 10 → 9, 9 → 7
  lyrics close x7: 720 frames, missed 20 (2.7 %), 2 in a row | avg wait 1.5, main 4.5 (input 0.1, anim 2.1, layout 0.1, draw 2.2), render 6.7, gpu 3.6, worst 55.6 ms, over 50 ms 8 (anim 4, issue 2, delay 2) | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 2, worst 9 %, pages made 0, again 7 | values worked out 70 a frame, player composed 0 | line pictures 1, blurs 0 | web at work in 38 | 0.5 s after: 663 frames, late 0, over 2 refreshes 46, longest 20.5ms/19053.3 delay=0.7 anim=1.5 draw=1.1 sync=0.5 issue=5.0 gpu=3.0 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [canvas.ambient 0.0] [Lyrics.measure 0.1]
    2 in a row at 1 to 14 % of its way, ended by 54.1ms/14161.6 delay=27.6 anim=1.7 draw=2.6 sync=0.5 issue=9.9 gpu=2.5 [page.rows 6.5] [root.compose 1.7], after 52.8ms/14161.6 delay=6.9 anim=15.8 draw=11.4 issue=13.1 swap=1.0 gpu=4.4 [page.rows 6.5] [root.compose 1.7]
    RenderThread: ran 2162 of 3156 ms (user 1930, kernel 210), waited for a core 50, slept 944; page faults 6696 small, 0 large; not readable: syscall
    threads at work, ms: RenderThread 2179, ival.siren.next 1847, mali-cpu-comman 384, mali-event-hand 299, ThreadPoolSingl 170, siren-render 151
    the system says of late frames: app 13, composer 15, other 0 of 360
    lyric lines' layers, from and to: 12 → 12, 15 → 15, 16 → 16, 11 → 12, 13 → 9, 9 → 9, 5 → 5
  whole window in x2: 170 frames, missed 2 (1.2 %), 1 in a row | avg wait 1.2, main 4.4 (input 0.0, anim 2.0, layout 0.1, draw 2.4), render 6.5, gpu 3.7, worst 40.5 ms, over 50 ms 0 | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 71 a frame, player composed 0 | line pictures 19, blurs 0 | web at work in 0 | 0.5 s after: 240 frames, late 0, over 2 refreshes 30, longest 27.5ms/88069.9 delay=0.7 anim=3.8 draw=10.5 sync=0.6 issue=6.8 swap=0.5 gpu=5.0 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [lyrics.page 0.0] [stage 0.0] [plateau.face 0.0] [page.rows 5.1] [Lyrics.measure 0.1] [page.compose 0.5]
    1 in a row at 14 to 26 % of its way, ended by 33.6ms/16344.9 delay=13.1 anim=2.0 draw=2.7 issue=9.1 gpu=2.6 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [plateau.face 0.0] [lyrics.page 0.0] [canvas.ambient 0.0] [stage 0.0], after 40.5ms/16353.2 delay=12.8 anim=1.4 draw=1.9 issue=9.6 gpu=2.8 [Lyrics.measure 0.1]
    RenderThread: ran 494 of 717 ms, waited for a core 5, slept 218
    the system says of late frames: app 3, composer 2, other 0 of 85
  whole window out x2: 206 frames, missed 20 (8.8 %), 3 in a row | avg wait 3.2, main 5.7 (input 0.0, anim 2.3, layout 0.1, draw 3.4), render 8.6, gpu 2.8, worst 58.6 ms, over 50 ms 8 (issue 4, delay 4) | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 12 | values worked out 72 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 120 frames, late 0, over 2 refreshes 24, longest 22.1ms/18261.6 delay=0.5 anim=0.7 draw=1.1 issue=9.6 gpu=4.2 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0]
    3 in a row at 86 to 92 % of its way, ended by 45.5ms/105969.8 delay=17.3 anim=4.4 draw=9.8 issue=11.5 gpu=1.8 [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.0] [page.rows 7.5], after 57.3ms/105986.5 delay=22.1 anim=4.5 draw=8.1 sync=0.5 issue=12.9 gpu=3.8 [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.0] [page.rows 4.3]
    RenderThread: ran 497 of 648 ms, waited for a core 1, slept 150
    the system says of late frames: app 24, composer 8, other 0 of 103
  player close x3: 262 frames, missed 54 (17.1 %), 3 in a row | avg wait 7.2, main 6.4 (input 0.0, anim 2.3, layout 0.1, draw 4.1), render 10.6, gpu 2.0, worst 58.6 ms, over 50 ms 10 (delay 6, issue 4) | tap to start median 7, worst 12 ms, at the limit 0, first shown at median 4, worst 4 %, pages made 0, again 25 | values worked out 20 a frame, player composed 6 | line pictures 2, blurs 0 | web at work in 0 | 0.5 s after: 94 frames, late 0, over 2 refreshes 50, longest 33.7ms/105744.9 delay=1.0 anim=1.2 draw=1.7 sync=0.6 issue=25.3 swap=0.9 gpu=3.6
    3 in a row at 26 to 50 % of its way, ended by 45.5ms/105969.8 delay=17.3 anim=4.4 draw=9.8 issue=11.5 gpu=1.8 [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.0] [page.rows 7.5], after 57.3ms/105986.5 delay=22.1 anim=4.5 draw=8.1 sync=0.5 issue=12.9 gpu=3.8 [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.0] [page.rows 4.3]
    RenderThread: ran 1298 of 1533 ms, waited for a core 28, slept 207
    the system says of late frames: app 51, composer 29, other 0 of 131
    before it: stood 21370 ms, by tap or back, pages under it not made | stood 2052 ms, by tap or back, pages under it not made | stood 85448 ms, by tap or back, pages under it not made
  player drawn ahead x3: 12 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.5, main 1.7 (input 0.0, anim 0.8, layout 0.1, draw 0.8), render 8.8, gpu 3.1, worst 18.3 ms, over 50 ms 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 14 frames, late 0, over 2 refreshes 0, longest 16.4ms/105403.2 draw=0.7 issue=12.0 gpu=2.3
    RenderThread: ran 33 of 53 ms, waited for a core 0, slept 20
    the system says of late frames: app 0, composer 0, other 0 of 6
  whole window by finger x1: 72 frames, missed 0 (0.0 %), 0 in a row | avg wait 1.4, main 3.5 (input 0.2, anim 1.4, layout 0.0, draw 1.9), render 5.3, gpu 3.9, worst 26.0 ms, over 50 ms 0 | values worked out 29 a frame, player composed 0 | line pictures 2, blurs 0 | web at work in 0 | 0.5 s after: 0 frames
    RenderThread: ran 118 of 200 ms, waited for a core 6, slept 76
    the system says of late frames: app 0, composer 0, other 0 of 36
over 50 ms in no movement:
  178.9ms/53.2 delay=165.5 anim=1.9 issue=8.8 gpu=2.2, 849 ms after the window came
  178.9ms/194.9 delay=165.5 anim=1.9 issue=8.8 gpu=2.2, 849 ms after the window came
  133.6ms/11.6 delay=1.3 anim=12.3 draw=85.4 sync=0.9 issue=25.6 gpu=7.3 [page.rows 60.5] [root.compose 5.5] [page.compose 0.2], 80071 ms after the window came
  133.6ms/153.3 delay=1.3 anim=12.3 draw=85.4 sync=0.9 issue=25.6 gpu=7.3 [page.rows 60.5] [root.compose 5.5] [page.compose 0.2], 80071 ms after the window came
  133.6ms/111.7 delay=95.1 anim=8.2 draw=2.1 issue=23.9 gpu=3.8 [root.compose 1.4] [plateau.face 0.0] [page.rows 6.9], 282 ms after the window came
  133.6ms/153.3 delay=95.1 anim=8.2 draw=2.1 issue=23.9 gpu=3.8 [root.compose 1.4] [plateau.face 0.0] [page.rows 6.9], 282 ms after the window came
  133.2ms/153.3 delay=94.6 anim=8.7 draw=1.0 issue=10.2 gpu=4.5 [page.rows 60.5] [root.compose 5.5], 80171 ms after the window came
  133.2ms/161.6 delay=94.6 anim=8.7 draw=1.0 issue=10.2 gpu=4.5 [page.rows 60.5] [root.compose 5.5], 80171 ms after the window came
  104.6ms/86.6 delay=38.4 anim=3.5 draw=26.2 issue=32.7 swap=1.7 gpu=3.4 [page.rows 37.8], 365 ms after the window came
  104.6ms/119.9 delay=38.4 anim=3.5 draw=26.2 issue=32.7 swap=1.7 gpu=3.4 [page.rows 37.8], 365 ms after the window came
left out now: nothing
hidden web pages: open.spotify, youtube (open.spotify at work 34 times, 12.9 s)
work put off while something moved: 69 times, 3001 ms at most
player standing, face off: 35850 frames, mean 13.4 ms (ui 2.1, render 5.7, gpu 3.5), late 0.0 %
lyrics page: 3966 frames, mean 13.6 ms (ui 2.3, render 6.3, gpu 3.5), late 0.0 %
lyrics drawing: captions drawn 1593 (reading the clock 1283), line layers now 20, lines rasterized 329 (262.0 MB)
lyrics rasters: 0.96 lines / s, evicted before drawn 0; poured backgrounds blurred 13, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  186 ms 0 ms after the window came, 48 stacks
    38x other: SpotifyWebDevice$KeepAliveWebView.<init> < SpotifyWebDevice.make < SpotifyWebDevice.start (in N.IZ)
    4x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    3x other: SpotifyWebDevice.make < SpotifyWebDevice.start < MainActivity.startDevice (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
    1x other: SpotifyWebDevice.registerNetworkCallback < SpotifyWebDevice.make < SpotifyWebDevice.start (in BinderProxy.transactNative)
  170 ms 686 ms after the window came, 47 stacks
    17x waits for work: MediaDrm.isCryptoSchemeSupportedNative < MediaDrm.isCryptoSchemeSupported < MediaDrmBridge.create (in MediaDrm.isCryptoSchemeSupportedNative)
    17x waits for work: MediaDrm.getPropertyString < MediaDrmBridge.g < MediaDrmBridge.getVersion (in MediaDrm.getPropertyString)
    5x waits for work: MediaDrm.isCryptoSchemeSupportedNative < MediaDrm.isCryptoSchemeSupported < MediaDrmBridge.k (in MediaDrm.isCryptoSchemeSupportedNative)
    3x other: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda63.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in Paint.nGetRunCharacterAdvance)
  101 ms 80073 ms after the window came, 16 stacks
    4x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda63.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in Paint.nGetFontMetricsInt)
    2x draw: TileNode.draw (in LayoutModifierNodeCoordinator.getTail)
    1x layout: SecureVault.has < SpotifyAuth.getLoggedIn < SirenApp.$r8$lambda$SOGe4FshcUramzIdbgcY1Fros9c (in SharedPreferencesImpl.getString)
    1x compose: ArtistKt.MoreTitle < HomeKt.RecentGrid < UnifiedHomeKt.$r8$lambda$KeAMBeydMHy5lhMDpGpqK-21yWQ (in Modifier.then)
  47 ms in player open, at 23 to 27 % of its way, 11 stacks
    9x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x notices: PlayerLayout.copy < PlayerLayout.copy$default < Layout.grow (in PlayerLayout.copy)
    1x other: ClipPlace.restsOf < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$126$4$29$0 < PlayerScreenKt.$r8$lambda$JEd8hoAgCun6heG7pWfqsRWXHvM (in ClipPlace.restsOf)
  52 ms 33 ms after page.wash, 12 stacks
    11x other: N.VJOOZZ < yc1.a < MediaDrmBridge.w (in N.VJOOZZ)
    1x other: DisplayEventReceiver.nativeGetLatestVsyncEventData < DisplayEventReceiver.getLatestVsyncEventData < Choreographer$FrameData.update (in DisplayEventReceiver.nativeGetLatestVsyncEventData)
  37 ms in lyrics open, at 0 to 12 % of its way, 7 stacks
    1x coroutine: PagesStep.begin < PagesStepKt$rememberPagesStep$1$1$2.emit (in HardwareRenderer.nCreateHardwareBitmap)
    1x compose: PlayerScreenKt.$r8$lambda$6Z6_XwanxwXhoRBP08NEffsivIY < PlayerScreenKt$$ExternalSyntheticLambda305.invoke (in Operations.pushOp)
    1x compose: FfiConverterString.toUtf8 < FfiConverterString.lower < Siren_ffiKt.playOrder (in NativeAllocationRegistry.registerNativeAllocation)
    1x compose: PartsKt.SectionTitle < UnifiedPickRowsKt.MoodsRow < UnifiedHomeKt.rememberUnifiedRows$parts$lambda$21$0 (in PaddingElement.<init>)
  34 ms in lyrics close, at 0 to 10 % of its way, 6 stacks
    2x coroutine: PagesStep.begin < PagesStepKt$rememberPagesStep$1$1$2.emit (in HardwareRenderer.nCreateHardwareBitmap)
    1x compose: UniffiLib.ffi_siren_ffi_rustbuffer_alloc < RustBuffer$Companion.alloc-VKZWuLQ$next < FfiConverterString.lower (in Structure$StructureSet.indexOf)
    1x compose: PreviewCardKt.PreviewCard < PreviewCardKt.previewPart$lambda$0$0 < PreviewCardKt.$r8$lambda$80Rnj59OWXcij4HtPQW5UKyDNRw (in ComposerChangeListWriter.pushPendingUpsAndDowns)
    1x compose: Press.pressable$lambda$1$1 < Press.$r8$lambda$Who_BdZMnr8-d66oBaXl6U_-GEU < Press$$ExternalSyntheticLambda0.invoke (in SnapshotKt.readable)
  41 ms 31 ms after player held ready, 7 stacks
    1x input: UniffiLib.uniffi_siren_ffi_fn_method_playbrain_next < PlayBrain.next < PlayRouter.next (in LinkedHashMap$LinkedValues.iterator)
    1x input: WireKt.wire < ArtistArt.title < MyMotionStore$Keys.album (in WireKt.wire)
    1x input: SirenApp.onCreate$lambda$78$7 < SirenApp.$r8$lambda$JH6n50tEjUme13CKl6iJayReg6k < SirenApp$$ExternalSyntheticLambda149.invoke (in BinderProxy.transactNative)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 1.4, 60.5, 191.5
  root.compose: 0.3, 5.5, 7.9
  page.compose: 0.2, 6.8, 2.0
  plateau.face: 0.0, 0.0, 0.0
  lyrics.page: 0.0, 3.4, 0.0
  page.wash: 0.0, 0.0, 0.0
  canvas.ambient: 0.0, 0.1, 0.0
  Lyrics.drawVertices: 0.0, 2.3, 0.0
  Lyrics.rasterLineCacheHit: 0.0, 0.0, 0.0
  Lyrics.prefetchTexture: 0.0, 0.1, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.40 s, home row 0.68 s, fresh row 5.11 s
last starts:
  12-26 18:26 first frame 0.39 s, home row 0.73 s, fresh row 0.73 s
  12-26 19:11 first frame 0.50 s, home row 0.83 s, fresh row 3.39 s
  12-26 20:09 first frame 0.45 s, home row 0.78 s, fresh row 4.28 s
  12-27 09:35 first frame 0.45 s, home row 0.66 s, fresh row 7.44 s
  12-27 18:41 first frame 0.40 s, home row 0.68 s, fresh row 5.11 s
```

### INFO · device · lyrics page frames
```
player standing, face off: 35850 frames, mean 13.4 ms (ui 2.1, render 5.7, gpu 3.5), late 0.0 %
lyrics page: 3966 frames, mean 13.6 ms (ui 2.3, render 6.3, gpu 3.5), late 0.0 %
lyrics drawing: captions drawn 1593 (reading the clock 1283), line layers now 20, lines rasterized 329 (262.0 MB)
lyrics rasters: 0.96 lines / s, evicted before drawn 0; poured backgrounds blurred 13, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,620.2,778.7
pane: 624.2,0.0,1244.4,778.7
cover: 723.6,34.2,1145.1,455.7
plateau: 662.3,455.7,1206.3,684.7
strip: 662.3,696.7,1206.3,762.7
clip box: 624.2,0.0,1244.4,778.7 (melt 0.0, plateau -582.1 from its edge)
sheet: 196.8,-492.6,1671.9,982.5
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 17 of 17 songs' mirrors on the phone, 23 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 194 ms, film 1654 ms, 2367 KB, 1080x1800, c2.mtk.avc.encoder
page: 278 frames, parts 76 ms, film 1080 ms, 1530 KB, 1080x940, c2.mtk.avc.encoder
with sound, glass: 278 frames, parts 147 ms, film 3813 ms, 4243 KB, 1080x970, c2.mtk.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 178 frames
ok the player grew over 54 frames
info largest move of the pane in one frame 804dp
ok the tabs stayed in place as the player opened beside the pages
info music bar 653–1213dp → none
```

### PASS · player · round · split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,620.2,778.7
pane: 624.2,0.0,1244.4,778.7
cover: 723.6,34.2,1145.1,455.7
plateau: 662.3,455.7,1206.3,684.7
strip: 662.3,696.7,1206.3,762.7
clip box: 624.2,0.0,1244.4,778.7 (melt 0.0, plateau -582.1 from its edge)
sheet: 196.8,-492.6,1671.9,982.5
Canvas: clip 1080x1920, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.3, around 0.3, mirror texture 6.5; bottom: under the plateau; left: across 5.8, around 1.8, mirror texture 40.1; right: across 0.5, around 0.6, mirror texture 14.8
```

### PASS · player · round · split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,449.7,823.0,678.7
strip: 425.5,690.7,823.0,762.7
clip box: 417.5,0.0,831.0,778.7 (melt 20.7, plateau -405.5 from its edge)
sheet: -99.4,-482.6,1347.8,964.6
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · split · lyrics, controls gone
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,449.7,823.0,678.7
strip: 425.5,690.7,823.0,762.7
clip box: 417.5,0.0,831.0,778.7 (melt 20.7, plateau -405.5 from its edge)
sheet: -99.4,-482.6,1347.8,964.6
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · split · queue
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,449.7,823.0,678.7
strip: 425.5,690.7,823.0,762.7
clip box: 417.5,0.0,831.0,778.7 (melt 20.7, plateau -405.5 from its edge)
sheet: -99.4,-482.6,1347.8,964.6
picture: shots/r2_queue.jpg
```

### PASS · player · round · split · song info
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,449.7,823.0,678.7
strip: 425.5,690.7,823.0,762.7
clip box: 417.5,0.0,831.0,778.7 (melt 20.7, plateau -405.5 from its edge)
sheet: -99.4,-482.6,1347.8,964.6
picture: shots/r2_song_info.jpg
```

### PASS · player · round · full · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,620.2,778.7
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,149.6,497.8,647.3
plateau: 576.0,313.3,1166.2,579.3
strip: 576.0,591.3,1166.2,647.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-472.7,1120.0,1269.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/r3_cover.jpg
mirror seams: top: across 0.5, around 0.3, mirror texture 13.5; bottom: across 0.6, around 0.3, mirror texture 37.5; left: at the window's border; right: across 0.4, around 0.5, mirror texture 2.4
```

### PASS · player · round · full · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,620.2,778.7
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
playing: true, position 61 s of 215 s
shuffle false, repeat OFF
output: Spotify Connect (Speaker)
from: ALBUM, up next 20 songs
in-app player (streaming scope): true
last fades (in-app player): out 120ms 8 steps, in 181ms 12 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: off, step OFF, in use web player, job none
  trouble: none, refused: none
  version not known, days left not known, file false, key false, newer one waits false
  started again 0, rests 0, ready after not yet, after a rest not yet
  listed: not looked
  quality AAC 0 bit 44.1 kHz, said nothing
  sound: none came; its volume not known; errors: none; announced: no
  its place after a seek is not measured
  controls: none; others: none; can nothing known; its volume not known
Connect (last 10): -364s test app awake: opened | -364s answer Speaker/82db playing=false | -203s answer this phone playing=true | -72s answer Speaker/506b playing=true
media keys and session (last 10): -204s connected io.github.ihaival.siren.next | -204s connected io.github.ihaival.siren.next | -204s connected com.widgets.music
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): none
signal path:
  song: away, format not known
  played by: none
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 4 of 15, -37.0 dB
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
play order: spotify > ytm > local (can't now)
app queue: off
looked for on another source (last 10): none since the app started
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, paired: true, local network permission: true
looking on the Wi-Fi: true, found: 2
  FOLDABLE app 26.1227.1 (playing)
  PC app 26.1227.1 (playing) tells its Spotify quality: FLAC
remote of another Siren: false
shown from CONNECT Speaker, its quality: FLAC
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
  com.widgets.music: empty list (not on the list)
  io.github.ihaival.siren.next: empty list (not on the list)
car connected: false, Android Auto says: nothing
lists read (last 12): none
lyric line in the car: off
pictures handed over: 0, refused or not read: 0
in-app Spotify player without a window: allowed, last: never made
```

### WARN · playback · in-app player
```
page heartbeat: last 52s ago (only while a song plays), worst stand-still 487ms, stalls over 1000ms: 0
heartbeats: -164s max gap 251ms [web: open.spotify] | -154s max gap 252ms [web: open.spotify] | -144s max gap 253ms [web: open.spotify] | -133s max gap 251ms [web: open.spotify] | -123s max gap 252ms [web: open.spotify] | -113s max gap 252ms [web: open.spotify] | -103s max gap 253ms [web: open.spotify] | -93s max gap 252ms [web: open.spotify] | -83s max gap 252ms [web: open.spotify] | -72s max gap 283ms [web: open.spotify, youtube] | -62s max gap 255ms [web: open.spotify, youtube] | -52s max gap 405ms [web: open.spotify, youtube]
▶ to playing (last 20): -204s 222 ms (page awake, nothing played on it yet)
page at rest (last 20): never
states (last 40): -204s playing 80.0s 7z4L [web: open.spotify] | -204s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -203s playing 80.0s 7z4L [web: open.spotify] | -202s playing 81.1s 7z4L [web: open.spotify] | -201s playing 81.1s 7z4L [web: open.spotify] | -173s playing 110.1s 7z4L [web: open.spotify] | -172s playing 110.1s 7z4L [web: open.spotify] | -82s playing 0.0s 5lFu [web: open.spotify] | -82s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -81s playing 0.0s 5lFu [web: open.spotify] | -80s playing 1.1s 5lFu [web: open.spotify] | -80s playing 1.1s 5lFu [web: open.spotify]
commands (last 40): -363s connect() by Handler.handleCallback:1095 [web: open.spotify] | -361s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -204s sirenRestoreVol() by PhoneWeb.switchTrack:0 [web: open.spotify] | -82s sirenFade(0, 110, 'out') by PhoneWeb.switchTrack:0 [web: open.spotify] | -82s nextTrack() by PhoneWeb.next:0 [web: open.spotify] | -82s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify]
Spotify answers (last 20): -364s Speaker/82db playing=false 0.0s -> merged | -294s Speaker/82db playing=false 0.0s -> merged | -203s this phone playing=true 80.2s -> merged | -78s this phone playing=true 2.9s -> merged | -72s Speaker/506b playing=true 0.2s -> merged | -71s Speaker/506b playing=true 1.9s -> merged | -69s Speaker/506b playing=true 3.6s -> merged | -64s Speaker/506b playing=true 1.2s -> merged | -62s Speaker/506b playing=true 3.0s -> merged | -24s Speaker/506b playing=true 41.0s -> merged | -12s Speaker/506b playing=true 53.1s -> merged | -4s Speaker/506b playing=true 61.3s -> merged
hidden web pages now: open.spotify, youtube
new web pages held for a song start: 2
Widevine: held, opened in 163 ms; asked now: true in 11 ms
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/506b (playing), Speaker/82db, Computer/c48b
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 31 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 81 requests, 7 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  46  GET /me/player
  17  GET /me/player/queue
  8  GET /me/player/devices
  2  GET /me/player/recently-played
  2  GET /me/playlists
  2  PUT /me/player/play
  2  GET /me/following
  1  PUT /me/player
  1  GET /me
this run by kind:
  12  GET /me/player
  3  GET /me/player/queue
  2  GET /me/following
  1  GET /me/player/devices
  1  GET /me/player/recently-played
  1  GET /me/playlists
  1  PUT /me/player/play
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1182 kept, pages web 24 / developer API 0, whole reads 1, cut short 0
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
sections: HomeShortsSectionData: Album×8, Playlist artistsets×1, Playlist topic-mix×1; HomeGenericSectionData: Playlist inspiredby-mix×1, Album×7, Playlist topic-mix×1, Playlist format-shows-shuffle×1; HomeGenericSectionData: Album×9; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Album×3, Playlist editorial×3, Artist×3; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist format-shows-shuffle×1, Album×3, Playlist editorial×2, Artist×3; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1, Playlist release-radar×1; HomeGenericSectionData: Artist×10; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, release-radar 37i9dQZEVXb, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · canvas
```
setting: wifi, page usable: true, web signed in: true
record: 48 with a clip, 44 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 8, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 3 banded / 48 judged
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  0Uqg877m2zxsdLQsfZ5AtQ: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  4ozmMfDdkrtUZhDzka92Xm: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  2zYzyRzz6pRmhPzyfMEC8s: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5dSjBOtsr81bahTouvqXaH: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3E3xe7Lppr4LfNvD1ifLrJ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5BC6kr6etk2Y9J62AyI4i3: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  3Qb2QAsOn0GQEa3PF1YKRh: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  4Qa2LME2vWWPXMLnFCGgxU: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3k64vNcgYPkETG7TNgpW4o: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  3ILqA18bPvS8YzM9MJldPQ: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  3fczfDo9KlJZ9f7QqzitoH: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  3ljgp3F2ag2EdtUkm459tu: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  5MV3NO1N756DFCoyjVWih6: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  6IjINOLuPnJFOKBXt0XzC8: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5lFuwtcOrlNm7tt9GDygt7: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  Kaiju / sakanaction: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0Aq4HZ8wFxt8wcHmS79VVE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 11) [asked 202x360, got 202x359, read 18/18]
  62lk71BlPo7f1KNEifisix: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  73PjaJWkRvlTqGekbZ3rjZ: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7JcKgDATJsEXbX8m0BZgb4: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2CbGuO0LtVvbh3umN3mDwM: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5cvN2iAlXgvnoILev43kxQ: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  3CmVQtVx9KlzOuPhRJRShH: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  69gjQpIkp1ZA4XlCRAm67T: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  0V8jyTvxnzeM4eL6uYaRmh: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  3s22Xm5dRHwAfDpUgyb9OK: none: one side only (top 125 / bottom 0 of 359 rows, 28 frames, wobble 17) [asked 202x360, got 202x359, read 28/28]
  4USJJ2XRdfGHvyLuot0HKo: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  5ZexeTw2ZDhQDgVdITKKdM: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7fw70aWMuI2zr9EukkGmuF: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7z4LDuqnHFy9ownckU6uvf: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7iMmJciZihn8wrKGabtTLU: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  4XdqhvEAFjRKCpHIZ9LFB2: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  19lIivP65x5W53WriQSCTd: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  1oFqKeepmT5S8BCGqJl7Ar: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  1797TbHHrKxxVyk2u5td2F: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  59hVbgr8rfYkDbHfr8RcGI: none: edge not bright (top 43 / bottom 66 of 359 rows, 30 frames, wobble 0) [asked 202x360, got 202x359, read 30/30]
canvas place: cover 50 %, main 0 %
stage changes:
  7z4LDuqnHFy9ownckU6uvf: plain (first song)
  5lFuwtcOrlNm7tt9GDygt7: slide
  7z4LDuqnHFy9ownckU6uvf: dissolve
  65X2koe1LhDgQmRkNdJFv9: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 111 ms at 13 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 142 ms at 17 ms
  5lFuwtcOrlNm7tt9GDygt7: slide, came in as still, first frame still, clip's first picture 150 ms at 10 ms
  7z4LDuqnHFy9ownckU6uvf: slide, came in as still, first frame still, clip's first picture 198 ms at 9 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  65X2koe1LhDgQmRkNdJFv9: no slide, came in as cover, first frame cover, clip's first picture 143 ms at 2 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  65X2koe1LhDgQmRkNdJFv9: no slide, came in as still, first frame still, clip's first picture 134 ms at 12 ms
probe: ok clip canvaz.scdn.co
```

### PASS · player · skip trace
```
⏭ slide · asked 2 ms · state 211 ms · screen - · art whole · expected spotify:5lFuwtcOrlNm7tt9GDygt7 · player next spotify:5lFuwtcOrlNm7tt9GDygt7 · came spotify:5lFuwtcOrlNm7tt9GDygt7 (as expected)
```

### PASS · spotify · home recent
```
seen 6 places (front spotify:album), app heard 20 songs, history asked 6 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 6807 KB)
artist releases: none yet
last artist times: none since the app started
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
store: 2 albums with a moving cover, 26 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: album: kr: no album with the same artist and name (0 results); us: no album with the same artist and name (50 results); jp: no album with the same artist and name (50 results); kr web: no album with the same artist and name (50 results); us web: no album with the same artist and name (50 results)
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 53 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 39 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 19 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 62 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 24 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 9 ms (7111 KB/s, 58 times what it needs); past 1 MB: 524288 bytes in 24 ms (21333 KB/s, 175 times what it needs); three quarters in: HTTP 403 after 18 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 64 ms (8000 KB/s, 123 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 34 ms (15058 KB/s, 106 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 33 ms (1939 KB/s, 15 times what it needs); past 1 MB: 524288 bytes in 34 ms (15058 KB/s, 124 times what it needs); three quarters in: 65536 bytes in 17 ms (3764 KB/s, 31 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 14 ms (4571 KB/s, 37 times what it needs); past 1 MB: 524288 bytes in 21 ms (24380 KB/s, 201 times what it needs); three quarters in: 65536 bytes in 22 ms (2909 KB/s, 23 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.mtk.avc.decoder
c2.mtk.vp9.decoder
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
  'BLOODY STREAM - JoJo's Bizar' / 'Anime Pro - Anime on Piano • 조회수 25만' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream - Coda [Jojo’s' / 'Glasses Duck • 조회수 17만회 • 1:32' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'Dance with STEEL BALL RUN' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Reina • 조회수 18만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Op ' / '동영상 • Idk Pochiツ • 조회수 52만회' row watch, title watch, item id yes, play none, type UGC -> SONG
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
  'BLOODY STREAM(オルゴール)' / 'Mutsuhiro Nishiwaki • アニソンベスト Vol.12' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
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
last search by the app: top SONG, songs 33, videos 0, artists 6, albums 3, playlists 5; plain: 1 card, shelves [], 30 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-15s album pages for 'AIZO': 3 albums answered, opened 'AIZO(立体音響カラオケ)[原曲歌手:King Gnu）' 1 rows, 1 to play ['AIZO(立体音響カラオケ)[原曲歌手:King Gnu' by '歌っちゃ王' 0s] | 'AIZO(カラオケ) [原曲歌手:King Gnu]' 1 rows, 1 to play ['AIZO(カラオケ) [原曲歌手:King Gnu]' by '歌っちゃ王' 0s] | 'AIZO(ガイド無しカラオケ) [原曲歌手:King Gnu]' 11 rows, 11 to play ['AIZO(ガイド無しカラオケ) [原曲歌手:King G' by '歌っちゃ王' 0s; 'AIZO(ガイド無しカラオケ) +1Key[原曲歌手:K' by '歌っちゃ王' 0s; 'AIZO(ガイド無しカラオケ) +2Key[原曲歌手:K' by '歌っちゃ王' 0s]
-15s want 'AIZO' / 'King Gnu' 215s on 'AIZO': none of 67 rows [ATV 'AIZO (From "Jujutsu Kaisen") [City Pop V' by 'Tiago Pereira 및 Rick Cov' 115s; ATV '傘 - Umbrella' by 'King Gnu' 204s; ATV 'Kaikai Kitan' by 'Eve(이브)' 222s; ATV '硝子窓 - GLASS WINDOW' by 'King Gnu' 220s; ATV '2 Μ Ο Я Ο - 2MORO' by 'King Gnu' 178s; ATV 'AIZO（カラオケ）[Originally Performed By King-' by 'Karaoke Manekineko' 219s; ATV 'MASCARA' by 'King Gnu' 216s; ATV '逆夢 - Sakayume' by 'King Gnu' 308s]
```

### PASS · youtube music · start times: last songs
```
-375s warm-up: visitor id yes 242 ms, InnerTubeX built 5 ms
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
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 85 lines, word sync true, 917 ms, isrc from deezer, tr=en-US tl=ja-Latn
lyrics lookup times:
Day Trip: first 0.7 s, all 12.1 s (translation)
meguri: first 1.1 s, all 2.3 s (translation)
AIZO: first 0.9 s, all 4.1 s (translation)
SPECIALZ - King Gnu Dome Tour : first 1.7 s, all 3.9 s (translation)
烏 - Raven: first 0.6 s, all 2.4 s (translation)
synced sources asked: apple_ttml, lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; Apple Music (lrc.red) first; asked again for 0 kept songs, 0 of them its lyrics now
sources for this song (this run):
unison: NONE · 0.3 s
ytm_lyrics: NONE · 0.0 s
qq: NONE · 0.2 s
apple_ttml: USED · word · 0.9 s
lyricsplus: OTHER · word · 0.2 s
betterlyrics: OTHER · word · 0.2 s
portato: OTHER · word · 0.4 s
netease: OTHER · line · 0.9 s
lrclib: OTHER · line · 0.9 s
kugou: OTHER · line · 0.4 s
web: USED · blog.naver.com/seesawgame_- · 3.2 s
synced sources over the last songs:
apple_ttml: shown 5, answered 5, nothing 0, not waited for 0, skipped 0 (of 5 songs)
lyricsplus: shown 0, answered 4, nothing 0, not waited for 1, skipped 0 (of 5 songs)
betterlyrics: shown 0, answered 3, nothing 1, not waited for 1, skipped 0 (of 5 songs)
portato: shown 0, answered 2, nothing 2, not waited for 1, skipped 0 (of 5 songs)
unison: shown 0, answered 0, nothing 5, not waited for 0, skipped 0 (of 5 songs)
ytm_lyrics: shown 0, answered 0, nothing 5, not waited for 0, skipped 0 (of 5 songs)
netease: shown 0, answered 3, nothing 0, not waited for 2, skipped 0 (of 5 songs)
lrclib: shown 0, answered 3, nothing 1, not waited for 1, skipped 0 (of 5 songs)
qq: shown 0, answered 0, nothing 3, not waited for 2, skipped 0 (of 5 songs)
kugou: shown 0, answered 2, nothing 2, not waited for 1, skipped 0 (of 5 songs)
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
lrc.red 200, 46 lines, word sync true (55 ms)
lyrics-api.binimum.org 200, 1 results (87 ms)
```

### WARN · lyric video reading · recent readings
```
12-27 09:58 · auto · goethe - Warumono · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 09:53 · auto · Bialystocks - Onigashima · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 09:35 · auto · luv - 37℃ · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-26 20:26 · auto · Bialystocks - 花束 · app not open to watch · 20 search hits
  note: not read yet: the app was not open to watch the video
  search: 20 results, 1 lyric videos
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 3 picture streams
  download: HTTP 403 at 0 MB
  watch: could not be watched (the app was not in front)
12-26 20:23 · auto · goethe - moon · app not open to watch · 20 search hits
  note: not read yet: the app was not open to watch the video
  search: 20 results, 2 lyric videos
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 3 picture streams
  download: HTTP 403 at 2 MB
  watch: could not be watched (the app was not in front)
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 8 picture streams
  download: HTTP 403 at 2 MB
  watch: could not be watched (the app was not in front)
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
YOASOBI - Racing Through The Night (Yoru Ni Kakeru || 夜に駆ける) (Kan/Ar/Eng Lyrics) مترجمة للعربية (276 s)
```

### PASS · lyric video reading · YouTube captions: a known video
```
player API: 5 tracks (en, id (auto), zh-Hans, zh-Hant, ko), Korean cues 43 [ANDROID_VR 1.65.10: OK]
watch page: 5 tracks (en, id (auto), zh-Hans, zh-Hant, ko), Korean cues 0 (served empty)
```

### PASS · lyric video reading · player API: video TS4_gxBBhAE
```
ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
IOS 20.10.4: HTTP 200 OK, 3 picture streams
```

### PASS · lyric video reading · picture file: first 64 KB
```
IOS 20.10.4, 360p video/mp4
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
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,778.7,1244.4
cover: 0.0,34.2,778.7,812.9
plateau: 8.0,870.4,770.7,1126.4
strip: 8.0,1156.4,770.7,1228.4
sheet: -973.3,-939.1,1752.0,1786.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/t1_cover.jpg
mirror seams: top: across 0.5, around 0.6, mirror texture 38.5; bottom: across 9.6, around 7.5, mirror texture 75.6; left: at the window's border; right: at the window's border
```

### PASS · transitions · 1. portrait: player · lyrics
```
window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,778.7,1244.4
cover: 28.0,46.2,92.0,110.2
plateau: 8.0,954.4,770.7,1210.4
sheet: -52.0,-33.8,172.0,190.2
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. landscape: split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,620.2,778.7
pane: 624.2,0.0,1244.4,778.7
cover: 723.6,34.2,1145.1,455.7
plateau: 662.3,455.7,1206.3,684.7
strip: 662.3,696.7,1206.3,762.7
clip box: 624.2,0.0,1244.4,778.7 (melt 0.0, plateau -582.1 from its edge)
sheet: 196.8,-492.6,1671.9,982.5
Canvas: clip 1080x1920, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 0.5, around 0.5, mirror texture 10.1; bottom: under the plateau; left: across 6.8, around 2.5, mirror texture 61.7; right: across 1.4, around 1.7, mirror texture 58.6
```

### PASS · transitions · 2. landscape: split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,449.7,823.0,678.7
strip: 425.5,690.7,823.0,762.7
clip box: 417.5,0.0,831.0,778.7 (melt 20.7, plateau -405.5 from its edge)
sheet: -99.4,-482.6,1347.8,964.6
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. split screen: player · cover
```
window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,618.2,778.7
cover: 104.9,34.2,513.3,442.7
plateau: 104.9,526.7,513.3,762.7
sheet: -405.7,-476.3,1023.9,953.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 2.0, around 2.1, mirror texture 40.5; bottom: across 1.9, around 1.8, mirror texture 42.6; left: across 2.6, around 3.0, mirror texture 53.5; right: across 1.1, around 1.1, mirror texture 43.1
```

### PASS · transitions · 3. split screen: player · lyrics
```
window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,618.2,778.7
cover: 28.0,46.2,92.0,110.2
plateau: 104.9,526.7,513.3,762.7
sheet: -52.0,-33.8,172.0,190.2
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. whole screen: split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,620.2,778.7
pane: 624.2,0.0,1244.4,778.7
cover: 723.6,34.2,1145.1,455.7
plateau: 662.3,455.7,1206.3,684.7
strip: 662.3,696.7,1206.3,762.7
clip box: 624.2,0.0,1244.4,778.7 (melt 0.0, plateau -582.1 from its edge)
sheet: 196.8,-492.6,1671.9,982.5
Canvas: clip 1080x1920, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 0.5, around 0.6, mirror texture 31.4; bottom: under the plateau; left: across 0.6, around 0.6, mirror texture 17.3; right: across 0.6, around 0.6, mirror texture 35.6
```

### PASS · transitions · 4. whole screen: split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,449.7,823.0,678.7
strip: 425.5,690.7,823.0,762.7
clip box: 417.5,0.0,831.0,778.7 (melt 20.7, plateau -405.5 from its edge)
sheet: -99.4,-482.6,1347.8,964.6
picture: shots/t4_lyrics.jpg
```
