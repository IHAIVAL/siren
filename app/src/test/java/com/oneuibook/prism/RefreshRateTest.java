package com.oneuibook.prism;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;


/**
 * User 2026-12-01 ("애니메이션들 120프레임 기준 맞아?"): frames coming one after another make the screen's views ask
 * for the high frame-rate category; a slow drift does not, and the ask goes away once the frames stop. The window's own
 * settings are left alone (changing them lays the window out again).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class RefreshRateTest {
    @Test public void backToBackFramesAskForTheHighestRateUntilTheyStop() {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().putString("source", "local").putBoolean("lyrics", false).commit();
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        MainActivity a = c.get();
        try {
            ShadowLooper.idleMainLooper(1000, java.util.concurrent.TimeUnit.MILLISECONDS);
            float before = a.getWindow().getAttributes().preferredRefreshRate;
            android.view.View root = a.np.getRootView().findViewById(android.R.id.content);
            root = ((android.view.ViewGroup) root).getChildAt(0);
            assertFalse("a still screen asks for nothing", a.rateFast);

            // the player's background drift: one frame in 66 ms
            long t = android.os.SystemClock.uptimeMillis();
            a.noteFrameForRate(t);
            a.noteFrameForRate(t + 66);
            assertFalse("a slow drift asks for nothing", a.rateFast);
            assertTrue(Float.isNaN(root.getRequestedFrameRate()));

            // an animation: frames 8 ms apart
            a.noteFrameForRate(t + 74);
            assertTrue("frames back to back ask for the highest rate", a.rateFast);
            assertEquals(android.view.View.REQUESTED_FRAME_RATE_CATEGORY_HIGH, root.getRequestedFrameRate(), 0f);
            assertEquals("the player too", android.view.View.REQUESTED_FRAME_RATE_CATEGORY_HIGH, a.np.getRequestedFrameRate(), 0f);
            assertEquals("the window's settings left alone", before, a.getWindow().getAttributes().preferredRefreshRate, 0f);

            // the frames stop: the ask goes away
            ShadowLooper.idleMainLooper(MainActivity.RATE_IDLE_MS * 3, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse("no frames for a while: the ask goes away", a.rateFast);
            assertTrue(Float.isNaN(root.getRequestedFrameRate()));
            assertTrue(Float.isNaN(a.np.getRequestedFrameRate()));
        } finally {
            c.pause().stop().destroy();
        }
    }
}
