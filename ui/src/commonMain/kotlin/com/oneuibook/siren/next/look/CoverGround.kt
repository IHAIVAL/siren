package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.settings.Ground
import java.lang.ref.WeakReference
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The playing song's cover as the window's ground (docs/PC_FOUNDATION_PLAN.md 4.3), on the PC and, where it is picked
 * ([Ground.PICTURE]), on the phone: blurred behind everything, and softer still through the panes that lie on it (the PC's
 * menu, play bar and sheets). Nothing is blurred while the window is drawn: a cover's pictures are made once
 * ([CoverGround.of]), small, whatever the window's size and theme, with everything that lies on them already in them, so that
 * the window draws one picture where it drew one colour. Only the blur and a colour laid over a picture are each system's own
 * ([GroundPixels]); how thick the veil over a cover is, so that the letters on it are read, is decided here for both.
 */

/** What a part of the window shows of the ground: itself; through the menu's pane or the play bar's; through a sheet. */
internal enum class Through { NOTHING, PANE, SHEET }

/** One cover as each [Through] for either theme: squares of [CoverGround.SIDE] px, none of them clear anywhere. */
internal class CoverGround private constructor(private val pictures: Map<Pair<Through, Boolean>, ImageBitmap>, private val spots: List<Int>) {
    fun picture(through: Through, dark: Boolean): ImageBitmap = pictures.getValue(through to dark)
    /** Of the same picture, though each song has its own copy of its album's. */
    fun same(other: CoverGround?) = other != null && other.spots == spots

    companion object {
        const val SIDE = 240
        /** How much larger than the window's longer side the cover is drawn: its own edges stay outside. */
        const val OVER = 1.2f
        /** The brightest a spot of the dark theme's ground and of what its panes show gets, the darkest one of the light theme's: the quieter letters keep 4.5 to 1. */
        internal const val BACK_MOST = 0.055
        internal const val PANE_MOST = 0.040
        internal const val LIGHT_LEAST = 0.52
        private const val BACK_SOFT = 0.0375f
        private const val PANE_SOFT = 0.083f
        /** How solid a sheet is over a cover: the second of the three that were drawn (12-25 14:14 KST "2안"). */
        const val SHEET = 0.72f

        /** [cover]'s pictures, as [seen] through what there is where they are drawn. */
        fun of(cover: Bitmap, seen: Collection<Through> = Through.entries): CoverGround = GroundPixels.from(cover) { from ->
            val all = HashMap<Pair<Through, Boolean>, ImageBitmap>()
            var spots = emptyList<Int>()
            for (dark in listOf(true, false)) {
                val look = Look(dark)
                val back = veiled(from.blurred(BACK_SOFT, if (dark) 1.2f else 1.35f), dark, if (dark) 0.40f else 0.30f, if (dark) BACK_MOST else LIGHT_LEAST)
                if (dark) spots = spots(back)
                all[Through.NOTHING to dark] = back.done()
                if (Through.SHEET !in seen && Through.PANE !in seen) continue
                val pane = veiled(from.blurred(PANE_SOFT, if (dark) 1.35f else 1.6f), dark, if (dark) 0.32f else 0.36f, if (dark) PANE_MOST else LIGHT_LEAST)
                all[Through.SHEET to dark] = pane.copy().under(look.card.copy(alpha = SHEET)).done()
                all[Through.PANE to dark] = pane.under(look.paneTint).done()
            }
            CoverGround(all, spots)
        }

        private fun spots(b: GroundPixels) = (0 until SIDE step 8).flatMap { x -> (0 until SIDE step 8).map { y -> b.colour(x, y) } }

        private fun light(c: Int, veil: Float, dark: Boolean): Double {
            fun ch(v: Int): Double { val x = v / 255.0 * (1 - veil) + if (dark) 0.0 else veil.toDouble(); return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
            return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
        }

        /** [b] under black (white in the light theme) as thick as its brightest (darkest) spot needs for [edge], and never thinner than [least]. */
        private fun veiled(b: GroundPixels, dark: Boolean, least: Float, edge: Double): GroundPixels {
            val worst = if (dark) spots(b).maxBy { light(it, 0f, true) } else spots(b).minBy { light(it, 0f, false) }
            var veil = least
            while (veil < 0.98f && if (dark) light(worst, veil, true) > edge else light(worst, veil, false) < edge) veil += 0.01f
            return b.under((if (dark) Color.Black else Color.White).copy(alpha = veil))
        }
    }
}

/**
 * What lies behind the whole window: a cover, or the theme's own colours where there is none. One goes over into the next; one that comes
 * while another is still coming waits for it, and of several that wait only the last is ever shown, so quick skipping neither jumps nor piles up.
 * [seen]: what it is seen through here. [keeps]: of how many covers it keeps the pictures, the playing song's among them.
 */
@Stable
internal class WindowGround(private val seen: Collection<Through> = Through.entries, private val keeps: Int = 1) {
    /** The window, px. */
    var room by mutableStateOf(IntSize.Zero)
    /** What is to be there. */
    var next by mutableStateOf<CoverGround?>(null)
    private var from by mutableStateOf<CoverGround?>(null)
    private var to by mutableStateOf<CoverGround?>(null)
    private val step = Animatable(1f)
    /** The panes that are always there, inside their corners: under them the ground is not drawn. */
    val hidden = mutableStateMapOf<Any, IntRect>()

    /** A cover is there, or still going. */
    val covered: Boolean get() = from != null || to != null
    /** What it has come to rest on; null too while one goes over into another. */
    val shown: CoverGround? get() = to.takeIf { from === to }
    /** One goes over into another now; read as it is drawn. */
    val going: Boolean get() = step.value < 1f
    /** The last covers whose pictures were made, the newest last. */
    private val made = ArrayList<Pair<WeakReference<Bitmap>, CoverGround>>()

    /** The ground of [cover], made beside the window's thread; the one there is where it is the same picture. [ahead]: nobody waits for it yet. */
    suspend fun of(cover: Bitmap, ahead: Boolean = false): CoverGround {
        made.firstOrNull { it.first.get() === cover }?.let { return it.second }
        val new = withContext(Dispatchers.Default) { if (ahead) Moving.givingWay { CoverGround.of(cover, seen) } else CoverGround.of(cover, seen) }
        val g = next?.takeIf { new.same(it) } ?: made.firstOrNull { new.same(it.second) }?.second ?: new
        made += WeakReference(cover) to g
        while (made.size > keeps) made.removeAt(0)
        return g
    }

    /** Brings [next] in, one after another, for as long as the window is there; [unseen]: at once, while nothing of it can be seen. */
    suspend fun follow(unseen: () -> Boolean = { false }) {
        // (a window that went away in the middle of one)
        step.snapTo(1f)
        from = to
        snapshotFlow { next }.collect { bring(it, unseen()) }
    }

    /** The playing song's [cover] is to be there. [coming]: there will be one, but it is not read yet. */
    suspend fun turnTo(cover: Bitmap?, coming: Boolean) {
        if (cover == null && coming) delay(LATE)
        next = cover?.let { of(it) }
    }

    private suspend fun bring(n: CoverGround?, atOnce: Boolean) {
        if (n === to) return
        if (atOnce) { to = n; from = n; return }
        step.snapTo(0f)
        to = n
        step.animateTo(1f, tween(MS))
        from = n
    }

    /** The window's part from [at] on, as it is seen [through] what lies there; [scale]: of a window drawn as much smaller. */
    fun DrawScope.fill(at: Offset, dark: Boolean, through: Through, scale: Float = 1f) {
        val a = from
        val b = to
        val t = step.value
        // (less than whole, the theme's colour is seen through the one and through the other as they change)
        val s = Ground.strength / Ground.FULL.toFloat()
        if (a == null || b == null || s < 1f) drawRect(plain(dark, through))
        fun one(g: CoverGround, alpha: Float) {
            val side = max(room.width, room.height) * scale * CoverGround.OVER
            drawImage(g.picture(through, dark), dstOffset = IntOffset(((room.width * scale - side) / 2f - at.x).roundToInt(), ((room.height * scale - side) / 2f - at.y).roundToInt()),
                dstSize = IntSize(side.roundToInt(), side.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Low)
        }
        if (a != null && t < 1f) one(a, if (b == null) s * (1f - t) else if (s < 1f) s * (1f - t) / (1f - s * t) else 1f)
        if (b != null) one(b, s * t)
    }

    companion object {
        /** How long one takes to go over into the next, ms. */
        const val MS = 450
        /** How long the last song's cover waits for the next one's, ms. */
        const val LATE = 1500L

        /** What is there without a cover. */
        fun plain(dark: Boolean, through: Through): Color = Look(dark).run { when (through) { Through.NOTHING -> bg; Through.PANE -> paneTint.compositeOver(bg); Through.SHEET -> card } }
    }
}

/** Keeps [ground] at the playing song's [cover] ([WindowGround.turnTo]). */
@Composable
internal fun GroundFollows(ground: WindowGround, cover: Bitmap?, coming: Boolean) {
    LaunchedEffect(ground, cover, coming) { ground.turnTo(cover, coming) }
    LaunchedEffect(ground) { ground.follow() }
}

/** What lies on the menu's pane and the play bar's, so that they stand out of the ground. */
internal val Look.paneTint: Color get() = Color.White.copy(alpha = if (dark) 0.055f else 0.42f)

/** This look over a cover: its quieter letters nearer to the full ones, its accent, which may be one of the cover's own colours, away from it by [much]. */
internal fun Look.overCover(much: Float): Look = copy(second = if (dark) Color(0xFFC6C6CC) else Color(0xFF47474C), accent = if (dark) lerp(accent, Color.White, much) else lerp(accent, Color.Black, much * 0.6f))
