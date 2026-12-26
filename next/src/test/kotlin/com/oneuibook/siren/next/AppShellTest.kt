package com.oneuibook.siren.next

import android.content.Context
import android.content.pm.ApplicationInfo
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

/** N0: own package next to Siren, and the security settings CLAUDE.md asks for (no backup, no cleartext). */
@RunWith(RobolectricTestRunner::class)
class AppShellTest {
    private val ctx = (RuntimeEnvironment.getApplication() as Context)

    @Test fun installsBesideSiren() {
        assertEquals("io.github.ihaival.siren.next", ctx.packageName)
        // (user 12-07 21:02 KST: the test build is labelled "Siren (테스트)"; the release build keeps "Siren")
        assertEquals("Siren (Test)", ctx.getString(R.string.app_name))
    }

    @Test fun backupIsOff() {
        assertEquals(0, ctx.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test fun cleartextIsForbidden() {
        val xml = ctx.resources.getXml(R.xml.network_security_config)
        var baseConfigs = 0
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.START_TAG && xml.name == "base-config") {
                baseConfigs++
                assertEquals("false", xml.getAttributeValue("http://schemas.android.com/apk/res/android", "cleartextTrafficPermitted")
                    ?: xml.getAttributeValue(null, "cleartextTrafficPermitted"))
            }
            // no domain may switch cleartext back on
            if (xml.eventType == XmlPullParser.START_TAG && xml.name == "domain-config") {
                assertTrue(xml.getAttributeValue(null, "cleartextTrafficPermitted") != "true")
            }
        }
        assertEquals(1, baseConfigs)
    }

    @Test fun shellStarts() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use { assertTrue(!it.get().isFinishing) }
    }

    /** User 12-22: the new version's notification, tapped with the app closed and then with it open: 정보, one offer each. */
    @Test fun theUpdateNotificationOpensAboutWithTheOffer() {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        val fetch = com.oneuibook.siren.next.settings.Updater.fetch
        com.oneuibook.siren.next.settings.Updater.fetch = { """[{"tag_name":"next-v99.1.0","body":"notes","assets":[]}]""" }
        val about = com.oneuibook.siren.next.browse.Route.Settings("about")
        val tap = android.content.Intent(ctx, MainActivity::class.java).setAction(com.oneuibook.siren.next.settings.UpdateNotice.ACTION_OPEN)
        fun offers() = org.robolectric.shadows.ShadowDialog.getShownDialogs().size
        fun waitFor(n: Int) {
            var i = 0
            while (i++ < 200 && offers() < n) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS) }
            assertEquals(n, offers())
        }
        try {
            val a = Robolectric.buildActivity(MainActivity::class.java, tap).setup()
            waitFor(1)
            assertEquals(about, app.browse.stack().last())
            a.newIntent(tap)
            waitFor(2)
            assertEquals("the page is not put on itself", 1, app.browse.stack().count { it == about })
            a.pause().stop().destroy()
        } finally {
            com.oneuibook.siren.next.settings.Updater.fetch = fetch
            com.oneuibook.siren.next.settings.Updater.known = null
        }
    }

    /** User 12-23 "탭이 안꺼짐?", "화면만": the Siren this one is the remote of goes away and the open player closes. */
    @Test fun thePlayerOpenOnAnotherSirenClosesOnceThatOneIsGone() {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        app.noSession = true // (the other Siren's song has a media session, and Robolectric no service to bind)
        val s = com.oneuibook.siren.next.link.old.LinkSession(com.oneuibook.siren.next.link.old.LinkSession.DEVICE, playing = true, atMs = System.currentTimeMillis(),
            songs = listOf(com.oneuibook.siren.next.link.old.LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)))
        fun drive() = com.oneuibook.siren.next.selftest.SelfTest.drive
        fun waitUntil(what: String, f: () -> Boolean) {
            var i = 0
            while (i++ < 40 && !f()) com.oneuibook.siren.next.ui.Frames.run(80)
            assertTrue(what + ", " + drive()?.state(), f())
        }
        com.oneuibook.siren.next.ui.Frames.pace()
        com.oneuibook.siren.next.ui.Frames.fresh()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val fold = com.oneuibook.siren.next.link.OldSirens(app).device("foldfold01", "Z Fold6", "FOLDABLE")
            fold.shows(s)
            waitUntil("the player is there") { drive() != null }
            drive()!!.open(true)
            waitUntil("open") { drive()!!.state().let { it.isOpen && it.settled } }
            fold.leave()
            waitUntil("closed by itself") { drive()!!.state().let { !it.isOpen && it.settled } }
            assertEquals("Idol", app.store.value.track!!.title)
            assertTrue(!app.store.value.playback.playing)
            // (opened again by hand it stays: the word was for once)
            drive()!!.open(true)
            waitUntil("open again") { drive()!!.state().let { it.isOpen && it.settled } }
        } finally {
            app.link.remote.end(false)
            a.pause().stop().destroy()
        }
    }
}
