package com.oneuibook.siren.next.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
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
import com.oneuibook.siren.next.playback.BudsSigns
import com.oneuibook.siren.next.playback.PlayerVolume
import com.oneuibook.siren.next.playback.RemoteCard
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.spotify.localDeviceName
import java.net.Inet4Address
import java.net.InetAddress

/** The phone's (and tablet's) own part of Siren 링크. */
private class PhoneLink(private val app: SirenApp) : LinkHost {
    override val spotify get() = app.spotify
    override val spotifyDevice get() = app.spotify.ownId.orEmpty()
    override val spotifyName get() = app.spotify.ownName
    override val awake get() = app.dormant.awake
    override val onScreen get() = app.onScreen
    // (after a pause Media3 keeps the session's service for [RemoteCard.PAUSED_MS], by a timer that stands still while the phone sleeps: counted here)
    override val stays get() = StayOn.up || BudsSigns.inFront &&
        SystemClock.elapsedRealtime() - app.store.value.playback.reportedAtMs < RemoteCard.PAUSED_MS
    override fun stayOn(want: Boolean) = StayOn.look(app, want)
    private val awakeToLend by lazy {
        app.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "siren:lend")?.apply { setReferenceCounted(false) }
    }
    override fun lending() { runCatching { awakeToLend?.acquire(LEND_MS) } }
    override val listens get() = true
    override val address: InetAddress? get() {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION") val all = cm.allNetworks
        val near = all.filter { n -> cm.getNetworkCapabilities(n)?.let { !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && (it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) } == true }
        return near.firstNotNullOfOrNull { n -> cm.getLinkProperties(n)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address } }
    }
    override fun name() = DeviceNames.localDeviceName(app)
    override val form get() = DeviceForm.of(app)
    override fun permitted() = Build.VERSION.SDK_INT < 37 || app.checkSelfPermission(Link.PERMISSION) == PackageManager.PERMISSION_GRANTED
    override fun onYtm(title: String, artist: String, durationMs: Long) = app.ytmSame(title, artist, durationMs)
    override val volume get() = PlayerVolume.percent(PlayerVolume.level(app))
    override fun setVolume(percent: Int) = PlayerVolume.set(app, percent / 100f, true)
    private var loud: BroadcastReceiver? = null
    override fun followVolume(changed: (() -> Unit)?) {
        loud?.let { runCatching { app.unregisterReceiver(it) } }
        loud = changed?.let {
            object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = it() }.also { r ->
                runCatching { app.registerReceiver(r, IntentFilter(PlayerVolume.CHANGED), if (Build.VERSION.SDK_INT >= 33) Context.RECEIVER_NOT_EXPORTED else 0) }
            }
        }
    }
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

/** Long enough for a song's file to go over the Wi-Fi; the next song asks anew. */
private const val LEND_MS = 20_000L

fun Link(app: SirenApp): Link = Link(app, PhoneLink(app))

fun LinkShare(app: SirenApp): LinkShare = LinkShare(app, { app.link }, { app.lyricPins })
