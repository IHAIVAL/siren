package com.oneuibook.siren.next.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 2.0.0 item 24 E4: Spotify's refusal reasons said in words; unknown ones keep their code. */
class PlayReasonsTest {
    @Test fun reasonsInWords() {
        assertEquals(PlayReasons.Kind.NOT_CONTROLLABLE, PlayReasons.kind(403, "UNKNOWN", "Player command failed: Restriction violated"))
        assertEquals(PlayReasons.Kind.NOT_CONTROLLABLE, PlayReasons.kind(403, "DEVICE_NOT_CONTROLLABLE"))
        assertEquals(PlayReasons.Kind.PREMIUM, PlayReasons.kind(403, "PREMIUM_REQUIRED"))
        assertEquals(PlayReasons.Kind.RATE_LIMITED, PlayReasons.kind(429, "rate"))
        assertEquals(PlayReasons.Kind.SIGNED_OUT, PlayReasons.kind(401, ""))
        assertEquals(PlayReasons.Kind.NO_DEVICE, PlayReasons.kind(404, "NO_ACTIVE_DEVICE"))
        assertEquals(PlayReasons.Kind.CANT_PLAY_THIS, PlayReasons.kind(403, "CONTEXT_DISALLOW"))
        assertEquals(PlayReasons.Kind.NO_MORE_SONGS, PlayReasons.kind(403, "NO_NEXT_TRACK"))
        assertNull(PlayReasons.kind(500, "UNKNOWN", "Server error"))
    }

    /** 2.10.3 (user 12-14 "The operation is not allowed 토스트는?"): said in words; not shown at all when not playing here. */
    @Test fun ownPlayerRefusal() {
        assertEquals(PlayReasons.Kind.REFUSED, PlayReasons.kind(0, "", "The operation is not allowed."))
        assertEquals(true, PlayReasons.quietPlayerError("playback_error", playingHere = false))
        assertEquals(false, PlayReasons.quietPlayerError("playback_error", playingHere = true))
        assertEquals(false, PlayReasons.quietPlayerError("account_error", playingHere = false))
        // (2.11.1, user 12-15: "Authentication failed" over other apps while the Spotify app played)
        assertEquals(true, PlayReasons.quietPlayerError("authentication_error", playingHere = false))
        assertEquals(false, PlayReasons.quietPlayerError("authentication_error", playingHere = true))
    }
}
