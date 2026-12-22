#!/usr/bin/env bash
# Temporary (Rust core RC0), see rc0-probe.yml. Usage: rc0-probe.sh <apks> <out>
# (start times: run 50931731099, base and new, 30 cold starts each)
set -u
DIST="$1"; OUT="$2"; mkdir -p "$OUT"
PKG=io.github.ihaival.siren.next
adb wait-for-device; adb shell settings put global hide_error_dialogs 1
sleep 30
source <(sed -n '/^read W H/p; /^dismiss() {/,/^}/p; /^at() {/p; /^see() {/p; /^tap() {/,/^}/p' .github/next-release/smoke.sh)
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
adb install -r "$DIST/fast.apk" > /dev/null; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n "$PKG/com.oneuibook.siren.next.MainActivity" > /dev/null; sleep 25
# by place: the first pages move all the time, and uiautomator only reads a page at rest
at 0.62 0.93; at 0.62 0.93; at 0.9 0.1; shot 1_account
tap Settings; tap About; shot 2_about; adb shell input keyevent KEYCODE_BACK; sleep 3
tap "Compare sound outputs"; shot 3_compare
place() { see | python3 -c '
import re, sys
m = re.search(r"text=\"" + re.escape(sys.argv[1]) + r"\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", sys.stdin.read())
if m: print((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2)' "$1"; }
A=$(place "Rust opens it (AAudio)"); T=$(place "AudioTrack fed by the core"); S=$(place "This phone")
echo "::notice::places: aaudio $A, track $T, speaker $S"
[ -n "$A" ] && [ -n "$T" ] || { echo "::error::the comparison page did not open"; see > "$OUT/ui.xml"; }
figures() { see | grep -oE 'text="[^"]*(ms|no sound|failed)[^"]*"' | sed "s/^/::notice::$1: /"; }
play() { # <place> <name>: plays 12 s, stops, reads the figures
  adb shell input tap $1; sleep 12; shot "$2"; adb shell dumpsys media.audio_flinger > "$OUT/flinger_$2.txt"
  adb shell input tap $1; sleep 2; figures "$2"
}
# (the rows move as their figures come and go, so each place is read again while nothing plays)
AN="Rust opens it (AAudio)"; TN="AudioTrack fed by the core"
play "$(place "$AN")" 4_aaudio; play "$(place "$TN")" 5_track
for n in "$AN" "$TN"; do
  A=$(place "$n"); S=$(place "This phone"); adb shell input tap $A; sleep 4; adb shell input tap $S; sleep 6; shot "6_picked_${n%% *}"
  adb shell input tap $A; sleep 2; figures "speaker picked during $n"; adb shell input tap $(place "Where the system sends it"); sleep 1
done
# straight from one way to the other, then leaving the page while it plays
A=$(place "$AN"); T=$(place "$TN")
adb shell input tap $A; sleep 3; adb shell input tap $T; sleep 3; shot 7_switched; adb shell input tap $A; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 3
[ -n "$(adb shell pidof $PKG)" ] && echo "::notice::the app lives" || echo "::error::the app died"
PID=$(adb shell pidof $PKG | tr -d '\r'); adb logcat -d | grep -E " $PID " | tail -1500 > "$OUT/app_log.txt"
adb logcat -b crash -d > "$OUT/crash.txt"; [ -s "$OUT/crash.txt" ] && { echo "::error::crash"; head -30 "$OUT/crash.txt"; }
exit 0
