package com.oneuibook.prism

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * One-tap on-device self test (user 2026-12-02, "원 터치로 니가 필요한 검증동작 수행하고 자동 결과 레포트까지. 검색 뿐
 * 아니라 앱에서 확인하는 모든걸 원터치로"): every check that could only be asked of the person on their phone, run in
 * one go from Settings > Debug, with a report (Markdown, JSON and the player's screenshots in a zip) that is shown,
 * shared, and sent to the repository's `selftest-reports` branch: through Siren's relay (relay/, a Cloudflare Worker that
 * holds the GitHub token and adds a short summary) when the build has one, else with the person's own GitHub token.
 *
 * Read-only: playback is not touched (the player is opened and its panels switched for the screenshots, then put back);
 * lyric lookups run under a separate song id, so nothing is cached or remembered as missing for a real song.
 * The report carries no tokens, cookies' values, account names, Bluetooth device names or the full Spotify Client ID
 * ([scrub] takes out anything that still looks like one; the relay scrubs again).
 */
object SelfTest {
    const val PREF_TOKEN = "selftest_gh_token"
    const val PREF_AUTO = "selftest_auto_upload"
    private const val PREF_LAST = "selftest_last"
    const val REPO = "IHAIVAL/siren"
    const val BRANCH = "selftest-reports"
    private const val GH = "https://api.github.com"

    class Item(@JvmField val section: String, @JvmField val name: String) {
        @Volatile @JvmField var status = "RUN"
        @Volatile @JvmField var summary = ""
        @JvmField val detail = StringBuilder()
        @Volatile @JvmField var ms = 0L
    }

    @JvmStatic @Volatile var running = false
        private set
    @JvmField val items = CopyOnWriteArrayList<Item>()
    @JvmStatic @Volatile var startedAt = 0L
        private set
    @JvmStatic @Volatile var finishedAt = 0L
        private set
    /** Upload: null (not tried), "uploading", "ok", or what went wrong. */
    @JvmStatic @Volatile var upload: String? = null
        private set
    @JvmStatic @Volatile var uploadUrl: String? = null
        private set
    /** What the relay said about the Claude summaries after the last send: "budget80", "budget", "credit" or null. */
    @JvmStatic @Volatile var relayNotice: String? = null
        private set
    @JvmStatic @Volatile var phase: String = ""
        private set
    /** Names seen during the run that could identify a person (Bluetooth device names), hidden in the report. */
    private val privates = java.util.concurrent.CopyOnWriteArraySet<String>()
    /** Pages showing the run; called on the main thread after each change. */
    @JvmField val listeners = ArrayList<Runnable>()

    // ------------------------------------------------------------------ screen changes (fold / unfold), all the time

    private val events = ArrayDeque<String>()
    private var creates = 0
    private var lastActivity = 0
    private val clock = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private fun event(s: String) = synchronized(events) {
        events.addLast(clock.format(Date()) + " " + s)
        while (events.size > 60) events.removeFirst()
    }

    /** The activity on screen now (a density change re-creates it in the middle of a run). */
    private var actRef: java.lang.ref.WeakReference<MainActivity>? = null
    @Volatile private var resizes = 0

    private fun act(fallback: MainActivity): MainActivity =
        actRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed } ?: fallback

    @JvmStatic fun activityCreated(a: Activity, restored: Boolean) {
        creates++
        if (a is MainActivity) actRef = java.lang.ref.WeakReference(a)
        val id = System.identityHashCode(a)
        val b = try { a.windowManager.currentWindowMetrics.bounds } catch (e: Throwable) { null }
        event("activity created #" + creates + (if (restored) " (re-created from saved state)" else "") +
            (if (lastActivity != 0 && lastActivity != id) " replacing the previous one" else "") +
            (b?.let { " window " + dp(it.width()) + "x" + dp(it.height()) + "dp" } ?: ""))
        lastActivity = id
    }

    @JvmStatic fun windowResized(a: Activity, ow: Int, oh: Int, w: Int, h: Int) {
        resizes++
        val t0 = SystemClock.uptimeMillis()
        event("window " + dp(ow) + "x" + dp(oh) + " -> " + dp(w) + "x" + dp(h) + "dp" +
            (if (a.isInMultiWindowMode) " (split screen)" else "") + " same activity #" + creates)
        // how long the first frame at the new size took
        a.window?.decorView?.post { a.window?.decorView?.postOnAnimation { event("  first frame at the new size after " + (SystemClock.uptimeMillis() - t0) + " ms") } }
    }

    private fun dp(px: Int) = Math.round(px / Ui.density)

    /** The window changes written down since the app started (for a tester's own report, [Feedback]). */
    @JvmStatic fun recentEvents(): List<String> = synchronized(events) { ArrayList(events) }

    // ------------------------------------------------------------------ the run

    private fun notifyUi() = Spotify.MAIN.post { for (r in ArrayList(listeners)) r.run() }

    private fun add(section: String, name: String): Item = Item(section, name).also { items.add(it); notifyUi() }

    private fun Item.done(status: String, summary: String, detail: String? = null, ms: Long = 0) {
        if (detail != null) this.detail.append(detail.trim())
        this.summary = summary
        this.ms = ms
        this.status = status
        notifyUi()
    }

    /** Runs [f] on the main thread and waits for it (at most [timeoutMs]). */
    private fun <T> onMain(timeoutMs: Long = 5000, f: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return f()
        val latch = CountDownLatch(1)
        var r: T? = null
        Spotify.MAIN.post { try { r = f() } catch (_: Throwable) { } finally { latch.countDown() } }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return r
    }

    private fun sleep(ms: Long) = try { Thread.sleep(ms) } catch (_: InterruptedException) { }

    @JvmStatic fun dir(c: Context): File = File(c.filesDir, "selftest").apply { mkdirs() }
    private fun shotsDir(c: Context): File = File(dir(c), "shots").apply { mkdirs() }

    /** Starts a run (main thread); does nothing while one runs. */
    @JvmStatic fun start(m: MainActivity) {
        if (running) return
        running = true
        items.clear()
        privates.clear()
        upload = null
        uploadUrl = null
        startedAt = System.currentTimeMillis()
        finishedAt = 0
        phase = "start"
        shotsDir(m).listFiles()?.forEach { it.delete() }
        notifyUi()
        Thread({
            try { runAll(m) } catch (e: Throwable) {
                add("run", "self test").done("FAIL", "stopped: " + e.javaClass.simpleName + ": " + e.message, android.util.Log.getStackTraceString(e))
            }
            finishedAt = System.currentTimeMillis()
            phase = "report"
            notifyUi()
            val app = m.applicationContext
            try { writeReport(app) } catch (_: Throwable) { }
            running = false
            phase = ""
            notifyUi()
            if (canSend(app) && MainActivity.prefs(app).getBoolean(PREF_AUTO, true)) uploadNow(app)
        }, "siren-selftest").start()
    }

    private fun runAll(m: MainActivity) {
        val ctx = m.applicationContext
        val now = Player.track
        phase = "device"; notifyUi()
        device(m)
        phase = "player"; notifyUi()
        player(m)
        screenChanges()
        phase = "sound"; notifyUi()
        sound(ctx)
        phase = "playback"; notifyUi()
        playback(ctx)
        battery(ctx)
        phase = "spotify"; notifyUi()
        spotify()
        phase = "apple"; notifyUi()
        apple(act(m))
        phase = "lyrics"; notifyUi()
        lyricsNow(now)
        providers(ctx, now)
        namu(now)
        phase = "web"; notifyUi()
        web(now)
        phase = "video"; notifyUi()
        video(ctx, now)
        frames()
    }

    // ------------------------------------------------------------------ device

    private fun device(m: MainActivity) {
        val it = add("device", "phone and app")
        val sb = StringBuilder()
        val pi = try { m.packageManager.getPackageInfo(m.packageName, 0) } catch (e: Exception) { null }
        sb.append("app: ").append(MainActivity.VERSION).append(" (code ").append(pi?.longVersionCode ?: 0).append(", ")
            .append(if (BuildConfig.DEBUG) "debug" else "release").append(")\n")
        sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" (").append(Build.DEVICE).append("), Android ")
            .append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT)
        oneUi()?.let { sb.append(", One UI ").append(it) }
        sb.append('\n')
        val wv = try { android.webkit.WebView.getCurrentWebViewPackage() } catch (e: Throwable) { null }
        sb.append("WebView: ").append(wv?.let { p -> p.packageName + " " + p.versionName } ?: "?").append('\n')
        sb.append("language: ").append(m.resources.configuration.locales.get(0)).append('\n')
        val b = m.windowManager.currentWindowMetrics.bounds
        sb.append("window: ").append(dp(b.width())).append('x').append(dp(b.height())).append("dp, density ").append(Ui.density)
            .append(if (m.isInMultiWindowMode) ", split screen" else "").append(", refresh ")
            .append(String.format(Locale.US, "%.0f", m.display?.refreshRate ?: 0f)).append(" Hz\n")
        sb.append("screen class: tablet=").append(ScreenClass.tablet(b.width(), b.height()))
            .append(" splitPlayer=").append(ScreenClass.splitPlayer(b.width(), b.height()))
            .append(" twoPane=").append(ScreenClass.twoPanePlayer(b.width().toFloat(), b.height().toFloat())).append('\n')
        val pm = m.getSystemService(android.os.PowerManager::class.java)
        sb.append("battery saver: ").append(pm?.isPowerSaveMode).append('\n')
        sb.append("network: ").append(network(m)).append('\n')
        val perms = listOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.READ_MEDIA_AUDIO)
        sb.append("permissions: ").append(perms.joinToString(", ") { p ->
            p.substringAfterLast('.') + "=" + (if (m.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) "yes" else "no")
        }).append('\n')
        val t = Player.track
        sb.append("playing: ").append(if (t == null) "nothing" else t.artist + " - " + t.name + " (" + source(t) + ", " + t.duration / 1000 + " s, " + (if (Player.playing) "playing" else "paused") + ")")
        it.done("INFO", MainActivity.VERSION + " · " + Build.MODEL + " · Android " + Build.VERSION.RELEASE, sb.toString())
    }

    private fun source(t: Player.Track): String = when {
        AppleMusic.isApple(t) -> "Apple Music"
        t.uri?.startsWith("spotify:") == true -> "Spotify"
        else -> "on the device"
    }

    private fun oneUi(): String? = try {
        val v = Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null) - 90000
        if (v <= 0) null else (v / 10000).toString() + "." + (v % 10000) / 100
    } catch (e: Throwable) { null }

    private fun network(c: Context): String {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return "?"
        val n = cm.activeNetwork ?: return "offline"
        val caps = cm.getNetworkCapabilities(n) ?: return "?"
        val kind = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> "other"
        }
        return kind + (if (cm.isActiveNetworkMetered) ", metered" else "") + (if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) ", VPN" else "")
    }

    // ------------------------------------------------------------------ player layout and screenshots

    private val PANELS = arrayOf("cover", "lyrics", "queue", "song info")

    private fun player(m: MainActivity) {
        if (Player.track == null) {
            add("player", "layout").done("SKIP", "no song playing: play a song and run again for the player's screenshots")
            return
        }
        val np = m.np ?: run { add("player", "layout").done("SKIP", "no player"); return }
        val wasOpen = onMain { np.isOpen() } ?: false
        val panel0 = onMain { np.selfTestPanelShown() } ?: 0
        val f0 = FrameStats.summaryLine()
        try {
            states(m, "player", "", true)
            add("player", "frames while switching").done("INFO", "before " + f0 + ", after " + FrameStats.summaryLine() + " (janky / frames since the last report)")
            onMain { np.selfTestPanel(0) }
            sleep(900)
            transitions(m)
        } finally {
            val a = act(m)
            onMain { a.np?.selfTestPanel(panel0) }
            sleep(700)
            if (!wasOpen) onMain { a.np?.close() }
            sleep(600)
        }
    }

    /**
     * Every state the window can show the player in, the way the CI's numbered screen-ratio pictures go through them
     * (user 2026-12-02, "검사 항목도 이번에 비율별 스샷 만드는거 보고 확인"): the pages with the music bar; the player
     * as the music bar opens it (the split beside the pages on wide windows, else the full-screen player) on the cover
     * and the lyrics; and where that is the split, the full-screen player and its lyrics too. [all] adds the queue and
     * the song info (the first run only).
     */
    private fun states(m: MainActivity, section: String, tag: String, all: Boolean) {
        val pre = if (tag.isEmpty()) "" else "$tag: "
        val file = if (tag.isEmpty()) "player" else "t_" + tag.replace(Regex("[^A-Za-z0-9]+"), "_")
        // the pages with the music bar
        run {
            val a = act(m)
            if (a.np?.isOpen() == true) { onMain { a.np?.selfTestPanel(0); a.np?.close() }; sleep(1400) }
            val it = add(section, pre + "pages")
            val open = onMain { act(m).np?.isOpen() } == true
            val shot = capture(act(m), file + "_pages")
            val size = windowSize(act(m))
            if (open) it.done("FAIL", "$size: the player did not close", "shot: " + (shot?.name ?: "(failed)"))
            else it.done("INFO", "$size: pages with the music bar (see the picture)", "shot: " + (shot?.name ?: "(failed)"))
        }
        // as the music bar opens it, with the bottom bar watched frame by frame
        val dockBefore = onMain { act(m).dock?.selfTestLayout() }
        val frames = watchDock(m, 1500) { act(m).onMini() }
        sleep(200)
        val side = onMain { act(m).np?.isSide() } == true
        val dockAfter = onMain { act(m).dock?.selfTestLayout() }
        if (dockBefore != null && dockAfter != null) judgeDock(add(section, pre + "bottom bar"), dockBefore, dockAfter, frames, side)
        val wide = onMain { act(m).np?.wide } == true
        val first = if (all) (if (wide) intArrayOf(0, 1, 2, 3) else intArrayOf(0, 1, 2)) else intArrayOf(0, 1)
        panelChecks(m, section, pre + if (side) "split" else "player", file + if (side) "_split" else "", first)
        if (side) {
            onMain { act(m).np?.let { it.selfTestPanel(0); it.expand() } }
            sleep(1500)
            panelChecks(m, section, pre + "full", file + "_full", intArrayOf(0, 1))
            onMain { act(m).np?.let { it.selfTestPanel(0); it.collapse() } }
            sleep(1200)
        }
        onMain { act(m).np?.selfTestPanel(0) }
        sleep(700)
    }

    private fun windowSize(a: MainActivity): String {
        val b = onMain { a.windowManager.currentWindowMetrics.bounds }
        return (b?.let { dp(it.width()).toString() + "x" + dp(it.height()) + "dp" } ?: "?") + if (onMain { a.isInMultiWindowMode } == true) " split screen" else ""
    }

    /** Each of [panels] in turn on the player of the activity on screen: switched to, measured, captured, judged. */
    private fun panelChecks(m: MainActivity, section: String, label: String, file: String, panels: IntArray) {
        for (p in panels) {
            val a = act(m)
            val np = a.np ?: return
            val it = add(section, label + " · " + PANELS[p])
            onMain { np.selfTestPanel(p) }
            sleep(1500)
            val lay = onMain { np.selfTestLayout() } ?: JSONObject()
            val shot = capture(a, file + "_" + p + "_" + PANELS[p].replace(' ', '_'), if (p == 0) lay else null)
            judge(it, p, lay, shot)
        }
    }

    // ------------------------------------------------------------------ rotation and fold / unfold, guided

    /** One thing the person is asked to do with the phone, and how its window looks when it is done (dp). */
    private class Step(val key: String, val ask: Int, val wait: Int = 30, val done: (Int, Int, Boolean) -> Boolean)

    @Volatile private var skipStep = false
    private var prompt: android.widget.LinearLayout? = null
    private var promptText: android.widget.TextView? = null

    /**
     * (user 2026-12-02, "가로세로 전환이랑 폴더블 전환은 어케 해?"): the run asks for each change in turn on a card at
     * the bottom of the screen ("가로로 돌려 주세요", "펼쳐 주세요", …) and waits for the window to change (30 s, or
     * "건너뛰기"); after each one it checks that the activity was kept, how long the first frame took, and the player's
     * rules on the cover and the lyrics, with screenshots. Ends in the shape it started in.
     */
    private fun transitions(m: MainActivity) {
        val b0 = onMain { act(m).windowManager.currentWindowMetrics.bounds } ?: return
        val w0 = dp(b0.width()); val h0 = dp(b0.height())
        val foldable = m.packageManager.hasSystemFeature("android.hardware.sensor.hinge_angle")
        val land = Step("landscape", R.string.selftest_step_land) { w, h, _ -> w > h }
        val port = Step("portrait", R.string.selftest_step_port) { w, h, _ -> h >= w }
        val unfold = Step("unfolded", R.string.selftest_step_unfold) { w, h, _ -> Math.min(w, h) >= 600 }
        val fold = Step("folded", R.string.selftest_step_fold) { w, h, _ -> Math.min(w, h) < 600 }
        // (the CI's screen-ratio pictures include Android's split screen, each half; asked for last, and skippable)
        val split = Step("split screen", R.string.selftest_step_split, 60) { _, _, multi -> multi }
        val unsplit = Step("whole screen", R.string.selftest_step_unsplit, 45) { _, _, multi -> !multi }
        val turn = if (w0 > h0) listOf(port, land) else listOf(land, port)
        val steps = ArrayList<Step>(turn)
        if (foldable) {
            val inner = Math.min(w0, h0) >= 600
            steps.add(if (inner) fold else unfold)
            steps.addAll(turn)
            steps.add(if (inner) unfold else fold)
        }
        if (!m.isInMultiWindowMode) { steps.add(split); steps.add(unsplit) }
        try {
            for ((i, st) in steps.withIndex()) {
                val it = add("transitions", (i + 1).toString() + ". " + st.key)
                val r0 = resizes; val c0 = creates
                val f0 = FrameStats.summaryLine()
                skipStep = false
                val ask = m.getString(st.ask)
                var left = st.wait
                var ok = false
                while (left > 0 && !skipStep) {
                    showPrompt(m, ask + "  (" + left + ")")
                    sleep(1000)
                    left--
                    if (resizes == r0 && creates == c0) continue
                    val b = onMain { act(m).windowManager.currentWindowMetrics.bounds } ?: continue
                    if (st.done(dp(b.width()), dp(b.height()), onMain { act(m).isInMultiWindowMode } == true)) { ok = true; break }
                }
                hidePrompt()
                if (!ok) { it.done("SKIP", if (skipStep) "skipped" else "no change in " + st.wait + " s"); continue }
                sleep(2200)   // (the morph and the rebuild settle)
                val a = act(m)
                val b = onMain { a.windowManager.currentWindowMetrics.bounds }
                val size = (b?.let { dp(it.width()).toString() + "x" + dp(it.height()) + "dp" } ?: "?") + if (onMain { a.isInMultiWindowMode } == true) " split" else ""
                val log = synchronized(events) { ArrayList(events) }
                val first = log.lastOrNull { e -> e.contains("first frame") }?.let { e -> Regex("after (\\d+) ms").find(e)?.groupValues?.get(1) }
                val recreated = creates != c0
                val detail = "window now " + size + "\nframes before " + f0 + ", after " + FrameStats.summaryLine() + "\n" + log.takeLast(6).joinToString("\n")
                if (recreated) it.done("FAIL", "$size: the screen was re-created (state lost)", detail)
                else it.done("PASS", size + ", kept" + (first?.let { f -> ", first frame $f ms" } ?: ""), detail)
                states(m, "transitions", (i + 1).toString() + ". " + st.key, false)
            }
        } finally { hidePrompt() }
    }

    /** The card at the bottom of the window asking for the next change, with "Skip"; follows a re-created activity. */
    private fun showPrompt(m: MainActivity, text: String) = onMain {
        val a = act(m)
        val cur = prompt
        if (cur != null && cur.context === a && cur.parent != null) { promptText?.text = text; return@onMain }
        cur?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        val box = android.widget.LinearLayout(a).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = Ui.round(0xF0202024.toInt(), Ui.cardRadius())
            setPadding(Ui.dp(20f), Ui.dp(14f), Ui.dp(12f), Ui.dp(14f))
            elevation = Ui.dp(24f).toFloat()
            isClickable = true
        }
        val tv = Ui.text(a, text, 16f, Ui.semibold, -1)
        tv.isSingleLine = false
        box.addView(tv, android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val skip = Ui.text(a, a.getString(R.string.selftest_skip_step), 15f, Ui.medium, Ui.ACCENT)
        skip.setPadding(Ui.dp(14f), Ui.dp(10f), Ui.dp(8f), Ui.dp(10f))
        skip.setOnClickListener { skipStep = true }
        box.addView(skip)
        val lp = android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM)
        lp.setMargins(Ui.dp(16f), 0, Ui.dp(16f), Ui.navInset + Ui.dp(110f))
        a.root.addView(box, lp)
        prompt = box
        promptText = tv
    }

    private fun hidePrompt() {
        onMain {
            prompt?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
            prompt = null
            promptText = null
        }
    }

    /** The rules the person set for the player (project memory), checked on what is on screen now. */
    internal fun judge(it: Item, panel: Int, o: JSONObject, shot: File?) {
        val d = o.optDouble("density", Ui.density.toDouble()).toFloat()
        fun w(k: String) = o.optJSONArray(k)?.let { (it.optInt(2) - it.optInt(0)) / d } ?: 0f
        val artW = w("art"); val plateauW = w("plateau"); val colW = w("column")
        val wide = o.optBoolean("wide"); val p = o.optInt("panel", panel)
        val notes = ArrayList<String>()
        var status = "PASS"
        fun fail(s: String) { notes.add("FAIL " + s); status = "FAIL" }
        fun warn(s: String) { notes.add("WARN " + s); if (status == "PASS") status = "WARN" }
        fun ok(s: String) = notes.add("ok " + s)
        fun info(s: String) = notes.add("info " + s)
        if (p != panel) warn("asked for panel " + panel + ", the player shows " + p)
        // plateau width = album width (exception: the half-screen preview keeps it in the right column)
        if (!o.optBoolean("plateauShown")) info("plateau not shown")
        else if (wide && panel == 0 && o.optBoolean("twoCol")) info(String.format(Locale.US, "half-screen preview: plateau %.0fdp in the right column, cover %.0fdp (rule's exception)", plateauW, artW))
        else if (Math.abs(plateauW - artW) <= 2f) {
            // (user 2026-12-02, "플래토/재생 바 폭·정렬": as wide, and with the same edges)
            val shift = (o.optJSONArray("plateau")?.optInt(0) ?: 0) / d - (o.optJSONArray("art")?.optInt(0) ?: 0) / d
            if (Math.abs(shift) <= 3f) ok(String.format(Locale.US, "plateau as wide as the cover (%.0fdp)", artW))
            else fail(String.format(Locale.US, "plateau as wide as the cover but %.0fdp to the %s of it", Math.abs(shift), if (shift < 0) "left" else "right"))
        }
        // (user 2026-12-02, "떠 있어야지": the plateau floats PLATEAU_FLOAT_DP inside the cover's edges)
        else if (Math.abs(plateauW - (artW - 2f * NowPlaying.PLATEAU_FLOAT_DP)) <= 2f)
            ok(String.format(Locale.US, "plateau %.0fdp, floating %.0fdp inside the %.0fdp cover", plateauW, NowPlaying.PLATEAU_FLOAT_DP, artW))
        else if (wide && panel == 0) {
            // (user 2026-12-02 "플래토만 최대 560dp": the wide one-column full screen keeps the cover across the window and
            // the plateau at most 560dp, centred under it)
            fun mid(k: String) = o.optJSONArray(k)?.let { (it.optInt(0) + it.optInt(2)) / 2f / d } ?: 0f
            val off = Math.abs(mid("plateau") - mid("art"))
            if (plateauW <= 562f && artW > plateauW && off <= 4f) ok(String.format(Locale.US, "plateau %.0fdp (at most 560), centred under the %.0fdp cover", plateauW, artW))
            else if (plateauW > 562f) fail(String.format(Locale.US, "plateau %.0fdp, wider than 560dp and not the cover's %.0fdp", plateauW, artW))
            else fail(String.format(Locale.US, "plateau %.0fdp off the cover's centre by %.0fdp", plateauW, off))
        }
        else fail(String.format(Locale.US, "plateau %.0fdp but cover %.0fdp wide", plateauW, artW))
        // mirror
        val refl = o.optDouble("reflA", 0.0)
        if (panel >= 2 || (wide && panel == 0)) info(String.format(Locale.US, "mirror strength %.2f (not checked here)", refl))
        else if (refl > 0.9) {
            ok(String.format(Locale.US, "mirror on (%.2f)", refl))
            // its seams with the cover, read from the screenshot (user 2026-12-02, "미러 위아래 이음새·끊김")
            val seam = o.optJSONObject("seam")
            for (edge in listOf("top", "bottom")) {
                val e = seam?.optJSONObject(edge) ?: continue
                if (e.has("skipped")) { info("$edge seam: " + e.optString("skipped")); continue }
                val nums = String.format(Locale.US, "change %.1f across, %.1f around", e.optDouble("across"), e.optDouble("around"))
                when {
                    !e.optBoolean("mirror") -> info("$edge: no mirror picture next to the cover ($nums)")
                    e.optInt("gapRows") >= 2 -> warn("$edge mirror: a " + e.optInt("gapRows") + "px band between the cover and its mirror ($nums)")
                    e.optBoolean("line") -> warn("$edge mirror: a visible line where it meets the cover ($nums)")
                    else -> ok("$edge mirror meets the cover without a line ($nums)")
                }
            }
        }
        else fail(String.format(Locale.US, "mirror off or faint (%.2f)", refl))
        // quality badge
        val badge = o.optString("badgeText")
        if (panel != 0) info("badge \"" + badge + "\"" + if (o.optBoolean("badgeShown")) " shown" else " hidden")
        else if (o.optBoolean("badgeShown") && badge.isNotEmpty()) ok("badge \"" + badge + "\"")
        else if (o.optString("badgeFull").isEmpty()) fail("quality badge has no text")
        else fail("quality badge hidden (would say \"" + o.optString("badgeFull") + "\")")
        // "Playing from" strip (user 2026-12-02 "재생바 오른쪽으로 붙이기"): with lyrics or the queue open from a
        // whole-window preview whose strip crossed the middle, it moves to the right column at the same height;
        // otherwise it stays where the preview put it
        val strip = o.optJSONArray("strip"); val pre = o.optJSONArray("previewStrip")
        if (wide && panel != 0 && o.optBoolean("stripShown") && strip != null && pre != null && pre.optInt(2) > pre.optInt(0)) {
            val half = o.optDouble("half", 0.0).toFloat()
            fun e(a: JSONArray, i: Int) = a.optInt(i) / d
            val tol = 2f
            if (half > 0 && pre.optInt(0) < half && pre.optInt(2) > half) {
                val right = strip.optInt(0) >= half - tol * d
                val dy = Math.abs(e(strip, 1) - e(pre, 1))
                if (right && dy <= tol) ok("strip moved to the right column at the preview's height")
                else fail(String.format(Locale.US, "strip not in the right column at the preview's height (left %.0fdp vs middle %.0fdp, %.0fdp off in height)",
                    e(strip, 0), half / d, dy))
            } else {
                val off = (0..3).maxOf { Math.abs(e(strip, it) - e(pre, it)) }
                if (off <= tol) ok("strip stays where the preview put it")
                else fail(String.format(Locale.US, "strip moved %.0fdp from where the preview put it (already on its side)", off))
            }
        }
        // cover fills its column
        // (0.9.81 report: the column box spans both columns of the two-column layout, so the cover's own column is half
        // of it; and the one-column lyrics view shows the cover as the small header thumbnail by design)
        val twoCol = o.optBoolean("twoCol")
        val ownCol = if (twoCol) colW / 2f else colW
        if (colW > 0 && panel <= 1) {
            val share = artW / ownCol
            if (!twoCol && o.optInt("mode") == 1) info(String.format(Locale.US, "cover is the lyrics header thumbnail (%.0fdp)", artW))
            else if (share < 0.45f && !(wide && panel == 1)) warn(String.format(Locale.US, "cover only %.0f%% of its column (%.0f of %.0fdp)", share * 100, artW, ownCol))
            else info(String.format(Locale.US, "cover %.0f of %.0fdp column", artW, ownCol))
        }
        it.done(status, notes.filter { !it.startsWith("info") }.joinToString(" · ").ifEmpty { "nothing to check" },
            notes.joinToString("\n") + "\nshot: " + (shot?.name ?: "(failed)") + "\nlayout: " + o.toString())
    }

    /** The window as it is on screen (PixelCopy), half size, JPEG, into the shots folder. */
    private fun capture(m: MainActivity, name: String, seams: JSONObject? = null): File? {
        val win = m.window ?: return null
        val v = win.decorView
        val w = v.width; val h = v.height
        if (w <= 0 || h <= 0) return null
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val latch = CountDownLatch(1)
        var ok = false
        val ht = HandlerThread("selftest-copy").apply { start() }
        try {
            onMain { PixelCopy.request(win, bmp, { r -> ok = r == PixelCopy.SUCCESS; latch.countDown() }, Handler(ht.looper)) }
            latch.await(3, TimeUnit.SECONDS)
        } finally { ht.quitSafely() }
        if (!ok) { bmp.recycle(); return null }
        if (seams != null) try { seams.put("seam", mirrorSeams(bmp, seams)) } catch (_: Throwable) { }
        val half = Bitmap.createScaledBitmap(bmp, w / 2, h / 2, true)
        bmp.recycle()
        val f = File(shotsDir(m), "$name.jpg")
        FileOutputStream(f).use { half.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        half.recycle()
        return f
    }

    // ------------------------------------------------------------------ the bottom bar (user 2026-12-02, "하단바 쏠림·순간이동")

    /**
     * Runs [action] on the main thread and writes down the bottom bar's layout on every frame for [ms] (the bar's
     * frame-by-frame moves while the player opens). Returns the layouts, oldest first.
     */
    private fun watchDock(m: MainActivity, ms: Long, action: () -> Unit): List<JSONObject> {
        val out = java.util.Collections.synchronizedList(ArrayList<JSONObject>())
        val until = SystemClock.uptimeMillis() + ms
        onMain {
            val cb = object : android.view.Choreographer.FrameCallback {
                override fun doFrame(t: Long) {
                    act(m).dock?.selfTestLayout()?.let { out.add(it) }
                    if (SystemClock.uptimeMillis() < until) android.view.Choreographer.getInstance().postFrameCallback(this)
                }
            }
            action()
            android.view.Choreographer.getInstance().postFrameCallback(cb)
        }
        sleep(ms + 100)
        return synchronized(out) { ArrayList(out) }
    }

    /**
     * The bottom bar's rules: in a split it stays where it was (memory, 12-02 13:06 "in splits the bottom bar stays
     * fixed in place"); it sits in the middle of the area it lives in ("쏠림"); and it never jumps a long way in one
     * frame ("순간이동").
     */
    internal fun judgeDock(it: Item, before: JSONObject, after: JSONObject, frames: List<JSONObject>, split: Boolean) {
        val d = after.optDouble("density", Ui.density.toDouble()).toFloat()
        fun box(o: JSONObject, k: String): FloatArray? = o.optJSONArray(k)?.takeIf { a -> a.length() == 4 }?.let { a -> FloatArray(4) { i -> a.optInt(i) / d } }
        val notes = ArrayList<String>()
        var status = "PASS"
        fun warn(s: String) { notes.add("WARN " + s); if (status == "PASS") status = "WARN" }
        fun ok(s: String) = notes.add("ok " + s)
        fun info(s: String) = notes.add("info " + s)
        val p0 = box(before, "pill"); val p1 = box(after, "pill")
        // fixed in place when the split opens
        if (split && p0 != null && p1 != null) {
            val moved = (0..3).maxOf { i -> Math.abs(p1[i] - p0[i]) }
            if (moved <= 4f) ok("tab bar stayed in place as the split opened")
            else warn(String.format(Locale.US, "tab bar moved %.0fdp as the split opened (left %.0f→%.0f, right %.0f→%.0f)", moved, p0[0], p1[0], p0[2], p1[2]))
        }
        // centred in its area (the pill and the search circle together)
        val area = after.optJSONArray("area")
        val c1 = box(after, "circle")
        if (p1 != null && area != null && area.length() == 2) {
            val l = Math.min(p1[0], c1?.get(0) ?: p1[0]); val r = Math.max(p1[2], c1?.get(2) ?: p1[2])
            val a0 = area.optInt(0) / d; val a1 = area.optInt(1) / d
            val off = (l + r) / 2f - (a0 + a1) / 2f
            val txt = String.format(Locale.US, "bar %.0f–%.0fdp in its area %.0f–%.0fdp (%.0fdp left, %.0fdp right)", l, r, a0, a1, l - a0, a1 - r)
            if (Math.abs(off) <= 8f) ok("centred: $txt") else warn("off centre by " + String.format(Locale.US, "%.0f", Math.abs(off)) + "dp to the " + (if (off < 0) "left" else "right") + ": " + txt)
        }
        // no jump in one frame
        var jump = 0f; var at = -1
        for (i in 1 until frames.size) {
            for (k in listOf("pill", "mini", "circle")) {
                val a = box(frames[i - 1], k) ?: continue; val b = box(frames[i], k) ?: continue
                val j = (0..3).maxOf { x -> Math.abs(b[x] - a[x]) }
                if (j > jump) { jump = j; at = i }
            }
        }
        if (frames.size < 3) info("only " + frames.size + " frames seen")
        else if (jump >= 48f) warn(String.format(Locale.US, "a part of the bar jumped %.0fdp in one frame (frame %d of %d)", jump, at, frames.size))
        else ok(String.format(Locale.US, "largest move in one frame %.0fdp over %d frames", jump, frames.size))
        val m0 = box(before, "mini"); val m1 = box(after, "mini")
        info("music bar " + (m0?.let { String.format(Locale.US, "%.0f–%.0fdp", it[0], it[2]) } ?: "hidden") + " → " + (m1?.let { String.format(Locale.US, "%.0f–%.0fdp", it[0], it[2]) } ?: "hidden"))
        it.done(status, notes.filter { n -> !n.startsWith("info") }.joinToString(" · ").ifEmpty { "nothing to check" },
            notes.joinToString("\n") + "\nbefore: " + before + "\nafter: " + after)
    }

    // ------------------------------------------------------------------ the mirror's seams (user 2026-12-02, "미러 위아래 이음새·끊김")

    /** Luminance (0..255) of row [y] from [x0] to [x1], every other pixel, leaving out [skip0]..[skip1]. */
    private fun row(b: Bitmap, y: Int, x0: Int, x1: Int, skip0: Int, skip1: Int): IntArray {
        val px = IntArray(x1 - x0)
        b.getPixels(px, 0, px.size, x0, y, px.size, 1)
        val out = ArrayList<Int>()
        for (i in px.indices step 2) {
            val x = x0 + i
            if (x in skip0 until skip1) continue
            val c = px[i]
            out.add(((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000)
        }
        return out.toIntArray()
    }

    /**
     * Looks at the window's pixels across the cover's top and bottom edges, where the mirrors meet it: a hard line (one
     * row-to-row change much bigger than the rows around it) or a flat band between the cover and its mirror is the
     * seam the person sees.
     */
    private fun mirrorSeams(b: Bitmap, lay: JSONObject): JSONObject {
        val out = JSONObject()
        val art = lay.optJSONArray("art") ?: return out
        val x0 = Math.max(0, art.optInt(0) + 6); val x1 = Math.min(b.width, art.optInt(2) - 6)
        if (x1 - x0 < 40) return out
        val pl = lay.optJSONArray("plateau")
        for ((name, edge) in listOf("top" to art.optInt(1), "bottom" to art.optInt(3))) {
            if (edge - SEAM_ROWS < 0 || edge + SEAM_ROWS > b.height) { out.put(name, JSONObject().put("skipped", "edge at the window's border")); continue }
            // the plateau floating over the edge is left out
            var s0 = 0; var s1 = 0
            if (lay.optBoolean("plateauShown") && pl != null && pl.optInt(1) < edge + SEAM_ROWS && pl.optInt(3) > edge - SEAM_ROWS) { s0 = pl.optInt(0); s1 = pl.optInt(2) }
            val rows = Array(2 * SEAM_ROWS) { i -> row(b, edge - SEAM_ROWS + i, x0, x1, s0, s1) }
            if (rows[0].size < 20) { out.put(name, JSONObject().put("skipped", "covered by the plateau")); continue }
            out.put(name, seamScore(rows, SEAM_ROWS, outsideFirst = name == "top"))
        }
        return out
    }

    private const val SEAM_ROWS = 8

    /**
     * [rows] cross an edge: rows[edge - 1] and rows[edge] are the two sides. Returns the change across the edge, the
     * usual change between rows around it, whether that is a hard line, and how many flat rows the mirror's side starts
     * with (a gap). [outsideFirst]: the mirror is the rows before the edge (the top mirror).
     */
    internal fun seamScore(rows: Array<IntArray>, edge: Int, outsideFirst: Boolean): JSONObject {
        fun diff(a: IntArray, b: IntArray): Double { var s = 0.0; for (i in a.indices) s += Math.abs(a[i] - b[i]); return s / Math.max(1, a.size) }
        fun std(a: IntArray): Double { val m = a.average(); return Math.sqrt(a.sumOf { (it - m) * (it - m) } / Math.max(1, a.size)) }
        val steps = (0 until rows.size - 1).map { i -> diff(rows[i], rows[i + 1]) }
        val across = steps[edge - 1]
        val around = steps.filterIndexed { i, _ -> Math.abs(i - (edge - 1)) > 1 }.sorted().let { s -> if (s.isEmpty()) 0.0 else s[s.size / 2] }
        val outside = if (outsideFirst) rows.take(edge).reversed() else rows.drop(edge)
        val inside = if (outsideFirst) rows.drop(edge) else rows.take(edge).reversed()
        val mirrorTexture = outside.drop(2).map { std(it) }.average()
        var flat = 0
        for (r in outside) { if (std(r) < 2.5 && std(inside[0]) > 8) flat++ else break }
        val line = across >= 10 && across >= 3 * Math.max(around, 1.5) && mirrorTexture > 6
        return JSONObject().put("across", Math.round(across * 10) / 10.0).put("around", Math.round(around * 10) / 10.0)
            .put("mirror", mirrorTexture > 6).put("line", line).put("gapRows", if (mirrorTexture > 6) flat else 0)
    }

    // ------------------------------------------------------------------ playback (user 2026-12-02: "▶ 눌러도 바로 ▶로 돌아가고 소리 없음")

    private fun playback(c: Context) {
        val it = add("playback", "plays since the app started")
        val list = PlayWatch.recent()
        val done = list.filter { p -> p.result != "watching" }
        val bad = done.filter { p -> p.bad }
        val recentBad = done.takeLast(5).count { p -> p.bad }
        val detail = list.joinToString("\n") { p -> PlayWatch.line(p) }
        when {
            done.isEmpty() -> it.done("SKIP", "no song started or ▶ pressed since the app started: play something, then run again", detail.ifEmpty { null })
            recentBad > 0 -> it.done("FAIL", bad.size.toString() + " of " + done.size + " plays went wrong: " + bad.last().result + " (" + bad.last().route + ")", detail)
            bad.isNotEmpty() -> it.done("WARN", bad.size.toString() + " of " + done.size + " plays went wrong earlier, the last 5 were fine", detail)
            else -> it.done("PASS", done.size.toString() + " plays, all kept playing", detail)
        }
        val now = add("playback", "playing now")
        if (Player.track == null || !Player.playing) { now.done("SKIP", "nothing playing now"); return }
        val p0 = Player.position()
        sleep(2500)
        val moved = Player.position() - p0
        val here = onMain { Player.onThisPhone() } == true
        val am = c.getSystemService(android.media.AudioManager::class.java)
        val sound = am?.isMusicActive == true
        val route = if (here) "this phone" else "another device"
        when {
            !Player.playing -> now.done("FAIL", "stopped by itself during the check")
            moved < 1000 -> now.done("FAIL", "shows playing, position moved " + moved + " ms in 2.5 s (" + route + ")")
            here && !sound -> now.done("FAIL", "shows playing on this phone, but no sound is playing")
            else -> now.done("PASS", "position moving" + if (here) ", sound on" else " (on $route)")
        }
    }

    // ------------------------------------------------------------------ battery (user 2026-12-02: CPU 2h36m a day)

    private fun battery(c: Context) {
        val it = add("battery", "CPU while in the background")
        val last = PlayWatch.last
        val sb = StringBuilder()
        if (PlayWatch.totalBgWallMs > 0) sb.append(String.format(Locale.US, "all background stretches since the app started: %d min, CPU %.1f s (%.2f%% of one core)\n",
            PlayWatch.totalBgWallMs / 60_000, PlayWatch.totalBgCpuMs / 1000.0, PlayWatch.percent(PlayWatch.totalBgCpuMs, PlayWatch.totalBgWallMs)))
        val bm = c.getSystemService(android.os.BatteryManager::class.java)
        sb.append("battery ").append(bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1).append("%, charging ").append(bm?.isCharging)
        sb.append(", playing ").append(Player.playing).append(", video lyrics need charging ").append(MainActivity.prefs(c).getBoolean("lyr_video_ocr_charging", true)).append('\n')
        if (last == null) { it.done("SKIP", "the app was not in the background for a minute since it started: leave it for a while (playing or not), come back and run again", sb.toString()); return }
        val pct = PlayWatch.percent(last.cpuMs, last.wallMs)
        sb.append("last stretch: ").append(last.wallMs / 60_000).append(" min, CPU ").append(last.cpuMs).append(" ms\nthreads that used most:\n  ").append(last.top.joinToString("\n  "))
        val sum = String.format(Locale.US, "last time away %d min: CPU %.1f s (%.2f%% of one core)", last.wallMs / 60_000, last.cpuMs / 1000.0, pct) +
            (last.top.firstOrNull()?.let { t -> ", most: $t" } ?: "")
        it.done(if (pct > 5) "FAIL" else if (pct > 1.5) "WARN" else "PASS", sum, sb.toString())
    }

    // ------------------------------------------------------------------ lyrics: translation mixed into the original (user 2026-12-02)

    private fun script(s: String): Char? {
        var h = 0; var k = 0; var l = 0
        for (ch in s) when {
            ch in '가'..'힣' || ch in 'ㄱ'..'ㆎ' -> h++
            ch in '぀'..'ヿ' -> k++
            ch in 'A'..'Z' || ch in 'a'..'z' -> l++
        }
        val n = h + k + l
        if (n < 2) return null
        return when { h * 2 > n -> 'h'; k > 0 && k * 4 >= n -> 'k'; l * 2 > n -> 'l'; else -> null }
    }

    /**
     * Lines of a song's original lyrics in Korean while most of them are Japanese or English: the source put its
     * translation into the original. Returns (such lines, lines with a script) — (0, n) when the song is Korean.
     */
    internal fun mixedLines(texts: List<String>): Pair<Int, Int> {
        val sc = texts.mapNotNull { t -> script(t) }
        if (sc.isEmpty()) return 0 to 0
        val main = sc.groupingBy { c -> c }.eachCount().maxByOrNull { e -> e.value }!!.key
        if (main == 'h') return 0 to sc.size
        return sc.count { c -> c == 'h' } to sc.size
    }

    private fun mixedNote(r: Lyrics.Result?): String {
        if (r == null) return ""
        val (bad, n) = mixedLines(r.lines.map { l -> l.text ?: "" })
        return if (bad >= 3 && bad * 10 >= n) ", $bad of $n original lines are Korean (translation mixed in?)" else ""
    }

    private fun screenChanges() {
        val list = synchronized(events) { ArrayList(events) }
        val it = add("transitions", "window changes since the app started")
        val resizes = list.count { it.contains(" -> ") }
        val recreated = list.count { it.contains("re-created") }
        when {
            resizes == 0 -> it.done("SKIP", "no window change since the app started: fold or unfold once, then run again", list.joinToString("\n"))
            recreated > 0 -> it.done("FAIL", "$resizes changes, activity re-created $recreated times", list.joinToString("\n"))
            // (the guided steps judge each change; this is only the log since the app started)
            else -> it.done("INFO", "$resizes changes since the app started, never re-created", list.joinToString("\n"))
        }
    }

    // ------------------------------------------------------------------ sound output

    private fun sound(c: Context) {
        val it = add("sound", "output and quality badge")
        val t0 = SystemClock.elapsedRealtime()
        AudioInfo.init(c)
        sleep(300)
        val spec = AudioInfo.current(c)
        if (spec.isBt && spec.deviceName.isNotBlank()) privates.add(spec.deviceName.trim())
        val tier = AudioInfo.hiResTier(c, spec)
        // (as the player does since user 2026-12-02 "음질 말인데 파일 음질 보여줘. 코덱이랑": the song's own quality first,
        // the output's only where that is not known)
        val sq = SourceQuality.of(c, Player.track)
        val steps = if (sq != null) SourceQuality.steps(sq) else NowPlaying.badgeSteps(spec, tier)
        val sb = StringBuilder()
        sb.append("output: ").append(spec.deviceName.ifEmpty { "this phone" }).append(" bt=").append(spec.isBt).append(" usb=").append(spec.isUsbDac)
            .append(" wired=").append(spec.isWired).append('\n')
        sb.append("codec: \"").append(spec.codec).append("\" bits=").append(spec.bits).append(" kHz=").append(spec.khz).append(" tier=").append(tier).append('\n')
        sb.append("badge: ").append(steps.joinToString(" | ")).append('\n')
        val am = c.getSystemService(android.media.AudioManager::class.java)
        am?.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)?.forEach { d ->
            if (d.type in BT_TYPES && d.productName.isNotBlank()) privates.add(d.productName.toString().trim())
            sb.append("device type ").append(d.type).append(" \"").append(d.productName).append("\" rates=")
                .append(d.sampleRates.joinToString(",")).append(" encodings=").append(d.encodings.joinToString(",")).append('\n')
        }
        sb.append(AudioInfo.debugRaw(c))
        val ms = SystemClock.elapsedRealtime() - t0
        val label = steps[0]
        when {
            !spec.isBt && !spec.isUsbDac && !spec.isWired -> it.done("INFO", "this phone's speaker: badge \"" + label + "\"", sb.toString(), ms)
            sq != null -> it.done("PASS", "the song's quality, badge \"" + label + "\" (" + sq.basis + "); output " + spec.deviceName + (if (spec.isBt && spec.codec.isEmpty()) ", its codec not given by Android" else ""), sb.toString(), ms)
            spec.isBt && spec.codec.isEmpty() -> it.done("WARN", spec.deviceName + ": codec not read, badge \"" + label + "\"", sb.toString(), ms)
            label.isEmpty() -> it.done("FAIL", spec.deviceName + ": badge empty", sb.toString(), ms)
            else -> it.done("PASS", spec.deviceName + ": badge \"" + label + "\"", sb.toString(), ms)
        }
    }

    // ------------------------------------------------------------------ Spotify

    /** Bluetooth outputs (SCO, A2DP, LE headset / speaker / broadcast): their names are often a person's ("Kim's Buds"). */
    private val BT_TYPES = intArrayOf(7, 8, 26, 27, 30)

    private fun mask(s: String) = if (s.length <= 8) "(short)" else s.substring(0, 4) + "…" + s.substring(s.length - 4)

    private fun spotify() {
        val st = add("spotify", "sign-in and request limit")
        val id = Spotify.clientId()
        val sb = StringBuilder()
        sb.append("client ID: ").append(if (id.isEmpty()) "not set" else mask(id)).append('\n')
        sb.append("signed in: ").append(Spotify.loggedIn()).append(", plan: ").append(Spotify.product).append(", streaming scope: ").append(Spotify.hasScope("streaming")).append('\n')
        val left = Spotify.rateLimitLeftMs()
        sb.append("waiting: ").append(if (left > 0) (left / 60_000).toString() + " min (" + Spotify.lastRateReason + ", daily quota " + Spotify.lastRateQuota + ")" else "no").append('\n')
        sb.append("web player fallback: ").append(if (SpotifyOpen.enabled()) "on" else "off").append(", usable ").append(SpotifyOpen.usable()).append('\n')
        // (user 2026-12-02 "api 호출은 중요한거에만": today's use, so the browsing budget can be set from a real day)
        sb.append("API today: ").append(Spotify.apiToday()).append(" sent, browsing ").append(Spotify.browseToday()).append(" / budget ")
            .append(Spotify.BROWSE_BUDGET).append(", held back by the budget this run ").append(Spotify.statBudget.get()).append('\n')
        sb.append("Spotify app session: ").append(Img.appContext?.let { SpotifySession.describe(it) } ?: "-")
        when {
            id.isEmpty() -> st.done("FAIL", "no Client ID", sb.toString())
            !Spotify.loggedIn() -> st.done("FAIL", "not signed in", sb.toString())
            left > 0 && Spotify.lastRateQuota -> st.done(if (SpotifyOpen.usable()) "WARN" else "FAIL", "daily quota used up, " + (left / 3_600_000 + 1) + " h left", sb.toString())
            left > 0 -> st.done("WARN", "Spotify asks to wait " + (left / 1000) + " s", sb.toString())
            else -> st.done("PASS", "signed in, no wait", sb.toString())
        }
        val me = add("spotify", "Web API answer (/me)")
        if (Spotify.loggedIn() && left == 0L) {
            val t0 = SystemClock.elapsedRealtime()
            try {
                val o = Spotify.call("GET", "/me", null)
                me.done("PASS", "answered (" + (if (o.has("id")) "profile" else "empty") + ")", null, SystemClock.elapsedRealtime() - t0)
            } catch (e: Spotify.ApiError) {
                me.done("FAIL", "HTTP " + e.code + " " + e.reason + ": " + e.message, null, SystemClock.elapsedRealtime() - t0)
            } catch (e: Exception) {
                me.done("FAIL", e.javaClass.simpleName + ": " + e.message, null, SystemClock.elapsedRealtime() - t0)
            }
        } else me.done("SKIP", if (left > 0) "not asked while Spotify asks to wait" else "not signed in")
        val web = add("spotify", "web player fallback (an album)")
        if (!SpotifyOpen.enabled()) web.done("SKIP", "switched off in settings")
        else {
            val t0 = SystemClock.elapsedRealtime()
            val o = try { SpotifyOpen.get("/albums/4aawyAB9vmqN3uQ7FjRGTy") } catch (e: Exception) { null }
            val ms = SystemClock.elapsedRealtime() - t0
            if (o != null && o.optString("name").isNotEmpty()) web.done("PASS", "\"" + o.optString("name") + "\", " + (o.optJSONObject("tracks")?.optJSONArray("items")?.length() ?: 0) + " songs", null, ms)
            else web.done("FAIL", "no answer from the web player (usable=" + SpotifyOpen.usable() + ")", SpotifyOpen.lastFailure, ms)
        }
        // (user 2026-12-02: signed in to the web player, the library comes from there too while the API waits; the answer's
        // keys go in the report when it cannot be read, so its reader can be fixed from a tester's report)
        val lib = add("spotify", "web player library (signed in)")
        if (!SpotifyOpen.enabled()) lib.done("SKIP", "switched off in settings")
        else if (!SpotifyOpen.signedIn()) lib.done("SKIP", "web player not signed in")
        else {
            val parts = ArrayList<String>()
            var bad = 0
            val detail = StringBuilder()
            val t0 = SystemClock.elapsedRealtime()
            for ((name, path) in listOf("liked" to "/me/tracks?limit=5", "playlists" to "/me/playlists?limit=5",
                    "albums" to "/me/albums?limit=5", "artists" to "/me/following?type=artist&limit=5")) {
                SpotifyOpen.lastFailure = null
                val o = try { SpotifyOpen.get(path) } catch (e: Exception) { null }
                val src = o?.optJSONObject("artists") ?: o
                if (src?.optJSONArray("items") != null) parts.add(name + " " + src.optInt("total"))
                else { bad++; parts.add("$name failed"); detail.append(name).append(": ").append(SpotifyOpen.lastFailure).append('\n') }
            }
            val pl = try { SpotifyOpen.get("/playlists/37i9dQZF1DXcBWIGoYBM5M") } catch (e: Exception) { null }
            if (pl?.optJSONObject("items")?.optJSONArray("items") != null) parts.add("public playlist " + pl.optJSONObject("items")!!.optJSONArray("items")!!.length())
            else { bad++; parts.add("public playlist failed"); detail.append("playlist: ").append(SpotifyOpen.lastFailure).append('\n') }
            lib.done(if (bad == 0) "PASS" else "FAIL", parts.joinToString(", "), detail.toString().ifEmpty { null }, SystemClock.elapsedRealtime() - t0)
        }
        val disk = Spotify.diskCacheSize()
        val fresh = Spotify.statFresh.get(); val stale = Spotify.statStale.get(); val net = Spotify.statNet.get()
        val total = fresh + stale + net
        add("spotify", "cache since the app started").done("INFO",
            (if (total == 0) "no requests yet" else String.format(Locale.US, "%d%% from the cache", (fresh + stale) * 100 / total)) +
                ", " + disk[0] + " saved answers (" + disk[1] / 1_000_000 + " MB)",
            "fresh from cache " + fresh + ", old answers standing in " + stale + ", sent " + net + ", 429 answers " + Spotify.stat429.get() +
                ", web player answers " + Spotify.statWeb.get() + " (failed " + Spotify.statWebFail.get() + ")")
    }

    // ------------------------------------------------------------------ Apple Music

    private fun apple(m: MainActivity) {
        val it = add("apple", "web player, sign-in kept")
        if (!AppleMusic.used(m)) { it.done("SKIP", "Apple Music was never used on this phone"); return }
        val t0 = SystemClock.elapsedRealtime()
        if (AppleMusic.web == null) onMain { AppleMusic.start(m, m.root) }
        var waited = 0L
        while (waited < 45_000 && !AppleMusic.kitReady && AppleMusic.problem == null) { sleep(500); waited += 500 }
        var w2 = 0L
        while (w2 < 15_000 && AppleMusic.restoring) { sleep(500); w2 += 500 }
        val ms = SystemClock.elapsedRealtime() - t0
        val signedBefore = MainActivity.prefs(m).getBoolean("apple_signed_in", false)
        val cookies = try { CookieManager.getInstance().getCookie("https://music.apple.com") } catch (e: Throwable) { null }
        val names = cookies?.split(';')?.map { c -> c.substringBefore('=').trim() }?.filter { n -> n.isNotEmpty() } ?: emptyList()
        val sb = StringBuilder()
        sb.append("MusicKit ready: ").append(AppleMusic.kitReady).append(", problem: ").append(AppleMusic.problem).append('\n')
        sb.append("signed in now: ").append(AppleMusic.authorized).append(", signed in before: ").append(signedBefore).append(", restoring: ").append(AppleMusic.restoring).append('\n')
        sb.append("cookies (names only): ").append(names.joinToString(", ").ifEmpty { "none" }).append('\n')
        sb.append("media-user-token cookie: ").append(names.contains("media-user-token")).append('\n')
        sb.append("Widevine: ").append(widevine())
        when {
            !AppleMusic.kitReady -> it.done("FAIL", "page did not come up (" + (AppleMusic.problem ?: "timeout") + ")", sb.toString(), ms)
            signedBefore && !AppleMusic.authorized -> it.done("FAIL", "signed in before, but not now (sign-in not kept)", sb.toString(), ms)
            !AppleMusic.authorized -> it.done("WARN", "page up, not signed in", sb.toString(), ms)
            else -> it.done("PASS", "page up and signed in", sb.toString(), ms)
        }
    }

    private fun widevine(): String = try {
        val uuid = java.util.UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
        if (!android.media.MediaDrm.isCryptoSchemeSupported(uuid)) "not supported"
        else android.media.MediaDrm(uuid).let { d -> try { "security level " + d.getPropertyString("securityLevel") } finally { d.close() } }
    } catch (e: Throwable) { "? (" + e.javaClass.simpleName + ")" }

    // ------------------------------------------------------------------ lyrics

    /** Songs every phone can ask for, with the current one first. */
    private fun samples(now: Player.Track?): List<Player.Track> {
        val out = ArrayList<Player.Track>()
        if (now != null && !now.name.isNullOrEmpty()) out.add(copy(now))
        out.add(sample("IU", "밤편지", "Palette", 253_000))
        out.add(sample("YOASOBI", "アイドル", "アイドル", 213_000))
        out.add(sample("Ed Sheeran", "Shape of You", "÷", 233_712))
        return out
    }

    private fun sample(artist: String, name: String, album: String, ms: Long) = Player.Track().apply {
        id = "selftest-" + Integer.toHexString((artist + name).hashCode()); this.artist = artist; this.name = name; this.album = album; duration = ms
    }

    /** The song under an id of its own, so the lookups leave nothing behind for the real song. */
    private fun copy(t: Player.Track) = Player.Track().apply {
        id = "selftest-" + t.id; uri = t.uri; name = t.name; artist = t.artist; album = t.album; duration = t.duration; isrc = t.isrc
    }

    private fun label(t: Player.Track) = t.artist + " - " + t.name

    private fun lyricsNow(now: Player.Track?) {
        val it = add("lyrics", "now playing: what was found")
        if (now == null) { it.done("SKIP", "no song playing"); return }
        val r = Lyrics.current(now.id)
        val sb = StringBuilder()
        sb.append(label(now)).append('\n')
        if (r != null) {
            sb.append("source: ").append(r.source).append(", ").append(r.lines.size).append(" lines, synced ").append(r.synced)
                .append(", translated lines ").append(r.lines.count { l -> !l.trans.isNullOrEmpty() }).append(r.webPage?.let { p -> ", page $p" } ?: "").append('\n')
        }
        for ((k, v) in listOf("namuwiki" to Lyrics.namuDiag(now.id), "web" to LyricsWeb.diag(now.id), "youtube" to LyricsYouTube.diag(now.id),
                "genius" to LyricsGenius.diag(now.id), "video ocr" to LyricsVideoOcr.diag(now.id))) {
            if (v != null) sb.append("[").append(k).append("] ").append(v.trim()).append('\n')
        }
        val mixed = mixedNote(r)
        if (r == null) it.done("WARN", "no lyrics for this song (yet)", sb.toString())
        else it.done(if (mixed.isNotEmpty()) "WARN" else "INFO", r.source + ": " + r.lines.size + " lines" + (if (r.synced) " synced" else "") +
            ", " + r.lines.count { l -> !l.trans.isNullOrEmpty() } + " translated" + mixed, sb.toString())
    }

    private fun providers(c: Context, now: Player.Track?) {
        val tracks = samples(now)
        val pool = Executors.newFixedThreadPool(4)
        try {
            for ((i, id) in Lyrics.PROVIDER_IDS.withIndex()) {
                if (id == Lyrics.SRC_NAMU) continue   // its own section
                val name = Lyrics.PROVIDER_NAMES[i]
                val it = add("lyrics", "provider: $name")
                val t0 = SystemClock.elapsedRealtime()
                val jobs: List<Pair<Player.Track, Future<String>>> = tracks.map { t ->
                    t to pool.submit<String> {
                        val s0 = SystemClock.elapsedRealtime()
                        LyricsNet.begin()
                        if (id == Lyrics.SRC_YOUTUBE) LyricsYouTube.probing(true)
                        val r = try { Lyrics.probeProvider(c, t, id) } catch (e: Throwable) { null } finally { LyricsYouTube.probing(false) }
                        val ms = SystemClock.elapsedRealtime() - s0
                        when {
                            r != null -> "found: " + r.lines.size + " lines" + (if (r.synced) " synced" else "") + ", " + r.lines.count { l -> !l.trans.isNullOrEmpty() } + " translated" + mixedNote(r) + " (" + ms + " ms)"
                            LyricsNet.offline() -> "no answer: HTTP " + LyricsNet.lastStatus() + " (" + ms + " ms)"
                            // a refusal shows its code (0.9.53: SimpMusic, since removed, answered HTTP 403)
                            else -> "none (" + LyricsNet.lastStatus().let { s -> if (s > 0 && s != 200) "HTTP $s, " else "" } + ms + " ms)"
                        }
                    }
                }
                val lines = jobs.map { (t, f) ->
                    label(t) + ": " + try { f.get(40, TimeUnit.SECONDS) } catch (e: Exception) { f.cancel(true); "no answer in 40 s" } +
                        // YouTube says where it stopped (0.9.81: 0 of 4 songs and no reason shown)
                        (if (id == Lyrics.SRC_YOUTUBE) LyricsYouTube.diag(t.id)?.let { d -> "\n    " + d.trim().replace("\n", "\n    ") } ?: "" else "")
                }
                val found = lines.count { l -> l.contains(": found") }
                val dead = lines.count { l -> l.contains("no answer") }
                val mixed = lines.count { l -> l.contains("translation mixed in") }
                val enabled = Lyrics.isProviderEnabled(c, id)
                val sum = found.toString() + " of " + tracks.size + " songs" + (if (dead > 0) ", $dead without an answer" else "") +
                    (if (mixed > 0) ", $mixed with the translation in the original" else "") + (if (!enabled) " (switched off in settings)" else "")
                it.done(if (found > 0 && mixed == 0) "PASS" else if (dead == tracks.size) "FAIL" else "WARN", sum, lines.joinToString("\n"), SystemClock.elapsedRealtime() - t0)
            }
        } finally { pool.shutdownNow() }
    }

    private fun namu(now: Player.Track?) {
        for (t in samples(now).take(3)) {
            val it = add("lyrics", "Namuwiki: " + label(t))
            val log = StringBuilder()
            val t0 = SystemClock.elapsedRealtime()
            val m = try { Lyrics.probeNamu(t, log) } catch (e: Throwable) { log.append(e.javaClass.simpleName).append(": ").append(e.message); null }
            val ms = SystemClock.elapsedRealtime() - t0
            val bot = log.contains("bot check")
            if (m != null) {
                // (2026-12-02 first report: Vaundy "Gift" passed on another song's article, "1リッター分の愛をこめて")
                val doc = namuArticle(log.toString())
                val titles = listOfNotNull(t.name, Lyrics.cleanTitle(t.name ?: ""), LyricsTitle.cached(t.id)) + namuAltTitles(log.toString())
                val lines = m.pairs.size.toString() + " translated lines, " + m.plain.size + " plain"
                when {
                    doc == null -> it.done("WARN", "$lines; article name not in the log", log.toString(), ms)
                    titleMatches(doc, titles) -> it.done("PASS", "\"$doc\": $lines", log.toString(), ms)
                    else -> it.done("FAIL", "wrong article \"$doc\" for \"" + t.name + "\" ($lines)", log.toString(), ms)
                }
            } else it.done(if (bot) "FAIL" else "WARN", if (bot) "Namuwiki bot check" else "no article with lyrics", log.toString(), ms)
        }
    }

    /** The Namuwiki article the lookup took, from its log: the web search's pick, else the last article found. */
    internal fun namuArticle(log: String): String? {
        val lines = log.lines()
        lines.firstOrNull { it.startsWith("web search: ") && !it.startsWith("web search: no") }?.let { return it.removePrefix("web search: ").trim() }
        return lines.lastOrNull { it.contains(": article found") }?.substringBefore(": article found")?.trim()
    }

    /** Titles the lookup used besides the song's own ("title: Ibara → イバラ (…)"). */
    private fun namuAltTitles(log: String): List<String> =
        log.lines().filter { it.startsWith("title: ") && it.contains("→") }.map { it.substringAfter("→").substringBefore(" (").trim() }

    /** The article is named after one of [titles] (its "(artist)" / "(노래)" part left aside). */
    internal fun titleMatches(doc: String, titles: List<String>): Boolean {
        val base = Lyrics.norm(doc.replace(Regex("\\s*\\([^)]*\\)\\s*$"), ""))
        if (base.isEmpty()) return false
        return titles.any { t -> val n = Lyrics.norm(t); n.isNotEmpty() && (base == n || base.contains(n) || n.contains(base)) }
    }

    // ------------------------------------------------------------------ web search

    private fun web(now: Player.Track?) {
        val t = now ?: samples(null)[1]
        val title = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() } ?: Lyrics.cleanTitle(t.name ?: "")
        val artist = Lyrics.primaryArtist(t.artist)
        val q = "$artist $title 가사 번역"
        for (e in LyricsWeb.ENGINES) {
            val it = add("web", "search: $e")
            val log = StringBuilder()
            val t0 = SystemClock.elapsedRealtime()
            val links = try { LyricsWeb.probe(e, if (e == "namu") "$title $artist" else q, log) } catch (x: Throwable) { log.append("blocked: ").append(x.message); null }
            val ms = SystemClock.elapsedRealtime() - t0
            val blocked = log.lines().firstOrNull { l -> l.startsWith("blocked:") }
            val detail = "query: " + (if (e == "namu") "$title $artist" else q) + "\n" + log.toString().trim() +
                (links?.take(8)?.joinToString("") { l -> "\n  " + l.url } ?: "")
            when {
                blocked != null -> it.done("FAIL", blocked.removePrefix("blocked:").trim(), detail, ms)
                links == null -> it.done("FAIL", "no answer", detail, ms)
                links.isEmpty() -> it.done("WARN", "answered, no links", detail, ms)
                else -> it.done("PASS", links.size.toString() + " links, first " + (LyricsWeb.siteName(links[0].url) ?: links[0].url), detail, ms)
            }
        }
        if (now != null) {
            val it = add("web", "pages the lyrics search reads (now playing)")
            val t0 = SystemClock.elapsedRealtime()
            val rep = try { LyricsWeb.probeReport(copy(now), q) } catch (x: Throwable) { "stopped: " + x.message }
            val ms = SystemClock.elapsedRealtime() - t0
            val head = rep.lines().firstOrNull { l -> l.startsWith("■ pages") }?.removePrefix("■ ") ?: "see details"
            // (user 2026-12-02, "웹 가사 못 잡음": a page read with no lyrics in it is the failure to see)
            val (pages, withLyrics) = webPages(rep)
            when {
                rep.startsWith("stopped") || head.contains("no search answered") -> it.done("FAIL", head, rep, ms)
                pages == 0 -> it.done("WARN", head, rep, ms)
                withLyrics == 0 -> it.done("WARN", "$pages pages read, none had lyrics with a translation", rep, ms)
                else -> it.done("PASS", "$withLyrics of $pages pages had lyrics with a translation", rep, ms)
            }
        }
    }

    /** From the web search's report: the pages it read and how many had lyrics with a translation ("url → 12 lines …"). */
    internal fun webPages(rep: String): Pair<Int, Int> {
        val rows = rep.lines().dropWhile { l -> !l.startsWith("■ pages") }.drop(1).takeWhile { l -> !l.startsWith("■") }
            .filter { l -> l.startsWith("  ") && l.contains(" → ") }
        val good = rows.count { l -> Regex("→ (\\d+) lines with a translation").find(l)?.groupValues?.get(1)?.toIntOrNull()?.let { n -> n > 0 } == true }
        return rows.size to good
    }

    // ------------------------------------------------------------------ video reading

    private fun video(c: Context, now: Player.Track?) {
        try {
            LyricsVideoOcr.probe(c, now?.let { copy(it) }) { stage, status, detail ->
                add("video", "lyric video OCR: $stage").done(status, detail.lines().first(), detail)
            }
        } catch (e: Throwable) {
            add("video", "lyric video OCR").done("FAIL", e.javaClass.simpleName + ": " + e.message)
        }
    }

    private fun frames() {
        val it = add("frames", "frame timing (jank)")
        if (!FrameStats.enabled) { it.done("SKIP", "recorded in debug builds only"); return }
        val rep = FrameStats.report(false)
        val m = Regex("janky=(\\d+) \\(([0-9.]+)%\\)").find(rep)
        val pct = m?.groupValues?.get(2)?.toFloatOrNull() ?: 0f
        it.done(if (pct > 8f) "WARN" else "INFO", "janky frames " + FrameStats.summaryLine(), rep)
    }

    // ------------------------------------------------------------------ report

    private val STATUS_ORDER = listOf("FAIL", "WARN", "PASS", "INFO", "SKIP", "RUN")

    private val SCRUBS = listOf(
        Regex("github_pat_[A-Za-z0-9_]{20,}") to "‹token›",
        Regex("\\bgh[pousr]_[A-Za-z0-9]{20,}") to "‹token›",
        Regex("sk-ant-[A-Za-z0-9_-]{10,}") to "‹key›",
        Regex("\\b(bearer|basic)\\s+[A-Za-z0-9._~+/=-]{8,}", RegexOption.IGNORE_CASE) to "$1 ‹token›",
        Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{4,}") to "‹jwt›",
        Regex("\\b(BQ|AQ)[A-Za-z0-9_-]{60,}") to "‹token›",
        Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+") to "‹email›",
        Regex("\\b(media-user-token|myacinfo|itua|sp_dc|sp_key|sp_t|access_token|refresh_token|client_secret|password|token)([\"']?\\s*[=:]\\s*[\"']?)[^\\s\"';,&]{6,}",
            RegexOption.IGNORE_CASE) to "$1$2‹hidden›",
        Regex("spotify:user:[^\\s:\"]+") to "spotify:user:‹id›",
        Regex("open\\.spotify\\.com/user/[^\\s/?\"]+") to "open.spotify.com/user/‹id›",
        Regex("\\b[0-9a-fA-F]{32}\\b") to "‹id›",
        Regex("[A-Za-z0-9+/_-]{100,}={0,2}") to "‹long value›",
    )

    /**
     * Takes out of report text anything that looks like a secret or a person's account (tokens, bearer headers, JWTs,
     * e-mail addresses, cookie values, 32-hex client IDs, Spotify user ids, very long opaque strings) and the Bluetooth
     * device names seen in this run. The same patterns as the relay's (relay/src/index.js), which scrubs again.
     */
    @JvmStatic fun scrub(text: String): String {
        var s = text
        for (p in privates.sortedByDescending { it.length }) if (p.length >= 2) s = s.replace(p, "‹Bluetooth device›")
        for ((re, to) in SCRUBS) s = re.replace(s, to)
        return s
    }

    @JvmStatic fun counts(): Map<String, Int> = items.groupingBy { it.status }.eachCount()

    /** The settings row's line: the last run's counts, or that none ran yet. */
    @JvmStatic fun summaryLine(c: Context): String {
        if (running) return c.getString(R.string.selftest_running)
        val last = MainActivity.prefs(c).getString(PREF_LAST, null) ?: return c.getString(R.string.selftest_never)
        return last
    }

    private fun stamp(t: Long, fmt: String) = SimpleDateFormat(fmt, Locale.US).apply { timeZone = TimeZone.getDefault() }.format(Date(t))

    @JvmStatic fun markdown(): String {
        val sb = StringBuilder()
        val c = counts()
        sb.append("# Siren self test ").append(MainActivity.VERSION).append(" · ").append(Build.MODEL).append('\n')
        sb.append(stamp(startedAt, "yyyy-MM-dd HH:mm:ss z")).append(", ").append((Math.max(finishedAt, startedAt) - startedAt) / 1000).append(" s\n\n")
        sb.append("**").append(c["FAIL"] ?: 0).append(" fail · ").append(c["WARN"] ?: 0).append(" warn · ").append(c["PASS"] ?: 0)
            .append(" pass · ").append(c["SKIP"] ?: 0).append(" skipped**\n\n")
        sb.append("| | section | check | result | ms |\n|---|---|---|---|---|\n")
        for (i in items) sb.append("| ").append(i.status).append(" | ").append(i.section).append(" | ").append(i.name.replace("|", "/"))
            .append(" | ").append(i.summary.replace("|", "/").replace("\n", " ")).append(" | ").append(if (i.ms > 0) i.ms.toString() else "").append(" |\n")
        sb.append("\n## Details\n")
        for (i in items) {
            if (i.detail.isEmpty()) continue
            sb.append("\n### ").append(i.status).append(" · ").append(i.section).append(" · ").append(i.name).append("\n```\n").append(i.detail.toString().trim()).append("\n```\n")
        }
        return scrub(sb.toString())
    }

    @JvmStatic fun json(): JSONObject {
        val o = JSONObject()
        o.put("app", MainActivity.VERSION).put("device", Build.MANUFACTURER + " " + Build.MODEL).put("android", Build.VERSION.RELEASE)
            .put("started", stamp(startedAt, "yyyy-MM-dd'T'HH:mm:ssXXX")).put("seconds", (Math.max(finishedAt, startedAt) - startedAt) / 1000)
        val a = JSONArray()
        for (i in items) a.put(JSONObject().put("section", i.section).put("name", scrub(i.name)).put("status", i.status).put("summary", scrub(i.summary))
            .put("ms", i.ms).put("detail", scrub(i.detail.toString())))
        o.put("items", a)
        return o
    }

    private fun writeReport(c: Context) {
        val d = dir(c)
        File(d, "report.md").writeText(markdown())
        File(d, "report.json").writeText(json().toString(1))
        val n = counts()
        MainActivity.prefs(c).edit().putString(PREF_LAST, stamp(startedAt, "MM-dd HH:mm") + " · " +
            c.getString(R.string.selftest_counts, n["FAIL"] ?: 0, n["WARN"] ?: 0, n["PASS"] ?: 0)).apply()
    }

    /** report.md, report.json and the screenshots in one zip in the share folder; null when there is no report. */
    @JvmStatic fun zip(c: Context): File? {
        val d = dir(c)
        val md = File(d, "report.md")
        if (!md.isFile) return null
        val out = File(c.cacheDir, "share").apply { mkdirs() }.let { File(it, "siren_selftest.zip") }
        ZipOutputStream(FileOutputStream(out)).use { z ->
            fun put(f: File, name: String) { z.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            put(md, "report.md")
            File(d, "report.json").takeIf { it.isFile }?.let { put(it, "report.json") }
            shotsDir(c).listFiles()?.sortedBy { it.name }?.forEach { put(it, "shots/" + it.name) }
        }
        return out
    }

    // ------------------------------------------------------------------ GitHub token

    @JvmStatic fun hasToken(c: Context): Boolean = SecureVault.has(MainActivity.prefs(c), PREF_TOKEN)

    @JvmStatic fun setToken(c: Context, token: String?) {
        val p = MainActivity.prefs(c)
        if (token.isNullOrBlank()) SecureVault.remove(p, PREF_TOKEN) else SecureVault.put(p, PREF_TOKEN, token.trim())
    }

    // ------------------------------------------------------------------ sending (relay or the person's GitHub token)

    /** The relay this build sends reports to (CI fills it from the repository's secrets), or "" for none. */
    @JvmStatic fun relayUrl(): String = BuildConfig.SELFTEST_RELAY_URL

    @JvmStatic fun hasRelay(): Boolean = relayUrl().startsWith("https://") && BuildConfig.SELFTEST_RELAY_KEY.isNotEmpty()

    /** Whether a report can go up without the person doing anything: the relay, or their own token. */
    @JvmStatic fun canSend(c: Context): Boolean = hasRelay() || hasToken(c)

    /**
     * Sends the last report off the main thread: through the relay when this build has one (no token needed; when the
     * relay can't be reached and the person set a token, with the token instead), else with the person's own token.
     * [uploadUrl] then points at the GitHub issue the relay opened, or at the report's folder.
     */
    @JvmStatic fun uploadNow(c: Context) {
        val app = c.applicationContext
        val token = SecureVault.get(MainActivity.prefs(app), PREF_TOKEN)
        if (!hasRelay() && token.isNullOrBlank()) { upload = app.getString(R.string.selftest_no_token); notifyUi(); return }
        if (upload == "uploading") return
        upload = "uploading"
        relayNotice = null
        notifyUi()
        Thread({
            try {
                uploadUrl = if (hasRelay()) {
                    try { viaRelay(app) } catch (e: RelayLimit) { throw e } catch (e: Exception) {
                        if (token.isNullOrBlank()) throw e else withToken(app, token)
                    }
                } else withToken(app, token!!)
                upload = "ok"
            } catch (e: RelayLimit) {
                upload = app.getString(R.string.selftest_send_limit)
            } catch (e: Exception) {
                upload = e.message ?: e.javaClass.simpleName
            }
            notifyUi()
        }, "siren-selftest-upload").start()
    }

    internal class RelayLimit : Exception()
    private val SHOT_NAME = Regex("[A-Za-z0-9_.-]{1,80}\\.(jpg|jpeg|png|webp)")

    /**
     * The relay's three steps (relay/src/index.js): begin with the report's text, one request per screenshot, then
     * finish, which commits everything to the reports branch and opens an issue. Returns the issue's or folder's address.
     */
    private fun viaRelay(app: Context): String {
        val d = dir(app)
        val md = File(d, "report.md").takeIf { it.isFile }?.readText() ?: throw IllegalStateException("no report yet")
        val js = File(d, "report.json").takeIf { it.isFile }?.readText() ?: ""
        val shots = shotsDir(app).listFiles()?.filter { it.isFile && SHOT_NAME.matches(it.name) }?.sortedBy { it.name }?.take(24) ?: emptyList()
        val n = reportCounts(js)
        val begin = relay("/v1/begin", "application/json", JSONObject()
            .put("app", MainActivity.VERSION).put("model", Build.MODEL).put("android", Build.VERSION.RELEASE)
            .put("counts", JSONObject().put("fail", n["FAIL"] ?: 0).put("warn", n["WARN"] ?: 0).put("pass", n["PASS"] ?: 0).put("skip", n["SKIP"] ?: 0))
            .put("md", scrub(md)).put("json", scrub(js)).put("shots", JSONArray(shots.map { it.name })).toString())
        val ticket = begin.getString("ticket")
        val q = "?ticket=" + java.net.URLEncoder.encode(ticket, "UTF-8") + "&name="
        val files = JSONArray()
        for (f in shots) {
            val r = relay("/v1/file" + q + java.net.URLEncoder.encode(f.name, "UTF-8"), "text/plain",
                android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP))
            files.put(JSONObject().put("name", f.name).put("sha", r.getString("sha")))
        }
        val fin = relay("/v1/finish", "application/json", JSONObject().put("ticket", ticket).put("files", files).toString())
        relayNotice = fin.optString("notice").takeIf { it == "budget80" || it == "budget" || it == "credit" }
        return fin.optString("issue").takeIf { it.startsWith("https://") } ?: fin.getString("url")
    }

    /** The counts in the saved report.json (the run's items are gone after a restart), else the run's. */
    private fun reportCounts(js: String): Map<String, Int> = try {
        val a = JSONObject(js).getJSONArray("items")
        (0 until a.length()).map { a.getJSONObject(it).optString("status") }.groupingBy { it }.eachCount()
    } catch (e: Exception) { counts() }

    internal fun relay(path: String, type: String, body: String): JSONObject {
        val c = URL(relayUrl().trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000; c.readTimeout = 150_000  // finish waits for the summary
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("X-Siren-Key", BuildConfig.SELFTEST_RELAY_KEY)
            c.setRequestProperty("Content-Type", "$type; charset=utf-8")
            c.setRequestProperty("User-Agent", "Siren-selftest")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val text = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code == 429) throw RelayLimit()
            val o = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code != 200) throw IllegalStateException("relay HTTP " + code + (o.optString("error").takeIf { it.isNotEmpty() }?.let { ": $it" } ?: ""))
            return o
        } finally { c.disconnect() }
    }

    /**
     * Puts the last report (report.md, report.json, the screenshots) in `reports/<time>_<version>_<model>/` on the
     * repository's [BRANCH] in one commit, and the folder's name in `reports/LATEST`, through GitHub's Git data API with
     * the person's own token (stored with [SecureVault]). Returns the folder's address.
     */
    private fun withToken(app: Context, token: String): String {
        val folder = "reports/" + stamp(startedAt, "yyyyMMdd-HHmmss") + "_" + MainActivity.VERSION.replace(Regex("[^A-Za-z0-9.-]"), "") + "_" +
            Build.MODEL.replace(Regex("[^A-Za-z0-9-]"), "")
        val d = dir(app)
        val files = ArrayList<Pair<String, File>>()
        File(d, "report.md").takeIf { it.isFile }?.let { files.add("$folder/report.md" to it) }
        File(d, "report.json").takeIf { it.isFile }?.let { files.add("$folder/report.json" to it) }
        shotsDir(app).listFiles()?.sortedBy { it.name }?.forEach { files.add("$folder/shots/" + it.name to it) }
        if (files.isEmpty()) throw IllegalStateException("no report yet")
        val ref = gh(token, "GET", "/repos/$REPO/git/ref/heads/$BRANCH", null)
        val parent = if (ref.first == 200) JSONObject(ref.second).getJSONObject("object").getString("sha") else null
        if (ref.first != 200 && ref.first != 404) throw IllegalStateException(ghError(ref))
        val base = parent?.let { JSONObject(gh(token, "GET", "/repos/$REPO/git/commits/$it", null).second).getJSONObject("tree").getString("sha") }
        val tree = JSONArray()
        for ((path, f) in files) {
            val b64 = android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)
            val r = gh(token, "POST", "/repos/$REPO/git/blobs", JSONObject().put("content", b64).put("encoding", "base64"))
            if (r.first != 201) throw IllegalStateException(ghError(r))
            tree.put(JSONObject().put("path", path).put("mode", "100644").put("type", "blob").put("sha", JSONObject(r.second).getString("sha")))
        }
        tree.put(JSONObject().put("path", "reports/LATEST").put("mode", "100644").put("type", "blob").put("content", folder + "\n"))
        val tr = gh(token, "POST", "/repos/$REPO/git/trees", JSONObject().put("tree", tree).apply { if (base != null) put("base_tree", base) })
        if (tr.first != 201) throw IllegalStateException(ghError(tr))
        val n = counts()
        val msg = "Self test " + MainActivity.VERSION + " " + Build.MODEL + ": " + (n["FAIL"] ?: 0) + " fail, " + (n["WARN"] ?: 0) + " warn, " + (n["PASS"] ?: 0) + " pass"
        val cm = gh(token, "POST", "/repos/$REPO/git/commits", JSONObject().put("message", msg).put("tree", JSONObject(tr.second).getString("sha"))
            .put("parents", JSONArray().apply { if (parent != null) put(parent) }))
        if (cm.first != 201) throw IllegalStateException(ghError(cm))
        val sha = JSONObject(cm.second).getString("sha")
        val up = if (parent != null) gh(token, "PATCH", "/repos/$REPO/git/refs/heads/$BRANCH", JSONObject().put("sha", sha))
            else gh(token, "POST", "/repos/$REPO/git/refs", JSONObject().put("ref", "refs/heads/$BRANCH").put("sha", sha))
        if (up.first != 200 && up.first != 201) throw IllegalStateException(ghError(up))
        return "https://github.com/$REPO/tree/$BRANCH/$folder"
    }

    private fun ghError(r: Pair<Int, String>): String {
        val m = try { JSONObject(r.second).optString("message") } catch (e: Exception) { "" }
        return "GitHub HTTP " + r.first + (if (m.isNotEmpty()) ": $m" else "") + if (r.first == 401) " (token refused)" else if (r.first == 403 || r.first == 404) " (token needs Contents read and write on $REPO)" else ""
    }

    private fun gh(token: String, method: String, path: String, body: JSONObject?): Pair<Int, String> {
        val c = URL(GH + path).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000; c.readTimeout = 60_000
            // (Android's HttpURLConnection takes PATCH; the override header is only for one that does not)
            try { c.requestMethod = method } catch (e: java.net.ProtocolException) { c.requestMethod = "POST"; c.setRequestProperty("X-HTTP-Method-Override", method) }
            c.setRequestProperty("Authorization", "Bearer $token")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            c.setRequestProperty("User-Agent", "Siren-selftest")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally { c.disconnect() }
    }
}
