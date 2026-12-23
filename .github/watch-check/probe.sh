#!/usr/bin/env bash
# (for now) How the emulated watch gets a Wi-Fi, which its wireless debugging needs.
set -x
W="adb -s emulator-5556"; F=$(echo "$WATCH_IMAGE" | tr ';' '/')
$W root; sleep 3; $W wait-for-device
grep -i "wifi\|wlan" "$ANDROID_HOME/$F/advancedFeatures.ini"
$W shell getprop | grep -i "wifi\|wlan\|build.type\|adb"
$W shell ip -br addr
$W shell cmd wifi status
$W shell settings list global | grep -i "wifi\|proxy\|cw_"
$W shell dumpsys wifi | head -30
$W shell svc wifi enable; sleep 6
$W shell cmd wifi status
$W shell cmd wifi start-scan; sleep 6
$W shell cmd wifi list-scan-results
$W shell cmd wifi connect-network AndroidWifi open; sleep 8
$W shell cmd wifi status
$W shell ip -br addr
$W shell dumpsys wifi | grep -i "BSSID:" | head -5
$W shell dumpsys activity service com.google.android.apps.wearable.settings 2>/dev/null | head -5
$W logcat -d | grep -i "wifimediator\|WifiMed\|clockwork.*wifi\|ConnectivityMed" | tail -20
echo "== the plain way"
$W shell setprop persist.adb.tls_server.enable 1; sleep 3
$W shell getprop | grep -i "adb"
$W shell service call adb 9 s16 siren-check s16 314159; sleep 2
$W shell netstat -ltnp
P=$($W shell netstat -ltnp | awk '/adbd|system_server/{print $4" "$NF}')
echo "$P"
for p in $($W shell netstat -ltn | awk '/LISTEN/{print $4}' | sed 's/.*://' | sort -u | tr -d '\r'); do
  $W forward tcp:37000 "tcp:$p" > /dev/null; echo "port $p"; timeout 6 adb pair localhost:37000 314159 < /dev/null
done
sleep 1; $W shell cat /data/misc/adb/adb_temp_keys.xml | strings | head
T=$($W shell getprop service.adb.tls.port | tr -d '\r'); [ -n "$T" ] && $W forward tcp:41000 "tcp:$T" && timeout 10 adb connect localhost:41000; sleep 2; adb devices -l
$W logcat -d | grep -i "adbd\|AdbDebugging\|AdbService" | tail -30
