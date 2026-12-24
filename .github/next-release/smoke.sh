#!/usr/bin/env bash
# Release smoke (next-release.yml): install the R8-shrunk release APK on the emulator, start it, let it run, and fail
# when the app dies or logs a crash. Pictures and logs go to $2 (published to u1-shots next/release-smoke/<sha>/).
# Usage: smoke.sh <dir with siren-*.apk> <out dir>
set -u
DIST="$1"; OUT="$2"; PKG="${PKG:-io.github.ihaival.siren}"
mkdir -p "$OUT"
APK=$(ls "$DIST"/siren-*.apk | head -1)
adb wait-for-device
adb install -r "$APK" || { echo "::error::install failed"; exit 1; }
# a busy CI emulator often shows "Pixel Launcher isn't responding" over everything; crashes are read from the log
adb shell settings put global hide_error_dialogs 1
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2> /dev/null
adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 > /dev/null
fail=0
for s in 8 20 40; do
  sleep $(( s - ${prev:-0} )); prev=$s
  adb exec-out screencap -p > "$OUT/launch_${s}s.png"
  if [ -z "$(adb shell pidof "$PKG" | tr -d '\r')" ]; then echo "::error::$PKG not running after ${s}s"; fail=1; break; fi
done
# a fixed status bar clock, so pictures of the same screen are the same bytes
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter > /dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 > /dev/null
# touch through the app: each bottom tab, the account popup, then Back (screens the R8-shrunk code has to draw)
read W H < <(adb shell wm size | tail -1 | sed 's/.*: //; s/x/ /')
# the CI emulator's own "Pixel Launcher isn't responding" dialog can still come up: press its Wait first
dismiss() {
  for k in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    P=$(adb shell cat /sdcard/ui.xml | python3 -c '
import re, sys
x = sys.stdin.read()
if "t responding" not in x: sys.exit(0)
m = re.search(r"text=\"Wait\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", x)
print("%d %d" % ((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2) if m else "back")')
    [ -z "$P" ] && return 0
    echo "system ANR dialog: $P"
    if [ "$P" = back ]; then adb shell input keyevent KEYCODE_BACK; else adb shell input tap $P; fi
    sleep 2
  done
}
at() { dismiss; adb shell input tap $(python3 -c "print(int($W * $1), int($H * $2))"); sleep 4; dismiss; }
n=0
for x in 0.38 0.62 0.85 0.15; do at $x 0.93; n=$((n + 1)); adb exec-out screencap -p > "$OUT/tab_$n.png"; done
at 0.9 0.1; adb exec-out screencap -p > "$OUT/account.png"
# the touches must have done something: the four tab screens and the popup differ
U=$(md5sum "$OUT"/tab_*.png "$OUT/account.png" | cut -d' ' -f1 | sort -u | wc -l)
[ "$U" -ge 4 ] || { echo "::error::the touches changed nothing ($U different screens of 5)"; fail=1; }
# the Rust core answers in the R8-shrunk app (its bindings are found by name): its version in Settings > About
see() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml; }
tap() { # <text>: taps it, scrolling down for it if it is off the screen or behind the bottom bar
  for k in 1 2 3 4 5; do
    P=$(see | python3 -c '
import re, sys
x, name, low = sys.stdin.read(), sys.argv[1], int(sys.argv[2])
m = re.search(r"text=\"" + re.escape(name) + r"\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", x)
y = (int(m[2]) + int(m[4])) // 2 if m else 0
if m and (y < low or name == "Library"): print((int(m[1]) + int(m[3])) // 2, y)' "$1" $((H * 85 / 100)))
    [ -n "$P" ] && { adb shell input tap $P; sleep 3; dismiss; return 0; }
    adb shell input swipe $((W / 2)) $((H * 7 / 10)) $((W / 2)) $((H * 3 / 10)) 300; sleep 2
  done
  echo "::warning::\"$1\" is not on the screen"; return 1
}
# the account button by its own place: a fixed one missed it by 8 px where the emulator's status bar stood thinner (3.15.0's first run)
account() {
  P=$(see | python3 -c '
import re, sys
m = re.search(r"content-desc=\"account\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", sys.stdin.read())
if m: print((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2)')
  [ -n "$P" ] || { echo "::warning::no account button on the screen"; return 1; }
  adb shell input tap $P; sleep 4; dismiss
}
CORE=$(sed -n 's/^version = "\(.*\)"/\1/p' core/Cargo.toml | head -1)
# (the search page has no account button: back out of it to the library first)
for k in 1 2 3; do see | grep -q 'text="Library"' && break; adb shell input keyevent KEYCODE_BACK; sleep 2; done
tap Library && account && tap Settings && tap About
adb exec-out screencap -p > "$OUT/about.png"
if see | grep -q "text=\"$CORE\""; then echo "::notice::Rust core $CORE answers in the release build"
else echo "::error::Settings > About does not show the Rust core's version $CORE (about.png, about.xml)"; see > "$OUT/about.xml"; fail=1; fi
adb shell input keyevent KEYCODE_BACK; sleep 3
[ -n "$(adb shell pidof "$PKG" | tr -d '\r')" ] || { echo "::error::$PKG died during the touches"; fail=1; }
adb logcat -d > "$OUT/logcat.txt"
adb logcat -b crash -d > "$OUT/crash.txt"
if grep -q "Process: $PKG" "$OUT/crash.txt" || grep -A3 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q "$PKG"; then
  echo "::error::crash in $PKG"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60; fail=1
fi
# R8 problems show up as missing classes or methods even when they are caught
APP_PID=$(adb shell pidof "$PKG" | tr -d '\r')
grep -E "ClassNotFoundException|NoSuchMethodError|NoClassDefFoundError|NoSuchFieldError|AbstractMethodError" "$OUT/logcat.txt" \
  | { if [ -n "$APP_PID" ]; then grep -E "^\S+ \S+ +$APP_PID "; else grep -i siren; fi; } | head -20 > "$OUT/r8_suspects.txt"
[ -s "$OUT/r8_suspects.txt" ] && { echo "::warning::possible R8 removals:"; cat "$OUT/r8_suspects.txt"; }
# keep only the app's own lines (the whole log is ~5 MB)
[ -n "$APP_PID" ] && grep -E "^\S+ \S+ +$APP_PID " "$OUT/logcat.txt" | tail -3000 > "$OUT/app_log.txt"
rm -f "$OUT/logcat.txt"
ls -l "$OUT"
[ "$fail" = 0 ] && echo "::notice::release smoke: started, ran 40 s, 4 tabs + account popup, no crash"
exit $fail
