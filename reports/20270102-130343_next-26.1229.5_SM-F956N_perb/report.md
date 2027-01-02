# Siren Next self test 26.1229.5 · SM-F956N
2027-01-02 13:01:38 GMT+09:00, 121 s

**0 fail · 1 warn · 66 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 26.1229.5 · SM-F956N · Android 17 |  |
| INFO | device | home screen widgets | 2 on the home screens |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) · last exit 01-02 12:37:17 closed by the user |  |
| INFO | device | speed | no frames recorded (release build) · start: first frame 610.47 s, home row 611.11 s, fresh row 2213.99 s |  |
| INFO | device | lyrics page frames | not recorded (release build) |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 120 mirrors kept |  |
| INFO | player | my motion: the user's own covers on this device (videos and, 3.3.0, photos) | 0 videos (0.0 MB), 3 photo crops of 1 photos (1.9 MB), 0 songs, 3 albums; from other devices: 0 coming, 0 without room, 0 not playable here; song playing: none; last refused: - |  |
| PASS | player | moving share picture: a film of three lyric lines | with sound, glass: 278 frames, parts 78 ms, film 2046 ms, 4661 KB, 1080x970, c2.qti.avc.encoder | 4805 |
| PASS | player | song share film: the playing song with its clip | 720x1280 -> 1080x1920, 8008 ms long, picture 63 ms, film 1149 ms, 5774 KB, c2.qti.avc.encoder | 1212 |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 180 frames · ok the player grew over 55 frames |  |
| PASS | player | round · player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | player | round · player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · player · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · player · queue | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · player · song info | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| INFO | playback | state and output | this phone, up next 33 |  |
| INFO | playback | unified mode | unified, queue: off, same songs kept: 27 |  |
| INFO | playback | Siren link (my other Sirens on this Wi-Fi) | found 0 |  |
| INFO | playback | Android Auto | not connected since the app started |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: none |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| INFO | spotify | requests (today and this run) | 74 today (20 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 1 / developer API 0, 429 × 0, pregen idle |  |
| PASS | spotify | Web API answer (/me) | answered | 103 |
| PASS | spotify | player state (/me/player) | answered | 337 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 700 |
| INFO | spotify | a song's name in the app's language (Web API) | ko-KR: 어차피 저차피 (Acoustic) |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 474 |
| PASS | spotify | web player library (signed in) | liked 5/1182, playlists 4/59, albums 5/255, artists 5/146, public playlist 50 | 1873 |
| PASS | spotify | web player home: lists made for me (signed in) | made for me 12, played again 0, put forward 21 | 674 |
| PASS | spotify | web player made-for-you: lists made for me (signed in) | made for me 68, played again 2, put forward 0 | 698 |
| PASS | spotify | preview clip (a song's public 30 seconds) | address in 305 ms, open in 291 ms, 29 s long | 596 |
| PASS | spotify | canvas | clip from canvaz.scdn.co | 119 |
| WARN | player | skip trace | 1 of 5 presses brought another song |  |
| INFO | browse | search times | 7 lines |  |
| INFO | player | lyric clock | lyricClock: reports/min=0.2 meanErr=337ms snaps=129 |  |
| PASS | spotify | home recent | seen 31 places (front spotify:album), app heard 20 songs, history asked 4 min ago, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 770 ms, page 838 ms, songs 1103 ms, web motion 217 ms, photo 73 ms) | 4511 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: album 1714599649, none: no video address on the album page; web: no video, no notes; kept 16 | 4614 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1714599649: no notes read; keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle}, containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(101); kept 5 | 2649 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 898 |
| PASS | youtube music | stream: video jNQXAC9IVRw | itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10, bytes past 1 MB come | 652 |
| PASS | youtube music | video picture: a known music video | 720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 162 ms (3160 KB/s, 26 times what it needs) | 1188 |
| PASS | youtube music | video picture: this phone's decoders | H.264 up to 8192x4320; VP9 up to 4096x2304 |  |
| INFO | youtube music | video picture: in the player | setting wifi, button off, network not metered, 0 shown lately |  |
| PASS | youtube music | up-next: songs with their videos | signed in: 50 songs, 43 with a video, 43 with a table of its parts (at most 1 parts) | 1006 |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video 7F5MKaJMxDc: itag 774 Opus 261kbps 48kHz, 6199865 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | YouTube Music answers | account taken: home 6 shelves read of 6 sent, 71 cards, 10 chips, 0 moods, a next page; explore 7 shelves read of 13 sent, 155 cards, 0 chips, 47 moods, no next page | 1844 |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top SONG, songs 33, videos 0, artists 5, albums 3, playlists 6; plain: 1 card, shelves [], | 2470 |
| PASS | youtube music | fallback mode: last stand-ins | 26 events |  |
| PASS | youtube music | start times: last songs | 14 events |  |
| PASS | lyrics | now playing: what was found | Namuwiki · LyricsPlus (QQ Music): 54 lines synced, 46 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 39 candidates | 5879 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 637 |
| INFO | lyric video reading | recent readings | last: waits for Wi-Fi (0 of 5 found) |  |
| PASS | lyric video reading | models | 3 files there, SHA-256 as pinned | 28 |
| PASS | lyric video reading | YouTube search: a known song | 19 results, 16 lyric videos | 784 |
| PASS | lyric video reading | YouTube captions: a known video | 43 Korean cues by the player API, the watch page's: none | 1230 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 582 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 59 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2943 |
| PASS | lyric video reading | models: a drawn Korean line | read "너의 목소리가 들려" | 611 |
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
| PASS | transitions | 4. landscape: player · cover | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 4. landscape: player · lyrics | window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 5. portrait | 749x872dp, kept |  |
| PASS | transitions | 5. portrait: split · cover | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 5. portrait: split · lyrics | window 750x873 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 6. folded | 391x959dp, kept |  |
| PASS | transitions | 6. folded: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 6. folded: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 391x477dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen | 391x959dp, kept |  |
| PASS | transitions | 8. whole screen: player · cover | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 · clip 720x1280, shown 1.00 |  |
| PASS | transitions | 8. whole screen: player · lyrics | window 391x960 kind PHONE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 26.1229.5 (code 1050, release)
core (Rust): 0.8.0
saved files: none broken
settings files: siren_itx 162 KB, siren 92 KB, now_playing_widget 1 KB, WebViewChromiumPrefs 0 KB
same songs written down: 26 pairs
on-device sound (core): 44100 Hz, 119 ms ahead, 233 ms to the ear, 0 underruns
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
letters: 100%
window: 391x960dp, density 2.4750001, refresh 120 Hz, screen corners 4.8dp
battery saver: false
network: Wi-Fi
playing: Vaundy - ZERO (SPOTIFY, 232 s, paused)
```

### INFO · device · home screen widgets
```
density 2.4750001, screen 391x960dp
NowPlayingWidget #1366: min 400x102, max 400x102 dp, sizes 401x103, appWidgetCategory=1, appWidgetDisplayId=0, semAppWidgetColumnSpan=4, semAppWidgetRowSpan=1, semDisplayDensity=2.4750001, semHostType=1, semWidgetSize=4
NowPlayingCard43 #1387: min 413x483, max 413x483 dp, sizes 414x484, appWidgetCategory=1, appWidgetDisplayId=0, darkModeStatus=16, hsCurrentOrientation=1, hsForcedOrientation=0, hsHomeGrid=Point(5, 6), hsIconLabelEnabled=false, hsMode=OneUI, hsResizeRatio=0.8333333, hsWidgetLabelEnabled=false, semAppWidgetColumnSpan=5, semAppWidgetRowSpan=4, semAppWidgetUnitHeights=[F@de6de04, semDisplayDensity=2.4750001, semFontScale=1.0, semHostType=1, semIsWallpaperBlurSupported=true, semShapeRadius=24.0, semWidgetSize=32, semWidgetSizes=[I@e09efed, semWidgetStyle=1
```

### INFO · device · crashes and freezes
```
01-02 12:37:17 · closed by the user · importance 125 · [REMOVE TASK] remove task
01-02 11:14:08 · closed by the user · importance 125 · [REMOVE TASK] remove task
01-02 10:51:36 · low memory · importance 300
01-02 10:42:40 · closed by the user · importance 125 · [REMOVE TASK] remove task
01-02 08:38:42 · low memory · importance 400
```

### INFO · device · speed
```
no frames recorded (release build)

this start: first frame 610.47 s, home row 611.11 s, fresh row 2213.99 s
last starts:
  01-01 18:00 first frame 102.20 s, home row 102.73 s, fresh row -
  01-01 18:24 first frame 0.55 s, home row 0.72 s, fresh row 0.79 s
  01-01 21:30 first frame 1137.11 s, home row 1137.34 s, fresh row -
  01-02 10:22 first frame 0.39 s, home row 0.57 s, fresh row 0.92 s
  01-02 11:03 first frame 610.47 s, home row 611.11 s, fresh row -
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
further ahead: 1 of 1 songs' mirrors on the phone, 22 made since the app started
```

### PASS · player · moving share picture: a film of three lyric lines
```
cover: 278 frames, parts 113 ms, film 1578 ms, 4539 KB, 1080x1800, c2.qti.avc.encoder
page: 278 frames, parts 55 ms, film 934 ms, 3831 KB, 1080x940, c2.qti.avc.encoder
with sound, glass: 278 frames, parts 78 ms, film 2046 ms, 4661 KB, 1080x970, c2.qti.avc.encoder
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 180 frames
ok the player grew over 55 frames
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
Canvas: clip 720x1280, shown 1.00
picture: shots/r2_cover.jpg
mirror seams: top: across 1.0, around 0.7, mirror texture 16.4; bottom: across 0.8, around 0.8, mirror texture 45.2; left: at the window's border; right: at the window's border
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
playing: false, position 46 s of 232 s
shuffle false, repeat OFF
output: this phone
from: ALBUM, up next 33 songs
in-app player (streaming scope): true
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Spotify lossless: on, step READY, in use soloist, job none
  trouble: none, refused: none
  version 2.1.1.19, days left 86, file true, key true, newer one waits false
  started again 0, rests 2, ready after 1875 ms, after a rest 1687 ms
  listed: devices 1, of its name 1, usable 1 (Speaker)
  quality FLAC 24 bit 44.1 kHz, said lossless 24 bit
  sound: 44100 Hz, 809 s came, breaks 0, told 931 ms ahead; its volume 100; errors: none; announced: no
  its place after a seek is not measured
  controls: pause ok 44 ms, skip_next ok 78 ms, skip_next ok 10 ms, pause ok 41 ms, play ok 10 ms, skip_next ok 13 ms, pause ok 7 ms, play ok 43 ms, pause ok 11 ms, pause ok 1 ms; others: none; can play seek seek_forward seek_backward skip_next skip_prev add_to_queue shuffle set_repeat; its volume 100
Connect (last 10): -7130s answer no session | -5526s answer this phone playing=false | -947s answer no session
media keys and session (last 10): -7814s connected com.samsung.wearable.watch7plugin | -7128s connected io.github.ihaival.siren | -7128s connected io.github.ihaival.siren | -788s session pause from io.github.ihaival.siren | -28s session pause from io.github.ihaival.siren
output switching: 1 system routes (speaker); plays to speaker
output picks (last 10): none
signal path:
  song: spotify, FLAC 44.1 kHz 24 bit 0 kbps
  came in: 44100 Hz float, 2 ch
  played by: none
  settings: crossfade 0 s, ReplayGain x1.0, balance 0, pause fade true
  volume: 3 of 15, -39.0 dB
  Siren: not known
  wired lossless: on, not acting: not going to a USB device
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
  -1s 'ZERO' (spotify) on local: not there
  -1s 'ZERO' (spotify) on local: not there
```

### INFO · playback · Siren link (my other Sirens on this Wi-Fi)
```
on: true, paired: true, local network permission: true
looking on the Wi-Fi: true, found: 0
remote of another Siren: false
sign-in handover: sent 1, taken 0
```

### INFO · playback · Android Auto
```
callers:
  com.samsung.wearable.watch7plugin: empty list (not on the list)
  io.github.ihaival.siren: empty list (not on the list)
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
Spotify answers (last 20): -7130s no session playing=null -> no session: paused | -5526s this phone playing=false 91.6s -> merged | -947s no session playing=null -> no session: paused | -947s no session playing=null -> no session: paused | -94s no session playing=null -> no session: paused | -82s no session playing=null -> no session: paused | -81s no session playing=null -> no session: paused | -79s no session playing=null -> no session: paused | -78s no session playing=null -> no session: paused | -77s no session playing=null -> no session: paused | -76s no session playing=null -> no session: paused
hidden web pages now: open.spotify
new web pages held for a song start: 0
Widevine: not held
other Siren apps installed: io.github.ihaival.siren.next
other Siren players on this Spotify account: none
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
web player fallback: on, usable true, signed in true, answers this run 21 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 74 requests, 20 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
refused (not asked for 7 days): /artists/3PvbcfORzI3TVPlBxsTmhU/top-tracks
today by kind:
  17  PUT /me/player/play
  14  GET /me/player
  11  GET /me/player/devices
  9  GET /me/player/queue
  6  GET /me/albums
  4  GET /me/player/recently-played
  3  PUT /me/player
  3  GET /me/top/tracks
  3  GET /me/top/artists
  3  GET /me/following
  1  GET /me/playlists
this run by kind:
  14  PUT /me/player/play
  11  GET /me/player
  7  GET /me/player/devices
  6  GET /me/player/queue
  3  GET /me/player/recently-played
  2  PUT /me/player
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
sections: HomeShortsSectionData: Album×7, Playlist×2, Playlist artistsets×1; HomeGenericSectionData: Album×9, Playlist×1; HomeGenericSectionData: Playlist×5, NotFound×4; HomeRecentlyPlayedSectionData: List×1; HomeGenericSectionData: Album×10; HomeGenericSectionData: Artist×10; HomeGenericSectionData: Album×3, Artist×3, Playlist inspiredby-mix×1, Playlist editorial×3; HomeGenericSectionData: Album×9; HomeGenericSectionData: Playlist inspiredby-mix×10; HomeGenericSectionData: Playlist daily-mix×6, Playlist×1, Playlist discover-weekly×1, Playlist release-radar×1; HomeGenericSectionData: Album×10; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist artist-mix-reader×1; HomeFeedBaselineSectionData: Playlist topic-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist inspiredby-mix×1; HomeFeedBaselineSectionData: Album×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Episode×1; HomeFeedBaselineSectionData: Playlist editorial×1; HomeFeedBaselineSectionData: Playlist editorial×1; ids: daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, - 37i9dQZF1EY, discover-weekly 37i9dQZEVXc, release-radar 37i9dQZEVXb, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, profileAttributes
```

### PASS · spotify · web player made-for-you: lists made for me (signed in)
```
sections: BrowseGenericSectionData: Playlist×1, Playlist daylist×1, Playlist on-repeat×1, Playlist repeat-rewind×1; BrowseGenericSectionData: Playlist video-mix×1, Playlist concerts-near-you×1; BrowseGenericSectionData: BrowseClientFeature×1; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist artist-mix-reader×10; BrowseGenericSectionData: Playlist topic-mix×8; BrowseGenericSectionData: Playlist topic-mix×10; BrowseGenericSectionData: Playlist descripto×20; BrowseGenericSectionData: Playlist daily-mix×6; ids: - 37i9dQZF1EY, daylist 37i9dQZF1EP, on-repeat 37i9dQZF1Ep, repeat-rewind 37i9dQZF1Ep, video-mix 37i9dQZEVXd, concerts-near-you 37i9dQZF1Fc, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, artist-mix-reader 37i9dQZF1EI, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EQ, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, topic-mix 37i9dQZF1EV, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, descripto 37i9dQZF1EI, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3, daily-mix 37i9dQZF1E3
the page's own queries: accountAttributes, areEntitiesInLibrary, browsePage, feedBaselineLookup, fetchExtractedColors, fetchLibraryTracks, fetchPlaylistMetadata, home, isCurated, libraryV3, profileAttributes
```

### PASS · spotify · canvas
```
setting: always, page usable: true, web signed in: true
record: 495 with a clip, 1271 none
last question: ok clip canvaz.scdn.co
last skipped: none
clip player: opens 13, errors 0, reopened 0, surface back 0
canvas now: clip 720x1280 pic 0,0,720,1280
canvas bands: 11 banded / 251 judged
  4kPlQKwtPrnqLgrmmKFSlA: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  7uEaT8vxw9gWcZuf6OFR3W: top 18 / bottom 18 of 359 rows, 27 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 27/27]
  26e8ujjSpBAHhIY2ymLUT1: top 37 / bottom 37 of 359 rows, 32 frames, edge wobble 1, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  7C4pZa37R3hTIA4NWzbj9W: top 78 / bottom 78 of 358 rows, 33 frames, edge wobble 33, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  0s2oIYUQK0C1cFstKvMTFS: top 39 / bottom 50 of 359 rows, 27 frames, edge wobble 0, asym 3.1% [asked 202x360, got 202x359, read 27/27]
  59mFNNduTOdS9k677jiomA: top 43 / bottom 45 of 359 rows, 32 frames, edge wobble 0, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  7AMGgAPFczs3wJgMqu6Eqi: top 26 / bottom 26 of 358 rows, 33 frames, edge wobble 4, asym 0.0% [asked 165x360, got 165x358, read 33/33]
  6SyvPeEmj4yBblsKIyiGqT: top 28 / bottom 28 of 359 rows, 32 frames, edge wobble 0, asym 0.0% [asked 202x360, got 202x359, read 32/32]
  0kdqcbwei4MDWFEX5f33yG: top 16 / bottom 14 of 359 rows, 32 frames, edge wobble 1, asym 0.6% [asked 202x360, got 202x359, read 32/32]
  7dH0dpi751EoguDDg3xx6J: top 92 / bottom 64 of 359 rows, 32 frames, edge wobble 0, asym 7.8% [asked 202x360, got 202x359, read 32/32]
  4oE7MyJhqSD3BaHRpNs8Nl: top 40 / bottom 67 of 359 rows, 32 frames, edge wobble 0, asym 7.5% [asked 202x360, got 202x359, read 32/32]
  2F34i4ikcJHSXKKBobE9Jk: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  5In8B6Om5OKrhwBMB4tXSi: none: one side only (top 0 / bottom 4 of 359 rows, 29 frames, wobble 0) [asked 202x360, got 202x359, read 29/29]
  0EIiEUREYnDRHbWKP55o4F: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7mFHGv4YE27OFQMv2u4uat: none: edge not bright (top 41 / bottom 45 of 359 rows, 30 frames, wobble 1) [asked 202x360, got 202x359, read 30/30]
  7wprXakU2eFc3lVku4zPcN: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0Uqg877m2zxsdLQsfZ5AtQ: none (22 frames) [asked 202x360, got 202x359, read 22/22]
  6KmrCHbuNOsdoeDOpwetr7: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  5ZexeTw2ZDhQDgVdITKKdM: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  1DRUwJSt2YOUUEz965OJ66: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  0mlsATj4Ef7FmoOdZCM1Bh: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  4gGfwXhZtC6ZewI2En7514: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  7eFJIjNXaC7LzDwloz9WIP: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2FbJDQNUyPGvGZCoQXzyX4: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  5SjNA4XCvnggm47yCdNGYe: none (24 frames) [asked 202x360, got 202x359, read 24/24]
  6REbwUNlppTfcnV4d4ZoZi: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  6WT1tWfxUQREmEwzc4TRMV: none (33 frames) [asked 165x360, got 165x358, read 33/33]
  7BkzAHnNW7WfrT4NcLaUDx: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  31vDAcyWxqxHuxipeAKd0x: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  1uhces29ApKuQWFdpiUsvH: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  1zB4vmk8tFRmM9UULNzbLB: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  7kP9UmZiA6YN2S3w5XObGN: none (28 frames) [asked 202x360, got 202x359, read 28/28]
  52mNHkd1oWF0LVKy549iOO: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  0tG3ACzg9Bnt11gEe7P90Q: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  4egd48Iq4Mkx9msvpRL60g: none (32 frames) [asked 202x360, got 202x359, read 32/32]
  2fVtDYI3EEs8dJnInh5eAB: none (27 frames) [asked 202x360, got 202x359, read 27/27]
  6orDsQsMy7BaqGoRWw3fVN: none (31 frames) [asked 202x360, got 202x359, read 31/31]
  7H2twalBiwEUErhVLyIQ31: none (33 frames) [asked 202x360, got 202x359, read 33/33]
  1QrR4mWXPY9bLsA4FKYtJF: none (30 frames) [asked 202x360, got 202x359, read 30/30]
  3VWFolbrJzoVHgGUFuaW8I: none (32 frames) [asked 202x360, got 202x359, read 32/32]
canvas place: cover 50 %, main 30 %
stage changes:
  2HBBM75Xv3o2Mqdyh1NcM0: plain (player shut)
  3k4gjmYNJugQRlh2aounZ9: slide
  7BkzAHnNW7WfrT4NcLaUDx: slide
  0J1IJsMbKWb5g2sJArTkGF: cross-fade
  7M8eZBRTD9QNasEVReEM0H: slide
  4PPK3VK5iDF7Vqmey65li2: plain (player shut)
  1oknqle7RHTz7tQ9CBxPkw: plain (player shut)
  12CAcVzra8ZX8WGCRs73r9: plain (player shut)
  12CAcVzra8ZX8WGCRs73r9: plain (first song)
  65HcaAy1eQRr5pxVvVAqc5: plain (player shut)
last cross-fade: first frame covered 100 %, wiped at 25 / 50 / 75 % = 25 / 50 / 75 %
clip changes:
  4GvJskA0Jn4NorP2YWxuaf: no slide, came in as still, first frame still, clip's first picture 1174 ms at 5 ms
  2HBBM75Xv3o2Mqdyh1NcM0: no slide, came in as still, first frame cover, clip's first picture 1139 ms at 76 ms
  3k4gjmYNJugQRlh2aounZ9: slide, came in as still, first frame still, clip's first picture -
  1766137049: slide, came in as still, first frame still, clip's first picture 783 ms at 14 ms
  65HcaAy1eQRr5pxVvVAqc5: no slide, came in as still, first frame cover, clip's first picture 151 ms at 2 ms
  -: no slide, came in as no clip, first frame no clip, clip's first picture -
probe: ok clip canvaz.scdn.co
```

### WARN · player · skip trace
```
⏭ slide · asked 3 ms · state 257 ms · screen - · art whole · expected spotify:7M8eZBRTD9QNasEVReEM0H · player next spotify:7M8eZBRTD9QNasEVReEM0H,spotify:4Yf5bqU3NK4kNOypcrLYwU · came spotify:7M8eZBRTD9QNasEVReEM0H (as expected)
⏭ slide · asked 1 ms · state 230 ms · screen - · art whole · expected spotify:7BkzAHnNW7WfrT4NcLaUDx · player next spotify:7BkzAHnNW7WfrT4NcLaUDx,spotify:7diOv6wm3ngF7Vt6ubK0Sf · came spotify:7BkzAHnNW7WfrT4NcLaUDx (as expected)
⏭ slide · asked 3 ms · state 364 ms · screen - · art whole · expected spotify:3k4gjmYNJugQRlh2aounZ9 · player next spotify:3k4gjmYNJugQRlh2aounZ9,spotify:7BkzAHnNW7WfrT4NcLaUDx · came spotify:3k4gjmYNJugQRlh2aounZ9 (as expected)
⏭ at once · asked 1 ms · state 490 ms · screen 16668 ms · art whole · expected spotify:5mFZipkX1HZ4Idz5LOWpzq · player next spotify:5mFZipkX1HZ4Idz5LOWpzq,spotify:2HBBM75Xv3o2Mqdyh1NcM0 · came spotify:5mFZipkX1HZ4Idz5LOWpzq (as expected)
⏭ slide · asked 3 ms · state 63 ms · screen - · art whole · expected spotify:5mFZipkX1HZ4Idz5LOWpzq · player next spotify:5mFZipkX1HZ4Idz5LOWpzq,spotify:2HBBM75Xv3o2Mqdyh1NcM0 · came ytm:7F5MKaJMxDc (OTHER SONG)
```

### INFO · browse · search times
```
keyboard: 0 of 60 frames dropped, longest 16 ms at 333 ms, mostly 60 Hz · opened before, empty page, playing
keyboard: 3 of 60 frames dropped, longest 66 ms at 66 ms, mostly 60 Hz · opened before, empty page, playing
keyboard: 0 of 60 frames dropped, longest 16 ms at 983 ms, mostly 60 Hz · opened before, empty page, playing
keyboard: 0 of 60 frames dropped, longest 16 ms at 50 ms, mostly 60 Hz · opened before, empty page, playing
keyboard: 0 of 60 frames dropped, longest 16 ms at 316 ms, mostly 60 Hz · opened before, empty page, playing
6 letters · suggestions 245 ms · preview spotify 1195 ms · Enter not sent · requests spotify 1, ytm 9 · web player waited 1 ms · tap to start -
12 letters · suggestions 237 ms · preview spotify 1639 ms · Enter spotify 719 ms, ytm 836 ms · requests spotify 2, ytm 24 · web player waited 0 ms · tap to start -
```

### PASS · spotify · home recent
```
seen 31 places (front spotify:album), app heard 20 songs, history asked 4 min ago, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: TOGENASHI TOGEARI: found 1688539273 circle with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none)
my artists kept: 0 / 0, 54085 KB (others 31846 KB)
artist releases: all 86 (albums 29, singles/EPs 42, compilations 3), from web
last artist times: playing song, TOGENASHI TOGEARI (early): search us 378 ms, songs 718 ms, page 977 ms, web motion 350 ms, colours drawn at 1745 ms, photo drawn at 2161 ms, logo drawn at 2168 ms
moving photo, last page: no moving photo in the record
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
web player token: token read, ends in 59897 min
  song playing: web: no video, no notes
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 16 albums with a moving cover, 105 without; setting on; over Canvas (setting) off; song playing: no moving cover, Canvas said clip; last skip: album: written down as none
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: album 1714599649: no notes read; keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle}, containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(101)
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 5 albums with notes, 8 without; language ko; last skip: album 1714599649: none
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 128 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 41 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 11 ms; past 1 MB: OK
```

### PASS · youtube music · stream: video jNQXAC9IVRw
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 309288 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 146 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 25 ms; past 1 MB: OK
```

### PASS · youtube music · video picture: a known music video
```
ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
ANDROID_VR 1.43.32: OK, H.264 144p-1080p, VP9 144p-2160p
IOS 20.10.4: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.65.10; first range: 65536 bytes in 86 ms (744 KB/s, 6 times what it needs); past 1 MB: 524288 bytes in 162 ms (3160 KB/s, 26 times what it needs); three quarters in: HTTP 403 after 12 ms
480p H.264 854x480 25fps, 530kbps, 13 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 164 ms (3121 KB/s, 48 times what it needs)
1080p VP9 1920x1080 25fps, 1158kbps, 29 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in 129 ms (3968 KB/s, 28 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, ANDROID_VR 1.43.32; first range: 65536 bytes in 21 ms (3047 KB/s, 25 times what it needs); past 1 MB: 524288 bytes in 23 ms (22260 KB/s, 183 times what it needs); three quarters in: 65536 bytes in 49 ms (1306 KB/s, 10 times what it needs)
720p H.264 1280x720 25fps, 993kbps, 25 MB, IOS 20.10.4; first range: 65536 bytes in 12 ms (5333 KB/s, 43 times what it needs); past 1 MB: 524288 bytes in 22 ms (23272 KB/s, 191 times what it needs); three quarters in: 65536 bytes in 42 ms (1523 KB/s, 12 times what it needs)
```

### PASS · youtube music · video picture: this phone's decoders
```
c2.qti.avc.decoder
c2.qti.vp9.decoder
```

### PASS · youtube music · signed-in player (InnerTubeX)
```
songs: asked without a token, as Premium's are
PO tokens: minted 0
```

### PASS · youtube music · YouTube Music answers
```
youtube sign-in: taken by YouTube, renewed 0
  search (filtered): HTTP 200, account taken, 176 KB, tabbedSearchResults 1 tab 1 sectionList 1 musicShelf 1 musicResponsiveListItem 20 musicThumbnail 20 musicResponsiveListItemFlexColumn 60 menu 20 menuNavigationItem 118 menuServiceItem 40 notificationText 40 toggleMenuServiceItem 60 musicInlineBadge 1 musicShelfDivider 1 (+2 kinds), greyed 0, 667 ms
  next: HTTP 200, account taken, 797 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideoWrapper 34 primary 34 playlistPanelVideo 84 menu 84 menuNavigationItem 394 menuServiceItem 386 notificationText 252 toggleMenuServiceItem 184 (+13 kinds), greyed 0, 767 ms
  browse a page: HTTP 200, account taken, 4 KB, dismissableDialog 1 dismissableDialogContentSection 3 musicMultiRowListItem 1 musicThumbnail 1, greyed 0, 211 ms
  browse a page: HTTP 200, account taken, 103 KB, twoColumnBrowseResults 1 sectionList 2 musicShelf 1 musicResponsiveListItem 1 musicResponsiveListItemFlexColumn 4 menu 12 menuNavigationItem 60 menuServiceItem 24 notificationText 24 toggleMenuServiceItem 24 checkbox 1 musicShelfDivider 1 musicCarouselShelf 1 musicCarouselShelfBasicHeader 1 (+9 kinds), greyed 0, 385 ms
  browse a page: HTTP 200, account taken, 480 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicShelf 1 musicResponsiveListItem 5 musicThumbnail 69 musicResponsiveListItemFlexColumn 20 menu 69 menuNavigationItem 248 menuServiceItem 116 notificationText 116 toggleMenuServiceItem 143 musicShelfDivider 1 musicCarouselShelf 7 (+12 kinds), greyed 0, 458 ms
  browse a page: HTTP 200, account taken, 316 KB, sectionList 1 musicCarouselShelf 4 musicCarouselShelfBasicHeader 4 musicResponsiveListItem 20 musicThumbnail 47 musicResponsiveListItemFlexColumn 60 menu 44 menuNavigationItem 210 menuServiceItem 68 notificationText 68 toggleMenuServiceItem 108 musicTwoRowItem 24 thumbnail 24 musicItemThumbnailOverlay 14 (+1 kinds), greyed 0, 480 ms
  next: HTTP 200, account taken, 863 KB, singleColumnMusicWatchNextResults 1 tabbed 1 watchNextTabbedResults 1 tab 4 musicQueue 1 playlistPanel 1 playlistPanelVideoWrapper 43 primary 43 playlistPanelVideo 93 menu 93 menuNavigationItem 428 menuServiceItem 422 notificationText 279 toggleMenuServiceItem 193 (+13 kinds), greyed 0, 976 ms
  browse FEmusic_home: HTTP 200, account taken, 384 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicThumbnail 40 musicTwoRowItem 18 thumbnail 18 menu 38 menuNavigationItem 158 menuServiceItem 112 notificationText 74 toggleMenuServiceItem 107 notificationAction 90 (+8 kinds), greyed 0, 624 ms
  browse next page: HTTP 200, account taken, 362 KB, singleColumnBrowseResults 1 tab 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 button 60 musicTwoRowItem 13 thumbnail 13 musicThumbnail 33 menu 33 menuNavigationItem 175 menuServiceItem 99 notificationText 66 toggleMenuServiceItem 104 notificationAction 73 (+6 kinds), greyed 0, 221 ms
  browse FEmusic_explore: HTTP 200, account taken, 905 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 grid 1 musicNavigationButton 51 musicCarouselShelf 5 musicCarouselShelfBasicHeader 5 button 5 musicTwoRowItem 48 thumbnail 48 musicThumbnail 108 menu 108 menuNavigationItem 558 menuServiceItem 216 (+8 kinds), greyed 0, 453 ms
  browse FEmusic_moods_and_genres: HTTP 200, account taken, 19 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 grid 3 musicNavigationButton 47 gridHeader 3 musicHeader 1, greyed 0, 232 ms
  browse FEmusic_charts: HTTP 200, account taken, 331 KB, singleColumnBrowseResults 1 tab 1 sectionList 1 musicShelf 1 musicShelfDivider 1 musicSideAlignedItem 1 musicSortFilterButton 1 musicMultiSelectMenu 1 musicMenuTitle 1 musicMultiSelectMenuItem 70 musicMenuItemDivider 1 musicCarouselShelf 3 musicCarouselShelfBasicHeader 3 musicTwoRowItem 7 (+13 kinds), greyed 0, 216 ms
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
  'JoJo's Bizarre Adventure Op ' / '동영상 • Idk Pochiツ • 조회수 53만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  '【JOJO'S BIZARRE ADVENTURE 】B' / '동영상 • makoto nakamura ⇄ makocchang's' row watch, title watch, item id yes, play none, type UGC -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'SPIN' / 'Kroi • SPIN • 5:06' row watch, title watch, item id yes, play none, type ATV -> SONG
  'bloodstream' / 'Alyssa Grace • bloodstream • 2:58' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (JoJo's Bizarr' / 'HypuMusic • Anime Lofi • 2:28' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (b1n4ry's remi' / 'b1n4ry • JJBA • 2:09' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -3Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (From "Jojo`s ' / 'Onari Miu • Anime Love (Nightcore) •' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -1Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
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
last search by the app: top SONG, songs 33, videos 0, artists 5, albums 3, playlists 6; plain: 1 card, shelves [], 31 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · fallback mode: last stand-ins
```
-5544s album pages for 'BATIDAO FUNK': 3 albums answered, opened 'BATIDAO FUNK' 5 rows, 5 to play ['BATIDAO FUNK' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SLOWED)' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SPED UP)' by 'ZXKAI, Rezcaze, ' 0s] | 'NO BATIDÃO' 3 rows, 3 to play ['NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Slowed)' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Super Slowed)' by 'ZXKAI 및 slxughte' 0s] | 'NO BATIDÃO (W&W REMIX)' 2 rows, 2 to play ['NO BATIDÃO (W&W REMIX)' by 'ZXKAI, slxughter' 0s; 'NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s]
-5544s want 'BATIDAO FUNK' / 'ZXKAI' 120s on 'BATIDAO FUNK': took ATV 'BATIDAO FUNK' by 'ZXKAI, Rezcaze, Mc Kaiqu' 0s on 'BATIDAO FUNK' (from its album's page)
-5544s want 'NO BATIDÃO' / 'ZXKAI' 89s on 'NO BATIDÃO': took ATV 'No Batidão' by 'XRIS, NEXXN 및 KXVR' 90s
-5542s album pages for 'NO BATIDÃO - Slowed': 3 albums answered, opened 'NO BATIDÃO' 3 rows, 3 to play ['NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Slowed)' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Super Slowed)' by 'ZXKAI 및 slxughte' 0s] | 'NO BATIDÃO (Ultra Slowed)' 1 rows, 1 to play ['NO BATIDÃO (Ultra Slowed)' by 'ZXKAI 및 slxughte' 0s] | 'BATIDAO FUNK' 5 rows, 5 to play ['BATIDAO FUNK' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SLOWED)' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SPED UP)' by 'ZXKAI, Rezcaze, ' 0s]
-5542s want 'NO BATIDÃO - Slowed' / 'ZXKAI' 107s on 'NO BATIDÃO': took ATV 'NO BATIDÃO (Slowed)' by 'ZXKAI 및 slxughter' 0s on 'NO BATIDÃO' (from its album's page)
-5539s album pages for 'BATIDAO FUNK - SLOWED': 3 albums answered, opened 'BATIDAO FUNK' 5 rows, 5 to play ['BATIDAO FUNK' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SLOWED)' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SPED UP)' by 'ZXKAI, Rezcaze, ' 0s] | 'NO BATIDÃO' 3 rows, 3 to play ['NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Slowed)' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Super Slowed)' by 'ZXKAI 및 slxughte' 0s] | 'NO BATIDÃO (W&W REMIX)' 2 rows, 2 to play ['NO BATIDÃO (W&W REMIX)' by 'ZXKAI, slxughter' 0s; 'NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s]
-5539s want 'BATIDAO FUNK - SLOWED' / 'ZXKAI' 135s on 'BATIDAO FUNK': took ATV 'BATIDAO FUNK (SLOWED)' by 'ZXKAI, Rezcaze, Mc Kaiqu' 0s on 'BATIDAO FUNK' (from its album's page)
-5537s album pages for 'BATIDAO FUNK - SPED UP': 3 albums answered, opened 'BATIDAO FUNK' 5 rows, 5 to play ['BATIDAO FUNK' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SLOWED)' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SPED UP)' by 'ZXKAI, Rezcaze, ' 0s] | 'NO BATIDÃO' 3 rows, 3 to play ['NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Slowed)' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Super Slowed)' by 'ZXKAI 및 slxughte' 0s] | 'NO DESCENDO' 4 rows, 4 to play ['NO DESCENDO' by 'ZXKAI 및 slxughte' 0s; 'NO DESCENDO (SLOWED)' by 'ZXKAI 및 slxughte' 0s; 'NO DESCENDO (SUPER SLOWED)' by 'ZXKAI 및 slxughte' 0s]
-5537s want 'BATIDAO FUNK - SPED UP' / 'ZXKAI' 107s on 'BATIDAO FUNK': took ATV 'BATIDAO FUNK (SPED UP)' by 'ZXKAI, Rezcaze, Mc Kaiqu' 0s on 'BATIDAO FUNK' (from its album's page)
-5534s album pages for 'BATIDAO FUNK - SUPER SLOWED': 3 albums answered, opened 'BATIDAO FUNK' 5 rows, 5 to play ['BATIDAO FUNK' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SLOWED)' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SPED UP)' by 'ZXKAI, Rezcaze, ' 0s] | 'NO BATIDÃO' 3 rows, 3 to play ['NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Slowed)' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Super Slowed)' by 'ZXKAI 및 slxughte' 0s] | 'NO DESCENDO' 4 rows, 4 to play ['NO DESCENDO' by 'ZXKAI 및 slxughte' 0s; 'NO DESCENDO (SLOWED)' by 'ZXKAI 및 slxughte' 0s; 'NO DESCENDO (SUPER SLOWED)' by 'ZXKAI 및 slxughte' 0s]
-5534s want 'BATIDAO FUNK - SUPER SLOWED' / 'ZXKAI' 151s on 'BATIDAO FUNK': took ATV 'BATIDAO FUNK (SUPER SLOWED)' by 'ZXKAI, Rezcaze, Mc Kaiqu' 0s on 'BATIDAO FUNK' (from its album's page)
-5531s list #0 of 5 stands in (dir 0, found out now)
-5531s album pages for 'BATIDAO FUNK - ULTRA SLOWED': 3 albums answered, opened 'BATIDAO FUNK' 5 rows, 5 to play ['BATIDAO FUNK' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SLOWED)' by 'ZXKAI, Rezcaze, ' 0s; 'BATIDAO FUNK (SPED UP)' by 'ZXKAI, Rezcaze, ' 0s] | 'NO BATIDÃO' 3 rows, 3 to play ['NO BATIDÃO' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Slowed)' by 'ZXKAI 및 slxughte' 0s; 'NO BATIDÃO (Super Slowed)' by 'ZXKAI 및 slxughte' 0s] | 'NO DESCENDO' 4 rows, 4 to play ['NO DESCENDO' by 'ZXKAI 및 slxughte' 0s; 'NO DESCENDO (SLOWED)' by 'ZXKAI 및 slxughte' 0s; 'NO DESCENDO (SUPER SLOWED)' by 'ZXKAI 및 slxughte' 0s]
-5531s want 'BATIDAO FUNK - ULTRA SLOWED' / 'ZXKAI' 170s on 'BATIDAO FUNK': took ATV 'BATIDAO FUNK (ULTRA SLOWED)' by 'ZXKAI, Rezcaze, Mc Kaiqu' 0s on 'BATIDAO FUNK' (from its album's page)
-5408s list #1 of 5 stands in (dir 1)
-5407s list #1 of 5 stands in (dir 1)
-5271s list #2 of 5 stands in (dir 1)
-5163s list #3 of 5 stands in (dir 1)
-5010s list #4 of 5 stands in (dir 1)
-2727s want 'The Emptiness Machine' / 'Linkin Park' 190s on 'The Emptiness Machine': took OMV 'The Emptiness Machine' by 'Linkin Park' 195s
-2726s want 'The Emptiness Machine' / 'Linkin Park' 190s on 'From Zero': took OMV 'The Emptiness Machine' by 'Linkin Park' 195s
-2716s want 'Good Things Go' / 'Linkin Park' 209s on 'From Zero': took OMV 'Good Things Go' by 'Linkin Park(린킨 파크)' 215s
-2706s list #1 of 11 stands in (dir 1, Spotify went on, found out now)
-2704s list #2 from Spotify again (dir 1)
-2700s list #1 of 11 stands in (dir 0, found out now)
-27s want 'ZERO' / 'Vaundy' 232s on 'replica': took ATV 'ZERO' by 'Vaundy' 236s
```

### PASS · youtube music · start times: last songs
```
-7840s warm-up: visitor id yes 260 ms, InnerTubeX built 6 ms
-5529s video XfUG8gunQkw: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 1834 ms [visitor id 0 ms, InnerTubeX answered 1492 ms, range past 1 MB came 341 ms]
-5529s video XfUG8gunQkw: player had the address after 1837 ms, ready to play 55 ms later
-5407s video rwAdnIwRXyc: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 501 ms [visitor id 0 ms, InnerTubeX answered 217 ms, range past 1 MB came 283 ms]
-5407s video rwAdnIwRXyc: player had the address after 491 ms, ready to play 15 ms later
-5271s video m-xxk41Q1QE: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 545 ms [visitor id 0 ms, InnerTubeX answered 251 ms, range past 1 MB came 293 ms]
-5271s video m-xxk41Q1QE: player had the address after 527 ms, ready to play 13 ms later
-5162s video hirunlJbqYk: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 699 ms [visitor id 0 ms, InnerTubeX answered 241 ms, range past 1 MB came 457 ms]
-5162s video hirunlJbqYk: player had the address after 703 ms, ready to play 14 ms later
-5009s video hejCHvMQudc: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 575 ms [visitor id 0 ms, InnerTubeX answered 292 ms, range past 1 MB came 282 ms]
-5009s video hejCHvMQudc: player had the address after 567 ms, ready to play 16 ms later
-2705s video 7F5MKaJMxDc: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 761 ms [visitor id 0 ms, InnerTubeX answered 399 ms, range past 1 MB came 362 ms]
-2705s video 7F5MKaJMxDc: player had the address after 759 ms, ready to play 27 ms later
-2700s video 7F5MKaJMxDc: player had the address after 0 ms, ready to play 112 ms later
```

### PASS · lyrics · now playing: what was found
```
Vaundy - ZERO
source: Namuwiki · LyricsPlus (QQ Music), 54 lines, synced true, word timing true, translated lines 46, pronunciation true, of it by machine 0 lines
credit lines: 0, first sung line at 8085 ms, made for a 232 s recording (song 232 s)
linked by hand: no
last lines: 194867ms Hey now | 197698ms Put out a hand to dance now? | 202231ms The world drags you down
page on synced lines (this run):
none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)
lyrics lookup times:
Stained: first 2.3 s, all 13.2 s
IGYEIH: first 2.7 s, all 11.3 s
Faint: first 2.4 s, all 3.6 s (translation)
Thnks fr th Mmrs: first 0.8 s, all 1.8 s (translation)
Kid: first 0.6 s, all 10.5 s
Fire in These Hills: first 0.9 s, all 9.4 s (translation)
Eyes Closed (feat. J Balvin): first 0.8 s, all 8.5 s (translation)
Cowboy - Demo: first 1.0 s, all 5.5 s
The Phoenix: first 0.7 s, all 1.9 s (translation)
Die For You: first 0.8 s, all 13.0 s (translation)
synced sources asked: apple_ttml, lyricsplus, betterlyrics, portato, unison, ytm_lyrics, netease, lrclib, qq, kugou; Apple Music (lrc.red) first; asked again for 2 kept songs, 2 of them its lyrics now
synced sources over the last songs:
apple_ttml: shown 15, answered 16, nothing 0, not waited for 0, skipped 0 (of 16 songs)
lyricsplus: shown 1, answered 12, nothing 0, not waited for 2, skipped 0 (of 16 songs)
betterlyrics: shown 0, answered 11, nothing 3, not waited for 0, skipped 0 (of 16 songs)
portato: shown 0, answered 11, nothing 3, not waited for 0, skipped 0 (of 16 songs)
unison: shown 0, answered 1, nothing 13, not waited for 0, skipped 0 (of 16 songs)
ytm_lyrics: shown 0, answered 0, nothing 14, not waited for 0, skipped 0 (of 16 songs)
netease: shown 0, answered 7, nothing 1, not waited for 6, skipped 0 (of 16 songs)
lrclib: shown 0, answered 8, nothing 0, not waited for 6, skipped 0 (of 16 songs)
qq: shown 0, answered 0, nothing 8, not waited for 6, skipped 0 (of 16 songs)
kugou: shown 0, answered 9, nothing 2, not waited for 3, skipped 0 (of 16 songs)
```

### PASS · lyrics · providers: the playing song
```
Vaundy - ZERO
NetEase: 10
LRCLIB: 8
Kugou: 13
Genius: 8
best: NetEase · Vaundy - ZERO (232 s, synced null)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (60 ms)
lyrics-api.binimum.org 200, 1 results (575 ms)
```

### INFO · lyric video reading · recent readings
```
01-02 12:57 · auto · Vaundy - Audio 006 · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
01-02 12:50 · auto · Imagine Dragons - Cowboy - Demo · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
01-02 12:46 · auto · Imagine Dragons - Kid · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
01-02 12:24 · auto · Linkin Park - IGYEIH · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
01-02 12:20 · auto · Linkin Park - Stained · waits for Wi-Fi
  note: not asked: waits for Wi-Fi (a video is downloaded)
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
YOASOBI - 夜に駆ける (밤을 달리다) [한국어 자막 / 가사 번역] (261 s)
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
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=38.383835)
pane: 0.0,0.0,960.0,391.1
cover: 0.0,0.0,391.1,391.1
plateau: 475.3,113.1,895.3,309.1
strip: 475.3,321.1,895.3,375.1
clip box: 0.0,0.0,391.1,391.1 (melt 19.6, plateau 84.2 from its edge)
sheet: -488.9,-488.9,880.0,880.0
picture: shots/t1_cover.jpg
mirror seams: top: at the window's border; bottom: at the window's border; left: at the window's border; right: across 2.4, around 1.9, mirror texture 2.8
```

### PASS · transitions · 1. landscape: player · lyrics
```
window 960x391 kind PHONE_SIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=38.383835)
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t2_cover.jpg
mirror seams: top: across 1.0, around 0.7, mirror texture 16.4; bottom: across 0.8, around 0.8, mirror texture 45.2; left: at the window's border; right: at the window's border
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t3_cover.jpg
mirror seams: top: across 0.4, around 0.5, mirror texture 17.6; bottom: across 0.5, around 0.5, mirror texture 38.0; left: across 1.4, around 0.9, mirror texture 2.0; right: at the window's border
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

### PASS · transitions · 4. landscape: player · cover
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
picture: shots/t4_cover.jpg
mirror seams: top: across 0.5, around 0.5, mirror texture 35.8; bottom: across 0.1, around 0.1, mirror texture 18.9; left: at the window's border; right: across 1.3, around 1.6, mirror texture 18.0
```

### PASS · transitions · 4. landscape: player · lyrics
```
window 873x750 kind TABLET_WIDE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=29.898989, bottom=0.0, gesture=31.91919, left=0.0, right=0.0)
pane: 0.0,0.0,872.7,749.9
cover: 0.0,29.9,436.4,466.3
plateau: 16.0,499.9,420.4,729.9
strip: 452.4,673.9,856.7,729.9
clip box: 0.0,0.0,436.4,749.9 (melt 12.0, plateau -420.4 from its edge)
sheet: -545.5,-515.6,981.8,1011.7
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t5_cover.jpg
mirror seams: top: across 0.4, around 0.5, mirror texture 17.6; bottom: across 0.5, around 0.5, mirror texture 38.0; left: across 2.3, around 1.5, mirror texture 2.9; right: at the window's border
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t6_cover.jpg
mirror seams: top: across 1.0, around 0.7, mirror texture 16.4; bottom: across 0.8, around 0.8, mirror texture 45.2; left: at the window's border; right: at the window's border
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
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 83.0,0.0,308.1,225.2
plateau: 8.0,225.2,383.1,455.2
sheet: -198.5,-281.5,589.6,506.6
Canvas: clip 720x1280, shown 1.00
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 0.6, around 0.6, mirror texture 18.9; right: across 0.3, around 0.3, mirror texture 28.9
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 391x477 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=0.0, bottom=0.0, gesture=0.0, left=0.0, right=0.0)
pane: 0.0,0.0,391.1,477.2
cover: 28.0,12.0,92.0,76.0
plateau: 8.0,225.2,383.1,455.2
sheet: -52.0,-68.0,172.0,156.0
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
Canvas: clip 720x1280, shown 1.00
picture: shots/t8_cover.jpg
mirror seams: top: across 1.0, around 0.7, mirror texture 16.4; bottom: across 0.8, around 0.8, mirror texture 45.2; left: at the window's border; right: at the window's border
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
