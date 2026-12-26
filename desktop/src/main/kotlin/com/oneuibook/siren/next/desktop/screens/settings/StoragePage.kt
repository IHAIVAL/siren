package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.MyCoverGate
import com.oneuibook.siren.next.art.MyMotionGate
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.lyrics.LyricsTitle
import com.oneuibook.siren.next.lyrics.TransMemory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something kept to be there faster the next time, that comes again by itself. [bytes] and [clear] read and delete files. */
internal class PcCache(val name: Int, val note: Int, val bytes: () -> Long, val clear: () -> Unit)

internal fun caches(app: PcApp): List<PcCache> {
    val pictures = listOf(File(app.cacheDir, "browse_img"), File(app.cacheDir, "covers"))
    val lyrics = File(app.cacheDir, "lyrics")
    return listOf(
        PcCache(R.string.image_cache, R.string.pc_storage_pictures_note, { pictures.sumOf(::sizeOf) }) { pictures.forEach(::empty); Images.clearMemory() },
        PcCache(R.string.set_lyrics, R.string.pc_storage_lyrics_note, { sizeOf(lyrics) }) { empty(lyrics); LyricsTitle.clear(); TransMemory.clear() },
        PcCache(R.string.artist_keep_group, R.string.pc_storage_artists_note, { ArtistKeep.of(app).run { bytes() + seenBytes() } }) { ArtistKeep.of(app).clear() },
        *aheadCaches(app).toTypedArray(),
        PcCache(R.string.pc_canvas, R.string.pc_storage_canvas_note, app.canvas::bytes, app.canvas::clear),
        PcCache(R.string.pc_covers_move, R.string.pc_storage_covers_note, app.motion::bytes, app.motion::clear))
}

/** What Siren keeps on this PC, how much of it, and its clearing (the phone's Storage). */
internal fun storageRows(app: PcApp): List<Settings> = listOf(
    Settings(R.string.pc_storage_again, *caches(app).map { c -> Setting.Own(c.name, c.note, R.string.clear_cache, R.string.cache_size) { CacheRow(app, c) } }.toTypedArray()),
    Settings(R.string.my_motion_settings, Setting.Own(R.string.my_motion_settings, R.string.my_motion_settings_total) { MyCovers(app) }))

@Composable
private fun CacheRow(app: PcApp, c: PcCache) {
    var size by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun look() { size = withContext(Dispatchers.IO) { c.bytes() } }
    LaunchedEffect(Unit) { look() }
    SettingRow(stringResource(c.name), listOfNotNull(size?.let(::sizeText) ?: "…", stringResource(c.note)).joinToString("\n")) {
        WordButton(stringResource(R.string.pc_storage_clear), enabled = (size ?: 0L) > 0L) {
            scope.launch {
                withContext(Dispatchers.IO) { c.clear() }
                look()
                app.say(app.getString(R.string.cleared))
            }
        }
    }
}

/** The user's own covers, each with its ✕: these do not come again by themselves. */
@Composable
private fun MyCovers(app: PcApp) {
    val store = app.myMotion
    val changes by store.changes.collectAsState()
    val list = remember(changes) { store.list() }
    if (list.isEmpty()) { Note(stringResource(R.string.my_motion_settings_empty)); return }
    for (e in list) {
        val shape = stringResource(when (e.photo) {
            MyCoverGate.Shape.SQUARE -> R.string.my_cover_shape_photo_square
            MyCoverGate.Shape.TALL -> R.string.my_cover_shape_photo_tall
            MyCoverGate.Shape.WIDE -> R.string.my_cover_shape_photo_wide
            null -> if (e.shape == MyMotionGate.Shape.SQUARE) R.string.my_cover_shape_video_square else R.string.my_cover_shape_video_tall
        })
        val kind = stringResource(if (e.album) R.string.my_motion_kind_album else R.string.my_motion_kind_song, shape, sizeText(e.bytes))
        val name = e.label.ifEmpty { kind }
        SettingRow(name, kind.takeIf { e.label.isNotEmpty() }, icon = if (e.album) BIcon.ALBUM else BIcon.NOTE) {
            IconButton(BIcon.CLOSE, stringResource(R.string.pc_cover_out, name), ink = LocalLook.current.text2, size = 11) { store.remove(e.key) }
        }
    }
    SettingRow(stringResource(R.string.my_motion_settings_total), remember(changes) { sizeText(store.bytes() + store.photoBytes()) }, line = false)
}

private fun sizeOf(d: File): Long = d.walk().filter { it.isFile }.sumOf { it.length() }
/** (the folder stays: who writes into it may be about to) */
private fun empty(d: File) { d.walkBottomUp().forEach { if (it != d) it.delete() } }
internal fun sizeText(b: Long) = if (b < 1024 * 1024) "%d KB".format((b + 1023) / 1024) else "%.1f MB".format(b / (1024.0 * 1024.0))
