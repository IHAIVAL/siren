package com.oneuibook.siren.next.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.core.ffi.SoundFileException
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.SongInfoLoad
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** What a film sounds with: [at] of the song, 16 bits a sample, left and right in turn, [rate] of each a second. */
internal class FilmSound(val at: Stretch, val rate: Int, val pcm: ByteArray) {
    val ms: Long get() = pcm.size / 4 * 1000L / rate
}

/** The user's own song file beside the pictures (docs/SHARE_SOUND_PLAN.md 3): what is known of it, and whether it goes along. */
@Stable
internal class ShareOwn(val song: LocalSong, private val atMs: Long) {
    /** The file: what kind it is, what it is called where it goes, how large it is. */
    class Note(val kind: SongKind, val name: String, val size: Long)

    /** Null: not known yet, or it can't be read ([noFile]), or it is of no kind there is a name for ([odd]). */
    var note by mutableStateOf<Note?>(null)
        private set
    var odd by mutableStateOf(false)
        private set
    /** "음원 파일도 보내기". Off each time: a whole file goes out only when it was asked for by hand. */
    var sent by mutableStateOf(false)
    /** Why the file can't go, and why its sound can't (texts). */
    var noFile by mutableStateOf<Int?>(null)
        private set
    var noSound by mutableStateOf<Int?>(null)
    /** Read, for the part it is [FilmSound.at]. */
    private var sound by mutableStateOf<FilmSound?>(null)
    /** Where a song alone is heard, once it is known. */
    private var best by mutableStateOf<Stretch?>(null)

    /** The part of the song that sounds in the film chosen; null: none does, or it is not known yet. */
    fun part(c: ShareChoice): Stretch? = if (!c.sound) null else if (c.job.lines.isEmpty()) best else c.sungIn

    /** Its sound; null: not read yet. */
    fun sound(c: ShareChoice): FilmSound? = part(c)?.let { p -> sound?.takeIf { it.at == p } }

    /** What kind of file it is, and how large. */
    suspend fun look(files: ShareFiles) {
        if (note != null || odd) return
        // (asked for again; once it is known why not, the box goes off and that stays said)
        if (sent) noFile = null
        files.barred(song)?.let { why -> if (sent) { noFile = if (why == ShareFiles.Barred.WIFI) R.string.share_file_wifi else R.string.net_away; sent = false }; return }
        val n = withContext(Dispatchers.IO) {
            runCatching { files.bytes(song).use { b -> SongKind.of(b::read) to b.size } }.getOrNull()
        }
        if (n == null) { if (sent) { noFile = if (song.server != null) R.string.net_away else R.string.share_file_none; sent = false }; return }
        noFile = null
        val kind = n.first
        if (kind == null) { odd = true; sent = false } else note = Note(kind, SongKind.name(song.title, song.artist) + "." + kind.ext, n.second)
    }

    /** The song is read for the film: [part] of it, or where it is best heard. */
    suspend fun read(app: SirenApp, files: ShareFiles, part: Stretch?): Boolean {
        if (sound != null && sound?.at == (part ?: best)) return true
        noSound = files.barred(song)?.let { if (it == ShareFiles.Barred.WIFI) R.string.share_sound_wifi else R.string.net_away }
        if (noSound != null) return false
        try {
            sound = coroutineScope {
                val f = withContext(Dispatchers.IO) { files.sound(song) }
                // (whatever ends this, what waits for bytes gets none any more)
                val shut = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { f.shut() } }
                try {
                    withContext(Dispatchers.IO) {
                        f.file.use { file ->
                            val at = part ?: best ?: alone(app, file)
                            val p = file.part(at.fromMs.toULong(), at.lenMs.toULong(), SharePart.FADE_IN_MS.toUInt(), SharePart.FADE_OUT_MS.toUInt())
                            val s = FilmSound(at, p.rate.toInt(), p.pcm)
                            // (a song alone lasts as long as there is sound of it; lyrics as long as they are laid out for)
                            if (part != null) s else FilmSound(Stretch(at.fromMs, s.ms), s.rate, s.pcm)
                        }
                    }
                } finally { shut.cancel() }
            }
            if (part == null) best = sound?.at
            return true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            noSound = if (song.server != null && e !is SoundFileException.Unsupported) R.string.net_away else R.string.share_sound_none
            return false
        }
    }

    /** The part of a song without its lyrics: where it plays, else its loudest. */
    private fun alone(app: SirenApp, file: SoundFile): Stretch {
        val starts = runCatching { starts(app, song.track()) }.getOrDefault(emptyList())
        return SharePart.heard(atMs, song.durationMs, starts)
            ?: SharePart.loudest(runCatching { file.loudest(SharePart.SONG_MS.toULong()).toLong() }.getOrNull(), song.durationMs, starts)
    }

    /** Where in the song its lines are sung, from the lyrics kept for it; nobody is asked for any. */
    private fun starts(app: SirenApp, t: Track): List<Long> {
        val (shift, start) = app.lyricOffsets.kept(t.id)
        val l = LyricsBorrow.forTrack(app.lyrics.kept(t.id), t.title, t.durationMs, start, null)?.takeIf { it.synced } ?: return emptyList()
        return ShareJob.rows(l).filter { it.startMs >= 0 }.map { it.startMs + shift }
    }

    /** What stands under the boxes: what goes, or why it can't. */
    @Composable
    fun says(c: ShareChoice): List<String> {
        val part = part(c)
        val lines = c.job.lines.isNotEmpty()
        val heard = when {
            c.sound && noSound == null -> if (part == null) str(R.string.share_sound_wait)
                else str(if (lines) R.string.share_sound_lines else R.string.share_sound_song, clock(part.fromMs), (part.lenMs + 500) / 1000)
            c.why != null -> str(c.why!!)
            else -> noSound?.let { str(it) }
        }
        val file = if (lines) null else noFile?.let { str(it) } ?: note?.takeIf { sent }?.let { it.name + " · " + SongInfoLoad.size(it.size) }
        return listOfNotNull(heard, file)
    }

    @Composable private fun str(id: Int, vararg a: Any) = androidx.compose.ui.res.stringResource(id, *a)
    private fun clock(ms: Long) = (ms / 1000).let { String.format(Locale.ROOT, "%d:%02d", it / 60, it % 60) }
}

/** The song file [c] is of, read as its boxes ask for it; null: it is no file of the user's own. [atMs]: where it plays now, -1: it does not. */
@Composable
internal fun own(app: SirenApp, c: ShareChoice, files: ShareFiles, atMs: () -> Long): ShareOwn? {
    val job = c.job
    val o = remember(job) { job.file?.let { ShareOwn(it, atMs()) } } ?: return null
    val sung = c.sungIn
    if (job.lines.isEmpty()) LaunchedEffect(o, o.sent) { o.look(files) }
    LaunchedEffect(o, c.sound, sung) {
        if (!c.sound) return@LaunchedEffect
        if (job.lines.isNotEmpty() && sung == null) return@LaunchedEffect
        if (!o.read(app, files, sung)) c.soundless()
    }
    return o
}
