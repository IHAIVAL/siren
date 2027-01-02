package com.oneuibook.siren.next.desktop.link

import android.net.Uri
import android.os.Handler
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.KeptFile
import com.oneuibook.siren.next.core.ffi.LentFile
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.desktop.Pc
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.TEST_APP
import com.oneuibook.siren.next.desktop.app.OwnWords
import com.oneuibook.siren.next.desktop.screens.settings.findLyricsAgain
import com.oneuibook.siren.next.link.HandoverHost
import com.oneuibook.siren.next.link.LinkHost
import com.oneuibook.siren.next.link.LinkNames
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmItem
import java.io.File
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.roundToInt

/** Who does the names on the network ([WindowsNames]; a test's own). [core]: whom to tell. */
fun interface LinkNet { fun names(main: Handler, core: () -> SirenLink): LinkNames }

/**
 * The PC's own part of Siren 링크. A PC opens no port and is not announced, unless the user lets other PCs find it ([LISTEN]):
 * Windows asks about a program that opens one. It finds the others and dials them, which is enough with phones and tablets.
 */
internal class PcLink(private val app: PcApp, private val net: LinkNet) : LinkHost {
    override val spotify get() = app.connect
    // (the player in use: with Soloist the web player has none)
    override val spotifyDevice get() = app.device.deviceId.orEmpty()
    override val spotifyName get() = Pc.connectName
    override val awake get() = true
    // (in the tray too: what plays there is to be found)
    override val onScreen get() = true
    override val listens get() = app.prefs.getBoolean(LISTEN, false)
    // (to an address nobody has; nothing is sent)
    override val address: InetAddress? get() = DatagramSocket().use { it.connect(InetAddress.getByName("192.0.2.1"), 9); it.localAddress }.takeUnless { it.isAnyLocalAddress || it.isLoopbackAddress }
    override fun name() = Pc.name.ifEmpty { "PC" }
    override val form get() = DeviceForm.Form.PC
    // (the lowest there is: where both could dial it is this one, so a firewall that lets nobody in stands in nobody's way)
    override val idStart get() = "0000"
    override fun permitted() = true
    override fun onYtm(title: String, artist: String, durationMs: Long): YtmItem? =
        (app.sameSong.onYtm(YtmFallback.Want("link:$title|$artist", title, artist, durationMs)) as? YtmFallback.Found.Song)?.item
    override val volume get() = app.loud.level().let { if (it < 0f) -1 else (it * 100f).roundToInt() }
    override fun setVolume(percent: Int) = app.loud.set(percent / 100f, true)
    override fun followVolume(changed: (() -> Unit)?) { app.loud.heard = changed }
    override fun file(song: LocalSong) = app.folders.file(song.trackId.value)?.let { File(it.file) }?.takeIf { it.isFile }?.let { LentFile.Path(it.name.wire(), it.path.wire()) }
    override fun picture(song: LocalSong) = song.art.takeIf { it.isNotEmpty() }?.let { app.folders.picture(it, 1200) }
    override fun words(song: LocalSong) = app.folders.file(song.trackId.value)?.let { OwnWords.beside(File(it.file)) }
    override val handover: HandoverHost = PcHandover(app)
    override val room get() = app.kept.room
    override fun keep(song: KeptFile) = app.kept.keep(song)
    override fun kept() = app.kept.read()
    // (Windows gives a name announced again another one while it still holds the first: that is no sign of a second Siren with this id)
    override fun names(core: () -> SirenLink, taken: () -> Unit) = net.names(app.main, core)

    companion object {
        /** The user lets other PCs find this one. */
        const val LISTEN = "link_listen"
    }
}

/** The PC's own part of a handover of sign-ins ([com.oneuibook.siren.next.link.Handover]). */
private class PcHandover(private val app: PcApp) : HandoverHost {
    // (not the player's own sign-in, or the player here would have to begin anew)
    override fun openSpotify(address: String) = app.spotifyOpen.signInOther(address, app.getString(R.string.pc_sign_in_title)) { back ->
        val h = app.link.handover
        if (back == null || !h.returned(Uri.parse(back))) app.main.post { h.leftSpotify() }
    }
    override fun closeSpotify() = app.spotifyOpen.endOther()
    override fun spotifyGoes() = app.account.goes()
    override fun spotifyCame() = app.account.came()
    override fun keysCame() = app.findLyricsAgain()
    // (as on the phone, in the test app only)
    override val web: HandoverHost.WebSession? = if (TEST_APP) app.spotifyOpen.passing else null
}
