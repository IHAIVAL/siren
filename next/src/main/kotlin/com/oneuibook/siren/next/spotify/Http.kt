package com.oneuibook.siren.next.spotify

import java.net.HttpURLConnection
import java.net.URL

data class HttpResponse(val code: Int, val body: String, val headers: Map<String, String> = emptyMap()) {
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

/** The network seam: the app uses [UrlHttp], tests answer from fixtures. */
fun interface Http {
    fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse
}

/** HttpURLConnection, no redirects followed (an API answer never moves us to another host). */
object UrlHttp : Http {
    override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.requestMethod = method
            c.connectTimeout = 8000
            c.readTimeout = 15000
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code >= 400) c.errorStream else c.inputStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val h = c.headerFields.filterKeys { it != null }.mapValues { it.value.firstOrNull() ?: "" }
            return HttpResponse(code, text, h)
        } finally {
            c.disconnect()
        }
    }
}

/** [waitMs]: how long Spotify asked browsing to wait, when that is why it failed (0 otherwise). */
class ApiError(val code: Int, message: String, val reason: String = "", val waitMs: Long = 0) : Exception(message)
