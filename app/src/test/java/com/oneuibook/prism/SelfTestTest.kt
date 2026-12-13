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

    // ------------------------------------------------------------------ the checks for the person's usual complaints (2026-12-02)

    @Test fun translationMixedIntoJapaneseOriginalIsCaught() {
        val ja = listOf("夜に駆ける", "沈むように溶けてゆくように", "二人だけの空が広がる夜に", "さよならだけだった", "その一言で全てが分かった")
        val ko = listOf("밤을 달리다", "가라앉듯이 녹아가듯이", "둘만의 하늘이 펼쳐진 밤에")
        assertEquals(3 to 8, SelfTest.mixedLines(ja + ko))
        // a Korean song is never "mixed"
        assertEquals(0, SelfTest.mixedLines(ko + listOf("Love you", "밤편지")).first)
        assertEquals(0, SelfTest.mixedLines(ja).first)
    }

    private fun rows(f: (Int, Int) -> Int) = Array(16) { y -> IntArray(60) { x -> f(x, y) } }

    @Test fun mirrorSeamLineAndGapAreSeen() {
        // a textured cover whose mirror (rows 8..) repeats it darker with a smooth blend: no line
        val smooth = rows { x, y -> val base = (x * 37 % 200) + 20; if (y < 8) base else (base * (1.0 - (y - 7) * 0.04)).toInt() }
        val a = SelfTest.seamScore(smooth, 8, false)
        assertFalse(a.toString(), a.getBoolean("line"))
        assertEquals(0, a.getInt("gapRows"))
        // the mirror starts at half the brightness at once: a hard line
        val hard = rows { x, y -> val base = (x * 37 % 200) + 20; if (y < 8) base else base / 2 }
        assertTrue(SelfTest.seamScore(hard, 8, false).toString(), SelfTest.seamScore(hard, 8, false).getBoolean("line"))
        // a flat band of 3 rows between the cover and its mirror
        val gap = rows { x, y -> val base = (x * 37 % 200) + 20; if (y < 8) base else if (y < 11) 30 else base / 2 }
        assertEquals(3, SelfTest.seamScore(gap, 8, false).getInt("gapRows"))
        // no mirror at all (flat background beside the cover) is not a seam
        val none = rows { x, y -> if (y < 8) (x * 37 % 200) + 20 else 12 }
        val n = SelfTest.seamScore(none, 8, false)
        assertFalse(n.getBoolean("mirror"))
        assertFalse(n.getBoolean("line"))
    }

    @Test fun webPagesCountsPagesWithLyrics() {
        val rep = "■ search: google\n  title: A → B (x)\n■ pages the lyrics search reads: 3\n  https://a → 0 lines with a translation\n" +
            "  https://b → 24 lines with a translation (blog)\n  https://c → HTTP 403\nsearch log"
        assertEquals(3 to 1, SelfTest.webPages(rep))
        assertEquals(0 to 0, SelfTest.webPages("■ pages the lyrics search reads: no search answered"))
    }

    private fun dock(pillL: Int, pillR: Int, areaR: Int = 400, circle: List<Int>? = null) = JSONObject().put("density", 1.0)
        .put("pill", JSONArray(listOf(pillL, 800, pillR, 860))).put("circle", JSONArray(circle ?: emptyList<Int>()))
        .put("mini", JSONArray()).put("area", JSONArray(listOf(0, areaR)))

    @Test fun bottomBarRules() {
        val still = List(10) { dock(100, 300) }
        assertEquals("PASS", SelfTest.Item("t", "b").also { SelfTest.judgeDock(it, dock(100, 300), dock(100, 300), still, true) }.status)
        // moved when the split opened
        val moved = SelfTest.Item("t", "b").also { SelfTest.judgeDock(it, dock(100, 300), dock(60, 260), still, true) }
        assertEquals("WARN", moved.status)
        assertTrue(moved.summary, moved.summary.contains("tab bar moved 40dp"))
        // off centre in its area
        val off = SelfTest.Item("t", "b").also { SelfTest.judgeDock(it, dock(20, 220), dock(20, 220), still, false) }
        assertTrue(off.summary, off.summary.contains("off centre by 80dp to the left"))
        // a jump in one frame
        val jump = List(5) { dock(100, 300) } + List(5) { dock(10, 210) }
        val j = SelfTest.Item("t", "b").also { SelfTest.judgeDock(it, dock(100, 300), dock(100, 300), jump, false) }
        assertTrue(j.summary, j.summary.contains("jumped 90dp in one frame"))
    }

    @Test fun plateauShiftedFromTheCoverFails() {
        val o = layout(360, 360).put("plateau", JSONArray(listOf(20, 360, 380, 480)))
        val it = judged(o)
        assertEquals("FAIL", it.status)
        assertTrue(it.summary, it.summary.contains("20dp to the right"))
    }
}
