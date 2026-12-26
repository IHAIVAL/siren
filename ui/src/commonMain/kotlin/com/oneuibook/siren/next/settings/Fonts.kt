package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** A font that was chosen in place of the device's. */
sealed interface Face {
    data object Serif : Face
    /** One installed on the PC. */
    data class Named(val name: String) : Face
    /** The user's own file, in the app's folder. */
    class Own(val file: File, val says: FontFile) : Face
}

/** The chosen fonts made ready to draw with ([FontsHere.make]). */
internal interface FontsMade {
    /** What the lyrics are drawn in; null: as the app is. */
    val lyrics: FontFamily?
    /** What draws a bold capital of the app's font, for measuring one; null: the device's font. */
    val bold: android.graphics.Typeface?
    /** What finds the app's fonts in place of [real]: [real] itself where the app has the device's font. */
    fun resolver(real: FontFamily.Resolver): FontFamily.Resolver
}

/**
 * The letters of the whole app, decided in this one place (user 12-26 14:41 KST "폰트 커스텀 등등 소소한것도 추가"): the app's font,
 * the lyrics' own, how thick the lyrics are, how large their translation is, and how large all other letters are. What is not
 * set is as the device has it, and nothing is put in its way then.
 *
 * The user's own font file is copied into [dir] and stays there: never in a backup, in Siren 링크, in a report or a log, nor
 * its name. Reading a font is native code no try can hold: [LOADING] is written before one is read and taken away after, so
 * one that ended the app is dropped at the next start.
 */
object Fonts {
    enum class Slot(val key: String, internal val id: String, internal val first: String) {
        /** `system`, `serif`, `name:<family>` (PC), `file`. */
        APP("font_app", "app", SYSTEM),
        /** `app` (the same as the app), `serif`, `name:<family>` (PC), `file`. */
        LYRICS("font_lyrics", "lyrics", SAME);

        /** The picked file's own name, for its row in the settings only. */
        internal val named get() = key + "_name"
    }

    /** How thick the lyrics' lines are; their pronunciation is a step thinner. */
    enum class Weight(val key: String, val line: FontWeight, val under: FontWeight) {
        REGULAR("regular", FontWeight.Medium, FontWeight.Normal),
        BOLD("bold", FontWeight.Bold, FontWeight.SemiBold),
        HEAVY("heavy", FontWeight.ExtraBold, FontWeight.Bold);

        companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: BOLD }
    }

    /** How large the translation and the pronunciation are, to what they are at first. */
    enum class Caption(val key: String, val k: Float) {
        SMALL("small", 0.85f), NORMAL("normal", 1f), LARGE("large", 1.25f);

        companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: NORMAL }
    }

    const val SYSTEM = "system"
    const val SAME = "app"
    const val SERIF = "serif"
    const val FILE = "file"
    private const val NAME = "name:"
    fun named(family: String) = NAME + family

    const val WEIGHT = "lyrics_weight"
    const val CAPTION = "lyrics_caption"
    const val LOADING = "font_loading"
    /** What is this device's own and no backup's. */
    internal val OWN = Slot.entries.map { it.named } + LOADING

    /** The letters' size, % of the device's, in steps of 5; the lyrics have sizes of their own. */
    const val SCALE = "text_scale"
    const val SCALE_MIN = 90
    const val SCALE_MAX = 115
    const val SCALE_STEP = 5
    /** The device's own size times ours goes no further. */
    private const val SCALE_MOST = 2f

    var app by mutableStateOf(SYSTEM)
        private set
    var lyrics by mutableStateOf(SAME)
        private set
    var weight by mutableStateOf(Weight.BOLD)
        private set
    var caption by mutableStateOf(Caption.NORMAL)
        private set
    var scale by mutableIntStateOf(100)
        private set
    internal var made by mutableStateOf<FontsMade?>(null)
        private set
    /** The names of the picked files, for their rows. */
    private var fileNames by mutableStateOf(emptyMap<Slot, String>())
    /** Those whose file is not there or does not open: they are drawn as if nothing had been chosen. */
    private var goneOnes by mutableStateOf(emptySet<Slot>())
    /** A font was dropped at this start, for the app ended while it was read; said once ([toldDropped]). */
    var dropped by mutableStateOf(false)
        private set
    /** Why the device's font is there in place of the chosen one, for the self check: no name in it. */
    @Volatile var trouble: String? = null
        private set
    private var dir: File? = null
    private var faces: List<Face?> = listOf(null, null)

    /** The installed font [choice] names; null: it names none. */
    fun family(choice: String): String? = if (choice.startsWith(NAME)) choice.removePrefix(NAME) else null
    /** What the lyrics are drawn in; null: as the app is. */
    val lyricsFont: FontFamily? get() = made?.lyrics
    fun choice(slot: Slot) = if (slot == Slot.APP) app else lyrics
    fun fileName(slot: Slot): String? = fileNames[slot]
    fun gone(slot: Slot) = slot in goneOnes
    /** Whether [slot]'s font has lines so high that letters may be cut off. */
    fun tall(slot: Slot): Boolean = faces[slot.ordinal]?.let { runCatching { FontsHere.line(it) > FontFile.TALL }.getOrDefault(false) } == true
    /** For a report: whether a file of the user's is in use, and nothing more of it. */
    val ownFile: Boolean get() = Slot.entries.any { choice(it) == FILE && !gone(it) }
    /** The chosen font could not be put in place of the device's. */
    internal fun failed(e: Throwable) { trouble = "the device's font, for the chosen one could not be put in: ${e.javaClass.simpleName}" }
    fun toldDropped() { dropped = false }

    /** As the app starts, before anything is drawn, and when settings came from outside; [folder] is where the files are. */
    fun load(p: SharedPreferences, folder: File) {
        dir = folder
        p.getString(LOADING, null)?.let { id ->
            // (the app ended while it read this one)
            val e = p.edit().remove(LOADING)
            Slot.entries.filter { it.id == id }.forEach { drop(it); e.putString(it.key, it.first).remove(it.named); dropped = true }
            e.commit()
        }
        sweep(p)
        looks(p)
        scale = step(p.getInt(SCALE, 100))
        read(p)
    }

    /** What another of the user's devices may have changed ([LookKeys]). */
    internal fun looks(p: SharedPreferences) {
        weight = Weight.of(p.getString(WEIGHT, null))
        caption = Caption.of(p.getString(CAPTION, null))
        LyricsPrefs.redraw()
    }

    fun setApp(p: SharedPreferences, v: String) = set(p, Slot.APP, v)
    fun setLyrics(p: SharedPreferences, v: String) = set(p, Slot.LYRICS, v)

    /** One of the words of [Slot]. One other than a file lets the file go ([sweep]). */
    fun set(p: SharedPreferences, slot: Slot, v: String) {
        p.edit().putString(slot.key, v).apply { if (v != FILE) remove(slot.named) }.apply()
        read(p)
    }

    fun setWeight(p: SharedPreferences, v: Weight) { p.edit().putString(WEIGHT, v.key).apply(); weight = v; LyricsPrefs.redraw() }
    fun setCaption(p: SharedPreferences, v: Caption) { p.edit().putString(CAPTION, v.key).apply(); caption = v; LyricsPrefs.redraw() }
    fun setScale(p: SharedPreferences, percent: Int) { scale = step(percent); p.edit().putInt(SCALE, scale).apply() }

    /** All of the page "글자" as at first; the lyrics' sizes are not of it. */
    fun reset(p: SharedPreferences) {
        p.edit().apply { for (s in Slot.entries) { remove(s.key); remove(s.named) }; remove(WEIGHT); remove(CAPTION); remove(SCALE) }.apply()
        looks(p)
        scale = 100
        read(p)
    }
    val asAtFirst: Boolean get() = app == SYSTEM && lyrics == SAME && weight == Weight.BOLD && caption == Caption.NORMAL && scale == 100

    /**
     * The file [open] gives, called [name], as [slot]'s font: copied, looked at and drawn with off the main thread. False: it is
     * none that can be used; all stays as it was. Call on the main thread.
     */
    suspend fun take(p: SharedPreferences, slot: Slot, name: String, open: () -> InputStream?): Boolean {
        val folder = dir ?: return false
        withContext(Dispatchers.IO) { runCatching { sweep(p); copied(folder, slot, name, open) }.getOrNull() } ?: return false
        p.edit().putString(slot.key, FILE).putString(slot.named, name).apply()
        read(p)
        return true
    }

    private fun copied(folder: File, slot: Slot, name: String, open: () -> InputStream?): File? {
        val kind = name.substringAfterLast('.').lowercase().takeIf { it in FontFile.KINDS } ?: "ttf"
        folder.mkdirs()
        // (its own name until it has been drawn with: one that ends the app here is not there at the next start)
        val new = File(folder, "new.$kind")
        try {
            var size = 0L
            (open() ?: return null).use { from ->
                new.outputStream().use { to ->
                    val b = ByteArray(64 * 1024)
                    while (true) {
                        val n = from.read(b)
                        if (n < 0) break
                        size += n
                        if (size > FontFile.MAX_BYTES) return null
                        to.write(b, 0, n)
                    }
                }
            }
            if (FontFile.read(new) == null || !FontsHere.draws(new)) return null
            // (a new path each time: Compose and the system keep a font by its path)
            val kept = File(folder, "${slot.id}.${System.currentTimeMillis()}.$kind")
            return kept.takeIf { new.renameTo(it) }
        } finally {
            new.delete()
        }
    }

    private fun files(slot: Slot): List<File> = dir?.listFiles()?.filter { it.name.startsWith(slot.id + ".") }?.sortedBy { it.name }.orEmpty()
    private fun drop(slot: Slot) = files(slot).forEach { it.delete() }

    /**
     * The files no longer in use go: at a start and before the next one is taken, not as another font is picked. A text not yet
     * composed anew then still asks for the old one, and Compose throws where its file is gone.
     */
    private fun sweep(p: SharedPreferences) = Slot.entries.forEach { s ->
        val chosen = if (p.getString(s.key, null) == FILE) files(s).lastOrNull() else null
        files(s).forEach { if (it != chosen) it.delete() }
    }

    private fun read(p: SharedPreferences) {
        app = p.getString(Slot.APP.key, null)?.takeIf { it == FILE || known(it) } ?: SYSTEM
        lyrics = p.getString(Slot.LYRICS.key, null)?.takeIf { it == FILE || known(it) } ?: SAME
        fileNames = Slot.entries.mapNotNull { s -> p.getString(s.named, null)?.let { s to it } }.toMap()
        trouble = null
        val gone = HashSet<Slot>()
        val now = Slot.entries.map { s ->
            val v = choice(s)
            when {
                v == SERIF -> Face.Serif
                v.startsWith(NAME) -> Face.Named(v.removePrefix(NAME))
                v == FILE -> own(p, s).also { if (it == null) gone += s }
                else -> null
            }
        }
        goneOnes = gone
        faces = now
        made = if (now.all { it == null } && made == null) null else runCatching { if (now.all { it == null }) FontsHere.none() else FontsHere.make(now[0], now[1]) }.onFailure(::failed).getOrNull()
        LyricsPrefs.redraw()
    }

    private fun known(v: String) = v == SERIF && FontsHere.serif || v.startsWith(NAME) && FontsHere.installed && v.length > NAME.length

    /** [slot]'s file, opened and drawn with once under the mark; null: there is none that opens. */
    private fun own(p: SharedPreferences, slot: Slot): Face? {
        val f = files(slot).lastOrNull() ?: return null
        (faces[slot.ordinal] as? Face.Own)?.let { if (it.file == f) return it }
        val says = FontFile.read(f) ?: return null
        p.edit().putString(LOADING, slot.id).commit()
        val draws = runCatching { FontsHere.draws(f) }.getOrDefault(false)
        p.edit().remove(LOADING).commit()
        return if (draws) Face.Own(f, says) else null
    }

    private fun step(percent: Int) = (Math.round(percent / SCALE_STEP.toFloat()) * SCALE_STEP).coerceIn(SCALE_MIN, SCALE_MAX)
    /** What the letters are drawn larger by where the device's own size is [device]. */
    internal fun factor(device: Float, percent: Int = scale): Float =
        (percent / 100f).let { k -> if (k <= 1f) k else minOf(k, (SCALE_MOST / device).coerceAtLeast(1f)) }
}

/** What all letters under here are larger by than the device has them ([Fonts.scale]). */
private val LocalLettersK = staticCompositionLocalOf { 1f }

/**
 * [content] with the letters the user chose: round everything the app draws, once. The some three hundred texts name no font, so
 * what looks fonts up is what answers with the chosen one.
 */
@Composable
fun Lettered(content: @Composable () -> Unit) {
    val real = LocalFontFamilyResolver.current
    val made = Fonts.made
    val resolver = remember(real, made) { made?.resolver(real) ?: real }
    val d = LocalDensity.current
    val k = Fonts.factor(d.fontScale)
    val density = remember(d, k) { if (k == 1f) d else Density(d.density, d.fontScale * k) }
    CompositionLocalProvider(LocalFontFamilyResolver provides resolver, LocalDensity provides density, LocalLettersK provides k, content = content)
}

/** [content] with letters as large as the device has them: the lyrics, whose sizes are set by themselves. */
@Composable
internal fun OwnSizes(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val k = LocalLettersK.current
    CompositionLocalProvider(LocalDensity provides (if (k == 1f) d else Density(d.density, d.fontScale / k)), LocalLettersK provides 1f, content = content)
}
