package com.oneuibook.siren.next.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 2.0.1 b69 item 4 S1–S4 ("캔버스 켜지면 상단바 안보일때 있네"): who says how the status bar's icons are drawn. */
class StatusInkTest {
    @After fun clear() { StatusInk.theme = null; StatusInk.page = null; StatusInk.player = null }

    @Test fun playerOverAClipOrTheLyricsSaysLightIcons() {
        assertEquals("a clip under the bar", false, StatusInk.playerSays(fullTop = true, clipUnderBar = true, lyrics = false))
        assertEquals("the lyrics page", false, StatusInk.playerSays(fullTop = true, clipUnderBar = false, lyrics = true))
        assertNull("the cover's own stage: the theme", StatusInk.playerSays(fullTop = true, clipUnderBar = false, lyrics = false))
        assertNull("beside the pages the bar is over both", StatusInk.playerSays(fullTop = false, clipUnderBar = true, lyrics = true))
    }

    @Test fun playerOverPageOverTheme() {
        StatusInk.theme = true
        assertEquals(true, StatusInk.darkIcons())
        StatusInk.page = false
        assertEquals(false, StatusInk.darkIcons())
        StatusInk.player = true
        assertEquals(true, StatusInk.darkIcons())
        StatusInk.player = null
        assertEquals("the clip went: back to the page's say", false, StatusInk.darkIcons())
        StatusInk.page = null
        assertEquals("and to the theme's", true, StatusInk.darkIcons())
    }

    /** The screen to share with is over the player and the pages: the bar's icons are its own while it is up. */
    @Test fun aScreenOverEverythingWins() {
        StatusInk.player = false; StatusInk.page = false; StatusInk.theme = false
        StatusInk.over = true
        assertEquals(true, StatusInk.darkIcons())
        StatusInk.over = null
        assertEquals(false, StatusInk.darkIcons())
        StatusInk.player = null; StatusInk.page = null; StatusInk.theme = null
    }

    @Test fun moreIsWhiteOverAClip() {
        assertEquals(1f, StatusInk.moreInk(dark = false, lyrics = false, overClip = false), 0f)
        assertEquals(0f, StatusInk.moreInk(dark = false, lyrics = false, overClip = true), 0f)
        assertEquals(0f, StatusInk.moreInk(dark = false, lyrics = true, overClip = false), 0f)
        assertEquals(0f, StatusInk.moreInk(dark = true, lyrics = false, overClip = false), 0f)
    }

    /** 3.8.1 (user 12-22, split view: black icons on a deep purple player): what is behind them says, not the theme. */
    @Test fun whatIsBehindSays() {
        assertEquals(false, StatusInk.playerSays(fullTop = true, clipUnderBar = false, lyrics = false, light = false))
        assertEquals(true, StatusInk.playerSays(fullTop = true, clipUnderBar = false, lyrics = false, light = true))
        assertEquals("a light clip", true, StatusInk.playerSays(fullTop = true, clipUnderBar = true, lyrics = false, light = true))
        assertEquals("the lyrics page stays white", false, StatusInk.playerSays(fullTop = true, clipUnderBar = false, lyrics = true, light = true))
        assertEquals(0f, StatusInk.moreInk(dark = false, lyrics = false, overClip = false, light = false), 0f)
        assertEquals(1f, StatusInk.moreInk(dark = true, lyrics = false, overClip = true, light = true), 0f)
        assertEquals(0f, StatusInk.moreInk(dark = false, lyrics = true, overClip = false, light = true), 0f)
    }

    /** One colour for the whole bar: beside the pages the player says it, and the light pane under white icons is veiled. */
    @Test fun besideThePages() {
        fun says(light: Boolean?, pagesLight: Boolean) = StatusInk.playerSays(fullTop = false, clipUnderBar = false, lyrics = false, light = light, beside = true, pagesLight = pagesLight)
        assertEquals("dark player, light pages", false, says(false, true))
        assertEquals("both light", true, says(true, true))
        assertEquals("light player, dark pages", false, says(true, false))
        assertNull("not known yet: the theme", says(null, true))
        assertEquals(true, StatusInk.veil(beside = true, icons = false, paneLight = true))
        assertEquals(false, StatusInk.veil(beside = true, icons = true, paneLight = true))
        assertEquals(false, StatusInk.veil(beside = true, icons = false, paneLight = false))
        assertEquals("the whole window has its own veil", false, StatusInk.veil(beside = false, icons = false, paneLight = true))
    }
}
