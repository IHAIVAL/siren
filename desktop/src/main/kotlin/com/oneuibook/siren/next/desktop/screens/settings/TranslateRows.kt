package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Chip
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.lyrics.MachineTranslate as MT

/** Settings > Lyrics > the engine that translates what nobody did (the phone's MachineTranslateSettings), and the user's own keys for it. */
internal fun translateRows(app: PcApp) = Settings(R.string.mt_group,
    Setting.Own(R.string.mt_engine, R.string.mt_note, R.string.mt_engine_gweb, R.string.mt_key, R.string.mt_key_help_deepl, R.string.mt_key_help_google, R.string.mt_key_help_papago) { Translation(app) })

/** (the phone's own translator is Android's) */
private val ENGINES = MT.ENGINES - MT.DEVICE

/** A key of an engine's: what it is called, where the user gets it, and where it is kept. */
private class Key(val name: String, val help: Int, val kept: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Translation(app: PcApp) {
    val prefs = app.browse.prefs
    var now by remember { mutableStateOf(MT.engine(prefs).takeIf { it in ENGINES } ?: MT.OFF) }
    Note(stringResource(R.string.mt_note), Modifier.padding(bottom = 10.dp), lines = 6)
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (e in ENGINES) Chip(MT.engineName(e, "", stringResource(R.string.mt_engine_off), stringResource(R.string.mt_engine_gweb)), e == now) {
            if (e != now) { now = e; prefs.edit().putString(MT.PREF_ENGINE, e).apply(); app.findLyricsAgain() }
        }
    }
    if (now == MT.GWEB) Note(stringResource(R.string.mt_gweb_note), lines = 6)
    val word = stringResource(R.string.mt_key)
    for (k in when (now) {
        MT.DEEPL -> listOf(Key("DeepL $word", R.string.mt_key_help_deepl, MT.KEY_DEEPL))
        MT.GOOGLE -> listOf(Key("Google $word", R.string.mt_key_help_google, MT.KEY_GOOGLE))
        MT.PAPAGO -> listOf(Key("Papago Client ID", R.string.mt_key_help_papago, MT.KEY_PAPAGO_ID), Key("Papago Client Secret", R.string.mt_key_help_papago, MT.KEY_PAPAGO_SECRET))
        else -> emptyList()
    }) androidx.compose.runtime.key(k.kept) { KeyRow(app, k) }
}

/** A key is typed or pasted in as dots, kept sealed ([SecureVault]) and never shown again; another one takes its place once it is taken out. */
@Composable
private fun KeyRow(app: PcApp, k: Key) {
    val prefs = app.browse.prefs
    var has by remember { mutableStateOf(SecureVault.has(prefs, k.kept)) }
    SettingRow(k.name, stringResource(if (has) R.string.key_set else k.help), icon = BIcon.KEY, line = has) {
        if (has) WordButton(stringResource(R.string.key_remove)) { SecureVault.remove(prefs, k.kept); has = false; app.findLyricsAgain() }
    }
    if (has) return
    val typed = remember { TextFieldState() }
    fun save() {
        val t = typed.text.trim().toString()
        if (t.isEmpty()) return
        if (SecureVault.put(prefs, k.kept, t)) { has = true; app.findLyricsAgain() } else app.say(app.getString(R.string.action_failed))
        typed.clearText()
    }
    Row(Modifier.fillMaxWidth().padding(start = 32.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(typed, k.name, Modifier.weight(1f, fill = false).widthIn(max = 340.dp).fillMaxWidth(), enter = ::save, secret = true)
        WordButton(stringResource(R.string.save), Modifier.padding(start = 8.dp), onClick = ::save)
    }
}
