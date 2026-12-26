package com.oneuibook.siren.next.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.share.ShareCard
import com.oneuibook.siren.next.share.TAG_SHARE
import com.oneuibook.siren.next.share.TAG_SHARE_GO
import com.oneuibook.siren.next.share.TAG_SHARE_KIND
import com.oneuibook.siren.next.share.TAG_SHARE_LINE
import com.oneuibook.siren.next.share.TAG_SHARE_NEXT
import com.oneuibook.siren.next.share.TAG_SHARE_OTHER
import com.oneuibook.siren.next.share.TAG_SHARE_SHOT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors

/**
 * Sharing pictures in the whole app (docs/LYRICS_SHARE_PLAN.md): a lyric line held opens the lines to choose from with that
 * one chosen, the last step has the finished pictures side by side, and a song's 공유 goes to the same step with its link
 * one tap away.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionShareTest : SmallMotionRig() {
    /** Each test by itself: the screens and frames an earlier one left are gone. */
    @Before fun alone() { Frames.fresh(); Frames.alone() }

    private fun tagged(p: String) = nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { it.startsWith("$p:") }?.let { it.substringAfter(':') to n } }
    private fun on(p: String) = tagged(p).filter { (_, n) -> n.config.getOrNull(SemanticsProperties.Selected) == true }.map { it.first }
    private fun off(tag: String) = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == tag }.config.getOrNull(SemanticsProperties.Disabled) != null
    private fun hit(tag: String, ms: Long = 700) { press(placeOf(tag)!!.let { it.cx to it.cy }); settle(ms) }
    private fun say(id: Int) { press(textAt(str(id))!!); settle(700) }
    private val up get() = placeOf(TAG_SHARE) != null

    /** The pictures are there to be shared. */
    private fun drawn() {
        var n = 0
        while (placeOf(TAG_SHARE_GO) == null || off(TAG_SHARE_GO)) { assertTrue("no pictures", n++ < 200); Thread.sleep(30); settle(100) }
    }

    /** What was handed to the phone's share sheet. */
    private fun sent(): Intent? {
        var i: Intent? = null
        for (n in 0 until 60) { i = shadowOf(app).nextStartedActivity; if (i != null) break; Thread.sleep(30); settle(100) }
        assertEquals(Intent.ACTION_CHOOSER, i?.action)
        return i!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
    }

    /** Down the lines until one answers the finger: how far down it is. */
    private fun first(what: (Float, Float) -> Boolean): Float {
        val b = lay().lyrics
        var y = b.t + 16f
        while (y < b.b - 16f) { if (what(b.l + 60f, y)) return y; y += 22f }
        throw AssertionError("no line answers")
    }

    private fun lyricsUp() {
        app.store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = 12_600)) }
        at(1f, 0f, 1f)
        repeat(20) { Thread.sleep(40); settle(200) }
        f.sent.clear()
    }

    @Test fun aLineHeldOpensWithThatLineAndTheRestOfThePageIsAsItWas() {
        start(); lyricsUp()
        val y = first { x, y -> hold(x, y); app.sharing != null }
        val job = app.sharing!!
        assertTrue(up)
        assertEquals(listOf("夜に駆ける 君の声が", "Second line of the song", "Third line"), job.lines.map { it.text })
        assertEquals(listOf("${job.at}"), on(TAG_SHARE_LINE))
        assertEquals("the finger's lift is no tap on the line", emptyList<String>(), f.sent.filter { "/seek" in it })
        back()
        assertFalse(up); assertNull(app.sharing)
        assertEquals("the lyrics are still up", 1f to 1f, motion.open.value to motion.lyrics.value)
        // a tap where it was held still goes to that line
        settle(900)
        tap(lay().lyrics.l + 60f, y)
        assertEquals(listOf(8_000, 12_000, 16_000)[job.at].let { "position_ms=$it" }, f.sent.firstOrNull { "/seek" in it }?.substringAfter('?')?.substringBefore('&'))
        assertNull(app.sharing)
        // a finger that moves on scrolls, held or not
        drag(lay().lyrics.l + 60f, y + 60f, lay().lyrics.l + 60f, y - 60f, steps = 60)
        assertNull(app.sharing)
        // with the controls gone a line is held as well
        motion.run(motion.controls, 0f); settle(900)
        first { x, yy -> hold(x, yy); app.sharing != null }
        back(); assertNull(app.sharing)
    }

    /** Lyrics without times: nothing to go to, but a line to hold. */
    @Test fun aLineWithoutATimeIsHeldToo() {
        start()
        val t = app.store.value.track!!
        val plain = Lyrics(listOf(Line(-1, 0, "作词 : Someone"), Line(-1, 0, "one plain line"), Line(-1, 0, "another plain line", trans = "다른 줄")), synced = false)
        app.lyrics = LyricsStore(java.io.File(app.cacheDir, "share_plain").apply { deleteRecursively(); mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> plain })
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.lyrics.lyrics.value[t.id] !is LyricsFor.Found && System.currentTimeMillis() < until) Thread.sleep(20)
        lyricsUp()
        val at = textAt("another plain line"); assertNotNull(at)
        tap(at!!.first, at.second)
        assertNull(app.sharing)
        hold(at.first, at.second)
        assertEquals(listOf("one plain line", "another plain line") to 1, app.sharing?.let { j -> j.lines.map { it.text } to j.at })
        assertEquals(listOf("1"), on(TAG_SHARE_LINE))
        back()
        textAt("作词 : Someone")?.let { hold(it.first, it.second) }
        assertNull("a credit is no lyric", app.sharing)
    }

    @Test fun linesThenAPictureThenOut() {
        start()
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val t = app.store.value.track!!
        val lines = List(11) { i -> ShareLine("line $i of the song", if (i % 2 == 0) "그 $i 번째 줄" else null) }
        app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, lines, 3); settle(900)
        assertEquals(listOf("3"), on(TAG_SHARE_LINE))
        // lines apart from each other, at most eight; one more is not taken, one off and there is room again
        for (i in listOf(0, 1, 4, 5, 7, 8, 9)) hit("$TAG_SHARE_LINE:$i", 200)
        assertEquals(listOf("0", "1", "3", "4", "5", "7", "8", "9"), on(TAG_SHARE_LINE))
        hit("$TAG_SHARE_LINE:6", 200)
        assertEquals(listOf("0", "1", "3", "4", "5", "7", "8", "9"), on(TAG_SHARE_LINE))
        for (i in listOf(0, 1, 3, 4, 8, 9)) hit("$TAG_SHARE_LINE:$i", 200)
        hit("$TAG_SHARE_LINE:2", 200)
        assertEquals(listOf("2", "5", "7"), on(TAG_SHARE_LINE))
        hit(TAG_SHARE_NEXT); drawn()
        // the three of them, one chosen; a tap chooses another
        assertEquals(listOf("cover", "page", "glass"), tagged(TAG_SHARE_SHOT).map { it.first })
        assertEquals(listOf("cover"), on(TAG_SHARE_SHOT))
        hit("$TAG_SHARE_SHOT:glass")
        assertEquals(listOf("glass"), on(TAG_SHARE_SHOT))
        // back to the lines as they were chosen, and on again
        back(); assertEquals(listOf("2", "5", "7"), on(TAG_SHARE_LINE))
        hit(TAG_SHARE_NEXT); drawn()
        hit(TAG_SHARE_OTHER); assertEquals(listOf("2", "5", "7"), on(TAG_SHARE_LINE))
        hit(TAG_SHARE_NEXT); drawn()
        assertEquals(listOf("glass"), on(TAG_SHARE_SHOT))
        // a story without the translation: what is sent is the picture that was shown
        say(R.string.share_story); press(textAt("✓ " + str(R.string.share_trans))!!); settle(300); drawn()
        shadowOf(app).clearNextStartedActivities()
        hit(TAG_SHARE_GO)
        val i = sent()!!
        assertEquals(Intent.ACTION_SEND to "image/png", i.action to i.type)
        assertEquals("${t.title} · ${t.artist}", i.getStringExtra(Intent.EXTRA_TEXT))
        assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val file = ShareProvider.fileFor(app, i.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)!!)!!
        val want = ShareCard.draw(ShareCard.plan(ShareCard.Look.GLASS, ShareCard.Size.STORY,
            ShareCard.Words(t.title, t.artist, listOf(2, 5, 7).map { ShareLine("line $it of the song") })), app.art.once(t, t.artUrl))
        val got = BitmapFactory.decodeFile(file.path)
        assertEquals(want.width to want.height, got.width to got.height)
        fun px(b: android.graphics.Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        assertTrue("the same picture", px(want).contentEquals(px(got)))
        settle(600)
        assertFalse("shared, it is gone", up)
        // the look shared last is the one chosen next time
        app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, lines, 0); settle(900)
        hit(TAG_SHARE_NEXT); drawn()
        assertEquals(listOf("glass"), on(TAG_SHARE_SHOT))
        back(); back(); assertFalse(up)
    }

    /** User 12-25: the lines as a silent film beside the still picture; the pictures play it in their places. */
    @Test fun lyricsAsAFilm() {
        start()
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val t = app.store.value.track!!
        val lines = List(3) { i -> ShareLine("line $i of the song") }
        app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, lines, 1); settle(900)
        hit(TAG_SHARE_NEXT); drawn()
        assertEquals(listOf("picture", "video"), tagged(TAG_SHARE_KIND).map { it.first })
        assertEquals("a still picture unless another was chosen", listOf("picture"), on(TAG_SHARE_KIND))
        hit("$TAG_SHARE_KIND:video"); drawn()
        assertEquals(listOf("video"), on(TAG_SHARE_KIND))
        assertEquals(listOf("cover", "page", "glass"), tagged(TAG_SHARE_SHOT).map { it.first })
        // (the choice is above the buttons, in the screen)
        val pill = tagged(TAG_SHARE_KIND).map { it.second.boundsInRoot }
        val go = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SHARE_GO }.boundsInRoot
        assertTrue("$pill $go", pill.all { it.left >= 0f && it.right <= act.window.decorView.width && it.bottom <= go.top })
        // all three move (they rest for two seconds between two rounds)
        for (l in listOf("cover", "page", "glass")) {
            val box = placeOf("$TAG_SHARE_SHOT:$l")!!
            val seen = List(4) { settle(900); look(box) }
            assertTrue(l, seen.drop(1).any { it.off(seen[0]) > 0f })
        }
        shadowOf(app).clearNextStartedActivities()
        // (there is no encoder here: the person is told, and the pictures are still there to be sent)
        hit(TAG_SHARE_GO)
        var n = 0
        while (textAt(str(R.string.share)) == null) { assertTrue("still making", n++ < 200); Thread.sleep(30); settle(100) }
        assertNull(shadowOf(app).nextStartedActivity)
        assertTrue(up)
        assertFalse(java.io.File(ShareProvider.dir(app), "lyrics.part").exists())
        // chosen last, chosen next time; Back goes on as before
        back(); back(); assertFalse(up)
        app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, lines, 1); settle(900)
        hit(TAG_SHARE_NEXT); drawn()
        assertEquals(listOf("video"), on(TAG_SHARE_KIND))
        hit("$TAG_SHARE_KIND:picture"); drawn()
        placeOf("$TAG_SHARE_SHOT:page")!!.let { b -> val a = look(b); settle(1_500); assertEquals("a picture stands still", 0f, a.off(look(b)), 0f) }
        hit(TAG_SHARE_GO)
        assertEquals("image/png", sent()!!.type)
        settle(600); assertFalse(up)
        // a song is a picture
        app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, link = "x"); settle(900); drawn()
        assertEquals(emptyList<String>(), tagged(TAG_SHARE_KIND).map { it.first })
        back(); assertFalse(up)
    }

    /** Every song has a tall Canvas, red all over; it comes once [waits] is run. [opened]: the videos played. */
    private inner class RedCanvas : AutoCloseable {
        private val kept = Triple(app.canvas, app.clips, Looks.canvas)
        val waits = java.util.concurrent.LinkedBlockingQueue<Runnable>()
        val opened = java.util.concurrent.CopyOnWriteArrayList<String>()
        private val dir = File(app.cacheDir, "share_clip").apply { deleteRecursively(); mkdirs() }
        private fun jpeg(f: File, w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).run { eraseColor(android.graphics.Color.RED); f.outputStream().use { compress(Bitmap.CompressFormat.JPEG, 90, it) } }

        init {
            Looks.setCanvas(app.browse.prefs, CanvasStore.Mode.ALWAYS)
            app.clips = object : ClipPlayers {
                override val needsSurface = false
                override fun make() = object : ClipPlayer {
                    override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) { opened += file.name; firstFrame() }
                    override fun play(on: Boolean) {}
                    override val durationMs = 300L
                    override fun release() {}
                }
                override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = null
            }
            app.canvas = CanvasStore(File(dir, "canvas"), { waits.put(it) }, { CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") }, { CanvasStore.Mode.ALWAYS }, { false },
                fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK }, strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) },
                judge = { null }, firstPicture = { _, b -> jpeg(b, 405, 720) }, recordFile = File(dir, "canvas.json"), spotifyOf = { "4uLU6hMCjMI75M1A2tKUQC" })
        }

        override fun close() { app.canvas = kept.first; app.clips = kept.second; Looks.setCanvas(app.browse.prefs, kept.third) }
    }

    /** The clip's own red in picture [l], [down] of its height from its top. */
    private fun red(l: String, down: Float = 0.25f, at: Float = 0.5f) = look(placeOf("$TAG_SHARE_SHOT:$l")!!).b.let { b -> b.getPixel((b.width * at).toInt(), (b.height * down).toInt()) }
        .let { p -> assertTrue("$l: ${Integer.toHexString(p)}", android.graphics.Color.red(p) > 80 && android.graphics.Color.green(p) < 60) }

    /** docs/SHARE_CLIP_PLAN.md 6: a song that has a clip can be shared as a film of it, one that has none is as before. */
    @Test fun aSongWithItsClip() {
        start()
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val t = app.store.value.track!!
        RedCanvas().use { r ->
            fun up(song: com.oneuibook.siren.next.state.Track = t) { app.sharing = ShareJob(song.title, song.artist, song.artUrl, song, link = "x", song = song); settle(900) }
            fun kinds() = tagged(TAG_SHARE_KIND).map { it.first }
            fun shots() = tagged(TAG_SHARE_SHOT).map { it.first }
            up(); drawn()
            // the pictures do not wait for the clip; once it is here there is a choice, and what stood goes on standing
            assertEquals(emptyList<String>(), kinds()); assertEquals(listOf("cover", "page", "glass"), shots())
            app.browse.prefs.edit().putString("share_look", "PAGE").apply()
            r.waits.poll(5, java.util.concurrent.TimeUnit.SECONDS)!!.run()
            var n = 0
            while (kinds().isEmpty()) { assertTrue("no choice", n++ < 100); Thread.sleep(30); settle(100) }
            assertEquals(listOf("picture"), on(TAG_SHARE_KIND)); assertEquals(listOf("cover", "page", "glass"), shots())
            assertEquals("a still picture opens no video", emptyList<String>(), r.opened)
            // a tall clip has two looks; it plays in the chosen one alone, over the first picture
            hit("$TAG_SHARE_KIND:video"); drawn()
            assertEquals(listOf("cover", "glass"), shots()); assertEquals(listOf("cover"), on(TAG_SHARE_SHOT))
            assertEquals(1, r.opened.size)
            for (l in shots()) { val p = look(placeOf("$TAG_SHARE_SHOT:$l")!!).b.let { b -> b.getPixel(b.width / 2, b.height / 4) }
                assertTrue("$l: the clip's own red: ${Integer.toHexString(p)}", android.graphics.Color.red(p) > 200 && android.graphics.Color.green(p) < 60) }
            // (there is no decoder here: the person is told, and nothing is sent or left behind)
            shadowOf(app).clearNextStartedActivities()
            hit(TAG_SHARE_GO)
            n = 0
            while (textAt(str(R.string.share)) == null) { assertTrue("still making", n++ < 200); Thread.sleep(30); settle(100) }
            assertNull(shadowOf(app).nextStartedActivity); assertTrue(up)
            assertFalse(File(ShareProvider.dir(app), "song.part").exists())
            hit("$TAG_SHARE_KIND:picture"); drawn()
            assertEquals(listOf("cover", "page", "glass"), shots())
            hit("$TAG_SHARE_KIND:video"); drawn()
            back(); assertFalse(up)
            // chosen last, it is what a song whose clip is at hand opens with; a song without one is a picture all the same
            up(); drawn()
            assertEquals(listOf("video"), on(TAG_SHARE_KIND)); assertEquals(listOf("cover", "glass"), shots())
            back(); assertFalse(up)
            Looks.setCanvas(app.browse.prefs, CanvasStore.Mode.OFF)
            up(); drawn()
            assertEquals(emptyList<String>(), kinds()); assertEquals(listOf("cover", "page", "glass"), shots())
            hit(TAG_SHARE_GO)
            assertEquals("image/png", sent()!!.type)
        }
    }

    /** docs/SHARE_SOUND_PLAN.md 7: the lines as a film are sung over the song's own clip, whatever plays the song. */
    @Test fun lyricsOverTheSongsClip() {
        start()
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val t = app.store.value.track!!
        val lines = List(3) { i -> ShareLine("line $i of the song") }
        RedCanvas().use { r ->
            fun shots() = tagged(TAG_SHARE_SHOT).map { it.first }
            app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, lines, 1, song = t); settle(900)
            hit(TAG_SHARE_NEXT); drawn()
            // still pictures are as they were, and nothing is looked for
            Thread.sleep(200); settle(300)
            assertEquals(0, r.waits.size); assertEquals(listOf("picture"), on(TAG_SHARE_KIND))
            hit("$TAG_SHARE_KIND:video"); drawn()
            assertEquals("the films do not wait for the clip", emptyList<String>(), r.opened)
            r.waits.poll(5, java.util.concurrent.TimeUnit.SECONDS)!!.run()
            var n = 0
            while (r.opened.isEmpty()) { assertTrue("no clip", n++ < 200); Thread.sleep(30); settle(100) }
            drawn()
            // all three looks over the clip, the chosen one playing it, and the lines move in each
            assertEquals(listOf("cover", "page", "glass"), shots()); assertEquals(listOf("cover"), on(TAG_SHARE_SHOT))
            assertEquals(1, r.opened.size)
            for (l in shots()) {
                red(l, 0.06f, 0.9f)
                val box = placeOf("$TAG_SHARE_SHOT:$l")!!
                val seen = List(4) { settle(900); look(box) }
                assertTrue(l, seen.drop(1).any { it.off(seen[0]) > 0f })
            }
            // (there is no decoder here: the person is told, and nothing goes)
            shadowOf(app).clearNextStartedActivities()
            hit(TAG_SHARE_GO)
            n = 0
            while (textAt(str(R.string.share)) == null) { assertTrue("still making", n++ < 200); Thread.sleep(30); settle(100) }
            assertNull(shadowOf(app).nextStartedActivity); assertTrue(up)
            assertFalse(File(ShareProvider.dir(app), "lyrics.part").exists())
            // a picture is the one without the clip
            hit("$TAG_SHARE_KIND:picture"); drawn()
            hit(TAG_SHARE_GO)
            assertEquals("image/png", sent()!!.type)
        }
    }

    @Test fun aSongsPicturesAndItsLinkInOneTap() {
        start()
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val m = app.browse
        m.open(Route.Shared(null)); settle(900)
        val depth = m.stack().size
        val song = BrowseItem("track", "s1", "spotify:track:$ID", "Paper Moon", subtitle = "Made Up Band", image = "https://i.scdn.co/image/s1", albumUri = "spotify:album:a1", artistUri = "spotify:artist:r1")
        val link = "Paper Moon · Made Up Band\nhttps://open.spotify.com/track/$ID"
        m.menu.open(song); settle(900)
        shadowOf(app).clearNextStartedActivities()
        say(R.string.share)
        assertTrue(up); assertNull("nothing is sent before a tap", shadowOf(app).nextStartedActivity)
        assertNull("no lines to choose", placeOf(TAG_SHARE_NEXT))
        // the link does not wait for the pictures
        hit(TAG_SHARE_OTHER)
        sent()!!.let { i -> assertEquals(Triple(Intent.ACTION_SEND, "text/plain", link), Triple(i.action, i.type, i.getStringExtra(Intent.EXTRA_TEXT))); assertNull(i.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)) }
        settle(600); assertFalse(up)
        // one of the pictures, with the link beside it
        assertTrue(ItemMenu.share(act, song)); settle(900); drawn()
        assertEquals(listOf("cover", "page", "glass"), tagged(TAG_SHARE_SHOT).map { it.first })
        hit("$TAG_SHARE_SHOT:page"); hit(TAG_SHARE_GO)
        sent()!!.let { i ->
            assertEquals(Triple(Intent.ACTION_SEND, "image/png", link), Triple(i.action, i.type, i.getStringExtra(Intent.EXTRA_TEXT)))
            assertTrue(ShareProvider.fileFor(app, i.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)!!)!!.length() > 0)
        }
        settle(600); assertFalse(up)
        // Back takes the pictures away and nothing under them
        assertTrue(ItemMenu.share(act, song)); settle(900); assertTrue(up)
        back(); assertFalse(up); assertEquals(depth, m.stack().size)
        // an album and a playlist go the same way; without a cover there is no look made of one; an artist is a link as before
        for (it in listOf(BrowseItem("album", "a1", "spotify:album:$ID", "Garage Tapes", subtitle = "Made Up Band"), BrowseItem("playlist", "p1", "spotify:playlist:$ID", "Road"))) {
            assertTrue(ItemMenu.share(act, it)); settle(900); drawn()
            assertEquals(listOf("page", "glass"), tagged(TAG_SHARE_SHOT).map { s -> s.first })
            back(); assertFalse(up)
        }
        shadowOf(app).clearNextStartedActivities()
        assertTrue(ItemMenu.share(act, BrowseItem("artist", "r1", "spotify:artist:$ID", "Made Up Band"))); settle(600)
        assertNull(app.sharing); assertFalse(up)
        assertEquals("Made Up Band\nhttps://open.spotify.com/artist/$ID", sent()!!.getStringExtra(Intent.EXTRA_TEXT))
    }

    companion object {
        /** A Spotify id as they are: without one there is no link. */
        const val ID = "4iV5W9uYEdYUVa79Axb7Rh"
    }
}
