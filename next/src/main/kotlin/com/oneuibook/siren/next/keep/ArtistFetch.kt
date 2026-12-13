package com.oneuibook.siren.next.keep

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.browse.Images
import java.io.ByteArrayOutputStream

/**
 * One artist's record made or brought up to date (ARTIST_PAGE_PLAN K1, K2, L6): Spotify's photo kept with the colours
 * taken from it, and, when Apple's look is on and the record is due, Apple's photo, logo and colours. Blocking, off the
 * main thread.
 */
object ArtistFetch {
    /** The last look-up's outcome, for the self-test's `artist art:` line. */
    @Volatile var last: String = "not asked since the app started"

    /** (2.0.0 b68 item 17 R6) The last look-up's steps and how long each took, for the self-test. */
    @Volatile var lastTimes: String = "none since the app started"

    /** Preview width (px) of the record's photo. */
    const val THUMB_PX = 24

    private fun decode(b: ByteArray, maxSide: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
        return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    /** A photo's preview: [THUMB_PX] wide, its own shape, JPEG, base64 (about 700 bytes); empty when it does not decode. */
    fun thumb(b: ByteArray): String {
        val bm = decode(b, 128) ?: return ""
        val w = THUMB_PX; val h = maxOf(1, Math.round(THUMB_PX.toFloat() * bm.height / bm.width))
        val s = Bitmap.createScaledBitmap(bm, w, h, true)
        val out = ByteArrayOutputStream()
        s.compress(Bitmap.CompressFormat.JPEG, 70, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** A preview back as a picture (null: none). */
    fun thumbBitmap(t: String): Bitmap? = if (t.isEmpty()) null else runCatching {
        val b = Base64.decode(t, Base64.NO_WRAP); BitmapFactory.decodeByteArray(b, 0, b.size)
    }.getOrNull()

    /**
     * The page colours of a photo without Apple's (plan L6): the background = the photo's foot (its lowest quarter's mean,
     * what the photo melts into), the accent = its most colourful corner.
     */
    fun colours(bm: Bitmap): Pair<Int, Int> {
        val s = Bitmap.createScaledBitmap(bm, 8, 8, true)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (y in 6 until 8) for (x in 0 until 8) { val c = s.getPixel(x, y); r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255; n++ }
        val bg = (0xFF000000.toInt()) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        val corners = CoverPalette.corners(bm)
        val key = corners.maxBy { val h = CoverPalette.hsv(it); h[1] * h[2] }
        return bg to key
    }

    /** The top edge of a photo is light (status bar icons dark over it, plan C3). */
    fun topLight(bm: Bitmap): Boolean {
        val s = Bitmap.createScaledBitmap(bm, 8, 8, true)
        var l = 0.0
        for (x in 0 until 8) l += com.oneuibook.siren.next.browse.AlbumWash.lum(s.getPixel(x, 0))
        return l / 8 > 0.4
    }

    /** (R1) Titles known for an artist before its page has Spotify's lists: the playing song's and its record's (R5). */
    private val hints = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    fun hint(id: String, titles: Collection<String>) {
        if (id.isEmpty()) return
        if (hints.size > 200) hints.clear()
        hints[id] = (titles.filter { it.isNotEmpty() } + hints[id].orEmpty()).distinct().take(20)
    }

    fun hints(id: String): List<String> = hints[id].orEmpty()

    /** One look-up per artist at a time (the page and the playing song's look-ahead, R5, may ask for the same one). */
    private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()

    /**
     * [id]'s record brought up to date: [spotUrl] (Spotify's photo) kept with its colours when new; with [apple] on and
     * the record due (or its kept photo gone), Apple asked with [titles] (the artist's songs and records on Spotify) in
     * [country]'s store, its pictures [px] wide (R4). Returns the record as kept.
     *
     * (2.0.0 b68 item 17 R2) Kept, and given to [step], at each stage rather than once at the end: Spotify's photo as it
     * comes; Apple's colours and head shape the moment its page is read (drawn over Spotify's photo, [ArtistLook.shown]);
     * then its photo and its logo, each as it comes. Only the photo's arrival marks Apple asked ([ArtistKeep.Rec.appleAt]):
     * a look-up that stops before it is asked again the next time.
     *
     * (R1) [final] false: asked before the page has all its titles and the artist's own name, so Apple's "not this
     * artist" is not kept (the page asks again once everything is in).
     */
    fun refresh(keep: ArtistKeep, id: String, name: String, titles: Collection<String>, spotUrl: String?, country: String, apple: Boolean,
                now: Long = System.currentTimeMillis(), px: ArtistArt.Px = ArtistArt.Px(), final: Boolean = true,
                who: String = "my artists ahead", waited: Long = -1L,
                step: (ArtistKeep.Rec) -> Unit = {}): ArtistKeep.Rec? = synchronized(locks.getOrPut(id) { Any() }) {
        // (R6) [who] asked, [waited] ms after the page opened (-1: not a page)
        val times = ArtistArt.Times()
        var r = keep.get(id) ?: ArtistKeep.Rec(id, name, seen = now)
        if (name.isNotEmpty()) r = r.copy(name = name)
        // (the page's "opened" time may have moved meanwhile: kept as it is)
        fun save(hero: ByteArray? = null, logo: ByteArray? = null, spot: ByteArray? = null) {
            keep.get(id)?.let { k -> if (k.seen > r.seen) r = r.copy(seen = k.seen) }
            keep.put(r, hero, logo, spot)
            keep.get(id)?.let(step)
        }
        var saved = false
        if (spotUrl != null && (r.spotUrl != spotUrl || keep.file(id, ArtistKeep.SPOT) == null)) {
            val b = runCatching { Images.bytes(spotUrl) }.getOrNull()
            val bm = b?.let { decode(it, 256) }
            if (b != null && bm != null) {
                val (bg, key) = colours(bm)
                r = r.copy(spotUrl = spotUrl, spotBg = bg, spotKey = key, spotThumb = thumb(b))
                save(spot = b); saved = true
                times.mark("Spotify photo")
            }
        }
        val lost = r.found && keep.file(id, ArtistKeep.HERO) == null
        if (apple && (keep.due(r, now) || lost)) {
            val o = ArtistArt.find(name.ifEmpty { r.name }, country, titles, px, times)
            last = (name.ifEmpty { r.name }) + ": " + o.line()
            val f = o.found
            if (f != null) {
                val hp = f.hero
                val lp = f.logo
                // (R3) the photo and the logo come side by side
                val hf = hp?.let { ArtistArt.async { ArtistArt.picture(it.url) } }
                val lf = lp?.let { ArtistArt.async { ArtistArt.picture(it.url) } }
                // (R2) the page's colours and shape at once; the photo kept so far stays until the new one is in
                r = r.copy(found = true, appleId = f.appleId, page = f.page, bg = f.bg, key = f.key, text1 = f.text1, motion = f.motion, motionAspect = f.motionAspect,
                    pageRead = ArtistKeep.PAGE_READ, shape = if (f.wide) ArtistKeep.SHAPE_WIDE else ArtistKeep.SHAPE_ROUND)
                save(); saved = true
                times.mark("colours drawn")
                val h = with(ArtistArt) { hf?.answer() }
                if (hp != null && h != null) {
                    r = r.copy(appleAt = now, heroW = hp.w, heroH = hp.h, thumb = thumb(h), heroUrl = hp.url)
                    save(hero = h)
                    times.mark("photo drawn")
                } else last += " (photo not downloaded)"
                val lb = with(ArtistArt) { lf?.answer() }
                r = r.copy(logoW = if (lb != null) lp!!.w else 0, logoH = if (lb != null) lp!!.h else 0, logoUrl = if (lb != null) lp!!.url else "")
                save(logo = lb ?: ByteArray(0))
                times.mark(if (lb != null) "logo drawn" else "no logo")
            } else if (o.none && !final) {
                // (R1) asked early, with some of the titles or a name not yet the artist's own: not kept as "none"
                last += " (early, not kept)"
            } else if (o.none) {
                r = r.copy(appleAt = now, found = false, appleId = "", page = "", heroW = 0, heroH = 0, logoW = 0, logoH = 0, thumb = "", motion = "",
                    shape = ArtistKeep.SHAPE_UNKNOWN)
                save(hero = ByteArray(0), logo = ByteArray(0)); saved = true
            }
        }
        if (!saved) save()
        val did = times.line()
        if (did.isNotEmpty()) lastTimes = "$who, ${name.ifEmpty { r.name }}" + (if (waited >= 0) ", asked $waited ms after the page opened" else "") +
            (if (!final) " (early)" else "") + ": " + did
        keep.get(id)
    }
}
