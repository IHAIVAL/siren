#!/usr/bin/env bash
# The older test build's data kept by the newer one, then a song of each source: device.sh <old.apk> <new.apk> <out dir>.
set -u
OLD=$1; NEW=$2; OUT=$3; PKG=io.github.ihaival.siren.next; mkdir -p "$OUT"; bad=0
note() { echo "$1"; echo "$1" >> "$OUT/result.txt"; }
fail() { bad=1; note "FAIL $1"; }
esc() { sed 's/%/%25/g' "$1" | python3 -c 'import sys; print(sys.stdin.read().replace("\n", "%0A"))'; }
ask() { # <step> <word that begins its lines> <seconds> <file>
  local to="$OUT/$1.raw"
  adb logcat -c; adb logcat -v time -s SirenCI:V AndroidRuntime:E > "$to" & local p=$!
  adb shell am start -n $PKG/com.oneuibook.siren.next.MainActivity -a $PKG.CI --es do "$1" > /dev/null
  local off=0 on=0
  for _ in $(seq 1 "$3"); do
    sleep 1; grep -q "$2 done" "$to" && break
    if [ $off = 0 ] && grep -q "$2 SCREEN off" "$to"; then off=1; adb shell input keyevent 223; fi
    if [ $on = 0 ] && grep -q "$2 SCREEN on" "$to"; then on=1; adb shell input keyevent 224; adb shell wm dismiss-keyguard; fi
  done
  kill $p; wait $p 2>/dev/null
  grep -o " $2 .*" "$to" | sed "s/^ $2 //" | tr -d '\r' > "$4"
  grep -q "^done" "$4" || fail "$1 never ended"
  if grep -q "FATAL EXCEPTION" "$to"; then fail "$1: the app crashed: $(grep -A12 'FATAL EXCEPTION' "$to" | cut -c1-300 | tr '\n' '|')"; fi
}
adb wait-for-device; adb logcat -G 16M
adb shell settings put global hide_error_dialogs 1
adb shell svc power stayon true
for f in /tmp/songs/*; do adb push "$f" /sdcard/Music/ > /dev/null; done
adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null

adb install "$OLD" || { echo "::error::the older build does not install"; exit 1; }
for p in POST_NOTIFICATIONS READ_MEDIA_AUDIO; do adb shell pm grant $PKG android.permission.$p; done
adb shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 15
ask keepseed keep 120 "$OUT/before.txt"
sleep 3; adb shell am force-stop $PKG
adb install -r "$NEW" || { echo "::error::the newer build does not install over the older one"; exit 1; }
note "INFO version now: $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')"
for t in 1 2; do
  adb shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 15
  ask keepread keep 120 "$OUT/after$t.txt"
  adb exec-out screencap -p > "$OUT/after$t.png"
  THINGS='^(playlist|likes|link|spotify|offset|pin|none|server|sending)[ =]'
  if [ "$(grep -cE "$THINGS" "$OUT/before.txt")" -ge 10 ] && diff <(grep -E "$THINGS" "$OUT/before.txt") <(grep -E "$THINGS" "$OUT/after$t.txt") > "$OUT/things$t.diff"; then
    note "PASS start $t after the update: the same $(grep -cE "$THINGS" "$OUT/before.txt") things (playlists, likes, pairing, lyrics, server, sign-in)"
  else fail "start $t after the update: $(cat "$OUT/things$t.diff")"; fi
  for k in pref file; do
    gone=$(comm -23 <(grep "^$k " "$OUT/before.txt" | sed 's/=[^=]*$//' | sort -u) <(grep "^$k " "$OUT/after$t.txt" | sed 's/=[^=]*$//' | sort -u) | tr '\n' ',')
    diffs=$(comm -23 <(grep "^$k " "$OUT/before.txt" | sort -u) <(grep "^$k " "$OUT/after$t.txt" | sort -u) | tr '\n' ',')
    note "INFO start $t: ${k}s of $(grep -c "^$k " "$OUT/before.txt"), gone: ${gone:-none}; other or gone: ${diffs:-none}"
  done
  adb shell am force-stop $PKG
done
note "INFO kept: $(grep -E "$THINGS" "$OUT/before.txt" | cut -c1-200 | tr '\n' ';')"

adb shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 15
ask songs songs 900 "$OUT/songs.txt"
adb exec-out screencap -p > "$OUT/songs.png"
cat "$OUT/songs.txt" >> "$OUT/result.txt"
grep -q "^done failed=0" "$OUT/songs.txt" || bad=1
# (GitHub shows at most ten notes of a step: all the lines in a few)
split -l 20 "$OUT/result.txt" "$OUT/part."
for p in "$OUT"/part.??; do echo "::notice::$(esc "$p")"; done
[ $bad = 0 ] || { grep '^FAIL' "$OUT/result.txt" > "$OUT/bad.txt"; echo "::error::$(esc "$OUT/bad.txt")"; exit 1; }
