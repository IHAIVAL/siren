package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors
import javax.imageio.ImageIO

/** Music of nobody's, for the build's walk through the app ([Tour]) and the pictures CI takes of it ([Shots]). */
internal object MadeUp {
    /** Puts [songs] songs with covers into [out], has [app] read them, and gives every song the same lyrics. */
    suspend fun into(app: PcApp, out: File, songs: Int) {
        out.mkdirs()
        val sound = File(out, "sound.wav").also { writeTestWav(it.path) }
        val albums = maxOf(5, songs / 12)
        for (n in 1..songs) File(out, "songs/Siren/Album ${(n - 1) % albums + 1}").run {
            if (mkdirs()) ImageIO.write(cover(n / albums.toFloat()), "png", File(this, "cover.png"))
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

    private fun cover(hue: Float) = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB).also { b ->
        b.createGraphics().apply {
            paint = GradientPaint(0f, 0f, Color.getHSBColor(hue, 0.7f, 0.9f), 600f, 600f, Color.getHSBColor(hue + 0.15f, 0.8f, 0.4f))
            fillRect(0, 0, 600, 600)
        }
    }
}
