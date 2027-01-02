package com.oneuibook.siren.next.state

import com.oneuibook.siren.next.spotify.DeviceNames

/**
 * The player's whole state (docs/APP_REWRITE.md §2): one immutable value, source-independent. The UI draws from it and
 * changes it only through new values; animations change [Progress] only.
 */

/**
 * Where a track comes from: the prefix of its [TrackId] (§2.5). Adding a source never touches the player. Apple Music
 * ("apple") is gone with its playback (user 12-12): an "apple:" id kept from before is not a [TrackId] any more, and
 * what reads one kept from before ([ofPrefix] null) leaves it out.
 */
enum class Source(val prefix: String) {
    SPOTIFY("spotify"), YTM("ytm"), LOCAL("local");

    /** Played by this phone's own player (a song file; a YouTube Music song from its stream, user 12-12). */
    val phonePlayer: Boolean get() = this == LOCAL || this == YTM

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

/** Where the song plays from: its kind, name, picture and Spotify uri (the queue's fallback reads the playlist / album). */
data class PlayContext(val kind: ContextKind, val name: String = "", val artUrl: String? = null, val uri: String? = null,
                       /** How many songs it has, when known (old Player.contextCount), else 0. */
                       val count: Int = 0)

data class Track(
    val id: TrackId,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0,
    val artUrl: String? = null,
    val liked: Boolean = false,
    /** (API diet A8) Spotify ids of the album and the first artist, when the player or the list gave them ("" unknown). */
    val albumId: String = "",
    val artistId: String = "",
    /** Liked in the app (＋, PORT_PLAN 3.1; any source): ＋ shows the accent ✓. [liked] is Spotify's own ♡. */
    val appLiked: Boolean = false,
)

/**
 * Colours taken from the current cover (§3.1 plateau glow, backgrounds). ARGB ints. [glow] are the accent colours,
 * brightest first; [base] the darkest wash under everything; [corners] the cover's four corner colours (top-left,
 * top-right, bottom-left, bottom-right), the plateau's four lights (old plateau glow).
 */
data class Palette(
    val base: Int,
    val glow: List<Int>,
    val onSurface: Int = 0xFFFFFFFF.toInt(),
    val corners: List<Int> = List(4) { glow[it % glow.size] },
) {
    companion object {
        val DEFAULT = Palette(base = 0xFF101010.toInt(), glow = listOf(0xFF3A3A3A.toInt(), 0xFF262626.toInt()))
    }
}

/**
 * What is played, as far as it can be known (old SourceQuality, user 12-02 "파일 음질 보여줘. 코덱이랑"): a file's own
 * codec and figures; the in-app web players what their services document (Spotify's web player AAC 256 kbps, 44.1 kHz:
 * the Web Playback SDK needs Premium). A song on another Connect device: unknown (that device's own setting); on another
 * Siren this one is the remote of: what that one says (Siren 링크, user 12-23 "사이렌 커넥트 네트워크로 보내주면 되잖아").
 */
data class Quality(val codec: String, val kbps: Int = 0, val bits: Int = 0, val khz: Float = 0f,
                   /** What is said after the figures of the way this device sends it out ([wayOf]); empty: nothing. */
                   val way: String = "") {
    val lossless: Boolean get() = codec in setOf("FLAC", "ALAC", "PCM", "APE")

    /** The line's texts, longest first: codec and both figures, codec and one, codec alone. The [way] comes after the first's figures and in place of the second's; one with a figure of its own takes the codec's place too, for there is no room for more. */
    fun steps(): List<String> {
        val rate = when {
            bits > 0 && khz > 0f -> "${bits}bit/${khzText(khz)}"
            khz > 0f -> khzText(khz)
            else -> ""
        }
        val kb = if (kbps > 0) "${kbps}kbps" else ""
        val first = if (lossless) rate.ifEmpty { kb } else kb.ifEmpty { rate }
        val second = if (lossless) kb else rate
        val lines = listOf(listOf(codec, first, second), listOf(codec, first), listOf(codec))
            .map { l -> l.filter { it.isNotEmpty() }.distinct().joinToString(" ") }.distinct()
        return if (way.isEmpty()) lines else listOf("${lines[0]} · $way", if (way.any(Char::isDigit)) way else "$codec · $way", codec).distinct()
    }

    /** The one of [steps] for a narrow place: the codec and one figure, also where one is all that is known (Spotify's lossless). */
    fun short(): String = steps().let { if (it.size > 2) it[1] else it.first() }

    companion object {
        val SPOTIFY_WEB = Quality("AAC", 256, 0, 44.1f)

        /** What a Spotify song played by this very device comes in: the web player's, unless another player of Siren's plays it (Siren PC's Soloist says what it gets; null: not yet). */
        var ofSpotify: () -> Quality? = { SPOTIFY_WEB }

        /** What this device says of the way a song of the user's own or of YouTube Music's goes out here (Siren PC's 독점 출력); null: nothing. */
        var wayOf: (Quality) -> String? = { null }

        fun khzText(khz: Float): String = if (khz == kotlin.math.floor(khz)) "${khz.toInt()}kHz" else "${khz}kHz"

        /** The quality of what [s] plays, or null when it cannot be known. */
        fun of(s: PlayerState): Quality? {
            val t = s.track ?: return null
            if (s.output.kind == OutputDevice.Kind.SIREN) return s.fileQuality
            // (Spotify tells no other device's, b83 item 10. A Siren there tells it itself; one that did not plays through the same web player, all but
            // the PC's Soloist, which is a "Speaker")
            if (s.output.remote) return if (t.id.source != Source.SPOTIFY) null
                else s.fileQuality ?: SPOTIFY_WEB.takeIf { DeviceNames.isSirenName(s.output.name) && !s.output.type.equals("Speaker", true) }
            return when (t.id.source) {
                Source.SPOTIFY -> ofSpotify()
                Source.LOCAL, Source.YTM -> s.fileQuality?.let { q -> wayOf(q)?.let { q.copy(way = it) } ?: q }
                else -> null   // (Apple Music comes with its source, N11)
            }
        }

        /**
         * The quality line (§3.1: codec + BPM), each step with the tempo after it when known. With [where] (the song's
         * playback source, user 12-12 "현재 재생중인 곡 재생소스 확인법 필요함") every step starts with it, the tempo goes
         * first when room runs out, and the shortest step is the source with the codec: the source always shows.
         */
        fun line(s: PlayerState, where: String? = null): List<String> {
            val q = of(s)?.steps() ?: emptyList()
            val bpm = s.bpm?.let { "${kotlin.math.round(it).toInt()} BPM" }
            val plain = when {
                bpm == null -> q
                q.isEmpty() -> listOf(bpm)
                else -> q.map { "$it · $bpm" } + q.last()
            }
            if (where.isNullOrEmpty()) return plain
            if (q.isEmpty()) return listOfNotNull(bpm?.let { "$where · $it" }, where)
            return (listOfNotNull(bpm?.let { "${q.first()} · $it" }) + q).map { "$where · $it" }
        }

        /** [line] where only one line is seen (the play bar, user 12-28 "flac 옆에 24bit 44.1이런거까지 나오게 하라니까"): the tempo goes before any of the figures does. */
        fun figures(s: PlayerState): List<String> = line(s).let { l -> of(s)?.steps()?.firstOrNull()?.let { (listOf(l.first(), it) + l).distinct() } ?: l }

        /**
         * The quality line of a remote (user 12-23 "리모컨인건 구분 가능해야해"): the playing device's name with every
         * step, so the figures never read as this phone's own. The tempo goes first, then the end of a long name, then a
         * figure; the codec alone is last (the line's remote mark stays whatever fits). [byApp]: said instead of the
         * figures when the Spotify app plays, whose quality nobody tells. An app on this very machine needs no name. Not
         * [named]: the device's name is read elsewhere on the player (user 12-25 "음질줄에 왜 또나오는거더라"), the figures
         * alone here, or nothing. [device]: the name it goes by on the rest of the player (one of the user's Sirens by its own
         * name, not by its player's on Spotify Connect).
         */
        fun remoteLine(s: PlayerState, byApp: String, named: Boolean = true, device: String = s.output.name): List<String> {
            val name = if (named && s.output.elsewhere) device.trim() else ""
            val names = listOf(name, shortName(name)).filter { it.isNotEmpty() }.distinct()
            val bpm = s.bpm?.let { "${kotlin.math.round(it).toInt()} BPM" }
            val q = of(s)?.steps() ?: if (spotifyApp(s)) listOf(byApp) else emptyList()
            if (q.isEmpty() && names.isEmpty()) return listOfNotNull(bpm)
            if (q.isEmpty()) return names.flatMap { n -> listOfNotNull(bpm?.let { "$n · $it" }) } + names
            val full = names.firstOrNull()?.let { "$it · " }.orEmpty() + q.first()
            val said = q.flatMap { x -> if (names.isEmpty()) listOf(x) else names.map { "$it · $x" } }
            return (listOfNotNull(bpm?.let { "$full · $it" }) + said + (if (of(s) != null) listOf(q.last()) else names)).distinct()
        }

        /** A device's name cut for a narrow line. */
        private fun shortName(n: String): String = if (n.length <= NAME_MAX + 1) n else n.take(NAME_MAX).trimEnd().let { if (it.last().isHighSurrogate()) it.dropLast(1) else it } + "…"
        private const val NAME_MAX = 10

        /** An official Spotify app (a phone, a tablet, a computer) plays [s], not a speaker nor another Siren. */
        fun spotifyApp(s: PlayerState): Boolean = s.output.kind == OutputDevice.Kind.CONNECT && s.track?.id?.source == Source.SPOTIFY &&
            s.output.type.lowercase(java.util.Locale.ROOT) in setOf("smartphone", "tablet", "computer") &&
            !com.oneuibook.siren.next.spotify.DeviceNames.isSirenName(s.output.name)

        /** Where the song in [s] plays from, for [line]: null when nothing plays or a remote device plays it. */
        fun source(s: PlayerState): Source? = s.track?.id?.source?.takeIf { !s.output.remote || it == Source.SPOTIFY }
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
    /**
     * b67 C3: one more for every seek the user asked for (the bar, a lyric line, "가사 여기서 시작", ⏮ to the start): the
     * lyrics' clock ([LyricClock]) takes the new place at once instead of easing to it.
     */
    val seekMark: Int = 0,
    /**
     * b67 C4: what the player really reported at [reportedAtMs] where [positionMs] kept the bar's own clock (Spotify's
     * check within 1.2 s, C7); -1: [positionMs] is the report. Only for the report it came with: any later change
     * moves [reportedAtMs] and leaves it behind.
     */
    val heardMs: Long = -1,
    val heardAtMs: Long = 0,
) {
    fun positionAt(nowMs: Long): Long {
        val p = if (playing) positionMs + ((nowMs - reportedAtMs).coerceAtLeast(0) * speed).toLong() else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }

    /** Where the player itself last said it was, run on to [nowMs] (the bar may keep its own clock; the lyrics follow this). */
    fun heardAt(nowMs: Long): Long {
        if (heardMs < 0 || heardAtMs != reportedAtMs) return positionAt(nowMs)
        val p = if (playing) heardMs + ((nowMs - heardAtMs).coerceAtLeast(0) * speed).toLong() else heardMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }

    /** The same place, a user's seek (b67 C3). */
    fun seeked(): Playback = copy(seekMark = seekMark + 1)
}

enum class RepeatMode { OFF, ALL, ONE }

/**
 * The current output (§4): this phone, a local route (Bluetooth, wired, USB) or a Spotify Connect device ([type]: the
 * device's kind as Spotify names it, "Speaker", "Computer"…, for its icon).
 */
data class OutputDevice(val id: String, val name: String, val kind: Kind, val type: String = "") {
    /** [SIREN]: another Siren of the user's on the same Wi-Fi plays, this one is its remote (Siren 링크, [type] = its form). */
    enum class Kind { THIS_PHONE, BLUETOOTH, WIRED, USB, CONNECT, SIREN }

    /** Another device plays, this one is its remote (the media session says so, and the volume keys stay the phone's own). */
    val remote: Boolean get() = kind == Kind.CONNECT || kind == Kind.SIREN

    /** What the user sees as another device: [remote], but for another app on this very machine. */
    val elsewhere: Boolean get() = remote && !(kind == Kind.CONNECT && alsoHere(this))

    companion object {
        val THIS_PHONE = OutputDevice("local", "", Kind.THIS_PHONE)

        /** Whether a Connect device is an app on this very machine: Siren PC knows Spotify's app beside it (user 12-24: this PC is one thing). The phone tells none apart. */
        var alsoHere: (OutputDevice) -> Boolean = { false }
    }
}

/** What a pane beside the cover / the sheet holds. */
enum class Panel { LYRICS, QUEUE, INFO }

/**
 * The progress values (§2.2): every movement is one of these going between 0 and 1, and the layout is a function of them.
 *  - [open]: the player closed (bottom bar / no pane beside the pages) → open.
 *  - [expand]: beside the pages (split) → the whole window. Only windows with a split use it.
 *  - [lyrics]: cover page → lyrics page.
 *  - [sheet]: the queue / song info sheet down → up (one-column players).
 *  - [controls]: the one-column lyrics page's small plateau and buttons' row gone → shown (docs/LYRICS_CONTROLS_PLAN.md:
 *    they float over the lyrics and leave a while after the last touch). Only the open lyrics page uses it.
 */
data class Progress(
    val open: Float = 0f, val expand: Float = 0f, val lyrics: Float = 0f, val sheet: Float = 0f,
    /** The tablet's full window on its side: the second pane out past the right edge → a third of the window (old pane2K). */
    val pane2: Float = 0f,
    val controls: Float = 1f,
) {
    init {
        for (v in floatArrayOf(open, expand, lyrics, sheet, pane2, controls)) require(v in 0f..1f) { "progress values are 0..1: $this" }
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
    /** The current track's tempo, when a source for it knows (the quality line, lyrics spacing); null until then. */
    val bpm: Float? = null,
    /**
     * An on-device song's own codec and figures, read from the file once it plays (null until then, and for other sources);
     * on a remote of another Siren, the quality that one says.
     */
    val fileQuality: Quality? = null,
) {
    val singOn: Boolean get() = track != null && singFor == track.id

    /** Tracks whose mirrors are built ahead: the current one and the next two. */
    /** The songs whose cover and mirror are made ahead: this one and the next three (skip latency K2(c), quick ⏭⏭⏭). */
    val prebuild: List<Track> get() = listOfNotNull(track) + upNext.take(3)

    /** Moves to [next]: palette, cover, mirror and title change together (one value), Sing switches off. */
    fun withTrack(next: Track, palette: Palette, upNext: List<Track> = this.upNext): PlayerState =
        copy(track = next, palette = palette, upNext = upNext, singFor = if (singFor == next.id) singFor else null, bpm = null, fileQuality = null,
            playback = playback.copy(positionMs = 0, durationMs = next.durationMs))

    fun withSing(on: Boolean, hasPronunciation: Boolean): PlayerState =
        copy(singFor = if (on && hasPronunciation && track != null) track.id else null)
}
