package com.oneuibook.siren.next.desktop

/**
 * How loud Soloist is in Windows' mixer: the fades' level, and over it the app's own (the PC's volume, the sleep timer), as
 * the web player's page keeps them (resources/spotify.html). [out] gets each new level; [later] runs a step after some ms on
 * a thread of its own, which nothing on the screen holds up.
 */
class SoloistLevel(private val out: (Float) -> Unit, private val clock: () -> Long, private val later: (Long, () -> Unit) -> Unit) {
    private var vol = 1f
    private var mul = 1f
    private var fade = 0

    private fun apply() = out((vol * mul).coerceIn(0f, 1f))

    /** The level over the fades. */
    @Synchronized fun over(k: Float) { mul = k; apply() }

    /** The fades' level at once; a fade on its way ends where it is. */
    @Synchronized fun set(to: Float) { fade++; vol = to; apply() }

    /** Said again: a program that has begun anew has the level Windows remembers. */
    @Synchronized fun again() = apply()

    /** From where it is to [to]; [over] at its end, with false when something else took its place. */
    fun fade(to: Float, ms: Int, over: (Boolean) -> Unit = {}) {
        val (id, from) = synchronized(this) { ++fade to vol }
        val began = clock()
        fun step() {
            val k = ((clock() - began).toFloat() / ms.coerceAtLeast(1)).coerceIn(0f, 1f)
            val mine = synchronized(this) {
                (id == fade).also { if (it) { vol = from + (to - from) * (k * k * (3 - 2 * k)); apply() } }
            }
            if (!mine) over(false) else if (k < 1f) later(STEP_MS, ::step) else over(true)
        }
        step()
    }

    private companion object { const val STEP_MS = 16L }
}
