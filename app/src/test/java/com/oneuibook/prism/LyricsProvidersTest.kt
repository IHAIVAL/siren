package com.oneuibook.prism

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The lyrics provider table ([LyricsProviders], 2026-12-02): the built-in order the user set, names that go with their
 * ids, the synced group, and which providers are on by default. Until then these were arrays and sets kept in step by
 * hand, and a reorder once left sources with the wrong names.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsProvidersTest {
    private lateinit var ctx: Context
    private val savedAppContext = Img.appContext

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
        clear()
    }

    @After fun tearDown() {
        clear()
        Img.appContext = savedAppContext
    }

    private fun clear() {
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.remove(Lyrics.PREF_NAMUWIKI)
        e.commit()
    }

    @Test fun theBuiltInOrderIsTheUsersOrder() {
        // (user 2026-12-02: NetEase first among the synced; the web search before Namuwiki; Bugs under both)
        assertEquals(
            listOf(Lyrics.SRC_NETEASE, Lyrics.SRC_LRCLIB, Lyrics.SRC_QQ, Lyrics.SRC_KUGOU,
                Lyrics.SRC_WEB, Lyrics.SRC_NAMU, Lyrics.SRC_BUGS, Lyrics.SRC_YOUTUBE, Lyrics.SRC_GENIUS),
            Lyrics.PROVIDER_IDS.toList())
        assertEquals("ids are unique", Lyrics.PROVIDER_IDS.size, Lyrics.PROVIDER_IDS.toSet().size)
    }

    @Test fun eachNameGoesWithItsId() {
        assertEquals(Lyrics.PROVIDER_IDS.size, Lyrics.PROVIDER_NAMES.size)
        for ((i, id) in Lyrics.PROVIDER_IDS.withIndex()) assertEquals(id, Lyrics.PROVIDER_NAMES[i], Lyrics.providerName(id))
        assertEquals("NetEase Cloud Music", Lyrics.providerName(Lyrics.SRC_NETEASE))
        assertEquals("웹 검색", Lyrics.providerName(Lyrics.SRC_WEB))
        assertEquals("나무위키", Lyrics.providerName(Lyrics.SRC_NAMU))
        assertEquals("벅스", Lyrics.providerName(Lyrics.SRC_BUGS))
        // (a source that is not a provider, a page or a pasted text, keeps its own id)
        assertEquals("some-page", Lyrics.providerName("some-page"))
        assertFalse(Lyrics.isProvider("some-page"))
        assertNull(LyricsProviders.of(null))
    }

    @Test fun onlyTheFourApisAreTheSyncedGroup() {
        val sync = Lyrics.PROVIDER_IDS.filter { Lyrics.isSyncSource(it) }
        assertEquals(listOf(Lyrics.SRC_NETEASE, Lyrics.SRC_LRCLIB, Lyrics.SRC_QQ, Lyrics.SRC_KUGOU), sync)
        val translating = Lyrics.PROVIDER_IDS.filter { LyricsProviders.isTranslating(it) }.toSet()
        assertEquals(setOf(Lyrics.SRC_NETEASE, Lyrics.SRC_LRCLIB, Lyrics.SRC_QQ, Lyrics.SRC_BUGS), translating)
    }

    @Test @Config(qualifiers = "ko") fun aKoreanAppHasEveryProviderOn() {
        for (id in Lyrics.PROVIDER_IDS) assertTrue(id, Lyrics.isProviderEnabled(ctx, id))
    }

    @Test @Config(qualifiers = "en") fun elsewhereTheWebSourcesAreOff() {
        val on = Lyrics.PROVIDER_IDS.filter { Lyrics.isProviderEnabled(ctx, it) }
        assertEquals(listOf(Lyrics.SRC_NETEASE, Lyrics.SRC_LRCLIB, Lyrics.SRC_QQ, Lyrics.SRC_KUGOU, Lyrics.SRC_BUGS), on)
        // (9.5.30's "Namuwiki first" still turns Namuwiki on, and only Namuwiki)
        MainActivity.prefs(ctx).edit().putBoolean(Lyrics.PREF_NAMUWIKI, true).commit()
        assertTrue(Lyrics.isProviderEnabled(ctx, Lyrics.SRC_NAMU))
        assertFalse(Lyrics.isProviderEnabled(ctx, Lyrics.SRC_WEB))
        assertFalse(Lyrics.isProviderEnabled(ctx, Lyrics.SRC_GENIUS))
    }

    @Test fun aSwitchTheUserSetWins() {
        MainActivity.prefs(ctx).edit().putBoolean(Lyrics.providerPrefKey(Lyrics.SRC_NETEASE), false).commit()
        assertFalse(Lyrics.isProviderEnabled(ctx, Lyrics.SRC_NETEASE))
    }

    @Test fun aProviderNotInTheTableIsAskedForNothing() {
        val t = Player.Track()
        t.id = "x"; t.name = "Song"; t.artist = "Artist"; t.album = ""; t.duration = 200_000
        assertNull(Lyrics.askProvider(t, Lyrics.SRC_NAMU, false))
        assertNull(Lyrics.askProvider(t, "some-page", false))
    }
}
