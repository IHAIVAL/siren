#!/usr/bin/env python3
"""Gets the few files of Debian 13's C library that a Linux program needs, and fits libc to Android's app sandbox.

prepare.py ARCH OUT [--licences DIR] [--root DIR]     ARCH arm64 or x86_64 (x86_64 only for the Android emulator)

The packages come from Debian (addresses and SHA-256 in packages.json; a file that differs is refused). Nothing of them is
in this repository. They go into the APK under names Android unpacks (lib….so); the app links them back to the names
glibc's loader looks for. --root takes the files from an unpacked Debian instead, for work without Debian's servers. --licences writes what the APK
has to say about them. Exit code 3: Debian's servers cannot be reached.

What is changed, and nothing else (written into soloist-runtime.txt, which goes into the APK):
  1. libc.so.6: the path "/etc/resolv.conf" becomes "/proc/self/cwd/r", of the same length: Android has no such file,
     the app writes the phone's name servers into "r" in the folder the program is started in.
  2. libc.so.6: the system call set_robust_list, made by every new thread and every forked child while all signals are
     blocked, is answered "no such call" in place. Android's app sandbox refuses it with a signal, and a refused call
     while that signal is blocked ends the process. (Robust mutexes shared between processes no longer notice a dead
     owner; nothing here uses them.)
"""
import argparse, hashlib, io, json, os, shutil, struct, sys, tarfile, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
OFFLINE = 3
# name in Debian -> name in the APK. The loader's own name differs between the two architectures
FILES = {
    "libc.so.6": "libglibc_c.so",
    "libm.so.6": "libglibc_m.so",
    "libpthread.so.0": "libglibc_pthread.so",
    "libdl.so.2": "libglibc_dl.so",
    "librt.so.1": "libglibc_rt.so",
    "libgcc_s.so.1": "libglibc_gcc_s.so",
    "libatomic.so.1": "libglibc_atomic.so",
}
ARCH = {
    "arm64": ("aarch64-linux-gnu", "ld-linux-aarch64.so.1"),
    "x86_64": ("x86_64-linux-gnu", "ld-linux-x86-64.so.2"),
}


def sha(b):
    return hashlib.sha256(b).hexdigest()


def ar_members(b):
    assert b[:8] == b"!<arch>\n", "not a .deb"
    at = 8
    while at + 60 <= len(b):
        name, size = b[at:at + 16].decode().strip().rstrip("/"), int(b[at + 48:at + 58])
        yield name, b[at + 60:at + 60 + size]
        at += 60 + size + (size & 1)


def deb_files(b):
    """path -> bytes, links followed inside the package"""
    data = next(d for n, d in ar_members(b) if n.startswith("data.tar"))
    t = tarfile.open(fileobj=io.BytesIO(data), mode="r:*")
    out, links = {}, {}
    for m in t:
        p = m.name.lstrip("./")
        if m.isreg(): out[p] = t.extractfile(m).read()
        elif m.issym(): links[p] = os.path.normpath(os.path.join(os.path.dirname(p), m.linkname))
    for p, to in links.items():
        if to in out: out[p] = out[to]
    return out


def fetch(p):
    last = None
    for url in p["urls"]:
        try:
            b = urllib.request.urlopen(url, timeout=60).read()
        except Exception as e:
            last = e
            continue
        if sha(b) != p["sha256"]:
            sys.exit(f"{url}: SHA-256 {sha(b)}, expected {p['sha256']}")
        return b
    print(f"{p['name']}: {last}", file=sys.stderr)
    sys.exit(OFFLINE)


def once(b, old, new, what):
    assert len(old) == len(new)
    if b.count(old) != 1: sys.exit(f"{what}: found {b.count(old)} times, expected once")
    return b.replace(old, new)


def no_robust_list(b, arch):
    """set_robust_list's system call instruction -> the result "no such call" (-38)"""
    b, done = bytearray(b), []
    if arch == "arm64":
        MOV, SVC, NEW = 0xD2800C68, 0xD4000001, 0x928004A0  # mov x8,#99 / svc #0 / mov x0,#-38
        for at in range(0, len(b) - 32, 4):
            if struct.unpack_from("<I", b, at)[0] != MOV: continue
            for k in range(1, 7):
                if struct.unpack_from("<I", b, at + 4 * k)[0] == SVC:
                    struct.pack_into("<I", b, at + 4 * k, NEW)
                    done.append(at + 4 * k)
                    break
    else:
        old = bytes.fromhex("b8110100000f05")  # mov $273,%eax / syscall
        new = bytes.fromhex("48c7c0daffffff")  # mov $-38,%rax
        at = b.find(old)
        while at >= 0:
            b[at:at + len(old)] = new
            done.append(at)
            at = b.find(old, at)
    if len(done) != 2: sys.exit(f"set_robust_list: {len(done)} calls in libc, expected 2")
    return bytes(b), done


def main():
    a = argparse.ArgumentParser()
    a.add_argument("arch", choices=ARCH)
    a.add_argument("out")
    a.add_argument("--root")
    a.add_argument("--licences", help="folder for the packages' copyright files")
    o = a.parse_args()
    triple, loader = ARCH[o.arch]
    names = {**FILES, loader: "libglibc_ld.so"}
    got, papers, lines = {}, {}, []
    if o.root:
        for n in names:
            p = os.path.join(o.root, "usr/lib", triple, n)
            if os.path.exists(p): got[n] = open(p, "rb").read()
            else: print("not there:", n)
    else:
        for p in json.load(open(os.path.join(HERE, "packages.json")))[o.arch]:
            f = deb_files(fetch(p))
            lines.append(f"{p['name']} {p['version']} ({p['licence']})\n  {p['urls'][0]}\n  SHA-256 {p['sha256']}\n  source: {p['source']}")
            for path, b in f.items():
                if os.path.basename(path) in names and "/gconv/" not in path: got[os.path.basename(path)] = b
                if path.endswith("/copyright"): papers[p["name"]] = b
        gone = [n for n in names if n not in got]
        if gone: sys.exit(f"missing: {gone}")
    libc = once(got["libc.so.6"], b"\0/etc/resolv.conf\0", b"\0/proc/self/cwd/r\0", "resolv.conf")
    got["libc.so.6"], sites = no_robust_list(libc, o.arch)
    os.makedirs(o.out, exist_ok=True)
    for n, b in got.items():
        with open(os.path.join(o.out, names[n]), "wb") as w: w.write(b)
        os.chmod(os.path.join(o.out, names[n]), 0o755)
        lines.append(f"{names[n]} = {n}  SHA-256 {sha(b)}")
    lines.append("changed in libc.so.6: the path of resolv.conf; set_robust_list answered in place at " + ", ".join(hex(s) for s in sites))
    print("\n".join(lines))
    if o.licences: notices(o.licences, lines, papers)


def notices(to, lines, papers):
    """What the APK says about these files (Settings > 정보 > 오픈소스 라이선스), beside the GPL-3.0 it holds anyway"""
    os.makedirs(to, exist_ok=True)
    shutil.copy(os.path.join(HERE, "../../licenses/texts/LGPL-2.1.txt"), to)
    shutil.copy(os.path.join(HERE, "licences/libgcc-libatomic.txt"), to) # (Debian keeps it in a package of its own: gcc-14-base)
    if "libc6" in papers:
        with open(os.path.join(to, "glibc.txt"), "wb") as w: w.write(papers["libc6"])
    changed = __doc__.split("What is changed, and nothing else (written into soloist-runtime.txt, which goes into the APK):\n")[1]
    with open(os.path.join(to, "soloist-runtime.txt"), "w", encoding="utf-8") as w:
        w.write("""The Linux libraries inside Siren for Android, with which it starts a program made for Linux. The four libsoloist….so are Siren's own
(Siren-MIT.txt). The libglibc_….so are Debian 13's:

The GNU C Library (glibc), under the GNU Lesser General Public License 2.1 or later (LGPL-2.1.txt), with parts under other
licences (glibc.txt).
libgcc_s and libatomic of GCC, unchanged, under the GNU General Public License 3.0 (GPL-3.0.txt) with the GCC Runtime Library
Exception 3.1 (libgcc-libatomic.txt).

They come WITHOUT ANY WARRANTY. Debian keeps their source at the addresses below. What changes them is soloist-runtime/glibc/prepare.py
in Siren's source, https://github.com/IHAIVAL/siren. With it you can put a glibc of your own in their place.

What is changed, and nothing else:
""" + changed + "\n" + "\n".join(lines) + "\n")


if __name__ == "__main__":
    main()
