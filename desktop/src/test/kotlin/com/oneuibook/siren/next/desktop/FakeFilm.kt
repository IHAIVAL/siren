package com.oneuibook.siren.next.desktop

import android.graphics.Bitmap
import android.os.SystemClock
import com.oneuibook.siren.next.core.ffi.FilmWant
import com.oneuibook.siren.next.core.ffi.NoHandle
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmPicture
import com.oneuibook.siren.next.core.ffi.YtmStopped
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.SongPlace
import com.oneuibook.siren.next.ytm.YtmPlayer
import com.sun.jna.Pointer
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO

/**
 * Songs of YouTube Music's that are videos, with a video made up for each: [picture], as large as it is asked for, 25 a second by the
 * song's clock. Their covers are the middle square of [still].
 */
class FakeFilm(private val app: PcApp, private val w: Int = 1280, private val h: Int = 720, private val still: BufferedImage, private val picture: (w: Int, h: Int, ms: Long) -> IntArray) {
    /** How many are open now, how many ever were; the sizes they were asked for and drawn in. */
    val open = AtomicInteger()
    val opened = AtomicInteger()
    val wants = CopyOnWriteArrayList<FilmWant>()
    val sizes = CopyOnWriteArrayList<Pair<Int, Int>>()
    val said = CopyOnWriteArrayList<Int>()
    /** None of them comes. */
    @Volatile var broken = false
    /** Those that came end here. */
    @Volatile var cut = false

    /** The song [id] is a video but where it begins with "a". */
    fun song(id: String, title: String = "노래 $id") = Track(TrackId.of(Source.YTM, id), title, "가수", "앨범", 200_000, art(id))
    private val covers = File(app.cacheDir, "film").apply { mkdirs() }
    private val square = still.getSubimage((still.width - still.height) / 2, 0, still.height, still.height)
    private fun art(id: String) = File(covers, "$id.png").apply { if (!exists()) ImageIO.write(square, "png", this) }.toURI().toString().replace("file:/", "file:///")
    private fun mine(url: String) = "/film/" in url

    /** In the place of the app's own. On the window's thread. */
    fun into(): SongVideos {
        val local = app.art.local
        app.art.local = { if (mine(it)) square.android() else local?.invoke(it) }
        app.art.wideOf = { if (mine(it)) still.android() else null }
        lateinit var videos: SongVideos
        videos = SongVideos(app.prefs, { it.id.source == Source.YTM && !it.id.local.startsWith("a") }, { clip ->
            YtmPlayer(clip, object : YtmPlayer.Host {
                override fun place(): SongPlace? = app.store.value.let { s -> if (s.track?.id != clip.id) null else SongPlace(s.playback.heardAt(SystemClock.elapsedRealtime()), s.playback.playing, s.playback.seekMark) }
                override fun askPlace() {}
                override fun most() = YtmPlayer.MOST
                override fun lost() = videos.lost(clip.id)
                override fun film() = Bytes()
                override fun pictures(film: YtmFilm) = PcPictures(CoreFilm(film), ::place) { Pictures() }
                override val vp9 = false
                override val h264 = 1080
            })
        }, { app.art.wide(it) }, { said += it }).apply { metered = false }
        app.videos = videos
        return videos
    }

    private fun BufferedImage.android(): Bitmap = IntArray(width * height).let { px -> getRGB(0, 0, width, height, px, 0, width); Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888) }

    private inner class Bytes : YtmFilm(NoHandle) {
        override fun open(want: FilmWant): YtmPicture {
            wants += want
            if (broken) throw YtmStopped.Failed("none")
            return YtmPicture(1080, w, h, "made up")
        }
        override fun size() = 1000L
        override fun read(at: Long, most: UInt) = ByteArray(0)
        override fun stop() {}
        override fun destroy() {}
        override fun close() {}
    }

    private inner class Pictures : ClipPictures {
        private var n = -1L
        init { open.incrementAndGet(); opened.incrementAndGet() }
        override val w get() = this@FakeFilm.w
        override val h get() = this@FakeFilm.h
        override fun next(): Long { if (cut) throw java.io.IOException("made up: HTTP 403"); return ++n * EVERY }
        override fun seek(ms: Long) { n = ms / EVERY - 1 }
        override fun draw(at: Long, pitch: Int, w: Int, h: Int) {
            sizes += w to h
            val px = picture(w, h, n * EVERY)
            for (y in 0 until h) Pointer(at).write(y.toLong() * pitch, px, y * w, w)
        }
        override fun close() { open.decrementAndGet() }
    }

    companion object {
        const val EVERY = 40L
        /** All of one colour. */
        fun of(colour: Int): (Int, Int, Long) -> IntArray = { w, h, _ -> IntArray(w * h) { colour } }
        /** [pic] with a white bar that goes across it once in four seconds. */
        fun of(pic: BufferedImage): (Int, Int, Long) -> IntArray {
            var last: Triple<Int, Int, IntArray>? = null
            return { w, h, ms ->
                val px = last?.takeIf { it.first == w && it.second == h }?.third ?: BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
                    createGraphics().run { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); drawImage(pic, 0, 0, w, h, null); dispose() }
                }.getRGB(0, 0, w, h, null, 0, w).also { last = Triple(w, h, it) }
                val x = ((ms % 4000) * w / 4000).toInt()
                px.clone().also { for (y in 0 until h) for (d in 0 until maxOf(2, w / 200)) if (x + d < w) it[y * w + x + d] = -1 }
            }
        }
    }
}
