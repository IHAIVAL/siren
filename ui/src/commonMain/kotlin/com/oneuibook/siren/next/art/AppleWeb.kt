package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.art.AppleMotion.app
import com.oneuibook.siren.next.art.AppleMotion.max
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.AppleCatalog
import com.oneuibook.siren.next.core.ffi.LyricsClock
import com.oneuibook.siren.next.core.ffi.SourceNet
import com.oneuibook.siren.next.core.ffi.appleApiAllowed
import com.oneuibook.siren.next.core.wire

/**
 * b97 (user 12-12 "bitchord 구현법을 참고해 걍 안되는건 전부", "움직이는 커버는 그냥 아직도 작동을 처 안해", and "항상"
 * to the card on Apple's web player token): Apple's catalog API with the anonymous token Apple's own web player
 * (music.apple.com) carries in its script: the album search, an album's moving covers and editor's notes, the moving
 * photo of an artist page's head. No BitChord code is copied.
 *
 * The core's (core/siren-sources/src/apple/catalog.rs). The token stays there, in memory: it goes to
 * amp-api.music.apple.com only and is never written, logged or given to anything here ([state] says only whether one was
 * read and when it ends).
 *
 * Blocking, off the main thread. [net]: a test's answers in the network's place.
 */
object AppleWeb {
    /** After a read of the token that failed (the core's). */
    const val BACKOFF_MS = 30L * 60 * 1000
    /** Redirects followed within the web player's host for one page (the core's). */
    const val MAX_HOPS = 2

    fun interface Net { fun get(url: String, max: Int, headers: Map<String, String>): AppleMotion.Got? }
    @Volatile var net: Net? = null
    @Volatile var clock: () -> Long = System::currentTimeMillis

    private val core by lazy { AppleCatalog.open(object : LyricsClock { override fun now() = clock() }) }

    private fun source(): SourceNet = net?.let { n ->
        CoreNet.madeUp { r -> n.get(r.url, r.max(), r.headers.associate { it.name to it.value })?.answer() }
    } ?: CoreNet.sources

    /** Why the last token read failed (the self test), or null. */
    val lastFault: String? get() = core.lastFault()

    /** Forget the token and the wait (tests; Settings' clear). */
    fun reset() = core.reset()

    fun apiAllowed(url: String) = appleApiAllowed(url.wire())

    /** The self test: whether a token is held, and for how long more (never the token). */
    fun state(): String = core.state()

    /** The catalog's album search: the same artist and the same whole name. (id, why, retry) */
    fun searchAlbum(artist: String, album: String, country: String): Triple<String, String, Boolean> =
        core.searchAlbum(source(), artist.wire(), album.wire(), country.wire()).let { Triple(it.value.orEmpty(), it.why, it.retry) }

    /** An album as the catalog gives it: its moving covers (key under editorialVideo, HLS address) and its notes. */
    class Album(val motions: List<AppleMotion.Motion>, val notes: AppleMotion.Notes?)

    /** Album [id] with its moving covers and notes in [lang] ("ko", "ja", else English); null with why and retry. Kept in memory for 10 minutes. */
    fun album(id: String, country: String, lang: String = "en"): Triple<Album?, String, Boolean> =
        core.album(source(), id.wire(), country.wire(), lang.wire()).let { l -> Triple(l.value?.let { a -> Album(a.motions.map { it.app() }, a.notes?.app()) }, l.why, l.retry) }

    /** Album [id]'s square moving cover (motionDetailSquare / motionSquareVideo1x1): master playlist, why, retry. */
    fun albumSquare(id: String, country: String, lang: String = "en"): Triple<String?, String, Boolean> = core.albumSquare(source(), id.wire(), country.wire(), lang.wire()).app()

    /** Artist [id]'s moving photo: (address, width over height, the keys seen) as [com.oneuibook.siren.next.browse.ArtistArt.pickMotion]. */
    fun artistMotion(id: String, country: String): Triple<String, Float, List<String>>? =
        core.artistMotion(source(), id.wire(), country.wire())?.let { Triple(it.url, it.aspect, it.keys) }
}
