package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.Clip
import com.oneuibook.siren.next.desktop.ffi.SongBytes
import com.oneuibook.siren.next.desktop.ffi.clipBare
import com.oneuibook.siren.next.desktop.ffi.clipFacts
import com.oneuibook.siren.next.playback.ClipEngine
import com.oneuibook.siren.next.playback.ClipFacts
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.MediaClips
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Windows' own video decoder (desktop/native/src/clip.rs) as the clips' players ask for it. */
object WindowsClips : ClipEngine {
    override fun open(file: File): ClipPictures = Reading(Clip.open(file.path))
    /** A video that is no file: read from [bytes], in memory only. */
    fun open(bytes: SongBytes): ClipPictures = Reading(Clip.openBytes(bytes))
    override fun facts(file: File): ClipFacts = clipFacts(file.path).ours()
    override fun bare(from: File, to: File): ClipFacts = clipBare(from.path, to.path).ours()

    private fun com.oneuibook.siren.next.desktop.ffi.ClipFacts.ours() = ClipFacts(kind, width.toInt(), height.toInt(), lengthMs.toLong(), pictures.toInt(), hdr)

    private class Reading(private val clip: Clip) : ClipPictures {
        override val w: Int
        override val h: Int
        init { val s = clip.size(); w = s.width.toInt(); h = s.height.toInt() }
        override fun next(): Long = clip.next()?.toLong() ?: -1
        override fun seek(ms: Long) = clip.seek(ms.toULong())
        override fun draw(at: Long, pitch: Int, w: Int, h: Int) = clip.draw(at, pitch.toUInt(), w.toUInt(), h.toUInt())
        override fun close() = clip.close()
    }
}

/**
 * Lets the clips stand still while nobody can see them: the window in the tray or minimized ([visible]), wholly under another one,
 * the screen off or locked, and while Windows saves the battery, as on the phone ([unseen]). But for the first Windows does not say
 * when that changes: it is asked now and then, and only while a clip would move. On the window's thread. While a song's own video is
 * watched the screen is kept on ([awake]), as on the phone.
 */
internal class ClipRest(private val scope: CoroutineScope, private val everyMs: Long = EVERY_MS) : AutoCloseable {
    /** Why nobody can see them, for the report; null: somebody may. Any thread. */
    @Volatile var unseen: () -> String? = { null }
    /** What spoke against it when it was last asked, and did not count: for the report. */
    @Volatile var though: String? = null
    /** Any thread. */
    @Volatile var awake: () -> Unit = {}
    var visible = true
        set(v) { field = v; MediaClips.unseen = if (v) null else "minimized or in the tray"; look() }
    private var looking: Job? = null
    private val asked = ::look

    init { MediaClips.asked = asked }

    private fun look() {
        if (!visible || !MediaClips.wanted) { looking?.cancel(); looking = null; return }
        if (looking?.isActive == true) return
        looking = scope.launch {
            while (true) {
                val why = withContext(Dispatchers.IO) { runCatching(unseen).getOrNull() }
                val there = why == null
                MediaClips.unseen = why
                if (there && MediaClips.film) awake()
                // (back in sight it moves again sooner than it stops)
                delay(if (there) everyMs else everyMs / 2)
            }
        }
    }

    override fun close() { looking?.cancel(); if (MediaClips.asked === asked) MediaClips.asked = {}; MediaClips.rest = false }

    companion object { const val EVERY_MS = 1_000L }
}
