package com.oneuibook.siren.next.spotify

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** C6 (Prism DeviceNames): Connect devices and this phone by their official names, not model codes. */
@RunWith(RobolectricTestRunner::class)
class DeviceNamesTest {
    @Test fun modelCodesBecomeNames() {
        assertEquals("Galaxy Z Fold6", DeviceNames.resolve("SM-F956N", ko = false))
        assertEquals("갤럭시 Z 폴드6", DeviceNames.resolve("SM-F956N", ko = true))
        assertEquals("Galaxy S26 Ultra", DeviceNames.resolve("Samsung SM-S948N", ko = false))
        assertEquals("LG gram 16", DeviceNames.resolve("16Z90S-G.AA7BK", ko = false))
        assertEquals("ASUS Zenbook", DeviceNames.resolve("UX3405MA", ko = false))
        assertEquals("Samsung SM-X999", DeviceNames.resolve("SM-X999", "samsung", ko = false))
        assertEquals("Living room TV", DeviceNames.resolve("Living room TV", ko = false))
        assertEquals("", DeviceNames.resolve("unknown", ko = false))
    }

    @Test fun connectListUsesThemButKeepsSirenNames() {
        val d = SpotifyMapping.device(JSONObject("""{"id":"1","name":"SM-F956N","type":"Smartphone"}"""))!!
        assertTrue(d.name, d.name == "Galaxy Z Fold6" || d.name == "갤럭시 Z 폴드6")
        val own = SpotifyMapping.device(JSONObject("""{"id":"2","name":"Siren Next (SM-F956N)","type":"Smartphone"}"""))!!
        assertEquals("Siren Next (SM-F956N)", own.name)
        assertEquals("the official app stays hidden", listOf("2"), SpotifyMapping.visibleDevices(listOf(d, own)).map { it.id })
    }
}
