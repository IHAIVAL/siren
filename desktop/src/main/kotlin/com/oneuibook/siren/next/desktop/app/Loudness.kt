package com.oneuibook.siren.next.desktop.app

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** How loud it plays: here by the user's hand and the sleep timer's, or on the account's other device while that one plays. */
class Loudness(private val prefs: SharedPreferences, private val other: Other,
               /** Siren's own sound is to be so loud. */ private val here: (Float) -> Unit,
               /** Spotify's page is. */ private val page: (Float) -> Unit) {
    /** The device of the account that plays in place of this PC. */
    interface Other {
        val plays: Boolean
        /** 0–100; under 0: it takes none. */
        val volume: Int
        fun set(percent: Int, done: Boolean)
    }

    /** How loud the user has it, 0–1: Siren's own sound, not Windows'. */
    var own = prefs.getFloat(KEY, 1f).coerceIn(0f, 1f)
        set(v) { field = v.coerceIn(0f, 1f); tell(); heard?.invoke() }

    /** Called when it is another loud, while a remote of this PC shows it. */
    var heard: (() -> Unit)? = null

    /** The sleep timer's way out, for Spotify's page. */
    private var fade = 1f

    /** How loud what plays now is, 0–1: Siren here, or the account's other device; under 0: that one takes no volume. */
    fun level(): Float = if (other.plays) other.volume.let { if (it < 0) -1f else it / 100f } else own

    private var moved by mutableIntStateOf(0)
    /** [level] for what shows it: drawn again when it was moved here, by whatever moved it. */
    val shown: Float get() { moved; return level() }

    /** The other device's is another: drawn again. */
    fun again() { moved++ }

    /** Makes it [v] loud. [done]: let go of, and kept. */
    fun set(v: Float, done: Boolean) {
        moved++
        if (other.plays) { other.set((v * 100).roundToInt().coerceIn(0, 100), done); heard?.invoke(); return }
        own = v
        if (done) prefs.edit().putFloat(KEY, own).apply()
    }

    fun fadeTo(k: Float) { fade = k; tellPage() }

    /** The players are told it. */
    fun tell() { here(own); tellPage() }

    /** Spotify's is told it (again): one that has just come does not know it. */
    fun tellPage() = page(fade * own)

    private companion object { const val KEY = "pc_volume" }
}
