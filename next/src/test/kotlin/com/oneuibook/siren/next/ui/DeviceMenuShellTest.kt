package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.link.OldSirens
import com.oneuibook.siren.next.state.OutputDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The list of devices in the whole app (docs/DEVICE_LIST_PLAN.md; user 12-26 on its picture: "ㅇㅇ 그쪽 정리"): one row for a device, no
 * heading that looks like one, words that are not to be pressed. Pictures in build/outputs/ui-screens/devices_<name>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xhdpi")
class DeviceMenuShellTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    @Before fun fresh() { Frames.fresh(); Frames.alone() }

    private fun string(id: Int) = act.getString(id)
    private fun keep(name: String) = File(File("build/outputs/ui-screens").apply { mkdirs() }, "devices_$name.png").outputStream().use { shot().compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** The player open, and its list of devices with Spotify's [connect] in it. */
    private fun open(connect: String, before: () -> Unit = {}) {
        boot(411f, 891f)
        device("phone", 891f, 411f)
        app.browse.app.setTheme("dark")
        f.ok("/me/player/devices", """{"devices":[$connect]}""")
        before()
        at(open = 1f)
    }
    private fun list(label: String) {
        val st = lay().strip
        assertNotNull("\"$label\" on the player: ${allTexts()}", textIn(label, st))
        // (the button at the strip's end, as SmallMotionMenuTest presses it)
        tap(st.r - 28f, st.cy)
        settle(1000)
        assertNotNull("the list is open, pressed ${st.r - 28f}, ${st.cy} in $st, the name at ${textAt(label)}: ${allTexts()}", textAt(string(R.string.output_find_bt)))
    }

    /** The list's rows, as the same button makes them again. */
    private fun rows(): List<MenuEntry> {
        val host = MenuHost()
        com.oneuibook.siren.next.PlayerMenus(app, act, host, {}, {}).output()
        settle(300)
        return (host.shown as MenuHost.Pop).entries
    }

    @Test fun aPcIsOneRowCheckedWhileItPlays() {
        open("""{"id":"pcweb","name":"Siren PC (6167)","type":"Computer","is_active":false},{"id":"pchifi","name":"Siren PC (6167)","type":"Speaker","is_active":true},
            {"id":"lap","name":"MY-LAPTOP","type":"Computer","is_active":false}""") {
            val others = OldSirens(app)
            others.device("foldfold01", "Z Fold6", "FOLDABLE")
            others.device("0000pcpc1", "거실PC", "PC", connect = "Siren PC (6167)")
            app.store.update { it.copy(output = OutputDevice("pchifi", "Siren PC (6167)", OutputDevice.Kind.CONNECT, "Speaker")) }
        }
        // (the player says where the sound is by the same name, the line under the bar too: user 12-27 "저 상태에서는 기기 표시 이상하네", on the
        // player with its lyrics open)
        fun said() = nodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        fun oneName(where: String) {
            assertTrue("$where: ${said()}", said().none { "Siren PC" in it })
            assertTrue("$where: ${said()}", said().any { act.getString(R.string.quality_remote, "거실PC") in it })
        }
        oneName("the player")
        at(open = 1f, lyrics = 1f)
        assertTrue("the line under the bar: ${said()}", said().any { it.startsWith("거실PC") })
        oneName("the lyrics")
        keep("lyrics")
        at(open = 1f)
        list("거실PC")
        keep("one_row")
        val rows = rows()
        assertEquals(listOf(string(R.string.this_phone) to false, "Z Fold6" to false, "거실PC" to true, "MY-LAPTOP" to false), rows.filter { it.checkable }.map { it.title to it.checked })
        assertEquals(listOf(Glyph.DEVICE_FOLDABLE, Glyph.DEVICE_PC, Glyph.DEVICE_PC), rows.filter { it.checkable }.drop(1).map { it.glyph })
        assertTrue("${rows.map { it.title }}", rows.none { it.title == string(R.string.link_title) || "Siren PC" in it.title })
        assertNull(textAt(string(R.string.link_title)))
    }

    /** User 01-02 "재생상태 동기화 안되는거": what plays moves by itself to the Siren that began last, also while the list stands open. */
    @Test fun theOpenListGoesWithWhatPlays() {
        lateinit var others: OldSirens
        open("") {
            others = OldSirens(app)
            others.device("tabtab001", "내 태블릿", "TABLET")
            app.store.update { it.copy(output = OutputDevice.THIS_PHONE) }
        }
        val host = MenuHost()
        com.oneuibook.siren.next.PlayerMenus(app, act, host, {}, {}).output()
        settle(300)
        fun checked() = (host.shown as MenuHost.Pop).entries.filter { it.checkable }.map { it.title to it.checked }
        assertEquals(listOf(string(R.string.this_phone) to true, "내 태블릿" to false), checked())
        val opened = host.key
        app.store.update { it.copy(output = OutputDevice("tabtab001", "내 태블릿", OutputDevice.Kind.SIREN, "TABLET")) }
        settle(300)
        assertEquals(listOf(string(R.string.this_phone) to false, "내 태블릿" to true), checked())
        others.device("foldfold01", "Z Fold6", "FOLDABLE")
        settle(300)
        assertTrue("${checked()}", checked().any { it.first == "Z Fold6" })
        assertEquals("no new opening", opened, host.key)
        // (closed, it is over)
        val last = checked()
        host.dismiss()
        app.store.update { it.copy(output = OutputDevice.THIS_PHONE) }
        settle(300)
        assertEquals(last, checked())
    }

    @Test fun whatIsSaidInTheListIsNoRowToPress() {
        open("") { app.store.update { it.copy(output = OutputDevice.THIS_PHONE) } }
        list(string(R.string.this_phone))
        keep("none")
        val said = string(R.string.output_no_devices)
        assertEquals(MenuEntry.Kind.NOTE, rows().single { it.title == said }.kind)
        val at = textAt(said)
        assertNotNull(allTexts(), at)
        tap(at!!.first, at.second)
        settle(600)
        assertNotNull("still open: ${allTexts()}", textAt(said))
        // (a row does close it)
        val (x, y) = textAt(string(R.string.this_phone))!!
        tap(x, y)
        settle(600)
        assertNull(allTexts(), textAt(said))
        // (docs/FULL_SPEC_PLAN.md F1: a menu's frames have a name in the record)
        val moves = com.oneuibook.siren.next.ci.FrameStats.movesLine()
        assertTrue(moves, "  menu open x1: " in moves && "  menu close x1: " in moves)
    }
}
