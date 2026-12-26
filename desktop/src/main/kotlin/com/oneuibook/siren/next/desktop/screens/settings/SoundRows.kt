package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.local.LocalSound

/** What is made of the sound of the songs Siren plays itself (the phone's SoundSettings). [heard]: the song that plays hears of it. */
internal fun soundRows(app: PcApp, heard: (Boolean) -> Unit): List<Settings> {
    val prefs = app.browse.prefs
    return listOf(Settings(null,
        Setting.Amount(R.string.bpa_balance, BALANCE_STEPS, R.string.pc_balance_note, now = { (LocalSound.balance(prefs) + 100) * BALANCE_STEPS / 200 }, says = { at ->
            val b = LocalSound.balanceOf(at / BALANCE_STEPS.toFloat())
            if (b == 0) stringResource(R.string.bpa_balance_center) else if (b < 0) "L ${-b}%" else "R $b%"
        }) { prefs.edit().putInt(LocalSound.PREF_BALANCE, LocalSound.balanceOf(it / BALANCE_STEPS.toFloat())).apply(); heard(true) }))
}

/** As many as the phone's. */
private const val BALANCE_STEPS = 20
