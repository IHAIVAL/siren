package com.oneuibook.siren.next.desktop.screens.settings

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.SpotifyOpen

/** Spotify's web player, read unseen ([SpotifyOpen]); turned off, its page goes at once. */
internal fun spotifyWebRows(): List<Settings> = listOf(Settings(null,
    Setting.Switch(SpotifyOpen.PREF, true, R.string.open_fallback, R.string.open_fallback_note) { if (!it) SpotifyOpen.rest() }))
