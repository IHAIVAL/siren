package com.oneuibook.siren.next.net

import android.content.SharedPreferences
import com.oneuibook.siren.next.SecureVault
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/**
 * A music server the user added (plan 4, 7): where it is and which of its folders hold music. The password is never
 * part of it: it is kept in [SecureVault] only ([NetSources.password]).
 *
 * [kind]: [SMB] for now (WebDAV and FTP come later, plan 3). [share]: the SMB share; [folders]: folders inside it
 * ("" = the whole share). [user] empty: a guest sign-in.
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
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind).put("name", name).put("host", host).put("port", port)
        .put("share", share).put("folders", JSONArray(folders)).put("user", user).put("domain", domain)

    /** What the user sees for it: its name, else "host/share". */
    fun label(): String = name.ifBlank { "$host/$share" }

    companion object {
        const val SMB = "smb"
        const val SMB_PORT = 445

        fun of(o: JSONObject): NetServer? {
            val id = o.optString("id", "")
            if (!ID.matches(id)) return null
            val fa = o.optJSONArray("folders")
            val folders = if (fa == null) listOf("") else (0 until fa.length()).map { netCleanPath(fa.optString(it, "")) }.distinct()
            return NetServer(id, o.optString("kind", SMB), o.optString("name", ""), o.optString("host", "").trim(),
                o.optInt("port", SMB_PORT), o.optString("share", "").trim(), folders.ifEmpty { listOf("") },
                o.optString("user", ""), o.optString("domain", ""))
        }

        private val ID = Regex("[0-9a-f]{8}")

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
    fun list(): List<NetServer> {
        val a = runCatching { JSONArray(prefs.getString(PREF, "[]")) }.getOrNull() ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(NetServer::of) }
    }

    fun get(id: String): NetServer? = list().firstOrNull { it.id == id }

    /** Adds or replaces [s]; [password] null keeps the one kept, "" removes it (a guest sign-in). */
    fun save(s: NetServer, password: String?): Boolean {
        if (password != null && !SecureVault.put(prefs, passwordKey(s.id), password)) return false
        val l = list().filter { it.id != s.id } + s
        prefs.edit().putString(PREF, JSONArray(l.map { it.toJson() }).toString()).apply()
        return true
    }

    fun remove(id: String) {
        SecureVault.remove(prefs, passwordKey(id))
        prefs.edit().putString(PREF, JSONArray(list().filter { it.id != id }.map { it.toJson() }).toString()).apply()
    }

    fun password(id: String): String? = SecureVault.get(prefs, passwordKey(id))

    companion object {
        const val PREF = "net_servers"
        fun passwordKey(id: String) = "net_password_$id"
    }
}
