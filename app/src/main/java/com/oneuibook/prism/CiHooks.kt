package com.oneuibook.prism

import android.content.Intent
import android.util.Log

/**
 * Screenshots of the real app on an emulator at the user's devices' screen sizes (user 2026-12-03, "합성이미지가 아니라 그
 * 비율로 에뮬레이터 돌려서 앱 스샷"): the CI's device-shots job (.github/workflows/device-shots.yml) switches the
 * player's states with these intents and takes the screen with `adb screencap` after each one.
 *
 * Only in an APK built with `-PsirenCiHooks=true` (that job's own build): every other build, the APKs people install
 * included, ignores the action ([BuildConfig.CI_HOOKS] false), so nothing outside can drive the app this way.
 *
 * `am start -n <package>/com.oneuibook.prism.MainActivity -a io.github.ihaival.siren.CI --es do <step>`:
 * seed (sample lyrics for every song on the device, then plays them), close, open, panel (--ei p 0..3), sing
 * (--ez on true|false), expand, collapse, click (--es v lyricsBtn|queueBtn: that button pressed, the way a finger does,
 * e.g. the tablet's second pane), geom (where the cover and the plateau are on the screen), state. Each step logs the
 * player's state under the tag SirenCI.
 */
object CiHooks {
    const val ACTION = "io.github.ihaival.siren.CI"
    private const val TAG = "SirenCI"

    /** Handled here (a CI build and the CI action); false for every other intent. */
    @JvmStatic
    fun handle(m: MainActivity, i: Intent?): Boolean {
        if (!BuildConfig.CI_HOOKS || i == null || ACTION != i.action) return false
        val step = i.getStringExtra("do") ?: "state"
        val v = i.getStringExtra("v")
        val p = i.getIntExtra("p", 0)
        val on = i.getBooleanExtra("on", true)
        i.action = Intent.ACTION_MAIN   // handled once (a re-created window gets the intent again)
        m.window.decorView.post { run(m, step, p, on, v) }
        return true
    }

    private fun run(m: MainActivity, step: String, p: Int, on: Boolean, v: String?) {
        val np = m.np
        try {
            when (step) {
                "seed" -> { seed(m); return }
                "close" -> np?.let { it.selfTestPanel(0); it.close() }
                "open" -> m.onMini()
                "panel" -> np?.selfTestPanel(p)
                "sing" -> np?.ciSing(on)
                "expand" -> np?.expand()
                "click" -> np?.let { press(it, v ?: "") }
                "collapse" -> np?.collapse()
                "where" -> {
                    val h = m.splitter
                    val o = IntArray(2)
                    h.getLocationOnScreen(o)
                    Log.i(TAG, "done where handle=" + Math.round(o[0] + h.width / 2f + h.translationX) + "," + Math.round(o[1] + h.height / 2f) +
                        " shown=" + (h.visibility == android.view.View.VISIBLE) + " " + state(m))
                    return
                }
                "trace" -> { trace(m, if (p > 0) p.toLong() else 4000L); return }
                "geom" -> { Log.i(TAG, "done geom " + geom(m) + " " + state(m)); return }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "step $step failed: $e")
        }
        m.window.decorView.postDelayed({ Log.i(TAG, "done $step " + state(m)) }, 50)
    }

    /** One of the player's buttons (a private field, so found by name) pressed the way a finger does. */
    private fun press(np: NowPlaying, name: String) {
        val f = NowPlaying::class.java.getDeclaredField(name)
        f.isAccessible = true
        (f.get(np) as android.view.View).performClick()
    }

    private fun field(o: Any, name: String): Any? =
        try { o.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(o) } catch (e: Throwable) { null }

    /**
     * Where the cover is drawn and where the plateau sits, in screen pixels (user 12-03 17:21, "와이드 폴드 커버에서 앨범이
     * 정확히 어느 영역인지 빨간 네모 표기하고 플래토가 많이 가리면 축소 고려"): cover=l,t,r,b card=l,t,r,b (none when hidden)
     * and how much of the cover the card hides, in percent.
     */
    private fun geom(m: MainActivity): String {
        val np = m.np ?: return "cover=none card=none hidden=0"
        val o = IntArray(2)
        np.getLocationOnScreen(o)
        val art = field(np, "art") as? android.graphics.RectF
        val c = art?.let { android.graphics.RectF(it).apply { offset(o[0].toFloat(), o[1].toFloat()) } }
        val card = field(np, "infoCard") as? android.view.View
        var k: android.graphics.RectF? = null
        if (card != null && card.isShown && card.alpha > 0.05f && card.width > 0) {
            card.getLocationOnScreen(o)
            k = android.graphics.RectF(o[0].toFloat(), o[1].toFloat(), o[0] + card.width.toFloat(), o[1] + card.height.toFloat())
        }
        fun r(x: android.graphics.RectF?) = if (x == null || x.isEmpty) "none" else
            "${Math.round(x.left)},${Math.round(x.top)},${Math.round(x.right)},${Math.round(x.bottom)}"
        var hidden = 0
        if (c != null && k != null && !c.isEmpty) {
            val i = android.graphics.RectF(c)
            if (i.intersect(k)) hidden = Math.round(100f * i.width() * i.height() / (c.width() * c.height()))
        }
        return "cover=" + r(c) + " card=" + r(k) + " hidden=" + hidden
    }

    /** Every frame for [ms]: where the lyrics are drawn (user 12-03 14:31, "가사 고정은 개뿔": checked frame by frame). */
    private fun trace(m: MainActivity, ms: Long) {
        val np = m.np ?: return
        val t0 = android.os.SystemClock.uptimeMillis()
        val ch = android.view.Choreographer.getInstance()
        val cb = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(n: Long) {
                val t = android.os.SystemClock.uptimeMillis() - t0
                Log.i(TAG, "frame t=$t " + np.ciLyricsDrawn())
                if (t < ms) ch.postFrameCallback(this) else Log.i(TAG, "done trace")
            }
        }
        ch.postFrameCallback(cb)
    }

    private fun state(m: MainActivity): String {
        val np = m.np
        val b = m.windowManager.currentWindowMetrics.bounds
        val d = Ui.density
        return "window=" + Math.round(b.width() / d) + "x" + Math.round(b.height() / d) + "dp" +
            " open=" + (np?.isOpen() == true) + " side=" + (np?.isSide() == true) + " wide=" + (np?.wide == true) +
            " panel=" + (np?.selfTestPanelShown() ?: -1) + " pane2=" + (np?.secondPane() ?: 0) +
            " tabletFull=" + (np?.tabletFullWindow() == true) + " track=" + (Player.track?.name ?: "-")
    }

    /** Sample lyrics (written for this, kana with a Korean translation and pronunciation) for each song, then plays them. */
    private fun seed(m: MainActivity) {
        val go = Runnable {
            val list = ArrayList(LocalMusic.songs)
            list.sortBy { it.name ?: "" }
            for (t in list) pin(m, t)
            if (list.isNotEmpty()) LocalMusic.play(list, 0, null, "CI")
            m.window.decorView.postDelayed({ Log.i(TAG, "done seed songs=" + list.size + " " + state(m)) }, 1500)
        }
        if (LocalMusic.loaded) go.run()
        else if (LocalMusic.hasPermission(m)) LocalMusic.load(m, go)
        else Log.i(TAG, "done seed songs=0 (no permission)")
    }

    private val LINES = arrayOf(
        arrayOf("ひかりのなかで", "빛 속에서", "히카리노 나카데"),
        arrayOf("ゆっくりあるこう", "천천히 걷자", "윳쿠리 아루코-"),
        arrayOf("あめがやんだら", "비가 그치면", "아메가 얀다라"),
        arrayOf("そらをみあげて", "하늘을 올려다보며", "소라오 미아게테"),
        arrayOf("きみのなまえを", "너의 이름을", "키미노 나마에오"),
        arrayOf("そっとよぶよ", "살며시 부를게", "솟토 요부요"),
    )

    private fun pin(m: MainActivity, t: Player.Track) {
        val key = LyricsPin.keyOf(t) ?: return
        val r = Lyrics.Result()
        var ms = 2000L
        var k = 0
        while (ms < t.duration - 4000 || k < LINES.size) {
            val l = LINES[k % LINES.size]
            r.lines.add(Lyrics.Line(ms, 0L, l[0], l[1], null).apply { pron = l[2] })
            ms += 5000
            k++
            if (k > 400) break
        }
        r.synced = true
        r.source = "CI"
        r.pinned = true
        val done = Lyrics.finalizeEndTimes(r, t.duration)
        val cand = LyricsCandidate(LyricsEdit.SRC_LOCAL, "", t.name ?: "", t.artist ?: "", "", t.duration, LyricsCandidate.SYNC_YES)
        LyricsPin.write(m, key, cand, done)
        Lyrics.forget(m, t.id)
    }
}
