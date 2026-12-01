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
for repo in ['monkt/paddleocr-onnx', 'Mrdhnto/paddleocr-onnx']:
    try:
        info = json.loads(get(f'https://huggingface.co/api/models/{repo}'))
        files = [s['rfilename'] for s in info.get('siblings', [])]
        p('repo', repo, 'rev', info.get('sha'), 'license', (info.get('cardData') or {}).get('license'))
        for f in files: p('   ', f)
        if not chosen:
            def pick(pats):
                for pat in pats:
                    for f in files:
                        if re.search(pat, f, re.I): return f
            det = pick([r'v5.*mobile.*det.*\.onnx$', r'mobile.*det.*v5.*\.onnx$', r'detection/v5/det\.onnx$', r'v5.*det.*\.onnx$', r'det.*\.onnx$'])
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
    p('no video'); sys.exit(0)

# ---- frames -------------------------------------------------------------------------------------------------------
FD = '/tmp/frames'; os.makedirs(FD, exist_ok=True)
FPS = 2
subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', vfile, '-vf', f'fps={FPS}', os.path.join(FD, 'f%05d.png')], check=True)
frames = sorted(glob.glob(os.path.join(FD, '*.png')))
p('frames', len(frames))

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
