# The app's end of the pipe, for tests on a computer: reads the messages, takes the sound at the speed it would play
# (or at once with FAST=1) and prints what came as one line of JSON. Usage: listen.py PIPE [stop after N closes]
import json, os, struct, sys, time

path, closes = sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 1
if os.path.exists(path): os.unlink(path)
os.mkfifo(path, 0o600)
fd = os.open(path, os.O_RDWR)
print("ready", flush=True)

def take(n):
    b = b""
    while len(b) < n:
        k = os.read(fd, n - len(b))
        if not k: raise EOFError
        b += k
    return b

r = {"streams": 0, "bytes": 0, "grid24": 0, "grid16": 0, "samples": 0, "peak": 0.0, "pauses": 0, "flushes": 0, "underruns": 0, "volumes": []}
rate = frame = 0
clock = None
while closes:
    magic, kind, a, b = struct.unpack("<IIII", take(16))
    assert magic == 0x31524C53, hex(magic)
    kind &= 0xFFFF
    if kind == 1:
        r["streams"] += 1
        rate, r["rate"], r["format"], r["channels"] = a, a, b >> 8, b & 255
        frame = r["channels"] * {3: 2, 5: 4, 7: 4}[r["format"]]
        clock = None
    elif kind == 2:
        d = take(a)
        r["bytes"] += a
        if r["format"] == 5:
            for v in struct.unpack("<%df" % (a // 4), d):
                r["samples"] += 1
                r["grid24"] += v * 8388608 == int(v * 8388608)
                r["grid16"] += v * 32768 == int(v * 32768)
                r["peak"] = max(r["peak"], abs(v))
        if not os.environ.get("FAST"):
            t = time.monotonic()
            clock = max(clock or t, t - 0.2) + a / frame / rate
            if clock - t > 0.2: time.sleep(clock - t - 0.2)
    elif kind == 3: r["pauses"] += a
    elif kind == 4: r["flushes"] += 1
    elif kind == 5: closes -= 1
    elif kind == 6: r["volumes"].append(a)
    elif kind == 7: r["underruns"] += 1
print(json.dumps(r), flush=True)
