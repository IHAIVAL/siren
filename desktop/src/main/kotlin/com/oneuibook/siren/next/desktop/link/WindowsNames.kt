package com.oneuibook.siren.next.desktop.link

import android.os.Handler
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.desktop.ffi.Names
import com.oneuibook.siren.next.desktop.ffi.NamesHeard
import com.oneuibook.siren.next.link.LinkNames
import java.net.InetAddress
import java.net.NetworkInterface

/** The names on the local network by Windows' own service discovery (desktop/native, names.rs). */
internal class WindowsNames(private val main: Handler, private val link: () -> SirenLink) : LinkNames {
    private fun type(what: Service) = when (what) { Service.SIREN -> "_sirenlink._tcp"; Service.PAIRING -> "_sirenpair._tcp" }
    private fun what(type: String) = Service.entries.first { type(it) == type }
    private fun tell(f: SirenLink.() -> Unit) { main.post { link().f() } }

    private val names by lazy {
        Names(object : NamesHeard {
            override fun found(kind: String, name: String) = tell { found(what(kind), name) }
            override fun lost(kind: String, name: String) = tell { lost(what(kind), name) }
            override fun announced(kind: String, name: String) {}
            override fun trouble(kind: String, problem: String, looking: Boolean) = tell { trouble(what(kind), problem, looking) }
            override fun moved() { main.post { main.removeCallbacks(look); main.postDelayed(look, SETTLE_MS) } }
        })
    }

    override fun announce(what: Service, name: String, port: Int) = names.announce(type(what), name, port.toUShort())

    override fun look(what: Service) {
        names.look(type(what))
        if (what == Service.SIREN && there == null) { there = addresses(); names.watch(true) }
    }

    override fun quiet(what: Service) {
        names.quiet(type(what))
        if (what == Service.SIREN && there != null) { there = null; names.watch(false); main.removeCallbacks(look) }
    }

    override fun resolve(what: Service, name: String): Address? = names.resolve(type(what), name)?.let { Address(it.address, it.scope, it.port) }

    /** This PC's addresses as the core last knew them; null: nothing is looked for. */
    private var there: Set<InetAddress>? = null

    /** Another network, or none: the core looks again, or closes every way. (Windows tells of each address by itself.) */
    private val look = Runnable {
        val was = there ?: return@Runnable
        val now = addresses()
        there = now
        if (now != was) link().wifi(now.isNotEmpty())
    }

    private companion object {
        const val SETTLE_MS = 1500L

        /** Those another device can reach; not the ones that change by themselves every day. */
        fun addresses(): Set<InetAddress> = runCatching {
            NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.asSequence() }.filter { it.address.size == 4 && !it.isLinkLocalAddress }.toSet()
        }.getOrDefault(emptySet())
    }
}
