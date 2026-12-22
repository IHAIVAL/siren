package com.oneuibook.siren.next.watch

/**
 * The phone's clock as the watch knows it. A message takes 50 to a few hundred ms over Bluetooth, which a lyric line
 * would be late by. An answer says which question it answers ([WatchNow.echo]), so the time there and back is known, and
 * half of it is the answer's age; the quickest answer is the surest one.
 */
class WatchClock {
    private var offset = 0L
    private var best = Long.MAX_VALUE

    /** The phone said its clock was [phone]; it came at [now] on the watch's clock, for the question sent at [echo] (0: none). */
    fun heard(phone: Long, echo: Long, now: Long) {
        val trip = if (echo in 1..now) now - echo else Long.MAX_VALUE
        if (trip < best) { best = trip; offset = phone + trip / 2 - now; return }
        // (nothing measured yet, or the phone's clock started again: as if the message took no time)
        if (best == Long.MAX_VALUE || kotlin.math.abs(phone - (now + offset)) > RESET_MS) { best = Long.MAX_VALUE; offset = phone - now }
    }

    /** The phone's clock when the watch's says [now]. */
    fun phone(now: Long): Long = now + offset

    private companion object { const val RESET_MS = 60_000L }
}
