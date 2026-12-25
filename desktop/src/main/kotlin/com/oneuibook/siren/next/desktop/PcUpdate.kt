package com.oneuibook.siren.next.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.lang.module.ModuleDescriptor.Version
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.util.Base64
import java.util.concurrent.Executor

/**
 * Newer versions of Siren for this PC. They come from this project's releases on GitHub (`pc-v<version>`) and nowhere else, over
 * https; what was fetched has to be the very file the release names (SHA-256, twice: the release's own `.sha256` file and what GitHub
 * itself counted) before a byte of it is unpacked. Nothing is fetched, and nothing is replaced, before the user pressed for it.
 *
 * A signature: once [KEY] holds a key, a release without a `.sig` made with it is refused as well. There is none yet (the user
 * decided on 12-23 to stay unsigned for now), so a release is as trustworthy as the project's GitHub account.
 *
 * [from]: where releases are read; the check and the tests have one of their own.
 */
class PcUpdate(private val place: PcPlace, private val io: Executor, private val now: String = VERSION, private val from: From = GitHub, private val key: PublicKey? = KEY) {
    sealed interface Step {
        data object Idle : Step
        data object Asking : Step
        /** There is nothing newer. */
        data object Latest : Step
        data class Found(val release: Release) : Step { override fun toString() = "Found(${release.version})" }
        data class Fetching(val release: Release, val done: Float) : Step { override fun toString() = "Fetching(${release.version})" }
        /** Fetched, looked at and unpacked: it takes this one's place at the user's word. */
        data class Ready(val version: String) : Step
        data class Failed(val why: Why, val release: Release? = null) : Step { override fun toString() = "Failed($why)" }
    }

    /** Not reached; not the file the release names; no room on the disk. */
    enum class Why { REACH, WRONG, ROOM }

    /** [sum]: what GitHub counted, null when it does not say. */
    class Release(val version: String, val page: String, val zip: String, val bytes: Long, val sum: String?, val sums: String, val sig: String?)

    /** Where releases are read. */
    interface From {
        /** The list of releases, as GitHub writes it. */
        fun list(): String
        fun open(url: String): InputStream
    }

    private val at = MutableStateFlow<Step>(place.ready()?.let { Step.Ready(it) } ?: Step.Idle)
    val step: StateFlow<Step> = at
    /** Something newer is known: the dot. */
    val known: Boolean get() = at.value.let { it is Step.Found || it is Step.Ready || it is Step.Fetching || it is Step.Failed && it.release != null }

    /** [quiet]: nobody asked, so nothing is said when it cannot be reached. */
    fun look(quiet: Boolean = false) {
        if (at.value.let { it is Step.Asking || it is Step.Fetching || it is Step.Ready }) return
        val before = at.value
        at.value = Step.Asking
        io.execute {
            at.value = try { pick(from.list(), now)?.let { Step.Found(it) } ?: Step.Latest }
            catch (_: Exception) { if (quiet) before else Step.Failed(Why.REACH) }
        }
    }

    fun fetch(r: Release) {
        if (at.value is Step.Fetching) return
        at.value = Step.Fetching(r, 0f)
        io.execute {
            at.value = try { bring(r) { at.value = Step.Fetching(r, it) }; Step.Ready(r.version) }
            catch (e: Refused) { Step.Failed(e.why, r) }
            catch (_: Exception) { Step.Failed(Why.REACH, r) }
        }
    }

    /** The user's word: the new version starts from where it lies, waits for this one's end and takes its place. False: it did not start. */
    fun replace(quit: () -> Unit): Boolean {
        if (place.ready() == null || runCatching { place.start(place.fresh, "--place", "${ProcessHandle.current().pid()}") }.isFailure) return false
        quit()
        return true
    }

    private class Refused(val why: Why) : Exception("$why")

    internal fun bring(r: Release, said: (Float) -> Unit = {}) {
        place.root.mkdirs()
        // (the zip, what is in it, and the copy that is made of that)
        if (place.root.usableSpace < r.bytes * 8) throw Refused(Why.ROOM)
        val zip = File(place.root, "fetched.zip")
        try {
            val sum = MessageDigest.getInstance("SHA-256")
            var got = 0L
            from.open(r.zip).use { i -> zip.outputStream().use { o ->
                val b = ByteArray(1 shl 16)
                while (true) {
                    val n = i.read(b)
                    if (n < 0) break
                    got += n
                    if (got > r.bytes) throw Refused(Why.WRONG)
                    sum.update(b, 0, n)
                    o.write(b, 0, n)
                    said(got.toFloat() / r.bytes)
                }
            } }
            val really = sum.digest().joinToString("") { "%02x".format(it) }
            val named = small(r.sums).decodeToString().trim().substringBefore(' ').lowercase()
            if (got != r.bytes || really != named || r.sum != null && r.sum != really) throw Refused(Why.WRONG)
            if (key != null && !signed(zip, r.sig?.let(::small), key)) throw Refused(Why.WRONG)
            try { place.unpack(zip, r.version) } catch (_: Exception) { throw Refused(Why.WRONG) }
        } finally { zip.delete() }
    }

    private fun small(url: String): ByteArray = from.open(url).use { it.readNBytes(4096) }

    /** GitHub, and only this project's releases there. */
    object GitHub : From {
        override fun list(): String = open("https://api.github.com/repos/$REPO/releases?per_page=100").use { i ->
            val b = i.readNBytes(MOST_LIST + 1)
            if (b.size > MOST_LIST) throw IOException("too long a list")
            b.decodeToString()
        }

        override fun open(url: String): InputStream {
            var at = url
            // (GitHub sends a file's reader on to where it keeps them; Java would follow without asking whether that is still GitHub)
            repeat(4) {
                if (!trusted(at)) throw IOException("not GitHub's")
                val c = URI(at).toURL().openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 10_000
                c.readTimeout = 20_000
                c.setRequestProperty("User-Agent", "Siren-PC-Updater")
                when (val code = c.responseCode) {
                    200 -> return c.inputStream
                    301, 302, 303, 307, 308 -> at = c.getHeaderField("Location") ?: throw IOException("sent nowhere")
                    else -> throw IOException("HTTP $code")
                }
                c.disconnect()
            }
            throw IOException("sent on too often")
        }
    }

    companion object {
        const val REPO = "IHAIVAL/siren"
        const val TAG = "pc-v"
        /** Looked for by itself once a day, while Siren lies at its place on the PC (설정 > 정보). */
        const val AUTO = "pc_update_auto"
        private const val MOST_LIST = 4 shl 20
        /** The key releases are signed with (Ed25519); null: they are not signed. */
        val KEY: PublicKey? = null

        fun newer(a: String, b: String): Boolean = runCatching { Version.parse(a) > Version.parse(b) }.getOrDefault(false)

        /** Only this project's GitHub releases over https, and where GitHub keeps their files. */
        fun trusted(url: String): Boolean {
            val u = runCatching { URI(url) }.getOrNull() ?: return false
            if (u.scheme != "https" || u.port != -1 || u.userInfo != null) return false
            val path = u.path.orEmpty().lowercase()
            return when (u.host?.lowercase()) {
                "api.github.com" -> path == "/repos/$REPO/releases".lowercase()
                "github.com" -> path.startsWith("/$REPO/releases/".lowercase()) && ".." !in path
                "objects.githubusercontent.com", "release-assets.githubusercontent.com" -> true
                else -> false
            }
        }

        /** The newest release for the PC in GitHub's [list] that is newer than [now] and has all its files; null: none. */
        internal fun pick(list: String, now: String): Release? {
            val all = JSONArray(list)
            return (0 until all.length()).mapNotNull { all.optJSONObject(it) }.mapNotNull { o ->
                val v = o.optString("tag_name").takeIf { it.startsWith(TAG) && !o.optBoolean("draft") }?.removePrefix(TAG) ?: return@mapNotNull null
                if (!VERSIONS.matches(v) || !newer(v, now)) return@mapNotNull null
                val files = o.optJSONArray("assets") ?: return@mapNotNull null
                fun file(name: String) = (0 until files.length()).mapNotNull { files.optJSONObject(it) }.firstOrNull { it.optString("name") == name }
                fun url(name: String) = file(name)?.optString("browser_download_url")?.takeIf { it.isNotEmpty() }
                val name = "siren-pc-$v.zip"
                val zip = file(name) ?: return@mapNotNull null
                Release(v, o.optString("html_url"), url(name) ?: return@mapNotNull null, zip.optLong("size"),
                    zip.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
                    url("$name.sha256") ?: return@mapNotNull null, url("$name.sig"))
            }.maxWithOrNull(compareBy { Version.parse(it.version) })
        }

        private val VERSIONS = Regex("""\d+\.\d+\.\d+(-[0-9A-Za-z.]+)?""")

        internal fun signed(f: File, sig: ByteArray?, key: PublicKey): Boolean = sig != null && runCatching {
            Signature.getInstance("Ed25519").run {
                initVerify(key)
                f.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; update(b, 0, n) } }
                verify(Base64.getMimeDecoder().decode(sig))
            }
        }.getOrDefault(false)
    }
}
