package com.oneuibook.siren.next.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.share.PREF_SOUND
import com.oneuibook.siren.next.share.TAG_SHARE
import com.oneuibook.siren.next.share.TAG_SHARE_FILE
import com.oneuibook.siren.next.share.TAG_SHARE_GO
import com.oneuibook.siren.next.share.TAG_SHARE_KIND
import com.oneuibook.siren.next.share.TAG_SHARE_NEXT
import com.oneuibook.siren.next.share.TAG_SHARE_OTHER
import com.oneuibook.siren.next.share.TAG_SHARE_SOUND
import org.junit.Assert.assertArrayEquals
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/**
 * The user's own song files shared from the whole app (user 12-26 "내 로컬곡 공유하면 음원 나오게", "체크박스로 하지";
 * docs/SHARE_SOUND_PLAN.md): 공유 opens for each of them, with a box for its sound in the film and one for the file itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionShareSoundTest : SmallMotionRig() {
    @Before fun alone() { Frames.fresh(); Frames.alone() }

    private fun node(tag: String) = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun off(tag: String) = node(tag)!!.config.getOrNull(SemanticsProperties.Disabled) != null
    private fun ticked(tag: String) = node(tag)!!.config.getOrNull(SemanticsProperties.Selected) == true
    private fun hit(tag: String, ms: Long = 700) { press(placeOf(tag)!!.let { it.cx to it.cy }); settle(ms) }
    private val up get() = placeOf(TAG_SHARE) != null
    private fun until(what: String, is_: () -> Boolean) { var n = 0; while (!is_()) { assertTrue(what, n++ < 300); Thread.sleep(30); settle(100) } }
    private fun reads(what: (String) -> Boolean) = nodes().any { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { what(it.text) } == true }
    private fun drawn() = until("no pictures") { node(TAG_SHARE_GO) != null && !off(TAG_SHARE_GO) }
    private fun sent(): Intent {
        var i: Intent? = null
        until("nothing sent") { i = shadowOf(app).nextStartedActivity; i != null }
        assertEquals(Intent.ACTION_CHOOSER, i!!.action)
        return i!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
    }
    private fun file(i: Intent) = i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
    /** What another app is told of [u]: its name and size. */
    private fun told(u: Uri) = ShareProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().also { it.authority = ShareProvider.authority(app); it.grantUriPermissions = true }) }.query(u, null, null, null, null)!!.use {
        it.moveToFirst(); it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) to it.getLong(it.getColumnIndexOrThrow(OpenableColumns.SIZE)) }

    /** 90 s of a tone, loud from 50 s on for 20 s. */
    private fun wav(f: File) = f.apply {
        val rate = 8_000
        val b = ByteBuffer.allocate(44 + 90 * rate * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(b.capacity() - 8).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(90 * rate * 2)
        for (i in 0 until 90 * rate) b.putShort((sin(2 * PI * 440 * i / rate) * if (i / rate in 50..69) 20_000 else 2_000).toInt().toShort())
        writeBytes(b.array())
    }

    private val dir by lazy { File(app.cacheDir, "share_own").apply { deleteRecursively(); mkdirs() } }
    private fun song(id: Long, f: File, title: String = "Paper Moon") = LocalSong(id, Uri.fromFile(f).toString(), title, "Made Up Band", "Garage Tapes", 1, 90_000, 9_000 + id, 1, 1, "lalbum:900")
    private fun begin(vararg songs: LocalSong) {
        start(); at(0f); app.browse.select(Tab.HOME)
        app.library.setNet(songs.toList()); settle(900)
        for (s in songs) assertNotNull(app.library.byId()[s.trackId.value])
        shadowOf(app).clearNextStartedActivities()
    }
    private fun menu(it: BrowseItem) { app.browse.menu.open(it); settle(900); press(textAt(str(R.string.share))!!); settle(900) }

    @Test fun aFileIsSharedAsItselfAndTheFileWithItWhenAskedFor() {
        val f by lazy { wav(File(dir, "03 - x9.wav")) }
        start()
        val s = song(901, f)
        begin(s)
        // no other place knows this song: it opens all the same, without a link to send alone
        menu(LocalLibrary.item(s))
        assertTrue(up); drawn()
        assertNull(placeOf(TAG_SHARE_OTHER))
        assertEquals(listOf(false, false), listOf(TAG_SHARE_SOUND, TAG_SHARE_FILE).map(::ticked))
        hit(TAG_SHARE_GO)
        sent().let { i ->
            assertEquals(Triple(Intent.ACTION_SEND, "image/png", "Paper Moon · Made Up Band"), Triple(i.action, i.type, i.getStringExtra(Intent.EXTRA_TEXT)))
        }
        settle(600); assertFalse(up)

        // the file too: what goes is said by name and size before it goes; no app here takes both, so they go one after the other
        menu(LocalLibrary.item(s)); drawn()
        assertFalse("asked for each time", ticked(TAG_SHARE_FILE))
        hit(TAG_SHARE_FILE)
        until("the file is not named") { reads { it.startsWith("Made Up Band - Paper Moon.wav · ") } && !off(TAG_SHARE_GO) }
        hit(TAG_SHARE_GO)
        assertEquals("image/png", sent().type)
        until("the file is not next") { textAt(str(R.string.share_file_send)) != null }
        assertTrue(up)
        hit(TAG_SHARE_GO)
        sent().let { i ->
            assertEquals(Intent.ACTION_SEND to "audio/wav", i.action to i.type)
            assertEquals("Made Up Band - Paper Moon.wav" to f.length(), told(file(i)))
            assertArrayEquals("the file as it is", f.readBytes(), ShareProvider.fileFor(app, file(i))!!.readBytes())
            assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertFalse("no path of the phone's in what is sent", (i.toUri(0) + i.clipData).contains("x9"))
        }
        settle(600); assertFalse(up)

        // an app that takes both gets both at once, and may read both
        @Suppress("DEPRECATION")
        shadowOf(app.packageManager).addResolveInfoForIntent(Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*"), ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = "a.b"; name = "A"; applicationInfo = ApplicationInfo().apply { packageName = "a.b" } } })
        menu(LocalLibrary.item(s)); drawn()
        hit(TAG_SHARE_FILE); until("the file is not there") { !off(TAG_SHARE_GO) }
        hit(TAG_SHARE_GO)
        sent().let { i ->
            assertEquals(Intent.ACTION_SEND_MULTIPLE to "*/*", i.action to i.type)
            val both = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
            assertEquals(listOf("song.png", "audio.wav"), both.map { it.lastPathSegment })
            assertEquals(both, List(i.clipData!!.itemCount) { n -> i.clipData!!.getItemAt(n).uri })
            assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        }
        settle(600); assertFalse(up)
    }

    @Test fun itsSoundIsAFilmOfItsOwnAndNeverASilentOne() {
        start()
        val s = song(902, wav(File(dir, "a.wav")))
        val broken = song(903, File(dir, "b.flac").apply { writeBytes("fLaC and nothing of a song".toByteArray()) }, "Broken")
        begin(s, broken)
        // (the song has no clip: the box alone makes it a film, of its loudest part, which is told)
        menu(LocalLibrary.item(s)); drawn()
        assertNull(node("$TAG_SHARE_KIND:video"))
        hit(TAG_SHARE_SOUND)
        assertTrue(ticked(TAG_SHARE_SOUND))
        val parts = (40..50).map { app.getString(R.string.share_sound_song, "0:$it", 30L) }
        until("which part is heard is not told") { reads { it in parts } }
        drawn()
        // (there is no encoder here: that is said, and no other film goes)
        hit(TAG_SHARE_GO)
        until("still making") { textAt(str(R.string.share)) != null }
        assertNull(shadowOf(app).nextStartedActivity); assertTrue(up)
        assertEquals("nothing is left behind", emptyList<String>(), ShareProvider.dir(app).list()!!.filter { it.endsWith(".part") || it == "song.mp4" })
        back(); assertFalse(up)
        // ticked last, ticked next time; a file that can't be read as sound says so, and it is a picture as before
        menu(LocalLibrary.item(broken))
        until("nothing is said") { textAt(str(R.string.share_sound_none)) != null }
        assertFalse(ticked(TAG_SHARE_SOUND)); drawn()
        hit(TAG_SHARE_GO)
        assertEquals("image/png", sent().type)
        settle(600); assertFalse(up)
        assertTrue("one bad file does not untick it for good", app.browse.prefs.getBoolean(PREF_SOUND, false))
        menu(LocalLibrary.item(s))
        until("not ticked") { ticked(TAG_SHARE_SOUND) }
        hit(TAG_SHARE_SOUND); assertFalse(ticked(TAG_SHARE_SOUND))
        back(); assertFalse(up)
        assertFalse(app.browse.prefs.getBoolean(PREF_SOUND, true))
    }

    /** Spotify and YouTube Music songs are never heard, whatever was ticked last. */
    @Test fun noOtherSongHasTheBoxes() {
        start(); at(0f); app.browse.select(Tab.HOME)
        app.browse.prefs.edit().putBoolean(PREF_SOUND, true).apply()
        settle(900)
        for (it in listOf(BrowseItem("track", "s1", "spotify:track:4iV5W9uYEdYUVa79Axb7Rh", "Paper Moon", subtitle = "Made Up Band"),
            BrowseItem(com.oneuibook.siren.next.ytm.Ytm.TYPE_SONG, "ENQANfv2ANQ", "ytm:ENQANfv2ANQ", "Paper Moon", subtitle = "Made Up Band"))) {
            assertTrue(ItemMenu.share(act, it)); settle(900); drawn()
            assertNotNull(app.sharing); assertNull(app.sharing!!.file)
            assertEquals(it.uri, listOf(null, null), listOf(TAG_SHARE_SOUND, TAG_SHARE_FILE).map(::placeOf))
            assertNotNull(placeOf(TAG_SHARE_OTHER))
            back(); assertFalse(up)
        }
    }

    /** A line held on the lyrics page of a file: its sound can go with the lines, the file itself not. */
    @Test fun aFilesLyricsHaveTheSoundOfTheirLines() {
        start()
        val s = song(904, wav(File(dir, "c.wav")))
        begin(s)
        val t = s.track()
        app.store.update { it.copy(track = t, playback = it.playback.copy(playing = false, positionMs = 12_600, durationMs = 90_000)) }
        app.lyrics.follow(app.store.value)
        until("no lyrics") { app.lyrics.lyrics.value[t.id] is LyricsFor.Found }
        app.lyricOffsets.setShift(t.id, 500)
        at(1f, 0f, 1f); repeat(20) { Thread.sleep(40); settle(200) }
        val b = lay().lyrics
        var y = b.t + 16f
        while (app.sharing == null && y < b.b - 16f) { hold(b.l + 60f, y); y += 22f }
        val job = app.sharing!!
        assertEquals(s.trackId to s.uri, job.file?.let { it.trackId to it.uri }); assertEquals(t.id, job.song?.id)
        assertEquals("sung when the user hears it", listOf(8_500L, 12_500L, 16_500L), job.lines.map { it.sung!!.startMs })
        hit(TAG_SHARE_NEXT); drawn()
        assertNull(placeOf(TAG_SHARE_FILE))
        assertFalse(ticked(TAG_SHARE_SOUND))
        hit(TAG_SHARE_SOUND)
        until("not told") { reads { it.startsWith(str(R.string.share_sound_lines).substringBefore("%")) } }
        drawn()
        assertTrue(ticked("$TAG_SHARE_KIND:video"))
        hit("$TAG_SHARE_KIND:picture"); assertFalse(ticked(TAG_SHARE_SOUND))
        hit("$TAG_SHARE_KIND:video"); assertTrue(ticked(TAG_SHARE_SOUND))
    }
}
