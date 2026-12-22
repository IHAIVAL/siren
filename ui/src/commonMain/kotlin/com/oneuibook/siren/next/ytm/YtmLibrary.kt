package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.YtmList

/**
 * The signed-in account's library on YouTube Music (YTM mode, docs/YTM_MODE.md): liked songs, saved playlists, albums
 * and artists, the account's name and picture, and the playlist edits behind ＋. Blocking: call from a worker thread.
 * Every call needs [YtmAuth] signed in; signed out the lists are empty and the edits throw [YtmError] 401.
 */
class YtmLibrary(private val catalog: YtmCatalog) {
    val signedIn: Boolean get() = catalog.signedIn

    fun likedSongs(limit: Int = 2000): List<YtmItem> = catalog.library(YtmList.LIKED_SONGS, limit)
    fun playlists(limit: Int = 500): List<YtmItem> = catalog.library(YtmList.PLAYLISTS, limit)
    fun albums(limit: Int = 500): List<YtmItem> = catalog.library(YtmList.ALBUMS, limit)
    fun artists(limit: Int = 500): List<YtmItem> = catalog.library(YtmList.ARTISTS, limit)

    /** The account's name and picture (account menu), also kept in [YtmAuth]; null when it could not be read. */
    fun account(): YtmAuth.Account? = catalog.profile()?.also { YtmAuth.setProfile(it.name, it.photo) }

    /** Adds [videoId] to the account's playlist [playlist] (a browse id or a plain id). */
    fun addToPlaylist(playlist: String, videoId: String) = catalog.addToPlaylist(playlist, videoId)

    /** A new private playlist named [title] holding [videoIds]; its id ("PL…"), "" when YouTube did not say. */
    fun createPlaylist(title: String, videoIds: List<String> = emptyList()): String = catalog.createPlaylist(title, videoIds)
}
