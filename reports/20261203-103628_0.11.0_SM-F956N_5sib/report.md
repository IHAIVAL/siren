# Siren self test 0.11.0 · SM-F956N
2026-12-03 10:29:28 GMT+09:00, 417 s

**12 fail · 11 warn · 56 pass · 1 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 0.11.0 · SM-F956N · Android 17 |  |
| INFO | player | pages | 750x873dp: pages with the music bar (see the picture) |  |
| WARN | player | bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 137 frames |  |
| PASS | player | split · cover | ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| PASS | player | split · lyrics | ok mirror on (1.00) |  |
| PASS | player | split · queue | nothing to check |  |
| PASS | player | full · cover | ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | player | full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| INFO | player | frames while switching | before 3093 / 43105 (7.2%), after 3174 / 44501 (7.1%) (janky / frames since the last report) |  |
| PASS | transitions | 1. landscape | 873x750dp, kept, first frame 49 ms |  |
| INFO | transitions | 1. landscape: pages | 873x750dp: pages with the music bar (see the picture) |  |
| PASS | transitions | 1. landscape: bottom bar | ok tab bar stayed in place as the split opened · ok centred: bar 66–370dp in its area 0–434dp (66dp left, 64dp right) · ok largest move in one frame 0dp over 134 frames |  |
| FAIL | transitions | 1. landscape: split · cover | FAIL plateau as wide as the cover but 438dp to the left of it · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| PASS | transitions | 1. landscape: split · lyrics | ok mirror on (1.00) |  |
| PASS | transitions | 1. landscape: full · cover | ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 1. landscape: full · lyrics | FAIL plateau 398dp but cover 436dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| PASS | transitions | 2. portrait | 750x873dp, kept, first frame 136 ms |  |
| INFO | transitions | 2. portrait: pages | 750x873dp: pages with the music bar (see the picture) |  |
| WARN | transitions | 2. portrait: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 141 frames |  |
| PASS | transitions | 2. portrait: split · cover | ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| WARN | transitions | 2. portrait: split · lyrics | ok mirror on (1.00) · WARN cover only 34% of its column (64 of 186dp) |  |
| PASS | transitions | 2. portrait: full · cover | ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 2. portrait: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| PASS | transitions | 3. folded | 391x960dp, kept, first frame 223 ms |  |
| INFO | transitions | 3. folded: pages | 391x960dp: pages with the music bar (see the picture) |  |
| PASS | transitions | 3. folded: bottom bar | ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right) · ok largest move in one frame 8dp over 155 frames |  |
| PASS | transitions | 3. folded: player · cover | ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirror meets the cover without a line (change 0.0 across, 2.6 around) · ok badge "AAC 256kbps 44.1kHz" |  |
| PASS | transitions | 3. folded: player · lyrics | ok mirror on (1.00) |  |
| PASS | transitions | 4. landscape | 960x391dp, kept, first frame 159 ms |  |
| INFO | transitions | 4. landscape: pages | 960x391dp: pages with the music bar (see the picture) |  |
| WARN | transitions | 4. landscape: bottom bar | WARN off centre by 241dp to the left: bar 10–468dp in its area 0–960dp (10dp left, 492dp right) · ok largest move in one frame 13dp over 137 frames |  |
| PASS | transitions | 4. landscape: player · cover | ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 4. landscape: player · lyrics | FAIL plateau 297dp but cover 261dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| PASS | transitions | 5. portrait | 391x960dp, kept, first frame 175 ms |  |
| INFO | transitions | 5. portrait: pages | 391x960dp: pages with the music bar (see the picture) |  |
| PASS | transitions | 5. portrait: bottom bar | ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right) · ok largest move in one frame 23dp over 133 frames |  |
| PASS | transitions | 5. portrait: player · cover | ok plateau 375dp, floating 8dp inside the 391dp cover · ok mirror on (1.00) · ok top mirror meets the cover without a line (change 0.0 across, 2.6 around) · ok badge "AAC 256kbps 44.1kHz" |  |
| WARN | transitions | 5. portrait: player · lyrics | ok mirror on (1.00) · WARN cover only 33% of its column (64 of 196dp) |  |
| PASS | transitions | 6. unfolded | 750x873dp, kept, first frame 167 ms |  |
| INFO | transitions | 6. unfolded: pages | 750x873dp: pages with the music bar (see the picture) |  |
| WARN | transitions | 6. unfolded: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 140 frames |  |
| PASS | transitions | 6. unfolded: split · cover | ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| PASS | transitions | 6. unfolded: split · lyrics | ok mirror on (1.00) |  |
| PASS | transitions | 6. unfolded: full · cover | ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 6. unfolded: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| PASS | transitions | 7. split screen | 750x434dp split, kept, first frame 142 ms |  |
| INFO | transitions | 7. split screen: pages | 750x434dp split screen: pages with the music bar (see the picture) |  |
| WARN | transitions | 7. split screen: bottom bar | WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 14dp over 87 frames |  |
| PASS | transitions | 7. split screen: player · cover | ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 7. split screen: player · lyrics | FAIL plateau 252dp but cover 295dp wide · ok mirror on (1.00) · ok strip stays where the preview put it |  |
| PASS | transitions | 8. whole screen | 750x873dp, kept, first frame 78 ms |  |
| INFO | transitions | 8. whole screen: pages | 750x873dp: pages with the music bar (see the picture) |  |
| WARN | transitions | 8. whole screen: bottom bar | ok tab bar stayed in place as the split opened · WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right) · ok largest move in one frame 0dp over 107 frames |  |
| PASS | transitions | 8. whole screen: split · cover | ok plateau 357dp, floating 8dp inside the 373dp cover · ok mirror on (1.00) · ok badge "AAC 256kbps 44.1kHz" |  |
| PASS | transitions | 8. whole screen: split · lyrics | ok mirror on (1.00) |  |
| PASS | transitions | 8. whole screen: full · cover | ok plateau 544dp, floating 8dp inside the 560dp cover · ok badge "AAC 256kbps 44.1kHz" |  |
| FAIL | transitions | 8. whole screen: full · lyrics | ok plateau 359dp, floating 8dp inside the 375dp cover · ok mirror on (1.00) · FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height) |  |
| INFO | transitions | window changes since the app started | 17 changes since the app started, never re-created |  |
| PASS | sound | output and quality badge | the song's quality, badge "AAC 256kbps 44.1kHz" (web); output ‹Bluetooth device› | 323 |
| PASS | playback | plays since the app started | 2 plays, all kept playing |  |
| PASS | playback | playing now | position moving, sound on |  |
| FAIL | battery | CPU while in the background | last time away 1 min: CPU 83.4 s (128.80% of one core), most: siren-blur 61580 ms |  |
| WARN | spotify | sign-in and request limit | daily quota used up, 7 h left |  |
| SKIP | spotify | Web API answer (/me) | not asked while Spotify asks to wait |  |
| PASS | spotify | web player fallback (an album) | "Global Warming", 18 songs | 378 |
| FAIL | spotify | web player library (signed in) | liked failed, playlists failed, albums failed, artists failed, public playlist 50 | 128666 |
| INFO | spotify | cache since the app started | 96% from the cache, 207 saved answers (3 MB) |  |
| PASS | apple | web player, sign-in kept | page up and signed in |  |
| INFO | lyrics | now playing: what was found | Namuwiki · Web · NetEase: 61 lines synced, 61 translated |  |
| PASS | lyrics | provider: NetEase Cloud Music | 4 of 4 songs | 1500 |
| PASS | lyrics | provider: LRCLIB | 4 of 4 songs | 1516 |
| PASS | lyrics | provider: QQ Music | 4 of 4 songs | 1203 |
| PASS | lyrics | provider: Kugou Lyrics | 2 of 4 songs | 1263 |
| PASS | lyrics | provider: 웹 검색 | 3 of 4 songs | 26587 |
| PASS | lyrics | provider: 벅스 | 3 of 4 songs | 3887 |
| WARN | lyrics | provider: YouTube | 0 of 4 songs | 2785 |
| PASS | lyrics | provider: Genius | 4 of 4 songs | 12680 |
| PASS | lyrics | Namuwiki: Vaundy - 花占い | "花占い": 60 translated lines, 0 plain | 962 |
| PASS | lyrics | Namuwiki: IU - 밤편지 | "밤편지": 0 translated lines, 29 plain | 758 |
| PASS | lyrics | Namuwiki: YOASOBI - アイドル | "アイドル": 82 translated lines, 0 plain | 1131 |
| WARN | web | search: google | answered, no links | 4860 |
| PASS | web | search: naver | 30 links, first blog.naver.com/milkis005 | 599 |
| PASS | web | search: daum | 15 links, first blog.naver.com/milkis005 | 658 |
| PASS | web | search: ddg | 10 links, first blog.naver.com/PostView.naver | 1583 |
| PASS | web | search: bing | 5 links, first namu.wiki | 404 |
| PASS | web | search: namu | 31 links, first namu.wiki | 5460 |
| PASS | web | pages the lyrics search reads (now playing) | 5 of 5 pages had lyrics with a translation | 27428 |
| PASS | video | lyric video OCR: models | on the device, loaded in 408 ms |  |
| PASS | video | lyric video OCR: read a test line | "너의 목소리가 들려" (wanted "너의 목소리가 들려", 100% alike, 413 ms) |  |
| PASS | video | lyric video OCR: video decoders | c2.qti.avc.decoder, OMX.qcom.video.decoder.avc, c2.qti.avc.decoder.low_latency, OMX.qcom.video.decoder.avc.low_latency, c2.qti.vp9.decoder, OMX.qcom.video.decoder.vp9, c2.qti.vp9.decoder.low_latency, OMX.qcom.video.decoder.vp9.low_latency, c2.android.avc.decoder, OMX.google.h264.decoder, c2.android.vp9.decoder, OMX.google.vp9.decoder |  |
| PASS | video | lyric video OCR: YouTube search | "Vaundy 花占い 가사 번역": 18 videos, 9 lyric videos (983 ms) |  |
| PASS | video | lyric video OCR: video stream | 천 년 뒤에도 우리는 함께일까?🌻: VAUNDY - 꽃점(花占い) [가사/발음/한글 자막] |  |
| FAIL | video | lyric video OCR: watch on YouTube's page | 0 frames , 0 with Korean lines (40 s) |  |
| FAIL | video | lyric video OCR: video download | HTTP 403, 0 KB in 135 ms (0 Mbit/s) |  |
| INFO | frames | frame timing (jank) | janky frames 4017 / 61801 (6.5%) |  |

## Details

### INFO · device · phone and app
```
app: 0.11.0 (code 627, debug)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.46
language: ko_KR
window: 750x873dp, density 2.4750001, refresh 120 Hz
screen class: tablet=true splitPlayer=true twoPane=true
battery saver: false
network: mobile, metered
permissions: POST_NOTIFICATIONS=yes, BLUETOOTH_CONNECT=yes, READ_MEDIA_AUDIO=yes
playing: Vaundy - 花占い (Spotify, 207 s, playing)
```

### INFO · player · pages
```
shot: player_pages.jpg
```

### WARN · player · bottom bar
```
ok tab bar stayed in place as the split opened
WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right)
ok largest move in one frame 0dp over 137 frames
info music bar 387–740dp → 387–740dp
before: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · player · split · cover
```
ok plateau 357dp, floating 8dp inside the 373dp cover
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 373 of 373dp column
shot: player_split_0_cover.jpg
layout: {"art":[1866,138,2789,1061],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":true,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### PASS · player · split · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: player_split_1_lyrics.jpg
layout: {"art":[1935,124,2094,282],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":false,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · player · split · queue
```
info plateau not shown
info mirror strength 1.00 (not checked here)
info badge "AAC 256kbps 44.1kHz" hidden
shot: player_split_2_queue.jpg
layout: {"art":[1935,124,2094,282],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":false,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":false,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":2,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · player · full · cover
```
ok plateau 544dp, floating 8dp inside the 560dp cover
info mirror strength 0.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 560 of 750dp column
shot: player_full_0_cover.jpg
layout: {"art":[235,94,1621,1480],"column":[0,0,1856,2160],"plateau":[254,1434,1600,1911],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":0,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0.3,"around":1.8,"mirror":true,"line":false,"gapRows":0},"bottom":{"skipped":"covered by the plateau"}}}
```

### FAIL · player · full · lyrics
```
ok plateau 359dp, floating 8dp inside the 375dp cover
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height)
info cover 375 of 750dp column
shot: player_full_1_lyrics.jpg
layout: {"art":[0,163,928,1091],"column":[0,0,1856,2160],"plateau":[19,1402,907,1926],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 1. landscape
```
window now 873x750dp
frames before 3176 / 44604 (7.1%), after 3191 / 45300 (7.0%)
10:28:25.561 window 750x873 -> 873x750dp same activity #2
10:28:26.704   first frame at the new size after 1143 ms
10:28:56.076 window 873x750 -> 750x873dp same activity #2
10:28:56.658   first frame at the new size after 583 ms
10:29:46.411 window 750x873 -> 873x750dp same activity #2
10:29:46.460   first frame at the new size after 49 ms
```

### INFO · transitions · 1. landscape: pages
```
shot: t_1_landscape_pages.jpg
```

### PASS · transitions · 1. landscape: bottom bar
```
ok tab bar stayed in place as the split opened
ok centred: bar 66–370dp in its area 0–434dp (66dp left, 64dp right)
ok largest move in one frame 0dp over 134 frames
info music bar 453–857dp → hidden
before: {"pill":[164,1648,916,1811],"circle":[728,1648,916,1811],"mini":[1120,1648,2120,1811],"area":[0,2160],"tablet":true,"search":0,"density":2.4750001430511475}
after: {"pill":[164,1648,916,1811],"circle":[728,1648,916,1811],"mini":[],"area":[0,1075],"tablet":true,"search":0,"density":2.4750001430511475}
```

### FAIL · transitions · 1. landscape: split · cover
```
FAIL plateau as wide as the cover but 438dp to the left of it
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 420 of 434dp column
shot: t_1_landscape_split_0_cover.jpg
layout: {"art":[2188,74,3227,1114],"column":[1085,0,2160,1856],"plateau":[1105,1133,2140,1603],"plateauShown":true,"strip":[1104,1947,1992,2110],"stripShown":false,"previewStrip":[1340,1947,2686,2111],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### PASS · transitions · 1. landscape: split · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_1_landscape_split_1_lyrics.jpg
layout: {"art":[2239,104,2398,262],"column":[1085,0,2160,1856],"plateau":[1105,1133,2140,1603],"plateauShown":false,"strip":[1104,1947,1992,2110],"stripShown":false,"previewStrip":[1340,1947,2686,2111],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 1. landscape: full · cover
```
info half-screen preview: plateau 398dp in the right column, cover 436dp (rule's exception)
info mirror strength 1.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 436 of 436dp column
shot: t_1_landscape_full_0_cover.jpg
layout: {"art":[0,400,1080,1480],"column":[0,0,2160,1856],"plateau":[1153,710,2139,1279],"plateauShown":true,"strip":[1153,1299,2139,1437],"stripShown":true,"previewStrip":[1154,1299,2140,1438],"half":1080,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":10.6,"around":2.3,"mirror":true,"line":true,"gapRows":0},"bottom":{"across":60.3,"around":1.4,"mirror":true,"line":true,"gapRows":0}}}
```

### FAIL · transitions · 1. landscape: full · lyrics
```
FAIL plateau 398dp but cover 436dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
ok strip stays where the preview put it
info cover 436 of 436dp column
shot: t_1_landscape_full_1_lyrics.jpg
layout: {"art":[0,74,1080,1154],"column":[0,0,2160,1856],"plateau":[73,1281,1059,1805],"plateauShown":true,"strip":[1153,1667,2139,1805],"stripShown":true,"previewStrip":[1154,1668,2140,1807],"half":1080,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 2. portrait
```
window now 750x873dp
frames before 3258 / 46557 (7.0%), after 3270 / 47011 (7.0%)
10:28:56.076 window 873x750 -> 750x873dp same activity #2
10:28:56.658   first frame at the new size after 583 ms
10:29:46.411 window 750x873 -> 873x750dp same activity #2
10:29:46.460   first frame at the new size after 49 ms
10:30:04.701 window 873x750 -> 750x873dp same activity #2
10:30:04.836   first frame at the new size after 136 ms
```

### INFO · transitions · 2. portrait: pages
```
shot: t_2_portrait_pages.jpg
```

### WARN · transitions · 2. portrait: bottom bar
```
ok tab bar stayed in place as the split opened
WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right)
ok largest move in one frame 0dp over 141 frames
info music bar 387–740dp → 387–740dp
before: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 2. portrait: split · cover
```
ok plateau 357dp, floating 8dp inside the 373dp cover
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 373 of 186dp column
shot: t_2_portrait_split_0_cover.jpg
layout: {"art":[1866,138,2789,1061],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":true,"strip":[2086,1667,3072,1805],"stripShown":false,"previewStrip":[2087,1668,3073,1807],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### WARN · transitions · 2. portrait: split · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
WARN cover only 34% of its column (64 of 186dp)
shot: t_2_portrait_split_1_lyrics.jpg
layout: {"art":[1935,124,2094,282],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":false,"strip":[2086,1667,3072,1805],"stripShown":false,"previewStrip":[2087,1668,3073,1807],"half":2013,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 2. portrait: full · cover
```
ok plateau 544dp, floating 8dp inside the 560dp cover
info mirror strength 0.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 560 of 750dp column
shot: t_2_portrait_full_0_cover.jpg
layout: {"art":[235,94,1621,1480],"column":[0,0,1856,2160],"plateau":[254,1434,1600,1911],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":0,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0.3,"around":1.8,"mirror":true,"line":false,"gapRows":0},"bottom":{"skipped":"covered by the plateau"}}}
```

### FAIL · transitions · 2. portrait: full · lyrics
```
ok plateau 359dp, floating 8dp inside the 375dp cover
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height)
info cover 375 of 750dp column
shot: t_2_portrait_full_1_lyrics.jpg
layout: {"art":[0,163,928,1091],"column":[0,0,1856,2160],"plateau":[19,1402,907,1926],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 3. folded
```
window now 391x960dp
frames before 3366 / 48208 (7.0%), after 3378 / 48736 (6.9%)
10:29:46.411 window 750x873 -> 873x750dp same activity #2
10:29:46.460   first frame at the new size after 49 ms
10:30:04.701 window 873x750 -> 750x873dp same activity #2
10:30:04.836   first frame at the new size after 136 ms
10:30:22.997 window 750x873 -> 391x960dp same activity #2
10:30:23.221   first frame at the new size after 223 ms
```

### INFO · transitions · 3. folded: pages
```
shot: t_3_folded_pages.jpg
```

### PASS · transitions · 3. folded: bottom bar
```
ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right)
ok largest move in one frame 8dp over 155 frames
info music bar 10–381dp → 10–381dp
before: {"pill":[25,2168,943,2331],"circle":[],"mini":[25,1973,943,2148],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,2242,943,2405],"circle":[],"mini":[25,2047,943,2222],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 3. folded: player · cover
```
ok plateau 375dp, floating 8dp inside the 391dp cover
ok mirror on (1.00)
ok top mirror meets the cover without a line (change 0.0 across, 2.6 around)
info bottom: no mirror picture next to the cover (change 0.9 across, 1.9 around)
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 391dp column
shot: t_3_folded_0_cover.jpg
layout: {"art":[0,156,968,1124],"column":[0,0,968,2376],"plateau":[20,1543,948,2103],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0,"around":2.6,"mirror":true,"line":false,"gapRows":0},"bottom":{"across":0.9,"around":1.9,"mirror":false,"line":false,"gapRows":0}}}
```

### PASS · transitions · 3. folded: player · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_3_folded_1_lyrics.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,2376],"plateau":[20,1543,948,2103],"plateauShown":false,"strip":[19,1947,907,2110],"stripShown":false,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 4. landscape
```
window now 960x391dp
frames before 3426 / 49383 (6.9%), after 3451 / 49930 (6.9%)
10:30:04.701 window 873x750 -> 750x873dp same activity #2
10:30:04.836   first frame at the new size after 136 ms
10:30:22.997 window 750x873 -> 391x960dp same activity #2
10:30:23.221   first frame at the new size after 223 ms
10:30:35.199 window 391x960 -> 960x391dp same activity #2
10:30:35.357   first frame at the new size after 159 ms
```

### INFO · transitions · 4. landscape: pages
```
shot: t_4_landscape_pages.jpg
```

### WARN · transitions · 4. landscape: bottom bar
```
WARN off centre by 241dp to the left: bar 10–468dp in its area 0–960dp (10dp left, 492dp right)
ok largest move in one frame 13dp over 137 frames
info music bar 492–950dp → 492–950dp
before: {"pill":[25,760,1158,923],"circle":[],"mini":[1218,760,2351,923],"area":[0,2376],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,834,1158,997],"circle":[],"mini":[1218,834,2351,997],"area":[0,2376],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 4. landscape: player · cover
```
info half-screen preview: plateau 420dp in the right column, cover 261dp (rule's exception)
info mirror strength 1.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 261 of 480dp column
shot: t_4_landscape_0_cover.jpg
layout: {"art":[199,74,845,720],"column":[0,0,2376,968],"plateau":[1107,270,2146,765],"plateauShown":true,"strip":[1107,784,2146,917],"stripShown":true,"previewStrip":[1107,785,2147,919],"half":950.4000244140625,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":20.6,"around":3.7,"mirror":true,"line":true,"gapRows":0},"bottom":{"across":11.7,"around":3.7,"mirror":true,"line":true,"gapRows":0}}}
```

### FAIL · transitions · 4. landscape: player · lyrics
```
FAIL plateau 297dp but cover 261dp wide
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" hidden
ok strip stays where the preview put it
info cover 261 of 480dp column
shot: t_4_landscape_1_lyrics.jpg
layout: {"art":[199,74,845,720],"column":[0,0,2376,968],"plateau":[154,784,890,917],"plateauShown":true,"strip":[1107,784,2146,917],"stripShown":true,"previewStrip":[1107,785,2147,919],"half":950.4000244140625,"badgeShown":false,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 5. portrait
```
window now 391x960dp
frames before 3519 / 50539 (7.0%), after 3532 / 50969 (6.9%)
10:30:22.997 window 750x873 -> 391x960dp same activity #2
10:30:23.221   first frame at the new size after 223 ms
10:30:35.199 window 391x960 -> 960x391dp same activity #2
10:30:35.357   first frame at the new size after 159 ms
10:30:47.431 window 960x391 -> 391x960dp same activity #2
10:30:47.606   first frame at the new size after 175 ms
```

### INFO · transitions · 5. portrait: pages
```
shot: t_5_portrait_pages.jpg
```

### PASS · transitions · 5. portrait: bottom bar
```
ok centred: bar 10–381dp in its area 0–391dp (10dp left, 10dp right)
ok largest move in one frame 23dp over 133 frames
info music bar 10–381dp → 10–381dp
before: {"pill":[25,2168,943,2331],"circle":[],"mini":[25,1973,943,2148],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,2242,943,2405],"circle":[],"mini":[25,2047,943,2222],"area":[0,968],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 5. portrait: player · cover
```
ok plateau 375dp, floating 8dp inside the 391dp cover
ok mirror on (1.00)
ok top mirror meets the cover without a line (change 0.0 across, 2.6 around)
info bottom: no mirror picture next to the cover (change 1.0 across, 2.0 around)
ok badge "AAC 256kbps 44.1kHz"
info cover 391 of 196dp column
shot: t_5_portrait_0_cover.jpg
layout: {"art":[0,156,968,1124],"column":[0,0,968,2376],"plateau":[20,1543,948,2103],"plateauShown":true,"strip":[1107,784,2146,917],"stripShown":false,"previewStrip":[1107,785,2147,919],"half":950.4000244140625,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0,"around":2.6,"mirror":true,"line":false,"gapRows":0},"bottom":{"across":1,"around":2,"mirror":false,"line":false,"gapRows":0}}}
```

### WARN · transitions · 5. portrait: player · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
WARN cover only 33% of its column (64 of 196dp)
shot: t_5_portrait_1_lyrics.jpg
layout: {"art":[69,125,228,283],"column":[0,0,968,2376],"plateau":[20,1543,948,2103],"plateauShown":false,"strip":[1107,784,2146,917],"stripShown":false,"previewStrip":[1107,785,2147,919],"half":950.4000244140625,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":true,"fullBleed":true,"side":false,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 6. unfolded
```
window now 750x873dp
frames before 3577 / 51588 (6.9%), after 3610 / 52196 (6.9%)
10:30:35.199 window 391x960 -> 960x391dp same activity #2
10:30:35.357   first frame at the new size after 159 ms
10:30:47.431 window 960x391 -> 391x960dp same activity #2
10:30:47.606   first frame at the new size after 175 ms
10:31:00.275 window 391x960 -> 750x873dp same activity #2
10:31:00.442   first frame at the new size after 167 ms
```

### INFO · transitions · 6. unfolded: pages
```
shot: t_6_unfolded_pages.jpg
```

### WARN · transitions · 6. unfolded: bottom bar
```
ok tab bar stayed in place as the split opened
WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right)
ok largest move in one frame 0dp over 140 frames
info music bar 387–740dp → 387–740dp
before: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 6. unfolded: split · cover
```
ok plateau 357dp, floating 8dp inside the 373dp cover
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 373 of 373dp column
shot: t_6_unfolded_split_0_cover.jpg
layout: {"art":[1866,138,2789,1061],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":true,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### PASS · transitions · 6. unfolded: split · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_6_unfolded_split_1_lyrics.jpg
layout: {"art":[1935,124,2094,282],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":false,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 6. unfolded: full · cover
```
ok plateau 544dp, floating 8dp inside the 560dp cover
info mirror strength 0.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 560 of 750dp column
shot: t_6_unfolded_full_0_cover.jpg
layout: {"art":[235,94,1621,1480],"column":[0,0,1856,2160],"plateau":[254,1434,1600,1911],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":0,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0.6,"around":5.1,"mirror":true,"line":false,"gapRows":0},"bottom":{"skipped":"covered by the plateau"}}}
```

### FAIL · transitions · 6. unfolded: full · lyrics
```
ok plateau 359dp, floating 8dp inside the 375dp cover
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height)
info cover 375 of 750dp column
shot: t_6_unfolded_full_1_lyrics.jpg
layout: {"art":[0,163,928,1091],"column":[0,0,1856,2160],"plateau":[19,1402,907,1926],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 7. split screen
```
window now 750x434dp split
frames before 3666 / 53495 (6.9%), after 3704 / 54513 (6.8%)
10:30:47.431 window 960x391 -> 391x960dp same activity #2
10:30:47.606   first frame at the new size after 175 ms
10:31:00.275 window 391x960 -> 750x873dp same activity #2
10:31:00.442   first frame at the new size after 167 ms
10:31:23.414 window 750x873 -> 750x434dp (split screen) same activity #2
10:31:23.555   first frame at the new size after 142 ms
```

### INFO · transitions · 7. split screen: pages
```
shot: t_7_split_screen_pages.jpg
```

### WARN · transitions · 7. split screen: bottom bar
```
WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right)
ok largest move in one frame 14dp over 87 frames
info music bar 387–740dp → 387–740dp
before: {"pill":[25,865,898,1028],"circle":[],"mini":[958,865,1831,1028],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,939,898,1102],"circle":[],"mini":[958,939,1831,1102],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 7. split screen: player · cover
```
info half-screen preview: plateau 373dp in the right column, cover 295dp (rule's exception)
info mirror strength 1.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 295 of 375dp column
shot: t_7_split_screen_0_cover.jpg
layout: {"art":[5,94,736,825],"column":[0,0,1856,1073],"plateau":[852,375,1776,870],"plateauShown":true,"strip":[852,889,1776,1022],"stripShown":true,"previewStrip":[853,890,1777,1024],"half":742.4000244140625,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":26.2,"around":4.7,"mirror":true,"line":true,"gapRows":0},"bottom":{"across":110,"around":5.9,"mirror":true,"line":true,"gapRows":0}}}
```

### FAIL · transitions · 7. split screen: player · lyrics
```
FAIL plateau 252dp but cover 295dp wide
ok mirror on (1.00)
info badge "AAC 256kbps" hidden
ok strip stays where the preview put it
info cover 295 of 375dp column
shot: t_7_split_screen_1_lyrics.jpg
layout: {"art":[5,94,736,825],"column":[0,0,1856,1073],"plateau":[59,889,682,1022],"plateauShown":true,"strip":[852,889,1776,1022],"stripShown":true,"previewStrip":[853,890,1777,1024],"half":742.4000244140625,"badgeShown":false,"badgeText":"AAC 256kbps","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":true,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 8. whole screen
```
window now 750x873dp
frames before 3753 / 55029 (6.8%), after 3777 / 55947 (6.8%)
10:31:00.275 window 391x960 -> 750x873dp same activity #2
10:31:00.442   first frame at the new size after 167 ms
10:31:23.414 window 750x873 -> 750x434dp (split screen) same activity #2
10:31:23.555   first frame at the new size after 142 ms
10:31:38.774 window 750x434 -> 750x873dp same activity #2
10:31:38.852   first frame at the new size after 78 ms
```

### INFO · transitions · 8. whole screen: pages
```
shot: t_8_whole_screen_pages.jpg
```

### WARN · transitions · 8. whole screen: bottom bar
```
ok tab bar stayed in place as the split opened
WARN off centre by 188dp to the left: bar 10–363dp in its area 0–750dp (10dp left, 387dp right)
ok largest move in one frame 0dp over 107 frames
info music bar 387–740dp → 387–740dp
before: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
after: {"pill":[25,1952,898,2115],"circle":[],"mini":[958,1952,1831,2115],"area":[0,1856],"tablet":false,"search":0,"density":2.4750001430511475}
```

### PASS · transitions · 8. whole screen: split · cover
```
ok plateau 357dp, floating 8dp inside the 373dp cover
ok mirror on (1.00)
ok badge "AAC 256kbps 44.1kHz"
info cover 373 of 373dp column
shot: t_8_whole_screen_split_0_cover.jpg
layout: {"art":[1866,138,2789,1061],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":true,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{}}
```

### PASS · transitions · 8. whole screen: split · lyrics
```
info plateau not shown
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
info cover is the lyrics header thumbnail (64dp)
shot: t_8_whole_screen_split_1_lyrics.jpg
layout: {"art":[1935,124,2094,282],"column":[933,0,1856,2160],"plateau":[953,1437,1836,1907],"plateauShown":false,"strip":[1187,1947,2533,2110],"stripShown":false,"previewStrip":[1188,1947,2534,2111],"half":1861,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":false,"twoCol":false,"fullBleed":true,"side":true,"stageCard":false,"panel":1,"mode":1,"open":1,"density":2.4750001430511475}
```

### PASS · transitions · 8. whole screen: full · cover
```
ok plateau 544dp, floating 8dp inside the 560dp cover
info mirror strength 0.00 (not checked here)
ok badge "AAC 256kbps 44.1kHz"
info cover 560 of 750dp column
shot: t_8_whole_screen_full_0_cover.jpg
layout: {"art":[235,94,1621,1480],"column":[0,0,1856,2160],"plateau":[254,1434,1600,1911],"plateauShown":true,"strip":[254,1947,1600,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":0,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":0,"mode":0,"open":1,"density":2.4750001430511475,"seam":{"top":{"across":0.6,"around":5.1,"mirror":true,"line":false,"gapRows":0},"bottom":{"skipped":"covered by the plateau"}}}
```

### FAIL · transitions · 8. whole screen: full · lyrics
```
ok plateau 359dp, floating 8dp inside the 375dp cover
ok mirror on (1.00)
info badge "AAC 256kbps 44.1kHz" shown
FAIL strip not in the right column at the preview's height (left 8dp vs middle 375dp, 0dp off in height)
info cover 375 of 750dp column
shot: t_8_whole_screen_full_1_lyrics.jpg
layout: {"art":[0,163,928,1091],"column":[0,0,1856,2160],"plateau":[19,1402,907,1926],"plateauShown":true,"strip":[19,1947,907,2110],"stripShown":true,"previewStrip":[255,1947,1601,2111],"half":928,"badgeShown":true,"badgeText":"AAC 256kbps 44.1kHz","badgeFull":"AAC 256kbps 44.1kHz","reflA":1,"wide":true,"twoCol":false,"fullBleed":false,"side":false,"stageCard":false,"panel":1,"mode":0,"open":1,"density":2.4750001430511475}
```

### INFO · transitions · window changes since the app started
```
09:48:45.125 activity created #1 window 323x792dp
10:05:19.048 window 391x960 -> 750x873dp same activity #1
10:05:19.118   first frame at the new size after 71 ms
10:26:39.780 window 750x873 -> 873x750dp same activity #1
10:26:39.899   first frame at the new size after 119 ms
10:26:40.533 window 873x750 -> 750x873dp same activity #1
10:26:40.657   first frame at the new size after 125 ms
10:26:48.758 window 750x873 -> 873x750dp same activity #1
10:26:48.842   first frame at the new size after 83 ms
10:26:59.920 window 873x750 -> 750x873dp same activity #1
10:27:00.018   first frame at the new size after 97 ms
10:27:03.662 window 750x873 -> 873x750dp same activity #1
10:27:03.851   first frame at the new size after 189 ms
10:27:28.341 window 873x750 -> 750x873dp same activity #1
10:27:28.691   first frame at the new size after 349 ms
10:28:08.103 activity created #2 replacing the previous one window 750x873dp
10:28:25.561 window 750x873 -> 873x750dp same activity #2
10:28:26.704   first frame at the new size after 1143 ms
10:28:56.076 window 873x750 -> 750x873dp same activity #2
10:28:56.658   first frame at the new size after 583 ms
10:29:46.411 window 750x873 -> 873x750dp same activity #2
10:29:46.460   first frame at the new size after 49 ms
10:30:04.701 window 873x750 -> 750x873dp same activity #2
10:30:04.836   first frame at the new size after 136 ms
10:30:22.997 window 750x873 -> 391x960dp same activity #2
10:30:23.221   first frame at the new size after 223 ms
10:30:35.199 window 391x960 -> 960x391dp same activity #2
10:30:35.357   first frame at the new size after 159 ms
10:30:47.431 window 960x391 -> 391x960dp same activity #2
10:30:47.606   first frame at the new size after 175 ms
10:31:00.275 window 391x960 -> 750x873dp same activity #2
10:31:00.442   first frame at the new size after 167 ms
10:31:23.414 window 750x873 -> 750x434dp (split screen) same activity #2
10:31:23.555   first frame at the new size after 142 ms
10:31:38.774 window 750x434 -> 750x873dp same activity #2
10:31:38.852   first frame at the new size after 78 ms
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

### PASS · playback · plays since the app started
```
09:51:57 song started · Spotify Connect (no device) · kept playing, sound on
10:06:05 song started · Spotify in-app player · kept playing, sound on
```

### FAIL · battery · CPU while in the background
```
all background stretches since the app started: 28 min, CPU 289.3 s (17.07% of one core)
battery 97%, charging false, playing true, video lyrics need charging true
last stretch: 1 min, CPU 83382 ms
threads that used most:
  siren-blur 61580 ms
  siren-mirror-di 6800 ms
  ThreadPoolSingl 3790 ms
  MediaCodec_loop 2980 ms
  HeapTaskDaemon 2950 ms
  b.ihaival.siren 1880 ms
  ThreadPoolServi 900 ms
  HwBinder:16830_ 830 ms
```

### WARN · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, plan: premium, streaming scope: true
waiting: 366 min (, daily quota true)
web player fallback: on, usable true
API today: 566 sent, browsing 376 / budget 1500, held back by the budget this run 0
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
fresh from cache 100, old answers standing in 18, sent 4, 429 answers 0, web player answers 14 (failed 0)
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
Vaundy - 花占い
source: Namuwiki · Web · NetEase, 61 lines, synced true, translated lines 61, page https://m.blog.naver.com/milkis005/224423852083
[namuwiki] asked again: Namuwiki's translation replaced the saved one
花占い(Vaundy): HTTP 404
花占い: article found, 60 translated lines, 0 plain lines
  section 196 lines: 70 foreign, 126 Korean, translated layout
[web] asked: used (55 translated lines, m.blog.naver.com)
search: Google no result
m.blog.naver.com: 62 lines with a translation
[video ocr] not asked: waits for Wi-Fi (a video is downloaded)
```

### PASS · lyrics · provider: NetEase Cloud Music
```
Vaundy - 花占い: found: 68 lines synced, 0 translated (1106 ms)
IU - 밤편지: found: 31 lines synced, 0 translated (1247 ms)
YOASOBI - アイドル: found: 83 lines synced, 0 translated (1184 ms)
Ed Sheeran - Shape of You: found: 116 lines synced, 0 translated (1497 ms)
```

### PASS · lyrics · provider: LRCLIB
```
Vaundy - 花占い: found: 51 lines synced, 0 translated (1127 ms)
IU - 밤편지: found: 27 lines synced, 0 translated (1130 ms)
YOASOBI - アイドル: found: 151 lines synced, 0 translated (1404 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (1513 ms)
```

### PASS · lyrics · provider: QQ Music
```
Vaundy - 花占い: found: 59 lines synced, 0 translated (692 ms)
IU - 밤편지: found: 31 lines synced, 0 translated (697 ms)
YOASOBI - アイドル: found: 79 lines synced, 0 translated (1197 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (1106 ms)
```

### PASS · lyrics · provider: Kugou Lyrics
```
Vaundy - 花占い: found: 59 lines synced, 0 translated (1262 ms)
IU - 밤편지: none (399 ms)
YOASOBI - アイドル: none (397 ms)
Ed Sheeran - Shape of You: found: 92 lines synced, 0 translated (706 ms)
```

### PASS · lyrics · provider: 웹 검색
```
Vaundy - 花占い: found: 62 lines, 62 translated (6078 ms)
IU - 밤편지: none (26586 ms)
YOASOBI - アイドル: found: 77 lines, 77 translated (15137 ms)
Ed Sheeran - Shape of You: found: 59 lines, 59 translated (19781 ms)
```

### PASS · lyrics · provider: 벅스
```
Vaundy - 花占い: none (1644 ms)
IU - 밤편지: found: 23 lines synced, 0 translated (1964 ms)
YOASOBI - アイドル: found: 73 lines synced, 50 translated (1864 ms)
Ed Sheeran - Shape of You: found: 95 lines synced, 0 translated (3883 ms)
```

### WARN · lyrics · provider: YouTube
```
Vaundy - 花占い: none (2681 ms)
    asked: nothing usable found
    花占い / Vaundy：MUSIC VIDEO: no original-language captions by the uploader (OK, tracks: ja(auto))
    花占い (DOME TOUR 2026 "SILENCE"): no original-language captions by the uploader (OK, tracks: none)
IU - 밤편지: none (2519 ms)
    asked: nothing usable found
    Through the Night (밤편지): no original-language captions by the uploader (OK, tracks: none)
    [IU] Through the Night(밤편지) Concert Live Clip (@ 2017 Tour ‘Palette’): no original-language captions by the uploader (OK, tracks: none)
YOASOBI - アイドル: none (1004 ms)
    asked: nothing usable found
    search: no official video
Ed Sheeran - Shape of You: none (2783 ms)
    asked: nothing usable found
    Ed Sheeran - Shape Of You [Official Lyric Video]: no original-language captions by the uploader (OK, tracks: en(auto))
    Ed Sheeran - Shape of You (Official Music Video): captions empty (en, json3 HTTP 200 0 bytes, xml HTTP 200 0 bytes, asks for a proof token)
```

### PASS · lyrics · provider: Genius
```
Vaundy - 花占い: found: 48 lines, 0 translated (4962 ms)
IU - 밤편지: found: 27 lines, 27 translated (6631 ms)
YOASOBI - アイドル: found: 70 lines, 0 translated (5179 ms)
Ed Sheeran - Shape of You: found: 91 lines, 85 translated (12677 ms)
```

### PASS · lyrics · Namuwiki: Vaundy - 花占い
```
花占い(Vaundy): HTTP 404
花占い: article found, 60 translated lines, 0 plain lines
  section 196 lines: 70 foreign, 126 Korean, translated layout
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
query: Vaundy 花占い 가사 번역
google: 0 links (4860 ms, 0 links (page "Vaundy 花占い 가사 번역 - Google 검색" · www.google.com/search · 78 links on it, 76 in results; some: /?ictx=2&sa=X&ved=2ahUKEwiWvNOljLaYAxVHnq8BHeHRASwQPXoECAYQAA | https://accounts.google.com/ServiceLogin?hl=ko&passive=true&continue=h | /goto?url=CAES_gUBxCJF11ck1Kw4q9psQ5nV9fmSnN9WTN9Yguva_I4n_wPmYRhrjBFB | /search?q=Vaundy+%E8%8A%B1%E5%8D%A0%E3%81%84+%EA%B0%80%EC%82%AC+%EB%B2 | /search?sca_esv=3852528dd95a901f&hl=ko&sxsrf=AKL5yDj-ma460PUmutVAfaKuN | https://maps.google.com/maps?sca_esv=3852528dd95a901f&hl=ko&output=sea | /finance?sca_esv=3852528dd95a901f&hl=ko&output=search&q=Vaundy+%E8%8A% | https://www.google.com/advanced_search?hl=ko&num=10&q=Vaundy+%E8%8A%B1))
```

### PASS · web · search: naver
```
query: Vaundy 花占い 가사 번역
naver: 30 links (599 ms, HTTP 200)
  https://m.blog.naver.com/milkis005/224423852083
  https://m.blog.naver.com/zerg1105/224415444925
  https://m.blog.naver.com/rosa_de_azul/224209162348
  https://m.blog.naver.com/yyomunni/223897080367
  https://m.blog.naver.com/sun-rise-/223911136992
  https://m.blog.naver.com/praise4862/224215229151
  https://m.blog.naver.com/colin_dg/223608984495
  https://m.blog.naver.com/melonsodadaisuki/224409212880
```

### PASS · web · search: daum
```
query: Vaundy 花占い 가사 번역
daum: 15 links (658 ms, HTTP 200)
  https://blog.naver.com/milkis005/224423852083
  https://blog.naver.com/zerg1105/224415444925
  https://blog.naver.com/rosa_de_azul/224209162348
  https://myblog2ni.tistory.com/1165
  https://blog.naver.com/sujeong_9651/224390646470
  https://jseollem.tistory.com/7
  https://blog.naver.com/yyomunni/223897080367
  https://blog.naver.com/gomsal_/224346547032
```

### PASS · web · search: ddg
```
query: Vaundy 花占い 가사 번역
ddg: 10 links (1561 ms, HTTP 200)
  https://blog.naver.com/PostView.naver?blogId=lemonhi_hi&logNo=223312770872
  https://blog.naver.com/milkis005/224423852083
  https://www.tentaku.kr/2026/09/by-vaundy_0780639744.html
  https://hanbonnyang.com/lyrics/vaundy/hanauranai/
  https://m.blog.naver.com/sien0115/222695470940
  https://www.yure.me/translation/vaundy-hanauranai
  https://m.blog.naver.com/toriaezu_/223518678761
  https://lyricbot.tistory.com/158
```

### PASS · web · search: bing
```
query: Vaundy 花占い 가사 번역
bing: 5 links (404 ms, HTTP 200)
  https://namu.wiki/w/Vaundy
  https://vaundy.jp/?lang=ko
  https://www.youtube.com/channel/UC1FQWQ3y3-e8l1pCtWhJt5A
  https://vaundy.jp/
  https://en.wikipedia.org/wiki/Vaundy
```

### PASS · web · search: namu
```
query: 花占い Vaundy
search: Google no result
namu: 31 links (5460 ms)
  https://namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  https://namu.wiki/w/%E8%8A%B1%E5%8D%A0%E3%81%84
  https://namu.wiki/w/Vaundy/%EB%94%94%EC%8A%A4%EC%BD%94%EA%B7%B8%EB%9E%98%ED%94%BC
  https://namu.wiki/w/Vaundy/%EB%85%B8%EB%9E%98%EB%B0%A9%20%EC%88%98%EB%A1%9D%20%EB%AA%A9%EB%A1%9D
  https://namu.wiki/w/replica
  https://namu.wiki/w/%ED%95%98%EB%82%98%EC%BD%94%20%EB%82%98%EB%82%98/%EB%85%B8%EB%9E%98%EB%B0%A9
  https://namu.wiki/w/%EB%B6%84%EB%A5%98:Vaundy/%EC%9D%8C%EC%95%85
  https://namu.wiki/w/1%E3%83%AA%E3%83%83%E3%82%BF%E3%83%BC%E5%88%86%E3%81%AE%E6%84%9B%E3%82%92%E3%81%93%E3%82%81%E3%81%A6
```

### PASS · web · pages the lyrics search reads (now playing)
```
■ google: 0 links (4846 ms, 0 links (page "Vaundy 花占い 가사 번역 - Google 검색" · www.google.com/search · 82 links on it, 80 in results; some: /?ictx=2&sa=X&ved=2ahUKEwjm1pCsjLaYAxXVjq8BHYHuAfEQPXoECAYQAA | https://accounts.google.com/ServiceLogin?hl=ko&passive=true&continue=h | /goto?url=CAES_gUBxCJF10NZmGz4k2p83s3WNox7sIw-0JPR_PMIc_IoE7IlAhRO3GAv | /search?q=Vaundy+%E8%8A%B1%E5%8D%A0%E3%81%84+%EA%B0%80%EC%82%AC+%EB%B2 | /search?sca_esv=3852528dd95a901f&hl=ko&sxsrf=AKL5yDjmdV9NeKvWsSQVx8GTr | https://maps.google.com/maps?sca_esv=3852528dd95a901f&hl=ko&output=sea | /finance?sca_esv=3852528dd95a901f&hl=ko&output=search&q=Vaundy+%E8%8A% | https://www.google.com/advanced_search?hl=ko&num=10&q=Vaundy+%E8%8A%B1))
■ naver: 30 links (199 ms, HTTP 200)
  1. https://m.blog.naver.com/milkis005/224423852083
  2. https://m.blog.naver.com/zerg1105/224415444925
  3. https://m.blog.naver.com/rosa_de_azul/224209162348
  4. https://m.blog.naver.com/yyomunni/223897080367
  5. https://m.blog.naver.com/sun-rise-/223911136992
  6. https://m.blog.naver.com/praise4862/224215229151
■ daum: 15 links (876 ms, HTTP 200)
  1. https://blog.naver.com/milkis005/224423852083
  2. https://blog.naver.com/zerg1105/224415444925
  3. https://blog.naver.com/rosa_de_azul/224209162348
  4. https://myblog2ni.tistory.com/1165
  5. https://blog.naver.com/sujeong_9651/224390646470
  6. https://jseollem.tistory.com/7
■ ddg: 10 links (1354 ms, HTTP 200)
  1. https://blog.naver.com/PostView.naver?blogId=lemonhi_hi&logNo=223312770872
  2. https://blog.naver.com/milkis005/224423852083
  3. https://www.tentaku.kr/2026/09/by-vaundy_0780639744.html
  4. https://hanbonnyang.com/lyrics/vaundy/hanauranai/
  5. https://m.blog.naver.com/sien0115/222695470940
  6. https://www.yure.me/translation/vaundy-hanauranai
■ bing: 5 links (413 ms, HTTP 200)
  1. https://namu.wiki/w/Vaundy
  2. https://vaundy.jp/?lang=ko
  3. https://www.youtube.com/channel/UC1FQWQ3y3-e8l1pCtWhJt5A
  4. https://vaundy.jp/
  5. https://en.wikipedia.org/wiki/Vaundy
■ search: Google no result
  namu: 31 links (7840 ms)
  1. https://namu.wiki/w/%EB%82%98%EB%AC%B4%EC%9C%84%ED%82%A4:%EB%8C%80%EB%AC%B8
  2. https://namu.wiki/w/%E8%8A%B1%E5%8D%A0%E3%81%84
  3. https://namu.wiki/w/Vaundy/%EB%94%94%EC%8A%A4%EC%BD%94%EA%B7%B8%EB%9E%98%ED%94%BC
  4. https://namu.wiki/w/Vaundy/%EB%85%B8%EB%9E%98%EB%B0%A9%20%EC%88%98%EB%A1%9D%20%EB%AA%A9%EB%A1%9D
  5. https://namu.wiki/w/replica
  6. https://namu.wiki/w/%ED%95%98%EB%82%98%EC%BD%94%20%EB%82%98%EB%82%98/%EB%85%B8%EB%9E%98%EB%B0%A9
■ Namuwiki articles found: 花占い
■ pages the lyrics search reads: 5
  https://m.blog.naver.com/milkis005/224423852083 → 62 lines with a translation (C/2022YH)
  https://m.blog.naver.com/zerg1105/224415444925 → 50 lines with a translation (슬기로운덕후생활)
  https://m.blog.naver.com/rosa_de_azul/224209162348 → 57 lines with a translation (쥰주의보)
  https://m.blog.naver.com/yyomunni/223897080367 → 48 lines with a translation (C)
  https://m.blog.naver.com/sun-rise-/223911136992 → 51 lines with a translation (ღ너의 바다는ღ)
search: Google no result
web search: not named after the song, left out: replica, 하나코 나나/노래방, 1リッター分の愛をこめて, Bye by me
search: Google no result
```

### PASS · video · lyric video OCR: models
```
on the device, loaded in 408 ms
```

### PASS · video · lyric video OCR: read a test line
```
"너의 목소리가 들려" (wanted "너의 목소리가 들려", 100% alike, 413 ms)
```

### PASS · video · lyric video OCR: video decoders
```
c2.qti.avc.decoder, OMX.qcom.video.decoder.avc, c2.qti.avc.decoder.low_latency, OMX.qcom.video.decoder.avc.low_latency, c2.qti.vp9.decoder, OMX.qcom.video.decoder.vp9, c2.qti.vp9.decoder.low_latency, OMX.qcom.video.decoder.vp9.low_latency, c2.android.avc.decoder, OMX.google.h264.decoder, c2.android.vp9.decoder, OMX.google.vp9.decoder
```

### PASS · video · lyric video OCR: YouTube search
```
"Vaundy 花占い 가사 번역": 18 videos, 9 lyric videos (983 ms)
  천 년 뒤에도 우리는 함께일까?🌻: VAUNDY - 꽃점(花占い) [가사/발음/한글 자막] (210 s)
  VAUNDY - 꽃점(花占い) [가사/발음/해석] (210 s)
  Vaundy(바운디) - 花占い(꽃점) at ASIA ARENA TOUR 2026 "HORO" IN SEOUL【가사 / 발음 / 해석】 (210 s)
```

### PASS · video · lyric video OCR: video stream
```
천 년 뒤에도 우리는 함께일까?🌻: VAUNDY - 꽃점(花占い) [가사/발음/한글 자막]
ANDROID_VR 1.65.10 → LOGIN_REQUIRED
ANDROID_VR 1.62.27 → LOGIN_REQUIRED
IOS 20.10.4 → 480p video/mp4 1 MB
```

### FAIL · video · lyric video OCR: watch on YouTube's page
```
0 frames , 0 with Korean lines (40 s)
watching: no frame in 40 s
```

### FAIL · video · lyric video OCR: video download
```
HTTP 403, 0 KB in 135 ms (0 Mbit/s)
```

### INFO · frames · frame timing (jank)
```
Siren frame report 0.11.0 SM-F956N refresh=120Hz over 2860s
frames=61801 janky=4017 (6.5%) listenerDropped=6 avgDeadline=28.1ms
total ms histogram: 0-8=3466 8-12=15422 12-17=23975 17-25=10996 25-33=3488 33-50=2547 50-100=1348 100+=559
janky avg phases ms: delay=19.9 input=0.1 anim=1.4 layout=6.0 draw=4.6 sync=3.5 issue=12.2 swap=0.8 gpu=7.4 total=60.5
sections (all: total ms, calls, avg, max | janky: ms, frames):
  page: 8070.2, 847, 9.5, 118.5 | 13426.5, 768
  np: 32574.8, 17593, 1.9, 212.7 | 10937.6, 1925
  np.bg: 10563.7, 17593, 0.6, 54.0 | 4801.9, 1849
  np.controls: 5928.2, 4680, 1.3, 212.0 | 4612.9, 1343
  lyrics: 26898.7, 21350, 1.3, 208.9 | 4144.0, 965
  np.measure: 2357.0, 1874, 1.3, 19.1 | 2670.8, 1035
  np.bg.art: 6918.2, 17339, 0.4, 30.3 | 2437.8, 1806
  np.bg.moving: 2483.6, 13981, 0.2, 53.9 | 1905.0, 1239
  reflow: 1528.4, 43, 35.5, 186.3 | 1500.8, 39
  api /playlists/{id}: 989.3, 25, 39.6, 100.3 | 989.3, 25
  dock: 4684.1, 7394, 0.6, 6.6 | 894.6, 927
  predraw: 4039.1, 62253, 0.1, 16.2 | 502.2, 3010
  header: 1186.3, 7504, 0.2, 9.2 | 287.6, 909
  np.bg.stage: 594.5, 3713, 0.2, 21.6 | 249.3, 622
  header.title: 381.4, 6655, 0.1, 1.1 | 111.4, 801
  header.pill: 477.2, 6655, 0.1, 8.4 | 103.6, 801
  menu: 572.1, 7059, 0.1, 7.0 | 45.5, 128
  api /artists/{id}: 10.0, 1, 10.0, 10.0 | 10.0, 1
  api /albums/{id}: 9.9, 1, 9.9, 9.9 | 9.9, 1
  header.blur: 78.5, 7504, 0.0, 2.0 | 6.3, 905
  np.glass: 28.5, 413, 0.1, 0.4 | 5.0, 55
  api /me/player/queue: 0.2, 25, 0.0, 0.0 | 0.0, 6
  @pages SettingsPage paused: 0.0, 39, 0.0, 0.0 | 0.0, 0
  @player paused: 0.0, 1374, 0.0, 0.0 | 0.0, 229
  @side DetailPage playing: 0.0, 5146, 0.0, 0.0 | 0.0, 571
  player-move: 0.0, 15, 0.0, 0.0 | 0.0, 13
  @pages DetailPage paused: 0.0, 160, 0.0, 0.0 | 0.0, 5
  @player playing: 0.0, 37646, 0.0, 0.0 | 0.0, 1587
  @pages SelfTestPage playing: 0.0, 257, 0.0, 0.0 | 0.0, 39
  api /me/player: 0.0, 1, 0.0, 0.0 | 0.0, 0
  api /me/library/contains: 0.0, 1, 0.0, 0.0 | 0.0, 0
  @pages LocalListPage paused: 0.0, 209, 0.0, 0.0 | 0.0, 5
  @pages HomePage playing: 0.0, 1037, 0.0, 0.0 | 0.0, 44
  @pages AccountPage paused: 0.0, 116, 0.0, 0.0 | 0.0, 2
  @pages DetailPage playing: 0.0, 327, 0.0, 0.0 | 0.0, 6
  @pages LocalListPage playing: 0.0, 128, 0.0, 0.0 | 0.0, 2
  @pages SettingsPage playing: 0.0, 100, 0.0, 0.0 | 0.0, 9
  @side SelfTestPage playing: 0.0, 9695, 0.0, 0.0 | 0.0, 271
  @pages HomePage paused: 0.0, 4610, 0.0, 0.0 | 0.0, 81
  @side LocalListPage playing: 0.0, 125, 0.0, 0.0 | 0.0, 4
  @side HomePage playing: 0.0, 1284, 0.0, 0.0 | 0.0, 143
janky by scene (frames, ms over deadline):
  @side DetailPage playing+dock+header+header.blur+header.pill+header.title+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+predraw: 262, 8404.5
  (no section): 771, 6623.6
  @side DetailPage playing+dock+header+header.blur+header.pill+header.title+lyrics+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+predraw: 105, 4775.0
  @player playing+lyrics+np+np.bg+np.bg.art+np.bg.stage+np.controls+np.measure+predraw: 238, 3408.1
  @player playing+predraw: 262, 2398.1
  @side SelfTestPage playing+dock+header+header.blur+header.pill+header.title+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+predraw: 70, 2186.8
  @player playing+dock+header+header.blur+header.pill+header.title+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+player-move+predraw: 6, 1969.2
  @player playing+np+np.bg+np.bg.art+np.bg.moving+np.controls+np.measure+page+predraw: 18, 1930.1
  @player playing+lyrics+predraw: 190, 1428.0
  @pages HomePage paused+dock+header+header.blur+header.pill+header.title+page+predraw: 11, 1276.8
  @player playing+np+np.bg+np.bg.art+np.bg.stage+predraw: 139, 1221.1
  @player playing+dock+header+header.blur+np+np.bg+np.bg.art+np.bg.stage+np.controls+np.measure+page+predraw: 2, 1185.0
long main-thread messages (count, total ms, max ms):
  935, 12895.5, 97.1  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.NowPlaying$1
  95, 4147.6, 126.8  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.SelfTestPage$$ExternalSyntheticLambda6
  68, 3145.0, 340.5  (android.app.ActivityThread$H) null
  29, 1427.8, 157.1  (android.view.ViewRootImpl$ViewRootHandler) android.view.View$PerformClick
  18, 1282.0, 536.7  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda20
  22, 912.4, 100.4  (android.os.Handler) com.oneuibook.prism.Spotify$$ExternalSyntheticLambda26
  12, 742.4, 187.2  (android.os.Handler) android.view.PixelCopy$1$$ExternalSyntheticLambda0
  14, 725.7, 140.5  (android.os.Handler) com.oneuibook.prism.SpotifyWeb$Bridge$$ExternalSyntheticLambda3
  34, 610.0, 67.3  (android.os.Handler) android.hardware.display.DisplayManagerGlobal$DisplayListenerDelegate$$ExternalSyntheticLambda0
  27, 583.6, 60.4  (android.os.Handler) com.oneuibook.prism.SelfTest$$ExternalSyntheticLambda45
  24, 535.0, 55.5  (android.os.Handler) com.oneuibook.prism.LocalMusic$PlaybackService$$ExternalSyntheticLambda0
  13, 473.8, 73.1  (android.media.MediaPlayer$EventHandler) null
  25, 438.9, 61.7  (android.os.Handler) com.oneuibook.prism.LyricsGoogle$$ExternalSyntheticLambda3
  31, 397.8, 24.4  (android.media.MediaCodec$EventHandler) null
  9, 375.3, 139.4  (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainActivity$$ExternalSyntheticLambda26
worst frames:
  1231.1ms/1225.0 delay=1114.6 anim=1.6 draw=5.7 sync=2.4 issue=4.5 gpu=7.7 [predraw 0.1] [@player playing 0.0] [np 30.5] [np.controls 0.0] [np.bg 30.4] [np.bg.art 30.3] [np.bg.moving 0.1] [dock 0.6] [header 0.2] [header.pill 0.1] [header.title 0.0] [header.blur 0.0] [page 79.7] [np.measure 2.0]
  1223.8ms/33.3 delay=0.9 anim=1.5 layout=554.3 draw=111.4 sync=425.2 issue=129.9 [np 30.5] [np.controls 0.0] [np.bg 30.4] [np.bg.art 30.3] [np.bg.moving 0.1] [dock 0.6] [header 0.2] [header.pill 0.1] [header.title 0.0] [header.blur 0.0] [page 79.7] [predraw 0.0] [@player playing 0.0] [np.measure 2.0] [player-move 0.0]
  1214.2ms/124.8 delay=301.4 anim=23.5 layout=784.0 draw=39.5 sync=6.3 issue=49.3 gpu=10.2 [np 3.8] [np.bg 3.4] [np.bg.stage 2.3] [dock 1.4] [header 0.2] [header.blur 0.0] [page 35.0] [predraw 0.1] [@player playing 0.0] [np.measure 8.9] [reflow 139.3] [np.controls 0.0] [np.bg.art 0.8] [np.bg.moving 0.0] [header.pill 0.2] [header.title 0.0] | msg 44.9 (android.app.ActivityThread$H) null | msg 139.4 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc | msg 20.6 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.NowPla
  1195.0ms/191.5 delay=668.5 anim=78.2 layout=241.4 draw=126.0 sync=4.4 issue=68.5 swap=0.8 gpu=7.8 [np 7.5] [np.controls 4.1] [np.bg 3.2] [np.bg.art 0.2] [np.bg.stage 3.0] [page 125.2] [predraw 0.2] [@player playing 0.0] [np.measure 0.6] [dock 1.8] [header 0.0] [header.blur 0.0] | msg 536.7 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  1098.1ms/916.6 delay=916.6 anim=60.8 layout=3.1 draw=8.9 sync=35.6 issue=66.3 swap=0.5 gpu=6.3 [page 41.6] [predraw 0.2] [@player playing 0.0] [np 2.8] [np.controls 0.0] [np.bg 2.5] [np.bg.art 0.1] [np.bg.stage 2.3] [dock 0.8] [header 0.0] [header.blur 0.0] [np.measure 8.9] | msg 44.9 (android.app.ActivityThread$H) null
  785.8ms/25.0 delay=775.3 anim=0.9 draw=0.8 sync=1.1 issue=1.6 gpu=5.7
  708.0ms/608.4 delay=656.6 anim=7.3 layout=0.5 draw=14.2 sync=2.0 issue=17.8 gpu=9.1 [np 29.5] [np.bg 22.6] [np.bg.art 19.3] [np.bg.moving 3.1] [page 93.6] [predraw 0.1] [@player playing 0.0] [np.controls 0.0] [np.measure 11.2] | msg 11.4 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis | msg 49.4 (android.app.ActivityThread$H) null
  654.9ms/25.0 delay=53.1 anim=50.0 layout=217.9 draw=112.7 sync=166.9 issue=53.5 [np 17.8] [np.bg 16.9] [np.bg.art 13.8] [np.bg.moving 3.1] [page 92.2] [predraw 0.1] [@player playing 0.0] [np.measure 11.2] | msg 49.4 (android.app.ActivityThread$H) null
  651.3ms/533.5 delay=527.5 anim=67.8 layout=13.4 draw=27.6 sync=2.1 issue=4.7 swap=0.7 gpu=7.7 [np 11.3] [np.bg 3.8] [np.bg.art 0.6] [np.bg.stage 3.1] [page 141.8] [predraw 0.2] [@player playing 0.0] [np.controls 4.1] [np.measure 0.6] | msg 536.7 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  604.8ms/158.5 delay=502.1 anim=10.1 layout=67.6 draw=11.6 sync=3.0 issue=8.0 swap=1.0 gpu=2.5 [dock 1.6] [header 0.5] [header.pill 0.4] [header.title 0.0] [header.blur 0.0] [page 52.7] [predraw 0.2] [@pages HomePage paused 0.0] | msg 193.0 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc | msg 20.3 (android.os.Handler) com.oneuibook.prism.Pages$HomePage$$ExternalSynth | msg 140.5 (android.os.Handler) com.oneuibook.prism.Pages$HomePage$$ExternalSynth | msg 8.9 (android.view.ViewRootImpl$ViewRootHandler) null | msg 88.0 (android.os.Handler) com.oneuibook.prism.Spotify$$ExternalSyntheticLam
  579.7ms/33.3 delay=126.9 anim=28.0 layout=333.7 draw=52.1 sync=8.5 issue=21.1 gpu=9.3 [np 4.5] [np.controls 2.2] [np.bg 1.9] [np.bg.art 1.8] [np.bg.moving 0.1] [page 48.5] [predraw 0.0] [@player playing 0.0] [np.measure 1.1] | msg 117.3 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc | msg 11.9 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis
  534.4ms/458.4 delay=431.2 anim=19.3 layout=5.1 draw=11.1 sync=14.9 issue=43.4 swap=0.7 gpu=9.0 [page 56.9] [predraw 0.1] [@player playing 0.0] [np 3.4] [np.controls 2.2] [np.bg 1.0] [np.bg.art 0.9] [np.bg.moving 0.1] [np.measure 1.1] | msg 117.3 (android.view.ViewRootImpl$ViewRootHandler) com.oneuibook.prism.MainAc
  532.1ms/466.6 delay=494.2 anim=3.8 draw=2.4 sync=8.1 issue=15.9 gpu=6.4 [page 80.6] [predraw 0.3] [@side DetailPage playing 0.0] [np 15.3] [np.controls 0.0] [np.bg 14.9] [np.bg.art 0.0] [np.bg.moving 14.8] [dock 0.7] [header 0.2] [header.pill 0.1] [header.title 0.1] [header.blur 0.0] [np.measure 5.9] | msg 8.2 (android.media.MediaCodec$EventHandler) null | msg 9.9 (android.os.Handler) android.hardware.display.DisplayManagerGlobal$Dis | msg 53.6 (android.app.ActivityThread$H) null
  525.2ms/50.0 delay=60.2 anim=12.5 layout=173.5 draw=98.7 sync=84.5 issue=95.3 [np 17.5] [np.bg 14.9] [np.bg.moving 14.8] [dock 0.7] [header 0.2] [header.pill 0.1] [header.title 0.1] [header.blur 0.0] [page 79.3] [predraw 0.2] [@side DetailPage playing 0.0] [np.measure 5.9] [lyrics 1.6] | msg 53.6 (android.app.ActivityThread$H) null
  503.9ms/458.4 delay=361.1 draw=6.1 sync=4.7 issue=45.1 gpu=4.4 [dock 1.4] [header 0.6] [header.pill 0.2] [header.title 0.3] [header.blur 0.0] [predraw 0.1] [@player playing 0.0] [np 3.6] [np.controls 0.0] [np.bg 3.5] [np.bg.art 3.4] [np.bg.stage 0.1] [page 56.6] [np.measure 3.7]
```
