# OCR probe (thread "Extract burned-in video lyric translations", 2026-12-01): what the app will do on the phone,
# run once on CI where YouTube and Hugging Face can be reached: list the PaddleOCR ONNX files and their SHA-256, ask
# YouTube's player API for the video's streams the way the app will, download a small video-only stream, and read the
# Korean lines burned into its frames with the same steps the app's Kotlin code uses.
import sys, os, json, hashlib, subprocess, time, glob, re, urllib.request, math
import numpy as np, onnxruntime as ort
from PIL import Image, ImageDraw

OUT = sys.argv[1]; VID = sys.argv[2]
os.makedirs(OUT, exist_ok=True)
log = open(os.path.join(OUT, 'probe.txt'), 'w')
def p(*a):
    s = ' '.join(str(x) for x in a); print(s); log.write(s + '\n'); log.flush()

def get(url, data=None, headers=None, timeout=30):
    req = urllib.request.Request(url, data=data, headers=headers or {'User-Agent': 'Mozilla/5.0'})
    with urllib.request.urlopen(req, timeout=timeout) as r: return r.read()

# ---- models -------------------------------------------------------------------------------------------------------
MD = '/tmp/ocrmodels'; os.makedirs(MD, exist_ok=True)
chosen = {}
for repo in ['monkt/paddleocr-onnx', 'ilaylow/PP_OCRv5_mobile_onnx', 'AIPLUX/paddleocr-ppocrv5-onnx', 'marsena/paddleocr-onnx-models', 'LunarOilRig/paddleocr-onnx', 'snowfluke/ppu-paddle-ocr-models']:
    try:
        info = json.loads(get(f'https://huggingface.co/api/models/{repo}?blobs=true'))
        files = [s['rfilename'] for s in info.get('siblings', [])]
        sizes = {s['rfilename']: s.get('size') for s in info.get('siblings', [])}
        p('repo', repo, 'rev', info.get('sha'), 'license', (info.get('cardData') or {}).get('license'))
        for f in files: p('   ', f, sizes.get(f))
        if not chosen and repo == 'monkt/paddleocr-onnx':
            def pick(pats):
                for pat in pats:
                    for f in files:
                        if re.search(pat, f, re.I): return f
            det = pick([r'detection/v3/det\.onnx$', r'v5.*mobile.*det.*\.onnx$', r'mobile.*det.*v5.*\.onnx$', r'detection/v5/det\.onnx$', r'v5.*det.*\.onnx$', r'det.*\.onnx$'])
            rec = pick([r'korean.*v5.*\.onnx$', r'korean/.*rec.*\.onnx$', r'korean.*\.onnx$'])
            dic = pick([r'korean.*dict.*\.txt$', r'korean/.*\.txt$', r'korean.*\.txt$'])
            if det and rec and dic: chosen = dict(repo=repo, rev=info.get('sha'), det=det, rec=rec, dict=dic)
    except Exception as e:
        p('repo', repo, 'error', e)
p('chosen', json.dumps(chosen))
paths = {}
for k in ('det', 'rec', 'dict'):
    url = f"https://huggingface.co/{chosen['repo']}/resolve/{chosen['rev']}/{chosen[k]}"
    dst = os.path.join(MD, k + os.path.splitext(chosen[k])[1])
    if not os.path.exists(dst): open(dst, 'wb').write(get(url, timeout=300))
    b = open(dst, 'rb').read()
    p('file', k, url, len(b), hashlib.sha256(b).hexdigest())
    paths[k] = dst

det = ort.InferenceSession(paths['det'], providers=['CPUExecutionProvider'])
rec = ort.InferenceSession(paths['rec'], providers=['CPUExecutionProvider'])
for s, n in ((det, 'det'), (rec, 'rec')):
    for i in s.get_inputs(): p(n, 'in', i.name, i.shape, i.type)
    for o in s.get_outputs(): p(n, 'out', o.name, o.shape, o.type)
chars = [l.rstrip('\r\n') for l in open(paths['dict'], encoding='utf-8')]
p('dict lines', len(chars), 'first', chars[:20])

MEAN = np.array([0.485, 0.456, 0.406], np.float32); STD = np.array([0.229, 0.224, 0.225], np.float32)

def detect(rgb):
    h, w = rgb.shape[:2]
    scale = 640.0 / max(h, w)  # long side 640
    nh = max(32, int(round(h * scale / 32)) * 32); nw = max(32, int(round(w * scale / 32)) * 32)
    im = np.asarray(Image.fromarray(rgb).resize((nw, nh), Image.BILINEAR), np.float32)[..., ::-1] / 255.0  # BGR
    x = ((im - MEAN) / STD).transpose(2, 0, 1)[None].astype(np.float32)
    prob = det.run(None, {det.get_inputs()[0].name: x})[0][0, 0]
    from scipy import ndimage
    lab, n = ndimage.label(prob > 0.3)
    boxes = []
    for i, sl in enumerate(ndimage.find_objects(lab)):
        if sl is None: continue
        ys, xs = sl
        bh, bw = ys.stop - ys.start, xs.stop - xs.start
        if min(bh, bw) < 3: continue
        score = float(prob[sl][lab[sl] == i + 1].mean())
        if score < 0.6: continue
        d = bw * bh * 1.5 / (2 * (bw + bh))
        x0 = max(0, (xs.start - d) * w / nw); x1 = min(w, (xs.stop + d) * w / nw)
        y0 = max(0, (ys.start - d) * h / nh); y1 = min(h, (ys.stop + d) * h / nh)
        if y1 - y0 < 6: continue
        boxes.append((x0, y0, x1, y1, score))
    return boxes

def recognize(rgb, b):
    b = list(b)
    x0, y0, x1, y1 = [int(round(v)) for v in b[:4]]
    crop = rgb[y0:y1, x0:x1]
    ch, cw = crop.shape[:2]
    nw = max(8, int(math.ceil(48.0 * cw / ch)))
    im = np.asarray(Image.fromarray(crop).resize((nw, 48), Image.BILINEAR), np.float32)[..., ::-1] / 255.0
    x = ((im - 0.5) / 0.5).transpose(2, 0, 1)[None].astype(np.float32)
    out = rec.run(None, {rec.get_inputs()[0].name: x})[0][0]  # [T, C]
    idx = out.argmax(1); pr = out.max(1)
    s = []; ps = []; last = -1
    for k, (i, q) in enumerate(zip(idx, pr)):
        if i != 0 and i != last:
            s.append(chars[i - 1] if i - 1 < len(chars) else ' '); ps.append(q)
        last = i
    return ''.join(s), float(np.mean(ps)) if ps else 0.0, out.shape

def hangul_share(s):
    letters = [c for c in s if c.isalpha()]
    if not letters: return 0
    return sum(1 for c in letters if '가' <= c <= '힣') / len(letters)


def hangul_share(s):
    letters = [c for c in s if c.isalpha()]
    if not letters: return 0
    return sum(1 for c in letters if '\uac00' <= c <= '\ud7a3') / len(letters)

# ---- synthetic frames: Korean lines over a moving picture, as a lyric video shows them ------------------------------
from PIL import ImageFont, ImageFilter
FONT = None
for f in glob.glob('/usr/share/fonts/**/NotoSansCJK*Bold*.tt*', recursive=True) + glob.glob('/usr/share/fonts/**/NotoSansCJK*.tt*', recursive=True):
    FONT = f; break
p('font', FONT)
KO = ['너의 목소리가 들려와 이 밤의 끝에서', '아무것도 모른 채로 웃고 있었지', '다시 한 번 손을 뻗어 봐도', '닿지 않는 별빛처럼 멀어져 가', '괜찮아 내일은 또 올 테니까', '사라지지 마 이대로 있어 줘']
JA = ['君の声が聞こえる この夜の果てで', '何も知らないまま笑っていた', 'もう一度手を伸ばしても', '届かない星の光のように遠ざかる', '大丈夫 明日はまた来るから', '消えないで このままでいて']
def bg(t, w, h):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    r = 120 + 100 * np.sin(x / 90 + t) * np.cos(y / 70 - t / 2)
    g = 110 + 90 * np.sin(y / 50 + t / 3)
    b = 130 + 100 * np.cos((x + y) / 120 - t)
    im = np.clip(np.stack([r, g, b], -1) + np.random.RandomState(int(t * 10)).normal(0, 12, (h, w, 3)), 0, 255).astype(np.uint8)
    return Image.fromarray(im).filter(ImageFilter.GaussianBlur(1))
def frame(t, k, w, h, style):
    im = bg(t, w, h); dr = ImageDraw.Draw(im)
    fs = int(h * 0.058)
    fk = ImageFont.truetype(FONT, fs); fj = ImageFont.truetype(FONT, int(fs * 0.8))
    def put(txt, y, f):
        tw = dr.textlength(txt, font=f); x = (w - tw) / 2
        if style == 'outline': dr.text((x, y), txt, font=f, fill=(255, 255, 255), stroke_width=max(1, fs // 12), stroke_fill=(0, 0, 0))
        else: dr.text((x, y), txt, font=f, fill=(255, 255, 255))
    put(JA[k], h * 0.74, fj); put(KO[k], h * 0.84, fk)
    return im
def lev(a, b):
    d = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, d[0] = d[0], i
        for j, cb in enumerate(b, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (ca != cb))
    return d[len(b)]
for (w, h) in ((854, 480), (640, 360)):
    for style in ('outline', 'plain'):
        for gray in (False, True):
            acc = []; t0 = time.time(); n = 0
            for k in range(len(KO)):
                for j in range(2):
                    im = frame(k * 4 + j * 1.7, k, w, h, style)
                    if gray: im = im.convert('L').convert('RGB')
                    rgb = np.asarray(im); n += 1
                    texts = [(recognize(rgb, b), b) for b in sorted(detect(rgb), key=lambda b: (round(b[1] / 20), b[0]))]
                    ko = ' '.join(s for (s, q, _), b in texts if hangul_share(s) >= 0.5 and q >= 0.7)
                    acc.append(1 - lev(ko.replace(' ', ''), KO[k].replace(' ', '')) / len(KO[k].replace(' ', '')))
                    if j == 0 and k < 2: p(f'  {w}x{h} {style} gray={gray}:', ' || '.join(f'{s} ({q:.2f})' for (s, q, _), b in texts))
                    if j == 0 and k == 0: im.save(os.path.join(OUT, f'synth_{h}_{style}_{int(gray)}.jpg'), quality=75)
            p(f'synth {w}x{h} {style} gray={gray}: char accuracy {np.mean(acc):.3f} min {np.min(acc):.3f}, {round((time.time() - t0) / n, 3)} s/frame')
# ---- YouTube player API, the app's way ----------------------------------------------------------------------------
CLIENTS = {
    'ANDROID_VR': dict(clientName='ANDROID_VR', clientVersion='1.65.10', deviceMake='Oculus', deviceModel='Quest 3',
                       androidSdkVersion=32, osName='Android', osVersion='12L', hl='ko', gl='KR'),
    'ANDROID_VR_62': dict(clientName='ANDROID_VR', clientVersion='1.62.27', deviceMake='Oculus', deviceModel='Quest 3',
                          androidSdkVersion=32, osName='Android', osVersion='12L', hl='ko', gl='KR'),
    'IOS': dict(clientName='IOS', clientVersion='20.10.4', deviceMake='Apple', deviceModel='iPhone16,2', osName='iPhone',
                osVersion='18.3.2.22D82', hl='ko', gl='KR'),
}
UA = {'ANDROID_VR': 'com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip',
      'ANDROID_VR_62': 'com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip',
      'IOS': 'com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)'}
stream = None
for name, c in CLIENTS.items():
    try:
        body = json.dumps({'context': {'client': c}, 'videoId': VID, 'contentCheckOk': True, 'racyCheckOk': True}).encode()
        r = json.loads(get('https://www.youtube.com/youtubei/v1/player?prettyPrint=false', data=body,
                           headers={'Content-Type': 'application/json', 'User-Agent': UA[name], 'Origin': 'https://www.youtube.com'}))
        ps = r.get('playabilityStatus', {})
        vd = r.get('videoDetails', {})
        fm = (r.get('streamingData') or {}).get('adaptiveFormats', [])
        p('client', name, ps.get('status'), ps.get('reason'), '|', vd.get('title'), '|', vd.get('author'), vd.get('lengthSeconds'), 'formats', len(fm))
        for f in fm:
            if f.get('mimeType', '').startswith('video/'):
                p('   ', f.get('itag'), f.get('mimeType'), f.get('width'), f.get('height'), f.get('contentLength'), 'url' if 'url' in f else 'cipher')
        if stream is None:
            cands = [f for f in fm if 'url' in f and f.get('mimeType', '').startswith('video/mp4') and 'avc1' in f.get('mimeType', '') and (f.get('height') or 0) <= 480]
            cands.sort(key=lambda f: -(f.get('height') or 0))
            if cands:
                f = cands[0]
                try:
                    t = time.time(); b = get(f['url'] + '&range=0-999999', headers={'User-Agent': UA[name]}, timeout=60)
                    p('   test download', len(b), 'bytes in', round(time.time() - t, 2), 's')
                    stream = (name, f)
                except Exception as e: p('   test download failed', e)
        if name == 'ANDROID_VR':
            json.dump(r.get('videoDetails', {}), open(os.path.join(OUT, 'video.json'), 'w'), ensure_ascii=False, indent=1)
    except Exception as e:
        p('client', name, 'error', e)

vfile = '/tmp/v.mp4'
if stream:
    name, f = stream
    size = int(f.get('contentLength') or 0)
    t = time.time()
    with open(vfile, 'wb') as o:
        pos = 0
        while pos < size:
            end = min(size, pos + 4_000_000) - 1
            o.write(get(f['url'] + f'&range={pos}-{end}', headers={'User-Agent': UA[name]}, timeout=120)); pos = end + 1
    p('downloaded', name, f.get('itag'), f.get('height'), size, 'bytes in', round(time.time() - t, 1), 's')
else:
    p('no stream from the player API; trying yt-dlp')
    subprocess.run(['yt-dlp', '-f', 'bv*[height<=480][vcodec^=avc1]/bv*[height<=480]', '-o', vfile, '--print-to-file', '%(title)s | %(channel)s | %(duration)s', os.path.join(OUT, 'ytdlp.txt'),
                    '--no-playlist', f'https://www.youtube.com/watch?v={VID}'], check=False)
if not os.path.exists(vfile) or os.path.getsize(vfile) < 1000:
    p('no video')

if os.path.exists(vfile) and os.path.getsize(vfile) > 1000:
    # ---- frames -------------------------------------------------------------------------------------------------------
    FD = '/tmp/frames'; os.makedirs(FD, exist_ok=True)
    FPS = 2
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', vfile, '-vf', f'fps={FPS}', os.path.join(FD, 'f%05d.png')], check=True)
    frames = sorted(glob.glob(os.path.join(FD, '*.png')))
    p('frames', len(frames))

    t0 = time.time(); prev = None; rows = []
    for k, fpath in enumerate(frames):
        rgb = np.asarray(Image.open(fpath).convert('RGB'))
        boxes = detect(rgb)
        texts = []
        for b in sorted(boxes, key=lambda b: (round(b[1] / 20), b[0])):
            s, q, shp = recognize(rgb, b)
            if k == 0 and not texts: p('rec out shape', shp)
            texts.append((s, q, b))
        ts = k / FPS
        rows.append((ts, texts))
        line = ' || '.join(f'{s} ({q:.2f}, y{int(b[1])}-{int(b[3])}, ko{hangul_share(s):.1f})' for s, q, b in texts)
        p(f'{int(ts // 60)}:{ts % 60:04.1f}', line)
        if k % 30 == 0:
            im = Image.open(fpath).convert('RGB'); dr = ImageDraw.Draw(im)
            for s, q, b in texts: dr.rectangle(b[:4], outline=(255, 0, 0), width=2)
            im.save(os.path.join(OUT, f'frame_{k // FPS:04d}.jpg'), quality=70)
    p('ocr time', round(time.time() - t0, 1), 's for', len(frames), 'frames')
