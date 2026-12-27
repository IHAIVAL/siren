package com.oneuibook.siren.next.ytm

import android.content.Context
import com.oneuibook.siren.next.spotify.HttpResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The self test's "YouTube Music answers" (docs/YTM_NO_MUSIC_PLAN.md NM1): which of the causes an empty home has. The answers are made up. */
@RunWith(RobolectricTestRunner::class)
class YtmAnswersTest {
    @After fun out() = YtmAuth.signOut()

    private fun told(known: Int, shelves: String, code: Int = 200): YtmAnswers.Told {
        YtmAuth.init(RuntimeEnvironment.getApplication().getSharedPreferences("ytmanswers", Context.MODE_PRIVATE))
        assertTrue(YtmAuth.save("SAPISID=secret/ONE"))
        val s = YtmSession({ _, _, _, _ -> HttpResponse(code, """{"responseContext":{"p":[{"key":"logged_in","value":"$known"}]},"contents":{"sectionListRenderer":{"contents":[$shelves]}}}""") },
            renew = { null }, over = {})
        return YtmAnswers.ask(YtmCatalog(s, auth = { YtmAuth.headers() }), s)
    }

    @Test fun eachCauseReadsDifferently() {
        val card = """{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Secret"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_secret"}}}}"""
        val music = told(1, """{"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"Secret"}]}}},"contents":[$card]}}""")
        assertTrue(music.summary, music.good)
        assertTrue(music.summary, music.summary.startsWith("account taken: home 1 shelves read of "))
        val none = told(1, """{"messageRenderer":{}}""")
        assertFalse(none.good)
        assertTrue(none.summary, none.summary.startsWith("account taken: home 0 shelves read of 0 sent"))
        assertTrue(none.detail, "sectionList 1 message 1, greyed 0" in none.detail)
        val stranger = told(0, "")
        assertFalse(stranger.good)
        assertTrue(stranger.summary, stranger.summary.startsWith("sign-in no longer taken: "))
        assertTrue(told(1, "", 500).summary, "home failed (500)" in told(1, "", 500).summary)
        for (t in listOf(music, none, stranger)) assertEquals("", listOf("Secret", "secret", "SAPISID").filter { it in t.summary + t.detail }.joinToString())
    }
}
