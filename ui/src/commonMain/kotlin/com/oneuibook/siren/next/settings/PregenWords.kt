package com.oneuibook.siren.next.settings

import android.content.Context
import android.text.format.DateUtils
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.pregen.Pregen

/** What the settings say of the liked songs made ready ahead ([Pregen]), on the phone and on the PC. */
object PregenWords {
    /** How many liked songs lack what. Reads a file. */
    fun gaps(c: Context): String {
        val g = runCatching { Pregen.gaps(Pregen.dir(c)) }.getOrDefault(emptyList())
        val s = g.count { (it.gap and Pregen.GAP_SYNC) != 0 }
        val t = g.count { (it.gap and (Pregen.GAP_TRANS or Pregen.GAP_ENGINE)) != 0 }
        return if (s == 0 && t == 0) c.getString(R.string.pregen_gaps_none) else c.getString(R.string.pregen_gaps_sub, s, t)
    }

    /** The liked songs made ready ahead: how far, or why the last run stopped, or not run yet (old Settings.pregenState). */
    fun state(c: Context): String {
        if (Pregen.running || Pregen.total > 0) {
            var s = c.getString(R.string.pregen_progress, Pregen.ready, Pregen.total, Pregen.percent()) + "\n" +
                c.getString(R.string.pregen_detail, Pregen.withLyrics, Pregen.withMirrors)
            if (Pregen.videoLeft > 0) s += "\n" + c.getString(R.string.pregen_video_left, Pregen.videoLeft)
            val cur = Pregen.current
            if (Pregen.running && cur != null) s += "\n" + c.getString(R.string.pregen_notify_title, minOf(Pregen.position + 1, Pregen.total), Pregen.total) +
                "\n" + c.getString(R.string.pregen_now, cur)
            if (!Pregen.running && Pregen.stopped == Pregen.STOP_NETWORK) s += "\n" + c.getString(R.string.pregen_wait_wifi)
            if (!Pregen.running && Pregen.stopped == Pregen.STOP_BUSY) s += "\n" + c.getString(R.string.pregen_busy)
            if (!Pregen.running && Pregen.stopped == Pregen.STOP_MORE) s += "\n" + c.getString(R.string.pregen_more)
            return s
        }
        when (Pregen.stopped) {
            Pregen.STOP_LOGIN -> return c.getString(R.string.pregen_need_login)
            Pregen.STOP_NETWORK -> return c.getString(R.string.pregen_wait_wifi)
            Pregen.STOP_LIST -> return c.getString(R.string.pregen_no_list)
            Pregen.STOP_BUSY -> return c.getString(R.string.pregen_busy)
        }
        val last = Pregen.lastRun(c)
        return if (last > 0) c.getString(R.string.pregen_last, DateUtils.getRelativeTimeSpanString(last)) else c.getString(R.string.pregen_never)
    }

    /** A song by its name and artist. */
    fun song(name: String, artist: String): String = name + if (artist.isEmpty()) "" else " — $artist"

    /** What was made ahead ([b]; null: not yet) as one sign. */
    fun mark(b: Boolean?): String = when (b) { true -> "✓"; false -> "✗"; null -> "…" }
}
