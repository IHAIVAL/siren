package com.oneuibook.siren.next.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The in-app lyric browser's rule for links (old LyricsPick.inAppTarget): pages stay in it, nothing goes to another app. */
class LyricsBrowserTest {
    @Test
    fun onlyHttpsLoadsAndAnAppLinkOpensItsHttpsFallback() {
        assertEquals("https://namu.wiki/w/x", LyricsBrowser.inAppTarget("https://namu.wiki/w/x"))
        assertEquals("HTTPS://Example.com/a", LyricsBrowser.inAppTarget("HTTPS://Example.com/a"))
        assertNull(LyricsBrowser.inAppTarget("http://example.com/a"))
        assertNull(LyricsBrowser.inAppTarget("vnd.youtube://watch?v=abc"))
        assertNull(LyricsBrowser.inAppTarget("market://details?id=com.google.android.youtube"))
        assertNull(LyricsBrowser.inAppTarget("file:///data/data/x"))
        assertNull(LyricsBrowser.inAppTarget("javascript:alert(1)"))
        assertEquals("https://m.youtube.com/watch?v=abc", LyricsBrowser.inAppTarget(
            "intent://watch?v=abc#Intent;scheme=vnd.youtube;package=com.google.android.youtube;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3Dabc;end"))
        assertNull(LyricsBrowser.inAppTarget("intent://x#Intent;scheme=foo;S.browser_fallback_url=http%3A%2F%2Fexample.com;end"))
        assertNull(LyricsBrowser.inAppTarget("intent://x#Intent;scheme=foo;end"))
    }

    @Test
    fun theSearchIsForTheSongsWordsAndTheWordForLyrics() {
        assertEquals("https://www.google.com/search?q=Ado+%E3%81%84%E3%81%B0%E3%82%89+%EA%B0%80%EC%82%AC", LyricsBrowser.searchUrl(" Ado いばら ", "가사"))
    }
}
