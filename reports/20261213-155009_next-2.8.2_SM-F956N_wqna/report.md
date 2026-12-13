# Siren Next self test 2.8.2 · SM-F956N
2026-12-13 15:48:01 GMT+09:00, 123 s

**1 fail · 4 warn · 53 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.8.2 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-13 15:44:33 closed by the user |  |
| INFO | device | speed | slow frames 2.7% of 13580, frame ms p50 10.5 / p95 27.0 / p99 53.5 (120 Hz) · start: first frame 0.59 s, home row 0.82 s, fresh row 0.89 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 29 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 181 frames · ok the player grew over 47 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 39 |  |
| WARN | playback | in-app player | page worst stand-still 1136 ms, stalls 1, other Siren players: none |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 119 today (60 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 317 |
| PASS | spotify | player state (/me/player) | answered | 254 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 409 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 208 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/58, albums 5/255, artists 5/147, public playlist 50 | 2162 |
| WARN | spotify | canvas | answered, no clip | 93 |
| WARN | player | skip trace | 3 of 3 presses brought another song |  |
| INFO | player | lyric clock | lyricClock: reports/min=37.6 meanErr=130ms snaps=17 |  |
| PASS | spotify | home recent | seen 3 places (front spotify:playlist, no name), app heard 4 songs, history asked 3 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 81 ms, page 971 ms, songs 1118 ms, web motion 224 ms, photo 143 ms) | 1574 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 0 | 1946 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 1735 |
| FAIL | youtube music | stream: video xP6iYISIocw (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 830 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 980 |
| PASS | youtube music | what the playing song is | YouTube Music song (official audio) |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video xP6iYISIocw: itag 774 Opus 265kbps 48kHz, 8305190 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top SONG, songs 20, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [], | 1996 |
| PASS | youtube music | fallback mode: last stand-ins | 24 events |  |
| PASS | lyrics | now playing: what was found | Web · LyricsPlus: 47 lines synced, 33 translated |  |
| PASS | lyrics | providers: the playing song | 3 providers, 31 candidates | 6930 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 1426 |
| WARN | lyric video reading | recent readings | last: no lyric video (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 38 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 585 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 61 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 3084 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 363 |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 3. unfolded: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| PASS | transitions | 4. landscape: split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 5. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. folded | 391x959dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 6. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.8.2 (code 106, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: JO☆STARS ～TOMMY,Coda,JIN～ - ジョジョ その血の記憶〜END OF THE WORLD〜 (YTM, 264 s, playing)
```

### INFO · device · crashes and freezes
```
12-13 15:44:33 · closed by the user · importance 125 · [REMOVE TASK] remove task
12-13 15:44:33 · unknown (16) · importance 125 · stop io.github.ihaival.siren.next due to killDueToPackageUpdate
12-13 12:29:28 · exited itself · importance 400 · stop io.github.ihaival.siren.next due to SPEG
```

### INFO · device · speed
```
slow frames 2.7% of 13580, frame ms p50 10.5 / p95 27.0 / p99 53.5 (120 Hz)
recorded over 200 s, 39 not measured
slow frames, avg ms: delay=15.1 anim=7.1 draw=9.5 sync=0.4 issue=12.1 swap=0.4 gpu=4.9 total=51.8
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 38 (36.9 MB)
lyrics rasters: 0.19 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.2, 13.1, 164.5
  plateau.face: 0.2, 2.5, 32.8
  Lyrics.drawRow: 0.1, 8.0, 20.2
  Lyrics.drawVertices: 0.0, 1.4, 7.5
  stage.mirror: 0.0, 0.2, 3.8
  canvas.ambient: 0.0, 0.1, 0.6
  Lyrics.layerCache: 0.0, 0.1, 0.0
main-thread log off (Settings > Debug)

this start: first frame 0.59 s, home row 0.82 s, fresh row 0.89 s
last starts:
  12-13 12:30 first frame 0.30 s, home row 42.52 s, fresh row 42.52 s
  12-13 15:44 first frame 0.59 s, home row 0.82 s, fresh row 0.89 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 0, lines rasterized 38 (36.9 MB)
lyrics rasters: 0.19 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
```

### INFO · player · layout now
```
window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 0.0,1037.9,391.1,1429.0
plateau: 8.0,1628.0,383.1,1828.0
strip: 8.0,1840.0,383.1,1912.0
sheet: -488.9,549.0,880.0,1917.9
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 544x544
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 29
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 181 frames
ok the player grew over 47 frames
info largest move of the pane in one frame 1063dp
info music bar 10–381dp → 10–381dp
```

### PASS · player · round · player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/r2_cover.jpg
mirror seams: top: across 3.6, around 3.6, mirror texture 44.6; bottom: across 0.2, around 2.4, mirror texture 2.0; left: at the window's border; right: at the window's border
```

### PASS · player · round · player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics.jpg
```

### INFO · player · round · player · lyrics, controls gone
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,724.0,383.1,924.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/r2_lyrics_quiet.jpg
```

### PASS · player · round · player · queue
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,42.4,383.1,186.4
strip: 8.0,194.4,383.1,266.4
sheet: -488.9,-419.0,880.0,949.9
picture: shots/r2_queue.jpg
```

### PASS · player · round · player · song info
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,42.4,383.1,186.4
strip: 8.0,194.4,383.1,266.4
sheet: -488.9,-419.0,880.0,949.9
picture: shots/r2_song_info.jpg
```

### INFO · playback · state and output
```
playing: true, position 101 s of 264 s
shuffle false, repeat OFF
output: this phone
from: PLAYLIST, up next 39 songs
in-app player (streaming scope): true
last fades (in-app player): out 118ms 8 steps, in 181ms 12 steps
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -209s answer no session
media keys and session (last 10): -206s connected io.github.ihaival.siren.next | -206s connected io.github.ihaival.siren.next | -205s connected com.widgets.music | -204s connected com.samsung.wearable.watch7plugin
output picks (last 10): none
```

### WARN · playback · in-app player
```
page heartbeat: last 7s ago, worst stand-still 1136ms, stalls over 1000ms: 1
heartbeats: -118s max gap 261ms [web: open.spotify] | -108s max gap 262ms [web: open.spotify] | -98s max gap 251ms [web: open.spotify] | -88s max gap 251ms [web: open.spotify] | -77s max gap 254ms [web: open.spotify] | -67s max gap 259ms [web: open.spotify] | -57s max gap 251ms [web: open.spotify] | -47s max gap 262ms [web: open.spotify] | -37s max gap 257ms [web: open.spotify] | -27s max gap 255ms [web: open.spotify] | -17s max gap 250ms [web: open.spotify] | -7s max gap 252ms [web: open.spotify]
states (last 40): -206s paused 16.8s 1VMB [web: open.spotify] | -206s paused 16.8s 1VMB [web: open.spotify] | -206s paused 16.8s 1VMB [web: open.spotify] | -205s paused 16.8s 1VMB [web: open.spotify] | -205s paused 16.8s 1VMB [web: open.spotify] | -205s paused 16.8s 1VMB [web: open.spotify] | -205s paused 16.8s 1VMB [web: open.spotify] | -205s paused 16.8s 1VMB [web: open.spotify] | -202s playing 0.0s 3puQ [web: open.spotify] | -202s playing 0.0s 3puQ [web: open.spotify] | -202s playing 0.0s 3puQ [web: open.spotify] | -202s playing 0.0s 3puQ [web: open.spotify] | -202s playing 0.0s 3puQ [web: open.spotify] | -202s playing 0.0s 3puQ [web: open.spotify] | -202s playing 0.0s 3puQ [web: open.spotify] | -201s playing 0.0s 3puQ [web: open.spotify] | -201s playing 0.0s 3puQ [web: open.spotify] | -199s playing 1.8s 3puQ [web: open.spotify] | -199s playing 2.1s 3puQ [web: open.spotify] | -199s paused 2.5s 3puQ [web: open.spotify] | -199s paused 2.5s 3puQ [web: open.spotify] | -113s playing 0.0s 3puQ [web: open.spotify] | -113s playing 0.0s 3puQ [web: open.spotify] | -113s playing 0.0s 3puQ [web: open.spotify] | -113s playing 0.0s 3puQ [web: open.spotify] | -113s playing 0.0s 3puQ [web: open.spotify] | -113s playing 0.0s 3puQ [web: open.spotify] | -112s playing 1.0s 3puQ [web: open.spotify] | -112s playing 1.0s 3puQ [web: open.spotify] | -107s paused 5.7s 3puQ [web: open.spotify] | -107s paused 5.7s 3puQ [web: open.spotify]
commands (last 40): -208s connect() by Handler.handleCallback:1095 | -207s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -202s sirenRestoreVol() by SpotifyPlayback.:737 [web: open.spotify] | -199s pause() by SpotifyPlayback.yieldToOther:189 [web: open.spotify] | -114s sirenFade(0, 110, 'out') by SpotifyPlayback.:737 [web: open.spotify] | -113s sirenFade(1, 180, 'in') by Handler.handleCallback:1095 [web: open.spotify] | -107s pause() by SpotifyPlayback.yieldToOther:189 [web: open.spotify]
Spotify answers (last 20): -209s no session playing=null -> no session: paused
hidden web pages now: open.spotify
new web pages held for a song start: 0
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: none
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 1 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 119 requests, 60 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /playlists/37i9dQZF1DX7gGgYckDfuN/items
today by kind:
  36  PUT /me/player/play
  11  GET /playlists/*
  11  GET /search
  10  GET /me/player
  9  GET /me/top/tracks
  8  GET /me/albums
  7  GET /me/player/queue
  5  GET /me/top/artists
  5  GET /me/following
  4  GET /me/player/recently-played
  3  GET /me/tracks
  2  PUT /me/player
  2  GET /me
  2  GET /me/player/devices
  1  GET /playlists/*/items
  1  GET /me/playlists
  1  POST /me/playlists
  1  POST /playlists/*/items
this run by kind:
  2  PUT /me/player/play
  1  PUT /me/player
  1  GET /me/player/devices
  1  GET /playlists/*
  1  GET /me/player
  1  GET /me/player/queue
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1181 kept, pages web 0 / developer API 0, whole reads 0, cut short 0
pregen: idle, job no run this start
stopped: no
```

### PASS · spotify · web player library (signed in)
```
queries: canvas=default, fetchLibraryTracks=learned, fetchPlaylist=default, getAlbum=default, libraryV3=learned, queryAlbumTracks=default, queryArtistDiscographyAll=default, queryArtistOverview=default, searchAlbums=default, searchDesktop=default, searchTracks=default
empty web answers not used: 0
```

### WARN · spotify · canvas
```
setting: wifi, page usable: true, web signed in: true
record: 9 with a clip, 13 none
last question: none yet
last skipped: no Spotify song for this YouTube Music song
clip player: opens 2, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 9 judged
  0E0kxko3i9b5JxxMoGH3At: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  747LeNCUC3bF2h43E73rFh: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7dnWnoPBPvQvXWAu6hVmx6: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1VMBapbhHidf6ALFszT7w1: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  Distant Dreamer / Duffy: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0eO2zq5fjPt41BreFmiIKw: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  6TEftSkmWdTm1EpThnwqh6: none (29 frames) [asked 202x360, got 202x359, read 29/29]
  3CIyK1V4JEJkg02E4EJnDl: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  4ZXGrwziSkZg7vu9MojiYn: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  1VMBapbhHidf6ALFszT7w1: plain (first song)
  3puQsyxs4ZCgCzt8GQHpNW: plain (player shut)
  U0TXIXTzJEY: dissolve
  xP6iYISIocw: slide
  3puQsyxs4ZCgCzt8GQHpNW: plain (player shut)
  U0TXIXTzJEY: slide
  xP6iYISIocw: slide
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 24 / 50 / 76 %
clip changes:
  7dnWnoPBPvQvXWAu6hVmx6: slide, came in as cover, first frame cover, clip's first picture 1160 ms at 10 ms
  -: slide, came in as no clip, first frame cover, clip's first picture -
  7dnWnoPBPvQvXWAu6hVmx6: slide, came in as cover, first frame cover, clip's first picture 484 ms at 5 ms
  -: slide, came in as no clip, first frame cover, clip's first picture -
probe: ok none ()
```

### WARN · player · skip trace
```
⏭ slide · asked 0 ms · state 194 ms · screen 277 ms · art whole · expected spotify:3qzkfEqjbRJ2kWyT6uebt8 · player next spotify:5viPEz1dLOhTXNEeZEscGH · came ytm:xP6iYISIocw (OTHER SONG)
⏭ slide · asked 0 ms · state 146 ms · screen 187 ms · art whole · expected spotify:5viPEz1dLOhTXNEeZEscGH · player next spotify:5viPEz1dLOhTXNEeZEscGH · came ytm:U0TXIXTzJEY (OTHER SONG)
⏭ slide · asked 0 ms · state 116 ms · screen 302 ms · art whole · expected spotify:3qzkfEqjbRJ2kWyT6uebt8 · player next spotify:5viPEz1dLOhTXNEeZEscGH · came ytm:xP6iYISIocw (OTHER SONG)
```

### PASS · spotify · home recent
```
seen 3 places (front spotify:playlist, no name), app heard 4 songs, history asked 3 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 1974 KB)
artist releases: none yet
last artist times: none since the app started
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: JO☆STARS ～TOMMY,Coda,JIN～ —  (YTM); stores in turn kr, us, jp; answer from jp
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
web player token: token read, ends in 84464 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 0 albums with a moving cover, 0 without; setting on; over Canvas (debug switch) off; song playing: no moving cover, Canvas said none; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: -
```

### FAIL · youtube music · stream: video xP6iYISIocw (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4267881 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 4267881 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 90 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 49 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 72 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 57 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 79 ms; past 1 MB: OK
```

### PASS · youtube music · what the playing song is
```
MUSIC_VIDEO_TYPE_ATV
```

### PASS · youtube music · signed-in player (InnerTubeX)
```
PO tokens: minted 0
```

### PASS · youtube music · search answer: rows as they came
```
search 'BLOODY STREAM Coda'
signed in, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 25 rows (0 without an id)
  'Coda - Bloody Stream Acousti' / 'Agunkinz • 조회수 27만회 • 4:27' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM - JoJo's Bizar' / 'Anime Pro - Anime on Piano • 조회수 24만' row watch, title watch, item id yes, play none, type UGC -> SONG
  'Coda - bloody stream (Slowed' / 'Dera • 조회수 74만회 • 5:01' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Op ' / '동영상 • Idk Pochiツ • 조회수 50만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo's Bizarre Adventure Ope' / '동영상 • Hayan Oh - Anime • 조회수 45만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'JOJO SONO CHINO SADAME' / '노래 • 富永TOMMY弘明' row watch, title watch, item id yes, play none, type ATV -> SONG
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'Bloody Stream (JoJo's Bizarr' / 'HypuMusic • Anime Lofi • 2:28' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (From "Jojo`s ' / 'Onari Miu • Anime Love (Nightcore) •' row watch, title watch, item id yes, play none, type ATV -> SONG
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM +4Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -3Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM +3Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'SPIN' / 'Kroi • SPIN • 5:06' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -1Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM(オルゴール)' / 'Mutsuhiro Nishiwaki • アニソンベスト Vol.12' row watch, title watch, item id yes, play none, type ATV -> SONG
--- the same without the account ---
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 14 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.07만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2529만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 458회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'JoJo's Bizarre Adventure' / '재생목록 • YouTube Music • 79곡' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'SiIvagunner - Rips Featuring' / '재생목록 • Piksita • 조회수 1만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'RadicalOrganix' / '프로필 • @radicalorganix6233' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top SONG, songs 20, videos 0, artists 4, albums 3, playlists 5; plain: 1 card, shelves [], 29 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-164s want '裏切り者のレクイエム - Giorno Ver.' / 'Yugo Kanno' 219s: took ATV '裏切り者のレクイエム Diavolo Ver. - Uragirimonono ' by 'Yugo Kanno' 0s (from its album's page)
-162s list #5 of 45 stands in (dir 0, found out now)
-130s want 'ジョジョ〜その血の運命' / 'Hiroaki Tommy Tominaga' 262s: took ATV 'ジョジョ～その血の運命～ (原曲歌手:富永TOMMY弘明)' by '歌っちゃ王' 263s
-130s want 'STAND PROUD' / 'Jin Hashimoto' 278s: took ATV 'STAND PROUD' by '橋本仁' 279s
-127s want 'ダイヤモンドは砕けない〜メインテーマ〜' / 'Yugo Kanno' 247s: took ATV 'ダイヤモンドは砕けない～メインテーマ～ - Diamond is unbreak' by 'Yugo Kanno' 0s (from its album's page)
-126s want 'ジョジョ その血の記憶〜END OF THE WORLD〜' / 'JO☆STARS 〜TOMMY,Coda,JIN〜' 263s: took ATV 'ジョジョ その血の記憶〜END OF THE WORLD〜' by 'JO☆STARS ～TOMMY,Coda,JIN' 264s
-126s want '高潔なる教皇' / 'Yugo Kanno' 174s: took ATV '高潔なる教皇 - Kouketsunaru Kyoukou' by 'Yugo Kanno' 175s
-125s want 'CRAZY NOISY BIZARRE TOWN' / 'THE DU' 186s: took ATV 'CRAZY NOISY BIZARRE TOWN' by 'THE DU' 187s
-123s want 'chase' / 'batta' 145s: took ATV 'chase' by 'batta' 0s (from its album's page)
-121s want 'Great Days' / 'Karen Aoki' 243s: took ATV 'Great Days' by 'Karen Aoki 및 Daisuke Has' 0s (from its album's page)
-120s want 'YOU ARE MY WOMAN/アレックス・リード(Song by ハセガワダイスケ)' / 'Yugo Kanno' 84s: took ATV 'YOU ARE MY WOMAN/アレックス･リード(Song by ハセガワダ' by 'Yugo Kanno' 85s
-120s list #4 of 45 stands in (dir 1, Spotify went on, found out now)
-120s want 'ジョジョ〜その血の運命〜 - Archetype Mix Ver.' / 'Hiroaki Tommy Tominaga' 266s: took ATV 'ジョジョ〜その血の運命〜 Archetype Mix Ver.' by 'HIROAKI TOMMY TOMINAGA' 267s
-119s want 'BLOODY STREAM - 〜mito remix ver.〜' / 'Coda' 309s: took ATV 'BLOODY STREAM ～mito remix ver.～' by 'Coda' 310s
-119s want 'STAND PROUD - Dramatic Ver.' / 'Jin Hashimoto' 309s: took ATV 'STAND PROUD Dramatic Ver.' by 'JIN HASHIMOTO' 310s
-117s want 'アク役◇協奏曲' / 'Yugo Kanno' 245s: took ATV 'アク役◇協奏曲 - Akuyaku Kyousoukyoku' by 'Yugo Kanno' 246s
-117s want 'CRAZY NOISY BIZARRE TOWN - EDM ARRANGE VER.' / 'THE DU' 187s: took ATV 'CRAZY NOISY BIZARRE TOWN' by 'THE DU' 187s
-116s want 'ダイヤモンドは砕けない〜スタンド発動〜' / 'Yugo Kanno' 190s: took ATV 'ダイヤモンドは砕けない～スタンド発動～ - Diamond is unbreak' by 'Yugo Kanno' 191s
-116s want 'FINDING THE TRUTH' / 'Coda' 237s: took ATV 'FINDING THE TRUTH' by 'Coda' 238s
-115s want 'Fire of Soul' / 'Hiroaki Tommy Tominaga' 269s: took ATV 'Fire of Soul' by 'HIROAKI TOMMY TOMINAGA' 270s
-115s list #5 of 45 stands in (dir 1)
-115s want 'Star Platinum' / 'Jin Hashimoto' 250s: took ATV 'Star Platinum' by 'JIN HASHIMOTO' 251s
-14s want 'Crazy my Beat' / 'Coda' 269s: took ATV 'Crazy my Beat' by 'Coda' 270s
-14s want '未来への遺産-Jonathan's Ballad-' / 'Hiroaki Tommy Tominaga' 404s: took ATV '未来への遺産-Jonathan's Ballad-' by 'HIROAKI TOMMY TOMINAGA' 405s
```

### PASS · lyrics · now playing: what was found
```
JO☆STARS ～TOMMY,Coda,JIN～ - ジョジョ その血の記憶〜END OF THE WORLD〜
source: Web · LyricsPlus, 47 lines, synced true, word timing true, translated lines 33, pronunciation true
credit lines: 0, first sung line at 0 ms, made for a 264 s recording (song 264 s)
linked by hand: no
last lines: 249216ms オラオラオラオラ | 250067ms オラオラオラオラ | 250456ms オラオラオラオラ オラ
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyrics lookup times:
BLOODY STREAM: first 2.4 s, all 3.4 s (translation)
synced sources over the last songs:
apple_ttml: shown 0, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
lyricsplus: shown 1, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
betterlyrics: shown 0, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
portato: shown 0, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
unison: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
ytm_lyrics: shown 0, answered 0, nothing 1, not waited for 0, skipped 0 (of 1 songs)
netease: shown 0, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
lrclib: shown 0, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
qq: shown 0, answered 0, nothing 0, not waited for 1, skipped 0 (of 1 songs)
kugou: shown 0, answered 1, nothing 0, not waited for 0, skipped 0 (of 1 songs)
```

### PASS · lyrics · providers: the playing song
```
JO☆STARS ～TOMMY,Coda,JIN～ - ジョジョ その血の記憶〜END OF THE WORLD〜
LRCLIB: 20
NetEase: 10
Genius: 1
best: LRCLIB · JO☆STARS~TOMMY,Coda,JIN~ - ジョジョ その血の記憶〜end of THE WORLD〜 (264 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (705 ms)
lyrics-api.binimum.org 200, 1 results (721 ms)
```

### WARN · lyric video reading · recent readings
```
12-13 15:44 · auto · Yugo Kanno - Theme of Stone Ocean · no lyric video · 0 search hits
  note: asked: nothing usable found: search "Yugo Kanno Theme of Stone Ocean 한글 자막": no lyric video
  search: 0 results, 0 lyric videos
  search: 0 results, 0 lyric videos
12-13 12:58 · auto · Yugo Kanno - Canzoni preferite · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-13 12:55 · auto · Yugo Kanno - ダイヤモンドは砕けない～メインテーマ～ - Diamond is unbreakable - Main Theme · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-13 12:54 · auto · Yugo Kanno - Theme of Stone Ocean · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
12-13 12:49 · auto · Vaundy - Audio 008 · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
```

### PASS · lyric video reading · models
```
ocr_det_v3.onnx: 2429873 bytes, SHA-256 as pinned
ocr_rec_ko_v5.onnx: 13401252 bytes, SHA-256 as pinned
ocr_rec_ko_v5_dict.txt: 47451 bytes, SHA-256 as pinned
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
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,113.1,895.3,309.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 0.8, around 1.1, mirror texture 15.4
```

### PASS · transitions · 1. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 16.0,321.1,391.1,374.8
strip: 496.0,321.1,944.0,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau -375.1 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. portrait: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/t2_cover.jpg
mirror seams: top: across 3.6, around 3.6, mirror texture 44.6; bottom: across 0.2, around 2.4, mirror texture 2.0; left: at the window's border; right: at the window's border
```

### PASS · transitions · 2. portrait: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. unfolded: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,57.8,749.9,430.7
plateau: 384.9,589.7,741.9,772.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-408.4,1216.1,896.9
picture: shots/t3_cover.jpg
mirror seams: top: across 3.6, around 3.7, mirror texture 44.3; bottom: across 0.2, around 4.2, mirror texture 2.2; left: across 0.2, around 0.6, mirror texture 11.0; right: at the window's border
```

### PASS · transitions · 3. unfolded: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,641.7,741.9,824.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 4. landscape: split · cover
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 441.0,29.9,870.0,458.9
plateau: 446.4,466.9,864.7,649.9
strip: 446.4,661.9,864.7,733.9
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: -95.2,-506.4,1406.3,995.1
picture: shots/t4_cover.jpg
mirror seams: top: across 3.5, around 3.4, mirror texture 44.4; bottom: across 0.2, around 2.1, mirror texture 1.8; left: across 0.3, around 0.9, mirror texture 20.9; right: at the window's border
```

### PASS · transitions · 4. landscape: split · lyrics
```
window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,434.4,749.9
pane: 438.4,0.0,872.7,749.9
cover: 466.4,41.9,530.4,105.9
plateau: 446.4,518.9,864.7,701.9
strip: 446.4,713.9,864.7,785.9 content=0.0
clip box: 438.4,0.0,872.7,749.9 (melt 0.0, plateau -426.4 from its edge)
sheet: 386.4,-38.1,610.4,185.9
picture: shots/t4_lyrics.jpg
```

### PASS · transitions · 5. portrait: split · cover
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 376.9,57.8,749.9,430.7
plateau: 384.9,589.7,741.9,772.7
strip: 384.9,784.7,741.9,856.7
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: -89.2,-408.4,1216.1,896.9
picture: shots/t5_cover.jpg
mirror seams: top: across 3.6, around 3.7, mirror texture 44.3; bottom: across 0.2, around 4.2, mirror texture 2.2; left: across 0.2, around 0.6, mirror texture 11.0; right: at the window's border
```

### PASS · transitions · 5. portrait: split · lyrics
```
window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=37.979797, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,372.9,872.7
pane: 376.9,0.0,749.9,872.7
cover: 404.9,50.0,468.9,114.0
plateau: 384.9,641.7,741.9,824.7
strip: 384.9,836.7,741.9,908.7 content=0.0
clip box: 376.9,0.0,749.9,872.7 (melt 0.0, plateau -364.9 from its edge)
sheet: 324.9,-30.0,548.9,194.0
picture: shots/t5_lyrics.jpg
```

### PASS · transitions · 6. folded: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/t6_cover.jpg
mirror seams: top: across 3.6, around 3.6, mirror texture 44.6; bottom: across 0.2, around 2.4, mirror texture 2.0; left: at the window's border; right: at the window's border
```

### PASS · transitions · 6. folded: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 97.8,0.0,293.3,195.6
plateau: 8.0,187.2,383.1,397.2
strip: 8.0,409.2,383.1,473.2
sheet: -146.7,-244.4,537.8,440.0
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 1.7, around 5.9, mirror texture 21.8; right: across 1.4, around 7.9, mirror texture 13.0
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,231.2,383.1,441.2
strip: 8.0,453.2,383.1,517.2 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t7_lyrics.jpg
```

### PASS · transitions · 8. whole screen: player · cover
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 0.0,69.9,391.1,461.0
plateau: 8.0,660.0,383.1,860.0
strip: 8.0,872.0,383.1,944.0
sheet: -488.9,-419.0,880.0,949.9
picture: shots/t8_cover.jpg
mirror seams: top: across 3.6, around 3.6, mirror texture 44.6; bottom: across 0.2, around 2.4, mirror texture 2.0; left: at the window's border; right: at the window's border
```

### PASS · transitions · 8. whole screen: player · lyrics
```
window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pane: 0.0,0.0,391.1,960.0
cover: 28.0,50.4,92.0,114.4
plateau: 8.0,712.0,383.1,912.0
strip: 8.0,924.0,383.1,996.0 content=0.0
sheet: -52.0,-29.6,172.0,194.4
picture: shots/t8_lyrics.jpg
```
