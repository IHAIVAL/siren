package com.oneuibook.siren.next.share

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Chip
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalWin
import com.oneuibook.siren.next.browse.PickBox
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.Sheet
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.local.LocalSong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal const val TAG_SHARE = "share_screen"
internal const val TAG_SHARE_LINE = "share_line"
internal const val TAG_SHARE_GO = "share_go"
internal const val TAG_SHARE_OTHER = "share_other"
internal const val TAG_SHARE_KIND = "share_kind"
internal const val TAG_SHARE_SIZE = "share_size"
internal const val TAG_SHARE_SOUND = "share_sound"
internal const val TAG_SHARE_FILE = "share_file"

private val EASE = CubicBezierEasing(0.2f, 0f, 0f, 1f)
/** The buttons are no wider than this, dp. */
private const val BUTTONS_W = 520
/** Two of them need this much to stand beside each other, dp. */
private const val NARROW = 270
/** A window under this tall (a phone on its side) has no title on the sheet; under these heights of the sheet's own room the pictures and the rest stand beside each other. */
private const val LOW = 480
private const val TWO_SONG = 430f
private const val TWO_LYRICS = 560f
/** The pictures' share of the width then. */
private const val LEFT = 0.44f
/** The lines' most height under the picture, their head with them. */
private const val LINES_H = 296
/** What appears under the boxes pushes the sheet up, ms. */
private const val GROW = 250

/**
 * The share sheet, over the page or the player it came from (user 12-26 "전체화면 말고 팝업식, 가로 슬라이드로 선택 그리고 가사
 * 선택 Ui도 일신", docs/SHARE_POPUP_PLAN.md): the finished pictures in a row to slide sideways, the one in the middle being what
 * is shared, and under them a song's lines to put on them. A song, an album, a playlist has no lines, and "링크만 보내기"
 * sends its link as before.
 */
@Composable
fun ShareScreen(app: SirenApp, job: ShareJob, onClose: () -> Unit) {
    val prefs = app.browse.prefs
    val c = remember(job) { ShareChoice(job, prefs.getString(PREF_LOOK, null), prefs.getString(PREF_KIND, null), prefs.getBoolean(PREF_SOUND, false)) }
    // (on its way out: nothing more is made or sent)
    var gone by remember(job) { mutableStateOf(false) }
    val low = (LocalWin.current?.h ?: Float.MAX_VALUE) < LOW
    Sheet("share:" + System.identityHashCode(job), stringResource(if (job.lines.isEmpty()) R.string.share else R.string.lyrics_share), "", null, onClose, rolls = false, titled = !low, onLeave = { gone = true }) { leave ->
        BoxWithConstraints(Modifier.fillMaxWidth().testTag(TAG_SHARE)) { Body(app, c, maxWidth.value, maxHeight.value, { gone }, leave) }
    }
}

private fun names(job: ShareJob) = listOf(job.title, job.artist).filter { it.isNotBlank() }.joinToString(" · ")

/** The sheet's own room is [wide] and [room] high, dp. */
@Composable
private fun Body(app: SirenApp, c: ShareChoice, wide: Float, room: Float, gone: () -> Boolean, leave: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val job = c.job
    val song = job.lines.isEmpty()
    val beside = room < if (song) TWO_SONG else TWO_LYRICS
    // (beside the rest they have the row's height less what is under them)
    val tall = when {
        beside -> room.coerceAtMost(if (song) 380f else 500f)
        song -> (room - 210f).coerceIn(220f, 340f)
        else -> (room * 0.32f).coerceIn(180f, 250f)
    }
    val most = with(LocalDensity.current) { Seen(((if (beside) wide * LEFT else wide) - 2 * StripRow.PEEK).dp.roundToPx(), tall.dp.roundToPx()) }
    // (a song's lyrics without a line are no picture)
    val s = shots(app, c, most)?.takeIf { song || it.words.lines.isNotEmpty() && c.lines.isNotEmpty() }
    val seen by rememberUpdatedState(s?.plans?.any { s.has(it.look) } == true)
    // (a song alone can only be a film if it has a clip; its lines are one without, and look for theirs when a film is chosen)
    val clips = song || c.kind == ShareKind.VIDEO
    LaunchedEffect(job, clips) {
        val t = job.song.takeIf { clips && c.clip == null } ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { ShareClip.of(app, t) }.getOrNull() }?.let { c.found(it, seen) }
    }
    val looks = s?.plans.orEmpty().map { it.look }
    val chosen = c.look.takeIf { it in looks } ?: looks.firstOrNull()
    val slide = remember(looks) { StripSlide(looks.indexOf(chosen).coerceAtLeast(0)) }
    // (what is shared is the picture shown: not while another one is being drawn in its place)
    val fresh = s?.takeIf { it.of(c) }
    val ready = fresh?.made?.get(chosen)
    // (the user's own song file: its sound in the film, the file beside it)
    val files = remember(app) { PhoneFiles(app) }
    val own = own(app, c, files) { app.store.value.let { st -> if (st.track?.id == job.file?.trackId) st.playback.positionAt(SystemClock.elapsedRealtime()) else -1L } }
    val sound = own?.sound(c)
    val moving = motions(s, c.kind, own?.part(c))
    // (what makes the film of the picture chosen; one that is to be heard waits for its sound)
    val film: ((File, (Float) -> Unit) -> Unit)? = when {
        c.sound && sound == null -> null
        fresh?.clip != null && song -> fresh.over[chosen]?.let { o -> { f, done -> ShareVideo.write(f, fresh.clip, o, sound, done) } }
        fresh?.clip != null -> moving[chosen]?.let { m -> { f, done -> ShareVideo.write(f, fresh.clip, m, sound, done) } }
        else -> moving[chosen]?.takeIf { ready != null }?.let { m -> { f, done -> ShareVideo.write(f, m, sound, done) } }
    }
    var busy by remember { mutableStateOf(false) }
    // (what is shared being made: the song file's copy, then the film, and how far that is, %)
    var making by remember { mutableStateOf<Job?>(null) }
    var fetching by remember { mutableStateOf(false) }
    var made by remember { mutableIntStateOf(0) }
    // (no app here takes both at once: the picture has gone, this file is next)
    var second by remember(job) { mutableStateOf<File?>(null) }
    val stop = { making?.cancel(); making = null }
    val say = { id: Int -> app.browse.menu.say(id) }
    val start = { i: Intent -> runCatching { ctx.startActivity(Intent.createChooser(i, ctx.getString(if (song) R.string.share else R.string.lyrics_share))) }.isSuccess.also { if (!it) say(R.string.action_failed) } }
    val send = { f: File, copy: File? ->
        val text = job.link.ifEmpty { names(job) }
        val both = copy?.let { ShareCard.sending(ctx, listOf(f, it), text) }
        if (both == null || ShareCard.taken(ctx, both)) { busy = true; start(both ?: ShareCard.sending(ctx, listOf(f), text)); leave() }
        else if (start(ShareCard.sending(ctx, listOf(f), text))) second = copy
    }
    val able = (if (c.kind == ShareKind.VIDEO) film != null else ready != null) && (own?.sent != true || own.note != null)
    val go: () -> Unit = {
        val next = second
        if (next != null) { busy = true; start(ShareCard.sending(ctx, listOf(next), "")); leave() }
        else if (able && making == null && !busy && !gone()) {
            chosen?.let { app.browse.prefs.edit().putString(PREF_LOOK, it.name).apply() }
            made = 0
            making = scope.launch {
                try {
                    val note = own?.note?.takeIf { own.sent }
                    fetching = note != null
                    val copy = note?.let { n -> songCopy(ctx, files, own.song, n) { made = it } }
                    fetching = false
                    made = 0
                    val f = if (c.kind == ShareKind.VIDEO) film?.let { film(ctx, if (song) "song" else "lyrics", it) { p -> made = p } }
                        else ready?.let { withContext(Dispatchers.IO) { ShareCard.write(ctx, it, if (song) "song" else "lyrics") } }
                    if (gone()) return@launch
                    if (f != null) send(f, copy) else say(if (c.kind == ShareKind.VIDEO) R.string.share_no_video else R.string.action_failed)
                } catch (e: NoRoom) { say(R.string.share_no_room) } catch (e: IOException) {
                    Log.w("Siren", "share song", e); say(if (own?.song?.server != null) R.string.net_away else R.string.share_file_none)
                } finally { fetching = false }
                making = null
            }
        }
    }
    val other: () -> Unit = { if (!gone()) { if (!ItemMenu.shareLink(ctx, job.link)) say(R.string.action_failed); leave() } }
    // (another choice: what is being made is not what is wanted any more)
    LaunchedEffect(c.lines, c.kind, c.size, c.trans, chosen, c.sound, own?.sent) { stop(); second = null }
    BackHandler(making != null && !gone()) { stop() }
    LaunchedEffect(gone()) { if (gone()) stop() }
    val part = if (making != null) made else null
    val doing = when {
        second != null -> stringResource(R.string.share_file_send)
        part == null -> null
        fetching -> stringResource(R.string.share_fetching, part)
        c.kind == ShareKind.VIDEO -> stringResource(R.string.share_making, part)
        else -> null
    }
    // (lyrics have none, nor a file whose song nobody knows elsewhere)
    val link = song && job.link.isNotEmpty() && second == null
    val pictures = @Composable { tall: Float, m: Modifier ->
        if (s == null) StripEmpty(tall, if (song || c.lines.isNotEmpty()) null else stringResource(R.string.share_lines_none), m) else Strip(s, moving, chosen, slide, tall, m) { c.look = it }
    }
    val under = @Composable { m: Modifier ->
        Dots(looks.size, slide, m.height(22.dp))
        FlowRow(Modifier.animateContentSize(tween(GROW, easing = EASE)).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
            if (c.moves) Pill(ShareKind.entries, c.kind, TAG_SHARE_KIND, { stringResource(if (it == ShareKind.PICTURE) R.string.share_kind_picture else R.string.share_kind_video) }) { c.pick(it); c.keep(app.browse.prefs) }
            Pill(ShareCard.Size.entries, c.size, TAG_SHARE_SIZE, { stringResource(if (it == ShareCard.Size.CARD) R.string.share_card else R.string.share_story) }) { c.size = it }
        }
    }
    val lines = @Composable { m: Modifier -> Lines(c, m) { app.browse.menu.say(ctx.getString(R.string.share_lines_full, ShareJob.MOST)) } }
    val foot = @Composable {
        if (own != null) Boxes(app, c, own)
        Buttons(able || second != null, doing, link, other, go)
    }
    if (beside) Row(Modifier.fillMaxWidth().height(tall.dp)) {
        Column(Modifier.weight(LEFT).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp)) { pictures(maxHeight.value, Modifier.fillMaxSize()) }
            under(Modifier.padding(top = 4.dp))
            Box(Modifier.height(12.dp))
        }
        Column(Modifier.weight(1f - LEFT).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (song) Box(Modifier.weight(1f)) else lines(Modifier.weight(1f))
            foot()
        }
    } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        pictures(tall, Modifier.padding(top = 14.dp).fillMaxWidth().height(tall.dp))
        under(Modifier.padding(top = 6.dp))
        if (!song) lines(Modifier.weight(1f, fill = false).heightIn(max = LINES_H.dp))
        foot()
    }
}

/** The song's lines under the pictures they go on; [full]: one more was tapped than fits. */
@Composable
private fun Lines(c: ShareChoice, modifier: Modifier, full: () -> Unit) {
    val list = rememberLines(c)
    Column(modifier.fillMaxWidth()) {
        LinesHead(c, LineInk.PHONE, Modifier.padding(start = 24.dp, end = 16.dp)) { Trans(c) }
        LineRows(c, list, LineInk.PHONE, Modifier.weight(1f, fill = false)) { i -> Modifier.testTag("$TAG_SHARE_LINE:$i").pressable(Press.ROW, { if (!c.toggle(i)) full() }) }
    }
}

/** One of a few, in one pill. */
@Composable
private fun <T : Enum<T>> Pill(all: List<T>, now: T, tag: String, name: @Composable (T) -> String, pick: (T) -> Unit) {
    val look = LocalLook.current
    Row(Modifier.background(look.chip, SquircleShape).border(0.8.dp, if (look.dark) Color(0x29FFFFFF) else Color(0x1A000000), SquircleShape)) {
        for (k in all) {
            val on = now == k
            Box(Modifier.testTag("$tag:${k.name.lowercase()}").pressable(Press.BUTTON, { pick(k) })
                .semantics { selected = on }.background(if (on) look.accent else Color.Transparent, SquircleShape).height(33.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                BasicText(name(k), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = if (on) Color.White else look.text), maxLines = 1)
            }
        }
    }
}

/** What of the user's own song file goes along (user 12-26 "체크박스로 하지", docs/SHARE_SOUND_PLAN.md 3): its sound in the film and, of a song, the file itself; under them what that is, or why it can't be. */
@Composable
private fun Boxes(app: SirenApp, c: ShareChoice, o: ShareOwn) {
    val look = LocalLook.current
    @Composable fun One(on: Boolean, able: Boolean, text: Int, tag: String, tap: () -> Unit) {
        Row(Modifier.testTag(tag).height(40.dp).alpha(if (able) 1f else 0.45f).pressable(Press.ROW, { if (able) tap() }).semantics { selected = on; if (!able) disabled() }.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            PickBox(on, false)
            BasicText(stringResource(text), style = TextStyle(fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = look.text), maxLines = 1)
        }
    }
    Column(Modifier.widthIn(max = BUTTONS_W.dp).fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = 6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            One(c.sound, c.why == null, R.string.share_sound, TAG_SHARE_SOUND) { c.sound(!c.sound); c.keep(app.browse.prefs) }
            if (c.job.lines.isEmpty() && !o.odd) One(o.sent, true, R.string.share_file, TAG_SHARE_FILE) { o.sent = !o.sent }
        }
        Column(Modifier.animateContentSize(tween(GROW, easing = EASE))) { for (n in o.says(c)) BasicText(n, Modifier.padding(start = 6.dp, top = 1.dp, bottom = 2.dp), style = TextStyle(fontSize = 12.5.sp, color = look.text2), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

/** A copy of the user's own [song] in the share folder. [done]: %. */
private suspend fun songCopy(ctx: Context, files: ShareFiles, song: LocalSong, n: ShareOwn.Note, done: (Int) -> Unit): File = withContext(Dispatchers.IO) {
    files.bytes(song).use { b -> ShareCard.song(ctx, b, n.kind, n.name) { ensureActive(); done((it * 100).toInt()) } }
}

/** The film [make] writes, in the share folder as [name].mp4; null when the phone can't make it. [done]: %. Stopped, it leaves nothing behind. */
private suspend fun film(ctx: Context, name: String, make: (File, (Float) -> Unit) -> Unit, done: (Int) -> Unit): File? = withContext(Dispatchers.Default) {
    // (under another name until it is whole: the app shared with before may still be reading the last one)
    val part = File(ShareProvider.dir(ctx), "$name.part")
    try {
        make(part) { ensureActive(); done((it * 100).toInt()) }
        File(ShareProvider.dir(ctx), "$name.mp4").takeIf { part.renameTo(it) }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("Siren", "share film", e); null } finally { part.delete() }
}

/** "번역 포함", where a chosen line has a translation. */
@Composable
private fun Trans(c: ShareChoice) {
    if (c.hasTrans) Chip((if (c.trans) "✓ " else "") + stringResource(R.string.share_trans), c.trans) { c.trans = !c.trans }
}

/** The wide buttons: the [link] alone where there is one, and what is in the middle ([doing]: what it says instead). */
@Composable
private fun Buttons(ready: Boolean, doing: String?, link: Boolean, other: () -> Unit, go: () -> Unit) {
    val look = LocalLook.current
    @Composable fun Wide(text: String, ground: Color, ink: Color, tag: String, on: Boolean, m: Modifier, tap: () -> Unit) {
        Box(m.height(52.dp).testTag(tag).alpha(if (on) 1f else 0.45f).pressable(Press.BUTTON, tap)
            .semantics { if (!on) disabled() }.background(ground, SquircleShape).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            BasicText(text, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    val one = @Composable { m: Modifier -> Wide(stringResource(R.string.share_link), look.chip, look.text, TAG_SHARE_OTHER, true, m, other) }
    val two = @Composable { m: Modifier -> Wide(doing ?: stringResource(R.string.share), look.accent, Color.White, TAG_SHARE_GO, ready, m, go) }
    BoxWithConstraints(Modifier.widthIn(max = BUTTONS_W.dp).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp)) {
        // (a split screen's half of a phone: under each other, or the first is cut)
        if (link && maxWidth < NARROW.dp) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { two(Modifier.fillMaxWidth()); one(Modifier.fillMaxWidth()) }
        else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { if (link) one(Modifier.weight(1f)); two(Modifier.weight(1f)) }
    }
}
