package com.oneuibook.siren.next.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.engine.android.Pieces
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.readByteArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.Flow
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** The requests InnerTubeX makes on a PC (the stand-in for Ktor's engine): an answer comes whole, or its time is over. */
class PcRequestsTest {
    private val pool = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { executor = pool; start() }
    private val http = HttpClient(Android) { install(HttpTimeout) { requestTimeoutMillis = 20_000; connectTimeoutMillis = 15_000; socketTimeoutMillis = 10_000 }; expectSuccess = false }

    @After fun over() { http.close(); server.stop(0); pool.shutdownNow() }

    private fun at(path: String, answer: (HttpExchange) -> Unit): String {
        server.createContext(path) { x -> try { answer(x) } catch (_: IOException) {} finally { x.close() } }
        return "http://127.0.0.1:${server.address.port}$path"
    }

    /**
     * User 12-24, "유튜브 걍 안틀어짐": YouTube's page stood still for ever once Java handed over an empty piece of it. Every
     * piece, an empty one too, has to be followed by the next being asked for.
     */
    @OptIn(InternalAPI::class)
    @Test fun anEmptyPieceIsNotTheEnd() = runBlocking {
        val wanted = Semaphore(0)
        val body = Pieces()
        body.onSubscribe(object : Flow.Subscription {
            override fun request(n: Long) { wanted.release(n.toInt()) }
            override fun cancel() {}
        })
        val data = HttpRequestBuilder().build()
        val job = Job()
        val read = body.read(Dispatchers.IO + job, null, data)
        pool.execute {
            for (i in 0 until 9) {
                if (!wanted.tryAcquire(5, TimeUnit.SECONDS)) return@execute
                body.onNext(if (i % 3 == 1) listOf(ByteBuffer.allocate(0)) else listOf(ByteBuffer.wrap(byteArrayOf(i.toByte(), 1))))
            }
            body.onComplete()
        }
        val all = withTimeout(20_000) { read.readRemaining().readByteArray() }
        assertEquals(listOf(0, 1, 2, 1, 3, 1, 5, 1, 6, 1, 8, 1), all.map { it.toInt() })
        job.complete()
        Unit
    }

    @Test fun aLongPageComesWhole() = runBlocking {
        val page = ByteArray(3_000_000) { (it % 251).toByte() }
        val url = at("/page") { it.sendResponseHeaders(200, 0); it.responseBody.use { o -> page.toList().chunked(70_001).forEach { c -> o.write(c.toByteArray()); o.flush() } } }
        repeat(3) { assertTrue(page.contentEquals(http.get(url).bodyAsChannel().readRemaining().readByteArray())) }
    }

    @Test fun whatIsSentAndTheAnswersWords() = runBlocking {
        var got = ""
        val url = at("/say") { x ->
            got = x.requestMethod + " " + x.requestHeaders.getFirst("Origin") + " " + x.requestHeaders.getFirst("Cookie") + " " + x.requestBody.readBytes().decodeToString()
            x.responseHeaders.add("X-Two", "a"); x.responseHeaders.add("X-Two", "b")
            x.sendResponseHeaders(418, 4); x.responseBody.write("tea!".toByteArray())
        }
        val r = http.post(url) { header("Origin", "https://music.youtube.com"); header("Cookie", "a=b; c=d"); setBody("{\"x\":\"가\"}") }
        assertEquals("POST https://music.youtube.com a=b; c=d {\"x\":\"가\"}", got)
        assertEquals(418, r.status.value)
        assertEquals(listOf("a", "b"), r.headers.getAll("X-Two"))
        assertEquals("tea!", r.bodyAsText())
    }

    /** InnerTubeX stops reading YouTube's page as soon as it has seen what it needs: the next request goes on at once. */
    @Test fun aPageLeftHalfReadHoldsNothingUp() = runBlocking {
        val url = at("/endless") { it.sendResponseHeaders(200, 0); val b = ByteArray(16_384); while (true) it.responseBody.write(b) }
        val small = at("/small") { it.sendResponseHeaders(200, 2); it.responseBody.write("ok".toByteArray()) }
        withTimeout(20_000) {
            repeat(12) {
                http.prepareGet(url).execute { r -> val c = r.bodyAsChannel(); val b = ByteArray(8192); var n = 0; while (n < 100_000) n += c.readAvailable(b, 0, b.size) }
                assertEquals("ok", http.get(small).bodyAsText())
            }
        }
    }

    @Test fun aServerThatFallsSilentIsGivenUp() = runBlocking {
        val url = at("/silent") { it.sendResponseHeaders(200, 0); it.responseBody.write(ByteArray(100)); it.responseBody.flush(); Thread.sleep(15_000) }
        fun after(quiet: Long, whole: Long): Pair<Throwable?, Long> = runBlocking {
            val t = System.nanoTime()
            val e = runCatching { http.get(url) { timeout { socketTimeoutMillis = quiet; requestTimeoutMillis = whole } }.bodyAsText() }.exceptionOrNull()
            e to (System.nanoTime() - t) / 1_000_000
        }
        after(400, 9_000).let { (e, ms) -> assertTrue("$e", e is IOException); assertTrue("$ms ms", ms < 5_000) }
        after(9_000, 700).let { (e, ms) -> assertTrue("$e", e is HttpRequestTimeoutException); assertTrue("$ms ms", ms < 5_000) }
    }
}
