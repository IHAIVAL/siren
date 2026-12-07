package com.oneuibook.siren.next.browse

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** User 12-07 "웹 로그인하니까 됨. 이거 필수로 하게 만들자": when the web player's sign-in card covers the app. */
class WebGateTest {
    @Test fun theCardCoversTheAppOnlyWhileConnectedWithoutTheWebSession() {
        assertTrue(WebGate.shows(loggedIn = true, required = true, signed = false, later = false))
        // first the developer app's connection (setup steps 1–4), then this one
        assertFalse(WebGate.shows(loggedIn = false, required = true, signed = false, later = false))
        assertFalse(WebGate.shows(loggedIn = true, required = true, signed = true, later = false))
        // the web player switched off in Settings, or put off this time after failed sign-ins
        assertFalse(WebGate.shows(loggedIn = true, required = false, signed = false, later = false))
        assertFalse(WebGate.shows(loggedIn = true, required = true, signed = false, later = true))
        assertTrue(WebGate.LATER_AFTER >= 2)
    }
}
