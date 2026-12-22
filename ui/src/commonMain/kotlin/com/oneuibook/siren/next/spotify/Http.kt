package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.core.ffi.NetFailure
import com.oneuibook.siren.next.core.ffi.NetHeader
import com.oneuibook.siren.next.core.ffi.NetRequest
import com.oneuibook.siren.next.core.ffi.SourceNet
import com.oneuibook.siren.next.core.ffi.SourceWeb
import com.oneuibook.siren.next.core.wire

data class HttpResponse(val code: Int, val body: String, val headers: Map<String, String> = emptyMap()) {
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

/** The network seam: the app uses [UrlHttp], tests answer from fixtures. */
fun interface Http {
    fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse
}

/** The core's client ([CoreNet]), no redirects followed (an API answer never moves us to another host). */
object UrlHttp : Http {
    override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        val a = CoreNet.send(method, url, headers, body?.toByteArray(Charsets.UTF_8))
        return HttpResponse(a.code, a.body.toString(Charsets.UTF_8), a.headers.reversed().associate { it.name to it.value })
    }
}

/** [waitMs]: how long Spotify asked browsing to wait, when that is why it failed (0 otherwise). */
class ApiError(val code: Int, message: String, val reason: String = "", val waitMs: Long = 0) : Exception(message)

private val CORE by lazy { SourceNet.core() }

/** Where the core's sources ask: its own client for [UrlHttp], this itself for a fake. */
internal fun Http.net(): SourceNet = if (this === UrlHttp) CORE else SourceNet.madeUp(object : SourceWeb {
    override fun send(request: NetRequest): NetAnswer = try {
        val a = request(request.method, request.url, request.headers.associate { it.name to it.value }, request.body?.toString(Charsets.UTF_8))
        NetAnswer(a.code, a.headers.map { NetHeader(it.key.lowercase(), it.value.wire()) }, a.body.toByteArray(Charsets.UTF_8))
    } catch (e: java.io.IOException) {
        throw NetFailure.Failed(e.message ?: "network")
    }
})
