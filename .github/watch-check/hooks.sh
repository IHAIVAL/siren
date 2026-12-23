#!/usr/bin/env bash
# The check's own hook put into a checkout's sources (never committed there): hooks.sh <checkout>
set -eu
D=$(cd "$(dirname "$0")" && pwd); CI=$1/next/src/main/kotlin/com/oneuibook/siren/next/ci
cp "$D/CiWatch.kt" "$CI/"
python3 - "$CI/Ci.kt" <<'P'
import sys
p = sys.argv[1]; s = open(p, encoding="utf-8").read()
k = '                "close" -> reset(false)\n'
assert s.count(k) == 1
open(p, "w", encoding="utf-8").write(s.replace(k, '                "watch" -> CiWatch.start(app, i)\n                "names" -> CiWatch.names(app)\n' + k))
P
