#!/usr/bin/env bash
# (run 2) The graphics check driven on a running emulator (.github/workflows/graphics-check.yml): device.sh <apk>.
set -u
APK=$1; PKG=io.github.ihaival.siren.next; LOG=/tmp/log.txt; BAD=0
adb wait-for-device; adb install -r "$APK" || exit 1
adb shell settings put global hide_error_dialogs 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell svc power stayon true; adb shell input keyevent 82
adb logcat -G 16M; adb logcat -c; adb logcat -v time > $LOG & L=$!
ci() { adb shell am start -n $PKG/com.oneuibook.siren.next.MainActivity -a io.github.ihaival.siren.next.CI --es do "$@" > /dev/null; }
app() { adb shell pidof $PKG | tr -d '\r'; }
note() { echo "::$1::$(sed 's/%/%25/g' | python3 -c 'import sys; print(sys.stdin.read().replace("\n", "%0A"))')"; }
# waits for the check's end, at most $1 s; leaves its words in /tmp/said
over() {
  for i in $(seq 1 $(($1 / 5))); do
    sleep 5; : > /tmp/said; N=$(wc -l < $LOG); ci graphics-said; sleep 2
    tail -n +$((N + 1)) $LOG | grep -o "graphics .*" > /tmp/said
    grep -q "now IDLE done true" /tmp/said && return 0
  done
  echo "not over after $1 s" | note error; BAD=1
}
want() { grep -q -- "$1" /tmp/said || { echo "missing: $1" | note error; BAD=1; }; }
ci state; sleep 15; A=$(app)
ci graphics; over 90; note notice < /tmp/said
want "the first time"; [ "$A" = "$(app)" ] || { echo "the app's process is another: $A, $(app)" | note error; BAD=1; }
ci graphics --es die 1; over 90; note notice < /tmp/said
want "stopped: its process was ended"; [ "$A" = "$(app)" ] || { echo "the app went too: $A, $(app)" | note error; BAD=1; }
sleep 3; adb shell ps -A | grep "$PKG:gpu" && { echo "the probe's process is there again" | note error; BAD=1; }
ci graphics --es anew 1; sleep 20; B=$(app)
[ -n "$B" ] && [ "$A" != "$B" ] || { echo "not begun anew: $A, $B" | note error; BAD=1; }
ci seed; over 420; note notice < /tmp/said
want "13 of 13 conditions"; want "the first time"
kill $L
grep -E "FATAL EXCEPTION|ANR in $PKG|Fatal signal" $LOG | head -20 | note notice
[ $BAD = 0 ] || { grep -E "AndroidRuntime|ActivityManager.*$PKG|DEBUG  |SirenCI" $LOG | tail -60 | cut -c1-220 | note warning; exit 1; }
