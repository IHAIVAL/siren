package com.oneuibook.siren.next.output

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The output format for the sound page's signal path (old AudioInfo's rules, PORT_PLAN P2 2.8): only real values. */
class AudioInfoTest {
    private fun bt(codec: String = "", bits: Int = 0, khz: Float = 0f) =
        AudioInfo.OutputSpec().apply { isBt = true; external = true; deviceName = "Buds"; this.codec = codec; this.bits = bits; this.khz = khz }

    @Test fun codecNamesFromTheLinkOrItsType() {
        assertEquals("LDAC", AudioInfo.codecTypeName(-1, "LDAC", 24, 96f))
        assertEquals("SSC-UHQ", AudioInfo.codecTypeName(-1, "Samsung Scalable", 24, 96f))
        assertEquals("SSC", AudioInfo.codecTypeName(-1, "SSC", 16, 48f))
        assertEquals("aptX Adaptive", AudioInfo.codecTypeName(-1, "APTX_ADAPTIVE", 0, 0f))
        assertEquals("AAC", AudioInfo.codecTypeName(1, null, 0, 0f))
        assertEquals("", AudioInfo.codecTypeName(-1, "UNKNOWN", 0, 0f))
    }

    @Test fun galaxyBudsOnAGalaxyAreSamsungsOwnOnlyWhenRead() {
        // (12-01: no SSC-UHQ from the model name alone)
        val read = bt(bits = 24, khz = 96f)
        AudioInfo.resolveBluetoothCodec(read, samsungHost = true, allNames = "galaxy buds3", buds = true, ble = false)
        assertEquals("SSC-UHQ", read.codec)
        val unread = bt()
        AudioInfo.resolveBluetoothCodec(unread, samsungHost = true, allNames = "galaxy buds3", buds = true, ble = false)
        assertEquals("", unread.codec)
        // then the marked guess (12-02 "블투 코덱(예상)")
        AudioInfo.guessBluetoothCodec(unread, samsungHost = true, buds = true)
        assertEquals("SSC", unread.codec); assertTrue(unread.codecGuess)
        val other = bt()
        AudioInfo.guessBluetoothCodec(other, samsungHost = true, buds = false)
        assertEquals("AAC", other.codec)
        assertEquals("AAC (est.)", other.formatLine(" (est.)"))
    }

    @Test fun formatLineShowsWhatIsKnown() {
        assertEquals("LDAC · 24bit / 96kHz", bt("LDAC", 24, 96f).formatLine())
        assertEquals("aptX HD · 44.1kHz", bt("aptX HD", 0, 44.1f).formatLine())
        assertEquals("the speaker: nothing", "", AudioInfo.OutputSpec().formatLine())
        assertEquals("USB", AudioInfo.OutputSpec().apply { external = true; isUsbDac = true; codec = "USB" }.formatLine())
        assertFalse(AudioInfo.isGalaxyBuds("Sony WH-1000XM5"))
        assertTrue(AudioInfo.isGalaxyBuds("Galaxy Buds2 Pro"))
    }
}
