package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.spotify.SpotifyOpen

/** Spotify's web player, read unseen ([SpotifyOpen]); turned off, its page goes at once. And who is signed in to it, for the Canvases. */
internal fun spotifyWebRows(app: PcApp): List<Settings> = listOf(Settings(null,
    Setting.Switch(SpotifyOpen.PREF, true, R.string.open_fallback, R.string.open_fallback_note) { if (!it) SpotifyOpen.rest() },
    Setting.Own(R.string.open_signin, R.string.pc_web_login_note, R.string.pc_canvas, R.string.logout) { WebAccount(app) }))

@Composable
private fun WebAccount(app: PcApp) {
    val web = app.spotifyOpen
    val signed by web.signedIn.collectAsState()
    SettingRow(stringResource(R.string.open_signin), stringResource(if (signed) R.string.open_signed_in else R.string.open_signed_out) + "\n" + stringResource(R.string.pc_web_login_note)) {
        if (signed) WordButton(stringResource(R.string.logout)) { web.signOut() }
        else WordButton(stringResource(R.string.pc_web_login)) {
            if (!web.ready()) app.say(app.getString(R.string.pc_no_webview))
            else web.signIn(app.getString(R.string.open_signin), { app.say(app.getString(R.string.signin_social_blocked)) }) { app.say(app.getString(R.string.pc_web_login_failed, it)) }
        }
    }
}
