package com.oneuibook.siren.next.ci

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.LyricsPrefs
import java.util.Locale

/**
 * docs/STUTTER_ROUND5_PLAN.md W0-1: how things stood while a frame record was taken: the window, the looks the user has chosen,
 * which device plays, and what kind of lyrics and Canvas the song has. The same lyrics' way took 3 ms a frame in one record and
 * 16 in the next, and nothing in either said what was different.
 *
 * Kinds, sizes and numbers only: no title, no word of the lyrics, no device's or font's name.
 */
internal object Conditions {
    /** The window and whether the player stands beside the pages in it, as the shell has it (AppShell). */
    @Volatile var window: () -> String = { "window not told" }
    /** How the lyrics' ways found things, and how many of them ([noted]); the last [MOST] kinds. */
    private val seen = LinkedHashMap<String, Int>()
    private const val MOST = 6
    private var app: SirenApp? = null

    fun start(a: SirenApp?) { if (a != null) app = a }

    /** A lyrics' way has ended: how it stood then is kept. Main thread. */
    fun noted() {
        val now = now() ?: return
        synchronized(seen) {
            seen[now] = (seen.remove(now) ?: 0) + 1
            while (seen.size > MOST) seen.remove(seen.keys.first())
        }
    }

    /** "window 391 x 960 dp, …; cover full; …"; null before the app has come up. Main thread. */
    fun now(): String? = app?.let { a -> runCatching { told(a) }.getOrElse { "not told (${it.javaClass.simpleName})" } }

    private fun told(a: SirenApp): String {
        val s = a.store.value
        val t = s.track
        val size = LyricsPrefs.Size.entries.joinToString("/") { String.format(Locale.US, "%.0f", a.browse.lyrics.sp(it)) }
        return listOf(window(),
            "cover ${Looks.coverLook.key}, card ${onOff(Looks.plateauFace)}, wave ${onOff(Looks.wave)}",
            "font ${font(Fonts.app)}, lyrics' ${font(Fonts.lyrics)} ${Fonts.weight.key}, captions ${Fonts.caption.key}, letters ${Fonts.scale} %, lyrics $size sp",
            if (t == null) "no song" else "${t.id.source.name.lowercase()} ${if (s.playback.playing) "plays" else "paused"} on ${s.output.kind.name.lowercase()}",
            lyrics(t?.let { a.lyrics.lyrics.value[it.id] }) + if (s.singOn) ", sing on" else "",
            t?.let { a.canvas.ready.value[it.id] ?: a.motion.ready.value[it.id] }?.let { "clip ${it.w} x ${it.picH}${if (it.onCover) " on the cover" else ""}${if (it.stillOnly) ", still" else ""}" } ?: "no clip",
        ).joinToString("; ")
    }

    internal fun lyrics(l: LyricsFor?): String = when (l) {
        is LyricsFor.Found -> l.lyrics.let { y ->
            "lyrics ${y.lines.size} lines, " + (if (y.wordSynced) "by the word" else if (y.synced) "by the line" else "not timed") +
                ", translated ${y.lines.count { !it.trans.isNullOrBlank() }}, pronunciation ${y.lines.count { !it.pron.isNullOrBlank() || !it.pronMade.isNullOrBlank() }}"
        }
        LyricsFor.None -> "no lyrics"
        else -> "lyrics looked for"
    }

    /** A font's kind, never its name. */
    internal fun font(choice: String): String = when (choice) {
        Fonts.SYSTEM -> "system"; Fonts.SAME -> "as the app"; Fonts.SERIF -> "serif"; Fonts.FILE -> "a file"; else -> "another of the phone's"
    }

    private fun onOff(b: Boolean) = if (b) "on" else "off"

    /** The record's lines: as it stands now, and as each lyrics' way found it where that was another. */
    fun lines(): String {
        val now = now() ?: return "as it stands: not told\n"
        return synchronized(seen) { "as it stands: $now\n" + if (seen.keys.all { it == now }) "" else seen.entries.joinToString("") { "  for ${it.value} of the lyrics' ways: ${it.key}\n" } }
    }

    fun reset() = synchronized(seen) { seen.clear() }
    internal fun clearForTest() { app = null; window = { "window not told" }; reset() }
}
