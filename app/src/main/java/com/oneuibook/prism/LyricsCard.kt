package com.oneuibook.prism

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.io.File
import java.io.FileOutputStream

/**
 * A picture of a few lyric lines with the song's cover, title and artist, to share (F1, user 2026-12-01). The colours
 * come from the cover, darkened so the white lines always read.
 */
object LyricsCard {
    const val W = 1080
    private const val PAD = 84
    /** At most this many lines go on a card. */
    const val MAX_LINES = 4

    /** The lines from [start] on (blank ones skipped), at most [MAX_LINES]. Pure, for tests. */
    @JvmStatic
    fun pick(all: List<String>, start: Int): List<String> {
        val out = ArrayList<String>()
        var i = maxOf(0, start)
        while (i < all.size && out.size < MAX_LINES) {
            val s = all[i].trim()
            if (s.isNotEmpty()) out.add(s)
            i++
        }
        return out
    }

    /** The cover's average colour, darkened to sit under white text (no cover: a dark grey). */
    @JvmStatic
    fun backdrop(art: Bitmap?): Int {
        if (art == null) return 0xFF2A2A2E.toInt()
        val px = try { Bitmap.createScaledBitmap(art, 1, 1, true).getPixel(0, 0) } catch (_: Exception) { return 0xFF2A2A2E.toInt() }
        val k = 0.55f
        return Color.rgb((Color.red(px) * k).toInt(), (Color.green(px) * k).toInt(), (Color.blue(px) * k).toInt())
    }

    @JvmStatic
    fun render(title: String?, artist: String?, art: Bitmap?, lines: List<String>): Bitmap {
        val inner = W - 2 * PAD
        val lineTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Ui.heavy; textSize = 66f; color = Color.WHITE
        }
        val layouts = lines.map {
            StaticLayout.Builder.obtain(it, 0, it.length, lineTp, inner).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.08f).build()
        }
        val gap = 30
        val head = 168
        val textH = layouts.sumOf { it.height } + gap * maxOf(0, layouts.size - 1)
        val h = PAD + head + 64 + textH + 64 + 40 + PAD
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = backdrop(art)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), bg, blend(bg, Color.BLACK, 0.35f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), h.toFloat(), p)
        p.shader = null
        // cover, rounded
        val cover = RectF(PAD.toFloat(), PAD.toFloat(), (PAD + head).toFloat(), (PAD + head).toFloat())
        if (art != null) {
            val sh = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val m = Matrix()
            val s = maxOf(head / art.width.toFloat(), head / art.height.toFloat())
            m.setScale(s, s)
            m.postTranslate(cover.left + (head - art.width * s) / 2f, cover.top + (head - art.height * s) / 2f)
            sh.setLocalMatrix(m)
            p.shader = sh
            c.drawRoundRect(cover, 28f, 28f, p)
            p.shader = null
        } else {
            p.color = 0x33FFFFFF
            c.drawRoundRect(cover, 28f, 28f, p)
        }
        // title and artist beside it
        val tx = cover.right + 36f
        val tw = (W - PAD - tx).toInt()
        val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.bold; textSize = 46f; color = Color.WHITE }
        val subTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.medium; textSize = 38f; color = 0xB3FFFFFF.toInt() }
        val t1 = TextUtils.ellipsize(title ?: "", titleTp, tw.toFloat(), TextUtils.TruncateAt.END).toString()
        val t2 = TextUtils.ellipsize(artist ?: "", subTp, tw.toFloat(), TextUtils.TruncateAt.END).toString()
        c.drawText(t1, tx, cover.centerY() - 8f, titleTp)
        c.drawText(t2, tx, cover.centerY() + 46f, subTp)
        // the lines
        var y = (PAD + head + 64).toFloat()
        for (l in layouts) {
            c.save()
            c.translate(PAD.toFloat(), y)
            l.draw(c)
            c.restore()
            y += l.height + gap
        }
        // the app's name at the foot
        val footTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.semibold; textSize = 32f; color = 0x99FFFFFF.toInt() }
        c.drawText("Siren", PAD.toFloat(), (h - PAD).toFloat(), footTp)
        return bmp
    }

    private fun blend(a: Int, b: Int, k: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())

    /** Draws the card, saves it in the share folder, and opens the share sheet with it. */
    @JvmStatic
    fun share(a: Activity, title: String?, artist: String?, art: Bitmap?, lines: List<String>) {
        if (lines.isEmpty()) return
        val bmp = render(title, artist, art, lines)
        val f = File(ShareProvider.dir(a), "lyrics.png")
        try {
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Exception) {
            Player.toast(R.string.action_failed)
            return
        }
        val u = ShareProvider.uriFor(a, f.name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, u)
            putExtra(Intent.EXTRA_TEXT, listOfNotNull(title, artist).joinToString(" · "))
            clipData = ClipData.newRawUri("lyrics", u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { a.startActivity(Intent.createChooser(send, a.getString(R.string.lyrics_share))) } catch (_: Exception) { Player.toast(R.string.action_failed) }
    }

    /** Shares a link to a Spotify song, album, playlist, artist or episode as text (title, then the link). */
    @JvmStatic
    fun shareLink(c: Context, uri: String?, title: String?, subtitle: String?) {
        val url = webUrl(uri) ?: return
        val text = listOfNotNull(title?.takeIf { it.isNotBlank() }, subtitle?.takeIf { it.isNotBlank() }).joinToString(" · ")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, if (text.isEmpty()) url else "$text\n$url")
            if (c !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try { c.startActivity(Intent.createChooser(send, c.getString(R.string.share)).apply { if (c !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
        catch (_: Exception) { Player.toast(R.string.action_failed) }
    }

    /** "spotify:track:ID" → "https://open.spotify.com/track/ID" (also album, playlist, artist, show, episode); else null. */
    @JvmStatic
    fun webUrl(uri: String?): String? {
        if (uri == null || !uri.startsWith("spotify:")) return null
        val parts = uri.split(":")
        if (parts.size < 3) return null
        val type = parts[parts.size - 2]
        val id = parts[parts.size - 1]
        if (type !in setOf("track", "album", "playlist", "artist", "show", "episode", "audiobook")) return null
        if (!Regex("^[A-Za-z0-9]{10,40}$").matches(id)) return null
        return "https://open.spotify.com/$type/$id"
    }
}
