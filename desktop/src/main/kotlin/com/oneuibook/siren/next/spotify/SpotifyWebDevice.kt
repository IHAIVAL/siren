package com.oneuibook.siren.next.spotify

/** Spotify's own web player inside this app, as the phone's [SpotifyPlayback] knows it: a device with a name on Spotify Connect. */
abstract class SpotifyWebDevice : InAppDevice {
    /** "" before it has one. */
    abstract override val connectName: String

    companion object { const val NAME_PREFIX = "Siren" }
}
