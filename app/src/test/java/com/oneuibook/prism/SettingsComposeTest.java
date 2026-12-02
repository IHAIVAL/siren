package com.oneuibook.prism;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Code modernization (user 2026-12-02): the About page moved to Compose (SettingsCompose). It must show the same
 * words, look the same as the View page it replaced (rebuilt here from the old code), and its switch must still save.
 * Saves about_views.png / about_compose.png (light and dark) for a side-by-side look.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SettingsComposeTest {
    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    @After public void tearDown() {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().remove(Updater.PREF_AUTO).remove("source").remove("theme").commit();
    }

    /** The About page as it was built with Views until 2026-12-02 (Settings.AboutPage.build before the move). */
    static final class ViewAbout extends Settings.Sub {
        ViewAbout(MainActivity m) { super(m, R.string.set_about); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, null);
            g.row(Icons.INFO, Ui.ACCENT, m.getString(R.string.version), MainActivity.VERSION, false, null);
            g.row(Icons.NOTE, Ui.ACCENT, m.getString(R.string.music_service), "Spotify · " + m.getString(R.string.source_local), false, null);
            g.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.lyrics_source), "LRCLIB · NetEase · QQ · 벅스 · Kugou", false, null);
            content.addView(g, Widgets.MW);
            Widgets.Group u = new Widgets.Group(m, m.getString(R.string.upd_group));
            u.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.upd_check), MainActivity.VERSION, true, v -> { });
            Settings.toggleRow(u, Icons.CLOCK, m.getString(R.string.upd_auto), Updater.PREF_AUTO, true, null);
            content.addView(u, Widgets.MW);
            if (FrameStats.enabled) {
                Widgets.Group d = new Widgets.Group(m, null);
                d.row(Icons.WAVE, Ui.ACCENT, m.getString(R.string.frame_report), FrameStats.summaryLine(), true, v -> { });
                content.addView(d, Widgets.MW);
            }
            content.addView(Widgets.caption(m, m.getString(R.string.about_note)));
            content.addView(Widgets.caption(m, m.getString(R.string.about_based_on)));
        }
    }

    @Test public void aboutInComposeShowsTheSameWordsAndLooksTheSame() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false)
                    .putString("theme", dark ? "dark" : "light").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            String tag = dark ? "_dark" : "";

            a.push(new ViewAbout(a)); idle(900);
            Bitmap views = shot(a, "about_views" + tag);
            a.pop(); idle(500);

            a.push(new Settings.AboutPage(a)); idle(900);
            Bitmap compose = shot(a, "about_compose" + tag);
            String t = ComposeText.of(findCompose(a.currentPage()));
            for (String s : new String[]{a.getString(R.string.version), MainActivity.VERSION, a.getString(R.string.music_service),
                    "Spotify · " + a.getString(R.string.source_local), a.getString(R.string.lyrics_source), a.getString(R.string.upd_group),
                    a.getString(R.string.upd_check), a.getString(R.string.upd_auto), a.getString(R.string.about_note),
                    a.getString(R.string.about_based_on)})
                assertTrue("About shows \"" + s + "\":\n" + t, t.contains(s));

            // the same picture: only text anti-aliasing may differ
            assertEquals(views.getWidth(), compose.getWidth());
            assertEquals(views.getHeight(), compose.getHeight());
            int off = 0, total = 0;
            for (int y = 0; y < views.getHeight(); y += 2)
                for (int x = 0; x < views.getWidth(); x += 2) {
                    total++;
                    int p = views.getPixel(x, y), q = compose.getPixel(x, y);
                    int d = Math.max(Math.abs((p >> 16 & 255) - (q >> 16 & 255)),
                            Math.max(Math.abs((p >> 8 & 255) - (q >> 8 & 255)), Math.abs((p & 255) - (q & 255))));
                    if (d > 48) off++;
                }
            float share = off / (float) total;
            System.out.println("about" + tag + ": " + off + " of " + total + " pixels differ (" + share * 100 + "%)");
            assertTrue("Compose About looks like the View About (" + share * 100 + "% of pixels differ)", share < 0.01f);

            // the auto-update switch still saves
            boolean before = MainActivity.prefs(a).getBoolean(Updater.PREF_AUTO, true);
            Widgets.Toggle sw = findToggle(a.currentPage());
            assertNotNull("the auto-update switch is there", sw);
            long now = SystemClock.uptimeMillis();
            sw.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 5, 5, 0));
            sw.dispatchTouchEvent(MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, 5, 5, 0));
            idle(300);
            assertEquals(!before, MainActivity.prefs(a).getBoolean(Updater.PREF_AUTO, true));
            c.pause().stop().destroy();
        }
    }

    private static View findCompose(View v) {
        if (v instanceof androidx.compose.ui.platform.ViewRootForTest) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View f = findCompose(((ViewGroup) v).getChildAt(i));
            if (f != null) return f;
        }
        return null;
    }

    private static Widgets.Toggle findToggle(View v) {
        if (v instanceof Widgets.Toggle) return (Widgets.Toggle) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            Widgets.Toggle f = findToggle(((ViewGroup) v).getChildAt(i));
            if (f != null) return f;
        }
        return null;
    }

    private static Bitmap shot(MainActivity a, String name) throws Exception {
        View d = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(d.getWidth(), d.getHeight(), Bitmap.Config.ARGB_8888);
        d.draw(new Canvas(b));
        java.io.File out = new java.io.File(System.getProperty("prism.output"));
        out.mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(out, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        return b;
    }
}
