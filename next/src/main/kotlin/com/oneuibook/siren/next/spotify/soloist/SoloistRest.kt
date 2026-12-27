package com.oneuibook.siren.next.spotify.soloist

/**
 * When Soloist is not needed on this phone, so that it does not run for nothing ([SpotifySoloist.rest],
 * docs/SOLOIST_PHONE_SIREN_PLAN.md 3.4): [after] ms without a sound of this phone's Spotify player and without Siren on the
 * screen, and when Siren itself is about to sleep. It is needed again as Siren comes on the screen or a song is asked for here.
 * [clock] goes on while the phone sleeps. On the window's thread.
 */
class SoloistRest(private val soloist: SpotifySoloist, private val clock: () -> Long, private val later: (ms: Long, () -> Unit) -> Unit, private val after: Long = AFTER_MS) {
    private var shown = false
    private var sounds = false
    /** When it was needed last, unless it is now. */
    private var last = clock()
    private var turn = 0

    // (the app may have started for something else: a widget, the watch)
    init { soloist.rest(true) }

    private val needed get() = shown || sounds

    fun screen(on: Boolean) { if (on) up(); shown = on; count() }

    /** This phone's Spotify player sounds, whichever of the two it is. */
    fun sound(on: Boolean) { if (on == sounds) return; if (on) soloist.rest(false); sounds = on; count() }

    /** A song is about to be asked for here. */
    fun wake() { up(); count() }

    /** Siren is about to sleep, or to end. */
    fun sleep() { if (!needed) { turn++; soloist.rest(true) } }

    private fun up() {
        // (Android may have frozen Siren and Soloist with it, this timer too: what Spotify thinks of that one is not known)
        if (!needed && clock() - last > after) soloist.rest(true)
        last = clock()
        soloist.rest(false)
    }

    private fun count() {
        last = clock()
        val mine = ++turn
        if (!needed) later(after) { if (mine == turn) soloist.rest(true) }
    }

    private companion object { const val AFTER_MS = 10 * 60_000L }
}
