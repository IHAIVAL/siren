package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.lyrics.LyricsCardLab
import com.oneuibook.siren.next.lyrics.LyricsCardLab.Row as Line

/**
 * MOCK ONLY (가사 공유 시안, 12-23): the screen where the lines of a lyrics card are chosen, laid out with the app's own
 * parts ([PickBox], [Chip], [SquircleShape], the pages' colours) round the card as [LyricsCardLab] draws it. Nothing here
 * can be touched: each picture is one [State]. Never merged.
 */
object LyricsShareLab {
    class State(val title: String, val artist: String, val cover: Bitmap, val sheet: MirrorCanvas.Sheet?, val rows: List<Line>,
                val picked: Set<Int>, val trans: Boolean, val size: LyricsCardLab.Size, val look: LyricsCardLab.Look, val top: Int,
                /** The three looks offered as chips (the "all three" answer); else the one look, nothing to choose. */
                val looks: Boolean = false)

    const val MAX = 5

    @Composable
    fun Screen(s: State) {
        val look = LocalLook.current
        val hasTrans = s.rows.any { it.trans != null }
        val card = remember(s) {
            val rows = s.rows.filterIndexed { i, _ -> i in s.picked }.map { if (s.trans) it else Line(it.text) }
            LyricsCardLab.render(s.look, s.size, s.title, s.artist, s.cover, s.sheet, rows).asImageBitmap()
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(look.bg)) {
            val tall = maxHeight
            if (maxWidth >= 600.dp) {
                // (two columns, half and half: the card on the left, what is chosen on the right)
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        TopBar(STATUS)
                        Preview(card, Modifier.weight(1f).fillMaxWidth().padding(start = 28.dp, end = 20.dp, top = 8.dp, bottom = 40.dp))
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        Column(Modifier.fillMaxSize().padding(top = STATUS + 8.dp)) {
                            Options(s, hasTrans)
                            Lines(s, Modifier.weight(1f))
                        }
                        Bar(s, Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = 18.dp))
                    }
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar(STATUS)
                        Preview(card, Modifier.fillMaxWidth().height(tall * 0.38f).padding(horizontal = 28.dp, vertical = 6.dp))
                        Options(s, hasTrans)
                        Lines(s, Modifier.weight(1f))
                    }
                    Bar(s, Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = 18.dp))
                }
            }
        }
    }

    /** Room the status bar takes (the pictures have no system bars of their own). */
    private val STATUS: Dp = 34.dp

    @Composable
    private fun TopBar(status: Dp) {
        val look = LocalLook.current
        Row(Modifier.fillMaxWidth().padding(top = status).height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(look.chip, SquircleShape), contentAlignment = Alignment.Center) {
                Icon(BIcon.CLOSE, look.text, Modifier.size(22.dp), size = 16f)
            }
            BasicText("가사 공유", Modifier.padding(start = 14.dp), style = Type.barTitle.copy(color = look.text))
        }
    }

    @Composable
    private fun Preview(card: androidx.compose.ui.graphics.ImageBitmap, modifier: Modifier) {
        val look = LocalLook.current
        Box(modifier, contentAlignment = Alignment.Center) {
            BoxWithConstraints(contentAlignment = Alignment.Center) {
                // (the card whole, as large as the room lets it be)
                val k = minOf(maxWidth.value / card.width, maxHeight.value / card.height)
                val shape = RoundedCornerShape(18.dp)
                Image(card, null, Modifier.size((card.width * k).dp, (card.height * k).dp).clip(shape).border(1.dp, look.coverRim, shape),
                    contentScale = ContentScale.FillBounds)
            }
        }
    }

    @Composable
    private fun Options(s: State, hasTrans: Boolean) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("카드", s.size == LyricsCardLab.Size.CARD) {}
            Chip("스토리", s.size == LyricsCardLab.Size.STORY) {}
            if (hasTrans) {
                Box(Modifier.weight(1f))
                Chip(if (s.trans) "✓  번역 포함" else "번역 포함", s.trans) {}
            }
        }
        if (s.looks) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("커버 화면", s.look == LyricsCardLab.Look.MIRROR) {}
            Chip("가사 화면", s.look == LyricsCardLab.Look.PAGE) {}
            Chip("유리 카드", s.look == LyricsCardLab.Look.GLASS) {}
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(LocalLook.current.separator))
    }

    @Composable
    private fun Lines(s: State, modifier: Modifier) {
        val look = LocalLook.current
        val full = s.picked.size >= MAX
        LazyColumn(modifier.fillMaxWidth(), state = rememberLazyListState(s.top), contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp)) {
            itemsIndexed(s.rows) { i, r ->
                val on = i in s.picked
                // (five chosen: the others cannot be added, and say so by going faint)
                val ink = if (on) look.text else look.text.copy(alpha = if (full) 0.32f else 0.62f)
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(end = 6.dp)) { PickBox(on, false) }
                    Column(Modifier.weight(1f)) {
                        BasicText(r.text, style = TextStyle(fontSize = 17.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = ink),
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (s.trans && r.trans != null) BasicText(r.trans, Modifier.padding(top = 2.dp),
                            style = TextStyle(fontSize = 13.5.sp, color = if (on) look.text2 else look.text2.copy(alpha = if (full) 0.5f else 0.8f)),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    /** As the song picker's bar ([PickBar]): what is chosen on the left, the accent pill that does it on the right. */
    @Composable
    private fun Bar(s: State, modifier: Modifier) {
        val look = LocalLook.current
        val n = s.picked.size
        Row(modifier.fillMaxWidth().height(64.dp).background(look.card, SquircleShape).border(0.8.dp, look.cardRim, SquircleShape)
            .padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                BasicText("${n}줄 선택", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1)
                BasicText(if (n >= MAX) "최대 ${MAX}줄까지 넣을 수 있어요" else "줄을 눌러 넣거나 빼세요", Modifier.padding(top = 2.dp),
                    style = TextStyle(fontSize = 12.5.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.height(42.dp).background(look.accent, SquircleShape).padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                BasicText("공유", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
            }
        }
    }
}
