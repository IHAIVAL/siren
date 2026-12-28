package com.oneuibook.siren.next.browse

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.hypot
import kotlin.math.pow

/**
 * The page wash in the playing cover's colours behind Home and Explore and the pages opened from Explore (old AlbumTint;
 * user 12-01/12-02: "그라데이션 전체 화면으로 적용", "삼성뮤직 원본만큼 과감하게"). Fixed to the screen, not scrolled: the main
 * colour cast over all of it, then three wide glows (main from the top left, second from the bottom right, the most vivid
 * from the right side), each gone exactly at its radius. Light theme lifts them to pastels, dark theme deepens them, so the
 * page's text reads. The user picks whether it is there and how strong ([com.oneuibook.siren.next.settings.Ground]).
 */
object AlbumWash {
    const val ALPHA_DARK = 0.85f
    const val ALPHA_LIGHT = 0.90f
    const val BASE_DARK = 0.55f
    const val BASE_LIGHT = 0.50f
    const val FADE_MS = 1200
    const val MIN_LUM_LIGHT = 0.55
    const val MAX_LUM_DARK = 0.08
    private const val STOPS = 8

    /** A cover colour as the page wash: its hue, clear but not loud; a grey stays grey. */
    fun page(col: Int, dark: Boolean): Int {
        val h = FloatArray(3)
        android.graphics.Color.colorToHSV(col, h)
        val grey = h[1] < 0.12f
        if (!dark) {
            if (!grey) h[1] = (h[1] * 1.1f).coerceIn(0.38f, 0.62f)
            h[2] = 0.97f
            var v = android.graphics.Color.HSVToColor(h)
            while (lum(v) < MIN_LUM_LIGHT && h[1] > 0.05f) { h[1] -= 0.03f; v = android.graphics.Color.HSVToColor(h) }
            return v
        }
        if (!grey) h[1] = h[1].coerceIn(0.55f, 0.85f)
        h[2] = 0.60f
        var v = android.graphics.Color.HSVToColor(h)
        while (lum(v) > MAX_LUM_DARK && h[2] > 0.05f) { h[2] -= 0.02f; v = android.graphics.Color.HSVToColor(h) }
        return v
    }

    fun lum(c: Int): Double {
        fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }

    /** Three wash colours from the cover's (main, second, vivid); two given: the third is their blend; none: no wash. */
    fun three(cols: List<Int>, dark: Boolean): List<Color> {
        if (cols.isEmpty()) return List(3) { Color.Transparent }
        val a = cols[0]; val b = cols.getOrElse(1) { a }
        val c = cols.getOrElse(2) { mix(a, b) }
        return listOf(a, b, c).map { Color(page(it, dark)) }
    }

    private fun mix(a: Int, b: Int): Int {
        fun ch(s: Int) = (((a shr s) and 255) + ((b shr s) and 255)) / 2 shl s
        return ch(24) or ch(16) or ch(8) or ch(0)
    }

    /** (1 − t²)² from the middle to nothing at the radius: no slope at the edge, no ring. */
    internal fun glow(color: Color, a: Float, center: Offset, r: Float): Brush {
        val stops = Array(STOPS + 1) { i ->
            val u = i / STOPS.toFloat(); val q = 1f - u * u
            u to color.copy(alpha = color.alpha * a * q * q)
        }
        return Brush.radialGradient(*stops, center = center, radius = maxOf(1f, r))
    }

    /** What [albumWash] looks like at ([x], [y]) of a page [w] by [h] px on [bg], its glows still. */
    fun at(cols: List<Color>, dark: Boolean, bg: Color, x: Float, y: Float, w: Float, h: Float): Color {
        val first = cols.firstOrNull { it.alpha > 0f } ?: return bg
        val diag = hypot(w, h); val a = if (dark) ALPHA_DARK else ALPHA_LIGHT
        fun Color.on(under: Color, strong: Float) = copy(alpha = alpha * strong).compositeOver(under)
        fun Color.lit(under: Color, strong: Float, cx: Float, cy: Float, r: Float): Color {
            val u = hypot(x - cx, y - cy) / r
            return if (u >= 1f) under else on(under, strong * (1f - u * u) * (1f - u * u))
        }
        val cast = first.on(bg, if (dark) BASE_DARK else BASE_LIGHT)
        return cols[2].lit(cols[1].lit(cols[0].lit(cast, a, w * 0.10f, 0f, diag * 0.95f), a, w * 0.95f, h, diag * 0.90f), a * 0.75f, w, h * 0.42f, diag * 0.55f)
    }
}

/**
 * The wash's three colours as they are now. Read as a page is drawn, never as it is composed: a new song's or cover's
 * colours come in over [AlbumWash.FADE_MS], and each of those steps used to compose every page anew (the user's frame
 * record 12-24: over half of the frames slow just after an album opened).
 */
@Stable
class Wash(private val now: () -> List<Color>) {
    val colours: List<Color> get() = now()
    /** Whether there is any to be seen. */
    val seen: Boolean get() = colours.any { it.alpha > 0f }
}

/** The wash of the pages under it (null: no wash on these pages). */
val LocalWash = staticCompositionLocalOf<Wash?> { null }

/** [w] for a page: under another one it keeps the colours it had, drawing none of the steps nobody sees, and has the new ones once it is made ready for the way back. */
@Composable
internal fun rememberPageWash(w: Wash): Wash {
    val life = LocalPageLife.current ?: return w
    return remember(w, life) {
        var had: List<Color>? = null
        Wash { had?.takeIf { !life.drawn } ?: w.colours.also { had = it } }
    }
}

/** Home's glow breath, how bright its glows are now ([WashBreath]); null: the glows hold still (every other page). */
val LocalWashBreath = staticCompositionLocalOf<(() -> Float)?> { null }

/**
 * Home's glow breath (2.5.1 A-1): [WashBreath] played while [active] (home showing, the wash on, the pages not under the
 * full player), read back by the wash as it draws. It runs on the frame clock, which stops while the app is out of sight,
 * and writes a new value only when the glows would draw visibly differently ([WashBreath.worthDrawing]), at most every
 * [WashBreath.TICK_MS]; paused, it holds where it was and goes on from there. With the system's animations off it is still.
 */
@Composable
fun rememberWashBreath(active: () -> Boolean): () -> Float {
    val on = rememberAnimationsOn()
    val level = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val now by androidx.compose.runtime.rememberUpdatedState(active)
    if (on) androidx.compose.runtime.LaunchedEffect(Unit) {
        var played = 0L
        androidx.compose.runtime.snapshotFlow { now() }.collectLatest { go ->
            if (!go) return@collectLatest
            var last = androidx.compose.runtime.withFrameMillis { it }
            while (true) {
                val t = androidx.compose.runtime.withFrameMillis { it }
                played += (t - last).coerceIn(0L, WashBreath.MAX_GAP_MS)
                last = t
                val next = WashBreath.at(played)
                if (WashBreath.worthDrawing(level.floatValue, next)) { level.floatValue = next; Composed.breaths++ }
                kotlinx.coroutines.delay(WashBreath.TICK_MS)
            }
        }
    }
    return androidx.compose.runtime.remember(level) { { level.floatValue } }
}

/**
 * The wash of a page with a cover of its own (an album, a playlist, an artist), in that cover's colours, whichever tab
 * it was opened from (0.0.7 feedback 9, "앨범커버 글로우 실종"; new against 0.20.0, which washed only Home, Explore and
 * the pages opened from Explore, in the playing song's colours). Off with the wash setting.
 */
@Composable
fun PageWash(url: String?, on: Boolean, content: @Composable () -> Unit) {
    val dark = LocalLook.current.dark
    // (ARTIST_PAGE_PLAN K3) the colours kept for this picture lay the wash on the first frame; the picture read changes
    // them quietly when they differ
    val kept = com.oneuibook.siren.next.keep.ColourKeep.of(androidx.compose.ui.platform.LocalContext.current)
    var cols by androidx.compose.runtime.remember(url) { androidx.compose.runtime.mutableStateOf(url?.let { kept.get(it)?.toList() } ?: emptyList()) }
    val life = LocalPageLife.current
    androidx.compose.runtime.DisposableEffect(url, on) {
        var live = true
        if (url != null && on) Images.load(url, 160) { b ->
            if (live && b != null) {
                val c = com.oneuibook.siren.next.art.CoverPalette.corners(b.asAndroidBitmap()).take(3)
                // (docs/ALBUM_STUTTER_PLAN.md S4: they go over once the page stands, not while it grows out of its tile)
                if (c != cols) life.land(soon = false) { if (live) cols = c }
                kept.put(url, c.toIntArray())
            }
        }
        onDispose { live = false }
    }
    val w = rememberWash(cols, dark)
    androidx.compose.runtime.CompositionLocalProvider(LocalWash provides if (on) w else null) { content() }
}

/** [cols] crossfaded over [AlbumWash.FADE_MS] when the song changes. [strong]: how much of them is seen, 0–1. */
@Composable
fun rememberWash(cols: List<Int>, dark: Boolean, strong: () -> Float = { 1f }): Wash {
    val target = AlbumWash.three(cols, dark)
    val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val steps = target.mapIndexed { i, c -> animateColorAsState(c, tween(AlbumWash.FADE_MS, easing = ease), label = "wash$i") }
    val goal by rememberUpdatedState(target)
    return remember {
        Wash {
            val now = steps.map { it.value }
            // (the frame record: the page's background is drawn anew with every step of this)
            if (now != goal) com.oneuibook.siren.next.ci.FrameStats.mark("page.wash")
            val s = strong()
            if (s >= 1f) now else now.map { it.copy(alpha = it.alpha * s) }
        }
    }
}

fun Modifier.albumWash(wash: Wash?, dark: Boolean, breath: (() -> Float)? = null, width: (Float) -> Float = { it }): Modifier = if (wash == null) this else drawBehind {
    val cols = wash.colours
    // ([width]: the page's width the glows are laid out for, px, of its own; the split's opening narrows it on the way)
    val w = width(size.width); val h = size.height
    val first = cols.firstOrNull { it.alpha > 0f } ?: return@drawBehind
    drawRect(first.copy(alpha = (if (dark) AlbumWash.BASE_DARK else AlbumWash.BASE_LIGHT) * first.alpha))
    val diag = hypot(w, h)
    // ([breath], 2.5.1 A-1: home's three glows, not the colour cast under them, brighten and dim slowly; read here, as the
    // page is drawn, so the breath redraws the wash and recomposes nothing)
    val a = (if (dark) AlbumWash.ALPHA_DARK else AlbumWash.ALPHA_LIGHT) * (breath?.invoke() ?: 1f)
    drawRect(AlbumWash.glow(cols[0], a, Offset(w * 0.10f, 0f), diag * 0.95f))
    drawRect(AlbumWash.glow(cols[1], a, Offset(w * 0.95f, h), diag * 0.90f))
    drawRect(AlbumWash.glow(cols[2], a * 0.75f, Offset(w, h * 0.42f), diag * 0.55f))
}

/** The theme's colour, [from], still over a page's own that has come only now, and how much of it ([rememberVeil]). */
internal class Veil(val from: Color, val alpha: () -> Float)

internal val LocalVeil = staticCompositionLocalOf<Veil?> { null }

/** How long a cover's colour takes to come over a page that opened without it. */
private const val VEIL_MS = 400

/**
 * For a page in its cover's colour ([there]: it is known): where the page opened before the colour was known, it doesn't
 * change in one frame as it comes, the theme's [from] goes off it. Only read as the page is drawn. null: known at once.
 */
@Composable
internal fun rememberVeil(there: Boolean, from: Color): Veil? {
    val atOnce = remember { there }
    if (atOnce) return null
    val a = animateFloatAsState(if (there) 0f else 1f, tween(VEIL_MS), label = "veil")
    return remember(from) { Veil(from) { a.value } }
}

/** [veil] over a page's ground. */
internal fun Modifier.veiled(veil: Veil?): Modifier = if (veil == null) this else drawBehind { veil.alpha().let { if (it > 0f) drawRect(veil.from, alpha = it) } }

/** A cover's foot into the page's colour ([AlbumHead.melt]), under [veil] as the page is. */
internal fun Modifier.melts(look: Look, veil: Veil?): Modifier = background(AlbumHead.melt(look.bg)).then(
    if (veil == null) Modifier else Modifier.drawBehind { veil.alpha().let { if (it > 0f) drawRect(AlbumHead.melt(veil.from), alpha = it) } })
