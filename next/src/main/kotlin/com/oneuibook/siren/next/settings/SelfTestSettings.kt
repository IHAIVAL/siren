package com.oneuibook.siren.next.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.selftest.SelfTest

internal const val TAG_SELFTEST_ITEM = "selftest_item"

/**
 * Settings > 앱 정보 > 자가 진단 (old SelfTestPage): one row runs every check; the results come in as they finish, each
 * with its details on a tap; the report is copied as text or sent to the developer through Siren's relay (one tap, or
 * by itself after each run).
 */
@Composable
internal fun SelfTestSettings(m: BrowseModel) {
    val ctx = LocalContext.current
    val act = ctx as? Activity
    val look = LocalLook.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val l = Runnable { tick++ }
        SelfTest.listeners.add(l)
        onDispose { SelfTest.listeners.remove(l) }
    }
    val running = tick >= 0 && SelfTest.running
    val items = SelfTest.items.toList()
    val runLine = if (running) stringResource(R.string.selftest_running) + " · " + items.count { it.status != "RUN" } + " · " + SelfTest.phase
        else SelfTest.summaryLine(ctx)
    Group(null) {
        GroupRow(stringResource(R.string.selftest_run), BIcon.PLAY, runLine, { if (act != null && !SelfTest.running) SelfTest.start(act) })
    }
    Caption(stringResource(R.string.selftest_note))
    val relay = SelfTest.hasRelay()
    if (!running && items.isNotEmpty()) Group(stringResource(R.string.selftest_report)) {
        GroupRow(stringResource(R.string.selftest_copy), BIcon.LIST, onClick = {
            ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Siren self test", SelfTest.markdown()))
            Toast.makeText(ctx, R.string.copied, Toast.LENGTH_SHORT).show()
        })
        val up = when (val u = SelfTest.upload) {
            null -> stringResource(if (relay) R.string.selftest_send_ready else R.string.selftest_no_relay)
            "uploading" -> stringResource(R.string.selftest_sending)
            "ok" -> stringResource(R.string.selftest_sent) + when (SelfTest.relayNotice) {
                "budget80" -> " · " + stringResource(R.string.selftest_notice_budget80)
                "budget" -> " · " + stringResource(R.string.selftest_notice_budget)
                "credit" -> " · " + stringResource(R.string.selftest_notice_credit)
                else -> ""
            }
            else -> u
        }
        GroupRow(stringResource(R.string.selftest_send), BIcon.LINK, up, {
            val url = SelfTest.uploadUrl
            if (SelfTest.upload == "ok" && url != null) runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            else SelfTest.uploadNow(ctx)
        })
    }
    if (relay) {
        Group(stringResource(R.string.selftest_github)) {
            var auto by remember { mutableStateOf(m.prefs.getBoolean(SelfTest.PREF_AUTO, true)) }
            Toggle(BIcon.CLOCK, stringResource(R.string.selftest_send_auto), auto) { auto = it; m.prefs.edit().putBoolean(SelfTest.PREF_AUTO, it).apply() }
        }
        Caption(stringResource(R.string.selftest_relay_note, SelfTest.REPO, SelfTest.BRANCH))
    }
    var section: String? = null
    val groups = ArrayList<Pair<String, ArrayList<SelfTest.Item>>>()
    for (it in items) {
        if (it.section != section) { section = it.section; groups.add(it.section to ArrayList()) }
        groups.last().second.add(it)
    }
    for ((sec, list) in groups) Group(sectionName(sec)) {
        for (it in list) {
            Column(Modifier.fillMaxWidth().testTag(TAG_SELFTEST_ITEM).pressable(Press.ROW, { if (act != null) showDetail(act, it) }).padding(horizontal = 20.dp, vertical = 12.dp)) {
                BasicText(it.name, style = TextStyle(fontSize = 16.sp, color = look.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(statusText(it.status) + (if (it.summary.isNotEmpty()) " · " + it.summary else ""),
                        style = TextStyle(fontSize = 13.5.sp, color = statusColor(it.status, look.accent, look.text2)), maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun statusText(s: String): String = stringResource(when (s) {
    "PASS" -> R.string.selftest_pass
    "FAIL" -> R.string.selftest_fail
    "WARN" -> R.string.selftest_warn
    "SKIP" -> R.string.selftest_skip
    "INFO" -> R.string.selftest_info
    else -> R.string.selftest_running
})

private fun statusColor(s: String, accent: Color, text2: Color): Color = when (s) {
    "PASS" -> Color(0xFF34B565)
    "FAIL" -> Color(0xFFE5484D)
    "WARN" -> Color(0xFFF0A020)
    "RUN" -> accent
    else -> text2
}

@Composable
private fun sectionName(s: String): String = when (s) {
    "device" -> stringResource(R.string.selftest_sec_device)
    "player" -> stringResource(R.string.selftest_sec_player)
    "spotify" -> "Spotify"
    "lyrics" -> stringResource(R.string.set_lyrics)
    "playback" -> stringResource(R.string.set_playback)
    "transitions" -> stringResource(R.string.selftest_sec_transitions)
    else -> s
}

private fun showDetail(a: Activity, it: SelfTest.Item) {
    val den = a.resources.displayMetrics.density
    val status = a.getString(when (it.status) {
        "PASS" -> R.string.selftest_pass; "FAIL" -> R.string.selftest_fail; "WARN" -> R.string.selftest_warn
        "SKIP" -> R.string.selftest_skip; "INFO" -> R.string.selftest_info; else -> R.string.selftest_running
    })
    val text = SelfTest.scrub(status + " · " + it.summary + (if (it.ms > 0) " (" + it.ms + " ms)" else "") + "\n\n" + it.detail.toString())
    val tv = TextView(a).apply {
        setText(text)
        setTextIsSelectable(true)
        typeface = Typeface.MONOSPACE
        textSize = 12f
        setPadding(Math.round(22 * den), Math.round(8 * den), Math.round(22 * den), Math.round(8 * den))
    }
    AlertDialog.Builder(a)
        .setTitle(it.name)
        .setView(ScrollView(a).apply { addView(tv) })
        .setPositiveButton(R.string.selftest_copy) { _, _ ->
            a.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(it.name, it.name + "\n" + text))
            Toast.makeText(a, R.string.copied, Toast.LENGTH_SHORT).show()
        }
        .setNegativeButton(R.string.close, null)
        .show()
}
