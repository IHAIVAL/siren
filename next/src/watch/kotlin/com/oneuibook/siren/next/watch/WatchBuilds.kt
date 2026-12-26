package com.oneuibook.siren.next.watch

/**
 * A watch connected to the phone. [build]: its Siren's; 0: one of before 3.14.0, which does not say; null: it has none.
 * [updates]: that Siren takes a newer one over Bluetooth ([WatchWire.WATCH_UPDATES]). [node]: where to send to it.
 */
data class WatchSeen(val name: String, val build: Long?, val updates: Boolean = false, val node: String = "")

/** A watch's Siren said over Bluetooth that it is [build]; [at]: the phone's clock then (elapsedRealtime). */
data class WatchSaid(val build: Long, val at: Long)

/** Which Siren a watch has, from the two that tell (docs/WATCH_INSTALL_PLAN.md 4.4). */
object WatchBuilds {
    /** What the system knows of a watch's apps ([WatchWire.WATCH_BUILD]) is some minutes behind an install or a removal. */
    const val LAG_MS = 10 * 60_000L

    /** [capabilities]: the watch's by the system's word; [said]: the build its Siren last said itself, [agoMs] ago (null: never). */
    fun of(capabilities: Set<String>, said: Long?, agoMs: Long): Long? {
        val told = capabilities.filter { it.startsWith(WatchWire.WATCH_BUILD) }.mapNotNull { it.removePrefix(WatchWire.WATCH_BUILD).toLongOrNull() }.maxOrNull()
        return when {
            said != null && agoMs < LAG_MS -> said
            told != null -> told
            // (one that says its build is among the capabilities too: if not, it is gone; an older one never was)
            else -> said?.takeIf { it == 0L }
        }
    }
}
