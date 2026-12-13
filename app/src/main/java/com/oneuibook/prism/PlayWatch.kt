package com.oneuibook.prism

import android.content.Context
import android.media.AudioManager
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What the self test can't see by itself, written down as it happens (user 2026-12-02, "내가 자주 지적하는것들도 확인"):
 * - every press of ▶ and every song started: whether the player still said "playing" a moment later, whether its
 *   position moved, and whether anything came out of the speaker when the sound is this phone's ("재생 버튼이 눌리자마자
 *   ▶로 되돌아가고 소리 없음");
 * - the app's CPU time while it was in the background, and the threads that used it (the battery complaint).
 * Only counts and states are kept: no song, device or account names.
 */
object PlayWatch {
    class Press(@JvmField val at: Long, @JvmField val start: Boolean, @JvmField val route: String) {
        @Volatile @JvmField var result = "watching"
        @Volatile @JvmField var bad = false
    }

    private val presses = ArrayDeque<Press>()
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    /** Where the sound of a play goes, as the player decides it now. */
    private fun route(): String = when {
        Player.local() -> "on-device song"
        AppleMusic.owns() -> "Apple Music"
        SpotifyWeb.active() -> "Spotify in-app player"
        Player.sessionCtl() -> "Spotify app"
        else -> "Spotify Connect (" + (Player.deviceType ?: "no device") + ")"
    }

    /**
     * ▶ / ⏸ was pressed ([toPlay]: it should play now) or a song was started ([start]). A play is looked at again after
     * a short and a longer wait (a started song gets longer: the in-app player may still be loading).
     */
    @JvmStatic fun pressed(toPlay: Boolean, start: Boolean) {
        if (!toPlay) return
        val p = Press(System.currentTimeMillis(), start, route())
        synchronized(presses) { presses.addLast(p); while (presses.size > 30) presses.removeFirst() }
        val first = if (start) 3000L else 2000L
        val second = if (start) 8000L else 6000L
        var pos0 = -1L
        Spotify.MAIN.postDelayed({
            if (!Player.playing) { p.result = "back to ▶ within " + first / 1000 + " s"; p.bad = true; return@postDelayed }
            pos0 = Player.position()
        }, first)
        Spotify.MAIN.postDelayed({
            if (p.bad) return@postDelayed
            val c = Img.appContext
            val am = c?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val here = try { Player.onThisPhone() } catch (_: Throwable) { false }
            val moved = Player.position() - pos0
            p.result = when {
                !Player.playing -> { p.bad = true; "back to ▶ within " + second / 1000 + " s" }
                moved < (second - first) / 4 -> { p.bad = true; "shows playing, but the position moved only " + moved + " ms in " + (second - first) / 1000 + " s" }
                here && am != null && !am.isMusicActive -> { p.bad = true; "shows playing on this phone, but no sound is playing" }
                else -> "kept playing" + if (here) ", sound on" else ""
            }
        }, second)
    }

    /** The last presses, newest last: (time, what, route, result, bad). */
    @JvmStatic fun recent(): List<Press> = synchronized(presses) { ArrayList(presses) }

    @JvmStatic fun line(p: Press): String = clock.format(Date(p.at)) + " " + (if (p.start) "song started" else "▶ pressed") + " · " + p.route + " · " + p.result

    // ---------------------------------------------------------------- CPU while in the background

    /** One stretch in the background: how long, the CPU it took, and the threads that took most. */
    class Stretch(@JvmField val wallMs: Long, @JvmField val cpuMs: Long, @JvmField val top: List<String>)

    private var bgStart = 0L
    private var bgCpu0 = 0L
    private var threads0: Map<Int, Pair<String, Long>> = emptyMap()
    @JvmStatic @Volatile var last: Stretch? = null
        private set
    @JvmStatic @Volatile var totalBgWallMs = 0L
        private set
    @JvmStatic @Volatile var totalBgCpuMs = 0L
        private set

    /** The activity left the screen (onStop). */
    @JvmStatic fun background() {
        bgStart = SystemClock.elapsedRealtime()
        bgCpu0 = Process.getElapsedCpuTime()
        threads0 = threadTimes()
    }

    /** The activity is back (onStart): the stretch in between is written down when it was a minute or more. */
    @JvmStatic fun foreground() {
        if (bgStart == 0L) return
        val wall = SystemClock.elapsedRealtime() - bgStart
        val cpu = Process.getElapsedCpuTime() - bgCpu0
        bgStart = 0L
        if (wall < 60_000) return
        val now = threadTimes()
        val tick = 10L   // ms per clock tick (USER_HZ 100 on Android)
        val top = now.mapNotNull { (tid, v) ->
            val before = threads0[tid]?.second ?: 0L
            val used = (v.second - before) * tick
            if (used >= 50) v.first + " " + used + " ms" to used else null
        }.sortedByDescending { it.second }.take(8).map { it.first }
        last = Stretch(wall, cpu, top)
        totalBgWallMs += wall
        totalBgCpuMs += cpu
    }

    /** CPU ticks (user + system) of each of this process's threads, by thread id, with the thread's name. */
    private fun threadTimes(): Map<Int, Pair<String, Long>> {
        val out = HashMap<Int, Pair<String, Long>>()
        try {
            File("/proc/self/task").listFiles()?.forEach { d ->
                val tid = d.name.toIntOrNull() ?: return@forEach
                val stat = try { File(d, "stat").readText() } catch (_: Exception) { return@forEach }
                val name = stat.substringAfter('(').substringBeforeLast(')')
                val f = stat.substringAfterLast(')').trim().split(' ')
                // fields after the name: state is index 0, utime 11, stime 12
                val ticks = (f.getOrNull(11)?.toLongOrNull() ?: 0L) + (f.getOrNull(12)?.toLongOrNull() ?: 0L)
                out[tid] = name to ticks
            }
        } catch (_: Exception) {}
        return out
    }

    /** Share of one core, in percent. */
    @JvmStatic fun percent(cpuMs: Long, wallMs: Long): Double = if (wallMs <= 0) 0.0 else cpuMs * 100.0 / wallMs
}
