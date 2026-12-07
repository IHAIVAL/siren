package com.oneuibook.siren.next.browse

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** 2.0.0 b68 item 10, T1: "Spotify 청취 통계 열기" opens Spotify's app, or without it Spotify's help page on the stats. */
@RunWith(RobolectricTestRunner::class)
class SpotifyStatsTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test fun withoutSpotifyTheHelpPage() {
        SpotifyStats.open(app)
        val i = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, i.action)
        assertEquals(SpotifyStats.HELP, i.dataString)
    }

    @Test fun withSpotifyItsApp() {
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(SpotifyStats.PACKAGE)
        shadowOf(app.packageManager).addResolveInfoForIntent(launch, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = SpotifyStats.PACKAGE; name = "com.spotify.music.MainActivity" }
        })
        SpotifyStats.open(app)
        val i = shadowOf(app).nextStartedActivity
        assertEquals(SpotifyStats.PACKAGE, i.component?.packageName ?: i.`package`)
    }
}
