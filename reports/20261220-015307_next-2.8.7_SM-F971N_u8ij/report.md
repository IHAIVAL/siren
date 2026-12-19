# Siren Next self test 2.8.7 · SM-F971N
2026-12-20 01:50:23 GMT+09:00, 161 s

**2 fail · 3 warn · 41 pass · 7 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 2.8.7 · SM-F971N · Android 17 |  |
| INFO | device | crashes and freezes | last 24 h: 0 crash(es), 0 freeze(s) (ANR) |  |
| INFO | device | speed | no frames recorded (release build) · start: first frame 0.12 s, home row -, fresh row - |  |
| INFO | device | lyrics page frames | not recorded (release build) |  |
| INFO | player | layout now | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.10161689 |  |
| PASS | player | cover and mirror | cover and mirror ready, 70 mirrors kept |  |
| INFO | player | round · pages | pages with the music bar (see the picture) |  |
| PASS | player | round · opened by the music bar | ok largest move of the bar in one frame 0dp over 181 frames · ok the player grew over 47 frames · ok the tabs stayed in place as the player opened beside the pages |  |
| PASS | player | round · split · cover | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · split · lyrics | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| INFO | player | round · split · lyrics, controls gone | the controls stayed (paused, or held by a menu) |  |
| PASS | player | round · split · queue | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · split · song info | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0 |  |
| PASS | player | round · full · cover | window 933x704 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0 |  |
| PASS | player | round · full · lyrics | window 933x704 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| INFO | playback | state and output | this phone, up next 39 |  |
| INFO | playback | in-app player | page worst stand-still 0 ms, stalls 0, other Siren players: not asked (not signed in) |  |
| FAIL | spotify | sign-in and request limit | no Client ID |  |
| INFO | spotify | requests (today and this run) | 0 today (0 browsing), 429 × 0 |  |
| INFO | spotify | liked list and songs made ahead | pages web 0 / developer API 0, 429 × 0, pregen idle |  |
| SKIP | spotify | Web API answer (/me) | not signed in |  |
| SKIP | spotify | player state (/me/player) | not signed in |  |
| SKIP | spotify | queue (/me/player/queue) | not signed in |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 3173 |
| SKIP | spotify | web player library (signed in) | web player not signed in |  |
| WARN | spotify | canvas | answered, no clip | 104 |
| INFO | player | skip trace | no ⏭ / ⏮ pressed since the app started |  |
| INFO | player | lyric clock | lyricClock: reports/min=2.6 meanErr=210ms snaps=12 |  |
| INFO | spotify | home recent | seen 0 places, app heard 0 songs, history asked not yet this run, played since |  |
| PASS | apple | artist art: Apple Music artist page (no sign-in) | artist art: found 1487570516 wide with logo, no motion (video: videoArtwork=null, wideVideoArtwork=null, web editorialVideo=none), photo 197 KB (search jp 258 ms, page 932 ms, songs 1247 ms, web motion 1792 ms, photo 304 ms) | 6336 |
| INFO | apple | apple motion: moving album cover on the public album page (no sign-in) | apple motion: no album, album: no artist or album name; web: no album id; kept 0 | 3106 |
| INFO | apple | apple notes: album editor's notes on the public album page (no sign-in) | apple notes: album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45); kept 0 | 2664 |
| FAIL | youtube music | stream: video oZpYEEcvu5I (playing) | only the first megabyte comes (every client refused past it): the song stops after ~1 minute | 674 |
| PASS | youtube music | stream: video dQw4w9WgXcQ | itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32, bytes past 1 MB come | 672 |
| WARN | youtube music | what the playing song is | official music video |  |
| PASS | youtube music | signed-in player (InnerTubeX) | signed in; last: video SX_ViT4Ra7k: itag 774 Opus 288kbps 48kHz, 8496608 bytes, InnerTubeX WEB_REMIX__nopo (signed in) |  |
| PASS | youtube music | last stream that broke while playing | none since the app started |  |
| PASS | youtube music | last song that did not start | none since the app started |  |
| PASS | youtube music | search answer: rows as they came | signed in: 19 song rows of 'BLOODY STREAM Coda'; last search: top PLAYLIST, songs 27, videos 0, artists 6, albums 3, playlists 7; plain: 1 card, shelves | 2620 |
| PASS | youtube music | fallback mode: last stand-ins | none since the app started |  |
| PASS | youtube music | start times: last songs | 12 events |  |
| PASS | lyrics | now playing: what was found | Namuwiki · Apple Music (lrc.red): 42 lines synced, 42 translated |  |
| PASS | lyrics | providers: the playing song | 6 providers, 64 candidates | 3783 |
| PASS | lyrics | apple ttml hosts | 2 of 2 hosts answered | 1436 |
| INFO | lyric video reading | recent readings | last: waits for charging (0 of 1 found) |  |
| WARN | lyric video reading | models | not downloaded yet (3 of 3; fetched at the first reading) | 1121 |
| PASS | lyric video reading | player API: video jNQXAC9IVRw | 1 of 3 clients gave picture streams | 596 |
| PASS | lyric video reading | picture file: first 64 KB | HTTP 200, 65536 bytes | 299 |
| PASS | lyric video reading | YouTube's page: 3 frames | 3 frames seen | 2765 |
| SKIP | lyric video reading | models: a drawn Korean line | models not downloaded yet |  |
| PASS | transitions | 1. portrait | 704x932dp, kept |  |
| PASS | transitions | 1. portrait: player · cover | window 704x933 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 1. portrait: player · lyrics | window 704x933 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape | 932x704dp, kept |  |
| PASS | transitions | 2. landscape: split · cover | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 2. landscape: split · lyrics | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 3. folded | 475x751dp, kept |  |
| PASS | transitions | 3. folded: player · cover | window 475x751 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 3. folded: player · lyrics | window 475x751 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| SKIP | transitions | 4. portrait | no change in 30 s |  |
| SKIP | transitions | 5. landscape | skipped |  |
| PASS | transitions | 6. unfolded | 932x704dp, kept |  |
| PASS | transitions | 6. unfolded: split · cover | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 6. unfolded: split · lyrics | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |
| PASS | transitions | 7. split screen | 463x704dp, kept |  |
| PASS | transitions | 7. split screen: player · cover | window 463x704 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.012993185 |  |
| PASS | transitions | 7. split screen: player · lyrics | window 463x704 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.012993185 |  |
| PASS | transitions | 8. whole screen | 932x704dp, kept |  |
| PASS | transitions | 8. whole screen: split · cover | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0 |  |
| PASS | transitions | 8. whole screen: split · lyrics | window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0 |  |

## Details

### INFO · device · phone and app
```
app: Siren Next 2.8.7 (code 1028, release)
device: samsung SM-F971N (h8q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 159.0.8154.107
language: ko_KR
window: 933x704dp, density 2.625, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: tuki. - 晩餐歌 (YTM, 220 s, paused)
```

### INFO · device · crashes and freezes
```
system: no exits recorded
```

### INFO · device · speed
```
no frames recorded (release build)

this start: first frame 0.12 s, home row -, fresh row -
```

### INFO · player · layout now
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.10161689
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 515.4,40.0,885.5,410.1
plateau: 476.3,380.1,924.6,559.2
strip: 476.3,570.8,924.6,642.8
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 52.7,-422.7,1348.2,872.8
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 720x720
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 70
further ahead: 20 of 20 songs' mirrors on the phone, 58 made since the app started
```

### INFO · player · round · pages
```
picture: shots/r1_pages.jpg
```

### PASS · player · round · opened by the music bar
```
ok largest move of the bar in one frame 0dp over 181 frames
ok the player grew over 47 frames
info largest move of the pane in one frame 744dp
ok the tabs stayed in place as the player opened beside the pages
info music bar 482–917dp → none
```

### PASS · player · round · split · cover
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 515.4,40.0,885.5,410.1
plateau: 476.3,418.1,924.6,601.1
strip: 476.3,613.1,924.6,685.1
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 52.7,-422.7,1348.2,872.8
picture: shots/r2_cover.jpg
mirror seams: top: across 1.5, around 1.2, mirror texture 6.9; bottom: across 3.0, around 6.2, mirror texture 27.6; left: across 10.1, around 7.9, mirror texture 68.0; right: across 5.7, around 4.0, mirror texture 56.4
```

### PASS · player · round · split · lyrics
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 496.3,52.0,560.3,116.0
plateau: 476.3,470.1,924.6,653.1
strip: 476.3,665.1,924.6,737.1 content=0.0
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 416.3,-28.0,640.3,196.0
picture: shots/r2_lyrics.jpg
```

### PASS · player · round · split · queue
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 515.4,40.0,885.5,410.1
plateau: 476.3,44.0,924.6,188.0
strip: 476.3,196.0,924.6,268.0
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 52.7,-422.7,1348.2,872.8
picture: shots/r2_queue.jpg
```

### PASS · player · round · split · song info
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=1.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 515.4,40.0,885.5,410.1
plateau: 476.3,44.0,924.6,188.0
strip: 476.3,196.0,924.6,268.0
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 52.7,-422.7,1348.2,872.8
picture: shots/r2_song_info.jpg
```

### PASS · player · round · full · cover
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=0.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 0.0,0.0,932.6,704.0
cover: 0.0,123.4,466.3,589.7
plateau: 482.3,261.7,916.6,491.7
strip: 482.3,503.7,916.6,559.7
clip box: 0.0,0.0,466.3,704.0 (melt 12.0, plateau 16.0 from its edge)
sheet: -582.9,-459.4,1049.1,1172.6
picture: shots/r3_cover.jpg
mirror seams: top: across 0.4, around 0.9, mirror texture 6.8; bottom: across 3.5, around 4.0, mirror texture 29.5; left: at the window's border; right: across 7.0, around 3.5, mirror texture 51.8
```

### PASS · player · round · full · lyrics
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=1.0 lyrics=1.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 0.0,0.0,932.6,704.0
cover: 0.0,0.0,466.3,466.3
plateau: 16.0,439.1,450.3,669.1
strip: 482.3,613.1,916.6,669.1
clip box: 0.0,0.0,466.3,704.0 (melt 12.0, plateau -450.3 from its edge)
sheet: -582.9,-582.9,1049.1,1049.1
picture: shots/r3_lyrics.jpg
```

### INFO · playback · state and output
```
playing: false, position 125 s of 220 s
shuffle false, repeat OFF
output: this phone
from: NONE, up next 39 songs
in-app player (streaming scope): false
last fades (in-app player): none
in-app player reconnects: 0, pages made again: 0, last no-device recovery: -
Connect (last 10): none
media keys and session (last 10): -844s connected io.github.ihaival.siren | -844s connected io.github.ihaival.siren | -844s connected com.samsung.wearable.watchuniteplugin
output picks (last 10): none
```

### INFO · playback · in-app player
```
page heartbeat: none heard, worst stand-still 0ms, stalls over 1000ms: 0
heartbeats: none
states (last 40): none
commands (last 40): none
Spotify answers (last 20): none
hidden web pages now: none
new web pages held for a song start: 0
other Siren apps installed: none
other Siren players on this Spotify account: not asked (not signed in)
```

### FAIL · spotify · sign-in and request limit
```
client ID: not set
signed in: false, streaming scope: false
waiting: no
web player fallback: on, usable true, signed in false, answers this run 0 (failed 0)
web sign-in (last 30): not opened this run
```

### INFO · spotify · requests (today and this run)
```
today: 0 requests, 0 browsing (budget 1500)
this run: 429 × 0, budget refusals 0, refused paths skipped 0
last wait: none
today by kind:
this run by kind:
```

### INFO · spotify · liked list and songs made ahead
```
liked list: none kept, pages web 0 / developer API 0, whole reads 0, cut short 0
pregen: idle, job no run this start
stopped: no
```

### WARN · spotify · canvas
```
setting: wifi, page usable: true, web signed in: false
record: 0 with a clip, 0 none
last question: none yet
last skipped: no Spotify match asked
clip player: opens 0, errors 0, reopened 0, surface back 0
canvas bands: 0 banded / 0 judged
canvas place: cover 50 %, main 0 %
stage changes:
  NMA_isZYsYQ: plain (first song)
  rkYuufTXkL8: dissolve
  oZpYEEcvu5I: dissolve
last dissolve: first frame covered 100 %, wiped at 25 / 50 / 75 % = 25 / 50 / 76 %
probe: ok none ()
```

### INFO · spotify · home recent
```
seen 0 places, app heard 0 songs, history asked not yet this run, played since
```

### PASS · apple · artist art: Apple Music artist page (no sign-in)
```
last on this phone: not asked since the app started
my artists kept: 0 / 0, 0 KB (others 0 KB)
artist releases: none yet
last artist times: none since the app started
moving photo, last page: none since the app started
moving photo, last one: none since the app started
known artist (Imagine Dragons, us): found 358714030 wide with logo, motion (video: videoArtwork.motionArtistSquare1x1, wideVideoArtwork.motionArtistFullscreen16x9, wideVideoArtwork.motionArtistWide16x9, web editorialVideo.motionArtistFullscreen16x9, web editorialVideo.motionArtistSquare1x1, web editorialVideo.motionArtistWide16x9); the player gets one file .mp4 1080x1080
```

### INFO · apple · apple motion: moving album cover on the public album page (no sign-in)
```
song playing: tuki. —  (YTM); stores in turn kr, us, jp; answer from jp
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
web player token: token read, ends in 79288 min
  song playing: web: no album id
  known album: web: motionDetailSquare, motionDetailTall, motionSquareVideo1x1, motionTallVideo3x4, notes (3858 chars)
store: 0 albums with a moving cover, 0 without; setting on; over Canvas (setting) off; song playing: no moving cover; last skip: -
```

### INFO · apple · apple notes: album editor's notes on the public album page (no sign-in)
```
song playing's album: no Apple album with the same artist and name
known album (Taylor Swift — Midnights, us): album 1649434996: notes from modalPresentationDescriptor.paragraphText (short 0, whole 2400 chars); keys: contentDescriptor{kind,identifiers,url,locale}, contentDescriptor{kind,identifiers,url}, modalPresentationDescriptor{headerTitle,headerSubtitle,paragraphText}, paragraphText(2406), containerContentDescriptor{kind,identifiers,url}, socialProfileContentDescriptor, description(45)
store: 0 albums with notes, 0 without; language ko; last skip: -
```

### FAIL · youtube music · stream: video oZpYEEcvu5I (playing)
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3562219 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 LOGIN_REQUIRED (로그인하여 봇이 아님을 확인하세요.), 0 audio formats
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3562219 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 50 ms; past 1 MB: HTTP 403
IOS 20.10.4 first range: 65536 bytes in 44 ms; past 1 MB: HTTP 403
```

### PASS · youtube music · stream: video dQw4w9WgXcQ
```
visitor id: yes
ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10)
ANDROID_VR 1.43.32: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.43.32)
IOS 20.10.4: HTTP 200 OK, 5 audio formats (best itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, IOS 20.10.4)
ANDROID_VR 1.65.10 first range: 65536 bytes in 57 ms; past 1 MB: HTTP 403
ANDROID_VR 1.43.32 first range: 65536 bytes in 44 ms; past 1 MB: OK
IOS 20.10.4 first range: 65536 bytes in 13 ms; past 1 MB: OK
```

### WARN · youtube music · what the playing song is
```
MUSIC_VIDEO_TYPE_OMV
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
  'Coda - bloody stream (Slowed' / 'Dera • 조회수 75만회 • 5:01' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM - JoJo's Bizar' / 'Anime Pro - Anime on Piano • 조회수 25만' row watch, title watch, item id yes, play none, type UGC -> SONG
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watch, type ATV -> ALBUM (not playable)
  'JOJO SONO CHINO SADAME' / '노래 • 富永TOMMY弘明' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM' / '노래 • 道玄坂下り隊' row watch, title watch, item id yes, play none, type ATV -> SONG
  'il vento d'oro' / '노래 • Yugo Kanno' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream – Coda - JoJo'' / '동영상 • Irale - Music • 조회수 1천회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'JoJo's Bizarre Adventure Op ' / '동영상 • Idk Pochiツ • 조회수 51만회' row watch, title watch, item id yes, play none, type UGC -> SONG
  'chase' / '노래 • batta' row watch, title watch, item id yes, play none, type ATV -> SONG
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row watch, title watch, item id yes, play none, type ATV -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id)
  'BLOODY STREAM' / 'Coda • BLOODY STREAM • 4:22' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM (from "JoJo's ' / 'LMR City Pop • BLOODY STREAM (from "' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Great Days' / 'Karen Aoki 및 Daisuke Hasegawa • Grea' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Roundabout (2008 Remaster)' / 'Yes • Fragile • 8:36' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Goodbye Nostalgia' / 'Coda Piano Trio • ebony & ivory • 4:' row watch, title watch, item id yes, play none, type ATV -> SONG
  'Bloody Stream (Bounce Remix)' / 'jason miller • Accel+ • 4:15' row watch, title watch, item id yes, play none, type ATV -> SONG
  'JoJo Sonochino Kioku～end of ' / 'JO☆STARS, 富永TOMMY弘明, Coda 및 橋本仁 • Jo' row watch, title watch, item id yes, play none, type ATV -> SONG
  'ジョジョ その血の記憶〜END OF THE WORLD' / 'JO☆STARS ～TOMMY,Coda,JIN～ • JoJo Son' row watch, title watch, item id yes, play none, type ATV -> SONG
  'CRAZY NOISY BIZARRE TOWN' / 'THE DU • CRAZY NOISY BIZARRE TOWN • ' row watch, title watch, item id yes, play none, type ATV -> SONG
  'BLOODY STREAM -3Key(原曲歌手:Cod' / '歌っちゃ王 • BLOODY STREAM(ガイド無しカラオケ)[原曲歌' row watch, title watch, item id yes, play none, type ATV -> SONG
--- the same without the account ---
signed out, client WEB_REMIX 1.20250317.01.00, hl ko, gl KR
plain: 1 card, shelves [], 14 rows (0 without an id)
  'BLOODY STREAM' / '싱글 • Coda • 2013년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'Coda' / '아티스트 • 구독자 7.09만명' row browse ARTIST, title none, item id no, play none -> ARTIST (not playable)
  'JoJo All OP 1-10 (Full Songs' / '재생목록 • AniMelody • 조회수 2532만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Bloody Stream Remastered' / '재생목록 • Goatman Gamer • 조회수 470회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'BLOODY STREAM(ガイド無しカラオケ)[原曲歌' / '앨범 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'BLOODY STREAM(カラオケ)[原曲歌手:Cod' / '싱글 • 歌っちゃ王 • 2024년' row browse ALBUM, title none, item id no, play watchPlaylist -> ALBUM (not playable)
  'JoJo's Bizarre Adventure' / '재생목록 • YouTube Music • 79곡' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'every bloody stream but' / '재생목록 • Joel • 조회수 3.9만회' row browse PLAYLIST, title none, item id no, play watchPlaylist -> PLAYLIST (not playable)
  'Choomcherd Virapat' / '프로필 • @choomcherdvirapat2878' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
  'MATEMATIK' / '프로필 • @Matematik113' row browse USER_CHANNEL, title none, item id no, play none -> ARTIST (not playable)
album page 'BLOODY STREAM': 2 rows
  'BLOODY STREAM' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
  'BLOODY STREAM (instrumental)' / '' row clickTrackingParams, title clickTrackingParams, item id yes, play none, policy GREY_OUT -> SONG, fixed none, read as 0s by ''
songs filter: 0 card, shelves [], 0 rows (0 without an id)
last search by the app: top PLAYLIST, songs 27, videos 0, artists 6, albums 3, playlists 7; plain: 1 card, shelves [], 29 rows (0 without an id); songs filter: 0 card, shelves [노래 20], 20 rows (0 without an id); signed in
```

### PASS · youtube music · start times: last songs
```
-858s video NMA_isZYsYQ: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 5485 ms [visitor id 198 ms, InnerTubeX answered 4998 ms, range past 1 MB came 287 ms]
-858s video NMA_isZYsYQ: player had the address after 5485 ms, ready to play 74 ms later
-856s video 2eNEQ0cQtkI: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 1381 ms [visitor id 0 ms, InnerTubeX answered 1312 ms, range past 1 MB came 69 ms]
-856s video 2eNEQ0cQtkI: player had the address after 1381 ms, ready to play 7 ms later
-401s video rkYuufTXkL8: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 1571 ms [visitor id 0 ms, InnerTubeX answered 1478 ms, range past 1 MB came 92 ms]
-401s video rkYuufTXkL8: player had the address after 1579 ms, ready to play 30 ms later
-400s video EuGRBnGWVmE: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 1314 ms [visitor id 0 ms, InnerTubeX answered 1210 ms, range past 1 MB came 103 ms]
-400s video EuGRBnGWVmE: player had the address after 1314 ms, ready to play 7 ms later
-382s video oZpYEEcvu5I: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 1959 ms [visitor id 0 ms, InnerTubeX answered 1892 ms, range past 1 MB came 67 ms]
-382s video oZpYEEcvu5I: player had the address after 1960 ms, ready to play 14 ms later
-380s video SX_ViT4Ra7k: address from InnerTubeX WEB_REMIX__nopo (signed in) (itag 774) after 1905 ms [visitor id 0 ms, InnerTubeX answered 1819 ms, range past 1 MB came 85 ms]
-380s video SX_ViT4Ra7k: player had the address after 1905 ms, ready to play 13 ms later
```

### PASS · lyrics · now playing: what was found
```
tuki. - 晩餐歌
source: Namuwiki · Apple Music (lrc.red), 42 lines, synced true, word timing true, translated lines 42, pronunciation true
credit lines: 0, first sung line at 9560 ms, made for a 217 s recording (song 220 s)
linked by hand: no
last lines: 172478ms 愛してるを並べるから | 176728ms 何万回の夜を過ごしたって 忘れぬような | 181757ms 最高のフルコースを頂戴
page on synced lines (this run):
retime LyricsPlus: synced 17 lines, last 148430ms お願い その赤い足跡を辿って 会いにきて | 169870ms まるでこの世界で二人だけみたいだね | 179470ms なんて少しだけ夢をみてしまっただけ
  page 26 lines, found 26, last 辿って 会いにきて | 二人だけみたいだね | 夢をみてしまっただけ
  page lines left out 0
  synced lines kept without page text 0; result 26 lines, last 151413ms 辿って 会いにきて | 172284ms 二人だけみたいだね | 180870ms 夢をみてしまっただけ
apple ttml: isrc yes, by isrc, host lrc.red, answer 200, 58 lines, word sync true, 1136 ms, isrc from deezer, tr=en-US tl=ja-Latn
lyrics lookup times:
KICK BACK: first 1.2 s, all 2.1 s (translation)
祝福: first 1.3 s, all 2.6 s (translation)
新時代 (ウタ from ONE PIECE FILM RE: first 1.3 s, all 2.5 s (translation)
How It’s Done: first 1.3 s, all 2.6 s (translation)
ACELERADA: first 1.0 s, all 17.4 s
晩餐歌: first 1.1 s, all 3.4 s (translation)
APT.: first 5.0 s, all 5.0 s (skipped past)
Lemon: first 1.1 s, all 1.9 s (translation)
JANE DOE: first 2.5 s, all 3.3 s (translation)
synced sources over the last songs:
apple_ttml: shown 7, answered 7, nothing 2, not waited for 0, skipped 0 (of 9 songs)
lyricsplus: shown 2, answered 6, nothing 0, not waited for 3, skipped 0 (of 9 songs)
betterlyrics: shown 0, answered 0, nothing 9, not waited for 0, skipped 0 (of 9 songs)
portato: shown 0, answered 0, nothing 9, not waited for 0, skipped 0 (of 9 songs)
unison: shown 0, answered 1, nothing 8, not waited for 0, skipped 0 (of 9 songs)
ytm_lyrics: shown 0, answered 9, nothing 0, not waited for 0, skipped 0 (of 9 songs)
netease: shown 0, answered 4, nothing 4, not waited for 1, skipped 0 (of 9 songs)
lrclib: shown 0, answered 0, nothing 2, not waited for 7, skipped 0 (of 9 songs)
qq: shown 0, answered 0, nothing 0, not waited for 9, skipped 0 (of 9 songs)
kugou: shown 0, answered 2, nothing 5, not waited for 2, skipped 0 (of 9 songs)
```

### PASS · lyrics · providers: the playing song
```
tuki. - 晩餐歌
LRCLIB: 20
Kugou: 20
QQ Music: 8
Apple Music (lrc.red): 4
NetEase: 9
Genius: 3
best: LRCLIB · tuki. - 晩餐歌 (220 s, synced true)
```

### PASS · lyrics · apple ttml hosts
```
lrc.red 200, 46 lines, word sync true (218 ms)
lyrics-api.binimum.org 200, 1 results (1218 ms)
```

### INFO · lyric video reading · recent readings
```
12-20 01:44 · auto · sma$her 및 MXZI - ACELERADA · waits for charging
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

### PASS · transitions · 1. portrait: player · cover
```
window 704x933 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=38.857143, bottom=14.857142, gesture=32.0)
pane: 0.0,0.0,704.0,932.6
cover: 56.6,38.9,647.4,629.7
plateau: 56.6,629.7,647.4,829.7
strip: 56.6,841.7,647.4,913.7
sheet: -682.0,-699.7,1386.0,1368.3
picture: shots/t1_cover.jpg
mirror seams: top: across 1.5, around 0.8, mirror texture 5.8; bottom: under the plateau; left: across 7.3, around 3.6, mirror texture 55.3; right: across 3.2, around 2.6, mirror texture 56.8
```

### PASS · transitions · 1. portrait: player · lyrics
```
window 704x933 kind UPRIGHT_SINGLE open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.857143, bottom=14.857142, gesture=32.0)
pane: 0.0,0.0,704.0,932.6
cover: 28.0,50.9,92.0,114.9
plateau: 56.6,681.7,647.4,881.7
strip: 56.6,893.7,647.4,965.7 content=0.0
sheet: -52.0,-29.1,172.0,194.9
picture: shots/t1_lyrics.jpg
```

### PASS · transitions · 2. landscape: split · cover
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 515.4,40.0,885.5,410.1
plateau: 476.3,418.1,924.6,601.1
strip: 476.3,613.1,924.6,685.1
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 52.7,-422.7,1348.2,872.8
picture: shots/t2_cover.jpg
mirror seams: top: across 1.5, around 1.2, mirror texture 6.9; bottom: across 3.0, around 6.2, mirror texture 27.6; left: across 10.1, around 7.9, mirror texture 68.0; right: across 5.7, around 4.0, mirror texture 56.4
```

### PASS · transitions · 2. landscape: split · lyrics
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 496.3,52.0,560.3,116.0
plateau: 476.3,470.1,924.6,653.1
strip: 476.3,665.1,924.6,737.1 content=0.0
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 416.3,-28.0,640.3,196.0
picture: shots/t2_lyrics.jpg
```

### PASS · transitions · 3. folded: player · cover
```
window 475x751 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=41.904762, bottom=14.857142, gesture=32.0)
pane: 0.0,0.0,475.4,751.2
cover: 14.5,0.0,460.9,446.4
plateau: 8.0,446.4,467.4,656.4
strip: 8.0,668.4,467.4,732.4
sheet: -543.5,-558.0,1018.9,1004.4
picture: shots/t3_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 6.4, around 5.9, mirror texture 59.8; right: across 2.0, around 2.4, mirror texture 50.7
```

### PASS · transitions · 3. folded: player · lyrics
```
window 475x751 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=41.904762, bottom=14.857142, gesture=32.0)
pane: 0.0,0.0,475.4,751.2
cover: 28.0,53.9,92.0,117.9
plateau: 8.0,490.4,467.4,700.4
strip: 8.0,712.4,467.4,776.4 content=0.0
sheet: -52.0,-26.1,172.0,197.9
picture: shots/t3_lyrics.jpg
```

### PASS · transitions · 6. unfolded: split · cover
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 515.4,40.0,885.5,410.1
plateau: 476.3,418.1,924.6,601.1
strip: 476.3,613.1,924.6,685.1
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 52.7,-422.7,1348.2,872.8
picture: shots/t6_cover.jpg
mirror seams: top: across 1.5, around 1.1, mirror texture 6.5; bottom: across 3.0, around 6.7, mirror texture 28.4; left: across 13.1, around 8.0, mirror texture 69.8; right: across 3.3, around 2.9, mirror texture 47.0
```

### PASS · transitions · 6. unfolded: split · lyrics
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 496.3,52.0,560.3,116.0
plateau: 476.3,470.1,924.6,653.1
strip: 476.3,665.1,924.6,737.1 content=0.0
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 416.3,-28.0,640.3,196.0
picture: shots/t6_lyrics.jpg
```

### PASS · transitions · 7. split screen: player · cover
```
window 463x704 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.012993185
insets: Insets(top=0.0, bottom=0.0, gesture=32.0)
pane: 0.0,0.0,463.2,704.0
cover: 30.6,0.0,432.6,402.0
plateau: 8.0,396.8,455.2,606.0
strip: 8.0,617.9,455.2,681.9
sheet: -471.9,-502.5,935.1,904.5
picture: shots/t7_cover.jpg
mirror seams: top: at the window's border; bottom: under the plateau; left: across 8.0, around 8.2, mirror texture 68.0; right: across 2.4, around 2.6, mirror texture 47.7
```

### PASS · transitions · 7. split screen: player · lyrics
```
window 463x704 kind SHORT_COVER open=1.0 expand=0.0 lyrics=1.0 sheet=0.012993185
insets: Insets(top=0.0, bottom=0.0, gesture=32.0)
pane: 0.0,0.0,463.2,704.0
cover: 28.0,12.0,92.0,76.0
plateau: 8.0,440.3,455.2,649.4
strip: 8.0,661.3,455.2,725.3 content=0.012993157
sheet: -52.0,-68.0,172.0,156.0
picture: shots/t7_lyrics.jpg
```

### PASS · transitions · 8. whole screen: split · cover
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=0.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 515.4,40.0,885.5,410.1
plateau: 476.3,418.1,924.6,601.1
strip: 476.3,613.1,924.6,685.1
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 52.7,-422.7,1348.2,872.8
picture: shots/t8_cover.jpg
mirror seams: top: across 1.5, around 1.1, mirror texture 6.5; bottom: across 3.0, around 6.7, mirror texture 28.4; left: across 13.1, around 8.0, mirror texture 69.8; right: across 3.3, around 2.9, mirror texture 47.0
```

### PASS · transitions · 8. whole screen: split · lyrics
```
window 933x704 kind FOLD_SPLIT open=1.0 expand=0.0 lyrics=1.0 sheet=0.0
insets: Insets(top=40.0, bottom=14.857142, gesture=32.0)
pages: 0.0,0.0,464.3,704.0
pane: 468.3,0.0,932.6,704.0
cover: 496.3,52.0,560.3,116.0
plateau: 476.3,470.1,924.6,653.1
strip: 476.3,665.1,924.6,737.1 content=0.0
clip box: 468.3,0.0,932.6,704.0 (melt 0.0, plateau -456.3 from its edge)
sheet: 416.3,-28.0,640.3,196.0
picture: shots/t8_lyrics.jpg
```
