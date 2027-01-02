#!/usr/bin/env bash
# Builds the Linux and Android sides that are ours: build.sh ARCH OUT [tests|fake] (ARCH arm64 or x86_64; "tests" adds the
# programs that only tests use, "fake" only the stand-in for Soloist, for the APK of CI's emulator). Needs a gcc for that Linux; x86_64 is for the Android emulator in CI only. The names are
# what Android unpacks from an APK (lib….so).
set -euo pipefail
arch=$1 out=$(mkdir -p "$2" && cd "$2" && pwd)
cd "$(dirname "$0")"
case $arch in
    arm64) cc=aarch64-linux-gnu-gcc; [ "$(uname -m)" = aarch64 ] && cc=gcc; own=-mno-outline-atomics ;;
    x86_64) cc=gcc; own=-fcf-protection=none ;;
    *) echo "arm64 or x86_64" >&2; exit 2 ;;
esac
W="-O2 -Wall -Wextra -Werror -Wno-cast-function-type -Wno-nonnull-compare"
page=-z,max-page-size=16384
# no libc, no compiler help that needs one
$cc $W $own -fPIE -ffreestanding -fno-stack-protector -fno-builtin -fno-tree-loop-distribute-patterns \
    -fvisibility=hidden -static-pie -nostdlib -nostartfiles -s \
    -Wl,--no-dynamic-linker,$page,-z,noexecstack,--build-id=none -o "$out/libsoloistrun.so" launch.c
# nobody relocates the launcher: it must not need it
if readelf -rW "$out/libsoloistrun.so" | grep -q R_; then echo "launcher has relocations" >&2; exit 1; fi
$cc $W -fPIC -fvisibility=hidden -shared -s -Wl,-soname,libsoloistguard.so,$page -o "$out/libsoloistguard.so" guard.c
$cc $W -fPIC -fvisibility=hidden -shared -s -Wl,-soname,libpulse.so.0,--version-script=pulse.map,$page \
    -o "$out/libsoloistpulse.so" pulse.c -lm
$cc $W -fPIE -pie -s -Wl,$page -o "$out/libsoloistcheck.so" check.c -lm
if [ "${3:-}" = tests ]; then
    $cc $W -fPIE -pie -s -Wl,$page -o "$out/fake_soloist" test/fake_soloist.c
    $cc $W -fPIE -pie -s -Wl,$page -o "$out/heard" test/heard.c -L"$out" -l:libsoloistpulse.so
    $cc $W -static -s -o "$out/sandbox" test/sandbox.c
fi
if [ "${3:-}" = fake ]; then $cc $W -fPIE -pie -s -Wl,$page -o "$out/libsoloistfake.so" test/fake_soloist.c; fi
ls -l "$out"
