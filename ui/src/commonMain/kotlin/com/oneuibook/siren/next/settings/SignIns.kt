package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.lyrics.MachineTranslate as MT
import com.oneuibook.siren.next.scrobble.Scrobbler
import com.oneuibook.siren.next.spotify.SpotifyAuth
import org.json.JSONObject

/**
 * The user's sign-ins as they go from one of their Sirens to another, in one piece (docs/ACCOUNT_HANDOVER_PLAN.md): what is in it, and
 * what is taken out of it. Only what [Kind] names is ever read from the vault for it: YouTube Music's cookie, the music servers'
 * passwords, the link's own secret and this device's own Spotify tokens are not.
 */
object SignIns {
    /** [key]: its name in the piece, and how the devices tell each other what was taken. */
    enum class Kind(val key: String) {
        /** The Client ID and a sign-in Spotify gave for the other device ([SpotifyAuth.Grant]). */
        SPOTIFY("spotify"),
        TRANSLATE("translate"),
        LASTFM("lastfm"),
        LISTENBRAINZ("listenbrainz"),
        /** The session of Spotify's web player: in test builds only. */
        WEB("spotify_web"),
    }

    /** The two cookies a session of open.spotify.com is, of all that the browser has of Spotify's. */
    class Web(val dc: String, val key: String?) {
        override fun toString() = "a session"

        companion object {
            /** Out of a page's whole cookie line; null: nobody is signed in there. */
            fun of(cookies: String?): Web? {
                val all = cookies.orEmpty().split(';').map { it.trim() }.filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
                return all["sp_dc"]?.takeIf(::isCookie)?.let { Web(it, all["sp_key"]?.takeIf(::isCookie)) }
            }
        }
    }

    class Lastfm(val key: String, val secret: String, val session: String, val user: String)
    class ListenBrainz(val token: String, val user: String)

    /** What came. [odd]: the names of what was there but is not known here, or not right. */
    class Came(val spotify: SpotifyAuth.Grant?, val translate: Map<String, String>, val lastfm: Lastfm?, val listenBrainz: ListenBrainz?, val web: Web?, val odd: List<String>) {
        override fun toString() = "sign-ins"
    }

    private const val VERSION = 1
    /** The translators' keys: in the piece, and in the vault. */
    private val KEYS = listOf("deepl" to MT.KEY_DEEPL, "google" to MT.KEY_GOOGLE, "papago_id" to MT.KEY_PAPAGO_ID, "papago_secret" to MT.KEY_PAPAGO_SECRET)
    private val CLIENT_ID = Regex("[0-9A-Fa-f]{32}")

    /** What this device has of it. [web]: a session of the web player is there, and may go. */
    fun here(prefs: SharedPreferences, auth: SpotifyAuth, scrobbler: Scrobbler, web: Boolean): Set<Kind> = buildSet {
        if (auth.configured && auth.loggedIn) add(Kind.SPOTIFY)
        if (KEYS.any { SecureVault.has(prefs, it.second) }) add(Kind.TRANSLATE)
        if (scrobbler.lastfmOn()) add(Kind.LASTFM)
        if (scrobbler.listenBrainzOn()) add(Kind.LISTENBRAINZ)
        if (web) add(Kind.WEB)
    }

    /** [kinds] in one piece, those that are here; null: none of them is. The caller writes over it once it is sent. */
    fun pack(kinds: Set<Kind>, prefs: SharedPreferences, scrobbler: Scrobbler, grant: SpotifyAuth.Grant?, web: Web?): ByteArray? {
        fun vault(k: String) = SecureVault.get(prefs, k)?.ifEmpty { null }
        val items = JSONObject()
        if (Kind.SPOTIFY in kinds && grant != null)
            items.put(Kind.SPOTIFY.key, JSONObject().put("client_id", grant.clientId).put("refresh_token", grant.refresh).put("scope", grant.scope))
        if (Kind.TRANSLATE in kinds) {
            val o = JSONObject()
            for ((name, k) in KEYS) vault(k)?.let { o.put(name, it) }
            if (o.length() > 0) items.put(Kind.TRANSLATE.key, o)
        }
        if (Kind.LASTFM in kinds) {
            val (key, secret, session) = listOf(Scrobbler.K_LF_KEY, Scrobbler.K_LF_SECRET, Scrobbler.K_LF_SESSION).map(::vault)
            if (key != null && secret != null && session != null)
                items.put(Kind.LASTFM.key, JSONObject().put("api_key", key).put("secret", secret).put("session", session).put("user", scrobbler.lastfmUser()))
        }
        if (Kind.LISTENBRAINZ in kinds) vault(Scrobbler.K_LB_TOKEN)?.let {
            items.put(Kind.LISTENBRAINZ.key, JSONObject().put("token", it).put("user", scrobbler.listenBrainzUser()))
        }
        if (Kind.WEB in kinds && web != null)
            items.put(Kind.WEB.key, JSONObject().put("sp_dc", web.dc).apply { web.key?.let { put("sp_key", it) } })
        if (items.length() == 0) return null
        return JSONObject().put("v", VERSION).put("items", items).toString().toByteArray(Charsets.UTF_8)
    }

    /** What is in [piece], each thing only when it looks like what it says it is; null: it is no such piece. */
    fun read(piece: ByteArray): Came? {
        val items = runCatching { JSONObject(String(piece, Charsets.UTF_8)) }.getOrNull()?.takeIf { it.optInt("v") >= 1 }?.optJSONObject("items") ?: return null
        val odd = ArrayList<String>()
        /** Of the item [k] what [f] makes of it. */
        fun <T> item(k: Kind, f: (JSONObject) -> T?): T? {
            if (!items.has(k.key)) return null
            return items.optJSONObject(k.key)?.let(f).also { if (it == null) odd += k.key }
        }
        val spotify = item(Kind.SPOTIFY) { o ->
            val (id, refresh, scope) = listOf("client_id", "refresh_token", "scope").map { text(o, it) }
            if (id != null && CLIENT_ID.matches(id) && refresh != null && isSecret(refresh, 2000)) SpotifyAuth.Grant(id, refresh, scope?.takeIf { s -> s.length <= 2000 && s.all { it == ' ' || it in '!'..'~' } }.orEmpty()) else null
        }
        val translate = item(Kind.TRANSLATE) { o ->
            KEYS.mapNotNull { (name, k) -> text(o, name)?.takeIf { isSecret(it, 500) }?.let { k to it } }.toMap().ifEmpty { null }
        }
        val lastfm = item(Kind.LASTFM) { o ->
            val (key, secret, session) = listOf("api_key", "secret", "session").map { n -> text(o, n)?.takeIf { isSecret(it, 500) } }
            if (key != null && secret != null && session != null) Lastfm(key, secret, session, name(o)) else null
        }
        val brainz = item(Kind.LISTENBRAINZ) { o -> text(o, "token")?.takeIf { isSecret(it, 500) }?.let { ListenBrainz(it, name(o)) } }
        val web = item(Kind.WEB) { o -> text(o, "sp_dc")?.takeIf(::isCookie)?.let { Web(it, text(o, "sp_key")?.takeIf(::isCookie)) } }
        // (a newer Siren's: said back by its name, and nothing is done with it)
        for (k in items.keys()) if (Kind.entries.none { it.key == k }) odd += k.filter { it in 'a'..'z' || it == '_' }.take(24)
        return Came(spotify, translate.orEmpty(), lastfm, brainz, web, odd.take(8))
    }

    private fun text(o: JSONObject, name: String): String? = (o.opt(name) as? String)?.ifEmpty { null }
    private fun name(o: JSONObject): String = text(o, "user").orEmpty().filter { !it.isISOControl() }.take(100)
    private fun isSecret(s: String, most: Int) = s.length in 1..most && s.all { it in '!'..'~' }
    /** What a cookie's value may be (RFC 6265), so that nothing else of a cookie can be written with it. */
    fun isCookie(s: String) = isSecret(s, 4000) && s.none { it in "\",;\\" }
}
