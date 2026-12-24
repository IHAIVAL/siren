package com.oneuibook.siren.next.desktop

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.AlbumWash
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.albumWash
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon

/**
 * Pictures only (docs/PC_FOUNDATION_PLAN.md 4.5 and 4.6; the user was promised to see the new PC screens before they are
 * built): the frame of stage F5 at the sizes of 4.5, drawn with the app's own covers, icons, glyphs, colours, squircle,
 * page wash and cover mirror. Nothing here is the app's code: F4 and F5 build these parts in desktop/…/design and shell,
 * with their texts in the string files.
 */
internal class FrameSong(val title: String, val artist: String, val album: String, val cover: Int, val ms: Long, val added: String = "", val liked: Boolean = false)

internal enum class FramePage { HOME, PLAYLIST, THIS_PC }
internal enum class FrameTab { NOW, LYRICS, QUEUE }

internal object Frame {
    // (PC_FOUNDATION_PLAN 4.5, dp at 100 %)
    const val TOP = 44
    const val SIDE = 240
    const val SIDE_FOLDED = 64
    const val BAR = 76
    const val PANEL = 320
    const val ROW = 40
    const val CONTROL = 32
    const val ALL_THREE = 1180

    fun art(i: Int) = "https://i.scdn.co/image/c$i"

    /** [cover]: the number of its picture in the folder of covers. */
    class Album(val artist: String, val name: String, val cover: Int, val songs: List<String>)

    val albums = listOf(
        Album("Imagine Dragons", "LOOM", 0, listOf("Wake Up", "Nice to Meet You", "Eyes Closed", "Take Me to the Beach", "In Your Corner", "Gods Don't Pray")),
        Album("Sou", "だって", 1, listOf("愚者のパレード", "ミスターフィクサー", "ネロ", "常夜灯", "センス・オブ・ワンダー", "ユーレイ")),
        Album("RADWIMPS", "GUAP", 2, listOf("大団円", "KANASHIBARI", "SHIWAKUCHA", "人間ごっこ", "うたかた歌")),
        Album("Vaundy", "replica", 3, listOf("Audio 001", "ZERO", "美電球", "カーニバル", "踊り子", "恋風邪にのせて", "怪獣の花唄")),
        Album("Coda", "JoJo's Bizarre Adventure", 4, listOf("BLOODY STREAM", "STAND PROUD", "Great Days")),
        Album("Fall Out Boy", "M A N I A", 5, listOf("Young and Menace", "Champion", "Stay Frosty Royal Milk Tea", "HOLD ME TIGHT OR DON'T", "The Last of the Real Ones", "Church")),
        Album("米津玄師", "Plazma", 7, listOf("Plazma", "BOW AND ARROW", "Azalea")),
        Album("Fall Out Boy", "Save Rock and Roll", 8, listOf("The Phoenix", "Alone Together", "Where Did the Party Go", "Just One Yesterday", "Young Volcanoes")),
        Album("Vaundy", "strobo", 9, listOf("Audio 000", "灯火", "東京フラッシュ", "怪獣の花唄", "life hack", "不可幸力", "napori")),
        Album("ずっと真夜中でいいのに。", "沈香学", 10, listOf("花一匁", "残機", "馴れ合いサーブ", "綺羅キラー", "不法侵入", "夏枯れ")),
    )
    private val added = listOf("오늘", "오늘", "어제", "3일 전", "3일 전", "지난주", "지난주", "12월 9일", "12월 2일", "11월 28일", "11월 28일", "11월 11일", "10월 30일")

    /** The playlist's songs: two rounds through the albums. */
    val songs: List<FrameSong> = (0 until 2).flatMap { n -> albums.map { a -> a to a.songs[(n * 2 + a.cover) % a.songs.size] } }
        .mapIndexed { k, (a, t) -> FrameSong(t, a.artist, a.name, a.cover, 174000L + (k * 37 % 11) * 9300L, added[k.coerceAtMost(added.size - 1)], k % 3 == 0 || k == PLAYING) }
    const val PLAYING = 1
    val playing get() = songs[PLAYING]
    const val LIST_NAME = "드라이브할 때"
    const val LIST_COVER = 11
    val lists = listOf(LIST_NAME to 11, "Workout 2026" to 5, "보카로 모음" to 1, "새벽 감성" to 12, "Vaundy 전곡" to 9, "비 오는 날" to 3, "J-Rock 명곡" to 2, "애니 OST" to 4)

    /** Made-up lines (not a real song's), with their translation. */
    val lyrics = listOf("痛みを知るたび 君の名前を思い出す" to "아픔을 알 때마다 네 이름을 떠올려", "僕らは何度も夜を越えて" to "우리는 몇 번이고 밤을 넘어서", "まだ見ぬ朝へ 手を伸ばした" to "아직 보지 못한 아침으로 손을 뻗었어",
        "ねえ 聞こえるかい" to "저기, 들리니", "遠くで鳴ってる あの日の歌が" to "멀리서 울리는 그날의 노래가", "変わらないものなんて ないと知っても" to "변하지 않는 건 없다는 걸 알아도",
        "それでも僕は ここにいるよ" to "그래도 나는 여기 있어", "忘れないで" to "잊지 말아 줘", "この声が届くまで" to "이 목소리가 닿을 때까지", "歌い続けるから" to "계속 노래할 테니까")
    const val LINE_NOW = 3

    var page by mutableStateOf(FramePage.HOME)
    /** The right panel's tab; null: the panel is folded away. */
    var tab by mutableStateOf<FrameTab?>(null)
    var dark by mutableStateOf(false)
    /** Now playing and lyrics over the whole window. */
    var whole by mutableStateOf(false)
    /** The play bar's device menu is open. */
    var devices by mutableStateOf(false)
    /** The song row and the home card under the mouse, the rows picked. */
    var hover by mutableIntStateOf(-1)
    var card by mutableIntStateOf(-1)
    var picked by mutableStateOf(setOf<Int>())
    /** Where the mouse's arrow is drawn (dp); null: nowhere. */
    var mouse by mutableStateOf<Offset?>(null)
    internal var deviceAt by mutableStateOf(Rect.Zero)

    /** A cover's three colours (the app's CoverPalette), the playing cover's mirror sheet and its picture shrunk to a few px. */
    var colours: Map<Int, List<Int>> = emptyMap()
    var sheet: MirrorCanvas.Sheet? = null
    var ground: ImageBitmap? = null
}

/**
 * The pictures' letters: Inter where the PC will have Segoe UI, and (through this machine's own fallback) Noto Sans KR and JP
 * where it will have Malgun Gothic and Yu Gothic (plan 4.3: the font is picked by the text's language). Windows' fonts cannot
 * be had here.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val letters = FontFamily(SystemFont("Inter", FontWeight.Normal), SystemFont("Inter", FontWeight.Medium), SystemFont("Inter", FontWeight.SemiBold), SystemFont("Inter", FontWeight.Bold))

private fun ts(size: Float, color: Color, weight: FontWeight = FontWeight.Normal, spacing: Float = 0f, line: Float = 1.3f) = TextStyle(fontSize = size.sp, fontWeight = weight, color = color,
    fontFamily = letters, letterSpacing = spacing.em, lineHeight = (size * line).sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

@Composable
private fun T(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = 1) = BasicText(text, modifier, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)

private fun time(ms: Long): String = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

/** What lies under the mouse, and a picked row. */
private val Look.under get() = text.copy(alpha = if (dark) 0.08f else 0.05f)
private val Look.chosen get() = accent.copy(alpha = if (dark) 0.20f else 0.10f)
private val Look.field get() = if (dark) Color(0xFF1C1C1F) else Color.White
private val Look.raised get() = if (dark) Color(0xFF222226) else Color.White

@Composable
private fun IconBtn(icon: BIcon, ink: Color, modifier: Modifier = Modifier, size: Int = 18, bg: Color = Color.Transparent) =
    Box(modifier.size(Frame.CONTROL.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, ink, Modifier.size(size.dp)) }

@Composable
private fun GlyphBtn(g: Glyph, ink: Color, modifier: Modifier = Modifier, size: Int = 20, bg: Color = Color.Transparent, box: Int = Frame.CONTROL) =
    Box(modifier.size(box.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) { GlyphIcon(g, ink, Modifier.size(size.dp)) }

/** A button with a word: [fill] its ground, [ink] its word. */
@Composable
private fun WordBtn(icon: BIcon?, label: String, fill: Color, ink: Color, modifier: Modifier = Modifier, rim: Color = Color.Transparent) =
    Row(modifier.height(Frame.CONTROL.dp).background(fill, SquircleShape).border(1.dp, rim, SquircleShape).padding(start = if (icon != null) 11.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, ink, Modifier.size(15.dp))
        T(label, ts(13.5f, ink, FontWeight.SemiBold), Modifier.padding(start = if (icon != null) 6.dp else 0.dp))
    }

/** ─ □ ✕, where Windows knows them (plan 4.4): 46 × 44 each. */
@Composable
private fun WinButtons(ink: Color) = Row(Modifier.height(Frame.TOP.dp)) {
    for (k in 0..2) Canvas(Modifier.width(46.dp).fillMaxHeight()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = 5.dp.toPx()
        val w = 1.dp.toPx()
        when (k) {
            0 -> drawLine(ink, Offset(c.x - r, c.y), Offset(c.x + r, c.y), w)
            1 -> drawRoundRect(ink, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), CornerRadius(1.5.dp.toPx()), style = Stroke(w))
            else -> { drawLine(ink, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), w); drawLine(ink, Offset(c.x + r, c.y - r), Offset(c.x - r, c.y + r), w) }
        }
    }
}

/** ☰, and the right panel's switch: drawn here in the icons' own stroke (the app has neither yet). */
@Composable
private fun Lines(ink: Color) = Canvas(Modifier.size(Frame.CONTROL.dp)) {
    val u = 18.dp.toPx() / 24f
    val o = Offset((size.width - 24f * u) / 2f, (size.height - 24f * u) / 2f)
    for (y in listOf(6.5f, 12f, 17.5f)) drawLine(ink, o + Offset(4f * u, y * u), o + Offset(20f * u, y * u), 1.9f * u, StrokeCap.Round)
}

@Composable
private fun PanelMark(ink: Color, on: Boolean) = Canvas(Modifier.size(Frame.CONTROL.dp)) {
    val u = 18.dp.toPx() / 24f
    val o = Offset((size.width - 24f * u) / 2f, (size.height - 24f * u) / 2f)
    drawRoundRect(ink, o + Offset(3.2f * u, 4.6f * u), Size(17.6f * u, 14.8f * u), CornerRadius(3.4f * u), style = Stroke(1.8f * u))
    if (on) drawRoundRect(ink, o + Offset(14.4f * u, 7.2f * u), Size(3.8f * u, 9.6f * u), CornerRadius(1.2f * u))
    else drawLine(ink, o + Offset(14.6f * u, 5f * u), o + Offset(14.6f * u, 19f * u), 1.8f * u)
}

/** ⌄ or ⌃ in the icons' stroke. */
@Composable
private fun Chev(ink: Color, modifier: Modifier = Modifier, up: Boolean = false, box: Int = 12) = Canvas(modifier.size(box.dp)) {
    val u = size.width / 12f
    val a = if (up) 7.6f else 4.4f; val b = if (up) 4.4f else 7.6f
    val p = androidx.compose.ui.graphics.Path().apply { moveTo(2.6f * u, a * u); lineTo(6f * u, b * u); lineTo(9.4f * u, a * u) }
    drawPath(p, ink, style = Stroke(1.5f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

/** The cover's colours over the top of a page (the app's album wash), melting into the sheet. */
@Composable
private fun TopWash(cover: Int, h: Int) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().height(h.dp).albumWash(wash(cover, look.dark), look.dark).drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to look.card.copy(alpha = if (look.dark) 0.30f else 0.18f), 0.55f to look.card.copy(alpha = 0.72f), 1f to look.card))
    })
}

/** A scroll bar's thumb (10 wide under the mouse, thin at rest). */
@Composable
private fun BoxScope.Thumb(top: Int, h: Int) = Box(Modifier.align(Alignment.TopEnd).padding(top = top.dp, end = 3.dp).size(4.dp, h.dp).background(LocalLook.current.text.copy(alpha = 0.20f), CircleShape))

/** Rows that go on under the sheet's foot: cut there, not squeezed. */
@Composable
private fun Running(modifier: Modifier, content: @Composable () -> Unit) = Box(modifier.clipToBounds()) {
    Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)) { content() }
}

/** The frame: top row, left menu, page, right panel, play bar; or now playing over the whole window. */
@Composable
internal fun PcFrame() {
    val look = Look(Frame.dark)
    CompositionLocalProvider(LocalLook provides look) {
        BoxWithConstraints(Modifier.fillMaxSize().background(look.bg)) {
            val w = maxWidth.value
            val h = maxHeight.value
            if (Frame.whole) WholeWindow(w, h) else {
                val side = if (w >= Frame.ALL_THREE) Frame.SIDE else Frame.SIDE_FOLDED
                Column(Modifier.fillMaxSize()) {
                    TopRow(side)
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        if (side == Frame.SIDE) SideMenu() else SideIcons()
                        val pageW = w - side - 8 - (if (Frame.tab != null) Frame.PANEL + 8 else 0)
                        Sheet(Modifier.weight(1f).fillMaxHeight()) {
                            when (Frame.page) {
                                FramePage.HOME -> HomePage(pageW)
                                FramePage.PLAYLIST -> PlaylistPage(pageW, h)
                                FramePage.THIS_PC -> ThisPcPage(pageW)
                            }
                        }
                        Frame.tab?.let { tab ->
                            Sheet(Modifier.padding(start = 8.dp).width(Frame.PANEL.dp).fillMaxHeight()) { Panel(tab, h - Frame.TOP - Frame.BAR) }
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    PlayBar(w, look.text, look.text2, look.under, look.accent, look.text.copy(alpha = 0.14f), look.bg)
                }
                if (Frame.devices) DeviceMenu(w, h)
            }
            Frame.mouse?.let { Pointer(it.x, it.y) }
        }
    }
}

/** A page's or the panel's sheet on the window's ground. */
@Composable
private fun Sheet(modifier: Modifier, content: @Composable () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.clip(shape).background(look.card).border(1.dp, look.cardRim, shape)) { content() }
}

@Composable
private fun TopRow(side: Int) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(Frame.TOP.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(side.dp).padding(start = if (side == Frame.SIDE) 12.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Lines(look.text)
            if (side == Frame.SIDE) {
                Spacer(Modifier.width(8.dp))
                IconBtn(BIcon.BACK, look.text, size = 16)
                IconBtn(BIcon.CHEVRON, look.text3, size = 16)
            }
        }
        if (side != Frame.SIDE) { IconBtn(BIcon.BACK, look.text, size = 16); IconBtn(BIcon.CHEVRON, look.text3, size = 16); Spacer(Modifier.width(8.dp)) }
        Row(Modifier.width(380.dp).height(Frame.CONTROL.dp).background(look.field, SquircleShape).border(1.dp, look.cardRim, SquircleShape).padding(start = 11.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.SEARCH, look.text2, Modifier.size(16.dp))
            T("노래, 앨범, 아티스트 검색", ts(13.5f, look.text2), Modifier.padding(start = 8.dp).weight(1f))
            T("Ctrl K", ts(11f, look.text2, FontWeight.Medium), Modifier.background(look.under, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(28.dp).background(look.chip, CircleShape), contentAlignment = Alignment.Center) { Icon(BIcon.PROFILE, look.text2, Modifier.size(16.dp)) }
        Spacer(Modifier.width(6.dp))
        PanelMark(if (Frame.tab != null) look.accent else look.text, Frame.tab != null)
        Spacer(Modifier.width(6.dp))
        WinButtons(look.text)
    }
}

@Composable
private fun SideLabel(text: String, add: Boolean = false) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(34.dp).padding(start = 12.dp, end = 2.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        T(text, ts(12f, look.text2, FontWeight.SemiBold), Modifier.weight(1f))
        if (add) Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Icon(BIcon.PLUS, look.text2, Modifier.size(14.dp)) }
    }
}

@Composable
private fun SideItem(label: String, on: Boolean = false, lead: @Composable (Color) -> Unit) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().height(36.dp).background(if (on) look.under else Color.Transparent, SquircleShape)) {
        if (on) Box(Modifier.align(Alignment.CenterStart).size(3.dp, 16.dp).background(look.accent, RoundedCornerShape(2.dp)))
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { lead(if (on) look.accent else look.text) }
            T(label, ts(14f, look.text, if (on) FontWeight.SemiBold else FontWeight.Normal), Modifier.padding(start = 10.dp))
        }
    }
}

/** The left menu (240): home and explore, this PC with its "add a folder", the library, the playlists, settings. */
@Composable
private fun SideMenu() {
    val look = LocalLook.current
    Column(Modifier.width(Frame.SIDE.dp).fillMaxHeight().padding(start = 8.dp, end = 8.dp, bottom = 2.dp)) {
        SideItem("홈", Frame.page == FramePage.HOME) { Icon(BIcon.HOME, it, Modifier.size(18.dp)) }
        SideItem("탐색") { Icon(BIcon.EXPLORE, it, Modifier.size(18.dp)) }
        SideLabel("이 PC")
        SideItem("이 PC의 음악", Frame.page == FramePage.THIS_PC) { GlyphIcon(Glyph.DEVICE_PC, it, Modifier.size(19.dp)) }
        WordBtn(BIcon.PLUS, "폴더 추가", look.raised, look.text, Modifier.padding(start = 12.dp, top = 4.dp), rim = look.cardRim)
        SideLabel("보관함")
        SideItem("좋아요 표시한 곡") { Icon(BIcon.HEART, it, Modifier.size(18.dp)) }
        SideItem("앨범") { Icon(BIcon.ALBUM, it, Modifier.size(18.dp)) }
        SideItem("아티스트") { Icon(BIcon.ARTIST, it, Modifier.size(18.dp)) }
        SideLabel("플레이리스트", add = true)
        Running(Modifier.weight(1f).fillMaxWidth().fade(look.bg, 0f, 20f)) {
            for ((i, l) in Frame.lists.withIndex()) SideItem(l.first, Frame.page == FramePage.PLAYLIST && i == 0) { Art(Frame.art(l.second), Modifier.size(24.dp), RoundedCornerShape(5.dp), px = 160) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(look.separator))
        SideItem("설정") { Icon(BIcon.SETTINGS, it, Modifier.size(18.dp)) }
    }
}

/** The left menu from 900 to 1180 dp: icons only (64). */
@Composable
private fun SideIcons() {
    val look = LocalLook.current
    Column(Modifier.width(Frame.SIDE_FOLDED.dp).fillMaxHeight().padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        @Composable fun one(on: Boolean = false, lead: @Composable (Color) -> Unit) =
            Box(Modifier.size(40.dp).background(if (on) look.under else Color.Transparent, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { lead(if (on) look.accent else look.text) }
        one(Frame.page == FramePage.HOME) { Icon(BIcon.HOME, it, Modifier.size(19.dp)) }
        one { Icon(BIcon.EXPLORE, it, Modifier.size(19.dp)) }
        one(Frame.page == FramePage.THIS_PC) { GlyphIcon(Glyph.DEVICE_PC, it, Modifier.size(20.dp)) }
        one { Icon(BIcon.HEART, it, Modifier.size(19.dp)) }
        one { Icon(BIcon.ALBUM, it, Modifier.size(19.dp)) }
        Box(Modifier.padding(vertical = 4.dp).size(24.dp, 1.dp).background(look.separator))
        for ((i, l) in Frame.lists.take(5).withIndex()) Box(Modifier.size(40.dp).background(if (Frame.page == FramePage.PLAYLIST && i == 0) look.under else Color.Transparent, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center) { Art(Frame.art(l.second), Modifier.size(28.dp), RoundedCornerShape(6.dp), px = 160) }
        Spacer(Modifier.weight(1f))
        one { Icon(BIcon.SETTINGS, it, Modifier.size(19.dp)) }
    }
}

private fun wash(cover: Int, dark: Boolean): List<Color>? = Frame.colours[cover]?.let { AlbumWash.three(it, dark) }

@Composable
private fun ShelfHead(title: String) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        T(title, ts(18f, look.text, FontWeight.Bold, -0.01f), Modifier.weight(1f))
        T("모두 보기", ts(12.5f, look.text2, FontWeight.Medium), Modifier.padding(end = 10.dp))
        IconBtn(BIcon.BACK, look.text3, Modifier.padding(end = 6.dp).size(28.dp), size = 13, bg = look.under)
        IconBtn(BIcon.CHEVRON, look.text, Modifier.size(28.dp), size = 13, bg = look.under)
    }
}

/** A shelf of [albums] in cards [size] dp wide; [first]: the number of its first card for [Frame.card]. */
@Composable
private fun Shelf(albums: List<Frame.Album>, size: Float, first: Int, sub: (Frame.Album) -> String) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for ((i, a) in albums.withIndex()) Column(Modifier.width(size.dp)) {
            Box(Modifier.size(size.dp)) {
                Art(Frame.art(a.cover), Modifier.fillMaxSize(), RoundedCornerShape(10.dp), px = 640, rim = true)
                if (Frame.card == first + i) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(40.dp).shadow(8.dp, CircleShape).background(look.accent, CircleShape), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.PLAY, Color.White, Modifier.size(20.dp))
                }
            }
            T(a.name, ts(14f, look.text, FontWeight.Medium), Modifier.padding(top = 8.dp))
            T(sub(a), ts(12f, look.text2), Modifier.padding(top = 1.dp))
        }
    }
}

/** Home: the places gone to most as small tiles, then shelves. The page keeps the wash of the playing cover's colours. */
@Composable
private fun HomePage(pageW: Float) {
    val look = LocalLook.current
    val inner = pageW - 56f
    // (cards of 144 to 184: as many as leave none wider)
    val n = kotlin.math.ceil((inner + 16f) / (184f + 16f)).toInt().coerceAtLeast(3)
    val size = ((inner - (n - 1) * 16f) / n).coerceIn(144f, 184f)
    val cols = if (inner >= 760f) 4 else 3
    TopWash(Frame.playing.cover, 300)
    Box(Modifier.fillMaxSize()) { Thumb(10, 150) }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        T("홈", ts(28f, look.text, FontWeight.Bold, -0.02f, 1.2f), Modifier.padding(top = 20.dp, bottom = 14.dp))
        val tiles = listOf<Pair<String, Int?>>("좋아요 표시한 곡" to null) + Frame.lists.take(3) + listOf(3, 6, 2, 8).map { Frame.albums[it].name to Frame.albums[it].cover }
        for (r in 0 until 2) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0 until cols) {
                val t = tiles[r * cols + c]
                Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp)).background(look.text.copy(alpha = if (look.dark) 0.09f else 0.055f)), verticalAlignment = Alignment.CenterVertically) {
                    if (t.second == null) Box(Modifier.size(48.dp).background(Brush.linearGradient(listOf(look.accent, Color(0xFFFF7A59)))), contentAlignment = Alignment.Center) { Icon(BIcon.HEART_FILL, Color.White, Modifier.size(20.dp)) }
                    else Art(Frame.art(t.second!!), Modifier.size(48.dp), RoundedCornerShape(0.dp), px = 160)
                    T(t.first, ts(13.5f, look.text, FontWeight.SemiBold), Modifier.padding(horizontal = 12.dp).weight(1f))
                }
            }
        }
        Running(Modifier.weight(1f).fillMaxWidth()) {
            ShelfHead("최근 재생")
            Shelf(listOf(1, 3, 0, 6, 5, 8, 9).map { Frame.albums[it] }.take(n), size, 0) { it.artist }
            ShelfHead("자주 듣는 앨범")
            Shelf(listOf(7, 9, 2, 4, 8, 0, 3).map { Frame.albums[it] }.take(n), size, 10) { it.artist }
        }
    }
}

/** Three bars for the playing row. */
@Composable
private fun Bars(ink: Color) = Canvas(Modifier.size(14.dp)) {
    val w = size.width / 5f
    for ((i, k) in listOf(0.55f, 1f, 0.72f).withIndex()) drawRoundRect(ink, Offset(i * 2f * w, size.height * (1f - k)), Size(w, size.height * k), CornerRadius(w / 2f))
}

/** A song's row (40): number or ▶, cover (32), title over artist, album, added, ♡, length, ⋯. ▶ ♡ ⋯ come with the mouse. */
@Composable
private fun SongRow(i: Int, s: FrameSong, album: Boolean, added: Boolean) {
    val look = LocalLook.current
    val hover = Frame.hover == i
    val now = i == Frame.PLAYING
    val faint = ts(13f, look.text2)
    Row(Modifier.fillMaxWidth().height(Frame.ROW.dp).background(when { i in Frame.picked -> look.chosen; hover -> look.under; else -> Color.Transparent }, RoundedCornerShape(8.dp)),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
            when {
                hover -> GlyphIcon(if (now) Glyph.PAUSE else Glyph.PLAY, look.text, Modifier.size(16.dp))
                now -> Bars(look.accent)
                else -> T("${i + 1}", faint.copy(textAlign = TextAlign.Center))
            }
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Art(Frame.art(s.cover), Modifier.size(32.dp), RoundedCornerShape(5.dp), px = 160)
            Column(Modifier.weight(1f).padding(start = 10.dp, end = 12.dp)) {
                T(s.title, ts(14f, if (now) look.accent else look.text, FontWeight.Medium, line = 1.25f))
                T(s.artist, ts(12f, look.text2, line = 1.25f))
            }
        }
        if (album) T(s.album, faint, Modifier.weight(0.52f).padding(end = 12.dp))
        if (added) T(s.added, faint, Modifier.width(92.dp))
        Box(Modifier.size(Frame.CONTROL.dp), contentAlignment = Alignment.Center) {
            if (s.liked) Icon(BIcon.HEART_FILL, look.accent, Modifier.size(15.dp)) else if (hover) Icon(BIcon.HEART, look.text2, Modifier.size(15.dp))
        }
        T(time(s.ms), faint.copy(textAlign = TextAlign.End), Modifier.width(44.dp))
        Box(Modifier.padding(start = 4.dp, end = 4.dp).size(Frame.CONTROL.dp), contentAlignment = Alignment.Center) { if (hover) Icon(BIcon.MORE, look.text, Modifier.size(16.dp)) }
    }
}

/** A playlist: cover, name and buttons in one row, then the table (R2's TrackTable rules) at 40 dp a row. */
@Composable
private fun PlaylistPage(pageW: Float, windowH: Float) {
    val look = LocalLook.current
    val big = pageW >= 900f && windowH >= 760f
    val album = pageW >= 600f
    val added = pageW >= 860f
    val faint = ts(12f, look.text2, FontWeight.Medium)
    TopWash(Frame.LIST_COVER, if (big) 360 else 280)
    Box(Modifier.fillMaxSize()) { Thumb(10, 130) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
            Art(Frame.art(Frame.LIST_COVER), Modifier.size(if (big) 208.dp else 132.dp), RoundedCornerShape(12.dp), px = 640, rim = true)
            Column(Modifier.padding(start = 20.dp).weight(1f)) {
                T("플레이리스트", faint)
                T(Frame.LIST_NAME, ts(if (big) 40f else 28f, look.text, FontWeight.Bold, -0.02f, 1.2f), Modifier.padding(top = 2.dp))
                T("${Frame.songs.size}곡 · ${Frame.songs.sumOf { it.ms } / 3600000}시간 ${Frame.songs.sumOf { it.ms } / 60000 % 60}분", ts(12.5f, look.text2), Modifier.padding(top = 3.dp))
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    WordBtn(BIcon.PLAY_SMALL, "재생", look.accent, Color.White)
                    WordBtn(BIcon.SHUFFLE, "셔플", look.text.copy(alpha = 0.07f), look.text, Modifier.padding(start = 8.dp))
                    IconBtn(BIcon.HEART, look.text, Modifier.padding(start = 6.dp))
                    IconBtn(BIcon.MORE, look.text)
                    Spacer(Modifier.weight(1f))
                    IconBtn(BIcon.SEARCH, look.text2, size = 16)
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            T("#", faint.copy(textAlign = TextAlign.Center), Modifier.width(40.dp))
            T("제목", faint, Modifier.weight(1f).padding(end = 12.dp))
            if (album) T("앨범", faint, Modifier.weight(0.52f).padding(end = 12.dp))
            if (added) T("추가한 날짜", faint, Modifier.width(92.dp))
            Spacer(Modifier.width(Frame.CONTROL.dp))
            Box(Modifier.width(44.dp), contentAlignment = Alignment.CenterEnd) { Icon(BIcon.CLOCK, look.text2, Modifier.size(14.dp)) }
            Spacer(Modifier.width(40.dp))
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 4.dp).height(1.dp).background(look.separator))
        Running(Modifier.weight(1f).fillMaxWidth()) { for ((i, s) in Frame.songs.withIndex()) SongRow(i, s, album, added) }
    }
}

/** This PC's music: the folders read, "add a folder" in plain sight, the albums found in them. */
@Composable
private fun ThisPcPage(pageW: Float) {
    val look = LocalLook.current
    val inner = pageW - 56f
    // (cards of 144 to 184: as many as leave none wider)
    val n = kotlin.math.ceil((inner + 16f) / (184f + 16f)).toInt().coerceAtLeast(3)
    val size = ((inner - (n - 1) * 16f) / n).coerceIn(144f, 184f)
    Box(Modifier.fillMaxSize()) { Thumb(10, 190) }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("이 PC의 음악", ts(28f, look.text, FontWeight.Bold, -0.02f, 1.2f))
                T("폴더 2개 · 앨범 ${Frame.albums.size}장 · ${Frame.albums.sumOf { it.songs.size }}곡", ts(12.5f, look.text2), Modifier.padding(top = 3.dp))
            }
            WordBtn(BIcon.PLUS, "폴더 추가", look.accent, Color.White)
            WordBtn(null, "다시 읽기", look.text.copy(alpha = 0.07f), look.text, Modifier.padding(start = 8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in listOf("D:\\Music", "D:\\FLAC")) Row(Modifier.height(28.dp).background(look.text.copy(alpha = 0.055f), SquircleShape).padding(start = 9.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.STORAGE, look.text2, Modifier.size(14.dp))
                T(f, ts(12.5f, look.text, FontWeight.Medium), Modifier.padding(start = 6.dp, end = 4.dp))
                Icon(BIcon.CLOSE, look.text2, Modifier.size(18.dp), size = 9f)
            }
            T("파일이나 폴더를 창에 끌어다 놓아도 추가됩니다", ts(12f, look.text2), Modifier.padding(start = 6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((i, t) in listOf("앨범", "아티스트", "곡", "폴더").withIndex()) Column(Modifier.padding(end = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(t, ts(14f, if (i == 0) look.text else look.text2, if (i == 0) FontWeight.SemiBold else FontWeight.Normal), Modifier.padding(bottom = 6.dp))
                Box(Modifier.size(20.dp, 2.dp).background(if (i == 0) look.accent else Color.Transparent, RoundedCornerShape(1.dp)))
            }
            Spacer(Modifier.weight(1f))
            T("최근 추가한 순", ts(12.5f, look.text2, FontWeight.Medium), Modifier.padding(bottom = 8.dp))
            Chev(look.text2, Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(look.separator))
        Spacer(Modifier.height(18.dp))
        Running(Modifier.weight(1f).fillMaxWidth()) {
            for (r in 0 until 3) {
                Shelf(Frame.albums.drop(r * n).take(n), size, 100 + r * n) { "${it.artist} · ${it.songs.size}곡" }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

/** A small row of the panel (40): cover, title over artist, length. */
@Composable
private fun SmallRow(s: FrameSong, now: Boolean = false, grip: Boolean = false) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(Frame.ROW.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(Frame.art(s.cover), Modifier.size(32.dp), RoundedCornerShape(5.dp), px = 160)
        Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
            T(s.title, ts(13.5f, if (now) look.accent else look.text, FontWeight.Medium, line = 1.25f))
            T(s.artist, ts(12f, look.text2, line = 1.25f))
        }
        if (grip) GlyphIcon(Glyph.DRAG, look.text3, Modifier.size(16.dp)) else T(time(s.ms), ts(12f, look.text2))
    }
}

/** The right panel (320 to 400): now playing, lyrics and the queue as tabs. */
@Composable
private fun Panel(tab: FrameTab, h: Float) {
    val look = LocalLook.current
    val s = Frame.playing
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(Frame.CONTROL.dp).background(look.text.copy(alpha = if (look.dark) 0.10f else 0.06f), SquircleShape).padding(2.dp)) {
            for ((t, name) in listOf(FrameTab.NOW to "지금 재생", FrameTab.LYRICS to "가사", FrameTab.QUEUE to "대기열")) {
                val on = t == tab
                Box(Modifier.weight(1f).fillMaxHeight().then(if (on) Modifier.shadow(1.5.dp, SquircleShape).background(look.raised, SquircleShape) else Modifier), contentAlignment = Alignment.Center) {
                    T(name, ts(13f, if (on) look.text else look.text2, if (on) FontWeight.SemiBold else FontWeight.Medium))
                }
            }
        }
        when (tab) {
            FrameTab.NOW -> {
                val cover = minOf(Frame.PANEL - 24f, h - 322f)
                Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                    Art(Frame.art(s.cover), Modifier.size(cover.dp), RoundedCornerShape(12.dp), px = 640, rim = true)
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(s.title, ts(18f, look.text, FontWeight.Bold, -0.01f, 1.25f))
                        T("${s.artist} · ${s.album}", ts(13f, look.text2, line = 1.25f), Modifier.padding(top = 1.dp))
                    }
                    IconBtn(BIcon.HEART_FILL, look.accent)
                    IconBtn(BIcon.MORE, look.text)
                }
                Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("FLAC 24bit / 48kHz", ts(11.5f, look.text2, FontWeight.SemiBold), Modifier.border(1.dp, look.text3, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                    T("이 PC의 음악", ts(11.5f, look.text2, FontWeight.Medium))
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("다음 곡", ts(14f, look.text, FontWeight.SemiBold), Modifier.weight(1f))
                    T("대기열 열기", ts(12f, look.text2, FontWeight.Medium))
                }
                Column(Modifier.padding(horizontal = 4.dp)) { for (n in Frame.songs.drop(Frame.PLAYING + 1).take(3)) SmallRow(n) }
            }
            FrameTab.LYRICS -> {
                Box(Modifier.padding(top = 4.dp)) { Box(Modifier.padding(horizontal = 4.dp)) { SmallRow(s, now = true) } }
                Column(Modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp, top = 6.dp).fade(look.card)) {
                    for ((i, l) in Frame.lyrics.withIndex()) {
                        val on = i == Frame.LINE_NOW
                        T(l.first, ts(19f, look.text.copy(alpha = if (on) 1f else 0.34f), FontWeight.Bold, -0.01f, 1.3f), Modifier.padding(top = 14.dp), lines = 2)
                        T(l.second, ts(13f, look.text.copy(alpha = if (on) 0.70f else 0.30f), FontWeight.Medium), Modifier.padding(top = 2.dp), lines = 2)
                    }
                }
            }
            FrameTab.QUEUE -> Column(Modifier.padding(horizontal = 4.dp)) {
                T("지금 재생", ts(12f, look.text2, FontWeight.SemiBold), Modifier.padding(top = 14.dp, bottom = 2.dp))
                SmallRow(s, now = true)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("다음 곡 · ${Frame.LIST_NAME}", ts(12f, look.text2, FontWeight.SemiBold), Modifier.weight(1f))
                    T("지우기", ts(12f, look.text2, FontWeight.Medium))
                }
                Running(Modifier.weight(1f).fillMaxWidth()) { for (n in Frame.songs.drop(Frame.PLAYING + 1)) SmallRow(n, grip = true) }
            }
        }
    }
}

/** The lines melt into [ground] at the top and the bottom. */
private fun Modifier.fade(ground: Color, top: Float = 28f, foot: Float = 56f): Modifier = drawWithContent {
    drawContent()
    val a = top.dp.toPx(); val b = foot.dp.toPx()
    if (a > 0f) drawRect(Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), 0f, a), size = Size(size.width, a))
    if (b > 0f) drawRect(Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground), size.height - b, size.height), Offset(0f, size.height - b), Size(size.width, b))
}

@Composable
private fun Slider(k: Float, ink: Color, rail: Color, modifier: Modifier, knob: Boolean = false) = Canvas(modifier.height(16.dp)) {
    val y = size.height / 2f
    val t = 4.dp.toPx()
    drawLine(rail, Offset(t / 2f, y), Offset(size.width - t / 2f, y), t, StrokeCap.Round)
    drawLine(ink, Offset(t / 2f, y), Offset(t / 2f + (size.width - t) * k, y), t, StrokeCap.Round)
    if (knob) drawCircle(ink, 6.dp.toPx(), Offset(t / 2f + (size.width - t) * k, y))
}

/**
 * The play bar (76), the one plateau as a line: cover (52), title and ♡; the buttons over the time bar; quality, lyrics, queue,
 * the DEVICE BUTTON with its name, volume, whole window. [ground]: what it lies on.
 */
@Composable
private fun PlayBar(w: Float, ink: Color, ink2: Color, under: Color, accent: Color, rail: Color, ground: Color) {
    val s = Frame.playing
    // (the quality figures leave first when the window gets narrow)
    val quality = w >= 1100f
    val edge = if (quality) 404f else 336f
    val mid = (w - edge * 2f).coerceIn(280f, 520f)
    Box(Modifier.fillMaxWidth().height(Frame.BAR.dp).background(ground)) {
        Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp).width(((w - mid) / 2f - 28f).dp), verticalAlignment = Alignment.CenterVertically) {
            Art(Frame.art(s.cover), Modifier.size(52.dp), RoundedCornerShape(8.dp), px = 320, rim = true)
            Column(Modifier.padding(start = 12.dp).weight(1f, fill = false)) {
                T(s.title, ts(14f, ink, FontWeight.SemiBold, line = 1.3f))
                T(s.artist, ts(12f, ink2, line = 1.3f))
            }
            IconBtn(BIcon.HEART_FILL, accent, Modifier.padding(start = 8.dp), size = 16)
        }
        Column(Modifier.align(Alignment.Center).width(mid.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlyphBtn(Glyph.SHUFFLE, ink2, size = 18)
                GlyphBtn(Glyph.PREV, ink, size = 22)
                GlyphBtn(Glyph.PAUSE, LocalLook.current.bg, size = 18, bg = ink, box = 36)
                GlyphBtn(Glyph.NEXT, ink, size = 22)
                GlyphBtn(Glyph.REPEAT, accent, size = 18)
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                T(time((s.ms * 0.36f).toLong()), ts(11.5f, ink2).copy(textAlign = TextAlign.End), Modifier.width(34.dp))
                Slider(0.36f, accent, rail, Modifier.weight(1f).padding(horizontal = 8.dp))
                T(time(s.ms), ts(11.5f, ink2), Modifier.width(34.dp))
            }
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (quality) T("FLAC 24/48", ts(11f, ink2, FontWeight.SemiBold), Modifier.padding(end = 6.dp).border(1.dp, ink2.copy(alpha = 0.45f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
            GlyphBtn(Glyph.LYRICS, if (Frame.tab == FrameTab.LYRICS) accent else ink, size = 19)
            GlyphBtn(Glyph.LIST, if (Frame.tab == FrameTab.QUEUE) accent else ink, size = 19)
            Row(Modifier.padding(start = 4.dp, end = 4.dp).height(Frame.CONTROL.dp).background(if (Frame.devices) accent.copy(alpha = 0.14f) else under, SquircleShape)
                .onGloballyPositioned { Frame.deviceAt = it.boundsInRoot() }.padding(start = 9.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.DEVICE_PC, if (Frame.devices) accent else ink, Modifier.size(18.dp))
                T("이 PC", ts(13f, if (Frame.devices) accent else ink, FontWeight.SemiBold), Modifier.padding(start = 6.dp, end = 3.dp))
                Chev(if (Frame.devices) accent else ink2, up = true)
            }
            GlyphBtn(Glyph.VOLUME, ink, size = 19)
            Slider(0.7f, ink, rail, Modifier.width(84.dp), knob = false)
            IconBtn(BIcon.EXPAND, ink, Modifier.padding(start = 6.dp), size = 16)
        }
    }
}

/** The device menu over the play bar's device button: this PC, the Spotify Connect devices, this PC's outputs. */
@Composable
private fun DeviceMenu(w: Float, h: Float) {
    val look = LocalLook.current
    val d = LocalDensity.current.density
    val at = Frame.deviceAt
    val width = 288f
    val shape = RoundedCornerShape(14.dp)
    if (at == Rect.Zero) return
    val x = (at.center.x / d - width / 2f).coerceIn(8f, w - width - 8f)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.BottomStart).offset(x.dp, (-(h - at.top / d) - 8f).dp).width(width.dp).shadow(28.dp, shape).clip(shape).background(look.raised)
            .border(1.dp, look.cardRim, shape).padding(6.dp)) {
            @Composable fun label(t: String) = T(t, ts(12f, look.text2, FontWeight.SemiBold), Modifier.padding(start = 10.dp, top = 8.dp, bottom = 4.dp))
            @Composable fun item(g: Glyph?, name: String, sub: String?, on: Boolean, under: Boolean = false, tick: Boolean = on) =
                Row(Modifier.fillMaxWidth().height(if (sub != null) 44.dp else 36.dp).background(if (under) look.under else Color.Transparent, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (g != null) GlyphIcon(g, if (on) look.accent else look.text, Modifier.size(20.dp)) else Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        T(name, ts(14f, if (on) look.accent else look.text, if (on) FontWeight.SemiBold else FontWeight.Normal, line = 1.25f))
                        if (sub != null) T(sub, ts(12f, look.text2, line = 1.25f))
                    }
                    if (tick) GlyphIcon(Glyph.CHECK, if (on) look.accent else look.text, Modifier.size(16.dp))
                }
            label("재생 기기")
            item(Glyph.DEVICE_PC, "이 PC", "지금 재생 중", true)
            item(Glyph.DEVICE_FOLDABLE, "폴드 울트라", "Spotify Connect", false, under = true)
            item(Glyph.SPEAKER, "거실 TV", "Spotify Connect", false)
            Box(Modifier.padding(vertical = 6.dp, horizontal = 10.dp).fillMaxWidth().height(1.dp).background(look.separator))
            label("이 PC의 소리 출력")
            item(null, "스피커 (Realtek Audio)", null, false, tick = true)
            item(null, "헤드폰 (USB DAC)", null, false)
        }
    }
}

/**
 * Now playing over the whole window (plan 4.6; user 12-24 16:12 KST on the first picture, which had the play bar along the
 * foot: "전체화면 아래에 깔지말고 왼쪽으로 보내야"): the left column is the cover, whole, with its four-sided mirror (the app's own
 * MirrorCanvas) and under it the one plateau as a card with everything the play bar has; the lyrics have the right side
 * from the top of the window to its foot. A close button is always there. Nothing lies along the foot.
 */
@Composable
private fun WholeWindow(w: Float, h: Float) {
    val s = Frame.playing
    val room = h - Frame.TOP
    val plateau = 170f
    val gap = 16f
    val cover = minOf(w * 0.38f, room - 44f - gap - plateau)
    val left = (w * 0.06f).coerceAtLeast(56f)
    val top = Frame.TOP + (room - cover - gap - plateau) / 2f - 6f
    val white = Color.White
    val soft = white.copy(alpha = 0.68f)
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D))) {
        Canvas(Modifier.fillMaxSize()) {
            Frame.ground?.let { drawImage(it, IntOffset.Zero, IntSize(it.width, it.height), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), alpha = 0.60f, filterQuality = FilterQuality.High) }
            drawRect(Color.Black.copy(alpha = 0.40f))
        }
        // (the sheet melts sideways into the album's ground: the inner half of the room beside the cover is mirror, the outer
        // half melts, as the player's own Stage.mirrors has it)
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val sheet = Frame.sheet ?: return@Canvas
            val l = left.dp.toPx(); val t = top.dp.toPx(); val c = cover.dp.toPx()
            drawIntoCanvas { MirrorCanvas.draw(it.androidCanvas, sheet, RectF(l, t, l + c, t + c), 1f) }
            val x = size.width
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, l * 0.5f / x to Color.Black, (l + c * 1.01f) / x to Color.Black, (l + c * 1.34f) / x to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }
        Art(Frame.art(s.cover), Modifier.offset(left.dp, top.dp).size(cover.dp), RoundedCornerShape(0.dp), px = 640)
        // the plateau, under the cover over its mirror
        val card = RoundedCornerShape(20.dp)
        Column(Modifier.offset(left.dp, (top + cover + gap).dp).width(cover.dp).height(plateau.dp).background(Color(0xFF0C0C10).copy(alpha = 0.46f), card).border(1.dp, white.copy(alpha = 0.12f), card)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(s.title, ts(18f, white, FontWeight.Bold, -0.01f, 1.25f))
                    T("${s.artist} · ${s.album}", ts(13f, soft, line = 1.3f), Modifier.padding(top = 1.dp))
                }
                IconBtn(BIcon.HEART_FILL, white, size = 17)
                IconBtn(BIcon.MORE, white, size = 17)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T(time((s.ms * 0.36f).toLong()), ts(11.5f, soft), Modifier.width(30.dp))
                Slider(0.36f, white, white.copy(alpha = 0.24f), Modifier.weight(1f).padding(horizontal = 6.dp))
                T(time(s.ms), ts(11.5f, soft).copy(textAlign = TextAlign.End), Modifier.width(30.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                GlyphBtn(Glyph.SHUFFLE, soft, size = 19, box = 40)
                GlyphBtn(Glyph.PREV, white, Modifier.padding(horizontal = 6.dp), size = 25, box = 40)
                GlyphBtn(Glyph.PAUSE, Color.Black, size = 20, bg = white, box = 42)
                GlyphBtn(Glyph.NEXT, white, Modifier.padding(horizontal = 6.dp), size = 25, box = 40)
                GlyphBtn(Glyph.REPEAT, white, size = 19, box = 40)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T("FLAC 24/48", ts(11f, soft, FontWeight.SemiBold), Modifier.border(1.dp, white.copy(alpha = 0.34f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                Spacer(Modifier.weight(1f))
                // (the lyrics are open: its button is lit)
                GlyphBtn(Glyph.LYRICS, white, size = 19, bg = white.copy(alpha = 0.18f))
                GlyphBtn(Glyph.LIST, white, Modifier.padding(start = 2.dp), size = 19)
                Row(Modifier.padding(horizontal = 4.dp).height(Frame.CONTROL.dp).background(white.copy(alpha = 0.14f), SquircleShape).padding(start = 9.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.DEVICE_PC, white, Modifier.size(18.dp))
                    T("이 PC", ts(13f, white, FontWeight.SemiBold), Modifier.padding(start = 6.dp, end = 3.dp))
                    Chev(soft, up = true)
                }
                GlyphBtn(Glyph.VOLUME, white, size = 19)
                Slider(0.7f, white, white.copy(alpha = 0.24f), Modifier.width(if (cover >= 420f) 84.dp else 56.dp))
            }
        }
        val lx = left + cover + (w * 0.06f).coerceAtLeast(48f)
        Column(Modifier.offset(lx.dp, Frame.TOP.dp).width((w - lx - 56f).dp).height(room.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.09f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }.padding(top = (room * 0.10f).dp)) {
            for ((i, l) in Frame.lyrics.withIndex()) {
                val on = i == Frame.LINE_NOW
                T(l.first, ts(27f, white.copy(alpha = if (on) 1f else 0.42f), FontWeight.Bold, -0.01f, 1.3f), Modifier.padding(top = 20.dp), lines = 2)
                T(l.second, ts(15f, white.copy(alpha = if (on) 0.80f else 0.34f), FontWeight.Medium), Modifier.padding(top = 3.dp), lines = 2)
            }
        }
        Row(Modifier.fillMaxWidth().height(Frame.TOP.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.padding(start = 12.dp).height(Frame.CONTROL.dp).background(white.copy(alpha = 0.16f), SquircleShape).padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Chev(white, box = 14)
                T("닫기", ts(13.5f, white, FontWeight.SemiBold), Modifier.padding(start = 6.dp))
                T("Esc", ts(11f, white.copy(alpha = 0.7f), FontWeight.Medium), Modifier.padding(start = 8.dp).background(white.copy(alpha = 0.14f), RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
            }
            Spacer(Modifier.weight(1f))
            WinButtons(white)
        }
    }
}
