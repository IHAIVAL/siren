#!/usr/bin/env python3
"""0.20.0 and Siren Next driven side by side on one emulator, by real touches (user 12-05, ".20이랑 비교리뷰 한번 더 해봐").

Both APKs are CI builds (-PsirenCiHooks=true): each tells where its tap targets are (`am start ... --es do rects`, answered
on logcat tag SirenCI) and the script presses them with `adb shell input`, in the same order in both apps, at each of the
user's screen sizes, upright and on its side. Every step is a screenshot; the transitions are recorded.

0.20.0 plays six songs made here from the device (its own player); Siren Next talks to a made-up Spotify with the same
six songs and plays a tone through its real in-app player page (ci/Ci.kt), so its whole play chain runs.

usage: drive.py <old.apk> <next.apk> <out dir> <profile> [<profile> ...]
out:   <out>/<profile>_<up|side>/<old|next>/<step>.png, <rec>.mp4, steps.json, notes.txt
"""
import json
import os
import re
import subprocess
import tempfile
import sys
import time

OLD_APK, NEXT_APK, OUT = sys.argv[1:4]
WANTED = sys.argv[4:]

TMP = tempfile.gettempdir().replace("\\", "/")  # the workflow runs on Linux, a local run may be on Windows
MUSIC = TMP + "/siren_music"

PROFILES = {  # portrait px, density, the folded size of the same device
    "phone": ("1080x2340", 420, None),
    "fold_ultra_cover": ("968x2376", 420, None),
    "fold_ultra_main": ("1856x2160", 420, "968x2376"),
    "wide_fold_cover": ("1248x1972", 420, None),
    "wide_fold_main": ("1848x2448", 420, "1248x1972"),
    "tab_s10p": ("1752x2800", 320, None),
}
APPS = {
    "old": dict(pkg="io.github.ihaival.siren", act="io.github.ihaival.siren/com.oneuibook.prism.MainActivity", action="io.github.ihaival.siren.CI"),
    "next": dict(pkg="io.github.ihaival.siren.next", act="io.github.ihaival.siren.next/com.oneuibook.siren.next.MainActivity", action="io.github.ihaival.siren.next.CI"),
}
# the same thing under each app's own name
NAMES = {
    "more": ["more_p", "more"],
    "lyr_queue": ["chip_queue", "queue_btn"],
    "lyr_more": ["more"],
    "device": ["device", "strip_out"],
    "strip": ["strip", "wstrip", "strip_name", "strip_art"],
}


def sh(*a, timeout=60, check=False):
    try:
        r = subprocess.run(a, capture_output=True, timeout=timeout)
        return r.stdout.decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return ""


def adb(*a, timeout=60):
    return sh("adb", *a, timeout=timeout)


def shell(cmd, timeout=60):
    return adb("shell", cmd, timeout=timeout)


SLOW = 1.0


def nap(t):
    time.sleep(t * SLOW)


class Run:
    """One app at one screen."""

    def __init__(self, app, conf, w, h):
        self.app, self.a, self.conf, self.w, self.h = app, APPS[app], conf, w, h
        self.dir = os.path.join(OUT, conf, app)
        os.makedirs(self.dir, exist_ok=True)
        self.steps = []
        self.notes = open(os.path.join(self.dir, "notes.txt"), "a", encoding="utf-8")

    def note(self, s):
        print("    [%s] %s" % (self.app, s), flush=True)
        self.notes.write(s + "\n")
        self.notes.flush()

    # ---- the app's own report ----
    def ci(self, step, *extra, wait=10.0):
        # (the log is kept whole, for the play chain's notes: only lines after this moment answer this call)
        since = shell("date +'%m-%d %H:%M:%S.000'").strip()
        adb("shell", "am", "start", "-n", self.a["act"], "-a", self.a["action"], "--es", "do", step, *extra)
        t0 = time.time()
        while time.time() - t0 < wait:
            out = shell("logcat -d -s SirenCI:I -T '%s'" % since)
            m = re.findall(r"done %s (.*)" % re.escape(step), out)
            if m:
                return m[-1].strip()
            time.sleep(0.25)
        return ""

    def where(self):
        """rects {name: (l, t, r, b)} and the state's key=value pairs."""
        line = self.ci("rects")
        rects, kv = {}, {}
        for tok in line.split():
            if "=" not in tok:
                continue
            k, v = tok.split("=", 1)
            m = re.fullmatch(r"(-?\d+),(-?\d+),(-?\d+),(-?\d+)", v)
            if m:
                rects[k] = tuple(int(x) for x in m.groups())
            else:
                kv[k] = v
        if self.app == "old" and "art" in rects:
            rects.setdefault("cover", rects["art"])
        return rects, kv

    def is_open(self, kv):
        v = kv.get("open", "")
        if v in ("true", "false"):
            return v == "true"
        try:
            return float(v) > 0.5
        except ValueError:
            return False

    def find(self, rects, name):
        for n in NAMES.get(name, []) + [name]:
            r = rects.get(n)
            if r and r[2] > r[0] and r[3] > r[1] and r[2] > 0 and r[3] > 0 and r[0] < self.w and r[1] < self.h:
                return r
        return None

    # ---- touches ----
    def tap_xy(self, x, y):
        shell("input tap %d %d" % (x, y))

    def tap(self, name, rects=None, at=(0.5, 0.5)):
        if rects is None:
            rects, _ = self.where()
        r = self.find(rects, name)
        if not r:
            self.note("TAP %s: not on screen" % name)
            return False
        self.tap_xy(r[0] + (r[2] - r[0]) * at[0], r[1] + (r[3] - r[1]) * at[1])
        return True

    def swipe(self, x1, y1, x2, y2, ms=1000):
        # (never quicker than 1 s: on the emulator a busy app got no move at all out of a 300 ms swipe, only down and up)
        shell("input swipe %d %d %d %d %d" % (x1, y1, x2, y2, max(ms, 1000)))

    def back(self):
        shell("input keyevent 4")
        nap(0.9)

    # ---- pictures ----
    def shot(self, name, what=""):
        p = os.path.join(self.dir, name + ".png")
        with open(p, "wb") as f:
            try:
                f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout)
            except subprocess.TimeoutExpired:
                pass
        rects, kv = self.where()
        self.steps.append(dict(step=name, what=what, state=kv, rects=rects))
        print("    [%s] %s: %s" % (self.app, name, " ".join("%s=%s" % i for i in sorted(kv.items()))[:300]), flush=True)
        return rects, kv

    def rec(self, name, action, secs=4.0, lead=1.6):
        """A recording of one change: starts, waits [lead] s, runs [action], goes on to [secs]."""
        rw, rh = (self.w // 2) // 2 * 2, (self.h // 2) // 2 * 2
        shell("rm -f /sdcard/rec.mp4")
        p = subprocess.Popen(["adb", "shell", "screenrecord", "--size", "%dx%d" % (rw, rh), "--bit-rate", "10000000",
                              "--time-limit", str(int(secs + lead + 1)), "/sdcard/rec.mp4"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        time.sleep(lead)
        try:
            action()
        except Exception as e:  # noqa
            self.note("REC %s: %s" % (name, e))
        try:
            p.wait(timeout=secs + lead + 8)
        except subprocess.TimeoutExpired:
            p.kill()
        nap(0.8)
        adb("pull", "/sdcard/rec.mp4", os.path.join(self.dir, name + ".mp4"))

    # ---- the app ----
    def launch(self):
        for other in APPS.values():
            shell("am force-stop " + other["pkg"])
        nap(1)
        adb("shell", "am", "start", "-W", "-n", self.a["act"])
        nap(9)
        shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
        self.note("seed: " + self.ci("seed", wait=20))
        nap(4)
        _, kv = self.where()
        m = re.match(r"([\d.]+)x([\d.]+)dp", kv.get("window", kv.get("win", "")))
        if m and (float(m.group(1)) > float(m.group(2))) != (self.w > self.h):
            self.note("ROTATION: the app's window is %s, not as asked; touches follow the app" % m.group(0))
            self.w, self.h = self.h, self.w

    def reset(self, open_):
        """Sheets and menus away (back), then the player shut or open by the app's own hook."""
        _, kv = self.where()
        if not kv:   # the app is gone (a back too many, or a crash)
            self.note("RESET: no answer, starting the app again")
            self.launch()
        shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
        self.ci("open" if open_ else "close")
        nap(2.2)

    def ensure_open(self):
        rects, kv = self.where()
        if not kv:
            self.note("the app did not answer; started again")
            self.launch()
            rects, kv = self.where()
        if not self.is_open(kv):
            self.ci("open")
            nap(2.2)
            rects, kv = self.where()
        return rects, kv

    def dismiss(self):
        """Back once (a sheet or menu goes away); if that shut the player, it is opened again."""
        self.back()
        return self.ensure_open()

    def lyrics_open(self, kv):
        if self.app == "old":
            return kv.get("panel", "0").split("+")[0] == "1"
        try:
            return float(kv.get("lyrics", "0")) > 0.5
        except ValueError:
            return False


def scenario(r, folded):
    W, H = r.w, r.h
    r.launch()

    # ---- A: pages and the bottom bar
    r.reset(False)
    rects, kv = r.shot("a1_pages", "페이지 + 하단바")
    r.swipe(W * 0.25, H * 0.70, W * 0.25, H * 0.30, 300)
    nap(1.4)
    r.shot("a2_scrolled", "페이지를 위로 스크롤 (하단바 접힘)")
    r.swipe(W * 0.25, H * 0.35, W * 0.25, H * 0.80, 300)
    nap(1.4)
    rects, kv = r.shot("a3_scrolled_back", "다시 아래로 스크롤 (하단바 펴짐)")
    m = r.find(rects, "mini")
    if m:
        r.swipe(m[0] + (m[2] - m[0]) * 0.75, (m[1] + m[3]) / 2, m[0] + (m[2] - m[0]) * 0.2, (m[1] + m[3]) / 2, 250)
        nap(2)
        r.shot("a4_bar_swipe_next", "재생바를 왼쪽으로 밀기 (다음 곡)")
        r.tap_xy(m[2] - (m[3] - m[1]) / 2, (m[1] + m[3]) / 2)
        nap(1.5)
        r.shot("a5_bar_play_tap", "재생바의 재생 버튼 탭")
        r.tap_xy(m[2] - (m[3] - m[1]) / 2, (m[1] + m[3]) / 2)
        nap(1)
    else:
        r.note("A: no music bar on the pages")

    # ---- B: the player opened by sliding the bar up
    r.reset(False)
    rects, kv = r.where()
    m = r.find(rects, "mini")
    if m:
        cx, cy = (m[0] + m[2]) / 2, (m[1] + m[3]) / 2
        r.rec("b_open_slide", lambda: r.swipe(cx, cy, cx, H * 0.2, 1000), secs=3.5)
        rects, kv = r.shot("b1_after_slide_up", "재생바를 위로 밀어 올림")
        if not r.is_open(kv):
            r.note("B: sliding the bar up did not open the player")
            r.tap_xy(cx, cy)
            nap(2.2)
            r.shot("b2_after_bar_tap", "재생바 탭")

    # ---- C: the plateau's controls
    r.reset(True)
    rects, kv = r.shot("c1_player", "플레이어")
    if r.tap("play", rects):
        nap(1.6)
        _, kv2 = r.shot("c2_play_tap", "⏯ 탭 (일시정지)")
        r.tap("play")
        nap(2.5)
        _, kv3 = r.shot("c2b_play_tap_again", "⏯ 다시 탭 (재생)")
        r.note("C play: %s -> %s -> %s" % (kv.get("playing"), kv2.get("playing"), kv3.get("playing")))
    for name, step, what, rec in (("quality", "c3_quality_tap", "음질 표기 탭", "c_quality"), ("device", "c4_device_tap", "출력 기기 탭", "c_device"),
                                  ("plus", "c5_plus_tap", "＋ 탭", None), ("more", "c6_more_tap", "⋮ 탭", "c_more")):
        rects, kv = r.ensure_open()
        if not r.find(rects, name):
            r.note("C: %s is not on the player" % name)
            continue
        if rec:
            r.rec(rec, lambda n=name, rr=rects: r.tap(n, rr), secs=2.5)
        else:
            r.tap(name, rects)
            nap(1.6)
        r.shot(step, what)
        r.dismiss()
    rects, kv = r.ensure_open()
    if r.tap("like", rects):
        nap(1.2)
        r.shot("c7_like_tap", "♡ 탭")
        r.tap("like")
        nap(0.8)
    rects, kv = r.ensure_open()
    if r.tap("shuffle", rects):
        nap(0.8)
        r.tap("repeat", rects)
        nap(1.2)
        r.shot("c8_shuffle_repeat", "셔플 · 반복 탭")
        r.tap("shuffle", rects)
        r.tap("repeat", rects)
        nap(0.5)
        r.tap("repeat", rects)
        nap(0.8)
    rects, kv = r.ensure_open()
    if r.find(rects, "next"):
        r.rec("c_next", lambda rr=rects: r.tap("next", rr), secs=2.5)
        r.shot("c9_next_tap", "⏭ 탭 (곡 바뀜)")

    # ---- D: lyrics
    r.reset(True)
    rects, kv = r.where()
    if r.tap("seek", rects, at=(0.33, 0.5)):
        nap(1.5)
        r.shot("d0_seek_tap", "진행 막대의 1/3 지점 탭 (그 위치로 이동)")
    rects, kv = r.where()
    p = r.find(rects, "preview")
    if p:
        px, py = (p[0] + p[2]) / 2, (p[1] + p[3]) / 2
        r.rec("d_lyrics_open", lambda: r.tap_xy(px, py), secs=2.5)
        rects, kv = r.shot("d1_lyrics", "가사 미리보기 탭 → 가사")
        if r.lyrics_open(kv):
            r.rec("d_lyrics_close", r.back, secs=2.5)
            rects, kv = r.shot("d2_lyrics_back", "가사에서 뒤로")
        rects, kv = r.ensure_open()
        p = r.find(rects, "preview")
        if p:   # the finger held on the preview: what the press itself draws
            px, py = (p[0] + p[2]) / 2, (p[1] + p[3]) / 2
            hold = subprocess.Popen(["adb", "shell", "input", "swipe", str(int(px)), str(int(py)), str(int(px)), str(int(py)), "1500"])
            time.sleep(0.8)
            with open(os.path.join(r.dir, "d3_preview_pressed.png"), "wb") as f:
                f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout)
            hold.wait(timeout=10)
            r.steps.append(dict(step="d3_preview_pressed", what="가사 미리보기를 누르고 있는 순간", state={}, rects={}))
            nap(1.5)
        rects, kv = r.where()
        if not r.lyrics_open(kv):
            r.tap("preview", rects)
            nap(2.2)
        rects, kv = r.shot("d4_lyrics", "가사 화면")
        if r.lyrics_open(kv):
            for name, step, what in (("chip_Aa", "d5_aa_tap", "Aa 탭"), ("lyr_queue", "d7_lyrics_queue", "가사에서 대기열 버튼 탭"), ("lyr_more", "d8_lyrics_more", "가사에서 ⋮ 탭")):
                rects, kv = r.where()
                if not r.find(rects, name):
                    r.note("D: %s is not on the lyrics page" % name)
                    continue
                r.tap(name, rects)
                nap(1.8)
                r.shot(step, what)
                r.back()
                rects, kv = r.ensure_open()
                if not r.lyrics_open(kv):
                    r.tap("preview", rects)
                    nap(2.2)
            rects, kv = r.where()
            if r.tap("chip_Sing", rects):
                nap(1.8)
                r.shot("d6_sing", "Sing 켬")
                r.tap("chip_Sing")
                nap(1)
            rects, kv = r.where()
            ly = r.find(rects, "lyrics")
            if ly:
                r.tap_xy((ly[0] + ly[2]) / 2, ly[1] + (ly[3] - ly[1]) * 0.72)
                nap(1.5)
                r.shot("d9_line_tap", "가사 줄 탭 (그 줄로 이동)")
            r.back()
            nap(1.5)
            r.shot("d10_lyrics_closed", "가사 닫음")
    else:
        r.note("D: no lyrics preview on the player")

    # ---- E: the queue and the song info
    r.reset(True)
    rects, kv = r.where()
    def strip_mid(rects, s):
        # (the old app's strip view is the whole sheet, most of it below the screen: its middle is off the screen;
        # the output icon's row is the strip's own row in both apps)
        o = r.find(rects, "strip_out")
        y = (o[1] + o[3]) / 2 if o else min((s[1] + s[3]) / 2, s[1] + (H - s[1]) / 2)
        return (max(0, s[0]) + min(W, s[2])) / 2, y
    s = r.find(rects, "strip")
    if s:
        r.tap_xy(*strip_mid(rects, s))
        nap(2)
        r.shot("e1_strip_tap", "재생 중 띠 탭")
        rects, kv = r.dismiss()
        r.reset(True)
        rects, kv = r.where()
        s = r.find(rects, "strip") or s
        sx, sy = strip_mid(rects, s)
        r.rec("e_swipe_up", lambda: r.swipe(sx, sy, sx, max(40, sy - H * 0.45), 1000), secs=3.5)
        rects, kv = r.shot("e2_swipe_up", "띠에서 위로 밀기")
        s2 = r.find(rects, "strip")
        if s2:
            # (the strip's picture: the sheet's handle in both apps. Its text is the queue's, and how far the text reaches
            # depends on the playlist's name, which the two apps' made-up music does not share)
            o2 = r.find(rects, "strip_out")
            dp = (o2[2] - o2[0]) / 44.0 if o2 else 2.625
            r.tap_xy(max(0, s2[0]) + 32 * dp, strip_mid(rects, s2)[1])
            nap(2)
            r.shot("e3_strip_tap_sheet_up", "올라온 상태에서 띠 그림 탭")
        r.back()
        nap(1.2)
        r.shot("e4_after_back", "뒤로")
    else:
        r.note("E: no now-playing strip")
    rects, kv = r.ensure_open()
    if r.find(rects, "info_handle"):
        r.tap("info_handle", rects)
        nap(2)
        r.shot("e5_info_handle", "곡 정보 손잡이 탭")
        r.dismiss()
    pl = r.find(rects, "plateau")
    if pl:   # the same swipe from the plateau's title row
        r.reset(True)
        x, y = pl[0] + (pl[2] - pl[0]) * 0.3, pl[1] + (pl[3] - pl[1]) * 0.25
        r.swipe(x, y, x, max(40, y - H * 0.45), 300)
        nap(2.2)
        r.shot("e6_plateau_swipe_up", "플래토에서 위로 밀기")
        r.dismiss()

    # ---- F: the cover
    r.reset(True)
    rects, kv = r.where()
    c = r.find(rects, "cover")
    if c:
        # (one point of the window for both apps: a share of the cover's own height lands on another row of the album
        # side where Siren Next's cover is the smaller one, 와이드 폴드's cover screen)
        cx, cy = (c[0] + c[2]) / 2, c[1] + min(W, H) * 0.25
        cw = c[2] - c[0]
        r.rec("f_cover_swipe", lambda: r.swipe(cx + cw * 0.3, cy, cx - cw * 0.35, cy, 1000), secs=3.5)
        r.shot("f1_cover_swipe_left", "커버를 왼쪽으로 밀기 (다음 곡)")
        shell("input swipe %d %d %d %d 900" % (cx, cy, cx, cy))
        nap(1.8)
        r.shot("f2_cover_longpress", "커버 길게 누르기")
        r.tap_xy(cx, cy)
        nap(1.5)
        r.shot("f3_cover_tap", "커버 탭")
        r.reset(True)
        rects, kv = r.where()
        if r.tap("artist", rects):
            nap(2.5)
            r.shot("f4_artist_tap", "가수 이름 탭")
            r.back()
    else:
        r.note("F: the cover's place is unknown")

    # ---- G: shut by dragging down
    r.reset(True)
    rects, kv = r.where()
    c = r.find(rects, "cover") or (W * 0.5, H * 0.2, W * 0.9, H * 0.5)
    gx, gy = (c[0] + c[2]) / 2, c[1] + (c[3] - c[1]) * 0.3
    r.rec("g_drag_down", lambda: r.swipe(gx, gy, gx, min(H - 30, gy + H * 0.55), 1000), secs=3.5)
    rects, kv = r.shot("g1_after_drag_down", "커버를 아래로 끌어내림 (닫기/축소)")
    r.note("G drag down: open=%s" % r.is_open(kv))

    # ---- H: the split's handle
    r.reset(True)
    rects, kv = r.where()
    h = r.find(rects, "handle")
    if h:
        hx, hy = (h[0] + h[2]) / 2, (h[1] + h[3]) / 2
        r.rec("h_expand", lambda: r.swipe(hx, hy, 25, hy, 900), secs=3.5)
        rects, kv = r.shot("h1_full", "손잡이를 왼쪽 끝까지 끌기 (전체 화면)")
        r.note("H full: handle=%s" % (r.find(rects, "handle"),))
        if r.tap("preview", rects):
            nap(2.5)
            rects, kv = r.shot("h2_full_lyrics", "전체 화면에서 가사")
            if r.tap("lyr_queue", rects):
                nap(2)
                r.shot("h3_full_lyrics_queue", "전체 화면 가사에서 대기열")
                r.back()
            # (the queue took the lyrics' place on two columns: its Back leaves no lyrics, and one Back more would take the
            # full window back to the split before h4, which then swiped up in the split; Ally QA 12-06)
            _, kv = r.where()
            if r.lyrics_open(kv):
                r.back()
            nap(1.5)
        rects, kv = r.where()
        s = r.find(rects, "strip")
        if s:
            sx, sy = (s[0] + s[2]) / 2, (s[1] + s[3]) / 2
            r.swipe(sx, sy, sx, max(40, sy - H * 0.45), 300)
            nap(2.2)
            r.shot("h4_full_swipe_up", "전체 화면에서 위로 밀기")
            r.back()
            nap(1.2)
        rects, kv = r.where()
        if folded:   # folded and opened again in full screen: the handle must still be there and work
            shell("wm size " + folded)
            nap(6)
            r.shot("h5_folded", "전체 화면에서 접음 (커버 화면)")
            shell("wm size %dx%d" % (min(W, H), max(W, H)))
            nap(6)
            rects, kv = r.shot("h6_unfolded", "다시 폄")
            r.note("H unfolded: handle=%s open=%s" % (r.find(rects, "handle"), r.is_open(kv)))
        p = r.find(rects, "handle")
        px, py = ((p[0] + p[2]) / 2, (p[1] + p[3]) / 2) if p else (20, H / 2)
        r.rec("h_collapse", lambda: r.swipe(px, py, hx, py, 900), secs=3.5)
        rects, kv = r.shot("h7_split_again", "세워둔 손잡이를 다시 가운데로 끌기")
        h2 = r.find(rects, "handle")
        if h2:
            x2, y2 = (h2[0] + h2[2]) / 2, (h2[1] + h2[3]) / 2
            r.rec("h_close", lambda: r.swipe(x2, y2, W - 30, y2, 900), secs=3.5)
            rects, kv = r.shot("h8_handle_right", "손잡이를 오른쪽 끝까지 끌기 (닫기)")
            r.note("H handle right: open=%s" % r.is_open(kv))
    else:
        r.note("H: no handle (not a split window)")

    # ---- J: the notification
    r.reset(False)
    shell("cmd statusbar expand-notifications")
    nap(2.5)
    with open(os.path.join(r.dir, "j1_shade.png"), "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=30).stdout)
    r.steps.append(dict(step="j1_shade", what="알림 창", state={}, rects={}))
    shell("cmd statusbar collapse")
    nap(1)

    json.dump(r.steps, open(os.path.join(r.dir, "steps.json"), "w", encoding="utf-8"), ensure_ascii=False)


def playback_proof(r):
    """Siren Next's play chain, second by second: who holds the sound, what the page reports, whether the position moves."""
    r.launch()
    out = [r.ci("state")]
    rows = []
    def focus():
        return " | ".join(x.strip() for x in shell("dumpsys audio | sed -n '/Audio Focus stack/,/^$/p'").splitlines()[1:] if x.strip())[:600] or "(nobody)"
    for i in range(8):
        time.sleep(1)
        _, kv = r.where()
        rows.append("t+%ds playing=%s pos=%s" % (i + 1, kv.get("playing"), kv.get("pos")))
        if i in (0, 3):
            rows.append("   sound held by: " + focus())
    r.reset(True)
    rects, kv = r.where()
    r.tap("play", rects)
    time.sleep(2)
    _, kv = r.where()
    rows.append("after pause tap: playing=%s pos=%s" % (kv.get("playing"), kv.get("pos")))
    r.tap("play", rects)
    for i in range(8):
        time.sleep(1)
        _, kv = r.where()
        rows.append("resume t+%ds playing=%s pos=%s" % (i + 1, kv.get("playing"), kv.get("pos")))
        if i in (0, 3):
            rows.append("   sound held by: " + focus())
    with open(os.path.join(r.dir, "play_proof.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(out + rows) + "\n\n--- notes (logcat, whole run)\n")
        f.write("\n".join(l for l in sh("adb", "logcat", "-d", "-v", "time").splitlines()
                          if "note t=" in l or "AudioFocus" in l or "MediaFocus" in l or "requestAudioFocus" in l or "abandonAudioFocus" in l))
    print("\n".join(rows), flush=True)


def main():
    os.makedirs(OUT, exist_ok=True)
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        shell("settings put global %s 1" % k)
    shell("settings put system screen_off_timeout 1800000")
    shell("svc power stayon true")
    shell("settings put system accelerometer_rotation 0")
    # (run 1: "System UI isn't responding" stood over 0.20.0 and took its taps)
    shell("settings put global hide_error_dialogs 1")
    for app, apk in (("old", OLD_APK), ("next", NEXT_APK)):
        print(app, "install:", adb("install", "-r", "-g", apk, timeout=240).strip()[-60:], flush=True)
        pkg = APPS[app]["pkg"]
        for p in ("READ_MEDIA_AUDIO", "POST_NOTIFICATIONS", "BLUETOOTH_CONNECT"):
            shell("pm grant %s android.permission.%s" % (pkg, p))
        shell("cmd locale set-app-locales %s --locales ko-KR" % pkg)
        with open(os.path.join(OUT, "version_%s.txt" % app), "w", encoding="utf-8") as f:
            f.write(shell("dumpsys package %s | grep -m1 -o 'versionName=[^ ]*'" % pkg))

    # the six songs (0.20.0 plays them from the device) and their cover (Siren Next's made-up Spotify serves the same one)
    os.makedirs(MUSIC, exist_ok=True)
    # (a cover with one clear main colour, as album art has: on the test bars, six colours of equal area, which colour
    # each app took for its background turned on the decoder's rounding, so the two apps' feet differed in hue)
    sh("ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i",
       "color=c=0x2A6FDB:s=640x640:d=1,drawbox=x=70:y=80:w=230:h=300:color=0xF28C28:t=fill,drawbox=x=390:y=60:w=170:h=120:color=0x10203A:t=fill,"
       "drawbox=x=60:y=520:w=520:h=36:color=white:t=fill,drawbox=x=420:y=330:w=110:h=110:color=0x7FD1B9:t=fill",
       "-frames:v", "1", MUSIC + "/cover.png")
    for i in range(1, 7):
        sh("ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=%d:duration=200" % (220 * i), "-i", MUSIC + "/cover.png",
           "-map", "0", "-map", "1", "-c:a", "libmp3lame", "-b:a", "128k", "-c:v", "mjpeg", "-id3v2_version", "3", "-disposition:v", "attached_pic",
           "-metadata", "title=Song 0%d" % i, "-metadata", "artist=Prism Band", "-metadata", "album=Glass Rain Over The Quiet City",
           "-metadata", "track=%d" % i, MUSIC + "/song%d.mp3" % i, timeout=120)
    shell("mkdir -p /sdcard/Music/Siren")
    for i in range(1, 7):
        adb("push", MUSIC + "/song%d.mp3" % i, "/sdcard/Music/Siren/")
        shell("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/Siren/song%d.mp3" % i)
    shell("content call --uri content://media/external/file --method scan_volume --arg external_primary")
    time.sleep(8)
    old = APPS["old"]["pkg"]
    shell("am force-stop " + old)
    with open(TMP + "/prism.xml", "w", encoding="utf-8") as f:
        f.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<string name=\"source\">local</string>\n<boolean name=\"tour_seen_v1\" value=\"true\" />\n</map>\n")
    adb("push", TMP + "/prism.xml", "/data/local/tmp/prism.xml")
    shell("run-as %s sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/prism.xml shared_prefs/prism.xml'" % old)
    # (0.20.0 gets the songs' cover as MediaStore's thumbnail, a JPEG with halved colour; the PNG itself gave Siren Next
    # other pixels at the bars' edges, and on this picture of equal bars that turned the background's hue, yellow-green
    # where 0.20.0 was green: Ally QA 12-06. Siren Next gets the cover through the same kind of JPEG.)
    sh("ffmpeg", "-loglevel", "error", "-y", "-i", MUSIC + "/cover.png", "-pix_fmt", "yuvj420p", "-q:v", "3", MUSIC + "/cover_next.jpg")
    adb("push", MUSIC + "/cover_next.jpg", "/data/local/tmp/ci_cover.png")
    shell("am force-stop " + APPS["next"]["pkg"])
    shell("run-as %s sh -c 'mkdir -p files && cp /data/local/tmp/ci_cover.png files/ci_cover.png'" % APPS["next"]["pkg"])
    # (the cover's address stays the same, so a cover fetched before this copy, e.g. by a first start that only looked
    # at the window's rotation, would be served from the app's cache for the whole run: Ally QA 12-06)
    shell("run-as %s sh -c 'rm -rf cache/covers cache/browse_img cache/browse'" % APPS["next"]["pkg"])
    adb("logcat", "-b", "crash", "-c")

    first = True
    for want in WANTED:   # "phone" (upright, then on its side) or "phone:up" / "phone:side"
        name, _, only = want.partition(":")
        size, dpi, folded = PROFILES[name]
        pw, ph = (int(x) for x in size.split("x"))
        for rot in ((0, 1) if not only else ((0,) if only == "up" else (1,))):
            conf = name + ("_up" if rot == 0 else "_side")
            w, h = (pw, ph) if rot == 0 else (ph, pw)
            print("=== %s (%s @ %d, rotation %d)" % (conf, size, dpi, rot), flush=True)
            global SLOW
            SLOW = 2.0 if pw * ph > 3_000_000 else 1.5
            def stage():
                shell("wm size " + size)
                shell("wm density %d" % dpi)
                shell("settings put system accelerometer_rotation 0")
                shell("settings put system user_rotation %d" % rot)
                # (the lock is not always taken on the Ally emulator, and set while the launcher is on top (it asks for no
                # sensor turn) the next app can still open the other way though the lock reads right. With an ordinary app
                # on top, locked the other way once and then as asked, it holds: the Settings app stands in for that)
                shell("am start -W com.android.settings/.Settings")
                time.sleep(2)
                for _ in range(3):
                    shell("wm user-rotation lock %d" % (0 if rot else 1))
                    time.sleep(1.5)
                    shell("wm user-rotation lock %d" % rot)
                    time.sleep(2.5)
                    m = re.search(r"mUserRotation=(?:ROTATION_)?(\d+)", shell("dumpsys window | grep -m1 mUserRotation"))
                    if not m or int(m.group(1)) in (rot, rot * 90):
                        break
                shell("am force-stop com.android.settings")
                time.sleep(3)
                print("    display:", " ".join(shell("dumpsys window displays | grep -m2 -E 'mCurrentRotation|cur='").split())[:200], flush=True)
            for app in ("old", "next"):
                # (before each app, not once a size: the first app's fold and unfold (h5 / h6) leaves the emulator's
                # navigation inset at 24dp instead of 32 until the display is turned again, and the second app then
                # stood 8dp lower; Ally QA 12-06, 폴드 울트라 unfolded)
                stage()
                if app == "next":
                    # (the split's ratio is remembered per window width: the tablet's run before left the handle at
                    # the player's smallest share (h8 drags it to the end), and the next run began pages 76 : player 24
                    # instead of the default 2/3 : 1/3; Ally QA 12-06)
                    shell("am force-stop " + APPS[app]["pkg"])
                    shell("run-as %s sh -c 'sed -i /split_share_/d shared_prefs/siren.xml 2>/dev/null; true'" % APPS[app]["pkg"])
                r = Run(app, conf, w, h)
                t0 = time.time()
                try:
                    if first and app == "next":
                        playback_proof(r)
                    scenario(r, folded if rot == 0 else None)
                except Exception as e:  # noqa (one app's failure must not lose the other's pictures)
                    r.note("FAILED: %r" % (e,))
                    json.dump(r.steps, open(os.path.join(r.dir, "steps.json"), "w", encoding="utf-8"), ensure_ascii=False)
                r.note("took %d s" % (time.time() - t0))
                shell("am force-stop " + APPS[app]["pkg"])
            first = False
    with open(os.path.join(OUT, "crash_%s.txt" % "_".join(WANTED).replace(":", "_")), "w", encoding="utf-8") as f:
        f.write(sh("adb", "logcat", "-b", "crash", "-d"))


main()
