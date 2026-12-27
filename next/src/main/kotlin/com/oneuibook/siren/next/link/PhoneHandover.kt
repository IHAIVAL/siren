package com.oneuibook.siren.next.link

import android.content.Intent
import android.net.Uri
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.settings.SignIns
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.state.PlayerState

/** The phone's own part of a handover of sign-ins ([Handover]). */
internal class PhoneHandover(private val app: SirenApp) : HandoverHost {
    // (the browser, as this phone's own sign-in: MainActivity gets what comes back)
    override fun openSpotify(address: String) = runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    override fun spotifyGoes() = app.browse.logout { app.store.update { PlayerState() } }
    override fun spotifyCame() {
        app.spotifyCame()
        app.browse.refresh++
        app.browse.loadProfile()
    }
    override fun keysCame() = app.lyrics.reset(app.store.value, true)

    /** In the test app only, until a phone and a PC have shown that Spotify lets a session be used on both (docs/ACCOUNT_HANDOVER_PLAN.md 5, H3). */
    override val web: HandoverHost.WebSession? = if (!BuildConfig.TEST_APP) null else object : HandoverHost.WebSession {
        override val there get() = SpotifyOpen.signedIn()
        override fun read(then: (SignIns.Web?) -> Unit) = then(SpotifyOpen.session())
        override fun put(s: SignIns.Web, then: (Boolean) -> Unit) = SpotifyOpen.takeSession(s, then)
    }
}
