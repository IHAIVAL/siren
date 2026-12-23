#!/usr/bin/env bash
# The older test build's data kept by the newer one, then a song of each source: device.sh <old.apk> <new.apk> <out dir>.
set -u
OLD=$1; NEW=$2; OUT=$3; PKG=io.github.ihaival.siren.next; mkdir -p "$OUT"; bad=0
note() { echo "$1"; echo "$1" >> "$OUT/result.txt"; }
fail() { bad=1; note "FAIL $1"; }
esc() { sed 's/%/%25/g' "$1" | python3 -c 'import sys; print(sys.stdin.read().replace("\n", "%0A"))'; }
ask() { # <step> <word that begins its lines> <seconds> <file>
  local to="$OUT/$1.raw"
  adb logcat -c; adb logcat -v time > "$to" & local p=$!
  adb shell am start -n $PKG/com.oneuibook.siren.next.MainActivity -a $PKG.CI --es do "$1" > /dev/null
  local off=0 on=0
  for _ in $(seq 1 "$3"); do
    sleep 1; grep -q "SirenCI.* $2 done" "$to" && break
    if [ $off = 0 ] && grep -q "$2 SCREEN off" "$to"; then off=1; adb shell input keyevent 223; fi
    if [ $on = 0 ] && grep -q "$2 SCREEN on" "$to"; then on=1; adb shell input keyevent 224; adb shell wm dismiss-keyguard; fi
  done
  kill $p; wait $p 2>/dev/null
  grep "SirenCI" "$to" | grep -o " $2 .*" | sed "s/^ $2 //" | tr -d '\r' > "$4"
  if ! grep -q "^done" "$4"; then
    fail "$1 never ended"
    # what the app is doing, or how it went away
    grep -E "( F/|DEBUG|RustPanic|Fatal signal|ANR in|has died|Process $PKG|JNA|SirenCI)" "$to" | tail -60 | cut -c1-260 > "$OUT/$1.why"
    adb root > /dev/null; sleep 3; local pid; pid=$(adb shell pidof $PKG | tr -d '\r')
    echo "pid now: ${pid:-none}" >> "$OUT/$1.why"
    [ -n "$pid" ] && adb shell debuggerd -b "$pid" | tr -d '\r' > "$OUT/$1.stacks"
    [ -n "$pid" ] && awk -v RS= '/siren-net|siren_ffi|"songs"|"keep"|"main"/' ORS='\n\n' "$OUT/$1.stacks" | cut -c1-200 | head -150 >> "$OUT/$1.why"
    split -l 40 "$OUT/$1.why" "$OUT/why."; for w in "$OUT"/why.*; do echo "::warning::$(esc "$w")"; done
    cat "$OUT/$1.why"
  fi
  if grep -q "FATAL EXCEPTION" "$to"; then fail "$1: the app crashed: $(grep -A12 'FATAL EXCEPTION' "$to" | cut -c1-300 | tr '\n' '|')"; fi
}
# the core's first requests at once in a fresh process, <times> over: every one has to answer
race() { # <times>
  local n=0 to="$OUT/race.raw" pid
  for i in $(seq 1 "$1"); do
    adb shell am force-stop $PKG; adb logcat -c
    adb shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 3
    pid=$(adb shell pidof $PKG | tr -d '\r')
    adb shell am start -n $PKG/com.oneuibook.siren.next.MainActivity -a $PKG.CI --es do race > /dev/null
    for _ in $(seq 1 45); do sleep 1; adb logcat -d -s SirenCI | grep -q "race done" && break; done
    if adb logcat -d -s SirenCI | grep -q "race done"; then n=$((n + 1)); [ "$i" -le 3 ] && note "INFO $(adb logcat -d -s SirenCI | grep -o 'race done.*' | tr -d '\r')"; continue; fi
    fail "race $i of $1: no answer; process $pid, now $(adb shell pidof $PKG | tr -d '\r')"
    adb logcat -d -v time > "$to"
    grep -E "( F/|DEBUG|RustPanic|Fatal signal|ANR in|has died|JNA|SirenCI)" "$to" | grep -A45 -m1 -E "Fatal signal|Abort message" | cut -c1-240 > "$OUT/race.why"
    adb root > /dev/null; sleep 3; adb wait-for-device
    adb shell "rm -f /data/anr/*; kill -3 $pid; sleep 4; cat /data/anr/* " | tr -d '\r' > "$OUT/race.java"
    awk -v RS= '/PhoneTrust|CoreNet|race|core\.ffi|waiting to lock|siren/' ORS='\n\n' "$OUT/race.java" | grep -vE '^  \| (group|sysTid|state|stack)' | cut -c1-170 | head -230 >> "$OUT/race.why"
    adb shell debuggerd -b "$pid" | tr -d '\r' > "$OUT/race.stacks"
    awk -v RS= '/ytm-search|siren-net|"race/' ORS='\n\n' "$OUT/race.stacks" | cut -c1-170 | head -120 >> "$OUT/race.why"
    split -l 45 "$OUT/race.why" "$OUT/rw."; for w in "$OUT"/rw.*; do echo "::warning::$(esc "$w")"; done
    cat "$OUT/race.why"; break
  done
  note "INFO first requests at once: $n of $1 starts answered"
}
adb wait-for-device; adb logcat -G 16M
adb shell settings put global hide_error_dialogs 1
adb shell svc power stayon true
for f in /tmp/songs/*; do adb push "$f" /sdcard/Music/ > /dev/null; done
# (just after the start Android's own list of songs is not up yet: asked again until it has them)
listed() { adb shell content query --uri content://media/external/audio/media --projection title 2>/dev/null | grep -c 'title=Lab '; }
for i in $(seq 1 40); do
  [ "$(listed)" -ge 3 ] && break
  if [ $((i % 8)) = 0 ]; then adb shell content query --uri content://media/external/audio/media --projection title 2>&1 | tail -3; adb shell ls -l /sdcard/Music; fi
  if [ $((i % 5)) = 0 ]; then for f in /tmp/songs/*; do adb push "$f" /sdcard/Music/ > /dev/null; done; timeout 60 adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null 2>&1; fi
  for f in /tmp/songs/*; do adb shell content call --uri content://media --method scan_file --arg "/storage/emulated/0/Music/$(basename "$f")" > /dev/null 2>&1; done
  sleep 10
done
SONGS=1; [ "$(listed)" -ge 3 ] || { SONGS=0; fail "Android does not list the songs (the emulator's fault): no song is played"; }

if [ ! -f "$OLD" ]; then # (only the songs: .github/update-check/ONLY)
adb install "$NEW" || { echo "::error::it does not install"; exit 1; }
for p in POST_NOTIFICATIONS READ_MEDIA_AUDIO; do adb shell pm grant $PKG android.permission.$p; done
# (with the user's things in it all the same: a paired link, likes on their way to Spotify, a server that is away)
adb shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 15
ask keepseed keep 120 "$OUT/before.txt"
sleep 3; race 5; adb shell am force-stop $PKG
else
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
  came=$(grep '^came in' "$OUT/after$t.txt"); [ -z "$came" ] || note "INFO start $t: $came"
  case "$came" in *false) fail "start $t: Spotify's likes came in between the app's own" ;; esac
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
fi

adb shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 15
[ $SONGS = 0 ] || ask songs songs 1100 "$OUT/songs.txt"
adb exec-out screencap -p > "$OUT/songs.png"
[ -f "$OUT/songs.txt" ] && cat "$OUT/songs.txt" >> "$OUT/result.txt"
grep -qs "^done failed=0" "$OUT/songs.txt" || bad=1
# (who took the sound, around what failed)
if grep -qs '^FAIL' "$OUT/songs.txt"; then
  echo "== log around the failures"
  grep -E "MediaFocusControl|AudioFocus|MediaSession|SirenCI|siren|chromium|cr_|AudioTrack|AAudio|AndroidRuntime" "$OUT/songs.raw" | grep -B60 -m6 "songs FAIL" | cut -c1-260 | tail -330
fi
bash "$(dirname "$0")/looks.sh" "$OUT"
# (GitHub shows at most ten notes of a step: all the lines in a few)
split -l 20 "$OUT/result.txt" "$OUT/part."
for p in "$OUT"/part.??; do echo "::notice::$(esc "$p")"; done
[ $bad = 0 ] || { grep '^FAIL' "$OUT/result.txt" > "$OUT/bad.txt"; echo "::error::$(esc "$OUT/bad.txt")"; exit 1; }
