package com.oneuibook.siren.next.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * 2.8.0 (user 12-13 "앨범 전환 애니메이션 종류 추가", cards 02:39 KST "6종 모두 넣기" / "둘을 따로 설정"; plan
 * cover-transitions/COVER_TRANSITIONS_PLAN.md): how the stage changes when the song does without a slide. Every style acts
 * on the leaving face (its background, its cover and mirror, or its clip's last picture, as ONE offscreen layer, see
 * [Dissolve]) and on the new stage's layer as a whole: the cover never moves apart from its mirror.
 *
 * Two settings: the change that comes by itself (the song ended, another device, the queue, the notification) and the
 * player's ⏭ ⏮. A swipe always slides (CoverMoves). The numbers are starting values, to be tuned on the device.
 */
object ArtChange {
    enum class Style(val key: String, val ms: Int) {
        /** The buttons only: CoverMoves' slide where it can run, elsewhere the auto setting's style (as before 2.8.0). */
        SLIDE("slide", 0),
        /** 얼룩 번짐: the value-noise dissolve of b68 D1–D7. */
        BLOTCH("blotch", Dissolve.MS),
        /** 겹쳐 바뀜: the leaving face fades out. */
        FADE("fade", 600),
        /** 밀어내기: the leaving face goes out a width, the new stage comes in from a width away the other side. */
        PUSH("push", 320),
        /** 줌: the leaving face grows a little as it fades, the new stage settles from a little large (both ≥ 1). */
        ZOOM("zoom", 520),
        /** 원형 퍼짐: the new stage opens as a circle from the cover's middle. */
        IRIS("iris", 700),
        /** 쓸어 넘김: a soft upright edge sweeps across. */
        WIPE("wipe", 600),
        /** 없음: at once. */
        NONE("none", 0),
        /**
         * 랜덤 (user 12-13 "곡 전환 애니메이션 랜덤모드 추가(토글로 넣고 빼기)"): each change takes one style of the pool
         * ([POOL], each put in or taken out with a toggle; all in at first), never the same one twice running when the
         * pool has more. Resolved at the change by [resolve]: never run as itself.
         */
        RANDOM("random", 0);

        companion object {
            /** The style stored under [key]; one not known, or not offered in that setting, is [default]. */
            fun of(key: String?, default: Style, offered: List<Style> = entries): Style =
                entries.firstOrNull { it.key == key }?.takeIf { it in offered } ?: default
        }
    }

    /** The auto setting's choices (the button's slide is not one) and its default, the dissolve as before. */
    val AUTO = listOf(Style.BLOTCH, Style.FADE, Style.PUSH, Style.ZOOM, Style.IRIS, Style.WIPE, Style.RANDOM, Style.NONE)
    val AUTO_DEFAULT = Style.BLOTCH
    /** The buttons' choices: the slide, then the others but push (the slide is that move already). Default: the slide. */
    val BUTTON = listOf(Style.SLIDE, Style.BLOTCH, Style.FADE, Style.ZOOM, Style.IRIS, Style.WIPE, Style.RANDOM, Style.NONE)
    val BUTTON_DEFAULT = Style.SLIDE

    /** The styles random can take, each with its toggle (one pool for both settings); all of them in at first. */
    val POOL = listOf(Style.BLOTCH, Style.FADE, Style.PUSH, Style.ZOOM, Style.IRIS, Style.WIPE)

    /** The pool stored as its styles' keys ("blotch,fade"); null or nothing known: all of [POOL]. */
    fun poolOf(keys: String?): Set<Style> {
        val got = keys?.split(',')?.mapNotNull { k -> POOL.firstOrNull { it.key == k.trim() } }?.toSet().orEmpty()
        return got.ifEmpty { POOL.toSet() }
    }

    fun poolKeys(pool: Set<Style>): String = POOL.filter { it in pool }.joinToString(",") { it.key }

    /**
     * [pool] with [style] put in ([on]) or taken out; the last one stays in (random always has one to take).
     */
    fun toggled(pool: Set<Style>, style: Style, on: Boolean): Set<Style> {
        if (style !in POOL) return pool
        val next = if (on) pool + style else pool - style
        return next.ifEmpty { pool }
    }

    /**
     * The style a change runs: [style] itself, or for [Style.RANDOM] one of [pool] at random, not [last] (the one the
     * last random change took) when the pool holds another.
     */
    fun resolve(style: Style, pool: Set<Style>, last: Style?, rnd: kotlin.random.Random = kotlin.random.Random): Style {
        if (style != Style.RANDOM) return style
        val all = POOL.filter { it in pool }.ifEmpty { POOL }
        val fresh = all.filter { it != last }.ifEmpty { all }
        return fresh[rnd.nextInt(fresh.size)]
    }

    /** What the last random change took (so the next one takes another). */
    var lastRandom: Style? = null

    /** The low-power stand-in: a short cross-fade (b68 D3's [Dissolve.FADE_MS]). */
    const val LOW_MS = Dissolve.FADE_MS
    /** How much the leaving face grows and the new one starts large, [Style.ZOOM]. */
    const val ZOOM_BY = 0.08f
    /** The iris' soft ring, a share of its end radius; the wipe's soft band, a share of the stage's width. */
    const val IRIS_SOFT = 0.12f
    const val WIPE_SOFT = 0.18f
    /** A button press is the cause of the next change only for this long (the song may never come). */
    const val PRESS_KEEP_MS = 3000L

    /** What runs: the style and its length. */
    data class Run(val style: Style, val ms: Int)

    /**
     * The one low-spec rule (as b68 D3): saving power, or the dissolve where no runtime shader exists (Android 12 and
     * before) → a 400 ms cross-fade. [Style.NONE] stays none; [Style.SLIDE] is never run here.
     */
    fun effective(style: Style, api: Int, powerSave: Boolean): Run = when {
        style == Style.NONE || style == Style.SLIDE || style == Style.RANDOM -> Run(Style.NONE, 0)
        powerSave || (style == Style.BLOTCH && api < 33) -> Run(Style.FADE, LOW_MS)
        else -> Run(style, style.ms)
    }

    /**
     * Which style a change takes (plan §3): a press of ⏭ ⏮ with the buttons on the slide slides where it can
     * ([canSlide]) and takes the auto style where it cannot (lyrics or queue open, two columns), as before; with the
     * buttons on another style that style, everywhere; every other change the auto style. [Style.SLIDE] back = slide.
     */
    fun pick(auto: Style, button: Style, byButton: Boolean, canSlide: Boolean): Style = when {
        !byButton -> auto
        button == Style.SLIDE -> if (canSlide) Style.SLIDE else auto
        else -> button
    }

    /** The eased progress of [style] at its straight progress [t] (0..1, on the frame clock). */
    fun ease(style: Style, t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return when (style) {
            Style.PUSH -> CoverMoves.EMPHASIZED.transform(x)
            else -> Dissolve.curve(x)
        }
    }

    /** The leaving face's opacity (the masked styles wipe it with their mask instead and keep it whole). */
    fun leavingAlpha(style: Style, t: Float): Float = when (style) {
        Style.FADE, Style.ZOOM -> 1f - ease(style, t)
        Style.NONE, Style.SLIDE, Style.RANDOM -> 0f
        else -> 1f
    }

    /** The leaving face's scale about the cover's middle. */
    fun leavingScale(style: Style, t: Float): Float = if (style == Style.ZOOM) 1f + ZOOM_BY * ease(style, t) else 1f

    /** The new stage's scale about the cover's middle: from 1 + [ZOOM_BY] to 1, never under 1 (no gap at the edges). */
    fun stageScale(style: Style, t: Float): Float = if (style == Style.ZOOM) 1f + ZOOM_BY * (1f - ease(style, t)) else 1f

    /** The leaving face's shift, in stage widths: the next song ([dir] +1) sends it left, the previous right. */
    fun leavingDx(style: Style, t: Float, dir: Int): Float = if (style == Style.PUSH) -dirOf(dir) * ease(style, t) else 0f

    /** The new stage's shift, in stage widths: always exactly one width from the leaving face's. */
    fun stageDx(style: Style, t: Float, dir: Int): Float = if (style == Style.PUSH) dirOf(dir) * (1f - ease(style, t)) else 0f

    private fun dirOf(dir: Int) = if (dir < 0) -1f else 1f

    /**
     * The iris' inner edge, px from the cover's middle: inside it the new stage, outside edge + soft ring the leaving
     * face. [far]: the farthest corner of the stage from the middle. Below 0 at the start (nothing open), [far] at the end.
     */
    fun irisEdge(t: Float, far: Float): Float {
        val soft = IRIS_SOFT * far
        return -soft + ease(Style.IRIS, t) * (far + soft)
    }

    /** The leaving face's share at [d] px from the middle (the gradient's straight ramp over the soft ring). */
    fun irisAlpha(d: Float, t: Float, far: Float): Float {
        val soft = (IRIS_SOFT * far).coerceAtLeast(1e-3f)
        return ((d - irisEdge(t, far)) / soft).coerceIn(0f, 1f)
    }

    /**
     * The wipe's edge, in stage widths from the side the new song comes in from's far side: the leaving face stays where
     * x < edge, fades over the soft band, gone past edge + soft. 1 at the start (all leaving), -soft at the end.
     */
    fun wipeEdge(t: Float): Float = 1f - ease(Style.WIPE, t) * (1f + WIPE_SOFT)

    /** The leaving face's share at [x] (0..1 across the stage, left to right) for a change toward [dir]. */
    fun wipeAlpha(x: Float, t: Float, dir: Int): Float {
        val u = if (dir < 0) 1f - x else x
        return (1f - (u - wipeEdge(t)) / WIPE_SOFT).coerceIn(0f, 1f)
    }

    /**
     * The last ⏭ ⏮ press that did not slide (plan §6.4): the next song change, and that one only, is the button's, if it
     * comes within [PRESS_KEEP_MS]. A ⏮ that only starts the song again is not put down.
     */
    class Press {
        private var dir = 0
        private var at = 0L

        fun pressed(d: Int, now: Long) { dir = if (d < 0) -1 else 1; at = now }

        /** The press' way (+1 / −1) if one stands for this change, then forgotten; null when the change is not a press'. */
        fun take(now: Long): Int? {
            val d = dir
            dir = 0
            return if (d != 0 && now - at in 0..PRESS_KEEP_MS) d else null
        }
    }

    /**
     * The length of the change running now, read by the plateau's glow so its colours cross over in step with the
     * stage (plan §4); 0 when none runs (the glow keeps its own [PAL_BLEND_MS]).
     */
    var runningMs by mutableIntStateOf(0)

    /** The glow's blend time: the running change's, else its own. */
    fun blendMs(own: Int): Int = runningMs.takeIf { it > 0 } ?: own
}
