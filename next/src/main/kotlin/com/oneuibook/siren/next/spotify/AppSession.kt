package com.oneuibook.siren.next.spotify

/*
 * The Spotify app's media session was followed through notification access (SpotifyAppSession). Removed 12-05: a
 * notification listener makes Play Protect block the sideloaded install ("민감한 정보에 대한 액세스", user "안뜨게 해줘").
 * Kept as the seam SpotifyPlayback and its tests use; the app passes AppSession.NONE.
 */
/** The Spotify app's own media session as the controller sees it (the real one on a phone, a fake in tests). */
interface AppSession {
    /** The session plays or holds a song (here or on another device). */
    val live: Boolean
    val title: String?
    val playing: Boolean
    /** Its position now (ms), or -1. */
    fun position(): Long
    fun play(): Boolean
    fun pause(): Boolean
    fun next(): Boolean
    fun previous(): Boolean
    fun seek(ms: Long): Boolean

    /** The session names [title] (the song the player shows): its play state and position are that song's. */
    fun names(title: String?): Boolean = live && title != null && this.title?.trim()?.equals(title.trim(), ignoreCase = true) == true

    companion object {
        val NONE = object : AppSession {
            override val live = false
            override val title: String? = null
            override val playing = false
            override fun position() = -1L
            override fun play() = false
            override fun pause() = false
            override fun next() = false
            override fun previous() = false
            override fun seek(ms: Long) = false
        }
    }
}
