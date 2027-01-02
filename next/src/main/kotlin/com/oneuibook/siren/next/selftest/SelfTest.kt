package com.oneuibook.siren.next.selftest

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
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
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 자가 진단 (old SelfTest.kt, for Next's own state; b42 feedback 16): one run checks what only the phone can show (the
 * device and window, the player's layout as it is drawn now with a picture of the window, the cover and mirror, what
 * plays and where, the Spotify sign-in and its answers, the playing song's lyrics and every lyric provider) and writes
 * report.md / report.json; the report goes to the developer through Siren's relay (relay/, the old three steps) when the
 * person taps "개발자에게 보내기" (user 12-23 17:09 KST "누를 때만 보내기": it is public and holds pictures of the app), or by itself
 * after each run once they turn [PREF_AUTO] on. No token, password, cookie value, account name or output
 * device name goes in ([scrub]).
 */
object SelfTest {
    const val PREF_AUTO = "selftest_auto_upload"
    private const val PREF_LAST = "selftest_last"
    /** Whether a run sends its report by itself: only when the person has turned it on. */
    fun sendsByItself(p: SharedPreferences): Boolean = p.getBoolean(PREF_AUTO, false)
    const val REPO = "IHAIVAL/siren"
    const val BRANCH = "selftest-reports"
    /** The name the relay files this app's reports under (the old app sends its bare version). */
    val APP: String get() = "next-" + BuildConfig.VERSION_NAME

    class Item(val section: String, val name: String) {
        @Volatile var status = "RUN"
        @Volatile var summary = ""
        val detail = StringBuilder()
        @Volatile var ms = 0L
    }

    @Volatile var running = false
        private set
    val items = CopyOnWriteArrayList<Item>()
    @Volatile var startedAt = 0L
        private set
    @Volatile var finishedAt = 0L
        private set
    /** Sending: null (not tried), "uploading", "ok", or what went wrong. */
    @Volatile var upload: String? = null
        private set
    @Volatile var uploadUrl: String? = null
        private set
    /** What the relay said about the summaries after the last send: "budget80", "budget", "credit" or null. */
    @Volatile var relayNotice: String? = null
        private set
    @Volatile var phase: String = ""
        private set
    /** Names seen during the run that could identify a person (output device names), hidden in the report. */
    private val privates = CopyOnWriteArraySet<String>()
    /** Pages showing the run; called on the main thread after each change. */
    val listeners = ArrayList<Runnable>()
    /** The player as it is drawn now, one line per part (set by the player's screen while it is composed). */
    @Volatile var playerNow: (() -> String)? = null
    /** The player's control set (plan S1), set by the player's screen while it is composed; main thread only. */
    @Volatile var drive: Drive? = null

    private val main = Handler(Looper.getMainLooper())

    private fun notifyUi() = main.post { for (r in ArrayList(listeners)) r.run() }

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
        main.post { try { r = f() } catch (_: Throwable) { } finally { latch.countDown() } }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return r
    }

    fun dir(c: Context): File = File(c.filesDir, "selftest").apply { mkdirs() }
    private fun shotsDir(c: Context): File = File(dir(c), "shots").apply { mkdirs() }
    private fun prefs(c: Context) = c.getSharedPreferences("siren", Context.MODE_PRIVATE)

    /** Starts a run (main thread); does nothing while one runs. */
    fun start(a: Activity) {
        if (running) return
        running = true
        items.clear()
        privates.clear()
        upload = null
        uploadUrl = null
        startedAt = System.currentTimeMillis()
        finishedAt = 0
        phase = "start"
        shotsDir(a).listFiles()?.forEach { it.delete() }
        shotsTaken = 0
        notifyUi()
        val app = a.applicationContext as SirenApp
        Thread({
            try { runAll(a, app) } catch (e: Throwable) {
                add("run", "self test").done("FAIL", "stopped: " + e.javaClass.simpleName + ": " + e.message, android.util.Log.getStackTraceString(e))
            }
            finishedAt = System.currentTimeMillis()
            phase = "report"
            notifyUi()
            try { writeReport(app) } catch (_: Throwable) { }
            running = false
            phase = ""
            notifyUi()
            if (hasRelay() && sendsByItself(prefs(app))) uploadNow(app)
        }, "siren-selftest").start()
    }

    private fun runAll(a: Activity, app: SirenApp) {
        val now = app.store.value.track
        // (first: what the run itself plays would push the day's own lines out)
        buds()
        phase = "device"; notifyUi()
        device(a, app)
        widgets(a)
        exits(a)
        speed(a)
        lyricsFrames()
        phase = "player"; notifyUi()
        player(a, app)
        art(app, now)
        myMotion(app, now)
        shareFilm(app, now)
        shareSongFilm(app, now)
        phase = "round"; notifyUi()
        Round(RunEnv(a)).full(app.store.value.track != null)
        phase = "playback"; notifyUi()
        playback(app)
        unified(app)
        link(app)
        watch(app)
        car(app)
        musicServers(app)
        inAppPlayer(app)
        phase = "spotify"; notifyUi()
        spotify(app)
        phase = "apple"; notifyUi()
        artistArt(app)
        appleMotion(app, now)
        appleNotes(app, now)
        phase = "youtube music"; notifyUi()
        ytmStream(app, now)
        phase = "lyrics"; notifyUi()
        lyricsNow(app, now)
        providers(app, now)
        appleTtml()
        lyricVideo(a)
        phase = "transitions"; notifyUi()
        transitions(a, app)
    }

    // ------------------------------------------------------------------ rotation and fold / unfold, guided

    /** One thing the person is asked to do with the phone, and how its window looks when it is done (dp). */
    private class Step(val key: String, val ask: Int, val wait: Int = 30, val done: (Int, Int, Boolean) -> Boolean)

    @Volatile private var skipStep = false
    private var prompt: android.view.View? = null
    private var promptText: android.widget.TextView? = null

    /**
     * 0.0.7 feedback 17 ("자가 진단의 경우 .20처럼 돌리기 펴기 지시할것(펴기는 폴더블일때만 띄워야 해!)", old
     * SelfTest.transitions): a card at the foot of the window asks for each change in turn (가로로 / 세로로, and on a
     * foldable only, one with a hinge sensor: 접기 / 펴기 and the turns again on that screen) and waits for the window to
     * change (30 s, or 건너뛰기); after each the window must be the same one (not re-created), and the player as drawn
     * and a picture are kept. Ends in the shape it started in.
     * 2.0.0 b68 item 6 (plan S3): with a song playing, each step is followed by the round's cover and lyrics
     * ([Round.short]: moved there by the run itself, measured and pictured, then back), and Android's split screen steps
     * come last again (old app, each skippable).
     */
    private fun transitions(a: Activity, app: SirenApp) {
        fun size(): Pair<Int, Int>? = onMain { a.windowManager.currentWindowMetrics.bounds }?.let { b ->
            val d = a.resources.displayMetrics.density
            (b.width() / d).toInt() to (b.height() / d).toInt()
        }
        val (w0, h0) = size() ?: return
        val foldable = a.packageManager.hasSystemFeature(HINGE)
        val steps = plan(w0, h0, foldable, canSplit = onMain { a.isInMultiWindowMode } == false)
        val round = Round(RunEnv(a))
        try {
            for ((i, st) in steps.withIndex()) {
                val it = add("transitions", (i + 1).toString() + ". " + st.key)
                skipStep = false
                val ask = a.getString(st.ask)
                var left = st.wait
                var ok = false
                val before = size()
                while (left > 0 && !skipStep && !a.isDestroyed) {
                    showPrompt(a, ask + "  (" + left + ")")
                    Thread.sleep(1000)
                    left--
                    val now = size() ?: continue
                    if (now != before && st.done(now.first, now.second, onMain { a.isInMultiWindowMode } == true)) { ok = true; break }
                }
                hidePrompt()
                if (a.isDestroyed) { it.done("FAIL", "the screen was re-created (state lost)"); return }
                if (!ok) { it.done("SKIP", if (skipStep) "skipped" else "no change in " + st.wait + " s"); continue }
                Thread.sleep(2200)   // (the morph settles)
                val (w, h) = size() ?: (0 to 0)
                // (S3: the cover and the lyrics again, as many pictures as leave every later step one, S5)
                val pics = Round.stepShots(Round.MAX_SHOTS - shotsTaken, steps.size - i - 1)
                if (onMain { drive } != null && app.store.value.track != null) {
                    it.done("PASS", "${w}x${h}dp, kept")
                    round.short(true, (i + 1).toString() + ". " + st.key, "t" + (i + 1), pics)
                    continue
                }
                val text = onMain { playerNow?.invoke() }
                val shot = if (pics == 0) null else try { capture(a, "turn_" + (i + 1) + "_" + st.key.replace(' ', '_')) } catch (e: Throwable) { null }
                val detail = (text ?: "the player is not on screen") + if (shot != null) "\npicture: shots/" + shot.name else ""
                val verdict = text?.let { t -> judgeLayout(t) }?.takeIf { v -> v == "FAIL" }
                val mid = text?.let(::midway).orEmpty()
                if (mid.isNotEmpty()) it.done("FAIL", "${w}x${h}dp: " + restsPartWay(mid), detail)
                else if (verdict != null) it.done("FAIL", "${w}x${h}dp: a part of the player is outside the window", detail)
                else it.done("PASS", "${w}x${h}dp, kept", detail)
            }
        } finally { hidePrompt() }
    }

    private const val HINGE = "android.hardware.sensor.hinge_angle"

    /**
     * The changes asked for, from a window [w0]×[h0] dp: turned and back; on a [foldable] then folded (or unfolded), turned
     * and back there, and unfolded (or folded) again. A phone without a hinge is never asked to unfold.
     */
    private fun plan(w0: Int, h0: Int, foldable: Boolean, canSplit: Boolean = false): List<Step> {
        val land = Step("landscape", R.string.selftest_step_land) { w, h, _ -> w > h }
        val port = Step("portrait", R.string.selftest_step_port) { w, h, _ -> h >= w }
        val unfold = Step("unfolded", R.string.selftest_step_unfold) { w, h, _ -> minOf(w, h) >= 600 }
        val fold = Step("folded", R.string.selftest_step_fold) { w, h, _ -> minOf(w, h) < 600 }
        val turn = if (w0 > h0) listOf(port, land) else listOf(land, port)
        val steps = ArrayList<Step>(turn)
        if (foldable) {
            val inner = minOf(w0, h0) >= 600
            steps.add(if (inner) fold else unfold)
            steps.addAll(turn)
            steps.add(if (inner) unfold else fold)
        }
        // (plan S3, old app: Android's split screen and back, last, when the window is not in one already; 60 s and 45 s)
        if (canSplit) {
            steps.add(Step("split screen", R.string.selftest_step_split, 60) { _, _, multi -> multi })
            steps.add(Step("whole screen", R.string.selftest_step_unsplit, 45) { _, _, multi -> !multi })
        }
        return steps
    }

    /** The steps' keys for a window [w0]×[h0] dp (tests); [canSplit]: not in Android's split screen now. */
    internal fun planKeys(w0: Int, h0: Int, foldable: Boolean, canSplit: Boolean = false): List<String> = plan(w0, h0, foldable, canSplit).map { it.key }

    /** The card at the foot of the window asking for the next change, with 건너뛰기 (old showPrompt). */
    private fun showPrompt(a: Activity, text: String) = onMain {
        promptText?.let { if (prompt?.parent != null) { it.text = text; return@onMain } }
        val d = a.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).toInt()
        val box = android.widget.LinearLayout(a).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply { setColor(0xF0202024.toInt()); cornerRadius = 20f * d }
            setPadding(dp(20f), dp(14f), dp(12f), dp(14f))
            elevation = 24f * d
            isClickable = true
        }
        val tv = android.widget.TextView(a).apply { this.text = text; textSize = 16f; setTextColor(-1); typeface = android.graphics.Typeface.DEFAULT_BOLD }
        box.addView(tv, android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val skip = android.widget.TextView(a).apply {
            this.text = a.getString(R.string.selftest_skip_step); textSize = 15f; setTextColor(0xFF6EA8FF.toInt())
            setPadding(dp(14f), dp(10f), dp(8f), dp(10f))
            setOnClickListener { skipStep = true }
        }
        box.addView(skip)
        val lp = android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM)
        lp.setMargins(dp(16f), 0, dp(16f), dp(140f))
        (a.window.decorView as android.view.ViewGroup).addView(box, lp)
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

    // ------------------------------------------------------------------ device

    private fun device(a: Activity, app: SirenApp) {
        val it = add("device", "phone and app")
        val sb = StringBuilder()
        val pi = try { a.packageManager.getPackageInfo(a.packageName, 0) } catch (e: Exception) { null }
        sb.append("app: Siren Next ").append(BuildConfig.VERSION_NAME).append(" (code ").append(pi?.longVersionCode ?: 0).append(", ")
            .append(BuildConfig.BUILD_TYPE).append(")\n")
        sb.append("core (Rust): ").append(com.oneuibook.siren.next.core.Core.version).append('\n')
        // (files that could not be read whole, put aside instead of written over: core/siren-store)
        val broken = a.filesDir.walkTopDown().maxDepth(2).filter { ".broken" in it.name }.map { it.name + " " + it.length() + " bytes" }.toList()
        sb.append("saved files: ").append(if (broken.isEmpty()) "none broken" else "broken, put aside: " + broken.joinToString(", ")).append('\n')
        // (Android writes a settings file whole at each change in it: how much that is, docs/PROGRESS.md 3.17.1)
        sb.append("settings files: ").append(java.io.File(a.dataDir, "shared_prefs").listFiles().orEmpty().sortedByDescending { it.length() }.take(4)
            .joinToString(", ") { it.name.removeSuffix(".xml") + " " + (it.length() + 512) / 1024 + " KB" }).append('\n')
        sb.append("same songs written down: ").append(app.sameSong.links.size()).append(" pairs\n")
        sb.append("on-device sound (core): ").append(com.oneuibook.siren.next.local.SongOut.report()).append('\n')
        com.oneuibook.siren.next.core.OutputTest.report().lines().filter { it.isNotEmpty() }.forEach { sb.append("output test, ").append(it).append('\n') }
        sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" (").append(Build.DEVICE).append("), Android ")
            .append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT)
        oneUi()?.let { sb.append(", One UI ").append(it) }
        sb.append('\n')
        val wv = try { android.webkit.WebView.getCurrentWebViewPackage() } catch (e: Throwable) { null }
        sb.append("WebView: ").append(wv?.let { p -> p.packageName + " " + p.versionName } ?: "?").append('\n')
        sb.append("language: ").append(a.resources.configuration.locales.get(0)).append('\n')
        // (whether a font file of the user's is in use, and no more of it)
        com.oneuibook.siren.next.settings.Fonts.let { f -> sb.append("letters: ").append(f.scale).append('%').append(if (f.ownFile) ", the user's own font file" else "").append(f.trouble?.let { ", $it" } ?: "").append('\n') }
        val den = a.resources.displayMetrics.density
        val b = a.windowManager.currentWindowMetrics.bounds
        sb.append("window: ").append(Math.round(b.width() / den)).append('x').append(Math.round(b.height() / den)).append("dp, density ").append(den)
            .append(if (a.isInMultiWindowMode) ", split screen" else "").append(", refresh ")
            .append(String.format(Locale.US, "%.0f", a.display?.refreshRate ?: 0f)).append(" Hz")
            // (the split's corners follow it, Layout.splitR; 0: the device tells none)
            .append(", screen corners ").append(String.format(Locale.US, "%.1f", com.oneuibook.siren.next.screenCorner(a.display) / den)).append("dp\n")
        val pm = a.getSystemService(android.os.PowerManager::class.java)
        sb.append("battery saver: ").append(pm?.isPowerSaveMode).append('\n')
        sb.append("network: ").append(network(a)).append('\n')
        val t = app.store.value.track
        sb.append("playing: ").append(if (t == null) "nothing" else label(t) + " (" + t.id.source + ", " + t.durationMs / 1000 + " s, " +
            (if (app.store.value.playback.playing) "playing" else "paused") + ")")
        it.done("INFO", BuildConfig.VERSION_NAME + " · " + Build.MODEL + " · Android " + Build.VERSION.RELEASE, sb.toString())
    }

    /**
     * Plan 10.4 마 (12-20, the 3.1.0 widget drawn as the card at two rows on One UI): what the home screen says of each
     * Siren widget's size, to set the sizes its looks are keyed by from real values.
     */
    private fun widgets(c: Context) {
        val it = add("device", "home screen widgets")
        val text = com.oneuibook.siren.next.widget.WidgetShape.report(c)
        val n = text.lines().count { l -> l.contains(" #") }
        it.done("INFO", if (n == 0) "none" else "$n on the home screens", text)
    }

    /** How the app last ended (crashes, freezes): WARN when one came in the last day (Fable 0.0.13 b62 analysis, fix 1). */
    private fun exits(c: Context) {
        val it = add("device", "crashes and freezes")
        val ex = Exits.system(c)
        val now = System.currentTimeMillis()
        val bad = ex.any { x -> Exits.bad(x.reason) && now - x.at < 24 * 3600_000L }
        it.done(if (bad) "WARN" else "INFO", Exits.summary(ex, now), Exits.text(ex, Exits.kept(dir(c))))
    }

    /** Speed plan S0: the frames since the app started (or the last frame report) and how long the app took to come up. */
    private fun speed(c: Context) {
        val it = add("device", "speed")
        val fs = com.oneuibook.siren.next.ci.FrameStats
        val st = com.oneuibook.siren.next.ci.Startup
        it.done("INFO", fs.shortLine() + " · " + st.shortLine(c), fs.summary() + "\n" + st.text(c) + com.oneuibook.siren.next.browse.HomeMeter.line())
    }

    /**
     * 2.0.0 b68 item 13 K4 (user "가사창 왤케 버벅대지"): the lyrics page's frames since the app started (or the last frame
     * report), each probe switched on in Settings > Debug on its own line; WARN over 5 % late frames on the page as it is.
     */
    private fun lyricsFrames() {
        val it = add("device", "lyrics page frames")
        val fs = com.oneuibook.siren.next.ci.FrameStats
        // (2.0.1 b69 L4: what the lyrics library drew, and the automatic measurement and RenderThread sample)
        val lines = (fs.pageLines() + fs.lyricsLine() + "\n" + fs.rasterLine() + "\n" + com.oneuibook.siren.next.ci.LyricsProbe.line()).trim()
        val page = lines.lineSequence().firstOrNull { l -> l.startsWith("lyrics page:") }
        val late = page?.substringAfterLast("late ")?.substringBefore(" %")?.toDoubleOrNull()
        when {
            !fs.enabled -> it.done("INFO", "not recorded (release build)")
            page == null -> it.done("INFO", "lyrics page not shown since the last report: open it for a minute, then run again", lines.ifEmpty { null })
            else -> it.done(if (late != null && late > LYRICS_LATE_MAX) "WARN" else "INFO", page, lines)
        }
    }

    /** K4: at most this share of the lyrics page's frames late, in %. */
    private const val LYRICS_LATE_MAX = 5.0

    internal fun oneUi(): String? = try {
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

    private fun label(t: Track) = t.artist + " - " + t.title

    // ------------------------------------------------------------------ the player as drawn, and a picture of the window

    private fun player(a: Activity, app: SirenApp) {
        val it = add("player", "layout now")
        val text = onMain { playerNow?.invoke() }
        val shot = try { capture(a, "window") } catch (e: Throwable) { null }
        if (text == null) { it.done("WARN", "the player is not on screen", if (shot != null) "picture: shots/" + shot.name else null); return }
        val pic = if (shot != null) "\npicture: shots/" + shot.name else "\npicture: not taken"
        // (a value part-way is read again a moment later: only one that stays there is at rest part-way)
        val still = if (midway(text).isEmpty()) emptyList() else { Thread.sleep(REST_AGAIN_MS); onMain { playerNow?.invoke() }?.let(::midway).orEmpty() }
        if (still.isNotEmpty()) it.done("FAIL", restsPartWay(still), text + pic)
        else it.done(judgeLayout(text), text.lineSequence().firstOrNull().orEmpty(), text + pic)
    }

    /**
     * The player's movements at rest part-way, from the first line of [text] ("… open=1.0 expand=0.0 lyrics=0.0
     * sheet=0.1"): each of open / expand / lyrics / sheet strictly between its ends, as "sheet=0.1". 와이드 폴드 self test
     * 12-20: the sheet rested at 0.10 (0.013 after split screen) and the plateau and strip sat 38dp too high; nothing
     * flagged it. Every one of them rests at 0 or 1.
     */
    internal fun midway(text: String): List<String> {
        val head = text.lineSequence().firstOrNull() ?: return emptyList()
        return Regex("\\b(open|expand|lyrics|sheet)=(-?[\\d.]+(?:E-?\\d+)?)").findAll(head).mapNotNull { m ->
            val v = m.groupValues[2].toFloatOrNull() ?: return@mapNotNull null
            if (v > REST_EDGE && v < 1f - REST_EDGE) m.value else null
        }.toList()
    }

    internal fun restsPartWay(which: List<String>) = "the player rests part-way: " + which.joinToString(", ") + " (each rests at 0 or 1)"

    /** How near an end a value at rest may be (rounding of a run's last frame). */
    private const val REST_EDGE = 0.001f
    /** "layout now" reads a part-way value again after this long, in case it was on its way. */
    private const val REST_AGAIN_MS = 800L

    /** The player's parts in dp: a first line "window WxH kind … open= …", then "name: l,t,r,b" per part. */
    fun playerText(win: com.oneuibook.siren.next.layout.WindowSpec, lay: com.oneuibook.siren.next.layout.PlayerLayout, p: com.oneuibook.siren.next.state.Progress): String {
        fun box(b: com.oneuibook.siren.next.layout.Box) = String.format(Locale.US, "%.1f,%.1f,%.1f,%.1f", b.l, b.t, b.r, b.b)
        val sb = StringBuilder()
        sb.append("window ").append(String.format(Locale.US, "%.0fx%.0f", win.w, win.h)).append(" kind ").append(lay.kind).append(" open=").append(p.open)
            .append(" expand=").append(p.expand).append(" lyrics=").append(p.lyrics).append(" sheet=").append(p.sheet).append('\n')
        sb.append("insets: ").append(win.insets).append('\n')
        lay.pages?.let { sb.append("pages: ").append(box(it)).append('\n') }
        sb.append("pane: ").append(box(lay.pane)).append('\n')
        sb.append("cover: ").append(box(lay.cover)).append('\n')
        sb.append("plateau: ").append(box(lay.plateau)).append(if (lay.plateauCompact > 0f) " compact=" + lay.plateauCompact else "").append('\n')
        if (lay.stripAlpha > 0f) sb.append("strip: ").append(box(lay.strip)).append(if (lay.stripContent < 1f) " content=" + lay.stripContent else "").append('\n')
        // (b68 V5: on a melting stage the clip's box ends at the cover column's edge, never over the melt; the plateau
        // 8dp in from that edge)
        lay.clipStage?.let { c -> sb.append("clip box: ").append(box(c)).append(String.format(Locale.US, " (melt %.1f, plateau %.1f from its edge)", lay.stageMelt, lay.plateau.l - c.r)).append('\n') }
        sb.append("sheet: ").append(box(lay.sheet))
        return sb.toString()
    }

    /**
     * FAIL when a part of the open player lies outside its window ("outside" in a line of [playerNow]'s text), else
     * INFO. The lines are "name: l,t,r,b" in dp after a first line "window WxH kind …".
     */
    internal fun judgeLayout(text: String): String {
        val head = Regex("window (\\d+(?:\\.\\d+)?)x(\\d+(?:\\.\\d+)?)").find(text) ?: return "INFO"
        val w = head.groupValues[1].toFloat(); val h = head.groupValues[2].toFloat()
        if (!text.contains("open=1.0")) return "INFO"
        for (m in Regex("(?m)^(cover|plateau|strip): (-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+)").findAll(text)) {
            val (l, t, r, b) = m.groupValues.drop(2).map { it.toFloat() }
            // (the cover may bleed past the window's edges by design; a part wholly outside, or with no size, is wrong)
            if (r <= l || b <= t || r < 0f || l > w || b < 0f || t > h) return "FAIL"
        }
        return "INFO"
    }

    /** Pictures taken in this run; at most [Round.MAX_SHOTS] (what the relay takes). */
    @Volatile private var shotsTaken = 0

    /** The round's way to the run (plan S2): the player's control set, the main thread, the pictures, the report. */
    private class RunEnv(private val a: Activity) : RoundEnv {
        override fun drive(): Drive? = SelfTest.drive
        override fun <T> main(f: () -> T): T? = onMain(f = f)
        override fun sleep(ms: Long) = Thread.sleep(ms)
        override fun layout(): String? = onMain { playerNow?.invoke() }
        override fun shotsLeft(): Int = Round.MAX_SHOTS - shotsTaken
        override fun shoot(name: String, seams: Boolean): Shot? = try {
            // (plan S6: on the cover the mirror's four seams are read from the whole-size picture, old mirrorSeams)
            val boxes = if (seams) onMain { playerNow?.invoke() }?.let { Seams.boxes(it) } else null
            var read: Pair<String, Boolean>? = null
            val d = a.resources.displayMetrics.density
            val f = capture(a, name, boxes?.first?.let { c -> { bmp: Bitmap ->
                fun px(b: com.oneuibook.siren.next.layout.Box) = com.oneuibook.siren.next.layout.Box(b.l * d, b.t * d, b.r * d, b.b * d)
                read = try { Seams.read(bmp, px(c), boxes?.second?.let(::px)) } catch (e: Throwable) { null }
            } })
            f?.let { Shot(it.name, read?.first, read?.second == true) }
        } catch (e: Throwable) { null }
        override fun watch(ms: Long, action: () -> Unit): List<Frame> = watchFrames(ms, action)
        override fun report(section: String, name: String, status: String, summary: String, detail: String) {
            add(section, name).done(status, summary, detail.ifEmpty { null })
        }
    }

    /**
     * Runs [action] on the main thread and writes down, on every frame for [ms], the bottom bar as drawn
     * ([com.oneuibook.siren.next.ui.Dock.drawn]) and the player's pane and open value (old watchDock). Oldest first.
     */
    private fun watchFrames(ms: Long, action: () -> Unit): List<Frame> {
        val out = java.util.Collections.synchronizedList(ArrayList<Frame>())
        val until = SystemClock.uptimeMillis() + ms
        onMain {
            val cb = object : android.view.Choreographer.FrameCallback {
                override fun doFrame(t: Long) {
                    val g = com.oneuibook.siren.next.ui.Dock.drawn
                    val st = drive?.state()
                    out.add(Frame(g?.pill, g?.mini, g?.foldTab, st?.pane, st?.open ?: -1f))
                    if (SystemClock.uptimeMillis() < until) android.view.Choreographer.getInstance().postFrameCallback(this)
                }
            }
            android.view.Choreographer.getInstance().postFrameCallback(cb)
            action()
        }
        Thread.sleep(ms + 100)
        return synchronized(out) { ArrayList(out) }
    }

    private fun capture(a: Activity, name: String, whole: ((Bitmap) -> Unit)? = null): File? {
        if (shotsTaken >= Round.MAX_SHOTS) return null
        val win = a.window ?: return null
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
        shotsTaken++
        whole?.invoke(bmp)
        val half = Bitmap.createScaledBitmap(bmp, w / 2, h / 2, true)
        bmp.recycle()
        val f = File(shotsDir(a), "$name.jpg")
        FileOutputStream(f).use { half.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        half.recycle()
        return f
    }

    private fun art(app: SirenApp, now: Track?) {
        val it = add("player", "cover and mirror")
        if (now == null) { it.done("SKIP", "no song playing"); return }
        val a = app.art.ready.value[now.id]
        val kept = File(app.cacheDir, com.oneuibook.siren.next.art.TrackArtStore.SHEET_DIR).listFiles()?.size ?: 0
        val next = app.store.value.upNext.take(2).count { app.art.ready.value[it.id]?.whole == true }
        val far = app.store.value.upNext.drop(3).take(com.oneuibook.siren.next.art.TrackArtStore.FAR_MAX).mapNotNull { t -> t.artUrl }.distinct()
        val detail = "cover address: " + (if (now.artUrl == null) "none" else "yes") + "\ncover: " + (a?.cover?.let { c -> c.width.toString() + "x" + c.height } ?: "not loaded") +
            "\nmirror: " + (if (a?.whole == true) "built" else "not built") + "\nnext two songs' mirrors built: " + next + "\nmirrors kept on the phone: " + kept +
            // (2.8.7: the songs further ahead in 이어서 재생, their sheets made onto the disk whether liked or not)
            "\nfurther ahead: " + far.count { u -> app.art.hasSheet(u) } + " of " + far.size + " songs' mirrors on the phone, " + app.art.farMade + " made since the app started"
        when {
            now.artUrl == null -> it.done("INFO", "the song has no cover", detail)
            a == null -> it.done("WARN", "cover not loaded", detail)
            !a.whole -> it.done("WARN", "cover shown, mirror not built yet", detail)
            else -> it.done("PASS", "cover and mirror ready, " + kept + " mirrors kept", detail)
        }
    }

    // ------------------------------------------------------------------ what plays, and where

    private fun playback(app: SirenApp) {
        val it = add("playback", "state and output")
        val s = app.store.value
        if (s.output.name.length >= 2) privates.add(s.output.name)
        com.oneuibook.siren.next.output.Outputs.nameOf(s.output, app.link.peers.value, app.link.friends.value).let { n -> if (n.length >= 2) privates.add(n) }
        val kind = when (s.output.kind) {
            OutputDevice.Kind.THIS_PHONE -> "this phone"; OutputDevice.Kind.BLUETOOTH -> "Bluetooth"; OutputDevice.Kind.WIRED -> "wired"
            OutputDevice.Kind.USB -> "USB"; OutputDevice.Kind.CONNECT -> "Spotify Connect (" + s.output.type.ifEmpty { "?" } + ")"
            OutputDevice.Kind.SIREN -> "remote of another Siren (" + s.output.type.ifEmpty { "?" } + ")"
        }
        val sb = StringBuilder()
        sb.append("playing: ").append(s.playback.playing).append(", position ").append(s.playback.positionMs / 1000).append(" s of ").append(s.playback.durationMs / 1000).append(" s\n")
        sb.append("shuffle ").append(s.shuffle).append(", repeat ").append(s.repeat).append('\n')
        sb.append("output: ").append(kind).append('\n')
        sb.append("from: ").append(s.context.kind).append(", up next ").append(s.upNext.size).append(" songs\n")
        sb.append("in-app player (streaming scope): ").append(app.auth.hasScope("streaming"))
        // (0.0.7 feedback 3, "곡 넘길때마다 튓튓": the in-app player's last fades as the page timed them)
        val fades = com.oneuibook.siren.next.spotify.SpotifyWebDevice.fades.toList()
        sb.append("\nlast fades (in-app player): ").append(if (fades.isEmpty()) "none" else fades.joinToString(", "))
        // (CONNECT_PLAN C2: how often the in-app player had to connect again since the app started)
        sb.append("\nin-app player reconnects: ").append(com.oneuibook.siren.next.spotify.SpotifyWebDevice.reconnect.total)
            .append(", pages made again: ").append(com.oneuibook.siren.next.spotify.SpotifyWebDevice.restarts)
            .append(", last no-device recovery: ").append(app.spotify.lastRecovery)
        // (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.4: what became of Spotify's lossless player on this phone, in steps and numbers)
        app.soloist?.let { phone -> sb.append("\nSpotify lossless: ").append(onMain { phone.report() }.orEmpty().prependIndent("  ").trim()) }
        // (2.0.0 items 24 E1 and 20 G3: the last Connect events and media keys, newest last)
        val logs = com.oneuibook.siren.next.playback.EventLogs
        sb.append("\nConnect (last 10): ").append(logs.connect.lines().ifEmpty { listOf("none") }.joinToString(" | "))
        sb.append("\nlink starts (last 30): ").append(logs.link.lines().ifEmpty { listOf("none") }.joinToString(" | "))
        sb.append("\nmedia keys and session (last 10): ").append(logs.mediaKeys.lines().ifEmpty { listOf("none") }.joinToString(" | "))
        sb.append("\noutput switching: ").append(app.routes.line())
        sb.append("\noutput picks (last 10): ").append(logs.output.lines().ifEmpty { listOf("none") }.joinToString(" | "))
        // (docs/WIRED_LOSSLESS_PLAN.md W1: the lines of Settings > 소리 > 신호 경로 확인's copy button)
        val probe = com.oneuibook.siren.next.output.SignalProbe(app)
        onMain { probe.song() }?.let { song -> sb.append("\nsignal path:\n").append(com.oneuibook.siren.next.output.SignalPath.report(probe.read(song)).prependIndent("  ")) }
        it.done(if (s.track == null) "WARN" else "INFO", if (s.track == null) "nothing playing" else kind + ", up next " + s.upNext.size, sb.toString())
    }

    /** What came before the run on the way of the user's Buds between devices ([com.oneuibook.siren.next.playback.BudsSigns]). */
    private fun buds() {
        val lines = EventLogs.buds.lines()
        add("playback", "buds").done("INFO", lines.size.toString() + " events", lines.ifEmpty { listOf("none since the app started") }.joinToString("\n") { "buds: $it" })
    }

    /**
     * 통합 모드 (docs/UNIFIED_MODE_PLAN.md U8): the mode, the sources that can play now and their order, the pairs of same
     * songs kept, the app's queue and how often it changes players, the last songs looked for elsewhere. A shared playlist's
     * name is not said. What 폴백 모드 looked up is in its own line ("fallback mode: last stand-ins").
     */
    private fun unified(app: SirenApp) {
        val (summary, detail) = unifiedLines(app)
        add("playback", "unified mode").done("INFO", summary, detail)
    }

    internal fun unifiedLines(app: SirenApp): Pair<String, String> {
        val mode = app.browse.mode.name.lowercase()
        val order = PlayOrder.of(prefs(app))
        val now = app.sameSong.usable()
        val can = { s: Source -> when (s) {
            Source.SPOTIFY -> now.spotify
            Source.YTM -> now.ytm && !now.elsewhere
            Source.LOCAL -> now.phone && !now.elsewhere
        } }
        val links = app.sameSong.links.size()
        val q = app.mixed
        val songs = if (q.isActive) q.fullQueue() else emptyList()
        val queue = if (songs.isEmpty()) "off" else "song ${q.index + 1} of ${songs.size}" + (if (q.waiting) ", waiting for play" else "")
        // (one player takes the songs in a row that are its own at once: YouTube Music's and files are the phone player's)
        val runs = songs.zipWithNext().count { (a, b) -> (a.source == UnifiedPlaylists.SRC_SPOTIFY) != (b.source == UnifiedPlaylists.SRC_SPOTIFY) } + if (songs.isEmpty()) 0 else 1
        val by = songs.groupingBy { it.source }.eachCount().entries.joinToString(", ") { (s, n) -> "$s $n" }
        val looked = EventLogs.elsewhere.lines()
        return "$mode, queue: $queue, same songs kept: $links" to listOf(
            "play order: " + order.joinToString(" > ") { it.prefix + if (can(it)) "" else " (can't now)" },
            "app queue: $queue" + if (songs.isEmpty()) "" else "; $by; $runs runs",
            "looked for on another source (last 10): " + looked.ifEmpty { listOf("none since the app started") }.joinToString("\n  ", if (looked.isEmpty()) "" else "\n  "),
        ).joinToString("\n")
    }

    /**
     * Siren 링크 (docs/SIREN_LINK_PLAN.md): on or off, the local network permission, looking on the Wi-Fi, how many of
     * the user's other Sirens answer, whether this one is a remote. Never the code or the key; device names are private.
     */
    private fun link(app: SirenApp) {
        for (p in app.link.peers.value) if (p.name.length >= 2) privates.add(p.name)
        val (status, summary, detail) = linkLines(app.link)
        val shown = app.store.value.let { s -> if (s.output.remote) "\nshown from " + s.output.kind + " " + s.output.type + ", its quality: " + (com.oneuibook.siren.next.state.Quality.of(s)?.codec ?: "not known") else "" }
        add("playback", "Siren link (my other Sirens on this Wi-Fi)").done(status, summary, detail + shown)
    }

    /** The link's status, line and details. */
    internal fun linkLines(l: Link): Triple<String, String, String> {
        val peers = l.peers.value
        // (asked once: the group's secret is decrypted for it)
        val on = l.on; val paired = l.paired(); val permitted = l.permitted(); val problem = l.problem; val remote = l.remote.on
        val sb = StringBuilder()
        sb.append("on: ").append(on).append(", paired: ").append(paired).append(", local network permission: ").append(permitted).append('\n')
        sb.append("looking on the Wi-Fi: ").append(l.running.value).append(", found: ").append(peers.size)
            .append(peers.joinToString("") { p -> "\n  " + p.form + " app " + p.app + (if (p.playing) " (playing)" else "") + (p.sounds?.let { " tells its Spotify quality: " + it.quality.codec } ?: "") }).append('\n')
        sb.append("remote of another Siren: ").append(remote)
        if (l.stays) sb.append("\nin reach while nobody uses it: on, its service ").append(if (com.oneuibook.siren.next.link.StayOn.up) "runs" else "does not run")
        if (problem.isNotEmpty()) sb.append("\nnetwork problem: ").append(problem)
        sb.append('\n').append(l.handover.line())
        // (who began last and who followed: two devices each on a song of its own, or moving it between them, show here)
        if (l.trail.isNotEmpty()) sb.append("\none playback, last ").append(l.trail.size).append(':').append(l.trail.joinToString("") { "\n  $it" })
        val (status, summary) = linkVerdict(on, paired, permitted, problem, peers.size, remote)
        return Triple(status, summary, sb.toString())
    }

    /** A link that is on and has a group, but can't look or be found, is a WARN. */
    internal fun linkVerdict(on: Boolean, paired: Boolean, permitted: Boolean, problem: String, found: Int, remote: Boolean): Pair<String, String> {
        if (!on) return "INFO" to "off"
        if (!paired) return "INFO" to "on, not paired with another device"
        if (!permitted) return "WARN" to "local network permission not given"
        return (if (problem.isEmpty()) "INFO" else "WARN") to
            "found $found" + (if (remote) ", remote" else "") + (if (problem.isEmpty()) "" else ", network problem")
    }

    /** Android Auto: who connected, how long the lists took, the pictures, and the in-app player made with no window. */
    private fun car(app: SirenApp) {
        val (short, rest) = onMain { app.car.report() } ?: return
        add("playback", "Android Auto").done("INFO", short, rest)
    }

    /** The watch app and its last install ([com.oneuibook.siren.next.watch.Watch.report]); a build without the watch says nothing. */
    private fun watch(app: SirenApp) {
        val (fine, short, rest) = com.oneuibook.siren.next.watch.Watch.report(app) ?: return
        add("playback", "Siren on the watch").done(if (fine) "INFO" else "WARN", short, rest)
    }

    /**
     * The user's music servers (docs/NETWORK_SOURCES_PLAN.md 8): each signed in to, a folder listed, a song read and
     * jumped in. Never an address, a name or an account; the mobile data rule is kept.
     */
    private fun musicServers(app: SirenApp) {
        val net = runCatching { app.net }.getOrNull() ?: return
        val l = net.sources.list()
        if (l.isEmpty()) return
        for (s in l) if ('.' in s.host || ':' in s.host) privates.add(s.host)
        val k = net.keep.state.value
        val head = "local network permission: " + net.permitted() + ", kept on the phone: " + k.saved + " of " + k.wanted + (k.stuck?.let { " (waits: $it)" } ?: "")
        if (!net.reachable()) { add("playback", "music servers").done("INFO", "away: " + l.size + " servers not tried", head); return }
        val it = add("playback", "music servers")
        val r = net.selfTest()
        val st = net.status.value
        it.done(if (r.all { x -> x.ok }) "PASS" else "WARN", r.joinToString("; ") { x -> x.summary }, head + "\n" + r.withIndex().joinToString("\n") { (i, x) ->
            val n = st[l[i].id]
            "server " + (i + 1) + ": " + x.detail + "\nscan: " + (n?.found ?: 0) + " songs, tags of " + (n?.tagged ?: 0) + ", last failure: " + (n?.error ?: "none")
        })
    }

    /**
     * 2.0.1 b69 item 3 P1 ("버벅이면 3초쯤에서 돌아": back to the same spot, play and pause in turns): the in-app player's
     * page heartbeat, its last states, every command the app sent it and by whom, Spotify's answers and what was done
     * with them, the hidden web pages alive, and whether another Siren app is installed or has a player on this Spotify
     * account (two apps on one account may pull the song back and forth). WARN on a page stall or another Siren player.
     */
    private fun inAppPlayer(app: SirenApp) {
        val it = add("playback", "in-app player")
        val tr = com.oneuibook.siren.next.spotify.InAppTrace
        val sb = StringBuilder(tr.text())
        sb.append("\nhidden web pages now: ").append(com.oneuibook.siren.next.ci.WebPages.names().ifEmpty { "none" })
            .append("\n").append(com.oneuibook.siren.next.playback.HeavyPages.line())
            .append("\n").append(com.oneuibook.siren.next.spotify.WidevineHold.line())
        val installed = OTHER_SIRENS.filter { p -> p != app.packageName && runCatching { app.packageManager.getPackageInfo(p, 0) }.isSuccess }
        sb.append("\nother Siren apps installed: ").append(installed.ifEmpty { listOf("none") }.joinToString(", "))
        var others = "not asked (not signed in)"
        var otherActive = false
        if (app.auth.loggedIn) others = try {
            val list = com.oneuibook.siren.next.spotify.SpotifyMapping.devices(app.api.call("GET", "/me/player/devices"))
                .filter { d -> d.name.startsWith("Siren") && !app.spotify.owns(d.id) }
            otherActive = list.any { d -> d.active }
            // (types and the first letters of ids only: a Connect name carries the owner's name)
            list.joinToString(", ") { d -> com.oneuibook.siren.next.playback.EventLogs.device(d.type, d.id) + if (d.active) " (playing)" else "" }.ifEmpty { "none" }
        } catch (e: Exception) { "not read (" + e.javaClass.simpleName + ")" }
        sb.append("\nother Siren players on this Spotify account: ").append(others)
        val summary = "page worst stand-still " + tr.worstBeatMs + " ms, stalls " + tr.stalls + ", other Siren players: " + others
        it.done(if (tr.stalls > 0 || otherActive) "WARN" else "INFO", summary, sb.toString())
    }

    /** The Siren apps that may sit on one phone: the released one and the test build (P1). */
    internal val OTHER_SIRENS = listOf("io.github.ihaival.siren", "io.github.ihaival.siren.next")

    // ------------------------------------------------------------------ Spotify

    private fun mask(s: String) = if (s.length <= 8) "(short)" else s.substring(0, 4) + "…" + s.substring(s.length - 4)

    private fun spotify(app: SirenApp) {
        val st = add("spotify", "sign-in and request limit")
        val id = app.auth.clientId
        val left = app.api.browseWaitMs()
        val sb = StringBuilder()
        sb.append("client ID: ").append(if (id.isEmpty()) "not set" else mask(id)).append('\n')
        sb.append("signed in: ").append(app.auth.loggedIn).append(", streaming scope: ").append(app.auth.hasScope("streaming")).append('\n')
        sb.append("waiting: ").append(if (left > 0) (left / 60_000).toString() + " min (" + app.api.lastRateReason + ")" else "no").append('\n')
        sb.append("web player fallback: ").append(if (SpotifyOpen.enabled()) "on" else "off").append(", usable ").append(SpotifyOpen.usable())
            .append(", signed in ").append(SpotifyOpen.signedIn()).append(", answers this run ").append(app.browse.spotify.webAnswers)
            .append(" (failed ").append(app.browse.spotify.webFailed).append(')')
        // (2.5.0 round L1: the web sign-in window's last steps, hosts only)
        sb.append("\nweb sign-in (last 30): ").append(com.oneuibook.siren.next.playback.EventLogs.signIn.lines().ifEmpty { listOf("not opened this run") }.joinToString(" | "))
        when {
            // (와이드 폴드 self test 12-20: a phone Spotify was never set up on is not a failure of the app)
            id.isEmpty() && !app.auth.everConfigured -> st.done("SKIP", "Spotify not set up on this phone (no Client ID ever entered)", sb.toString())
            id.isEmpty() -> st.done("FAIL", "no Client ID", sb.toString())
            !app.auth.loggedIn -> st.done("FAIL", "not signed in", sb.toString())
            left > 3_600_000 -> st.done(if (SpotifyOpen.usable()) "WARN" else "FAIL", "request limit used up, " + (left / 3_600_000 + 1) + " h left", sb.toString())
            left > 0 -> st.done("WARN", "Spotify asks to wait " + (left / 1000) + " s", sb.toString())
            else -> st.done("PASS", "signed in, no wait", sb.toString())
        }
        // (A10: how many requests today, of what kind, and every 429; to see whether a "couldn't load" was Spotify's limit)
        val rq = add("spotify", "requests (today and this run)")
        val today = app.api.browseToday()
        rq.done(if (app.api.count429 > 0 || today >= SpotifyApi.BROWSE_BUDGET) "WARN" else "INFO",
            "${app.api.apiToday()} today (${today} browsing), 429 × ${app.api.count429}", app.api.report())
        // (2.0.0 item 9, F6: the liked list's pages by where they came from, and the songs made ahead, their run and state)
        val lk = add("spotify", "liked list and songs made ahead")
        val list = app.browse.liked.list
        lk.done(if (list.devPages.get() > 10 || (com.oneuibook.siren.next.pregen.Pregen.running && app.onScreen)) "WARN" else "INFO",
            "pages web ${list.webPages.get()} / developer API ${list.devPages.get()}, 429 × ${app.api.count429}, pregen " +
                (if (com.oneuibook.siren.next.pregen.Pregen.running) "running" else "idle"),
            list.line() + "\n" + com.oneuibook.siren.next.pregen.Pregen.line() + "\nstopped: " + (com.oneuibook.siren.next.pregen.Pregen.stopped ?: "no"))
        for ((name, path, key) in listOf(Triple("Web API answer (/me)", "/me", "id"), Triple("player state (/me/player)", "/me/player", "device"),
                Triple("queue (/me/player/queue)", "/me/player/queue", "queue"))) {
            val me = add("spotify", name)
            if (!app.auth.loggedIn || (left > 0 && !path.startsWith("/me/player"))) { me.done("SKIP", if (left > 0) "not asked while Spotify asks to wait" else "not signed in"); continue }
            val t0 = SystemClock.elapsedRealtime()
            try {
                val o = app.api.call("GET", path)
                val what = when {
                    key == "queue" -> (o.optJSONArray("queue")?.length() ?: 0).toString() + " songs"
                    o.has(key) -> "answered"
                    else -> "empty (nothing playing on Spotify)"
                }
                me.done("PASS", what, null, SystemClock.elapsedRealtime() - t0)
            } catch (e: ApiError) {
                me.done(if (e.code == 429) "WARN" else "FAIL", "HTTP " + e.code + " " + e.reason + ": " + e.message, null, SystemClock.elapsedRealtime() - t0)
            } catch (e: Exception) {
                me.done("FAIL", e.javaClass.simpleName + ": " + e.message, null, SystemClock.elapsedRealtime() - t0)
            }
        }
        val names = add("spotify", "a song's name in the app's language (Web API)")
        if (!app.auth.loggedIn || left > 0) names.done("SKIP", "not signed in, or Spotify asks to wait")
        else runCatching { com.oneuibook.siren.next.spotify.SongNames.probe(app.api) }.let { names.done("INFO", it.getOrNull() ?: ("not asked: " + it.exceptionOrNull()?.message)) }
        webPlayer(app)
        previewClip(app)
        canvas(app)
        skips()
        searches()
        lyricClock(app)
        homeRecent(app)
    }

    /** Home's recent rows (0.0.15 home-recent R4): the places the app saw play, the songs it heard, the history's age. */
    private fun homeRecent(app: SirenApp) {
        val it = add("spotify", "home recent")
        val m = runCatching { app.browse }.getOrNull() ?: run { it.done("SKIP", "no browse model"); return }
        val line = m.recentLine()
        it.done(if (m.seen().isEmpty()) "INFO" else "PASS", line, line)
    }

    /**
     * ⏭ / ⏮ (0.0.15 b65 G11 "두 번째 ⏭에 다른 곡", skip latency K3): each of the last presses, how long until the song
     * was asked for, its state came and the screen showed it, whether its art was ready, and the song expected against the
     * one that came. Ids only.
     */
    private fun skips() {
        val it = add("player", "skip trace")
        val lines = com.oneuibook.siren.next.playback.SkipTrace.lines()
        if (lines.isEmpty()) { it.done("INFO", "no ⏭ / ⏮ pressed since the app started"); return }
        val other = com.oneuibook.siren.next.playback.SkipTrace.others()
        val text = lines.asReversed().joinToString("\n")
        if (other > 0) it.done("WARN", "$other of ${lines.size} presses brought another song", text)
        else it.done("PASS", "${lines.size} presses, each the song expected", text)
    }

    /** Search speed plan S0: the last searches' times and the keyboard's dropped frames, numbers only ([com.oneuibook.siren.next.browse.SearchTrace]). */
    private fun searches() {
        val lines = com.oneuibook.siren.next.browse.SearchTrace.lines()
        add("browse", "search times").done("INFO", if (lines.isEmpty()) "no search since the app started" else "${lines.size} lines", lines.joinToString("\n").ifEmpty { null })
    }

    /** b67 C5: the lyrics' clock: reports a minute, how far off it was when each came, how often it took one at once. */
    private fun lyricClock(app: SirenApp) {
        add("player", "lyric clock").done("INFO", app.lyricClock.report())
    }

    /** 0.20.0's web-player checks (PORT_PLAN P6): one album through it, and signed in, the library's first rows. */
    /**
     * Canvas (0.0.14 b63 "캔버스는 전혀 안뜸", the plan's `canvas:` line): the setting, the last question's result (status,
     * answer shape, the clip's host), why the last clip was not taken, and the record's counts; then a song that had a
     * Canvas asked now ([canvasVerdict]).
     */
    private fun canvas(app: SirenApp) {
        val it = add("spotify", "canvas")
        val store = runCatching { app.canvas }.getOrNull()
        val sb = StringBuilder()
        val mode = prefs(app).getString(com.oneuibook.siren.next.art.CanvasStore.PREF, null) ?: com.oneuibook.siren.next.art.CanvasStore.DEFAULT.key
        sb.append("setting: ").append(mode).append(", page usable: ").append(SpotifyOpen.canvasUsable()).append(", web signed in: ")
            .append(runCatching { SpotifyOpen.signedIn() }.getOrDefault(false)).append('\n')
        store?.counts()?.let { (has, none) -> sb.append("record: ").append(has).append(" with a clip, ").append(none).append(" none\n") }
        sb.append("last question: ").append(SpotifyOpen.canvasNote ?: "none yet").append('\n')
        sb.append("last skipped: ").append(store?.lastSkip ?: "none").append('\n')
        // (b65 G4: the clips' players this run: opened, failed, opened again, back on a new surface)
        sb.append("clip player: ").append(com.oneuibook.siren.next.playback.ClipStats.line()).append('\n')
        // (2.0.0 b68 item 1 B5: the playing song's clip file and its picture (file px), then every clip judged for baked
        // black bands, by song: a wrong cut is found by its name)
        runCatching { canvasBands(app, store, sb) }
        // (b68 item 5 J6: each song change of the clip: what came in, what the first frame drew, the first picture's time)
        com.oneuibook.siren.next.ui.ClipTrace.paths().takeIf { it.isNotEmpty() }?.let { ls ->
            sb.append("stage changes:\n"); ls.forEach { sb.append("  ").append(it).append('\n') }
        }
        com.oneuibook.siren.next.ui.ClipTrace.flipLine()?.let { sb.append(it).append('\n') }
        com.oneuibook.siren.next.ui.ClipTrace.lastDissolve?.let { sb.append("last ").append(it).append('\n') }
        com.oneuibook.siren.next.ui.ClipTrace.lines().takeIf { it.isNotEmpty() }?.let { ls ->
            sb.append("clip changes:\n"); ls.forEach { sb.append("  ").append(it).append('\n') }
        }
        if (!SpotifyOpen.canvasUsable()) { it.done("SKIP", "web player page off", sb.toString()); return }
        val t0 = SystemClock.elapsedRealtime()
        val had = store?.withClip(CANVAS_ASKS).orEmpty()
        val (status, summary) = canvasVerdict(had) { id -> runCatching { SpotifyOpen.canvas("spotify:track:$id") }.getOrNull() }
        sb.append("probe: ").append(if (had.isEmpty()) "no song here had a clip yet, " else "").append(SpotifyOpen.canvasNote ?: "?")
        it.done(status, summary, sb.toString(), SystemClock.elapsedRealtime() - t0)
    }

    /**
     * Whether Spotify still gives clips: asked for the songs [had] here with one, the newest first, until one has it (an artist
     * may take a clip back: the one song this asked up to 3.22.0 lost its own, and every report warned). Where there is none
     * yet, one widely played song only shows that the question is answered.
     */
    internal fun canvasVerdict(had: List<String>, ask: (String) -> com.oneuibook.siren.next.spotify.SpotifyOpenMap.CanvasAnswer?): Pair<String, String> {
        for (id in had.ifEmpty { listOf(CANVAS_ANY) }) {
            val url = (ask(id) ?: return "FAIL" to "no answer").url ?: continue
            val host = android.net.Uri.parse(url).host ?: "?"
            return if (com.oneuibook.siren.next.art.CanvasStore.allowed(url)) "PASS" to "clip from $host" else "FAIL" to "clip host not taken: $host"
        }
        return if (had.isEmpty()) "INFO" to "answered; no song here had a clip yet" else "WARN" to "answered, no clip for ${had.size} that had one"
    }

    private const val CANVAS_ASKS = 3
    /** Billie Eilish, BIRDS OF A FEATHER. */
    private const val CANVAS_ANY = "6dOtVTDdiauQNBQEDOtlAB"

    private fun canvasBands(app: SirenApp, store: com.oneuibook.siren.next.art.CanvasStore?, sb: StringBuilder) {
        store ?: return
        val st = app.store.value
        st.track?.id?.let { id -> store.ready.value[id] }?.let { c ->
            val t = c.cut?.top ?: 0; val b = c.cut?.bottom ?: 0
            sb.append("canvas now: clip ").append(c.w).append('x').append(c.h).append(" pic 0,").append(t).append(',').append(c.w).append(',').append(c.h - b)
                .append(if (c.cut != null) " (bands cut on main screens)" else "").append('\n')
        }
        val judged = store.bands()
        val names = (listOfNotNull(st.track) + st.upNext).associate { it.id.local to (it.title + " / " + it.artist) }
        sb.append("canvas bands: ").append(judged.count { it.value.first }).append(" banded / ").append(judged.size).append(" judged\n")
        for ((k, v) in judged.entries.sortedByDescending { it.value.first }.take(BAND_LINES)) {
            sb.append("  ").append(names[k] ?: k).append(": ").append(v.second).append('\n')
        }
        // (2.5.0 D3: clips whose frames could not be read are no verdict; listed with how they were read)
        val unread = store.unread()
        if (unread.isNotEmpty()) {
            sb.append("canvas bands UNREAD: ").append(unread.size).append(" clips (judged again next run)\n")
            for ((k, v) in unread.entries.take(BAND_LINES)) sb.append("  ").append(names[k] ?: k).append(": try ").append(v.first).append(", ").append(v.second).append('\n')
        }
        val L = com.oneuibook.siren.next.settings.Looks
        sb.append("canvas place: cover ").append(L.canvasPosCover).append(" %, main ").append(L.canvasPosMain).append(" %\n")
    }

    /** The judged clips listed in the self test's `canvas:` line (banded ones first). */
    private const val BAND_LINES = 40

    /**
     * The preview feed's 30 seconds (docs/PREVIEW_FEED_PLAN.md PF3), on this phone: whether the hidden page reads the public
     * embed page of a song that has them, and whether they open in the engine. Nothing is heard and nothing kept.
     */
    private fun previewClip(app: SirenApp) {
        val it = add("spotify", "preview clip (a song's public 30 seconds)")
        if (!SpotifyOpen.enabled()) { it.done("SKIP", "switched off in settings"); return }
        val t0 = SystemClock.elapsedRealtime()
        val url = try { SpotifyOpen.preview("0VjIjW4GlUZAMYd2vXMi3b")?.url } catch (e: Exception) { null }
        val asked = SystemClock.elapsedRealtime() - t0
        if (url == null) { it.done("FAIL", "no address: " + SpotifyOpen.previewNote, null, asked); return }
        val long = com.oneuibook.siren.next.preview.PhonePreviews.opens(app, url)
        val all = SystemClock.elapsedRealtime() - t0
        if (long != null) it.done("PASS", "address in $asked ms, open in ${all - asked} ms, ${long / 1000} s long", null, all)
        else it.done("FAIL", "address in $asked ms, but it does not open", null, all)
    }

    private fun webPlayer(app: SirenApp?) {
        val web = add("spotify", "web player fallback (an album)")
        if (!SpotifyOpen.enabled()) web.done("SKIP", "switched off in settings")
        else {
            val t0 = SystemClock.elapsedRealtime()
            SpotifyOpen.lastFailure = null
            val o = try { SpotifyOpen.get("/albums/4aawyAB9vmqN3uQ7FjRGTy") } catch (e: Exception) { null }
            val ms = SystemClock.elapsedRealtime() - t0
            if (o != null && o.optString("name").isNotEmpty()) web.done("PASS", "\"" + o.optString("name") + "\", " + (o.optJSONObject("tracks")?.optJSONArray("items")?.length() ?: 0) + " songs", null, ms)
            else web.done("FAIL", "no answer from the web player (usable=" + SpotifyOpen.usable() + ")", SpotifyOpen.lastFailure, ms)
        }
        // (signed in to the web player, the library comes from there too while the API waits; the answer's keys go in the
        // report when it cannot be read, so its reader can be fixed from a tester's report)
        val lib = add("spotify", "web player library (signed in)")
        if (!SpotifyOpen.enabled()) { lib.done("SKIP", "switched off in settings"); return }
        if (!SpotifyOpen.signedIn()) { lib.done("SKIP", "web player not signed in"); return }
        val parts = ArrayList<String>()
        var bad = 0
        val detail = StringBuilder()
        val t0 = SystemClock.elapsedRealtime()
        for ((name, path) in listOf("liked" to "/me/tracks?limit=5", "playlists" to "/me/playlists?limit=5",
                "albums" to "/me/albums?limit=5", "artists" to "/me/following?type=artist&limit=5")) {
            SpotifyOpen.lastFailure = null
            val o = try { SpotifyOpen.get(path) } catch (e: Exception) { null }
            val src = o?.optJSONObject("artists") ?: o
            val items = src?.optJSONArray("items")
            // (0.0.14 b63: lists the web player answered empty; the items read against the total, and the answer's shape
            // when it has none, so the reader can be fixed from this report)
            if (items != null && (items.length() > 0 || src.optInt("total") == 0)) parts.add(name + " " + items.length() + "/" + src.optInt("total"))
            else if (items != null) { bad++; parts.add("$name empty (total " + src.optInt("total") + ")"); detail.append(name).append(" empty: ")
                .append(com.oneuibook.siren.next.spotify.SpotifyOpenMap.skeleton(o, 5).take(600)).append('\n') }
            else { bad++; parts.add("$name failed"); detail.append(name).append(": ").append(SpotifyOpen.lastFailure).append('\n') }
        }
        val pl = try { SpotifyOpen.get("/playlists/37i9dQZF1DXcBWIGoYBM5M") } catch (e: Exception) { null }
        if (pl?.optJSONObject("items")?.optJSONArray("items") != null) parts.add("public playlist " + pl.optJSONObject("items")!!.optJSONArray("items")!!.length())
        else { bad++; parts.add("public playlist failed"); detail.append("playlist: ").append(SpotifyOpen.lastFailure).append('\n') }
        // (API_MIN_PLAN B3: which queries the page taught the app, so a report shows what is still missing)
        detail.append("queries: ").append(SpotifyOpen.knownQueries())
        app?.browse?.spotify?.let { s -> detail.append("\nempty web answers not used: ").append(s.webEmpty).append(s.lastWebEmpty?.let { " (last $it)" } ?: "") }
        lib.done(if (bad == 0) "PASS" else "FAIL", parts.joinToString(", "), detail.toString(), SystemClock.elapsedRealtime() - t0)
        webLists("web player home: lists made for me (signed in)", com.oneuibook.siren.next.browse.SpotifyHome.PATH, none = "FAIL")
        // (HOME_MIXES_PLAN HM2: its query was never seen; this tells whether it answers, and how)
        webLists("web player made-for-you: lists made for me (signed in)", com.oneuibook.siren.next.browse.SpotifyHome.MADE, none = "WARN")
    }

    /**
     * UNIFIED_GAPS_PLAN §4, HOME_MIXES_PLAN: whether one of the web player's pages gives the lists made for the user.
     * Kinds, counts and how a list's id begins only: no list's name, and no song. [none]: what no answer is.
     */
    private fun webLists(name: String, path: String, none: String) {
        val c = add("spotify", name)
        SpotifyOpen.lastFailure = null
        val t0 = SystemClock.elapsedRealtime()
        val o = try { SpotifyOpen.get(path) } catch (e: Exception) { null }
        fun n(name: String) = o?.optJSONObject(name)?.optJSONArray("items")?.length() ?: 0
        val asked = "the page's own queries: " + SpotifyOpen.seenQueries()
        if (o == null) c.done(none, "no answer", SpotifyOpen.lastFailure + "\n" + asked, SystemClock.elapsedRealtime() - t0)
        else c.done(if (n("made") + n("again") > 0) "PASS" else "WARN", "made for me " + n("made") + ", played again " + n("again") + ", put forward " + n("lists"), "sections: " + o.optString("shape") + "\n" + asked, SystemClock.elapsedRealtime() - t0)
    }

    // ------------------------------------------------------------------ lyrics

    // ------------------------------------------------------------------ Apple Music's public pages (no sign-in)

    /**
     * ARTIST_PAGE_PLAN R1: Apple Music's public artist page read live for one artist (Vaundy, the user's example), and
     * the last look-up on this phone: the step it stopped at, the HTTP code and the host, when it did not work.
     */
    private fun artistArt(app: SirenApp) {
        val it = add("apple", "artist art: Apple Music artist page (no sign-in)")
        val keep = com.oneuibook.siren.next.keep.ArtistKeep.of(app)
        val detail = "last on this phone: " + com.oneuibook.siren.next.keep.ArtistFetch.last +
            "\nmy artists kept: " + com.oneuibook.siren.next.keep.ArtistAhead.ready + " / " + com.oneuibook.siren.next.keep.ArtistAhead.total +
            ", " + keep.bytes() / 1024 + " KB (others " + keep.seenBytes() / 1024 + " KB)" +
            "\nartist releases: " + com.oneuibook.siren.next.browse.ArtistLoad.last +
            // (2.0.0 b68 item 17 R6) where the last artist page's look-up spent its time
            "\nlast artist times: " + com.oneuibook.siren.next.keep.ArtistFetch.lastTimes +
            // (2.8.7, user 12-13 "아티스트 영상 아직도 안됨": the last wide head's moving photo, each step it got to)
            "\nmoving photo, last page: " + com.oneuibook.siren.next.browse.ArtistMotion.lastPage +
            "\nmoving photo, last one: " + com.oneuibook.siren.next.browse.ArtistMotion.last
        if (!com.oneuibook.siren.next.settings.Looks.appleArtist) { it.done("SKIP", "switched off in settings", detail); return }
        val t0 = SystemClock.elapsedRealtime()
        val times = com.oneuibook.siren.next.browse.ArtistArt.Times()
        val o = com.oneuibook.siren.next.browse.ArtistArt.find("Vaundy", "jp", listOf("怪獣の花唄", "踊り子", "東京フラッシュ"), times = times)
        val f = o.found
        val pic = f?.hero?.let { h -> times.time("photo") { com.oneuibook.siren.next.browse.ArtistArt.picture(h.url) }?.size }
        val line = "artist art: " + o.line() + (if (f != null) ", photo " + (pic?.let { b -> (b / 1024).toString() + " KB" } ?: "not downloaded") else "") +
            " (" + times.line() + ")"
        // (2.8.7: an artist known to have a moving photo, as the album row has its known album: the look-up from this
        // phone and what the player would be given)
        val known = runCatching { com.oneuibook.siren.next.browse.ArtistArt.find("Imagine Dragons", "us", listOf("Believer", "Demons", "Thunder", "Radioactive")) }.getOrNull()
        val knownLine = "\nknown artist (Imagine Dragons, us): " + (known?.line() ?: "no answer") +
            (known?.found?.motion?.takeIf { m -> m.isNotEmpty() }?.let { m -> "; the player gets " + com.oneuibook.siren.next.browse.ArtistMotion.source(m).second } ?: "")
        it.done(when { f != null && pic != null && f.logo != null -> "PASS"; f != null -> "WARN"; else -> "FAIL" }, line, detail + knownLine, SystemClock.elapsedRealtime() - t0)
    }

    /**
     * 2.0.0 b68, Apple's moving album cover, step M0 (bitchord-apple-motion-cover.md): whether Apple's public album page
     * (no sign-in, no token) carries a moving cover's address, and its playlist's shape, for the song playing and for
     * one album known to have one. Nothing is shown or kept; the plan's next steps wait for this line.
     */
    private fun appleMotion(app: SirenApp, now: Track?) {
        val it = add("apple", "apple motion: moving album cover on the public album page (no sign-in)")
        if (!com.oneuibook.siren.next.settings.Looks.appleArtist) { it.done("SKIP", "Apple artist pictures switched off in settings"); return }
        val t0 = SystemClock.elapsedRealtime()
        val am = com.oneuibook.siren.next.art.AppleMotion
        // (2.8.2: the app's own country and its own turn of stores, so this row finds a cover only where the app does)
        val country = app.appleCountry()
        var mineStore = am.cc(country)
        val mine = now?.let { t ->
            var last: com.oneuibook.siren.next.art.AppleMotion.Outcome? = null
            for (c in am.stores(country)) { last = am.look(t.artist, t.album, c); mineStore = c; if (last.found || last.stage == "none") break }
            last
        }
        val known = am.look("Taylor Swift", "Midnights", "us")
        val sb = StringBuilder()
        sb.append("song playing: ").append(now?.let { t -> "${t.artist} — ${t.album} (${t.id.source})" } ?: "none")
            .append("; stores in turn ").append(am.stores(country).joinToString(", ")).append(if (mine != null) "; answer from $mineStore" else "").append('\n')
        sb.append("  ").append(mine?.line() ?: "apple motion: no song").append('\n')
        mine?.motions?.forEach { m -> sb.append("  ").append(m.key).append(": ").append(m.url.substringBefore('?').take(120)).append('\n') }
        mine?.shape?.variants?.take(8)?.forEach { v -> sb.append("  variant ").append(v).append('\n') }
        sb.append("known album (Taylor Swift — Midnights, us):\n  ").append(known.line()).append('\n')
        known.shape?.variants?.take(8)?.forEach { v -> sb.append("  variant ").append(v).append('\n') }
        // (b97: Apple's catalog with the web player's anonymous token, which the app now asks first; the token never shown)
        val web = com.oneuibook.siren.next.art.AppleWeb
        fun webLine(id: String, cc: String): String {
            if (id.isEmpty()) return "web: no album id"
            val (al, why, _) = web.album(id, cc)
            return if (al == null) "web: $why" else "web: " + (if (al.motions.isEmpty()) "no video" else al.motions.joinToString(", ") { m -> m.key }) +
                (if (al.notes != null) ", notes (${al.notes.full.length} chars)" else ", no notes")
        }
        val webKnown = webLine(known.album, "us")
        val webMine = mine?.album?.let { id -> webLine(id, mineStore) }
        sb.append("web player token: ").append(web.state()).append('\n')
        sb.append("  song playing: ").append(webMine ?: "-").append('\n')
        sb.append("  known album: ").append(webKnown).append('\n')
        // (2.5.2 M1–M6: what the moving covers' store kept, and whether the song playing has one now)
        val (with, none) = runCatching { app.motion.counts() }.getOrDefault(0 to 0)
        val shownNow = now?.let { t -> app.motion.ready.value[t.id] != null }
        val canvasNow = now?.let { t -> app.canvas.saidFor(t.id) }
        sb.append("store: $with albums with a moving cover, $none without; setting ").append(if (com.oneuibook.siren.next.settings.Looks.appleMotion) "on" else "off")
            .append("; over Canvas (setting) ").append(if (com.oneuibook.siren.next.settings.Looks.motionFirst) "on" else "off")
            .append("; song playing: ").append(when (shownNow) { null -> "none"; true -> "moving cover kept"; false -> "no moving cover" })
            .append(if (canvasNow != null) ", Canvas said " + (if (canvasNow) "clip" else "none") else "")
            .append("; last skip: ").append(app.motion.lastSkip ?: "-").append('\n')
        val line = (mine ?: known).line() + "; " + (webMine ?: webKnown) + "; kept $with"
        val webFound = (webMine ?: webKnown).let { l -> l.startsWith("web: motion") }
        it.done(if (known.found || mine?.found == true || webFound) "INFO" else "WARN", line, sb.toString(), SystemClock.elapsedRealtime() - t0)
    }

    /**
     * 3.2.0 C6 (docs/CUSTOM_MOTION_PLAN.md 8): the user's own moving covers: how many videos, songs and albums, their
     * bytes, whether the song playing has one (its own or its album's, its shape) and why the last picked file was not
     * taken. Never a file name or a song's name.
     */
    private fun myMotion(app: SirenApp, now: Track?) {
        val it = add("player", "my motion: the user's own covers on this device (videos and, 3.3.0, photos)")
        val t0 = SystemClock.elapsedRealtime()
        val store = app.myMotion
        val (clips, songs, albums) = runCatching { store.counts() }.getOrDefault(Triple(0, 0, 0))
        val (photos, kept) = runCatching { store.photoCounts() }.getOrDefault(0 to 0)
        val bytes = runCatching { store.bytes() }.getOrDefault(0L)
        val photoBytes = runCatching { store.photoBytes() }.getOrDefault(0L)
        val link = app.share.covers.waiting.value
        val playing = now?.let { t ->
            val (own, kind, shape) = store.what(t) ?: return@let "none"
            (if (own) "song's own" else "album's") + ", " + kind.name.lowercase() + " " + shape +
                (if (store.coverKey(t) != null) ", cover of it" else "") + (if (t.id in store.hides.value) ", no Canvas over it" else "")
        } ?: "-"
        val line = "$clips videos (${"%.1f".format(bytes / (1024.0 * 1024.0))} MB), $photos photo crops of $kept photos (${"%.1f".format(photoBytes / (1024.0 * 1024.0))} MB), " +
            "$songs songs, $albums albums; from other devices: ${link.coming} coming, ${link.full} without room, ${link.refused} not playable here; " +
            "song playing: $playing; last refused: ${store.lastRefusal ?: "-"}"
        it.done("INFO", line, null, SystemClock.elapsedRealtime() - t0)
    }

    /** 곡 공유 영상 (docs/SHARE_CLIP_PLAN.md 5.3): the playing song's own clip made into a film; its size, length and how long it takes. */
    private fun shareSongFilm(app: SirenApp, now: Track?) {
        val it = add("player", "song share film: the playing song with its clip")
        val t0 = SystemClock.elapsedRealtime()
        val f = File(com.oneuibook.siren.next.ShareProvider.dir(app), "selftest.part")
        try {
            val clip = now?.let { t -> com.oneuibook.siren.next.share.ShareClip.of(app, t) }
            if (now == null || clip == null) { it.done("SKIP", if (now == null) "no song" else "no clip for this song", null, SystemClock.elapsedRealtime() - t0); return }
            val art = runCatching { app.art.once(now, now.artUrl) }.getOrNull()
            val card = com.oneuibook.siren.next.share.ShareCard
            val words = com.oneuibook.siren.next.share.ShareCard.Words("Siren", "Siren")
            val size = com.oneuibook.siren.next.share.ShareCard.Size.STORY
            val look = com.oneuibook.siren.next.share.ShareCard.Look.GLASS
            val a = SystemClock.elapsedRealtime()
            val over = card.over(if (clip.onCover) card.plan(look, size, words) else card.tall(look, size, words, clip.w, clip.picH), art)
            val b = SystemClock.elapsedRealtime()
            val made = com.oneuibook.siren.next.share.ShareVideo.write(f, clip, over) { }
            val ms = com.oneuibook.siren.next.art.ClipProbe.read(f)?.ms
            it.done("PASS", "${clip.w}x${clip.h}${if (clip.onCover) " on the cover" else ""} -> ${made.w}x${made.h}, $ms ms long, picture ${b - a} ms, film ${SystemClock.elapsedRealtime() - b} ms, ${f.length() / 1024} KB, ${made.codec}",
                null, SystemClock.elapsedRealtime() - t0)
        } catch (e: Exception) {
            it.done("WARN", "no film: " + e.javaClass.simpleName + ": " + e.message, android.util.Log.getStackTraceString(e), SystemClock.elapsedRealtime() - t0)
        } finally { f.delete() }
    }

    /** 움직이는 공유 그림 (docs/SHARE_MOTION_PLAN.md §4.4): the phone's encoder makes a film of three made-up lines; which one, how long it takes, how large it is. The last one sounds, as a file's film does (docs/SHARE_SOUND_PLAN.md): a quiet tone. */
    private fun shareFilm(app: SirenApp, now: Track?) {
        val it = add("player", "moving share picture: a film of three lyric lines")
        val t0 = SystemClock.elapsedRealtime()
        val f = File(com.oneuibook.siren.next.ShareProvider.dir(app), "selftest.part")
        try {
            val art = runCatching { app.art.once(now, now?.artUrl) }.getOrNull()
            val words = com.oneuibook.siren.next.share.ShareCard.Words("Siren", "Siren", List(3) { n -> com.oneuibook.siren.next.browse.ShareLine("self test line ${n + 1}", "자가 진단 ${n + 1}") })
            val looks = com.oneuibook.siren.next.share.ShareCard.Look.entries.filter { art != null || it != com.oneuibook.siren.next.share.ShareCard.Look.COVER }
            val out = looks.map { look ->
                val a = SystemClock.elapsedRealtime()
                val plan = com.oneuibook.siren.next.share.ShareCard.plan(look, com.oneuibook.siren.next.share.ShareCard.Size.CARD, words)
                val m = com.oneuibook.siren.next.share.ShareMotion(plan, art, com.oneuibook.siren.next.share.ShareCard.draw(plan, art), words)
                val b = SystemClock.elapsedRealtime()
                val tone = if (look != looks.last()) null else java.nio.ByteBuffer.allocate((m.length * 48_000).toInt() * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).let { t ->
                    for (i in 0 until t.capacity() / 4) { val v = (kotlin.math.sin(i * 0.0576) * 2_000).toInt().toShort(); t.putShort(v).putShort(v) }
                    com.oneuibook.siren.next.share.FilmSound(com.oneuibook.siren.next.share.Stretch(0, (m.length * 1000).toLong()), 48_000, t.array())
                }
                val made = com.oneuibook.siren.next.share.ShareVideo.write(f, m, tone) { }
                (if (tone != null) "with sound, " else "") + "${look.name.lowercase()}: ${m.frames} frames, parts ${b - a} ms, film ${SystemClock.elapsedRealtime() - b} ms, ${f.length() / 1024} KB, ${made.w}x${made.h}, ${made.codec}"
            }
            it.done("PASS", out.last(), out.joinToString("\n"), SystemClock.elapsedRealtime() - t0)
        } catch (e: Exception) {
            it.done("WARN", "no film: " + e.javaClass.simpleName + ": " + e.message, android.util.Log.getStackTraceString(e), SystemClock.elapsedRealtime() - t0)
        } finally { f.delete() }
    }

    /**
     * b83 item 8, the album pages' editor's notes: what Apple's public album page calls them is not known from the
     * cloud, so this line says which key the notes were read from, and the page data's keys that speak of notes or a
     * description, with lengths only (never the text), for the song playing's album and one album known to have notes.
     */
    private fun appleNotes(app: SirenApp, now: Track?) {
        val it = add("apple", "apple notes: album editor's notes on the public album page (no sign-in)")
        val t0 = SystemClock.elapsedRealtime()
        val am = com.oneuibook.siren.next.art.AppleMotion
        val lang = java.util.Locale.getDefault().language
        val country = runCatching { app.browse.spotify.let { s -> s.fromSaved { s.get("/me") } }.optString("country") }.getOrNull().orEmpty()
        val mineId = now?.let { t -> am.album(t.artist, t.album, country).first }
        val mine = mineId?.takeIf { id -> id.isNotEmpty() }?.let { id -> am.notesProbe(id, country, lang) }
        val knownId = am.album("Taylor Swift", "Midnights", "us").first
        val known = if (knownId.isEmpty()) "known album not found" else am.notesProbe(knownId, "us", lang)
        val (with, none) = runCatching { app.notes.counts() }.getOrDefault(0 to 0)
        val sb = StringBuilder()
        sb.append("song playing's album: ").append(mine ?: if (now == null) "no song" else "no Apple album with the same artist and name").append('\n')
        sb.append("known album (Taylor Swift — Midnights, us): ").append(known).append('\n')
        sb.append("store: $with albums with notes, $none without; language ").append(am.pageLang(lang))
            .append("; last skip: ").append(app.notes.lastSkip ?: "-").append('\n')
        val found = listOfNotNull(mine, known).any { l -> l.contains("notes from") }
        it.done(if (found) "INFO" else "WARN", "apple notes: " + (mine ?: known) + "; kept $with", sb.toString(), SystemClock.elapsedRealtime() - t0)
    }

    private fun lyricsNow(app: SirenApp, now: Track?) {
        val it = add("lyrics", "now playing: what was found")
        if (now == null) { it.done("SKIP", "no song playing"); return }
        val sb = StringBuilder(label(now)).append('\n')
        when (val f = app.lyrics.lyrics.value[now.id]) {
            is LyricsFor.Found -> {
                val r = f.lyrics
                val tr = r.lines.count { l -> !l.trans.isNullOrEmpty() }
                val (sync, fill) = runCatching { app.lyricsLink.picked(now) }.getOrDefault(null to null)
                sb.append("source: ").append(r.source).append(", ").append(r.lines.size).append(" lines, synced ").append(r.synced).append(", word timing ").append(r.wordSynced)
                    .append(", translated lines ").append(tr).append(", pronunciation ").append(r.hasPron).append(", of it by machine ").append(r.pronMadeLines).append(" lines\n")
                sb.append("credit lines: ").append(r.lines.count { l -> l.credit }).append(", first sung line at ").append(r.firstStartMs).append(" ms, made for a ")
                    .append(r.srcDurationMs / 1000).append(" s recording (song ").append(now.durationMs / 1000).append(" s)\n")
                sb.append("linked by hand: ").append(listOfNotNull(sync, fill).joinToString(" / ").ifEmpty { "no" })
                // (b105, NEO JAPAN ended at ディストピア: where the shown lyrics end, and what the last page-on-synced
                // passes in this run had and left out; none when the lyrics came from the saved copy)
                sb.append("\nlast lines: ").append(r.lines.takeLast(3).joinToString(" | ") { l -> com.oneuibook.siren.next.lyrics.Pairs.Log.line(l) })
                // (b106: the last link by hand in this run, step by step)
                com.oneuibook.siren.next.lyrics.LyricsLink.HandTrace.last.takeIf { h -> h.isNotEmpty() }?.let { h -> sb.append("\nlast link by hand (this run):\n").append(h) }
                sb.append("\npage on synced lines (this run):\n").append(com.oneuibook.siren.next.lyrics.Pairs.Log.text().ifEmpty {
                    "none (the lyrics came from the saved copy: lyrics source sheet > 다시 찾기, then run again)" })
                // (the lyric video reading: what its last look at this song did in this run)
                com.oneuibook.siren.next.lyrics.VideoOcr.diag(now.id.value)?.let { d -> sb.append("\nlyric video reading: ").append(d) }
                // (0.0.17 T6, T9: Apple Music's TTML for this song: ISRC, host, answer, lines, word sync, time, its languages)
                com.oneuibook.siren.next.lyrics.AppleTtml.diag(now.id.value)?.let { d -> sb.append("\napple ttml: ").append(d) }
                // (2.0.0 b68 Q6: the last lookups' times, first lyrics shown and all done)
                com.oneuibook.siren.next.lyrics.LyricsStore.Times.text().takeIf { t -> t.isNotEmpty() }?.let { t -> sb.append("\nlyrics lookup times:\n").append(t) }
                // (12-24 "싱크가사 최우선이 애플이어야 하는데": the order asked in, and the kept songs Apple was asked for again)
                sb.append("\nsynced sources asked: ").append(app.browse.lyrics.asked(sync = true).joinToString(", ").ifEmpty { "none" }).append("; ").append(app.lyrics.firstAsked())
                // (3.0.1 N9: what each source answered for this song in this run, with why it had nothing)
                com.oneuibook.siren.next.lyrics.LyricsTrail.of(now.id.value)?.takeIf { l -> l.isNotEmpty() }?.let { l ->
                    sb.append("\nsources for this song (this run):\n").append(l.joinToString("\n") { st -> com.oneuibook.siren.next.lyrics.LyricsTrail.line(st) })
                }
                // (b84: which synced sources' lyrics were shown over the last songs, to tell which could go)
                com.oneuibook.siren.next.lyrics.LyricsTrail.tally(com.oneuibook.siren.next.settings.LyricsPrefs.SYNC)
                    .takeIf { t -> t.isNotEmpty() }?.let { t -> sb.append("\nsynced sources over the last songs:\n").append(t) }
                val needs = LyricsText.needsKorean(r) && tr == 0
                it.done(if (needs) "WARN" else "PASS", r.source + ": " + r.lines.size + " lines" + (if (r.synced) " synced" else "") + ", " + tr + " translated" +
                    (if (needs) " (foreign lyrics without Korean lines)" else ""), sb.toString())
            }
            LyricsFor.None -> it.done("WARN", "no lyrics for this song", sb.toString())
            else -> it.done("WARN", "still looking", sb.toString())
        }
    }

    /** Every provider of synced lyrics asked for the playing song (the link sheet's search): how many candidates each gave. */
    private fun providers(app: SirenApp, now: Track?) {
        val it = add("lyrics", "providers: the playing song")
        if (now == null) { it.done("SKIP", "no song playing"); return }
        val t0 = SystemClock.elapsedRealtime()
        val got = try { app.lyricsLink.search(now, "") } catch (e: Throwable) { it.done("FAIL", e.javaClass.simpleName + ": " + e.message); return }
        val ms = SystemClock.elapsedRealtime() - t0
        val by = got.groupingBy { c -> app.lyricsLink.providerName(c.provider) }.eachCount()
        val lines = by.entries.joinToString("\n") { (k, v) -> "$k: $v" } + "\nbest: " + (got.firstOrNull()?.let { c ->
            app.lyricsLink.providerName(c.provider) + " · " + c.artist + " - " + c.title + " (" + c.durationMs / 1000 + " s, synced " + c.synced + ")" } ?: "none")
        it.done(if (got.isEmpty()) "WARN" else "PASS", if (got.isEmpty()) "no provider has it" else by.size.toString() + " providers, " + got.size + " candidates",
            label(now) + "\n" + lines, ms)
    }

    /** (0.0.17 T6) Both Apple Music TTML hosts asked for the song checked by hand (unofficial hosts: WARN, never FAIL). */
    private fun appleTtml() {
        val it = add("lyrics", "apple ttml hosts")
        val t0 = SystemClock.elapsedRealtime()
        val r = try { com.oneuibook.siren.next.lyrics.AppleTtml.probe(com.oneuibook.siren.next.lyrics.LyricsHttp.URL) } catch (e: Throwable) { "stopped: " + e.javaClass.simpleName }
        val ok = r.lines().count { l -> " 200, " in l }
        it.done(if (ok == 2) "PASS" else "WARN", "$ok of 2 hosts answered", r, SystemClock.elapsedRealtime() - t0)
    }

    // ------------------------------------------------------------------ YouTube Music stream (12-12, plan Y0)

    /**
     * YouTube Music direct stream (user 12-12 "직접받기"), plan Y0: for the playing YouTube Music song, else two fixed
     * videos, each client's player answer (formats, no address) and the first 64 KB fetched as a play would. Nothing
     * is played or kept.
     */
    /** The song searched for the "search answer" row: the one the user's 12-13 recording could not find. */
    private val SEARCH_PROBE = "BLOODY STREAM Coda"

    private fun ytmStream(app: SirenApp, now: Track?) {
        val playing = now?.id?.takeIf { it.source == com.oneuibook.siren.next.state.Source.YTM }?.value?.substringAfter(':')
        val videos = listOfNotNull(playing) + com.oneuibook.siren.next.ytm.YtmStream.PROBE_VIDEOS.filter { it != playing }
        for (v in videos.take(2)) {
            val it = add("youtube music", "stream: video $v" + if (v == playing) " (playing)" else "")
            val t0 = SystemClock.elapsedRealtime()
            val p = try { com.oneuibook.siren.next.ytm.YtmStream.probe(v) } catch (e: Throwable) {
                com.oneuibook.siren.next.ytm.YtmStream.Probe("FAIL", "stopped: " + e.javaClass.simpleName, "")
            }
            it.done(p.status, p.summary, p.detail.ifEmpty { null }, SystemClock.elapsedRealtime() - t0)
        }
        // (b97 "유튜브를 가져온건지 유튜브 뮤직이 맞는지": what YouTube Music says the playing song is)
        if (playing != null) {
            val type = com.oneuibook.siren.next.ytm.YtmStream.typeOf(playing)
            add("youtube music", "what the playing song is").done(when (type) {
                "MUSIC_VIDEO_TYPE_ATV" -> "PASS"
                "" -> "SKIP"
                else -> "WARN"
            }, com.oneuibook.siren.next.ytm.YtmStream.typeWords(type), type.ifEmpty { null })
        }
        videoPicture(app, playing)
        // (user card 12-13 "InnerTubeX 라이브러리 추가": the signed-in player's last answer and the PO-token page)
        add("youtube music", "signed-in player (InnerTubeX)").done(
            when { !com.oneuibook.siren.next.ytm.YtmAuth.signedIn -> "WARN"; com.oneuibook.siren.next.ytm.YtmItx.lastLine?.contains("(signed in)") == true -> "PASS"; else -> "SKIP" },
            (if (com.oneuibook.siren.next.ytm.YtmAuth.signedIn) "signed in" else "signed out: 128 kbps only") + "; last: " +
                (com.oneuibook.siren.next.ytm.YtmItx.lastLine ?: "no song asked yet"),
            (if (com.oneuibook.siren.next.ytm.YtmAuth.signedIn) "songs: " + com.oneuibook.siren.next.ytm.YtmItx.accountLine() + "\n" else "") +
                "PO tokens: " + com.oneuibook.siren.next.ytm.YtmItx.guardLine())
        // (b97 "1분 넘어가면 끊기는": the last stream that broke while playing, where and how; no address)
        val broke = com.oneuibook.siren.next.ytm.YtmStream.lastBreak
        add("youtube music", "last stream that broke while playing").done(if (broke == null) "PASS" else "WARN",
            broke ?: "none since the app started", broke)
        // (b92: why the last YouTube Music song did not start, each client's answer; no address)
        val miss = com.oneuibook.siren.next.ytm.YtmStream.lastMiss
        add("youtube music", "last song that did not start").done(if (miss == null) "PASS" else "WARN",
            if (miss == null) "none since the app started" else miss.lineSequence().first(), miss)
        run {
            val it = add("youtube music", "YouTube Music answers")
            val t0 = SystemClock.elapsedRealtime()
            val told = com.oneuibook.siren.next.ytm.YtmAnswers.ask()
            it.done(if (told.good) "PASS" else "WARN", told.summary, told.detail, SystemClock.elapsedRealtime() - t0)
        }
        // (2.8.2, user 12-13 on b105 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴", "로그인해도 똑같단다": what
        // this phone's search really answers for one fixed song, row by row, with the account and without it; and the
        // last search the app itself made, as counts)
        run {
            val it = add("youtube music", "search answer: rows as they came")
            val t0 = SystemClock.elapsedRealtime()
            val cat = com.oneuibook.siren.next.ytm.Ytm.catalog
            val mine = try { cat.probe(SEARCH_PROBE) } catch (e: Throwable) { "stopped: " + e.javaClass.simpleName }
            val out = if (!cat.signedIn) null else try {
                com.oneuibook.siren.next.ytm.YtmCatalog(com.oneuibook.siren.next.spotify.UrlHttp).probe(SEARCH_PROBE)
            } catch (e: Throwable) { "stopped: " + e.javaClass.simpleName }
            val songs = mine.lineSequence().count { l -> l.endsWith("-> SONG") || l.endsWith("-> VIDEO") }
            it.done(if (songs > 0) "PASS" else "WARN", (if (cat.signedIn) "signed in" else "signed out") + ": $songs song rows of '" + SEARCH_PROBE + "'; last search: " + cat.lastSearch.take(90),
                "search '" + SEARCH_PROBE + "'\n" + mine + (if (out != null) "\n--- the same without the account ---\n$out" else "") + "\nlast search by the app: " + cat.lastSearch,
                SystemClock.elapsedRealtime() - t0)
        }
        // (b104, user 12-13 "풀백 안하고 스킵됨", "곡 누르면 정식곡 안나오고 다른거 나옴": what 폴백 모드 did lately: which song of
        // the list Spotify did not play, what YouTube Music's search answered for it and which row was taken)
        val fb = com.oneuibook.siren.next.ytm.YtmFallback.log.lines()
        add("youtube music", "fallback mode: last stand-ins").done("PASS",
            if (fb.isEmpty()) "none since the app started" else fb.size.toString() + " events", fb.joinToString("\n").ifEmpty { null })
        // (2.8.5, user 12-13 "걍 유튜브 뮤직 컨텐츠를 누르고 재생까지 오래걸림": how long each part of the last songs' starts
        // took: the address (each client asked, the range checked), then the player. Video ids and client names only.)
        val st = com.oneuibook.siren.next.ytm.YtmStream.starts.lines()
        add("youtube music", "start times: last songs").done("PASS",
            if (st.isEmpty()) "no song started since the app started" else st.size.toString() + " events", st.joinToString("\n").ifEmpty { null })
        // (a question for the test builds only: the official app plays nothing this way, coordinator 12-28)
        if (com.oneuibook.siren.next.BuildConfig.TEST_APP) plainYouTube()
    }

    /**
     * docs/YT_PLAIN_PLAN.md P0 (user 12-27 17:01 KST "구독없이 유튜브로만 안되는건가 이게", 22:26 "비공식으로"): for an account without a
     * membership, whether the same official recording is found on ordinary YouTube and whether its sound goes on after the
     * first megabyte (about a minute), which the cloud and a browser cannot tell. Last of YouTube's items: it asks the
     * signed-in player too, whose own row above tells of the songs played. No address, token, cookie or account.
     */
    private fun plainYouTube() {
        val stream = com.oneuibook.siren.next.ytm.YtmStream
        val who = when {
            !com.oneuibook.siren.next.ytm.YtmAuth.signedIn -> "signed out"
            com.oneuibook.siren.next.ytm.Ytm.session?.takes == false -> "signed in, account NOT taken"
            else -> "signed in; songs " + com.oneuibook.siren.next.ytm.YtmItx.accountLine()
        }
        val asks = stream.PLAIN_SONGS.map { s -> "official audio of '${s.title}'" to { stream.probePlain(s) } } +
            ("a lyric video" to { stream.probePast(stream.PLAIN_VIDEO) })
        for ((name, ask) in asks) {
            val it = add("youtube music", "ordinary YouTube: $name")
            val t0 = SystemClock.elapsedRealtime()
            val p = try { ask() } catch (e: Throwable) { com.oneuibook.siren.next.ytm.YtmStream.Probe("FAIL", "stopped: " + e.javaClass.simpleName, "") }
            it.done(p.status, p.summary, who + "\n" + p.detail, SystemClock.elapsedRealtime() - t0)
        }
    }

    /**
     * docs/VIDEO_PLAN.md V0 (user card 12-23 "영상인 곡부터"): whether a video's picture comes to this phone, how fast and in
     * which sizes, past the first megabyte too; what the phone decodes by itself; and whether this account's up-next says
     * which video belongs to a song. The rows name no address, no account and not the playing song.
     */
    private fun videoPicture(app: SirenApp, playing: String?) {
        val stream = com.oneuibook.siren.next.ytm.YtmStream
        val own = playing?.takeIf { v -> stream.typeOf(v).let { t -> t.isNotEmpty() && !t.endsWith("_ATV") } }
        val it = add("youtube music", "video picture: " + if (own != null) "the playing video" else "a known music video")
        val t0 = SystemClock.elapsedRealtime()
        val p = try { stream.probePicture(own ?: stream.PROBE_VIDEOS[0]) } catch (e: Throwable) {
            com.oneuibook.siren.next.ytm.YtmStream.Probe("FAIL", "stopped: " + e.javaClass.simpleName, "")
        }
        it.done(p.status, p.summary, p.detail.ifEmpty { null }, SystemClock.elapsedRealtime() - t0)

        // (user 2027-01-02 17:45 KST "있음-1분만 됨": whether the account's own goes on where a signed-out client's ends)
        if (com.oneuibook.siren.next.ytm.YtmAuth.signedIn) {
            val mine = add("youtube music", "video picture: as the account")
            val t1 = SystemClock.elapsedRealtime()
            val a = try { stream.probeAccountPicture(own ?: stream.PROBE_VIDEOS[0], com.oneuibook.siren.next.ytm.PictureDecoders.vp9 != null) } catch (e: Throwable) {
                com.oneuibook.siren.next.ytm.YtmStream.Probe("FAIL", "stopped: " + e.javaClass.simpleName, "")
            }
            mine.done(a.status, a.summary, a.detail.ifEmpty { null }, SystemClock.elapsedRealtime() - t1)
        }

        val made = listOf("H.264" to com.oneuibook.siren.next.ytm.PictureDecoders.h264, "VP9" to com.oneuibook.siren.next.ytm.PictureDecoders.vp9)
        add("youtube music", "video picture: this phone's decoders").done(if (made.all { m -> m.second?.full == true }) "PASS" else "WARN",
            made.joinToString("; ") { (codec, d) ->
                if (d == null) "$codec: none in hardware" else "$codec up to ${d.width}x${d.height}" + if (d.full) "" else ", not 1080p at 60"
            }, made.mapNotNull { m -> m.second?.name }.joinToString("\n").ifEmpty { null })

        // (V1: what the pictures in the player did this run: sizes, times and counts)
        val v = app.videos
        val notes = com.oneuibook.siren.next.ytm.YtmPlayer.notes.lines()
        add("youtube music", "video picture: in the player").done("INFO", "setting ${v.mode.key}, button ${if (v.on) "on" else "off"}, " +
            (if (v.metered) "metered network" else "network not metered") + ", ${notes.size} shown lately", notes.joinToString("\n").ifEmpty { null })

        val pair = add("youtube music", "up-next: songs with their videos")
        val t1 = SystemClock.elapsedRealtime()
        val cat = com.oneuibook.siren.next.ytm.Ytm.catalog
        val who = if (cat.signedIn) "signed in" else "signed out"
        try {
            val n = cat.pairs(stream.PROBE_SONG)
            pair.done(if (n.counterparts > 0u) "PASS" else "WARN",
                "$who: ${n.rows} songs, ${n.counterparts} with a video, ${n.tables} with a table of its parts (at most ${n.parts} parts)", null, SystemClock.elapsedRealtime() - t1)
        } catch (e: Throwable) {
            pair.done("WARN", "$who: " + ((e as? com.oneuibook.siren.next.ytm.YtmError)?.let { y -> "HTTP " + y.code } ?: ("stopped: " + e.javaClass.simpleName)), null, SystemClock.elapsedRealtime() - t1)
        }
    }

    // ------------------------------------------------------------------ lyric video reading (0.0.15 OCR O3)

    private const val VIDEO_SECTION = "lyric video reading"

    /**
     * 0.0.15 OCR O3 (12-07, "OCR 좆도 작동 안하네": 0.0.8's reading steps were not carried over, so nothing told which step
     * failed): the last readings kept, then a look at each step a reading takes: the models, the player API's answer per
     * client for one video (the last one read, else a known one), the first bytes of its picture file, three frames on
     * YouTube's page (needs the app in front), and one drawn Korean line read by the models.
     */
    private fun lyricVideo(c: Context) {
        val recs = runCatching { com.oneuibook.siren.next.lyrics.VideoOcr.records(c)?.all() }.getOrNull().orEmpty()
        videoRecent(recs)
        videoProbe("models") { com.oneuibook.siren.next.lyrics.VideoOcr.probeModels(c) }
        videoProbe("YouTube search: a known song") { com.oneuibook.siren.next.lyrics.VideoOcr.probeSearch() }
        // (3.0.1, "유튜브 자막을 못가져오던데": the captions, not the reading: the player API's addresses and the watch page's)
        videoProbe("YouTube captions: a known video") {
            com.oneuibook.siren.next.lyrics.YouTube.probe(com.oneuibook.siren.next.lyrics.YouTube(com.oneuibook.siren.next.lyrics.LyricsHttp.URL, com.oneuibook.siren.next.ytm.YtmStream::details)) { com.oneuibook.siren.next.ytm.YtmStream.lastDetails }
        }
        val video = recs.firstOrNull { r -> Regex("[A-Za-z0-9_-]{11}").matches(r.video) }?.video ?: com.oneuibook.siren.next.lyrics.VideoOcr.PROBE_VIDEO
        val pl = add(VIDEO_SECTION, "player API: video $video")
        val t0 = SystemClock.elapsedRealtime()
        val answers = runCatching { com.oneuibook.siren.next.lyrics.VideoOcr.players(video) }.getOrDefault(emptyList())
        val good = answers.count { a -> a.streams.isNotEmpty() }
        pl.done(if (good > 0) "PASS" else "FAIL",
            if (good > 0) "$good of ${answers.size} clients gave picture streams" else "no client gave a picture stream (the reading watches YouTube's page instead)",
            answers.joinToString("\n") { a -> a.line() }, SystemClock.elapsedRealtime() - t0)
        videoProbe("picture file: first 64 KB") { com.oneuibook.siren.next.lyrics.VideoOcr.probeDownload(answers) }
        videoProbe("YouTube's page: 3 frames") { com.oneuibook.siren.next.lyrics.VideoOcr.probeWatch(video) }
        videoProbe("models: a drawn Korean line") { com.oneuibook.siren.next.lyrics.VideoOcr.probePicture(c) }
    }

    private fun videoProbe(name: String, f: () -> com.oneuibook.siren.next.lyrics.VideoOcr.Probe) {
        val it = add(VIDEO_SECTION, name)
        val t0 = SystemClock.elapsedRealtime()
        val p = try { f() } catch (e: Throwable) { com.oneuibook.siren.next.lyrics.VideoOcr.Probe("FAIL", "stopped: " + e.javaClass.simpleName) }
        it.done(p.status, p.summary, p.detail.ifEmpty { null }, SystemClock.elapsedRealtime() - t0)
    }

    /** The section's first row: the last five readings kept, newest first, each with its steps. */
    internal fun videoRecent(recs: List<com.oneuibook.siren.next.lyrics.VideoRecord>) {
        val it = add(VIDEO_SECTION, "recent readings")
        if (recs.isEmpty()) { it.done("INFO", "no reading kept yet"); return }
        val last = recs.take(5)
        val found = last.count { r -> r.code == com.oneuibook.siren.next.lyrics.VideoOcr.FOUND }
        val waits = last.all { r -> r.code in com.oneuibook.siren.next.lyrics.VideoOcr.WAITS }
        it.done(if (found > 0) "PASS" else if (waits) "INFO" else "WARN",
            "last: " + com.oneuibook.siren.next.lyrics.VideoOcr.codeName(last[0].code) + " (" + found + " of " + last.size + " found)",
            last.joinToString("\n") { r -> r.detail() })
    }

    // ------------------------------------------------------------------ the report

    /** [text] without what could be a secret or name a person (old SelfTest.scrub, the same rules). */
    fun scrub(text: String): String {
        var s = text
        for (p in privates.sortedByDescending { it.length }) if (p.length >= 2) s = s.replace(p, "‹output device›")
        return Scrub.of(s)
    }

    fun counts(): Map<String, Int> = items.groupingBy { it.status }.eachCount()

    /** The settings row's line: the last run's counts, or that none ran yet. */
    fun summaryLine(c: Context): String {
        if (running) return c.getString(R.string.selftest_running)
        return prefs(c).getString(PREF_LAST, null) ?: c.getString(R.string.selftest_never)
    }

    private fun stamp(t: Long, fmt: String) = SimpleDateFormat(fmt, Locale.US).apply { timeZone = TimeZone.getDefault() }.format(Date(t))

    fun markdown(): String {
        val sb = StringBuilder()
        val c = counts()
        sb.append("# Siren Next self test ").append(BuildConfig.VERSION_NAME).append(" · ").append(Build.MODEL).append('\n')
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

    fun json(): JSONObject {
        val o = JSONObject()
        o.put("app", APP).put("device", Build.MANUFACTURER + " " + Build.MODEL).put("android", Build.VERSION.RELEASE)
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
        prefs(c).edit().putString(PREF_LAST, stamp(startedAt, "MM-dd HH:mm") + " · " +
            c.getString(R.string.selftest_counts, n["FAIL"] ?: 0, n["WARN"] ?: 0, n["PASS"] ?: 0)).apply()
    }

    // ------------------------------------------------------------------ sending (the relay)

    /** The relay this build sends reports to (CI fills it from the repository's secrets), or "" for none. */
    fun relayUrl(): String = BuildConfig.SELFTEST_RELAY_URL

    fun hasRelay(): Boolean = relayUrl().startsWith("https://") && BuildConfig.SELFTEST_RELAY_KEY.isNotEmpty()

    /** Sends the last report off the main thread; [uploadUrl] then points at the issue the relay opened, or the report's folder. */
    fun uploadNow(c: Context) {
        val app = c.applicationContext
        if (!hasRelay()) { upload = app.getString(R.string.selftest_no_relay); notifyUi(); return }
        if (upload == "uploading") return
        upload = "uploading"
        relayNotice = null
        notifyUi()
        Thread({
            try {
                val d = dir(app)
                val md = File(d, "report.md").takeIf { it.isFile }?.readText() ?: throw IllegalStateException("no report yet")
                val js = File(d, "report.json").takeIf { it.isFile }?.readText() ?: ""
                val shots = shotsDir(app).listFiles()?.filter { it.isFile && SHOT_NAME.matches(it.name) }?.sortedBy { it.name }?.take(24) ?: emptyList()
                val out = send(md, js, shots.map { it.name to { it.readBytes() } }, ::relay)
                relayNotice = out.second
                uploadUrl = out.first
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
     * finish, which commits everything to the reports branch and opens an issue. Returns the issue's or folder's
     * address and the relay's notice. [post]: one request to the relay (path, content type, body) → its JSON.
     */
    internal fun send(md: String, js: String, shots: List<Pair<String, () -> ByteArray>>, post: (String, String, String) -> JSONObject): Pair<String, String?> {
        val n = try {
            val a = JSONObject(js).getJSONArray("items")
            (0 until a.length()).map { a.getJSONObject(it).optString("status") }.groupingBy { it }.eachCount()
        } catch (e: Exception) { counts() }
        val begin = post("/v1/begin", "application/json", JSONObject()
            .put("app", APP).put("model", Build.MODEL ?: "").put("android", Build.VERSION.RELEASE ?: "")
            .put("counts", JSONObject().put("fail", n["FAIL"] ?: 0).put("warn", n["WARN"] ?: 0).put("pass", n["PASS"] ?: 0).put("skip", n["SKIP"] ?: 0))
            .put("md", scrub(md)).put("json", scrub(js)).put("shots", JSONArray(shots.map { it.first })).toString())
        val ticket = begin.getString("ticket")
        val q = "?ticket=" + java.net.URLEncoder.encode(ticket, "UTF-8") + "&name="
        val files = JSONArray()
        for ((name, bytes) in shots) {
            val r = post("/v1/file" + q + java.net.URLEncoder.encode(name, "UTF-8"), "text/plain", java.util.Base64.getEncoder().encodeToString(bytes()))
            files.put(JSONObject().put("name", name).put("sha", r.getString("sha")))
        }
        val fin = post("/v1/finish", "application/json", JSONObject().put("ticket", ticket).put("files", files).toString())
        val notice = fin.optString("notice").takeIf { it == "budget80" || it == "budget" || it == "credit" }
        return (fin.optString("issue").takeIf { it.startsWith("https://") } ?: fin.getString("url")) to notice
    }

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

    /** For tests: a finished run with these items. */
    internal fun setForTest(list: List<Item>, private: List<String> = emptyList()) {
        items.clear(); items.addAll(list); privates.clear(); privates.addAll(private)
        startedAt = 1_700_000_000_000L; finishedAt = startedAt + 4000
    }
}
