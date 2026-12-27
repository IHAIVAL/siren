package com.oneuibook.siren.next

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.BlendMock
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon

// MOCK ONLY (tablet + PC blend pictures, 12-27): the PC's library column and play bar drawn for a finger. Never commit.

private class Keep(val name: String, val under: String, val cover: String?, val plays: Boolean = false, val round: Boolean = false)

private val LISTS = listOf(
    Keep("좋아요 표시한 곡", "플레이리스트 · 33곡", null),
    Keep("드라이브", "플레이리스트 · 맨하탄", "loom", plays = true),
    Keep("Workout 2026", "플레이리스트 · 맨하탄", "mania"),
    Keep("보카로 모음", "플레이리스트 · 맨하탄", "mp3"),
    Keep("새벽 감성", "플레이리스트 · 맨하탄", "datte"),
    Keep("Vaundy 전곡", "플레이리스트 · 맨하탄", "strobo"),
    Keep("비 오는 날", "플레이리스트 · 맨하탄", "plazma"),
    Keep("J-POP 2026", "플레이리스트 · 맨하탄", "tobu"),
    Keep("출근길", "플레이리스트 · 맨하탄", "stardust"),
    Keep("애니 OST", "플레이리스트 · 맨하탄", "jojo"),
    Keep("replica 통째로", "플레이리스트 · 맨하탄", "bokura"),
)

private fun url(name: String) = "https://example.invalid/c_$name.png"

@Composable
internal fun BoxScope.BlendParts(app: SirenApp, back: dev.chrisbanes.haze.HazeState, win: WindowSpec, spec: BlendMock.Spec, down: Boolean, open: () -> Unit) {
    val m = app.browse
    val s by app.store.state.collectAsState()
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val dark = m.app.dark(isSystemInDarkTheme()).also { theme.length }
    val look = Look(dark, m.app.accent(LocalContext.current, dark, accentKey, m.coverAccent))
    val glow = if (s.track != null) s.palette.glow.take(2) else null
    val bar = spec.bar && down
    CompositionLocalProvider(LocalLook provides look) {
        val shape = RoundedCornerShape(26.dp)
        val foot = if (bar) BlendMock.BAR_ROOM else maxOf(win.insets.bottom, 0f) + 10f
        Box(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = (win.insets.top + 8f).dp, bottom = foot.dp).width((spec.col - 16f).dp).fillMaxHeight()
            .frosted(back, shape, dark, wash = glow)) {
            if (spec.named) Named(look, spec, m.tab) else Rail(look, spec, m.tab)
        }
        if (bar) Box(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 10.dp).fillMaxWidth().height(74.dp).frosted(back, shape, dark, wash = glow).background((if (dark) Color(0xFF1B1210) else Color.White).copy(alpha = 0.72f), shape)) {
            PlayBar(look, s)
        }
        // today's small music bar, alone at the foot (the tabs are in the column)
        if (down && !spec.bar && s.track != null) Box(Modifier.align(Alignment.BottomEnd).padding(end = 70.dp, bottom = 18.dp).width(560.dp).height(66.dp)
            .frosted(back, RoundedCornerShape(22.dp), dark, wash = glow)) {
            Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Art(url("loom"), Modifier.size(50.dp), RoundedCornerShape(13.dp), px = 320)
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    BasicText(s.track?.title ?: "", style = ink(15f, look.text, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(s.track?.artist ?: "", Modifier.padding(top = 1.dp), style = ink(12.5f, look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val length = s.playback.durationMs.coerceAtLeast(1)
                BasicText("-" + clock(length - s.playback.positionMs.coerceIn(0, length)), Modifier.padding(end = 18.dp, top = 14.dp), style = ink(12f, look.text3))
                GlyphIcon(if (s.playback.playing) Glyph.PAUSE else Glyph.PLAY, look.text, Modifier.size(22.dp))
            }
        }
    }
}

private fun ink(size: Float, color: Color, weight: FontWeight = FontWeight.Normal) = TextStyle(fontSize = size.sp, color = color, fontWeight = weight)

@Composable
private fun Named(look: Look, spec: BlendMock.Spec, tab: Tab) = Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 12.dp)) {
    // the search field, where the PC has it over its page
    Row(Modifier.fillMaxWidth().height(46.dp).background(look.text.copy(alpha = if (look.dark) 0.10f else 0.06f), RoundedCornerShape(23.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(BIcon.SEARCH, look.text2, Modifier.size(22.dp), size = 18f)
        BasicText("검색", Modifier.padding(start = 10.dp), style = ink(15f, look.text2))
    }
    Spacer(Modifier.height(8.dp))
    Place(look, BIcon.HOME, "홈", spec.on == "home" && tab == Tab.HOME)
    Place(look, BIcon.EXPLORE, "탐색", spec.on == "explore")
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(44.dp).padding(start = 12.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("보관함", style = ink(16f, look.text, FontWeight.Bold))
        Spacer(Modifier.weight(1f))
        Icon(BIcon.PLUS, look.text2, Modifier.size(40.dp), size = 16f)
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Chip(look, "플레이리스트", true); Chip(look, "앨범", false); Chip(look, "아티스트", false)
    }
    for (k in LISTS) {
        val on = spec.on == k.name
        Box(Modifier.fillMaxWidth().height(58.dp).background(if (on) look.text.copy(alpha = if (look.dark) 0.10f else 0.06f) else Color.Transparent, RoundedCornerShape(16.dp))) {
            Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                KeepArt(look, k, 44)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    BasicText(k.name, style = ink(14.5f, if (k.plays) look.accent else look.text, if (on) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(k.under, Modifier.padding(top = 2.dp), style = ink(12.5f, look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (k.plays) Plays(look.accent)
            }
        }
    }
}

@Composable
private fun Rail(look: Look, spec: BlendMock.Spec, tab: Tab) = Column(Modifier.fillMaxSize().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spot(look, false) { Icon(BIcon.SEARCH, look.text, Modifier.size(24.dp), size = 20f) }
    Spot(look, spec.on == "home" && tab == Tab.HOME) { Icon(BIcon.HOME, if (it) look.accent else look.text, Modifier.size(24.dp), size = 20f) }
    Spot(look, spec.on == "explore") { Icon(BIcon.EXPLORE, if (it) look.accent else look.text, Modifier.size(24.dp), size = 20f) }
    Box(Modifier.padding(vertical = 8.dp).size(26.dp, 1.dp).background(look.text.copy(alpha = 0.16f)))
    for (k in LISTS) Box(Modifier.padding(vertical = 5.dp).size(46.dp), contentAlignment = Alignment.Center) {
        if (k.plays) Box(Modifier.size(46.dp).background(look.accent, RoundedCornerShape(13.dp)))
        KeepArt(look, k, if (k.plays) 41 else 44)
    }
}

@Composable
private fun Spot(look: Look, on: Boolean, lead: @Composable (Boolean) -> Unit) =
    Box(Modifier.padding(vertical = 2.dp).size(48.dp).background(if (on) look.accent.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { lead(on) }

@Composable
private fun Place(look: Look, icon: BIcon, name: String, on: Boolean) =
    Row(Modifier.fillMaxWidth().height(48.dp).background(if (on) look.accent.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(16.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, if (on) look.accent else look.text, Modifier.size(24.dp), size = 20f)
        BasicText(name, Modifier.padding(start = 14.dp), style = ink(15f, if (on) look.accent else look.text, if (on) FontWeight.SemiBold else FontWeight.Medium))
    }

@Composable
private fun Chip(look: Look, name: String, on: Boolean) =
    Box(Modifier.height(34.dp).background(if (on) look.text else look.text.copy(alpha = if (look.dark) 0.10f else 0.06f), RoundedCornerShape(17.dp)).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        BasicText(name, maxLines = 1, softWrap = false, style = ink(13f, if (on) (if (look.dark) Color(0xFF111114) else Color.White) else look.text, if (on) FontWeight.SemiBold else FontWeight.Medium))
    }

@Composable
private fun KeepArt(look: Look, k: Keep, size: Int) {
    val shape = RoundedCornerShape((size / 4).dp)
    if (k.cover == null) Box(Modifier.size(size.dp).background(Brush.linearGradient(listOf(look.accent, look.accent.copy(red = (look.accent.red * 0.7f), blue = (look.accent.blue + 0.25f).coerceAtMost(1f)))), shape), contentAlignment = Alignment.Center) {
        Icon(BIcon.HEART_FILL, Color.White, Modifier.size((size / 2).dp))
    } else Art(url(k.cover), Modifier.size(size.dp), if (k.round) CircleShape else shape, px = 160)
}

/** The sign of what plays (the PC's, three still bars). */
@Composable
private fun Plays(ink: Color) = Canvas(Modifier.padding(start = 8.dp).size(14.dp)) {
    val w = 2.8.dp.toPx()
    val gap = (size.width - 3 * w) / 2f
    floatArrayOf(0.55f, 0.95f, 0.72f).forEachIndexed { i, k -> drawRoundRect(ink, Offset(i * (w + gap), size.height * (1f - k)), Size(w, size.height * k), CornerRadius(w / 2f)) }
}

private fun clock(ms: Long): String { val s = ms / 1000; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }

/** The PC's play bar along the foot, its buttons a finger's size: the song, the buttons over the time, lyrics, queue, where it plays. */
@Composable
private fun PlayBar(look: Look, s: PlayerState) = Box(Modifier.fillMaxSize()) {
    val t = s.track
    val soft = look.text2
    Row(Modifier.align(Alignment.CenterStart).padding(start = 10.dp).width(400.dp), verticalAlignment = Alignment.CenterVertically) {
        Art("https://example.invalid/c_loom.png", Modifier.size(54.dp), RoundedCornerShape(14.dp), px = 320)
        Column(Modifier.padding(start = 14.dp).weight(1f, fill = false)) {
            BasicText(t?.title ?: "", style = ink(15.5f, look.text, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(t?.artist ?: "", Modifier.padding(top = 2.dp), style = ink(13f, soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(BIcon.HEART, look.text, Modifier.padding(start = 6.dp).size(44.dp), size = 20f)
    }
    Column(Modifier.align(Alignment.Center).width(520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.SHUFFLE, soft, Modifier.size(20.dp)) }
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.PREV, look.text, Modifier.size(26.dp)) }
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { GlyphIcon(if (s.playback.playing) Glyph.PAUSE else Glyph.PLAY, look.text, Modifier.size(30.dp)) }
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.NEXT, look.text, Modifier.size(26.dp)) }
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.REPEAT, soft, Modifier.size(20.dp)) }
        }
        val length = s.playback.durationMs.coerceAtLeast(1)
        val at = s.playback.positionMs.coerceIn(0, length)
        Row(Modifier.fillMaxWidth().padding(top = 0.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(clock(at), style = ink(11.5f, soft))
            Canvas(Modifier.weight(1f).padding(horizontal = 10.dp).height(14.dp)) {
                val y = size.height / 2f
                val k = at.toFloat() / length
                val h = 3.dp.toPx()
                drawRoundRect(look.text.copy(alpha = 0.22f), Offset(0f, y - h / 2f), Size(size.width, h), CornerRadius(h / 2f))
                drawRoundRect(look.accent, Offset(0f, y - h / 2f), Size(size.width * k, h), CornerRadius(h / 2f))
                drawCircle(look.accent, 5.dp.toPx(), Offset(size.width * k, y))
            }
            BasicText("-" + clock(length - at), style = ink(11.5f, soft))
        }
    }
    Row(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.LYRICS, look.text, Modifier.size(22.dp)) }
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.LIST, look.text, Modifier.size(22.dp)) }
        Row(Modifier.padding(start = 6.dp).height(40.dp).background(look.text.copy(alpha = if (look.dark) 0.10f else 0.06f), RoundedCornerShape(20.dp)).padding(start = 12.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.DEVICE_TABLET, look.text, Modifier.size(18.dp))
            BasicText("이 태블릿", Modifier.padding(start = 8.dp), style = ink(13.5f, look.text, FontWeight.Medium))
        }
        Box(Modifier.padding(start = 6.dp).size(44.dp), contentAlignment = Alignment.Center) { Icon(BIcon.CHEVRON, look.text, Modifier.size(22.dp), size = 16f) }
    }
}
