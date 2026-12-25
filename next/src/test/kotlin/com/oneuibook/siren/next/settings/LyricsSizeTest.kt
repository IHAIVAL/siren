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
        // (2.10.3, user 12-14 "요건 글자 너무 작네ㅡ 이것도 조절기능?": the phone-on-its-side line, as the cover screen's preview)
        assertEquals(26f, lp.sp(LyricsPrefs.Size.SIDE_PREVIEW))
        lp.setSp(LyricsPrefs.Size.SIDE_PREVIEW, 30f)
        assertEquals("its own setting", 30f, lp.sp(LyricsPrefs.Size.SIDE_PREVIEW))
        assertEquals(26f, lp.sp(LyricsPrefs.Size.COVER_PREVIEW))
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

    /** The lyrics are looked up again when [LyricsPrefs.version] goes up, and their size is no reason to (audit LYRICSUI-6). */
    @Test fun aNewSizeIsDrawnAndNothingIsLookedUp() {
        val lp = LyricsPrefs(prefs, { true })
        val was = lp.version.value
        val drawn = lp.sizes.value
        for (sp in 20..30) lp.setSp(LyricsPrefs.Size.COVER_PAGE, sp.toFloat())
        assertEquals(was, lp.version.value)
        assertEquals("each one drawn", drawn + 11, lp.sizes.value)
        lp.setKoTrans(false)
        assertEquals("what is shown is looked up again as before", was + 1, lp.version.value)
    }
}
