# Siren Next self test 27.0102.1 · SM-X826N
2027-01-02 17:36:16 GMT+09:00, 175 s

**1 fail · 2 warn · 50 pass · 2 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | playback | buds | 30 events |  |
| INFO | device | phone and app | 27.0102.1 · SM-X826N · Android 17 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-30 00:12:10 closed by the user |  |
| INFO | device | speed | slow frames 0.0% of 130461, frame ms p50 15.5 / p95 26.0 / p99 32.0 (120 Hz) · start: first frame 0.35 s, home row 6.43 s, fresh row 6.43 s |  |
| INFO | device | lyrics page frames | lyrics page: 166 frames, mean 16.3 ms (ui 1.8, render 6.8, gpu 4.5), late 0.0 % |  |
| INFO | player | layout now | window 1244x779 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 1 photo crops of 1 photos (0.7 MB), 0 songs, 1 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - |  |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 91 ms, film 2831 ms, 4236 KB, 1080x970, c2.mtk.avc.encoder | 5463 |
| PASS | player | song share film: the playing song with its clip | 720x1280 -> 1080x1920, 8000 ms long, picture 74 ms, film 1573 ms, 6774 KB, c2.mtk.avc.encoder | 1648 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 174 frames · ok the player grew over 55 frames |  |
| PASS | player | round · player · cover | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| FAIL | player | round · player · queue | the queue did not come up: open |  |
| PASS | player | round · player · song info | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 19 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 24 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 1 |  |
| INFO | playback | Siren on the watch | inside: build 239, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/82db |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 50 today (8 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 1 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 277 |
| PASS | spotify | player state (/me/player) | answered | 154 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 444 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 263 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/59, albums 5/255, artists 5/146, public playlist 50 | 1471 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 22, played again 0, put forward 23 | 621 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 351 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 1309 ms, open in 1064 ms, 29 s long | 2373 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 306 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.7 meanErr=332ms snaps=417 |  |
| PASS | spotify | home recent | seen 13 places (front spotify:album), app heard 20 songs, history asked 11 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 41 ms, songs 17 ms, page 722 ms, web motion 52 ms, photo 74 ms) | 1461 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 6817601939, none: no video address on the album page; web: no video, no notes; kept 5 | 2491 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 2091 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 915 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 616 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 25 ms (20480 KB/s, 168 times what it needs) | 847 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 8192x4320 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button on, network not metered, 0 shown lately |  |
| PASS | youtube music | up-next: songs with their videos | signed in: 50 songs, 45 with a video, 45 with a table of its parts (at most 1 parts) | 913 |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video LEr8Z1tCSmk: itag 251 Opus 136kbps 48kHz, 3594279 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | YouTube Music answers | account taken: home 6 shelves read of 6 sent, 71 cards, 10 chips, 0 moods, a next page; explore 7 shelves read of 13 sent, 155 cards, 0 chips, 47 moods, no next page | 2151 |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 2441 |
| PASS | youtube music | fallback mode: last stand-ins | 1 events |  |
| PASS | youtube music | start times: last songs | 2 events |  |
| PASS | youtube music | ordinary YouTube: official audio of 'BLOODY STREAM' | the sound goes on past 1 MB: InnerTubeX without a token, InnerTubeX with a token; asked to sign in 1 times | 3532 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 733 |
| PASS | youtube music | ordinary YouTube: official audio of 'Ditto' | the sound goes on past 1 MB: InnerTubeX without a token, InnerTubeX with a token; asked to sign in 1 times | 1695 |
| PASS | youtube music | ordinary YouTube: a lyric video | the sound goes on past 1 MB: InnerTubeX without a token, InnerTubeX with a token; asked to sign in 1 times | 1058 |
| PASS | lyrics | now playing: what was found | Tistory · Apple Music (lrc.red): 32 lines synced, 32 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 22 candidates | 3735 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 151 |
| WARN | lyric video reading | recent readings | last: no video last time (kept 14 days) (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 50 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 16 lyric videos | 886 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1472 |
| PASS | lyric video reading | player API: video 6i1tUQIcGEo | 1 of 3 clients gave picture streams | 588 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 82 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2681 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 198 |
| PASS | transitions | 1. portrait | 778x1244dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 1244x778dp, kept |  |
| PASS | transitions | 2. landscape: player · cover | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape: player · lyrics | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 3. split screen | no change in 60 s |  |
| SKIP | transitions | 4. whole screen | skipped |  |

## Details

### INFO · playback · buds
```
buds: -460.3s session paused, remote
buds: -455.7s session playing, remote
buds: -453.8s diagnosis 1 not begun: a Bluetooth output is here
buds: -453.5s diagnosis 1 not begun: a Bluetooth output is here
buds: -452.9s diagnosis 1 not begun: a Bluetooth output is here
buds: -450.7s session paused, here
buds: -450.6s session playing, here
buds: -449.8s session paused, here
buds: -448.8s diagnosis 1 not begun: a Bluetooth output is here
buds: -448.3s diagnosis 1 not begun: a Bluetooth output is here
buds: -447.8s diagnosis 1 not begun: a Bluetooth output is here
buds: -447.2s diagnosis 1 not begun: a Bluetooth output is here
buds: -446.2s session playing, here
buds: -445.6s session paused, here
buds: -391.2s Bluetooth output left: LE headset
buds: -390.8s Bluetooth output left: A2DP
buds: -384.1s clip started, muted, for its first picture
buds: -359.8s session playing, here
buds: -355.1s session paused, here
buds: -355.1s session playing, remote
buds: -351.6s session paused, here
buds: -351.6s session playing, here
buds: -348.9s session paused, here
buds: -348.9s session playing, remote
buds: -345.4s session paused, here
buds: -345.3s session playing, here
buds: -339.2s session paused, here
buds: -339.2s session playing, remote
buds: -333.3s session paused, here
buds: -333.3s session playing, here
```

### INFO · device · phone and app
```
app: Siren Next 27.0102.1 (code 239, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 90 KB, now_playing_widget 1 KB, car 0 KB
same songs written down: 23 pairs
on-device sound (core): 44100 Hz, 498 ms ahead, 111 ms to the ear, 0 underruns
device: samsung SM-X826N (gts10p), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 1244x779dp, density 2.25, refresh 120 Hz, screen corners 12.9dp
battery saver: false
network: Wi-Fi
playing: Billyrrom - Mirror Ball (SPOTIFY, 244 s, playing)
```

### INFO · device · home screen widgets
```
density 2.25, screen 1244x779dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
12-30 00:12:10 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-30 00:12:10 · closed by the user · importance 125 · [FORCE STOP] stop io.github.ihaival.siren.next due to from pid 19447 (com.android.settings)
12-30 00:07:11 · exited itself · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-30 00:07:11 · killed by signal · importance 125 · went to sleep (test app, not used)
12-29 23:28:00 · unknown (0) · importance 300
```

### INFO · device · speed
```
slow frames 0.0% of 130461, frame ms p50 15.5 / p95 26.0 / p99 32.0 (120 Hz)
phone: thermal none; battery 23.2 → 25.6 °C; power saving off; app started 638 s ago
memory: graphics 128 MB, free 3.4 GB → graphics 352 MB, free 3.6 GB; most graphics 352 MB
graphics room: largest built-in display 1752 x 2800, of those on 1752 x 2800, window 2800 x 1752, largest drawn by this process 2800 x 1752; a frame of the largest display's size: not needed
drawn by (hints): debug.hwui.renderer empty, ro.hwui.use_vulkan empty, ro.hardware.vulkan mali, ro.hardware.egl mali; drivers here: libEGL.so, libGLES_mali.so, libGLESv1_CM.so, libGLESv2.so, libGLESv3.so, libvulkan.so
as it stands: window 1244 x 779 dp, tablet_wide; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 26/26/24/28/26 sp; spotify plays on this_phone; lyrics 32 lines, by the line, translated 32, pronunciation 32; clip 720 x 1280
behind the pages: colour, 100 %
recorded over 638 s, 267 not measured
slow frames, avg ms: delay=31.3 anim=7.0 layout=0.9 draw=4.9 sync=0.6 issue=14.5 swap=0.8 gpu=8.7 total=70.7
movements (missed: refreshes without a frame; late: past the deadline):
  player by finger x1: 22 frames, missed 1 (4.3 %), 1 in a row | avg wait 2.6, main 3.1 (input 0.3, anim 1.7, layout 0.1, draw 1.1), render 3.1, gpu 2.9, worst 34.7 ms, over 50 ms 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames
    1 in a row 10 to 27 ms from its start, ended by 16.4ms/194344.2 delay=9.1 anim=0.5 draw=0.7 issue=2.6 gpu=0.9 [stage 0.1] [stage.mirror 0.0], after 21.3ms/194344.2 input=1.1 anim=8.8 layout=0.6 draw=3.4 issue=5.7 gpu=0.7 [stage 0.1] [stage.mirror 0.0]
    gpu ms: p50 3.3, p90 4.7, p99 4.7, longest 4.7
    RenderThread: ran 0 of 2 ms, waited for a core 0, slept 2
    the system says of late frames: app 3, composer 1, other 0 of 11
  player close x1: 54 frames, missed 1 (1.8 %), 1 in a row | avg wait 1.2, main 2.4 (input 0.3, anim 1.2, layout 0.1, draw 0.9), render 2.5, gpu 3.2, worst 34.7 ms, over 50 ms 0 | values worked out 8 a frame, player composed 4 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 109 frames, late 0, over 2 refreshes 2, longest 17.8ms/194910.9 delay=6.1 issue=3.2 gpu=7.5
    1 in a row at 1 to 9 % of its way, ended by 16.4ms/194344.2 delay=9.1 anim=0.5 draw=0.7 issue=2.6 gpu=0.9 [stage 0.1] [stage.mirror 0.0], after 21.3ms/194344.2 input=1.1 anim=8.8 layout=0.6 draw=3.4 issue=5.7 gpu=0.7 [stage 0.1] [stage.mirror 0.0]
    gpu ms: p50 3.3, p90 4.8, p99 9.6, longest 9.6
    RenderThread: ran 68 of 228 ms, waited for a core 13, slept 147
    the system says of late frames: app 3, composer 1, other 0 of 27
  player drawn ahead x5: 26 frames, missed 0 (0.0 %), 0 in a row | avg wait 3.3, main 3.3 (input 0.0, anim 1.4, layout 0.1, draw 1.9), render 7.9, gpu 5.1, worst 38.4 ms, over 50 ms 0 | values worked out 12 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 42 frames, late 0, over 2 refreshes 4, longest 20.9ms/77019.9 anim=0.8 draw=0.7 issue=11.0 gpu=7.4 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0]
    gpu ms: p50 4.5, p90 9.5, p99 10.1, longest 10.1
    RenderThread: ran 75 of 102 ms, waited for a core 2, slept 25
    the system says of late frames: app 2, composer 0, other 0 of 13
  side pane in x7: 634 frames, missed 34 (5.1 %), 2 in a row | avg wait 3.3, main 5.5 (input 0.1, anim 1.6, layout 0.1, draw 3.8), render 7.7, gpu 4.5, worst 43.6 ms, over 50 ms 0 | tap to start median 0, worst 2 ms, at the limit 0, first shown at median 1, worst 4 %, pages made 0, again 130 | values worked out 0 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 391 frames, late 0, over 2 refreshes 167, longest 32.0ms/64903.3 delay=6.1 anim=0.5 draw=0.8 issue=3.3 gpu=14.2 [page.rows 1.2]
    2 in a row at 68 to 77 % of its way, ended by 39.9ms/30436.6 delay=16.8 anim=2.6 draw=6.1 issue=7.0 gpu=3.5 [page.rows 12.1], after 41.4ms/30436.6 delay=7.6 anim=2.1 draw=11.7 issue=15.2 gpu=4.4 [page.rows 12.4]
    gpu ms: p50 4.5, p90 6.8, p99 9.5, longest 12.3
    RenderThread: ran 2112 of 2850 ms, waited for a core 55, slept 682
    the system says of late frames: app 29, composer 28, other 0 of 317
  side pane out x7: 636 frames, missed 41 (6.1 %), 1 in a row | avg wait 4.1, main 5.5 (input 0.0, anim 1.7, layout 0.0, draw 3.7), render 8.3, gpu 3.5, worst 44.1 ms, over 50 ms 0 | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 140 | values worked out 0 a frame, player composed 0 | line pictures 3, blurs 0 | web at work in 0 | 0.5 s after: 154 frames, late 0, over 2 refreshes 40, longest 20.9ms/64436.6 anim=0.7 draw=0.6 issue=8.0 gpu=7.8
    1 in a row at 4 to 14 % of its way, ended by 23.7ms/63928.2 delay=7.3 anim=2.0 draw=5.3 issue=4.8 gpu=3.9 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [page.rows 3.9], after 35.0ms/63936.6 delay=13.7 anim=2.4 draw=6.8 sync=0.6 issue=6.1 gpu=5.4 [page.rows 2.3] [root.compose 0.7]
    gpu ms: p50 3.5, p90 5.0, p99 6.5, longest 7.4
    RenderThread: ran 2321 of 2911 ms, waited for a core 32, slept 558
    the system says of late frames: app 37, composer 33, other 0 of 318
over 50 ms in no movement:
  409.8ms/147669.4 delay=397.0 anim=2.1 draw=0.6 issue=2.7 gpu=7.0, 86950 ms after page.wash
  409.8ms/147677.7 delay=397.0 anim=2.1 draw=0.6 issue=2.7 gpu=7.0, 86950 ms after page.wash
  266.0ms/161.6 delay=157.8 anim=23.3 layout=14.7 draw=40.3 sync=4.4 issue=14.7 gpu=7.1 [plateau.face 0.0] [stage 2.0] [stage.mirror 0.0] [page.rows 17.5] [root.compose 1.2], 186 ms after the window came
  266.0ms/278.3 delay=157.8 anim=23.3 layout=14.7 draw=40.3 sync=4.4 issue=14.7 gpu=7.1 [plateau.face 0.0] [stage 2.0] [stage.mirror 0.0] [page.rows 17.5] [root.compose 1.2], 186 ms after the window came
  237.5ms/128.3 delay=210.2 anim=7.8 draw=2.4 issue=6.1 swap=0.6 gpu=10.7 [page.rows 10.0] [root.compose 0.7] [stage 2.1] [stage.mirror 0.1] [plateau.face 0.0], 403 ms after the window came
  237.5ms/253.3 delay=210.2 anim=7.8 draw=2.4 issue=6.1 swap=0.6 gpu=10.7 [page.rows 10.0] [root.compose 0.7] [stage 2.1] [stage.mirror 0.1] [plateau.face 0.0], 403 ms after the window came
  229.1ms/2378.3 delay=215.0 issue=6.5 gpu=6.6, 2070 ms after page.wash
  229.1ms/2386.6 delay=215.0 issue=6.5 gpu=6.6, 2070 ms after page.wash
  209.3ms/45.0 delay=93.8 anim=30.4 layout=3.1 draw=18.7 sync=3.0 issue=46.0 gpu=14.2 [stage 0.7] [stage.mirror 0.0] [page.rows 0.8] [root.compose 0.9] [page.wash 0.0] [plateau.face 0.0], 0 ms after page.wash
  209.3ms/228.3 delay=93.8 anim=30.4 layout=3.1 draw=18.7 sync=3.0 issue=46.0 gpu=14.2 [stage 0.7] [stage.mirror 0.0] [page.rows 0.8] [root.compose 0.9] [page.wash 0.0] [plateau.face 0.0], 0 ms after page.wash
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 21 times, 9.1 s)
work put off while something moved: 20 times, 1915 ms at most
lyrics page: 166 frames, mean 16.3 ms (ui 1.8, render 6.8, gpu 4.5), late 0.0 %
lyrics drawing: captions drawn 2212 (reading the clock 2143), line layers now 38, lines rasterized 256 (261.7 MB)
lyrics rasters: 0.40 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing; drawn before their page was there: 0 on a neighbour's, 0 on none
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  210 ms 194 ms after the window came, 43 stacks
    27x other: SpotifyOpen.open < OpenReader.start < OpenReader.$r8$lambda$-a4ZZ5GZ4MU4JtF_GKmmO_cJCWI (in WebViewFactory.getProvider)
    2x draw: TileNode.draw (in BaseRecordingCanvas.nDrawText)
    2x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    2x other: SpotifyOpen$Page.load < OpenReader.start < OpenReader.$r8$lambda$-a4ZZ5GZ4MU4JtF_GKmmO_cJCWI (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
  158 ms 35 ms after the window came, 28 stacks
    6x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    4x coroutine: BrowseModelKt.rememberLoaded$saved < BrowseModelKt.access$rememberLoaded$saved < BrowseModelKt$rememberLoaded$2$1.invokeSuspend (in Thread.nativeCreate)
    3x compose: PlayerVolume.level < AppShellKt$Shell$16$1$plateau$1$1.volume < PlayerScreenKt$PlayerScreen$17$slideActions$1$1.volume (in BinderProxy.transactNative)
    2x other: BinderProxy.transactNative < BinderProxy.transact < IActivityClientController$Stub$Proxy.setTaskDescription (in BinderProxy.transactNative)
  100 ms 405 ms after the window came, 21 stacks
    7x other: BinderProxy.transactNative < BinderProxy.transact < INotificationManager$Stub$Proxy.enqueueNotificationWithTag (in BinderProxy.transactNative)
    3x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    2x other: SirenApp.gate < SirenApp.access$gate < SirenApp$onCreate$132$1.emit (in BinderProxy.transactNative)
    2x other: DisplayEventReceiver.nativeGetLatestVsyncEventData < DisplayEventReceiver.getLatestVsyncEventData < Choreographer$FrameData.update (in DisplayEventReceiver.nativeGetLatestVsyncEventData)
  77 ms 11 ms after page.wash, 7 stacks
    2x compose: LibrarySideKt.Names$lambda$3$0$0$4 < LibrarySideKt.$r8$lambda$gTtpo0lcRUGjwqA8SdiBi6Nbp8I < LibrarySideKt$$ExternalSyntheticLambda79.invoke (in Arrangement.spacedBy-0680j_4)
    1x compose: LibrarySideKt.Icons < LibrarySideKt.Side$lambda$27$4$4 < LibrarySideKt.$r8$lambda$gvMdnHBLmgr3CKM_LqHapjZJODo (in PersistentHashMapBaseIterator.moveToNextNodeWithData)
    1x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: BinderProxy.transactNative < BinderProxy.transact < IActivityManager$Stub$Proxy.setServiceForeground (in BinderProxy.transactNative)
  61 ms 0 ms after page.wash, 13 stacks
    10x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    3x compose: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.ffi_siren_ffi_rustbuffer_alloc (in ReferenceQueue.poll)
  44 ms 179395 ms after page.wash, 11 stacks
    10x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x compose: PlateauKt.Button-cKvzpwU < PlateauKt.Plateau_TWEBen0$lambda$32$RowsPart < PlateauKt.Plateau-TWEBen0 (in GapComposer.getSkipping)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 0.9, 41.5, 48.7
  root.compose: 0.6, 3.3, 10.1
  stage: 0.1, 3.9, 6.0
  page.compose: 0.2, 7.3, 1.3
  stage.mirror: 0.0, 0.2, 0.4
  plateau.face: 0.0, 0.0, 0.0
  lyrics.page: 0.0, 0.0, 0.0
  page.wash: 0.0, 0.0, 0.0
  canvas.ambient: 0.0, 0.0, 0.0
  Lyrics.drawVertices: 0.0, 0.4, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.35 s, home row 6.43 s, fresh row 6.43 s
last starts:
  12-29 14:12 first frame 0.41 s, home row 0.88 s, fresh row 3.38 s
  12-29 23:13 first frame 0.41 s, home row 1.10 s, fresh row 5.44 s
  12-29 23:28 first frame 0.45 s, home row 0.91 s, fresh row 0.91 s
  12-30 00:09 first frame 0.37 s, home row 0.73 s, fresh row 0.73 s
  01-02 17:25 first frame 0.35 s, home row 6.43 s, fresh row 6.43 s
```

### INFO · device · lyrics page frames
```
lyrics page: 166 frames, mean 16.3 ms (ui 1.8, render 6.8, gpu 4.5), late 0.0 %
lyrics drawing: captions drawn 2212 (reading the clock 2143), line layers now 38, lines rasterized 256 (261.7 MB)
lyrics rasters: 0.40 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing; drawn before their page was there: 0 on a neighbour's, 0 on none
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 1244x779 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,1244.4,778.7
pane: 0.0,786.7,1244.4,1565.3
cover: 0.0,936.2,497.8,1434.0
plateau: 576.0,1100.0,1166.2,1366.0
strip: 576.0,1378.0,1166.2,1434.0
clip box: 0.0,786.7,497.8,1565.3 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,314.0,1120.0,2056.2
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 16 of 16 songs' mirrors on the phone, 13 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 115 ms, film 1410 ms, 4100 KB, 1080x1800, c2.mtk.avc.encoder
page: 278 frames, parts 58 ms, film 957 ms, 1412 KB, 1080x940, c2.mtk.avc.encoder
with sound, glass: 278 frames, parts 91 ms, film 2831 ms, 4236 KB, 1080x970, c2.mtk.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 174 frames
ok the player grew over 55 frames
info largest move of the pane in one frame 787dp
info music bar none → none
```

### PASS · player · round · player · cover
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,149.6,497.8,647.3
plateau: 576.0,313.3,1166.2,579.3
strip: 576.0,591.3,1166.2,647.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-472.7,1120.0,1269.6
Canvas: clip 720x1280, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.0, around 0.0, mirror texture 18.1; bottom: across 0.1, around 0.1, mirror texture 15.9; left: at the window's border; right: across 1.6, around 1.0, mirror texture 7.2
```

### PASS · player · round · player · lyrics
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 42.2,34.2,455.6,447.7
plateau: 8.0,461.7,489.8,690.7
strip: 8.0,702.7,489.8,758.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -474.6,-482.6,972.4,964.5
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 42.2,34.2,455.6,447.7
plateau: 8.0,461.7,489.8,690.7
strip: 8.0,702.7,489.8,758.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -474.6,-482.6,972.4,964.5
picture: shots/r2_lyrics_quiet.jpg
```

### FAIL · player · round · player · queue
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,149.6,497.8,647.3
plateau: 576.0,313.3,1166.2,579.3
strip: 576.0,591.3,1166.2,647.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-472.7,1120.0,1269.6
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 42.2,34.2,455.6,447.7
plateau: 8.0,461.7,489.8,690.7
strip: 8.0,702.7,489.8,758.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -474.6,-482.6,972.4,964.5
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 3 s of 244 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 19 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 82, file true, key true, newer one waits false
  started again 0, rests 0, ready after 2158 ms, after a rest not yet
  listed: devices 3, of its name 1, usable 1 (Speaker)
  quality FLAC 24 bit 44.1 kHz, said lossless 24 bit, loudness as it comes
  sound: 44100 Hz, 377 s came, breaks 0, told 1188 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is not measured
  controls: pause ok 12 ms, play ok 14 ms, pause ok 15 ms, play ok 21 ms, pause ok 25 ms, pause ok 50 ms, pause ok 22 ms, pause ok 15 ms, pause ok 22 ms, pause ok 22 ms; others: none; can pause seek seek_forward seek_backward skip_next skip_prev add_to_queue; its volume 100
Connect (last 10): -655s test app awake: opened | -654s answer Speaker/93e8 playing=false | -572s answer no session | -553s answer Speaker/82db playing=false | -551s other device followed over the link | -549s answer Speaker/82db playing=true | -523s answer Speaker/82db playing=false | -465s other device followed by asking Spotify | -465s answer this phone playing=false | -370s answer Speaker/82db playing=true
media keys and session (last 10): -654s connected com.widgets.music | -549s connected io.github.ihaival.siren.next | -524s session pause from io.github.ihaival.siren.next | -518s session pause from io.github.ihaival.siren.next | -503s session pause from io.github.ihaival.siren.next | -498s session pause from io.github.ihaival.siren.next | -483s session pause from io.github.ihaival.siren.next | -476s session pause from io.github.ihaival.siren.next | -466s session pause from io.github.ihaival.siren.next | -462s session pause from io.github.ihaival.siren.next
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): none
signal path:
  song: spotify, FLAC 44.1 kHz 24 bit 0 kbps
  came in: 44100 Hz float, 2 ch
  played by: core, handed over at 44100 Hz
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 4 of 15, -37.0 dB
  Siren: untouched
  wired lossless: off
  Android opened: 48000 Hz 32, 2 ch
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
looking on the Wi-Fi: true, found: 1
  FOLDABLE app 27.0102.1 (playing)
remote of another Siren: false
sign-in handover: sent 0, taken 0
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
in-app Spotify player without a window: off, last: never made
```

### INFO · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
▶ to playing (last 20): none
page at rest (last 20): never
states (last 40): none
commands (last 40): none
Spotify answers (last 20): -654s Speaker/93e8 playing=false 129.5s -> merged | -591s Speaker/93e8 playing=false 129.5s -> merged | -587s Speaker/93e8 playing=false 129.5s -> merged | -572s no session playing=null -> no session: paused | -564s no session playing=null -> no session: paused | -553s Speaker/82db playing=false 0.0s -> merged | -549s Speaker/82db playing=true 1.4s -> merged (its Siren's word) | -523s Speaker/82db playing=false 23.0s -> merged (its Siren's word) | -465s this phone playing=false 54.7s -> merged | -370s Speaker/82db playing=true 61.2s -> merged (its Siren's word) | -364s Speaker/82db playing=true 66.0s -> merged (its Siren's word) | -354s Speaker/82db playing=true 73.6s -> merged (its Siren's word)
hidden web pages now: open.spotify
new web pages held for a song start: 0
Widevine: not held
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/82db
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 19 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 50 requests, 8 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  13  GET /me/player/devices
  12  GET /me/player
  5  PUT /me/library
  5  PUT /me/tracks
  5  PUT /me/player/play
  3  GET /me/following
  2  GET /me/player/queue
  1  GET /me/playlists
  1  GET /me/player/recently-played
  1  GET /me
  1  GET /me/top/tracks
  1  GET /me/top/artists
this run by kind:
  13  GET /me/player/devices
  12  GET /me/player
  5  PUT /me/library
  5  PUT /me/player/play
  5  PUT /me/tracks
  3  GET /me/following
  2  GET /me/player/queue
  1  GET /me
  1  GET /me/player/recently-played
  1  GET /me/playlists
  1  GET /me/top/artists
  1  GET /me/top/tracks
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1182 kept, pages web 1 / developer API 0, whole reads 0, cut short 0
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
sections: HomeShortsSectionData: Album×8, Playlist artistsets×1, Playlist×1; HomeGenericSectionData: Album×7, Artist×1, Playlist×2; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Album×10; HomeGenericSectionData: Album×3, Artist×3, Playlist inspiredby-mix×1, Playlist editorial×3; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1, Playlist release-radar×1; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist topic-mix×8, Playlist artist-mix-reader×2; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; ids: daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI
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
record: 88 with a clip, 123 none
last question: ok clip canvaz.scdn.co
last skipped: no Spotify song for this song
clip player: opens 4, errors 0, reopened 0, surface back 0
canvas now: clip 720x1280 pic 0,0,720,1280
canvas bands: 6 banded / 88 judged
  2g6ZL3rolmHp260ai5aAwC: top 45 / bottom 44 of 359 rows, 30 frames, edge wobble 25, asym 0.3% [asked 202x360, got 202x359, read 30/30]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  7k5lX8I2ogkKCULOV7NuPb: top 43 / bottom 43 of 359 rows, 28 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 28/28]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  3XGEKsJg2OJN35ZMprmADm: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  33J9AZLdxajATa0XBuPuxR: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5MV3NO1N756DFCoyjVWih6: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  4yU5h21T6swae5ezrPAGVs: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  3lPr8ghNDBLc2uZovNyLs9: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  5Ij88F5dK7yib1RoNA8wGV: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3CmVQtVx9KlzOuPhRJRShH: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  Beat Tub (Prod. STUTS) / Jeremy Quartus, STUTS: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  4gGfwXhZtC6ZewI2En7514: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  2zYzyRzz6pRmhPzyfMEC8s: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  2CbGuO0LtVvbh3umN3mDwM: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1C5jZ3xvS4wSVt5pWfjRBX: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7fw70aWMuI2zr9EukkGmuF: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7rx9XUczP3zpMDYBDYayrZ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3iTTMrLjGPw0QDZZMvF6tk: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3iUNRtOmMsmnf0SNNtFHyY: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  4ozmMfDdkrtUZhDzka92Xm: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  3Qb2QAsOn0GQEa3PF1YKRh: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  1pCcNaCodPssCc8Aq68gPS: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  4a48lWUd64bZgHUDx0GZlj: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  11GgdHb6qUudhvL6J8wJRS: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  Shukusai / TiDE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0KmWLURMOpAqYwetgdScXk: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  3fczfDo9KlJZ9f7QqzitoH: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  2fqcIiFW5avVFJgq5GYssL: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  69gjQpIkp1ZA4XlCRAm67T: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  4USJJ2XRdfGHvyLuot0HKo: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  3ILqA18bPvS8YzM9MJldPQ: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  1CC9gpmBhKRr9SzYEfStct: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  144pIQC3mpmUkZXMt8fIwb: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  1797TbHHrKxxVyk2u5td2F: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  59hVbgr8rfYkDbHfr8RcGI: none: edge not bright (top 43 / bottom 66 of 359 rows, 30 frames, wobble 0) [asked 202x360, got 202x359, read 30/30]
  5BC6kr6etk2Y9J62AyI4i3: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 11) [asked 202x360, got 202x359, read 18/18]
canvas place: cover 50 %, main 0 %
stage changes:
  LEr8Z1tCSmk: plain (first song)
  3lPr8ghNDBLc2uZovNyLs9: plain (player shut)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  7z4LDuqnHFy9ownckU6uvf: plain (first song)
  4egd48Iq4Mkx9msvpRL60g: plain (player shut)
clip changes:
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 143 ms at 1 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  4egd48Iq4Mkx9msvpRL60g: no slide, came in as still, first frame still, clip's first picture 108 ms at 5 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### PASS · spotify · home recent
```
seen 13 places (front spotify:album), app heard 20 songs, history asked 11 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Muse: found 1093360 wide no logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9)
my artists kept: 0 / 0, 0 KB (others 16357 KB)
artist releases: none yet
last artist times: playing song, Muse (early): search us 293 ms, songs 1809 ms, page 938 ms, web motion 459 ms, colours drawn at 3506 ms, photo drawn at 3582 ms, no logo at 3584 ms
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
web player token: token read, ends in 59622 min
  song playing: web: no video, no notes
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 5 albums with a moving cover, 60 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 3 without; language ko; last skip: album 6817601939: none
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 85 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 42 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 38 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 68 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 19 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 47 ms (1361 KB/s, 11 times what it needs); past 1 MB: 524288 bytes in 25 ms (20480 KB/s, 168 times what it needs); three quarters in: HTTP 403 after 19 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 76 ms (6736 KB/s, 104 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 43 ms (11906 KB/s, 84 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 47 ms (1361 KB/s, 11 times what it needs); past 1 MB: 524288 bytes in 30 ms (17066 KB/s, 140 times what it needs); three quarters in: 65536 bytes in 11 ms (5818 KB/s, 47 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 13 ms (4923 KB/s, 40 times what it needs); past 1 MB: 524288 bytes in 28 ms (18285 KB/s, 150 times what it needs); three quarters in: 65536 bytes in 15 ms (4266 KB/s, 35 times what it needs)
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

### PASS · youtube music · YouTube Music answers
```
youtube sign-in: taken by YouTube, renewed 0
  search (filtered): HTTP 200, account taken, 173 KB, tabbedSearchResults 1 tab 1 sectionList 1 musicShelf 1 musicResponsiveListItem 20 musicThumbnail 20 musicResponsiveListItemFlexColumn 60 menu 20 menuNavigationItem 114 menuServiceItem 40 notificationText 40 toggleMenuServiceItem 60 musicShelfDivider 1 chipCloud 1 (+1 kinds), greyed 0, 599 ms
  next: HTTP 200, account taken, 793 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideoWrapper 33 primary 33 playlistPanelVideo 83 menu 83 menuNavigationItem 396 menuServiceItem 382 notificationText 249 toggleMenuServiceItem 183 (+14 kinds), greyed 0, 1226 ms
  browse a page: HTTP 200, account taken, 4 KB, dismissableDialog 1 dismissableDialogContentSection 3 musicMultiRowListItem 1 musicThumbnail 1, greyed 0, 227 ms
  browse a page: HTTP 200, account taken, 381 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicShelf 1 musicResponsiveListItem 5 musicThumbnail 56 musicResponsiveListItemFlexColumn 20 menu 56 menuNavigationItem 197 menuServiceItem 90 notificationText 90 toggleMenuServiceItem 117 musicShelfDivider 1 musicCarouselShelf 7 (+12 kinds), greyed 0, 394 ms
  browse a page: HTTP 200, account taken, 323 KB, sectionList 1 musicCarouselShelf 4 musicCarouselShelfBasicHeader 4 musicResponsiveListItem 20 musicThumbnail 49 musicResponsiveListItemFlexColumn 60 menu 45 menuNavigationItem 211 menuServiceItem 70 notificationText 70 toggleMenuServiceItem 110 musicTwoRowItem 25 thumbnail 25 musicItemThumbnailOverlay 15 (+1 kinds), greyed 0, 462 ms
  browse a page: HTTP 200, account taken, 102 KB, twoColumnBrowseResults 1 sectionList 2 musicShelf 1 musicResponsiveListItem 1 musicResponsiveListItemFlexColumn 4 menu 12 menuNavigationItem 60 menuServiceItem 24 notificationText 24 toggleMenuServiceItem 24 checkbox 1 musicShelfDivider 1 musicCarouselShelf 1 musicCarouselShelfBasicHeader 1 (+9 kinds), greyed 0, 470 ms
  next: HTTP 200, account taken, 877 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideoWrapper 45 primary 45 playlistPanelVideo 95 menu 95 menuNavigationItem 435 menuServiceItem 430 notificationText 285 toggleMenuServiceItem 195 (+13 kinds), greyed 0, 875 ms
  browse FEmusic_home: HTTP 200, account taken, 299 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicThumbnail 33 musicTwoRowItem 11 thumbnail 11 menu 31 menuNavigationItem 126 menuServiceItem 91 notificationText 60 toggleMenuServiceItem 81 notificationAction 61 (+9 kinds), greyed 0, 706 ms
  browse next page: HTTP 200, account taken, 458 KB, singleColumnBrowseResults 1 tab 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicTwoRowItem 20 thumbnail 20 musicThumbnail 40 menu 40 menuNavigationItem 208 menuServiceItem 120 notificationText 80 toggleMenuServiceItem 139 notificationAction 118 button 81 (+5 kinds), greyed 0, 204 ms
  browse FEmusic_explore: HTTP 200, account taken, 905 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 grid 1 musicNavigationButton 51 musicCarouselShelf 5 musicCarouselShelfBasicHeader 5 button 5 musicTwoRowItem 48 thumbnail 48 musicThumbnail 108 menu 108 menuNavigationItem 558 menuServiceItem 216 (+8 kinds), greyed 0, 672 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 19 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 grid 3 musicNavigationButton 47 gridHeader 3 musicHeader 1, greyed 0, 220 ms
  browse FEmusic_charts: HTTP 200, account taken, 331 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicShelf 1 musicShelfDivider 1 musicSideAlignedItem 1 musicSortFilterButton 1 musicMultiSelectMenu 1 musicMenuTitle 1 musicMultiSelectMenuItem 70 musicMenuItemDivider 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicTwoRowItem 7 (+13 kinds), greyed 0, 246 ms
```

### PASS · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 24 rows (0 without an id)
  'Coda - Bloody Stream Acousti' / 'Agunkinz • 조회수 27만회 • 4:27' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Coda - bloody stream (Slowed' / 'Dera • 조회수 76만회 • 5:01' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Bloody Stream - Coda [Jojo’s' / 'Glasses Duck • 조회수 17만회 • 1:32' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'Dance with STEEL BALL RUN' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'SPIN' / '노래 • Kroi' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Reina • 조회수 18만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'STAND PROUD' / '노래 • 橋本仁' row watch, title watch, item id yes, play none, type ATV -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'SPIN' / 'Kroi • SPIN • 5:06' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Roundabout (2008 Remaster)' / 'Yes • Fragile • 8:36' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (Bounce Remix)' / 'jason miller • Accel+ • 4:15' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda • JOJO'S BIZARRE ADVENTURE -The' row watch, title watch, item id yes, play none, type ATV -> SONG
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
last search by the app: none yet
```

### PASS · youtube music · fallback mode: last stand-ins
```
-22s want 'Mirror Ball' / 'Billyrrom' 244s on 'P‘I’CTUS': took ATV 'Mirror Ball' by 'Billyrrom' 245s
```

### PASS · youtube music · start times: last songs
```
-675s warm-up: visitor id yes 250 ms, InnerTubeX built 7 ms
-673s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 1805 ms [visitor id 0 ms, InnerTubeX answered 1458 ms, range past 1 MB came 346 ms]
```

### PASS · youtube music · ordinary YouTube: official audio of 'BLOODY STREAM'
```
signed in; songs asked without a token, as Premium's are
search: 19 rows, 19 official, 541 ms
- 'BLOODY STREAM' by 'Coda - Topic' 262s, official
- 'BLOODY STREAM (JOJO BIZARRE'S ADVENTURE)' by 'Tuuh - Topic' 93s, official
- 'BLOODY STREAM (instrumental)' by 'Coda - Topic' 261s, official
taken: hmpJqJLsR48 'BLOODY STREAM' by 'Coda - Topic' 262s, official
InnerTubeX without a token: itag 774 Opus 273kbps 48kHz, 8386477 bytes, InnerTubeX WEB_REMIX__nopo (signed in)
InnerTubeX WEB_REMIX__nopo (signed in) first range: 65536 bytes in 49 ms; past 1 MB: OK
InnerTubeX with a token: itag 774 Opus 273kbps 48kHz, 8386477 bytes, InnerTubeX WEB_REMIX__po (signed in)
InnerTubeX WEB_REMIX__po (signed in) first range: 65536 bytes in 9 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 36 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 43 ms; past 1 MB: HTTP 403
```

### WARN · youtube music · ordinary YouTube: official audio of '唱'
```
signed in; songs asked without a token, as Premium's are
search: 19 rows, 8 official, 732 ms
- '【Ado】 Show（唱）' by 'Ado' 190s
- '【LIVE映像】唱  日本武道館 2023.8.30【Ado】' by 'Ado' 204s
- 'Ado - Show [가사/발음/해석]' by '지구의 가사집 [J-POP]' 190s
```

### PASS · youtube music · ordinary YouTube: official audio of 'Ditto'
```
signed in; songs asked without a token, as Premium's are
search: 19 rows, 19 official, 651 ms
- 'Ditto' by 'NewJeans' 186s, official
- 'ETA' by 'NewJeans' 152s, official
- 'Ditto – 250 Remix' by 'NewJeans' 202s, official
taken: V6TEcoNUmc8 'Ditto' by 'NewJeans' 186s, official
InnerTubeX without a token: itag 774 Opus 295kbps 48kHz, 6271413 bytes, InnerTubeX WEB_REMIX__nopo (signed in)
InnerTubeX WEB_REMIX__nopo (signed in) first range: 65536 bytes in 72 ms; past 1 MB: OK
InnerTubeX with a token: itag 774 Opus 295kbps 48kHz, 6271413 bytes, InnerTubeX WEB_REMIX__po (signed in)
InnerTubeX WEB_REMIX__po (signed in) first range: 65536 bytes in 15 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 9 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 42 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · ordinary YouTube: a lyric video
```
signed in; songs asked without a token, as Premium's are
InnerTubeX without a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_REMIX__nopo (signed in)
InnerTubeX WEB_REMIX__nopo (signed in) first range: 65536 bytes in 47 ms; past 1 MB: OK
InnerTubeX with a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_REMIX__po (signed in)
InnerTubeX WEB_REMIX__po (signed in) first range: 65536 bytes in 9 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 10 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 39 ms; past 1 MB: HTTP 403
```

### PASS · lyrics · now playing: what was found
```
Billyrrom - Mirror Ball
source: Tistory · Apple Music (lrc.red), 32 lines, synced true, word timing false, translated lines 32, pronunciation true, of it by machine 0 lines
credit lines: 0, first sung line at 8833 ms, made for a 244 s recording (song 244 s)
linked by hand: no
last lines: 198222ms ふたりなら夜を越えていける | 203198ms 今日だけは帰らないで | 207145ms 朝が来てもまだ踊りたい
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 32 lines, word sync false, 425 ms, isrc from deezer, tr=- tl=-
lyrics lookup times:
Hysteria: first 1.4 s, all 2.9 s (translation)
Supermassive Black Hole: first 1.6 s, all 5.7 s (translation)
Uprising: first 1.4 s, all 3.2 s (translation)
Mirror Ball: first 0.4 s, all 7.0 s (translation)
synced sources asked: apple_ttml, lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; Apple Music (lrc.red) first; asked again for 0 kept songs, 0 of them its lyrics now
sources for this song (this run):
portato: NONE · 0.4 s
unison: NONE · 0.2 s
ytm_lyrics: NONE · 0.0 s
netease: CUT
lrclib: CUT
qq: CUT
kugou: CUT
apple_ttml: USED · line · 0.4 s
lyricsplus: OTHER · line · 0.2 s
betterlyrics: OTHER · line · 0.2 s
web: USED · lyricmimic.tistory.com · 6.6 s
synced sources over the last songs:
apple_ttml: shown 4, answered 4, nothing 0, not waited for 0, skipped 0 (of 4 songs)
lyricsplus: shown 0, answered 4, nothing 0, not waited for 0, skipped 0 (of 4 songs)
betterlyrics: shown 0, answered 3, nothing 1, not waited for 0, skipped 0 (of 4 songs)
portato: shown 0, answered 3, nothing 1, not waited for 0, skipped 0 (of 4 songs)
unison: shown 0, answered 0, nothing 3, not waited for 1, skipped 0 (of 4 songs)
ytm_lyrics: shown 0, answered 0, nothing 4, not waited for 0, skipped 0 (of 4 songs)
netease: shown 0, answered 3, nothing 0, not waited for 1, skipped 0 (of 4 songs)
lrclib: shown 0, answered 3, nothing 0, not waited for 1, skipped 0 (of 4 songs)
qq: shown 0, answered 0, nothing 1, not waited for 3, skipped 0 (of 4 songs)
kugou: shown 0, answered 2, nothing 0, not waited for 2, skipped 0 (of 4 songs)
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
lrc.red 200, 46 lines, word sync true (62 ms)
lyrics-api.binimum.org 200, 1 results (89 ms)
```

### WARN · lyric video reading · recent readings
```
01-02 17:33 · auto · TiDE - Shukusai · no video last time (kept 14 days)
  note: not asked: no lyric video with Korean lines when last asked (kept 14 days)
01-02 17:27 · auto · luv - 37℃ · no lyric video · 40 search hits
  note: asked: nothing usable found: search "luv 37℃ 한글 자막": no lyric video
  search: 20 results, 0 lyric videos
  search: 20 results, 0 lyric videos
12-30 00:09 · auto · Jeremy Quartus - BIG BUG BEAR · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-29 23:51 · auto · the Po - おっおー · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-29 15:45 · auto · luv - 脳におまじないなme · no lyric video · 27 search hits
  note: asked: nothing usable found: search "luv 脳におまじないなme 한글 자막": no lyric video
  search: 12 results, 0 lyric videos
  search: 15 results, 0 lyric videos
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

### PASS · lyric video reading · player API: video 6i1tUQIcGEo
```
ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
IOS 20.10.4: HTTP 200 OK, 8 picture streams
```

### PASS · lyric video reading · picture file: first 64 KB
```
IOS 20.10.4, 480p video/mp4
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
picture: shots/t1_cover.jpg
mirror seams: top: across 0.6, around 0.2, mirror texture 4.3; bottom: across 7.7, around 3.2, mirror texture 6.9; left: at the window's border; right: at the window's border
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

### PASS · transitions · 2. landscape: player · cover
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,149.6,497.8,647.3
plateau: 576.0,313.3,1166.2,579.3
strip: 576.0,591.3,1166.2,647.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-472.7,1120.0,1269.6
picture: shots/t2_cover.jpg
mirror seams: top: across 0.5, around 0.4, mirror texture 4.5; bottom: across 3.1, around 4.8, mirror texture 7.2; left: at the window's border; right: across 3.9, around 1.3, mirror texture 23.0
```

### PASS · transitions · 2. landscape: player · lyrics
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 42.2,34.2,455.6,447.7
plateau: 8.0,461.7,489.8,690.7
strip: 8.0,702.7,489.8,758.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -474.6,-482.6,972.4,964.5
picture: shots/t2_lyrics.jpg
```
