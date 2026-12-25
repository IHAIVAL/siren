package com.oneuibook.siren.next.desktop.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropTransferable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalWin
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Chip
import com.oneuibook.siren.next.desktop.design.Dialog
import com.oneuibook.siren.next.desktop.design.Segments
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.ffi.DesktopException
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.share.PREF_KIND
import com.oneuibook.siren.next.share.PREF_LOOK
import com.oneuibook.siren.next.share.ShareCard
import com.oneuibook.siren.next.share.ShareChoice
import com.oneuibook.siren.next.share.ShareClip
import com.oneuibook.siren.next.share.ShareKind
import com.oneuibook.siren.next.share.Shelf
import com.oneuibook.siren.next.share.Shots
import com.oneuibook.siren.next.share.motions
import com.oneuibook.siren.next.share.shots
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val TAG_SHARE_WINDOW = "pc_share"
internal const val TAG_SHARE_ROW = "pc_share_line"

/** The window's widest and its inside's heights, dp. */
private const val WIDTH = 1060
private const val HIGH = 580
private const val LOW = 260

/** What is made of the pictures on the shelf [of], ready to be handed on: a file for each look. */
private class Ready(val of: Shots, val files: Map<ShareCard.Look, File>)

/**
 * Sharing on the PC (docs/PC_FEATURES_PLAN.md 5.7): the phone's three finished pictures (user 12-23) with everything there is to
 * choose beside them, as there is room and a mouse: a song's lines at the left, the pictures at the right, and under them where
 * to: a file, the clipboard, or dragged into another window. It stays until it is shut.
 */
@Composable
internal fun ShareWindow(app: PcApp, job: ShareJob, onClose: () -> Unit) {
    val sung = job.lines.isNotEmpty()
    Dialog("share", stringResource(if (sung) R.string.lyrics_share else R.string.share), listOf(job.title, job.artist).filter { it.isNotBlank() }.joinToString(" · "), job.artUrl, onClose, WIDTH) {
        val win = LocalWin.current!!
        val prefs = app.browse.prefs
        val c = remember(job) { ShareChoice(job, prefs.getString(PREF_LOOK, null), prefs.getString(PREF_KIND, null).takeIf { app.films != null }) }
        // (the dialog's own head, foot and distance from the window's edges)
        Row(Modifier.fillMaxWidth().height((win.h - 96f - 92f).coerceIn(LOW.toFloat(), HIGH.toFloat()).dp).padding(horizontal = 10.dp).testTag(TAG_SHARE_WINDOW)) {
            if (sung) Lines(c, Modifier.width(if (win.w < 900f) 216.dp else 300.dp).fillMaxHeight().padding(end = 14.dp))
            Pictures(app, c, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** The song's lines, each on the picture or not, up to [ShareJob.MOST] of them. */
@Composable
private fun Lines(c: ShareChoice, modifier: Modifier) {
    val look = LocalLook.current
    // (the line it was opened with in sight, two before it)
    val list = rememberLazyListState((c.lines.minOrNull() ?: 0).minus(2).coerceAtLeast(0))
    Column(modifier) {
        Words(stringResource(R.string.share_lines_count, c.lines.size), ink(13f, look.text, com.oneuibook.siren.next.desktop.design.STRONG))
        Words(if (c.full) stringResource(R.string.share_lines_full, ShareJob.MOST) else stringResource(R.string.share_lines_hint), ink(Sizes.SMALL, look.text2), Modifier.padding(top = 2.dp, bottom = 8.dp), lines = 2)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(end = 12.dp, bottom = 8.dp)) {
                itemsIndexed(c.job.lines) { i, l ->
                    val on = i in c.lines
                    Row(Modifier.fillMaxWidth().testTag("$TAG_SHARE_ROW:$i").hit({ c.toggle(i) }, mark = Mark.TABLE).semantics { selected = on }.alpha(if (on || !c.full) 1f else 0.4f).padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Tick(on)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Words(l.text, ink(13.5f, look.text, line = 1.35f), lines = 4)
                            l.trans?.let { Words(it, ink(Sizes.SMALL, look.text2, line = 1.35f), Modifier.padding(top = 1.dp), lines = 3) }
                        }
                    }
                }
            }
            DeskBar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

@Composable
private fun Tick(on: Boolean) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(5.dp)
    Box(Modifier.padding(top = 1.dp).size(17.dp).then(if (on) Modifier.background(look.accent, shape) else Modifier.border(1.5.dp, look.text3, shape)), contentAlignment = Alignment.Center) {
        if (on) Icon(BIcon.CHECK, Color.White, Modifier.size(11.dp))
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Pictures(app: PcApp, c: ShareChoice, modifier: Modifier) {
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val job = c.job
    val song = job.lines.isEmpty()
    val films = app.films
    val s = shots(app, c)
    val seen by rememberUpdatedState(s?.plans?.any { s.has(it.look) } == true)
    LaunchedEffect(job) {
        val t = job.song.takeIf { song && films != null && MediaClips.engine != null } ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { ShareClip.of(app, t) }.getOrNull() }?.let { c.found(it, seen) }
    }
    val looks = s?.plans.orEmpty().map { it.look }
    val chosen = c.look.takeIf { it in looks } ?: looks.firstOrNull()
    val fresh = s?.takeIf { it.of(c) && (song || c.lines.isNotEmpty()) }
    val moving = motions(s, c.kind)
    val video = c.kind == ShareKind.VIDEO
    // (what makes the film of the picture chosen)
    val film: ((File, (Float) -> Unit) -> Unit)? = if (!video || films == null || fresh == null) null
        else if (song) fresh.over[chosen]?.let { o -> fresh.clip?.let { k -> MediaClips.engine?.let { e -> { f, done -> Films.write(films, e, f, k, o, done) } } } }
        else moving[chosen]?.let { m -> { f, done -> Films.write(films, f, m, done) } }
    val name = remember(job) { ShareOut.name(job.title, job.artist) }
    // (the still pictures' files are there before one is dragged; a film's once it has been made)
    var stills by remember(job) { mutableStateOf<Ready?>(null) }
    var filmed by remember(job) { mutableStateOf<Ready?>(null) }
    LaunchedEffect(fresh, video) {
        if (fresh == null || video || stills?.of === fresh) return@LaunchedEffect
        stills = Ready(fresh, withContext(Dispatchers.IO) { fresh.made.map { (l, b) -> async { runCatching { l to app.shareOut.picture(b, "$name.png") }.getOrNull() } }.awaitAll().filterNotNull().toMap() })
    }
    val here = (if (video) filmed else stills)?.takeIf { it.of === fresh }?.files.orEmpty()
    var busy by remember { mutableStateOf(false) }
    var making by remember { mutableStateOf<Job?>(null) }
    var made by remember { mutableIntStateOf(0) }
    val stop = { making?.cancel(); making = null }
    LaunchedEffect(c.kind, c.size, c.trans, c.lines, chosen) { stop() }
    val able = !busy && making == null && (if (video) film != null else chosen in here)

    /** The file of what is chosen, made now if it is a film that has not been. */
    suspend fun file(): File? {
        here[chosen]?.let { return it }
        val of = fresh ?: return null
        val l = chosen ?: return null
        val f = withContext(Dispatchers.Default) {
            val to = app.shareOut.place("$name.mp4")
            var whole = false
            try { film?.invoke(to) { ensureActive(); made = (it * 100).toInt() } ?: return@withContext null; whole = true; to }
            catch (e: CancellationException) { throw e } catch (e: Exception) { Films.says = why(e); null } finally { if (!whole) to.delete() }
        }
        if (f == null) app.say(app.getString(R.string.share_no_video)) else filmed = Ready(of, filmed?.takeIf { it.of === of }?.files.orEmpty() + (l to f))
        return f
    }
    fun give(then: suspend (File) -> Unit) {
        chosen?.let { app.browse.prefs.edit().putString(PREF_LOOK, it.name).apply() }
        made = 0
        making = scope.launch {
            try { file()?.let { then(it) } }
            catch (e: CancellationException) { throw e } catch (e: Exception) { app.shareOut.says = why(e); app.say(app.getString(R.string.action_failed)) }
            making = null
        }
    }
    val copy = { give { f -> withContext(Dispatchers.IO) { app.shareOut.clipboard(ShareOut.Parcel(f, fresh?.made?.get(chosen).takeIf { !video })) }; app.shared() } }
    val save = {
        busy = true
        scope.launch {
            val end = if (video) "mp4" else "png"
            val to = try { withContext(Dispatchers.IO) { app.windows.save(app.getString(R.string.pc_share_save), "$name.$end", app.getString(if (video) R.string.share_kind_video else R.string.share_kind_picture), end) } }
                catch (e: CancellationException) { throw e } catch (e: Exception) { app.shareOut.says = why(e); app.say(app.getString(R.string.action_failed)); null }
            busy = false
            if (to != null) give { f -> withContext(Dispatchers.IO) { app.shareOut.save(f, to) }; app.say(app.getString(R.string.pc_share_saved, to.name)) }
        }
        Unit
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(Sizes.CONTROL.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (films != null && c.moves) Segments(listOf(ShareKind.PICTURE to stringResource(R.string.share_kind_picture), ShareKind.VIDEO to stringResource(R.string.share_kind_video)), c.kind, Modifier.width(168.dp)) { k ->
                c.kind = k; app.browse.prefs.edit().putString(PREF_KIND, k.name).apply()
            }
            Segments(listOf(ShareCard.Size.CARD to stringResource(R.string.share_card), ShareCard.Size.STORY to stringResource(R.string.share_story)), c.size, Modifier.width(150.dp)) { c.size = it }
            if (c.hasTrans) Chip((if (c.trans) "✓ " else "") + stringResource(R.string.share_trans), c.trans) { c.trans = !c.trans }
        }
        Shelf(s, moving, chosen, Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), each = { l ->
            val f = here[l]
            val b = fresh?.made?.get(l)
            if (f == null) Modifier else Modifier.dragAndDropSource({
                (b ?: fresh?.still)?.let { drawImage(it.asImageBitmap(), dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = 0.8f, filterQuality = FilterQuality.Medium) }
            }) {
                app.shareOut.dragging = true
                DragAndDropTransferData(DragAndDropTransferable(ShareOut.Parcel(f, b.takeIf { !video })), listOf(DragAndDropTransferAction.Copy), onTransferCompleted = { app.shareOut.dragging = false })
            }
        }) { c.look = it }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (making != null && video) {
                Words(stringResource(R.string.share_making, made), ink(12.5f, look.text2))
                WordLink(stringResource(R.string.cancel)) { stop() }
                Box(Modifier.weight(1f))
            } else Words(stringResource(if (!video) R.string.pc_share_drag else if (chosen in here) R.string.pc_share_drag_video else R.string.pc_share_drag_later), ink(12.5f, look.text2, line = 1.35f), Modifier.weight(1f), lines = 2)
            if (job.link.isNotEmpty()) WordButton(stringResource(R.string.pc_share_link), icon = BIcon.LINK) { if (!ItemMenu.shareLink(app, job.link)) app.say(app.getString(R.string.action_failed)) }
            WordButton(stringResource(R.string.pc_share_copy), enabled = able, onClick = copy)
            WordButton(stringResource(R.string.pc_share_save), main = true, enabled = able, onClick = save)
        }
    }
}

/** For the report, which may be read by anyone: Windows' own words, but no file's name. */
private fun why(e: Exception): String = if (e is DesktopException) "$e" else e.javaClass.simpleName
