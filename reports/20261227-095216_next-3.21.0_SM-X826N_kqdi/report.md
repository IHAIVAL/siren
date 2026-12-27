# Siren Next self test 3.21.0 · SM-X826N
2026-12-27 09:50:48 GMT+09:00, 85 s

**0 fail · 3 warn · 55 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 3.21.0 · SM-X826N · Android 17 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-26 20:29:30 unknown (0) |  |
| INFO | device | speed | slow frames 1.9% of 96012, frame ms p50 14.0 / p95 26.5 / p99 44.5 (120 Hz) · start: first frame 0.45 s, home row 0.66 s, fresh row 7.44 s |  |
| INFO | device | lyrics page frames | lyrics page: 4753 frames, mean 14.1 ms (ui 3.6, render 4.4, gpu 3.7), late 0.0 % |  |
| INFO | player | layout now | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 1 photo crops of 1 photos (0.7 MB), 0 songs, 1 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 1 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 101 ms, film 2700 ms, 4239 KB, 1080x970, c2.mtk.avc.encoder | 5232 |
| PASS | player | song share film: the playing song with its clip | 1080x1920 -> 1080x1920, 13930 ms long, picture 60 ms, film 1924 ms, 11606 KB, c2.mtk.avc.encoder | 1985 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 173 frames · ok the player grew over 53 frames · ok the tabs stayed in place as the player opened beside the pages |  |
| PASS | player | round · split · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · split · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · split · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · split · queue | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · split · song info | window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · full · cover | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · full · lyrics | window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| INFO | playback | state and output | remote of another Siren (PC), up next 19 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 19 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| INFO | playback | Siren on the watch | inside: build 213, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 771 ms, stalls 0, other Siren players: Speaker/506b (playing), Computer/ecf1, Computer/7c54 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 46 today (2 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 120 |
| PASS | spotify | player state (/me/player) | answered | 306 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 207 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 217 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1709 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 21, played again 0, put forward 27 | 616 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 260 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 174 ms, open in 941 ms, 29 s long | 1115 |
| WARN | spotify | canvas | answered, no clip | 100 |
| PASS | player | skip trace | 1 presses, each the song expected |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=2.3 meanErr=224ms snaps=262 |  |
| PASS | spotify | home recent | seen 5 places (front spotify:album), app heard 20 songs, history asked 15 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 54 ms, songs 22 ms, page 849 ms, web motion 45 ms, photo 92 ms) | 2022 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (50 results); web: no album id; kept 2 | 1804 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 2109 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 951 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 576 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 23 ms (22260 KB/s, 183 times what it needs) | 756 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 8192x4320 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| PASS | youtube music | up-next: songs with their videos | signed in: 50 songs, 44 with a video, 44 with a table of its parts (at most 1 parts) | 961 |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video -_3efa5rC00: itag 140 AAC 130kbps 44.1kHz, 1050392 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 2125 |
| PASS | youtube music | fallback mode: last stand-ins | 1 events |  |
| PASS | youtube music | start times: last songs | 3 events |  |
| PASS | lyrics | now playing: what was found | Web · Apple Music (lrc.red): 72 lines synced, 64 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 31 candidates | 1228 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 236 |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 48 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 793 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1357 |
| PASS | lyric video reading | player API: video TS4_gxBBhAE | 1 of 3 clients gave picture streams | 726 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 147 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2646 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 396 |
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
app: Siren Next 3.21.0 (code 213, fast)
core (Rust): 0.7.0
saved files: none broken
settings files: siren_itx 162 KB, siren 82 KB, car 1 KB, now_playing_widget 0 KB
same songs written down: 18 pairs
on-device sound (core): 44100 Hz, 128 ms ahead, 116 ms to the ear, 0 underruns
device: samsung SM-X826N (gts10p), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 1244x779dp, density 2.25, refresh 120 Hz, screen corners 12.9dp
battery saver: false
network: Wi-Fi
playing: TiDE - Window (SPOTIFY, 273 s, playing)
```

### INFO · device · home screen widgets
```
density 2.25, screen 1244x779dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
12-26 20:29:30 · unknown (0) · importance 300
12-26 20:29:30 · killed by signal · importance 125 · went to sleep (test app, not used)
12-26 19:14:51 · unknown (0) · importance 300
12-26 19:14:51 · killed by signal · importance 125 · went to sleep (test app, not used)
12-26 18:39:13 · exited itself · importance 400
```

### INFO · device · speed
```
slow frames 1.9% of 96012, frame ms p50 14.0 / p95 26.5 / p99 44.5 (120 Hz)
phone: thermal none; battery 22.1 → 26.8 °C; power saving off; app started 929 s ago
behind the pages: colour, 100 %
recorded over 929 s, 18 not measured
slow frames, avg ms: delay=2.3 anim=1.3 draw=2.1 sync=0.6 issue=16.1 swap=0.7 gpu=3.2 total=26.4
movements (missed: refreshes without a frame; late: past the deadline):
  player open x3: 158 frames, missed 201 (56.0 %), 143 in a row | avg wait 24.9, main 8.0 (input 0.0, anim 2.5, layout 0.1, draw 5.4), render 13.1, gpu 2.5, worst 1258.8 ms, over 50 ms 16 (delay 10, issue 4, draw 2) | tap to start median 20, worst 128 ms, at the limit 1, first shown at median 1, worst 4 %, pages made 0, again 32 | values worked out 8 a frame, player composed 7 | line pictures 0, blurs 0 | web at work in 10 | 0.5 s after: 326 frames, late 1, over 2 refreshes 70, longest 86.0ms/68.3 delay=39.2 anim=11.2 layout=2.8 draw=3.2 issue=26.5 swap=0.5 gpu=2.7 [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0] [page.rows 8.0]
    143 in a row at 64 to 100 % of its way, ended by 1258.8ms/69.9 delay=1196.3 anim=15.3 draw=17.2 sync=0.5 issue=24.6 swap=0.8 gpu=4.8 [page.rows 16.2] [root.compose 1.4] [page.wash 0.0] [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0], after 60.3ms/78.3 delay=14.1 anim=10.0 draw=12.7 issue=19.7 gpu=3.3 [page.rows 14.9] [page.wash 0.0] [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0]
  player held ready x20: 72 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.5, main 1.1 (input 0.2, anim 0.5, layout 0.1, draw 0.4), render 4.7, gpu 3.7, worst 19.8 ms, over 50 ms 0 | line pictures 1, blurs 0 | web at work in 0 | 0.5 s after: 958 frames, late 0, over 2 refreshes 380, longest 32.8ms/100936.4 delay=9.4 anim=0.5 draw=0.8 issue=11.6 swap=0.5 gpu=2.5 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0]
  lyrics open x13: 598 frames, missed 290 (32.7 %), 7 in a row | avg wait 10.6, main 13.4 (input 0.0, anim 3.0, layout 0.1, draw 10.4), render 6.3, gpu 4.2, worst 139.0 ms, over 50 ms 104 (delay 74, draw 26, anim 4) | tap to start median 0, worst 5 ms, at the limit 0, first shown at median 2, worst 2 %, pages made 0, again 627 | values worked out 62 a frame, player composed 1 | line pictures 13, blurs 0 | web at work in 0 | 0.5 s after: 1502 frames, late 0, over 2 refreshes 14, longest 45.1ms/28551.6 input=1.2 anim=7.7 draw=23.7 issue=7.2 swap=0.6 gpu=4.4 [stage 0.1] [lyrics.page 0.0] [plateau.face 0.0] [Lyrics.measure 0.1] [page.rows 19.5] [page.compose 0.8]
    7 in a row at 54 to 88 % of its way, ended by 137.3ms/228427.8 delay=62.9 anim=6.5 draw=48.6 sync=0.7 issue=15.8 swap=0.8 gpu=1.6 [Lyrics.measure 0.3] [page.rows 50.0] [page.compose 2.3] [plateau.face 0.0] [lyrics.page 1.4] [Lyrics.drawRow 0.4] [Lyrics.drawVertices 0.2] [canvas.ambient 0.0] [stage 0.0], after 133.8ms/228477.8 delay=57.1 anim=13.3 draw=41.8 sync=5.0 issue=13.0 swap=0.6 gpu=2.9 [Lyrics.measure 0.4] [page.rows 53.1] [page.compose 2.8] [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.3] [stage.mirror 0.0]
  lyrics close x13: 1184 frames, missed 33 (2.7 %), 3 in a row | avg wait 1.2, main 4.3 (input 0.0, anim 1.7, layout 0.1, draw 2.6), render 4.0, gpu 4.2, worst 69.2 ms, over 50 ms 10 (delay 8, draw 2) | tap to start median 0, worst 5 ms, at the limit 0, first shown at median 2, worst 8 %, pages made 0, again 86 | values worked out 62 a frame, player composed 1 | line pictures 13, blurs 0 | web at work in 22 | 0.5 s after: 952 frames, late 0, over 2 refreshes 336, longest 75.4ms/229286.1 delay=25.2 anim=3.6 draw=26.7 sync=0.7 issue=17.0 swap=0.5 gpu=1.9 [plateau.face 0.0] [canvas.ambient 0.1] [stage 0.0] [page.rows 30.3] [page.compose 1.8]
    3 in a row at 100 to 100 % of its way, ended by 64.1ms/10293.2 delay=33.1 anim=9.2 draw=11.0 sync=0.6 issue=8.0 gpu=1.8 [page.rows 11.6] [root.compose 3.0] [page.wash 0.0] [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.0] [Lyrics.measure 0.1], after 54.2ms/10293.2 delay=5.8 anim=15.0 draw=18.3 sync=0.9 issue=12.2 gpu=1.6 [page.wash 0.0] [Lyrics.measure 0.2] [page.rows 6.6] [root.compose 1.7] [stage 0.0] [plateau.face 0.0] [canvas.ambient 0.0]
  whole window by finger x1: 66 frames, missed 4 (5.7 %), 1 in a row | avg wait 3.5, main 7.2 (input 0.3, anim 2.1, layout 0.0, draw 4.7), render 4.7, gpu 4.1, worst 39.6 ms, over 50 ms 0 | values worked out 45 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames
    1 in a row 61 to 78 ms from its start, ended by 26.9ms/30043.3 delay=11.0 anim=2.9 draw=3.2 issue=4.4 gpu=4.5 [Lyrics.measure 5.5] [plateau.face 0.0] [lyrics.page 1.1] [Lyrics.drawRow 0.3] [Lyrics.drawVertices 0.1] [Lyrics.layerCache 0.0] [canvas.ambient 0.0] [stage 0.0], after 27.6ms/30043.3 delay=2.9 anim=1.9 draw=12.4 issue=4.4 gpu=5.1 [Lyrics.measure 5.5] [plateau.face 0.0] [lyrics.page 0.5] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [Lyrics.layerCache 0.0] [canvas.ambient 0.0] [stage 0.0]
  whole window in x5: 555 frames, missed 20 (3.5 %), 2 in a row | avg wait 1.8, main 5.4 (input 0.0, anim 2.0, layout 0.1, draw 3.4), render 5.1, gpu 3.8, worst 54.6 ms, over 50 ms 2 (delay 2) | tap to start median 4, worst 5 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 2 | values worked out 66 a frame, player composed 1 | line pictures 20, blurs 0 | web at work in 0 | 0.5 s after: 230 frames, late 0, over 2 refreshes 20, longest 38.8ms/207444.5 delay=0.6 anim=8.4 draw=11.6 issue=13.2 gpu=4.2 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [stage 0.0] [plateau.face 0.0] [page.rows 5.9] [root.compose 1.5]
    2 in a row at 26 to 44 % of its way, ended by 32.2ms/270002.1 delay=16.8 anim=1.8 draw=3.2 issue=5.6 gpu=4.0 [plateau.face 0.0] [lyrics.page 5.0] [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.1] [Lyrics.layerCache 0.0] [canvas.ambient 0.0] [stage 0.0] [Lyrics.measure 0.6], after 23.0ms/270002.1 delay=2.6 anim=1.2 draw=8.1 issue=5.5 gpu=3.7 [lyrics.page 5.2] [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.1] [Lyrics.layerCache 0.0] [canvas.ambient 0.0] [stage 0.0] [Lyrics.measure 1.5] [plateau.face 0.0]
  second pane in x4: 438 frames, missed 24 (5.2 %), 3 in a row | avg wait 2.6, main 5.9 (input 0.0, anim 1.9, layout 0.1, draw 4.0), render 5.3, gpu 3.7, worst 46.4 ms, over 50 ms 0 | tap to start median 0, worst 4 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 63 a frame, player composed 0 | line pictures 22, blurs 0 | web at work in 0 | 0.5 s after: 399 frames, late 0, over 2 refreshes 12, longest 26.3ms/36176.6 anim=6.0 draw=4.8 sync=1.5 issue=9.6 swap=1.1 gpu=3.5 [Lyrics.drawRow 0.6] [Lyrics.drawVertices 0.2] [Lyrics.layerCache 0.0] [Lyrics.measure 1.2]
    3 in a row at 33 to 55 % of its way, ended by 33.5ms/35784.9 delay=20.6 anim=2.2 draw=3.1 issue=4.6 gpu=2.6 [stage 0.0] [lyrics.page 0.4] [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.1] [Lyrics.layerCache 0.0] [plateau.face 0.0] [Lyrics.measure 0.7], after 46.4ms/35801.6 delay=18.5 anim=4.2 draw=14.4 issue=6.0 swap=0.7 gpu=2.5 [Lyrics.measure 1.3] [stage 0.0] [lyrics.page 0.4] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [Lyrics.layerCache 0.0] [plateau.face 0.0]
  second pane out x4: 454 frames, missed 16 (3.4 %), 2 in a row | avg wait 2.1, main 5.7 (input 0.0, anim 2.0, layout 0.1, draw 3.6), render 4.2, gpu 3.8, worst 42.2 ms, over 50 ms 0 | tap to start median 0, worst 2 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 61 a frame, player composed 0 | line pictures 23, blurs 0 | web at work in 0 | 0.5 s after: 120 frames, late 0, over 2 refreshes 4, longest 21.3ms/40201.6 delay=0.5 anim=4.2 draw=3.3 sync=1.5 issue=7.9 swap=0.5 gpu=3.6 [Lyrics.drawRow 0.4] [Lyrics.drawVertices 0.1] [Lyrics.layerCache 0.0] [Lyrics.measure 0.9]
    2 in a row at 64 to 75 % of its way, ended by 37.9ms/271152.1 delay=16.8 anim=5.9 draw=5.4 sync=0.8 issue=5.5 gpu=3.2 [stage 0.4] [lyrics.page 0.0] [plateau.face 0.0] [Lyrics.drawRow 0.7] [Lyrics.drawVertices 0.2] [Lyrics.layerCache 0.1] [Lyrics.measure 4.0] [canvas.ambient 0.0], after 42.2ms/271160.4 delay=11.6 anim=7.0 draw=13.0 issue=7.5 swap=0.5 gpu=2.1 [Lyrics.drawRow 0.6] [Lyrics.drawVertices 0.2] [Lyrics.layerCache 0.0] [canvas.ambient 0.0] [Lyrics.measure 8.0] [stage 0.0] [lyrics.page 0.0] [plateau.face 0.0]
  whole window out x5: 594 frames, missed 11 (1.8 %), 2 in a row | avg wait 1.3, main 5.0 (input 0.0, anim 1.9, layout 0.1, draw 3.1), render 5.8, gpu 3.4, worst 37.4 ms, over 50 ms 0 | tap to start median 4, worst 4 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 68 a frame, player composed 0 | line pictures 26, blurs 0 | web at work in 0 | 0.5 s after: 394 frames, late 0, over 2 refreshes 16, longest 23.5ms/210144.5 anim=2.9 draw=3.7 issue=13.0 gpu=3.0 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [Lyrics.measure 0.1]
    2 in a row at 38 to 55 % of its way, ended by 37.4ms/262660.4 delay=17.1 anim=4.9 draw=3.5 issue=5.5 gpu=5.8 [plateau.face 0.0] [lyrics.page 1.3] [Lyrics.drawRow 0.3] [Lyrics.drawVertices 0.1] [Lyrics.layerCache 0.0] [canvas.ambient 0.0] [stage 0.0] [Lyrics.measure 7.9], after 33.5ms/262660.4 delay=4.2 anim=1.4 layout=2.1 draw=14.3 issue=5.9 gpu=5.0 [Lyrics.measure 7.8] [plateau.face 0.0] [lyrics.page 0.4] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [Lyrics.layerCache 0.0] [canvas.ambient 0.0] [stage 0.0]
  player close x2: 168 frames, missed 45 (21.1 %), 6 in a row | avg wait 8.4, main 7.9 (input 0.0, anim 3.5, layout 0.1, draw 4.3), render 10.5, gpu 1.9, worst 99.6 ms, over 50 ms 14 (delay 8, anim 4, draw 2) | tap to start median 10, worst 12 ms, at the limit 0, first shown at median 4, worst 4 %, pages made 0, again 27 | values worked out 7 a frame, player composed 4 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 32 frames, late 0, over 2 refreshes 8, longest 23.7ms/53684.8 draw=0.6 issue=19.2 swap=0.9 gpu=2.3
    6 in a row at 100 to 100 % of its way, ended by 99.6ms/53893.2 delay=57.7 anim=23.2 draw=5.2 issue=11.2 swap=0.6 gpu=1.7 [stage 0.3] [stage.mirror 0.1], after 79.5ms/53893.2 delay=6.0 anim=55.3 draw=2.3 issue=13.6 gpu=1.7 [stage 0.0]
    before it: stood 62256 ms, by tap or back, pages under it not made | stood 1127 ms, by tap or back, pages under it not made
  player drawn ahead x3: 12 frames, missed 0 (0.0 %), 0 in a row | avg wait 2.8, main 3.7 (input 0.6, anim 1.2, layout 0.1, draw 1.8), render 10.9, gpu 2.9, worst 35.1 ms, over 50 ms 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 14 frames, late 4, over 2 refreshes 10, longest 32.6ms/11.6 delay=1.1 input=1.3 anim=2.0 draw=4.5 sync=0.7 issue=20.3 swap=0.7 gpu=1.8
over 50 ms in no movement:
  525.2ms/16143.2 delay=45.6 anim=0.7 draw=1.0 sync=0.7 issue=17.5 gpu=2.8 [page.rows 33.0], 6661 ms after page.wash
  525.2ms/16151.6 delay=45.6 anim=0.7 draw=1.0 sync=0.7 issue=17.5 gpu=2.8 [page.rows 33.0], 6661 ms after page.wash
  513.3ms/16134.9 delay=0.6 anim=6.3 draw=44.5 sync=0.9 issue=459.3 swap=0.6 gpu=1.5 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [page.rows 33.0] [page.compose 2.6] [root.compose 0.1], 6619 ms after page.wash
  513.3ms/16143.2 delay=0.6 anim=6.3 draw=44.5 sync=0.9 issue=459.3 swap=0.6 gpu=1.5 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [page.rows 33.0] [page.compose 2.6] [root.compose 0.1], 6619 ms after page.wash
  490.1ms/16109.9 delay=460.1 anim=3.9 draw=3.0 sync=0.5 issue=14.9 gpu=1.7 [page.compose 0.0] [root.compose 0.1], 7136 ms after page.wash
  490.1ms/16118.2 delay=460.1 anim=3.9 draw=3.0 sync=0.5 issue=14.9 gpu=1.7 [page.compose 0.0] [root.compose 0.1], 7136 ms after page.wash
  224.9ms/69.9 delay=128.0 anim=15.5 draw=23.4 sync=0.5 issue=55.4 swap=0.5 gpu=1.6 [stage 6.6] [plateau.face 0.0] [root.compose 0.0], 687 ms after the window came
  224.9ms/236.6 delay=128.0 anim=15.5 draw=23.4 sync=0.5 issue=55.4 swap=0.5 gpu=1.6 [stage 6.6] [plateau.face 0.0] [root.compose 0.0], 687 ms after the window came
  195.5ms/232543.7 delay=135.4 anim=15.5 draw=26.5 issue=10.0 swap=1.0 gpu=7.7 [page.rows 54.6] [page.compose 2.3] [plateau.face 0.0] [stage 0.0] [canvas.ambient 0.0], 11315 ms after lyrics close
  195.5ms/232552.1 delay=135.4 anim=15.5 draw=26.5 issue=10.0 swap=1.0 gpu=7.7 [page.rows 54.6] [page.compose 2.3] [plateau.face 0.0] [stage 0.0] [canvas.ambient 0.0], 11315 ms after lyrics close
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 17 times, 10.5 s)
work put off while something moved: 41 times, 2905 ms at most
player standing, face off: 76331 frames, mean 14.5 ms (ui 1.8, render 6.3, gpu 3.8), late 0.0 %, late with a hidden web page at work 2
lyrics page: 4753 frames, mean 14.1 ms (ui 3.6, render 4.4, gpu 3.7), late 0.0 %
lyrics beside: 3647 frames, mean 12.3 ms (ui 2.7, render 4.6, gpu 3.5), late 0.0 %
lyrics drawing: captions drawn 6675 (reading the clock 2255), line layers now 19, lines rasterized 683 (596.0 MB)
lyrics rasters: 0.73 lines / s, evicted before drawn 0; poured backgrounds blurred 10, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  177 ms 0 ms after the window came, 47 stacks
    35x other: SpotifyWebDevice$KeepAliveWebView.<init> < SpotifyWebDevice.make < SpotifyWebDevice.start (in N.IZ)
    5x other: SpotifyWebDevice.make < SpotifyWebDevice.start < MainActivity.startDevice (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
    2x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x other: LocalDeviceNameKt.localDeviceName < PhoneLink.name < Link.name (in BinderProxy.transactNative)
  135 ms 555 ms after the window came, 23 stacks
    6x other: CanvasStore.follow < SirenApp$onCreate$128$1.emit (in Thread.nativeCreate)
    3x other: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    2x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x other: UniffiLib.uniffi_siren_ffi_fn_method_sirenlink_state_changed < SirenLink.stateChanged < Link$install$3$1.emit (in UniffiLib.uniffi_siren_ffi_fn_method_sirenlink_state_changed)
  123 ms 690 ms after the window came, 22 stacks
    8x other: PlaybackService.onCreate (in BinderProxy.transactNative)
    4x other: UniffiLib.uniffi_siren_ffi_fn_method_sirenlink_state_changed < SirenLink.stateChanged < Link$install$3$1.emit (in UniffiLib.uniffi_siren_ffi_fn_method_sirenlink_state_changed)
    2x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    2x other: WidgetShape$Companion.ids < NowPlayingWidget$Companion$follow$1$4.emit (in BinderProxy.transactNative)
  1198 ms in player open, at 66 to 100 % of its way, 64 stacks
    59x waits for work: MediaDrm.isCryptoSchemeSupportedNative < MediaDrm.isCryptoSchemeSupported < MediaDrmBridge.k (in MediaDrm.isCryptoSchemeSupportedNative)
    2x layout: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda44.invoke (in GraphicsLayerOwnerLayer.updateOutline)
    2x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x draw: PlateauAt.getFolded < PlateauKt.Plateau_TWEBen0$lambda$4$0 < PlateauKt.$r8$lambda$6uq-xfNmddNsj43VwEnI-Vjk6V8 (in PlateauAt.getFolded)
  49 ms in player open, at 8 to 42 % of its way, 9 stacks
    1x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda60.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in LineBreaker.nComputeLineBreaks)
    1x layout: HomeKt$RecentTilesLayout$1$1$2$1.$r8$lambda$24Y3AT8gOM8zaaREIN91jT7S1ac < HomeKt$RecentTilesLayout$1$1$2$1$$ExternalSyntheticLambda0.invoke (in UtilsKt.positionForHaze)
    1x draw: NodeCoordinator.getLayoutDirection < LayoutNodeDrawScope.drawDirect-eZhPAX0$androidx_compose_ui_ui < LayoutNodeDrawScope.performDraw (in NodeCoordinator.getLayoutDirection)
    1x draw: View.drawBlurEffect < View.updateDisplayListIfDirty < View.draw (in View.drawBlurEffect)
  42 ms in player open, at 11 to 41 % of its way, 9 stacks
    4x draw: MediaClipPlayer.open < MediaClipPlayer.start < ClipShow.openIfReady (in MediaPlayer._setDataSource)
    2x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x draw: AlbumWashKt.$r8$lambda$rCz3YvEHB1Cq99j5cLSqMkOyFK4 < AlbumWashKt$$ExternalSyntheticLambda10.invoke (in Object.internalClone)
    1x coroutine: TopLight.lights < TopLight.mean < TopLight.look (in Cleaner.add)
  44 ms 24 ms after player open, 7 stacks
    2x other: N.VJJJ < ExternalBeginFrameSourceAndroid.doFrame < Choreographer$CallbackRecord.run (in N.VJJJ)
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: FileUtils.sync < SharedPreferencesImpl.writeToFile < SharedPreferencesImpl.-$$Nest$mwriteToFile (in FileDescriptor.sync)
    1x other: MediaRouter2$TransferCallback.onTransfer < MediaRouter2.lambda$notifyTransfer$11 < MediaRouter2$$ExternalSyntheticLambda15.run (in MediaRouter2$TransferCallback.onTransfer)
  71 ms in lyrics open, at 100 to 100 % of its way, 14 stacks
    3x draw: PagesKt.$r8$lambda$pcCDr96vRyxsLCClpebv8wwtyMc < PagesKt$$ExternalSyntheticLambda12.invoke (in BaseRecordingCanvas.nDrawText)
    2x compose: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x compose: SelfTest.summaryLine < SettingsPagesKt.$r8$lambda$QHJHiaApWOYiD9YGfTICqCQeYT0 < SettingsPagesKt$$ExternalSyntheticLambda141.invoke (in HashMap.getNode)
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in MeasurePassDelegate.forEachChildAlignmentLinesOwner)
  69 ms in lyrics open, at 8 to 68 % of its way, 11 stacks
    2x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in ParagraphLayoutCache.setLayoutDirection)
    1x compose: SecureVault.decrypt < SecureVault.get < Link.secret (in NativeCrypto.RAND_bytes)
    1x layout: PlayerWayKt.placed$lambda$0$0 < PlayerWayKt.$r8$lambda$UW4giFzQ3fat2G-z0BpWcnERp5U < PlayerWayKt$$ExternalSyntheticLambda5.invoke (in SnapshotStateObserver.observeReads)
    1x draw: PagesKt.$r8$lambda$pcCDr96vRyxsLCClpebv8wwtyMc < PagesKt$$ExternalSyntheticLambda12.invoke (in BaseRecordingCanvas.nDrawText)
  64 ms in lyrics open, at 99 to 100 % of its way, 12 stacks
    2x compose: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x compose: PartsKt.GroupRow < SettingsPagesKt.$r8$lambda$gaJaXpKko5A_mMcpVjK-FBz00Cg < SettingsPagesKt$$ExternalSyntheticLambda136.invoke (in AbstractMap.containsEntry$kotlin_stdlib)
    1x compose: PartsKt.GroupRow < SettingsPagesKt.$r8$lambda$QHJHiaApWOYiD9YGfTICqCQeYT0 < SettingsPagesKt$$ExternalSyntheticLambda141.invoke (in ArrayList.clear)
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in LineBreaker$Result.getLineWidth)
  466 ms 6674 ms after page.wash, 64 stacks
    64x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  46 ms 7525 ms after page.wash, 9 stacks
    9x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  55 ms 535 ms after lyrics open, 9 stacks
    1x compose: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x compose: SettingsPagesKt.$r8$lambda$QHJHiaApWOYiD9YGfTICqCQeYT0 < SettingsPagesKt$$ExternalSyntheticLambda141.invoke < PartsKt.Group (in ArrayList.get)
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in View.invalidateInternal)
    1x layout: PlayerScreenKt.$r8$lambda$hktKR80FfriFfRDZ9uC26G2Q53Y < PlayerScreenKt$$ExternalSyntheticLambda0.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in ScopeMap.removeScope-impl)
  52 ms 834 ms after lyrics open, 8 stacks
    1x compose: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in Density.toPx-0680j_4)
    1x layout: AppShellKt.Shell$lambda$31$0$8$0 < AppShellKt.$r8$lambda$7SO3TDqiyIw6O5x4dywT2h9hWic < AppShellKt$$ExternalSyntheticLambda1.invoke (in SnapshotKt.readable)
    1x draw: IndirectStateKt.indirectStateObservers < DerivedSnapshotState$ResultRecord.readableHash < DerivedSnapshotState$ResultRecord.isValid (in IndirectStateKt.indirectStateObservers)
  47 ms 933 ms after lyrics open, 6 stacks
    1x compose: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x compose: IconsKt.Icon-sW7UJKQ < PartsKt.GroupRow < SettingsPagesKt.Toggle (in PersistentHashMapBaseIterator.moveToNextNodeWithData)
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in RangesKt___RangesKt.coerceIn)
    1x layout: PlayerWayKt.placed$lambda$0$0 < PlayerWayKt.$r8$lambda$UW4giFzQ3fat2G-z0BpWcnERp5U < PlayerWayKt$$ExternalSyntheticLambda5.invoke (in ViewGroup.onDescendantInvalidated)
  62 ms in player close, at 100 to 100 % of its way, 13 stacks
    13x apply: MediaClipPlayer.drop < MediaClipPlayer.release < ClipShow.drop (in MediaPlayer._reset)
  50 ms in player close, at 100 to 100 % of its way, 10 stacks
    8x apply: MediaClipPlayer.drop < MediaClipPlayer.release < ClipShow.drop (in MediaPlayer._reset)
    1x coroutine: PlateauKt$Plateau$5$1$2.invokeSuspend (in CancellableContinuationImpl.resumeImpl$kotlinx_coroutines_core)
    1x compose: PlayerScreenKt.PlayerScreen$lambda$119$PanePart$126$4$LyricsPart < PlayerScreenKt.PlayerScreen$lambda$119$PanePart$126$4$207 < PlayerScreenKt.$r8$lambda$Yq6d_zBlEUIoV7vFaw2H3kuiJGM (in GapComposer$CompositionContextImpl.invalidate$androidx_compose_runtime_runtime)
  42 ms 644 ms after player close, 10 stacks
    10x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
  66 ms 296075 ms after lyrics close, 10 stacks
    1x compose: HomeRows.recentPlaces < HomeKt.recentPlaces < HomeKt.recentPlaces$default (in String.fastSubstring)
    1x layout: HomeKt$RecentTilesLayout$1$1$2$1.measure-3p2s80s < FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke (in LineBreaker.nComputeLineBreaks)
    1x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke (in Paint.nGetRunCharacterAdvance)
    1x apply: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda44.invoke (in LayoutNode.requestRemeasure$androidx_compose_ui_ui)
  53 ms 296141 ms after lyrics close, 12 stacks
    12x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 4.8, 40.9, 113.0
  stage: 0.1, 6.6, 17.8
  Lyrics.drawRow: 0.1, 3.5, 14.6
  Lyrics.measure: 0.5, 11.8, 7.0
  root.compose: 0.5, 9.2, 5.3
  Lyrics.drawVertices: 0.0, 1.7, 5.2
  stage.mirror: 0.0, 0.7, 0.3
  page.compose: 0.2, 3.7, 0.1
  canvas.ambient: 0.0, 0.8, 0.0
  plateau.face: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.45 s, home row 0.66 s, fresh row 7.44 s
last starts:
  12-26 18:07 first frame 0.76 s, home row 1.03 s, fresh row 8.82 s
  12-26 18:26 first frame 0.39 s, home row 0.73 s, fresh row 0.73 s
  12-26 19:11 first frame 0.50 s, home row 0.83 s, fresh row 3.39 s
  12-26 20:09 first frame 0.45 s, home row 0.78 s, fresh row 4.28 s
  12-27 09:35 first frame 0.45 s, home row 0.66 s, fresh row 7.44 s
```

### INFO · device · lyrics page frames
```
player standing, face off: 76333 frames, mean 14.5 ms (ui 1.8, render 6.3, gpu 3.8), late 0.0 %, late with a hidden web page at work 2
lyrics page: 4753 frames, mean 14.1 ms (ui 3.6, render 4.4, gpu 3.7), late 0.0 %
lyrics beside: 3647 frames, mean 12.3 ms (ui 2.7, render 4.6, gpu 3.5), late 0.0 %
lyrics drawing: captions drawn 6675 (reading the clock 2255), line layers now 19, lines rasterized 683 (596.0 MB)
lyrics rasters: 0.73 lines / s, evicted before drawn 0; poured backgrounds blurred 10, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,34.2,1244.4,447.7
plateau: 839.0,457.7,1236.4,660.7
strip: 839.0,690.7,1236.4,762.7
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-482.6,1761.3,964.6
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 15 of 15 songs' mirrors on the phone, 1 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 111 ms, film 1307 ms, 3499 KB, 1080x1800, c2.mtk.avc.encoder
page: 278 frames, parts 58 ms, film 953 ms, 1512 KB, 1080x940, c2.mtk.avc.encoder
with sound, glass: 278 frames, parts 101 ms, film 2700 ms, 4239 KB, 1080x970, c2.mtk.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 173 frames
ok the player grew over 53 frames
info largest move of the pane in one frame 804dp
ok the tabs stayed in place as the player opened beside the pages
info music bar 653–1213dp → none
```

### PASS · player · round · split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,34.2,1244.4,447.7
plateau: 839.0,457.7,1236.4,660.7
strip: 839.0,690.7,1236.4,762.7
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-482.6,1761.3,964.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.4, around 0.3, mirror texture 33.2; bottom: across 3.2, around 3.1, mirror texture 25.9; left: across 0.4, around 0.6, mirror texture 29.6; right: at the window's border
```

### PASS · player · round · split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 859.0,46.2,923.0,110.2
plateau: 839.0,509.7,1236.4,712.7
strip: 839.0,742.7,1236.4,814.7 content=0.0
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 779.0,-33.8,1003.0,190.2
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · split · lyrics, controls gone
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 859.0,46.2,923.0,110.2
plateau: 839.0,521.7,1236.4,724.7
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 779.0,-33.8,1003.0,190.2
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · split · queue
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,0.0,1244.4,413.5
plateau: 839.0,97.2,1236.4,241.2
strip: 839.0,249.2,1236.4,321.2
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-516.9,1761.3,930.3
picture: shots/r2_queue.jpg
```

### PASS · player · round · split · song info
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,0.0,1244.4,413.5
plateau: 839.0,97.2,1236.4,241.2
strip: 839.0,249.2,1236.4,321.2
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-516.9,1761.3,930.3
picture: shots/r2_song_info.jpg
```

### PASS · player · round · full · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,149.6,497.8,647.3
plateau: 576.0,349.3,1166.2,579.3
strip: 576.0,591.3,1166.2,647.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-472.7,1120.0,1269.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/r3_cover.jpg
mirror seams: top: across 2.2, around 1.9, mirror texture 60.4; bottom: across 1.0, around 1.1, mirror texture 35.1; left: at the window's border; right: across 1.1, around 1.2, mirror texture 15.8
```

### PASS · player · round · full · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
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
playing: true, position 129 s of 273 s
shuffle false, repeat OFF
output: remote of another Siren (PC)
from: ALBUM, up next 19 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -701s answer no session | -695s answer Computer/ecf1 playing=true | -693s answer Speaker/506b playing=true | -663s answer this phone playing=true | -662s answer Speaker/506b playing=true | -526s transfer to this phone play=true | -526s transfer answer ok | -515s answer Computer/ecf1 playing=true | -507s answer Computer/7c54 playing=true | -499s answer Speaker/506b playing=true
media keys and session (last 10): -949s connected io.github.ihaival.siren.next | -949s connected io.github.ihaival.siren.next | -947s connected com.widgets.music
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
play order: spotify > ytm (can't now) > local (can't now)
app queue: off
looked for on another source (last 10): none since the app started
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, code set: false, local network permission: true
looking on the Wi-Fi: true, found: 3
  PHONE app 3.21.0 (playing)
  FOLDABLE app 3.21.0 (playing)
  PC app 0.16.0 (playing)
remote of another Siren: true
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
page heartbeat: last 495s ago (only while a song plays), worst stand-still 771ms, stalls over 1000ms: 0
heartbeats: -939s max gap 771ms [web: open.spotify] | -929s max gap 267ms [web: open.spotify] | -655s max gap 255ms [web: open.spotify] | -645s max gap 252ms [web: open.spotify] | -635s max gap 256ms [web: open.spotify] | -516s max gap 253ms [web: open.spotify] | -506s max gap 252ms [web: open.spotify] | -495s max gap 251ms [web: open.spotify]
▶ to playing (last 20): -665s 228 ms (page awake, nothing played on it yet)
page at rest (last 20): never
states (last 40): -665s playing 0.0s 5Zex [web: open.spotify] | -665s playing 0.0s 5Zex [web: open.spotify] | -665s playing 0.0s 5Zex [web: open.spotify] | -664s playing 0.0s 5Zex [web: open.spotify] | -664s playing 0.0s 5Zex [web: open.spotify] | -664s playing 0.0s 5Zex [web: open.spotify] | -664s playing 0.0s 5Zex [web: open.spotify] | -664s playing 0.0s 5Zex [web: open.spotify] | -663s playing 1.2s 5Zex [web: open.spotify] | -662s paused 1.2s 5Zex [web: open.spotify] | -662s paused 1.2s 5Zex [web: open.spotify] | -526s playing 27.2s 7z4L [web: open.spotify] | -526s playing 27.2s 7z4L [web: open.spotify] | -526s playing 27.2s 7z4L [web: open.spotify] | -525s playing 27.2s 7z4L [web: open.spotify] | -525s playing 27.2s 7z4L [web: open.spotify] | -525s playing 27.2s 7z4L [web: open.spotify] | -525s playing 27.2s 7z4L [web: open.spotify] | -525s playing 27.2s 7z4L [web: open.spotify] | -525s playing 27.2s 7z4L [web: open.spotify] | -524s playing 28.4s 7z4L [web: open.spotify] | -524s playing 28.4s 7z4L [web: open.spotify] | -516s paused 36.2s 7z4L [web: open.spotify] | -516s paused 36.2s 7z4L [web: open.spotify]
commands (last 40): -947s connect() by Handler.handleCallback:1095 [web: open.spotify] | -944s activateElement() by Handler.handleCallback:1095 [web: google search, open.spotify] | -665s sirenRestoreVol() by SpotifyPlayback.pageSwitch-aPcrCvc:308 [web: open.spotify] | -662s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -516s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -516s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify]
Spotify answers (last 20): -664s this phone playing=true 0.5s -> merged | -662s Speaker/506b playing=true 0.3s -> merged | -660s Speaker/506b playing=true 1.9s -> merged | -630s Speaker/506b playing=true 31.7s -> merged | -589s Speaker/506b playing=true 72.9s -> merged | -556s Speaker/506b playing=true 1.5s -> merged | -551s Speaker/506b playing=true 1.6s -> merged | -515s Computer/ecf1 playing=true 36.6s -> merged | -507s Computer/7c54 playing=true 41.5s -> merged | -499s Speaker/506b playing=true 50.0s -> merged | -419s Speaker/506b playing=true 129.9s -> merged | -409s Speaker/506b playing=true 140.0s -> merged | -384s Speaker/506b playing=true 165.2s -> merged | -366s Speaker/506b playing=true 183.3s -> merged | -349s Speaker/506b playing=true 5.1s -> merged | -332s Speaker/506b playing=true 22.9s -> merged | -322s Speaker/506b playing=true 32.8s -> merged | -25s Speaker/506b playing=true 108.3s -> merged | -11s Speaker/506b playing=true 122.2s -> merged | -4s Speaker/506b playing=true 129.8s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 0
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/506b (playing), Computer/ecf1, Computer/7c54
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 12 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 46 requests, 2 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  32  GET /me/player
  7  GET /me/player/devices
  3  GET /me/player/queue
  1  GET /me/player/recently-played
  1  GET /me/playlists
  1  PUT /me/player/play
  1  PUT /me/player
this run by kind:
  32  GET /me/player
  7  GET /me/player/devices
  3  GET /me/player/queue
  1  GET /me/player/recently-played
  1  GET /me/playlists
  1  PUT /me/player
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
sections: HomeShortsSectionData: Album×7, Playlist artistsets×1, Playlist topic-mix×1, Playlist format-shows-shuffle×1; HomeGenericSectionData: Playlist inspiredby-mix×1, Album×8, Playlist release-radar×1; HomeGenericSectionData: Album×9; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1, Playlist release-radar×1; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist topic-mix×7, Playlist artist-mix-reader×2; HomeGenericSectionData: Playlist artistsets×1, Playlist inspiredby-mix×1, Playlist format-shows-shuffle×2, Playlist editorial×3; HomeGenericSectionData: Artist×10; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### WARN · spotify · canvas
```
setting: wifi, page usable: true, web signed in: true
record: 43 with a clip, 39 none
last question: ok none ()
last skipped: none
clip player: opens 7, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 3 banded / 43 judged
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  3Qb2QAsOn0GQEa3PF1YKRh: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  5cvN2iAlXgvnoILev43kxQ: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  19lIivP65x5W53WriQSCTd: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  144pIQC3mpmUkZXMt8fIwb: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  3fczfDo9KlJZ9f7QqzitoH: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  7fw70aWMuI2zr9EukkGmuF: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  Relapse / Jeremy Quartus: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3E3xe7Lppr4LfNvD1ifLrJ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5MV3NO1N756DFCoyjVWih6: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  1797TbHHrKxxVyk2u5td2F: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  7z4LDuqnHFy9ownckU6uvf: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  62lk71BlPo7f1KNEifisix: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3CmVQtVx9KlzOuPhRJRShH: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  Window / TiDE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  39b1lskwYk9W0POCnYQufy: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4USJJ2XRdfGHvyLuot0HKo: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  59hVbgr8rfYkDbHfr8RcGI: none: edge not bright (top 43 / bottom 66 of 359 rows, 30 frames, wobble 0) [asked 202x360, got 202x359, read 30/30]
  1jDJFeK9x3OZboIAHsY9k2: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  1oFqKeepmT5S8BCGqJl7Ar: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  69gjQpIkp1ZA4XlCRAm67T: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  3k64vNcgYPkETG7TNgpW4o: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0Aq4HZ8wFxt8wcHmS79VVE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0Uqg877m2zxsdLQsfZ5AtQ: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  4a48lWUd64bZgHUDx0GZlj: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 11) [asked 202x360, got 202x359, read 18/18]
  3s22Xm5dRHwAfDpUgyb9OK: none: one side only (top 125 / bottom 0 of 359 rows, 28 frames, wobble 17) [asked 202x360, got 202x359, read 28/28]
  6GC8uPAFLoe4FKjlHwBFam: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  5BC6kr6etk2Y9J62AyI4i3: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  2zYzyRzz6pRmhPzyfMEC8s: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2aQpmTVc26tkNVChUYzZcS: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  4ozmMfDdkrtUZhDzka92Xm: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  7JcKgDATJsEXbX8m0BZgb4: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3ljgp3F2ag2EdtUkm459tu: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  花束 / Bialystocks: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  2CbGuO0LtVvbh3umN3mDwM: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7sMRDjjwsB7wQEBOkdfg0i: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  4Qa2LME2vWWPXMLnFCGgxU: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  5ZexeTw2ZDhQDgVdITKKdM: plain (first song)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  5ZexeTw2ZDhQDgVdITKKdM: dissolve
  7z4LDuqnHFy9ownckU6uvf: dissolve
  5ZexeTw2ZDhQDgVdITKKdM: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as cover, first frame cover, clip's first picture 189 ms at 0 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as still, first frame still, clip's first picture 154 ms at 25 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 184 ms at 52 ms
  5ZexeTw2ZDhQDgVdITKKdM: slide, came in as still, first frame still, clip's first picture 169 ms at 27 ms
  7z4LDuqnHFy9ownckU6uvf: slide, came in as still, first frame still, clip's first picture 170 ms at 26 ms
  5ZexeTw2ZDhQDgVdITKKdM: slide, came in as still, first frame still, clip's first picture 188 ms at 2 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as still, first frame still, clip's first picture 132 ms at 17 ms
probe: ok none ()
```

### PASS · player · skip trace
```
⏮ at once · asked 0 ms · state 233648 ms · screen 344285 ms · art none · expected - · player next - · came spotify:7z4LDuqnHFy9ownckU6uvf (?)
```

### PASS · spotify · home recent
```
seen 5 places (front spotify:album), app heard 20 songs, history asked 15 min ago, played since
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
web player token: token read, ends in 68727 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 2 albums with a moving cover, 24 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: -
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 58 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 45 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 13 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 72 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 16 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 10 ms (6400 KB/s, 52 times what it needs); past 1 MB: 524288 bytes in 23 ms (22260 KB/s, 183 times what it needs); three quarters in: HTTP 403 after 17 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 62 ms (8258 KB/s, 127 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 29 ms (17655 KB/s, 124 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 20 ms (3200 KB/s, 26 times what it needs); past 1 MB: 524288 bytes in 26 ms (19692 KB/s, 162 times what it needs); three quarters in: 65536 bytes in 18 ms (3555 KB/s, 29 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 15 ms (4266 KB/s, 35 times what it needs); past 1 MB: 524288 bytes in 21 ms (24380 KB/s, 201 times what it needs); three quarters in: 65536 bytes in 19 ms (3368 KB/s, 27 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.mtk.avc.decoder
c2.mtk.vp9.decoder
```

### PASS · youtube music · signed-in player (InnerTubeX)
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
  'Crazy my Beat' / '노래 • Coda' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Reina • 조회수 18만회' row watch, title watch, item id yes, play none, type UGC -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (Bounce Remix)' / 'jason miller • Accel+ • 4:15' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Roundabout (2008 Remaster)' / 'Yes • Fragile • 8:36' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda • JOJO'S BIZARRE ADVENTURE -The' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (From "Jojo`s ' / 'Onari Miu • Anime Love (Nightcore) •' row watch, title watch, item id yes, play none, type ATV -> SONG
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
-965s warm-up: visitor id yes 236 ms, InnerTubeX built 4 ms
-886s video -_3efa5rC00: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 140) after 1274 ms [visitor id 0 ms, InnerTubeX answered 1151 ms, range past 1 MB came 123 ms]
-886s video -_3efa5rC00: player had the address after 1276 ms, ready to play 13 ms later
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
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 67 lines, word sync false, 890 ms, isrc from deezer, tr=- tl=-
lyrics lookup times:
Window: first 0.9 s, all 5.6 s (translation)
37℃: first 1.4 s, all 4.1 s
ただ酔う: first 6.4 s, all 6.4 s
ただ酔う: first 6.0 s, all 6.0 s
synced sources asked: apple_ttml, lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; Apple Music (lrc.red) first; asked again for 0 kept songs, 0 of them its lyrics now
sources for this song (this run):
lyricsplus: CUT
betterlyrics: NONE · 0.5 s
portato: NONE · 0.5 s
unison: NONE · 0.5 s
ytm_lyrics: NONE · 0.0 s
netease: CUT
lrclib: CUT
qq: CUT
kugou: CUT
apple_ttml: USED · line · 0.9 s
web: USED · blog.naver.com/alamainc · 4.7 s
synced sources over the last songs:
apple_ttml: shown 2, answered 2, nothing 1, not waited for 0, skipped 0 (of 3 songs)
lyricsplus: shown 0, answered 1, nothing 1, not waited for 1, skipped 0 (of 3 songs)
betterlyrics: shown 0, answered 1, nothing 2, not waited for 0, skipped 0 (of 3 songs)
portato: shown 0, answered 0, nothing 3, not waited for 0, skipped 0 (of 3 songs)
unison: shown 0, answered 0, nothing 3, not waited for 0, skipped 0 (of 3 songs)
ytm_lyrics: shown 0, answered 0, nothing 3, not waited for 0, skipped 0 (of 3 songs)
netease: shown 0, answered 0, nothing 2, not waited for 1, skipped 0 (of 3 songs)
lrclib: shown 0, answered 1, nothing 1, not waited for 1, skipped 0 (of 3 songs)
qq: shown 0, answered 0, nothing 1, not waited for 2, skipped 0 (of 3 songs)
kugou: shown 0, answered 0, nothing 2, not waited for 1, skipped 0 (of 3 songs)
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
lrc.red 200, 46 lines, word sync true (55 ms)
lyrics-api.binimum.org 200, 1 results (180 ms)
```

### WARN · lyric video reading · recent readings
```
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
12-26 20:19 · auto · luv - hora · app not open to watch · 20 search hits
  note: not read yet: the app was not open to watch the video
  search: 20 results, 1 lyric videos
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 10 picture streams
  download: HTTP 403 at 6 MB
  watch: could not be watched (the app was not in front)
12-26 19:11 · auto · goethe - Dear · app not open to watch · 20 search hits
  note: not read yet: the app was not open to watch the video
  search: 20 results, 2 lyric videos
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 10 picture streams
  download: HTTP 403 at 0 MB
  watch: could not be watched (the app was not in front)
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 3 picture streams
  download: HTTP 403 at 0 MB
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
멜로디에 속아 가사를 잊지마🤫🌠 : YOASOBI - 夜に駆ける(밤을 달리다) [가사/해석/lyrics] (260 s)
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
plateau: 8.0,906.4,770.7,1126.4
strip: 8.0,1156.4,770.7,1228.4
sheet: -973.3,-939.1,1752.0,1786.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/t1_cover.jpg
mirror seams: top: across 0.3, around 0.1, mirror texture 34.0; bottom: across 2.3, around 2.1, mirror texture 41.3; left: at the window's border; right: at the window's border
```

### PASS · transitions · 1. portrait: player · lyrics
```
window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,778.7,1244.4
cover: 28.0,46.2,92.0,110.2
plateau: 8.0,958.4,770.7,1178.4
strip: 8.0,1208.4,770.7,1280.4 content=0.0
sheet: -52.0,-33.8,172.0,190.2
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. landscape: split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,34.2,1244.4,447.7
plateau: 839.0,457.7,1236.4,660.7
strip: 839.0,690.7,1236.4,762.7
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-482.6,1761.3,964.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 0.4, around 0.3, mirror texture 33.3; bottom: across 3.2, around 3.1, mirror texture 27.2; left: across 0.4, around 0.9, mirror texture 29.6; right: at the window's border
```

### PASS · transitions · 2. landscape: split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,485.7,823.0,678.7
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
cover: 86.9,34.2,531.3,478.7
plateau: 86.9,562.7,531.3,762.7
sheet: -468.7,-521.3,1086.9,1034.2
Canvas: clip 1080x1920, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 1.1, around 1.0, mirror texture 34.3; bottom: across 5.4, around 3.9, mirror texture 29.7; left: across 0.6, around 0.5, mirror texture 104.9; right: across 7.3, around 8.9, mirror texture 65.6
```

### PASS · transitions · 3. split screen: player · lyrics
```
window 618x779 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,618.2,778.7
cover: 28.0,46.2,92.0,110.2
plateau: 86.9,562.7,531.3,762.7
sheet: -52.0,-33.8,172.0,190.2
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. whole screen: split · cover
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,827.0,778.7
pane: 831.0,0.0,1244.4,778.7
cover: 831.0,34.2,1244.4,447.7
plateau: 839.0,457.7,1236.4,660.7
strip: 839.0,690.7,1236.4,762.7
clip box: 831.0,0.0,1244.4,778.7 (melt 0.0, plateau -405.5 from its edge)
sheet: 314.1,-482.6,1761.3,964.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 0.3, around 0.3, mirror texture 33.5; bottom: across 3.3, around 3.2, mirror texture 26.6; left: across 0.4, around 0.9, mirror texture 29.6; right: at the window's border
```

### PASS · transitions · 4. whole screen: split · lyrics
```
window 1244x779 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,413.5,778.7
pane: 417.5,0.0,1244.4,778.7
cover: 417.5,34.2,831.0,447.7
plateau: 425.5,485.7,823.0,678.7
strip: 425.5,690.7,823.0,762.7
clip box: 417.5,0.0,831.0,778.7 (melt 20.7, plateau -405.5 from its edge)
sheet: -99.4,-482.6,1347.8,964.6
picture: shots/t4_lyrics.jpg
```
