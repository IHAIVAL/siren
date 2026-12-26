package com.oneuibook.siren.next.net

import com.oneuibook.siren.next.core.ffi.ServerEntry
import com.oneuibook.siren.next.core.ffi.ServerFailure
import com.oneuibook.siren.next.core.ffi.ServerFolder
import com.oneuibook.siren.next.core.ffi.serverCleanPath
import com.oneuibook.siren.next.core.wire
import java.io.Closeable
import java.io.IOException

/**
 * A file or folder on a music server (docs/NETWORK_SOURCES_PLAN.md 4.1). [ServerEntry.path] is relative to the server's
 * root (an SMB share), "/"-separated, no leading slash; "" is the root itself. [ServerEntry.modified] is ms since 1970.
 */
typealias NetEntry = ServerEntry

/**
 * The three read-only things a way of reaching a server does. The core has its own for WebDAV and FTP; SMB is the app's
 * ([SmbFs]). Nothing is ever written to the server. Implementations are thread-safe and connect again by themselves after a
 * dropped connection.
 */
interface NetFs : Closeable {
    /** What is in [dir]. Throws [IOException] when it cannot be read. */
    fun list(dir: String): List<NetEntry>

    /** [path]'s entry, or null when it is not there. Throws [IOException] when the server cannot be asked. */
    fun stat(path: String): NetEntry?

    /** Copies up to [len] bytes of [path] from [pos] into [buf] at [off]; -1 past the end. Throws [IOException]. */
    fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int

    /** Lets the connection go; the next call makes another (the phone changed networks). */
    fun reset() {}
}

/** [fs] as the core asks it. */
internal class NetFolder(private val fs: NetFs) : ServerFolder {
    override fun list(dir: String): List<NetEntry> = said { fs.list(dir).map { it.copy(path = it.path.wire(), name = it.name.wire()) } }
    override fun stat(path: String): NetEntry? = said { fs.stat(path) }
    override fun read(path: String, at: Long, len: UInt): ByteArray = said {
        val b = ByteArray(len.toInt())
        val n = fs.read(path, at, b, 0, b.size)
        if (n == 0 && b.isNotEmpty()) throw IOException("no progress")
        if (n == b.size) b else b.copyOf(n.coerceAtLeast(0))
    }
    override fun reset() { runCatching { fs.reset() } }
    override fun leave() { runCatching { fs.close() } }
}

/** What [f] gives, its failure in the core's words. */
internal fun <T> said(f: () -> T): T = try { f() } catch (e: IOException) {
    throw ServerFailure.Said((e as? NetError)?.kind.orEmpty(), e.message.wire(), (e as? NetError)?.cert)
}

/**
 * The server could not be reached or refused the sign-in ([kind]: one of the values below, shown in words by the app).
 * [cert]: the fingerprint of the certificate it showed ([CERT], [CERT_CHANGED]).
 */
class NetError(val kind: String, message: String, cause: Throwable? = null, val cert: String? = null) : IOException(message, cause) {
    companion object {
        internal fun of(e: ServerFailure) = (e as ServerFailure.Said).let { NetError(it.kind.ifEmpty { OTHER }, it.why, it, it.cert) }

        const val UNREACHABLE = "unreachable"
        const val SIGN_IN = "sign_in"
        const val NO_SHARE = "no_share"
        const val NO_FOLDER = "no_folder"
        /** Its certificate is none the phone trusts, or is made out to another name. */
        const val CERT = "cert"
        /** It shows another certificate than the one the user trusted. */
        const val CERT_CHANGED = "cert_changed"
        /** It has no encryption to offer (an FTP server; only the user may go on without). */
        const val NO_TLS = "no_tls"
        /** Something answers, but it is no WebDAV server (or that address of it is none). */
        const val NO_DAV = "no_dav"
        /** The server came from another of the user's devices, its password was never typed on this one. */
        const val NO_PASSWORD = "no_password"
        /** A chosen folder that had songs shows none; they are kept until that is sure. */
        const val EMPTIED = "emptied"
        const val OTHER = "other"
    }
}

/** Joins a folder and a name the way [NetEntry.path] is written. */
internal fun netJoin(dir: String, name: String): String = if (dir.isEmpty()) name else "$dir/$name"

/** A folder as the user typed it, the way [NetEntry.path] is written: "/", "\" and spaces trimmed, "\" made "/". */
fun netCleanPath(p: String): String = serverCleanPath(p.wire())
