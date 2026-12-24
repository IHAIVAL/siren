package com.oneuibook.siren.next.ci

/** The phone's frame-time notes (next/.../ci/FrameStats.kt): the shared drawing calls them, the PC keeps none. */
object FrameStats {
    @JvmStatic fun begin(name: String): Long = 0
    @JvmStatic fun end(name: String, start: Long) {}
    @JvmStatic fun between(from: Long, to: Long): List<LongArray> = emptyList()
    @JvmStatic fun page(name: String?) {}
    @JvmStatic fun seeked() {}
    @JvmStatic fun moveBegan(name: String): Long = 0
    @JvmStatic fun moveEnded(id: Long) {}
    @JvmStatic fun moveTouched(name: String) {}
    @JvmStatic fun mark(name: String) {}
    @JvmStatic fun moveStarted(id: Long, start: Long, waited: Long? = null, pages: Int = -1, made: Int = -1, way: (Long) -> Float) {}
}
