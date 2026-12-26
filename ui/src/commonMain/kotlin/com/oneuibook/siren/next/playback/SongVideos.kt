package com.oneuibook.siren.next.playback

import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.io.File

/** Where a song is heard, [ms] into it, and whether it sounds now; [mark] changes with every jump in it. */
class Heard(val ms: Long, val playing: Boolean, val mark: Int = 0)

/**
 * A song's own video, shown whole in the cover's place ([com.oneuibook.siren.next.layout.VideoPlace]) by what shows every
 * moving picture ([com.oneuibook.siren.next.ui.ClipShow]). Nothing of it is a file: [file] only names it. [w] × [h] is no
 * more than a size to read it at; its shape is [shape].
 */
class VideoClip(
    val id: TrackId, shape: Float,
    private val make: (VideoClip) -> ClipPlayer,
    private val first: () -> Bitmap?,
    /** Its first picture is on the screen. */
    val there: () -> Unit = {},
    /** Where the song is heard when that is beside the player ([SongVideos.beside]); null: it is the player's song. */
    val heard: (() -> Heard?)? = null,
    /** The picture did not come, or stopped for good, of a song heard beside the player. Main thread. */
    val gone: () -> Unit = {},
) : Clip(File("video", id.value.replace(':', '_')), 1280, 720, onCover = true) {
    /** Its width over its height; the picture itself says, once it has come. */
    var shape by mutableFloatStateOf(shape)

    /** How large it stands once it is whole, px: what is fetched is no finer than that. */
    @Volatile var boxW = 1280
    @Volatile var boxH = 720

    override val still: File? get() = null
    override fun picture(): Bitmap? = first()
    override val players: ClipPlayers = object : ClipPlayers {
        override val needsSurface = true
        override fun make(): ClipPlayer = make(this@VideoClip)
        override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = null
    }
}

/**
 * The songs that are videos themselves, and whether the player shows their pictures (docs/VIDEO_PLAN.md, user card 12-23
 * 17:29 KST "영상인 곡부터"): the 영상 button's state, off at first and kept, the setting (off / Wi-Fi only / always) and
 * the songs whose picture did not come. Main thread; read while composing.
 */
class SongVideos(
    private val prefs: SharedPreferences?,
    /** The song is a video, by what is known of it now. */
    private val isVideo: (Track) -> Boolean,
    private val make: (VideoClip) -> ClipPlayer,
    /** The video's own still picture, whole. A worker thread. */
    private val still: (Track) -> Bitmap?,
    /** Says a line (a string's id) to the user. */
    private val say: (Int) -> Unit = {},
) {
    enum class Mode(val key: String) {
        OFF("off"), WIFI("wifi"), ALWAYS("always");
        companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: WIFI }
    }

    var mode by mutableStateOf(Mode.of(prefs?.getString(PREF_MODE, null)))
        private set
    /** The network the phone is on asks for money (or there is none). */
    var metered by mutableStateOf(true)
    /** The 영상 button. */
    var on by mutableStateOf(prefs?.getBoolean(PREF_ON, false) ?: false)
        private set
    /** The 크게 button: the picture over the whole window where the player has two columns. */
    var big by mutableStateOf(prefs?.getBoolean(PREF_BIG, false) ?: false)
        private set

    /** The settings were put in from outside (a backup): read again. */
    fun again() {
        mode = Mode.of(prefs?.getString(PREF_MODE, null))
        on = prefs?.getBoolean(PREF_ON, false) ?: false
        big = prefs?.getBoolean(PREF_BIG, false) ?: false
        gone.clear()
    }

    fun choose(m: Mode) { mode = m; gone.clear(); prefs?.edit()?.putString(PREF_MODE, m.key)?.apply() }
    fun show(v: Boolean) { on = v; gone.clear(); prefs?.edit()?.putBoolean(PREF_ON, v)?.apply() }
    fun enlarge(v: Boolean) { big = v; prefs?.edit()?.putBoolean(PREF_BIG, v)?.apply() }

    /** Songs whose picture did not come, until the button is pressed again. */
    private val gone = mutableStateMapOf<TrackId, Boolean>()
    fun lost(id: TrackId) {
        gone[id] = true
        if (asked == id) { asked = null; say(R.string.video_failed) }
    }
    /** [id]'s picture is there. */
    fun came(id: TrackId) { if (asked == id) asked = null }

    /** The song the button was pressed on for, until its picture is there: a picture that does not come is said for that one alone. */
    private var asked: TrackId? = null

    /** The 영상 button on [t], its picture [shown] now; [awake]: the phone is not saving power. What keeps the picture away is said. */
    fun press(t: Track, shown: Boolean, awake: Boolean) {
        show(!shown)
        asked = null
        when {
            shown -> {}
            !allowed -> say(R.string.video_metered)
            !awake -> say(R.string.video_saving)
            else -> asked = t.id
        }
    }

    /** The song has a video to offer (the 영상 button is there). */
    fun has(t: Track?): Boolean = t != null && mode != Mode.OFF && isVideo(t)

    /** The setting lets a picture be fetched on the network the phone is on. */
    val allowed: Boolean get() = mode == Mode.ALWAYS || (mode == Mode.WIFI && !metered)

    /** [t]'s picture is to show. */
    fun wanted(t: Track?): Boolean = on && allowed && has(t) && gone[t!!.id] != true

    /** The clips made, the last few: a song keeps its own, with the shape its picture turned out to have. */
    private val made = object : LinkedHashMap<TrackId, VideoClip>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TrackId, VideoClip>) = size > KEEP
    }

    fun clip(t: Track): VideoClip = made.getOrPut(t.id) { VideoClip(t.id, VideoPlace.WIDE, make, { still(t) }, { came(t.id) }) }

    /** The picture of [t] heard beside the player, where [heard] says (the preview feed): it has nothing to do with the player's 영상 button. */
    fun beside(t: Track, heard: () -> Heard?, gone: () -> Unit): VideoClip = VideoClip(t.id, VideoPlace.WIDE, make, { still(t) }, heard = heard, gone = gone)

    /** The shape of [t]'s picture, as far as it is known. */
    fun shape(t: Track?): Float = if (has(t)) clip(t!!).shape else VideoPlace.WIDE

    companion object {
        const val PREF_MODE = "song_video"
        const val PREF_ON = "song_video_on"
        const val PREF_BIG = "song_video_big"
        private const val KEEP = 8

        /** None (the PC, the tests that are about something else). */
        fun none() = SongVideos(null, { false }, { error("no videos here") }, { null })
    }
}
