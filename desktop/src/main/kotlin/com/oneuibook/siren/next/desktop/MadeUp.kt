package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.Random
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Music of nobody's, for the build's walk through the app ([Tour]) and the pictures CI takes of it ([Shots]). */
internal object MadeUp {
    /** Puts [songs] songs with covers into [out], has [app] read them, and gives every song the same lyrics. */
    suspend fun into(app: PcApp, out: File, songs: Int) {
        out.mkdirs()
        val sound = File(out, "sound.wav").also { writeTestWav(it.path) }
        val albums = maxOf(5, songs / 12)
        for (n in 1..songs) File(out, "songs/Siren/Album ${(n - 1) % albums + 1}").run {
            if (mkdirs()) ImageIO.write(if (n <= SHAPES) shapes(n) else cover(n / albums.toFloat()), "png", File(this, "cover.png"))
            val song = File(this, "%02d - Song %d.wav".format((n - 1) / albums + 1, n))
            // (one file by many names: five hundred of them would be a gigabyte)
            runCatching { Files.createLink(song.toPath(), sound.toPath()) }.onFailure { sound.copyTo(song, overwrite = true) }
        }
        withContext(Dispatchers.Main) { app.lyrics = LyricsStore(File(out, "lyrics"), Executors.newSingleThreadExecutor { r -> Thread(r).apply { isDaemon = true } }, { _, _ ->
            Lyrics(List(40) { i -> Line(i * 1500L, i * 1500L + 1400, "Line $i of the song", trans = "노래의 $i 번째 줄") }, true, "tour")
        }) }
        app.folders.useFolders(listOf(File(out, "songs").path))
        for (i in 1..600) { if (app.folders.state.value.songs.size >= songs && app.folders.scan.value.unread == null) break; delay(100) }
    }

    /** The first albums' covers are as covers are: a dark one, a bright one, one full of small things. */
    const val SHAPES = 3
    private fun shapes(n: Int) = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB).also { b ->
        b.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            fun c(rgb: Int) { paint = Color(rgb) }
            when (n) {
                1 -> { c(0x0B0D14); fillRect(0, 0, 600, 600); c(0xE8C46A); fillOval(330, 90, 150, 150); c(0x1B2338); fillPolygon(intArrayOf(0, 210, 380, 600, 600, 0), intArrayOf(430, 250, 420, 300, 600, 600), 6); c(0x2C3A5C); fillRect(0, 520, 600, 80) }
                2 -> { c(0xF7F3EA); fillRect(0, 0, 600, 600); c(0xF2B8A0); fillOval(-60, 260, 380, 380); c(0xFFD65C); fillRect(300, 60, 220, 330); c(0x7FB7D6); fillOval(360, 330, 200, 200) }
                else -> {
                    c(0x3A2A5E); fillRect(0, 0, 600, 600)
                    val r = Random(7)
                    repeat(900) { paint = Color.getHSBColor(r.nextFloat(), 0.55f, 0.55f + r.nextFloat() * 0.45f); val s = 6 + r.nextInt(46); if (it % 2 == 0) fillOval(r.nextInt(600), r.nextInt(600), s, s) else fillRect(r.nextInt(600), r.nextInt(600), s, s / 3 + 2) }
                }
            }
        }
    }

    private fun cover(hue: Float) = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB).also { b ->
        b.createGraphics().apply {
            paint = GradientPaint(0f, 0f, Color.getHSBColor(hue, 0.7f, 0.9f), 600f, 600f, Color.getHSBColor(hue + 0.15f, 0.8f, 0.4f))
            fillRect(0, 0, 600, 600)
        }
    }
}
