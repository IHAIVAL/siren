package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.WavFile
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.ffi.LabelPlace
import com.oneuibook.siren.next.desktop.ffi.SpotifyLabel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PcAppTest {
    @Before fun libraries() = Libraries.find()

    @Test fun `the phone's core answers here and hands over its sound`() {
        assertTrue(Regex("""\d+\.\d+\.\d+""").matches(coreVersion()))
        val f = File.createTempFile("siren", ".wav")
        try {
            writeTestWav(f.path)
            WavFile.open(f.path).use { w ->
                assertEquals(44_100u, w.info().sampleRate)
                assertTrue(w.read(4_410uL, 882u).any { it != 0.toByte() })
            }
        } finally { f.delete() }
    }

    private val dir: File = Files.createTempDirectory("siren").toFile()
    private val vault = PcVault(dir, { it.reversedArray() }, { it.reversedArray() })
    private val spotify = SpotifyPc(vault, "")
    @After fun clear() { dir.deleteRecursively() }

    @Test fun `only what it should be goes into the page's scripts`() {
        assertTrue(SpotifyPc.isClientId("0123456789abcdef0123456789ABCDEF"))
        assertFalse(SpotifyPc.isClientId("0123456789abcdef0123456789abcde"))
        assertFalse(SpotifyPc.isClientId("0123456789abcdef0123456789abcd')"))
        assertTrue(SpotifyPc.isUri("spotify:playlist:37i9dQZF1DX0XUsuxWHRQd"))
        assertFalse(SpotifyPc.isUri("spotify:track:x')"))
        assertFalse(SpotifyPc.isUri("spotify:track:../me"))
        assertTrue(SpotifyPc.isToken("AQD-_" + "a1".repeat(60)))
        assertFalse(SpotifyPc.isToken("a".repeat(40) + "'"))
    }

    @Test fun `the player's words become what the window shows`() {
        val s = spotify
        var started = 0
        s.started = { started++ }
        s.heard(listOf("signed-in"))
        assertEquals(SpotifyPc.Step.CONNECTING, s.step)
        s.heard(listOf("ready"))
        assertEquals(SpotifyPc.Step.READY, s.step)
        s.heard(listOf("state", "playing", "1200", "200000", "spotify:track:a", "Song", "Singer", "Album", "https://i.scdn.co/image/a"))
        assertEquals(SpotifyRow("spotify:track:a", "Song", "Singer", "Album", 200_000, "https://i.scdn.co/image/a"), s.now!!.song)
        assertTrue(s.now!!.playing)
        assertEquals(1, started)
        s.pause()
        assertFalse(s.now!!.playing)
        // (said before the pause reached the player)
        s.heard(listOf("position", "playing", "1300", "200000", "spotify:track:a", "Song", "Singer", "Album", ""))
        assertFalse(s.now!!.playing)
        s.heard(listOf("state", "paused", "1300", "200000", "spotify:track:a", "Song", "Singer", "Album", ""))
        // (played again, from the phone)
        s.heard(listOf("state", "playing", "1300", "200000", "spotify:track:a", "Song", "Singer", "Album", ""))
        assertTrue(s.now!!.playing)
        assertEquals(2, started)
    }

    @Test fun `a list arrives row by row, and a refusal says how long to wait`() {
        var got: List<SpotifyRow>? = null
        var more = false
        spotify.playlists(0) { r, m -> got = r.getOrThrow(); more = m }
        spotify.heard(listOf("row", "1", "spotify:playlist:a", "List", "Me", "", "0", "http://plain.example/a.jpg"))
        assertNull(got)
        spotify.heard(listOf("rows", "1", "80", "more"))
        assertEquals(listOf(SpotifyRow("spotify:playlist:a", "List", "Me", "", 0, "")), got)
        assertTrue(more)
        var refused: Throwable? = null
        spotify.liked(50) { r, _ -> refused = r.exceptionOrNull() }
        spotify.heard(listOf("rows-failed", "2", "429", "30", "429 "))
        assertEquals(30, (refused as SpotifyPc.ListFailed).waitS)
    }

    @Test fun `the sign-in is kept sealed, and forgotten when Spotify refuses it or at sign-out`() {
        val token = "AQ" + "x".repeat(100)
        spotify.signIn("0123456789abcdef0123456789abcdef")
        spotify.heard(listOf("keep", token))
        assertEquals(token, vault["spotify_refresh"])
        spotify.heard(listOf("error", "offline", "Failed to fetch"))
        assertEquals(token, vault["spotify_refresh"])
        spotify.heard(listOf("error", "token", "Refresh token revoked"))
        assertNull(vault["spotify_refresh"])
        assertEquals(SpotifyPc.Step.SIGNED_OUT, spotify.step)
        spotify.heard(listOf("keep", token))
        spotify.signOut()
        assertNull(vault["spotify_refresh"])
        assertEquals("0123456789abcdef0123456789abcdef", spotify.clientId)
    }

    @Test fun `what the user sends carries no song, folder or return address`() {
        val app = PcApp(File(dir, "app"))
        try {
            app.useFolders(listOf(File(dir, "Secret Folder").path))
            app.spotify.heard(listOf("state", "playing", "1200", "9", "spotify:track:a", "Secret Song", "Singer", "", ""))
            app.spotify.signedIn("sirenmusic://callback?code=abc'")
            val r = app.report()
            assertFalse(r, "Secret" in r || "Singer" in r || "code=" in r)
            assertTrue(r, "Siren PC $VERSION" in r)
        } finally { app.close() }
    }

    @Test fun `the look for Spotify's label tells where it is, and no other text`() {
        val at = LabelPlace("Lossless", false, 21u, 50020, 0.5f, 0.954f)
        assertEquals("1200 elements, 640 ms, found 1 [Lossless in 21 letters, 50020, 50:95]", PcApp.said(SpotifyLabel(true, false, 1200u, 640u, listOf(at))))
        assertEquals("no Spotify window", PcApp.said(SpotifyLabel(false, false, 0u, 0u, emptyList())))
    }

    @Test fun `pictures come from Spotify's own hosts only`() {
        assertTrue(Covers.mayFetch("https://i.scdn.co/image/ab67"))
        assertTrue(Covers.mayFetch("https://image-cdn-ak.spotifycdn.com/image/ab67"))
        for (u in listOf("http://i.scdn.co/a", "https://scdn.co.example.com/a", "https://evilscdn.co/a", "https://i.scdn.co@example.com/a", "https://i.scdn.co:8443/a", "file:///a"))
            assertFalse(u, Covers.mayFetch(u))
    }

    @Test fun `a folder becomes albums, and is there again at the next start`() {
        val songs = File(dir, "music/Singer/Album").apply { mkdirs() }
        writeTestWav(File(songs, "02 - Second.wav").path)
        writeTestWav(File(songs, "01 - First.wav").path)
        val home = File(dir, "app")
        val app = PcApp(home)
        try {
            app.useFolders(listOf(File(dir, "music").path))
            val until = System.nanoTime() + 20_000_000_000
            while ((app.music.songs.size < 2 || app.music.reading != null) && System.nanoTime() < until) Thread.sleep(20)
            assertEquals(listOf("First", "Second"), app.music.albums.single().songs.map { it.title })
            assertEquals("Album", app.music.albums.single().title)
        } finally { app.close() }
        val again = PcApp(home)
        try { assertEquals(listOf(File(dir, "music").path), again.music.folders) } finally { again.close() }
    }
}
