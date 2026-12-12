package com.oneuibook.siren.next.ytm

import android.content.Context
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * YouTube Music's up-next (InnerTube `next`, user 12-12 "YTM 라디오 / 리스트 끝나면 이어서") through the app's one
 * client, and a YouTube Music song's like given to the account only when signed in.
 */
@RunWith(RobolectricTestRunner::class)
class YtmRadioTest {
    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }

    private class Call(val url: String, val headers: Map<String, String>, val body: JSONObject)

    private class FakeHttp(val answer: (Call) -> HttpResponse) : Http {
        val calls = ArrayList<Call>()
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val c = Call(url, headers, JSONObject(body ?: "{}"))
            calls += c
            return answer(c)
        }
    }

    private fun radioHttp() = FakeHttp { c ->
        if (c.body.has("continuation")) HttpResponse(200, fixture("next_more.json")) else HttpResponse(200, fixture("next_radio.json"))
    }

    @Test fun aSongsRadioIsItsUpNextWithoutTheSeed() {
        val http = radioHttp()
        val page = YtmRadio(YtmCatalog(http, "ko", "KR")).start("lYBUbBu4W08")
        val c = http.calls.single()
        assertTrue(c.url.startsWith(YtmCatalog.API_BASE + "next?"))
        assertEquals("RDAMVMlYBUbBu4W08", c.body.getString("playlistId"))
        assertEquals("lYBUbBu4W08", c.body.getString("videoId"))
        assertEquals("WEB_REMIX", c.body.getJSONObject("context").getJSONObject("client").getString("clientName"))
        // (the seed left out; an unplayable row and the automix preview are not songs)
        assertEquals(listOf("mw3kSNIxjqo", "hDU4GB1PTxc", "ABCDEFGHIJ1"), page.songs.map { it.id })
        assertTrue(page.continuation.isNotEmpty())
        assertEquals("RDAMVMlYBUbBu4W08", page.playlistId)
        // (signed out: no account headers)
        assertFalse(c.headers.keys.any { it.equals("Cookie", true) || it.equals("Authorization", true) })
    }

    @Test fun aRowsArtistAlbumLengthAndPicture() {
        val page = YtmRadio(YtmCatalog(radioHttp(), "ko", "KR")).start("lYBUbBu4W08")
        val song = page.songs.first { it.id == "ABCDEFGHIJ1" }
        assertEquals("夜に駆ける", song.title)
        assertEquals("YOASOBI", song.artist)
        assertEquals("THE BOOK", song.album)
        assertEquals("MPREb_album1", song.albumId)
        assertEquals("UCvpredjG93ifbCP1Y77JyFA", song.artistId)
        assertEquals(261_000L, song.durationMs)
        assertEquals("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj", song.thumb)
        val video = page.songs.first { it.id == "mw3kSNIxjqo" }
        assertEquals("Taylor Swift", video.artist)
        assertEquals(313_000L, video.durationMs)
    }

    @Test fun aChannelsTopicNameIsTheArtist() {
        assertEquals("Rick Astley", YtmRadioParse.cleanArtist("Rick Astley - 주제"))
        assertEquals("Rick Astley", YtmRadioParse.cleanArtist("Rick Astley - Topic"))
        assertEquals("Hi-Fi - Set", YtmRadioParse.cleanArtist("Hi-Fi - Set"))
    }

    @Test fun theNextPageComesFromTheContinuation() {
        val http = radioHttp()
        val r = YtmRadio(YtmCatalog(http, "ko", "KR"))
        val first = r.start("lYBUbBu4W08")
        val more = r.more(first.continuation)
        val c = http.calls.last()
        assertEquals(first.continuation, c.body.getString("continuation"))
        assertTrue(c.url.contains("ctoken="))
        assertEquals(listOf("6p-lDYPR2P8", "wh4ktk93lEQ"), more.songs.map { it.id })
        assertEquals("", more.continuation)
    }

    @Test fun signedInTheUpNextIsTheAccounts() {
        val http = radioHttp()
        YtmRadio(YtmCatalog(http, "ko", "KR", auth = { mapOf("Cookie" to "SAPISID=x", "Authorization" to "SAPISIDHASH 1_y") })).start("lYBUbBu4W08")
        assertEquals("SAPISID=x", http.calls.single().headers["Cookie"])
    }

    // ---- likes

    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("ytm_likes_test", Context.MODE_PRIVATE)

    @Test fun signedOutALikeStaysInTheAppOnly() {
        prefs.edit().clear().commit()
        val http = FakeHttp { HttpResponse(200, "{}") }
        val likes = YtmLikes({ YtmCatalog(http, "ko", "KR") }, prefs, { it() }, signedIn = { false })
        likes.liked("ABCDEFGHIJ1", true)
        assertTrue(http.calls.isEmpty())
        assertTrue(likes.pending().isEmpty())
    }

    @Test fun signedInALikeAndATakeBackGoToYouTubeMusic() {
        prefs.edit().clear().commit()
        val http = FakeHttp { HttpResponse(200, "{}") }
        val auth = { mapOf("Cookie" to "SAPISID=x") }
        val likes = YtmLikes({ YtmCatalog(http, "ko", "KR", auth = auth) }, prefs, { it() }, signedIn = { true })
        likes.liked("ABCDEFGHIJ1", true)
        likes.liked("ABCDEFGHIJ1", false)
        assertEquals(listOf("like/like", "like/removelike"), http.calls.map { it.url.removePrefix(YtmCatalog.API_BASE).substringBefore('?') })
        assertEquals("ABCDEFGHIJ1", http.calls[0].body.getJSONObject("target").getString("videoId"))
        assertEquals("SAPISID=x", http.calls[0].headers["Cookie"])
        assertTrue(likes.pending().isEmpty())
        // (not a video id: nothing)
        likes.liked("../x", true)
        assertEquals(2, http.calls.size)
    }

    @Test fun aLikeThatFailedWaitsForTheNextSend() {
        prefs.edit().clear().commit()
        var up = false
        val http = FakeHttp { if (up) HttpResponse(200, "{}") else HttpResponse(503, "") }
        val likes = YtmLikes({ YtmCatalog(http, "ko", "KR", auth = { mapOf("Cookie" to "SAPISID=x") }) }, prefs, { it() }, signedIn = { true })
        likes.liked("ABCDEFGHIJ1", true)
        assertEquals(mapOf("ABCDEFGHIJ1" to true), likes.pending())
        up = true
        likes.flush()
        assertTrue(likes.pending().isEmpty())
        assertEquals(2, http.calls.size)
    }
}
