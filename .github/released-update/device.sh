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
  for _ in $(seq 1 $((s / 3))); do [ -n "$(at "$@")" ] && return 0; maybe Wait; sleep 3; done; return 1; }
tap() { # <text as a pattern>...: scrolls down for it
  for _ in 1 2 3 4 5; do
    local p; p=$(at "$@"); [ -n "$p" ] && { adb shell input tap $p; sleep 3; return 0; }
    maybe Wait && continue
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
}

adb wait-for-device; adb root > /dev/null; sleep 3; adb wait-for-device
# the emulator is slow: ten times Android's patience before "isn't responding" (read as Android starts), and no launcher
# of its own, whose dialog stood over everything (12-24)
adb shell setprop ro.hw_timeout_multiplier 10; adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher
adb shell setprop sys.boot_completed 0; adb shell stop; sleep 2; adb shell start; sleep 10; adb wait-for-device
for _ in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 5; done; sleep 45
echo "patience: x$(adb shell getprop ro.hw_timeout_multiplier), started: $(adb shell getprop sys.boot_completed)"
echo "abis: $(adb shell getprop ro.product.cpu.abilist)"
adb shell svc power stayon true
adb install "$DIST/siren-$OLD.apk" || { fail "$OLD does not install here"; exit 1; }
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb logcat -c
start 15; shot old_start
[ "$(version)" = "$OLD" ] || fail "installed $(version), not $OLD"
# the offer comes by itself at the first start, over the tour
if wait_for 30 "New version $NEW"; then note "$OLD offers $NEW by itself at the start"; shot offer; maybe Later; else echo "no offer by itself (GitHub may have refused this address)"; fi
skipped=0; tap Skip && skipped=1; sleep 5; shot old_home; texts
adb shell am force-stop $PKG; sleep 1
# a user's own choices in the app's own file: dark, teal, two searches; and the app looks for a new version once a day,
# by its own note of when it last did: a day later
adb pull /data/data/$PKG/shared_prefs/siren.xml "$OUT/siren.xml" > /dev/null
python3 - "$OUT/siren.xml" <<'P'
import sys, xml.etree.ElementTree as ET
t = ET.parse(sys.argv[1]); r = t.getroot(); mine = {"theme": "dark", "accent_color": "teal", "search_history": "sirenkept\nanother search"}
for e in list(r):
    if e.get("name") in mine: r.remove(e)
for k, v in mine.items(): ET.SubElement(r, "string", name=k).text = v
t.write(sys.argv[1], encoding="utf-8", xml_declaration=True)
P
adb push "$OUT/siren.xml" /data/local/tmp/p.xml > /dev/null; adb shell "cat /data/local/tmp/p.xml > /data/data/$PKG/shared_prefs/siren.xml"; rm "$OUT/siren.xml"
a_day_later() { adb shell "cd /data/data/$PKG/shared_prefs && grep -v update_last siren.xml > /data/local/tmp/p.xml; cat /data/local/tmp/p.xml > siren.xml"; }
a_day_later; start 12; shot old_mine; adb shell am force-stop $PKG; sleep 1; keep before
# Android's own installer can "not respond" here at first: its Wait is pressed, as a user would (with the dialogs hidden
# Android ended the installer without a word: runs of 12-24)
adb logcat -G 16M; adb logcat -c; asked=0
for i in 1 2 3; do
  a_day_later; start 10
  for _ in $(seq 1 15); do [ -n "$(at "New version $NEW")" ] && break; maybe Wait; sleep 3; done
  if [ -n "$(at "New version $NEW")" ]; then note "$OLD offers $NEW again a day later"; else texts; adb shell am force-stop $PKG; sleep 30; continue; fi
  shot offer_again; tap Update || { fail "no Update button"; exit 1; }
  for _ in $(seq 1 40); do
    [ -n "$(at "Do you want to update[^\"]*")" ] && { asked=1; break; }
    maybe Wait && echo "Wait pressed"; sleep 2
  done
  [ $asked = 1 ] && break
  texts; shot no_installer; adb shell am force-stop $PKG; sleep 5
done
if [ $asked = 1 ]; then note "$OLD downloaded $NEW, found its signature right and opened Android's installer"; shot installer; tap Update
else
  why; F=/sdcard/Android/data/$PKG/files/Download
  if [ "$(adb shell "sha256sum $F/*.apk" | cut -d' ' -f1)" = "$(sha256sum "$DIST/siren-$NEW.apk" | cut -d' ' -f1)" ]; then
    note "Android's installer did not ask on this emulator: the file the app downloaded is installed over $OLD by command"
    adb shell "cp $F/*.apk /data/local/tmp/new.apk && pm install -r /data/local/tmp/new.apk"
  else fail "the app's own download is not there or not the published file; the published one is installed over $OLD by command"; adb install -r "$DIST/siren-$NEW.apk"; fi
fi
for _ in $(seq 1 60); do [ "$(version)" = "$NEW" ] && break; maybe Wait; sleep 3; done
shot installed
if [ "$(version)" = "$NEW" ]; then note "updated to $(version) ($(adb shell dumpsys package $PKG | grep -m1 -o 'versionCode=[0-9]*'))"; else fail "still $(version)"; exit 1; fi
adb shell am force-stop $PKG; start 15; maybe Wait; shot new_start
[ $skipped = 1 ] && [ -n "$(at "App tour")" ] && fail "the tour is shown again"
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
mine = [k for k in ("theme", "accent_color", "search_history") if "siren.xml:" + k in a]
lost = [k for k in mine if a["siren.xml:" + k] != b.get("siren.xml:" + k)]
print(f"::notice::the user's own choices (theme, colour, searches): {len(mine)} of 3 in place before, " + ("NOT kept: " + ", ".join(lost) if lost or len(mine) < 3 else "all kept"))
P
grep -q "all kept" "$OUT/kept.txt" || fail "a setting was not kept"
adb logcat -b crash -d > "$OUT/crash.txt"; grep -q "Process: $PKG" "$OUT/crash.txt" && { fail "a crash"; head -40 "$OUT/crash.txt"; }
rm -rf "$OUT/before" "$OUT/after"
[ $bad = 0 ] && note "nothing failed"
exit $bad
