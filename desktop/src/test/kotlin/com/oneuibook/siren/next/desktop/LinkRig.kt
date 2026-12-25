package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.desktop.link.LinkNet
import com.oneuibook.siren.next.link.LinkNames
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** The names on a made-up network of this machine, and the ways between the devices on it, which can be cut. */
internal class Wifi {
    private class Named(val port: Int, val of: Names)
    private val named = HashMap<Pair<Service, String>, Named>()
    private val all = CopyOnWriteArrayList<Names>()
    private val open = CopyOnWriteArrayList<AutoCloseable>()
    /** How many ways were made. */
    @Volatile var made = 0
    /** Nobody gets through, though the names are still there. */
    @Volatile var shut = false

    /** The network as one app has it. */
    val net = LinkNet { main, core -> Names { f -> main.post { core().f() } } }

    fun announced(what: Service) = synchronized(named) { named.keys.filter { it.first == what }.map { it.second } }

    /** A stretch of the network between who dials and [port]. */
    private fun way(port: Int): Int {
        val s = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).also { open += it }
        thread(isDaemon = true) {
            runCatching {
                val a = s.accept().also { open += it }
                s.close()
                if (shut) { a.close(); return@thread }
                val b = Socket(InetAddress.getLoopbackAddress(), port).also { open += it }
                made++
                for ((x, y) in listOf(a to b, b to a)) thread(isDaemon = true) { runCatching { x.getInputStream().copyTo(y.getOutputStream()) }; runCatching { x.close() }; runCatching { y.close() } }
            }
        }
        return s.localPort
    }

    fun cut() { open.forEach { runCatching { it.close() } }; open.clear() }

    inner class Names(private val f: (SirenLink.() -> Unit) -> Unit) : LinkNames {
        val looking = HashSet<Service>()
        init { all += this }
        override fun announce(what: Service, name: String, port: Int) {
            synchronized(named) { named[what to name] = Named(port, this) }
            all.forEach { if (what in it.looking) it.f { found(what, name) } }
        }
        override fun look(what: Service) {
            looking += what
            synchronized(named) { named.keys.filter { it.first == what } }.forEach { (_, n) -> f { found(what, n) } }
        }
        override fun quiet(what: Service) {
            looking -= what
            val gone = synchronized(named) { named.filter { it.key.first == what && it.value.of === this }.keys.also { named -= it } }
            gone.forEach { (_, n) -> all.forEach { if (what in it.looking) it.f { lost(what, n) } } }
        }
        override fun resolve(what: Service, name: String): Address? =
            synchronized(named) { named[what to name] }?.let { Address(InetAddress.getLoopbackAddress().address, 0u, way(it.port).toUShort()) }
    }
}
