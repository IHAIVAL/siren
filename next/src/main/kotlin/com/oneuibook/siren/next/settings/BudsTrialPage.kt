package com.oneuibook.siren.next.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.output.BudsTrial
import com.oneuibook.siren.next.output.BudsTrial.Sign

/** Settings > 디버그 > 버즈 진단 (test builds): one press a sign ([BudsTrial]), what came of each, and all of it to copy. */
@Composable
internal fun BudsTrialPage() {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SirenApp
    val running = BudsTrial.running
    val last = BudsTrial.results.lastOrNull()
    val n = Sign.entries.size
    Caption(stringResource(R.string.buds_trial_how))
    Group(null) {
        GroupRow(
            when {
                running != null -> stringResource(R.string.buds_trial_running, running.ordinal + 1, n)
                BudsTrial.next == null -> stringResource(R.string.buds_trial_again)
                else -> stringResource(R.string.buds_trial_press, BudsTrial.results.size + 1, n)
            }, BIcon.HEADPHONES,
            when {
                running != null -> stringResource(R.string.buds_trial_wait)
                BudsTrial.held == BudsTrial.Held.PLAYS_HERE -> stringResource(R.string.buds_trial_plays_here)
                BudsTrial.held == BudsTrial.Held.BUDS_HERE -> stringResource(R.string.buds_trial_buds_here)
                BudsTrial.next == null -> stringResource(R.string.buds_trial_done)
                last?.cameMs != null -> stringResource(R.string.buds_trial_back)
                else -> null
            }, { BudsTrial.press(app) })
    }
    if (BudsTrial.results.isNotEmpty()) Group(stringResource(R.string.buds_trial_results)) {
        for (r in BudsTrial.results) GroupRow("${r.sign.ordinal + 1}. " + stringResource(label(r.sign)), null, when {
            r.cameMs != null -> stringResource(R.string.buds_trial_came, r.cameMs / 1000f)
            r.not != null -> stringResource(R.string.buds_trial_not)
            else -> stringResource(R.string.buds_trial_stayed)
        })
    }
    Group(null) {
        GroupRow(stringResource(R.string.buds_trial_copy), BIcon.LIST, onClick = {
            ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Siren buds", budsCopied()))
            Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
        })
    }
    Caption(stringResource(R.string.buds_trial_note))
}

internal fun budsCopied(): String = "Siren ${BuildConfig.VERSION_NAME}, buds\n" +
    "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" +
    (com.oneuibook.siren.next.selftest.SelfTest.oneUi()?.let { ", One UI $it" } ?: "") + "\n" + BudsTrial.report()

private fun label(s: Sign) = when (s) {
    Sign.UNLOCK -> R.string.buds_sign_unlock
    Sign.CLIP -> R.string.buds_sign_clip
    Sign.CARD -> R.string.buds_sign_card
    Sign.SERVICE -> R.string.buds_sign_service
    Sign.SOUND -> R.string.buds_sign_sound
}
