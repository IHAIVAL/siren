package com.oneuibook.siren.next.settings

import android.content.Context
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.lyrics.MachineTranslate
import com.oneuibook.siren.next.net.NetSources
import com.oneuibook.siren.next.scrobble.Scrobbler
import com.oneuibook.siren.next.settings.SignIns.Kind
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyAuth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What goes from one of the user's Sirens to another, and what is taken out of it (docs/ACCOUNT_HANDOVER_PLAN.md). Every value is made up. */
@RunWith(RobolectricTestRunner::class)
class SignInsTest {
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("sign_ins_test", Context.MODE_PRIVATE)
    private val http = Http { _, _, _, _ -> HttpResponse(404, "") }
    private lateinit var auth: SpotifyAuth
    private lateinit var scrobbler: Scrobbler
    private val app = "0123456789abcdef0123456789abcdef"
    private val grant = SpotifyAuth.Grant(app, "grant-refresh", "streaming user-read-private")
    private val web = SignIns.Web("web-dc", "web-key")

    @Before fun setUp() {
        prefs.edit().clear().apply()
        auth = SpotifyAuth(prefs, http)
        scrobbler = Scrobbler(prefs, http, { it.run() })
    }

    private fun put(k: String, v: String) = assertTrue(SecureVault.put(prefs, k, v))

    /** All there is on a device that is signed in to everything. */
    private fun everything() {
        prefs.edit().putString("client_id", app).apply()
        put("refresh_token", "own-refresh"); put("access_token", "own-access")
        put(MachineTranslate.KEY_DEEPL, "deepl-1"); put(MachineTranslate.KEY_PAPAGO_ID, "papago-1"); put(MachineTranslate.KEY_PAPAGO_SECRET, "papago-2")
        assertTrue(scrobbler.takeLastfm("lf-key", "lf-secret", "lf-session", "사용자"))
        assertTrue(scrobbler.takeListenBrainz("lb-token", "user"))
        put("ytm_cookie", "ytm-cookie"); put(NetSources.passwordKey("nas"), "nas-password"); put(Link.PREF_SECRET, "link-group"); put("soloist_key", "soloist-1")
    }

    private fun pack(kinds: Set<Kind> = Kind.entries.toSet()) = SignIns.pack(kinds, prefs, scrobbler, grant, web)

    @Test fun whatIsPutInComesOut() {
        everything()
        assertEquals(Kind.entries.toSet(), SignIns.here(prefs, auth, scrobbler, true))
        val c = SignIns.read(pack()!!)!!
        assertEquals(listOf(app, "grant-refresh", "streaming user-read-private"), c.spotify!!.run { listOf(clientId, refresh, scope) })
        assertEquals(mapOf(MachineTranslate.KEY_DEEPL to "deepl-1", MachineTranslate.KEY_PAPAGO_ID to "papago-1", MachineTranslate.KEY_PAPAGO_SECRET to "papago-2"), c.translate)
        assertEquals(listOf("lf-key", "lf-secret", "lf-session", "사용자"), c.lastfm!!.run { listOf(key, secret, session, user) })
        assertEquals("lb-token" to "user", c.listenBrainz!!.run { token to user })
        assertEquals("web-dc" to "web-key", c.web!!.run { dc to key })
        assertEquals(emptyList<String>(), c.odd)
    }

    @Test fun whatStaysOnEachDeviceNeverGoesIn() {
        everything()
        val piece = String(pack()!!)
        for (no in listOf("own-refresh", "own-access", "ytm-cookie", "nas-password", "link-group", "soloist-1")) assertFalse(no, no in piece)
        assertEquals(Kind.entries.map { it.key }.toSet(), JSONObject(piece).getJSONObject("items").keys().asSequence().toSet())
    }

    @Test fun onlyWhatWasPickedGoes() {
        everything()
        val c = SignIns.read(pack(setOf(Kind.TRANSLATE))!!)!!
        assertEquals(3, c.translate.size)
        assertTrue(c.spotify == null && c.lastfm == null && c.listenBrainz == null && c.web == null)
    }

    @Test fun whereNothingIsThereIsNothingToGive() {
        assertEquals(emptySet<Kind>(), SignIns.here(prefs, auth, scrobbler, false))
        assertNull(SignIns.pack(setOf(Kind.TRANSLATE, Kind.LASTFM, Kind.LISTENBRAINZ), prefs, scrobbler, null, null))
        // (a Client ID alone is no sign-in)
        prefs.edit().putString("client_id", app).apply()
        assertEquals(emptySet<Kind>(), SignIns.here(prefs, auth, scrobbler, false))
    }

    private fun read(items: String, v: Int = 1) = SignIns.read("""{"v":$v,"items":$items}""".toByteArray())

    @Test fun whatIsNotAsItShouldBeIsLeftOutAndTheRestIsUsed() {
        for (no in listOf("", "x", "[]", "{}", """{"v":1}""", """{"items":{}}""", """{"v":1,"items":[]}""")) assertNull(no, SignIns.read(no.toByteArray()))
        assertNull(SignIns.read(byteArrayOf(-1, -2, 0)))
        val c = read("""{"spotify":{"client_id":"short","refresh_token":"r"},"translate":{"deepl":"d 1","google":7,"papago_id":"p"},"lastfm":{"api_key":"k","secret":"s"},
            "listenbrainz":"x","spotify_web":{"sp_dc":"a; Domain=example.org"}}""")!!
        assertNull(c.spotify); assertNull(c.lastfm); assertNull(c.listenBrainz); assertNull(c.web)
        assertEquals(mapOf(MachineTranslate.KEY_PAPAGO_ID to "p"), c.translate)
        assertEquals(setOf("spotify", "lastfm", "listenbrainz", "spotify_web"), c.odd.toSet())
        assertNull(read("""{"spotify":{"client_id":"$app","refresh_token":"a\r\nb"}}""")!!.spotify)
        assertEquals("", read("""{"spotify":{"client_id":"$app","refresh_token":"r","scope":"a\nb"}}""")!!.spotify!!.scope)
        assertEquals("ab", read("""{"listenbrainz":{"token":"t","user":"a\u0000b"}}""")!!.listenBrainz!!.user)
    }

    @Test fun aNewerSirensThingIsNamedAndNotUsed() {
        val c = read("""{"tidal":{"token":"tidal-1"},"translate":{"deepl":"d"}}""", 2)!!
        assertEquals(listOf("tidal"), c.odd)
        assertEquals(1, c.translate.size)
    }

    @Test fun theSessionIsTwoOfThePagesCookiesAndNoOther() {
        assertEquals("a=b" to "k", SignIns.Web.of("sp_t=x; sp_dc=a=b; sp_key=k; sp_m=kr")!!.run { dc to key })
        assertEquals("a" to null, SignIns.Web.of("sp_dc=a")!!.run { dc to key })
        for (no in listOf(null, "", "sp_key=k", "sp_dc=", "xsp_dc=a", "sp_dc=a b")) assertNull("$no", SignIns.Web.of(no))
    }

    @Test fun nothingOfItIsWrittenOutByMistake() {
        everything()
        val c = SignIns.read(pack()!!)!!
        for (o in listOf(c, c.spotify!!, c.web!!)) assertFalse("$o", listOf("grant-refresh", "web-dc", "deepl-1").any { it in "$o" })
        // (nor kept in the backup: the vault's values never, and how often it was done is this device's own)
        assertFalse(SettingsBackup.allowed("handover_sent", 1))
        assertFalse(SettingsBackup.allowed("give_pkce_state", "give.x"))
        assertFalse(SettingsBackup.allowed("give_pkce_verifier", "x"))
    }
}
