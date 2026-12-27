package com.oneuibook.siren.next.desktop.app

import android.net.Uri
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.SpotifyPc
import com.oneuibook.siren.next.desktop.main
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source

/** The Spotify account on this PC: its sign-in over the hidden page, and what that page asks of it. */
class PcSpotifyAccount(private val app: PcApp) {
    val backend: SpotifyPc.Backend = object : SpotifyPc.Backend {
        override val signedIn: Boolean get() = app.auth.loggedIn
        override fun token(): String = app.auth.token()
        override fun expire() = app.auth.expire()
        /** (401: [com.oneuibook.siren.next.spotify.SpotifyAuth] let the tokens go already; a logout here would hide "sign in again") */
        override fun refused() { app.main.post { app.browse.refresh++; app.device.signOut() } }
        override fun returned(address: String) {
            runCatching { app.auth.handleRedirect(Uri.parse(address)) }.fold({ app.main.post(::came) }) { e ->
                app.main.post { app.spotify.signOut() }
                // (said no on Spotify's page: nothing to tell)
                if ((e as? ApiError)?.reason != "login" || "denied" !in e.message.orEmpty()) app.say(app.getString(R.string.pc_sign_in_failed, (e as? ApiError)?.message ?: e.javaClass.simpleName))
            }
        }
    }

    /** Signed in, on Spotify's page or from another device. The window's thread. */
    fun came() {
        app.browse.refresh++
        app.browse.loadProfile()
        if (!app.browse.unified) app.browse.pickSource(Source.SPOTIFY)
        app.device.signedIn()
    }

    /** Another account may be the next one here: what is of this one goes. */
    fun goes() = app.browse.logout(::gone)

    /** Signed out: nothing of Spotify's plays here any more. */
    fun gone() {
        app.device.signOut()
        app.store.update { if (it.track?.id?.source == Source.SPOTIFY) PlayerState() else it }
    }

    /** Opens Spotify's sign-in; false: no Client ID to do it with yet. */
    fun signIn(): Boolean {
        if (!app.auth.configured) return false
        if (app.spotify.step == SpotifyPc.Step.NO_ENGINE) app.say(app.getString(R.string.pc_no_webview))
        else runCatching { app.auth.authorizeUrl() }.onSuccess { app.spotify.signIn(it, app.getString(R.string.pc_sign_in_title)) }.onFailure { app.say("${it.message}") }
        return true
    }
}
