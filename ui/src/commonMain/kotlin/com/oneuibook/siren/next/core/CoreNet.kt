package com.oneuibook.siren.next.core

import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.core.ffi.NetFailure
import com.oneuibook.siren.next.core.ffi.NetHeader
import com.oneuibook.siren.next.core.ffi.NetRequest
import com.oneuibook.siren.next.core.ffi.SourceNet
import com.oneuibook.siren.next.core.ffi.SourceWeb
import com.oneuibook.siren.next.core.ffi.netSend
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * A request by the core's client (core/siren-net): https only, over HTTP/1.1. Throws an [IOException] when there is no
 * answer; whatever the server's status is, it is an answer.
 */
object CoreNet {
    /**
     * [hosts]: the only ones it may go to (null: any); what carries a key, a token or a cookie names them. [follow]:
     * redirects are followed, within https and those hosts. [readMs]: how long the answer may keep silent. An answer of
     * more than [most] bytes is not taken ([TooLong]).
     */
    fun send(method: String, url: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null, hosts: List<String>? = null,
             follow: Boolean = false, connectMs: Int = 8000, readMs: Int = 15000, most: Int? = null): NetAnswer =
        try {
            netSend(NetRequest(method, url.wire(), headers.map { NetHeader(it.key.wire(), it.value.wire()) }, body, hosts, follow, connectMs.toULong(), readMs.toULong(), most?.toUInt()))
        } catch (e: NetFailure) {
            throw failed(e)
        }

    fun failed(e: NetFailure): IOException = when (e) {
        is NetFailure.Timeout -> SocketTimeoutException("timeout")
        is NetFailure.TooLong -> TooLong()
        is NetFailure.Refused -> IOException(e.why)
        is NetFailure.Failed -> IOException(e.why)
    }

    class TooLong : IOException("the answer is too long")

    /** The core's own client, for its sources (or a test's [inPlace] of it). */
    internal val sources: SourceNet get() = inPlace ?: own
    private val own: SourceNet by lazy { SourceNet.core() }

    /** A made-up web in the network's place, for a test of a whole page. */
    @Volatile internal var inPlace: SourceNet? = null

    /** Answers of a test's in the network's place: null is no answer. */
    internal fun madeUp(answer: (NetRequest) -> NetAnswer?): SourceNet = SourceNet.madeUp(object : SourceWeb {
        override fun send(request: NetRequest): NetAnswer = try {
            answer(request) ?: throw NetFailure.Failed("no answer")
        } catch (e: NetFailure) {
            throw e
        } catch (e: Exception) {
            throw NetFailure.Failed(e.message ?: "network")
        }
    })

    /** Where pictures come from: [fetch] (a test's; null: no picture), else the network. */
    internal fun pictures(fetch: ((String) -> ByteArray?)?): SourceNet =
        if (fetch == null) sources else madeUp { r -> fetch(r.url)?.let { NetAnswer(200, emptyList(), it) } }

    /** The answer's first header of this [name] (in small letters). */
    fun NetAnswer.header(name: String): String? = headers.firstOrNull { it.name == name }?.value
}
