package com.oneuibook.siren.next.browse

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.lyrics.LyricsCand
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsLink
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.lyrics.VideoOcr
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.SirenField
import com.oneuibook.siren.next.ui.put
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val TAG_LINK_QUERY = "lyrics_link_query"
internal const val TAG_LINK_CAND = "lyrics_link_cand"

/** What is being typed in below the rows: a copied link, a Namuwiki article name, or the lyrics themselves. */
private enum class Ask { LINK, ADDRESS, PASTE }

/**
 * "가사 직접 연결" (old LyricsPick.show, as a sheet): two parts, the synced lyrics (the providers' candidates for the
 * search words) and the lines filled in on them (a page's address, a Namuwiki article, pasted text); picking one keeps
 * the other. Then both back to automatic, and "no lyrics for this song".
 */
@Composable
fun LyricsLinkSheet(app: SirenApp, t: Track) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val link = app.lyricsLink
    val all by app.lyrics.lyrics.collectAsState()
    val shown = (all[t.id] as? LyricsFor.Found)?.lyrics
    val words = remember(t.id) { TextFieldState(link.defaultQuery(t)) }
    var status by remember(t.id) { mutableStateOf<Int?>(null) }
    var results by remember(t.id) { mutableStateOf<List<LyricsCand>>(emptyList()) }
    var picked by remember(t.id) { mutableStateOf<Pair<String?, String?>>(null to null) }
    var pinned by remember(t.id) { mutableStateOf(false) }
    var ask by remember(t.id) { mutableStateOf<Ask?>(null) }
    val typed = remember(t.id) { TextFieldState() }
    val scope = rememberCoroutineScope()
    val keys = LocalSoftwareKeyboardController.current
    // (old "영상읽기 진도 정도는 알려줬으면": a lyric video being read for this song, its percentage while the sheet is open)
    var reading by remember(t.id) { mutableStateOf(false) }
    var percent by remember(t.id) { mutableStateOf(-1) }
    LaunchedEffect(t.id, reading) {
        while (reading) {
            percent = VideoOcr.progress(t.id.value)
            if (percent < 0 && !VideoOcr.busy(t.id.value)) { reading = false; break }
            kotlinx.coroutines.delay(1000)
        }
    }
    LaunchedEffect(t.id) { withContext(Dispatchers.IO) { val p = link.picked(t); val has = link.pinned(t); picked = p; pinned = has } }
    // (0.0.15 OCR O3: the song's last lyric video reading, by itself or by hand, in one line under the reading row)
    var lastRead by remember(t.id) { mutableStateOf<com.oneuibook.siren.next.lyrics.VideoRecord?>(null) }
    LaunchedEffect(t.id, reading) { if (!reading) lastRead = withContext(Dispatchers.IO) { VideoOcr.lastRecord(ctx, t.id.value) } }
    Sheet(key = "lyrics:" + t.id.value, title = stringResource(R.string.lyrics_hook), subtitle = listOf(t.title, t.artist).filter { it.isNotEmpty() }.joinToString(" · "),
        art = t.artUrl, onClose = { app.linking = null }, wide = true) { dismiss ->
        fun done() { app.browse.menu.say(R.string.lyrics_hook_done); dismiss() }
        fun run(job: () -> LyricsLink.Outcome) {
            status = R.string.lyrics_hook_loading
            scope.launch {
                when (withContext(Dispatchers.IO) { runCatching(job).getOrDefault(LyricsLink.Outcome.NOTHING) }) {
                    LyricsLink.Outcome.OK -> done()
                    LyricsLink.Outcome.UNSUPPORTED -> status = R.string.lyrics_hook_unsupported
                    LyricsLink.Outcome.NOTHING -> status = R.string.lyrics_hook_failed
                    LyricsLink.Outcome.HAS_TRANS -> status = R.string.lyrics_video_has_trans
                    LyricsLink.Outcome.NO_FIT -> status = R.string.lyrics_hook_no_fit
                    LyricsLink.Outcome.READING -> { status = R.string.lyrics_video_reading; reading = true }
                }
            }
        }
        fun search() {
            // (what is found comes under the field, where the keyboard stands; as the pages' own search does)
            keys?.hide()
            results = emptyList()
            status = R.string.lyrics_hook_searching
            val q = words.text.toString()
            scope.launch {
                val out = withContext(Dispatchers.IO) { runCatching { link.search(t, q) }.getOrDefault(emptyList()) }
                results = out
                status = if (out.isEmpty()) R.string.lyrics_hook_not_found else null
            }
        }
        val auto = stringResource(R.string.lyrics_pick_auto)
        Head(stringResource(R.string.lyrics_pick_sync_now, picked.first ?: auto))
        Field(words, stringResource(R.string.lyrics_hook_hint), stringResource(R.string.lyrics_hook_search), Modifier.testTag(TAG_LINK_QUERY), BIcon.SEARCH) { search() }
        (if (reading && percent >= 0) stringResource(R.string.lyrics_video_progress, percent) else status?.let { stringResource(it) })?.let { Said(it) }
        val synced = stringResource(R.string.lyrics_hook_synced); val plain = stringResource(R.string.lyrics_hook_plain)
        results.forEach { c ->
            Cand(c.title + " — " + c.artist, candLine(link.providerName(c.provider), c, t.durationMs, synced, plain)) { run { link.linkCandidate(t, c, shown) } }
        }
        if (picked.first != null) SheetRow(stringResource(R.string.lyrics_pick_sync_auto), BIcon.CLOCK) { run { link.syncToAutomatic(t) } }

        Head(stringResource(R.string.lyrics_pick_fill_now, picked.second ?: auto))
        // (old openBrowser; b42 feedback "가사 직접연결할때 내장브라우저로 찾는거"): the search in Siren's own browser, whose
        // button links the page on screen
        val accent = look.accent.toArgb()
        SheetRow(stringResource(R.string.lyrics_hook_browser), BIcon.GLOBE) {
            val a = LyricsBrowser.activity(ctx)
            val ok = a != null && LyricsBrowser.open(a, words.text.trim().toString().ifEmpty { link.defaultQuery(t) }, accent,
                link = { url, html -> link.linkUrl(t, url, shown, html) },
                done = { app.browse.menu.say(R.string.lyrics_hook_done); if (app.linking?.id == t.id) app.linking = null },
                reading = { app.browse.menu.say(R.string.lyrics_video_reading) })
            if (!ok) status = R.string.lyrics_hook_failed
        }
        // (user 12-02, "링크 붙여넣기를 넣어줘"): a link copied anywhere, filled in from the clipboard
        if (ask == Ask.LINK) Field(typed, stringResource(R.string.lyrics_hook_link_paste), stringResource(R.string.lyrics_hook_link), hint = "https://") { val s = typed.text.toString(); run { link.linkAddress(t, s, shown) } }
        else SheetRow(stringResource(R.string.lyrics_hook_link_paste), BIcon.LINK) { typed.put(clipLink(ctx).orEmpty()); ask = Ask.LINK }
        // (old, user 12-02 "유튜브 영상으로 된 가사들 직접 읽는 기능을 호출할 스위치"): a lyric video's burned-in Korean
        // lines read now, from a YouTube link on the clipboard or from the same search the background reading does
        // (0.0.15 OCR O1/O2: what the lines would go on is asked first, the synced lyrics picked by hand when there are,
        // and said before reading; a translation there is no refusal: the video's lines take its place when they line up)
        if (VideoOcr.HERE) Cand(stringResource(R.string.lyrics_hook_video), stringResource(R.string.lyrics_hook_video_sub)) {
            val video = clipLink(ctx)?.let { com.oneuibook.siren.next.lyrics.YouTube.videoIdOf(it) }
            scope.launch {
                when (withContext(Dispatchers.IO) { runCatching { link.videoOn(t, shown) }.getOrDefault(LyricsLink.VideoOn.NO_SYNC) }) {
                    LyricsLink.VideoOn.NO_SYNC -> status = R.string.lyrics_video_no_sync
                    LyricsLink.VideoOn.WRITTEN -> status = R.string.lyrics_video_own
                    LyricsLink.VideoOn.OK -> {
                        status = R.string.lyrics_video_reading
                        reading = true
                        VideoOcr.readNow(ctx, t, video) { code ->
                            reading = false
                            val msg = VideoOcr.outcomeText(code)
                            status = msg
                            app.browse.menu.say(msg)
                        }
                    }
                }
            }
        }
        lastRead?.let { r ->
            val how = stringResource(if (r.byHand) R.string.lyrics_video_by_hand else R.string.lyrics_video_auto)
            BasicText(stringResource(R.string.lyrics_video_last, com.oneuibook.siren.next.lyrics.VideoRecord.stamp(r.at), how, stringResource(VideoOcr.outcomeText(r.code))),
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp), style = TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (ask == Ask.ADDRESS) Field(typed, stringResource(R.string.lyrics_hook_address), stringResource(R.string.lyrics_hook_link)) { val s = typed.text.toString(); run { link.linkAddress(t, s, shown) } }
        else SheetRow(stringResource(R.string.lyrics_hook_address), BIcon.INFO) { typed.put(guessDoc(t)); ask = Ask.ADDRESS }
        if (ask == Ask.PASTE) Field(typed, stringResource(R.string.lyrics_hook_paste), stringResource(R.string.lyrics_hook_link), hint = stringResource(R.string.lyrics_hook_paste_hint), multi = true) { val s = typed.text.toString(); run { link.linkText(t, s, shown) } }
        else SheetRow(stringResource(R.string.lyrics_hook_paste), BIcon.LYRICS) { typed.put(""); ask = Ask.PASTE }
        if (picked.second != null) SheetRow(stringResource(R.string.lyrics_pick_fill_auto), BIcon.CLOCK) { run { link.fillToAutomatic(t); LyricsLink.Outcome.OK } }

        Head(stringResource(R.string.lyrics_pick_both))
        if (pinned) SheetRow(stringResource(R.string.lyrics_hook_auto), BIcon.CLOCK) { run { link.backToAutomatic(t); LyricsLink.Outcome.OK } }
        SheetRow(stringResource(R.string.lyrics_hook_none), BIcon.CLOSE) { run { link.noLyrics(t); LyricsLink.Outcome.OK } }
    }
}

/** "NetEase · 3:41 (+0:02) · synced" (old dialog's second line). */
internal fun candLine(provider: String, c: LyricsCand, trackMs: Long, synced: String, plain: String): String {
    val sb = StringBuilder(provider)
    if (c.durationMs > 0) {
        sb.append(" · ").append(clock(c.durationMs))
        if (trackMs > 0) {
            val d = c.durationMs - trackMs
            if (kotlin.math.abs(d) >= 1000) sb.append(" (").append(if (d > 0) "+" else "−").append(clock(d)).append(')')
        }
    }
    when (c.synced) { true -> sb.append(" · ").append(synced); false -> sb.append(" · ").append(plain); null -> {} }
    return sb.toString()
}

private fun clock(ms: Long): String {
    val s = kotlin.math.abs(ms) / 1000
    return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
}

/** The first web address on the clipboard, or null. */
private fun clipLink(c: Context): String? {
    val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return null
    val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
    for (i in 0 until clip.itemCount) {
        val text = clip.getItemAt(i)?.coerceToText(c)?.toString() ?: continue
        Regex("https?://\\S+").find(text)?.let { return it.value }
    }
    return null
}

/** "いばら(Ado)": the remembered own-script title, else the title, with the artist in brackets as Namuwiki names songs. */
private fun guessDoc(t: Track): String {
    val title = com.oneuibook.siren.next.lyrics.LyricsTitle.known(t.id.value) ?: LyricsText.cleanTitle(t.title)
    val a = LyricsText.primaryArtist(t.artist)
    return if (a.isEmpty()) title else "$title($a)"
}

@Composable
private fun Head(text: String) {
    LocalDesk.current?.let { it.AskHead(text); return }
    val look = LocalLook.current
    BasicText(text, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = look.text2), maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** How it goes, under the search. */
@Composable
private fun Said(text: String) {
    LocalDesk.current?.let { it.AskLine(text, Modifier, true); return }
    BasicText(text, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = TextStyle(fontSize = 14.sp, color = LocalLook.current.text2))
}

@Composable
private fun Cand(title: String, sub: String, onClick: () -> Unit) {
    LocalDesk.current?.let { it.AskFound(title, sub, Modifier.testTag(TAG_LINK_CAND), onClick); return }
    val look = LocalLook.current
    Column(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(TAG_LINK_CAND).pressable(Press.ROW, onClick).padding(horizontal = 20.dp, vertical = 8.dp)) {
        BasicText(title, style = TextStyle(fontSize = 15.sp, color = look.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
        BasicText(sub, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One of the sheet's fields, and at its side the [FieldButton] that does with its text what the keyboard's key does. */
@Composable
private fun Field(state: TextFieldState, label: String, action: String, modifier: Modifier = Modifier, icon: BIcon? = null, hint: String = "", multi: Boolean = false, done: () -> Unit) {
    LocalDesk.current?.let { it.AskField(state, label, action, modifier, icon, hint, multi, done); return }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (multi) SirenField(state, label, modifier.weight(1f), hint, lines = TextFieldLineLimits.MultiLine(), least = 96.dp, most = 220.dp)
        else SirenField(state, label, modifier.weight(1f), hint, keyboard = KeyboardOptions(imeAction = ImeAction.Search), onEnter = done)
        FieldButton(state, action, icon, done)
    }
}

/**
 * The button at a field's side, on the field's own ground and as tall as it (user 12-24 "검색창을 최대로 하고 버튼으로"): the
 * field has all the width but this. [icon] stands for an [action] of many words, which the screen reader still says; a
 * short one is written.
 */
@Composable
private fun FieldButton(state: TextFieldState, action: String, icon: BIcon?, onClick: () -> Unit) {
    val look = LocalLook.current
    val blank by remember(state) { computedStateOf { state.text.isBlank() } }
    val ink = if (blank) look.text3 else look.accent
    Box((if (icon != null) Modifier.semantics { contentDescription = action } else Modifier).pressable(Press.BUTTON, onClick)
        .background(look.chip, RoundedCornerShape(14.dp)).defaultMinSize(56.dp, 56.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        if (icon != null) Icon(icon, ink, Modifier.size(22.dp))
        else BasicText(action, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink), maxLines = 1)
    }
}
