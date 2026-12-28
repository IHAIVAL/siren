package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE
import com.oneuibook.siren.next.desktop.shell.WholeSpot
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.settings.Looks
import java.awt.EventQueue
import kotlin.math.abs
import org.jetbrains.skia.Bitmap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The big covers as a record or a framed print (look/CoverLook), in the panel and over the whole window; the phone's are CoverLookTest's. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcCoverLookTest : PcWindowRig() {
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun str(id: Int) = app.getString(id)
    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { check(System.nanoTime() < end) { what }; shot("look_wait", 0.1f) }
    }
    private fun wear(look: CoverLook) = ui { Looks.setCoverLook(app.prefs, look) }
    @After fun full() { Looks.setCoverLook(app.prefs, CoverLook.FULL); Looks.set(app.prefs, Looks.COVER_SPIN, true) }

    private fun play() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        ui { app.voices.onNoOutput = {}; app.play.playLocal(l, 0, l[0].albumKey, "Harbour"); app.shell.open(PanelTab.NOW) }
        until("no cover") { app.store.value.track?.id?.let { it in app.art.ready.value } == true }
        shot("look_before", 1.5f)
    }

    /** The cover in the panel, or over the whole window. */
    private fun cover(whole: Boolean): Rect {
        if (whole) return find(TAG_WHOLE).let { w -> WholeSpot(w.width, w.height, app.shell.wholeTab != null).print.box.let { Rect(it.l, it.t, it.r, it.b).translate(w.topLeft) } }
        val p = find(TAG_PANEL)
        return findAll(words = str(R.string.pc_whole)).first { p.contains(it.center) && it.width > 100f && abs(it.width - it.height) < 2f }
    }
    /** Where the full cover stands: over the whole window it is larger than a record there. */
    private fun fullCover(whole: Boolean): Rect =
        if (!whole) cover(false) else find(TAG_WHOLE).let { w -> WholeSpot(w.width, w.height, app.shell.wholeTab != null).square.box.let { Rect(it.l, it.t, it.r, it.b).translate(w.topLeft) } }
    private fun Bitmap.at(r: Rect, x: Float, y: Float) = getColor((r.left + r.width * x).toInt(), (r.top + r.height * y).toInt())
    private fun apart(a: Int, b: Int) = (0..16 step 8).maxOf { abs((a shr it and 255) - (b shr it and 255)) }
    private fun grey(c: Int) = (c shr 16 and 255).let { r -> maxOf(abs(r - (c shr 8 and 255)), abs(r - (c and 255))) }

    @Test fun `in the panel and over the whole window, and the bar's cover as it was`() {
        play()
        for (whole in listOf(false, true)) {
            ui { app.shell.whole(whole) }
            val full = shot("look_full_$whole", 1.5f)
            val c = cover(whole)
            val f = fullCover(whole)
            wear(CoverLook.LP)
            val lp = shot("look_lp_$whole", 1.5f)
            // (beside the lyrics the full cover's last stretch is melted: its right corners are looked at before that, and over the card)
            val (r, b) = if (whole) 0.72f to 0.8f else 0.98f to 0.98f
            for ((x, y) in listOf(0.02f to 0.02f, r to 0.02f, 0.02f to 0.98f, r to b)) assertTrue("no cover at $x, $y, whole $whole", apart(full.at(f, x, y), lp.at(f, x, y)) > 12)
            // (between the label and the edge of a record 0.94 of the place wide, as in the picture it was picked by)
            for ((x, y) in listOf(0.27f, 0.45f).flatMap { listOf(0.5f + it to 0.5f, 0.5f - it to 0.5f, 0.5f to 0.5f + it, 0.5f to 0.5f - it) }) lp.at(c, x, y).let { p -> assertTrue("black at $x, $y: ${Integer.toHexString(p)}", (p shr 16 and 255) < 90 && grey(p) < 9) }
            assertTrue("the cover in its middle: ${Integer.toHexString(lp.at(c, 0.38f, 0.5f))}", grey(lp.at(c, 0.38f, 0.5f)) > 40 && lp.at(c, 0.5f, 0.45f) and 0xFFFFFF == 0xFFFFFF)
            wear(CoverLook.FRAME)
            val frame = shot("look_frame_$whole", 1.5f)
            // (0.92 of it high, 0.786 wide, the print at 0.055 of that)
            for ((x, y) in listOf(0.129f to 0.5f, 0.871f to 0.5f, 0.5f to 0.5f + 0.786f * 0.55f)) assertTrue("paper at $x, $y: ${Integer.toHexString(frame.at(c, x, y))}", apart(0xF8F6F1, frame.at(c, x, y) and 0xFFFFFF) < 6)
            if (!whole) {
                val bar = find(TAG_BAR)
                val (l, r) = bar.left.toInt() to (bar.left + 76f).toInt()
                val moved = (l until r step 2).sumOf { x -> (bar.top.toInt() until bar.bottom.toInt() step 2).count { y -> apart(full.getColor(x, y), frame.getColor(x, y)) > 2 || apart(full.getColor(x, y), lp.getColor(x, y)) > 2 } }
                assertEquals("the bar's cover", 0, moved)
            }
            wear(CoverLook.FULL)
            val again = shot("look_full_again", 1.5f)
            for (y in listOf(0.02f, 0.3f, 0.6f, 0.98f)) for (x in listOf(0.02f, 0.4f, 0.98f)) assertTrue("the full cover again", apart(full.at(f, x, y), again.at(f, x, y)) < 3)
        }
    }

    @Test fun `the record turns with its song, and only where it is seen`() {
        play()
        val table = app.beat.record
        fun turns(seconds: Float = 0.6f): Boolean { shot("look_turns", 0.2f); val a = table.still(); shot("look_turns", seconds); return table.still() != a }
        assertFalse("the full cover: nothing turns", turns())
        wear(CoverLook.LP)
        assertTrue("in the panel", turns())
        ui { app.shell.whole(true) }
        shot("look_turns", 1f)
        assertTrue("over the whole window", turns())
        ui { app.shell.whole(false); app.shell.open(PanelTab.LYRICS) }
        shot("look_turns", 1f)
        assertEquals(0, app.beat.records)
        assertFalse("nowhere to be seen", turns())
        ui { app.shell.open(PanelTab.NOW) }
        assertTrue("there again", turns())
        // paused it runs out in 1.2 s and stands
        ui { app.play.toggle() }
        shot("look_turns", 2.5f)
        assertFalse("paused", turns())
        val stood = table.still()
        ui { app.play.toggle() }
        shot("look_turns", 0.1f)
        assertTrue("from where it stood", abs(table.still() - stood) < 20f)
        assertTrue(turns())
        app.clipRest.unseen = { "minimized" }
        Thread.sleep(1100); shot("look_turns", 1f)
        assertFalse("the window is minimized", turns())
        app.clipRest.unseen = { null }
        Thread.sleep(600); shot("look_turns", 1f)
        assertTrue(turns())
        ui { Looks.set(app.prefs, Looks.COVER_SPIN, false) }
        shot("look_turns", 0.3f)
        assertFalse("its switch off", turns())
    }

    @Test fun `picked on the settings page, the switch only with a record`() {
        ui { app.browse.open(Route.Settings("appearance")) }
        shot("look_set", 0.8f)
        fun reach(there: () -> Rect?): Rect {
            repeat(60) {
                // (and at rest there: the page still goes on for a moment after the wheel, away from under the press)
                val at = there()?.takeIf { it.top > 90f && it.bottom < 600f }
                if (at != null) { shot("look_wait", 0.1f); if (there() == at) return at else return@repeat }
                mouse(PointerEventType.Move, 800f, 400f); mouse(PointerEventType.Scroll, 800f, 400f, wheel = 1f)
                shot("look_wait", 0.1f)
            }
            throw AssertionError("not on the page")
        }
        fun spin() = findAll(TAG_SWITCH, str(R.string.cover_spin)).firstOrNull()
        reach { findAll(words = str(R.string.cover_look_full)).firstOrNull() }.center.let { click(it.x, it.y) }
        shot("look_set_menu", 0.5f)
        assertEquals("no record, no switch", null, spin())
        press(words = str(R.string.cover_look_lp))
        shot("look_set_lp", 0.5f)
        assertEquals(CoverLook.LP to "lp", Looks.coverLook to app.prefs.getString("cover_look", null))
        reach { spin() }.center.let { click(it.x, it.y) }
        assertFalse(Looks.coverSpin || app.prefs.getBoolean("cover_spin", true))
        reach { findAll(words = str(R.string.cover_look_lp)).firstOrNull() }.center.let { click(it.x, it.y) }
        shot("look_set_menu", 0.5f)
        press(words = str(R.string.cover_look_frame))
        shot("look_set_frame", 0.5f)
        assertEquals(CoverLook.FRAME, Looks.coverLook)
        assertEquals("gone with the record", null, spin())
    }
}
