package com.oneuibook.siren.next.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.output.ExactTest
import com.oneuibook.siren.next.output.SignalFacts
import com.oneuibook.siren.next.output.SignalPath
import com.oneuibook.siren.next.output.SignalProbe

/**
 * The signal path page's bit-perfect test ([ExactTest]), for the USB device the sound goes to: what to do first, the
 * button, what came of it, and the one thing only the user can hear. Left or sent away, the page ends the tone.
 */
@Composable
internal fun ExactTestRows(f: SignalFacts) {
    val w = f.wired.firstOrNull { it.id == f.out.id && ExactTest.formats(it).isNotEmpty() } ?: f.wired.firstOrNull { ExactTest.formats(it).isNotEmpty() } ?: return
    if (f.sdk < SignalPath.ANDROID_14) return
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SirenApp
    val s by ExactTest.state.collectAsState()
    val player by app.store.state.collectAsState()
    LifecycleStartEffect(Unit) { onStopOrDispose { ExactTest.stop(ExactTest.Stop.LEFT) } }
    val runs = s.stage != ExactTest.Stage.IDLE
    val why = when {
        runs -> null
        player.playback.playing && !player.output.remote -> R.string.sig_xt_busy
        w.id != f.out.id -> R.string.sig_xt_elsewhere
        else -> null
    }
    val value = when (s.stage) {
        ExactTest.Stage.OPENING -> R.string.sig_xt_opening
        ExactTest.Stage.TONE -> R.string.sig_xt_sounds
        ExactTest.Stage.REST -> R.string.sig_xt_rest
        ExactTest.Stage.IDLE -> why ?: if (s.refused) R.string.sig_xt_again else null
    }
    Group(stringResource(R.string.sig_xt)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp).testTag("exact_ears")) {
            Step(BIcon.HEADPHONES, Color(0xFFD4A017), "", stringResource(R.string.sig_xt_ears), note = stringResource(R.string.sig_xt_ears_note))
        }
        GroupRow(stringResource(if (runs) R.string.sig_xt_stop else R.string.sig_xt_play), if (runs) BIcon.PAUSE else BIcon.PLAY, value?.let { stringResource(it) },
            if (why != null) null else ({ if (runs) ExactTest.stop(ExactTest.Stop.PRESSED) else ExactTest.press(w) }))
    }
    val r = (if (SignalProbe.test == null) s.results else f.exact).firstOrNull { it.name == w.name }
    // (while the tone is there only the keys matter; what it says follows when the sound is over)
    if (r != null && s.stage != ExactTest.Stage.OPENING && s.stage != ExactTest.Stage.TONE) Group(null) {
        Steps(SignalPath.exact(r) { res, a -> ctx.getString(res, *a) }, "exact_result", joined = false)
        if (r.tone != null) {
            BasicText(stringResource(R.string.sig_xt_ask), Modifier.padding(horizontal = 20.dp).padding(top = 4.dp),
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = LocalLook.current.text))
            Chips(listOf(R.string.sig_xt_same, R.string.sig_xt_changed, R.string.sig_xt_nothing), r.heard?.ordinal ?: -1,
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp).testTag("exact_heard")) { ExactTest.answer(r.name, ExactTest.Heard.entries[it]) }
        }
    }
    Caption(stringResource(R.string.sig_xt_note))
}
