package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.lyricsRules
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** 2.0.0 b68 bundle 나 (items 8, 12, 18): how a song's lyrics are looked up, kept and shown (LyricsStore). */
@RunWith(RobolectricTestRunner::class)
class LyricsLookupTest {
    private val t = Track(TrackId.of(Source.SPOTIFY, "hana"), "花占い", "Vaundy", durationMs = 207_000)
    private fun state(up: List<Track> = emptyList()) = PlayerState().withTrack(t, PlayerState().palette, upNext = up)
    private fun lyr(source: String) = Lyrics(listOf(Line(1000, 3000, "line")), true, source, 207_000)
    private fun drain(io: ExecutorService) { repeat(3) { io.submit {}.get() } }

    /** Apple as [LyricsStore] asks it alone: [answer] for each ask, counted; [late]: it did not answer the last lookup. */
    private class Top(var late: Boolean = false, var on: Boolean = true, val answer: () -> SyncPick.First?) : FirstSource {
        @Volatile var asked = 0
        override fun name() = AppleTtml.NAME.takeIf { on }
        override fun missed(key: String) = late
        override fun ask(q: LyricsQuery, key: String): SyncPick.First? { asked++; return answer() }
    }
    private val silent get() = SyncPick.First(null, answered = false)
    private val nothing get() = SyncPick.First(null, answered = true)
    private fun found() = SyncPick.First(lyr(AppleTtml.NAME), answered = true)

    /** One run of the app: the song starts once, and what it shows. */
    private fun play(dir: java.io.File, find: () -> Lyrics?, top: Top?, pinned: (TrackId) -> LyricsFor? = { null }, at: Long = System.currentTimeMillis()): Lyrics? {
        val io = Executors.newSingleThreadExecutor()
        val s = LyricsStore(dir, io, { _, _ -> find() }, pinned = pinned, first = top) { at }
        s.follow(state())
        drain(io); io.shutdown()
        return (s.lyrics.value[t.id] as? LyricsFor.Found)?.lyrics
    }
    private fun never(): Lyrics? = throw AssertionError("all the sources asked again")
    private fun kept(dir: java.io.File) = org.json.JSONObject(keptFile(dir, t.id).readText())
    private fun keep(dir: java.io.File, source: String, rule: Int, at: Long = System.currentTimeMillis()) =
        keptFile(dir, t.id).writeText(org.json.JSONObject().put("at", at).put("r", rule).put("lyrics", LyricsJson.to(lyr(source))).toString())

    @Test fun af3LateAppleIsMarkedAndAskedAloneBeforeTheSongShowsNextTime() {
        val dir = Files.createTempDirectory("lyr_af3").toFile()
        assertEquals("LyricsPlus", play(dir, { lyr("LyricsPlus") }, Top(late = true) { silent })!!.source)
        // the next start of the song: Apple alone is asked, and nothing shows until it said
        val io = Executors.newSingleThreadExecutor()
        lateinit var s: LyricsStore
        var shown: LyricsFor? = null
        val top = Top { shown = s.lyrics.value[t.id]; found() }
        s = LyricsStore(dir, io, { _, _ -> never() }, first = top)
        s.follow(state())
        drain(io); io.shutdown()
        assertEquals("nothing of LyricsPlus's shows first", LyricsFor.Looking, shown)
        assertEquals(AppleTtml.NAME, (s.lyrics.value[t.id] as LyricsFor.Found).lyrics.source)
        assertEquals(1, top.asked)
        assertTrue(s.firstAsked(), s.firstAsked() == AppleTtml.NAME + " first; asked again for 1 kept songs, 1 of them its lyrics now")
        // kept from then on: asked no more
        val after = Top { found() }
        assertEquals(AppleTtml.NAME, play(dir, ::never, after)!!.source)
        assertEquals(0, after.asked)
        dir.deleteRecursively()
    }

    @Test fun af3AppleStillSilentShowsWhatWasKeptAndAsksOncePerRun() {
        val dir = Files.createTempDirectory("lyr_af3b").toFile()
        play(dir, { lyr("LyricsPlus") }, Top(late = true) { silent })
        val io = Executors.newSingleThreadExecutor()
        val top = Top { silent }
        val s = LyricsStore(dir, io, { _, _ -> never() }, first = top)
        val other = state().withTrack(Track(TrackId.of(Source.SPOTIFY, "other"), "Other", "Other", durationMs = 1), PlayerState().palette)
        val find = { s.follow(state()); drain(io); (s.lyrics.value[t.id] as LyricsFor.Found).lyrics.source }
        assertEquals("LyricsPlus", find())
        s.follow(other.copy(track = null)); assertEquals("LyricsPlus", find())
        assertEquals("once while the app runs", 1, top.asked)
        io.shutdown()
        // the next run asks again
        val next = Top { found() }
        assertEquals(AppleTtml.NAME, play(dir, ::never, next)!!.source)
        dir.deleteRecursively()
    }

    @Test fun af3AppleSayingNothingClearsTheMark() {
        val dir = Files.createTempDirectory("lyr_af3c").toFile()
        val day = 24 * 3600_000L
        val t0 = 1_000 * day
        play(dir, { lyr("LyricsPlus") }, Top(late = true) { silent }, at = t0)
        val top = Top { nothing }
        assertEquals("LyricsPlus", play(dir, ::never, top, at = t0 + day)!!.source)
        assertEquals("LyricsPlus", play(dir, ::never, top, at = t0 + 2 * day)!!.source)
        assertEquals(1, top.asked)
        assertEquals("what is kept grows no younger", t0, kept(dir).getLong("at"))
        dir.deleteRecursively()
    }

    @Test fun af3NothingChangesWhileTheSongPlays() {
        val dir = Files.createTempDirectory("lyr_af3d").toFile()
        val io = Executors.newSingleThreadExecutor()
        val top = Top(late = true) { found() }
        val s = LyricsStore(dir, io, { _, _ -> lyr("LyricsPlus") }, first = top)
        s.follow(state()); drain(io)
        // (the player's state changes many times while a song plays)
        repeat(3) { s.follow(state(listOf(n1))); drain(io) }
        assertEquals("LyricsPlus", (s.lyrics.value[t.id] as LyricsFor.Found).lyrics.source)
        assertEquals(0, top.asked)
        // what is laid on them later keeps the mark
        s.amend(t.id) { l -> l.copy(lines = l.lines.map { it.copy(trans = "줄") }) }
        drain(io); io.shutdown()
        assertTrue(kept(dir).toString(), kept(dir).getBoolean("fl") && kept(dir).toString().contains("줄"))
        dir.deleteRecursively()
    }

    /** As 3.15.0 left them (rule 4), kept a few days. */
    @Test fun af4KeptBeforeTheRuleNotFromAppleIsAskedOnce() {
        val dir = Files.createTempDirectory("lyr_af4").toFile()
        for (source in listOf("LyricsPlus", "QQ Music")) {
            keep(dir, source, rule = 4)
            val top = Top { nothing }
            assertEquals(source, play(dir, ::never, top)!!.source)
            assertEquals(source, play(dir, ::never, top)!!.source)
            assertEquals("once", 1, top.asked)
            keep(dir, source, rule = 4)
            assertEquals(AppleTtml.NAME, play(dir, ::never, Top { found() })!!.source)
        }
        // Apple not first in Settings: nothing is asked again
        keep(dir, "LyricsPlus", rule = 4)
        val off = Top(on = false) { found() }
        assertEquals("LyricsPlus", play(dir, ::never, off)!!.source)
        assertEquals(0, off.asked)
        dir.deleteRecursively()
    }

    /** As 3.15.0 left them, a page's lines on them (its 이 thrown away, "왜 코노거려"): everything is looked up once more, Apple first. */
    @Test fun a3FilledLyricsKeptBefore316AreLookedUpOnceMore() {
        val dir = Files.createTempDirectory("lyr_a3").toFile()
        for (source in listOf("Namuwiki · LyricsPlus", "Namuwiki · " + AppleTtml.NAME)) {
            keep(dir, source, rule = 4)
            var asked = 0
            val top = Top { found() }
            val find = { asked++; lyr("Namuwiki · " + AppleTtml.NAME) }
            repeat(2) { assertEquals("Namuwiki · " + AppleTtml.NAME, play(dir, find, top)!!.source) }
            assertEquals("once, and Apple is asked with the others", 1 to 0, asked to top.asked)
        }
        dir.deleteRecursively()
    }

    @Test fun af4KeptFromAppleIsLeftAlone() {
        val dir = Files.createTempDirectory("lyr_af4b").toFile()
        val top = Top { found() }
        keep(dir, AppleTtml.NAME, rule = 4, at = System.currentTimeMillis() - 20 * 24 * 3600_000L)
        assertEquals(AppleTtml.NAME, play(dir, ::never, top)!!.source)
        assertEquals(0, top.asked)
        dir.deleteRecursively()
    }

    @Test fun af4AfterSevenDaysAppleIsAskedAgain() {
        val dir = Files.createTempDirectory("lyr_af4c").toFile()
        val day = 24 * 3600_000L
        val t0 = 1_000 * day
        val top = Top { nothing }
        play(dir, { lyr("LyricsPlus") }, top, at = t0)
        fun on(d: Int) = top.asked.also { play(dir, ::never, top, at = t0 + d * day) }.let { top.asked - it }
        assertEquals(listOf(0, 1, 0, 1), listOf(on(6), on(7), on(13), on(14)))
        dir.deleteRecursively()
    }

    @Test fun l4LinkedByHandIsNeverLookedUpAgain() {
        val dir = Files.createTempDirectory("lyr_l4b").toFile()
        play(dir, { lyr("QQ Music") }, Top(late = true) { silent })
        val top = Top { found() }
        assertEquals("Pasted", play(dir, ::never, top, pinned = { LyricsFor.Found(lyr("Pasted")) })!!.source)
        assertEquals(0, top.asked)
        assertEquals("what was found before is left as it is", "QQ Music", kept(dir).getJSONObject("lyrics").getString("source"))
        dir.deleteRecursively()
    }

    // ---------------------------------------------------------------- item 12 (融解sink: Apple's words + yure.me's lines)

    private fun w(start: Long, vararg parts: Pair<String, Long>): List<Word> {
        var t = start
        return parts.map { (x, d) -> Word(t, d, x).also { t += d } }
    }

    @Test fun m1WordSyncedLyricsKeepTheirLinesAndTimingOnlyTheTranslationIsLaidOn() {
        val base = Lyrics(listOf(
            Line(1000, 4000, "hello world again", w(1000, "hello " to 1000L, "world " to 1000L, "again" to 1000L)),
            Line(6000, 8000, "next line", w(6000, "next " to 1000L, "line" to 1000L)),
            Line(9000, 11000, "here we go", w(9000, "here " to 700L, "we " to 600L, "go" to 700L)),
            Line(13000, 15000, "last one now", w(13000, "last " to 700L, "one " to 600L, "now" to 700L)),
        ), synced = true, source = AppleTtml.NAME, srcDurationMs = 200_000)
        // (the page breaks its lines elsewhere: two page lines in the first synced line, one over the next two)
        val page = listOf(PageLine("hello world", "안녕 세상"), PageLine("again", "다시"), PageLine("next line here we go", "다음 줄 간다"),
            PageLine("last one now", "마지막"))
        val r = onLyrics(base, page, YureFill.LABEL, Pairs.Keep.BETWEEN)!!
        // (2.5.0 round TR1, 怪獣の花唄: the page line over the 2nd and 3rd synced lines makes them one shown line, so the
        // 3rd is no longer left without its translation; the words and their times are the synced ones, in a row)
        assertEquals("the lines stay, the two under one page line as one", listOf("hello world again", "next line here we go", "last one now"), r.lines.map { it.text })
        assertEquals("their starts stay", listOf(1000L, 6000L, 13000L), r.lines.map { it.startMs })
        assertEquals("their ends stay", listOf(4000L, 11000L, 15000L), r.lines.map { it.endMs })
        assertEquals("their word timing stays", base.lines.flatMap { l -> l.words!!.map { it.startMs to it.durMs } }, r.lines.flatMap { l -> l.words!!.map { it.startMs to it.durMs } })
        assertEquals("next line here we go", r.lines[1].words!!.joinToString("") { it.text })
        assertEquals(listOf("안녕 세상 다시", "다음 줄 간다", "마지막"), r.lines.map { it.trans })
        assertEquals("yure.me · " + AppleTtml.NAME, r.source)
    }

    @Test fun m2LineSyncedPageLinesAreTimedInsideTheirLinesOwnSpan() {
        val base = Lyrics(listOf(Line(0, 6000, "hello world again"), Line(10_000, 0, "next line here"), Line(14_000, 0, "last one now"),
            Line(18_000, 0, "and the end")), synced = true, source = "LRCLIB")
        val page = listOf(PageLine("hello world", "가"), PageLine("again", "나"), PageLine("next line", "다"), PageLine("here", "라"),
            PageLine("last one now", "마"), PageLine("and the end", "바"))
        val r = Pairs.retime(base, page, wantKo = true)!!
        val at = r.lines.associate { it.text to it.startMs }
        // ("again" starts 10 of 15 characters in: inside the sung 6 s, not the 10 s up to the next line)
        assertEquals(4000L, at["again"])
        // (no end: 85 % of the way to the next line, "here" 8 of 12 characters in)
        assertEquals(10_000L + Math.round(8.0 / 12 * 3400), at["here"])
    }

    private fun keptFile(dir: java.io.File, id: TrackId) = java.io.File(dir,
        java.security.MessageDigest.getInstance("SHA-1").digest(id.value.toByteArray()).joinToString("") { "%02x".format(it) } + ".json")

    @Test fun m4FilledLyricsKeptUnderTheOldRuleAreLaidAgainOnce() {
        val dir = Files.createTempDirectory("lyr_m4").toFile()
        val io = Executors.newSingleThreadExecutor()
        val old = lyr("Namuwiki · " + AppleTtml.NAME)
        keptFile(dir, t.id).writeText(org.json.JSONObject().put("at", System.currentTimeMillis()).put("r", 1).put("lyrics", LyricsJson.to(old)).toString())
        var asked = 0
        val s = LyricsStore(dir, io, { _, _ -> asked++; lyr("yure.me · " + AppleTtml.NAME) })
        s.follow(state())
        drain(io)
        assertEquals("laid again under rule ${lyricsRules()}", 1, asked)
        val s2 = LyricsStore(dir, io, { _, _ -> asked++; lyr("x") })
        s2.follow(state())
        drain(io)
        assertEquals("once", 1, asked)
        // (lyrics no page filled are kept as they are)
        keptFile(dir, t.id).writeText(org.json.JSONObject().put("at", System.currentTimeMillis()).put("r", 1).put("lyrics", LyricsJson.to(lyr("LRCLIB"))).toString())
        LyricsStore(dir, io, { _, _ -> asked++; lyr("x") }).follow(state())
        drain(io)
        assertEquals(1, asked)
        io.shutdown(); dir.deleteRecursively()
    }

    /** User 12-20 "웹 출처에 벅스 지우라니까": lyrics Bugs gave or filled, kept from before, are looked up again (current rule too). */
    @Test fun keptBugsLyricsAreLookedUpAgain() {
        for (src in listOf("Bugs · LRCLIB", "Bugs")) {
            val dir = Files.createTempDirectory("lyr_bugs").toFile()
            val io = Executors.newSingleThreadExecutor()
            keptFile(dir, t.id).writeText(org.json.JSONObject().put("at", System.currentTimeMillis()).put("r", lyricsRules())
                .put("lyrics", LyricsJson.to(lyr(src))).toString())
            var asked = 0
            LyricsStore(dir, io, { _, _ -> asked++; lyr("Namuwiki · LRCLIB") }).follow(state())
            drain(io)
            assertEquals(src, 1, asked)
            io.shutdown(); dir.deleteRecursively()
        }
        // (other sources are kept)
        val dir = Files.createTempDirectory("lyr_bugs").toFile()
        val io = Executors.newSingleThreadExecutor()
        keptFile(dir, t.id).writeText(org.json.JSONObject().put("at", System.currentTimeMillis()).put("r", lyricsRules())
            .put("lyrics", LyricsJson.to(lyr("Web · LRCLIB"))).toString())
        var asked = 0
        LyricsStore(dir, io, { _, _ -> asked++; null }).follow(state())
        drain(io)
        assertEquals("other sources are kept", 0, asked)
        io.shutdown(); dir.deleteRecursively()
    }

    // ---------------------------------------------------------------- item 18 (가사 매칭 속도)

    @Test fun q1TheSyncedLyricsShowBeforeTheTranslationIsFound() {
        val dir = Files.createTempDirectory("lyr_q1").toFile()
        val io = Executors.newSingleThreadExecutor()
        val synced = lyr(AppleTtml.NAME)
        val filled = synced.copy(lines = synced.lines.map { it.copy(trans = "줄") }, source = "yure.me · " + AppleTtml.NAME)
        val gate = java.util.concurrent.CountDownLatch(1)
        lateinit var store: LyricsStore
        store = LyricsStore(dir, io, { _, key -> store.early(key, synced); gate.await(); filled })
        store.follow(state())
        val until = System.currentTimeMillis() + 5000
        while (store.lyrics.value[t.id] !is LyricsFor.Found && System.currentTimeMillis() < until) Thread.sleep(5)
        assertEquals("the synced lyrics show while the page is still looked for", synced, (store.lyrics.value[t.id] as LyricsFor.Found).lyrics)
        gate.countDown()
        drain(io)
        assertEquals(filled, (store.lyrics.value[t.id] as LyricsFor.Found).lyrics)
        // (only what was found in the end is kept)
        assertEquals(filled, LyricsStore(dir, io, { _, _ -> null }).kept(t.id))
        io.shutdown(); dir.deleteRecursively()
    }

    private class Slow(override val id: String, val ms: Long, val r: Lyrics?) : SyncProvider {
        override val name = id
        override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? { Thread.sleep(ms); return r }
    }
    private fun synced(src: String, word: Boolean = false) = Lyrics(listOf(Line(1000, 3000, "line", if (word) listOf(Word(1000, 2000, "line")) else null),
        Line(4000, 6000, "two")), true, src, 207_000)

    @Test fun q2AppleByIsrcEndsTheWaitAtOnce() {
        val net = LyricsHttp { url, _, _ -> if (url == AppleTtml.ttmlUrl("JPR652100061")) javaClass.classLoader!!.getResourceAsStream("apple-ttml/ja-word.ttml")!!.readBytes().toString(Charsets.UTF_8) else null }
        val pick = SyncPick(listOf(AppleTtml(net), Slow("lrclib", 4000, synced("LRCLIB"))))
        val t0 = System.currentTimeMillis()
        val r = pick.find(LyricsQuery("Someone", "夜空", "", 225_000, key = "spotify:q2", isrc = "JPR652100061"), false, null, "spotify:q2")!!
        assertEquals(AppleTtml.NAME, r.source)
        assertTrue("not waited for LRCLIB: " + (System.currentTimeMillis() - t0) + " ms", System.currentTimeMillis() - t0 < 2000)
        assertEquals(LyricsTrail.What.CUT, LyricsTrail.of("spotify:q2")!!.first { it.source == "lrclib" }.what)
    }

    @Test fun q2AfterTheFirstFittingAnswerTheOthersGetAGraceOnly() {
        val io = Executors.newFixedThreadPool(3)
        val pick = SyncPick(listOf(Slow("a", 0, synced("A")), Slow("b", 150, synced("B", word = true)), Slow("c", 3000, synced("C", word = true))),
            waitMs = 5000, graceMs = 500)
        val t0 = System.currentTimeMillis()
        val r = pick.find(LyricsQuery("Vaundy", "花占い", "", 207_000), false)!!
        val took = System.currentTimeMillis() - t0
        assertEquals("a better answer inside the grace still wins", "B", r.source)
        assertTrue("the slow one is not waited for: $took ms", took < 1500)
    }

    @Test fun q2NeverLongerThanTheLimit() {
        val pick = SyncPick(listOf(Slow("a", 3000, synced("A"))), waitMs = 300, graceMs = 100)
        val t0 = System.currentTimeMillis()
        assertEquals(null, pick.find(LyricsQuery("A", "B", "", 207_000), false))
        assertTrue(System.currentTimeMillis() - t0 < 1500)
    }

    // ---------------------------------------------------------------- 12-24 "싱크가사 최우선이 애플이어야 하는데 자꾸 리릭플러스부터 잡냐"

    /** Apple as the picker knows it (its id), answering after [ms]; [sure]: its answer is this very recording's; [silent]: its server did not answer. */
    private inner class Apple(val ms: Long, val r: Lyrics?, val sure: Boolean = r != null, val silent: Boolean = false) : SyncProvider {
        @Volatile var asked = 0
        override val id = AppleTtml.ID
        override val name = AppleTtml.NAME
        override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? { asked++; Thread.sleep(ms); return r }
        override fun sure(q: LyricsQuery, l: Lyrics) = sure
        override fun noAnswer(q: LyricsQuery) = silent
    }
    private fun apple(word: Boolean = false) = synced(AppleTtml.NAME, word)
    private val lp = LyricsPrefs.SYNC[1]
    private fun q(key: String) = LyricsQuery("Vaundy", "花占い", "", 207_000, key = key)

    /** What [SyncPick.find] gives with [ids] in their order, and how long it took. */
    private fun picked(key: String, ids: List<String>?, vararg p: SyncProvider): Triple<Lyrics?, Long, SyncPick> {
        val pick = SyncPick(p.toList(), waitMs = 3000, graceMs = 200, topMs = 1000)
        val t0 = System.currentTimeMillis()
        return Triple(pick.find(q(key), false, ids, key), System.currentTimeMillis() - t0, pick)
    }

    @Test fun af1AppleFirstWinsWithLineSyncOverAnothersWordSync() {
        val (r, _, pick) = picked("spotify:af1", null, Apple(100, apple()), Slow(lp, 0, synced("LyricsPlus", word = true)))
        assertEquals(AppleTtml.NAME, r!!.source)
        assertEquals(LyricsTrail.What.USED, LyricsTrail.of("spotify:af1")!!.first { it.source == AppleTtml.ID }.what)
        assertEquals(false, pick.topMissed("spotify:af1"))
    }

    @Test fun af1ACoverFoundBySearchDoesNotWinOutright() {
        val (r, _, pick) = picked("spotify:af1b", null, Apple(0, apple(), sure = false), Slow(lp, 50, synced("LyricsPlus", word = true)))
        assertEquals("by the order of 12-05: word sync first", "LyricsPlus", r!!.source)
        assertEquals("it answered", false, pick.topMissed("spotify:af1b"))
    }

    @Test fun af1AppleMovedDownHasNoPrivilege() {
        val apple = Apple(600, apple())
        val (r, took, pick) = picked("spotify:af1c", listOf(lp, AppleTtml.ID), apple, Slow(lp, 0, synced("LyricsPlus")))
        assertEquals("LyricsPlus", r!!.source)
        assertTrue("not waited for past the grace: $took ms", took < 550)
        assertEquals(false, pick.topMissed("spotify:af1c"))
        assertEquals(null, pick.firstAlone(q("spotify:af1c"), false, listOf(lp, AppleTtml.ID), "spotify:af1c"))
    }

    @Test fun af2AppleIsWaitedForPastTheGrace() {
        val (r, took, _) = picked("spotify:af2", null, Apple(600, apple()), Slow(lp, 50, synced("LyricsPlus", word = true)), Slow("lrclib", 2500, synced("LRCLIB")))
        assertEquals(AppleTtml.NAME, r!!.source)
        assertTrue("its answer ends the wait: $took ms", took in 590..1500)
    }

    @Test fun af2AppleSayingNothingEndsTheWaitAsBefore() {
        val (r, took, pick) = picked("spotify:af2b", null, Apple(100, null), Slow(lp, 0, synced("LyricsPlus")), Slow("lrclib", 2500, synced("LRCLIB")))
        assertEquals("LyricsPlus", r!!.source)
        assertTrue("the others' grace only: $took ms", took < 900)
        assertEquals("nothing there is an answer", false, pick.topMissed("spotify:af2b"))
    }

    @Test fun af2NeverLongerThanTheFirstSourcesLimit() {
        val (r, took, pick) = picked("spotify:af2c", null, Apple(2800, apple()), Slow(lp, 50, synced("LyricsPlus")))
        assertEquals("LyricsPlus", r!!.source)
        assertTrue("$took ms", took in 990..2000)
        assertEquals(true, pick.topMissed("spotify:af2c"))
        assertEquals("the sheet says it did not answer", LyricsTrail.What.TIMEOUT, LyricsTrail.of("spotify:af2c")!!.first { it.source == AppleTtml.ID }.what)
        // its server down, said at once: the same
        val (_, soon, down) = picked("spotify:af2d", null, Apple(0, null, silent = true), Slow(lp, 0, synced("LyricsPlus")))
        assertEquals(true, down.topMissed("spotify:af2d"))
        assertTrue("$soon ms", soon < 900)
    }

    private val n1 = Track(TrackId.of(Source.SPOTIFY, "next1"), "Next", "Vaundy", durationMs = 200_000)
    private val n2 = Track(TrackId.of(Source.SPOTIFY, "next2"), "After", "Vaundy", durationMs = 200_000)
    private fun waitFound(store: LyricsStore, id: TrackId, ms: Long = 3000): Boolean {
        val until = System.currentTimeMillis() + ms
        while (store.lyrics.value[id] !is LyricsFor.Found && System.currentTimeMillis() < until) Thread.sleep(5)
        return store.lyrics.value[id] is LyricsFor.Found
    }

    @Test fun q3ThePlayingSongNeverWaitsBehindTheSongsAhead() {
        val dir = Files.createTempDirectory("lyr_q3").toFile()
        val io = Executors.newSingleThreadExecutor()
        val ahead = Executors.newSingleThreadExecutor()
        val gate = java.util.concurrent.CountDownLatch(1)
        // (the thread for the songs ahead is busy with a slow lookup)
        ahead.execute { gate.await() }
        val store = LyricsStore(dir, io, { q, _ -> lyr(q.title) }, aheadIo = ahead)
        store.follow(state(listOf(n1)))
        assertTrue("the playing song is found while the songs ahead wait", waitFound(store, t.id))
        assertTrue(store.lyrics.value[n1.id] is LyricsFor.Looking)
        // the song ahead plays now before its lookup started: started at once on the playing song's thread
        store.follow(PlayerState().withTrack(n1, PlayerState().palette, upNext = emptyList()))
        assertTrue(waitFound(store, n1.id))
        gate.countDown()
        drain(ahead); drain(io)
        io.shutdown(); ahead.shutdown(); dir.deleteRecursively()
    }

    @Test fun q3ASongSkippedPastStopsAfterItsSyncedLyricsAndIsLookedUpAgainLater() {
        val dir = Files.createTempDirectory("lyr_q3b").toFile()
        val io = Executors.newSingleThreadExecutor()
        val picked = java.util.concurrent.CountDownLatch(1)
        val skipped = java.util.concurrent.CountDownLatch(1)
        var filled = 0
        lateinit var store: LyricsStore
        store = LyricsStore(dir, io, { q, key ->
            val synced = lyr(AppleTtml.NAME)
            store.early(key, synced)
            if (q.title == t.title) { picked.countDown(); skipped.await() }
            if (store.stopped(key)) synced else { filled++; synced.copy(source = "yure.me · " + AppleTtml.NAME) }
        })
        store.follow(state())
        picked.await()
        store.follow(PlayerState().withTrack(n2, PlayerState().palette, upNext = emptyList()))
        skipped.countDown()
        drain(io)
        assertEquals("only the song now playing went on to its translation", 1, filled)
        // the song plays again: what was found shows at once and it is looked up again to the end
        var asked = 0
        val again = LyricsStore(dir, io, { _, _ -> asked++; lyr("yure.me · " + AppleTtml.NAME) })
        again.follow(state())
        drain(io)
        assertEquals(1, asked)
        assertEquals("yure.me · " + AppleTtml.NAME, (again.lyrics.value[t.id] as LyricsFor.Found).lyrics.source)
        io.shutdown(); dir.deleteRecursively()
    }

    @Test fun q5TwoSongsAheadAreLookedUp() {
        val dir = Files.createTempDirectory("lyr_q5").toFile()
        val io = Executors.newSingleThreadExecutor()
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val n3 = Track(TrackId.of(Source.SPOTIFY, "next3"), "Third", "Vaundy", durationMs = 200_000)
        val store = LyricsStore(dir, io, { q, _ -> asked += q.title; lyr(q.title) })
        store.follow(state(listOf(n1, n2, n3)))
        drain(io)
        assertEquals(listOf(t.title, n1.title, n2.title), asked.toList())
        io.shutdown(); dir.deleteRecursively()
    }

    // (Q4, a fill source's pages fetched three at a time and read in order: core/siren-lyrics, find/web.rs)

    @Test fun q6TheSourceSheetAndTheSelfTestHaveTheTimes() {
        val pick = SyncPick(listOf(Slow("a", 120, synced("A")), Slow("b", 0, null)), waitMs = 2000, graceMs = 300)
        pick.find(LyricsQuery("Vaundy", "花占い", "", 207_000, key = "spotify:q6"), false, null, "spotify:q6")
        val steps = LyricsTrail.of("spotify:q6")!!
        assertTrue(steps.toString(), steps.first { it.source == "a" }.ms >= 100)
        assertTrue(steps.toString(), steps.first { it.source == "b" }.ms >= 0)
        // (a lookup's first lyrics and its end)
        val dir = Files.createTempDirectory("lyr_q6").toFile()
        val io = Executors.newSingleThreadExecutor()
        lateinit var store: LyricsStore
        store = LyricsStore(dir, io, { _, key -> store.early(key, lyr("A")); Thread.sleep(50); lyr("A").copy(lines = listOf(Line(1000, 3000, "line", trans = "줄"))) })
        store.follow(state())
        drain(io)
        val line = LyricsStore.Times.text().lines().last()
        assertTrue(line, line.startsWith(t.title + ": first ") && line.endsWith("(translation)"))
        io.shutdown(); dir.deleteRecursively()
    }

    /**
     * b106, user 12-13 "유튜브 풀백에 대해서 번역 가사가 안붙는 경향이 있음": 폴백 모드's stand-in is a YouTube Music song under
     * YouTube Music's names (a romanised tail on the title, the artist in another spelling, no length off an album's
     * page). Its lyrics are the list's song's: asked for with that song's names, length and id, and kept under it, so
     * what was looked up ahead for the list's song (its translation with it) shows for the stand-in.
     */
    @Test fun aStandInsLyricsAreAskedForAndKeptAsTheListsSong() {
        val dir = Files.createTempDirectory("lyr_standin").toFile()
        val io = Executors.newSingleThreadExecutor()
        val stand = Track(TrackId.of(Source.YTM, "R48VvxBN78Q"), "死ぬか生きるか - Shinukaikiruka", "Yuki Chiba", "Shinukaikiruka", durationMs = 0)
        val list = Track(TrackId.of(Source.SPOTIFY, "shinu"), "死ぬか生きるか", "千葉雄喜", "億万長者", durationMs = 166_000)
        val asked = ArrayList<LyricsQuery>()
        val keys = ArrayList<String>()
        val s = LyricsStore(dir, io, { q, key -> asked += q; keys += key; lyr("yure.me · QQ Music") })
        s.asks = { if (it.id == stand.id) list else it }
        s.follow(PlayerState().withTrack(stand, PlayerState().palette))
        drain(io)
        assertEquals(listOf("千葉雄喜", "死ぬか生きるか", "億万長者"), asked.single().let { listOf(it.artist, it.title, it.album) })
        assertEquals(166_000L, asked.single().durationMs)
        assertEquals("the list's song's id, by which its ISRC is known", list.id.value, asked.single().key)
        assertEquals("the lookup runs under the playing track", stand.id.value, keys.single())
        assertEquals("shown for the playing track", "yure.me · QQ Music", (s.lyrics.value[stand.id] as LyricsFor.Found).lyrics.source)
        assertEquals("kept as the list's song's", "yure.me · QQ Music", s.kept(list.id)?.source)
        // (the next start, Spotify playing the song itself this time: what was kept, no lookup; and the other way round)
        var again = 0
        val s2 = LyricsStore(dir, io, { _, _ -> again++; lyr("x") })
        s2.asks = { if (it.id == stand.id) list else it }
        s2.follow(PlayerState().withTrack(list, PlayerState().palette))
        drain(io)
        s2.follow(PlayerState().withTrack(stand, PlayerState().palette))
        drain(io)
        assertEquals(0, again)
        assertEquals("yure.me · QQ Music", (s2.lyrics.value[stand.id] as LyricsFor.Found).lyrics.source)
        // (any other song is asked for as itself)
        val s3 = LyricsStore(Files.createTempDirectory("lyr_standin2").toFile(), io, { q, _ -> asked += q; lyr("x") })
        s3.asks = { if (it.id == stand.id) list else it }
        s3.follow(state())
        drain(io)
        assertEquals(t.id.value, asked.last().key)
        io.shutdown(); dir.deleteRecursively()
    }
}
