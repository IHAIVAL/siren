package com.oneuibook.siren.next.share

import android.content.Context
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Chip
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.PickBox
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.ui.StatusInk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal const val TAG_SHARE = "share_screen"
internal const val TAG_SHARE_LINE = "share_line"
internal const val TAG_SHARE_NEXT = "share_next"
internal const val TAG_SHARE_GO = "share_go"
internal const val TAG_SHARE_OTHER = "share_other"
internal const val TAG_SHARE_KIND = "share_kind"

private val EASE = CubicBezierEasing(0.2f, 0f, 0f, 1f)
/** The list of lines and the buttons are no wider than this. */
private const val LINES_W = 720
private const val BUTTONS_W = 520
/** From this wide the lines and the controls have room beside each other; under this tall (a phone on its side) they must. */
private const val WIDE = 600
private const val LOW = 480

/**
 * The share screen, over everything (docs/LYRICS_SHARE_PLAN.md). A song's lyrics: the lines are chosen, then the picture,
 * from the three finished ones side by side (user 12-23 "셋 넣고 마지막에 이미지 선택기처럼"). A song, an album, a playlist (user
 * 12-23 "곡 공유창도 비슷하게"): the pictures at once, and "링크만 보내기" sends the link as before.
 */
@Composable
fun ShareScreen(app: SirenApp, job: ShareJob, onClose: () -> Unit) {
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val prefs = app.browse.prefs
    val c = remember(job) { ShareChoice(job, prefs.getString(PREF_LOOK, null), prefs.getString(PREF_KIND, null)) }
    val k = remember(job) { Animatable(0f) }
    var leaving by remember(job) { mutableStateOf(false) }
    LaunchedEffect(job) { k.animateTo(1f, tween(350, easing = EASE)) }
    val leave: () -> Unit = { if (!leaving) { leaving = true; scope.launch { k.animateTo(0f, tween(200)); onClose() } } }
    val back: () -> Unit = { if (c.picking && job.lines.isNotEmpty()) c.picking = false else leave() }
    BackHandler(onBack = back)
    DisposableEffect(look.dark) { StatusInk.over = !look.dark; onDispose { StatusInk.over = null } }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.value; translationY = (1f - k.value) * 40.dp.toPx() }
        .background(look.bg).pointerInput(Unit) { detectTapGestures {} }.testTag(TAG_SHARE)) {
        AnimatedContent(c.picking, Modifier.fillMaxSize(), transitionSpec = {
            if (targetState) (slideInHorizontally(tween(350, easing = EASE)) { it / 4 } + fadeIn(tween(250))) togetherWith fadeOut(tween(200))
            else fadeIn(tween(250)) togetherWith (slideOutHorizontally(tween(300, easing = EASE)) { it / 4 } + fadeOut(tween(200)))
        }, label = "share") { picking ->
            if (picking) Pictures(app, c, back, leave) else Lines(c, back) { c.picking = true }
        }
    }
}

/** The page's head: ✕ or back, the name, a line under it, and what stands at its right end. */
@Composable
private fun Head(icon: BIcon, back: () -> Unit, title: String, sub: String?, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit = {}) {
    val look = LocalLook.current
    Row(modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(44.dp).pressable(Press.ICON, back, stringResource(if (icon == BIcon.CLOSE) R.string.close else R.string.share_lines_again))
            .background(look.chip, SquircleShape), contentAlignment = Alignment.Center) { Icon(icon, look.text, Modifier.size(22.dp), size = 16f) }
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            BasicText(title, style = Type.barTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrEmpty()) BasicText(sub, Modifier.padding(top = 1.dp), style = Type.caption.copy(color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

private fun names(job: ShareJob) = listOf(job.title, job.artist).filter { it.isNotBlank() }.joinToString(" · ")

// ---- the lines ----

/** The song's lines with a check box each, up to [ShareJob.MOST] of them, next to each other or not. */
@Composable
private fun Lines(c: ShareChoice, close: () -> Unit, next: () -> Unit) {
    val look = LocalLook.current
    val job = c.job
    // (the line it was opened with in sight, two before it)
    val list = rememberLazyListState((c.lines.minOrNull() ?: 0).minus(2).coerceAtLeast(0))
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = LINES_W.dp).fillMaxSize()) {
            Head(BIcon.CLOSE, close, stringResource(R.string.lyrics_share), names(job))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp)) {
                itemsIndexed(job.lines) { i, l ->
                    val on = i in c.lines
                    // (as many chosen as fit: the others can't be added, and go faint)
                    val k = if (on) 1f else if (c.full) 0.4f else 0.75f
                    Row(Modifier.fillMaxWidth().testTag("$TAG_SHARE_LINE:$i").pressable(Press.ROW, { c.toggle(i) }).semantics { selected = on }
                        .padding(start = 14.dp, end = 20.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        PickBox(on, false)
                        Column(Modifier.weight(1f).padding(start = 6.dp).alpha(k)) {
                            BasicText(l.text, style = TextStyle(fontSize = 17.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = look.text))
                            l.trans?.let { BasicText(it, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 13.5.sp, color = look.text2)) }
                        }
                    }
                }
            }
        }
        val n = c.lines.size
        Row(Modifier.align(Alignment.BottomCenter).widthIn(max = LINES_W.dp).fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp).height(64.dp)
            .background(look.card, SquircleShape).border(0.8.dp, look.cardRim, SquircleShape).padding(start = 20.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                BasicText(stringResource(R.string.share_lines_count, n), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1)
                BasicText(if (c.full) stringResource(R.string.share_lines_full, ShareJob.MOST) else stringResource(R.string.share_lines_hint), Modifier.padding(top = 2.dp),
                    style = TextStyle(fontSize = 12.5.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.testTag(TAG_SHARE_NEXT).height(42.dp).alpha(if (n == 0) 0.45f else 1f).pressable(Press.BUTTON, { if (c.lines.isNotEmpty()) next() })
                .semantics { if (n == 0) disabled() }
                .background(look.accent, SquircleShape).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.share_next), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
            }
        }
    }
}

// ---- the pictures ----

/** The last step: the finished pictures, large, side by side; one tap picks one, the button shares it. */
@Composable
private fun Pictures(app: SirenApp, c: ShareChoice, back: () -> Unit, leave: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val job = c.job
    val song = job.lines.isEmpty()
    val s = shots(app, c)
    val seen by rememberUpdatedState(s?.plans?.any { s.has(it.look) } == true)
    LaunchedEffect(job) {
        val t = job.song.takeIf { song } ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { ShareClip.of(app, t) }.getOrNull() }?.let { c.found(it, seen) }
    }
    val looks = s?.plans.orEmpty().map { it.look }
    val chosen = c.look.takeIf { it in looks } ?: looks.firstOrNull()
    // (what is shared is the picture shown: not while another one is being drawn in its place)
    val fresh = s?.takeIf { it.of(c) }
    val ready = fresh?.made?.get(chosen)
    val moving = motions(s, c.kind)
    // (what makes the film of the picture chosen)
    val film: ((File, (Float) -> Unit) -> Unit)? = if (song) fresh?.over?.get(chosen)?.let { o -> fresh.clip?.let { k -> { f, done -> ShareVideo.write(f, k, o, done) } } }
        else moving[chosen]?.takeIf { ready != null }?.let { m -> { f, done -> ShareVideo.write(f, m, done) } }
    var busy by remember { mutableStateOf(false) }
    // (a film being made, and how far it is, %)
    var making by remember { mutableStateOf<Job?>(null) }
    var made by remember { mutableIntStateOf(0) }
    val stop = { making?.cancel(); making = null }
    val fail = { app.browse.menu.say(R.string.action_failed) }
    val send = { f: File -> runCatching {
        ctx.startActivity(ShareCard.intent(ctx, f, job.link.ifEmpty { names(job) }, ctx.getString(if (song) R.string.share else R.string.lyrics_share)))
    }.isSuccess }
    val keep = { chosen?.let { app.browse.prefs.edit().putString(PREF_LOOK, it.name).apply() } }
    val go: () -> Unit = {
        if (c.kind == ShareKind.VIDEO) {
            if (film != null && making == null && !busy) {
                keep()
                made = 0
                making = scope.launch {
                    val f = film(ctx, if (song) "song" else "lyrics", film) { made = it }
                    making = null
                    if (f == null) app.browse.menu.say(R.string.share_no_video) else { busy = true; if (!send(f)) fail(); leave() }
                }
            }
        } else if (ready != null && !busy) {
            busy = true
            keep()
            scope.launch {
                val f = withContext(Dispatchers.IO) { ShareCard.write(ctx, ready, if (song) "song" else "lyrics") }
                if (f == null || !send(f)) fail()
                leave()
            }
        }
    }
    val other: () -> Unit = { if (song) { if (!ItemMenu.shareLink(ctx, job.link)) fail(); leave() } else { stop(); back() } }
    // (another choice: the film being made is not the one wanted any more)
    LaunchedEffect(c.kind, c.size, c.trans, chosen) { stop() }
    BackHandler(making != null) { stop() }
    val able = if (c.kind == ShareKind.VIDEO) film != null else ready != null
    val part = if (making != null) made else null
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val low = maxHeight < LOW.dp
        val head = @Composable { chips: @Composable RowScope.() -> Unit ->
            Head(if (song) BIcon.CLOSE else BIcon.BACK, { if (making != null) stop() else back() }, stringResource(R.string.share_pick), names(job), end = chips)
        }
        if (low) Row(Modifier.fillMaxSize()) {
            Shelf(s, moving, chosen, Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp)) { c.look = it }
            Column(Modifier.width(336.dp).fillMaxHeight()) {
                head {}
                Row(Modifier.padding(start = 20.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Trans(c); Sizes(c) }
                if (c.moves) Box(Modifier.padding(start = 20.dp, top = 10.dp)) { Kinds(app, c) }
                Box(Modifier.weight(1f))
                Buttons(song, able, part, other, go)
            }
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val wide = this@BoxWithConstraints.maxWidth >= WIDE.dp
            head { if (wide) Trans(c); Sizes(c) }
            Shelf(s, moving, chosen, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) { c.look = it }
            if (c.moves) FlowRow(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
                Kinds(app, c)
                if (!wide) Trans(c)
            }
            Buttons(song, able, part, other, go)
        }
    }
}

@Composable
private fun Sizes(c: ShareChoice) {
    for (z in ShareCard.Size.entries) Chip(stringResource(if (z == ShareCard.Size.CARD) R.string.share_card else R.string.share_story), c.size == z) { c.size = z }
}

/** 그림 or 동영상, in one pill; the last one chosen is remembered. */
@Composable
private fun Kinds(app: SirenApp, c: ShareChoice) {
    val look = LocalLook.current
    Row(Modifier.background(look.chip, SquircleShape).border(0.8.dp, if (look.dark) Color(0x29FFFFFF) else Color(0x1A000000), SquircleShape)) {
        for (k in ShareKind.entries) {
            val on = c.kind == k
            Box(Modifier.testTag("$TAG_SHARE_KIND:${k.name.lowercase()}").pressable(Press.BUTTON, { c.kind = k; app.browse.prefs.edit().putString(PREF_KIND, k.name).apply() })
                .semantics { selected = on }.background(if (on) look.accent else Color.Transparent, SquircleShape).height(33.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                BasicText(stringResource(if (k == ShareKind.PICTURE) R.string.share_kind_picture else R.string.share_kind_video),
                    style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = if (on) Color.White else look.text), maxLines = 1)
            }
        }
    }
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

/** The two wide buttons: the lines again or the link alone, and the picture ([part]: how much of its film is made, %). */
@Composable
private fun Buttons(song: Boolean, ready: Boolean, part: Int?, other: () -> Unit, go: () -> Unit) {
    val look = LocalLook.current
    @Composable fun RowScope.Wide(text: String, ground: Color, ink: Color, tag: String, on: Boolean, tap: () -> Unit) {
        Box(Modifier.weight(1f).height(52.dp).testTag(tag).alpha(if (on) 1f else 0.45f).pressable(Press.BUTTON, tap)
            .semantics { if (!on) disabled() }.background(ground, SquircleShape).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            BasicText(text, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Row(Modifier.widthIn(max = BUTTONS_W.dp).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Wide(stringResource(if (song) R.string.share_link else R.string.share_lines_again), look.chip, look.text, TAG_SHARE_OTHER, true, other)
        Wide(if (part != null) stringResource(R.string.share_making, part) else stringResource(R.string.share), look.accent, Color.White, TAG_SHARE_GO, ready, go)
    }
}
