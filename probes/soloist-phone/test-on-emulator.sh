#!/usr/bin/env bash
# The whole app on an Android 17 emulator, with our own stand-in in Soloist's place (Walk.kt): test-on-emulator.sh APK OUT
# Starts the emulator, walks through the steps, lets the app die while the device is on, and looks at it again.
set -uo pipefail
apk=$1 out=$2
sdk=$ANDROID_HOME p=io.github.ihaival.siren.soloistprobe image="system-images;android-37.0;default;x86_64"
mkdir -p "$out"
export ANDROID_AVD_HOME=$out.avd # (its tools do not agree on a default)
mkdir -p "$ANDROID_AVD_HOME"
yes | "$sdk/cmdline-tools/latest/bin/sdkmanager" "$image" emulator platform-tools > /dev/null 2>&1
echo no | "$sdk/cmdline-tools/latest/bin/avdmanager" create avd -f -n probe -k "$image" -d pixel_6 || exit 1
"$sdk/emulator/emulator" -avd probe -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 > "$out/emulator.log" 2>&1 &
emulator=$!
sleep 5
kill -0 $emulator || { cat "$out/emulator.log"; exit 1; }
adb="$sdk/platform-tools/adb"
timeout 400 "$adb" wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done' || { tail -30 "$out/emulator.log"; exit 1; }
"$adb" shell 'getprop ro.build.version.release; getprop ro.build.version.sdk; getenforce; getprop ro.build.type'
"$adb" shell 'svc power stayon false; settings put global window_animation_scale 0; settings put global transition_animation_scale 0'
"$adb" install "$apk" || exit 1
"$adb" logcat -c
bad=0
for part in whole leave back; do
    timeout 420 "$adb" shell am instrument -w -e part $part $p/.Walk | tee "$out/$part.txt"
    # (a part that says nothing at its end has failed, however it ended)
    grep -q "walk $part failed: 0" "$out/$part.txt" || bad=1
    if [ $part = leave ]; then
        sleep 4
        echo "left over after the app's death: $("$adb" shell ps -A -o NAME,ARGS | grep -c libsoloistrun)"
    fi
done
"$adb" pull "/sdcard/Android/data/$p/files" "$out/shots" > /dev/null
# what the sandbox refused, seen from Android's side
"$adb" logcat -d | grep -E "avc: .*soloistprobe|avc: .*app_data_file|FATAL|AndroidRuntime|F DEBUG" | head -60 | tee "$out/log.txt"
"$adb" logcat -d > "$out/logcat.txt"
"$adb" emu kill > /dev/null
exit $bad
