package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class LyricsPickTest {

    private fun lines(first: Long, n: Int = 4, words: Boolean = false) = (0 until n).map { i ->
        val s = first + i * 4000L
        Line(s, s + 3000, "line $i", if (words) listOf(Word(s, 1500, "line "), Word(s + 1500, 1500, "$i")) else null)
    }

    private fun lyr(src: String, dur: Long, first: Long = 10_000, words: Boolean = false) = Lyrics(lines(first, words = words), true, src, dur)

    @Test
    fun lengthMatchComesFirst() {
        // a word-synced answer for another recording loses to line sync for this one
        val far = SyncOrder.Cand(lyr("a", 200_000, words = true), 0)
        val near = SyncOrder.Cand(lyr("b", 181_000), 1)
        assertEquals("b", SyncOrder.rank(listOf(far, near), 180_000).first().lyrics.source)
    }

    @Test
    fun wordSyncBeforeLineSync() {
        val line = SyncOrder.Cand(lyr("a", 180_000), 0)
        val word = SyncOrder.Cand(lyr("b", 181_000, words = true), 1)
        assertEquals("b", SyncOrder.rank(listOf(line, word), 180_000).first().lyrics.source)
    }

    @Test
    fun startClosestToTheVocalsThenSourceOrder() {
        // three agree the vocals start at 10 s; one is 4 s late
        val late = SyncOrder.Cand(lyr("late", 180_000, first = 14_000), 0)
        val a = SyncOrder.Cand(lyr("a", 180_000, first = 10_200), 1)
        val b = SyncOrder.Cand(lyr("b", 180_000, first = 10_000), 2)
        val c = SyncOrder.Cand(lyr("c", 180_000, first = 10_100), 3)
        val r = SyncOrder.rank(listOf(late, a, b, c), 180_000).map { it.lyrics.source }
        // within 0.5 s counts as the same start: source order between a, b, c
        assertEquals(listOf("a", "b", "c", "late"), r)
    }

    @Test
    fun unknownLengthBetweenMatchAndFarOff() {
        val far = SyncOrder.Cand(lyr("far", 240_000), 0)
        val unknown = SyncOrder.Cand(lyr("unknown", 0), 1)
        val ok = SyncOrder.Cand(lyr("ok", 182_500), 2)
        assertEquals(listOf("ok", "unknown", "far"), SyncOrder.rank(listOf(far, unknown, ok), 180_000).map { it.lyrics.source })
    }

    @Test
    fun mixedKoreanLastPlainOnlyWithoutSynced() {
        val mixed = Lyrics(listOf(Line(1000, 0, "君の声"), Line(5000, 0, "너의 목소리"), Line(9000, 0, "夜の空"), Line(13000, 0, "밤하늘")), true, "mixed", 180_000)
        val other = SyncOrder.Cand(lyr("other", 240_000), 1)
        assertEquals("other", SyncOrder.rank(listOf(SyncOrder.Cand(mixed, 0), other), 180_000).first().lyrics.source)
        assertTrue(SyncOrder.rank(listOf(SyncOrder.Cand(Lyrics(lines(0), false, "plain"), 0)), 180_000).isEmpty())
    }

    private class Fake(val answers: Map<String, Lyrics?>) : SyncProvider {
        override val id = "fake"; override val name = "fake"
        override fun lookup(q: LyricsQuery, wantKorean: Boolean) = answers[q.title]
    }

    private class Named(override val id: String, val l: Lyrics?) : SyncProvider {
        override val name = id
        override fun lookup(q: LyricsQuery, wantKorean: Boolean) = l
    }

    @Test
    fun pickAsksEveryProviderAndFitsEnds() {
        val io = Executors.newFixedThreadPool(4)
        val pick = SyncPick(listOf(Named("p0", lyr("p0", 240_000)), Named("p1", null), Named("p2", lyr("p2", 180_500))), io)
        val r = pick.find(LyricsQuery("A", "T", "", 180_000), wantKorean = true)!!
        assertEquals("p2", r.source)
        assertTrue(r.lines.all { it.endMs > it.startMs })
        // plain lyrics only when nobody has synced ones
        val plain = SyncPick(listOf(Named("p0", Lyrics(listOf(Line(-1, 0, "x")), false, "plain")), Named("p1", null)), io)
        assertEquals("plain", plain.find(LyricsQuery("A", "T", "", 180_000), true)!!.source)
        assertNull(SyncPick(listOf(Named("p0", null)), io).find(LyricsQuery("A", "T", "", 0), true))
        io.shutdown()
    }

    @Test
    fun lrclibDualKoreanBecomesTranslation() {
        val lrc = "[00:10.00]Hello\n[00:10.00]안녕\n[00:14.00]World\n[00:14.00]세상\n"
        val http = LyricsHttp { url, _, _ ->
            if (url.contains("get-cached")) JSONObject().put("duration", 180).put("syncedLyrics", lrc).put("plainLyrics", "").toString() else null
        }
        val io = Executors.newSingleThreadExecutor()
        val r = SyncPick(listOf(Lrclib(http)), io).find(LyricsQuery("A", "Hello", "", 180_000), true)!!
        assertEquals(listOf("Hello", "World"), r.lines.map { it.text })
        assertEquals(listOf("안녕", "세상"), r.lines.map { it.trans })
        io.shutdown()
    }

    @Test
    fun neteaseRomajiGivesSingLines() {
        val http = LyricsHttp { url, _, _ ->
            when {
                url.contains("search/get/web") -> JSONObject().put("result", JSONObject().put("songs", JSONArray().put(
                    JSONObject().put("id", 7).put("name", "Yoru").put("artists", JSONArray().put(JSONObject().put("name", "A"))).put("duration", 180_000)))).toString()
                url.contains("song/lyric") -> JSONObject()
                    .put("lrc", JSONObject().put("lyric", "[00:10.00]夜に駆ける\n[00:14.00]さよなら\n"))
                    .put("romalrc", JSONObject().put("lyric", "[00:10.00]yo ru ni ka ke ru\n[00:14.00]sa yo na ra\n")).toString()
                else -> null
            }
        }
        val r = NetEase(http).lookup(LyricsQuery("A", "Yoru", "", 180_000), true)!!
        assertEquals("요루니카케루", r.lines[0].pron)
        assertEquals("사요나라", r.lines[1].pron)
        assertTrue(r.hasPron)
    }

    @Test
    fun kanaOnlyLinesWithoutRomaji() {
        val r = Romaji.fill(Lyrics(listOf(Line(0, 0, "きみのこえ"), Line(4000, 0, "空を見た"), Line(8000, 0, "Hello")), true), null)
        assertEquals("키미노코에", r.lines[0].pron)
        assertNull(r.lines[1].pron)   // kanji: no guessing
        assertNull(r.lines[2].pron)
        assertEquals("캇타", Romaji.kanaToHangul("かった"))
        assertEquals("콘니치와", Romaji.romajiToHangul("konnichiwa"))
    }

    /** Runs at once on the caller's thread. */
    private object Now : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() = Unit
        override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    @Test
    fun storeKeepsLyricsOnDiskAndFollowsTheTrack() {
        val dir = Files.createTempDirectory("lyr").toFile()
        var asks = 0
        var clock = 0L
        val found = lyr("x", 180_000)
        val find = { q: LyricsQuery, _: String -> asks++; if (q.title == "none") null else found.copy(lines = found.lines.map { it.copy(trans = "번역", pron = "발음") }) }
        val t1 = Track(TrackId.of(Source.SPOTIFY, "1"), "Song", "A", durationMs = 180_000)
        val t2 = Track(TrackId.of(Source.SPOTIFY, "2"), "none", "A", durationMs = 180_000)
        val s = PlayerState().withTrack(t1, PlayerState().palette, upNext = listOf(t2))
        val store = LyricsStore(dir, Now, find) { clock }
        store.follow(s)
        val got = store.lyrics.value[t1.id] as LyricsFor.Found
        assertEquals("번역", got.lyrics.lines[0].trans)
        assertEquals(LyricsFor.None, store.lyrics.value[t2.id])
        assertEquals(2, asks)
        // a new store (app restart) reads the disk; "none" is asked again after a day
        clock = LyricsStore.NONE_KEEP_MS + 1
        val again = LyricsStore(dir, Now, find) { clock }
        again.follow(s)
        assertEquals(got, again.lyrics.value[t1.id])
        assertEquals(3, asks)
        // the old track is forgotten after the song changes
        again.follow(s.withTrack(t2, s.palette, upNext = emptyList()))
        assertNull(again.lyrics.value[t1.id])
        assertNotNull(again.lyrics.value[t2.id])
        dir.deleteRecursively()
    }

    /**
     * (b42 feedback 15) lines that come later (a lyric video read in the background) go on the lyrics a song shows and
     * on the disk; the store says when a song's lyrics are there, so the reading can be asked.
     */
    @Test
    fun linesThatComeLaterGoOnTheShownLyricsAndTheDisk() {
        val dir = Files.createTempDirectory("lyr").toFile()
        val found = lyr("x", 180_000)
        val t1 = Track(TrackId.of(Source.SPOTIFY, "1"), "Song", "A", durationMs = 180_000)
        val s = PlayerState().withTrack(t1, PlayerState().palette, upNext = emptyList())
        val store = LyricsStore(dir, Now, { _: LyricsQuery, _: String -> found }) { 0L }
        val told = ArrayList<Pair<Track, Lyrics>>()
        store.onFound = { t, r -> told += t to r }
        // nothing shown yet: nothing to change
        assertFalse(store.amend(t1.id) { it.copy(source = "late") })
        store.follow(s)
        assertEquals(listOf(t1 to found), told)
        // null or the same lyrics: left as they are
        assertFalse(store.amend(t1.id) { null })
        assertFalse(store.amend(t1.id) { it })
        assertEquals(found, (store.lyrics.value[t1.id] as LyricsFor.Found).lyrics)
        val late = found.copy(lines = found.lines.map { it.copy(trans = "번역") }, source = "YouTube OCR + x")
        assertTrue(store.amend(t1.id) { late })
        assertEquals(late, (store.lyrics.value[t1.id] as LyricsFor.Found).lyrics)
        // a new store (app restart) reads them from the disk
        val again = LyricsStore(dir, Now, { _: LyricsQuery, _: String -> null }) { 0L }
        again.follow(s)
        assertEquals(late, (again.lyrics.value[t1.id] as LyricsFor.Found).lyrics)
        dir.deleteRecursively()
    }

    @Test
    fun cacheRoundTrip() {
        val l = Lyrics(listOf(Line(1000, 3000, "a b", listOf(Word(1000, 500, "a "), Word(1500, 1500, "b")), "에이", "a")), true, "NetEase", 123)
        assertEquals(l, LyricsJson.from(JSONObject(LyricsJson.to(l).toString())))
    }
}
