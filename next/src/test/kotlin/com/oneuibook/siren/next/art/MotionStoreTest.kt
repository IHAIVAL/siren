package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

/**
 * 2.5.2 M1–M5 (user 12-12 "ㅇㅇ 다 추가해"): Apple Music's moving covers kept per album, Canvas first (a Spotify song only
 * once Canvas has said none), none and faults written down apart, the setting obeyed. (The Apple Music songs these
 * tests played went with Apple Music playback, 12-12: [nc] is a Spotify song whose Canvas said none.)
 */
@RunWith(RobolectricTestRunner::class)
class MotionStoreTest {
    private class Rig(val data: File = Files.createTempDirectory("motion_data").toFile()) {
        val dir: File = Files.createTempDirectory("motion").toFile()
        var now = 1_000_000_000L
        var asking = true
        var first = false
        val canvas = HashMap<TrackId, Boolean?>()
        val albumsAsked = ArrayList<String>()
        val squaresAsked = ArrayList<String>()
        val fetched = ArrayList<String>()
        var album: (Track) -> MotionStore.Look = { MotionStore.Look("1649434996") }
        var square: (String) -> MotionStore.Look = { MotionStore.Look("https://mvod.itunes.apple.com/a/P.m3u8") }
        var fetchResult = CanvasStore.Fetched.OK
        val store = MotionStore(dir, { it.run() },
            albumOf = { t -> albumsAsked += t.id.value; album(t) },
            squareOf = { a -> squaresAsked += a; square(a) },
            fileOf = { _ -> AppleMotion.OneFile("https://mvod.itunes.apple.com/a/clip.mp4", 1080, 1080) to "" },
            asking = { asking },
            canvasSaid = { canvas[it] ?: if (it.local.startsWith(NO_CANVAS)) false else null },
            first = { first },
            fetch = { u, f, _ -> fetched += u; if (fetchResult == CanvasStore.Fetched.OK) f.writeBytes(ByteArray(100)); fetchResult },
            strip = { s, d -> s.copyTo(d, true); intArrayOf(1080, 1080) },
            firstPicture = { _, d -> d.writeBytes(byteArrayOf(1)); true },
            clock = { now }, recordFile = File(data, MotionStore.RECORD))
    }

    private fun sp(x: String) = Track(TrackId.of(Source.SPOTIFY, x), "t", "Taylor Swift", "Midnights")
    /** A Spotify song whose Canvas said none (the [Rig] answers so for this id). */
    private fun nc(x: String) = sp(NO_CANVAS + x)
    private fun state(vararg t: Track) = PlayerState(track = t[0], upNext = t.drop(1))

    @Test fun aSongWithNoCanvasGetsItsAlbumsCoverOnTheCover() {
        val r = Rig()
        r.store.follow(state(nc("111")))
        val c = r.store.ready.value[nc("111").id]!!
        assertTrue(c.onCover)
        assertEquals(1080, c.w); assertEquals(1080, c.h)
        assertEquals("1649434996.mp4", c.file.name)
        assertTrue(File(r.dir, "1649434996.jpg").isFile)
    }

    @Test fun canvasFirst() {
        val r = Rig()
        val s = sp("4uLU6hMCjMI75M1A2tKUQC")
        // (Canvas has not answered yet, or has a clip: Apple is not asked)
        r.store.follow(state(s))
        r.canvas[s.id] = true
        r.store.follow(state(s))
        assertTrue(r.albumsAsked.isEmpty())
        assertNull(r.store.ready.value[s.id])
        // (Canvas said none: Apple's cover)
        r.canvas[s.id] = false
        r.store.follow(state(s))
        assertEquals(listOf(s.id.value), r.albumsAsked)
        assertTrue(r.store.ready.value[s.id]!!.onCover)
    }

    /** b83 item 4: Settings > 디버그 "Canvas 대신 움직이는 커버 우선" asks without waiting for Canvas, a clip or not. */
    @Test fun theDebugSwitchAsksOverCanvas() {
        val r = Rig()
        r.first = true
        val s = sp("4uLU6hMCjMI75M1A2tKUQC")
        r.canvas[s.id] = true
        r.store.follow(state(s))
        assertEquals(listOf(s.id.value), r.albumsAsked)
        assertTrue(r.store.ready.value[s.id]!!.onCover)
    }

    @Test fun oneAlbumOneFile() {
        val r = Rig()
        r.store.follow(state(nc("1"), nc("2"), nc("3")))
        assertEquals(1, r.fetched.size)
        assertEquals(1, r.squaresAsked.size)
        assertEquals(3, r.store.ready.value.size)
        // (a new run: known from the record and the disk, nothing asked)
        val r2 = Rig(r.data)
        File(r.dir, "1649434996.mp4").copyTo(File(r2.dir, "1649434996.mp4"))
        r2.album = { error("asked") }
        r2.store.follow(state(nc("2")))
        assertTrue(r2.fetched.isEmpty())
        assertTrue(r2.store.ready.value[nc("2").id]!!.onCover)
    }

    /** b92 ("움직이는 커버 아직도 안오는듯"): a "none" the first album search wrote down is asked again once, by today's search. */
    @Test fun aNoneFromTheOldSearchIsAskedAgainOnce() {
        val r = Rig()
        File(r.data, MotionStore.RECORD).also { it.parentFile?.mkdirs() }.writeText("""{"s":{"page:spotify:album:M":{"a":"","t":${r.now}}},"a":{}}""")
        var asked = 0
        val found = r.store.appleAlbum("page:spotify:album:M") { asked++; MotionStore.Look(null, "no album") }
        assertEquals(null, found.value); assertEquals(1, asked)
        // (written down again by today's search: not asked again within the week)
        r.store.appleAlbum("page:spotify:album:M") { asked++; MotionStore.Look("9") }
        assertEquals(1, asked)
    }

    /** b97: a YouTube Music song with its album's name gets the moving cover after Canvas's none; without the name, not looked up. */
    @Test fun aYouTubeMusicSongIsLookedUpToo() {
        val r = Rig()
        val y = Track(TrackId.of(Source.YTM, NO_CANVAS + "y"), "Anti-Hero", "Taylor Swift", "Midnights")
        r.store.follow(state(y))
        assertEquals(listOf(y.id.value), r.albumsAsked)
        assertTrue(r.store.ready.value[y.id] != null)
        val bare = Rig()
        bare.store.follow(state(y.copy(id = TrackId.of(Source.YTM, NO_CANVAS + "v"), album = "")))
        assertTrue(bare.albumsAsked.isEmpty())
    }

    @Test fun anAlbumsNoneFromBeforeTheWebTokenIsAskedAgainOnce() {
        // (b97: an album written down as none by the public page alone, v 2, is asked again with the catalog once)
        val r = Rig()
        File(r.data, MotionStore.RECORD).also { it.parentFile?.mkdirs() }.writeText(
            """{"s":{"${nc("1").id.value}":{"a":"77","t":${r.now},"v":2}},"a":{"77":{"c":false,"t":${r.now},"n":"none on the page","v":2}}}""")
        r.square = { MotionStore.Look(null, "web: no editorialVideo; page: none on the page") }
        r.store.follow(state(nc("1")))
        assertEquals(listOf("77"), r.squaresAsked)
        // (written down again now: not asked again within the week)
        r.store.follow(state(nc("1")))
        assertEquals(listOf("77"), r.squaresAsked)
    }

    @Test fun noneIsWrittenDownAFaultIsAskedAgain() {
        val r = Rig()
        r.square = { MotionStore.Look(null, "none on the page") }
        r.store.follow(state(nc("1")))
        r.store.follow(state(nc("1")))
        assertEquals(1, r.squaresAsked.size)
        assertEquals(0 to 0, r.store.counts().let { it.first to 0 })
        assertEquals(1, r.store.counts().second)
        // (a fault: asked again after a while, never written down)
        val f = Rig()
        f.album = { MotionStore.Look(null, "search no answer", retry = true) }
        f.store.follow(state(nc("1")))
        f.store.follow(state(nc("1")))
        assertEquals(1, f.albumsAsked.size)
        f.now += MotionStore.RETRY_MS + 1
        f.store.follow(state(nc("1")))
        assertEquals(2, f.albumsAsked.size)
        // (a failed download is not "none")
        val d = Rig()
        d.fetchResult = CanvasStore.Fetched.FAILED
        d.store.follow(state(nc("1")))
        assertEquals(0, d.store.counts().second)
    }

    @Test fun theSettingAndWifiRuleIt() {
        val r = Rig()
        r.asking = false
        r.store.follow(state(nc("1")))
        assertTrue(r.albumsAsked.isEmpty())
        assertFalse(r.store.ready.value.containsKey(nc("1").id))
    }

    @Test fun otherSourcesAreLeftOut() {
        val r = Rig()
        r.store.follow(state(Track(TrackId.of(Source.LOCAL, "5"), "t", "a", "b")))
        assertTrue(r.albumsAsked.isEmpty())
    }

    /** b83 item 7: an album page gets the same kept file as its songs, looked up once, under the same settings. */
    @Test fun anAlbumPageSharesItsSongsFile() {
        val r = Rig()
        r.store.follow(state(nc("111")))
        val key = MotionStore.pageKey("spotify:album:5")
        var found = 0
        r.store.followPage(key) { found++; MotionStore.Look("1649434996") }
        val c = r.store.pages.value[key]!!
        assertEquals("1649434996.mp4", c.file.name)
        assertEquals(1, r.fetched.size)
        // (written down: a page opened again is not looked up again)
        r.store.followPage(key) { found++; MotionStore.Look("1649434996") }
        assertEquals(1, found)
    }

    @Test fun anAlbumPageWithNoMatchIsWrittenDownAndTheSettingRulesIt() {
        val r = Rig()
        val key = MotionStore.pageKey("spotify:album:6")
        var asked = 0
        r.store.followPage(key) { asked++; MotionStore.Look(null, "no album with the same artist and name") }
        r.store.followPage(key) { asked++; MotionStore.Look(null) }
        assertEquals(1, asked)
        assertNull(r.store.pages.value[key])
        val off = Rig()
        off.asking = false
        off.store.followPage(key) { asked++; MotionStore.Look("1") }
        assertEquals(1, asked)
        // (a fault is asked again only after a while)
        val f = Rig()
        var tries = 0
        f.store.followPage(key) { tries++; MotionStore.Look(null, "no answer", retry = true) }
        f.store.followPage(key) { tries++; MotionStore.Look(null, "no answer", retry = true) }
        assertEquals(1, tries)
        f.now += MotionStore.RETRY_MS + 1
        f.store.followPage(key) { tries++; MotionStore.Look("1649434996") }
        assertEquals(2, tries)
        assertTrue(f.store.pages.value[key]!!.onCover)
    }

    private companion object {
        const val NO_CANVAS = "nocanvas"
    }
}
