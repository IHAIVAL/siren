package com.oneuibook.siren.next

import android.content.Intent
import android.net.Uri
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 12-12 item 4 (upstream Prism): Siren as the phone's music app — the manifest answers the music-app, audio-file and
 * voice-search intents, and each is read as what it asks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DefaultAppTest {
    private val pm get() = (RuntimeEnvironment.getApplication() as android.content.Context).packageManager

    private fun resolves(i: Intent): Boolean = pm.queryIntentActivities(i.setPackage(BuildConfig.APPLICATION_ID), 0)
        .any { it.activityInfo.name.endsWith(".MainActivity") }

    @Test fun theManifestAnswersAsAMusicApp() {
        assertTrue("default music app", resolves(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_DEFAULT).addCategory(Intent.CATEGORY_APP_MUSIC)))
        assertTrue(resolves(Intent("android.intent.action.MUSIC_PLAYER").addCategory(Intent.CATEGORY_DEFAULT)))
        assertTrue("an mp3 opened from a file manager", resolves(Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_DEFAULT)
            .setDataAndType(Uri.parse("content://com.example.files/doc/1"), "audio/mpeg")))
        assertTrue(resolves(Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_DEFAULT)
            .setDataAndType(Uri.parse("content://media/external/audio/media/42"), "application/ogg")))
        assertTrue("voice search", resolves(Intent(DefaultApp.PLAY_FROM_SEARCH).addCategory(Intent.CATEGORY_DEFAULT)))
        assertTrue("not a video", !resolves(Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_DEFAULT)
            .setDataAndType(Uri.parse("content://com.example.files/doc/2"), "video/mp4")))
    }

    @Test fun eachIntentIsReadAsWhatItAsks() {
        val file = Uri.parse("content://com.example.files/doc/1")
        assertEquals(DefaultApp.Ask.PlayFile(file), DefaultApp.ask(Intent.ACTION_VIEW, file, null))
        assertEquals(DefaultApp.Ask.Search("IVE LOVE DIVE"), DefaultApp.ask(DefaultApp.PLAY_FROM_SEARCH, null, "  IVE LOVE DIVE "))
        assertEquals(DefaultApp.Ask.Search(""), DefaultApp.ask(DefaultApp.PLAY_FROM_SEARCH, null, null))
        assertNull("the Spotify sign-in return is not a file", DefaultApp.ask(Intent.ACTION_VIEW, Uri.parse("sirenmusic://callback?code=x"), null))
        assertNull("a launch", DefaultApp.ask(Intent.ACTION_MAIN, null, null))
    }

    @Test fun aFileIsTheLibrarysSongOrOneOfItsOwn() {
        assertEquals(42L, DefaultApp.mediaId(Uri.parse("content://media/external/audio/media/42")))
        assertEquals(-1L, DefaultApp.mediaId(Uri.parse("content://com.example.files/doc/42")))
        assertEquals(-1L, DefaultApp.mediaId(Uri.parse("content://media/external/video/media/42")))
        val u = Uri.parse("content://com.example.files/doc/1")
        val s = DefaultApp.song(u, "Song", "Artist", "", 1000)
        assertTrue("never a MediaStore id", s.id < 0)
        assertEquals("the same file, the same song", s.id, DefaultApp.song(u, "x", "y", "", 0).id)
        assertEquals(u.toString(), s.uri)
        assertEquals("local:" + s.id, s.trackId.value)
        assertEquals("My Song", DefaultApp.bare("My Song.flac"))
        assertEquals("track", DefaultApp.bare("/sdcard/Music/track.mp3"))
        assertEquals("Audio", DefaultApp.bare(null))
        assertEquals(".hidden", DefaultApp.bare(".hidden"))
    }
}
