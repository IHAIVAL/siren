import subprocess, struct, math, os, base64
def pcm(f):
    b = subprocess.run(['ffmpeg','-v','error','-i',f,'-vn','-ac','1','-ar','48000','-f','s16le','-'],capture_output=True).stdout
    return struct.unpack('<%dh' % (len(b)//2), b)
def rms(x): return math.sqrt(sum(v*v for v in x)/max(1,len(x)))
for h in ['drawn48','drawn44','drawn22','lines','song','minute']:
    f = f'/tmp/out/p_{h}.mp4'
    if not os.path.exists(f): print('LOOK', h, 'missing'); continue
    x = pcm(f); n = len(x)
    w = 48  # 1 ms
    # the loud part begins and ends
    loud = [i for i in range(0, min(n, 48000*2) - 5*w, w) if rms(x[i:i+5*w]) > 6000]
    b = subprocess.run(['ffmpeg','-v','error','-i',f,'-t','2.5','-an','-vf','fps=30,crop=iw*0.2:ih*0.05:iw*0.4:ih*0.15,scale=1:1','-f','rawvideo','-pix_fmt','gray','-'],capture_output=True).stdout
    flash = [i for i,v in enumerate(b) if v > 200]
    print('LOOK', h, 'sound %.3f s' % (n/48000), 'first 50 ms %.0f, at 0.5 s %.0f, last 50 ms %.0f' % (rms(x[:2400]), rms(x[24000:26400]), rms(x[-2400:])),
          'loud from %.3f to %.3f s' % (loud[0]/48000, loud[-1]/48000+.005) if loud else 'no loud', 'flash from %.3f to %.3f s' % (flash[0]/30, (flash[-1]+1)/30) if flash else 'no flash')
pics = []
for h, at in [('drawn48',[0,1.1,3,6.1]),('lines',[0,1.1,7,13.9]),('linessilent',[0,1.1,5,8.9]),('song',[0,8,20,29.9])]:
    for t in at:
        o = f'/tmp/out/{h}_{t}.png'
        subprocess.run(['ffmpeg','-v','error','-y','-ss',str(t),'-i',f'/tmp/out/p_{h}.mp4','-vf','scale=180:320:force_original_aspect_ratio=decrease,pad=180:320','-frames:v','1',o])
        if os.path.exists(o): pics.append(o)
        else: print('LOOK no frame', h, t)
k = len(pics)
subprocess.run(['ffmpeg','-v','error','-y'] + sum([['-i',p] for p in pics],[]) + ['-filter_complex', ''.join(f'[{i}]' for i in range(k)) + f'xstack=inputs={k}:layout=' + '|'.join(f'{i%8*180}_{i//8*320}' for i in range(k)), '-frames:v','1','-q:v','5','/tmp/out/sheet.jpg'])
s = base64.b64encode(open('/tmp/out/sheet.jpg','rb').read()).decode()
for i in range(0, len(s), 200): print('SHEET ' + s[i:i+200])
