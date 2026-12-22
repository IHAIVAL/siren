package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.desktop.ffi.MediaButton
import android.content.FilePreferences
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.WavFile
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.ffi.LabelPlace
import com.oneuibook.siren.next.desktop.ffi.SpotifyLabel
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.RepeatMode
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch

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
    @After fun clear() { dir.deleteRecursively() }

    // ---- Spotify's player

    private class Account : SpotifyPc.Backend {
        override var signedIn = false
        var refusals = 0
        var token: () -> String = { "t".repeat(40) }
        var answer: (String) -> JSONObject = { JSONObject() }
        val asked = ArrayList<String>()
        override fun token() = token.invoke()
        override fun call(method: String, path: String, json: String?): JSONObject { asked += "$method $path ${json.orEmpty()}".trim(); return answer(path) }
        override fun refused() { refusals++; signedIn = false }
        override fun returned(address: String) {}
    }
    private val account = Account()
    private val spotify = SpotifyPc({ it.run() }, account)

    private fun state(id: String, paused: Boolean, ms: Long = 1200) =
        """{"id":"$id","uri":"spotify:track:$id","name":"Song $id","artists":[{"name":"Singer","uri":"spotify:artist:s"}],"album_name":"Album","paused":$paused,"position":$ms,"duration":200000,"context_uri":"spotify:playlist:p"}"""

    @Test fun `only what it should be goes into the page's scripts and Spotify's addresses`() {
        assertEquals("0123456789abcdef0123456789abcdef", clientIdIn("Client ID: 0123456789abcdef0123456789ABCDEF"))
        assertNull(clientIdIn("0123456789abcdef0123456789abcde"))
        assertNull(clientIdIn("0123456789abcdef0123456789abcdef0"))
        assertTrue(SpotifyPc.isUri("spotify:playlist:37i9dQZF1DX0XUsuxWHRQd"))
        assertFalse(SpotifyPc.isUri("spotify:track:x')"))
        assertFalse(SpotifyPc.isUri("spotify:track:../me"))
        assertTrue(SpotifyPc.isToken("AQD-_" + "a1".repeat(60)))
        assertFalse(SpotifyPc.isToken("a".repeat(40) + "'"))
        assertFalse(SpotifyPc.isDevice("abc&x=1"))
        // (a device of an odd name is not taken)
        spotify.heard(listOf("ready", "abc&x=1"))
        assertTrue(spotify.step != SpotifyPc.Step.READY)
    }

    @Test fun `the player's words are handed on, but not a song that was just paused`() {
        val said = ArrayList<SdkState>()
        spotify.onState = { s, _ -> said += s }
        spotify.heard(listOf("drm", "yes"))
        assertEquals(SpotifyPc.Step.SIGNED_OUT, spotify.step)
        spotify.heard(listOf("ready", "device1"))
        assertEquals(SpotifyPc.Step.READY, spotify.step)
        spotify.heard(listOf("state", state("a", false)))
        assertEquals("a" to false, said.last().let { it.trackId to it.paused })
        spotify.pause()
        // (said before the pause reached the player)
        spotify.heard(listOf("position", state("a", false, 1300)))
        assertEquals(1, said.size)
        spotify.heard(listOf("state", state("a", true, 1300)))
        assertTrue(said.last().paused)
        // (played again, from the phone)
        spotify.heard(listOf("state", state("a", false, 1300)))
        assertEquals(3, said.size)
    }

    @Test fun `a place Spotify will not play from is played as its songs`() {
        var failed = ""
        spotify.onError = { where, why -> failed = "$where $why" }
        spotify.play("spotify:album:x", "spotify:track:b", listOf("spotify:track:a", "spotify:track:b"), 1, 0)
        assertTrue(account.asked.isEmpty())
        account.answer = { if (account.asked.size == 1) throw ApiError(403, "no", "CONTEXT_DISALLOW") else JSONObject() }
        // (it waits for the player to be there)
        spotify.heard(listOf("ready", "device1"))
        assertEquals(2, account.asked.size)
        assertTrue(account.asked[0], account.asked[0].startsWith("PUT /me/player/play?device_id=device1") && "context_uri" in account.asked[0])
        assertEquals(1, JSONObject(account.asked[1].substringAfter("device1 ")).getJSONObject("offset").getInt("position"))
        assertEquals("", failed)
        account.answer = { throw ApiError(403, "no", "PREMIUM_REQUIRED") }
        spotify.play(null, null, listOf("spotify:track:a"), 0, 0)
        assertEquals("play 403 PREMIUM_REQUIRED", failed)
    }

    @Test fun `the sign-in is dropped when Spotify refuses it, not when it is out of reach`() {
        account.signedIn = true
        account.token = { throw java.io.IOException("away") }
        spotify.heard(listOf("token"))
        account.token = { throw ApiError(503, "busy") }
        spotify.heard(listOf("token"))
        assertEquals(0, account.refusals)
        account.token = { throw ApiError(400, "Refresh token revoked", "invalid_grant") }
        spotify.heard(listOf("token"))
        assertEquals(1, account.refusals)
        assertEquals(SpotifyPc.Step.SIGNED_OUT, spotify.step)
    }

    // ---- the whole app

    private fun app(name: String = "app"): PcApp { var a: PcApp? = null; EventQueue.invokeAndWait { a = PcApp(File(dir, name)) }; return a!! }

    private fun waitFor(what: String, done: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        while (!done()) { if (System.nanoTime() > until) throw AssertionError(what); Thread.sleep(20) }
        EventQueue.invokeAndWait {}
    }

    private fun songs(): List<String> {
        val f = File(dir, "music/Singer/Album").apply { mkdirs() }
        writeTestWav(File(f, "02 - Second.wav").path)
        writeTestWav(File(f, "01 - First.wav").path)
        return listOf(File(dir, "music").path)
    }

    @Test fun `what the user sends carries no song, folder or return address`() {
        val app = app()
        try {
            app.folders.useFolders(listOf(File(dir, "Secret Folder").path))
            app.spotify.heard(listOf("state", state("a", false).replace("Song a", "Secret Song")))
            app.spotify.signedIn("sirenmusic://callback?code=abc'")
            waitFor("the song") { app.store.value.track?.title == "Secret Song" }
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

    @Test fun `a folder becomes albums, and is there again at the next start`() {
        val at = songs()
        val app = app()
        try {
            app.folders.useFolders(at)
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            val l = app.library.songs.sortedBy { it.trackNo }
            assertEquals(listOf("First", "Second"), l.map { it.title })
            assertEquals(listOf("Album"), l.map { it.album }.distinct())
            assertEquals(1, l.map { it.albumKey }.distinct().size)
        } finally { app.close() }
        val again = app()
        try { assertEquals(at, again.folders.scan.value.folders) } finally { again.close() }
    }

    @Test fun `a file and a Spotify song take turns in the one player`() {
        val app = app()
        try {
            app.folders.useFolders(songs())
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            val l = app.library.songs.sortedBy { it.trackNo }
            EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Album") }
            waitFor("the file") { app.store.value.track?.id == l[0].trackId && app.store.value.fileQuality != null }
            app.store.value.let { s ->
                assertEquals(listOf(l[1].trackId), s.upNext.map { it.id })
                assertEquals(ContextKind.ALBUM to "Album", s.context.kind to s.context.name)
                assertEquals("PCM", s.fileQuality!!.codec)
            }
            EventQueue.invokeAndWait { app.play.cycleRepeat() }
            assertEquals(RepeatMode.ALL, app.store.value.repeat)
            // (played here from the phone)
            app.spotify.heard(listOf("ready", "device1"))
            app.spotify.heard(listOf("state", state("a", false)))
            waitFor("Spotify's") { app.store.value.track?.title == "Song a" }
            assertEquals(PcPlay.Owner.SPOTIFY, app.player.owner)
            assertFalse(app.files.now.playing)
            assertNull(app.store.value.fileQuality)
            assertTrue(app.store.value.playback.playing)
            // (what the files' player still has to say is not shown)
            EventQueue.invokeAndWait { app.browse.logout(PcActions(app, {}) {}) }
            assertNull(app.store.value.track)
        } finally { app.close() }
    }

    @Test fun `repeat and shuffle show what was pressed though the player says its old word once more`() {
        val app = app()
        try {
            app.folders.useFolders(songs())
            waitFor("the songs") { app.library.songs.size == 2 && app.folders.scan.value.unread == null }
            EventQueue.invokeAndWait { app.play.playLocal(app.library.songs, 0) }
            waitFor("the file") { app.store.value.track != null }
            val busy = CountDownLatch(1)
            app.files.held = { busy.await(); false }
            app.files.heldChanged()   // (its thread has other things to do)
            EventQueue.invokeAndWait { app.play.cycleRepeat(); app.play.toggleShuffle(); app.files.changed() }
            repeat(2) { EventQueue.invokeAndWait {} }
            assertEquals(RepeatMode.ALL to true, app.store.value.repeat to app.store.value.shuffle)
            busy.countDown()
            waitFor("the player") { app.files.now.repeat == RepeatMode.ALL && app.files.now.shuffle }
            assertEquals(RepeatMode.ALL to true, app.store.value.repeat to app.store.value.shuffle)
        } finally { app.close() }
    }

    @Test fun `what 0,1 kept is this version's too, once`() {
        val vault = PcVault(File(dir, "vault"), { it.reversedArray() }, { it.reversedArray() })
        val settings = PcSettings(File(dir, "settings"))
        val prefs = FilePreferences(null)
        val token = "AQ" + "x".repeat(100)
        vault.set("spotify_client", "0123456789abcdef0123456789abcdef"); vault.set("spotify_refresh", token)
        settings["music_folders"] = "C:\\Music\nD:\\More"
        val was = SecureVault.seal
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain.reversed(); override fun open(sealed: String) = sealed.reversed() }
        try {
            takeOver(vault, settings, prefs)
            assertEquals(token, SecureVault.get(prefs, "refresh_token"))
            assertFalse(token in prefs.getString("refresh_token", "")!!)
            assertEquals("0123456789abcdef0123456789abcdef", prefs.getString("client_id", ""))
            assertEquals("C:\\Music\nD:\\More", prefs.getString(PcLibrary.FOLDERS, ""))
            assertNull(vault["spotify_refresh"]); assertNull(settings["music_folders"])
            // (signed out since: the next start brings nothing back)
            SecureVault.remove(prefs, "refresh_token")
            takeOver(vault, settings, prefs)
            assertFalse(SecureVault.has(prefs, "refresh_token"))
        } finally { SecureVault.seal = was }
    }

    @Test fun `a media key does what it says once, whatever Windows believes`() {
        val on = PlayerState(track = Track(TrackId("local:net.1"), "노래", "가수"), playback = Playback(playing = true))
        val off = on.copy(playback = on.playback.copy(playing = false))
        assertEquals(MediaKeys.Act.TOGGLE, MediaKeys.act(MediaButton.PAUSE, on))
        assertEquals(MediaKeys.Act.NONE, MediaKeys.act(MediaButton.PLAY, on))
        assertEquals(MediaKeys.Act.TOGGLE, MediaKeys.act(MediaButton.PLAY, off))
        assertEquals(MediaKeys.Act.NONE, MediaKeys.act(MediaButton.PAUSE, off))
        assertEquals(MediaKeys.Act.NEXT, MediaKeys.act(MediaButton.NEXT, off))
        assertEquals(MediaKeys.Act.NONE, MediaKeys.act(MediaButton.NEXT, PlayerState()))
    }
}
