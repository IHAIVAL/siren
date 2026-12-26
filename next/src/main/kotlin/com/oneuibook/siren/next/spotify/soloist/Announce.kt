package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo

/**
 * Tells the Wi-Fi that a Spotify Connect device waits here for an account, through Android's own service: Soloist tries this
 * itself, but finds no address to announce inside an app (docs/SOLOIST_PHONE_PLAN.md 4). It is so for as long as an account is
 * waited for ([wait]) and Soloist has said where it listens ([heard]), whichever comes first; one at a time, for one run of it.
 */
class Announce(private val name: String, private val tell: (Place) -> AutoCloseable) : AutoCloseable {
    /** Where Soloist listens for Spotify's app. */
    class Place(val name: String, val port: Int, val path: String) {
        /** What became of it, for the report. */
        @Volatile var answer = "asked for"
    }

    private var place: Place? = null
    private var waits = false
    private var closed = false
    private var told: AutoCloseable? = null

    /** A line that Soloist wrote; only where it listens is taken from it. */
    fun heard(line: String) {
        // (it reads millions of these over a day: the regular expression comes last)
        if (MARK !in line) return
        val (port, path) = LISTENS.find(COLOUR.replace(line, ""))?.destructured ?: return
        val at = Place(name, port.toInt().takeIf { it in 1..65535 } ?: return, path)
        synchronized(this) { place = at; drop(); look() }
    }

    /** Soloist has no account and waits for one, or has one now. */
    fun wait(on: Boolean) = synchronized(this) { waits = on; look() }

    val on: Boolean get() = synchronized(this) { told != null }
    /** For the report: nothing of where it listens. Android 17 refuses it without the permission for devices nearby. */
    val how: String get() = synchronized(this) { if (told != null) place?.answer.orEmpty() else if (waits && !closed) refused ?: "not yet" else "no" }
    private var refused: String? = null

    private fun look() {
        val p = place
        if (!waits || closed || p == null) drop() else if (told == null) told = runCatching { tell(p) }.onFailure { refused = "refused, ${it.javaClass.simpleName}" }.getOrNull()
    }
    private fun drop() { told?.let { runCatching(it::close) }; told = null }

    override fun close() = synchronized(this) { closed = true; drop() }

    companion object {
        private const val MARK = "ZeroConf service on port"
        private val COLOUR = Regex("\u001B\\[[0-9;]*[A-Za-z]")
        private val LISTENS = Regex("$MARK (\\d{1,5}) path (/\\S+)")

        /** By Android, as Soloist would do it. */
        fun on(c: Context): (Place) -> AutoCloseable = { p ->
            val nsd = c.getSystemService(NsdManager::class.java)
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(i: NsdServiceInfo) { p.answer = "yes" }
                override fun onRegistrationFailed(i: NsdServiceInfo, error: Int) { p.answer = "refused, $error" }
                override fun onServiceUnregistered(i: NsdServiceInfo) {}
                override fun onUnregistrationFailed(i: NsdServiceInfo, error: Int) {}
            }
            nsd.registerService(NsdServiceInfo().apply {
                serviceName = p.name
                serviceType = "_spotify-connect._tcp"
                port = p.port
                setAttribute("CPath", p.path)
                setAttribute("VERSION", "1.0")
                setAttribute("Stack", "SP")
            }, NsdManager.PROTOCOL_DNS_SD, listener)
            AutoCloseable { nsd.unregisterService(listener) }
        }
    }
}
