package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.selftest.SelfTest
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors

/**
 * 0.0.15 OCR (12-07, "OCR 좆도 작동 안하네"): a lyric video read by hand goes on a song linked by hand (O1), over a
 * translation the lyrics have (O2), and the readings are kept for the self test and the link sheet (O3). The video's
 * lines are made up (no network, no models): what is tested is where they go once read.
 */
@RunWith(RobolectricTestRunner::class)
class VideoOcrHandTest {
    private val t = Track(TrackId("spotify:x1"), "いばら", "Ado", "album", 200_000)
    private val jp = listOf("君の声が聞こえる", "夜の空に星が降る", "遠い街の灯りを見て", "明日もきっと歌うから")
    private val ko = listOf("너의 목소리가 들려", "밤하늘에 별이 내려", "먼 도시의 불빛을 보며", "내일도 분명 노래할 테니")
    private fun synced(src: String, first: Long = 10_000) =
        Lyrics(jp.mapIndexed { i, s -> Line(first + i * 5000L, first + i * 5000L + 4000, s) }, true, src, 200_000)

    /** A video's lines as read: on screen 0.3 s into each line of lyrics starting at [first]. */
    private fun cues(first: Long) = ko.mapIndexed { i, s -> VideoOcr.Cue(first + i * 5000L + 300, first + i * 5000L + 3800, s) }
    /** Lines with no rhythm in common with the lyrics. */
    private val stray = listOf(1_300L, 2_100L, 9_700L, 47_000L, 77_700L).map { VideoOcr.Cue(it, it + 900, "아무 말") }

    private class P(override val id: String, override val name: String, val cands: List<LyricsCand>, val lyrics: Lyrics?) : SyncProvider {
        override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? = null
        override fun candidates(keyword: String, q: LyricsQuery?) = cands
        override fun load(c: LyricsCand, wantKorean: Boolean) = lyrics
    }

    private val candB = LyricsCand("b", "7", "いばら", "Ado", 200_000, true)

    private fun rig(auto: () -> Lyrics? = { synced("Auto") }): Pair<LyricsLink, LyricsPins> {
        val pins = LyricsPins(Files.createTempDirectory("pins").toFile())
        val http = LyricsHttp { _, _, _ -> null }
        val link = LyricsLink(pins, listOf(P("b", "B", listOf(candB), synced("B", first = 12_000))),
            Namuwiki(http, null), Genius(http), http, Executors.newFixedThreadPool(2), auto = { auto() }, wantKo = { true })
        return link to pins
    }

    private val off0 = VideoOcr.off

    @After
    fun reset() {
        VideoOcr.amend = { _, _ -> false }
        VideoOcr.byHandPut = { _, _, _, _ -> null }
        VideoOcr.dirForTest = null
        VideoOcr.recordsForTest = null
        VideoOcr.off = off0
    }

    /** O1: hand-picked synced lyrics take a video read by hand as their translation; the synced pick stays. */
    @Test
    fun aSongLinkedByHandTakesAVideoReadByHandAsItsTranslation() {
        val (link, pins) = rig()
        VideoOcr.dirForTest = Files.createTempDirectory("ocr").toFile()
        VideoOcr.byHandPut = { tr, v, title, c -> link.putVideo(tr, v, title, c) }
        VideoOcr.amend = { _, _ -> error("a song linked by hand is not changed through the shown lyrics") }
        assertEquals(LyricsLink.Outcome.OK, link.linkCandidate(t, candB, synced("Auto")))
        // what the lines would go on is asked before reading: the picked synced lyrics, whatever the song shows
        assertEquals(LyricsLink.VideoOn.OK, link.videoOn(t, null))

        // lines that don't line up: said so, the pin stays as it was
        assertFalse(VideoOcr.put(null, t, true, "vid0000000a", "Other video", stray, null))
        assertNull(pins.read(t.id.value)!!.fill)

        assertTrue(VideoOcr.put(null, t, true, "vid0000000b", "Lyric video", cues(12_000), null))
        val e = pins.read(t.id.value)!!
        assertEquals("the synced pick stays", "b", e.sync?.provider)
        assertEquals(12_000L, e.syncLyrics?.lines?.first()?.startMs)
        assertTrue("the synced lyrics are kept as loaded", e.syncLyrics!!.lines.all { it.trans == null })
        assertEquals(LyricsLink.VIDEO, e.fill?.provider)
        assertEquals("vid0000000b", e.fill?.id)
        assertEquals("Lyric video", e.fill?.label)
        val l = (link.shown(t) as LyricsFor.Found).lyrics
        assertEquals(ko, l.lines.map { it.trans })
        assertEquals(jp, l.lines.map { it.text })
        assertEquals(12_000L, l.lines.first().startMs)
        assertTrue(l.source.contains("YouTube OCR"))
        assertEquals("B · いばら" to "YouTube · Lyric video", link.picked(t))
        assertNull("a pin keeps its own lines", VideoOcr.readCues(null, t.id.value))

        // the synced lyrics picked again: the video's lines stay as the translation (picked apart, user 12-03)
        assertEquals(LyricsLink.Outcome.OK, link.linkCandidate(t, candB, l))
        assertEquals(ko, (link.shown(t) as LyricsFor.Found).lyrics.lines.map { it.trans })
        assertEquals(LyricsLink.VIDEO, pins.read(t.id.value)?.fill?.provider)
        // the synced lyrics back to automatic: the video's lines go on the providers' lyrics
        link.syncToAutomatic(t)
        val auto = (link.shown(t) as LyricsFor.Found).lyrics
        assertEquals(10_000L, auto.lines.first().startMs)
        assertEquals(ko, auto.lines.map { it.trans })
        // a video read by hand again over that: the earlier video's lines are dropped first
        assertTrue(VideoOcr.put(null, t, true, "vid0000000c", "Another", cues(10_000).map { VideoOcr.Cue(it.startMs, it.endMs, it.text + "!") }, null))
        assertEquals(ko.map { "$it!" }, (link.shown(t) as LyricsFor.Found).lyrics.lines.map { it.trans })
    }

    /** Audit 12-25 LYRICSUI-3: with nothing looked up (no network) the video's lines, read for minutes, were gone with the link. */
    @Test
    fun aVideosLinesStayWhenTheAutomaticLyricsCannotBeHad() {
        var auto: Lyrics? = null
        val (link, pins) = rig { auto }
        link.linkCandidate(t, candB, null)
        assertEquals(true, link.putVideo(t, "vid0000000b", "Lyric video", cues(12_000)))
        val out = link.syncToAutomatic(t)
        assertEquals("B · いばら" to "YouTube · Lyric video", link.picked(t))
        assertEquals(LyricsLink.Outcome.NOTHING, out)
        assertEquals(ko, pins.read(t.id.value)!!.lyrics!!.lines.map { it.trans })
        auto = synced("Auto")
        assertEquals(LyricsLink.Outcome.OK, link.syncToAutomatic(t))
        assertEquals(null to "YouTube · Lyric video", link.picked(t))
        assertEquals(10_000L, pins.read(t.id.value)!!.lyrics!!.lines.first().startMs)
    }

    /** O1: what cannot take the lines is said before reading. */
    @Test
    fun whatCannotTakeAVideosLinesIsSaidBeforeReading() {
        val (link, _) = rig()
        assertEquals(LyricsLink.VideoOn.NO_SYNC, link.videoOn(t, null))
        assertEquals(LyricsLink.VideoOn.NO_SYNC, link.videoOn(t, synced("Plain").copy(synced = false)))
        assertEquals(LyricsLink.VideoOn.OK, link.videoOn(t, synced("Auto")))
        link.noLyrics(t)
        assertEquals(LyricsLink.VideoOn.NO_SYNC, link.videoOn(t, synced("Auto")))
        assertTrue(link.saveLocal(t, "[00:10.00]君の声が聞こえる\n[00:15.00]夜の空に星が降る\n[00:20.00]遠い街の灯りを見て", "Mine"))
        assertEquals(LyricsLink.VideoOn.WRITTEN, link.videoOn(t, synced("Auto")))
        assertEquals(false, link.putVideo(t, "vid0000000d", "Video", cues(10_000)))
        // the outcomes are said apart (0.0.15: every other end said "did not match")
        val texts = listOf(VideoOcr.NO_MATCH, VideoOcr.FEW_LINES, VideoOcr.BLOCKED, VideoOcr.NO_WINDOW, VideoOcr.STOPPED, VideoOcr.NO_SYNC,
            VideoOcr.WAIT_CHARGING, VideoOcr.WAIT_WIFI, VideoOcr.MISS_KEPT, VideoOcr.NO_VIDEO, VideoOcr.NO_MODELS, VideoOcr.FOUND).map { VideoOcr.outcomeText(it) }
        assertEquals(texts.size, texts.toSet().size)
    }

    /** O2: a reading by hand starts over a translation; its lines replace it when they line up, else it stays. */
    @Test
    fun aReadingByHandGoesOverATranslation() {
        val (link, _) = rig()
        VideoOcr.dirForTest = Files.createTempDirectory("ocr").toFile()
        val web = synced("Namuwiki · LRCLIB").let { l -> l.copy(lines = l.lines.map { it.copy(trans = "웹 번역", pron = "발음") }, page = "https://example.com/p") }
        var cur = web
        VideoOcr.amend = { _, f -> f(cur)?.takeIf { it != cur }?.let { cur = it; true } ?: false }
        assertEquals("starts: a translation is no refusal by hand", LyricsLink.VideoOn.OK, link.videoOn(t, web))

        assertFalse(VideoOcr.put(null, t, true, "vid0000000e", "Video", stray, null))
        assertEquals("not lined up: the translation stays", web, cur)

        assertTrue(VideoOcr.put(null, t, true, "vid0000000f", "Video", cues(10_000), null))
        assertEquals(ko, cur.lines.map { it.trans })
        assertEquals("lines and times untouched", web.lines.map { it.text to it.startMs }, cur.lines.map { it.text to it.startMs })
        assertEquals(web.lines.map { it.pron }, cur.lines.map { it.pron })
        assertNull(cur.page)
        assertTrue(cur.source.startsWith("YouTube OCR"))
        // kept, marked as read by hand, so the next lookup's translation does not undo it
        val saved = VideoOcr.readCues(null, t.id.value)
        assertNotNull(saved)
        assertTrue(saved!!.byHand)
        assertEquals("vid0000000f", saved.video)
        VideoOcr.off = false
        assertTrue(VideoOcr.reapplies(null, web, t.id.value))
        VideoOcr.off = off0

        // by itself the same lines do not go over a translation
        cur = web
        assertFalse(VideoOcr.put(null, t, false, "vid0000000f", "Video", cues(10_000), null))
        assertEquals(web, cur)
    }

    /** The reading by itself stays as it was: not for lyrics with their own translation, never for a song linked by hand. */
    @Test
    fun aReadingByItselfLeavesTranslatedAndHandLinkedSongs() {
        val plain = synced("LRCLIB")
        val translated = plain.copy(lines = plain.lines.map { it.copy(trans = "번역") })
        assertTrue(VideoOcr.startsByItself(plain, { false }, { false }))
        assertFalse(VideoOcr.startsByItself(translated, { false }, { false }))
        assertTrue("the engine's translation is read over", VideoOcr.startsByItself(translated.copy(transBy = "engine"), { false }, { false }))
        assertTrue("lines read before put on again", VideoOcr.startsByItself(translated, { true }, { false }))
        assertFalse(VideoOcr.startsByItself(plain, { false }, { true }))
        assertFalse(VideoOcr.startsByItself(translated, { true }, { true }))
        assertFalse(VideoOcr.startsByItself(plain.copy(synced = false), { false }, { false }))
        assertFalse(VideoOcr.takes(translated))
    }

    private fun rec(i: Int, code: Int = VideoOcr.NO_MATCH, id: String = "s$i") =
        VideoRecord(id, "Ado - いばら $i", 1_765_000_000_000L + i * 60_000L, i % 2 == 0, code, "vid$i", 20, 180, 24, 2, 40, "note $i").also {
            it.step("search: 20 results, 2 lyric videos")
            it.step("player ANDROID_VR 1.65.10: HTTP 200 LOGIN_REQUIRED, 0 picture streams")
            it.step("download: HTTP 403 at 0 MB")
        }

    /** O3: the last ten readings are kept on disk, newest first; a wait takes the place of the same song's wait. */
    @Test
    fun readingsAreKeptTenNewestFirst() {
        val f = File(Files.createTempDirectory("rec").toFile(), VideoRecords.FILE)
        val store = VideoRecords(f)
        for (i in 0 until 12) store.add(rec(i))
        val all = VideoRecords(f).all()
        assertEquals(10, all.size)
        assertEquals("s11", all.first().id)
        assertEquals("s2", all.last().id)
        val back = all.first { it.id == "s4" }
        val want = rec(4)
        assertEquals(want.toJson().toString(), back.toJson().toString())
        assertEquals(3, back.steps.size)
        assertTrue(back.byHand)
        assertEquals(VideoOcr.NO_MATCH, back.code)
        // waits replace the same song's earlier wait
        store.add(rec(20, VideoOcr.WAIT_CHARGING, "w"))
        store.add(rec(21, VideoOcr.WAIT_CHARGING, "w"))
        val now = store.all()
        assertEquals(1, now.count { it.id == "w" })
        assertEquals(21 * 60_000L, now.first().at - 1_765_000_000_000L)
        assertEquals(10, now.size)
        // the song's last reading, for the link sheet's line
        VideoOcr.recordsForTest = f
        assertEquals(VideoOcr.WAIT_CHARGING, VideoOcr.lastRecord(null, "w")?.code)
        assertEquals("s11", VideoOcr.lastRecord(null, "s11")?.id)
        assertNull(VideoOcr.lastRecord(null, "nothing"))
        assertTrue(rec(3).line().contains("lines did not line up"))
        assertTrue(rec(3).line().contains("2 of 40 matched"))
        assertFalse("no address goes in", rec(3).detail().contains("http"))
    }

    /** O3: the self test's "lyric video reading" section starts with the last five readings and their steps. */
    @Test
    fun theSelfTestShowsTheRecentReadings() {
        SelfTest.setForTest(emptyList())
        SelfTest.videoRecent(emptyList())
        assertEquals("INFO", SelfTest.items.last().status)
        val recs = (5 downTo 0).map { rec(it) } .toMutableList()
        recs[1] = rec(4, VideoOcr.FOUND)
        SelfTest.videoRecent(recs)
        val it = SelfTest.items.last()
        assertEquals("lyric video reading", it.section)
        assertEquals("recent readings", it.name)
        assertEquals("PASS", it.status)
        assertTrue(it.summary, it.summary.contains("lines did not line up"))
        assertTrue(it.summary, it.summary.contains("1 of 5 found"))
        val d = it.detail.toString()
        assertTrue(d.contains("Ado - いばら 5"))
        assertFalse("five readings only", d.contains("Ado - いばら 0"))
        assertTrue(d.contains("download: HTTP 403 at 0 MB"))
        assertNotEquals(-1, SelfTest.markdown().indexOf("lyric video reading"))
        SelfTest.setForTest(emptyList())
    }
}
