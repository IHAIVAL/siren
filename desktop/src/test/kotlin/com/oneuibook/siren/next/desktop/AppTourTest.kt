package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.screens.settings.News
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SETTINGS
import com.oneuibook.siren.next.desktop.screens.tour.AppTour
import com.oneuibook.siren.next.desktop.screens.tour.AppTour.Step
import com.oneuibook.siren.next.desktop.screens.tour.TAG_TOUR_BACK
import com.oneuibook.siren.next.desktop.screens.tour.TAG_TOUR_NEXT
import com.oneuibook.siren.next.desktop.screens.tour.TAG_TOUR_PICK
import com.oneuibook.siren.next.desktop.app.backup
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import java.awt.EventQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app tour (docs/PC_FEATURES_PLAN.md 10.7 T1). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class AppTourTest : PcWindowRig() {
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun str(id: Int, vararg a: Any) = app.getString(id, *a)
    private fun tour(s: Step = Step.MUSIC) { ui { app.shell.tour = s }; shot("tour_${s.name.lowercase()}", 0.4f) }
    /** The button of the tour that says [words]: the page behind it may say the same. */
    private fun button(words: String) = find(TAG_DIALOG).let { box -> findAll(words = words).last { box.contains(it.center) } }.center.let { click(it.x, it.y) }
    private fun next() { press(TAG_TOUR_NEXT); shot("tour_next", 0.4f) }
    private fun picked() = findAll(TAG_TOUR_PICK) { it.config.getOrNull(SemanticsProperties.Selected) == true }.size

    @Test fun `it opens by itself the first time only, and the news say nothing that day`() {
        assertNull(app.shell.tour)
        ui { app.started(1000) }
        assertEquals(Step.MUSIC, app.shell.tour)
        shot("tour_first", 0.5f)
        assertTrue(findAll(TAG_DIALOG).isNotEmpty())
        assertNull("no news on the first day", app.said)
        // (shut without a look at the rest: it was there all the same)
        key(Key.Escape)
        shot("tour_shut", 0.5f)
        assertNull(app.shell.tour)
        ui { app.started(1000) }
        assertNull(app.shell.tour)
    }

    @Test fun `who used Siren here before is not shown it`() {
        app.settings[PcApp.STARTS] = "4"
        ui { app.started(1000) }
        assertNull(app.shell.tour)
        assertTrue(app.prefs.getBoolean(AppTour.SEEN, false))
        assertEquals(VERSION, app.prefs.getString(News.SEEN, null))
    }

    @Test fun `a check of the build does not have it in the way`() {
        ui { app.started(1000, user = false) }
        assertNull(app.shell.tour)
        assertFalse(app.prefs.contains(AppTour.SEEN))
    }

    @Test fun `it can be skipped at once and opened again from the settings`() {
        tour()
        press(TAG_TOUR_BACK)
        shot("tour_skipped", 0.5f)
        assertNull(app.shell.tour)
        ui { app.browse.open(Route.Settings("about")) }
        shot("tour_about", 0.8f)
        val y = find(words = str(R.string.tour_title)).center.y
        findAll(words = str(R.string.pc_set_open)).minBy { kotlin.math.abs(it.center.y - y) }.center.let { click(it.x, it.y) }
        shot("tour_again", 0.5f)
        assertEquals(Step.MUSIC, app.shell.tour)
    }

    @Test fun `its steps follow what is picked, and the pages follow it at once`() {
        assertEquals(BrowseMode.LOCAL, app.browse.mode)
        assertEquals(listOf(Step.MAIN), AppTour.steps(BrowseMode.LOCAL).takeLast(1))
        assertEquals(listOf(Step.MAIN, Step.YTM), AppTour.steps(BrowseMode.YTM).takeLast(2))
        for (m in listOf(BrowseMode.SPOTIFY, BrowseMode.UNIFIED)) assertEquals(listOf(Step.MAIN, Step.SPOTIFY, Step.YTM), AppTour.steps(m).takeLast(3))
        tour()
        repeat(6) { next() }
        assertEquals(Step.MAIN, app.shell.tour)
        assertEquals("nothing is picked for the user", 0, picked())
        assertTrue("it can end here", findAll(words = str(R.string.tour_done)).isNotEmpty())
        button(str(R.string.nav_source_ytm)); shot("tour_ytm", 0.4f)
        assertEquals(BrowseMode.YTM, app.browse.mode); assertEquals(1, picked())
        button(str(R.string.nav_source_all)); shot("tour_all", 0.4f)
        assertEquals(BrowseMode.UNIFIED, app.browse.mode); assertEquals(1, picked())
        button(str(R.string.nav_source_spotify)); shot("tour_spotify", 0.4f)
        assertEquals(BrowseMode.SPOTIFY, app.browse.mode); assertEquals(Source.SPOTIFY, app.browse.source)
        next()
        assertEquals(Step.SPOTIFY, app.shell.tour)
        assertTrue(YtmFallback.chosen(app.prefs))
        press(TAG_SWITCH); shot("tour_fallback", 0.4f)
        assertFalse(YtmFallback.chosen(app.prefs))
        press(TAG_TOUR_BACK); shot("tour_back", 0.4f)
        assertEquals(Step.MAIN, app.shell.tour)
    }

    @Test fun `with no Client ID it ends in Spotify's first setup, or later`() {
        ui { app.browse.pickMode(BrowseMode.SPOTIFY) }
        tour(Step.YTM)
        button(str(R.string.upd_later)); shot("tour_later", 0.5f)
        assertNull(app.shell.tour)
        assertTrue(app.browse.stack().isEmpty())
        tour(Step.YTM)
        press(TAG_TOUR_NEXT); shot("tour_setup", 0.8f)
        assertNull(app.shell.tour)
        assertEquals(Route.Settings("guide"), app.browse.stack().last())
        assertTrue(findAll(TAG_SETTINGS).isNotEmpty())
        assertTrue("its steps are open", findAll(words = str(R.string.guide_step1)).isNotEmpty())
    }

    @Test fun `with Spotify connected it just ends`() {
        signIn()
        tour(Step.SPOTIFY)
        assertTrue(findAll(words = str(R.string.pc_tour_spotify_in)).isNotEmpty())
        next()
        press(TAG_TOUR_NEXT); shot("tour_done", 0.5f)
        assertNull(app.shell.tour)
        assertTrue(app.browse.stack().isEmpty())
    }

    @Test fun `a music server's window opens in its place, and it is there again after`() {
        tour(Step.SERVERS)
        button(str(R.string.pc_server_add)); shot("tour_server", 0.5f)
        assertNotNull(app.shell.server)
        assertEquals("one window, and the page dimmed once", 1, findAll(TAG_DIALOG).size)
        key(Key.Escape); shot("tour_server_shut", 0.5f)
        assertNull(app.shell.server)
        assertEquals(Step.SERVERS, app.shell.tour)
        assertTrue(findAll(TAG_TOUR_NEXT).isNotEmpty())
    }

    @Test fun `the keyboard starts on the button that goes on, and a press beside it leaves it open`() {
        tour()
        click(300f, 600f); shot("tour_beside", 0.4f)
        assertEquals(Step.MUSIC, app.shell.tour)
        for (s in AppTour.steps(BrowseMode.LOCAL).drop(1)) { key(Key.Enter); shot("tour_enter", 0.4f); assertEquals(s, app.shell.tour) }
        key(Key.Enter); shot("tour_entered", 0.5f)
        assertNull(app.shell.tour)
    }

    @Test fun `no line of its texts ends at the arrow of a path`() {
        for (l in listOf("ko", "ja", "en")) {
            ui { app.speak(l) }
            for (s in listOf(R.string.pc_tour_music_b, R.string.pc_tour_covers_b, R.string.pc_tour_link_b, R.string.pc_tour_server_b, R.string.pc_tour_lossless_b, R.string.pc_tour_spotify_connect, R.string.pc_tour_fallback_b, R.string.pc_tour_ytm_b).map { str(it) }) {
                assertTrue("$l: $s", "\u00a0›\u00a0" in s)
                assertFalse("$l: $s", " ›" in s || "› " in s)
            }
        }
    }

    @Test fun `every step is whole in all three languages, in the default window and in the smallest`() {
        ui { app.browse.pickMode(BrowseMode.SPOTIFY) }
        for ((w, h) in listOf(1186 to 754, 720 to 480)) for (l in listOf("ko", "ja", "en")) {
            ui { app.speak(l); scene.close(); scene = window(w, h) }
            val heights = LinkedHashMap<Step, Float>()
            for (s in Step.entries) {
                ui { app.shell.tour = s }
                shot("tour_${w}_${l}_${s.ordinal + 1}", 0.3f)
                val box = find(TAG_DIALOG)
                assertTrue("$l $s $w: $box", box.left >= 0 && box.top >= 0 && box.right <= w && box.bottom <= h)
                heights[s] = box.height
                val parts = parts(TAG_DIALOG)
                for ((i, one) in parts.withIndex()) for (two in parts.drop(i + 1)) assertFalse("$l $s: ${one.first} lies over ${two.first}", w > 720 && one.second.deflate(1f).overlaps(two.second.deflate(1f)))
                // (the small window's goes on below, under the wheel)
                if (w > 720) for (t in listOf(TAG_TOUR_BACK, TAG_TOUR_NEXT)) find(t).let { assertTrue("$l $s: $t $it outside $box", it.bottom <= box.bottom && it.right <= box.right && it.left >= box.left) }
            }
            if (w > 720) assertEquals("$l: one height for all the steps, not $heights", 1, heights.values.toSet().size)
        }
    }

    @Test fun `that it was seen is this PC's own, in no backup`() {
        ui { app.started(1000) }
        assertFalse(AppTour.SEEN in app.backup().export().toString())
    }
}

/** Its pictures in the user's windows (PC_AUDIT as in [PcDrawRig]). */
class AppTourPictures : PcDrawRig() {
    private fun walk(tag: String, dark: Boolean) {
        ui { app.browse.app.setTheme(if (dark) "dark" else "light") }
        play()
        ui { app.browse.pickMode(BrowseMode.SPOTIFY) }
        pic("_", 2f)
        for (s in Step.entries) { ui { app.shell.tour = s }; pic("${tag}_tour_${s.ordinal + 1}_${s.name.lowercase()}", 0.6f) }
    }

    @Test fun book() { only("book"); ready(); win(1186, 754, 1.25f); walk("book", false) }
    @Test fun bookDark() { only("bookdark"); ready(); win(1186, 754, 1.25f); walk("bookdark", true) }
    @Test fun ally() { only("ally"); ready(); win(1280, 672, 1.5f); walk("ally", false) }
    @Test fun allyDark() { only("allydark"); ready(); win(1280, 672, 1.5f); walk("allydark", true) }

    /** As a new user sees it, with no music and no account; the last step also once YouTube Music is signed in to. */
    @Test fun fresh() {
        only("fresh")
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        for (l in listOf("ko", "ja", "en")) {
            ui { app.speak(l); app.browse.pickSource(Source.LOCAL) }
            win(1186, 754, 1.25f)
            pic("_", 1f)
            for (s in Step.entries) {
                if (s == Step.SPOTIFY) ui { app.browse.pickMode(BrowseMode.SPOTIFY) }
                ui { app.shell.tour = s }; pic("fresh_${l}_${s.ordinal + 1}_${s.name.lowercase()}", 0.6f)
            }
            try { ui { check(YtmAuth.save("SAPISID=test/ONLY; HSID=x")) }; pic("fresh_${l}_9_ytm_signed_in", 0.6f) } finally { ui { YtmAuth.signOut() } }
            ui { app.shell.tour = null }
        }
    }
}
