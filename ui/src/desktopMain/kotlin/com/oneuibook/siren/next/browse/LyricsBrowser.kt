package com.oneuibook.siren.next.browse

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.lyrics.LyricsLink

/** The phone finds a page of lyrics in a browser of its own, with a button that links it. On the PC that is a window the app puts in ([window]). */
object LyricsBrowser {
    /** Opens at an address. False: it cannot; the rest is as [LyricsBrowser.open]'s. */
    fun interface Opener { fun open(address: String, accent: Int, link: (url: String, html: String?) -> LyricsLink.Outcome, done: () -> Unit, reading: () -> Unit): Boolean }

    @Volatile var window: Opener? = null

    fun activity(c: Context): Context? = c

    /** [link] is asked off the window's thread, [done] and [reading] are called on it. */
    fun open(c: Context, words: String, accent: Int, link: (url: String, html: String?) -> LyricsLink.Outcome, done: () -> Unit, reading: () -> Unit): Boolean {
        val address = LyricsPages.searchUrl(words, c.getString(R.string.lyrics_hook_search_word))
        return window?.open(address, accent, link, done, reading) ?: outside(c, address)
    }

    /** In the user's own browser: they copy the page's address and paste it. */
    fun outside(c: Context, address: String): Boolean = runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) }.isSuccess
}
