package com.oneuibook.siren.next.preview

import android.content.Context
import android.os.Looper
import com.oneuibook.siren.next.spotify.OpenPage
import com.oneuibook.siren.next.spotify.OpenReader
import com.oneuibook.siren.next.spotify.WebCatalog
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CopyOnWriteArrayList

/** The address of a song's public 30 seconds, asked of the hidden page of open.spotify.com: what is sent, and what is believed. */
@RunWith(RobolectricTestRunner::class)
class PreviewWebTest {
    private val id = "6dOtVTDdiauQNBQEDOtlAB"
    private val clip = "https://p.scdn.co/mp3-preview/" + "ab".repeat(20)
    private var answer: Pair<Int, String> = 200 to clip
    private val ran = CopyOnWriteArrayList<String>()
    private var made = 0

    private val reader = object : OpenReader() {
        init { prefs = RuntimeEnvironment.getApplication().getSharedPreferences("preview_web", Context.MODE_PRIVATE) }
        override fun there() = true
        override fun account() = false
        override fun open(): OpenPage {
            made++
            return object : OpenPage {
                override fun run(js: String, then: ((String?) -> Unit)?) {
                    if (then != null) return then("\"y\"")
                    ran += js
                    val a = Regex("""window\.__sirenP && window\.__sirenP\((.*)\)""").matchEntire(js)?.let { JSONArray("[${it.groupValues[1]}]") } ?: return
                    answered(a.getString(1), a.getInt(0), answer.first, answer.second)
                }
                override fun load(url: String) {}
                override fun close() {}
            }
        }
    }

    /** Asked on a worker thread, as the feed does, while the page's thread goes on. */
    private fun ask(track: String = id): WebCatalog.Preview? {
        var got: WebCatalog.Preview? = null
        val t = Thread { got = reader.preview(track) }.apply { start() }
        val end = System.nanoTime() + 20_000_000_000
        while (t.isAlive && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(2) }
        return got
    }

    @Test fun theAddressIsAskedByTheSongsIdAlone() {
        assertEquals(clip, ask()!!.url)
        assertEquals("ok", reader.previewNote)
        val js = ran.single { "__sirenP" in it }
        assertTrue(js, js.endsWith(",\"$id\")"))
        assertFalse("no address, token or cookie of ours", Regex("(?i)http|bearer|cookie|sp_dc").containsMatchIn(js))
        ask()
        assertEquals("the page is there already", 1, made)
    }

    @Test fun onlyThePublicClipsPlaceIsTaken() {
        for (bad in listOf("http://p.scdn.co/mp3-preview/" + "ab".repeat(20), "https://audio-ak-spotify-com.akamaized.net/audio/x", "https://p.scdn.co.evil.example/mp3-preview/a",
            "https://p.scdn.co/audio/" + "ab".repeat(20), "https://user@p.scdn.co/mp3-preview/a", "javascript:alert(1)", "file:///data/x")) {
            answer = 200 to bad
            assertNull(bad, ask()!!.url)
        }
        answer = 200 to ""
        assertNull("a song without one", ask()!!.url)
        assertEquals("none", reader.previewNote)
    }

    @Test fun aRefusalIsToldAndNothingButASongsIdIsSent() {
        answer = 404 to ""
        assertNull(ask())
        assertTrue(reader.previewNote!!, reader.previewNote!!.startsWith("404"))
        ran.clear()
        for (odd in listOf("", "short", "$id\");x(", "../$id", id + "x")) assertNull(ask(odd))
        assertTrue(ran.none { "__sirenP" in it })
        answer = 429 to ""
        ask(); ran.clear()
        assertNull("asked too often: left alone for a while", ask())
        assertTrue(ran.none { "__sirenP" in it })
    }
}
