package com.oneuibook.siren.next.pregen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.state.PlayerState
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit

/**
 * Liked songs made ready ahead (old PregenTest, user 2026-12-02): the per-song state, mirrors made into their own folder
 * and read by the player, what a song's lyrics lack, and a run over the liked songs.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PregenTest {
    private fun tmp() = java.nio.file.Files.createTempDirectory("pregen").toFile()

    @Test fun stateComesBackAsWritten() {
        val d = tmp()
        val st = LinkedHashMap<String, Pregen.Song>()
        st["spotify:a"] = Pregen.Song(123L, true, false, true, "https://i.scdn.co/image/a", 0, "T", "A", 200_000L)
        st["spotify:b"] = Pregen.Song()
        Pregen.writeState(d, st)
        val back = Pregen.readState(d)
        assertEquals(listOf("spotify:a", "spotify:b"), back.keys.toList())
        val a = back["spotify:a"]!!
        assertEquals(123L, a.lyricsAt); assertTrue(a.found); assertTrue(a.mirror)
        assertEquals("https://i.scdn.co/image/a", a.art); assertEquals("T", a.name); assertEquals(200_000L, a.durationMs)
        assertTrue(Pregen.isReady(a, true))
        assertFalse("lyrics not looked up yet", Pregen.isReady(back["spotify:b"]!!, false))
        assertFalse("a lyric video still to read", Pregen.isReady(Pregen.Song(1L, true, true), false))
        assertFalse("its mirror still to make", Pregen.isReady(Pregen.Song(1L, true, false), true))
    }

    private val direct = object : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() {}
        override fun shutdownNow() = mutableListOf<Runnable>()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    private fun cover(): ByteArray {
        val b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        Canvas(b).drawRect(0f, 0f, 200f, 200f, Paint().apply { shader = LinearGradient(0f, 0f, 200f, 200f, 0xFFE04060.toInt(), 0xFF3050C0.toInt(), Shader.TileMode.CLAMP) })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Test fun mirrorsMadeAheadAreReadByThePlayer() {
        val cache = tmp(); val liked = tmp()
        val url = "https://i.scdn.co/image/abc"
        var builds = 0
        val store = TrackArtStore(cache, direct, direct, build = { c, cell -> if (cell == com.oneuibook.siren.next.look.MirrorCanvas.CELL) builds++; com.oneuibook.siren.next.look.MirrorCanvas.build(c, cell) }) { cover() }
        store.likedDir = liked
        assertTrue(store.ahead(url))
        assertEquals(1, builds)
        assertTrue(store.aheadBytes() > 0)
        // (there already: not made again)
        assertTrue(store.ahead(url)); assertEquals(1, builds)
        // the player reads it from the liked folder: the song shows whole at once, nothing made
        val player = TrackArtStore(cache, direct, direct, build = { c, cell -> if (cell == com.oneuibook.siren.next.look.MirrorCanvas.CELL) builds++; com.oneuibook.siren.next.look.MirrorCanvas.build(c, cell) }) { cover() }
        player.likedDir = liked
        val t = Track(TrackId("spotify:abc"), "T", "A", artUrl = url)
        player.follow(PlayerState(track = t))
        val art = player.ready.value[t.id]
        assertNotNull(art); assertTrue(art!!.whole); assertNotNull(art.sheet)
        assertEquals(1, builds)
        store.clearAhead()
        assertEquals(0L, store.aheadBytes())
    }

    // (user 2026-12-02, "싱크가사 못찾은놈, 정확한 번역 매치 못찾은 애들 모아서 알려줘")
    @Test fun whatASongsLyricsLack() {
        fun res(synced: Boolean, trans: String?, engine: String?) =
            Lyrics((0 until 4).map { Line(it * 1000L, 0, "夢の中で歌う声 $it", trans = trans) }, synced, "LRCLIB", transBy = engine)
        assertEquals(Pregen.GAP_LYRICS or Pregen.GAP_SYNC, Pregen.gapOf(null, true))
        assertEquals(0, Pregen.gapOf(res(true, "꿈속에서", null), true))
        assertEquals(Pregen.GAP_SYNC, Pregen.gapOf(res(false, "꿈속에서", null), true))
        assertEquals(Pregen.GAP_TRANS, Pregen.gapOf(res(true, null, null), true))
        assertEquals(Pregen.GAP_ENGINE or Pregen.GAP_SYNC, Pregen.gapOf(res(false, "꿈속에서", "google"), true))
        assertEquals("no translation wanted", 0, Pregen.gapOf(res(true, null, null), false))
        assertEquals("a Korean song needs none", 0, Pregen.gapOf(Lyrics(listOf(Line(0, 0, "한국어 가사 한 줄")), true), true))
    }

    private fun item(id: String) = JSONObject().put("track", JSONObject().put("id", id).put("name", "Song $id")
        .put("artists", JSONArray().put(JSONObject().put("name", "Artist")))
        .put("album", JSONObject().put("name", "Album").put("images", JSONArray().put(JSONObject().put("url", "https://i.scdn.co/image/$id").put("width", 640))))
        .put("duration_ms", 200_000))

    private open inner class Fake(override val dir: File, var liked: List<String>) : Pregen.Env {
        var online = true
        var logged = true
        val looked = ArrayList<String>()
        val mirrors = HashSet<String>()
        val dropped = ArrayList<String>()
        var time = 1_000_000_000L
        override fun loggedIn() = logged
        override fun network(byHand: Boolean) = online
        val pages = ArrayList<Int>()
        var wait = 0L
        val slept = ArrayList<Long>()
        override fun waitMs() = wait
        override fun likedPage(offset: Int): JSONObject? {
            pages += offset
            val a = JSONArray(); liked.drop(offset).take(50).forEach { a.put(item(it)) }
            return JSONObject().put("items", a).put("next", if (offset + 50 < liked.size) "more" else JSONObject.NULL)
        }
        override fun lyrics(t: Track): LyricsFor? {
            synchronized(looked) { looked += t.id.local }
            return if (t.id.local.startsWith("n")) LyricsFor.None
            else LyricsFor.Found(Lyrics(listOf(Line(0, 0, "한국어 가사 첫 줄"), Line(1000, 0, "한국어 가사 둘째 줄")), synced = !t.id.local.startsWith("p")))
        }
        override fun kept(id: String): Lyrics? = null
        override fun wantKo() = true
        override fun videoOn() = false
        override fun videoPending(id: String) = false
        override fun videoSettled(id: String) = true
        override fun videoRequest(t: Track) {}
        override fun videoPendingCount() = 0
        override fun mirror(url: String) = synchronized(mirrors) { mirrors.add(url); true }
        override fun mirrorBytes() = 0L
        override fun dropMirror(url: String) { synchronized(dropped) { dropped += url } }
        override fun sleep(ms: Long) { slept += ms }
        override fun now() = time
    }

    /**
     * 0.0.12 feedback B/D (home rows empty while Spotify asked to wait; this run read the whole liked list every six
     * hours, its pages back to back): the pages 1.5 s apart; the next run within a day with the same newest song reads
     * only the first page; no run reads anything during a wait.
     */
    @Test fun theLikedListIsNotReadWholeEveryRun() {
        val d = tmp()
        val env = Fake(d, (1..120).map { "x$it" })
        assertTrue(Pregen.run(env, byHand = false))
        assertEquals(listOf(0, 50, 100), env.pages)
        assertEquals(listOf(Pregen.PAGE_GAP_MS, Pregen.PAGE_GAP_MS), env.slept.filter { it == Pregen.PAGE_GAP_MS })
        env.pages.clear()
        env.time += 6 * 3600_000L
        assertTrue(Pregen.run(env, byHand = false))
        assertEquals("the kept list: only the first page asked", listOf(0), env.pages)
        assertEquals(120, Pregen.total)
        // a newly liked song on top: read again
        env.pages.clear()
        env.liked = listOf("new") + env.liked
        Pregen.run(env, byHand = false)
        assertEquals(listOf(0, 50, 100), env.pages)
        // while Spotify asks to wait nothing is asked
        env.pages.clear()
        env.wait = 60_000L
        assertFalse(Pregen.run(env, byHand = false))
        assertTrue(env.pages.isEmpty())
        assertEquals(Pregen.STOP_LIST, Pregen.stopped)
    }

    @Test fun aRunMakesEveryLikedSongReadyAndCarriesOn() {
        val d = tmp()
        val env = Fake(d, listOf("a", "p", "n") + (1..60).map { "x$it" })
        assertTrue(Pregen.run(env, byHand = false))
        assertEquals(63, Pregen.total)
        assertEquals("every song once, across the pages", 63, env.looked.toSet().size)
        assertEquals(63, env.mirrors.size)
        val st = Pregen.readState(d)
        assertEquals(Pregen.GAP_SYNC, st.getValue("spotify:p").gap)
        assertEquals(Pregen.GAP_LYRICS or Pregen.GAP_SYNC, st.getValue("spotify:n").gap)
        assertEquals(listOf("spotify:n", "spotify:p"), Pregen.gaps(d).map { it.id }.sorted())
        assertEquals(63, Pregen.ready)
        // (2.0.0 b68 item 31: Settings' list of what was made ahead, per song)
        val made = Pregen.made(d).associateBy { it.id }
        assertEquals(63, made.size)
        assertEquals(true, made.getValue("spotify:a").lyrics)
        assertEquals(false, made.getValue("spotify:n").lyrics)
        assertTrue(made.getValue("spotify:a").mirror)
        assertEquals("https://i.scdn.co/image/a", made.getValue("spotify:a").art)
        assertEquals("Song a", made.getValue("spotify:a").name)

        // again: nothing looked up twice; a song no longer liked goes with its mirror
        env.looked.clear()
        env.liked = env.liked - "a"
        assertTrue(Pregen.run(env, byHand = false))
        assertTrue(env.looked.isEmpty())
        assertEquals(listOf("https://i.scdn.co/image/a"), env.dropped)
        assertNull(Pregen.readState(d)["spotify:a"])

        // a week later the song without lyrics is looked up again, only it
        env.time += Pregen.NONE_RETRY_MS + 1
        assertTrue(Pregen.run(env, byHand = false))
        assertEquals(listOf("n"), env.looked)
    }

    /** Speed plan S2-3: while the app is on screen the songs are made one at a time; off screen, several at once. */
    @Test fun onScreenOneSongAtATime() {
        fun most(screen: Boolean): Int {
            val now = java.util.concurrent.atomic.AtomicInteger(0)
            val top = java.util.concurrent.atomic.AtomicInteger(0)
            val env = object : Fake(tmp(), (1..24).map { "x$it" }) {
                override fun onScreen() = screen
                override fun lyrics(t: Track): LyricsFor? {
                    val n = now.incrementAndGet()
                    top.accumulateAndGet(n) { a, b -> maxOf(a, b) }
                    Thread.sleep(15)
                    now.decrementAndGet()
                    return super.lyrics(t)
                }
            }
            assertTrue(Pregen.run(env, byHand = false))
            assertEquals(24, Pregen.ready)
            return top.get()
        }
        assertEquals(1, most(screen = true))
        assertTrue("off screen, more than one worker", most(screen = false) > 1)
    }

    /**
     * 2.0.0 item 9, F1 ("어마무시하게 버벅이잖아"): a run in the background stops once Siren is on screen or plays, after the
     * songs it is on, and says why; one asked for in Settings goes on. The job waits for the device to be idle.
     */
    @Test fun aBackgroundRunStopsWhenSirenIsInUse() {
        // Siren comes into use at the third song looked up, whichever it is. (It was the song "x3": on a loaded CI machine
        // the worker given x3 could start late while the other three ran on through x12, b103 twice. An AtomicBoolean,
        // since the workers read it on their own threads. The bound below is unchanged.)
        val busy = java.util.concurrent.atomic.AtomicBoolean(false)
        val seen = java.util.concurrent.atomic.AtomicInteger(0)
        val env = object : Fake(tmp(), (1..40).map { "x$it" }) {
            override fun busy() = busy.get()
            override fun lyrics(t: Track): LyricsFor? {
                if (seen.incrementAndGet() >= 3) busy.set(true)
                return super.lyrics(t)
            }
        }
        assertFalse(Pregen.run(env, byHand = false))
        assertEquals(Pregen.STOP_BUSY, Pregen.stopped)
        assertTrue("stopped after the songs it was on: ${env.looked.size}", env.looked.size <= 3 + Pregen.WORKERS)
        env.looked.clear()
        assertTrue("asked for in Settings: on to the end", Pregen.run(env, byHand = true))
        assertEquals(40, Pregen.ready)
        val job = Pregen.builder(org.robolectric.RuntimeEnvironment.getApplication(), Pregen.JOB_SOON, true).build()
        assertTrue(job.isRequireDeviceIdle)
        assertTrue(job.isRequireCharging)
    }

    /**
     * 2.0.0 item 9, F2: a run in the background takes at most RUN_SONGS songs that need something, newest first, the rest
     * in the next runs; "지금 실행" takes all; at most CANVAS_PER_RUN Canvas clips are asked in a run.
     */
    @Test fun aBackgroundRunStartsSmall() {
        val d = tmp()
        val canvasAsked = java.util.Collections.synchronizedList(ArrayList<String>())
        val have = java.util.Collections.synchronizedSet(HashSet<String>())
        val env = object : Fake(d, (1..250).map { "x$it" }) {
            override fun canvasOn() = true
            override fun canvasKnown(id: String) = id in have
            override fun canvas(id: String): Boolean { canvasAsked += id; have += id; return true }
            override fun canvasFull() = false
        }
        assertFalse(Pregen.run(env, byHand = false))
        assertEquals(Pregen.STOP_MORE, Pregen.stopped)
        assertEquals(Pregen.RUN_SONGS, env.looked.size)
        assertEquals("the newest first", (1..Pregen.RUN_SONGS).map { "x$it" }.toSet(), env.looked.toSet())
        assertEquals(Pregen.CANVAS_PER_RUN, canvasAsked.size)
        // (F6: the self test's line says what the run took and why it stopped)
        val line = Pregen.lastRunLine!!
        assertTrue(line, line.startsWith("background: ") && line.contains("${Pregen.RUN_SONGS} needing work") &&
            line.contains("${Pregen.CANVAS_PER_RUN} clips asked") && line.endsWith("stopped: " + Pregen.STOP_MORE))
        env.looked.clear()
        assertTrue(Pregen.run(env, byHand = false))
        assertEquals("the rest in the next run", (Pregen.RUN_SONGS + 1..250).map { "x$it" }.toSet(), env.looked.toSet())
        assertEquals(2 * Pregen.CANVAS_PER_RUN, canvasAsked.size)
        // asked for in Settings: no song cap (a new list of 300)
        env.looked.clear()
        env.liked = (1..300).map { "y$it" }
        Pregen.run(env, byHand = true)
        assertEquals(300, env.looked.size)
    }

    @Test fun aRunStopsWithoutSignInOrNetwork() {
        val env = Fake(tmp(), listOf("a"))
        env.logged = false
        assertTrue(Pregen.run(env, false)); assertEquals(Pregen.STOP_LOGIN, Pregen.stopped)
        env.logged = true; env.online = false
        assertFalse(Pregen.run(env, false)); assertEquals(Pregen.STOP_NETWORK, Pregen.stopped)
        assertTrue(env.looked.isEmpty())
    }

    /**
     * Canvas O2 (docs/CANVAS_PLAN.md 10): a run fetches the liked songs' clips into the data folder, half a second
     * between the songs asked, nothing asked again for a song that has one or none; an unliked song's clip goes; at the
     * cap nothing more is fetched.
     */
    @Test fun aRunKeepsTheLikedSongsCanvasClips() {
        val d = tmp()
        val data = tmp()
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val store = com.oneuibook.siren.next.art.CanvasStore(File(d, "cache"), { it.run() },
            { u -> asked += u; com.oneuibook.siren.next.art.CanvasStore.Answer(if (u.endsWith("x3")) null else "https://canvaz.scdn.co/v/$u.mp4") },
            { com.oneuibook.siren.next.art.CanvasStore.Mode.WIFI }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(100)); com.oneuibook.siren.next.art.CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) },
            likedDir = File(data, "canvas_liked"), recordFile = File(data, "keep/canvas.json"))
        val gaps = java.util.Collections.synchronizedList(ArrayList<Long>())
        val env = object : Fake(d, listOf("x1", "x2", "x3")) {
            override fun canvasOn() = true
            override fun canvasKnown(id: String) = store.aheadKnown(id)
            override fun canvas(id: String) = store.ahead(id)
            override fun canvasFull() = store.aheadFull()
            override fun dropCanvas(id: String) = store.dropAhead(id)
            override fun sleep(ms: Long) { if (ms == Pregen.CANVAS_GAP_MS) gaps += ms }
        }
        assertTrue(Pregen.run(env, byHand = false))
        assertEquals(setOf("x1.mp4", "x2.mp4"), File(data, "canvas_liked").list()!!.toSet())
        assertEquals(3, asked.size)
        assertEquals(3, gaps.size)
        // (the next run: nothing asked; x3 was written down as none)
        Pregen.run(env, byHand = false)
        assertEquals(3, asked.size)
        // (x2 unliked, read on the next day's list: its clip goes)
        env.liked = listOf("x1", "x3")
        env.time += Pregen.LIST_KEEP_MS + 1
        Pregen.run(env, byHand = false)
        assertEquals(setOf("x1.mp4"), File(data, "canvas_liked").list()!!.toSet())
        // (at the cap: a new liked song is not fetched)
        java.io.RandomAccessFile(File(data, "canvas_liked/filler.mp4"), "rw").use { it.setLength(com.oneuibook.siren.next.art.CanvasStore.LIKED_CAP) }
        env.liked = listOf("x4", "x1", "x3")
        Pregen.run(env, byHand = false)
        assertFalse(File(data, "canvas_liked/x4.mp4").exists())
        assertEquals(3, asked.size)
    }
}
