package com.oneuibook.siren.next.car

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BIcons
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.local.LocalArt
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.FutureTask
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * The pictures of the car's lists (docs/ANDROID_AUTO_PLAN.md 5.7): Android Auto draws the lists in its own process and
 * takes a picture only from an address it can open. Not exported: an app reads only the pictures it was given one by one
 * ([give], a checked caller), by a key Siren made up. A picture's own address is never in ours, so nobody can have
 * Siren fetch one of their choosing; a key it did not give out is nothing.
 */
class CarArt : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = if (uri.pathSegments.firstOrNull() == ICONS) "image/png" else "image/jpeg"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read-only")
        val c = context ?: throw FileNotFoundException()
        val f = fileFor(c, uri)
        if (f == null) missed++ else served++
        return ParcelFileDescriptor.open(f ?: throw FileNotFoundException(), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val PICTURES = "a"
        private const val ICONS = "i"
        private const val TILE = "tile"
        private const val PLAIN = "plain"
        /** A picture's side; the car may say how large it wants them ([size]). */
        private const val PX = 480
        private const val ICON_PX = 192
        private const val KEPT = 3000
        private val KEY = Regex("^[0-9a-f]{32}$")

        /** For the self test: pictures handed over, and those asked for that were none of ours or could not be read. */
        @Volatile var served = 0; private set
        @Volatile var missed = 0; private set

        @Volatile private var px = PX
        private val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        private val known = object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(e: Map.Entry<String, String>) = size > KEPT
        }
        // (each picture asked for holds a thread of the system's while it is fetched)
        private val slots = Semaphore(4)

        fun authority(c: Context) = c.packageName + ".carart"
        private fun dir(c: Context) = File(c.cacheDir, "carart")
        private fun uri(c: Context, vararg path: String): Uri =
            Uri.Builder().scheme("content").authority(authority(c)).apply { path.forEach(::appendPath) }.build()

        /** The side the car asks its pictures to have. */
        fun size(wanted: Int) { px = if (wanted <= 0) PX else wanted.coerceIn(160, 800) }

        /** The address of [picture] for the app [to], which may read this one from now on until [forget]. */
        fun give(c: Context, picture: String, to: String): Uri {
            val key = keyOf(picture)
            synchronized(known) { known[key] = picture }
            return granted(c, uri(c, PICTURES, key), to)
        }

        /** One of the app's own icons: white alone (a tab), or on a tile (a row). */
        fun icon(c: Context, icon: BIcon, tile: Boolean, to: String): Uri = granted(c, uri(c, ICONS, if (tile) TILE else PLAIN, icon.name), to)

        private fun granted(c: Context, u: Uri, to: String): Uri {
            runCatching { c.grantUriPermission(to, u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            return u
        }

        /** The car is gone: nothing given out can be read any more, and the copies made for it are deleted. */
        fun forget(c: Context) {
            runCatching { for (p in listOf(PICTURES, ICONS)) c.revokeUriPermission(uri(c, p), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            synchronized(known) { known.clear() }
            runCatching { dir(c).deleteRecursively() }
        }

        private fun keyOf(picture: String): String =
            MessageDigest.getInstance("SHA-256").run { update(salt); digest(picture.toByteArray()) }.take(16).joinToString("") { "%02x".format(it) }

        /** The file for [u], made if need be; null: none of ours, or it could not be read. */
        internal fun fileFor(c: Context, u: Uri): File? {
            val p = u.pathSegments
            return when {
                p.size == 2 && p[0] == PICTURES && KEY.matches(p[1]) -> synchronized(known) { known[p[1]] }?.let { from -> made(c, p[1] + "-" + px + ".jpg") { picture(from, px) } }
                p.size == 3 && p[0] == ICONS && (p[1] == TILE || p[1] == PLAIN) ->
                    BIcon.entries.firstOrNull { it.name == p[2] }?.let { i -> made(c, p[1] + "-" + i.name + ".png") { drawn(i, p[1] == TILE) } }
                else -> null
            }
        }

        private fun made(c: Context, name: String, make: () -> Bitmap?): File? {
            val f = File(dir(c), name)
            if (f.isFile) return f
            slots.acquire()
            try {
                if (f.isFile) return f
                val b = runCatching(make).getOrNull() ?: return null
                f.parentFile?.mkdirs()
                val tmp = File.createTempFile("new", null, f.parentFile)
                tmp.outputStream().use { b.compress(if (name.endsWith(".png")) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 88, it) }
                return if (tmp.renameTo(f)) f else null.also { tmp.delete() }
            } catch (e: java.io.IOException) {
                return null
            } finally { slots.release() }
        }

        /** As the phone's lists show it: the user's own cover in an album's place. */
        private fun picture(of: String, px: Int): Bitmap? {
            val from = Images.swap?.let { f -> runCatching { f(of) }.getOrNull() } ?: of
            if (LocalArt.isLocal(from)) return Images.local?.invoke(from, px)
            val b = Images.bytes(from) ?: return null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
            val side = minOf(o.outWidth, o.outHeight)
            var by = 1
            while (side / (by * 2) >= px) by *= 2
            return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = by })
        }

        /** On the main thread, where the app's icons are drawn (they share one brush). */
        private fun drawn(i: BIcon, tile: Boolean): Bitmap {
            if (Looper.myLooper() == Looper.getMainLooper()) return drawnHere(i, tile)
            val f = FutureTask { drawnHere(i, tile) }
            Handler(Looper.getMainLooper()).post(f)
            return f.get(5, TimeUnit.SECONDS)
        }

        private fun drawnHere(i: BIcon, tile: Boolean): Bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            if (tile) c.drawColor(TILE_BACK)
            BIcons.draw(c, i, ICON_PX / 2f, ICON_PX / 2f, ICON_PX * if (tile) 0.5f else 0.9f, Color.WHITE)
        }
        private const val TILE_BACK = 0xFF2B2D33.toInt()
    }
}
