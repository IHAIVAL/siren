package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Settings switches the player and the pages read while they draw (PORT_PLAN P1), under the old app's keys so a settings
 * backup keeps them: the full length instead of the time left (old NowPlaying showTotal), the quality line's rainbow
 * (old PREF_BADGE_RAINBOW), the shelves' titles under the artwork (old ShelfMotion.PREF). The app reads them at start.
 */
object Looks {
    const val SHOW_TOTAL = "show_total"
    const val RAINBOW = "badge_rainbow"
    const val TITLES_BELOW = "shelf_titles_below"

    var showTotal by mutableStateOf(false)
        private set
    var rainbow by mutableStateOf(false)
        private set
    var titlesBelow by mutableStateOf(true)
        private set

    fun load(p: SharedPreferences) {
        showTotal = p.getBoolean(SHOW_TOTAL, false)
        rainbow = p.getBoolean(RAINBOW, false)
        titlesBelow = p.getBoolean(TITLES_BELOW, true)
    }

    fun set(p: SharedPreferences, key: String, on: Boolean) {
        p.edit().putBoolean(key, on).apply()
        when (key) { SHOW_TOTAL -> showTotal = on; RAINBOW -> rainbow = on; TITLES_BELOW -> titlesBelow = on }
    }
}
