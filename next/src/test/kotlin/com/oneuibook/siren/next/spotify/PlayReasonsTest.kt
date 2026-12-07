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
}
