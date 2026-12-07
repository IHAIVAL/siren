package com.oneuibook.siren.next.apple

import org.json.JSONObject

/**
 * What [ApplePlayback] needs of Apple's web player page ([AppleMusic] in the app; a made-up page in tests): is someone
 * signed in, wait for its MusicKit, and its commands (the cases of [AppleMusic]'s script).
 */
interface ApplePage {
    val authorized: Boolean
    /** Runs [r] once the page's MusicKit is there (at once if it is). */
    fun whenReady(r: () -> Unit)
    /** Calls the page; [cb] gets the answer's data, or an error. */
    fun command(name: String, arg: Any?, cb: ((JSONObject?, String?) -> Unit)?)
}
