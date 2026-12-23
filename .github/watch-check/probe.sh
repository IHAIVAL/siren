#!/usr/bin/env bash
# (for now) How an emulated watch is made to ask for the phone's key as a real one does (ro.adb.secure).
set -x
W="adb -s emulator-5556"
up() { $W wait-for-device; for _ in $(seq 1 60); do [ "$($W shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; }
$W root; sleep 3; $W wait-for-device
$W shell 'grep -l ro.adb.secure /system/build.prop /system/etc/prop.default /system_ext/etc/build.prop /product/etc/build.prop /vendor/build.prop /vendor/default.prop /odm/etc/build.prop /vendor/odm/etc/build.prop /prop.default /default.prop 2>/dev/null'
$W remount; $W reboot; sleep 5; up; $W root; sleep 3; $W wait-for-device; $W remount
$W shell 'for f in /system/build.prop /system_ext/etc/build.prop; do sed -i s/ro.adb.secure=0/ro.adb.secure=1/ $f; done; grep ro.adb.secure /system/build.prop /system_ext/etc/build.prop; getprop ro.boot.qemu.adb.pubkey | cut -c1-20; ls -l /data/misc/adb'
$W reboot; sleep 5; timeout 120 bash -c "$(declare -f up); W=\"$W\"; up"; adb devices; $W shell getprop ro.adb.secure
$W root; sleep 3; $W wait-for-device
for _ in 1 2 3 4; do $W shell cmd wifi start-scan; $W shell cmd wifi connect-network AndroidWifi open; sleep 5; $W shell cmd wifi status | grep -o 'BSSID: [0-9a-f:]*' && break; done
B=$($W shell cmd wifi status | grep -o 'BSSID: [0-9a-f:]\{17\}' | head -1 | cut -c8-)
$W shell service call adb 4 i32 1 s16 "$B"; $W shell settings put global adb_wifi_enabled 1; sleep 3; $W shell settings get global adb_wifi_enabled
$W shell getprop service.adb.tls.port
