#!/usr/bin/env bash
# The app's own check of net-lab's servers on a running emulator (ci/CiNet.kt): device.sh <apk> <lab dir> <out dir>.
set -u
APK=$1; LAB=$2; OUT=$3; PKG=io.github.ihaival.siren.next; mkdir -p "$OUT"
adb wait-for-device
adb install -r "$APK" || { echo "::error::install failed"; exit 1; }
adb shell settings put global hide_error_dialogs 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell svc power stayon true
ONLY=$(cat "$(dirname "$0")/ONLY" 2>/dev/null)   # (some of the servers only, while one is looked into)
PIN=$(openssl x509 -in "$LAB/cert/cert.pem" -outform der | sha256sum | cut -d' ' -f1)
adb logcat -c; adb logcat -G 16M
adb logcat -v time > "$OUT/logcat.txt" & LOG=$!
adb shell am start -n $PKG/com.oneuibook.siren.next.MainActivity -a io.github.ihaival.siren.next.CI --es do netlab --es pin "$PIN" ${ONLY:+--es only "$ONLY"}
for i in $(seq 1 150); do sleep 10; grep -q "netlab done" "$OUT/logcat.txt" && break; done
adb exec-out screencap -p > "$OUT/end.png"
kill $LOG
grep -o "netlab .*" "$OUT/logcat.txt" > "$OUT/result.txt"
cat "$OUT/result.txt"
# (GitHub shows at most ten notes of a step: all the lines in a few)
split -l 25 "$OUT/result.txt" "$OUT/part."
for p in "$OUT"/part.*; do echo "::notice::$(sed 's/%/%25/g' "$p" | python3 -c 'import sys; print(sys.stdin.read().replace("\n", "%0A"))')"; done
if ! grep -q "netlab done failed=0" "$OUT/result.txt"; then
  echo "::error::$( (grep "netlab FAIL" "$OUT/result.txt"; grep -E "FATAL EXCEPTION|AndroidRuntime" "$OUT/logcat.txt" | tail -30) | sed 's/%/%25/g' | python3 -c 'import sys; print(sys.stdin.read().replace("\n", "%0A") or "not finished")')"
  for l in proftpd proftpd.tls; do echo "::warning::$l: $(sudo tail -n 40 "$LAB/log/$l.log" 2>/dev/null | cut -c1-260 | sed 's/%/%25/g' | python3 -c 'import sys; print(sys.stdin.read().replace("\n", "%0A"))')"; done
  exit 1
fi
