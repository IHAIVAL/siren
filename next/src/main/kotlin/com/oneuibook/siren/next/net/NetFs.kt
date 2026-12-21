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
}

/** The server could not be reached or refused the sign-in ([kind]: one of the KIND_ values, shown in words by the app). */
class NetError(val kind: String, message: String, cause: Throwable? = null) : IOException(message, cause) {
    companion object {
        const val UNREACHABLE = "unreachable"
        const val SIGN_IN = "sign_in"
        const val NO_SHARE = "no_share"
        const val NO_FOLDER = "no_folder"
        const val OTHER = "other"
    }
}

/** Joins a folder and a name the way [NetEntry.path] is written. */
internal fun netJoin(dir: String, name: String): String = if (dir.isEmpty()) name else "$dir/$name"

/** [path]'s folder ("" for the root). */
internal fun netParent(path: String): String = path.substringBeforeLast('/', "")

/** A folder as the user typed it, the way [NetEntry.path] is written: "/", "\" and spaces trimmed, "\" made "/". */
fun netCleanPath(p: String): String = p.replace('\\', '/').split('/').map { it.trim() }.filter { it.isNotEmpty() && it != "." }.joinToString("/")
