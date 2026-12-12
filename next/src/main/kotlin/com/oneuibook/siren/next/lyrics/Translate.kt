package com.oneuibook.siren.next.lyrics

import android.content.Context
import android.content.SharedPreferences
import android.icu.util.ULocale
import android.os.CancellationSignal
import android.view.translation.TranslationCapability
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationSpec
import android.view.translation.Translator
import com.oneuibook.siren.next.SecureVault
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A translator: source texts in [from] → their translations in [to] (same size), or null on failure. */
fun interface LineTranslator {
    @Throws(Exception::class)
    fun translate(texts: List<String>, from: String, to: String): List<String>?
}

/**
 * Lyrics machine translation (old LyricsTranslate, 9.5.31, off by default). Only lines whose source has no translation
 * of its own are translated, into the app's language, and the lyrics say which engine did it ([Lyrics.transBy]).
 *  • device — Android's on-device translation (android.view.translation, Android 12+). Whether a phone has a
 *             translation service, and for which languages, depends on the phone; nothing leaves the device.
 *  • deepl / google / papago — the official APIs with the user's own key (in [SecureVault], sent only to that service,
 *             fixed https hosts).
 *  • gweb   — Google's keyless web translation (translate.googleapis.com, the one the browser add-on uses; no key, no
 *             token, unofficial, so it may stop answering). Free, so it is also laid on the synced lyrics at once while the
 *             human translation is still looked for, which then replaces it ([quickFirst], BitChord study 12-12).
 */
object MachineTranslate {
    const val PREF_ENGINE = "lyr_mt_engine"
    const val OFF = "off"; const val DEVICE = "device"; const val DEEPL = "deepl"; const val GOOGLE = "google"; const val PAPAGO = "papago"
    const val GWEB = "gweb"
    val ENGINES = listOf(OFF, GWEB, DEVICE, DEEPL, GOOGLE, PAPAGO)
    const val KEY_DEEPL = "mt_deepl_key"; const val KEY_GOOGLE = "mt_google_key"
    const val KEY_PAPAGO_ID = "mt_papago_id"; const val KEY_PAPAGO_SECRET = "mt_papago_secret"
    val KEYS = listOf(KEY_DEEPL, KEY_GOOGLE, KEY_PAPAGO_ID, KEY_PAPAGO_SECRET)

    private const val DEEPL_FREE = "https://api-free.deepl.com/v2/translate"
    private const val DEEPL_PRO = "https://api.deepl.com/v2/translate"
    private const val GOOGLE_URL = "https://translation.googleapis.com/language/translate/v2"
    private const val PAPAGO_URL = "https://papago.apigw.ntruss.com/nmt/v1/translation"
    private const val GWEB_URL = "https://translate.googleapis.com/translate_a/single"
    /** The only hosts the engines talk to (https only). */
    val HOSTS = setOf("api-free.deepl.com", "api.deepl.com", "translation.googleapis.com", "papago.apigw.ntruss.com", "translate.googleapis.com")
    /** gweb: characters per call, calls at once, and the time the whole answer may take. */
    const val GWEB_BATCH = 3500
    const val GWEB_PARALLEL = 2
    const val GWEB_LIMIT_MS = 12_000L

    fun engine(p: SharedPreferences): String = p.getString(PREF_ENGINE, OFF)?.takeIf { it in ENGINES } ?: OFF
    fun enabled(p: SharedPreferences) = engine(p) != OFF

    /**
     * The engine's name (also what the lyrics' source sheet says). [deviceName]: the on-device one in the app's language;
     * [gwebName]: the keyless Google one ("Google 번역 (키 없음)" in the settings list, "Google 기계 번역" in the sheet).
     */
    fun engineName(e: String, deviceName: String, offName: String = "", gwebName: String = "Google"): String = when (e) {
        DEVICE -> deviceName; DEEPL -> "DeepL"; GOOGLE -> "Google Cloud Translation"; PAPAGO -> "Papago (NAVER Cloud)"; GWEB -> gwebName; else -> offName
    }

    /**
     * The engine is laid on the synced lyrics as soon as they show, before the web translation is looked for (which
     * replaces its lines when it comes). Only the keyless one: the others would spend the user's own quota on lines the
     * web may translate anyway.
     */
    fun quickFirst(e: String) = e == GWEB

    /** "ko" / "en" / "ja": the app's language (other languages: English). */
    fun targetLang(lang: String): String = if (lang == "ko" || lang == "ja") lang else "en"

    /** Is the chosen engine ready (key entered / service present)? For the settings screen. */
    fun ready(c: Context, p: SharedPreferences, e: String): Boolean = when (e) {
        DEVICE -> deviceAvailable(c)
        DEEPL -> SecureVault.has(p, KEY_DEEPL)
        GOOGLE -> SecureVault.has(p, KEY_GOOGLE)
        PAPAGO -> SecureVault.has(p, KEY_PAPAGO_ID) && SecureVault.has(p, KEY_PAPAGO_SECRET)
        else -> true
    }

    // ---- the lines (pure, for tests) ---------------------------------------------------------------------------

    fun alreadyIn(s: String, lang: String): Boolean {
        var letters = 0; var hit = 0
        for (ch in s) {
            if (!ch.isLetter()) continue
            letters++
            when {
                lang == "ko" && ch in '가'..'힣' -> hit++
                lang == "ja" && (ch in '぀'..'ヿ' || ch in '一'..'鿿') -> hit++
                lang == "en" && ch.code < 0x250 -> hit++
            }
        }
        return letters > 0 && hit * 2 > letters
    }

    /** The lines an engine would be asked for: no translation yet, not a credit, letters, not in [target] already. */
    fun wanted(l: Line, target: String): Boolean {
        val t = l.text.trim()
        return !l.credit && l.trans.isNullOrBlank() && t.length >= 2 && t.any { it.isLetter() } && !alreadyIn(t, target)
    }

    /** Every line that could be translated has a translation (old allTranslated). */
    fun allTranslated(r: Lyrics, target: String) = r.lines.none { wanted(it, target) }

    /** Script of the source text, for the engines that need a source language (old guessLang). */
    fun guessLang(lines: List<String>): String {
        var kana = 0; var hangul = 0; var han = 0; var latin = 0
        for (s in lines) for (ch in s) when {
            ch in '぀'..'ヿ' -> kana++
            ch in '가'..'힣' -> hangul++
            ch in '一'..'鿿' -> han++
            ch.isLetter() && ch.code < 0x250 -> latin++
        }
        if (kana > 0 && kana + han >= latin) return "ja"
        if (hangul > latin && hangul > han) return "ko"
        if (han > latin) return "zh"
        return "en"
    }

    private fun isHangul(ch: Char) = ch in '가'..'힣' || ch in 'ᄀ'..'ᇿ' || ch in '㄰'..'㆏'
    private fun isKana(ch: Char) = ch in '぀'..'ヿ' || ch in 'ㇰ'..'ㇿ'
    private fun isHan(ch: Char) = ch in '一'..'鿿' || ch in '㐀'..'䶿'
    private fun isLatin(ch: Char) = Character.isLetter(ch) && ch.code < 0x250

    /**
     * A line's own language (old LocalTranslate.lineLang, L1-E1): Hangul → ko; kana → ja; Han only → the song's language
     * when that is ja or zh, else zh; Latin letters only → en; anything else → the song's language.
     */
    fun lineLang(line: String, songLang: String): String {
        var hangul = false; var kana = false; var han = false; var latin = false; var other = false
        for (ch in line) when {
            isHangul(ch) -> hangul = true
            isKana(ch) -> kana = true
            isHan(ch) -> han = true
            isLatin(ch) -> latin = true
            Character.isLetter(ch) -> other = true
        }
        if (hangul) return "ko"
        if (kana) return "ja"
        if (han && !latin && !other) return if (songLang == "ja" || songLang == "zh") songLang else "zh"
        if (latin && !han && !other) return "en"
        return songLang
    }

    /**
     * [texts] into [target] group by group, each group in its own language (a Japanese song's English lines go as
     * English); lines already in [target] are skipped; a failed group leaves only its own lines untranslated. One entry per
     * text, in order: the translation or null (old LocalTranslate.byLine).
     */
    fun byLine(texts: List<String>, songLang: String, target: String, tr: LineTranslator): List<String?> {
        val out = arrayOfNulls<String>(texts.size)
        val groups = LinkedHashMap<String, MutableList<Int>>()
        for ((i, t) in texts.withIndex()) {
            val lang = lineLang(t, songLang)
            if (lang == target) continue
            groups.getOrPut(lang) { ArrayList() }.add(i)
        }
        for ((lang, idx) in groups) {
            val got = try { tr.translate(idx.map { texts[it] }, lang, target) } catch (_: Exception) { null }
            if (got == null || got.size != idx.size) continue
            for ((k, i) in idx.withIndex()) out[i] = got[k]
        }
        return out.toList()
    }

    /**
     * [r]'s lines without a translation translated by [engine] into [target] (kept ones from [TransMemory] first, the rest
     * from [ask], one entry per text or null); null when nothing changed. The site's own translations stay (user
     * 2026-12-01: original > the site's translation > pronunciation > the engine for the rest).
     */
    fun fill(r: Lyrics, engine: String, target: String, name: String, ask: (List<String>, List<String>) -> List<String?>?): Lyrics? {
        if (engine == OFF || r.lines.isEmpty()) return null
        val todo = LinkedHashMap<String, String?>()
        for (l in r.lines) if (wanted(l, target)) todo[l.text.trim()] = null
        if (todo.isEmpty()) return null
        val src = ArrayList<String>()
        for (t in todo.keys) { val kept = TransMemory.get(engine, target, t); if (kept != null) todo[t] = kept else src += t }
        if (src.isNotEmpty()) {
            val out = runCatching { ask(src, r.lines.map { it.text }) }.getOrNull()
            if (out != null && out.size == src.size) {
                val made = LinkedHashMap<String, String>()
                for (i in src.indices) {
                    val tr = out[i]?.trim()
                    todo[src[i]] = tr
                    if (!tr.isNullOrEmpty() && !tr.equals(src[i], ignoreCase = true)) made[src[i]] = tr
                }
                TransMemory.putAll(engine, target, made)
            }
        }
        var any = false
        val lines = r.lines.map { l ->
            if (!l.trans.isNullOrBlank()) return@map l
            val t = l.text.trim()
            val tr = todo[t]?.trim()
            if (!tr.isNullOrEmpty() && !tr.equals(t, ignoreCase = true) && !l.credit) { any = true; l.copy(trans = tr) } else l
        }
        return if (any) r.copy(lines = lines, transBy = name) else null
    }

    // ---- the engines -------------------------------------------------------------------------------------------

    /** The engine [e]'s answer for [src] ([all]: every line of the song, for its language), one entry per text. Worker thread. */
    fun ask(c: Context, p: SharedPreferences, e: String, src: List<String>, all: List<String>, target: String): List<String?>? = when (e) {
        DEVICE -> byLine(src, guessLang(all), target) { t, f, to -> device(c, t, f, to) }
        DEEPL -> byLine(src, guessLang(all), target) { t, f, to -> deepl(p, t, f, to) }
        GOOGLE -> byLine(src, guessLang(all), target) { t, f, to -> google(p, t, f, to) }
        PAPAGO -> papago(p, src, target)
        GWEB -> gweb(src, target) { q -> gwebCall(q, target) }
        else -> null
    }

    // ---- gweb: the keyless Google web translation (pure parts for tests) ---------------------------------------

    /** The marker after line [i] of a batch: U+E000, the index in 4 digits, U+E001 (private-use, left alone by the engine). */
    fun gwebMarker(i: Int): String = "\uE000" + String.format(Locale.ROOT, "%04d", i) + "\uE001"

    /** A batch's text: every line followed by a newline, its marker and a newline (the last one too, so every line ends). */
    fun gwebText(lines: List<String>): String {
        val sb = StringBuilder()
        for ((i, l) in lines.withIndex()) sb.append(l.replace('\n', ' ')).append('\n').append(gwebMarker(i)).append('\n')
        return sb.toString()
    }

    /** Lines split into batches of at most [GWEB_BATCH] characters of [gwebText] each (a longer line goes alone). */
    fun gwebBatches(lines: List<String>, max: Int = GWEB_BATCH): List<List<String>> {
        val out = ArrayList<List<String>>()
        var cur = ArrayList<String>()
        var len = 0
        for (l in lines) {
            val n = l.length + 8
            if (cur.isNotEmpty() && len + n > max) { out += cur; cur = ArrayList(); len = 0 }
            cur += l; len += n
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    private val MARK = Regex("\\s*\uE000\\s*\\d{4}\\s*[\uE000\uE001]\\s*")

    /**
     * The engine's answer (root[0][i][0] joined) split back into [count] lines on the markers (the closing one may come
     * back as U+E000 too); null when it is not an answer or the line count differs (nothing is laid on wrong lines).
     */
    fun gwebSplit(body: String, count: Int): List<String>? {
        val text = runCatching {
            val segs = org.json.JSONArray(body).getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until segs.length()) { val s = segs.optJSONArray(i) ?: continue; if (!s.isNull(0)) sb.append(s.optString(0)) }
            sb.toString()
        }.getOrNull() ?: return null
        val parts = MARK.split(text).toMutableList()
        // (every line ends with a marker: what follows the last one is empty)
        if (parts.isNotEmpty() && parts.last().isBlank()) parts.removeAt(parts.size - 1)
        if (parts.size != count) return null
        return parts.map { it.trim() }
    }

    /**
     * [src] into [target] by the keyless engine: lines already in [target] are not sent (null for them); the rest in
     * batches, [GWEB_PARALLEL] at once, all within [GWEB_LIMIT_MS]. [call]: a batch's text → the engine's answer body. A
     * batch that failed leaves only its own lines null; null when nothing came back.
     */
    fun gweb(src: List<String>, target: String, call: (String) -> String?): List<String?>? {
        val out = arrayOfNulls<String>(src.size)
        val idx = src.indices.filter { src[it].isNotBlank() && !alreadyIn(src[it], target) }
        if (idx.isEmpty()) return null
        val batches = gwebBatches(idx.map { src[it] })
        val deadline = System.currentTimeMillis() + GWEB_LIMIT_MS
        val futures = batches.map { b -> gwebPool.submit<List<String>?> { call(gwebText(b))?.let { gwebSplit(it, b.size) } } }
        var start = 0
        var any = false
        for ((k, f) in futures.withIndex()) {
            val got = try { f.get(maxOf(1L, deadline - System.currentTimeMillis()), TimeUnit.MILLISECONDS) } catch (_: Exception) { f.cancel(true); null }
            if (got != null) for (j in got.indices) { out[idx[start + j]] = got[j].ifEmpty { null }; any = true }
            start += batches[k].size
        }
        return if (any) out.toList() else null
    }

    private val gwebPool by lazy {
        java.util.concurrent.Executors.newFixedThreadPool(GWEB_PARALLEL) { r -> Thread(r, "mt-gweb").apply { isDaemon = true } }
    }

    /** One batch to the keyless engine: a form POST, no key, no cookie. */
    private fun gwebCall(q: String, target: String): String? = runCatching {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val form = "client=dict-chrome-ex&sl=auto&tl=${enc(target)}&dt=t&q=${enc(q)}"
        post(GWEB_URL, "application/x-www-form-urlencoded; charset=UTF-8", form, connectMs = 5000, readMs = GWEB_LIMIT_MS.toInt())
    }.getOrNull()

    fun deviceAvailable(c: Context): Boolean = try {
        val tm = c.getSystemService(TranslationManager::class.java)
        tm != null && tm.getOnDeviceTranslationCapabilities(TranslationSpec.DATA_FORMAT_TEXT, TranslationSpec.DATA_FORMAT_TEXT).isNotEmpty()
    } catch (_: Throwable) { false }

    fun deviceSupports(c: Context, source: String, target: String): Boolean = try {
        val tm = c.getSystemService(TranslationManager::class.java)
        tm != null && tm.getOnDeviceTranslationCapabilities(TranslationSpec.DATA_FORMAT_TEXT, TranslationSpec.DATA_FORMAT_TEXT).any { cap ->
            cap.state != TranslationCapability.STATE_NOT_AVAILABLE &&
                cap.sourceSpec.locale.language == source && cap.targetSpec.locale.language == target
        }
    } catch (_: Throwable) { false }

    private fun device(c: Context, src: List<String>, source: String, target: String): List<String>? {
        if (source == target) return null
        val tm = c.getSystemService(TranslationManager::class.java) ?: return null
        val tc = TranslationContext.Builder(TranslationSpec(ULocale(source), TranslationSpec.DATA_FORMAT_TEXT),
            TranslationSpec(ULocale(target), TranslationSpec.DATA_FORMAT_TEXT)).build()
        var tr: Translator? = null
        val made = CountDownLatch(1)
        tm.createOnDeviceTranslator(tc, Runnable::run) { t -> tr = t; made.countDown() }
        if (!made.await(8, TimeUnit.SECONDS)) return null
        val t = tr ?: return null
        try {
            val req = TranslationRequest.Builder().setTranslationRequestValues(src.map { TranslationRequestValue.forText(it) }).build()
            val out = ArrayList<String>()
            val done = CountDownLatch(1)
            t.translate(req, CancellationSignal(), Runnable::run) { resp ->
                val rv = resp.translationResponseValues
                for (i in src.indices) out += rv.get(i)?.text?.toString() ?: ""
                done.countDown()
            }
            return if (done.await(20, TimeUnit.SECONDS)) out else null
        } finally { runCatching { t.destroy() } }
    }

    private fun key(p: SharedPreferences, k: String) = SecureVault.get(p, k)?.trim().orEmpty()

    /**
     * The lines as one newline-joined text (the engine then translates each line knowing the ones around it), split back
     * into lines; null when the line count came back different (then they go in a batch).
     */
    private fun asOneText(src: List<String>, engine: (String) -> String?): List<String>? {
        if (src.size < 2) return null
        val text = src.joinToString("\n") { it.replace('\n', ' ') }
        if (text.length > 4800) return null
        val got = engine(text) ?: return null
        val lines = got.split("\n")
        return if (lines.size == src.size) lines.map { it.trim() } else null
    }

    private fun deepl(p: SharedPreferences, src: List<String>, source: String?, target: String): List<String>? {
        val k = key(p, KEY_DEEPL)
        if (k.isEmpty()) return null
        val url = if (k.endsWith(":fx")) DEEPL_FREE else DEEPL_PRO
        val from = source?.uppercase(Locale.ROOT)
        val auth = "Authorization" to "DeepL-Auth-Key $k"
        asOneText(src) { text ->
            runCatching {
                val body = JSONObject().put("text", JSONArray().put(text)).put("target_lang", target.uppercase(Locale.ROOT)).put("split_sentences", "nonewlines")
                if (from != null) body.put("source_lang", from)
                JSONObject(post(url, "application/json", body.toString(), auth)).getJSONArray("translations").getJSONObject(0).optString("text")
            }.getOrNull()
        }?.let { return it }
        val out = ArrayList<String>()
        for (part in src.chunked(50)) {
            val body = JSONObject().put("text", JSONArray(part)).put("target_lang", target.uppercase(Locale.ROOT))
            if (from != null) body.put("source_lang", from)
            val a = JSONObject(post(url, "application/json", body.toString(), auth)).getJSONArray("translations")
            for (j in 0 until a.length()) out += a.getJSONObject(j).optString("text")
        }
        return out
    }

    private fun google(p: SharedPreferences, src: List<String>, source: String?, target: String): List<String>? {
        val k = key(p, KEY_GOOGLE)
        if (k.isEmpty()) return null
        // the key goes in a header, not the URL
        val auth = "X-Goog-Api-Key" to k
        asOneText(src) { text ->
            runCatching {
                val body = JSONObject().put("q", JSONArray().put(text)).put("target", target).put("format", "text")
                if (source != null) body.put("source", source)
                JSONObject(post(GOOGLE_URL, "application/json", body.toString(), auth)).getJSONObject("data").getJSONArray("translations")
                    .getJSONObject(0).optString("translatedText")
            }.getOrNull()
        }?.let { return it }
        val out = ArrayList<String>()
        for (part in src.chunked(100)) {
            val body = JSONObject().put("q", JSONArray(part)).put("target", target).put("format", "text")
            if (source != null) body.put("source", source)
            val a = JSONObject(post(GOOGLE_URL, "application/json", body.toString(), auth)).getJSONObject("data").getJSONArray("translations")
            for (j in 0 until a.length()) out += a.getJSONObject(j).optString("translatedText")
        }
        return out
    }

    /** NAVER Cloud Papago: one text per call, so the lines go as one newline-joined text (≤ 4800 characters per call). */
    private fun papago(p: SharedPreferences, src: List<String>, target: String): List<String?>? {
        val id = key(p, KEY_PAPAGO_ID); val secret = key(p, KEY_PAPAGO_SECRET)
        if (id.isEmpty() || secret.isEmpty()) return null
        val source = guessLang(src).let { if (it == "zh") "zh-CN" else it }
        val out = ArrayList<String?>()
        var i = 0
        while (i < src.size) {
            val sb = StringBuilder()
            val start = i
            while (i < src.size && sb.length + src[i].length + 1 < 4800) { if (sb.isNotEmpty()) sb.append('\n'); sb.append(src[i]); i++ }
            if (i == start) { sb.append(src[i], 0, minOf(4800, src[i].length)); i++ }
            fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
            val form = "source=${enc(source)}&target=${enc(target)}&text=${enc(sb.toString())}"
            val text = JSONObject(post(PAPAGO_URL, "application/x-www-form-urlencoded; charset=UTF-8", form,
                "X-NCP-APIGW-API-KEY-ID" to id, "X-NCP-APIGW-API-KEY" to secret))
                .getJSONObject("message").getJSONObject("result").optString("translatedText")
            val lines = text.split("\n")
            if (lines.size != i - start) return null   // line count changed: don't misalign translations
            out += lines
        }
        return out
    }

    /** The engines' only way out: https to one of [HOSTS], no redirects. */
    fun allowed(url: String): Boolean = url.startsWith("https://") && runCatching { URL(url).host in HOSTS }.getOrDefault(false)

    private fun post(url: String, type: String, body: String, vararg headers: Pair<String, String>, connectMs: Int = 6000, readMs: Int = 15000): String {
        require(allowed(url))
        val h = URL(url).openConnection() as HttpURLConnection
        h.instanceFollowRedirects = false
        h.connectTimeout = connectMs
        h.readTimeout = readMs
        h.doOutput = true
        h.requestMethod = "POST"
        h.setRequestProperty("Content-Type", type)
        h.setRequestProperty("User-Agent", "SirenNext (Android)")
        for ((k, v) in headers) h.setRequestProperty(k, v)
        try {
            h.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = h.responseCode
            if (code != 200) throw java.io.IOException("HTTP $code")
            return h.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally { h.disconnect() }
    }
}
