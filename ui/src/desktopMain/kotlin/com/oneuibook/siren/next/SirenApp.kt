package com.oneuibook.siren.next

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.state.Track
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The app as the shared screens see it, on the PC: the same names as the phone's SirenApp, [home] the folder it keeps its
 * data in. The PC app (desktop/) makes one, fills in the parts below and gives it to the window as LocalContext.
 */
abstract class SirenApp(home: File) : android.content.Context(home) {
    lateinit var store: com.oneuibook.siren.next.state.PlayerStore
    lateinit var art: com.oneuibook.siren.next.art.TrackArtStore
    lateinit var motionArt: com.oneuibook.siren.next.art.TrackArtStore
    lateinit var canvas: com.oneuibook.siren.next.art.CanvasStore
    lateinit var motion: com.oneuibook.siren.next.art.MotionStore
    lateinit var myMotion: com.oneuibook.siren.next.art.MyMotionStore
    lateinit var notes: com.oneuibook.siren.next.art.AlbumNotes
    lateinit var lyricOffsets: com.oneuibook.siren.next.lyrics.LyricOffsets
    lateinit var lyrics: com.oneuibook.siren.next.lyrics.LyricsStore
    lateinit var lyricsLink: com.oneuibook.siren.next.lyrics.LyricsLink
    lateinit var browse: com.oneuibook.siren.next.browse.BrowseModel
    lateinit var upNext: com.oneuibook.siren.next.spotify.UpNext
    lateinit var library: com.oneuibook.siren.next.local.LocalLibrary
    lateinit var play: com.oneuibook.siren.next.playback.PlayRouter
    lateinit var net: com.oneuibook.siren.next.net.NetMusic
    lateinit var local: com.oneuibook.siren.next.local.LocalPlayback
    lateinit var auth: com.oneuibook.siren.next.spotify.SpotifyAuth
    lateinit var playlists: com.oneuibook.siren.next.playlist.UnifiedPlaylists
    lateinit var sync: com.oneuibook.siren.next.spotify.SpotifySync
    lateinit var ytmLikes: com.oneuibook.siren.next.ytm.YtmLikes

    /** "다른 기기로 보내기"; null: there is none (a test's app). */
    open val giving: com.oneuibook.siren.next.link.Giving? = null

    /** An album page's moving cover and words are asked for (its uri, artist, name; whether the cover may move). */
    var followAlbumPage: (uri: String, artist: String, name: String, cover: Boolean) -> Unit = { _, _, _, _ -> }
    var clips: com.oneuibook.siren.next.playback.ClipPlayers = com.oneuibook.siren.next.playback.MediaClips
    /** The songs' own videos: none before the app says what decodes them. */
    var videos: com.oneuibook.siren.next.playback.SongVideos by androidx.compose.runtime.mutableStateOf(com.oneuibook.siren.next.playback.SongVideos.none())
    val lyricClock = com.oneuibook.siren.next.state.LyricClock()

    // (the sheets that stand open, as on the phone)
    var linking by mutableStateOf<Track?>(null)
    var editing by mutableStateOf<Track?>(null)
    var sharing by mutableStateOf<com.oneuibook.siren.next.browse.ShareJob?>(null)
    var myMotionAsk by mutableStateOf<com.oneuibook.siren.next.browse.MyMotionAsk?>(null)
    var coverEdit by mutableStateOf<com.oneuibook.siren.next.browse.CoverEditJob?>(null)
    var lyricsInfo by mutableStateOf<Track?>(null)

    val main = android.os.Handler(android.os.Looper.getMainLooper())
    val io: ExecutorService = Executors.newFixedThreadPool(4) { r -> Thread(r, "siren-io").apply { isDaemon = true } }

    /** Where the sound is, for the plateau's label. */
    @androidx.compose.runtime.Composable
    abstract fun output(): com.oneuibook.siren.next.ui.OutputLabel

    /** A row of 이어서 재생 was tapped: it plays, with the list after it. */
    abstract fun playFromQueue(i: Int)

    /** The rows of 이어서 재생 that are the app's own queue's (0: another player's list), and what the user does to them. */
    open fun queueLeft(): Int = 0
    open fun queueRemove(i: Int, t: Track) {}
    open fun queueMove(i: Int, t: Track, to: Int) {}

    /** Another of the user's devices changed how this one looks (Siren 링크): it shows at once. */
    open fun looksCame(keys: Set<String>) {
        browse.looksCame(keys)
        if (com.oneuibook.siren.next.playback.SongVideos.PREF_ON in keys) videos.again()
    }

    /** Sing: on for this song only, and only when its lyrics have a pronunciation line. */
    abstract fun toggleSing()
}

/** The plateau's output label. */
@androidx.compose.runtime.Composable
fun outputLabel(app: SirenApp): com.oneuibook.siren.next.ui.OutputLabel = app.output()
