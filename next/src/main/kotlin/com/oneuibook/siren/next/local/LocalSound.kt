package com.oneuibook.siren.next.local

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.balanceGains
import com.oneuibook.siren.next.core.ffi.balanceOfSlider
import com.oneuibook.siren.next.core.ffi.fadeCurve
import com.oneuibook.siren.next.core.ffi.loweredGain
import com.oneuibook.siren.next.ytm.YtmStream

/**
 * The sound settings of the on-device player and the in-app Spotify player (old LocalMusic F1 + BitPerfect's DSP part):
 * left/right balance and ReplayGain make a song's two gains; the player multiplies them with its own level (sleep timer)
 * and its fade (crossfade, soft pause). Key names are the old ones (settings backups).
 */
class LocalSound(
    private val prefs: SharedPreferences,
    /** Reads [uri]'s ReplayGain tags off the main thread, then runs the callback on it (the app: [ReplayGain.load]). */
    private val loadTags: (uri: String, done: (() -> Unit)?) -> Unit = { _, _ -> },
) {
    fun balance(): Int = balance(prefs)

    /** [left, right] for the song at [uri]: balance × its ReplayGain (old LocalMusic.gains), or a YouTube Music song's own ([ytmFactor]). */
    fun gains(uri: String?): FloatArray {
        val lr = channelGains(balance())
        val rg = factorFor(prefs, uri)
        lr[0] *= rg; lr[1] *= rg
        return lr
    }

    /** Reads [uri]'s tags when ReplayGain is on (old announce: the playing song and the next one); [done] once read. */
    fun prefetch(uri: String?, done: (() -> Unit)?) {
        if (uri != null && ReplayGain.on(prefs)) loadTags(uri, done)
    }

    fun crossfadeMs(): Int = crossfadeMs(prefs)
    fun gapless(): Boolean = prefs.getBoolean(PREF_GAPLESS, true)
    fun fadePause(): Boolean = prefs.getBoolean(PREF_FADE_PAUSE, false)

    companion object {
        const val PREF_XFADE = "crossfade_s"
        const val PREF_GAPLESS = "gapless"
        const val PREF_FADE_PAUSE = "fade_pause"
        const val PREF_BALANCE = "bp_balance"   // -100..100 (0 = centre)
        const val XFADE_MAX_S = 12
        /** How long the pause / resume fades take. */
        const val PAUSE_FADE_MS = 280

        /** YouTube Music's songs are evened out as YouTube's own player does it ([ytmFactor]); off at first, as for Spotify's lossless (user 2027-01-02). */
        const val PREF_YTM_EVEN = "ytm_even"
        fun ytmEven(p: SharedPreferences): Boolean = p.getBoolean(PREF_YTM_EVEN, false)

        /** A YouTube Music song's uri begins so ([LocalSong.ofYtm]). */
        internal const val YTM = "ytm:"

        /** What the song at [uri] is multiplied by for its loudness now: 1 when its setting is off or nothing is known of it yet. */
        fun factorFor(p: SharedPreferences, uri: String?): Float =
            if (uri?.startsWith(YTM) == true) (if (ytmEven(p)) ytmFactor(YtmStream.loudness(uri.removePrefix(YTM))) else 1f) else ReplayGain.factorFor(p, uri)

        /** A song [db] louder than YouTube plays songs goes that much lower; a quieter one stays as it is. */
        fun ytmFactor(db: Float?): Float = if (db == null) 1f else loweredGain(db)

        fun crossfadeMs(p: SharedPreferences): Int = p.getInt(PREF_XFADE, 0).coerceIn(0, XFADE_MAX_S) * 1000
        fun pauseFadeMs(p: SharedPreferences): Int = if (p.getBoolean(PREF_FADE_PAUSE, false)) PAUSE_FADE_MS else 0
        fun balance(p: SharedPreferences): Int = p.getInt(PREF_BALANCE, 0).coerceIn(-100, 100)

        /** [left, right] from a balance of -100..100: the side it leans away from goes down. */
        fun channelGains(balance: Int): FloatArray = balanceGains(balance).let { floatArrayOf(it.left, it.right) }

        /** A slider's place (0..1) as a balance; within 5 of the centre it snaps there. */
        fun balanceOf(x: Float): Int = balanceOfSlider(x)
    }
}

/** A level that fades by the clock, for the players that can't do it themselves (the core's mixer does its own). */
class LevelFade(private val clock: () -> Long) {
    private var curve = FadeCurve.SMOOTH
    private var from = 1f
    private var to = 1f
    private var at = 0L
    private var ms = 0

    /** From [from] (null: from where it is) to [to] in [ms]. */
    fun go(curve: FadeCurve, from: Float?, to: Float, ms: Int) {
        this.from = from ?: now
        this.curve = curve
        this.to = to
        this.ms = ms
        at = clock()
    }

    val running: Boolean get() = clock() - at < ms
    val now: Float get() = level(clock() - at)

    /** The level [t] ms into the fade. */
    fun level(t: Long): Float {
        if (t >= ms) return to
        val c = fadeCurve(curve, t / ms.toFloat())
        return from + (to - from) * if (curve == FadeCurve.CROSS_OUT) 1f - c else c
    }
}
