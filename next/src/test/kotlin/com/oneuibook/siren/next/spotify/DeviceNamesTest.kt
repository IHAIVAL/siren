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

    /** What a PC's players are called: Spotify and older Sirens know the PCs by it, so it stays as it was made. */
    @Test fun aPcsNameOnConnect() {
        assertEquals("Siren PC", DeviceNames.pcConnectName(""))
        assertEquals("Siren PC (MY-LAPTOP)", DeviceNames.pcConnectName("MY-LAPTOP"))
        assertEquals("Siren PC (" + "a".repeat(32) + ")", DeviceNames.pcConnectName("a".repeat(32)))
        assertEquals("Siren PC (6167)", DeviceNames.pcConnectName("거실PC"))
        // (and back, but for the code)
        assertEquals("MY-LAPTOP", DeviceNames.pcOwnName("Siren PC (MY-LAPTOP)"))
        for (n in listOf("Siren PC (6167)", "Siren PC", "MY-LAPTOP", "Siren (MY-LAPTOP)")) assertEquals(null, DeviceNames.pcOwnName(n))
        assertTrue(Regex("Siren PC \\([0-9A-F]{4}\\)").matches(DeviceNames.pcConnectName("a".repeat(33))))
        for (n in listOf("", "MY-LAPTOP", "거실PC")) assertTrue(DeviceNames.isPcName(DeviceNames.pcConnectName(n)))
        for (n in listOf("Siren", "Siren (PC)", "Siren PCs", "Siren 테스트 (PC)")) assertTrue(n, !DeviceNames.isPcName(n))
    }

    @Test fun connectListUsesThemButKeepsSirenNames() {
        val d = deviceOf(JSONObject("""{"id":"1","name":"SM-F956N","type":"Smartphone"}"""))!!
        assertTrue(d.name, d.name == "Galaxy Z Fold6" || d.name == "갤럭시 Z 폴드6")
        val own = deviceOf(JSONObject("""{"id":"2","name":"Siren Next (SM-F956N)","type":"Smartphone"}"""))!!
        assertEquals("Siren Next (SM-F956N)", own.name)
        assertEquals("the official app stays hidden", listOf("2"), SpotifyMapping.visibleDevices(listOf(d, own)).map { it.id })
    }
}
