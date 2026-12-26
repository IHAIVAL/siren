package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What lies behind the pages (user's card 12-26 14:24 KST "둘 다 (바탕 먼저)"), the same setting on the phone and the PC: the playing
 * cover's blurred picture, its colours only, or the theme's plain ground; and how strong ([strength]). [Looks] reads it with the rest.
 */
enum class Ground(val key: String) {
    PICTURE("picture"), COLOUR("colour"), NONE("none");

    companion object {
        const val PREF = "ground"
        const val STRENGTH = "ground_strength"
        /** The look the grounds were made for; less of it lets the theme's colour through, more there is not (the letters on it are read just so). */
        const val FULL = 100
        /** Until 3.20.0: the cover's colours on the phone's home and explore, the picture behind the PC's window, on (at first) or off. */
        const val OLD = "explore_album_wash"

        /**
         * What it is until the user picks one: the colours on the phone; the PC has always had the picture, and sets this before [load].
         * Never written down: a device that is kept like another ([LookShare]) would take the other kind's.
         */
        var atFirst = COLOUR

        var now by mutableStateOf(COLOUR)
            private set
        /** 0 to [FULL]. Read as the ground is drawn. */
        var strength by mutableIntStateOf(FULL)
            private set

        fun of(key: String?): Ground = entries.firstOrNull { it.key == key } ?: atFirst

        fun load(p: SharedPreferences) {
            fromOld(p)
            now = of(p.getString(PREF, null))
            strength = p.getInt(STRENGTH, FULL).coerceIn(0, FULL)
        }

        fun set(p: SharedPreferences, g: Ground) {
            p.edit().putString(PREF, g.key).apply()
            now = g
        }

        /** [percent] at once, while the user still moves it. */
        fun show(percent: Int) { strength = percent.coerceIn(0, FULL) }

        fun setStrength(p: SharedPreferences, percent: Int) {
            show(percent)
            p.edit().putInt(STRENGTH, strength).apply()
        }

        /** Whoever had [OLD] switched off has none, once; for all others nothing is written. Before anything counts the settings' changes. */
        fun fromOld(p: SharedPreferences) {
            if (!p.contains(OLD)) return
            val e = p.edit().remove(OLD)
            if (!p.contains(PREF) && off(p.all[OLD])) e.putString(PREF, NONE.key)
            e.apply()
        }

        /** The same for a backup made before then ([old]: what it has under [OLD]): none, or what it is at first on this device. */
        internal fun fromOld(e: SharedPreferences.Editor, old: Any?) { if (off(old)) e.putString(PREF, NONE.key) else e.remove(PREF) }

        private fun off(old: Any?) = old == false
    }
}
