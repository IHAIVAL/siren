package com.oneuibook.siren.next.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.net.InetAddress
import java.nio.charset.Charset
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

/** WebDAV's and FTP's own words (plan 3, 7), and whom an encrypted connection trusts. Real servers: [NetLabTest]. */
@RunWith(RobolectricTestRunner::class)
class NetProtocolTest {
    private val today = LocalDate.of(2026, 12, 22)
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun bytes(s: String, c: Charset = Charsets.UTF_8) = String(s.toByteArray(c), Charsets.ISO_8859_1)

    @Test fun listingsOfEveryKindOfServer() {
        fun l(s: String) = FtpList.list(s, today)
        assertEquals(FtpList.Row("01 - Song.flac", false, 31457280, day(2026, 12, 1)), l("-rw-r--r--    1 1000  100     31457280 Dec  1 09:30 01 - Song.flac"))
        // (no year: the last such day, not one to come)
        assertEquals(day(2025, 12, 30), l("-rw-r--r-- 1 u g 5 Dec 30 09:30 a.mp3")!!.modified)
        assertEquals(FtpList.Row("Two  spaces ", true, 0, day(2019, 3, 5)), l("drwxr-xr-x+  2 nas users   4096 Mar 05  2019 Two  spaces "))
        // no group; an owner with a space; a long ISO date; a day-month order of names is none of ours
        assertEquals(FtpList.Row("a b.mp3", false, 12, day(2024, 1, 2)), l("-rwxrwxrwx 1 Domain Users 12 2024-01-02 03:04 a b.mp3"))
        assertEquals("x", l("drwxrwxrwx   1 owner   0 Jan 10 2020 x")!!.name)
        // Korean "ls": "12월 1"
        assertEquals(day(2026, 12, 1), l("-rw-r--r-- 1 u g 5 ${bytes("12월")} 1 09:30 a.mp3")!!.modified)
        // the byte 0x85 is no end of a line
        assertEquals(bytes("明日.mp3"), l("-rw-r--r-- 1 u g 5 Dec 1 09:30 ${bytes("明日.mp3")}")!!.name)
        assertTrue(bytes("맥에서".let { java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFD) }).contains('\u0085'))
        // links: to a song, not to a folder
        assertEquals("s.mp3", l("lrwxrwxrwx 1 u g 5 Dec 1 09:30 s.mp3 -> ../s.mp3")!!.name)
        assertNull(l("lrwxrwxrwx 1 u g 5 Dec 1 09:30 up -> .."))
        // Windows (IIS)
        assertEquals(FtpList.Row("Music", true, 0, LocalDateTime.of(2026, 12, 22, 13, 5).toInstant(ZoneOffset.UTC).toEpochMilli()), l("12-22-26  01:05PM       <DIR>          Music"))
        assertEquals(1234567L, l("12-22-2026  00:05            1,234,567 a.mp3")!!.size)
        for (s in listOf("total 12", "", "drwxr-xr-x 1 u g 5 Dec 1 09:30 .", "drwxr-xr-x 1 u g 5 Dec 1 09:30 ..")) assertNull(s, l(s))
        assertEquals(FtpList.Row("a; b.mp3", false, 5, LocalDateTime.of(2026, 1, 2, 3, 4, 5).toInstant(ZoneOffset.UTC).toEpochMilli()),
            FtpList.mlsd("Type=file;Size=5;Modify=20260102030405.123;UNIX.mode=0644; a; b.mp3"))
        assertNull(FtpList.mlsd("type=cdir;modify=20260102030405; /Music"))
        assertNull(FtpList.mlsd("type=dir; .."))
    }

    @Test fun oldEncodingsAreRead() {
        val ko = NetText.KOREAN!!; val ja = NetText.JAPANESE!!
        for (s in listOf("아이유", "07 만남.mp3", "옛날 노래", "[00:01.00]그대를 만나고")) assertEquals(s, NetText.decode(s.toByteArray(ko)))
        for (s in listOf("ヨルシカ", "だから僕は音楽を辞めた", "1-01 藍二乗.m4a", "[00:01.00]さよならだけが人生だ")) assertEquals(s, NetText.decode(s.toByteArray(ja)))
        assertEquals("夜に駆ける", NetText.decode("夜に駆ける".toByteArray(Charset.forName("EUC-JP"))))
        for (c in listOf(Charsets.UTF_8, Charsets.UTF_16)) assertEquals("가사 歌詞", NetText.decode("가사 歌詞".toByteArray(c)))
        assertEquals("가사", NetText.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "가사".toByteArray()))
        assertEquals("한글", NetText.shown(java.text.Normalizer.normalize("한글", java.text.Normalizer.Form.NFD)))
    }

    @Test fun webDavAnswers() {
        val x = """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:" xmlns:o="urn:x">
            <d:response><d:href>/dav/Music%20%26/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype><d:getlastmodified>Tue, 22 Dec 2026 13:31:55 GMT</d:getlastmodified></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
              <d:propstat><d:prop><d:getcontentlength/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response>
            <d:response><d:href>https://nas:5006/dav/Music%20%26/%EA%B0%80+100%25%3F.mp3</d:href><d:propstat><d:prop><d:resourcetype/><d:getcontentlength>42</d:getcontentlength><o:collection/></d:prop></d:propstat></d:response>
            </d:multistatus>"""
        val l = DavFs.parse(x.byteInputStream())
        assertEquals(listOf("dav/Music &", "dav/Music &/가+100%?.mp3"), l.map { it.path })
        assertEquals(listOf(true, false), l.map { it.dir })
        assertEquals(42L, l[1].size)
        assertEquals(LocalDateTime.of(2026, 12, 22, 13, 31, 55).toInstant(ZoneOffset.UTC).toEpochMilli(), l[0].modified)
        assertEquals("a%20b%3F%23%25%EA%B0%80%2F", DavFs.encode("a b?#%가/"))
        assertEquals("a b?#%가/", DavFs.decode(DavFs.encode("a b?#%가/")))
        assertEquals(NetError.NO_DAV, (runCatching { DavFs.parse("<html><body>hi</body></html>".byteInputStream()) }.exceptionOrNull() as NetError).kind)
        // a page that is asked for a secret of the phone's gives none
        val bomb = """<?xml version="1.0"?><!DOCTYPE a [<!ENTITY s SYSTEM "file:///etc/hostname">]><d:multistatus xmlns:d="DAV:"><d:response><d:href>/&s;</d:href></d:response></d:multistatus>"""
        assertTrue(runCatching { DavFs.parse(bomb.byteInputStream()).single().path }.getOrDefault("").isEmpty())
    }

    @Test fun waysToSignIn() {
        assertEquals("basic", DavHttp.challenge("Basic realm=\"a, b\"")!!["scheme"])
        val c = DavHttp.challenge("Negotiate, Basic realm=\"x\", Digest realm=\"n=1, \\\"q\\\"\", nonce=\"abc=\", qop=\"auth,auth-int\", algorithm=SHA-256, stale=FALSE")!!
        assertEquals(listOf("digest", "n=1, \"q\"", "abc=", "auth,auth-int", "SHA-256"), listOf("scheme", "realm", "nonce", "qop", "algorithm").map { c[it] })
        assertEquals("basic", DavHttp.challenge("Digest realm=\"x\", nonce=\"1\", algorithm=SHA-512-256, Basic realm=\"x\"")!!["scheme"])
        assertNull(DavHttp.challenge("Negotiate, NTLM"))
        assertNull(DavHttp.challenge(""))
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

    /** A TLS server on this machine with a certificate for [names], signed by an authority of its own; [f] gets its port and that authority. */
    private fun withServer(names: String, f: (Int, KeyStore, String) -> Unit) {
        val d = File.createTempFile("tls", "").also { it.delete(); it.mkdirs() }
        fun tool(vararg a: String) {
            val p = ProcessBuilder(listOf(File(System.getProperty("java.home"), "bin/keytool").path) + a + listOf("-storepass", "changeit", "-storetype", "PKCS12")).directory(d).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            assertEquals(out, 0, p.waitFor())
        }
        try {
            tool("-genkeypair", "-alias", "ca", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=Lab CA", "-ext", "bc:c", "-keystore", "ca.p12")
            tool("-exportcert", "-alias", "ca", "-keystore", "ca.p12", "-file", "ca.cer")
            tool("-genkeypair", "-alias", "s", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=server", "-keystore", "s.p12")
            tool("-certreq", "-alias", "s", "-keystore", "s.p12", "-file", "s.csr")
            tool("-gencert", "-alias", "ca", "-keystore", "ca.p12", "-infile", "s.csr", "-outfile", "s.cer", "-ext", "san=$names")
            tool("-importcert", "-noprompt", "-alias", "ca", "-keystore", "s.p12", "-file", "ca.cer")
            tool("-importcert", "-noprompt", "-alias", "s", "-keystore", "s.p12", "-file", "s.cer")
            val ks = KeyStore.getInstance("PKCS12").apply { File(d, "s.p12").inputStream().use { load(it, "changeit".toCharArray()) } }
            val ca = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("ca", ks.getCertificate("ca")) }
            val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, "changeit".toCharArray()) }
            val ss = SSLContext.getInstance("TLS").apply { init(km.keyManagers, null, null) }.serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
            val t = thread(isDaemon = true) { while (!ss.isClosed) runCatching { ss.accept().use { it.getInputStream().read() } } }
            try { f(ss.localPort, ca, NetTls.fingerprint(ks.getCertificateChain("s")[0] as X509Certificate)) } finally { ss.close(); t.join(2000) }
        } finally { d.deleteRecursively() }
    }

    private fun tls(host: String, port: Int, store: KeyStore?, pin: String = ""): NetError? = try {
        NetTls(host, port, pin, NetTls.trustOf(store)).wrap(NetTls.connect("127.0.0.1", port)).close(); null
    } catch (e: NetError) { e }

    @Test fun onlyATrustedCertificateOfThisVeryServer() = withServer("dns:nas.example.com") { port, ca, print ->
        assertNull(tls("nas.example.com", port, ca))
        // signed by a trusted authority, but for another name
        assertEquals(NetError.CERT, tls("other.example.com", port, ca)?.kind)
        // the right name, signed by nobody the phone knows: refused, with what the user is shown
        tls("nas.example.com", port, null).let { assertEquals(NetError.CERT, it?.kind); assertEquals(print, it?.cert) }
        // the user trusted this one: whatever its name, this and no other (not even one the phone trusts)
        assertNull(tls("other.example.com", port, null, print))
        tls("nas.example.com", port, ca, "00".repeat(32)).let { assertEquals(NetError.CERT_CHANGED, it?.kind); assertEquals(print, it?.cert) }
    }
}
