"""Turns run.sh's PNGs into half-size JPEGs with a README.md that shows them, for the u1-shots branch.

usage: publish.py <shots dir> <out dir> <sha> <run> <branch> [<builds index.tsv>]
out: <out>/emu/<sha>/{README.md, states.tsv, <conf>/<state>.jpg} and <out>/index_row.tsv
"""
import os
import shutil
import subprocess
import sys
import time

src, out, sha, run, branch = sys.argv[1:6]
# (user 12-03 17:21, "에뮬 버전 이상한 거 같은데": the page said "빌드 <this job's run>", not the APK's build): the app's
# version and build number from u1-shots builds/index.tsv (run, version, sha, ...), and the version the emulator had
ver, build = "", ""
if len(sys.argv) > 6 and os.path.isfile(sys.argv[6]):
    with open(sys.argv[6], encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if len(p) >= 3 and p[2][:8] == sha[:8]:
                build, ver = p[0], p[1]
installed = ""
vt = os.path.join(src, "version.txt")
if os.path.isfile(vt):
    installed = open(vt, encoding="utf-8").read().strip().replace("versionName=", "")
tag = (ver + " (빌드 " + build + ", " + sha[:8] + ")") if ver else ("커밋 " + sha[:8] + " (이 커밋의 APK 빌드는 아직 목록에 없어요)")
LABELS = {
    "phone": "폰", "fold_ultra_cover": "폴드 울트라 커버", "fold_ultra_main": "폴드 울트라 메인",
    "wide_fold_cover": "와이드 폴드 커버", "wide_fold_main": "와이드 폴드 메인", "tab_s10p": "탭 S10+",
}
STATES = {
    "01_pages": "페이지 + 재생바", "02_player": "플레이어", "03_lyrics": "가사", "04_sing": "가사 Sing",
    "05_queue": "재생 대기열", "06_info": "곡 정보", "07_full": "전체 화면", "08_full_lyrics": "전체 화면 가사",
    "09_full_queue": "전체 화면 대기열", "10_full_info": "전체 화면 곡 정보",
    "11_pane1_lyrics": "패널 1개: 가사 (커버 4 : 패널 6)",
    "12_panes_lyrics_queue": "패널 2개: 가사 + 대기열 (1:1:1)",
    "13_panes_lyrics_info": "패널 2개: 가사 + 곡 정보 (1:1:1)",
    "14_pane1_info": "패널 1개: 곡 정보 (커버 4 : 패널 6)",
    "15_panes_info_queue": "패널 2개: 곡 정보 + 대기열 (1:1:1)",
    "21_pane1_lyrics": "전체 화면 패널 1개: 가사 (커버 4 : 패널 6)",
    "22_panes_lyrics_queue": "전체 화면 패널 2개: 가사 + 대기열 (1:1:1)",
    "23_panes_lyrics_info": "전체 화면 패널 2개: 가사 + 곡 정보 (1:1:1)",
    "24_pane1_info": "전체 화면 패널 1개: 곡 정보 (커버 4 : 패널 6)",
    "25_panes_info_queue": "전체 화면 패널 2개: 곡 정보 + 대기열 (1:1:1)",
}


def label_of(n):
    if n.endswith("_box"):
        return STATES.get(n[:-4], n[:-4]) + " · 빨간 네모 = 커버 영역"
    return STATES.get(n, n)
dest = os.path.join(out, "emu", sha)
os.makedirs(dest, exist_ok=True)
states = {}
st = os.path.join(src, "states.tsv")
if os.path.isfile(st):
    with open(st, encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if len(p) >= 3:
                states[(p[0], p[1])] = p[2]
    with open(os.path.join(dest, "states.tsv"), "w", encoding="utf-8") as f:
        f.write(open(st, encoding="utf-8").read())

md = ["# 에뮬레이터 스크린샷: " + tag, "",
      "앱 " + tag + "의 코드를 에뮬레이터에서 각 기기의 픽셀 크기와 밀도로 실행해 찍은 화면이에요(합성 아님). "
      "에뮬레이터에 설치된 앱: `" + (installed or "?") + "` (스크린샷용 빌드라 버전 이름이 커밋 번호예요). "
      "스크린샷 작업 " + run + "회차, 브랜치 `" + branch + "`. 곡은 테스트용 소리 파일, 가사는 테스트용 문장이에요.", ""]
count = 0
for name, label in LABELS.items():
    for rot, rl in (("up", "세로"), ("side", "가로")):
        conf = name + "_" + rot
        d = os.path.join(src, conf)
        if not os.path.isdir(d):
            continue
        files = sorted(f for f in os.listdir(d) if f.endswith(".png") and os.path.getsize(os.path.join(d, f)) > 0)
        if not files:
            continue
        os.makedirs(os.path.join(dest, conf), exist_ok=True)
        md += ["## " + label + " " + rl, ""]
        for f in files:
            n = f[:-4]
            jpg = os.path.join(dest, conf, n + ".jpg")
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", os.path.join(d, f), "-vf", "scale=iw/2:-1",
                            "-q:v", "3", jpg], check=False)
            if not os.path.isfile(jpg):
                continue
            count += 1
            s = states.get((conf, n), "")
            md.append("**" + label_of(n) + "** · " + (ver or sha[:8]) + ("  \n`" + s + "`" if s else ""))
            md += ["", '<img src="' + conf + "/" + n + '.jpg" width="320">', ""]
if count == 0:   # (device-shots run 22: the build failed, and an empty set was published as if it were one)
    shutil.rmtree(os.path.join(out, "emu"), ignore_errors=True)
    print("no pictures, nothing to publish")
    sys.exit(0)
with open(os.path.join(dest, "README.md"), "w", encoding="utf-8") as f:
    f.write("\n".join(md) + "\n")
with open(os.path.join(out, "index_row.tsv"), "w", encoding="utf-8") as f:
    f.write("\t".join([sha, run, branch, time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()), str(count)]) + "\n")
print("published", count, "pictures")
