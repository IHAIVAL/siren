package com.oneuibook.siren.next.settings

import android.content.Context
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.pregen.Pregen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Settings > Storage > 좋아요한 곡 미리 준비 (old Settings.java storage page, user 2026-12-02): the switch, "only while
 * charging", how far it is (every second while a run goes), run now / stop, the songs whose lyrics lack something, and
 * the mirrors made ahead with their size.
 */
@Composable
fun PregenGroup(m: BrowseModel) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(Pregen.enabled(ctx)) }
    var charging by remember { mutableStateOf(Pregen.chargingOnly(ctx)) }
    var gaps by remember { mutableStateOf("…") }
    var bytes by remember { mutableStateOf(0L) }
    var clipBytes by remember { mutableStateOf(0L) }
    val app = ctx.applicationContext as? SirenApp
    val cleared = stringResource(R.string.cleared)
    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) {
            bytes = Pregen.mirrorBytes(ctx)
            clipBytes = runCatching { app?.canvas?.aheadBytes() }.getOrNull() ?: 0L
            gaps = gapsSummary(ctx)
        }
        // (refreshed every second while a run goes)
        if (Pregen.running) { delay(1000); tick++ }
    }
    Group(stringResource(R.string.pregen_group)) {
        Toggle(BIcon.HEART_FILL, stringResource(R.string.pregen_on), on) {
            on = it; m.prefs.edit().putBoolean(Pregen.PREF_ON, it).apply(); Pregen.schedule(ctx)
        }
        Toggle(BIcon.CLOCK, stringResource(R.string.pregen_charging), charging) {
            charging = it; m.prefs.edit().putBoolean(Pregen.PREF_CHARGING, it).apply(); Pregen.reschedule(ctx)
        }
        GroupRow(stringResource(R.string.pregen_status), BIcon.LYRICS, remember(tick, on) { state(ctx) }, { tick++ })
        GroupRow(stringResource(if (Pregen.running) R.string.pregen_stop else R.string.pregen_run_now), BIcon.REPEAT, onClick = {
            if (Pregen.running) Pregen.stop() else Pregen.start(ctx, true, null)
            tick++
        })
        // (user 2026-12-02, "싱크가사 못찾은놈, 정확한 번역 매치 못찾은 애들 모아서 알려줘")
        GroupRow(stringResource(R.string.pregen_gaps), BIcon.LYRICS, gaps, { m.open(Route.Settings("pregen_gaps")) })
        // (2.0.0 b68 item 31, user "미리만든 가사 미러 캔버스 조회 가능하게": per song, what was made and a look at it)
        GroupRow(stringResource(R.string.pregen_made), BIcon.LIST, onClick = { m.open(Route.Settings("pregen_made")) })
        GroupRow(stringResource(R.string.pregen_clear), BIcon.CLOSE, mb(bytes), {
            Pregen.clearMirrors(ctx)
            tick++
            Toast.makeText(ctx, cleared, Toast.LENGTH_SHORT).show()
        })
    }
    // (Canvas O3: the liked songs' clips kept as data, their size and clearing; fetched by the same run)
    Group(null) {
        GroupRow(stringResource(R.string.canvas_liked_clear), BIcon.VIDEO, mb(clipBytes), {
            app?.canvas?.clearAhead()
            tick++
            Toast.makeText(ctx, cleared, Toast.LENGTH_SHORT).show()
        })
    }
    Caption(stringResource(R.string.pregen_note))
    Caption(stringResource(R.string.canvas_liked_note))
}

private fun mb(b: Long) = if (b < 1024 * 1024) "%d KB".format(b / 1024) else "%.1f MB".format(b / (1024.0 * 1024.0))

private fun gapsSummary(c: Context): String {
    val g = runCatching { Pregen.gaps(Pregen.dir(c)) }.getOrDefault(emptyList())
    val s = g.count { (it.gap and Pregen.GAP_SYNC) != 0 }
    val t = g.count { (it.gap and (Pregen.GAP_TRANS or Pregen.GAP_ENGINE)) != 0 }
    return if (s == 0 && t == 0) c.getString(R.string.pregen_gaps_none) else c.getString(R.string.pregen_gaps_sub, s, t)
}

/** The liked songs made ready ahead: how far, or why the last run stopped, or not run yet (old Settings.pregenState). */
private fun state(c: Context): String {
    if (Pregen.running || Pregen.total > 0) {
        var s = c.getString(R.string.pregen_progress, Pregen.ready, Pregen.total, Pregen.percent()) + "\n" +
            c.getString(R.string.pregen_detail, Pregen.withLyrics, Pregen.withMirrors)
        if (Pregen.videoLeft > 0) s += "\n" + c.getString(R.string.pregen_video_left, Pregen.videoLeft)
        val cur = Pregen.current
        if (Pregen.running && cur != null) s += "\n" + c.getString(R.string.pregen_notify_title, minOf(Pregen.position + 1, Pregen.total), Pregen.total) +
            "\n" + c.getString(R.string.pregen_now, cur)
        if (!Pregen.running && Pregen.stopped == Pregen.STOP_NETWORK) s += "\n" + c.getString(R.string.pregen_wait_wifi)
        if (!Pregen.running && Pregen.stopped == Pregen.STOP_BUSY) s += "\n" + c.getString(R.string.pregen_busy)
        if (!Pregen.running && Pregen.stopped == Pregen.STOP_MORE) s += "\n" + c.getString(R.string.pregen_more)
        return s
    }
    when (Pregen.stopped) {
        Pregen.STOP_LOGIN -> return c.getString(R.string.pregen_need_login)
        Pregen.STOP_NETWORK -> return c.getString(R.string.pregen_wait_wifi)
        Pregen.STOP_LIST -> return c.getString(R.string.pregen_no_list)
        Pregen.STOP_BUSY -> return c.getString(R.string.pregen_busy)
    }
    val last = Pregen.lastRun(c)
    return if (last > 0) c.getString(R.string.pregen_last, DateUtils.getRelativeTimeSpanString(last)) else c.getString(R.string.pregen_never)
}

/**
 * The songs whose lyrics lack something (old PregenGaps): without synced lyrics (or none at all), and without a
 * translation of their own (none, or an engine's only). A song opens "가사 직접 연결" for it.
 */
@Composable
fun PregenGapsPage() {
    val ctx = LocalContext.current
    var gaps by remember { mutableStateOf<List<Pregen.Gap>?>(null) }
    LaunchedEffect(Unit) { gaps = withContext(Dispatchers.IO) { runCatching { Pregen.gaps(Pregen.dir(ctx)) }.getOrDefault(emptyList()) } }
    val all = gaps ?: return
    val app = ctx.applicationContext as? SirenApp
    fun open(g: Pregen.Gap) { runCatching { app?.linking = g.track() } }
    if (all.isEmpty()) { Caption(stringResource(R.string.pregen_gaps_none)); return }
    Caption(stringResource(R.string.pregen_gaps_hint))
    val noSync = all.filter { (it.gap and Pregen.GAP_SYNC) != 0 }
    val noTrans = all.filter { (it.gap and (Pregen.GAP_TRANS or Pregen.GAP_ENGINE)) != 0 }
    if (noSync.isNotEmpty()) Group(stringResource(R.string.pregen_gaps_sync, noSync.size)) {
        for (g in noSync) GroupRow(label(g), null,
            stringResource(if ((g.gap and Pregen.GAP_LYRICS) != 0) R.string.pregen_gap_lyrics else R.string.pregen_gap_plain), { open(g) })
    }
    if (noTrans.isNotEmpty()) Group(stringResource(R.string.pregen_gaps_trans, noTrans.size)) {
        for (g in noTrans) GroupRow(label(g), null,
            stringResource(if ((g.gap and Pregen.GAP_ENGINE) != 0) R.string.pregen_gap_engine else R.string.pregen_gap_no_trans), { open(g) })
    }
}

private fun label(g: Pregen.Gap) = g.name + if (g.artist.isEmpty()) "" else " — " + g.artist
