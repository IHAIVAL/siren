package com.oneuibook.siren.next.selftest

import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.state.Progress
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 자가 진단 (b42 feedback 16): what the report says and hides, and the relay's three steps. */
@RunWith(RobolectricTestRunner::class)
class SelfTestTest {
    private fun item(section: String, name: String, status: String, summary: String, detail: String = "") =
        SelfTest.Item(section, name).also { it.status = status; it.summary = summary; it.detail.append(detail) }

    /** 0.0.7 feedback 17: turn and back; fold / unfold only where there is a hinge ("펴기는 폴더블일때만"). */
    @Test
    fun turnsAlwaysFoldsOnlyOnAFoldable() {
        assertEquals(listOf("landscape", "portrait"), SelfTest.planKeys(411, 891, foldable = false))
        assertEquals(listOf("portrait", "landscape"), SelfTest.planKeys(891, 411, foldable = false))
        assertEquals(listOf("landscape", "portrait", "unfolded", "landscape", "portrait", "folded"), SelfTest.planKeys(369, 905, foldable = true))
        assertEquals(listOf("landscape", "portrait", "folded", "landscape", "portrait", "unfolded"), SelfTest.planKeys(707, 823, foldable = true))
        assertFalse("a tablet without a hinge is not asked to fold", SelfTest.planKeys(876, 1400, foldable = false).any { it == "folded" || it == "unfolded" })
    }

    @Test
    fun theReportHidesSecretsAccountsAndTheOutputDevicesName() {
        SelfTest.setForTest(listOf(
            item("playback", "state and output", "INFO", "Bluetooth, up next 3", "output: Bluetooth\nname seen: 철수의 Buds3 Pro"),
            item("spotify", "sign-in", "PASS", "signed in", "Authorization: Bearer BQDabcdefghijklmnop1234\nuser someone@example.com spotify:user:abc123xyz refresh_token=AQD1234567890abcdef"),
        ), private = listOf("철수의 Buds3 Pro"))
        val md = SelfTest.markdown()
        val js = SelfTest.json().toString()
        for (s in listOf(md, js)) {
            assertFalse(s, s.contains("Buds3"))
            assertFalse(s, s.contains("BQDabcdefghijklmnop1234"))
            assertFalse(s, s.contains("someone@example.com"))
            assertFalse(s, s.contains("abc123xyz"))
            assertFalse(s, s.contains("AQD1234567890abcdef"))
        }
        assertTrue(md, md.contains("‹output device›") && md.contains("‹email›") && md.contains("spotify:user:‹id›"))
        assertTrue(md, md.contains("**0 fail · 0 warn · 1 pass · 0 skipped**"))
        assertTrue(md, md.contains("| PASS | spotify | sign-in | signed in |"))
        assertEquals(2, SelfTest.json().getJSONArray("items").length())
    }

    @Test
    fun aReportGoesToTheRelayInItsThreeSteps() {
        SelfTest.setForTest(listOf(item("device", "phone and app", "INFO", "x"), item("lyrics", "now playing", "WARN", "no lyrics"),
            item("spotify", "sign-in", "FAIL", "not signed in"), item("spotify", "/me", "PASS", "answered")))
        val calls = ArrayList<Triple<String, String, String>>()
        val out = SelfTest.send(SelfTest.markdown(), SelfTest.json().toString(), listOf("window.jpg" to { byteArrayOf(1, 2, 3) })) { path, type, body ->
            calls += Triple(path, type, body)
            when {
                path == "/v1/begin" -> JSONObject().put("ticket", "t i/c+k").put("folder", "reports/x")
                path.startsWith("/v1/file") -> JSONObject().put("sha", "abc")
                else -> JSONObject().put("issue", "https://github.com/IHAIVAL/siren/issues/9").put("url", "https://github.com/IHAIVAL/siren/tree/selftest-reports/reports/x").put("notice", "budget80")
            }
        }
        assertEquals(listOf("/v1/begin", "/v1/file?ticket=t+i%2Fc%2Bk&name=window.jpg", "/v1/finish"), calls.map { it.first })
        val begin = JSONObject(calls[0].third)
        assertTrue(begin.getString("app").startsWith("next-"))
        val c = begin.getJSONObject("counts")
        assertEquals(listOf(1, 1, 1, 0), listOf(c.getInt("fail"), c.getInt("warn"), c.getInt("pass"), c.getInt("skip")))
        assertEquals("window.jpg", begin.getJSONArray("shots").getString(0))
        assertTrue(begin.getString("md").contains("Siren Next self test"))
        assertEquals("text/plain", calls[1].second)
        assertEquals("AQID", calls[1].third)   // (the picture's bytes in Base64)
        val fin = JSONObject(calls[2].third)
        assertEquals("t i/c+k", fin.getString("ticket"))
        assertEquals("abc", fin.getJSONArray("files").getJSONObject(0).getString("sha"))
        assertEquals("https://github.com/IHAIVAL/siren/issues/9" to "budget80", out)
    }

    @Test
    fun thePlayersPartsAreWrittenDownAndAPartOutsideTheWindowFails() {
        val win = WindowSpec(411f, 891f, Insets(top = 32f, bottom = 24f))
        val text = SelfTest.playerText(win, Layout.compute(win, Progress(open = 1f)), Progress(open = 1f))
        assertTrue(text, text.startsWith("window 411x891 kind PHONE open=1.0"))
        assertTrue(text, Regex("(?m)^cover: ").containsMatchIn(text) && Regex("(?m)^plateau: ").containsMatchIn(text))
        assertEquals("INFO", SelfTest.judgeLayout(text))
        assertEquals("FAIL", SelfTest.judgeLayout("window 411x891 kind PHONE open=1.0\ncover: 0.0,0.0,411.0,411.0\nplateau: 8.0,900.0,403.0,1100.0"))
        assertEquals("FAIL", SelfTest.judgeLayout("window 411x891 kind PHONE open=1.0\ncover: 0.0,0.0,0.0,0.0\nplateau: 8.0,600.0,403.0,800.0"))
        // (a closed or half-open player is not judged)
        assertEquals("INFO", SelfTest.judgeLayout("window 411x891 kind PHONE open=0.0\nplateau: 8.0,900.0,403.0,1100.0"))
    }

    /**
     * 와이드 폴드 self test 12-20: the sheet rested at 0.10 (0.013 after split screen), the plateau and strip 38dp too
     * high, and "layout now" passed. A movement at rest part-way is named; at an end (or within rounding of it) it is not.
     */
    @Test
    fun aMovementRestingPartWayIsNamed() {
        val win = WindowSpec(933f, 704f, Insets(top = 32f, bottom = 15f))
        val at = SelfTest.playerText(win, Layout.compute(win, Progress(open = 1f, sheet = 0.1f)), Progress(open = 1f, sheet = 0.1f))
        assertEquals(listOf("sheet=0.1"), SelfTest.midway(at))
        assertEquals(listOf("sheet=0.013"), SelfTest.midway("window 463x704 kind SHORT_COVER open=1.0 expand=0.0 lyrics=0.0 sheet=0.013"))
        assertEquals(listOf("open=0.85", "lyrics=0.5"), SelfTest.midway("window 411x891 kind PHONE open=0.85 expand=0.0 lyrics=0.5 sheet=0.0"))
        assertEquals(emptyList<String>(), SelfTest.midway("window 411x891 kind PHONE open=1.0 expand=1.0 lyrics=0.0 sheet=1.0E-4"))
        assertEquals(emptyList<String>(), SelfTest.midway(SelfTest.playerText(win, Layout.compute(win, Progress(open = 1f)), Progress(open = 1f))))
        assertTrue(SelfTest.restsPartWay(listOf("sheet=0.1")).contains("sheet=0.1"))
    }

    /** Every report warned "answered, no clip" since the one song it asked for has no Canvas any more. */
    @Test
    fun canvasIsAskedForSongsThatHadAClip() {
        val clip = "https://canvaz.scdn.co/upload/artist/x/video/abc.cnvs.mp4"
        fun answer(url: String?) = SpotifyOpenMap.CanvasAnswer(url, "", "")
        val asked = ArrayList<String>()
        fun verdict(had: List<String>, say: (String) -> SpotifyOpenMap.CanvasAnswer?): Pair<String, String> { asked.clear(); return SelfTest.canvasVerdict(had) { asked += it; say(it) } }

        assertEquals("PASS" to "clip from canvaz.scdn.co", verdict(listOf("a", "b", "c")) { answer(if (it == "a") null else clip) })
        assertEquals("the first that has one is enough", listOf("a", "b"), asked)
        assertEquals("WARN" to "answered, no clip for 2 that had one", verdict(listOf("a", "b")) { answer(null) })
        assertEquals("FAIL" to "no answer", verdict(listOf("a", "b")) { null })
        assertEquals("not waited for again", listOf("a"), asked)
        assertEquals("FAIL" to "clip host not taken: example.com", verdict(listOf("a")) { answer("https://example.com/x.mp4") })
        assertEquals("nothing to expect a clip of", "INFO" to "answered; no song here had a clip yet", verdict(emptyList()) { answer(null) })
        assertEquals(1, asked.size)
    }
}
