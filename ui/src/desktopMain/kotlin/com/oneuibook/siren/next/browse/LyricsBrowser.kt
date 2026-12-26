package com.oneuibook.siren.next.browse

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.lyrics.LyricsLink
import java.net.URLEncoder

/** The phone finds a page of lyrics in a browser of its own, with a button that links it. On the PC the search opens in the user's browser, and they copy the page's address. */
object LyricsBrowser {
    fun activity(c: Context): Context? = c

    @Suppress("UNUSED_PARAMETER")
    fun open(c: Context, words: String, accent: Int, link: (url: String, html: String?) -> LyricsLink.Outcome, done: () -> Unit, reading: () -> Unit): Boolean =
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl(words, c.getString(R.string.lyrics_hook_search_word))))) }.isSuccess

    internal fun searchUrl(words: String, lyricsWord: String): String = "https://www.google.com/search?q=" + URLEncoder.encode((words.trim() + " " + lyricsWord).trim(), "UTF-8")
}
