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
# (and the watch app's: a newer one is given to it when it is opened with "ci", and what the phone would be told is written down)
WEAR=$1/wear/src/main/kotlin/com/oneuibook/siren/next/wear
cp "$D/CiUpdate.kt" "$WEAR/"
python3 - "$WEAR" <<'P'
import sys
def put(name, *reps):
    p = sys.argv[1] + "/" + name; s = open(p, encoding="utf-8").read()
    for a, b in reps:
        assert s.count(a) == 1, a
        s = s.replace(a, b)
    open(p, "w", encoding="utf-8").write(s)
put("WatchActivity.kt", ("SelfUpdate.shown(applicationContext)", "SelfUpdate.shown(applicationContext); CiUpdate.start(this)"))
put("SelfUpdate.kt", ("        if (node != null) say(c, node,", "        android.util.Log.i(\"SirenCI\", \"update $how $word\")\n        if (node != null) say(c, node,"),
    ("setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)", "setRequireUserAction(if (CiUpdate.ask) PackageInstaller.SessionParams.USER_ACTION_REQUIRED else PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)"))
P
