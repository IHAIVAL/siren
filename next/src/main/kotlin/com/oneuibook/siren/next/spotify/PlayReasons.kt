package com.oneuibook.siren.next.spotify

import java.util.Locale

/**
 * 2.0.0 item 24 E4: why Spotify refused a play, a skip or a transfer, in the user's words instead of its English reason
 * ("재생 요청 실패 (403 UNKNOWN)"). Spotify's reasons are listed in its Web API reference (player error reasons); a
 * "Restriction violated" message comes with UNKNOWN when the device refuses the command. Null: not known, the raw
 * code and reason are shown as before.
 */
object PlayReasons {
    /**
     * [REFUSED] (2.10.3): this phone's own player refused a command ("The operation is not allowed"). [LOST_LIST]
     * (2.11.1): this phone's own player has no song loaded any more ("Cannot perform operation; no list was loaded.",
     * user 12-15 "갑자기 소리 안나", after leaving the Wi-Fi): the song is played on it again ([SpotifyPlayback.relist]).
     */
    enum class Kind { NOT_CONTROLLABLE, PREMIUM, RATE_LIMITED, NO_DEVICE, CANT_PLAY_THIS, NO_MORE_SONGS, SIGNED_OUT, REFUSED, LOST_LIST }

    fun kind(code: Int, reason: String, message: String = ""): Kind? {
        val r = reason.uppercase(Locale.ROOT)
        val m = message.lowercase(Locale.ROOT)
        return when {
            code == 401 -> Kind.SIGNED_OUT
            code == 429 || r == "RATE_LIMITED" -> Kind.RATE_LIMITED
            r == "PREMIUM_REQUIRED" || "premium" in m -> Kind.PREMIUM
            r == "DEVICE_NOT_CONTROLLABLE" || r == "REMOTE_CONTROL_DISALLOW" || "restriction violated" in m || "not controllable" in m -> Kind.NOT_CONTROLLABLE
            r == "NO_ACTIVE_DEVICE" -> Kind.NO_DEVICE
            r == "CONTEXT_DISALLOW" || r == "ENDLESS_CONTEXT" || r == "NO_SPECIFIC_TRACK" -> Kind.CANT_PLAY_THIS
            r == "NO_NEXT_TRACK" || r == "NO_PREV_TRACK" -> Kind.NO_MORE_SONGS
            "operation is not allowed" in m -> Kind.REFUSED
            "no list was loaded" in m -> Kind.LOST_LIST
            else -> null
        }
    }

    /**
     * 2.10.3 (user 12-14 "The operation is not allowed 토스트는?"): an error of this phone's own player while it is not the
     * one playing (playback just moved to another device, and a command crossed it) is logged, not shown: the song plays
     * on where it went. 2.11.1 (user 12-15 screenshots: "Authentication failed" over the home screen and other apps again
     * and again while the Spotify app played): its sign-in errors too, while it plays nothing; a play asked here that
     * fails still says why.
     */
    fun quietPlayerError(kind: String, playingHere: Boolean): Boolean =
        !playingHere && (kind == "playback_error" || kind == "authentication_error")
}
