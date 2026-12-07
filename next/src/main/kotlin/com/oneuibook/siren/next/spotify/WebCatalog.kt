package com.oneuibook.siren.next.spotify

import org.json.JSONObject

/**
 * Spotify's web player as a second way to read the catalog (0.20.0's SpotifyOpen, PORT_PLAN P6): what [SpotifyBrowse]
 * needs of it, so the order of asking can be tested with a made-up one. Network and waits: off the main thread only.
 */
interface WebCatalog {
    /** It can answer this developer-API [path] (a catalog GET, or signed in a library one) and is switched on. */
    fun handles(path: String): Boolean

    /** On, and the page has not failed lately. */
    fun usable(): Boolean

    /**
     * The answer for [path] in the developer API's shape, or null. [quick]: only when the page is already up and knows the
     * queries (otherwise null at once, the page starting for next time); not quick: waits for the page (up to ~30 s).
     */
    fun ask(path: String, quick: Boolean): JSONObject?

    /** The id of Spotify's radio playlist for a song or artist uri, or null. */
    fun radio(seedUri: String): String?

    /**
     * (API_MIN_PLAN B1) The app came on screen ([on]) or left it: on screen the page is started at once and kept, so the
     * first wave of a screen's questions finds it up; off screen it is let go after a while without questions.
     */
    fun foreground(on: Boolean) {}
}
