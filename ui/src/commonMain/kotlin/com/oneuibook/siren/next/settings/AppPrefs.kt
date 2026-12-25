package com.oneuibook.siren.next.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The app-wide look the settings choose (old Settings > Appearance, Ui.resolveAccent): theme (system / light / dark) and
 * accent (seven colours, the phone's dynamic colour, a custom RGB one, or the playing cover's). The shell reads [dark] and
 * [accent] for the player too.
 */
class AppPrefs(private val prefs: SharedPreferences) {
    companion object {
        const val THEME = "theme"
        const val ACCENT = "accent_color"
        const val ACCENT_RGB = "accent_rgb"
        const val ACCENT_RGB_DEFAULT = 0xFF387AFF.toInt()
        const val ACCENT_DEFAULT = 0xFFE92D44.toInt()
        val THEMES = listOf("system", "light", "dark")
        val KEYS = listOf("red", "blue", "violet", "teal", "green", "orange", "pink", "dynamic", "custom", "album")
        val COLORS = listOf(0xFFE92D44, 0xFF387AFF, 0xFF7B61FF, 0xFF0FB59D, 0xFF28B457, 0xFFF26D21, 0xFFE84593, 0, 0, 0).map { it.toInt() }
        val LABELS = listOf(R.string.accent_red, R.string.accent_blue, R.string.accent_violet, R.string.accent_teal, R.string.accent_green,
            R.string.accent_orange, R.string.accent_pink, R.string.accent_dynamic, R.string.accent_custom, R.string.accent_album)
    }

    private fun keptTheme() = prefs.getString(THEME, "system")!!.takeIf { it in THEMES } ?: "system"
    private fun keptAccent() = prefs.getString(ACCENT, "red")!!.takeIf { it in KEYS } ?: "red"
    private fun keptRgb() = prefs.getInt(ACCENT_RGB, ACCENT_RGB_DEFAULT) or 0xFF000000.toInt()

    private val _theme = MutableStateFlow(keptTheme())
    val theme: StateFlow<String> = _theme
    private val _accentKey = MutableStateFlow(keptAccent())
    val accentKey: StateFlow<String> = _accentKey
    private val _rgb = MutableStateFlow(keptRgb())
    val rgb: StateFlow<Int> = _rgb

    fun setTheme(t: String) { if (t in THEMES) { prefs.edit().putString(THEME, t).apply(); _theme.value = t } }
    fun setAccent(k: String) { if (k in KEYS) { prefs.edit().putString(ACCENT, k).apply(); _accentKey.value = k } }
    fun setRgb(c: Int) { val v = c or 0xFF000000.toInt(); prefs.edit().putInt(ACCENT_RGB, v).apply(); _rgb.value = v }

    /** The settings were put in from outside (a backup): read again. */
    fun again() { _theme.value = keptTheme(); _accentKey.value = keptAccent(); _rgb.value = keptRgb() }

    /** Dark or not: the setting, else the system's. */
    fun dark(systemDark: Boolean) = when (theme.value) { "dark" -> true; "light" -> false; else -> systemDark }

    /**
     * The accent for [key]: [cover] is the playing cover's colour (0: none yet) for "album", made to fit the theme
     * ([AccentFit]: the same hue, light enough on a dark page and dark enough on a light one).
     */
    fun accent(c: Context, dark: Boolean, key: String = accentKey.value, cover: Int = 0): Color = Color(when (key) {
        "custom" -> rgb.value
        "album" -> if (cover != 0) AccentFit.fit(cover, dark) else ACCENT_DEFAULT
        "dynamic" -> runCatching { c.getColor(if (dark) android.R.color.system_accent1_300 else android.R.color.system_accent1_600) or 0xFF000000.toInt() }
            .getOrDefault(ACCENT_DEFAULT)
        else -> COLORS[KEYS.indexOf(key).coerceAtLeast(0)].takeIf { it != 0 } ?: ACCENT_DEFAULT
    })
}
