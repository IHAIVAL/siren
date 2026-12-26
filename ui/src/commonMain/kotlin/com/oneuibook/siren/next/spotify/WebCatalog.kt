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

    /**
     * (API_MIN_PLAN B2) As [ask] quick, but a page still starting is waited for, up to [ms]: the developer API is asked
     * only when the page could not answer by then. Off the main thread.
     */
    fun askSoon(path: String, ms: Long): JSONObject? = ask(path, true)

    /**
     * [askSoon] would wait now: the page is still coming up, or learning a query [path] needs (asked, a page not started
     * yet is started). False: it answers, or gives up, at once.
     */
    fun waits(path: String): Boolean = false

    /** The page is up and knows the queries [path] needs: asked now, it answers without a wait. */
    fun ready(path: String): Boolean = usable()

    /** The id of Spotify's radio playlist for a song or artist uri, or null. */
    fun radio(seedUri: String): String?

    /** A song's 30 seconds for the preview feed: [url] is where they are, null when Spotify has none for it. */
    class Preview(@JvmField val url: String?)

    /**
     * Where Spotify's public embed page of the song has its 30 seconds (an address the core may fetch, asked without the
     * account), or null when it could not be asked (to be asked again). Blocks: off the main thread only.
     */
    fun preview(trackId: String): Preview? = null

    /**
     * (API_MIN_PLAN B1) The app came on screen ([on]) or left it: on screen the page is started at once and kept, so the
     * first wave of a screen's questions finds it up; off screen it is let go after a while without questions.
     */
    fun foreground(on: Boolean) {}
}
