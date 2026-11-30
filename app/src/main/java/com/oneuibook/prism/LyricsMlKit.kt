package com.oneuibook.prism

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/**
 * L1-E2: on-device lyrics translation with ML Kit (`com.google.mlkit:translate`, approved by the user 2026-12-01).
 * The text never leaves the phone. Language models (about 30 MB each) are downloaded only when the user asks for one,
 * by default on Wi-Fi only; a missing model means no translation, never an automatic download.
 *
 * Not in [LyricsTranslate.ENGINES] yet: the engine list entry, its name and the model screen come with the settings
 * screen in L1-I (otherwise the engine could be picked with no way to get models).
 */
object LyricsMlKit {
    const val PREF_WIFI_ONLY = "mlkit_wifi_only"
    /** The languages the settings offer models for (the app's languages and the usual lyrics languages). */
    @JvmField
    val LANGS = listOf("ja", "en", "zh", "ko")
    /** One group of lines gets this long to translate. */
    private const val GROUP_TIMEOUT_MS = 20_000L
    private const val MODELS_TIMEOUT_MS = 10_000L

    /** What ML Kit does; replaced in tests (Robolectric can't run ML Kit's native code). */
    interface Backend {
        /** Languages whose model is on the phone. Worker thread. */
        fun downloaded(): Set<String>
        /** Starts a model download; [done] gets true on success. */
        fun download(lang: String, wifiOnly: Boolean, done: Consumer<Boolean>)
        /** Deletes a model; [done] gets true on success. */
        fun delete(lang: String, done: Consumer<Boolean>)
        /** Translates with models already on the phone; null on failure. Worker thread. */
        fun translate(texts: List<String>, from: String, to: String): List<String>?
    }

    @JvmField
    var backend: Backend = RealBackend

    @JvmStatic
    fun wifiOnly(ctx: Context?): Boolean {
        val c = ctx ?: Img.appContext ?: return true
        return MainActivity.prefs(c).getBoolean(PREF_WIFI_ONLY, true)
    }

    /** Models on the phone; [cb] on the main thread. */
    @JvmStatic
    fun downloadedModels(cb: Consumer<Set<String>>) {
        Spotify.IO.execute {
            val got = try { backend.downloaded() } catch (e: Exception) { emptySet() }
            Spotify.MAIN.post { cb.accept(got) }
        }
    }

    /** User action only: downloads one language model (Wi-Fi only unless switched off). [cb] on the main thread. */
    @JvmStatic
    fun download(ctx: Context?, lang: String, cb: Consumer<Boolean>) {
        backend.download(lang, wifiOnly(ctx)) { ok -> Spotify.MAIN.post { cb.accept(ok) } }
    }

    @JvmStatic
    fun delete(lang: String, cb: Consumer<Boolean>) {
        backend.delete(lang) { ok -> Spotify.MAIN.post { cb.accept(ok) } }
    }

    /**
     * The translator for [LocalTranslate.byLine]: a group is translated only when the models of both its language and
     * the target are on the phone; otherwise it stays untranslated and nothing is downloaded.
     */
    @JvmStatic
    fun translator(): LocalTranslator {
        var have: Set<String>? = null
        return LocalTranslator { texts, from, to ->
            val models = have ?: backend.downloaded().also { have = it }
            if (from !in models || to !in models) null else backend.translate(texts, from, to)
        }
    }

    private object RealBackend : Backend {
        private fun model(lang: String): TranslateRemoteModel? =
            TranslateLanguage.fromLanguageTag(lang)?.let { TranslateRemoteModel.Builder(it).build() }

        override fun downloaded(): Set<String> {
            val models = Tasks.await(RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java),
                MODELS_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            return models.map { it.language }.toSet()
        }

        override fun download(lang: String, wifiOnly: Boolean, done: Consumer<Boolean>) {
            val m = model(lang) ?: return done.accept(false)
            val b = DownloadConditions.Builder()
            if (wifiOnly) b.requireWifi()
            RemoteModelManager.getInstance().download(m, b.build())
                .addOnSuccessListener { done.accept(true) }
                .addOnFailureListener { done.accept(false) }
        }

        override fun delete(lang: String, done: Consumer<Boolean>) {
            val m = model(lang) ?: return done.accept(false)
            RemoteModelManager.getInstance().deleteDownloadedModel(m)
                .addOnSuccessListener { done.accept(true) }
                .addOnFailureListener { done.accept(false) }
        }

        override fun translate(texts: List<String>, from: String, to: String): List<String>? {
            val src = TranslateLanguage.fromLanguageTag(from) ?: return null
            val dst = TranslateLanguage.fromLanguageTag(to) ?: return null
            val client = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build())
            try {
                val deadline = System.currentTimeMillis() + GROUP_TIMEOUT_MS
                val out = ArrayList<String>(texts.size)
                for (t in texts) {
                    val left = deadline - System.currentTimeMillis()
                    if (left <= 0) return null
                    out.add(Tasks.await(client.translate(t), left, TimeUnit.MILLISECONDS) ?: "")
                }
                return out
            } finally {
                client.close()
            }
        }
    }
}
