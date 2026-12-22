package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.WaitingLike
import com.oneuibook.siren.next.core.ffi.waitingLikes
import com.oneuibook.siren.next.core.ffi.waitingLikesPut
import com.oneuibook.siren.next.core.ffi.waitingLikesSent
import com.oneuibook.siren.next.core.wire

/**
 * The plateau ♡'s likes waiting for Spotify's request limit (old Player.queueLike / pendingLike / flushLikes, user
 * 2026-12-02 "좋아요 누르니까 이러네": with the developer app's limit used up a like failed and was taken back; it stays,
 * is kept, and goes to Spotify once the limit lifts). Kept in prefs `pending_likes` as {trackId: like}, so a restart
 * keeps them; sent oldest first after the wait (+2 s), again later if Spotify asks to wait once more.
 */
class LikeQueue(
    private val prefs: SharedPreferences,
    /** PUT (true) or DELETE (false) one song; throws [ApiError] when refused. */
    private val send: (String, Boolean) -> Unit,
    /** How long Spotify still asks the app to wait (ms, 0 when it does not). */
    private val waitMs: () -> Long,
    private val io: (() -> Unit) -> Unit,
    private val later: (Long, () -> Unit) -> Unit,
    /** A like was kept: say so ([hours] when the wait is over an hour, else null). */
    private val tell: (hours: Long?) -> Unit = {},
    /** Some were sent (the liked list is asked again next time). */
    private val sentSome: () -> Unit = {},
) {
    companion object {
        const val PREF = "pending_likes"
        const val AFTER_MS = 2_000L
    }

    private val lock = Any()
    private var scheduled = false

    /** (how the text is read and changed: core/siren-sync, sending.rs) */
    private fun text(): String = prefs.getString(PREF, null).wire()
    private fun write(text: String) = prefs.edit().putString(PREF, text).apply()

    /** The like waiting for [id] (true like, false unlike), or null. */
    fun pending(id: String): Boolean? = all()[id]

    /** Every like waiting, in the order kept. */
    fun all(): Map<String, Boolean> = synchronized(lock) { waitingLikes(text()).associate { it.id to it.on } }

    fun limited(): Boolean = waitMs() > 0

    /** Keeps [id]'s like ([now]) to send later, says so when [say], and sends it once the limit lifts. */
    fun add(id: String, now: Boolean, say: Boolean) {
        synchronized(lock) { write(waitingLikesPut(text(), id.wire(), now)) }
        if (say) {
            val left = waitMs()
            tell(if (left > 60 * 60_000L) maxOf(1L, Math.round(left / 3_600_000.0)) else null)
        }
        schedule()
    }

    /** Sends the waiting likes after the limit (at once when there is none); called at start too. */
    fun schedule() {
        synchronized(lock) {
            if (scheduled || all().isEmpty()) return
            scheduled = true
        }
        later(waitMs() + AFTER_MS) { synchronized(lock) { scheduled = false }; flush() }
    }

    /**
     * The phone is online again: what still waits (kept after no network or a server error, which before waited for the
     * next start or the next like) is sent now, or after Spotify's wait.
     */
    fun onNetworkBack() = schedule()

    /** Sends what waits now (off the main thread); stops at Spotify's wait and tries again after it. */
    fun flush() {
        if (limited()) { schedule(); return }
        val o = all()
        if (o.isEmpty()) return
        io {
            val done = ArrayList<String>()
            var again = false
            for ((id, now) in o) {
                try { send(id, now); done += id }
                catch (e: ApiError) { if (e.code == 429) { again = true; break } }
                catch (_: Exception) {}
            }
            // (only what was sent as it is now: a like changed again meanwhile stays waiting)
            synchronized(lock) { write(waitingLikesSent(text(), done.map { WaitingLike(it.wire(), o.getValue(it)) })) }
            if (done.isNotEmpty()) sentSome()
            if (again) schedule()
        }
    }
}
