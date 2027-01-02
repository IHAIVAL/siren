package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.wire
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
import androidx.compose.runtime.NonRestartableComposable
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import java.io.File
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
    class Ticket internal constructor(internal val key: String, /** Not on the screen, so far as is known ([seen]). */ @Volatile internal var ahead: Boolean, internal val done: (ImageBitmap?) -> Unit)
    /** A picture on its way: its work, who asked for it, and whether it is put off until the pages rest. */
    private class Coming(val work: Runnable, val asked: MutableList<Ticket>) { var parked = false }
    private val waiting = HashMap<String, Coming>()
    @Volatile var dir: File? = null
    /** Tests answer from here instead of the network; null: the core's own client. */
    @Volatile var fetch: ((String) -> ByteArray?)? = null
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

    /**
     * [done] runs on the main thread (null: no picture). Returns what [cancel] takes; null: it was in memory. [ahead]: for
     * something not on the screen yet, which waits while a page is on its way (docs/ALBUM_STUTTER_PLAN.md S4) unless it
     * turns out to be there ([seen]).
     */
    fun load(asked: String, px: Int, ahead: Boolean = false, done: (ImageBitmap?) -> Unit): Ticket? {
        val url = swapped(asked)
        val k = key(url, px)
        mem.get(k)?.let { done(it); return null }
        val t = Ticket(k, ahead, done)
        val work = Runnable {
            if (park(k)) return@Runnable
            // (3.15.0: not while the player comes over the pages, look/Moving)
            com.oneuibook.siren.next.look.Moving.awaitCovered()
            val b = runCatching {
                if (com.oneuibook.siren.next.local.LocalArt.isLocal(url)) local?.invoke(url, bucket(px))?.asImageBitmap()
                else decode(bytes(url) ?: return@runCatching null, bucket(px))
            }.getOrNull()
            if (b != null) mem.put(k, b)
            HomeMeter.picture(b != null)
            main.post { synchronized(waiting) { waiting.remove(k) }?.asked?.forEach { it.done(b) } }
        }
        synchronized(waiting) {
            val c = waiting[k]
            if (c != null) { c.asked += t; if (!ahead) go(c) } else { waiting[k] = Coming(work, mutableListOf(t)); io.execute(work) }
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
        if (c != null && c.asked.remove(t) && c.asked.isEmpty() && (c.parked || io.remove(c.work))) { c.parked = false; waiting.remove(t.key) }
    }

    /** What [t] was asked for is on the screen. */
    fun seen(t: Ticket) { t.ahead = false; synchronized(waiting) { waiting[t.key]?.let(::go) } }

    /** Whether the picture [k] is put off: a page is on its way, and nothing on the screen wants it. */
    private fun park(k: String): Boolean = synchronized(waiting) {
        val c = waiting[k] ?: return false
        if (!com.oneuibook.siren.next.look.Moving.paging || c.asked.any { !it.ahead }) return false
        c.parked = true
        com.oneuibook.siren.next.look.Moving.atRest { synchronized(waiting) { go(c) } }
        true
    }

    private fun go(c: Coming) { if (c.parked) { c.parked = false; io.execute(c.work) } }

    /** A picture's bytes, from the disk copy when there is one (else fetched and kept). Off the main thread. */
    fun bytes(url: String): ByteArray? = CoreNet.pictures(fetch).picture(url.wire(), dir?.path?.wire())

    private fun decode(b: ByteArray, px: Int): ImageBitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= px) s *= 2
        val bm: Bitmap = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        return bm.asImageBitmap()
    }
}

/** The picture at [url], null until it is there; asked for as long as it is composed. */
@Composable
internal fun rememberPicture(url: String?, px: Int, /** Told once what it is for is on the screen; null: it is. */ place: PicturePlace? = null): ImageBitmap? {
    val v = Images.version
    var img by remember(url, px, v) { mutableStateOf(url?.let { Images.cached(it, px) }) }
    if (url != null && img == null) DisposableEffect(url, px, v) {
        var live = true
        val t = Images.load(url, px, ahead = place?.there == false) { if (live) img = it }
        place?.ticket = t
        onDispose { live = false; place?.ticket = null; if (t != null) Images.cancel(t) }
    }
    return img
}

/** Whether what a picture is for has been placed (a list makes its next rows ahead, and places them as they are scrolled to). */
internal class PicturePlace {
    var there = false
        private set
    var ticket: Images.Ticket? = null
    fun placed() { if (!there) { there = true; ticket?.let(Images::seen) } }
}

/**
 * A cover or photo filling [modifier]'s box, clipped to [shape]; until it comes (or without one) the placeholder tint
 * with the icon [glyph] in the middle (old Img.ArtView).
 */
@Composable
fun Art(url: String?, modifier: Modifier, shape: Shape, px: Int = 320, glyph: BIcon? = BIcon.NOTE, rim: Boolean = false, /** The picture before stays until the next one is there. */ keep: Boolean = false) {
    val place = remember { PicturePlace() }
    val now = rememberPicture(url, px, place)
    val last = remember { arrayOfNulls<ImageBitmap>(1) }
    if (now != null || url == null) last[0] = now
    ArtPicture(if (keep) last[0] else now, modifier.onPlaced { place.placed() }, shape, glyph, rim)
}

/** A picture that is there already, as [Art] shows one. */
@Composable
@NonRestartableComposable
internal fun ArtPicture(img: ImageBitmap?, modifier: Modifier, shape: Shape, glyph: BIcon? = BIcon.NOTE, rim: Boolean = false) {
    val look = LocalLook.current
    var m = modifier.clip(shape).background(look.placeholder)
    if (rim) m = m.border(0.7.dp, look.coverRim, shape)
    Box(m, contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        else if (glyph != null) Icon(glyph, look.text3, Modifier.fillMaxSize(0.4f))
    }
}
