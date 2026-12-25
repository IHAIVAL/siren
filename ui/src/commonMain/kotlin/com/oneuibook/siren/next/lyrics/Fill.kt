package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.FillOrder
import com.oneuibook.siren.next.core.ffi.FillTurn
import com.oneuibook.siren.next.core.ffi.Filling
import com.oneuibook.siren.next.core.ffi.LooseAsk
import com.oneuibook.siren.next.core.ffi.LyricsFiller
import com.oneuibook.siren.next.core.ffi.LyricsStop
import com.oneuibook.siren.next.core.ffi.MissFile
import com.oneuibook.siren.next.core.ffi.OwnTitleAsk
import com.oneuibook.siren.next.core.ffi.Reach
import com.oneuibook.siren.next.core.ffi.SearchOnce
import com.oneuibook.siren.next.core.ffi.lyricsKoreanShare
import com.oneuibook.siren.next.core.ffi.pageEnough
import com.oneuibook.siren.next.core.ffi.pageOnLyrics
import com.oneuibook.siren.next.core.ffi.webKindId
import com.oneuibook.siren.next.core.ffi.webPagePlace
import com.oneuibook.siren.next.core.ffi.webPagePlainFits
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import java.io.File
import com.oneuibook.siren.next.core.ffi.Lyrics as CoreLyrics
import com.oneuibook.siren.next.core.ffi.SongQuery as CoreSong

/**
 * A source that fills in after the synced providers (§3.3): Korean lines for lyrics that have none, or the lyrics
 * themselves when no provider had any.
 */
interface FillSource {
    val id: String
    /** [base]: the lyrics so far (null: none). The lyrics with this source's lines, or null when it had nothing usable. */
    fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics?
}

/**
 * The fill order (0.0.7 feedback 18, "웹가사 우선도 티스토리 나무위키 블로그": it was 12-02's "web search → Namuwiki"):
 * Tistory posts the web search found → Namuwiki → the other pages it found (Naver blogs and the rest) → YouTube →
 * Genius. A source is asked only while the lyrics still want it: none yet, or a foreign song without its Korean lines.
 * A source that found nothing for a song is not asked again for three days ([misses]).
 * (core/siren-lyrics, find/fill.rs)
 */
class Fill(internal val sources: List<FillSource>, private val misses: Misses? = null) {
    private val core = FillOrder(sources.map { it.turn() }, misses?.core)

    /**
     * [ids]: Settings > Lyrics' switched-on fill sources in the user's order (null: all, the built-in order). [loose]: the
     * lyrics of another version of the song ([Loose]), asked when nothing had lyrics, right after Namuwiki (old order:
     * "if (r == null) r = LyricsSearch.loose(…)" in Namuwiki's turn), or after the last source when Namuwiki is off.
     * [stop]: true once the song is no longer wanted (Q3): no further source is asked.
     */
    fun run(q: LyricsQuery, start: Lyrics?, wantKo: Boolean, key: String, ids: List<String>? = null, loose: ((LyricsQuery) -> Lyrics?)? = null,
            stop: () -> Boolean = { false }): Lyrics? = core.run(q.wire(), start?.wire(), wantKo, key.wire(), ids,
        loose?.let { find -> object : LooseAsk { override fun find(query: CoreSong): CoreLyrics? = runCatching { find(query.app()) }.getOrNull()?.wire() } },
        object : LyricsStop { override fun stopped(): Boolean = runCatching(stop).getOrDefault(false) })?.app()

    /** Whether the sources answered at the last [run] for the song [key]; silent: it still lacks what one that did not may have. */
    fun reach(key: String): Reach = core.reach(key.wire())

    /** A song's misses are forgotten: the next [run] asks every source again. */
    fun forget(key: String) { misses?.forget(key) }

    companion object {
        /** The loose lookup's id in the trail (the source sheet's "다른 버전 가사"). */
        const val LOOSE = "loose"

        /** The share of the lines wanting a Korean line (sung, with letters, not Korean already) that have one. */
        fun share(r: Lyrics): Float = lyricsKoreanShare(r.wire())

        /** The user's order (0.0.7 feedback 18, 12-07): yure.me → Tistory → Namuwiki → other blogs → YouTube → Genius (Bugs removed, user 12-20 "웹 출처에 벅스 지우라니까"). */
        fun default(http: LyricsHttp, missFile: File, player: ((String) -> JSONObject?)? = null): Fill {
            val web = WebSearch(http, GoogleSearch::search)
            val namu = NamuFill(Namuwiki(http, web))
            return Fill(listOf(WebTop(http, Found(web), namu = namu), namu,
                YouTubeFill(YouTube(http, player)), GeniusFill(Genius(http))), Misses(missFile).also { it.dropBefore301() })
        }
    }
}

/** A fill source of the core's (core/siren-lyrics, find/fill.rs). */
abstract class CoreFill internal constructor(internal val core: FillTurn) : FillSource {
    /** Why it had nothing goes to [FillWhy]. */
    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? = core.fill(q.wire(), base?.wire(), wantKo).app()
}

/** The lyrics, or null and [FillWhy] says why. */
internal fun Filling.app(): Lyrics? {
    val l = lyrics
    if (l == null && why.isNotEmpty()) { if (flaky) FillWhy.failed(why) else FillWhy.none(why) }
    return l?.app()
}

/** This source as the core asks it: its own, or one made here (a test's), which says why it had nothing by [FillWhy]. */
private fun FillSource.turn(): FillTurn = (this as? CoreFill)?.core ?: FillTurn.own(let { s ->
    object : LyricsFiller {
        override fun id() = s.id
        override fun fill(query: CoreSong, base: CoreLyrics?, wantKo: Boolean): Filling {
            FillWhy.clear()
            val r = runCatching { s.fill(query.app(), base?.app(), wantKo) }
            val why = r.exceptionOrNull()?.let { FillWhy.Why("stopped: " + it.javaClass.simpleName, flaky = true) } ?: FillWhy.take()
            return Filling(r.getOrNull()?.wire(), why?.text.wire(), why?.flaky == true)
        }
    }
})

/**
 * Why a fill source's last answer on this thread was "nothing" (3.0.1 N9: the source sheet and the self test said only
 * "없음", so a Namuwiki miss could not be told from a bot check), and whether it may be different soon ([Why.flaky], N3:
 * a bot check, a time-out, a server error or a search that did not answer is not remembered as the song having none).
 * A source says it just before it returns null; [Fill] takes it.
 */
object FillWhy {
    data class Why(val text: String, val flaky: Boolean)
    private val now = ThreadLocal<Why?>()

    /** Nothing there for this song: remembered three days. */
    fun none(why: String) = now.set(Why(why.take(MAX), false))

    /** Nothing this time (no answer, a bot check, a server error): asked again at the next lookup. */
    fun failed(why: String) = now.set(Why(why.take(MAX), true))

    internal fun clear() = now.remove()
    internal fun take(): Why? = now.get().also { now.remove() }

    private const val MAX = 90
}

/**
 * "Nothing there" per song and source, kept [ttlMs] on disk (old app: 3 days for the web, 14 for Genius / YouTube).
 * (core/siren-lyrics, find/misses.rs)
 */
class Misses(file: File?, ttlMs: Long = 3L * 24 * 3600 * 1000, now: (() -> Long)? = null) {
    internal val core = MissFile.open(file?.path?.wire(), ttlMs, now?.let(::ticking))

    fun isMiss(key: String, what: String): Boolean = core.isMiss(key.wire(), what.wire(), null)

    /** As [isMiss] with a shorter time of its own ([ttl] ≤ the file's, 2.0.0 b68 L3). */
    fun isMiss(key: String, what: String, ttl: Long): Boolean = core.isMiss(key.wire(), what.wire(), ttl)

    fun miss(key: String, what: String) = core.miss(key.wire(), what.wire())

    /** Every song's misses of [what] exactly go (a rule that wrote them changed, 2.0.0 b68 L5). */
    fun dropWhat(what: String) = core.dropWhat(what.wire())

    /**
     * The misses written before 3.0.1 go, once for this file (3.0.1 N3): Namuwiki's ("not this song's article" for a name
     * written another way, bot checks, time-outs kept as none) and the web's for Korean lines; those songs are asked
     * again. A mark is kept with the misses after it ran.
     */
    fun dropBefore301() = core.dropBefore301()

    /** Forgets a song's misses (the user asks for its lyrics again). */
    fun forget(key: String) = core.forget(key.wire())
}

/**
 * A page's lines on lyrics: laid on synced ones ([Pairs.lay]: word-synced keep their lines, line-synced take the page's,
 * the page's other text left out), else matched line by line.
 */
internal fun onLyrics(base: Lyrics, pairs: List<PageLine>, source: String, keepMissing: Pairs.Keep): Lyrics? =
    pageOnLyrics(base.wire(), pairs.wire(), source.wire(), with(Pairs) { keepMissing.wire() })?.app()

/**
 * The pairs' Korean lines on [base] by their text, when a quarter of the lines (at least 2) match; null otherwise
 * (another song or version; old LyricsGenius.apply).
 */
internal fun enough(base: Lyrics, pairs: List<PageLine>): Lyrics? = pageEnough(base.wire(), pairs.wire())?.app()

internal fun join(a: String, b: String) = if (b.isEmpty()) a else "$a · $b"

/**
 * One song's web search, asked once for both of [WebFill]'s turns (the Tistory posts first, the other pages after
 * Namuwiki): the last few queries' links are kept.
 */
class Found(web: WebSearch) {
    internal val core = SearchOnce(web.core)
}

/**
 * Blogs and lyric pages a web search finds, in the search's own rank order (user 12-02); [which] of them: the Tistory
 * posts ([TISTORY], asked before Namuwiki) or the others ([OTHERS], after it).
 */
class WebFill(http: LyricsHttp, found: Found, which: String = OTHERS) : CoreFill(FillTurn.web(LyricsHttp.net(http), found.core, which == TISTORY)) {
    override val id = which

    companion object {
        const val TISTORY = "tistory"
        const val OTHERS = "web"
    }
}

/**
 * yure.me (user 12-07, "출처 우선에 yure.me도 추가"): a site of Japanese and English songs with the original, the
 * pronunciation and the Korean line of each lyric line (a Next.js page, read by [WebPage.pagePairs]); first in the fill
 * order. Its pages come from the song's web search; only a foreign song with no Korean lines yet asks the search once
 * more, for "site:yure.me".
 */
class YureFill(http: LyricsHttp, found: Found) : CoreFill(FillTurn.yure(LyricsHttp.net(http), found.core)) {
    override val id = ID

    companion object {
        const val ID = "yure"
        const val LABEL = "yure.me"
    }
}

/**
 * The web's pages as one turn (b84, user 12-12 "가사 출처우선도 재조정", "걍 웹 최상단. 근데 읽기쉬운 순으로"; it was
 * yure.me → Tistory → Namuwiki → the other blogs, each a turn of its own): the song's web search's top pages of the kinds
 * switched on ([kinds]: yure.me, Tistory, the other pages), at most six read, and (3.0.1, user card 12-19 "yure·나무위키
 * 먼저") Namuwiki's article in the same turn ([namu], when [NAMU] is among [kinds]).
 *
 * One search (3.0.1 P2): its namu.wiki links go to Namuwiki, the rest are the pages; Namuwiki's own article names are asked
 * while it runs (P7). For Korean lines on lyrics every answer is laid on them and the one covering the most lines
 * ([Fill.share]) is taken; one that covers 95 % ends the reading; of answers within 5 % of the best the first in
 * [rank] (yure.me and Namuwiki, Tistory, Naver blogs, the others), then the higher in the search. With no lyrics yet,
 * only a page that is plainly this song's lyrics ([plainFits], P6), by the same order. A Japanese or English song with no
 * yure.me page among them asks for one ("site:yure.me") as before.
 */
class WebTop(private val http: LyricsHttp, private val found: Found, private val kinds: Set<String> = KINDS, private val namu: NamuFill? = null) :
    CoreFill(FillTurn.webTop(LyricsHttp.net(http), found.core, kinds.toList(), namu?.core)) {
    override val id = ID

    /** This source with only [k] of the page kinds (Settings > Lyrics' switched-on ones). */
    fun only(k: Set<String>) = if (k == kinds) this else WebTop(http, found, k, namu)

    companion object {
        const val ID = "web"
        const val NAMU = "namu"
        val KINDS = setOf(YureFill.ID, WebFill.TISTORY, WebFill.OTHERS)

        fun kind(url: String) = webKindId(url.wire())

        /** The order among answers about as good (user card 12-19): yure.me and Namuwiki, Tistory, Naver blogs, the others. */
        fun rank(url: String?): Int = webPagePlace(url?.wire())

        /**
         * A page that is plainly this song's lyrics, for a song with none yet (3.0.1 P6: a list of a singer's karaoke
         * numbers passed): the song's title in the page's title or first heading, the artist named, 12 lines at least,
         * half of the originals 6 letters or more.
         */
        fun plainFits(html: String, pairs: List<PageLine>, q: LyricsQuery): Boolean =
            webPagePlainFits(html.wire(), pairs.wire(), q.primary.wire(), listOfNotNull(q.clean, q.alt).wire())
    }
}

/** Namuwiki's article (old resolveWithNamuPriority, as a fill source). */
class NamuFill(namu: Namuwiki) : CoreFill(FillTurn.namu(namu.core, OWN_TITLE)) {
    override val id = "namu"

    private companion object {
        val OWN_TITLE = object : OwnTitleAsk { override fun resolve(query: CoreSong): String? = runCatching { LyricsTitle.resolve(query.app()) }.getOrNull()?.wire() }
    }
}
