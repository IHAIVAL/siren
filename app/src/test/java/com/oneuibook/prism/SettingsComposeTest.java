package com.oneuibook.prism;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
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
import static org.junit.Assert.assertTrue;

/**
 * Code modernization (user 2026-12-02): the About page moved to Compose (SettingsCompose). It must show the same
 * words, look the same as the View page it replaced (rebuilt here from the old code), and its switch must still save.
 * The same for the General page (app language), the scrobbling page, the ReplayGain / balance page and the equalizer. Saves *_views.png / *_compose.png (light and dark) side by side.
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
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().remove(Updater.PREF_AUTO).remove("source").remove("theme").remove("lang").remove(Scrobbler.P_SPOTIFY).remove(BitPerfect.PREF_BALANCE).remove(BitPerfect.PREF_REPLAYGAIN).commit();
        Eq.setPreset(RuntimeEnvironment.getApplication(), 0);
        Eq.setOn(RuntimeEnvironment.getApplication(), false);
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

    /** The General page as it was built with Views until 2026-12-03. */
    static final class ViewGeneral extends Settings.Sub {
        ViewGeneral(MainActivity m) { super(m, R.string.set_general); }

        @Override void build() {
            MainActivity m = main;
            String cur = MainActivity.prefs(m).getString("lang", "system");
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.set_language));
            String[][] opts = {{"system", m.getString(R.string.lang_system)}, {"ko", "한국어"}, {"en", "English"}, {"ja", "日本語"}};
            for (String[] o : opts) g.option(o[1], o[0].equals(cur), v -> { });
            content.addView(g, Widgets.MW);
        }
    }

    @Test public void generalInComposeLooksTheSameAndPicksTheLanguage() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).putString("lang", "ko")
                    .putString("theme", dark ? "dark" : "light").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            String tag = dark ? "_dark" : "";

            a.push(new ViewGeneral(a)); idle(900);
            Bitmap views = shot(a, "general_views" + tag);
            a.pop(); idle(500);
            a.push(new Settings.GeneralPage(a)); idle(900);
            Bitmap compose = shot(a, "general_compose" + tag);
            View cv = ComposeText.find(a.currentPage());
            String t = ComposeText.of(cv);
            for (String s : new String[]{a.getString(R.string.set_language), a.getString(R.string.lang_system), "한국어", "English", "日本語"})
                assertTrue("General shows \"" + s + "\":\n" + t, t.contains(s));
            assertSamePicture("general" + tag, views, compose);

            if (dark) {
                // picking a language saves it (and the app restarts in it)
                ComposeText.tapText(cv, "English");
                idle(300);
                assertEquals("en", MainActivity.prefs(a).getString("lang", "system"));
            } else {
                c.pause().stop().destroy();
            }
        }
    }

    /** The scrobbling page as it was built with Views until 2026-12-03 (nothing connected). */
    static final class ViewScrobble extends Settings.Sub {
        ViewScrobble(MainActivity m) { super(m, R.string.scrobble); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group lf = new Widgets.Group(m, "Last.fm");
            lf.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.lastfm_connect), null, true, v -> { });
            content.addView(lf, Widgets.MW);
            Widgets.Group lb = new Widgets.Group(m, "ListenBrainz");
            lb.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.lb_connect), null, true, v -> { });
            content.addView(lb, Widgets.MW);
            Widgets.Group o = new Widgets.Group(m, null);
            Settings.toggleRow(o, Icons.SPOTIFY, m.getString(R.string.scrobble_spotify), Scrobbler.P_SPOTIFY, false, null);
            content.addView(o, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.scrobble_note)));
        }
    }

    @Test public void scrobbleInComposeLooksTheSameAndStillConnects() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).remove(Scrobbler.P_SPOTIFY)
                    .putString("theme", dark ? "dark" : "light").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            String tag = dark ? "_dark" : "";
            assertTrue("nothing connected in the test", !Scrobbler.lastfmOn(a) && !Scrobbler.listenBrainzOn(a) && Scrobbler.pendingCount(a) == 0);

            a.push(new ViewScrobble(a)); idle(900);
            Bitmap views = shot(a, "scrobble_views" + tag);
            a.pop(); idle(500);
            a.push(new Settings.ScrobblePage(a)); idle(900);
            Bitmap compose = shot(a, "scrobble_compose" + tag);
            View cv = ComposeText.find(a.currentPage());
            String t = ComposeText.of(cv);
            for (String s : new String[]{"Last.fm", "ListenBrainz", a.getString(R.string.lastfm_connect), a.getString(R.string.lb_connect),
                    a.getString(R.string.scrobble_spotify), a.getString(R.string.scrobble_note)})
                assertTrue("Scrobbling shows \"" + s + "\":\n" + t, t.contains(s));
            assertSamePicture("scrobble" + tag, views, compose);

            // the Spotify switch saves, and "connect" opens the sign-in dialog
            assertTrue(!ComposeText.switchOn(cv, 0));
            ComposeText.tapSwitch(cv, 0);
            idle(400);
            assertTrue(MainActivity.prefs(a).getBoolean(Scrobbler.P_SPOTIFY, false));
            ComposeText.tapText(cv, a.getString(R.string.lb_connect));
            idle(400);
            android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue("the ListenBrainz sign-in dialog opened", d != null && d.isShowing());
            d.dismiss();
            idle(200);
            c.pause().stop().destroy();
        }
    }

    /** The ReplayGain / balance page as it was built with Views until 2026-12-03. */
    static final class ViewDsp extends Settings.Sub {
        ViewDsp(MainActivity m) { super(m, R.string.bpa_dsp_section); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group dspG = new Widgets.Group(m, m.getString(R.string.bpa_dsp_section));
            Settings.toggleRow(dspG, Icons.WAVE, m.getString(R.string.bpa_replaygain), BitPerfect.PREF_REPLAYGAIN, false, null);
            int curBal = BitPerfect.balance(m);
            dspG.row(Icons.SLIDERS, Ui.ACCENT, m.getString(R.string.bpa_balance), Settings.BitPerfectAssistPage.formatBalance(m, curBal), false, null);
            dspG.card.addView(new Widgets.GlassSlider(m, (curBal + 100) / 200f, 20), Widgets.MW);
            content.addView(dspG, Widgets.MW);
        }
    }

    @Test public void balanceInComposeLooksTheSameAndSlides() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false)
                    .putInt(BitPerfect.PREF_BALANCE, dark ? -40 : 0).remove(BitPerfect.PREF_REPLAYGAIN)
                    .putString("theme", dark ? "dark" : "light").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            String tag = dark ? "_dark" : "";

            a.push(new ViewDsp(a)); idle(900);
            Bitmap views = shot(a, "dsp_views" + tag);
            a.pop(); idle(500);
            a.push(new Settings.BitPerfectDspPage(a)); idle(900);
            Bitmap compose = shot(a, "dsp_compose" + tag);
            View cv = ComposeText.find(a.currentPage());
            String t = ComposeText.of(cv);
            for (String s : new String[]{a.getString(R.string.bpa_dsp_section), a.getString(R.string.bpa_replaygain), a.getString(R.string.bpa_balance),
                    Settings.BitPerfectAssistPage.formatBalance(a, dark ? -40 : 0)})
                assertTrue("Balance page shows \"" + s + "\":\n" + t, t.contains(s));
            assertSamePicture("dsp" + tag, views, compose);

            // a tap near the right end of the slider moves the balance right (in 10% steps), and the switch saves
            ComposeText.tapTag(cv, "balance", 0.9f);
            idle(300);
            assertEquals(90, MainActivity.prefs(a).getInt(BitPerfect.PREF_BALANCE, 0));
            ComposeText.tapSwitch(cv, 0);
            idle(300);
            assertTrue(MainActivity.prefs(a).getBoolean(BitPerfect.PREF_REPLAYGAIN, false));
            c.pause().stop().destroy();
        }
    }

    /** The equalizer page as it was built with Views until 2026-12-03. */
    static final class ViewEq extends Settings.Sub {
        ViewEq(MainActivity m) { super(m, R.string.eq_title); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, null);
            Settings.toggleRow(g, Icons.WAVE, m.getString(R.string.eq_use), Eq.PREF_ON, false, null);
            content.addView(g, Widgets.MW);
            Widgets.Group bg = new Widgets.Group(m, m.getString(R.string.eq_bands));
            Eq.Bands bands = new Eq.Bands(m);
            bands.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
            bg.card.addView(bands, Widgets.MW);
            content.addView(bg, Widgets.MW);
            Widgets.Group pg = new Widgets.Group(m, m.getString(R.string.eq_presets));
            int cur = MainActivity.prefs(m).getInt(Eq.PREF_PRESET, 0);
            for (int i = 0; i < Eq.PRESET_NAMES.length; i++) pg.option(m.getString(Eq.PRESET_NAMES[i]), i == cur, v -> { });
            if (cur < 0) pg.option(m.getString(R.string.eq_custom), true, null);
            content.addView(pg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.eq_note)));
        }
    }

    @Test public void equalizerInComposeLooksTheSameAndPicksPresets() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false)
                    .putString("theme", dark ? "dark" : "light").commit();
            Eq.setPreset(app, 0);
            Eq.setOn(app, false);
            if (dark) Eq.setGain(app, 3, 4f);   // a band moved by hand: the "custom" row shows
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            String tag = dark ? "_dark" : "";

            a.push(new ViewEq(a)); idle(900);
            Bitmap views = shot(a, "eq_views" + tag);
            a.pop(); idle(500);
            a.push(new Settings.EqPage(a)); idle(900);
            Bitmap compose = shot(a, "eq_compose" + tag);
            View cv = ComposeText.find(a.currentPage());
            String t = ComposeText.of(cv);
            for (String s : new String[]{a.getString(R.string.eq_use), a.getString(R.string.eq_bands), a.getString(R.string.eq_presets),
                    a.getString(Eq.PRESET_NAMES[0]), a.getString(Eq.PRESET_NAMES[1]), a.getString(R.string.eq_note)})
                assertTrue("Equalizer shows \"" + s + "\":\n" + t, t.contains(s));
            if (dark) assertTrue("custom row", t.contains(a.getString(R.string.eq_custom)));
            assertSamePicture("eq" + tag, views, compose);

            // picking a preset applies it and turns the equalizer on
            ComposeText.tapText(cv, a.getString(Eq.PRESET_NAMES[1]));
            idle(500);
            assertEquals(1, MainActivity.prefs(a).getInt(Eq.PREF_PRESET, 0));
            assertTrue(Eq.on(a));
            c.pause().stop().destroy();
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
            String t = ComposeText.of(ComposeText.find(a.currentPage()));
            for (String s : new String[]{a.getString(R.string.version), MainActivity.VERSION, a.getString(R.string.music_service),
                    "Spotify · " + a.getString(R.string.source_local), a.getString(R.string.lyrics_source), a.getString(R.string.upd_group),
                    a.getString(R.string.upd_check), a.getString(R.string.upd_auto), a.getString(R.string.about_note),
                    a.getString(R.string.about_based_on)})
                assertTrue("About shows \"" + s + "\":\n" + t, t.contains(s));

            assertSamePicture("about" + tag, views, compose);

            // the auto-update switch still saves
            View cv = ComposeText.find(a.currentPage());
            boolean before = MainActivity.prefs(a).getBoolean(Updater.PREF_AUTO, true);
            assertEquals("the switch shows the saved setting", before, ComposeText.switchOn(cv, 0));
            ComposeText.tapSwitch(cv, 0);
            idle(400);
            assertEquals(!before, MainActivity.prefs(a).getBoolean(Updater.PREF_AUTO, true));
            // reopened, the page's switch shows the new setting. (Not read off the same page after the tap: under
            // Robolectric, Compose's frame clock stays with the first test's Choreographer, so later tests in the run
            // never recompose; a new composition reads the state afresh.)
            a.pop(); idle(500);
            a.push(new Settings.AboutPage(a)); idle(900);
            assertEquals(!before, ComposeText.switchOn(ComposeText.find(a.currentPage()), 0));
            c.pause().stop().destroy();
        }
    }

    /** The same picture: only text anti-aliasing may differ (under 1% of the pixels by more than 48 of 255). */
    private static void assertSamePicture(String what, Bitmap views, Bitmap compose) {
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
        System.out.println(what + ": " + off + " of " + total + " pixels differ (" + share * 100 + "%)");
        assertTrue(what + " in Compose looks like the View page (" + share * 100 + "% of pixels differ)", share < 0.01f);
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
