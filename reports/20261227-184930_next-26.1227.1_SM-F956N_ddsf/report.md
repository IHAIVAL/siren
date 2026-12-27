# Siren Next self test 26.1227.1 · SM-F956N
2026-12-27 18:46:20 GMT+09:00, 186 s

**0 fail · 4 warn · 62 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1227.1 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 1 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-27 18:38:54 other (system) |  |
| INFO | device | speed | slow frames 10.8% of 176, frame ms p50 8.0 / p95 40.5 / p99 68.0 (120 Hz) · start: first frame 110.81 s, home row 111.29 s, fresh row 111.33 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 2 photo crops of 1 photos (1.3 MB), 0 songs, 2 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - |  |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 209 ms, film 3262 ms, 4623 KB, 1080x970, c2.qti.avc.encoder | 7141 |
| PASS | player | song share film: the playing song with its clip | 1080x1920 -> 1080x1920, 14672 ms long, picture 106 ms, film 2328 ms, 11907 KB, c2.qti.avc.encoder | 2435 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 174 frames · ok the player grew over 53 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | Spotify Connect (Speaker), up next 20 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 19 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 3 |  |
| INFO | playback | Siren on the watch | inside: build 216, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| WARN | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/506b (playing), Computer/f193, Computer/c48b |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 337 today (39 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 271 |
| PASS | spotify | player state (/me/player) | answered | 271 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 540 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 207 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1221 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 22, played again 0, put forward 25 | 710 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 424 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 190 ms, open in 313 ms, 29 s long | 503 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 107 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.7 meanErr=323ms snaps=155 |  |
| PASS | spotify | home recent | seen 33 places (front spotify:album), app heard 20 songs, history asked 5 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 57 ms, songs 41 ms, page 846 ms, web motion 268 ms, photo 94 ms) | 3807 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no album with the same artist and name (50 results); web: no album id; kept 11 | 2532 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 3 | 2582 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1065 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 760 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 38 ms (13473 KB/s, 111 times what it needs) | 894 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| WARN | youtube music | up-next: songs with their videos | signed in: 3 songs, 0 with a video, 0 with a table of its parts (at most 0 parts) | 600 |
| SKIP | youtube music | signed-in player (InnerTubeX) | signed in; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| WARN | youtube music | search answer: rows as they came | signed in: 0 song rows of 'BLOODY STREAM Coda'; last search: top ARTIST, songs 3, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [] | 2859 |
| PASS | youtube music | fallback mode: last stand-ins | 2 events |  |
| PASS | youtube music | start times: last songs | 1 events |  |
| PASS | lyrics | now playing: what was found | Tistory · LyricsPlus (Apple): 85 lines synced, 85 translated |  |
| PASS | lyrics | providers: the playing song | 5 providers, 47 candidates | 1570 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 506 |
| WARN | lyric video reading | recent readings | last: waits for charging (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 36 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 15 lyric videos | 934 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1783 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 585 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 76 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2548 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 611 |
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
| PASS | transitions | 6. folded | 959x391dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 6. folded: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 1080x1920, shown 1.00 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1227.1 (code 216, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 90 KB, now_playing_widget 1 KB, AwOriginVisitLoggerPrefs 1 KB
same songs written down: 19 pairs
on-device sound (core): nothing played yet
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 391x960dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: Wi-Fi
playing: King Gnu - AIZO (SPOTIFY, 215 s, playing)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 391x960dp
NowPlayingCard22 #1388: min 413x483, max 413x483 dp, sizes 414x484, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=32, hsCurrentOrientation=1, hsForcedOrientation=0, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@c65558d, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@f449342, semWidgetStyle=1
```

### INFO · device · crashes and freezes
```
12-27 18:38:54 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-27 18:38:54 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-27 18:29:36 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-27 18:29:36 · low memory · importance 400
12-27 14:12:04 · closed by the user · importance 400 · [REMOVE TASK] remove task
```

### INFO · device · speed
```
slow frames 10.8% of 176, frame ms p50 8.0 / p95 40.5 / p99 68.0 (120 Hz)
phone: thermal none; battery 35.1 → 34.9 °C; power saving off; app started 445 s ago
memory: graphics 227 MB, free 2.9 GB → graphics 162 MB, free 3.3 GB; most graphics 227 MB
as it stands: window 391 x 960 dp, phone; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 24/26/32/28/26 sp; spotify plays on connect; lyrics 85 lines, by the word, translated 85, pronunciation 65; clip 1080 x 1920
behind the pages: colour, 100 %
recorded over 11 s, 0 not measured
slow frames, avg ms: delay=6.6 anim=4.1 draw=3.0 sync=0.6 issue=7.1 swap=0.5 gpu=3.8 total=25.6
movements: none
over 50 ms in no movement:
  88.7ms/91.7 delay=77.5 anim=3.5 draw=2.4 issue=3.5 gpu=1.5 [plateau.face 0.0] [stage 0.0] [stage.mirror 0.0]
  67.8ms/8.3 delay=56.6 anim=5.1 draw=1.3 issue=2.8 gpu=1.4
  55.6ms/8.3 anim=9.2 draw=11.2 issue=26.6 gpu=7.6 [page.rows 7.5] [page.compose 1.4] [root.compose 0.1]
  54.6ms/8.3 anim=21.2 draw=11.0 issue=15.8 gpu=5.6 [plateau.face 0.0] [stage 0.1] [stage.mirror 0.0] [page.rows 6.3] [root.compose 1.2] [page.compose 0.8]
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 0 times, 0.0 s)
work put off while something moved: 9 times, 2054 ms at most
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 2 (0.4 MB)
lyrics rasters: 0.17 lines / s, evicted before drawn 0; poured backgrounds blurred 6, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): none
sections (avg ms, max ms, ms in slow frames):
  page.rows: 2.6, 7.5, 17.9
  page.compose: 0.2, 1.3, 2.8
  root.compose: 0.4, 1.2, 2.2
  stage: 0.1, 0.6, 0.1
  Lyrics.drawRow: 0.1, 0.1, 0.0
  Lyrics.drawVertices: 0.0, 0.0, 0.0
  stage.mirror: 0.1, 0.5, 0.0
  plateau.face: 0.0, 0.0, 0.0
main-thread log off (Settings > Debug)

this start: first frame 110.81 s, home row 111.29 s, fresh row 111.33 s
last starts:
  12-27 12:08 first frame 0.60 s, home row 0.95 s, fresh row 6.12 s
  12-27 13:16 first frame 1.76 s, home row 2.23 s, fresh row 2.28 s
  12-27 14:13 first frame 0.44 s, home row 7.00 s, fresh row 8.39 s
  12-27 18:36 first frame 0.39 s, home row 0.71 s, fresh row 0.73 s
  12-27 18:40 first frame 110.81 s, home row 111.29 s, fresh row 111.33 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 2 (0.4 MB)
lyrics rasters: 0.17 lines / s, evicted before drawn 0; poured backgrounds blurred 6, 0 of them while drawing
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
further ahead: 14 of 17 songs' mirrors on the phone, 8 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 161 ms, film 2076 ms, 4583 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 128 ms, film 1300 ms, 3731 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 209 ms, film 3262 ms, 4623 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 174 frames
ok the player grew over 53 frames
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
Canvas: clip 1080x1920, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.5, around 0.4, mirror texture 13.0; bottom: across 0.6, around 0.6, mirror texture 49.0; left: at the window's border; right: at the window's border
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
playing: true, position 28 s of 215 s
shuffle false, repeat OFF
output: Spotify Connect (Speaker)
from: ALBUM, up next 20 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 88, file true, key true, newer one waits false
  started again 0, rests 0, ready after 2104 ms, after a rest not yet
  listed: devices 1, of its name 1, usable 1 (Speaker)
  quality not known, said lossless
  sound: none came; its volume 100; errors: none; announced: no
  its place after a seek is not measured
  controls: play ok 47 ms, play ok 21 ms; others: none; can pause seek seek_forward seek_backward skip_next add_to_queue shuffle set_repeat; its volume 100
Connect (last 10): -352s answer no session | -337s answer this phone playing=false | -256s answer Computer/c48b playing=true | -247s answer Speaker/506b playing=true | -174s answer Computer/f193 playing=true | -42s answer Speaker/506b playing=true
media keys and session (last 10): -351s connected io.github.ihaival.siren.next | -351s connected io.github.ihaival.siren.next | -350s connected com.samsung.wearable.watch7plugin
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): none
signal path:
  song: away, format not known
  played by: none
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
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
  -2s 'AIZO' (spotify) on local: not there
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, paired: true, local network permission: true
looking on the Wi-Fi: true, found: 3
  PHONE app 26.1227.1
  TABLET app 26.1227.1 (playing)
  PC app 26.1227.1 (playing) tells its Spotify quality: FLAC
remote of another Siren: false
shown from CONNECT Speaker, its quality: FLAC
```

### INFO · playback · Siren on the watch
```
a watch's Siren last said it is build: 216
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

### WARN · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
▶ to playing (last 20): none
page at rest (last 20): never
states (last 40): none
commands (last 40): none
Spotify answers (last 20): -353s no session playing=null -> no session: paused | -337s this phone playing=false 0.0s -> merged | -331s this phone playing=false 0.0s -> merged | -256s Computer/c48b playing=true 0.6s -> merged | -256s Computer/c48b playing=true 1.5s -> merged | -247s Speaker/506b playing=true 8.6s -> merged | -174s Computer/f193 playing=true 80.3s -> merged | -172s Computer/f193 playing=true 81.6s -> merged | -83s Computer/f193 playing=true 171.0s -> merged | -51s Computer/f193 playing=true 0.9s -> merged | -48s Computer/f193 playing=true 4.5s -> merged | -42s Speaker/506b playing=true 1.9s -> merged | -35s Speaker/506b playing=true 1.2s -> merged | -34s Speaker/506b playing=true 3.0s -> merged | -21s Speaker/506b playing=true 15.4s -> merged | -8s Speaker/506b playing=true 28.5s -> merged
hidden web pages now: open.spotify
new web pages held for a song start: 0
Widevine: not held
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: Speaker/506b (playing), Computer/f193, Computer/c48b
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 4 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 337 requests, 39 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/1XpDYCrUJnvCo9Ez6yeMWh/top-tracks
today by kind:
  148  GET /me/player
  87  GET /me/player/queue
  41  GET /me/player/devices
  15  PUT /me/player/play
  10  GET /me/player/recently-played
  8  GET /me/top/tracks
  7  PUT /me/player
  5  GET /me/playlists
  5  GET /me/top/artists
  5  GET /me/following
  4  GET /me/albums
  2  GET /me
this run by kind:
  16  GET /me/player
  4  GET /me/player/devices
  4  GET /me/player/queue
  3  GET /me/top/tracks
  2  GET /me/following
  2  GET /me/top/artists
  1  GET /me/player/recently-played
  1  GET /me/playlists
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
sections: HomeShortsSectionData: Album×8, Playlist artistsets×1, Playlist topic-mix×1; HomeGenericSectionData: Album×7, Playlist topic-mix×1, Playlist format-shows-shuffle×1, Playlist inspiredby-mix×1; HomeGenericSectionData: Album×9; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Playlist×10; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1, Playlist release-radar×1; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Album×3, Playlist editorial×3; HomeGenericSectionData: Playlist topic-mix×7, Playlist artist-mix-reader×2; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Episode×1; ids: topic-mix 37i9dQZF1EQ, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, release-radar 37i9dQZEVXb, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, lookupChildEntities, profileAttributes
```

### PASS · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 420 with a clip, 1113 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 3, errors 0, reopened 0, surface back 0
canvas now: clip 1080x1920 pic 0,0,1080,1920
canvas bands: 11 banded / 420 judged
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  4pF1O7IU0GBh2lz14O6UE3: top 93 / bottom 93 of 358 rows, 32 frames, edge wobble 0, asym 0.0% [asked 165x360, got 165x358, read 32/32]
  0qniD6tjpPcGN9imRrBWLg: top 44 / bottom 44 of 359 rows, 33 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 33/33]
  4oE7MyJhqSD3BaHRpNs8Nl: top 40 / bottom 67 of 359 rows, 32 frames, edge wobble 0, asym 7.5% [asked 202x360, got 202x359, read 32/32]
  75Yz67wlMsVyXTP3SlS2D9: top 78 / bottom 78 of 359 rows, 31 frames, edge wobble 12, asym 0.0% [asked 202x360, got 202x359, read 31/31]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  7pTwW5yCKRx6OkByY53jbz: top 30 / bottom 30 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  0G0FQEoNawD8i0LCrDMAl4: none: one side only (top 24 / bottom 0 of 202 rows, 32 frames, wobble 57) [asked 360x202, got 359x202, read 32/32]
  5BC6kr6etk2Y9J62AyI4i3: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  05htfeSgcxumTsbYEwerjb: none: edge not bright (top 45 / bottom 78 of 359 rows, 25 frames, wobble 1) [asked 202x360, got 202x359, read 25/25]
  5qRt4howTYyg3XzSNySKO8: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  08mG3Y1vljYA6bvDt4Wqkj: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  0jjygW2mhgfVT8OOgEyp7U: none (32 frames) [asked 360x202, got 359x202, read 32/32]
  5ihqyte3hZEibOp2xFDAkm: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  0MGLjahQGLLVCNRw7bWPE8: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  3Q7jFW6nxqhwbUctqqthSa: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  00jXDm9BLNZdf2QC3Br0r7: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  4N68vlWbWHDe8DeNgJaWtO: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  0luP8gJQVg4Z2EOQfxDnQS: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5wWLNNwMAehpj83FU4Lz0m: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  6e13443Ve7RGcAUScTgYtl: none: one side only (top 43 / bottom 0 of 358 rows, 32 frames, wobble 102) [asked 165x360, got 165x358, read 32/32]
  0rksZWnKJiTAHrgxLSYueo: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  24pyd4hEUgjhhQvx2XBDYB: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  0AXuLoZm7tzczIfuUjdE46: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  2sHLWUTiaBPGOIZinpqO4C: none (18 frames) [asked 202x360, got 202x359, read 18/18]
  1ubVPccf8Vb9mL0XYpVpCV: none (32 frames) [asked 188x360, got 188x359, read 32/32]
  3hYBN5bDx11vbWt5Vft2ZC: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  1cKKToKP1aIGRtu7BNsORI: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5SjNA4XCvnggm47yCdNGYe: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  3eSyMBd7ERw68NVB3jlRmW: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  11P4sSu6BH2lAbWk1sL6cK: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  3O8cUTgeU37uII7wZotxLp: none (19 frames) [asked 202x360, got 202x359, read 19/19]
  又三郎 / ヨルシカ: none (19 frames) [asked 202x360, got 202x359, read 19/19]
  33J9AZLdxajATa0XBuPuxR: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  6hWYYkgRr52crvRPi3U8kg: none (30 frames) [asked 165x360, got 165x358, read 30/30]
  7pdG3g13RKtrCmKwnSDeO4: none (20 frames) [asked 202x360, got 202x359, read 20/20]
canvas place: cover 50 %, main 0 %
stage changes:
  7z4LDuqnHFy9ownckU6uvf: plain (first song)
  5lFuwtcOrlNm7tt9GDygt7: plain (player shut)
  7z4LDuqnHFy9ownckU6uvf: plain (player shut)
  65X2koe1LhDgQmRkNdJFv9: plain (player shut)
clip changes:
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 725 ms at 5 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  7z4LDuqnHFy9ownckU6uvf: no slide, came in as still, first frame still, clip's first picture 237 ms at 7 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  65X2koe1LhDgQmRkNdJFv9: no slide, came in as still, first frame still, clip's first picture 221 ms at 5 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### PASS · spotify · home recent
```
seen 33 places (front spotify:album), app heard 20 songs, history asked 5 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 51885 KB (others 16011 KB)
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
store: 11 albums with a moving cover, 84 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 3 albums with notes, 3 without; language ko; last skip: album: kr: no album with the same artist and name (0 results); us: no album with the same artist and name (50 results); jp: no album with the same artist and name (50 results); kr web: no album with the same artist and name (50 results); us web: no album with the same artist and name (50 results)
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 129 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 48 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 63 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 199 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 17 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 33 ms (1939 KB/s, 15 times what it needs); past 1 MB: 524288 bytes in 38 ms (13473 KB/s, 111 times what it needs); three quarters in: HTTP 403 after 14 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 111 ms (4612 KB/s, 71 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 71 ms (7211 KB/s, 50 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 13 ms (4923 KB/s, 40 times what it needs); past 1 MB: 524288 bytes in 28 ms (18285 KB/s, 150 times what it needs); three quarters in: 65536 bytes in 53 ms (1207 KB/s, 9 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 11 ms (5818 KB/s, 47 times what it needs); past 1 MB: 524288 bytes in 22 ms (23272 KB/s, 191 times what it needs); three quarters in: 65536 bytes in 23 ms (2782 KB/s, 22 times what it needs)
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
  'Rachael' / '프로필 • @nova9493' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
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
last search by the app: top ARTIST, songs 3, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [], 16 rows (0 without an id); songs filter: 0 card, shelves [], 0 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-19s album pages for 'AIZO': 3 albums answered, opened 'King Gnu Dome Tour THE GREATEST UNKN' 30 rows, 30 to play ['SPECIALZ (King Gnu Dome Tour' by 'King Gnu' 0s; '一途 (King Gnu Dome Tour THE G' by 'King Gnu' 0s; '千両役者 (King Gnu Dome Tour THE' by 'King Gnu' 0s] | 'AIZO(立体音響カラオケ)[原曲歌手:King Gnu）' 1 rows, 1 to play ['AIZO(立体音響カラオケ)[原曲歌手:King Gnu' by '歌っちゃ王' 0s] | 'AIZO(カラオケ) [原曲歌手:King Gnu]' 1 rows, 1 to play ['AIZO(カラオケ) [原曲歌手:King Gnu]' by '歌っちゃ王' 0s]
-19s want 'AIZO' / 'King Gnu' 215s on 'AIZO': none of 36 rows [ARTIST 'King Gnu' by '' 0s; PODCAST_EPISODE '主唱考上「東京藝術大學」一年就休學？因為米津玄師的「建議」成功走紅？〈咒術迴戰〉' by '에피소드' 0s; PODCAST_EPISODE 'King Gnu『ねっこ』を東京藝大卒が聴いたら……' by '에피소드' 0s; PODCAST_EPISODE 'J-WAVE SPARK 新井和輝（King Gnu）  2026.02.10' by '에피소드' 0s; SONG 'SPECIALZ (King Gnu Dome Tour THE GREATES' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT'; SONG '一途 (King Gnu Dome Tour THE GREATEST UNKN' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT'; SONG '千両役者 (King Gnu Dome Tour THE GREATEST UN' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT'; SONG 'STARDOM (King Gnu Dome Tour THE GREATEST' by 'King Gnu' 0s on 'King Gnu Dome Tour THE GREAT']
```

### PASS · youtube music · start times: last songs
```
-483s warm-up: visitor id none 3 ms, InnerTubeX built 22 ms
```

### PASS · lyrics · now playing: what was found
```
King Gnu - AIZO
source: Tistory · LyricsPlus (Apple), 85 lines, synced true, word timing true, translated lines 85, pronunciation true, of it by machine 0 lines
credit lines: 0, first sung line at 9804 ms, made for a 215 s recording (song 215 s)
linked by hand: no
last lines: 199239ms 愛憎塗れで | 200556ms KILL ME KILL ME | 201737ms 心剥き出しで
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyrics lookup times:
SPECIALZ - King Gnu Dome Tour : first 5.0 s, all 7.2 s (translation)
烏 - Raven: first 1.8 s, all 3.1 s (translation)
synced sources asked: lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; none first; asked again for 0 kept songs, 0 of them its lyrics now
synced sources over the last songs:
apple_ttml: shown 0, answered 0, nothing 0, not waited for 0, skipped 0 (of 2 songs)
lyricsplus: shown 2, answered 2, nothing 0, not waited for 0, skipped 0 (of 2 songs)
betterlyrics: shown 0, answered 1, nothing 1, not waited for 0, skipped 0 (of 2 songs)
portato: shown 0, answered 1, nothing 1, not waited for 0, skipped 0 (of 2 songs)
unison: shown 0, answered 0, nothing 1, not waited for 1, skipped 0 (of 2 songs)
ytm_lyrics: shown 0, answered 0, nothing 2, not waited for 0, skipped 0 (of 2 songs)
netease: shown 0, answered 2, nothing 0, not waited for 0, skipped 0 (of 2 songs)
lrclib: shown 0, answered 2, nothing 0, not waited for 0, skipped 0 (of 2 songs)
qq: shown 0, answered 0, nothing 1, not waited for 1, skipped 0 (of 2 songs)
kugou: shown 0, answered 1, nothing 1, not waited for 0, skipped 0 (of 2 songs)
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
lrc.red 200, 46 lines, word sync true (73 ms)
lyrics-api.binimum.org 200, 1 results (432 ms)
```

### WARN · lyric video reading · recent readings
```
12-27 18:45 · auto · Bialystocks - 花束 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 17:22 · auto · YONA YONA WEEKENDERS - tabun heaven · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 17:08 · auto · Jeremy Quartus - Relapse · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-27 16:37 · auto · PLAVE - Star Trace (Performance M/V) · no lyric video · 18 search hits
  note: asked: nothing usable found: search "PLAVE Star Trace (Performance M/V) 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 18 results, 0 lyric videos
12-27 16:30 · auto · PLAVE - Star Trace (Performance M/V) · waits for charging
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
「끝내고 싶어」라고 말하니, 네가 처음으로 웃었어: YOASOBI - 밤을 달리다(夜に駆ける) [가사/발음/한글 자막] (260 s)
💙요아소비 노래 중 원탑 : 요아소비(YOASOBI) - 밤을 달리다(夜に駆ける) [가사/해석/번역] (260 s)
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 0.0, around 0.0, mirror texture 0.4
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
mirror seams: top: across 0.9, around 0.6, mirror texture 16.0; bottom: across 1.1, around 1.7, mirror texture 51.5; left: at the window's border; right: at the window's border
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
mirror seams: top: across 0.3, around 0.3, mirror texture 6.9; bottom: across 0.5, around 0.5, mirror texture 22.5; left: across 0.0, around 0.4, mirror texture 0.0; right: at the window's border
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
mirror seams: top: across 0.0, around 0.0, mirror texture 0.0; bottom: across 0.0, around 0.0, mirror texture 0.0; left: across 0.0, around 0.0, mirror texture 0.0; right: across 0.0, around 0.0, mirror texture 0.0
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
mirror seams: top: across 1.3, around 1.3, mirror texture 35.7; bottom: across 0.4, around 0.3, mirror texture 37.0; left: across 0.0, around 0.8, mirror texture 0.0; right: at the window's border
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
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=38.383835)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,113.1,895.3,309.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t6_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 0.0, around 0.0, mirror texture 0.4
```

### PASS · transitions · 6. folded: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=38.383835)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 16.0,321.1,391.1,374.8
strip: 423.1,321.1,944.0,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau -375.1 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 83.0,0.0,308.1,225.2
plateau: 8.0,225.2,383.1,455.2
sheet: -198.5,-281.5,589.6,506.6
Canvas: clip 1080x1920, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 4.9, around 3.9, mirror texture 58.5; right: across 1.2, around 1.5, mirror texture 13.1
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,225.2,383.1,455.2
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
mirror seams: top: across 0.9, around 0.6, mirror texture 16.0; bottom: across 1.1, around 1.7, mirror texture 51.5; left: at the window's border; right: at the window's border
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
