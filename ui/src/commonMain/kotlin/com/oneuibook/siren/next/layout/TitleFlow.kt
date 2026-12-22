package com.oneuibook.siren.next.layout

/**
 * A title too long for its row on the plateau flows (user 12-13 "제목 길때 스크롤이 없네": 'CRAZY NOISY BIZARRE …' cut on
 * the 폴드 울트라's split player): it rests at its start for [HOLD_MS], moves left at [SPEED] dp a second until its next
 * copy, [GAP] dp behind its end, stands at the start, and rests again. A title that fits never moves. The row's ends fade
 * over [FADE] dp where the title runs out of it.
 */
object TitleFlow {
    const val HOLD_MS = 2000L
    const val SPEED = 32f
    const val GAP = 48f
    const val FADE = 14f
    /** Tests: the time since the title came, held (ms); -1: the clock. */
    @Volatile var testMs = -1L

    /** A title [textW] dp wide in a row [rowW] dp wide. */
    fun flows(textW: Float, rowW: Float): Boolean = rowW > 0f && textW > rowW + 0.5f

    /** One pass: the rest and the way to the next copy (ms). */
    fun passMs(textW: Float): Long = HOLD_MS + ((textW + GAP) / SPEED * 1000f).toLong()

    /** How far left of its start the title stands (dp), [ms] after it came. */
    fun shift(ms: Long, textW: Float, rowW: Float): Float {
        if (ms <= 0L || !flows(textW, rowW)) return 0f
        val inPass = ms % passMs(textW)
        return if (inPass <= HOLD_MS) 0f else minOf(textW + GAP, (inPass - HOLD_MS) / 1000f * SPEED)
    }
}
