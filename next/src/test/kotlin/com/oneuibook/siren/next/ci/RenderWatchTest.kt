package com.oneuibook.siren.next.ci

import com.oneuibook.siren.next.lyrics.LyricsFor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** docs/STUTTER_ROUND5_PLAN.md W0: what the frame record says of the RenderThread, of Android's word on late frames, and of the phone. */
@RunWith(RobolectricTestRunner::class)
class RenderWatchTest {
    private val dir = File.createTempFile("task", "").apply { delete(); mkdirs() }
    @Before fun clean() { RenderWatch.clearForTest(); FrameStats.report(true) }
    @After fun back() { RenderWatch.clearForTest(); FrameStats.report(true); dir.deleteRecursively() }

    private fun thread(tid: Int, name: String, sched: String, stat: String = "", syscall: String? = null) = File(dir, "$tid").run {
        mkdirs()
        File(this, "comm").writeText("$name\n"); File(this, "schedstat").writeText("$sched\n")
        if (stat.isNotEmpty()) File(this, "stat").writeText(stat)
        if (syscall != null) File(this, "syscall").writeText("$syscall\n")
    }

    private fun stat(name: String, user: Int, kernel: Int, minor: Int, major: Int) =
        "77 ($name) S 1 2 3 0 -1 4194624 $minor 5 $major 6 $user $kernel 7 8 10 -10 40 0 1234 0 0"

    private fun wait(what: String, until: () -> Boolean) { val end = System.nanoTime() + 5_000_000_000L; while (!until() && System.nanoTime() < end) Thread.sleep(5); assertTrue(what, until()) }

    @Test fun theNumbersAreReadPastAnyName() {
        val s = RenderWatch.statOf(stat("a) R 9 (b", 41, 273, 18_400, 2))
        assertEquals(listOf('S', 18_400L, 2L, 41L, 273L), listOf(s.state, s.minor, s.major, s.user, s.kernel))
    }

    @Test fun aCallIsToldByItsNameAndWhatItIsOn() {
        fun at(s: String, link: String = "/dev/kgsl-3d0") = RenderWatch.placeOf(s, arm = true) { assertEquals("the file asked about", 0x4fL, it); RenderWatch.kindOf(link) }
        assertEquals("running", at("running"))
        assertEquals("ioctl kgsl-3d0", at("29 0x4f 0xc0 0x7f 0x0 0x0 0x0 0x7ff0 0x7fe0"))
        assertEquals("ioctl binder", at("29 0x4f 0x1 0x2 0x3 0x4 0x5 0x6 0x7", "/dev/binderfs/binder"))
        assertEquals("read sync_file", at("63 0x4f 0x1 0x2 0x3 0x4 0x5 0x6 0x7", "anon_inode:sync_file"))
        assertEquals("a common file has no name", "read file", at("63 0x4f 0x1 0x2 0x3 0x4 0x5 0x6 0x7", "/data/user/0/x/files/my song.flac"))
        assertEquals("no file: the number is an address", "futex", at("98 0x7f1234567890 0x89 0x0 0x0 0x0 0x0 0x7ff0 0x7fe0"))
        assertEquals("in no call", at("-1 0x7ff0 0x7fe0"))
        assertEquals("another machine's numbers", "call 16", RenderWatch.placeOf("16 0x4f 0x1 0x2 0x3 0x4 0x5 0x6 0x7", arm = false) { "?" })
    }

    @Test fun aLyricsWayIsLookedAtCloselyAndAnotherIsNot() {
        thread(10, "main", "5000000 0 1"); thread(77, "RenderThread", "100000000 1000000 9", stat("RenderThread", 10, 20, 500, 1), "29 0x4f 0x1 0x2 0x3 0x4 0x5 0x6 0x7")
        RenderWatch.tasks = dir; RenderWatch.mainThread = { "10" }
        RenderWatch.start()
        val lyrics = RenderWatch.Sum(); val other = RenderWatch.Sum()
        RenderWatch.began(lyrics, close = true)
        wait("it is looked at") { synchronized(lyrics) { lyrics.looks >= 3 } }
        thread(10, "main", "45000000 0 1"); thread(77, "RenderThread", "410000000 13000000 9", stat("RenderThread", 14, 47, 18_900, 1))
        RenderWatch.ends(lyrics, System.nanoTime())
        wait("it is over") { synchronized(lyrics) { lyrics.ways == 1 } }
        synchronized(lyrics) {
            assertEquals(listOf(310_000_000L, 12_000_000L), listOf(lyrics.ranNs, lyrics.waitedNs))
            assertEquals(listOf(40L, 270L, 18_400L, 0L), listOf(lyrics.userMs, lyrics.kernelMs, lyrics.minor, lyrics.major))
            assertEquals(mapOf("RenderThread" to 310_000_000L, "main" to 40_000_000L), lyrics.threads.toMap())
            assertEquals("the main thread over the same time", listOf(lyrics.spanNs, 40_000_000L, 0L), listOf(lyrics.mainSpanNs, lyrics.mainRanNs, lyrics.mainWaitedNs))
            lyrics.mainSpanNs = 420_000_000L
            lyrics.spanNs = 420_000_000L; lyrics.looks = 100; lyrics.where.clear()
            lyrics.where += mapOf("ioctl kgsl-3d0" to 61, "running" to 22, "futex" to 12, "ppoll" to 5)
        }
        assertEquals("    RenderThread: ran 310 of 420 ms (user 40, kernel 270), waited for a core 12, slept 98; page faults 18400 small, 0 large;" +
            " where: ioctl kgsl-3d0 61 %, running 22 %, futex 12 %, ppoll 5 % (100 looks)\n" +
            "    main thread: ran 40 of 420 ms, waited for a core 0\n" +
            "    threads at work, ms: RenderThread 310, main 40\n", RenderWatch.lines(lyrics))

        RenderWatch.began(other, close = false)
        Thread.sleep(20)
        thread(77, "RenderThread", "430000000 14000000 9")
        RenderWatch.ends(other, System.nanoTime())
        wait("it is over") { synchronized(other) { other.ways == 1 } }
        synchronized(other) { assertEquals(listOf(20_000_000L, 1_000_000L, 0L), listOf(other.ranNs, other.waitedNs, other.looks.toLong())); other.spanNs = 300_000_000L; other.mainSpanNs = 300_000_000L }
        assertEquals("    RenderThread: ran 20 of 300 ms, waited for a core 1, slept 279\n    main thread: ran 0 of 300 ms, waited for a core 0\n", RenderWatch.lines(other))
    }

    /**
     * The record of 2027-01-02: frames of 105 to 190 ms up to 1.4 s after folds and turns, all of it the RenderThread's, and nothing said whether it
     * worked or waited. It is looked at on past the end of the window's way, in no sum, and a frame is told where it was in its own time.
     */
    @Test fun aFrameAfterTheWindowsWayIsToldWhereTheRenderThreadWas() {
        thread(77, "RenderThread", "100000000 0 9", stat("RenderThread", 10, 20, 500, 1), "running")
        RenderWatch.tasks = dir
        RenderWatch.start()
        val s = RenderWatch.Sum()
        val t0 = System.nanoTime()
        RenderWatch.began(s, close = true, tail = 10_000_000_000L)
        wait("it is looked at") { synchronized(s) { s.looks >= 2 } }
        RenderWatch.ends(s, System.nanoTime())
        wait("it is over") { synchronized(s) { s.ways == 1 } }
        val looks = synchronized(s) { s.looks }; val over = System.nanoTime()
        wait("looked at after it") { RenderWatch.during(over, System.nanoTime()) != null }
        assertTrue(RenderWatch.during(over, System.nanoTime())!!.startsWith("running 100 % ("))
        synchronized(s) { assertEquals("in no sum", looks, s.looks) }
        assertEquals("before anybody looked", null, RenderWatch.during(t0 - 2_000_000L, t0 - 1_000_000L))
        // (the next movement ends it)
        val next = RenderWatch.Sum(); RenderWatch.began(next, close = false); RenderWatch.ends(next, System.nanoTime())
        wait("the next one's turn") { synchronized(next) { next.ways == 1 } }
    }

    @Test fun whatCannotBeReadIsSaidToBeSo() {
        thread(77, "RenderThread", "100 100 9")
        RenderWatch.tasks = dir
        RenderWatch.start()
        val s = RenderWatch.Sum()
        RenderWatch.began(s, close = true); Thread.sleep(20); RenderWatch.ends(s, System.nanoTime())
        wait("it is over") { synchronized(s) { s.ways == 1 } }
        assertTrue(RenderWatch.lines(s), RenderWatch.lines(s).contains("; not readable: syscall, stat"))
        File(dir, "77").deleteRecursively()
        val none = RenderWatch.Sum()
        RenderWatch.began(none, close = false); RenderWatch.ends(none, System.nanoTime())
        wait("it is over") { synchronized(none) { none.ways == 1 } }
        assertEquals("    RenderThread: RenderThread not readable\n", RenderWatch.lines(none))
    }

    /** docs/PROGRESS.md "그래픽 확인", E3: what one way could not read is in no average of the others. */
    @Test fun aReadThatFailedIsInNoAverage() {
        RenderWatch.tasks = dir
        RenderWatch.start()
        val s = RenderWatch.Sum(); var n = 0
        fun way(during: () -> Unit) { RenderWatch.began(s, close = true); Thread.sleep(40); during(); RenderWatch.ends(s, System.nanoTime()); n++; wait("way $n is over") { synchronized(s) { s.ways == n } } }
        thread(77, "RenderThread", "100000000 0 9", stat("RenderThread", 10, 20, 500, 0))
        way { thread(77, "RenderThread", "110000000 0 9", stat("RenderThread", 11, 20, 900, 0)) }
        val span = synchronized(s) { s.closeNs }
        // (its `stat` is gone: what it ran is told, its faults and its halves are not)
        File(dir, "77/stat").delete()
        way { thread(77, "RenderThread", "120000000 0 9") }
        synchronized(s) {
            assertEquals(listOf<Any>(2, 1, 0, 20_000_000L, 400L, span), listOf<Any>(s.ways, s.closeWays, s.unread, s.ranNs, s.minor, s.closeNs))
            assertTrue(s.spanNs > span)
        }
        assertTrue(RenderWatch.shares(s), "; faults a way 400" in RenderWatch.shares(s) && RenderWatch.shares(s).endsWith("; not readable: syscall, stat"))
        // (nothing of it can be read: it is counted, and in no sum)
        File(dir, "77/schedstat").delete()
        val whole = synchronized(s) { s.spanNs }
        way { }
        synchronized(s) { assertEquals(listOf<Any>(3, 1, 20_000_000L, whole), listOf<Any>(s.ways, s.unread, s.ranNs, s.spanNs)) }
        assertTrue(RenderWatch.shares(s), "; faults a way 400" in RenderWatch.shares(s) && RenderWatch.shares(s).endsWith("schedstat (1 of 3 ways left out)"))
        assertTrue("together as apart", RenderWatch.shares(RenderWatch.joined(listOf(s, RenderWatch.Sum()))) == RenderWatch.shares(s))
        val none = RenderWatch.Sum().apply { ways = 2; spanNs = 100L; ranNs = 50L; dark += "stat" }
        assertEquals("no faults where none were read", "ran 50 %, waited for a core 0, slept 50; not readable: stat", RenderWatch.shares(none))
    }

    /** How often a read failed stands by itself, each kind out of its own number; the main thread's time is left out like the other's. */
    @Test fun whatWasLeftOutIsCounted() {
        RenderWatch.tasks = dir; RenderWatch.mainThread = { "10" }
        RenderWatch.start()
        val s = RenderWatch.Sum(); var n = 0
        fun way(during: () -> Unit) { RenderWatch.began(s, close = true); Thread.sleep(40); during(); RenderWatch.ends(s, System.nanoTime()); n++; wait("way $n is over") { synchronized(s) { s.ways == n } } }
        thread(10, "main", "5000000 0 1"); thread(77, "RenderThread", "100000000 0 9", stat("RenderThread", 10, 20, 500, 0), "running")
        way { thread(10, "main", "25000000 1000000 1") }
        assertTrue("all was read", "left out" !in RenderWatch.lines(s))
        val span = synchronized(s) { s.mainSpanNs }
        File(dir, "10/schedstat").delete(); File(dir, "77/stat").delete()
        way { thread(10, "main", "9000000000 0 1") }
        synchronized(s) { assertEquals(listOf<Any>(span, 20_000_000L, 1_000_000L, 1, 1), listOf<Any>(s.mainSpanNs, s.mainRanNs, s.mainWaitedNs, s.mainUnread, s.closeUnread)) }
        assertEquals("    left out, not read: main thread 1 of 2 ways, stat 1 of 2, other threads 1", RenderWatch.lines(s).trimEnd().lines().last())
        assertEquals("together as apart", RenderWatch.lines(s), RenderWatch.lines(RenderWatch.joined(listOf(s, RenderWatch.Sum()))))
        assertEquals("main and the watching itself, in a line", " | main thread ran 25 %, waited for a core 1 | this watching ran 2.0 %",
            RenderWatch.others(RenderWatch.Sum().apply { ways = 1; spanNs = 100_000_000L; mainSpanNs = 100_000_000L; mainRanNs = 25_000_000L; mainWaitedNs = 1_000_000L; threads["siren-render"] = 2_000_000L }))
        assertEquals("", RenderWatch.others(RenderWatch.Sum()))
    }

    /** The diagnosis' pair: with the watching off nothing is read, and the next movement is watched again. */
    @Test fun turnedOffItReadsNothing() {
        RenderWatch.tasks = dir; RenderWatch.start()
        thread(77, "RenderThread", "100 100 9")
        val none = RenderWatch.Sum(); val some = RenderWatch.Sum()
        RenderWatch.off = true
        RenderWatch.began(none, close = true); RenderWatch.ends(none, System.nanoTime()); Thread.sleep(100)
        synchronized(none) { assertEquals(listOf(0, 0, 0), listOf(none.ways, none.looks, none.looksUnread)) }
        assertEquals("not looked at", RenderWatch.shares(none))
        RenderWatch.off = false
        RenderWatch.began(some, close = false); RenderWatch.ends(some, System.nanoTime())
        wait("it is over") { synchronized(some) { some.ways == 1 } }
    }

    /** A menu that opens while the player moves has its line, and the player keeps its watch; alone it is watched itself. */
    @Test fun aMenuBesideAMovementTakesNothingFromIt() {
        RenderWatch.tasks = dir; RenderWatch.mainThread = { null }; RenderWatch.start()
        thread(77, "RenderThread", "100 100 9")
        fun render(name: String) = FrameStats.movesLine().lines().let { l -> l.drop(l.indexOfFirst { it.startsWith("  $name") } + 1).takeWhile { !Regex("  \\S.*").matches(it) }.any { "RenderThread: ran" in it } }
        val p = FrameStats.moveBegan("player open")
        val m = FrameStats.besideBegan("menu open"); Thread.sleep(20); FrameStats.moveEnded(m)
        Thread.sleep(20); FrameStats.moveEnded(p)
        wait("the player's was watched") { render("player open") }
        assertTrue(FrameStats.movesLine(), "  menu open x1: " in FrameStats.movesLine() && !render("menu open"))
        FrameStats.moveEnded(FrameStats.besideBegan("song change, fade"))
        wait("alone it is") { render("song change, fade") }
        FrameStats.trial = "0 as it is"
        try { assertEquals("none of the diagnosis' business", 0L, FrameStats.besideBegan("sheet open")) } finally { FrameStats.trial = null; FrameStats.trialsGone() }
    }

    @Test fun whatAThreadRanIsItsOwnSinceTheWayBegan() {
        fun one(ran: Long?, made: Long = 5, name: String = "worker") = RenderWatch.One(name, made, ran)
        assertEquals("as ever", 30L, RenderWatch.ranSince(one(100), one(130)))
        assertEquals("made since", 40L, RenderWatch.ranSince(null, one(40)))
        assertEquals("there before, its count not read: not all it ever ran", 0L, RenderWatch.ranSince(one(null), one(9_000)))
        assertEquals("not read at the end", 0L, RenderWatch.ranSince(one(100), one(null)))
        assertEquals("another with its number, which ran longer than it", 400L, RenderWatch.ranSince(one(100), one(400, made = 90)))
        assertEquals("another name", 400L, RenderWatch.ranSince(one(100), one(400, name = "other")))
        assertEquals("when they were made is not told, but it ran less", 40L, RenderWatch.ranSince(one(100, made = -1), one(40, made = -1)))
        // (the name and the 22nd number of proc(5)'s line; without one, the name's own file)
        thread(12, "x", "70 0 1", stat("a) R 9 (b", 1, 2, 3, 4)); thread(13, "main", "80 0 1")
        RenderWatch.tasks = dir
        RenderWatch.one("12")!!.let { assertEquals(listOf("a) R 9 (b", 1234L, 70L), listOf<Any?>(it.name, it.made, it.ran)) }
        RenderWatch.one("13")!!.let { assertEquals(listOf("main", -1L, 80L), listOf<Any?>(it.name, it.made, it.ran)) }
    }

    /** The threads of [tasks] watched for as long as [during] takes, once it is looked at. */
    private fun watched(tasks: File, during: () -> Unit): RenderWatch.Sum {
        RenderWatch.clearForTest(); RenderWatch.tasks = tasks; RenderWatch.start()
        wait("it is there") { RenderWatch.renderThread() != null }
        val s = RenderWatch.Sum()
        RenderWatch.began(s, close = true)
        wait("it is looked at") { synchronized(s) { s.looks > 0 || s.dark.isNotEmpty() } }
        during()
        RenderWatch.ends(s, System.nanoTime())
        wait("it is over") { synchronized(s) { s.ways == 1 } }
        return s
    }

    /** A thread of this program's own, called as the phone's, doing [work] again and again. */
    private fun <T> ours(work: () -> Unit, then: (Thread) -> T): T {
        val go = java.util.concurrent.atomic.AtomicBoolean(true)
        val t = Thread({ while (go.get()) work() }, "RenderThread").apply { start() }
        try { return then(t) }
        // (the system has its thread a moment longer than Java has: the next one would have been looked for and this one found)
        finally { go.set(false); t.join(); RenderWatch.clearForTest(); wait("it is gone") { RenderWatch.renderThread() == null } }
    }

    private fun share(s: RenderWatch.Sum) = synchronized(s) { (s.ranNs + s.waitedNs) / s.spanNs.toFloat() }

    /**
     * This machine's own threads: one at work all the time and one asleep are told apart (Linux, as the phone). The one at work
     * is another program's. One of ours is made to stand still whenever Java stops its threads (to collect a full suite's
     * garbage: 0.73 of the time at work on GitHub, 0.13 with one collection after another), and is then truly not at work. The
     * phone's RenderThread is no thread of Java's and goes on.
     */
    @Test fun aThreadAtWorkAndOneAsleepAreToldApart() {
        if (!File("/proc/self/task").isDirectory) return
        val sh = File(dir, "RenderThread")
        java.nio.file.Files.createSymbolicLink(sh.toPath(), File("/bin/sh").toPath())
        val p = ProcessBuilder(sh.path, "-c", "echo $$; while :; do :; done").start()
        val works = try { share(watched(File("/proc/${p.inputStream.bufferedReader().readLine()}/task")) { Thread.sleep(600) }) } finally { p.destroyForcibly().waitFor() }
        val sleeps = ours({ Thread.sleep(1) }) { share(watched(File("/proc/self/task")) { Thread.sleep(200) }) }
        assertTrue("at work $works of the time, asleep $sleeps", works > 0.8f && sleeps < 0.5f)
    }

    /** What a thread is said to have run is what its own clock says, however busy the machine is and whatever stops the thread. */
    @Test fun whatIsSaidToHaveRunIsWhatTheThreadsOwnClockSays() {
        if (!File("/proc/self/task").isDirectory) return
        // (Android has no such thing, so it is not among the classes a test is compiled against)
        val java = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val clock = Class.forName("java.lang.management.ThreadMXBean").getMethod("getThreadCpuTime", Long::class.javaPrimitiveType)
        ours({ }) { t ->
            fun ran() = clock.invoke(java, t.id) as Long
            var within = 0L
            val before = ran()
            val s = watched(File("/proc/self/task")) { val from = ran(); wait("it works") { ran() - from > 200_000_000L }; within = ran() - from }
            val around = ran() - before
            // (`schedstat` is brought up to date with the system's tick, a hundredth of a second at most)
            val tick = 20_000_000L
            assertTrue("said ${s.ranNs}, its clock $within to $around", s.ranNs in within - tick..around + tick)
        }
    }

    @Test fun androidsWordGoesToTheMovementOfTheFrameWhicheverComesFirst() {
        val s = SystemJank.Sum()
        SystemJank.frame(5, listOf(s)); SystemJank.came(5, SystemJank.APP)
        SystemJank.came(6, SystemJank.COMPOSER); SystemJank.frame(6, listOf(s))
        SystemJank.frame(7, listOf(s)); SystemJank.came(7, 0)
        SystemJank.came(8, SystemJank.APP)
        assertEquals("app 1, composer 1, other 0 of 3", SystemJank.line(s))
        SystemJank.reset(); SystemJank.frame(8, listOf(s))
        assertEquals("a new record knows nothing of the old one's frames", 3, s.of)
        val m = FrameStats.began("lyrics open", 1_000_000_000L)
        FrameStats.countMoves(1_010_000_000L, LongArray(10), web = false, number = 40L); SystemJank.came(40, SystemJank.OTHER)
        FrameStats.ended(m, 1_300_000_000L)
        FrameStats.countMoves(2_010_000_000L, LongArray(10), web = false, number = 41L); SystemJank.came(41, SystemJank.APP)
        assertTrue(FrameStats.movesLine(), FrameStats.movesLine().contains("\n    the system says of late frames: app 0, composer 0, other 1 of 1\n"))
    }

    @Test fun theHeadSaysHowThingsStoodAndNothingOfTheSong() {
        val y = com.oneuibook.siren.next.lyrics.Lyrics(listOf(
            com.oneuibook.siren.next.lyrics.Line(0L, text = "secret words", trans = "비밀"), com.oneuibook.siren.next.lyrics.Line(10L, text = "more", pron = "모어")), synced = true)
        assertEquals("lyrics 2 lines, by the line, translated 1, pronunciation 1", Conditions.lyrics(LyricsFor.Found(y)))
        assertEquals(listOf("no lyrics", "lyrics looked for", "lyrics looked for"), listOf(LyricsFor.None, LyricsFor.Looking, null).map(Conditions::lyrics))
        assertEquals(listOf("system", "as the app", "serif", "a file", "another of the phone's"),
            listOf("system", "app", "serif", "file", "name:Gowun Batang").map(Conditions::font))
        PhoneMemory.clearForTest()
        assertEquals("memory: not read\n", PhoneMemory.line())
        PhoneMemory.told(PhoneMemory.Now(212, 5222, false))
        assertEquals("memory: graphics 212 MB, free 5.1 GB; most graphics 212 MB\n", PhoneMemory.line())
        PhoneMemory.told(PhoneMemory.Now(251, 5000, false)); PhoneMemory.told(PhoneMemory.Now(240, 1024, true))
        assertEquals("memory: graphics 212 MB, free 5.1 GB → graphics 240 MB, free 1.0 GB (LOW); most graphics 251 MB\n", PhoneMemory.line())
        PhoneMemory.reset()
        assertEquals("a new record goes on from the last", "memory: graphics 240 MB, free 1.0 GB (LOW); most graphics 240 MB\n", PhoneMemory.line())
        PhoneMemory.clearForTest()
    }

    @Test fun theReportHasTheNewLines() {
        OffScreen.reset()
        OffScreen.widgets { }
        val r = FrameStats.report(false)
        for (l in listOf("memory: ", "as it stands: ", "off the screen's thread: widgets drawn 1 times, 0 ms (0 on the screen's); clip players opened 0, let go 0")) assertTrue("$l\n$r", r.contains("\n$l"))
        FrameStats.report(true)
        assertTrue(OffScreen.line(), OffScreen.line().contains("widgets drawn 0 times"))
    }
}
