package com.oneuibook.siren.next.preview

import android.graphics.RectF
import android.os.PowerManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.browse.AlbumHead
import com.oneuibook.siren.next.browse.AlbumMotion
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.KeptImage
import com.oneuibook.siren.next.browse.LocalDesk
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPageHead
import com.oneuibook.siren.next.browse.LocalPageLife
import com.oneuibook.siren.next.browse.LocalPagesCovered
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.MessageCard
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.RowArt
import com.oneuibook.siren.next.browse.SharePick
import com.oneuibook.siren.next.browse.Shown
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.browse.Spinner
import com.oneuibook.siren.next.browse.StatusIcons
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.browse.UnifiedHome
import com.oneuibook.siren.next.browse.rememberWin
import com.oneuibook.siren.next.layout.PreviewPlaces
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.tap
import kotlinx.coroutines.flow.filterNotNull
import com.oneuibook.siren.next.layout.Box as Spot

private val INK = Color(0xFFFCFCFF)
private val SOFT = INK.copy(alpha = 0.66f)
private val ROUND = INK.copy(alpha = 0.14f)
private const val CARD_ROUND = 18f

internal const val TAG_PREVIEW = "preview_feed"
internal const val TAG_PREVIEW_PICTURE = "preview_picture"
internal const val TAG_PREVIEW_COVER = "preview_cover"
internal const val TAG_PREVIEW_CLIP = "preview_clip"
internal const val TAG_PREVIEW_LIKE = "preview_like"
internal const val TAG_PREVIEW_MORE = "preview_more"
internal const val TAG_PREVIEW_NEXT = "preview_next"
internal const val TAG_PREVIEW_HELD = "preview_held"

/**
 * 미리듣기 (docs/PREVIEW_FEED_PLAN.md 2.2): one song a page, swiped up for the next. The cover with its mirror is the player's
 * own stage, a clip the player's own; the buttons are the album page's, with ♡ where shuffle is. [root]: a place of the
 * bottom bar, with nothing to go back to. [moving] draws a clip; the PC has its own way.
 */
@Composable
internal fun PreviewPage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, root: Boolean = false,
                         moving: @Composable (Clip, Modifier, Boolean) -> Unit = { c, mod, plays -> AlbumMotion.Layer(c, mod, plays) }) {
    val feed = m.preview
    val there = rememberThere(m)
    val desk = LocalDesk.current != null
    val head = LocalPageHead.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + head.room
    // (on its way out it stays as it stood: the bar unfolds for the page after it)
    val foot = padding.calculateBottomPadding().value
    val keptFoot = remember { floatArrayOf(foot) }
    if (there()) keptFoot[0] = foot
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clipToBounds().testTag(TAG_PREVIEW)) {
        val win = rememberWin()
        StatusIcons(if (there()) false else null, maxWidth.value >= win.w * 0.9f)
        val type = LocalDensity.current.fontScale
        val p = remember(maxWidth, maxHeight, top, keptFoot[0], head.start, head.end, desk, type) {
            PreviewPlaces(maxWidth.value, maxHeight.value, top.value, keptFoot[0], head.start.value, head.end.value, desk, type)
        }
        // (dark in either theme: a picture and its mirror fill it, as they do the player)
        CompositionLocalProvider(LocalLook provides Look(dark = true, accent = LocalLook.current.accent)) {
            // (it is laid out for where it comes to rest beside the tablet's column, and goes there with it)
            val aside = head.startNow?.let { now -> Modifier.offset { IntOffset((now() - head.start).roundToPx(), 0) } } ?: Modifier
            Box(Modifier.fillMaxSize().then(aside)) { when (feed?.load) {
                null, PreviewFeed.Load.EMPTY -> Middle(p) { MessageCard(BIcon.WAVE, stringResource(R.string.preview_empty), stringResource(R.string.retry), feed?.let { { it.again() } }) }
                PreviewFeed.Load.SILENT -> Middle(p) { MessageCard(BIcon.WAVE, stringResource(R.string.preview_silent), stringResource(R.string.retry)) { feed.again() } }
                PreviewFeed.Load.NONE, PreviewFeed.Load.READING -> Middle(p) { Spinner() }
                PreviewFeed.Load.READY -> Songs(m, a, feed, p, moving)
            }
            Top(m, feed, p, head.lead, back = if (root) null else ({ m.back(); Unit })) }
        }
    }
    if (feed != null) Hears(feed, there)
}

/** Whether this page is the one that is wanted: no more from the moment the user leaves it, though it is still on its way out. */
@Composable
private fun rememberThere(m: BrowseModel): () -> Boolean {
    val me = LocalPageLife.current?.me
    return remember(m, me) { { me == null || m.stack().let { me == Shown(m.tab, it.size, it.lastOrNull()) } } }
}

/** Tells [feed] of its page: on top, under the player, or left. */
@Composable
private fun Hears(feed: PreviewFeed, there: () -> Boolean) {
    val life = LocalPageLife.current
    val under by rememberUpdatedState(LocalPagesCovered.current)
    LaunchedEffect(feed, there, life) {
        snapshotFlow { if (!there()) null else life?.moves != true && life?.covered != true && under?.invoke() != true }.collect { on ->
            when (on) {
                null -> feed.leave()
                // (on its way in it waits; a page that was there and moves is being left)
                true -> feed.shows(true)
                false -> feed.shows(false)
            }
        }
    }
    DisposableEffect(feed) { onDispose { feed.leave() } }
}

@Composable
private fun Middle(p: PreviewPlaces, content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().padding(top = p.top.dp, bottom = p.foot.dp), contentAlignment = Alignment.Center) { content() }

/** The songs as pages; which of them is on the screen is [feed]'s, whoever changes it. */
@Composable
private fun Songs(m: BrowseModel, a: BrowseActions, feed: PreviewFeed, p: PreviewPlaces, moving: @Composable (Clip, Modifier, Boolean) -> Unit) {
    val app = LocalContext.current.applicationContext as? SirenApp ?: return
    val scope = rememberCoroutineScope()
    val faces = remember(feed) { PreviewFaces.of(app, feed, scope) }
    var tick by remember { mutableIntStateOf(0) }
    val stage = remember { Stage { tick++ } }
    val pager = remember(feed) { PagerState(feed.at) { feed.songs.size } }
    Follow(feed, pager)
    // (what the song on the screen shows, then the next one's; no further ahead)
    LaunchedEffect(feed.current?.key, feed.songs.getOrNull(feed.at + 1)?.key) {
        val now = feed.current ?: return@LaunchedEffect
        faces.ready(now).join()
        feed.songs.getOrNull(feed.at + 1)?.let(faces::ready)
    }
    VerticalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { feed.songs.getOrNull(it)?.key ?: it }) { i ->
        val s = feed.songs.getOrNull(i) ?: return@VerticalPager
        // (a layer of its own: a swipe moves the pictures and draws none again)
        Box(Modifier.fillMaxSize().graphicsLayer { clip = true }) {
            Card(m, a, feed, s, i, faces.of(s), p, stage, { tick }, moving)
        }
    }
}

/** The page on the screen and the feed's song are one: a swipe tells the feed, and a song that comes by itself is swiped to. */
@Composable
private fun Follow(feed: PreviewFeed, pager: PagerState) {
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    // (on its way to a song further on the pager goes by those between, which are not meant)
    var led by remember(pager) { mutableStateOf(false) }
    LaunchedEffect(feed, pager) {
        // (past its middle and let go of: the page it goes to)
        snapshotFlow { if (dragged || led) null else pager.currentPage }.filterNotNull().collect { feed.show(it) }
    }
    LaunchedEffect(feed.at) {
        // (songs may have gone from the list before it: the pager finds its page again as it is laid out)
        withFrameNanos { }
        if (feed.at == pager.currentPage || dragged) return@LaunchedEffect
        led = true
        try { pager.animateScrollToPage(feed.at, animationSpec = tween(SWIPE_MS)) } finally { led = false }
    }
}

private const val SWIPE_MS = 420

@Composable
private fun Card(m: BrowseModel, a: BrowseActions, feed: PreviewFeed, s: PreviewSong, i: Int, face: PreviewFace, p: PreviewPlaces,
                 stage: Stage, tick: () -> Int, moving: @Composable (Clip, Modifier, Boolean) -> Unit) {
    val mine = i == feed.at
    val video = face.video
    val clip = face.clip
    // (a Canvas has the picture's whole place; a moving cover and the song's own video stand where the cover does)
    val tall = clip?.takeIf { !it.onCover }
    val on = animateFloatAsState(if (tall != null) 1f else 0f, tween(260), label = "preview_clip")
    val square = p.cover(under = tall != null)
    val shape = video?.let { VideoPlace.At(1f, aspect = it.shape) }
    val placed = VideoPlace.place(square, p.column, shape)
    val pic = VideoPlace.picture(placed.cover, placed.shape)
    val art = face.art
    val shown = animateFloatAsState(if (art != null) 1f else 0f, tween(220), label = "preview_cover")
    val plays = mine && feed.playing && !rememberSaving()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (art != null) Canvas(Modifier.fillMaxSize().testTag(TAG_PREVIEW_COVER)) {
            tick()
            val d = density
            drawIntoCanvas { c ->
                stage.draw(c.androidCanvas, art.cover, art.sheet, RectF(0f, 0f, size.width, size.height), placed.cover.px(d), d, p.top * d, phone = !p.wide,
                    k = shown.value, coverK = if (tall?.still != null) 1f - on.value else 1f, edges = if (video != null) pic.px(d) else null)
            }
        } else if (face.whole) Box(Modifier.spot(square).background(ROUND, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(BIcon.NOTE, SOFT, Modifier.fillMaxSize(0.3f)) }
        if (tall != null) TallClip(tall, p, { on.value }, mine, plays, moving)
        else if (clip != null) Box(Modifier.spot(square).clipToBounds()) { Moving(clip, square.w, square.h, mine, plays, moving) }
        else if (video != null) Box(Modifier.spot(pic).clipToBounds()) {
            face.still?.let { b -> Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            val file = VideoPlace.file(Spot(0f, 0f, pic.w, pic.h), video.shape)
            if (mine) moving(video, Modifier.spot(file).testTag(TAG_PREVIEW_CLIP), plays)
        }
        val stop = stringResource(if (mine && feed.held) R.string.a11y_play else R.string.a11y_pause)
        Box(Modifier.spot(p.tap).testTag(TAG_PREVIEW_PICTURE).semantics { contentDescription = stop }.tap(Mark.NONE) { if (mine) feed.toggle() }, contentAlignment = Alignment.Center) {
            Held(mine && feed.held)
        }
        if (video != null) BasicText(stringResource(R.string.video_chip), Modifier.offset(p.badgeX.dp, p.badgeY.dp).background(Color(0x66000000), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = INK))
        Words(m, a, feed, s, mine, Modifier.words(p), p)
        if (p.wide) Next(feed, i, p)
    }
}

/** The phone saves power: what moves stands still, as on the player. */
@Composable
private fun rememberSaving(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) { ctx.getSystemService(PowerManager::class.java) }?.isPowerSaveMode == true
}

/**
 * A Canvas from the page's top down to its line, the sides cut for what it grows wider than its place. On a phone its foot
 * and, beside the words, its right side melt into the cover's mirror; on a PC it is a card with round corners.
 */
@Composable
private fun TallClip(clip: Clip, p: PreviewPlaces, on: () -> Float, mine: Boolean, plays: Boolean, moving: @Composable (Clip, Modifier, Boolean) -> Unit) {
    val at = p.picture
    val edge = if (p.desk) Modifier.graphicsLayer { alpha = on() }.clip(RoundedCornerShape(CARD_ROUND.dp))
        else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = on() }.drawWithContent {
            drawContent()
            val band = p.melt * density
            drawRect(Brush.verticalGradient(0f to Color.Black, 1f - band / size.height to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            if (p.wide) drawRect(Brush.horizontalGradient(0f to Color.Black, 1f - band / size.width to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }
    Box(Modifier.spot(at).then(edge).clipToBounds()) { Moving(clip, at.w, at.h, mine, plays, moving) }
    p.shade?.let {
        Box(Modifier.spot(it).graphicsLayer { alpha = on() }
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0x66000000), 0.9f to Color(0x55000000), 1f to Color.Transparent)))
    }
}

/** [clip] filling a place of [w] × [h] dp, its middle in the middle: its first picture, and for the song on the screen what plays it. */
@Composable
private fun Moving(clip: Clip, w: Float, h: Float, mine: Boolean, plays: Boolean, moving: @Composable (Clip, Modifier, Boolean) -> Unit) {
    val k = maxOf(w / clip.w, h / clip.picH)
    val file = Spot.ltwh((w - clip.w * k) / 2f, (h - clip.picH * k) / 2f - (clip.cut?.top ?: 0) * k, clip.w * k, clip.h * k)
    val at = Modifier.spot(file)
    clip.still?.let { KeptImage(it, at, ContentScale.FillBounds, Alignment.Center, STILL_SIDE, fast = true) }
    if (mine && !clip.stillOnly) moving(clip, at.testTag(TAG_PREVIEW_CLIP), plays)
}

private const val STILL_SIDE = 1280

/** ▶ on the picture while the song stands still. */
@Composable
private fun Held(held: Boolean) {
    val k by animateFloatAsState(if (held) 1f else 0f, tween(if (held) 160 else 120), label = "preview_held")
    if (k > 0f) Box(Modifier.size(68.dp).testTag(TAG_PREVIEW_HELD).graphicsLayer { alpha = k; scaleX = 0.9f + 0.1f * k; scaleY = scaleX }.background(Color(0x73000000), CircleShape), contentAlignment = Alignment.Center) {
        Icon(BIcon.PLAY_SMALL, INK, Modifier.size(34.dp))
    }
}

/** Back, the page's name and the shown song's ⋮. */
@Composable
private fun Top(m: BrowseModel, feed: PreviewFeed?, p: PreviewPlaces, lead: (() -> Dp)?, back: (() -> Unit)?) {
    // (beside the window's own button, where there is one: PageHead.lead)
    val by = if (lead == null) Modifier else Modifier.offset { IntOffset(lead().roundToPx(), 0) }
    if (back != null && !p.desk) Round(BIcon.BACK, by.offset(p.backX.dp, p.headY.dp), PreviewPlaces.ROUND, 20f, stringResource(R.string.a11y_back), onClick = back)
    val size = if (p.desk) 27f else if (p.wide) 26f else 19f
    BasicText(stringResource(R.string.preview_title), by.offset(p.titleX(back != null).dp, (p.headY + (if (p.desk) 2f else if (p.wide) 4f else 8f)).dp),
        style = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold, color = INK, letterSpacing = (-0.02).em), maxLines = 1)
    if (feed == null || feed.load != PreviewFeed.Load.READY) return
    val hide = stringResource(R.string.preview_hide)
    val goes = stringResource(R.string.preview_goes_on); val stays = stringResource(R.string.preview_stays)
    Round(BIcon.MORE_V, Modifier.offset(p.moreX.dp, p.headY.dp).testTag(TAG_PREVIEW_MORE), if (p.desk) 40f else PreviewPlaces.ROUND, if (p.desk) 19f else 20f, stringResource(R.string.a11y_more)) {
        val s = feed.current ?: return@Round
        m.menu.open(s.item, listOf(
            MenuEntry(hide, BIcon.EYE_OFF) { feed.hide(s) },
            // (it says what a tap makes of it)
            MenuEntry(if (feed.goesOn) stays else goes, if (feed.goesOn) BIcon.PAUSE else BIcon.INFINITY) { feed.goesOn(!feed.goesOn) }))
    }
}

@Composable
private fun Round(icon: BIcon, mod: Modifier, size: Float, glyph: Float, words: String, ground: Color = Color(0x52000000), turn: Float = 0f, onClick: () -> Unit) {
    Box(mod.size(size.dp).pressable(Press.ICON, onClick, words).semantics { contentDescription = words }.background(ground, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, INK, Modifier.size(size.dp).graphicsLayer { rotationZ = turn }, size = glyph)
    }
}

/** What brought a song here. */
@Composable
internal fun previewWhy(s: PreviewSong): String = when (s.why) {
    PreviewSong.Why.LIST -> s.name
    PreviewSong.Why.RADIO -> stringResource(R.string.ytm_radio_name, s.name)
    PreviewSong.Why.MINE -> stringResource(R.string.preview_mine)
}

/** Why it is here, its name, the thirty seconds, and the album page's three buttons with ♡ where shuffle is. */
@Composable
private fun Words(m: BrowseModel, a: BrowseActions, feed: PreviewFeed, s: PreviewSong, mine: Boolean, mod: Modifier, p: PreviewPlaces) {
    val w = p.words.w
    val title = if (p.wide) 27f else 25f
    Column(mod) {
        Row(Modifier.heightIn(min = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            SourceMarks(listOf(s.source), 15.dp)
            BasicText(previewWhy(s), Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = SOFT), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicText(s.item.title, Modifier.padding(top = 5.dp), style = TextStyle(fontSize = title.sp, fontWeight = FontWeight.Bold, color = INK, letterSpacing = (-0.02).em, lineHeight = (title * 1.22f).sp),
            maxLines = if (p.wide) 2 else 1, overflow = TextOverflow.Ellipsis)
        BasicText(s.item.artistName.ifEmpty { s.item.subtitle }, Modifier.padding(top = 3.dp), style = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight.Normal, color = SOFT), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 13.dp).height(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size((w - 44f).dp, 3.5.dp)) {
                val r = CornerRadius(size.height / 2f)
                drawRoundRect(INK.copy(alpha = 0.22f), cornerRadius = r)
                val k = if (mine) feed.heard else 0f
                if (k > 0f) drawRoundRect(INK, size = Size(maxOf(size.height, size.width * k), size.height), cornerRadius = r)
            }
            Left({ if (mine) feed.left else (PreviewFeed.HEARD_MS / 1000).toInt() }, Modifier.width(44.dp).padding(start = 10.dp))
        }
        val checks by m.checks.collectAsState()
        val liked = UnifiedHome.checkOf(s.item) in checks
        Box(Modifier.padding(top = 14.dp).width(w.dp), propagateMinConstraints = true) {
            // (white on the picture, whatever the accent)
            CompositionLocalProvider(LocalLook provides Look(dark = true, accent = Color.White)) {
                AlbumHead.Buttons({ feed.play(a, s) }, { feed.like(s) }, { add(m, s) }, gap = { 10f },
                    lead = AlbumHead.Lead(if (liked) BIcon.HEART_FILL else BIcon.HEART, R.string.a11y_like, TAG_PREVIEW_LIKE), adds = R.string.a11y_add)
            }
        }
        if (p.desk) BasicText(stringResource(R.string.preview_keys), Modifier.padding(top = 18.dp), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = INK.copy(alpha = 0.46f)), maxLines = 1)
    }
}

/** ＋: into a playlist, and nothing else (DESIGN.md §11). */
private fun add(m: BrowseModel, s: PreviewSong) {
    if (m.playlists != null) m.menu.sharing = SharePick(listOf(s.item), s.item.title, s.item.image) else m.menu.picking = s.item
}

/** The seconds left; alone, so that each composes nothing else. */
@Composable
private fun Left(left: () -> Int, mod: Modifier) =
    BasicText("-0:" + left().toString().padStart(2, '0'), mod, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = SOFT), maxLines = 1)

/** The songs that come after the [i]-th, beside the picture where there is room. */
@Composable
private fun Next(feed: PreviewFeed, i: Int, p: PreviewPlaces) {
    val (at, n) = p.next(feed.songs.size - i - 1) ?: return
    Column(Modifier.offset(at.l.dp, at.t.dp).width(at.w.dp).testTag(TAG_PREVIEW_NEXT)) {
        Row(Modifier.height(PreviewPlaces.NEXT_HEAD.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(stringResource(R.string.a11y_next), Modifier.weight(1f), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = INK))
            if (p.desk) {
                Round(BIcon.CHEVRON_UP, Modifier, 34f, 16f, stringResource(R.string.a11y_previous), ROUND) { feed.step(-1) }
                Box(Modifier.width(8.dp))
                Round(BIcon.CHEVRON_UP, Modifier, 34f, 16f, stringResource(R.string.a11y_next), ROUND, turn = 180f) { feed.step(1) }
            }
        }
        for (k in i + 1..i + n) feed.songs.getOrNull(k)?.let { s ->
            Row(Modifier.fillMaxWidth().height(PreviewPlaces.NEXT_ROW.dp).pressable(Press.ROW, { feed.show(k) }), verticalAlignment = Alignment.CenterVertically) {
                Art(s.item.image, Modifier.size(RowArt.SIZE), RowArt.shape(false), px = 160)
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    BasicText(s.item.title, style = Type.rowTitle.copy(color = INK), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 3.5.dp), verticalAlignment = Alignment.CenterVertically) {
                        SourceMarks(listOf(s.source), 14.dp)
                        BasicText(s.item.artistName.ifEmpty { s.item.subtitle }, Modifier.padding(start = 6.dp), style = Type.rowSub.copy(color = SOFT), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** The words' place; over the bar they stand on their foot, so that the buttons of every song are at one height, whatever its letters'. */
private fun Modifier.words(p: PreviewPlaces): Modifier = layout { ms, c ->
    val o = ms.measure(Constraints.fixedWidth(p.words.w.dp.roundToPx().coerceAtLeast(0)))
    layout(minOf(o.width, c.maxWidth), minOf(o.height, c.maxHeight)) {
        o.place(p.words.l.dp.roundToPx(), if (p.wide) p.words.t.dp.roundToPx() else p.words.b.dp.roundToPx() - o.height)
    }
}

/** At [at], dp from the parent's corner and as large, also where that is larger than the parent. */
private fun Modifier.spot(at: Spot): Modifier = layout { ms, c ->
    val p = ms.measure(Constraints.fixed(at.w.dp.roundToPx().coerceAtLeast(0), at.h.dp.roundToPx().coerceAtLeast(0)))
    layout(minOf(p.width, c.maxWidth), minOf(p.height, c.maxHeight)) { p.place(at.l.dp.roundToPx(), at.t.dp.roundToPx()) }
}

private fun Spot.px(d: Float) = RectF(l * d, t * d, r * d, b * d)
