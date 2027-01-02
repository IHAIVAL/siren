package com.oneuibook.siren.next.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.spotify.soloist.LinuxRuntime
import com.oneuibook.siren.next.spotify.soloist.RuntimeCheck

/** Settings > 디버그 > 리눅스 런타임 확인 (test builds): a tap runs [RuntimeCheck], the row says what worked and what did not. */
@Composable
internal fun LinuxCheckRow() {
    val ctx = LocalContext.current
    val unusable = remember { LinuxRuntime(ctx, RuntimeCheck.FOLDER).unusable }
    val found = RuntimeCheck.found
    GroupRow(stringResource(R.string.linux_check), BIcon.CHECK, when {
        unusable != null -> linuxUnusable(unusable)
        RuntimeCheck.running -> stringResource(R.string.linux_check_running)
        found == null -> stringResource(R.string.linux_check_idle)
        found.isEmpty() -> stringResource(R.string.linux_check_not_begun)
        else -> found.map { linuxWay(it) }.joinToString("\n")
    }, { if (unusable == null) RuntimeCheck.start(ctx) })
}

/** Why no Linux program runs here, in words. */
@Composable
internal fun linuxUnusable(why: LinuxRuntime.Unusable): String = stringResource(when (why) {
    LinuxRuntime.Unusable.NOT_IN_BUILD -> R.string.linux_not_in_build
    LinuxRuntime.Unusable.OLD_ANDROID -> R.string.linux_old_android
})

@Composable
private fun linuxWay(w: RuntimeCheck.Way): String {
    val how = stringResource(if (w.how == LinuxRuntime.How.FILE) R.string.linux_check_file else R.string.linux_check_memory)
    if (w.well) return stringResource(R.string.linux_check_well, how, w.good.size)
    return stringResource(R.string.linux_check_bad, how, listOfNotNull(
        when {
            w.ended.late -> stringResource(R.string.linux_check_late)
            !w.whole -> stringResource(R.string.linux_check_ended, w.ended.code)
            else -> null
        },
        w.bad.joinToString(", ").ifEmpty { null },
        if (w.whole && !w.sound.well) stringResource(R.string.linux_check_sound) else null,
    ).joinToString(", ").ifEmpty { stringResource(R.string.linux_check_ended, w.ended.code) })
}
