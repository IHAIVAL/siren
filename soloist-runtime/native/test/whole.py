#!/usr/bin/env python3
"""The whole Linux side on a computer, under Android 17's system call filter: whole.py ARCH LIBS (LIBS: build.sh ARCH LIBS tests,
and glibc/prepare.py ARCH LIBS). First our check program, mapped from a file and from a memory file; then a "Soloist" of our
own from its key to two songs and its end. Prints one line for each check; the exit code is how many failed."""
import array, fcntl, json, os, re, select, shutil, signal, struct, subprocess, sys, tempfile, termios, threading, time, urllib.request

here = os.path.dirname(os.path.abspath(__file__))
arch, libs = sys.argv[1], os.path.abspath(sys.argv[2])
work = tempfile.mkdtemp(prefix="soloist")
under = os.environ.get("UNDER", libs + "/sandbox")
bad = 0

def check(name, ok, more=""):
    global bad
    bad += not ok
    print(f"{'pass' if ok else 'FAIL'}  {name}  {more}", flush=True)

def start(prog, *args, how="auto", ahead="", **kw):
    return subprocess.Popen([here + "/run.sh", arch, libs, work, prog, *args], env={**os.environ, "UNDER": under, "HOW": how, "AHEAD": ahead},
                            stderr=subprocess.STDOUT, stdout=subprocess.PIPE, text=True, **kw)

def ear(closes):
    p = subprocess.Popen([sys.executable, here + "/listen.py", work + "/pipe", str(closes)], stdout=subprocess.PIPE, text=True)
    assert p.stdout.readline() == "ready\n"
    return p

for how in "file", "memfd":
    e = ear(1)
    out, _ = (p := start(libs + "/libsoloistcheck.so", how=how)).communicate(timeout=60)
    print(re.sub(r"(?m)^slr: pulse pa_.*\n", "", out))
    check(f"check program, {how}", p.returncode == 0 and "check done 0" in out and f"slr: program {how} ok" in out, f"exit {p.returncode}")
    e.terminate()
    h = json.loads(e.communicate(timeout=10)[0])
    check(f"tone, {how}", h["samples"] == 88200 and h["grid24"] == 88200 and h["rate"] == 44100 and 0.24 < h["peak"] < 0.26, str(h))

# how much is still to be heard: what is unread in the pipe, and the number the app keeps in a file (here nobody reads)
if os.path.exists(work + "/pipe"): os.unlink(work + "/pipe")
os.mkfifo(work + "/pipe", 0o600)
end = os.open(work + "/pipe", os.O_RDWR)
number = work + "/ahead"
def says(b):
    with open(number, "wb") as f: f.write(b)
def answers(p):
    p.stdin.write("?\n")
    p.stdin.flush()
    return [int(n) for n in re.fullmatch(r"sink (\d+) latency (\d+) heard (\d+)\n", p.stdout.readline()).groups()]
def begins(ahead):
    p = start(libs + "/heard", ahead=ahead, stdin=subprocess.PIPE)
    left = 1000000 # (some three seconds are taken before the app stops)
    while left: left -= len(os.read(end, left))
    while (l := p.stdout.readline()) not in ("full\n", ""): pass
    n = array.array("i", [0])
    fcntl.ioctl(end, termios.FIONREAD, n)
    return p, n[0] // 8 * 1000000 // 44100
p, pipe = begins(number)
first = answers(p)
check("no number yet: as it was", pipe > 100000 and first[0] == pipe + 200000 and first[2] > 1000000, f"pipe {pipe}, {first}")
for us in 350000, 0, 91234, 10000000:
    says(struct.pack("<I", us))
    now = answers(p)
    check(f"the app says {us}", now[0] == pipe + us and now[2] == max(0, first[2] + 200000 - us) and sum(now[1:]) == sum(first[1:]), str(now))
for name, b in ("cut short", b"\1\2"), ("empty", b""), ("beyond belief", struct.pack("<I", 10000001)):
    says(b)
    check(f"a number {name}: as it was", (now := answers(p)) == first, str(now))
os.unlink(number)
check("the number gone: as it was", (now := answers(p)) == first, str(now))
p.kill()
p.wait()
while select.select([end], [], [], 0.2)[0]: os.read(end, 65536)
p, pipe = begins("")
check("nobody named a file: as it was", (now := answers(p))[0] == pipe + 200000, f"pipe {pipe}, {now}")
p.kill()
p.wait()
os.close(end)

fake = libs + "/fake_soloist"
data = work + "/data"
p = start(fake, "--version")
out, _ = p.communicate(timeout=30)
check("version", p.returncode == 0 and "0.0.0-fake" in out)
p = start(fake, "setup-api-key", "--data-dir", data, stdin=subprocess.PIPE)
p.communicate("k" * 40 + "\n", timeout=30)
check("key", p.returncode == 0 and open(data + "/fake-key-length").read() == "40")

e = ear(1)
p = start(fake, "-n", "Siren Test", "-D", data, "-C", work + "/cache", "-z", "300", "-w", "127.0.0.1:0", "--volume-passthrough",
          "--volume-normalization", "off", "-v")
lines = []
threading.Thread(target=lambda: [lines.append(l.rstrip()) for l in p.stdout], daemon=True).start()
def wait(pattern, s=20):
    end = time.time() + s
    while time.time() < end:
        for l in list(lines):
            if m := re.search(pattern, l): return m
        time.sleep(0.05)
    print("\n".join(lines))
m = wait(r"ZeroConf service on port (\d+) path (\S+)")
check("starts", bool(m))
check("starts itself again", bool(wait(r"helper ended 0\b", 1)))
check("not loopback socket named", bool(wait(rf"slr: listens {m[1]}\b", 1)))
urllib.request.build_opener(urllib.request.ProxyHandler({})).open(f"http://127.0.0.1:{m[1]}{m[2]}?action=getInfo", timeout=5).read()
time.sleep(9)
pid = int(open(data + "/soloist.pid").read())
os.kill(pid, signal.SIGTERM)
check("ends when asked", p.wait(10) == 0, f"exit {p.returncode}")
check("its files are gone", not os.path.exists(data + "/ws.port"))
time.sleep(1)
e.terminate()
h = json.loads(e.communicate(timeout=10)[0])
check("two songs", h["samples"] > 88200 * 8 and h["grid24"] == h["samples"] and h["grid16"] < h["samples"] * 0.02 and h["underruns"] == 0, str(h))
print("\n".join(l for l in lines if "slr:" in l))
shutil.rmtree(work)
print("failed:", bad)
sys.exit(bad)
