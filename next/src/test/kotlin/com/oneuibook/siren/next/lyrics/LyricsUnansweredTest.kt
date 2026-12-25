package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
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
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The code audit's group 2 (user 12-25 "다음 수정도 하고"): a source that did not answer is no "none" (LYRICSUI-4), a
 * translation it may have is asked for again (LYRICSUI-5), and what was read off a lyric video is not thrown away
 * (LYRICSUI-1). The providers and the fill order are the app's own, over a made-up web.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsUnansweredTest {
    // (a song's video is asked for once while the app runs, and the tests share one run)
    private val t = Track(TrackId.of(Source.LOCAL, "un" + System.nanoTime()), "花占い", "Vaundy", durationMs = 207_000)
    private val other = Track(TrackId.of(Source.LOCAL, "8"), "Other", "Other", durationMs = 100_000)
    private val jp = listOf("君の声が聞こえる", "夜の空に星が降る", "遠い街の灯りを見て", "明日もきっと歌うから")
    private val ko = listOf("너의 목소리가 들려", "밤하늘에 별이 내려", "먼 도시의 불빛을 보며", "내일도 분명 노래할 테니")
    private val lrc = jp.mapIndexed { i, s -> "[00:%02d.00]%s".format(10 + i * 5, s) }.joinToString("\\n")
    private val dir: File = Files.createTempDirectory("lyr_unanswered").toFile()
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val aheadIo: ExecutorService = Executors.newSingleThreadExecutor()

    /** The made-up web: nobody answers while [down]; one whose address holds [silent] never does; LRCLIB has the song when [has]. */
    private var down = false
    private var silent = ""
    private var has = true
    @Volatile private var asked = 0
    private val web = LyricsHttp { url, _, _ ->
        asked++
        if (down || silent.isNotEmpty() && silent in url) throw java.io.IOException("no answer")
        if (has && "lrclib.net" in url && "search" !in url) """{"duration":207,"syncedLyrics":"$lrc","plainLyrics":""}""" else null
    }

    /** A page of Korean lines: it answers unless [blocked] or [down], and has them when [found]. */
    private var blocked = false
    private var found = false
    private var fills = 0
    private val page = object : FillSource {
        override val id = "namu"
        override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
            fills++
            if (blocked || down) { FillWhy.failed("bot check"); return null }
            if (!found || base == null) { FillWhy.none("no article"); return null }
            return base.copy(lines = base.lines.mapIndexed { i, l -> l.copy(trans = ko[i]) }, source = "Namuwiki · " + base.source)
        }
    }
    private val pick = SyncPick(listOf(NetEase(web), Lrclib(web)), waitMs = 3000, graceMs = 100, topMs = 1000)
    private val fill = Fill(listOf(page))
    private var clock = 1_000_000L
    private var machine = false
    private var pin: Lyrics? = null

    /** The app's wiring (SirenApp, Making.kt). */
    private fun store(): LyricsStore {
        fun laid(q: LyricsQuery, key: String, l: Lyrics?): Lyrics? = fill.run(q, l, wantKo = true, key = key)?.let { r ->
            if (machine && !r.hasTrans) r.copy(lines = r.lines.map { it.copy(trans = "기계") }, transBy = "Google") else r
        }
        return LyricsStore(dir, io, { q, key -> laid(q, key, pick.find(q, true, null, key)) }, pinned = { pin?.let { l -> LyricsFor.Found(l) } }, aheadIo = aheadIo,
            heard = { key -> SourcesHeard.of(pick.reach(key), fill.reach(key)) }, lay = ::laid) { clock }
    }
    private fun drain() = repeat(3) { io.submit {}.get(); aheadIo.submit {}.get() }
    private fun state(vararg next: Track) = PlayerState().withTrack(t, PlayerState().palette, upNext = next.toList())
    private fun LyricsStore.shown() = lyrics.value[t.id]
    private fun LyricsStore.words() = (shown() as? LyricsFor.Found)?.lyrics

    /** The song starts once in a new run of the app. */
    private fun play(): LyricsFor? { val s = store(); s.follow(state()); drain(); return s.shown() }
    private fun files() = dir.listFiles().orEmpty().size

    private val off0 = VideoOcr.off
    private val ocr: File = Files.createTempDirectory("ocr").toFile()

    @Before fun set() { VideoOcr.dirForTest = ocr; VideoOcr.recordsForTest = File(ocr, "records.json"); VideoOcr.off = false }
    @After fun reset() {
        io.shutdownNow(); aheadIo.shutdownNow()
        VideoOcr.amend = { _, _ -> false }; VideoOcr.dirForTest = null; VideoOcr.recordsForTest = null; VideoOcr.off = off0
        dir.deleteRecursively(); ocr.deleteRecursively()
    }

    // ---------------------------------------------------------------- "none" (LYRICSUI-4)

    @Test fun aSongPlayedWithoutAConnectionIsLookedUpAgainWhenItStartsAgain() {
        down = true
        assertEquals(LyricsFor.None, play())
        assertEquals("nothing is kept", 0, files())
        assertNull("the songs made ready ahead are asked for again too", store().ahead(t))
        down = false
        assertEquals(jp, (play() as LyricsFor.Found).lyrics.lines.map { it.text })
    }

    @Test fun oneSourceNotAnsweringHoldsTenMinutes() {
        silent = "lrclib.net"
        assertEquals(LyricsFor.None, play())
        silent = ""
        clock += 10 * 60_000L
        assertEquals(LyricsFor.None, play())
        clock++
        assertTrue(play() is LyricsFor.Found)
    }

    @Test fun allSayingNoHoldsADayAsBefore() {
        has = false
        assertEquals(LyricsFor.None, play())
        has = true
        clock += 24 * 3600_000L
        assertEquals(LyricsFor.None, play())
        clock++
        assertTrue(play() is LyricsFor.Found)
    }

    @Test fun theSongStillPlayingGetsItsLyricsOnceTheConnectionIsBack() {
        down = true
        val s = store()
        s.follow(state()); drain()
        assertEquals(LyricsFor.None, s.shown())
        val n = asked
        s.follow(state(other)); drain()
        val more = asked - n
        s.follow(state(other)); drain()
        assertEquals("not at every change of the player (only the next song was asked for)", more, asked - n)
        down = false
        s.onNetworkBack(state(other)); drain()
        assertEquals(jp, s.words()!!.lines.map { it.text })
        // without that word of it (the PC): at the player's next change, a minute later at the earliest
        dir.listFiles()!!.forEach { it.delete() }
        down = true
        val pc = store()
        pc.follow(state()); drain()
        down = false
        clock += LyricsStore.UNSURE_MS - 1
        pc.follow(state()); drain()
        assertEquals(LyricsFor.None, pc.shown())
        clock++
        pc.follow(state()); drain()
        assertTrue(pc.shown() is LyricsFor.Found)
    }

    @Test fun aLookupCutByTheConnectionIsAskedAgainAtOnceWhenItIsBack() {
        silent = "lrclib.net"
        val s = store()
        s.follow(state()); drain()
        assertEquals(LyricsFor.None, s.shown())
        silent = ""
        s.onNetworkBack(state()); drain()
        assertTrue("what was kept for ten minutes is not in the way", s.shown() is LyricsFor.Found)
    }

    // ---------------------------------------------------------------- the translation (LYRICSUI-5)

    @Test fun aTranslationThatCouldNotBeAskedForComesTheNextTime() {
        blocked = true
        assertFalse((play() as LyricsFor.Found).lyrics.hasTrans)
        blocked = false; found = true
        val (n, f) = asked to fills
        assertFalse("not before ten minutes", (play() as LyricsFor.Found).lyrics.hasTrans)
        clock += 10 * 60_000L
        val l = (play() as LyricsFor.Found).lyrics
        assertEquals(ko, l.lines.map { it.trans })
        assertEquals("Namuwiki · LRCLIB", l.source)
        assertEquals("only the translation is asked for", n to f + 1, asked to fills)
        assertEquals("kept", ko, (play() as LyricsFor.Found).lyrics.lines.map { it.trans })
        assertEquals("once", f + 1, fills)
    }

    @Test fun noTranslationAnywhereIsNotAskedForAgain() {
        play()
        val f = fills
        clock += 20L * 24 * 3600_000
        play()
        assertEquals(f, fills)
    }

    @Test fun aMachinesLinesGiveWayToATranslationAndStayWithoutOne() {
        machine = true; blocked = true
        assertEquals("Google", (play() as LyricsFor.Found).lyrics.transBy)
        clock += 10 * 60_000L
        assertEquals("still blocked", listOf("기계"), (play() as LyricsFor.Found).lyrics.lines.map { it.trans }.distinct())
        clock += 10 * 60_000L
        blocked = false; found = true
        val l = (play() as LyricsFor.Found).lyrics
        assertEquals(ko to null, l.lines.map { it.trans } to l.transBy)
    }

    @Test fun lyricsLinkedByHandAreLeftAlone() {
        blocked = true
        play()
        val before = dir.listFiles()!!.single().readText()
        blocked = false; found = true
        clock += 10 * 60_000L
        pin = Lyrics(listOf(Line(1000, 3000, "내가 고친 가사", trans = "내 번역")), true, "Pasted", 207_000)
        assertEquals(pin, (play() as LyricsFor.Found).lyrics)
        assertFalse("nor by a video's lines", store().amend(t.id) { it.copy(source = "late") })
        assertEquals(before, dir.listFiles()!!.single().readText())
    }

    // ---------------------------------------------------------------- another song's lyrics by a code (LYRICSCORE-1)

    @Test fun applesLyricsByAnOldCodeAreLookedUpOnceMoreForTheNextStart() {
        fun old() {
            dir.listFiles()!!.forEach { it.delete() }
            play()
            val f = dir.listFiles()!!.single()
            f.writeText(f.readText().replace("LRCLIB", AppleTtml.NAME).replace("君の声が聞こえる", "別の曲").replace("\"c\":1,", ""))
        }
        old()
        assertEquals("never swapped while it plays", "別の曲", (play() as LyricsFor.Found).lyrics.lines[0].text)
        assertEquals(jp[0], (play() as LyricsFor.Found).lyrics.lines[0].text)
        val n = asked
        play()
        assertEquals("once", n, asked)
        // nobody answers: what is kept stays, and it is looked up the next time
        old(); down = true
        play()
        assertEquals("別の曲", (play() as LyricsFor.Found).lyrics.lines[0].text)
        down = false
        play()
        assertEquals(jp[0], (play() as LyricsFor.Found).lyrics.lines[0].text)
    }

    // ---------------------------------------------------------------- a lyric video's lines (LYRICSUI-1)

    private fun cues(first: Long = 10_000) = ko.mapIndexed { i, s -> VideoOcr.Cue(first + i * 5000L + 300, first + i * 5000L + 3800, s) }
    private val stray = listOf(1_300L, 2_100L, 9_700L, 47_000L, 77_700L).map { VideoOcr.Cue(it, it + 900, "아무 말") }
    private fun missed() = ocr.listFiles().orEmpty().any { it.name.endsWith(".miss") }
    private fun read(title: String, l: List<VideoOcr.Cue>) = VideoOcr.place(null, t, false, "vid0000000a", title, l, null)
    /** The app asks for the song's video, lines kept from before are put on (no network). */
    private fun ask() {
        VideoOcr.request(RuntimeEnvironment.getApplication(), t)
        val until = System.currentTimeMillis() + 5000
        while (VideoOcr.pending(t.id.value) && System.currentTimeMillis() < until) Thread.sleep(5)
    }

    @Test fun linesReadWhileTheSongWentByGoOnItsKeptLyrics() {
        val s = store()
        VideoOcr.amend = { id, f -> s.amend(TrackId(id), f) }
        // made ready ahead: kept on the disk, never among the shown ones
        assertTrue(s.ahead(t) is LyricsFor.Found)
        assertNull(s.shown())
        assertEquals("lines that do not line up are said so", VideoOcr.Placed.NO_FIT, read("Other", stray))
        assertNull(VideoOcr.readCues(null, t.id.value))
        assertEquals(VideoOcr.Placed.ON, read("Lyric video", cues()))
        assertEquals(ko, (play() as LyricsFor.Found).lyrics.lines.map { it.trans })
        assertFalse(VideoOcr.readCues(null, t.id.value)!!.untried)
    }

    @Test fun linesThatMetNoLyricsAreKeptAndPutOnThemLater() {
        val s = store()
        VideoOcr.amend = { id, f -> s.amend(TrackId(id), f) }
        assertEquals(VideoOcr.Placed.NOTHING_THERE, read("Lyric video", cues()))
        assertTrue(VideoOcr.readCues(null, t.id.value)!!.untried)
        assertFalse(missed())
        s.follow(state()); drain()
        ask(); drain()
        assertEquals(ko, s.words()!!.lines.map { it.trans })
        assertFalse("they line up: kept as any", VideoOcr.readCues(null, t.id.value)!!.untried)
    }

    @Test fun linesKeptUntriedThatDoNotLineUpAreRememberedAsNoVideo() {
        val s = store()
        VideoOcr.amend = { id, f -> s.amend(TrackId(id), f) }
        assertEquals(VideoOcr.Placed.NOTHING_THERE, read("Other", stray))
        s.follow(state()); drain()
        ask(); drain()
        assertFalse(s.words()!!.hasTrans)
        assertNull(VideoOcr.readCues(null, t.id.value))
        assertTrue(missed())
    }
}
