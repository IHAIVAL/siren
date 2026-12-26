package com.oneuibook.siren.next.desktop

import android.graphics.SurfaceTexture
import android.view.Surface
import com.oneuibook.siren.next.core.ffi.FilmWant
import com.oneuibook.siren.next.core.ffi.NoHandle
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmPicture
import com.oneuibook.siren.next.core.ffi.YtmStopped
import com.oneuibook.siren.next.playback.ClipTarget
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.SongPlace
import com.oneuibook.siren.next.ytm.YtmPlayer
import com.oneuibook.siren.next.ytm.YtmStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap

/**
 * A part of [SelfCheck]: a song's own video as Windows shows it ([PcPictures]), out of memory and by a clock. First one made by us
 * (desktop/src/test/resources/clips/wide_pieces.mp4, packed as YouTube's are: 24 pictures a second, whose left half says which one it
 * is), held to its clock; then one of YouTube's, of which only what it was read as is written down: no address, no picture. YouTube
 * may refuse a machine of a computing centre, so that one is told and not held against the app.
 */
internal class FilmCheck(private val out: File, private val wrong: MutableList<String>) {
    private val lines = ArrayList<String>()
    private fun bad(what: String) { wrong += "film: $what"; lines += "FAIL $what" }

    /** [shown]: the window's part, which adds its lines. */
    suspend fun run(shown: suspend (lines: MutableList<String>, made: SongVideos) -> Unit) = try {
        val file = File(out, "film.mp4")
        if (file.isFile) { own(file.readBytes()); shown(lines, videos(file.readBytes())) } else bad("nothing to try it with")
        real()
    } catch (e: Exception) { bad("$e") } finally { File(out, "film.txt").writeText(lines.joinToString("\n") + "\n") }

    /** A song that is nothing but its clock. */
    private class Clock(from: Long) {
        @Volatile private var place = from
        @Volatile private var began = System.nanoTime()
        @Volatile private var mark = 1
        fun now() = SongPlace(place + (System.nanoTime() - began) / 1_000_000, true, mark)
        fun seek(ms: Long) { place = ms; began = System.nanoTime(); mark++ }
    }

    private class Host(private val clock: Clock, private val make: () -> YtmFilm) : YtmPlayer.Host {
        val lost = AtomicInteger()
        override fun place() = clock.now()
        override fun askPlace() {}
        override fun most() = YtmPlayer.MOST
        override fun lost() { lost.incrementAndGet() }
        override fun film() = make()
        override fun pictures(film: YtmFilm) = PcPictures(CoreFilm(film), ::place, WindowsClips::open)
        override val vp9 = false
        override val h264 = 1080
    }

    private class Playing(val player: YtmPlayer, val target: ClipTarget, val first: AtomicInteger, val host: Host)

    private suspend fun <T> onWindow(f: () -> T): T = withContext(Dispatchers.Main) { f() }

    private suspend fun play(clock: Clock, make: () -> YtmFilm): Playing = onWindow {
        lateinit var player: YtmPlayer
        val host = Host(clock, make)
        player = YtmPlayer(VideoClip(TrackId("ytm:selfcheck00"), 16 / 9f, { player }, { null }), host)
        val texture = SurfaceTexture()
        val first = AtomicInteger()
        texture.target.sized(1280, 720)
        player.open(File("none"), Surface(texture)) { first.incrementAndGet() }
        player.play(true)
        Playing(player, texture.target, first, host)
    }

    private suspend fun until(ms: Long, done: suspend () -> Boolean): Long? {
        val began = System.nanoTime()
        while (!done()) { if (System.nanoTime() - began > ms * 1_000_000) return null; delay(10) }
        return (System.nanoTime() - began) / 1_000_000
    }

    /** Which picture is there, of 32; -1: none. */
    private suspend fun number(t: ClipTarget): Int = onWindow {
        t.picture?.let { p -> Bitmap.makeFromImage(p).use { ((it.getColor(p.width / 4, p.height / 2) shr 8 and 0xFF) * 219 / 255.0 + 16 - 40).div(6).let { n -> Math.round(n).toInt() } } } ?: -1
    }

    /** How far the picture is from the song over [n] looks, in pictures (the worst), and how many different ones came in a second. */
    private suspend fun follow(p: Playing, clock: Clock, what: String) {
        var worst = 0
        val began = System.nanoTime()
        val from = p.player.positionMs
        repeat(40) {
            delay(50)
            // (the song's place just before and just after the look)
            val a = clock.now().ms; val n = number(p.target); val b = clock.now().ms
            val off = listOf(a, b).minOf { at -> val d = Math.floorMod(n - (at * FPS / 1000).toInt(), 32); minOf(d, 32 - d) }
            worst = maxOf(worst, off)
        }
        val pace = (p.player.positionMs - from) * 1e9 / (System.nanoTime() - began) / 1000
        lines += "$what: at most $worst pictures from the song, %.2f of its speed".format(pace)
        if (worst > 3) bad("$what: $worst pictures from the song")
        if (abs(pace - 1) > 0.15) bad("$what: %.2f of the song's speed".format(pace))
    }

    private suspend fun own(bytes: ByteArray) {
        val asked = AtomicInteger()
        val clock = Clock(0)
        val p = play(clock) { Kept(bytes, asked) }
        val first = until(5000) { p.first.get() > 0 }
        lines += "ours: the first picture after $first ms, ${asked.get()} bytes"
        if (first == null) bad("no picture: ${YtmPlayer.notes.lines().lastOrNull()}")
        else {
            delay(300)
            follow(p, clock, "from the beginning")
            for (to in listOf(41_700L, 8_000L)) {
                clock.seek(to)
                val there = until(4000) { abs(p.player.positionMs - clock.now().ms) < 150 }
                lines += "sought $to: there after $there ms"
                if (there == null) bad("sought $to, and at ${p.player.positionMs}") else { delay(200); follow(p, clock, "from $to on") }
            }
        }
        onWindow { p.player.release() }
        delay(500)
        lines += "it says: " + YtmPlayer.notes.lines().lastOrNull()
        if (p.host.lost.get() > 0) bad("given up")
    }

    /**
     * The same as the playing song's own video, for the window to show (the song that plays is a sound of ours, so the video goes by a
     * clock of its own).
     */
    private fun videos(bytes: ByteArray): SongVideos {
        val clock = Clock(0)
        return SongVideos(null, { true }, { clip -> YtmPlayer(clip, Host(clock) { Kept(bytes, AtomicInteger()) }) }, { null }).apply { metered = false }
    }

    private suspend fun real() {
        val clock = Clock(30_000)
        val p = play(clock) { YtmStream.film(YtmStream.PROBE_VIDEOS[0]) }
        val first = until(40_000) { p.first.get() > 0 || p.host.lost.get() > 0 }
        if (p.first.get() > 0) {
            lines += "YouTube's: the first picture after $first ms"
            clock.seek(120_000)
            lines += "sought two minutes: there after ${until(8000) { abs(p.player.positionMs - clock.now().ms) < 150 }} ms"
            delay(3000)
            lines += "three seconds later ${p.player.positionMs - clock.now().ms} ms from the song"
        } else lines += "YouTube's: no picture"
        onWindow { p.player.release() }
        delay(500)
        lines += "it says: " + YtmPlayer.notes.lines().lastOrNull()
    }

    /** The core's film, of bytes that are here. */
    private class Kept(private val bytes: ByteArray, private val asked: AtomicInteger) : YtmFilm(NoHandle) {
        @Volatile private var stopped = false
        override fun open(want: FilmWant) = YtmPicture(180, 320, 180, "ours")
        override fun size() = bytes.size.toLong()
        override fun read(at: Long, most: UInt): ByteArray {
            if (stopped) throw YtmStopped.Failed("stopped")
            val from = at.coerceAtMost(bytes.size.toLong()).toInt()
            return bytes.copyOfRange(from, minOf(bytes.size.toLong(), from + most.toLong()).toInt()).also { asked.addAndGet(it.size) }
        }
        override fun stop() { stopped = true }
        override fun destroy() {}
        override fun close() {}
    }

    private companion object { const val FPS = 24 }
}
