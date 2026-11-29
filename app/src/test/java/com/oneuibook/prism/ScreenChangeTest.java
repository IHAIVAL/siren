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
     * Player open without lyrics / queue on the folded screen, then unfolded: cover and controls must not sit on the left
     * beside an empty half. They are centred in the full-window player (stage 2 of the M3 three-stage player).
     */
    @Test public void unfoldingWithPlayerOpenCentresIt() throws Exception {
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
            assertEquals("unfolded: no pane opened by itself", 0, panel(a));
            assertTrue("unfolded: the full-window two-pane player, not the side panel", a.np.wide && !a.np.isSide());
            assertEquals("unfolded: cover centred in the window", a.root.getWidth() / 2f, artBig(a).centerX(), Ui.dpf(4));
        } finally {
            c.pause().stop().destroy();
        }
    }

    // ---------------------------------------------------------------- three-stage player (tablet UI)

    private static Object field(Object o, String name) throws Exception {
        Field f = NowPlaying.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Cover slot of the current layout, in window coordinates. */
    private static android.graphics.RectF artBig(MainActivity a) throws Exception {
        android.graphics.RectF r = new android.graphics.RectF((android.graphics.RectF) field(a.np, "artBig"));
        r.offset(((View) field(a.np, "content")).getLeft(), 0);
        return r;
    }

    /** Left edge of the player's controls: the side panel's left edge, or 0 when it fills the window. */
    private static int playerLeft(MainActivity a) throws Exception { return ((View) field(a.np, "content")).getLeft(); }

    private static int rightEdgeInWindow(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[0] + v.getWidth();
    }

    private static int leftEdgeInWindow(View v) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return loc[0];
    }

    private static void tap(View target, float x, float y) {
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent d = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        android.view.MotionEvent u = android.view.MotionEvent.obtain(t, t + 40, android.view.MotionEvent.ACTION_UP, x, y, 0);
        target.dispatchTouchEvent(d);
        target.dispatchTouchEvent(u);
        d.recycle(); u.recycle();
        idle(900);
    }

    /** Taps the middle of the cover where the player draws it (window coordinates). */
    private static void tapCover(MainActivity a) throws Exception {
        // the player places the cover while drawing: draw a frame first (Robolectric draws only on request)
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(a.np.getWidth(), a.np.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        a.np.draw(new android.graphics.Canvas(b));
        b.recycle();
        android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
        tap(a.np, art.centerX(), art.centerY());
    }

    /** A vertical drag on the window at {@code x}: the page there scrolls. */
    private static void dragUp(MainActivity a, float x) {
        float y0 = a.root.getHeight() * 0.7f;
        long t = android.os.SystemClock.uptimeMillis();
        a.root.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y0, 0));
        for (int i = 1; i <= 10; i++) {
            a.root.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + i * 16, android.view.MotionEvent.ACTION_MOVE, x, y0 - i * Ui.dpf(30), 0));
            idle(16);
        }
        a.root.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 200, android.view.MotionEvent.ACTION_UP, x, y0 - 10 * Ui.dpf(30), 0));
        idle(600);
    }

    /** No side panel: pages and header have the whole width (beside the sidebar, if it is open). */
    private static void assertNoPlayerInset(String where, MainActivity a) {
        assertEquals(where + ": page reaches the right edge", a.root.getWidth(), rightEdgeInWindow(a.currentPage()));
        assertEquals(where + ": content inset only for the sidebar", 0, a.contentInsetPx() - (sidebar(a) != null && sidebar(a).getVisibility() == View.VISIBLE ? sidebar(a).getLayoutParams().width : 0));
    }

    /**
     * Tablet UI (Galaxy Z Fold6 inner screen, Galaxy Tab S10+ landscape): the music bar opens the player as a side panel on
     * the right with the pages still usable beside it; "expand" makes it the full-window player with cover and controls
     * centred; the cover shows the queue (lyrics are off here) beside them and hides it again; back to the side panel; close.
     */
    @Test public void threeStagePlayerOnTabletWindows() throws Exception {
        for (String[] size : new String[][]{{"w707dp-h823dp-420dpi", "707"}, {"w1280dp-h800dp-xhdpi", "1280"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            try {
                assertTrue(n + ": tablet UI", a.tabletUi());
                a.onTab(2, false); idle(500);
                Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
                a.push(new Pages.LocalListPage(a, album)); idle(900);
                Page list = a.currentPage();
                playFirstSong(a);
                a.openSidebar(false); idle(500);
                int W = a.root.getWidth();
                int sideW = (int) Sidebar.widthFor(W);
                boolean roomForBoth = W - sideW - NowPlaying.panelWidth(W) >= Ui.dpf(360);

                // stage 1: the music bar opens the side panel
                a.onMini(); idle(1000);
                assertTrue(n + ": player open", a.np.isOpen());
                assertTrue(n + ": as the side panel", a.np.isSide() && !a.np.wide);
                assertEquals(n + ": no pane", 0, panel(a));
                int pl = playerLeft(a);
                assertEquals(n + ": panel on the right, about half the window", W - NowPlaying.panelWidth(W), pl);
                assertTrue(n + ": panel at least 360dp", W - pl >= Ui.dp(360) - 1);
                assertTrue(n + ": page not under the panel (" + rightEdgeInWindow(list) + " <= " + pl + ")", rightEdgeInWindow(list) <= pl);
                assertTrue(n + ": header not under the panel", rightEdgeInWindow(a.header) <= pl);
                assertTrue(n + ": music bar hidden", a.dock.miniHidden);
                assertTrue(n + ": header and tabs stay", a.header.getVisibility() == View.VISIBLE && a.dock.getVisibility() == View.VISIBLE && a.dock.getAlpha() > 0.99f);
                assertEquals(n + ": cover centred in the panel", pl + (W - pl) / 2f, artBig(a).centerX(), Ui.dpf(4));
                View expand = (View) field(a.np, "expandBtn");
                assertTrue(n + ": expand button shown", expand.getVisibility() == View.VISIBLE);
                if (roomForBoth) {
                    assertTrue(n + ": sidebar kept beside the panel", sidebar(a).getVisibility() == View.VISIBLE);
                    assertTrue(n + ": page beside the sidebar", leftEdgeInWindow(list) >= sideW);
                } else {
                    assertTrue(n + ": sidebar parked (too little room)", sidebar(a) == null || sidebar(a).getVisibility() != View.VISIBLE);
                    assertTrue(n + ": tabs moved down beside the panel", !a.dock.tabsInTopRow());
                }
                // the page beside the panel takes touches and scrolls
                int before = list.scroll.getScrollY();
                dragUp(a, (leftEdgeInWindow(list) + pl) / 2f);
                assertTrue(n + ": page scrolls beside the panel (" + before + " -> " + list.scroll.getScrollY() + ")", list.scroll.getScrollY() > before);
                assertTrue(n + ": still open", a.np.isOpen() && a.np.isSide());
                shot(a, "m3_stage_1_side_" + n);

                // stage 2: full window, centred
                expand.performClick(); idle(1000);
                assertTrue(n + ": full window", !a.np.isSide() && a.np.wide && a.np.isOpen());
                assertEquals(n + ": controls fill the window", 0, playerLeft(a));
                assertEquals(n + ": cover centred in the window", W / 2f, artBig(a).centerX(), Ui.dpf(4));
                assertNoPlayerInset(n + " full", a);
                assertTrue(n + ": header and tabs hidden under the full player", a.dock.getVisibility() != View.VISIBLE);
                shot(a, "m3_stage_2_full_" + n);

                // stage 3: the cover shows the queue (lyrics are off) on the right, the cover moves to the left half
                tapCover(a);
                assertEquals(n + ": queue shown", 2, panel(a));
                assertPanelShown(n + " info", a);
                assertTrue(n + ": cover in the left half", artBig(a).centerX() < W / 2f);
                shot(a, "m3_stage_3_info_" + n);
                tapCover(a);
                assertEquals(n + ": pane closed again", 0, panel(a));
                assertEquals(n + ": cover centred again", W / 2f, artBig(a).centerX(), Ui.dpf(4));

                // back to the side panel, then close
                a.np.collapse(); idle(1000);
                assertTrue(n + ": side panel again", a.np.isSide() && a.np.isOpen());
                assertTrue(n + ": page beside it again", rightEdgeInWindow(list) <= playerLeft(a));
                a.np.close(); idle(900);
                assertTrue(n + ": closed", a.np.getVisibility() != View.VISIBLE);
                assertTrue(n + ": music bar back", !a.dock.miniHidden);
                assertNoPlayerInset(n + " closed", a);
                assertTrue(n + ": sidebar back", sidebar(a) != null && sidebar(a).getVisibility() == View.VISIBLE);
                assertTrue(n + ": tabs in the top row again", a.dock.tabsInTopRow() || sidebar(a).getVisibility() == View.VISIBLE);
            } finally {
                a.closeSidebar(); idle(500);
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * Folding and unfolding with the player open in each stage keeps the activity, the stage (a side panel becomes the
     * phone's full-screen player and comes back as a side panel) and the lyrics / queue pane. A phone-sized window opens the
     * full-screen player from the music bar as before.
     */
    @Test public void foldUnfoldKeepsPlayerStage() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            a.onMini(); idle(900);
            assertTrue("folded: full-screen player", a.np.isOpen() && !a.np.isSide() && !a.np.wide && playerLeft(a) == 0);
            assertTrue("folded: no header / tabs over it", a.dock.getVisibility() != View.VISIBLE);
            a.np.close(); idle(800);

            resize(c, UNFOLDED_SIZE);
            // side panel ↔ folded
            a.onMini(); idle(900);
            assertTrue("unfolded: side panel", a.np.isSide());
            resize(c, FOLDED_SIZE);
            assertTrue("folded: phone player", a.np.isOpen() && !a.np.isSide() && !a.np.wide && playerLeft(a) == 0);
            assertEquals("folded: page has the whole width", a.root.getWidth(), rightEdgeInWindow(a.currentPage()));
            assertTrue("folded: no header / tabs over it", a.dock.getVisibility() != View.VISIBLE);
            resize(c, UNFOLDED_SIZE);
            assertTrue("unfolded again: the side panel again", a.np.isOpen() && a.np.isSide());
            assertTrue("unfolded again: page beside it", rightEdgeInWindow(a.currentPage()) <= playerLeft(a));
            assertTrue("unfolded again: tabs shown beside it", a.dock.getVisibility() == View.VISIBLE);

            // side panel with the queue inside it
            ((View) field(a.np, "queueBtn")).performClick(); idle(900);
            assertEquals("queue in the side panel", 2, panel(a));
            assertPanelShown("side panel", a);
            resize(c, FOLDED_SIZE);
            assertEquals("folded: queue kept", 2, panel(a));
            assertPanelShown("folded", a);
            resize(c, UNFOLDED_SIZE);
            assertTrue("unfolded: side panel with the queue", a.np.isSide() && panel(a) == 2);
            assertPanelShown("unfolded side", a);

            // full window with the queue (stage 3) ↔ folded
            a.np.expand(); idle(1000);
            assertTrue("stage 3", a.np.wide && panel(a) == 2);
            assertPanelShown("stage 3", a);
            resize(c, FOLDED_SIZE);
            assertEquals("folded: queue kept", 2, panel(a));
            assertPanelShown("folded from stage 3", a);
            resize(c, UNFOLDED_SIZE);
            assertTrue("unfolded: stage 3 again", !a.np.isSide() && a.np.wide && panel(a) == 2);
            assertPanelShown("stage 3 again", a);

            // centred full window (stage 2) ↔ folded
            tapCover(a);
            assertEquals("stage 2", 0, panel(a));
            resize(c, FOLDED_SIZE);
            assertTrue("folded: phone player, no pane", !a.np.wide && panel(a) == 0 && a.np.isOpen());
            resize(c, UNFOLDED_SIZE);
            assertTrue("unfolded: stage 2 again, not a side panel", a.np.wide && !a.np.isSide() && panel(a) == 0);
            assertEquals("unfolded: centred", a.root.getWidth() / 2f, artBig(a).centerX(), Ui.dpf(4));
            a.np.close(); idle(800);
            assertNoPlayerInset("closed", a);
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
