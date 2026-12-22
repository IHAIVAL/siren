package com.oneuibook.siren.next.net

import com.oneuibook.siren.next.core.ffi.ServerMusic
import com.oneuibook.siren.next.core.ffi.Staying
import com.oneuibook.siren.next.core.ffi.Stuck as Why
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * "기기에 저장" (docs/NETWORK_SOURCES_PLAN.md 6) as the lists show it: which songs of the user's own servers are picked to
 * stay on this phone, and which are here. The core copies and keeps them; it tells [all], [one] and [now].
 */
class NetKeep internal constructor(private val core: () -> ServerMusic) {
    enum class Stuck { FULL, AWAY }

    /** [wanted] songs, [saved] of them here; [running]: being copied now; [stuck]: why it waits, null when nothing is left or it runs. */
    data class State(val wanted: Int = 0, val saved: Int = 0, val running: Boolean = false, val stuck: Stuck? = null)

    private val flow = MutableStateFlow(State())
    val state: StateFlow<State> = flow

    // (asked for every row of a list: kept here, not asked of the core)
    @Volatile private var picked: Set<String> = emptySet()
    @Volatile private var here: MutableSet<String> = ConcurrentHashMap.newKeySet()

    internal fun all(wanted: List<String>, here: List<String>) {
        picked = wanted.toHashSet()
        this.here = ConcurrentHashMap.newKeySet<String>().also { it.addAll(here) }
    }

    internal fun one(net: String) { here.add(net) }

    internal fun now(s: Staying) {
        flow.value = State(s.wanted.toInt(), s.saved.toInt(), s.running, when (s.stuck) { Why.FULL -> Stuck.FULL; Why.AWAY -> Stuck.AWAY; null -> null })
    }

    /** Whether the user picked the song [net] to stay here. */
    fun wanted(net: String): Boolean = net in picked

    /** Whether the song [net] is here whole (perhaps an older version of it). */
    fun has(net: String): Boolean = net in here

    /** The bytes the saved songs take. Not the main thread. */
    fun used(): Long = core().keepUsed()

    /** Songs are being copied right now. */
    val busy: Boolean get() = flow.value.running
}

/** The play cache (plan 6): the playing song and the next are copied whole, up to the size the user allows ([PREF]). */
class NetCache internal constructor(private val core: () -> ServerMusic) {
    private val flow = MutableStateFlow(0)
    /** Counts up whenever a song came into the cache or left it. */
    val changes: StateFlow<Int> = flow

    internal fun changed() { synchronized(flow) { flow.value++ } }

    /** The bytes the kept songs take. Not the main thread. */
    fun used(): Long = core().cacheUsed()

    /** The limit was changed. */
    fun limitChanged() = core().cacheLimitChanged()

    /** Every kept song goes. */
    fun clear() = core().cacheClear()

    companion object {
        /** The most it may take, in MB (0: off). */
        const val PREF = "net_cache_mb"
        const val DEFAULT_MB = 1024
        /** What the setting offers, in MB. */
        val STEPS = listOf(0, 512, 1024, 2048, 4096, 8192)
    }
}

/** Which servers can't be had right now (plan 4: their songs are dimmed and passed over). */
class NetReach internal constructor() {
    private val flow = MutableStateFlow<Set<String>>(emptySet())
    /** The ids of the servers that can't be had. */
    val down: StateFlow<Set<String>> = flow

    internal fun set(ids: List<String>) { flow.value = ids.toSet() }
}
