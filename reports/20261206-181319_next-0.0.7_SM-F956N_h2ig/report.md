# Siren Next self test 0.0.7 · SM-F956N
2026-12-06 18:13:09 GMT+09:00, 7 s

**0 fail · 0 warn · 7 pass · 0 skipped**

| | section | check | result | ms |
|---|---|---|---|---|
| INFO | device | phone and app | 0.0.7 · SM-F956N · Android 17 |  |
| INFO | player | layout now | window 391x960 kind PHONE open=0.0 expand=1.0 lyrics=1.0 sheet=0.0 |  |
| PASS | player | cover and mirror | cover and mirror ready, 15 mirrors kept |  |
| INFO | playback | state and output | this phone, up next 20 |  |
| PASS | spotify | sign-in and request limit | signed in, no wait |  |
| PASS | spotify | Web API answer (/me) | answered | 201 |
| PASS | spotify | player state (/me/player) | answered | 138 |
| PASS | spotify | queue (/me/player/queue) | 20 songs | 275 |
| PASS | lyrics | now playing: what was found | Web · NetEase: 48 lines synced, 44 translated |  |
| PASS | lyrics | providers: the playing song | 4 providers, 32 candidates | 7057 |

## Details

### INFO · device · phone and app
```
app: Siren Next 0.0.7 (code 44, debug)
device: samsung SM-F956N (q6q), Android 17 / API 37, One UI 9.0
WebView: com.google.android.webview 158.0.8127.92
language: ko_KR
window: 391x960dp, density 2.4750001, refresh 120 Hz
battery saver: false
network: Wi-Fi
playing: Vaundy - Gift (SPOTIFY, 242 s, playing)
```

### INFO · player · layout now
```
window 391x960 kind PHONE open=0.0 expand=1.0 lyrics=1.0 sheet=0.0
insets: Insets(top=38.383835, bottom=0.0, gesture=31.91919)
pages: 0.0,0.0,391.1,960.0
pane: 0.0,968.0,391.1,1928.0
cover: 28.0,1018.4,92.0,1082.4
plateau: 8.0,1790.1,383.1,1920.0 compact=1.0
sheet: -52.0,938.4,172.0,1162.4
picture: shots/window.jpg
```

### PASS · player · cover and mirror
```
cover address: yes
cover: 640x640
mirror: built
next two songs' mirrors built: 2
mirrors kept on the phone: 15
```

### INFO · playback · state and output
```
playing: true, position 64 s of 242 s
shuffle false, repeat ALL
output: this phone
from: NONE, up next 20 songs
in-app player (streaming scope): true
```

### PASS · spotify · sign-in and request limit
```
client ID: 5999…2e55
signed in: true, streaming scope: true
waiting: no
```

### PASS · lyrics · now playing: what was found
```
Vaundy - Gift
source: Web · NetEase, 48 lines, synced true, word timing false, translated lines 44, pronunciation true
credit lines: 2, first sung line at 1132 ms, made for a 243 s recording (song 242 s)
linked by hand: no
```

### PASS · lyrics · providers: the playing song
```
Vaundy - Gift
NetEase: 10
LRCLIB: 6
Kugou: 7
Genius: 9
best: NetEase · Vaundy - Gift (243 s, synced null)
```
