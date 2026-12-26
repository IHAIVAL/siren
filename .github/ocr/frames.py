# Lyric video frames whose words are known (made-up lines), squeezed as a video squeezes them: frames.py <out folder>
# Each shows the sung line, the Korean line under it and, on some, its sound in Hangul between them, as such videos do.
import sys, os, json, glob, subprocess, shutil
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

OUT = sys.argv[1]; os.makedirs(OUT, exist_ok=True)
KO = ['너의 목소리가 들려와 이 밤의 끝에서', '아무것도 모른 채로 웃고 있었지', '다시 한 번 손을 뻗어 봐도', '닿지 않는 별빛처럼 멀어져 가',
      '괜찮아 내일은 또 올 테니까', '사라지지 마 이대로 있어 줘', '흔들리는 불빛 아래 우리 둘', '젖은 우산을 접고 뛰었어',
      '잊었던 이름을 불러 보네', '창밖엔 첫눈이 쌓이고', '숨을 삼킨 채 널 바라봤어', '꿈에서 깬 뒤에도 따뜻했던']
JA = ['君の声が聞こえる この夜の果てで', '何も知らないまま笑っていた', 'もう一度手を伸ばしても', '届かない星の光のように遠ざかる',
      '大丈夫 明日はまた来るから', '消えないで このままでいて', '揺れる灯りの下で二人', '濡れた傘をたたんで走った',
      '忘れてた名前を呼んでみる', '窓の外には初雪が積もり', '息をのんで君を見つめた', '夢から覚めても暖かかった']
PR = ['키미노 코에가 키코에루', '나니모 시라나이 마마', '모오 이치도 테오 노바시테모', '토도카나이 호시노 히카리', '다이조부 아시타와 마타', '키에나이데 코노 마마데',
      '유레루 아카리노 시타데', '누레타 카사오 타탄데', '와스레테타 나마에오', '마도노 소토니와 하츠유키가', '이키오 논데 키미오', '유메카라 사메테모']
EN = ['I can hear your voice at the edge of the night', 'We were laughing without knowing why', 'Even if I reach my hand out again', 'You drift away like the light of a star',
      'It is all right, tomorrow will come', 'Do not fade, just stay like this', 'Under the trembling lamp, the two of us', 'I folded the wet umbrella and ran',
      'Calling out a name I had forgotten', 'The first snow gathers by the window', 'I held my breath and looked at you', 'Still warm after the dream was gone']

def font(*names):
    for n in names:
        got = sorted(glob.glob(f'/usr/share/fonts/**/{n}', recursive=True))
        if got: return got[0]
    sys.exit(f'no font of {names}')
BOLD = font('NotoSansCJK-Bold.ttc'); THIN = font('NotoSansCJK-Light.ttc', 'NotoSansCJK-Regular.ttc'); SERIF = font('NotoSerifCJK-Regular.ttc')
NANUM = font('NanumGothicBold.ttf')

def back(kind, k, w, h):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32); x = x / w; y = y / h
    rnd = np.random.RandomState(k * 7 + len(kind))
    if kind == 'dark': a = np.stack([20 + 30 * y, 22 + 25 * x, 40 + 40 * y], -1)
    elif kind == 'busy':   # patches of light and dark with sharp edges, as a drawn or filmed picture
        im = Image.new('RGB', (w, h), (90, 100, 120)); d = ImageDraw.Draw(im)
        for _ in range(90):
            cx, cy, r = rnd.randint(0, w), rnd.randint(0, h), rnd.randint(h // 30, h // 4)
            c = tuple(int(v) for v in rnd.randint(20, 235, 3))
            (d.ellipse if rnd.rand() < .5 else d.rectangle)((cx - r, cy - r * .7, cx + r, cy + r * .7), fill=c)
        a = np.asarray(im.filter(ImageFilter.GaussianBlur(h / 240)), np.float32)
    else: a = np.stack([150 + 60 * np.sin(6 * x + k), 150 + 50 * np.sin(5 * y + k), 170 + 50 * np.cos(4 * (x + y) - k)], -1)
    return Image.fromarray(np.clip(a + rnd.normal(0, 6, (h, w, 1)), 0, 255).astype(np.uint8))

# (name, picture behind, font, outline, letters in the colour)
STYLES = [('outline', 'busy', BOLD, 1, (255, 255, 255)), ('plaindark', 'dark', THIN, 0, (245, 245, 245)), ('serif', 'soft', SERIF, 1, (255, 255, 255)),
          ('nanum', 'soft', NANUM, 0, (255, 255, 255)), ('yellow', 'busy', BOLD, 1, (255, 232, 90))]
truth = {}; pics = []
for (w, h) in ((854, 480), (640, 360)):
    for name, bg, path, line, col in STYLES:
        for k in range(12):
            for kind in ('ja', 'en'):
                im = back(bg, k, w, h); d = ImageDraw.Draw(im)
                fs = int(h * .056); rows = []
                # (Nanum has no kana: the sung line keeps its own font there)
                rows.append((kind, (JA if kind == 'ja' else EN)[k], ImageFont.truetype(BOLD if path == NANUM else path, int(fs * .85), index=0)))
                if kind == 'ja' and k % 2: rows.append(('ko', PR[k], ImageFont.truetype(path, int(fs * .85), index=1 if path.endswith('ttc') else 0)))
                rows.append(('ko', KO[k], ImageFont.truetype(path, fs, index=1 if path.endswith('ttc') else 0)))
                yy = h * .92 - len(rows) * fs * 1.45
                for _, s, f in rows:
                    tw = d.textlength(s, font=f)
                    d.text(((w - tw) / 2, yy), s, font=f, fill=col, stroke_width=max(1, fs // 12) if line else 0, stroke_fill=(0, 0, 0)); yy += fs * 1.45
                key = f'{h}_{name}_{kind}_{k:02d}'
                truth[key] = [[a, b] for a, b, _ in rows]; pics.append((key, im))
    for bg in ('dark', 'busy', 'soft'):   # nothing written: what is read here is made up
        for k in range(6): key = f'{h}_none-{bg}_xx_{k:02d}'; truth[key] = []; pics.append((key, back(bg, k + 50, w, h)))
tmp = OUT + '-raw'; os.makedirs(tmp, exist_ok=True)
for key, im in pics:
    im.save(f'{tmp}/a.png')
    # a second of video of it at a lyric video's usual thrift, then a frame out of its middle
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-loop', '1', '-i', f'{tmp}/a.png', '-t', '1', '-r', '12', '-c:v', 'libx264', '-crf', '30', '-pix_fmt', 'yuv420p', f'{tmp}/a.mp4'], check=True)
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', f'{tmp}/a.mp4', '-vf', 'select=eq(n\\,6)', '-frames:v', '1', f'{OUT}/{key}.png'], check=True)
shutil.rmtree(tmp)
json.dump(truth, open(f'{OUT}/truth.json', 'w'), ensure_ascii=False, indent=0)
print(len(pics), 'frames')
