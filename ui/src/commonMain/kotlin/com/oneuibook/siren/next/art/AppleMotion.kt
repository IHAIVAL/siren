package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.AppleLook
import com.oneuibook.siren.next.core.ffi.AppleNotes
import com.oneuibook.siren.next.core.ffi.AppleOutcome
import com.oneuibook.siren.next.core.ffi.AppleShape
import com.oneuibook.siren.next.core.ffi.AppleVideo
import com.oneuibook.siren.next.core.ffi.AppleWay
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.core.ffi.NetFailure
import com.oneuibook.siren.next.core.ffi.NetHeader
import com.oneuibook.siren.next.core.ffi.NetRequest
import com.oneuibook.siren.next.core.ffi.SourceNet
import com.oneuibook.siren.next.core.ffi.appleLine
import com.oneuibook.siren.next.core.ffi.appleNorm
import com.oneuibook.siren.next.core.ffi.appleNoteKeys
import com.oneuibook.siren.next.core.ffi.appleNotesOnPage
import com.oneuibook.siren.next.core.ffi.appleOnPage
import com.oneuibook.siren.next.core.ffi.applePageLanguage
import com.oneuibook.siren.next.core.ffi.applePlain
import com.oneuibook.siren.next.core.ffi.appleSameArtist
import com.oneuibook.siren.next.core.ffi.appleSearchTerms
import com.oneuibook.siren.next.core.ffi.appleShapeLine
import com.oneuibook.siren.next.core.ffi.appleStore
import com.oneuibook.siren.next.core.ffi.appleStores
import com.oneuibook.siren.next.core.ffi.appleVideoAllowed
import com.oneuibook.siren.next.core.ffi.appleWords
import com.oneuibook.siren.next.core.wire

/**
 * An album's moving cover and editor's notes from Apple's public album page: no sign-in, no token. The core's
 * (core/siren-sources/src/apple/motion.rs and notes.rs): the album by the iTunes search, taken only when the artist and
 * the album's name are both the same; itunes.apple.com, music.apple.com and Apple's own video hosts, over https, with
 * size limits. What a look gives is (what was found, why not, whether to ask again).
 *
 * Blocking, off the main thread. [net]: a test's answers in the network's place.
 */
object AppleMotion {
    class Got(val code: Int, val body: ByteArray?, val location: String? = null, val tooBig: Boolean = false) {
        internal fun answer(): NetAnswer? = when {
            tooBig -> throw NetFailure.TooLong()
            body == null && code == 200 -> null
            else -> NetAnswer(code, listOfNotNull(location?.let { NetHeader("location", it.wire()) }), body ?: ByteArray(0))
        }
    }
    fun interface Net { fun get(url: String, max: Int): Got? }
    @Volatile var net: Net? = null

    private fun source(): SourceNet = net?.let { n -> CoreNet.madeUp { r -> n.get(r.url, r.max())?.answer() } } ?: CoreNet.sources
    internal fun NetRequest.max() = most?.toInt() ?: Int.MAX_VALUE

    /** One moving cover's address on the page: its key there (e.g. motionDetailSquare) and the HLS address. */
    data class Motion(val key: String, val url: String)

    /** The playlist's shape: variants (resolution, codecs), and the one looked into: one file or pieces, its size. */
    data class Shape(val variants: List<String>, val picked: String, val pieces: Int, val oneFile: Boolean, val bytes: Long, val seconds: Double, val ext: String) {
        fun line(): String = appleShapeLine(AppleShape(variants.wire(), picked.wire(), pieces, oneFile, bytes, seconds, ext.wire()))
    }

    /** How the look went (the self test's `apple motion:` line). */
    class Outcome internal constructor(private val core: AppleOutcome) {
        val album get() = core.album
        val stage get() = core.stage
        val note get() = core.note
        val keys get() = core.keys
        val motions = core.motions.map { it.app() }
        val shape = core.shape?.app()
        val found get() = motions.isNotEmpty()
        fun line(): String = appleLine(core)
    }

    internal fun AppleVideo.app() = Motion(key, url)
    private fun AppleShape.app() = Shape(variants, picked, pieces, oneFile, bytes, seconds, ext)
    internal fun AppleNotes.app() = Notes(short, full, key)
    internal fun AppleLook.app() = Triple(value, why, retry)
    private fun AppleLook.id() = Triple(value.orEmpty(), why, retry)

    /** Apple's video hosts (the playlist and its pieces), e.g. mvod.itunes.apple.com. */
    fun videoAllowed(url: String): Boolean = appleVideoAllowed(url.wire())

    /** A name as compared: letters and digits only, in small letters. */
    fun norm(s: String): String = appleNorm(s.wire())

    /** The country's store, "us" when it is none. */
    fun cc(country: String): String = appleStore(country.wire())

    /** Apple's album artist and a song's own artists ("A, B, C"): the same whole, or the same first. */
    fun sameArtist(apple: String, mine: String): Boolean = appleSameArtist(apple.wire(), mine.wire())

    /** The Apple album id by the album search (artist and album both the same). */
    fun album(artist: String, album: String, country: String): Pair<String, String> = albumLook(artist, album, country).let { it.first to it.second }

    /** [album], and whether a miss is worth asking again (no answer or a fault, not "no such album"). */
    fun albumLook(artist: String, album: String, country: String): Triple<String, String, Boolean> = source().appleAlbum(artist.wire(), album.wire(), country.wire()).id()

    /** The stores an album is looked for in, in turn: the account's own, then the US and the Japanese one. */
    fun stores(country: String): List<String> = appleStores(country.wire())

    /** [albumLook] in each of [stores] until one has the album, then [web] (the catalog; null: not asked) in the first two. */
    fun albumAnywhere(artist: String, album: String, country: String, web: ((String, String, String) -> Triple<String, String, Boolean>)? = null): Triple<String, String, Boolean> =
        source().appleAlbumAnywhere(artist.wire(), album.wire(), country.wire(), web?.let { w ->
            object : Way() {
                override fun album(artist: String, album: String, store: String) = asked { w(artist, album, store).let { (id, why, retry) -> AppleLook(id.ifEmpty { null }?.wire(), why.wire(), retry) } }
            }
        }).id()

    /** Album [id]'s square moving cover, from the first of [stores] that has the album: [web] (the catalog; null: not asked), then its page. */
    fun squareAnywhere(id: String, country: String, web: ((String, String) -> Triple<String?, String, Boolean>)? = null): Triple<String?, String, Boolean> =
        source().appleSquareAnywhere(id.wire(), country.wire(), web?.let { w ->
            object : Way() {
                override fun square(id: String, store: String) = asked { w(id, store).let { (url, why, retry) -> AppleLook(url?.wire(), why.wire(), retry) } }
            }
        }).app()

    private open class Way : AppleWay {
        override fun album(artist: String, album: String, store: String) = AppleLook(null, "not asked", false)
        override fun square(id: String, store: String) = AppleLook(null, "not asked", false)
        protected fun asked(f: () -> AppleLook) = try { f() } catch (e: Exception) { AppleLook(null, "error: ${e.javaClass.simpleName}", true) }
    }

    /** The searches for an album, in turn, each once: artist + name, the name alone, artist + the name without its edition. */
    fun searchTerms(artist: String, album: String): List<String> = appleSearchTerms(artist.wire(), album.wire())

    /** Letters and digits of any script, one space between. */
    fun words(s: String): String = appleWords(s.wire())

    /** The album page's moving covers and the keys that name them (empty: none on the page). */
    fun parsePage(html: String): Pair<List<Motion>, List<String>> = appleOnPage(html.wire()).let { p -> p.motions.map { it.app() } to p.keys }

    /** The playlist's variants and the one a cover would use, looked into; with a note when one could not be read. */
    fun shape(master: String): Pair<Shape?, String> = source().appleShape(master.wire()).let { it.shape?.app() to it.note }

    /** The moving cover's file: one .mp4 the picked variant plays in byte ranges, its picture's size. */
    data class OneFile(val url: String, val w: Int, val h: Int)

    /** The one file the cover's variant (H.264, at most 1080 wide) plays from; else null and why. */
    fun oneFile(master: String): Pair<OneFile?, String> = source().appleFile(master.wire()).let { l -> l.file?.let { OneFile(it.url, it.w, it.h) } to l.why }

    /** The square moving cover's playlist for album [id] from its public page. */
    fun pageSquare(id: String, country: String): Triple<String?, String, Boolean> = source().appleSquare(id.wire(), country.wire()).app()

    /** An album's editor's notes as plain text: the short one (may be empty) and the whole one; [key] says where they were. */
    data class Notes(val short: String, val full: String, val key: String) {
        /** The two lines under the buttons: the short one when there is one, else the whole one. */
        val lead: String get() = short.ifEmpty { full }
        internal fun wire() = AppleNotes(short.wire(), full.wire(), key.wire())
    }

    /** Apple's notes markup as plain text, paragraphs kept, other white space one space. */
    fun plain(s: String): String = applePlain(s.wire())

    /** The album page's notes, or null (none on it, or none under a name known here). */
    fun notesOnPage(html: String): Notes? = appleNotesOnPage(html.wire())?.app()

    /** The page data's keys whose names speak of notes or a description, each with the length of its text (never the text). */
    fun noteKeys(html: String): List<String> = appleNoteKeys(html.wire())

    /** The store page's language for [lang] (the device's): Apple's `l` value. */
    fun pageLang(lang: String): String = applePageLanguage(lang.wire())

    /** Album [id]'s notes from its public page in the device's language. */
    fun pageNotes(id: String, country: String, lang: String): Triple<Notes?, String, Boolean> =
        source().appleNotes(id.wire(), country.wire(), lang.wire()).let { Triple(it.value?.app(), it.why, it.retry) }

    /** The self test's look at one album page: what was read, and the keys that might hold notes (lengths only). */
    fun notesProbe(id: String, country: String, lang: String): String = source().appleNotesProbe(id.wire(), country.wire(), lang.wire())

    /** One song's album, its page, the moving covers there, the first one's playlist (the self test). */
    fun look(artist: String, album: String, country: String): Outcome = Outcome(source().appleLook(artist.wire(), album.wire(), country.wire()))
}
