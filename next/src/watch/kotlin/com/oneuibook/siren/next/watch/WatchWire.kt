package com.oneuibook.siren.next.watch

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * What the watch app (wear/) and the phone say to each other (docs/WATCH_PLAN.md 3). No Android types. This file,
 * [WatchClock] and the player's glyphs are compiled into both apps from here (wear/build.gradle.kts).
 *
 * The watch speaks first: the phone sends nothing to a watch that has not asked ([WatchAsk.OPEN]) in the last
 * [LEASE_MS]. A field one side does not know is passed over, so an older watch app goes on with a newer phone.
 */
object WatchWire {
    /** Watch → phone: a [WatchAsk]. */
    const val ASK = "/siren/ask"
    /** Phone → watch: a [WatchNow]; a [WatchPicture]; a [WatchLyrics]. */
    const val NOW = "/siren/now"
    const val ART = "/siren/art"
    const val LYRICS = "/siren/lyrics"
    /** Phone → watch: a [WatchOutputs]. */
    const val OUTPUTS = "/siren/outputs"
    /** Phone → watch: a [WatchList]; the small pictures of its rows ([WatchThumbs]). */
    const val LIST = "/siren/list"
    const val THUMBS = "/siren/thumbs"
    /** Phone → watch, a data item: a [WatchPlaying], there as long as a song is (also with the watch app closed). */
    const val PLAYING = "/siren/playing"
    /** The capability the phone app tells the watch it has (res/values/wear.xml). */
    const val CAPABILITY = "siren_phone"
    /** The watch app's own, with its build after it (wear/src/main/res/values/wear.xml): seen by the phone also while it is closed. */
    const val WATCH_BUILD = "siren_watch_b"
    /** Another of its own: it takes a newer watch app from the phone ([WatchOffer]) and puts it in its own place. */
    const val WATCH_UPDATES = "siren_watch_updates"
    /** Phone → watch, a channel and no message: the watch app itself. What it is stands in the path ([WatchOffer.path]). */
    const val APK = "/siren/apk/"

    /** How long the phone goes on telling a watch that says nothing more, and how often an open watch app asks again. */
    const val LEASE_MS = 5 * 60_000L
    const val RENEW_MS = 4 * 60_000L
    /** The same for a tile's glance ([WatchAsk.OPEN] with arg 1), if its goodbye is lost. */
    const val GLANCE_MS = 15_000L
    /** The most one message may weigh (the data layer's own limit is 100 KB). */
    const val MAX_BYTES = 90_000
}

/** A press or a wish from the watch. [at]: the watch's clock when it was sent, answered in [WatchNow.echo]. */
data class WatchAsk(
    val what: String,
    /** [OPEN]: 1 a glance of the tile (no lyrics), 0 the app; [VOLUME]: 0–100; [SEEK]: ms; [OUTPUTS]: 1 the list is open, 0 closed;
     *  [BROWSE]: how many rows of the list the watch has; [PLAY]: the row, or [ALL] / [SHUFFLED]. */
    val arg: Long = 0,
    /** [OPEN]: the watch screen's width in pixels, and the song whose picture it still has. [PICK]: the picked row's key; [BROWSE], [PLAY]: the list's ([have]). */
    val px: Int = 0,
    val have: String = "",
    val at: Long = 0,
    /** [OPEN], [UPDATE]: the watch app's build (versionCode); 0 from one of before 3.14.0. */
    val build: Long = 0,
) {
    fun bytes(): ByteArray = JSONObject().put("what", what).put("arg", arg).put("px", px).put("have", have).put("at", at).put("build", build).toString().toByteArray()

    companion object {
        /** The watch app is on screen: the song now, then every change, for [WatchWire.LEASE_MS]. */
        const val OPEN = "open"
        /** It left the screen: nothing more. */
        const val CLOSE = "close"
        const val TOGGLE = "toggle"
        const val NEXT = "next"
        const val PREVIOUS = "prev"
        const val LIKE = "like"
        const val VOLUME = "volume"
        const val SEEK = "seek"
        /** The output list opened or closed on the watch ([arg]). */
        const val OUTPUTS = "outputs"
        /** A device picked in it ([have]). */
        const val PICK = "pick"
        /** A list to look through ([have]: [WatchList.key], "" the first one), or its next rows. */
        const val BROWSE = "browse"
        /** A song of a list the watch was given, or the whole list. */
        const val PLAY = "play"
        const val ALL = -1L
        const val SHUFFLED = -2L
        /** What becomes of the watch app the phone sent ([have]: a [WatchTold]). Said also with the app closed, and no lease comes of it. */
        const val UPDATE = "update"

        fun of(b: ByteArray): WatchAsk? = json(b)?.let { o ->
            val what = o.optString("what").ifEmpty { return null }
            WatchAsk(what, o.optLong("arg"), o.optInt("px"), o.optString("have"), o.optLong("at"), o.optLong("build"))
        }
    }
}

/** The watch app the phone sends: its [build], how many [bytes] it is, and their SHA-256 ([sum]). */
data class WatchOffer(val build: Long, val bytes: Long, val sum: String) {
    val path: String get() = WatchWire.APK + build + "/" + bytes + "/" + sum

    companion object {
        private val PATH = Regex(Regex.escape(WatchWire.APK) + "([0-9]{1,10})/([0-9]{1,10})/([0-9a-f]{64})")
        fun of(path: String): WatchOffer? = PATH.matchEntire(path)?.destructured?.let { (b, n, s) -> WatchOffer(b.toLong(), n.toLong(), s) }
    }
}

/** How it goes with it on the watch. [word]: the system's own for [How.REFUSED]. */
data class WatchTold(val how: How, val word: String = "") {
    enum class How {
        /** This one runs there ([WatchAsk.build]): the update is done, or there was none to make. */
        IN,
        /** All of it is there and right, and is being installed. */
        HERE,
        /** It is there, and waits for Siren to be off the watch's screen. */
        LATER,
        /** The watch asks the user first. */
        TAP,
        /** The watch lets Siren install nothing: it was not put there by the phone (docs/WATCH_INSTALL_PLAN.md 4.5). */
        BARRED,
        /** What came is not what was promised, or not this app of this key. */
        BAD,
        FULL,
        /** The user said no on the watch. */
        DECLINED,
        REFUSED,
    }

    override fun toString() = "$how $word".trim()

    companion object {
        fun of(s: String): WatchTold? = How.entries.firstOrNull { it.name == s.substringBefore(' ') }?.let { WatchTold(it, s.substringAfter(' ', "")) }
    }
}

/** The song as the phone plays it now. No song: [key] empty. */
data class WatchNow(
    val key: String = "",
    val title: String = "",
    val artist: String = "",
    val playing: Boolean = false,
    /** Where the song was when the phone's clock said [clock], and its length (0 unknown). */
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val clock: Long = 0,
    val liked: Boolean = false,
    /** 0–100; -1: this output's volume is not the phone's to set. */
    val volume: Int = -1,
    /** Where it sounds, by name. [outputGlyph]: its icon (a ui/Glyphs.kt name). */
    val output: String = "",
    val outputGlyph: String = "",
    /** The cover's colours: the darkest wash and the brightest glow (ARGB). */
    val base: Int = 0xFF101010.toInt(),
    val accent: Int = 0xFFFFFFFF.toInt(),
    /** The [WatchAsk.at] this answers (0: a change on the phone, nothing was asked). */
    val echo: Long = 0,
) {
    val hasSong: Boolean get() = key.isNotEmpty()

    fun bytes(): ByteArray = JSONObject().put("key", key).put("title", title).put("artist", artist).put("playing", playing)
        .put("pos", positionMs).put("dur", durationMs).put("clock", clock).put("liked", liked).put("vol", volume).put("out", output).put("outIcon", outputGlyph)
        .put("base", base).put("accent", accent).put("echo", echo).toString().toByteArray()

    /** The same but for the time: a message that only says the song went on as expected is not worth sending. */
    fun sameBut(o: WatchNow): Boolean = copy(positionMs = 0, clock = 0, echo = 0) == o.copy(positionMs = 0, clock = 0, echo = 0)

    /** Where the song is when the phone's clock says [phoneNow]. */
    fun positionAt(phoneNow: Long): Long {
        val p = if (playing) positionMs + (phoneNow - clock).coerceAtLeast(0) else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }

    companion object {
        fun of(b: ByteArray): WatchNow? = json(b)?.let { o ->
            WatchNow(o.optString("key"), o.optString("title"), o.optString("artist"), o.optBoolean("playing"), o.optLong("pos"), o.optLong("dur"),
                o.optLong("clock"), o.optBoolean("liked"), o.optInt("vol", -1), o.optString("out"), o.optString("outIcon"), o.optInt("base", 0xFF101010.toInt()),
                o.optInt("accent", 0xFFFFFFFF.toInt()), o.optLong("echo"))
        }
    }
}

/** The song's picture, ready to be laid over the whole watch screen ([WatchLook]): the key's length, the key, the JPEG. */
class WatchPicture(val key: String, val jpeg: ByteArray) {
    fun bytes(): ByteArray {
        val k = key.toByteArray()
        return byteArrayOf((k.size shr 8).toByte(), k.size.toByte()) + k + jpeg
    }

    companion object {
        fun of(b: ByteArray): WatchPicture? {
            if (b.size < 2) return null
            val n = (b[0].toInt() and 255 shl 8) or (b[1].toInt() and 255)
            if (b.size <= 2 + n) return null
            return WatchPicture(String(b, 2, n), b.copyOfRange(2 + n, b.size))
        }
    }
}

/** The song's lyrics as the player's preview has them, timed for this recording. [synced] false: lines without times. */
data class WatchLyrics(val key: String, val synced: Boolean, val lines: List<Line>) {
    /** [trans]: the Korean line, or "". [spans]: how far the letters are sung: up to which letter, from when, until when. */
    data class Line(val startMs: Long, val endMs: Long, val text: String, val trans: String = "", val spans: List<Span> = emptyList())
    data class Span(val toChar: Int, val startMs: Long, val endMs: Long)

    fun bytes(): ByteArray {
        val a = JSONArray()
        for (l in lines) a.put(JSONObject().put("s", l.startMs).put("e", l.endMs).put("t", l.text).apply {
            if (l.trans.isNotEmpty()) put("k", l.trans)
            if (l.spans.isNotEmpty()) put("w", JSONArray().apply { l.spans.forEach { put(it.toChar); put(it.startMs); put(it.endMs) } })
        })
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(JSONObject().put("key", key).put("synced", synced).put("lines", a).toString().toByteArray()) }
        return out.toByteArray()
    }

    /** The line sung at [ms], or -1 before the first. */
    fun lineAt(ms: Long): Int = if (!synced) -1 else lines.indexOfLast { it.startMs in 0..ms }

    companion object {
        fun of(b: ByteArray): WatchLyrics? {
            val o = unzip(b)?.let(::json) ?: return null
            val a = o.optJSONArray("lines") ?: return null
            return WatchLyrics(o.optString("key"), o.optBoolean("synced"), (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { l ->
                val w = l.optJSONArray("w")
                Line(l.optLong("s", -1), l.optLong("e", -1), l.optString("t"), l.optString("k"),
                    if (w == null) emptyList() else (0 until w.length() / 3).map { Span(w.optInt(it * 3), w.optLong(it * 3 + 1), w.optLong(it * 3 + 2)) })
            })
        }
    }
}

/** Where the sound can go, as the player's own list has it ([com.oneuibook.siren.next.output.Outputs]). [note]: why there are no more. */
data class WatchOutputs(val rows: List<Row>, val note: String = "") {
    /** [key]: what [WatchAsk.PICK] names it by. [enabled] false: listed, but it can't be controlled from here. */
    data class Row(val key: String, val name: String, val glyph: String, val current: Boolean, val enabled: Boolean = true)

    fun bytes(): ByteArray = JSONObject().put("note", note).put("rows", JSONArray().apply {
        rows.forEach { put(JSONObject().put("key", it.key).put("name", it.name).put("icon", it.glyph).put("on", it.current).put("ok", it.enabled)) }
    }).toString().toByteArray()

    companion object {
        fun of(b: ByteArray): WatchOutputs? {
            val o = json(b) ?: return null
            val a = o.optJSONArray("rows") ?: return null
            return WatchOutputs((0 until a.length()).mapNotNull { a.optJSONObject(it) }.map {
                Row(it.optString("key"), it.optString("name"), it.optString("icon"), it.optBoolean("on"), it.optBoolean("ok", true))
            }, o.optString("note"))
        }
    }
}

/**
 * A list to play from, as the phone's own pages have it: the first one ([sources] to choose from, liked songs, playlists,
 * what was played lately), a list of playlists, or the songs of one. [playable]: it can be played as a whole.
 */
data class WatchList(
    val key: String, val title: String = "", val rows: List<Row> = emptyList(), val playable: Boolean = false,
    val sources: List<Source> = emptyList(), val from: Int = 0, val more: Boolean = false, val note: String = "",
) {
    /** [open]: the list it opens; "": a song, played by its place in the list. [icon]: a browse/Icons.kt name, for a row without a picture. [head]: the title over it and the rows after. */
    data class Row(val title: String, val sub: String = "", val open: String = "", val icon: String = "", val thumb: String = "", val head: String = "")
    /** [open]: the first list of this source. [icon] on [ink] and [back], as the phone's source marks. */
    data class Source(val name: String, val open: String, val icon: String, val back: Int, val ink: Int, val on: Boolean)

    fun bytes(): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(JSONObject().put("key", key).put("title", title).put("play", playable).put("from", from).put("more", more).put("note", note)
            .put("rows", JSONArray().apply { rows.forEach { r -> put(JSONArray().put(r.title).put(r.sub).put(r.open).put(r.icon).put(r.thumb).put(r.head)) } })
            .put("sources", JSONArray().apply { sources.forEach { s -> put(JSONArray().put(s.name).put(s.open).put(s.icon).put(s.back).put(s.ink).put(s.on)) } })
            .toString().toByteArray()) }
        return out.toByteArray()
    }

    companion object {
        fun of(b: ByteArray): WatchList? {
            val o = unzip(b)?.let(::json) ?: return null
            fun rows(n: String) = o.optJSONArray(n).let { a -> if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONArray(it) } }
            return WatchList(o.optString("key"), o.optString("title"), rows("rows").map { Row(it.optString(0), it.optString(1), it.optString(2), it.optString(3), it.optString(4), it.optString(5)) },
                o.optBoolean("play"), rows("sources").map { Source(it.optString(0), it.optString(1), it.optString(2), it.optInt(3), it.optInt(4), it.optBoolean(5)) },
                o.optInt("from"), o.optBoolean("more"), o.optString("note"))
        }
    }
}

/**
 * What the phone plays, for a watch whose Siren is closed: its entry in the watch's Now Bar. [session]: the phone shows
 * the song itself (its media session), which a watch with Wear OS 7.1 puts there on its own. [at]: a new one is a sign of life.
 */
data class WatchPlaying(val key: String, val title: String, val artist: String, val playing: Boolean, val session: Boolean, val at: Long = 0) {
    fun bytes(): ByteArray = JSONObject().put("key", key).put("title", title).put("artist", artist).put("playing", playing).put("session", session).put("at", at).toString().toByteArray()

    companion object {
        /** The phone says it again this often while it plays; a watch that hears nothing for longer than [LIFE_MS] takes the entry away. */
        const val AGAIN_MS = 600_000L
        const val LIFE_MS = 1_500_000L
        /** A paused song stays this long. */
        const val PAUSED_MS = 300_000L

        fun of(b: ByteArray): WatchPlaying? = json(b)?.let { o ->
            WatchPlaying(o.optString("key").ifEmpty { return null }, o.optString("title"), o.optString("artist"), o.optBoolean("playing"), o.optBoolean("session"), o.optLong("at"))
        }
    }
}

/** Small pictures by the name their rows give them ([WatchList.Row.thumb]). */
class WatchThumbs(val all: Map<String, ByteArray>) {
    fun bytes(): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d -> all.forEach { (k, v) -> d.writeUTF(k); d.writeInt(v.size); d.write(v) } }
        return out.toByteArray()
    }

    companion object {
        fun of(b: ByteArray): WatchThumbs? = runCatching {
            val m = LinkedHashMap<String, ByteArray>()
            DataInputStream(ByteArrayInputStream(b)).use { d ->
                while (d.available() > 0) { val k = d.readUTF(); val n = d.readInt(); if (n < 0 || n > d.available()) return null; m[k] = d.readNBytes(n) }
            }
            WatchThumbs(m)
        }.getOrNull()
    }
}

/** Unpacked, unless it is larger than anything the two apps send. */
private fun unzip(b: ByteArray): ByteArray? = runCatching { GZIPInputStream(ByteArrayInputStream(b)).use { it.readNBytes(MAX_UNZIPPED + 1) } }.getOrNull()?.takeIf { it.size <= MAX_UNZIPPED }
private const val MAX_UNZIPPED = 2_000_000

private fun json(b: ByteArray): JSONObject? = runCatching { JSONObject(String(b)) }.getOrNull()
