#!/usr/bin/env bash
# Everything the app needs of the Linux side for one kind of processor: make.sh ARCH OUT [prepare.py's --licences DIR, --root DIR].
# ARCH: arm64 or x86_64 (the emulator). Gradle calls it (next/build.gradle.kts); exit code 3: Debian's servers cannot be reached.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
arch=$1 out=$2; shift 2
"$here/native/build.sh" "$arch" "$out"
python3 "$here/glibc/prepare.py" "$arch" "$out" "$@"
