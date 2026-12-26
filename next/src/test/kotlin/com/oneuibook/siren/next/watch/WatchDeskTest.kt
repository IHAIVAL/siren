package com.oneuibook.siren.next.watch

import android.graphics.Bitmap
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/** 워치용 토대: the phone does nothing for a watch app that is not on screen, and tells an open one only what changed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchDeskTest {
    private fun track(k: String) = Track(TrackId("ytm:$k"), "T-$k", "Artist", "Album", 200_000)
    private fun art() = Art(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFE0B0D0.toInt()) }, Palette(0xFF201018.toInt(), listOf(0xFFE0B0D0.toInt())))

    private inner class Made : WatchDesk.Player {
        override val state = MutableStateFlow(PlayerState(track = track("a"), playback = Playback(playing = true, positionMs = 1000, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 200_000)))
        override val art = MutableStateFlow(mapOf(TrackId("ytm:a") to art()))
        override val lyricsChanged = MutableStateFlow(0)
        override val likesChanged = MutableStateFlow(0)
        var liked = false
        var words: WatchDesk.Words? = null
        val did = ArrayList<String>()
        override fun liked() = liked
        override fun lyrics(s: PlayerState) = words
        override fun volume() = 30
        override fun setVolume(pct: Int) { did += "volume $pct" }
        override fun toggle() { did += "toggle"; state.value = state.value.let { it.copy(playback = it.playback.copy(playing = !it.playback.playing)) } }
        override fun next() { did += "next" }
        override fun previous() { did += "previous" }
        override fun seek(ms: Long) { did += "seek $ms"; state.value = state.value.let { it.copy(playback = it.playback.copy(positionMs = ms, reportedAtMs = SystemClock.elapsedRealtime())) } }
        override val outputsChanged = MutableStateFlow(0)
        var at = "local"
        var spotify = emptyList<String>()
        var looked = 0
        var there: () -> Unit = {}
        override fun output(s: PlayerState) = at to "SPEAKER"
        override fun outputs() = WatchOutputs((listOf("local", "local:buds") + spotify).map { WatchOutputs.Row(it, it, "SPEAKER", it == at, true) }, "")
        override fun look(then: () -> Unit) { looked++; there = then }
        override fun pickOutput(key: String) { did += "pick $key"; at = key; outputsChanged.value++ }
        val shelves = HashMap<String, WatchShelf.Shelf>()
        val read = ArrayList<String>()
        override fun firstShelf() = "root"
        override fun shelf(key: String): WatchShelf.Shelf { read += key; return shelves[key] ?: WatchShelf.Shelf(note = "no $key") }
        override suspend fun thumb(image: String): ByteArray? = if (image == "none") null else image.toByteArray()
        override fun like() { did += "like"; liked = !liked; likesChanged.value++ }
    }
    private class Sent(val path: String, val bytes: ByteArray) { val now get() = WatchNow.of(bytes)!! }
    private val player = Made()
    private val sent = ArrayList<Sent>()
    private var reach = true
    private val desk = WatchDesk(player, object : WatchDesk.Port {
        override fun send(node: String, path: String, bytes: ByteArray, lost: () -> Unit) { if (reach) sent += Sent(path, bytes) else lost() }
    }, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), SystemClock::elapsedRealtime, Dispatchers.Main.immediate)

    private fun pass(ms: Long = 500) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun open() { desk.ask("w", WatchAsk(WatchAsk.OPEN, px = 450, at = 7)); pass() }
    private fun paths() = sent.map { it.path }

    @Test fun nobodyAskedNothingIsSent() {
        pass(); player.toggle(); pass(60_000)
        assertTrue(sent.isEmpty()); assertFalse(desk.open)
    }

    @Test fun anOpenedWatchGetsThePictureThenTheSong() {
        open()
        assertEquals(listOf(WatchWire.ART, WatchWire.NOW), paths())
        val n = sent[1].now
        assertEquals("ytm:a", n.key); assertEquals("T-a", n.title); assertEquals(7L, n.echo); assertEquals(30, n.volume); assertTrue(n.playing)
        assertTrue(WatchPicture.of(sent[0].bytes)!!.jpeg.size < WatchWire.MAX_BYTES)
    }

    @Test fun aSongGoingOnAsExpectedSaysNothing() {
        open(); sent.clear()
        // (the player reports its place again and again)
        repeat(20) { pass(1000); player.state.value = player.state.value.let { it.copy(playback = it.playback.copy(positionMs = it.playback.positionAt(SystemClock.elapsedRealtime()) + 50, reportedAtMs = SystemClock.elapsedRealtime())) } }
        assertTrue("${paths()}", sent.size <= 3)
        sent.clear(); player.seek(90_000); pass()
        assertEquals(listOf(WatchWire.NOW), paths()); assertTrue(sent[0].now.positionMs in 90_000..91_000)
    }

    @Test fun theNextSongsPictureGoesBeforeItsName() {
        open(); sent.clear()
        player.state.value = player.state.value.copy(track = track("b")); pass(300)
        assertTrue(sent.isEmpty())
        player.art.value += TrackId("ytm:b") to art(); pass()
        assertEquals(listOf(WatchWire.ART, WatchWire.NOW), paths()); assertEquals("ytm:b", sent[1].now.key)
        // a song without a picture is not waited for for ever
        sent.clear(); player.state.value = player.state.value.copy(track = track("c")); pass(WatchDesk.ART_WAIT_MS + 100)
        assertEquals("ytm:c", sent.single().now.key)
    }

    @Test fun thePressesReachThePlayerAndAreAnswered() {
        open(); sent.clear()
        for ((a, x) in listOf(WatchAsk(WatchAsk.TOGGLE, at = 20) to "toggle", WatchAsk(WatchAsk.NEXT, at = 21) to "next", WatchAsk(WatchAsk.PREVIOUS, at = 22) to "previous",
            WatchAsk(WatchAsk.LIKE, at = 23) to "like", WatchAsk(WatchAsk.VOLUME, 140, at = 24) to "volume 100", WatchAsk(WatchAsk.SEEK, 5000, at = 25) to "seek 5000")) {
            desk.ask("w", a); pass()
            assertEquals(x, player.did.last()); assertTrue(x, sent.any { it.path == WatchWire.NOW && it.now.echo == a.at })
        }
        assertTrue(sent.last { it.path == WatchWire.NOW }.now.liked)
        assertEquals(6, player.did.size)
    }

    private fun rows(from: Int, n: Int, image: String? = null) = List(n) { i ->
        WatchShelf.Row(com.oneuibook.siren.next.browse.BrowseItem("track", "${from + i}", "u${from + i}", "T${from + i}"), WatchList.Row("T${from + i}"), image ?: "p${(from + i) % 8}")
    }
    private fun browse(key: String, have: Int = 0) { desk.ask("w", WatchAsk(WatchAsk.BROWSE, have.toLong(), have = key, at = 30)); pass() }
    private fun told() = sent.filter { it.path == WatchWire.LIST }.map { WatchList.of(it.bytes)!! }

    @Test fun aListGoesInPagesWithEachPictureOnce() {
        val did = player.did
        player.shelves["songs"] = WatchShelf.Shelf("Songs", rows(0, 40), next = { WatchShelf.Shelf(rows = rows(40, 5)) }, playable = true) { l, i, sh -> did += "play ${l.size} $i $sh" }
        browse("songs"); assertTrue("no watch app is open", sent.isEmpty())
        open(); sent.clear(); browse("songs")
        val a = told().single()
        assertEquals("songs", a.key); assertEquals(WatchDesk.PAGE, a.rows.size); assertEquals(0, a.from); assertTrue(a.more && a.playable)
        assertEquals(30, sent.first { it.path == WatchWire.NOW }.now.echo)
        val got = sent.filter { it.path == WatchWire.THUMBS }.map { WatchThumbs.of(it.bytes)!!.all }
        assertEquals("eight pictures in all, a few at a time", listOf(6, 2), got.map { it.size })
        assertEquals("p0", String(got.flatMap { it.entries }.associate { it.key to it.value }[a.rows[0].thumb]!!))
        assertTrue(sent.indexOfFirst { it.path == WatchWire.LIST } < sent.indexOfFirst { it.path == WatchWire.THUMBS })
        sent.clear(); browse("songs", 30)
        assertEquals(listOf("T30", "T39"), told().single().rows.let { listOf(it.first().title, it.last().title) }); assertEquals(30, told().single().from)
        browse("songs", 40)
        assertEquals("T40", told().last().rows.first().title); assertFalse(told().last().more)
        assertTrue("the same pictures are not sent again", sent.none { it.path == WatchWire.THUMBS })
        assertEquals("the rows shown are the rows kept", listOf("songs"), player.read)
        // the very row the watch shows, in the whole list
        desk.ask("w", WatchAsk(WatchAsk.PLAY, 41, have = "songs")); pass(); assertEquals("play 45 41 false", did.last())
        desk.ask("w", WatchAsk(WatchAsk.PLAY, WatchAsk.SHUFFLED, have = "songs")); pass(); assertEquals("play 45 0 true", did.last())
        desk.ask("w", WatchAsk(WatchAsk.PLAY, 99, have = "songs")); pass(); assertEquals(2, did.size)
    }

    @Test fun aPageThatCannotBeReadEndsTheList() {
        player.shelves["root"] = WatchShelf.Shelf(rows = rows(0, 3, "none"), next = { error("offline") })
        open(); sent.clear(); browse("")
        assertEquals("root", told().single().key); assertTrue(told().single().more)
        assertTrue("a picture that is not there", sent.none { it.path == WatchWire.THUMBS })
        browse("root", 3)
        assertTrue(told().last().rows.isEmpty()); assertFalse(told().last().more)
        // one that can't be read says why, and is read again the next time
        browse("x"); browse("x")
        assertEquals("no x", told().last().note); assertEquals(2, player.read.count { it == "x" })
    }

    @Test fun aListThePhoneForgotIsReadAgainToPlay() {
        val did = player.did
        player.shelves["songs"] = WatchShelf.Shelf(rows = rows(0, 3) + WatchShelf.Row(com.oneuibook.siren.next.browse.BrowseItem("album", "a", "a", "A"), WatchList.Row("A", open = "a"))) { l, i, sh -> did += "play $i $sh" }
        desk.ask("w", WatchAsk(WatchAsk.PLAY, 1, have = "songs")); pass()
        assertEquals(listOf("play 1 false"), did)
        // (a row that opens a list plays nothing, nor does a list that is no whole)
        desk.ask("w", WatchAsk(WatchAsk.PLAY, 3, have = "songs")); desk.ask("w", WatchAsk(WatchAsk.PLAY, WatchAsk.ALL, have = "songs")); pass()
        assertEquals(1, did.size)
    }

    @Test fun aLikeGivenOnThePhoneIsTold() {
        open(); sent.clear(); player.like(); pass()
        assertTrue(sent.single().now.liked)
    }

    @Test fun aPressBeforeTheLastSongIsBackWaitsForIt() {
        val s = player.state.value
        player.state.value = PlayerState()
        desk.ask("w", WatchAsk(WatchAsk.TOGGLE)); pass()
        assertTrue(player.did.isEmpty())
        player.state.value = s; pass()
        assertEquals(listOf("toggle"), player.did)
        player.did.clear(); player.state.value = PlayerState()
        desk.ask("w", WatchAsk(WatchAsk.TOGGLE)); pass(WatchDesk.WAIT_MS + 100); player.state.value = s; pass()
        assertTrue(player.did.isEmpty())
    }

    @Test fun lyricsGoOnceAndAgainWhenTheyMove() {
        fun words(shift: Long) = WatchDesk.Words(listOf(LyricsTimeline.Shown(1000, 2000, "君", "너", false, emptyList())), true, shift)
        open(); sent.clear()
        player.words = words(0); player.lyricsChanged.value++; pass()
        assertEquals(WatchLyrics("ytm:a", true, listOf(WatchLyrics.Line(1000, 2000, "君", "너"))), WatchLyrics.of(sent.single().bytes))
        player.toggle(); pass()
        assertEquals(1, sent.count { it.path == WatchWire.LYRICS })
        player.words = words(300); player.lyricsChanged.value++; pass()
        assertEquals(1300L, WatchLyrics.of(sent.last { it.path == WatchWire.LYRICS }.bytes)!!.lines[0].startMs)
    }

    /** The audit's WEAR-1: the watch lets go of a song's lyrics with the song, so they go again when it is back. */
    @Test fun aSongComeBackToHasItsLyricsAgain() {
        val a = WatchDesk.Words(listOf(LyricsTimeline.Shown(1000, 2000, "君", null, false, emptyList())), true, 0)
        player.words = a; open(); assertEquals(1, paths().count { it == WatchWire.LYRICS })
        sent.clear(); player.words = null; player.state.value = player.state.value.copy(track = track("b")); pass(WatchDesk.ART_WAIT_MS + 500)
        assertEquals("ytm:b", sent.last { it.path == WatchWire.NOW }.now.key); assertFalse(WatchWire.LYRICS in paths())
        sent.clear(); player.words = a; player.state.value = player.state.value.copy(track = track("a")); pass(WatchDesk.ART_WAIT_MS + 500)
        assertEquals("ytm:a", WatchLyrics.of(sent.single { it.path == WatchWire.LYRICS }.bytes)!!.key)
        assertTrue("after the song's name", paths().indexOf(WatchWire.LYRICS) > paths().indexOf(WatchWire.NOW))
    }

    @Test fun aClosedALostAndASilentWatchAreLeft() {
        open(); assertTrue(desk.open)
        desk.ask("w", WatchAsk(WatchAsk.CLOSE)); assertFalse(desk.open)
        sent.clear(); player.toggle(); pass(); assertTrue(sent.isEmpty())
        open(); reach = false; player.toggle(); pass(); assertFalse(desk.open)
        reach = true; open(); pass(WatchWire.RENEW_MS); assertTrue(desk.open)
        desk.ask("w", WatchAsk(WatchAsk.OPEN, px = 450, have = "ytm:a", at = 9)); pass(WatchWire.RENEW_MS); assertTrue(desk.open)
        pass(WatchWire.LEASE_MS); assertFalse(desk.open)
    }

    private fun lists() = sent.filter { it.path == WatchWire.OUTPUTS }.map { WatchOutputs.of(it.bytes)!!.rows.map { r -> r.key } }

    @Test fun theOutputListGoesAtOnceAndAgainWhenItChangesWhileItIsOpen() {
        open(); player.outputsChanged.value++; pass(); assertTrue(lists().isEmpty()); assertEquals(0, player.looked)
        sent.clear(); desk.ask("w", WatchAsk(WatchAsk.OUTPUTS, 1, at = 30)); pass()
        assertEquals(listOf(listOf("local", "local:buds")), lists()); assertEquals(1, player.looked)
        assertTrue(sent.any { it.path == WatchWire.NOW && it.now.echo == 30L })
        // Spotify has answered
        player.spotify = listOf("connect:tv"); player.there(); pass()
        assertEquals(listOf("local", "local:buds", "connect:tv"), lists().last()); assertEquals(2, lists().size)
        // the same list is not sent again, and Spotify is asked once for each opening
        player.outputsChanged.value++; player.toggle(); pass(); assertEquals(2, lists().size); assertEquals(1, player.looked)
        player.spotify = emptyList(); player.outputsChanged.value++; pass(); assertEquals(3, lists().size)
        desk.ask("w", WatchAsk(WatchAsk.OUTPUTS, 0)); pass(); player.spotify = listOf("connect:tv"); player.outputsChanged.value++; player.there(); pass()
        assertEquals(3, lists().size)
    }

    @Test fun theSoundMovesByAPickOnly() {
        open(); desk.ask("w", WatchAsk(WatchAsk.OUTPUTS, 1)); pass(); player.there(); pass()
        assertTrue(player.did.isEmpty())
        sent.clear(); desk.ask("w", WatchAsk(WatchAsk.PICK, have = "local:buds", at = 40)); pass()
        assertEquals(listOf("pick local:buds"), player.did)
        assertEquals("local:buds", WatchOutputs.of(sent.last { it.path == WatchWire.OUTPUTS }.bytes)!!.rows.single { it.current }.key)
        assertEquals("local:buds", sent.last { it.path == WatchWire.NOW }.now.output)
    }

    /** The tile's look: the song and its picture, no lyrics, soon forgotten; the app opened meanwhile gets the rest. */
    @Test fun aTilesGlanceGetsNoLyrics() {
        player.words = WatchDesk.Words(listOf(LyricsTimeline.Shown(1000, 2000, "a", null, false, emptyList())), true, 0)
        fun glance(have: String) { desk.ask("w", WatchAsk(WatchAsk.OPEN, 1, 450, have, 50)); pass() }
        glance(""); assertEquals(listOf(WatchWire.ART, WatchWire.NOW), paths())
        desk.ask("w", WatchAsk(WatchAsk.CLOSE)); sent.clear(); glance("ytm:a"); assertEquals(listOf(WatchWire.NOW), paths())
        pass(WatchWire.GLANCE_MS); assertFalse(desk.open)
        glance("ytm:a"); sent.clear(); open(); assertEquals(1, paths().count { it == WatchWire.LYRICS })
        glance("ytm:a"); pass(WatchWire.GLANCE_MS + 1000); assertTrue(desk.open)
    }

    @Test fun aSongWithNoLyricsSendsNone() {
        open()
        assertEquals(0, sent.count { it.path == WatchWire.LYRICS })
    }
}
