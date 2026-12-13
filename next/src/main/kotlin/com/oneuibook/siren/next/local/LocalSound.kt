package com.oneuibook.siren.next.local

import android.content.SharedPreferences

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

    /** [left, right] for the song at [uri]: balance × its ReplayGain (old LocalMusic.gains). */
    fun gains(uri: String?): FloatArray {
        val lr = channelGains(balance())
        val rg = ReplayGain.factorFor(prefs, uri)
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

        fun crossfadeMs(p: SharedPreferences): Int = p.getInt(PREF_XFADE, 0).coerceIn(0, XFADE_MAX_S) * 1000
        fun pauseFadeMs(p: SharedPreferences): Int = if (p.getBoolean(PREF_FADE_PAUSE, false)) PAUSE_FADE_MS else 0
        fun balance(p: SharedPreferences): Int = p.getInt(PREF_BALANCE, 0).coerceIn(-100, 100)

        /** [left, right] from a balance of -100..100: the side it leans away from goes down (old BitPerfect.channelGains). */
        fun channelGains(balance: Int): FloatArray {
            val bal = balance.coerceIn(-100, 100) / 100f
            val l = if (bal > 0f) 1f - bal else 1f
            val r = if (bal < 0f) 1f + bal else 1f
            return floatArrayOf(l, r)
        }

        /** A slider's place (0..1) as a balance; within 5 of the centre it snaps there (old BitPerfectDsp). */
        fun balanceOf(x: Float): Int {
            val b = Math.round(x * 200f) - 100
            return if (Math.abs(b) < 6) 0 else b
        }

        /** The crossfade's level for the song coming in at [k] of the way (0..1); the old one gets 1 - this. */
        fun fadeCurve(k: Float): Float {
            val x = k.coerceIn(0f, 1f)
            return x * x * (3f - 2f * x)
        }

        /**
         * 2.5.2 B-5: the crossfade's two levels, equal power (sin / cos of a quarter turn): in² + out² = 1 all the way,
         * so the middle of the fade is not a dip (the smoothstep pair above gives 0.5 + 0.5 there, about 3 dB down).
         * The pause / play fades keep [fadeCurve].
         */
        fun xfadeIn(k: Float): Float = kotlin.math.sin(k.coerceIn(0f, 1f) * (Math.PI / 2).toFloat())
        fun xfadeOut(k: Float): Float = if (k >= 1f) 0f else kotlin.math.cos(k.coerceIn(0f, 1f) * (Math.PI / 2).toFloat())
    }
}
