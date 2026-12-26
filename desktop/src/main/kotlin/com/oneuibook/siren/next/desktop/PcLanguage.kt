package com.oneuibook.siren.next.desktop

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * The language Siren speaks: Windows' own ([SYSTEM]) or one the user picked. All texts are read in Java's own language, so that
 * is what is set. Made before anything of the app reads one. [now] is read by the window, which is drawn anew with it.
 */
class PcLanguage(private val prefs: SharedPreferences) {
    private val system = Locale.getDefault()
    var now by mutableStateOf(prefs.getString(PREF, SYSTEM)!!.takeIf { it in ALL } ?: SYSTEM)
        private set

    init { if (now != SYSTEM) speak() }

    fun pick(l: String) {
        now = l
        prefs.edit().putString(PREF, l).apply()
        speak()
    }

    // (the country stays the PC's: YouTube Music's charts and new songs go by it)
    private fun speak() = Locale.setDefault(if (now == SYSTEM) system else Locale.of(now, system.country))

    companion object {
        const val PREF = "pc_language"
        const val SYSTEM = ""
        /** In the phone's order. */
        val ALL = listOf(SYSTEM, "ko", "en", "ja")
        val korean: Boolean get() = Locale.getDefault().language == "ko"
    }
}
