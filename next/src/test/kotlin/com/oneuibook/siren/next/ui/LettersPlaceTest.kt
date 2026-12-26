package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.oneuibook.siren.next.AppShell
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.TinyFont
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The whole app with a font of low lines, one of high lines, and smaller and larger letters: no two texts lie on each other that did not with the device's font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class LettersPlaceTest {
    private lateinit var app: SirenApp
    private lateinit var act: ComponentActivity
    private lateinit var f: Fixtures
    private val prefs by lazy { app.getSharedPreferences("letters", Context.MODE_PRIVATE) }

    @Before fun open() {
        Frames.pace(); Frames.fresh()
        app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        prefs.edit().clear().commit()
        Fonts.load(prefs, File(app.filesDir, "letters_test").apply { deleteRecursively() })
        com.oneuibook.siren.next.browse.Images.fetch = { Fixtures.fakeImage(it) }
        f = Fixtures("letters_place")
        val songs = (1..8).map { Fixtures.track("t$it", "A song's name $it", "An artist $it") }.toTypedArray()
        for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(20, 50)) f.ok("/me/top/tracks?limit=$n&time_range=$r", Fixtures.page(*songs))
        for (n in listOf(20, 50)) f.ok("/me/tracks?limit=$n", Fixtures.saved(*songs))
        f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("p1", "Driving"), Fixtures.playlist("p2", "Working")))
        app.browse = f.model
        app.store.update {
            it.copy(track = Track(TrackId("spotify:n8"), "A Rather Long Song Title", "Some Artist", "An Album", 214_000), playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000),
                output = OutputDevice("tv", "Living room TV", OutputDevice.Kind.CONNECT))
        }
    }
    @After fun close() { Fonts.reset(prefs); prefs.edit().clear().commit(); Looks.load(prefs) }

    private var motion: PlayerMotion? = null
    private fun start() {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            AppShell(app, androidx.compose.runtime.remember { PlayerMotion(scope, open = false).also { motion = it } })
        }
        settle()
    }
    private fun settle() = repeat(8) { Thread.sleep(20); Frames.run(200) }

    private fun root(v: View): RootForTest? = v as? RootForTest ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    private fun nodes(): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        fun walk(n: SemanticsNode) { out += n; n.children.forEach(::walk) }
        root(act.window.decorView)!!.also { it.measureAndLayoutForTest() }.semanticsOwner.unmergedRootSemanticsNode.let(::walk)
        return out
    }

    /** The texts on the screen and where their letters are: from the first line's top to the last one's foot. */
    private fun texts(): List<Pair<String, Rect>> = nodes().mapNotNull { n ->
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val r = n.boundsInRoot
        if (r.width < 1f || r.height < 1f) return@mapNotNull null
        val got = ArrayList<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(got)
        val l = got.firstOrNull() ?: return@mapNotNull null
        // (the ground line and the letters over it, in the middle of a line: a high line's empty space may lie on another's)
        val size = l.layoutInput.style.fontSize.value * l.layoutInput.density.density * l.layoutInput.density.fontScale
        t to Rect(r.left, r.top + l.firstBaseline - size * 0.7f, r.right, r.top + l.lastBaseline)
    }
    private fun onEachOther(of: (String) -> Boolean): Set<String> {
        val all = texts().filter { of(it.first) }
        assertTrue("texts are read", all.size > 3)
        val out = HashSet<String>()
        for (i in all.indices) for (j in i + 1 until all.size) {
            val w = all[i].second.intersect(all[j].second)
            if (w.width > 2f && w.height > 2f) out += listOf(all[i].first, all[j].first).sorted().joinToString(" | ")
        }
        return out
    }

    private val letters = ('!'..'~').joinToString("")
    private fun font(up: Float, down: Float) {
        val b = TinyFont.of(letters, wide = 0.5f, up = up, down = down)
        val job = CoroutineScope(Dispatchers.Unconfined).async { Fonts.take(prefs, Fonts.Slot.APP, "f.ttf") { b.inputStream() } }
        while (!job.isCompleted) Thread.sleep(5)
        assertTrue(job.getCompleted())
    }

    private var players = emptySet<String>()

    /** Home, the library, the settings, a page of them, and the open player. */
    private fun round(name: String): Map<String, Set<String>> {
        val out = LinkedHashMap<String, Set<String>>()
        fun at(what: String, of: (String) -> Boolean = { true }) {
            settle()
            out[what] = onEachOther(of)
            val v = act.window.decorView
            Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { b -> v.draw(Canvas(b))
                File(File("build/outputs/ui-screens").apply { mkdirs() }, "letters_${name}_$what.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        for (t in listOf(Tab.HOME, Tab.LIBRARY, Tab.SONGS, Tab.SETTINGS)) { app.browse.select(t); at(t.name.lowercase()) }
        // (the page under the open player is there still, and its list goes on being made: only the player's own texts)
        val under = texts().map { it.first }.toSet() - setOf("A Rather Long Song Title", "Some Artist")
        CoroutineScope(Dispatchers.Unconfined).async { motion!!.open.snapTo(1f) }
        settle()
        if (players.isEmpty()) players = texts().map { it.first }.toSet() - under
        at("player") { it in players }
        val byIcon = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) in listOf(TAG_STRIP_OUT, TAG_STRIP_ICON) }.map { it.boundsInRoot }
        if (byIcon.size == 2) assertTrue("$name: the output's name ends at its icon $byIcon", byIcon.minOf { it.right } - byIcon.maxOf { it.left } <= 8f * act.resources.displayMetrics.density)
        CoroutineScope(Dispatchers.Unconfined).async { motion!!.open.snapTo(0f) }
        app.browse.select(Tab.HOME); settle()
        return out
    }

    @Test fun `no two texts lie on each other in another font or size`() {
        start()
        // (gone round once first: the player keeps what it has shown)
        round("device")
        val was = round("device")
        fun same(what: String) { val now = round(what); for ((page, pairs) in now) assertEquals("$what, $page", emptySet<String>(), pairs - was.getValue(page)) }
        font(0.72f, 0.12f); same("low")
        font(1.35f, 0.55f); same("high")
        Fonts.setApp(prefs, Fonts.SYSTEM)
        for (k in listOf(90, 115)) { Fonts.setScale(prefs, k); same("size$k") }
    }

    /** The bar without its tabs' names is as high as with them, and its pictures are in its middle. */
    @Test fun `the bar without names keeps its height`() {
        start()
        fun bar(): Bitmap { settle(); val v = act.window.decorView; return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
        // the bar's own ground, left of the first tab: where it begins and ends
        val g = Dock.geometry(411f, 891f, 0f, false, 4, 1f, 0f)
        // (until home has all it asked for)
        var with = bar()
        for (i in 1..30) { val next = bar(); val still = next.sameAs(with); with = next; if (still) break }
        Looks.set(prefs, "nav_names", false)
        val without = bar()
        for ((n, b) in listOf("named" to with, "unnamed" to without)) File(File("build/outputs/ui-screens").apply { mkdirs() }, "letters_bar_$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val d = act.resources.displayMetrics.density
        fun part(b: Bitmap, l: Float, t: Float, r: Float, e: Float) = IntArray(((r - l) * d).toInt() * ((e - t) * d).toInt()).also { b.getPixels(it, 0, ((r - l) * d).toInt(), (l * d).toInt(), (t * d).toInt(), ((r - l) * d).toInt(), ((e - t) * d).toInt()) }
        val p = g.pill
        // (its glass is drawn a shade off from one time to the next)
        val rim = part(with, 0f, p.t - 60f, 411f, p.t + 4f).zip(part(without, 0f, p.t - 60f, 411f, p.t + 4f)).maxOf { (a, b) -> (0..16 step 8).maxOf { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) } }
        assertTrue("over the bar and at its rim nothing changed: $rim", rim <= 2)
        assertNotEquals("the names went", part(with, p.l, p.t, p.r, p.b).toList(), part(without, p.l, p.t, p.r, p.b).toList())
        // a tab that is not chosen: its picture's rows are as far from the bar's top as from its foot
        val w = (p.r - p.l - 10f) / 4
        val x0 = ((p.l + 5f + w * 1.5f - 14f) * d).toInt(); val x1 = ((p.l + 5f + w * 1.5f + 14f) * d).toInt()
        val rows = ((p.t * d).toInt() + 8 until (p.b * d).toInt() - 8).filter { y ->
            val c = (x0..x1).map { without.getPixel(it, y) }.map { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) }
            c.max() - c.min() > 150
        }
        assertTrue("a picture is there", rows.size > 10)
        assertEquals("in the middle", p.cy * d, (rows.first() + rows.last()) / 2f, 2.5f * d)
    }
}
