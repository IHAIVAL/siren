package com.oneuibook.prism

import android.content.Context
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * What came over from Prism 9.5 A1A1–A1A8 (user 2026-12-02 "나머지는 모두 적용"): lyrics written by hand, device product
 * names and icons, Spotify's recap playlists, repeat with the device named, the narrower cache clearing.
 * All lyrics are made-up lines; no network.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko")
class UpstreamA1Test {
    private lateinit var ctx: Context
    private val savedTransport = LyricsNet.transport
    private val savedAppContext = Img.appContext

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
        LyricsNet.transport = LyricsNet.Transport { _, _, _, _ -> null }
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.putBoolean(Lyrics.providerPrefKey(p), p == Lyrics.SRC_LRCLIB)
        e.commit()
    }

    @After fun tearDown() {
        LyricsNet.transport = savedTransport
        LyricsPin.clearAll(ctx)
        Lyrics.clearCache(ctx)
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
        Img.appContext = savedAppContext
    }

    private fun track(id: String, name: String, artist: String, durMs: Long): Player.Track {
        val t = Player.Track()
        t.id = id; t.name = name; t.artist = artist; t.album = ""; t.duration = durMs
        return t
    }

    private fun fetch(t: Player.Track): Lyrics.Result? {
        var got: Lyrics.Result? = null
        var done = false
        Lyrics.fetch(t) { r -> got = r; done = true }
        var i = 0
        while (!done && i++ < 500) { Thread.sleep(10); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        assertTrue("lookup finished", done)
        return got
    }

    // ---- 1. lyrics written by hand

    @Test fun editorTextReadsSyncedLinesTranslationsAndOffset() {
        val r = LyricsEdit.parse("[ti:Paper Moon]\n[offset:+500]\n[00:12.50] first line || 첫 줄\n\n[00:20.00][01:05.00] chorus\nnot timed")
        assertNotNull(r)
        r!!
        assertTrue(r.synced)
        assertEquals(listOf(12000L, 19500L, 64500L), r.lines.map { it.time })
        assertEquals("first line", r.lines[0].text)
        assertEquals("첫 줄", r.lines[0].trans)
        assertEquals("chorus", r.lines[2].text)
        assertNull(r.lines[1].trans)
    }

    @Test fun editorTextWithoutTagsIsPlainLyrics() {
        val r = LyricsEdit.parse("one\n\ntwo || 둘\n")!!
        assertFalse(r.synced)
        assertEquals(listOf("one", "two"), r.lines.map { it.text })
        assertEquals("둘", r.lines[1].trans)
        assertNull(LyricsEdit.parse("  \n [ar:Someone]\n"))
    }

    @Test fun lyricsBackToEditorTextAndAgain() {
        val r = LyricsEdit.parse("[00:01.00] a || 가\n[01:02.34] b")!!
        val text = LyricsEdit.toText(r)
        assertEquals("[00:01.00] a || 가\n[01:02.34] b", text)
        val again = LyricsEdit.parse(text)!!
        assertEquals(r.lines.map { it.time }, again.lines.map { it.time })
    }

    @Test fun savedLyricsWinOverEverySourceUntilDeleted() {
        val t = track("edit1", "Paper Moon", "Made Up Band", 180_000)
        assertTrue(LyricsEdit.save(ctx, t, "[00:05.00] my own line || 내 줄\n[00:10.00] second"))
        assertTrue(LyricsEdit.has(ctx, t))
        val r = fetch(t)
        assertNotNull(r)
        assertEquals("my own line", r!!.lines[0].text)
        assertEquals("내 줄", r.lines[0].trans)
        assertTrue(r.synced)
        assertEquals(ctx.getString(R.string.lyrics_local_label), LyricsPick.describe(ctx, t))
        LyricsPick.backToAutomatic(ctx, t)
        assertFalse(LyricsEdit.has(ctx, t))
        assertNull(fetch(t))
    }

    @Test fun nothingToSaveSavesNothing() {
        val t = track("edit2", "Paper Moon", "Made Up Band", 180_000)
        assertFalse(LyricsEdit.save(ctx, t, "   "))
        assertFalse(LyricsEdit.has(ctx, t))
    }

    // ---- 3. Connect device names and icons

    @Test fun modelCodesBecomeProductNames() {
        assertEquals("갤럭시 S26 울트라", DeviceNames.label(ctx, "SM-S948N"))
        assertEquals("갤럭시 Z 폴드6", DeviceNames.label(ctx, "Samsung SM-F956N"))
        assertEquals("Siren (갤럭시 탭 S10+)", DeviceNames.label(ctx, "Siren (SM-X826N)"))
        assertEquals("거실 스피커", DeviceNames.label(ctx, "거실 스피커"))
        assertEquals("", DeviceNames.label(ctx, null))
    }

    @Test fun devicesGetTheirKindsIcon() {
        assertEquals(Icons.DEVICE_PHONE, DeviceNames.icon("Smartphone", "SM-S948N"))
        assertEquals(Icons.DEVICE_FOLDABLE, DeviceNames.icon("Smartphone", "SM-F956N"))
        assertEquals(Icons.DEVICE_FOLDABLE, DeviceNames.icon("Smartphone", "Galaxy Z Fold6"))
        assertEquals(Icons.DEVICE_TABLET, DeviceNames.icon("Tablet", "SM-X826N"))
        assertEquals(Icons.DEVICE_PC, DeviceNames.icon("Computer", "DESKTOP-1"))
        assertEquals(Icons.DEVICE, DeviceNames.icon("Speaker", "Kitchen"))
        // Siren's own device says "Computer" (Web Playback SDK) but is a phone, foldable or tablet (user 2026-12-03)
        assertEquals(Icons.DEVICE_FOLDABLE, DeviceNames.icon("Computer", "Siren (승원의 Z Fold6)"))
        assertEquals(Icons.DEVICE_TABLET, DeviceNames.icon("Computer", "Siren (승원의 Tab S10+)"))
        assertEquals(Icons.DEVICE_TABLET, DeviceNames.icon("Computer", "Siren (SM-X826N)"))
        assertEquals(Icons.DEVICE_PHONE, DeviceNames.icon("Computer", "Siren (Galaxy S25)"))
        for (i in intArrayOf(Icons.DEVICE_PHONE, Icons.DEVICE_FOLDABLE, Icons.DEVICE_TABLET, Icons.DEVICE_PC)) {
            assertNotNull(Icons.IconView(ctx, i, 24f, 0xFF000000.toInt()))
        }
    }

    @Test fun sirensOwnConnectNameUsesTheProductName() {
        assertTrue(DeviceNames.isSirenConnectName("Siren (갤럭시 Z 폴드6)"))
        assertFalse(DeviceNames.isSirenConnectName("Sirens of the sea"))
    }

    // ---- 4. Recap: Spotify's own recap playlists

    @Test fun recapPicksSpotifysOwnRecapPlaylists() {
        fun pl(id: String, name: String, owner: String) = JSONObject().put("id", id).put("uri", "spotify:playlist:$id")
            .put("name", name).put("owner", JSONObject().put("id", owner)).put("images", JSONArray())
        val o = JSONObject().put("items", JSONArray()
            .put(pl("a", "Your Top Songs 2026", "spotify"))
            .put(pl("b", "On Repeat", "spotify"))
            .put(pl("c", "Your Top Songs 2026", "someone"))
            .put(pl("d", "Daily Mix 1", "spotify"))
            .put(pl("e", "My Spotify Wrapped", "spotify")))
        val got = Pages.RecapPage.spotifyRecapPlaylists(o).map { it.id }
        assertEquals(listOf("a", "b", "e"), got)
        assertTrue(Pages.RecapPage.spotifyRecapPlaylists(null).isEmpty())
    }

    // ---- 6. repeat names the device

    @Test fun repeatNamesTheDevicePlayingNow() {
        val saved = Player.deviceId
        try {
            Player.deviceId = "dev 1"
            assertEquals("/me/player/repeat?state=track&device_id=dev+1", Player.repeatPath("track").replace("%20", "+"))
            Player.deviceId = null
            assertEquals("/me/player/repeat?state=off", Player.repeatPath("off"))
        } finally { Player.deviceId = saved }
    }

    @Test fun connectListLeavesOutTheSpotifyAppOnPhonesAndTablets() {
        fun dev(name: String, type: String, active: Boolean = false) = JSONObject().put("id", name).put("name", name).put("type", type).put("is_active", active)
        val o = JSONObject().put("devices", JSONArray()
            .put(dev("Galaxy Z Fold6", "Smartphone"))
            .put(dev("Galaxy Tab S10+", "Tablet"))
            .put(dev("Siren (갤럭시 Z 폴드6)", "Computer"))
            .put(dev("Siren (갤럭시 탭 S10+)", "Smartphone"))
            .put(dev("DESKTOP-PC", "Computer"))
            .put(dev("Living room", "Speaker")))
        val names = Player.withoutSpotifyApps(o).getJSONArray("devices").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("name") } }
        assertEquals(listOf("Siren (갤럭시 Z 폴드6)", "Siren (갤럭시 탭 S10+)", "DESKTOP-PC", "Living room"), names)
        val playing = JSONObject().put("devices", JSONArray().put(dev("Galaxy Z Fold6", "Smartphone", true)))
        assertEquals("the one playing now stays", 1, Player.withoutSpotifyApps(playing).getJSONArray("devices").length())
    }
}
