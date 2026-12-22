package com.oneuibook.siren.next.net

import java.util.Locale

/**
 * A server tried out for the self-test (docs/NETWORK_SOURCES_PLAN.md 8): signing in, one folder's listing, how fast a
 * song comes and how soon after a jump in it. Says nothing of where the server is, whose it is or what is on it.
 */
object NetCheck {
    class Result(val ok: Boolean, val summary: String, val detail: String)

    private const val READ = 4 * 1024 * 1024
    private const val STEP = 256 * 1024
    private const val JUMP = 64 * 1024

    /** [s] through [open] (its own connection, so a song that plays is not held up); [song]: one of its songs. */
    fun run(s: NetServer, open: () -> NetFs, song: NetFile?): Result {
        val sb = StringBuilder(s.kind).append(when {
            s.kind == NetServer.FTP && s.plain -> ", not encrypted"
            s.kind == NetServer.SMB -> ""
            s.pin.isNotEmpty() -> ", TLS, own certificate trusted"
            else -> ", TLS"
        }).append(if (s.user.isEmpty()) ", guest" else ", account").append(", folders: ").append(s.folders.size)
        fun ms(t: Long) = (System.nanoTime() - t) / 1_000_000
        var fs: NetFs? = null
        try {
            var t = System.nanoTime()
            fs = open()
            val n = fs.list(s.folders.firstOrNull() ?: "").size
            val first = ms(t)
            t = System.nanoTime()
            fs.list(s.folders.firstOrNull() ?: "")
            sb.append("\nsigned in and listed a folder of ").append(n).append(" in ").append(first).append(" ms, again in ").append(ms(t)).append(" ms")
            if (song == null) return Result(true, "reached, no song to read", sb.toString())
            val buf = ByteArray(STEP)
            val most = minOf(song.size, READ.toLong())
            var got = 0L
            t = System.nanoTime()
            while (got < most) { val r = fs.read(song.path, got, buf, 0, minOf(STEP.toLong(), most - got).toInt()); if (r <= 0) break; got += r }
            val took = ms(t).coerceAtLeast(1)
            val speed = String.format(Locale.US, "%.1f", got * 8 / 1000.0 / took)
            sb.append("\nread ").append(got / 1024).append(" KB of a song in ").append(took).append(" ms = ").append(speed).append(" Mbit/s")
            val jumps = listOf(0.7, 0.2, 0.9, 0.4, 0.6).map { k ->
                val at = (song.size * k).toLong()
                t = System.nanoTime()
                fs.read(song.path, at, buf, 0, minOf(JUMP.toLong(), song.size - at).toInt())
                ms(t)
            }.sorted()
            sb.append("\na jump in it: ").append(jumps[2]).append(" ms (").append(jumps.first()).append("–").append(jumps.last()).append(")")
            return Result(got == most, speed + " Mbit/s, jump " + jumps[2] + " ms", sb.toString())
        } catch (e: Exception) {
            val kind = (e as? NetError)?.kind ?: e.javaClass.simpleName
            return Result(false, kind, sb.append("\nfailed: ").append(kind).toString())
        } finally { runCatching { fs?.close() } }
    }
}
