#!/usr/bin/env bash
# The check's own hooks put into a checkout's sources (never committed there): hooks.sh <checkout> [songs]
set -eu
D=$(cd "$(dirname "$0")" && pwd); CI=$1/next/src/main/kotlin/com/oneuibook/siren/next/ci
cp "$D/CiKeep.kt" "$CI/"
L='                "keepseed", "keepread" -> CiKeep.start(app, step == "keepseed")'
if [ "${2:-}" = songs ]; then cp "$D/CiSongs.kt" "$CI/"; L="$L"$'\n''                "songs" -> CiSongs.start(app)'$'\n''                "race" -> CiSongs.race()'; fi
python3 - "$CI/Ci.kt" "$L" <<'P'
import sys
p, l = sys.argv[1:]; s = open(p, encoding="utf-8").read()
k = '                "close" -> reset(false)\n'
assert s.count(k) == 1
open(p, "w", encoding="utf-8").write(s.replace(k, l + "\n" + k))
P
