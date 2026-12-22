package com.oneuibook.siren.next.net

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * A folder of a WebDAV server (a NAS, Nextcloud; plan 3, 7), always over TLS ([DavHttp]). [base]: the address' path, the
 * root of everything here. A folder is listed with PROPFIND, a file read with GET and a Range. Read-only: no other
 * request is ever made.
 */
class DavFs(host: String, port: Int, private val base: String, user: String, password: String?, tls: NetTls) : NetFs {
    private val http = DavHttp(host, port, user, password, tls)

    private fun url(path: String, dir: Boolean): String {
        val p = netJoin(base, path).trim('/')
        return (if (p.isEmpty()) "/" else "/" + p.split('/').joinToString("/", transform = ::encode)) + if (dir && p.isNotEmpty()) "/" else ""
    }

    private fun find(path: String, dir: Boolean, depth: Int): List<Found> =
        http.send("PROPFIND", url(path, dir), listOf("Depth" to "$depth", "Content-Type" to "application/xml; charset=utf-8"), ASK).use { r ->
            when (r.code) {
                207 -> try { parse(r.body) } catch (e: org.xmlpull.v1.XmlPullParserException) { throw NetError(NetError.NO_DAV, "not a WebDAV answer", e) }
                401, 403 -> throw NetError(NetError.SIGN_IN, "sign-in refused (${r.code})")
                404, 410 -> throw NetError(NetError.NO_FOLDER, "not found")
                200, 400, 405, 415, 501 -> throw NetError(NetError.NO_DAV, "no WebDAV here (${r.code})")
                else -> throw IOException("the server said ${r.code}")
            }
        }

    override fun list(dir: String): List<NetEntry> {
        val l = find(dir, true, 1)
        val me = netJoin(base, dir).trim('/')
        // (the folder itself is in the answer: known by its path, or, behind a proxy that renames paths, as the one above the rest)
        val top = l.minOfOrNull { it.path.count { c -> c == '/' } + if (it.path.isEmpty()) 0 else 1 } ?: 0
        val own = l.firstOrNull { it.path == me } ?: l.filter { (it.path.count { c -> c == '/' } + if (it.path.isEmpty()) 0 else 1) == top }.singleOrNull()
        return l.filter { it !== own }.mapNotNull { f ->
            val name = f.path.substringAfterLast('/')
            if (name.isEmpty() || name == "." || name == "..") null
            else NetEntry(netJoin(dir, name), name, f.dir, if (f.dir) 0 else f.size, f.modified)
        }
    }

    override fun stat(path: String): NetEntry? = try {
        find(path, false, 0).firstOrNull()?.let { NetEntry(path, path.substringAfterLast('/'), it.dir, if (it.dir) 0 else it.size, it.modified) }
    } catch (e: NetError) {
        if (e.kind == NetError.NO_FOLDER) null else throw e
    }

    override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (len <= 0) return 0
        return http.send("GET", url(path, false), listOf("Range" to "bytes=$pos-${pos + len - 1}")).use { r ->
            when (r.code) {
                206 -> {
                    // (another part than asked for would be played as noise)
                    val from = r.header("content-range")?.let { RANGE.find(it) }?.groupValues?.get(1)?.toLongOrNull()
                    if (from != null && from != pos) throw IOException("the server sent another part")
                }
                // (a server that knows no ranges sends the whole file: what is before [pos] is let go by)
                200 -> { var left = pos; while (left > 0) { val n = r.body.read(buf, off, minOf(len.toLong(), left).toInt()); if (n < 0) return@use -1; left -= n } }
                416 -> return@use -1
                401, 403 -> throw NetError(NetError.SIGN_IN, "sign-in refused (${r.code})")
                404, 410 -> throw NetError(NetError.NO_FOLDER, "not found")
                else -> throw IOException("the server said ${r.code}")
            }
            var got = 0
            while (got < len) { val n = r.body.read(buf, off + got, len - got); if (n < 0) break; got += n }
            if (got == 0) -1 else got
        }
    }

    override fun reset() = http.reset()
    override fun close() = http.close()

    /** One entry of an answer; [path]: decoded, no slash at either end. */
    internal class Found(val path: String, val dir: Boolean, val size: Long, val modified: Long)

    companion object {
        private val RANGE = Regex("bytes\\s+(\\d+)-")
        private val ASK = ("<?xml version=\"1.0\" encoding=\"utf-8\"?><D:propfind xmlns:D=\"DAV:\"><D:prop><D:resourcetype/><D:getcontentlength/>" +
            "<D:getlastmodified/></D:prop></D:propfind>").toByteArray()

        /** A path part as an address has it: everything but letters, digits and "-._~" as %XX of its UTF-8. */
        internal fun encode(s: String): String = buildString {
            for (b in s.toByteArray(Charsets.UTF_8)) {
                val c = b.toInt() and 0xFF
                if (c < 0x80 && (c.toChar().isLetterOrDigit() || c.toChar() in "-._~")) append(c.toChar()) else append("%%%02X".format(c))
            }
        }

        internal fun decode(s: String): String {
            if ('%' !in s) return s
            val out = ByteArrayOutputStream()
            var i = 0
            while (i < s.length) {
                val h = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
                if (h != null) { out.write(h); i += 3 } else { out.write(s[i].toString().toByteArray(Charsets.UTF_8)); i++ }
            }
            return NetText.decode(out.toByteArray())
        }

        /** The path in an address the server gave ("https://nas/dav/a%20b/", "/dav/a%20b"): decoded part by part. */
        internal fun hrefPath(href: String): String {
            var s = href.trim()
            val scheme = s.indexOf("://")
            if (scheme > 0) { val p = s.indexOf('/', scheme + 3); s = if (p < 0) "" else s.substring(p) }
            s = s.substringBefore('?').substringBefore('#')
            // (a "/" written as %2F in a name would make a path of it: such a name is not taken apart, it is left out)
            return s.split('/').filter { it.isNotEmpty() }.joinToString("/") { decode(it).let { d -> if ('/' in d) "" else d } }
        }

        internal fun parse(body: InputStream): List<Found> {
            val p = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            p.setInput(body, null)
            val out = ArrayList<Found>()
            var seen = false
            var href = ""; var dir = false; var size = 0L; var modified = 0L; var inType = false
            val text = StringBuilder()
            while (true) {
                when (p.next()) {
                    XmlPullParser.END_DOCUMENT -> break
                    XmlPullParser.START_TAG -> {
                        text.setLength(0)
                        when (p.name) {
                            "multistatus" -> seen = true
                            "response" -> { href = ""; dir = false; size = 0; modified = 0 }
                            "resourcetype" -> inType = true
                            "collection" -> if (inType) dir = true
                        }
                    }
                    XmlPullParser.TEXT -> text.append(p.text)
                    XmlPullParser.END_TAG -> {
                        when (p.name) {
                            "href" -> if (href.isEmpty()) href = text.toString()
                            "resourcetype" -> inType = false
                            "getcontentlength" -> text.toString().trim().toLongOrNull()?.let { size = it }
                            "getlastmodified" -> date(text.toString())?.let { modified = it }
                            "response" -> out += Found(hrefPath(href), dir, size, modified)
                        }
                        text.setLength(0)
                    }
                }
            }
            if (!seen) throw NetError(NetError.NO_DAV, "not a WebDAV answer")
            return out
        }

        private fun date(s: String): Long? = runCatching { ZonedDateTime.parse(s.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
    }
}
