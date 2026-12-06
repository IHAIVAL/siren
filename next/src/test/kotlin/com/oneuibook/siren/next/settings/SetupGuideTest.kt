package com.oneuibook.siren.next.settings

import android.content.Context
import android.net.Uri
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** P1: the first-time setup guide's Client ID check (old SetupGuideTest, its paste checks). */
@RunWith(RobolectricTestRunner::class)
class SetupGuideTest {
    private val id = "0123456789abcdef0123456789abcdef"

    @Test fun findsTheClientIdInPastedText() {
        assertEquals(id, SetupGuide.findClientId(id))
        assertEquals(id, SetupGuide.findClientId("Client ID\n" + id.uppercase() + "  "))
        assertEquals(id, SetupGuide.findClientId("https://developer.spotify.com/dashboard/$id/settings"))
        assertNull(SetupGuide.findClientId("hello"))
        assertNull("31 characters", SetupGuide.findClientId(id.substring(1)))
        assertNull("33: part of something longer", SetupGuide.findClientId(id + "0"))
        assertNull(SetupGuide.findClientId(null))
    }

    @Test fun pasteRefusesWhatIsNotAnIdAndSavesOne() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("guide_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
        val http = Http { _, _, _, _ -> HttpResponse(200, """{"access_token":"AT","refresh_token":"RT","expires_in":3600,"scope":"streaming"}""") }
        val auth = SpotifyAuth(prefs, http)
        var out = 0
        assertEquals(SetupGuide.Paste.EMPTY, SetupGuide.paste(auth, "  ") { out++ })
        assertEquals(SetupGuide.Paste.INVALID, SetupGuide.paste(auth, "my secret is hello") { out++ })
        assertFalse("nothing saved", auth.configured)
        assertEquals(SetupGuide.Paste.SAVED, SetupGuide.paste(auth, "Client ID " + id.uppercase()) { out++ })
        assertEquals(id, auth.clientId)
        assertEquals("was not signed in", 0, out)
        // signed in with that app, another app's ID drops the sign-in
        val u = Uri.parse(auth.authorizeUrl())
        auth.handleRedirect(Uri.parse("sirenmusic://callback?code=C&state=" + u.getQueryParameter("state")))
        assertTrue(auth.loggedIn)
        assertEquals(SetupGuide.Paste.SAVED, SetupGuide.paste(auth, "fedcba9876543210fedcba9876543210") { out++ })
        assertEquals(1, out)
        assertFalse(auth.loggedIn)
        assertEquals("0123…cdef", maskId(id))
    }
}
