package com.oneuibook.siren.next.desktop.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.desktop.ffi.Film
import com.oneuibook.siren.next.desktop.ffi.FilmShape
import com.oneuibook.siren.next.playback.ClipEngine
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.share.ClipTimes
import com.oneuibook.siren.next.share.FilmSound
import com.oneuibook.siren.next.share.ShareCard
import com.oneuibook.siren.next.share.ShareClip
import com.oneuibook.siren.next.share.ShareMotion
import com.oneuibook.siren.next.share.SharePart
import java.io.File
import kotlin.math.ceil
import com.oneuibook.siren.next.desktop.ffi.FilmSound as WindowsSound

/** What writes a film: Windows' own encoders. Everything waits for its result and throws when there is none. */
internal interface FilmEngine {
    /** [w] and [h] even; [fps] pictures and [bits] a second, one that needs no other every [whole] seconds; silent without [sound]. All of it by one thread. */
    fun start(to: File, w: Int, h: Int, fps: Int, bits: Int, whole: Int, sound: FilmSound?): FilmStrip
}

/** A film being written; closed before its end, what is in the file is none. */
internal interface FilmStrip : AutoCloseable {
    /** The next picture, blue, green, red and a fourth at [at] in memory with [pitch] bytes a line, shown from [us] on for [forUs]. */
    fun add(at: Long, pitch: Int, us: Long, forUs: Long)
    fun end()
}

/** desktop/native/src/filming.rs. */
internal object WindowsFilms : FilmEngine {
    override fun start(to: File, w: Int, h: Int, fps: Int, bits: Int, whole: Int, sound: FilmSound?): FilmStrip {
        val film = Film.start(to.path, FilmShape(w.toUInt(), h.toUInt(), fps.toUInt(), bits.toUInt(), whole.toUInt()),
            sound?.let { WindowsSound(it.rate.toUInt(), it.pcm, SharePart.SOUND_BITS.toUInt()) })
        return object : FilmStrip {
            override fun add(at: Long, pitch: Int, us: Long, forUs: Long) = film.add(at, pitch.toUInt(), us.toULong(), forUs.toULong())
            override fun end() = film.finish()
            override fun close() = film.close()
        }
    }
}

/**
 * The films to share (docs/SHARE_MOTION_PLAN.md, docs/SHARE_CLIP_PLAN.md), the same pictures at the same times as the phone's
 * ([ShareMotion], [ClipTimes]). Silent but for the sound of a file of the user's own (user 12-26, docs/SHARE_SOUND_PLAN.md). Blocking; "done" is told how far it is, 0..1, and may throw to stop.
 */
internal object Films {
    // (the phone's ShareVideo has the same)
    private const val BITS = 4_000_000
    private const val CLIP_BITS = 6_000_000
    private const val WHOLE_EVERY = 5
    private const val CLIP_WHOLE_EVERY = 2

    /** For the report: the last film, or why there was none. */
    @Volatile var says = ""

    /** A song's lines being sung, or a song that is heard under its picture. */
    fun write(engine: FilmEngine, to: File, m: ShareMotion, sound: FilmSound? = null, done: (Float) -> Unit) {
        val page = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(page)
        val brush = m.Brush()
        val fps = ShareMotion.FPS.toInt()
        var last: ShareMotion.Frame? = null
        film(engine, to, page, fps, SharePart.bits(BITS, m.frames * 1000L / fps), WHOLE_EVERY, sound) { show ->
            for (i in 0 until m.frames) {
                val f = m.frame(i)
                if (last?.same(f) != true) brush.draw(c, f)
                last = f
                show(i * 1_000_000L / fps)
                done((i + 1f) / m.frames)
            }
        }
    }

    /** [clip] playing in the open place of [over], as long as [ClipTimes] has it or [sound] lasts. */
    fun write(engine: FilmEngine, clips: ClipEngine, to: File, clip: Clip, over: ShareCard.Over, sound: FilmSound? = null, done: (Float) -> Unit) =
        reel(engine, clips, to, clip, over.picture.height, over.at, (sound?.ms ?: 0) * 1000, sound, done) { _, _ -> over.picture }

    /** [clip] playing under [m]'s lines, over and over for as long as they are sung. */
    fun write(engine: FilmEngine, clips: ClipEngine, to: File, clip: Clip, m: ShareMotion, sound: FilmSound? = null, done: (Float) -> Unit) {
        val b = Bitmap.createBitmap(ShareCard.W, m.plan.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val brush = m.Brush()
        var last: ShareMotion.Frame? = null
        reel(engine, clips, to, clip, m.plan.h, checkNotNull(m.clipAt), (m.length * 1e6).toLong(), sound, done) { us, times ->
            // (the last one is whole, as the first is)
            val f = m.at(if (us + 1_500_000L / times.fps >= times.endUs) m.length else us / 1e6f)
            if (last?.same(f) != true) { b.eraseColor(0); brush.draw(c, f); last = f }
            b
        }
    }

    /** [clip] at [open] of a picture [h] high, [forUs] long (0: as [ClipTimes] has it), and what [over] gives for each time over it. */
    private fun reel(engine: FilmEngine, clips: ClipEngine, to: File, clip: Clip, h: Int, open: RectF, forUs: Long, sound: FilmSound?, done: (Float) -> Unit, over: (Long, ClipTimes) -> Bitmap) {
        val facts = clips.facts(clip.file)
        check(facts.pictures > 0 && facts.ms > 0) { "an empty clip" }
        val gap = facts.ms * 1000 / facts.pictures
        val times = ClipTimes(0, facts.ms * 1000 - gap, facts.pictures, forUs)
        val page = Bitmap.createBitmap(ShareCard.W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(page)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        // (a point out on every side: the round corners over it have no edge of its own to show)
        val at = ShareClip.whole(clip, open).apply { inset(-1f, -1f) }
        film(engine, to, page, times.fps, SharePart.bits(CLIP_BITS, times.endUs / 1000), CLIP_WHOLE_EVERY, sound) { show ->
            clips.open(clip.file).use { r ->
                val picture = Bitmap.createBitmap(ceil(at.width()).toInt(), ceil(at.height()).toInt(), Bitmap.Config.ARGB_8888)
                var seen = 0
                for (round in 0 until times.rounds) {
                    var first = -1L
                    while (true) {
                        val ms = r.next()
                        if (ms < 0) break
                        if (first < 0) first = ms
                        val us = round * times.roundUs + (ms - first) * 1000
                        if (us >= times.endUs) return@film
                        if (seen++ % times.step != 0) continue
                        r.onto(picture)
                        c.drawBitmap(picture, null, at, p)
                        c.drawBitmap(over(us, times), 0f, 0f, p)
                        show(us)
                        done((us.toFloat() / times.endUs).coerceIn(0f, 1f))
                    }
                    check(first >= 0) { "no pictures" }
                }
            }
        }
    }

    private fun ClipPictures.onto(b: Bitmap) = b.memory { at, pitch -> draw(at, pitch, b.width, b.height) }

    /** [shoot] draws on [page] and has it shown from the time, us, it then gives. */
    private fun film(engine: FilmEngine, to: File, page: Bitmap, fps: Int, bits: Int, whole: Int, sound: FilmSound?, shoot: ((Long) -> Unit) -> Unit) {
        val from = System.nanoTime()
        var n = 0
        // (an odd height loses its last row, which is empty)
        engine.start(to, page.width, page.height / 2 * 2, fps, bits, whole, sound).use { s ->
            shoot { us -> n++; page.memory { at, pitch -> s.add(at, pitch, us, 1_000_000L / fps) } }
            s.end()
        }
        says = "${page.width}x${page.height}, $n pictures at $fps a second${sound?.let { ", ${it.ms} ms of sound at ${it.rate}" }.orEmpty()} in ${(System.nanoTime() - from) / 1_000_000} ms"
    }
}
