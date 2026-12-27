# Siren Next self test 3.21.0 · SM-G986N
2026-12-27 09:50:40 GMT+09:00, 98 s

**0 fail · 6 warn · 49 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 3.21.0 · SM-G986N · Android 13 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-26 20:30:03 killed by signal |  |
| INFO | device | speed | slow frames 41.0% of 87589, frame ms p50 16.0 / p95 34.0 / p99 41.0 (120 Hz) · start: first frame 0.53 s, home row 1.05 s, fresh row 2.00 s |  |
| WARN | device | lyrics page frames | lyrics page: 184 frames, mean 19.9 ms (ui 2.0, render 6.8, gpu 6.9), late 22.8 % |  |
| INFO | player | layout now | window 384x853 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 1 photo crops of 1 photos (0.7 MB), 0 songs, 1 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 1 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 215 ms, film 6689 ms, 1531 KB, 1080x970, OMX.qcom.video.encoder.avc | 10818 |
| PASS | player | song share film: the playing song with its clip | 1080x1920 -> 1080x1920, 13930 ms long, picture 152 ms, film 2159 ms, 5986 KB, OMX.qcom.video.encoder.avc | 2312 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 162 frames · ok the player grew over 42 frames |  |
| PASS | player | round · player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | Spotify Connect (Speaker), up next 19 |  |
| INFO | playback | unified mode | spotify, queue: off, same songs kept: 2 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | off |  |
| INFO | playback | Siren on the watch | inside: build 213, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 1156 ms, stalls 1, other Siren players: Speaker/506b (playing), Computer/5be5, Computer/7c54 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 41 today (6 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 77 |
| PASS | spotify | player state (/me/player) | answered | 280 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 285 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 224 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1104 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 23, played again 0, put forward 22 | 761 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 387 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 394 ms, open in 865 ms, 29 s long | 1259 |
| WARN | spotify | canvas | answered, no clip | 79 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=2.6 meanErr=140ms snaps=199 |  |
| PASS | spotify | home recent | seen 6 places (front spotify:album), app heard 16 songs, history asked 15 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 35 ms, songs 20 ms, page 101 ms, web motion 40 ms, photo 89 ms) | 437 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (50 results); web: no album id; kept 1 | 163 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 1 | 144 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 805 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 543 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 24 ms (21333 KB/s, 175 times what it needs) | 727 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 8192x4320 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed out: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 512 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | search answer: rows as they came | signed out: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 6, videos 0, artists 3, albums 4, playlists 4; plain: 1 card, shelves [], | 1026 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | no song started since the app started |  |
| PASS | lyrics | now playing: what was found | Web · Apple Music (lrc.red): 72 lines synced, 64 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 31 candidates | 1320 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 424 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 73 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 718 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1601 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 545 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 51 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2989 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 499 |
| PASS | transitions | 1. landscape | 853x384dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 384x853dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. split screen | 384x411dp, kept |  |
| PASS | transitions | 3. split screen: player · cover | window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 3. split screen: player · lyrics | window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 384x853dp, kept |  |
| PASS | transitions | 4. whole screen: player · cover | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 4. whole screen: player · lyrics | window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 3.21.0 (code 213, fast)
core (Rust): 0.7.0
saved files: none broken
settings files: siren 71 KB, AwOriginVisitLoggerPrefs 1 KB, car 1 KB, now_playing_widget 0 KB
same songs written down: 2 pairs
on-device sound (core): 44100 Hz, 119 ms ahead, 174 ms to the ear, 0 underruns
device: samsung SM-G986N (y2q), Android 13 / API 33, One UI 5.1
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 384x853dp, density 2.8125, refresh 120 Hz, screen corners 24.2dp
battery saver: false
network: Wi-Fi
playing: TiDE - Window (SPOTIFY, 273 s, playing)
```

### INFO · device · home screen widgets
```
density 2.8125, screen 384x827dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
12-26 20:30:03 · killed by signal · importance 400 · 340 MB · went to sleep (test app, not used)
12-26 20:30:03 · other (system) · importance 300 · 377 MB · isolated not needed
12-26 13:26:56 · killed by signal · importance 400 · 254 MB · went to sleep (test app, not used)
12-26 13:26:56 · other (system) · importance 300 · 260 MB · isolated not needed
12-26 13:06:21 · killed by signal · importance 325 · 269 MB · went to sleep (test app, not used)
```

### INFO · device · speed
```
slow frames 41.0% of 87589, frame ms p50 16.0 / p95 34.0 / p99 41.0 (120 Hz)
phone: thermal none, light after 684 s; battery 27.9 → 35.1 °C; power saving off; app started 919 s ago
behind the pages: colour, 100 %
recorded over 919 s, 0 not measured
slow frames, avg ms: delay=3.2 anim=0.6 draw=0.8 issue=8.2 swap=0.7 gpu=7.8 total=25.7
movements (missed: refreshes without a frame; late: past the deadline):
  player drawn ahead x1: 3 frames, missed 3 (50.0 %), 3 in a row | avg wait 11.2, main 2.8 (input 0.2, anim 0.8, layout 0.1, draw 1.8), render 18.2, gpu 12.7, worst 61.5 ms, over 50 ms 3 (issue 1, swap/gpu 1, delay 1) | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 1 frames, late 1, over 2 refreshes 1, longest 41.1ms/16.6 delay=10.7 anim=0.9 draw=0.6 issue=11.3 swap=0.6 gpu=8.9
    3 in a row 7 to 40 ms from its start, ended by 56.1ms/16.6 delay=31.5 input=0.5 anim=0.9 draw=0.7 issue=2.2 swap=10.3 gpu=12.7, after 57.3ms/8.3 delay=1.6 draw=0.7 issue=43.5 gpu=10.7
  player open x1: 45 frames, missed 16 (26.2 %), 7 in a row | avg wait 4.9, main 4.0 (input 0.0, anim 1.4, layout 0.2, draw 2.4), render 5.5, gpu 9.9, worst 107.6 ms, over 50 ms 4 (delay 2, issue 1, draw 1) | tap to start median 32, worst 32 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 14 a frame, player composed 2 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 59 frames, late 2, over 2 refreshes 3, longest 27.9ms/16.6 delay=11.0 anim=4.9 draw=1.1 issue=3.2 swap=0.7 gpu=7.5
    7 in a row at 9 to 55 % of its way, ended by 107.6ms/16.6 delay=59.4 anim=2.0 draw=1.5 issue=14.4 swap=0.5 gpu=6.5 [stage 0.5] [stage.mirror 0.1] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0], after 107.2ms/16.6 delay=10.7 anim=6.1 layout=1.2 draw=54.9 issue=29.2 swap=0.7 gpu=4.7 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [stage 0.1] [stage.mirror 0.0]
  player held ready x9: 13 frames, missed 0 (0.0 %), 0 in a row | avg wait 0.9, main 0.9 (input 0.0, anim 0.5, layout 0.0, draw 0.3), render 2.6, gpu 7.0, worst 18.1 ms, over 50 ms 0 | values worked out 0 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 282 frames, late 53, over 2 refreshes 49, longest 47.9ms/8.3 delay=26.8 anim=5.7 draw=1.1 issue=1.8 swap=0.9 gpu=12.2
  lyrics open x1: 23 frames, missed 24 (51.1 %), 7 in a row | avg wait 11.2, main 5.5 (input 0.0, anim 2.4, layout 0.3, draw 2.8), render 12.8, gpu 7.8, worst 118.2 ms, over 50 ms 8 (issue 4, delay 4) | tap to start median 1, worst 1 ms, at the limit 0, first shown at median 2, worst 2 %, pages made 0, again 0 | values worked out 84 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 60 frames, late 0, over 2 refreshes 1, longest 17.1ms/16.6 delay=2.9 anim=0.8 draw=0.9 issue=4.4 swap=0.6 gpu=5.6
    7 in a row at 66 to 92 % of its way, ended by 118.2ms/16.6 delay=64.2 anim=3.1 draw=3.7 issue=27.3 gpu=9.7 [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0] [canvas.ambient 0.0] [lyrics.page 0.0] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [Lyrics.measure 0.1], after 109.7ms/16.6 delay=12.1 anim=3.5 layout=5.6 draw=3.5 issue=17.0 gpu=12.7 [Lyrics.measure 0.2] [stage 0.7] [stage.mirror 0.1] [lyrics.page 2.0] [Lyrics.drawRow 0.5] [Lyrics.drawVertices 0.3] [Lyrics.layerCache 0.0] [plateau.face 0.0] [canvas.ambient 0.0] [page.wash 0.0]
  lyrics close x1: 34 frames, missed 11 (24.4 %), 4 in a row | avg wait 4.7, main 5.6 (input 0.0, anim 2.8, layout 0.2, draw 2.5), render 9.3, gpu 7.6, worst 62.7 ms, over 50 ms 3 (issue 2, delay 1) | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 2, worst 2 %, pages made 0, again 0 | values worked out 88 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 61 frames, late 61, over 2 refreshes 61, longest 22.0ms/16.6 anim=0.5 draw=0.7 issue=6.9 swap=0.9 gpu=9.2 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0]
    4 in a row at 40 to 71 % of its way, ended by 52.6ms/16.6 delay=14.5 anim=12.9 layout=5.2 draw=2.5 sync=0.7 issue=6.8 gpu=9.6 [stage 1.0] [stage.mirror 0.2] [plateau.face 0.0] [canvas.ambient 0.1] [Lyrics.measure 0.1], after 58.2ms/16.6 delay=10.6 anim=12.2 draw=3.3 issue=17.2 swap=1.2 gpu=10.2 [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.1] [canvas.ambient 0.1] [Lyrics.measure 0.2] [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0] [lyrics.page 0.0]
  player by finger x1: 16 frames, missed 1 (5.9 %), 1 in a row | avg wait 1.4, main 3.9 (input 0.2, anim 1.7, layout 0.7, draw 1.4), render 2.7, gpu 7.2, worst 30.0 ms, over 50 ms 0 | values worked out 3 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames
    1 in a row 15 to 32 ms from its start, ended by 21.0ms/16.6 delay=1.2 input=0.8 anim=4.1 draw=1.6 issue=3.1 swap=2.0 gpu=9.5 [stage 0.1] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0], after 30.0ms/8.3 delay=1.2 input=0.6 anim=1.6 layout=10.0 draw=2.1 issue=2.7 swap=2.6 gpu=11.5 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [stage 0.1]
  player close x1: 55 frames, missed 6 (9.8 %), 5 in a row | avg wait 1.7, main 3.7 (input 0.0, anim 2.2, layout 0.1, draw 1.4), render 3.4, gpu 4.2, worst 81.5 ms, over 50 ms 2 (anim 1, delay 1) | values worked out 13 a frame, player composed 2 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 39 frames, late 18, over 2 refreshes 19, longest 31.7ms/16.6 delay=9.8 issue=4.6 swap=3.5 gpu=11.4 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0]
    5 in a row at 100 to 100 % of its way, ended by 81.5ms/16.6 delay=49.3 anim=7.0 draw=1.3 issue=16.4 swap=0.6 gpu=7.1 [stage 0.7] [stage.mirror 0.2] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0], after 62.4ms/16.6 delay=0.6 anim=49.5 draw=1.8 issue=5.2 swap=0.8 gpu=4.8 [stage 0.1] [stage.mirror 0.0] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0]
    before it: stood 727676 ms, by finger, pages under it made
    after it: 14 page effects started, the last 574 ms after it
over 50 ms in no movement:
  385.8ms/16.6 delay=285.3 anim=36.0 layout=6.3 draw=4.5 issue=41.0 swap=2.3 gpu=12.5 [page.rows 15.3] [root.compose 6.8] [plateau.face 0.0], 458 ms after the window came
  384.9ms/16.6 delay=349.7 anim=10.4 draw=1.6 issue=5.7 swap=0.8 gpu=17.1 [page.wash 0.0] [plateau.face 0.0], 349 ms after page.wash
  317.7ms/16.6 delay=173.1 anim=24.9 draw=31.2 sync=0.8 issue=76.9 swap=1.1 gpu=10.6 [page.rows 50.3] [root.compose 2.9] [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0], 96457 ms after page.wash
  284.5ms/8.3 delay=217.2 anim=2.8 layout=0.6 draw=6.7 sync=0.7 issue=20.9 swap=0.6 gpu=35.5 [plateau.face 0.0] [stage 0.4] [stage.mirror 0.0] [page.rows 98.3] [root.compose 14.7], 281577 ms after page.wash
  268.4ms/16.6 delay=83.7 anim=8.3 draw=26.8 sync=0.7 issue=139.3 swap=0.8 gpu=9.2 [stage 4.1] [stage.mirror 0.0] [page.rows 29.6], 723 ms after the window came
  209.7ms/16.6 delay=44.7 anim=8.2 draw=4.6 issue=33.4 swap=1.7 gpu=7.3 [plateau.face 0.0] [page.wash 0.0] [root.compose 0.1] [stage 4.5] [stage.mirror 0.1] [page.rows 12.5], 773 ms after the window came
  187.5ms/16.6 delay=15.2 anim=16.2 layout=98.9 draw=7.7 sync=1.1 issue=40.0 swap=1.0 gpu=8.2 [page.rows 50.1] [root.compose 2.1], 96283 ms after page.wash
  179.3ms/16.6 delay=124.7 anim=5.8 draw=1.1 sync=0.6 issue=15.9 swap=0.6 gpu=8.2 [root.compose 0.2] [page.wash 0.0] [plateau.face 0.0], 0 ms after page.wash
  166.5ms/16.6 delay=84.6 anim=46.3 draw=4.2 issue=14.5 swap=0.6 gpu=16.1 [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0], 3012 ms after page.wash
  165.5ms/16.6 delay=90.4 anim=52.6 draw=2.7 issue=7.3 swap=6.3 gpu=11.6 [plateau.face 0.0] [stage 3.4] [stage.mirror 0.0], 14 ms after "player standing, face off" came
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 19 times, 7.9 s)
work put off while something moved: 5 times, 1038 ms at most
player standing, face off: 83698 frames, mean 18.8 ms (ui 1.3, render 6.5, gpu 7.0), late 39.3 %
lyrics page: 184 frames, mean 19.9 ms (ui 2.0, render 6.8, gpu 6.9), late 22.8 %
lyrics drawing: captions drawn 187 (reading the clock 175), line layers now 17, lines rasterized 385 (410.2 MB)
lyrics rasters: 0.42 lines / s, evicted before drawn 0; poured backgrounds blurred 10, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  286 ms 174 ms after the window came, 64 stacks
    44x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    3x other: BinderProxy.transactNative < BinderProxy.transact < IWindowSession$Stub$Proxy.relayout (in BinderProxy.transactNative)
    2x compose: PlayerScreenKt.PlayerScreen < PlayerScreenKt.$r8$lambda$QiEP95UahwlLDguT7Fb5feweJu4 < PlayerScreenKt$$ExternalSyntheticLambda367.invoke (in PlayerScreenKt.PlayerScreen)
    2x compose: UniffiLib.uniffi_siren_ffi_fn_method_spotifypages_get < SpotifyPages.get-ARK9YDc < SpotifyBrowse.get$lambda$0$0 (in Class.getDeclaredConstructorsInternal)
  174 ms 0 ms after the window came, 47 stacks
    29x other: SpotifyWebDevice$KeepAliveWebView.<init> < SpotifyWebDevice.make < SpotifyWebDevice.start (in BinderProxy.transactNative)
    4x other: SpotifyWebDevice.make < SpotifyWebDevice.start < MainActivity.startDevice (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
    2x other: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    2x other: Nearby.watchWifi < Nearby.look < Link$Shell.look (in BinderProxy.transactNative)
  129 ms 776 ms after the window came, 33 stacks
    32x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.next < Looper.loopOnce (in MessageQueue.nativePollOnce)
  33 ms 0 ms after page.wash, 7 stacks
    6x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: SnapshotKt.readable < SnapshotMutableFloatStateImpl.getFloatValue < MotionDurationScaleImpl.get_scaleFactor (in SnapshotKt.readable)
  39 ms in player drawn ahead, 9 to 48 ms from its start, 9 stacks
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x compose: PlateauKt.Plateau_TWEBen0$lambda$32$RowsPart < PlateauKt.Plateau_TWEBen0$lambda$32$94 < PlateauKt.$r8$lambda$9syFGQ6tOxsYI0lmk4JIWos33f4 (in PlateauKt.Plateau_TWEBen0$lambda$32$RowsPart)
  60 ms in player open, at 14 to 56 % of its way, 14 stacks
    8x draw: PlayerScreenKt.PlayerScreen$lambda$119$PanePart$126$4$StagePart$91$6$0 < PlayerScreenKt.$r8$lambda$MjHKgFxAuTUM_5uuYnIaYmiFdBk < PlayerScreenKt$$ExternalSyntheticLambda117.invoke (in HardwareRenderer.nCreateTextureLayer)
    4x draw: MediaClipPlayer.open < MediaClipPlayer.start < ClipShow.openIfReady (in MediaPlayer._setDataSource)
    1x draw: CanvasLayerKt.SoftBand$lambda$2$0 < CanvasLayerKt.$r8$lambda$yF6_y7hDM6YvqXUf8-XqSbl7kAY < CanvasLayerKt$$ExternalSyntheticLambda9.invoke (in LinearGradient.nativeCreate)
    1x compose: LyricsTimeline.slot < LyricsViewKt.LyricsPreview$lambda$0$3$0 < LyricsViewKt.$r8$lambda$Y8zQQNEQIhGGyiYwlyQbCASv_CE (in ArrayList.get)
  68 ms in lyrics open, at 71 to 93 % of its way, 17 stacks
    16x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x compose: AbstractMap.equals < Intrinsics.areEqual < GapComposer.changed (in AbstractMap.equals)
  37 ms 40 ms after player held ready, 7 stacks
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: BinderProxy.transactNative < BinderProxy.transact < INotificationManager$Stub$Proxy.getNotificationChannel (in BinderProxy.transactNative)
    1x other: BinderProxy.transactNative < BinderProxy.transact < IActivityManager$Stub$Proxy.setServiceForeground (in BinderProxy.transactNative)
    1x other: FfiConverterString.toUtf8 < FfiConverterString.write < FfiConverterTypeCoverImage.write (in NativeConverter.encode)
  34 ms 41 ms after player held ready, 6 stacks
    2x input: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x input: MyMotionRecord.bind < MyMotionStore.songBind < MyMotionStore.bindOf (in LinkedHashMap.get)
    1x input: FfiConverterString.lift < Siren_ffiKt.appleNorm < ArtistArt.norm (in StringFactory.newStringFromUtf8Bytes)
    1x input: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.ffi_siren_ffi_rustbuffer_alloc (in Thread.currentCarrierThread)
  33 ms 35 ms after player held ready, 6 stacks
    1x input: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x input: PlayerStore$Watcher.changed < uniffiCallbackInterfaceStateWatcher$changed.$r8$lambda$7OUpMeOYblkHp9XIBrvbgpD_e7g < uniffiCallbackInterfaceStateWatcher$changed$$ExternalSyntheticLambda0.invoke (in CoroutineDispatcher.get)
    1x input: FfiConverterString.toUtf8 < FfiConverterString.lower < Siren_ffiKt.artistTitle (in Cleaner.add)
    1x input: UniffiLib.uniffi_siren_ffi_fn_method_motionfile_size < MotionFile.size < MotionStore.clipOf (in Class.getDeclaredConstructorsInternal)
  56 ms in player close, at 100 to 100 % of its way, 13 stacks
    13x apply: MediaClipPlayer.drop < MediaClipPlayer.release < ClipShow.drop (in MediaPlayer._reset)
  50 ms 755 ms after player close, 11 stacks
    3x layout: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda43.invoke (in Paint.nGetRunAdvance)
    2x compose: SecureVault.decrypt < SecureVault.get < Link.secret (in BinderProxy.transactNative)
    1x compose: IconsKt.Icon-sW7UJKQ < PartsKt.GroupRow < SettingsPagesKt.$r8$lambda$5vEl1swbkpNayQqXowarqVLtq8k (in System.arraycopy)
    1x compose: IconsKt.Icon-sW7UJKQ < PartsKt.GroupRow < SettingsPagesKt.$r8$lambda$QHJHiaApWOYiD9YGfTICqCQeYT0 (in ArrayList.get)
  35 ms 3218 ms after player close, 7 stacks
    7x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
sections (avg ms, max ms, ms in slow frames):
  Lyrics.drawRow: 0.1, 5.5, 1688.6
  Lyrics.drawVertices: 0.0, 4.5, 649.6
  page.rows: 12.9, 87.9, 360.9
  Lyrics.measure: 0.8, 9.6, 168.8
  stage: 0.2, 4.1, 49.1
  root.compose: 0.4, 7.4, 39.8
  stage.mirror: 0.0, 0.3, 5.0
  page.compose: 0.2, 1.5, 4.3
  canvas.ambient: 0.0, 0.1, 2.9
  lyrics.page: 0.1, 2.0, 2.3
main-thread log off (Settings > Debug)

this start: first frame 0.53 s, home row 1.05 s, fresh row 2.00 s
last starts:
  12-26 06:08 first frame -, home row 2.92 s, fresh row 4.26 s
  12-26 13:01 first frame -, home row 1.94 s, fresh row 2.38 s
  12-26 13:23 first frame -, home row 2.04 s, fresh row 2.04 s
  12-26 20:00 first frame 0.61 s, home row 1.07 s, fresh row 2.01 s
  12-27 09:35 first frame 0.53 s, home row 1.05 s, fresh row 2.00 s
```

### WARN · device · lyrics page frames
```
player standing, face off: 83698 frames, mean 18.8 ms (ui 1.3, render 6.5, gpu 7.0), late 39.3 %
lyrics page: 184 frames, mean 19.9 ms (ui 2.0, render 6.8, gpu 6.9), late 22.8 %
lyrics drawing: captions drawn 187 (reading the clock 175), line layers now 17, lines rasterized 385 (410.2 MB)
lyrics rasters: 0.42 lines / s, evicted before drawn 0; poured backgrounds blurred 10, 0 of them while drawing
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
further ahead: 15 of 15 songs' mirrors on the phone, 2 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 242 ms, film 2150 ms, 840 KB, 1080x1800, OMX.qcom.video.encoder.avc
page: 278 frames, parts 130 ms, film 1392 ms, 795 KB, 1080x940, OMX.qcom.video.encoder.avc
with sound, glass: 278 frames, parts 215 ms, film 6689 ms, 1531 KB, 1080x970, OMX.qcom.video.encoder.avc
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 162 frames
ok the player grew over 42 frames
info largest move of the pane in one frame 878dp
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
mirror seams: top: across 0.3, around 0.3, mirror texture 33.2; bottom: across 3.1, around 3.8, mirror texture 32.9; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,567.3,376.0,787.3
strip: 8.0,817.3,376.0,889.3 content=0.0
sheet: -52.0,-42.0,172.0,182.0
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,579.3,376.0,799.3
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
playing: true, position 118 s of 273 s
shuffle false, repeat OFF
output: Spotify Connect (Speaker)
from: ALBUM, up next 19 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -941s test app awake: opened | -941s answer Speaker/506b playing=true | -695s answer no session | -692s transfer to this phone play=false | -692s transfer answer ok | -687s answer Speaker/506b playing=true | -508s answer this phone playing=true | -505s answer Computer/7c54 playing=true | -496s answer Speaker/506b playing=true
media keys and session (last 10): -941s connected io.github.ihaival.siren.next | -941s connected io.github.ihaival.siren.next
output switching: not on this Android; plays to speaker
output picks (last 10): none
signal path:
  song: away, format not known
  played by: none
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 8 of 15, -18.0 dB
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
  TABLET app 3.21.0
  FOLDABLE app 3.21.0 (playing)
  PC app 0.16.0 (playing)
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
  io.github.ihaival.siren.next: empty list (not on the list)
car connected: false, Android Auto says: nothing
lists read (last 12): none
lyric line in the car: off
pictures handed over: 0, refused or not read: 0
in-app Spotify player without a window: allowed, last: never made
```

### WARN · playback · in-app player
```
page heartbeat: last 479s ago (only while a song plays), worst stand-still 1156ms, stalls over 1000ms: 1
heartbeats: -931s max gap 1156ms [web: google search, open.spotify] | -921s max gap 347ms [web: google search, open.spotify] | -681s max gap 251ms [web: open.spotify] | -671s max gap 251ms [web: open.spotify] | -660s max gap 251ms [web: open.spotify] | -499s max gap 251ms [web: open.spotify] | -489s max gap 251ms [web: open.spotify] | -479s max gap 251ms [web: open.spotify]
▶ to playing (last 20): -691s 575 ms (page awake, nothing played on it yet) | -690s 43 ms (page awake, paused 0 s) | -690s 46 ms (page awake, paused 0 s) | -509s 202 ms (page awake, paused 178 s)
page at rest (last 20): never
states (last 40): -692s paused 0.0s 5Zex [web: open.spotify] | -691s paused 0.0s 5Zex [web: open.spotify] | -691s paused 0.0s 5Zex [web: open.spotify] | -691s paused 0.0s 5Zex [web: open.spotify] | -691s paused 0.0s 5Zex [web: open.spotify] | -691s paused 0.0s 5Zex [web: open.spotify] | -691s playing 0.0s 5Zex [web: open.spotify] | -691s paused 0.0s 5Zex [web: open.spotify] | -691s paused 0.0s 5Zex [web: open.spotify] | -690s playing 0.1s 5Zex [web: open.spotify] | -690s playing 0.1s 5Zex [web: open.spotify] | -690s paused 0.1s 5Zex [web: open.spotify] | -690s paused 0.1s 5Zex [web: open.spotify] | -690s playing 0.3s 5Zex [web: open.spotify] | -690s playing 0.3s 5Zex [web: open.spotify] | -689s playing 1.2s 5Zex [web: open.spotify] | -689s playing 1.2s 5Zex [web: open.spotify] | -688s paused 2.2s 5Zex [web: open.spotify] | -688s paused 2.2s 5Zex [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -509s playing 36.5s 7z4L [web: open.spotify] | -507s playing 37.6s 7z4L [web: open.spotify] | -507s playing 37.6s 7z4L [web: open.spotify] | -506s paused 39.4s 7z4L [web: open.spotify] | -506s paused 39.4s 7z4L [web: open.spotify]
commands (last 40): -940s connect() by Handler.handleCallback:942 [web: open.spotify] | -939s activateElement() by Handler.handleCallback:942 [web: google search, open.spotify] | -691s resume() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -691s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -690s resume() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -690s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -690s resume() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -688s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -688s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify] | -509s sirenRestoreVol() by SpotifyPlayback.pageSwitch-aPcrCvc:308 [web: open.spotify] | -506s pause() by SpotifyPlayback.pageToggle:304 [web: open.spotify]
Spotify answers (last 20): -695s no session playing=null -> no session: paused | -692s no session playing=null -> no session: paused | -687s Speaker/506b playing=true 2.6s -> merged | -667s Speaker/506b playing=true 22.1s -> merged | -577s Speaker/506b playing=true 78.3s -> merged | -508s this phone playing=true 37.5s -> merged | -505s Computer/7c54 playing=true 39.3s -> merged | -504s Computer/7c54 playing=true 38.9s -> merged | -496s Speaker/506b playing=true 46.7s -> merged | -487s Speaker/506b playing=true 55.4s -> merged | -397s Speaker/506b playing=true 145.5s -> merged | -321s Speaker/506b playing=true 26.7s -> merged | -317s Speaker/506b playing=true 30.7s -> merged | -263s Speaker/506b playing=true 84.5s -> merged | -173s Speaker/506b playing=true 174.5s -> merged | -126s Speaker/506b playing=true 1.1s -> merged | -126s Speaker/506b playing=true 1.3s -> merged | -124s Speaker/506b playing=true 3.0s -> merged | -32s Speaker/506b playing=true 95.1s -> merged | -8s Speaker/506b playing=true 118.8s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 0
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/506b (playing), Computer/5be5, Computer/7c54
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 11 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 41 requests, 6 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  24  GET /me/player
  6  GET /me/player/queue
  3  GET /me/player/devices
  2  GET /me/top/artists
  1  GET /me/player/recently-played
  1  GET /me/albums
  1  GET /me/following
  1  GET /me/top/tracks
  1  PUT /me/player
  1  PUT /me/player/play
this run by kind:
  24  GET /me/player
  6  GET /me/player/queue
  3  GET /me/player/devices
  2  GET /me/top/artists
  1  GET /me/albums
  1  GET /me/following
  1  GET /me/player/recently-played
  1  GET /me/top/tracks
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
sections: HomeShortsSectionData: Album×7, Playlist artistsets×1, Playlist topic-mix×1, Playlist format-shows-shuffle×1; HomeGenericSectionData: Playlist inspiredby-mix×1, Album×8, Playlist release-radar×1; HomeGenericSectionData: Album×9; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Album×10; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1, Playlist release-radar×1; HomeGenericSectionData: Playlist topic-mix×7, Playlist artist-mix-reader×2; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist format-shows-shuffle×1, Album×3, Playlist editorial×2, Artist×2; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI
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
record: 39 with a clip, 43 none
last question: ok none ()
last skipped: none
clip player: opens 4, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 3 banded / 39 judged
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  59hVbgr8rfYkDbHfr8RcGI: top 43 / bottom 67 of 359 rows, 30 frames, edge wobble 0, asym 6.7% [asked 202x360, got 202x359, read 30/30]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  3fczfDo9KlJZ9f7QqzitoH: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  6XWnrtY8Y8UtHVrl1MoCWg: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0V8jyTvxnzeM4eL6uYaRmh: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  1797TbHHrKxxVyk2u5td2F: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  1oFqKeepmT5S8BCGqJl7Ar: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  4Qa2LME2vWWPXMLnFCGgxU: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  Relapse / Jeremy Quartus: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5US7QZzPMx25DnA2SW0jAW: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  59h6J25QnnT8xshPTFLkpe: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  Window / TiDE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7JcKgDATJsEXbX8m0BZgb4: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  4fZg2tFkmln0lraBWvpCzV: none (17 frames) [asked 202x360, got 202x359, read 17/17]
  0Aq4HZ8wFxt8wcHmS79VVE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2aQpmTVc26tkNVChUYzZcS: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  3Ltu1EsS0IiHNJcJYwfTkL: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  0xBlufYjHrtf8xk0QifNn1: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  73PjaJWkRvlTqGekbZ3rjZ: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2wXfd4Vz6pzJrrPvGhpYz0: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5cvN2iAlXgvnoILev43kxQ: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  5KXp9E22MHunsS4W4PNBUf: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  62lk71BlPo7f1KNEifisix: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  089TislOKbYb8ANVEhnCvN: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3ljgp3F2ag2EdtUkm459tu: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  19lIivP65x5W53WriQSCTd: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  7fw70aWMuI2zr9EukkGmuF: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  39b1lskwYk9W0POCnYQufy: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6GC8uPAFLoe4FKjlHwBFam: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  花束 / Bialystocks: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  3Qb2QAsOn0GQEa3PF1YKRh: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  4ozmMfDdkrtUZhDzka92Xm: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  3E3xe7Lppr4LfNvD1ifLrJ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 12) [asked 202x360, got 202x359, read 18/18]
  0Uqg877m2zxsdLQsfZ5AtQ: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  4GvJskA0Jn4NorP2YWxuaf: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3s22Xm5dRHwAfDpUgyb9OK: none: one side only (top 142 / bottom 0 of 359 rows, 28 frames, wobble 0) [asked 202x360, got 202x359, read 28/28]
  69gjQpIkp1ZA4XlCRAm67T: none (30 frames) [asked 202x360, got 202x359, read 30/30]
canvas place: cover 50 %, main 0 %
stage changes:
  5ZexeTw2ZDhQDgVdITKKdM: plain (first song)
  7z4LDuqnHFy9ownckU6uvf: fade
  5ZexeTw2ZDhQDgVdITKKdM: wipe
  7z4LDuqnHFy9ownckU6uvf: dissolve
  5ZexeTw2ZDhQDgVdITKKdM: fade
last cross-fade: first frame covered 100 %, wiped at 25 / 50 / 75 % = 25 / 50 / 75 %
clip changes:
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as still, first frame still, clip's first picture 279 ms at 24 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  5ZexeTw2ZDhQDgVdITKKdM: slide, came in as still, first frame still, clip's first picture 381 ms at 32 ms
  -: slide, came in as no clip, first frame no clip, clip's first picture -
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as cover, first frame cover, clip's first picture 571 ms at 53 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  5ZexeTw2ZDhQDgVdITKKdM: no slide, came in as still, first frame still, clip's first picture 241 ms at 28 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · spotify · home recent
```
seen 6 places (front spotify:album), app heard 16 songs, history asked 15 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 7172 KB)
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
web player token: token read, ends in 68728 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 1 albums with a moving cover, 16 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 1 albums with notes, 0 without; language ko; last skip: -
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 52 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 42 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 17 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 65 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 24 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 7 ms (9142 KB/s, 75 times what it needs); past 1 MB: 524288 bytes in 24 ms (21333 KB/s, 175 times what it needs); three quarters in: HTTP 403 after 18 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 74 ms (6918 KB/s, 107 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 33 ms (15515 KB/s, 109 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 18 ms (3555 KB/s, 29 times what it needs); past 1 MB: 524288 bytes in 23 ms (22260 KB/s, 183 times what it needs); three quarters in: 65536 bytes in 24 ms (2666 KB/s, 21 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 29 ms (2206 KB/s, 18 times what it needs); past 1 MB: 524288 bytes in 23 ms (22260 KB/s, 183 times what it needs); three quarters in: 65536 bytes in 21 ms (3047 KB/s, 25 times what it needs)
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
last search by the app: top ALBUM, songs 6, videos 0, artists 3, albums 4, playlists 4; plain: 1 card, shelves [], 19 rows (0 without an id); songs filter: 0 card, shelves [], 0 rows (0 without an id); signed out
```

### PASS · youtube music · fallback mode: last stand-ins
```
-10s album pages for 'Window': 4 albums answered, opened none
-10s want 'Window' / 'TiDE' 273s on 'Window': none of 7 rows [ALBUM 'Motel Window Tide' by '' 0s; PODCAST_EPISODE '겨울 재즈 눈 내리는 카페 테라스에서 독서할 때 듣기 좋은 부드러운 콘트' by '에피소드' 0s; PODCAST_EPISODE '밤 재즈 - 수면용 부드러운 재즈 음악 & 잔잔한 피아노 연주곡 깊은 잠' by '에피소드' 0s; PODCAST_EPISODE 'Night Jazz Music By The Fireplace | Smoo' by '에피소드' 0s; PODCAST_EPISODE 'The Columnist Savant - Reflecting on Joh' by '에피소드' 0s; PODCAST_EPISODE 'TTW NCAAF 토요일 | +12개 단위 L7일 | 바마/미스 스테이트' by '에피소드' 0s; PODCAST_EPISODE 'Elsewhere Weekly 001: The Long Tide' by '에피소드' 0s]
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
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 67 lines, word sync false, 758 ms, isrc from deezer, tr=- tl=-
lyrics lookup times:
37℃: first 1.1 s, all 26.9 s
Window: first 0.8 s, all 36.4 s (translation)
ただ酔う: first 25.3 s, all 25.3 s
ただ酔う: first 7.0 s, all 7.0 s
synced sources asked: apple_ttml, lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; Apple Music (lrc.red) first; asked again for 0 kept songs, 0 of them its lyrics now
sources for this song (this run):
betterlyrics: NONE · 0.6 s
portato: CUT
unison: CUT
ytm_lyrics: NONE · 0.0 s
netease: CUT
lrclib: CUT
qq: CUT
kugou: CUT
apple_ttml: USED · line · 0.8 s
lyricsplus: OTHER · line · 0.6 s
web: USED · blog.naver.com/alamainc · 35.7 s
synced sources over the last songs:
apple_ttml: shown 2, answered 2, nothing 1, not waited for 0, skipped 0 (of 3 songs)
lyricsplus: shown 0, answered 2, nothing 1, not waited for 0, skipped 0 (of 3 songs)
betterlyrics: shown 0, answered 1, nothing 2, not waited for 0, skipped 0 (of 3 songs)
portato: shown 0, answered 0, nothing 2, not waited for 1, skipped 0 (of 3 songs)
unison: shown 0, answered 0, nothing 2, not waited for 1, skipped 0 (of 3 songs)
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
lrc.red 200, 46 lines, word sync true (68 ms)
lyrics-api.binimum.org 200, 1 results (356 ms)
```

### INFO · lyric video reading · recent readings
```
12-27 09:35 · auto · luv - 37℃ · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-26 20:26 · auto · Bialystocks - 花束 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-26 20:23 · auto · goethe - moon · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-26 20:12 · auto · スピラ・スピカ - 燦々デイズ - From THE FIRST TAKE · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-26 20:07 · auto · goethe - Dear · waits for charging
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
window 853x384 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=24.177778, bottom=0.0, gesture=0.0, left=25.955555, right=0.0)
pane: 0.0,0.0,853.3,384.0
cover: 0.0,0.0,384.0,384.0
plateau: 435.2,106.0,821.3,302.0
strip: 435.2,314.0,821.3,368.0
clip box: 0.0,0.0,384.0,384.0 (melt 19.2, plateau 51.2 from its edge)
sheet: -480.0,-480.0,864.0,864.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 3.3, around 1.1, mirror texture 30.7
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

### PASS · transitions · 2. portrait: player · cover
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 0.0,26.0,384.0,410.0
plateau: 8.0,515.3,376.0,735.3
strip: 8.0,765.3,376.0,837.3
sheet: -480.0,-454.0,864.0,890.0
Canvas: clip 1080x1920, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 0.3, around 0.3, mirror texture 33.5; bottom: across 3.0, around 3.6, mirror texture 33.6; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,567.3,376.0,787.3
strip: 8.0,817.3,376.0,889.3 content=0.0
sheet: -52.0,-42.0,172.0,182.0
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. split screen: player · cover
```
window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,411.7
cover: 96.0,0.0,288.0,192.0
plateau: 8.0,159.7,376.0,389.7
sheet: -144.0,-240.0,528.0,432.0
Canvas: clip 1080x1920, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 8.4, around 12.4, mirror texture 91.8; right: across 4.8, around 6.7, mirror texture 94.0
```

### PASS · transitions · 3. split screen: player · lyrics
```
window 384x412 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,411.7
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,159.7,376.0,389.7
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
mirror seams: top: across 0.3, around 0.3, mirror texture 33.4; bottom: across 3.1, around 3.6, mirror texture 33.6; left: at the window's border; right: at the window's border
```

### PASS · transitions · 4. whole screen: player · lyrics
```
window 384x853 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=25.955555, bottom=0.0, gesture=32.0, left=0.0, right=0.0)
pane: 0.0,0.0,384.0,853.3
cover: 28.0,38.0,92.0,102.0
plateau: 8.0,567.3,376.0,787.3
strip: 8.0,817.3,376.0,889.3 content=0.0
sheet: -52.0,-42.0,172.0,182.0
picture: shots/t4_lyrics.jpg
```
