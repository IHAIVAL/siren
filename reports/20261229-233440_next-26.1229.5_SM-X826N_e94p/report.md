# Siren Next self test 26.1229.5 · SM-X826N
2026-12-29 23:32:19 GMT+09:00, 138 s

**1 fail · 3 warn · 51 pass · 2 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1229.5 · SM-X826N · Android 17 |  |
| INFO | device | home screen widgets | none |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-29 23:28:00 unknown (0) |  |
| INFO | device | speed | slow frames 0.3% of 2214, frame ms p50 13.5 / p95 20.0 / p99 81.0 (120 Hz) · start: first frame 0.45 s, home row 0.91 s, fresh row 0.91 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 1244x779 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 1 photo crops of 1 photos (0.7 MB), 0 songs, 1 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - | 1 |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 91 ms, film 2819 ms, 4278 KB, 1080x970, c2.mtk.avc.encoder | 5502 |
| SKIP | player | song share film: the playing song with its clip | no clip for this song | 4 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 161 frames · ok the player grew over 53 frames |  |
| PASS | player | round · player · cover | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| FAIL | player | round · player · queue | the queue did not come up: open |  |
| PASS | player | round · player · song info | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 9 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 22 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 1 |  |
| INFO | playback | Siren on the watch | inside: build 236, 3916 KB |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: Speaker/82db |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 204 today (25 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 104 |
| PASS | spotify | player state (/me/player) | answered | 325 |
| PASS | spotify | queue (/me/player/queue) | 9 songs | 263 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 221 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/63, albums 5/255, artists 5/147, public playlist 50 | 1676 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 12, played again 0, put forward 26 | 654 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 316 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 529 ms, open in 1126 ms, 29 s long | 1655 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 120 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | browse | search times | no search since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=1.7 meanErr=201ms snaps=8 |  |
| PASS | spotify | home recent | seen 12 places (front spotify:playlist), app heard 20 songs, history asked 4 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 66 ms, songs 35 ms, page 111 ms, web motion 147 ms, photo 127 ms) | 594 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1714599649, none: no video address on the album page; web: no video, no notes; kept 3 | 1397 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1714599649: no notes read; keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle}, containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(101); kept 0 | 2474 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1142 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 952 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 54 ms (9481 KB/s, 78 times what it needs) | 854 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 8192x4320 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button on, network not metered, 0 shown lately |  |
| PASS | youtube music | up-next: songs with their videos | signed in: 50 songs, 44 with a video, 44 with a table of its parts (at most 1 parts) | 1012 |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video LEr8Z1tCSmk: itag 251 Opus 136kbps 48kHz, 3594279 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | YouTube Music answers | account taken: home 6 shelves read of 6 sent, 81 cards, 10 chips, 0 moods, a next page; explore 7 shelves read of 13 sent, 155 cards, 0 chips, 47 moods, no next page | 2028 |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: none yet | 2567 |
| PASS | youtube music | fallback mode: last stand-ins | 1 events |  |
| PASS | youtube music | start times: last songs | 2 events |  |
| PASS | youtube music | ordinary YouTube: official audio of 'BLOODY STREAM' | the sound goes on past 1 MB: InnerTubeX without a token, InnerTubeX with a token; asked to sign in 1 times | 3973 |
| WARN | youtube music | ordinary YouTube: official audio of '唱' | none of 19 rows is the song | 601 |
| PASS | youtube music | ordinary YouTube: official audio of 'Ditto' | the sound goes on past 1 MB: InnerTubeX without a token, InnerTubeX with a token; asked to sign in 1 times | 1764 |
| PASS | youtube music | ordinary YouTube: a lyric video | the sound goes on past 1 MB: InnerTubeX without a token, InnerTubeX with a token; asked to sign in 1 times | 1167 |
| WARN | lyrics | now playing: what was found | still looking |  |
| PASS | lyrics | providers: the playing song | 5 providers, 34 candidates | 1422 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 854 |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 47 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 14 lyric videos | 850 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1859 |
| PASS | lyric video reading | player API: video 6i1tUQIcGEo | 1 of 3 clients gave picture streams | 556 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 98 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2537 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 460 |
| PASS | transitions | 1. portrait | 778x1244dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 2. landscape | no change in 30 s |  |
| PASS | transitions | 3. split screen | 618x730dp, kept |  |
| PASS | transitions | 3. split screen: split · cover | window 618x731 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | transitions | 3. split screen: split · lyrics | window 618x731 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. whole screen | 1244x778dp, kept |  |
| PASS | transitions | 4. whole screen: player · cover | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 590x1280, shown 1.00 |  |
| PASS | transitions | 4. whole screen: player · lyrics | window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1229.5 (code 236, fast)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 90 KB, now_playing_widget 1 KB, AwOriginVisitLoggerPrefs 0 KB
same songs written down: 21 pairs
on-device sound (core): 44100 Hz, 128 ms ahead, 99 ms to the ear, 0 underruns
device: samsung SM-X826N (gts10p), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 1244x779dp, density 2.25, refresh 120 Hz, screen corners 12.9dp
battery saver: false
network: Wi-Fi
playing: Vaundy - 呼吸のように (SPOTIFY, 345 s, playing)
```

### INFO · device · home screen widgets
```
density 2.25, screen 1244x779dp
no Siren widget on the home screens
```

### INFO · device · crashes and freezes
```
12-29 23:28:00 · unknown (0) · importance 300
12-29 23:28:00 · killed by signal · importance 125 · went to sleep (test app, not used)
12-29 16:04:09 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
12-29 16:04:09 · killed by signal · importance 125 · went to sleep (test app, not used)
12-29 14:12:13 · other (system) · importance 300 · [ISOLATED NOT NEEDED] isolated not needed
```

### INFO · device · speed
```
slow frames 0.3% of 2214, frame ms p50 13.5 / p95 20.0 / p99 81.0 (120 Hz)
phone: thermal none; battery 25.6 → 27.3 °C; power saving off; app started 257 s ago
memory: graphics 44 MB, free 2.9 GB; most graphics 44 MB
graphics room: largest built-in display 1752 x 2800, of those on 1752 x 2800, window 2800 x 1752, largest drawn by this process 2800 x 1752; a frame of the largest display's size: not needed
as it stands: window 1244 x 779 dp, tablet_wide; cover full, card off, wave on; font system, lyrics' as the app bold, captions normal, letters 100 %, lyrics 26/26/24/28/26 sp; spotify plays on this_phone; lyrics 41 lines, by the word, translated 35, pronunciation 35; no clip
behind the pages: colour, 100 %
recorded over 257 s, 0 not measured
slow frames, avg ms: delay=216.0 anim=64.0 layout=20.1 draw=32.4 sync=0.4 issue=20.5 swap=0.5 gpu=8.5 total=362.0
movements: none
over 50 ms in no movement:
  449.7ms/261.6 delay=277.8 anim=84.3 layout=51.3 draw=10.8 issue=13.4 gpu=11.9 [plateau.face 0.0] [page.rows 62.5] [root.compose 6.3], 342 ms after the window came
  449.7ms/461.6 delay=277.8 anim=84.3 layout=51.3 draw=10.8 issue=13.4 gpu=11.9 [plateau.face 0.0] [page.rows 62.5] [root.compose 6.3], 342 ms after the window came
  435.3ms/145.4 delay=328.6 anim=62.9 draw=16.3 issue=15.9 gpu=11.2 [plateau.face 0.0] [page.wash 0.0] [stage 3.7] [stage.mirror 0.0], 62 ms after page.wash
  435.3ms/453.2 delay=328.6 anim=62.9 draw=16.3 issue=15.9 gpu=11.2 [plateau.face 0.0] [page.wash 0.0] [stage 3.7] [stage.mirror 0.0], 62 ms after page.wash
  366.9ms/236.4 delay=228.5 anim=93.9 draw=20.5 sync=1.0 issue=16.4 gpu=6.5 [plateau.face 0.0] [page.wash 0.0] [stage 3.8] [stage.mirror 0.0] [page.rows 2.8] [root.compose 2.8], 53 ms after page.wash
  366.9ms/378.6 delay=228.5 anim=93.9 draw=20.5 sync=1.0 issue=16.4 gpu=6.5 [plateau.face 0.0] [page.wash 0.0] [stage 3.8] [stage.mirror 0.0] [page.rows 2.8] [root.compose 2.8], 53 ms after page.wash
  349.6ms/153.2 delay=126.4 anim=82.2 layout=89.2 draw=28.6 issue=18.8 swap=1.0 gpu=4.2 [plateau.face 0.0] [page.wash 0.0] [stage 3.5] [stage.mirror 0.2] [page.rows 3.3] [root.compose 4.2], 12 ms after page.wash
  349.6ms/361.6 delay=126.4 anim=82.2 layout=89.2 draw=28.6 issue=18.8 swap=1.0 gpu=4.2 [plateau.face 0.0] [page.wash 0.0] [stage 3.5] [stage.mirror 0.2] [page.rows 3.3] [root.compose 4.2], 12 ms after page.wash
  340.4ms/186.6 delay=203.5 anim=25.8 draw=73.6 issue=24.8 gpu=11.6 [page.rows 67.7] [plateau.face 0.0] [root.compose 2.6], 550 ms after the window came
  340.4ms/353.3 delay=203.5 anim=25.8 draw=73.6 issue=24.8 gpu=11.6 [page.rows 67.7] [plateau.face 0.0] [root.compose 2.6], 550 ms after the window came
left out now: nothing
hidden web pages: open.spotify (open.spotify at work 1 times, 4.6 s)
work put off while something moved: 4 times, 1 ms at most
lyrics drawing: captions drawn 3 (reading the clock 0), line layers now 5, lines rasterized 7 (7.0 MB)
lyrics rasters: 0.03 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
main thread where frames did not come (the app's own stacks, every 3 ms, gaps from 33 ms on): 
  279 ms 65 ms after the window came, 64 stacks
    7x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    4x compose: PartsKt.FoldingRail_z_eaty8$lambda$5$0 < PartsKt.$r8$lambda$QdWHpakn7TDneirJxLwXaxzQTc4 < PartsKt$$ExternalSyntheticLambda45.invoke (in SnapshotKt.checkAndOverwriteUnusedRecordsLocked)
    3x layout: BottomBarKt$WhileSeen$2$1.measure-3p2s80s < LibrarySideKt.$r8$lambda$vMfYg6ydBZgkvAUAvDpoexaXK3A < LibrarySideKt$$ExternalSyntheticLambda35.invoke (in MutableVector$MutableVectorList.size)
    1x compose: PlayerScreenKt.PlayerScreen < PlayerScreenKt.$r8$lambda$ToMk3XHQsDv9xUqrTRdwvEozO_0 < PlayerScreenKt$$ExternalSyntheticLambda86.invoke (in String.hashCode)
  209 ms 345 ms after the window came, 45 stacks
    4x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda64.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in Paint.nGetRunCharacterAdvance)
    3x other: BinderProxy.transactNative < BinderProxy.transact < IActivityClientController$Stub$Proxy.finishActivity (in BinderProxy.transactNative)
    1x compose: PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$StagePart < PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$92 < PlayerScreenKt.$r8$lambda$UVshHIV9X_brurVOdfLzWMzuIEQ (in PersistentHashMap.get)
    1x compose: PlateauKt$$ExternalSyntheticLambda57.<init> < PlateauKt.Plateau-TWEBen0 < PlayerScreenKt.PlayerScreen$lambda$126$PanePart$125$4$BlockPart$281$0 (in PlateauKt$$ExternalSyntheticLambda57.<init>)
  192 ms 7 ms after the window came, 49 stacks
    11x other: HardwareRenderer.nSetStopped < HardwareRenderer.setStopped < ViewRootImpl.performDraw (in HardwareRenderer.nSetStopped)
    3x apply: FrameKt.$r8$lambda$m1TduG9ODY9bCHr27l_5qSselPY < FrameKt$$ExternalSyntheticLambda50.invoke < FrameKt.$r8$lambda$rnoqUKQDPMXIH4uIugUwkIxRjn4 (in DelegatableNodeKt.requireLayoutNode)
    2x layout: PartsKt.$r8$lambda$GDpaFVMeFM1vCwbU-Lnh5tl7DtQ < PartsKt$$ExternalSyntheticLambda64.invoke < PartsKt.FoldingRail_z_eaty8$lambda$5$0 (in MapsKt__MapsKt.emptyMap)
    2x apply: BottomBarKt$WhileSeen$2$1.measure-3p2s80s < LibrarySideKt.$r8$lambda$vMfYg6ydBZgkvAUAvDpoexaXK3A < LibrarySideKt$$ExternalSyntheticLambda35.invoke (in BackgroundNode.applySemantics)
  235 ms 13 ms after page.wash, 42 stacks
    5x waits for the RenderThread: HardwareRenderer.nSyncAndDrawFrame < HardwareRenderer.syncAndDrawFrame < ThreadedRenderer.draw (in HardwareRenderer.nSyncAndDrawFrame)
    3x compose: PlateauKt.Label-RxG3wg8 < PlateauKt.Plateau_TWEBen0$lambda$32$RowsPart < PlateauKt.Plateau_TWEBen0$lambda$32$102 (in Paint.nGetRunCharacterAdvance)
    3x layout: PlateauKt.$r8$lambda$_7tXqpIekQiKPKxJ1MXKTGBTmC0 < PlateauKt$$ExternalSyntheticLambda20.invoke < PlayerWayKt.$r8$lambda$55-TekN5m8s0Y8SQmAAp6kavKAw (in AndroidParagraphIntrinsics.getTextPaint$androidx_compose_ui_ui_text)
    2x compose: IconsKt.Icon-sW7UJKQ < FrameKt.Badge < FrameKt.SourceBadge (in PersistentHashMapBaseIterator.moveToNextNodeWithData)
sections (avg ms, max ms, ms in slow frames):
  page.rows: 15.7, 39.6, 221.7
  root.compose: 1.0, 3.7, 21.8
  stage: 0.6, 3.7, 14.8
  stage.mirror: 0.0, 0.1, 0.5
  plateau.face: 0.0, 0.0, 0.0
  page.wash: 0.0, 0.0, 0.0
  Lyrics.drawVertices: 0.0, 0.2, 0.0
  Lyrics.rasterLineCacheHit: 0.0, 0.0, 0.0
  Lyrics.prefetchTexture: 0.0, 0.0, 0.0
  Lyrics.drawRow: 0.2, 0.6, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.45 s, home row 0.91 s, fresh row 0.91 s
last starts:
  12-29 12:49 first frame 0.50 s, home row 1.00 s, fresh row 3.46 s
  12-29 12:52 first frame 0.41 s, home row 0.81 s, fresh row 0.98 s
  12-29 14:12 first frame 0.41 s, home row 0.88 s, fresh row 3.38 s
  12-29 23:13 first frame 0.41 s, home row 1.10 s, fresh row 5.44 s
  12-29 23:28 first frame 0.45 s, home row 0.91 s, fresh row 0.91 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 3 (reading the clock 0), line layers now 5, lines rasterized 7 (7.0 MB)
lyrics rasters: 0.03 lines / s, evicted before drawn 0; poured backgrounds blurred 0, 0 of them while drawing
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 1244x779 kind TABLET_WIDE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pages: 0.0,0.0,1244.4,778.7
pane: 0.0,786.7,1244.4,1565.3
cover: 0.0,912.2,497.8,1410.0
plateau: 576.0,1076.0,1166.2,1342.0
strip: 576.0,1354.0,1166.2,1410.0
clip box: 0.0,786.7,497.8,1565.3 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,290.0,1120.0,2032.2
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 120
further ahead: 1 of 1 songs' mirrors on the phone, 1 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 136 ms, film 1460 ms, 3880 KB, 1080x1800, c2.mtk.avc.encoder
page: 278 frames, parts 62 ms, film 932 ms, 1682 KB, 1080x940, c2.mtk.avc.encoder
with sound, glass: 278 frames, parts 91 ms, film 2819 ms, 4278 KB, 1080x970, c2.mtk.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 161 frames
ok the player grew over 53 frames
info largest move of the pane in one frame 830dp
info music bar none → none
```

### PASS · player · round · player · cover
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,125.6,497.8,623.3
plateau: 576.0,289.3,1166.2,555.3
strip: 576.0,567.3,1166.2,623.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-496.7,1120.0,1245.6
Canvas: clip 590x1280, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.3, around 0.2, mirror texture 50.7; bottom: across 0.4, around 0.4, mirror texture 34.4; left: at the window's border; right: across 0.6, around 0.5, mirror texture 5.1
```

### PASS · player · round · player · lyrics
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 66.2,34.2,431.6,399.7
plateau: 8.0,413.7,489.8,642.7
strip: 8.0,654.7,489.8,710.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -390.6,-422.6,888.4,856.5
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 66.2,34.2,431.6,399.7
plateau: 8.0,413.7,489.8,642.7
strip: 8.0,654.7,489.8,710.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -390.6,-422.6,888.4,856.5
picture: shots/r2_lyrics_quiet.jpg
```

### FAIL · player · round · player · queue
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,125.6,497.8,623.3
plateau: 576.0,289.3,1166.2,555.3
strip: 576.0,567.3,1166.2,623.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-496.7,1120.0,1245.6
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 66.2,34.2,431.6,399.7
plateau: 8.0,413.7,489.8,642.7
strip: 8.0,654.7,489.8,710.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -390.6,-422.6,888.4,856.5
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 2 s of 297 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 9 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.16, days left 86, file true, key true, newer one waits false
  started again 0, rests 0, ready after 1704 ms, after a rest not yet
  listed: devices 2, of its name 1, usable 1 (Speaker)
  quality FLAC 24 bit 44.1 kHz, said lossless 24 bit
  sound: 44100 Hz, 181 s came, breaks 0, told 795 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is not measured
  controls: pause ok 24 ms; others: none; can pause seek seek_forward seek_backward skip_next skip_prev add_to_queue shuffle set_repeat; its volume 100
Connect (last 10): -272s test app awake: opened | -271s answer Speaker/82db playing=true | -270s other device followed over the link
media keys and session (last 10): -271s connected io.github.ihaival.siren.next | -271s connected io.github.ihaival.siren.next | -270s connected com.widgets.music
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): none
signal path:
  song: spotify, FLAC 44.1 kHz 24 bit 0 kbps
  came in: 44100 Hz float, 2 ch
  played by: core, handed over at 44100 Hz
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade false
  volume: 5 of 15, -31.099998 dB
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
  FOLDABLE app 26.1229.5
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
Spotify answers (last 20): -271s Speaker/82db playing=true 84.5s -> merged | -177s Speaker/82db playing=true 177.3s -> merged (its Siren's word)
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
web player fallback: on, usable true, signed in true, answers this run 2 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 204 requests, 25 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
  70  GET /me/player
  32  PUT /me/player/play
  28  GET /me/player/devices
  15  PUT /me/library
  15  PUT /me/tracks
  13  GET /me/player/queue
  6  GET /me/player/recently-played
  6  PUT /me/player
  5  GET /playlists/*
  4  GET /me/playlists
  3  GET /me/following
  3  GET /me/top/tracks
  3  GET /me/top/artists
  1  GET /me/albums
this run by kind:
  3  GET /me/top/artists
  3  PUT /me/library
  3  PUT /me/tracks
  2  GET /me/player
  2  GET /me/player/devices
  2  GET /me/top/tracks
  2  PUT /me/player/play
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
sections: HomeShortsSectionData: Album×5, Playlist×2, Playlist artistsets×1, Playlist format-shows-shuffle×1, Playlist inspiredby-mix×1; HomeGenericSectionData: Playlist inspiredby-mix×2, Album×5, Playlist topic-mix×1, Playlist release-radar×1; HomeGenericSectionData: Album×9; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Album×10; HomeGenericSectionData: Playlist×9; HomeGenericSectionData: Playlist inspiredby-mix×1, Playlist editorial×3, Album×3, Artist×3; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Playlist inspiredby-mix×1, Artist×1, Album×2, Playlist format-shows-shuffle×1; HomeGenericSectionData: Playlist discover-weekly×1, Playlist daily-mix×6, Playlist×1, Playlist release-radar×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist artistsets×1; HomeFeedBaselineSectionData: Playlist format-shows-shuffle×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; ids: topic-mix 37i9dQZF1EQ, release-radar 37i9dQZEVXb, discover-weekly 37i9dQZEVXc, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ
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
record: 80 with a clip, 119 none
last question: none yet
last skipped: no Spotify song for this song
clip player: opens 1, errors 0, reopened 0, surface back 0
canvas now: clip 590x1280 pic 0,0,590,1280
canvas bands: 6 banded / 80 judged
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  2PABFoXuIaWgDPCh6E2IUP: top 104 / bottom 104 of 359 rows, 29 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 29/29]
  7k5lX8I2ogkKCULOV7NuPb: top 43 / bottom 43 of 359 rows, 28 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 28/28]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  2g6ZL3rolmHp260ai5aAwC: top 45 / bottom 44 of 359 rows, 30 frames, edge wobble 25, asym 0.3% [asked 202x360, got 202x359, read 30/30]
  59hVbgr8rfYkDbHfr8RcGI: none: edge not bright (top 43 / bottom 66 of 359 rows, 30 frames, wobble 0) [asked 202x360, got 202x359, read 30/30]
  3k64vNcgYPkETG7TNgpW4o: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5dSjBOtsr81bahTouvqXaH: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  3Qb2QAsOn0GQEa3PF1YKRh: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  3iUNRtOmMsmnf0SNNtFHyY: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  3s22Xm5dRHwAfDpUgyb9OK: none: one side only (top 125 / bottom 0 of 359 rows, 28 frames, wobble 17) [asked 202x360, got 202x359, read 28/28]
  0V8jyTvxnzeM4eL6uYaRmh: none (26 frames) [asked 202x360, got 202x359, read 26/26]
  5MV3NO1N756DFCoyjVWih6: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  走馬灯 / Vaundy: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  19lIivP65x5W53WriQSCTd: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  65X2koe1LhDgQmRkNdJFv9: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  0Uqg877m2zxsdLQsfZ5AtQ: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  3E3xe7Lppr4LfNvD1ifLrJ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  世界の秘密 / Vaundy: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  5ZexeTw2ZDhQDgVdITKKdM: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  144pIQC3mpmUkZXMt8fIwb: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  3ILqA18bPvS8YzM9MJldPQ: none (25 frames) [asked 202x360, got 202x359, read 25/25]
  69gjQpIkp1ZA4XlCRAm67T: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  33J9AZLdxajATa0XBuPuxR: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5Ij88F5dK7yib1RoNA8wGV: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2fqcIiFW5avVFJgq5GYssL: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  7iMmJciZihn8wrKGabtTLU: none (32 frames) [asked 165x360, got 165x358, read 32/32]
  089TislOKbYb8ANVEhnCvN: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3XGEKsJg2OJN35ZMprmADm: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  7fw70aWMuI2zr9EukkGmuF: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2l9hn1sMyyllM0t9BqXHsr: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2AGDuYq2ALgltKDAZTBGxw: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  5VXcsabCd3WBX6UahrAP2k: none: one side only (top 0 / bottom 1 of 359 rows, 18 frames, wobble 11) [asked 202x360, got 202x359, read 18/18]
  39b1lskwYk9W0POCnYQufy: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  73PjaJWkRvlTqGekbZ3rjZ: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  3ljgp3F2ag2EdtUkm459tu: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  2aQpmTVc26tkNVChUYzZcS: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  7rx9XUczP3zpMDYBDYayrZ: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0Aq4HZ8wFxt8wcHmS79VVE: none (28 frames) [asked 202x360, got 202x359, read 28/28]
canvas place: cover 50 %, main 0 %
stage changes:
  419L5Vb2jXSEm19LH9IbmV: plain (first song)
  419L5Vb2jXSEm19LH9IbmV: plain (first song)
  6Sj8igey2JUWN6HtmiADtq: plain (player shut)
clip changes:
  6Sj8igey2JUWN6HtmiADtq: no slide, came in as still, first frame still, clip's first picture 144 ms at 5 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### PASS · spotify · home recent
```
seen 12 places (front spotify:playlist), app heard 20 songs, history asked 4 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 16239 KB)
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
store: 3 albums with a moving cover, 58 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said none; last skip: -
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: album 1714599649: no notes read; keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle}, containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(101)
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 3 without; language ko; last skip: -
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 88 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 81 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 41 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 116 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 11 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 16 ms (4000 KB/s, 32 times what it needs); past 1 MB: 524288 bytes in 54 ms (9481 KB/s, 78 times what it needs); three quarters in: HTTP 403 after 45 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 71 ms (7211 KB/s, 111 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 37 ms (13837 KB/s, 97 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 18 ms (3555 KB/s, 29 times what it needs); past 1 MB: 524288 bytes in 39 ms (13128 KB/s, 108 times what it needs); three quarters in: 65536 bytes in 44 ms (1454 KB/s, 11 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 10 ms (6400 KB/s, 52 times what it needs); past 1 MB: 524288 bytes in 33 ms (15515 KB/s, 127 times what it needs); three quarters in: 65536 bytes in 14 ms (4571 KB/s, 37 times what it needs)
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
  search (filtered): HTTP 200, account taken, 174 KB, tabbedSearchResults 1 tab 1 sectionList 1 musicShelf 1 musicResponsiveListItem 20 musicThumbnail 20 musicResponsiveListItemFlexColumn 60 menu 20 menuNavigationItem 116 menuServiceItem 40 notificationText 40 toggleMenuServiceItem 60 musicInlineBadge 1 musicShelfDivider 1 (+2 kinds), greyed 0, 618 ms
  next: HTTP 200, account taken, 800 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideoWrapper 34 primary 34 playlistPanelVideo 84 menu 84 menuNavigationItem 401 menuServiceItem 386 notificationText 252 toggleMenuServiceItem 184 (+13 kinds), greyed 0, 1244 ms
  browse a page: HTTP 200, account taken, 4 KB, dismissableDialog 1 dismissableDialogContentSection 3 musicMultiRowListItem 1 musicThumbnail 1, greyed 0, 209 ms
  browse a page: HTTP 200, account taken, 480 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicShelf 1 musicResponsiveListItem 5 musicThumbnail 69 musicResponsiveListItemFlexColumn 20 menu 69 menuNavigationItem 248 menuServiceItem 116 notificationText 116 toggleMenuServiceItem 143 musicShelfDivider 1 musicCarouselShelf 7 (+12 kinds), greyed 0, 397 ms
  browse a page: HTTP 200, account taken, 102 KB, twoColumnBrowseResults 1 sectionList 2 musicShelf 1 musicResponsiveListItem 1 musicResponsiveListItemFlexColumn 4 menu 12 menuNavigationItem 60 menuServiceItem 24 notificationText 24 toggleMenuServiceItem 24 checkbox 1 musicShelfDivider 1 musicCarouselShelf 1 musicCarouselShelfBasicHeader 1 (+9 kinds), greyed 0, 417 ms
  browse a page: HTTP 200, account taken, 320 KB, sectionList 1 musicCarouselShelf 4 musicCarouselShelfBasicHeader 4 musicResponsiveListItem 20 musicThumbnail 51 musicResponsiveListItemFlexColumn 60 menu 44 menuNavigationItem 210 menuServiceItem 68 notificationText 68 toggleMenuServiceItem 108 musicTwoRowItem 24 thumbnail 24 musicItemThumbnailOverlay 14 (+1 kinds), greyed 0, 428 ms
  next: HTTP 200, account taken, 865 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideoWrapper 44 primary 44 playlistPanelVideo 94 menu 94 menuNavigationItem 427 menuServiceItem 426 notificationText 282 toggleMenuServiceItem 192 (+13 kinds), greyed 0, 975 ms
  browse FEmusic_home: HTTP 200, account taken, 531 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicThumbnail 50 musicTwoRowItem 8 thumbnail 8 menu 48 menuNavigationItem 246 menuServiceItem 142 notificationText 94 toggleMenuServiceItem 168 notificationAction 126 (+9 kinds), greyed 0, 590 ms
  browse next page: HTTP 200, account taken, 385 KB, singleColumnBrowseResults 1 tab 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 button 69 musicTwoRowItem 13 thumbnail 13 musicThumbnail 33 menu 33 menuNavigationItem 182 menuServiceItem 99 notificationText 66 toggleMenuServiceItem 113 notificationAction 93 (+6 kinds), greyed 0, 257 ms
  browse FEmusic_explore: HTTP 200, account taken, 909 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 grid 1 musicNavigationButton 51 musicCarouselShelf 5 musicCarouselShelfBasicHeader 5 button 5 musicTwoRowItem 48 thumbnail 48 musicThumbnail 108 menu 108 menuNavigationItem 562 menuServiceItem 216 (+7 kinds), greyed 0, 519 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 19 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 grid 3 musicNavigationButton 47 gridHeader 3 musicHeader 1, greyed 0, 272 ms
  browse FEmusic_charts: HTTP 200, account taken, 331 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicShelf 1 musicShelfDivider 1 musicSideAlignedItem 1 musicSortFilterButton 1 musicMultiSelectMenu 1 musicMenuTitle 1 musicMultiSelectMenuItem 70 musicMenuItemDivider 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicTwoRowItem 7 (+13 kinds), greyed 0, 289 ms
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
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Hayan Oh - Anime • 조회수 46만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'JoJo's Bizarre Adventure Op ' / '동영상 • Idk Pochiツ • 조회수 53만회' row watch, title watch, item id yes, play none, type UGC -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'SPIN' / 'Kroi • SPIN • 5:06' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda • JOJO'S BIZARRE ADVENTURE -The' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Roundabout (2008 Remaster)' / 'Yes • Fragile • 8:36' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (Bounce Remix)' / 'jason miller • Accel+ • 4:15' row watch, title watch, item id yes, play none, type ATV -> SONG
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
-20s want '走馬灯' / 'Vaundy' 297s on 'replica': took ATV '走馬灯' by 'Vaundy' 298s
```

### PASS · youtube music · start times: last songs
```
-290s warm-up: visitor id yes 221 ms, InnerTubeX built 13 ms
-288s video LEr8Z1tCSmk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 251) after 2467 ms [visitor id 210 ms, InnerTubeX answered 2099 ms, range past 1 MB came 157 ms]
```

### PASS · youtube music · ordinary YouTube: official audio of 'BLOODY STREAM'
```
signed in; songs asked without a token, as Premium's are
search: 19 rows, 19 official, 630 ms
- 'BLOODY STREAM' by 'Coda - Topic' 262s, official
- 'BLOODY STREAM (JOJO BIZARRE'S ADVENTURE)' by 'Tuuh - Topic' 93s, official
- 'BLOODY STREAM (instrumental)' by 'Coda - Topic' 261s, official
taken: hmpJqJLsR48 'BLOODY STREAM' by 'Coda - Topic' 262s, official
InnerTubeX without a token: itag 774 Opus 273kbps 48kHz, 8386477 bytes, InnerTubeX WEB_REMIX__nopo (signed in)
InnerTubeX WEB_REMIX__nopo (signed in) first range: 65536 bytes in 252 ms; past 1 MB: OK
InnerTubeX with a token: itag 774 Opus 273kbps 48kHz, 8386477 bytes, InnerTubeX WEB_REMIX__po (signed in)
InnerTubeX WEB_REMIX__po (signed in) first range: 65536 bytes in 12 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 8 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4240935 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 44 ms; past 1 MB: HTTP 403
```

### WARN · youtube music · ordinary YouTube: official audio of '唱'
```
signed in; songs asked without a token, as Premium's are
search: 19 rows, 9 official, 600 ms
- '【Ado】 Show（唱）' by 'Ado' 190s
- 'Ado – Show Lyrics | Ado「唱」歌詞 [Kanji/Romaji/Engli' by 'Uta Lab' 190s
- 'Ado「唱」(Show) | Fan-Made Anime MV / 非公式ファンMV' by 'Arigatou Gozaimasu' 190s
```

### PASS · youtube music · ordinary YouTube: official audio of 'Ditto'
```
signed in; songs asked without a token, as Premium's are
search: 19 rows, 16 official, 654 ms
- 'Ditto' by 'NewJeans' 186s, official
- 'Ditto – 250 Remix' by 'NewJeans' 202s, official
- 'ETA' by 'NewJeans' 152s, official
taken: V6TEcoNUmc8 'Ditto' by 'NewJeans' 186s, official
InnerTubeX without a token: itag 774 Opus 295kbps 48kHz, 6271413 bytes, InnerTubeX WEB_REMIX__nopo (signed in)
InnerTubeX WEB_REMIX__nopo (signed in) first range: 65536 bytes in 74 ms; past 1 MB: OK
InnerTubeX with a token: itag 774 Opus 295kbps 48kHz, 6271413 bytes, InnerTubeX WEB_REMIX__po (signed in)
InnerTubeX WEB_REMIX__po (signed in) first range: 65536 bytes in 12 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 9 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3005090 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 45 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · ordinary YouTube: a lyric video
```
signed in; songs asked without a token, as Premium's are
InnerTubeX without a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_REMIX__nopo (signed in)
InnerTubeX WEB_REMIX__nopo (signed in) first range: 65536 bytes in 43 ms; past 1 MB: OK
InnerTubeX with a token: itag 251 Opus 135kbps 48kHz, 4157062 bytes, InnerTubeX WEB_REMIX__po (signed in)
InnerTubeX WEB_REMIX__po (signed in) first range: 65536 bytes in 11 ms; past 1 MB: OK
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.65.10 first range: 65536 bytes in 7 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 129kbps 44.1kHz, 4240495 bytes, IOS 20.10.4)
IOS 20.10.4 first range: 65536 bytes in 38 ms; past 1 MB: HTTP 403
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
lrc.red 200, 46 lines, word sync true (73 ms)
lyrics-api.binimum.org 200, 1 results (780 ms)
```

### WARN · lyric video reading · recent readings
```
12-29 15:45 · auto · luv - 脳におまじないなme · no lyric video · 27 search hits
  note: asked: nothing usable found: search "luv 脳におまじないなme 한글 자막": no lyric video
  search: 12 results, 0 lyric videos
  search: 15 results, 0 lyric videos
12-29 15:17 · auto · HALLEY - Sugary · no lyric video · 33 search hits
  note: asked: nothing usable found: search "HALLEY Sugary 한글 자막": no lyric video
  search: 16 results, 0 lyric videos
  search: 17 results, 0 lyric videos
12-29 15:07 · auto · Geloomy - ibaraki(otefuki) · no lyric video · 23 search hits
  note: asked: nothing usable found: search "Geloomy ibaraki(otefuki) 한글 자막": no lyric video
  search: 12 results, 0 lyric videos
  search: 11 results, 0 lyric videos
12-29 15:03 · auto · Hitsujibungaku - Sugar · lines did not line up · 19 search hits, 219 frames, 50 Korean lines, 0 of 19 matched
  note: asked: nothing usable found: Maroon 5 sugar 가사/영어/한국 번역: 50 lines did not line up with these lyrics
  search: 19 results, 5 lyric videos
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 11 picture streams
  download: HTTP 403 at 0 MB
  watch: 225 frames on YouTube's page
  read: 225 frames, 73 Korean lines
  boxes left out: unsure 4, an unsure letter 24, not Korean 737, too short 0
  line 9.7 s (0.98): 나다쳤어자기야
  line 11.7 s (0.96): 마음이고장났어
  line 16.8 s (0.89): 네가 곁에없을 때면난앤지위축돼
  line 25.4 s (0.93): 난 너의 사랑에매달리고싶지않아
  line 27.6 s (0.95): 그저 너의사랑에녹아내리고싶어
  lines did not line up
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 8 picture streams
  download: HTTP 403 at 0 MB
  watch: 219 frames on YouTube's page
  read: 219 frames, 50 Korean lines
  boxes left out: unsure 23, an unsure letter 8, not Korean 281, too short 0
  line 8.5 s (0.98): 난 다쳤어,무너져 내려버렸지
  line 12.9 s (0.99): 난 너의 사랑이 필요해 사랑
  line 14.9 s (1.00): 필요해사랑
  line 17.0 s (1.00): 나는 너가 없을때면/나약해진 것 같아
  line 21.5 s (0.93): 년 내가 간청하게만들지/무릎을 꿇고 간청하게 만들지
  lines did not line up
12-29 14:59 · auto · luv - Spare · lines did not line up · 19 search hits, 180 frames, 22 Korean lines, 14 of 26 matched
  note: asked: nothing usable found: 올 리 없는 사람을 자꾸 기다릴 때 - Spare Key #팝송번역 #가사번역 #물건에담긴미련 #떠난사람기다림 #조용한그리움: 22 lines did not line up with these lyrics
  search: 19 results, 1 lyric videos
  player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player ANDROID_VR 1.62.27: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 picture streams
  player IOS 20.10.4: HTTP 200 OK, 3 picture streams
  download: HTTP 403 at 2 MB
  watch: 180 frames on YouTube's page
  read: 180 frames, 22 Korean lines
  boxes left out: unsure 16, an unsure letter 13, not Korean 75, too short 0
  line 16.7 s (0.91): 년내 집열쇠를 식탁에두고갔어
  line 21.8 s (0.92): 영수증이랑 잔돈옆에
  line 27.2 s (0.92): 거창한 말도없었어
  line 30.2 s (0.88): 내 이름조차안 불렀어
  line 35.5 s (0.98): 그작은열쇠하나가
  lined up: video -6.0 s, 14 of 26 lines, starts 0.9 s apart (middle)
  lines did not line up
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
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,778.7,1244.4
cover: 0.0,34.2,778.7,812.9
plateau: 8.0,834.4,770.7,1090.4
strip: 8.0,1120.4,770.7,1192.4
sheet: -973.3,-939.1,1752.0,1786.2
Canvas: clip 590x1280, shown 1.00
picture: shots/t1_cover.jpg
mirror seams: top: across 0.2, around 0.3, mirror texture 26.6; bottom: across 1.5, around 1.7, mirror texture 48.4; left: at the window's border; right: at the window's border
```

### PASS · transitions · 1. portrait: player · lyrics
```
window 779x1244 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,778.7,1244.4
cover: 28.0,46.2,92.0,110.2
plateau: 8.0,918.4,770.7,1174.4
sheet: -52.0,-33.8,172.0,190.2
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 3. split screen: split · cover
```
window 618x731 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pages: 0.0,0.0,307.1,730.7
pane: 311.1,0.0,618.2,730.7
cover: 311.1,34.2,618.2,341.3
plateau: 319.1,385.7,610.2,624.7
strip: 319.1,654.7,610.2,726.7
clip box: 311.1,0.0,618.2,730.7 (melt 0.0, plateau -299.1 from its edge)
sheet: -72.8,-349.7,1002.1,725.2
Canvas: clip 590x1280, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 0.6, around 0.5, mirror texture 3.4; bottom: across 3.9, around 5.4, mirror texture 42.1; left: across 1.0, around 0.7, mirror texture 0.7; right: at the window's border
```

### PASS · transitions · 3. split screen: split · lyrics
```
window 618x731 kind TABLET_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pages: 0.0,0.0,307.1,730.7
pane: 311.1,0.0,618.2,730.7
cover: 339.1,46.2,403.1,110.2
plateau: 319.1,469.7,610.2,708.7
clip box: 311.1,0.0,618.2,730.7 (melt 0.0, plateau -299.1 from its edge)
sheet: 259.1,-33.8,483.1,190.2
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. whole screen: player · cover
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 0.0,125.6,497.8,623.3
plateau: 576.0,289.3,1166.2,555.3
strip: 576.0,567.3,1166.2,623.3
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau 78.2 from its edge)
sheet: -622.2,-496.7,1120.0,1245.6
Canvas: clip 590x1280, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 1.0, around 0.9, mirror texture 43.2; bottom: across 1.0, around 1.0, mirror texture 28.6; left: at the window's border; right: across 0.5, around 0.5, mirror texture 6.8
```

### PASS · transitions · 4. whole screen: player · lyrics
```
window 1244x779 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=34.22222, bottom=48.0, gesture=48.0, left=0.0, right=0.0)
pane: 0.0,0.0,1244.4,778.7
cover: 66.2,34.2,431.6,399.7
plateau: 8.0,413.7,489.8,642.7
strip: 8.0,654.7,489.8,710.7
clip box: 0.0,0.0,497.8,778.7 (melt 24.9, plateau -489.8 from its edge)
sheet: -390.6,-422.6,888.4,856.5
picture: shots/t4_lyrics.jpg
```
