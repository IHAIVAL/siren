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
adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 > /dev/null
fail=0
for s in 8 20 40; do
  sleep $(( s - ${prev:-0} )); prev=$s
  adb exec-out screencap -p > "$OUT/launch_${s}s.png"
  if [ -z "$(adb shell pidof "$PKG" | tr -d '\r')" ]; then echo "::error::$PKG not running after ${s}s"; fail=1; break; fi
done
# a few touches in the first screen (top, middle, bottom) and Back, then check again
for y in 0.2 0.5 0.9; do
  read W H < <(adb shell wm size | tail -1 | sed 's/.*: //; s/x/ /')
  adb shell input tap $((W / 2)) $(python3 -c "print(int($H * $y))"); sleep 3
done
adb exec-out screencap -p > "$OUT/after_taps.png"
adb shell input keyevent KEYCODE_BACK; sleep 3
adb logcat -d > "$OUT/logcat.txt"
adb logcat -b crash -d > "$OUT/crash.txt"
if grep -q "Process: $PKG" "$OUT/crash.txt" || grep -A3 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q "$PKG"; then
  echo "::error::crash in $PKG"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60; fail=1
fi
# R8 problems show up as missing classes or methods even when they are caught
grep -E "ClassNotFoundException|NoSuchMethodError|NoClassDefFoundError|NoSuchFieldError" "$OUT/logcat.txt" | grep -v "^--" | head -20 > "$OUT/r8_suspects.txt"
[ -s "$OUT/r8_suspects.txt" ] && { echo "::warning::possible R8 removals:"; cat "$OUT/r8_suspects.txt"; }
ls -l "$OUT"
[ "$fail" = 0 ] && echo "::notice::release smoke: started, ran 40 s, taps, no crash"
exit $fail
