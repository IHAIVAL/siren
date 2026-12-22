package com.oneuibook.siren.next.wear

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.AndroidUiDispatcher
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchLook
import com.oneuibook.siren.next.watch.WatchLyrics
import com.oneuibook.siren.next.watch.WatchNow
import com.oneuibook.siren.next.watch.WatchOutputs
import com.oneuibook.siren.next.watch.WatchPicture
import com.oneuibook.siren.next.watch.WatchWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Duration
import kotlin.coroutines.ContinuationInterceptor

/**
 * 워치용 토대: the real screen on round watches, small and large. With SIREN_WATCH_SHOTS set to a folder of covers the
 * phone's WatchPainter drew (`name.jpg`, `name.txt`: base and glow) the pictures are written there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchShotTest {
    private object Silent : Phone {
        lateinit var on: (String, ByteArray) -> Unit
        override fun listen(on: (String, ByteArray) -> Unit) { this.on = on }
        override fun unlisten() {}
        override fun send(ask: WatchAsk, failed: (Phone.Lost) -> Unit) {}
    }

    /** The phone tests' ui/Frames.kt, what is needed of it: frames come as the test clock moves, and nothing of an earlier test is waited for. */
    @Before fun fresh() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val c = AndroidUiDispatcher::class.java
        fun f(n: String) = c.getDeclaredField(n).apply { isAccessible = true }
        val d = AndroidUiDispatcher.Main[ContinuationInterceptor] as AndroidUiDispatcher
        synchronized(f("lock").get(d)!!) { f("scheduledTrampolineDispatch").setBoolean(d, false); f("scheduledFrameDispatch").setBoolean(d, false) }
        c.getDeclaredMethod("performTrampolineDispatch").apply { isAccessible = true }.invoke(d)
        synchronized(f("lock").get(d)!!) { (f("toRunOnFrame").get(d) as MutableList<*>).clear() }
    }

    private fun pass(ms: Long) {
        Snapshot.sendApplyNotifications()
        val l = shadowOf(android.os.Looper.getMainLooper())
        l.idle()
        repeat((ms / 16).toInt()) { l.idleFor(Duration.ofMillis(16)) }
    }

    private fun shot(dp: Int, now: WatchNow, jpeg: ByteArray?, lyrics: WatchLyrics? = null, page: Beside? = null, then: WatchModel.() -> Unit = {}): Bitmap {
        RuntimeEnvironment.setQualifiers("+ko-rKR-w${dp}dp-h${dp}dp-round-xhdpi")
        val m = WatchModel(Silent, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), SystemClock::elapsedRealtime) { BitmapFactory.decodeByteArray(it, 0, it.size) }
        m.show(dp * 2)
        jpeg?.let { Silent.on(WatchWire.ART, WatchPicture(now.key, it).bytes()) }
        Silent.on(WatchWire.NOW, now.copy(clock = SystemClock.elapsedRealtime()).bytes())
        lyrics?.let { Silent.on(WatchWire.LYRICS, it.bytes()) }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { WatchScreen(m, leave = {}, open = page) }
        pass(1000)
        m.then(); pass(500)
        val b = Bitmap.createBitmap(dp * 2, dp * 2, Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        m.hide(); act.finish()
        return b
    }

    private fun made(px: Int): ByteArray {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF305080.toInt()) }
        val s = px * WatchLook.COVER
        Canvas(b).drawRect((px - s) / 2, px * WatchLook.COVER_TOP, (px + s) / 2, px * WatchLook.COVER_TOP + s, android.graphics.Paint().apply { color = 0xFFE0B030.toInt() })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
    private val song = WatchNow("k", "Title", "Artist", playing = false, positionMs = 60_000, durationMs = 240_000, volume = 40, base = 0xFF305080.toInt(), accent = 0xFF40C0FF.toInt())
    private fun light(c: Int) = (Color.red(c) + Color.green(c) + Color.blue(c)) / 3

    @Test fun theCoverIsCentredAndNothingLeavesTheRoundScreen() {
        for (dp in listOf(192, 216, 225, 240)) {
            val with = shot(dp, song, made(dp * 2))
            val px = dp * 2
            fun at(x: Float, y: Float) = with.getPixel((x * px).toInt(), (y * px).toInt())
            // 85 % of the diameter wide (user 12-22 "지름의 85퍼센트가 폭이되게"): the middles of its
            // head (beside the output's icon) and sides are on the screen and uncovered, the mirror goes on beyond them, only its corners are cut
            assertEquals(0.85f, WatchLook.COVER, 0.001f)
            val l = 0.5f - WatchLook.COVER / 2
            for ((x, y) in listOf(0.4f to WatchLook.COVER_TOP + 0.01f, l + 0.01f to 0.3f, 1 - l - 0.01f to 0.3f, 0.5f to 0.45f))
                assertEquals("$dp cover $x $y", 0xE0, Color.red(at(x, y)), 6)
            // and in the very middle ("중앙엔 맞춰"): as much mirror on each of its four sides, counted along the middle lines
            fun edge(p: (Int) -> Int): Int = (0 until px / 2).first { val c = p(it); Color.red(c) > Color.blue(c) * 2 }
            val c = px / 2
            val sides = listOf(edge { with.getPixel(it, c) }, edge { with.getPixel(px - 1 - it, c) }, edge { with.getPixel(c - px / 6, it) }, edge { with.getPixel(c - px / 6, px - 1 - it) })
            assertTrue("$dp sides $sides", sides.max() - sides.min() <= 1)
            for (x in listOf(l - 0.015f, 1 - l + 0.015f)) assertEquals("$dp mirror $x", 0x30, Color.red(at(x, 0.52f)), 12)
            // white marks (title, buttons, heart, lyrics) are all inside the ring
            for (y in 0 until px step 2) for (x in 0 until px step 2) {
                val dx = x - px / 2f; val dy = y - px / 2f
                if (dx * dx + dy * dy > px * px * 0.47f * 0.47f && dx * dx + dy * dy < px * px * 0.25f && light(with.getPixel(x, y)) > 235) throw AssertionError("$dp: a mark at $x,$y is at the edge")
            }
        }
    }

    private fun assertEquals(m: String, a: Int, b: Int, d: Int) = assertTrue("$m: $a $b", kotlin.math.abs(a - b) <= d)

    /** A quarter of the song: the ring is lit on the right, not on the left; the crown's volume takes its place for a while. */
    @Test fun theRingIsTheSongAndWhileTheCrownTurnsTheVolume() {
        val a = shot(225, song, made(450))
        val r = 450 * 0.0176f
        fun ring(b: Bitmap, deg: Double): Int { val k = 225 - r; return b.getPixel((225 + k * Math.sin(Math.toRadians(deg))).toInt(), (225 - k * Math.cos(Math.toRadians(deg))).toInt()) }
        assertTrue(light(ring(a, 45.0)) > light(ring(a, 200.0)) + 40)
        val v = shot(225, song, made(450)) { turn(20) }   // 60 %
        assertTrue("${light(ring(v, 200.0))} ${light(ring(v, 250.0))}", light(ring(v, 200.0)) > 200 && light(ring(v, 250.0)) < 160)
    }

    private fun list() = Silent.on(WatchWire.OUTPUTS, WatchOutputs(listOf(
        WatchOutputs.Row("phone", "이 휴대폰", "DEVICE_FOLDABLE", false, true), WatchOutputs.Row("buds", "Galaxy Buds4 Pro", "EARBUDS", true, true),
        WatchOutputs.Row("tv", "거실 TV", "SPEAKER", false, true), WatchOutputs.Row("pc", "DESKTOP", "DEVICE_PC", false, true)), "").bytes())

    /** The output list on a small and a large watch: its rows are there, the playing one is marked in the song's colour, no text at the round edge. */
    @Test fun theOutputListFitsTheRoundScreen() {
        for (dp in listOf(192, 240)) {
            val b = shot(dp, song, made(dp * 2), page = Beside.OUTPUTS) { list() }
            val px = dp * 2
            var bright = 0; var mark = 0
            for (y in 0 until px) for (x in 0 until px) {
                val dx = x - px / 2f; val dy = y - px / 2f; val c = b.getPixel(x, y)
                if (light(c) > 200) { bright++; assertTrue("$dp: a mark at $x,$y is cut", dx * dx + dy * dy < px * px * 0.25f) }
                if (Color.blue(c) > 220 && Color.red(c) < 110) mark++
            }
            assertTrue("$dp bright $bright", bright > 300); assertTrue("$dp mark $mark", mark > 20)
        }
    }

    @Test fun shots() {
        val dir = System.getenv("SIREN_WATCH_SHOTS")?.let(::File) ?: return
        for (f in dir.listFiles()!!.filter { it.name.endsWith(".jpg") }) {
            val n = f.name.removeSuffix(".jpg")
            val (base, glow) = File(dir, "$n.txt").readText().trim().split(" ").map { it.toInt() }
            val (t, a) = File(dir, "$n.name").takeIf { it.isFile }?.readText()?.trim()?.split("|") ?: listOf(n, "Artist")
            val now = WatchNow(n, t, a, true, 71_000, 214_000, volume = 40, liked = n.trimStart('B').length % 2 == 1, base = base, accent = glow)
            fun save(b: Bitmap, s: String) = File(dir, "out-$n$s.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            save(shot(240, now, f.readBytes()), "")
            save(shot(240, now, f.readBytes()) { turn(4) }, "-volume")
            fun span(s: String, from: Long, to: Long) = s.indices.map { WatchLyrics.Span(it + 1, from + (to - from) * it / s.length, from + (to - from) * (it + 1) / s.length) }
            val lines = listOf(Triple("夜の向こうへ走ってく", "밤 너머로 달려가", 64_000L), Triple("まだ見ぬ朝を探して", "아직 못 본 아침을 찾아서", 70_000L), Triple("きみの声が聞こえたら", "네 목소리가 들리면", 76_000L), Triple("もう迷わない", "더는 헤매지 않아", 82_000L))
            save(shot(240, now, f.readBytes(), WatchLyrics(n, true, lines.map { WatchLyrics.Line(it.third, it.third + 5000, it.first, it.second, span(it.first, it.third, it.third + 5000)) }), page = Beside.LYRICS), "-lyrics")
            save(shot(240, now, f.readBytes(), page = Beside.OUTPUTS) { list() }, "-outputs")
            save(shot(240, now, f.readBytes(), page = Beside.OUTPUTS) { list(); pick("tv") }, "-outputs-going")
        }
    }
}
