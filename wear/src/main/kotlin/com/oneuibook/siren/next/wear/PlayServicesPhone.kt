package com.oneuibook.siren.next.wear

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchWire

/**
 * The phone over Google's data layer (Bluetooth, as the watch is paired). The only file here that knows the library: the
 * rest talks to [Phone]. It listens while the app is on screen only, so the phone never wakes this app.
 */
class PlayServicesPhone(private val c: Context) : Phone {
    private var listener: MessageClient.OnMessageReceivedListener? = null
    private var node: String? = null

    override fun listen(on: (String, ByteArray) -> Unit) {
        // (called on the main thread by default)
        val l = MessageClient.OnMessageReceivedListener { e -> if (e.path.startsWith("/siren/")) on(e.path, e.data) }
        listener = l
        Wearable.getMessageClient(c).addListener(l)
    }

    override fun unlisten() {
        listener?.let { Wearable.getMessageClient(c).removeListener(it) }
        listener = null
        node = null
    }

    override fun send(ask: WatchAsk, failed: (Phone.Lost) -> Unit) {
        val n = node
        if (n != null) { send(n, ask, failed); return }
        Wearable.getCapabilityClient(c).getCapability(WatchWire.CAPABILITY, CapabilityClient.FILTER_REACHABLE)
            .addOnSuccessListener { info ->
                val found = (info.nodes.firstOrNull { it.isNearby } ?: info.nodes.firstOrNull())?.id
                if (found != null) { node = found; send(found, ask, failed); return@addOnSuccessListener }
                Wearable.getNodeClient(c).connectedNodes
                    .addOnSuccessListener { failed(if (it.isEmpty()) Phone.Lost.NO_PHONE else Phone.Lost.NO_SIREN) }
                    .addOnFailureListener { failed(Phone.Lost.NO_PHONE) }
            }
            .addOnFailureListener { failed(Phone.Lost.NO_PHONE) }
    }

    private fun send(to: String, a: WatchAsk, failed: (Phone.Lost) -> Unit) {
        // (the phone's Settings > 워치 compares it with its own)
        val ask = if (a.what == WatchAsk.OPEN) a.copy(build = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode) else a
        Wearable.getMessageClient(c).sendMessage(to, WatchWire.ASK, ask.bytes()).addOnFailureListener { node = null; failed(Phone.Lost.NO_PHONE) }
    }
}
