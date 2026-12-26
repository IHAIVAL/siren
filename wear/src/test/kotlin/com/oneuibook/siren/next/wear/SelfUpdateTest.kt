package com.oneuibook.siren.next.wear

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.Signature
import android.content.pm.SigningInfo
import com.oneuibook.siren.next.watch.WatchOffer
import com.oneuibook.siren.next.watch.WatchTold
import com.oneuibook.siren.next.watch.WatchTold.How
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import java.security.MessageDigest

/** 워치 앱이 스스로 업데이트: what the watch takes from the phone, what it does not, and what it says of it. */
@RunWith(RobolectricTestRunner::class)
class SelfUpdateTest {
    private val c = RuntimeEnvironment.getApplication()
    private val pm = shadowOf(c.packageManager)
    private val installer get() = c.packageManager.packageInstaller
    private val told = ArrayList<Pair<String, WatchTold?>>()
    private var screen = false
    private val say = SelfUpdate.say
    private val onScreen = SelfUpdate.onScreen

    private val bytes = ByteArray(5000) { it.toByte() }
    private val offer = WatchOffer(200, bytes.size.toLong(), MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })

    private fun signed(vararg by: String) = Shadow.newInstanceOf(SigningInfo::class.java).also { shadowOf(it).setSignatures(by.map { s -> Signature(s) }.toTypedArray()) }

    @Before fun aWatch() {
        SelfUpdate.say = { _, node, a -> told += node to WatchTold.of(a.have) }
        SelfUpdate.onScreen = { screen }
        pm.getInternalMutablePackageInfo(c.packageName).apply { longVersionCode = 199; signingInfo = signed(OURS) }
        pm.setCanRequestPackageInstalls(true)
        inside()
    }
    @After fun back() { SelfUpdate.say = say; SelfUpdate.onScreen = onScreen }

    /** What the watch finds in the file that comes. */
    private fun inside(pkg: String = c.packageName, build: Long = 200, key: String = OURS) =
        pm.setPackageArchiveInfo(SelfUpdate.file(c).path, PackageInfo().apply { packageName = pkg; longVersionCode = build; signingInfo = signed(key) })

    private fun came(o: WatchOffer = offer, b: ByteArray = bytes) { assertTrue(SelfUpdate.offered(c, o, "phone")); SelfUpdate.file(c).writeBytes(b); SelfUpdate.arrived(c) }
    private fun hows() = told.map { assertEquals("phone", it.first); it.second?.how }.also { told.clear() }
    /** The system's word on it. */
    private fun word(status: Int, session: Int = installer.mySessions.last().sessionId, more: Intent.() -> Unit = {}) {
        UpdateWord().onReceive(c, Intent(c, UpdateWord::class.java).putExtra(PackageInstaller.EXTRA_SESSION_ID, session).putExtra(PackageInstaller.EXTRA_STATUS, status).apply(more))
        SelfUpdate.go { }.get()
    }
    private fun note() = shadowOf(c.getSystemService(NotificationManager::class.java)).getNotification(SelfUpdate.ID)

    @Test fun theNewOneIsPutInItsOwnPlace() {
        came()
        assertEquals(listOf(How.HERE), hows())
        val s = installer.mySessions.single()
        assertEquals("only ever itself", c.packageName, s.appPackageName)
        word(PackageInstaller.STATUS_SUCCESS); assertEquals("the new one says so, not this one", emptyList<How>(), hows())
        // the new one's first run
        pm.getInternalMutablePackageInfo(c.packageName).longVersionCode = 200
        UpdateWord().onReceive(c, Intent(Intent.ACTION_MY_PACKAGE_REPLACED)); SelfUpdate.go { }.get()
        assertEquals(listOf(How.IN), hows()); assertFalse("nothing of it is kept", SelfUpdate.file(c).exists())
        // (put there by hand another time: there is no phone waiting for a word)
        UpdateWord().onReceive(c, Intent(Intent.ACTION_MY_PACKAGE_REPLACED)); SelfUpdate.go { }.get(); assertEquals(emptyList<How>(), hows())
    }

    @Test fun whatIsNotTakenIsNotEvenSent() {
        assertFalse(SelfUpdate.offered(c, offer.copy(build = 199), "phone")); assertFalse(SelfUpdate.offered(c, offer.copy(build = 198), "phone"))
        assertEquals(listOf(How.IN, How.IN), hows())
        assertFalse(SelfUpdate.offered(c, offer.copy(bytes = Long.MAX_VALUE / 8), "phone")); assertEquals(listOf(How.FULL), hows())
        pm.setCanRequestPackageInstalls(false)
        assertFalse(SelfUpdate.offered(c, offer, "phone")); assertEquals(listOf(How.BARRED), hows())
    }

    @Test fun onlyThisAppNewerAndOfThisKeyIsInstalled() {
        inside(pkg = "com.example.other"); came(); assertEquals(listOf(How.BAD), hows())
        inside(key = THEIRS); came(); assertEquals(listOf(How.BAD), hows())
        inside(build = 201); came(); assertEquals("another build than was said", listOf(How.BAD), hows())
        inside(); came(b = bytes.copyOf(4000)); assertEquals("cut short", listOf(How.BAD), hows())
        came(b = bytes.clone().also { it[7] = 0x55 }); assertEquals("changed on the way", listOf(How.BAD), hows())
        assertEquals("nothing of these is left with the installer", 0, installer.mySessions.count { it.isActive })
        assertFalse(SelfUpdate.file(c).exists())
    }

    @Test fun itWaitsWhileSirenIsOnTheScreen() {
        screen = true; came()
        assertEquals(listOf(How.LATER), hows()); assertEquals(0, installer.mySessions.size)
        // (sent once more by a phone that did not hear: it is there already)
        assertFalse(SelfUpdate.offered(c, offer, "phone")); assertEquals(listOf(How.LATER), hows())
        SelfUpdate.cut(c); assertTrue("and stays, though that way was closed", SelfUpdate.file(c).exists())
        screen = false; SelfUpdate.left(c); SelfUpdate.go { }.get()
        assertEquals(listOf(How.HERE), hows()); assertEquals(1, installer.mySessions.size)
    }

    @Test fun oneCutOnTheWayIsForgotten() {
        assertTrue(SelfUpdate.offered(c, offer, "phone")); SelfUpdate.file(c).writeBytes(bytes.copyOf(100))
        SelfUpdate.cut(c)
        assertFalse(SelfUpdate.file(c).exists()); assertFalse(SelfUpdate.awaits(c, offer))
        SelfUpdate.left(c); SelfUpdate.go { }.get(); assertEquals(emptyList<How>(), hows())
    }

    @Test fun whereTheWatchAsksOneTapDoesIt() {
        shadowOf(c).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        came(); hows()
        val question = Intent("the.watchs.own.question").setPackage("com.android.packageinstaller")
        word(PackageInstaller.STATUS_PENDING_USER_ACTION) { putExtra(Intent.EXTRA_INTENT, question) }
        assertEquals(listOf(How.TAP), hows())
        assertEquals(c.getString(R.string.update_tap), note()!!.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertEquals("the.watchs.own.question", shadowOf(note()!!.contentIntent).savedIntent.action)
        // (the notification was wiped away: opening Siren asks again, over it)
        screen = true; SelfUpdate.shown(c); SelfUpdate.go { }.get()
        assertEquals(listOf(How.HERE), hows())
        word(PackageInstaller.STATUS_PENDING_USER_ACTION) { putExtra(Intent.EXTRA_INTENT, question) }
        assertEquals("the.watchs.own.question", shadowOf(c).nextStartedActivity.action); assertNull(note())
        word(PackageInstaller.STATUS_FAILURE_ABORTED)
        assertEquals(listOf(How.TAP, How.DECLINED), hows())
        SelfUpdate.shown(c); SelfUpdate.go { }.get(); assertEquals("a no is a no", emptyList<How>(), hows())
    }

    @Test fun anEarlierTrysWordMeansNothing() {
        came(); val first = installer.mySessions.last().sessionId
        SelfUpdate.arrived(c); hows()
        assertTrue(installer.mySessions.last().sessionId != first)
        word(PackageInstaller.STATUS_FAILURE_ABORTED, first); assertEquals(emptyList<How>(), hows())
        assertNotNull(SelfUpdate.file(c).takeIf { it.exists() })
        word(PackageInstaller.STATUS_FAILURE_STORAGE); assertEquals(listOf(How.FULL), hows())
        came(); hows()
        word(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) { putExtra(PackageInstaller.EXTRA_STATUS_MESSAGE, "INSTALL_FAILED_NO_MATCHING_ABIS") }
        assertEquals(WatchTold(How.REFUSED, "INSTALL_FAILED_NO_MATCHING_ABIS"), told.single().second)
    }

    private companion object { const val OURS = "3082aa"; const val THEIRS = "3082bb" }
}
