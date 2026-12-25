package com.oneuibook.siren.next.link

import android.content.pm.PackageManager
import android.os.Build
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Server
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.output.of
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.spotify.localDeviceName

/** The phone's (and tablet's) own part of Siren 링크. */
private class PhoneLink(private val app: SirenApp) : LinkHost {
    override val spotify get() = app.spotify
    override val spotifyDevice get() = SpotifyWebDevice.deviceId.orEmpty()
    override val awake get() = app.dormant.awake
    override val onScreen get() = app.onScreen
    override val listens get() = true
    override fun name() = DeviceNames.localDeviceName(app)
    override val form get() = DeviceForm.of(app)
    override fun permitted() = Build.VERSION.SDK_INT < 37 || app.checkSelfPermission(Link.PERMISSION) == PackageManager.PERMISSION_GRANTED
    override fun onYtm(title: String, artist: String, durationMs: Long) = app.ytmSame(title, artist, durationMs)
    override fun names(core: () -> SirenLink, taken: () -> Unit) = Nearby(app, app.main, core, taken)
}

fun Link(app: SirenApp): Link = Link(app, PhoneLink(app))

/** The servers of 내 기기 음악 ([com.oneuibook.siren.next.net.NetMusic]). */
private class PhoneServers(private val app: SirenApp) : LinkShare.Servers {
    override fun told(changed: (String) -> Unit) { app.net.changed = changed }
    override fun all() = app.net.shared.servers().map { it.core() }
    override fun stamps() = app.net.shared.stamps()
    override fun put(s: Server, at: Long) = app.net.shared.put(NetServer.of(s), at)
    override fun drop(id: String, at: Long) = app.net.shared.drop(id, at)
}

fun LinkShare(app: SirenApp): LinkShare = LinkShare(app, { app.link }, { app.lyricPins }, PhoneServers(app))
