package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.local.LocalSound

/** What is made of the sound of the songs Siren plays itself (the phone's SoundSettings), and the way it goes. [heard]: the song that plays hears of it. */
internal fun soundRows(app: PcApp, heard: (Boolean) -> Unit): List<Settings> {
    val prefs = app.browse.prefs
    val turned = mutableIntStateOf(0)
    return listOf(Settings(null,
        Setting.Amount(R.string.bpa_balance, BALANCE_STEPS, R.string.pc_balance_note, now = { (LocalSound.balance(prefs) + 100) * BALANCE_STEPS / 200 }, says = { at ->
            val b = LocalSound.balanceOf(at / BALANCE_STEPS.toFloat())
            if (b == 0) stringResource(R.string.bpa_balance_center) else if (b < 0) "L ${-b}%" else "R $b%"
        }) { prefs.edit().putInt(LocalSound.PREF_BALANCE, LocalSound.balanceOf(it / BALANCE_STEPS.toFloat())).apply(); heard(true); turned.intValue++ },
        Setting.Turn(R.string.pc_excl, R.string.pc_excl_note, on = { app.exclusive.on }, turn = app.exclusive::turn),
        Setting.Own(R.string.bpa_signal_path, R.string.bpa_step_source, R.string.bpa_step_engine, R.string.bpa_step_output, R.string.pc_sig_out, R.string.pc_sig_mixer) { SignalPath(app, turned::intValue) }))
}

/** As many as the phone's. */
private const val BALANCE_STEPS = 20
