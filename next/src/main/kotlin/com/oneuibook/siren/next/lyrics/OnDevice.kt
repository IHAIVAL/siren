package com.oneuibook.siren.next.lyrics

import android.content.Context
import android.icu.util.ULocale
import android.os.CancellationSignal
import android.view.translation.TranslationCapability
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationSpec
import android.view.translation.Translator
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Android's on-device translation (android.view.translation, Android 12+), one of [MachineTranslate]'s engines. */
object OnDevice {
    fun available(c: Context): Boolean = try {
        val tm = c.getSystemService(TranslationManager::class.java)
        tm != null && tm.getOnDeviceTranslationCapabilities(TranslationSpec.DATA_FORMAT_TEXT, TranslationSpec.DATA_FORMAT_TEXT).isNotEmpty()
    } catch (_: Throwable) { false }

    fun supports(c: Context, source: String, target: String): Boolean = try {
        val tm = c.getSystemService(TranslationManager::class.java)
        tm != null && tm.getOnDeviceTranslationCapabilities(TranslationSpec.DATA_FORMAT_TEXT, TranslationSpec.DATA_FORMAT_TEXT).any { cap ->
            cap.state != TranslationCapability.STATE_NOT_AVAILABLE &&
                cap.sourceSpec.locale.language == source && cap.targetSpec.locale.language == target
        }
    } catch (_: Throwable) { false }

    fun translate(c: Context, src: List<String>, source: String, target: String): List<String>? {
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
}
