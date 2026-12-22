#!/usr/bin/env bash
# Temporary (Rust core RC0), see rc0-probe.yml. Usage: rc0-probe.sh <apks> <out>
set -u
DIST="$1"; OUT="$2"; mkdir -p "$OUT"
adb wait-for-device; adb shell settings put global hide_error_dialogs 1
REL=io.github.ihaival.siren; NEXT=io.github.ihaival.siren.next
sleep 60
starts() { # <name>: installs it, compiles it, 12 cold starts, the first 2 left out
  adb install -r "$DIST/$1.apk" > /dev/null; adb shell pm grant $REL android.permission.POST_NOTIFICATIONS
  adb shell cmd package compile -m speed-profile -f $REL > /dev/null
  for i in $(seq 1 12); do
    T=$(adb shell am start -W -S -n "$REL/com.oneuibook.siren.next.MainActivity" | sed -n 's/^TotalTime: //p' | tr -d '\r')
    [ "$i" -gt 2 ] && echo "$T" >> "$OUT/start_$1.txt"
    sleep 3
  done
}
for r in 1 2 3; do starts base; starts new; done
for n in base new; do echo "::notice::cold start $n: $(sort -n "$OUT/start_$n.txt" | awk '{a[NR]=$1} END {print "median " a[int((NR+1)/2)] " ms, " a[1] " to " a[NR] ", n=" NR}')"; done
adb uninstall $REL > /dev/null

PKG=$NEXT
source <(sed -n '/^read W H/p; /^dismiss() {/,/^}/p; /^at() {/p; /^see() {/p; /^tap() {/,/^}/p' .github/next-release/smoke.sh)
adb install -r "$DIST/fast.apk" > /dev/null; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n "$PKG/com.oneuibook.siren.next.MainActivity" > /dev/null; sleep 25
tap Library; at 0.9 0.1; adb exec-out screencap -p > "$OUT/1_account.png"
tap Settings; tap About; adb exec-out screencap -p > "$OUT/2_about.png"; adb shell input keyevent KEYCODE_BACK; sleep 2
tap "Compare sound outputs"; adb exec-out screencap -p > "$OUT/3_compare.png"
figures() { see | grep -oE 'text="(start|no sound|failed)[^"]*"' | sed "s/^/::notice::$1: /"; }
tap "Rust opens it (AAudio)"; sleep 12; adb exec-out screencap -p > "$OUT/4_aaudio.png"; figures "AAudio playing"
adb shell dumpsys media.audio_flinger > "$OUT/flinger_aaudio.txt"
tap "AudioTrack fed by the core"; sleep 12; adb exec-out screencap -p > "$OUT/5_track.png"; figures "both"
adb shell dumpsys media.audio_flinger > "$OUT/flinger_track.txt"
# the outputs of this device, picked while it plays
tap "Rust opens it (AAudio)"; sleep 4; adb shell input swipe $((W / 2)) $((H * 7 / 10)) $((W / 2)) $((H * 4 / 10)) 300; sleep 1
tap "This phone"; sleep 6; figures "AAudio, speaker picked"; adb exec-out screencap -p > "$OUT/6_picked.png"
adb shell input keyevent KEYCODE_BACK; sleep 3
[ -n "$(adb shell pidof $PKG)" ] && echo "::notice::the app lives" || echo "::error::the app died"
PID=$(adb shell pidof $PKG | tr -d '\r'); adb logcat -d | grep -E " $PID " | tail -1500 > "$OUT/app_log.txt"
adb logcat -b crash -d > "$OUT/crash.txt"; [ -s "$OUT/crash.txt" ] && head -30 "$OUT/crash.txt"
exit 0
