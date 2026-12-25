package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.SendingAnswer
import com.oneuibook.siren.next.core.ffi.SendingApi
import com.oneuibook.siren.next.core.ffi.SendingFile
import com.oneuibook.siren.next.core.ffi.SendingState
import com.oneuibook.siren.next.core.ffi.Waiting
import com.oneuibook.siren.next.core.ffi.sendingEnough
import com.oneuibook.siren.next.core.ffi.sendingSendable
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The app's own likes and playlist adds, sent to Spotify in batches (old SpotifySync, PORT_PLAN 3.3; user 2026-12-02,
 * "로컬 좋아요 나중에 한번에 spotify에 연동", "플리에 추가도 로컬 음악파일 빼고 스포티파이에 올리게 하고 일정 쌓이면 그때마다
 * 보내버려").
 *
 * A like, a take-back or a song put in a playlist is only written down here; nothing is asked of Spotify then. Once
 * [THRESHOLD] changes wait (or the oldest has waited an hour, checked when the app opens or closes) they go out
 * together: likes 40 a request (`PUT /me/library`), playlist songs 100 a request (`POST /playlists/{id}/items`). Songs
 * from files on the phone are never sent.
 *
 * An app playlist gets a Spotify playlist of the same name the first time it is sent, with every Spotify song already
 * in it; after that only what is added. A Spotify playlist picked in the add list ("sp:<id>") gets just the songs.
 */
class SpotifySync(
    private val dir: File,
    private val prefs: SharedPreferences,
    private val playlists: UnifiedPlaylists,
    /** What Spotify is asked ([SpotifyBrowse.change] in the app, a fake in tests). */
    private val api: Api,
    /** Signed in and not told to wait (old canSend). */
    private val canSend: () -> Boolean = { true },
    /** Spotify asks the app to wait (old Spotify.isRateLimited). */
    private val limited: () -> Boolean = { false },
    /** The signed-in user's id (the older /users/{id}/playlists when /me/playlists is refused). */
    private val userId: () -> String? = { null },
    private val io: (() -> Unit) -> Unit = { it() },
    private val main: (() -> Unit) -> Unit = { it() },
    private val now: () -> Long = System::currentTimeMillis,
) : UnifiedPlaylists.Sync {
    companion object {
        const val PREF = "spotify_sync"
        /** So many changes go out together. */
        val THRESHOLD: Int by lazy { sendingEnough().toInt() }
        private const val SP = "sp:"
        /** [State.lastError] when all went but the songs of a playlist that Spotify lets nobody here change. */
        const val REFUSED = "403"

        /** A Spotify song or episode: what can go in Liked Songs and in a Spotify playlist (a file on the phone cannot). */
        fun sendable(uri: String?): Boolean = sendingSendable(uri.wire())
    }

    /** What Spotify is asked: method, path, JSON body (or null). */
    fun interface Api { fun call(method: String, path: String, body: String?): JSONObject }

    /**
     * The songs waiting, as saved: [adds] target ("upl_…" app playlist or "sp:<id>" Spotify playlist) → songs to add, in
     * order; [links] app playlist id → its Spotify playlist id.
     */
    class State(s: SendingState) {
        val likeAdd: List<String> = s.likeAdd
        val likeDel: List<String> = s.likeDel
        val adds: Map<String, List<String>> = s.adds.associateTo(LinkedHashMap()) { it.target to it.uris }
        val links: Map<String, String> = s.links
        val since: Long = s.since
        val sent: Int = s.sent
        val lastSent: Long = s.lastSent
        val lastError: String = s.lastError
        private val waits: Int = s.pending.toInt()
        fun pending(): Int = waits
    }

    fun enabled(): Boolean = prefs.getBoolean(PREF, true)

    // ------------------------------------------------------------------ the saved list

    private val lock = Any()
    /** The list and every change of it (core/siren-sync, sending.rs), saved at once. */
    private var kept: SendingFile? = null
    private val flushing = AtomicBoolean(false)

    internal fun core(): SendingFile = file()
    private fun file(): SendingFile = synchronized(lock) { kept ?: SendingFile.open(dir.absolutePath.wire()).also { kept = it } }

    /** A copy of the saved list (settings, tests). */
    fun snapshot(): State = State(file().state())

    fun pending(): Int = file().pending().toInt()

    /** Where the app's like (＋) of a song stands with Spotify (roadmap P2: kept in the app vs. sent). */
    enum class LikeSync {
        /** Kept in the app only: a file on the phone, or sending is switched off. */
        APP_ONLY,
        /** Kept in the app, waiting for the next send (a like or a take-back). */
        WAITING,
        /** Kept in the app and nothing about it waits: Spotify has it as the app does. */
        SENT,
    }

    /** [LikeSync] for [uri]; the app's own like is kept either way (the store is the app's, not Spotify's). */
    fun likeState(uri: String?): LikeSync {
        if (!sendable(uri) || !enabled()) return LikeSync.APP_ONLY
        return when (val w = file().waiting(uri.wire())) { is Waiting.No -> if (w.seen) LikeSync.SENT else LikeSync.WAITING; else -> LikeSync.WAITING }
    }

    /** The app's like of [uri] still waiting to go: true a like, false a take-back, null nothing waits (R2). */
    fun pendingLike(uri: String): Boolean? = when (file().waiting(uri.wire())) { Waiting.Like -> true; Waiting.TakeBack -> false; is Waiting.No -> null }

    /** Whether the app's like of [uri] was taken back in an account that was not told of it yet (also one signed out since). */
    fun tookBack(uri: String): Boolean = file().tookBack(uri.wire())

    /** Who is signed in: what waited for another account's own (its playlists, the take-backs) stays for when that one is back. */
    fun signedIn(user: String) = file().signedIn(user.wire(), now())

    /**
     * The last send stopped on its own (no network, a server error: not Spotify's wait, a sign-in, or nothing wrong):
     * true when what waits should go again once the phone is back online.
     */
    fun failedSoft(): Boolean = snapshot().let { s ->
        s.pending() > 0 && s.lastError.isNotEmpty() && s.lastError !in listOf("429", "scope", REFUSED)
    }

    /** The phone is online again: a send that stopped for the network (or a server error) goes again now. */
    fun onNetworkBack() {
        if (enabled() && failedSoft()) flushAsync(null)
    }

    fun resetForTest() = synchronized(lock) { kept = null }

    // ------------------------------------------------------------------ what the app writes down

    /** The app's like of [uri] was given ([on]) or taken back. */
    override fun liked(uri: String, on: Boolean) {
        if (!sendable(uri) || !enabled()) return
        file().liked(listOf(uri.wire()), on, now())
        maybeFlush()
    }

    /** Songs went into the app playlist [playlistId]; the ones from files on the phone stay in the app. */
    override fun added(playlistId: String, uris: List<String>) {
        if (playlistId.isEmpty() || !enabled()) return
        // (not linked yet, the list only counts towards a send: the whole playlist goes when it is made on Spotify)
        if (file().added(playlistId.wire(), uris.wire(), now()) > 0u) maybeFlush()
    }

    /** Songs for a Spotify playlist the user picked; returns how many will go (files on the phone do not). */
    fun addToSpotifyPlaylist(spotifyId: String?, uris: List<String?>?): Int {
        if (spotifyId.isNullOrEmpty() || uris == null) return 0
        val n = file().added((SP + spotifyId).wire(), uris.filterNotNull().wire(), now()).toInt()
        if (n > 0) maybeFlush()
        return n
    }

    /** An app playlist was deleted: its Spotify copy stays, nothing more goes to it. */
    override fun deleted(playlistId: String) {
        if (playlistId.isEmpty()) return
        file().deleted(playlistId.wire(), now())
    }

    /** The Spotify playlists made for app playlists (left out of the add list: they show as the app playlist). */
    fun linkedSpotifyIds(): Set<String> = snapshot().links.values.toSet()

    /** The app playlist whose Spotify copy is the Spotify playlist [spotifyId]; null when it is no copy of one. */
    fun appPlaylistOf(spotifyId: String): String? =
        if (spotifyId.isEmpty()) null else snapshot().links.entries.firstOrNull { it.value == spotifyId }?.key

    /**
     * Once (and again when the setting is switched back on): every Spotify song already liked in the app, and every app
     * playlist with a Spotify song that has no Spotify copy yet.
     */
    fun backfill(force: Boolean) {
        if (!enabled()) return
        file().backfill(playlists.core(), force, now())
        maybeFlush()
    }

    /** The setting switched back on: everything already there is written down again (old Settings: backfill(m, true)). */
    fun backfillAsync() = io { backfill(true) }

    // ------------------------------------------------------------------ sending

    /** Sends when enough changes wait. */
    fun maybeFlush() {
        if (file().isEnough()) flushAsync(null)
    }

    /** At app start and when it closes: also sends what has waited long; the one-time backfill runs first. */
    fun onAppEvent() {
        if (!enabled()) return
        io {
            backfill(false)
            if (file().isDue(now())) flushAsync(null)
        }
    }

    /** What one send did: songs sent, songs still waiting, and why it stopped early ("" when it did not). */
    class Result(val sent: Int, val left: Int, val error: String)

    /** Sends everything now (settings). [done] gets the result on the main thread. */
    fun flushAsync(done: ((Result) -> Unit)?) {
        if (!canSend()) { done?.let { d -> main { d(Result(0, pending(), if (limited()) "429" else "login")) } }; return }
        if (!flushing.compareAndSet(false, true)) { done?.let { d -> main { d(Result(0, pending(), "busy")) } }; return }
        io {
            val r = try { flush() } finally { flushing.set(false) }
            done?.let { d -> main { d(r) } }
        }
    }

    /** Sends what waits, on the caller's thread (core/siren-sync, send.rs): saved after every request, so nothing goes twice. */
    fun flush(): Result = file().send(playlists.core(), Asked()).let { Result(it.songs.toInt(), it.left.toInt(), it.error) }

    private inner class Asked : SendingApi {
        override fun ask(method: String, path: String, body: String?) = try {
            SendingAnswer(api.call(method, path, body).toString().wire(), 0, "")
        } catch (e: Exception) {
            // ("Insufficient client scope": the sign-in lacks the right, where a 403 may be about one playlist only)
            val scope = e is ApiError && e.code == 403 && e.message.orEmpty().contains("scope", ignoreCase = true)
            SendingAnswer(null, (e as? ApiError)?.code ?: 0, if (scope) "scope" else e.javaClass.simpleName.wire())
        }
        override fun user() = userId().orEmpty().wire()
        override fun now() = this@SpotifySync.now()
    }
}
