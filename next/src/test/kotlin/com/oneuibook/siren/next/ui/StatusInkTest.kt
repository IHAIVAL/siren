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

    @Test fun moreIsWhiteOverAClip() {
        assertEquals(1f, StatusInk.moreInk(dark = false, lyrics = false, overClip = false), 0f)
        assertEquals(0f, StatusInk.moreInk(dark = false, lyrics = false, overClip = true), 0f)
        assertEquals(0f, StatusInk.moreInk(dark = false, lyrics = true, overClip = false), 0f)
        assertEquals(0f, StatusInk.moreInk(dark = true, lyrics = false, overClip = false), 0f)
    }
}
