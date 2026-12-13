package com.oneuibook.siren.next.lyrics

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
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.oneuibook.siren.next.ShareProvider
import java.io.File
import java.io.FileOutputStream

/**
 * A picture of a few lyric lines with the song's cover, title and artist, to share (old LyricsCard, F1, user 2026-12-01;
 * same sizes and colours). The colours come from the cover, darkened so the white lines always read. Next has no Ui
 * typefaces: the system sans at the same weights.
 */
object LyricsCard {
    const val W = 1080
    private const val PAD = 84
    /** At most this many lines go on a card. */
    const val MAX_LINES = 4
    /** The sheet's rows: from two lines before the sung one, at most this many. */
    const val ROWS = 10
    /** A row's label is cut at this length. */
    const val LABEL = 48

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

    /** The sheet's rows (old shareLyricsMenu): (line index, label) from [at] − 2, blank lines skipped, at most [ROWS]. */
    @JvmStatic
    fun rows(all: List<String>, at: Int): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        var i = maxOf(0, at - 2)
        while (i < all.size && out.size < ROWS) {
            val s = all[i].trim()
            if (s.isNotEmpty()) out.add(i to if (s.length > LABEL) s.substring(0, LABEL - 1) + "…" else s)
            i++
        }
        return out
    }

    /** The lines a card is made from: each line's text, the borrowed-timing note left out (blank, so indices stay). */
    @JvmStatic
    fun texts(r: Lyrics): List<String> = r.lines.map { if (it.note) "" else it.text }

    /** The cover's average colour, darkened to sit under white text (no cover: a dark grey). */
    @JvmStatic
    fun backdrop(art: Bitmap?): Int {
        if (art == null) return 0xFF2A2A2E.toInt()
        val px = try { Bitmap.createScaledBitmap(art, 1, 1, true).getPixel(0, 0) } catch (_: Exception) { return 0xFF2A2A2E.toInt() }
        val k = 0.55f
        return Color.rgb((Color.red(px) * k).toInt(), (Color.green(px) * k).toInt(), (Color.blue(px) * k).toInt())
    }

    private fun face(w: Int): Typeface = Typeface.create(Typeface.DEFAULT, w, false)

    @JvmStatic
    fun render(title: String?, artist: String?, art: Bitmap?, lines: List<String>): Bitmap {
        val inner = W - 2 * PAD
        val lineTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(900); textSize = 66f; color = Color.WHITE }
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
        val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(700); textSize = 46f; color = Color.WHITE }
        val subTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(500); textSize = 38f; color = 0xB3FFFFFF.toInt() }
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
        val footTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(600); textSize = 32f; color = 0x99FFFFFF.toInt() }
        c.drawText("Siren", PAD.toFloat(), (h - PAD).toFloat(), footTp)
        return bmp
    }

    private fun blend(a: Int, b: Int, k: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())

    /** Draws the card into the share folder (cache/share/lyrics.png); null when it can't be written. Off the main thread. */
    @JvmStatic
    fun write(c: Context, title: String?, artist: String?, art: Bitmap?, lines: List<String>): File? {
        if (lines.isEmpty()) return null
        val f = File(ShareProvider.dir(c), "lyrics.png")
        return try {
            val bmp = render(title, artist, art, lines)
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f
        } catch (_: Exception) { null }
    }

    /** The share sheet for a card [write] made (read grant on the one picture only). */
    @JvmStatic
    fun intent(c: Context, f: File, title: String?, artist: String?, chooserTitle: String): Intent {
        val u = ShareProvider.uriFor(c, f.name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, u)
            putExtra(Intent.EXTRA_TEXT, listOfNotNull(title, artist).joinToString(" · "))
            clipData = ClipData.newRawUri("lyrics", u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, chooserTitle)
    }
}
