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
 * The same for the General page (app language), the scrobbling page and the ReplayGain / balance page. Saves *_views.png / *_compose.png (light and dark) side by side.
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
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().remove(Updater.PREF_AUTO).remove("source").remove("theme").remove("lang").remove(Scrobbler.P_SPOTIFY).remove(BitPerfect.PREF_BALANCE).remove(BitPerfect.PREF_REPLAYGAIN).remove("client_id").remove("home_order").remove("home_" + Pages.HOME_ROWS[0]).commit();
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

    /** The extended covers' list as it was built with Views (Settings.CoverFillPage before 2026-12-03), clicks left out. */
    static final class ViewCoverFills extends Settings.Sub {
        ViewCoverFills(MainActivity m) { super(m, R.string.cover_fills); }

        @Override void build() {
            MainActivity m = main;
            java.util.List<CoverFill.Entry> es = CoverFill.entries(m);
            Widgets.Group all = new Widgets.Group(m, null);
            all.row(Icons.REPEAT, Ui.ACCENT, m.getString(R.string.cover_fills_redo_all), null, false, v -> { });
            all.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.cover_fills_delete_all), null, false, v -> { });
            content.addView(all, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(es.isEmpty() ? R.string.cover_fills_empty : R.string.cover_fills_note)));
            for (CoverFill.Entry e : es) {
                Widgets.Group g = new Widgets.Group(m, e.label != null ? e.label : m.getString(R.string.cover_fills_unnamed));
                if (!e.files.isEmpty()) {
                    android.widget.ImageView iv = new android.widget.ImageView(m);
                    iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                    iv.setAdjustViewBounds(true);
                    iv.setMaxHeight(Ui.dp(220));
                    iv.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inSampleSize = 2;
                    iv.setImageBitmap(android.graphics.BitmapFactory.decodeFile(e.files.get(0).getAbsolutePath(), o));
                    g.addBlock(iv);
                }
                g.row(Icons.REPEAT, Ui.ACCENT, m.getString(e.off ? R.string.cover_fills_on : R.string.cover_fills_redo),
                        e.off ? m.getString(R.string.cover_fills_off_now) : Settings.StoragePage.mb(e.bytes), false, v -> { });
                if (!e.off) g.row(Icons.CLOSE, Ui.ACCENT, m.getString(R.string.cover_fills_off), null, false, v -> { });
                content.addView(g, Widgets.MW);
            }
        }
    }

    @Test public void coverFillsInComposeLookTheSameAndTurnOneOff() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false)
                    .putString("theme", dark ? "dark" : "light").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            try {
                // one extended cover named after its song (a tall picture, so the 220dp cap shows), one turned back to mirrors
                java.io.File dir = CoverFill.dir(a);
                dir.mkdirs();
                Bitmap pic = Bitmap.createBitmap(256, 384, Bitmap.Config.ARGB_8888);
                new Canvas(pic).drawColor(0xFF336699);
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, "42-0-128.png"))) {
                    pic.compress(Bitmap.CompressFormat.PNG, 100, o);
                }
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, "42.label"))) { o.write("Album · Artist".getBytes("UTF-8")); }
                CoverFill.forget(a, 7, true);
                String tag = dark ? "_dark" : "";
                a.push(new ViewCoverFills(a)); idle(900);
                Bitmap views = shot(a, "fills_views" + tag);
                a.pop(); idle(500);
                a.push(new Settings.CoverFillPage(a)); idle(900);
                Bitmap compose = shot(a, "fills_compose" + tag);
                View cv = ComposeText.find(a.currentPage());
                String t = ComposeText.of(cv);
                for (String s : new String[]{"Album · Artist", a.getString(R.string.cover_fills_redo_all), a.getString(R.string.cover_fills_note),
                        a.getString(R.string.cover_fills_off_now), a.getString(R.string.cover_fills_off)})
                    assertTrue("the list shows \"" + s + "\":\n" + t, t.contains(s));
                assertSamePicture("fills" + tag, views, compose);
                // "back to mirrors" turns that cover's fill off and lists it as off
                ComposeText.tapText(cv, a.getString(R.string.cover_fills_off));
                idle(500);
                boolean off = false;
                for (CoverFill.Entry e : CoverFill.entries(a)) if (e.id == 42) off = e.off;
                assertTrue("turned back to the mirrors", off);
                assertTrue("the list was made again: no cover left to turn off", !ComposeText.shows(a.currentPage(), a.getString(R.string.cover_fills_off)));
            } finally {
                CoverFill.forget(a, null, false);
                c.pause().stop().destroy();
            }
        }
    }

    /** Settings > Content as it was built with Views (Settings.ContentPage before 2026-12-03), clicks left out. */
    static final class ViewContent extends Settings.Sub {
        ViewContent(MainActivity m) { super(m, R.string.set_content); }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group g = new Widgets.Group(m, m.getString(R.string.set_home_sections));
            for (int i = 0; i < Pages.HOME_ROWS.length; i++)
                Settings.toggleRow(g, Settings.ContentPage.homeRowIcon(Pages.HOME_ROWS[i]), m.getString(Pages.HOME_ROW_TITLES[i]), "home_" + Pages.HOME_ROWS[i], true, null);
            content.addView(g, Widgets.MW);
            Widgets.Group dg = new Widgets.Group(m, m.getString(R.string.source_local));
            Settings.toggleRow(dg, Icons.ALBUM, m.getString(R.string.merge_discs), "merge_discs", true, null);
            content.addView(dg, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.merge_discs_note)));
            Widgets.Group og = new Widgets.Group(m, m.getString(R.string.home_order));
            String[] order = Pages.homeOrder(m);
            for (int i = 0; i < order.length; i++) {
                android.widget.LinearLayout row = (android.widget.LinearLayout) og.row(0, 0, m.getString(Pages.homeTitle(order[i])), null, false, null);
                row.addView(moveButton(m, true, i > 0));
                row.addView(moveButton(m, false, i < order.length - 1));
            }
            content.addView(og, Widgets.MW);
            Widgets.Group rg = new Widgets.Group(m, null);
            rg.row(Icons.REPEAT, Ui.ACCENT, m.getString(R.string.home_order_reset), null, false, v -> { });
            content.addView(rg, Widgets.MW);
        }

        private static View moveButton(MainActivity m, boolean up, boolean enabled) {
            Icons.IconView b = new Icons.IconView(m, Icons.CHEVRON_UP, 18, enabled ? Ui.ACCENT : Ui.text3());
            if (!up) b.setRotation(180);
            b.setLayoutParams(new android.widget.LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
            if (enabled) b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Ui.pressed()), null, Ui.round(0xFFFFFFFF, 100)));
            return b;
        }
    }

    /** The page's top (home sections) and its end (the order with its arrows), both themes. */
    @Test public void contentInComposeLooksTheSameAndMovesASection() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false)
                    .putString("theme", dark ? "dark" : "light").remove("home_order").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            try {
                String tag = dark ? "_dark" : "";
                a.push(new ViewContent(a)); idle(900);
                Bitmap viewsTop = shot(a, "content_views" + tag);
                a.currentPage().scroll.scrollTo(0, 1 << 20); idle(300);
                Bitmap viewsEnd = shot(a, "content_views_end" + tag);
                a.pop(); idle(500);
                a.push(new Settings.ContentPage(a)); idle(900);
                Bitmap composeTop = shot(a, "content_compose" + tag);
                a.currentPage().scroll.scrollTo(0, 1 << 20); idle(300);
                Bitmap composeEnd = shot(a, "content_compose_end" + tag);
                View cv = ComposeText.find(a.currentPage());
                String t = ComposeText.of(cv);
                for (int i = 0; i < Pages.HOME_ROWS.length; i++)
                    assertTrue("a switch for " + Pages.HOME_ROWS[i] + ":\n" + t, t.contains(a.getString(Pages.HOME_ROW_TITLES[i])));
                for (String s : new String[]{a.getString(R.string.merge_discs), a.getString(R.string.merge_discs_note), a.getString(R.string.home_order_reset)})
                    assertTrue("the page shows \"" + s + "\":\n" + t, t.contains(s));
                assertSamePicture("content" + tag, viewsTop, composeTop);
                assertSamePicture("content_end" + tag, viewsEnd, composeEnd);
                if (dark) continue;
                // the first section's switch turns it off on the home, and the page stays
                Settings.ContentPage page = (Settings.ContentPage) a.currentPage();
                ComposeText.tapSwitch(cv, 0); idle(500);
                assertTrue("first home section off", !Pages.homeRowOn(a, Pages.HOME_ROWS[0]));
                assertTrue("still on the content page", a.currentPage() == page);
                // the first section's down arrow puts it second
                String[] before = Pages.homeOrder(a);
                ComposeText.tapTag(cv, "home_down_0", 0.5f); idle(600);
                String[] after = Pages.homeOrder(a);
                assertEquals(before[1], after[0]);
                assertEquals(before[0], after[1]);
                // the first one's up arrow is grey and does nothing
                View cv2 = ComposeText.find(a.currentPage());
                ComposeText.tapTag(cv2, "home_up_0", 0.5f); idle(600);
                assertEquals(after[0], Pages.homeOrder(a)[0]);
                // reset puts the order back
                ComposeText.tapText(cv2, a.getString(R.string.home_order_reset)); idle(600);
                assertEquals(before[0], Pages.homeOrder(a)[0]);
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /** The Settings tab's list as it was built with Views (Settings.SettingsPage before 2026-12-03), clicks left out. */
    static final class ViewMain extends Page {
        ViewMain(MainActivity m) {
            super(m, m.getString(R.string.tab_settings), true);
            headerIcons = new int[]{Icons.PROFILE};
            setGrouped(true);
        }

        @Override void build() {
            MainActivity m = main;
            Widgets.Group acc = new Widgets.Group(m, m.getString(R.string.set_account));
            String who = Spotify.loggedIn() ? Widgets.nonEmpty(Spotify.userName, m.getString(R.string.connected)) : m.getString(R.string.not_connected);
            acc.row(Icons.PROFILE, Ui.ACCENT, "Spotify", who, true, v -> { });
            content.addView(acc, Widgets.MW);
            Widgets.Group app = new Widgets.Group(m, m.getString(R.string.set_application));
            int[][] rows = {{Icons.SETTINGS, R.string.set_general}, {Icons.APPEARANCE, R.string.set_appearance}, {Icons.SIDEBAR, R.string.nav_bar},
                    {Icons.CONTENT, R.string.set_content}, {Icons.WAVE, R.string.set_playback}, {Icons.HEADPHONES, R.string.sound_title},
                    {Icons.LYRICS, R.string.set_lyrics}, {Icons.STORAGE, R.string.set_storage}};
            for (int[] r : rows) app.row(r[0], Ui.ACCENT, m.getString(r[1]), null, true, v -> { });
            content.addView(app, Widgets.MW);
            Widgets.Group about = new Widgets.Group(m, null);
            about.row(Icons.INFO, Ui.ACCENT, m.getString(R.string.set_about), MainActivity.VERSION, true, v -> { });
            about.row(Icons.HOME, Ui.ACCENT, m.getString(R.string.tour_title), null, true, v -> { });
            about.row(Icons.NOTE, Ui.ACCENT, m.getString(R.string.feedback_title), null, true, v -> { });
            content.addView(about, Widgets.MW);
            Widgets.Group dbg = new Widgets.Group(m, m.getString(R.string.debug_group));
            dbg.row(Icons.CHECK, Ui.ACCENT, m.getString(R.string.selftest_title), SelfTest.summaryLine(m), true, v -> { });
            dbg.row(Icons.LYRICS, Ui.ACCENT, m.getString(R.string.lyrics_lab_title), null, true, v -> { });
            content.addView(dbg, Widgets.MW);
        }
    }

    @Test public void settingsListInComposeLooksTheSameAndOpensPages() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false)
                    .putString("theme", dark ? "dark" : "light").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            String tag = dark ? "_dark" : "";
            a.push(new ViewMain(a)); idle(900);
            Bitmap views = shot(a, "settings_views" + tag);
            a.pop(); idle(500);
            a.push(new Settings.SettingsPage(a)); idle(900);
            Bitmap compose = shot(a, "settings_compose" + tag);
            View cv = ComposeText.find(a.currentPage());
            String t = ComposeText.of(cv);
            for (int id : new int[]{R.string.set_account, R.string.set_general, R.string.set_storage, R.string.set_about, R.string.debug_group,
                    R.string.lyrics_lab_title})
                assertTrue("Settings shows \"" + a.getString(id) + "\":\n" + t, t.contains(a.getString(id)));
            assertTrue("the version is shown", t.contains(MainActivity.VERSION));
            assertSamePicture("settings" + tag, views, compose);
            // a row opens its page
            ComposeText.tapText(cv, a.getString(R.string.set_general));
            idle(600);
            assertTrue("General opened, not " + a.currentPage().getClass().getSimpleName(), a.currentPage() instanceof Settings.GeneralPage);
            c.pause().stop().destroy();
        }
    }

    /** The Spotify setup guide as it was built with Views (Settings.SetupGuidePage before 2026-12-03), clicks left out. */
    static final class ViewGuide extends Settings.Sub {
        ViewGuide(MainActivity m) { super(m, R.string.guide_title); }

        @Override void build() {
            MainActivity m = main;
            content.addView(Widgets.caption(m, m.getString(R.string.guide_intro)));
            Widgets.Group g1 = new Widgets.Group(m, m.getString(R.string.guide_step1));
            g1.row(Icons.GLOBE, Ui.ACCENT, m.getString(R.string.open_dashboard), "developer.spotify.com", true, v -> { });
            content.addView(g1, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step1_note)));
            Widgets.Group g2 = new Widgets.Group(m, m.getString(R.string.guide_step2));
            g2.row(Icons.LINK, Ui.ACCENT, "Redirect URI", Spotify.REDIRECT, false, v -> { });
            content.addView(g2, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step2_note, Spotify.REDIRECT)));
            Widgets.Group g3 = new Widgets.Group(m, m.getString(R.string.guide_step3));
            String id = Spotify.clientId();
            g3.row(Icons.KEY, Ui.ACCENT, "Client ID", id.isEmpty() ? m.getString(R.string.not_set) : Settings.AccountPage.mask(id), false, null);
            g3.row(Icons.DOWNLOAD, Ui.ACCENT, m.getString(R.string.guide_paste), null, true, v -> { });
            g3.row(Icons.KEY, Ui.ACCENT, m.getString(R.string.guide_type), null, true, v -> { });
            content.addView(g3, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step3_note)));
            Widgets.Group g4 = new Widgets.Group(m, m.getString(R.string.guide_step4));
            g4.row(Icons.LINK, Ui.ACCENT, m.getString(R.string.connect_spotify), Spotify.configured() ? null : m.getString(R.string.guide_need_id), true, v -> { });
            content.addView(g4, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_step4_note)));
            Widgets.Group g5 = new Widgets.Group(m, m.getString(R.string.guide_quota));
            g5.row(Icons.PROFILE, Ui.ACCENT, m.getString(R.string.open_signin), m.getString(SpotifyOpen.signedIn() ? R.string.open_signed_in : R.string.open_signed_out), true, v -> { });
            content.addView(g5, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_quota_note)));
            Widgets.Group g6 = new Widgets.Group(m, m.getString(R.string.guide_trouble));
            g6.row(Icons.GLOBE, Ui.ACCENT, m.getString(R.string.open_dashboard), null, true, v -> { });
            content.addView(g6, Widgets.MW);
            content.addView(Widgets.caption(m, m.getString(R.string.guide_trouble_note, Spotify.REDIRECT)));
        }
    }

    @Test public void setupGuideInComposeLooksTheSame() throws Exception {
        for (boolean dark : new boolean[]{false, true}) {
            Context app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).remove("client_id")
                    .putString("theme", dark ? "dark" : "light").commit();
            RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
            ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
            MainActivity a = c.get();
            idle(600);
            String tag = dark ? "_dark" : "";
            a.push(new ViewGuide(a)); idle(900);
            Bitmap views = shot(a, "guide_views" + tag);
            a.pop(); idle(500);
            a.push(new Settings.SetupGuidePage(a)); idle(900);
            Bitmap compose = shot(a, "guide_compose" + tag);
            String t = ComposeText.of(ComposeText.find(a.currentPage()));
            for (int id : new int[]{R.string.guide_intro, R.string.guide_step1, R.string.guide_step4_note, R.string.guide_quota_note, R.string.not_set})
                assertTrue("the guide shows \"" + a.getString(id) + "\":\n" + t, t.contains(a.getString(id)));
            assertSamePicture("guide" + tag, views, compose);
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
