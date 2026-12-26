package com.oneuibook.siren.next.preview

import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.preview.PreviewFeed.Load
import com.oneuibook.siren.next.preview.PreviewSong.Why
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Duration
import java.util.concurrent.Executor

/** What the feed does with its songs, their sound and the player's (docs/PREVIEW_FEED_PLAN.md 2.4), with a sound and a player made up. */
@RunWith(RobolectricTestRunner::class)
class PreviewFeedTest {
    private val f = Fixtures("preview_feed_test")
    private val keep = PreviewKeep(File(f.ctx.filesDir, "preview_test").apply { deleteRecursively() })
    private val picks = PreviewPicks(f.model, f.ctx, keep)
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val main = shadowOf(Looper.getMainLooper())

    /** The player beside the feed, and what the feed asked of it. */
    private val sounding = MutableStateFlow(true)
    private val asked = ArrayList<String>()
    private var deaf = false
    private val player = object : PreviewPlayer {
        override val sounds get() = sounding.value
        override val sounding get() = this@PreviewFeedTest.sounding
        override fun aside() { asked += "aside"; if (!deaf) this@PreviewFeedTest.sounding.value = false }
        override fun back() { asked += "back" }
        override fun stay() { asked += "stay" }
        override fun playNow(item: BrowseItem): Boolean { asked += "play ${item.id}"; return true }
    }

    private val voices = ArrayList<Voice>()
    private var focus = true
    private var held = false
    private var lost: (PreviewSound.Lost) -> Unit = {}
    /** The songs that can't be opened, those that take long, and how long the others are. */
    private val broken = HashSet<String>()
    private val slow = HashSet<String>()
    private var long = 30_000L
    private val sound = object : PreviewSound {
        override fun open(clip: PreviewClip): PreviewVoice? = Voice((clip as PreviewClip.Public).url).also(voices::add)
        override fun take(lost: (PreviewSound.Lost) -> Unit): Boolean { held = focus; this@PreviewFeedTest.lost = lost; return focus }
        override fun letGo() { held = false }
    }

    private inner class Voice(val id: String) : PreviewVoice {
        var on = false; var gone = false
        private var at = 0L; private var since = 0L
        lateinit var ready: () -> Unit
        override fun prepare(at: Long, ready: () -> Unit, ended: () -> Unit, failed: () -> Unit) {
            this.at = at; this.ready = ready
            if (id in broken) failed() else if (id !in slow) ready()
        }
        override fun play(fadeMs: Int) { on = true; since = SystemClock.elapsedRealtime() }
        override fun pause(fadeMs: Int) { at = position; on = false }
        override fun seek(ms: Long) { at = ms; since = SystemClock.elapsedRealtime() }
        override val position get() = if (on) at + SystemClock.elapsedRealtime() - since else at
        override val duration get() = long
        override fun release(fadeMs: Int) { on = false; gone = true }
    }

    private val feed = PreviewFeed(f.model, player, sound, picks, keep, scope, Executor { it.run() }.asCoroutineDispatcher(), ways = { s -> listOf({ PreviewClip.Public(s.item.id) }) })
    @After fun end() = scope.cancel()

    private fun song(id: String) = PreviewSong(BrowseItem("track", id, "spotify:track:$id", "Song $id", "Singer $id", "https://i.scdn.co/image/$id", durationMs = 200_000, artistName = "Singer $id"), Why.LIST, "Discover Weekly")
    private fun kept(n: Int = 12) = keep.keep(picks.place(), UnifiedPicks.day(), (1..n).map { song("s$it") })
    private fun go(ms: Long) = main.idleFor(Duration.ofMillis(ms))
    private fun opens(n: Int = 12) { kept(n); feed.shows(true); go(500) }
    /** The one that is heard; two never are. */
    private val heard: String? get() = voices.filter { it.on }.map { it.id }.also { assertTrue("one at a time: $it", it.size <= 1); assertFalse("over the player's song", it.isNotEmpty() && sounding.value) }.firstOrNull()

    @Test fun thePlayersSongStepsAsideOnlyWhenAPreviewIsThere() {
        slow += "s1"
        opens()
        assertEquals("nothing to hear yet: the player's song goes on", emptyList<String>(), asked)
        assertTrue(sounding.value)
        voices.first { it.id == "s1" }.ready(); go(100)
        assertEquals(listOf("aside"), asked)
        assertEquals("its fade out is let end", null, heard)
        go(400)
        assertEquals("s1", heard)
        assertTrue(feed.playing && held)
        feed.leave(); go(100)
        assertEquals(listOf("aside", "back"), asked)
        assertEquals(null, heard)
        assertFalse(held)
        assertTrue("nothing is left open", voices.all { it.gone })
    }

    @Test fun afterThirtySecondsTheNextSongComesByItself() {
        opens()
        assertEquals("s1", heard)
        go(15_000)
        assertEquals(0.5f, feed.heard, 0.03f)
        assertTrue("${feed.left}", feed.left in 14..16)
        go(15_500)
        assertEquals(1, feed.at)
        assertEquals("s2", heard)
        assertTrue(feed.heard < 0.05f)
        assertEquals("the player was asked once", listOf("aside"), asked)
        // (no more than the song and the one after it are ever open)
        assertEquals(listOf("s2", "s3"), voices.filter { !it.gone }.map { it.id })
    }

    @Test fun orItStandsAtItsEndUntilItIsTapped() {
        opens()
        feed.goesOn(false)
        go(31_000)
        assertEquals(0, feed.at)
        assertTrue(feed.held); assertEquals(null, heard); assertEquals(1f, feed.heard, 0f); assertEquals(0, feed.left)
        feed.toggle(); go(100)
        assertEquals("from its start again", "s1", heard)
        assertTrue(feed.heard < 0.05f)
        assertTrue("kept for the next time", !f.prefs.getBoolean(PreviewFeed.PREF_ON, true))
    }

    @Test fun theNextSongIsMadeReadyOnlyOnceThisOneIs() {
        slow += "s1"
        opens()
        assertEquals(listOf("s1"), voices.map { it.id })
        voices[0].ready(); go(500)
        assertEquals(listOf("s1", "s2"), voices.map { it.id })
        feed.show(1); go(100)
        assertEquals("heard at once, not opened again", "s2", heard)
        assertEquals(listOf("s1", "s2", "s3"), voices.map { it.id })
        feed.step(-1); go(400)
        assertEquals("s1 is opened anew: it is slow", null, heard)
    }

    @Test fun aSongThatCanNotBeHeardIsPassedOver() {
        broken += listOf("s1", "s3")
        opens()
        assertEquals("s2", feed.current?.item?.id); assertEquals("s2", heard)
        assertEquals("the one after it too", listOf("s2", "s4"), feed.songs.take(2).map { it.item.id })
    }

    @Test fun whenNoneCanBeHeardItSaysSoAndThePlayersSongGoesOn() {
        broken += (1..12).map { "s$it" }
        opens()
        assertEquals(Load.SILENT, feed.load)
        assertTrue(sounding.value)
        assertFalse("not every song is tried", voices.size > 7)
        broken.clear()
        feed.again(); go(500)
        assertEquals(Load.READY, feed.load)
        assertTrue(feed.playing)
    }

    @Test fun aTapStopsItAndAnotherGoesOn() {
        opens(); go(5_000)
        feed.toggle(); go(1_000)
        assertTrue(feed.held); assertEquals(null, heard)
        val at = feed.heard
        feed.toggle(); go(100)
        assertEquals("s1", heard)
        assertEquals("from where it stopped", at, feed.heard, 0.02f)
        // (another song plays even when this one was stopped)
        feed.toggle(); feed.show(1); go(100)
        assertEquals("s2", heard)
    }

    @Test fun thePlayersOwnButtonWins() {
        opens(); go(3_000)
        asked.clear()
        sounding.value = true; go(50)
        assertEquals(null, voices.firstOrNull { it.on })
        assertTrue(feed.held); assertFalse(held)
        assertEquals("the player's song is the user's now", listOf("stay"), asked)
        go(60_000)
        assertEquals("it does not start again by itself", 0, feed.at)
        assertTrue(sounding.value)
        feed.toggle(); go(500)
        assertEquals("asked for: heard again, the player aside", "s1", heard)
    }

    /** Pressed right after the preview came, and a word of the player's from before it stopped: never both, and the second is no wish. */
    @Test fun justAfterItStoppedThePlayersWordIsLookedAtTwice() {
        opens()
        sounding.value = true; go(20)
        assertTrue("never both", voices.none { it.on })
        sounding.value = false; go(1_000)
        assertEquals("it was not the user", "s1", heard)
        assertEquals(listOf("aside"), asked)
        feed.leave(); feed.shows(true); sounding.value = true; go(500)
        asked.clear()
        sounding.value = true; go(1_000)
        assertTrue(feed.held); assertTrue(voices.none { it.on })
        assertEquals(listOf("stay"), asked)
    }

    @Test fun aPlayerThatDoesNotStopIsNotPlayedOver() {
        deaf = true
        opens(); go(10_000)
        assertTrue(voices.none { it.on })
        assertTrue(feed.held)
        assertTrue("${asked.size}", asked.count { it == "aside" } <= 5)
    }

    @Test fun underThePlayerOrOffTheScreenItIsStillAndComesBack() {
        opens(); go(5_000)
        feed.shows(false); go(20_000)
        assertEquals(null, heard); assertFalse(held)
        assertEquals("the player's song still waits", listOf("aside"), asked)
        feed.shows(true); go(100)
        assertEquals("s1", heard)
        assertEquals("on from where it was", 5f / 30, feed.heard, 0.03f)
        feed.onScreen(false); go(20_000)
        assertEquals(null, heard)
        feed.onScreen(true); go(100)
        assertEquals("s1", heard)
    }

    @Test fun anotherAppsSoundStopsIt() {
        opens(); go(2_000)
        asked.clear()
        lost(PreviewSound.Lost.FOR_NOW)
        assertTrue(feed.held); assertEquals(null, heard)
        assertEquals("a short one: the player's song still waits for the feed's end", emptyList<String>(), asked)
        feed.toggle(); go(100)
        lost(PreviewSound.Lost.FOR_GOOD)
        assertEquals("headphones out: nothing comes out of the loudspeaker later", listOf("stay"), asked)
        focus = false
        feed.toggle(); go(100)
        assertTrue("not given the sound: it stays still", feed.held); assertEquals(null, heard)
    }

    @Test fun playTakesTheSongToThePlayerAndHideTakesItOut() {
        opens(); go(1_000)
        asked.clear()
        val a = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(BrowseActions::class.java)) { _, m, _ -> error("${m.name}: the player took it") } as BrowseActions
        feed.play(a)
        assertEquals(listOf("stay", "play s1"), asked)
        assertEquals(null, heard)
        feed.show(1); go(100)
        feed.hide(); go(300)
        assertEquals("the next one stands in its place", "s3", feed.current?.item?.id)
        assertEquals("s3", heard)
        assertTrue(keep.isHidden(song("s2").item))
        assertTrue("the same song of another service too", keep.isHidden(BrowseItem("track", "V", "ytm:V", "song S2", "Singer s2", null, artistName = "Singer s2")))
    }

    /** Left and come back the same day: the same songs, on from the first not yet seen. */
    @Test fun itOpensWhereItWasLeft() {
        opens()
        feed.show(1); feed.show(2); go(500)
        feed.leave()
        feed.shows(true); go(500)
        assertEquals(2, feed.at)
        val again = PreviewFeed(f.model, player, sound, picks, PreviewKeep(File(f.ctx.filesDir, "preview_test")), scope, Executor { it.run() }.asCoroutineDispatcher(), ways = { s -> listOf({ PreviewClip.Public(s.item.id) }) })
        feed.leave()
        again.shows(true); go(500)
        assertEquals("the app started again: the first one not seen", 3, again.at)
        assertEquals(12, again.songs.size)
        again.leave()
    }

    @Test fun aPartOfAWholeSongIsHeardFurtherIn() {
        assertEquals(70_000, PreviewFeed.begins(200_000))
        assertEquals("a short song: its last thirty seconds", 5_000, PreviewFeed.begins(35_000))
        assertEquals(0, PreviewFeed.begins(20_000))
        assertEquals(0, PreviewFeed.begins(0))
    }
}
