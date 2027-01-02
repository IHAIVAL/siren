package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.browse.HomePrefs
import com.oneuibook.siren.next.browse.UnifiedHome
import com.oneuibook.siren.next.browse.UnifiedRow
import com.oneuibook.siren.next.playback.SongVideos

/**
 * The settings of how Siren looks that the user's own devices may keep the same ([LookShare]); a new one goes here, and one
 * that is not here never leaves a device nor comes to it. Left out: what hangs on the size of the screen (the letters' and the
 * lyrics' size, where a clip stands, the player opened wide), the fonts (each device has its own), the bottom bar's places, the widgets, what only the PC has, and all that is no look.
 */
object LookKeys {
    enum class Kind { SWITCH, NUMBER, WORDS }

    val ALL: Map<String, Kind> = buildMap {
        for (k in listOf(Looks.SHOW_TOTAL, Looks.RAINBOW, Looks.WAVE, Looks.PLATEAU_FACE, Looks.PLATEAU_GLOW, Looks.VOLUME_BAR, Looks.COVER_SPIN, Looks.TITLES_BELOW,
            Looks.APPLE_ARTIST, Looks.APPLE_MOTION, Looks.MOTION_FIRST, Looks.NAV_NAMES, Looks.FULL_HIDE, Looks.FULL_CENTRE, SongVideos.PREF_ON)) put(k, Kind.SWITCH)
        for (id in HomePrefs.ROWS) put(HomePrefs.key(id), Kind.SWITCH)
        for (r in UnifiedRow.entries) put(UnifiedHome.key(r), Kind.SWITCH)
        for (k in listOf(AppPrefs.ACCENT_RGB, Ground.STRENGTH)) put(k, Kind.NUMBER)
        for (k in listOf(AppPrefs.THEME, AppPrefs.ACCENT, Ground.PREF, Looks.STRIP, Looks.COVER_LOOK, Looks.FULL_CONTROLS, Looks.ART_CHANGE_AUTO, Looks.ART_CHANGE_BUTTON, Looks.ART_CHANGE_POOL,
            Fonts.WEIGHT, Fonts.CAPTION, CanvasStore.PREF, HomePrefs.ORDER, HomePrefs.OLD_ORDER, UnifiedHome.ORDER)) put(k, Kind.WORDS)
    }

    /** Whether [key] is one of those that say what home shows. */
    fun home(key: String) = key.startsWith("home_") || key.startsWith("uhome_")

    /** What [key] is set to, as it goes to another device; null: never set. */
    fun of(p: SharedPreferences, key: String): String? = if (key !in ALL || !p.contains(key)) null else runCatching {
        when (ALL.getValue(key)) {
            Kind.SWITCH -> p.getBoolean(key, false).toString()
            Kind.NUMBER -> p.getInt(key, 0).toString()
            Kind.WORDS -> p.getString(key, null)
        }
    }.getOrNull()

    /** Sets [key] to what another device has (null: as it was at first); false: that is nothing this setting can be. */
    fun set(e: SharedPreferences.Editor, key: String, value: String?): Boolean {
        val kind = ALL[key] ?: return false
        if (value == null) { e.remove(key); return true }
        when (kind) {
            Kind.SWITCH -> e.putBoolean(key, value.toBooleanStrictOrNull() ?: return false)
            Kind.NUMBER -> e.putInt(key, value.toIntOrNull() ?: return false)
            Kind.WORDS -> e.putString(key, value.takeIf(WORDS::matches) ?: return false)
        }
        return true
    }

    /** One of a setting's own words, or several of them in an order. Each reader takes only those it knows. */
    private val WORDS = Regex("[a-z0-9_,]{0,2000}")
}
