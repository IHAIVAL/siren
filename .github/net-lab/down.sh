#!/usr/bin/env bash
# Stops what up.sh started in <dir>, by the process ids it wrote down.
LAB=$(realpath "${1:?the folder}")
for f in "$LAB"/run/*.pid; do
  case "$f" in *.real.pid) continue;; esac
  p=$(cat "$f"); kill -- "-$p" 2>/dev/null || kill "$p" 2>/dev/null; rm -f "$f"
done
