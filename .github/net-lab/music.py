#!/usr/bin/env python3
"""The music folder of net-lab: python3 music.py <dir>. Needs ffmpeg. Names, tags and sizes are fixed."""
import os, subprocess, sys, unicodedata
root = sys.argv[1]
big = int(sys.argv[2]) if len(sys.argv) > 2 else 5000

def ff(out, secs, tags=None, codec=(), cover=None, freq=440, noise=False):
    os.makedirs(os.path.dirname(out), exist_ok=True)
    src = f"anoisesrc=d={secs}:a=0.2:r=44100:seed=7" if noise else f"sine=frequency={freq}:duration={secs}:sample_rate=44100"
    c = ["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", src]
    if cover: c += ["-i", cover, "-map", "0:a", "-map", "1:v", "-c:v", "copy", "-disposition:v", "attached_pic"]
    for k, v in (tags or {}).items(): c += ["-metadata", f"{k}={v}"]
    subprocess.run(c + list(codec) + [out], check=True)

def lrc(path, text, enc="utf-8"):
    with open(path, "wb") as f: f.write(text.encode(enc))

os.makedirs(root, exist_ok=True)
pic = os.path.join(root, "..", "pic.jpg")
subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc=size=900x900:duration=1", "-frames:v", "1", pic], check=True)
K = os.path.join(root, "아이유", "꽃갈피 둘")
ff(f"{K}/01 - 가을 아침.flac", 40, dict(title="가을 아침", artist="아이유", album="꽃갈피 둘", album_artist="아이유", track="1/2", disc="1"), ["-c:a", "flac", "-ar", "96000", "-sample_fmt", "s32"], noise=True)
ff(f"{K}/02 - 비밀의 화원.mp3", 30, dict(title="비밀의 화원", artist="아이유", album="꽃갈피 둘", album_artist="아이유", track="2/2"), ["-b:a", "192k", "-id3v2_version", "3"])
subprocess.run(["cp", pic, f"{K}/cover.jpg"], check=True)
lrc(f"{K}/01 - 가을 아침.lrc", "[ti:가을 아침]\n[00:01.00]이른 아침 작은 새들\n[00:05.50]노랫소리 들려오면\n[00:10.00]언제나 그랬듯 아쉽게 잠을 깬다\n")
lrc(f"{K}/02 - 비밀의 화원.lrc", "[00:01.00]바람을 타고 날아오르는\n[00:04.00]새들은 걱정 없이\n", "cp949")
J = os.path.join(root, "ヨルシカ", "だから僕は音楽を辞めた")
ff(f"{J}/1-01 藍二乗.m4a", 30, dict(title="藍二乗", artist="ヨルシカ", album="だから僕は音楽を辞めた", track="1", disc="1"), ["-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart"])
ff(f"{J}/1-02 八月、某、月明かり #1 100%.ogg", 20, dict(title="八月、某、月明かり", artist="ヨルシカ", album="だから僕は音楽を辞めた", track="2"), ["-c:a", "libvorbis"])
ff(f"{J}/1-03 embedded.mp3", 20, dict(title="詩書きとコーヒー", artist="ヨルシカ", album="だから僕は音楽を辞めた", track="3"), ["-b:a", "128k", "-id3v2_version", "3", "-c:v", "copy"], cover=pic)
lrc(f"{J}/1-01 藍二乗.lrc", "[00:01.00]変わらない風景 浅い正午\n[00:06.00]高架下、藍二乗、寝転ぶまま\n", "cp932")
# an old MP3: only an ID3v1 tag, in CP949
o = os.path.join(root, "옛날 노래", "07 만남.mp3")
ff(o, 15, codec=["-b:a", "128k", "-id3v2_version", "0", "-write_id3v1", "0", "-map_metadata", "-1"])
f = lambda s, n: s.encode("cp949")[:n].ljust(n, b"\0")
with open(o, "ab") as h: h.write(b"TAG" + f("만남", 30) + f("노사연", 30) + f("골든", 30) + f("1989", 4) + f("", 28) + b"\0\x07" + b"\x0c")
# names a Mac wrote (NFD), a folder of one disc, names that need care in an address
ff(os.path.join(root, unicodedata.normalize("NFD", "맥에서 온 폴더"), unicodedata.normalize("NFD", "03 - 한글 이름.mp3")), 10, codec=["-b:a", "128k"])
ff(os.path.join(root, "Odd & 'Names' [x];+=?", "CD2", "05. a%20b ?#&+;=[]~.mp3"), 10, codec=["-b:a", "128k"])
os.makedirs(os.path.join(root, "빈 폴더"), exist_ok=True)
with open(os.path.join(root, "아이유", "notes.txt"), "w") as h: h.write("not music")
# a long song for seeks and drops: about 60 MB of noise
ff(os.path.join(root, "Long", "Long", "01 - Long.flac"), 420, dict(title="Long", artist="Long", album="Long", track="1"), ["-c:a", "flac", "-compression_level", "0"], noise=True)
# a big folder: one small file under many names, in albums of 20 and in one flat folder
one = os.path.join(root, "..", "one.mp3")
ff(one, 2, dict(title="Tone", artist="Big", album="Big"), ["-b:a", "64k", "-id3v2_version", "3"])
for i in range(big // 2):
    d = os.path.join(root, "Big", f"앨범 {i // 20:04d}"); os.makedirs(d, exist_ok=True)
    os.link(one, os.path.join(d, f"{i % 20 + 1:02d} - 곡 {i:05d}.mp3")) if not os.path.exists(os.path.join(d, f"{i % 20 + 1:02d} - 곡 {i:05d}.mp3")) else None
d = os.path.join(root, "Flat"); os.makedirs(d, exist_ok=True)
for i in range(big // 2):
    p = os.path.join(d, f"곡 {i:05d}.mp3")
    if not os.path.exists(p): os.link(one, p)
