package com.oneuibook.siren.next.scrobble

import android.content.Context
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.Executor

/** N10: scrobbling (old Scrobbler): the listen rule, which songs count, ListenBrainz and Last.fm requests, the waiting list. */
@RunWith(RobolectricTestRunner::class)
class ScrobblerTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("scrobble_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private var clock = 5_000_000L
    private val sent = ArrayList<Triple<String, String, String?>>()
    private var up = true
    private val http = Http { method, url, h, body ->
        sent += Triple("$method $url", h["Authorization"].orEmpty(), body)
        when {
            !up -> HttpResponse(503, "")
            url.endsWith("validate-token") -> HttpResponse(200, """{"valid":true,"user_name":"me"}""")
            url.endsWith("submit-listens") -> HttpResponse(200, """{"status":"ok"}""")
            url.startsWith(Scrobbler.LASTFM_API) && body!!.contains("auth.getMobileSession") -> HttpResponse(200, """{"session":{"name":"fm","key":"SK"}}""")
            else -> HttpResponse(200, "{}")
        }
    }
    private val s = Scrobbler(prefs, http, Executor { it.run() }, { clock }, { 1_700_000_000_000L })
    private fun t(src: Source, id: String, dur: Long = 200_000) = Track(TrackId.of(src, id), "Song $id", "IVE, aespa", "Album", dur)

    @Test fun theListenRuleAndWhichSongsCount() {
        assertFalse(Scrobbler.counts(30_000, 30_000))
        assertTrue(Scrobbler.counts(200_000, 100_000)); assertFalse(Scrobbler.counts(200_000, 99_999))
        assertTrue("four minutes of a long song", Scrobbler.counts(900_000, 240_000))
        assertTrue(Scrobbler.eligible("local:content://x", false)); assertTrue(Scrobbler.eligible("ytm:1", false))
        // (an Apple Music song kept from before its playback was removed, 12-12: no source, not sent)
        assertFalse(Scrobbler.eligible("apple:1", false))
        assertFalse(Scrobbler.eligible("spotify:abc", false)); assertTrue(Scrobbler.eligible("spotify:abc", true))
        assertEquals("IVE", Scrobbler.firstArtist("IVE, aespa"))
        assertFalse(Scrobbler.isAllowedUrl("https://evil.example/2.0/")); assertTrue(Scrobbler.isAllowedUrl(Scrobbler.LB_API + "x"))
    }

    @Test fun lastfmSignatureIsSortedNamesValuesAndSecret() {
        // md5("api_keyKmethodtrack.scrobbleskSKS") with format left out
        val sig = Scrobbler.lastfmSig(linkedMapOf("sk" to "SK", "method" to "track.scrobble", "api_key" to "K", "format" to "json"), "S")
        val want = java.security.MessageDigest.getInstance("MD5").digest("api_keyKmethodtrack.scrobbleskSKS".toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(want, sig)
    }

    @Test fun listenBrainzGetsNowPlayingThenTheListenOncePlayedHalf() {
        var err: String? = "x"
        s.connectListenBrainz("TOKEN") { err = it }
        assertNull(err); assertTrue(s.listenBrainzOn()); assertEquals("me", s.listenBrainzUser())
        sent.clear()
        val a = t(Source.LOCAL, "a")
        s.onState(a, true)
        assertEquals("playing_now", JSONObject(sent.single().third!!).getString("listen_type"))
        assertEquals("Token TOKEN", sent.single().second)
        clock += 60_000; s.onState(a, false)        // paused after a minute
        clock += 600_000; s.onState(a, true)         // the pause doesn't count
        clock += 39_000; s.onState(a, true)
        assertEquals("not half yet", 1, sent.size)
        clock += 1_000; s.onState(a, true)
        val l = JSONObject(sent.last().third!!)
        assertEquals("single", l.getString("listen_type"))
        val meta = l.getJSONArray("payload").getJSONObject(0).getJSONObject("track_metadata")
        assertEquals("IVE", meta.getString("artist_name")); assertEquals("Song a", meta.getString("track_name"))
        clock += 100_000; s.onState(a, true)
        assertEquals("once per play", 2, sent.size)
        assertEquals(0, s.pendingCount())
    }

    @Test fun spotifySongsOnlyWithTheSettingAndFailedListensWait() {
        s.connectListenBrainz("TOKEN") {}
        sent.clear()
        val sp = t(Source.SPOTIFY, "s")
        s.onState(sp, true); clock += 150_000; s.onState(sp, true)
        assertTrue("Spotify scrobbles by itself", sent.isEmpty())
        s.setIncludeSpotify(true)
        up = false
        val b = t(Source.LOCAL, "b")
        s.onState(b, true); clock += 150_000; s.onState(b, true)
        assertEquals("kept for later", 1, s.pendingCount())
        up = true
        s.flush()
        assertEquals(0, s.pendingCount())
        assertTrue(JSONObject(sent.last().third!!).getJSONArray("payload").getJSONObject(0).has("listened_at"))
    }

    @Test fun lastfmConnectsWithItsSessionAndForgetsThePassword() {
        var err: String? = "x"
        s.connectLastfm("KEY", "SECRET", "user", "pw!secret#") { err = it }
        assertNull(err); assertTrue(s.lastfmOn()); assertEquals("fm", s.lastfmUser())
        assertFalse("the password isn't kept", prefs.all.values.any { it.toString().contains("pw!secret#") })
        assertEquals("Last.fm", s.connectedNames())
        sent.clear()
        val a = t(Source.LOCAL, "a")
        s.onState(a, true); clock += 120_000; s.onState(a, true)
        assertTrue(sent.first().third!!.contains("method=track.updateNowPlaying"))
        val body = sent.last().third!!
        assertTrue(body.contains("method=track.scrobble") && body.contains("sk=SK") && body.contains("api_sig="))
        s.disconnectLastfm(); assertFalse(s.lastfmOn()); assertNull(s.connectedNames())
    }
}
