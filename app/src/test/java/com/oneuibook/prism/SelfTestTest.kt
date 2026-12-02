package com.oneuibook.prism

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The one-tap self test (user 2026-12-02): the player rules it checks on the device, the report it writes, and the
 * share provider serving its zip.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SelfTestTest {
    @After fun clear() { SelfTest.items.clear() }

    private fun layout(art: Int, plateau: Int, wide: Boolean = false, panel: Int = 0, refl: Double = 1.0, badge: String = "SSC · 24bit/96kHz") =
        JSONObject().put("density", 1.0).put("art", JSONArray(listOf(0, 0, art, art))).put("plateau", JSONArray(listOf(0, art, plateau, art + 120)))
            .put("column", JSONArray(listOf(0, 0, 400, 900))).put("plateauShown", true).put("badgeShown", badge.isNotEmpty())
            .put("badgeText", badge).put("badgeFull", badge).put("reflA", refl).put("wide", wide).put("panel", panel)

    private fun judged(o: JSONObject, panel: Int = 0): SelfTest.Item = SelfTest.Item("player", "t").also { SelfTest.judge(it, panel, o, null) }

    @Test fun plateauAsWideAsTheCoverPasses() {
        val it = judged(layout(360, 361))
        assertEquals(it.summary, "PASS", it.status)
    }

    @Test fun plateauFloatingInsideTheCoverPasses() {
        // (user 2026-12-02, "떠 있어야지": 8dp inside the cover's edges on each side)
        val it = judged(layout(360, 344))
        assertEquals(it.summary, "PASS", it.status)
    }

    @Test fun plateauNarrowerThanTheCoverFails() {
        // (user 2026-12-02 on the Fold6, "플래토 작음": no 16dp margins any more, the plateau is exactly the cover's width)
        val it = judged(layout(360, 328))
        assertEquals("FAIL", it.status)
        assertTrue(it.summary, it.summary.contains("plateau 328dp but cover 360dp"))
    }

    @Test fun halfScreenPreviewIsTheRulesException() {
        assertEquals("PASS", judged(layout(360, 300, wide = true).put("twoCol", true)).status)
    }

    /** 0.9.81 report: two false warnings about the cover's share of its column. */
    @Test fun coverShareUsesItsOwnColumn() {
        // two columns: the column box spans the window, the cover's column is half of it (361 of 480dp, not of 960dp)
        val two = layout(361, 361, wide = true, panel = 1).put("twoCol", true).put("column", JSONArray(listOf(0, 0, 960, 391)))
        assertEquals(two.toString(), "PASS", judged(two, 1).status)
        // one column, lyrics: the cover is the small header thumbnail by design
        val head = layout(64, 0, panel = 1).put("mode", 1).put("plateauShown", false)
        assertEquals("PASS", judged(head, 1).status)
        // a real shrink still warns
        assertEquals("WARN", judged(layout(120, 120)).status)
    }

    /** User 2026-12-02 "플래토만 최대 560dp": the wide one-column full screen, cover across the window. */
    @Test fun widePlateauIsCappedAndCentred() {
        fun wideFull(plL: Int, plR: Int) = layout(900, 0, wide = true).put("column", JSONArray(listOf(0, 0, 900, 700)))
            .put("plateau", JSONArray(listOf(plL, 600, plR, 720)))
        assertEquals("PASS", judged(wideFull(170, 730)).status)
        assertEquals("FAIL", judged(wideFull(20, 580)).status)
        assertEquals("FAIL", judged(wideFull(100, 800)).status)
        // the half-screen preview stays the exception
        assertEquals("PASS", judged(layout(360, 300, wide = true).put("twoCol", true)).status)
    }

    /** User 2026-12-02 "재생바 오른쪽으로 붙이기": the "Playing from" strip with lyrics or the queue open. */
    @Test fun stripFollowsThePreview() {
        fun lyr(strip: List<Int>, pre: List<Int>) = layout(400, 400, wide = true, panel = 1).put("twoCol", true)
            .put("column", JSONArray(listOf(0, 0, 900, 700))).put("half", 450.0).put("stripShown", true)
            .put("strip", JSONArray(strip)).put("previewStrip", JSONArray(pre))
        // the preview's strip crossed the middle: now in the right column, same height
        assertEquals("PASS", judged(lyr(listOf(470, 600, 880, 650), listOf(200, 600, 700, 650)), 1).status)
        assertEquals("FAIL", judged(lyr(listOf(200, 600, 700, 650), listOf(200, 600, 700, 650)), 1).status)
        assertEquals("FAIL", judged(lyr(listOf(470, 640, 880, 690), listOf(200, 600, 700, 650)), 1).status)
        // already on its side: stays
        assertEquals("PASS", judged(lyr(listOf(470, 600, 880, 650), listOf(470, 600, 880, 650)), 1).status)
        assertEquals("FAIL", judged(lyr(listOf(480, 620, 880, 670), listOf(470, 600, 880, 650)), 1).status)
    }

    @Test fun mirrorAndBadgeAreChecked() {
        assertEquals("FAIL", judged(layout(360, 360, refl = 0.2)).status)
        val b = judged(layout(360, 360, badge = ""))
        assertEquals("FAIL", b.status)
        assertTrue(b.summary, b.summary.contains("badge"))
    }

    /** 2026-12-02 first report: Vaundy "Gift" was found on another song's article and still passed. */
    @Test fun namuwikiArticleMustBeTheSongs() {
        val web = "web search: 1리터분의 사랑을 담아\n1리터분의 사랑을 담아: 49 translated lines, 0 plain lines\n"
        assertEquals("1리터분의 사랑을 담아", SelfTest.namuArticle(web))
        assertFalse(SelfTest.titleMatches("1리터분의 사랑을 담아", listOf("Gift")))
        val direct = "Gift(Vaundy): not this song's article\nGift(노래): article found, 49 translated lines, 0 plain lines\n"
        assertEquals("Gift(노래)", SelfTest.namuArticle(direct))
        assertTrue(SelfTest.titleMatches("Gift(노래)", listOf("Gift")))
        assertTrue(SelfTest.titleMatches("イバラ", listOf("Ibara", "イバラ")))
        assertEquals(null, SelfTest.namuArticle("web search: no Namuwiki article\n"))
    }

    @Test fun reportListsEveryItem() {
        SelfTest.items.add(SelfTest.Item("web", "search: google").apply { status = "FAIL"; summary = "robot check"; detail.append("blocked: google robot check") })
        SelfTest.items.add(SelfTest.Item("spotify", "cache").apply { status = "INFO"; summary = "80% | from the cache" })
        val md = SelfTest.markdown()
        assertTrue(md, md.contains("| FAIL | web | search: google | robot check |"))
        assertTrue(md, md.contains("80% / from the cache"))
        assertTrue(md, md.contains("blocked: google robot check"))
        val j = SelfTest.json().getJSONArray("items")
        assertEquals(2, j.length())
        assertEquals("FAIL", j.getJSONObject(0).getString("status"))
    }

    @Test fun reportHoldsNoSecretsOrAccounts() {
        SelfTest.items.add(SelfTest.Item("spotify", "sign-in").apply {
            status = "PASS"; summary = "signed in as me@example.com"
            detail.append("Authorization: Bearer BQDabcdefghijklmnop\nclient 0123456789abcdef0123456789abcdef\nsp_dc=AQBsecretvalue12; github_pat_11ABCDEFG0123456789_abcdefghij\nspotify:user:someone123\nmedia-user-token cookie: true")
        })
        val md = SelfTest.markdown()
        val js = SelfTest.json().toString()
        for (bad in listOf("me@example.com", "BQDabcdefghijklmnop", "0123456789abcdef0123456789abcdef", "AQBsecretvalue12", "github_pat_11", "someone123")) {
            assertFalse(bad, md.contains(bad))
            assertFalse(bad, js.contains(bad))
        }
        assertTrue(md, md.contains("media-user-token cookie: true"))
        assertTrue(md, md.contains("| PASS | spotify | sign-in |"))
    }

    @Test fun scrubKeepsOrdinaryLines() {
        val line = "| WARN | lyrics | Musixmatch | 404 after 1200 ms, LRCLIB 23 lines |"
        assertEquals(line, SelfTest.scrub(line))
    }

    @Test fun testBuildsHaveNoRelay() {
        // the relay's address and key only come from CI; without them the token and zip paths remain
        assertFalse(SelfTest.hasRelay())
        assertFalse(SelfTest.canSend(RuntimeEnvironment.getApplication()))
    }

    @Test fun shareProviderServesTheReportZipOnly() {
        val c = RuntimeEnvironment.getApplication()
        val f = java.io.File(ShareProvider.dir(c), "siren_selftest.zip").apply { writeText("x") }
        assertEquals(f.canonicalFile, ShareProvider.fileFor(c, ShareProvider.uriFor(c, "siren_selftest.zip"))?.canonicalFile)
        assertEquals("application/zip", ShareProvider().getType(ShareProvider.uriFor(c, "siren_selftest.zip")))
        assertEquals(null, ShareProvider.fileFor(c, Uri.parse("content://x/..%2Fprefs.xml")))
        assertFalse(SelfTest.hasToken(c))
    }
}
