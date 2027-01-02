# soloist-runtime: the Linux side of Soloist on the phone

Spotify gives out its lossless player Soloist as a program for Linux on 64-bit ARM. What is here lets the phone's Siren start it
as a process of its own, without root: a launcher, three small libraries and Debian's C library. Soloist itself is not here, not in
the APK and never fetched by CI: the user has Siren fetch it from Spotify. Why and how: `docs/SOLOIST_PHONE_PLAN.md` (10.3) and
`docs/SOLOIST_PHONE_SIREN_PLAN.md` (4.2, 6, 7).

Every build of `:next` holds it, the official one since 26.1229.5 (`withSoloistRuntime`); the build looks into each APK for exactly these files.

| | |
|---|---|
| `native/launch.c` | `libsoloistrun.so`, the program Android starts. Maps the Linux program and glibc's loader into itself (the app may not start a file from its own data folder) and answers the system calls the app sandbox blocks |
| `native/guard.c` | `libsoloistguard.so`, loaded before the program: keeps the launcher's signal handler, starts the program again through the launcher when it starts itself |
| `native/pulse.c` | `libsoloistpulse.so`, a `libpulse.so.0` that hands the sound to the app through a pipe |
| `native/check.c` | `libsoloistcheck.so`, our own small program: tries on a phone what a Linux program needs (Settings > Debug) |
| `glibc/prepare.py` | gets glibc, libgcc_s and libatomic from Debian (addresses and SHA-256 in `packages.json`) and changes three spots of `libc.so.6`, no more |
| `native/test/` | tests for a computer, with our own stand-in for Soloist |

## Building

`make.sh ARCH OUT [--licences DIR]` makes everything for one kind of processor. Gradle calls it (`next/build.gradle.kts`). It needs Linux
with `python3`, `readelf` and a gcc for the processor (`apt install gcc-aarch64-linux-gnu`; for x86_64, the emulator only, plain `gcc`), and
Debian's servers. The Gradle property `sirenSoloistRuntime`: `auto` (as if not said) puts it in where that is there and builds without
it where not (Windows); `require` fails instead (CI's APKs, test and official); `off` leaves it out.

Without Debian's servers `make.sh … --root DIR` takes glibc from an unpacked Linux, for tries only.

## What the app and the sound stand-in tell each other

The pipe (`SLR_PULSE_FIFO`; the app makes it and opens it for reading and writing): 16 bytes, four little-endian 32-bit numbers, `0x31524C53`,
`kind | stream << 16`, `a`, `b`. Kinds: 1 opened (`a` rate, `b` format << 8 | channels; 5 = 32-bit float, 3 = 16-bit), 2 sound (`a` bytes
of it follow), 3 paused (`a` 1) or on again (0), 4 emptied, 5 closed, 6 volume, 7 the program had nothing to give.

The number (`SLR_PULSE_AHEAD`, a file of the app's): one little-endian 32-bit number, the microseconds of sound that the app has taken
out of the pipe and that have not reached the ear. The app writes it in place, several times a second. The stand-in reads it each time the
program asks what is heard right now, and answers with what is unread in the pipe + that number. No file, fewer than four bytes, or more
than ten seconds: as if not told, and `SLR_PULSE_TRACK_MS` (200) counts instead.

## Tests

```
native/build.sh arm64 LIBS tests && python3 glibc/prepare.py arm64 LIBS
python3 native/test/whole.py arm64 LIBS
```

on a 64-bit ARM Linux, under the filter Android 17 puts on an app's system calls (`.github/workflows/soloist-runtime.yml` does it whenever
something here changes). On an ordinary computer the same with `x86_64`. `UNDER=qemu-aarch64` runs the ARM side there, but for what
starts itself again: three checks fail then.
