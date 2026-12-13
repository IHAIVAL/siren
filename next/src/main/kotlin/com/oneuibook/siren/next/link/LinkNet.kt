package com.oneuibook.siren.next.link

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * The group on the same Wi-Fi, no server (user 12-14 "ㅇㅇ" to: hand over = same Wi-Fi directly): each Siren listens on
 * a TCP port it announces as a DNS-SD service "siren-<group>-<device id>" ([LinkCode.group]); each finds the others
 * with [NsdManager]. The device with the lower id dials (one way per pair); every frame is 4 bytes of length and the
 * sealed frame ([LinkHub]), at most [MAX_FRAME]. Reading and writing run on their own threads; [hub] is only touched on
 * [main].
 *
 * Android 17 (targetSdk 37): all of this needs ACCESS_LOCAL_NETWORK, asked for in Settings > 내 Siren 기기; without
 * it the system lets nothing through (connections time out) and the list stays empty.
 */
class LinkNet(
    private val context: Context,
    private val hub: LinkHub,
    private val myId: String,
    private val group: String,
    private val main: Handler,
) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var running = false
    private val resolveIo = Executors.newSingleThreadExecutor()
    /** Devices of the group seen on the Wi-Fi, by id: their service, to dial (again) while not connected. */
    private val seen = HashMap<String, NsdServiceInfo>()
    private val dialing = HashSet<String>()
    private val conns = HashSet<SocketConn>()
    /** What went wrong last, for the settings page and the self test ("" fine). */
    @Volatile var problem: String = ""

    val serviceName: String get() = "siren-$group-$myId"

    fun start() {
        if (running) return
        running = true
        problem = ""
        val ss = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(0)) } }.getOrElse { problem = "listen: " + it.message; running = false; return }
        server = ss
        Thread({ acceptLoop(ss) }, "siren-link-accept").start()
        register(ss.localPort)
        discover()
        watchNetwork()
        main.postDelayed(ticker, LinkHub.TICK_MS)
    }

    fun stop() {
        if (!running) return
        running = false
        main.removeCallbacks(ticker)
        netCallback?.let { runCatching { cm?.unregisterNetworkCallback(it) } }
        netCallback = null
        registration?.let { runCatching { nsd?.unregisterService(it) } }
        registration = null
        discovery?.let { runCatching { nsd?.stopServiceDiscovery(it) } }
        discovery = null
        runCatching { server?.close() }
        server = null
        seen.clear(); dialing.clear()
        hub.closeAll()
        synchronized(conns) { ArrayList(conns) }.forEach { it.close() }
    }

    val isRunning: Boolean get() = running

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            hub.tick()
            // (a device seen but not connected, the lower id dials it again)
            seen.keys.filter { hub.peer(it) == null }.forEach { id -> seen[id]?.let { dial(id, it) } }
            main.postDelayed(this, LinkHub.TICK_MS)
        }
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running && !ss.isClosed) {
            val s = runCatching { ss.accept() }.getOrNull() ?: break
            runCatching { s.tcpNoDelay = true; s.keepAlive = true }
            open(s)
        }
    }

    private fun register(port: Int) {
        val info = NsdServiceInfo().apply { serviceName = this@LinkNet.serviceName; serviceType = TYPE; this.port = port }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) { problem = "register $code" }
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        registration = l
        runCatching { nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { problem = "register: " + it.message }
    }

    private fun discover() {
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) { problem = "discover $code" }
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onServiceFound(i: NsdServiceInfo) {
                val id = idOf(i.serviceName) ?: return
                main.post { if (running) { seen[id] = i; dial(id, i) } }
            }
            override fun onServiceLost(i: NsdServiceInfo) {
                val id = idOf(i.serviceName) ?: return
                main.post { seen.remove(id) }
            }
        }
        discovery = l
        runCatching { nsd?.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { problem = "discover: " + it.message }
    }

    /** The device id in a service name of this group, not this device's own; else null. */
    private fun idOf(name: String?): String? = Names.peerId(name, group, myId)

    /** On the main thread: [id] is dialled when this device's id is the lower, it is not connected and not being dialled. */
    private fun dial(id: String, info: NsdServiceInfo) {
        if (!running || !Names.dials(myId, id) || hub.peer(id) != null || !dialing.add(id)) return
        resolveIo.execute {
            val addr = resolve(info)
            val s = addr?.let { a ->
                runCatching { Socket().apply { tcpNoDelay = true; keepAlive = true; connect(a, CONNECT_MS) } }.getOrNull()
            }
            main.post {
                dialing.remove(id)
                if (s != null) { if (running) open(s) else runCatching { s.close() } }
            }
        }
    }

    /** The service's address (one resolve at a time: older Androids take one only). */
    @Suppress("DEPRECATION")
    private fun resolve(info: NsdServiceInfo): InetSocketAddress? {
        val nsd = nsd ?: return null
        val lock = Object()
        var out: InetSocketAddress? = null
        var done = false
        val l = object : NsdManager.ResolveListener {
            override fun onResolveFailed(i: NsdServiceInfo, code: Int) { synchronized(lock) { done = true; lock.notifyAll() } }
            override fun onServiceResolved(i: NsdServiceInfo) {
                val host = if (android.os.Build.VERSION.SDK_INT >= 34) i.hostAddresses.firstOrNull { it is java.net.Inet4Address } ?: i.hostAddresses.firstOrNull() else i.host
                synchronized(lock) { out = host?.let { InetSocketAddress(it, i.port) }; done = true; lock.notifyAll() }
            }
        }
        runCatching { nsd.resolveService(info, l) }.onFailure { return null }
        synchronized(lock) { val end = System.currentTimeMillis() + RESOLVE_MS; while (!done && System.currentTimeMillis() < end) lock.wait(500) }
        return out
    }

    private fun open(s: Socket) {
        val c = SocketConn(s)
        synchronized(conns) { conns += c }
        main.post {
            if (!running) { c.close(); return@post }
            hub.opened(c)
            Thread({ c.readLoop() }, "siren-link-read").start()
        }
    }

    /** Wi-Fi back (or another one): look again; gone: every way closes. */
    private fun watchNetwork() {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) { main.post { if (running) { seen.clear(); restartDiscovery() } } }
            override fun onLost(n: Network) { main.post { if (running) { seen.clear(); hub.closeAll() } } }
        }
        netCallback = cb
        runCatching { cm?.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb) }
    }

    private fun restartDiscovery() {
        discovery?.let { runCatching { nsd?.stopServiceDiscovery(it) } }
        discover()
    }

    private inner class SocketConn(private val s: Socket) : LinkHub.Conn {
        private val out = DataOutputStream(s.getOutputStream().buffered())
        private val writer = Executors.newSingleThreadExecutor()
        @Volatile private var closed = false

        override fun send(frame: ByteArray) {
            if (closed) return
            writer.execute {
                runCatching { synchronized(out) { out.writeInt(frame.size); out.write(frame); out.flush() } }
                    .onFailure { close() }
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            runCatching { s.close() }
            writer.shutdown()
            synchronized(conns) { conns -= this }
            main.post { hub.closed(this) }
        }

        fun readLoop() {
            runCatching {
                val inp = DataInputStream(s.getInputStream().buffered())
                while (!closed) {
                    val n = inp.readInt()
                    if (n <= 0 || n > MAX_FRAME) break
                    val f = ByteArray(n)
                    inp.readFully(f)
                    main.post { if (!closed) hub.received(this, f) }
                }
            }
            close()
        }
    }

    /** The service names: pure, tested. */
    object Names {
        fun peerId(name: String?, group: String, myId: String): String? {
            val p = "siren-$group-"
            // (two devices of one name: the system adds " (2)")
            val n = name?.substringBefore(' ') ?: return null
            if (!n.startsWith(p)) return null
            val id = n.removePrefix(p)
            return id.takeIf { Peer.validId(it) && it != myId }
        }

        /** Of two devices, the one with the lower id dials. */
        fun dials(myId: String, other: String) = myId < other
    }

    companion object {
        const val TYPE = "_sirenlink._tcp"
        const val MAX_FRAME = 1 shl 20
        const val CONNECT_MS = 6000
        const val RESOLVE_MS = 8000L
    }
}
