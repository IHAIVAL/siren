package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.playback.SongVideos

/** The phone's part of [YtmVideos]: its hardware decoders, and the network the pictures are fetched over. */
object PhoneVideos {
    fun of(app: SirenApp, prefs: SharedPreferences): SongVideos =
        YtmVideos.of(app, prefs, YtmVideos.Device(H264, { PictureDecoders.vp9 != null }) { film, _ -> HardwarePictures(film) }) { res -> app.say(app.getString(res)) }.also { follow(app, it) }

    /** Every phone decodes it with ease, but it is large above this. */
    private const val H264 = 720

    /** Whether the network in use asks for money, as it changes; none: as if it did. */
    private fun follow(app: SirenApp, videos: SongVideos) {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, c: NetworkCapabilities) {
                    videos.metered = !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                }
                override fun onLost(network: Network) { videos.metered = true }
            }, app.main)
        }
    }
}
