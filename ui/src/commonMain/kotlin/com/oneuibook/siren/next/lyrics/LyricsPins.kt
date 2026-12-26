package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.Pick
import com.oneuibook.siren.next.core.ffi.Pin
import com.oneuibook.siren.next.core.ffi.lyricsPin
import com.oneuibook.siren.next.core.ffi.lyricsPinPut
import com.oneuibook.siren.next.core.wire
import java.io.File
import java.security.MessageDigest
import com.oneuibook.siren.next.core.ffi.Fill as CoreFill

/**
 * Lyrics the user picked for a song, and "no lyrics for this song" (old LyricsPin). Kept in the app's own files folder,
 * not in the cache, so clearing the lyrics cache keeps them.
 *
 * (user 12-02, "가사 직접 선택할때 … 둘 다 설정 가능하게") the synced lyrics and the lines filled in on them (translation,
 * pronunciation) are picked apart: [Entry.sync] is the provider candidate picked for the timing and [Entry.syncLyrics]
 * its lyrics as loaded; [Entry.fill] is the page or pasted text whose lines were put on them. [Entry.lyrics] are the two
 * together. Either may be missing (picked automatically).
 */
class LyricsPins(val dir: File, private val now: () -> Long = System::currentTimeMillis) {
    /** A song's link was made or taken back HERE (its key): the Drive sync sends it (Siren 링크 L3b). */
    @Volatile var changed: ((String) -> Unit)? = null

    /** A page ([provider] namu / genius / web, [id] its name or address) or pasted [text]. */
    data class Fill(val provider: String, val id: String, val label: String, val text: String? = null)

    class Entry(
        val provider: String, val id: String, val title: String, val artist: String, val durationMs: Long,
        /** Null for "no lyrics". */
        val lyrics: Lyrics?,
        val sync: LyricsCand? = null, val syncLyrics: Lyrics? = null, val fill: Fill? = null,
        /** Read from a link whose lines were put on the synced lyrics under an older rule (core/siren-lyrics, kept.rs). */
        val laidBefore: Boolean = false,
    ) {
        val none: Boolean get() = provider == NONE || lyrics == null
    }

    private fun file(key: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$h.json")
    }
    private fun path(key: String) = file(key).path.wire()

    fun has(key: String): Boolean = file(key).isFile

    /** What the song shows when it is linked by hand: its lyrics, or none; null when nothing is linked. */
    fun shown(key: String): LyricsFor? = read(key)?.let { e -> e.lyrics?.takeIf { !e.none }?.let { LyricsFor.Found(it) } ?: LyricsFor.None }

    /** (the file: core/siren-lyrics, kept.rs) */
    fun read(key: String): Entry? = lyricsPin(path(key), key.wire())?.let { p ->
        Entry(p.picked.provider, p.picked.id, p.picked.title, p.picked.artist, p.picked.durationMs, p.lyrics?.app(),
            p.sync?.let { LyricsCand(it.provider, it.id, it.title, it.artist, it.durationMs, true) }, p.syncLyrics?.app(),
            p.fill?.let { Fill(it.provider, it.id, it.label, it.text) }, p.laidBefore)
    }

    fun write(key: String, e: Entry): Boolean = lyricsPinPut(path(key), key.wire(), Pin(
        Pick(e.provider.wire(), e.id.wire(), e.title.wire(), e.artist.wire(), e.durationMs), e.lyrics?.wire(),
        e.sync?.let { Pick(it.provider.wire(), it.id.wire(), it.title.wire(), it.artist.wire(), it.durationMs) }, e.syncLyrics?.wire(),
        e.fill?.let { CoreFill(it.provider.wire(), it.id.wire(), it.label.wire(), it.text?.wire()) }, laidBefore = false), now()).also { if (it) changed?.invoke(key) }

    fun writeNone(key: String): Boolean = write(key, Entry(NONE, "", "", "", 0, null))

    fun remove(key: String): Boolean = file(key).delete().also { if (it) changed?.invoke(key) }

    companion object {
        const val NONE = "none"
    }
}
