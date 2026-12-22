package com.oneuibook.siren.next.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.charset.Charset

/** Text in old encodings, and the addresses of WebDAV and FTP servers as they are typed. Real servers: [NetLabTest]. */
@RunWith(RobolectricTestRunner::class)
class NetProtocolTest {
    @Test fun oldEncodingsAreRead() {
        val ko = NetText.KOREAN!!; val ja = NetText.JAPANESE!!
        for (s in listOf("아이유", "07 만남.mp3", "옛날 노래", "[00:01.00]그대를 만나고")) assertEquals(s, NetText.decode(s.toByteArray(ko)))
        for (s in listOf("ヨルシカ", "だから僕は音楽を辞めた", "1-01 藍二乗.m4a", "[00:01.00]さよならだけが人生だ")) assertEquals(s, NetText.decode(s.toByteArray(ja)))
        assertEquals("夜に駆ける", NetText.decode("夜に駆ける".toByteArray(Charset.forName("EUC-JP"))))
        for (c in listOf(Charsets.UTF_8, Charsets.UTF_16)) assertEquals("가사 歌詞", NetText.decode("가사 歌詞".toByteArray(c)))
        assertEquals("가사", NetText.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "가사".toByteArray()))
        assertEquals("한글", NetText.shown(java.text.Normalizer.normalize("한글", java.text.Normalizer.Form.NFD)))
    }

    @Test fun addressesOfTheOtherKinds() {
        fun dav(s: String) = NetServer.parse(NetServer.DAV, s)
        fun ftp(s: String) = NetServer.parse(NetServer.FTP, s)
        assertEquals(NetServer.Parsed("nas.local", 5006, "음악/a b", ""), dav("https://nas.local:5006/%EC%9D%8C%EC%95%85/a%20b/"))
        assertEquals(NetServer.Parsed("cloud.example.com", 443, "remote.php/dav/files/me", ""), dav("cloud.example.com/remote.php/dav/files/me"))
        assertEquals(NetServer.Parsed("nas", 443, "", ""), dav("davs://nas"))
        // never without encryption, and no password in an address
        assertNull(dav("http://nas/dav")); assertNull(dav("https://me:pw@nas/dav")); assertNull(dav("nas:0/x")); assertNull(dav(""))
        assertEquals(NetServer.Parsed("192.168.0.5", 2121, "", "Music/Rock"), ftp("ftp://192.168.0.5:2121/Music/Rock/"))
        assertEquals(NetServer.Parsed("[fe80::1]", 21, "", ""), ftp("[fe80::1]"))
        assertEquals(NetServer.Parsed("[fe80::1]", 990, "", ""), ftp("ftps://[fe80::1]:990"))
        assertNull(ftp("sftp://nas/x")); assertNull(ftp("ftp://a@nas"))
        for (s in listOf(server(NetServer.DAV, 5006, "음악/50% #1?"), server(NetServer.DAV, 443, ""), server(NetServer.FTP, 2121, ""), server(NetServer.SMB, 4450, "공유"))) {
            val p = NetServer.parse(s.kind, s.address())!!
            assertEquals(s.address(), listOf(s.host, s.port, s.share), listOf(p.host, p.port, p.share))
            assertEquals(s, NetServer.of(s.toJson()))
        }
        val s = server(NetServer.FTP, 21, "").copy(plain = true, pin = "ab")
        assertEquals(s, NetServer.of(s.toJson()))
        assertFalse(NetServer.of(server(NetServer.FTP, 21, "").toJson())!!.plain)
    }

    private fun server(kind: String, port: Int, share: String) = NetServer("0a1b2c3d", kind, "", "nas", port, share, listOf(""))
}
