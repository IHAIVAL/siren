package com.oneuibook.siren.next.spotify

/** The web player that reads Spotify's own pages: the PC app says whether it is signed in and opens its sign-in. */
object SpotifyOpen {
    const val PREF = "spotify_open_fallback"
    @Volatile var signed: () -> Boolean = { true }
    fun signedIn(): Boolean = signed()
    @Suppress("UNUSED_PARAMETER") fun signIn(a: android.app.Activity, done: () -> Unit) {}
}
