package com.oneuibook.siren.next.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.Pages
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * In the phone app's own screens nothing of a list is cut at its foot (user 2027-01-02): the library's column, a page on its card and the
 * queue beside it on a tablet and an unfolded foldable, the queue's sheet on a phone. Pictures in build/outputs/soft-edges.
 */
class SoftEdgesScreensTest : PcRig() {
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun shot(name: String, w: Int, h: Int, tab: Tab = Tab.HOME, up: Boolean = false, aside: Boolean = false, sheet: Boolean = false, d: Float = 1f, wheel: List<Offset> = emptyList()): Bitmap {
        val names = listOf("드라이브", "Workout", "Chill", "새벽 감성", "J-POP 모음", "비 오는 날", "Focus", "2026 여름", "출근길", "K-Pop Hits", "재즈 바", "City Pop", "운동할 때", "잠들기 전")
        fx.ok("/me/playlists?limit=50", Fixtures.page(*names.mapIndexed { i, n -> Fixtures.playlist("p${i + 1}", n) }.toTypedArray()))
        val t = Track(TrackId("spotify:t1"), "Supernova Love", "IVE", album = "Album", durationMs = 201_000, artUrl = "https://i.scdn.co/image/al_t1")
        val songs = listOf("밤양갱" to "비비", "アイドル" to "YOASOBI", "Shooting Star" to "XG", "Hype Boy" to "NewJeans", "Magnetic" to "ILLIT")
        val next = (0 until 24).map { i -> val (n, a) = songs[i % 5]; Track(TrackId("spotify:n$i"), n, a, durationMs = 180_000, artUrl = "https://i.scdn.co/image/al_n$i") }
        app.store.update { it.copy(track = t, upNext = next, playback = Playback(playing = false, positionMs = 61_000, durationMs = 201_000)) }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value)
        app.browse.select(tab)
        lateinit var m: PlayerMotion
        val win = WindowSpec(w.toFloat(), h.toFloat(), displayLong = maxOf(w, h).toFloat(), displayShort = minOf(w, h).toFloat(), statusBar = false, sideForms = true)
        val scene = onWindow { ImageComposeScene((w * d).toInt(), (h * d).toInt(), Density(d), coroutineContext = MainUIDispatcher) {
            CompositionLocalProvider(LocalContext provides app) {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                remember { PlayerMotion(scope, open = up).also { m = it; runBlocking { if (sheet) it.sheet.snapTo(1f) } } }
                val folded = remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    val kind = WindowKind.of(win)
                    val column = rememberColumnWay(kind, win, m, fx.prefs)
                    val side = SidePane.way(m, fx.prefs, win, column != null, true)
                    PlayerScreen(app, win, m, object : PlayerHost { override fun output() {} }, none, keepPages = true) { mod, _ ->
                        val asideW = if (side == null || side.narrow) 0f else SidePane.room(win)
                        Pages(app, mod, win, kind, pages, false, folded, { up }, {}, {}, if (asideW > 0f) column?.aside(asideW) { m.aside.value } else null, column = column, aside = side,
                            row = { PlayBar(app, win, m, none, {}, {}); if (column != null) SidePane(app, win, m, none) }) {}
                    }
                }
            }
        } }
        try {
            var ns = 0L
            fun run(n: Int) = repeat(n) { onWindow { Snapshot.sendApplyNotifications(); scene.render(ns); Unit }; ns += 50_000_000L; Thread.sleep(40) }
            run(25)
            if (aside) { onWindow { m.toggleAside(SideTab.QUEUE) }; run(25) }
            for (at in wheel) { onWindow { scene.sendPointerEvent(PointerEventType.Scroll, at * d, scrollDelta = Offset(0f, if (at.x == 600f) 5f else 2f)) }; run(8) }
            run(10)
            val img = onWindow { scene.render(ns) }
            File("build/outputs/soft-edges").apply { mkdirs() }.resolve("$name.png").writeBytes(img.encodeToData()!!.bytes)
            return Bitmap().apply { allocPixels(img.imageInfo); img.readPixels(this) }
        } finally { onWindow { scene.close() } }
    }
    /** The line [y] is the ground alone from [x0] to [x1]: what goes on past it is gone there, and [up] px over it there is something. */
    private fun melted(what: String, b: Bitmap, y: Int, x0: Int, x1: Int, up: Int = 50) {
        fun spread(v: Int): Int { val c = (x0 until x1).map { b.getColor(it, v) }; return (0..2).maxOf { k -> c.map { it shr 8 * k and 255 }.let { l -> l.max() - l.min() } } }
        assertTrue("$what: ${spread(y)} at $y", spread(y) <= 14)
        assertTrue("$what: rows over it", (y - up until y).maxOf(::spread) > 60)
    }
    private fun foot(w: Int, h: Int) = (h - PlayBar.room(WindowSpec(w.toFloat(), h.toFloat(), displayLong = w.toFloat(), displayShort = h.toFloat(), sideForms = true))).toInt()

    @Test fun tablet() {
        val b = shot("tablet", 1400, 876, aside = true, wheel = listOf(Offset(120f, 600f), Offset(600f, 500f), Offset(1250f, 500f)))
        val y = foot(1400, 876)
        melted("the column", b, y - 2, 16, 250); melted("the page", b, y - 3, 300, 900); melted("the queue", b, y - 2, 960, 1380)
    }
    @Test fun fold() {
        val b = shot("fold", 932, 704, tab = Tab.LIBRARY, aside = true, wheel = listOf(Offset(300f, 400f), Offset(30f, 400f)))
        val y = foot(932, 704)
        melted("the rail", b, y - 2, 8, 70); melted("the page", b, y - 3, 110, 470); melted("the queue", b, y - 2, 525, 915)
    }
    @Test fun phonesQueue() = melted("the queue", shot("phone-queue", 391, 860, up = true, sheet = true, wheel = listOf(Offset(200f, 600f))), 858, 16, 375)
}
