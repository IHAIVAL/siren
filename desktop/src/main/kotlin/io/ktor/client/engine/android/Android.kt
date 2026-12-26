@file:OptIn(InternalAPI::class)

package io.ktor.client.engine.android

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.callContext
import io.ktor.client.engine.mergeHeaders
import io.ktor.client.plugins.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.SocketTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HeadersImpl
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readRemaining
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import java.net.http.HttpClient
import java.net.http.HttpConnectTimeoutException
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.CompletionStage
import java.util.concurrent.Flow
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * What the shared YtmItx.kt asks InnerTubeX's requests to go through: on a PC Java's own client, by [PcRequests].
 *
 * Not Ktor's two engines. The one for Android, a jar of its own, was the one file missing from the user's Siren (12-23). The
 * one over Java's client asks for the next piece of an answer only once a piece with something in it was used up; Java hands
 * over an empty one now and then, and the page then never went on: YouTube's page, asked for before every song, stood still
 * until its time was over, and no song on the PC ever sounded (12-24, "no answer in 30 s").
 */
object Android : HttpClientEngineFactory<HttpClientEngineConfig> {
    override fun create(block: HttpClientEngineConfig.() -> Unit): HttpClientEngine = PcRequests(HttpClientEngineConfig().apply(block))
}

/** Plain requests over [java.net.http.HttpClient], in HTTP/1.1 as the phone's go. */
internal class PcRequests(override val config: HttpClientEngineConfig) : HttpClientEngineBase("siren-pc") {
    override val supportedCapabilities = setOf(HttpTimeoutCapability)

    private val client: HttpClient by lazy {
        HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofMillis(CONNECT_MS)).build()
    }

    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val call = callContext()
        val asked = GMTDate()
        val limits = data.getCapabilityOrNull(HttpTimeoutCapability)
        val b = HttpRequest.newBuilder(java.net.URI(data.url.toString()))
        limits?.requestTimeoutMillis.set()?.let { b.timeout(Duration.ofMillis(it)) }
        mergeHeaders(data.headers, data.body) { k, v -> if (OWN.none { it.equals(k, ignoreCase = true) }) b.header(k, v) }
        b.method(data.method.value, sent(data.body)?.let { HttpRequest.BodyPublishers.ofByteArray(it) } ?: HttpRequest.BodyPublishers.noBody())
        val answer = try {
            client.sendAsync(b.build()) { Pieces() }.answered()
        } catch (e: HttpConnectTimeoutException) {
            throw ConnectTimeoutException(data, e)
        } catch (e: HttpTimeoutException) {
            throw HttpRequestTimeoutException(data)
        }
        return HttpResponseData(HttpStatusCode.fromValue(answer.statusCode()), asked, HeadersImpl(answer.headers().map()),
            HttpProtocolVersion.HTTP_1_1, answer.body().read(call, limits?.socketTimeoutMillis.set(), data), call)
    }

    private suspend fun sent(body: OutgoingContent): ByteArray? = when (body) {
        is OutgoingContent.NoContent -> null
        is OutgoingContent.ByteArrayContent -> body.bytes()
        is OutgoingContent.ReadChannelContent -> body.readFrom().readRemaining().readByteArray()
        is OutgoingContent.ContentWrapper -> sent(body.delegate())
        else -> throw UnsupportedOperationException("a request body of ${body.javaClass.simpleName}")
    }

    companion object {
        private const val CONNECT_MS = 15_000L
        /** Java's client writes these itself. */
        private val OWN = listOf("Connection", "Content-Length", "Expect", "Host", "Upgrade")

        private fun Long?.set(): Long? = this?.takeIf { it > 0 && it != HttpTimeoutConfig.INFINITE_TIMEOUT_MS }
    }
}

/** The answer, or the request given up when the one who asked is gone. */
private suspend fun <T> CompletableFuture<T>.answered(): T = suspendCancellableCoroutine { c ->
    whenComplete { r, e -> if (e == null) c.resume(r) else c.resumeWithException((e as? CompletionException)?.cause ?: e) }
    c.invokeOnCancellation { cancel(true) }
}

/** An answer's body as it comes: the next piece is asked for after every piece, an empty one too. */
internal class Pieces : HttpResponse.BodySubscriber<Pieces> {
    private val came = Channel<List<ByteBuffer>>(Channel.UNLIMITED)
    @Volatile private var from: Flow.Subscription? = null

    override fun getBody(): CompletionStage<Pieces> = CompletableFuture.completedStage(this)
    override fun onSubscribe(s: Flow.Subscription) { from = s; s.request(1) }
    override fun onNext(pieces: List<ByteBuffer>) { came.trySend(pieces) }
    override fun onError(e: Throwable) { came.close(e) }
    override fun onComplete() { came.close() }

    /** The body for the one who asked; [quiet]: the longest wait (ms) for a piece. Whoever stops reading ends the request. */
    fun read(call: CoroutineContext, quiet: Long?, data: HttpRequestData): ByteReadChannel = CoroutineScope(call).writer(call) {
        try {
            while (true) {
                val got = if (quiet == null) came.receiveCatching() else withTimeoutOrNull(quiet) { came.receiveCatching() } ?: throw SocketTimeoutException(data)
                val pieces = got.getOrNull() ?: got.exceptionOrNull()?.let { throw it } ?: break
                pieces.forEach { channel.writeFully(it) }
                channel.flush()
                from?.request(1)
            }
        } finally {
            from?.cancel()
        }
    }.channel
}
