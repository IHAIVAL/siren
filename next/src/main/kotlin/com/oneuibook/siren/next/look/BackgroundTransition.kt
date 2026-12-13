package com.oneuibook.siren.next.look

import android.animation.ValueAnimator

/**
 * MusicBackgroundEffect: the change from one song's background to the next.
 *
 * Each new song takes a request id ([begin]); its state is put on screen ([show]) only if no newer song was asked for
 * since, so with A → B → C → D in quick succession only D's background ends up on screen, whatever order the work
 * finishes in. Until the new state is there the old one stays as it is; then the old one cross-fades to the new one
 * over [durationMs] (400 ms by default). A new song arriving mid-fade starts its fade from what is on screen.
 */
class BackgroundTransition(private val onFrame: Runnable) {
    @JvmField var durationMs = DEFAULT_MS

    var current: BackgroundState? = null
        private set
    var previous: BackgroundState? = null
        private set
    /** 0 = [previous] only, 1 = [current] only. */
    var progress = 1f
        private set

    @Volatile private var latest = 0L
    private var anim: ValueAnimator? = null

    /** A new song is asked for: its request id. */
    fun begin(): Long = ++latest

    /** [id] is still the newest request. */
    fun isLatest(id: Long): Boolean = id == latest

    /** Puts [state] on screen if [id] is still the newest request; false (and nothing changes) when it is stale. */
    fun show(state: BackgroundState, id: Long, animate: Boolean = true): Boolean {
        if (!isLatest(id)) return false
        val cur = current
        if (cur != null && cur.key == state.key) { current = state; onFrame.run(); return true }
        anim?.cancel()
        // mid-fade: the one showing most stays as the old one
        previous = if (cur == null) null else if (progress < 0.5f && previous != null) previous else cur
        current = state
        if (!animate || previous == null || durationMs <= 0) {
            progress = 1f
            previous = null
            onFrame.run()
            return true
        }
        progress = 0f
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = Ui.STANDARD
            addUpdateListener {
                progress = it.animatedValue as Float
                if (progress >= 1f) previous = null
                onFrame.run()
            }
            start()
        }
        onFrame.run()
        return true
    }

    /** Ends a fade at once (tests, a view leaving the screen). */
    fun finish() { anim?.end(); progress = 1f; previous = null }

    /** Nothing shown (no song). */
    fun clear() { anim?.cancel(); latest++; current = null; previous = null; progress = 1f; onFrame.run() }

    companion object {
        const val DEFAULT_MS = 400L
    }
}
