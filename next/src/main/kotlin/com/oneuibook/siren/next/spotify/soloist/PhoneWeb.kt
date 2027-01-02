package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyWebDevice

/** What the phone's web player tells, for [to]. */
fun SpotifyWebDevice.tells(to: InAppListener) {
    listener = object : SpotifyWebDevice.Listener {
        override fun onReady(deviceId: String) = to.onReady(deviceId)
        override fun onState(state: SdkState) = to.onState(state)
        override fun onNoState() = to.onNoState()
        override fun onError(kind: String, message: String) = to.onError(kind, message)
    }
}

/** The phone's web player ([SpotifyWebDevice]) as [OneSpotifyDevice] needs it. */
class PhoneWeb(private val app: Context) : InAppWeb, InAppDevice by SpotifyWebDevice {
    override var listener: InAppListener = object : InAppListener {}
        set(l) { field = l; SpotifyWebDevice.tells(l) }
    override val resting: Boolean get() = SpotifyWebDevice.off
    override val connecting: Boolean get() = SpotifyWebDevice.connecting
    override fun rest() = SpotifyWebDevice.goOff()
    override fun connect() = SpotifyWebDevice.comeBack(app)
    // (the page that is there stays, as ever: it only has no token any more)
    override fun signOut() { if (SpotifyWebDevice.off) SpotifyWebDevice.comeBack(app) }
    override fun setLevel(k: Float) = SpotifyWebDevice.setLevel(k)
    override fun close() = SpotifyWebDevice.stop()
}
