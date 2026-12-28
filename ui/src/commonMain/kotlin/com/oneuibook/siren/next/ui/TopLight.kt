package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.AlbumWash
import com.oneuibook.siren.next.layout.Box
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.settings.Looks
import kotlin.math.roundToInt

/**
 * 3.8.1 (user 12-22, 폴드 울트라 split view: black status bar icons and a black ⋮ on a deep purple player): how light what
 * lies behind the status bar's icons and behind ⋮ is. The player is drawn once more, that spot alone and [ACROSS] dots
 * wide, by the same [Stage] that draws the screen (background, mirror, cover) with the clip's still over it, and its mean
 * light is taken. So the answer is of what is on the screen, not of the theme or of the cover file.
 */
class TopLight {
    /** What the player shows behind its content, dp in the content's own box. */
    data class Scene(
        val art: Art, val content: Box, val cover: Box, val phone: Boolean, val mirror: Float, val dark: Boolean,
        val pour: Float, val pourAt: Box,
        /** The cover's layer: its strength and its column (null: the whole content), and where it starts to melt out. */
        val coverAlpha: Float, val stage: Box?,
        /** The clip over the cover: its still and where the file and the seen picture lie; null: none shows. */
        val clip: Bitmap? = null, val clipFile: Box? = null, val clipPic: Box? = null, val glow: ((Canvas, RectF) -> Unit)? = null,
        val rests: PaneRests = PaneRests.NONE,
        /** How much of the user's look the cover stands in, how much of the content's top the status bar has, and the lyrics' line of the cover's foot ([StageNow.foot]). */
        val look: Float = 0f, val inset: Float = 0f, val foot: Float = 0f,
        /** What stands in the cover's place where that is wider than the cover ([CoverStage]'s edges). */
        val edges: Box? = null,
    ) {
        /** The same with the sheet all the way up: the cover [by] dp higher, the clip's picture with its top at the pane's. */
        fun raised(by: Float): Scene {
            val clipBy = maxOf(0f, clipPic?.t ?: 0f)
            return if (by <= 0f && clipBy == 0f) this
            else copy(cover = cover.offset(0f, -maxOf(0f, by)), edges = edges?.offset(0f, -maxOf(0f, by)), inset = inset - maxOf(0f, by), clipFile = clipFile?.offset(0f, -clipBy), clipPic = clipPic?.offset(0f, -clipBy))
        }

        /** The same places, to the nearest [STEP] dp: a movement's last crumbs are no new scene. */
        fun places(): List<Int> = listOfNotNull(content, cover, pourAt, stage, clipFile, edges).flatMap { listOf(it.l, it.t, it.r, it.b) }.map { (it / STEP).roundToInt() } +
            listOf(mirror, pour, coverAlpha, look).map { (it * 10f).roundToInt() } + (if (look > 0f) Looks.coverLook.ordinal else 0)
    }

    /** The status bar's strip, and ⋮'s dots: light, or null while not known. */
    var bar by mutableStateOf<Boolean?>(null)
        private set
    var more by mutableStateOf<Boolean?>(null)
        private set
    /** How light the lightest tenth behind the raised block is (0..1, linear; the queue / info sheet up), or null while not known. */
    var block by mutableStateOf<Float?>(null)
        private set
    /** Goes up when the stage's background is made, a moment after a new cover: look again. */
    var tick by mutableIntStateOf(0)
        private set
    private val stage = Stage { tick++ }
    /** The art last looked at. */
    private var seen: Art? = null
    private var seenClip: Bitmap? = null

    /** Whether [s] shows another picture than the last look, not the same one elsewhere. */
    fun newPicture(s: Scene): Boolean = seen !== s.art || seenClip !== s.clip

    fun look(s: Scene, barAt: Box, moreAt: Box, density: Float, blockAt: Box? = null, blockScene: Scene = s) {
        if (s.art.cover.isRecycled) return
        seen = s.art; seenClip = s.clip
        bar = isLight(mean(s, barAt, density))
        more = isLight(mean(s, moreAt, density))
        block = blockAt?.let { lights(blockScene, it, density).apply { sort() }.let { l -> l[(l.size * 9) / 10] }.toFloat() }
    }

    fun clear() { bar = null; more = null; block = null; seen = null; seenClip = null }

    private val pane = RectF()
    private val at = RectF()
    private val pourR = RectF()
    private val edgeR = RectF()
    private val clipR = RectF()
    private val pic = Paint(Paint.FILTER_BITMAP_FLAG)

    private fun RectF.dp(b: Box, d: Float) = apply { set(b.l * d, b.t * d, b.r * d, b.b * d) }

    /** The mean light (0..1, linear) of [spot] (dp in the content's box) as the player draws it. */
    fun mean(s: Scene, spot: Box, density: Float): Float = lights(s, spot, density).average().toFloat()

    /** The light of each dot of [spot], [ACROSS] of them a row. */
    private fun lights(s: Scene, spot: Box, density: Float): DoubleArray {
        val d = density
        val k = ACROSS / (spot.w.coerceAtLeast(1f) * d)
        val h = (spot.h * d * k).roundToInt().coerceIn(2, ACROSS)
        val b = Bitmap.createBitmap(ACROSS, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(0xFF000000.toInt())
        c.scale(k, h / (spot.h.coerceAtLeast(1f) * d))
        c.translate(-spot.l * d, -spot.t * d)
        pane.set(0f, 0f, s.content.w * d, s.content.h * d)
        val p = pourR.dp(s.pourAt, d)
        stage.rests = s.rests.px(d)
        stage.drawBack(c, s.art.cover, pane, d, dark = s.dark)
        if (s.coverAlpha > 0.004f) {
            val layer = if (s.coverAlpha < 0.999f) c.saveLayerAlpha(pane, (255f * s.coverAlpha).roundToInt()) else c.save()
            s.stage?.let { c.clipRect(it.l * d, it.t * d, it.r * d, it.b * d) }
            stage.look(if (s.look > 0f) Looks.coverLook else CoverLook.FULL, s.look, foot = s.foot)
            stage.draw(c, s.art.cover, s.art.sheet, pane, at.dp(s.cover, d), d, s.inset * d, s.phone, mirrorK = s.mirror, dark = s.dark, pour = s.pour, pourAt = p, edges = s.edges?.let { edgeR.dp(it, d) }, pourMoves = true, wide = s.art.wide)
            if (s.clip != null && s.clipFile != null && s.clipPic != null && !s.clip.isRecycled) {
                s.glow?.invoke(c, pane)
                c.clipRect(clipR.dp(s.clipPic, d))
                c.drawBitmap(s.clip, null, clipR.dp(s.clipFile, d), pic)
            }
            c.restoreToCount(layer)
        }
        val px = IntArray(ACROSS * h)
        b.getPixels(px, 0, ACROSS, 0, 0, ACROSS, h)
        b.recycle()
        return DoubleArray(px.size) { AlbumWash.lum(px[it]) }
    }

    companion object {
        private const val ACROSS = 32
        private const val STEP = 4f
        /** The same picture moved: looked at again once it has stood this many frames. */
        const val SETTLE_FRAMES = 5
        /** Above this white has less than 3:1 on it (1.05 / 0.35), so the ink is dark. */
        const val LIGHT = 0.3f
        fun isLight(mean: Float): Boolean = mean > LIGHT
    }
}
