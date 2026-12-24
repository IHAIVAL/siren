package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Grey stand-ins while a page loads (BitChord study 12-12, user "ㄱㄱ"): each is laid out with the real row's or tile's own
 * paddings, picture size and text styles, so the page is as tall as it will be and nothing moves when the content comes.
 * Replaces the page spinners. The light sweep (1.4 s) is read only in draw, so it never recomposes; with the system's
 * animations off it stands still.
 */
object Skeleton {
    /** The sweep's place, 0 … 1, shared by every bone of one skeleton; null: still. */
    internal val LocalSweep = compositionLocalOf<State<Float>?> { null }

    const val SWEEP_MS = 1400
    const val TAG = "skeleton"

    private val TITLE = floatArrayOf(0.62f, 0.48f, 0.71f, 0.55f, 0.66f)
    private val SUB = floatArrayOf(0.38f, 0.30f, 0.44f, 0.34f, 0.27f)

    /** One skeleton: its bones sweep together. */
    @Composable
    private fun Sweep(content: @Composable () -> Unit) {
        val sweep = if (rememberAnimationsOn()) rememberInfiniteTransition(label = "skeleton")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing), RepeatMode.Restart), label = "sweep") else null
        CompositionLocalProvider(LocalSweep provides sweep) { content() }
    }

    /** Song rows as [TrackRow] lays them (picture or number, title, artists). */
    @Composable
    fun TrackRows(count: Int, numbered: Boolean = false) = Sweep {
        Column(Modifier.fillMaxWidth().testTag(TAG)) { repeat(count) { i -> TrackRowBone(i, numbered) } }
    }

    /** Song rows as a PC's table lays them ([TableNames]' columns stay empty). */
    @Composable
    fun TableRows(count: Int, side: Dp, covers: Boolean = true) = Sweep {
        Column(Modifier.fillMaxWidth().testTag(TAG).padding(horizontal = side)) {
            repeat(count) { i ->
                Row(Modifier.fillMaxWidth().height(TrackTable.ROW_DP.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) { Line(TextStyle(fontSize = 13.sp), Modifier.width(10.dp)) }
                    if (covers) Box(Modifier.padding(start = 6.dp).size(34.dp).bone(RoundedCornerShape(7.dp)))
                    Column(Modifier.weight(1f).padding(start = if (covers) 12.dp else 6.dp)) {
                        Line(TextStyle(fontSize = 14.sp), Modifier.fillMaxWidth(TITLE[i % TITLE.size] * 0.6f))
                        if (covers) Line(TextStyle(fontSize = 12.sp), Modifier.padding(top = 1.dp).fillMaxWidth(SUB[i % SUB.size] * 0.6f))
                    }
                    Line(TextStyle(fontSize = 13.sp), Modifier.padding(end = 34.dp).width(28.dp))
                }
            }
        }
    }

    /** Song rows in the library's card ([TrackCard]). */
    @Composable
    fun TrackCard(count: Int) = Sweep {
        val look = LocalLook.current
        Column(Modifier.fillMaxWidth().testTag(TAG).padding(horizontal = 16.dp).background(look.card, RoundedCornerShape(26.dp))) {
            repeat(count) { i -> TrackRowBone(i, false) }
        }
    }

    /** An album's songs as [AlbumHead.Song] lays them (number, title, ⋮, the line under). */
    @Composable
    fun AlbumRows(count: Int, wide: Boolean) = Sweep {
        Column(Modifier.fillMaxWidth().testTag(TAG)) {
            repeat(count) { i ->
                Row(Modifier.fillMaxWidth().padding(start = if (wide) 28.dp else 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterStart) { Line(TextStyle(fontSize = 16.sp), Modifier.width(14.dp)) }
                    Box(Modifier.weight(if (wide) 0.55f else 1f).padding(end = 8.dp)) {
                        Line(TextStyle(fontSize = 17.sp), Modifier.fillMaxWidth(TITLE[i % TITLE.size]))
                    }
                    if (wide) Box(Modifier.weight(0.45f).padding(end = 12.dp)) { Line(TextStyle(fontSize = 16.sp), Modifier.fillMaxWidth(SUB[i % SUB.size])) }
                    // (the row's ⋮ sets its height)
                    Spacer(Modifier.size(40.dp))
                }
                AlbumHead.Line(Modifier.padding(start = if (wide) 62.dp else 50.dp, end = if (wide) 28.dp else 16.dp))
            }
        }
    }

    /** Playlists, albums or artists as [EntityRow] lays them. */
    @Composable
    fun EntityRows(count: Int, round: Boolean = false) = Sweep {
        Column(Modifier.fillMaxWidth().testTag(TAG)) {
            repeat(count) { i ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(58.dp).bone(if (round) CircleShape else RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 6.dp)) {
                        Line(TextStyle(fontSize = 16.sp), Modifier.fillMaxWidth(TITLE[i % TITLE.size]))
                        Line(TextStyle(fontSize = 13.sp), Modifier.padding(top = 3.dp).fillMaxWidth(SUB[i % SUB.size]))
                    }
                    Spacer(Modifier.size(18.dp))
                }
            }
        }
    }

    /** Home's recently-played tiles, laid by the tiles' own grid. */
    @Composable
    fun RecentTiles(count: Int) = Sweep {
        Box(Modifier.testTag(TAG)) {
            RecentTilesLayout(count, { it }) { i, h ->
                Row(Modifier.fillMaxSize().bone(RoundedCornerShape(10.dp)), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(h))
                    Line(TextStyle(fontSize = 13.sp), Modifier.padding(start = 8.dp).fillMaxWidth(TITLE[i % TITLE.size]), deeper = true)
                }
            }
        }
    }

    /** Releases as [ReleaseCard] lays them (cover, title, year), a rail's worth from the page's margin. */
    @Composable
    fun ReleaseRail(size: androidx.compose.ui.unit.Dp, count: Int = 4) = Sweep {
        Row(Modifier.fillMaxWidth().testTag(TAG).padding(horizontal = PAGE_MARGIN.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            repeat(count) { i ->
                Column(Modifier.width(size)) {
                    Box(Modifier.size(size).bone(RoundedCornerShape(20.dp)))
                    Line(Type.cardTitle, Modifier.padding(top = 8.dp).fillMaxWidth(TITLE[i % TITLE.size]))
                    Line(Type.cardSub, Modifier.padding(top = 2.dp).width(32.dp))
                }
            }
        }
    }

    /** The search page's top result while typing, as its larger row lays it. */
    @Composable
    fun TopRow() = Sweep {
        Row(Modifier.fillMaxWidth().testTag(TAG).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(RowArt.BIG).bone(CircleShape))
            Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
                Line(RowArt.title(true), Modifier.fillMaxWidth(SUB[0]))
                Line(Type.rowSub, Modifier.padding(top = 3.5.dp).fillMaxWidth(SUB[4]))
            }
        }
    }

    /** The search page's top result card, as [SearchParts.TopCard] lays it. */
    @Composable
    fun TopCard(modifier: Modifier) = Sweep {
        val look = LocalLook.current
        Column(modifier.testTag(TAG).background(look.card, RoundedCornerShape(26.dp)).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(96.dp).bone(CircleShape))
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Line(TextStyle(fontSize = 27.sp), Modifier.fillMaxWidth(TITLE[0]))
                    Line(Type.rowSub, Modifier.padding(top = 6.dp).fillMaxWidth(SUB[1]))
                }
            }
            Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(46.dp).bone(SquircleShape))
        }
    }

    @Composable
    private fun TrackRowBone(i: Int, numbered: Boolean) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (numbered) Box(Modifier.size(28.dp, 46.dp), contentAlignment = Alignment.Center) { Line(TextStyle(fontSize = 14.sp), Modifier.width(12.dp)) }
            else Box(Modifier.size(46.dp).bone(RoundedCornerShape(13.dp)))
            Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
                Line(Type.rowTitle, Modifier.fillMaxWidth(TITLE[i % TITLE.size]))
                Line(Type.rowSub, Modifier.padding(top = 3.5.dp).fillMaxWidth(SUB[i % SUB.size]))
            }
        }
    }

    /**
     * A line of text's stand-in: as tall as a line of [style] (an invisible line sets it), a rounded bar of the letters'
     * height in it. [deeper]: on a grey tile, a shade darker.
     */
    @Composable
    private fun Line(style: TextStyle, modifier: Modifier, deeper: Boolean = false) {
        val look = LocalLook.current
        val sweep = LocalSweep.current
        val base = if (deeper) look.text.copy(alpha = 0.08f) else look.chip
        Box(modifier.drawWithCache {
            val h = style.fontSize.toPx() * 0.72f
            val r = CornerRadius(h / 2f)
            onDrawBehind {
                val top = (size.height - h) / 2f
                drawRoundRect(base, Offset(0f, top), Size(size.width, h), r)
                sweep?.let { s -> drawRoundRect(shine(s.value, size.width, look.dark), Offset(0f, top), Size(size.width, h), r) }
            }
        }) { BasicText("Ag", style = style.copy(color = Color.Transparent), maxLines = 1) }
    }

    /** A picture's or tile's stand-in in [shape]. */
    @Composable
    private fun Modifier.bone(shape: Shape): Modifier {
        val look = LocalLook.current
        val sweep = LocalSweep.current
        return this.drawWithCache {
            val o = shape.createOutline(size, layoutDirection, this)
            onDrawBehind {
                drawOutline(o, look.chip)
                sweep?.let { s -> drawOutline(o, shine(s.value, size.width, look.dark)) }
            }
        }
    }

    /** The sweep's light band at [k] (0 … 1) across a [w] px bone: from off its left to off its right. */
    internal fun shine(k: Float, w: Float, dark: Boolean): Brush {
        val band = maxOf(w * 0.6f, 120f)
        val x = -band + (w + band * 2f) * k
        val lit = if (dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.45f)
        return Brush.horizontalGradient(0f to Color.Transparent, 0.5f to lit, 1f to Color.Transparent, startX = x - band / 2f, endX = x + band / 2f)
    }
}
