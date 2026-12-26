package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.spotify.soloist.SoloistNow
import com.oneuibook.siren.next.spotify.soloist.SoloistNow.Status
import com.oneuibook.siren.next.state.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Soloist says, put together: the examples of Spotify's "WebSocket API" and what may be missing in them. */
class SoloistNowTest {
    private val at = 1747654321000
    private fun after(vararg said: String, from: SoloistNow = SoloistNow()) = said.fold(from) { n, t -> n.hears(t, at) }

    private val state = """{"type":"playback_state","status":"playing","audio_quality":{"tier":"lossless","source_bit_depth":24},
        "item":{"uri":"spotify:track:2JRo0gjbX4GrCqBYdRohoo","entity_type":"track","decorations":{"identity":{"name":"My Song"},
            "visual_identity":{"cover":[{"size":"small","url":"https://i.scdn.co/image/s"},{"size":"xlarge","url":"https://i.scdn.co/image/x"},{"size":"default","url":"https://i.scdn.co/image/d"},{"size":"large","url":"http://plain/l"}]},
            "parent":{"entity":{"uri":"spotify:album:al","decorations":{"identity":{"name":"My Album"}}}},
            "creators":[{"entity":{"uri":"spotify:artist:one","decorations":{"identity":{"name":"One"}}}},{"entity":{"uri":"spotify:artist:two","decorations":{"identity":{"name":"Two"}}}}],
            "playback":{"duration_ms":210000,"content_ratings":[]}}},
        "context":{"uri":"spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"},"position":{"position_ms":45000,"timestamp_ms":$at,"speed":1.0},
        "options":{"shuffle":true,"repeat":"context"},"volume":65,"is_active":true}"""

    @Test fun `the whole state is the web player's in its words`() {
        val n = after(state)
        assertEquals(true, n.loggedIn)
        val s = n.state(at + 3000)!!
        assertEquals(listOf<Any>(false, 48_000L, 210_000L, true, 1, "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"), listOf(s.paused, s.positionMs, s.durationMs, s.shuffle, s.repeatMode, s.contextUri))
        assertEquals(listOf("2JRo0gjbX4GrCqBYdRohoo", "spotify:track:2JRo0gjbX4GrCqBYdRohoo", "My Song", "My Album", "spotify:album:al"), listOf(s.trackId, s.trackUri, s.name, s.album, s.albumUri))
        assertEquals(listOf("One", "Two") to listOf("spotify:artist:one", "spotify:artist:two"), s.artists to s.artistUris)
        // (largest first, and none that would go over a plain connection)
        assertEquals(listOf("https://i.scdn.co/image/x" to 1000, "https://i.scdn.co/image/d" to 300, "https://i.scdn.co/image/s" to 64), s.images)
        // (it does not run past the song's end)
        assertEquals(210_000L, n.placeAt(at + 900_000))
    }

    @Test fun `the bar stands and goes on where the song does`() {
        val stopped = after(state).hears("""{"type":"playback_changed","status":"paused"}""", at + 5000)
        assertEquals(50_000L to true, stopped.state(at + 60_000)!!.let { it.positionMs to it.paused })
        val on = stopped.hears("""{"type":"playback_changed","status":"playing"}""", at + 60_000)
        assertEquals(52_000L to false, on.state(at + 62_000)!!.let { it.positionMs to it.paused })
        val sought = on.hears("""{"type":"position_sync","position":{"position_ms":100000,"timestamp_ms":${at + 70_000},"speed":1.0}}""", at + 70_100)
        assertEquals(101_000L, sought.placeAt(at + 71_000))
        // (while it loads the song is playing for the user, and does not move)
        val loads = sought.hears("""{"type":"playback_changed","status":"buffering"}""", at + 71_000)
        assertEquals(101_000L to false, loads.state(at + 75_000)!!.let { it.positionMs to it.paused })
    }

    @Test fun `the next song begins at its top, and has no quality until it is told`() {
        val queue = """{"type":"queue_changed","previous":[],"upcoming":[{"item":{"uri":"spotify:track:n1","decorations":{"identity":{"name":"Next"},"playback":{"duration_ms":1000}}}},{"item":{"uri":"spotify:track:n2"}},{"item":{"uri":"spotify:track:n3"}}]}"""
        val n = after(state, queue)
        assertEquals(listOf("n1", "n2"), n.state(at)!!.next.map { it.trackId })
        // (named without its decorations: they were told in the queue)
        val next = n.hears("""{"type":"track_changed","item":{"uri":"spotify:track:n1"}}""", at + 9000)
        val s = next.state(at + 9500)!!
        assertEquals(listOf<Any>("n1", "Next", 1000L, 500L), listOf(s.trackId, s.name, s.durationMs, s.positionMs))
        assertNull(next.quality())
        // (the same song again is no other one)
        assertEquals(n.quality(), n.hears("""{"type":"track_changed","item":{"uri":"spotify:track:2JRo0gjbX4GrCqBYdRohoo"}}""", at).quality())
        assertEquals("My Song", n.hears("""{"type":"track_changed","item":{"uri":"spotify:track:2JRo0gjbX4GrCqBYdRohoo"}}""", at).state(at)!!.name)
    }

    @Test fun `at the end of a list the last song stands`() {
        val idle = after(state).hears("""{"type":"playback_state","status":"idle","audio_quality":{"tier":"unknown","source_bit_depth":null},"item":null,"context":null,"position":null,"options":null,"is_active":true}""", at + 1000)
        val s = idle.state(at + 9000)!!
        assertEquals(listOf<Any>("My Song", true, 46_000L), listOf(s.name, s.paused, s.positionMs))
        assertNull(idle.quality())
    }

    @Test fun `playing elsewhere or signed out, there is nothing here`() {
        val n = after(state)
        assertNull(n.hears("""{"type":"device_changed","is_active":false,"active_device":{"name":"Phone"}}""", at).state(at))
        val out = n.hears("""{"type":"auth_state","logged_in":false,"is_active":false}""", at)
        assertEquals(false, out.loggedIn); assertNull(out.state(at))
        assertNull(SoloistNow().state(at)); assertNull(SoloistNow().loggedIn)
        assertEquals(Status.IDLE, SoloistNow().status)
    }

    @Test fun `what comes is said as it is`() {
        fun q(tier: String, bits: String = "null") = after(state, """{"type":"playback_state","status":"playing","audio_quality":{"tier":"$tier","source_bit_depth":$bits},"is_active":true}""").quality()
        assertEquals("FLAC 24bit/44.1kHz", q("lossless", "24")!!.steps().first())
        assertEquals("FLAC 16bit/44.1kHz", q("lossless", "16")!!.steps().first())
        assertTrue(q("lossless")!!.lossless)
        assertEquals("FLAC 44.1kHz", q("lossless")!!.steps().first())
        assertEquals(listOf(Quality("Vorbis", 320), Quality("Vorbis", 160), Quality("Vorbis", 96), Quality("Vorbis", 24)), listOf("very_high", "high", "normal", "low").map { q(it) })
        for (t in listOf("unknown", "", "something new")) assertNull(t, q(t))
        assertEquals("other", after("""{"type":"playback_state","audio_quality":{"tier":"vic.kim.fan"}}""").tierWord)
    }

    @Test fun `what can be asked of it and its own level are known, and change nothing else`() {
        val n = after(state.replace("\"volume\":65", "\"volume\":65,\"available_actions\":{\"pause\":{},\"skip_next\":{},\"seek\":{},\"vic.kim.fan\":{}}"))
        assertEquals(listOf("pause", "seek", "skip_next") to 65, n.actions to n.volume)
        val quieter = n.hears("""{"type":"volume_changed","volume":42}""", at + 5)
        assertEquals(42, quieter.volume)
        assertEquals(n, quieter.copy(volume = 65))
        assertEquals(emptyList<String>() to -1, SoloistNow().run { actions to volume })
    }

    @Test fun `what it does not know changes nothing`() {
        val n = after(state)
        for (t in listOf("hello", "{", "[]", """{"type":"something_new","status":"paused"}""", """{"type":"error","message":"command requires authentication"}""", """{"type":"volume_changed","volume":65}""",
            """{"type":"playback_changed","status":"dancing"}""", """{"type":"track_changed","item":null}""", """{"type":"position_sync"}""")) assertSame(t, n, n.hears(t, at + 5))
    }
}
