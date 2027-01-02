package com.oneuibook.siren.next.ci

/**
 * The phone's frame-time notes (next/.../ci/FrameStats.kt), as the shared screens call them. On the PC the movements go to the
 * record the window keeps ([keeper]: desktop/.../meter/FrameMeter.kt; none in tests); the single parts of a drawing are not timed.
 */
object FrameStats {
    interface Keeper {
        /** A movement called [name] begins; the number it is ended by. */
        fun began(name: String): Long
        fun ended(id: Long)
        /** One goes on that nobody ends. */
        fun touched(name: String)
        /** What is on the screen from now on; null: nothing that moves by itself. */
        fun page(name: String?)
    }

    @JvmField @Volatile var keeper: Keeper? = null

    @JvmStatic fun begin(name: String): Long = 0
    @JvmStatic fun end(name: String, start: Long) {}
    @JvmStatic fun between(from: Long, to: Long): List<LongArray> = emptyList()
    @JvmStatic fun page(name: String?) { keeper?.page(name) }
    @JvmStatic fun seeked() {}
    @JvmStatic fun coverPicture(live: Boolean) {}
    @JvmStatic fun moveBegan(name: String): Long = keeper?.began(name) ?: 0
    /** (the phone's alone: a song's change, a menu) */
    @JvmStatic fun besideBegan(name: String): Long = 0
    @JvmStatic fun moveEnded(id: Long) { if (id != 0L) keeper?.ended(id) }
    @JvmStatic fun moveTouched(name: String) { keeper?.touched(name) }
    @JvmStatic fun moveAsked() {}
    @JvmStatic fun moveNoted(id: Long, note: String) {}
    @JvmStatic fun moveLeft(name: String, note: String) {}
    @JvmStatic fun mark(name: String) {}
    @JvmStatic fun moveStarted(id: Long, start: Long, waited: Long? = null, pages: Int = -1, made: Int = -1, limit: Long = Long.MAX_VALUE, way: (Long) -> Float) {}
}
