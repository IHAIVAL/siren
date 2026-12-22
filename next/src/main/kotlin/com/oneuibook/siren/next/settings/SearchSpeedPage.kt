package com.oneuibook.siren.next.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.SearchTrace
import com.oneuibook.siren.next.state.Source

/**
 * Settings > 디버그 > 검색 속도: the last searches' times ([SearchTrace]) in words, small enough for one screenshot (the
 * user sends a picture of it, not a self-test report).
 */
@Composable
internal fun SearchSpeedPage() {
    val searches = SearchTrace.searches()
    Caption(stringResource(R.string.speed_note))
    SearchTrace.keyboards().firstOrNull()?.let { k ->
        Group(stringResource(R.string.speed_keyboard)) {
            Line(stringResource(R.string.speed_dropped), "${k.dropped} / ${k.frames + k.dropped}")
            Line(stringResource(R.string.speed_longest), stringResource(R.string.speed_longest_at, k.worstMs, k.worstAtMs))
            Line(stringResource(R.string.speed_rate), "${k.hz} Hz")
            k.cost?.let { c ->
                for ((label, p) in listOf(R.string.speed_cost_wait to c.wait, R.string.speed_cost_ui to c.ui, R.string.speed_cost_render to c.render, R.string.speed_cost_gpu to c.gpu))
                    Line(stringResource(label), stringResource(R.string.speed_cost, p.over, p.worstMs))
            }
            k.where?.let { w ->
                Line(stringResource(R.string.speed_where), listOf(stringResource(if (w.first) R.string.speed_where_first else R.string.speed_where_again),
                    stringResource(if (w.results) R.string.speed_where_results else R.string.speed_where_empty),
                    stringResource(if (w.playing) R.string.speed_where_playing else R.string.speed_where_quiet)).joinToString(" · "))
            }
            val before = SearchTrace.keyboards().drop(1)
            if (before.isNotEmpty()) Line(stringResource(R.string.speed_before), before.joinToString("\n") { "${it.dropped} / ${it.frames + it.dropped} · ${it.worstMs} ms" })
        }
    }
    if (searches.isEmpty()) Caption(stringResource(R.string.speed_none))
    searches.forEachIndexed { i, s ->
        Group(stringResource(R.string.speed_search, i + 1, s.letters)) {
            Line(stringResource(R.string.speed_suggest), ms(s.suggestMs))
            Line(stringResource(R.string.speed_preview), bySource(s.preview) { "$it ms" })
            Line(stringResource(R.string.speed_enter), bySource(s.rows) { "$it ms" })
            Line(stringResource(R.string.speed_sound), s.starts.map { "${it.ms} ms " + stringResource(if (it.known) R.string.speed_sound_known else R.string.speed_sound_asked) }
                .joinToString("\n").ifEmpty { "-" })
            Line(stringResource(R.string.speed_sent), bySource(s.sent) { "$it" })
            Line(stringResource(R.string.speed_web), "${s.webWaitMs} ms")
        }
    }
}

private fun ms(v: Long) = if (v < 0) "-" else "$v ms"

@Composable
private fun <T> bySource(m: Map<Source, T>, text: (T) -> String): String {
    val out = ArrayList<String>()
    for ((k, v) in m) out += stringResource(when (k) {
        Source.SPOTIFY -> R.string.nav_source_spotify
        Source.YTM -> R.string.nav_source_ytm
        else -> R.string.nav_source_local
    }) + " " + text(v)
    return out.joinToString(" · ").ifEmpty { "-" }
}

@Composable
private fun Line(label: String, value: String) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.weight(1f).padding(end = 12.dp), style = TextStyle(fontSize = 14.sp, color = look.text2))
        BasicText(value, Modifier.weight(1f), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text, textAlign = TextAlign.End))
    }
}
