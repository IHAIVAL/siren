#!/usr/bin/env bash
# Screenshots of the real app on an emulator at the user's devices' screen sizes (user 2026-12-03, "합성이미지가 아니라
# 그 비율로 에뮬레이터 돌려서 앱 스샷"). One emulator whose panel is large enough for every size below; the screen is set
# to each device's own pixels and density (`wm size` / `wm density`) and turned on its side, the way the app sees those
# devices. The player is driven through CiHooks (CI build only) and every state is taken with `adb screencap`.
# Songs on the device are made here (sine tones with a test-pattern cover); their lyrics are sample lines (CiHooks.seed).
# Usage: run.sh <apk> <out dir>. Output: <out>/<device>_<up|side>/NN_<state>.png, states.tsv, crash log.
set -u
APK="$1"
OUT="$2"
PKG=io.github.ihaival.siren
ACT="$PKG/com.oneuibook.prism.MainActivity"
mkdir -p "$OUT"
exec > >(tee -a "$OUT/trace.txt") 2>&1
ADB=$(command -v adb)
adb() { timeout 60 "$ADB" "$@"; }
ST="$OUT/states.tsv"
: > "$ST"

# name | portrait px | density | label (the user's names for the devices)
PROFILES=(
  "phone|1080x2340|420|폰"
  "fold_ultra_cover|968x2376|420|폴드 울트라 커버"
  "fold_ultra_main|1856x2160|420|폴드 울트라 메인"
  "wide_fold_cover|1248x1972|420|와이드 폴드 커버"
  "wide_fold_main|1848x2448|420|와이드 폴드 메인"
  "tab_s10p|1752x2800|320|탭 S10+"
)

# a CiHooks step; waits for its "done" line and prints the state it logged
ci() {
  local step=$1; shift
  adb logcat -c
  adb shell am start -n "$ACT" -a io.github.ihaival.siren.CI --es do "$step" "$@" > /dev/null 2>&1
  local i line=""
  for i in $(seq 1 40); do
    line=$(adb logcat -d -s SirenCI:I 2>/dev/null | grep -m1 "done $step" | sed 's/.*done //')
    [ -n "$line" ] && break
    sleep 0.25
  done
  echo "$line"
}
shot() {
  adb exec-out screencap -p > "$DIR/$1.png" 2>/dev/null || true; printf '%s\t%s\t%s\n' "$CONF" "$1" "$2" >> "$ST"; echo "  $1: $2"
  # (user 12-03 17:21, "와이드 폴드 커버에서 앨범이 정확히 어느 영역인지 빨간 네모 표기하고 플래토가 많이 가리면 축소 고려"):
  # the same picture with the cover's area in red and how much of it the plateau hides
  if [ "$NAME" = wide_fold_cover ] && [ -s "$DIR/$1.png" ]; then
    local c g
    g=$(ci state)   # (now, after the wait: the step's own line can be mid-animation)
    c=$(echo "$g" | sed -n 's/.*art=\([0-9-]*\),\([0-9-]*\),\([0-9-]*\),\([0-9-]*\).*/\1 \2 \3 \4/p')
    if [ -n "$c" ]; then
      read -r L T R B <<< "$c"
      ffmpeg -loglevel error -y -i "$DIR/$1.png" -vf "drawbox=x=$L:y=$T:w=$((R - L)):h=$((B - T)):color=red@1:t=6" "$DIR/$1_box.png" || true
      printf '%s\t%s\t%s\n' "$CONF" "$1_box" "$(hidden "$g")" >> "$ST"
    fi
  fi
}
# how much of the cover (art=) the plateau (card=) hides, in percent
hidden() {
  echo "$1" | python3 -c '
import re, sys
s = sys.stdin.read()
a = re.search(r"art=(-?\d+),(-?\d+),(-?\d+),(-?\d+)", s); c = re.search(r"card=(-?\d+),(-?\d+),(-?\d+),(-?\d+)", s)
if not a: print("art=?"); sys.exit()
a = [int(x) for x in a.groups()]
area = max(1, (a[2] - a[0]) * (a[3] - a[1]))
h = 0
if c:
    c = [int(x) for x in c.groups()]
    w = max(0, min(a[2], c[2]) - max(a[0], c[0])); t = max(0, min(a[3], c[3]) - max(a[1], c[1]))
    h = round(100 * w * t / area)
print("커버 영역 (%d,%d)-(%d,%d) px, 플래토가 커버의 %d%%를 가림" % (a[0], a[1], a[2], a[3], h))'
}
# (user 12-03 17:21, "탭 가로로는 1 1 1 분할 안 보여주고"): the tablet's full window with one pane (cover 4 : pane 6) and two
# (a third each), opened with the buttons the way a finger does
panes() {   # (U1 thread 12-03: "pick" presses a pane's button as the app does; the emulator needs ~3.5 s per change)
  local s
  s=$(ci panel --ei p 1); sleep 3.5; shot "${1}1_pane1_lyrics" "$s"
  s=$(ci pick --ei p 2); sleep 3.5; shot "${1}2_panes_lyrics_queue" "$s"
  s=$(ci pick --ei p 3); sleep 3.5; shot "${1}3_panes_lyrics_info" "$s"
  s=$(ci pick --ei p 1); sleep 3.5; shot "${1}4_pane1_info" "$s"
  s=$(ci pick --ei p 2); sleep 3.5; shot "${1}5_panes_info_queue" "$s"
  ci panel --ei p 0 > /dev/null; sleep 3
}
screen() {   # $1 WxH (portrait), $2 density, $3 rotation (0 upright, 1 on its side)
  adb shell settings put system accelerometer_rotation 0
  adb shell wm size "$1"
  adb shell wm density "$2"
  adb shell settings put system user_rotation "$3"
}

adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb install -r -g "$APK" > /dev/null || { echo "install failed"; exit 1; }
# the build on the emulator (user 12-03 17:21, "에뮬 버전 이상한 거 같은데"): shown on the pictures' page
adb shell dumpsys package "$PKG" | grep -m1 -o 'versionName=[^ ]*' | tee "$OUT/version.txt"
for p in READ_MEDIA_AUDIO POST_NOTIFICATIONS BLUETOOTH_CONNECT; do adb shell pm grant "$PKG" "android.permission.$p" 2>/dev/null; done
# the app in Korean, as on the user's phones (Sing's pronunciation line is offered in a Korean app)
adb shell cmd locale set-app-locales "$PKG" --locales ko-KR 2>/dev/null || true

# songs on the device
mkdir -p /tmp/music
ffmpeg -loglevel error -y -f lavfi -i "testsrc2=size=640x640:duration=1:rate=1" -frames:v 1 /tmp/music/cover.png
for i in 1 2 3 4 5 6; do
  cp /tmp/music/cover.png "/tmp/music/cover$i.png"
  # (songchange: each song its own colours, so a song change shows whose mirror is under the cover)
  ALB="Glass Rain Over The Quiet City"
  # (songchange: each song its own colours and its own album, as the cover comes from the album; run 6 showed
  # Song 02 under Song 01's picture)
  [ "${3:-}" = songchange ] && ffmpeg -loglevel error -y -i /tmp/music/cover.png -vf "hue=h=$((60 * i)):s=1.2" "/tmp/music/cover$i.png" && ALB="Glass Rain $i"
  ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$((220 * i)):duration=200" -i "/tmp/music/cover$i.png" \
    -map 0 -map 1 -c:a libmp3lame -b:a 128k -c:v mjpeg -id3v2_version 3 -disposition:v attached_pic \
    -metadata title="Song 0$i" -metadata artist="Prism Band" -metadata album="$ALB" -metadata track="$i" \
    "/tmp/music/song$i.mp3"
done
adb shell mkdir -p /sdcard/Music/Siren
adb push /tmp/music/song*.mp3 /sdcard/Music/Siren/ > /dev/null
for i in 1 2 3 4 5 6; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Music/Siren/song$i.mp3" > /dev/null 2>&1; done
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary > /dev/null 2>&1 || true
sleep 8
echo "songs in MediaStore: $(adb shell content query --uri content://media/external/audio/media --projection title 2>/dev/null | grep -c 'Song 0')"

# the device library as the source, the first-run tour seen
adb shell am force-stop "$PKG"
{ echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>"; echo "<map>"
  echo '<string name="source">local</string>'; echo '<boolean name="tour_seen_v1" value="true" />'; echo "</map>"; } > /tmp/prism.xml
adb push /tmp/prism.xml /data/local/tmp/prism.xml > /dev/null
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/prism.xml shared_prefs/prism.xml'"
adb logcat -b crash -c

screen 1080x2340 420 0
adb shell am start -W -n "$ACT" > /dev/null 2>&1
sleep 10
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
echo "seed: $(ci seed)"
sleep 4

# (user 12-03 14:31, a recording, "가사 고정은 개뿔": the split's player widening to the whole window and back with the lyrics
# open, recorded and traced frame by frame; usage: run.sh <apk> <out> drag)
if [ "${3:-}" = drag ]; then
  # a recording of one change: $1 name, the rest the command that makes it
  rec() {
    local name=$1; shift
    adb logcat -c
    adb shell rm -f /sdcard/rec.mp4
    ( timeout 20 "$ADB" shell screenrecord --size "$RSIZE" --bit-rate 12000000 --time-limit 7 /sdcard/rec.mp4 ) &
    local rp=$!
    sleep 1.5
    adb shell am start -n "$ACT" -a io.github.ihaival.siren.CI --es do trace --ei p 4500 > /dev/null 2>&1
    sleep 0.6
    "$@"
    wait $rp
    sleep 1
    adb pull /sdcard/rec.mp4 "$DIR/$name.mp4" > /dev/null 2>&1
    adb logcat -d -s SirenCI:I > "$DIR/$name.trace.txt" 2>/dev/null
    echo "  $name: $(grep -c 'frame t=' "$DIR/$name.trace.txt") frames traced, $(stat -c %s "$DIR/$name.mp4" 2>/dev/null) bytes"
  }
  cistep() { adb shell am start -n "$ACT" -a io.github.ihaival.siren.CI --es do "$1" > /dev/null 2>&1; sleep 4; }
  handle() { ci where | sed -n 's/.*handle=\([0-9-]*\),\([0-9-]*\).*/\1 \2/p'; }
  for prof in "fold_ultra_main|1856x2160|420|폴드 울트라 메인|928x1080" "wide_fold_main|1848x2448|420|와이드 폴드 메인|924x1224"; do
    IFS='|' read -r NAME SIZE DPI LABEL RSIZE <<< "$prof"
    CONF="${NAME}_up"; DIR="$OUT/$CONF"; mkdir -p "$DIR"
    echo "=== drag $CONF ($LABEL)"
    screen "$SIZE" "$DPI" 0
    sleep 6
    adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
    ci close > /dev/null; sleep 2
    echo "  open: $(ci open)"; sleep 3
    echo "  lyrics: $(ci panel --ei p 1)"; sleep 3
    read -r HX HY <<< "$(handle)"; echo "  handle at $HX,$HY"
    adb exec-out screencap -p > "$DIR/a0_split.png"
    # 1. the handle dragged to the window's left edge and let go there
    rec a1_expand_drag adb shell input swipe "$HX" "$HY" 30 "$HY" 1400
    sleep 2; adb exec-out screencap -p > "$DIR/a1_full.png"
    # 2. the parked handle dragged back out to the middle and let go
    read -r PX PY <<< "$(handle)"; echo "  parked handle at $PX,$PY"
    W=${SIZE%x*}
    rec a2_collapse_drag adb shell input swipe "$PX" "$PY" "$((W / 2))" "$PY" 1200
    sleep 2; adb exec-out screencap -p > "$DIR/a2_split.png"
    # 3. and 4. the same changes from the buttons (no finger)
    rec a3_expand_button cistep expand
    sleep 2
    rec a4_collapse_button cistep collapse
    sleep 2
    ci close > /dev/null
  done
  adb logcat -b crash -d > "$OUT/crash.txt" 2>/dev/null
  echo "crash lines: $(grep -c "$PKG" "$OUT/crash.txt" || true)"
  exit 0
fi

# (U1 thread 12-03, after the user's recording at 18:55): a song change recorded frame by frame on the phone and the
# 폴드 울트라 cover, the mirror cache cleared first so every mirror is built cold: (1) ⏭, (2) a swipe across the cover.
# usage: run.sh <apk> <out> songchange
if [ "${3:-}" = songchange ]; then
  cold() {   # the mirrors on disk gone and the app started again (nothing kept in memory), playing from the first song
    adb shell am force-stop "$PKG"
    adb shell "run-as $PKG rm -rf cache/mirrors_v1"
    adb shell am start -W -n "$ACT" > /dev/null 2>&1
    sleep 6
    adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
    echo "  seed: $(ci seed)"; sleep 3
    echo "  open: $(ci open)"; sleep 8   # (run 3: ⏭ sent 4 s after opening waited 4 s for the UI thread)
  }
  srec() {   # $1 name, the rest the command that changes the song; 12 s from about 1 s before it
    local name=$1; shift
    adb shell rm -f /sdcard/rec.mp4
    # (run 5: each ci round trip takes ~4 s on this emulator, so the state is read before the recording starts and
    # nothing inside it waits on one)
    local st0; st0=$(ci state); ST0=$st0
    ( timeout 25 "$ADB" shell screenrecord --size "$RSIZE" --bit-rate 16000000 --time-limit 15 /sdcard/rec.mp4 ) &
    local rp=$!
    # the log streamed to a file the whole time (ci's own "logcat -c" would empty the buffer under a later dump)
    ( timeout 25 "$ADB" logcat -v time > "$DIR/$name.log" 2>/dev/null ) &
    local lp=$!
    sleep 0.6
    adb shell log -t SirenCI "mark $name"   # (the change starts here: the mirror builds' lines are timed from it)
    "$@"
    wait $rp
    sleep 1
    kill $lp 2>/dev/null
    adb pull /sdcard/rec.mp4 "$DIR/$name.mp4" > /dev/null 2>&1
    adb exec-out screencap -p > "$DIR/$name.after.png"
    echo "  $name: $(stat -c %s "$DIR/$name.mp4" 2>/dev/null) bytes, now $(ci state)"
    grep -E "SirenCI.*mark|SirenMirror" "$DIR/$name.log" | head -30
    timing "$DIR/$name.mp4" "$st0" > "$DIR/$name.timing.txt"; cat "$DIR/$name.timing.txt"
  }
  # (U1 thread 12-03: how long from the change to the new cover on screen, and what is under it meanwhile) the
  # recording's frames at 20 a second: the cover's mean colour and 8 samples across the strip under it (art= to card=)
  timing() {
    local L T R B CT
    read -r L T R B <<< "$(echo "$2" | sed -n 's/.*art=\([0-9-]*\),\([0-9-]*\),\([0-9-]*\),\([0-9-]*\).*/\1 \2 \3 \4/p')"
    CT=$(echo "$2" | sed -n 's/.*card=[0-9-]*,\([0-9-]*\),.*/\1/p')
    [ -n "${L:-}" ] && [ -n "${CT:-}" ] || { echo "no art/card in: $2"; return; }
    local k=2   # recordings are at half size
    local cw=$(((R - L) / k)) ch=$(((B - T) / k / 3)) cx=$((L / k)) cy=$((T / k + (B - T) / k / 3))
    local mh=$(((CT - B) / k)) my=$((B / k))
    [ "$mh" -gt 4 ] || mh=4
    ffmpeg -loglevel error -i "$1" -vf "fps=20,crop=$cw:$ch:$cx:$cy,scale=8:1" -f rawvideo -pix_fmt rgb24 - > /tmp/c.raw
    ffmpeg -loglevel error -i "$1" -vf "fps=20,crop=$cw:$mh:$cx:$my,scale=8:1" -f rawvideo -pix_fmt rgb24 - > /tmp/m.raw
    python3 - /tmp/c.raw /tmp/m.raw <<'PY'
import sys
c = open(sys.argv[1], "rb").read(); m = open(sys.argv[2], "rb").read()
n = min(len(c) // 24, len(m) // 24)
first = None
px = lambda b, i: [tuple(b[i * 24 + j * 3:i * 24 + j * 3 + 3]) for j in range(8)]
c0 = px(c, 0)
print("frame  t(s)  | cover, 8 samples across its middle            | under the cover, 8 samples (spread small = one flat block)")
for i in range(n):
    cs = px(c, i); ms = px(m, i)
    spread = max(max(p[q] for p in ms) - min(p[q] for p in ms) for q in range(3))
    moved = sum(sum(abs(a[q] - b[q]) for q in range(3)) for a, b in zip(cs, c0)) / 8
    if i > 0 and first is None and moved > 60:
        first = i
    print("%3d  %5.2f  | %s | %s  spread %d" % (i, i / 20, " ".join("%02x%02x%02x" % p for p in cs), " ".join("%02x%02x%02x" % p for p in ms), spread))
print("new cover first seen: frame %s (%s s into the recording; the change was sent about 1 s in, see the mark line in the log)" % (first, "-" if first is None else "%.2f" % (first / 20)))
PY
  }
  # a quick finger across the cover (run 1: input swipe over 260 ms left the song as it was); if the song stays,
  # the same move again as single touch events
  swipe_cover() {   # (run 3: input swipe never changed the song, the same move as single touch events did)
    local d=$((($1 - $2) / 6))
    adb shell log -t SirenCI "swipe $1 -> $2 at $3"
    adb shell "input motionevent DOWN $1 $3; for k in 1 2 3 4 5 6; do input motionevent MOVE \$(($1 - $d * k)) $3; done; input motionevent UP $2 $3"
  }
  # a finger on the plateau's ⏭ (runs 3-4: the CI intent reached the app 4-7 s late, after the recording)
  tap_next() {
    local x y
    read -r CL CT CR CB <<< "$(echo "$ST0" | sed -n 's/.*card=\([0-9-]*\),\([0-9-]*\),\([0-9-]*\),\([0-9-]*\).*/\1 \2 \3 \4/p')"
    x=$((CL + (CR - CL) * 735 / 1000)); y=$((CT + (CB - CT) * 818 / 1000))
    adb shell log -t SirenCI "tap next $x,$y"
    adb shell "input motionevent DOWN $x $y; input motionevent UP $x $y"
  }
  for prof in "phone|1080x2340|420|폰|540x1170" "fold_ultra_cover|968x2376|420|폴드 울트라 커버|484x1188"; do
    IFS='|' read -r NAME SIZE DPI LABEL RSIZE <<< "$prof"
    CONF="${NAME}_up"; DIR="$OUT/$CONF"; mkdir -p "$DIR"
    echo "=== songchange $CONF ($LABEL)"
    screen "$SIZE" "$DPI" 0
    sleep 4
    cold
    srec s1_next tap_next
    cold
    st=$(ci state); echo "  before swipe: $st"
    read -r L T R B <<< "$(echo "$st" | sed -n 's/.*art=\([0-9-]*\),\([0-9-]*\),\([0-9-]*\),\([0-9-]*\).*/\1 \2 \3 \4/p')"
    W=${SIZE%x*}
    [ -n "${L:-}" ] || { L=0; T=300; R=$W; B=$((300 + W)); }
    Y=$(((T + B) / 2)); X1=$((L + (R - L) * 4 / 5)); X2=$((L + (R - L) / 5))
    echo "  swipe $X1,$Y -> $X2,$Y"
    srec s2_swipe swipe_cover "$X1" "$X2" "$Y"
  done
  adb logcat -b crash -d > "$OUT/crash.txt" 2>/dev/null
  echo "crash lines: $(grep -c "$PKG" "$OUT/crash.txt" || true)"
  exit 0
fi

for prof in "${PROFILES[@]}"; do
  IFS='|' read -r NAME SIZE DPI LABEL <<< "$prof"
  for ROT in 0 1; do
    [ "$ROT" = 0 ] && CONF="${NAME}_up" || CONF="${NAME}_side"
    DIR="$OUT/$CONF"; mkdir -p "$DIR"
    echo "=== $CONF ($LABEL, $SIZE @ ${DPI}dpi, rotation $ROT)"
    screen "$SIZE" "$DPI" "$ROT"
    sleep 6
    adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
    s=$(ci close); sleep 2; shot 01_pages "$s"
    s=$(ci open); sleep 3; shot 02_player "$s"
    SIDE=no; case "$s" in *side=true*) SIDE=yes;; esac
    s=$(ci panel --ei p 1); sleep 3.5; shot 03_lyrics "$s"
    s=$(ci sing --ez on true); sleep 2; shot 04_sing "$s"
    ci sing --ez on false > /dev/null
    s=$(ci panel --ei p 2); sleep 3.5; shot 05_queue "$s"
    s=$(ci panel --ei p 3); sleep 3.5; shot 06_info "$s"
    ci panel --ei p 0 > /dev/null; sleep 1.5
    case "$(ci state)" in *tabletFull=true*) panes 1;; esac
    if [ "$SIDE" = yes ]; then
      s=$(ci expand); sleep 3; shot 07_full "$s"
      case "$s" in *tabletFull=true*) panes 2;; esac
      s=$(ci panel --ei p 1); sleep 3.5; shot 08_full_lyrics "$s"
      s=$(ci panel --ei p 2); sleep 3.5; shot 09_full_queue "$s"
      s=$(ci panel --ei p 3); sleep 3.5; shot 10_full_info "$s"
      ci panel --ei p 0 > /dev/null; sleep 1.5
      ci collapse > /dev/null; sleep 2
    fi
    ci close > /dev/null; sleep 1
  done
done
adb logcat -b crash -d > "$OUT/crash.txt" 2>/dev/null
echo "crash lines: $(grep -c "$PKG" "$OUT/crash.txt" || true)"
exit 0
