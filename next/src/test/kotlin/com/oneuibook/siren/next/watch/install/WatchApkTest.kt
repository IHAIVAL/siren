package com.oneuibook.siren.next.watch.install

import com.oneuibook.siren.next.watch.install.WatchApk.Of
import com.oneuibook.siren.next.watch.install.WatchApk.Wrong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.security.MessageDigest

/** 폰에서 워치 앱 설치: nothing but this build's own watch app is ever sent. */
@RunWith(RobolectricTestRunner::class)
class WatchApkTest {
    private val bytes = "the watch app".toByteArray()
    private val sum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private val me = Of("io.github.ihaival.siren.next", setOf("aa", "bb"), 190)

    @Test fun oursOfThisBuildIsSent() {
        assertNull(WatchApk.wrong(bytes, sum + "\n", me.copy(keys = setOf("bb")), me, 190))
    }

    @Test fun anythingElseIsNot() {
        assertEquals(Wrong.CHANGED, WatchApk.wrong(bytes + 1, sum, me, me, 190))
        assertEquals(Wrong.CHANGED, WatchApk.wrong(bytes, "", me, me, 190))
        assertEquals(Wrong.UNREADABLE, WatchApk.wrong(bytes, sum, null, me, 190))
        assertEquals(Wrong.UNREADABLE, WatchApk.wrong(bytes, sum, me, null, 190))
        assertEquals(Wrong.PACKAGE, WatchApk.wrong(bytes, sum, me.copy(pkg = "io.github.ihaival.siren"), me, 190))
        assertEquals(Wrong.KEY, WatchApk.wrong(bytes, sum, me.copy(keys = setOf("cc")), me, 190))
        assertEquals(Wrong.KEY, WatchApk.wrong(bytes, sum, me.copy(keys = emptySet()), me.copy(keys = emptySet()), 190))
        assertEquals(Wrong.BUILD, WatchApk.wrong(bytes, sum, me.copy(build = 189), me, 190))
    }

    @Test fun aDebugBuildHasNoneInside() {
        assertEquals(null to Wrong.NOT_INSIDE, WatchApk.take(RuntimeEnvironment.getApplication()))
    }
}
