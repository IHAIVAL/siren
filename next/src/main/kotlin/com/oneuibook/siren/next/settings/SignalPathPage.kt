package com.oneuibook.siren.next.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.output.ExactTest
import com.oneuibook.siren.next.output.SignalFacts
import com.oneuibook.siren.next.output.SignalPath
import com.oneuibook.siren.next.output.SignalPath.Mark
import com.oneuibook.siren.next.output.SignalProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** How often the page looks again while it is on screen (the volume, another song, a DAC plugged in). */
private const val LOOK_MS = 1000L

/**
 * Settings > 소리 > 신호 경로 확인 (docs/WIRED_LOSSLESS_PLAN.md W1): the sound's way from the song to the output with what
 * was read of each step, what this phone offers for the wired gear plugged in, and all of it to copy. It only reads; the
 * one thing that sounds here is the bit-perfect test's tone, on a press ([ExactTestRows]).
 */
@Composable
internal fun SignalPathPage() {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as SirenApp
    val life = LocalLifecycleOwner.current
    val now by app.routes.now.collectAsState()
    val probe = remember { SignalProbe(app) }
    val facts by produceState(SignalProbe.test, now) {
        if (SignalProbe.test == null) life.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val song = probe.song()
                value = withContext(Dispatchers.Default) { probe.read(song) }
                delay(LOOK_MS)
            }
        }
    }
    val f = facts ?: return
    val path = remember(f, ctx) { SignalPath.of(f) { res, a -> ctx.getString(res, *a) } }
    Head(path.head)
    if (path.steps.isNotEmpty()) {
        Group(stringResource(R.string.sig_steps)) { Steps(path.steps, "signal_steps") }
        Caption(stringResource(R.string.sig_note))
    }
    if (path.wired.isEmpty()) Group(stringResource(R.string.sig_wired)) {
        Steps(listOf(SignalPath.Step(Mark.UNSEEN, "", stringResource(R.string.sig_wired_empty), stringResource(R.string.sig_wired_empty_note))), "signal_wired", joined = false)
    }
    val wired = stringResource(R.string.sig_wired)
    path.wired.forEach { w ->
        Group(if (w.name.isEmpty()) wired else "$wired · ${w.name}") { Steps(listOf(w.head) + w.rows, "signal_wired", joined = false) }
    }
    ExactTestRows(f)
    Group(null) {
        GroupRow(stringResource(R.string.sig_copy), BIcon.LIST, onClick = {
            // (the test's results as they are now: an answer given this second is in it)
            val said = if (SignalProbe.test == null) f.copy(exact = ExactTest.state.value.results) else f
            ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Siren signal path", copied(said)))
            Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
        })
    }
    Caption(stringResource(R.string.sig_copy_without))
}

/** What the copy button copies: the app, the phone's model and Android, then [SignalPath.report]. */
internal fun copied(f: SignalFacts): String = "Siren ${BuildConfig.VERSION_NAME}, signal path\n" +
    "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" +
    (com.oneuibook.siren.next.selftest.SelfTest.oneUi()?.let { ", One UI $it" } ?: "") + "\n" + SignalPath.report(f)

private fun icon(m: Mark) = when (m) {
    Mark.OK, Mark.PART, Mark.YES -> BIcon.CHECK
    Mark.CHANGED -> BIcon.SLIDERS
    Mark.UNSEEN -> BIcon.INFO
    Mark.NO, Mark.FAIL -> BIcon.CLOSE
}

private fun tint(m: Mark) = Color(when (m) {
    Mark.OK, Mark.YES -> 0xFF34B565
    Mark.PART -> 0xFF2E9BEF
    Mark.CHANGED -> 0xFFD4A017
    Mark.FAIL -> 0xFFE5484D
    Mark.UNSEEN, Mark.NO -> 0xFF8E8E93
})

/** The mark in words; none where the row's own value is the answer. */
@Composable
private fun said(s: SignalPath.Step) = if (s.tag.isEmpty()) "" else when (s.mark) {
    Mark.OK, Mark.PART -> stringResource(R.string.sig_ok)
    Mark.CHANGED -> stringResource(R.string.sig_changed)
    Mark.FAIL -> stringResource(R.string.sig_failed)
    Mark.UNSEEN -> stringResource(R.string.sig_unseen)
    Mark.YES, Mark.NO -> ""
}

/** The state in one word and one sentence. */
@Composable
private fun Head(s: SignalPath.Step) {
    val look = LocalLook.current
    Group(null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag("signal_head"), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(tint(s.mark).copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon(s.mark), tint(s.mark), Modifier.size(26.dp), size = 22f)
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                BasicText(s.value, style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = look.text))
                BasicText(s.note, Modifier.padding(top = 3.dp), style = TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp, color = look.text2))
            }
        }
    }
}

/** [steps] one under the other; [joined]: the sound goes from one to the next. */
@Composable
internal fun Steps(steps: List<SignalPath.Step>, tag: String, joined: Boolean = true) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp).testTag(tag)) {
        steps.forEachIndexed { i, s ->
            if (i > 0) { if (joined) Connector() else Spacer(Modifier.height(14.dp)) }
            Step(icon(s.mark), tint(s.mark), s.tag, s.value, said(s), s.note)
        }
    }
}
