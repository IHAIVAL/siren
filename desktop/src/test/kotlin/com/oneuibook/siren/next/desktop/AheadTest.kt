package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.app.Ahead
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.screens.settings.AheadList
import com.oneuibook.siren.next.desktop.screens.settings.TAG_AHEAD
import com.oneuibook.siren.next.desktop.screens.settings.TAG_AHEAD_SONG
import com.oneuibook.siren.next.keep.ArtistAhead
import com.oneuibook.siren.next.keep.ArtistSoon
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.pregen.Pregen
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.awt.EventQueue
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The liked songs made ready ahead on the PC (docs/PC_FEATURES_PLAN.md 5.10): when a run begins and stops, and its rows. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class AheadTest : PcWindowRig() {
    private var time = 1_800_000_000_000L
    private var mains = true
    private var saving = false
    private val began = ArrayList<Pair<Boolean, Int>>()
    private val ahead get() = app.ahead

    /** The app closed by the test before asked a run to stop, which only [Pregen.start] takes back. */
    @Before fun nothingStopped() = Pregen::class.java.getDeclaredField("cancel").let { it.isAccessible = true; it.setBoolean(Pregen, false) }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun str(id: Int, vararg with: Any) = app.getString(id, *with)
    /** So many looks as find it quiet. */
    private fun looks() = (1..Ahead.QUIET).map { ahead.look() }.last()
    private fun plays(on: Boolean, where: OutputDevice = app.store.value.output) = ui { app.store.update { it.copy(playback = it.playback.copy(playing = on), output = where) } }

    /** Signed in, on mains power, the window behind another; [run]: a run in the place of the real one. */
    private fun resting(run: (Boolean, Int) -> Unit = { byHand, clips -> Pregen.run(Songs(listOf("one"), clips), byHand) }) {
        signIn()
        ahead.front = false
        ahead.mains = { mains }
        ahead.saving = { saving }
        ahead.now = { time }
        ahead.run = { byHand, clips, done -> began += byHand to clips; run(byHand, clips); done(Pregen.stopped == null); true }
    }

    /** Liked songs of which everything is made at once; [each] is told of each. */
    private inner class Songs(val liked: List<String>, override val clips: Int = Pregen.CANVAS_PER_RUN, val each: (Int) -> Unit = {}) : Pregen.Env {
        val made: MutableList<String> = Collections.synchronizedList(ArrayList())
        val asked: MutableList<String> = Collections.synchronizedList(ArrayList())
        override val dir = File(this@AheadTest.dir, "pregen")
        override fun loggedIn() = true
        override fun network(byHand: Boolean) = true
        override fun likedPage(offset: Int): JSONObject {
            val a = JSONArray()
            liked.drop(offset).take(50).forEach { a.put(JSONObject().put("track", JSONObject().put("id", it).put("name", "노래 $it").put("artists", JSONArray().put(JSONObject().put("name", "가수"))).put("duration_ms", 200_000))) }
            return JSONObject().put("items", a).put("next", if (offset + 50 < liked.size) "more" else JSONObject.NULL)
        }
        override fun lyrics(t: Track): LyricsFor { made += t.id.local; each(made.size); return LyricsFor.Found(Lyrics(listOf(Line(0, 0, "가사 한 줄")), true)) }
        override fun kept(id: String): Lyrics? = null
        override fun wantKo() = true
        override fun videoOn() = false
        override fun videoPending(id: String) = false
        override fun videoSettled(id: String) = true
        override fun videoRequest(t: Track) {}
        override fun videoPendingCount() = 0
        override fun mirror(url: String) = true
        override fun mirrorBytes() = 0L
        override fun dropMirror(url: String) {}
        override fun canvasOn() = true
        override fun canvasKnown(id: String) = id in asked
        override fun canvasFull() = false
        override fun canvas(id: String): Boolean { asked += id; return true }
        override fun onScreen() = ahead.onScreen()
        override fun busy() = ahead.busy()
        override fun sleep(ms: Long) {}
        override fun now() = time
    }

    @Test fun `a run begins only while the PC is at rest and on mains power, and six hours after the last`() {
        resting()
        fun not(why: String) = assertFalse(why, (1..4).any { ahead.look() })
        ahead.front = true; not("the window is in front"); ahead.front = false
        plays(true); not("a song plays"); plays(false)
        mains = false; not("on the battery")
        mains = true; saving = true; not("the battery is being saved"); saving = false
        app.prefs.edit().putBoolean(Pregen.PREF_ON, false).commit(); not("switched off"); app.prefs.edit().putBoolean(Pregen.PREF_ON, true).commit()
        assertTrue(began.isEmpty())

        // (a moment of quiet is not yet rest)
        assertFalse(ahead.look()); plays(true); assertFalse(ahead.look()); plays(false)
        assertFalse(ahead.look()); assertFalse(ahead.look()); assertTrue(ahead.look())
        assertEquals(listOf(false to Pregen.CANVAS_PER_RUN), began)
        time += Ahead.EVERY_MS - 1; not("not due yet")
        time += 1; assertTrue(looks())

        // on the battery where the user allows it; a song on another device is no work here
        time += Ahead.EVERY_MS
        mains = false
        app.prefs.edit().putBoolean(Pregen.PREF_CHARGING, false).commit()
        plays(true, OutputDevice("tv", "거실", OutputDevice.Kind.CONNECT))
        assertTrue(looks())
        assertEquals(3, began.size)
    }

    @Test fun `nobody signed in has no liked songs to make ready`() {
        ahead.front = false; ahead.mains = { true }; ahead.saving = { false }
        ahead.run = { _, _, _ -> throw AssertionError("began") }
        assertFalse(looks())
    }

    @Test fun `a run stops when a song starts, and carries on later with the songs and clips left`() {
        val liked = (1..40).map { "s$it" }
        val runs = ArrayList<Songs>()
        resting { byHand, clips -> Songs(liked, clips) { n -> if (runs.size == 1 && n >= 6) plays(true) }.also { runs += it; Pregen.run(it, byHand) } }
        assertTrue(looks())
        assertEquals(Pregen.STOP_BUSY, Pregen.stopped)
        val first = runs[0].made.toSet()
        assertTrue("stopped after the songs it was on: ${first.size}", first.size <= 6 + Pregen.WORKERS)

        assertFalse("while the song plays", looks())
        plays(false)
        assertFalse("not at once", looks())
        time += Ahead.AGAIN_MS
        assertTrue(looks())
        assertEquals("the songs left, none twice", liked.toSet() - first, runs[1].made.toSet())
        assertEquals("the two ask for no more clips than one may", Pregen.CANVAS_PER_RUN - runs[0].asked.size, began[1].second)
        time += Ahead.AGAIN_MS; assertFalse("done: six hours from here", looks())
        time += Ahead.EVERY_MS; assertTrue(looks())
        assertEquals(Pregen.CANVAS_PER_RUN, began[2].second)
    }

    @Test fun `Siren closed in the middle of a run carries on the next time, and asks for no clip anew`() {
        resting()
        ahead.run = { byHand, clips, _ -> began += byHand to clips; true }
        assertTrue(looks())
        time += Ahead.AGAIN_MS
        // (as it is closed: what was set is on disk)
        app.prefs.edit().commit()
        val again = made()
        try {
            again.ahead.mains = { true }; again.ahead.saving = { false }; again.ahead.now = { time }
            again.ahead.run = { byHand, clips, _ -> began += byHand to clips; true }
            assertTrue((1..Ahead.QUIET).map { again.ahead.look() }.last())
        } finally { again.close() }
        assertEquals(listOf(false to Pregen.CANVAS_PER_RUN, false to 0), began)
    }

    /** Lyrics and covers nobody is asked over the network for. */
    private fun own() = ui {
        val one = Executors.newSingleThreadExecutor()
        app.lyrics = LyricsStore(File(dir, "lyrics"), one, { q, _ -> Lyrics(List(4) { Line(it * 3000L, it * 3000L + 2800, "${q.title} 가사 ${it + 1}") }, q.title != "Magnetic") })
        val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB).apply { createGraphics().apply { color = java.awt.Color(200, 90, 60); fillRect(0, 0, 300, 300) } }, "png", it) }.toByteArray()
        app.art = TrackArtStore(File(dir, "covers"), one, one) { png }.also { it.likedDir = File(dir, "liked") }
    }

    @Test fun `run now from the settings makes the liked songs ready, and its lists show them`() {
        signIn(); own()
        // (the artists after the songs would ask Apple)
        app.prefs.edit().putBoolean(ArtistAhead.PREF, false).commit()
        ui { app.browse.open(Route.Settings("storage")) }
        shot("ahead_before", 0.8f)
        find(words = str(R.string.pregen_never))
        press(TAG_AHEAD)
        shotUntil("ahead_after") { !Pregen.running && Pregen.ready == 6 && findAll(words = str(R.string.pregen_gaps_sub, 1, 0)).isNotEmpty() }
        assertEquals(6, Pregen.withMirrors)
        assertTrue("the lyrics are there before the song plays", app.lyrics.kept(TrackId("spotify:t1"))!!.lines.isNotEmpty())
        assertEquals("the list is read by the page's own reader", 1, asked.count { it.startsWith("GET /me/tracks") })
        assertTrue(File(app.filesDir, PcApp.LIKED).isFile)
        app.report().let { r -> assertTrue(r, "made ahead: resting, last run by hand: 6 of 6" in r); assertFalse(r, "Supernova" in r) }

        ui { app.shell.ahead = AheadList.MADE }
        shot("ahead_made", 0.8f)
        assertEquals(6, findAll(TAG_AHEAD_SONG).size)
        // (the songs stand as they were finished, by more than one worker: not always the first liked one first)
        findAll(words = "Supernova Love — IVE")[0].center.let { click(it.x, it.y) }
        val lines = (1..4).joinToString("\n") { "Supernova Love 가사 $it" }
        shotUntil("ahead_made_open") { findAll(words = lines).isNotEmpty() }
        assertTrue(findAll(words = lines).isNotEmpty())

        ui { app.shell.ahead = AheadList.GAPS }
        shot("ahead_gaps", 0.8f)
        press(TAG_AHEAD_SONG)
        assertEquals("Magnetic", app.linking?.title)
        ui { app.linking = null; app.shell.ahead = null }
        shot("ahead_shut", 0.8f)
        assertTrue(findAll(TAG_DIALOG).isEmpty())
    }

    @Test fun `the playing song's artist is made ready on the PC too, but not out of sight`() {
        val ran = ArrayList<Runnable>()
        val (off, run) = ArtistSoon.off to ArtistSoon.run
        ArtistSoon.off = false; ArtistSoon.run = { ran += it }
        try {
            fun song(n: Int) { ui { app.store.update { it.copy(track = Track(TrackId("spotify:ahead$n"), "곡 $n", "가수 $n", artistId = "aheadArtist$n")) } } }
            app.browse.lyrics.setOnline(false)
            song(1)
            shotUntil("ahead_artist") { ran.size == 1 }
            assertEquals(1, ran.size)
            ui { app.visible = false }
            song(2)
            shot("ahead_artist_away", 4f)
            assertEquals(1, ran.size)
        } finally { ArtistSoon.off = off; ArtistSoon.run = run }
    }
}
