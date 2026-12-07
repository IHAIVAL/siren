package com.oneuibook.siren.next.playback

import android.content.Intent
import android.content.pm.PackageManager
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2.0.0 (user 12-07 "kwgt 이거 또 안뜸"): widget apps such as KWGT list music players by asking which services answer
 * the media browser action. 0.20.0 answered it; Next only declared Media3's own action, so it was not in the list.
 * The playback service must answer both, exported.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaBrowserListedTest {
    @Test fun thePlaybackServiceAnswersTheMediaBrowserAction() {
        val app = RuntimeEnvironment.getApplication()
        val pm = app.packageManager
        for (action in listOf("android.media.browse.MediaBrowserService", "androidx.media3.session.MediaSessionService")) {
            val found = pm.queryIntentServices(Intent(action).setPackage(app.packageName), PackageManager.GET_RESOLVED_FILTER)
            assertTrue("$action → ${found.map { it.serviceInfo.name }}",
                found.any { it.serviceInfo.name == PlaybackService::class.java.name && it.serviceInfo.exported })
        }
    }
}
