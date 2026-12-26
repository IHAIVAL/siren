#!/usr/bin/env bash
# Siren's shrunk APK on an Android 17 emulator: does our own small Linux program run inside the app (Settings > 디버그 > 리눅스
# 런타임 확인, spotify/soloist/RuntimeCheck.kt), and does Siren's lossless player of Spotify, with our stand-in in Soloist's place, come
# as far as the sound (ci/CiSoloist.kt)? device.sh APK OUT. The APK is built with -PsirenCiHooks=true -PsirenSmokeX86=true.
set -uo pipefail
apk=$1 out=$2
sdk=$ANDROID_HOME PKG=io.github.ihaival.siren.next image="system-images;android-37.0;default;x86_64"
mkdir -p "$out"
export ANDROID_AVD_HOME=$out.avd # (its tools do not agree on a default)
mkdir -p "$ANDROID_AVD_HOME"
yes | "$sdk/cmdline-tools/latest/bin/sdkmanager" "$image" emulator platform-tools > /dev/null 2>&1
echo no | "$sdk/cmdline-tools/latest/bin/avdmanager" create avd -f -n linux -k "$image" -d pixel_6 || exit 1
# (its own model of a processor lacks something that Debian's x86 glibc asks for: the machine's own one)
"$sdk/emulator/emulator" -avd linux -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -qemu -cpu host > "$out/emulator.log" 2>&1 &
emulator=$!
sleep 5
kill -0 $emulator || { cat "$out/emulator.log"; exit 1; }
adb="$sdk/platform-tools/adb"
timeout 400 "$adb" wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done' || { tail -30 "$out/emulator.log"; exit 1; }
"$adb" shell 'getprop ro.build.version.release; getprop ro.build.version.sdk; getenforce'
"$adb" shell 'settings put system screen_off_timeout 1800000; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard'
"$adb" install "$apk" || exit 1
# (Siren asks for it as the lossless player is set up: Android 17 announces nothing to the Wi-Fi without it)
"$adb" shell pm grant $PKG android.permission.ACCESS_LOCAL_NETWORK || exit 1
"$adb" logcat -c
"$adb" shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity -a $PKG.CI --es do linux
for _ in $(seq 1 100); do
    sleep 1
    "$adb" logcat -d -s SirenCI | grep -q "linux checked" && break
done
"$adb" logcat -d -s SirenCI | grep "linux " | sed 's/.*SirenCI *: //' | tee "$out/said.txt"
"$adb" shell am start -W -n $PKG/com.oneuibook.siren.next.MainActivity -a $PKG.CI --es do soloist
for _ in $(seq 1 120); do
    sleep 1
    "$adb" logcat -d -s SirenCI | grep -q "soloist checked" && break
done
"$adb" logcat -d -s SirenCI | grep "SirenCI *: soloist " | sed 's/.*SirenCI *: //' | tee "$out/soloist.txt"
# what the sandbox refused, seen from Android's side
"$adb" logcat -d | grep -E "avc: .*(siren|app_data_file)|FATAL|F DEBUG" | head -40
"$adb" logcat -d > "$out/logcat.txt"
left=$("$adb" shell "ps -A -o ARGS | grep -c '[l]ibsoloistrun'")
echo "still running: $left"
# (the stand-in says a name, songs and a device id, and was given a key: nothing of them is for anybody's log)
private=$(grep -ciE 'secret|0123456789abcdef0123|k3y-0f-the' "$out/logcat.txt")
echo "lines of the log with something private: $private"
"$adb" emu kill > /dev/null
[ "$(grep -cE '^linux (file|memfd) ok ' "$out/said.txt")" = 2 ] && grep -q "^linux checked usable" "$out/said.txt" && grep -q "^soloist checked ok" "$out/soloist.txt" && [ "$private" = 0 ] && [ "${left:-1}" = 0 ]
