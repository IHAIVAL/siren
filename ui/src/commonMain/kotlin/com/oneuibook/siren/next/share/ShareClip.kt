package com.oneuibook.siren.next.share

import android.graphics.RectF
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipOrder
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlin.math.ceil
import kotlin.math.max

/**
 * The clip a shared song moves with (docs/SHARE_CLIP_PLAN.md; user 12-25 "곡 공유할때 캔버스내 움직이는 커버로 영상 만들기"): the
 * very one the player shows with it, whichever song it is.
 */
internal object ShareClip {
    /** [t]'s clip, by the player's own order and settings; null: none. Blocking: it may have to be fetched. */
    fun of(app: SirenApp, t: Track): Clip? {
        val mine = app.myMotion.clipFor(t)
        val photo = app.myMotion.what(t)?.second == MyMotionStore.Kind.PHOTO
        return pick(t.id, mine, photo, Looks.motionFirst, { app.canvas.once(t) }, { app.motion.once(t) })
    }

    /**
     * [mine] or, if there is none, the first there is of [canvas] and [apple], as [CanvasLook.lists] and [ClipOrder] have
     * them; a [photo] of the user's in the cover's place has no clip over it. The ⋮ "Canvas 잠시 끄기" is the player's alone.
     */
    fun pick(id: TrackId, mine: Clip?, photo: Boolean, appleFirst: Boolean, canvas: () -> Clip?, apple: () -> Clip?,
             lists: (Map<TrackId, Clip>, Map<TrackId, Clip>, Map<TrackId, Clip>) -> Triple<Map<TrackId, Clip>, Map<TrackId, Clip>, Map<TrackId, Clip>> =
                 { c, a, m -> CanvasLook.lists(c, a, m, off = false) }): Clip? {
        fun shown(c: Clip?, a: Clip?): Clip? {
            fun one(x: Clip?) = if (x == null) emptyMap() else mapOf(id to x)
            val (cs, ms, own) = lists(one(c), one(a), one(mine))
            return ClipOrder.shown(cs, ms, own, appleFirst, phoneSide = false, hide = if (photo) setOf(id) else emptySet())[id]?.takeIf { !it.stillOnly }
        }
        if (mine != null || photo) return shown(null, null)
        // (the second one is looked for only where the first has none)
        return if (appleFirst) shown(null, apple()) ?: shown(canvas(), null) else shown(canvas(), null) ?: shown(null, apple())
    }

    /** Where all of [c]'s file lies on a picture whose clip stands [at]: any black bands of its own above and below that place, under the picture. */
    fun whole(c: Clip, at: RectF): RectF {
        val k = at.height() / c.picH
        val top = at.top - (c.cut?.top ?: 0) * k
        return RectF(at.left, top, at.right, top + c.h * k)
    }
}

/**
 * How long a clip's film is (docs/SHARE_CLIP_PLAN.md 4): the clip whole, over and over until there are [LEAST] s of it (so it
 * goes on without a seam where it is played in a loop), and cut at [MOST] s; at most 30 pictures a second. From its [count]
 * pictures, shown from [firstUs] to [lastUs]. [forUs]: for as long as what else is in the film takes (its sound, its lines), 0: nothing does.
 */
internal class ClipTimes(firstUs: Long, lastUs: Long, count: Int, forUs: Long = 0) {
    private val gapUs = if (count > 1) (lastUs - firstUs).toDouble() / (count - 1) else 1e6 / 30
    /** One round of the clip. */
    val roundUs = ((lastUs - firstUs) + gapUs).toLong().coerceAtLeast(1)
    /** (A little short of [LEAST] is not worth another round.) */
    val rounds = if (forUs > 0) ceil(forUs.toDouble() / roundUs).toInt().coerceIn(1, 3_000) else ceil((LEAST - 0.1) * 1e6 / roundUs).toInt().coerceIn(1, 60)
    val endUs = minOf(roundUs * rounds, if (forUs > 0) forUs else (MOST * 1e6).toLong())
    /** Every how many-th picture is taken. */
    val step = max(1, ceil(1e6 / gapUs / 33).toInt())
    val fps = Math.round(1e6 / gapUs / step).toInt().coerceIn(1, 33)

    companion object {
        const val LEAST = 8.0
        const val MOST = 20.0
    }
}
