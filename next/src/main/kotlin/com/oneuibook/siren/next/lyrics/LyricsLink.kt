package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.Pick
import com.oneuibook.siren.next.core.ffi.Pin
import com.oneuibook.siren.next.core.ffi.lyricsCandScore
import com.oneuibook.siren.next.core.ffi.lyricsPin
import com.oneuibook.siren.next.core.ffi.lyricsPinPut
import com.oneuibook.siren.next.core.ffi.lyricsRankCands
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.Track
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import com.oneuibook.siren.next.core.ffi.Fill as CoreFill

/**
 * Lyrics the user picked for a song, and "no lyrics for this song" (old LyricsPin). Kept in the app's own files folder,
 * not in the cache, so clearing the lyrics cache keeps them.
 *
 * (user 12-02, "가사 직접 선택할때 … 둘 다 설정 가능하게") the synced lyrics and the lines filled in on them (translation,
 * pronunciation) are picked apart: [Entry.sync] is the provider candidate picked for the timing and [Entry.syncLyrics]
 * its lyrics as loaded; [Entry.fill] is the page or pasted text whose lines were put on them. [Entry.lyrics] are the two
 * together. Either may be missing (picked automatically).
 */
class LyricsPins(val dir: File, private val now: () -> Long = System::currentTimeMillis) {
    /** A song's link was made or taken back HERE (its key): the Drive sync sends it (Siren 링크 L3b). */
    @Volatile var changed: ((String) -> Unit)? = null

    /** A page ([provider] namu / genius / web, [id] its name or address) or pasted [text]. */
    data class Fill(val provider: String, val id: String, val label: String, val text: String? = null)

    class Entry(
        val provider: String, val id: String, val title: String, val artist: String, val durationMs: Long,
        /** Null for "no lyrics". */
        val lyrics: Lyrics?,
        val sync: LyricsCand? = null, val syncLyrics: Lyrics? = null, val fill: Fill? = null,
        /** Read from a link whose lines were put on the synced lyrics under an older rule (core/siren-lyrics, kept.rs). */
        val laidBefore: Boolean = false,
    ) {
        val none: Boolean get() = provider == NONE || lyrics == null
    }

    private fun file(key: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$h.json")
    }
    private fun path(key: String) = file(key).path.wire()

    fun has(key: String): Boolean = file(key).isFile

    /** What the song shows when it is linked by hand: its lyrics, or none; null when nothing is linked. */
    fun shown(key: String): LyricsFor? = read(key)?.let { e -> e.lyrics?.takeIf { !e.none }?.let { LyricsFor.Found(it) } ?: LyricsFor.None }

    /** (the file: core/siren-lyrics, kept.rs) */
    fun read(key: String): Entry? = lyricsPin(path(key), key.wire())?.let { p ->
        Entry(p.picked.provider, p.picked.id, p.picked.title, p.picked.artist, p.picked.durationMs, p.lyrics?.app(),
            p.sync?.let { LyricsCand(it.provider, it.id, it.title, it.artist, it.durationMs, true) }, p.syncLyrics?.app(),
            p.fill?.let { Fill(it.provider, it.id, it.label, it.text) }, p.laidBefore)
    }

    fun write(key: String, e: Entry): Boolean = lyricsPinPut(path(key), key.wire(), Pin(
        Pick(e.provider.wire(), e.id.wire(), e.title.wire(), e.artist.wire(), e.durationMs), e.lyrics?.wire(),
        e.sync?.let { Pick(it.provider.wire(), it.id.wire(), it.title.wire(), it.artist.wire(), it.durationMs) }, e.syncLyrics?.wire(),
        e.fill?.let { CoreFill(it.provider.wire(), it.id.wire(), it.label.wire(), it.text?.wire()) }, laidBefore = false), now()).also { if (it) changed?.invoke(key) }

    fun writeNone(key: String): Boolean = write(key, Entry(NONE, "", "", "", 0, null))

    fun remove(key: String): Boolean = file(key).delete().also { if (it) changed?.invoke(key) }

    companion object {
        const val NONE = "none"
    }
}

/**
 * Lyrics linked by hand (old LyricsPick, user 12-01: "일부 못찾아오는 노래들 내가 직접 후크할수 있게 해줘"):
 *  - the providers' candidates for the user's own search words (LRCLIB, NetEase, QQ, Kugou, and Genius pages), ranked as
 *    the old LyricsSearch did;
 *  - a Namuwiki article name, or the address of a Namuwiki / Genius page or of a blog or other page that writes the song
 *    out line by line with its translation;
 *  - lyrics text pasted (original, pronunciation and translation lines as Namuwiki writes them are recognised);
 *  - back to automatic (the synced lyrics and the filled lines apart, or both), and "no lyrics for this song".
 * A page's lines are put on the song's synced lyrics when they match them, otherwise shown unsynced. Everything here
 * runs on a worker thread.
 */
class LyricsLink(
    private val pins: LyricsPins,
    private val providers: List<SyncProvider>,
    private val namu: Namuwiki,
    private val genius: Genius,
    private val http: LyricsHttp,
    private val io: ExecutorService,
    /** The automatic lookup's synced lyrics for a song (no pin looked at). */
    private val auto: (LyricsQuery) -> Lyrics?,
    private val wantKo: () -> Boolean,
    /** The label of pasted lyrics ("붙여넣은 가사"). */
    private val pastedLabel: () -> String = { "Pasted" },
    /** A song's lyrics changed: they are read again. */
    private val changed: (Track) -> Unit = {},
    /**
     * The automatic translation filled in on synced lyrics (Settings > Lyrics' fill sources in order, then the machine
     * translation), as the automatic lookup does; null: nothing filled. [String] is the song's key for the misses.
     */
    private val fillAuto: (LyricsQuery, Lyrics, String) -> Lyrics? = { _, _, _ -> null },
    /** A song's lyrics as they were kept when last looked up: for one that is not on the player, when [auto] has no answer now. */
    private val kept: (Track) -> Lyrics? = { null },
) {
    /** READING: a YouTube video without captions, its burned-in lines are being read ([VideoOcr.readNow]). */
    /**
     * HAS_TRANS: a lyric video was asked for, but these lyrics have their own translation (it would not be put on). (0.0.15
     * OCR O2: no longer answered: a video asked for by hand is read over a translation too, which it replaces.)
     */
    /** [NO_FIT]: the page was read, but its lines don't fit the synced lyrics shown, which are kept (b106). */
    enum class Outcome { OK, UNSUPPORTED, NOTHING, READING, HAS_TRANS, NO_FIT }

    /**
     * 0.0.15 OCR O1: what a lyric video read by hand would go on, said before it is read ([videoOn]): OK; NO_SYNC no
     * synced lyrics (or "no lyrics" picked); WRITTEN lyrics the user wrote ([LyricsEdit]), which keep their own lines.
     */
    enum class VideoOn { OK, NO_SYNC, WRITTEN }

    /** A YouTube video's own captions as the song's synced lyrics (null: it has none); set by the app. */
    @Volatile var captions: (Track, String) -> Lyrics? = { _, _ -> null }
    /** Starts the reading of a video's burned-in Korean lines for the song (returns at once); set by the app. */
    @Volatile var readVideo: (Track, String) -> Unit = { _, _ -> }

    private fun key(t: Track) = t.id.value
    private fun query(t: Track) = LyricsQuery(t.artist, t.title, t.album, t.durationMs, t.id.value, LyricsTitle.known(t.id.value))

    /** What the search box starts with: the main artist and the cleaned title. */
    fun defaultQuery(t: Track): String = (LyricsText.primaryArtist(t.artist) + " " + LyricsText.cleanTitle(t.title.trim())).trim()

    /** The candidates for [words] (empty: the song's own artist and title), best first; Genius's pages after them. */
    fun search(t: Track, words: String): List<LyricsCand> {
        val own = words.isBlank() || words.trim() == defaultQuery(t)
        val kw = words.trim().ifEmpty { defaultQuery(t) }
        if (kw.isEmpty()) return emptyList()
        val q = query(t)
        val tasks = providers.map { p ->
            Callable {
                // (old collect: Kugou's own keyword is "artist-title")
                val k = if (own && p.id == "kugou" && q.primary.isNotEmpty()) q.primary + "-" + q.clean else kw
                runCatching { p.candidates(k, if (own) q else null) }.getOrDefault(emptyList())
            }
        }
        val got = runCatching { io.invokeAll(tasks, PROVIDER_TIMEOUT_MS, TimeUnit.MILLISECONDS) }.getOrNull().orEmpty()
            .flatMap { f -> if (f.isCancelled) emptyList() else runCatching { f.get() }.getOrDefault(emptyList()) }
        val pages = runCatching { genius.search(kw) }.getOrDefault(emptyList()).filter { !it.translation && !it.instrumental }
            .map { LyricsCand(GENIUS, it.url, it.title, it.artists, 0, false) }
        return rank(t, got) + pages
    }

    /** Sorted by [score], ties in the providers' order and then as each provider gave them. */
    fun rank(t: Track, cands: List<LyricsCand>): List<LyricsCand> =
        lyricsRankCands(query(t).wire(), providers.map { it.id.wire() }, cands.map { it.wire() }).map { it.app() }

    fun providerName(id: String): String = providers.firstOrNull { it.id == id }?.name ?: when (id) {
        GENIUS -> "Genius"; NAMU -> "Namuwiki"; WEB -> "Web"; PASTE -> pastedLabel(); YOUTUBE, VIDEO -> "YouTube"; else -> id
    }

    // ---- linking --------------------------------------------------------------------------------------------------

    /** A provider's candidate (Genius candidates are pages). [base]: the lyrics the song shows now. */
    fun linkCandidate(t: Track, c: LyricsCand, base: Lyrics?): Outcome {
        if (c.provider == GENIUS) return linkUrl(t, c.id, base)
        val p = providers.firstOrNull { it.id == c.provider } ?: return Outcome.NOTHING
        val want = wantKo()
        var r = runCatching { p.load(c, want) }.getOrNull()?.takeIf { it.lines.isNotEmpty() } ?: return Outcome.NOTHING
        if (want && p.id == "lrclib") r = LyricsText.mergeDualKorean(r)
        // (old LyricsPick: another recording's synced lyrics are shown with borrowed timing, LyricsBorrow)
        r = LyricsText.fitEnds(r.copy(srcDurationMs = maxOf(0L, c.durationMs), loose = LyricsBorrow.otherLength(t.durationMs, c.durationMs)), c.durationMs)
        return saveSync(t, c, r)
    }

    /** An address, or a Namuwiki article name. */
    fun linkAddress(t: Track, input: String, base: Lyrics?): Outcome {
        val s = input.trim()
        if (s.isEmpty()) return Outcome.NOTHING
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) return linkUrl(t, s, base)
        val log = HandTrace.start(t, "Namuwiki article")
        val m = namu.document(s, null, log)
        if (m == null) return HandTrace.end(log, Outcome.NOTHING, "the article gave no lyrics")
        return HandTrace.end(log, link(t, base, m, LyricsPins.Fill(NAMU, s, "Namuwiki"), log))
    }

    /**
     * The last link by hand in this run, step by step, for the self test (b106, user 12-13: batta "chase"'s Namuwiki
     * page was open with its lyrics, the link said it could not load them; a translation laid on it lost the timing):
     * where the page came from, what it gave, what it was laid on and how that went. Memory only, no lyrics.
     */
    object HandTrace {
        @Volatile var last: String = ""
            private set

        fun start(t: Track, what: String): StringBuilder = StringBuilder().append(what).append(" for ").append(t.id.value)
            .append(" (").append(t.durationMs / 1000).append(" s)\n")

        fun end(log: StringBuilder, out: Outcome, why: String? = null): Outcome {
            why?.let { log.append(it).append('\n') }
            log.append("outcome: ").append(out.name)
            last = log.toString()
            return out
        }

        fun clear() { last = "" }
    }

    /**
     * The lyrics on a Namuwiki or Genius page, or on a blog or other page that writes the song out line by line with its
     * translation (user 12-01: "나무위키 아닌 블로그, 웹에서도"); [Outcome.UNSUPPORTED] for an address that can't be read
     * (not https, a search or video site).
     */
    fun linkUrl(t: Track, url: String, base: Lyrics?, pageHtml: String? = null): Outcome {
        namuDocOf(url)?.let { doc ->
            val log = HandTrace.start(t, "Namuwiki page" + if (pageHtml != null) " (open in the browser)" else "")
            // (b106: the page the browser shows when the app's own request for it gives nothing)
            val m = namu.document(doc, null, log)
                ?: pageHtml?.let { h -> log.append("read from the page on screen\n"); namu.fromHtml(h, doc, null, log) }
                ?: return HandTrace.end(log, Outcome.NOTHING, "the page gave no lyrics")
            return HandTrace.end(log, link(t, base, m, LyricsPins.Fill(NAMU, doc, "Namuwiki"), log))
        }
        YouTube.videoIdOf(url)?.let { video ->
            // a YouTube video: its own captions
            val r = runCatching { captions(t, video) }.getOrNull()
            if (r == null) {
                // (user 12-02, "유튜브 영상을 출처로 지정할 방법이 없다"): no captions: the Korean lines burned into the
                // picture are read and put on the song's synced lyrics; kept for the song
                // (said at once, not after reading the whole video: 0.0.15 OCR O1, what they would go on, the synced
                // lyrics picked by hand when there are; O2, asked by hand, so a translation there is replaced, not a refusal)
                if (videoOn(t, base) != VideoOn.OK) return Outcome.NOTHING
                readVideo(t, video)
                return Outcome.READING
            }
            val c = LyricsCand(YOUTUBE, video, t.title, t.artist, r.srcDurationMs, true)
            return saveSync(t, c, r.copy(loose = LyricsBorrow.otherLength(t.durationMs, r.srcDurationMs)))
        }
        if (isGenius(url)) {
            val clean = url.trim().substringBefore('#')
            val m = geniusMatch(clean, base) ?: return Outcome.NOTHING
            return link(t, base, m, LyricsPins.Fill(GENIUS, clean, "Genius"))
        }
        val page = WebPage.pageUrl(url) ?: return Outcome.UNSUPPORTED
        val log = HandTrace.start(t, "web page" + if (pageHtml != null) " (open in the browser)" else "")
        val m = webMatch(page, log) ?: pageHtml?.let { h -> log.append("read from the page on screen\n"); webMatchOf(h, log) }
            ?: return HandTrace.end(log, Outcome.NOTHING, "the page gave no lyrics")
        return HandTrace.end(log, link(t, base, m, LyricsPins.Fill(WEB, page, "Web"), log))
    }

    fun linkText(t: Track, text: String, base: Lyrics?): Outcome =
        link(t, base, parsePasted(text), LyricsPins.Fill(PASTE, "", pastedLabel(), text))

    /**
     * (user 12-02, "둘 다 설정 가능하게") synced lyrics picked by hand: the page or text filled in on the song's lyrics
     * before stays, put on these when its lines match them. When they do not and the page could not be read either, nothing
     * is changed: the link would be gone for a page that is only not to be had now.
     */
    private fun saveSync(t: Track, c: LyricsCand, r: Lyrics): Outcome {
        val e = if (r.synced) pins.read(key(t)) else null
        val fill = e?.let { fillOf(it) }
        val again = fill?.let { fillAgain(e, it, r) }
        if (again != null && again.lyrics == null && !again.read) return Outcome.NOTHING
        val merged = again?.lyrics
        return if (save(t, LyricsPins.Entry(c.provider, c.id, c.title, c.artist, c.durationMs, merged ?: r, c.copy(syncedText = null, plainText = null), r,
            if (merged != null) fill else null))) Outcome.OK else Outcome.NOTHING
    }

    /** [lyrics]: the synced lyrics with the lines picked by hand on them; null: these do not match. [read]: the page could be read. */
    private class Again(val lyrics: Lyrics?, val read: Boolean)

    /**
     * [fill], the lines picked by hand in [e], on other synced lyrics [r]: the page's, read again; when it cannot be read now
     * (no network, or a page only the browser gets) or its lines fit no more, the ones [e] shows.
     */
    private fun fillAgain(e: LyricsPins.Entry, fill: LyricsPins.Fill, r: Lyrics): Again {
        // (0.0.15 OCR O1: a video's lines read by hand are kept with the link, and stay as the translation on the new timing)
        if (fill.provider == VIDEO) return Again(videoLines(r, fill), true)
        val page = refetch(fill, r)
        return Again(page?.let { merge(it, r, fill.label) } ?: merge(asShown(e), r, fill.label), page != null)
    }

    /** The lines [e] shows that something was filled in on, as a page has them. */
    private fun asShown(e: LyricsPins.Entry) = Namuwiki.Match(e.lyrics?.lines.orEmpty().filter { it.trans != null || it.pron != null }
        .map { PageLine(it.text, it.trans, it.pron) }, emptyList())

    private fun fillOf(e: LyricsPins.Entry): LyricsPins.Fill? = if (e.none) null else e.fill

    /**
     * What a song linked by hand shows (null: nothing linked). (0.0.9 feedback 7, user 12-03 for 0.20.0: "싱크 가사
     * 고르기랑 번역가사 고르기 별도로 돌게. 지금은 싱크만 잡아도 번역이 날아감", old Lyrics.fillTranslation) synced lyrics
     * picked by hand with the translation left on automatic get it as automatic lyrics do: filled in once, then kept with
     * the pick (the picked timing stays as loaded in [LyricsPins.Entry.syncLyrics]). Worker thread.
     */
    fun shown(t: Track): LyricsFor? {
        val e = pins.read(key(t)) ?: return null
        if (e.none) return LyricsFor.None
        val l = e.lyrics ?: return LyricsFor.None
        layAgain(t, e, l)?.let { return LyricsFor.Found(it) }
        if (e.fill != null || e.sync == null || !l.synced || l.hasTrans || !wantKo() || !LyricsText.needsKorean(l)) return LyricsFor.Found(l)
        val got = runCatching { fillAuto(query(t), l, key(t)) }.getOrNull()?.takeIf { it.hasTrans && it.synced }
            ?: return LyricsFor.Found(l)
        val done = got.copy(srcDurationMs = l.srcDurationMs, loose = l.loose)
        pins.write(key(t), LyricsPins.Entry(e.provider, e.id, e.title, e.artist, e.durationMs, done, e.sync, e.syncLyrics, null))
        return LyricsFor.Found(done)
    }

    /** The songs [layAgain] was run for since the app started. */
    private val laidAgain = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * (user 12-24 "코인노래방도 아니고 왜 코노거려") a link keeps the lyrics as they were put together when it was made, so a rule
     * mended since does not reach them: a page's lines [l] has from an older rule are put on the synced lyrics once more,
     * the page read again as when it was linked (or found again, when the translation was left on automatic). What was
     * picked stays picked. Null: as they are: under the rule now, no page's, or the page can't be read now, which is
     * tried again in the next run.
     */
    private fun layAgain(t: Track, e: LyricsPins.Entry, l: Lyrics): Lyrics? {
        if (!e.laidBefore || !wantKo() || !laidAgain.add(key(t))) return null
        val sync = syncOf(e)?.second
        val got = if (e.fill != null) {
            val m = refetch(e.fill, sync ?: l) ?: return null
            if (l.synced) merge(m, sync ?: l, e.fill.label) else unsynced(m, e.fill.label)
        } else {
            if (sync == null || sync.hasTrans || (l.page == null && " · " !in l.source)) return null
            runCatching { fillAuto(query(t), sync, key(t)) }.getOrNull()?.takeIf { it.hasTrans && it.synced } ?: return null
        }
        // (the page changed and its lines fit no more: what is kept stays, and is not tried again)
        val done = got?.copy(srcDurationMs = l.srcDurationMs, loose = l.loose) ?: l
        pins.write(key(t), LyricsPins.Entry(e.provider, e.id, e.title, e.artist, e.durationMs, done, e.sync, e.syncLyrics, e.fill))
        return done
    }

    private fun syncOf(e: LyricsPins.Entry?): Pair<LyricsCand, Lyrics>? {
        if (e == null || e.none) return null
        return (e.sync ?: return null) to (e.syncLyrics ?: return null)
    }

    /** A fill's lines read again (pasted text from what was kept). */
    private fun refetch(f: LyricsPins.Fill, base: Lyrics?): Namuwiki.Match? = runCatching {
        when (f.provider) {
            NAMU -> namu.document(f.id, null)
            GENIUS -> geniusMatch(f.id, base)
            WEB -> webMatch(f.id)
            PASTE -> f.text?.let { parsePasted(it) }
            else -> null
        }?.takeIf { it.hasLyrics }
    }.getOrNull()

    /** [m]'s lines on the synced lyrics [base] (their own filled lines dropped), or null when they don't match them. */
    private fun merge(m: Namuwiki.Match, base: Lyrics?, label: String): Lyrics? {
        val b = base?.takeIf { it.synced && it.lines.isNotEmpty() } ?: return null
        if (m.pairs.size < 3) return null
        val prev = b.source.replace(Regex("^((Namuwiki|Genius|Web|" + Regex.escape(pastedLabel()) + ") · )+"), "")
        val bare = b.copy(lines = b.lines.map { it.copy(trans = null, pron = null) }, source = prev)
        Pairs.lay(bare, m.pairs, wantKo())?.let { return it.copy(source = join(label, prev)) }
        val (r, n) = Pairs.apply(bare, m.pairs)
        return if (n >= maxOf(2, minOf(bare.lines.size, m.pairs.size) / 4)) r.copy(source = join(label, prev)) else null
    }

    /**
     * Puts [m]'s lines on the song: on its synced lyrics when they match them, otherwise as they are. The synced lyrics
     * are the ones picked by hand when there are; else [base] (what the song shows); else, when that is not synced or the
     * lines don't match it (user 12-02, "가끔 싱크용 가사를 못물어 오던데"), the providers' lyrics looked up now.
     */
    private fun link(t: Track, base: Lyrics?, m: Namuwiki.Match, fill: LyricsPins.Fill, log: StringBuilder? = null): Outcome {
        if (!m.hasLyrics) return Outcome.NOTHING
        log?.append("page lines: ${m.pairs.size} translated, ${m.plain.size} plain\n")
        val pin = pins.read(key(t))
        val sync = syncOf(pin)
        var r: Lyrics? = null
        var on: Lyrics? = null
        fun tried(what: String, l: Lyrics, got: Lyrics?) {
            val b = log ?: return
            b.append(what).append(": ").append(l.source.ifEmpty { "?" }).append(", ").append(l.lines.size).append(" lines → ")
            b.append(if (got == null) "the page's lines don't match them" else "laid on, ${got.lines.count { !it.trans.isNullOrEmpty() }} translated").append('\n')
        }
        if (sync != null) { r = merge(m, sync.second, fill.label); on = sync.second; tried("synced lyrics picked by hand", sync.second, r) }
        else {
            val shown = base?.takeIf { it.synced && pin == null }
            if (shown != null) { r = merge(m, shown, fill.label); on = shown; tried("the lyrics shown", shown, r) }
            if (r == null) {
                val looked = runCatching { auto(query(t)) }.getOrNull()?.takeIf { it.synced } ?: base?.takeIf { it.synced }
                    ?: if (pin == null) runCatching { kept(t) }.getOrNull()?.takeIf { it.synced } else null
                if (looked != null) { r = merge(m, looked, fill.label); on = looked; tried("synced lyrics looked up now", looked, r) }
                else log?.append("no synced lyrics to lay them on\n")
            }
        }
        val onSynced = r != null
        // (the synced lyrics picked by hand stay; these lines aren't theirs)
        if (!onSynced && sync != null) { log?.append("refused: they would replace the synced lyrics picked by hand\n"); return Outcome.NO_FIT }
        // (b106, user 12-13 "번역가사 붙이면 싱크 날아가는 경우도 있음", batta "chase": the page's lines did not fit the
        // synced lyrics shown and replaced them without timing. The synced lyrics shown stay and it is said; lines
        // without timing are kept only for a song that shows none. A song that is not on the player has no [base]: the ones it
        // would show were looked up above)
        if (!onSynced && (base != null && base.synced && base.lines.isNotEmpty() || pin == null && on?.lines?.isNotEmpty() == true)) {
            log?.append("refused: they would replace the synced lyrics shown with lines without timing\n"); return Outcome.NO_FIT
        }
        val out = r ?: unsynced(m, fill.label) ?: return Outcome.NOTHING
        if (out.lines.isEmpty()) return Outcome.NOTHING
        if (!onSynced) log?.append("saved without timing (the page's own lines)\n")
        val dur = if (onSynced) on!!.srcDurationMs else 0L
        return if (save(t, LyricsPins.Entry(fill.provider, fill.id, t.title, t.artist, dur, out.copy(srcDurationMs = dur),
            if (onSynced) sync?.first else null, if (onSynced) sync?.second else null, fill))) Outcome.OK else Outcome.NOTHING
    }

    private fun unsynced(m: Namuwiki.Match, label: String): Lyrics? = when {
        m.pairs.size >= 3 -> Pairs.plain(if (wantKo()) m.pairs else m.pairs.map { it.copy(ko = null) }, label)
        m.plain.size >= 4 -> Lyrics(m.plain.map { Line(-1, 0, it) }, synced = false, source = label)
        else -> null
    }

    private fun save(t: Track, e: LyricsPins.Entry): Boolean {
        if (!pins.write(key(t), e)) return false
        changed(t)
        return true
    }

    /**
     * "Synced lyrics: automatic": the page, text or video picked stays, on the providers' lyrics. The link is changed only once
     * its lines are on those; otherwise it stays as it was, and it is said why.
     */
    fun syncToAutomatic(t: Track): Outcome {
        val e = pins.read(key(t))
        val fill = e?.let { fillOf(it) }
        if (fill == null) { backToAutomatic(t); return Outcome.OK }
        val looked = runCatching { auto(query(t)) }.getOrNull()?.takeIf { it.synced && it.lines.isNotEmpty() } ?: return Outcome.NOTHING
        val again = fillAgain(e, fill, looked)
        val out = again.lyrics ?: return if (again.read) Outcome.NO_FIT else Outcome.NOTHING
        val dur = looked.srcDurationMs
        return if (save(t, LyricsPins.Entry(fill.provider, fill.id, t.title, t.artist, dur, out.copy(srcDurationMs = dur), null, null, fill))) Outcome.OK else Outcome.NOTHING
    }

    /** "Translation and pronunciation: automatic": the synced lyrics picked stay, as they were loaded. */
    fun fillToAutomatic(t: Track) {
        val sync = syncOf(pins.read(key(t)))
        if (sync == null) { backToAutomatic(t); return }
        val (c, l) = sync
        save(t, LyricsPins.Entry(c.provider, c.id, c.title, c.artist, c.durationMs, l, c, l, null))
    }

    fun backToAutomatic(t: Track) { pins.remove(key(t)); changed(t) }

    // ---- a lyric video read by hand (0.0.15 OCR O1) -------------------------------------------------------------------

    /**
     * What a lyric video read by hand would go on, asked before it is read: a song linked by hand, its picked synced
     * lyrics (or the synced lyrics its picked lines are on); else [shown], the lyrics it shows. A translation there is
     * no reason not to (O2). Worker thread.
     */
    fun videoOn(t: Track, shown: Lyrics?): VideoOn {
        val e = pins.read(key(t)) ?: return if (shown != null && shown.synced && shown.lines.isNotEmpty()) VideoOn.OK else VideoOn.NO_SYNC
        if (!e.none && e.provider == LyricsEdit.SRC_LOCAL) return VideoOn.WRITTEN
        return if (videoBase(e) != null) VideoOn.OK else VideoOn.NO_SYNC
    }

    /**
     * (user 12-03, synced lyrics and translation picked apart; 0.0.15 OCR O1, "손으로 영상 읽기는 번역 쪽을 고른 것") the
     * lines of a lyric video read by hand ([video], [title], its timed Korean [cues]) on a song linked by hand: kept in its
     * pin as the translation picked ([LyricsPins.Entry.fill] the video, its cues kept with it), on the picked synced
     * lyrics, whose pick stays. Null: the song is not linked by hand (the lyrics it shows take them, [VideoOcr.handOn]);
     * false: nothing to put them on, or they did not line up (the pin stays as it was). Worker thread.
     */
    fun putVideo(t: Track, video: String, title: String, cues: List<VideoOcr.Cue>): Boolean? {
        val e = pins.read(key(t)) ?: return null
        if (!e.none && e.provider == LyricsEdit.SRC_LOCAL) return false
        val base = videoBase(e) ?: return false
        val out = VideoOcr.applyCues(base, cues, key(t), title)?.lyrics ?: return false
        val sync = syncOf(e)
        val fill = LyricsPins.Fill(VIDEO, video, title, VideoOcr.cuesJson(cues).toString())
        return save(t, LyricsPins.Entry(VIDEO, video, t.title, t.artist, base.srcDurationMs, out, sync?.first, sync?.second, fill))
    }

    /**
     * The synced lyrics a video's lines go on in a pin, their translation dropped: the picked synced lyrics as loaded;
     * else (lines picked on automatic timing) the pin's lyrics without the lines filled in on them. Null: none.
     */
    private fun videoBase(e: LyricsPins.Entry): Lyrics? {
        if (e.none) return null
        syncOf(e)?.let { (_, l) -> return l.takeIf { it.synced && it.lines.isNotEmpty() }?.let { VideoOcr.bare(it) } }
        val l = e.lyrics?.takeIf { it.synced && it.lines.isNotEmpty() } ?: return null
        val prev = l.source.replace(Regex("^((YouTube OCR|Namuwiki|Genius|Web|" + Regex.escape(pastedLabel()) + ") · )+"), "")
        return l.copy(lines = l.lines.map { it.copy(trans = null, pron = null) }, source = prev, transBy = null, page = null)
    }

    /** A video fill's kept lines on the synced lyrics [r] (their translation dropped), or null when they don't line up. */
    private fun videoLines(r: Lyrics, f: LyricsPins.Fill): Lyrics? {
        val cues = runCatching { VideoOcr.cuesOf(org.json.JSONArray(f.text ?: return null)) }.getOrNull() ?: return null
        return VideoOcr.handOn(r, cues, null, f.label)
    }

    // ---- written by hand (old LyricsEdit) ------------------------------------------------------------------------

    /** The lyrics the user wrote for the song ([LyricsEdit]), or null. */
    fun local(t: Track): Lyrics? = pins.read(key(t))?.takeIf { it.provider == LyricsEdit.SRC_LOCAL }?.lyrics

    /** Saves the editor's text as the song's lyrics (they win over every source), named [label]. False: nothing to save. */
    fun saveLocal(t: Track, raw: String?, label: String): Boolean {
        val r = LyricsEdit.parse(raw) ?: return false
        val done = LyricsText.fitEnds(r.copy(source = label, srcDurationMs = t.durationMs), t.durationMs)
        return save(t, LyricsPins.Entry(LyricsEdit.SRC_LOCAL, "", t.title, t.artist, t.durationMs, done))
    }

    /** One provider's lyrics for the song as the editor's template (old LyricsEdit.template). Worker thread. */
    fun template(t: Track, id: String): Lyrics? = runCatching {
        val q = query(t)
        val want = wantKo()
        if (id == NAMU) {
            val timing = providers.firstOrNull { it.id == "netease" }?.let { p -> runCatching { p.lookup(q, want) }.getOrNull() }
            NamuFill(namu).fill(q, timing, want)?.takeIf { it.source.contains("Namuwiki") }
        } else providers.firstOrNull { it.id == id }?.lookup(q, want)
    }.getOrNull()?.takeIf { it.lines.isNotEmpty() }

    fun noLyrics(t: Track) { pins.writeNone(key(t)); changed(t) }

    fun pinned(t: Track): Boolean = pins.has(key(t))

    /** What is picked by hand now: (synced lyrics, filled lines); null for automatic. Names for the sheet. */
    fun picked(t: Track): Pair<String?, String?> {
        val e = pins.read(key(t)) ?: return null to null
        if (e.none) return null to null
        // (old describe: lyrics written by hand are named by their label, "내가 저장한 가사")
        if (e.provider == LyricsEdit.SRC_LOCAL) return (e.lyrics?.source?.ifEmpty { null } ?: e.provider) to null
        val s = syncOf(e)?.first?.let { c -> providerName(c.provider) + if (c.title.isNotEmpty()) " · " + c.title else "" }
        val f = fillOf(e)?.let { x ->
            val what = when (x.provider) {
                NAMU -> x.id
                WEB -> runCatching { java.net.URI(x.id).host }.getOrNull() ?: x.id
                GENIUS -> x.id.substringAfterLast('/')
                VIDEO -> x.label   // (the video's title, 0.0.15 OCR O1)
                else -> ""
            }
            providerName(x.provider).let { if (what.isEmpty()) it else "$it · $what" }
        }
        return s to f
    }

    // ---- pages ----------------------------------------------------------------------------------------------------

    /**
     * The lyrics on one Genius page (old LyricsGenius.pageMatch): its lines, with the Korean translation page's lines
     * when wanted. A page of Korean lines only (a translation page) is paired line by line with [base] when the counts agree.
     */
    private fun geniusMatch(url: String, base: Lyrics?): Namuwiki.Match? {
        val html = runCatching { http.get(url, emptyMap(), 7000) }.getOrNull() ?: return null
        val all = Genius.pageLines(html)
        val lines = all.filter { !Genius.isSection(it) }
        if (lines.size < 4) return null
        if (lines.count { LyricsText.hasHangul(it) } * 2 > lines.size) {
            val b = base?.lines?.map { it.text }?.filter { it.isNotBlank() }
            if (b != null && b.size == lines.size && b.none { LyricsText.hasHangul(it) })
                return Namuwiki.Match(b.indices.map { PageLine(b[it], lines[it]) }, b)
            return Namuwiki.Match(emptyList(), lines)
        }
        var pairs: List<PageLine> = emptyList()
        if (wantKo()) {
            val id = GENIUS_SONG.find(html)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toLongOrNull()
            val ko = id?.let { genius.koreanTranslationUrl(it) }
            if (ko != null) pairs = Genius.pair(all, genius.lines(ko))
        }
        return Namuwiki.Match(pairs, lines)
    }

    /** The lyric lines on one page the user chose (old LyricsWeb.pageMatch); null when it has none that look like a song. */
    private fun webMatch(page: String, log: StringBuilder? = null): Namuwiki.Match? {
        val a = runCatching { http.answer(page, emptyMap(), 7000) }.getOrNull()
        val html = a?.body ?: run { log?.append("HTTP ${a?.code ?: "failed"}\n"); return null }
        return webMatchOf(html, log)
    }

    private fun webMatchOf(html: String, log: StringBuilder? = null): Namuwiki.Match? {
        val pairs = WebPage.pagePairs(html)
        log?.append("${html.length} chars, ${pairs.size} line pairs\n")
        if (pairs.size < 3) return null
        return Namuwiki.Match(pairs, pairs.map { it.orig })
    }

    companion object {
        const val GENIUS = "genius"
        const val NAMU = "namu"
        const val WEB = "web"
        const val PASTE = "paste"
        const val YOUTUBE = "youtube"
        /** A lyric video's lines read by hand as the translation (0.0.15 OCR O1). */
        const val VIDEO = "video"
        /** Each provider's search gets this long (old L1-B2). */
        const val PROVIDER_TIMEOUT_MS = 6000L
        private val GENIUS_SONG = Regex("genius://songs/(\\d+)|\"song_id\"\\s*:\\s*(\\d+)")

        /**
         * Old L1-B3, smaller is better: title level × 400 + artist level × 400 + min(length difference in s, 600) (30 when
         * a length is unknown) + 150 for plain-only lyrics + 100 for a version mismatch.
         */
        fun score(title: String, artist: String, durationMs: Long, c: LyricsCand): Int = lyricsCandScore(title.wire(), artist.wire(), durationMs, c.wire())

        /** The Namuwiki article an address points at, or null for another address. */
        fun namuDocOf(url: String): String? {
            val u = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return null
            if (!"https".equals(u.scheme, true)) return null
            val host = (u.host ?: "").lowercase()
            if (host != "namu.wiki" && !host.endsWith(".namu.wiki")) return null
            val p = u.rawPath ?: return null
            if (!p.startsWith("/w/") || p.length <= 3) return null
            return runCatching { java.net.URLDecoder.decode(p.substring(3).replace("+", "%2B"), "UTF-8") }.getOrNull()
        }

        fun isGenius(url: String): Boolean {
            val u = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
            val host = (u.host ?: "").lowercase()
            return "https".equals(u.scheme, true) && (host == "genius.com" || host.endsWith(".genius.com"))
        }

        /**
         * Pasted lyrics (old parsePasted). A line in another script followed by one Korean line is (original,
         * translation); followed by two, (original, pronunciation, translation), as Namuwiki writes them. Text that does
         * not mostly follow that shape is taken as plain lines.
         */
        fun parsePasted(text: String?): Namuwiki.Match {
            val lines = text.orEmpty().replace("\r", "").split("\n")
                .map { it.replace(' ', ' ').replace(Regex("\\[[0-9]+]"), "").trim() }.filter { it.isNotEmpty() }
            val pairs = ArrayList<PageLine>()
            val origs = ArrayList<String>()
            var covered = 0
            var i = 0
            while (i < lines.size) {
                val l = lines[i]
                if (LyricsText.hasHangul(l)) { i++; continue }
                var h = 0
                while (h < 3 && i + 1 + h < lines.size && LyricsText.hasHangul(lines[i + 1 + h])) h++
                when (h) {
                    1 -> { pairs += PageLine(l, lines[i + 1]); covered += 2 }
                    2 -> { pairs += PageLine(l, lines[i + 2], lines[i + 1]); covered += 3 }
                }
                origs += l
                i += 1 + (if (h == 1 || h == 2) h else 0)
            }
            if (pairs.size >= 3 && covered * 10 >= lines.size * 7) return Namuwiki.Match(pairs, origs)
            return Namuwiki.Match(emptyList(), lines)
        }
    }
}
