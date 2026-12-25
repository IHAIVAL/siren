package com.oneuibook.siren.next.lyrics

import android.content.Context
import android.content.SharedPreferences
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.DeviceTranslator
import com.oneuibook.siren.next.core.ffi.LinesAsk
import com.oneuibook.siren.next.core.ffi.TranslateKeys
import com.oneuibook.siren.next.core.ffi.translateAllDone
import com.oneuibook.siren.next.core.ffi.translateByLine
import com.oneuibook.siren.next.core.ffi.translateFill
import com.oneuibook.siren.next.core.ffi.translateGuessLang
import com.oneuibook.siren.next.core.wire
import java.util.Locale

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
 * Which lines are asked for, and the engines' requests, are the core's (core/siren-lyrics, translate).
 */
object MachineTranslate {
    const val PREF_ENGINE = "lyr_mt_engine"
    const val OFF = "off"; const val DEVICE = "device"; const val DEEPL = "deepl"; const val GOOGLE = "google"; const val PAPAGO = "papago"
    const val GWEB = "gweb"
    val ENGINES = listOf(OFF, GWEB, DEVICE, DEEPL, GOOGLE, PAPAGO)
    const val KEY_DEEPL = "mt_deepl_key"; const val KEY_GOOGLE = "mt_google_key"
    const val KEY_PAPAGO_ID = "mt_papago_id"; const val KEY_PAPAGO_SECRET = "mt_papago_secret"
    val KEYS = listOf(KEY_DEEPL, KEY_GOOGLE, KEY_PAPAGO_ID, KEY_PAPAGO_SECRET)

    /** gweb: the time the whole answer may take. */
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

    /** Every line that could be translated has a translation (old allTranslated). */
    fun allTranslated(r: Lyrics, target: String) = translateAllDone(r.wire(), target.wire())

    /** Script of the source text, for the engines that need a source language (old guessLang). */
    fun guessLang(lines: List<String>): String = translateGuessLang(lines.map { it.wire() })

    /**
     * [texts] into [target] group by group, each group in its own language (a Japanese song's English lines go as
     * English); lines already in [target] are skipped; a failed group leaves only its own lines untranslated. One entry per
     * text, in order: the translation or null (old LocalTranslate.byLine).
     */
    fun byLine(texts: List<String>, songLang: String, target: String, tr: LineTranslator): List<String?> =
        translateByLine(texts.map { it.wire() }, songLang.wire(), target.wire(), object : DeviceTranslator {
            override fun translate(texts: List<String>, from: String): List<String>? =
                runCatching { tr.translate(texts, from, target) }.getOrNull()?.map { it.wire() }
        })

    /**
     * [r]'s lines without a translation translated by [engine] into [target] (kept ones from [TransMemory] first, the rest
     * from [ask], one entry per text or null); null when nothing changed. The site's own translations stay (user
     * 2026-12-01: original > the site's translation > pronunciation > the engine for the rest).
     */
    fun fill(r: Lyrics, engine: String, target: String, name: String, ask: (List<String>, List<String>) -> List<String?>?): Lyrics? {
        if (engine == OFF || r.lines.isEmpty()) return null
        return translateFill(r.wire(), engine.wire(), target.wire(), name.wire(), TransMemory.open(), object : LinesAsk {
            override fun ask(texts: List<String>, all: List<String>): List<String?>? = runCatching { ask(texts, all) }.getOrNull()?.map { it?.wire() }
        })?.app()
    }

    // ---- the engines -------------------------------------------------------------------------------------------

    /** The engine [e]'s answer for [src] ([all]: every line of the song, for its language), one entry per text. Worker thread. */
    fun ask(c: Context, p: SharedPreferences, e: String, src: List<String>, all: List<String>, target: String): List<String?>? = when (e) {
        DEVICE -> byLine(src, guessLang(all), target) { t, f, to -> OnDevice.translate(c, t, f, to) }
        else -> CoreNet.sources.translate(e.wire(), TranslateKeys(key(p, KEY_DEEPL), key(p, KEY_GOOGLE), key(p, KEY_PAPAGO_ID), key(p, KEY_PAPAGO_SECRET)),
            src.map { it.wire() }, all.map { it.wire() }, target.wire())
    }

    private fun key(p: SharedPreferences, k: String): String? = SecureVault.get(p, k)?.wire()

    fun deviceAvailable(c: Context): Boolean = OnDevice.available(c)

    // ---- laid on a song's lyrics --------------------------------------------------------------------------------

    /** [r] is to be translated into the app's language: an engine is chosen, and there are lines nobody translated. */
    private fun wanted(p: SharedPreferences, r: Lyrics): Boolean =
        engine(p) != OFF && r.transBy == null && !allTranslated(r, targetLang(Locale.getDefault().language))

    /** [r] with the lines its sources left without a translation from the chosen engine, or null when there is nothing to do. Worker thread. */
    fun lay(c: Context, p: SharedPreferences, r: Lyrics): Lyrics? {
        if (!wanted(p, r)) return null
        val e = engine(p)
        val target = targetLang(Locale.getDefault().language)
        val name = engineName(e, c.getString(R.string.mt_engine_device), gwebName = c.getString(R.string.mt_by_gweb))
        return fill(r, e, target, name) { src, all -> ask(c, p, e, src, all, target) }
    }

    /** [lay] is worth doing on the synced lyrics [s] at once, before the web is asked ([quickFirst]). */
    fun quickWanted(p: SharedPreferences, s: Lyrics): Boolean = quickFirst(engine(p)) && wanted(p, s)
}
