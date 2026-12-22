package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Pictures of the browse pages (covers, artist photos, avatars): https only, kept on disk and in memory, decoded no
 * bigger than asked. The player's own covers stay with its art store.
 */
object Images {
    private val mem = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val io = ThreadPoolExecutor(4, 4, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue())
    private val main = Handler(Looper.getMainLooper())
    /** One asked for a picture on its way ([load]), to take back with [cancel]. */
    class Ticket internal constructor(internal val key: String, internal val done: (ImageBitmap?) -> Unit)
    /** A picture on its way: its work, and who asked for it. */
    private class Coming(val work: Runnable, val asked: MutableList<Ticket>)
    private val waiting = HashMap<String, Coming>()
    @Volatile var dir: File? = null
    /** Tests answer from here instead of the network. */
    @Volatile var fetch: (String) -> ByteArray? = ::download
    /** Pictures of the songs on this device (local/LocalArt keys), at most the given size a side. */
    @Volatile var local: ((String, Int) -> Bitmap?)? = null

    /**
     * 3.3.0 E5 (user card 12-20 01:54 KST "재생 표시 전부 + 앨범 목록"): an album picture's address as the cover the user
     * gave the album (an on-device key, MyMotionStore.albumCover), read in its place everywhere; null: the address itself.
     */
    @Volatile var swap: ((String) -> String?)? = null

    /** Counts the user's cover changes: the pictures shown ([Art]) are asked again. */
    var version by mutableStateOf(0)

    private fun swapped(url: String): String = swap?.let { f -> runCatching { f(url) }.getOrNull() } ?: url

    fun cached(url: String, px: Int): ImageBitmap? = mem.get(key(swapped(url), px))

    /** Settings > Storage > clear: the pictures in memory go too. */
    fun clearMemory() = mem.evictAll()

    private fun key(url: String, px: Int) = url + "#" + bucket(px)
    private fun bucket(px: Int) = when { px <= 160 -> 160; px <= 320 -> 320; px <= 640 -> 640; else -> 1280 }

    /** [done] runs on the main thread (null: no picture). Returns what [cancel] takes; null: it was in memory. */
    fun load(asked: String, px: Int, done: (ImageBitmap?) -> Unit): Ticket? {
        val url = swapped(asked)
        val k = key(url, px)
        mem.get(k)?.let { done(it); return null }
        val t = Ticket(k, done)
        val work = Runnable {
            val b = runCatching {
                if (com.oneuibook.siren.next.local.LocalArt.isLocal(url)) local?.invoke(url, bucket(px))?.asImageBitmap()
                else decode(bytes(url) ?: return@runCatching null, bucket(px))
            }.getOrNull()
            if (b != null) mem.put(k, b)
            main.post { synchronized(waiting) { waiting.remove(k) }?.asked?.forEach { it.done(b) } }
        }
        synchronized(waiting) {
            val c = waiting[k]
            if (c != null) c.asked += t else { waiting[k] = Coming(work, mutableListOf(t)); io.execute(work) }
        }
        return t
    }

    /**
     * The one that asked no longer wants its picture (search speed plan R11: rows scrolled or typed away kept their places
     * before the ones now on the screen): not fetched when nobody else asked for it and it has not begun. The others keep
     * their order.
     */
    fun cancel(t: Ticket) = synchronized(waiting) {
        val c = waiting[t.key]
        if (c != null && c.asked.remove(t) && c.asked.isEmpty() && io.remove(c.work)) waiting.remove(t.key)
    }

    /** A picture's bytes, from the disk copy when there is one (else fetched and kept). Off the main thread. */
    fun bytes(url: String): ByteArray? {
        if (!url.startsWith("https://")) return null
        val d = dir
        val f = d?.let { File(it, sha1(url)) }
        if (f != null && f.isFile && f.length() > 0) return f.readBytes()
        // (a YouTube video's largest picture is not there for every video: the next one down then, b106)
        val b = com.oneuibook.siren.next.ytm.YtmArt.steps(url).firstNotNullOfOrNull { fetch(it) } ?: return null
        if (f != null) runCatching { d.mkdirs(); val t = File(d, f.name + ".tmp"); t.writeBytes(b); t.renameTo(f) }
        return b
    }

    private fun decode(b: ByteArray, px: Int): ImageBitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= px) s *= 2
        val bm: Bitmap = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        return bm.asImageBitmap()
    }

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** The largest picture fetched (upstream Prism A1B8 Img: 12 MB); a bigger answer is dropped, not kept. */
    const val MAX_BYTES = 12 * 1024 * 1024

    private fun download(url: String): ByteArray? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 8000
        c.readTimeout = 15000
        try {
            if (c.responseCode != 200 || c.contentLengthLong > MAX_BYTES) null else c.inputStream.use { capped(it) }
        } finally { c.disconnect() }
    }.getOrNull()

    /** [input] read whole, or null once it passes [max] bytes (a server that sends no length or a wrong one). */
    fun capped(input: java.io.InputStream, max: Int = MAX_BYTES): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) return null
            out.write(buf, 0, n)
        }
    }
}

/**
 * A cover or photo filling [modifier]'s box, clipped to [shape]; until it comes (or without one) the placeholder tint
 * with the icon [glyph] in the middle (old Img.ArtView).
 */
@Composable
fun Art(url: String?, modifier: Modifier, shape: Shape, px: Int = 320, glyph: BIcon? = BIcon.NOTE, rim: Boolean = false) {
    val look = LocalLook.current
    val v = Images.version
    var img by remember(url, px, v) { mutableStateOf(url?.let { Images.cached(it, px) }) }
    if (url != null && img == null) DisposableEffect(url, px, v) {
        var live = true
        val t = Images.load(url, px) { if (live) img = it }
        onDispose { live = false; if (t != null) Images.cancel(t) }
    }
    var m = modifier.clip(shape).background(look.placeholder)
    if (rim) m = m.border(0.7.dp, look.coverRim, shape)
    Box(m, contentAlignment = Alignment.Center) {
        val i = img
        if (i != null) Image(i, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        else if (glyph != null) Icon(glyph, look.text3, Modifier.fillMaxSize(0.4f))
    }
}
