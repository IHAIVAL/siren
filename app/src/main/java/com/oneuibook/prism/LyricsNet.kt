package com.oneuibook.prism

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * L1-A1: the one path every lyrics HTTP request takes (the old Java providers and the new Kotlin code).
 * Same connection settings as the old `Lyrics.getTextWithHeader()`: 4.5 s to connect, the caller's read timeout,
 * Siren's User-Agent, redirects followed, anything but HTTP 200 gives null.
 *
 * Per thread it counts the responses received and the connections that failed during one lookup
 * ([begin], [responses], [failures]), so a lookup that never reached any server is not remembered as "no lyrics".
 *
 * Request URLs can hold a user's API key (Musixmatch puts it in the query, as its API requires), so a URL is never
 * put into an exception message or a log line here.
 */
object LyricsNet {
    /** One request: URL, optional header name and value (both null for none), read timeout in ms. */
    fun interface Transport {
        /** The body for HTTP 200, null for any other status (a server answered); throws when no answer came. */
        @Throws(IOException::class)
        fun get(url: String, headerName: String?, headerValue: String?, readTimeoutMs: Int): String?
    }

    /** Replaced in tests (tests never use the network). */
    @JvmField
    @Volatile
    var transport: Transport = Transport { url, hk, hv, timeout -> httpGet(url, hk, hv, timeout) }

    private class Counts {
        var responses = 0
        var failures = 0
    }

    private val counts = object : ThreadLocal<Counts>() {
        override fun initialValue() = Counts()
    }

    /** Starts counting for one lookup on this thread. */
    @JvmStatic
    fun begin() {
        val c = counts.get()!!
        c.responses = 0
        c.failures = 0
    }

    @JvmStatic
    fun responses(): Int = counts.get()!!.responses

    @JvmStatic
    fun failures(): Int = counts.get()!!.failures

    /** Adds counts made on another thread (the parallel candidate search) to this thread's lookup. */
    @JvmStatic
    fun add(responses: Int, failures: Int) {
        val c = counts.get()!!
        c.responses += responses
        c.failures += failures
    }

    /** True when the lookup on this thread reached no server at all but at least one connection failed. */
    @JvmStatic
    fun offline(): Boolean = responses() == 0 && failures() > 0

    /** GET; the body for HTTP 200, otherwise null. Throws (without the URL in the message) when no answer came. */
    @JvmStatic
    @Throws(IOException::class)
    fun get(url: String, headerName: String?, headerValue: String?, readTimeoutMs: Int): String? {
        val c = counts.get()!!
        val body = try {
            transport.get(url, headerName, headerValue, readTimeoutMs)
        } catch (e: Exception) {
            c.failures++
            throw IOException("lyrics request failed (" + e.javaClass.simpleName + ")")
        }
        c.responses++
        return body
    }

    @JvmStatic
    @Throws(IOException::class)
    fun get(url: String, readTimeoutMs: Int): String? = get(url, null, null, readTimeoutMs)

    /** The HTTP status of the last request on this thread (-1: none, or a test transport); for the lyrics diagnostics. */
    private val lastCode = ThreadLocal<Int>()

    @JvmStatic
    fun lastStatus(): Int = lastCode.get() ?: -1

    @JvmStatic
    fun clearStatus() { lastCode.set(-1) }

    /**
     * Sites that answer a first request with "wait, reloading" (HTTP 429) and a cookie, and the page itself once the
     * cookie comes back (Bugs, seen 2026-12-02). Their cookies are kept in memory for this run, for that site only.
     */
    private val COOKIE_HOSTS = setOf("music.bugs.co.kr")
    private val cookies = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun keepCookies(host: String, set: List<String>?) {
        if (set.isNullOrEmpty()) return
        val jar = LinkedHashMap<String, String>()
        cookies[host]?.split("; ")?.forEach { val i = it.indexOf('='); if (i > 0) jar[it.substring(0, i)] = it.substring(i + 1) }
        for (c in set) {
            val pair = c.substringBefore(';').trim()
            val i = pair.indexOf('=')
            if (i > 0) jar[pair.substring(0, i)] = pair.substring(i + 1)
        }
        cookies[host] = jar.entries.joinToString("; ") { it.key + "=" + it.value }
    }

    private fun httpGet(url: String, hKey: String?, hVal: String?, timeout: Int): String? {
        val h = URL(url).openConnection() as HttpURLConnection
        val host = h.url.host?.lowercase() ?: ""
        if (host in COOKIE_HOSTS) cookies[host]?.let { h.setRequestProperty("Cookie", it) }
        h.instanceFollowRedirects = true
        h.connectTimeout = 4500
        h.readTimeout = timeout
        // YouTube sends "(Android)" to m.youtube.com, whose page holds its data in another form the lyrics search could not
        // read (0.9.53 on the phone: YouTube lyrics and the lyric video search found no video for any song)
        h.setRequestProperty("User-Agent", "Siren/" + MainActivity.VERSION + if (host == "www.youtube.com") "" else " (Android)")
        if (hKey != null && hVal != null) h.setRequestProperty(hKey, hVal)
        return try {
            lastCode.set(h.responseCode)
            if (host in COOKIE_HOSTS) keepCookies(host, h.headerFields?.entries?.firstOrNull { "Set-Cookie".equals(it.key, true) }?.value)
            if (h.responseCode != 200) null else Spotify.read(h.inputStream)
        } finally {
            h.disconnect()
        }
    }
}
