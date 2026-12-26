package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.lyricsFilledAgain
import com.oneuibook.siren.next.core.ffi.lyricsFirstHadNone
import com.oneuibook.siren.next.core.ffi.lyricsForget
import com.oneuibook.siren.next.core.ffi.lyricsJson
import com.oneuibook.siren.next.core.ffi.lyricsKeep
import com.oneuibook.siren.next.core.ffi.lyricsKept
import com.oneuibook.siren.next.core.ffi.lyricsOfJson
import com.oneuibook.siren.next.core.ffi.Reach
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ExecutorService
import com.oneuibook.siren.next.core.ffi.Kept as CoreKept

/** A track's lyrics as the screens see them: still looking, none found, or found. */
sealed interface LyricsFor {
    data object Looking : LyricsFor
    data object None : LyricsFor
    data class Found(val lyrics: Lyrics) : LyricsFor
}

/**
 * The source of synced lyrics that comes before all others while it stands first in Settings > Lyrics: Apple (user 12-24
 * "싱크가사 최우선이 애플이어야 하는데 자꾸 리릭플러스부터 잡냐"). Built by [SyncPick.first].
 */
interface FirstSource {
    /** Its name in [Lyrics.source]; null: no source comes before the others now. */
    fun name(): String?
    /** It alone asked for a song (worker thread, the song as [LyricsStore]'s lookup gets it): its lyrics as they are shown, more laid on them; null: not asked. */
    fun ask(q: LyricsQuery, key: String): SyncPick.First?
    /** The song's last lookup took another source's lyrics because this one did not answer. */
    fun missed(key: String): Boolean
}

/**
 * Whether the sources asked for a song answered at its last lookup (12-25: a moment without a connection was kept as "no
 * lyrics" for a day, and as "no translation" for a month). [someone]: one did; [missing]: one did not, so "none" may not be
 * so; [korean]: the song lacks Korean lines that one which did not answer may have.
 */
class SourcesHeard(val someone: Boolean, val missing: Boolean, val korean: Boolean) {
    companion object {
        val ALL = SourcesHeard(someone = true, missing = false, korean = false)
        /** From what the synced lyrics' sources ([SyncPick.reach]) and those that fill in ([Fill.reach]) say. */
        fun of(sync: Reach, fill: Reach) = SourcesHeard(sync.answered || fill.answered, sync.silent || fill.silent, fill.silent)
    }
}

/**
 * The lyrics of the current track and the next ones (looked up ahead, so a song change shows its lyrics at once). Kept on
 * disk: found lyrics 30 days, "none" 1 day (a provider may add them); "none" where a source did not answer 10 minutes, and
 * not at all where nobody did.
 */
class LyricsStore(
    private val dir: File,
    private val io: ExecutorService,
    private val find: (LyricsQuery, String) -> Lyrics?,
    /** The lyrics the user linked to a song by hand ([LyricsLink]), before the cache and the lookup; null: none linked. */
    private val pinned: (TrackId) -> LyricsFor? = { null },
    /** A song's remembered "nothing there" answers are forgotten ([searchAgain]). */
    private val forget: (String) -> Unit = {},
    /**
     * What a song linked by hand shows when it is looked up (worker thread): [pinned], or [LyricsLink.shown], which also
     * fills the automatic translation in on synced lyrics picked alone (0.0.9 feedback 7).
     */
    private val pinnedTrack: (Track) -> LyricsFor? = { pinned(it.id) },
    /** The source that is asked again, alone, before a song kept with another's lyrics shows ([askFirst]). */
    private val first: FirstSource? = null,
    /**
     * Where the songs ahead are looked up (2.0.0 b68 Q3): their own thread, so the playing song's lookup on [io] never
     * waits behind theirs.
     */
    private val aheadIo: ExecutorService = io,
    /** Whether the sources answered at the last lookup of the song [String] ([find], [lay]). */
    private val heard: (String) -> SourcesHeard = { SourcesHeard.ALL },
    /** More laid on a song's synced lyrics, as [find] does: for lyrics kept without Korean lines a source did not answer for ([fillAgain]). */
    private val lay: ((LyricsQuery, String, Lyrics) -> Lyrics?)? = null,
    // (last: the tests give it as a trailing lambda)
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** A song's lyrics were found or read from what was kept (the lookup's thread): more may be looked for ([VideoOcr]). */
    @Volatile var onFound: (Track, Lyrics) -> Unit = { _, _ -> }

    /**
     * The song whose lyrics [Track]'s are (b106, user 12-13 "유튜브 풀백에 대해서 번역 가사가 안붙는 경향이 있음"): 폴백 모드's
     * stand-in is a YouTube Music song under YouTube Music's own names ("死ぬか生きるか - Shinukaikiruka" by "Yuki Chiba",
     * no length off an album's page), and it plays for a list's song; that song's names, length and id are what the
     * sources are asked with, and its lyrics on disk (looked up ahead, shown when Spotify played it, linked by hand) are
     * the stand-in's. The same track for any other song. What the screens show stays under the playing track's own id.
     */
    @Volatile var asks: (Track) -> Track = { it }
    private fun asked(t: Track): Track = runCatching { asks(t) }.getOrDefault(t)
    private fun query(t: Track): LyricsQuery = asked(t).let { a -> LyricsQuery(a.artist, a.title, a.album, a.durationMs, a.id.value, LyricsTitle.known(a.id.value)) }
    /** Where [t]'s lyrics are kept on disk: under the song they are asked as; remembered for [amend], [kept] and [searchAgain], which have the id alone. */
    private val disks = java.util.concurrent.ConcurrentHashMap<TrackId, TrackId>()
    private fun disk(t: Track): TrackId = asked(t).id.also { if (it != t.id) disks[t.id] = it }
    private fun disk(id: TrackId): TrackId = disks[id] ?: id
    private fun linked(t: Track): LyricsFor? = pinnedTrack(t) ?: asked(t).let { a -> if (a.id != t.id) pinnedTrack(a) else null }

    private val known = MutableStateFlow<Map<TrackId, LyricsFor>>(emptyMap())
    val lyrics: StateFlow<Map<TrackId, LyricsFor>> = known
    private val asked = HashSet<TrackId>()

    /** One song's lookup (Q3): run once, on whichever thread gets to it first; [stopped] once the song is no longer followed. */
    private class Job {
        val started = java.util.concurrent.atomic.AtomicBoolean()
        @Volatile var stopped = false
        /** The lookup saw [stopped] and left out what was still to come. */
        @Volatile var cut = false
        /** When the lookup started and when its first lyrics showed (Q6), −1 not yet. */
        @Volatile var t0 = -1L
        @Volatile var firstAt = -1L
        /** The lookup's answer is shown: what comes [early] after that is too late (under the job's lock). */
        var done = false
        var run: Runnable? = null
    }

    private val jobs = java.util.concurrent.ConcurrentHashMap<TrackId, Job>()

    /**
     * Looks up the current track and the next [AHEAD] ones; forgets the rest. [ahead] false: the songs ahead are kept but
     * not asked yet (just after a song change, playback/SongStages).
     */
    fun follow(s: PlayerState, ahead: Boolean = true) {
        // (2.0.0 b68 Q5: two songs ahead, was one; only the lyrics sources are asked, never Spotify)
        val next = s.upNext.take(AHEAD)
        val want = listOfNotNull(s.track) + next
        val ids = want.map { it.id }.toSet()
        synchronized(asked) { asked.retainAll(ids) }
        unsure.keys.retainAll(ids)
        // (Q3: a song skipped past is looked up no further: what it found so far is kept, the rest is left out)
        jobs.forEach { (id, j) -> if (id !in ids) j.stopped = true }
        // (every change of the map is atomic: this runs on the main thread at each change of the player's state while
        // the lookup thread puts what it found; a plain read-then-write here threw arriving lyrics away for good)
        known.update { m -> m.filterKeys { it in ids } }
        s.track?.let { ask(it, now = true) }
        if (ahead) next.forEach { ask(it, now = false) }
        want.forEach { t -> unsure[t.id]?.let { at -> if (now() - at >= UNSURE_MS) lookOnceMore(t) } }
    }

    /** The songs that show "none" while a source did not answer, and since when. */
    private val unsure = java.util.concurrent.ConcurrentHashMap<TrackId, Long>()

    /** The connection is back: a followed song that shows "none" because nobody could be asked is looked up again. */
    fun onNetworkBack(s: PlayerState) = (listOfNotNull(s.track) + s.upNext.take(AHEAD)).forEach { if (unsure.containsKey(it.id)) lookOnceMore(it, fresh = true) }

    /**
     * What [t] shows stays until something is found; on the songs ahead's thread, so a new song never waits for it. [fresh]:
     * a "none" kept a moment ago while a source did not answer is not taken.
     */
    private fun lookOnceMore(t: Track, fresh: Boolean = false) {
        if (unsure.remove(t.id) == null) return
        synchronized(asked) { if (!asked.remove(t.id)) return }
        ask(t, now = false, fresh = fresh)
    }

    /**
     * Whether the lookup of the song [key] should stop where it is (Q3, the lookup's own thread between its steps): the
     * song was skipped past. Pregen's lookups ([ahead]) never stop.
     */
    fun stopped(key: String): Boolean {
        val id = runCatching { TrackId(key) }.getOrNull() ?: return false
        val j = jobs[id] ?: return false
        if (!j.stopped) return false
        j.cut = true
        return true
    }

    /**
     * Settings > Lyrics changed: everything is looked up again ([clearDisk]: the kept lyrics go too; otherwise only the
     * kept "none" answers, which other providers may now fill).
     */
    fun reset(s: PlayerState, clearDisk: Boolean) {
        synchronized(asked) { asked.clear() }
        // (the lookups still waiting are of the old settings: left out, or each change put one more before the next song's)
        jobs.values.forEach { it.stopped = true }
        known.value = emptyMap()
        io.execute {
            lyricsForget(dir.path.wire(), clearDisk)
        }
        follow(s)
    }

    /** A song's lyrics were linked by hand or set back to automatic: they are read again if the song is still followed. */
    fun again(t: Track) {
        val followed = synchronized(asked) { asked.remove(t.id) }
        if (!followed) return
        put(t.id, LyricsFor.Looking)
        ask(t, now = true)
    }

    /**
     * "다시 찾기" (old Lyrics.searchAgain): the kept answer and the sources' remembered misses are thrown away and every
     * source is asked again. (The lookup's thread is one: the answer is gone before the song is read again.)
     */
    fun searchAgain(t: Track) {
        io.execute { val d = disk(t); runCatching { file(d).delete() }; forget(t.id.value); if (d != t.id) forget(d.value) }
        again(t)
    }

    /**
     * The lyrics a song shows are changed by [f] (a lyric video's lines read later, old Lyrics.addLateTranslation):
     * null from [f] leaves them. Kept on disk too unless they are linked by hand. True when they were changed.
     */
    fun amend(id: TrackId, f: (Lyrics) -> Lyrics?): Boolean {
        var out: Lyrics? = null
        known.update { m ->
            val cur = (m[id] as? LyricsFor.Found)?.lyrics ?: return@update m
            val n = f(cur)?.takeIf { it != cur } ?: return@update m
            out = n
            m + (id to LyricsFor.Found(n))
        }
        val n = out ?: return if (known.value[id] is LyricsFor.Found) false else amendKept(id, f)
        io.execute { if (pinned(id) == null && pinned(disk(id)) == null) keepAmended(id, n, read(disk(id))) }
        return true
    }

    /**
     * [amend] for a song that shows no lyrics now (it is no longer among the playing one and the next, or [ahead] made it
     * ready): the ones kept on disk are changed, so they are there when it plays (audit LYRICSUI-1).
     */
    private fun amendKept(id: TrackId, f: (Lyrics) -> Lyrics?): Boolean {
        if (pinned(id) != null || pinned(disk(id)) != null) return false
        val k = read(disk(id)) ?: return false
        val cur = (k.v as? LyricsFor.Found)?.lyrics ?: return false
        val n = f(cur)?.takeIf { it != cur } ?: return false
        keepAmended(id, n, k)
        return true
    }

    /** (the marks stay as they were; Korean lines are no longer owed once more of them came) */
    private fun keepAmended(id: TrackId, l: Lyrics, before: Kept?) {
        val had = (before?.v as? LyricsFor.Found)?.let { Fill.share(it.lyrics) } ?: 0f
        write(disk(id), LyricsFor.Found(l), partial = before?.partial == true, askFirst = before?.askFirst ?: missed(id),
            unanswered = before?.unanswered == true && Fill.share(l) <= had, oldCode = before?.oldCode == true)
    }

    /**
     * Pregen (its own thread, old Pregen.lyrics): [t]'s lyrics looked up as when it plays, kept on disk for when it does,
     * without touching what the screens show. What is kept (or linked by hand) is answered at once. Null when the lookup
     * failed (asked again on the next run). [onFound] is called as for a song that plays (its lyric video is asked for).
     */
    fun ahead(t: Track): LyricsFor? {
        val got = linked(t) ?: read(disk(t))?.let { k -> askFirst(t, k) ?: fillAgain(t, k) ?: k.v.takeIf { !k.partial } } ?: runCatching {
            find(query(t), t.id.value)
        }.getOrElse { return null }.let { if (it == null || it.lines.isEmpty()) LyricsFor.None else LyricsFor.Found(it) }
            .also { if (!keep(t, it)) return null }
        if (got is LyricsFor.Found) runCatching { onFound(t, got.lyrics) }
        return got
    }

    /** The lyrics kept for [id] on disk (or linked by hand), never looked up; null: none kept. */
    fun kept(id: TrackId): Lyrics? = ((pinned(id) ?: pinned(disk(id)) ?: read(disk(id))?.v) as? LyricsFor.Found)?.lyrics

    private fun ask(t: Track, now: Boolean, fresh: Boolean = false) {
        if (!synchronized(asked) { asked.add(t.id) }) {
            // (Q3: a song looked up ahead that plays now and whose lookup has not started: started now, on the playing
            // song's thread)
            if (now) jobs[t.id]?.let { j -> if (!j.started.get() && !j.stopped) j.run?.let { io.execute(it) } }
            return
        }
        unsure.remove(t.id)
        if (known.value[t.id] == null) put(t.id, LyricsFor.Looking)
        val job = Job()
        jobs[t.id] = job
        job.run = Runnable {
            if (!job.started.compareAndSet(false, true)) return@Runnable
            try { if (!job.stopped) look(t, job, fresh) } finally { jobs.remove(t.id, job) }
        }
        (if (now) io else aheadIo).execute(job.run)
    }

    private fun look(t: Track, job: Job, fresh: Boolean) {
        job.t0 = now()
        val pin = linked(t)
        val kept = if (pin == null) read(disk(t))?.takeUnless { fresh && it.unanswered && it.v is LyricsFor.None } else null
        // (Q3: what a lookup cut short had found shows at once while the song is looked up again)
        if (kept != null && kept.partial) (kept.v as? LyricsFor.Found)?.let { f -> early(t.id.value, f.lyrics) }
        // (Apple's lyrics kept before the app read who sings a line and what is sung behind it: looked up once more for the
        // song's next start, never swapped while it plays; linked by hand: never)
        // (and Apple's lyrics by a recording's code taken without a look at its title, which may be another song's: whatever is
        // found now, when Apple answered; audit LYRICSCORE-1)
        if (kept != null && !kept.partial && (kept.noSingers || kept.oldCode) && kept.v is LyricsFor.Found)
            aheadIo.execute { lookAgain(t) { it.source.contains(AppleTtml.NAME) || kept.oldCode && !missed(t.id) } }
        // (Korean lines asked for again: what is kept shows meanwhile)
        if (kept != null && kept.fillAgain && !kept.askFirst) (kept.v as? LyricsFor.Found)?.let { f -> early(t.id.value, f.lyrics) }
        val cached = pin ?: kept?.let { askFirst(t, it) ?: fillAgain(t, it) } ?: kept?.takeIf { !it.partial }?.v
        // (half a lookup's lyrics stay when the whole one finds nothing because a source did not answer)
        val half = kept?.takeIf { cached == null && it.partial }?.v
        val got = cached ?: runCatching { find(query(t), t.id.value) }.getOrNull()
            .let { if (it != null && it.lines.isNotEmpty()) LyricsFor.Found(it) else half?.takeIf { heard(t.id.value).missing } ?: LyricsFor.None }
            .also { if (cached == null && it !== half) { if (!job.cut) keep(t, it) else if (it is LyricsFor.Found) write(disk(t), it, partial = true) } }
        // (Q6: how long the song waited for its first lyrics and for the rest, for the self-test)
        if (cached == null || kept?.askFirst == true) Times.add(t.title, if (job.firstAt >= 0) job.firstAt - job.t0 else -1, now() - job.t0, (got as? LyricsFor.Found)?.lyrics?.hasTrans == true, job.cut)
        synchronized(asked) { if (t.id !in asked) return }
        if (got is LyricsFor.None && !job.cut && (if (cached == null) heard(t.id.value).missing else kept?.unanswered == true)) unsure[t.id] = now() else unsure.remove(t.id)
        synchronized(job) { job.done = true; put(t.id, got) }
        if (got is LyricsFor.Found && !job.cut) runCatching { onFound(t, got.lyrics) }
    }

    private fun put(id: TrackId, v: LyricsFor) = known.update { it + (id to v) }
    /** Tests only: what the screen is shown for [id], as a lookup would leave it. */
    internal fun testShow(id: TrackId, v: LyricsFor) = put(id, v)

    /**
     * The synced lyrics picked for the song [key] while their translation is still looked for (2.0.0 b68 Q1, "가사
     * 매칭속도도 좀"): shown at once, the rest laid on when it comes (word-synced lyrics keep their lines then, M1, so
     * nothing moves). Only while the song is followed and still shows "looking"; nothing is kept on disk.
     */
    fun early(key: String, l: Lyrics) {
        if (l.lines.isEmpty()) return
        val id = runCatching { TrackId(key) }.getOrNull() ?: return
        synchronized(asked) { if (id !in asked) return }
        known.update { m -> if (m[id] is LyricsFor.Looking) m + (id to LyricsFor.Found(l)) else m }
        jobs[id]?.let { j -> if (j.firstAt < 0) j.firstAt = now() }
    }

    /**
     * The early lyrics with more laid on them (the keyless machine translation, BitChord study 12-12): replaces what
     * [early] showed while the lookup still runs; never what the lookup ended with, so the web translation that comes
     * after wins. Any thread.
     */
    fun earlyMore(key: String, l: Lyrics) {
        if (l.lines.isEmpty()) return
        val id = runCatching { TrackId(key) }.getOrNull() ?: return
        synchronized(asked) { if (id !in asked) return }
        val j = jobs[id] ?: return
        synchronized(j) {
            if (j.done || j.stopped) return
            known.update { m -> if (m[id] is LyricsFor.Looking || m[id] is LyricsFor.Found) m + (id to LyricsFor.Found(l)) else m }
        }
        if (j.firstAt < 0) j.firstAt = now()
    }

    /** The songs [askFirst] asked for in this run, under the song they are kept as. */
    private val askedFirst = java.util.concurrent.ConcurrentHashMap.newKeySet<TrackId>()
    private val turnedFirst = java.util.concurrent.atomic.AtomicInteger()

    /**
     * [t]'s lyrics [k] are kept from another source than the first one, and that one is owed a question ([Kept.askFirst]):
     * it alone is asked, before the song shows any lyrics (what shows is never swapped while the song plays). Its lyrics,
     * kept from now on; null: what is kept stays. Once per song while the app runs.
     */
    private fun askFirst(t: Track, k: Kept): LyricsFor.Found? {
        val top = first?.takeIf { k.askFirst } ?: return null
        val at = disk(t)
        if (!askedFirst.add(at)) return null
        val r = runCatching { top.ask(query(t), t.id.value) }.getOrNull() ?: return null
        // (linked by hand meanwhile: that stays)
        if (linked(t) != null) return null
        val l = r.lyrics?.takeIf { it.lines.isNotEmpty() }?.let { LyricsFor.Found(it) }
        if (l != null) { turnedFirst.incrementAndGet(); write(at, l, partial = jobs[t.id]?.cut == true, unanswered = heard(t.id.value).korean) }
        else if (r.answered) lyricsFirstHadNone(file(at).path.wire(), now())
        return l
    }

    /**
     * What a lookup of [t] found just now is kept. False: nothing was found because nobody could be asked (no connection):
     * that is no answer, and the song is looked up again the next time (audit LYRICSUI-4).
     */
    private fun keep(t: Track, v: LyricsFor): Boolean {
        val h = heard(t.id.value)
        if (v !is LyricsFor.Found && h.missing && !h.someone) return false
        write(disk(t), v, askFirst = missed(t.id), unanswered = if (v is LyricsFor.Found) h.korean else h.missing)
        return true
    }

    /**
     * [t]'s lyrics [k] were kept without Korean lines while a source of those did not answer ([Kept.fillAgain]): asked for
     * again on the synced lyrics as they were found, less a machine's lines, and kept as long as they would have been. Null:
     * what is kept stays (audit LYRICSUI-5).
     */
    private fun fillAgain(t: Track, k: Kept): LyricsFor.Found? {
        val old = (k.v as? LyricsFor.Found)?.lyrics?.takeIf { k.fillAgain } ?: return null
        val on = lay ?: return null
        val bare = old.copy(lines = old.lines.map { it.copy(trans = null) }, transBy = null, page = null, source = old.source.substringAfterLast(" · "))
        val r = runCatching { on(query(t), t.id.value, bare) }.getOrElse { return null }?.takeIf { it.lines.isNotEmpty() }
        // (linked by hand meanwhile: that stays; skipped past: asked the next time)
        if (jobs[t.id]?.cut == true || linked(t) != null) return null
        val l = r?.takeIf { old.transBy != null && it.hasTrans && it.transBy == null || Fill.share(it) >= Fill.share(old) } ?: old
        lyricsFilledAgain(file(disk(t)).path.wire(), l.wire(), heard(t.id.value).korean, now())
        return LyricsFor.Found(l)
    }

    /** For the self-test: the source that comes first, how many kept songs it was asked for alone in this run, and how many show its lyrics since. */
    fun firstAsked(): String = (first?.name() ?: "none") + " first; asked again for " + askedFirst.size + " kept songs, " + turnedFirst.get() + " of them its lyrics now"

    /** Another source's lyrics found for [id] just now are kept with a mark: the first source did not answer, or none is first (one may be later). */
    private fun missed(id: TrackId): Boolean = first?.let { f -> f.name() == null || f.missed(id.value) } ?: false

    /** [t] looked up once more, what is found kept on disk when it [fits]; what shows stays until the song starts again. */
    private fun lookAgain(t: Track, fits: (Lyrics) -> Boolean) {
        val r = runCatching { find(query(t), t.id.value) }.getOrNull()
        if (r != null && r.lines.isNotEmpty() && fits(r) && linked(t) == null) write(disk(t), LyricsFor.Found(r), askFirst = missed(t.id), unanswered = heard(t.id.value).korean)
    }

    private fun file(id: TrackId): File {
        val h = MessageDigest.getInstance("SHA-1").digest(id.value.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$h.json")
    }

    /**
     * What is kept on disk (core/siren-lyrics, kept.rs, says for how long): [askFirst] another source's lyrics, the first
     * one to be asked before they show; [partial] what a lookup cut short had found (Q3): shown, and the song looked up again; [noSingers]
     * Apple's lyrics kept before the singers and the background vocals were read; [unanswered] a source did not answer,
     * [fillAgain] and is to be asked again now for the Korean lines; [oldCode] Apple's by a code whose title was not compared.
     */
    private class Kept(val v: LyricsFor, val askFirst: Boolean, val partial: Boolean, val noSingers: Boolean, val unanswered: Boolean, val fillAgain: Boolean, val oldCode: Boolean)

    private fun read(id: TrackId): Kept? = lyricsKept(file(id).path.wire(), now(), first?.name())?.let { k ->
        Kept(k.lyrics?.let { LyricsFor.Found(it.app()) } ?: LyricsFor.None, k.askFirst, k.partial, k.noSingers, k.unanswered, k.fillAgain, k.oldCode)
    }

    private fun write(id: TrackId, v: LyricsFor, partial: Boolean = false, askFirst: Boolean = false, unanswered: Boolean = false, oldCode: Boolean = false) {
        if (v is LyricsFor.Looking) return
        val l = (v as? LyricsFor.Found)?.lyrics
        lyricsKeep(file(id).path.wire(), CoreKept(l?.wire(), askFirst, partial, noSingers = false, unanswered = unanswered, fillAgain = false, oldCode = oldCode), now())
    }

    /** The last [KEEP] lookups' times (Q6, "가사 매칭속도도 좀"): the self-test's "lyrics:" line. */
    object Times {
        const val KEEP = 10
        private class One(val title: String, val firstMs: Long, val doneMs: Long, val trans: Boolean, val cut: Boolean)
        private val last = ArrayDeque<One>()

        fun add(title: String, firstMs: Long, doneMs: Long, trans: Boolean, cut: Boolean) = synchronized(last) {
            last.addLast(One(title, firstMs, doneMs, trans, cut))
            while (last.size > KEEP) last.removeFirst()
        }

        /** "花占い: first 0.4 s, all 3.1 s (translation)" per lookup, newest last; "" when none in this run. */
        fun text(): String = synchronized(last) {
            last.joinToString("\n") { o ->
                fun sec(ms: Long) = if (ms < 0) "-" else String.format(java.util.Locale.ROOT, "%.1f s", ms / 1000f)
                o.title.take(30) + ": first " + sec(if (o.firstMs >= 0) o.firstMs else o.doneMs) + ", all " + sec(o.doneMs) +
                    (if (o.trans) " (translation)" else "") + (if (o.cut) " (skipped past)" else "")
            }
        }
    }

    companion object {
        /** How many songs ahead are looked up (Q5, my default). */
        const val AHEAD = 2
        /** A song that shows "none" while a source did not answer is looked up again after this long, at the player's next change (my default). */
        const val UNSURE_MS = 60_000L
    }
}

/** Lyrics as the disk cache and the user's other devices have them (core/siren-lyrics, kept.rs). */
object LyricsJson {
    fun to(l: Lyrics): JSONObject = JSONObject(lyricsJson(l.wire()))
    /** Throws for what is no lyrics. */
    fun from(o: JSONObject): Lyrics = requireNotNull(lyricsOfJson(o.toString().wire())) { "not lyrics" }.app()
}
