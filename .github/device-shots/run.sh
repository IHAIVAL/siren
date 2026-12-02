#!/usr/bin/env bash
# Screenshots of the real app on an emulator at the user's devices' screen sizes (user 2026-12-03, "합성이미지가 아니라
# 그 비율로 에뮬레이터 돌려서 앱 스샷"). One emulator whose panel is large enough for every size below; the screen is set
# to each device's own pixels and density (`wm size` / `wm density`) and turned on its side, the way the app sees those
# devices. The player is driven through CiHooks (CI build only) and every state is taken with `adb screencap`.
# Songs on the device are made here (sine tones with a test-pattern cover); their lyrics are sample lines (CiHooks.seed).
# Usage: run.sh <apk> <out dir>. Output: <out>/<device>_<up|side>/NN_<state>.png, states.tsv, crash log.
set -u
APK="$1"
OUT="$2"
PKG=io.github.ihaival.siren
ACT="$PKG/com.oneuibook.prism.MainActivity"
mkdir -p "$OUT"
exec > >(tee -a "$OUT/trace.txt") 2>&1
ADB=$(command -v adb)
adb() { timeout 60 "$ADB" "$@"; }
ST="$OUT/states.tsv"
: > "$ST"

# name | portrait px | density | label (the user's names for the devices)
PROFILES=(
  "phone|1080x2340|420|폰"
  "fold_ultra_cover|968x2376|420|폴드 울트라 커버"
  "fold_ultra_main|1856x2160|420|폴드 울트라 메인"
  "wide_fold_cover|1248x1972|420|와이드 폴드 커버"
  "wide_fold_main|1848x2448|420|와이드 폴드 메인"
  "tab_s10p|1752x2800|320|탭 S10+"
)

# a CiHooks step; waits for its "done" line and prints the state it logged
ci() {
  local step=$1; shift
  adb logcat -c
  adb shell am start -n "$ACT" -a io.github.ihaival.siren.CI --es do "$step" "$@" > /dev/null 2>&1
  local i line=""
  for i in $(seq 1 40); do
    line=$(adb logcat -d -s SirenCI:I 2>/dev/null | grep -m1 "done $step" | sed 's/.*done //')
    [ -n "$line" ] && break
    sleep 0.25
  done
  echo "$line"
}
shot() { adb exec-out screencap -p > "$DIR/$1.png" 2>/dev/null || true; printf '%s\t%s\t%s\n' "$CONF" "$1" "$2" >> "$ST"; echo "  $1: $2"; }
screen() {   # $1 WxH (portrait), $2 density, $3 rotation (0 upright, 1 on its side)
  adb shell settings put system accelerometer_rotation 0
  adb shell wm size "$1"
  adb shell wm density "$2"
  adb shell settings put system user_rotation "$3"
}

adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb install -r -g "$APK" > /dev/null || { echo "install failed"; exit 1; }
for p in READ_MEDIA_AUDIO POST_NOTIFICATIONS BLUETOOTH_CONNECT; do adb shell pm grant "$PKG" "android.permission.$p" 2>/dev/null; done
# the app in Korean, as on the user's phones (Sing's pronunciation line is offered in a Korean app)
adb shell cmd locale set-app-locales "$PKG" --locales ko-KR 2>/dev/null || true

# songs on the device
mkdir -p /tmp/music
ffmpeg -loglevel error -y -f lavfi -i "testsrc2=size=640x640:duration=1:rate=1" -frames:v 1 /tmp/music/cover.png
for i in 1 2 3 4 5 6; do
  ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$((220 * i)):duration=200" -i /tmp/music/cover.png \
    -map 0 -map 1 -c:a libmp3lame -b:a 128k -c:v mjpeg -id3v2_version 3 -disposition:v attached_pic \
    -metadata title="Song 0$i" -metadata artist="Prism Band" -metadata album="Glass Rain Over The Quiet City" -metadata track="$i" \
    "/tmp/music/song$i.mp3"
done
adb shell mkdir -p /sdcard/Music/Siren
adb push /tmp/music/song*.mp3 /sdcard/Music/Siren/ > /dev/null
for i in 1 2 3 4 5 6; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Music/Siren/song$i.mp3" > /dev/null 2>&1; done
adb shell content call --uri content://media/external/file --method scan_volume --arg external_primary > /dev/null 2>&1 || true
sleep 8
echo "songs in MediaStore: $(adb shell content query --uri content://media/external/audio/media --projection title 2>/dev/null | grep -c 'Song 0')"

# the device library as the source, the first-run tour seen
adb shell am force-stop "$PKG"
{ echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>"; echo "<map>"
  echo '<string name="source">local</string>'; echo '<boolean name="tour_seen_v1" value="true" />'; echo "</map>"; } > /tmp/prism.xml
adb push /tmp/prism.xml /data/local/tmp/prism.xml > /dev/null
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/prism.xml shared_prefs/prism.xml'"
adb logcat -b crash -c

screen 1080x2340 420 0
adb shell am start -W -n "$ACT" > /dev/null 2>&1
sleep 10
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
echo "seed: $(ci seed)"
sleep 4

for prof in "${PROFILES[@]}"; do
  IFS='|' read -r NAME SIZE DPI LABEL <<< "$prof"
  for ROT in 0 1; do
    [ "$ROT" = 0 ] && CONF="${NAME}_up" || CONF="${NAME}_side"
    DIR="$OUT/$CONF"; mkdir -p "$DIR"
    echo "=== $CONF ($LABEL, $SIZE @ ${DPI}dpi, rotation $ROT)"
    screen "$SIZE" "$DPI" "$ROT"
    sleep 6
    adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
    s=$(ci close); sleep 2; shot 01_pages "$s"
    s=$(ci open); sleep 3; shot 02_player "$s"
    SIDE=no; case "$s" in *side=true*) SIDE=yes;; esac
    s=$(ci panel --ei p 1); sleep 2.5; shot 03_lyrics "$s"
    s=$(ci sing --ez on true); sleep 2; shot 04_sing "$s"
    ci sing --ez on false > /dev/null
    s=$(ci panel --ei p 2); sleep 2.5; shot 05_queue "$s"
    s=$(ci panel --ei p 3); sleep 2.5; shot 06_info "$s"
    ci panel --ei p 0 > /dev/null; sleep 1.5
    if [ "$SIDE" = yes ]; then
      s=$(ci expand); sleep 3; shot 07_full "$s"
      s=$(ci panel --ei p 1); sleep 2.5; shot 08_full_lyrics "$s"
      s=$(ci panel --ei p 2); sleep 2.5; shot 09_full_queue "$s"
      s=$(ci panel --ei p 3); sleep 2.5; shot 10_full_info "$s"
      ci panel --ei p 0 > /dev/null; sleep 1.5
      ci collapse > /dev/null; sleep 2
    fi
    ci close > /dev/null; sleep 1
  done
done
adb logcat -b crash -d > "$OUT/crash.txt" 2>/dev/null
echo "crash lines: $(grep -c "$PKG" "$OUT/crash.txt" || true)"
exit 0
