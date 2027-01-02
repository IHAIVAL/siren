package com.oneuibook.siren.next.ytm

import android.media.MediaDataSource
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.SourceNet
import com.oneuibook.siren.next.core.ffi.YtmAccountFilm
import com.oneuibook.siren.next.core.ffi.YtmBytes
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmHost
import com.oneuibook.siren.next.core.ffi.YtmPremium
import com.oneuibook.siren.next.core.ffi.YtmStopped
import com.oneuibook.siren.next.core.ffi.YtmStreams
import com.oneuibook.siren.next.core.ffi.ytmAudioCodec
import com.oneuibook.siren.next.core.ffi.ytmAudioLine
import com.oneuibook.siren.next.core.ffi.ytmIsMediaUrl
import com.oneuibook.siren.next.core.ffi.ytmIsVideoId
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.playback.RingLog
import com.oneuibook.siren.next.state.Quality
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/*
 * A YouTube Music song's audio, played straight from YouTube (user 12-12 13:28 KST "직접받기 bichird 참고"; CLAUDE.md's
 * exception to "스트리밍 음원 추출"). Who is asked, what is picked and how the bytes come is the core's
 * (core/siren-sources, ytm/stream.rs and ytm/range.rs, with the limits: play only, signed out, no DRM, no address in a
 * log or a report). Here: the signed-in player ([YtmItx], a Kotlin library with the app's WebView), and what the rest
 * of the app asks.
 */

/** One audio-only format of a video, as a player answer gave it. Its `url` is never written to a log or a report. */
typealias YtmAudio = com.oneuibook.siren.next.core.ffi.YtmAudio

val YtmAudio.codec: String get() = ytmAudioCodec(this)

fun YtmAudio.quality(): Quality = Quality(codec, kbps, 0, khz)

/** "itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10": no address. */
fun YtmAudio.describe(): String = ytmAudioLine(this)

/** The addresses of songs, asked for and remembered by the core. Network calls block: a worker thread. */
object YtmStream {
    const val YT = "https://www.youtube.com"

    /** The app's part of the core's search for an address. It must not throw into the core. */
    private class Host(private val premium: Boolean) : YtmHost {
        /**
         * InnerTubeX first ([YtmItx], signed in when the user is: user card 12-13 "InnerTubeX 라이브러리 추가"). Null when it is
         * not set up (tests).
         */
        override fun premium(video: String, refused: List<String>, visitor: String?): YtmPremium? {
            if (!premium || !YtmItx.ready) return null
            return try {
                val a = YtmItx.resolve(video, refused.toSet(), if (YtmAuth.signedIn) null else visitor)
                YtmPremium(a, if (a == null) YtmItx.lastLine else null, a != null && YtmItx.tokenless(a))
            } catch (e: Throwable) {
                YtmPremium(null, "stopped (" + e.javaClass.simpleName + ")", false)
            }
        }

        /** The picture as the signed-in account asks for it ([YtmItx.film]). */
        override fun film(video: String, height: Int, vp9: Boolean, refused: List<String>): YtmAccountFilm? {
            if (!premium || !YtmItx.ready) return null
            return try {
                YtmItx.film(video, height, vp9, refused.toSet())
            } catch (e: Throwable) {
                YtmAccountFilm(null, 0, 0, "stopped (" + e.javaClass.simpleName + ")", false)
            }
        }

        override fun needsToken(needs: Boolean) { runCatching { YtmAuth.noteNeedsToken(needs) } }

        override fun started(line: String) { runCatching { starts.add(line) } }
    }

    @Volatile private var core = YtmStreams.open(CoreNet.sources, Host(premium = true), true)
    @Volatile private var premium = true

    /**
     * Forgets everything (tests). [net]: a test's web in the network's place. [beside]: a song's first range is fetched
     * while its address is checked. [premium]: InnerTubeX is asked first.
     */
    internal fun startOver(net: SourceNet = CoreNet.sources, beside: Boolean = true, premium: Boolean = true) {
        this.premium = premium
        core = YtmStreams.open(net, Host(premium), beside)
        types.clear()
        loud.clear()
    }

    private val types = ConcurrentHashMap<String, String>()

    /** What YouTube Music said [videoId] is ([YtmItem.videoType]), noted when it is queued. */
    fun noteType(videoId: String, type: String) { if (type.isNotEmpty() && isVideoId(videoId)) types[videoId] = type }

    /** [videoId]'s type as noted, "" when unknown. */
    fun typeOf(videoId: String): String = types[videoId].orEmpty()

    /** A type in words: "song (official audio)", "official music video", "upload", or the raw value. */
    fun typeWords(type: String): String = when (type) {
        "MUSIC_VIDEO_TYPE_ATV" -> "YouTube Music song (official audio)"
        "MUSIC_VIDEO_TYPE_OMV" -> "official music video"
        "MUSIC_VIDEO_TYPE_UGC" -> "user upload (YouTube video)"
        "" -> "unknown (YouTube Music did not say)"
        else -> type.removePrefix("MUSIC_VIDEO_TYPE_").lowercase()
    }

    fun isVideoId(id: String): Boolean = ytmIsVideoId(id.wire())

    /** Only https addresses on YouTube's media hosts are fetched. */
    fun isAllowedMediaUrl(url: String): Boolean = ytmIsMediaUrl(url.wire())

    /**
     * What the player API says about [videoId] beside its audio (3.0.1, user 12-17 "유튜브 자막을 못가져오던데": the caption
     * tracks). Null when no client said OK. Network: a worker thread.
     */
    fun details(videoId: String): JSONObject? = core.details(videoId.wire())?.let { JSONObject(it) }

    /**
     * The audio to play for [videoId]: the remembered one while its address is good, else asked for. Null when no client
     * gave a playable format.
     */
    fun resolve(videoId: String): YtmAudio? = core.resolve(videoId.wire(), false, 0)

    /** The remembered audio of [videoId], if any (the quality line reads it without asking again). */
    fun known(videoId: String): YtmAudio? = core.known(videoId.wire())

    /** [videoId]'s address is remembered and good: [resolve] answers without asking. */
    fun ready(videoId: String): Boolean = core.ready(videoId.wire())

    /** Forgets [videoId]'s address: the next play asks for a new one (its stream broke mid-song). */
    fun forget(videoId: String) = core.forget(videoId.wire())

    /** [videoId]'s bytes for the player, its address asked for first; null when nobody gave one. Nothing is written to a file. */
    fun open(videoId: String): MediaDataSource? = core.bytes(videoId.wire())?.let {
        known(videoId)?.loudnessDb?.let { db -> loud[videoId] = db }
        YtmSource(it)
    }

    /** What YouTube said of the songs opened, kept when an address is forgotten: a song's level must not change as it plays. */
    private val loud = ConcurrentHashMap<String, Float>()

    /** How many dB louder than YouTube plays songs [videoId] is (below 0: quieter); null: not opened yet, or it was not said. */
    fun loudness(videoId: String): Float? = loud[videoId]
    internal fun loudForTest(videoId: String, db: Float) { loud[videoId] = db }

    /** [videoId]'s picture beside its sound (docs/VIDEO_PLAN.md V1), read in memory only; nothing is asked for yet. */
    fun film(videoId: String): YtmFilm = core.film(videoId.wire())

    /**
     * How long each song's address took, for the self test (2.8.5: where the time between a tap and the sound goes): the
     * steps in ms. Video ids and client names; no address, cookie or token.
     */
    val starts = RingLog(30) { android.os.SystemClock.elapsedRealtime() }

    /** The player's part of a start, noted by it ([com.oneuibook.siren.next.local.SongVoice]). */
    fun noteStart(videoId: String, what: String) { starts.add("video $videoId: $what") }

    /**
     * What the first song would otherwise wait for, done when the app starts (signed in to YouTube Music, or it is the
     * main source): the visitor id and InnerTubeX's parts. No song is asked about. A worker thread.
     */
    fun warm() {
        val t = System.nanoTime()
        val visitor = core.hasVisitor()
        val t2 = System.nanoTime()
        val itx = premium && YtmItx.ready && runCatching { YtmItx.warm() }.getOrDefault(false)
        starts.add("warm-up: visitor id " + (if (visitor) "yes" else "none") + " ${(t2 - t) / 1_000_000} ms, InnerTubeX " + (if (itx) "built" else "not built") +
            " ${(System.nanoTime() - t2) / 1_000_000} ms")
    }

    /** Why the last song that could not be played failed: each client's answer line (the self test shows it). No address. */
    val lastMiss: String? get() = core.last().miss

    /** The last stream that broke while playing: where, how, which client. No address. */
    val lastBreak: String? get() = core.last().broke

    /** What [details] learnt at its last call: each client's answer in a line ("ANDROID_VR 1.65.10: OK"). No address. */
    val lastDetails: String? get() = core.last().details

    /** What the self test reports for one video (plan Y0): a status, a line, and the steps. No address in any of them. */
    class Probe(val status: String, val summary: String, val detail: String)

    /** Videos the self test asks about when no YouTube Music song is playing: a music video and a plain upload. */
    val PROBE_VIDEOS = listOf("dQw4w9WgXcQ", "jNQXAC9IVRw")

    /** Plan Y0, the device probe: what every client answers for [videoId] and whether its bytes come. Nothing is played or kept. */
    fun probe(videoId: String): Probe = core.probe(videoId.wire()).let { Probe(it.status, it.summary, it.detail) }

    /** The same for the video's picture (docs/VIDEO_PLAN.md V0); its lines do not name the video. */
    fun probePicture(videoId: String): Probe = core.probePicture(videoId.wire()).let { Probe(it.status, it.summary, it.detail) }

    /** The same for the picture the signed-in account's own request gives; [vp9]: the device decodes that too. */
    fun probeAccountPicture(videoId: String, vp9: Boolean): Probe = core.probeAccountPicture(videoId.wire(), vp9).let { Probe(it.status, it.summary, it.detail) }

    /** Songs the self test looks for on ordinary YouTube (docs/YT_PLAIN_PLAN.md P0), with their official recordings' lengths. */
    val PLAIN_SONGS = listOf(PlainSong("BLOODY STREAM", "Coda", 262_000), PlainSong("唱", "Ado", 193_000), PlainSong("Ditto", "NewJeans", 186_000))
    class PlainSong(val title: String, val artist: String, val durationMs: Long)

    /** An ordinary upload of a song (a lyric video), not a record company's. */
    const val PLAIN_VIDEO = "pcLHrysWTWI"

    /** Whether [s]'s official recording is found on ordinary YouTube and its sound goes on past the first megabyte. Nothing is played or kept. */
    fun probePlain(s: PlainSong): Probe = core.probePlain(s.title.wire(), s.artist.wire(), s.durationMs).let { Probe(it.status, it.summary, it.detail) }

    /** The same for a known video, without a search. */
    fun probePast(videoId: String): Probe = core.probePast(videoId.wire()).let { Probe(it.status, it.summary, it.detail) }

    /** The song whose up-next the self test asks about when none of YouTube Music's plays: one that has an official video. */
    const val PROBE_SONG = "m9SMT5ipbxk"
}

/** The core's stream of a song as the player's data source. */
private class YtmSource(private val bytes: YtmBytes) : MediaDataSource() {
    private val length = bytes.size()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        val got = try {
            bytes.read(position, size.toUInt())
        } catch (e: YtmStopped) {
            throw IOException((e as YtmStopped.Failed).why)
        } catch (e: IllegalStateException) {
            // (let go of by [close] on another thread)
            throw IOException("closed")
        }
        if (got.isEmpty()) return -1
        got.copyInto(buffer, offset)
        return got.size
    }

    override fun getSize(): Long = length

    override fun close() { runCatching { bytes.stop() }; bytes.destroy() }
}
