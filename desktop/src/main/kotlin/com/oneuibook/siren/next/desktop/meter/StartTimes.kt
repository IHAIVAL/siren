package com.oneuibook.siren.next.desktop.meter

import java.time.Duration
import java.time.Instant

/**
 * How long the start took: from the process's own beginning to each step the app got done ([mark]), for the report. A step
 * that comes again (the window is made anew, a list is read once more) stays as it was the first time.
 */
class StartTimes(private val began: Instant = processBegan(), private val now: () -> Instant = Instant::now) {
    private val steps = LinkedHashMap<String, Long>()

    @Synchronized fun mark(step: String) { if (step !in steps) steps[step] = Duration.between(began, now()).toMillis() }

    /** ms from the process's beginning, or null: not there yet. */
    @Synchronized operator fun get(step: String): Long? = steps[step]

    @Synchronized fun line(): String = if (steps.isEmpty()) "nothing done yet" else steps.entries.joinToString { "${it.key} ${it.value}" } + " ms"

    companion object {
        /** The window has a picture, whatever is on it. */
        const val WINDOW = "window"
        /** The first page is on it. */
        const val SCREEN = "first page"

        private fun processBegan(): Instant = ProcessHandle.current().info().startInstant().orElseGet(Instant::now)

        /** Whether Java took the classes read ahead (`app/siren.jsa`, desktop/build.gradle.kts): the Java beside the app has no other archive. */
        val readAhead: Boolean get() = "sharing" in System.getProperty("java.vm.info").orEmpty()

        /** The last few starts, the newest last, as they are kept between two of them; [ms] is this one's. */
        fun log(kept: String?, ms: Long): String = (kept.orEmpty().split(' ').filter { it.toLongOrNull() != null } + "$ms").takeLast(KEPT).joinToString(" ")
        private const val KEPT = 6
    }
}
