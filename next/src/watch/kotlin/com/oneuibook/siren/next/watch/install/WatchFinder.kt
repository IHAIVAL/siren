package com.oneuibook.siren.next.watch.install

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import com.oneuibook.siren.next.core.ffi.Address
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface

/** An address on this Wi-Fi. */
internal data class Place(val ip: InetAddress, val port: Int) {
    fun address() = Address(ip.address, ((ip as? Inet6Address)?.scopeId ?: 0).toUInt(), port.toUShort())

    companion object {
        /** As the watch shows it ("192.168.0.12:37123"); null: it is not one. */
        fun of(typed: String): Place? {
            val m = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3}):(\d{1,5})""").matchEntire(typed.filterNot { it.isWhitespace() }) ?: return null
            val n = m.groupValues.drop(1).map { it.toInt() }
            if (n.take(4).any { it > 255 } || n[4] !in 1..65535) return null
            return Place(InetAddress.getByAddress(ByteArray(4) { n[it].toByte() }), n[4])
        }
    }
}

/** What the watches on this Wi-Fi say of themselves while the install looks for them. */
internal interface WatchPlaces {
    /** A watch with its pairing screen (the six digits) open. */
    val pairing: StateFlow<Place?>
    /** The ones with wireless debugging on, by the name they give when they are paired with. */
    val ready: StateFlow<Map<String, Place>>
    fun start()
    fun stop()
}

/**
 * Finds them by the names Android's wireless debugging announces (DNS-SD through [NsdManager], as link/Nearby.kt does), one
 * asked for its place at a time: older Androids take no more. A phone or tablet with wireless debugging on announces the same
 * names: this one's own are passed over, another's is told apart by its name or, at the latest, by the core. On the main thread.
 */
internal class WatchFinder(context: Context, private val main: Handler, private val own: () -> Set<InetAddress> = ::ownAddresses) : WatchPlaces {
    private val nsd by lazy { context.getSystemService(NsdManager::class.java) }
    override val pairing = MutableStateFlow<Place?>(null)
    override val ready = MutableStateFlow<Map<String, Place>>(emptyMap())

    private data class Name(val type: String, val name: String)
    private val looking = ArrayList<NsdManager.DiscoveryListener>()
    /** Announced now, and those of them whose place is still to be asked, with the tries left. */
    private val there = HashMap<Name, NsdServiceInfo>()
    private val waiting = ArrayDeque<Pair<Name, Int>>()
    private var asking = false
    /** Counts starts and stops: an answer of an earlier one is nobody's. */
    private var turn = 0

    override fun start() {
        stop()
        val mine = turn
        for (type in listOf(CONNECT, PAIRING)) {
            val l = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(t: String) {}
                override fun onDiscoveryStopped(t: String) {}
                override fun onStartDiscoveryFailed(t: String, code: Int) {}
                override fun onStopDiscoveryFailed(t: String, code: Int) {}
                override fun onServiceFound(i: NsdServiceInfo) = on(mine) { found(Name(type, i.serviceName ?: return@on), i) }
                override fun onServiceLost(i: NsdServiceInfo) = on(mine) { lost(Name(type, i.serviceName ?: return@on)) }
            }
            looking += l
            runCatching { nsd?.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l) }
        }
    }

    override fun stop() {
        turn++
        looking.forEach { runCatching { nsd?.stopServiceDiscovery(it) } }
        looking.clear(); there.clear(); waiting.clear(); asking = false
        pairing.value = null
        ready.value = emptyMap()
    }

    private inline fun on(of: Int, crossinline what: () -> Unit) { main.post { if (of == turn) what() } }

    private fun found(n: Name, i: NsdServiceInfo) {
        there[n] = i
        waiting.removeAll { it.first == n }
        waiting += n to TRIES
        ask()
    }

    private fun lost(n: Name) {
        there.remove(n)
        waiting.removeAll { it.first == n }
        if (n.type == PAIRING) pairing.value = null else ready.value -= n.name
    }

    @Suppress("DEPRECATION")
    private fun ask() {
        if (asking) return
        val (n, tries) = waiting.removeFirstOrNull() ?: return
        val i = there[n] ?: return ask()
        asking = true
        val mine = turn
        fun answered(at: Place?) = on(mine) {
            asking = false
            when {
                there[n] !== i -> {}
                at != null -> if (at.ip !in own()) { if (n.type == PAIRING) pairing.value = at else ready.value += n.name to at }
                tries > 1 -> main.postDelayed({ if (mine == turn && there[n] === i) { waiting += n to tries - 1; ask() } }, AGAIN_MS)
            }
            ask()
        }
        runCatching {
            nsd!!.resolveService(i, object : NsdManager.ResolveListener {
                override fun onResolveFailed(s: NsdServiceInfo, code: Int) = answered(null)
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val all = if (Build.VERSION.SDK_INT >= 34) s.hostAddresses else listOfNotNull(s.host)
                    answered((all.firstOrNull { it is Inet4Address } ?: all.firstOrNull())?.let { Place(it, s.port) })
                }
            })
        }.onFailure { answered(null) }
    }

    private companion object {
        const val PAIRING = "_adb-tls-pairing._tcp"
        const val CONNECT = "_adb-tls-connect._tcp"
        const val TRIES = 5
        const val AGAIN_MS = 1000L
    }
}

/** This phone's, on every network it is in. */
private fun ownAddresses(): Set<InetAddress> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.toSet()
}.getOrDefault(emptySet())
