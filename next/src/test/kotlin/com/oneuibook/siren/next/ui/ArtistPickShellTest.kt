package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player's artist line and its album side, for a song of two: which of them to go to is asked, and the player waits for it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w891dp-h891dp-xhdpi")
class ArtistPickShellTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    @Before fun fresh() { Frames.fresh(); Frames.alone() }

    private val pair = "Jeremy Quartus, n-buna"
    private val top get() = (app.browse.stack().lastOrNull() as? Route.Artist)?.item?.let { it.id to it.title }
    private fun asked() = f.sent.count { "/tracks/p1" in it || "/albums/pops" in it }

    /** The player open on a song by [names], its album's answer kept already or not. */
    private fun playing(vararg names: String, kept: Boolean) {
        boot(411f, 891f)
        val song = Fixtures.track("p1", "ポップス", "x", "pops").put("artists", Fixtures.by(*names))
        f.ok("/tracks/p1", song.toString())
        f.ok("/albums/pops", Fixtures.album("pops", "ポップス", "x").put("artists", Fixtures.by(*names)).put("tracks", JSONObject(Fixtures.page(song))).toString())
        if (kept) f.spotify.get("/albums/pops")
        app.store.update { it.copy(track = Track(TrackId("spotify:p1"), "ポップス", names.joinToString(", "), "ポップス", 201_000, albumId = "pops", artistId = "ar_" + names[0].substringBefore(", "))) }
        at(1f)
        settle(1500)
        f.sent.clear()
    }

    private fun tapWords(s: String) { val p = textAt(s); assertNotNull("\"$s\" in ${allTexts()}", p); tap(p!!.first, p.second); settle(1200) }

    @Test fun ofTwoOneIsPicked() {
        playing("Jeremy Quartus", "n-buna", kept = true)
        tapWords(pair)
        assertNull("asked first", top)
        assertEquals("the player stays", 1f, motion.open.value, 0.01f)
        assertEquals("nothing is asked of Spotify", 0, asked())
        tapWords("n-buna")
        assertEquals("ar_n-buna" to "n-buna", top)
        assertEquals("the player makes room", 0f, motion.open.value, 0.01f)
    }

    @Test fun theSongIsAskedWhereItsAlbumIsNotKept() {
        playing("Jeremy Quartus", "n-buna", kept = false)
        tapWords(pair)
        assertEquals(1, asked())
        tapWords("Jeremy Quartus")
        assertEquals("ar_Jeremy Quartus" to "Jeremy Quartus", top)
    }

    @Test fun oneOpensAtOnce() {
        playing("IVE", kept = false)
        tapWords("IVE")
        assertEquals("ar_IVE" to "IVE", top)
        assertEquals("the player knows them", 0, asked())
    }

    @Test fun aCommaInANameIsNotTwo() {
        playing("Tyler, The Creator", kept = true)
        tapWords("Tyler, The Creator")
        assertEquals("ar_Tyler, The Creator" to "Tyler, The Creator", top)
        assertEquals(0, asked())
    }

    /** A YouTube Music song of "A & B": as its song info was kept; where nothing can be read, the first, as before. */
    @Test fun aYouTubeMusicSongOfTwo() {
        val dir = java.io.File(RuntimeEnvironment.getApplication().cacheDir, "song_facts").apply { deleteRecursively(); mkdirs() }
        val was = com.oneuibook.siren.next.browse.YtmPages.catalog
        com.oneuibook.siren.next.browse.YtmPages.catalog = { com.oneuibook.siren.next.ytm.YtmCatalog(com.oneuibook.siren.next.spotify.Http { _, _, _, _ ->
            com.oneuibook.siren.next.spotify.HttpResponse(404, "{}") }, "ko", "KR") }
        try {
            playing("x", kept = false)
            fun on(id: String) { app.store.update { it.copy(track = Track(TrackId("ytm:$id"), "ポップス", "Jeremy Quartus & n-buna", "ポップス", 201_000, artistId = "UCJQ")) }; at(1f); settle(1200) }
            on("unknown0001")
            tapWords("Jeremy Quartus & n-buna")
            assertEquals("UCJQ", top?.first)
            app.browse.back(); assertNull("back at the pages", top)
            java.io.File(dir, "pair0000001." + java.util.Locale.getDefault().language + ".json")
                .writeText("""{"artists":[{"n":"Jeremy Quartus","i":"UCJQ"},{"n":"n-buna","i":"UCNB"}]}""")
            on("pair0000001")
            tapWords("Jeremy Quartus & n-buna")
            assertNull(top)
            tapWords("n-buna")
            assertEquals("UCNB" to "n-buna", top)
        } finally { com.oneuibook.siren.next.browse.YtmPages.catalog = was; dir.deleteRecursively() }
    }

    /** The cover turned over: its album's name line, and ⋮. */
    @Test fun theAlbumSideAsksToo() {
        playing("Jeremy Quartus", "n-buna", kept = true)
        val c = lay().cover
        hold(c.cx, c.t + c.h * 0.4f)
        settle(1500)
        fun line() = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BACK_ARTIST }.boundsInRoot
        val dd = act.resources.displayMetrics.density
        tap(line().left / dd + 20f, line().center.y / dd)
        settle(1200)
        assertNull(top)
        tapWords("n-buna")
        assertEquals("ar_n-buna" to "n-buna", top)
    }

    @Test fun theAlbumSidesMenuAsksToo() {
        playing("Jeremy Quartus", "n-buna", kept = true)
        val c = lay().cover
        hold(c.cx, c.t + c.h * 0.4f)
        settle(1500)
        val line = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BACK_ARTIST }.boundsInRoot
        val dd = act.resources.displayMetrics.density
        // (⋮: 40 dp, 14 dp in from the pane's end)
        tap(lay().pane.r - 34f, line.center.y / dd)
        settle(1200)
        tapWords(act.getString(com.oneuibook.siren.next.R.string.go_artist))
        assertNull(top)
        tapWords("n-buna")
        assertEquals("ar_n-buna" to "n-buna", top)
    }
}
