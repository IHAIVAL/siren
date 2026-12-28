package com.oneuibook.siren.next.ui

import android.view.View
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.layout.positionInRoot
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Tab
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** CI ONLY: what takes the touch on the tablet's column. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionZzWhyTest : TabletRig() {
    private fun kids(n: LayoutInfo): List<LayoutInfo> = (n.javaClass.methods.first { it.name.startsWith("getZSortedChildren") }.invoke(n).let { v ->
        val size = v.javaClass.methods.first { it.name == "getSize" }.invoke(v) as Int
        val get = v.javaClass.fields.firstOrNull { it.name == "content" }?.get(v) as? Array<*> ?: v.javaClass.getDeclaredField("content").let { it.isAccessible = true; it.get(v) as Array<*> }
        (0 until size).map { get[it] as LayoutInfo } })
    private fun dump(x: Float, y: Float): String {
        val r = root(act.window.decorView)!!
        val top = (r as View).javaClass.methods.first { it.name == "getRoot" }.invoke(r) as LayoutInfo
        val out = StringBuilder()
        fun walk(n: LayoutInfo, depth: Int) {
            val mods = n.getModifierInfo()
            for (i in mods) {
                val nm = i.modifier.javaClass.name.substringAfterLast('.')
                if (!nm.contains("Pointer") && !nm.contains("Click") && !nm.contains("Drag") && !nm.contains("Scroll") && !nm.contains("Toggle")) continue
                val c = i.coordinates; if (!c.isAttached) continue
                val p = c.positionInRoot(); if (x < p.x || y < p.y || x > p.x + c.size.width || y > p.y + c.size.height) continue
                out.append("$depth ${if (n.isPlaced) "" else "UNPLACED "}$nm ${p.x.toInt()},${p.y.toInt()} ${c.size.width}x${c.size.height}; ")
            }
            kids(n).forEach { walk(it, depth + 1) }
        }
        walk(top, 0)
        return out.toString()
    }
    @Test fun why() {
        val said = StringBuilder()
        tablet(); at(0f)
        fun tries(what: String) {
            val n = row(TAG_COLUMN_PLACE, str(NavTabs.label(NavTabs.EXPLORE, m.mode))); val b = box(n)
            said.append("\n[$what open ${motion.open.value} box $b col ${column()} kind ${kind()}]")
            m.select(Tab.HOME); settle(400); tapOn(n); said.append(" tab=${m.tab}")
            m.select(Tab.HOME); settle(400)
        }
        tries("first"); val d1 = runCatching { dump(132f, box(row(TAG_COLUMN_PLACE, str(NavTabs.label(NavTabs.EXPLORE, m.mode)))).cy) }.getOrElse { it.toString() }
        tries("second"); at(1f); tries("open"); at(0f); tries("again")
        resize(876f, 1400f); resize(1400f, 876f); at(0f); tries("after a turn")
        fail(said.toString() + "\n" + d1)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w960dp-h960dp-night-mdpi")
class CiderMotionZzWhyBarTest : TabletRig() {
    @Test fun why() {
        boot(873f, 750f); device("fold", 873f, 750f); com.oneuibook.siren.next.settings.Ground.set(m.prefs, com.oneuibook.siren.next.settings.Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.HOME); settle(900); at(0f)
        val b = boxes(PlayBar.TAG).single(); val corner = com.oneuibook.siren.next.layout.Box(0f, 0f, 20f, 20f)
        down(180f to b.cy); frame(2); move(0f, -70f, 8); repeat(80) { frame(); look(corner) }
        val t = tagged(PlayBar.TAG).single()
        fun s(n: androidx.compose.ui.semantics.SemanticsNode, d: Int): String = "\n$d ${n.layoutInfo.isPlaced} ${box(n)} ${n.config.toList().take(6).joinToString { it.key.name + "=" + it.value.toString().take(40) }}" + (if (d < 3) n.children.joinToString("") { s(it, d + 1) } else "")
        fail("open ${motion.open.value} col ${column()} " + s(t, 0))
    }
}
