@file:OptIn(androidx.compose.runtime.tooling.ComposeToolingApi::class, androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class, org.jetbrains.skiko.ExperimentalSkikoApi::class)
package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.*
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.share.*
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.lyrics.*
import com.oneuibook.siren.next.share.*
import com.oneuibook.siren.next.ui.MenuHost
import java.awt.*
import java.awt.event.InputEvent
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.DirectContext
import org.jetbrains.skiko.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The real window on Mesa's OpenGL: what recording and drawing a frame takes. */
class TmpShareWindowTest : PcDrawRig() {
    private object None : FilmEngine { override fun start(to: File, w: Int, h: Int, fps: Int, bits: Int, whole: Int, sound: FilmSound?): FilmStrip = error("no") }
    private class F(val at: Long, val made: Long, val drawn: Long)
    private val all = java.util.concurrent.ConcurrentLinkedQueue<F>()
    @Volatile private var api: GraphicsApi? = null
    @Volatile private var made = 0L
    @Volatile private var from = 0L
    private val an = object : SkiaLayerAnalytics {
        override fun device(skikoVersion: String, os: OS, a: GraphicsApi, deviceName: String?): SkiaLayerAnalytics.DeviceAnalytics {
            api = a; println("drawn by $a $deviceName"); say.append("drawn by $a $deviceName\n")
            return object : SkiaLayerAnalytics.DeviceAnalytics {
                override fun beforeFrameRender() { from = System.nanoTime() }
                override fun afterFrameRender() { val t = System.nanoTime(); all += F(t, made, t - from) }
            }
        }
    }
    private lateinit var w: ComposeWindow
    private fun layer(c: Component): SkiaLayer? = c as? SkiaLayer ?: (c as? Container)?.components?.firstNotNullOfOrNull(::layer)
    private val say = StringBuilder()
    private fun ms(n: Long) = "%.1f".format(n / 1e6)
    private fun context(): DirectContext? = runCatching {
        val l = layer(w)!!
        fun find(o: Any?, depth: Int, seen: MutableSet<Any>): DirectContext? {
            if (o == null || depth == 0 || !seen.add(o)) return null
            if (o is DirectContext) return o
            var k: Class<*>? = o.javaClass
            while (k != null && k.name.startsWith("org.jetbrains.skiko")) {
                for (f in k.declaredFields) if (!f.type.isPrimitive) runCatching { f.isAccessible = true; find(f.get(o), depth - 1, seen) }.getOrNull()?.let { return it }
                k = k.superclass
            }
            return null
        }
        find(l, 6, HashSet())
    }.getOrNull()

    private fun run(name: String, seconds: Float, each: (Int) -> Unit = {}) {
        all.clear()
        val t = System.nanoTime()
        var i = 0
        while (System.nanoTime() - t < seconds * 1e9) { each(i++); Thread.sleep(16) }
        val l = all.toList()
        val s = if (l.isEmpty()) "%-26s no frames".format(name) else {
            val m = l.map { it.made }.sorted(); val d = l.map { it.drawn }.sorted()
            "%-26s %4d frames %5.1f/s | made med %5s max %6s | drawn med %6s p95 %6s max %6s | drawn >1.5x med: %s".format(name, l.size, l.size / seconds, ms(m[m.size / 2]), ms(m.last()), ms(d[d.size / 2]), ms(d[d.size * 95 / 100]), ms(d.last()),
                l.filter { it.drawn > d[d.size / 2] * 3 / 2 }.take(12).joinToString(" ") { ms(it.drawn) })
        }
        println(s); say.append(s).append('\n'); runCatching { File("/tmp/win.txt").writeText(say.toString()) }
    }
    private fun at(tag: String? = null, words: String? = null): Rect? {
        var r: Rect? = null
        ui {
            fun walk(n: SemanticsNode) {
                val c = n.config
                if ((tag == null || c.getOrNull(SemanticsProperties.TestTag) == tag) && (words == null || c.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == words }) && !n.boundsInWindow.isEmpty) { r = r ?: n.boundsInWindow; return }
                n.children.forEach(::walk)
            }
            w.semanticsOwners.forEach { walk(it.unmergedRootSemanticsNode) }
        }
        return r
    }
    private val robot by lazy { Robot() }
    private fun go(x: Float, y: Float) { val o = w.contentPane.locationOnScreen; robot.mouseMove(o.x + x.toInt(), o.y + y.toInt()) }
    private fun hit(r: Rect?) { r ?: return println("NOT FOUND"); go(r.center.x, r.center.y); Thread.sleep(40); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK) }

    @Test fun real() {
        val win = System.getProperty("os.name").startsWith("Windows")
        assumeTrue(win || System.getenv("REAL_WINDOW") != null)
        songs()
        sing()
        ui { val l = app.library.songs.sortedBy { it.trackNo }; app.play.playLocal(l, 0, l[0].albumKey, "x") }
        // how late a wait on the window's thread ends
        val late = java.util.concurrent.CopyOnWriteArrayList<Long>()
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withContext(Dispatchers.Main) { for (ms in listOf(13L, 21L, 25L, 29L)) repeat(40) { val t = System.nanoTime(); kotlinx.coroutines.delay(ms); late += System.nanoTime() - t - ms * 1_000_000 } } }
        late.chunked(40).zip(listOf(13, 21, 25, 29)).forEach { (l, ms) -> l.sorted().let { s -> say.append("wait of $ms late by med ${ms(s[20])} p90 ${ms(s[36])} max ${ms(s.last())}\n") } }
        for (way in if (win) listOf("main", "whole") else listOf(System.getenv("REAL_WINDOW"))) one(way)
        if (win) throw AssertionError("MEASURED\n" + say)
    }

    private fun one(way: String) {
        say.append("==== $way\n")
        ui {
            app.films = None
            app.prefs.edit().remove("share_kind").apply()
            w = ComposeWindow(skiaLayerAnalytics = an, coroutineContext = Dispatchers.Main + Motion)
            w.isUndecorated = true
            w.setSize(1920, 1008)
            w.setContent { PcShell(app, menus = remember { MenuHost().also { menus = it } }) }
            w.isVisible = true
            layer(w)!!.let { l -> val whole = l.renderDelegate!!; l.renderDelegate = object : SkikoRenderDelegate {
                override fun onRender(canvas: org.jetbrains.skia.Canvas, width: Int, height: Int, nanoTime: Long) { val t = System.nanoTime(); whole.onRender(canvas, width, height, nanoTime); made = System.nanoTime() - t }
            } }
        }
        val whole = way == "whole"; ui { app.sharing = null; app.shell.whole(false) }
        ui { app.store.update { it.copy(track = it.track!!.copy(id = com.oneuibook.siren.next.state.TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, "t4"), durationMs = 215_000),
            playback = it.playback.copy(playing = true, positionMs = 0, durationMs = 215_000, reportedAtMs = android.os.SystemClock.elapsedRealtime())) } }
        run("warm", 4f)
        val cx = context(); val cs = "cache limit ${cx?.resourceCacheLimit}"; println(cs); say.append(cs + "\n")
        System.getenv("CACHE_MB")?.toLongOrNull()?.let { cx?.resourceCacheLimit = it * 1024 * 1024 }
        if (whole) { ui { app.shell.whole(true) }; run("whole player opens", 3f) }
        run("main, song plays", 3f)
        val t = app.store.value.track!!
        ui { app.sharing = ShareJob.lyrics(t, app.lyrics.let { LyricsShown }, 1) }
        run("share opens", 1f); run("share settles", 2f)
        run("still, nobody touches", 3f)
        val row = at("$TAG_SHARE_ROW:2")!!
        run("still, mouse over lines", 3f) { i -> go(row.center.x, row.center.y + (i % 60) * 5) }
        run("still, wheel", 2f) { i -> if (i % 8 == 0) robot.mouseWheel(if (i / 40 % 2 == 0) 1 else -1) }
        for (k in 2..5) { hit(at("$TAG_SHARE_ROW:$k")); run("still, line $k clicked", 1.5f) }
        hit(at(words = app.getString(R.string.share_story))); run("story", 1.5f); run("story, mouse over lines", 2f) { i -> go(row.center.x, row.center.y + (i % 60) * 5) }
        hit(at("$TAG_SHARE_ROW:6")); run("story, line clicked", 1.5f)
        hit(at(words = app.getString(R.string.share_card))); run("card", 1.5f)
        hit(at(words = app.getString(R.string.share_kind_video))); run("film", 1.5f); run("films play", 4f)
        run("films, mouse over lines", 2f) { i -> go(row.center.x, row.center.y + (i % 60) * 5) }
        hit(at("$TAG_SHARE_ROW:3")); run("films, line clicked", 2f)
        hit(at(words = app.getString(R.string.share_story))); run("film story", 1.5f); run("films story play", 3f)
        robot.createScreenCapture(Rectangle(0, 0, 1920, 1008)).let { javax.imageio.ImageIO.write(it, "png", File(System.getProperty("java.io.tmpdir"), "win.png")) }
        ui { w.dispose() }
    }
    private val LyricsShown = Lyrics(List(24) { i -> Line(i * 1500L, i * 1500L + 1400, "痛みを知るたび 君の名前を ${i + 1}", trans = "아픔을 알 때마다 네 이름을 ${i + 1}") }, true, "test")
}
