package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.net.HttpURLConnection
import java.net.URI
import kotlin.math.roundToInt

/** Album pictures by their key: "https://…" (Spotify's), else an album of the user's folders ([own]). Kept in memory only. */
class Covers(private val own: (String) -> ByteArray?) {
    private data class Key(val art: String, val px: Int)

    private val kept = object : LinkedHashMap<Key, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(e: Map.Entry<Key, ImageBitmap>?) = values.sumOf { it.width * it.height } > MOST_PIXELS
    }
    /** Albums without a picture, not looked at again. */
    private val none = HashSet<String>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val few = Dispatchers.IO.limitedParallelism(4)

    /** The picture of [art], its shorter side about [px]; null while it is read and when there is none. */
    @Composable fun of(art: String, px: Int): ImageBitmap? {
        val image by produceState(peek(art, px), art, px) {
            value = peek(art, px)
            if (value == null && art.isNotEmpty()) value = withContext(few) { read(art, px) }
        }
        return image
    }

    private fun peek(art: String, px: Int) = synchronized(kept) { kept[Key(art, px)] }

    fun read(art: String, px: Int): ImageBitmap? {
        peek(art, px)?.let { return it }
        if (synchronized(none) { art in none }) return null
        val web = art.startsWith("https://")
        val bytes = runCatching { if (web) fetch(art) else own(art) }.getOrNull()
        val image = bytes?.let { runCatching { small(it, px) }.getOrNull() }
        if (image == null) { if (!web) synchronized(none) { none += art }; return null }
        synchronized(kept) { kept[Key(art, px)] = image }
        return image
    }

    private fun small(bytes: ByteArray, px: Int): ImageBitmap = Image.makeFromEncoded(bytes).use { i ->
        val k = px.toFloat() / minOf(i.width, i.height)
        if (k >= 1) return i.toComposeImageBitmap()
        val (w, h) = (i.width * k).roundToInt() to (i.height * k).roundToInt()
        Surface.makeRasterN32Premul(w, h).use { s ->
            s.canvas.drawImageRect(i, Rect.makeWH(i.width.toFloat(), i.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.MITCHELL, null, true)
            s.makeImageSnapshot().use { it.toComposeImageBitmap() }
        }
    }

    companion object {
        private const val MOST_PIXELS = 24_000_000
        private const val MOST_BYTES = 8 * 1024 * 1024

        /** Where Spotify keeps its pictures. */
        fun mayFetch(url: String): Boolean = runCatching {
            val u = URI(url)
            u.scheme == "https" && u.userInfo == null && u.port == -1 && listOf("scdn.co", "spotifycdn.com").any { u.host == it || u.host.endsWith(".$it") }
        }.getOrDefault(false)

        private fun fetch(url: String): ByteArray? {
            if (!mayFetch(url)) return null
            val c = URI(url).toURL().openConnection() as HttpURLConnection
            // (another address would not be looked at)
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            return try {
                if (c.responseCode == 200) c.inputStream.use { it.readNBytes(MOST_BYTES) } else null
            } finally { c.disconnect() }
        }
    }
}
