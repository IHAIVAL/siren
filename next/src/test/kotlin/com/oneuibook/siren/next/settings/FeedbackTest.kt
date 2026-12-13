package com.oneuibook.siren.next.settings

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** P1: the feedback page's sending (old Feedback.kt): the relay's three steps with kind "feedback", and a scrubbed text. */
@RunWith(RobolectricTestRunner::class)
class FeedbackTest {
    @Test fun sendsTextAndPicturesThroughTheRelayAsFeedback() {
        val calls = ArrayList<Pair<String, String>>()
        val url = Feedback.send("it broke", listOf({ byteArrayOf(1, 2) }, { byteArrayOf(3) })) { path, _, body ->
            calls += path to body
            when {
                path == "/v1/begin" -> JSONObject().put("ticket", "T1")
                path.startsWith("/v1/file") -> JSONObject().put("sha", "s" + calls.size)
                else -> JSONObject().put("issue", "https://github.com/IHAIVAL/siren/issues/9").put("url", "x")
            }
        }
        assertEquals("https://github.com/IHAIVAL/siren/issues/9", url)
        val begin = JSONObject(calls[0].second)
        assertEquals("feedback", begin.getString("kind"))
        assertEquals("it broke", begin.getString("md"))
        assertEquals(2, begin.getJSONArray("shots").length())
        assertEquals("/v1/file?ticket=T1&name=photo_1.jpg", calls[1].first)
        assertEquals("AQI=", calls[1].second)
        assertEquals("/v1/finish", calls[3].first)
        assertEquals(2, JSONObject(calls[3].second).getJSONArray("files").length())
    }

    @Test fun theTextCarriesTheAppAndNoSecrets() {
        val c = RuntimeEnvironment.getApplication()
        val t = Feedback.text(c, "my token=abcdef123456 and mail me@example.com\n", null)
        assertTrue(t, t.startsWith("my token=‹hidden› and mail ‹email›"))
        assertTrue(t, t.contains("- app next-"))
        assertTrue(t, t.contains("- last self test: "))
        assertFalse(t, t.contains("abcdef123456") || t.contains("me@example.com"))
        val long = Feedback.text(c, "가".repeat(9000), null)
        assertEquals("at most 8000 characters of what was written", 8000, long.substringBefore("\n").length)
    }
}
