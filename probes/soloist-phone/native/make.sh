#!/usr/bin/env bash
# Everything the app's build needs, into libs/: make.sh ARCH [prepare.py's --root DIR]. arm64 for the APK, x86_64 for the
# emulator (with the stand-in for Soloist, packed as Spotify packs the real one).
set -euo pipefail
here=$(cd "$(dirname "$0")/.." && pwd)
arch=$1; shift
abi=$arch; [ "$arch" = arm64 ] && abi=arm64-v8a
"$here/native/build.sh" "$arch" "$here/libs/jni/$abi"
# (the licences and what was changed: of the APK people get)
papers=(); [ "$arch" = arm64 ] && papers=(--licences "$here/libs/licences/licences")
python3 "$here/glibc/prepare.py" "$arch" "$here/libs/jni/$abi" ${papers[@]+"${papers[@]}"} "$@"
if [ "$arch" = x86_64 ]; then
    t=$(mktemp -d)
    "$here/native/build.sh" "$arch" "$t" tests > /dev/null
    mv "$t/fake_soloist" "$t/soloist"
    echo "nothing" > "$t/CHANGELOG.md"
    mkdir -p "$here/libs/test-assets"
    tar -C "$t" --owner=0 --group=0 -cf - soloist CHANGELOG.md | gzip > "$here/libs/test-assets/fake.tgz.bin"
    rm -r "$t"
fi
