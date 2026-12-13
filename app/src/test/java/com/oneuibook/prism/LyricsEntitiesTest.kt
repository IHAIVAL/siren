package com.oneuibook.prism

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** HTML entities in lyrics and translations come out as the characters (user 2026-12-01: "&lsquo;…&rsquo;" on screen). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsEntitiesTest {
    @Test fun namedQuotesAndPunctuationAreDecoded() {
        assertEquals("‘정말’ “밤”… a·b – —",
            Lyrics.decodeHtmlEntities("&lsquo;정말&rsquo; &ldquo;밤&rdquo;&hellip; a&middot;b &ndash; &mdash;"))
        assertEquals("Tom & Jerry's", Lyrics.decodeHtmlEntities("Tom &amp; Jerry&#39;s"))
    }
}
