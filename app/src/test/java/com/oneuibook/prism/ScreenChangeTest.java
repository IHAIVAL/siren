package com.oneuibook.prism;

import android.content.Intent;
import android.content.res.Configuration;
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

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * docs/PLAN.md M3 steps 5–6: folding / unfolding (and rotation, split-screen resizing) changes the window size without
 * re-creating the activity, and keeps the page stacks, the scroll position, the player with its panel and the search.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScreenChangeTest {
    /** Galaxy Z Fold6 cover and inner screen at the assumed 420dpi (docs/PLAN.md M3 table). */
    static final String FOLDED = "w369dp-h905dp-420dpi";
    static final String UNFOLDED_SIZE = "+w707dp-h823dp";
    static final String FOLDED_SIZE = "+w369dp-h905dp";
    /** Long enough to wrap differently on the two screens, so the rows above the scrolled-to one move. */
    static final String ALBUM = "Glass Rain Over The Quiet City";

    static final java.io.File OUT = new java.io.File(System.getProperty("prism.output"));

    private static void shot(MainActivity a, String name) throws Exception {
        View d = a.getWindow().getDecorView();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(d.getWidth(), d.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        d.draw(new android.graphics.Canvas(b));
        OUT.mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(OUT, name + ".png"))) {
            assertTrue(b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o));
        }
        b.recycle();
    }

    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    @After public void tearDown() {
        Player.track = null;
        Player.playing = false;
        Player.notifyAll0();
        LocalMusic.songs.clear();
    }

    private static ActivityController<MainActivity> launch(String qualifiers) throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_AUDIO);
        // on-device music and no lyrics lookup: nothing here needs the network
        MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).commit();
        RuntimeEnvironment.setQualifiers(qualifiers);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        idle(600);
        // the app reads the (empty) device library in the background at start: let that finish, then seed a fake one
        for (int i = 0; i < 150 && !LocalMusic.loaded; i++) { Thread.sleep(20); idle(20); }
        LocalMusic.app = app;
        LocalMusic.songs.clear();
        for (int i = 1; i <= 40; i++) {
            Player.Track t = new Player.Track();
            t.id = "local:" + i; t.uri = "content://media/external/audio/media/" + i;
            t.name = String.format(java.util.Locale.ROOT, "Song %02d", i); t.artist = "Prism Band";
            t.album = ALBUM; t.albumId = 5; t.albumUri = "lalbum:5"; t.artistUri = "lartist:Prism Band";
            t.trackNo = i; t.added = 100 + i; t.duration = 200_000L + i * 1000;
            LocalMusic.setArt(t);
            LocalMusic.songs.add(t);
        }
        LocalMusic.loaded = true;
        return c;
    }

    /** Resizes the window like a fold / unfold: same density, new dp size, then a configuration change. */
    private static void resize(ActivityController<MainActivity> c, String sizeQualifiers) {
        RuntimeEnvironment.setQualifiers(sizeQualifiers);
        android.content.res.Resources res = RuntimeEnvironment.getApplication().getResources();
        MainActivity before = c.get();
        c.configurationChange(new Configuration(res.getConfiguration()));
        idle(1600);
        MainActivity a = c.get();
        assertSame(sizeQualifiers + ": the activity is not re-created", before, a);
        assertEquals("the window was laid out at the new width", res.getDisplayMetrics().widthPixels, a.root.getWidth());
        assertEquals("the window was laid out at the new height", res.getDisplayMetrics().heightPixels, a.root.getHeight());
        assertEquals("Ui.screenW follows the window", a.root.getWidth(), Ui.screenW);
    }

    @SuppressWarnings("unchecked")
    private static List<Page> stack(MainActivity a, int tab) throws Exception {
        Field tf = MainActivity.class.getDeclaredField("tabs");
        tf.setAccessible(true);
        Object s = ((Object[]) tf.get(a))[tab];
        Field sf = s.getClass().getDeclaredField("stack");
        sf.setAccessible(true);
        return (List<Page>) sf.get(s);
    }

    private static int panel(MainActivity a) throws Exception {
        Field pf = NowPlaying.class.getDeclaredField("panel");
        pf.setAccessible(true);
        return pf.getInt(a.np);
    }

    /** The panel is really on screen: its pane is visible and opaque, and the one-column layout is in panel mode. */
    private static void assertPanelShown(String where, MainActivity a) throws Exception {
        Field hf = NowPlaying.class.getDeclaredField("panelHost");
        hf.setAccessible(true);
        View host = (View) hf.get(a.np);
        Field mf = NowPlaying.class.getDeclaredField("mode");
        mf.setAccessible(true);
        assertTrue(where + ": panel pane visible", host.getVisibility() == View.VISIBLE && host.getAlpha() > 0.99f);
        assertEquals(where + ": layout mode", a.np.wide ? 0f : 1f, mf.getFloat(a.np), 0.001f);
    }

    /** Top of {@code v} in the coordinates of {@code ancestor} (layout positions, no translation). */
    private static int topIn(View v, View ancestor) {
        int y = 0;
        while (v != null && v != ancestor) { y += v.getTop(); v = (View) v.getParent(); }
        return y;
    }

    private static TextView findText(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText()) && v.isShown()) return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { TextView t = findText(g.getChildAt(i), text); if (t != null) return t; }
        }
        return null;
    }

    /** Title of the first song row whose bottom is below the header, i.e. the topmost visible row. */
    private static String topmostSong(Page p) {
        int viewTop = p.scroll.getScrollY() + p.content.getPaddingTop();
        for (int i = 0; i < p.content.getChildCount(); i++) {
            View row = p.content.getChildAt(i);
            if (row.getBottom() <= viewTop) continue;
            TextView t = songTitle(row);
            if (t != null) return t.getText().toString();
        }
        return null;
    }

    private static TextView songTitle(View v) {
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith("Song ")) return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { TextView t = songTitle(g.getChildAt(i)); if (t != null) return t; }
        }
        return null;
    }

    private static void assertRowVisible(String where, Page p, String song) {
        TextView t = findText(p.content, song);
        assertNotNull(where + ": row " + song + " exists", t);
        View row = t;
        while (row.getParent() != p.content) row = (View) row.getParent();
        int top = topIn(row, p.content), bottom = top + row.getHeight();
        int viewTop = p.scroll.getScrollY() + p.content.getPaddingTop();
        int viewBottom = p.scroll.getScrollY() + p.scroll.getHeight();
        assertTrue(where + ": " + song + " (" + top + ".." + bottom + ") is on screen (" + viewTop + ".." + viewBottom + ")",
                bottom > viewTop && top < viewBottom);
    }

    private static void playFirstSong(MainActivity a) {
        Player.track = LocalMusic.songs.get(0);
        Player.notifyAll0();
        for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
        idle(300);
    }

    /**
     * PLAN M3 completion criterion: with a detail page open and scrolled, going from the folded to the unfolded size keeps
     * the stack depth and the top page, and the item that was at the top is still on screen. Also the full player with its
     * lyrics panel, the way back to the folded size, and turning the folded phone sideways and back.
     */
    @Test public void foldUnfoldKeepsStackScrollAndPlayer() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            assertTrue("folded: phone UI", !a.tabletUi());
            a.onTab(2, false); idle(500);
            Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
            a.push(new Pages.LocalListPage(a, album)); idle(900);
            Page list = a.currentPage();
            assertTrue(list instanceof Pages.LocalListPage);
            TextView row20 = findText(list.content, "Song 20");
            assertNotNull(row20);
            View r20 = row20;
            while (r20.getParent() != list.content) r20 = (View) r20.getParent();
            // only the last few pixels of the row are below the header: any shift of the rows above would hide it
            list.scroll.scrollTo(0, r20.getBottom() - Ui.dp(4) - list.content.getPaddingTop());
            idle(300);
            String top = topmostSong(list);
            assertEquals("Song 20", top);
            int depth = stack(a, 2).size();
            assertEquals(2, depth);

            playFirstSong(a);
            a.np.open(); idle(900);
            a.np.openPanel(1); idle(900);
            assertTrue("player open", a.np.isOpen());
            assertEquals("lyrics panel", 1, panel(a));
            shot(a, "m3_fold_0_player_lyrics");

            // size, name, tablet UI / two-pane player, at least 600dp wide ("this device")
            String[][] steps = {{UNFOLDED_SIZE, "1_unfolded", "tablet", "wide"}, {FOLDED_SIZE, "2_folded", "", ""},
                    {"+w905dp-h369dp-land", "3_folded_rotated", "", "wide"}, {"+w369dp-h905dp-port", "4_folded_upright", "", ""}};
            for (String[] s : steps) {
                resize(c, s[0]);
                String w = s[1];
                boolean tablet = !s[2].isEmpty();
                assertSame(w + ": the activity is not re-created", a, c.get());
                assertEquals(w + ": tablet UI", tablet, a.tabletUi());
                assertEquals(w + ": the dock follows", tablet, a.dock.tablet);
                assertEquals(w + ": stack depth", depth, stack(a, 2).size());
                assertSame(w + ": same top page", list, a.currentPage());
                assertSame(w + ": same top page in the stack", list, stack(a, 2).get(depth - 1));
                assertTrue(w + ": still the library tab", a.dock.selected == 2);
                assertRowVisible(w, list, top);
                assertEquals(w + ": the same row is the topmost visible one (title " + list.bigTitle.getHeight() + "px)", top, topmostSong(list));
                assertTrue(w + ": player still open", a.np.isOpen());
                assertEquals(w + ": two-pane player", tablet, a.np.wide);
                assertEquals(w + ": lyrics panel still shown", 1, panel(a));
                assertPanelShown(w, a);
                String out = a.getString(s[3].isEmpty() ? R.string.this_phone : R.string.this_device);
                assertTrue(w + ": output named " + out, rowsText(a.np).contains(out));
                shot(a, "m3_fold_" + w + "_player");
                a.np.close(); idle(700);
                shot(a, "m3_fold_" + w + "_list");
                assertRowVisible(w + " (player closed)", list, top);
                // (closing the player resets its panel, as before: open it on the lyrics again for the next step)
                a.np.openPanel(1); idle(900);
                assertEquals(1, panel(a));
            }
            a.np.close(); idle(700);
            // the library root was built for the first size: it is rebuilt when it comes back to the front
            Page libRoot = stack(a, 2).get(0);
            assertTrue("pages behind wait for their turn", libRoot.stale);
            a.pop(); idle(700);
            assertSame(libRoot, a.currentPage());
            assertTrue("rebuilt when shown again", !libRoot.stale && libRoot.content.getChildCount() > 0);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * Player open without lyrics / queue on the folded screen, then unfolded: the right pane must not stay empty
     * (cover and controls pushed left beside a blank half). It shows the queue, as when the player opens on a tablet.
     */
    @Test public void unfoldingWithPlayerOpenFillsTheRightPane() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            a.np.open(); idle(900);
            assertTrue("player open", a.np.isOpen());
            assertEquals("folded: no panel", 0, panel(a));
            resize(c, UNFOLDED_SIZE);
            idle(900);
            assertSame("not re-created", a, c.get());
            assertTrue("unfolded: player still open", a.np.isOpen());
            assertEquals("unfolded: queue fills the right pane", 2, panel(a));
            assertPanelShown("unfolded", a);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** The search query and its results survive the size change, both ways. */
    @Test public void foldUnfoldKeepsSearch() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            a.onSearch(); idle(500);
            a.dock.field.setText("Song 3");
            a.onQuery("Song 3", true); idle(800);
            Page sp = a.currentPage();
            assertTrue(sp instanceof Pages.SearchPage);
            String before = rowsText(sp);
            assertTrue("search found the songs:\n" + before, before.contains("Song 30") && before.contains("Song 39") && !before.contains("Song 20"));
            for (String size : new String[]{UNFOLDED_SIZE, FOLDED_SIZE}) {
                resize(c, size);
                assertSame(size + ": the activity is not re-created", a, c.get());
                assertSame(size + ": search page still in front", sp, a.currentPage());
                assertTrue(size + ": search mode kept", a.dock.inSearch());
                assertEquals(size + ": query text kept", "Song 3", a.dock.field.getText().toString());
                assertEquals(size + ": results kept", before, rowsText(sp));
            }
            assertTrue("search page shown", sp.getVisibility() == View.VISIBLE);
            a.onExitSearch(); idle(400);
        } finally {
            c.pause().stop().destroy();
        }
    }

    private static String rowsText(View v) {
        StringBuilder sb = new StringBuilder();
        collect(v, sb);
        return sb.toString();
    }

    private static void collect(View v, StringBuilder sb) {
        if (v instanceof TextView && v.isShown()) sb.append(((TextView) v).getText()).append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    /** The tablet sidebar hides on the folded screen and comes back, at the new width, when unfolded again. */
    @Test public void sidebarFollowsTheWindow() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h823dp-420dpi");
        MainActivity a = c.get();
        Field wf = MainActivity.class.getDeclaredField("sidebarWanted");
        wf.setAccessible(true);
        try {
            a.openSidebar(false); idle(700);
            assertTrue("sidebar open", sidebar(a) != null && sidebar(a).getVisibility() == View.VISIBLE);
            resize(c, FOLDED_SIZE);
            assertTrue("folded: phone UI", !a.tabletUi());
            assertTrue("folded: no sidebar", sidebar(a) == null || sidebar(a).getVisibility() != View.VISIBLE);
            assertTrue("folded: the sidebar is still wanted", wf.getBoolean(null));
            shot(a, "m3_fold_sidebar_folded");
            resize(c, "+w823dp-h707dp");
            assertTrue("unfolded landscape: sidebar back", sidebar(a) != null && sidebar(a).getVisibility() == View.VISIBLE);
            assertEquals("at the new width", (int) Sidebar.widthFor(a.root.getWidth()), sidebar(a).getLayoutParams().width);
            shot(a, "m3_fold_sidebar_unfolded_land");
        } finally {
            a.closeSidebar(); idle(700);
            c.pause().stop().destroy();
        }
    }

    private static Sidebar sidebar(MainActivity a) {
        for (int i = 0; i < a.root.getChildCount(); i++) if (a.root.getChildAt(i) instanceof Sidebar) return (Sidebar) a.root.getChildAt(i);
        return null;
    }

    /** A real density change still re-creates the activity (pixel sizes are baked in everywhere) and does not crash. */
    @Test public void densityChangeStillRecreates() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        float before = Ui.density;
        RuntimeEnvironment.setQualifiers("+xxhdpi");
        c.configurationChange(new Configuration(RuntimeEnvironment.getApplication().getResources().getConfiguration()));
        idle(1200);
        MainActivity b = c.get();
        try {
            assertNotSame("a density change re-creates the activity", a, b);
            assertTrue("new density in use (" + before + " → " + Ui.density + ")", Math.abs(Ui.density - 3f) < 0.01f);
            // Robolectric's re-creation does not attach the new window by itself
            if (!b.root.isAttachedToWindow()) c.visible();
            idle(800);
            assertTrue("the new window is laid out", b.root.getWidth() > 0 && b.currentPage() != null && b.currentPage().getWidth() > 0);
        } finally {
            c.pause().stop().destroy();
        }
    }
}
