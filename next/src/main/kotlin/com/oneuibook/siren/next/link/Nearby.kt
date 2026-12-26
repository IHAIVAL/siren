package com.oneuibook.siren.next.link

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * The names on the Wi-Fi (DNS-SD through [NsdManager]): what the core wants announced and looked for, and where a found
 * name is. The talk itself has the core's own sockets (core/siren-link, net.rs).
 *
 * Android 17 (targetSdk 37): all of this needs ACCESS_LOCAL_NETWORK, asked for in Settings > 내 Siren 기기; without it the
 * system lets nothing through (connections time out) and the list stays empty.
 */
internal class Nearby(
    context: Context,
    private val main: Handler,
    private val link: () -> SirenLink,
    /** The name this device is to be found under is another's on this Wi-Fi. Main thread. */
    private val taken: () -> Unit,
) : LinkNames {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    internal val announced = HashMap<Service, NsdManager.RegistrationListener>()
    private val looking = HashMap<Service, NsdManager.DiscoveryListener>()
    private var wifi: ConnectivityManager.NetworkCallback? = null
    /** What was found, by name, to ask for its place. */
    private val found = ConcurrentHashMap<String, NsdServiceInfo>()

    private fun type(what: Service) = when (what) { Service.SIREN -> "_sirenlink._tcp"; Service.PAIRING -> "_sirenpair._tcp" }
    private fun tell(f: SirenLink.() -> Unit) { main.post { link().f() } }

    override fun announce(what: Service, name: String, port: Int) {
        val info = NsdServiceInfo().apply { serviceName = name; serviceType = type(what); this.port = port }
        val l = object : NsdManager.RegistrationListener {
            /**
             * (12-25) Of two devices with one name the system gives the later one another ("<name> (2)") and tells it here. A
             * Siren's name has its id in it, so the other one has this device's id.
             */
            override fun onServiceRegistered(i: NsdServiceInfo) {
                val got = i.serviceName ?: return
                if (what == Service.SIREN && got != name) main.post { if (announced[what] === this) taken() }
            }
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) = tell { trouble(what, "register $code", false) }
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        announced.put(what, l)?.let(::unregister)
        runCatching { nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { e -> tell { trouble(what, "register: " + e.message, false) } }
    }

    override fun look(what: Service) {
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) = tell { trouble(what, "discover $code", true) }
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onServiceFound(i: NsdServiceInfo) {
                val name = i.serviceName ?: return
                found[name] = i
                tell { found(what, name) }
            }
            override fun onServiceLost(i: NsdServiceInfo) { i.serviceName?.let { name -> tell { lost(what, name) } } }
        }
        looking.put(what, l)?.let(::stopLooking)
        runCatching { nsd?.discoverServices(type(what), NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { e -> tell { trouble(what, "discover: " + e.message, true) } }
        if (what == Service.SIREN && wifi == null) watchWifi()
    }

    override fun quiet(what: Service) {
        announced.remove(what)?.let(::unregister)
        looking.remove(what)?.let(::stopLooking)
        if (what == Service.SIREN) {
            wifi?.let { runCatching { cm?.unregisterNetworkCallback(it) } }
            wifi = null
            found.clear()
        }
    }

    private fun unregister(l: NsdManager.RegistrationListener) { runCatching { nsd?.unregisterService(l) } }
    private fun stopLooking(l: NsdManager.DiscoveryListener) { runCatching { nsd?.stopServiceDiscovery(l) } }

    /** Wi-Fi back (or another one): the core looks again; gone: it closes every way. */
    private fun watchWifi() {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) = tell { wifi(true) }
            override fun onLost(n: Network) = tell { wifi(false) }
        }
        wifi = cb
        runCatching { cm?.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb) }
    }

    /** Where [name] is (a thread of the core's, one name at a time: older Androids take no more). */
    @Suppress("DEPRECATION")
    override fun resolve(what: Service, name: String): Address? {
        val (nsd, info) = (nsd ?: return null) to (found[name] ?: return null)
        val lock = Object()
        var out: Address? = null
        var done = false
        val l = object : NsdManager.ResolveListener {
            override fun onResolveFailed(i: NsdServiceInfo, code: Int) { synchronized(lock) { done = true; lock.notifyAll() } }
            override fun onServiceResolved(i: NsdServiceInfo) {
                val host = if (Build.VERSION.SDK_INT >= 34) i.hostAddresses.firstOrNull { it is Inet4Address } ?: i.hostAddresses.firstOrNull() else i.host
                synchronized(lock) { out = host?.let { address(it, i.port) }; done = true; lock.notifyAll() }
            }
        }
        runCatching { nsd.resolveService(info, l) }.onFailure { return null }
        synchronized(lock) { val end = System.currentTimeMillis() + RESOLVE_MS; while (!done && System.currentTimeMillis() < end) lock.wait(500) }
        return out
    }

    private companion object {
        const val RESOLVE_MS = 8000L
        fun address(a: InetAddress, port: Int) = Address(a.address, ((a as? Inet6Address)?.scopeId ?: 0).toUInt(), port.toUShort())
    }
}
