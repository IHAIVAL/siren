package com.oneuibook.siren.next.core

import com.oneuibook.siren.next.core.ffi.netOpen
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.spotify.UrlHttp
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.zip.GZIPOutputStream
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** The core's client (core/siren-net) against a server on this computer, whose certificate keytool makes for the run. */
class NetTest {
    private val asked = CopyOnWriteArrayList<String>()
    private val got = CopyOnWriteArrayList<Map<String, String>>()
    private val pool = Executors.newCachedThreadPool()
    private lateinit var server: HttpsServer
    private lateinit var plain: HttpServer
    @Volatile private var bytes = ByteArray(0)

    private fun HttpExchange.answer(code: Int, body: ByteArray, vararg h: Pair<String, String>) {
        h.forEach { responseHeaders.add(it.first, it.second) }
        sendResponseHeaders(code, if (body.isEmpty()) -1 else body.size.toLong()); responseBody.use { it.write(body) }
    }

    private fun at(path: String, host: String = "localhost") = "https://$host:${server.address.port}$path"

    @Before fun start() {
        val ssl = SSLContext.getInstance("TLS").apply {
            init(KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, PASS) }.keyManagers, null, null)
        }
        plain = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { x -> got += mapOf("plain" to "yes"); x.answer(200, "in the clear".toByteArray()) }
            start()
        }
        server = HttpsServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            httpsConfigurator = HttpsConfigurator(ssl); executor = pool
            createContext("/") { x ->
                got += x.requestHeaders.entries.associate { it.key to it.value.joinToString() } + mapOf("method" to x.requestMethod, "path" to x.requestURI.toString(), "body" to x.requestBody.readBytes().toString(Charsets.UTF_8))
                when (x.requestURI.path) {
                    "/text" -> x.answer(200, "밤 $".toByteArray(), "X-Two" to "1", "X-Two" to "2")
                    "/gzip" -> x.answer(200, ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write("눌린 글".toByteArray()) } }.toByteArray(), "Content-Encoding" to "gzip")
                    "/bytes" -> x.answer(200, bytes)
                    "/pieces" -> { x.sendResponseHeaders(200, 0); x.responseBody.use { it.write(bytes) } }
                    "/none" -> x.answer(404, "{\"error\":1}".toByteArray())
                    "/moved" -> x.answer(302, ByteArray(0), "Location" to "/text")
                    "/down" -> x.answer(301, ByteArray(0), "Location" to "http://127.0.0.1:${plain.address.port}/x")
                    "/round" -> x.answer(302, ByteArray(0), "Location" to "/round")
                    "/slow" -> { Thread.sleep(3000); x.answer(200, "late".toByteArray()) }
                    "/stuck" -> { x.sendResponseHeaders(200, 100); x.responseBody.write(1); x.responseBody.flush(); Thread.sleep(3000); x.close() }
                    else -> x.answer(200, ByteArray(0))
                }
            }
            start()
        }
        trust { }
    }

    @After fun stop() { netOpen("", null); server.stop(0); plain.stop(0); pool.shutdownNow() }

    private fun trust(judge: (X509Certificate) -> Unit) = netOpen("Dalvik/2.1.0 (test)", PhoneTrust { chain, host -> asked += host; judge(chain[0]) })

    @Test fun `the phone is asked about the server and an answer comes`() {
        var name = ""
        trust { name = it.subjectX500Principal.name }
        val a = UrlHttp.request("GET", at("/text"), mapOf("X-Mine" to "하나"), null)
        assertEquals(200, a.code); assertEquals("밤 $", a.body); assertEquals("1", a.header("x-two"))
        assertEquals("CN=localhost", name); assertEquals(listOf("localhost"), asked)
        assertEquals("Dalvik/2.1.0 (test)", got[0]["User-agent"])
    }

    @Test fun `a server the phone does not believe gets no request`() {
        trust { throw java.security.cert.CertificateException("no") }
        assertThrows(IOException::class.java) { UrlHttp.request("GET", at("/text"), mapOf("Authorization" to "Bearer x"), null) }
        trust { error("the check itself broke") }
        assertThrows(IOException::class.java) { UrlHttp.request("GET", at("/text"), emptyMap(), null) }
        assertTrue(got.isEmpty())
    }

    @Test fun `without the phone's word this computer judges, and does not know the certificate`() {
        netOpen("", null)
        assertThrows(IOException::class.java) { UrlHttp.request("GET", at("/text"), emptyMap(), null) }
        assertTrue(got.isEmpty())
    }

    @Test fun `another server's certificate is refused before the phone is asked`() {
        assertThrows(IOException::class.java) { UrlHttp.request("GET", at("/text", "127.0.0.1"), emptyMap(), null) }
        assertTrue(asked.isEmpty()); assertTrue(got.isEmpty())
    }

    @Test fun `nothing goes in the clear`() {
        val url = "http://127.0.0.1:${plain.address.port}/"
        assertThrows(IOException::class.java) { UrlHttp.request("GET", url, emptyMap(), null) }
        assertThrows(IOException::class.java) { LyricsHttp.URL.get(url, emptyMap(), 1000) }
        assertThrows(IOException::class.java) { LyricsHttp.URL.get(at("/down"), emptyMap(), 1000) }
        assertTrue(got.none { "plain" in it })
    }

    @Test fun `only the hosts named are asked`() {
        assertThrows(IOException::class.java) { CoreNet.send("GET", at("/text"), hosts = listOf("api.spotify.com")) }
        // (a host that is named is named with the port of https)
        assertThrows(IOException::class.java) { CoreNet.send("GET", at("/text"), hosts = listOf("localhost")) }
        assertTrue(got.isEmpty()); assertTrue(asked.isEmpty())
    }

    @Test fun `an API's answer never sends us on, a page's does`() {
        assertEquals(302, UrlHttp.request("GET", at("/moved"), emptyMap(), null).code)
        assertEquals("밤 $", LyricsHttp.URL.get(at("/moved"), emptyMap(), 2000))
        assertThrows(IOException::class.java) { LyricsHttp.URL.get(at("/round"), emptyMap(), 2000) }
    }

    @Test fun `what is posted and what is answered to an error`() {
        val a = UrlHttp.request("PUT", at("/none"), mapOf("Content-Type" to "application/json"), "{\"곡\":1}")
        assertEquals(404, a.code); assertEquals("{\"error\":1}", a.body)
        assertEquals("PUT", got[0]["method"]); assertEquals("{\"곡\":1}", got[0]["body"]); assertEquals("application/json", got[0]["Content-type"])
        val l = LyricsHttp.URL.answer(at("/none"), emptyMap(), 2000)
        assertTrue(l.notThere); assertNull(l.body)
        assertTrue(got[1]["User-agent"]!!, Regex("SirenNext/[0-9.]+.* \\(Android\\)").matches(got[1]["User-agent"]!!))
        LyricsHttp.URL.get(at("/text"), mapOf("User-Agent" to "SirenNext"), 2000)
        assertEquals("SirenNext", got[2]["User-agent"])
    }

    @Test fun `a pressed answer is read`() = assertEquals("눌린 글", UrlHttp.request("GET", at("/gzip"), emptyMap(), null).body)

    /** 12-12 (upstream Prism A1B8): a picture larger than 12 MB is dropped, whatever length the server said (was ImagesCapTest). */
    @Test fun `an answer up to the cap is read whole, one byte over and it is dropped`() {
        bytes = ByteArray(40_000) { (it % 251).toByte() }
        for (path in listOf("/bytes", "/pieces")) assertArrayEquals(bytes, CoreNet.send("GET", at(path), most = 40_000).body)
        bytes = ByteArray(40_001)
        for (path in listOf("/bytes", "/pieces")) assertThrows(CoreNet.TooLong::class.java) { CoreNet.send("GET", at(path), most = 40_000) }
        bytes = ByteArray(0)
        assertEquals(0, CoreNet.send("GET", at("/bytes"), most = 40_000).body.size)
        bytes = ByteArray(12 * 1024 * 1024)
        assertEquals(bytes.size, CoreNet.sources.picture(at("/bytes"), null)?.size)
        bytes = ByteArray(bytes.size + 1)
        assertNull(CoreNet.sources.picture(at("/bytes"), null))
    }

    @Test fun `silence ends`() {
        val t = System.nanoTime()
        assertThrows(SocketTimeoutException::class.java) { CoreNet.send("GET", at("/slow"), connectMs = 300, readMs = 300) }
        assertThrows(SocketTimeoutException::class.java) { CoreNet.send("GET", at("/stuck"), connectMs = 300, readMs = 300) }
        assertTrue((System.nanoTime() - t) / 1_000_000 < 2500)
    }

    companion object {
        private val PASS = "made for one run".toCharArray()
        private lateinit var keys: KeyStore

        @BeforeClass @JvmStatic fun certificate() {
            val dir = Files.createTempDirectory("net").toFile()
            val f = File(dir, "keys.p12")
            val p = ProcessBuilder(File(System.getProperty("java.home"), "bin/keytool").path, "-genkeypair", "-alias", "a", "-keyalg", "EC", "-groupname", "secp256r1",
                "-dname", "CN=localhost", "-ext", "san=dns:localhost", "-validity", "2", "-storetype", "PKCS12", "-keystore", f.path, "-storepass", String(PASS)).redirectErrorStream(true).start()
            val said = p.inputStream.readBytes().toString(Charsets.UTF_8)
            assertEquals(said, 0, p.waitFor())
            keys = KeyStore.getInstance("PKCS12").apply { f.inputStream().use { load(it, PASS) } }
            dir.deleteRecursively()
        }
    }
}
