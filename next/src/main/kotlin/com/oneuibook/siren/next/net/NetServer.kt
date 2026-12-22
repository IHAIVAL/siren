package com.oneuibook.siren.next.net

import android.content.SharedPreferences
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.Server
import com.oneuibook.siren.next.core.ffi.serverJson
import com.oneuibook.siren.next.core.ffi.serverOfJson
import com.oneuibook.siren.next.core.ffi.serverStampsJson
import com.oneuibook.siren.next.core.ffi.serverStampsOf
import com.oneuibook.siren.next.core.ffi.serversJson
import com.oneuibook.siren.next.core.ffi.serversOfJson
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import java.security.SecureRandom

/**
 * A music server the user added (plan 4, 7): where it is and which of its folders hold music. The password is never
 * part of it: it is kept in [SecureVault] only ([NetSources.password]).
 *
 * [kind]: [SMB], [DAV] or [FTP]. [share]: the SMB share, or the path of the WebDAV address ("" for FTP); [folders]:
 * folders inside it ("" = all of it). [user] empty: a guest sign-in. [plain]: FTP without encryption, turned on by the
 * user. [pin]: the fingerprint of the server's own certificate, once the user trusted it ([NetError.CERT]).
 */
data class NetServer(
    val id: String,
    val kind: String,
    val name: String,
    val host: String,
    val port: Int,
    val share: String,
    val folders: List<String>,
    val user: String = "",
    val domain: String = "",
    val plain: Boolean = false,
    val pin: String = "",
) {
    fun toJson(): JSONObject = JSONObject(serverJson(core()))

    internal fun core() = Server(id.wire(), kind.wire(), name.wire(), host.wire(), port, share.wire(), folders.wire(), user.wire(), domain.wire(), plain, pin.wire())

    /** What the user sees for it: its name, else "host/share". */
    fun label(): String = name.ifBlank { if (share.isEmpty()) host else "$host/$share" }

    /** The address as it is typed ([parse] gives the same server back); folders are not in it. */
    fun address(): String = when (kind) {
        DAV -> "https://" + host + (if (port != DAV_PORT) ":$port" else "") + "/" + share.replace("%", "%25").replace("?", "%3F").replace("#", "%23")
        FTP -> "ftp://" + host + if (port != FTP_PORT) ":$port" else ""
        else -> "\\\\" + host + (if (port != SMB_PORT) ":$port" else "") + "\\" + share
    }

    /** The same place as [o]: what was found there still holds. */
    fun samePlace(o: NetServer): Boolean = kind == o.kind && host == o.host && share == o.share

    companion object {
        const val SMB = "smb"
        const val DAV = "dav"
        const val FTP = "ftp"
        const val SMB_PORT = 445
        const val DAV_PORT = 443
        const val FTP_PORT = 21
        val KINDS = listOf(SMB, DAV, FTP)

        fun of(o: JSONObject): NetServer? = serverOfJson(o.toString().wire())?.let(::of)

        internal fun of(s: Server) = NetServer(s.id, s.kind, s.name, s.host, s.port, s.share, s.folders, s.user, s.domain, s.plain, s.pin)

        /** An address of [kind] as the user may type it; null when it is none. */
        fun parse(kind: String, address: String): Parsed? = when (kind) {
            DAV -> parseDav(address)
            FTP -> parseFtp(address)
            else -> parseSmb(address)
        }

        /** "https://nas.local:5006/music", "nas/remote.php/dav/files/me": the path is where everything starts. Never http. */
        fun parseDav(address: String): Parsed? {
            val s = address.trim().replace(Regex("^(https|davs|webdavs)://", RegexOption.IGNORE_CASE), "")
            if ("://" in s) return null
            val (host, port) = hostPort(s.substringBefore('/'), DAV_PORT) ?: return null
            val path = s.substringAfter('/', "").substringBefore('?').substringBefore('#')
            return Parsed(host, port, path.split('/').filter { it.isNotBlank() }.joinToString("/") { percent(it) }, "")
        }

        /** A part of a web address as it reads ("%EC%9D%8C" the letter it stands for). */
        private fun percent(s: String): String {
            if ('%' !in s) return s
            val out = java.io.ByteArrayOutputStream()
            var i = 0
            while (i < s.length) {
                val h = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
                if (h != null) { out.write(h); i += 3 } else { out.write(s[i].toString().toByteArray()); i++ }
            }
            return NetText.decode(out.toByteArray())
        }

        /** "ftp://192.168.0.5:2121/Music", "nas/Music": the path is a folder of the account's. */
        fun parseFtp(address: String): Parsed? {
            val s = address.trim().replace(Regex("^(ftps?|ftpes)://", RegexOption.IGNORE_CASE), "")
            if ("://" in s) return null
            val (host, port) = hostPort(s.substringBefore('/'), FTP_PORT) ?: return null
            return Parsed(host, port, "", netCleanPath(s.substringAfter('/', "")))
        }

        /** "host", "host:port", "[::1]:port". */
        private fun hostPort(s0: String, usual: Int): Pair<String, Int>? {
            val s = s0.trim()
            val close = s.lastIndexOf(']')
            val colon = s.lastIndexOf(':').takeIf { it > close } ?: -1
            // (an account in the address would keep its password in it)
            val host = if (colon >= 0) s.substring(0, colon) else s
            val port = if (colon >= 0) s.substring(colon + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null else usual
            if (host.isEmpty() || host.any { it.isWhitespace() || it == '@' || it == '\\' } || close < 0 && ':' in host) return null
            return host to port
        }

        /** A new server's id: 8 random hex digits (part of its songs' ids, never shown). */
        fun newId(): String {
            val b = ByteArray(4).also { SecureRandom().nextBytes(it) }
            return b.joinToString("") { "%02x".format(it) }
        }

        /**
         * An address as the user may type it: "\\PC\Music\Albums", "smb://nas.local:4450/music/a", "PC/Music"; into
         * (host, port, share, folder). Null when there is no host or share.
         */
        fun parseSmb(address: String): Parsed? {
            var s = address.trim().replace('\\', '/')
            if (s.startsWith("smb://", true)) s = s.substring(6)
            s = s.trimStart('/')
            val parts = s.split('/').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size < 2) return null
            var host = parts[0]
            var port = SMB_PORT
            // (a port after the host; an IPv6 address in [] keeps its own colons)
            val colon = host.lastIndexOf(':')
            if (colon > 0 && !host.endsWith("]") && host.indexOf(':') == colon) {
                port = host.substring(colon + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                host = host.substring(0, colon)
            }
            if (host.isEmpty() || host.any { it.isWhitespace() || it == '@' }) return null
            return Parsed(host, port, parts[1], parts.drop(2).joinToString("/"))
        }
    }

    data class Parsed(val host: String, val port: Int, val share: String, val folder: String)
}

/**
 * The user's servers (plan 7): their places in the app's preferences as JSON ([PREF]), each password in [SecureVault]
 * under [passwordKey] (never in the JSON, the settings backup or a report: the backup leaves out "enc:" values and
 * names with "password" in them).
 */
class NetSources(private val prefs: SharedPreferences) {
    fun list(): List<NetServer> = serversOfJson(prefs.getString(PREF, "").wire()).map(NetServer::of)

    private fun put(l: List<NetServer>) = prefs.edit().putString(PREF, serversJson(l.map { it.core() })).apply()

    fun get(id: String): NetServer? = list().firstOrNull { it.id == id }

    /** Adds or replaces [s]; [password] null keeps the one kept, "" removes it (a guest sign-in). */
    fun save(s: NetServer, password: String?): Boolean {
        if (password != null && !SecureVault.put(prefs, passwordKey(s.id), password)) return false
        put(list().filter { it.id != s.id } + s)
        if (password != null) needPassword(s.id, false)
        return true
    }

    /** Whether [id]'s password was never typed on this device (the server came from another of the user's Sirens). */
    fun needsPassword(id: String): Boolean = id in prefs.getStringSet(NEED, emptySet()).orEmpty()

    fun needPassword(id: String, need: Boolean) {
        val now = prefs.getStringSet(NEED, emptySet()).orEmpty()
        if (need != id in now) prefs.edit().putStringSet(NEED, if (need) now + id else now - id).apply()
    }

    /** When each server was last changed, on whichever device; one taken away as a negative time (the user's Sirens keep the same list). */
    fun stamps(): Map<String, Long> = serverStampsOf(prefs.getString(STAMPS, "").wire())

    fun stamp(id: String, at: Long) { prefs.edit().putString(STAMPS, serverStampsJson(stamps() + (id to at))).apply() }

    fun remove(id: String) {
        SecureVault.remove(prefs, passwordKey(id))
        needPassword(id, false)
        put(list().filter { it.id != id })
    }

    fun password(id: String): String? = SecureVault.get(prefs, passwordKey(id))

    companion object {
        const val PREF = "net_servers"
        const val STAMPS = "net_servers_at"
        // (its name has no "password": the settings backup would leave it out)
        const val NEED = "net_servers_unsigned"
        fun passwordKey(id: String) = "net_password_$id"
    }
}
