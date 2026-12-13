package com.oneuibook.prism

import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

/**
 * The Web API / web player gaps the user picked on 2026-12-02 ("1, 2, 4번" + "디스코그래피 펼쳐보기"): podcasts, episodes
 * and audiobooks in search, the artist page's real top songs, related artists and "About" from the web player's profile,
 * song / artist radio, and the discography's "Show all" grid. Web player answers are open.spotify.com's own, saved on CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class WebApiGapsTest {
    private fun res(name: String): JSONObject =
        JSONObject(javaClass.classLoader!!.getResource("spotify-open/$name.json").readText())

    private val radiohead = "4Z8W4fKeB5YxbusRsdQVPb"

    @After fun clear() { Spotify.fixtures = null }

    // ---------------------------------------------------------------- web player shapes

    @Test fun overviewPathIsOneProfileQuery() {
        val p = SpotifyOpenMap.plan("/artists/$radiohead/overview")!!
        assertEquals("queryArtistOverview", p.queries.single().op)
        assertFalse(p.signIn)
        assertEquals("/artists/$radiohead/overview", Pages.DetailPage.overviewPath(radiohead))
        assertNull(Pages.DetailPage.overviewPath("local1"))
        assertNull(Pages.DetailPage.overviewPath(null))
    }

    @Test fun overviewHasTopSongsRelatedAndAbout() {
        val raw = res("queryArtistOverview")
        // (the saved answer had its biography and cities cut: put back as the web player sends them)
        val stats = raw.getJSONObject("data").getJSONObject("artistUnion").getJSONObject("stats")
        stats.put("topCities", JSONObject().put("items", JSONArray()
            .put(JSONObject().put("city", "Mexico City").put("country", "MX").put("numberOfListeners", 702981))
            .put(JSONObject().put("city", "London").put("country", "GB").put("numberOfListeners", 594148))))
        raw.getJSONObject("data").getJSONObject("artistUnion").getJSONObject("profile")
            .put("biography", JSONObject().put("text", "Radiohead are a <a href=\"spotify:artist:x\">band</a>.").put("type", "BIOGRAPHY"))
        val o = SpotifyOpenMap.overview(raw)
        assertEquals(10, o.getJSONArray("tracks").length())
        assertEquals("track", o.getJSONArray("tracks").getJSONObject(0).getString("type"))
        assertEquals(20, o.getJSONArray("artists").length())
        assertEquals("The Smiths", o.getJSONArray("artists").getJSONObject(0).getString("name"))
        val about = o.getJSONObject("about")
        assertEquals(46554137L, about.getLong("monthly_listeners"))
        assertEquals(17680312L, about.getLong("followers"))
        assertEquals(83, about.getInt("world_rank"))
        assertEquals("Mexico City", about.getJSONArray("top_cities").getJSONObject(0).getString("city"))
        assertEquals(702981L, about.getJSONArray("top_cities").getJSONObject(0).getLong("listeners"))
        assertTrue(about.getString("biography").contains("Radiohead"))
        assertTrue(SpotifyOpenMap.sane(o))
    }

    @Test fun searchFindsPodcastsEpisodesAndAudiobooks() {
        val types = setOf("track", "artist", "album", "playlist", "show", "episode", "audiobook")
        val p = SpotifyOpenMap.plan(Pages.SearchPage.SEARCH_PATH + "vaundy")!!
        assertEquals("searchDesktop", p.queries.single().op)
        assertTrue(p.queries.single().vars.getBoolean("includeAudiobooks"))
        assertFalse(SpotifyOpenMap.plan("/search?type=track,artist&limit=8&q=vaundy")!!.queries.single().vars.getBoolean("includeAudiobooks"))
        val o = SpotifyOpenMap.search(res("searchDesktop"), types, 8, 0)
        val shows = o.getJSONObject("shows").getJSONArray("items")
        val eps = o.getJSONObject("episodes").getJSONArray("items")
        val books = o.getJSONObject("audiobooks").getJSONArray("items")
        assertTrue(shows.length() > 0)
        assertTrue(eps.length() > 0)
        assertTrue(books.length() > 0)
        // (a podcast row the web player could not fill, "GenericError", is left out)
        for (i in 0 until shows.length()) assertTrue(shows.getJSONObject(i).getString("name").isNotEmpty())
        val ep = eps.getJSONObject(0)
        assertEquals("episode", ep.getString("type"))
        assertTrue(ep.getString("uri").startsWith("spotify:episode:"))
        assertTrue(ep.getLong("duration_ms") > 0)
        assertTrue(ep.getJSONObject("show").getString("name").isNotEmpty())
        assertEquals(10, ep.getString("release_date").length)
        val book = books.getJSONObject(0)
        assertEquals("audiobook", book.getString("type"))
        assertEquals("spotify:audiobook:" + book.getString("id"), book.getString("uri"))
        assertTrue(book.getJSONArray("authors").length() > 0)
        assertTrue(SpotifyOpenMap.sane(o))
        // the rows read as the app's items, with the show / author underneath
        val epItem = Widgets.Item.of(ep)!!
        assertEquals(ep.getJSONObject("show").getString("name"), epItem.subtitle)
        assertEquals("audiobook", Widgets.Item.of(book)!!.type)
    }

    // ---------------------------------------------------------------- radio

    @Test fun radioUrlOnlyForCatalogIds() {
        assertEquals("https://spclient.wg.spotify.com/inspiredby-mix/v2/seed_to_playlist/spotify:track:70LcF31zb1H0PyJoS1Sx1r?response-format=json",
            SpotifyOpen.radioUrl("spotify:track:70LcF31zb1H0PyJoS1Sx1r"))
        assertNotNull(SpotifyOpen.radioUrl("spotify:artist:$radiohead"))
        assertNull(SpotifyOpen.radioUrl("spotify:track:short"))
        assertNull(SpotifyOpen.radioUrl("spotify:track:70LcF31zb1H0PyJoS1Sx1r/../../x"))
        assertNull(SpotifyOpen.radioUrl("https://evil.example/"))
        assertNull(SpotifyOpen.radioUrl(null))
    }

    @Test fun radioAnswerNamesItsPlaylist() {
        assertEquals("37i9dQZF1E8Mn0BLAE1Wcq",
            SpotifyOpenMap.radioId("""{"total":1,"mediaItems":[{"uri":"spotify:playlist:37i9dQZF1E8Mn0BLAE1Wcq"}]}"""))
        assertNull(SpotifyOpenMap.radioId("""{"mediaItems":[]}"""))
        assertNull(SpotifyOpenMap.radioId(null))
    }

    @Test fun artistRadioIsSpotifysOwnPlaylist() {
        fun pl(id: String, name: String, owner: String) = JSONObject().put("id", id).put("name", name).put("type", "playlist")
            .put("owner", JSONObject().put("id", owner).put("display_name", owner))
        val s = JSONObject().put("playlists", JSONObject().put("items", JSONArray()
            .put(pl("1111111111111111111111", "Radiohead Radio", "someone"))
            .put(pl("2222222222222222222222", "Radiohead Mix", "spotify"))
            .put(pl("37i9dQZF1E4A2FqXjcsyRn", "Radiohead Radio", "spotify"))))
        assertEquals("37i9dQZF1E4A2FqXjcsyRn", SpotifyOpenMap.pickArtistRadio(s, "Radiohead"))
        assertEquals("37i9dQZF1E4A2FqXjcsyRn", SpotifyOpenMap.pickArtistRadio(s, " radiohead "))
        assertNull(SpotifyOpenMap.pickArtistRadio(s, "Vaundy"))
        assertNull(SpotifyOpenMap.pickArtistRadio(null, "Radiohead"))
        assertNull(SpotifyOpenMap.pickArtistRadio(s, ""))
    }

    @Test fun radioFallsBackToTheArtistsRadio() {
        Spotify.fixtures = java.util.function.Function { req ->
            when {
                req == "RADIO spotify:track:70LcF31zb1H0PyJoS1Sx1r" ->
                    JSONObject().put("mediaItems", JSONArray().put(JSONObject().put("uri", "spotify:playlist:37i9dQZF1E8Mn0BLAE1Wcq")))
                req.startsWith("GET /search?type=playlist") -> JSONObject().put("playlists", JSONObject().put("items", JSONArray()
                    .put(JSONObject().put("id", "37i9dQZF1E4A2FqXjcsyRn").put("name", "Vaundy Radio").put("type", "playlist")
                        .put("owner", JSONObject().put("id", "spotify")))))
                else -> null
            }
        }
        assertEquals("37i9dQZF1E8Mn0BLAE1Wcq", SpotifyRadio.find("spotify:track:70LcF31zb1H0PyJoS1Sx1r", "Vaundy"))
        assertEquals("37i9dQZF1E4A2FqXjcsyRn", SpotifyRadio.find("spotify:track:0000000000000000000000", "Vaundy"))
        assertNull(SpotifyRadio.find("spotify:track:0000000000000000000000", null))
    }

    // ---------------------------------------------------------------- screens

    private fun idle(ms: Long) {
        var t = 0L
        while (t < ms) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); t += 16 }
    }

    private fun settle(rounds: Int = 40) { repeat(rounds) { idle(50); Thread.sleep(20) } }

    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView) out.add(v.text.toString())
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    private fun findText(v: View, text: String): View? {
        if (v is TextView && v.text.toString() == text) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), text)?.let { return it }
        return null
    }

    private fun track(i: Int, artist: JSONObject): JSONObject = JSONObject().put("type", "track").put("id", "t$i")
        .put("uri", "spotify:track:t$i").put("name", "Search song $i").put("duration_ms", 200000)
        .put("artists", JSONArray().put(artist))

    private fun loggedIn() {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().putString("refresh_token", "test").putString("client_id", "abc").commit()
    }

    @Test fun artistPageShowsWebProfileAndDiscographyGrid() {
        loggedIn()
        val artist = JSONObject().put("id", radiohead).put("name", "Radiohead").put("type", "artist").put("uri", "spotify:artist:$radiohead")
        val ov = SpotifyOpenMap.overview(res("queryArtistOverview"))
        ov.getJSONObject("about").put("biography", "A band.").put("top_cities", JSONArray()
            .put(JSONObject().put("city", "London").put("country", "GB").put("listeners", 594148)))
        Spotify.fixtures = java.util.function.Function { req ->
            when {
                req == "WEB /artists/$radiohead/overview" -> ov
                req.startsWith("GET /artists/$radiohead/albums") && req.contains("include_groups=album,single") && req.contains("offset=0") -> {
                    val a = JSONArray()
                    for (i in 0 until 14) a.put(JSONObject().put("type", "album").put("id", "al$i").put("uri", "spotify:album:al$i")
                        .put("name", "Release $i").put("album_group", if (i % 3 == 0) "single" else "album")
                        .put("album_type", if (i % 3 == 0) "single" else "album").put("release_date", "20${10 + i}-01-01")
                        .put("total_tracks", 10).put("artists", JSONArray().put(artist)).put("images", JSONArray()))
                    JSONObject().put("items", a)
                }
                req.startsWith("GET /search?type=track") -> {
                    val a = JSONArray(); for (i in 0 until 3) a.put(track(i, artist))
                    JSONObject().put("tracks", JSONObject().put("items", a))
                }
                req.startsWith("EVENTS ") -> JSONObject().put("items", JSONArray())
                req.startsWith("GET /me/library/contains") || req.startsWith("GET /me/following/contains") ->
                    JSONObject().put("items", JSONArray().put(false))
                else -> null
            }
        }
        RuntimeEnvironment.setQualifiers("en-w393dp-h852dp-xxhdpi")
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).setup().visible().get()
        settle(10)
        val page = Pages.DetailPage(a, Widgets.Item.of(artist))
        a.push(page)
        settle()
        val all = texts(page)
        // the real top songs (the web player's, not the search's)
        assertTrue(all.toString(), all.contains(ov.getJSONArray("tracks").getJSONObject(0).getString("name")))
        assertFalse(all.contains("Search song 0"))
        assertTrue(all.contains(a.getString(R.string.artist_related)))
        assertTrue(all.contains("The Smiths"))
        assertTrue(all.contains(a.getString(R.string.artist_about)))
        assertTrue(all.contains(a.getString(R.string.artist_monthly, java.text.NumberFormat.getIntegerInstance().format(46554137L))))
        assertTrue(all.contains("A band."))
        assertTrue(all.contains("London, GB"))
        // the discography rail holds ten; "Show all" opens all fourteen as a grid, with the chips
        val f = Pages.DetailPage::class.java.getDeclaredField("discogSlots")
        f.isAccessible = true
        @Suppress("UNCHECKED_CAST") val slots = f.get(page) as Array<LinearLayout>
        val more = findText(slots[0], a.getString(R.string.show_all) + "  14")
        assertNotNull(texts(slots[0]).toString(), more)
        more!!.performClick()
        settle(10)
        val grid = a.currentPage()
        assertTrue(grid is Pages.ReleasesPage)
        val g = texts(grid)
        for (i in 0 until 14) assertTrue("Release $i in the grid", g.contains("Release $i"))
        findText(grid, a.getString(R.string.singles_eps))!!.performClick()
        settle(5)
        val singles = texts(grid)
        assertTrue(singles.contains("Release 0"))
        assertFalse(singles.contains("Release 1"))
    }

    @Test fun searchShowsPodcastsEpisodesAndAudiobooks() {
        loggedIn()
        val o = SpotifyOpenMap.search(res("searchDesktop"),
            setOf("track", "artist", "album", "playlist", "show", "episode", "audiobook"), 8, 0)
        Spotify.fixtures = java.util.function.Function { req -> if (req.startsWith("GET " + Pages.SearchPage.SEARCH_PATH)) o else null }
        RuntimeEnvironment.setQualifiers("en-w393dp-h852dp-xxhdpi")
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).setup().visible().get()
        settle(10)
        a.onSearch()
        settle(5)
        (a.currentPage() as Pages.SearchPage).query("vaundy", true)
        settle()
        val all = texts(a.currentPage())
        assertTrue(all.toString(), all.contains(a.getString(R.string.lib_shows)))
        assertTrue(all.contains(a.getString(R.string.search_episodes)))
        assertTrue(all.contains(a.getString(R.string.lib_audiobooks)))
        assertTrue(all.contains(o.getJSONObject("episodes").getJSONArray("items").getJSONObject(0).getString("name")))
    }
}
