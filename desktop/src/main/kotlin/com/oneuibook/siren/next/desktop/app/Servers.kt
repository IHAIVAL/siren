package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.local.FileFacts
import com.oneuibook.siren.next.net.NetArt
import com.oneuibook.siren.next.net.NetMusic
import java.net.Inet4Address
import java.net.NetworkInterface

/** The user's music servers, the phone's own ([NetMusic]): their songs stand beside the PC's folders'. */
internal fun PcApp.makeServers() {
    net = NetMusic(this, prefs, folders)
    folders.netFile = { t -> t.far?.let { n -> FileFacts(bytes = net.size(n), place = (if (t.server != null) net.sources.get(n.substringBefore('.'))?.label() else link.lenderName(t)).orEmpty(), added = t.added) } }
    folders.missingArt = { net.makeArt(it) }
    folders.netRegroup = { net.publish() }
    folders.netArt = { key -> NetArt.file(filesDir, key)?.takeIf { it.isFile || net.makeArt(it) } }
}

/**
 * Whether this PC went to another network, or to none: the servers are then asked again. Windows does not tell the app, so it
 * is looked at whenever the window comes to the front. Not on the window's thread.
 */
internal fun PcApp.lookAtNetwork() {
    if (net.sources.list().isEmpty()) return
    val at = runCatching {
        NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback }.flatMap { it.inetAddresses.asSequence() }.filter { !it.isLinkLocalAddress }.toList()
    }.getOrNull() ?: return
    // (of the newer kind Windows makes itself another one every day, on the same network)
    val names = at.filter { it is Inet4Address }.ifEmpty { at }.map { it.hostAddress }.sorted()
    net.onNetwork(names.joinToString().ifEmpty { null }, names.isNotEmpty())
}
