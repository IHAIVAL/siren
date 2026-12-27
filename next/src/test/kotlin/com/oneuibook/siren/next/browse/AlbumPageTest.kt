package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.keep.ColourKeep
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * b83 album page (user 12-12 "앨범창 디자인", Apple Music's album page): drawn from what is shown. Narrow: the cover
 * across the page's top edge to edge, the title centred under it, shuffle · play · ＋ centred and not stretched across
 * the page, the page in the cover's colour, songs by their own artist only where it is not the album's. Wide (the
 * second class, its own JVM): the cover left, the title right of it, play not stretched (screenshot 4 of 12-12: 재생
 * and 셔플 ran across the whole width).
 */
abstract class AlbumPageShot {
    /** What a YouTube Music page asked to play: the songs' ids, the index, the place. */
    private var ytmPlayed: Triple<List<String>, Int, String?>? = null
    protected val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun playYtm(songs: List<com.oneuibook.siren.next.ytm.YtmItem>, index: Int, placeUri: String?, placeTitle: String?) {
            ytmPlayed = Triple(songs.map { it.id }, index, placeUri)
        }
        override fun openPlayer() {}
        override fun login() {}
    }
    private val originalFetch = Images.fetch
    private val originalYtm = YtmPages.catalog

    @org.junit.Before fun fresh() = com.oneuibook.siren.next.ui.Frames.fresh()
    @After fun back() { Images.fetch = originalFetch; ColourKeep.use(null); YtmPages.catalog = originalYtm; YtmPages.clear() }

    protected fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    protected fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    /** A YouTube Music album in InnerTube's shape: the same songs as the Spotify one above (IVE, a guest on the second). */
    private fun ytmAlbum(by: String = """{"text":"IVE","navigationEndpoint":{"browseEndpoint":{"browseId":"UCIVE"}}}"""): String {
        fun row(id: String, title: String, artist: String, len: String) = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$artist"}]}}}],
            "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"$len"}]}}}]}}"""
        return """{"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicResponsiveHeaderRenderer":{"title":{"runs":[{"text":"Album Supernova Love"}]},
             "subtitle":{"runs":[{"text":"앨범"},{"text":" • "},{"text":"2024"}]},
             "straplineTextOne":{"runs":[$by]},
             "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://lh3.googleusercontent.com/SUPERNOVA=w226-h226","width":226}]}}}}}]}}}}],
            "secondaryContents":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"contents":[
            ${row("ytm_t1", "Supernova Love", "", "3:01")},${row("ytm_t2", "Guest Song", "Someone", "2:58")},
            ${row("ytm_t3", "Third", "", "3:10")},${row("ytm_t4", "Fourth", "", "3:20")}]}}]}}}}}"""
    }

    private fun answerYtm(json: String) {
        YtmPages.catalog = { com.oneuibook.siren.next.ytm.YtmCatalog(object : com.oneuibook.siren.next.spotify.Http {
            override fun request(method: String, url: String, headers: Map<String, String>, body: String?) = com.oneuibook.siren.next.spotify.HttpResponse(200, json)
        }, "ko", "KR") }
    }

    protected fun run(name: String, wide: Boolean, ytm: Boolean = false) {
        ytmPlayed = null
        if (ytm) answerYtm(ytmAlbum())
        val f = Fixtures("album_$name")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        ColourKeep.use(ColourKeep(File(f.ctx.filesDir, "album_colours_$name.json").apply { delete() }))
        // (a song with a guest: its artist line shows; the album's own artist's songs show none)
        val tracks = listOf(Fixtures.track("t1", "Supernova Love", "IVE"), Fixtures.track("t2", "Guest Song", "Someone"),
            Fixtures.track("t3", "Third", "IVE"), Fixtures.track("t4", "Fourth", "IVE"))
        f.ok("/albums/al_t1", Fixtures.album("al_t1", "Album Supernova Love", "IVE").put("genres", JSONArray().put("K-Pop"))
            .put("tracks", JSONObject(Fixtures.page(*tracks.toTypedArray()))).toString())
        val m = f.model
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun settle(n: Int = 80) = repeat(n) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun tag(t: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }?.boundsInRoot
        fun text(s: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == s } == true }?.boundsInRoot
        m.select(Tab.HOME)
        if (ytm) {
            // (YTM mode: the same album page, read from YouTube Music; the card that opened it had only the title)
            m.open(Route.Detail(com.oneuibook.siren.next.ytm.Ytm.item(com.oneuibook.siren.next.ytm.YtmItem(
                com.oneuibook.siren.next.ytm.YtmKind.ALBUM, "MPREb_SUPERNOVA", "Album Supernova Love"))))
        } else m.open(Route.Detail(BrowseItem("album", "al_t1", "spotify:album:al_t1", "Album Supernova Love", "IVE", "https://i.scdn.co/image/al_t1")))
        settle(160)
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "album_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val w = v.width.toFloat()
        val problems = ArrayList<String>()
        fun check(id: String, ok: Boolean, detail: String) { if (!ok) problems += "$id: $detail" }
        val hero = tag(TAG_ALBUM_HERO); val play = tag(TAG_ALBUM_PLAY); val shuffle = tag(TAG_ALBUM_SHUFFLE); val title = text("Album Supernova Love")
        check("hero", hero != null, "no cover")
        // (12-24: at a page about 600 wide the ＋ was cut off at the page's edge)
        val add = tag(TAG_ALBUM_ADD)
        if (!ytm) check("all of the ＋", add != null && play != null && add.left >= play.right && abs(add.width - add.height) < 2f && w - add.right > 0.02f * w, "＋=$add play=$play page=$w")
        check("play not stretched", play != null && play.width < w * 0.5f, "play=$play page=$w")
        check("shuffle beside play", shuffle != null && play != null && shuffle.right <= play.left && abs(shuffle.center.y - play.center.y) < 2f, "shuffle=$shuffle play=$play")
        if (hero != null && title != null) {
            if (wide) check("title right of the cover", title.left >= hero.right, "title=$title cover=$hero")
            else {
                check("cover edge to edge", hero.left <= 0.5f && abs(hero.width - w) < 2f && hero.top <= 0.5f, "cover=$hero page=$w")
                check("title under the cover, centred", title.top >= hero.bottom - 2f, "title=$title cover=$hero")
                check("play centred", play != null && abs(play.center.x - w / 2) < w * 0.06f, "play=$play")
            }
        } else problems += "title or cover not drawn: $title $hero"
        check("guest artist shown", text("Someone") != null, "no artist line for the guest's song")
        // (the page in the cover's colour: the area right under the names is not the theme's own black)
        val px = b.getPixel(v.width / 2, minOf(v.height - 1, ((play?.bottom ?: 0f) + 40f).toInt()))
        check("cover colour", (px and 0xFFFFFF) != 0x010102 && (px and 0xFFFFFF) != 0, "pixel ${Integer.toHexString(px)}")
        if (ytm) {
            // (play: the album's songs from YouTube Music, from the first, the album named as the place)
            check("artist from the header", text("IVE") != null, "no album artist")
            val tap = root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode.let { r -> all(r) }
                .firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ALBUM_PLAY }
            tap?.config?.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke()
            settle(4)
            check("play", ytmPlayed == Triple(listOf("ytm_t1", "ytm_t2", "ytm_t3", "ytm_t4"), 0, "ytm:MPREb_SUPERNOVA"), "played $ytmPlayed")
        }
        if (!ytm) {
            // (2.10.2, user 12-14 "플러스 눌렀을때 스포티에 좋아요 넣는건 어디가고": ＋ likes the album on Spotify)
            f.ok("PUT /me/library?uris=spotify%3Aalbum%3Aal_t1", "{}")
            fun tapNode(pick: (SemanticsNode) -> Boolean) = nodes().firstOrNull { pick(it) && it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick) != null }
                ?.config?.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke()
            tapNode { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ALBUM_ADD }
            settle(40)
            val like = f.ctx.getString(com.oneuibook.siren.next.R.string.album_like)
            fun has(n: SemanticsNode, t: String): Boolean = n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.children.any { has(it, t) }
            check("like row in the ＋ sheet", text(like) != null, "texts: " + nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } })
            // (no shared playlists here: ＋ is there for the like alone)
            tapNode { has(it, like) }
            settle(20)
            check("liked on Spotify", f.sent.any { it == "PUT /me/library?uris=spotify%3Aalbum%3Aal_t1" }, "sent ${f.sent.takeLast(5)}")
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** What an album's page says of its artists. */
    protected class Said(val texts: List<String>, val opened: List<BrowseItem?>, val menu: List<String>?) {
        fun times(s: String) = texts.count { it == s }
    }

    /** Lets [said]'s pages come and go for so many steps; there while its `before` runs. */
    private var pass: (Int) -> Unit = {}

    /** The page of the album [json], opened from [card]; then what says each of [presses] is tapped, one after the other. */
    protected fun said(name: String, json: JSONObject?, card: BrowseItem, vararg presses: String, before: (BrowseModel) -> Unit = {}): Said {
        val f = Fixtures("album_by_$name")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        if (json != null) f.ok("/albums/" + json.optString("id"), json.toString())
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(f.model, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun settle(n: Int) = repeat(n) { Thread.sleep(10); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        f.model.select(Tab.HOME)
        f.model.open(Route.Detail(card))
        settle(100)
        val seen = nodes().flatMap(::texts)
        pass = ::settle
        before(f.model)
        var menu: List<String>? = null
        val opened = presses.map { p ->
            settle(40)
            nodes().lastOrNull { p in all(it).flatMap(::texts) && it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick) != null }
                ?.config?.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke()
            menu = menu ?: f.model.menu.choosing?.rows?.map { it.title }
            (f.model.stack().lastOrNull() as? Route.Artist)?.item
        }
        return Said(seen, opened, menu).also { act.finish() }
    }

    protected val pair = "Jeremy Quartus, n-buna"
    protected fun single() = Fixtures.album("pops", "ポップス", "x").put("artists", Fixtures.by("Jeremy Quartus", "n-buna")).put("tracks", JSONObject(Fixtures.page(
        Fixtures.track("p1", "ポップス", "x").put("artists", Fixtures.by("n-buna", "Jeremy Quartus")),
        Fixtures.track("p2", "With a guest", "x").put("artists", Fixtures.by("Jeremy Quartus", "n-buna", "Someone")))))

    /** The user, 12-26, "아티스트 둘인데 하나만 뜨넹": both, however the page was opened; the song of the two of them doesn't say it again. */
    protected fun bothNamed(card: String) {
        val o = single()
        val s = said("pair_$card", o, when (card) {
            "all" -> Items.item(o)!!
            "one" -> Items.item(JSONObject(o.toString()).put("artists", Fixtures.by("n-buna")))!!
            else -> BrowseItem("album", "pops", "spotify:album:pops", "ポップス")
        }, pair, "n-buna")
        org.junit.Assert.assertEquals("$card: ${s.texts}", 1, s.times(pair))
        org.junit.Assert.assertEquals("$card: ${s.texts}", 0, s.times("n-buna, Jeremy Quartus"))
        org.junit.Assert.assertEquals("$card: ${s.texts}", 1, s.times("$pair, Someone"))
        org.junit.Assert.assertEquals("a row for each", listOf("Jeremy Quartus", "n-buna"), s.menu)
        org.junit.Assert.assertEquals("the picked one's page, by their own name", listOf(null, "ar_n-buna" to "n-buna"), s.opened.map { o -> o?.let { it.id to it.title } })
    }

    /** An album by one goes to them at once. */
    protected fun oneIsNotAsked() {
        val s = said("one", single().put("artists", Fixtures.by("n-buna")), BrowseItem("album", "pops", "spotify:album:pops", "ポップス"), "n-buna")
        org.junit.Assert.assertNull(s.menu)
        org.junit.Assert.assertEquals("ar_n-buna", s.opened.single()?.id)
    }

    /** "아티스트로 이동" of a song by two asks as well. */
    protected fun theSongsMenuAsksToo() {
        val o = single()
        val s = said("song_menu", o, Items.item(o)!!, RuntimeEnvironment.getApplication().getString(com.oneuibook.siren.next.R.string.go_artist), "n-buna") {
            it.menu.open(Items.item(Fixtures.track("p1", "ポップス", "x").put("artists", Fixtures.by("Jeremy Quartus", "n-buna")))!!)
        }
        org.junit.Assert.assertEquals(listOf("Jeremy Quartus", "n-buna"), s.menu)
        org.junit.Assert.assertEquals(listOf(null, "ar_n-buna"), s.opened.map { it?.id })
    }

    /** YouTube Music's line of two, as it writes it; its first artist's page. */
    protected fun ytmPair() {
        answerYtm(ytmAlbum("""{"text":"Jeremy Quartus","navigationEndpoint":{"browseEndpoint":{"browseId":"UCJQ"}}},{"text":" & "},{"text":"n-buna","navigationEndpoint":{"browseEndpoint":{"browseId":"UCNB"}}}"""))
        val s = said("ytm_pair", null, com.oneuibook.siren.next.ytm.Ytm.item(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.ALBUM, "MPREb_PAIR", "Album Supernova Love")), "Jeremy Quartus & n-buna")
        org.junit.Assert.assertEquals("${s.texts}", 1, s.times("Jeremy Quartus & n-buna"))
        org.junit.Assert.assertEquals("UCJQ", s.opened.single()?.id)
    }

    /**
     * An album of two discs (the user's screenshot of 12-27, "나의 정원": a second "1" in the middle of the list with nothing
     * over it): a heading over each, as an album of the user's own files has; none on one of a single disc. Its colour is
     * known to the bars over it while it is the page shown.
     */
    protected fun discs() {
        val ctx = RuntimeEnvironment.getApplication()
        fun head(n: Int) = ctx.getString(com.oneuibook.siren.next.R.string.disc_n, n)
        fun album(vararg discs: Int) = Fixtures.album("two", "나의 정원", "장범준").put("tracks", JSONObject(Fixtures.page(*discs.mapIndexed { i, d ->
            Fixtures.track("d$i", "노래 $i", "장범준", "two").put("disc_number", d).put("track_number", discs.take(i).count { it == d } + 1) }.toTypedArray())))
        val card = BrowseItem("album", "two", "spotify:album:two", "나의 정원", "장범준", "https://i.scdn.co/image/two")
        val colours = ArrayList<androidx.compose.ui.graphics.Color?>()
        val two = said("discs", album(1, 1, 2, 2), card) { m ->
            colours += m.pageColour
            m.open(Route.Settings("main"))
            // (the bars over the pages change with what is on the screen, not at the tap)
            org.junit.Assert.assertEquals("the next page only being made ready", colours.last(), m.pageColour)
            pass(60); colours += m.pageColour
            m.back(); pass(60); m.back(); pass(60); colours += m.pageColour
        }
        val songs = two.texts.filter { it.startsWith("노래") || it == head(1) || it == head(2) }
        org.junit.Assert.assertEquals(listOf(head(1), "노래 0", "노래 1", head(2), "노래 2", "노래 3"), songs)
        org.junit.Assert.assertEquals("a coloured page, a plain one over it, home: $colours", listOf(true, false, false), colours.map { it != null })
        val one = said("one_disc", album(1, 1, 1), card)
        org.junit.Assert.assertEquals("${one.texts}", 0, one.times(head(1)))
    }

    /** A record of many, opened from a song: it is not its first song's singer's. */
    protected fun compilation() {
        val o = Fixtures.album("mix", "Mix", "x", "compilation").put("artists", JSONArray().put(JSONObject().put("name", "Various Artists").put("id", "0LyfQWJT6nXafLPZqxe9Of")
            .put("uri", "spotify:artist:0LyfQWJT6nXafLPZqxe9Of"))).put("tracks", JSONObject(Fixtures.page(Fixtures.track("m1", "One", "IVE"), Fixtures.track("m2", "Two", "XG"))))
        val s = said("mix", o, BrowseItem("album", "mix", "spotify:album:mix", "Mix"), "Various Artists")
        org.junit.Assert.assertEquals("${s.texts}", listOf(1, 1, 1), listOf("Various Artists", "IVE", "XG").map(s::times))
        org.junit.Assert.assertNull("they have no page", s.opened.single())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class AlbumPageTest : AlbumPageShot() {
    @Test fun narrowAlbumPage() = run("narrow", wide = false)
    @Test fun bothArtistsFromACardThatKnowsThem() = bothNamed("all")
    @Test fun bothArtistsFromACardThatKnowsOne() = bothNamed("one")
    @Test fun bothArtistsFromASong() = bothNamed("none")
    @Test fun ytmNamesBothAsItWritesThem() = ytmPair()
    @Test fun aCompilationIsNotItsFirstSongs() = compilation()
    @Test fun eachDiscHasItsHeading() = discs()
    @Test fun anAlbumByOneGoesToThemAtOnce() = oneIsNotAsked()
    @Test fun aSongsMenuAsksWhichArtist() = theSongsMenuAsksToo()
    @Test fun narrowYtmAlbumPage() = run("ytm_narrow", wide = false, ytm = true)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w900dp-h1000dp-night-xxhdpi")
class AlbumPageWideTest : AlbumPageShot() {
    @Test fun wideAlbumPage() = run("wide", wide = true)
    @Config(sdk = [35], qualifiers = "w600dp-h960dp-night-xxhdpi")
    @Test fun narrowestWideAlbumPage() = run("wide_600", wide = true)
    @Test fun bothArtistsFromASong() = bothNamed("none")
    @Test fun eachDiscHasItsHeading() = discs()
    @Test fun wideYtmAlbumPage() = run("ytm_wide", wide = true, ytm = true)
}
