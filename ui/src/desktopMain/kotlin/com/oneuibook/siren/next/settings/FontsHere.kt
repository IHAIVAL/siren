package com.oneuibook.siren.next.settings

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.GenericFontFamily
import androidx.compose.ui.text.font.createFontFamilyResolver
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontSlant
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.FontWeight
import org.jetbrains.skia.FontWidth
import org.jetbrains.skia.paragraph.TypefaceFontProvider
import java.io.File

/**
 * The PC's side of [Fonts]. Compose draws a text that names no font in a list of families, the first that has a letter draws it
 * ([Typeface.FAMILIES], put there by the PC's `Letters`): the chosen one goes before them, so what it lacks comes in the order it
 * always did. A resolver of its own comes with each choice, for one that has answered keeps to its answer: so the window changes
 * at once. ([Typeface.FAMILIES] stays as it is: the pictures to share are drawn with it.)
 */
internal object FontsHere {
    const val installed = true
    /** Any installed one can be picked here, a serif too. */
    const val serif = false

    fun names(): List<String> = FontMgr.default.let { m -> (0 until m.familiesCount).map(m::getFamilyName) }
        .filter { it.isNotBlank() && !it.startsWith(".") && !it.startsWith("@") }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)

    fun draws(f: File): Boolean {
        val face = open(f) ?: return false
        return SAMPLE.any { !it.isWhitespace() && face.getUTF32Glyph(it.code).toInt() != 0 } && Font(face, 32f).measureText(SAMPLE).let { it.width > 0f && it.height > 0f }
    }

    fun line(face: Face): Float = when (face) {
        is Face.Own -> face.says.line
        is Face.Named -> named(face.name, 400)?.let { Font(it, 100f).metrics.run { (descent - ascent + leading) / 100f } } ?: 0f
        Face.Serif -> 0f
    }

    fun none(): FontsMade? { before(null); return null }

    fun make(app: Face?, lyrics: Face?): FontsMade {
        val resolver = createFontFamilyResolver()
        // (each choice has names of its own: what an earlier one left is never found by them)
        val n = ++made
        fun first(face: Face, slot: String): String = when (face) {
            is Face.Named -> face.name
            is Face.Own -> "siren $slot $n".also { own(resolver, it, face) }
            Face.Serif -> error("no serif here")
        }
        val whole = app?.let { first(it, "app") }
        before(whole)
        val lines = lyrics?.let { family("siren lyrics $n", listOf(first(it, "lines")) + plain) }
        return object : FontsMade {
            override val lyrics = lines
            override val bold = when (app) {
                is Face.Named -> named(app.name, 700)?.let { Typeface(it, app.name, 700, !it.isBold) }
                is Face.Own -> open(app.file)?.let { t -> app.says.weights?.let { t.at(700.coerceIn(it)) } ?: t }?.let { Typeface(it, null, 700, app.says.weights == null && !it.isBold) }
                else -> null
            }?.takeIf { it.skia?.getUTF32Glyph('H'.code)?.toInt() != 0 }
            override fun resolver(real: FontFamily.Resolver) = resolver
        }
    }

    private const val SAMPLE = "가나다 Abc 123"
    private var made = 0
    private val opened = HashMap<File, org.jetbrains.skia.Typeface>()

    /** (from memory: a file that is open cannot be deleted on Windows) */
    private fun open(f: File): org.jetbrains.skia.Typeface? = opened[f] ?: FontMgr.default.makeFromData(Data.makeFromBytes(f.readBytes()), 0)?.also { opened.clear(); opened[f] = it }
    private fun named(name: String, weight: Int) = FontMgr.default.matchFamilyStyle(name, FontStyle(FontWeight(weight), FontWidth.NORMAL, FontSlant.UPRIGHT))
    private fun org.jetbrains.skia.Typeface.at(weight: Int) = makeClone(FontVariation("wght", weight.toFloat()))

    // ---- into Compose, which has no setting for any of it

    private val names = Class.forName("androidx.compose.ui.text.platform.PlatformFont_skikoKt").getDeclaredField("GenericFontFamiliesMapping\$delegate").apply { isAccessible = true }.get(null)
    private val value = Class.forName("kotlin.SynchronizedLazyImpl").getDeclaredField("_value").apply { isAccessible = true }
    private var families: Map<String, List<String>>
        @Suppress("UNCHECKED_CAST") get() = (names as Lazy<Map<String, List<String>>>).value
        set(v) = value.set(names, v)
    private var put: List<String>? = null
    /** The app's families without the chosen one. */
    private var plain: List<String> = families.getValue(FontFamily.SansSerif.name)

    private fun before(first: String?) {
        val now = families.getValue(FontFamily.SansSerif.name)
        // (put there by another since: that is what the chosen one goes before)
        if (now !== put) plain = now
        val to = if (first == null) plain else listOf(first) + plain
        put = to
        if (to !== now) families = families + (FontFamily.SansSerif.name to to)
    }

    private fun family(name: String, list: List<String>): FontFamily {
        // (an earlier one's stays: a text not yet composed anew still asks for it, and Compose throws at a name it does not know)
        families = families + (name to list)
        return GenericFontFamily::class.java.getDeclaredConstructor(String::class.java, String::class.java).apply { isAccessible = true }.newInstance(name, name)
    }

    /** The user's file under [name], for [resolver] alone; one with an axis for it in five weights. */
    private fun own(resolver: FontFamily.Resolver, name: String, face: Face.Own) {
        val font = open(face.file) ?: error("it does not open")
        fun Any.field(called: String): Any = generateSequence<Class<*>>(javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }
            .first { it.name == called }.apply { isAccessible = true }.get(this)
        val loader = resolver.field("platformFontLoader").field("backend")
        val cache = (loader.field("fontCache\$delegate") as Lazy<*>).value!!
        val fonts = cache.field("fontProvider") as TypefaceFontProvider
        val axis = face.says.weights
        if (axis == null) fonts.registerTypeface(font, name)
        else for (w in listOf(400, 500, 600, 700, 800)) fonts.registerTypeface(font.at(w.coerceIn(axis)), name)
    }
}
