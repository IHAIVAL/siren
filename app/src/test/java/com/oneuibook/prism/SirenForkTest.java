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
import static org.junit.Assert.assertTrue;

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

    /** I1: one home screen entry, MainActivity itself, showing the Siren icon (no launcher aliases left). */
    @Test public void singleLauncherEntryUsesSirenIcon() {
        android.content.Context app = RuntimeEnvironment.getApplication();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.getPackageName());
        java.util.List<android.content.pm.ResolveInfo> entries = app.getPackageManager().queryIntentActivities(launcher, 0);
        assertEquals("exactly one MAIN + LAUNCHER entry", 1, entries.size());
        android.content.pm.ActivityInfo ai = entries.get(0).activityInfo;
        assertEquals(MainActivity.class.getName(), ai.name);
        assertEquals("launcher entry icon", R.mipmap.ic_launcher, ai.getIconResource());
        assertEquals("application icon", R.mipmap.ic_launcher, ai.applicationInfo.icon);
        android.graphics.drawable.Drawable d = app.getDrawable(R.mipmap.ic_launcher);
        assertTrue("adaptive icon", d instanceof android.graphics.drawable.AdaptiveIconDrawable);
        assertTrue("themed icon layer", ((android.graphics.drawable.AdaptiveIconDrawable) d).getMonochrome() != null);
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

    private static ActivityController<MainActivity> launch(String qualifiers) {
        RuntimeEnvironment.setQualifiers(qualifiers);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        idle(600);
        return c;
    }

    /** Every TextView text and content description under {@code v}, shown or not. */
    private static String allText(android.view.View v) {
        StringBuilder sb = new StringBuilder();
        collectText(v, sb);
        return sb.toString();
    }

    private static void collectText(android.view.View v, StringBuilder sb) {
        if (v instanceof android.widget.TextView) sb.append(((android.widget.TextView) v).getText()).append('\n');
        if (v.getContentDescription() != null) sb.append(v.getContentDescription()).append('\n');
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectText(g.getChildAt(i), sb);
        }
    }

    private static void assertNoYtmText(String where, String text) {
        assertTrue(where + " must not mention YouTube Music:\n" + text, !text.contains("YouTube Music"));
        assertTrue(where + " must not mention YT Music:\n" + text, !text.contains("YT Music"));
    }

    /** YouTube Music was removed: a saved "ytm" source starts on on-device music. */
    @Test public void savedYtmSourceStartsOnDeviceMusic() {
        android.content.Context app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putString("source", "ytm").commit();
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        assertEquals("local", MainActivity.prefs(app).getString("source", null));
        assertEquals("local", MainActivity.source(a));
        assertTrue(a.isLocalSource());
        assertTrue(!a.isSpotifySource());
        assertEquals(Icons.PRISM, a.sourceIcon());
        c.pause().stop().destroy();
    }

    /** Source menu, Recap and Settings (with About) show no YouTube Music. */
    @Test public void sourceMenuRecapAndSettingsHaveNoYtmText() {
        android.content.Context app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putString("source", "ytm").commit();
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        String local = a.getString(R.string.source_local);

        a.onHeaderButton(Icons.QUEUE, a.header.pillInRoot()); idle(900);
        GlassMenu gm = null;
        for (int i = 0; i < a.root.getChildCount(); i++) if (a.root.getChildAt(i) instanceof GlassMenu) gm = (GlassMenu) a.root.getChildAt(i);
        assertTrue("source menu is shown", gm != null);
        String menu = allText(gm);
        assertTrue("source menu is open:\n" + menu, menu.contains("Spotify") && menu.contains(local));
        assertNoYtmText("source menu", menu);
        GlassMenu.dismissAny(a.root); idle(900);

        a.push(new Pages.RecapPage(a, 0)); idle(600);
        String recapSpotify = allText(a.currentPage());
        assertTrue("Recap shows its source pills:\n" + recapSpotify,
                recapSpotify.contains("Spotify") && recapSpotify.contains(a.getString(R.string.recap_local)));
        assertNoYtmText("Recap (Spotify)", recapSpotify);
        a.pop(); idle(400);
        a.push(new Pages.RecapPage(a, true)); idle(600);
        assertNoYtmText("Recap (on-device)", allText(a.currentPage()));
        a.pop(); idle(400);

        a.onTab(3, false); idle(700);
        String settings = allText(a.currentPage());
        assertTrue("Settings shows the account group:\n" + settings, settings.contains("Spotify"));
        assertNoYtmText("Settings", settings);
        Page[] subs = {new Settings.AccountPage(a), new Settings.PlaybackPage(a), new Settings.LyricsPage(a), new Settings.AboutPage(a)};
        for (Page p : subs) {
            a.push(p); idle(600);
            String t = allText(a.currentPage());
            assertNoYtmText(p.getClass().getSimpleName(), t);
            if (p instanceof Settings.AboutPage) {
                assertTrue("About lists the music services:\n" + t, t.contains("Spotify · " + local));
                assertTrue("About carries the Prism (MIT) notice:\n" + t, t.contains(a.getString(R.string.about_based_on)) && t.contains("MIT"));
            }
            a.pop(); idle(400);
        }
        c.pause().stop().destroy();
    }

    /** The tablet sidebar's library rows show no YouTube Music. */
    @Test public void sidebarHasNoYtmText() {
        android.content.Context app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putString("source", "ytm").commit();
        ActivityController<MainActivity> c = launch("w1280dp-h800dp-mdpi");
        MainActivity a = c.get();
        try {
            a.openSidebar(false); idle(900);
            Sidebar sb = null;
            for (int i = 0; i < a.root.getChildCount(); i++) if (a.root.getChildAt(i) instanceof Sidebar) sb = (Sidebar) a.root.getChildAt(i);
            assertTrue("sidebar is open", sb != null && sb.getVisibility() == android.view.View.VISIBLE);
            String t = allText(sb);
            assertNoYtmText("sidebar", t);
            assertTrue("sidebar lists the on-device library:\n" + t, t.contains(a.getString(R.string.recap_local)));
        } finally {
            a.closeSidebar(); idle(900);
        }
        c.pause().stop().destroy();
    }

    /** Shared playlists and Recap saved while YouTube Music existed load without its songs. */
    @Test public void savedYtmDataIsSkipped() throws Exception {
        android.content.Context app = RuntimeEnvironment.getApplication();
        String json = "[{\"id\":\"upl_legacy\",\"name\":\"Mix\",\"desc\":\"\",\"tracks\":["
                + "{\"source\":\"spotify\",\"id\":\"sp_1\",\"uri\":\"spotify:track:sp_1\",\"title\":\"Supernova\",\"artist\":\"aespa\"},"
                + "{\"source\":\"ytm\",\"id\":\"ytm:dQw4w9WgXcQ\",\"uri\":\"ytm:track:dQw4w9WgXcQ\",\"title\":\"Old\",\"artist\":\"Someone\"},"
                + "{\"source\":\"local\",\"id\":\"local:7\",\"uri\":\"content://media/external/audio/media/7\",\"title\":\"Ditto\",\"artist\":\"NewJeans\"}]}]";
        java.nio.file.Files.write(new java.io.File(app.getFilesDir(), "unified_playlists_v1.json").toPath(),
                json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        UnifiedPlaylist.resetCacheForTest();
        UnifiedPlaylist.Playlist pl = UnifiedPlaylist.get(app, "upl_legacy");
        org.junit.Assert.assertNotNull(pl);
        assertEquals(2, pl.tracks.size());
        assertEquals(UnifiedPlaylist.SRC_SPOTIFY, pl.tracks.get(0).source);
        assertEquals(UnifiedPlaylist.SRC_LOCAL, pl.tracks.get(1).source);

        java.util.List<Player.Track> plays = new java.util.ArrayList<>();
        String[][] rows = {{"local:1", "content://media/external/audio/media/1", "Ditto"}, {"ytm:abc", "ytm:track:abc", "Old"}};
        for (String[] r : rows) {
            Player.Track t = new Player.Track();
            t.id = r[0]; t.uri = r[1]; t.name = r[2]; t.artist = "A"; t.album = "B"; t.duration = 200_000L;
            plays.add(t);
        }
        Recap.seedForTest(app, plays);
        Recap.Summary s = Recap.localSummary(app, "all");
        assertEquals(1, s.topTracks.size());
        assertEquals("local:1", s.topTracks.get(0).id);

        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        a.push(new Pages.UnifiedPlaylistDetailPage(a, "upl_legacy")); idle(600);
        assertTrue(a.currentPage() instanceof Pages.UnifiedPlaylistDetailPage);
        a.pop(); idle(400);
        a.push(new Pages.RecapPage(a, true)); idle(600);
        assertTrue(a.currentPage() instanceof Pages.RecapPage);
        c.pause().stop().destroy();
        UnifiedPlaylist.delete(app, "upl_legacy");
        UnifiedPlaylist.resetCacheForTest();
    }

    /**
     * The foldable tab rail was dropped (docs/PLAN.md section 7): an unfolded Galaxy Z Fold6 and near-square split windows
     * get the tablet UI with no setting involved, the full player is two-pane (opening centred with no pane, M3 three-stage
     * player), and Settings has no unfold option.
     */
    @Test public void unfoldedFoldableUsesTabletUi() throws Exception {
        android.content.Context app = RuntimeEnvironment.getApplication();
        assertTrue("no unfold_ui preference is set", !MainActivity.prefs(app).contains("unfold_ui"));
        // Fold6 inner screen portrait and landscape, then split windows that the rail used to take (aspect < 1.35)
        String[] sizes = {"w707dp-h823dp-xxhdpi", "w823dp-h707dp-xxhdpi", "w700dp-h880dp-xhdpi", "w640dp-h780dp-xxhdpi", "w600dp-h560dp-xhdpi"};
        java.lang.reflect.Field panelF = NowPlaying.class.getDeclaredField("panel");
        panelF.setAccessible(true);
        for (String q : sizes) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                // (user 2026-12-01: these keep the phone's pages and bar, long side under 960dp; the player stays two-pane)
                assertTrue(q + ": the phone's pages", !a.tabletUi());
                assertTrue(q + ": the phone's bar", !a.dock.tablet);
                Player.Track t = new Player.Track();
                t.id = "x"; t.uri = "spotify:track:x"; t.name = "Supernova"; t.artist = "aespa"; t.album = "Armageddon"; t.duration = 180_000L;
                Player.track = t;
                Player.notifyAll0();
                for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
                idle(300);
                a.np.open(); idle(900);
                assertTrue(q + ": two-pane player", a.np.wide);
                assertEquals(q + ": the full player opens with no pane, centred", 0, panelF.getInt(a.np));
                a.np.close(); idle(600);
            } finally {
                Player.track = null;
                Player.notifyAll0();
                c.pause().stop().destroy();
            }
        }
        // the display settings page no longer offers the unfolded-screen layout choice
        ActivityController<MainActivity> c = launch("w707dp-h823dp-xxhdpi");
        MainActivity a = c.get();
        a.onTab(3, false); idle(500);
        a.push(new Settings.AppearancePage(a)); idle(800);
        String t = allText(a.currentPage());
        assertTrue("the display settings page is shown:\n" + t, t.contains(a.getString(R.string.set_theme)));
        for (String gone : new String[]{"Unfolded screen", "Foldable layout", "Tablet layout"})
            assertTrue("no unfold option (" + gone + "):\n" + t, !t.contains(gone));
        c.pause().stop().destroy();
    }

    @Test public void redirectUriUsesSirenScheme() {
        assertEquals("sirenmusic://callback", Spotify.REDIRECT);
    }
    /**
     * Round 2 review (style): the Glass effect note no longer speaks of refraction, a lens or an Android version (the A
     * style's AGSL refraction is gone; the frosted blur works on every supported version). Three languages.
     */
    @Test public void glassNoteDescribesTheFrostedGlass() {
        String[][] gone = {{"", "Refraction", "lens", "13"}, {"ko", "굴절", "렌즈", "13"}, {"ja", "屈折", "レンズ", "13"}};
        for (String[] g : gone) {
            RuntimeEnvironment.setQualifiers(g[0].isEmpty() ? "en" : g[0]);
            String note = RuntimeEnvironment.getApplication().getString(R.string.glass_note);
            for (int i = 1; i < g.length; i++)
                assertTrue((g[0].isEmpty() ? "en" : g[0]) + ": the glass note has no '" + g[i] + "' (" + note + ")", !note.contains(g[i]));
            assertTrue("a note is there", note.length() > 10);
        }
    }
}
