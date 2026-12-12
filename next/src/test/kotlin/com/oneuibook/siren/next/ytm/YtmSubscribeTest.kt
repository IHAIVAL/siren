package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.YtmPages
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 12-12 item 3 (upstream Prism B1A1/B1A2): a YouTube Music artist's subscribe button read from its page, the subscribe
 * and dislike calls on the signed-in account, and neither asked signed out.
 */
@RunWith(RobolectricTestRunner::class)
class YtmSubscribeTest {
    private class Call(val url: String, val headers: Map<String, String>, val body: JSONObject)

    private class FakeHttp(val answer: (Call) -> HttpResponse = { HttpResponse(200, "{}") }) : Http {
        val calls = ArrayList<Call>()
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val c = Call(url, headers, JSONObject(body ?: "{}"))
            calls += c
            return answer(c)
        }
    }

    private val account = mapOf("Cookie" to "SAPISID=x", "Authorization" to "SAPISIDHASH 1_y")

    private fun artistPage(subscribed: Boolean, channel: String? = "UCchannel0001") = JSONObject("""{"header":{"musicImmersiveHeaderRenderer":{
        "title":{"runs":[{"text":"IVE"}]},
        "subscriptionButton":{"subscribeButtonRenderer":{${if (channel != null) "\"channelId\":\"$channel\"," else ""}"subscribed":$subscribed,
          "subscriberCountText":{"runs":[{"text":"450만"}]}}}}}}""")

    @Test fun theArtistPageSaysWhetherTheAccountSubscribes() {
        val on = YtmParse.parseDetail(artistPage(true), "UCartistpage1", YtmKind.ARTIST)
        assertEquals("UCchannel0001", on.channelId)
        assertEquals(true, on.subscribed)
        val off = YtmParse.parseDetail(artistPage(false, channel = null), "UCartistpage1", YtmKind.ARTIST)
        assertEquals("no channel in the button: the page's own UC id", "UCartistpage1", off.channelId)
        assertEquals(false, off.subscribed)
        val none = YtmParse.parseDetail(JSONObject("""{"header":{"musicImmersiveHeaderRenderer":{"title":{"runs":[{"text":"IVE"}]}}}}"""), "UCartistpage1", YtmKind.ARTIST)
        assertNull(none.subscribed)
        assertEquals("", none.channelId)
        val page = YtmPages.artist(on, BrowseItem(Ytm.TYPE_ARTIST, "UCartistpage1", "ytm:UCartistpage1", "IVE"))
        assertEquals("UCchannel0001", page.channelId)
        assertEquals(true, page.subscribed)
    }

    @Test fun subscribeAndDislikeGoToTheSignedInAccount() {
        val http = FakeHttp()
        val cat = YtmCatalog(http, "ko", "KR", auth = { account })
        cat.subscribe("UCchannel0001", true)
        cat.subscribe("UCchannel0001", false)
        cat.dislike("dQw4w9WgXcQ")
        assertTrue(http.calls[0].url.startsWith(YtmCatalog.API_BASE + "subscription/subscribe?"))
        assertEquals("UCchannel0001", http.calls[0].body.getJSONArray("channelIds").getString(0))
        assertTrue(http.calls[1].url.startsWith(YtmCatalog.API_BASE + "subscription/unsubscribe?"))
        assertTrue(http.calls[2].url.startsWith(YtmCatalog.API_BASE + "like/dislike?"))
        assertEquals("dQw4w9WgXcQ", http.calls[2].body.getJSONObject("target").getString("videoId"))
        assertTrue(http.calls.all { it.headers["Cookie"] == "SAPISID=x" })
    }

    @Test fun signedOutNothingIsAsked() {
        val http = FakeHttp()
        val cat = YtmCatalog(http, "ko", "KR", auth = { null })
        try { cat.subscribe("UCchannel0001", true); fail() } catch (e: YtmError) { assertEquals(401, e.code) }
        try { cat.dislike("dQw4w9WgXcQ"); fail() } catch (e: YtmError) { assertEquals(401, e.code) }
        assertTrue(http.calls.isEmpty())
    }

    @Test fun aRefusalIsAnError() {
        val cat = YtmCatalog(FakeHttp { HttpResponse(403, "") }, "ko", "KR", auth = { account })
        try { cat.subscribe("UCchannel0001", true); fail() } catch (e: YtmError) { assertEquals(403, e.code) }
    }
}
