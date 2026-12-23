package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The genre tiles' covers ([GenreCovers]): from what explore showed, never two alike, and what the missing ones cost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GenreCoversTest {
    private val genres = 1 until ExploreRows.GENRE_QUERY.size
    private val fetched = java.util.concurrent.CopyOnWriteArrayList<String>()

    @Before fun pictures() { Images.fetch = { fetched += it; Fixtures.fakeImage(it) }; Images.dir = null }
    @After fun real() { Images.fetch = null }

    private fun path(i: Int) = SpotifyBrowse.searchPath("track", ExploreRows.GENRE_QUERY[i])
    private fun url(album: String) = "https://i.scdn.co/image/$album"
    private fun answer(vararg songs: JSONObject) = JSONObject().put("tracks", JSONObject().put("items", JSONArray(songs.toList()))).toString()
    private fun song(album: String) = Fixtures.track("t$album", album, "Artist $album", album)
    private fun Fixtures.explore(i: Int, salt: Int = 0) = ExploreRows.specs(model, ctx).first { it.key == "e_g$i" }.load(salt)
    private fun Fixtures.searches() = sent.filter { "/search" in it }
    private fun Fixtures.all() { for (i in genres) ok(path(i), answer(song("a$i"), song("b$i"))) }

    @Test fun whatExploreShowedStaysForGood() {
        val f = Fixtures("genre_covers")
        f.all()
        f.explore(5)
        assertEquals(mapOf(5 to url("a5")), f.model.genreCovers.shown.value)
        // (its answer is long gone, the app started anew)
        f.dir.deleteRecursively()
        assertEquals(mapOf(5 to url("a5")), GenreCovers(f.spotify, f.prefs).shown.value)
        // explore's next picks, and an answer without a song, which changes nothing
        f.ok(path(5) + "&offset=10", answer(song("c5")))
        f.explore(5, salt = 1)
        assertEquals(url("c5"), f.model.genreCovers.shown.value[5])
        f.model.genreCovers.learn(5, emptyList())
        assertEquals(url("c5"), GenreCovers(f.spotify, f.prefs).shown.value[5])
        f.model.genreCovers.forget()
        assertEquals(emptyMap<Int, String>(), GenreCovers(f.spotify, f.prefs).shown.value)
    }

    @Test fun noCoverIsOnTwoTiles() {
        val c = GenreCovers.Cover(url("x"), "x|artist")
        // the same picture, then the same record's other edition with a picture of its own
        val again = GenreCovers.Cover(url("x2"), "x|artist")
        val own = GenreCovers.Cover(url("y"), "y|artist")
        assertEquals(mapOf(1 to url("x"), 2 to url("y")), GenreCovers.pick(mapOf(1 to listOf(c), 2 to listOf(c, again, own))))
        // nothing of its own left: only its colour
        assertEquals(mapOf(3 to url("x")), GenreCovers.pick(mapOf(3 to listOf(c), 4 to listOf(again))))
    }

    @Test fun theMissingOnesAreAskedOnceApart() = runBlocking {
        val f = Fixtures("genre_covers")
        f.all()
        // explore's answers from before this version are used as they are
        for (i in listOf(1, 2)) f.spotify.get(path(i))
        f.ok(path(9), answer())
        f.sent.clear()
        val pauses = ArrayList<Long>()
        var searching = 3
        f.model.genreCovers.fill({ pauses += it }) { searching-- <= 0 }
        assertEquals("one search for each of the others", (genres - listOf(1, 2)).map { "GET ${path(it)}" }, f.searches())
        assertEquals("one after the other, none while the search page is open", genres.count() - 2 + 3, pauses.size)
        assertTrue(pauses.all { it == GenreCovers.GAP_MS })
        assertEquals((genres - 9).associateWith { url("a$it") }, f.model.genreCovers.shown.value)
        assertEquals("their pictures are here before the page asks", (genres - listOf(1, 2, 9)).map { url("a$it") }, fetched.toList())
        // from then on nothing, not even for the genre without a song
        f.model.genreCovers.fill({}) { true }
        GenreCovers(f.spotify, f.prefs).fill({}) { true }
        assertEquals(genres.count() - 2, f.searches().size)
    }

    @Test fun aRefusedSearchEndsItUntilTheNextTime() = runBlocking {
        val f = Fixtures("genre_covers")
        f.all()
        f.answers[path(3)] = { HttpResponse(500, """{"error":{"status":500}}""") }
        f.model.genreCovers.fill({}) { true }
        assertEquals(setOf(1, 2), f.model.genreCovers.shown.value.keys)
        assertTrue("none after it: ${f.searches()}", f.searches().none { path(4) in it })
        f.ok(path(3), answer(song("a3")))
        f.model.genreCovers.fill({}) { true }
        assertEquals(genres.toSet(), f.model.genreCovers.shown.value.keys)
    }
}
