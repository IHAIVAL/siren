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
 * User 2026-12-01 ("애니메이션들 120프레임 기준 맞아?"): frames coming one after another ask the window for the display's
 * highest rate; a slow drift does not, and the ask goes away once the frames stop.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RefreshRateTest {
    @Test public void backToBackFramesAskForTheHighestRateUntilTheyStop() {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().putString("source", "local").putBoolean("lyrics", false).commit();
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        MainActivity a = c.get();
        try {
            ShadowLooper.idleMainLooper(1000, java.util.concurrent.TimeUnit.MILLISECONDS);
            float top = a.highestRefreshRate();
            assertTrue("the display reports a rate", top > 0f);
            assertFalse("a still screen asks for nothing", a.rateFast);

            // the player's background drift: one frame in 66 ms
            long t = android.os.SystemClock.uptimeMillis();
            a.noteFrameForRate(t);
            a.noteFrameForRate(t + 66);
            assertFalse("a slow drift asks for nothing", a.rateFast);
            assertEquals(0f, a.getWindow().getAttributes().preferredRefreshRate, 0f);

            // an animation: frames 8 ms apart
            a.noteFrameForRate(t + 74);
            assertTrue("frames back to back ask for the highest rate", a.rateFast);
            assertEquals(top, a.getWindow().getAttributes().preferredRefreshRate, 0f);

            // the frames stop: the ask goes away
            ShadowLooper.idleMainLooper(MainActivity.RATE_IDLE_MS * 3, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse("no frames for a while: the ask goes away", a.rateFast);
            assertEquals(0f, a.getWindow().getAttributes().preferredRefreshRate, 0f);
        } finally {
            c.pause().stop().destroy();
        }
    }
}
