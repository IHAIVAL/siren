package com.oneuibook.prism;

import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.After;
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

import java.time.Duration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** App tour (alpha, 2026-12-02): shown once on the first launch, steps through, ends in the Spotify setup guide. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TourTest {
    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    @After public void tearDown() {
        Settings.TourPage.autoInTests = false;
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit()
                .remove(Settings.TourPage.PREF_SEEN).remove("client_id").remove("source").commit();
    }

    private static ActivityController<MainActivity> launch() {
        RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        idle(900);
        return c;
    }

    @Test public void firstLaunchShowsTheTourOnceAndEndsInTheSetupGuide() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().remove(Settings.TourPage.PREF_SEEN).remove("client_id")
                .putString("source", "local").putBoolean("lyrics", false).commit();
        Settings.TourPage.autoInTests = true;

        ActivityController<MainActivity> c = launch();
        MainActivity a = c.get();
        assertTrue("the tour opens on the first launch, not " + a.currentPage().getClass().getSimpleName(),
                a.currentPage() instanceof Settings.TourPage);
        Settings.TourPage tour = (Settings.TourPage) a.currentPage();
        int n = Settings.TourPage.TITLES.length;
        assertEquals(n, Settings.TourPage.BODIES.length);
        assertEquals(n, Settings.TourPage.ICONS.length);
        assertTrue(allText(tour).contains(a.getString(R.string.tour_1_t)));
        assertTrue(allText(tour).contains("1 / " + n));
        shot(a, "tour_01");

        for (int i = 1; i < n; i++) {
            click(tour, a.getString(R.string.tour_next));
            String t = allText(tour);
            assertTrue("step " + (i + 1) + ":\n" + t, t.contains(a.getString(Settings.TourPage.TITLES[i])) && t.contains((i + 1) + " / " + n));
            shot(a, String.format(java.util.Locale.ROOT, "tour_%02d", i + 1));
        }
        // back goes one step back
        click(tour, a.getString(R.string.tour_prev));
        assertTrue(allText(tour).contains(a.getString(Settings.TourPage.TITLES[n - 2])));
        click(tour, a.getString(R.string.tour_next));
        // without a Client ID the last card leads into the Spotify setup guide
        assertTrue(allText(tour).contains(a.getString(R.string.tour_9_setup)));
        click(tour, a.getString(R.string.setup_spotify));
        idle(400);
        assertTrue("the setup guide follows, not " + a.currentPage().getClass().getSimpleName(), a.currentPage() instanceof Settings.SetupGuidePage);
        assertTrue(MainActivity.prefs(app).getBoolean(Settings.TourPage.PREF_SEEN, false));
        c.pause().stop().destroy();

        // the second launch goes straight to the app
        ActivityController<MainActivity> c2 = launch();
        assertTrue("no tour on the second launch", !(c2.get().currentPage() instanceof Settings.TourPage));
        c2.pause().stop().destroy();
    }

    @Test public void settingsOpensTheTourAgain() {
        Context app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putBoolean(Settings.TourPage.PREF_SEEN, true).putString("source", "local").putBoolean("lyrics", false).commit();
        ActivityController<MainActivity> c = launch();
        MainActivity a = c.get();
        a.push(new Settings.SettingsPage(a)); idle(500);
        click(a.currentPage(), a.getString(R.string.tour_title));
        idle(400);
        assertTrue(a.currentPage() instanceof Settings.TourPage);
        // skip on the first card closes it (and opens the setup guide while Spotify is not set up)
        click(a.currentPage(), a.getString(R.string.tour_skip));
        idle(400);
        assertTrue(a.currentPage() instanceof Settings.SetupGuidePage);
        c.pause().stop().destroy();
    }

    private static void click(View root, String text) {
        View v = findText(root, text);
        if (v == null) {
            // (the Settings list is drawn in Compose since 2026-12-03: tap its row)
            View compose = ComposeText.find(root);
            assertTrue("'" + text + "' is on the page:\n" + allText(root), compose != null && ComposeText.of(compose).contains(text));
            ComposeText.tapText(compose, text);
            idle(300);
            return;
        }
        View x = v;
        while (x != null && !x.hasOnClickListeners()) x = x.getParent() instanceof View ? (View) x.getParent() : null;
        assertTrue("clickable", x != null);
        x.performClick();
        idle(300);
    }

    private static View findText(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { View r = findText(g.getChildAt(i), text); if (r != null) return r; }
        }
        return null;
    }

    private static String allText(View v) {
        StringBuilder sb = new StringBuilder();
        collect(v, sb);
        return sb.toString();
    }

    private static void collect(View v, StringBuilder sb) {
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        sb.append(ComposeText.of(v));   // (pages drawn in Compose: their Text)
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    private static void shot(MainActivity a, String name) throws Exception {
        View d = a.getWindow().getDecorView();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(d.getWidth(), d.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        d.draw(new android.graphics.Canvas(b));
        java.io.File out = new java.io.File(System.getProperty("prism.output"));
        out.mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(out, name + ".png"))) {
            b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
        }
        b.recycle();
    }
}
