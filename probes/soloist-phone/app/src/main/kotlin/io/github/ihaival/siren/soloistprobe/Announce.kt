package io.github.ihaival.siren.soloistprobe

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import java.io.Closeable

/**
 * Tells the Wi-Fi that a Spotify Connect device is here, through Android's own service. Soloist tries this itself, but
 * finds no address to announce inside an app (docs/SOLOIST_PHONE_PLAN.md 4).
 */
class Announce(c: Context, name: String, port: Int, path: String, private val result: (String) -> Unit) : Closeable {
    private val nsd = c.getSystemService(NsdManager::class.java)
    // (Soloist's own answers to questions on the Wi-Fi need this too, should they work)
    private val ear = c.getSystemService(WifiManager::class.java).createMulticastLock("probe").apply { setReferenceCounted(false); acquire() }
    private val listener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(i: NsdServiceInfo) = result(if (i.serviceName == name) "등록됨" else "등록됨 (같은 이름이 있어 이름이 바뀜)")
        override fun onRegistrationFailed(i: NsdServiceInfo, error: Int) = result("등록 실패, 오류 $error")
        override fun onServiceUnregistered(i: NsdServiceInfo) {}
        override fun onUnregistrationFailed(i: NsdServiceInfo, error: Int) {}
    }

    init {
        nsd.registerService(NsdServiceInfo().apply {
            serviceName = name
            serviceType = "_spotify-connect._tcp"
            this.port = port
            setAttribute("CPath", path)
            setAttribute("VERSION", "1.0")
            setAttribute("Stack", "SP")
        }, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    override fun close() {
        quietly { nsd.unregisterService(listener) }
        quietly { ear.release() }
    }
}
