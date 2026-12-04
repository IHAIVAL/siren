# Siren self test 0.20.15 · SM-F956N
2026-12-04 11:41:39 GMT+09:00, 366 s

**16 fail · 5 warn · 56 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 0.20.15 · SM-F956N · Android 17 |  |
| INFO | player | pages | 391x960dp: pages with the music bar (see the picture) |  |
| PASS | player | bottom bar | ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right) · ok largest move in one frame 7dp over 178 frames |  |
| PASS | player | player · cover | ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirror meets the cover without a line (change 0.0 across, 10.2 around) · ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | player | player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| PASS | player | player · queue | nothing to check |  |
| INFO | player | frames while switching | before 3060 / 64039 (4.8%), after 3081 / 64881 (4.7%) (janky / frames since the last report) |  |
| PASS | transitions | 1. landscape | 960x391dp, kept, first frame 20 ms |  |
| INFO | transitions | 1. landscape: pages | 960x391dp: pages with the music bar (see the picture) |  |
| WARN | transitions | 1. landscape: bottom bar | WARN off centre by 241dp to the left: bar 10–468dp in its area 0–960dp (10dp left, 492dp right) · ok largest move in one frame 14dp over 172 frames |  |
| PASS | transitions | 1. landscape: player · cover | ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 1. landscape: player · lyrics | FAIL plateau 336dp but cover 391dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| PASS | transitions | 2. portrait | 391x960dp, kept, first frame 20 ms |  |
| INFO | transitions | 2. portrait: pages | 391x960dp: pages with the music bar (see the picture) |  |
| PASS | transitions | 2. portrait: bottom bar | ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right) · ok largest move in one frame 14dp over 173 frames |  |
| PASS | transitions | 2. portrait: player · cover | ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirror meets the cover without a line (change 0.0 across, 10.2 around) · ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 2. portrait: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) · WARN cover only 33% of its column (64 of 196dp) |  |
| PASS | transitions | 3. unfolded | 750x873dp, kept, first frame 31 ms |  |
| INFO | transitions | 3. unfolded: pages | 750x873dp: pages with the music bar (see the picture) |  |
| WARN | transitions | 3. unfolded: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 167 frames |  |
| PASS | transitions | 3. unfolded: split · cover | ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 3. unfolded: split · lyrics | FAIL plateau 357dp but cover 64dp wide · ok mirror on (1.00) |  |
| PASS | transitions | 3. unfolded: full · cover | ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 3. unfolded: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| PASS | transitions | 4. landscape | 873x750dp, kept, first frame 108 ms |  |
| INFO | transitions | 4. landscape: pages | 873x750dp: pages with the music bar (see the picture) |  |
| PASS | transitions | 4. landscape: bottom bar | ok tab bar stayed in place as the split opened · ok centred: bar 28–408dp in its area 0–434dp (28dp left, 26dp right) · ok largest move in one frame 0dp over 146 frames |  |
| FAIL | transitions | 4. landscape: split · cover | FAIL plateau 418dp but cover 416dp wide · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 4. landscape: split · lyrics | FAIL plateau 418dp but cover 64dp wide · ok mirror on (1.00) |  |
| PASS | transitions | 4. landscape: full · cover | ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 4. landscape: full · lyrics | FAIL plateau 398dp but cover 436dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| PASS | transitions | 5. portrait | 750x873dp, kept, first frame 45 ms |  |
| INFO | transitions | 5. portrait: pages | 750x873dp: pages with the music bar (see the picture) |  |
| WARN | transitions | 5. portrait: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 146 frames |  |
| PASS | transitions | 5. portrait: split · cover | ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 5. portrait: split · lyrics | FAIL plateau 357dp but cover 64dp wide · ok mirror on (1.00) · WARN cover only 34% of its column (64 of 186dp) |  |
| PASS | transitions | 5. portrait: full · cover | ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 5. portrait: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| PASS | transitions | 6. folded | 391x960dp, kept, first frame 60 ms |  |
| INFO | transitions | 6. folded: pages | 391x960dp: pages with the music bar (see the picture) |  |
| PASS | transitions | 6. folded: bottom bar | ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right) · ok largest move in one frame 13dp over 171 frames |  |
| PASS | transitions | 6. folded: player · cover | ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirror meets the cover without a line (change 0.0 across, 10.2 around) · ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 6. folded: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| PASS | transitions | 7. split screen | 391x477dp split, kept, first frame 55 ms |  |
| INFO | transitions | 7. split screen: pages | 391x477dp split screen: pages with the music bar (see the picture) |  |
| PASS | transitions | 7. split screen: bottom bar | ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right) · ok largest move in one frame 7dp over 159 frames |  |
| PASS | transitions | 7. split screen: player · cover | ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 7. split screen: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| PASS | transitions | 8. whole screen | 391x960dp, kept, first frame 52 ms |  |
| INFO | transitions | 8. whole screen: pages | 391x960dp: pages with the music bar (see the picture) |  |
| PASS | transitions | 8. whole screen: bottom bar | ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right) · ok largest move in one frame 13dp over 165 frames |  |
| PASS | transitions | 8. whole screen: player · cover | ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirror meets the cover without a line (change 0.0 across, 10.2 around) · ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around) · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 8. whole screen: player · lyrics | FAIL plateau 375dp but cover 64dp wide · ok mirror on (1.00) |  |
| INFO | transitions | window changes since the app started | 15 changes since the app started, never re-created |  |
| PASS | sound | output and quality badge | the song's quality, badge "AAC 256kbps 44.1kHz" (web); output ‹Bluetooth device› | 317 |
| FAIL | playback | plays since the app started | 10 of 19 plays went wrong: shows playing, but the position moved only 391 ms in 4 s (Spotify in-app player) |  |
| PASS | playback | playing now | position moving, sound on |  |
| FAIL | battery | CPU while in the background | last time away 2 min: CPU 56.6 s (34.87% of one core), most: ThreadPoolSingl 9570 ms |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| PASS | spotify | Web API answer (/me) | answered (profile) | 273 |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 334 |
| FAIL | spotify | web player library (signed in) | liked failed, playlists failed, albums failed, artists failed, public playlist 50 | 128739 |
| INFO | spotify | cache since the app started | 66% from the cache, 318 saved answers (5 MB) |  |
| PASS | apple | web player, sign-in kept | page up and signed in |  |
| INFO | lyrics | now playing: what was found | Namuwiki · Web · NetEase: 46 lines synced, 46 translated |  |
| PASS | lyrics | provider: NetEase Cloud Music | 4 of 4 songs | 1248 |
| PASS | lyrics | provider: LRCLIB | 4 of 4 songs | 1457 |
| PASS | lyrics | provider: QQ Music | 4 of 4 songs | 1734 |
| PASS | lyrics | provider: Kugou Lyrics | 1 of 4 songs | 1820 |
| PASS | lyrics | provider: 웹 검색 | 3 of 4 songs | 15396 |
| PASS | lyrics | provider: 벅스 | 4 of 4 songs | 3175 |
| WARN | lyrics | provider: YouTube | 0 of 4 songs | 3397 |
| PASS | lyrics | provider: Genius | 3 of 4 songs | 9823 |
| PASS | lyrics | Namuwiki: Kenshi Yonezu - KICK BACK | "KICK BACK": 28 translated lines, 0 plain | 1081 |
| PASS | lyrics | Namuwiki: IU - 밤편지 | "밤편지": 0 translated lines, 29 plain | 641 |
| PASS | lyrics | Namuwiki: YOASOBI - アイドル | "アイドル": 82 translated lines, 0 plain | 899 |
| WARN | web | search: google | answered, no links | 4870 |
| PASS | web | search: naver | 30 links, first blog.naver.com/cnyn_ | 599 |
| PASS | web | search: daum | 15 links, first k940618.tistory.com | 501 |
| PASS | web | search: ddg | 10 links, first j-pop-playlist.tistory.com | 1185 |
| PASS | web | search: bing | 5 links, first zhihu.com | 276 |
| PASS | web | search: namu | 21 links, first namu.wiki | 5491 |
| PASS | web | pages the lyrics search reads (now playing) | 5 of 5 pages had lyrics with a translation | 24247 |
| PASS | video | lyric video OCR: models | on the device, loaded in 264 ms |  |
| PASS | video | lyric video OCR: read a test line | "너의 목소리가 들려" (wanted "너의 목소리가 들려", 100% alike, 273 ms) |  |
| PASS | video | lyric video OCR: video decoders | c2.qti.avc.decoder, OMX.qcom.video.decoder.avc, c2.qti.avc.decoder.low_latency, OMX.qcom.video.decoder.avc.low_latency, c2.qti.vp9.decoder, OMX.qcom.video.decoder.vp9, c2.qti.vp9.decoder.low_latency, OMX.qcom.video.decoder.vp9.low_latency, c2.android.avc.decoder, OMX.google.h264.decoder, c2.android.vp9.decoder, OMX.google.vp9.decoder |  |
| PASS | video | lyric video OCR: YouTube search | "Kenshi Yonezu KICK BACK 가사 번역": 19 videos, 9 lyric videos (1015 ms) |  |
| PASS | video | lyric video OCR: video stream | 🔥해외에서 난리난 화제의 그 애니 OST : Kenshi Yonezu - KICK BACK [가사/해석/번역/lyrics] |  |
| PASS | video | lyric video OCR: watch on YouTube's page | 24 frames 640×360, 0 with Korean lines (8 s) |  |
| PASS | video | lyric video OCR: video download | HTTP 200, 3000 KB in 443 ms (54 Mbit/s) |  |
| PASS | video | lyric video OCR: decode the first frames | 24 frames from the first 3 MB, 0 Korean lines read in 6 of them (2062 ms) |  |
| INFO | frames | frame timing (jank) | janky frames 3778 / 103719 (3.6%) |  |

## Details

### INFO · device · phone and app
```
app: 0.20.15 (code 775, debug)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
screen class: tablet=false splitPlayer=false twoPane=false
battery saver: false
network: mobile, metered
permissions: POST_NOTIFICATIONS=yes, BLUETOOTH_CONNECT=yes, READ_MEDIA_AUDIO=yes
playing: Kenshi Yonezu - KICK BACK (Spotify, 193 s, playing)
```

### INFO · player · pages
```
shot: player_pages.jpg
```

### PASS · player · bottom bar
```
ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right)
ok largest move in one frame 7dp over 178 frames
info music bar 10–381dp → 10–381dp
before: {"pill":[25,2156,943,2331],"circle":[],"mini":[25,1960,943,2136],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,2230,943,2405],"circle":[],"mini":[25,2034,943,2210],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · player · player · cover
```
ok plateau 375dp, floating 8dp inside the 391dp cover
ok mirror on (1.00)
ok top mirror meets the cover without a line (change 0.0 across, 10.2 around)
ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around)
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 391dp column
shot: player_0_cover.jpg
layout: {"art":[0,156,968,1124],"column":[0,0,968,2376],"plateau":[20,1533,948,2093],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0,"around":10.2,"mirror":true,"line":false,"gapRows":0},"bottom":{"across":1.2,"around":3.3,"mirror":true,"line":false,"gapRows":0}}}
```

### FAIL · player · player · lyrics
```
FAIL plateau 375dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: player_1_lyrics.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,2376],"plateau":[20,2000,948,2356],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · player · player · queue
```
info plateau not shown
info mirror strength 1.00 (not checked here)
info badge "AAC 256kbps 44.1kHz" hidden
shot: player_2_queue.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,2376],"plateau":[20,2000,948,2356],"plateauShown":false,"strip":[254,1947,1600,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":false,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":2,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 1. landscape
```
window now 960x391dp
frames before 3081 / 64989 (4.7%), after 3085 / 65591 (4.7%)
11:18:43.167 window 391x960 -> 750x873dp same activity #2
11:18:43.467   first frame at the new size after 301 ms
11:19:28.238 window 750x873 -> 391x960dp same activity #2
11:19:28.613   first frame at the new size after 376 ms
11:41:49.472 window 391x960 -> 960x391dp same activity #2
11:41:49.491   first frame at the new size after 20 ms
```

### INFO · transitions · 1. landscape: pages
```
shot: t_1_landscape_pages.jpg
```

### WARN · transitions · 1. landscape: bottom bar
```
WARN off centre by 241dp to the left: bar 10–468dp in its area 0–960dp (10dp left, 492dp right)
ok largest move in one frame 14dp over 172 frames
info music bar 492–950dp → 492–950dp
before: {"pill":[25,748,1158,923],"circle":[],"mini":[1218,748,2351,923],"area":[0,2376],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,822,1158,997],"circle":[],"mini":[1218,822,2351,997],"area":[0,2376],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 1. landscape: player · cover
```
info half-screen preview: plateau 420dp in the right column, cover 391dp (rule's exception)
info mirror strength 1.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 480dp column
shot: t_1_landscape_0_cover.jpg
layout: {"art":[0,0,968,968],"column":[0,0,2376,968],"plateau":[1176,309,2215,764],"plateauShown":true,"strip":[1176,784,2215,917],"stripShown":true,"previewStrip":[1176,785,2216,919],"half":950.4000244140625,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"skipped":"edge at the window's border"},"bottom":{"skipped":"edge at the window's border"}}}
```

### FAIL · transitions · 1. landscape: player · lyrics
```
FAIL plateau 336dp but cover 391dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" hidden
ok strip stays where the preview put it
info cover 391 of 480dp column
shot: t_1_landscape_1_lyrics.jpg
layout: {"art":[0,0,968,968],"column":[0,0,2376,968],"plateau":[59,784,890,917],"plateauShown":true,"strip":[1176,784,2215,917],"stripShown":true,"previewStrip":[1176,785,2216,919],"half":950.4000244140625,"badgeShown":false,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 2. portrait
```
window now 391x960dp
frames before 3101 / 66298 (4.7%), after 3103 / 66912 (4.6%)
11:19:28.238 window 750x873 -> 391x960dp same activity #2
11:19:28.613   first frame at the new size after 376 ms
11:41:49.472 window 391x960 -> 960x391dp same activity #2
11:41:49.491   first frame at the new size after 20 ms
11:42:01.947 window 960x391 -> 391x960dp same activity #2
11:42:01.967   first frame at the new size after 20 ms
```

### INFO · transitions · 2. portrait: pages
```
shot: t_2_portrait_pages.jpg
```

### PASS · transitions · 2. portrait: bottom bar
```
ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right)
ok largest move in one frame 14dp over 173 frames
info music bar 10–381dp → 10–381dp
before: {"pill":[25,2156,943,2331],"circle":[],"mini":[25,1960,943,2136],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,2230,943,2405],"circle":[],"mini":[25,2034,943,2210],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 2. portrait: player · cover
```
ok plateau 375dp, floating 8dp inside the 391dp cover
ok mirror on (1.00)
ok top mirror meets the cover without a line (change 0.0 across, 10.2 around)
ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around)
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 196dp column
shot: t_2_portrait_0_cover.jpg
layout: {"art":[0,156,968,1124],"column":[0,0,968,2376],"plateau":[20,1533,948,2093],"plateauShown":true,"strip":[1176,784,2215,917],"stripShown":false,"previewStrip":[1176,785,2216,919],"half":950.4000244140625,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0,"around":10.2,"mirror":true,"line":false,"gapRows":0},"bottom":{"across":1.2,"around":3.3,"mirror":true,"line":false,"gapRows":0}}}
```

### FAIL · transitions · 2. portrait: player · lyrics
```
FAIL plateau 375dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
WARN cover only 33% of its column (64 of 196dp)
shot: t_2_portrait_1_lyrics.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,2376],"plateau":[20,2000,948,2356],"plateauShown":true,"strip":[1176,784,2215,917],"stripShown":false,"previewStrip":[1176,785,2216,919],"half":950.4000244140625,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 3. unfolded
```
window now 750x873dp
frames before 3128 / 67615 (4.6%), after 3146 / 68181 (4.6%)
11:41:49.472 window 391x960 -> 960x391dp same activity #2
11:41:49.491   first frame at the new size after 20 ms
11:42:01.947 window 960x391 -> 391x960dp same activity #2
11:42:01.967   first frame at the new size after 20 ms
11:42:14.779 window 391x960 -> 750x873dp same activity #2
11:42:14.810   first frame at the new size after 31 ms
```

### INFO · transitions · 3. unfolded: pages
```
shot: t_3_unfolded_pages.jpg
```

### WARN · transitions · 3. unfolded: bottom bar
```
ok tab bar stayed in place as the split opened
WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right)
ok largest move in one frame 0dp over 167 frames
info music bar 387–740dp → 387–740dp
before: {"pill":[25,1940,898,2115],"circle":[],"mini":[958,1940,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,1940,898,2115],"circle":[],"mini":[958,1940,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 3. unfolded: split · cover
```
ok plateau 357dp, floating 8dp inside the 373dp cover
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 373 of 373dp column
shot: t_3_unfolded_split_0_cover.jpg
layout: {"art":[1866,138,2789,1061],"column":[933,0,1856,2160],"plateau":[953,1427,1836,1897],"plateauShown":true,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### FAIL · transitions · 3. unfolded: split · lyrics
```
FAIL plateau 357dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_3_unfolded_split_1_lyrics.jpg
layout: {"art":[1935,124,2094,282],"column":[933,0,1856,2160],"plateau":[953,1850,1836,2140],"plateauShown":true,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 3. unfolded: full · cover
```
ok plateau 544dp, floating 8dp inside the 560dp cover
info mirror strength 0.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 560 of 750dp column
shot: t_3_unfolded_full_0_cover.jpg
layout: {"art":[235,94,1621,1480],"column":[0,0,1856,2160],"plateau":[254,1434,1600,1911],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":0,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":31.4,"around":6.6,"mirror":false,"line":false,"gapRows":0},"bottom":{"skipped":"covered by the plateau"}}}
```

### FAIL · transitions · 3. unfolded: full · lyrics
```
ok plateau 359dp, floating 8dp inside the 375dp cover
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height)
info cover 375 of 750dp column
shot: t_3_unfolded_full_1_lyrics.jpg
layout: {"art":[0,163,928,1091],"column":[0,0,1856,2160],"plateau":[19,1402,907,1926],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 4. landscape
```
window now 873x750dp
frames before 3181 / 69550 (4.6%), after 3199 / 71072 (4.5%)
11:42:01.947 window 960x391 -> 391x960dp same activity #2
11:42:01.967   first frame at the new size after 20 ms
11:42:14.779 window 391x960 -> 750x873dp same activity #2
11:42:14.810   first frame at the new size after 31 ms
11:42:40.782 window 750x873 -> 873x750dp same activity #2
11:42:40.890   first frame at the new size after 108 ms
```

### INFO · transitions · 4. landscape: pages
```
shot: t_4_landscape_pages.jpg
```

### PASS · transitions · 4. landscape: bottom bar
```
ok tab bar stayed in place as the split opened
ok centred: bar 28–408dp in its area 0–434dp (28dp left, 26dp right)
ok largest move in one frame 0dp over 146 frames
info music bar 453–857dp → hidden
before: {"pill":[70,1648,1010,1811],"circle":[822,1648,1010,1811],"mini":[1120,1648,2120,1811],"area":[0,2160],"tablet":true,"search":0,"density":2.4750001430511475}
after: {"pill":[70,1648,1010,1811],"circle":[822,1648,1010,1811],"mini":[],"area":[0,1075],"tablet":true,"search":0,"density":2.4750001430511475}
```

### FAIL · transitions · 4. landscape: split · cover
```
FAIL plateau 418dp but cover 416dp wide
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 416 of 434dp column
shot: t_4_landscape_split_0_cover.jpg
layout: {"art":[2193,74,3222,1104],"column":[1085,0,2160,1856],"plateau":[1105,1123,2140,1593],"plateauShown":true,"strip":[1104,1947,1992,2110],"stripShown":false,"previewStrip":[1340,1947,2686,2111],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### FAIL · transitions · 4. landscape: split · lyrics
```
FAIL plateau 418dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_4_landscape_split_1_lyrics.jpg
layout: {"art":[2239,104,2398,262],"column":[1085,0,2160,1856],"plateau":[1105,1546,2140,1836],"plateauShown":true,"strip":[1104,1947,1992,2110],"stripShown":false,"previewStrip":[1340,1947,2686,2111],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 4. landscape: full · cover
```
info half-screen preview: plateau 398dp in the right column, cover 436dp (rule's exception)
info mirror strength 1.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 436 of 436dp column
shot: t_4_landscape_full_0_cover.jpg
layout: {"art":[0,400,1080,1480],"column":[0,0,2160,1856],"plateau":[1133,710,2119,1279],"plateauShown":true,"strip":[1134,1299,2120,1437],"stripShown":true,"previewStrip":[1134,1299,2120,1438],"half":1080,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":7.1,"around":11.1,"mirror":true,"line":false,"gapRows":0},"bottom":{"across":1.2,"around":3.2,"mirror":true,"line":false,"gapRows":0}}}
```

### FAIL · transitions · 4. landscape: full · lyrics
```
FAIL plateau 398dp but cover 436dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
ok strip stays where the preview put it
info cover 436 of 436dp column
shot: t_4_landscape_full_1_lyrics.jpg
layout: {"art":[0,74,1080,1154],"column":[0,0,2160,1856],"plateau":[73,1237,1059,1806],"plateauShown":true,"strip":[1134,1667,2120,1805],"stripShown":true,"previewStrip":[1134,1668,2120,1807],"half":1080,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 5. portrait
```
window now 750x873dp
frames before 3248 / 72373 (4.5%), after 3259 / 72981 (4.5%)
11:42:14.779 window 391x960 -> 750x873dp same activity #2
11:42:14.810   first frame at the new size after 31 ms
11:42:40.782 window 750x873 -> 873x750dp same activity #2
11:42:40.890   first frame at the new size after 108 ms
11:42:58.856 window 873x750 -> 750x873dp same activity #2
11:42:58.901   first frame at the new size after 45 ms
```

### INFO · transitions · 5. portrait: pages
```
shot: t_5_portrait_pages.jpg
```

### WARN · transitions · 5. portrait: bottom bar
```
ok tab bar stayed in place as the split opened
WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right)
ok largest move in one frame 0dp over 146 frames
info music bar 387–740dp → 387–740dp
before: {"pill":[25,1940,898,2115],"circle":[],"mini":[958,1940,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,1940,898,2115],"circle":[],"mini":[958,1940,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 5. portrait: split · cover
```
ok plateau 357dp, floating 8dp inside the 373dp cover
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 373 of 186dp column
shot: t_5_portrait_split_0_cover.jpg
layout: {"art":[1866,138,2789,1061],"column":[933,0,1856,2160],"plateau":[953,1427,1836,1897],"plateauShown":true,"strip":[2067,1667,3053,1805],"stripShown":false,"previewStrip":[2067,1668,3053,1807],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### FAIL · transitions · 5. portrait: split · lyrics
```
FAIL plateau 357dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
WARN cover only 34% of its column (64 of 186dp)
shot: t_5_portrait_split_1_lyrics.jpg
layout: {"art":[1935,124,2094,282],"column":[933,0,1856,2160],"plateau":[953,1850,1836,2140],"plateauShown":true,"strip":[2067,1667,3053,1805],"stripShown":false,"previewStrip":[2067,1668,3053,1807],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 5. portrait: full · cover
```
ok plateau 544dp, floating 8dp inside the 560dp cover
info mirror strength 0.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 560 of 750dp column
shot: t_5_portrait_full_0_cover.jpg
layout: {"art":[235,94,1621,1480],"column":[0,0,1856,2160],"plateau":[254,1434,1600,1911],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":0,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":31.4,"around":6.6,"mirror":false,"line":false,"gapRows":0},"bottom":{"skipped":"covered by the plateau"}}}
```

### FAIL · transitions · 5. portrait: full · lyrics
```
ok plateau 359dp, floating 8dp inside the 375dp cover
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height)
info cover 375 of 750dp column
shot: t_5_portrait_full_1_lyrics.jpg
layout: {"art":[0,163,928,1091],"column":[0,0,1856,2160],"plateau":[19,1402,907,1926],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 6. folded
```
window now 391x960dp
frames before 3306 / 74284 (4.5%), after 3319 / 74991 (4.4%)
11:42:40.782 window 750x873 -> 873x750dp same activity #2
11:42:40.890   first frame at the new size after 108 ms
11:42:58.856 window 873x750 -> 750x873dp same activity #2
11:42:58.901   first frame at the new size after 45 ms
11:43:18.369 window 750x873 -> 391x960dp same activity #2
11:43:18.429   first frame at the new size after 60 ms
```

### INFO · transitions · 6. folded: pages
```
shot: t_6_folded_pages.jpg
```

### PASS · transitions · 6. folded: bottom bar
```
ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right)
ok largest move in one frame 13dp over 171 frames
info music bar 10–381dp → 10–381dp
before: {"pill":[25,2156,943,2331],"circle":[],"mini":[25,1960,943,2136],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,2230,943,2405],"circle":[],"mini":[25,2034,943,2210],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 6. folded: player · cover
```
ok plateau 375dp, floating 8dp inside the 391dp cover
ok mirror on (1.00)
ok top mirror meets the cover without a line (change 0.0 across, 10.2 around)
ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around)
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 391dp column
shot: t_6_folded_0_cover.jpg
layout: {"art":[0,156,968,1124],"column":[0,0,968,2376],"plateau":[20,1533,948,2093],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0,"around":10.2,"mirror":true,"line":false,"gapRows":0},"bottom":{"across":1.2,"around":3.3,"mirror":true,"line":false,"gapRows":0}}}
```

### FAIL · transitions · 6. folded: player · lyrics
```
FAIL plateau 375dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_6_folded_1_lyrics.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,2376],"plateau":[20,2000,948,2356],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 7. split screen
```
window now 391x477dp split
frames before 3345 / 75682 (4.4%), after 3354 / 76642 (4.4%)
11:42:58.856 window 873x750 -> 750x873dp same activity #2
11:42:58.901   first frame at the new size after 45 ms
11:43:18.369 window 750x873 -> 391x960dp same activity #2
11:43:18.429   first frame at the new size after 60 ms
11:43:33.811 window 391x960 -> 391x477dp (split screen) same activity #2
11:43:33.866   first frame at the new size after 55 ms
```

### INFO · transitions · 7. split screen: pages
```
shot: t_7_split_screen_pages.jpg
```

### PASS · transitions · 7. split screen: bottom bar
```
ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right)
ok largest move in one frame 7dp over 159 frames
info music bar 10–381dp → 10–381dp
before: {"pill":[25,961,943,1136],"circle":[],"mini":[25,765,943,941],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,1035,943,1210],"circle":[],"mini":[25,839,943,1015],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 7. split screen: player · cover
```
ok plateau 375dp, floating 8dp inside the 391dp cover
ok mirror on (1.00)
info top seam: edge at the window's border
info bottom seam: covered by the plateau
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 391dp column
shot: t_7_split_screen_0_cover.jpg
layout: {"art":[0,0,968,968],"column":[0,0,968,1181],"plateau":[20,447,948,992],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"skipped":"edge at the window's border"},"bottom":{"skipped":"covered by the plateau"}}}
```

### FAIL · transitions · 7. split screen: player · lyrics
```
FAIL plateau 375dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_7_split_screen_1_lyrics.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,1181],"plateau":[20,820,948,1161],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 8. whole screen
```
window now 391x960dp
frames before 3362 / 77108 (4.4%), after 3372 / 78233 (4.3%)
11:43:33.811 window 391x960 -> 391x477dp (split screen) same activity #2
11:43:33.866   first frame at the new size after 55 ms
11:43:46.342 window 391x477 -> 391x665dp (split screen) same activity #2
11:43:46.376   first frame at the new size after 33 ms
11:43:51.511 window 391x665 -> 391x960dp same activity #2
11:43:51.563   first frame at the new size after 52 ms
```

### INFO · transitions · 8. whole screen: pages
```
shot: t_8_whole_screen_pages.jpg
```

### PASS · transitions · 8. whole screen: bottom bar
```
ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right)
ok largest move in one frame 13dp over 165 frames
info music bar 10–381dp → 10–381dp
before: {"pill":[25,2156,943,2331],"circle":[],"mini":[25,1960,943,2136],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,2230,943,2405],"circle":[],"mini":[25,2034,943,2210],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 8. whole screen: player · cover
```
ok plateau 375dp, floating 8dp inside the 391dp cover
ok mirror on (1.00)
ok top mirror meets the cover without a line (change 0.0 across, 10.2 around)
ok bottom mirror meets the cover without a line (change 1.2 across, 3.3 around)
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 391dp column
shot: t_8_whole_screen_0_cover.jpg
layout: {"art":[0,156,968,1124],"column":[0,0,968,2376],"plateau":[20,1533,948,2093],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0,"around":10.2,"mirror":true,"line":false,"gapRows":0},"bottom":{"across":1.2,"around":3.3,"mirror":true,"line":false,"gapRows":0}}}
```

### FAIL · transitions · 8. whole screen: player · lyrics
```
FAIL plateau 375dp but cover 64dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_8_whole_screen_1_lyrics.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,2376],"plateau":[20,2000,948,2356],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### INFO · transitions · window changes since the app started
```
10:48:28.053 activity created #1 window 323x792dp
10:51:35.897 activity created #2 replacing the previous one window 391x960dp
10:54:46.786 window 391x960 -> 960x391dp same activity #2
10:54:47.058   first frame at the new size after 273 ms
10:54:47.567 window 960x391 -> 391x960dp same activity #2
10:54:47.723   first frame at the new size after 157 ms
10:55:18.768 window 391x960 -> 750x873dp same activity #2
10:55:19.008   first frame at the new size after 239 ms
11:17:36.615 window 750x873 -> 391x960dp same activity #2
11:17:37.081   first frame at the new size after 467 ms
11:18:43.167 window 391x960 -> 750x873dp same activity #2
11:18:43.467   first frame at the new size after 301 ms
11:19:28.238 window 750x873 -> 391x960dp same activity #2
11:19:28.613   first frame at the new size after 376 ms
11:41:49.472 window 391x960 -> 960x391dp same activity #2
11:41:49.491   first frame at the new size after 20 ms
11:42:01.947 window 960x391 -> 391x960dp same activity #2
11:42:01.967   first frame at the new size after 20 ms
11:42:14.779 window 391x960 -> 750x873dp same activity #2
11:42:14.810   first frame at the new size after 31 ms
11:42:40.782 window 750x873 -> 873x750dp same activity #2
11:42:40.890   first frame at the new size after 108 ms
11:42:58.856 window 873x750 -> 750x873dp same activity #2
11:42:58.901   first frame at the new size after 45 ms
11:43:18.369 window 750x873 -> 391x960dp same activity #2
11:43:18.429   first frame at the new size after 60 ms
11:43:33.811 window 391x960 -> 391x477dp (split screen) same activity #2
11:43:33.866   first frame at the new size after 55 ms
11:43:46.342 window 391x477 -> 391x665dp (split screen) same activity #2
11:43:46.376   first frame at the new size after 33 ms
11:43:51.511 window 391x665 -> 391x960dp same activity #2
11:43:51.563   first frame at the new size after 52 ms
```

### PASS · sound · output and quality badge
```
output: ‹Bluetooth device› bt=true usb=false wired=false
codec: "SSC" bits=0 kHz=0.0 tier=0
badge: AAC 256kbps 44.1kHz | AAC 256kbps | AAC
device type 1 "SM-F956N" rates=48000 encodings=2
device type 2 "SM-F956N" rates=48000 encodings=2,4
device type 7 "‹Bluetooth device›" rates=48000 encodings=2
device type 8 "‹Bluetooth device›" rates=48000,96000,44100,88200 encodings=2
device type 18 "SM-F956N" rates=8000,16000 encodings=2
device type 26 "‹Bluetooth device›" rates=8000,16000,32000,48000 encodings=2
a2dp proxy: connected
active device: ‹Bluetooth device›
getCodecStatus: InvocationTargetException
semGetCodecStatus: NoSuchMethodException
vendor parameters: (none)
```

### FAIL · playback · plays since the app started
```
10:48:33 ▶ pressed · Spotify in-app player · back to ▶ within 6 s
10:48:34 ▶ pressed · Spotify in-app player · back to ▶ within 2 s
10:48:35 ▶ pressed · Spotify in-app player · back to ▶ within 6 s
10:48:37 ▶ pressed · Spotify in-app player · back to ▶ within 2 s
10:48:38 ▶ pressed · Spotify in-app player · back to ▶ within 2 s
10:48:39 ▶ pressed · Spotify in-app player · back to ▶ within 2 s
10:48:40 ▶ pressed · Spotify in-app player · back to ▶ within 2 s
10:48:42 ▶ pressed · Spotify in-app player · back to ▶ within 2 s
10:48:43 ▶ pressed · Spotify in-app player · kept playing, sound on
10:48:46 ▶ pressed · Spotify in-app player · kept playing, sound on
10:49:33 song started · Spotify in-app player · kept playing, sound on
10:51:38 ▶ pressed · Spotify in-app player · kept playing, sound on
10:57:06 ▶ pressed · Spotify in-app player · kept playing, sound on
11:19:11 song started · Spotify in-app player · back to ▶ within 8 s
11:19:29 ▶ pressed · Spotify in-app player · kept playing, sound on
11:31:18 ▶ pressed · Spotify in-app player · shows playing, but the position moved only 391 ms in 4 s
11:36:55 song started · Spotify in-app player · kept playing, sound on
11:36:56 song started · Spotify in-app player · kept playing, sound on
11:37:19 song started · Spotify in-app player · kept playing, sound on
```

### FAIL · battery · CPU while in the background
```
all background stretches since the app started: 41 min, CPU 508.0 s (20.35% of one core)
battery 19%, charging false, playing true, video lyrics need charging true
last stretch: 2 min, CPU 56589 ms
threads that used most:
  ThreadPoolSingl 9570 ms
  siren-coverfill 7780 ms
  b.ihaival.siren 5680 ms
  ThreadPoolServi 2440 ms
  MediaCodec_loop 2280 ms
  HwBinder:10460_ 2210 ms
  siren-blur 2060 ms
  AudioTrack 1900 ms
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, plan: premium, streaming scope: true
waiting: no
web player fallback: on, usable true
API today: 266 sent, browsing 202 / budget 1500, held back by the budget this run 0
Spotify app session: notification access true, Spotify session false, state -, names a song false
```

### FAIL · spotify · web player library (signed in)
```
liked: fetchLibraryTracks: no answer
playlists: libraryV3: no answer
albums: libraryV3: no answer
artists: libraryV3: no answer
```

### INFO · spotify · cache since the app started
```
fresh from cache 194, old answers standing in 27, sent 113, 429 answers 0, web player answers 6 (failed 0)
```

### PASS · apple · web player, sign-in kept
```
MusicKit ready: true, problem: null
signed in now: true, signed in before: true, restoring: false
cookies (names only): geo, dslang, site, itre, itspod, vrep, media-user-token, mut-refresh, itua, pltvcid, pldfltcid
media-user-token cookie: true
Widevine: security level L1
```

### INFO · lyrics · now playing: what was found
```
Kenshi Yonezu - KICK BACK
source: Namuwiki · Web · NetEase, 46 lines, synced true, translated lines 46, page https://m.blog.naver.com/cnyn_/224503306506
[namuwiki] asked again: Namuwiki's translation replaced the saved one
KICK BACK(Kenshi Yonezu): HTTP 404
KICK BACK: article found, 28 translated lines, 0 plain lines
  section 84 lines: 28 foreign, 56 Korean, translated layout
[web] asked: used (27 translated lines, m.blog.naver.com)
search: Google no result
m.blog.naver.com: 27 lines with a translation
[video ocr] not asked: waits for Wi-Fi (a video is downloaded)
```

### PASS · lyrics · provider: NetEase Cloud Music
```
Kenshi Yonezu - KICK BACK: found: 49 lines synced, 0 translated (1089 ms)
IU - 밤편지: found: 31 lines synced, 0 translated (1033 ms)
YOASOBI - アイドル: found: 83 lines synced, 0 translated (1095 ms)
Ed Sheeran - Shape of You: found: 116 lines synced, 0 translated (1243 ms)
```

### PASS · lyrics · provider: LRCLIB
```
Kenshi Yonezu - KICK BACK: found: 46 lines synced, 0 translated (1249 ms)
IU - 밤편지: found: 27 lines synced, 0 translated (924 ms)
YOASOBI - アイドル: found: 151 lines synced, 0 translated (1247 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (1454 ms)
```

### PASS · lyrics · provider: QQ Music
```
Kenshi Yonezu - KICK BACK: found: 73 lines synced, 0 translated (1729 ms)
IU - 밤편지: found: 31 lines synced, 0 translated (1686 ms)
YOASOBI - アイドル: found: 79 lines synced, 0 translated (1687 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (1726 ms)
```

### PASS · lyrics · provider: Kugou Lyrics
```
Kenshi Yonezu - KICK BACK: none (631 ms)
IU - 밤편지: none (414 ms)
YOASOBI - アイドル: none (653 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (1818 ms)
```

### PASS · lyrics · provider: 웹 검색
```
Kenshi Yonezu - KICK BACK: found: 27 lines, 27 translated (15395 ms)
IU - 밤편지: none (0 ms)
YOASOBI - アイドル: found: 77 lines, 77 translated (10937 ms)
Ed Sheeran - Shape of You: found: 59 lines, 59 translated (6361 ms)
```

### PASS · lyrics · provider: 벅스
```
Kenshi Yonezu - KICK BACK: found: 59 lines synced, 49 translated (1977 ms)
IU - 밤편지: found: 23 lines synced, 0 translated (1776 ms)
YOASOBI - アイドル: found: 73 lines synced, 50 translated (1824 ms)
Ed Sheeran - Shape of You: found: 95 lines synced, 0 translated (3171 ms)
```

### WARN · lyrics · provider: YouTube
```
Kenshi Yonezu - KICK BACK: none (3390 ms)
    asked: nothing usable found
    Kenshi Yonezu - KICK BACK（Live with Daiki Tsuneta）"Chainsaw Man" OP: no original-language captions by the uploader (OK, tracks: ja(auto))
    Kenshi Yonezu – KICK BACK (Dance Practice) ”Chainsaw Man” OP: no original-language captions by the uploader (OK, tracks: en(auto))
IU - 밤편지: none (3396 ms)
    asked: nothing usable found
    Through the Night (밤편지): no original-language captions by the uploader (OK, tracks: none)
    [IU] Through the Night(밤편지) Concert Live Clip (@ 2017 Tour ‘Palette’): no original-language captions by the uploader (OK, tracks: none)
YOASOBI - アイドル: none (3392 ms)
    asked: nothing usable found
    YOASOBI「アイドル」 Official Music Video: no original-language captions by the uploader (OK, tracks: ja(auto))
    YOASOBI「アイドル」from『劇場版YOASOBI 5th ANNIVERSARY DOME LIVE 2024 "超現実"』: no original-language captions by the uploader (OK, tracks: ja(auto))
Ed Sheeran - Shape of You: none (3393 ms)
    asked: nothing usable found
    Ed Sheeran - Shape Of You [Official Lyric Video]: no original-language captions by the uploader (OK, tracks: en(auto))
    Shape of You (Stormzy Remix): no original-language captions by the uploader (OK, tracks: none)
```

### PASS · lyrics · provider: Genius
```
Kenshi Yonezu - KICK BACK: found: 59 lines, 0 translated (9821 ms)
IU - 밤편지: found: 27 lines, 27 translated (7387 ms)
YOASOBI - アイドル: found: 70 lines, 0 translated (5034 ms)
Ed Sheeran - Shape of You: none (8504 ms)
```

### PASS · lyrics · Namuwiki: Kenshi Yonezu - KICK BACK
```
KICK BACK(Kenshi Yonezu): HTTP 404
KICK BACK: article found, 28 translated lines, 0 plain lines
  section 84 lines: 28 foreign, 56 Korean, translated layout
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
query: Kenshi Yonezu KICK BACK 가사 번역
google: 0 links (4870 ms, 0 links (page "Kenshi Yonezu KICK BACK 가사 번역 - Google 검색" · www.google.com/search · 83 links on it, 81 in results; some: /?ictx=2&sa=X&ved=2ahUKEwiw1oyd3riYAxWL5TQHHYlgMiAQPXoECAYQAA | https://accounts.google.com/ServiceLogin?hl=ko&passive=true&continue=h | /goto?url=CAES_gUBxCJF14eS62QKf-j8Gm7ZHbqe9WMGm_erPSl19bU1MK8Ni5OlqX8a | /search?q=Kenshi+Yonezu+KICK+BACK+%EA%B0%80%EC%82%AC+%EB%B2%88%EC%97%A | /search?sca_esv=f4d741dad6024c23&hl=ko&sxsrf=AKL5yDgZ6JYb_55zjl-OYzdgw | https://maps.google.com/maps?sca_esv=f4d741dad6024c23&hl=ko&output=sea | /finance?sca_esv=f4d741dad6024c23&hl=ko&output=search&q=Kenshi+Yonezu+ | https://www.google.com/advanced_search?hl=ko&num=10&q=Kenshi+Yonezu+KI))
```

### PASS · web · search: naver
```
query: Kenshi Yonezu KICK BACK 가사 번역
naver: 30 links (599 ms, HTTP 200)
  https://m.blog.naver.com/cnyn_/224503306506
  https://m.blog.naver.com/thepalette8/224501205055
  https://m.blog.naver.com/shuning0203/224209039399
  https://m.blog.naver.com/shinygirl822/224476340211
  https://m.blog.naver.com/jaehoyaa/224060857079
  https://m.blog.naver.com/cnyn_/224503323789
  https://m.blog.naver.com/leecando0/224429751584
  https://m.blog.naver.com/gomsal_/224292046182
```

### PASS · web · search: daum
```
query: Kenshi Yonezu KICK BACK 가사 번역
daum: 15 links (501 ms, HTTP 200)
  https://k940618.tistory.com/552
  https://blog.naver.com/estela_1/223911574868
  https://blog.naver.com/79zizibe/223901755476
  https://blog.naver.com/kkimkkun/223826752490
  https://blog.naver.com/thepalette8/224501205055
  https://blog.naver.com/sens_me_/224341751289
  https://blog.naver.com/drvape1/224123138307
  https://blog.naver.com/happyhappi-/224033496321
```

### PASS · web · search: ddg
```
query: Kenshi Yonezu KICK BACK 가사 번역
ddg: 10 links (1165 ms, HTTP 200)
  https://j-pop-playlist.tistory.com/959
  https://m.blog.naver.com/raca1931/222897903950
  https://blog.naver.com/hemerastella/223012717701
  https://m.blog.naver.com/jaehoyaa/224060857079
  https://blog.naver.com/estela_1/223911574868
  https://k940618.tistory.com/552
  https://www.tentaku.kr/2026/05/kick-back-by.html
  https://jpopbot.tistory.com/90
```

### PASS · web · search: bing
```
query: Kenshi Yonezu KICK BACK 가사 번역
bing: 5 links (276 ms, HTTP 200)
  https://www.zhihu.com/topic/19566912/hot
  https://www.zhihu.com/question/22168995
  https://www.zhihu.com/question/29134042
  https://www.zhihu.com/question/50559070
  https://www.zhihu.com/question/19711757
```

### PASS · web · search: namu
```
query: KICK BACK Kenshi Yonezu
search: Google no result
namu: 21 links (5491 ms)
  https://namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  https://namu.wiki/w/KICK%20BACK
  https://namu.wiki/w/%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C/%EB%94%94%EC%8A%A4%EC%BD%94%EA%B7%B8%EB%9E%98%ED%94%BC
  https://namu.wiki/w/%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C
  https://namu.wiki/w/%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C/%EA%B3%B5%EC%97%B0
  https://namu.wiki/w/%E6%AD%BB%E7%A5%9E(%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C)
  https://namu.wiki/w/%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C/%EB%85%B8%EB%9E%98%EB%B0%A9%20%EC%88%98%EB%A1%9D%20%EB%AA%A9%EB%A1%9D
  https://namu.wiki/w/%E3%81%8C%E3%82%89%E3%81%8F%E3%81%9F
```

### PASS · web · pages the lyrics search reads (now playing)
```
■ google: 0 links (4906 ms, 0 links (page "Kenshi Yonezu KICK BACK 가사 번역 - Google 검색" · www.google.com/search · 76 links on it, 74 in results; some: /?ictx=2&sa=X&ved=2ahUKEwj826Gj3riYAxWQk1YBHddwK7cQPXoECAYQAA | https://accounts.google.com/ServiceLogin?hl=ko&passive=true&continue=h | /goto?url=CAES_gUBxCJF19v9yh9O6K4WLsbtyt5YLksGEzBzlJt6AQKeuJ7dNZQZF5Y5 | /search?q=Kenshi+Yonezu+KICK+BACK+%EA%B0%80%EC%82%AC+%EB%B2%88%EC%97%A | /search?sca_esv=f4d741dad6024c23&hl=ko&sxsrf=AKL5yDhgQaqthkhn-kB52OCxd | https://maps.google.com/maps?sca_esv=f4d741dad6024c23&hl=ko&output=sea | /finance?sca_esv=f4d741dad6024c23&hl=ko&output=search&q=Kenshi+Yonezu+ | https://www.google.com/advanced_search?hl=ko&num=10&q=Kenshi+Yonezu+KI))
■ naver: 30 links (220 ms, HTTP 200)
  1. https://m.blog.naver.com/cnyn_/224503306506
  2. https://m.blog.naver.com/thepalette8/224501205055
  3. https://m.blog.naver.com/shuning0203/224209039399
  4. https://m.blog.naver.com/shinygirl822/224476340211
  5. https://m.blog.naver.com/jaehoyaa/224060857079
  6. https://m.blog.naver.com/cnyn_/224503323789
■ daum: 15 links (242 ms, HTTP 200)
  1. https://k940618.tistory.com/552
  2. https://blog.naver.com/estela_1/223911574868
  3. https://blog.naver.com/79zizibe/223901755476
  4. https://blog.naver.com/kkimkkun/223826752490
  5. https://blog.naver.com/thepalette8/224501205055
  6. https://blog.naver.com/sens_me_/224341751289
■ ddg: 10 links (852 ms, HTTP 200)
  1. https://j-pop-playlist.tistory.com/959
  2. https://m.blog.naver.com/raca1931/222897903950
  3. https://blog.naver.com/hemerastella/223012717701
  4. https://m.blog.naver.com/jaehoyaa/224060857079
  5. https://blog.naver.com/jaehoyaa/224060857079
  6. https://k940618.tistory.com/552
■ bing: 5 links (168 ms, HTTP 200)
  1. https://support.google.com/pixelphone/answer/2811098?hl=id
  2. https://support.google.com/pixelphone/answer/2811098?hl=nl
  3. https://itforum.com.br/noticias/saiba-como-tirar-uma-screenshot-no-windows-10/
  4. https://support.google.com/pixelphone/answer/2811098?hl=de
  5. https://support.google.com/photos/thread/175271/why-downloaded-google-photos-are-coming-with-jpg-json-extension?hl=en
■ search: Google no result
  namu: 21 links (5478 ms)
  1. https://namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  2. https://namu.wiki/w/KICK%20BACK
  3. https://namu.wiki/w/%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C/%EB%94%94%EC%8A%A4%EC%BD%94%EA%B7%B8%EB%9E%98%ED%94%BC
  4. https://namu.wiki/w/%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C
  5. https://namu.wiki/w/%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C/%EA%B3%B5%EC%97%B0
  6. https://namu.wiki/w/%E6%AD%BB%E7%A5%9E(%EC%9A%94%EB%84%A4%EC%A6%88%20%EC%BC%84%EC%8B%9C)
■ Namuwiki articles found: KICK BACK
■ pages the lyrics search reads: 5
  https://m.blog.naver.com/cnyn_/224503306506 → 27 lines with a translation (맛집가자미)
  https://m.blog.naver.com/thepalette8/224501205055 → 45 lines with a translation (Stories of My Colorful Journey)
  https://m.blog.naver.com/shuning0203/224209039399 → 26 lines with a translation (スーニングはすべてのコンテンツを思い出します...)
  https://m.blog.naver.com/shinygirl822/224476340211 → 17 lines with a translation (Aqua's Music Library)
  https://m.blog.naver.com/jaehoyaa/224060857079 → 29 lines with a translation (NEO의 리뷰세상)
search: Google no result
web search: not named after the song, left out: 요네즈 켄시/디스코그래피, 요네즈 켄시, 요네즈 켄시/공연, 死神(요네즈 켄시)
search: Google no result
```

### PASS · video · lyric video OCR: models
```
on the device, loaded in 264 ms
```

### PASS · video · lyric video OCR: read a test line
```
"너의 목소리가 들려" (wanted "너의 목소리가 들려", 100% alike, 273 ms)
```

### PASS · video · lyric video OCR: video decoders
```
c2.qti.avc.decoder, OMX.qcom.video.decoder.avc, c2.qti.avc.decoder.low_latency, OMX.qcom.video.decoder.avc.low_latency, c2.qti.vp9.decoder, OMX.qcom.video.decoder.vp9, c2.qti.vp9.decoder.low_latency, OMX.qcom.video.decoder.vp9.low_latency, c2.android.avc.decoder, OMX.google.h264.decoder, c2.android.vp9.decoder, OMX.google.vp9.decoder
```

### PASS · video · lyric video OCR: YouTube search
```
"Kenshi Yonezu KICK BACK 가사 번역": 19 videos, 9 lyric videos (1015 ms)
  🔥해외에서 난리난 화제의 그 애니 OST : Kenshi Yonezu - KICK BACK [가사/해석/번역/lyrics] (196 s)
  [AMV] Kenshi Yonezu - KICK BACK [가사, 번역, 스포일러 주의] (193 s)
  🔥👊범죄도시 × 체인소맨 : Kenshi Yonezu - KICK BACK [가사/해석/번역/lyrics] (195 s)
```

### PASS · video · lyric video OCR: video stream
```
🔥해외에서 난리난 화제의 그 애니 OST : Kenshi Yonezu - KICK BACK [가사/해석/번역/lyrics]
ANDROID_VR 1.65.10 → LOGIN_REQUIRED
ANDROID_VR 1.62.27 → LOGIN_REQUIRED
IOS 20.10.4 → 480p video/mp4 14 MB
```

### PASS · video · lyric video OCR: watch on YouTube's page
```
24 frames 640×360, 0 with Korean lines (8 s)
watching: stopped after 24 frames
```

### PASS · video · lyric video OCR: video download
```
HTTP 200, 3000 KB in 443 ms (54 Mbit/s)
```

### PASS · video · lyric video OCR: decode the first frames
```
24 frames from the first 3 MB, 0 Korean lines read in 6 of them (2062 ms)
```

### INFO · frames · frame timing (jank)
```
Siren frame report 0.20.15 SM-F956N refresh=120Hz over 3557s
frames=103719 janky=3778 (3.6%) listenerDropped=3 avgDeadline=26.5ms
total ms histogram: 0-8=2101 8-12=16429 12-17=57257 17-25=21238 25-33=3958 33-50=1742 50-100=796 100+=198
janky avg phases ms: delay=13.8 input=0.1 anim=4.2 layout=5.1 draw=3.1 sync=2.5 issue=8.6 swap=0.4 gpu=5.6 total=44.9
sections (all: total ms, calls, avg, max | janky: ms, frames):
  np: 33278.9, 24215, 1.4, 107.5 | 7794.0, 2128
  np.measure: 11051.6, 6877, 1.6, 42.5 | 6488.8, 1842
  page: 3164.5, 628, 5.0, 88.4 | 4258.5, 413
  np.controls: 8772.7, 10045, 0.9, 84.0 | 3315.9, 1810
  np.bg: 11605.6, 24215, 0.5, 57.5 | 3250.9, 2079
  np.bg.art: 8713.3, 23833, 0.4, 55.9 | 2539.3, 2055
  reflow: 1511.7, 28, 54.0, 121.4 | 1494.3, 26
  dock: 5382.7, 10278, 0.5, 6.7 | 593.9, 670
  np.bg.moving: 2149.7, 22197, 0.1, 57.4 | 555.9, 1848
  predraw: 3802.9, 106669, 0.0, 25.9 | 258.5, 3229
  lyrics: 3606.0, 27465, 0.1, 14.1 | 222.9, 918
  api /me/player: 196.5, 16, 12.3, 33.6 | 149.0, 9
  header: 1109.8, 9043, 0.1, 6.5 | 82.3, 482
  np.bg.stage: 193.4, 2265, 0.1, 1.6 | 40.9, 331
  header.pill: 242.5, 8023, 0.0, 3.3 | 37.3, 450
  menu: 415.5, 4865, 0.1, 3.8 | 36.4, 215
  header.title: 443.2, 8023, 0.1, 5.4 | 26.8, 450
  api /me/player/queue: 41.1, 28, 1.5, 15.9 | 18.9, 6
  api /search: 17.7, 1, 17.7, 17.7 | 17.7, 1
  api /albums/{id}: 12.5, 3, 4.2, 7.3 | 10.7, 2
  header.blur: 171.7, 9043, 0.0, 0.8 | 5.3, 480
  np.glass: 31.9, 679, 0.0, 0.3 | 3.2, 43
  @player paused: 0.0, 1046, 0.0, 0.0 | 0.0, 162
  @pages BitPerfectAssistPage playing: 0.0, 156, 0.0, 0.0 | 0.0, 0
  player-move: 0.0, 10, 0.0, 0.0 | 0.0, 7
  @pages NavBarPage playing: 0.0, 71, 0.0, 0.0 | 0.0, 0
  @player playing: 0.0, 84340, 0.0, 0.0 | 0.0, 2158
  @pages SearchPage playing: 0.0, 432, 0.0, 0.0 | 0.0, 17
  @pages AppearancePage playing: 0.0, 1666, 0.0, 0.0 | 0.0, 34
  @pages PlaybackPage playing: 0.0, 1938, 0.0, 0.0 | 0.0, 29
  @pages SelfTestPage playing: 0.0, 731, 0.0, 0.0 | 0.0, 37
  api /me/tracks: 14.8, 5, 3.0, 3.2 | 0.0, 0
  api /me/library/contains: 0.8, 9, 0.1, 0.1 | 0.0, 0
  @pages ContentPage playing: 0.0, 149, 0.0, 0.0 | 0.0, 2
  @pages HomePage playing: 0.0, 1877, 0.0, 0.0 | 0.0, 75
  @pages DetailPage playing: 0.0, 454, 0.0, 0.0 | 0.0, 20
  @pages SettingsPage playing: 0.0, 1484, 0.0, 0.0 | 0.0, 21
  @side SelfTestPage playing: 0.0, 4822, 0.0, 0.0 | 0.0, 92
  @pages HomePage paused: 0.0, 313, 0.0, 0.0 | 0.0, 16
  @side HomePage paused: 0.0, 179, 0.0, 0.0 | 0.0, 40
  @side HomePage playing: 0.0, 6755, 0.0, 0.0 | 0.0, 532
  @pages LyricsPage playing: 0.0, 256, 0.0, 0.0 | 0.0, 3
janky by scene (frames, ms over deadline):
  (no section): 399, 4669.2
  @player playing+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+predraw: 656, 3678.0
  @player playing+predraw: 259, 1861.3
  @player playing+lyrics+predraw: 207, 1809.8
  @player playing+lyrics+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+predraw: 196, 1796.9
  @player playing+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+predraw: 32, 1313.9
  @side HomePage playing+dock+header+header.blur+header.pill+header.title+lyrics+np+np.bg+np.bg.art+np.bg.stage+np.controls+np.measure+page+predraw: 59, 1203.8
  @player playing+page+predraw: 33, 1202.4
  @player playing+page+predraw+reflow: 6, 1014.5
  @side HomePage playing+dock+header+header.blur+header.pill+header.title+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+predraw: 65, 946.8
  @player paused+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+predraw: 85, 931.5
  @player playing+np+np.bg+np.bg.art+np.bg.moving+np.bg.stage+np.controls+np.measure+predraw: 87, 922.9
long main-thread messages (count, total ms, max ms):
  1146, 15039.1, 56.6  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.NowPlaying$1
  64, 3048.1, 390.2  (android.app.ActivityThread$H) null
  81, 2078.1, 60.8  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.SelfTestPage$$ExternalSyntheticLambda6
  39, 1321.3, 156.3  (android.os.Handler) com.oneuibook.prism.SpotifyWeb$Bridge$$ExternalSyntheticLambda3
  39, 1066.8, 84.3  (android.view.ViewRootImpl$ViewRootHandler) android.view.View$PerformClick
  41, 987.8, 106.1  (android.os.Handler) android.hardware.display.DisplayManagerGlobal$DisplayListenerDelegate$$ExternalSyntheticLambda0
  27, 966.4, 435.5  (android.os.Handler) com.oneuibook.prism.LyricsGoogle$$ExternalSyntheticLambda3
  15, 803.2, 121.6  (android.os.Handler) android.view.PixelCopy$1$$ExternalSyntheticLambda0
  15, 696.5, 108.1  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda17
  38, 613.3, 49.1  (android.os.Handler) com.oneuibook.prism.LocalMusic$PlaybackService$$ExternalSyntheticLambda0
  49, 585.1, 27.1  (android.os.Handler) androidx.compose.ui.platform.AndroidUiDispatcher$dispatchCallback$1
  8, 557.8, 115.0  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda25
  26, 318.7, 21.6  (android.os.Handler) WV.hs
  12, 295.3, 107.6  (android.os.Handler) com.oneuibook.prism.Player$$ExternalSyntheticLambda14
  23, 250.3, 22.6  (android.media.MediaCodec$EventHandler) null
worst frames:
  786.7ms/25.0 delay=775.1 anim=1.3 draw=0.9 sync=1.1 issue=2.1 gpu=5.8
  616.2ms/566.9 delay=579.1 anim=15.6 layout=0.6 draw=0.9 sync=0.7 issue=18.8 [np 8.5] [np.bg 8.1] [np.bg.art 7.1] [np.bg.moving 1.0] [page 74.0] [np.controls 0.0] [dock 2.2] [header 1.7] [header.pill 1.7] [header.title 0.0] [header.blur 0.0] [predraw 0.0] [@side HomePage paused 0.0] [np.measure 26.6] | msg 72.1 (android.app.ActivityThread$H) null
  518.6ms/266.7 delay=223.9 anim=37.8 layout=4.0 draw=4.3 sync=21.7 issue=225.4 swap=1.3 [np 3.0] [np.controls 2.0] [np.bg 0.9] [np.bg.art 0.5] [np.bg.moving 0.4] [page 30.3] [predraw 0.0] [@player paused 0.0] [np.measure 6.8] | msg 101.9 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  462.9ms/34.2 delay=145.4 anim=11.7 layout=170.1 draw=86.3 sync=30.3 issue=16.4 gpu=2.4 [np 32.7] [np.bg 25.0] [np.bg.moving 24.9] [page 53.9] [predraw 0.1] [@player playing 0.0] [np.measure 15.8] [np.controls 0.4] [lyrics 0.1] [np.bg.art 0.0] [@side HomePage playing 0.0] | msg 88.2 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc | msg 14.9 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis | msg 14.6 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis
  414.4ms/325.0 delay=347.7 anim=17.0 layout=1.9 draw=17.3 sync=4.8 issue=20.9 gpu=4.4 [np 21.8] [np.bg 14.6] [np.bg.art 13.0] [np.bg.moving 1.6] [predraw 0.0] [@player playing 0.0] [np.measure 1.7] [np.controls 2.9] [page 88.4] | msg 46.2 (android.app.ActivityThread$H) null
  412.6ms/370.5 delay=384.5 anim=5.2 draw=1.2 sync=1.0 issue=5.0 gpu=1.3 [np 14.6] [np.controls 1.3] [lyrics 0.3] [np.bg 12.8] [np.bg.art 0.1] [np.bg.moving 12.7] [page 14.9] [predraw 0.1] [@side HomePage playing 0.0] [dock 0.5] [header 0.7] [header.pill 0.7] [header.title 0.0] [header.blur 0.0] [np.measure 19.3] | msg 14.6 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis | msg 15.6 (android.os.Handler) androidx.compose.ui.platform.AndroidUiDispatcher$ | msg 9.1 (android.app.ActivityThread$H) null | msg 106.1 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis
  396.8ms/308.4 delay=154.8 anim=13.9 layout=10.0 draw=15.1 sync=18.7 issue=73.3 gpu=3.3 [page 14.2] [predraw 0.1] [@player paused 0.0] [np 1.1] [np.controls 0.5] [np.bg 0.5] [np.bg.art 0.5] [np.bg.moving 0.0] | msg 69.5 (android.view.ViewRootImpl$ViewRootHandler) null
  390.6ms/41.7 delay=130.2 anim=72.3 layout=89.9 draw=33.6 sync=28.6 issue=33.6 gpu=2.3 [page 30.3] [predraw 0.1] [@player paused 0.0] [np.measure 6.8] [np 0.9] [np.controls 0.0] [np.bg 0.8] [np.bg.art 0.7] [np.bg.moving 0.0] [@side HomePage paused 0.0] | msg 101.9 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  385.5ms/326.3 delay=314.4 anim=41.7 layout=7.4 draw=6.0 sync=1.1 issue=10.4 gpu=4.3 [page 57.8] [predraw 0.1] [@player playing 0.0] [np 32.1] [np.controls 7.1] [lyrics 5.6] [np.bg 24.9] [np.bg.art 0.0] [np.bg.moving 24.9] [np.measure 15.8] | msg 12.2 (android.os.Handler) androidx.compose.ui.platform.AndroidUiDispatcher$ | msg 88.2 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  381.4ms/18.0 delay=16.0 anim=21.6 layout=169.4 draw=30.8 sync=125.7 issue=11.7 gpu=1.5 [np 14.0] [np.bg 12.8] [np.bg.moving 12.7] [dock 0.5] [header 0.7] [header.pill 0.7] [header.title 0.0] [header.blur 0.0] [page 14.8] [predraw 0.1] [@side HomePage playing 0.0] [np.measure 19.3] | msg 9.1 (android.app.ActivityThread$H) null | msg 106.1 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis
  365.0ms/308.5 delay=303.5 anim=4.9 layout=2.6 draw=1.2 sync=1.4 issue=45.7 gpu=4.8 [np.measure 1.4] [np 1.8] [np.controls 1.5] [np.bg 0.2] [np.bg.art 0.1] [np.bg.moving 0.1] [page 18.8] [predraw 0.0] [@player playing 0.0]
  346.2ms/33.3 delay=143.1 anim=15.8 layout=79.0 draw=33.5 sync=65.3 issue=4.6 gpu=4.7 [np 2.7] [np.controls 2.5] [lyrics 0.4] [np.bg 0.1] [np.bg.art 0.0] [np.bg.moving 0.0] [dock 0.7] [header 0.1] [header.pill 0.0] [header.title 0.0] [header.blur 0.0] [page 29.7] [predraw 0.2] [@side HomePage playing 0.0] [np.measure 0.3] [reflow 121.4] | msg 121.6 (android.os.Handler) android.view.PixelCopy$1$$ExternalSyntheticLambda
  340.2ms/25.0 delay=112.8 anim=20.7 layout=101.9 draw=35.5 sync=49.8 issue=5.1 gpu=14.2 [page 34.6] [predraw 0.0] [@player playing 0.0] [reflow 107.8] | msg 107.9 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  335.6ms/91.8 delay=206.3 anim=3.2 layout=86.5 draw=16.5 sync=9.9 issue=12.1 gpu=1.0 [page 26.9] [predraw 0.2] [@pages HomePage paused 0.0] [dock 0.5] [header 0.1] [header.pill 0.1] [header.title 0.0] [header.blur 0.0] | msg 106.8 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc | msg 8.9 (android.os.Handler) com.oneuibook.prism.Pages$HomePage$$ExternalSynth | msg 14.2 (android.os.Handler) com.oneuibook.prism.Pages$HomePage$$ExternalSynth | msg 12.8 (android.os.Handler) com.oneuibook.prism.Spotify$$ExternalSyntheticLam
  329.6ms/274.9 delay=281.9 anim=9.3 layout=2.8 draw=11.8 sync=2.7 issue=15.6 swap=0.8 gpu=5.0 [np 84.3] [np.bg 67.6] [np.bg.art 66.4] [np.bg.moving 1.1] [predraw 0.1] [@player playing 0.0] [np.measure 2.0] [np.controls 15.2] [page 60.4] | msg 91.2 (android.app.ActivityThread$H) null
```
