package com.oneuibook.siren.next.local

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Looper
import com.oneuibook.siren.next.output.LocalRoutes
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.ytm.YtmAudio
import com.oneuibook.siren.next.ytm.YtmStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.ShadowMediaPlayer
import java.util.concurrent.ConcurrentHashMap

/**
 * 3.7.4: a YouTube Music song opened after an output was picked plays there too. The platform's player drops an output it
 * is given before its data source without a word; [Player] does the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [LocalVoiceOutputTest.Player::class])
class LocalVoiceOutputTest {
    @Implements(MediaPlayer::class)
    class Player : ShadowMediaPlayer() {
        @RealObject lateinit var real: MediaPlayer
        var sourced = false
        var device: AudioDeviceInfo? = null
        var routed: AudioDeviceInfo? = null
        var refuses = false
        var plays = false
        init { made += this }

        @Implementation public override fun setDataSource(source: MediaDataSource?) { sourced = true }
        @Implementation public override fun prepareAsync() {}
        @Implementation fun setPreferredDevice(d: AudioDeviceInfo?): Boolean {
            if (!sourced || refuses) return false
            device = d; return true
        }
        @Implementation fun getRoutedDevice(): AudioDeviceInfo? = routed
        @Implementation public override fun isPlaying(): Boolean = plays
        @Implementation public override fun start() { plays = true }
    }

    companion object { val made = ArrayList<Player>() }

    private val c: Context = RuntimeEnvironment.getApplication()
    private val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val speaker = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build()
    private val buds = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()
    private val voices = ArrayList<Voice>()

    @Suppress("UNCHECKED_CAST")
    private fun remember(id: String) {
        val f = YtmStream::class.java.getDeclaredField("cache").apply { isAccessible = true }
        (f.get(YtmStream) as ConcurrentHashMap<String, YtmAudio>)[id] =
            YtmAudio(id, "https://r1.googlevideo.com/$id", 140, "audio/mp4; codecs=\"mp4a.40.2\"", 130, 1000L, 44.1f, 200_000L, "T", "ua", System.currentTimeMillis() + 3_600_000)
    }

    /** A song of YouTube Music opened and, with [ready], prepared to play. */
    private fun open(id: String, ready: Boolean = true): Player {
        remember(id)
        val v = LocalVoice.openStream(c, { it.run() }) { YtmStream.resolve(id)?.let { bytes() } }
        voices += v
        val p = made.last()
        v.prepare(0, true, {}, {}, {})
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(p.sourced)
        if (ready) { p.ready(); v.start() }
        return p
    }

    private fun bytes() = object : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int) = -1
        override fun getSize() = 0L
        override fun close() {}
    }

    private fun Player.ready() {
        val l = ShadowMediaPlayer::class.java.getDeclaredField("preparedListener").apply { isAccessible = true }.get(this) as MediaPlayer.OnPreparedListener
        l.onPrepared(real)
    }

    @Before fun clean() { made.clear(); LocalVoice.prefer(null) }
    @After fun away() { voices.forEach { it.release() }; LocalVoice.prefer(null); LocalVoice.routed = null }

    @Test fun theNextSongKeepsThePickedOutput() {
        val first = open("aaaaaaaaaaa")
        assertNull("nothing picked: where the system says", first.device)
        assertTrue(LocalVoice.prefer(buds))
        assertSame("the song playing", buds, first.device)
        assertSame("and the one after it", buds, open("bbbbbbbbbbb").device)
        LocalVoice.prefer(null)
        assertNull(first.device)
        assertNull(open("ccccccccccc").device)
    }

    @Test fun aSongWaitingForItsAddressTakesThePickWhenItComes() {
        remember("ddddddddddd")
        var late: Runnable? = null
        val v = LocalVoice.openStream(c, { late = it }) { YtmStream.resolve("ddddddddddd")?.let { bytes() } }
        voices += v
        val p = made.last()
        v.prepare(0, false, {}, {}, {})
        assertTrue("one without a source yet is no refusal", LocalVoice.prefer(buds))
        assertNull(p.device)
        late!!.run(); shadowOf(Looper.getMainLooper()).idle()
        assertSame(buds, p.device)
    }

    /** 3.8.0: a music server's song has its data source late too. */
    @Test fun aMusicServersSongKeepsThePickedOutput() {
        assertTrue(LocalVoice.prefer(buds))
        val v = LocalVoice.openStream(c, { it.run() }) { bytes() }
        voices += v
        v.prepare(0, false, {}, {}, {})
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(buds, made.last().device)
    }

    @Test fun theLabelIsWhereTheSongReallyGoes() {
        shadowOf(am).setOutputDevices(listOf(speaker, buds))
        val r = LocalRoutes(c, null)
        r.localSong = { true }
        val p = open("eeeeeeeeeee")
        p.routed = buds
        r.prefer(r.now.value.routes.first { it.kind == OutputDevice.Kind.THIS_PHONE })
        assertEquals("still the buds: not said to be the speaker", OutputDevice.Kind.BLUETOOTH, r.now.value.current?.kind)
        p.routed = speaker
        r.read()
        assertEquals(OutputDevice.Kind.THIS_PHONE, r.now.value.current?.kind)
    }

    @Test fun aRefusedOutputIsLetGo() {
        shadowOf(am).setOutputDevices(listOf(speaker, buds))
        val r = LocalRoutes(c, null)
        r.localSong = { true }
        val p = open("fffffffffff")
        p.refuses = true
        r.prefer(r.now.value.routes.first { it.kind == OutputDevice.Kind.BLUETOOTH })
        assertNull(r.preferredId)
        assertEquals(c.getString(com.oneuibook.siren.next.R.string.output_cannot_switch), org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
    }
}
