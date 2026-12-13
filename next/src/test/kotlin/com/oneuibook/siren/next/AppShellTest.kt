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
}
