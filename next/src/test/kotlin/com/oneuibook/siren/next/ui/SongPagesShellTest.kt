package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The playing song's title goes to its album's page and its artist to theirs, wherever the two stand (user 2027-01-02 17:32 KST "지금 제목이나 아티스트
 * 눌렀을때 반응 없고 커버 여닫기만 됨"); where there is no page a tap does what one beside them does.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class SongPagesShellTest : TabletRig() {
    private val title = "Night Drive"
    private val singer = "Ada"
    private val theirs = Track(TrackId("spotify:np1"), title, singer, "Roads", 201_000, albumId = "npal", artistId = "npar")
    /** A plain YouTube video: YouTube Music knows neither an album nor an artist's page of it. */
    private val plain = Track(TrackId("ytm:plainvideo1"), title, singer, "", 201_000)

    private val was = com.oneuibook.siren.next.browse.YtmPages.catalog
    @org.junit.Before fun knowsNone() { com.oneuibook.siren.next.browse.YtmPages.catalog = { com.oneuibook.siren.next.ytm.YtmCatalog(com.oneuibook.siren.next.spotify.Http { _, _, _, _ ->
        com.oneuibook.siren.next.spotify.HttpResponse(404, "{}") }, "ko", "KR") } }
    @org.junit.After fun asBefore() { com.oneuibook.siren.next.browse.YtmPages.catalog = was }

    private fun top(): String? = when (val r = m.stack().lastOrNull()) { is Route.Detail -> r.item.uri; is Route.Artist -> r.item.uri; null -> null; else -> "$r" }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
    private enum class In { BAR, CARD, /** The lyrics page's, over the card, which has the two as well. */ HEAD }
    /** The line [s] there, its letters at its start. */
    private fun line(s: String, at: In): LBox =
        (if (at == In.BAR) all(tagged(PlayBar.TAG).single()) else nodes()).filter { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == s } == true && box(n).w > 1f }.map(::box).let { l ->
            if (at == In.HEAD) l.single { it.b < 100f } else l.last() }
    private fun press(s: String, at: In = In.CARD) { line(s, at).let { tap(it.l + 12f, it.cy) }; settle(300)
        // (the answer comes from a worker, by the real clock)
        var left = 200; while (com.oneuibook.siren.next.browse.SongPages.asking != null && left-- > 0) { Thread.sleep(10); settle(20) }
        settle(1200) }
    private fun plays(t: Track) { app.store.update { it.copy(track = t) }; settle(900) }
    private fun pages() { while (m.stack().isNotEmpty()) { m.back(); settle(300) } }

    /** Both lines from where [stands] puts the player, which makes room for the page. */
    private fun both(what: String, at: In = In.CARD, stands: () -> Unit) {
        for ((s, page) in listOf(title to "spotify:album:npal", singer to "spotify:artist:npar")) {
            pages(); stands()
            press(s, at)
            assertEquals("$what: $s", page, top())
            assertTrue("$what: the page is seen", if (kind().split) motion.expand.value == 0f else motion.open.value == 0f)
        }
        pages()
    }

    @Test fun thePlayBars() {
        tablet(); plays(theirs)
        // (its three forms; the PC's view in a fold's window is the narrow ones')
        com.oneuibook.siren.next.settings.pcView(m.prefs, com.oneuibook.siren.next.layout.PcView.ALWAYS)
        for ((window, tall) in listOf(1400f to 876f, 960f to 700f, 760f to 700f)) {
            device("tablet", window, tall); resize(window, tall)
            both("$window", at = In.BAR) { at(0f) }
            assertEquals("$window: the panel is not opened", null, motion.asideOpen)
        }
        // (the panel open stays as it is, and another device playing is no matter)
        app.store.update { it.copy(output = OutputDevice("s1", "로갈리", OutputDevice.Kind.SIREN, "PC")) }
        motion.toggleAside(SideTab.LYRICS); settle(1200)
        both("beside the lyrics", at = In.BAR) { at(0f) }
        assertEquals(SideTab.LYRICS, motion.asideOpen)
        motion.toggleAside(SideTab.LYRICS); settle(1200)
        // (no page: what plays, as by the cover)
        plays(plain)
        for (s in listOf(title, singer)) for (now in listOf(SideTab.NOW, null)) { press(s, at = In.BAR); assertEquals("$s of a plain video", now, motion.asideOpen); assertEquals(null, top()) }
        com.oneuibook.siren.next.settings.pcView(m.prefs, null)
        done()
    }

    /** What a finger has: the title and the name each theirs, and not the cover's nor the quality's. */
    @Test fun aFingersRoom() {
        for (f in PlateauRows.Line.entries) {
            val rows = PlateauRows.of(900f, 0f, PlateauRows.Form(com.oneuibook.siren.next.layout.Classic.Form.LINE, PlateauRows.LINE_H, line = f))
            fun at(p: PlateauRows.Part) = rows[p].box
            val t = NameTouch.title(rows, 60f); val a = NameTouch.artist(rows, at(PlateauRows.Part.ARTIST), 20f)
            assertTrue("$f: $t", t.h >= 32f && t.w in 60f..80f && t.l >= at(PlateauRows.Part.COVER).r)
            assertTrue("$f: $a", a.h >= 18f && a.w >= 48f && a.t >= t.b && a.b <= at(PlateauRows.Part.QUALITY).t + 0.01f)
        }
    }

    @Test fun thePhonesPlayer() {
        boot(411f, 891f); m.select(Tab.HOME); plays(theirs)
        both("the phone's player") { at(1f) }
        both("the lyrics' head", at = In.HEAD) { at(1f, lyrics = 1f); settle(900) }
        both("the card under them") { at(1f, lyrics = 1f); settle(900) }
        // (no page: the card's title does nothing, the lyrics' head shuts them)
        plays(plain); at(1f); press(title); press(singer)
        assertEquals(null, top()); assertEquals(1f, motion.open.value, 0f)
        for (s in listOf(title, singer)) { at(1f, lyrics = 1f); settle(900); press(s, In.HEAD); assertEquals("$s shuts the lyrics", 0f, motion.lyrics.value, 0.01f); assertEquals(null, top()) }
        // (beside the letters it does so too)
        plays(theirs); at(1f, lyrics = 1f); settle(900)
        line(singer, In.HEAD).let { tap(it.r + 40f, it.cy) }; settle(1200)
        assertEquals("beside them", 0f, motion.lyrics.value, 0.01f); assertEquals(null, top())
        done()
    }

    @Test fun aFoldsPlayer() {
        boot(411f, 891f); device("fold_ultra", 823f, 707f); resize(823f, 707f); m.select(Tab.HOME); plays(theirs)
        both("beside the pages") { at(1f) }
        both("over the whole window") { at(1f, expand = 1f) }
        both("with the queue up") { at(1f, expand = 1f, sheet = 1f); settle(900) }
        done()
    }

    @Test fun theTabletsWholeWindow() {
        tablet(); plays(theirs)
        both("the whole window") { at(1f) }
        both("with the lyrics") { at(1f, lyrics = 1f); settle(900) }
        done()
    }

    /** A screen reader has each line once, by its own words, and is told where it goes. */
    @Test fun aScreenReaderIsTold() {
        tablet(); plays(theirs); at(0f)
        for ((s, says) in listOf(title to R.string.go_album, singer to R.string.go_artist)) {
            val n = all(tagged(PlayBar.TAG).single()).filter { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == s } == true }.single()
            assertEquals(str(says), n.config.getOrNull(SemanticsActions.OnClick)?.label)
        }
        // (the lyrics' head of a phone too)
        becomes(null, 411f to 891f); device("phone", 891f, 411f); resize(411f, 891f); at(1f, lyrics = 1f); settle(900)
        for ((s, says) in listOf(title to R.string.go_album, singer to R.string.go_artist)) {
            val n = nodes().filter { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == s } == true }
            assertTrue("$s: ${n.size}", n.size >= 2)
            for (one in n) assertEquals(str(says), one.config.getOrNull(SemanticsActions.OnClick)?.label)
        }
        done()
    }

    /** What the player was not told is asked, once; the page that stands there already is not opened again. */
    @Test fun whatIsNotKnownIsAsked() {
        tablet(); at(0f)
        f.ok("/tracks/np2", Fixtures.track("np2", title, singer, "askal").toString())
        plays(theirs.copy(id = TrackId("spotify:np2"), albumId = "", artistId = "npar"))
        press(title, at = In.BAR)
        assertTrue("its album: ${top()}", top()!!.startsWith("spotify:album:askal"))
        press(title, at = In.BAR)
        assertEquals("once", 1, m.stack().size)
        done()
    }
}
