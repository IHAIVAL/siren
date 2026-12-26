package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.keep.readWhole
import com.oneuibook.siren.next.keep.swapIn
import com.oneuibook.siren.next.local.LocalSong
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executor

/**
 * The songs of the user's other devices that were handed over here and play from the files there (docs/SIREN_LINK_PLAN.md
 * L4), by their ids: the queue after a restart, the song info and a like find them by these. They are in none of this
 * device's lists. The last [MOST] of them, in [file].
 */
class LentSongs(private val file: File, private val io: Executor) {
    private class Kept(val songs: LinkedHashMap<String, LocalSong>, val names: HashMap<String, String>)

    private val lock = Any()
    private val kept by lazy { file.readWhole(::read) ?: Kept(LinkedHashMap(), HashMap()) }
    /** It is to be written: once for a whole queue that comes. */
    private var writing = false

    init { io.execute { synchronized(lock) { kept } } }

    fun song(id: String): LocalSong? = if (LocalSong.lender(id) == null) null else synchronized(lock) { kept.songs[id] }

    /** What the device [id] was called when it last lent a song; null: it did not. */
    fun nameOf(id: String): String? = synchronized(lock) { kept.names[id] }

    /** [s], of the device called [name]. */
    fun add(s: LocalSong, name: String?) {
        val write = synchronized(lock) {
            val id = s.trackId.value
            // (the newest last)
            kept.songs.remove(id)
            kept.songs[id] = s
            while (kept.songs.size > MOST) kept.songs.remove(kept.songs.keys.first())
            if (name != null) s.lender?.let { kept.names[it] = name }
            !writing.also { writing = true }
        }
        if (write) io.execute(::write)
    }

    private fun write() {
        Thread.sleep(300)
        val text = synchronized(lock) { writing = false; written() }
        runCatching {
            val new = File(file.path + ".new")
            new.writeText(text)
            new.swapIn(file)
        }
    }

    private fun written() = JSONObject()
        .put("names", JSONObject(kept.names.filterKeys { id -> kept.songs.values.any { it.lender == id } }))
        .put("songs", JSONArray(kept.songs.values.map { s ->
            JSONObject().put("net", s.net).put("title", s.title).put("artist", s.artist).put("album", s.album).put("ms", s.durationMs).put("art", s.art)
        })).toString()

    private fun read(text: String): Kept {
        val o = JSONObject(text)
        val l = o.getJSONArray("songs")
        val songs = (0 until l.length()).mapNotNull { i ->
            l.getJSONObject(i).run { LocalSong.lent("net." + getString("net"), getString("title"), getString("artist"), getString("album"), getLong("ms"), getString("art")) }
        }
        val names = o.getJSONObject("names").run { keys().asSequence().associateWith(::getString) }
        return Kept(songs.associateByTo(LinkedHashMap()) { it.trackId.value }, HashMap(names))
    }

    companion object {
        const val FILE = "link_songs.json"
        const val MOST = 500
    }
}
