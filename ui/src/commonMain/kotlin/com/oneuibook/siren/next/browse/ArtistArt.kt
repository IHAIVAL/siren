package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.ArtistHead
import com.oneuibook.siren.next.core.ffi.ArtistMotionWay
import com.oneuibook.siren.next.core.ffi.ArtistOutcome
import com.oneuibook.siren.next.core.ffi.ArtistPic
import com.oneuibook.siren.next.core.ffi.ArtistPx
import com.oneuibook.siren.next.core.ffi.HeadMotion
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.core.ffi.NetFailure
import com.oneuibook.siren.next.core.ffi.NetHeader
import com.oneuibook.siren.next.core.ffi.SourceNet
import com.oneuibook.siren.next.core.ffi.appleNorm
import com.oneuibook.siren.next.core.ffi.applePageAllowed
import com.oneuibook.siren.next.core.ffi.artistHeadMotion
import com.oneuibook.siren.next.core.ffi.artistLine
import com.oneuibook.siren.next.core.ffi.artistOnPage
import com.oneuibook.siren.next.core.ffi.artistPicAllowed
import com.oneuibook.siren.next.core.ffi.artistTitle
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject

/**
 * An artist's photo, logo and page colours from Apple Music's PUBLIC artist page (docs/ARTIST_PAGE_PLAN.md §2, user 12-07
 * "그럼 오프라인 데이터 포함 개시"): no sign-in, no token; the iTunes search finds the candidates (L1), one whose songs
 * share a title with the artist's songs on Spotify is taken (L2, a same-named other artist is turned away), its web
 * page's server data gives the header (L3). Only these hosts are asked, over https, with size limits (L4); what is sent
 * is the artist's name and Apple's artist id, with one fixed browser User-Agent (L5). The core's
 * (core/siren-sources/src/apple/artist.rs).
 *
 * Blocking, off the main thread. [net]: a test's answers (saved pages) in the network's place.
 */
object ArtistArt {
    /** What is taken of a page and of a picture (the core's limits). */
    const val MAX_HTML = 3 * 1024 * 1024
    const val MAX_PIC = 4 * 1024 * 1024
    const val HERO_W = 1280
    /** The round photo's width: enough for the widest circle the head draws (280dp at 3x). */
    const val ROUND_W = 840
    const val LOGO_W = 840
    /** (2.0.0 b68 item 17 R4) Widest the round head draws ([ArtistLook.ROUND_MAX]) and the logo ([LOGO_MAX_DP]), in dp. */
    const val ROUND_MAX_DP = 280
    const val LOGO_MAX_DP = 420

    /**
     * (R4) The widths asked of Apple's picture host. The defaults are what was always asked. [of] fits the round photo
     * and the logo to what this screen draws at most (never more than the defaults); the wide photo stays [HERO_W]: the
     * head cuts it to its own height, wider than the page (a 16:9 photo under a phone's 1.15 × width head is drawn about
     * 2200 px wide), so a smaller one would only be blurrier.
     */
    data class Px(val hero: Int = HERO_W, val round: Int = ROUND_W, val logo: Int = LOGO_W) {
        companion object {
            fun of(density: Float): Px = Px(HERO_W,
                minOf(ROUND_W, Math.ceil(ROUND_MAX_DP * density.toDouble()).toInt()).coerceAtLeast(1),
                minOf(LOGO_W, Math.ceil(LOGO_MAX_DP * density.toDouble()).toInt()).coerceAtLeast(1))
        }
        internal fun wire() = ArtistPx(hero, round, logo)
    }

    /** One answer: its HTTP code, its body (null: none, or over the limit), where it moves to (a redirect). */
    class Got(val code: Int, val body: ByteArray?, val location: String? = null, val tooBig: Boolean = false) {
        internal fun answer(): NetAnswer? = when {
            tooBig -> throw NetFailure.TooLong()
            body == null && code == 200 -> null
            else -> NetAnswer(code, listOfNotNull(location?.let { NetHeader("location", it.wire()) }), body ?: ByteArray(0))
        }
    }

    fun interface Net { fun get(url: String, max: Int): Got? }

    @Volatile var net: Net? = null

    private fun source(): SourceNet = net?.let { n -> CoreNet.madeUp { r -> n.get(r.url, r.most?.toInt() ?: Int.MAX_VALUE)?.answer() } } ?: CoreNet.sources

    /** (2.0.0 b68 item 17 R3) Steps of one look-up asked side by side (the artist's songs and its page; photo and logo). */
    private val pool: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "artist-art").apply { isDaemon = true }
    }

    /** [f] started on its own thread (R3); its answer is the future's. */
    fun <T> async(f: () -> T): java.util.concurrent.Future<T> = pool.submit(java.util.concurrent.Callable { f() })

    /** A future's answer, null when it failed or was cancelled. */
    fun <T> java.util.concurrent.Future<T>.answer(): T? = runCatching { get() }.getOrNull()

    /**
     * (2.0.0 b68 item 17 R6) How long a look-up's steps took, for the self-test: "step N ms" for a step timed, "step at
     * N ms" for a moment counted from the start. Steps run side by side may end in any order.
     */
    class Times {
        private val t0 = System.nanoTime()
        private val parts = java.util.Collections.synchronizedList(ArrayList<String>())
        private fun ms(from: Long) = (System.nanoTime() - from) / 1_000_000
        fun <T> time(step: String, f: () -> T): T { val s = System.nanoTime(); try { return f() } finally { parts += "$step ${ms(s)} ms" } }
        internal fun add(steps: List<String>) { parts += steps }
        fun mark(step: String) { parts += "$step at ${ms(t0)} ms" }
        fun line(): String = synchronized(parts) { parts.joinToString(", ") }
    }

    /** A picture's address and size. */
    data class Pic(val url: String, val w: Int, val h: Int) {
        internal fun wire() = ArtistPic(url.wire(), w, h)
    }

    /**
     * What Apple's page gives (colours as 0xAARRGGBB, 0 when it gave none): the photo, the logo (null: the artist has
     * none, most do not), the page colours and the moving photo's HLS address (empty: none). [wide]: which of the two
     * head shapes the artist has (see [parsePage]) — true, the photo goes across the page; false, [hero] is the square
     * cut for a round photo.
     */
    data class Found(
        val appleId: String, val page: String, val hero: Pic?, val logo: Pic?,
        val bg: Int, val text1: Int, val key: Int, val motion: String, val wide: Boolean = true,
        /** The moving photo's width over its height (1: square), from its key's "16x9"-like name. */
        val motionAspect: Float = 1f,
        /** The head's video keys as the page has them ("videoArtwork.motionArtistSquare1x1", "wideVideoArtwork=null"), for the self-test line. */
        val videoKeys: List<String> = emptyList(),
    ) {
        internal fun wire() = ArtistHead(appleId.wire(), page.wire(), hero?.wire(), logo?.wire(), bg, text1, key,
            HeadMotion(motion.wire(), motionAspect, videoKeys.wire()), wide)
    }

    private fun ArtistPic.app() = Pic(url, w, h)
    private fun ArtistHead.app() = Found(appleId, page, hero?.app(), logo?.app(), bg, text1, key, motion.url, wide, motion.aspect, motion.keys)
    private fun ArtistOutcome.app() = Outcome(found?.app(), stage, code, host, note)

    /** How a look-up went (the self-test's `artist art:` line): what was found, or at which step it stopped and why. */
    data class Outcome(val found: Found?, val stage: String, val code: Int = 0, val host: String = "", val note: String = "") {
        /** True when Apple answered and none of its artists is this one (asked again after 14 days); false: it could not tell. */
        val none get() = found == null && stage == "match"
        fun line(): String = artistLine(ArtistOutcome(found?.wire(), stage.wire(), code, host.wire(), note.wire()))
    }

    /** True for an address of Apple's pages or search (https, no other port, no user). */
    fun pageAllowed(url: String): Boolean = applePageAllowed(url.wire())

    /** True for an address of Apple's pictures (is1-ssl … is5-ssl.mzstatic.com). */
    fun picAllowed(url: String): Boolean = artistPicAllowed(url.wire())

    /** A name as compared: NFKC, lower case, letters and digits only. */
    fun norm(s: String): String = appleNorm(s.wire())

    /** A song or record title as compared: without what is in brackets, after "feat." or " - " (an edition), then [norm]. */
    fun title(s: String): String = artistTitle(s.wire())

    /**
     * The header of an Apple artist page's HTML; null when the page has no server data or no artist header in it. The
     * page says by what it has which of the two head shapes the artist has: [Found.wide].
     */
    fun parsePage(html: String, appleId: String, page: String, px: Px = Px()): Found? = artistOnPage(html.wire(), appleId.wire(), page.wire(), px.wire())?.app()

    /**
     * The head's moving photo: every Apple HLS address under a key of the head with "video" in its name, the square one
     * first, then a wide one (b92, user 12-12). (address, width over height, the keys seen).
     */
    fun pickMotion(head: JSONObject): Triple<String, Float, List<String>> = artistHeadMotion(head.toString().wire()).let { Triple(it.url, it.aspect, it.keys) }

    /**
     * The artist [name] on Apple (L1–L3). [country]: the Spotify account's (two letters), else "us"; when its store has
     * no such name, Japan's and the US's are asked once each. [known]: titles of the artist's songs and records on Spotify;
     * with none, nothing is taken (a same-named other artist cannot be told apart) and the outcome is not a "none".
     */
    fun find(name: String, country: String, known: Collection<String>, px: Px = Px(), times: Times = Times()): Outcome {
        val way = webMotion?.let { w ->
            object : ArtistMotionWay {
                override fun motion(id: String, country: String): HeadMotion? =
                    runCatching { w(id, country) }.getOrNull()?.let { (url, aspect, keys) -> HeadMotion(url.wire(), aspect, keys.wire()) }
            }
        }
        val l = source().artistFind(name.wire(), country.wire(), known.map { it.wire() }, px.wire(), way)
        times.add(l.times)
        return l.outcome.app()
    }

    /**
     * b97 (user 12-12 "항상", the web player's token): the artist's moving photo from Apple's catalog
     * ([com.oneuibook.siren.next.art.AppleWeb.artistMotion]), asked for every artist found; the public page's own one
     * stays when the catalog gives none. Null (tests, CI): the page's alone.
     */
    @Volatile var webMotion: ((id: String, country: String) -> Triple<String, Float, List<String>>?)? = null

    /** L3: the artist's page read (one redirect within music.apple.com followed). */
    fun page(id: String, link: String, px: Px = Px()): Outcome = source().artistPage(id.wire(), link.wire(), px.wire()).app()

    /** A picture's bytes (Apple's picture hosts only, at most [MAX_PIC]); null when it could not be had. */
    fun picture(url: String): ByteArray? = source().artistPicture(url.wire())
}
