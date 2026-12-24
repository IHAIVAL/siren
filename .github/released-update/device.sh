#!/usr/bin/env bash
# The published APKs, as a user has them: <old>'s app offers <new> by itself or in Settings, downloads it, checks its
# signature, hands it to Android's installer, and what was kept is still there. device.sh <old> <new> <dir> <out dir>.
# (The APKs hold arm64 code only; Android's emulator images translate it.)
set -u
OLD=$1; NEW=$2; DIST=$3; OUT=$4; PKG=io.github.ihaival.siren; mkdir -p "$OUT"; bad=0
note() { echo "::notice::$1"; echo "$1" >> "$OUT/result.txt"; }
fail() { bad=1; echo "::error::$1"; echo "FAIL $1" >> "$OUT/result.txt"; shot fail; see > "$OUT/fail.xml"; }
n=0; shot() { n=$((n + 1)); adb exec-out screencap -p > "$OUT/$(printf %02d $n)_$1.png"; }
see() { adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml 2> /dev/null; }
at() { see | python3 -c '
import re, sys
x, names = sys.stdin.read(), sys.argv[1:]
for name in names:
    m = re.search(r"text=\"" + name + r"\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", x, re.I)
    if m: print((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2); break' "$@"; }
wait_for() { # <seconds> <text as a pattern>...
  local s=$1; shift
  for _ in $(seq 1 $((s / 3))); do [ -n "$(at "$@")" ] && return 0; sleep 3; done; return 1; }
tap() { # <text as a pattern>...: scrolls down for it
  for _ in 1 2 3 4 5; do
    local p; p=$(at "$@"); [ -n "$p" ] && { adb shell input tap $p; sleep 3; return 0; }
    adb shell input swipe 540 1500 540 800 300; sleep 2
  done; echo "not on the screen: $*"; texts; shot missed; return 1; }
texts() { echo "on it: $(see | grep -oE '(text|content-desc)="[^"]+"' | cut -d'"' -f2 | cut -c1-40 | head -40 | tr '\n' '|') focus: $(adb shell dumpsys window | grep -m1 mCurrentFocus | tr -d '\r')"; }
maybe() { local p; p=$(at "$@"); [ -n "$p" ] && { adb shell input tap $p; sleep 3; }; }
start() { adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null; sleep "$1"; }
version() { adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r' | cut -d= -f2; }
keep() { rm -rf "$OUT/$1"; mkdir -p "$OUT/$1"; adb shell "cd /data/data/$PKG && tar cf /sdcard/keep.tar shared_prefs files 2> /dev/null"; adb pull /sdcard/keep.tar "$OUT/$1/keep.tar" > /dev/null; tar xf "$OUT/$1/keep.tar" -C "$OUT/$1"; }

why() { # what became of the download, the app's check and Android's installer
  adb logcat -d > "$OUT/logcat.txt"
  echo "--- the file"; adb shell "ls -l /sdcard/Android/data/$PKG/files/Download"; adb shell "sha256sum /sdcard/Android/data/$PKG/files/Download/*"; sha256sum "$DIST/siren-$NEW.apk"
  echo "--- the download"; adb shell content query --uri content://downloads/all_downloads --projection _id:status:current_bytes:total_bytes:mediaprovider_uri
  echo "--- the log"; grep -iE "DownloadManager|DownloadProvider|DownloadThread|PackageInstaller|InstallStart|InstallStaging|package-archive|parse package|ApkSign|Toast|Background activity|$PKG" "$OUT/logcat.txt" | grep -vE "chatty|gralloc|OpenGL" | cut -c1-260 | tail -120
  echo "--- the installer, opened by hand"; adb shell "id=\$(content query --uri content://downloads/all_downloads --projection _id | tail -1 | sed 's/.*_id=//'); am start -a android.intent.action.VIEW -t application/vnd.android.package-archive -d content://downloads/all_downloads/\$id --grant-read-uri-permission"; sleep 8; texts; shot by_hand; }

adb wait-for-device; adb root > /dev/null; sleep 3; adb wait-for-device
echo "abis: $(adb shell getprop ro.product.cpu.abilist)"
adb shell settings put global hide_error_dialogs 1; adb shell svc power stayon true
adb install "$DIST/siren-$OLD.apk" || { fail "$OLD does not install here"; exit 1; }
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb logcat -c
start 15; shot old_start
[ "$(version)" = "$OLD" ] || fail "installed $(version), not $OLD"
# the offer comes by itself at the first start, over the tour
if wait_for 30 "New version $NEW"; then note "$OLD offers $NEW by itself at the start"; shot offer; maybe Later; else echo "no offer by itself (GitHub may have refused this address)"; fi
tap Skip; sleep 5; shot old_home; texts
# something of the user's: a search, kept among the recent ones
if tap Search; then sleep 2; adb shell input text sirenkept; sleep 2; adb shell input keyevent 66; sleep 6; shot old_search; fi
adb shell am force-stop $PKG; sleep 1; keep before
# the app looks once a day: a day later, by its own note of when it last looked
adb shell "cd /data/data/$PKG/shared_prefs && for f in *.xml; do if grep -q update_last \$f; then grep -v update_last \$f > /data/local/tmp/p.xml; cat /data/local/tmp/p.xml > \$f; echo looked: \$f; fi; done"
for i in 1 2 3; do
  start 10
  if wait_for 45 "New version $NEW"; then note "$OLD offers $NEW again a day later"; break; fi
  texts; adb shell am force-stop $PKG; sleep 30
  adb shell "cd /data/data/$PKG/shared_prefs && for f in *.xml; do if grep -q update_last \$f; then grep -v update_last \$f > /data/local/tmp/p.xml; cat /data/local/tmp/p.xml > \$f; fi; done"
done
adb logcat -G 16M; adb logcat -c; shot offer_again
tap Update || { fail "no Update button"; exit 1; }
for _ in 1 2 3 4 5 6; do shot after_update; sleep 2; done
if wait_for 120 "Do you want to update[^\"]*"; then shot installer; tap Update; else texts; why; fail "Android's installer never opened (download or signature)"; exit 1; fi
for _ in $(seq 1 30); do [ "$(version)" = "$NEW" ] && break; sleep 3; done
shot installed
if [ "$(version)" = "$NEW" ]; then note "updated to $(version) ($(adb shell dumpsys package $PKG | grep -m1 -o 'versionCode=[0-9]*'))"; else fail "still $(version)"; exit 1; fi
adb shell am force-stop $PKG; start 15; shot new_start
[ -n "$(at "App tour")" ] && fail "the tour is shown again"
[ -n "$(at "What[^\"]{1,6}s new")" ] && note "What's new is shown once"
for i in 1 2; do adb shell am force-stop $PKG; start 12; done; shot new_again
[ -n "$(adb shell pidof $PKG | tr -d '\r')" ] || fail "$NEW is not running"
adb shell am force-stop $PKG; keep after
python3 - "$OUT/before" "$OUT/after" <<'P' | tee "$OUT/kept.txt"
import glob, os, sys, xml.etree.ElementTree as ET
def prefs(d):
    r = {}
    for f in glob.glob(d + "/shared_prefs/*.xml"):
        for e in ET.parse(f).getroot():
            r[os.path.basename(f) + ":" + e.get("name")] = e.get("value") or e.text or "|".join(sorted(x.text or "" for x in e))
    return r
a, b = map(prefs, sys.argv[1:])
gone = [k for k in a if k not in b]; other = [k for k in a if k in b and a[k] != b[k]]
print(f"::notice::saved settings: {len(a)} before, {len(gone)} gone, {len(other)} different")
for k in gone: print("gone", k, a[k][:80])
for k in other: print("different", k, a[k][:80], "->", b[k][:80])
fs = lambda d: {os.path.relpath(os.path.join(p, f), d) for p, _, l in os.walk(d + "/files") for f in l}
print("files gone:", sorted(fs(sys.argv[1]) - fs(sys.argv[2])))
print("::notice::the search is " + ("kept" if any("sirenkept" in v for v in b.values()) else "NOT kept") + (" (it was saved before)" if any("sirenkept" in v for v in a.values()) else " (it was never saved: the script missed the field)"))
P
adb logcat -b crash -d > "$OUT/crash.txt"; grep -q "Process: $PKG" "$OUT/crash.txt" && { fail "a crash"; head -40 "$OUT/crash.txt"; }
rm -rf "$OUT/before" "$OUT/after"
[ $bad = 0 ] && note "nothing failed"
exit $bad
