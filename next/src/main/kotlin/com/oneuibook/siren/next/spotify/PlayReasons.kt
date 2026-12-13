package com.oneuibook.siren.next.spotify

import java.util.Locale

/**
 * 2.0.0 item 24 E4: why Spotify refused a play, a skip or a transfer, in the user's words instead of its English reason
 * ("재생 요청 실패 (403 UNKNOWN)"). Spotify's reasons are listed in its Web API reference (player error reasons); a
 * "Restriction violated" message comes with UNKNOWN when the device refuses the command. Null: not known, the raw
 * code and reason are shown as before.
 */
object PlayReasons {
    enum class Kind { NOT_CONTROLLABLE, PREMIUM, RATE_LIMITED, NO_DEVICE, CANT_PLAY_THIS, NO_MORE_SONGS, SIGNED_OUT }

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
            else -> null
        }
    }
}
