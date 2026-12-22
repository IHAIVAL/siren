package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.desktop.ffi.MusicException
import com.oneuibook.siren.next.desktop.ffi.MusicFolders
import com.oneuibook.siren.next.desktop.ffi.MusicProgress
import com.oneuibook.siren.next.desktop.ffi.MusicSong
import com.oneuibook.siren.next.desktop.ffi.SpotifyLabel
import com.oneuibook.siren.next.desktop.ffi.pickFolder
import com.oneuibook.siren.next.desktop.ffi.spotifyLabel
import java.io.File
import java.text.Collator
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/** An album of the user's folders. */
class Album(val key: String, val title: String, val artist: String, val songs: List<MusicSong>)

/** Siren on the PC behind its screens: what it plays, the user's music folders, Spotify, and what it remembers. */
class PcApp(val dir: File) : AutoCloseable {
    enum class Source { FOLDERS, SPOTIFY }

    /** The user's folders as they were last read. [reading]: how many songs' tags are still to be read; null: nothing is. */
    data class Music(val folders: List<String> = emptyList(), val songs: List<MusicSong> = emptyList(), val albums: List<Album> = emptyList(), val reading: Int? = null)

    val settings = PcSettings(File(dir, "settings"))
    val out = SongOut()
    val player = PcPlayer(out)
    val spotify = SpotifyPc(PcVault(File(dir, "vault")), "Spotify 로그인")
    /** Whose song the player shows. */
    var source by mutableStateOf(settings["source"]?.let { s -> Source.entries.firstOrNull { it.name == s } } ?: Source.FOLDERS)
        private set
    var music by mutableStateOf(Music(settings.list(FOLDERS)))
        private set
    private val folders = MusicFolders(File(dir, "music/index.json").path, music.folders)
    val covers = Covers(folders::picture)
    private val scans = Executors.newSingleThreadExecutor { Thread(it, "siren-scan").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }

    init {
        player.started = { turn(Source.FOLDERS); spotify.pause() }
        spotify.started = { turn(Source.SPOTIFY); player.pause() }
    }

    fun start() {
        scan()
        thread(name = "siren-start", isDaemon = true) { spotify.start(File(dir, "web")) }
    }

    private fun turn(to: Source) { source = to; settings["source"] = to.name }

    // ---- what plays, whichever it is

    val playing: Boolean get() = if (source == Source.SPOTIFY) spotify.now?.playing == true else player.now.playing
    fun toggle() = if (source == Source.SPOTIFY) spotify.toggle() else player.toggle()
    fun next() = if (source == Source.SPOTIFY) spotify.next() else player.next()
    fun previous() = if (source == Source.SPOTIFY) spotify.previous() else player.previous()
    fun seek(ms: Long) = if (source == Source.SPOTIFY) spotify.seek(ms) else player.seek(ms)
    fun positionMs(): Long = if (source == Source.SPOTIFY) spotify.now?.positionMs(System.nanoTime()) ?: 0 else player.positionMs()
    fun durationMs(): Long = if (source == Source.SPOTIFY) spotify.now?.durationMs ?: 0 else player.durationMs()

    // ---- the folders

    /** Opens Windows' window for a folder; the one chosen is read from then on. */
    fun addFolder() = thread(name = "siren-pick", isDaemon = true) {
        val f = runCatching { pickFolder("음악이 있는 폴더") }.getOrNull() ?: return@thread
        if (f !in music.folders) useFolders(music.folders + f)
    }

    /** What the try with Spotify's own app said last ([spotifyLabel]); "": it is being asked. */
    var label by mutableStateOf<String?>(null)
        private set

    /** Can the "Lossless" label of Spotify's own app be read off the screen, as a screen reader would? */
    fun tryLabel() {
        if (label == "") return
        label = ""
        thread(name = "siren-label", isDaemon = true) {
            label = runCatching { said(spotifyLabel(8_000u)) }.getOrElse { it.message ?: "$it" }
        }
    }

    fun removeFolder(f: String) = useFolders(music.folders - f)

    fun useFolders(l: List<String>) {
        settings.setList(FOLDERS, l)
        music = music.copy(folders = l)
        scan()
    }

    /** Looks for new and changed files. */
    fun scan() {
        folders.stop()
        scans.execute {
            show(null)
            val l = music.folders
            music = music.copy(reading = if (l.isEmpty()) null else 0)
            try {
                folders.scan(l, object : MusicProgress {
                    override fun found(songs: UInt, read: UInt) = show((songs - read).toInt())
                })
            } catch (_: MusicException) { }
            show(null)
        }
    }

    private fun show(reading: Int?) {
        val songs = folders.songs(true, "알 수 없는 가수").sortedWith(byTitle)
        val albums = songs.groupBy { it.albumKey }.map { (k, l) ->
            val f = l.minBy(::order)
            val by = l.map { it.artist }.distinct()
            Album(k, f.albumGroup ?: f.album, if (by.size == 1) by[0] else "여러 가수", l.sortedBy(::order))
        }.sortedWith { a, b -> collator.compare(a.title, b.title) }
        music = music.copy(songs = songs, albums = albums, reading = reading)
    }

    private val collator = Collator.getInstance()
    private val byTitle = Comparator<MusicSong> { a, b -> collator.compare(a.title, b.title) }

    /** For the user to send when something is wrong: no song, folder, account or token. */
    fun report(): String = listOf(
        "Siren PC $VERSION", Pc.system(), "core " + try { coreVersion() } catch (e: Throwable) { "$e" },
        "sound: " + out.report(), "player: ${if (player.now.error == null) "ok" else "stopped by an error"}",
        "folders: ${music.folders.size}, songs ${music.songs.size}, unread ${music.reading ?: 0}",
        "spotify: ${spotify.step}, WebView2 ${spotify.engine}, Widevine ${spotify.widevine}",
        "label: ${label ?: "not tried"}",
        "errors: " + spotify.errors.takeLast(8).joinToString(" | ").ifEmpty { "none" },
    ).joinToString("\n")

    override fun close() {
        folders.stop()
        player.close()
        spotify.close()
    }

    companion object {
        /** Where the label's word was seen (hundredths of the window), and nothing else of what the window says. */
        internal fun said(l: SpotifyLabel): String = when {
            !l.window -> "no Spotify window"
            else -> "${l.elements} elements, ${l.waitedMs} ms" + (if (l.minimized) ", minimized" else "") + ", found ${l.found.size}" +
                l.found.take(8).joinToString("") { " [${it.word}${if (it.exact) "" else " in ${it.letters} letters"}, ${it.kind}, ${(it.across * 100).toInt()}:${(it.down * 100).toInt()}]" }
        }

        private const val FOLDERS = "music_folders"
        private fun order(s: MusicSong) = s.disc * 10_000L + if (s.track == 0) 9_999 else s.track

        val dataDir: File get() = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "Siren")
    }
}
