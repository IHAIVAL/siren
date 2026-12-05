#!/usr/bin/env python3
"""drive.py's pictures put side by side: per screen and section one sheet (each step: 0.20.0 left, Siren Next right), and
per recording one strip of frames (0.20.0 above, Siren Next below).

usage: compose.py <shots dir> <out dir>
out:   <out>/<conf>/<section>.jpg, <conf>/rec_<name>.jpg, <conf>/steps.tsv, <conf>/notes_<app>.txt, play_proof.txt
"""
import glob
import json
import os
import tempfile
import subprocess
import sys

from PIL import Image, ImageDraw

SRC, OUT = sys.argv[1:3]
SECTIONS = {"a": "pages_bar", "b": "open_slide", "c": "plateau_controls", "d": "lyrics", "e": "queue_info", "f": "cover", "g": "drag_down",
            "h": "handle_full", "j": "notification"}


KEY = ("a1_pages", "a2_scrolled", "c1_player", "d4_lyrics", "d7_lyrics_queue", "e1_strip_tap", "e2_swipe_up", "h1_full", "h2_full_lyrics")


def thumb(path, portrait_w=380, land_w=620):
    try:
        im = Image.open(path).convert("RGB")
    except Exception:  # noqa
        return None
    w = portrait_w if im.height >= im.width else land_w
    return im.resize((w, round(im.height * w / im.width)), Image.LANCZOS)


def blank(like, text):
    w, h = (like.size if like else (380, 820))
    im = Image.new("RGB", (w, h), (60, 60, 60))
    ImageDraw.Draw(im).text((12, 12), text, fill=(255, 255, 255))
    return im


def cell(step, old, new):
    a, b = thumb(old), thumb(new)
    if a is None and b is None:
        return None
    a = a or blank(b, "0.20.0: (none)")
    b = b or blank(a, "Next: (none)")
    h = max(a.height, b.height)
    im = Image.new("RGB", (a.width + b.width + 6, h + 22), (20, 20, 20))
    d = ImageDraw.Draw(im)
    d.text((4, 5), step + "   [0.20.0]", fill=(255, 220, 120))
    d.text((a.width + 10, 5), "[Next]", fill=(120, 220, 255))
    im.paste(a, (0, 22))
    im.paste(b, (a.width + 6, 22))
    return im


def sheet(cells, max_w=3100):
    rows, row, x = [], [], 0
    for c in cells:
        if row and x + c.width > max_w:
            rows.append(row)
            row, x = [], 0
        row.append(c)
        x += c.width + 10
    if row:
        rows.append(row)
    W = max(sum(c.width + 10 for c in r) for r in rows)
    H = sum(max(c.height for c in r) + 10 for r in rows)
    im = Image.new("RGB", (W, H), (0, 0, 0))
    y = 0
    for r in rows:
        x = 0
        for c in r:
            im.paste(c, (x, y))
            x += c.width + 10
        y += max(c.height for c in r) + 10
    return im


def strip(mp4, out_png, land):
    if not os.path.isfile(mp4) or os.path.getsize(mp4) < 2000:
        return None
    sc = "scale=300:-2" if land else "scale=180:-2"
    cols = 8 if land else 15
    rows = 2 if land else 1
    fps = 5
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-ss", "1.0", "-t", "3.2" if land else "3.0", "-i", mp4, "-vf", "fps=%d,%s,tile=%dx%d" % (fps, sc, cols, rows),
                    "-frames:v", "1", out_png], timeout=120)
    try:
        return Image.open(out_png).convert("RGB")
    except Exception:  # noqa
        return None


for conf_dir in sorted(glob.glob(os.path.join(SRC, "*_up")) + glob.glob(os.path.join(SRC, "*_side"))):
    conf = os.path.basename(conf_dir)
    land = conf.endswith("_side")
    dst = os.path.join(OUT, conf)
    os.makedirs(dst, exist_ok=True)
    steps = {}
    rows = []
    for app in ("old", "next"):
        p = os.path.join(conf_dir, app, "steps.json")
        if os.path.isfile(p):
            for s in json.load(open(p, encoding="utf-8")):
                steps.setdefault(s["step"], {})[app] = s
        n = os.path.join(conf_dir, app, "notes.txt")
        if os.path.isfile(n):
            open(os.path.join(dst, "notes_%s.txt" % app), "w", encoding="utf-8").write(open(n, encoding="utf-8").read())
        pp = os.path.join(conf_dir, app, "play_proof.txt")
        if os.path.isfile(pp):
            open(os.path.join(OUT, "play_proof.txt"), "w", encoding="utf-8").write(open(pp, encoding="utf-8", errors="replace").read())
    by_sec = {}
    for step in sorted(steps, key=lambda s: (s[0], int("".join(ch for ch in s.split("_")[0][1:] if ch.isdigit()) or 0), s)):
        c = cell(step, os.path.join(conf_dir, "old", step + ".png"), os.path.join(conf_dir, "next", step + ".png"))
        if c is not None:
            by_sec.setdefault(step[0], []).append(c)
        for app in ("old", "next"):
            s = steps[step].get(app)
            if s:
                st = " ".join("%s=%s" % i for i in sorted(s["state"].items()))
                rc = " ".join("%s=%s" % (k, ",".join(str(x) for x in v)) for k, v in sorted(s["rects"].items()))
                rows.append("\t".join((step, app, s.get("what", ""), st, rc)))
    # the steps looked at closely, at full size (0.20.0 left, Siren Next right)
    for step in KEY:
        a, b = os.path.join(conf_dir, "old", step + ".png"), os.path.join(conf_dir, "next", step + ".png")
        if not (os.path.isfile(a) and os.path.isfile(b)):
            continue
        try:
            ia, ib = Image.open(a).convert("RGB"), Image.open(b).convert("RGB")
        except Exception:  # noqa
            continue
        im = Image.new("RGB", (ia.width + ib.width + 8, max(ia.height, ib.height)), (255, 0, 255))
        im.paste(ia, (0, 0))
        im.paste(ib, (ia.width + 8, 0))
        im.save(os.path.join(dst, "full_%s.jpg" % step), quality=82)
    for sec, cells in by_sec.items():
        sheet(cells).save(os.path.join(dst, "%s_%s.jpg" % (sec, SECTIONS.get(sec, sec))), quality=72)
    open(os.path.join(dst, "steps.tsv"), "w", encoding="utf-8").write("\n".join(rows) + "\n")
    names = sorted({os.path.basename(p)[:-4] for p in glob.glob(os.path.join(conf_dir, "*", "*.mp4"))})
    for name in names:
        a = strip(os.path.join(conf_dir, "old", name + ".mp4"), os.path.join(tempfile.gettempdir(), "strip_a.png"), land)
        b = strip(os.path.join(conf_dir, "next", name + ".mp4"), os.path.join(tempfile.gettempdir(), "strip_b.png"), land)
        if a is None and b is None:
            continue
        a = a or blank(b, "0.20.0: (no recording)")
        b = b or blank(a, "Next: (no recording)")
        im = Image.new("RGB", (max(a.width, b.width), a.height + b.height + 48), (20, 20, 20))
        d = ImageDraw.Draw(im)
        d.text((4, 5), name + "   [0.20.0]", fill=(255, 220, 120))
        im.paste(a, (0, 22))
        d.text((4, a.height + 27), "[Next]", fill=(120, 220, 255))
        im.paste(b, (0, a.height + 46))
        im.save(os.path.join(dst, "rec_%s.jpg" % name), quality=72)
    print(conf, len(steps), "steps,", len(names), "recordings")
for f in glob.glob(os.path.join(SRC, "*.txt")):
    open(os.path.join(OUT, os.path.basename(f)), "w", encoding="utf-8").write(open(f, encoding="utf-8", errors="replace").read())
