# Cover extension model comparison (user 2026-12-02, "모델도 좀 여러가지 골라봐"): each candidate fills the same covers
# above and below to 3:4, as the player does; a grid per cover, timings and sizes in results.md.
import io, os, sys, time, json, urllib.request, urllib.parse, traceback
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
UA = {"User-Agent": "siren-ci-probe/1.0"}
COVERS = {
    "person": "Albert_Einstein_Head.jpg",
    "portrait_painting": "Mona_Lisa,_by_Leonardo_da_Vinci,_from_C2RMF_retouched.jpg",
    "landscape": "Moraine_Lake_17092005.jpg",
    "painting": "Van_Gogh_-_Starry_Night_-_Google_Art_Project.jpg",
    "woodblock": "The_Great_Wave_off_Kanagawa.jpg",
}
MODELS = {
    "lama_fp32": "https://huggingface.co/Carve/LaMa-ONNX/resolve/c3c0c9e468934d62e79c329e35d82dd09ff8c444/lama_fp32.onnx",
    "opencv_lama": "https://huggingface.co/opencv/inpainting_lama/resolve/main/inpainting_lama_2025jan.onnx",
    "migan": "https://github.com/Sanster/models/releases/download/migan/migan_pipeline_v2.onnx",
}
log = open(os.path.join(OUT, "log.txt"), "w")
def say(*a):
    s = " ".join(str(x) for x in a); print(s); log.write(s + "\n"); log.flush()

def get(url, path):
    if os.path.exists(path): return path
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=300) as r, open(path, "wb") as f:
        f.write(r.read())
    return path

covers = {}
for k, fn in COVERS.items():
    try:
        p = get("https://commons.wikimedia.org/wiki/Special:FilePath/" + urllib.parse.quote(fn) + "?width=700", f"/tmp/cover_{k}.jpg")
        im = Image.open(p).convert("RGB")
        s = min(im.size); l = (im.width - s) // 2; t = (im.height - s) // 2
        covers[k] = im.crop((l, t, l + s, t + s)).resize((512, 512), Image.LANCZOS)
        covers[k].save(os.path.join(OUT, f"cover_{k}.jpg"), quality=90)
    except Exception as e:
        say("cover", k, "failed", e)

import onnxruntime as ort
sessions = {}
for k, url in MODELS.items():
    try:
        p = get(url, f"/tmp/{k}.onnx")
        sessions[k] = (ort.InferenceSession(p, providers=["CPUExecutionProvider"]), os.path.getsize(p))
        s = sessions[k][0]
        say("model", k, os.path.getsize(p), [(i.name, i.shape, i.type) for i in s.get_inputs()], [(o.name, o.shape, o.type) for o in s.get_outputs()])
    except Exception as e:
        say("model", k, "failed", e)
try:
    from onnxruntime.quantization import quantize_dynamic, QuantType
    if "lama_fp32" in sessions:
        q = "/tmp/lama_int8.onnx"
        quantize_dynamic("/tmp/lama_fp32.onnx", q, weight_type=QuantType.QUInt8)
        sessions["lama_int8"] = (ort.InferenceSession(q, providers=["CPUExecutionProvider"]), os.path.getsize(q))
        say("model lama_int8", os.path.getsize(q))
except Exception as e:
    say("int8 failed", e)

E = 86  # rows filled above and below at 512 wide: 512 + 2*86 = 684 ≈ 3:4

def run(name, img, mask):
    """img: HxWx3 uint8, mask: HxW bool (True = fill). Returns HxWx3 uint8."""
    s = sessions[name][0]
    ins = s.get_inputs()
    H, W = mask.shape
    feeds = {}
    for i in ins:
        n = i.name.lower()
        is_mask = "mask" in n
        if "uint8" in i.type:
            if is_mask:
                feeds[i.name] = (mask[None, None] * 255).astype(np.uint8)
            else:
                feeds[i.name] = img.transpose(2, 0, 1)[None].astype(np.uint8)
        else:
            if is_mask:
                feeds[i.name] = mask[None, None].astype(np.float32)
            else:
                feeds[i.name] = (img.transpose(2, 0, 1)[None].astype(np.float32) / 255.0)
    o = s.run(None, feeds)[0]
    o = o[0]
    if o.shape[0] == 3: o = o.transpose(1, 2, 0)
    o = o.astype(np.float32)
    if o.max() <= 1.5: o = o * 255.0
    return np.clip(o, 0, 255).astype(np.uint8)

def fill(name, cover):
    c = np.asarray(cover)
    out = np.zeros((512 + 2 * E, 512, 3), np.uint8)
    out[E:E + 512] = c
    # top: the cover's first 512-E rows under E empty rows
    for part in ("top", "bottom"):
        win = np.full((512, 512, 3), 127, np.uint8)
        m = np.zeros((512, 512), bool)
        if part == "top":
            win[E:] = c[:512 - E]; m[:E] = True
        else:
            win[:512 - E] = c[E:]; m[512 - E:] = True
        r = run(name, win, m)
        if name == "migan" and np.abs(r[m].astype(int) - 127).mean() < 3:
            # (the other mask convention: 255 = keep)
            r = run(name, win, ~m)
        if part == "top": out[:E] = r[:E]
        else: out[512 + E:] = r[512 - E:]
    return Image.fromarray(out)

def blur_c(cover):
    bg = cover.resize((512, 512 + 2 * E)).filter(ImageFilter.GaussianBlur(40))
    bg.paste(cover, (0, E))
    return bg

rows = []
font = ImageFont.load_default()
names = ["C_blur"] + list(sessions.keys())
for ck, cov in covers.items():
    tiles = []
    for n in names:
        t0 = time.time()
        try:
            im = blur_c(cov) if n == "C_blur" else fill(n, cov)
            dt = time.time() - t0
        except Exception as e:
            say("fill", n, ck, "failed", e, traceback.format_exc()[-400:])
            im = Image.new("RGB", (512, 512 + 2 * E), (40, 0, 0)); dt = -1
        rows.append((ck, n, round(dt, 2)))
        im = im.resize((256, (512 + 2 * E) // 2))
        lab = Image.new("RGB", (256, 24), (0, 0, 0))
        ImageDraw.Draw(lab).text((6, 5), f"{n}  {dt:.1f}s" if dt >= 0 else f"{n} failed", fill=(255, 255, 255), font=font)
        col = Image.new("RGB", (256, im.height + 24)); col.paste(lab, (0, 0)); col.paste(im, (0, 24))
        tiles.append(col)
    g = Image.new("RGB", (256 * len(tiles) + 4 * (len(tiles) - 1), tiles[0].height), (255, 255, 255))
    for i, t in enumerate(tiles): g.paste(t, (i * 260, 0))
    g.save(os.path.join(OUT, f"grid_{ck}.jpg"), quality=88)

with open(os.path.join(OUT, "results.md"), "w") as f:
    f.write("| model | size MB | " + " | ".join(covers.keys()) + " |\n|---|---|" + "---|" * len(covers) + "\n")
    for n in names:
        sz = sessions[n][1] / 1e6 if n in sessions else 0
        f.write(f"| {n} | {sz:.1f} | " + " | ".join(str(next((r[2] for r in rows if r[0] == ck and r[1] == n), "")) for ck in covers) + " |\n")
say("done")
