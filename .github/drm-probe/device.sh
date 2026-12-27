#!/usr/bin/env bash
# device.sh IMAGE APK OUT
set -uo pipefail
image=$1 apk=$2 out=$3 sdk=$ANDROID_HOME
mkdir -p "$out"; export ANDROID_AVD_HOME=$out.avd; mkdir -p "$ANDROID_AVD_HOME"
yes | "$sdk/cmdline-tools/latest/bin/sdkmanager" "$image" emulator platform-tools > /dev/null 2>&1
echo no | "$sdk/cmdline-tools/latest/bin/avdmanager" create avd -f -n p -k "$image" -d pixel_6 || exit 1
"$sdk/emulator/emulator" -avd p -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 > "$out/emulator.log" 2>&1 &
adb="$sdk/platform-tools/adb"
timeout 500 "$adb" wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done' || { tail -30 "$out/emulator.log"; exit 1; }
"$adb" root; sleep 3; "$adb" wait-for-device
"$adb" shell 'getprop ro.build.version.release; settings put system screen_off_timeout 1800000; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard'
"$adb" install "$apk" || exit 1
sleep 40
drm() { echo "-- $1"; "$adb" shell 'getprop | grep -i "init.svc.*drm"; ps -A -o PID,ARGS | grep -i "[d]rm"; service list | grep -i "hardware.drm"; cat /vendor/etc/init/*drm*.rc /apex/*/etc/*drm*.rc 2>/dev/null | grep -E "^service|interface|oneshot|disabled"' ; }
drm "standing"
run() { # mode page seconds
    "$adb" shell am force-stop probe.drm; sleep 45
    echo "== $1 $2"; "$adb" logcat -c
    "$adb" shell am start -W -n probe.drm/.Main --es mode "$1" --es page "$2" > /dev/null
    sleep "$3"
    "$adb" logcat -d -s PROBE | grep PROBE | sed 's/.*PROBE *: //'
    "$adb" logcat -d | grep -iE "drm|servicemanager|widevine" | grep -v PROBE | cut -c1-220 | tail -40 > "$out/$1_$2.log"
}
run cold eme 20
drm "after a page"
run warm eme 20
run hold eme 20
run cold sdk 35
run hold sdk 35
run checks none 185
drm "after the checks"
grep -iE "waitForService|Waited|lazy|starting service|service .*drm" "$out"/*.log | head -40
"$adb" emu kill > /dev/null
