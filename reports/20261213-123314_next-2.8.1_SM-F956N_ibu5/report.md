# Siren Next self test 2.8.1 · SM-F956N
2026-12-13 12:31:21 GMT+09:00, 110 s

**0 fail · 5 warn · 48 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.8.1 · SM-F956N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 12-13 12:29:28 exited itself |  |
| INFO | device | speed | slow frames 5.6% of 6499, frame ms p50 12.0 / p95 36.0 / p99 58.0 (120 Hz) · start: first frame 0.30 s, home row 42.52 s, fresh row 42.52 s |  |
| INFO | device | lyrics page frames | lyrics page not shown since the last report: open it for a minute, then run again |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 6 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 165 frames · ok the player grew over 32 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | gone by themselves after about 2.3 s |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 31 |  |
| WARN | playback | in-app player | page worst stand-still 1146 ms, stalls 1, other Siren players: none |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 48 today (43 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 23 / developer API 1, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 87 |
| PASS | spotify | player state (/me/player) | answered | 278 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 339 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 217 |
| PASS | spotify | web player library (signed in) | liked 5/1181, playlists 5/57, albums 5/255, artists 5/147, public playlist 50 | 1172 |
| WARN | spotify | canvas | answered, no clip | 127 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=1.2 meanErr=116ms snaps=4 |  |
| PASS | spotify | home recent | seen 2 places (front spotify:album), app heard 0 songs, history asked 1 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null), photo 197 KB (search jp 99 ms, songs 21 ms, page 1000 ms, web motion 0 ms, photo 144 ms) | 1246 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1617908569, video on the page (motionDetailSquare, motionDetailTall), 29 variants, picked 1080x1080 avc1, one file .mp4, 16.0 s, 6187 KB; web: token: ‹hidden› page: HTTP 301; kept 0 | 3766 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1617908569: notes from modalPresentationDescriptor.paragraphText (short 0, whole 1793 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(1793), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(66); kept 0 | 3379 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 1074 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 641 |
| WARN | youtube music | signed-in player (InnerTubeX) | signed out: 128 kbps only; last: no song asked yet |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | lyrics | now playing: what was found | Web · NetEase: 60 lines synced, 58 translated |  |
| PASS | lyrics | providers: the playing song | 5 providers, 47 candidates | 4644 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 787 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 1 found) |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1192 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 638 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 222 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2492 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet |  |
| PASS | transitions | 1. landscape | 959x391dp, kept |  |
| PASS | transitions | 1. landscape: player · cover | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. landscape: player · lyrics | window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. portrait | 391x959dp, kept |  |
| PASS | transitions | 2. portrait: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 2. portrait: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. unfolded | 749x872dp, kept |  |
| PASS | transitions | 3. unfolded: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 3. unfolded: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 4. landscape | 872x749dp, kept |  |
| PASS | transitions | 4. landscape: split · cover | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 4. landscape: split · lyrics | window 873x750 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 5. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 5. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. folded | 391x959dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 6. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| WARN | transitions | 7. split screen: player · cover | a hard line where the mirror meets the cover |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.8.1 (code 105, fast)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Imagine Dragons, JID, Arcane, League of Legends - Enemy (with JID) - from the series Arcane League of Legends (SPOTIFY, 173 s, playing)
```

### INFO · device · crashes and freezes
```
12-13 12:29:28 · exited itself · importance 400 · stop io.github.ihaival.siren.next due to SPEG
```

### INFO · device · speed
```
slow frames 5.6% of 6499, frame ms p50 12.0 / p95 36.0 / p99 58.0 (120 Hz)
recorded over 112 s, 0 not measured
slow frames, avg ms: delay=10.9 anim=3.9 draw=4.9 sync=0.4 issue=13.2 swap=0.4 gpu=3.8 total=39.2
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 10 (10.9 MB)
lyrics rasters: 0.09 lines / s, evicted before drawn 0; poured backgrounds blurred 0
after lyrics seeks: none
lyrics auto measurement: not run, RenderThread sample: not taken
sections (avg ms, max ms, ms in slow frames):
  stage: 0.1, 4.7, 28.1
  plateau.face: 0.1, 3.7, 16.9
  Lyrics.drawRow: 0.1, 2.4, 15.4
  Lyrics.drawVertices: 0.0, 1.3, 4.8
  stage.mirror: 0.0, 0.1, 1.3
  Lyrics.layerCache: 0.0, 0.1, 0.1
main-thread log off (Settings > Debug)

this start: first frame 0.30 s, home row 42.52 s, fresh row 42.52 s
last starts:
  12-13 12:30 first frame 0.30 s, home row 42.52 s, fresh row 42.52 s
```

### INFO · device · lyrics page frames
```
lyrics drawing: captions drawn 0 (reading the clock 0), line layers now 1, lines rasterized 10 (10.9 MB)
lyrics rasters: 0.09 lines / s, evicted before drawn 0; poured backgrounds blurred 0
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
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 6
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 165 frames
ok the player grew over 32 frames
info largest move of the pane in one frame 986dp
info music bar 64–327dp → 64–327dp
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
Canvas: clip 720x1280, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 0.5, around 0.4, mirror texture 10.2; bottom: across 0.3, around 0.1, mirror texture 12.0; left: at the window's border; right: at the window's border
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
playing: true, position 30 s of 173 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 31 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): -104s answer no session
media keys and session (last 10): -101s connected io.github.ihaival.siren.next | -100s connected io.github.ihaival.siren.next | -100s connected com.samsung.wearable.watch7plugin | -99s connected com.widgets.music
output picks (last 10): none
```

### WARN · playback · in-app player
```
page heartbeat: last 4s ago, worst stand-still 1146ms, stalls over 1000ms: 1
heartbeats: -94s max gap 926ms [web: google search, open.spotify] | -84s max gap 1146ms [web: google search, open.spotify] | -74s max gap 318ms [web: open.spotify] | -64s max gap 768ms [web: google search, open.spotify] | -54s max gap 1000ms [web: open.spotify] | -44s max gap 383ms [web: google search, open.spotify] | -34s max gap 318ms [web: open.spotify] | -24s max gap 264ms [web: google search, open.spotify] | -14s max gap 250ms [web: open.spotify] | -4s max gap 381ms [web: open.spotify]
states (last 40): -101s paused 5.9s 2Q0f [web: open.spotify] | -101s paused 5.9s 2Q0f [web: open.spotify] | -100s paused 5.9s 2Q0f [web: open.spotify] | -100s paused 5.9s 2Q0f [web: open.spotify] | -99s paused 5.9s 2Q0f [web: open.spotify] | -99s paused 5.9s 2Q0f [web: open.spotify] | -99s paused 5.9s 2Q0f [web: open.spotify] | -98s paused 5.9s 2Q0f [web: google search, open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -49s playing 0.0s 3CIy [web: open.spotify] | -48s playing 0.0s 3CIy [web: open.spotify] | -47s playing 1.2s 3CIy [web: open.spotify] | -47s playing 1.2s 3CIy [web: open.spotify] | -18s playing 30.2s 3CIy [web: open.spotify] | -18s playing 30.2s 3CIy [web: open.spotify]
commands (last 40): -103s connect() by Handler.handleCallback:1095 | -102s activateElement() by Handler.handleCallback:1095 [web: open.spotify] | -50s sirenRestoreVol() by SpotifyPlayback.:737 [web: open.spotify]
Spotify answers (last 20): -104s no session playing=null -> no session: paused
hidden web pages now: open.spotify
new web pages held for a song start: 2
other Siren apps installed: io.github.ihaival.siren
other Siren players on this Spotify account: none
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 36 (failed 0)
web sign-in (last 30): -99s opened | -99s page accounts.spotify.com | -83s page open.spotify.com | -83s signed in
```

### INFO · spotify · requests (today and this run)
```
today: 48 requests, 43 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /playlists/37i9dQZF1DX7gGgYckDfuN/items
today by kind:
  11  GET /search
  7  GET /me/albums
  6  GET /playlists/*
  6  GET /me/top/tracks
  4  GET /me/top/artists
  4  GET /me/following
  2  GET /me/player/recently-played
  1  GET /me/player
  1  PUT /me/player
  1  GET /me/tracks
  1  GET /playlists/*/items
  1  GET /me/player/queue
  1  GET /me
  1  PUT /me/player/play
  1  GET /me/player/devices
this run by kind:
  11  GET /search
  7  GET /me/albums
  6  GET /me/top/tracks
  6  GET /playlists/*
  4  GET /me/top/artists
  4  GET /me/following
  2  GET /me/player/recently-played
  1  GET /me/player/devices
  1  GET /playlists/*/items
  1  GET /me/tracks
  1  PUT /me/player
  1  PUT /me/player/play
  1  GET /me
  1  GET /me/player
  1  GET /me/player/queue
```

### INFO · spotify · liked list and songs made ahead
```
liked list: 1181 kept, pages web 23 / developer API 1, whole reads 1, cut short 0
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
record: 3 with a clip, 3 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 3, errors 0, reopened 0, surface back 0
canvas now: clip 720x1280 pic 0,0,720,1280
canvas bands: 0 banded / 3 judged
  My Life / Imagine Dragons: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  Enemy (with JID) - from the series Arcane League of Legends / Imagine Dragons, JID, Arcane, League of Legends: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  Lonely / Imagine Dragons: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 0 %
stage changes:
  2Q0fRmDT1rIzDYvpwhLAXW: plain (first song)
  3CIyK1V4JEJkg02E4EJnDl: plain (player shut)
flip: face = cover, frames 80, cover frames 0, one-frame jumps 0
clip changes:
  3CIyK1V4JEJkg02E4EJnDl: no slide, came in as cover, first frame cover, clip's first picture 386 ms at 17 ms
  -: no slide, came in as old clip held, first frame old clip held, clip's first picture -
  3CIyK1V4JEJkg02E4EJnDl: no slide, came in as cover, first frame cover, clip's first picture 280 ms at 26 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
  3CIyK1V4JEJkg02E4EJnDl: no slide, came in as still, first frame still, clip's first picture 284 ms at 25 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok none ()
```

### PASS · spotify · home recent
```
seen 2 places (front spotify:album), app heard 0 songs, history asked 1 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: Imagine Dragons: found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9)
my artists kept: 0 / 0, 0 KB (others 630 KB)
artist releases: none yet
last artist times: playing song, Imagine Dragons (early): search us 84 ms, songs 61 ms, page 1410 ms, web motion 0 ms, colours drawn at 1504 ms, photo drawn at 1674 ms, logo drawn at 1674 ms
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: Imagine Dragons, JID, Arcane, League of Legends — Mercury - Acts 1 & 2 (SPOTIFY)
  apple motion: album 1617908569, video on the page (motionDetailSquare, motionDetailTall), 29 variants, picked 1080x1080 avc1, one file .mp4, 16.0 s, 6187 KB
  motionDetailSquare: https://mvod.itunes.apple.com/itunes-assets/HLSMusic112/v4/7e/fc/be/7efcbe5e-ff7b-bbcd-e28f-5c783d3caf8e/P469567195_defa
  motionDetailTall: https://mvod.itunes.apple.com/itunes-assets/HLSMusic112/v4/9e/a3/3b/9ea33b9d-d47a-391c-e1dd-b89cfdebb3f7/P469566107_defa
  variant 768x768 avc1.64001f
  variant 768x768 hvc1.2.20000000.L123.B0
  variant 360x360 avc1.64001f
  variant 408x408 avc1.64001f
  variant 456x456 avc1.64001f
  variant 486x486 avc1.64001f
  variant 486x486 avc1.64001f
  variant 486x486 avc1.64001f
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
web player token: no token (browse page: HTTP 301)
  song playing: web: token: ‹hidden› page: HTTP 301
  known album: web: token: ‹hidden› page: HTTP 301
store: 0 albums with a moving cover, 0 without; setting on; over Canvas (debug switch) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: album 1617908569: notes from modalPresentationDescriptor.paragraphText (short 0, whole 1793 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(1793), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(66)
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: album: no album with the same artist and name (0 results); token: ‹hidden› page: HTTP 301
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 135 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 53 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 39 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 78 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 46 ms; past 1 MB: OK
```

### WARN · youtube music · signed-in player (InnerTubeX)
```
PO tokens: not started
```

### PASS · lyrics · now playing: what was found
```
Imagine Dragons, JID, Arcane, League of Legends - Enemy (with JID) - from the series Arcane League of Legends
source: Web · NetEase, 60 lines, synced true, word timing true, translated lines 58, pronunciation false
credit lines: 2, first sung line at 0 ms, made for a 173 s recording (song 173 s)
linked by hand: no
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 54 lines, word sync false, 773 ms, isrc from deezer, tr=- tl=-
lyrics lookup times:
Dance with STEEL BALL RUN: first 1.8 s, all 19.5 s (translation)
Theme of Stone Ocean: first 1.9 s, all 28.3 s
Heaven’s falling down: first 0.8 s, all 15.0 s (translation)
Enemy (with JID) - from the se: first 2.3 s, all 11.0 s (translation)
My Life: first 1.8 s, all 33.3 s (translation)
Lonely: first 1.8 s, all 7.7 s (translation)
synced sources over the last songs:
apple_ttml: shown 1, answered 4, nothing 2, not waited for 0, skipped 0 (of 6 songs)
lyricsplus: shown 1, answered 4, nothing 2, not waited for 0, skipped 0 (of 6 songs)
betterlyrics: shown 0, answered 3, nothing 3, not waited for 0, skipped 0 (of 6 songs)
portato: shown 2, answered 4, nothing 2, not waited for 0, skipped 0 (of 6 songs)
unison: shown 0, answered 0, nothing 6, not waited for 0, skipped 0 (of 6 songs)
ytm_lyrics: shown 0, answered 0, nothing 6, not waited for 0, skipped 0 (of 6 songs)
netease: shown 2, answered 3, nothing 2, not waited for 1, skipped 0 (of 6 songs)
lrclib: shown 0, answered 5, nothing 1, not waited for 0, skipped 0 (of 6 songs)
qq: shown 0, answered 3, nothing 0, not waited for 3, skipped 0 (of 6 songs)
kugou: shown 0, answered 3, nothing 3, not waited for 0, skipped 0 (of 6 songs)
```

### PASS · lyrics · providers: the playing song
```
Imagine Dragons, JID, Arcane, League of Legends - Enemy (with JID) - from the series Arcane League of Legends
Apple Music (lrc.red): 4
NetEase: 10
LRCLIB: 20
QQ Music: 8
Genius: 5
best: Apple Music (lrc.red) · Imagine Dragons, JID, Arcane, League of Legends Music - Enemy (from the series Arcane League of Legends) (173 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (156 ms)
lyrics-api.binimum.org 200, 1 results (632 ms)
```

### INFO · lyric video reading · recent readings
```
12-13 12:30 · auto · Yugo Kanno - Theme of Stone Ocean · waits for charging
  note: not asked: waits for charging (Settings > Lyrics)
```

### WARN · lyric video reading · models
```
ocr_det_v3.onnx: not downloaded
ocr_rec_ko_v5.onnx: not downloaded
ocr_rec_ko_v5_dict.txt: not downloaded
pinned address (first bytes of detection/v3/det.onnx): HTTP 206, 1024 bytes from us.aws.cdn.hf.co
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
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 2.6, around 2.5, mirror texture 4.2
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 0.5, around 0.4, mirror texture 10.5; bottom: across 0.3, around 0.1, mirror texture 10.7; left: at the window's border; right: at the window's border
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 0.4, around 0.0, mirror texture 4.6; bottom: across 0.2, around 0.3, mirror texture 6.0; left: across 0.2, around 0.1, mirror texture 11.0; right: at the window's border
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t4_cover.jpg
mirror seams: top: across 0.3, around 0.0, mirror texture 7.2; bottom: across 0.7, around 0.8, mirror texture 11.3; left: across 0.5, around 0.5, mirror texture 10.8; right: at the window's border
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t5_cover.jpg
mirror seams: top: across 0.4, around 0.0, mirror texture 6.3; bottom: across 0.2, around 0.2, mirror texture 6.8; left: across 0.2, around 0.2, mirror texture 11.0; right: at the window's border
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t6_cover.jpg
mirror seams: top: across 0.6, around 0.6, mirror texture 29.5; bottom: across 0.4, around 0.2, mirror texture 7.1; left: at the window's border; right: at the window's border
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

### WARN · transitions · 7. split screen: player · cover
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 97.8,0.0,293.3,195.6
plateau: 8.0,187.2,383.1,397.2
strip: 8.0,409.2,383.1,473.2
sheet: -146.7,-244.4,537.8,440.0
Canvas: clip 720x1280, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 11.8, around 2.4, mirror texture 60.5 → hard line; right: across 0.4, around 0.4, mirror texture 12.9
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t8_cover.jpg
mirror seams: top: across 0.6, around 0.6, mirror texture 9.4; bottom: across 1.0, around 1.1, mirror texture 24.4; left: at the window's border; right: at the window's border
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
