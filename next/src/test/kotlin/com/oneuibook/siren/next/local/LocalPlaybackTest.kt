package com.oneuibook.siren.next.local

import android.content.Context
import android.database.MatrixCursor
import android.os.Looper
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.scrobble.Listens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
    private var held = 0
    private var broken = false
    /** 2.5.2 B-5: files answer their prepare only when the test says ([FakeVoice.ready]). */
    private var slowOpen = false
    /** 2.10.3: voices drop a seek that comes before they are prepared, as LocalVoice does. */
    private var earlySeekDropped = false

    private inner class FakeVoice(val song: LocalSong) : Voice {
        var at = 0L
        var on = false
        var gone = false
        private var left = 1f
        private var right = 1f
        /** Its fades go by the test's clock. */
        private val fades = LevelFade { clock }
        val vol get() = left * fades.now
        val volR get() = right * fades.now
        var completed: () -> Unit = {}
        var failed: () -> Unit = {}
        /** 2.5.2 B-5: with [slowOpen] on, the file answers only when the test calls this. */
        var ready: () -> Unit = {}
        override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) {
            // (as MediaPlayer: the voice handed over with follow() starts by itself when this one ends)
            at = seekTo; this.completed = { (followed as? FakeVoice)?.on = true; completed() }; this.failed = failed
            if (slowOpen) ready = { opened = true; prepared() } else { opened = true; prepared() }
        }
        /** 2.10.3: prepared (a real voice drops a seek before then; only with [earlySeekDropped] here). */
        var opened = false
        override fun start() { on = true }
        override fun pause() { on = false }
        override fun seekTo(ms: Long) { if (opened || !earlySeekDropped) at = ms }
        var dur = 180_000L
        var followed: Voice? = null
        override fun setVolume(left: Float, right: Float) { this.left = left; this.right = right }
        override fun fade(curve: com.oneuibook.siren.next.core.ffi.FadeCurve, from: Float?, to: Float, ms: Int) = fades.go(curve, from, to, ms)
        override fun follow(next: Voice?): Boolean { followed = next; return true }
        override val duration get() = dur
        override val position get() = at
        override val playing get() = on && !gone
        override fun release() { gone = true; on = false }
    }

    private val focus = object : Focus {
        override fun request() = focusOk
        override fun abandon() { abandoned++ }
    }

    /** The stream played to its length, then ended (a YouTube Music stream that ends early broke instead, user 12-12). */
    private fun FakeVoice.playedOut() { at = dur; p.sync(); completed() }

    private fun songs(n: Int = 4) = (1..n).map {
        LocalSong(it.toLong(), "content://media/external/audio/media/$it", "Song $it", "Artist", "Album", 7L, 180_000L, 100L - it, 0, it, "lalbum:7", art = "content://media/external/audio/albums/7")
    }

    private lateinit var library: LocalLibrary
    private lateinit var p: LocalPlayback

    @Before fun setUp() {
        prefs.edit().clear().commit()
        library = PhoneLibrary(app, Executor { it.run() }, prefs, rows = { MatrixCursor(PhoneLibrary.COLUMNS) }, permitted = { true })
        p = player()
    }

    private fun player() = LocalPlayback(store, library, prefs, open = { if (broken) null else FakeVoice(it).also(voices::add) }, focus = focus,
        clock = { clock }, random = { Random(7) }, later = { _, f -> ticks.add(f) }).also {
        it.onTakeOver = { tookOver++ }
        it.onFailed = { failed++ }
        it.onStreamHeld = { held++ }
    }

    /** The voice of the song the player shows (with gapless on, the next song's voice is opened ahead too). */
    private val now: FakeVoice get() {
        fun shown(v: FakeVoice) = store.value.track?.id?.value == "local:${v.song.id}"
        return voices.lastOrNull { !it.gone && shown(it) } ?: voices.last { shown(it) }
    }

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

    /** A whole list heard through, every second looked at as the app does: each of its songs is one listen (12-25: none was, nothing in the state changes in the middle of a song). */
    private fun heardThrough(list: List<LocalSong>): List<String> {
        val listens = Listens(store) { clock }
        p.play(list, 0, null, "List")
        for (s in list) {
            val v = voices.last { it.song.id == s.id && it.song.ytm == s.ytm }
            repeat(179) { v.at += 1000; tick() }
            // (not playedOut(): the end of a real song brings no look at its place)
            v.at = v.dur; v.completed()
        }
        return listens.heard
    }

    @Test fun songsHeardThroughAreScrobbled() = assertEquals(listOf("Song 1", "Song 2", "Song 3"), heardThrough(songs(3)))

    /** (their rows may not say how long they are: the length comes with the stream) */
    @Test fun ytmSongsHeardThroughAreScrobbled() = assertEquals(listOf("Ytm 1", "Ytm 2"), heardThrough(ytmSongs()))

    @Test fun aSkippedSongIsNotScrobbled() {
        val listens = Listens(store) { clock }
        p.play(songs(2), 0, null, "List")
        repeat(60) { now.at += 1000; tick() }
        p.next()
        tick()
        assertEquals(emptyList<String>(), listens.heard)
    }

    /**
     * 2.10.3 (user 12-14 "넘어갈때마다 … 처음부터 재생됨"): a seek asked while the song is still opening (a song handed over
     * from another Siren goes to its place right after the play) is made once it is ready, not dropped.
     */
    @Test fun aSeekWhileOpeningIsMadeOnceReady() {
        slowOpen = true; earlySeekDropped = true
        p.play(songs(), 0)
        val v = now
        p.seek(73_000)
        assertEquals("not ready: the voice dropped it", 0L, v.at)
        v.ready()
        assertEquals(73_000L, v.at)
        assertTrue(v.on)
        // a seek once ready goes straight through; a later song's open starts clean
        p.seek(80_000)
        assertEquals(80_000L, v.at)
        p.next()
        now.ready()
        assertEquals(0L, now.at)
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

    /** YouTube Music songs from their streams (user 12-12 "직접받기"): the same player, their own ids and queue. */
    private fun ytmSongs(n: Int = 2) = (1..n).map { LocalSong.ofYtm("video00000$it", "Ytm $it", "Singer", "", 0L, "https://i.ytimg.com/vi/video00000$it/hqdefault.jpg") }

    @Test fun aYouTubeMusicSongPlaysOnThePhonesPlayer() {
        p.play(ytmSongs(), 0, null, "YouTube Music")
        val s = store.value
        assertEquals("ytm:video000001", s.track?.id?.value)
        assertEquals(Source.YTM, s.track?.id?.source)
        assertTrue(p.owns)
        assertTrue(s.playback.playing)
        assertEquals("YouTube Music", s.context.name)
        assertEquals(listOf("Ytm 2"), s.upNext.map { it.title })
        val v = voices.first { !it.gone }
        assertEquals("ytm:video000001", v.song.uri)
        assertEquals("video000001", v.song.ytm)
    }

    /** b106, user 12-13 "유튭뮤 검색 결과에도 삼점메뉴 넣기": the menu's "다음에 재생" puts the song after the playing one. */
    @Test fun aSongPutNextPlaysRightAfterThePlayingOne() {
        p.play(ytmSongs(3), 0, null, "YouTube Music")
        assertTrue(p.playNext(LocalSong.ofYtm("video00000X", "Put next", "Singer", "", 0L, "")))
        assertEquals(listOf("Put next", "Ytm 2", "Ytm 3"), store.value.upNext.map { it.title })
        assertEquals("the playing song plays on", "ytm:video000001", store.value.track?.id?.value)
        assertEquals(listOf("Ytm 1", "Put next", "Ytm 2", "Ytm 3"), p.fullQueue().map { it.title })
        p.next()
        assertEquals("ytm:video00000X", store.value.track?.id?.value)
        assertEquals(listOf("Ytm 2", "Ytm 3"), store.value.upNext.map { it.title })
    }

    @Test fun nothingIsPutNextWhileThisPlayerPlaysNothing() {
        assertFalse(p.playNext(LocalSong.ofYtm("video00000X", "Put next", "Singer", "", 0L, "")))
        assertTrue(p.fullQueue().isEmpty())
        assertTrue(store.value.upNext.isEmpty())
    }

    @Test fun aYouTubeMusicSongTakesItsLengthFromTheStream() {
        // (the row said no length; the voice knows it once prepared: 180 s)
        p.play(ytmSongs(1), 0)
        assertEquals(180_000L, store.value.track?.durationMs)
        assertEquals(180_000L, store.value.playback.durationMs)
        // (a length the row gave stays)
        p.play(listOf(LocalSong.ofYtm("video000009", "Ytm 9", "Singer", "", 213_000L, "")), 0)
        p.sync()
        assertEquals(213_000L, store.value.track?.durationMs)
    }

    @Test fun aYouTubeMusicListDoesNotRunOnIntoThePhonesLibrary() {
        val all = songs()
        library = PhoneLibrary(app, Executor { it.run() }, prefs, rows = {
            MatrixCursor(PhoneLibrary.COLUMNS).apply { all.forEach { addRow(arrayOf<Any?>(it.id, it.title, it.artist, it.album, it.albumId, it.durationMs, it.added, it.trackNo, null)) } }
        }, permitted = { true })
        library.load()
        p = player()
        p.play(ytmSongs(2), 1)
        voices.last { it.song.ytm == "video000002" && !it.gone }.playedOut()
        assertEquals("Ytm 2", store.value.track?.title)
        assertFalse(store.value.playback.playing)
    }

    // ---- YouTube Music up-next, a song's radio, the queue kept with its songs (user 12-12)

    /** The radio requests asked (seed's video id, the token), each answered when the test says. */
    private val radioAsks = ArrayList<Triple<String, String?, (List<LocalSong>, String?) -> Unit>>()
    /** The voice of the YouTube Music song the player shows (with gapless on, the next song's is opened ahead too). */
    private val ytmNow: FakeVoice get() = voices.last { !it.gone && store.value.track?.id?.value == "ytm:" + it.song.ytm }
    private fun withRadio() { p.radio = { seed, cont, done -> radioAsks += Triple(seed.ytm!!, cont, done) } }
    private fun radioSongs(from: Int, n: Int) = (from until from + n).map { LocalSong.ofYtm("radio00000$it".take(11).padEnd(11, '0'), "Radio $it", "Band", "", 200_000L, "") }

    @Test fun aYouTubeMusicListRunsOnIntoItsUpNext() {
        withRadio()
        p.play(ytmSongs(2), 0, null, "Mix")
        assertTrue("not asked before the last song", radioAsks.isEmpty())
        p.next()
        // (the last song started: its up-next asked at once, shown in the queue before it plays)
        assertEquals("video000002", radioAsks.single().first)
        assertNull(radioAsks.single().second)
        radioAsks.single().third(radioSongs(1, 3) + ytmSongs(1), "tok1")
        assertEquals(listOf("Radio 1", "Radio 2", "Radio 3"), store.value.upNext.map { it.title })
        assertEquals("Mix", store.value.context.name)
        assertEquals(ContextKind.NONE, store.value.context.kind)
        // (an autoplay song plays as "다음 자동 재생")
        voices.last { it.song.ytm == "video000002" && !it.gone }.playedOut()
        assertEquals("Radio 1", store.value.track?.title)
        assertEquals(ContextKind.AUTOPLAY, store.value.context.kind)
        assertTrue(store.value.playback.playing)
    }

    @Test fun theListEndingBeforeTheAnswerPlaysItWhenItComes() {
        withRadio()
        p.play(ytmSongs(1), 0)
        voices.last { !it.gone }.playedOut()
        assertFalse(store.value.playback.playing)
        radioAsks.last().third(radioSongs(1, 2), "")
        assertEquals("Radio 1", store.value.track?.title)
        assertTrue(store.value.playback.playing)
    }

    @Test fun noUpNextWithAutoplayOffRepeatOrASharedPlaylist() {
        withRadio()
        prefs.edit().putBoolean(LocalPlayback.PREF_AUTOPLAY, false).commit()
        p.play(ytmSongs(1), 0)
        assertTrue(radioAsks.isEmpty())
        prefs.edit().putBoolean(LocalPlayback.PREF_AUTOPLAY, true).commit()
        p.cycleRepeat()
        p.play(ytmSongs(1), 0)
        assertTrue(radioAsks.isEmpty())
        p.cycleRepeat(); p.cycleRepeat()
        p.foreign = { true }
        p.play(ytmSongs(1), 0)
        assertTrue(radioAsks.isEmpty())
        // (the phone's files never ask YouTube Music)
        p.foreign = { false }
        p.play(songs(1), 0)
        assertTrue(radioAsks.isEmpty())
    }

    @Test fun aLateAnswerForAnOldListIsDropped() {
        withRadio()
        p.play(ytmSongs(1), 0)
        p.play(songs(2), 0)
        radioAsks.single().third(radioSongs(1, 2), "")
        assertEquals(listOf("Song 2"), store.value.upNext.map { it.title })
    }

    @Test fun aSongsRadioKeepsThePlayingSongAndGoesOnPageByPage() {
        withRadio()
        p.play(ytmSongs(2), 0, null, "Mix")
        val playing = ytmNow
        p.playRadio(ytmSongs(1)[0], "Ytm 1 라디오")
        // (the song plays on, its radio takes the place of what came after it)
        assertFalse(playing.gone)
        assertEquals("Ytm 1", store.value.track?.title)
        assertEquals(ContextKind.PLAYLIST, store.value.context.kind)
        assertEquals("Ytm 1 라디오", store.value.context.name)
        assertTrue(store.value.upNext.isEmpty())
        radioAsks.last().third(radioSongs(1, 4), "tok1")
        assertEquals(4, store.value.upNext.size)
        // (a radio's songs are its own, not autoplay's; near the end, its next page)
        p.jumpUpNext(1)
        assertEquals(ContextKind.PLAYLIST, store.value.context.kind)
        assertEquals("tok1", radioAsks.last().second)
        assertEquals(2, radioAsks.size)
    }

    @Test fun aYouTubeMusicQueueComesBackAfterAStart() {
        withRadio()
        library.load()
        p.play(ytmSongs(2), 1, null, "Mix")
        radioAsks.last().third(radioSongs(1, 2), "")
        p.next()
        ytmNow.at = 42_000; p.sync(); p.saveState(true)
        val store2 = PlayerStore()
        val p2 = LocalPlayback(store2, library, prefs, open = { FakeVoice(it).also(voices::add) }, focus = focus, clock = { clock })
        p2.restore()
        assertEquals("Radio 1", store2.value.track?.title)
        assertEquals(Source.YTM, store2.value.track?.id?.source)
        assertEquals(200_000L, store2.value.track?.durationMs)
        assertEquals(42_000L, store2.value.playback.positionMs)
        assertFalse(store2.value.playback.playing)
        assertEquals(ContextKind.AUTOPLAY, store2.value.context.kind)
        assertEquals(listOf("Radio 2"), store2.value.upNext.map { it.title })
        assertEquals(listOf("Ytm 1", "Ytm 2", "Radio 1", "Radio 2"), p2.fullQueue().map { it.title })
        // ▶ opens its stream again at its place
        p2.toggle()
        val back = voices.last { it.song.ytm == "radio000001" && !it.gone }
        assertTrue(back.on)
        assertEquals(42_000L, back.at)
    }

    @Test fun aBrokenStreamIsOpenedAgainOnceAtItsPlace() {
        p.play(ytmSongs(2), 0)
        val first = ytmNow
        clock += 30_000; first.at = 30_000; p.sync()
        first.failed()
        val again = ytmNow
        assertTrue(first.gone)
        assertEquals("video000001", again.song.ytm)
        assertEquals("Ytm 1", store.value.track?.title)
        assertEquals(0, failed)
        // (a second break: held at its place, paused; never the next song, user 12-12 "스크롤 만지니 다음곡..?". Was: the
        // next song, as a file's)
        assertEquals(30_000L, again.at)
        clock += 5_000; again.at = 35_000; p.sync()
        again.failed()
        assertEquals(0, failed)
        assertEquals(1, held)
        assertEquals("Ytm 1", store.value.track?.title)
        assertFalse(store.value.playback.playing)
        assertEquals(35_000L, store.value.playback.positionMs)
        // ▶ opens it there once more
        p.toggle()
        val third = ytmNow
        assertTrue(third.on)
        assertEquals(35_000L, third.at)
    }

    /** User 12-12 recording: 怪獣の花唄 (YouTube Music) dragged to 45 %, it showed 0:00 and the next song came. */
    @Test fun aStreamThatEndsRightAfterASeekIsNotTheEndOfTheSong() {
        p.play(ytmSongs(2), 0)
        val first = ytmNow
        p.seek(81_000)
        first.completed()
        assertEquals("opened again at its place", "Ytm 1", store.value.track?.title)
        val again = ytmNow
        assertTrue(first.gone)
        assertEquals(81_000L, again.at)
        assertTrue(store.value.playback.playing)
        // (it ends early once more: held there, paused, not skipped)
        again.completed()
        assertEquals("Ytm 1", store.value.track?.title)
        assertFalse(store.value.playback.playing)
        assertEquals(81_000L, store.value.playback.positionMs)
        assertEquals(1, held)
        assertEquals(0, failed)
        // (a real end still goes on: the song played to its length)
        p.toggle()
        ytmNow.at = 179_500; clock += 1; p.sync()
        ytmNow.completed()
        assertEquals("Ytm 2", store.value.track?.title)
    }

    @Test fun theQueueComesBackPausedAfterAStart() {
        val all = songs()
        library = PhoneLibrary(app, Executor { it.run() }, prefs, rows = {
            MatrixCursor(PhoneLibrary.COLUMNS).apply { all.forEach { addRow(arrayOf<Any?>(it.id, it.title, it.artist, it.album, it.albumId, it.durationMs, it.added, it.trackNo, null)) } }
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

    /**
     * 12-25 (battery): the whole settings file was written anew every 4 s of a song, for its place alone. The place has a small
     * file of its own, and comes back as before; also from the settings of an app before this one, and never on another queue.
     */
    @Test fun theSongsPlaceIsKeptWithoutWritingAllTheSettings() {
        val place = app.getSharedPreferences("local_place_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
        val all = songs()
        library = PhoneLibrary(app, Executor { it.run() }, prefs, rows = {
            MatrixCursor(PhoneLibrary.COLUMNS).apply { all.forEach { addRow(arrayOf<Any?>(it.id, it.title, it.artist, it.album, it.albumId, it.durationMs, it.added, it.trackNo, null)) } }
        }, permitted = { true })
        library.load()
        fun player(s: PlayerStore, own: android.content.SharedPreferences) =
            LocalPlayback(s, library, prefs, open = { FakeVoice(it).also(voices::add) }, focus = focus, clock = { clock }, place = own)
        fun back(own: android.content.SharedPreferences) = PlayerStore().let { player(it, own).restore(); it.value.track?.title to it.value.playback.positionMs }
        p = player(store, place)
        p.play(library.songs, 2, "lalbum:7", "Album")
        shadowOf(Looper.getMainLooper()).idle()
        val written = ArrayList<String?>()
        val seen = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k -> written += k }
        prefs.registerOnSharedPreferenceChangeListener(seen)
        repeat(61) { now.at += 1000; clock += 1000; p.sync() }
        shadowOf(Looper.getMainLooper()).idle()
        prefs.unregisterOnSharedPreferenceChangeListener(seen)
        assertEquals("settings written in a minute of a song", emptyList<String?>(), written)
        val song = library.songs[2].title
        val (title, at) = back(place)
        assertEquals(song, title)
        assertTrue("$at", at in 57_000L..61_000L)
        // paused: exactly there
        p.toggle(); p.sync(); assertEquals(song to 61_000L, back(place))
        // the next song: the queue is kept with its place, here and there
        p.next(); assertEquals(library.songs[3].title to 0L, back(place))
        now.at = 30_000; clock += 5000; p.sync(); assertEquals(library.songs[3].title to 30_000L, back(place))
        // an app before this one kept it in the settings: there is no small file yet
        prefs.edit().putLong("lq_pos", 12_000).commit()
        assertEquals(library.songs[3].title to 12_000L, back(app.getSharedPreferences("local_place_none", Context.MODE_PRIVATE)))
        // another queue put in its place (a backup): its own place, not this song's
        prefs.edit().putInt("lq_index", 0).putLong("lq_pos", 7_000).commit()
        assertEquals(library.songs[0].title to 7_000L, back(place))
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

    /** The watch and gapless (P2): the song prepared to follow is handed over and started, not opened again. */
    @Test fun aStuckSongHandsTheGaplessNextOneOverAndStartsIt() {
        p.play(songs(), 0, "lalbum:7", "Album")
        assertEquals("gapless: the next song is opened ahead", 2, voices.size)
        val next = voices[1]
        assertFalse(next.on)
        now.at = 179_500L
        tick(4)
        assertEquals("Song 2", store.value.track?.title)
        assertTrue("the handed-over song sounds", next.on)
        assertTrue(voices[0].gone)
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

    // ---- the sound (PORT_PLAN P2, old LocalMusic F1): with the main thread's delays run by hand

    private val timers = mutableListOf<Pair<Long, () -> Unit>>()

    private fun runTimers(untilMs: Long) {
        while (true) {
            val due = timers.filter { it.first <= untilMs }.minByOrNull { it.first } ?: break
            timers.remove(due)
            clock = maxOf(clock, due.first)
            due.second()
        }
        clock = untilMs
    }

    private fun soundPlayer() = LocalPlayback(store, library, prefs, open = { FakeVoice(it).also(voices::add) }, focus = focus,
        clock = { clock }, random = { Random(7) }, sound = LocalSound(prefs), later = { ms, f -> timers += (clock + ms) to f })

    @Test fun gaplessHandsTheNextSongToThePlayer() {
        val p = soundPlayer()
        p.play(songs(3), 0)
        assertEquals("the next song is opened at once", 2, voices.size)
        assertTrue(voices[0].followed === voices[1])
        assertFalse(voices[1].on)
        // the song ends: the prepared one already plays, it becomes the playing one (nothing opened again for it)
        voices[1].on = true
        voices[0].completed()
        assertEquals("Song 2", store.value.track?.title)
        assertTrue(voices[0].gone); assertFalse(voices[1].gone)
        assertTrue(store.value.playback.playing)
        assertEquals(3, voices.size); assertTrue(voices[1].followed === voices[2])
        // the order changes: the prepared song is dropped and the right one prepared
        p.cycleRepeat(); p.cycleRepeat()   // → one: nothing follows by itself
        assertTrue(voices[2].gone); assertNull(voices[1].followed)
    }

    @Test fun gaplessWaitsWhenOffOrTheSleepTimerEndsTheSong() {
        prefs.edit().putBoolean(LocalSound.PREF_GAPLESS, false).commit()
        var p = soundPlayer()
        p.play(songs(3), 0)
        assertEquals(1, voices.size)
        prefs.edit().putBoolean(LocalSound.PREF_GAPLESS, true).commit()
        voices.clear()
        p = soundPlayer()
        var hold = true
        p.holdsNext = { hold }
        p.play(songs(3), 0)
        assertEquals("sleep timer at this song's end: nothing prepared", 1, voices.size)
        hold = false
        p.queueChanged()
        assertEquals(2, voices.size)
        // the last song with repeat off: nothing after it
        voices.clear()
        p.play(songs(3), 2)
        assertEquals(1, voices.size)
    }

    @Test fun crossfadeOverlapsTheEndAndTheNextSong() {
        prefs.edit().putInt(LocalSound.PREF_XFADE, 6).commit()
        val p = soundPlayer()
        p.play(songs(3), 0)
        assertEquals("crossfade on: no gapless hand-over", 1, voices.size)
        val a = voices[0]
        a.at = 170_000
        runTimers(clock + 600)
        assertEquals("10 s left > 6 s: not yet", 1, voices.size)
        a.at = 175_000
        runTimers(clock + 250)
        assertEquals(2, voices.size)
        val b = voices[1]
        assertEquals("Song 2", store.value.track?.title)
        assertTrue(b.on); assertTrue(a.on)
        assertEquals(0f, b.vol, 0.05f)
        runTimers(clock + 2500)
        // (2.5.2 B-5: equal power, about 0.71 each in the middle, not 0.5 + 0.5)
        assertEquals(0.707f, b.vol, 0.08f); assertEquals(0.707f, a.vol, 0.08f)
        runTimers(clock + 2600)
        assertTrue("faded out and let go", a.gone)
        assertEquals(1f, b.vol, 0f)
        assertTrue(store.value.playback.playing)
    }

    /** YouTube Music's evening out (FULL_SPEC_PLAN A5): each song by its own figure, off at first, heard as the switch is pressed. */
    @Test fun aLoudYouTubeMusicSongIsLoweredWhenAsked() {
        val (loud, quiet) = 0.7079f to 1f
        val p = soundPlayer()
        slowOpen = true
        prefs.edit().putInt(LocalSound.PREF_XFADE, 6).commit()
        p.play(ytmSongs(3), 0, null, "YouTube Music")
        val a = voices[0]
        // (what YouTube says comes with the address: the voice is open by then, and not yet prepared)
        com.oneuibook.siren.next.ytm.YtmStream.loudForTest("video000001", 3f)
        com.oneuibook.siren.next.ytm.YtmStream.loudForTest("video000002", -2f)
        a.ready()
        assertEquals("off: as it comes", 1f, a.vol, 0f)
        prefs.edit().putBoolean(LocalSound.PREF_YTM_EVEN, true).commit(); p.soundChanged()
        assertEquals("3 dB too loud: 3 dB lower", loud, a.vol, 0.001f); assertEquals(loud, a.volR, 0.001f)
        prefs.edit().putBoolean(LocalSound.PREF_YTM_EVEN, false).commit(); p.soundChanged()
        assertEquals("off again", 1f, a.vol, 0f)
        prefs.edit().putBoolean(LocalSound.PREF_YTM_EVEN, true).commit(); p.soundChanged()
        // the next one fades in beside it
        a.at = 175_000; runTimers(clock + 600)
        val b = voices[1]; b.ready()
        runTimers(clock + 2_900)
        assertTrue("both sound: ${a.vol} ${b.vol}", a.on && b.on && a.vol > 0f && b.vol > 0f)
        assertEquals("equal power, each times its own level", 1f, (a.vol / loud).let { it * it } + (b.vol / quiet).let { it * it }, 0.03f)
        runTimers(clock + 4_000)
        assertEquals("a quiet one is not made louder", quiet, b.vol, 0f)
    }

    /** The figure is not there when the voice is given its level: it has it before it is heard. */
    @Test fun aYouTubeMusicSongIsLoweredBeforeItIsHeard() {
        prefs.edit().putBoolean(LocalSound.PREF_YTM_EVEN, true).commit()
        slowOpen = true
        val p = soundPlayer()
        p.play(listOf(LocalSong.ofYtm("video00000L", "Loud", "Singer", "", 0L, "")), 0, null, "YouTube Music")
        val a = voices[0]
        assertEquals(1f, a.vol, 0f)
        com.oneuibook.siren.next.ytm.YtmStream.loudForTest("video00000L", 6f)
        a.ready()
        assertEquals(0.5012f, a.vol, 0.001f)
    }

    @Test fun crossfadeOnShortSongsIsAThirdAndASkipEndsIt() {
        prefs.edit().putInt(LocalSound.PREF_XFADE, 6).commit()
        val p = soundPlayer()
        p.play(songs(3), 0)
        val a = voices[0]
        a.dur = 9_000; a.at = 5_000
        runTimers(clock + 250)
        assertEquals("a third of 9 s is 3 s: 4 s left is too early", 1, voices.size)
        a.at = 6_500
        runTimers(clock + 250)
        assertEquals(2, voices.size)
        p.next()
        assertTrue("⏭ ends the fade at once", a.gone)
        assertEquals("Song 3", store.value.track?.title)
        // songs under 3 s: never
        val c = voices.last()
        c.dur = 2_400; c.at = 2_000
        runTimers(clock + 1000)
        assertEquals("Song 3", store.value.track?.title)
    }

    @Test fun softPauseShowsPausedAtOnceAndFadesFirst() {
        prefs.edit().putBoolean(LocalSound.PREF_FADE_PAUSE, true).putBoolean(LocalSound.PREF_GAPLESS, false).commit()
        val p = soundPlayer()
        p.play(songs(2), 0)
        val v = voices[0]
        p.toggle()
        assertFalse("paused on screen at once", store.value.playback.playing)
        assertTrue("still sounding while it fades", v.on)
        runTimers(clock + 140)
        assertTrue(v.vol in 0.05f..0.95f)
        runTimers(clock + 200)
        assertFalse(v.on); assertEquals(1f, v.vol, 0f)
        // play: from silence up over 280 ms
        p.toggle()
        assertTrue(v.on); assertTrue(store.value.playback.playing)
        assertEquals(0f, v.vol, 0f)
        runTimers(clock + 300)
        assertEquals(1f, v.vol, 0f)
        // off: at once
        prefs.edit().putBoolean(LocalSound.PREF_FADE_PAUSE, false).commit()
        p.toggle()
        assertFalse(v.on)
    }

    @Test fun balanceReplayGainAndTheSleepLevelMultiply() {
        prefs.edit().putInt(LocalSound.PREF_BALANCE, 20).putBoolean(ReplayGain.PREF, true).putBoolean(LocalSound.PREF_GAPLESS, false).commit()
        ReplayGain.putForTest("content://media/external/audio/media/1", ReplayGain.Tags(-6.0206f, null, null, null))
        val p = soundPlayer()
        p.play(songs(2), 0)
        val v = voices[0]
        assertEquals(0.4f, v.vol, 0.001f); assertEquals(0.5f, v.volR, 0.001f)
        p.setLevel(0.5f)
        assertEquals(0.2f, v.vol, 0.001f); assertEquals(0.25f, v.volR, 0.001f)
        prefs.edit().putInt(LocalSound.PREF_BALANCE, 0).putBoolean(ReplayGain.PREF, false).commit()
        p.soundChanged()
        assertEquals(0.5f, v.vol, 0.001f); assertEquals(0.5f, v.volR, 0.001f)
        ReplayGain.clearForTest()
    }

    // ---------------------------------------------------------------- 유선 무손실 (docs/WIRED_LOSSLESS_PLAN.md 13.3)

    private class Wired(override var acting: Boolean = false, override var near: Boolean = false, override var pausesUnplugged: Boolean = false) : WiredRules

    @Test fun wiredLosslessLeavesTheSongsLevelAlone() {
        prefs.edit().putInt(LocalSound.PREF_BALANCE, 50).putBoolean(LocalSound.PREF_FADE_PAUSE, true).commit()
        val w = Wired()
        val p = soundPlayer()
        p.wired = w
        p.play(songs(), 0)
        val v = now
        assertEquals(0.5f, v.vol, 0.001f); assertEquals(1f, v.volR, 0.001f)
        w.acting = true
        p.soundChanged()
        assertEquals("no balance", 1f, v.vol, 0f); assertEquals(1f, v.volR, 0f)
        p.setLevel(0.3f)
        assertEquals("nor the sleep timer's level", 1f, v.vol, 0f)
        p.toggle()
        assertFalse("a pause without a fade is one at once", v.on)
        w.acting = false
        p.soundChanged()
        assertEquals("all of it again", 0.15f, v.vol, 0.001f)
        assertEquals("the settings are kept", 50, prefs.getInt(LocalSound.PREF_BALANCE, 0))
    }

    @Test fun wiredLosslessJoinsSongsInsteadOfCrossfading() {
        prefs.edit().putInt(LocalSound.PREF_XFADE, 6).commit()
        val w = Wired(acting = true, near = true)
        val p = soundPlayer()
        p.wired = w
        p.play(songs(), 0)
        assertEquals("the next song is opened to follow", 2, voices.size)
        val a = voices[0]
        a.at = 176_000
        runTimers(clock + 600)
        assertFalse("no crossfade near the end", voices[1].on)
        assertEquals(1f, a.vol, 0f)
        // the song that plays does not take part (its rate is not offered), the next of the user's own may
        w.acting = false
        p.queueChanged()
        a.at = 177_000
        runTimers(clock + 600)
        assertFalse(voices.drop(1).any { it.on })
        // no USB device: the crossfade as set
        w.near = false
        p.queueChanged()
        a.at = 177_500
        runTimers(clock + 600)
        assertTrue("it crossfades again", voices.last().on)
    }

    @Test fun wiredLosslessAlwaysPausesWhenThePlugIsPulled() {
        prefs.edit().putBoolean(LocalPlayback.PREF_UNPLUG, false).commit()
        val w = Wired()
        val p = soundPlayer()
        p.wired = w
        p.play(songs(), 0)
        p.onNoisy()
        assertTrue("the setting says to go on", now.on)
        w.pausesUnplugged = true
        p.onNoisy()
        assertFalse(now.on)
    }

    // ---------------------------------------------------------------- 2.5.2 B-5: crossfade exceptions

    /** Song 1 near its end with a 6 s crossfade on; returns the player and the first song's voice. */
    private fun nearTheEnd(): Pair<LocalPlayback, FakeVoice> {
        prefs.edit().putInt(LocalSound.PREF_XFADE, 6).commit()
        val p = soundPlayer()
        p.play(songs(3), 0)
        val a = voices[0]
        a.at = 175_000
        return p to a
    }

    @Test fun anIncomingSongThatFailsToOpenGivesTheOldSongBackAndItEndsTheNormalWay() {
        val (p, a) = nearTheEnd()
        p.onFailed = { failed++ }
        slowOpen = true
        runTimers(clock + 250)
        assertEquals("Song 2", store.value.track?.title)
        val b = voices[1]
        b.failed()
        assertEquals("back to the song that still sounds", "Song 1", store.value.track?.title)
        assertEquals(175_000L, store.value.playback.positionMs)
        assertTrue(store.value.playback.playing)
        assertFalse(a.gone); assertTrue(a.on); assertTrue(b.gone)
        assertEquals(1f, a.vol, 0f)
        assertEquals(1, failed)
        // no second try every tick: the song ends the normal way
        runTimers(clock + 1000)
        assertEquals(2, voices.size)
        slowOpen = false
        a.completed()
        assertEquals("Song 2", store.value.track?.title)
        assertEquals(3, voices.size)
    }

    @Test fun aNextSongThatCannotBeOpenedIsNotTriedEveryTick() {
        prefs.edit().putInt(LocalSound.PREF_XFADE, 6).commit()
        var refuse = false
        val p = LocalPlayback(store, library, prefs, open = { if (refuse) null else FakeVoice(it).also(voices::add) }, focus = focus,
            clock = { clock }, random = { Random(7) }, sound = LocalSound(prefs), later = { ms, f -> timers += (clock + ms) to f })
        p.play(songs(3), 0)
        voices[0].at = 175_000
        refuse = true
        runTimers(clock + 2000)
        assertEquals("Song 1", store.value.track?.title)
        assertTrue(store.value.playback.playing)
        assertEquals(1, voices.size)
    }

    @Test fun aPauseBeforeTheIncomingSongAnswersPausesTheSongThatSounds() {
        val (p, a) = nearTheEnd()
        slowOpen = true
        runTimers(clock + 250)
        val b = voices[1]
        p.toggle()
        assertEquals("Song 1", store.value.track?.title)
        assertFalse(store.value.playback.playing)
        assertFalse(a.on); assertFalse(a.gone)
        assertTrue(b.gone)
        // the late answer of the dropped song starts nothing
        b.ready()
        assertFalse(b.on)
        assertFalse(store.value.playback.playing)
        // ▶ goes on with Song 1, which then ends the normal way
        slowOpen = false
        p.toggle()
        assertTrue(a.on)
        assertEquals("Song 1", store.value.track?.title)
    }

    @Test fun aPauseInTheMiddleOfTheCrossfadeKeepsTheNewSong() {
        val (p, a) = nearTheEnd()
        runTimers(clock + 250)
        val b = voices[1]
        runTimers(clock + 2000)
        p.toggle()
        assertTrue("the old song is let go", a.gone)
        assertFalse(b.on)
        assertEquals("Song 2", store.value.track?.title)
        assertFalse(store.value.playback.playing)
        p.toggle()
        assertTrue(b.on)
        assertEquals(1f, b.vol, 0f)
    }

    @Test fun focusLossBeforeTheIncomingSongAnswersAlsoGoesBack() {
        val (p, a) = nearTheEnd()
        slowOpen = true
        runTimers(clock + 250)
        p.pauseNow()
        assertEquals("Song 1", store.value.track?.title)
        assertFalse(a.on); assertFalse(a.gone)
        assertTrue(voices[1].gone)
    }

    @Test fun aNewListDuringTheCrossfadeLetsBothSongsGo() {
        val (p, a) = nearTheEnd()
        slowOpen = true
        runTimers(clock + 250)
        val b = voices[1]
        slowOpen = false
        p.play(songs(4), 3)
        assertTrue(a.gone); assertTrue(b.gone)
        assertEquals("Song 4", store.value.track?.title)
    }

    @Test fun noCrossfadeAtTheEndOfTheQueue() {
        prefs.edit().putInt(LocalSound.PREF_XFADE, 6).commit()
        val p = soundPlayer()
        p.play(songs(2), 1)
        voices[0].at = 175_000
        runTimers(clock + 1000)
        assertEquals(1, voices.size)
    }

    // ---- NS3: a music server's songs while it is away (plan 4: dimmed, passed over, said when tapped)

    private fun served(vararg net: Int) = songs(5).map { if (it.id.toInt() in net) it.copy(id = 0, net = "0a1b2c3d.${it.id}", uri = "net:0a1b2c3d.${it.id}") else it }
    private val shownTitle get() = store.value.track?.title

    @Test fun songsOfAServerThatIsAwayArePassedOver() {
        var said = 0; var away = true
        val ahead = ArrayList<String>()
        p.playable = { it.net == null || !away }
        p.onUnreachable = { said++ }
        p.onAhead = { t, n, _ -> ahead += "${t.title}>${n?.title}" }
        val l = served(2, 3, 5)
        p.play(l, 0)
        assertEquals("Song 1>Song 4", ahead.last())
        now.playedOut()
        assertEquals("Song 4", shownTitle)
        p.prevTrack(); assertEquals("Song 1", shownTitle)
        p.next(); assertEquals("Song 4", shownTitle)
        p.next(); assertEquals("round to the first that plays", "Song 1", shownTitle)
        // (tapped in the queue: said, what plays plays on)
        p.jumpUpNext(0); assertEquals("Song 1", shownTitle); assertEquals(1, said)
        // (the server is back)
        away = false
        p.next(); assertEquals("Song 2", shownTitle)
    }

    @Test fun aDimmedSongTappedInAListIsSaid() {
        var said = 0
        p.playable = { it.net == null }
        p.onUnreachable = { said++ }
        val l = served(2, 3)
        fun tapped(list: List<LocalSong>, i: Int, shuffle: Boolean = false) = p.brain.playPhone(list.map { it.core() }, i, null, null, shuffle)
        tapped(l, 0); assertEquals(0, said); assertEquals("Song 1", shownTitle)
        tapped(l, 1); assertEquals(1, said); assertEquals("what plays plays on", "Song 1", shownTitle)
        tapped(l, 1, shuffle = true)
        assertEquals("a shuffle takes another song", 1, said)
        assertNull(l.first { it.title == shownTitle }.net)
        tapped(l.subList(1, 3), 0, shuffle = true); assertEquals(2, said)
    }

    @Test fun anAlbumWhoseRestIsAwayStopsAtItsEnd() {
        prefs.edit().putBoolean(LocalPlayback.PREF_AUTOPLAY, false).commit()
        p.playable = { it.net == null }
        p.play(served(2, 3, 4, 5), 0)
        now.playedOut()
        assertEquals("Song 1", shownTitle); assertFalse(store.value.playback.playing)
    }

    @Test fun aServerFoundGoneWhileASongOpensGoesOnWithTheNext() {
        var away = false; var said = 0
        slowOpen = true
        p.playable = { it.net == null || !away }
        p.onUnreachable = { said++ }
        p.play(served(1, 2), 0)
        assertEquals("Song 1", shownTitle)
        away = true
        voices.last().failed()
        assertEquals("Song 3", shownTitle); assertEquals(1, said); assertEquals(0, failed)
    }
}
