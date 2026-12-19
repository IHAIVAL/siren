package com.oneuibook.siren.next.settings

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import kotlin.math.roundToInt

/** A provider's name in the lists (old LyricsProviders names; the Korean ones from the strings). */
@Composable
fun providerName(id: String): String = when (id) {
    "apple_ttml" -> com.oneuibook.siren.next.lyrics.AppleTtml.NAME; "netease" -> "NetEase Cloud Music"; "lrclib" -> "LRCLIB"; "qq" -> "QQ Music"; "kugou" -> "Kugou Lyrics"
    com.oneuibook.siren.next.lyrics.MoreSync.LYRICSPLUS -> "LyricsPlus"; com.oneuibook.siren.next.lyrics.MoreSync.BETTER -> "BetterLyrics"
    com.oneuibook.siren.next.lyrics.MoreSync.PORTATO -> "BetterLyrics Portato"; com.oneuibook.siren.next.lyrics.MoreSync.UNISON -> "Unison"
    com.oneuibook.siren.next.lyrics.MoreSync.YTM -> stringResource(R.string.lyr_src_ytm)
    "tistory" -> stringResource(R.string.lyr_src_tistory); "web" -> stringResource(R.string.lyr_src_web); "namu" -> stringResource(R.string.lyr_src_namu); "bugs" -> stringResource(R.string.lyr_src_bugs)
    "youtube" -> "YouTube"; "genius" -> "Genius"; "yure" -> "yure.me"; LyricsPrefs.WEB_ROW -> stringResource(R.string.lyr_src_web_pages); com.oneuibook.siren.next.lyrics.Fill.LOOSE -> stringResource(R.string.lyr_src_loose); else -> id
}

/**
 * Settings > Lyrics (old LyricsPage): online lyrics, translations, the lines' size; the synced-lyrics sources and the
 * sources that fill in, each group in the order it is asked, dragged by the handle, each with its switch; clear the kept
 * lyrics. The player is told of every change ([BrowseActions.lyricsChanged]).
 */
@Composable
internal fun LyricsSettings(m: BrowseModel, a: BrowseActions) {
    val ctx = LocalContext.current
    val lp = m.lyrics
    var online by remember { mutableStateOf(lp.online()) }
    var ko by remember { mutableStateOf(lp.koTrans()) }
    Group(null) {
        Toggle(BIcon.LYRICS, stringResource(R.string.lyrics_online), online) { online = it; lp.setOnline(it); a.lyricsChanged(false) }
        Toggle(BIcon.GLOBE, stringResource(R.string.lyrics_ko_trans), ko) { ko = it; lp.setKoTrans(it); a.lyricsChanged(true) }
    }
    // (F1, user 12-01: the lyric lines' size (in sp since 0.0.10); 0.0.7 feedback 13: the preview and the page each on
    // the cover and the main screen. A phone or tablet that does not fold has one kind of screen: its two only)
    val fold = remember { ctx.packageManager.hasSystemFeature("android.hardware.sensor.hinge_angle") }
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val main = LyricsPrefs.mainScreen(conf.screenWidthDp.toFloat(), conf.screenHeightDp.toFloat())
    val sizes = if (fold) LyricsPrefs.Size.entries.toList() else LyricsPrefs.Size.entries.filter { it.main == main }
    Group(stringResource(R.string.lyrics_size)) {
        for (sz in sizes) {
            var sp by remember { mutableFloatStateOf(lp.sp(sz)) }
            val label = stringResource(if (sz == LyricsPrefs.Size.SIDE_PREVIEW) R.string.lyrics_size_side_preview
                else if (!fold) (if (sz.page) R.string.lyrics_size_page else R.string.lyrics_size_preview) else when (sz) {
                LyricsPrefs.Size.COVER_PREVIEW -> R.string.lyrics_size_cover_preview
                LyricsPrefs.Size.COVER_PAGE -> R.string.lyrics_size_cover_page
                LyricsPrefs.Size.MAIN_PREVIEW -> R.string.lyrics_size_main_preview
                LyricsPrefs.Size.MAIN_PAGE -> R.string.lyrics_size_main_page
                LyricsPrefs.Size.SIDE_PREVIEW -> R.string.lyrics_size_side_preview
            })
            // (0.0.8 b49 feedback 3: the size itself, in sp, 1sp a step; the same number is the same size on every screen)
            GroupRow(label, BIcon.LYRICS, "${sp.roundToInt()}sp")
            val span = LyricsPrefs.SP_MAX - LyricsPrefs.SP_MIN
            OneUiSlider((sp - LyricsPrefs.SP_MIN) / span, span.roundToInt(), Modifier.padding(horizontal = 4.dp)) { t ->
                sp = Math.round(LyricsPrefs.SP_MIN + t * span).toFloat()
                lp.setSp(sz, sp); a.lyricsChanged(false)
            }
        }
        // (user 12-13 "가사크기 조절좀", the card widget's lyrics face: its line sung now, the same kind of row)
        var card by remember { mutableIntStateOf(com.oneuibook.siren.next.widget.CardLyricSize.read(com.oneuibook.siren.next.widget.NowPlayingWidget.prefs(ctx))) }
        GroupRow(stringResource(R.string.lyrics_size_widget), BIcon.LYRICS, "${card}sp")
        val cardSpan = com.oneuibook.siren.next.widget.CardLyricSize.MAX - com.oneuibook.siren.next.widget.CardLyricSize.MIN
        OneUiSlider((card - com.oneuibook.siren.next.widget.CardLyricSize.MIN) / cardSpan.toFloat(), cardSpan, Modifier.padding(horizontal = 4.dp).testTag("lyrics_size_widget")) { t ->
            val to = Math.round(com.oneuibook.siren.next.widget.CardLyricSize.MIN + t * cardSpan)
            if (to != card) { card = to; com.oneuibook.siren.next.widget.CardLyricSize.write(ctx, to) }
        }
    }
    Caption(stringResource(R.string.lyrics_ko_trans_note))
    // (2.5.2 B-3) the line being sung on the lock screen, through the standard media session (off by default)
    Group(null) {
        val pref = com.oneuibook.siren.next.playback.LockLyrics.PREF
        var lock by remember { mutableStateOf(m.prefs.getBoolean(pref, false)) }
        Toggle(BIcon.LYRICS, stringResource(R.string.lyrics_lock_screen), lock) {
            lock = it
            m.prefs.edit().putBoolean(pref, it).apply()
            (ctx.applicationContext as? com.oneuibook.siren.next.SirenApp)?.lockLyrics?.follow()
        }
    }
    Caption(stringResource(R.string.lyrics_lock_screen_note))
    // (user 12-01 "끌어서 재배치", 12-02 "두 묶음으로": two groups, synced lyrics first, then the sources that fill in)
    Group(stringResource(R.string.lyrics_group_sync)) { ProviderOrder(lp, true) { a.lyricsChanged(true) } }
    Group(stringResource(R.string.lyrics_group_fill)) { ProviderOrder(lp, false) { a.lyricsChanged(true) } }
    Caption(stringResource(R.string.lyrics_priority_note))
    // (old Settings > Lyrics "가사 번역", 9.5.31: off by default; the engine fills only the lines without a translation)
    MachineTranslateSettings(m, a)
    // (old Settings > Lyrics, user 12-02 "유튜브 가사 직접 읽기는 설정 접근법이 없나?", "배터리"): lyric videos' burned-in
    // Korean lines read by themselves (Wi-Fi only), and only while the phone charges
    Group(null) {
        var video by remember { mutableStateOf(m.prefs.getBoolean(com.oneuibook.siren.next.lyrics.VideoOcr.PREF_ENABLED, true)) }
        var charging by remember { mutableStateOf(m.prefs.getBoolean(com.oneuibook.siren.next.lyrics.VideoOcr.PREF_CHARGING, true)) }
        Toggle(BIcon.PLAY, stringResource(R.string.lyrics_video_ocr), video) { video = it; m.prefs.edit().putBoolean(com.oneuibook.siren.next.lyrics.VideoOcr.PREF_ENABLED, it).apply() }
        Toggle(BIcon.CLOCK, stringResource(R.string.lyrics_video_ocr_charging), charging) { charging = it; m.prefs.edit().putBoolean(com.oneuibook.siren.next.lyrics.VideoOcr.PREF_CHARGING, it).apply() }
    }
    val cleared = stringResource(R.string.cleared)
    Group(null) {
        GroupRow(stringResource(R.string.lyrics_clear_cache), BIcon.CLOSE, onClick = {
            // (old: only this button empties the songs' own-script titles found for Namuwiki)
            com.oneuibook.siren.next.lyrics.LyricsTitle.clear()
            // (old: and the machine translations kept)
            com.oneuibook.siren.next.lyrics.TransMemory.clear()
            a.lyricsChanged(true)
            Toast.makeText(ctx, cleared, Toast.LENGTH_SHORT).show()
        })
    }
    Caption(stringResource(R.string.lyrics_note))
}

/**
 * One group of providers (old ProviderOrder): rows 58dp high; a row is dragged by its handle (it lifts, 1.02×), the rows
 * it passes slide out of the way in 160ms, and the order is kept when it is let go.
 */
@Composable
private fun ProviderOrder(lp: LyricsPrefs, sync: Boolean, changed: () -> Unit) {
    val look = LocalLook.current
    val rowH = 58.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    val ids = remember { mutableStateListOf<String>().apply { addAll(lp.rows(sync)) } }
    var dragging by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableIntStateOf(0) }
    var dy by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxWidth().height(rowH * ids.size)) {
        ids.forEachIndexed { i, id ->
            key(id) {
                val held = dragging == id
                // (held: under the finger; let go or passed: slides to its place)
                val target = if (held) (from * rowPx + dy).coerceIn(0f, (ids.size - 1) * rowPx) else i * rowPx
                val top by animateFloatAsState(target, tween(if (held) 0 else 160), label = "row")
                val lift by animateFloatAsState(if (held) 1f else 0f, tween(180), label = "lift")
                var on by remember { mutableStateOf(lp.rowOn(id)) }
                val name = providerName(id)
                val drag = stringResource(R.string.lyrics_order_drag, name)
                Box(Modifier.fillMaxWidth().height(rowH).offset { IntOffset(0, top.roundToInt()) }
                    .graphicsLayer { scaleX = 1f + .02f * lift; scaleY = scaleX; shadowElevation = 6.dp.toPx() * lift }
                    .then(if (lift > 0f) Modifier.background(look.card) else Modifier)) {
                    if (i > 0 && !held) Box(Modifier.padding(start = 56.dp, end = 22.dp).fillMaxWidth().height(0.5.dp).background(look.separator))
                    Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp, rowH).semantics { contentDescription = drag }.pointerInput(id) {
                            detectDragGestures(
                                onDragStart = { from = ids.indexOf(id); dy = 0f; dragging = id },
                                onDrag = { c, d ->
                                    c.consume()
                                    dy += d.y
                                    val to = ((from * rowPx + dy) / rowPx).roundToInt().coerceIn(0, ids.size - 1)
                                    val at = ids.indexOf(id)
                                    if (to != at) { ids.removeAt(at); ids.add(to, id) }
                                },
                                onDragEnd = {
                                    val moved = ids.indexOf(id) != from
                                    dragging = null
                                    if (moved) { lp.setRowOrder(sync, ids.toList()); changed() }
                                },
                                onDragCancel = { dragging = null },
                            )
                        }, contentAlignment = Alignment.Center) { Icon(BIcon.DRAG, look.text3, Modifier.size(22.dp), size = 20f) }
                        BasicText(name, Modifier.weight(1f), style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        OneUiSwitch(on) { on = it; lp.setRow(id, it); changed() }
                    }
                }
            }
        }
    }
}
