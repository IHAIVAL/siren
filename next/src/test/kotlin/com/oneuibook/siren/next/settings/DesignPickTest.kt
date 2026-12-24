package com.oneuibook.siren.next.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.LocalPageW
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.StripShow
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.local.LocalArt
import com.oneuibook.siren.next.state.Progress
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The guide's design cards (docs/START_DESIGN_PLAN.md, user 12-23 03:03 KST "앱 시작할때 디자인 컨피규레이션 UI"): a tap
 * saves under the settings' own keys and the settings page shows the same; opening and turning the cards writes nothing;
 * what is saved is what is picked; the picture is the settings' preview, closer, with the sample cover before the first song.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DesignPickTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val scratch by lazy { app.getSharedPreferences("design_scratch", Context.MODE_PRIVATE) }
    private lateinit var ctl: ActivityController<ComponentActivity>
    private val view: View get() = ctl.get().window.decorView
    private lateinit var was: List<Pair<String, Boolean>>
    private lateinit var strip: StripShow

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    @Before fun start() {
        Frames.pace(); Frames.fresh()
        was = listOf(Looks.PLATEAU_FACE to Looks.plateauFace, Looks.PLATEAU_GLOW to Looks.plateauGlow, Looks.WAVE to Looks.wave, Looks.VOLUME_BAR to Looks.volumeBar)
        strip = Looks.strip
        look(face = false, glow = true, wave = true, volume = false)
        ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    }

    @After fun end() {
        for ((k, v) in was) Looks.set(scratch, k, v)
        Looks.setStrip(scratch, strip)
        // (taken down whole: a composition left running keeps asking for frames in the next test)
        ctl.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    private fun look(face: Boolean, glow: Boolean, wave: Boolean, volume: Boolean) {
        Looks.set(scratch, Looks.PLATEAU_FACE, face); Looks.set(scratch, Looks.PLATEAU_GLOW, glow)
        Looks.set(scratch, Looks.WAVE, wave); Looks.set(scratch, Looks.VOLUME_BAR, volume)
    }

    private fun root(v: View): RootForTest? = if (v is RootForTest) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { root(v.getChildAt(it)) } else null
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun settle() = repeat(20) { Thread.sleep(5); Frames.run(48); root(view)?.measureAndLayoutForTest() }
    /** What TalkBack is given. */
    private fun nodes() = all(root(view)!!.semanticsOwner.rootSemanticsNode)
    private fun words(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun texts() = nodes().flatMap { words(it) }
    private fun s(id: Int) = ctl.get().getString(id)
    private fun named(id: Int) = nodes().firstOrNull { s(id) in words(it) && it.config.getOrNull(SemanticsActions.OnClick) != null } ?: error("no \"${s(id)}\": ${texts()}")
    private fun tap(id: Int) { named(id).config[SemanticsActions.OnClick].action!!.invoke(); settle() }
    private fun picked(id: Int) = named(id).config.getOrNull(SemanticsProperties.Selected) == true
    private fun preview() = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PLAYER_PREVIEW }
    private fun turn(id: Int) {
        nodes().first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(s(id)) == true && it.config.getOrNull(SemanticsActions.OnClick) != null }
            .config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    private var page by mutableStateOf("decor")
    private var pageW by mutableStateOf(411f)
    private var host by mutableStateOf(PreviewHost(WindowSpec(411f, 891f), beside = false))
    private fun show(f: Fixtures) {
        ctl.get().setContent {
            CompositionLocalProvider(LocalPreviewHost provides host, LocalPageW provides pageW) { SettingsPage(f.model, actions, page, PaddingValues()) }
        }
        settle()
    }

    /** A finger from [a] by [by] dp. */
    private fun drag(a: Offset, by: Offset) {
        val d = ctl.get().resources.displayMetrics.density
        val t0 = SystemClock.uptimeMillis()
        fun send(what: Int, k: Float) = view.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + (k * 200).toLong(), what, a.x + by.x * d * k, a.y + by.y * d * k, 0))
        send(MotionEvent.ACTION_DOWN, 0f)
        for (i in 1..10) { send(MotionEvent.ACTION_MOVE, i / 10f); Frames.run(16) }
        send(MotionEvent.ACTION_UP, 1f)
        settle()
    }

    /** 3.15.0: back from the page a card's button opened, the tour is on that card; left any other way, it starts at the first. */
    @Test fun theTourComesBackToTheCardItsButtonIsOn() {
        val f = Fixtures("tour_back")
        page = "tour"
        ctl.get().setContent {
            val pages = rememberSaveableStateHolder()
            pages.SaveableStateProvider(page) {
                CompositionLocalProvider(LocalPreviewHost provides host, LocalPageW provides pageW) { SettingsPage(f.model, actions, page, PaddingValues()) }
            }
        }
        settle()
        fun away() { page = "about"; settle(); page = "tour"; settle() }
        repeat(Tour.FULL.shown(ctl.get()).lastIndex) { turn(R.string.tour_next) }
        assertTrue("${texts()}", s(R.string.tour_test_t) in texts())
        turn(R.string.tour_test_open)
        away()
        assertTrue("${texts()}", s(R.string.tour_test_t) in texts())
        away()
        assertTrue("${texts()}", s(Tour.CARDS.first().title) in texts())
    }

    @Test fun whatIsTappedIsSavedAsTheSettingsSaveItAndShownThere() {
        val f = Fixtures("design_tap"); val m = f.model; val p = f.prefs
        show(f)
        // ---- colours
        tap(R.string.theme_light)
        assertEquals("light", p.getString("theme", null)); assertTrue(picked(R.string.theme_light))
        tap(R.string.pick_theme_system)
        assertEquals("system", p.getString("theme", null))
        tap(R.string.theme_dark)
        assertEquals("dark", p.getString("theme", null))
        fun swatch(k: String) = nodes().first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("accent:$k") == true }
        for (k in AppPrefs.KEYS) { swatch(k).config[SemanticsActions.OnClick].action!!.invoke(); assertEquals(k, p.getString("accent_color", null)); assertEquals(k, m.app.accentKey.value) }
        swatch("custom").config[SemanticsActions.OnClick].action!!.invoke(); settle()
        assertTrue("the custom one's sliders are there: ${texts()}", texts().any { it.startsWith("#") })
        // ---- the player
        turn(R.string.tour_next)
        assertTrue(picked(R.string.pick_face_text))
        tap(R.string.pick_face_glass)
        assertEquals(listOf(true, false), listOf(p.getBoolean("plateau_face", false), p.getBoolean("plateau_glow", true)))
        assertTrue(picked(R.string.pick_face_glass))
        tap(R.string.pick_face_glow)
        assertEquals(listOf(true, true), listOf(p.getBoolean("plateau_face", false), p.getBoolean("plateau_glow", false)))
        tap(R.string.seek_wave)
        assertEquals(false, p.getBoolean("seek_wave", true)); assertEquals(false, Looks.wave)
        tap(R.string.pick_volume)
        assertEquals(true, p.getBoolean("player_volume", false)); assertEquals(true, Looks.volumeBar)
        // ---- the bar
        turn(R.string.tour_next)
        assertTrue(picked(R.string.nav_side_right))
        tap(R.string.nav_side_left)
        assertEquals(true, p.getBoolean(NavTabs.PREF_SEARCH_LEFT, false)); assertTrue(m.nav.searchLeft.value)
        tap(R.string.pick_collapse)
        assertEquals(false, p.getBoolean(NavTabs.PREF_COLLAPSE, true)); assertEquals(false, m.nav.collapses.value)
        // ---- the settings' own page shows the same
        page = "look_player"; settle()
        fun switchOf(id: Int): ToggleableState {
            val y = nodes().first { s(id) in words(it) }.boundsInRoot.center.y
            return nodes().filter { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }
                .minByOrNull { kotlin.math.abs(it.boundsInRoot.center.y - y) }!!.config[SemanticsProperties.ToggleableState]
        }
        assertEquals(listOf(ToggleableState.On, ToggleableState.On, ToggleableState.Off, ToggleableState.On),
            listOf(R.string.plateau_face, R.string.plateau_glow, R.string.seek_wave, R.string.volume_bar).map { switchOf(it) })
    }

    @Test fun openingAndTurningTheCardsWritesNothing() {
        val f = Fixtures("design_look")
        val before = f.prefs.all.toMap()
        show(f)
        turn(R.string.tour_next); turn(R.string.tour_next); turn(R.string.tour_prev)
        assertEquals(before, f.prefs.all)
    }

    @Test fun whatIsSavedIsWhatIsPicked() {
        val f = Fixtures("design_saved")
        f.model.app.setTheme("light"); f.model.nav.setSearchLeft(true)
        look(face = true, glow = false, wave = false, volume = true)
        show(f)
        assertTrue(picked(R.string.theme_light)); assertTrue(!picked(R.string.theme_dark))
        turn(R.string.tour_next)
        assertEquals(listOf(false, true, false), DesignPick.Face.entries.map { picked(it.label) })
        // (the card off with its glow's own switch on: still text only, and it stays on for later)
        look(face = false, glow = true, wave = false, volume = true); settle()
        assertEquals(listOf(true, false, false), DesignPick.Face.entries.map { picked(it.label) })
        assertEquals(ToggleableState.Off, named(R.string.seek_wave).config.getOrNull(SemanticsProperties.ToggleableState))
        assertEquals(ToggleableState.On, named(R.string.pick_volume).config.getOrNull(SemanticsProperties.ToggleableState))
        DesignPick.setFace(scratch, DesignPick.Face.GLOW); DesignPick.setFace(scratch, DesignPick.Face.TEXT)
        assertEquals("text only leaves the glow's value", listOf(false, true), listOf(Looks.plateauFace, Looks.plateauGlow))
        turn(R.string.tour_next)
        assertTrue(picked(R.string.nav_side_left))
    }

    @Test fun aSwipeTurnsTheCardAndAnUpwardDragScrollsThePage() {
        val f = Fixtures("design_swipe")
        // (the custom colour's sliders make the card taller than a short page)
        f.model.app.setAccent("custom")
        show(f)
        val pic = preview()!!.boundsInRoot.center
        val top = preview()!!.boundsInRoot.top
        drag(pic, Offset(0f, -200f))
        assertTrue("dragged up on the card, the page scrolls: $top -> ${preview()?.boundsInRoot?.top}", (preview()?.boundsInRoot?.top ?: 0f) < top)
        assertTrue("and the card stays", s(R.string.pick_color_t) in texts())
        drag(Offset(pic.x, pic.y), Offset(-120f, 10f))
        assertTrue("sideways: the next card: ${texts()}", s(R.string.pick_player_t) in texts())
        drag(preview()!!.boundsInRoot.center, Offset(120f, 0f))
        assertTrue("and back, from the picture too: ${texts()}", s(R.string.pick_color_t) in texts())
    }

    @Test fun unfoldingKeepsTheCardAndPutsThePictureAtTheLeft() {
        val f = Fixtures("design_fold")
        show(f)
        turn(R.string.tour_next)
        // (a phone's page: the player's picture beside its choices, under the title)
        val title = nodes().first { s(R.string.pick_player_t) in words(it) }.boundsInRoot
        assertTrue(preview()!!.boundsInRoot.top > title.bottom)
        pageW = 700f; settle()
        assertTrue("still the player's card", s(R.string.pick_player_t) in texts())
        val p = preview()!!.boundsInRoot
        assertTrue("the picture at the left of the title", p.right <= nodes().first { s(R.string.pick_player_t) in words(it) }.boundsInRoot.left)
        // (the player beside the pages: it changes itself, no picture)
        pageW = 411f; host = PreviewHost(WindowSpec(840f, 900f), beside = true); settle()
        assertNull(preview())
        assertNotNull(named(R.string.pick_face_glow))
    }

    @Test fun tabsFoldIsAskedOnlyWhereTheBarFolds() {
        assertTrue(Dock.folds(411f, 891f)); assertTrue("a phone on its side has a row", !Dock.folds(891f, 411f))
        assertTrue(!Dock.folds(707f, 823f)); assertTrue(!Dock.folds(1400f, 876f))
        val f = Fixtures("design_bar")
        show(f)
        turn(R.string.tour_next); turn(R.string.tour_next)
        assertTrue(s(R.string.pick_collapse) in texts())
        host = PreviewHost(WindowSpec(707f, 823f), beside = false); settle()
        assertTrue(s(R.string.pick_collapse) !in texts())
        assertTrue(s(R.string.nav_side) in texts())
    }

    /** The close look has all of the controls and some cover, in every window and for every choice. */
    @Test fun theCloseLookHoldsAllOfTheControls() {
        for ((w, h) in listOf(411f to 891f, 891f to 411f, 707f to 823f, 823f to 707f, 933f to 700f, 1400f to 876f, 876f to 1400f, 360f to 500f))
            for (face in listOf(false, true)) for (vol in listOf(false, true)) for (st in StripShow.entries) {
                val win = WindowSpec(w, h)
                val lay = Layout.compute(win, if (WindowKind.of(win).split) Progress(open = 1f, expand = 1f) else Progress(open = 1f), stripShow = st, face = face, volume = vol)
                val v = PlayerPreviewSize.near(lay)
                val at = "$w×$h face=$face volume=$vol strip=$st: $v"
                assertTrue("$at, plateau ${lay.plateau}", v.contains(lay.plateau))
                if (lay.stripAlpha > 0.5f && lay.strip.h > 1f) assertTrue("$at, strip ${lay.strip}", v.b >= lay.strip.b)
                assertTrue("$at in the pane ${lay.content}", lay.content.contains(v))
                assertTrue("$at: not the whole player", v.w * v.h < lay.content.w * lay.content.h)
            }
    }

    private fun shot(): Bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    private fun differ(a: Bitmap, b: Bitmap): Int {
        var n = 0
        for (y in 0 until a.height step 2) for (x in 0 until a.width step 2) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }
    private fun until(what: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!what() && System.currentTimeMillis() < end) settle(); settle() }

    @Test fun thePictureFollowsTheChoicesOnTheSampleCoverUntilASongIsPlayed() {
        app.noSession = true
        val sample = TrackId("local:preview")
        app.store.update { it.copy(track = null) }
        ctl.get().setContent {
            CompositionLocalProvider(LocalPreviewHost provides host) { Box(Modifier.size(300.dp, 252.dp)) { PlayerPreview(Modifier.size(300.dp, 252.dp), focus = true) } }
        }
        until { app.art.ready.value[sample]?.whole == true }
        val art = app.art.ready.value[sample]
        assertNotNull("the sample's art, made as a song's", art)
        assertEquals(640, art!!.cover.width)
        assertNotNull(LocalArt.load(app, LocalArt.SAMPLE))
        // (the wave held flat: it moves with the clock)
        look(face = false, glow = true, wave = false, volume = false); settle()
        // (the background is made off the main thread and comes a moment later: the picture has stood still for a while)
        var base = shot()
        var same = 0
        until { Thread.sleep(50); val now = shot(); same = if (differ(base, now) == 0) same + 1 else 0; base = now; same >= 5 }
        look(face = true, glow = true, wave = false, volume = false); settle()
        val glow = shot()
        assertTrue("the glass card", differ(base, glow) > 200)
        look(face = true, glow = false, wave = false, volume = false); settle()
        assertTrue("its glow", differ(glow, shot()) > 50)
        look(face = false, glow = true, wave = false, volume = true); settle()
        assertTrue("the volume bar", differ(base, shot()) > 200)
        look(face = false, glow = true, wave = true, volume = false); settle()
        assertTrue("the wave", differ(base, shot()) > 20)
        look(face = false, glow = true, wave = false, volume = false); settle()
        assertEquals("and back", 0, differ(base, shot()))
        // (a song played: that one, not the sample)
        app.store.update { it.copy(track = Track(TrackId("local:song/1"), "A song", "Someone", durationMs = 100_000)) }
        settle()
        assertNotEquals("the song's own picture", 0, differ(base, shot()))
        app.store.update { it.copy(track = null) }
    }

    @Test fun theSettingsOpenTheCardsFromTheTopOfTheirLooks() {
        val f = Fixtures("design_row")
        page = ""
        show(f)
        val t = texts()
        assertEquals("the first row of 화면 꾸미기: $t", t.indexOf(s(R.string.set_group_look)) + 1, t.indexOf(s(R.string.tour_decor_title)))
        tap(R.string.tour_decor_title)
        assertEquals(listOf(com.oneuibook.siren.next.browse.Route.Settings("decor")), f.model.stack())
    }
}
