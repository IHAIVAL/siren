package com.oneuibook.siren.next.ui

import android.content.Context
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.SearchPeek
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.browse.SearchShotTest
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.browse.keptSignedIn
import com.oneuibook.siren.next.browse.ytmFor
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.spotify.WebAnswers
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmSearch
import org.json.JSONObject
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executor

/**
 * Home and search as they are now, in the whole app, as pictures to hold a later change against (full spec plan, stage
 * C0), and how many presses there are from either to a song playing. Nothing is checked. Only with HOME_SEARCH_BASELINE set
 * to the folder the pictures go to; else skipped. One test a run (--tests …HomeSearchBaselineTest.phone): a second one in the same JVM draws no frames. Made-up library, "Vaundy"'s real Spotify answer kept with the tests; the
 * keyboard and the glass's blur are not drawn here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-xhdpi")
class HomeSearchBaselineTest : BehaviourRig() {
    override val likedIo = Executor { }
    private val to = System.getenv("HOME_SEARCH_BASELINE")?.let(::File)
    private val askedAs = ytmFor
    private val m get() = app.browse

    @Before fun wanted() = assumeTrue(to != null)
    @After fun close() { ytmFor = askedAs; YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmHome.askAgain(); RecapStore.reset(); SearchPeek.ytm.clear() }

    @Test fun phone() = pictures("phone", 393f, 852f)
    @Test fun foldUltraInner() = pictures("fold_ultra_inner", 707f, 823f)
    @Test fun tablet() = pictures("tablet", 1400f, 876f)

    private fun fixture(name: String) = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun ready(w1: Float, h1: Float) {
        YtmKeep.use(File(org.robolectric.RuntimeEnvironment.getApplication().cacheDir, "baseline"))
        YtmKeep.clear(); YtmHome.askAgain()
        Ytm.http = Http { _, _, _, body ->
            when (JSONObject(body ?: "{}").optString("browseId")) {
                "FEmusic_home" -> HttpResponse(200, fixture("ytm/feed_home_full.json"))
                "FEmusic_liked_playlists", "FEmusic_liked_albums" -> HttpResponse(200, fixture("ytm/feed_home_signedin.json"))
                "FEmusic_explore" -> HttpResponse(200, fixture("ytm/feed_new.json"))
                "FEmusic_moods_and_genres" -> HttpResponse(200, fixture("ytm/feed_moods.json"))
                "FEmusic_charts" -> HttpResponse(200, fixture("ytm/feed_charts.json"))
                else -> HttpResponse(404, "{}")
            }
        }
        localAllowed = true
        boot(w1, h1)
        device("baseline", maxOf(w1, h1), minOf(w1, h1)); resize(w1, h1)
        at(0f)
        Images.fetch = SearchShotTest::cover
        Images.clearMemory()
        YtmAuth.init(app.getSharedPreferences("baseline-ytm", Context.MODE_PRIVATE))
        check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
        m.local = PhoneLibrary(app, { it.run() }, f.prefs, rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "踊り子", 10L, 229_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(2L, "怪獣の花唄", "Vaundy", "strobo", 11L, 225_000L, 200L, 4, "Vaundy"))
        } }, permitted = { true }).also { it.load() }
        val answer = WebAnswers.search(JSONObject(fixture("spotify-open/searchDesktop.json")), setOf("track", "artist", "album", "playlist", "show", "episode", "audiobook"), 8, 0)
        for (q in listOf("Vau", "Vaundy")) f.ok(SearchState.PATH + SpotifyBrowse.enc(q), answer.toString())
        f.answers[SearchState.PATH + SpotifyBrowse.enc("踊り子")] = { HttpResponse(500, """{"error":{"status":500}}""") }
        f.prefs.edit().putString("search_history", listOf("Vaundy", "요루시카", "King Gnu 白日", "aiko").joinToString("\n")).commit()
        // (YouTube Music: an answer for two of the terms, and none for the one it fails)
        val songs = com.oneuibook.siren.next.browse.Items.of(answer.getJSONObject("tracks").getJSONArray("items"))
        val artist = YtmItem(YtmKind.ARTIST, "UCv", "Vaundy", "아티스트", thumb = "https://lh3.googleusercontent.com/ab6761610000artistv")
        val yt = YtmSearch(artist, songs.take(6).mapIndexed { i, t -> YtmItem(YtmKind.SONG, "yt$i", t.title, "Vaundy • ${t.albumName}", "Vaundy", t.albumName, thumb = "https://lh3.googleusercontent.com/yt$i=w120-h120",
            durationMs = t.durationMs, videoType = "MUSIC_VIDEO_TYPE_ATV") }, artists = listOf(artist))
        ytmFor = { YtmCatalog(Http { _, _, _, _ -> HttpResponse(500, "") }, "ko", "KR") }
        keptSignedIn = true
        SearchPeek.ytm.clear()
        for (q in listOf("踊り子", "Vau", "Vaundy")) SearchPeek.ytm.put(q, yt)
    }

    private fun snap(device: String, name: String) {
        repeat(3) { settle(600); picture(); Frames.work(12) }
        File(to!!.apply { mkdirs() }, "${device}_$name.png").outputStream().use { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun picture(): Bitmap {
        val d = act.resources.displayMetrics.density
        return Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
    }

    private fun pictures(name: String, w1: Float, h1: Float) {
        ready(w1, h1)
        m.pickSource(Source.SPOTIFY)
        m.select(Tab.HOME); snap(name, "01_home_spotify")
        m.pickMode(BrowseMode.UNIFIED)
        m.select(Tab.HOME); snap(name, "02_home_unified")
        m.select(Tab.SETTINGS); m.open(Route.Settings("look_home")); snap(name, "03_home_edit_board")
        m.back()
        m.search.pick(SearchScope.ALL)
        m.select(Tab.SEARCH); snap(name, "04_search_empty")
        // (the suggested terms come from Google; here they are put in)
        m.search.type("Vau"); settle(1000); m.search.answers.terms = listOf("Vau", "Vaundy", "Vaundy 踊り子", "Vaundy 怪獣の花唄")
        snap(name, "05_search_typing")
        m.search.submit("Vaundy"); snap(name, "06_search_results")
        m.search.kind = SearchKind.SONGS; snap(name, "07_search_kind_songs"); m.search.kind = SearchKind.ALBUMS; snap(name, "08_search_kind_albums"); m.search.kind = null
        m.search.submit("踊り子"); snap(name, "09_search_spotify_failed_others_answer")
        SearchPeek.ytm.clear()
        m.search.answers.again++; m.search.submit("Vaundy"); snap(name, "10_search_ytm_failed_others_answer")
        m.search.pick(SearchScope.SPOTIFY); m.search.submit("踊り子"); snap(name, "11_search_only_source_failed")
        m.search.pick(SearchScope.ALL); m.select(Tab.HOME)
        if (name == "phone") presses()
    }

    /** Presses from home and from search until a song is asked to play, each a real touch where the words stand. */
    private fun presses() {
        val out = StringBuilder()
        fun plays() = f.sent.any { "/me/player/play" in it }
        fun way(what: String, vararg steps: Pair<String, () -> Pair<Float, Float>?>) {
            f.sent.clear(); var n = 0
            for ((say, at) in steps) {
                val p = at() ?: run { out.append("$what: no \"$say\" among ${allTexts()}\n"); return }
                n++; tap(p.first, p.second); settle(1500)
                out.append("  $n. $say${if (plays()) " -> plays" else ""}\n")
                if (plays()) break
            }
            out.append("$what: ${if (plays()) "$n presses" else "not playing after $n"}\n")
        }
        val searchTab = "검색" to { bar(w).let { g -> val n = m.nav.places.value.size + 1; tabAt(g, n - 1, n) } }
        m.pickSource(Source.SPOTIFY); m.select(Tab.HOME); settle(2500)
        m.select(Tab.HOME); settle(900)
        way("search, a song while typing", searchTab, "odoriko (typed \"Vau\")" to { m.search.type("Vau"); settle(1500); textAt("odoriko") })
        m.closeSearch(); m.select(Tab.HOME); settle(900)
        way("search, the card's play after Enter", searchTab, "재생 (sent \"Vaundy\")" to { m.search.submit("Vaundy"); settle(1500); textAt(app.getString(R.string.play)) })
        m.closeSearch(); m.select(Tab.HOME); settle(900)
        way("search, a recent term", searchTab, "Vaundy" to { m.search.type(""); settle(900); textAt("Vaundy") }, "재생" to { textAt(app.getString(R.string.play)) })
        m.closeSearch(); m.pickMode(BrowseMode.UNIFIED); m.select(Tab.HOME); settle(2500)
        drag(w / 2, h * 0.6f, w / 2, h * 0.25f); settle(1500)
        way("home (전체), a song of 최근·많이 들은 곡 (after a swipe up)", "밤양갱" to { textAt("밤양갱") })
        m.pickSource(Source.SPOTIFY); m.select(Tab.HOME); settle(2500)
        f.ok("/albums/al_t3", """{"id":"al_t3","uri":"spotify:album:al_t3","type":"album","album_type":"single","name":"アイドル","release_date":"2023-04-12","total_tracks":1,"images":[],"artists":[{"name":"YOASOBI"}],
            "tracks":{"total":1,"items":[{"id":"t3","uri":"spotify:track:t3","type":"track","name":"アイドル","duration_ms":213000,"track_number":1,"disc_number":1,"artists":[{"name":"YOASOBI"}]}]}}""")
        way("home (Spotify), an album's card", "Album アイドル" to { textAt("Album アイドル") }, "재생" to { textAt(app.getString(R.string.play)) })
        File(to!!, "presses.txt").writeText(out.toString())
    }
}
