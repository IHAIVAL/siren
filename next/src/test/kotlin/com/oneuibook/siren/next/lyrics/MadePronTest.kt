package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.core.ffi.NetRequest
import com.oneuibook.siren.next.core.ffi.TranslationFile
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Sing where no source gives a pronunciation (user 12-23 "싱도 무료번역으로 자동으로 붙일수 있지 않나?"): a machine's reading comes
 * after the lyrics, brings the Sing button with it, and never stands in a person's place. How its letters become Hangul
 * is the core's test (siren-lyrics, reading.rs).
 */
@RunWith(RobolectricTestRunner::class)
class MadePronTest {
    private val io = Executors.newSingleThreadExecutor()
    private val made = Executors.newSingleThreadExecutor()
    private val dir = Files.createTempDirectory("made_pron").toFile()
    private val t = Track(TrackId.of(Source.SPOTIFY, "1"), "Song", "A", durationMs = 180_000)
    /** The lines Google was asked for. */
    private val sent = Collections.synchronizedList(ArrayList<String>())
    private var answers = mapOf("夜の空" to "Yoru no sora", "君の声が" to "kimi no koe ga", "星" to "hoshi")

    private val kana = Line(1000, 3000, "ずっと", pron = "즛토")
    private val night = Line(4000, 6000, "夜の空")
    private val voice = Line(7000, 9000, "君の声が Hello")
    private fun lyrics(vararg l: Line) = Lyrics(l.toList(), true, "LRCLIB", 180_000)

    @After fun ownNetwork() { CoreNet.inPlace = null; io.shutdown(); made.shutdown() }

    /** Google's endpoint: every line it is asked for followed by its marker, as it answers. */
    private fun google(r: NetRequest): NetAnswer? {
        assertEquals("https://translate.googleapis.com/translate_a/single", r.url)
        val form = String(r.body!!).split('&').associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        assertEquals("rm", form["dt"])
        val lines = form["q"]!!.trim().split(Regex("\n\\[\\d{4}];\n?")).filter { it.isNotEmpty() }
        sent += lines
        val said = lines.mapIndexed { i, l -> "${answers[l] ?: return null} [%04d];".format(i) }.joinToString(" ")
        return NetAnswer(200, emptyList(), JSONArray().put(JSONArray().put(JSONArray().put(null).put(null).put(null).put(said))).toString().toByteArray())
    }

    private fun ExecutorService.drain() = submit {}.get()

    private fun store(found: Lyrics, kept: TranslationFile = TranslationFile.open(null, 100u), wanted: Boolean = true): LyricsStore {
        CoreNet.inPlace = CoreNet.madeUp(::google)
        val s = LyricsStore(dir, io, { _, _ -> found })
        s.onFound = MadePron(s, made, { kept }) { wanted }::add
        return s
    }

    private fun LyricsStore.play() { follow(PlayerState().withTrack(t, PlayerState().palette, upNext = emptyList())); io.drain() }
    private fun LyricsStore.shown() = (lyrics.value[t.id] as LyricsFor.Found).lyrics
    private fun Lyrics.captions() = LyricsTimeline.shown(this, sing = true, preview = false).map { it.caption }

    @Test fun singComesWithTheMachinesReading() {
        val found = lyrics(night, voice, night.copy(startMs = 10_000, endMs = 12_000))
        val gate = java.util.concurrent.CountDownLatch(1)
        val s = store(found)
        made.execute { gate.await() }
        s.play()
        assertEquals("the lyrics do not wait for it", found, s.shown())
        assertFalse("nothing to sing by yet", s.shown().hasPron)
        gate.countDown(); made.drain()
        assertTrue("the Sing button is there", s.shown().hasPron)
        assertEquals(listOf("요루노 소라", "키미노 코에가 Hello", "요루노 소라"), s.shown().captions())
        assertEquals("a line twice in the song is asked once, and nothing but Japanese", listOf("夜の空", "君の声が"), sent.toList())
        assertTrue("apart from what sources say", s.shown().lines.all { it.pron == null })
        // kept with the lyrics: the next start has it at once and asks nothing
        io.drain(); sent.clear()
        val next = store(lyrics())
        next.play(); made.drain()
        assertTrue(next.shown().hasPron)
        assertEquals(s.shown(), next.shown())
        assertEquals(emptyList<String>(), sent.toList())
    }

    @Test fun aPersonsPronunciationStaysAndIsTheOneShown() {
        val person = voice.copy(pron = "사람이 쓴 발음")
        val s = store(lyrics(kana, night, person))
        s.play(); made.drain()
        assertEquals("only the line without one is asked", listOf("夜の空"), sent.toList())
        assertEquals(listOf("즛토", "요루노 소라", "사람이 쓴 발음"), s.shown().captions())
        assertEquals(listOf("즛토", null, "사람이 쓴 발음"), s.shown().lines.map { it.pron })
        assertEquals(1, s.shown().pronMadeLines)
        // one that comes later (a lyric video read, a page linked) is shown over the machine's
        s.amend(t.id) { l -> l.copy(lines = l.lines.map { if (it.text == night.text) it.copy(pron = "사람") else it }) }
        assertEquals("사람", s.shown().captions()[1])
        assertEquals(0, s.shown().pronMadeLines)
    }

    @Test fun noAnswerLeavesTheLyricsAsTheyAreAndIsAskedAgain() {
        val kept = TranslationFile.open(null, 100u)
        val was = answers
        answers = emptyMap()
        val s = store(lyrics(kana, night), kept)
        s.play(); made.drain()
        assertEquals(lyrics(kana, night), s.shown())
        answers = was
        s.again(t); io.drain(); made.drain()
        assertEquals("요루노 소라", s.shown().captions()[1])
        // what it said is not asked for again, whatever becomes of the lyrics' file
        sent.clear()
        io.drain(); dir.listFiles()!!.forEach { it.delete() }
        s.again(t); io.drain(); made.drain()
        assertEquals("요루노 소라", s.shown().captions()[1])
        assertEquals(emptyList<String>(), sent.toList())
    }

    @Test fun nothingIsSentWhereItIsNotWanted() {
        store(lyrics(kana, night), wanted = false).run { play(); made.drain(); assertNull(shown().lines[1].pronMade) }
        dir.listFiles()!!.forEach { it.delete() }
        store(lyrics(Line(0, 1000, "月亮代表我的心"), Line(2000, 3000, "밤하늘"), Line(4000, 5000, "Hello"))).run { play(); made.drain(); assertFalse(shown().hasPron) }
        // (looked up ahead of time for a song that is not followed: read when it plays)
        dir.listFiles()!!.forEach { it.delete() }
        store(lyrics(kana, night)).run { ahead(t); made.drain() }
        assertEquals(emptyList<String>(), sent.toList())
    }
}
