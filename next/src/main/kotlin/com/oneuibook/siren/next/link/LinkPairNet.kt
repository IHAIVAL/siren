package com.oneuibook.siren.next.link

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Pairing on the Wi-Fi (2.9.5, [LinkPair]): the host listens on a TCP port it announces as "sirenpair-<device id>"
 * ([TYPE]) while its code is shown; the joiner looks for that service, dials the first it finds and runs the exchange.
 * One attempt per code: whatever the outcome, the host stops listening after it. Each side ends on [main] with [done].
 */
class LinkPairNet(private val context: Context, private val main: Handler) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    @Volatile private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    @Volatile private var over = false
    @Volatile private var exchanging = false

    /** Shows [code] until [LinkPair.CODE_MS] passes or one device tried it; [done] true when that device got [secret]. */
    fun host(myId: String, code: String, secret: ByteArray, done: (Boolean) -> Unit) {
        val ss = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(0)) } }.getOrElse { main.post { done(false) }; return }
        server = ss
        val info = NsdServiceInfo().apply { serviceName = "sirenpair-$myId"; serviceType = TYPE; port = ss.localPort }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        registration = l
        runCatching { nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }
        Thread({
            val ok = runCatching {
                ss.soTimeout = (LinkPair.CODE_MS + 5_000L).toInt()
                ss.accept().use { s ->
                    // (one attempt: no other device can try the code while or after this one does)
                    runCatching { ss.close() }
                    s.soTimeout = IO_MS
                    LinkPair.host(DataInputStream(s.getInputStream().buffered()), DataOutputStream(s.getOutputStream().buffered()), code, secret)
                }
            }.isSuccess
            main.post { stop(); if (!over) { over = true; done(ok) } }
        }, "siren-pair-host").start()
    }

    /** Looks for a host on the Wi-Fi for [LOOK_MS] and runs the exchange with the first; [done] gets the secret or null. */
    fun join(code: String, done: (ByteArray?) -> Unit) {
        val finish = { secret: ByteArray? -> main.post { stop(); if (!over) { over = true; done(secret) } }; Unit }
        main.postDelayed({ if (!over && !exchanging) finish(null) }, LOOK_MS)
        val l = object : NsdManager.DiscoveryListener {
            @Volatile var taken = false
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) { finish(null) }
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onServiceFound(i: NsdServiceInfo) {
                if (taken || i.serviceName?.startsWith("sirenpair-") != true) return
                taken = true
                exchanging = true
                Thread({
                    val secret = runCatching {
                        val a = resolve(i) ?: throw LinkPair.Failed("resolve")
                        Socket().use { s ->
                            s.connect(a, CONNECT_MS); s.soTimeout = IO_MS; s.tcpNoDelay = true
                            LinkPair.join(DataInputStream(s.getInputStream().buffered()), DataOutputStream(s.getOutputStream().buffered()), code)
                        }
                    }.getOrNull()
                    finish(secret)
                }, "siren-pair-join").start()
            }
            override fun onServiceLost(i: NsdServiceInfo) {}
        }
        discovery = l
        runCatching { nsd?.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { finish(null) }
    }

    /** Stops listening and looking (the screen left, a new code). */
    fun stop() {
        registration?.let { runCatching { nsd?.unregisterService(it) } }
        registration = null
        discovery?.let { runCatching { nsd?.stopServiceDiscovery(it) } }
        discovery = null
        runCatching { server?.close() }
        server = null
    }

    /** Stops without telling anyone (a newer attempt replaced this one). */
    fun cancel() { over = true; stop() }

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
        synchronized(lock) { val end = System.currentTimeMillis() + LinkNet.RESOLVE_MS; while (!done && System.currentTimeMillis() < end) lock.wait(500) }
        return out
    }

    companion object {
        const val TYPE = "_sirenpair._tcp"
        const val LOOK_MS = 20_000L
        const val CONNECT_MS = 6000
        const val IO_MS = 15_000
    }
}
