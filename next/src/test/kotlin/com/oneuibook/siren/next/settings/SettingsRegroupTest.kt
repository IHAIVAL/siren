package com.oneuibook.siren.next.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.layout.StripShow
import com.oneuibook.siren.next.layout.PcView
import com.oneuibook.siren.next.layout.WindowSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 3.7.0 settings regroup (docs/SETTINGS_REGROUP_PLAN.md, user's card 12-20 20:06 KST "첫 화면에 묶음으로"; user 19:39 KST
 * "플래토나 재생중 이런건 다 화면 꾸미기로", 19:41 KST "플래토, 음량바, 재생중 바같은거 선택할때 미리보기 추가"): every row
 * that moved is on one page only, the one the plan names; the moved switches write the keys they always did; the
 * 플레이어 화면 page's preview changes with its switches, stays put while the list scrolls, is gone while the player is
 * beside the pages, and puts nothing of its own in the semantics tree.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsRegroupTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    // (the preview's wave reads the time every frame: frames only as the test clock moves, ui/Frames)
    @org.junit.Before fun pace() {
        com.oneuibook.siren.next.ui.Frames.pace()
        com.oneuibook.siren.next.ui.Frames.fresh()
    }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    private class Shown(val act: ComponentActivity) {
        private fun r(v: View): RootForTest? = if (v is RootForTest) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { r(v.getChildAt(it)) } else null
        fun settle() = repeat(20) { Thread.sleep(5); com.oneuibook.siren.next.ui.Frames.run(48); r(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes(): List<SemanticsNode> = all(r(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        /** What TalkBack is given: the merged tree. */
        fun merged(): List<SemanticsNode> = all(r(act.window.decorView)!!.semanticsOwner.rootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun tap(text: String) {
            fun has(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || n.children.any { has(it) }
            val row = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && has(it) }.minByOrNull { all(it).size }
            if (row != null) { row.config[SemanticsActions.OnClick].action!!.invoke(); settle(); return }
            // (a switch's row: its switch takes the finger, on the title's line)
            fun titleNode() = nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } } ?: error("no \"$text\": ${texts()}")
            // (brought to the middle of the page first: a row out of view has no place on the screen)
            val h = act.window.decorView.height
            nodes().firstOrNull { it.config.getOrNull(SemanticsActions.ScrollBy) != null }?.let { list ->
                list.config[SemanticsActions.ScrollBy].action!!.invoke(0f, titleNode().positionInRoot.y - h / 2f); settle()
            }
            val title = titleNode().boundsInWindow
            val sw = nodes().filter { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }
                .minByOrNull { kotlin.math.abs(it.boundsInWindow.center.y - title.center.y) } ?: error("no switch for \"$text\": ${texts()}")
            val c = sw.boundsInWindow.center
            val t0 = android.os.SystemClock.uptimeMillis()
            val v = act.window.decorView
            v.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, c.x, c.y, 0))
            settle()
            v.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 60, android.view.MotionEvent.ACTION_UP, c.x, c.y, 0))
            settle()
        }
        fun boxOf(text: String) = nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }.let { androidx.compose.ui.geometry.Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    }

    /** Where the tests set [Looks] (its values are set through prefs only). */
    private val scratch by lazy { org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("regroup_scratch", android.content.Context.MODE_PRIVATE) }
    private fun look(key: String, on: Boolean) = Looks.set(scratch, key, on)

    /** Remembers the [Looks] values a test changes and puts them back. */
    private inline fun keepingLooks(block: () -> Unit) {
        val was = listOf(Looks.PLATEAU_FACE to Looks.plateauFace, Looks.PLATEAU_GLOW to Looks.plateauGlow, Looks.WAVE to Looks.wave,
            Looks.VOLUME_BAR to Looks.volumeBar, Looks.SHOW_TOTAL to Looks.showTotal, Looks.RAINBOW to Looks.rainbow, Looks.TITLES_BELOW to Looks.titlesBelow)
        val strip = Looks.strip
        try { block() } finally {
            for ((k, v) in was) look(k, v)
            Looks.setStrip(scratch, strip)
        }
    }

    @Test fun everyMovedRowIsOnTheOnePageThePlanNames() {
        val f = Fixtures("regroup_rows")
        val m = f.model
        var page by mutableStateOf("appearance")
        val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
        act.setContent { SettingsPage(m, actions, page, androidx.compose.foundation.layout.PaddingValues()) }
        val s = Shown(act)
        val pages = listOf("appearance", "look_player", "look_cover", "look_home", "playback", "sound", "general")
        val on = HashMap<String, List<String>>()
        keepingLooks {
            // (the glow's row shows only with the face on)
            look(Looks.PLATEAU_FACE, true)
            for (p in pages) { page = p; s.settle(); on[p] = s.texts() }
        }
        fun t(id: Int) = act.getString(id)
        val want = linkedMapOf(
            "appearance" to listOf(R.string.set_theme, R.string.set_accent, R.string.ground, R.string.ground_strength),
            "look_player" to listOf(R.string.set_look_plateau, R.string.plateau_face, R.string.plateau_glow, R.string.seek_wave, R.string.volume_bar,
                R.string.show_total, R.string.badge_rainbow, R.string.now_strip, R.string.now_strip_auto, R.string.cover_look, R.string.cover_look_lp, R.string.art_change,
                R.string.set_unfold_player, R.string.unfold_split, R.string.panel_expand),
            "look_cover" to listOf(R.string.canvas_setting, R.string.apple_motion, R.string.motion_over_canvas, R.string.canvas_pos, R.string.canvas_ambient),
            "look_home" to listOf(R.string.home_edit_hint, R.string.home_order_reset, R.string.home_recap,
                R.string.shelf_titles_below, R.string.artist_apple_look),
            "playback" to listOf(R.string.scrobble, R.string.grp_listening, R.string.open_spotify_app),
            "general" to listOf(R.string.merge_discs),
        )
        val wrong = ArrayList<String>()
        for ((p, ids) in want) for (id in ids) {
            val where = pages.filter { t(id) in on[it]!! }
            if (where != listOf(p)) wrong += "\"${t(id)}\" on $where, want [$p]"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        // (소리 has no rainbow any more; the equalizer's row, where the phone has one, is not on 플레이어 화면)
        assertTrue(t(R.string.badge_rainbow) !in on["sound"]!!)
        assertTrue(t(R.string.eq_title) !in on["look_player"]!!)
        // (taken down whole: a composition left running keeps asking for frames in the next test)
        ctl.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    @Test fun theMovedSwitchesWriteTheKeysTheyAlwaysDid() {
        assertEquals("plateau_face", Looks.PLATEAU_FACE)
        assertEquals("plateau_glow", Looks.PLATEAU_GLOW)
        assertEquals("seek_wave", Looks.WAVE)
        assertEquals("player_volume", Looks.VOLUME_BAR)
        assertEquals("show_total", Looks.SHOW_TOTAL)
        assertEquals("badge_rainbow", Looks.RAINBOW)
        assertEquals("now_strip", Looks.STRIP)
        assertEquals("shelf_titles_below", Looks.TITLES_BELOW)
        val f = Fixtures("regroup_keys")
        val m = f.model
        var page by mutableStateOf("look_player")
        val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
        act.setContent { SettingsPage(m, actions, page, androidx.compose.foundation.layout.PaddingValues()) }
        val s = Shown(act)
        keepingLooks {
            look(Looks.PLATEAU_FACE, false); look(Looks.VOLUME_BAR, false); look(Looks.RAINBOW, true); look(Looks.TITLES_BELOW, true)
            s.settle()
            s.tap(act.getString(R.string.volume_bar))
            assertEquals(true, f.prefs.getBoolean("player_volume", false))
            s.tap(act.getString(R.string.badge_rainbow))
            assertEquals(false, f.prefs.getBoolean("badge_rainbow", true))
            s.tap(act.getString(R.string.plateau_face))
            assertEquals(true, f.prefs.getBoolean("plateau_face", false))
            s.tap(act.getString(R.string.now_strip_off))
            assertEquals(StripShow.OFF, Looks.strip)
            page = "look_home"; s.settle()
            s.tap(act.getString(R.string.shelf_titles_below))
            assertEquals(false, f.prefs.getBoolean("shelf_titles_below", true))
            page = "general"; s.settle()
            s.tap(act.getString(R.string.merge_discs))
            assertEquals(false, f.prefs.getBoolean("merge_discs", true))
        }
        // (taken down whole: a composition left running keeps asking for frames in the next test)
        ctl.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /** User 12-22: 정보's switch for the new version's notification, under the automatic check's and gone with it. */
    @Test fun theUpdateNoticeSwitchFollowsTheAutomaticCheck() {
        val f = Fixtures("upd_notice")
        val nm = org.robolectric.RuntimeEnvironment.getApplication().getSystemService(android.app.NotificationManager::class.java)
        org.robolectric.Shadows.shadowOf(nm).setNotificationsEnabled(false)
        val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
        act.setContent { SettingsPage(f.model, actions, "about", androidx.compose.foundation.layout.PaddingValues()) }
        val s = Shown(act)
        val notify = act.getString(R.string.upd_notify); val off = act.getString(R.string.upd_notify_off)
        s.settle()
        assertTrue("on at first, and the phone's own switch named: ${s.texts()}", notify in s.texts() && off in s.texts())
        s.tap(notify)
        assertEquals(false, f.prefs.getBoolean(UpdateNotice.PREF, true))
        assertTrue("nothing to turn on in the phone's settings then: ${s.texts()}", off !in s.texts())
        s.tap(act.getString(R.string.upd_auto))
        assertEquals(false, f.prefs.getBoolean(Updater.PREF_AUTO, true))
        assertTrue("no check, no notification: ${s.texts()}", notify !in s.texts())
        ctl.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    private fun shot(v: View, name: String): Bitmap {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val dir = File("build/outputs/ui-screens").apply { mkdirs() }
        File(dir, "regroup_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }

    private fun differ(a: Bitmap, b: Bitmap): Int {
        var n = 0
        for (y in 0 until a.height step 2) for (x in 0 until a.width step 2) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }

    @Test fun thePreviewChangesWithTheSwitchesAndSaysNothingOfItsOwn() {
        val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
        val win = WindowSpec(411f, 891f)
        act.setContent {
            CompositionLocalProvider(LocalPreviewHost provides PreviewHost(win, beside = false)) {
                Box(Modifier.size(411.dp, 320.dp)) { PlayerPreview(Modifier.size(411.dp, 320.dp)) }
            }
        }
        val s = Shown(act)
        val v = act.window.decorView
        keepingLooks {
            // (the wave held flat: it moves with the clock, and the pictures are compared)
            look(Looks.WAVE, false)
            look(Looks.PLATEAU_FACE, false); look(Looks.VOLUME_BAR, false); Looks.setStrip(scratch, StripShow.ON); look(Looks.PLATEAU_GLOW, true)
            // (no song: the sample cover, whole before the pictures are compared)
            val app = org.robolectric.RuntimeEnvironment.getApplication() as com.oneuibook.siren.next.SirenApp
            val until = System.currentTimeMillis() + 20_000
            do s.settle() while (app.art.ready.value.values.none { it.whole } && System.currentTimeMillis() < until)
            // (its background is made off the main thread and comes a moment later: until the picture has stood still)
            var last = shot(v, "base"); var same = 0
            while (same < 5 && System.currentTimeMillis() < until) {
                Thread.sleep(50); s.settle()
                val now = shot(v, "base")
                same = if (differ(last, now) == 0) same + 1 else 0
                last = now
            }
            val base = shot(v, "base")
            Looks.setStrip(scratch, StripShow.OFF); s.settle()
            val noStrip = shot(v, "strip_off")
            assertTrue("the 재생 중 strip turned off changes the picture", differ(base, noStrip) > 200)
            Looks.setStrip(scratch, StripShow.ON); look(Looks.PLATEAU_FACE, true); s.settle()
            val face = shot(v, "face_on")
            assertTrue("the plateau's face turned on changes the picture", differ(base, face) > 200)
            look(Looks.PLATEAU_GLOW, false); s.settle()
            val plain = shot(v, "glow_off")
            assertTrue("the face's glow turned off changes the picture", differ(face, plain) > 50)
            look(Looks.PLATEAU_FACE, false); look(Looks.VOLUME_BAR, true); s.settle()
            val vol = shot(v, "volume_on")
            assertTrue("the volume bar turned on changes the picture", differ(base, vol) > 200)
            look(Looks.VOLUME_BAR, false); s.settle()
            assertEquals("and back as it was", 0, differ(base, shot(v, "back")))
            // (nothing inside it is a node of its own to TalkBack: no plateau tag, no button, no words. The unmerged tree still
            // has the parts' own; the preview is on its own page, where no player is composed beside it)
            val inside = s.merged().filter { n -> n.config.getOrNull(SemanticsProperties.TestTag) != null || n.config.getOrNull(SemanticsActions.OnClick) != null
                || n.config.getOrNull(SemanticsProperties.Text) != null || n.config.getOrNull(SemanticsProperties.ContentDescription) != null }
                .map { it.config.getOrNull(SemanticsProperties.TestTag) ?: it.config.toString() }
            assertEquals(listOf(TAG_PLAYER_PREVIEW), inside)
        }
        // (taken down whole: a composition left running keeps asking for frames in the next test)
        ctl.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    @Test fun thePreviewStaysPutWhileTheListScrollsAndIsGoneWithThePlayerBeside() {
        val f = Fixtures("regroup_pin")
        val m = f.model
        var beside by mutableStateOf(false)
        val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
        act.setContent {
            CompositionLocalProvider(LocalPreviewHost provides PreviewHost(WindowSpec(411f, 891f), beside)) {
                SettingsPage(m, actions, "look_player", androidx.compose.foundation.layout.PaddingValues())
            }
        }
        val s = Shown(act)
        fun preview() = s.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PLAYER_PREVIEW }
        fun row(id: Int) = s.nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == act.getString(id) } }
        s.settle()
        val p0 = preview()!!.boundsInRoot
        val dp = act.resources.displayMetrics.density
        assertEquals("as tall as the page's band", PlayerPreviewSize.band(411f, 891f), p0.height / dp, 1f)
        val r0 = row(R.string.panel_expand).positionInRoot
        assertTrue("the list starts under the preview", row(R.string.plateau_face).boundsInRoot.top >= p0.bottom - 1f)
        val list = s.nodes().first { it.config.getOrNull(SemanticsActions.ScrollBy) != null }
        list.config[SemanticsActions.ScrollBy].action!!.invoke(0f, 600f)
        s.settle()
        assertNotEquals("the list moved", r0.y, row(R.string.panel_expand).positionInRoot.y, 1f)
        assertEquals("the preview did not", p0, preview()!!.boundsInRoot)
        beside = true; s.settle()
        assertEquals("none while the player is beside the pages", null, preview())
        // (taken down whole: a composition left running keeps asking for frames in the next test)
        ctl.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /** User 2027-01-02 "cider처럼 pc보기를 끄기 오토 강제로": three choices in the place of the foldables' switch, where a window can have it, however it is held. */
    @Test fun pcViewIsThreeChoicesOnTheBarsPage() {
        val f = Fixtures("regroup_fold")
        val win = androidx.compose.runtime.mutableStateOf(WindowSpec(873f, 750f))
        pcView(f.model.prefs, null)
        val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
        try {
            act.setContent { CompositionLocalProvider(LocalPreviewHost provides PreviewHost(win.value, false)) { SettingsPage(f.model, actions, "navbar", androidx.compose.foundation.layout.PaddingValues()) } }
            val s = Shown(act); s.settle()
            val name = act.getString(R.string.pc_view)
            assertTrue(name in s.texts()); assertTrue(act.getString(R.string.pc_view_note) in s.texts())
            fun now() = Looks.pcView(win.value.displayLong, win.value.displayShort)
            assertEquals("a foldable whose switch was off", PcView.OFF, now())
            for ((pick, view) in listOf(R.string.pc_view_always to PcView.ALWAYS, R.string.pc_view_auto to PcView.AUTO, R.string.pc_view_off to PcView.OFF)) {
                s.tap(act.getString(pick)); assertEquals("at once", view, now()); assertEquals("and kept", view.key, f.model.prefs.getString(Looks.PC_VIEW, null))
            }
            for ((w, there) in listOf(WindowSpec(704f, 933f) to true, WindowSpec(1244f, 779f) to true, WindowSpec(411f, 891f) to false, WindowSpec(905f, 369f) to false, WindowSpec(751f, 475f) to false)) {
                win.value = w; s.settle(); assertEquals("${w.w} x ${w.h}", there, name in s.texts())
            }
        } finally {
            pcView(f.model.prefs, null)
            ctl.pause().stop().destroy(); ShadowLooper.idleMainLooper()
        }
    }

    /** It is one row ("한줄에 토글로 합치기"): its three stand beside the name; under it, all across, where there is no room for them (a narrow window, large letters). */
    @Test fun aRowThatPicksHasItsChoicesBesideItsNameOrUnderIt() {
        for ((w, scale, aside) in listOf(Triple(668f, 1f, true), Triple(668f, 1.6f, true), Triple(324f, 1f, false), Triple(324f, 1.6f, false), Triple(324f, 2f, false))) {
            val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
            try {
                act.setContent { val d = androidx.compose.ui.platform.LocalDensity.current
                    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, scale)) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.requiredWidth(w.dp)) {
                        PickRow(com.oneuibook.siren.next.browse.BIcon.COLUMN, act.getString(R.string.pc_view), act.getString(R.string.pc_view_note), listOf(R.string.pc_view_off, R.string.pc_view_auto, R.string.pc_view_always), 1) { } } } }
                val s = Shown(act); s.settle(); val what = "$w, $scale"
                val name = s.boxOf(act.getString(R.string.pc_view)); val note = s.boxOf(act.getString(R.string.pc_view_note)); val three = listOf(R.string.pc_view_off, R.string.pc_view_auto, R.string.pc_view_always).map { s.boxOf(act.getString(it)) }
                assertEquals("$what: one line $three", 1, three.map { Math.round(it.center.y) }.toSet().size)
                for ((a, b) in three.zipWithNext()) assertTrue("$what: $a $b", a.right < b.left)
                if (aside) assertTrue("$what: beside $name $note $three", three[0].left > maxOf(name.right, note.right) && three[0].center.y in name.top..note.bottom)
                else assertTrue("$what: under $note $three", three[0].top > note.bottom)
            } finally { ctl.pause().stop().destroy(); ShadowLooper.idleMainLooper() }
        }
    }

    /** The update changes nobody's screen: whoever had the foldables' switch on has 자동, who had it off or never saw it what their screen had; a new user has 자동. */
    @Test fun whatAUserHadGoesOnInPcView() {
        val p = Fixtures("regroup_fold").model.prefs; val fold = 872.7f to 749.9f; val tablet = 1244f to 779f
        fun on(d: Pair<Float, Float>) = Looks.pcView(d.first, d.second)
        try {
            pcView(p, null); assertEquals(PcView.OFF, on(fold)); assertEquals(PcView.AUTO, on(tablet))
            p.edit().putBoolean(Looks.FOLD_COLUMN, false).commit(); Looks.load(p); assertEquals(PcView.OFF, on(fold)); assertEquals(PcView.AUTO, on(tablet))
            p.edit().putBoolean(Looks.FOLD_COLUMN, true).commit(); Looks.load(p); assertEquals(PcView.AUTO, on(fold)); assertEquals(PcView.AUTO, on(tablet))
            // (chosen once, the old switch says nothing more)
            Looks.setPcView(p, PcView.OFF); Looks.load(p); assertEquals(PcView.OFF, on(fold)); assertEquals(PcView.OFF, on(tablet)); assertFalse(p.contains(Looks.FOLD_COLUMN))
            // (the very first start, and a later one)
            pcView(p, null); p.edit().putString(News.PREF_SEEN, "3.15").commit(); Tour.firstStart(p); assertEquals("had the app before", PcView.OFF, on(fold))
            p.edit().remove(News.PREF_SEEN).commit(); Tour.firstStart(p); assertEquals(PcView.AUTO, on(fold))
            // (a phone's backup has it)
            assertTrue(SettingsBackup.allowed(Looks.PC_VIEW, PcView.AUTO.key))
        } finally { p.edit().remove(News.PREF_SEEN).commit(); pcView(p, null) }
    }
}
