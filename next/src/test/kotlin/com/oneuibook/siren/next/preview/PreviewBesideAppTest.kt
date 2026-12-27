package com.oneuibook.siren.next.preview

import android.net.Uri
import android.os.Looper
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.SongVoice
import com.oneuibook.siren.next.local.SongVoiceTest
import com.oneuibook.siren.next.preview.PreviewSong.Why
import com.oneuibook.siren.next.scrobble.Scrobbler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import java.util.concurrent.Executor

/**
 * The feed in the app itself, its real player, engine, listening record and scrobbler: whatever is heard in the feed, the
 * player's queue and place, the record and the scrobbles are as if it had only been paused (the plan's chapter 6, and what
 * chapter 1.4 called unproven).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SongVoiceTest.Track::class])
class PreviewBesideAppTest {
    @get:Rule val dir = TemporaryFolder()
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val main = shadowOf(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val opened = ArrayList<String>()
    private lateinit var feed: PreviewFeed

    /** A quiet hum of [seconds]. */
    private fun wav(name: String, seconds: Int): File {
        val rate = 8000
        val frames = rate * seconds
        val b = ByteBuffer.allocate(44 + frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + frames * 2).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(frames * 2)
        for (i in 0 until frames) b.putShort(((i % 80) * 100 - 4000).toShort())
        return dir.newFile(name).apply { writeBytes(b.array()) }
    }

    private fun song(n: Int, seconds: Int = 200) = LocalSong(n.toLong(), Uri.fromFile(wav("own$n.wav", seconds)).toString(), "Own $n", "Artist", "Album", 7L, seconds * 1000L, 1, 0, n, "lalbum:7", art = "")

    /** Until [what], the app's clock going with the real one. */
    private fun until(why: String, what: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!what()) {
            check(System.nanoTime() < end) { "not in twenty seconds: $why; ${feed.load} at ${feed.at}, playing ${feed.playing}, held ${feed.held}" }
            Thread.sleep(4)
            main.idleFor(Duration.ofMillis(4))
        }
    }

    @Before fun open() {
        app.noSession = true
        SecureVault.put(app.browse.prefs, Scrobbler.K_LB_TOKEN, "TOKEN")
        RecapStore.reset()
        File(app.filesDir, RecapStore.FILE).delete()
        val sound = PhonePreviews(
            opens = { c -> opened += (c as PreviewClip.Public).url; SongVoice.open(app, LocalSong(99, c.url, "Clip", "", "", 0, 30_000, 1, 0, 0, "", art = "")) },
            focus = { _, _ -> object : Focus { override fun request() = true; override fun abandon() {} } },
            later = { ms, what -> app.main.postDelayed(what, ms) })
        val keep = PreviewKeep(File(app.filesDir, "preview_beside").apply { deleteRecursively() })
        val picks = PreviewPicks(app.browse, app, keep)
        keep.keep(picks.place(), UnifiedPicks.day(), (1..6).map {
            PreviewSong(BrowseItem("track", "T$it", "spotify:track:T$it", "New $it", "Someone", null, durationMs = 200_000, artistName = "Someone"), Why.LIST, "Discover Weekly")
        })
        val clips = (1..6).associate { "T$it" to Uri.fromFile(wav("clip$it.wav", 30)).toString() }
        feed = PreviewFeed(app.browse, PreviewPlayer.Of(app), sound, picks, keep, scope, Executor { it.run() }.asCoroutineDispatcher(), ways = { s -> listOf({ PreviewClip.Public(clips.getValue(s.item.id)) }) })
    }

    @After fun close() {
        feed.leave(); app.local.pauseNow()
        // (what fades out is let go by the app's clock: else it holds the one engine at this test's rate for the tests after it)
        main.idleFor(Duration.ofSeconds(2))
        scope.cancel(); RecapStore.reset()
    }

    private val player get() = app.store.value
    /** Where the player says its song is. */
    private fun place(): Long { app.local.sync(); return player.playback.positionMs }
    private fun recorded() = RecapStore.summary(app, RecapStore.Period.ALL, localOnly = false).topTracks.map { "${it.id} × ${it.plays}" }
    private fun told() = JSONArray(app.browse.prefs.getString(Scrobbler.P_PENDING, "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("track") } }

    @Test fun theQueueTheRecordAndTheScrobblesKnowNothingOfIt() {
        app.local.play(listOf(song(1), song(2), song(3)), 0, "lalbum:7", "Album")
        until("the player plays") { player.playback.playing && place() > 500 }
        until("written down") { recorded().isNotEmpty() }
        val queue = player.upNext.map { it.id.value }
        val before = Triple(recorded(), told(), player.context)
        assertEquals(listOf("local:1 × 1"), before.first)

        feed.shows(true)
        until("the first preview is heard") { feed.playing }
        assertFalse("the player's song stands aside", player.playback.playing)
        until("its fade out is over") { feed.heard > 0.03f }
        val place = place()
        // (three previews, one of them heard to its end, which brings the next by itself)
        feed.step(1)
        until("the second") { feed.playing && feed.heard > 0.1f }
        until("the third comes by itself") { feed.at == 2 && feed.playing && feed.heard > 0.05f }
        assertEquals("own song", "local:1", player.track?.id?.value)
        assertEquals("the queue", queue, player.upNext.map { it.id.value })
        assertEquals("where it plays from", before.third, player.context)
        assertEquals("its place", place, place())
        assertEquals("the listening record", before.first, recorded())
        assertEquals("the scrobbles", before.second, told())
        assertTrue("three clips heard: $opened", opened.size >= 3)

        feed.leave()
        until("the player's song goes on") { player.playback.playing && place() > place }
        assertTrue("from where it stood: $place, ${place()}", place() < place + 5_000)
        assertEquals("going on is no new play", before.first, recorded())
        assertEquals(queue, player.upNext.map { it.id.value })
    }

    @Test fun theUsersOwnPauseIsNotUndone() {
        app.local.play(listOf(song(1), song(2)), 0, "lalbum:7", "Album")
        until("the player plays") { player.playback.playing && place() > 200 }
        app.play.toggle()
        until("paused by the user") { !player.playback.playing }
        feed.shows(true)
        until("the preview is heard") { feed.playing }
        feed.leave()
        main.idleFor(Duration.ofSeconds(2))
        assertFalse("it was paused before: it stays so", player.playback.playing)
    }

    @Test fun thePlayersButtonStopsThePreviewAndGoesOnWhereItWas() {
        app.local.play(listOf(song(1), song(2)), 0, "lalbum:7", "Album")
        until("the player plays") { player.playback.playing && place() > 200 }
        feed.shows(true)
        until("the preview is heard") { feed.playing }
        until("a while") { feed.heard > 0.1f }
        val place = place()
        app.play.toggle()
        until("the player plays again") { player.playback.playing && place() > place }
        assertFalse("never both", feed.playing)
        until("it waits to be asked for") { feed.held }
        assertTrue(player.playback.playing)
        feed.leave()
        main.idleFor(Duration.ofSeconds(1))
        assertTrue("leaving leaves it playing", player.playback.playing)
        assertEquals(listOf("local:1 × 1"), recorded())
    }
}
