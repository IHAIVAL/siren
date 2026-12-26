package com.oneuibook.siren.next.preview

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.playback.Heard
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * The preview feed (docs/PREVIEW_FEED_PLAN.md 2.4): one song at a time, thirty seconds of it, the next one made ready ahead.
 * It sounds beside the player, never through it: the player's song waits paused where it was, and goes on when the feed is
 * left. The two never sound together, and the player's own ▶ always wins. Main thread.
 */
@Stable
class PreviewFeed(
    private val m: BrowseModel,
    private val player: PreviewPlayer,
    private val sound: PreviewSound,
    private val picks: PreviewPicks,
    private val keep: PreviewKeep,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val ways: (PreviewSong) -> List<() -> PreviewClip?> = { PreviewClip.ways(m, it) },
) {
    companion object {
        /** A song is heard for this long. */
        const val HEARD_MS = 30_000L
        /** Where in a song of unknown highlights the thirty seconds begin. */
        private const val INTO = 0.35f
        /** The player's song is let fade out before a preview is heard. */
        const val ASIDE_MS = 300L
        private const val IN_MS = 180
        private const val OUT_MS = 220
        private const val READY_MS = 15_000L
        private const val LOOK_MS = 80L
        /** Told of as playing so soon after it was asked to stop, the player's song is looked at once more. */
        private const val SETTLE_MS = 1_500L
        private const val ASKS_MOST = 5
        /** So many songs in a row that can't be heard: nothing can, now. */
        private const val SILENT_MOST = 6
        /** More songs are brought when fewer than this are left. */
        private const val FEW = 6
        /** Settings: the next song comes by itself after thirty seconds. */
        const val PREF_ON = "preview_goes_on"

        /** The feed of [app], heard through [sound]. */
        fun of(app: SirenApp, sound: PreviewSound): PreviewFeed {
            val keep = PreviewKeep(File(app.filesDir, PreviewKeep.DIR))
            return PreviewFeed(app.browse, PreviewPlayer.Of(app), sound, PreviewPicks(app.browse, app, keep), keep, app.browse.ui)
        }

        /** Where the thirty seconds of a song [length] ms long begin. */
        fun begins(length: Long): Long = (length * INTO).toLong().coerceAtMost(length - HEARD_MS).coerceAtLeast(0)
    }

    enum class Load { NONE, READING, READY, /** Nothing to bring. */ EMPTY, /** Songs, but none can be heard now. */ SILENT }

    val songs = mutableStateListOf<PreviewSong>()
    var load by mutableStateOf(Load.NONE)
        private set
    /** Which of [songs] is on the screen. */
    var at by mutableIntStateOf(0)
        private set
    val current: PreviewSong? get() = songs.getOrNull(at)
    /** It is heard now. */
    var playing by mutableStateOf(false)
        private set
    /** It stands still until it is tapped or another one comes: the user stopped it, or something else sounds. */
    var held by mutableStateOf(false)
        private set
    /** How much of the thirty seconds was heard, 0 to 1, and the seconds left. */
    var heard by mutableFloatStateOf(0f)
        private set
    var left by mutableIntStateOf((HEARD_MS / 1000).toInt())
        private set
    private val prefs: SharedPreferences get() = m.prefs
    var goesOn by mutableStateOf(m.prefs.getBoolean(PREF_ON, true))
        private set

    /** The feed is there (also under the player), and it can be seen. */
    private var open = false
    private var seen = false
    private var shown = false
    private var onScreen = true
    @Volatile private var slot: Slot? = null
    private var next: Slot? = null
    private var asideAt = Long.MIN_VALUE / 2
    /** How often the player's song was asked to stop, and did not. */
    private var asked = 0
    private var taken = false
    private var silent = 0
    private var ticking: Job? = null
    private var waiting: Job? = null
    private var reading: Job? = null
    private var place = ""
    private var day = 0L
    private var round = 0
    private var watch: Job? = null

    // ---- the page

    /** The page stands on top (true), or is covered by the player or another page. */
    fun shows(on: Boolean) {
        shown = on
        if (on && !open) open()
        look()
    }

    /** The app came on the screen or left it. */
    fun onScreen(on: Boolean) { onScreen = on; look() }

    private fun look() {
        val s = shown && onScreen
        if (s == seen) return
        seen = s
        if (!open) return
        if (s) go() else { quiet(); letGo() }
    }

    private fun open() {
        open = true
        held = false
        watch = scope.launch { player.sounding.collect { if (it) started() } }
        val now = UnifiedPicks.day()
        val here = picks.place()
        if (songs.isEmpty() || now != day || here != place) { day = now; place = here; read() } else { load = Load.READY; stand() }
    }

    /** The page is gone: the player's song goes on where it was, if the feed was what stopped it. */
    fun leave() {
        if (!open) return
        open = false; shown = false; seen = false
        watch?.cancel(); reading?.cancel(); waiting?.cancel()
        quiet()
        slot?.drop(OUT_MS); next?.drop(0); slot = null; next = null
        letGo()
        player.back()
    }

    // ---- the songs

    private fun read() {
        reading?.cancel()
        songs.clear(); at = 0; silent = 0; round = 0
        load = Load.READING
        reading = scope.launch {
            val (here, on) = place to day
            val (l, first) = withContext(io) {
                val kept = keep.songs(here, on)
                val i = kept.indexOfFirst { !keep.wasSeen(it.key, on) && !keep.isHidden(it.item) }
                if (i >= 0) kept to i
                else runCatching { picks.read(on, kept, round = if (kept.isEmpty()) 0 else 1) }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) keep.keep(here, on, it) } to 0
            }
            songs.addAll(l)
            at = first
            if (l.isEmpty()) { load = Load.EMPTY; return@launch }
            load = Load.READY
            if (open) stand()
        }
    }

    /** Looks again after nothing came, or nothing could be heard. */
    fun again() { if (open) { held = false; read() } }

    private var bringing: Job? = null
    private fun more() {
        if (bringing?.isActive == true || songs.size - at > FEW) return
        val (here, on) = place to day
        val had = songs.toList()
        bringing = scope.launch {
            round++
            val l = withContext(io) { runCatching { picks.read(on, had, round) }.getOrDefault(emptyList()) }
            if (here != place || on != day || l.isEmpty()) return@launch
            val new = l.filter { x -> songs.none { it.key == x.key } }
            songs.addAll(new)
            if (new.isNotEmpty()) withContext(io) { keep.keep(here, on, had + new) }
            ahead()
        }
    }

    /** The [i]-th song is on the screen: swiped to, or come by itself. */
    fun show(i: Int) {
        if (i == at || i !in songs.indices) return
        at = i
        held = false
        stand()
    }

    /** The day's songs that are still to come, as far as they are known without asking anyone (home's card). A worker thread. */
    fun coming(): List<PreviewSong> {
        val now = UnifiedPicks.day()
        return keep.songs(picks.place(), now).filter { !keep.wasSeen(it.key, now) && !keep.isHidden(it.item) }
    }

    /** The song before or after (keys, the PC's arrows). */
    fun step(by: Int) = show(at + by)

    private fun stand() {
        val s = current ?: return
        val was = slot
        if (was?.song !== s) {
            slot = next?.takeIf { it.song.key == s.key } ?: Slot(s)
            if (next !== slot) next?.drop(0)
            next = null
            was?.drop(if (playing) OUT_MS else 0)
            playing = false
            ticking?.cancel()
            tell(0)
        }
        scope.launch(io) { keep.saw(s, day) }
        slot?.look()
        go()
        ahead()
        more()
    }

    /** The next song's sound, while this one's is there. */
    private fun ahead() {
        val s = slot ?: return
        if (!open || !s.ready) return
        val x = songs.getOrNull(at + 1)
        if (next?.song?.key == x?.key) return
        next?.drop(0)
        next = x?.let { Slot(it).also(Slot::look) }
    }

    private fun arrived(s: Slot) {
        silent = 0
        if (s === slot) { go(); ahead() }
    }

    /** [s] can't be heard: it is passed over (the plan's 2.1). */
    private fun unheard(s: Slot) {
        val i = songs.indexOfFirst { it.key == s.song.key }
        val mine = s === slot
        s.drop(0)
        if (mine) slot = null else if (s === next) next = null
        if (i < 0) return
        if (++silent >= SILENT_MOST) { if (mine) { load = Load.SILENT; player.back() }; return }
        songs.removeAt(i)
        if (i < at) at--
        if (songs.isEmpty()) { load = Load.SILENT; player.back(); return }
        if (at > songs.lastIndex) at = songs.lastIndex
        if (mine) stand() else ahead()
    }

    // ---- the sound

    private fun go() {
        waiting?.cancel()
        val s = slot ?: return
        if (!open || !seen || held || playing || !s.ready) return
        if (!player.sounds) asked = 0
        else {
            // (it does not stop: nothing is heard over it)
            if (++asked > ASKS_MOST) { asked = 0; held = true; return }
            player.aside(); asideAt = clock()
        }
        val wait = asideAt + ASIDE_MS - clock()
        if (wait > 0) { waiting = scope.launch { delay(wait); go() }; return }
        if (!taken) taken = sound.take(::lost)
        if (!taken) { held = true; return }
        s.play()
        playing = true
        ticking?.cancel()
        ticking = scope.launch { while (playing) { delay(LOOK_MS); tick() } }
    }

    private fun quiet() {
        waiting?.cancel(); ticking?.cancel()
        if (playing) slot?.voice?.pause(OUT_MS)
        playing = false
    }

    private fun letGo() { if (taken) { taken = false; sound.letGo() } }

    private fun tick() {
        val s = slot ?: return
        val v = s.voice ?: return
        if (!playing) return
        val ms = (v.position - s.from).coerceIn(0, s.length)
        tell(ms, s.length)
        if (ms >= s.length - OUT_MS) ends(s)
    }

    private fun tell(ms: Long, of: Long = HEARD_MS) {
        heard = if (of <= 0) 0f else (ms.toFloat() / of).coerceIn(0f, 1f)
        left = ((of - ms + 999) / 1000).toInt()
    }

    /** The thirty seconds of [s] are over: the next song, or this one stands at its end. */
    private fun ends(s: Slot) {
        if (s !== slot || !playing) return
        if (goesOn && at < songs.lastIndex) { show(at + 1); return }
        quiet()
        s.over = true
        held = true
        tell(s.length, s.length)
    }

    /** Where in [s] it is heard now, for its video to go by; null: it is not the one heard. Any thread. */
    fun whereIn(s: PreviewSong): Heard? = slot?.takeIf { it.song.key == s.key }?.let { x -> x.voice?.let { Heard(it.position, playing, x.jumps) } }

    /** The picture tapped, or Space: stops it, or goes on. */
    fun toggle() {
        if (load == Load.SILENT) again()
        else if (held || !playing) { held = false; go() }
        else { held = true; quiet() }
    }

    /** The player's song sounds: the user started it, and the preview gives way at once. */
    private fun started() {
        // (nothing is heard here yet: the player's song goes on until something is)
        if (!open || held || (!playing && waiting?.isActive != true)) return
        if (clock() - asideAt >= SETTLE_MS) { yields(); return }
        // (it was only just asked to stop: a word from before that is no wish of the user's)
        quiet()
        waiting = scope.launch { delay(SETTLE_MS / 2); if (player.sounds) yields() else go() }
    }

    private fun yields() { held = true; quiet(); letGo(); player.stay() }

    private fun lost(how: PreviewSound.Lost) {
        if (!open) return
        held = true
        quiet()
        // (the player's song must not come out of the loudspeaker, or over another app, when the feed is left)
        if (how == PreviewSound.Lost.FOR_GOOD) { letGo(); player.stay() }
    }

    // ---- what is done with the song

    /** 재생: the whole song in the player, from its start; what played before comes after it. */
    fun play(a: BrowseActions, s: PreviewSong? = current) {
        if (s == null) return
        held = true
        quiet(); letGo()
        player.stay()
        if (!player.playNow(s.item)) m.openItem(s.item, a)
    }

    fun like(s: PreviewSong? = current) { s?.let { Entry.fromItem(it.item) }?.let { AppLike.toggle(m, it) } }

    /** "이 곡 그만 보기": [s] goes, and if it is the one on the screen the next one stands in its place. */
    fun hide(s: PreviewSong? = current) {
        val i = songs.indexOfFirst { it.key == s?.key }
        if (s == null || i < 0) return
        scope.launch(io) { keep.hide(s) }
        if (i != at) {
            if (next?.song?.key == s.key) { next?.drop(0); next = null }
            songs.removeAt(i)
            if (i < at) at--
            ahead()
            return
        }
        slot?.drop(if (playing) OUT_MS else 0); slot = null; playing = false; ticking?.cancel()
        songs.removeAt(i)
        if (songs.isEmpty()) { load = Load.EMPTY; player.back(); return }
        if (at > songs.lastIndex) at = songs.lastIndex
        held = false
        stand()
    }

    fun goesOn(on: Boolean) { goesOn = on; prefs.edit().putBoolean(PREF_ON, on).apply() }

    // ---- one song's sound

    private inner class Slot(val song: PreviewSong) {
        @Volatile var voice: PreviewVoice? = null
            private set
        var ready = false
            private set
        /** Where its thirty seconds begin, and how long they are. */
        var from = 0L
            private set
        var length = HEARD_MS
            private set
        /** It stands at its end. */
        var over = false
        /** How often it was sent back to where it begins. */
        @Volatile var jumps = 0
            private set
        private var gone = false
        private var job: Job? = null

        fun look() {
            if (job != null || gone) return
            job = scope.launch {
                for (way in ways(song)) {
                    val clip = withContext(io) { runCatching(way).getOrNull() } ?: continue
                    if (open(clip)) { ready = true; arrived(this@Slot); return@launch }
                }
                unheard(this@Slot)
            }
        }

        private suspend fun open(clip: PreviewClip): Boolean {
            val v = sound.open(clip) ?: return false
            val came = CompletableDeferred<Boolean>()
            // (Spotify's clip is the thirty seconds; of a whole song a part is heard, further in)
            val whole = clip is PreviewClip.Public
            val at = if (whole) 0L else begins(song.item.durationMs)
            v.prepare(at, ready = { came.complete(true) }, ended = { ends(this) }, failed = { if (!came.complete(false)) ends(this) })
            var ok = false
            try { ok = withTimeoutOrNull(READY_MS) { came.await() } == true } finally { if (!ok) v.release(0) }
            if (!ok) return false
            val all = v.duration
            from = if (!whole && song.item.durationMs <= 0 && all > 0) begins(all).also { v.seek(it) } else at
            length = if (all > 0) (all - from).coerceIn(1, HEARD_MS) else HEARD_MS
            voice = v
            return true
        }

        fun play() {
            val v = voice ?: return
            if (over) { over = false; jumps++; v.seek(from); tell(0, length) }
            v.play(IN_MS)
        }

        fun drop(fadeMs: Int) {
            gone = true
            job?.cancel()
            voice?.release(fadeMs)
            voice = null
        }
    }
}
