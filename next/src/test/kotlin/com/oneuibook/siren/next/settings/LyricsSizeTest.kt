package com.oneuibook.siren.next.settings

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** 0.0.8 b49 feedback 3: lyric sizes are sp (same number, same size); a 0.0.8 percent carries over as the size it drew. */
@RunWith(RobolectricTestRunner::class)
class LyricsSizeTest {
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("lyr_size", Context.MODE_PRIVATE)
        .also { it.edit().clear().commit() }

    @Test fun defaultsAreWhatEachScreenShowed() {
        val lp = LyricsPrefs(prefs, { true })
        assertEquals(26f, lp.sp(LyricsPrefs.Size.COVER_PREVIEW))
        assertEquals(26f, lp.sp(LyricsPrefs.Size.COVER_PAGE))
        assertEquals(32f, lp.sp(LyricsPrefs.Size.MAIN_PREVIEW))
        assertEquals(28f, lp.sp(LyricsPrefs.Size.MAIN_PAGE))
    }

    @Test fun aSavedPercentBecomesTheSizeItDrew() {
        prefs.edit().putFloat("lyrics_scale_main_preview", 1.25f).putFloat("lyrics_scale", 0.9f).commit()
        val lp = LyricsPrefs(prefs, { true })
        assertEquals(40f, lp.sp(LyricsPrefs.Size.MAIN_PREVIEW))
        assertEquals("the one size before 0.0.8", 23f, lp.sp(LyricsPrefs.Size.COVER_PAGE))
        lp.setSp(LyricsPrefs.Size.COVER_PAGE, 30.4f)
        assertEquals(30f, lp.sp(LyricsPrefs.Size.COVER_PAGE))
        lp.setSp(LyricsPrefs.Size.COVER_PAGE, 99f)
        assertEquals(LyricsPrefs.SP_MAX, lp.sp(LyricsPrefs.Size.COVER_PAGE))
    }
}
