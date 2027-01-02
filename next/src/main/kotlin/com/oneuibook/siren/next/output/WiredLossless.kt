package com.oneuibook.siren.next.output

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.oneuibook.siren.next.local.PipeVoice
import com.oneuibook.siren.next.local.SongOut
import com.oneuibook.siren.next.local.WiredRules
import com.oneuibook.siren.next.output.SignalFacts.Offer
import com.oneuibook.siren.next.output.SignalFacts.Opened
import com.oneuibook.siren.next.state.OutputDevice.Kind
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * 유선 무손실 (docs/WIRED_LOSSLESS_PLAN.md 13.3): a song of the user's own goes to a USB device at its own rate, through
 * the output Android opens for it when it is asked (Android 14's preferred mixer attributes), with nothing of Siren's done
 * to its samples. So does one of Spotify's that Siren plays itself ([PipeVoice]). The switch is off at first. Whatever does not fit plays as it always did: no other rate is ever chosen,
 * the phone's volume is not touched, and nothing starts to play because something was plugged in.
 *
 * [SongOut]'s own thread does the asking, between two tracks ([wanted], [take]); what came of it is measured by
 * [HardwareOut], and only what was measured gets the badge ([badge]).
 */
object WiredLossless : WiredRules {
    const val PREF = "wired_lossless"

    /** The output to be asked for: one of those the phone offers for the USB device [device]. */
    data class Want(val device: Int, val offer: Offer)

    /** Why a song plays as it always did though the switch is on. */
    enum class Why(val said: String) {
        OLD("Android 13 or older"),
        SONG("neither a song of the user's own nor Spotify's lossless sound, played by Siren itself"),
        OUTPUT("not going to a USB device"),
        RATE("the phone does not offer the song's rate for this device"),
        FAILED("asked for and not opened so"),
    }

    /** An output that was asked for and refused ([opened] null) or came out at another rate. */
    data class Failed(val want: Want, val opened: Opened?)

    data class State(
        val on: Boolean = false,
        /** The phone's music goes to a USB device (looked at only with the switch on). */
        val usb: Boolean = false,
        val acting: Boolean = false,
        /** Null while it acts, and before a song was looked at. */
        val why: Why? = null,
        /** What the song's output was asked for. */
        val want: Want? = null,
        val failed: Failed? = null,
        /** Another app chose an output of its own for the device since. */
        val taken: Boolean = false,
        /** Measured: what Android opened, and that the song goes to the device asked for. */
        val opened: Opened? = null,
        val there: Boolean = false,
        /** Measured: the samples left Siren as they were decoded. */
        val plain: Boolean = false,
        /** Spotify's songs can be among those it is for ([spotify]): the words say so. */
        val spotify: Boolean = false,
        /** Spotify evens out how loud its songs are before Siren gets them: those are not as they were made, whatever Siren leaves alone. */
        val evened: Boolean = false,
    )

    /** Android's side of it, small enough to be made up in the tests. Asked on any thread but the main one. */
    internal interface Phone {
        /** The USB device the on-device songs go to: where Siren sent them, else where the phone sends its music. */
        fun usb(): Int?
        fun offers(device: Int): List<Offer>
        fun chosen(device: Int): Offer?
        fun choose(device: Int, o: Offer): Boolean
        /** [o] is asked for whether the phone offers it or not ([ExactTest] only). */
        fun force(device: Int, o: Offer): Boolean
        fun clear(device: Int): Boolean
        /** The USB devices there are, to clean up after a Siren that was ended. */
        fun plugged(): List<Int>
        /** [moved]: something was plugged in or out; [chosen]: some app changed the output asked for on a device. */
        fun watch(moved: () -> Unit, chosen: (Int) -> Unit)
    }

    private val main = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    // ---- set once by the app, or by a test
    @Volatile private var phone: Phone? = null
    private var prefs: SharedPreferences? = null
    /** The player shows a song it is for ([own]), playing on this phone. */
    @Volatile private var here: () -> Boolean = { false }
    /** The on-device player is to look at its settings again. Main thread. */
    @Volatile private var changed: () -> Unit = {}
    private var watching = false

    @Volatile private var on = false
    @Volatile override var acting = false
        private set
    @Volatile override var near = false
        private set
    @Volatile private var taken = false
    @Volatile private var ended = -LEFT_MS
    override val pausesUnplugged: Boolean get() = acting || SystemClock.elapsedRealtime() - ended < LEFT_MS

    // ---- under this object's lock
    /** What Siren has chosen on the phone and not taken back. */
    private var held: Want? = null
    /** By device and rate: what did not work is not asked for again until it is plugged in anew or the switch is touched. */
    private val failed = HashMap<Pair<Int, Int>, Failed>()
    private var misses = 0
    private var looks = 0

    fun start(c: Context, p: SharedPreferences, here: () -> Boolean, changed: () -> Unit) =
        start(if (Build.VERSION.SDK_INT >= SignalPath.ANDROID_14) AndroidPhone(c.applicationContext) else null, p, here, changed)

    internal fun start(phone: Phone?, p: SharedPreferences, here: () -> Boolean, changed: () -> Unit) {
        synchronized(this) { held = null; failed.clear(); misses = 0; looks = 0 }
        this.phone = phone
        prefs = p
        this.here = here
        this.changed = changed
        watching = false
        acting = false
        near = false
        taken = false
        on = p.getBoolean(PREF, false)
        _state.value = State(on = on)
        if (phone == null) return
        // (an output asked for by a Siren that was ended while it played: nothing of it is left behind)
        HardwareOut.io.execute { synchronized(this) { if (held == null) phone.plugged().forEach { if (phone.chosen(it) != null) phone.clear(it) } } }
        if (on) watch()
    }

    /** The switch. */
    fun set(to: Boolean) {
        prefs?.edit()?.putBoolean(PREF, to)?.apply()
        synchronized(this) { failed.clear() }
        on = to
        if (!to) near = false
        _state.update { it.copy(on = to, failed = null) }
        if (to) watch() else look()
    }

    /** Spotify's lossless player is switched on in this app: what the settings and the signal path page say of the mode names it too. */
    fun spotify(on: Boolean) = _state.update { it.copy(spotify = on) }

    /** Spotify's lossless player is told to even out the songs' loudness, or not to. */
    fun evened(on: Boolean) = _state.update { it.copy(evened = on) }

    /** The settings were put in from outside (a backup): the switch as it is kept now. */
    fun again() { prefs?.getBoolean(PREF, false)?.let { if (it != on) set(it) } }

    private fun watch() {
        val p = phone ?: return
        if (!watching) {
            watching = true
            // (Android may say where its music goes a moment after it says what was plugged in)
            p.watch({ look(); HardwareOut.io.schedule(::look, SETTLE_MS, TimeUnit.MILLISECONDS) }, ::changedOutside)
        }
        look()
    }

    /** Where the sound goes, what plays or the switch may have changed. Any thread. */
    fun look() {
        HardwareOut.io.execute {
            val usb = on && phone?.usb() != null
            near = usb
            _state.update { it.copy(usb = usb) }
            SongOut.recheck()
        }
    }

    /** What the output is to be opened as for a song at [hz]; null: as it always was. [own]: a song it is for. */
    internal fun wanted(own: Boolean, hz: Int): Want? {
        val p = phone
        if (!on) return null.also { _state.update { it.copy(why = null, want = null, failed = null) } }
        val device = if (p == null) null else p.usb()
        near = device != null
        val offer = if (p == null || device == null) null else pick(hz, p.offers(device))
        val broke = synchronized(this) { failed[(device ?: 0) to hz] }
        val why = why(android14 = p != null, own = own && here(), usb = device != null, offer, broke != null)
        val want = if (device != null && offer != null) Want(device, offer) else null
        _state.update { it.copy(usb = device != null, why = why, want = if (why == null || why == Why.FAILED) want else null, failed = broke.takeIf { why == Why.FAILED }) }
        return want.takeIf { why == null }
    }

    /** The output is open as [w] would have it. */
    internal fun settled(w: Want?): Boolean = if (w == null) !acting else acting && (taken || synchronized(this) { held == w })

    /** Another song starts: an output another app chose meanwhile is asked for again. */
    internal fun next(): Boolean = taken.also { taken = false }

    /**
     * No track is open: [w] is asked for, or with null what was asked for is taken back. True when the output that is
     * opened next is in this mode. On [SongOut]'s thread, without its lock: Android takes its time over this.
     */
    internal fun take(w: Want?): Boolean {
        val was = acting
        val acts = synchronized(this) {
            misses = 0
            looks = 0
            taken = false
            if (w == null) false.also { drop() } else ask(w)
        }
        acting = acts
        if (was && !acts) ended = SystemClock.elapsedRealtime()
        _state.update { s ->
            val broke = if (w == null || acts) null else synchronized(this) { failed[w.device to w.offer.hz] }
            s.copy(acting = acts, taken = false, opened = null, there = false, plain = false, why = if (broke != null) Why.FAILED else s.why, failed = broke ?: s.failed)
        }
        if (was != acts) tell()
        return acts
    }

    /**
     * [ExactTest] has the USB output to itself for a moment: Siren's own, standing still, is let go and what was asked for
     * is taken back, as between two songs. Null: something sounds, or there is no such Android. Nothing has to be handed
     * back here: the next song waits for the test's end and asks anew.
     */
    internal fun lend(): Phone? {
        val p = phone ?: return null
        if (!SongOut.aside()) return null
        take(null)
        return p
    }

    private fun ask(w: Want): Boolean {
        val p = phone ?: return false
        if (held == w && p.chosen(w.device) == w.offer) return true
        held?.let { if (it.device != w.device) p.clear(it.device) }
        held = null
        if (p.choose(w.device, w.offer) && p.chosen(w.device) == w.offer) { held = w; return true }
        p.clear(w.device)
        failed[w.device to w.offer.hz] = Failed(w, null)
        return false
    }

    private fun drop() {
        held?.let { phone?.clear(it.device) }
        held = null
    }

    /** The on-device player's levels and what follows are as the mode has them before the first frame is mixed. */
    private fun tell() {
        if (Looper.myLooper() == Looper.getMainLooper()) return changed()
        val done = CountDownLatch(1)
        main.post { try { changed() } finally { done.countDown() } }
        done.await(TELL_MS, TimeUnit.MILLISECONDS)
    }

    /** The output could not be opened. True: it was asked for in this mode, and opens as it always did next. */
    internal fun broke(): Boolean = acting && synchronized(this) {
        val w = held
        if (w != null) failed[w.device to w.offer.hz] = Failed(w, null)
        true
    }

    /** What [HardwareOut] saw of the track opened as [ask]. */
    internal fun measured(ask: HardwareOut.Ask, o: Opened?) {
        if (!ask.wired || !acting) return
        val (lost, unsure) = synchronized(this) {
            val w = held ?: return
            if (ask.hz != w.offer.hz) return
            val there = ask.routed == w.device
            _state.update { it.copy(opened = o, there = there) }
            // (the output is made anew as the song starts: seen once at another rate, it may have been the one before)
            misses = if (there && o != null && o.hz != w.offer.hz) misses + 1 else 0
            if (misses > 1) failed[w.device to w.offer.hz] = Failed(w, o)
            (misses > 1) to (misses == 1 || ((!there || o == null) && ++looks < LOOKS))
        }
        if (lost) SongOut.recheck() else if (unsure) HardwareOut.io.schedule({ HardwareOut.now() }, AGAIN_MS, TimeUnit.MILLISECONDS)
    }

    private var plainAt = 0L

    /** [SongOut]'s thread, many times a second: the song's samples go out untouched, or do not. */
    internal fun plain(now: Boolean) {
        val t = SystemClock.elapsedRealtime()
        if (now) plainAt = t
        // (the soft edge of a pause or a seek does not take the badge away and bring it back)
        val to = now || (_state.value.plain && t - plainAt < KEEP_MS)
        if (to != _state.value.plain) _state.update { it.copy(plain = to && it.acting) }
    }

    /** Some app changed what is asked for on [device]; Siren's own changes are told here too. */
    private fun changedOutside(device: Int) = HardwareOut.io.execute {
        synchronized(this) {
            val h = held
            if (h != null && h.device == device && phone?.chosen(device) != h.offer) {
                held = null
                taken = true
                _state.update { it.copy(taken = true) }
            }
        }
    }

    // ---- the rules

    /** Of what the phone offers: the song's own rate, two channels, mixed, in the widest container. Null: not offered. */
    fun pick(hz: Int, offers: List<Offer>): Offer? =
        offers.filter { !it.exact && it.channels == 2 && it.hz == hz && SignalPath.bits(it.encoding) > 0 }.maxByOrNull { SignalPath.bits(it.encoding) }

    /** Null: the mode acts. */
    fun why(android14: Boolean, own: Boolean, usb: Boolean, offer: Offer?, failed: Boolean): Why? = when {
        !android14 -> Why.OLD
        !own -> Why.SONG
        !usb -> Why.OUTPUT
        offer == null -> Why.RATE
        failed -> Why.FAILED
        else -> null
    }

    /** The player's quality line says 유선 무손실: only what was measured counts. [spotifys]: it is one of Spotify's songs. */
    fun badge(s: State, song: Quality?, spotifys: Boolean = false): Boolean {
        if (spotifys && s.evened) return false
        val w = s.want ?: return false
        val o = s.opened ?: return false
        if (!s.acting || s.taken || !s.there || !s.plain || song == null || !song.lossless) return false
        // (nothing holds more than 24 of a song's bits; a file that does not say its own is taken for that)
        val bits = if (song.bits <= 0) FULL_BITS else song.bits.coerceAtMost(FULL_BITS)
        return o.hz == w.offer.hz && (song.khz * 1000).roundToInt() == o.hz && SignalPath.bits(o.encoding) >= bits
    }

    /**
     * What the player shows is a song the mode is for, playing on this phone (not on a device it is the remote of): one of
     * the user's own, or one of Spotify's while they come through [PipeVoice].
     */
    fun own(s: PlayerState): Boolean = !s.output.remote && when (s.track?.id?.source) {
        Source.LOCAL -> true
        Source.SPOTIFY -> PipeVoice.plays.value
        else -> false
    }

    private const val FULL_BITS = 24
    /** How long the main thread is waited for; the song starts late by at most this. */
    private const val TELL_MS = 250L
    private const val AGAIN_MS = 400L
    private const val KEEP_MS = 1500L
    private const val LOOKS = 5
    private const val SETTLE_MS = 700L
    private const val LEFT_MS = 3000L

    @RequiresApi(SignalPath.ANDROID_14)
    private class AndroidPhone(c: Context) : Phone {
        private val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        /** What is offered does not change while a device is plugged in; its next plug has another id. */
        private val known = HashMap<Int, Map<Offer, AudioMixerAttributes>>()

        private fun all(): List<AudioDeviceInfo> = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        private fun usb(d: AudioDeviceInfo) = LocalRoutes.kindOf(d) == Kind.USB
        private fun device(id: Int) = all().firstOrNull { it.id == id }

        override fun usb(): Int? {
            val to = SongOut.sentTo()?.let { s -> device(s.id) } ?: runCatching { am.getAudioDevicesForAttributes(SongOut.MUSIC).firstOrNull() }.getOrNull()
            return to?.takeIf(::usb)?.id
        }

        override fun plugged(): List<Int> = all().filter(::usb).map { it.id }

        private fun outputs(id: Int): Map<Offer, AudioMixerAttributes> = synchronized(known) {
            known[id] ?: runCatching { device(id)?.let { d -> am.getSupportedMixerAttributes(d).associateBy(SignalProbe::offer) } }.getOrNull().orEmpty()
                .also { if (it.isNotEmpty()) { known.clear(); known[id] = it } }
        }

        override fun offers(device: Int): List<Offer> = outputs(device).keys.toList()
        override fun chosen(device: Int): Offer? = runCatching { device(device)?.let { am.getPreferredMixerAttributes(SongOut.MUSIC, it) }?.let(SignalProbe::offer) }.getOrNull()
        override fun choose(device: Int, o: Offer): Boolean = runCatching { am.setPreferredMixerAttributes(SongOut.MUSIC, device(device)!!, outputs(device).getValue(o)) }.getOrDefault(false)
        override fun force(device: Int, o: Offer): Boolean {
            val f = AudioFormat.Builder().setEncoding(o.encoding).setSampleRate(o.hz).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val how = if (o.exact) AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT else AudioMixerAttributes.MIXER_BEHAVIOR_DEFAULT
            return device(device)?.let { am.setPreferredMixerAttributes(SongOut.MUSIC, it, AudioMixerAttributes.Builder(f).setMixerBehavior(how).build()) } ?: false
        }
        override fun clear(device: Int): Boolean = runCatching { am.clearPreferredMixerAttributes(SongOut.MUSIC, device(device)!!) }.getOrDefault(false)

        override fun watch(moved: () -> Unit, chosen: (Int) -> Unit) {
            runCatching {
                am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = moved()
                    override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = moved()
                }, main)
            }
            runCatching { am.addOnPreferredMixerAttributesChangedListener(HardwareOut.io) { _, d, _ -> chosen(d.id) } }
        }
    }
}
