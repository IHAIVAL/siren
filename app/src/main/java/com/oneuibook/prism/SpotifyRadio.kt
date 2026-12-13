package com.oneuibook.prism

/**
 * Song and artist radio (user 2026-12-02, picked from the Web API / web player gap list: "곡·아티스트 라디오").
 *
 * The developer API lost its recommendations (Nov 2024), so the radio is Spotify's own: the playlist its web player's
 * "Go to song radio" makes ([SpotifyOpen.radioPlaylist], asked inside the hidden web player page with the page's own
 * session). When the page cannot make one, the artist's own "<artist> Radio" playlist by Spotify is looked up by a playlist
 * search instead. The radio then plays like any playlist (Connect play command with the playlist as context) and its page
 * opens.
 */
object SpotifyRadio {
    @Volatile private var busy = false

    /**
     * Starts the radio for [seedUri] (`spotify:track:…` or `spotify:artist:…`); [name] names the radio ("<name> Radio"),
     * [artist] is the artist whose own radio stands in when Spotify makes none for the seed.
     */
    @JvmStatic fun start(m: MainActivity, seedUri: String?, name: String?, artist: String?) {
        if (seedUri.isNullOrEmpty() || busy) return
        if (!Spotify.loggedIn()) { Player.toast(R.string.login_needed); return }
        busy = true
        Player.toast(R.string.radio_making)
        Spotify.IO.execute {
            val id = try { find(seedUri, artist) } catch (_: Exception) { null }
            Spotify.MAIN.post {
                busy = false
                if (id == null) { Player.toast(R.string.radio_failed); return@post }
                val uri = "spotify:playlist:$id"
                val title = m.getString(R.string.radio_title, (name ?: artist).orEmpty().ifEmpty { "Spotify" })
                Player.setSource(uri, title, -1)
                Player.playContext(uri, null, null)
                m.openUri(uri, title)
            }
        }
    }

    /** The radio playlist's id: Spotify's radio for the seed, else the artist's own radio playlist. Off the main thread. */
    @JvmStatic fun find(seedUri: String, artist: String?): String? {
        Spotify.fixtures?.let { f -> return SpotifyOpenMap.radioId(f.apply("RADIO $seedUri")?.toString()) ?: artistRadio(artist) }
        SpotifyOpen.radioPlaylist(seedUri)?.let { return it }
        return artistRadio(artist)
    }

    /** Spotify's "<artist> Radio" playlist, by a playlist search (web player first; the search filter is not applied). */
    private fun artistRadio(artist: String?): String? {
        val a = artist?.trim().orEmpty()
        if (a.isEmpty()) return null
        val path = "/search?type=playlist&limit=10&q=" + Spotify.enc("$a radio")
        val web = try { SpotifyOpen.get(path) } catch (_: Exception) { null }
        SpotifyOpenMap.pickArtistRadio(web, a)?.let { return it }
        val api = try { Spotify.call("GET", path, null) } catch (_: Exception) { null }
        return SpotifyOpenMap.pickArtistRadio(api, a)
    }
}
