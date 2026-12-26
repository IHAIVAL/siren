package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.settings.Looks
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper

/** User 12-26 "모바일 pc 공통으로 커스터마이징": how the app looks goes to the other devices and comes from them, only while that is switched on. */
@RunWith(RobolectricTestRunner::class)
class LinkLooksTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    @Test fun aLookSetHereIsToldAndOneSetThereShowsAtOnce() {
        val a = app
        val others = OldSirens(a)
        val pc = others.device("bbbbbbbb2", "내 PC", "PC")
        val docs = HashMap<String, JSONObject>()
        pc.sync = { kind, o -> if (kind == "doc" && o.getString("n").startsWith("lk_")) JSONObject(LinkShare.unpack(o.getString("z"))!!).let { docs[it.getString("key")] = it } }
        fun until(what: String, is_: () -> Boolean) {
            val end = System.nanoTime() + 20_000_000_000
            while (!is_()) {
                assertTrue("never: $what", System.nanoTime() < end)
                a.link.core.work(); others.pump(); Thread.sleep(5)
                // (what came is shown a moment later, all of it at once)
                ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            }
        }
        fun said(key: String, value: Any, at: Long) {
            val doc = JSONObject().put("key", key).put("at", at).put("v", value)
            pc.hub.send(others.me, "doc", JSONObject().put("n", nameOf(key)).put("z", LinkShare.pack(doc.toString())))
        }
        val prefs = a.browse.prefs
        // off, as it is at first: neither way
        a.browse.app.setTheme("dark")
        said(Looks.WAVE, "false", System.currentTimeMillis())
        val quiet = System.nanoTime() + 3_000_000_000
        until("three seconds") { System.nanoTime() > quiet }
        assertTrue(docs.isEmpty() && Looks.wave && !prefs.contains(Looks.WAVE))

        a.share.looks.setOn(true)
        until("the theme told") { AppPrefs.THEME in docs }
        assertEquals("dark", docs.getValue(AppPrefs.THEME).getString("v"))
        val later = System.currentTimeMillis() + 1_000
        val refresh = a.browse.refresh
        said(Looks.WAVE, "false", later)
        said(AppPrefs.THEME, "light", later)
        said(AppPrefs.ACCENT, "custom", later)
        said(AppPrefs.ACCENT_RGB, (0xFFFF7AFF).toInt().toString(), later)
        said("home_recap", "false", later)
        said("client_id", "of another", later)
        until("the page's looks") { !Looks.wave && a.browse.app.theme.value == "light" && a.browse.refresh > refresh }
        assertEquals("custom" to 0xFFFF7AFF.toInt(), a.browse.app.accentKey.value to a.browse.app.rgb.value)
        assertFalse(a.browse.homePrefs.on("recap"))
        assertFalse("only what is a look", prefs.contains("client_id"))
        assertEquals("내 PC", a.share.status.value.from)
        // one set here after that is told again
        Looks.set(prefs, Looks.WAVE, true)
        until("the wave told") { docs[Looks.WAVE]?.getString("v") == "true" }
    }

    private fun nameOf(key: String) = "lk_" + java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)
}
