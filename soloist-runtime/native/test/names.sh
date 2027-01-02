#!/usr/bin/env bash
# Is every public name of PulseAudio's client library in our stand-in? names.sh OURS REAL (both libpulse.so.0)
set -euo pipefail
names() { nm -D --defined-only "$1" | awk '$2 == "T" {print $3}' | sed 's/@.*//' | grep '^pa_' | sort -u; }
if gone=$(comm -13 <(names "$1") <(names "$2")) && [ -z "$gone" ]; then echo "names whole ($(names "$1" | wc -l))"
else echo "missing: $gone"; exit 1; fi
