# Siren self test 0.9.81 · SM-F956N
2026-12-02 12:52:09 GMT+09:00, 133 s

**2 fail · 15 warn · 36 pass · 2 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 0.9.81 · SM-F956N · Android 17 |  |
| PASS | player | cover | ok plateau as wide as the cover (391dp) · ok mirror on (1.00) · ok badge "AAC 256kbps" |  |
| WARN | player | lyrics | ok mirror on (1.00) · WARN cover only 16% of its column (64 of 391dp) |  |
| PASS | player | queue | nothing to check |  |
| INFO | player | frames while switching | before 61 / 1423 (4.3%), after 90 / 1916 (4.7%) (janky / frames since the last report) |  |
| PASS | transitions | 1. landscape | 960x391dp, kept, first frame 43 ms |  |
| WARN | transitions | 1. landscape: cover | ok badge "AAC 256kbps" · WARN cover only 38% of its column (361 of 960dp) |  |
| PASS | transitions | 1. landscape: lyrics | ok plateau as wide as the cover (361dp) · ok mirror on (1.00) |  |
| PASS | transitions | 2. portrait | 391x960dp, kept, first frame 19 ms |  |
| PASS | transitions | 2. portrait: cover | ok plateau as wide as the cover (391dp) · ok mirror on (1.00) · ok badge "AAC 256kbps" |  |
| WARN | transitions | 2. portrait: lyrics | ok mirror on (1.00) · WARN cover only 16% of its column (64 of 391dp) |  |
| PASS | transitions | 3. unfolded | 750x873dp, kept, first frame 45 ms |  |
| PASS | transitions | 3. unfolded: cover | ok plateau as wide as the cover (750dp) · ok mirror on (1.00) · ok badge "AAC 256kbps" |  |
| WARN | transitions | 3. unfolded: lyrics | ok mirror on (1.00) · WARN cover only 9% of its column (64 of 750dp) |  |
| PASS | transitions | 4. landscape | 873x750dp, kept, first frame 36 ms |  |
| PASS | transitions | 4. landscape: cover | ok badge "AAC 256kbps" |  |
| FAIL | transitions | 4. landscape: lyrics | FAIL plateau 328dp but cover 436dp wide · ok mirror on (1.00) |  |
| PASS | transitions | 5. portrait | 750x873dp, kept, first frame 36 ms |  |
| PASS | transitions | 5. portrait: cover | ok plateau as wide as the cover (750dp) · ok mirror on (1.00) · ok badge "AAC 256kbps" |  |
| WARN | transitions | 5. portrait: lyrics | ok mirror on (1.00) · WARN cover only 9% of its column (64 of 750dp) |  |
| PASS | transitions | 6. folded | 391x960dp, kept, first frame 61 ms |  |
| PASS | transitions | 6. folded: cover | ok plateau as wide as the cover (391dp) · ok mirror on (1.00) · ok badge "AAC 256kbps" |  |
| WARN | transitions | 6. folded: lyrics | ok mirror on (1.00) · WARN cover only 16% of its column (64 of 391dp) |  |
| INFO | transitions | window changes since the app started | 6 changes since the app started, never re-created |  |
| INFO | sound | output and quality badge | this phone's speaker: badge "AAC 256kbps" | 317 |
| WARN | spotify | sign-in and request limit | daily quota used up, 5 h left |  |
| WARN | spotify | app 1 (5999…2e55) | daily quota used up, 5 h left |  |
| WARN | spotify | app 2 (551e…a652) | daily quota used up, 5 h left |  |
| WARN | spotify | app 3 (3cfe…22c1) | daily quota used up, 5 h left |  |
| WARN | spotify | app 4 (49b6…7a9d) | daily quota used up, 5 h left |  |
| WARN | spotify | app 5 (83bc…e02d) | daily quota used up, 5 h left |  |
| SKIP | spotify | Web API answer (/me) | not asked while Spotify asks to wait |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 212 |
| INFO | spotify | cache since the app started | 63% from the cache, 100 saved answers (1 MB) |  |
| PASS | apple | web player, sign-in kept | page up and signed in |  |
| INFO | lyrics | now playing: what was found | Namuwiki · LRCLIB: 32 lines synced, 32 translated |  |
| PASS | lyrics | provider: LRCLIB | 4 of 4 songs | 1757 |
| PASS | lyrics | provider: NetEase Cloud Music | 4 of 4 songs | 1293 |
| PASS | lyrics | provider: QQ Music | 4 of 4 songs | 3422 |
| PASS | lyrics | provider: 벅스 | 3 of 4 songs | 2793 |
| PASS | lyrics | provider: Kugou Lyrics | 2 of 4 songs | 1172 |
| SKIP | lyrics | provider: Musixmatch | no Musixmatch key set |  |
| PASS | lyrics | provider: 웹 검색 | 3 of 4 songs | 9059 |
| WARN | lyrics | provider: YouTube | 0 of 4 songs | 3076 |
| PASS | lyrics | provider: Genius | 4 of 4 songs | 7910 |
| PASS | lyrics | provider: lyrics.ovh | 1 of 4 songs, 3 without an answer | 7083 |
| PASS | lyrics | Namuwiki: SPITZ - 美しい鰭 | "美しい鰭": 32 translated lines, 0 plain | 1233 |
| PASS | lyrics | Namuwiki: IU - 밤편지 | "밤편지": 0 translated lines, 29 plain | 756 |
| PASS | lyrics | Namuwiki: YOASOBI - アイドル | "アイドル": 82 translated lines, 0 plain | 1113 |
| WARN | web | search: google | answered, no links | 2802 |
| PASS | web | search: naver | 30 links, first blog.naver.com/chjh0607 | 609 |
| PASS | web | search: daum | 15 links, first blog.naver.com/mazonmoon | 474 |
| PASS | web | search: ddg | 10 links, first blog.naver.com/ytjykj | 1916 |
| WARN | web | search: bing | answered, no links | 341 |
| PASS | web | search: namu | 9 links, first namu.wiki | 3513 |
| INFO | web | pages the lyrics search reads (now playing) | pages the lyrics search reads: 5 | 15067 |
| PASS | video | lyric video OCR: models | on the device, loaded in 290 ms |  |
| PASS | video | lyric video OCR: read a test line | "너의 목소리가 들려" (wanted "너의 목소리가 들려", 100% alike, 185 ms) |  |
| PASS | video | lyric video OCR: video decoders | c2.qti.avc.decoder, OMX.qcom.video.decoder.avc, c2.qti.avc.decoder.low_latency, OMX.qcom.video.decoder.avc.low_latency, c2.qti.vp9.decoder, OMX.qcom.video.decoder.vp9, c2.qti.vp9.decoder.low_latency, OMX.qcom.video.decoder.vp9.low_latency, c2.android.avc.decoder, OMX.google.h264.decoder, c2.android.vp9.decoder, OMX.google.vp9.decoder |  |
| PASS | video | lyric video OCR: YouTube search | "SPITZ 美しい鰭 가사 번역": 19 videos, 12 lyric videos (1034 ms) |  |
| PASS | video | lyric video OCR: video stream | 헤엄쳐 보자, 이 세상에서🐟: SPITZ - 아름다운 지느러미(美しい鰭) [가사/발음/한글 자막/해석/명탐정 코난 흑철의 어영 OST] |  |
| FAIL | video | lyric video OCR: video download | HTTP 403, 0 KB in 178 ms (0 Mbit/s) |  |
| INFO | frames | frame timing (jank) | janky frames 606 / 8177 (7.4%) |  |

## Details

### INFO · device · phone and app
```
app: 0.9.81 (code 332, debug)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 157.0.8103.50
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
screen class: tablet=false splitPlayer=false twoPane=false
battery saver: false
network: mobile, metered
permissions: POST_NOTIFICATIONS=yes, BLUETOOTH_CONNECT=yes, READ_MEDIA_AUDIO=yes
playing: SPITZ - 美しい鰭 (Spotify, 211 s, paused)
```

### PASS · player · cover
```
ok plateau as wide as the cover (391dp)
ok mirror on (1.00)
ok badge "AAC 256kbps"
info cover 391 of 391dp column
shot: player_0_cover.jpg
layout: {"art":[0,201,968,1169],"column":[0,0,968,2376],"plateau":[0,1514,968,2103],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475}
```

### WARN · player · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps" shown
WARN cover only 16% of its column (64 of 391dp)
shot: player_1_lyrics.jpg
layout: {"art":[69,194,228,352],"column":[0,0,968,2376],"plateau":[0,1514,968,2103],"plateauShown":false,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · player · queue
```
info plateau not shown
info mirror strength 1.00 (not checked here)
info badge "AAC 256kbps" hidden
shot: player_2_queue.jpg
layout: {"art":[69,194,228,352],"column":[0,0,968,2376],"plateau":[0,1514,968,2103],"plateauShown":false,"badgeShown":false,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":2,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 1. landscape
```
window now 960x391dp
frames before 93 / 1987 (4.7%), after 146 / 2284 (6.4%)
12:51:36.053 activity created #1 window 323x792dp
12:52:22.389 window 391x960 -> 960x391dp same activity #1
12:52:22.432   first frame at the new size after 43 ms
```

### WARN · transitions · 1. landscape: cover
```
info half-screen preview: plateau 361dp in the right column, cover 361dp (rule's exception)
info mirror strength 1.00 (not checked here)
ok badge "AAC 256kbps"
WARN cover only 38% of its column (361 of 960dp)
shot: t_1_landscape_0_cover.jpg
layout: {"art":[0,74,894,968],"column":[0,0,2376,968],"plateau":[1232,267,2126,762],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 1. landscape: lyrics
```
ok plateau as wide as the cover (361dp)
ok mirror on (1.00)
info badge "AAC 256kbps" shown
info cover 361 of 960dp column
shot: t_1_landscape_1_lyrics.jpg
layout: {"art":[0,74,894,968],"column":[0,0,2376,968],"plateau":[0,205,894,759],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 2. portrait
```
window now 391x960dp
frames before 167 / 2636 (6.3%), after 206 / 2878 (7.2%)
12:51:36.053 activity created #1 window 323x792dp
12:52:22.389 window 391x960 -> 960x391dp same activity #1
12:52:22.432   first frame at the new size after 43 ms
12:52:30.575 window 960x391 -> 391x960dp same activity #1
12:52:30.594   first frame at the new size after 19 ms
```

### PASS · transitions · 2. portrait: cover
```
ok plateau as wide as the cover (391dp)
ok mirror on (1.00)
ok badge "AAC 256kbps"
info cover 391 of 391dp column
shot: t_2_portrait_0_cover.jpg
layout: {"art":[0,201,968,1169],"column":[0,0,968,2376],"plateau":[0,1514,968,2103],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475}
```

### WARN · transitions · 2. portrait: lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps" shown
WARN cover only 16% of its column (64 of 391dp)
shot: t_2_portrait_1_lyrics.jpg
layout: {"art":[69,194,228,352],"column":[0,0,968,2376],"plateau":[0,1514,968,2103],"plateauShown":false,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 3. unfolded
```
window now 750x873dp
frames before 228 / 3173 (7.2%), after 267 / 3239 (8.2%)
12:52:22.389 window 391x960 -> 960x391dp same activity #1
12:52:22.432   first frame at the new size after 43 ms
12:52:30.575 window 960x391 -> 391x960dp same activity #1
12:52:30.594   first frame at the new size after 19 ms
12:52:39.079 window 391x960 -> 750x873dp same activity #1
12:52:39.125   first frame at the new size after 45 ms
```

### PASS · transitions · 3. unfolded: cover
```
ok plateau as wide as the cover (750dp)
ok mirror on (1.00)
ok badge "AAC 256kbps"
info cover 750 of 750dp column
shot: t_3_unfolded_0_cover.jpg
layout: {"art":[0,95,1856,1951],"column":[0,0,1856,2160],"plateau":[0,1298,1856,1887],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475}
```

### WARN · transitions · 3. unfolded: lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps" shown
WARN cover only 9% of its column (64 of 750dp)
shot: t_3_unfolded_1_lyrics.jpg
layout: {"art":[69,193,228,351],"column":[0,0,1856,2160],"plateau":[0,1298,1856,1887],"plateauShown":false,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 4. landscape
```
window now 873x750dp
frames before 291 / 3528 (8.2%), after 316 / 3832 (8.2%)
12:52:30.575 window 960x391 -> 391x960dp same activity #1
12:52:30.594   first frame at the new size after 19 ms
12:52:39.079 window 391x960 -> 750x873dp same activity #1
12:52:39.125   first frame at the new size after 45 ms
12:52:48.083 window 750x873 -> 873x750dp same activity #1
12:52:48.119   first frame at the new size after 36 ms
```

### PASS · transitions · 4. landscape: cover
```
info half-screen preview: plateau 328dp in the right column, cover 436dp (rule's exception)
info mirror strength 1.00 (not checked here)
ok badge "AAC 256kbps"
info cover 436 of 873dp column
shot: t_4_landscape_0_cover.jpg
layout: {"art":[0,74,1080,1154],"column":[0,0,2160,1856],"plateau":[1267,774,2080,1343],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475}
```

### FAIL · transitions · 4. landscape: lyrics
```
FAIL plateau 328dp but cover 436dp wide
ok mirror on (1.00)
info badge "AAC 256kbps" shown
info cover 436 of 873dp column
shot: t_4_landscape_1_lyrics.jpg
layout: {"art":[0,74,1080,1154],"column":[0,0,2160,1856],"plateau":[133,1093,946,1647],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 5. portrait
```
window now 750x873dp
frames before 344 / 4174 (8.2%), after 387 / 4413 (8.8%)
12:52:39.079 window 391x960 -> 750x873dp same activity #1
12:52:39.125   first frame at the new size after 45 ms
12:52:48.083 window 750x873 -> 873x750dp same activity #1
12:52:48.119   first frame at the new size after 36 ms
12:52:56.518 window 873x750 -> 750x873dp same activity #1
12:52:56.554   first frame at the new size after 36 ms
```

### PASS · transitions · 5. portrait: cover
```
ok plateau as wide as the cover (750dp)
ok mirror on (1.00)
ok badge "AAC 256kbps"
info cover 750 of 750dp column
shot: t_5_portrait_0_cover.jpg
layout: {"art":[0,94,1856,1950],"column":[0,0,1856,2160],"plateau":[0,1298,1856,1887],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475}
```

### WARN · transitions · 5. portrait: lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps" shown
WARN cover only 9% of its column (64 of 750dp)
shot: t_5_portrait_1_lyrics.jpg
layout: {"art":[69,193,228,351],"column":[0,0,1856,2160],"plateau":[0,1298,1856,1887],"plateauShown":false,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 6. folded
```
window now 391x960dp
frames before 410 / 4701 (8.7%), after 470 / 4794 (9.8%)
12:52:48.083 window 750x873 -> 873x750dp same activity #1
12:52:48.119   first frame at the new size after 36 ms
12:52:56.518 window 873x750 -> 750x873dp same activity #1
12:52:56.554   first frame at the new size after 36 ms
12:53:06.189 window 750x873 -> 391x960dp same activity #1
12:53:06.250   first frame at the new size after 61 ms
```

### PASS · transitions · 6. folded: cover
```
ok plateau as wide as the cover (391dp)
ok mirror on (1.00)
ok badge "AAC 256kbps"
info cover 391 of 391dp column
shot: t_6_folded_0_cover.jpg
layout: {"art":[0,200,968,1168],"column":[0,0,968,2376],"plateau":[0,1514,968,2103],"plateauShown":true,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475}
```

### WARN · transitions · 6. folded: lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps" shown
WARN cover only 16% of its column (64 of 391dp)
shot: t_6_folded_1_lyrics.jpg
layout: {"art":[69,194,228,352],"column":[0,0,968,2376],"plateau":[0,1514,968,2103],"plateauShown":false,"badgeShown":true,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### INFO · transitions · window changes since the app started
```
12:51:36.053 activity created #1 window 323x792dp
12:52:22.389 window 391x960 -> 960x391dp same activity #1
12:52:22.432   first frame at the new size after 43 ms
12:52:30.575 window 960x391 -> 391x960dp same activity #1
12:52:30.594   first frame at the new size after 19 ms
12:52:39.079 window 391x960 -> 750x873dp same activity #1
12:52:39.125   first frame at the new size after 45 ms
12:52:48.083 window 750x873 -> 873x750dp same activity #1
12:52:48.119   first frame at the new size after 36 ms
12:52:56.518 window 873x750 -> 750x873dp same activity #1
12:52:56.554   first frame at the new size after 36 ms
12:53:06.189 window 750x873 -> 391x960dp same activity #1
12:53:06.250   first frame at the new size after 61 ms
```

### INFO · sound · output and quality badge
```
output: this phone bt=false usb=false wired=false
codec: "" bits=16 kHz=48.0 tier=0
badge: AAC 256kbps | AAC 256kbps | AAC
device type 1 "SM-F956N" rates=48000 encodings=2
device type 2 "SM-F956N" rates=48000 encodings=2,4
device type 18 "SM-F956N" rates=8000,16000 encodings=2
a2dp proxy: connected
active device: none
vendor parameters: (none)
```

### WARN · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, plan: premium, streaming scope: true
waiting: 283 min (QUOTA_EXCEEDED (17063s), daily quota true)
web player fallback: on, usable true
```

### WARN · spotify · app 1 (5999…2e55)
```
roles first: none (spare)
wait: 283 min (QUOTA_EXCEEDED (17068s), daily quota true)
```

### WARN · spotify · app 2 (551e…a652)
```
roles first: 검색
wait: 283 min (QUOTA_EXCEEDED (17066s), daily quota true)
```

### WARN · spotify · app 3 (3cfe…22c1)
```
roles first: 아티스트·앨범·곡
wait: 283 min (QUOTA_EXCEEDED (17071s), daily quota true)
```

### WARN · spotify · app 4 (49b6…7a9d)
```
roles first: 보관함·재생목록
wait: 283 min (QUOTA_EXCEEDED (17065s), daily quota true)
```

### WARN · spotify · app 5 (83bc…e02d)
```
roles first: 재생 제어
wait: 283 min (QUOTA_EXCEEDED (17063s), daily quota true)
```

### INFO · spotify · cache since the app started
```
fresh from cache 48, old answers standing in 15, sent 36, 429 answers 5, web player answers 1 (failed 0)
```

### PASS · apple · web player, sign-in kept
```
MusicKit ready: true, problem: null
signed in now: true, signed in before: true, restoring: false
cookies (names only): geo, dslang, site, itre, itspod, vrep, media-user-token, mut-refresh, itua, pltvcid, pldfltcid, cmrc_shld_mk_ck
media-user-token cookie: true
Widevine: security level L1
```

### INFO · lyrics · now playing: what was found
```
SPITZ - 美しい鰭
source: Namuwiki · LRCLIB, 32 lines, synced true, translated lines 32
```

### PASS · lyrics · provider: LRCLIB
```
SPITZ - 美しい鰭: found: 24 lines synced, 0 translated (1130 ms)
IU - 밤편지: found: 27 lines synced, 0 translated (1119 ms)
YOASOBI - アイドル: found: 151 lines synced, 0 translated (1382 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (1753 ms)
```

### PASS · lyrics · provider: NetEase Cloud Music
```
SPITZ - 美しい鰭: found: 27 lines synced, 0 translated (1178 ms)
IU - 밤편지: found: 31 lines synced, 0 translated (1137 ms)
YOASOBI - アイドル: found: 83 lines synced, 0 translated (1293 ms)
Ed Sheeran - Shape of You: found: 116 lines synced, 0 translated (1230 ms)
```

### PASS · lyrics · provider: QQ Music
```
SPITZ - 美しい鰭: found: 35 lines synced, 0 translated (3421 ms)
IU - 밤편지: found: 31 lines synced, 0 translated (3420 ms)
YOASOBI - アイドル: found: 79 lines synced, 0 translated (1866 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (1869 ms)
```

### PASS · lyrics · provider: 벅스
```
SPITZ - 美しい鰭: none (405 ms)
IU - 밤편지: found: 23 lines synced, 0 translated (1307 ms)
YOASOBI - アイドル: found: 73 lines synced, 50 translated (1361 ms)
Ed Sheeran - Shape of You: found: 95 lines synced, 0 translated (2792 ms)
```

### PASS · lyrics · provider: Kugou Lyrics
```
SPITZ - 美しい鰭: found: 35 lines synced, 0 translated (1171 ms)
IU - 밤편지: none (525 ms)
YOASOBI - アイドル: none (442 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (759 ms)
```

### PASS · lyrics · provider: 웹 검색
```
SPITZ - 美しい鰭: found: 31 lines, 31 translated (4037 ms)
IU - 밤편지: none (0 ms)
YOASOBI - アイドル: found: 77 lines, 77 translated (6316 ms)
Ed Sheeran - Shape of You: found: 59 lines, 59 translated (9059 ms)
```

### WARN · lyrics · provider: YouTube
```
SPITZ - 美しい鰭: none (2868 ms)
IU - 밤편지: none (2467 ms)
YOASOBI - アイドル: none (2605 ms)
Ed Sheeran - Shape of You: none (3074 ms)
```

### PASS · lyrics · provider: Genius
```
SPITZ - 美しい鰭: found: 32 lines, 0 translated (3731 ms)
IU - 밤편지: found: 27 lines, 27 translated (5127 ms)
YOASOBI - アイドル: found: 70 lines, 0 translated (3017 ms)
Ed Sheeran - Shape of You: found: 91 lines, 85 translated (7909 ms)
```

### PASS · lyrics · provider: lyrics.ovh
```
SPITZ - 美しい鰭: no answer: HTTP 200 (7082 ms)
IU - 밤편지: no answer: HTTP 200 (7081 ms)
YOASOBI - アイドル: no answer: HTTP 200 (7081 ms)
Ed Sheeran - Shape of You: found: 95 lines, 0 translated (2212 ms)
```

### PASS · lyrics · Namuwiki: SPITZ - 美しい鰭
```
美しい鰭(SPITZ): HTTP 404
美しい鰭: article found, 32 translated lines, 0 plain lines
  section 97 lines: 32 foreign, 65 Korean, translated layout
```

### PASS · lyrics · Namuwiki: IU - 밤편지
```
밤편지(IU): HTTP 404
밤편지: article found, 0 translated lines, 29 plain lines
  section 31 lines: 0 foreign, 31 Korean
```

### PASS · lyrics · Namuwiki: YOASOBI - アイドル
```
アイドル(YOASOBI): HTTP 404
アイドル: article found, 82 translated lines, 0 plain lines
  foldout 244 lines: 82 foreign, 162 Korean, translated layout
```

### WARN · web · search: google
```
query: SPITZ 美しい鰭 가사 번역
google: 0 links (2802 ms, 0 links (page "SPITZ 美しい鰭 가사 번역 - Google 검색" · www.google.com/search · 56 links on it))
```

### PASS · web · search: naver
```
query: SPITZ 美しい鰭 가사 번역
naver: 30 links (608 ms, HTTP 200)
  https://m.blog.naver.com/chjh0607/224221606795
  https://m.blog.naver.com/ruddy0511/224473629751
  https://m.blog.naver.com/suzy5182/224002255022
  https://m.blog.naver.com/ytjykj/224430295214
  https://m.blog.naver.com/onee24/223081756512
  https://m.blog.naver.com/ddudin2eo/223114209926
  https://m.blog.naver.com/suny020204/224178822744
  https://m.blog.naver.com/rosebud07/223129620732
```

### PASS · web · search: daum
```
query: SPITZ 美しい鰭 가사 번역
daum: 15 links (474 ms, HTTP 200)
  https://blog.naver.com/mazonmoon/223927609298
  https://blog.naver.com/chjh0607/224221606795
  https://blog.naver.com/junyeong_han/223966315881
  https://blog.naver.com/tkarhkd5316/223936087283
  https://blog.naver.com/orchardkid/224430279063
  https://myblog2ni.tistory.com/110
  https://blog.naver.com/playtime2022/223716380622
  https://blog.naver.com/ruddy0511/224473629751
```

### PASS · web · search: ddg
```
query: SPITZ 美しい鰭 가사 번역
ddg: 10 links (1896 ms, HTTP 200)
  https://blog.naver.com/ytjykj/224430295214
  https://j-pop-playlist.tistory.com/325
  https://jpoptranslate123.tistory.com/entry/%E7%BE%8E%E3%81%97%E3%81%84%E9%B0%AD-Spitz-%EB%85%B8%EB%9E%98%EA%B0%80%EC%82%AC%EB%B2%88%EC%97%AD%EB%B0%9C%EC%9D%8C
  https://blog.naver.com/tkarhkd5316/223936087283
  https://jpoptranslate123.tistory.com/entry/%E6%B8%9A-Spitz-%EB%85%B8%EB%9E%98%EA%B0%80%EC%82%AC%EB%B2%88%EC%97%AD%EB%B0%9C%EC%9D%8C
  https://m.blog.naver.com/gush0715/223178647365
  https://hanbonnyang.com/lyrics/spitz/beautiful-fin/
  https://m.blog.naver.com/galenstudio/223126259506
```

### WARN · web · search: bing
```
query: SPITZ 美しい鰭 가사 번역
bing: 0 links (341 ms, HTTP 200, page "SPITZ 美しい鰭 가사 번역 - 검색" 64 KB)
```

### PASS · web · search: namu
```
query: 美しい鰭 SPITZ
search: Google no result
namu: 9 links (3513 ms)
  https://namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  https://namu.wiki/w/%E7%BE%8E%E3%81%97%E3%81%84%E9%B0%AD
  https://en.namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  https://en.namu.wiki/w/%E7%BE%8E%E3%81%97%E3%81%84%E9%B0%AD
  https://namu.wiki/w/%E3%81%B2%E3%81%BF%E3%81%A4%E3%82%B9%E3%82%BF%E3%82%B8%E3%82%AA
  https://namu.wiki/w/%EC%8A%A4%ED%95%8F%EC%B8%A0
  https://namu.wiki/w/%EC%B9%B4%EB%AF%B8%EC%8B%9C%EB%9D%BC%EC%9D%B4%EC%8B%9C%20%EB%AA%A8%EC%B9%B4
  https://en.namu.wiki/w/%EC%8A%A4%ED%95%8F%EC%B8%A0?from=Spitz
```

### INFO · web · pages the lyrics search reads (now playing)
```
■ google: 0 links (2782 ms, 0 links (page "SPITZ 美しい鰭 가사 번역 - Google 검색" · www.google.com/search · 73 links on it))
■ naver: 30 links (222 ms, HTTP 200)
  1. https://m.blog.naver.com/chjh0607/224221606795
  2. https://m.blog.naver.com/ruddy0511/224473629751
  3. https://m.blog.naver.com/suzy5182/224002255022
  4. https://m.blog.naver.com/ytjykj/224430295214
  5. https://m.blog.naver.com/onee24/223081756512
  6. https://m.blog.naver.com/ddudin2eo/223114209926
■ daum: 15 links (214 ms, HTTP 200)
  1. https://blog.naver.com/mazonmoon/223927609298
  2. https://blog.naver.com/chjh0607/224221606795
  3. https://blog.naver.com/junyeong_han/223966315881
  4. https://blog.naver.com/tkarhkd5316/223936087283
  5. https://blog.naver.com/orchardkid/224430279063
  6. https://myblog2ni.tistory.com/110
■ ddg: 10 links (1236 ms, HTTP 200)
  1. https://j-pop-playlist.tistory.com/325
  2. https://blog.naver.com/ytjykj/224430295214
  3. https://jpoptranslate123.tistory.com/entry/%E7%BE%8E%E3%81%97%E3%81%84%E9%B0%AD-Spitz-%EB%85%B8%EB%9E%98%EA%B0%80%EC%82%AC%EB%B2%88%EC%97%AD%EB%B0%9C%EC%9D%8C
  4. https://blog.naver.com/tkarhkd5316/223936087283
  5. https://jpoptranslate123.tistory.com/entry/%E6%B8%9A-Spitz-%EB%85%B8%EB%9E%98%EA%B0%80%EC%82%AC%EB%B2%88%EC%97%AD%EB%B0%9C%EC%9D%8C
  6. https://m.blog.naver.com/gush0715/223178647365
■ bing: 0 links (171 ms, HTTP 200, page "SPITZ 美しい鰭 가사 번역 - 검색" 63 KB)
■ search: Google no result
  namu: 9 links (3207 ms)
  1. https://namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  2. https://namu.wiki/w/%E7%BE%8E%E3%81%97%E3%81%84%E9%B0%AD
  3. https://en.namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  4. https://en.namu.wiki/w/%E7%BE%8E%E3%81%97%E3%81%84%E9%B0%AD
  5. https://namu.wiki/w/%E3%81%B2%E3%81%BF%E3%81%A4%E3%82%B9%E3%82%BF%E3%82%B8%E3%82%AA
  6. https://namu.wiki/w/%EC%8A%A4%ED%95%8F%EC%B8%A0
■ Namuwiki articles found: 美しい鰭
■ pages the lyrics search reads: 5
  https://m.blog.naver.com/chjh0607/224221606795 → 31 lines with a translation (말랑말랑권법)
  https://m.blog.naver.com/ruddy0511/224473629751 → 32 lines with a translation (음악 속의 선율)
  https://m.blog.naver.com/suzy5182/224002255022 → 3 lines with a translation (특별한 평범함)
  https://m.blog.naver.com/ytjykj/224430295214 → 35 lines with a translation (오쓰의 J-마카세)
  https://m.blog.naver.com/onee24/223081756512 → 28 lines with a translation (깊은 생각)
search: Google no result
web search: not named after the song, left out: ひみつスタジオ, 스핏츠, 카미시라이시 모카, 스핏츠
search: Google no result
```

### PASS · video · lyric video OCR: models
```
on the device, loaded in 290 ms
```

### PASS · video · lyric video OCR: read a test line
```
"너의 목소리가 들려" (wanted "너의 목소리가 들려", 100% alike, 185 ms)
```

### PASS · video · lyric video OCR: video decoders
```
c2.qti.avc.decoder, OMX.qcom.video.decoder.avc, c2.qti.avc.decoder.low_latency, OMX.qcom.video.decoder.avc.low_latency, c2.qti.vp9.decoder, OMX.qcom.video.decoder.vp9, c2.qti.vp9.decoder.low_latency, OMX.qcom.video.decoder.vp9.low_latency, c2.android.avc.decoder, OMX.google.h264.decoder, c2.android.vp9.decoder, OMX.google.vp9.decoder
```

### PASS · video · lyric video OCR: YouTube search
```
"SPITZ 美しい鰭 가사 번역": 19 videos, 12 lyric videos (1034 ms)
  헤엄쳐 보자, 이 세상에서🐟: SPITZ - 아름다운 지느러미(美しい鰭) [가사/발음/한글 자막/해석/명탐정 코난 흑철의 어영 OST] (210 s)
  [한글자막] スピッツ - 美しい鰭🪼 spitz - 아름다운 지느러미 (가사,발음,번역) (210 s)
  [입체음향] Spitz - 美しい鰭(아름다운 지느러미) 가사/발음/한글자막/명탐정 코난 흑철의 어영 OST (210 s)
```

### PASS · video · lyric video OCR: video stream
```
헤엄쳐 보자, 이 세상에서🐟: SPITZ - 아름다운 지느러미(美しい鰭) [가사/발음/한글 자막/해석/명탐정 코난 흑철의 어영 OST]
ANDROID_VR 1.65.10 → LOGIN_REQUIRED
ANDROID_VR 1.62.27 → LOGIN_REQUIRED
IOS 20.10.4 → 480p video/mp4 0 MB
```

### FAIL · video · lyric video OCR: video download
```
HTTP 403, 0 KB in 178 ms (0 Mbit/s)
```

### INFO · frames · frame timing (jank)
```
Siren frame report 0.9.81 SM-F956N refresh=120Hz over 166s
frames=8177 janky=606 (7.4%) listenerDropped=0 avgDeadline=21.9ms
total ms histogram: 0-8=1637 8-12=3808 12-17=1292 17-25=1076 25-33=185 33-50=99 50-100=57 100+=23
janky avg phases ms: delay=8.0 input=0.0 anim=0.9 layout=1.6 draw=1.6 sync=1.4 issue=8.4 swap=0.5 gpu=4.6 total=28.5
sections (all: total ms, calls, avg, max | janky: ms, frames):
  page: 522.8, 138, 3.8, 31.4 | 596.5, 78
  np: 1913.8, 3372, 0.6, 53.1 | 249.3, 172
  np.bg: 1183.1, 3372, 0.4, 52.7 | 146.6, 166
  lyrics: 224.5, 140, 1.6, 26.5 | 80.0, 24
  dock: 2288.5, 4270, 0.5, 4.0 | 77.5, 120
  np.bg.art: 672.5, 3346, 0.2, 8.3 | 75.6, 162
  np.controls: 182.0, 692, 0.3, 26.9 | 72.4, 43
  predraw: 575.2, 8196, 0.1, 3.1 | 70.4, 546
  np.measure: 167.2, 293, 0.6, 10.4 | 63.4, 31
  np.bg.moving: 311.6, 1837, 0.2, 52.6 | 47.7, 54
  header: 619.9, 4424, 0.1, 5.8 | 23.7, 122
  np.bg.stage: 105.9, 1509, 0.1, 3.0 | 9.7, 109
  header.pill: 122.7, 4369, 0.0, 0.8 | 9.0, 118
  header.title: 294.6, 4369, 0.1, 5.7 | 8.5, 117
  menu: 8.0, 90, 0.1, 0.7 | 0.7, 9
  api /me/player: 3.5, 2, 1.8, 3.0 | 0.5, 1
  header.blur: 13.2, 4424, 0.0, 0.6 | 0.4, 120
  @pages SettingsPage paused: 0.0, 219, 0.0, 0.0 | 0.0, 10
  @player paused: 0.0, 3762, 0.0, 0.0 | 0.0, 405
  @pages SelfTestPage paused: 0.0, 3077, 0.0, 0.0 | 0.0, 85
  np.glass: 2.9, 44, 0.1, 0.1 | 0.0, 0
  @pages AppsPage paused: 0.0, 206, 0.0, 0.0 | 0.0, 2
  api /me/player/queue: 0.4, 1, 0.4, 0.4 | 0.0, 0
  api /me/tracks: 9.0, 1, 9.0, 9.0 | 0.0, 0
  @pages AccountPage paused: 0.0, 372, 0.0, 0.0 | 0.0, 9
  @pages HomePage paused: 0.0, 560, 0.0, 0.0 | 0.0, 33
janky by scene (frames, ms over deadline):
  @pages HomePage paused+dock+header+header.blur+header.pill+header.title+page+predraw: 23, 1643.1
  @player paused+predraw: 212, 1213.8
  (no section): 51, 751.4
  @pages SelfTestPage paused+page+predraw: 16, 744.1
  @pages SelfTestPage paused+dock+header+header.blur+header.pill+header.title+predraw: 65, 516.8
  @player paused+np+np.bg+np.bg.art+np.bg.stage+predraw: 100, 370.2
  @pages HomePage paused+predraw: 1, 326.1
  @player paused+np.measure+page+predraw: 5, 278.0
  @player paused+np+np.bg+np.bg.art+np.bg.moving+predraw: 14, 164.0
  @player paused+np+np.bg+np.bg.art+np.bg.moving+np.controls+predraw: 10, 153.1
  np+np.bg+np.bg.art+np.controls: 1, 137.2
  @player paused+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+predraw: 5, 132.9
long main-thread messages (count, total ms, max ms):
  47, 1169.5, 48.2  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.SelfTestPage$$ExternalSyntheticLambda6
  1, 301.1, 301.1  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda55
  8, 161.6, 44.1  (android.view.ViewRootImpl$ViewRootHandler) android.view.View$PerformClick
  1, 161.1, 161.1  (android.os.Handler) com.oneuibook.prism.Spotify$$ExternalSyntheticLambda1
  10, 144.6, 26.7  (android.app.ActivityThread$H) null
  10, 119.9, 19.1  (android.os.Handler) com.oneuibook.prism.LyricsGoogle$$ExternalSyntheticLambda2
  5, 113.1, 31.7  (android.os.Handler) android.hardware.display.DisplayManagerGlobal$DisplayListenerDelegate$$ExternalSyntheticLambda0
  1, 86.5, 86.5  (android.os.Handler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda26
  1, 73.9, 73.9  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda56
  5, 69.1, 19.7  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda28
  1, 47.1, 47.1  (android.os.Handler) com.oneuibook.prism.SongInfoPanel$$ExternalSyntheticLambda29
  2, 38.8, 22.1  (android.os.Handler) com.oneuibook.prism.Pages$HomePage$$ExternalSyntheticLambda14
  1, 31.0, 31.0  (android.os.Handler) com.oneuibook.prism.SpotifyOpen$$ExternalSyntheticLambda7
  1, 19.0, 19.0  (android.os.Handler) android.bluetooth.BluetoothUtils$$ExternalSyntheticLambda1
  1, 14.3, 14.3  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.Pages$HomePage$$ExternalSyntheticLambda24
worst frames:
  900.2ms/83.4 delay=875.2 anim=3.8 layout=3.7 draw=4.3 sync=5.3 issue=1.8 gpu=6.0 [dock 0.4] [header 0.2] [header.pill 0.2] [header.title 0.0] [header.blur 0.0] [page 19.9] [predraw 0.1] [@pages HomePage paused 0.0] | msg 16.7 (android.os.Handler) com.oneuibook.prism.Pages$HomePage$$ExternalSynth
  351.1ms/25.0 delay=306.0 anim=1.0 layout=2.5 draw=18.6 issue=3.0 gpu=19.7 [predraw 0.1] [@pages HomePage paused 0.0] | msg 12.8 (android.view.ViewRootImpl$ViewRootHandler) null
  277.1ms/166.7 delay=153.2 anim=13.6 layout=56.7 draw=14.0 sync=6.7 issue=8.1 gpu=24.8 [page 44.3] [predraw 0.4] [@pages HomePage paused 0.0] [dock 0.5] [header 0.5] [header.pill 0.4] [header.title 0.0] [header.blur 0.0] | msg 73.9 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  270.0ms/41.7 delay=115.3 anim=19.0 layout=93.5 draw=33.6 issue=6.7 gpu=1.4 [page 36.6] [predraw 0.3] [@pages HomePage paused 0.0] [dock 0.5] [header 0.3] [header.pill 0.3] [header.title 0.0] [header.blur 0.0] | msg 73.9 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc | msg 161.1 (android.os.Handler) com.oneuibook.prism.Spotify$$ExternalSyntheticLam
  223.9ms/175.0 delay=8.6 anim=0.7 draw=0.8 sync=0.6 issue=57.0 gpu=6.4 [np 0.8] [np.controls 0.0] [np.bg 0.7] [np.bg.art 0.6] [np.bg.moving 0.0] [predraw 0.0] [@player paused 0.0] | msg 18.4 (android.app.ActivityThread$H) null
  201.3ms/33.3 delay=168.1 anim=10.7 layout=13.0 draw=6.3 issue=2.2 swap=0.6 gpu=0.6 [dock 0.5] [header 0.3] [header.pill 0.3] [header.title 0.0] [header.blur 0.0] [page 5.2] [predraw 0.2] [@pages HomePage paused 0.0] | msg 161.1 (android.os.Handler) com.oneuibook.prism.Spotify$$ExternalSyntheticLam | msg 301.1 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  170.5ms/33.3 delay=4.4 anim=0.8 draw=0.5 sync=0.6 issue=151.3 gpu=2.5 [np 0.7] [np.controls 0.0] [np.bg 0.6] [np.bg.art 0.5] | msg 18.4 (android.app.ActivityThread$H) null
  161.0ms/133.4 delay=89.3 anim=9.1 layout=9.9 draw=13.9 sync=26.8 issue=11.2 gpu=0.8 [page 23.5] [predraw 1.5] [@pages HomePage paused 0.0] [dock 0.4] [header 0.3] [header.pill 0.3] [header.title 0.0] [header.blur 0.0]
  146.0ms/133.4 delay=121.9 draw=1.3 issue=20.1 gpu=1.8 [dock 1.0] [header 0.8] [header.pill 0.8] [header.title 0.0] [header.blur 0.0] [page 11.9] [predraw 0.1] [@pages HomePage paused 0.0] | msg 19.0 (android.os.Handler) android.bluetooth.BluetoothUtils$$ExternalSynthet
  144.4ms/133.4 delay=111.3 anim=8.5 draw=0.7 sync=0.6 issue=17.7 gpu=2.7 [menu 0.0] [dock 0.5] [header 0.2] [header.pill 0.1] [header.title 0.0] [header.blur 0.0] [predraw 0.2] [@pages SettingsPage paused 0.0]
  141.6ms/50.0 delay=20.4 layout=0.5 draw=0.9 sync=0.6 issue=109.1 swap=0.6 [menu 0.0] [dock 0.9] [header 0.1] [header.pill 0.1] [header.title 0.0] [header.blur 0.0] [predraw 0.2] [@pages SettingsPage paused 0.0]
  141.6ms/125.0 delay=104.3 anim=0.9 draw=1.8 sync=0.8 issue=30.7 swap=1.5 gpu=2.8 | msg 17.9 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis
  138.9ms/24.3 delay=7.2 anim=0.5 draw=0.5 issue=127.8 gpu=2.5
  132.6ms/125.0 delay=8.4 draw=0.8 issue=12.2 swap=1.0 gpu=1.9 [menu 0.0] [dock 0.5] [header 0.2] [header.pill 0.1] [header.title 0.0] [header.blur 0.0] [predraw 0.2] [@pages SettingsPage paused 0.0]
  122.5ms/41.7 delay=44.8 anim=7.7 layout=38.8 draw=21.1 sync=3.1 issue=4.4 gpu=2.4 [page 30.0] [predraw 0.3] [@pages HomePage paused 0.0] [dock 0.5] [header 0.2] [header.pill 0.2] [header.title 0.0] [header.blur 0.0] | msg 16.7 (android.os.Handler) com.oneuibook.prism.Pages$HomePage$$ExternalSynth
```
