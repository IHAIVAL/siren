package io.github.ihaival.siren.soloistprobe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinesTest {
    private val coloured = "\u001B[2m2026-12-26T05:00:00.123Z\u001B[0m \u001B[34mDEBUG\u001B[0m zc: ZeroConf service on port 41234 path /zc/0"

    @Test fun findsWhatTheAppNeeds() {
        assertEquals(41234 to "/zc/0", Lines.zeroConf(Lines.plain(coloured)))
        assertEquals(41234, Lines.listens("slr: listens 41234"))
        assertEquals(84, Lines.daysLeft("INFO client expires in 84 days"))
        assertEquals("pa_context_new", Lines.soundName("      4242:\tsymbol=pa_context_new;  lookup in file=/x/libpulse.so.0 [0]"))
        assertNull(Lines.soundName("      4242:\tsymbol=SSL_new;  lookup in file=/x [0]"))
        assertNull(Lines.zeroConf("ZeroConf service starting"))
    }

    @Test fun onlySomeOfSoloistsLinesAndNothingSpecific() {
        assertEquals("DEBUG zc: ZeroConf service on port # path /…", Lines.soloists(Lines.plain(coloured)))
        assertEquals("WARN local discovery failed: no address on #", Lines.soloists("WARN local discovery failed: no address on 192.168.0.12"))
        assertEquals("INFO client expires in # days", Lines.soloists("INFO client expires in 84 days"))
        for (never in listOf("logged in as someone", "zeroconf: logged in as someone", "discovery: account someone@example.com", "playing Song by Artist",
            "device_id=0123456789abcdef", "discovery token abcdef", "slr: discovery")) assertNull(never, Lines.soloists(never))
        for (secret in listOf("192.168.0.12", "fe80::1ff:fe23:4567:890a%wlan0", "2001:db8::1", "a4:5e:60:c2:11:0f", "0123456789abcdef0123", "/data/data/x/files",
            "https://ap-gew4.spotify.com/x", "spotify:device:abcdef123456", "\"My Phone\"", "AbCdEfGhIjKlMnOpQrStUvWxYz012345", "me@example.com", "41234")) {
            val l = Lines.soloists("discovery says $secret here")!!
            assertFalse("$secret in $l", secret.trim('"') in l)
            assertTrue(l, l.startsWith("discovery says") && l.endsWith("here"))
        }
    }

    @Test fun ourOwnLinesPassAndLoaderErrorsLoseTheirPaths() {
        assertEquals("slr: blocked 99", Lines.ours("slr: blocked 99"))
        assertNull(Lines.ours("slr: listens 41234"))
        assertEquals("error while loading shared libraries: libfoo.so.1: cannot open shared object file: No such file or directory",
            Lines.ours("/data/user/0/x/files/soloist/soloist: error while loading shared libraries: libfoo.so.1: cannot open shared object file: No such file or directory"))
        assertNull(Lines.ours("INFO playing something"))
    }

    @Test fun theLastLookCoversNamesAndAddresses() {
        val r = "a\n시작한 곡 My Song\n10.0.0.12 x\nspotify:track:abc\nsoloist 2.1.1.8 (built)\nMY SONG again"
        assertEquals("a\n(가린 줄)\n(가린 줄)\n(가린 줄)\nsoloist 2.1.1.8 (built)\n(가린 줄)", Lines.sealed(r, setOf("My Song", "", "x")))
    }
}
