package com.oneuibook.siren.next.link

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.KeptFile
import com.oneuibook.siren.next.core.ffi.LentFile
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalArt
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.output.of
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.spotify.localDeviceName

/** The phone's (and tablet's) own part of Siren 링크. */
private class PhoneLink(private val app: SirenApp) : LinkHost {
    override val spotify get() = app.spotify
    override val spotifyDevice get() = SpotifyWebDevice.deviceId.orEmpty()
    override val spotifyName get() = SpotifyWebDevice.connectName
    override val awake get() = app.dormant.awake
    override val onScreen get() = app.onScreen
    override val listens get() = true
    override fun name() = DeviceNames.localDeviceName(app)
    override val form get() = DeviceForm.of(app)
    override fun permitted() = Build.VERSION.SDK_INT < 37 || app.checkSelfPermission(Link.PERMISSION) == PackageManager.PERMISSION_GRANTED
    override fun onYtm(title: String, artist: String, durationMs: Long) = app.ytmSame(title, artist, durationMs)
    override fun file(song: LocalSong): LentFile? {
        val uri = Uri.parse(song.uri)
        val name = app.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: return null
        return app.contentResolver.openFileDescriptor(uri, "r")?.let { LentFile.Open(name.wire(), it.detachFd()) }
    }
    override fun picture(song: LocalSong) = song.art.takeIf { it.isNotEmpty() }?.let { LocalArt.load(app, it, 1200) }
    override fun words(song: LocalSong) = app.keptSongs.words(song.trackId.value)
    override val room get() = app.keptSongs.room
    override fun keep(song: KeptFile) = app.keptSongs.keep(song)
    override fun kept() = app.keptSongs.read()
    override val handover: HandoverHost = PhoneHandover(app)
    override fun names(core: () -> SirenLink, taken: () -> Unit) = Nearby(app, app.main, core, taken)
}

fun Link(app: SirenApp): Link = Link(app, PhoneLink(app))

fun LinkShare(app: SirenApp): LinkShare = LinkShare(app, { app.link }, { app.lyricPins })
