package com.oneuibook.siren.next.output

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioTrack
import android.os.Build
import androidx.annotation.RequiresApi
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.LocalVoice
import com.oneuibook.siren.next.local.PipeVoice
import com.oneuibook.siren.next.local.ReplayGain
import com.oneuibook.siren.next.local.SongOut
import com.oneuibook.siren.next.state.OutputDevice.Kind
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import java.util.Locale

/**
 * Reads [SignalFacts] from the phone (docs/WIRED_LOSSLESS_PLAN.md W1). It only asks: no output is chosen, opened or
 * changed here, and nothing about what plays.
 */
class SignalProbe(private val app: SirenApp) {
    private val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)

    /** The song's half, from the app's own state. Main thread. */
    fun song(): SignalFacts {
        val s = app.store.value
        val t = s.track
        val song = when {
            t == null -> SignalFacts.Song.NONE
            s.output.remote -> SignalFacts.Song.AWAY
            t.id.source == Source.SPOTIFY -> SignalFacts.Song.SPOTIFY
            t.id.source == Source.YTM -> SignalFacts.Song.YTM
            else -> SignalFacts.Song.FILE
        }
        val own = song == SignalFacts.Song.FILE || song == SignalFacts.Song.YTM
        // (of a song in Spotify's web player nothing is said but what Spotify's documents do; one that comes through the pipe has its own word)
        val piped = song == SignalFacts.Song.SPOTIFY && PipeVoice.plays.value
        return SignalFacts(song, if (song == SignalFacts.Song.AWAY) Outputs.nameOf(s.output, app.link.peers.value, app.link.friends.value) else "", if (own || piped) Quality.of(s) else null,
            // (Siren's crossfade is not for these: one song after the other comes through the same pipe)
            set = SignalFacts.Settings(if (piped) 0 else LocalSound.crossfadeMs(prefs) / 1000, if (own && t != null) gain(t.id.value) else 1f,
                LocalSound.balance(prefs), LocalSound.pauseFadeMs(prefs) > 0, if (piped) PipeVoice.now?.volume ?: 1f else 1f,
                evened = piped && WiredLossless.state.value.evened),
            tablet = DeviceForm.of(app) == DeviceForm.Form.TABLET)
    }

    private var gainOf = ""
    private var uri: String? = null

    /** ReplayGain's factor for the song playing, or what a YouTube Music song is lowered by. */
    private fun gain(track: String): Float {
        if (!ReplayGain.on(prefs) && !LocalSound.ytmEven(prefs)) return 1f
        if (gainOf != track) { uri = runCatching { app.local.fullQueue().firstOrNull { it.trackId.value == track }?.uri }.getOrNull(); gainOf = track }
        return LocalSound.factorFor(prefs, uri)
    }

    /** [song] and what the phone says of the rest: a few short questions to Android's audio service. Any thread. */
    fun read(song: SignalFacts): SignalFacts {
        val hz = SongOut.rateNow()
        val engine = when {
            song.song == SignalFacts.Song.NONE || song.song == SignalFacts.Song.AWAY -> SignalFacts.Engine.NONE
            song.song == SignalFacts.Song.SPOTIFY && !PipeVoice.plays.value -> SignalFacts.Engine.WEB
            hz > 0 -> SignalFacts.Engine.CORE
            song.song != SignalFacts.Song.SPOTIFY && LocalVoice.sounds() -> SignalFacts.Engine.PHONE
            else -> SignalFacts.Engine.NONE
        }
        val own = engine == SignalFacts.Engine.CORE || engine == SignalFacts.Engine.PHONE
        val devs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        val system = if (Build.VERSION.SDK_INT >= 33) runCatching { am.getAudioDevicesForAttributes(MUSIC).firstOrNull() }.getOrNull() else null
        val playsTo = if (own) SongOut.playsTo() else null
        val route = app.routes.now.value.current
        val kind = playsTo?.let { LocalRoutes.kindOf(it) } ?: route?.kind ?: Kind.THIS_PHONE
        val to = listOfNotNull(playsTo, system).firstOrNull { LocalRoutes.kindOf(it) == kind } ?: devs.firstOrNull { LocalRoutes.kindOf(it) == kind }
        // (Android tells the rate of the output the phone's music goes to: a song sent elsewhere by Siren itself has another)
        val there = if (playsTo != null && system != null) playsTo.id == system.id else app.routes.preferredId == null
        val spec = if (kind == Kind.BLUETOOTH) runCatching { AudioInfo.current(app, route?.takeIf { it.kind == kind }) }.getOrNull() else null
        val wired = devs.filter { LocalRoutes.kindOf(it).let { k -> k == Kind.USB || k == Kind.WIRED } }.map(::wired)
        val came = if (song.song == SignalFacts.Song.SPOTIFY && engine != SignalFacts.Engine.WEB) PipeVoice.now?.came()?.rate?.toInt()?.takeIf { it > 0 } else null
        return song.copy(engine = engine, came = came?.let { SignalFacts.Opened(it, AudioFormat.ENCODING_PCM_FLOAT, 2) }, trackHz = if (engine == SignalFacts.Engine.CORE) hz else 0, volume = volume(to),
            opened = if (engine == SignalFacts.Engine.CORE) HardwareOut.now(MEASURE_MS) else null,
            untouched = if (engine == SignalFacts.Engine.CORE) SongOut.untouched() else null, lossless = WiredLossless.state.value,
            mixerHz = if (there) runCatching { AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC) }.getOrDefault(0).coerceAtLeast(0) else 0,
            out = SignalFacts.Out(kind, spec?.deviceName?.ifEmpty { null } ?: to?.takeIf { kind != Kind.THIS_PHONE }?.productName?.toString()?.trim() ?: route?.name.orEmpty(),
                spec?.formatLine(" " + app.getString(com.oneuibook.siren.next.R.string.badge_est)).orEmpty(), to?.id ?: 0),
            wired = wired, usb = usbAudio(), exact = ExactTest.state.value.results, direct = if (Build.VERSION.SDK_INT >= 33) runCatching { am.getDirectProfilesForAttributes(MUSIC).map { it.toString() } }.getOrNull() else null,
            sdk = Build.VERSION.SDK_INT, android = Build.VERSION.RELEASE.orEmpty())
    }

    private fun volume(to: AudioDeviceInfo?): SignalFacts.Volume? = runCatching {
        val i = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        fun told(step: Int) = to?.let { d -> runCatching { am.getStreamVolumeDb(AudioManager.STREAM_MUSIC, step, d.type) }.getOrNull() }
        SignalFacts.Volume(i, max, SignalPath.db(told(i), told(max)), am.isVolumeFixed)
    }.getOrNull()

    private fun wired(d: AudioDeviceInfo): SignalFacts.Wired {
        val usb = LocalRoutes.kindOf(d) == Kind.USB
        val w = SignalFacts.Wired(d.id, d.productName?.toString().orEmpty().trim(), usb, numbers { d.sampleRates }, numbers { d.encodings }, numbers { d.channelCounts },
            if (Build.VERSION.SDK_INT >= 31) runCatching { d.audioProfiles.map { SignalFacts.Profile(it.format, it.sampleRates.toList()) } }.getOrDefault(emptyList()) else emptyList())
        if (!usb || Build.VERSION.SDK_INT < SignalPath.ANDROID_14) return w
        return try {
            w.copy(offers = am.getSupportedMixerAttributes(d).map(::offer), chosen = runCatching { am.getPreferredMixerAttributes(MUSIC, d)?.let(::offer) }.getOrNull())
        } catch (e: Exception) { w.copy(trouble = e.javaClass.simpleName) }
    }

    /** "2fc6:f0a1 Maker, Product": what the plugged-in USB audio devices call themselves. No permission is asked, so no serial number. */
    private fun usbAudio(): List<String> = runCatching {
        (app.getSystemService(Context.USB_SERVICE) as? UsbManager)?.deviceList?.values.orEmpty()
            .filter { d -> (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_AUDIO } }
            .map { d -> String.format(Locale.US, "%04x:%04x ", d.vendorId, d.productId) + listOfNotNull(d.manufacturerName, d.productName).joinToString(", ") { it.trim() } }
    }.getOrDefault(emptyList())

    /** Empty when the phone does not say (an answer the page must do without, not fall over). */
    private fun numbers(ask: () -> IntArray): List<Int> = runCatching { ask().toList() }.getOrDefault(emptyList())

    companion object {
        /** Tests: made-up facts (null in the app). */
        @Volatile internal var test: SignalFacts? = null

        /** The page looks every second; what the output was opened with is asked less often. */
        private const val MEASURE_MS = 3000L

        @RequiresApi(34)
        internal fun offer(a: AudioMixerAttributes): SignalFacts.Offer = a.format.let { f: AudioFormat ->
            SignalFacts.Offer(f.sampleRate, f.encoding, f.channelCount, a.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT)
        }

        private val MUSIC = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    }
}
