package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcLanguage
import com.oneuibook.siren.next.desktop.design.Picker
import com.oneuibook.siren.next.desktop.design.SettingRow

internal fun generalRows(app: PcApp): List<Settings> = listOf(Settings(null, Setting.Own(R.string.set_language, R.string.lang_system, R.string.pc_language_note) { Language(app) }))

/** The language Siren speaks, each called by its own name. */
@Composable
private fun Language(app: PcApp) = SettingRow(stringResource(R.string.set_language), stringResource(R.string.pc_language_note)) {
    Picker("pc_language", PcLanguage.ALL.map { it to (NAMES[it] ?: stringResource(R.string.lang_system)) }, app.language.now) {
        if (it != app.language.now) { app.shell.settingsAgain = "general"; app.speak(it) }
    }
}

private val NAMES = mapOf("ko" to "한국어", "en" to "English", "ja" to "日本語")
