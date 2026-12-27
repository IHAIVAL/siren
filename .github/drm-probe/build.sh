#!/usr/bin/env bash
# build.sh OUT.apk
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); t=$(mktemp -d)
bt=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); jar=$(ls -d "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)
"$bt/aapt2" link -o "$t/a.apk" -I "$jar" --manifest "$here/AndroidManifest.xml"
mkdir "$t/c"; javac -nowarn -source 17 -target 17 -cp "$jar" -d "$t/c" "$here"/src/probe/*.java
"$bt/d8" --min-api 33 --lib "$jar" --output "$t" $(find "$t/c" -name '*.class')
(cd "$t" && zip -q a.apk classes.dex)
"$bt/zipalign" -f 4 "$t/a.apk" "$t/b.apk"
keytool -genkeypair -keystore "$t/k" -storepass android -keypass android -alias a -dname CN=a -keyalg RSA -validity 10 2>/dev/null
"$bt/apksigner" sign --ks "$t/k" --ks-pass pass:android --out "$1" "$t/b.apk"
