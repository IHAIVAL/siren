#!/usr/bin/env bash
# The player's movements in the real APK, as pictures in the job's log (base64 of small JPEGs, a line begins with PIC):
# looks.sh <out dir>. The app plays its made-up song with its sample lyrics (ci/CiSpotify).
set -u
OUT=$1/looks; PKG=io.github.ihaival.siren.next; mkdir -p "$OUT"
do_() { adb logcat -c; adb shell am start -n $PKG/com.oneuibook.siren.next.MainActivity -a $PKG.CI --es do "$1" > /dev/null; for _ in $(seq 1 20); do sleep 1; adb logcat -d -s SirenCI | grep -q "done $1 " && break; done
  sleep "${2:-1}"; adb logcat -d -s SirenCI | grep -o "done $1 .*" | tail -1 | tr -d '\r' | tee -a "$OUT/said.txt" > "$OUT/last.txt"; }
# the middle of what is marked <name>, or a part of it: at <name> [x share] [y share]
at() { python3 - "$OUT/last.txt" "$1" "${2:-0.5}" "${3:-0.5}" <<'P'
import re, sys
f, n, x, y = sys.argv[1:]
m = re.search(r" %s=(-?\d+),(-?\d+),(-?\d+),(-?\d+)" % re.escape(n), open(f).read())
if m:
    l, t, r, b = map(int, m.groups()); print(int(l + (r - l) * float(x)), int(t + (b - t) * float(y)))
P
}
pic() { echo "PICBEGIN $2"; base64 -w 3000 "$1" | sed 's/^/PIC /'; echo "PICEND $2"; }
still() { adb exec-out screencap -p > "$OUT/$1.png"; ffmpeg -v error -y -i "$OUT/$1.png" -vf "scale=400:-2:out_range=full,format=yuvj420p" -q:v 5 "$OUT/$1.jpg" && pic "$OUT/$1.jpg" "$1"; }
film() { # <name> <input ...>: what the finger does, filmed; then the place it came to
  local n=$1; shift
  adb shell "screenrecord --size 540x1200 --bit-rate 8000000 --time-limit ${LONG:-13} /sdcard/$n.mp4" & local p=$!
  sleep 2.5; adb shell input "$@"; wait $p
  adb pull "/sdcard/$n.mp4" "$OUT/$n.mp4" > /dev/null
  ffmpeg -v error -y -i "$OUT/$n.mp4" -vf "fps=${FPS:-3},scale=200:-2:out_range=full,format=yuvj420p,tile=9x4" -frames:v 1 -q:v 6 "$OUT/$n.jpg" && pic "$OUT/$n.jpg" "$n"
  sleep 6; still "$n-after"
}
adb shell am force-stop $PKG
adb root > /dev/null; sleep 3; adb wait-for-device
ffmpeg -v error -y -f lavfi -i "mandelbrot=s=640x640:start_scale=0.6" -frames:v 1 "$OUT/cover.png"
adb push "$OUT/cover.png" /data/local/tmp/ci_cover.png > /dev/null
adb shell "D=/data/data/$PKG/files; cp /data/local/tmp/ci_cover.png \$D/; chown \$(stat -c %u:%g \$D) \$D/ci_cover.png; restorecon \$D/ci_cover.png"
adb shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 12
# (ten times slower, so that the emulator's few pictures a second show the whole way)
adb shell settings put global animator_duration_scale 10
do_ seed 5; do_ open 3; for _ in 1 2 3; do do_ rects; grep -q "open=1.0" "$OUT/last.txt" && break; do_ open 3; done; cat "$OUT/last.txt"; still player
C=$(at cover); if [ -n "$C" ]; then
film cover-shrinks swipe $C $C 2500; do_ rects; B=$(at back_thumb); film cover-grows ${B:+tap} ${B:-keyevent 4}
fi
do_ rects; S=$(at strip); if [ -n "$S" ]; then
film queue-up tap $S; do_ rects; film queue-down keyevent 4
fi
do_ rects; cat "$OUT/last.txt"; L=$(at preview); if [ -n "$L" ]; then film lyrics-open tap $L; do_ rects; cat "$OUT/last.txt"; film lyrics-close keyevent 4; fi
# (from the song's start: no change of songs in the film; slowly, as the emulator's late pictures leave a quick swipe no way)
do_ seed 8
do_ rects; cat "$OUT/last.txt"; P=$(at plateau 0.5 0.25); [ -n "$P" ] || P="540 1650"; set -- $P; film info-up swipe $1 $2 $1 $(($2 - 1300)) 3000; do_ rects; cat "$OUT/last.txt"; film info-down keyevent 4
adb shell settings put global animator_duration_scale 1; do_ close 3; do_ rects; cat "$OUT/last.txt"; still home
D=$(at dock 0.87); film search-open tap $D; adb shell input text abcd; sleep 2; still search-typed
adb shell input keyevent 111; sleep 1; do_ rects; X=$(at dock 0.94); film search-clear tap $X
adb logcat -d | grep -A12 'FATAL EXCEPTION' | head -40
