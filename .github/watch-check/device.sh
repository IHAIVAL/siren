#!/usr/bin/env bash
# Siren's watch app sent from an emulated phone to an emulated watch, whose wireless debugging is Android's own:
# device.sh <phone.apk> <a newer watch.apk> <out dir>. The phone is emulator-5554, the watch emulator-5556.
set -u
APK=$1; NEXT=$2; OUT=$3; PKG=io.github.ihaival.siren.next; mkdir -p "$OUT"; bad=0
P="adb -s emulator-5554"; W="adb -s emulator-5556"; CODE=314159
note() { echo "$1"; echo "$1" >> "$OUT/result.txt"; }
check() { if [ "$1" = "$2" ]; then note "PASS $3: $2"; else bad=1; note "FAIL $3: $2, not $1"; fi; }
has() { case "$2" in *"$1"*) note "PASS $3: $2";; *) bad=1; note "FAIL $3: $2 (no $1)";; esac; }

# <adb …> <pairing: 1 also opens the pairing screen's server>; sets TLS and PAIR, the two ports on the device
wireless() {
  local a="$1" b i before
  # (an emulated watch joins no Wi-Fi by itself)
  for i in $(seq 1 8); do
    b=$($a shell cmd wifi status | grep -o 'BSSID: [0-9a-f:]\{17\}' | head -1 | cut -c8-); [ -n "$b" ] && break
    $a shell cmd wifi start-scan > /dev/null; $a shell cmd wifi connect-network AndroidWifi open > /dev/null; sleep 5
  done
  $a shell service call adb 4 i32 1 s16 "$b" > /dev/null
  for i in $(seq 1 8); do
    $a shell settings put global adb_wifi_enabled 1; sleep 2
    TLS=$($a shell getprop service.adb.tls.port | tr -d '\r')
    [ "$($a shell settings get global adb_wifi_enabled | tr -d '\r')" = 1 ] && [ -n "$TLS" ] && [ "$TLS" != 0 ] && break
  done
  PAIR=""
  if [ "$2" = 1 ]; then
    before=$($a shell netstat -ltn | awk '/LISTEN/{print $4}' | sed 's/.*://' | sort -u)
    $a shell service call adb 9 s16 siren-check s16 $CODE > /dev/null
    for i in $(seq 1 10); do
      sleep 1
      PAIR=$($a shell netstat -ltn | awk '/LISTEN/{print $4}' | sed 's/.*://' | sort -u | comm -13 <(echo "$before") - | head -1 | tr -d '\r')
      [ -n "$PAIR" ] && break
    done
  fi
  note "INFO wireless debugging: bssid ${b:-none}, on $($a shell settings get global adb_wifi_enabled | tr -d '\r'), port ${TLS:-none}, pairing ${PAIR:-none}"
}
reach() { # <adb …>: the phone gets to that device's two ports through this computer
  $1 forward tcp:41000 "tcp:${TLS:-1}" > /dev/null
  [ -n "$PAIR" ] && $1 forward tcp:37000 "tcp:$PAIR" > /dev/null
}
app() { # <seconds> <what> <extras …>: sets SAID to the check's last line
  local s="$1" what="$2"; shift 2
  $P logcat -c
  $P shell am start -n $PKG/com.oneuibook.siren.next.MainActivity -a $PKG.CI --es do "$what" "$@" > /dev/null
  for _ in $(seq 1 "$s"); do sleep 1; $P logcat -d -s SirenCI | grep -q "watch done" && break; done
  $P logcat -d -s SirenCI | grep -o "watch .*" | tr -d '\r' | sed 's/^/  /' | tee -a "$OUT/result.txt"
  SAID=$($P logcat -d -s SirenCI | grep -o "watch done .*" | tail -1 | tr -d '\r'); SAID=${SAID#watch done }
  [ -n "$SAID" ] || { note "INFO nothing said; on top of the phone: $($P shell dumpsys window | grep -m1 mCurrentFocus | tr -d '\r' | cut -c1-160)"; $P logcat -d | grep -A 8 -E "FATAL EXCEPTION|RustPanic|ANR in" | cut -c1-240 | head -40 | tee -a "$OUT/result.txt"; died; }
}
died() { # what the emulated phone's own Android wrote down when it fell over (it takes every app with it)
  local t
  $P logcat -d | grep -E "Fatal signal|IN SYSTEM PROCESS|WATCHDOG KILLING|lowmemorykiller: Kill" | cut -c1-240 | head -10
  for t in system_server_crash system_server_native_crash system_server_watchdog system_server_pre_watchdog; do
    $P shell dumpsys dropbox --print $t | tr -d '\r' | grep -vE '^(Drop box|Max entries|Searching|\(No entries|$)' | cut -c1-240 | head -45 | sed "s/^/  $t: /"
  done
  $P shell 'f=$(ls -t /data/tombstones/tombstone_?? 2> /dev/null | head -1); [ -n "$f" ] && head -45 "$f"' | tr -d '\r' | cut -c1-240 | sed 's/^/  tombstone: /'
}
there() { $W shell cmd package list packages --show-versioncode $PKG | tr -d '\r' | sed -n "s/^package:$PKG versionCode://p"; }

up() { $1 wait-for-device; for _ in $(seq 1 80); do [ "$($1 shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; $1 root > /dev/null; sleep 3; $1 wait-for-device; }

# An emulator lets everyone in; a real watch asks for a key it knows, and so does this one from here on.
up "$W"; $W remount > /dev/null 2>&1; $W reboot; sleep 5; up "$W"; $W remount > /dev/null 2>&1
$W shell 'for f in /system/build.prop /system_ext/etc/build.prop; do sed -i s/ro.adb.secure=0/ro.adb.secure=1/ $f; done'
$W reboot; sleep 5; up "$W"
for a in "$P" "$W"; do $a wait-for-device; $a root > /dev/null; sleep 3; $a wait-for-device; $a logcat -G 8M; $a shell svc power stayon true; $a shell settings put global hide_error_dialogs 1; done
note "INFO watch: Android $($W shell getprop ro.build.version.release | tr -d '\r') (API $($W shell getprop ro.build.version.sdk | tr -d '\r')), $($W shell getprop ro.product.model | tr -d '\r'), watch $($W shell cmd package has-feature android.hardware.type.watch | tr -d '\r'), asks for the key $($W shell getprop ro.adb.secure | tr -d '\r')"
$P install -r "$APK" | tail -1
MINE=$($P shell cmd package list packages --show-versioncode $PKG | tr -d '\r' | sed 's/.*versionCode://')
$P shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2> /dev/null
$P shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity > /dev/null; sleep 5

note "== other digits"
wireless "$W" 1; reach "$W"
app 40 watch --es pair 37000 --es connect 41000 --es code 000000
has "WRONG_CODE" "$SAID" "000000 is refused"; check "" "$(there)" "nothing is on the watch"
note "== the first install"
[ -n "$($W shell netstat -ltn | grep ":$PAIR ")" ] || { note "INFO the watch closed its pairing after the wrong digits"; $W shell service call adb 11 > /dev/null; wireless "$W" 1; reach "$W"; }
app 180 watch --es pair 37000 --es connect 41000 --es code $CODE
has "Sent(quiet=false) leftOn=false knows=true" "$SAID" "paired, sent, switched off"
check "$MINE" "$(there)" "the build on the watch"
# (the first time its question about notifications may stand over it)
has "WatchActivity" "$($W shell dumpsys activity activities | grep -m1 -oE 'ActivityRecord.*/com.oneuibook.siren.next.wear.WatchActivity[^}]*' | tr -d '\r')" "Siren is open on the watch"
sleep 3; check 0 "$($W shell settings get global adb_wifi_enabled | tr -d '\r')" "wireless debugging on the watch"
has "allow" "$($W shell cmd appops get $PKG REQUEST_INSTALL_PACKAGES | tr -d '\r' | tr '\n' ' ')" "the watch's Siren may update itself"
note "INFO keys the watch keeps: $($W shell cat /data/misc/adb/adb_temp_keys.xml 2> /dev/null | tr -cd '[:print:]' | grep -o 'Siren' | sort | uniq -c | tr -s ' \n' ' ')"
note "== again, without digits"
wireless "$W" 0; reach "$W"
app 120 watch --es connect 41000
has "Sent(quiet=false) leftOn=false knows=true" "$SAID" "the watch knows this phone"
note "== the watch forgot the phone"
K=$($W shell cat /data/misc/adb/adb_temp_keys.xml | tr -c '[:print:]' '\n' | grep -o 'QAAA[A-Za-z0-9+/=]* Siren' | head -1)
$W shell service call adb 7 s16 "$(echo "${K% *}" | base64 -d | md5sum | cut -c1-32 | tr a-f A-F | sed 's/../&:/g; s/:$//')" > /dev/null; sleep 3
wireless "$W" 0; reach "$W"
app 60 watch --es connect 41000
has "FORGOTTEN" "$SAID" "it asks for digits again"
wireless "$W" 1; reach "$W"
app 120 watch --es pair 37000 --es connect 41000 --es code $CODE
has "Sent(quiet=false) leftOn=false knows=true" "$SAID" "with new digits"
note "== a Siren of another key"
$W uninstall $PKG > /dev/null
unzip -o -q "$APK" assets/watch/siren-watch.apk -d /tmp/x
keytool -genkeypair -keystore /tmp/x/other.p12 -storetype PKCS12 -storepass otherkey -alias other -keyalg RSA -keysize 2048 -validity 30 -dname "CN=other" 2> /dev/null
cp /tmp/x/assets/watch/siren-watch.apk /tmp/x/other.apk
"$ANDROID_HOME/build-tools/36.0.0/apksigner" sign --ks /tmp/x/other.p12 --ks-pass pass:otherkey /tmp/x/other.apk
$W install /tmp/x/other.apk | tail -1
wireless "$W" 0; reach "$W"
app 120 watch --es connect 41000
has "OTHER_KEY" "$SAID" "it is not written over"
app 120 watch --es connect 41000 --es anew 1
has "Sent(quiet=false)" "$SAID" "taken off first, by the user's word"; check "$MINE" "$(there)" "the build on the watch"
note "== a newer one, put in its place by the watch's Siren itself"
WA=$PKG/com.oneuibook.siren.next.wear.WatchActivity
give() { $W logcat -c; $W shell input keyevent KEYCODE_WAKEUP; $W shell am start -S -W -n $WA --es ci "$1" --es build "$2" --es ask "${3:-0}" > /dev/null; }
words() { $W logcat -d -s SirenCI | grep -oE 'update [A-Z]+( .*)?$' | tr -d '\r' | cut -c8- | sed 's/ *$//' | paste -sd, -; }
await() { for _ in $(seq 1 "$1"); do case ",$(words)," in *",$2"*) return;; esac; sleep 1; done; }
top() { $W shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|ResumedActivity' | tr -d '\r' | grep -oE '[A-Za-z0-9_.]+/[A-Za-z0-9_.]+' | head -1; }
picture() { $W exec-out screencap -p > "$OUT/$1.png"; $W shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; $W shell cat /sdcard/u.xml > "$OUT/$1.xml"; note "INFO $1: $(top): $(grep -oE 'text="[^"]+"' "$OUT/$1.xml" | cut -c7- | tr -d '"' | paste -sd'|' -)"; }
press() { # <picture> <regex of the text>
  local b; b=$(python3 - "$OUT/$1.xml" "$2" <<'P'
import re, sys
s = open(sys.argv[1], encoding="utf-8", errors="replace").read()
for n in re.findall(r"<node [^>]*>", s):
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if b and any(re.fullmatch(sys.argv[2], t, re.I) for t in re.findall(r' (?:text|content-desc)="([^"]+)"', n)):
        x = list(map(int, b.groups())); print((x[0] + x[2]) // 2, (x[1] + x[3]) // 2); break
P
); [ -n "$b" ] && $W shell input tap $b; note "INFO pressed ${b:-nothing}"; }
$W push "$NEXT" /data/local/tmp/next-watch.apk > /dev/null; $W shell chmod 644 /data/local/tmp/next-watch.apk
$W shell pm grant $PKG android.permission.POST_NOTIFICATIONS
unzip -o -q "$APK" assets/watch/siren-watch.apk -d /tmp/x
older() { $W install -r -d /tmp/x/assets/watch/siren-watch.apk | tail -1; sleep 3; check "$MINE" "$(there)" "the older one again"; }
NEWER=$((MINE + 1))
give here $NEWER; await 20 LATER
check "LATER" "$(words)" "it waits while Siren is open there"; check "$MINE" "$(there)" "the build on the watch"
B=$(date +%s); $W shell input keyevent KEYCODE_HOME; await 60 IN
check "LATER,HERE,IN" "$(words)" "nothing is asked, and the new one says it runs"; check "$NEWER" "$(there)" "the build on the watch"
note "INFO $(($(date +%s) - B)) s from closing Siren; on top: $(top)"
has "allow" "$($W shell cmd appops get $PKG REQUEST_INSTALL_PACKAGES | tr -d '\r' | tr '\n' ' ')" "the next one may go the same way"
check "" "$($W shell ls /data/data/$PKG/files/ | tr -d '\r' | grep update)" "what was sent is not kept"
note "== over a channel, from the watch to itself"
# (Android asks for a second update within half a minute of a silent one)
older; sleep 35; give loop $NEWER; await 60 LATER; $W shell input keyevent KEYCODE_HOME; await 60 IN
note "INFO loop: $($W logcat -d -s SirenCI | grep -o 'update .*' | tr -d '\r' | cut -c8- | paste -sd';' - | cut -c1-400)"
check "LATER,HERE,IN" "$(words)" "sent, received and installed without a question"; check "$NEWER" "$(there)" "the build on the watch"
note "== a watch that asks"
older; give here $NEWER 1; await 20 LATER; $W shell input keyevent KEYCODE_HOME; await 30 TAP
check "LATER,HERE,TAP" "$(words)" "the phone hears that the watch asks"
has "channel=update" "$($W shell dumpsys notification --noredact | tr -d '\r' | grep -o "pkg=$PKG.*channel=update" | head -1 | cut -c1-200)" "a notification leads there"
$W shell am start -W -n $WA > /dev/null; sleep 6; picture ask
press ask 'install|update|ok|allow|yes|continue'; await 60 IN; sleep 2; picture asked
check "$NEWER" "$(there)" "one tap does it"
note "== a watch that lets Siren install nothing"
$W shell cmd appops set $PKG REQUEST_INSTALL_PACKAGES deny; give here $((NEWER + 1)); await 20 BARRED
check "BARRED" "$(words)" "the phone hears it before anything is sent"
note "== a phone is no watch"
wireless "$P" 1; reach "$P"
app 90 watch --es pair 37000 --es connect 41000 --es code $CODE
has "NOT_A_WATCH" "$SAID" "a phone gets nothing"; check "$MINE" "$($P shell cmd package list packages --show-versioncode $PKG | tr -d '\r' | sed 's/.*versionCode://')" "the phone's own Siren"
note "== names on the Wi-Fi"
wireless "$P" 1
app 60 names
has "pairing=false ready=0" "$SAID" "this phone's own are passed over"

$W logcat -d > "$OUT/watch.log"; $P logcat -d > "$OUT/phone.log"
$W exec-out screencap -p > "$OUT/watch.png"
while read -r l; do case "$l" in FAIL*) echo "::error::$l";; PASS*|INFO*) echo "::notice::$l";; esac; done < "$OUT/result.txt"
exit $bad
