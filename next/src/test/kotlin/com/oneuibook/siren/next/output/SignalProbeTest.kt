package com.oneuibook.siren.next.output

import android.content.Context
import android.hardware.usb.UsbConfiguration
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Looper
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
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
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.AudioProfileBuilder
import org.robolectric.shadows.ShadowAudioManager
import java.io.File
import java.util.concurrent.Executors

/** docs/WIRED_LOSSLESS_PLAN.md W1: what the page asks the phone, and that it only asks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SignalProbeTest.Offers::class])
class SignalProbeTest {
    /** The phone's answer about the wired gear, and a trap for the calls that would change something. */
    @Implements(AudioManager::class)
    class Offers : ShadowAudioManager() {
        @Implementation(minSdk = 34) protected fun getSupportedMixerAttributes(@Suppress("UNUSED_PARAMETER") d: AudioDeviceInfo): List<AudioMixerAttributes> = answer()
        @Implementation(minSdk = 34) protected fun getPreferredMixerAttributes(@Suppress("UNUSED_PARAMETER") a: AudioAttributes, @Suppress("UNUSED_PARAMETER") d: AudioDeviceInfo): AudioMixerAttributes? = null
        @Implementation(minSdk = 34) protected fun setPreferredMixerAttributes(@Suppress("UNUSED_PARAMETER") a: AudioAttributes, @Suppress("UNUSED_PARAMETER") d: AudioDeviceInfo, @Suppress("UNUSED_PARAMETER") m: AudioMixerAttributes): Boolean { set++; return true }
        @Implementation(minSdk = 34) protected fun clearPreferredMixerAttributes(@Suppress("UNUSED_PARAMETER") a: AudioAttributes, @Suppress("UNUSED_PARAMETER") d: AudioDeviceInfo): Boolean { set++; return true }
        @Implementation(minSdk = 28) public override fun getStreamVolumeDb(stream: Int, index: Int, device: Int): Float = db?.invoke(index) ?: super.getStreamVolumeDb(stream, index, device)
        companion object { var answer: () -> List<AudioMixerAttributes> = { emptyList() }; var set = 0; var db: ((Int) -> Float)? = null }
    }

    private val app = (RuntimeEnvironment.getApplication() as SirenApp).also {
        it.noSession = true
        // (no lyrics looked up on the network for the made-up songs)
        it.lyrics = LyricsStore(File(it.cacheDir, "signal_lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
    }
    private val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val probe = SignalProbe(app)
    private fun facts() = probe.read(probe.song())

    private fun format(hz: Int, encoding: Int) = AudioFormat.Builder().setSampleRate(hz).setEncoding(encoding).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
    private fun mixer(hz: Int, encoding: Int, exact: Boolean) = AudioMixerAttributes.Builder(format(hz, encoding))
        .setMixerBehavior(if (exact) AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT else AudioMixerAttributes.MIXER_BEHAVIOR_DEFAULT).build()

    private fun devices(vararg type: Int) {
        shadowOf(am).setOutputDevices(type.map { AudioDeviceInfoBuilder.newBuilder().setType(it).build() })
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun play(source: Source, q: Quality? = null, out: OutputDevice? = null) = app.store.update {
        it.copy(track = Track(TrackId.of(source, "signal1"), "비밀 노래", "Artist"), fileQuality = q, output = out ?: it.output)
    }

    @Before fun start() { Offers.answer = { emptyList() }; Offers.set = 0; devices(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) }
    @After fun end() { Offers.answer = { emptyList() }; Offers.db = null; app.store.update { com.oneuibook.siren.next.state.PlayerState() } }

    @Test fun theDacsOutputsAreReadAsThePhoneOffersThem() {
        devices(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_USB_HEADSET)
        Offers.answer = { listOf(mixer(44_100, AudioFormat.ENCODING_PCM_16BIT, false), mixer(96_000, AudioFormat.ENCODING_PCM_24BIT_PACKED, true)) }
        val w = facts().wired.single()
        assertTrue("USB", w.usb)
        assertEquals(listOf(SignalFacts.Offer(44_100, AudioFormat.ENCODING_PCM_16BIT, 2, false), SignalFacts.Offer(96_000, AudioFormat.ENCODING_PCM_24BIT_PACKED, 2, true)), w.offers)
        assertEquals("nothing was chosen for it", 0, Offers.set)
    }

    @Test fun whatTheDacTakesIsReadByFormatToo() {
        val p = AudioProfileBuilder.newBuilder().setFormat(AudioFormat.ENCODING_PCM_32BIT).setSamplingRates(intArrayOf(44_100, 384_000)).setChannelMasks(intArrayOf(AudioFormat.CHANNEL_OUT_STEREO)).build()
        shadowOf(am).setOutputDevices(listOf(AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_USB_HEADSET).setProfiles(listOf(p)).build()))
        assertEquals(listOf(SignalFacts.Profile(AudioFormat.ENCODING_PCM_32BIT, listOf(44_100, 384_000))), facts().wired.single().profiles)
    }

    /** A plugged-in USB device of [kind] (its classes have no public way to be made). */
    private fun usb(kind: Int, vendor: Int, product: Int, maker: String, name: String): UsbDevice {
        val face = UsbInterface::class.java.constructors.first { it.parameterCount == 6 }.newInstance(0, 0, null, kind, 1, 0) as UsbInterface
        val conf = UsbConfiguration::class.java.constructors.first { it.parameterCount == 4 }.newInstance(1, null, 0x80, 50) as UsbConfiguration
        UsbConfiguration::class.java.methods.first { it.name == "setInterfaces" }.invoke(conf, arrayOf<android.os.Parcelable>(face))
        val b = Class.forName("android.hardware.usb.UsbDevice\$Builder")
        val made = b.constructors.first { it.parameterCount == 16 }.newInstance("/dev/bus/usb/001/00" + product % 10, vendor, product, 0, 0, 0, maker, name, "1.0", arrayOf(conf), "SERIAL-123", true, false, false, false, false)
        val reader = Class.forName("android.hardware.usb.IUsbSerialReader")
        // (the phone refuses the serial number without a permission)
        val refuses = java.lang.reflect.Proxy.newProxyInstance(reader.classLoader, arrayOf(reader)) { _, _, _ -> throw SecurityException("no permission") }
        return b.methods.first { it.name == "build" }.invoke(made, refuses) as UsbDevice
    }

    @Test fun aUsbAudioDeviceIsNamedWithoutItsSerialNumber() {
        val m = shadowOf(app.getSystemService(Context.USB_SERVICE) as UsbManager)
        m.addOrUpdateUsbDevice(usb(UsbConstants.USB_CLASS_AUDIO, 0x0bda, 0x4bd1, "Maker", "Test DAC"), false)
        m.addOrUpdateUsbDevice(usb(UsbConstants.USB_CLASS_HID, 0x1111, 0x2222, "Maker", "Keyboard"), false)
        val f = facts()
        assertEquals("only what plays sound", listOf("0bda:4bd1 Maker, Test DAC"), f.usb)
        assertTrue("SERIAL" !in SignalPath.report(f))
    }

    @Test fun noneAndARefusalAreNotTheSame() {
        devices(AudioDeviceInfo.TYPE_USB_DEVICE)
        assertEquals(emptyList<SignalFacts.Offer>(), facts().wired.single().offers)
        Offers.answer = { throw SecurityException("no") }
        val w = facts().wired.single()
        assertNull(w.offers)
        assertEquals("SecurityException", w.trouble)
    }

    @Test fun onlyWiredGearIsAsked() {
        var asked = 0
        Offers.answer = { asked++; emptyList() }
        devices(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        assertTrue(facts().wired.isEmpty())
        devices(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        val w = facts().wired.single()
        assertEquals(false, w.usb)
        assertNull("a 3.5 mm plug has no such outputs", w.offers)
        assertEquals(0, asked)
    }

    /** 폴드 울트라 answers 0.0447 at 7 of 15 and 1 at the loudest: a factor. */
    @Test fun aPhoneThatTellsItsVolumeAsAFactorIsUnderstood() {
        am.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        Offers.db = { if (it == max) 1f else 0.1f }
        assertEquals(-20f, facts().volume!!.db!!, 0.01f)
        Offers.db = { if (it == max) 0f else -31.5f }
        assertEquals(-31.5f, facts().volume!!.db!!, 0f)
    }

    @Config(sdk = [33]) @Test fun beforeAndroid14ItIsNotAsked() {
        devices(AudioDeviceInfo.TYPE_USB_HEADSET)
        val f = facts()
        assertNull(f.wired.single().offers)
        assertEquals("", f.wired.single().trouble)
        assertEquals(33, f.sdk)
    }

    @Test fun theSongComesFromTheAppsOwnState() {
        assertEquals(SignalFacts.Song.NONE, facts().song)
        val flac = Quality("FLAC", 0, 24, 96f)
        play(Source.LOCAL, flac)
        facts().let { assertEquals(SignalFacts.Song.FILE, it.song); assertEquals(flac, it.quality); assertEquals("nothing sounds", SignalFacts.Engine.NONE, it.engine) }
        play(Source.SPOTIFY)
        facts().let { assertEquals(SignalFacts.Song.SPOTIFY, it.song); assertNull("Spotify's figures are not read from the song", it.quality); assertEquals(SignalFacts.Engine.WEB, it.engine) }
        play(Source.SPOTIFY, out = OutputDevice("tv", "거실 TV", OutputDevice.Kind.CONNECT))
        facts().let { assertEquals(SignalFacts.Song.AWAY, it.song); assertEquals("거실 TV", it.away) }
    }

    @Test fun theSettingsAndTheVolumeAreReadNotSet() {
        play(Source.LOCAL, Quality("FLAC", 0, 16, 44.1f))
        val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
        prefs.edit().putInt(LocalSound.PREF_BALANCE, 20).commit()
        am.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        val before = prefs.all.toMap()
        val f = facts()
        assertEquals(20, f.set.balance)
        assertEquals(5, f.volume?.index)
        assertEquals(am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), f.volume?.max)
        assertEquals("nothing is written", before, prefs.all.toMap())
        assertEquals(5, am.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertTrue("no title in what is sent", "비밀" !in SignalPath.report(f))
        prefs.edit().remove(LocalSound.PREF_BALANCE).commit()
    }

    /** (the PC app builds the same player and has no such mode, so the player itself knows none until the app says) */
    @Test fun thePlayerOfThePhoneFollowsTheWiredLosslessMode() {
        assertSame(WiredLossless, (RuntimeEnvironment.getApplication() as SirenApp).local.wired)
    }
}
