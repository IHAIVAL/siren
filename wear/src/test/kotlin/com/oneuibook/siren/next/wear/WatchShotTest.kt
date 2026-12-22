package com.oneuibook.siren.next.wear

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchLook
import com.oneuibook.siren.next.watch.WatchLyrics
import com.oneuibook.siren.next.watch.WatchNow
import com.oneuibook.siren.next.watch.WatchPicture
import com.oneuibook.siren.next.watch.WatchWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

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

    // (Compose starts what tells it of changed states once in a process, on the first test's looper: told by hand here)
    private fun pass(ms: Long) = repeat((ms / 50).toInt()) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS)
    }

    private fun shot(dp: Int, now: WatchNow, jpeg: ByteArray?, lyrics: WatchLyrics? = null, page: Boolean = false, then: WatchModel.() -> Unit = {}): Bitmap {
        RuntimeEnvironment.setQualifiers("+ko-rKR-w${dp}dp-h${dp}dp-round-xhdpi")
        val m = WatchModel(Silent, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), SystemClock::elapsedRealtime) { BitmapFactory.decodeByteArray(it, 0, it.size) }
        m.show(dp * 2)
        jpeg?.let { Silent.on(WatchWire.ART, WatchPicture(now.key, it).bytes()) }
        Silent.on(WatchWire.NOW, now.copy(clock = SystemClock.elapsedRealtime()).bytes())
        lyrics?.let { Silent.on(WatchWire.LYRICS, it.bytes()) }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { WatchScreen(m, leave = {}, openLyrics = page) }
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

    @Test fun theCoverIsWholeAndNothingLeavesTheRoundScreen() {
        for (dp in listOf(192, 225, 240)) {
            val with = shot(dp, song, made(dp * 2))
            val px = dp * 2
            fun at(x: Float, y: Float) = with.getPixel((x * px).toInt(), (y * px).toInt())
            // the cover's four corners are on the screen, uncovered
            val h = WatchLook.COVER / 2 - 0.01f
            for (x in listOf(0.5f - h, 0.5f + h)) for (y in listOf(WatchLook.COVER_TOP + 0.01f, WatchLook.COVER_TOP + WatchLook.COVER - 0.01f)) {
                assertTrue("$dp", (x - 0.5f) * (x - 0.5f) + (y - 0.5f) * (y - 0.5f) < 0.25f)
                assertEquals("$dp corner $x $y", 0xE0, Color.red(at(x, y)), 6)
            }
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
            save(shot(240, now, f.readBytes(), WatchLyrics(n, true, lines.map { WatchLyrics.Line(it.third, it.third + 5000, it.first, it.second, span(it.first, it.third, it.third + 5000)) }), page = true), "-lyrics")
        }
    }
}
