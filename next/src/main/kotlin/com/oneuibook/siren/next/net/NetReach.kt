package com.oneuibook.siren.next.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executor

/**
 * Which servers can't be had right now (plan 4: their songs are dimmed and passed over). On Wi-Fi, a cable or a VPN one
 * short connection to the server's port says so, and the answer is used for [FRESH_MS]; on mobile data alone no server
 * is asked. The Wi-Fi's name is never read (that needs the location permission). A server not asked yet counts as there.
 */
class NetReach(
    /** Runs the asking (it waits up to [PROBE_MS] for each server that isn't there). */
    private val io: Executor,
    private val probe: (host: String, port: Int) -> Boolean = ::connects,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val flow = MutableStateFlow<Set<String>>(emptySet())
    /** The ids of the servers that can't be had. */
    val down: StateFlow<Set<String>> = flow

    /** When each server last answered or didn't (ms). */
    private val asked = HashMap<String, Long>()
    /** The network the answers are of (null: none told yet). */
    private var network: Any? = null
    private var home = true
    /** Raised with every network change: an answer asked for on the one before is not kept. */
    private var gen = 0

    /** Asks the servers whose answer is older than [FRESH_MS] (all of them with [again]); [done] runs on [io] after them. */
    fun check(servers: List<NetServer>, again: Boolean = false, done: () -> Unit = {}) {
        val now = clock()
        val g: Int
        val due = synchronized(this) {
            g = gen
            if (!home) { flow.value = servers.mapTo(HashSet()) { it.id }; return }
            servers.filter { again || now - (asked[it.id] ?: Long.MIN_VALUE / 2) >= FRESH_MS }.onEach { asked[it.id] = now }
        }
        if (due.isEmpty()) return
        io.execute {
            for (s in due) {
                val ok = runCatching { probe(s.host, s.port) }.getOrDefault(false)
                synchronized(this) { if (g == gen) set(s.id, !ok) }
            }
            done()
        }
    }

    /**
     * The phone is on [network] now (any key that differs between networks; null: on none); [home]: Wi-Fi, a cable or a
     * VPN. True when that is a change: every server is then asked again, or all are away at once when not [home].
     */
    fun onNetwork(network: Any?, home: Boolean, servers: List<NetServer>, done: () -> Unit = {}): Boolean {
        synchronized(this) {
            if (this.network == network && this.home == home && network != null) return false
            this.network = network
            this.home = home
            gen++
            asked.clear()
        }
        check(servers, done = done)
        return true
    }

    /** Server [id] did not answer while it was read. */
    fun lost(id: String) = synchronized(this) { asked[id] = clock(); set(id, true) }

    /** Server [id] was just connected to. */
    fun found(id: String) = synchronized(this) { if (home) { asked[id] = clock(); set(id, false) } }

    /** Server [id] was taken away or changed: nothing is known of it. */
    fun forget(id: String) = synchronized(this) { asked.remove(id); if (home) set(id, false) }

    private fun set(id: String, away: Boolean) { flow.value = if (away) flow.value + id else flow.value - id }

    companion object {
        const val FRESH_MS = 30_000L
        const val PROBE_MS = 1_500

        private fun connects(host: String, port: Int): Boolean =
            Socket().use { it.connect(InetSocketAddress(host, port), PROBE_MS); true }
    }
}
