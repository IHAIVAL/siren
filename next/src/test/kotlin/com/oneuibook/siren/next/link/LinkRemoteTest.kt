package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Added
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.OutputDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Siren 링크 §5: the router's third way, and this device shown as another's remote (the whole app, no network). */
@RunWith(RobolectricTestRunner::class)
class LinkRemoteTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    private class Fake : PlayRouter.Remote {
        override var on = true
        val log = ArrayList<String>()
        override fun cmd(c: String, arg: Long) { log += "$c $arg" }
        override fun playSpotify(contextUri: String?, uris: List<String>, index: Int) { log += "spotify $contextUri ${uris.size} $index" }
        override fun playDevice(list: List<LocalSong>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { log += "device ${list.size} $index $sourceTitle" }
        override fun playRadio(seed: LocalSong, name: String) { log += "radio ${seed.ytm} $name" }
    }

    @Test fun whileARemoteEveryButtonAndPlayGoesThere() {
        val a = app
        val f = Fake()
        a.play.remote = f
        val before = a.store.value
        a.play.toggle(); a.play.next(); a.play.previous(); a.play.seek(42_000); a.play.toggleShuffle(); a.play.cycleRepeat()
        a.play.playContext("spotify:album:x", "spotify:track:b", listOf("spotify:track:a", "spotify:track:b"), 0)
        a.play.playUris(listOf("spotify:track:a"), 0)
        val ytm = LocalSong.ofYtm("abcdefghijk", "Idol", "YOASOBI", "", 213_000, "")
        a.play.playLocal(listOf(ytm, ytm), 1, null, "Mix")
        a.play.playYtmRadio(ytm, "Idol 라디오")
        assertEquals(Added.NO, a.play.enqueue(UnifiedPlaylists.Entry.fromTrack(ytm.track())!!, true))
        assertEquals(listOf("toggle 0", "next 0", "prev 0", "seek 42000", "shuffle 0", "repeat 0",
            "spotify spotify:album:x 2 1", "spotify null 1 0", "device 2 1 Mix", "radio abcdefghijk Idol 라디오"), f.log)
        // (nothing started here)
        assertEquals(before.track, a.store.value.track)
        assertFalse(a.store.value.playback.playing)
        // off: the router is its own again
        f.on = false
        a.play.seek(1)
        assertEquals(10, f.log.size)
    }

    @Test fun anotherDevicesStateIsShownAndItsButtonsAnswerAtOnce() {
        val a = app
        val tab = Peer("bbbbbbbb2", "탭 S10+", "TABLET")
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000),
            LinkSong("ytm", "bbcdefghijk", "夜に駆ける", "YOASOBI", durationMs = 261_000)), playing = true, atMs = System.currentTimeMillis())
        a.link.remote.begin(tab, s)
        assertTrue(a.link.remote.on)
        assertEquals(OutputDevice.Kind.SIREN, a.store.value.output.kind)
        assertEquals("Idol", a.store.value.track!!.title)
        assertEquals(listOf("夜に駆ける"), a.store.value.upNext.map { it.title })
        assertTrue(a.store.value.playback.playing)
        // ⏸ on the remote: shown paused at once (the tablet answers with its own state)
        a.play.toggle()
        assertFalse(a.store.value.playback.playing)
        // this phone's own player writing does not show through
        a.store.update { it.copy(track = null) }
        assertEquals("Idol", a.store.value.track!!.title)
        a.link.remote.end(false)
        assertFalse(a.link.remote.on)
        assertEquals(OutputDevice.Kind.THIS_PHONE, a.store.value.output.kind)
    }
}
