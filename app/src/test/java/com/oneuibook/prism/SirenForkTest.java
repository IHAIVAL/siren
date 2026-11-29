package com.oneuibook.prism;

import android.content.Intent;
import android.net.Uri;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowToast;

import java.time.Duration;

import static org.junit.Assert.assertEquals;

/** Siren fork changes (docs/PLAN.md, M1 onwards). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SirenForkTest {

    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    /** Fold / unfold / rotation re-creates the activity with the same intent: the login callback must not run twice. */
    @Test public void spotifyCallbackIsNotReplayedOnRecreate() {
        RuntimeEnvironment.setQualifiers("w707dp-h823dp-xxhdpi");
        Intent cb = new Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.REDIRECT_SCHEME + "://callback?code=c&state=s"));
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, cb).setup().visible();
        idle(600);
        int afterLaunch = ShadowToast.shownToastCount();
        assertEquals("a fresh launch handles the callback once (no stored PKCE state here, so it reports a failure)", 1, afterLaunch);
        c.recreate();
        idle(600);
        assertEquals("re-creation must not handle the same callback again", afterLaunch, ShadowToast.shownToastCount());
        c.pause().stop().destroy();
    }

    @Test public void redirectUriUsesSirenScheme() {
        assertEquals("sirenmusic://callback", Spotify.REDIRECT);
    }
}
