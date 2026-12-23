package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPageHead
import com.oneuibook.siren.next.browse.LocalWash
import com.oneuibook.siren.next.browse.PageWash
import com.oneuibook.siren.next.browse.albumWash
import com.oneuibook.siren.next.browse.pageStart
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuHost

/**
 * Pictures only (docs/PC_REBUILD_PLAN.md): the pages the plan asks for, drawn once with the app's own colours, type, covers and
 * icons so the user can see them before they are built. Nothing here is the app's code; the built pages take their texts from the
 * string files and their sizes from the plan.
 */
internal class ProtoSong(val title: String, val artist: String, val album: String, val image: String, val added: String, val ms: Long, val liked: Boolean)

internal object Proto {
    var songs: List<ProtoSong> = emptyList()
    var title = ""
    var cover: String? = null
    /** The row the mouse is on, the rows picked, the row that plays. */
    var hover by mutableIntStateOf(-1)
    var picked by mutableStateOf(setOf<Int>())
    var playing by mutableIntStateOf(-1)
    /** Rows at a finger's height (the handheld's screen), or a mouse's. */
    var touch by mutableStateOf(false)
    /** The app's own menus, for the menu a right click opens. */
    var menus: MenuHost? = null
}

/** Windows' own title bar, in the colour the plan asks Windows for (W1); [ink] is its text. */
@Composable
internal fun WinTitleBar(bg: Color, ink: Color, mark: Color) = Row(Modifier.fillMaxWidth().height(TITLE_BAR.dp).background(bg), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.padding(start = 10.dp).size(16.dp).background(mark, RoundedCornerShape(5.dp)))
    BasicText("Siren", Modifier.padding(start = 8.dp).weight(1f), style = TextStyle(fontSize = 12.sp, color = ink))
    for (k in 0..2) Canvas(Modifier.width(46.dp).fillMaxHeight()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = 5.dp.toPx()
        val w = 1.dp.toPx()
        when (k) {
            0 -> drawLine(ink, Offset(c.x - r, c.y), Offset(c.x + r, c.y), w)
            1 -> drawRoundRect(ink, Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()), style = Stroke(w))
            else -> { drawLine(ink, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), w); drawLine(ink, Offset(c.x + r, c.y - r), Offset(c.x - r, c.y + r), w) }
        }
    }
}

internal const val TITLE_BAR = 32

/** The mouse's arrow at [x], [y] dp. */
@Composable
internal fun Pointer(x: Float, y: Float) = Canvas(Modifier.offset(x.dp, y.dp).size(14.dp, 21.dp)) {
    val u = size.width / 12f
    val p = Path().apply {
        moveTo(0f, 0f); lineTo(0f, 16.5f * u); lineTo(3.8f * u, 12.8f * u); lineTo(6.6f * u, 18.6f * u)
        lineTo(8.9f * u, 17.5f * u); lineTo(6.2f * u, 11.9f * u); lineTo(11.4f * u, 11.9f * u); close()
    }
    drawPath(p, Color.White)
    drawPath(p, Color.Black, style = Stroke(1.1f * u, cap = StrokeCap.Round))
}

@Composable
private fun Pill(icon: BIcon, label: String, bg: Color, ink: Color) = Row(Modifier.height(38.dp).background(bg, RoundedCornerShape(19.dp)).padding(start = 14.dp, end = 18.dp),
    verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, ink, Modifier.size(16.dp))
    BasicText(label, Modifier.padding(start = 7.dp), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink))
}

@Composable
private fun Round(icon: BIcon, ink: Color) = Box(Modifier.padding(start = 6.dp).size(38.dp), contentAlignment = Alignment.Center) { Icon(icon, ink, Modifier.size(20.dp)) }

private fun time(ms: Long): String = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

/** A playlist's page for a window: the cover and its buttons in one row, the songs as a table. */
@Composable
internal fun ProtoPlaylist(padding: PaddingValues) = PageWash(Proto.cover, true) { PlaylistIn(padding) }

/** (the page keeps its wash in the cover's colours, as the app's own playlist page has it) */
@Composable
private fun PlaylistIn(padding: PaddingValues) = BoxWithConstraints(Modifier.fillMaxSize().background(LocalLook.current.bg).albumWash(LocalWash.current, LocalLook.current.dark).pageStart(LocalPageHead.current)
    .padding(top = LocalPageHead.current.room + padding.calculateTopPadding() + 6.dp)) {
    val look = LocalLook.current
    Proto.menus = LocalMenus.current
    val w = maxWidth.value
    val big = w >= 900f
    val side = if (big) 32.dp else 20.dp
    val album = w >= 600f
    val added = w >= 860f
    val rowH = if (Proto.touch) 56.dp else 46.dp
    val faint = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = look.text2)
    Column(Modifier.fillMaxSize().padding(horizontal = side)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
            Art(Proto.cover, Modifier.size(if (big) 208.dp else 132.dp), RoundedCornerShape(14.dp), px = 640, rim = true)
            Column(Modifier.padding(start = 20.dp).weight(1f)) {
                BasicText("플레이리스트", style = faint)
                BasicText(Proto.title, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = if (big) 44.sp else 28.sp, fontWeight = FontWeight.Bold, color = look.text,
                    letterSpacing = (-0.02).em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText("맨하탄 · ${Proto.songs.size}곡 · ${Proto.songs.sumOf { it.ms } / 3600000}시간 ${Proto.songs.sumOf { it.ms } / 60000 % 60}분", Modifier.padding(top = 4.dp),
                    style = Type.caption.copy(color = look.text2))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(BIcon.PLAY_SMALL, "재생", look.accent, Color.White)
                    Spacer(Modifier.width(8.dp))
                    Pill(BIcon.SHUFFLE, "셔플", look.chip, look.text)
                    Round(BIcon.HEART, look.text2)
                    Round(BIcon.MORE, look.text2)
                    Spacer(Modifier.weight(1f))
                    if (w >= 520f) Row(Modifier.width(if (big) 240.dp else 168.dp).height(34.dp).background(look.chip, RoundedCornerShape(17.dp)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(BIcon.SEARCH, look.text2, Modifier.size(15.dp))
                        BasicText("목록에서 찾기", Modifier.padding(start = 7.dp).weight(1f), style = TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 1)
                        if (big) BasicText("Ctrl F", style = TextStyle(fontSize = 11.sp, color = look.text3))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("#", Modifier.width(32.dp), style = faint.copy(textAlign = TextAlign.Center))
            BasicText("제목", Modifier.padding(start = 6.dp).weight(1.5f), style = faint)
            if (album) BasicText("앨범", Modifier.weight(1f), style = faint)
            if (added) BasicText("추가한 날", Modifier.width(96.dp), style = faint)
            Spacer(Modifier.width(28.dp))
            Box(Modifier.width(44.dp), contentAlignment = Alignment.CenterEnd) { Icon(BIcon.CLOCK, look.text2, Modifier.size(14.dp)) }
            Spacer(Modifier.width(32.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(look.separator))
        Spacer(Modifier.height(4.dp))
        Proto.songs.forEachIndexed { i, s ->
            val hov = i == Proto.hover
            val sel = i in Proto.picked
            val now = i == Proto.playing
            val bg = when { sel -> look.accent.copy(alpha = if (look.dark) 0.24f else 0.13f); hov -> look.pressed.copy(alpha = look.pressed.alpha * 0.55f); else -> Color.Transparent }
            Row(Modifier.fillMaxWidth().height(rowH).background(bg, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                    when {
                        hov -> Icon(BIcon.PLAY_SMALL, look.text, Modifier.size(15.dp))
                        now -> Row(Modifier.height(13.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                            for (h in listOf(13, 7, 10)) Box(Modifier.width(3.dp).height(h.dp).background(look.accent, RoundedCornerShape(1.dp)))
                        }
                        else -> BasicText("${i + 1}", style = TextStyle(fontSize = 13.sp, color = look.text2))
                    }
                }
                Art(s.image, Modifier.padding(start = 6.dp).size(if (Proto.touch) 42.dp else 34.dp), RoundedCornerShape(7.dp), px = 96)
                Column(Modifier.padding(start = 12.dp, end = 12.dp).weight(1.5f)) {
                    BasicText(s.title, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (now) look.accent else look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(s.artist, style = TextStyle(fontSize = 12.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (album) BasicText(s.album, Modifier.weight(1f).padding(end = 12.dp), style = TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (added) BasicText(s.added, Modifier.width(96.dp), style = TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 1)
                Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { if (s.liked) Icon(BIcon.CHECK, look.accent, Modifier.size(15.dp)) }
                BasicText(time(s.ms), Modifier.width(44.dp), style = TextStyle(fontSize = 13.sp, color = look.text2, textAlign = TextAlign.End))
                Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterEnd) { if (hov || sel) Icon(BIcon.MORE, look.text2, Modifier.size(18.dp)) }
            }
        }
    }
    // (the scroll bar a mouse gets: thin, wider under the pointer)
    Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 3.dp).width(6.dp).height(maxHeight * 0.34f).background(look.text3, RoundedCornerShape(3.dp)))
}

private class Cat(val icon: BIcon, val name: String, val group: String? = null)

@Composable
private fun Switch(on: Boolean, look: Look) = Box(Modifier.size(40.dp, 23.dp).background(if (on) look.accent else look.chip, RoundedCornerShape(12.dp)),
    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
    Box(Modifier.padding(horizontal = 2.5.dp).size(18.dp).background(Color.White, CircleShape))
}

@Composable
private fun Drop(text: String, look: Look) = Row(Modifier.height(32.dp).background(look.chip, RoundedCornerShape(10.dp)).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    BasicText(text, style = TextStyle(fontSize = 13.sp, color = look.text))
    Icon(BIcon.CHEVRON, look.text2, Modifier.padding(start = 6.dp).size(14.dp).rotate(90f))
}

@Composable
private fun Slide(at: Float, value: String, look: Look) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(180.dp).height(18.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(look.chip, RoundedCornerShape(2.dp)))
        Box(Modifier.width(180.dp * at).height(4.dp).background(look.accent, RoundedCornerShape(2.dp)))
        Box(Modifier.offset(x = 180.dp * at - 8.dp).size(16.dp).background(Color.White, CircleShape).border(1.dp, look.cardRim, CircleShape))
    }
    BasicText(value, Modifier.width(44.dp), style = TextStyle(fontSize = 13.sp, color = look.text2, textAlign = TextAlign.End))
}

@Composable
private fun SetRow(name: String, note: String?, look: Look, last: Boolean = false, end: @Composable () -> Unit) = Column {
    Row(Modifier.fillMaxWidth().height(if (note == null) 48.dp else 58.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            BasicText(name, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) BasicText(note, style = TextStyle(fontSize = 12.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
    if (!last) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(look.separator))
}

@Composable
private fun SetGroup(title: String, look: Look, content: @Composable () -> Unit) = Column(Modifier.padding(bottom = 18.dp)) {
    BasicText(title, Modifier.padding(start = 4.dp, bottom = 7.dp), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
    Column(Modifier.fillMaxWidth().background(look.card, RoundedCornerShape(16.dp)).border(0.7.dp, look.cardRim, RoundedCornerShape(16.dp))) { content() }
}

/** The settings as a window has them: what there is at the left, one of them at the right, no wider than it reads well. */
@Composable
internal fun ProtoSettings(padding: PaddingValues) = BoxWithConstraints(Modifier.fillMaxSize().background(LocalLook.current.bg).pageStart(LocalPageHead.current)
    .padding(top = LocalPageHead.current.room + padding.calculateTopPadding() + 6.dp)) {
    val look = LocalLook.current
    val two = maxWidth.value >= 700f
    val cats = listOf(Cat(BIcon.STORAGE, "음악 폴더", "계정"), Cat(BIcon.SPOTIFY, "Spotify 계정"), Cat(BIcon.NOTE, "YouTube Music 계정"), Cat(BIcon.GLOBE, "음악 서버"),
        Cat(BIcon.APPEARANCE, "테마와 색", "화면 꾸미기"), Cat(BIcon.CONTENT, "홈·탐색 화면"), Cat(BIcon.PLAY, "플레이어 화면"), Cat(BIcon.ALBUM, "커버와 영상"),
        Cat(BIcon.PLAY_SMALL, "재생", "재생과 소리"), Cat(BIcon.WAVE, "소리"), Cat(BIcon.LYRICS, "가사"),
        Cat(BIcon.KEY, "단축키", "앱"), Cat(BIcon.DOWNLOAD, "백업과 복원"), Cat(BIcon.INFO, "정보"))
    Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp)) {
        if (two) Column(Modifier.width(232.dp).fillMaxHeight().padding(end = 16.dp)) {
            BasicText("설정", Modifier.padding(start = 6.dp, top = 2.dp, bottom = 10.dp), style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = look.text))
            Row(Modifier.fillMaxWidth().height(34.dp).background(look.chip, RoundedCornerShape(17.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.SEARCH, look.text2, Modifier.size(15.dp))
                BasicText("설정에서 찾기", Modifier.padding(start = 7.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
            }
            for (c in cats) {
                if (c.group != null) BasicText(c.group, Modifier.padding(start = 8.dp, top = 12.dp, bottom = 3.dp), style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = look.text3))
                val on = c.name == "재생"
                Row(Modifier.fillMaxWidth().height(34.dp).background(if (on) look.accent.copy(alpha = if (look.dark) 0.24f else 0.13f) else Color.Transparent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(c.icon, if (on) look.accent else look.text2, Modifier.size(17.dp))
                    BasicText(c.name, Modifier.padding(start = 10.dp), style = TextStyle(fontSize = 13.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = look.text), maxLines = 1)
                }
            }
        }
        Column(Modifier.weight(1f).widthIn(max = 640.dp).padding(top = 2.dp)) {
            if (two) BasicText("재생", Modifier.padding(start = 4.dp, bottom = 12.dp), style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = look.text))
            else Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.BACK, look.text, Modifier.size(20.dp))
                BasicText("설정", Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
                Icon(BIcon.CHEVRON, look.text3, Modifier.padding(horizontal = 4.dp).size(12.dp))
                BasicText("재생", style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = look.text))
            }
            SetGroup("곡 사이", look) {
                SetRow("크로스페이드", "앞 곡이 끝나기 전에 다음 곡을 겹쳐 틉니다", look) { Slide(0.42f, "5초", look) }
                SetRow("끊김 없이 이어 재생", null, look) { Switch(true, look) }
                SetRow("음량 맞추기", "ReplayGain", look, last = true) { Drop("곡 기준", look) }
            }
            SetGroup("대기열", look) {
                SetRow("목록이 끝나면 비슷한 곡 이어 듣기", null, look) { Switch(true, look) }
                SetRow("재생할 수 없는 곡", "다른 소스에서 찾아 틉니다", look, last = true) { Drop("YouTube Music에서 찾기", look) }
            }
            SetGroup("이 PC", look) {
                SetRow("닫으면 트레이로", "창을 닫아도 음악이 이어집니다", look) { Switch(false, look) }
                SetRow("Windows를 켤 때 같이 열기", null, look, last = true) { Switch(false, look) }
            }
        }
    }
}

/** Where a page of the proposal goes: the settings' route "proto_<name>". */
@Composable
internal fun ProtoPage(page: String, padding: PaddingValues) = when (page) {
    "proto_playlist" -> ProtoPlaylist(padding)
    "proto_settings" -> ProtoSettings(padding)
    else -> Unit
}
