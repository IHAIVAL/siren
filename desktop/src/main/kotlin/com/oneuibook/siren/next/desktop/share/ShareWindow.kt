package com.oneuibook.siren.next.desktop.share

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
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
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.ffi.DesktopException
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.share.LineInk
import com.oneuibook.siren.next.share.LineRows
import com.oneuibook.siren.next.share.LinesHead
import com.oneuibook.siren.next.share.NoRoom
import com.oneuibook.siren.next.share.PREF_KIND
import com.oneuibook.siren.next.share.PREF_LOOK
import com.oneuibook.siren.next.share.PREF_SOUND
import com.oneuibook.siren.next.share.ShareCard
import com.oneuibook.siren.next.share.ShareChoice
import com.oneuibook.siren.next.share.ShareClip
import com.oneuibook.siren.next.share.ShareKind
import com.oneuibook.siren.next.share.ShareOwn
import com.oneuibook.siren.next.share.Shelf
import com.oneuibook.siren.next.share.Shots
import com.oneuibook.siren.next.share.Stretch
import com.oneuibook.siren.next.share.motions
import com.oneuibook.siren.next.share.own
import com.oneuibook.siren.next.share.rememberLines
import com.oneuibook.siren.next.share.shots
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val TAG_SHARE_WINDOW = "pc_share"
internal const val TAG_SHARE_ROW = "pc_share_line"
internal const val TAG_SHARE_SOUND = "pc_share_sound"
internal const val TAG_SHARE_FILE = "pc_share_file"

/** The window's widest and its inside's heights, dp. */
private const val WIDTH = 1060
private const val HIGH = 580
private const val LOW = 260

/** What is made of the pictures on the shelf [of], ready to be handed on: a file for each look. [heard]: the part of the song that sounds in them. */
private class Ready(val of: Shots, val files: Map<ShareCard.Look, File>, val heard: Stretch? = null)

/** The song file's copy to go along: [file] once it is whole, [percent] until then. */
private class Along(val percent: Int, val file: File? = null)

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
        val c = remember(job) { ShareChoice(job, prefs.getString(PREF_LOOK, null), prefs.getString(PREF_KIND, null).takeIf { app.films != null }, app.films != null && prefs.getBoolean(PREF_SOUND, false)) }
        // (the dialog's own head, foot and distance from the window's edges)
        Row(Modifier.fillMaxWidth().height((win.h - 96f - 92f).coerceIn(LOW.toFloat(), HIGH.toFloat()).dp).padding(horizontal = 10.dp).testTag(TAG_SHARE_WINDOW)) {
            if (sung) Lines(app, c, Modifier.width(if (win.w < 900f) 216.dp else 300.dp).fillMaxHeight().padding(end = 14.dp))
            Pictures(app, c, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** The lines' letters: the PC's own sizes. */
private val LINES = LineInk(ink(13f, Color.Unspecified, STRONG), ink(13.5f, Color.Unspecified, line = 1.35f), ink(Sizes.SMALL, Color.Unspecified, line = 1.35f))

/** The song's lines as the phone has them (docs/SHARE_POPUP_PLAN.md 8), each on the picture or not, up to [ShareJob.MOST] of them; with Shift all from the one clicked last. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Lines(app: PcApp, c: ShareChoice, modifier: Modifier) {
    val list = rememberLines(c)
    val from = remember(c) { From(c.job.at) }
    Column(modifier) {
        LinesHead(c, LINES, Modifier.padding(horizontal = 12.dp))
        // (the click itself does not say which keys are down; one from the keyboard is a click without them)
        Box(Modifier.weight(1f).fillMaxWidth().onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { from.shift = it.keyboardModifiers.isShiftPressed }) {
            LineRows(c, list, LINES, Modifier.fillMaxSize(), side = 0, end = 12) { i ->
                Modifier.testTag("$TAG_SHARE_ROW:$i").hit({
                    val all = if (from.shift && from.line >= 0) c.run(from.line, i) else c.toggle(i)
                    from.line = i; from.shift = false
                    if (!all) app.say(app.getString(R.string.share_lines_full, ShareJob.MOST))
                }, mark = Mark.TABLE)
            }
            DeskBar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** The line clicked last, where a run with Shift begins (-1: none yet), and whether Shift is down in the click that comes. */
private class From(var line: Int) { var shift = false }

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
    // (a song alone can only be a film if it has a clip; its lines are one without, and look for theirs when a film is chosen)
    val clips = song || c.kind == ShareKind.VIDEO
    LaunchedEffect(job, clips) {
        val t = job.song.takeIf { clips && c.clip == null && films != null && MediaClips.engine != null } ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { ShareClip.of(app, t) }.getOrNull() }?.let { c.found(it, seen) }
    }
    val looks = s?.plans.orEmpty().map { it.look }
    val chosen = c.look.takeIf { it in looks } ?: looks.firstOrNull()
    val fresh = s?.takeIf { it.of(c) && (song || c.lines.isNotEmpty()) }
    val video = c.kind == ShareKind.VIDEO
    // (the user's own song file: its sound in the film, the file beside it)
    val files = remember(app) { PcFiles(app) }
    val own = own(app, c, files) { app.store.value.let { st -> if (st.track?.id == job.file?.trackId) st.playback.positionAt(SystemClock.elapsedRealtime()) else -1L } }
    val heard = own?.part(c)
    val sound = own?.sound(c)
    val moving = motions(s, c.kind, heard)
    // (what makes the film of the picture chosen; one that is to be heard waits for its sound)
    val film: ((File, (Float) -> Unit) -> Unit)? = run {
        val e = MediaClips.engine
        val k = fresh?.clip
        when {
            !video || films == null || fresh == null || c.sound && sound == null -> null
            k == null -> moving[chosen]?.let { m -> { f, done -> Films.write(films, f, m, sound, done) } }
            e == null -> null
            song -> fresh.over[chosen]?.let { o -> { f, done -> Films.write(films, e, f, k, o, sound, done) } }
            else -> moving[chosen]?.let { m -> { f, done -> Films.write(films, e, f, k, m, sound, done) } }
        }
    }
    val name = remember(job) { ShareOut.name(job.title, job.artist) }
    // (the still pictures' files are there before one is dragged; a film's once it has been made)
    var stills by remember(job) { mutableStateOf<Ready?>(null) }
    var filmed by remember(job) { mutableStateOf<Ready?>(null) }
    val one = remember(job) { Mutex() }
    /** The file of [of]'s still picture [l], made now if it has not been; one at a time. */
    suspend fun still(of: Shots, l: ShareCard.Look): File? = one.withLock {
        val had = stills?.takeIf { it.of === of }?.files.orEmpty()
        had[l] ?: of.made[l]?.let { b -> withContext(Dispatchers.IO) { app.shareOut.picture(b, "$name.png") }.also { stills = Ready(of, had + (l to it)) } }
    }
    // (once nothing has been changed for a while, and the chosen one first: all three at once after every line clicked took a second of
    // the PC's processors, which the window is drawn with too)
    LaunchedEffect(fresh, video) {
        if (fresh == null || video) return@LaunchedEffect
        delay(app.shareOut.settled)
        for (l in fresh.made.keys.sortedBy { it != c.look }) try { still(fresh, l) } catch (e: CancellationException) { throw e } catch (e: Exception) { app.shareOut.says = why(e) }
    }
    val here = (if (video) filmed?.takeIf { it.heard == heard } else stills)?.takeIf { it.of === fresh }?.files.orEmpty()
    // (the song file's copy is made as soon as it is to go along: it can then be dragged out too)
    var along by remember(job) { mutableStateOf<Along?>(null) }
    val note = own?.note?.takeIf { own.sent }
    LaunchedEffect(note) {
        val n = note ?: return@LaunchedEffect
        if (along?.file != null) return@LaunchedEffect
        along = Along(0)
        val no = try {
            val f = withContext(Dispatchers.IO) { files.bytes(own.song).use { b -> app.shareOut.song(b, n.name) { ensureActive(); (it * 100).toInt().let { p -> if (p != along?.percent) along = Along(p) } } } }
            along = Along(100, f)
            return@LaunchedEffect
        } catch (e: CancellationException) { along = null; throw e } catch (e: NoRoom) { R.string.share_no_room } catch (e: Exception) { app.shareOut.says = why(e); if (own.song.server != null) R.string.net_away else R.string.share_file_none }
        along = null
        own.sent = false
        app.say(app.getString(no))
    }
    val sent = own?.sent == true
    /** What goes with the picture or the film [f]; null: not all of it is there yet. */
    fun parcel(f: File, picture: Bitmap?): ShareOut.Parcel? = if (!sent) ShareOut.Parcel(listOf(f), picture) else along?.file?.let { ShareOut.Parcel(listOf(f, it), picture) }
    var busy by remember { mutableStateOf(false) }
    var making by remember { mutableStateOf<Job?>(null) }
    var made by remember { mutableIntStateOf(0) }
    val stop = { making?.cancel(); making = null }
    LaunchedEffect(c.kind, c.size, c.trans, c.lines, chosen, heard) { stop() }
    val able = !busy && making == null && (if (video) film != null else fresh?.made?.containsKey(chosen) == true)

    /** The file of what is chosen, made now if it has not been. */
    suspend fun file(): File? {
        here[chosen]?.let { return it }
        val of = fresh ?: return null
        val l = chosen ?: return null
        if (!video) return still(of, l)
        val f = withContext(Dispatchers.Default) {
            val to = app.shareOut.place("$name.mp4")
            var whole = false
            try { film?.invoke(to) { ensureActive(); made = (it * 100).toInt() } ?: return@withContext null; whole = true; to }
            catch (e: CancellationException) { throw e } catch (e: Exception) { Films.says = why(e); null } finally { if (!whole) to.delete() }
        }
        if (f == null) app.say(app.getString(R.string.share_no_video)) else filmed = Ready(of, filmed?.takeIf { it.of === of && it.heard == heard }?.files.orEmpty() + (l to f), heard)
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
    val copy = { give { f -> parcel(f, fresh?.made?.get(chosen).takeIf { !video })?.let { p -> withContext(Dispatchers.IO) { app.shareOut.clipboard(p) }; app.shared() } } }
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
                c.pick(k); c.keep(app.browse.prefs)
            }
            Segments(listOf(ShareCard.Size.CARD to stringResource(R.string.share_card), ShareCard.Size.STORY to stringResource(R.string.share_story)), c.size, Modifier.width(150.dp)) { c.size = it }
            if (c.hasTrans) Chip((if (c.trans) "✓ " else "") + stringResource(R.string.share_trans), c.trans) { c.trans = !c.trans }
        }
        Shelf(s, moving, chosen, Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), each = { l ->
            val b = fresh?.made?.get(l)
            val p = here[l]?.let { f -> parcel(f, b.takeIf { !video }) }
            if (p == null) Modifier else Modifier.dragAndDropSource({
                (if (b != null) fresh.shown[l] else fresh?.stillShown)?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = 0.8f, filterQuality = FilterQuality.Medium) }
            }) {
                app.shareOut.dragging = true
                DragAndDropTransferData(DragAndDropTransferable(p), listOf(DragAndDropTransferAction.Copy), onTransferCompleted = { app.shareOut.dragging = false })
            }
        }) { c.look = it }
        if (own != null) Boxes(app, c, own, along)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (making != null && video) {
                Words(stringResource(R.string.share_making, made), ink(12.5f, look.text2))
                WordLink(stringResource(R.string.cancel)) { stop() }
                Box(Modifier.weight(1f))
            } else Words(stringResource(if (!video) R.string.pc_share_drag else if (chosen in here) R.string.pc_share_drag_video else R.string.pc_share_drag_later), ink(12.5f, look.text2, line = 1.35f), Modifier.weight(1f), lines = 2)
            if (job.link.isNotEmpty()) WordButton(stringResource(R.string.pc_share_link), icon = BIcon.LINK) { if (!ItemMenu.shareLink(app, job.link)) app.say(app.getString(R.string.action_failed)) }
            WordButton(stringResource(R.string.pc_share_copy), enabled = able && (!sent || along?.file != null), onClick = copy)
            WordButton(stringResource(R.string.pc_share_save), main = true, enabled = able, onClick = save)
        }
    }
}

/** What of the user's own song file goes along (user 12-26 "체크박스로 하지", docs/SHARE_SOUND_PLAN.md 3): its sound in the film and, of a song, the file itself; beside them what that is, or why it can't be. */
@Composable
private fun Boxes(app: PcApp, c: ShareChoice, o: ShareOwn, along: Along?) {
    val look = LocalLook.current
    @Composable fun One(on: Boolean, able: Boolean, text: Int, tag: String, tap: () -> Unit) {
        Row(Modifier.testTag(tag).height(30.dp).alpha(if (able) 1f else 0.4f).hit(tap, mark = Mark.TABLE, on = able).semantics { selected = on; if (!able) disabled() }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tick(on)
            Words(stringResource(text), ink(13f, look.text), Modifier.padding(start = 8.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        // (nothing is heard where Windows has no encoder)
        if (app.films != null) One(c.sound, c.why == null, R.string.share_sound, TAG_SHARE_SOUND) { c.sound(!c.sound); c.keep(app.browse.prefs) }
        if (c.job.lines.isEmpty() && !o.odd) One(o.sent, true, R.string.share_file, TAG_SHARE_FILE) { o.sent = !o.sent }
        val says = o.says(c) + listOfNotNull(along?.takeIf { o.sent && it.file == null }?.let { stringResource(R.string.share_fetching, it.percent) })
        Words(says.joinToString("\n"), ink(Sizes.SMALL, look.text2, line = 1.35f), Modifier.weight(1f).padding(start = 6.dp), lines = 3)
    }
}

/** For the report, which may be read by anyone: Windows' own words, but no file's name. */
private fun why(e: Exception): String = if (e is DesktopException) "$e" else e.javaClass.simpleName
