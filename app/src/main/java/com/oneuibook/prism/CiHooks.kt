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
 * (--ez on true|false), expand, collapse, state. Each step logs the player's state under the tag SirenCI.
 */
object CiHooks {
    const val ACTION = "io.github.ihaival.siren.CI"
    private const val TAG = "SirenCI"

    /** Handled here (a CI build and the CI action); false for every other intent. */
    @JvmStatic
    fun handle(m: MainActivity, i: Intent?): Boolean {
        if (!BuildConfig.CI_HOOKS || i == null || ACTION != i.action) return false
        val step = i.getStringExtra("do") ?: "state"
        val p = i.getIntExtra("p", 0)
        val on = i.getBooleanExtra("on", true)
        i.action = Intent.ACTION_MAIN   // handled once (a re-created window gets the intent again)
        m.window.decorView.post { run(m, step, p, on) }
        return true
    }

    private fun run(m: MainActivity, step: String, p: Int, on: Boolean) {
        val np = m.np
        try {
            when (step) {
                "seed" -> { seed(m); return }
                "close" -> np?.let { it.ciPanel(0); it.close() }
                "open" -> m.onMini()
                "panel" -> np?.ciPanel(p)
                "pick" -> np?.ciPickPane(p)
                "sing" -> np?.ciSing(on)
                "expand" -> np?.expand()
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
                "rects" -> { Log.i(TAG, "done rects " + rects(m)); return }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "step $step failed: $e")
        }
        m.window.decorView.postDelayed({ Log.i(TAG, "done $step " + state(m)) }, 50)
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

    /**
     * Where the things a finger presses are now, in screen pixels (12-05, the 0.20.0 ↔ Siren Next comparison: both apps
     * are driven by real touches at the places their own hooks report): name=l,t,r,b for every one that is shown.
     */
    private fun rects(m: MainActivity): String {
        val sb = StringBuilder(m.np?.ciRects() ?: "")
        fun put(name: String, v: android.view.View?) {
            if (v == null || !v.isShown || v.width <= 0 || v.alpha < 0.05f) return
            val o = IntArray(2)
            v.getLocationOnScreen(o)
            sb.append(name).append('=').append(o[0]).append(',').append(o[1]).append(',').append(o[0] + v.width).append(',').append(o[1] + v.height).append(' ')
        }
        put("handle", m.splitter); sb.append(m.dock?.ciRects() ?: "")
        return sb.toString().trim() + " " + state(m)
    }

    private fun state(m: MainActivity): String {
        val np = m.np
        val b = m.windowManager.currentWindowMetrics.bounds
        val d = Ui.density
        return "window=" + Math.round(b.width() / d) + "x" + Math.round(b.height() / d) + "dp" +
            " open=" + (np?.isOpen() == true) + " side=" + (np?.isSide() == true) + " wide=" + (np?.wide == true) +
            " panel=" + (np?.ciPanes() ?: "-1") + " tabletFull=" + (np?.tabletFullWindow() == true) + " " +
            (np?.ciArtAndCard() ?: "") + " track=" + (Player.track?.name ?: "-").replace(' ', '_') + " playing=" + Player.playing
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
