package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences

/** The PC app's one hidden page of open.spotify.com. */
object SpotifyOpen : WebOpen() {
    const val PREF = OpenReader.PREF

    /** For the shared screens, which offer the phone's sign-in for the user's lists where this is false: here it brings none of them ([account]). */
    fun signedIn(): Boolean = true
    @Suppress("UNUSED_PARAMETER") fun signIn(a: android.app.Activity, done: () -> Unit) {}
}

/**
 * The hidden open.spotify.com page on the PC ([OpenReader] is what it does, the phone's SpotifyOpen why there is one): a
 * page of the PC app's browser engine ([Maker]). Who is signed in there is the PC app's to know (its PcSpotifyOpen); it is done
 * for the Canvases, which the page tells nobody else of (user's card 2026-12-25), and the user's own lists are not read there.
 */
open class WebOpen : OpenReader() {
    /** The PC app's browser engine. */
    interface Maker {
        /** False: no page can be made now. */
        fun ready(): Boolean
        /** An empty hidden page that stays on [HOME]'s host; [first] runs before anything else in every document of it. */
        fun open(first: String, told: Told): OpenPage?
    }

    /** What a page says, on any thread. */
    interface Told {
        /** A message its scripts sent with `window.ipc.postMessage`. */
        fun said(message: String)
        /** It could not be made, or is gone. */
        fun gone()
    }

    @Volatile private var maker: Maker? = null

    /** Once, from the app. [m] null: no page is asked for any more. */
    fun init(p: SharedPreferences, m: Maker?) {
        prefs = p
        maker = m
    }

    /** Somebody signed in to the page, or out: this one goes, then [then] runs on the window's thread, and the next question has a new one. */
    fun anew(then: () -> Unit = {}) { MAIN.post { startOver(); then() } }

    override fun there(): Boolean = maker?.ready() == true
    override fun account(): Boolean = false
    // (a window may stand open all day: ten minutes unasked are enough, and then no list waits for the page to be there again)
    override val keptWhileSeen get() = false
    override val waitsForStart get() = false
    // (else it would stay as it is, neither asked nor started anew)
    override fun notUp() = lost()

    override fun open(): OpenPage? {
        val n = ++pages
        return maker?.open("$BRIDGE\n$hook", object : Told {
            override fun said(message: String) = heard(message)
            override fun gone() { MAIN.post { if (n == pages) lost() } }
        })
    }

    /** Which page is the newest: an older one's end is no news. */
    private var pages = 0

    internal fun heard(message: String) {
        val m = message.split('\t', limit = 5)
        if (m.size < 5) return
        when (m[1]) {
            "answer" -> answered(m[0], m[2].toIntOrNull() ?: return, m[3].toIntOrNull() ?: return, m[4])
            "learned" -> learned(m[0], m[2], m[3], m[4])
        }
    }

    private companion object {
        /** What the phone's WebView gives the page by itself: `SirenOpen`, over the engine's one way to say something. */
        val BRIDGE = """
(function(){
  if (window.SirenOpen) return;
  var ipc = window.ipc;
  function say() { ipc.postMessage(Array.prototype.map.call(arguments, function (a) { return a == null ? '' : String(a); }).join('\t')); }
  Object.defineProperty(window, 'SirenOpen', { value: Object.freeze({
    answer: function (n, id, status, body) { say(n, 'answer', id, status, body); },
    learned: function (n, op, hash, vars) { say(n, 'learned', op, hash, vars); }
  }) });
})();""".trimIndent()
    }
}
