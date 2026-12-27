package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.PlayerState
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

/** docs/CANVAS_PLAN.md V2: asking, keeping and forgetting the songs' clips (S1–S7), with a made-up Spotify and network. */
@RunWith(RobolectricTestRunner::class)
class CanvasStoreTest {
    private val a = "4uLU6hMCjMI75M1A2tKUQC"
    private val b = "0VjIjW4GlUZAMYd2vXMi3b"
    private val c = "7qiZfU4dY1lWllzX7mPBI3"
    private val clipUrl = "https://canvaz.scdn.co/upload/artist/x/video/abc.cnvs.mp4"

    private class Rig(val data: File = Files.createTempDirectory("canvas_data").toFile()) {
        val dir: File = Files.createTempDirectory("canvas").toFile()
        var now = 1_000_000_000L
        var mode = CanvasStore.Mode.WIFI
        var metered = false
        val asked = ArrayList<String>()
        val fetched = ArrayList<String>()
        var answers: (String) -> CanvasStore.Answer? = { null }
        var bytes = 1000
        var fetchResult = CanvasStore.Fetched.OK
        var stills = 0
        /** b68 B1: the verdict the band judge gives (null: could not read), and how often it was asked. */
        var verdict: ClipBands.Verdict? = ClipBands.Verdict(0, 0, 100, 32, 0, "none")
        var judged = 0
        val store = CanvasStore(dir, { it.run() }, { u -> asked += u; answers(u) }, { mode }, { metered },
            fetch = { u, f, _ -> fetched += u; if (fetchResult == CanvasStore.Fetched.OK) f.writeBytes(ByteArray(bytes)); fetchResult },
            strip = { s, d -> s.copyTo(d, true); intArrayOf(720, 1280) },
            judge = { judged++; verdict },
            firstPicture = { _, d -> stills++; d.writeBytes(byteArrayOf(1, 2, 3)); true }, clock = { now },
            likedDir = File(data, CanvasStore.LIKED_DIR), recordFile = File(data, CanvasStore.RECORD),
            spotifyOf = { t -> matches += t.id.value; ytm(t) })
        /** b97: a YouTube Music song's Spotify match ("" none, null not asked now), and the songs matched. */
        var ytm: (Track) -> String? = { null }
        val matches = ArrayList<String>()
    }

    private fun state(vararg ids: String) = PlayerState(track = Track(TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, ids[0]), "t", "a"),
        upNext = ids.drop(1).map { Track(TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, it), "t", "a") })

    private fun id(s: String) = TrackId("spotify:$s")

    /** b97 (user 12-12 "유튜브 뮤직모드에서 canvas 왜 안떠?"): a YouTube Music song shows its Spotify twin's Canvas. */
    @Test fun aYouTubeMusicSongGetsItsSpotifyTwinsClip() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.ytm = { a }
        val y = Track(TrackId.of(com.oneuibook.siren.next.state.Source.YTM, "dQw4w9WgXcQ"), "Love wins all", "IU", "Love wins all", 271_000)
        r.store.follow(PlayerState(track = y))
        assertEquals(listOf("spotify:track:$a"), r.asked)
        val clip = r.store.ready.value[y.id]!!
        assertEquals("$a.mp4", clip.file.name)
        assertEquals(true, r.store.saidFor(y.id))
        // (matched once a run; the Spotify song itself shows the same file, not asked again)
        r.store.follow(PlayerState(track = y))
        r.store.follow(state(a))
        assertEquals(1, r.matches.size); assertEquals(1, r.asked.size)
        assertEquals(clip.file, r.store.ready.value[id(a)]!!.file)
        // (no Spotify twin: none, so Apple's moving cover may come; not matched again this run)
        val n = Rig().also { it.ytm = { "" } }
        val z = y.copy(id = TrackId.of(com.oneuibook.siren.next.state.Source.YTM, "zzzzzzzzzzz"))
        n.store.follow(PlayerState(track = z)); n.store.follow(PlayerState(track = z))
        assertEquals(1, n.matches.size); assertTrue(n.asked.isEmpty())
        assertEquals(false, n.store.saidFor(z.id))
        // (the search failed: not known, asked again after a while)
        val f = Rig().also { it.ytm = { null } }
        f.store.follow(PlayerState(track = z)); f.store.follow(PlayerState(track = z))
        assertEquals(1, f.matches.size); assertNull(f.store.saidFor(z.id))
        f.now += CanvasStore.RETRY_MS + 1
        f.store.follow(PlayerState(track = z))
        assertEquals(2, f.matches.size)
    }

    /** docs/SHARE_CLIP_PLAN.md 2: one song's clip for sharing it, by the player's rules and without a trace in what the player shows. */
    @Test fun oneSongsClipAlone() {
        val r = Rig()
        fun t(x: String) = state(x).track!!
        r.answers = { u -> if (u.endsWith(b)) CanvasStore.Answer(null) else CanvasStore.Answer(clipUrl) }
        assertEquals("$a.mp4", r.store.once(t(a))!!.file.name)
        assertEquals("$a.mp4", r.store.once(t(a))!!.file.name)
        assertEquals("from its file the second time", 1, r.asked.size)
        assertTrue(r.store.ready.value.isEmpty())
        // none: written down as for the player
        assertNull(r.store.once(t(b))); assertNull(r.store.once(t(b)))
        assertEquals(2, r.asked.size)
        // on a metered network a new song is not asked for, a kept one is there; off: neither
        r.metered = true
        assertNull(r.store.once(t(c))); assertEquals("$a.mp4", r.store.once(t(a))!!.file.name)
        assertEquals(2, r.asked.size)
        r.mode = CanvasStore.Mode.OFF
        assertNull(r.store.once(t(a)))
        // a fault here does not keep the player from asking when the song comes
        r.mode = CanvasStore.Mode.WIFI; r.metered = false
        r.answers = { null }
        assertNull(r.store.once(t(c)))
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.follow(state(c))
        assertEquals(setOf(id(c)), r.store.ready.value.keys)
    }

    /** 3.16.0 (UNIFIED_GAPS_PLAN 1, item 7): a file shows its Spotify twin's Canvas once that twin is known; it is not looked for. */
    @Test fun aFileGetsItsKnownSpotifyTwinsClip() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        val file = Track(TrackId.of(com.oneuibook.siren.next.state.Source.LOCAL, "7"), "t", "a", "b", 200_000)
        r.store.follow(PlayerState(track = file))
        assertTrue("no twin known yet", r.asked.isEmpty())
        assertNull("which is not 'none'", r.store.saidFor(file.id))
        r.ytm = { a }
        r.now += CanvasStore.RETRY_MS + 1
        r.store.follow(PlayerState(track = file))
        assertEquals(listOf("spotify:track:$a"), r.asked)
        assertEquals("$a.mp4", r.store.ready.value[file.id]!!.file.name)
    }

    @Test fun clipIsKeptWithItsSizeAndNeverFetchedAgain() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.follow(state(a, b, c))
        // (the song and the next two, each asked once)
        assertEquals(listOf("spotify:track:$a", "spotify:track:$b", "spotify:track:$c"), r.asked)
        val clip = r.store.ready.value[id(a)]!!
        assertEquals(720, clip.w); assertEquals(1280, clip.h)
        assertEquals("$a.mp4", clip.file.name)
        // (a new run with the same data: known from the record at once, read from disk, not asked or fetched again)
        val r2 = Rig(r.data).also { it.answers = { error("asked") } }
        clip.file.copyTo(File(r2.dir, clip.file.name))
        r2.store.follow(state(a))
        assertTrue(r2.asked.isEmpty())
        assertEquals(1280, r2.store.ready.value[id(a)]!!.h)
    }

    /** b68 item 1 B1: a clip's bands are judged once at download, kept in the record, and judged once for an older clip. */
    @Test fun bandsAreJudgedOnceAndKept() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.verdict = ClipBands.Verdict(20, 20, 100, 32, 0, null)
        r.store.follow(state(a))
        assertEquals(1, r.judged)
        val clip = r.store.ready.value[id(a)]!!
        assertEquals(ClipBands.Cut(256, 256), clip.cut)
        assertEquals(1280 - 512, clip.picH)
        assertEquals(true, r.store.bands()[a]?.first)
        // (a new run: the record has them, nothing judged again)
        val r2 = Rig(r.data).also { it.answers = { error("asked") } }
        clip.file.copyTo(File(r2.dir, clip.file.name))
        r2.store.follow(state(a))
        assertEquals(0, r2.judged)
        assertEquals(ClipBands.Cut(256, 256), r2.store.ready.value[id(a)]!!.cut)
        // (a clip not judged, or judged unreadable: never cut)
        val r3 = Rig()
        r3.answers = { CanvasStore.Answer(clipUrl) }
        r3.verdict = null
        r3.store.follow(state(b))
        assertNull(r3.store.ready.value[id(b)]!!.cut)
        // (2.5.0 D2: unreadable is no verdict, listed apart and judged again on a later run)
        assertNull(r3.store.bands()[b])
        assertEquals(1, r3.store.unread()[b]?.first)
    }

    /**
     * 2.5.0 D2 (HERO: every clip written down as "none: no frames" and never looked at again): a clip whose frames could
     * not be read is not written down as judged; each new run tries again, up to READ_TRIES runs.
     */
    @Test fun aClipWithNoFrameReadIsJudgedAgainOnLaterRuns() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.verdict = ClipBands.Verdict(0, 0, 360, 0, 0, "no frames")
        r.store.follow(state(a))
        assertEquals(1, r.judged)
        assertNull(r.store.ready.value[id(a)]!!.cut)
        assertNull(r.store.bands()[a])
        // (the same run does not ask again)
        r.store.follow(state(a))
        assertEquals(1, r.judged)
        var data = r.data; var dir = r.dir
        for (run in 2..CanvasStore.READ_TRIES) {
            val n = Rig(data)
            File(dir, "$a.mp4").copyTo(File(n.dir, "$a.mp4"))
            n.verdict = ClipBands.Verdict(0, 0, 360, 0, 0, "no frames")
            n.store.follow(state(a))
            assertEquals("run $run tries again", 1, n.judged)
            data = n.data; dir = n.dir
        }
        // (past READ_TRIES: left unjudged, not tried again)
        val last = Rig(data)
        File(dir, "$a.mp4").copyTo(File(last.dir, "$a.mp4"))
        last.store.follow(state(a))
        assertEquals(0, last.judged)
        // (a run that reads it: banded and kept)
        val ok = Rig()
        ok.answers = { CanvasStore.Answer(clipUrl) }
        ok.verdict = ClipBands.Verdict(0, 0, 360, 0, 0, "no frames")
        ok.store.follow(state(b))
        val ok2 = Rig(ok.data)
        File(ok.dir, "$b.mp4").copyTo(File(ok2.dir, "$b.mp4"))
        ok2.verdict = ClipBands.Verdict(20, 20, 100, 32, 0, null)
        ok2.store.follow(state(b))
        assertEquals(ClipBands.Cut(256, 256), ok2.store.ready.value[id(b)]!!.cut)
        assertEquals(true, ok2.store.bands()[b]?.first)
    }

    @Test fun aClipKeptFromBeforeIsJudgedOnce() {
        val r = Rig()
        // (a record from 2.0.0: a clip, its size, no bands)
        File(r.data, CanvasStore.RECORD).apply { parentFile?.mkdirs() }
            .writeText("""{"$a":{"c":true,"w":720,"h":1280,"t":${r.now}}}""")
        File(r.dir, "$a.mp4").writeBytes(ByteArray(10))
        File(r.dir, "$a.jpg").writeBytes(ByteArray(10))
        r.verdict = ClipBands.Verdict(20, 20, 100, 32, 0, null)
        r.store.follow(state(a))
        assertEquals(1, r.judged)
        assertEquals(ClipBands.Cut(256, 256), r.store.ready.value[id(a)]!!.cut)
        r.store.follow(state(a))
        assertEquals("once", 1, r.judged)
        assertTrue(r.asked.isEmpty())
    }

    /** 2.0.3 C2: a clip judged under the 2 % rule ("not symmetric") is judged once again under the rules in force. */
    @Test fun aClipJudgedUnderOlderRulesIsJudgedOnceAgain() {
        val r = Rig()
        File(r.data, CanvasStore.RECORD).apply { parentFile?.mkdirs() }
            .writeText("""{"$a":{"c":true,"w":720,"h":1280,"t":${r.now},"bt":0,"bb":0,"bn":"none: not symmetric"}}""")
        File(r.dir, "$a.mp4").writeBytes(ByteArray(10))
        File(r.dir, "$a.jpg").writeBytes(ByteArray(10))
        r.verdict = ClipBands.Verdict(26, 18, 100, 32, 0, null)
        r.store.follow(state(a))
        assertEquals(1, r.judged)
        assertEquals(ClipBands.Cut(26 * 1280 / 100, 18 * 1280 / 100), r.store.ready.value[id(a)]!!.cut)
        r.store.follow(state(a))
        assertEquals("once", 1, r.judged)
        // (a new run: written down under the new rules, not judged again)
        val r2 = Rig(r.data)
        File(r.dir, "$a.mp4").copyTo(File(r2.dir, "$a.mp4"))
        r2.store.follow(state(a))
        assertEquals(0, r2.judged)
        assertEquals(ClipBands.Cut(332, 230), r2.store.ready.value[id(a)]!!.cut)
    }

    @Test fun otherHostsAreRefused() {
        assertTrue(CanvasStore.allowed(clipUrl))
        for (u in listOf("http://canvaz.scdn.co/x.mp4", "https://evil.example/x.mp4", "https://canvaz.scdn.co.evil.example/x.mp4",
                "https://canvaz.scdn.co:8443/x.mp4", "https://x.canvaz.scdn.co/x.mp4", "file:///sdcard/x.mp4"))
            assertFalse(u, CanvasStore.allowed(u))
        val r = Rig()
        r.answers = { CanvasStore.Answer("https://evil.example/upload/x.mp4") }
        r.store.follow(state(a))
        assertTrue(r.fetched.isEmpty())
        assertNull(r.store.ready.value[id(a)])
        assertEquals("host evil.example", r.store.lastSkip)
        r.now += CanvasStore.RETRY_MS + 1
        r.store.follow(state(a))
        // (0.0.14 b63 "캔버스는 전혀 안뜸": a host this app does not take is not "this song has none"; asked again later,
        // never fetched)
        assertEquals("not written down as none", 2, r.asked.size)
        assertTrue(r.fetched.isEmpty())
    }

    @Test fun tooBigIsNone() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.fetchResult = CanvasStore.Fetched.TOO_BIG
        r.store.follow(state(a))
        assertNull(r.store.ready.value[id(a)])
        assertFalse(File(r.dir, "$a.part").exists())
        r.now += CanvasStore.RETRY_MS + 1
        r.store.follow(state(a))
        assertEquals("written down as none", 1, r.asked.size)
    }

    /** 0.0.14 b63: an answer naming something that is no video this app takes is asked again; b63's "none"s are forgotten once. */
    @Test fun onlyAPlainNoneIsWrittenDownAndNonesCanBeForgotten() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(null, other = true) }
        r.store.follow(state(a))
        r.now += CanvasStore.RETRY_MS + 1
        r.store.follow(state(a))
        assertEquals("asked again", 2, r.asked.size)
        r.answers = { CanvasStore.Answer(null) }
        r.store.follow(state(b))
        assertEquals(0 to 1, r.store.counts())
        r.store.forgetNone()
        assertEquals(0 to 0, r.store.counts())
        r.now += CanvasStore.RETRY_MS + 1
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.follow(state(b))
        assertTrue(r.store.ready.value[id(b)] != null)
    }

    @Test fun noneIsRememberedForSevenDays() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(null) }
        r.store.follow(state(a))
        assertEquals(1, r.asked.size)
        // (asked again in the same run after the retry time: still the file says none)
        r.now += CanvasStore.RETRY_MS + 1
        r.store.follow(state(a))
        assertEquals(1, r.asked.size)
        r.now += CanvasStore.NONE_MS
        r.store.follow(state(a))
        assertEquals(2, r.asked.size)
    }

    @Test fun noAnswerIsAskedAgainLaterNotWrittenDown() {
        val r = Rig()
        r.answers = { null }
        r.store.follow(state(a))
        r.store.follow(state(a))
        assertEquals(1, r.asked.size)
        r.now += CanvasStore.RETRY_MS + 1
        r.store.follow(state(a))
        assertEquals(2, r.asked.size)
    }

    @Test fun meteredWithWifiOnlyAsksNothingButKeptClipsPlay() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.follow(state(a))
        r.metered = true
        r.store.follow(state(b, a))
        assertEquals(listOf("spotify:track:$a"), r.asked)
        assertTrue(r.store.ready.value[id(a)] != null)
        // ("항상": asked on a metered network too; "끔": nothing at all)
        r.mode = CanvasStore.Mode.ALWAYS
        r.now += CanvasStore.RETRY_MS + 1
        r.store.follow(state(b))
        assertEquals(2, r.asked.size)
        r.mode = CanvasStore.Mode.OFF
        r.store.follow(state(c))
        assertEquals(2, r.asked.size)
    }

    @Test fun oldestClipsGoPastTheLimit() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.bytes = (CanvasStore.MAX_TOTAL / 2 - 10).toInt()
        r.store.follow(state(a)); r.now += 1000
        r.store.follow(state(b)); r.now += 1000
        r.store.follow(state(c))
        val left = r.dir.listFiles { x -> x.name.endsWith(".mp4") }!!.map { it.name.substringBefore('.') }.toSet()
        assertEquals(setOf(b, c), left)
        assertTrue(r.store.bytes() <= CanvasStore.MAX_TOTAL)
        r.store.clear()
        assertEquals(0L, r.store.bytes())
        assertTrue(r.store.ready.value.isEmpty())
    }

    /** b67 N2/N3: a clip gets its first picture as a still beside it, made once, gone with the clip. */
    @Test fun aClipHasItsStillMadeOnceAndGoneWithIt() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.follow(state(a))
        val clip = r.store.ready.value[id(a)]!!
        assertEquals("$a.jpg", clip.still?.name)
        assertEquals(1, r.stills)
        r.store.follow(state(a))
        assertEquals("not made again", 1, r.stills)
        // (a clip kept from before stills: its still made on the next follow)
        clip.still!!.delete()
        val r2 = Rig(r.data).also { it.answers = { error("asked") } }
        clip.file.copyTo(File(r2.dir, clip.file.name))
        r2.store.follow(state(a))
        assertEquals("$a.jpg", r2.store.ready.value[id(a)]!!.still?.name)
        // (the cache past its limit: the still goes with its clip)
        File(r2.dir, "$a.mp4").setLastModified(1L)
        r2.bytes = (CanvasStore.MAX_TOTAL / 2 - 10).toInt()
        r2.answers = { CanvasStore.Answer(clipUrl) }
        r2.now += 1000; r2.store.follow(state(b)); r2.now += 1000; r2.store.follow(state(c))
        assertTrue(File(r2.dir, "$a.jpg").exists().not())
        assertTrue(File(r2.dir, "$c.jpg").exists())
    }

    @Test fun onlySpotifySongs() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.follow(PlayerState(track = Track(TrackId("local:content://media/1"), "t", "a"), upNext = listOf(Track(TrackId("ytm:123"), "t", "a"))))
        assertTrue(r.asked.isEmpty())
    }

    @Test fun coverPickedIsPerSong() {
        val r = Rig()
        r.store.showCover(id(a), true)
        assertTrue(id(a) in r.store.covers.value)
        assertFalse(id(b) in r.store.covers.value)
        r.store.showCover(id(a), false)
        assertTrue(r.store.covers.value.isEmpty())
    }

    // ---------------------------------------------------------------- V2b: liked songs' clips as data (10)

    @Test fun likedFolderIsReadFirstAndKeptOnClear() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        assertTrue(r.store.ahead(a))
        val liked = File(r.data, CanvasStore.LIKED_DIR + "/$a.mp4")
        assertTrue(liked.isFile)
        assertEquals(1, r.asked.size)
        // (asked again: already there)
        assertTrue(r.store.ahead(a)); assertEquals(1, r.asked.size)
        // (playing it: from the data folder, nothing asked)
        r.store.follow(state(a))
        assertEquals(liked, r.store.ready.value[id(a)]!!.file)
        assertEquals(1, r.asked.size)
        // (the cache cleared in Settings: the liked clip and its line stay)
        r.store.clear()
        val r2 = Rig(r.data).also { it.answers = { error("asked") } }
        r2.store.follow(state(a))
        assertEquals(liked.path, r2.store.ready.value[id(a)]!!.file.path)
    }

    @Test fun aClipInTheCacheMovesToTheLikedFolder() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.follow(state(a))
        assertTrue(r.store.ahead(a))
        assertEquals(1, r.asked.size)
        assertFalse(File(r.dir, "$a.mp4").exists())
        assertTrue(File(r.data, CanvasStore.LIKED_DIR + "/$a.mp4").isFile)
    }

    @Test fun likedFolderStopsAtItsCap() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        val ld = File(r.data, CanvasStore.LIKED_DIR).apply { mkdirs() }
        java.io.RandomAccessFile(File(ld, "filler.mp4"), "rw").use { it.setLength(CanvasStore.LIKED_CAP) }
        assertTrue(r.store.aheadFull())
        assertFalse(r.store.ahead(b))
        assertTrue(r.asked.isEmpty())
    }

    @Test fun unlikingDropsTheFile() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(clipUrl) }
        r.store.ahead(a)
        r.store.dropAhead(a)
        assertFalse(File(r.data, CanvasStore.LIKED_DIR + "/$a.mp4").exists())
        assertEquals(0L, r.store.aheadBytes())
        // (no clip and no file: the record does not make one up)
        r.store.follow(state(a))
        assertEquals(2, r.asked.size)
    }

    /**
     * O4: the record keeps every song asked, clip or none and its size, across runs. (Its preview luminance, V8, went with
     * the per-clip ink: the preview is white with its shadow everywhere, user 12-07, b65 G3.)
     */
    @Test fun recordKeepsSizeAcrossRuns() {
        val r = Rig()
        r.answers = { u -> CanvasStore.Answer(if (u.endsWith(a)) clipUrl else null) }
        r.store.follow(state(a, b))
        val rec = CanvasRecord(File(r.data, CanvasStore.RECORD))
        // (b68 B1: the bands judged with it, none here)
        assertEquals(CanvasStore.Rec(true, 720, 1280, r.now, 0, 0, "none (32 frames)"), rec.get(a))
        assertEquals(false, rec.get(b)!!.has)
        val r2 = Rig(r.data).also { it.answers = { error("asked") } }
        File(r.dir, "$a.mp4").copyTo(File(r2.dir, "$a.mp4"))
        r2.store.follow(state(a, b))
        val c = r2.store.ready.value[id(a)]!!
        assertEquals(720, c.w); assertEquals(1280, c.h)
        assertTrue(r2.asked.isEmpty())
    }

    /** 2.5.2 M5: Canvas's word on a song, for Apple's moving covers (asked only after "none"). */
    @Test fun saidTellsClipNoneOrNotYet() {
        val r = Rig()
        assertNull(r.store.said(a))
        var asked = 0
        r.store.onAsked = { asked++ }
        r.answers = { u -> if (u.endsWith(a)) CanvasStore.Answer(clipUrl) else CanvasStore.Answer(null) }
        r.store.follow(state(a, b))
        assertEquals(true, r.store.said(a))
        assertEquals(false, r.store.said(b))
        assertEquals(1, asked)
        // (an old "none" is not a word any more: asked again first)
        r.now += CanvasStore.NONE_MS + 1
        assertNull(r.store.said(b))
    }

    /** The songs the self test may ask for again: only those with a clip, the newest first. */
    @Test fun theSongsWithAClipNewestFirst() {
        val r = Rig()
        r.answers = { CanvasStore.Answer(if (it.endsWith(b)) null else clipUrl) }
        for (k in listOf(a, b, c)) { r.now += 1000; r.store.follow(state(k)) }
        assertEquals(listOf(c, a), r.store.withClip(3))
        assertEquals(listOf(c), r.store.withClip(1))
    }
}
