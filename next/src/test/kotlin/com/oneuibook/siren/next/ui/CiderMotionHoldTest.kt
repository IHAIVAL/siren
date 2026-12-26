package com.oneuibook.siren.next.ui

import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.Without
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND4_PLAN.md V4 (3.19.0's frame record on a cool 폴드 울트라: the open player pulled down missed 23.6 % of its
 * frames, the first two of each pull 60 to 73 ms): what is a picture on the player's way is one from the finger's touch where a
 * pull down can begin. None becomes one on the pull's first step; a tap, a seek or another pull lets go of them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionHoldTest : SmallMotionRig() {
    private val window = LBox(0f, 0f, 391f, 960f)
    private fun open() = motion.open.value

    /** Everything drawn as a picture of its own now, the pages under the open player too, with what it is called or a part of it is. */
    private val called = java.util.IdentityHashMap<GraphicsLayer, String>()
    private fun pictures(): Set<GraphicsLayer> {
        fun apart(layer: Any): GraphicsLayer? = layer.javaClass.declaredFields.filter { it.type == GraphicsLayer::class.java }
            .firstNotNullOfOrNull { it.isAccessible = true; (it.get(layer) as GraphicsLayer?)?.takeIf { g -> g.compositingStrategy == CompositingStrategy.Offscreen } }
        val out = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<GraphicsLayer, Boolean>())
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<LayoutInfo, Boolean>())
        fun up(n: SemanticsNode) {
            var at: LayoutInfo? = n.layoutInfo
            while (at != null && seen.add(at)) {
                if (at.isPlaced) at.getModifierInfo().forEach { i -> i.extra?.let(::apart)?.let { g -> out += g; called.putIfAbsent(g, n.config.joinToString { "${it.key.name} ${it.value}" }.take(120)) } }
                at = at.parentInfo
            }
        }
        fun all(n: SemanticsNode) { up(n); n.children.forEach(::all) }
        nodes()
        all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        return out
    }
    private fun rests() { repeat(30) { settle(100); Thread.sleep(5) } }
    private fun spot(says: String): Pair<Float, Float> = nodes().last { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == says } == true }
        .boundsInRoot.let { it.center.x / dd to it.center.y / dd }

    @Test fun aPullDownHasItsPicturesFromTheTouch() {
        start(); Moving.clock = { android.os.SystemClock.uptimeMillis() }; settle(1500)
        app.browse.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(1500)
        look(window)
        press(Dock.drawn!!.mini!!.let { it.cx to it.cy }); settle(1500); rests()
        assertEquals(1f, open(), 0f)
        try { pulls(); taps(); others(); leftOut(); atOnce() } finally { Moving.clearForTest() }
    }

    private fun pulls() {
        for ((name, at) in listOf("the cover" to (195f to 300f), "the song's name" to spot("Supernova Love"))) {
            val standing = pictures()
            down(at); frame(3); look(window)
            val held = pictures()
            assertTrue("$name: made as the finger is down: ${standing.size}, ${held.size}", held.size >= standing.size + 2)
            repeat(40) { i -> frame(); assertTrue("$name: held, frame $i", pictures().containsAll(held)) }
            var n = 0; var first = true
            move(0f, 160f, 16) {
                val now = pictures()
                assertTrue("$name: none made as it goes, step ${n++}, ${open()}: ${(now - held).map { called[it] }}", held.containsAll(now))
                if (open() < 1f && first) { first = false; assertTrue("$name: and none let go of", now.containsAll(held)) }
            }
            frame(1)
            assertTrue("$name: it is pulled: ${open()}", open() in 0.5f..0.98f)
            assertTrue("$name: ${(pictures() - held).size}", held.containsAll(pictures()))
            // (back up, and let go)
            move(0f, -150f, 20); up(); settle(1500); rests()
            assertEquals("$name: back", 1f, open(), 0f)
            assertEquals("$name: let go of", standing.size, pictures().size)
        }
    }

    private fun taps() {
        val standing = pictures().size
        down(195f to 300f); frame(4); assertTrue(motion.pictured); up()
        frame(60); assertFalse("a tap lets go of them", motion.pictured)
        settle(1500)
        // (whatever the tap opened goes back)
        motion.run(motion.lyrics, 0f); motion.run(motion.sheet, 0f); settle(1500); rests()
        assertEquals(1f, open(), 0f); assertEquals(standing, pictures().size)
    }

    private fun others() {
        // the seek bar's own pull
        val times = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { Regex("-?\\d+:\\d\\d").matches(it.text) } == true }.map { it.boundsInRoot }
        assertTrue("the times under the bar", times.isNotEmpty())
        val bar = 195f to times.maxOf { it.top } / dd - 10f
        down(bar); frame(3); assertTrue(motion.pictured)
        move(60f, 0f, 10); frame(2)
        assertFalse("a seek lets go of them", motion.pictured); assertEquals(1f, open(), 0f)
        up(); settle(600)
        // a pull up is the song info's
        down(195f to 500f); frame(3); move(0f, -90f, 10); frame(2)
        assertTrue("${motion.sheet.value}", motion.sheet.value > 0f); assertFalse("the panel's way has none of them", motion.pictured)
        taken(); motion.run(motion.sheet, 0f); settle(1500)
        // with the lyrics open no pull down is the player's
        motion.run(motion.lyrics, 1f); settle(1500)
        down(195f to 400f); frame(3); assertFalse(motion.pictured); taken()
        motion.run(motion.lyrics, 0f); settle(1500)
    }

    /** Pulled down before all rests after the opening: the pages under it are made at the touch too. */
    private fun atOnce() {
        motion.run(motion.open, 0f); settle(1500); assertEquals(0f, open(), 0f)
        press(Dock.drawn!!.mini!!.let { it.cx to it.cy }); var n = 0
        while (open() < 1f && n++ < 200) frame()
        frame(2); assertFalse("not yet", motion.pagesKept)
        down(195f to 300f); frame(3); look(window); val held = pictures()
        assertTrue(motion.pagesKept)
        move(0f, 160f, 16) { assertTrue("${open()}", held.containsAll(pictures())) }
        assertTrue("${open()}", open() < 0.98f)
        up(); settle(1500); assertFalse(motion.pictured)
    }

    private fun leftOut() {
        try { Without.set(Without.AHEAD, true); down(195f to 300f); frame(4); assertFalse(motion.pictured); taken(); settle(300) }
        finally { Without.set(Without.AHEAD, false) }
    }
}
