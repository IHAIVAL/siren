#!/usr/bin/env bash
# Packs our stand-in for Soloist as Spotify packs the real one, for tests that unpack it: pack.sh ARCH FILE
set -euo pipefail
t=$(mktemp -d)
trap 'rm -r "$t"' EXIT
"$(dirname "$0")/../build.sh" "$1" "$t/built" tests > /dev/null
mv "$t/built/fake_soloist" "$t/soloist"
echo "nothing" > "$t/CHANGELOG.md"
mkdir -p "$(dirname "$2")"
tar -C "$t" --owner=0 --group=0 -cf - soloist CHANGELOG.md | gzip > "$2"
