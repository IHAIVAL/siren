package com.oneuibook.siren.next.playback

import android.os.SystemClock
import java.util.concurrent.ConcurrentLinkedDeque

/** The last [size] events of one kind, each with how long ago it was, for the self-test report. */
class RingLog(private val size: Int = 10, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val q = ConcurrentLinkedDeque<Pair<Long, String>>()

    fun add(s: String) {
        q.addLast(clock() to s)
        while (q.size > size) q.pollFirst()
    }

    fun lines(now: Long = clock()): List<String> = q.map { (at, s) -> "-${(now - at) / 1000}s $s" }
}

/**
 * 2.0.0 items 24 E1 and 20 G3: what happened lately, so one self-test after a failure says where it broke. Devices are
 * written by type and the first 4 letters of their id, never their names (a Connect name carries the owner's name).
 */
object EventLogs {
    /** Transfers and their answers, `/me/player` answers that changed device or play state, plays sent elsewhere, notes shown. */
    val connect = RingLog()
    /** Media keys sent to the app's receiver, session commands and who sent them, controllers that connected. */
    val mediaKeys = RingLog()

    /**
     * 2.5.0 round L1 (a friend's web sign-in failing): the sign-in window's steps, hosts only (never a path, a query or
     * anything typed): pages started, navigations the allow-list refused, HTTP errors and load errors.
     */
    val signIn = RingLog(30)

    /** b83 item 12: output picks on this phone and what came of them, by kind only (never a Bluetooth device's name). */
    val output = RingLog()

    /** 통합 모드: the last songs looked for on another source, and what came of it (song names; nothing of the account). */
    val elsewhere = RingLog()

    /** [title], [from] whose id or source it is, was looked for on [on]; [found]: the player's id of it there, null when it has none. */
    fun looked(title: String, from: String, on: String, found: String?) =
        elsewhere.add("'" + title.take(40) + "' (" + from.substringBefore(':') + ") on " + on + ": " + (found ?: "not there"))

    fun device(type: String?, id: String?): String = (type?.ifEmpty { null } ?: "?") + "/" + (id?.take(4) ?: "-")
}
