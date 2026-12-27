package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.settings.Updater
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** N10: bottom-bar places, theme and accent, the updater's choice of release and its trust rules. */
@RunWith(RobolectricTestRunner::class)
class SettingsTest {
    @Test fun barPlacesAreAtMostFourKnownOnceAndNeverNone() {
        assertEquals(NavTabs.DEFAULT, NavTabs.parse(null))
        assertEquals(listOf("songs", "home", "source", "settings"), NavTabs.parse("songs,home,home,bogus,source,settings,library"))
        assertEquals(NavTabs.DEFAULT, NavTabs.parse(",bogus"))
    }

    @Test fun barEditsAreKeptAndResetGoesBack() {
        val f = Fixtures("nav")
        val n = f.model.nav
        n.add("songs")
        n.move(3, -1)
        assertEquals(listOf("home", "explore", "songs", "library"), n.places.value)
        n.add("settings")
        assertEquals("at most four", 4, n.places.value.size)
        n.setSearchLeft(true); n.setCollapses(false)
        val again = NavTabs(f.prefs)
        assertEquals(listOf("home", "explore", "songs", "library"), again.places.value)
        assertTrue(again.searchLeft.value); assertFalse(again.collapses.value)
        repeat(4) { again.remove(0) }
        assertEquals("the last place stays", 1, again.places.value.size)
        again.reset()
        assertEquals(NavTabs.DEFAULT, again.places.value)
        // (P3: the shared playlists are a place now; was "not there yet" until 0.0.9)
        assertTrue("the shared playlists are there now", "shared" in again.addable())
        assertEquals(Tab.SHARED, NavTabs.tabOf("shared"))
        assertTrue("the recap page is there now", "recap" in again.addable())
        again.add("recap"); assertEquals(Tab.RECAP, NavTabs.tabOf("recap"))
    }

    @Test fun sourceSwitchGoesToTheDeviceAndBackToTheLastStream() {
        val f = Fixtures("nav2")
        val m = f.model
        m.pickSource(Source.YTM)
        m.go(NavTabs.SOURCE)
        assertEquals(Source.LOCAL, m.source)
        m.go(NavTabs.SOURCE)
        assertEquals(Source.YTM, m.source)
        m.go(NavTabs.SONGS)
        assertEquals(Tab.SONGS, m.tab)
    }

    @Test fun themeAndAccentAreKept() {
        val f = Fixtures("look")
        val a = AppPrefs(f.prefs)
        assertTrue(a.dark(true)); assertFalse(a.dark(false))
        a.setTheme("dark"); a.setAccent("teal"); a.setRgb(0x123456)
        val b = AppPrefs(f.prefs)
        assertTrue(b.dark(false))
        assertEquals(0xFF0FB59D.toInt(), argb(b.accent(f.ctx, true)))
        assertEquals(0xFF123456.toInt(), argb(b.accent(f.ctx, true, "custom")))
        // (2.8.6, user 12-13 "앨범 컬러 … 배경이랑 조합이 안좋은게 있음": the cover's colour fitted to the theme, AccentFitTest;
        // was: the colour as it came)
        assertEquals("the cover's colour, when the theme can carry it", 0xFF387AFF.toInt(), argb(b.accent(f.ctx, true, "album", 0xFF387AFF.toInt())))
        assertEquals("a dark one made lighter for the dark theme", com.oneuibook.siren.next.settings.AccentFit.fit(0xFF112233.toInt(), true),
            argb(b.accent(f.ctx, true, "album", 0xFF112233.toInt())))
        assertTrue("and not left as it came", argb(b.accent(f.ctx, true, "album", 0xFF112233.toInt())) != 0xFF112233.toInt())
        assertEquals("the same one is fine on the light theme", 0xFF112233.toInt(), argb(b.accent(f.ctx, false, "album", 0xFF112233.toInt())))
        assertEquals("a colour the user typed is theirs", 0xFF123456.toInt(), argb(b.accent(f.ctx, false, "custom")))
        assertEquals("no cover yet", AppPrefs.ACCENT_DEFAULT, argb(b.accent(f.ctx, true, "album")))
        b.setAccent("nope"); assertEquals("teal", b.accentKey.value)
    }

    private fun argb(c: androidx.compose.ui.graphics.Color) = android.graphics.Color.argb(c.alpha, c.red, c.green, c.blue)

    @Test fun versionsCompareAsSemver() {
        assertTrue(Updater.newer("0.1.0", "0.0.9"))
        assertTrue(Updater.newer("0.1.0", "0.1.0-alpha.2"))
        assertTrue(Updater.newer("0.1.0-alpha.10", "0.1.0-alpha.9"))
        assertTrue(Updater.newer("0.1.0-beta", "0.1.0-alpha.9"))
        assertFalse(Updater.newer("0.1.0", "0.1.0"))
        assertFalse(Updater.newer("junk", "0.1.0"))
    }

    /** Dates since 12-27 (docs/VERSIONING.md): after every 3.x, by day, by the day's order, and over the new year with its zero. */
    @Test fun dateVersionsComeInOrder() {
        val all = listOf("3.15.0", "3.22.0", "26.1227.1", "26.1227.2", "26.1227.10", "26.1231.1", "27.0105.1", "27.0105.2", "27.1001.1", "28.0101.1")
        for ((i, a) in all.withIndex()) for ((k, b) in all.withIndex()) assertEquals("$a after $b", i > k, Updater.newer(a, b))
        val list = JSONArray(listOf("26.1231.1", "3.15.0", "27.0105.1").map { v -> JSONObject().put("tag_name", "next-v$v").put("assets", JSONArray()) })
        assertEquals("the zero is kept in the name", "27.0105.1", Updater.pick(list, "3.15.0")?.version)
        assertNull(Updater.pick(list, "27.0105.1"))
    }

    @Test fun onlySirenNextReleasesWithAnApkAreOffered() {
        fun rel(tag: String, apk: Boolean = true, draft: Boolean = false) = JSONObject().put("tag_name", tag).put("draft", draft).put("body", "notes $tag")
            .put("html_url", "https://github.com/IHAIVAL/siren/releases/tag/$tag")
            .put("assets", JSONArray().apply { if (apk) put(JSONObject().put("name", "siren-next.apk").put("browser_download_url", "https://github.com/IHAIVAL/siren/releases/download/$tag/siren-next.apk")) })
        val list = JSONArray().put(rel("v0.21.0")).put(rel("next-v0.2.0", draft = true)).put(rel("next-v0.1.1")).put(rel("next-v0.1.0"))
        val r = Updater.pick(list, "0.0.1")!!
        assertEquals("the old app's v0.21.0 and drafts are not for Siren Next", "0.1.1", r.version)
        assertTrue(Updater.trusted(r.apkUrl))
        assertNull(Updater.pick(list, "0.1.1"))
    }

    @Test fun downloadsOnlyFromThisProjectsReleases() {
        assertTrue(Updater.trusted("https://objects.githubusercontent.com/x"))
        assertFalse(Updater.trusted("http://github.com/IHAIVAL/siren/releases/download/a.apk"))
        assertFalse(Updater.trusted("https://github.com/someone/siren/releases/download/a.apk"))
        assertFalse(Updater.trusted("https://evil.example/IHAIVAL/siren/a.apk"))
    }

    @Test fun anOrderSavedBeforeTistoryGetsIt() {
        val f = Fixtures("lyr2")
        val l = com.oneuibook.siren.next.settings.LyricsPrefs(f.prefs) { true }
        f.prefs.edit().putString(com.oneuibook.siren.next.settings.LyricsPrefs.ORDER_FILL, "web,namu,bugs,youtube,genius").apply()
        // (user 12-20 "웹 출처에 벅스 지우라니까": changed on purpose, Bugs is gone from the built-in order and saved ones)
        assertEquals("0.0.7's built-in order becomes the new one", listOf("yure", "tistory", "namu", "web", "youtube", "genius"), l.order(false))
        f.prefs.edit().putString(com.oneuibook.siren.next.settings.LyricsPrefs.ORDER_FILL, "youtube,web,namu,genius").apply()
        assertEquals("a dragged order: Tistory just before the web, yure.me (12-07) on top", listOf("yure", "youtube", "tistory", "web", "namu", "genius"), l.order(false))
    }

    /** b105 (user 12-13 "가사 출처 다시 정리했을텐데 여기 안바뀜"): the web's pages are one turn since b84, so one row. */
    @Test fun theWebPagesAreOneRowInTheSettingsList() {
        val f = Fixtures("lyr4")
        val l = com.oneuibook.siren.next.settings.LyricsPrefs(f.prefs) { true }
        assertEquals("the row stands for exactly the pages Fill reads as one turn", com.oneuibook.siren.next.lyrics.WebTop.KINDS, com.oneuibook.siren.next.settings.LyricsPrefs.WEB_KINDS.toSet())
        assertEquals("the web on top, one row; no yure.me / Tistory / other blogs rows", listOf(com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW, "namu", "youtube", "genius"), l.rows(false))
        assertEquals("the synced group has no web row", l.order(true), l.rows(true))
        // a dragged order with the pages apart: the row stands where the first of them is
        f.prefs.edit().putString(com.oneuibook.siren.next.settings.LyricsPrefs.ORDER_FILL, "youtube,yure,namu,tistory,web,genius").apply()
        assertEquals(listOf("youtube", com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW, "namu", "genius"), l.rows(false))
        // dragging the row puts its pages there together, in their own order
        l.setRowOrder(false, listOf("namu", "youtube", com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW, "genius"))
        assertEquals(listOf("namu", "youtube", "yure", "tistory", "web", "genius"), l.order(false))
        assertEquals(listOf("namu", "youtube", com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW, "genius"), l.rows(false))
        // one switch for the three
        assertTrue(l.rowOn(com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW))
        l.setRow(com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW, false)
        assertFalse(l.rowOn(com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW))
        assertEquals("off: none of its pages asked", listOf("namu", "youtube", "genius"), l.asked(false))
        l.setRow(com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW, true)
        assertEquals(listOf("namu", "youtube", "yure", "tistory", "web", "genius"), l.asked(false))
        // a page switched off before (one of three) still shows the row on, and the row turns all three on or off
        l.set("tistory", false)
        assertTrue(l.rowOn(com.oneuibook.siren.next.settings.LyricsPrefs.WEB_ROW))
        l.setRow("genius", false)
        assertFalse("other rows keep their own switch", l.on("genius"))
    }

    @Test fun aSyncedOrderSavedBeforeAppleTtmlGetsItOnTop() {
        val f = Fixtures("lyr3")
        val l = com.oneuibook.siren.next.settings.LyricsPrefs(f.prefs) { false }
        f.prefs.edit().putString(com.oneuibook.siren.next.settings.LyricsPrefs.ORDER_SYNC, "lrclib,netease,qq,kugou").apply()
        assertEquals("12-12: upstream Prism's sources right after Apple's TTML", listOf("apple_ttml", "lyricsplus", "betterlyrics", "portato", "unison", "ytm_lyrics", "lrclib", "netease", "qq", "kugou"), l.order(true))
        assertTrue("on in any language", l.on("apple_ttml"))
        l.set("apple_ttml", false)
        assertFalse("its switch is its own", "apple_ttml" in l.asked(true))
    }

    /** User 12-24 "싱크가사 최우선이 애플이어야 하는데 자꾸 리릭플러스부터 잡냐". */
    @Test fun af0ASavedOrderGetsAppleOnTopOnce() {
        val f = Fixtures("lyr4")
        val l = com.oneuibook.siren.next.settings.LyricsPrefs(f.prefs) { false }
        f.prefs.edit().putString(com.oneuibook.siren.next.settings.LyricsPrefs.ORDER_SYNC, "lyricsplus,netease,apple_ttml,betterlyrics,portato,unison,ytm_lyrics,lrclib,qq,kugou").apply()
        assertEquals(listOf("apple_ttml", "lyricsplus", "netease"), l.order(true).take(3))
        // dragged down again by the user: it stays there
        l.setOrder(true, listOf("lyricsplus", "apple_ttml", "netease"))
        assertEquals(listOf("lyricsplus", "apple_ttml", "netease"), l.order(true).take(3))
        assertEquals("also at the next start", listOf("lyricsplus", "apple_ttml"), com.oneuibook.siren.next.settings.LyricsPrefs(f.prefs) { false }.order(true).take(2))
    }

    @Test fun lyricsProvidersKeepEachGroupsOrderAndSwitches() {
        val f = Fixtures("lyr")
        var ko = true
        val l = com.oneuibook.siren.next.settings.LyricsPrefs(f.prefs) { ko }
        // (0.0.17 T4: Apple Music's TTML first, on by default)
        assertEquals(listOf("apple_ttml", "lyricsplus", "betterlyrics", "portato", "unison", "ytm_lyrics", "netease", "lrclib", "qq", "kugou"), l.order(true))
        assertTrue(l.on("apple_ttml"))
        // (0.0.7 feedback 18: Tistory posts, Namuwiki, then the other blogs; was web, namu, bugs, youtube, genius; 12-07: yure.me first)
        // (user 12-20 "웹 출처에 벅스 지우라니까": no Bugs)
        assertEquals(listOf("yure", "tistory", "namu", "web", "youtube", "genius"), l.order(false))
        l.setOrder(false, listOf("genius", "web", "netease", "bogus", "bugs"))
        assertEquals("the group's own ids, the rest after", listOf("genius", "web", "yure", "tistory", "namu", "youtube"), l.order(false))
        assertEquals("the other group untouched", listOf("apple_ttml", "lyricsplus", "betterlyrics", "portato", "unison", "ytm_lyrics", "netease", "lrclib", "qq", "kugou"), l.order(true))
        assertTrue(l.on("namu"))
        ko = false
        assertFalse("Korean web sources: on by default only in a Korean app", l.on("namu"))
        l.set("genius", false)
        assertEquals(listOf("apple_ttml", "lyricsplus", "betterlyrics", "portato", "unison", "ytm_lyrics", "lrclib", "qq", "kugou", "netease").sorted(), l.asked(true).sorted())
        assertEquals(emptyList<String>(), l.asked(false))
        ko = true
        assertEquals("a switched-off one is not asked", listOf("web", "yure", "tistory", "namu", "youtube"), l.asked(false))
        val v = l.version.value
        l.setOnline(false)
        assertTrue(l.version.value > v)
        assertEquals("online off: nothing asked", emptyList<String>(), l.asked(true))
        val S = com.oneuibook.siren.next.settings.LyricsPrefs.Size.COVER_PAGE
        // (0.0.8 b49 feedback 3: sizes in sp, 1sp steps, 18–48; was 80–150 % in 5 % steps)
        l.setSp(S, 30.6f); assertEquals(31f, l.sp(S), 0.001f)
        l.setSp(S, 90f); assertEquals(48f, l.sp(S), 0.001f)
        // (0.0.7 feedback 13: four sizes, each its own)
        val mp = com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PREVIEW
        assertEquals(32f, l.sp(mp), 0.001f)
        l.setSp(mp, 29f)
        assertEquals(29f, l.sp(mp), 0.001f)
        assertEquals(48f, l.sp(S), 0.001f)
        assertEquals(com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PAGE, com.oneuibook.siren.next.settings.LyricsPrefs.Size.of(main = true, page = true))
        com.oneuibook.siren.next.settings.LyricsPrefs.let { P ->
            assertTrue(P.mainScreen(707f, 823f) && P.mainScreen(1400f, 876f))
            assertFalse(P.mainScreen(411f, 891f) || P.mainScreen(891f, 411f) || P.mainScreen(369f, 905f))
        }
    }
}
