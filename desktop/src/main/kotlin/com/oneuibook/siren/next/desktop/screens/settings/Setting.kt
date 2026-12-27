package com.oneuibook.siren.next.desktop.screens.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.design.Segments
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Slider
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.soft
import kotlin.math.roundToInt

/** The settings' parts, at their left. [pages]: what the shared screens call them ([com.oneuibook.siren.next.browse.Route.Settings]). */
internal enum class Part(val title: Int, val icon: BIcon, vararg val pages: String) {
    ACCOUNTS(R.string.pc_set_accounts, BIcon.PROFILE, "main", "account", "guide", "ytm_account", "handover_give", "handover_take"),
    GENERAL(R.string.set_general, BIcon.SETTINGS, "general"),
    FOLDERS(R.string.pc_set_folders, BIcon.STORAGE, "net"),
    LINK(R.string.link_title, BIcon.LINK, "link"),
    PLAYBACK(R.string.set_playback, BIcon.PLAY, "playback", "scrobble"),
    SOUND(R.string.sound_title, BIcon.HEADPHONES, "sound", "soloist"),
    LYRICS(R.string.set_lyrics, BIcon.LYRICS, "lyrics"),
    LOOK(R.string.set_appearance, BIcon.APPEARANCE, "appearance"),
    HOME(R.string.set_content, BIcon.CONTENT, "look_home"),
    WINDOW(R.string.pc_set_window, BIcon.DEVICE, "window"),
    STORAGE(R.string.set_storage, BIcon.DOWNLOAD, "storage"),
    ABOUT(R.string.set_about, BIcon.INFO, "about", "licenses");

    companion object { fun of(page: String): Part = entries.firstOrNull { page in it.pages } ?: ACCOUNTS }
}

/**
 * One thing the user can set. What it is called ([name]) and what is said of it ([note], and [words] that stand in it) is what the
 * search looks in; the rest is how it is set and where that is kept.
 */
internal sealed class Setting(val name: Int, val note: Int?, val words: List<Int> = emptyList()) {
    /** On or off, kept as [key]. [then]: what else is to know. */
    class Switch(val key: String, val default: Boolean, name: Int, note: Int? = null, val then: (Boolean) -> Unit = {}) : Setting(name, note)

    /** The same of what keeps it itself. */
    class Turn(name: Int, note: Int? = null, val on: () -> Boolean, val turn: (Boolean) -> Unit) : Setting(name, note)

    /** One of a few. [there]: only while this holds. */
    class Choice(name: Int, val of: List<Pair<String, Int>>, note: Int? = null, val there: () -> Boolean = { true }, val now: () -> String, val pick: (String) -> Unit) : Setting(name, note, of.map { it.second })

    /** So much of [steps]. [on]: only while this holds can it be set. [moves] hears of the way there. */
    class Amount(name: Int, val steps: Int, note: Int? = null, val on: () -> Boolean = { true }, val moves: (Int) -> Unit = {}, val now: () -> Int, val says: @Composable (Int) -> String, val put: (Int) -> Unit) : Setting(name, note)

    /** What is no single value. */
    class Own(name: Int, vararg words: Int, val draw: @Composable () -> Unit) : Setting(name, null, words.toList())
}

/** Settings that stand together. */
internal class Settings(val title: Int?, vararg val all: Setting)

/** [turned]: counts what was set, for a row that hangs on another. */
@Composable
internal fun SettingLine(s: Setting, prefs: SharedPreferences, turned: Int, turn: () -> Unit) {
    val look = LocalLook.current
    val name = stringResource(s.name)
    val note = s.note?.let { stringResource(it) }
    when (s) {
        is Setting.Switch -> {
            var on by remember(s.key) { mutableStateOf(prefs.getBoolean(s.key, s.default)) }
            SettingRow(name, note) { Toggle(on, name) { on = it; prefs.edit().putBoolean(s.key, it).apply(); s.then(it); turn() } }
        }
        is Setting.Turn -> {
            var on by remember(s.name) { mutableStateOf(s.on()) }
            SettingRow(name, note) { Toggle(on, name) { on = it; s.turn(it); turn() } }
        }
        is Setting.Choice -> if (turned >= 0 && s.there()) {
            var now by remember(s.name) { mutableStateOf(s.now()) }
            SettingRow(name, note) { Segments(s.of.map { (k, n) -> k to stringResource(n) }, now, Modifier.width((s.of.size * 96).dp)) { now = it; s.pick(it); turn() } }
        }
        is Setting.Amount -> {
            val on = turned >= 0 && s.on()
            var now by remember(s.name) { mutableIntStateOf(s.now()) }
            fun of(k: Float) = (k * s.steps).roundToInt()
            SettingRow(name, note, if (on) Modifier else Modifier.alpha(0.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Words(s.says(now), ink(Sizes.SMALL, look.text2), Modifier.padding(end = 12.dp))
                    Slider({ now / s.steps.toFloat() }, name, Modifier.width(200.dp), look.accent, look.soft, enabled = on, turn = 1f / s.steps, moves = { now = of(it); s.moves(now) }) { now = of(it); s.put(now); turn() }
                }
            }
        }
        is Setting.Own -> s.draw()
    }
}
