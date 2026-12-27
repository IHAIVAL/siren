package com.oneuibook.siren.next.selftest

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.link.OldSirens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * The self test's line on Siren 링크: three reports of 3.21.0 said "off" with the link on and three Sirens found, since it asked
 * for the code of a 2.9.0 group, which no later group has.
 */
@RunWith(RobolectricTestRunner::class)
class LinkLineTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    @Test fun aLinkThatIsOnIsSaidSoAndItsTroubleIsAWarning() {
        val link = app.link
        assertEquals("INFO" to "off", SelfTest.linkLines(link).let { it.first to it.second })
        shadowOf(app).grantPermissions(Link.PERMISSION)
        app.store.update { it.copy(playback = it.playback.copy(playing = true)) }
        link.newGroup()
        try {
            OldSirens(app).device("tabtabtabtab", "Tab", "TABLET")
            val (status, short, all) = SelfTest.linkLines(link)
            assertEquals(all, "INFO" to "found 1", status to short)
            assertTrue(all, "on: true, paired: true" in all && "TABLET" in all)

            link.core.trouble(Service.SIREN, "look: 3", true)
            val bad = SelfTest.linkLines(link)
            assertEquals(bad.third, "WARN" to "found 1, network problem", bad.first to bad.second)
            assertTrue(bad.third, "network problem: look: 3" in bad.third)
        } finally { link.setOn(false) }
        assertEquals("off", SelfTest.linkLines(link).second)
    }

    /** (The permission is Android 17's, which no test runs on.) */
    @Test fun whatIsMissingIsNamed() {
        assertEquals("INFO" to "on, not paired with another device", SelfTest.linkVerdict(on = true, paired = false, permitted = false, problem = "", found = 0, remote = false))
        assertEquals("WARN" to "local network permission not given", SelfTest.linkVerdict(on = true, paired = true, permitted = false, problem = "", found = 0, remote = false))
        assertEquals("INFO" to "found 3, remote", SelfTest.linkVerdict(on = true, paired = true, permitted = true, problem = "", found = 3, remote = true))
    }
}
