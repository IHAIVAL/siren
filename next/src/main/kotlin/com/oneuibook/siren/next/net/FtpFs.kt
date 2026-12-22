package com.oneuibook.siren.next.net

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.Socket
import javax.net.ssl.SSLSocket

/**
 * A folder of an FTP server (a NAS, a router's USB disk; plan 3, 7). Encrypted (FTPS: AUTH TLS, or from the first byte on
 * port 990) unless [plain], which the user turns on for a server that has no encryption: the password and the music then
 * cross the network as they are. It never goes from one to the other by itself ([NetError.NO_TLS]).
 *
 * FTP reads a file from one place on, over a connection of its own, so one is left open and read on ([inOrder]); a read
 * elsewhere opens another. At most [SESSIONS] sign-ins at a time, fewer when the server allows fewer.
 *
 * Read-only: no command here changes anything on the server. The data connection always goes to [host] itself, whatever
 * address the server names. Paths are below the folder the server signs in to.
 */
class FtpFs(
    private val host: String,
    private val port: Int,
    private val user: String,
    private val password: String?,
    private val plain: Boolean,
    private val tls: NetTls,
) : NetFs {
    override val inOrder: Boolean get() = true

    private class Reply(val code: Int, val text: String)

    private inner class Session {
        /** Its own: the server must see this very control connection's TLS session on the data connections. */
        private val tls = this@FtpFs.tls.afresh()
        private fun shake(s: Socket): SSLSocket = tls.wrap(s, versions)
        private var control: Socket = NetTls.connect(host, port)
        private var input = BufferedInputStream(control.getInputStream())
        /** The server's names are UTF-8 (else guessed, [NetText.old], and sent back as the bytes they came as). */
        var utf8 = false
        var mlsd = false
        /** The folder signed in to, its bytes as ISO-8859-1, no slash at its end. */
        var home = ""
        private var epsv = true

        // (the file being read: its connection, and the place the next byte of it has)
        private var data: Socket? = null
        private var stream: InputStream? = null
        var path: String? = null
        var pos = 0L
        var lastUsed = 0L
        /** Bytes read of it since it was opened: a song being played or copied, or only a look at its tags. */
        var run = 0L

        init {
            try { signIn() } catch (e: Throwable) { drop(); throw e }
        }

        private fun signIn() {
            if (!plain && port == IMPLICIT) secure()
            val hi = reply()
            if (hi.code >= 400) throw Full(hi.text)
            if (!plain && port != IMPLICIT) {
                if (send("AUTH TLS").code != 234) throw NetError(NetError.NO_TLS, "the server has no TLS")
                secure()
            }
            var r = send("USER " + wire(user.ifEmpty { "anonymous" }))
            if (r.code == 331) r = send("PASS " + wire(if (user.isEmpty()) "siren@" else password.orEmpty()))
            if (r.code == 421) throw Full(r.text)
            // (some say "too many connections" with the answer for a wrong password)
            if (r.code != 230 && r.code != 202) throw if (count > 1) Full(r.text) else
                NetError(if (r.code == 530 || r.code == 332 || r.code == 331 || r.code == 430) NetError.SIGN_IN else NetError.OTHER, "sign-in refused (${r.code})")
            if (!plain) {
                send("PBSZ 0")
                if (send("PROT P").code != 200) throw NetError(NetError.NO_TLS, "the server encrypts no files")
            }
            val feat = send("FEAT").takeIf { it.code == 211 }?.text.orEmpty().uppercase().lines().map { it.trim() }
            mlsd = feat.any { it.startsWith("MLST") || it.startsWith("MLSD") }
            utf8 = feat.any { it == "UTF8" }
            if (utf8) send("OPTS UTF8 ON")
            val type = send("TYPE I")
            if (type.code >= 400) throw IOException("no binary transfers: " + type.text.take(120))
            val pwd = send("PWD")
            home = if (pwd.code != 257) "" else pwd.text.substringAfter('"', "").substringBeforeLast('"').replace("\"\"", "\"").trimEnd('/')
        }

        private fun secure() {
            val s = shake(control)
            control = s
            input = BufferedInputStream(s.getInputStream())
        }

        /** A name typed in the app, as it is sent. */
        private fun wire(s: String): String = String(s.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)

        /** [command]: bytes as ISO-8859-1. */
        fun send(command: String): Reply {
            // (a line break in a name would be a command of its own)
            if (command.any { it == '\r' || it == '\n' || it == '\u0000' }) throw NetError(NetError.NO_FOLDER, "a name no command can hold")
            // (0xFF is doubled: Telnet's own mark)
            val b = command.replace("\u00FF", "\u00FF\u00FF").toByteArray(Charsets.ISO_8859_1) + byteArrayOf(13, 10)
            control.getOutputStream().apply { write(b); flush() }
            return reply()
        }

        fun reply(): Reply {
            val first = line()
            val code = first.take(3).toIntOrNull() ?: throw IOException("not an FTP answer")
            val sb = StringBuilder(first)
            if (first.getOrNull(3) == '-') while (true) {
                val l = line()
                sb.append('\n').append(l)
                if (l.startsWith("$code ")) break
                if (sb.length > 256 * 1024) throw IOException("answer too long")
            }
            return Reply(code, sb.toString())
        }

        private fun line(): String {
            val b = ByteArrayOutputStream()
            while (true) {
                val c = input.read()
                if (c < 0) throw EOFException("the connection was closed")
                if (c == 10) return b.toString("ISO-8859-1").trimEnd('\r')
                if (b.size() > 64 * 1024) throw IOException("line too long")
                b.write(c)
            }
        }

        /** A data connection the server waits on, its port asked for with EPSV or PASV. */
        private fun passive(): Socket {
            if (epsv) {
                val r = send("EPSV")
                val p = if (r.code == 229) EPSV.find(r.text)?.groupValues?.get(1)?.toIntOrNull() else null
                if (p != null) return NetTls.connect(host, p, port)
                epsv = false
            }
            val r = send("PASV")
            val m = (if (r.code == 227) PASV.find(r.text) else null) ?: throw IOException("no data connection (${r.code})")
            return NetTls.connect(host, m.groupValues[1].toInt() * 256 + m.groupValues[2].toInt(), port)
        }

        /** Runs [command] and hands over its data connection; [from]: where in the file to begin. */
        private fun transfer(command: String, from: Long = 0): Socket {
            val s = passive()
            try {
                if (from > 0 && send("REST $from").code != 350) throw IOException("the server starts files only at their beginning")
                val r = send(command)
                if (r.code >= 400) throw when (r.code) {
                    550, 553, 450 -> NetError(NetError.NO_FOLDER, "not found (${r.code})")
                    530, 532 -> NetError(NetError.SIGN_IN, "refused (${r.code})")
                    else -> IOException("the server said ${r.code}")
                }
                return if (plain) s else shake(s)
            } catch (e: Throwable) {
                runCatching { s.close() }
                throw e
            }
        }

        /** What is in the folder [dir] (bytes as ISO-8859-1), the lines as they came. */
        fun lines(dir: String): List<String> {
            stop()
            // (gone to first, then listed without its name: a listing's own argument may be read as options or a pattern)
            val c = send("CWD " + dir.ifEmpty { "/" })
            if (c.code >= 400) throw NetError(NetError.NO_FOLDER, "not found (${c.code})")
            var s = try { transfer(if (mlsd) "MLSD" else "LIST") } catch (e: IOException) {
                if (!mlsd || e is NetError) throw e
                mlsd = false
                transfer("LIST")
            }
            val b = s.use { it.getInputStream().readBytes() }
            val end = reply()
            if (end.code >= 400) throw IOException("the listing broke off (${end.code})")
            return String(b, Charsets.ISO_8859_1).split('\n').map { it.trimEnd('\r') }.filter { it.isNotEmpty() }
        }

        fun open(path: String, wire: String, at: Long) {
            stop()
            val s = transfer("RETR $wire", at)
            data = s; stream = s.getInputStream()
            this.path = path; pos = at; run = 0
        }

        /** The next bytes of the open file; -1 at its end. */
        fun next(buf: ByteArray, off: Int, len: Int): Int {
            val s = stream ?: return -1
            var got = 0
            while (got < len) {
                val n = s.read(buf, off + got, len - got)
                if (n < 0) {
                    finish()
                    break
                }
                got += n; pos += n; run += n
            }
            return if (got == 0) -1 else got
        }

        private fun finish() {
            runCatching { data?.close() }
            data = null; stream = null; path = null
            // (an end that is none: the server says the transfer broke off)
            if (reply().code >= 400) throw IOException("the file broke off")
        }

        /** Leaves the open file: its connection is closed, and the server's word on that is read. */
        fun stop() {
            if (data == null) return
            runCatching { data?.close() }
            data = null; stream = null; path = null
            val was = control.soTimeout
            control.soTimeout = STOP_MS
            reply()
            control.soTimeout = was
        }

        fun drop() {
            runCatching { data?.close() }
            runCatching { control.close() }
        }
    }

    /** The server takes no more sign-ins at once. */
    private class Full(text: String) : IOException("the server is full: " + text.take(80))

    /**
     * TLS 1.2 first: a data connection must go on with the control connection's session (servers insist on it), and that
     * is the version where a session may be used many times. A server with 1.3 only gets that.
     */
    @Volatile private var versions = listOf("TLSv1.2")

    private val lock = Object()
    private val free = ArrayList<Session>()
    private var count = 0
    private var limit = SESSIONS
    @Volatile private var closed = false
    private var generation = 0

    /** A session to use: one that [fits], else one with no file open, else a new one, else a tag reader's, else the one unused for longest. */
    private fun take(fits: (Session) -> Boolean): Session {
        val end = System.currentTimeMillis() + WAIT_MS
        while (true) {
            synchronized(lock) {
                while (true) {
                    if (closed) throw IOException("closed")
                    val s = free.firstOrNull(fits) ?: free.firstOrNull { it.path == null } ?: if (count < limit) null else free.minWithOrNull(compareBy({ it.run >= SONG }, { it.lastUsed }))
                    if (s != null) { free.remove(s); return s }
                    if (count < limit) { count++; break }
                    val left = end - System.currentTimeMillis()
                    if (left <= 0) throw IOException("no connection became free")
                    lock.wait(left)
                }
            }
            try {
                return Session()
            } catch (e: Throwable) {
                val more = synchronized(lock) {
                    count--
                    // (as many as it lets in, from now on)
                    if (e is Full && count > 0) limit = count
                    lock.notifyAll()
                    e is Full && count > 0
                }
                if (more) continue
                if (!plain && e !is NetError && NetTls.noTls(e) && versions.size == 1 && versions[0] == "TLSv1.2") { versions = listOf("TLSv1.3"); continue }
                throw if (e is Full) NetError(NetError.OTHER, e.message ?: "full", e) else e
            }
        }
    }

    private fun give(s: Session, ok: Boolean, gen: Int) = synchronized(lock) {
        s.lastUsed = System.nanoTime()
        if (ok && !closed && gen == generation) free += s else { count--; s.drop() }
        lock.notifyAll()
    }

    /** [f] on a session; once more on a fresh one when the first had been cut off. */
    private fun <T> call(fits: (Session) -> Boolean = { false }, f: (Session) -> T): T {
        var last: IOException? = null
        repeat(2) {
            val s = take(fits)
            val gen = synchronized(lock) { generation }
            try {
                val r = f(s)
                give(s, true, gen)
                return r
            } catch (e: NetError) {
                // (the server's own answer: the session is as good as before, but for one about the encryption)
                give(s, e.kind == NetError.NO_FOLDER, gen)
                throw e
            } catch (e: IOException) {
                give(s, false, gen)
                last = e
                // (the others were most likely cut off with it)
                synchronized(lock) { free.forEach { it.drop(); count-- }; free.clear(); lock.notifyAll() }
            } catch (e: Throwable) {
                give(s, false, gen)
                throw e
            }
        }
        throw last!!
    }

    /** Names that are not UTF-8 on the server: path → its bytes (as ISO-8859-1), as last listed. */
    private val old = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** [path] as the server wants it: absolute, its bytes as ISO-8859-1. */
    private fun wire(s: Session, path: String): String {
        if (path.isEmpty()) return s.home
        old[path]?.let { return s.home + "/" + it }
        val utf = { p: String -> String(p.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1) }
        if (s.utf8 || path.all { it.code < 0x80 }) return s.home + "/" + utf(path)
        // (names kept from an earlier run: the folders on the way are listed for their bytes)
        var at = ""
        for (part in path.split('/')) {
            val p = netJoin(at, part)
            if (part.any { it.code >= 0x80 } && old[p] == null) runCatching { listOn(s, at) }.onFailure { if (it !is NetError) throw it }
            at = p
        }
        return s.home + "/" + (old[path] ?: (old[netParent(path)]?.let { it + "/" + utf(path.substringAfterLast('/')) } ?: utf(path)))
    }

    private fun listOn(s: Session, dir: String): List<NetEntry> {
        val w = wire(s, dir)
        val above = w.removePrefix(s.home).trimStart('/')
        val l = s.lines(w)
        return l.mapNotNull { if (s.mlsd) FtpList.mlsd(it) else FtpList.list(it) }.map { r ->
            val b = r.name.toByteArray(Charsets.ISO_8859_1)
            val name = NetText.strict(b, Charsets.UTF_8) ?: NetText.old(b) ?: r.name
            val path = netJoin(dir, name)
            val bytes = netJoin(above, r.name)
            if (String(path.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1) != bytes) old[path] = bytes
            NetEntry(path, name, r.dir, r.size, r.modified)
        }
    }

    override fun list(dir: String): List<NetEntry> = call { listOn(it, dir) }

    override fun stat(path: String): NetEntry? = try {
        if (path.isEmpty()) NetEntry("", "", true, 0, 0)
        else call { s -> listOn(s, netParent(path)).firstOrNull { it.path == path } }
    } catch (e: NetError) {
        if (e.kind == NetError.NO_FOLDER) null else throw e
    }

    override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (len <= 0) return 0
        return call({ it.path == path && it.pos == pos }) { s ->
            if (s.path != path || s.pos != pos) {
                val w = wire(s, path)
                s.open(path, w, pos)
            }
            s.next(buf, off, len)
        }
    }

    override fun reset() = synchronized(lock) {
        generation++
        free.forEach { it.drop(); count-- }
        free.clear()
        limit = SESSIONS
        lock.notifyAll()
    }

    override fun close() { closed = true; reset() }

    companion object {
        /** The port that is encrypted from the first byte. */
        const val IMPLICIT = 990
        /** The song playing, the next one (or its copy for the cache), and a scan. */
        const val SESSIONS = 3
        private const val WAIT_MS = 25_000L
        private const val SONG = 1024 * 1024L
        private const val STOP_MS = 5_000
        private val EPSV = Regex("\\(.{3}(\\d+).\\)")
        private val PASV = Regex("\\d+,\\d+,\\d+,\\d+,(\\d+),(\\d+)")
    }
}
