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

    /** applicationId differs from the namespace: the icon switch must name the aliases by namespace. */
    @Test public void appIconSwitchUsesNamespaceAliases() {
        android.content.Context app = RuntimeEnvironment.getApplication();
        android.content.pm.PackageManager pm = app.getPackageManager();
        assertEquals("io.github.ihaival.siren", app.getPackageName());
        assertEquals("com.oneuibook.prism", Settings.AppearancePage.launcherAliasPrefix());
        for (String key : new String[]{"neon", "bloom", "classic"}) {
            Settings.AppearancePage.applyAppIcon(app, key);
            for (String[] a : new String[][]{{"classic", "LauncherClassic"}, {"neon", "LauncherNeon"}, {"bloom", "LauncherBloom"}}) {
                int want = a[0].equals(key) ? android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
                assertEquals(key + " → " + a[1], want, pm.getComponentEnabledSetting(
                        new android.content.ComponentName(app.getPackageName(), "com.oneuibook.prism." + a[1])));
            }
        }
    }

    /** Search suggestions no longer go through YouTube Music: own class, canned transport. */
    @Test public void searchSuggestionsWork() {
        assertEquals(java.util.Arrays.asList("vaundy", "vaundy tokyo flash"),
                SearchSuggest.parse("[\"vau\",[\"vaundy\",\" \",\"vaundy\",\"vaundy tokyo flash\"]]"));
        kotlin.jvm.functions.Function1<? super String, String> old = SearchSuggest.transport;
        final String[] asked = new String[1];
        SearchSuggest.transport = url -> { asked[0] = url; return "[\"zer\",[\"zero vaundy\",\"zero\"]]"; };
        try {
            final java.util.List<String> got = new java.util.ArrayList<>();
            SearchSuggest.fetch(" zer ", got::addAll);
            for (int i = 0; i < 200 && got.isEmpty(); i++) {
                try { Thread.sleep(10); } catch (InterruptedException ignored) {}
                idle(16);
            }
            assertEquals(java.util.Arrays.asList("zero vaundy", "zero"), got);
            org.junit.Assert.assertTrue(asked[0], asked[0].startsWith("https://suggestqueries.google.com/") && asked[0].endsWith("&q=zer"));
        } finally {
            SearchSuggest.transport = old;
        }
    }

    @Test public void redirectUriUsesSirenScheme() {
        assertEquals("sirenmusic://callback", Spotify.REDIRECT);
    }
}
