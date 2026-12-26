# The phone's reader (next/…/lyrics/VideoOcr.kt: Engine.detect, components, bands, recognize, ctcRead) step for step, on
# the same frames: phone.py <frames folder> <out.tsv>. Same models, pinned as there. A line: file, language, 1, ms, lines.
import sys, os, glob, hashlib, math, time, urllib.request
import numpy as np, onnxruntime as ort
from PIL import Image
from scipy import ndimage

REV = '7b02d0a30a07ba2b92ad1ff5a8941ae2c633de65'
FILES = {'det': ('detection/v3/det.onnx', 'ee40e80071ba3a320d4efda75f3e22047a7d049e9bf7bcaaf9daea23fc21b935'),
         'rec': ('languages/korean/rec.onnx', '322f140154c820fcb83c3d24cfe42c9ec70dd1a1834163306a7338136e4f1eaa'),
         'dict': ('languages/korean/dict.txt', 'a88071c68c01707489baa79ebe0405b7beb5cca229f4fc94cc3ef992328802d7')}
got = {}
for k, (f, sha) in FILES.items():
    b = urllib.request.urlopen(f'https://huggingface.co/monkt/paddleocr-onnx/resolve/{REV}/{f}', timeout=300).read()
    assert hashlib.sha256(b).hexdigest() == sha, k
    got[k] = b
det = ort.InferenceSession(got['det'], providers=['CPUExecutionProvider']); rec = ort.InferenceSession(got['rec'], providers=['CPUExecutionProvider'])
chars = [l.rstrip('\r') for l in got['dict'].decode('utf-8').splitlines()] + [' ']
print('kana in the phone\'s letters:', sum('ぁ' <= c <= 'ヿ' for c in chars), 'kanji:', sum('一' <= c <= '鿿' for c in chars))
M = np.array([.485, .456, .406], np.float32); S = np.array([.229, .224, .225], np.float32)

def resize(g, x, y, w, h, ow, oh):
    sy = np.clip((np.arange(oh) + .5) * h / oh - .5, 0, h - 1); sx = np.clip((np.arange(ow) + .5) * w / ow - .5, 0, w - 1)
    y0 = sy.astype(int); y1 = np.minimum(h - 1, y0 + 1); ay = (sy - y0)[:, None]
    x0 = sx.astype(int); x1 = np.minimum(w - 1, x0 + 1); ax = (sx - x0)[None]
    c = g[y:y + h, x:x + w].astype(np.float32)
    a = c[y0][:, x0] * (1 - ax) + c[y0][:, x1] * ax; b = c[y1][:, x0] * (1 - ax) + c[y1][:, x1] * ax
    return (a * (1 - ay) + b * ay).astype(np.float32)

def bands(m):
    n = m.sum(1); thin = max(1, int(n.max()) // 10); runs = []; a = -1
    for y in range(len(n) + 1):
        full = y < len(n) and n[y] > thin
        if full and a < 0: a = y
        if not full and a >= 0: runs.append((a, y - 1)); a = -1
    def box(a, b): xs = np.where(m[a:b + 1].any(0))[0]; return xs[0], a, xs[-1], b
    parts = [r for r in runs if r[1] - r[0] + 1 >= 3]
    if len(parts) < 2: return [box(0, len(n) - 1)]
    return [box(0 if i == 0 else (parts[i - 1][1] + r[0] + 1) // 2, len(n) - 1 if i == len(parts) - 1 else (r[1] + parts[i + 1][0]) // 2) for i, r in enumerate(parts)]

def detect(g):
    h, w = g.shape; sc = (960 if max(w, h) >= 840 else 640) / max(w, h)
    nw = max(32, math.floor(w * sc / 32 + .5) * 32); nh = max(32, math.floor(h * sc / 32 + .5) * 32)
    x = ((resize(g, 0, 0, w, h, nw, nh)[..., None] / 255 - M) / S).transpose(2, 0, 1)[None].astype(np.float32)
    p = det.run(None, {det.get_inputs()[0].name: x})[0][0, 0]
    lab, _ = ndimage.label(p > .3); out = []
    for i, sl in enumerate(ndimage.find_objects(lab)):
        m = lab[sl] == i + 1; bh, bw = m.shape
        if min(bh, bw) < 3 or p[sl][m].mean() < .6: continue
        for x0, y0, x1, y1 in bands(m):
            x0 += sl[1].start; x1 += sl[1].start; y0 += sl[0].start; y1 += sl[0].start
            cw, ch = x1 - x0 + 1, y1 - y0 + 1
            if min(cw, ch) < 3: continue
            d = cw * ch * 1.5 / (2 * (cw + ch))
            b = (int(max(0, x0 - d) * w / nw), int(max(0, y0 - d) * h / nh), min(w, math.ceil(min(nw, x1 + 1 + d) * w / nw)), min(h, math.ceil(min(nh, y1 + 1 + d) * h / nh)))
            if b[3] - b[1] >= 6 and b[2] - b[0] >= 6: out.append(b)
    return sorted(out, key=lambda b: (b[1] // 12, b[0]))

def read(g, b):
    cw, ch = b[2] - b[0], b[3] - b[1]; w = min(1600, max(16, math.ceil(48 * cw / ch)))
    v = (resize(g, b[0], b[1], cw, ch, w, 48) / 255 - .5) / .5
    o = rec.run(None, {rec.get_inputs()[0].name: np.stack([v] * 3)[None].astype(np.float32)})[0][0]
    s = ''; ps = []; low = 1.; last = -1
    for k, q in zip(o.argmax(1), o.max(1)):
        if k and k != last and k - 1 < len(chars):
            s += chars[k - 1]; ps.append(q)
            if chars[k - 1].strip(): low = min(low, q)
        last = k
    return ' '.join(s.split()), (float(np.mean(ps)) if ps else 0.), (low if ps else 0.)

with open(sys.argv[2], 'w', encoding='utf-8') as f:
    for path in sorted(glob.glob(sys.argv[1] + '/*.png')):
        g = np.asarray(Image.open(path).convert('L')); t = time.time()
        r = [read(g, b) for b in detect(g)]
        # (what the phone keeps: MEAN_CONF, MIN_CHAR; its Korean-only rule is applied when scoring, to both alike)
        f.write(f"{os.path.basename(path)[:-4]}\tphone\t1\t{int((time.time() - t) * 1000)}\t{' | '.join(s for s, c, m in r if c >= .75 and m >= .5)}\n")
