package com.oneuibook.siren.next.state

/**
 * The player's whole state (docs/APP_REWRITE.md §2): one immutable value, source-independent. The UI draws from it and
 * changes it only through new values; animations change [Progress] only.
 */

/** Where a track comes from: the prefix of its [TrackId] (§2.5). Adding a source never touches the player. */
enum class Source(val prefix: String) {
    SPOTIFY("spotify"), APPLE("apple"), YTM("ytm"), LOCAL("local");

    companion object {
        fun ofPrefix(p: String): Source? = entries.firstOrNull { it.prefix == p }
    }
}

/** "spotify:4uLU6hMCjMI75M1A2tKUQC", "local:content://…": source prefix, a colon, the source's own id. */
@JvmInline
value class TrackId(val value: String) {
    init {
        require(Source.ofPrefix(value.substringBefore(':', "")) != null && value.substringAfter(':', "").isNotEmpty()) {
            "track id needs a known source prefix: $value"
        }
    }

    val source: Source get() = Source.ofPrefix(value.substringBefore(':'))!!
    val local: String get() = value.substringAfter(':')

    companion object {
        fun of(source: Source, id: String) = TrackId(source.prefix + ":" + id)
    }
}

/** How the player is playing from: album as-is, playlist (cover, or an icon if it has none), or autoplay (§3.4). */
enum class ContextKind { ALBUM, PLAYLIST, ARTIST, AUTOPLAY, QUEUE, NONE }

data class PlayContext(val kind: ContextKind, val name: String = "", val artUrl: String? = null)

data class Track(
    val id: TrackId,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0,
    val artUrl: String? = null,
    val liked: Boolean = false,
)

/**
 * Colours taken from the current cover (§3.1 plateau glow, backgrounds). ARGB ints. [glow] are the plateau's glow
 * colours, brightest first; [base] the darkest wash under everything.
 */
data class Palette(val base: Int, val glow: List<Int>, val onSurface: Int = 0xFFFFFFFF.toInt()) {
    companion object {
        val DEFAULT = Palette(base = 0xFF101010.toInt(), glow = listOf(0xFF3A3A3A.toInt(), 0xFF262626.toInt()))
    }
}

/**
 * Where playback is. The position is fed every frame (§3.3) by extrapolating from the last report instead of waiting
 * for the next one: [positionAt] with the frame's clock.
 */
data class Playback(
    val playing: Boolean = false,
    val positionMs: Long = 0,
    /** Clock (ms, monotonic) when [positionMs] was reported. */
    val reportedAtMs: Long = 0,
    val speed: Float = 1f,
    val durationMs: Long = 0,
) {
    fun positionAt(nowMs: Long): Long {
        val p = if (playing) positionMs + ((nowMs - reportedAtMs).coerceAtLeast(0) * speed).toLong() else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }
}

enum class RepeatMode { OFF, ALL, ONE }

/** The current output (§4): this phone, a local route (Bluetooth, wired, USB) or a Spotify Connect device. */
data class OutputDevice(val id: String, val name: String, val kind: Kind) {
    enum class Kind { THIS_PHONE, BLUETOOTH, WIRED, USB, CONNECT }

    /** A remote Connect device plays: no media session of our own (volume keys go to the phone's own volume). */
    val remote: Boolean get() = kind == Kind.CONNECT

    companion object {
        val THIS_PHONE = OutputDevice("local", "", Kind.THIS_PHONE)
    }
}

/** What a side panel / sheet holds. */
enum class Panel { LYRICS, QUEUE, INFO }

/**
 * The progress values (§2.2): every movement is one of these going between 0 and 1, and the layout is a function of them.
 *  - [open]: the player closed (bottom bar / no pane beside the pages) → open.
 *  - [expand]: beside the pages (split) → the whole window. Only windows with a split use it.
 *  - [lyrics]: cover page → lyrics page.
 *  - [sheet]: the queue / song info sheet down → up (one-column players).
 */
data class Progress(val open: Float = 0f, val expand: Float = 0f, val lyrics: Float = 0f, val sheet: Float = 0f) {
    init {
        for (v in floatArrayOf(open, expand, lyrics, sheet)) require(v in 0f..1f) { "progress values are 0..1: $this" }
    }
}

data class PlayerState(
    val track: Track? = null,
    /** The tracks after [track], first two used to build their mirrors ahead (§3.2). */
    val upNext: List<Track> = emptyList(),
    val context: PlayContext = PlayContext(ContextKind.NONE),
    val palette: Palette = Palette.DEFAULT,
    val playback: Playback = Playback(),
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val output: OutputDevice = OutputDevice.THIS_PHONE,
    val progress: Progress = Progress(),
    /** Sing is on for this track only (§3.3): a new track turns it off by itself. */
    val singFor: TrackId? = null,
    /** Side panels open on a full-width tablet player, left to right (§3.5; at most two). */
    val panels: List<Panel> = emptyList(),
) {
    val singOn: Boolean get() = track != null && singFor == track.id

    /** Tracks whose mirrors are built ahead: the current one and the next two. */
    val prebuild: List<Track> get() = listOfNotNull(track) + upNext.take(2)

    /** Moves to [next]: palette, cover, mirror and title change together (one value), Sing switches off. */
    fun withTrack(next: Track, palette: Palette, upNext: List<Track> = this.upNext): PlayerState =
        copy(track = next, palette = palette, upNext = upNext, singFor = if (singFor == next.id) singFor else null,
            playback = playback.copy(positionMs = 0, durationMs = next.durationMs))

    fun withSing(on: Boolean, hasPronunciation: Boolean): PlayerState =
        copy(singFor = if (on && hasPronunciation && track != null) track.id else null)

    /** Opens [panel] beside the others (at most two: a third kind replaces the second); the same one again closes it. */
    fun togglePanel(panel: Panel): PlayerState = copy(
        panels = when {
            panel in panels -> panels - panel
            panels.size < 2 -> panels + panel
            else -> listOf(panels[0], panel)
        }
    )
}
