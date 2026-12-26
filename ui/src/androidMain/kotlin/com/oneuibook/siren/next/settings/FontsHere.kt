package com.oneuibook.siren.next.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/** The phone's side of [Fonts]. */
internal object FontsHere {
    /** The names of installed fonts are not to be had on Android. */
    const val installed = false
    fun names(): List<String> = emptyList()

    /** Whether the device has a serif with Korean and Japanese in it: it draws them otherwise than its usual font. */
    val serif: Boolean by lazy { runCatching { !drawn("가あ", Typeface.SERIF).sameAs(drawn("가あ", Typeface.DEFAULT)) }.getOrDefault(false) }

    /** Whether [f] opens as a font and leaves something on a picture. */
    fun draws(f: File): Boolean {
        val face = open(f) ?: return false
        val b = drawn(SAMPLE, face)
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return px.any { it ushr 24 != 0 }
    }

    /** How high a line of [face] is, in letter sizes. */
    fun line(face: Face): Float = (face as? Face.Own)?.says?.line ?: 0f

    fun none(): FontsMade? = null

    fun make(app: Face?, lyrics: Face?): FontsMade {
        val whole = app?.let(::family)
        val own = lyrics?.let(::family)
        return object : FontsMade {
            override val lyrics = own
            override val bold = when (app) {
                is Face.Own -> open(app.file, app.says.weights?.let { 700.coerceIn(it) })?.let { if (app.says.weights != null) it else Typeface.create(it, 700, false) }
                Face.Serif -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                else -> null
            }
            override fun resolver(real: FontFamily.Resolver) = whole?.let { standIn(real, it) } ?: real
        }
    }

    private const val SAMPLE = "가나다 Abc 123"

    private fun open(f: File, weight: Int? = null): Typeface? =
        Typeface.Builder(f).apply { if (weight != null) setFontVariationSettings("'wght' $weight") }.build()

    private fun drawn(text: String, face: Typeface): Bitmap {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 32f }
        return Bitmap.createBitmap(320, 64, Bitmap.Config.ARGB_8888).also { Canvas(it).drawText(text, 4f, 44f, p) }
    }

    private fun family(face: Face): FontFamily = when (face) {
        is Face.Own -> face.says.weights.let { axis ->
            if (axis == null) FontFamily(Font(face.file, FontWeight(face.says.weight)))
            else FontFamily(listOf(400, 500, 600, 700, 800).map { w ->
                Font(face.file, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w.coerceIn(axis))))
            })
        }
        else -> FontFamily.Serif
    }

    /**
     * What looks fonts up, answering with [family] where a text names none. (The type is sealed, so no class of ours can be one:
     * a stand-in made as the app runs hands every call on to [real]. Where that is not to be had, the device's font stays.)
     */
    private fun standIn(real: FontFamily.Resolver, family: FontFamily): FontFamily.Resolver? = runCatching {
        val type = FontFamily.Resolver::class.java
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { me, method, given ->
            val args = given ?: emptyArray()
            when {
                method.name == "equals" && args.size == 1 -> args[0] === me
                method.name == "hashCode" && args.isEmpty() -> System.identityHashCode(me)
                else -> {
                    // (resolve(family, weight, style, synthesis); its name carries a hash of its types)
                    if (method.name.startsWith("resolve") && (args[0] == null || args[0] === FontFamily.Default)) args[0] = family
                    try { method.invoke(real, *args) } catch (e: InvocationTargetException) { throw e.targetException }
                }
            }
        } as FontFamily.Resolver
    }.onFailure { Fonts.failed(it) }.getOrNull()
}
