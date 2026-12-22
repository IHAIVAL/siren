package com.oneuibook.siren.next.net

import java.io.Closeable
import java.io.IOException

/**
 * A file or folder on a music server (docs/NETWORK_SOURCES_PLAN.md 4.1). [path] is relative to the server's root (an
 * SMB share), "/"-separated, no leading slash; "" is the root itself. [modified] is ms since 1970.
 */
data class NetEntry(val path: String, val name: String, val dir: Boolean, val size: Long, val modified: Long)

/**
 * The three read-only things every way of reaching a server (SMB, WebDAV, FTP, …) does; scanning, playing and the
 * covers are written once on top of them. Nothing is ever written to the server. Implementations are thread-safe and
 * connect again by themselves after a dropped connection.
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

    /** A file is read best in order, from one place on (FTP: every other place is a new connection). */
    val inOrder: Boolean get() = false
}

/**
 * The server could not be reached or refused the sign-in ([kind]: one of the values below, shown in words by the app).
 * [cert]: the fingerprint of the certificate it showed ([CERT], [CERT_CHANGED]).
 */
class NetError(val kind: String, message: String, cause: Throwable? = null, val cert: String? = null) : IOException(message, cause) {
    companion object {
        const val UNREACHABLE = "unreachable"
        const val SIGN_IN = "sign_in"
        const val NO_SHARE = "no_share"
        const val NO_FOLDER = "no_folder"
        /** Its certificate is none the phone trusts, or is made out to another name ([NetTls]). */
        const val CERT = "cert"
        /** It shows another certificate than the one the user trusted. */
        const val CERT_CHANGED = "cert_changed"
        /** It has no encryption to offer (an FTP server; only the user may go on without). */
        const val NO_TLS = "no_tls"
        /** Something answers, but it is no WebDAV server (or that address of it is none). */
        const val NO_DAV = "no_dav"
        /** The server came from another of the user's devices, its password was never typed on this one. */
        const val NO_PASSWORD = "no_password"
        const val OTHER = "other"
    }
}

/** Joins a folder and a name the way [NetEntry.path] is written. */
internal fun netJoin(dir: String, name: String): String = if (dir.isEmpty()) name else "$dir/$name"

/** [path]'s folder ("" for the root). */
internal fun netParent(path: String): String = path.substringBeforeLast('/', "")

/** A folder as the user typed it, the way [NetEntry.path] is written: "/", "\" and spaces trimmed, "\" made "/". */
fun netCleanPath(p: String): String = p.replace('\\', '/').split('/').map { it.trim() }.filter { it.isNotEmpty() && it != "." }.joinToString("/")
