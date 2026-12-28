# Siren Next self test 26.1228.1 · SM-F956N
2026-12-28 10:02:54 GMT+09:00, 144 s

**0 fail · 5 warn · 66 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1228.1 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 1 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-28 09:49:58 closed by the user |  |
| INFO | device | speed | slow frames 8.2% of 38611, frame ms p50 13.5 / p95 36.0 / p99 70.5 (120 Hz) · start: first frame 1.20 s, home row 1.49 s, fresh row 6.94 s |  |
| INFO | device | lyrics page frames | lyrics page: 9687 frames, mean 17.9 ms (ui 1.6, render 7.2, gpu 4.3), late 4.6 % |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 2 photo crops of 1 photos (1.3 MB), 0 songs, 2 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - |  |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 100 ms, film 2455 ms, 4652 KB, 1080x970, c2.qti.avc.encoder | 5495 |
| PASS | player | song share film: the playing song with its clip | 1080x1920 -> 1080x1920, 7966 ms long, picture 83 ms, film 1923 ms, 5654 KB, c2.qti.avc.encoder | 2007 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 176 frames · ok the player grew over 55 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 0.95 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 21 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 30 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 0 |  |
| INFO | playback | Siren on the watch | inside: build 222, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: none |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 102 today (36 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 121 |
| PASS | spotify | player state (/me/player) | answered | 453 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 173 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 286 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1302 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 6, played again 0, put forward 28 | 601 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 64, played again 2, put forward 0 | 640 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 428 ms, open in 380 ms, 29 s long | 808 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 164 |
| WARN | player | skip trace | 1 of 1 presses brought another song |  |
| INFO | browse | search times | 2 lines |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.2 meanErr=99ms snaps=188 |  |
| PASS | spotify | home recent | seen 34 places (front spotify:album), app heard 20 songs, history asked 0 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 401 ms, songs 1215 ms, page 1273 ms, web motion 393 ms, photo 194 ms) | 5447 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (12 results); web: no album id; kept 13 | 3631 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 3 | 1684 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1412 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 879 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 379 ms (1350 KB/s, 11 times what it needs) | 2175 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, metered network, 3 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 608 |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video 7oH6bWi6cLE: itag 251 Opus 144kbps 48kHz, 4144773 bytes, InnerTubeX WEB_CREATOR__po (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | YouTube Music answers | account taken: home 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page; explore 0 shelves read of 0 sent, 0 cards, 0 chips, 0 moods, no next page | 862 |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ALBUM, songs 0, videos 0, artists 0, albums 2, playlists 0; plain: 1 card, shelves [], | 3282 |
| PASS | youtube music | fallback mode: last stand-ins | 30 events |  |
| PASS | youtube music | start times: last songs | 25 events |  |
| PASS | youtube music | ordinary YouTube: official audio of 'BLOODY STREAM' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 3798 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 603 |
| PASS | youtube music | ordinary YouTube: official audio of 'Ditto' | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 2193 |
| PASS | youtube music | ordinary YouTube: a lyric video | the sound goes on past 1 MB: InnerTubeX with a token; asked to sign in 1 times | 1447 |
| PASS | lyrics | now playing: what was found | YouTube · NetEase: 45 lines synced, 43 translated |  |
| PASS | lyrics | providers: the playing song | 3 providers, 12 candidates | 3154 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 464 |
| INFO | lyric video reading | recent readings | last: waits for Wi-Fi (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 34 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 770 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1499 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 847 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 221 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2312 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 446 |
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
| PASS | transitions | 7. split screen: player · cover | window 391x600 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x600 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1228.1 (code 222, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 94 KB, now_playing_widget 1 KB, car 1 KB
same songs written down: 30 pairs
on-device sound (core): 44100 Hz, 498 ms ahead, 225 ms to the ear, 0 underruns
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 391x960dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: mobile, metered
playing: Jeremy Quartus, n-buna - ポップス (Prod. n-buna from ヨルシカ) (SPOTIFY, 220 s, playing)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 391x960dp
NowPlayingCard22 #1388: min 413x483, max 413x483 dp, sizes 414x484, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=16, hsCurrentOrientation=1, hsForcedOrientation=0, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@df0646, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@3033007, semWidgetStyle=1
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
slow frames 8.2% of 38611, frame ms p50 13.5 / p95 36.0 / p99 70.5 (120 Hz)
뜨거움: 다른 기록과 견주지 말 것 (HOT, thermal moderate: not to be compared with other records)
phone: thermal none, light after 21 s, moderate after 42 s, light after 444 s, moderate after 635 s, light after 745 s, none after 1127 s, light after 2967 s, none after 3188 s, light after 3870 s, none after 3920 s; battery 32.4 → 26.1 °C; power saving off; app started 4948 s ago
memory: graphics 120 MB, free 2.2 GB → graphics 174 MB, free 2.1 GB; most graphics 347 MB
graphics room: largest built-in display 1856 x 2160, of those on 968 x 2376, window 968 x 2376, largest drawn by this process 1856 x 2160; a frame of the largest display's size: drawn, in 9.7 ms
as it stands: window 391 x 960 dp, phone; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify plays on this_phone; lyrics 45 lines, by the line, translated 43, pronunciation 43; clip 1080 x 1920
  for 4 of the lyrics' ways: window 391 x 960 dp, phone; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify plays on this_phone; lyrics 72 lines, by the line, translated 64, pronunciation 63; clip 1080 x 1920
  for 1 of the lyrics' ways: window 873 x 750 dp, fold_split, the player beside the pages; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify plays on this_phone; lyrics 72 lines, by the line, translated 64, pronunciation 63; clip 1080 x 1920
  for 3 of the lyrics' ways: window 750 x 873 dp, fold_split, the player beside the pages; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify plays on this_phone; lyrics 72 lines, by the line, translated 64, pronunciation 63; clip 1080 x 1920
  for 2 of the lyrics' ways: window 391 x 960 dp, phone; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify paused on this_phone; lyrics 36 lines, by the line, translated 0, pronunciation 32; clip 1080 x 1920
behind the pages: colour, 100 %
recorded over 4440 s, 90 not measured
slow frames, avg ms: delay=9.0 anim=2.3 draw=2.2 sync=1.0 issue=14.6 swap=0.5 gpu=5.9 total=41.0
movements (missed: refreshes without a frame; late: past the deadline):
  player drawn ahead x7: 15 frames, missed 11 (42.3 %), 7 in a row | avg wait 9.7, main 2.0 (input 0.2, anim 1.3, layout 0.1, draw 0.5), render 18.4, gpu 5.9, worst 126.0 ms, over 50 ms 4 (issue 3, delay 1) | values worked out 0 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 10 | 0.5 s after: 9 frames, late 2, over 2 refreshes 7, longest 215.1ms/125.1 delay=187.0 anim=7.3 draw=1.9 sync=1.0 issue=7.5 gpu=9.2
    7 in a row 6 to 73 ms from its start, ended by 89.3ms/91.7 delay=65.6 anim=5.7 draw=0.7 issue=5.1 gpu=3.5, after 79.8ms/16.7 delay=2.5 draw=0.6 sync=1.2 issue=68.5 gpu=3.1
    RenderThread: ran 265 of 423 ms, waited for a core 44, slept 115
    the system says of late frames: app 5, composer 2, other 0 of 9
  player open x9: 465 frames, missed 89 (16.1 %), 6 in a row | avg wait 2.8, main 3.2 (input 0.0, anim 1.5, layout 0.1, draw 1.6), render 5.8, gpu 5.2, worst 119.9 ms, over 50 ms 27 (delay 14, issue 9, draw 3, swap/gpu 1) | tap to start median 22, worst 347 ms, at the limit 2, first shown at median 1, worst 14 %, pages made 0, again 82 | values worked out 13 a frame, player composed 16 | line pictures 3, blurs 0 | web at work in 141 | 0.5 s after: 316 frames, late 9, over 2 refreshes 51, longest 49.7ms/25.0 delay=38.0 anim=2.0 draw=1.9 issue=4.1 gpu=3.1
    6 in a row at 4 to 44 % of its way, ended by 69.3ms/74.9 delay=51.7 anim=1.8 draw=1.5 issue=3.6 gpu=3.4 [canvas.ambient 0.1] [stage 0.3] [stage.mirror 0.2] [Lyrics.drawRow 1.5] [Lyrics.drawVertices 0.0] [Lyrics.layerCache 0.0], after 72.3ms/66.8 delay=6.2 anim=12.0 layout=2.2 draw=35.2 sync=1.0 issue=13.4 gpu=2.2 [stage 0.1] [stage.mirror 0.0]
    RenderThread: ran 2367 of 4599 ms, waited for a core 302, slept 1930
    the system says of late frames: app 16, composer 5, other 0 of 285
  player held ready x29: 57 frames, missed 25 (30.5 %), 5 in a row | avg wait 10.9, main 4.1 (input 0.3, anim 2.4, layout 0.0, draw 1.3), render 8.8, gpu 6.3, worst 245.1 ms, over 50 ms 11 (delay 5, issue 5, swap/gpu 1) | values worked out 10 a frame, player composed 5 | line pictures 2, blurs 0 | web at work in 6 | 0.5 s after: 842 frames, late 117, over 2 refreshes 371, longest 418.2ms/225.0 delay=52.6 anim=13.5 draw=4.6 issue=192.9 gpu=9.3 [plateau.face 0.0] [stage 0.2] [stage.mirror 0.1] [video.mirror 0.5] [page.rows 1.4] [root.compose 1.7]
    5 in a row 12 to 62 ms from its start, ended by 57.9ms/66.7 delay=43.0 anim=9.4 issue=2.0 gpu=3.0, after 65.7ms/8.3 delay=0.5 draw=8.7 sync=1.3 issue=46.1 swap=0.6 gpu=8.6
    RenderThread: ran 375 of 663 ms, waited for a core 56, slept 233
    the system says of late frames: app 12, composer 4, other 0 of 36
  lyrics open x5: 191 frames, missed 38 (16.6 %), 3 in a row | avg wait 3.7, main 4.1 (input 0.0, anim 2.0, layout 0.1, draw 2.1), render 6.5, gpu 6.5, worst 91.1 ms, over 50 ms 8 (delay 5, issue 3) | tap to start median 0, worst 1 ms, at the limit 0, first shown at median 8, worst 8 %, pages made 0, again 2 | values worked out 85 a frame, player composed 0 | line pictures 15, blurs 0 | web at work in 0 | 0.5 s after: 181 frames, late 3, over 2 refreshes 49, longest 39.8ms/41.7 delay=23.2 input=0.6 sync=0.9 issue=6.0 gpu=2.8
    3 in a row at 32 to 61 % of its way, ended by 91.1ms/50.0 delay=26.1 anim=11.8 draw=11.4 sync=1.1 issue=29.8 gpu=10.8 [lyrics.page 4.9] [Lyrics.drawRow 3.2] [Lyrics.drawVertices 0.2] [Lyrics.layerCache 0.0] [plateau.face 0.0] [stage 0.2] [stage.mirror 0.1] [canvas.ambient 0.1] [Lyrics.measure 0.1], after 67.6ms/41.7 delay=11.2 anim=4.0 draw=1.9 sync=3.5 issue=30.0 gpu=3.3
    RenderThread: ran 1061 of 1889 ms (user 850, kernel 200), waited for a core 260, slept 568; page faults 8221 small, 1447 large; not readable: syscall
    threads at work, ms: RenderThread 1062, ival.siren.next 821, DefaultDispatch 153, siren-render 124, pool-10-thread- 27, Profile Saver 27
    the system says of late frames: app 14, composer 5, other 0 of 117
    lyric lines' layers, from and to: 16 → 15, 15 → 15, 35 → 15, 26 → 20, 0 → 16
  lyrics close x5: 164 frames, missed 84 (33.9 %), 38 in a row | avg wait 7.4, main 4.2 (input 0.0, anim 2.2, layout 0.1, draw 1.9), render 8.3, gpu 8.0, worst 483.0 ms, over 50 ms 5 (delay 4, issue 1) | tap to start median 2, worst 4 ms, at the limit 0, first shown at median 2, worst 71 %, pages made 0, again 2 | values worked out 90 a frame, player composed 0 | line pictures 1, blurs 0 | web at work in 0 | 0.5 s after: 176 frames, late 8, over 2 refreshes 148, longest 46.7ms/50.0 delay=21.0 anim=1.3 draw=0.9 sync=0.9 issue=6.5 swap=1.9 gpu=4.0
    38 in a row at 93 to 100 % of its way, ended by 421.0ms/391.6 delay=322.7 anim=6.7 layout=1.4 draw=1.9 sync=1.3 issue=33.1 gpu=4.7 [stage 0.1] [stage.mirror 0.0] [plateau.face 0.0] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [canvas.ambient 0.1] [Lyrics.measure 0.1], after 483.0ms/158.4 delay=86.2 anim=15.1 draw=9.0 sync=3.6 issue=337.5 swap=0.5 gpu=4.4 [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.1] [Lyrics.layerCache 0.0] [canvas.ambient 0.4] [stage 0.3] [stage.mirror 0.3] [Lyrics.measure 0.1]
    RenderThread: ran 1003 of 2051 ms (user 630, kernel 380), waited for a core 493, slept 554; page faults 4441 small, 1883 large; not readable: syscall
    threads at work, ms: RenderThread 977, ival.siren.next 696, siren-render 103, HeapTaskDaemon 94, DefaultDispatch 35, siren-stacks 31
    the system says of late frames: app 13, composer 6, other 0 of 126
    lyric lines' layers, from and to: 15 → 15, 15 → 15, 24 → 24, 20 → 20, 16 → 16
  whole window out x1: 52 frames, missed 9 (14.8 %), 1 in a row | avg wait 3.9, main 5.5 (input 0.0, anim 2.4, layout 0.1, draw 3.1), render 7.7, gpu 5.0, worst 43.2 ms, over 50 ms 0 | tap to start median 0, worst 0 ms, at the limit 0, first shown at median 1, worst 1 %, pages made 0, again 0 | values worked out 137 a frame, player composed 0 | line pictures 1, blurs 0 | web at work in 0 | 0.5 s after: 55 frames, late 0, over 2 refreshes 0, longest 16.6ms/25.0 draw=1.0 issue=8.6 gpu=5.7 [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0]
    1 in a row at 1 to 9 % of its way, ended by 37.0ms/41.7 delay=11.6 anim=1.6 draw=2.3 issue=7.3 gpu=5.9 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.9], after 37.5ms/33.3 delay=1.7 anim=4.8 draw=10.9 sync=0.7 issue=12.4 gpu=6.4 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.1] [plateau.face 0.0] [canvas.ambient 0.0] [stage 0.9]
    RenderThread: ran 369 of 504 ms, waited for a core 38, slept 97
  player by finger x4: 84 frames, missed 73 (46.5 %), 7 in a row | avg wait 9.4, main 9.3 (input 0.5, anim 2.7, layout 0.1, draw 6.0), render 10.6, gpu 8.9, worst 119.1 ms, over 50 ms 37 (delay 22, issue 14, draw 1) | values worked out 8 a frame, player composed 0 | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames
    7 in a row 24 to 90 ms from its start, ended by 118.7ms/108.3 delay=66.0 input=1.3 anim=6.2 draw=15.7 sync=0.6 issue=20.1 gpu=8.6 [page.rows 14.7] [Lyrics.drawRow 0.0] [Lyrics.drawVertices 0.0] [stage 0.0], after 106.0ms/33.4 delay=0.6 input=0.9 anim=3.9 draw=24.0 sync=0.6 issue=66.5 gpu=9.4 [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [stage 0.0] [page.rows 5.2]
    RenderThread: ran 570 of 901 ms, waited for a core 45, slept 286
    the system says of late frames: app 0, composer 0, other 0 of 27
  player close x8: 375 frames, missed 98 (20.7 %), 4 in a row | avg wait 3.9, main 3.9 (input 0.0, anim 1.5, layout 0.1, draw 2.3), render 6.9, gpu 6.0, worst 88.9 ms, over 50 ms 48 (delay 29, issue 18, draw 1) | tap to start median 18, worst 22 ms, at the limit 0, first shown at median 1, worst 4 %, pages made 0, again 31 | values worked out 13 a frame, player composed 15 | line pictures 1, blurs 0 | web at work in 0 | 0.5 s after: 128 frames, late 26, over 2 refreshes 108, longest 51.1ms/58.4 delay=0.5 anim=0.6 draw=0.9 issue=3.2 swap=2.8 gpu=7.4 [root.compose 0.1]
    4 in a row at 65 to 81 % of its way, ended by 82.3ms/66.7 delay=34.7 anim=6.8 draw=15.6 sync=3.6 issue=15.6 gpu=5.4 [stage 0.0] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0] [page.rows 9.4], after 79.9ms/41.7 delay=15.3 anim=6.2 draw=16.2 sync=0.5 issue=35.3 swap=0.6 gpu=6.0 [page.rows 16.4] [stage 0.0] [Lyrics.drawRow 0.3] [Lyrics.drawVertices 0.3]
    RenderThread: ran 2305 of 3918 ms, waited for a core 158, slept 1455
    the system says of late frames: app 7, composer 2, other 0 of 179
    before it: stood 65927 ms, by finger, pages under it not made | stood 121665 ms, by finger, pages under it not made | stood 5245 ms, by tap or back, pages under it not made | stood 5812 ms, by finger, pages under it made | stood 27835 ms, by tap or back, pages under it made | stood 504228 ms, by tap or back, pages under it made | stood 6010 ms, by tap or back, pages under it made | stood 770 ms, by finger, pages under it made
    after it: 0 page effects started, the last 15 ms after it | 17 page effects started, the last 636 ms after it | 17 page effects started, the last 677 ms after it
  page out of its tile x13: 788 frames, missed 21 (2.6 %), 4 in a row | avg wait 1.2, main 1.1 (input 0.0, anim 0.8, layout 0.0, draw 0.2), render 4.8, gpu 4.3, worst 62.0 ms, over 50 ms 3 (delay 2, issue 1) | tap to start median 67, worst 161 ms, at the limit 0, first shown at median 1, worst 20 %, pages made 13, again 12 | line pictures 0, blurs 0 | web at work in 244 | 0.5 s after: 325 frames, late 25, over 2 refreshes 57, longest 92.5ms/41.7 delay=39.8 anim=6.9 draw=9.6 sync=5.3 issue=26.7 gpu=4.0 [stage 0.5] [stage.mirror 0.0] [plateau.face 0.0]
    4 in a row at 0 to 20 % of its way, ended by 52.7ms/66.7 delay=46.2 anim=0.9 issue=2.8 gpu=1.7 [page.compose 0.0] [root.compose 0.0], after 62.0ms/33.3 delay=7.1 anim=5.0 draw=3.0 sync=0.8 issue=45.4
    RenderThread: ran 3408 of 6705 ms, waited for a core 18, slept 3279
    the system says of late frames: app 0, composer 0, other 0 of 61
  page into its tile x12: 723 frames, missed 31 (4.1 %), 3 in a row | avg wait 1.4, main 1.2 (input 0.0, anim 0.9, layout 0.0, draw 0.2), render 5.5, gpu 4.5, worst 54.2 ms, over 50 ms 5 (issue 3, swap/gpu 1, delay 1) | tap to start median 13, worst 30 ms, at the limit 0, first shown at median 1, worst 14 %, pages made 0, again 0 | values worked out 0 a frame, player composed 3 | line pictures 0, blurs 0 | web at work in 215 | 0.5 s after: 289 frames, late 55, over 2 refreshes 212, longest 73.9ms/50.0 delay=39.6 anim=2.7 draw=0.8 issue=23.9 gpu=5.9
    3 in a row at 0 to 14 % of its way, ended by 40.2ms/58.4 delay=26.9 anim=1.2 issue=3.3 gpu=2.2, after 51.1ms/25.0 delay=0.5 anim=2.1 draw=1.1 issue=37.9 gpu=9.1 [root.compose 0.2] [page.compose 0.1]
    RenderThread: ran 3553 of 6207 ms, waited for a core 92, slept 2562
    the system says of late frames: app 3, composer 1, other 0 of 61
over 50 ms in no movement:
  713.8ms/50.0 delay=681.7 anim=2.9 draw=0.9 issue=6.3 gpu=21.7, 680 ms after page.wash
  471.6ms/391.7 delay=384.0 anim=2.4 draw=1.1 sync=3.0 issue=66.3 gpu=4.3 [Lyrics.drawRow 0.6] [Lyrics.drawVertices 0.3] [Lyrics.layerCache 0.0] [Lyrics.measure 1.7] [Lyrics.prefetchTexture 0.0] [lyrics.page 2.2] [stage 0.0], 111116 ms after lyrics open
  418.2ms/225.0 delay=52.6 anim=13.5 draw=4.6 issue=192.9 gpu=9.3 [plateau.face 0.0] [stage 0.2] [stage.mirror 0.1] [video.mirror 0.5] [page.rows 1.4] [root.compose 1.7], 349 ms after player held ready
  403.9ms/374.9 delay=159.3 anim=14.2 draw=4.4 issue=51.8 gpu=0.9 [plateau.face 0.0] [video.mirror 0.3] [stage 0.2] [stage.mirror 0.1] [page.rows 1.4] [root.compose 1.6], 516 ms after player held ready
  375.7ms/108.4 delay=97.6 anim=158.1 draw=19.8 sync=1.1 issue=96.4 gpu=2.5 [page.rows 8.6] [Lyrics.measure 17.0] [root.compose 0.8] [page.compose 0.3] [Lyrics.drawRow 0.1] [Lyrics.drawVertices 0.0], 111232 ms after lyrics open
  361.7ms/300.0 delay=290.1 anim=24.9 layout=2.8 draw=2.3 issue=31.1 gpu=10.0 [page.compose 2.5] [root.compose 0.9] [plateau.face 0.0] [stage 3.0] [stage.mirror 0.0], 768059 ms after "player standing, face off" came
  342.1ms/333.4 delay=329.4 anim=5.2 draw=1.1 issue=3.9 gpu=2.1 [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0], 1034520 ms after player close
  326.8ms/250.1 delay=252.6 anim=6.4 draw=21.9 issue=42.7 gpu=2.5 [stage 0.2] [canvas.ambient 0.1] [Lyrics.drawRow 0.2] [Lyrics.drawVertices 0.1] [Lyrics.measure 4.9] [plateau.face 0.0] [stage.mirror 0.1], 47398 ms after page.wash
  326.0ms/325.0 delay=85.2 anim=0.6 draw=1.4 sync=1.0 issue=16.9 swap=3.5 gpu=14.7 [page.compose 0.0] [root.compose 0.0] [page.rows 64.0], 37955 ms after player close
  322.6ms/8.3 delay=0.6 anim=7.1 draw=80.7 sync=2.7 issue=209.9 gpu=21.2 [page.rows 64.0] [page.compose 2.6] [root.compose 0.1], 37863 ms after player close
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 83 times, 31.7 s)
work put off while something moved: 190 times, 3001 ms at most
player standing, face off: 15398 frames, mean 15.7 ms (ui 1.5, render 5.6, gpu 5.3), late 3.3 %, late with a hidden web page at work 87
lyrics page: 9687 frames, mean 17.9 ms (ui 1.6, render 7.2, gpu 4.3), late 4.6 %
lyrics drawing: captions drawn 6077 (reading the clock 5947), line layers now 0, lines rasterized 360 (427.5 MB)
lyrics rasters: 0.08 lines / s, evicted before drawn 6; poured backgrounds blurred 102, 4 of them while drawing
after lyrics seeks: 3 seeks, 348 frames in the second after, late 8, over 50 ms 0, worst 34.5 ms
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  275 ms 46 ms after the window came, 64 stacks
    18x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    14x other: BinderProxy.transactNative < BinderProxy.transact < IActivityClientController$Stub$Proxy.setTaskDescription (in BinderProxy.transactNative)
    9x compose: StripKt.NowStrip < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$128$4$BlockPart < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$128$4$281 (in Paint.nGetRunCharacterAdvance)
    8x other: SurfaceSyncGroup.addTimeout < SurfaceSyncGroup.createTransactionReadyCallback < SurfaceSyncGroup.addLocalSync (in Thread.nativeCreate)
  217 ms 859 ms after the window came, 54 stacks
    42x other: SpotifyOpen.open < OpenReader.start < OpenReader.$r8$lambda$-a4ZZ5GZ4MU4JtF_GKmmO_cJCWI (in BinderProxy.transactNative)
    10x other: SpotifyOpen$Page.load < OpenReader.start < OpenReader.$r8$lambda$-a4ZZ5GZ4MU4JtF_GKmmO_cJCWI (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x waits for work: N.JIIIIJO < yi1.e < zr.j (in N.JIIIIJO)
  204 ms 48 ms after the window came, 41 stacks
    18x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    2x draw: GlassKt.glass_rkOuzME$lambda$3$0 < GlassKt.$r8$lambda$ylolYJdHPVgzTW8wnJTV2Bzdz_8 < GlassKt$$ExternalSyntheticLambda3.invoke (in BlurVisualEffect_androidKt.updateDelegate)
    1x other: DerivedSnapshotState.currentRecord$lambda$1$0$0 < DerivedSnapshotState.$r8$lambda$2u80IC3hx-0NI15_kz-k3m5EogE < DerivedSnapshotState$$ExternalSyntheticLambda0.invoke (in DerivedSnapshotState.currentRecord$lambda$1$0$0)
    1x compose: MenuHost.<init> < AppShellKt.Shell < AppShellKt.$r8$lambda$BnX58uuW2tOs_CSLrGeXh8AF0t8 (in SnapshotMutableStateImpl.<init>)
  189 ms in player drawn ahead, 18 to 207 ms from its start, 37 stacks
    23x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    12x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x input: LayoutNode.getParent$androidx_compose_ui_ui < NodeCoordinator.findCommonAncestor$androidx_compose_ui_ui < NodeCoordinator.localPositionOf-S_NoaFU (in LayoutNode.getParent$androidx_compose_ui_ui)
    1x coroutine: PlayerScreenKt.$r8$lambda$1o11ASkP-NDxJwZEGRlbcf8ojfQ < PlayerScreenKt$$ExternalSyntheticLambda318.invoke < PlayerWayKt.untilSeen (in PlayerScreenKt.$r8$lambda$1o11ASkP-NDxJwZEGRlbcf8ojfQ)
  74 ms in player drawn ahead, 11 to 86 ms from its start, 15 stacks
    13x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x compose: TrieNode.get < PersistentHashMap.get < PersistentCompositionLocalHashMap.get (in TrieNode.get)
  47 ms in player drawn ahead, 10 to 57 ms from its start, 11 stacks
    7x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: UniffiLib.uniffi_siren_ffi_fn_func_artist_title < Siren_ffiKt.artistTitle < ArtistArt.title (in UniffiLib.uniffi_siren_ffi_fn_func_artist_title)
    1x other: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.ffi_siren_ffi_rustbuffer_alloc (in Object.identityHashCode)
    1x other: FloatTweenSpec.getValueFromNanos < FloatTweenSpec.getVelocityFromNanos < VectorizedFloatAnimationSpec.getVelocityFromNanos (in FloatTweenSpec.getValueFromNanos)
  53 ms in player open, at 8 to 45 % of its way, 9 stacks
    6x draw: PlayerScreenKt.PlayerScreen$lambda$121$PanePart$128$4$StagePart$91$6$0 < PlayerScreenKt.$r8$lambda$b0zPCtVexP-a0XD4xtimPc6x_bM < PlayerScreenKt$$ExternalSyntheticLambda114.invoke (in HardwareRenderer.nCreateTextureLayer)
    1x layout: BottomBarKt.WhileSeen$lambda$0$0 < BottomBarKt.$r8$lambda$3nUQuX_setxk1N9V6nDOkXJxSok < BottomBarKt$$ExternalSyntheticLambda26.invoke (in SnapshotMutableStateImpl.getValue)
    1x draw: PlayerScreenKt$$ExternalSyntheticLambda51.invoke < PlayerScreenKt.ClipVeil$lambda$4$0 < PlayerScreenKt.$r8$lambda$JwPeb90P-pK88a7-EW50JEJYYJo (in PlayerScreenKt$$ExternalSyntheticLambda51.invoke)
    1x other: DisplayEventReceiver.nativeGetLatestVsyncEventData < DisplayEventReceiver.getLatestVsyncEventData < Choreographer$FrameData.update (in DisplayEventReceiver.nativeGetLatestVsyncEventData)
  52 ms in player open, at 100 to 100 % of its way, 13 stacks
    13x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  50 ms in player open, at 95 to 98 % of its way, 12 stacks
    9x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x draw: AndroidTextPaint.setShadow < AndroidParagraph.paint-LG529CI < Paragraph.paint-LG529CI$default (in AndroidTextPaint.setShadow)
    1x compose: GapComposer.recomposeToGroupEnd < GapComposer.skipCurrentGroup < GapComposer.doCompose-aFTiNEg (in GapComposer.recomposeToGroupEnd)
    1x compose: PartsKt.FoldingRail-z_eaty8 < PartsKt.Rail-RfXq3Jk < UnifiedPickRowsKt.MixesRow-0vH8DBg (in GapComposer.rememberedValue)
  46 ms 220 ms after player open, 11 stacks
    8x other: YtmBotGuard$Page$Companion$open$p$1.invokeSuspend (in N.OIIIIJJJOOOOOOOOOOZZZZZZZ)
    2x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x other: DisplayEventReceiver.nativeScheduleVsync < DisplayEventReceiver.scheduleVsync < Choreographer.scheduleVsyncLocked (in DisplayEventReceiver.nativeScheduleVsync)
  41 ms 714 ms after player open, 3 stacks
    2x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x draw: SeekWaveKt.seekWave-vmayBhU < PlateauKt.seekBar-56GKwuk < PlateauKt.Plateau_TWEBen0$lambda$32$SeekPart$26$0 (in BaseRecordingCanvas.nDrawPath)
  34 ms 548 ms after player open, 4 stacks
    4x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  56 ms in lyrics open, 0 to 8 ms from its start, 10 stacks
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    2x other: N.VJJJ < ExternalBeginFrameSourceAndroid.doFrame < Choreographer$CallbackRecord.run (in N.VJJJ)
  37 ms in lyrics open, at 16 to 52 % of its way, 8 stacks
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  35 ms in lyrics open, at 77 to 89 % of its way, 6 stacks
    4x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    2x other: N.VJJJ < ExternalBeginFrameSourceAndroid.doFrame < Choreographer$CallbackRecord.run (in N.VJJJ)
  69 ms in player by finger, 36 to 105 ms from its start, 16 stacks
    13x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Choreographer$FrameData.setInCallback < Choreographer$CallbackRecord.run < Choreographer.doCallbacks (in Choreographer$FrameData.setInCallback)
    1x notices: Lives.look$next < Lives.changed$lambda$1$0 < Lives.$r8$lambda$aILxm_8tm_kYPy3NWYpta8O9CfA (in Lives.look$next)
    1x compose: UnifiedPickRowsKt.mixLine < UnifiedPickRowsKt.MixCard-6a0pyJM < UnifiedPickRowsKt.MixesRow_0vH8DBg$lambda$2$4 (in SnapshotKt.readable)
  35 ms in player by finger, 32 to 67 ms from its start, 7 stacks
    4x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x draw: TileNode.draw (in BaseRecordingCanvas.nDrawText)
    1x input: PointerInputChange.<init> < PointerInputChange.copy-wbzehF4 < PointerInputChange.copy-OHpmEuE (in PointerInputChange.<init>)
    1x compose: PartsKt.FoldingRail-z_eaty8 < PartsKt.Rail-RfXq3Jk < UnifiedPickRowsKt.MixesRow-0vH8DBg (in SnapshotKt.readable)
  33 ms in player by finger, 67 to 101 ms from its start, 7 stacks
    5x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x notices: Lives.changed < Lives.$r8$lambda$SMmV8rgmOG2R-EI04dCF90Kqua4 < Lives$$ExternalSyntheticLambda3.invoke (in RectManager.boundingRectInRoot)
    1x compose: SearchPartsKt.SourceMarks-uFdPcIQ < UnifiedPickRowsKt.MarkedCard-rAjV9yQ < UnifiedPickRowsKt.MixesRow_0vH8DBg$lambda$2$4 (in AbstractList.listIterator)
  40 ms in player close, at 69 to 83 % of its way, 8 stacks
    6x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: PlateauKt.Plateau_TWEBen0$lambda$12 < PlateauKt.access$Plateau_TWEBen0$lambda$12 < PlateauKt$Plateau$5$1.invokeSuspend$tick (in GlobalSnapshot.$r8$lambda$2aF9H59r7q_IUG7c6Is4lI6yYac)
    1x compose: FrameKt.PageFrame_24LpK50$lambda$13$1$1$1$0$0 < FrameKt.$r8$lambda$fUPwcQfKOOKFrj4dt44O6kdKPyk < FrameKt$$ExternalSyntheticLambda48.invoke (in GapComposer.end)
  40 ms in player close, at 36 to 61 % of its way, 9 stacks
    7x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: DisplayEventReceiver.nativeScheduleVsync < DisplayEventReceiver.scheduleVsync < Choreographer.scheduleVsyncLocked (in DisplayEventReceiver.nativeScheduleVsync)
    1x compose: BrowseItem.equals < UnifiedPickRowsKt.MarkedRail-aoAMqTM < UnifiedHomeKt.rememberUnifiedRows$parts$lambda$23$0 (in EmptyList.equals)
  38 ms in player close, at 99 to 100 % of its way, 5 stacks
    4x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: LyricsViewKt.clock$lambda$4$0 < LyricsViewKt.$r8$lambda$VZVydvfIEW267HPs81UmIP0aPn4 < LyricsViewKt$$ExternalSyntheticLambda25.invoke (in MutableScatterSet.initializeMetadata)
  275 ms 1034253 ms after player close, 48 stacks
    42x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    1x draw: PagesKt.$r8$lambda$pcCDr96vRyxsLCClpebv8wwtyMc < PagesKt$$ExternalSyntheticLambda21.invoke (in BaseRecordingCanvas.nDrawText)
    1x draw: PartsKt.PageDots$lambda$0$0 < PartsKt.$r8$lambda$UXbxHYigGtcExoglsceK686j250 < PartsKt$$ExternalSyntheticLambda50.invoke (in PartsKt.PageDots$lambda$0$0)
    1x draw: BaseRecordingCanvas.nDrawText < BaseRecordingCanvas.drawText < TextAndroidCanvas.drawText (in BaseRecordingCanvas.nDrawText)
  212 ms 37957 ms after player close, 63 stacks
    62x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x compose: BottomBarKt.BottomBar < BottomBarKt.$r8$lambda$mAzQFifb7MAF3tTH2qlAaETQYS4 < BottomBarKt$$ExternalSyntheticLambda17.invoke (in GapComposer.updateCachedValue)
  159 ms 38592 ms after player close, 47 stacks
    45x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: MessageHeap.siftDown < MessageHeap.remove < MessageHeap.removeMessage (in MessageHeap.siftDown)
    1x apply: AndroidComposeView.clearChildInvalidObservations < AndroidComposeView.onEndApplyChanges < UiApplier.onEndChanges (in AndroidComposeView.clearChildInvalidObservations)
  231 ms in player held ready, 0 to 47 ms from its start, 64 stacks
    51x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    11x apply: HardwareRenderer.nDetachSurfaceTexture < HardwareRenderer.detachSurfaceTexture < TextureLayer.detachSurfaceTexture (in HardwareRenderer.nDetachSurfaceTexture)
    1x other: UniffiLib.ffi_siren_ffi_rustbuffer_alloc < RustBuffer$Companion.alloc-VKZWuLQ$next < FfiConverterString.lower (in Memory.<init>)
    1x compose: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.uniffi_siren_ffi_fn_func_ytm_art_video (in Thread.currentCarrierThread)
  44 ms in player held ready, 1 to 46 ms from its start, 10 stacks
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x compose: VideoLook.of < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$128$4$IncomingPart < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$128$4$104 (in VideoLook.of)
  40 ms in player held ready, 51 to 92 ms from its start, 9 stacks
    3x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x input: PlayerScreenKt$PlayerScreen$17$PanePart$4$1$1.invokeSuspend (in PlayerScreenKt$PlayerScreen$17$PanePart$4$1$1.invokeSuspend)
    1x compose: PlayerScreenKt.PlayerScreen$lambda$121$PanePart < PlayerScreenKt.PlayerScreen$lambda$121$129 < PlayerScreenKt.$r8$lambda$-b_VF9eU3atu5GjD1csyo4ymGHY (in LaunchedEffectImpl.fold)
    1x compose: PagesKt.Pages$lambda$5 < PagesKt.$r8$lambda$kWv8r2O9CiBqqZgwnOs8ns6-aig < PagesKt$$ExternalSyntheticLambda32.invoke (in SnapshotMutableStateImpl.getValue)
  329 ms in lyrics close, at 94 to 100 % of its way, 64 stacks
    64x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  104 ms in lyrics close, at 0 to 80 % of its way, 19 stacks
    18x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: DisplayManagerGlobal$DisplayListenerDelegate.handleDisplayEventInner < DisplayManagerGlobal$DisplayListenerDelegate.handleDisplayEventsInner < DisplayManagerGlobal$DisplayListenerDelegate.lambda$sendDisplayEvents$0 (in DisplayManagerGlobal$DisplayListenerDelegate.handleDisplayEventInner)
  66 ms in lyrics close, at 100 to 100 % of its way, 11 stacks
    11x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  68 ms 1601 ms after lyrics close, 12 stacks
    11x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x coroutine: YtmHome.rememberFeed$none < YtmHome.access$rememberFeed$none < YtmHome$rememberFeed$2$1.invokeSuspend (in ConcurrentHashMap.get)
  128 ms 3719 ms after page.wash, 37 stacks
    37x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  117 ms 46 ms after page.wash, 33 stacks
    29x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x compose: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.uniffi_siren_ffi_fn_func_ytm_art_video (in ConcurrentHashMap.putVal)
    1x compose: YtmHome.rememberFeed$next < YtmHome.rememberHomeFeed$next < UnifiedHomeKt.rememberUnifiedRows (in Linux.access)
    1x compose: TileGrowKt.rememberTile-uFdPcIQ < HomeKt.$r8$lambda$P1ueVyY7H1JMDktykOeJ5I2LSOA < HomeKt$$ExternalSyntheticLambda24.invoke (in GapComposer.consume)
  51 ms 578 ms after page.wash, 6 stacks
    5x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
  45 ms in page out of its tile, at 0 to 24 % of its way, 11 stacks
    11x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  39 ms in page out of its tile, at 0 to 19 % of its way, 9 stacks
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x other: Choreographer$FrameData.setInCallback < Choreographer$CallbackRecord.run < Choreographer.doCallbacks (in Choreographer$FrameData.setInCallback)
  278 ms 489893 ms after player held ready, 38 stacks
    32x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    2x draw: GlassKt.glass_rkOuzME$lambda$3$0 < GlassKt.$r8$lambda$ylolYJdHPVgzTW8wnJTV2Bzdz_8 < GlassKt$$ExternalSyntheticLambda3.invoke (in BaseRecordingCanvas.nDrawText)
    1x compose: AppShellKt.Shell < AppShellKt.$r8$lambda$lmZsBZAVko3stpF1sC-ryD54JSQ < AppShellKt$$ExternalSyntheticLambda30.invoke (in AppShellKt.Shell)
    1x compose: BottomBarKt.rememberBarFold < PagesKt.$r8$lambda$kWv8r2O9CiBqqZgwnOs8ns6-aig < PagesKt$$ExternalSyntheticLambda32.invoke (in AnimateAsStateKt.animateFloatAsState)
  215 ms 2780 ms after player held ready, 64 stacks
    64x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  165 ms 365 ms after player held ready, 47 stacks
    42x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    1x compose: PlayerScreenKt.PlayerScreen$lambda$121$PanePart$128$4$StagePart < PlayerScreenKt.PlayerScreen$lambda$121$PanePart$128$4$92 < PlayerScreenKt.$r8$lambda$hk_dsZeeoYvvtsmqhJN_PGYwazg (in Modifier$Element.all)
    1x compose: UnifiedHomeKt.UnifiedHomePage < BrowseHostKt.BrowseHost_nQjU3JI$lambda$10$17$6$0$0$0$1 < BrowseHostKt.$r8$lambda$Ggs6hHPs9JDPUm7jI6E124CryRs (in RecomposeScopeImpl.end)
  86 ms 677 ms after page out of its tile, 19 stacks
    11x compose: BalancedTextWrappingKt.balancedTextLineBreaks < BalancedTextWrappingKt.appendWrappedParagraph < BalancedTextWrappingKt.wrapTextWithBalancedLineBreaks (in Paint.nGetRunCharacterAdvance)
    1x other: N.VJJJ < ExternalBeginFrameSourceAndroid.doFrame < Choreographer$CallbackRecord.run (in N.VJJJ)
    1x coroutine: UniffiLib.uniffi_siren_ffi_fn_method_playbrain_watch_spotify < PlayBrain.watchSpotify < PlayRouter.watch (in UniffiLib.uniffi_siren_ffi_fn_method_playbrain_watch_spotify)
    1x coroutine: UniffiLib.ffi_siren_ffi_rustbuffer_alloc < RustBuffer$Companion.alloc-VKZWuLQ$next < FfiConverterString.lower (in Native.getLong)
  82 ms 581 ms after page out of its tile, 13 stacks
    3x waits for work: MessageQueue.nativePollOnce < MessageQueue.nextDeliQueue < MessageQueue.next (in MessageQueue.nativePollOnce)
    2x other: LocalVoice$Wifi.keep < SirenApp$losslessOf$7.invoke < PhoneLossless.sounds (in BinderProxy.transactNative)
    1x other: RustBuffer.<init> < RustBuffer$ByValue.<init> < UniffiLib.uniffi_siren_ffi_fn_method_motionfile_album_of (in Native.setMemory)
    1x other: LocalFocus.request < PhoneLossless.sounds < PhoneLossless.heard (in BinderProxy.transactNative)
  54 ms 563 ms after page out of its tile, 10 stacks
    2x other: LocalVoice$Wifi.keep < SirenApp$losslessOf$7.invoke < PhoneLossless.sounds (in BinderProxy.transactNative)
    1x other: FfiConverterString.write < FfiConverterTypeAbout.write < FfiConverter.lowerIntoRustBuffer (in Memory.memmove)
    1x other: CanvasStore.fileOf < CanvasStore.known < CanvasStore.follow (in UnixFileSystem.getBooleanAttributes0)
    1x other: CanvasStore.publish-CsrO4BI < CanvasStore.follow < SirenApp$onCreate$132$1.emit (in Class.isAssignableFrom)
  116 ms 3928 ms after page into its tile, 31 stacks
    31x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  48 ms 3765 ms after page into its tile, 9 stacks
    5x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    2x coroutine: SearchPen$Comes$2$1$1.invokeSuspend (in AccessibilityDelegateCompat$AccessibilityDelegateAdapter.sendAccessibilityEvent)
    1x other: Os.getuid < Process.myUid < AppCompatCallbacks.reportChange (in Linux.getuid)
    1x other: ContextImpl.getSystemService < ContextThemeWrapper.getSystemService < Activity.getSystemService (in ContextImpl.getSystemService)
  47 ms 3840 ms after page into its tile, 11 stacks
    11x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
  274 ms 767815 ms after "player standing, face off" came, 59 stacks
    47x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    3x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x draw: GlassKt.glass_rkOuzME$lambda$3$0 < GlassKt.$r8$lambda$ylolYJdHPVgzTW8wnJTV2Bzdz_8 < GlassKt$$ExternalSyntheticLambda3.invoke (in BlurVisualEffect.setDelegate$haze_root_haze_blur)
    1x draw: TileNode.draw < PagesKt.$r8$lambda$pcCDr96vRyxsLCClpebv8wwtyMc < PagesKt$$ExternalSyntheticLambda21.invoke (in RecordingCanvas.obtain)
  134 ms 275 ms after "player standing, face off" came, 23 stacks
    9x draw: Blur.downscale < Blur.soft < Mirror.background (in BaseCanvas.nDrawBitmap)
    4x coroutine: Blur.downscale < Blur.soft < Mirror.background (in BaseCanvas.nDrawBitmap)
    1x draw: Blur.boxV < Blur.box3 < Blur.soft (in Blur.boxV)
    1x draw: Blur.soft < Mirror.background < Stage.immBg (in Bitmap.nativeGetPixels)
  126 ms 128 ms after "player standing, face off" came, 23 stacks
    21x other: SongOut.play$next < SongOut.play$next$default < SongVoice.start (in AudioTrack.native_start)
    1x other: BinderProxy.transactNative < BinderProxy.transact < IActivityManager$Stub$Proxy.startService (in BinderProxy.transactNative)
    1x other: LocalFocus.request < LocalPlayback$Phone.requestFocus < uniffiCallbackInterfacePlayShell$requestFocus.$r8$lambda$gZgwon8tUxtLnPYIck_87Z8elpg (in BinderProxy.transactNative)
  39 ms in page into its tile, at 100 to 100 % of its way, 9 stacks
    8x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    1x input: InputEventReceiver.nativeFinishInputEvent < InputEventReceiver.finishInputEvent < ViewRootImpl.finishInputEvent (in InputEventReceiver.nativeFinishInputEvent)
  34 ms in page into its tile, at 0 to 16 % of its way, 6 stacks
    6x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 1.9, 57.4, 2470.1
  stage: 0.2, 30.1, 277.0
  root.compose: 0.4, 10.0, 216.7
  page.compose: 0.4, 18.1, 188.4
  Lyrics.measure: 0.4, 15.7, 125.1
  Lyrics.drawRow: 0.1, 2.9, 58.9
  Lyrics.drawVertices: 0.0, 1.9, 23.8
  lyrics.page: 0.1, 4.9, 21.6
  stage.mirror: 0.1, 3.0, 21.5
  video.mirror: 0.0, 0.3, 15.1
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
player standing, face off: 15398 frames, mean 15.7 ms (ui 1.5, render 5.6, gpu 5.3), late 3.3 %, late with a hidden web page at work 87
lyrics page: 9687 frames, mean 17.9 ms (ui 1.6, render 7.2, gpu 4.3), late 4.6 %
lyrics drawing: captions drawn 6077 (reading the clock 5947), line layers now 0, lines rasterized 360 (427.5 MB)
lyrics rasters: 0.08 lines / s, evicted before drawn 6; poured backgrounds blurred 102, 4 of them while drawing
after lyrics seeks: 3 seeks, 348 frames in the second after, late 8, over 50 ms 0, worst 34.5 ms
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
further ahead: 17 of 17 songs' mirrors on the phone, 21 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 153 ms, film 1675 ms, 4366 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 67 ms, film 1043 ms, 3503 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 100 ms, film 2455 ms, 4652 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 176 frames
ok the player grew over 55 frames
info largest move of the pane in one frame 840dp
info music bar 850–914dp → 850–914dp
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
Canvas: clip 1080x1920, shown 0.95
picture: shots/r2_cover.jpg
mirror seams: top: across 0.8, around 0.4, mirror texture 13.2; bottom: across 0.6, around 0.5, mirror texture 23.0; left: at the window's border; right: at the window's border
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
playing: true, position 2 s of 220 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 21 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 87, file true, key true, newer one waits false
  started again 0, rests 3, ready after 1757 ms, after a rest 1730 ms
  listed: devices 2, of its name 1, usable 1 (Speaker)
  quality FLAC 24 bit 44.1 kHz, said lossless 24 bit
  sound: 44100 Hz, 26 s came, breaks 0, told 1316 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is 169 ms from what is heard
  controls: pause ok 29 ms, play ok 8 ms, pause ok 30 ms, pause ok 25 ms, play ok 82 ms, pause ok 26 ms, play ok 76 ms, pause ok 18 ms, play ok 86 ms, pause ok 31 ms; others: seek 08:40:29, song 08:40:29, song 08:49:17; can pause seek seek_forward seek_backward skip_next add_to_queue shuffle set_repeat; its volume 100
Connect (last 10): -4963s answer no session | -4433s answer this phone playing=true | -4429s answer this phone playing=false | -1108s answer no session
media keys and session (last 10): -4961s connected io.github.ihaival.siren.next | -4961s connected io.github.ihaival.siren.next | -4961s connected com.samsung.wearable.watch7plugin | -4927s connected com.samsung.wearable.watch7plugin | -3383s session pause from io.github.ihaival.siren.next | -1934s session pause from io.github.ihaival.siren.next
output switching: 2 system routes (speaker, bluetooth); plays to bluetooth
output picks (last 10): none
signal path:
  song: spotify, FLAC 44.1 kHz 24 bit 0 kbps
  came in: 44100 Hz float, 2 ch
  played by: core, handed over at 44100 Hz
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 7 of 15, -23.999998 dB
  Siren: untouched
  wired lossless: off
  Android opened: 48000 Hz 24, 2 ch
  phone's general output: 48000 Hz
  goes to: bluetooth, AAC (예상)
  without the mixer: nothing
  wired: nothing connected
```

### INFO · playback · unified mode
```
play order: spotify > ytm > local
app queue: off
looked for on another source (last 10): 
  -2s 'ポップス (Prod. n-buna from ヨルシカ)' (spotify) on local: not there
  -2s 'ポップス (Prod. n-buna from ヨルシカ)' (spotify) on local: not there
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
Spotify answers (last 20): -4963s no session playing=null -> no session: paused | -4433s this phone playing=true 238.9s -> merged | -4429s this phone playing=false 0.0s -> merged | -1116s this phone playing=false 19.0s -> merged | -1108s no session playing=null -> no session: paused | -1023s no session playing=null -> no session: paused | -977s no session playing=null -> no session: paused | -29s no session playing=null -> no session: paused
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
today: 102 requests, 36 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/1XpDYCrUJnvCo9Ez6yeMWh/top-tracks
today by kind:
  25  GET /me/player
  16  GET /me/player/devices
  14  GET /me/player/queue
  7  PUT /me/player/play
  7  GET /me/following
  6  GET /me/top/tracks
  6  GET /me/top/artists
  5  GET /me/player/recently-played
  4  GET /me/playlists
  4  PUT /me/player
  3  GET /me/albums
  2  GET /playlists/*
  1  GET /me
  1  GET /tracks/*
  1  GET /search
this run by kind:
  9  GET /me/player/devices
  8  GET /me/player
  6  GET /me/player/queue
  4  GET /me/following
  4  GET /me/player/recently-played
  4  PUT /me/player/play
  3  GET /me/top/artists
  3  GET /me/top/tracks
  2  GET /me/albums
  2  GET /me/playlists
  2  GET /playlists/*
  2  PUT /me/player
  1  GET /search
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
sections: HomeShortsSectionData: Album×7, Playlist inspiredby-mix×1, Playlist artistsets×1; HomeGenericSectionData: Playlist topic-mix×1, Album×6, Playlist format-shows-shuffle×1, Playlist release-radar×1; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Album×9; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Album×3, Playlist inspiredby-mix×1, Artist×3, Playlist editorial×3; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist format-shows-shuffle×1, Album×3, Playlist editorial×2, Artist×2; HomeGenericSectionData: Album×9; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EV, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EV, artist-mix-reader 37i9dQZF1EI
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist release-radar×1, Playlist discover-weekly×1; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, release-radar 37i9dQZEVXb, discover-weekly 37i9dQZEVXc
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 425 with a clip, 1131 none
last question: ok none ()
last skipped: no Spotify song for this song
clip player: opens 12, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 11 banded / 425 judged
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  0qniD6tjpPcGN9imRrBWLg: top 44 / bottom 44 of 359 rows, 33 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 33/33]
  75Yz67wlMsVyXTP3SlS2D9: top 78 / bottom 78 of 359 rows, 31 frames, edge wobble 12, asym 0.0% [asked 202x360, got 202x359, read 31/31]
  4oE7MyJhqSD3BaHRpNs8Nl: top 40 / bottom 67 of 359 rows, 32 frames, edge wobble 0, asym 7.5% [asked 202x360, got 202x359, read 32/32]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  4pF1O7IU0GBh2lz14O6UE3: top 93 / bottom 93 of 358 rows, 32 frames, edge wobble 0, asym 0.0% [asked 165x360, got 165x358, read 32/32]
  7pTwW5yCKRx6OkByY53jbz: top 30 / bottom 30 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  2VrJMuLt2m9HbifGrKWHqk: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  2CWOMDYFK4Ef3867nEhnVM: none (25 frames) [asked 165x360, got 165x358, read 25/25]
  38dshpsYpjnzQBUqzsrAcP: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  5XDs31nS6TjhVbAOdnJDpu: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  03By6gD02qhtvIQiK8KidK: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3u00vAhcIEuTbjbmKwHWfI: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3O8cUTgeU37uII7wZotxLp: none (19 frames) [asked 202x360, got 202x359, read 19/19]
  53eIFP8hQeRf2iGK2i54kE: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  0RILico3Gbl5jxSNg3zLrJ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3znPiywA0q1VK2jgAZFDoI: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  0scgTi9DSWrrKwyXDIn49n: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  2XNMG5FlJvFSnn6PiHnvjk: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0MGLjahQGLLVCNRw7bWPE8: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  2uq5eMJ0mXZzjGRuFpSRZ7: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  4RGo52porovSt3sOhx05Lo: none (23 frames) [asked 202x360, got 202x359, read 23/23]
  53ebRTyzbggMTx8bxp6IOk: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  6dv0pc1669i3zk5GrWf1T7: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  2E43WFS4rRc09za2r2GmZl: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  4gRhqGa6ejfE72LBbuyJuY: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  339ClrzKvO3L5GHld8RFBO: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  33J9AZLdxajATa0XBuPuxR: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0czRI0qwOQDe1tIIrsvkaK: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3iUAj0NxZoyN0WD5D7BVVD: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  5142cdnzFNkApwEGDpmjiR: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0s96Y4iLjNgEJBjlEZLBNu: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5F2AuFzEiuAQD0JVNjVJQz: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  4pXqUELqAFyjlU2vx3BHRR: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  0eO2zq5fjPt41BreFmiIKw: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3VN3DWKlu5qaZTTHTMSVeE: none (31 frames) [asked 202x360, got 202x359, read 31/31]
canvas place: cover 50 %, main 0 %
stage changes:
  xhGaCddig8k: dissolve
  -_3efa5rC00: dissolve
  cgVFGJGFSrE: dissolve
  cgVFGJGFSrE: plain (first song)
  7oH6bWi6cLE: dissolve
  cgVFGJGFSrE: slide
  3puQsyxs4ZCgCzt8GQHpNW: plain (player shut)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  3hYBN5bDx11vbWt5Vft2ZC: plain (first song)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 25 / 50 / 75 %
clip changes:
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 221 ms at 6 ms
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 601 ms at 1 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  3hYBN5bDx11vbWt5Vft2ZC: no slide, came in as still, first frame still, clip's first picture 702 ms at 1 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  3hYBN5bDx11vbWt5Vft2ZC: no slide, came in as still, first frame still, clip's first picture 655 ms at 3 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as cover, first frame cover, clip's first picture 380 ms at 7 ms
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
seen 34 places (front spotify:album), app heard 20 songs, history asked 0 min ago, played since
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
song playing: Jeremy Quartus, n-buna — ポップス (Prod. n-buna from ヨルシカ) (SPOTIFY); stores in turn kr, us, jp; answer from jp
  apple motion: no album, album: no album with the same artist and name (12 results)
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
web player token: token read, ends in 67275 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 13 albums with a moving cover, 91 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 3 albums with notes, 4 without; language ko; last skip: album: written down as none
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 221 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 110 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 34 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 180 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 68 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 62 ms (1032 KB/s, 8 times what it needs); past 1 MB: 524288 bytes in 379 ms (1350 KB/s, 11 times what it needs); three quarters in: HTTP 403 after 214 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 425 ms (1204 KB/s, 18 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 181 ms (2828 KB/s, 20 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 118 ms (542 KB/s, 4 times what it needs); past 1 MB: 524288 bytes in 108 ms (4740 KB/s, 39 times what it needs); three quarters in: 65536 bytes in 50 ms (1280 KB/s, 10 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 27 ms (2370 KB/s, 19 times what it needs); past 1 MB: 524288 bytes in 59 ms (8677 KB/s, 71 times what it needs); three quarters in: 65536 bytes in 60 ms (1066 KB/s, 8 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.qti.avc.decoder
c2.qti.vp9.decoder
```

### INFO · youtube music · video picture: in the player
```
-2546s 720p H.264 748x720 30fps, 362kbps, 10 MB, ANDROID_VR 1.65.10, first picture after 1506 ms at 7533 ms, 11 pictures shown, 66 skipped, behind 0 times
-2535s 720p H.264 1280x720 30fps, 208kbps, 7 MB, ANDROID_VR 1.65.10, first picture after 450 ms at 867 ms, 287 pictures shown, 26 skipped, behind 0 times
-2521s 720p H.264 1280x720 30fps, 208kbps, 7 MB, ANDROID_VR 1.65.10, first picture after 222 ms at 10877 ms, 422 pictures shown, 7 skipped, behind 0 times
```

### PASS · youtube music · signed-in player (InnerTubeX)
```
songs: asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
PO tokens: minted 20
```

### WARN · youtube music · YouTube Music answers
```
youtube sign-in: taken by YouTube, renewed 0
  browse a page: HTTP 404, account not told, 1 KB, no parts, greyed 0, 127 ms
  browse a page: HTTP 200, account taken, 124 KB, sectionList 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicTwoRowItem 21 thumbnail 21 musicThumbnail 22 menu 21 menuNavigationItem 75 menuServiceItem 22 notificationText 22 toggleMenuServiceItem 42 musicItemThumbnailOverlay 11 musicPlayButton 11, greyed 0, 228 ms
  browse a page: HTTP 200, account taken, 183 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicCarouselShelf 4 musicCarouselShelfBasicHeader 4 musicTwoRowItem 28 thumbnail 28 musicThumbnail 29 menu 29 menuNavigationItem 103 menuServiceItem 36 notificationText 36 toggleMenuServiceItem 58 musicItemThumbnailOverlay 18 (+8 kinds), greyed 0, 280 ms
  browse a page: HTTP 200, account taken, 93 KB, twoColumnBrowseResults 1 sectionList 2 musicShelf 1 musicResponsiveListItem 1 musicResponsiveListItemFlexColumn 3 notificationAction 1 musicShelfDivider 1 musicCarouselShelf 1 musicCarouselShelfBasicHeader 1 musicTwoRowItem 10 thumbnail 10 musicThumbnail 13 menu 11 menuNavigationItem 55 (+9 kinds), greyed 1, 362 ms
  next: HTTP 200, account taken, 38 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideo 3 menu 3 menuNavigationItem 12 menuServiceItem 15 notificationText 9 toggleMenuServiceItem 7 toggleButton 1 musicQueueHeader 1 (+9 kinds), greyed 0, 600 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 129 ms
  browse FEmusic_new_releases: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 109 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 107 ms
  browse FEmusic_explore: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 123 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 112 ms
  browse FEmusic_home: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 161 ms
  browse FEmusic_charts: HTTP 200, account taken, 2 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 itemSection 1 message 1 button 1, greyed 0, 112 ms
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
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'NightcoreXMaxi' / '프로필 • @nightcorexmaxi6809' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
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
  'NightcoreXMaxi' / '프로필 • @nightcorexmaxi6809' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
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
-4387s album pages for 'il vento d'oro': 3 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 26 rows, 26 to play ['il vento d'oro' by 'Yugo Kanno' 0s; 'alba' by 'Yugo Kanno' 0s; 'crepuscolo' by 'Yugo Kanno' 0s] | 'Jojo's Bizarre Adventure - Golden Wi' 3 rows, 3 to play ['Il Vento d'Oro (From "Jojo's' by 'Catch My Soul 및 ' 0s; 'Nella Cerniera (From "Jojo's' by 'Catch My Soul 및 ' 0s; 'Pace (From "Jojo's Bizarre A' by 'Catch My Soul 및 ' 0s] | 'JOJO'S BIZARRE ADVENTURE -Diamond is' 23 rows, 23 to play ['ダイヤモンドは砕けない～メインテーマ～ - Diamon' by 'Yugo Kanno' 0s; '平和な町角 - Heiwana Machikado' by 'Yugo Kanno' 0s; '現れた星屑の男 - Arawareta Hoshikuz' by 'Yugo Kanno' 0s]
-4387s want 'il vento d'oro' / 'Yugo Kanno' 295s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (vol.1': took SONG 'il vento d'oro' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4386s list #4 of 45 stands in (dir 0, found out now)
-4385s album pages for 'BLOODY STREAM': 3 albums answered, opened 'BLOODY STREAM' 2 rows, 2 to play ['BLOODY STREAM' by 'Coda' 0s; 'BLOODY STREAM (instrumental)' by 'Coda' 0s] | 'BLOODY STREAM(カラオケ)[原曲歌手:Coda]' 1 rows, 1 to play ['BLOODY STREAM(カラオケ)[原曲歌手:Cod' by '歌っちゃ王' 0s] | 'BLOODY STREAM(ガイド無しカラオケ)[原曲歌手:Coda]' 11 rows, 11 to play ['BLOODY STREAM (原曲歌手:Coda)' by '歌っちゃ王' 0s; 'BLOODY STREAM +1Key(原曲歌手:Cod' by '歌っちゃ王' 0s; 'BLOODY STREAM +2Key(原曲歌手:Cod' by '歌っちゃ王' 0s]
-4385s want 'BLOODY STREAM' / 'Coda' 261s on 'BLOODY STREAM': took SONG 'BLOODY STREAM' by 'Coda' 0s on 'BLOODY STREAM' (from its album's page)
-4384s list #4 of 45 stands in (dir 0, found out now)
-4384s album pages for '裏切り者のレクイエム - Diavolo Ver.': 2 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 28 rows, 28 to play ['裏切り者のレクイエム Diavolo Ver. - Ur' by 'Yugo Kanno' 0s; 'profezia' by 'Yugo Kanno' 0s; 'diavolo' by 'Yugo Kanno' 0s] | '裏切り者のレクイエム' 3 rows, 3 to play ['裏切り者のレクイエム' by 'ハセガワダイスケ' 0s; '裏切り者のレクイエム- English Ver.-' by 'ハセガワダイスケ' 0s; '裏切り者のレクイエム (Instrumental)' by 'ハセガワダイスケ' 0s]
-4384s want '裏切り者のレクイエム - Diavolo Ver.' / 'Yugo Kanno' 224s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (Vol.3': took SONG '裏切り者のレクイエム Diavolo Ver. - Uragirimonono ' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4383s list #5 of 45 stands in (dir 0, found out now)
-4382s list #5 of 45 stands in (dir 0, found out now)
-4382s album pages for 'incursione': 2 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 26 rows, 26 to play ['meraviglia' by 'Yugo Kanno' 0s; 'coercizione' by 'Yugo Kanno' 0s; 'puro' by 'Yugo Kanno' 0s]
-4382s want 'incursione' / 'Yugo Kanno' 145s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (Vol.2': took SONG 'incursione' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4381s album pages for '裏切り者のレクイエム - Giorno Ver.': 1 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Golden Win' 28 rows, 28 to play ['裏切り者のレクイエム Diavolo Ver. - Ur' by 'Yugo Kanno' 0s; 'profezia' by 'Yugo Kanno' 0s; 'diavolo' by 'Yugo Kanno' 0s]
-4381s want '裏切り者のレクイエム - Giorno Ver.' / 'Yugo Kanno' 219s on 'ジョジョの奇妙な冒険 黄金の風 O.S.T (Vol.3': took SONG '裏切り者のレクイエム Giorno Ver. - Uragirimonono R' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Go' (from its album's page)
-4380s album pages for 'ジョジョ〜その血の運命': 4 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -The anthol' 8 rows, 8 to play ['ジョジョ〜その血の運命〜 Archetype Mix V' by 'HIROAKI TOMMY TO' 0s; 'Fire of Soul' by 'HIROAKI TOMMY TO' 0s; 'ゴォ!ウエストォォォッ!(GO WEST)' by 'HIROAKI TOMMY TO' 0s] | 'ジョジョ～その血の運命～(カラオケ)[原曲歌手:富永TOMMY弘明]' 1 rows, 1 to play ['ジョジョ～その血の運命～(カラオケ)[原曲歌手:富永TO' by '歌っちゃ王' 0s] | 'ジョジョ～その血の運命～(ガイド無しカラオケ)[原曲歌手:富永TOMMY' 11 rows, 11 to play ['ジョジョ～その血の運命～ (原曲歌手:富永TOMMY弘明' by '歌っちゃ王' 0s; 'ジョジョ～その血の運命～ +1Key(原曲歌手:富永TO' by '歌っちゃ王' 0s; 'ジョジョ～その血の運命～ +2Key(原曲歌手:富永TO' by '歌っちゃ王' 0s]
-4380s want 'ジョジョ〜その血の運命' / 'Hiroaki Tommy Tominaga' 262s on 'ジョジョ〜その血の運命': none of 22 rows [ALBUM 'JOJO SONO CHINO SADAME' by '' 0s; PODCAST_EPISODE 'Episode 15 - Jojo’s Bizarre Adventure, P' by '에피소드' 0s; SONG 'ジョジョ〜その血の運命〜 Archetype Mix Ver.' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'Fire of Soul' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'ゴォ!ウエストォォォッ!(GO WEST)' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG '未来への遺産-Jonathan's Ballad-' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'ジョジョ〜その血の運命〜 Archetype Mix Ver. ORIGINAL' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th'; SONG 'Fire of Soul ORIGINAL KARAOKE' by 'HIROAKI TOMMY TOMINAGA' 0s on 'JOJO'S BIZARRE ADVENTURE -Th']
-4377s list #4 of 45 stands in (dir 1, Spotify went on, found out now)
-4374s album pages for '高潔なる教皇': 1 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Stardust C' 23 rows, 23 to play ['旅立ち - Tabidachi' by 'Yugo Kanno' 0s; '紫の茨 - Murasakino Ibara' by 'Yugo Kanno' 0s; '銀のツイスト - Ginno Twist' by 'Yugo Kanno' 0s]
-4374s want '高潔なる教皇' / 'Yugo Kanno' 174s on 'ジョジョの奇妙な冒険 スターダストクルセイダース O.S': took SONG '高潔なる教皇 - Kouketsunaru Kyoukou' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -St' (from its album's page)
-4374s list #5 of 45 stands in (dir 0, found out now)
-4372s album pages for 'CRAZY NOISY BIZARRE TOWN': 2 albums answered, opened 'CRAZY NOISY BIZARRE TOWN' 4 rows, 4 to play ['CRAZY NOISY BIZARRE TOWN' by 'THE DU' 0s; 'CRAZY NOISY BIZARRE TOWN ～ED' by 'THE DU' 0s; 'CRAZY NOISY BIZARRE TOWN (IN' by 'THE DU' 0s]
-4372s want 'CRAZY NOISY BIZARRE TOWN' / 'THE DU' 186s on 'CRAZY NOISY BIZARRE TOWN': took SONG 'CRAZY NOISY BIZARRE TOWN' by 'THE DU' 0s on 'CRAZY NOISY BIZARRE TOWN' (from its album's page)
-4371s list #10 of 45 stands in (dir 0, found out now)
-4371s list #10 of 45 stands in (dir 0, found out now)
-4370s album pages for 'chase': 3 albums answered, opened 'chase' 4 rows, 4 to play ['chase' by 'batta' 0s; 'chase ～Acoustic Ver.～' by 'batta' 0s; 'chase (Instrumental)' by 'batta' 0s] | 'Bug's Bootleg II' 13 rows, 13 to play ['URBAN CROWS (2025.09.30 稲毛K'' by 'batta' 0s; '哀しみに唾を吐いて (2025.09.30 稲毛K's ' by 'batta' 0s; 'アフターライフ (2025.09.30 稲毛K's Dr' by 'batta' 0s] | 'Log (Live at Inage K's Dream, Chiba,' 8 rows, 8 to play ['Intro (Live at 稲毛K's Dream, ' by 'batta' 0s; '天気予報 (Live at 稲毛K's Dream, 千' by 'batta' 0s; 'ギビトゥミ (Live at 稲毛K's Dream, ' by 'batta' 0s]
-4370s want 'chase' / 'batta' 145s on 'chase': took SONG 'chase' by 'batta' 0s on 'chase' (from its album's page)
-4369s album pages for 'Great Days': 3 albums answered, opened 'Great Days' 3 rows, 3 to play ['Great Days' by 'Karen Aoki 및 Dai' 0s; 'Great Days -English Ver.-' by 'Karen Aoki 및 Dai' 0s; 'Great Days (Instrumental)' by 'Karen Aoki 및 Dai' 0s] | 'The Story of Karen Aoki - 10th Anniv' 16 rows, 16 to play ['Englishman In New York' by 'Karen Aoki' 0s; 'Sugar Cake' by 'Karen Aoki' 0s; 'Summertime' by 'Karen Aoki' 0s]
-4369s want 'Great Days' / 'Karen Aoki' 243s on 'Great Days': took SONG 'Great Days' by 'Karen Aoki 및 Daisuke Has' 0s on 'Great Days' (from its album's page)
-4366s album pages for 'YOU ARE MY WOMAN/アレックス・リード(Song by ハセガワダイスケ)': 2 albums answered, opened 'JOJO'S BIZARRE ADVENTURE -Diamond is' 23 rows, 23 to play ['ダイヤモンドは砕けない～メインテーマ～ - Diamon' by 'Yugo Kanno' 0s; '平和な町角 - Heiwana Machikado' by 'Yugo Kanno' 0s; '現れた星屑の男 - Arawareta Hoshikuz' by 'Yugo Kanno' 0s] | 'JOJO'S BIZARRE ADVENTURE -Diamond is' 25 rows, 25 to play ['ダイヤモンドは砕けない～スタンド発動～ - Diamon' by 'Yugo Kanno' 0s; '探求者 - Tankyusya' by 'Yugo Kanno' 0s; '友達!友達? - Tomodachi! Tomodach' by 'Yugo Kanno' 0s]
-4366s want 'YOU ARE MY WOMAN/アレックス・リード(Song by ハセガワダイスケ)' / 'Yugo Kanno' 84s on 'ジョジョの奇妙な冒険 ダイヤモンドは砕けない O.S.T': took SONG 'YOU ARE MY WOMAN/アレックス･リード(Song by ハセガワダ' by 'Yugo Kanno' 0s on 'JOJO'S BIZARRE ADVENTURE -Di' (from its album's page)
```

### PASS · youtube music · start times: last songs
```
-4989s warm-up: visitor id none 3 ms, InnerTubeX built 4 ms
-4420s video LEr8Z1tCSmk: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 4250 ms [visitor id 0 ms, InnerTubeX answered 1883 ms, range past 1 MB refused (HTTP 403 at 1024 KB, address for IPv4) 68 ms, InnerTubeX again for a token answered (WEB_CREATOR__po) 2253 ms, range past 1 MB came 44 ms]
-4420s video LEr8Z1tCSmk: player had the address after 4247 ms, ready to play 60 ms later
-4420s video RhN3PZCgjiY: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 458 ms [visitor id 0 ms, InnerTubeX answered 328 ms, range past 1 MB came 129 ms]
-4420s video RhN3PZCgjiY: player had the address after 459 ms, ready to play 11 ms later
-4398s video -_3efa5rC00: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 140) after 464 ms [visitor id 0 ms, InnerTubeX answered 350 ms, range past 1 MB came 113 ms]
-4398s video -_3efa5rC00: player had the address after 460 ms, ready to play 19 ms later
-4397s video fJZrmX9oWj4: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 140) after 858 ms [visitor id 0 ms, InnerTubeX answered 391 ms, range past 1 MB came 466 ms]
-4397s video fJZrmX9oWj4: player had the address after 858 ms, ready to play 12 ms later
-4376s video U0TXIXTzJEY: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 399 ms [visitor id 0 ms, InnerTubeX answered 350 ms, range past 1 MB came 49 ms]
-4376s video U0TXIXTzJEY: player had the address after 389 ms, ready to play 52 ms later
-4374s video uz9NT98_ulk: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 379 ms [visitor id 0 ms, InnerTubeX answered 327 ms, range past 1 MB came 52 ms]
-4373s video uz9NT98_ulk: player had the address after 378 ms, ready to play 52 ms later
-4370s video xhGaCddig8k: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 476 ms [visitor id 0 ms, InnerTubeX answered 342 ms, range past 1 MB came 134 ms]
-4370s video xhGaCddig8k: player had the address after 478 ms, ready to play 21 ms later
-4347s video -_3efa5rC00: player had the address after 0 ms, ready to play 156 ms later
-4347s video fJZrmX9oWj4: player had the address after 0 ms, ready to play 66 ms later
-4282s video KK-7kALqM3Q: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 536 ms [visitor id 0 ms, InnerTubeX answered 391 ms, range past 1 MB came 144 ms]
-4282s video KK-7kALqM3Q: player had the address after 538 ms, ready to play 15 ms later
-4145s video cgVFGJGFSrE: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 539 ms [visitor id 0 ms, InnerTubeX answered 403 ms, range past 1 MB came 135 ms]
-4145s video cgVFGJGFSrE: player had the address after 540 ms, ready to play 20 ms later
-3712s video 7oH6bWi6cLE: address from InnerTubeX WEB_CREATOR__po (signed in) (itag 251) after 1519 ms [visitor id 0 ms, InnerTubeX answered 728 ms, range past 1 MB came 790 ms]
-3711s video 7oH6bWi6cLE: player had the address after 1519 ms, ready to play 9 ms later
-2550s video cgVFGJGFSrE: player had the address after 0 ms, ready to play 122 ms later
-2550s video 7oH6bWi6cLE: player had the address after 0 ms, ready to play 157 ms later
```

### PASS · youtube music · ordinary YouTube: official audio of 'BLOODY STREAM'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 515 ms
- 'BLOODY STREAM' by 'Coda - Topic' 262s, official
- 'BLOODY STREAM (instrumental)' by 'Coda - Topic' 261s, official
- 'BLOODY STREAM (JOJO BIZARRE'S ADVENTURE)' by 'Tuuh - Topic' 93s, official
taken: hmpJqJLsR48 'BLOODY STREAM' by 'Coda - Topic' 262s, official
InnerTubeX with a token: itag 251 Opus 138kbps 48kHz, 4208229 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 171 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 56 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 107 ms; past 1 MB: HTTP 403
```

### WARN · youtube music · ordinary YouTube: official audio of '唱'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 10 official, 602 ms
- '【Ado】 Show（唱）' by 'Ado' 190s
- '【LIVE映像】唱  日本武道館 2023.8.30【Ado】' by 'Ado' 204s
- 'Ado - Show [가사/발음/해석]' by '지구의 가사집 [J-POP]' 190s
```

### PASS · youtube music · ordinary YouTube: official audio of 'Ditto'
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
search: 19 rows, 19 official, 737 ms
- 'Ditto' by 'NewJeans' 186s, official
- 'Ditto – 250 Remix' by 'NewJeans' 202s, official
- 'ETA' by 'NewJeans' 152s, official
taken: V6TEcoNUmc8 'Ditto' by 'NewJeans' 186s, official
InnerTubeX with a token: itag 251 Opus 148kbps 48kHz, 3203750 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 159 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 70 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 96 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · ordinary YouTube: a lyric video
```
signed in; songs asked with a token (without one YouTube refused them past 1 MB: probably no Premium)
InnerTubeX with a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_CREATOR__po (signed in)
InnerTubeX WEB_CREATOR__po (signed in) first range: 65536 bytes in 209 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 59 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 147 ms; past 1 MB: HTTP 403
```

### PASS · lyrics · now playing: what was found
```
Jeremy Quartus, n-buna - ポップス (Prod. n-buna from ヨルシカ)
source: YouTube · NetEase, 45 lines, synced true, word timing false, translated lines 43, pronunciation true, of it by machine 0 lines
credit lines: 2, first sung line at 16594 ms, made for a 220 s recording (song 220 s)
linked by hand: no
last lines: 178416ms 涙だけ出るんだわ | 181809ms 何もないよりずっとマシか | 185214ms けど随分フラットね
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyrics lookup times:
incursione: first 3.2 s, all 8.0 s
pain  /   Vaundy  ：MUSIC VIDEO: first 8.2 s, all 8.2 s
Vaundy pained: first 10.6 s, all 10.6 s
pain  /   Vaundy  ：MUSIC VIDEO: first 11.3 s, all 11.3 s
Vaundy pained: first 10.6 s, all 10.6 s
pain  /   Vaundy  ：MUSIC VIDEO: first 2.5 s, all 2.5 s (skipped past)
Vaundy pained: first 5.5 s, all 5.5 s
pain  /   Vaundy  ：MUSIC VIDEO: first 5.7 s, all 5.7 s
Theme of Stone Ocean: first 0.0 s, all 1.8 s (skipped past)
Dummy: first 1.9 s, all 10.7 s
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
Jeremy Quartus, n-buna - ポップス (Prod. n-buna from ヨルシカ)
NetEase: 3
QQ Music: 8
Genius: 1
best: NetEase · JQ n-buna - ポップス (Prod. n-buna from ヨルシカ) (220 s, synced null)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (92 ms)
lyrics-api.binimum.org 200, 1 results (371 ms)
```

### INFO · lyric video reading · recent readings
```
12-28 10:02 · auto · TiDE - Ryuko · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
12-28 08:51 · auto · nmnm - Vaundy「 極楽浄土 」 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-28 08:51 · auto · STOP!海賊版 - 【公式】漫画×Vaundy「ありがとう」 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 4.1, around 2.2, mirror texture 16.8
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
mirror seams: top: across 0.9, around 0.5, mirror texture 14.5; bottom: across 0.7, around 0.6, mirror texture 26.5; left: at the window's border; right: at the window's border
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
mirror seams: top: across 0.3, around 0.3, mirror texture 11.4; bottom: across 0.5, around 0.5, mirror texture 29.8; left: across 0.0, around 0.3, mirror texture 0.0; right: at the window's border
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
mirror seams: top: across 0.3, around 0.3, mirror texture 4.2; bottom: across 0.6, around 0.6, mirror texture 28.8; left: across 0.3, around 0.3, mirror texture 22.4; right: across 0.6, around 0.6, mirror texture 22.2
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
mirror seams: top: across 0.1, around 0.2, mirror texture 1.2; bottom: across 1.5, around 1.4, mirror texture 48.1; left: across 0.0, around 0.5, mirror texture 0.0; right: at the window's border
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
mirror seams: top: across 0.8, around 0.4, mirror texture 14.5; bottom: across 0.7, around 0.6, mirror texture 26.2; left: at the window's border; right: at the window's border
```

### PASS · transitions · 6. folded: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,706.0,383.1,926.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 391x600 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,600.4
cover: 21.4,0.0,369.8,348.4
plateau: 8.0,348.4,383.1,578.4
sheet: -414.2,-435.5,805.3,783.9
Canvas: clip 1080x1920, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 0.3, around 0.4, mirror texture 21.7; right: across 0.6, around 0.6, mirror texture 22.5
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x600 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,600.4
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,348.4,383.1,578.4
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
mirror seams: top: across 0.9, around 0.5, mirror texture 14.5; bottom: across 0.7, around 0.6, mirror texture 26.5; left: at the window's border; right: at the window's border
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
