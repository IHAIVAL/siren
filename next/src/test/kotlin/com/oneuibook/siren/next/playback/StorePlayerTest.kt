package com.oneuibook.siren.next.playback

import androidx.media3.common.DeviceInfo
import androidx.media3.common.Player
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** The media session shows the store and hands its buttons to the source. */
@RunWith(RobolectricTestRunner::class)
class StorePlayerTest {
    private var state = PlayerState(
        track = Track(TrackId("spotify:T"), "Song", "Artist", "Album", 200_000),
        playback = Playback(playing = false, positionMs = 1000, durationMs = 200_000),
    )
    private val calls = mutableListOf<String>()
    private val controls = object : PlayerControls {
        override fun toggle() { calls += "toggle"; state = state.copy(playback = state.playback.copy(playing = !state.playback.playing)) }
        override fun next() { calls += "next" }
        override fun previous() { calls += "previous" }
        override fun seek(ms: Long) { calls += "seek $ms" }
        override fun toggleShuffle() { calls += "shuffle" }
        override fun cycleRepeat() {
            calls += "repeat"
            state = state.copy(repeat = when (state.repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF })
        }
    }

    @Test fun showsTheStoreAndForwardsButtons() {
        val p = StorePlayer({ state }, controls)
        assertEquals("Song", p.mediaMetadata.title.toString())
        assertEquals(Player.STATE_READY, p.playbackState)
        p.play(); ShadowLooper.idleMainLooper()
        p.seekToNext(); p.seekToPrevious(); p.seekTo(5000)
        p.repeatMode = Player.REPEAT_MODE_ONE
        ShadowLooper.idleMainLooper()
        assertEquals(listOf("toggle", "next", "previous", "seek 5000", "repeat", "repeat"), calls)
        assertEquals(RepeatMode.ONE, state.repeat)
    }

    /** 12-23 (워치 시스템 컨트롤러 사진): what the phone's session tells every controller outside, the watch's among them. */
    @Test fun otherControllersAreOfferedPreviousAndNext() {
        val c = org.robolectric.RuntimeEnvironment.getApplication()
        val s = androidx.media3.session.MediaSession.Builder(c, StorePlayer({ state }, controls)).setId("skips").build()
        ShadowLooper.idleMainLooper()
        // (Robolectric keeps nothing of a platform session: what Media3 is about to give it, for its own player)
        fun Any.ask(name: String, vararg args: Pair<Class<*>, Any>): Any = generateSequence<Class<*>>(javaClass) { it.superclass }.flatMap { it.declaredMethods.toList() }
            .first { it.name == name && it.parameterTypes.toList() == args.map { a -> a.first } }.apply { isAccessible = true }.invoke(this, *args.map { it.second }.toTypedArray())!!
        val impl = s.ask("getImpl")
        val player = impl.ask("getPlayerWrapper")
        val told = impl.ask("getMediaSessionLegacyStub").ask("createPlaybackStateCompat", player.javaClass to player).ask("getActions") as Long
        val want = android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT or android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS or android.media.session.PlaybackState.ACTION_PLAY_PAUSE
        assertEquals(want, told and want)
        s.release()
    }

    /**
     * User 12-25: as a remote the session says that the sound is elsewhere, with a volume nobody can turn from here. Android
     * gives the volume keys to no such session (MediaSessionRecord.canHandleVolumeKey), so they stay the phone's own.
     */
    @Test fun aRemotesSessionSaysTheSoundIsElsewhereAndTakesNoVolumeKeys() {
        val p = StorePlayer({ state }, controls)
        val volume = listOf(Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS, Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS) +
            @Suppress("DEPRECATION") listOf(Player.COMMAND_ADJUST_DEVICE_VOLUME, Player.COMMAND_SET_DEVICE_VOLUME)
        assertEquals(DeviceInfo.PLAYBACK_TYPE_LOCAL, p.deviceInfo.playbackType)
        for (kind in listOf(OutputDevice.Kind.SIREN, OutputDevice.Kind.CONNECT)) {
            state = state.copy(output = OutputDevice("tab", "Tab S10+", kind)); p.changed(); ShadowLooper.idleMainLooper()
            assertEquals(DeviceInfo.PLAYBACK_TYPE_REMOTE, p.deviceInfo.playbackType)
            assertTrue(volume.none { p.isCommandAvailable(it) })
        }
        // (what Media3 makes of it for the platform's session)
        val wrapper = Class.forName("androidx.media3.session.PlayerWrapper")
        fun told(): Any? {
            val s = androidx.media3.session.MediaSession.Builder(org.robolectric.RuntimeEnvironment.getApplication(), p).setId("volume").build()
            val impl = s.javaClass.getDeclaredMethod("getImpl").apply { isAccessible = true }.invoke(s)!!
            val player = generateSequence<Class<*>>(impl.javaClass) { it.superclass }.firstNotNullOf { c -> c.declaredMethods.firstOrNull { it.name == "getPlayerWrapper" } }.apply { isAccessible = true }.invoke(impl)
            return Class.forName("androidx.media3.session.MediaSessionLegacyStub").getDeclaredMethod("createVolumeProviderCompat", wrapper).apply { isAccessible = true }.invoke(null, player).also { s.release() }
        }
        val provider = (told()!!.let { v -> v.javaClass.getMethod("getVolumeProvider").invoke(v) }) as android.media.VolumeProvider
        assertEquals(android.media.VolumeProvider.VOLUME_CONTROL_FIXED, provider.volumeControl)
        state = state.copy(output = OutputDevice.THIS_PHONE); p.changed(); ShadowLooper.idleMainLooper()
        assertEquals("a local session as ever", null, told())
    }

    @Test fun theLockScreenLineTakesTheArtistRowUnderTheTitle() {
        // (2.5.2 B-3) "♪ line" in the artist's place, "title · artist" as the display title; title and album stay
        val p = StorePlayer({ state }, controls)
        assertEquals("Artist", p.mediaMetadata.artist.toString())
        p.lyricLine = { "a sung line" }
        p.changed(); ShadowLooper.idleMainLooper()
        assertEquals("♪ a sung line", p.mediaMetadata.artist.toString())
        assertEquals("Song", p.mediaMetadata.title.toString())
        assertEquals("Album", p.mediaMetadata.albumTitle.toString())
        assertEquals("Song · Artist", p.mediaMetadata.displayTitle.toString())
        p.lyricLine = { null }
        p.changed(); ShadowLooper.idleMainLooper()
        assertEquals("the song's artist comes back", "Artist", p.mediaMetadata.artist.toString())
        assertEquals("no display title without a line", null, p.mediaMetadata.displayTitle)
    }

    @Test fun aNewLyricLineKeepsTheSameArtAndTheSameSong() {
        // (2.7.0, user 12-12 "가사 바뀔때마다 앨범아트가 다시 로딩됨") only the text may change per line: the art's
        // address (what Media3's bitmap cache keys on, so the same bitmap is handed out) and the song's id stay, and no
        // song change is reported. The lock screen's own re-draw on a text change is the system's (AOSP
        // MediaControlPanel.bindSongMetadata → bindArtworkAndColors), not something this player sends.
        state = state.copy(track = state.track!!.copy(artUrl = "https://i.scdn.co/image/abc"))
        val p = StorePlayer({ state }, controls)
        val transitions = mutableListOf<Int>()
        p.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { transitions += reason }
        })
        val art = p.mediaMetadata.artworkUri
        val id = p.currentMediaItem!!.mediaId
        assertEquals("https://i.scdn.co/image/abc", art.toString())
        for (line in listOf("first line", "second line", null, "third line")) {
            p.lyricLine = { line }
            p.changed(); ShadowLooper.idleMainLooper()
            assertEquals("same art address for line $line", art, p.mediaMetadata.artworkUri)
            assertEquals(null, p.mediaMetadata.artworkData)
            assertEquals(id, p.currentMediaItem!!.mediaId)
        }
        assertEquals("no song change for a new line", emptyList<Int>(), transitions)
        // (an on-device song's key: the picture's own address, the same on every line)
        state = state.copy(track = state.track!!.copy(id = TrackId("local:7"), artUrl = "content://media/external/audio/albumart/3#song=7"))
        p.changed(); ShadowLooper.idleMainLooper()
        val localArt = p.mediaMetadata.artworkUri
        p.lyricLine = { "a line" }
        p.changed(); ShadowLooper.idleMainLooper()
        assertEquals("content://media/external/audio/albumart/3", localArt.toString())
        assertEquals(localArt, p.mediaMetadata.artworkUri)
    }

    /** 12-25 (battery): the place is told when it is another than everyone's own clock has it, and not otherwise. */
    @Test fun thePlaceIsToldOnlyWhenItIsNotWhereItWouldBe() {
        val clock = { android.os.SystemClock.elapsedRealtime() }
        fun report(at: Long, playing: Boolean = true) { state = state.copy(playback = Playback(playing, at, clock(), durationMs = 200_000)) }
        report(1000)
        val t0 = clock() - 1000
        val p = StorePlayer({ state }, controls)
        val told = mutableListOf<Long>()
        val all = mutableListOf<Int>()
        p.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) { told += newPosition.positionMs }
            override fun onEvents(player: Player, events: Player.Events) { all += events.size() }
        })
        fun pass(ms: Long) = ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
        fun step(offBy: Long) { pass(4000); report(clock() - t0 + offBy); p.changed(); pass(0) }
        // reports close to the clock, to both sides: nothing at all goes out
        for (d in listOf(0L, 120L, -200L, 300L, -90L)) step(d)
        assertEquals("nothing is sent while the song plays on", emptyList<Int>(), all)
        // many small steps to one side: told once they add up to half a second, and again from there
        for (d in listOf(150L, 300L, 450L)) step(d)
        assertEquals(0, told.size)
        step(600)
        assertEquals(1, told.size)
        assertEquals(clock() - t0 + 600, told[0])
        for (d in listOf(700L, 900L, 1050L)) step(d)
        assertEquals("from the place told last", 1, told.size)
        step(1150)
        assertEquals(2, told.size)
        // a real jump is told at once, once
        step(31_150)
        assertEquals(3, told.size)
        step(31_200)
        assertEquals(3, told.size)
        // ⏸: told with the pause, at its place
        report(clock() - t0 + 31_200, playing = false)
        val sent = all.size
        p.changed(); pass(0)
        assertEquals(sent + 1, all.size)
        assertEquals(3, told.size)
    }

    @Test fun anotherSongStartsItsPlaceAnew() {
        val a = SessionPlace()
        fun at(ms: Long, now: Long, playing: Boolean = true) = Playback(playing, ms, now, durationMs = 200_000)
        assertEquals(false, a.off("one", at(0, 0), 0))
        assertEquals(true, a.off("one", at(4700, 4000), 4000))
        // (another song, nothing, ▶ again: these tell the place themselves)
        assertEquals(false, a.off("two", at(700, 5000), 5000))
        assertEquals(false, a.off("two", at(1700, 6000), 6000))
        assertEquals(false, a.off(null, Playback(), 7000))
        assertEquals(false, a.off("two", at(5000, 8000), 8000))
        assertEquals(false, a.off("two", at(5700, 8000, playing = false), 8000))
        assertEquals(false, a.off("two", at(6100, 8000), 9000))
    }

    /** Media3's own word every 3 seconds is off ([SessionPlace]). */
    @Test fun theSessionSendsNothingOnAClock() {
        val c = org.robolectric.Robolectric.buildService(PlaybackService::class.java).create()
        fun Any.field(name: String): Any = generateSequence<Class<*>>(javaClass) { it.superclass }.flatMap { it.declaredFields.toList() }
            .first { it.name == name }.apply { isAccessible = true }.get(this)!!
        val session = c.get().field("session")
        assertEquals(false, session.field("impl").field("isPeriodicPositionUpdateEnabled"))
        c.destroy()
    }

    @Test fun nothingPlayingIsIdle() {
        state = PlayerState(output = OutputDevice.THIS_PHONE)
        assertTrue(StorePlayer({ state }, controls).playbackState == Player.STATE_IDLE)
    }
}
