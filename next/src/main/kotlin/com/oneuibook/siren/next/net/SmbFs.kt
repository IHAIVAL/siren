package com.oneuibook.siren.next.net

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mserref.NtStatus
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.auth.NtlmAuthenticator
import com.hierynomus.smbj.common.SMBRuntimeException
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import java.io.IOException
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * A Windows shared folder or a NAS over SMB 2/3 (plan 3, 7; smbj, approved 12-21). SMB 1 is never spoken. With an
 * account the session is signed (the password itself never crosses the network, NTLMv2); the server's SMB 3 encryption
 * is used when it offers it. A guest (no user) cannot sign. Read-only: files are opened for reading and shared with
 * every other reader and writer on the server.
 *
 * One connection; it is made on first use and again after it drops ([call] retries once on a fresh one).
 */
class SmbFs(
    private val host: String,
    private val port: Int,
    private val shareName: String,
    private val user: String,
    private val domain: String,
    private val password: String?,
) : NetFs {
    private var client: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var share: DiskShare? = null
    @Volatile private var closed = false
    /** The server or the share takes encrypted connections only (it said no to one that is signed and not encrypted). */
    private var sealed = false

    /** Files kept open for reading (the one playing, the one fetched ahead, the one being tagged). */
    private val open = object : LinkedHashMap<String, File>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, File>): Boolean {
            if (size <= OPEN_MAX) return false
            runCatching { eldest.value.close() }
            return true
        }
    }

    @Synchronized
    private fun disk(): DiskShare {
        if (closed) throw IOException("closed")
        share?.takeIf { it.isConnected }?.let { return it }
        return try { connected() } catch (e: NetError) {
            if (sealed || user.isBlank() || (e.cause as? SMBApiException)?.status != NtStatus.STATUS_ACCESS_DENIED) throw e
            sealed = true
            // (an account without the right to it gets the same answer twice)
            try { connected() } catch (again: IOException) { sealed = false; throw again }
        }
    }

    private fun connected(): DiskShare {
        drop()
        val config = SmbConfig.builder()
            .withDialects(SMB2Dialect.SMB_3_1_1, SMB2Dialect.SMB_3_0_2, SMB2Dialect.SMB_3_0, SMB2Dialect.SMB_2_1, SMB2Dialect.SMB_2_0_2)
            .withSigningRequired(user.isNotBlank())
            .withEncryptData(sealed)
            // (Kerberos is for company networks; Android has none, and the PC app's Java comes without it)
            .withAuthenticators(NtlmAuthenticator.Factory())
            .withDfsEnabled(false)
            .withTimeout(20, TimeUnit.SECONDS)
            .withSoTimeout(30, TimeUnit.SECONDS)
            .build()
        val c = SMBClient(config)
        client = c
        val con = try { c.connect(host, port) } catch (e: IOException) {
            throw NetError(NetError.UNREACHABLE, "cannot reach the server", e)
        }
        connection = con
        val auth = if (user.isBlank()) AuthenticationContext.guest()
            else AuthenticationContext(user.trim(), (password ?: "").toCharArray(), domain.trim().ifEmpty { null })
        val s = try { con.authenticate(auth) } catch (e: SMBApiException) {
            throw NetError(if (e.status == NtStatus.STATUS_LOGON_FAILURE || e.status == NtStatus.STATUS_ACCESS_DENIED) NetError.SIGN_IN else NetError.OTHER, "sign-in refused", e)
        } catch (e: SMBRuntimeException) {
            throw NetError(NetError.SIGN_IN, "sign-in failed", e)
        }
        session = s
        val d = try { s.connectShare(shareName) as? DiskShare } catch (e: SMBApiException) {
            throw NetError(if (e.status == NtStatus.STATUS_BAD_NETWORK_NAME) NetError.NO_SHARE else if (e.status == NtStatus.STATUS_ACCESS_DENIED) NetError.SIGN_IN else NetError.OTHER, "share refused", e)
        } ?: throw NetError(NetError.NO_SHARE, "not a disk share")
        share = d
        return d
    }

    /** Lets the connection go (the next call makes another). */
    @Synchronized
    private fun drop() {
        synchronized(open) { open.values.forEach { runCatching { it.close() } }; open.clear() }
        runCatching { share?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close(true) }
        runCatching { client?.close() }
        share = null; session = null; connection = null; client = null
    }

    /** [drop], unless another thread already made a fresh connection after [d]'s. */
    @Synchronized
    private fun drop(d: DiskShare) { if (share === d) drop() }

    /** [f] on the share; once more on a fresh connection when the first try met a broken one. */
    private fun <T> call(f: (DiskShare) -> T): T {
        var last: Throwable? = null
        repeat(2) { attempt ->
            val d = disk()
            try {
                return f(d)
            } catch (e: SMBApiException) {
                throw mapped(e)
            } catch (e: NetError) {
                throw e
            } catch (e: SMBRuntimeException) {
                last = e
            } catch (e: IOException) {
                last = e
            }
            if (attempt == 0) drop(d)
        }
        throw (last as? IOException) ?: IOException(last)
    }

    private fun mapped(e: SMBApiException): IOException = when (e.status) {
        NtStatus.STATUS_OBJECT_NAME_NOT_FOUND, NtStatus.STATUS_OBJECT_PATH_NOT_FOUND -> NetError(NetError.NO_FOLDER, "not found", e)
        NtStatus.STATUS_ACCESS_DENIED -> NetError(NetError.SIGN_IN, "access denied", e)
        else -> IOException(e.message, e)
    }

    override fun list(dir: String): List<NetEntry> = call { d ->
        d.list(smb(dir)).filter { it.fileName != "." && it.fileName != ".." }.map {
            val isDir = it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L
            NetEntry(netJoin(dir, it.fileName), it.fileName, isDir, if (isDir) 0 else it.endOfFile, it.lastWriteTime.toEpochMillis())
        }
    }

    override fun stat(path: String): NetEntry? = try {
        call { d ->
            val i = d.getFileInformation(smb(path))
            NetEntry(path, path.substringAfterLast('/'), i.standardInformation.isDirectory, i.standardInformation.endOfFile,
                i.basicInformation.lastWriteTime.toEpochMillis())
        }
    } catch (e: NetError) {
        if (e.kind == NetError.NO_FOLDER) null else throw e
    }

    override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int = call { d ->
        val f = synchronized(open) {
            open[path] ?: d.openFile(smb(path), EnumSet.of(AccessMask.GENERIC_READ), EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ, SMB2ShareAccess.FILE_SHARE_WRITE, SMB2ShareAccess.FILE_SHARE_DELETE),
                SMB2CreateDisposition.FILE_OPEN, EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)).also { open[path] = it }
        }
        try {
            f.read(buf, pos, off, minOf(len, READ_MAX))
        } catch (e: SMBRuntimeException) {
            synchronized(open) { if (open[path] === f) open.remove(path) }
            runCatching { f.close() }
            throw e
        }
    }

    override fun reset() = drop()

    override fun close() {
        closed = true
        drop()
    }

    companion object {
        /** SMB is built in (the PC app may be built without: desktop/src/nosmb). */
        const val HERE = true
        const val OPEN_MAX = 4
        /** At most this much in one read request (well under what every SMB 2 server takes). */
        const val READ_MAX = 1024 * 1024

        private fun smb(path: String): String = path.replace('/', '\\')
    }
}
