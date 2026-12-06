package com.oneuibook.siren.next.local

import android.content.Context
import android.database.MatrixCursor
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Random
import java.util.concurrent.Executor

/** The on-device player (old LocalMusic's playback half), with a made-up voice in place of MediaPlayer. */
@RunWith(RobolectricTestRunner::class)
class LocalPlaybackTest {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("local_play_test", Context.MODE_PRIVATE)
    private var clock = 50_000L
    private val store = PlayerStore()
    private val voices = ArrayList<FakeVoice>()
    private var focusOk = true
    private var abandoned = 0
    private var tookOver = 0
    private var failed = 0
    private var broken = false

    private inner class FakeVoice(val song: LocalSong) : Voice {
        var at = 0L
        var on = false
        var gone = false
        var vol = 1f
        var completed: () -> Unit = {}
        var failed: () -> Unit = {}
        override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) {
            at = seekTo; this.completed = completed; this.failed = failed; prepared()
        }
        override fun start() { on = true }
        override fun pause() { on = false }
        override fun seekTo(ms: Long) { at = ms }
        override fun setLevel(k: Float) { vol = k }
        override val position get() = at
        override val playing get() = on && !gone
        override fun release() { gone = true; on = false }
    }

    private val focus = object : Focus {
        override fun request() = focusOk
        override fun abandon() { abandoned++ }
    }

    private fun songs(n: Int = 4) = (1..n).map {
        LocalSong(it.toLong(), "content://media/external/audio/media/$it", "Song $it", "Artist", "Album", 7L, 180_000L, 100L - it, 0, it, "lalbum:7", art = "content://media/external/audio/albums/7")
    }

    private lateinit var library: LocalLibrary
    private lateinit var p: LocalPlayback

    @Before fun setUp() {
        prefs.edit().clear().commit()
        library = LocalLibrary(app, Executor { it.run() }, prefs, rows = { MatrixCursor(LocalLibrary.COLUMNS) }, permitted = { true })
        p = player()
    }

    private fun player() = LocalPlayback(store, library, prefs, open = { if (broken) null else FakeVoice(it).also(voices::add) }, focus = focus,
        clock = { clock }, random = { Random(7) }, later = { _, f -> ticks.add(f) }).also {
        it.onTakeOver = { tookOver++ }
        it.onFailed = { failed++ }
    }

    private val now get() = voices.last()

    /** The end-of-song watch's pending steps; [tick] runs those due now (each schedules its next). */
    private val ticks = ArrayList<() -> Unit>()
    private fun tick(n: Int = 1) = repeat(n) { clock += 1000; val due = ArrayList(ticks); ticks.clear(); due.forEach { it() } }

    @Test fun aSongStartsAndTheStoreNamesIt() {
        p.play(songs(), 1, "lalbum:7", "Album")
        val s = store.value
        assertEquals("local:2", s.track?.id?.value)
        assertEquals(Source.LOCAL, s.track?.id?.source)
        assertTrue(s.playback.playing); assertTrue(now.on)
        assertEquals(listOf("Song 3", "Song 4"), s.upNext.map { it.title })
        assertEquals(ContextKind.ALBUM, s.context.kind); assertEquals("Album", s.context.name)
        assertTrue(p.owns); assertEquals(1, tookOver)
    }

    @Test fun nextAndPreviousAsTheOldPlayer() {
        p.play(songs(), 0)
        p.next()
        assertEquals("Song 2", store.value.track?.title)
        assertTrue(voices[0].gone)
        // (⏮ past three seconds goes to the song's start; before that, to the song before)
        now.at = 5_000; p.sync()
        p.previous()
        assertEquals("Song 2", store.value.track?.title); assertEquals(0L, now.at)
        p.previous()
        assertEquals("Song 1", store.value.track?.title)
        p.prevTrack()
        assertEquals("Song 4", store.value.track?.title)   // the queue wraps
        p.next()
        assertEquals("Song 1", store.value.track?.title)
    }

    @Test fun aSongsEndGoesOnAndStopsAfterTheLast() {
        prefs.edit().putBoolean("autoplay", false).commit()
        p.play(songs(2), 0)
        now.completed()
        assertEquals("Song 2", store.value.track?.title); assertTrue(store.value.playback.playing)
        now.completed()
        assertEquals("Song 2", store.value.track?.title); assertFalse(store.value.playback.playing)
    }

    @Test fun repeatOneAndAll() {
        prefs.edit().putBoolean("autoplay", false).commit()
        p.play(songs(2), 1)
        assertEquals(RepeatMode.ALL, p.cycleRepeat())
        now.completed()
        assertEquals("Song 1", store.value.track?.title)
        assertEquals(RepeatMode.ONE, p.cycleRepeat())
        now.completed()
        assertEquals("Song 1", store.value.track?.title); assertTrue(store.value.playback.playing)
        assertEquals(RepeatMode.OFF, p.cycleRepeat())
    }

    @Test fun shuffleKeepsThePlayingSongAndComesBackInOrder() {
        p.play(songs(), 2)
        p.toggleShuffle()
        assertTrue(store.value.shuffle)
        assertEquals("Song 3", store.value.track?.title)
        assertEquals(setOf("Song 1", "Song 2", "Song 4"), store.value.upNext.map { it.title }.toSet())
        p.toggleShuffle()
        assertFalse(store.value.shuffle)
        assertEquals(listOf("Song 4"), store.value.upNext.map { it.title })
    }

    @Test fun aListsShuffleButtonSwitchesShuffleOn() {
        p.play(songs(), 1, shuffle = true)
        assertTrue(store.value.shuffle)
        assertEquals("Song 2", store.value.track?.title)
        assertEquals(3, store.value.upNext.size)
    }

    @Test fun toggleAndSeek() {
        p.play(songs(), 0)
        p.toggle()
        assertFalse(store.value.playback.playing)
        p.seek(42_000)
        assertEquals(42_000L, now.at); assertEquals(42_000L, store.value.playback.positionMs)
        p.toggle()
        assertTrue(store.value.playback.playing)
    }

    @Test fun noSoundWithoutTheAudioFocus() {
        focusOk = false
        p.play(songs(), 0)
        assertFalse(now.on); assertFalse(store.value.playback.playing)
    }

    @Test fun aFocusLossPausesAndTheGainResumes() {
        p.play(songs(), 0)
        p.onFocusChange(LocalPlayback.LOSS_TRANSIENT)
        assertFalse(now.on)
        p.onFocusChange(LocalPlayback.GAIN)
        assertTrue(now.on)
    }

    @Test fun spotifyTakingOverStopsIt() {
        p.play(songs(), 0)
        p.stopForOther()
        assertTrue(now.gone); assertFalse(p.active); assertFalse(p.owns)
        assertEquals(1, abandoned)
    }

    @Test fun aFileThatCannotBeOpenedIsToldAndNotPlaying() {
        broken = true
        p.play(songs(), 0)
        assertEquals(1, failed)
        assertFalse(store.value.playback.playing)
        assertEquals("Song 1", store.value.track?.title)
    }

    @Test fun jumpToASongAhead() {
        p.play(songs(), 0)
        p.jumpUpNext(1)
        assertEquals("Song 3", store.value.track?.title)
        p.jumpUpNext(9)
        assertEquals("Song 3", store.value.track?.title)
    }

    @Test fun theQueueComesBackPausedAfterAStart() {
        val all = songs()
        library = LocalLibrary(app, Executor { it.run() }, prefs, rows = {
            MatrixCursor(LocalLibrary.COLUMNS).apply { all.forEach { addRow(arrayOf<Any?>(it.id, it.title, it.artist, it.album, it.albumId, it.durationMs, it.added, it.trackNo, null)) } }
        }, permitted = { true })
        library.load()
        p = player()
        p.play(library.songs, 2, "lalbum:7", "Album")
        now.at = 61_000; p.sync(); p.saveState(true)
        // a new start of the app: another store, another player, the same settings
        val store2 = PlayerStore()
        val p2 = LocalPlayback(store2, library, prefs, open = { FakeVoice(it).also(voices::add) }, focus = focus, clock = { clock })
        p2.restore()
        assertEquals(library.songs[2].title, store2.value.track?.title)
        assertFalse(store2.value.playback.playing)
        assertEquals(61_000L, store2.value.playback.positionMs)
        assertEquals("Album", store2.value.context.name)
        assertTrue(p2.owns)
    }

    @Test fun nothingComesBackAfterSpotifyPlayedLast() {
        library.load()
        p.play(songs(), 0)
        p.stopForOther()
        val store2 = PlayerStore()
        LocalPlayback(store2, library, prefs, open = { FakeVoice(it) }, focus = focus, clock = { clock }).restore()
        assertNull(store2.value.track)
    }

    @Test fun aChangedCoverReachesThePlayingSong() {
        var remade: String? = null
        p.onArtChanged = { remade = it.artUrl }
        p.play(songs(), 0)
        p.artChanged("lalbum:7", "file:///covers/7.jpg?v=2")
        assertEquals("file:///covers/7.jpg?v=2", store.value.track?.artUrl)
        assertEquals("file:///covers/7.jpg?v=2", remade)
        assertTrue(store.value.upNext.all { it.artUrl == "file:///covers/7.jpg?v=2" })
    }

    @Test fun focusDecisions() {
        assertEquals("pause", LocalPlayback.focusAction(LocalPlayback.LOSS, playing = true, pausedByFocus = false, resumeOn = true))
        assertNull(LocalPlayback.focusAction(LocalPlayback.LOSS, playing = false, pausedByFocus = false, resumeOn = true))
        assertEquals("resume", LocalPlayback.focusAction(LocalPlayback.GAIN, playing = false, pausedByFocus = true, resumeOn = true))
        assertNull(LocalPlayback.focusAction(LocalPlayback.GAIN, playing = false, pausedByFocus = true, resumeOn = false))
    }

    @Test fun savedIdsSkipSongsThatAreGone() {
        val l = songs()
        assertEquals("2,3,4", LocalPlayback.idList(l, 1))
        assertEquals(listOf("Song 2", "Song 4"), LocalPlayback.fromIds("2,99,4", l.associateBy { it.id }).map { it.title })
    }

    /** 0.0.9 emulator QA: Song 03 reached its end and stayed "playing" there; no completion came. */
    @Test fun aSongStuckAtItsEndGoesOn() {
        p.play(songs(), 0, "lalbum:7", "Album")
        now.at = 179_500L            // at the end, the file still says playing, the place stands still
        tick(2)
        assertEquals("Song 1", store.value.track?.title)
        tick(2)
        assertEquals("next song after three still looks", "Song 2", store.value.track?.title)
        assertTrue(store.value.playback.playing)
    }

    @Test fun aSongThatStoppedAtItsEndWithoutACompletionGoesOn() {
        p.play(songs(), 0, "lalbum:7", "Album")
        now.at = 180_000L; now.on = false
        tick()
        assertEquals("Song 2", store.value.track?.title)
    }

    @Test fun theWatchLeavesAPausedSongAndOneStillPlayingAlone() {
        p.play(songs(), 0, "lalbum:7", "Album")
        now.at = 60_000L
        tick(5)
        assertEquals("plays on mid-song", "Song 1", store.value.track?.title)
        now.at = 179_500L
        p.toggle()
        tick(5)
        assertEquals("paused at the end stays", "Song 1", store.value.track?.title)
    }

    @Test fun aFileBreakingWhileItPlaysGoesOnAndStopsWhenAllBreak() {
        p.play(songs(), 0, "lalbum:7", "Album")
        now.failed()
        assertEquals(1, failed)
        assertEquals("Song 2", store.value.track?.title)
        now.failed(); now.failed()
        assertEquals(3, failed)
        assertFalse("three in a row: stops", store.value.playback.playing)
    }
}
