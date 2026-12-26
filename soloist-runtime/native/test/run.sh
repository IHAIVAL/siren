#!/usr/bin/env bash
# Runs a Linux program the way the app does, on a computer: run.sh ARCH LIBS WORK PROGRAM [ARGS…]
#   LIBS: what build.sh and glibc/prepare.py made. WORK: a folder for links, the pipe and the program's files.
# UNDER="qemu-aarch64" (or the seccomp runner) goes before the launcher. HOW=file|memfd. AHEAD: SLR_PULSE_AHEAD's file.
set -euo pipefail
arch=$1 libs=$(realpath "$2") work=$3 prog=$(realpath "$4")
shift 4
mkdir -p "$work/lib"
work=$(realpath "$work")
ld=ld-linux-aarch64.so.1; [ "$arch" = x86_64 ] && ld=ld-linux-x86-64.so.2
link() { [ -e "$libs/$1" ] && ln -sf "$libs/$1" "$work/lib/$2" || true; }
link libglibc_ld.so $ld; link libglibc_c.so libc.so.6; link libglibc_m.so libm.so.6
link libglibc_pthread.so libpthread.so.0; link libglibc_dl.so libdl.so.2; link libglibc_rt.so librt.so.1
link libglibc_gcc_s.so libgcc_s.so.1; link libglibc_atomic.so libatomic.so.1; link libsoloistpulse.so libpulse.so.0
grep -h '^nameserver' /etc/resolv.conf > "$work/r" || true
cd "$work"
exec env -i PATH=/usr/bin HOME="$work" TMPDIR="$work" SLR_CHECK_DIR="$work" ${SLR_CHECK_NAME:+SLR_CHECK_NAME=$SLR_CHECK_NAME} \
    SLR_PROG="$prog" SLR_LDSO="$libs/libglibc_ld.so" SLR_HOW="${HOW:-auto}" \
    SLR_X_LD_LIBRARY_PATH="$work/lib" SLR_X_LD_PRELOAD="$libs/libsoloistguard.so" \
    SLR_X_GLIBC_TUNABLES=glibc.pthread.rseq=0 ${SLR_MAP:+SLR_MAP="$SLR_MAP"} \
    SLR_PULSE_FIFO="$work/pipe" SLR_PULSE_TRACK_MS=200 ${AHEAD:+SLR_PULSE_AHEAD="$AHEAD"} \
    ${UNDER:-} "$libs/libsoloistrun.so" "$@"
