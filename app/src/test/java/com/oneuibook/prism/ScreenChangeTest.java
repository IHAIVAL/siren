package com.oneuibook.prism;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.RectF;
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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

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
    static final String UNFOLDED_SIZE = "+w707dp-h700dp";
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
        // (a device player left over from a test that played through LocalMusic would report its own position, 0, into
        // the next test's song the next time the player state is polled)
        LocalMusic.stopForOther();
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
    private static void resize(ActivityController<MainActivity> c, String sizeQualifiers) { resize(c, sizeQualifiers, null); }

    /**
     * {@link #resize} with {@code justBefore} run right before the window gets its new size (setting the qualifiers lets
     * time pass, so an animation started before it would already be over).
     */
    private static void resize(ActivityController<MainActivity> c, String sizeQualifiers, Runnable justBefore) {
        RuntimeEnvironment.setQualifiers(sizeQualifiers);
        if (justBefore != null) justBefore.run();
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

    /**
     * Raises the phone sheet with the song info the way that is not a swipe: TalkBack's expand on the strip (a tap raises
     * the queue since user 2026-12-01, "곡정보 터치로 올라와지는거 하지 말랬는데").
     */
    private static void raiseSongInfo(MainActivity a) throws Exception {
        if (panel(a) == 2) { a.onBackPressed(); settle(); }
        ((View) field(a.np, "actionPill")).performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_EXPAND, null);
        settle();
    }

    /**
     * The panel is really on screen: its pane is visible and opaque, and the one-column layout is in panel mode. (Round 2,
     * user item M: in the full-bleed layout the queue is the sheet the "playing from" strip grew into, over the page under
     * it: the sheet is up, the queue is its list and shown, the strip's surface reaches the sheet's top.)
     */
    private static void assertPanelShown(String where, MainActivity a) throws Exception {
        Field hf = NowPlaying.class.getDeclaredField("panelHost");
        hf.setAccessible(true);
        View host = (View) hf.get(a.np);
        Field mf = NowPlaying.class.getDeclaredField("mode");
        mf.setAccessible(true);
        View queue = (View) field(a.np, "queueScroll");
        if (panel(a) == 2 && (boolean) field(a.np, "fullBleed")) {
            View sheet = (View) field(a.np, "sheetBody"), pill = (View) field(a.np, "actionPill");
            assertEquals(where + ": the queue sheet is up", 1f, (float) field(a.np, "sheetK"), 0.001f);
            assertSame(where + ": the queue is the sheet's list", sheet, queue.getParent());
            // (U1 4.6: the sheet shows the song info or the queue)
            View info = (View) field(a.np, "songInfo");
            View shownOne = (boolean) field(a.np, "sheetInfo") ? info : queue;
            assertSame(where + ": the song info is in the sheet", sheet, info.getParent());
            assertTrue(where + ": the sheet's content shown", shownOne.isShown() && sheet.getAlpha() > 0.99f);
            assertTrue(where + ": only one of them", !(info.isShown() && queue.isShown()));
            assertEquals(where + ": the strip's surface reaches the sheet's top", (float) field(a.np, "sheetTop"), pill.getTop() + pill.getTranslationY(), 1f);
            return;
        }
        assertTrue(where + ": panel pane visible", host.getVisibility() == View.VISIBLE && host.getAlpha() > 0.99f);
        assertEquals(where + ": layout mode", a.np.wide ? 0f : 1f, mf.getFloat(a.np), 0.001f);
        if (panel(a) == 2) assertTrue(where + ": the queue in the pane", queue.getParent() == host && queue.isShown());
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

            // size, name, tablet UI, at least 600dp wide ("this device"), two-pane player (user 2026-12-01: the unfolded
            // Fold keeps the phone's pages and bar; its player is still two-pane; the folded Fold on its side has the
            // split player too since the landscape split, ScreenClass.phoneOnItsSide)
            String[][] steps = {{UNFOLDED_SIZE, "1_unfolded", "", "wide", "two"}, {FOLDED_SIZE, "2_folded", "", "", ""},
                    {"+w905dp-h369dp-land", "3_folded_rotated", "", "wide", "two"}, {"+w369dp-h905dp-port", "4_folded_upright", "", "", ""}};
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
                assertEquals(w + ": two-pane player", !s[4].isEmpty(), a.np.wide);
                assertEquals(w + ": lyrics panel still shown", 1, panel(a));
                assertPanelShown(w, a);
                String out = a.getString(s[3].isEmpty() ? R.string.this_phone : R.string.this_device);
                // (round 2, G style: on its side with a pane open the output chip steps aside, as it always did in
                // G; it still carries the right name)
                boolean chipAside = w.equals("3_folded_rotated") && !((View) field(a.np, "chip")).isShown();
                // (U1 3.3: the phone layout names the output in the strip, and only when it is not this phone's speaker)
                boolean bleed = (boolean) field(a.np, "fullBleed");
                assertTrue(w + ": output named " + out, chipAside || bleed ? out.contentEquals(((TextView) field(a.np, "chipText")).getText())
                        : rowsText(a.np).contains(out));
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

    /** A field of the object's own class (for NowPlaying's inner views). */
    private static Object own(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Cover slot of the current layout, in window coordinates. */
    /** Stage 3 lays out the cover above the card (user 2026-12-01, tablet: the card covered the cover's lower part). */
    private static boolean stageCard(MainActivity a) throws Exception { return (boolean) field(a.np, "stageCard"); }

    /**
     * Stage 3 with the cover above the card (user 2026-12-01): the whole cover right above the card, as wide as it on
     * the same left edge (or, narrower than the card's least width, centred over it), both inside the left half's margins.
     */
    private static void assertStageCard(String n, MainActivity a) throws Exception {
        android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "art3");
        android.graphics.RectF card = boxOf((View) field(a.np, "infoCard"));
        float half = (float) field(a.np, "stageHalf");
        assertTrue(n + ": the cover above the card (" + slot + ", card " + card + ")", slot.bottom <= card.top + 1 && slot.bottom >= card.top - Ui.dpf(24));
        if (slot.width() >= card.width() - 2) {
            assertEquals(n + ": the cover as wide as the card (" + slot + ", card " + card + ")", card.width(), slot.width(), 2f);
            assertEquals(n + ": on the card's left edge (" + slot + ", card " + card + ")", card.left, slot.left, 2f);
        } else {
            assertEquals(n + ": centred over the card (" + slot + ", card " + card + ")", card.centerX(), slot.centerX(), 2f);
        }
        assertTrue(n + ": inside the left half's margins (" + slot + ", card " + card + ", half " + half + ")",
                card.left >= Ui.dpf(16) && card.right <= half - Ui.dpf(16) + 1 && slot.top >= Ui.statusInset);
    }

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

    /** A cover for the screenshots: a soft two-colour picture drawn here (no image files). */
    private static void seedSolidArt(Player.Track t, int color) throws Exception {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(480, 480, android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        Field mf = Img.class.getDeclaredField("MEM");
        mf.setAccessible(true);
        @SuppressWarnings("unchecked") android.util.LruCache<String, android.graphics.Bitmap> mem = (android.util.LruCache<String, android.graphics.Bitmap>) mf.get(null);
        if (t.art != null) mem.put(t.art, b);
        if (t.artSmall != null) mem.put(t.artSmall, b);
    }

    private static void seedArt(Player.Track t) throws Exception {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(480, 480, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 480, 480, 0xFF1E3A8A, 0xFFF97316, android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 480, 480, p);
        p.setShader(null);
        p.setColor(0xCCFDE68A);
        c.drawCircle(300, 170, 90, p);
        p.setColor(0xFF0F172A);
        c.drawRect(0, 360, 480, 480, p);
        Field mf = Img.class.getDeclaredField("MEM");
        mf.setAccessible(true);
        @SuppressWarnings("unchecked") android.util.LruCache<String, android.graphics.Bitmap> mem = (android.util.LruCache<String, android.graphics.Bitmap>) mf.get(null);
        if (t.art != null) mem.put(t.art, b);
        if (t.artSmall != null) mem.put(t.artSmall, b);
    }

    /** Play / pause, previous, next, the progress bar and the time are on screen and inside the window. */
    private static void assertPlaybackControls(String where, MainActivity a) throws Exception {
        for (String f : new String[]{"play", "prev", "next", "seek", "elapsed", "remain", "shuffleBtn", "repeatBtn"}) {
            View v = (View) field(a.np, f);
            assertTrue(where + ": " + f + " shown", v.isShown() && v.getAlpha() > 0.99f);
            int l = leftEdgeInWindow(v);
            assertTrue(where + ": " + f + " inside the window (" + l + ".." + (l + v.getWidth()) + ")",
                    l >= 0 && l + v.getWidth() <= a.root.getWidth() && v.getBottom() <= a.root.getHeight());
        }
    }

    /** No side panel: pages and header have the whole width (beside the sidebar, if it is open). */
    private static void assertNoPlayerInset(String where, MainActivity a) {
        assertEquals(where + ": page reaches the right edge", a.root.getWidth(), rightEdgeInWindow(a.currentPage()));
        assertEquals(where + ": no content inset", 0, a.contentInsetPx());
    }

    /** A cover in two strong colours, split on the diagonal (a "saturated" cover for the background pictures). */
    static android.graphics.Bitmap twoTone(int px, int a, int b) {
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
        for (int y = 0; y < px; y++) for (int x = 0; x < px; x++) bm.setPixel(x, y, x > y ? a : b);
        return bm;
    }

    /**
     * U1 8 (the user picked A for both): the full window's moving background without light shafts (Fold6 inner screen,
     * centred; Tab S10+ on its side, two columns) and the diagonal cover-colour gradient behind the lyrics, each over a
     * light, a dark and a strongly coloured cover. Behind the lyrics, with the lyrics hidden, every sampled point gives
     * the current line (white) 4.5:1 and the next lines (white at 36%) 3:1.
     */
    @Test public void backgroundPictures() throws Exception {
        String[] coverNames = {"light", "dark", "vivid"};
        android.graphics.Bitmap[] covers = {solid(640, 640, 0xFFF2EEE4), solid(640, 640, 0xFF12161C), twoTone(640, 0xFFE2142E, 0xFF1446E2)};
        for (String q : new String[]{"w707dp-h700dp-420dpi", "w1400dp-h876dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.startsWith("w707") ? "fold" : "tab";
            try {
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                for (int i = 0; i < covers.length; i++) {
                    Player.Track t = LocalMusic.songs.get(i);
                    seedBitmap(t, covers[i]);
                    cacheLyrics(t.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song",
                            "Fourth line of the song", "Fifth line of the song", "Sixth line of the song"));
                    playTrack(t, 6000);
                    if (!a.np.isOpen()) a.np.open();
                    idle(1200);
                    if (panel(a) != 0) centred(a);
                    assertTrue(n + ": full window", a.np.wide && !a.np.isSide());
                    shot(a, "u1_h_full_" + n + "_" + coverNames[i]);
                    if (n.equals("tab") && i == 1) {
                        // (the MASTER tier's own wash over the picked background: one picture)
                        Field mp = NowPlaying.class.getDeclaredField("masterBgP");
                        mp.setAccessible(true);
                        mp.setFloat(a.np, 1f);
                        a.np.invalidate(); idle(100);
                        shot(a, "u1_h_full_master_tab");
                        mp.setFloat(a.np, 0f);
                        a.np.invalidate(); idle(100);
                    }

                    showPane(a);
                    assertEquals(n + " " + coverNames[i] + ": the lyrics", 1, panel(a));
                    View ph = (View) field(a.np, "panelHost");
                    ph.setVisibility(View.INVISIBLE);
                    android.graphics.Bitmap f = npFrame(a);
                    ph.setVisibility(View.VISIBLE);
                    android.graphics.RectF pr = (android.graphics.RectF) field(a.np, "panelRect");
                    double worstCur = 99, worstDim = 99;
                    String worstAt = "";
                    for (int gy = 0; gy < 12; gy++) for (int gx = 0; gx < 12; gx++) {
                        int x = (int) (pr.left + pr.width() * (gx + 0.5f) / 12f), y = (int) (pr.top + pr.height() * (gy + 0.5f) / 12f);
                        if (x < 0 || y < 0 || x >= f.getWidth() || y >= f.getHeight()) continue;
                        int bg = f.getPixel(x, y) | 0xFF000000;
                        worstCur = Math.min(worstCur, Backdrops.contrast(0xFFFFFFFF, bg));
                        double dim = Backdrops.contrast(Ui.mix(bg, 0xFFFFFFFF, Backdrops.DIM_LINE_ALPHA / 255f), bg);
                        if (dim < worstDim) worstAt = x + "," + y + " " + Integer.toHexString(bg);
                        worstDim = Math.min(worstDim, dim);
                    }
                    f.recycle();
                    String w = n + " 8.2 " + coverNames[i];
                    // (user 2026-12-02, "가사 배경 걍 커버랑 동일하면 안됨?": the lyrics' side is the blurred cover as on the
                    // phone's lyrics page, no veil worked out for 4.5:1 / 3:1 (U1 8.2); the contrast is only held to that
                    // while a veil is kept)
                    if (NowPlaying.SIDE_LYRICS_VEIL > 0f) {
                        assertTrue(w + ": the current line 4.5:1 (" + worstCur + ")", worstCur >= 4.5);
                        assertTrue(w + ": the next lines 3:1 (" + worstDim + " at " + worstAt + ", pane " + pr + ")", worstDim >= 3.0);
                    }
                    shot(a, "u1_h_stage_" + n + "_" + coverNames[i]);
                    centred(a);
                }
            } finally {
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    /** Top of {@code f} in the player (its view's top, translations included). */
    static float topOf(MainActivity a, String f) throws Exception {
        return boxOf((View) field(a.np, f)).top;
    }

    /**
     * U1 7.1 / 7.2 (Galaxy Tab S10+). On its side the full window has two columns: the cover square in the left half, and
     * in the right half one column, top to bottom: lyric line, title (once: the card's copy hidden), progress bar, times
     * with the badge, transport, like / more, volume, then lyrics · queue with the output name. Upright there is no split:
     * the music bar opens the full window, with no "back to the split" and no full-screen button on the bar; a side panel
     * open on its side becomes the full window upright and the side panel again on its side.
     */
    /**
     * User 2026-12-01 ("폴더블 돌렸을때 5:5로"): the Fold6 inner screen on its side with a smaller display size is wider
     * than 840dp but nearly square: the player panel takes half, not the tablet's 70%. A 16:10 tablet keeps 70%.
     */
    @Test public void nearlySquareFoldSplitsHalfAndHalf() throws Exception {
        ActivityController<MainActivity> c = launch("w864dp-h742dp");
        try {
            assertTrue("nearly square", SplitRatio.nearSquareScreen());
            assertTrue("not the tablet split", !SplitRatio.tabletSplit(864f));
            assertEquals("half and half", 0.5f, SplitRatio.panelShare(Ui.dp(864)), 0.001f);
        } finally { c.pause().stop().destroy(); }
        ActivityController<MainActivity> t = launch("w1280dp-h800dp");
        try {
            assertTrue("tablet: not square", !SplitRatio.nearSquareScreen());
            assertTrue("tablet split", SplitRatio.tabletSplit(1280f));
        } finally { t.pause().stop().destroy(); }
    }

    /**
     * User 12-03 16:35 KST (Tab S10+ on its side, the player on the whole window): lyrics, song info and the queue open as
     * panes beside the cover; one pane = cover 4 : pane 6 ("앨범 커버가 4"), two = a third each ("1:1:1"). Another pane's
     * button opens the second on the right, the same button closes its own pane (the second moving into the first's
     * place), a third kind replaces the second, back closes the second, the split keeps the first only.
     */
    @Test public void tabletFullWindowOpensTwoPanesSideBySide() throws Exception {
        ActivityController<MainActivity> c = launch("w1400dp-h876dp-xhdpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playTrack(t1, 6000);
            idle(600);
            a.np.open(); idle(1200);
            assertTrue("the tablet's full window", a.np.tabletFullWindow() && !a.np.isSide());
            int W = ((View) field(a.np, "content")).getWidth();
            float m = Ui.dpf(NowPlaying.TABLET_PANE_INSET_DP);
            View lb = (View) field(a.np, "lyricsBtn"), qb = (View) field(a.np, "queueBtn");
            View lyr = (View) field(a.np, "lyrics"), qs = (View) field(a.np, "queueScroll");
            shot(a, "u1_tablet_panes_0_preview");

            lb.performClick(); idle(1200);
            assertEquals("lyrics first", 1, panel(a));
            assertEquals("cover 4", 0.4f, (float) field(a.np, "stageShare"), 0.01f);
            android.graphics.RectF p1 = a.np.firstPaneRect();
            assertEquals("the pane 6, to the window's edge", W - m, p1.right, 2f);
            // (past the cover's melt: user 2026-12-01, "뮤직 가사 등등 블러에 안가려지지?")
            assertTrue("the pane from the cover's column, clear of its melt (" + p1 + ")", p1.left >= W * 0.4f + m - 2f && p1.left <= W * 0.4f + Ui.dpf(48));
            assertEquals("no second pane", 0, a.np.secondPane());
            shot(a, "u1_tablet_panes_1_lyrics");

            qb.performClick();
            idle(1200);
            // (the glide between 4 : 6 and thirds: animators end at once under Robolectric, so the halfway point is set and
            // laid out by hand)
            {
                Field k2 = NowPlaying.class.getDeclaredField("pane2K");
                k2.setAccessible(true);
                k2.setFloat(a.np, 0.5f);
                View content = (View) field(a.np, "content");
                content.requestLayout(); a.np.requestLayout();
                a.getWindow().getDecorView().measure(View.MeasureSpec.makeMeasureSpec(a.getWindow().getDecorView().getWidth(), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(a.getWindow().getDecorView().getHeight(), View.MeasureSpec.EXACTLY));
                a.getWindow().getDecorView().layout(0, 0, a.getWindow().getDecorView().getWidth(), a.getWindow().getDecorView().getHeight());
                float sh = (float) field(a.np, "stageShare");
                assertTrue("halfway: the cover's column between 4 : 6 and a third (" + sh + ")", sh < 0.4f - 0.005f && sh > 1f / 3f + 0.005f);
                android.graphics.RectF h1 = a.np.firstPaneRect(), h2 = a.np.secondPaneRect();
                assertTrue("halfway: the second pane partly in (" + h2 + ")", h2.left > W * 2f / 3f && h2.left < W);
                assertTrue("halfway: the first pane ends where the second begins (" + h1 + " | " + h2 + ")", Math.abs(h2.left - h1.right - 2 * m) < 2f);
                drawFrame(a);
                shot(a, "u1_tablet_panes_1to2_mid");
                k2.setFloat(a.np, 1f);
                content.requestLayout(); a.np.requestLayout();
            }
            idle(1200);
            assertEquals("lyrics stay first", 1, panel(a));
            assertEquals("the queue second", 2, a.np.secondPane());
            assertEquals("a third each", 1f / 3f, (float) field(a.np, "stageShare"), 0.01f);
            p1 = a.np.firstPaneRect();
            android.graphics.RectF p2 = a.np.secondPaneRect();
            assertEquals("first pane ends at two thirds", W * 2f / 3f - m, p1.right, 2f);
            assertEquals("second pane starts at two thirds", W * 2f / 3f + m, p2.left, 2f);
            assertEquals("second pane to the window's edge", W - m, p2.right, 2f);
            assertTrue("lyrics and queue both shown", lyr.isShown() && qs.isShown());
            View content = (View) field(a.np, "content");
            int[] co = new int[2], q = new int[2], l = new int[2];
            content.getLocationInWindow(co); qs.getLocationInWindow(q); lyr.getLocationInWindow(l);
            assertTrue("the queue in the second pane", q[0] - co[0] >= p2.left - 2 && l[0] - co[0] + lyr.getWidth() <= p1.right + 2);
            assertTrue("the second pane opaque", ((View) field(a.np, "pane2Host")).getAlpha() > 0.99f);
            shot(a, "u1_tablet_panes_2_lyrics_queue");

            a.np.showWideInfo(true); idle(1200);
            assertEquals("the song info replaces the second", NowPlaying.PANEL_INFO, a.np.secondPane());
            assertEquals("lyrics still first", 1, panel(a));
            View wi = (View) field(a.np, "wideInfo");
            assertTrue("the song info shown in the second pane", wi.isShown() && !qs.isShown() && lyr.isShown());
            int[] w2 = new int[2];
            wi.getLocationInWindow(w2); lyr.getLocationInWindow(l);
            assertTrue("the song info right of the lyrics", w2[0] >= l[0] + lyr.getWidth());
            shot(a, "u1_tablet_panes_2_lyrics_info");

            lb.performClick(); idle(1400);
            assertEquals("the first closed: the song info moved into its place", NowPlaying.PANEL_INFO, panel(a));
            assertEquals("one pane again", 0, a.np.secondPane());
            assertEquals("cover 4 again", 0.4f, (float) field(a.np, "stageShare"), 0.01f);
            assertTrue("lyrics gone", !lyr.isShown());
            shot(a, "u1_tablet_panes_1_info");

            qb.performClick(); idle(1200);
            assertEquals("the queue second beside the song info", 2, a.np.secondPane());
            shot(a, "u1_tablet_panes_2_info_queue");
            // (the device shots of 12-03: the song info ran on under the strip, over its last cards)
            android.graphics.RectF strip = (android.graphics.RectF) field(a.np, "wideStrip3");
            int[] np0 = new int[2];
            a.np.getLocationInWindow(np0);
            wi.getLocationInWindow(w2);
            if (strip.height() > 0f && strip.right + np0[0] > w2[0] && strip.left + np0[0] < w2[0] + wi.getWidth())
                assertTrue("the song info ends above the strip (" + (w2[1] + wi.getHeight()) + " vs " + (strip.top + np0[1]) + ")",
                        w2[1] + wi.getHeight() <= strip.top + np0[1] + 1);
            assertTrue("back closes the second", a.np.backStep());
            idle(1200);
            assertEquals("back: the second gone", 0, a.np.secondPane());
            assertEquals("back: the first stays", NowPlaying.PANEL_INFO, panel(a));
            assertEquals("cover 4 after back", 0.4f, (float) field(a.np, "stageShare"), 0.01f);

            lb.performClick(); idle(1200);
            assertEquals("lyrics second", 1, a.np.secondPane());
            a.np.collapse(); idle(1500);
            assertTrue("the split", a.np.isSide());
            assertEquals("the split has no second pane", 0, a.np.secondPane());
            assertTrue("lyrics back in the first pane's host", lyr.getParent() == field(a.np, "panelHost"));
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    @Test public void tabletTwoColumnsOnItsSideAndNoSplitUpright() throws Exception {
        ActivityController<MainActivity> c = launch("w1400dp-h876dp-xhdpi");
        MainActivity a = c.get();
        try {
            // (the volume bar is an option since 2026-12-01, off by default: these check the layout with it)
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_VOLUME, true).commit();
            a.np.playerOptionsChanged();
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playTrack(t1, 6000);
            idle(600);
            a.np.open(); idle(1200);
            int W = a.np.getWidth();
            assertTrue("two columns", a.np.wide && (boolean) field(a.np, "twoCol"));
            android.graphics.RectF art = artBig(a);
            // (user 2026-12-02, "가로 앨범 4:6": the cover's column is stageShare of the window)
            assertEquals("the cover in the left column", W * (float) field(a.np, "stageShare") / 2f, art.centerX(), Ui.dpf(4));
            assertTrue("a big square", art.width() >= Ui.dpf(500) && Math.abs(art.width() - art.height()) < 2);
            // (user 2026-12-01, "3:7 언밸런스": ♡ and … at the title row's right end, as on the phone)
            // (user 2026-12-01, "볼륨 없애랬잖아": the full window has no volume row even with the option on)
            assertTrue("no volume in the full window", !shown(a, "vol"));
            if ((boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap")) {
                assertSideWholeCardRight("tablet on its side", a);
            } else {
                String[] order = {"nowLine", "title", "seek", "play", "queueBtn"};
                // (user 2026-12-02, Spotify's layout: the one + where ⋮ was, at the title row's right end)
                assertTrue("+ level with the title, at its right", topOf(a, "plus") < topOf(a, "seek")
                        && boxOf((View) field(a.np, "plus")).left >= boxOf((View) field(a.np, "title")).right - 1);
                float prevTop = -1;
                for (String f : order) {
                    View v = (View) field(a.np, f);
                    android.graphics.RectF b = boxOf(v);
                    // (user 2026-12-02, "우측으로 보낼때 플래토 ... 좌측에 있을때 사이즈로 유지하고 앨범 조금 침범해도": on its side the
                    // card's rows keep the left column's width on the right margin, reaching over the cover where the column
                    // is narrower)
                    boolean onCard = f.equals("title") || f.equals("seek") || f.equals("play");
                    float minL = onCard && (boolean) field(a.np, "landStage")
                            ? Math.min(W / 2f, W - Ui.dpf(NowPlaying.LAND_COL_MARGIN_DP) - (float) field(a.np, "cardW")) : W / 2f;
                    assertTrue(f + " in the right half (" + b + ")", b.left >= minL - 1);
                    assertTrue(f + " below the one before (" + b.top + " after " + prevTop + ")", b.top > prevTop);
                    prevTop = b.top;
                }
                assertTrue("the badge between the times", topOf(a, "audioBadge") > topOf(a, "seek"));
                assertTrue("the title once", !shown(a, "infoTitle") && !shown(a, "infoArtist"));
                View chip = (View) field(a.np, "chip"), qb = (View) field(a.np, "queueBtn");
                assertTrue("the output name beside lyrics · queue", Math.abs(boxOf(chip).centerY() - boxOf(qb).centerY()) < Ui.dp(12));
                assertApart("two columns", a, "title", "artist", "seek", "elapsed", "remain", "audioBadge", "shuffleBtn", "prev", "play",
                        "next", "repeatBtn", "plus", "more", "vol", "lyricsBtn", "queueBtn", "chip", "nowLine");
            }
            shot(a, "u1_g_tablet_two_columns");
            showPane(a);
            assertTrue("lyrics beside the cover", panel(a) == 1);
            shot(a, "u1_g_tablet_two_columns_lyrics");
            centred(a);
            a.np.close(); idle(1000);

            // a side panel on its side → upright: the full window; on its side again: the side panel
            a.onMini(); idle(1200);
            assertTrue("on its side: the split", a.np.isSide());
            resize(c, "+w876dp-h1400dp");
            assertTrue("upright: the full window", a.np.isOpen() && !a.np.isSide());
            assertTrue("upright: no 'back to the split'", !shown(a, "modeSide"));
            shot(a, "u1_g_tablet_upright_full");
            resize(c, "+w1400dp-h876dp");
            assertTrue("on its side again: the side panel", a.np.isOpen() && a.np.isSide());
            a.np.close(); idle(1000);

            resize(c, "+w876dp-h1400dp");
            a.onMini(); idle(1200);
            assertTrue("upright: the music bar opens the full window", a.np.isOpen() && !a.np.isSide());
            a.np.collapse(); idle(800);
            assertTrue("upright: no split to go back to", !a.np.isSide());
            a.np.close(); idle(1000);
            java.lang.reflect.Method fa = Dock.class.getDeclaredMethod("miniFullA");
            fa.setAccessible(true);
            assertEquals("upright: no full-screen button on the bar", 0f, (float) fa.invoke(a.dock), 0f);
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-01 (Tab S10+ on its side, three screenshots: "볼륨 없애랬잖아 플래토 길어 미러 왜 안들어가 가사 확장했다고
     * 앨범은 왜 작아져 미러 어디감"): with the volume option on and Settings > Full-screen mirror left on "Short", the
     * preview, the lyrics and the song info all keep the cover filling the left half from under the status bar, mirrored;
     * no volume row in the card; with the lyrics open the card lies folded on the cover's foot, and the card in the split
     * is no taller than the preview's.
     */
    /**
     * User 2026-12-02 ("지금은 플래토 색 검은 일변도인데 라이트 모드 쫓아가게 못해?"): in the light theme the plateau is
     * light frost and the song's title and transport on it are dark; in the dark theme it stays dark with white controls.
     */
    @Test public void plateauFollowsTheTheme() throws Exception {
        boolean savedDark = Ui.dark;
        for (boolean dark : new boolean[]{false, true}) {
            Ui.dark = dark;
            ActivityController<MainActivity> c = launch("w1400dp-h876dp-xhdpi");
            MainActivity a = c.get();
            try {
                Ui.dark = dark;
                Player.Track t1 = LocalMusic.songs.get(0);
                seedArt(t1);
                playFirstSong(a);
                a.onMini(); idle(1000);
                a.np.expand(); idle(1200);
                drawFrame(a);
                View card = (View) field(a.np, "infoCard");
                assertTrue(dark + ": the plateau shown", card.isShown() && card.getAlpha() > 0.99f);
                float ink = (float) field(a.np, "ink");
                TextView title = (TextView) field(a.np, "title");
                double lum = android.graphics.Color.luminance(title.getCurrentTextColor() | 0xFF000000);
                Icons.IconView play = (Icons.IconView) field(a.np, "play");
                double playLum = android.graphics.Color.luminance(((int) own(play, "color")) | 0xFF000000);
                if (dark) {
                    assertEquals("dark: white controls", 0f, ink, 0.001f);
                    assertTrue("dark: white title (" + lum + ")", lum > 0.9);
                    assertEquals("dark: white on the strip", 0f, (float) field(a.np, "stripInk"), 0.001f);
                } else {
                    assertEquals("light: dark ink on the plateau", 1f, ink, 0.001f);
                    assertTrue("light: dark title (" + lum + ")", lum < 0.05);
                    assertTrue("light: dark play button (" + playLum + ")", playLum < 0.05);
                    assertTrue("light: a light plateau", android.graphics.Color.luminance(NowPlaying.LIGHT_PLATEAU | 0xFF000000) > 0.85);
                    // (user 2026-12-02, "지금 재생중 바도 라이트모드 적용되게": the strip under it too)
                    assertEquals("light: dark ink on the strip", 1f, (float) field(a.np, "stripInk"), 0.001f);
                    TextView from = (TextView) field(a.np, "fromName");
                    assertTrue("light: the strip's title dark", android.graphics.Color.luminance(from.getCurrentTextColor() | 0xFF000000) < 0.05);
                }
                shot(a, "plateau_" + (dark ? "dark" : "light"));
            } finally {
                c.pause().stop().destroy();
                Ui.dark = savedDark;
            }
        }
    }

    /**
     * Preview for the user (2026-12-02 23:58 KST, "4:6 분할했을때 ... 5:5로 돌리는게 나을지?" / "가로 5대5는 미리보기 좀
     * 봐조"): the lyrics unfolded on the 폴드 울트라 and a tablet on their side, the cover's column at 4:6 and at 5:5.
     * Shots only; the ratio is not changed until the user picks.
     */
    @Test public void landscapeLyricsAtFourSixAndHalf() throws Exception {
        for (String q : new String[]{"w864dp-h742dp", "w1400dp-h876dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(1, q.indexOf('d'));
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").putBoolean("lyrics", true).commit();
                a.np.playerOptionsChanged();
                a.np.reflectionChanged();
                Player.Track t1 = LocalMusic.songs.get(0);
                seedArt(t1);
                cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song",
                        "Fourth line of the song", "Fifth line of the song", "Sixth line of the song"));
                playFirstSong(a);
                a.onMini(); idle(1000);
                a.np.expand(); idle(1200);
                for (float share : new float[]{0.4f, 0.5f}) {
                    // (keyed by the controls' width, which is what the player lays out with)
                    View content = (View) field(a.np, "content");
                    SplitRatio.put(NowPlaying.STAGE_LAND_KIND, content.getWidth() / Ui.density, share);
                    content.requestLayout(); a.np.requestLayout(); idle(800);
                    if (panel(a) == 0) { showPane(a); idle(1200); }
                    drawFrame(a); idle(300);
                    // (user 12-03 picked B, 5:5 everywhere: the stored ratio no longer moves the landscape stage)
                    // (user 12-03 16:35 KST, "앨범 커버가 4": the tablet's full window with a pane open is cover 4 : pane 6)
                    float wantShare = a.np.tabletFullWindow() ? NowPlaying.TABLET_ONE_PANE_STAGE : 0.5f;
                    assertEquals(n + ": the cover's column whatever was stored (" + share + ")", wantShare, (float) field(a.np, "stageShare"), 0.01f);
                    shot(a, "ratio_preview_" + n + "_" + Math.round(share * 10) + "_" + Math.round(10 - share * 10));
                }
            } finally {
                SplitRatio.put(NowPlaying.STAGE_LAND_KIND, ((View) field(a.np, "content")).getWidth() / Ui.density, 0.4f);
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * User 2026-12-03 00:54 KST ("하단 재생바 축소(가운데로 쏙 들어감) 상태에서 열면 플래토 좌우 블러 이상해"): opened from
     * the collapsed bar, the plateau kept what lay behind it as it was while the player rose out of the narrow bar, with
     * bands at its sides. Once open, what the plateau last drew behind itself is the whole player.
     */
    @Test public void plateauOpenedFromTheCollapsedBarTakesTheWholePlayerBehindIt() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.dock.setCollapsed(true); idle(900);
            a.np.open(); idle(1500);
            drawFrame(a); idle(300);
            assertTrue("open", a.np.isOpen());
            android.graphics.RectF rect = (android.graphics.RectF) field(a.np, "rect");
            android.graphics.RectF behind = (android.graphics.RectF) field(a.np, "plateauBehindRect");
            assertEquals("the player is the whole window", a.np.getWidth(), rect.width(), 1f);
            assertEquals("the plateau's background laid over the whole player " + behind + " / " + rect, rect.width(), behind.width(), 1f);
            assertEquals("the plateau's background from the player's left", rect.left, behind.left, 1f);
            shot(a, "u1_phone_plateau_from_collapsed_bar");
        } finally {
            c.pause().stop().destroy();
        }
    }

    @Test public void tabletOnItsSideKeepsTheBigCoverWhateverTheMirrorSetting() throws Exception {
        ActivityController<MainActivity> c = launch("w1400dp-h876dp-xhdpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_VOLUME, true)
                    .putString("reflection", "always").putBoolean("lyrics", true).commit();
            a.np.playerOptionsChanged();
            a.np.reflectionChanged();
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song",
                    "Fourth line of the song", "Fifth line of the song"));
            playFirstSong(a);
            a.onMini(); idle(1000);
            a.np.expand(); idle(1200);
            int W = a.np.getWidth(), s = Ui.statusInset;
            assertTrue("on its side: the Cider-like layout", (boolean) field(a.np, "landStage"));
            android.graphics.RectF prev = new android.graphics.RectF(artBig(a));
            assertEquals("preview: the cover from the left edge " + prev, 0f, prev.left, 1f);
            // (user 2026-12-01, "앨범 너무 위로 가있네 ... 여유 있으니 좀 줘도": a little room under the status bar)
            // (the rule on its side, 1:1: half the free height above the cover; the free height runs down to the card,
            // user 2026-12-02 "상단 미러 줄이고 앨범을 위쪽으로": none where the card lies over the cover's foot)
            float free = (float) field(a.np, "cardY") - Ui.dpf(NowPlaying.STAGE_CARD_GAP_DP) - s - prev.height();
            float want = (float) Math.floor(NowPlaying.autoTopBand(Math.max(0f, free), NowPlaying.topShare(true), 0f, Ui.dpf(NowPlaying.TOP_SHARE_MIN_FREE_DP)));
            // (user 12-03, "앨범이 세로중앙이 맞는편이 더 낫지 않음?": with the card in the right column (B) the cover is centred
            // on that block's centre line, never higher than the rule above puts it)
            float wantTop = s + want;
            if ((float) field(a.np, "landBlockBot") > 0f)
                wantTop = Math.max(wantTop, (float) field(a.np, "landBlockMid") - prev.height() / 2f);
            assertEquals("preview: half the free height above the card under the status bar " + prev, wantTop, prev.top, 2f);
            assertTrue("preview: the cover fills the half or the window's height " + prev,
                    // (user 2026-12-02, "가로 앨범 4:6": the cover's column is stageHalf wide)
                    Math.abs(prev.right - (float) field(a.np, "stageHalf")) <= 2 || Math.abs(prev.bottom - a.np.getHeight()) <= 2);
            assertTrue("no volume in the full window", !shown(a, "vol"));
            float card2H = ((View) field(a.np, "infoCard")).getHeight();
            float card2W = ((View) field(a.np, "infoCard")).getWidth();
            android.graphics.RectF strip2 = boxOf((View) field(a.np, "wideStrip"));
            shot(a, "u1_tab_side_preview_short_setting");
            showPane(a);
            idle(600);
            assertEquals("lyrics open", 1, panel(a));
            android.graphics.RectF lyr = new android.graphics.RectF(artBig(a));
            // (user 12-03 16:35 KST, "앨범 커버가 4": on the tablet's full window a pane open makes the cover's column 4 of 10;
            // was: the cover keeps the preview's size)
            float paneCov = a.np.tabletFullWindow() ? Math.min(prev.width(), a.np.getWidth() * NowPlaying.TABLET_ONE_PANE_STAGE) : prev.width();
            assertEquals("lyrics: the cover in the 4 : 6 column " + lyr + " vs " + prev, paneCov, lyr.width(), 2f);
            // (user 12-03, picked B-2: with a pane open the cover goes back up over the card, never above the window's top
            // and clear of the status bar (user 12-03 08:17, "원본 커버 항상 전부 보이게"))
            assertTrue("lyrics: up for the card, the whole cover in view " + lyr + " vs " + prev,
                    lyr.top <= prev.top + 2f && lyr.top >= Ui.statusInset - 2f);
            assertTrue("lyrics: mirrored", (float) field(a.np, "reflA") > 0.9f);
            // (user 2026-12-02, "가로모드 플래토 확장축소에 의미가 없음 / 정보량 변동 없음": on its side the card never folds;
            // "폭 좌든 우든 유지": the card and the strip keep the preview's width in the left column; changed by the user
            // 2026-12-02 on the Fold6 on its side with the lyrics open, "플래토 작음": the card is the cover's width there)
            boolean swapL = (boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap");
            if (swapL) assertSidePaneCardLeft("lyrics", a);
            else assertTrue("lyrics: the card not folded on its side", (float) field(a.np, "foldAmt") < 0.01f);
            View card = (View) field(a.np, "infoCard");
            android.graphics.RectF lyrCov = artBig(a);
            // (user 2026-12-02, "블러도 포함시키고": the cover as seen, its melt past the right edge included)
            float lyrMelt = meltW(a.np, lyrCov);
            // (user 2026-12-02 22:28 KST: a tall window on its side (landSwap) has the folded card under the cover with a
            // pane open, checked above; the cover's width is the rule for the whole card under the cover)
            if (!swapL) assertEquals("lyrics: the card as wide as the cover (" + lyrCov + ")", Math.min(lyrCov.width() + lyrMelt, a.np.getWidth() / 2f + lyrMelt) - 2f * Ui.dpf(NowPlaying.PLATEAU_FLOAT_DP), card.getWidth(), Ui.dpf(2));
            assertEquals("lyrics: the strip as wide as the preview's", strip2.width(), boxOf((View) field(a.np, "wideStrip")).width(), Ui.dpf(2));
            if (!swapL) {
                tap(a.np, boxOf(card).centerX(), boxOf(card).top + Ui.dpf(12));
                idle(800);
                assertTrue("lyrics: a tap on the card does not fold it", (float) field(a.np, "foldAmt") < 0.01f);
            }
            assertTrue("no volume in the split", !shown(a, "vol"));
            shot(a, "u1_tab_side_lyrics_short_setting");
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            sp.invoke(a.np, 3); idle(1200);
            android.graphics.RectF info = new android.graphics.RectF(artBig(a));
            assertEquals("song info: the cover in the 4 : 6 column " + info + " vs " + prev, paneCov, info.width(), 2f);
            assertTrue("song info: mirrored", (float) field(a.np, "reflA") > 0.9f);
            if (swapL) assertSidePaneCardLeft("song info", a);
            else assertTrue("song info: the card whole again", (float) field(a.np, "foldAmt") < 0.01f);
            assertTrue("song info: the card no taller than the preview's (" + card.getHeight() + " vs " + card2H + ")", card.getHeight() <= card2H + Ui.dp(40));
            shot(a, "u1_tab_side_info_short_setting");
        } finally {
            MainActivity.prefs(a).edit().remove(NowPlaying.PREF_VOLUME).remove("reflection").putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-01 (Fold6 inner screen, six screenshots: "곡정보 터치로 올라와지는거 하지 말랬는데 아직 드럼 / 미러 이상함
     * 가운데 블러때문에 가사 가려짐 약간 오른쪽으로 / 다음 재생 표시중에는 가사로 넘어가는 버튼 표시, 가사/다음 재생
     * 나와있을때 똑같이 스크롤로 곡 정보로 / 좌우 분할 플래토 너무 길다"), upright and on its side: the queue pane has a
     * button over to the lyrics; a swipe up on the left column with the lyrics or the queue open brings the song info, and
     * back returns to the pane it came from; a tap never brings the song info; the lyrics start clear of the seam; the card
     * in the split ends right under its transport row (no volume row, no empty foot).
     */
    @Test public void foldSplitPanesSwipeToTheSongInfo() throws Exception {
        for (String q : new String[]{"w750dp-h700dp-xhdpi", "w900dp-h750dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            try {
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                Player.Track t1 = LocalMusic.songs.get(0);
                seedArt(t1);
                cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song",
                        "Fourth line of the song", "Fifth line of the song"));
                playFirstSong(a);
                a.np.open(); idle(1000);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                assertTrue(n + ": full window", a.np.wide && !a.np.isSide());
                int W = a.np.getWidth(), H = a.np.getHeight();
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 2); idle(1200);
                assertEquals(n + ": the queue", 2, panel(a));
                View lb = (View) field(a.np, "queueLyricsBtn");
                assertNotNull(n + ": a lyrics button in the queue", lb);
                assertTrue(n + ": shown", lb.isShown());
                shot(a, "u1_fold_" + n + "_queue");
                // a swipe up on the left column (the cover): the song info, back: the queue again
                float half = (float) field(a.np, "stageHalf");
                drag(a, half * 0.5f, H * 0.55f, half * 0.5f, H * 0.15f, 200);
                idle(1000);
                assertEquals(n + ": the queue, swiped up: the song info", NowPlaying.PANEL_INFO, panel(a));
                a.onBackPressed(); idle(1000);
                assertEquals(n + ": back: the queue", 2, panel(a));
                lb = (View) field(a.np, "queueLyricsBtn");
                lb.performClick(); idle(1200);
                assertEquals(n + ": the button: the lyrics", 1, panel(a));
                drag(a, half * 0.5f, H * 0.55f, half * 0.5f, H * 0.15f, 200);
                idle(1000);
                assertEquals(n + ": the lyrics, swiped up: the song info", NowPlaying.PANEL_INFO, panel(a));
                a.onBackPressed(); idle(1000);
                assertEquals(n + ": back: the lyrics", 1, panel(a));
                // the lyrics clear of the seam: their text 26dp or more right of the split
                Object lv = field(a.np, "lyrics");
                Field pf = lv.getClass().getDeclaredField("pad");
                pf.setAccessible(true);
                View lyr = (View) lv;
                int[] ll = new int[2], nl = new int[2];
                lyr.getLocationInWindow(ll); a.np.getLocationInWindow(nl);
                float textL = ll[0] - nl[0] + pf.getInt(lv);
                float ox = a.np.getWidth() - ((View) field(a.np, "content")).getWidth();
                assertTrue(n + ": the lyrics start clear of the seam (" + textL + " / " + (ox + half) + ")", textL >= ox + half + Ui.dpf(26));
                // the card: no empty foot under the transport
                View card = (View) field(a.np, "infoCard"), play = (View) field(a.np, "play");
                android.graphics.RectF cr = boxOf(card), pr = boxOf(play);
                assertTrue(n + ": no volume", !shown(a, "vol"));
                // (user 2026-12-02 22:28 KST, "가사 확장되면 좌측에 축소 플래토": with a pane open on its side the card is the
                // folded one under the cover, the song alone; the full-card checks are for the rest)
                boolean swapped = (boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap");
                if (swapped) {
                    assertSidePaneCardLeft(n, a);
                    android.graphics.RectF fsr = boxOf((View) field(a.np, "wideStrip"));
                    assertTrue(n + ": the strip in the right column " + fsr, fsr.centerX() > (float) field(a.np, "stageHalf"));
                    shot(a, "u1_fold_" + n + "_lyrics");
                    tap(a.np, fsr.centerX(), fsr.centerY());
                    idle(1000);
                    assertTrue(n + ": a tap on the strip: not the song info", panel(a) != NowPlaying.PANEL_INFO && !a.np.wideInfoUp());
                    continue;
                }
                if ((float) field(a.np, "foldAmt") < 0.01f)
                    assertTrue(n + ": the card ends under its transport (" + (cr.bottom - pr.bottom) + "px)", cr.bottom - pr.bottom <= Ui.dpf(32));
                shot(a, "u1_fold_" + n + "_lyrics");
                // (user 2026-12-01: the strip docked right under the card, as wide as it)
                View strip = (View) field(a.np, "wideStrip");
                android.graphics.RectF sr = boxOf(strip);
                // (user 2026-12-02: the strip stays where the preview has it when a pane opens, below the card)
                android.graphics.RectF ps = (android.graphics.RectF) field(a.np, "wideStripRect");
                // (user 2026-12-02, pictures 17 and 51 "재생바 오른쪽으로 붙이기": a preview strip across the whole window
                // goes to the right column, at its height)
                float halfS = (float) field(a.np, "stageHalf");
                if (!(boolean) field(a.np, "landStage")) {
                    // (user 2026-12-03 01:35 KST, the 폴드 울트라 upright, "플래토 확장. 재생중바. 같이 앨범아트 아래로": the strip
                    // docked under the whole card, in the cover's column)
                    assertTrue(n + ": the strip under the card (" + sr + " / " + cr + ")", sr.top >= cr.bottom - 1 && sr.top <= cr.bottom + Ui.dpf(24));
                    assertTrue(n + ": the strip in the cover's column (" + sr + ", half " + halfS + ")", sr.centerX() < halfS);
                } else if (ps.left < halfS - 1 && ps.right > halfS + 1) {
                    // (user 2026-12-02, "아래 재생바 폭도 플래토랑 똑같게" and "플래토는 좌측에 있을 때 사이즈로 유지, 앨범 조금 침범해도"
                    // : on its side the strip is the card's width, so it may reach a little past the half into the cover)
                    boolean inRight = (boolean) field(a.np, "landStage") ? sr.centerX() > halfS && sr.right <= a.np.getWidth() : sr.left >= halfS;
                    assertTrue(n + ": the strip in the right column (" + sr + ", half " + halfS + ")", inRight && Math.abs(sr.top - ps.top) <= Ui.dpf(2));
                } else {
                    assertEquals(n + ": the strip as wide as the preview's", ps.width(), sr.width(), Ui.dpf(2));
                    // (user 2026-12-02, "플래토랑 재생중 바 정렬 아래로 맞추기": a strip in the right column has the card in the
                    // left one ending where it does)
                    if (sr.left >= halfS - 1 && cr.right <= halfS + 1) assertEquals(n + ": the card's bottom on the strip's", sr.bottom, cr.bottom, Ui.dpf(2));
                    else assertTrue(n + ": below the card", sr.top >= cr.bottom - 1);
                }
                // (the fixed rule: the card as wide as the cover)
                android.graphics.RectF cov = artBig(a);
                // (user 2026-12-01, "플래토 너무 붙었음. 여유공간은 줄것": a cover from the window's edge has the card 16dp in
                // from both of its sides, centred under it)
                // (user 2026-12-02 on the Fold6, "플래토 작음": no margins any more, exactly the cover's width)
                // (user 2026-12-02, "떠 있어야지": floating PLATEAU_FLOAT_DP inside the cover's edges)
                // (user 2026-12-02, "블러 기준 좌우 대칭 ... 블러도 포함시키고": the cover as seen, its melt included)
                float melt = meltW(a.np, cov);
                float wantW = cov.width() + melt - 2f * Ui.dpf(NowPlaying.PLATEAU_FLOAT_DP);
                // (user 2026-12-02, "폭 좌든 우든 유지" had it no wider than the preview's card on its side; the same day on the
                // Fold6 on its side, "플래토 작음": the cover's width there too)
                assertEquals(n + ": the card as wide as the cover", wantW, cr.width(), Ui.dpf(3));
                assertEquals(n + ": centred under the cover", cov.centerX() + melt / 2f, cr.centerX(), Ui.dpf(2));
                // a tap on the strip: never the song info
                tap(a.np, sr.centerX(), sr.centerY());
                idle(1000);
                assertTrue(n + ": a tap on the strip: not the song info", panel(a) != NowPlaying.PANEL_INFO && !a.np.wideInfoUp());
            } finally {
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * User 2026-12-01 (coordinator: "the person has also seen it missing on real devices"): with a high-contrast checker
     * cover the bottom mirror is plainly there under the cover, on the phone, the Fold split (preview and lyrics) and a
     * tablet on its side (preview and lyrics): right under the cover's foot the row shows the checker's light and dark
     * squares, mirrored. Pictures u1_mirror_check_*.
     */
    @Test public void bottomMirrorShowsWithADetailedCover() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", "w750dp-h700dp-xhdpi", "w1400dp-h876dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").putBoolean("lyrics", true).commit();
                a.np.reflectionChanged();
                Player.Track t1 = LocalMusic.songs.get(0);
                seedBitmap(t1, checker(640, 64, 0xFFF2F2F2, 0xFFD0202A));
                cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
                playFirstSong(a);
                a.np.open(); idle(1000);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                for (int stage = 0; stage < 2; stage++) {
                    if (stage == 1) {
                        if (!a.np.wide) break;
                        java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                        sp.setAccessible(true);
                        sp.invoke(a.np, 1); idle(1500);
                    }
                    idle(1200);
                    drawFrame(a); idle(600);
                    android.graphics.Bitmap f = npFrame(a);
                    android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                    float ox = a.np.getWidth() - ((View) field(a.np, "content")).getWidth();
                    String w = n + (stage == 0 ? " preview" : " lyrics") + " " + art;
                    // (the wide preview's mirrors are drawn by drawWideMirrors, not through reflA: there the pixels below decide)
                    if (!a.np.wide || stage == 1) assertTrue(w + ": mirrored", (float) field(a.np, "reflA") > 0.9f);
                    int y = Math.min(f.getHeight() - 1, Math.round(art.bottom + Ui.dpf(3)));
                    int lo = 255, hi = 0;
                    for (int x = Math.round(ox + art.left + Ui.dpf(4)); x < Math.round(ox + art.right - Ui.dpf(4)); x += 2) {
                        int b = bright(f.getPixel(x, y));
                        lo = Math.min(lo, b); hi = Math.max(hi, b);
                    }
                    shot(a, "u1_mirror_check_" + n + (stage == 0 ? "_preview" : "_lyrics"));
                    // (where nothing lies over it: the checker's squares plain right under the foot)
                    View card = (View) field(a.np, "infoCard");
                    android.graphics.RectF cr = boxOf(card);
                    boolean covered = cr.top + ox * 0 <= art.bottom + Ui.dpf(4) && cr.bottom >= art.bottom + Ui.dpf(4) && cr.left < art.right && cr.right > art.left;
                    if (!covered) assertTrue(w + ": the checker mirrored under the cover (brightness " + lo + ".." + hi + ")", hi - lo >= 40);
                    f.recycle();
                }
            } finally {
                MainActivity.prefs(a).edit().remove("reflection").putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * User 2026-12-02 ("이 두 화면 미러 수정 필요", Fold unfolded: the split with lyrics and the player alone): with a cover
     * whose edge is a plain light frame (as Vaundy's "replica"), the mirror right above and right below the cover
     * carries the frame's colour on, so the cover does not end in a darker grey band. Pictures u1_mirror_frame_*.
     */
    @Test public void mirrorCarriesAFramedCoverOn() throws Exception {
        String q = "w750dp-h700dp-xhdpi";
        ActivityController<MainActivity> c = launch(q);
        MainActivity a = c.get();
        try {
            // (the lyric line's text and its shadow sit right under the cover in the preview: measured without them, the
            // mirror alone; the lyrics pane still opens for the second stage)
            MainActivity.prefs(a).edit().putString("reflection", "always").putBoolean("lyrics", true).commit();
            a.np.reflectionChanged();
            Player.Track t1 = LocalMusic.songs.get(0);
            int frame = 0xFFC9D2DE;
            android.graphics.Bitmap cov = solid(640, 640, frame);
            android.graphics.Canvas cc = new android.graphics.Canvas(cov);
            cc.drawRect(90, 90, 550, 550, paint(0xFFE8C020));
            cc.drawCircle(320, 320, 150, paint(0xFFD0202A));
            seedBitmap(t1, cov);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playFirstSong(a);
            a.np.open(); idle(1000);
            if (a.np.isSide()) { a.np.expand(); idle(1200); }
            StringBuilder bad = new StringBuilder();
            for (int stage = 0; stage < 2; stage++) {
                if (stage == 1) {
                    java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                    sp.setAccessible(true);
                    sp.invoke(a.np, 1); idle(1500);
                }
                idle(1200);
                drawFrame(a); idle(600);
                View nl = (View) field(a.np, "nowLine");
                int nlv = nl.getVisibility();
                nl.setVisibility(View.INVISIBLE);
                android.graphics.Bitmap f = npFrame(a);
                nl.setVisibility(nlv);
                android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                float ox = a.np.getWidth() - ((View) field(a.np, "content")).getWidth();
                String w = (stage == 0 ? "preview" : "lyrics") + " " + art;
                shot(a, "u1_mirror_frame_" + (stage == 0 ? "preview" : "lyrics"));
                int x0 = Math.round(ox + art.left + art.width() * 0.3f), x1 = Math.round(ox + art.left + art.width() * 0.7f);
                // the cover's own frame, just inside its edges, and the mirror just outside them
                for (int side = 0; side < 2; side++) {
                    float edge = side == 0 ? art.top : art.bottom;
                    int yIn = Math.round(side == 0 ? edge + Ui.dpf(6) : edge - Ui.dpf(6));
                    int yOut = Math.round(side == 0 ? edge - Ui.dpf(6) : edge + Ui.dpf(6));
                    if (side == 0 && yOut < Ui.statusInset + Ui.dpf(2)) continue;   // (no band above the cover)
                    if (yOut < 0 || yOut >= f.getHeight()) continue;
                    // (user 2026-12-02 "앨범 최대로 보여줘": on a short window the cover runs on under the card; there the
                    // card and its shadow are measured, not the mirror)
                    boolean underGlass = false;
                    for (String gv : new String[]{"infoCard", "wideStrip"}) {
                        View g = (View) field(a.np, gv);
                        if (!g.isShown() || g.getAlpha() < 0.01f) continue;
                        android.graphics.RectF gb = boxOf(g);
                        gb.offset(ox, 0);
                        gb.inset(0, -Ui.dpf(20));
                        if (gb.left < x1 && gb.right > x0 && (gb.contains(gb.centerX(), yIn) || gb.contains(gb.centerX(), yOut))) underGlass = true;
                    }
                    if (underGlass) continue;
                    int worst = 0;
                    for (int x = x0; x < x1; x += 4) worst = Math.max(worst, Math.abs(bright(f.getPixel(x, yIn)) - bright(f.getPixel(x, yOut))));
                    if (worst > 24) bad.append(w).append(side == 0 ? ": above" : ": below").append(" differs by ").append(worst)
                            .append(" (in ").append(Integer.toHexString(f.getPixel((x0 + x1) / 2, yIn))).append(", out ")
                            .append(Integer.toHexString(f.getPixel((x0 + x1) / 2, yOut))).append("); ");
                }
                f.recycle();
            }
            assertTrue("the mirror carries the frame on: " + bad, bad.length() == 0);
        } finally {
            MainActivity.prefs(a).edit().remove("reflection").putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-01 ("뮤직 가사 등등 블러에 안가려지지? 우측 안전영역을 조금 희생해도 됨"): on the wide split the right column
     * (lyrics, queue, song info) starts at least 16dp past where the cover's melt ends (the half, or on its side the
     * cover's mirrored edge past it), its right margin given up for that where needed.
     */
    @Test public void rightColumnClearsTheSeam() throws Exception {
        for (String q : new String[]{"w750dp-h700dp-xhdpi", "w1400dp-h876dp-xhdpi", "w1280dp-h600dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            try {
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                Player.Track t1 = LocalMusic.songs.get(0);
                seedArt(t1);
                cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
                playFirstSong(a);
                a.np.open(); idle(1000);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                assertTrue(n + ": wide", a.np.wide);
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                for (int p : new int[]{1, 2}) {
                    sp.invoke(a.np, p); idle(1500);
                    drawFrame(a); idle(300);
                    android.graphics.RectF art3 = (android.graphics.RectF) field(a.np, "art3");
                    float half = (float) field(a.np, "stageHalf");
                    float seam = (boolean) field(a.np, "landStage") ? art3.right + art3.width() * NowPlaying.LAND_BLEED_SHARE : half;
                    android.graphics.RectF pr = (android.graphics.RectF) field(a.np, "panelRect");
                    String w = n + " panel " + p + ": the right column " + pr + " past the seam " + seam;
                    // (user 12-03 13:5x, "좌측 화면 사용할때 좌우 여백 너무 큼": the column's margins are 8dp on both sides)
                    assertTrue(w, pr.left >= seam + Ui.dpf(8) - 1f);
                    assertTrue(w + ": inside the window", pr.right <= a.np.getWidth() + 0.5f && pr.width() > Ui.dpf(200));
                    shot(a, "u1_seam_clear_" + n + (p == 1 ? "_lyrics" : "_queue"));
                }
            } finally {
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    /** User 2026-12-01 ("번역 글씨 좀 키워줘 안보임"): the translation line is at least 65% of the lyric line's size, phone and split. */
    @Test public void translationLinesAreReadable() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", "w1400dp-h876dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                a.np.open(); idle(1000);
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 1); idle(1200);
                Object lv = field(a.np, "lyrics");
                float main = ((android.text.TextPaint) own(lv, "tp")).getTextSize();
                float tr = ((android.text.TextPaint) own(lv, "transTp")).getTextSize();
                assertTrue(q + ": translation " + tr + "px vs line " + main + "px", tr >= main * 0.65f - 0.5f && tr >= Ui.sp(14.5f));
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /** User 2026-12-01 ("모든 디자인요소 스퀘어클로 통일"): no pills; long elements take the collapsed bar's squircle corners, round buttons stay round. */
    @Test public void pillsBecomeSquircles() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        try {
            float h = Ui.dpf(40), w = Ui.dpf(200);
            float r = Ui.shapeR(w, h);
            assertTrue("a 200x40dp bar: corners under half its height (" + r + ")", r < h / 2f - Ui.dpf(4) && r >= h * 0.3f);
            assertEquals("a tall bar: at most 20dp", Ui.dpf(20), Ui.shapeR(Ui.dpf(400), Ui.dpf(120)), 0.5f);
            assertEquals("a round button stays round", Ui.dpf(22), Ui.shapeR(Ui.dpf(44), Ui.dpf(44)), 0.01f);
            android.graphics.drawable.GradientDrawable g = Ui.round(0xFF000000, 100);
            g.setBounds(0, 0, Math.round(w), Math.round(h));
            assertEquals("a pill background follows the rule", r, g.getCornerRadius(), 1f);
            assertEquals("a card keeps its radius", Ui.dpf(14), Ui.round(0xFF000000, 14).getCornerRadius(), 0.01f);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-01, the lyrics expand spec (and "cider 재 참조"): from the preview line the lyrics unfold as one piece.
     * On the wide window, halfway: the preview line itself is hidden and its words are the shared line on its way
     * (shareK between 0 and 1, the lyrics unfolding with it); at the end the lyrics rest (no shared line, unfold 1); back
     * to the cover the same way, the preview line shown again at the end. A tap during the change breaks nothing.
     */
    @Test public void lyricsUnfoldOutOfThePreviewLine() throws Exception {
        ActivityController<MainActivity> c = launch("w1400dp-h876dp-xhdpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song",
                    "Fourth line of the song", "Fifth line of the song"));
            playTrack(t1, 6000);
            a.np.open(); idle(1200);
            if (panel(a) != 0) centred(a);
            View line = (View) field(a.np, "nowLine");
            Object lv = field(a.np, "lyrics");
            assertTrue("the preview line shows", line.isShown() && line.getAlpha() > 0.9f);
            float side0 = (float) field(a.np, "sideK");
            String before = "open " + a.np.isOpen() + ", openP " + field(a.np, "openP") + ", side " + a.np.isSide() + ", landStage " + field(a.np, "landStage");
            line.performClick();
            before += ", sliding " + (field(a.np, "sideAnim") != null && ((android.animation.Animator) field(a.np, "sideAnim")).isRunning());
            // (the first frame of the way where the shared line is between its ends: not a fixed time, the slide's
            // speed is the layout's)
            float k = -1f, lineA = -1f, unfold = -1f;
            StringBuilder seen = new StringBuilder();
            // (Robolectric's clock runs ahead while things animate (CI: the glide already over at the first 16ms step):
            // the glide itself is set part of the way, as a frame part of the way would)
            android.animation.ValueAnimator glide = (android.animation.ValueAnimator) field(a.np, "sideAnim");
            for (float fr : new float[]{0.3f, 0.45f, 0.6f}) {
                if (k >= 0f || glide == null) break;
                glide.setCurrentPlayTime((long) (glide.getDuration() * fr));
                float sk = (float) field(a.np, "shareK");
                seen.append("set ").append(fr).append(": ").append(Math.round(sk * 100) / 100f).append('/').append(Math.round((float) field(a.np, "sideK") * 100) / 100f).append(' ');
                if (sk > 0.05f && sk < 0.95f) { k = sk; lineA = line.getAlpha(); unfold = (float) own(lv, "unfold"); }
            }
            for (int f = 0; f < 50 && k < 0f; f++) {
                idle(16);
                float sk = (float) field(a.np, "shareK");
                if (f % 5 == 0) seen.append(Math.round(sk * 100) / 100f).append('/').append(Math.round((float) field(a.np, "sideK") * 100) / 100f).append(' ');
                if (sk > 0.05f && sk < 0.95f) { k = sk; lineA = line.getAlpha(); unfold = (float) own(lv, "unfold"); }
            }
            assertTrue("on the way: the shared line between its ends (shareK/sideK every 80ms: " + seen + "; sideK before " + side0
                    + ", wide " + a.np.wide + ", lineEntry " + field(a.np, "lineEntry") + ", panel " + panel(a) + ", lyrics "
                    + ((View) lv).getWidth() + "px wide, " + (own(lv, "res") != null ? "loaded" : "not loaded") + ", "
                    + ((java.util.List<?>) own(lv, "layouts")).size() + " lines laid out; " + before + ")", k > 0f);
            assertEquals("on the way: the preview line itself hidden", 0f, lineA, 0.01f);
            assertEquals("on the way: the lyrics unfold with it", k, unfold, 0.05f);
            drawFrame(a);
            line.performClick();   // (a second tap during the change)
            idle(1200);
            assertEquals("lyrics open", 1, panel(a));
            assertTrue("at rest: no shared line", (float) field(a.np, "shareK") < 0f);
            assertEquals("at rest: the lyrics whole", 1f, (float) own(lv, "unfold"), 0.001f);
            shot(a, "u1_unfold_wide_lyrics");
            centred(a); idle(1200);
            assertEquals("back on the cover", 0, panel(a));
            assertTrue("no shared line left", (float) field(a.np, "shareK") < 0f);
            assertTrue("the preview line shows again", line.getAlpha() > 0.9f);
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /** Where stage 2's cover is centred: the window's middle, or (U1 7.1, two columns) the left half's. */
    static float stage2CoverX(MainActivity a, int W) throws Exception {
        // (on its side: the cover from the left edge of the left half, see landStage)
        if ((boolean) field(a.np, "landStage")) return artBig(a).width() / 2f;
        return (boolean) field(a.np, "twoCol") ? W / 4f : W / 2f;
    }

    /** The horizontal gravity of the big title of {@code p} (start: the tablet's, centre: the phone's). */
    static int bigTitleGravity(Page p) throws Exception {
        Field f = Page.class.getDeclaredField("bigTitle");
        f.setAccessible(true);
        android.widget.TextView t = (android.widget.TextView) f.get(p);
        return t == null ? -1 : t.getGravity() & android.view.Gravity.HORIZONTAL_GRAVITY_MASK;
    }

    /**
     * U1 6.2 (Galaxy Z Fold6 inner screen, 707x823dp): the pages beside the player's side panel are decided by their own
     * area (about 350dp): the phone UI there (phone tab bar centred in the area, phone page and header, no sidebar);
     * closing the panel brings the tablet UI back (bottom row, the sidebar if it was open). Tab S10+ on its side keeps the
     * tablet UI beside the panel.
     */
    @Test public void pagesBesideTheSidePanelFollowTheirOwnWidth() throws Exception {
        ActivityController<MainActivity> c = launch("w1000dp-h800dp-420dpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.onTab(0, false); idle(600);
            assertTrue("tablet UI with the panel closed", a.tabletUi() && a.dock.tablet);
            int tabletGravity = bigTitleGravity(a.currentPage());
            a.onMini(); idle(1200);
            assertTrue("side panel", a.np.isOpen() && a.np.isSide());
            assertTrue("the pages' area is phone-sized: phone UI", !a.tabletUi());
            drawFrame(a);
            assertBottomRowBesidePanel("1000 side", a);
            assertBuiltForPageWidth("phone page beside the panel", a.currentPage());
            int g = bigTitleGravity(a.currentPage());
            // (user 2026-12-01, "홈 글자 옮겨다니는거": beside the panel the big title stays at the left, as on the tablet)
            if (tabletGravity >= 0) assertEquals("the big title stays where it was (" + g + " vs " + tabletGravity + ")", tabletGravity, g);
            shot(a, "u1_f_phone_beside_panel_1000");
            // the phone's tabs work there
            Page home = a.currentPage();
            a.onTab(2, false); idle(600);
            assertTrue("another tab", a.currentPage() != home);
            assertTrue("still the side panel", a.np.isOpen() && a.np.isSide());
            a.onTab(0, false); idle(600);

            a.np.close(); idle(1200);
            assertTrue("closed: the tablet UI again", a.tabletUi() && a.dock.tablet);
            drawFrame(a);
            if (tabletGravity >= 0) assertEquals("the tablet page again", tabletGravity, bigTitleGravity(a.currentPage()));
            shot(a, "u1_f_tablet_after_panel_1000");
        } finally {
            c.pause().stop().destroy();
        }
        ActivityController<MainActivity> c2 = launch("w1400dp-h876dp-xhdpi");
        MainActivity b = c2.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(b);
            b.onMini(); idle(1200);
            // (user 2026-12-01, "3대7 플레이어 ... 전체화면 스타일로": the tablet's side panel takes 70%, so the pages beside it
            // (about 420dp) are phone-sized and get the phone UI, as on the Fold; closing it brings the tablet UI back)
            assertTrue("Tab S10+ on its side: the 70% panel", b.np.isSide());
            assertTrue("Tab S10+ on its side: phone pages in the 30% beside the panel", !b.tabletUi());
            // (user 2026-12-01, "태블릿 모드 하단바 크기변경하지 말고 큰채로 고정": the bottom row stays, same height)
            assertTrue("Tab S10+ on its side: the tablet bottom row stays beside the panel", b.dock.tablet);
            assertEquals("as tall as before", Ui.dpf(Dock.ROW_H), b.dock.pill.height(), 1f);
            assertBottomRowBesidePanel("Tab S10+ side", b);
            b.np.close(); idle(1200);
            assertTrue("Tab S10+ closed: the tablet UI again", b.tabletUi() && b.dock.tablet);
        } finally {
            c2.pause().stop().destroy();
        }
    }

    /**
     * U1 6.3: a black 8dp band between the pages and the player's side panel, both round-cornered cards (two looks to
     * pick from, each in the dark and the light theme). The band drags to 40, 50 or 60% where both sides keep 320dp and
     * the panel at most 560dp (all three on the Fold6 inner screen on its side), lays both sides out once on release and
     * is remembered; a window that allows one place has no handle (the Fold6 inner screen upright: 50%, Tab S10+ on its
     * side: 40%).
     */
    @Test public void splitBandAndRatioBesideThePages() throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        try {
            {
                for (String theme : new String[]{"dark", "light"}) {
                    MainActivity.prefs(app).edit().putString("theme", theme).remove("split_panel_823").commit();
                    ActivityController<MainActivity> c = launch("w823dp-h707dp-420dpi");
                    MainActivity a = c.get();
                    String n = "na_" + theme;
                    try {
                        seedArt(LocalMusic.songs.get(0));
                        playFirstSong(a);
                        a.onMini(); idle(1200);
                        assertTrue(n + ": side panel", a.np.isOpen() && a.np.isSide());
                        int W = a.root.getWidth(), band = Math.round(Ui.dpf(SplitRatio.BAND_DP));
                        int pl = playerLeft(a);
                        assertEquals(n + ": 50% of the window less the band by default", Math.round((W - Ui.dpf(SplitRatio.BAND_DP)) * 0.5f), W - pl);
                        assertTrue(n + ": the pages end at the band", rightEdgeInWindow(a.currentPage()) <= pl - band + 1);
                        View h = a.splitter;
                        assertTrue(n + ": the handle shows (to drag to the whole window)", h.isShown());
                        assertEquals(n + ": on the band", pl - band / 2f, h.getLeft() + h.getWidth() / 2f, 1.5f);
                        android.graphics.Bitmap f = windowFrame(a);
                        int[] loc = new int[2];
                        a.root.getLocationInWindow(loc);
                        int px = f.getPixel(loc[0] + pl - band / 2, loc[1] + a.root.getHeight() / 3);
                        assertTrue(n + ": the band is black (" + Integer.toHexString(px) + ")", (px & 0xFFFFFF) == 0);
                        f.recycle();
                        shot(a, "u1_f_band_" + n);
                        if (!"dark".equals(theme)) continue;

                        // (user 2026-12-03 01:08 KST, the 폴드 울트라, "이기능 없애고 폴울 가로 5대5 고정": a nearly square
                        // screen has one place, half and half; a drag towards 40% or 60% comes back to it)
                        assertTrue(n + ": nearly square", SplitRatio.nearSquareScreen());
                        assertEquals(n + ": one place", 1, SplitRatio.panelStops(W / Ui.density).length);
                        for (float want : new float[]{0.4f, 0.6f}) {
                            float now = (W - playerLeft(a)) / (float) (W - band);
                            dragSplit(h, (now - want) * (W - band) + Ui.dpf(7) * Math.signum(now - want));
                            idle(800);
                            int pl2 = playerLeft(a);
                            assertEquals(n + ": back at half after a drag towards " + want, Math.round((W - Ui.dpf(SplitRatio.BAND_DP)) * 0.5f), W - pl2, 2);
                            assertEquals(n + ": " + want + ": the handle on the band", pl2 - band / 2f, h.getLeft() + h.getWidth() / 2f, 1.5f);
                        }
                        a.np.close(); idle(900);
                        assertTrue(n + ": closed: no band, no handle", !h.isShown() && a.splitBand.bandLeft() < 0);
                        a.onMini(); idle(1200);
                        assertEquals(n + ": opened again at half", Math.round((W - Ui.dpf(SplitRatio.BAND_DP)) * 0.5f), W - playerLeft(a));
                        // the full window: no band; the handle waits at the window's left edge (user 12-03 "핸들을 쭉 왼쪽에 냅두자",
                        // and again 11:53 "확장 후에 핸들 안보임")
                        a.np.expand(); idle(1200);
                        assertTrue(n + ": full window: no band", a.splitBand.bandLeft() < 0);
                        assertTrue(n + ": full window: the handle parked at the left edge", h.isShown() && h.getLeft() + h.getWidth() / 2 <= Ui.dp(20));
                        a.np.close(); idle(900);
                    } finally {
                        c.pause().stop().destroy();
                    }
                }
            }
            MainActivity.prefs(app).edit().putString("theme", "system").commit();
            // one place only (user 2026-12-01: the tablet is pages 3 : player 7; 2026-12-02 "4:6이 적당한듯", then "3.3 6.6":
            // pages 1/3 : player 2/3 on a window 1200dp wide); the handle still shows, for the drag to the whole window
            // (user 2026-12-02, "태블릿에서 해보는데 그거 안되는데?")
            for (String[] q : new String[][]{{"w707dp-h700dp-420dpi", "0.5"}, {"w1400dp-h876dp-xhdpi", String.valueOf(2f / 3f)}}) {
                ActivityController<MainActivity> c = launch(q[0]);
                MainActivity a = c.get();
                try {
                    seedArt(LocalMusic.songs.get(0));
                    playFirstSong(a);
                    a.onMini(); idle(1200);
                    int W = a.root.getWidth();
                    assertEquals(q[0] + ": panel at " + q[1], Math.round((W - Ui.dpf(SplitRatio.BAND_DP)) * Float.parseFloat(q[1])), W - playerLeft(a));
                    assertTrue(q[0] + ": the handle shows, to drag to the whole window", a.splitter.isShown());
                    assertTrue(q[0] + ": the band", a.splitBand.bandLeft() > 0);
                    shot(a, "u1_f_band_" + q[0].substring(1, q[0].indexOf('d')));
                } finally {
                    c.pause().stop().destroy();
                }
            }
        } finally {
            MainActivity.prefs(app).edit().putString("theme", "system").commit();
        }
    }

    /**
     * U1 6.1 / 6.4 (Galaxy Z Fold6 inner screen): the music bar's cover held two seconds (user 12-03, in place of the
     * full-screen button at its right end) opens the player
     * full screen without the split; the rest of the bar still opens the split. The full window shows the line sung now
     * between the cover and the title, centred; tapping it opens the lyrics, the lit lyrics button closes them again.
     */
    @Test public void musicBarFullScreenButtonAndTheFullWindowLyricLine() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        Player.Track t1 = LocalMusic.songs.get(0);
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playTrack(t1, 6000);
            idle(800);
            drawFrame(a);
            android.graphics.RectF mini = new android.graphics.RectF(a.dock.mini);
            assertTrue("the music bar shows", mini.width() > Ui.dpf(100));
            // (user 12-03 "스플릿에서도 확장 없애", "앨범아트 2초 꾹": no full-screen button on the bar; its cover held for
            // two seconds opens full screen, and a shorter hold is a tap)
            java.lang.reflect.Method fa = Dock.class.getDeclaredMethod("miniFullA");
            fa.setAccessible(true);
            assertEquals("no full-screen button on the bar", 0f, (float) fa.invoke(a.dock), 0f);
            shot(a, "u1_f_mini_full_button");
            java.lang.reflect.Method ax = Dock.class.getDeclaredMethod("miniArtX");
            ax.setAccessible(true);
            float artX = (float) ax.invoke(a.dock) + Ui.dpf(12);
            long t0 = android.os.SystemClock.uptimeMillis();
            a.dock.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, artX, mini.centerY(), 0));
            idle(1000);
            assertTrue("held one second: nothing yet", !a.np.isOpen());
            idle((int) Dock.ART_HOLD_MS);
            a.dock.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 3100, android.view.MotionEvent.ACTION_UP, artX, mini.centerY(), 0));
            // (user 2026-12-01: by way of the split, as by hand, so it looks the same either way)
            idle(1200);
            assertTrue("full screen, by way of the split", a.np.isOpen() && !a.np.isSide() && a.np.wide);
            assertEquals("the line sung now", "Second line of the song", nowLineText(a));
            View line = (View) field(a.np, "nowLine"), title = (View) field(a.np, "title");
            // (the cover now runs down under the card, user 2026-12-02 "앨범 최대로 보여줘": the line sits over its foot,
            // just above the title)
            assertTrue("over the cover's foot, above the title (" + line.getTop() + ".." + line.getBottom() + ", title " + title.getTop()
                    + ", cover " + artBig(a) + ")", line.getBottom() <= title.getTop() && line.getTop() >= artBig(a).top
                    && line.getBottom() >= title.getTop() - Ui.dp(80));
            assertEquals("centred", a.root.getWidth() / 2f, (line.getLeft() + line.getRight()) / 2f, Ui.dpf(2));
            shot(a, "u1_f_full_now_line");
            line.performClick(); idle(900);
            assertEquals("tapping the line opens the lyrics", 1, panel(a));
            assertEquals("not beside the lyrics", null, nowLineText(a));
            centred(a);
            assertEquals("the lit lyrics button closes them", 0, panel(a));
            assertEquals("the line again", "Second line of the song", nowLineText(a));
            a.np.close(); idle(1000);

            drawFrame(a);
            mini.set(a.dock.mini);
            tap(a.dock, mini.left + mini.width() * 0.35f, mini.centerY());
            assertTrue("the rest of the bar opens the split", a.np.isOpen() && a.np.isSide());
            a.np.close(); idle(1000);
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * Tablet UI (Galaxy Z Fold6 inner screen, Galaxy Tab S10+ landscape): the music bar opens the player as a side panel on
     * the right with the pages still usable beside it; "expand" makes it the full-window player with cover and controls
     * centred; the cover shows the queue (lyrics are off here) beside them and hides it again; back to the side panel; close.
     */
    /**
     * User 2026-12-01 ("hi-res 까지 같이. 이거 그냥 전체 톤이랑 안맞아. 해당 버튼 주변에서 팝업으로 나오게"): the player's
     * … menu and the Hi-Res menu are not white bottom sheets across the window but glass cards over the button
     * that opened them. User 2026-12-02 ("팝업 색들은 왜 검정인지? 다크모드 라이트모드 설정 따라가게 하고. 추가 버튼도 왜 혼자
     * 색 다른지"): the cards follow the dark / light theme (dark glass with white text, or light glass with dark text), and
     * the + button's menu is the same card as the others.
     */
    @Test public void playerMenusArePopoversAtTheirButton() throws Exception {
        boolean savedDark = Ui.dark;
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", "w1280dp-h800dp-xhdpi"})
        for (boolean dark : new boolean[]{true, false}) {
            Ui.dark = dark;
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                Ui.dark = dark;
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                a.np.open(); idle(1000);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                int[] rl = new int[2];
                a.root.getLocationInWindow(rl);
                int seen = 0;
                for (String f : new String[]{"more", "audioBadge", "plus"}) {
                    View b = (View) field(a.np, f);
                    if (!b.isShown() || b.getWidth() == 0) { assertTrue(q + ": the … button is there", !f.equals("more")); continue; }
                    seen++;
                    b.performClick(); idle(700);
                    GlassMenu m = glassMenu(a);
                    assertNotNull(q + " " + f + ": a menu", m);
                    android.graphics.RectF card = (android.graphics.RectF) own(m, "target");
                    int[] bl = new int[2];
                    b.getLocationInWindow(bl);
                    float bx = bl[0] - rl[0] + b.getWidth() / 2f, by = bl[1] - rl[1] + b.getHeight() / 2f;
                    if (f.equals("more") || f.equals("plus")) {
                        // (user 2026-12-02, Spotify screenshot: the … menu is a bottom sheet with the song on top; then
                        // "추천대로": the + playlists too)
                        float W = a.root.getWidth(), H = a.root.getHeight();
                        assertTrue(q + ": … is a bottom sheet", (boolean) own(m, "bottom"));
                        assertTrue(q + ": the sheet reaches the window's bottom " + card, card.bottom >= H);
                        assertEquals(q + ": the sheet is full width up to 640dp " + card, Math.min(W, Ui.dpf(GlassMenu.SHEET_MAX_W_DP)), card.width(), 2f);
                        assertEquals(q + ": centred " + card, W / 2f, card.centerX(), 2f);
                        assertTrue(q + ": room left above the sheet " + card, card.top >= Ui.statusInset + Ui.dpf(GlassMenu.SHEET_TOP_GAP_DP) - Ui.dpf(GlassMenu.SHEET_RADIUS_DP) - 1);
                        assertNotNull(q + ": the song on top of the sheet", findText(m, Player.track.name));
                    } else {
                        assertTrue(q + " " + f + ": over its button " + card + " / " + bx + "," + by, card.contains(bx, by));
                        assertTrue(q + " " + f + ": not across the window " + card, card.width() <= Ui.dpf(341));
                    }
                    double tintLum = android.graphics.Color.luminance(GlassMenu.popTint() | 0xFF000000);
                    assertTrue(q + " " + f + " dark=" + dark + ": glass in the theme (" + tintLum + ")", dark ? tintLum < 0.1f : tintLum > 0.85f);
                    assertTrue(q + " " + f + ": the dark tint as given, not the theme's frost", (boolean) own(own(m, "glass"), "rawTint"));
                    assertTrue(q + " " + f + ": dense enough for white text", android.graphics.Color.alpha(GlassMenu.popTint()) >= 0xD0);
                    TextView first = null;
                    ViewGroup list = (ViewGroup) own(m, "list");
                    for (int i = 0; i < list.getChildCount() && first == null; i++) {
                        View r = list.getChildAt(i);
                        if (r instanceof ViewGroup) for (int k = 0; k < ((ViewGroup) r).getChildCount(); k++)
                            if (((ViewGroup) r).getChildAt(k) instanceof TextView) { first = (TextView) ((ViewGroup) r).getChildAt(k); break; }
                    }
                    assertNotNull(f + ": rows", first);
                    double textLum = android.graphics.Color.luminance(first.getCurrentTextColor() | 0xFF000000);
                    assertTrue(q + " " + f + " dark=" + dark + ": text in the theme (" + textLum + ")", dark ? textLum > 0.9 : textLum < 0.05);
                    shot(a, "player_popover_" + f + "_" + q.substring(0, q.indexOf('-')) + (dark ? "_dark" : "_light"));
                    m.dismiss(); idle(600);
                }
                assertTrue(q + ": a menu was checked", seen > 0);
            } finally {
                c.pause().stop().destroy();
                Ui.dark = savedDark;
            }
        }
    }

    /**
     * User 2026-12-02 ("팝업 메뉴들 정렬에 관해서 안드로이드 공식 가이드라인대로. 위치, 높이 제한, 스크롤"): every menu is placed
     * the way Android places an overflow menu. It opens down from its button when it fits and up from it when it does not,
     * lines its start or end up with the button, stays inside the safe area with Material's margins, never fills the whole
     * window (one row stays free to tap outside), and scrolls rows that do not fit.
     */
    @Test public void menusFollowAndroidPlacement() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", "w852dp-h393dp-xxhdpi", "w1280dp-h800dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                idle(600);
                float W = a.root.getWidth(), H = a.root.getHeight();
                float edgeH = Ui.dpf(W >= Ui.dpf(600) ? GlassMenu.EDGE_H_WIDE_DP : GlassMenu.EDGE_H_DP);
                float minY = Ui.statusInset + Ui.dpf(GlassMenu.EDGE_V_DP);
                float maxY = H - Math.max(Ui.navInset, Ui.gestureInset) - Ui.dpf(GlassMenu.EDGE_V_DP);
                java.util.List<GlassMenu.Entry> few = new java.util.ArrayList<>();
                for (int i = 0; i < 3; i++) few.add(new GlassMenu.Entry("Item " + i, 0, false, null));
                java.util.List<GlassMenu.Entry> many = new java.util.ArrayList<>();
                for (int i = 0; i < 40; i++) many.add(new GlassMenu.Entry("Row " + i, 0, false, null));

                // a button at the top start: down from it, its top and start edge on the button's
                android.graphics.RectF tl = new android.graphics.RectF(Ui.dpf(24), minY + Ui.dpf(8), Ui.dpf(72), minY + Ui.dpf(56));
                GlassMenu m = GlassMenu.show(a, tl, few); idle(700);
                android.graphics.RectF card = (android.graphics.RectF) own(m, "target");
                assertTrue(q + ": opens down from a top button", (boolean) own(m, "openDown"));
                assertEquals(q + ": top on the button's top " + card, tl.top, card.top, 1f);
                assertEquals(q + ": start on the button's start " + card, tl.left, card.left, 1f);
                m.dismiss(); idle(600);

                // a button at the bottom end: up from it, its bottom and end edge on the button's
                android.graphics.RectF br = new android.graphics.RectF(W - Ui.dpf(72), maxY - Ui.dpf(56), W - Ui.dpf(24), maxY - Ui.dpf(8));
                m = GlassMenu.show(a, br, few); idle(700);
                card = (android.graphics.RectF) own(m, "target");
                assertFalse(q + ": opens up from a bottom button", (boolean) own(m, "openDown"));
                assertEquals(q + ": bottom on the button's bottom " + card, br.bottom, card.bottom, 1f);
                assertEquals(q + ": end on the button's end " + card, br.right, card.right, 1f);
                m.dismiss(); idle(600);

                // a long menu from the middle: inside the safe area, one row free, and its rows scroll
                for (boolean sheet : new boolean[]{false, true}) {
                    android.graphics.RectF mid = new android.graphics.RectF(W / 2f - Ui.dpf(60), H / 2f - Ui.dpf(20), W / 2f - Ui.dpf(12), H / 2f + Ui.dpf(20));
                    m = sheet ? GlassMenu.sheet(a, mid, "Heading", many) : GlassMenu.show(a, mid, many);
                    idle(800);
                    card = (android.graphics.RectF) own(m, "target");
                    String n = q + (sheet ? " popover" : " menu") + " " + card;
                    assertTrue(n + ": inside the safe area", card.top >= minY - 1 && card.bottom <= maxY + 1);
                    assertTrue(n + ": inside the side margins", card.left >= edgeH - 1 && card.right <= W - edgeH + 1);
                    assertTrue(n + ": one row stays free", card.height() <= (maxY - minY) - Ui.dpf(GlassMenu.ROW_DP) + 1);
                    android.widget.ScrollView sv = (android.widget.ScrollView) own(m, "scroll");
                    assertTrue(n + ": the rows scroll", sv.canScrollVertically(1));
                    assertFalse(n + ": its scroll bar stays on", sv.isScrollbarFadingEnabled());
                    if (sheet) {
                        ViewGroup cardView = (ViewGroup) own(m, "card");
                        assertTrue(n + ": the heading is outside the scrolling rows", cardView.getChildAt(0) instanceof TextView);
                    }
                    sv.setSmoothScrollingEnabled(false);  // (no frames are drawn here to run a smooth scroll)
                    sv.fullScroll(View.FOCUS_DOWN); idle(400);
                    assertFalse(n + ": scrolled to the end", sv.canScrollVertically(1));
                    if (q.startsWith("w393")) shot(a, "menu_long_" + (sheet ? "popover" : "menu"));
                    m.dismiss(); idle(700);
                }
                // the short menu does not scroll and its bar fades like any other
                m = GlassMenu.show(a, tl, few); idle(700);
                android.widget.ScrollView sv = (android.widget.ScrollView) own(m, "scroll");
                assertFalse(q + ": a short menu does not scroll", sv.canScrollVertically(1) || sv.canScrollVertically(-1));
                m.dismiss(); idle(600);
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * User 2026-12-01 ("가사도 오른쪽에 내지 말라고", "가사 미리보기에서 확장되는 애니메이션!", the Cider recording): in the full
     * window lyrics open in place, not in a right pane: the cover becomes a thumbnail on the card's title row, the card
     * stays where it was, and the lyrics fill the room above it (the cover's half in two columns).
     */
    @Test public void fullWindowLyricsOpenInPlace() throws Exception {
        // (the split came back the same evening: the in-place way is off, see infoStage* for the split)
        org.junit.Assume.assumeTrue("in-place lyrics are off in the full window since 2026-12-01 evening", NowPlaying.WIDE_INLINE);
        for (String q : new String[]{"w707dp-h700dp-420dpi", "w1280dp-h800dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                a.np.open(); idle(1000);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                assertTrue(q + ": full window", a.np.wide && !a.np.isSide());
                View card = (View) field(a.np, "infoCard");
                android.graphics.RectF card0 = boxOf(card);
                android.graphics.RectF cover0 = new android.graphics.RectF((android.graphics.RectF) field(a.np, "artBig"));
                a.np.openPanel(1); idle(1200);
                assertEquals(q + ": lyrics", 1, panel(a));
                assertEquals(q + ": no right pane (no stage 3)", 0f, (float) field(a.np, "sideK"), 0.001f);
                android.graphics.RectF card1 = boxOf(card);
                assertEquals(q + ": the card stays", card0.top, card1.top, Ui.dpf(2));
                assertEquals(q + ": the card stays", card0.left, card1.left, Ui.dpf(2));
                android.graphics.RectF thumb = (android.graphics.RectF) field(a.np, "artBig");
                assertTrue(q + ": the cover shrank into a thumbnail " + thumb, thumb.width() <= Ui.dpf(56) && thumb.width() < cover0.width() / 3f);
                assertTrue(q + ": the thumbnail on the card " + thumb + " / " + card1, card1.contains(thumb.centerX(), thumb.centerY()));
                View title = (View) field(a.np, "title");
                assertTrue(q + ": the title beside the thumbnail", title.getLeft() + title.getTranslationX() >= thumb.right);
                View host = (View) field(a.np, "panelHost");
                android.graphics.RectF hb = boxOf(host);
                assertTrue(q + ": lyrics shown", host.getVisibility() == View.VISIBLE && host.getAlpha() > 0.99f);
                assertTrue(q + ": lyrics above the card or beside it " + hb + " / " + card1, hb.bottom <= card1.top + 1 || hb.right <= card1.left + 1);
                int W = a.np.getWidth();
                if (!(boolean) field(a.np, "twoCol")) assertEquals(q + ": lyrics centred", W / 2f, hb.centerX(), Ui.dpf(2));
                shot(a, "u1_inline_lyrics_" + q.substring(0, q.indexOf('-')));
                a.onBackPressed(); idle(1200);
                assertEquals(q + ": back to the cover", 0, panel(a));
                android.graphics.RectF cover2 = (android.graphics.RectF) field(a.np, "artBig");
                assertEquals(q + ": the cover back at its size", cover0.width(), cover2.width(), Ui.dpf(2));
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * User 2026-12-01 ("전체화면 곡정보 스크롤", later "플레이어 스크롤"): on the full-window player a swipe up scrolls the
     * player up and the song info cards follow under it; back scrolls back.
     */
    @Test public void fullWindowSwipeUpShowsTheSongInfo() throws Exception {
        ActivityController<MainActivity> c = launch("w1280dp-h800dp-xhdpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.np.open(); idle(1000);
            if (a.np.isSide()) { a.np.expand(); idle(1200); }
            assertTrue("full window", a.np.wide && !a.np.isSide());
            assertEquals("stage 2", 0, panel(a));
            int W = a.np.getWidth(), H = a.np.getHeight();
            // (user 2026-12-01, "곡 정보 스크롤 반응 너무 민감함 플러스 버그": a short nudge opens nothing, and nothing is
            // drawn over the player)
            drag(a, W * 0.25f, H * 0.85f, W * 0.25f, H * 0.85f - Ui.dpf(40), 200);
            idle(800);
            assertTrue("a nudge: no song info", !a.np.wideInfoUp());
            assertEquals("a nudge: no pane", 0, panel(a));
            assertEquals("a nudge: the player in place", 0f, ((View) field(a.np, "content")).getTranslationY(), 0.5f);
            drag(a, W * 0.25f, H * 0.85f, W * 0.25f, H * 0.35f, 200);
            idle(800);
            assertTrue("song info up", a.np.wideInfoUp());
            View info = (View) field(a.np, "wideInfo");
            assertEquals("shown", View.VISIBLE, info.getVisibility());
            // (user 2026-12-01 evening, "곡 정보는 스플릿뷰로 보게 전체화면 말고": the song info is the right pane of the
            // split, the cover and the card staying on the left; before, the player scrolled away under it)
            assertEquals("the song info pane", NowPlaying.PANEL_INFO, panel(a));
            int[] il = new int[2], nl = new int[2];
            info.getLocationInWindow(il); a.np.getLocationInWindow(nl);
            android.graphics.RectF ib = new android.graphics.RectF(il[0] - nl[0], il[1] - nl[1], il[0] - nl[0] + info.getWidth(), il[1] - nl[1] + info.getHeight());
            float half = (float) field(a.np, "stageHalf");
            assertTrue("laid out: " + ib, ib.width() > W / 4f && ib.height() > H * 0.6f);
            assertTrue("in the right half, under the status bar: " + ib + " / " + half, ib.left >= half - 1 && ib.right <= W + 1
                    && ib.top >= Ui.statusInset - 1 && ib.bottom <= H + 1);
            View content = (View) field(a.np, "content");
            assertEquals("the player stays in place", 0f, content.getTranslationY(), 0.5f);
            assertEquals("the cover and the card on the left: stage 3", 1f, (float) field(a.np, "sideK"), 0.01f);
            shot(a, "u1_two_col_song_info");
            a.onBackPressed(); idle(800);
            assertTrue("back lowers it", !a.np.wideInfoUp());
            assertTrue("the player stays", a.np.isOpen());
            // (user 2026-12-01, "곡 정보 축소된 패널 전체화면에서 보이기": the side panel's strip at the foot, clear of the
            // output chip; a tap on it opens the song info pane)
            idle(300);
            drawFrame(a); idle(300);
            View strip = (View) field(a.np, "wideStrip");
            assertEquals("strip shown", View.VISIBLE, strip.getVisibility());
            android.graphics.RectF sr = boxOf(strip);
            // (user 12-03 picked B: the preview, card and strip are one block centred in the right half, so the strip sits
            // under the card in the lower half rather than at the window's foot)
            assertTrue("strip under the card, in the lower half: " + sr, sr.width() > W / 3f && sr.bottom <= H && sr.top > H * 0.5f);
            // (user 2026-12-01: the strip as wide as the card, where the output chip was; the output (Connect) and the
            // queue are in it, so no chip and no queue button; ♡ · … and the volume in the card)
            assertTrue("no output chip", ((View) field(a.np, "chip")).getVisibility() != View.VISIBLE);
            assertTrue("no queue button", ((View) field(a.np, "queueBtn")).getVisibility() != View.VISIBLE);
            View out = (View) field(a.np, "outBtn");
            assertEquals("the output on the strip", View.VISIBLE, out.getVisibility());
            assertTrue("the output inside the strip " + boxOf(out) + " / " + sr, sr.contains(boxOf(out).centerX(), boxOf(out).centerY()));
            View card = (View) field(a.np, "infoCard");
            android.graphics.RectF cr = boxOf(card);
            if ((boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap")) {
                assertSideWholeCardRight("full window", a);
            } else {
                assertTrue("strip under the card", sr.top >= cr.bottom);
                assertTrue("strip within the card's width, not the window's " + sr + " / " + cr, sr.left >= cr.left - 1 && sr.right <= cr.right + 1);
            }
            // (user 2026-12-02, Spotify's layout: one + (like and add) where ⋮ was, ⋮ at the top, shuffle / repeat at the transport's ends; ♡ gone)
            for (String f : new String[]{"plus"}) {
                android.graphics.RectF fr = boxOf((View) field(a.np, f));
                assertTrue(f + " in the card " + fr + " / " + cr, cr.contains(fr.centerX(), fr.centerY()));
            }
            // (user 2026-12-01, "볼륨은 일괄 선택사항으로 바꿔": the volume bar is an option, off by default)
            assertTrue("no volume bar by default", !((View) field(a.np, "vol")).isShown());
            // (user 2026-12-01, "두줄 쓰지 말고 각각 쓰되 모자라면 뭐 하나 접는 식으로": one row, the playlist's title at the
            // left, the output's name at the right by its icon; no "Playing from" label)
            assertTrue("no label on the full window's strip", ((View) field(a.np, "fromLabel")).getVisibility() == View.GONE);
            android.graphics.RectF fn = boxOf((View) field(a.np, "fromName"));
            View on = (View) field(a.np, "outName");
            float rightEnd = boxOf(out).left;
            if (on.getVisibility() == View.VISIBLE && ((TextView) on).length() > 0 && on.getAlpha() > 0.5f && on.getWidth() > 0) {
                android.graphics.RectF ob = boxOf(on);
                assertEquals("the output's name on the title's row", fn.centerY(), ob.centerY(), Ui.dpf(3));
                // (user 2026-12-02, "버즈 아이콘을 조금 오른쪽으로": the name may run into the icon box's empty padding, never
                // onto its 24dp glyph)
                float glyphL = boxOf(out).centerX() - Ui.dpf(12);
                assertTrue("by its icon, right of the title, clear of the glyph " + ob + " / " + fn + " / glyph from " + glyphL,
                        ob.left >= fn.right && ob.right <= glyphL - Ui.dpf(1));
                assertTrue("the icon near the strip's end " + boxOf(out) + " / " + sr, sr.right - boxOf(out).right <= Ui.dpf(NowPlaying.WIDE_OUT_EDGE_DP) + 1);
                rightEnd = ob.left;
            }
            // (a free part of the strip: between the title and the output's name)
            float textR = fn.right;
            float freeX = (textR + rightEnd) / 2f;
            assertTrue("room between the title and the output", rightEnd - textR > Ui.dpf(8));
            // (user 2026-12-01, "재생띠 터치했을땐 재생중만 나오게. 곡 정보는 스크롤 업 했을때만": a tap shows what plays
            // now, the queue; a swipe up from the strip the song info)
            tap(a.np, freeX, sr.centerY());
            idle(800);
            assertEquals("a tap on the strip: what plays now", 2, panel(a));
            assertTrue("not the song info", !a.np.wideInfoUp());
            a.onBackPressed(); idle(800);
            assertEquals(0, panel(a));
            drag(a, freeX, sr.centerY(), freeX, sr.centerY() - H * 0.4f, 200);
            idle(800);
            assertTrue("a swipe up from the strip: the song info", a.np.wideInfoUp());
            a.onBackPressed(); idle(800);
        } finally { c.pause().stop().destroy(); }
    }

    /**
     * User 2026-12-02 ("모든 스플릿뷰 관련 애니메이션 재검토"): frames of every split move, for review (shots only): the
     * lyrics / queue pane opening beside the cover and closing, lyrics → queue, and on the tablet the side panel going
     * full window and back.
     */
    @Test public void splitAnimationFrames() throws Exception {
        for (String q : new String[]{"w873dp-h750dp-396dpi", "w1280dp-h800dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.startsWith("w873") ? "fold" : "tab";
            try {
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                a.np.open(); idle(1200);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                drawFrame(a); idle(300);
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 1);
                animFrames(a, "anim_" + n + "_1_lyrics_open");
                sp.invoke(a.np, 2);
                animFrames(a, "anim_" + n + "_2_to_queue");
                sp.invoke(a.np, 0);
                animFrames(a, "anim_" + n + "_3_close");
                if (n.equals("tab")) {
                    a.np.collapse();
                    animFrames(a, "anim_" + n + "_4_to_side");
                    a.np.expand();
                    animFrames(a, "anim_" + n + "_5_to_full");
                }
            } finally { c.pause().stop().destroy(); }
        }
    }

    private static void animFrames(MainActivity a, String name) throws Exception {
        for (int i = 0; i < 8; i++) {
            idle(64);
            drawFrame(a);
            shot(a, name + "_" + i);
        }
        idle(800);
    }

    @Test public void threeStagePlayerOnTabletWindows() throws Exception {
        for (String[] size : new String[][]{{"w707dp-h700dp-420dpi", "707"}, {"w1280dp-h800dp-xhdpi", "1280"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            try {
                // (user 2026-12-01: the tablet UI only from 840dp wide (Expanded); the unfolded Fold keeps the phone's, no sidebar)
                boolean tui = a.tabletUi();
                assertEquals(n + ": tablet UI", n.equals("1280"), tui);
                a.onTab(2, false); idle(500);
                Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
                a.push(new Pages.LocalListPage(a, album)); idle(900);
                Page list = a.currentPage();
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                int W = a.root.getWidth();
                int sideW = 0;   // (user 2026-12-01: no sidebar any more)
                boolean roomForBoth = W - sideW - NowPlaying.sideInset(W) >= Ui.dpf(360);

                // stage 1: the music bar opens the side panel
                a.onMini(); idle(1000);
                assertTrue(n + ": player open", a.np.isOpen());
                // (user 2026-12-01: the tablet's 70% panel has the full-screen layout; the fold's panel the phone's)
                // (user 12-03 16:34: the tablet's panel too has the fold's one-column layout now)
                assertTrue(n + ": as the side panel", a.np.isSide() && !a.np.wide);
                assertEquals(n + ": no pane", 0, panel(a));
                int pl = playerLeft(a);
                assertEquals(n + ": panel on the right, about half the window", W - NowPlaying.panelWidth(W), pl);
                assertTrue(n + ": panel at least 320dp (U1 6.3)", W - pl >= Ui.dp(320) - 1);
                assertTrue(n + ": page not under the panel (" + rightEdgeInWindow(list) + " <= " + pl + ")", rightEdgeInWindow(list) <= pl);
                assertBuiltForPageWidth(n + " beside the panel", list);
                assertTrue(n + ": header not under the panel", rightEdgeInWindow(a.header) <= pl);
                assertTrue(n + ": music bar hidden", a.dock.miniHidden);
                assertTrue(n + ": header and tabs stay", a.header.getVisibility() == View.VISIBLE && a.dock.getVisibility() == View.VISIBLE && a.dock.getAlpha() > 0.99f);
                assertEquals(n + ": cover centred in the panel (in its left half in two columns)",
                        pl + (W - pl) * ((boolean) field(a.np, "twoCol") ? 0.25f : 0.5f), artBig(a).centerX(), Ui.dpf(4));
                View expand = (View) field(a.np, "expandBtn");
                // (user 12-03 "스플릿에서도 확장 없애": no expand button; the handle or the bar's cover held goes full screen)
                assertTrue(n + ": no expand button", expand.getVisibility() != View.VISIBLE);
                if (tui && roomForBoth) {
                    assertTrue(n + ": page from the window's left (no sidebar)", leftEdgeInWindow(list) >= sideW);
                } else {
                    // (round 2, user item E: the tabs are in the bottom row, which fits the area beside the panel)
                    assertBottomRowBesidePanel(n, a);
                }
                // the page beside the panel takes touches and scrolls
                int before = list.scroll.getScrollY();
                dragUp(a, (leftEdgeInWindow(list) + pl) / 2f);
                assertTrue(n + ": page scrolls beside the panel (" + before + " -> " + list.scroll.getScrollY() + ")", list.scroll.getScrollY() > before);
                assertTrue(n + ": still open", a.np.isOpen() && a.np.isSide());
                shot(a, "m3_stage_1_side_" + n);

                // stage 2: full window, centred
                a.np.expand(); idle(1000);
                assertTrue(n + ": full window", !a.np.isSide() && a.np.wide && a.np.isOpen());
                assertEquals(n + ": controls fill the window", 0, playerLeft(a));
                assertEquals(n + ": cover centred in the window (U1 7.1: in the left half in two columns)", stage2CoverX(a, W), artBig(a).centerX(), Ui.dpf(4));
                assertNoPlayerInset(n + " full", a);
                assertTrue(n + ": header and tabs hidden under the full player", a.dock.getVisibility() != View.VISIBLE);
                // (user 12-03 "전체화면에서 버튼으로 나가지 말고 핸들을 쭉 왼쪽에 냅두자": no "back to the split" button; the
                // split handle waits at the window's left edge; 11:53 "확장 후에 핸들 안보임")
                View modeSide = (View) field(a.np, "modeSide");
                assertTrue(n + ": no 'back to the split' button", !modeSide.isShown());
                assertTrue(n + ": the handle parked at the left edge", a.splitter.isShown()
                        && a.splitter.getLeft() + a.splitter.getWidth() / 2 <= Ui.dp(20));
                assertTrue(n + ": the other layout buttons are gone", !hasField(a.np, "modeFull") && !hasField(a.np, "modeInfo"));
                assertTrue(n + ": expand button gone", expand.getVisibility() != View.VISIBLE);
                View title = (View) field(a.np, "title");
                if ((boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap")) {
                    assertSideWholeCardRight(n, a);
                } else if ((boolean) field(a.np, "twoCol")) {
                    // (U1 7.1: the title once, in the right half's column, beside the cover)
                    // (user 2026-12-01, "3:7 언밸런스": the title starts at the column's left edge, over the bar)
                    float colL = (float) field(a.np, "col2X") - (float) field(a.np, "seekW2") / 2f;
                    // (user 2026-12-01, option 1 "플래토 안 튀어나오게": on its side (landStage) the column is centred between the
                    // cover's melt and the window's edge, equal margins; else in the right half)
                    float wantX = W * 0.75f;
                    boolean overMelt = false;
                    if ((boolean) field(a.np, "landStage")) {
                        android.graphics.RectF a3 = (android.graphics.RectF) field(a.np, "art3");
                        wantX = (a3.right + a3.width() * NowPlaying.LAND_BLEED_SHARE + W) / 2f;
                        // (user 2026-12-02, option B "칸이 넓으면 칸에 맞춰 넓히기": a card in a column wider than the cover-based
                        // card fills the column between its margins)
                        float colW = W - Ui.dpf(NowPlaying.LAND_COL_MARGIN_DP) - (a3.right + a3.width() * NowPlaying.LAND_BLEED_SHARE + Ui.dpf(NowPlaying.LAND_COL_MARGIN_DP));
                        float cw = (float) field(a.np, "cardW");
                        if (colW > cw)
                            assertEquals(n + ": the card fills its wider column", Math.max(Ui.dpf(160), colW), (float) field(a.np, "seekW2") + Ui.dpf(48), Ui.dpf(2));
                        else {
                            // (user 2026-12-02, Fold on its side, "우측으로 보낼때 플래토 크기. 이거 왜 작아져": a narrower column
                            // keeps the cover-based width, on the column's right margin, reaching over the melt)
                            float m = Ui.dpf(NowPlaying.LAND_COL_MARGIN_DP), want = Math.min(W - 2f * m, Math.max(Ui.dpf(160), cw));
                            assertEquals(n + ": the card keeps the cover's width in a narrower column", want, (float) field(a.np, "seekW2") + Ui.dpf(48), Ui.dpf(2));
                            wantX = W - m - want / 2f;
                            overMelt = want > colW + Ui.dpf(1);
                        }
                    }
                    assertEquals(n + ": the right column centred in the right half", wantX, (float) field(a.np, "col2X"), Ui.dpf(2));
                    assertEquals(n + ": title at the right column's left edge", colL, title.getLeft(), Ui.dpf(2));
                    if (!overMelt) assertTrue(n + ": title beside the cover", title.getLeft() >= artBig(a).right);
                    assertTrue(n + ": the card's title not shown too", !shown(a, "infoTitle"));
                } else {
                    // (user 2026-12-01, plateau: the card is the same everywhere, the title at its column's left edge)
                    float colL = (float) field(a.np, "col2X") - (float) field(a.np, "seekW2") / 2f;
                    assertEquals(n + ": the column centred under the cover", W / 2f, (float) field(a.np, "col2X"), Ui.dpf(2));
                    assertEquals(n + ": title at the column's left edge", colL, title.getLeft(), Ui.dpf(2));
                    // (user 2026-12-02 "앨범 최대로 보여줘": the cover runs on down under the card; the title is over its
                    // lower part, never over its top half)
                    assertTrue(n + ": title over the cover's foot (" + title.getTop() + ", cover " + artBig(a) + ")",
                            title.getTop() >= artBig(a).centerY());
                }
                assertPlaybackControls(n + " stage 2", a);
                shot(a, "m3_stage_2_full_" + n);

                // stage 3: the cover shows the queue (lyrics are off) on the right, the cover moves to the left half
                tapCover(a);
                assertEquals(n + ": queue shown", 2, panel(a));
                assertPanelShown(n + " info", a);
                inlineInsteadOfStage3(n, a);
                if (stageCard(a)) assertStageCard(n, a);
                // (the "fill the left column" mirror: a landscape half is wider than the window is tall, so the whole
                // cover is centred in it with the blurred cover beside it)
                // (user 2026-12-02, "가로 앨범 4:6": the cover's column is stageHalf wide)
                float colS = (float) field(a.np, "stageHalf");
                if (!stageCard(a)) assertTrue(n + ": cover fills the left column, or is centred in it " + artBig(a),
                        (artBig(a).left <= 1 && Math.abs(artBig(a).right - colS) <= 2)
                                || (Math.abs(artBig(a).centerX() - colS / 2f) <= 2 && artBig(a).right <= colS + 2));
                View queuePane = (View) field(a.np, "panelHost");
                assertTrue(n + ": queue in the right column", leftEdgeInWindow(queuePane) >= colS);
                assertTrue(n + ": the queue button lit", ((View) field(a.np, "queueBtn")).getBackground() != null);
                View card = (View) field(a.np, "infoCard");
                if ((boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap")) {
                    // (user 2026-12-02 22:28 KST: with a pane open on its side the card is the folded one under the cover)
                    assertSidePaneCardLeft(n, a);
                } else {
                    // (user 2026-12-02, "블러도 포함시키고": on its side the card spans the cover's melt past the half)
                    float melt3 = meltW(a.np, artBig(a));
                    assertTrue(n + ": info card shown in the left half", card.isShown() && card.getAlpha() > 0.99f && card.getRight() <= colS + melt3);
                    assertPlaybackControls(n + " stage 3", a);
                    View play = (View) field(a.np, "play");
                    assertTrue(n + ": transport in the card", play.getLeft() >= card.getLeft() && play.getRight() <= card.getRight()
                            && play.getTop() >= card.getTop() && play.getBottom() <= card.getBottom());
                }
                shot(a, "m3_stage_3_info_" + n);
                // (U1 6.5: the card always holds the controls; in stage 3 the cover goes back to the full window)
                tapCover(a);
                assertEquals(n + ": pane closed again", 0, panel(a));
                assertEquals(n + ": cover centred again", stage2CoverX(a, W), artBig(a).centerX(), Ui.dpf(4));
                // (U1 6.4: the lit lyrics / queue button opens and closes the pane)
                showPane(a);
                assertEquals(n + ": the queue button shows the queue", 2, panel(a));
                centred(a);
                assertEquals(n + ": pressed again it hides it", 0, panel(a));

                // back to the side panel, then close
                a.np.collapse(); idle(1000);
                assertTrue(n + ": side panel again", a.np.isSide() && a.np.isOpen());
                assertTrue(n + ": page beside it again", rightEdgeInWindow(list) <= playerLeft(a));
                assertBuiltForPageWidth(n + " beside the panel again", list);
                a.np.close(); idle(900);
                assertTrue(n + ": closed", a.np.getVisibility() != View.VISIBLE);
                assertTrue(n + ": music bar back", !a.dock.miniHidden);
                assertNoPlayerInset(n + " closed", a);
                assertBuiltForPageWidth(n + " closed", list);
                // (round 2, user item E: the bottom row, with the music bar again; user 2026-12-01: on the phone's bar too, beside the tabs)
                drawFrame(a);
                assertTrue(n + ": bottom row with the music bar shown again (" + a.dock.mini + ")", !a.dock.miniHidden
                        && a.dock.mini.width() > Ui.dpf(200) && Math.abs(a.dock.mini.centerY() - a.dock.pill.centerY()) <= Ui.dpf(1));
            } finally {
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
            // (user 2026-12-01: unfolded from the cover screen's player, the player stays whole on the big screen; the
            // split is a tap away)
            assertTrue("unfolded again: the whole window", a.np.isOpen() && !a.np.isSide() && a.np.wide);
            a.np.collapse(); idle(1000);
            assertTrue("unfolded again: the side panel again", a.np.isOpen() && a.np.isSide());
            assertTrue("unfolded again: page beside it", rightEdgeInWindow(a.currentPage()) <= playerLeft(a));
            assertTrue("unfolded again: tabs shown beside it", a.dock.getVisibility() == View.VISIBLE);

            // side panel with the queue inside it (round 2: the side panel's strip opens the queue; queueBtn is not shown there)
            ((View) field(a.np, "fromName")).performClick(); idle(900);
            assertEquals("queue in the side panel", 2, panel(a));
            assertPanelShown("side panel", a);
            resize(c, FOLDED_SIZE);
            assertEquals("folded: queue kept", 2, panel(a));
            assertPanelShown("folded", a);
            resize(c, UNFOLDED_SIZE);
            // (user 2026-12-01: unfolded from the cover screen's player, the whole window first; the split is a tap away)
            assertTrue("unfolded: the whole window with the queue", a.np.isOpen() && !a.np.isSide() && a.np.wide && panel(a) == 2);
            a.np.collapse(); idle(1000);
            assertTrue("unfolded: side panel with the queue", a.np.isSide() && panel(a) == 2);
            assertPanelShown("unfolded side", a);

            // full window with the queue (stage 3) ↔ folded
            a.np.expand(); idle(1000);
            assertTrue("stage 3", a.np.wide && panel(a) == 2);
            assertTrue("stage 3: the card holds the controls (U1 6.5)", ((View) field(a.np, "play")).isShown());
            assertPanelShown("stage 3", a);
            resize(c, FOLDED_SIZE);
            assertEquals("folded: queue kept", 2, panel(a));
            assertPanelShown("folded from stage 3", a);
            resize(c, UNFOLDED_SIZE);
            assertTrue("unfolded: stage 3 again", !a.np.isSide() && a.np.wide && panel(a) == 2);
            assertPanelShown("stage 3 again", a);

            // centred full window (stage 2) ↔ folded
            centred(a);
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


    // ---------------------------------------------------------------- M3 step 7 findings (problems from the original Prism)

    /** Draws one frame of the window (Robolectric draws only on request; the dock places its selection while drawing). */
    private static void drawFrame(MainActivity a) {
        View d = a.getWindow().getDecorView();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(d.getWidth(), d.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        d.draw(new android.graphics.Canvas(b));
        b.recycle();
    }

    /** The dock's selection capsule / lens sits on tab {@code i}. */
    private static void assertHighlightOn(String where, Dock d, int i) throws Exception {
        java.lang.reflect.Method sc = Dock.class.getDeclaredMethod("slotCenter", int.class);
        sc.setAccessible(true);
        float want = (float) sc.invoke(d, i), other = (float) sc.invoke(d, i == 0 ? 1 : i - 1);
        float tol = Math.abs(want - other) / 4f;
        assertEquals(where + ": dock thinks tab " + i + " is selected", i, d.selected);
        assertEquals(where + ": highlight on tab " + i + " (slot at " + want + ", lens at " + d.lens.centerX() + ")", want, d.lens.centerX(), tol);
    }

    /**
     * After scrolling down a page the phone dock folds up. A tab changed from code meanwhile (here the way the app does it,
     * {@code onTab}) must be the highlighted one when the dock unfolds again; also a selection changed while the dock stays
     * folded, once it unfolds. The tablet dock does not fold: the highlight follows there as well.
     */
    @Test public void tabHighlightFollowsTheTabWhileTheDockIsFolded() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", FOLDED, "w1280dp-h800dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            Dock d = a.dock;
            try {
                playFirstSong(a);
                idle(600);
                drawFrame(a);
                assertHighlightOn(q + " start", d, 0);
                boolean phone = !d.tablet;

                // the page scrolls down: the dock folds (phone), then the tab changes from code
                d.setCollapsed(true); idle(700);
                // (user 2026-12-02: the phone's bar folds while scrolling, as the original Prism's; tablets never do)
                assertEquals(q + ": only the phone's bar folds", phone, d.isCollapsed());
                a.onTab(2, false); idle(900);
                drawFrame(a);
                assertTrue(q + ": unfolded again by the tab change", !d.isCollapsed());
                assertHighlightOn(q + " after onTab while folded", d, 2);
                shot(a, "fix_tab_highlight_" + q.substring(0, q.indexOf('-', q.indexOf('-') + 1)));

                // a selection changed while the dock stays folded shows once it unfolds
                d.setCollapsed(true); idle(700);
                d.select(1, true); idle(700);
                drawFrame(a);
                d.setCollapsed(false); idle(700);
                drawFrame(a);
                assertHighlightOn(q + " unfolded after select while folded", d, 1);
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * The lyrics pane's single message ("Online lyrics are turned off in Settings" here, also "Loading…" / "No lyrics")
     * is drawn whole inside the pane: it wraps instead of running off its right edge.
     */
    private static void assertLyricsNoticeFits(String where, MainActivity a) throws Exception {
        View lv = (View) field(a.np, "lyrics");
        assertTrue(where + ": lyrics pane shown", lv.isShown() && lv.getWidth() > 0 && lv.getHeight() > 0);
        int w = lv.getWidth(), h = lv.getHeight();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        lv.draw(new android.graphics.Canvas(b));
        int maxX = -1, maxY = -1;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) if ((row[x] >>> 24) > 40) { maxX = Math.max(maxX, x); maxY = y; }
        }
        b.recycle();
        assertTrue(where + ": notice drawn", maxX >= 0);
        // (user 2026-12-01, round 2: the large lyrics of a wide player run across the pane with an 8dp margin instead of
        // 28dp; the notice keeps its own margin of 20dp on the phone player, the pane's 8dp margin there)
        Field padF = lv.getClass().getDeclaredField("pad");
        padF.setAccessible(true);
        int pad = padF.getInt(lv);
        boolean big = pad < Ui.dp(28);
        int margin = big ? pad : Ui.dp(20);
        assertTrue(where + ": notice ends inside the pane with its margin (ink up to x=" + maxX + ", pane " + w + "px, margin " + margin + "px)", maxX < w - margin);
        android.text.TextPaint tp = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Ui.heavy);
        tp.setTextSize(Ui.sp(18));
        // (it starts at the pane's margin: a sentence that cannot end that margin before the right edge on one line needs a second one)
        if (tp.measureText(a.getString(R.string.lyrics_off)) > w - pad - margin) {
            // (measured from the top of where the lyrics are shown: the full-bleed pane starts higher, under the grabber)
            float vt = lyricsViewportTop(a);
            assertTrue(where + ": too long for one line here: continues on the next line (ink down to y=" + maxY + ", shown from " + vt + ")", maxY - vt > Ui.dp(52));
        }
    }

    /**
     * Wide full-window player with lyrics (stage 3), the side panel and the phone player: with online lyrics turned off
     * the lyrics pane says so, and the whole sentence is readable.
     */
    @Test public void lyricsNoticeWrapsInsideThePane() throws Exception {
        for (String q : new String[]{"w707dp-h700dp-420dpi", "w1280dp-h800dp-xhdpi", FOLDED, "w393dp-h852dp-xxhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-', q.indexOf('-') + 1));
            try {
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                if (a.tabletUi()) {
                    // side panel with the lyrics inside it
                    a.onMini(); idle(1000);
                    assertTrue(n + ": side panel", a.np.isSide());
                    ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                    assertEquals(n + ": lyrics in the side panel", 1, panel(a));
                    assertLyricsNoticeFits(n + " side panel", a);
                    shot(a, "fix_lyrics_notice_side_" + n);
                    // full window beside the cover (stage 3)
                    a.np.expand(); idle(1000);
                    assertTrue(n + ": stage 3", a.np.wide && !a.np.isSide() && panel(a) == 1);
                    assertLyricsNoticeFits(n + " stage 3", a);
                    shot(a, "fix_lyrics_notice_stage3_" + n);
                } else {
                    a.np.openPanel(1); idle(1200);
                    assertEquals(n + ": lyrics", 1, panel(a));
                    assertLyricsNoticeFits(n + " phone", a);
                    shot(a, "fix_lyrics_notice_phone_" + n);
                }
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * User 2026-12-02 22:28 KST ("가로화면 플래토 동작이 반대라니까? 가사 확장되면 좌측에 축소 플래토. 아닐땐 우측에 가사
     * 미리보기와 확대 플래토"): a tall window on its side (landSwap) with no pane open has the whole card in the right
     * column, the transport in it, its foot just over the strip, the strip in the right column too.
     */
    private static void assertSideWholeCardRight(String n, MainActivity a) throws Exception {
        View card = (View) field(a.np, "infoCard");
        android.graphics.RectF cb = boxOf(card), sb = boxOf((View) field(a.np, "wideStrip"));
        float halfS = (float) field(a.np, "stageHalf");
        assertTrue(n + ": the whole card in the right column " + cb + " / " + halfS, cb.centerX() > halfS);
        for (String f : new String[]{"seek", "play"}) {
            assertTrue(n + ": " + f + " shown", shown(a, f));
            android.graphics.RectF fr = boxOf((View) field(a.np, f));
            assertTrue(n + ": " + f + " in the card " + fr + " / " + cb, cb.contains(fr.centerX(), fr.centerY()));
        }
        assertTrue(n + ": the strip in the right column " + sb, sb.centerX() > halfS);
        assertTrue(n + ": the card's foot just over the strip " + cb + " / " + sb,
                cb.bottom <= sb.top + 1f && cb.bottom >= sb.top - Ui.dpf(24));
    }

    /**
     * The same rule with a pane (lyrics, queue, song info) open: the card in the cover's column. User 2026-12-03 01:35 KST
     * ("가사 띄울때. 플래토 좌측으로 옴. 축소 필요 없음"): the 폴드 울트라 and the tablet on their side keep it whole, its
     * foot on the strip's line in the right column; a phone on its side folds it (the song alone).
     */
    private static void assertSidePaneCardLeft(String n, MainActivity a) throws Exception {
        float halfS = (float) field(a.np, "stageHalf");
        if (!(boolean) field(a.np, "phoneSide")) {
            assertTrue(n + ": the card whole", (float) field(a.np, "foldAmt") < 0.01f);
            View card = (View) field(a.np, "infoCard");
            android.graphics.RectF cb = boxOf(card), sb = boxOf((View) field(a.np, "wideStrip"));
            assertTrue(n + ": the card in the cover's column " + cb, cb.centerX() < halfS);
            for (String f : new String[]{"seek", "play"}) {
                assertTrue(n + ": " + f + " shown", shown(a, f));
                android.graphics.RectF fr = boxOf((View) field(a.np, f));
                assertTrue(n + ": " + f + " in the card " + fr + " / " + cb, cb.contains(fr.centerX(), fr.centerY()));
            }
            assertTrue(n + ": the strip in the right column " + sb, sb.centerX() > halfS);
            assertEquals(n + ": the card's foot on the strip's line " + cb + " / " + sb, sb.bottom, cb.bottom, Ui.dpf(2));
            return;
        }
        assertTrue(n + ": the card folded", (float) field(a.np, "foldAmt") > 0.99f);
        // (the folded card under the cover shows the song as the card's own title, infoTitle; the big title is hidden
        // while a pane is open)
        assertTrue(n + ": the folded card's song shown", shown(a, "infoTitle"));
        assertTrue(n + ": the song in the cover's column " + boxOf((View) field(a.np, "infoTitle")), boxOf((View) field(a.np, "infoTitle")).centerX() < halfS);
        assertTrue(n + ": the song in the card", inside((View) field(a.np, "infoTitle"), (View) field(a.np, "infoCard")));
        assertTrue(n + ": the card in the cover's column " + boxOf((View) field(a.np, "infoCard")), boxOf((View) field(a.np, "infoCard")).centerX() < halfS);
        for (String f : new String[]{"play", "seek"})
            assertTrue(n + ": no " + f + " on the folded card", !shown(a, f));
    }

    /** Where a child of the player's controls is drawn (layout box plus translation), in the controls' coordinates. */
    private static android.graphics.RectF boxOf(View v) {
        return new android.graphics.RectF(v.getLeft() + v.getTranslationX(), v.getTop() + v.getTranslationY(),
                v.getRight() + v.getTranslationX(), v.getBottom() + v.getTranslationY());
    }

    /**
     * One-column player in a short, wide phone window: every control is inside the window, none covers another, and the
     * cover (or, with a pane open, lyrics / queue) sits on the left of them.
     */
    private static void assertLandscapeFits(String where, MainActivity a, boolean paneOpen) throws Exception {
        int W = a.root.getWidth(), H = a.root.getHeight();
        assertTrue(where + ": one-column player", a.np.isOpen() && !a.np.wide && !a.np.isSide());
        assertPlaybackControls(where, a);
        List<String> names = new java.util.ArrayList<>(java.util.Arrays.asList(
                "title", "artist", "seek", "elapsed", "remain", "prev", "play", "next"));
        // (the volume bar is an option, off by default)
        if (((View) field(a.np, "vol")).getVisibility() == View.VISIBLE) names.add("vol");
        // (G style: shuffle / repeat / lyrics / queue on their own)
        names.addAll(java.util.Arrays.asList("shuffleBtn", "repeatBtn", "lyricsBtn", "queueBtn"));
        // (the output chip / like / more row steps aside while a pane is open)
        if (!paneOpen) names.addAll(java.util.Arrays.asList("chip", "more"));
        List<android.graphics.RectF> boxes = new java.util.ArrayList<>();
        float controlsLeft = Float.MAX_VALUE;
        for (String f : names) {
            View v = (View) field(a.np, f);
            assertTrue(where + ": " + f + " shown", v.isShown() && v.getAlpha() > 0.99f);
            android.graphics.RectF r = boxOf(v);
            assertTrue(where + ": " + f + " inside the window " + r, r.left >= 0 && r.top >= 0 && r.right <= W && r.bottom <= H);
            for (int i = 0; i < boxes.size(); i++) {
                assertTrue(where + ": " + f + " " + r + " does not cover " + names.get(i) + " " + boxes.get(i),
                        !android.graphics.RectF.intersects(r, boxes.get(i)));
            }
            boxes.add(r);
            if (!f.equals("seek")) controlsLeft = Math.min(controlsLeft, r.left);
            else controlsLeft = Math.min(controlsLeft, r.left + Ui.dp(8));   // (the bar's touch area reaches 8dp past its line)
        }
        if (!paneOpen) {
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "artBig");
            assertTrue(where + ": cover inside the window " + art, art.left >= 0 && art.top >= 0 && art.right <= W && art.bottom <= H);
            assertTrue(where + ": cover sized to the height (" + art.height() + " of " + H + ")", art.height() >= H * 0.6f);
            assertTrue(where + ": cover left of the controls (" + art.right + " <= " + controlsLeft + ")", art.right <= controlsLeft);
        } else {
            View pane = (View) field(a.np, "panelHost");
            android.graphics.RectF r = boxOf(pane);
            assertTrue(where + ": pane inside the window " + r, r.left >= 0 && r.top >= 0 && r.right <= W && r.bottom <= H);
            assertTrue(where + ": pane left of the controls (" + r.right + " <= " + controlsLeft + ")", r.right <= controlsLeft);
            assertTrue(where + ": pane usable size " + r, r.width() >= Ui.dp(280) && r.height() >= H * 0.6f);
        }
    }

    /**
     * A phone turned on its side (Galaxy Z Fold6 cover screen, an ordinary phone). User 2026-12-01 ("커버 회전도 태블릿
     * 처럼 만들기"): the tablet's split player instead of the one-column landscape layout: the cover from the left edge
     * at the window's height, the card (title, seek bar, transport) inside the left column and the window, the strip under
     * it; lyrics and the queue open in the right column, clear of the cover's melt. (Before: cover left, controls right.)
     */
    @Test public void landscapePhonePlayerFitsTheWindow() throws Exception {
        for (String q : new String[]{"w905dp-h369dp-land-420dpi", "w852dp-h393dp-land-xxhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-', q.indexOf('-') + 1));
            try {
                assertTrue(n + ": phone UI", !a.tabletUi());
                // (user 2026-12-03 01:00 KST, "펀치홀 대응 없음": a camera cutout at the left edge, as a phone on its side has)
                Ui.cutL = Ui.dp(32);
                Player.Track t1 = LocalMusic.songs.get(0);
                seedArt(t1);
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
                playFirstSong(a);
                a.onMini(); idle(1000);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                drawFrame(a);
                assertTrue(n + ": the tablet's split player", a.np.wide && (boolean) field(a.np, "landStage"));
                int W = a.np.getWidth(), H = a.np.getHeight();
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                for (int p : new int[]{0, 1, 2}) {
                    String w = n + (p == 0 ? " preview" : p == 1 ? " lyrics" : " queue");
                    if (p > 0) { sp.invoke(a.np, p); idle(1500); }
                    drawFrame(a); idle(300);
                    assertEquals(w, p, panel(a));
                    android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                    float half = (float) field(a.np, "stageHalf");
                    // (user 2026-12-03 01:00 KST, "펀치홀 대응 없음 상단바에 이상한 블러(앨범 풀사이즈 아님)": the whole cover
                    // from the window's top, clear of the cutout, inside the window)
                    // (user 12-03, "커버 앨범아트는 왜저래" then "가로 앨범크기...": the cover clear of the status bar, as large as
                    // fits over the folded card, centred in the column clear of the cutout)
                    float sbar = Math.max(Ui.statusInset, Ui.dpf(8));
                    // (user 12-03 12:37, "걍 펀치홀 여백 없앨까?": no room kept for the cutout any more; the cover is placed the
                    // same whichever way the phone is turned)
                    // (user 12-03 12:39, "커버에선 그거 무시하고 걍 앨범크기 유지": with a pane open too)
                    // (user 12-03 11:55, an edited screenshot, and 12:23 "위아래 블러 뭐야": no pane open, the cover runs
                    // the window's full height, flush with the column's right edge)
                    assertEquals(w + ": the cover as tall as the window " + art, (float) H, art.height(), 1f);
                    // (flush with the column's right edge, or reaching past it from the window's left edge, or from the
                    // camera cutout's edge on a bar phone, where the column is narrower than the window is tall)
                    assertTrue(w + ": the cover flush with the column " + art, Math.abs(art.right - half) <= 1f || (Math.abs(art.left - Ui.cutL) <= 1f && art.right >= half));
                    assertTrue(w + ": the cover inside the window " + art, art.left >= -0.5f);
                    assertEquals(w + ": no status-bar band over the cover", 0f, (float) field(a.np, "stageWashH"), 0.5f);
                    if (p == 0) {
                        // (user 2026-12-03 01:00 KST, "플래토 동작 망가짐 / 가사 이상하게 나옴": lyrics folded, the whole card
                        // with every control in the right column, the lyric preview right above it)
                        assertSideWholeCardRight(w, a);
                        android.graphics.RectF cb0 = boxOf((View) field(a.np, "infoCard"));
                        assertTrue(w + ": the card inside the window " + cb0, cb0.top >= Ui.statusInset - 0.5f);
                        for (String f : new String[]{"prev", "next"}) assertTrue(w + ": " + f + " on the card", shown(a, f));
                        android.graphics.RectF nl = (android.graphics.RectF) field(a.np, "nowLineRect");
                        assertTrue(w + ": the preview right above the card " + nl + " / " + cb0, nl.bottom <= cb0.top + 0.5f && nl.bottom >= cb0.top - Ui.dpf(40));
                        assertTrue(w + ": the preview below the status bar " + nl, nl.top >= Ui.statusInset - 0.5f);
                        shot(a, "u1_phone_side_" + n);
                        continue;
                    }
                    for (String f : new String[]{"play", "seek", "infoCard"}) {
                        View fv = (View) field(a.np, f);
                        android.graphics.RectF r = boxOf(fv);
                        // (user 2026-12-02, Cider's PC player: the folded card is the song alone; its progress bar and
                        // transport fade out with the fold, so a faded one is only checked to be gone)
                        if (fv != field(a.np, "infoCard") && (float) field(a.np, "foldAmt") > 0.99f) {
                            assertTrue(w + ": " + f + " gone with the fold (alpha " + fv.getAlpha() + ")", fv.getAlpha() < 0.05f || !fv.isShown());
                            continue;
                        }
                        // (user 2026-12-02, "블러 기준 좌우 대칭 ... 블러도 포함시키고": the card spans the cover as seen, its
                        // melt past the half included)
                        float colEnd = half + (fv == field(a.np, "infoCard") ? art.width() * NowPlaying.LAND_BLEED_SHARE : 0f);
                        assertTrue(w + ": " + f + " in the left column and the window " + r, r.left >= -0.5f && r.right <= colEnd + 0.5f && r.top >= -0.5f && r.bottom <= H + 0.5f);
                    }
                    android.graphics.RectF pr = (android.graphics.RectF) field(a.np, "panelRect");
                    assertTrue(w + ": the pane on the right, clear of the cover " + pr, pr.left >= art.right && pr.right <= W + 0.5f && pr.width() >= Ui.dp(240));
                    if (p == 1) assertLyricsNoticeFits(w, a);
                    // (user 2026-12-03 01:00 KST: with a pane open the folded card under the cover, not over it)
                    assertSidePaneCardLeft(w, a);
                    android.graphics.RectF cb = boxOf((View) field(a.np, "infoCard"));
                    // (user 12-03 12:39: the cover keeps its size; the folded card's bar lies over its foot, inside the window)
                    assertTrue(w + ": the folded card inside the window " + cb, cb.bottom <= H + 0.5f);
                    shot(a, "u1_phone_side_" + n + (p == 1 ? "_lyrics" : "_queue"));
                }
                a.np.close(); idle(800);
            } finally {
                Ui.cutL = 0;
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    // ---------------------------------------------------------------- M3 review findings

    /** The cover's melt past its right edge (user 2026-12-02, "블러도 포함시키고": the card under the cover spans it too). */
    private static float meltW(NowPlaying np, android.graphics.RectF cov) throws Exception {
        return (boolean) field(np, "landStage") ? cov.width() * NowPlaying.LAND_BLEED_SHARE : 0f;
    }

    /**
     * The page's big title was fitted to the width the page has now: its size is the one {@link Page#fitTitleSize} picks
     * for that width and all of its lines fit in its box. A page built for another width (an old side panel inset still
     * counted, or not rebuilt when the panel opened or closed) has another size, or a one-line box that cuts it off.
     */
    private static void assertBuiltForPageWidth(String where, Page p) {
        TextView t = p.bigTitle;
        assertNotNull(where + ": big title", t);
        int w = p.getWidth();
        // (G style: a title built in the top-level look, 24dp margins on both sides, is at most 34sp; the album page
        // gets that look too, since it is built before it is pushed)
        android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) t.getLayoutParams();
        float cap = lp.leftMargin == Ui.dp(24) && lp.rightMargin == Ui.dp(24) ? 34f : 36f;
        float want = Math.min(cap, Page.fitTitleSize(p.title, w - Ui.dp(44)));
        assertEquals(where + ": title size made for the page width " + w + "px", Ui.sp(want), t.getTextSize(), 0.5f);
        assertTrue(where + ": title not cut off (" + t.getLineCount() + " lines, " + (t.getLayout() == null ? -1 : t.getLayout().getHeight()) + "px in " + t.getHeight() + "px)",
                t.getLayout() != null && t.getLayout().getHeight() <= t.getHeight());
    }

    /**
     * Folding with the player open as the side panel and unfolding again: the page in front is rebuilt for the width it
     * gets once the player has changed its stage (no panel folded, the area beside the panel unfolded), not for the old
     * inset. A page behind it waits to be rebuilt when it is shown.
     */
    @Test public void foldUnfoldWithTheSidePanelBuildsThePageForItsWidth() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            a.onTab(1, false); idle(600);
            Page explore = a.currentPage();
            assertTrue(explore instanceof Pages.ExplorePage);
            a.onTab(2, false); idle(500);
            Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
            a.push(new Pages.LocalListPage(a, album)); idle(900);
            Page list = a.currentPage();
            assertBuiltForPageWidth("unfolded", list);
            playFirstSong(a);
            a.onMini(); idle(1000);
            assertTrue("unfolded: side panel", a.np.isOpen() && a.np.isSide());

            resize(c, FOLDED_SIZE);
            assertTrue("folded: phone player", a.np.isOpen() && !a.np.isSide());
            assertEquals("folded: page has the whole width", a.root.getWidth(), list.getWidth());
            assertBuiltForPageWidth("folded", list);
            assertTrue("folded: the explore page behind waits to be rebuilt", explore.stale);

            resize(c, UNFOLDED_SIZE);
            // (user 2026-12-01: unfolded from the cover screen's player, the whole window first; the split is a tap away)
            assertTrue("unfolded again: the whole window", a.np.isOpen() && !a.np.isSide() && a.np.wide);
            a.np.collapse(); idle(1000);
            assertTrue("unfolded again: side panel", a.np.isOpen() && a.np.isSide());
            assertTrue("unfolded again: page beside the panel", rightEdgeInWindow(list) <= playerLeft(a));
            assertBuiltForPageWidth("unfolded again beside the panel", list);
            assertTrue("unfolded again: the explore page behind waits to be rebuilt", explore.stale);
            a.onTab(1, false); idle(600);
            assertTrue("explore rebuilt when shown", !explore.stale && explore.content.getChildCount() > 0);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * Opening and closing the side panel changes the width of the pages beside it: the page in front is rebuilt for its new
     * width at once, a page behind it (here in another tab) when it is shown again.
     */
    @Test public void sidePanelRebuildsThePagesForTheWidthBesideIt() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            a.onTab(2, false); idle(500);
            Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
            a.push(new Pages.LocalListPage(a, album)); idle(900);
            Page list = a.currentPage();
            assertBuiltForPageWidth("whole width", list);
            playFirstSong(a);
            a.onTab(0, false); idle(500);
            a.onMini(); idle(1000);
            assertTrue("side panel", a.np.isOpen() && a.np.isSide());
            a.onTab(2, false); idle(900);
            assertSame(list, a.currentPage());
            assertTrue("page beside the panel", rightEdgeInWindow(list) <= playerLeft(a));
            assertBuiltForPageWidth("shown again beside the panel", list);
            a.np.close(); idle(900);
            assertNoPlayerInset("closed", a);
            assertBuiltForPageWidth("panel closed", list);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** The row of the explore page's album grid (a child of its body) that holds {@code text}. */
    private static View gridRow(Page p, String text) {
        TextView t = findText(p.content, text);
        assertNotNull(text + " exists", t);
        View row = t;
        while (row.getParent() != null && ((View) row.getParent()).getParent() != p.content) row = (View) row.getParent();
        assertNotNull(text + ": in a row of the page body", row.getParent());
        return row;
    }

    /** Scrolls {@code p} so the grid row holding {@code text} is at the top, just under the header. */
    private static void scrollToRow(Page p, String text) {
        p.scroll.scrollTo(0, topIn(gridRow(p, text), p.content) + Ui.dp(8) - p.content.getPaddingTop());
        idle(300);
    }

    /** The grid row holding {@code text} is the topmost visible row: it reaches below the header and starts at or above it. */
    private static void assertRowAtTop(String where, Page p, String text) {
        View row = gridRow(p, text);
        int top = topIn(row, p.content), bottom = top + row.getHeight();
        int viewTop = p.scroll.getScrollY() + p.content.getPaddingTop();
        assertTrue(where + ": the row of " + text + " (" + top + ".." + bottom + ") is the one at the top (" + viewTop + ")",
                top <= viewTop + Ui.dp(24) && bottom > viewTop);
    }

    /** The first album named in a row of the explore grid. */
    private static String firstAlbum(View v) {
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith("Album ")) return ((TextView) v).getText().toString();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { String t = firstAlbum(g.getChildAt(i)); if (t != null) return t; }
        }
        return null;
    }

    /** Scrolls the song list so only the last few pixels of {@code song}'s row are below the header. */
    private static void scrollToSong(Page list, String song) {
        TextView t = findText(list.content, song);
        assertNotNull(song + " exists", t);
        View r = t;
        while (r.getParent() != list.content) r = (View) r.getParent();
        // (any shift of the rows above it would hide it)
        list.scroll.scrollTo(0, r.getBottom() - Ui.dp(4) - list.content.getPaddingTop());
        idle(300);
    }

    /**
     * User 12-03 15:55 (와이드 폴드 split, a screenshot, "스플릿 뷰에서 위젯 팝업 탐색메뉴 안에만"): the account menu from
     * the avatar at the pages' top right stays on the pages beside the split's player, on every split there is.
     */
    @Test public void accountMenuStaysOnThePagesBesideTheSplit() throws Exception {
        int splits = 0;
        for (String q : new String[]{"ko-w707dp-h823dp-420dpi", "ko-w823dp-h707dp-420dpi", "ko-w704dp-h933dp-420dpi",
                "ko-w933dp-h704dp-420dpi", "ko-w876dp-h1400dp-320dpi", "ko-w1400dp-h876dp-320dpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(3, q.lastIndexOf('-'));
            try {
                playFirstSong(a);
                a.onMini(); idle(1200);
                if (!a.np.isSide() || a.playerInsetPx() <= 0) continue;
                splits++;
                int W = a.root.getWidth(), paneR = W - a.playerInsetPx();
                float top = Ui.statusInset + Ui.dpf(8);
                RectF at = new RectF(paneR - Ui.dpf(60), top, paneR - Ui.dpf(12), top + Ui.dpf(48));
                a.onHeaderButton(Icons.PROFILE, at);
                idle(800);
                GlassMenu gm = glassMenu(a);
                assertNotNull(n + ": the account menu", gm);
                Field tf = GlassMenu.class.getDeclaredField("target");
                tf.setAccessible(true);
                RectF t = (RectF) tf.get(gm);
                shot(a, "u1_acct_split_" + n);
                assertTrue(n + ": the menu " + t + " on the pages (their right edge " + paneR + ")", t.right <= paneR + 0.5f && t.left >= -0.5f && t.width() > Ui.dpf(200));
            } finally {
                c.pause().stop().destroy();
            }
        }
        assertTrue("some split was tried", splits > 0);
    }

    private static GlassMenu glassMenu(MainActivity a) {
        for (int i = 0; i < a.root.getChildCount(); i++) if (a.root.getChildAt(i) instanceof GlassMenu) return (GlassMenu) a.root.getChildAt(i);
        return null;
    }

    /**
     * Full-window player without lyrics / queue (stage 2) on a window narrower than 900dp: the song info is hidden there
     * and like / more take its place at the bottom left. A tap on the lower half of those buttons (where the hidden artist
     * line lies) must reach the button and not open the artist page. Also in the One UI style.
     */
    @Test public void hiddenSongInfoTakesNoTapsFromLikeAndMore() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            Page front = a.currentPage();
            for (String style : new String[]{"G"}) {
                a.onMini(); idle(1000);
                a.np.expand(); idle(1000);
                assertTrue(style + ": stage 2", a.np.isOpen() && a.np.wide && !a.np.isSide() && panel(a) == 0);
                drawFrame(a);
                View infoArtist = (View) field(a.np, "infoArtist");
                assertTrue(style + ": song info hidden here", infoArtist.getAlpha() < 0.01f);
                for (String f : new String[]{"more", "star"}) {
                    View b = (View) field(a.np, f);
                    android.graphics.RectF r = boxOf(b);
                    float x = r.centerX(), y = r.centerY() + r.height() / 4f;
                    // (user 2026-12-01, plateau: ♡ · … moved onto the title's row in the card; either the hidden artist line
                    // lies under the tap, or it is nowhere near the button)
                    assertTrue(style + " " + f + ": the hidden artist line lies under the tap, or clear of the button",
                            boxOf(infoArtist).contains(x, y) || !android.graphics.RectF.intersects(boxOf(infoArtist), r));
                    tap(a.np, x + playerLeft(a), y);
                    assertTrue(style + " " + f + ": player still open (no artist page)", a.np.isOpen());
                    assertSame(style + " " + f + ": no page opened", front, a.currentPage());
                    if (f.equals("more")) {
                        GlassMenu m = glassMenu(a);
                        assertNotNull(style + ": the tap on 'more' opened its menu", m);
                        m.dismiss(); idle(600);
                    }
                }
                a.np.close(); idle(900);
            }
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * A window size change, or the "side panel" button, while the player is closing must not give the pages and header the
     * side panel's inset back: once closed there is no inset, and the bottom row has its tabs and the music bar again
     * (round 2, user item E: the tablet's tabs are in the bottom row).
     */
    @Test public void closingPlayerKeepsNoInset() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            // rotated while the side panel closes
            a.onMini(); idle(1000);
            assertTrue("side panel", a.np.isOpen() && a.np.isSide());
            resize(c, "+w823dp-h707dp", a.np::close);
            // (user 2026-12-01: the unfolded Fold keeps the phone's pages and bar, its music bar beside the tabs)
            assertTrue("rotated: the phone's pages", !a.tabletUi());
            assertTrue("rotated: closed", a.np.getVisibility() != View.VISIBLE);
            assertNoPlayerInset("rotated while closing", a);
            assertTabsBelowWithMusicBar("rotated while closing", a);

            // "side panel" tapped while the full-window player closes
            a.onMini(); idle(1000);
            a.np.expand(); idle(1000);
            assertTrue("full window", a.np.isOpen() && !a.np.isSide());
            a.np.close();
            a.np.collapse();
            idle(1200);
            assertTrue("closed", a.np.getVisibility() != View.VISIBLE);
            assertNoPlayerInset("side panel button while closing", a);
            assertTabsBelowWithMusicBar("side panel button while closing", a);

            // a side panel folded into the phone player, closed, unfolded while it closes
            resize(c, UNFOLDED_SIZE);
            a.onMini(); idle(1000);
            assertTrue("side panel again", a.np.isOpen() && a.np.isSide());
            resize(c, FOLDED_SIZE);
            assertTrue("folded: phone player", a.np.isOpen() && !a.np.isSide());
            resize(c, UNFOLDED_SIZE, a.np::close);
            assertTrue("unfolded: closed", a.np.getVisibility() != View.VISIBLE);
            assertNoPlayerInset("unfolded while closing", a);
            assertTabsBelowWithMusicBar("unfolded while closing", a);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * Round 2, user item E: the tablet's bottom row (tabs, search) is in the area beside the player's side panel, at the
     * bottom, and the music bar is hidden (the player is open).
     */
    /** The tablet row's search is the last slot inside the tab pill (user 2026-12-02), not a circle of its own beside it. */
    private static boolean searchInPill(Dock d) {
        return !d.circle.isEmpty() && d.circle.left > d.pill.left + Ui.dpf(100) && d.circle.left < d.circle.right
                && Math.abs(d.circle.right - d.pill.right) < 1f && d.circle.top >= d.pill.top - 1f && d.circle.bottom <= d.pill.bottom + 1f;
    }

    private static void assertBottomRowBesidePanel(String where, MainActivity a) throws Exception {
        drawFrame(a);
        Dock d = a.dock;
        assertEquals(where + ": the row at the bottom", dockBottomY(a), d.pill.bottom, 1f);
        // (user 2026-12-01, "태블릿 모드 하단바 ... 큰채로 고정": a tablet window keeps its bottom row beside the panel)
        if (d.tablet) {
            assertTrue(where + ": the row beside the panel (search ends at " + d.circle.right + ", panel at " + playerLeft(a) + ")",
                    d.circle.right <= playerLeft(a) && searchInPill(d));
        } else {
            // (U1 6.2: a phone-sized area beside the panel has the phone's tab bar, centred in it)
            assertTrue(where + ": the phone tab bar beside the panel (" + d.pill + ", panel at " + playerLeft(a) + ")",
                    !d.tablet && d.circle.isEmpty() && d.pill.right <= playerLeft(a) - Ui.dpf(SplitRatio.BAND_DP) + 1);
        }
        assertTrue(where + ": the music bar hidden", d.miniHidden);
    }

    /** Round 2, user item E: the tablet's tabs in the bottom row, with the music bar shown. */
    private static void assertTabsBelowWithMusicBar(String where, MainActivity a) throws Exception {
        drawFrame(a);
        assertTrue(where + ": tabs in the bottom row (from y=" + a.dock.pill.top + ")", a.dock.pill.top > a.root.getHeight() * 0.8f);
        assertTrue(where + ": the music bar shown", (float) dockField(a, "miniShow") > 0.5f && !a.dock.miniHidden);
    }

    /** Rightmost pixel of the header's small title, in window coordinates (the header drawn with and without it). */
    private static int headerTitleRight(MainActivity a) throws Exception {
        Field tf = Header.class.getDeclaredField("title");
        tf.setAccessible(true);
        Object t = tf.get(a.header);
        int w = a.header.getWidth(), h = a.header.getHeight();
        android.graphics.Bitmap with = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Bitmap without = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        a.header.draw(new android.graphics.Canvas(with));
        tf.set(a.header, "");
        try { a.header.draw(new android.graphics.Canvas(without)); } finally { tf.set(a.header, t); }
        int right = -1;
        int[] r1 = new int[w], r2 = new int[w];
        for (int y = 0; y < h; y++) {
            with.getPixels(r1, 0, w, 0, y, w, 1);
            without.getPixels(r2, 0, w, 0, y, w, 1);
            for (int x = w - 1; x > right; x--) if (r1[x] != r2[x]) { right = x; break; }
        }
        with.recycle(); without.recycle();
        return right < 0 ? -1 : leftEdgeInWindow(a.header) + right;
    }

    /**
     * Tablet window with and without the player as the side panel (round 2, user item E: the tabs are in the dock's bottom
     * row): the header's row holds no tab pill, and its small title (here a long album name on a sub-page) is drawn whole,
     * ending before the header's own pill.
     */
    @Test public void headerTitleStaysLeftOfTheHeaderPill() throws Exception {
        ActivityController<MainActivity> c = launch("w1280dp-h800dp-xhdpi");
        MainActivity a = c.get();
        try {
            a.onTab(2, false); idle(500);
            Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
            a.push(new Pages.LocalListPage(a, album)); idle(900);
            Page list = a.currentPage();
            playFirstSong(a);
            for (boolean panel : new boolean[]{false, true}) {
                String n = panel ? "beside the side panel" : "no panel";
                if (panel) { a.onMini(); idle(1000); assertTrue(n + ": side panel", a.np.isOpen() && a.np.isSide()); }
                drawFrame(a);
                assertTrue(n + ": no tabs in the header's row (tab pill from y=" + a.dock.pill.top + ")", a.dock.pill.top > a.header.getBottom());
                list.scroll.scrollTo(0, Ui.dp(400)); idle(600);
                drawFrame(a); idle(300);
                assertTrue(n + ": small title shown (" + a.header.titleAlpha + ")", a.header.titleAlpha > 0.9f);
                int right = headerTitleRight(a);
                assertTrue(n + ": title drawn", right > 0);
                drawFrame(a);
                // (this page's header has no pill: then the title ends 16dp before the edge)
                float pillLeft = leftEdgeInWindow(a.header) + (a.header.pill.isEmpty() ? a.header.getWidth() - Ui.dpf(16) : a.header.pill.left);
                assertTrue(n + ": title (up to x=" + right + ") left of the header's pill (from x=" + pillLeft + ")", right < pillLeft);
                // not cut off: as wide as the whole name at the tablet's 18sp, or the phone's 20sp where the pages beside
                // the panel are phone-sized (U1 6.2 and the tablet's 70% panel, user 2026-12-01: the pages' own area decides)
                android.text.TextPaint tp = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                tp.setTypeface(Ui.bold);
                tp.setTextSize(Ui.sp(a.tabletUi() ? 18 : 20));
                float titleX = leftEdgeInWindow(a.header) + a.header.backRect.right + Ui.dpf(6);
                assertEquals(n + ": the whole title, not cut off", tp.measureText(ALBUM), right - titleX, Ui.dpf(4));
                shot(a, "fix_header_title_tabs_" + (panel ? "side" : "full"));
            }
        } finally {
            c.pause().stop().destroy();
        }
    }

    private static boolean hasSidebarClass() {
        try { Class.forName("com.oneuibook.prism.Sidebar"); return true; } catch (ClassNotFoundException e) { return false; }
    }

    /**
     * Side panel on the unfolded Fold6: the bottom row fits the area beside it and its tab pill draws no sidebar button
     * (there is no room for the sidebar there). A tap on the pill's left end (where that button sits without the panel) is a
     * tap on the tabs, not on a hidden sidebar button that would close the player and open the sidebar.
     */
    @Test public void bottomRowTabsHaveNoHiddenSidebarButton() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            a.onMini(); idle(1000);
            assertTrue("side panel", a.np.isOpen() && a.np.isSide());
            drawFrame(a);
            // (round 2, user item E: the tabs are always in the bottom row; here it fits the area beside the panel)
            assertBottomRowBesidePanel("707", a);
            tap(a.dock, a.dock.pill.left + Ui.dpf(3), a.dock.pill.centerY());
            assertTrue("player still open as the side panel", a.np.isOpen() && a.np.isSide());
            assertTrue("no sidebar in the app", !hasSidebarClass());
        } finally {
            c.pause().stop().destroy();
        }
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

    // ---------------------------------------------------------------- player redesign (2026-11-30)

    /** Puts {@code b} into the image cache as the cover of {@code t} (full size and thumbnail). */
    static void seedBitmap(Player.Track t, android.graphics.Bitmap b) throws Exception {
        Field mf = Img.class.getDeclaredField("MEM");
        mf.setAccessible(true);
        @SuppressWarnings("unchecked") android.util.LruCache<String, android.graphics.Bitmap> mem = (android.util.LruCache<String, android.graphics.Bitmap>) mf.get(null);
        if (t.art != null) mem.put(t.art, b);
        if (t.artSmall != null) mem.put(t.artSmall, b);
    }

    /** A {@code w}x{@code h} cover filled with {@code color}. */
    static android.graphics.Bitmap solid(int w, int h, int color) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        return b;
    }

    /** The player drawn on its own (software canvas: background, cover and controls), in its own coordinates. */
    /** The shown views of {@code root} (its own coordinates) over the point, with their class, bounds and alpha. */
    static double colorDist(int a, int b) {
        int dr = ((a >> 16) & 255) - ((b >> 16) & 255), dg = ((a >> 8) & 255) - ((b >> 8) & 255), db = (a & 255) - (b & 255);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    static String viewsAt(View root, float x, float y) {
        StringBuilder sb = new StringBuilder();
        int[] r0 = new int[2], v0 = new int[2];
        root.getLocationInWindow(r0);
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            View v = q.poll();
            if (v != root && v.isShown() && v.getAlpha() > 0.01f) {
                v.getLocationInWindow(v0);
                float l = v0[0] - r0[0], t = v0[1] - r0[1];
                if (x >= l && x < l + v.getWidth() && y >= t && y < t + v.getHeight())
                    sb.append(v.getClass().getSimpleName()).append('[').append((int) l).append(',').append((int) t).append(' ')
                            .append(v.getWidth()).append('x').append(v.getHeight()).append(" a").append(v.getAlpha()).append("] ");
            }
            if (v instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) q.add(g.getChildAt(i));
            }
        }
        return sb.length() == 0 ? "none" : sb.toString();
    }

    static android.graphics.Bitmap npFrame(MainActivity a) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(a.np.getWidth(), a.np.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        a.np.draw(new android.graphics.Canvas(b));
        return b;
    }

    static int bright(int c) { return (((c >> 16) & 0xFF) + ((c >> 8) & 0xFF) + (c & 0xFF)) / 3; }

    static boolean greenDominant(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return g > r + 40 && g > b + 40;
    }

    /**
     * U1 6.4: the full window's way into lyrics / queue is its lyrics or queue button (the layout buttons are gone):
     * the lyrics when they are on and the song has some, else the queue.
     */
    static void showPane(MainActivity a) throws Exception {
        View ly = (View) field(a.np, "lyricsBtn");
        boolean lyrics = Settings.pref(a, "lyrics", true) && ly.isEnabled();
        ((View) field(a.np, lyrics ? "lyricsBtn" : "queueBtn")).performClick();
        idle(900);
    }

    /** U1 6.4: back to the centred full window: the lit lyrics or queue button again. */
    static void centred(MainActivity a) throws Exception {
        int p = panel(a);
        if (p != 0) ((View) field(a.np, p == 1 ? "lyricsBtn" : "queueBtn")).performClick();
        idle(900);
    }

    /** Tablet window: the music bar, "expand", then the lyrics / queue button: stage 3 with the queue (lyrics are off). */
    /**
     * User 2026-12-01 ("가사도 오른쪽에 내지 말라고"): the full window has no stage 3 (right pane) any more; lyrics and the
     * queue open in place. Tests written for stage 3's geometry check that instead and stop there (reported as skipped).
     */
    static void inlineInsteadOfStage3(String n, MainActivity a) throws Exception {
        if (!NowPlaying.WIDE_INLINE) return;
        assertTrue(n + ": a pane open", panel(a) != 0);
        assertEquals(n + ": no stage 3", 0f, (float) field(a.np, "sideK"), 0.001f);
        android.graphics.RectF thumb = (android.graphics.RectF) field(a.np, "artBig");
        View card = (View) field(a.np, "infoCard");
        assertTrue(n + ": the cover a thumbnail on the card " + thumb, thumb.width() <= Ui.dpf(56)
                && boxOf(card).contains(thumb.centerX(), thumb.centerY()));
        assertTrue(n + ": the pane shown", ((View) field(a.np, "panelHost")).getVisibility() == View.VISIBLE);
        org.junit.Assume.assumeFalse(n + ": stage 3 (the right pane) was removed by the user on 2026-12-01", true);
    }

    static void enterStage3(MainActivity a) throws Exception {
        a.onMini(); idle(1000);
        a.np.expand(); idle(1000);
        showPane(a); idle(100);
        assertTrue("stage 3", a.np.wide && !a.np.isSide() && panel(a) != 0);
    }

    /**
     * A cover is not cropped hard where its slot has another shape. (Round 2, user item G) On a short phone window (a
     * 16:10 cover screen) it is a whole square with blurred gutters beside it. (Round 2, user item D) In stage 3 the slot
     * has the picture's own shape (a square, a 4:3 picture) at the top of the left half, and the middle of the picture is
     * drawn at the middle of the slot.
     */
    @Test public void nonSquareCoverFitsWithoutHeavyCrop() throws Exception {
        ActivityController<MainActivity> p = launch("w412dp-h659dp-xhdpi");
        MainActivity pa = p.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            bars(pa);
            seedBitmap(LocalMusic.songs.get(0), checker(640, 16, 0xFFF4F1EA, 0xFF14213D));
            playFirstSong(pa);
            pa.np.open(); idle(1000);
            android.graphics.RectF slot = (android.graphics.RectF) field(pa.np, "artBig");
            assertEquals("16:10 phone: the cover is a whole square " + slot, slot.width(), slot.height(), 1f);
            // (user 2026-12-02, "앨범이 좌우 꽉 차야" / "미러를 쪽 남기지 않아도 될거같은데": no gutters any more; the whole
            // square spans the width and runs on under the card)
            assertTrue("16:10 phone: no gutters", !(boolean) field(pa.np, "gutters"));
            int pw = ((View) field(pa.np, "content")).getWidth();
            assertEquals("16:10 phone: the cover spans the width", pw, slot.width(), 1f);
            shot(pa, "round2_phone_gutters_w412dp");
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            p.pause().stop().destroy();
        }

        ActivityController<MainActivity> c = launch("w1280dp-h800dp-xhdpi");
        MainActivity a = c.get();
        try {
            android.graphics.Bitmap b = solid(480, 480, 0xFFE11D2E);
            new android.graphics.Canvas(b).drawRect(216, 0, 264, 480, paint(0xFF16C60C));
            seedBitmap(LocalMusic.songs.get(0), b);
            playFirstSong(a);
            enterStage3(a);
            inlineInsteadOfStage3("nonSquareCoverFitsWithoutHeavyCrop", a);
            android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
            // (round 2, user item D: stage 3 no longer crops the cover to the left half's shape; the slot has the
            // picture's shape and is as wide as the half, or as tall as the window under the status bar)
            int W = a.np.getWidth(), H = a.np.getHeight();
            assertEquals("stage 3: the slot has the picture's shape, never cropped (" + slot + ")", 1f, slot.width() / slot.height(), 0.01f);
            if (stageCard(a)) assertStageCard("stage 3", a);
            else assertTrue("stage 3: as wide as the left half or as tall as the window under the status bar (" + slot + ")",
                    // (user 2026-12-02, "가로 앨범 4:6": the cover's column is stageHalf wide, not half the window)
                    Math.abs(slot.width() - (float) field(a.np, "stageHalf")) <= 1f || Math.abs(slot.height() - (H - Ui.statusInset)) <= 1f);
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int px = f.getPixel((int) art.centerX(), (int) art.centerY());
            f.recycle();
            assertTrue("the middle of the cover is drawn in the middle of the slot (" + Integer.toHexString(px) + ")", greenDominant(px));
            shot(a, "redesign_crop_stage3_1280");
            // a picture that is not square keeps its shape too (the next song's 4:3 cover: laid out again for it)
            seedBitmap(LocalMusic.songs.get(1), solid(640, 480, 0xFF1D4ED8));
            Player.track = LocalMusic.songs.get(1);
            Player.notifyAll0();
            for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
            idle(1000);
            npFrame(a).recycle();
            slot = (android.graphics.RectF) field(a.np, "artBig");
            assertEquals("stage 3: a 4:3 cover keeps its shape (" + slot + ")", 4f / 3f, slot.width() / slot.height(), 0.01f);
            if (stageCard(a)) assertStageCard("stage 3, 4:3", a);
            // (user 2026-12-02, landscape split album 4:6: the cover's column is stageHalf, not the half)
            else assertEquals("stage 3: as wide as the cover's column (" + slot + ")", (float) field(a.np, "stageHalf"), slot.width(), 1f);
        } finally {
            c.pause().stop().destroy();
        }
    }

    static android.graphics.Paint paint(int color) {
        android.graphics.Paint p = new android.graphics.Paint();
        p.setColor(color);
        return p;
    }

    /** {@code NowPlaying.reflectionOn(pref, powerSave, artMinPx, fullArt)}. */
    static boolean reflectionOn(String pref, boolean powerSave, int artMinPx, boolean fullArt) throws Exception {
        java.lang.reflect.Method m = NowPlaying.class.getDeclaredMethod("reflectionOn", String.class, boolean.class, int.class, boolean.class);
        m.setAccessible(true);
        return (boolean) m.invoke(null, pref, powerSave, artMinPx, fullArt);
    }

    /** First view under {@code v} whose class has the simple name {@code name}. */
    static View findByClass(View v, String name) {
        if (v.getClass().getSimpleName().equals(name)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { View f = findByClass(g.getChildAt(i), name); if (f != null) return f; }
        }
        return null;
    }

    /** The view among the direct children of {@code card} that holds {@code v}, as an index (-1: not in it). */
    static int rowIndex(ViewGroup card, View v) {
        while (v != null && v.getParent() != card) v = v.getParent() instanceof View ? (View) v.getParent() : null;
        return v == null ? -1 : card.indexOfChild(v);
    }

    /**
     * Settings > Content lists every row of the home (user 2026-12-01, "홈 화면에 표시되는 모든 항목이 나오는것은 아님"),
     * each with a switch, on by default; a switch stores "home_" + the row and the home reads it.
     */
    @Test public void contentSettingsListEveryHomeRow() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            a.onTab(3, false); idle(500);
            a.push(new Settings.ContentPage(a)); idle(900);
            Page page = a.currentPage();
            assertEquals("one title per row", Pages.HOME_ROWS.length, Pages.HOME_ROW_TITLES.length);
            for (int i = 0; i < Pages.HOME_ROWS.length; i++) {
                String title = a.getString(Pages.HOME_ROW_TITLES[i]);
                assertTrue("a row for '" + title + "'", ComposeText.shows(page.content, title));
                assertTrue(Pages.HOME_ROWS[i] + " on by default", Pages.homeRowOn(a, Pages.HOME_ROWS[i]));
            }
            MainActivity.prefs(a).edit().putBoolean("home_today", false).commit();
            assertTrue("off when switched off", !Pages.homeRowOn(a, "today"));
            shot(a, "settings_content_home_rows");
        } finally {
            MainActivity.prefs(a).edit().remove("home_today").commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * Settings > Lyrics: the providers are dragged by their handle into the order they are asked (user 2026-12-01, "가사
     * 우선순위 설정을 끌어서 재배치"). Without a dragged order the old "asked first" choice still leads; a dragged order is
     * kept, replaces that choice, and decides which provider is asked first. Two groups (user 2026-12-02, "두 묶음으로"):
     * the synced-lyrics sources, then the ones that fill in, each dragged within itself; the second never leads.
     */
    /**
     * User 2026-12-03 (live 호문클루스 with the studio lyrics, "지금 첫 가사 시작했는데 아직 간주중임" / "그거는 aa옆에 버튼으로
     * 빼라. 찾아들어가기보단" / "가사시작 출현 조건은 싱크 길이 많이 다를때만"): for lyrics of another version (lengths
     * far apart) a "start now" button sits beside Aa, and one tap moves the first sung line to this moment; lyrics of
     * this recording's length have no such button.
     */
    @Test public void lyricsStartButtonBesideAaOnlyForAnotherVersion() throws Exception {
        ActivityController<MainActivity> c = launch("ko-w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        Player.Track t = LocalMusic.songs.get(0);
        try {
            // (the swipe below is for our own lines, kept for lyrics without timing; synced ones are Accompanist's, user
            // 12-03 20:37: off here)
            PlayerLyricsAcc.ON = false;
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            LyricsBorrow.clearStart(a, t.id);
            seedArt(t);
            long len = t.duration > 0 ? t.duration : 240_000L;
            String[] lines = new String[30];
            for (int i = 0; i < lines.length; i++) lines[i] = "Made-up line number " + (i + 1);
            Lyrics.Result r = lyricsOf(true, lines);
            r.loose = true;
            r.srcDurationMs = len - 30_000L;
            cacheLyrics(t.id, r);
            playTrack(t, 42_000);
            a.onMini(); idle(1200);
            if (!a.np.isOpen()) { a.np.open(); idle(1200); }
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            sp.invoke(a.np, 1); idle(1500);
            View lv = (View) field(a.np, "lyrics");
            npFrame(a);
            android.graphics.RectF st = new android.graphics.RectF((android.graphics.RectF) own(lv, "startRect"));
            android.graphics.RectF aa = (android.graphics.RectF) own(lv, "setRect");
            assertFalse("another version's lyrics: the start button is there", st.isEmpty());
            assertTrue("left of Aa, on its row (" + st + " / " + aa + ")", st.right <= aa.left && Math.abs(st.centerY() - aa.centerY()) < 1f);
            assertTrue("inside the lyrics (" + st + ")", st.left >= 0);
            tap(lv, st.centerX(), st.centerY());
            assertEquals("one tap: the singing starts now (less the reaction time)", 42_000L - LyricsBorrow.REACTION_MS, LyricsBorrow.savedStart(a, t.id));
            assertNull("Aa's menu did not open", glassMenu(a));

            // (user 2026-12-03, "가사 화면 스크롤 반응성 조금 개선 바람"): a quick swipe glides on after the finger lifts,
            // and a touch catches it without seeking
            LyricsBorrow.clearStart(a, t.id);
            float x = lv.getWidth() / 2f, y0 = lv.getHeight() * 0.7f;
            long t0 = android.os.SystemClock.uptimeMillis();
            lv.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, x, y0, 0));
            for (int k = 1; k <= 5; k++)
                lv.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + k * 10, android.view.MotionEvent.ACTION_MOVE, x, y0 - k * Ui.dpf(24), 0));
            lv.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 55, android.view.MotionEvent.ACTION_UP, x, y0 - 5 * Ui.dpf(24), 0));
            float m0 = (float) own(lv, "manual");
            assertTrue("the swipe moved the lines (" + m0 + ")", m0 >= 5 * Ui.dpf(24) - 1);
            assertTrue("let go while moving: it glides (" + own(lv, "flingV") + ")", (float) own(lv, "flingV") > 0f);
            idle(16);
            npFrame(a);
            idle(40);
            npFrame(a);
            float m1 = (float) own(lv, "manual");
            assertTrue("the lines move on after the finger lifted (" + m0 + " -> " + m1 + ")", m1 > m0 + Ui.dpf(4));
            long prog = Player.progress;
            long t1 = android.os.SystemClock.uptimeMillis();
            lv.dispatchTouchEvent(android.view.MotionEvent.obtain(t1, t1, android.view.MotionEvent.ACTION_DOWN, x, y0, 0));
            lv.dispatchTouchEvent(android.view.MotionEvent.obtain(t1, t1 + 40, android.view.MotionEvent.ACTION_UP, x, y0, 0));
            assertEquals("a touch stops the glide", 0f, (float) own(lv, "flingV"), 0f);
            assertEquals("and does not seek to a line", prog, Player.progress);

            // the same recording's lyrics (lengths within a few seconds): no button
            LyricsBorrow.clearStart(a, t.id);
            Lyrics.Result same = lyricsOf(true, "First made-up line", "Second made-up line", "Third made-up line");
            cacheLyrics(t.id, same);
            java.lang.reflect.Method ll = NowPlaying.class.getDeclaredMethod("loadLyrics");
            ll.setAccessible(true);
            ll.invoke(a.np); idle(1500);
            npFrame(a);
            assertTrue("this recording's lyrics: no start button", ((android.graphics.RectF) own(lv, "startRect")).isEmpty());
            assertFalse("Aa stays", ((android.graphics.RectF) own(lv, "setRect")).isEmpty());
        } finally {
            PlayerLyricsAcc.ON = true;
            LyricsBorrow.clearStart(a, t.id);
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-03 on the cover screen ("가사 사라지는게 빨라서 좁게 쓰네", a minute later "?? 멀쩡해짐"): the lyrics'
     * window and their Aa / Sing row sat a status bar's height too low until something redrew them. They are worked out
     * from where the pane is laid out, so a status bar height that changes before the next layout moves nothing, and the
     * layout that moves the pane works them out again.
     */
    @Test public void lyricsWindowFollowsThePaneNotTheStatusBarOfTheMoment() throws Exception {
        ActivityController<MainActivity> c = launch("ko-" + FOLDED);
        MainActivity a = c.get();
        Player.Track t = LocalMusic.songs.get(0);
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            Ui.statusInset = Ui.dp(36); Ui.navInset = Ui.dp(24);
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            seedArt(t);
            String[] lines = new String[30];
            for (int i = 0; i < lines.length; i++) lines[i] = "Made-up line number " + (i + 1);
            cacheLyrics(t.id, lyricsOf(true, lines));
            playTrack(t, 42_000);
            a.onMini(); idle(1200);
            if (!a.np.isOpen()) { a.np.open(); idle(1200); }
            ((View) field(a.np, "content")).requestLayout(); idle(300);
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            sp.invoke(a.np, 1); idle(1500);
            idleUntil(now() + NowPlaying.LYRICS_HIDE_MS + 1500);
            assertEquals("the controls stepped aside", 0f, chromeK(a), 0.001f);
            View host = (View) field(a.np, "panelHost"), lv = (View) field(a.np, "lyrics");
            android.graphics.RectF pr = (android.graphics.RectF) field(a.np, "panelRect");
            android.graphics.Rect clip = (android.graphics.Rect) field(a.np, "paneClip");
            float top0 = topIn(host, a.np) + host.getTranslationY() + clip.top;
            npFrame(a);
            float aa0 = topIn(lv, a.np) + host.getTranslationY() + ((android.graphics.RectF) own(lv, "setRect")).top;
            assertEquals("the lyrics start just under the header", pr.top + topIn((View) field(a.np, "content"), a.np), top0, 1f);

            // the status bar's height changes; the controls' fade runs before the next layout
            Ui.statusInset = 0;
            callOwn(a.np, "applyMode");
            npFrame(a);
            float top1 = topIn(host, a.np) + host.getTranslationY() + clip.top;
            float aa1 = topIn(lv, a.np) + host.getTranslationY() + ((android.graphics.RectF) own(lv, "setRect")).top;
            assertEquals("the lyrics' top stays where the pane is (" + top0 + " -> " + top1 + ")", top0, top1, 1f);
            assertEquals("Aa stays over the transport (" + aa0 + " -> " + aa1 + ")", aa0, aa1, 1f);

            // the layout that follows moves the pane up: the window follows it
            ((View) field(a.np, "content")).requestLayout(); idle(300);
            npFrame(a);
            float top2 = topIn(host, a.np) + host.getTranslationY() + clip.top;
            assertEquals("after the layout: just under the header again", pr.top + topIn((View) field(a.np, "content"), a.np), top2, 1f);
            shot(a, "lyrics_window_after_status_change");
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-03 on the 폴드 울트라 on its side, "싱, aa 버튼 등 삼점메뉴랑 줄 맞추기" and "삼점메뉴 실종": with the
     * lyrics open beside the cover (the split's panel and the whole window), the list / Aa / Sing buttons sit on ⋮'s row,
     * centred on it, and end left of it; ⋮ shows and nothing lies over it (Sing lay over it a row lower).
     */
    /**
     * User 12-03 14:31 (a recording on the 폴드 울트라, "가사 고정은 개뿔"): with the lyrics open, the split's player
     * widening to the whole window and narrowing back, by the buttons and by dragging the boundary, leaves the lyrics
     * where they are: the same left and right edges, the sung line at the same height, fully shown, on every frame.
     * Every frame is written to lyrhold_trace.txt and a few are saved (half size) as lyrhold_*.png.
     */
    @Test public void lyricsHoldStillBetweenSplitAndFullScreen() throws Exception {
        for (String q : new String[]{"ko-w707dp-h823dp-420dpi", "ko-w704dp-h933dp-420dpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(3, q.indexOf("-420"));
            StringBuilder log = new StringBuilder();
            try {
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                Player.Track t = LocalMusic.songs.get(0);
                seedArt(t);
                String[] lines = new String[24];
                for (int i = 0; i < lines.length; i++) lines[i] = "ひかりのなかで ゆっくりあるこう " + (i + 1);
                cacheLyrics(t.id, lyricsOf(true, lines));
                playTrack(t, 42_000);
                a.onMini(); idle(1200);
                if (!a.np.isOpen()) { a.np.open(); idle(1200); }
                if (!a.np.isSide()) { log.append(n).append(": not a split, skipped\n"); continue; }
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 1); idle(1500);
                drawFrame(a); idle(300); drawFrame(a);
                float[] ref = a.np.lyricsText();
                log.append(n).append(" split at rest: ").append(fmt(ref)).append('\n');
                assertTrue(n + ": the sung line drawn in the split " + fmt(ref), !Float.isNaN(ref[2]) && ref[3] > 0.99f);
                shotHalf(a, "lyrhold_" + n + "_0split");

                // 1. the buttons: the whole window, then back
                a.np.expand();
                holdFrames(a, n + " expand", ref, 50, log);
                float[] full = a.np.lyricsText();
                assertTrue(n + ": full screen now", a.np.wide && !a.np.isSide());
                shotHalf(a, "lyrhold_" + n + "_1full");
                a.np.collapse();
                holdFrames(a, n + " collapse", ref, 50, log);
                assertTrue(n + ": the split again", a.np.isSide());

                // 2. the boundary dragged to the window's left edge and let go, then the parked handle dragged back out
                SplitHandle h = a.splitter;
                int[] o = new int[2];
                h.getLocationOnScreen(o);
                float hx = o[0] + h.getWidth() / 2f, hy = o[1] + h.getHeight() / 2f;
                dragFrames(a, h, n + " drag to full", hx, hy, Ui.dpf(20), ref, log);
                holdFrames(a, n + " drag to full, let go", ref, 60, log);
                assertTrue(n + ": dragged to full screen " + a.np.isSide(), !a.np.isSide());
                shotHalf(a, "lyrhold_" + n + "_2dragged_full");
                h.getLocationOnScreen(o);
                hx = o[0] + h.getWidth() / 2f + h.getTranslationX();
                dragFrames(a, h, n + " drag back", hx, hy, a.root.getWidth() / 2f, ref, log);
                holdFrames(a, n + " drag back, let go", ref, 60, log);
                assertTrue(n + ": dragged back to the split", a.np.isSide());
                shotHalf(a, "lyrhold_" + n + "_3dragged_split");
                log.append(n).append(" full screen at rest: ").append(fmt(full)).append('\n');
            } finally {
                OUT.mkdirs();
                try (java.io.FileWriter w = new java.io.FileWriter(new java.io.File(OUT, "lyrhold_trace_" + n + ".txt"))) { w.write(log.toString()); }
                c.pause().stop().destroy();
                // (the split handle's velocity tracker went back to the framework's shared pool holding this test's event
                // times; the next test's clock starts again from zero, and a flick there measured no speed at all
                // (swipeCoverChangesTheSong, lyricsStartButtonBesideAaOnlyForAnotherVersion): the pool is emptied here)
                for (int i = 0; i < 4; i++) android.view.VelocityTracker.obtain();
            }
        }
    }

    private static String fmt(float[] t) {
        return String.format(java.util.Locale.ROOT, "text %.0f..%.0f sung line y %.0f alpha %.2f%s", t[0], t[1], t[2], t[3], t[4] > 0.5f ? " held" : "");
    }

    private static int lyrShots;

    /** {@code frames} frames of 16ms; on each the lyrics are where {@code ref} has them, fully shown. */
    private static void holdFrames(MainActivity a, String what, float[] ref, int frames, StringBuilder log) throws Exception {
        for (int f = 0; f < frames; f++) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
            drawFrame(a);
            checkLyrFrame(a, what + " frame " + f, ref, log);
            if (f % 8 == 4 && lyrShots++ < 60) shotHalf(a, "lyrhold_" + what.replace(' ', '_').replace(",", "") + "_" + f);
        }
    }

    /** A finger on the split handle from x0 to x1 (window px) in 24 moves of 16ms, then let go. */
    private static void dragFrames(MainActivity a, View h, String what, float x0, float y, float x1, float[] ref, StringBuilder log) throws Exception {
        long t0 = android.os.SystemClock.uptimeMillis();
        h.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, x0, y, 0));
        int steps = 24;
        for (int i = 1; i <= steps; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
            float x = x0 + (x1 - x0) * i / steps;
            h.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_MOVE, x, y, 0));
            // (as on a device: the move, then that frame's layout, then its drawing)
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            a.getWindow().getDecorView().measure(View.MeasureSpec.makeMeasureSpec(a.getWindow().getDecorView().getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(a.getWindow().getDecorView().getHeight(), View.MeasureSpec.EXACTLY));
            View dv = a.getWindow().getDecorView();
            dv.layout(dv.getLeft(), dv.getTop(), dv.getRight(), dv.getBottom());
            drawFrame(a);
            checkLyrFrame(a, what + " move " + i, ref, log);
            if (i % 6 == 3 && lyrShots++ < 60) shotHalf(a, "lyrhold_" + what.replace(' ', '_') + "_" + i);
        }
        h.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_UP, x1, y, 0));
    }

    private static void checkLyrFrame(MainActivity a, String where, float[] ref, StringBuilder log) {
        float[] t = a.np.lyricsText();
        log.append(where).append(": ").append(fmt(t)).append("   [").append(a.np.ciLyricsDrawn()).append("]\n");
        String w = where + ": " + fmt(t) + " (split at rest: " + fmt(ref) + ")";
        assertTrue(w + ": fully shown", t[3] > 0.99f);
        assertEquals(w + ": left edge", ref[0], t[0], 2f);
        assertEquals(w + ": right edge", ref[1], t[1], 2f);
        assertEquals(w + ": the sung line's height", ref[2], t[2], 4f);
    }

    /** {@link #shot} at half size. */
    private static void shotHalf(MainActivity a, String name) throws Exception {
        View d = a.getWindow().getDecorView();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(d.getWidth(), d.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        d.draw(new android.graphics.Canvas(b));
        android.graphics.Bitmap h = android.graphics.Bitmap.createScaledBitmap(b, b.getWidth() / 2, b.getHeight() / 2, true);
        OUT.mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(OUT, name + ".png"))) {
            assertTrue(h.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o));
        }
        b.recycle();
        h.recycle();
    }

    @Test public void lyricsButtonsOnTheMoreRowAndMoreShows() throws Exception {
        ActivityController<MainActivity> c = launch("ko-w823dp-h707dp-420dpi");
        MainActivity a = c.get();
        Player.Track t = LocalMusic.songs.get(0);
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).putBoolean(NowPlaying.SING_PREF, true).commit();
            seedArt(t);
            String[] lines = new String[24];
            for (int i = 0; i < lines.length; i++) lines[i] = "夜空に光る星を数えて " + (i + 1);
            Lyrics.Result r = lyricsOf(true, lines);
            for (Lyrics.Line l : r.lines) { l.pron = "요조라니 히카루 호시오 카조에테"; l.trans = "밤하늘에 빛나는 별을 세며"; }
            cacheLyrics(t.id, r);
            playTrack(t, 42_000);
            a.onMini(); idle(1200);
            if (!a.np.isOpen()) { a.np.open(); idle(1200); }
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            for (String where : new String[]{"split", "whole"}) {
                if (where.equals("whole") && a.np.isSide()) { a.np.expand(); idle(1500); }
                sp.invoke(a.np, 0); idle(900);
                sp.invoke(a.np, 1); idle(1500);
                npFrame(a); idle(300); npFrame(a);
                // (beside the pages the panel can be the phone's one-column player, its buttons at the lyrics' foot)
                if (where.equals("split") && !a.np.wide) continue;
                assertTrue(where + ": the two-column player", a.np.wide);
                View more = (View) field(a.np, "more");
                assertTrue(where + ": ⋮ shows (" + why(more) + ")", seen(more));
                View lv = (View) field(a.np, "lyrics");
                int[] base = new int[2];
                a.np.getLocationInWindow(base);
                android.graphics.RectF mb = winBox(more, base), lb = winBox(lv, base);
                // (the drawn dots: a narrow column in the middle of ⋮'s box)
                android.graphics.RectF dots = new android.graphics.RectF(mb.centerX() - Ui.dpf(3), mb.centerY() - Ui.dpf(9), mb.centerX() + Ui.dpf(3), mb.centerY() + Ui.dpf(9));
                int found = 0;
                for (String chip : new String[]{"queueRect", "startRect", "setRect", "singRect"}) {
                    android.graphics.RectF cr = new android.graphics.RectF((android.graphics.RectF) own(lv, chip));
                    if (cr.isEmpty()) continue;
                    found++;
                    cr.offset(lb.left, lb.top);
                    assertEquals(where + ": " + chip + " centred on ⋮'s row (" + cr + ", ⋮ " + mb + ")", mb.centerY(), cr.centerY(), Ui.dpf(1.5f));
                    assertTrue(where + ": " + chip + " ends left of ⋮ (" + cr + ", dots " + dots + ")", cr.right <= dots.left);
                    assertTrue(where + ": " + chip + " inside the window", cr.left >= 0 && cr.top >= 0);
                }
                assertTrue(where + ": Aa and Sing at least (" + found + ")", found >= 2);
                assertFalse(where + ": Sing is offered", ((android.graphics.RectF) own(lv, "singRect")).isEmpty());
                shot(a, "lyrics_chips_more_row_" + where);
            }
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).putBoolean(NowPlaying.SING_PREF, false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-03 ("다 써봐", then on 0.14.0 "단어단위 지원을 안하는걸로 보였음" → "ㅇㅇ"): Settings > Debug > 가사
     * 애니메이션 비교 shows the playing song's lyrics in Accompanist's view (a picture: lyrics_lab_accompanist); our lyrics
     * convert with their word timing, translation and pronunciation, and a line timed by the line fills by letters the way
     * our lyrics page does (NowPlaying.estimatedProgress).
     */
    @Test public void lyricsLabShowsAccompanistWithTheEstimatedFill() throws Exception {
        Lyrics.Result r = lyricsOf(true, "夜空に光る星を数えて", "君の名前をそっと呼んだ", "明日の風が吹くまで", "涙の色は青いままで",
                "遠く離れても忘れない", "この歌が届くように", "最後の夜を抱きしめて");
        r.lines.set(1, new Lyrics.Line(5000, 9000, "君の名前をそっと呼んだ", java.util.Arrays.asList(
                new Lyrics.Word(5000, 1200, "君の"), new Lyrics.Word(6200, 1200, "名前を"), new Lyrics.Word(7400, 1600, "そっと呼んだ"))));
        String[] tr = {"밤하늘에 빛나는 별을 세며", "너의 이름을 살며시 불렀어", "내일의 바람이 불 때까지", "눈물의 색은 파란 채로",
                "멀리 떨어져도 잊지 않아", "이 노래가 닿도록", "마지막 밤을 끌어안고"};
        for (int i = 0; i < tr.length; i++) r.lines.get(i).trans = tr[i];
        r.lines.get(1).pron = "키미노 나마에오 솟토 욘다";
        com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics acc = LyricsLab.toAccompanist(r, "Song");
        assertEquals(7, acc.getLines().size());
        com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine k =
                (com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine) acc.getLines().get(1);
        assertEquals("word timing kept", 3, k.getSyllables().size());
        assertEquals(6200, k.getSyllables().get(1).getStart());
        assertEquals("너의 이름을 살며시 불렀어", k.getTranslation());
        assertEquals("키미노 나마에오 솟토 욘다", k.getPhonetic());
        // (a line without words: one syllable a letter, over the time the lyrics page fills it: 0.45 s a letter here)
        com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine first =
                (com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine) acc.getLines().get(0);
        assertEquals("a line without words runs to the next one", 5000, first.getEnd());
        assertEquals("a syllable a letter", 10, first.getSyllables().size());
        assertEquals("夜", first.getSyllables().get(0).getContent());
        assertEquals(450, first.getSyllables().get(1).getStart());
        assertEquals("the fill ends where the page's does", 4500, first.getSyllables().get(9).getEnd());
        for (int k2 = 0; k2 <= 10; k2++) {
            long at = k2 * 450L;
            float page = NowPlaying.estimatedProgress(r, 0, at);
            int done = 0;
            for (com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable sy : first.getSyllables()) if (sy.getEnd() <= at) done++;
            assertEquals("at " + at + " as far along as the page", page, done / 10f, 0.001f);
        }
        // (spaces go with the letter before them)
        Lyrics.Result en = lyricsOf(true, "Hold me now", "Next line");
        com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine h =
                (com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine.MainKaraokeLine) LyricsLab.toAccompanist(en, "Song").getLines().get(0);
        assertEquals(9, h.getSyllables().size());
        assertEquals("d ", h.getSyllables().get(3).getContent());

        ActivityController<MainActivity> c = launch("ko-w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            Player.Track t = LocalMusic.songs.get(0);
            cacheLyrics(t.id, r);
            playTrack(t, 6500);
            a.push(new Settings.LyricsLabPage(a)); idle(2500);
            // (the lyrics come back on the lookup pool: wait for them, not only the main thread)
            for (int w = 0; w < 20; w++) { Thread.sleep(100); idle(200); }
            shot(a, "lyrics_lab_accompanist");
            a.onBackPressed(); idle(800);
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    @Test public void lyricsProvidersAreDraggedIntoOrder() throws Exception {
        android.content.Context app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().remove(Lyrics.PREF_ORDER).remove(Lyrics.PREF_PRIORITY).commit();
        assertEquals("built-in order by default", java.util.Arrays.asList(Lyrics.PROVIDER_IDS), java.util.Arrays.asList(Lyrics.order(app)));
        assertEquals(Lyrics.PRIORITY_AUTO, Lyrics.priority(app));
        MainActivity.prefs(app).edit().putString(Lyrics.PREF_PRIORITY, Lyrics.SRC_QQ).commit();
        assertEquals("the old choice leads", Lyrics.SRC_QQ, Lyrics.order(app)[0]);
        assertEquals(Lyrics.SRC_QQ, Lyrics.priority(app));
        MainActivity.prefs(app).edit().remove(Lyrics.PREF_PRIORITY).commit();
        // an order saved before the groups, with a fill-in source on top: the synced-lyrics sources still come first
        MainActivity.prefs(app).edit().remove(Lyrics.PREF_WEB_FIRST).putString(Lyrics.PREF_ORDER, Lyrics.SRC_GENIUS + "," + Lyrics.SRC_QQ).commit();
        List<String> saved = java.util.Arrays.asList(Lyrics.order(app));
        assertEquals(Lyrics.SRC_QQ, saved.get(0));
        assertTrue("fill-in sources after the synced ones", saved.indexOf(Lyrics.SRC_GENIUS) > saved.indexOf(Lyrics.SRC_KUGOU));
        assertEquals("the fill-in group keeps its own order", Lyrics.SRC_WEB, saved.get(saved.indexOf(Lyrics.SRC_GENIUS) + 1));
        MainActivity.prefs(app).edit().remove(Lyrics.PREF_ORDER).commit();
        List<String> sync = new java.util.ArrayList<>(), fill = new java.util.ArrayList<>();
        for (String id : Lyrics.PROVIDER_IDS) (Lyrics.isSyncSource(id) ? sync : fill).add(id);
        // (user 2026-12-02, "나무위키보다 웹 검색 결과"): the web search, then Namuwiki
        assertEquals(fill.indexOf(Lyrics.SRC_WEB) + 1, fill.indexOf(Lyrics.SRC_NAMU));
        // (user 2026-12-02, "벅스가사는 웹 아래 중요도로 빼"): Bugs fills in, under the web search and Namuwiki
        // (user 2026-12-02, decision card: NetEase first, its word timing)
        assertEquals(java.util.Arrays.asList(Lyrics.SRC_NETEASE, Lyrics.SRC_LRCLIB, Lyrics.SRC_QQ, Lyrics.SRC_KUGOU), sync);
        String first = sync.get(0), second = sync.get(1);
        assertEquals(fill.indexOf(Lyrics.SRC_NAMU) + 1, fill.indexOf(Lyrics.SRC_BUGS));
        // an order saved while Bugs was a synced-lyrics source: Bugs moved under the web search once, then left where dragged
        MainActivity.prefs(app).edit().remove(Lyrics.PREF_BUGS_MOVED).remove(Lyrics.PREF_WEB_FIRST).putString(Lyrics.PREF_ORDER, Lyrics.SRC_BUGS + "," + Lyrics.SRC_LRCLIB + "," + Lyrics.SRC_NAMU + "," + Lyrics.SRC_WEB + "," + Lyrics.SRC_GENIUS).commit();
        List<String> moved = java.util.Arrays.asList(Lyrics.order(app));
        assertEquals(Lyrics.SRC_LRCLIB, moved.get(0));
        assertEquals("the web search moved above Namuwiki once", moved.indexOf(Lyrics.SRC_WEB) + 1, moved.indexOf(Lyrics.SRC_NAMU));
        assertEquals(moved.indexOf(Lyrics.SRC_NAMU) + 1, moved.indexOf(Lyrics.SRC_BUGS));
        List<String> up = new java.util.ArrayList<>(moved);
        up.remove(Lyrics.SRC_BUGS);
        up.add(up.indexOf(Lyrics.SRC_NAMU), Lyrics.SRC_BUGS);
        Lyrics.setOrder(app, up);
        assertEquals("dragged back up, it stays", up, java.util.Arrays.asList(Lyrics.order(app)));
        MainActivity.prefs(app).edit().remove(Lyrics.PREF_ORDER).remove(Lyrics.PREF_BUGS_MOVED).remove(Lyrics.PREF_WEB_FIRST).commit();

        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            a.onTab(3, false); idle(500);
            a.push(new Settings.LyricsPage(a)); idle(900);
            List<Settings.ProviderOrder> lists = new java.util.ArrayList<>();
            findOrders(a.currentPage().content, lists);
            assertEquals("Settings > Lyrics has two provider lists", 2, lists.size());
            Settings.ProviderOrder list = lists.get(0), fillList = lists.get(1);
            assertEquals("the synced-lyrics sources first", sync, list.ids());
            assertEquals("then the ones that fill in", fill, fillList.ids());
            for (String id : Lyrics.PROVIDER_IDS) assertNotNull("a row for " + id, findText(Lyrics.isSyncSource(id) ? list : fillList, Lyrics.providerName(id)));
            assertNotNull(findText(a.currentPage().content, a.getString(R.string.lyrics_group_sync)));
            assertNotNull(findText(a.currentPage().content, a.getString(R.string.lyrics_group_fill)));
            // the lyric-video reading has its own switch there (user 2026-12-02, "설정 접근법이 없나?"), on by default
            assertNotNull(findText(a.currentPage().content, a.getString(R.string.lyrics_video_ocr)));
            assertTrue(LyricsVideoOcr.enabled(a));
            shot(a, "settings_lyrics_order");

            // drag the first down past two rows
            View handle = ((ViewGroup) ((ViewGroup) list.getChildAt(0)).getChildAt(0)).getChildAt(0);
            long t0 = android.os.SystemClock.uptimeMillis();
            float y = 100, h = list.rowH;
            handle.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, 10, y, 0));
            for (int i = 1; i <= 10; i++)
                handle.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + i * 16, android.view.MotionEvent.ACTION_MOVE, 10, y + h * 2.2f * i / 10f, 0));
            assertEquals("the others slid up while dragging", second, list.ids().get(0));
            handle.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 200, android.view.MotionEvent.ACTION_UP, 10, y + h * 2.2f, 0));
            idle(400);
            List<String> want = new java.util.ArrayList<>(java.util.Arrays.asList(Lyrics.PROVIDER_IDS));
            want.remove(first);
            want.add(2, first);
            assertEquals("stored in the dragged order", want, java.util.Arrays.asList(Lyrics.order(a)));
            assertEquals("the rows are in that order", first, list.getChildAt(2).getTag());
            assertEquals("settled", 0f, list.getChildAt(2).getTranslationY(), 0.5f);
            assertEquals("the second is asked first now", second, Lyrics.priority(a));
            assertTrue("the old choice is gone", !MainActivity.prefs(a).contains(Lyrics.PREF_PRIORITY));
            // a provider switched off is passed over
            MainActivity.prefs(a).edit().putBoolean(Lyrics.providerPrefKey(second), false).commit();
            assertEquals(Lyrics.SRC_QQ, Lyrics.priority(a));
            // the second group's drag reorders only its own sources, in their own places
            View fh = ((ViewGroup) ((ViewGroup) fillList.getChildAt(0)).getChildAt(0)).getChildAt(0);
            long t1 = android.os.SystemClock.uptimeMillis();
            fh.dispatchTouchEvent(android.view.MotionEvent.obtain(t1, t1, android.view.MotionEvent.ACTION_DOWN, 10, y, 0));
            for (int i = 1; i <= 10; i++)
                fh.dispatchTouchEvent(android.view.MotionEvent.obtain(t1, t1 + i * 16, android.view.MotionEvent.ACTION_MOVE, 10, y + h * 1.2f * i / 10f, 0));
            fh.dispatchTouchEvent(android.view.MotionEvent.obtain(t1, t1 + 200, android.view.MotionEvent.ACTION_UP, 10, y + h * 1.2f, 0));
            idle(400);
            List<String> fillWant = new java.util.ArrayList<>(fill);
            String firstFill = fillWant.remove(0);
            fillWant.add(1, firstFill);
            List<String> both = new java.util.ArrayList<>(want);
            both.subList(sync.size(), both.size()).clear();
            both.addAll(fillWant);
            assertEquals("the first group stays as dragged", both, java.util.Arrays.asList(Lyrics.order(a)));
            assertEquals(Lyrics.SRC_QQ, Lyrics.priority(a));
            // dragged back to the built-in order: nothing is asked out of turn
            Lyrics.setOrder(a, java.util.Arrays.asList(Lyrics.PROVIDER_IDS));
            assertEquals(Lyrics.PRIORITY_AUTO, Lyrics.priority(a));
        } finally {
            MainActivity.prefs(a).edit().remove(Lyrics.PREF_ORDER).remove(Lyrics.providerPrefKey(second)).commit();
            c.pause().stop().destroy();
        }
    }

    /** The Explore page's album-colour wash is on screen at the top of the page (user 2026-12-01: "없음"); picture for CI. */
    @Test public void exploreAlbumWashShows() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            a.onTab(1, false); idle(600);
            Page page = a.currentPage();
            assertTrue("Explore is shown: " + page.getClass().getSimpleName(), page instanceof Pages.ExplorePage);
            Field f = Pages.ExplorePage.class.getDeclaredField("tint");
            f.setAccessible(true);
            AlbumTint tint = (AlbumTint) f.get(page);
            assertSame("the wash is behind the whole page, fixed to the screen", tint, page.scroll.getBackground());
            tint.setColors(0xFFC83C78, 0xFF3C78C8);
            tint.finish();
            page.content.invalidate(); idle(100);
            shot(a, "explore_album_wash");
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** Home has the same album-colour wash as Explore (user 2026-12-02 "홈화면 배경에 앨범컬러 블러 넣는건 어디감"). */
    @Test public void homeAlbumWashShows() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            a.onTab(0, false); idle(600);
            Page page = a.currentPage();
            assertTrue("Home is shown: " + page.getClass().getSimpleName(), page instanceof Pages.HomePage);
            Field f = Pages.HomePage.class.getDeclaredField("tint");
            f.setAccessible(true);
            AlbumTint tint = (AlbumTint) f.get(page);
            assertSame("the wash is behind the whole page, fixed to the screen", tint, page.scroll.getBackground());
            tint.setColors(0xFFC83C78, 0xFF3C78C8);
            tint.finish();
            page.content.invalidate(); idle(100);
            shot(a, "home_album_wash");
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * Every page opened from Explore has the album-colour wash too, not only Explore itself (user 2026-12-02: "탐색메뉴
     * 앨범대표색 블러 이거 메뉴가 아니라 탐색창에서 하는 모든 인스턴스 배경에 적용"), and since user 2026-12-03 ("여기여기여기 배경
     * 그라데이션 안먹넹": Library, artist, playlist, album) pages opened on every other tab and Library itself too; the Settings
     * switch keeps it off. Picture for CI.
     */
    @Test public void pagesOpenedFromExploreHaveTheAlbumWash() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            Widgets.Item al = Widgets.Item.of(new org.json.JSONObject().put("type", "album").put("id", "al1").put("uri", "spotify:album:al1")
                    .put("name", "Some Album"));
            a.onTab(1, false); idle(600);
            Pages.DetailPage d = new Pages.DetailPage(a, al);
            a.push(d); idle(800);
            assertSame("the album page is on top of Explore", d, a.currentPage());
            assertNotNull("it has the wash", d.wash);
            assertSame("behind the whole page, fixed to the screen", d.wash, d.scroll.getBackground());
            d.wash.setColors(0xFFC83C78, 0xFF3C78C8);
            d.wash.finish();
            d.content.invalidate(); idle(100);
            shot(a, "explore_album_page_wash");
            // a page opened from it (artist from the album, ...) too: still Explore's stack
            Pages.ListPage l = new Pages.ListPage(a, "More", "albums");
            a.push(l); idle(800);
            assertNotNull("the next page opened from it has the wash", l.wash);
            // every other tab's pages too, and Library itself (user 2026-12-03)
            a.onTab(2, false); idle(600);
            assertNotNull("Library itself has the wash", a.currentPage().wash);
            Pages.DetailPage lib = new Pages.DetailPage(a, al);
            a.push(lib); idle(800);
            assertNotNull("a page opened from Library has the wash", lib.wash);
            a.onTab(0, false); idle(600);
            Pages.DetailPage home = new Pages.DetailPage(a, al);
            a.push(home); idle(800);
            assertNotNull("a page opened from Home has the wash", home.wash);
            // switched off in Settings: none
            MainActivity.prefs(a).edit().putBoolean(AlbumTint.PREF, false).commit();
            a.onTab(1, false); idle(600);
            Pages.DetailPage off = new Pages.DetailPage(a, al);
            a.push(off); idle(800);
            assertNull("switched off: no wash", off.wash);
        } finally {
            MainActivity.prefs(a).edit().remove(AlbumTint.PREF).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * One UI rows (user 2026-12-01 picked B): a row that opens something shows its current value under the title in the
     * accent colour, with no chevron; a slider's number stays at the right.
     */
    @Test public void settingsRowValueUnderTitle() throws Exception {
        android.content.Context app = RuntimeEnvironment.getApplication();
        Widgets.Group g = new Widgets.Group(app, null);
        View r = g.row(Icons.PROFILE, Ui.ACCENT, "Spotify", "Not connected", true, v -> {});
        TextView v = (TextView) r.getTag();
        assertEquals("the value", "Not connected", String.valueOf(v.getText()));
        assertEquals("in the accent colour", Ui.ACCENT, v.getCurrentTextColor());
        ViewGroup col = (ViewGroup) v.getParent();
        assertEquals("under the title", 1, col.indexOfChild(v));
        assertEquals("the title above it", "Spotify", String.valueOf(((TextView) col.getChildAt(0)).getText()));
        assertNull("no chevron", findIcon(r, Icons.CHEVRON));
        // One UI icons (user 2026-12-01 picked B): the item's own colour as a full circle, the icon white
        Icons.IconView iv = (Icons.IconView) findIcon(r, Icons.PROFILE);
        assertEquals("a white icon", 0xFFFFFFFF, iv.color);
        android.graphics.drawable.Drawable bg = ((View) iv.getParent()).getBackground();
        assertEquals("a full circle in the account blue", Icons.settingsColor(Icons.PROFILE),
                ((android.graphics.drawable.GradientDrawable) bg).getColor().getDefaultColor());
        assertTrue("sound and lyrics differ", Icons.settingsColor(Icons.HEADPHONES) != Icons.settingsColor(Icons.LYRICS));
        // (user 2026-12-01 picked B): no line between rows with icons; rows without icons keep theirs
        Widgets.Group ig = new Widgets.Group(app, null);
        ig.row(Icons.SETTINGS, Ui.ACCENT, "General", null, true, x -> {});
        ig.row(Icons.APPEARANCE, Ui.ACCENT, "Display", null, true, x -> {});
        assertEquals("two icon rows, no line between", 2, ig.card.getChildCount());
        Widgets.Group tg = new Widgets.Group(app, null);
        tg.row(0, 0, "SIM", null, false, x -> {});
        tg.row(0, 0, "Mobile networks", null, false, x -> {});
        assertEquals("two text rows and the line between", 3, tg.card.getChildCount());
        View sr = g.row(Icons.LYRICS, Ui.ACCENT, "Size", "100%", false, null);
        TextView sv = (TextView) sr.getTag();
        assertSame("a slider's number stays in the row, at the right", sr, sv.getParent());
    }

    private static View findIcon(View v, int icon) {
        if (v instanceof Icons.IconView && ((Icons.IconView) v).icon == icon) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { View o = findIcon(g.getChildAt(i), icon); if (o != null) return o; }
        }
        return null;
    }

    /**
     * One UI 9.5 tabs (user 2026-12-01, "하단 바 애니메이션 좀 맞춰봐", "우측 9.5 하단바 참고"): a tap moves the selection
     * to the tab at once (no slide across the bar, no fade); a finger sliding off the tab chooses nothing.
     */
    @Test public void dockTabsSwitchAtOnceLikeOneUi() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            drawFrame(a);
            java.lang.reflect.Method center = Dock.class.getDeclaredMethod("slotCenter", int.class);
            center.setAccessible(true);
            Field lensF = Dock.class.getDeclaredField("lensX");
            lensF.setAccessible(true);
            Ui.Spring lens = (Ui.Spring) lensF.get(a.dock);
            float exploreX = (float) center.invoke(a.dock, 1);
            float cy = a.dock.pill.centerY();
            long t = android.os.SystemClock.uptimeMillis();
            a.dock.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, exploreX, cy, 0));
            assertEquals("nothing moves while the finger is down", 0, a.dock.selected);
            a.dock.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 40, android.view.MotionEvent.ACTION_UP, exploreX, cy, 0));
            assertEquals("Explore chosen", 1, a.dock.selected);
            assertEquals("the selection is on Explore at once", exploreX, lens.value, 0.5f);
            assertTrue("nothing left moving", !lens.running);
            idle(300);
            // a finger that slides off its tab lets go without choosing
            float libX = (float) center.invoke(a.dock, 2);
            t = android.os.SystemClock.uptimeMillis();
            a.dock.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, libX, cy, 0));
            a.dock.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 20, android.view.MotionEvent.ACTION_MOVE, exploreX, cy, 0));
            a.dock.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 40, android.view.MotionEvent.ACTION_UP, exploreX, cy, 0));
            idle(300);
            assertEquals("still Explore", 1, a.dock.selected);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** User 2026-12-02 ("검색 들어갈때 바 작아지려고 함"): the bar keeps its height (and the music bar beside it) in search. */
    @Test public void searchKeepsTheBarsHeight() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", "w823dp-h707dp-xxhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                drawFrame(a);
                Dock d = a.dock;
                float h0 = d.pill.height(), m0 = d.mini.height();
                a.onSearch();
                idle(600);
                drawFrame(a);
                assertTrue(q + ": in search", d.inSearch());
                assertEquals(q + ": the bar as tall as before", h0, d.pill.height(), 1f);
                if (m0 > 0) assertEquals(q + ": the music bar as tall as before", m0, d.mini.height(), 1f);
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    private static void findOrders(View v, List<Settings.ProviderOrder> out) {
        if (v instanceof Settings.ProviderOrder) { out.add((Settings.ProviderOrder) v); return; }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) findOrders(g.getChildAt(i), out);
        }
    }

    /**
     * Settings > Playback > Player screen has no reflection settings any more, in English, Korean and Japanese (user
     * 2026-12-01: the reflection sliders were tuning aids): no "Reflection" block, no strength, background blur or song
     * change slider, no choice. The player always mirrors.
     */
    @Test public void reflectionSettingInPlayerScreenGroup() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", "ko-w393dp-h852dp-xxhdpi", "ja-w393dp-h852dp-xxhdpi"}) {
            String lang = q.startsWith("ko") ? "ko" : q.startsWith("ja") ? "ja" : "en";
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                MainActivity.prefs(a).edit().remove("reflection").commit();
                playFirstSong(a);
                a.np.open(); idle(900);
                a.np.close(); idle(700);
                a.onTab(3, false); idle(500);
                a.push(new Settings.PlaybackPage(a)); idle(900);
                Page page = a.currentPage();
                TextView header = findText(page.content, a.getString(R.string.set_player_screen));
                assertNotNull(lang + ": player screen group", header);
                Widgets.Group g = (Widgets.Group) header.getParent();
                for (int gone : new int[]{R.string.reflection, R.string.imm_refl_alpha, R.string.imm_bg_blur, R.string.swap_ms})
                    assertNull(lang + ": no '" + a.getString(gone) + "' row", findText(g.card, a.getString(gone)));
                assertNotNull(lang + ": the full-length row stays", findText(g.card, a.getString(R.string.show_total)));
                // (user 2026-12-01, "반사를 왜꺼 반사 기본으로 만들어": the Automatic / Always / Never choice is gone; always on)
                assertNull(lang + ": no reflection choice", findByClass(g.card, "Segmented"));
                shot(a, "redesign_settings_player_screen_" + lang);
                assertEquals(lang + ": the open player mirrors always", "always", (String) field(a.np, "reflPref"));
            } finally {
                MainActivity.prefs(a).edit().remove("reflection").commit();
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * When the reflection is drawn. Automatic: only for the full-size artwork (battery saver too, since 2026-12-01), and only when the
     * picture has at least 300px on its shorter side (the reflection is blurred down from 32px, so the screen's density
     * does not matter: a 480px local cover or a 640px Spotify cover on a 1440px-wide phone is mirrored).
     * Always: always (also in battery saver). Never: never.
     */
    @Test public void reflectionFollowsSettingBatterySaverAndArtSize() throws Exception {
        assertTrue("auto: 640px art", reflectionOn("auto", false, 640, true));
        // (user 2026-12-01, "절전모드 미러는 일부로 끄는건가? 이상하네": kept in battery saver)
        assertTrue("auto: kept in battery saver", reflectionOn("auto", true, 640, true));
        assertTrue("auto: 480px art (common embedded local art)", reflectionOn("auto", false, 480, true));
        assertTrue("auto: off for 120px art", !reflectionOn("auto", false, 120, true));
        assertTrue("auto: off for the thumbnail shown until the artwork loads", !reflectionOn("auto", false, 640, false));
        assertTrue("auto: the art needs at least 300px", !reflectionOn("auto", false, 280, true) && reflectionOn("auto", false, 300, true));
        assertTrue("always", reflectionOn("always", false, 120, false));
        assertTrue("always: also in battery saver", reflectionOn("always", true, 640, true));
        assertTrue("never", !reflectionOn("never", false, 2000, true));

        // Automatic on the open player: a 480px cover on a 393dp @3x phone (1179px) and the 640px Spotify size on a
        // 1440px-wide phone are both mirrored
        for (String[] s : new String[][]{{"w393dp-h852dp-xxhdpi", "480"}, {"w480dp-h1040dp-xxhdpi", "640"}}) {
            ActivityController<MainActivity> d = launch(s[0]);
            MainActivity b = d.get();
            try {
                MainActivity.prefs(b).edit().remove("reflection").commit();
                b.np.reflectionChanged();
                int px = Integer.parseInt(s[1]);
                seedBitmap(LocalMusic.songs.get(0), banded(px, 0xFFB0207F, 0xFF16C60C));
                playFirstSong(b);
                b.np.open(); idle(1000);
                assertTrue(s[0] + ": full-bleed", (boolean) field(b.np, "fullBleed"));
                assertEquals(s[0] + ": Automatic mirrors a " + px + "px cover (" + b.np.getWidth() + "px wide)", 1f, (float) field(b.np, "reflA"), 0.001f);
                b.np.close(); idle(800);
            } finally {
                d.pause().stop().destroy();
            }
        }

        // the open phone player follows battery saver as it changes (a 640px cover on the 393dp phone: 1179px)
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        android.os.PowerManager pm = (android.os.PowerManager) a.getSystemService(android.content.Context.POWER_SERVICE);
        try {
            seedBitmap(LocalMusic.songs.get(0), banded(640, 0xFFB0207F, 0xFF16C60C));
            for (String pref : new String[]{"auto", "always"}) {
                MainActivity.prefs(a).edit().putString("reflection", pref).commit();
                Shadows.shadowOf(pm).setIsPowerSaveMode(false);
                a.np.reflectionChanged();
                playFirstSong(a);
                a.np.open(); idle(1000);
                assertEquals(pref + ": reflection shown", 1f, (float) field(a.np, "reflA"), 0.001f);
                Shadows.shadowOf(pm).setIsPowerSaveMode(true);
                a.sendBroadcast(new Intent(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
                idle(600);
                // (user 2026-12-01, "절전모드 미러는 일부로 끄는건가? 이상하네": kept in battery saver)
                assertEquals(pref + ": battery saver on, still mirrored", 1f, (float) field(a.np, "reflA"), 0.001f);
                if (pref.equals("auto")) shot(a, "redesign_phone_reflection_powersave");
                a.np.close(); idle(800);
            }
        } finally {
            Shadows.shadowOf(pm).setIsPowerSaveMode(false);
            MainActivity.prefs(a).edit().remove("reflection").commit();
            c.pause().stop().destroy();
        }
    }

    /** A {@code px}-square cover in {@code top} with a band of {@code bottom} across its lowest fifth. */
    static android.graphics.Bitmap banded(int px, int top, int bottom) {
        android.graphics.Bitmap b = solid(px, px, top);
        new android.graphics.Canvas(b).drawRect(0, px * 0.8f, px, px, paint(bottom));
        return b;
    }

    static boolean animatesBackground(MainActivity a) throws Exception {
        java.lang.reflect.Method m = NowPlaying.class.getDeclaredMethod("animatesBackground");
        m.setAccessible(true);
        return (boolean) m.invoke(a.np);
    }

    /**
     * The reflection under the phone cover is built once per cover (not every frame), is a small bitmap, shows the
     * cover's bottom mirrored right under it. The next song builds it once again. At rest the
     * phone player does not keep redrawing its moving background; the side panel and the centred stage still do.
     * Android 12 (no AGSL shaders) draws the same.
     */
    @Test public void reflectionIsBuiltOnceAndDrawnBelowTheCover() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        boolean shaders = Glass.shadersOk;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            seedBitmap(LocalMusic.songs.get(0), banded(640, 0xFFB0207F, 0xFF16C60C));
            seedBitmap(LocalMusic.songs.get(1), banded(640, 0xFF1E3A8A, 0xFFF97316));
            playFirstSong(a);
            Player.playing = true;
            Player.stamp = android.os.SystemClock.elapsedRealtime();
            Player.notifyAll0();
            a.np.open(); idle(1000);
            for (int i = 0; i < 30; i++) npFrame(a).recycle();
            idle(2000);
            assertEquals("built once for the cover", 1, (int) field(a.np, "reflBuilds"));
            android.graphics.Bitmap refl = (android.graphics.Bitmap) field(a.np, "reflBmp");
            assertTrue("a small bitmap (" + refl.getWidth() + "px wide)", refl.getWidth() <= 200);
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int x = a.np.getWidth() / 2, y = (int) (art.bottom + Ui.dp(12));
            int px = f.getPixel(x, y);
            f.recycle();
            assertTrue("the cover's green bottom mirrored right under it (" + Integer.toHexString(px) + ")", greenDominant(px));
            assertTrue("the phone player does not keep redrawing its background at rest", !animatesBackground(a));
            shot(a, "redesign_phone_reflection_always");

            // Android 12: no runtime shaders, the same cheap bitmap
            Glass.shadersOk = false;
            a.np.invalidate();
            android.graphics.Bitmap f12 = npFrame(a);
            int px12 = f12.getPixel(x, y);
            f12.recycle();
            assertEquals("the same reflection without shaders", Integer.toHexString(px), Integer.toHexString(px12));
            shot(a, "redesign_phone_android12");
            Glass.shadersOk = shaders;

            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            Player.track = LocalMusic.songs.get(1);
            Player.notifyAll0();
            for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
            idle(1000);
            for (int i = 0; i < 10; i++) npFrame(a).recycle();
            assertEquals("built once more for the next cover", 2, (int) field(a.np, "reflBuilds"));

            // (user 2026-12-01, "반사 기본으로": a tiny device-music cover is mirrored too, there is no Automatic any more)
            seedBitmap(LocalMusic.songs.get(2), banded(120, 0xFFB0207F, 0xFF16C60C));
            Player.track = LocalMusic.songs.get(2);
            Player.notifyAll0();
            for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
            idle(1000);
            assertEquals("a 120px cover is mirrored too", 1f, (float) field(a.np, "reflA"), 0.001f);
            shot(a, "redesign_phone_reflection_lowres");
            a.np.close(); idle(800);
        } finally {
            Glass.shadersOk = shaders;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            c.pause().stop().destroy();
        }
        // the side panel and the centred stage keep their moving background
        ActivityController<MainActivity> t = launch("w707dp-h700dp-420dpi");
        MainActivity b = t.get();
        try {
            playFirstSong(b);
            b.onMini(); idle(1000);
            assertTrue("side panel", b.np.isSide());
            // (round 2, user item C: the side panel uses the new layout, so its background is held still on the cover page)
            assertTrue("side panel: background held still on the cover page", !animatesBackground(b));
            b.np.expand(); idle(1000);
            assertTrue("stage 2", b.np.wide && panel(b) == 0);
            assertTrue("stage 2: moving background", animatesBackground(b));
        } finally {
            t.pause().stop().destroy();
        }
    }

    /**
     * The phone reflection (like the reference) stays visible behind the page dots and the title row and goes on behind
     * the controls. Since the Cider-style mirror (user 2026-12-01, "미러 상단 왜 빼냐고" / "이건 미러하니까 보기 좀 그런데"):
     * the full-bleed mirror is opaque the whole way down to the player's foot and darkens instead of fading out, so the
     * test checks that it is drawn down behind the transport, is there (bright) by the page dots' row and beside the title,
     * and is darker by the transport than right under the cover. (Before: the old mirror's opacity, 0.6 / 0.3 / gone.)
     */
    @Test public void reflectionReachesTheTitleRow() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", FOLDED}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").commit();
                a.np.reflectionChanged();
                seedBitmap(LocalMusic.songs.get(0), banded(640, 0xFFB0207F, 0xFF16C60C));
                playFirstSong(a);
                Player.playing = true;
                Player.stamp = android.os.SystemClock.elapsedRealtime();
                Player.notifyAll0();
                a.np.open(); idle(1000);
                npFrame(a).recycle();
                android.graphics.Bitmap rb = (android.graphics.Bitmap) field(a.np, "reflBmp");
                assertNotNull(n + ": a mirror", rb);
                assertSame(n + ": built for this cover", field(a.np, "artBmp"), field(a.np, "reflFor"));
                // (where drawImmRefl draws it: from the cover's bottom edge, the slots' way down scaled to the cover now)
                android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art"), slot = (android.graphics.RectF) field(a.np, "artBig");
                float immH = (float) field(a.np, "immReflH");
                float t = (float) Math.floor(art.bottom), len = Math.max(0f, (a.np.getHeight() - slot.bottom) * immH) * art.height() / slot.height();
                android.graphics.RectF dst = new android.graphics.RectF(art.left, t, art.right, t + len);
                View title = (View) field(a.np, "title"), play = (View) field(a.np, "play");
                float reflA = (float) field(a.np, "reflA");
                assertEquals(n + ": shown", 1f, reflA, 0.001f);
                assertTrue(n + ": drawn down behind the transport (" + dst + ", play " + play.getTop() + ".." + play.getBottom() + ")",
                        dst.bottom >= (play.getTop() + play.getBottom()) / 2f);
                float atEdge = mirrorLight(rb, dst, dst.top + 1f);
                float atDots = mirrorLight(rb, dst, dotsRow(a));
                float atTitle = mirrorLight(rb, dst, (title.getTop() + title.getBottom()) / 2f);
                float atPlay = mirrorLight(rb, dst, (play.getTop() + play.getBottom()) / 2f);
                assertTrue(n + ": there by the page dots' row (" + atDots + " of " + atEdge + ")", atDots >= atEdge * 0.45f);
                assertTrue(n + ": still there beside the title (" + atTitle + ")", atTitle > 0.05f);
                assertTrue(n + ": darker by the transport than under the cover (" + atPlay + " vs " + atEdge + ")", atPlay <= atEdge * 0.8f);
                if (n.equals("w393dp")) shot(a, "redesign_phone_reflection_reach");
                a.np.close(); idle(800);
            } finally {
                MainActivity.prefs(a).edit().remove("reflection").commit();
                c.pause().stop().destroy();
            }
        }
    }

    /** The full-bleed player's blurred background for {@code cover} (null: not made). */
    static android.graphics.Bitmap immBgOf(NowPlaying np, android.graphics.Bitmap cover) throws Exception {
        java.util.Map<?, ?> m = (java.util.Map<?, ?>) field(np, "imm");
        Object e = m.get(cover);
        return e == null ? null : (android.graphics.Bitmap) own(e, "bg");
    }

    /** Mean brightness (0..1, the brightest channel) of the reflection bitmap {@code b} drawn into {@code dst} at {@code y}. */
    static float mirrorLight(android.graphics.Bitmap b, android.graphics.RectF dst, float y) {
        if (y < dst.top || y >= dst.bottom) return 0f;
        int row = Math.min(b.getHeight() - 1, (int) ((y - dst.top) / dst.height() * b.getHeight()));
        float sum = 0f;
        for (int x = 0; x < b.getWidth(); x++) {
            int p = b.getPixel(x, row);
            sum += Math.max((p >> 16) & 0xFF, Math.max((p >> 8) & 0xFF, p & 0xFF)) / 255f;
        }
        return sum / b.getWidth();
    }

    /** Opacity of the reflection bitmap {@code b}, drawn into {@code dst}, at height {@code y} (0 outside it). */
    static float mirrorAlpha(android.graphics.Bitmap b, android.graphics.RectF dst, float y) {
        if (y < dst.top || y >= dst.bottom) return 0f;
        int row = Math.min(b.getHeight() - 1, (int) ((y - dst.top) / dst.height() * b.getHeight()));
        return ((b.getPixel(b.getWidth() / 2, row) >>> 24) & 0xFF) / 255f;
    }

    /**
     * Paused, the full-bleed phone cover stays edge to edge with square corners (no inset rounded card), even with
     * "shrink when paused" on (its default), in both styles (round 2: the G phone player uses the full-bleed layout too).
     */
    @Test public void pausedPhoneCoverStaysEdgeToEdge() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().remove("shrink_paused").commit();
            seedBitmap(LocalMusic.songs.get(0), solid(640, 640, 0xFF16C60C));
            playTrack(LocalMusic.songs.get(0), 20_000);
            assertTrue("paused", !Player.playing);
            a.np.open(); idle(1500);
            int W = a.np.getWidth();
            android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            assertTrue("paused: the cover still fills the top edge to edge " + art + " (slot " + slot + ")",
                    art.left <= 0.5f && art.top <= (float) field(a.np, "topBandH") + Ui.statusInset + 0.5f && art.right >= W - 0.5f && Math.abs(art.bottom - slot.bottom) <= 1f);
            for (int[] p : new int[][]{{1, (int) art.bottom - 2}, {W - 2, (int) art.bottom - 2}}) {
                int px = f.getPixel(p[0], p[1]);
                assertTrue("square bottom corner at " + p[0] + "," + p[1] + " (" + Integer.toHexString(px) + ")", greenDominant(px));
            }
            f.recycle();
            shot(a, "redesign_phone_paused");
            a.np.close(); idle(800);

            a.np.open(); idle(1500);
            android.graphics.Bitmap fg = npFrame(a);
            android.graphics.RectF slotG = (android.graphics.RectF) field(a.np, "artBig");
            android.graphics.RectF artG = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            assertTrue("G phone: edge to edge when paused " + artG + " (slot " + slotG + ")",
                    artG.left <= 0.5f && artG.top <= (float) field(a.np, "topBandH") + Ui.statusInset + 0.5f && artG.right >= W - 0.5f && Math.abs(artG.bottom - slotG.bottom) <= 1f);
            for (int[] p : new int[][]{{1, (int) artG.bottom - 2}, {W - 2, (int) artG.bottom - 2}}) {
                int px = fg.getPixel(p[0], p[1]);
                assertTrue("G phone: square bottom corner at " + p[0] + "," + p[1] + " (" + Integer.toHexString(px) + ")", greenDominant(px));
            }
            fg.recycle();
            a.np.close(); idle(800);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * The full-bleed phone player names the output on the strip's top line, in place of "Playing from" (user 2026-12-01
     * 11:30, "출력 기기이름 안잘리고 플레이리스트 이름도 안잘릴 방법", picked 2026-12-02; it was beside the icon, 96dp at most,
     * U1 3.3). On this phone's own speaker the line says "Playing from"; the icon alone stays at the right end, the
     * playlist's line takes the whole room up to it, both lines scroll when too long, and a tap on the name opens the
     * device menu like the icon.
     */
    @Test public void phoneOutputNameIsInTheStrip() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.np.open(); idle(1200);
            View chip = (View) field(a.np, "chip"), out = (View) field(a.np, "outBtn");
            TextView name = (TextView) field(a.np, "outName"), label = (TextView) field(a.np, "fromLabel");
            TextView from = (TextView) field(a.np, "fromName");
            assertTrue("no output chip under the progress bar", !chip.isShown());
            assertTrue("the output icon in the strip", out.isShown());
            // (user 2026-12-03 01:02 KST, "연결 없을때는 이 휴대폰이라고 띄워줘 ... 재생 디바이스 텍스트 나오면 지금재생중
            // 글자가 사라짐": this phone's speaker is named beside the icon too, and "Playing from" stays on the top line)
            from.setText("Mix");
            relayout(a);
            String pf = a.getString(R.string.np_playing_from);
            assertTrue("this phone named beside the icon", name.isShown() && a.getString(R.string.this_phone).contentEquals(name.getText()));
            assertEquals("\"Playing from\" stays", pf, label.getText().toString());
            assertTrue("the top line shown", label.isShown());
            assertTrue("the name on the playlist's line", Math.abs((name.getTop() + name.getBottom()) / 2 - (from.getTop() + from.getBottom()) / 2) <= Ui.dp(3));
            // (user 12-03 "정렬 깨짐": the icon on that line with its name, and the count on the playlist's baseline)
            assertTrue("the icon on the playlist's line", Math.abs((out.getTop() + out.getBottom()) / 2 - (from.getTop() + from.getBottom()) / 2) <= Ui.dp(3));
            View count = (View) field(a.np, "fromCount");
            if (count.getVisibility() == View.VISIBLE)
                assertEquals("the count on the playlist's baseline", from.getTop() + from.getBaseline(), count.getTop() + count.getBaseline(), 1);
            // (user 2026-12-03, "디바이스 이름과 아이콘 사이 간격 조금 좁히기": into the icon's padding)
            assertEquals("the name close to the icon", out.getLeft() + Ui.dp(NowPlaying.STRIP_OUT_INTO_ICON_DP), name.getRight(), 1);
            assertTrue("the name chip still known", a.getString(R.string.this_phone).contentEquals(((TextView) field(a.np, "chipText")).getText()));
            java.lang.reflect.Method set = NowPlaying.class.getDeclaredMethod("setOutputName", String.class);
            set.setAccessible(true);
            // another output too long for the playlist's line: after "Playing from" on the top line
            Player.outputForTests = "Galaxy Buds4 Pro with a very long name";
            set.invoke(a.np, "Galaxy Buds4 Pro with a very long name");
            from.setText("A playlist with a rather long name of its own");
            relayout(a);
            assertEquals("the name after \"Playing from\" on the top line", pf + " · Galaxy Buds4 Pro with a very long name", label.getText().toString());
            assertTrue("the top line shown", label.isShown());
            assertTrue("no name beside the icon", !name.isShown());
            assertTrue("above the playlist's line", label.getBottom() <= from.getTop() + 1 && label.getLeft() == from.getLeft());
            assertTrue("clear of the icon", label.getRight() <= out.getLeft() + 1 && from.getRight() <= out.getLeft() + 1);
            for (TextView tv : new TextView[]{label, from}) {
                assertEquals("too long: it scrolls", android.text.TextUtils.TruncateAt.MARQUEE, tv.getEllipsize());
                assertTrue("scrolling on", tv.isSelected() && tv.getLineCount() <= 1);
            }
            int col = label.getCurrentTextColor();
            if (Ui.dark) assertTrue("light text (" + Integer.toHexString(col) + ")", ((col >> 8) & 0xFF) > 0xC0);
            else assertTrue("dark text on the light strip (" + Integer.toHexString(col) + ")", ((col >> 8) & 0xFF) < 0x40);
            shot(a, "u1_phone_output_name");
            // a short name that fits beside the playlist's: on its line at the right, "Playing from" above
            Player.outputForTests = "Buds";
            set.invoke(a.np, "Buds");
            from.setText("Mix");
            relayout(a);
            assertTrue("short: on one line", (boolean) field(a.np, "stripOneLine"));
            assertTrue("the name at the right", name.isShown() && "Buds".contentEquals(name.getText()));
            assertTrue("\"Playing from\" still on top", label.isShown() && pf.contentEquals(label.getText()));
            assertTrue("on the playlist's line, right of it", Math.abs((name.getTop() + name.getBottom()) / 2 - (from.getTop() + from.getBottom()) / 2) <= Ui.dp(3)
                    && name.getLeft() >= from.getLeft() + (int) from.getPaint().measureText("Mix"));
            assertTrue("clear of the icon's glyph", name.getRight() <= out.getLeft() + Ui.dp(NowPlaying.STRIP_OUT_INTO_ICON_DP) + 1);
            shot(a, "u1_phone_output_name_one_line");
            a.np.close(); idle(800);
        } finally {
            Player.outputForTests = null;
            c.pause().stop().destroy();
        }
    }

    /**
     * The phone player stops redrawing its moving background only on the cover page (the cover and its reflection cover
     * it). On the lyrics and queue pages, where the cover is a thumbnail and the background shows, it keeps moving.
     */
    @Test public void phoneBackgroundMovesOnTheLyricsAndQueuePages() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.np.open(); idle(1000);
            assertTrue("cover page: still", !animatesBackground(a));
            ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
            assertEquals(1, panel(a));
            assertTrue("lyrics page: moving background", animatesBackground(a));
            ((View) field(a.np, "fromName")).performClick(); idle(900);
            assertEquals(2, panel(a));
            assertTrue("queue page: moving background", animatesBackground(a));
            ((View) field(a.np, "fromName")).performClick(); idle(900);
            // (round 2, user item M: the queue is a sheet over the page it was raised from, and goes down onto it)
            assertEquals("the queue sheet goes down onto the lyrics page", 1, panel(a));
            ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
            assertEquals(0, panel(a));
            assertTrue("back on the cover page: still again", !animatesBackground(a));
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** A Spotify song (like / more shown) with a seeded cover, playing. */
    static Player.Track playSpotifySong(MainActivity a, String name) throws Exception {
        Player.Track t = new Player.Track();
        t.id = "sp:" + name; t.uri = "spotify:track:" + name.replace(' ', '_'); t.name = name; t.artist = "Prism Band";
        t.album = "Fixture Album"; t.art = "test:art/" + name; t.artSmall = "test:art/small/" + name; t.duration = 201_000L;
        seedArt(t);
        Player.track = t;
        Player.playing = true;
        Player.progress = 61_000L;
        Player.stamp = android.os.SystemClock.elapsedRealtime();
        Player.notifyAll0();
        for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
        idle(300);
        return t;
    }

    /**
     * The portrait phone player of the default style: the cover fills the top edge to edge (behind the status bar), the
     * controls below it, the "playing from" strip at the bottom; everything inside the window and nothing on top of
     * anything else.
     */
    static void assertBleedLayout(String where, MainActivity a) throws Exception {
        // (the player's content: the whole window on a phone, the panel at the right in the tablet side panel; the views
        // and the slots are in its coordinates, the drawn cover and the frame in the player's, X0 further right)
        View content = (View) field(a.np, "content");
        int X0 = content.getLeft(), W = content.getWidth(), H = content.getHeight();
        assertEquals(where + ": the player's content fills its height", a.np.getHeight(), H);
        assertTrue(where + ": full-bleed layout", (boolean) field(a.np, "fullBleed"));
        android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
        // (round 2, user item G: the status-bar wash and the top mirror band sit above the cover, which starts below
        // them; on a short window the cover is a whole square with blurred gutters beside it instead of a heavy crop)
        float washH = (float) field(a.np, "washH"), bandH = (float) field(a.np, "topBandH");
        boolean gutters = (boolean) field(a.np, "gutters");
        // (user 2026-12-02, "공간이 정말 없을땐 상단바까지 앨범아트 표시": on a short cover-class screen with no room for
        // a whole-width cover and the least reflection, the cover starts at the top, no wash and no band above it)
        if (Ui.cover() && washH == 0f) {
            assertEquals(where + ": no top band over a cover at the top", 0f, bandH, 0.5f);
            assertEquals(where + ": the cover at the top " + slot, 0f, slot.top, 0.5f);
        } else {
        assertEquals(where + ": the wash is the status bar's height", Ui.statusInset, washH, 0.5f);
        assertEquals(where + ": cover slot under the wash and the top band " + slot, Ui.statusInset + bandH, slot.top, 0.5f);
        }
        if (gutters) {
            assertEquals(where + ": with gutters the cover is a whole square " + slot, slot.width(), slot.height(), 1f);
            assertEquals(where + ": centred between the gutters " + slot, W / 2f, slot.centerX(), 1f);
        } else {
            assertTrue(where + ": cover slot across the width " + slot, slot.left == 0 && slot.right == W);
            assertTrue(where + ": cropped by 12% at most " + slot, slot.height() >= slot.width() * 0.88f - 1f);
        }
        drawFrame(a);
        android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
        assertEquals(where + ": cover drawn at its slot " + art, slot.top, art.top, 0.5f);
        // (user 2026-12-02, Spotify's layout: one + (like and add) where ⋮ was, ⋮ at the top, shuffle / repeat at the transport's ends; ♡ gone)
        String[] names = {"title", "artist", "plus", "more", "seek", "elapsed", "remain", "shuffleBtn", "prev", "play", "next", "repeatBtn",
                "outBtn", "fromName"};
        // (user 2026-12-01: the strip's ☰ is gone (its text opens the queue) and + is in the … menu)
        for (String f : new String[]{"queueBtn", "addBtn"}) {
            assertTrue(where + ": no " + f + " on the strip", ((View) field(a.np, f)).getVisibility() == View.GONE);
        }
        List<android.graphics.RectF> boxes = new java.util.ArrayList<>();
        for (String f : names) {
            View v = (View) field(a.np, f);
            assertTrue(where + ": " + f + " shown", v.isShown() && v.getAlpha() > 0.99f);
            android.graphics.RectF r = boxOf(v);
            assertTrue(where + ": " + f + " inside the window " + r, r.left >= 0 && r.top >= 0 && r.right <= W && r.bottom <= H);
            for (int k = 0; k < boxes.size(); k++) {
                assertTrue(where + ": " + f + " " + r + " does not cover " + names[k] + " " + boxes.get(k), !android.graphics.RectF.intersects(r, boxes.get(k)));
            }
            boxes.add(r);
        }
        View pill = (View) field(a.np, "actionPill");
        for (String f : new String[]{"outBtn", "fromName"}) {
            View b = (View) field(a.np, f);
            assertTrue(where + ": the strip lies behind " + f, pill.getTop() < b.getTop());
            assertTrue(where + ": " + f + " clear of the gesture bar (bottom " + b.getBottom() + ")", b.getBottom() <= H - Ui.navInset - Ui.dp(6));
        }
        assertTrue(where + ": the strip is as wide as the window", pill.getWidth() >= W && pill.isShown());
        for (String f : new String[]{"prev", "play", "next"}) assertNotNull(f, field(a.np, f));
        // (user 2026-12-01, "플레이어 버튼 뒤 동그란 배경 삭제": no round backgrounds behind prev / play / next any more;
        // was round 2, G style: set and drawn. Removed-feature cleanup, see PROGRESS)
        for (String f : new String[]{"prev", "play", "next"}) assertTrue(where + ": " + f + " has no round background", ((View) field(a.np, f)).getBackground() == null);
        assertTrue(where + ": a large play button", ((View) field(a.np, "play")).getWidth() >= Ui.dp(56));
        for (String f : new String[]{"lyricsBtn", "vol", "star"}) assertTrue(where + ": " + f + " not on this layout", !((View) field(a.np, f)).isShown());
        int icon = ((Icons.IconView) field(a.np, "plus")).icon;
        assertTrue(where + ": + (or a check once liked) for like and add", icon == Icons.PLUS || icon == Icons.CHECK);

        // the arrangement (requirements 1, 2, 6): the cover edge to edge with square corners, then from the top down
        // the live lyric line, title over artist across the row, the thin progress bar with the times, like / prev /
        // play / next / more in a row, the strip (U1 4.1)
        if (!gutters) assertTrue(where + ": cover drawn edge to edge " + art, art.left <= X0 + 0.5f && art.right >= X0 + W - 0.5f);
        else assertTrue(where + ": cover drawn between the gutters " + art, Math.abs(art.left - X0 - slot.left) <= 0.5f && Math.abs(art.right - X0 - slot.right) <= 0.5f);
        android.graphics.Bitmap f = npFrame(a);
        // (user 2026-12-02, "미러를 쪽 남기지 않아도 될거같은데... 플래토 아래로 비쳐보이잖어": the cover's foot may run under
        // the lyric line and the card now; the corners are checked at its top)
        // (against a point just inside the corner: the covers here are gradients, the middle of the row is another colour)
        int corner = f.getPixel((int) Math.ceil(art.left) + 1, (int) art.top + 2), inside = f.getPixel((int) Math.ceil(art.left) + Ui.dp(8), (int) art.top + Ui.dp(8));
        f.recycle();
        assertTrue(where + ": square corners (" + Integer.toHexString(corner) + " vs " + Integer.toHexString(inside) + ")", near(corner, inside, 24));
        View title = (View) field(a.np, "title"), artist = (View) field(a.np, "artist"), star = (View) field(a.np, "star"), more = (View) field(a.np, "more");
        View seek = (View) field(a.np, "seek"), elapsed = (View) field(a.np, "elapsed"), remain = (View) field(a.np, "remain");
        View prev = (View) field(a.np, "prev"), play = (View) field(a.np, "play"), next = (View) field(a.np, "next"), line = (View) field(a.np, "nowLine");
        // (user 2026-12-02 "앨범 최대로 보여줘" / "플래토 아래로 비쳐보이잖어": on a short window the cover's foot runs
        // under the card; the controls never start over its top half)
        assertTrue(where + ": the controls start below the cover or over its foot (" + title.getTop() + ", slot " + slot + ")",
                title.getTop() >= slot.bottom || title.getTop() >= slot.centerY());
        assertTrue(where + ": no page dots (U1 4.4)", !hasField(a.np, "dots"));
        // (the glass card (plateau) is always on since user 2026-12-01 "플래토 이제 옵션이 아니라 기본으로": it starts 16dp
        // above the title and the line ends 8dp above it, "노래가사 미리보기 겹침": right above the card, 24dp above the title)
        assertTrue(where + ": the lyric line's row ends right above the card over the title (" + line.getBottom() + " vs " + title.getTop() + ")",
                line.getBottom() <= title.getTop() - Ui.dp(where.startsWith("side") ? 13 : 16) && line.getBottom() >= title.getTop() - Ui.dp(24 + 20));
        // (user 2026-12-03, "컨트롤을 위해 플래토 키우는거 ... 너무 두껍고": in the split's side panel the card's padding over
        // the title is 7dp instead of 10, so the line ends 3dp closer to the title there)
        assertTrue(where + ": title and artist on the left", title.getLeft() < W / 4 && artist.getLeft() < W / 4);
        assertTrue(where + ": artist under the title", artist.getTop() >= title.getTop() + title.getHeight() / 2);
        int rowTop = title.getTop(), rowBottom = artist.getBottom(), rowMid = (rowTop + rowBottom) / 2;
        // (user 2026-12-02, agreed layout: add at the left end of the transport row, like at its right end, more (⋮) at
        // the card's top right on the title's row; the title and artist stop short of it; touch targets 48dp, 8dp or
        // more beside prev / next)
        // (user 2026-12-02, Spotify's layout: one + (like and add) where ⋮ was, ⋮ at the top, shuffle / repeat at the transport's ends; ♡ gone)
        View plus = (View) field(a.np, "plus"), shuf = (View) field(a.np, "shuffleBtn"), rept = (View) field(a.np, "repeatBtn");
        assertTrue(where + ": title short of +", title.getRight() <= plus.getLeft() + Ui.dp(12));
        assertTrue(where + ": + on the title's row", plus.getTop() < title.getBottom() && plus.getBottom() > title.getTop());
        assertTrue(where + ": + at the right margin", plus.getRight() >= W - Ui.dp(24) - 1);
        assertTrue(where + ": + 48dp", plus.getWidth() >= Ui.dp(48) && plus.getHeight() >= Ui.dp(48));
        assertTrue(where + ": ⋮ at the top right, under the status bar " + boxOf(more), more.getRight() >= W - Ui.dp(16) - 1
                && more.getTop() >= Ui.statusInset && more.getBottom() <= Ui.statusInset + Ui.dp(64));
        int ctrlMid = (play.getTop() + play.getBottom()) / 2;
        for (View v : new View[]{shuf, rept}) assertTrue(where + ": shuffle / repeat on the transport row", Math.abs((v.getTop() + v.getBottom()) / 2 - ctrlMid) <= Ui.dp(2));
        assertTrue(where + ": shuffle at the left end", shuf.getLeft() <= Ui.dp(24) && shuf.getLeft() >= 0);
        assertTrue(where + ": repeat at the right end", rept.getRight() >= W - Ui.dp(24) && rept.getRight() <= W);
        assertTrue(where + ": shuffle 8dp from prev", prev.getLeft() - shuf.getRight() >= Ui.dp(8) - 1);
        assertTrue(where + ": repeat 8dp from next", rept.getLeft() - next.getRight() >= Ui.dp(8) - 1);
        // U1 3.3: the quality badge (when there is one) in the middle of the times row, no output chip there
        View badge = (View) field(a.np, "audioBadge");
        if (badge.isShown()) {
            assertEquals(where + ": badge centred", W / 2f, (badge.getLeft() + badge.getRight()) / 2f, 1.5f);
            assertTrue(where + ": badge between the times", badge.getLeft() >= elapsed.getRight() && badge.getRight() <= remain.getLeft());
        }
        assertTrue(where + ": no output chip in the phone layout", !((View) field(a.np, "chip")).isShown());
        assertTrue(where + ": the progress bar under the artist", seek.getTop() >= artist.getBottom() - Ui.dp(2));
        Field thin = seek.getClass().getDeclaredField("thin");
        thin.setAccessible(true);
        assertTrue(where + ": the G wave progress bar", !thin.getBoolean(seek));
        assertTrue(where + ": the times under the bar, at its ends", elapsed.getTop() >= seek.getTop() + seek.getHeight() / 2
                && remain.getTop() >= seek.getTop() + seek.getHeight() / 2 && elapsed.getLeft() < W / 4 && remain.getRight() > W * 3 / 4);
        int cy = (play.getTop() + play.getBottom()) / 2;
        assertTrue(where + ": the transport under the times", play.getTop() >= Math.max(elapsed.getBottom(), remain.getBottom()) - Ui.dp(4));
        assertTrue(where + ": prev / play / next in a row", prev.getRight() <= play.getLeft() && play.getRight() <= next.getLeft()
                && Math.abs((prev.getTop() + prev.getBottom()) / 2 - cy) <= 2 && Math.abs((next.getTop() + next.getBottom()) / 2 - cy) <= 2
                && Math.abs(play.getLeft() + play.getRight() - W) <= Ui.dp(2));
        assertTrue(where + ": the strip under the transport", pill.getTop() >= play.getBottom());
    }

    @Test public void phonePlayerCoverFillsTheTop() throws Exception {
        for (String q : new String[]{FOLDED, "w393dp-h852dp-xxhdpi", "w412dp-h659dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            try {
                playSpotifySong(a, "Glass Rain");
                a.np.open(); idle(1000);
                assertBleedLayout(n, a);
                shot(a, "redesign_phone_" + n);
                if (n.equals("w393dp") || n.equals("w369dp")) {
                    int st = Ui.statusInset, nav = Ui.navInset;
                    Ui.statusInset = Ui.dp(32); Ui.navInset = Ui.dp(24);
                    try {
                        ((View) field(a.np, "content")).requestLayout(); idle(300);
                        assertBleedLayout(n + " with system bars", a);
                        // (round 2, user item G) the Fold6 cover screen has room for the whole top stack: the cover
                        // starts at three status-bar heights (wash, then a band twice as tall)
                        // (user 2026-12-01: the band follows the room left over, NowPlaying.autoTopBand, at most 3 status bars)
                        if (n.equals("w369dp")) {
                            float bandH = (float) field(a.np, "topBandH");
                            assertTrue(n + ": the automatic band (" + bandH + ")", bandH > 0f);
                            assertEquals(n + ": cover under the wash and the band", Ui.statusInset + bandH, ((android.graphics.RectF) field(a.np, "artBig")).top, 0.5f);
                        }
                        shot(a, "redesign_phone_insets_" + n);
                    } finally {
                        Ui.statusInset = st; Ui.navInset = nav;
                        ((View) field(a.np, "content")).requestLayout(); idle(300);
                    }
                }
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    private static boolean capsuleOn(MainActivity a, int i) throws Exception {
        Object pill = field(a.np, "actionPill");
        Field sf = pill.getClass().getDeclaredField("actSprings");
        sf.setAccessible(true);
        Ui.Spring sp = ((Ui.Spring[]) sf.get(pill))[i];
        return sp.value > 0.5f;
    }

    /** An upward swipe on the player from (x, y). */
    private static void flingUp(MainActivity a, float x, float y) {
        long t = android.os.SystemClock.uptimeMillis();
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        for (int i = 1; i <= 6; i++) {
            a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + i * 12, android.view.MotionEvent.ACTION_MOVE, x, y - i * Ui.dpf(18), 0));
        }
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 90, android.view.MotionEvent.ACTION_UP, x, y - 6 * Ui.dpf(18), 0));
        idle(900);
    }

    /**
     * The strip at the bottom of the phone player says where the song plays from (the album / playlist and its song count
     * when known) and holds add, lyrics and output buttons. Tapping where it plays from, or swiping the strip up, shows the
     * queue.
     */
    @Test public void bottomStripShowsWhereItPlaysFrom() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            List<Player.Track> ten = new java.util.ArrayList<>(LocalMusic.songs.subList(0, 10));
            try { LocalMusic.play(ten, 0, "lalbum:5", "Fixture Album"); } catch (Throwable ignored) {}
            if (Player.track == null) playFirstSong(a);
            // (no real playback here: say it plays, so the cover is not shrunk for "paused")
            Player.playing = true;
            Player.stamp = android.os.SystemClock.elapsedRealtime();
            Player.notifyAll0();
            idle(300);
            a.np.open(); idle(1000);
            TextView label = (TextView) field(a.np, "fromLabel"), name = (TextView) field(a.np, "fromName"), count = (TextView) field(a.np, "fromCount");
            assertEquals(a.getString(R.string.np_playing_from), label.getText().toString());
            assertEquals("Fixture Album", name.getText().toString());
            assertTrue("count shown", count.isShown());
            assertEquals("10", count.getText().toString());
            assertEquals(a.getResources().getString(R.string.n_tracks, 10), String.valueOf(count.getContentDescription()));
            assertBleedLayout("strip", a);
            shot(a, "redesign_phone_strip_w393dp");

            // no source title and no album size: the album's name, no count
            Player.playingSourceTitle = null;
            Player.notifyAll0(); idle(300);
            assertEquals(Player.track.album, name.getText().toString());
            assertTrue("no count", count.getVisibility() == View.GONE);

            name.performClick(); idle(900);
            assertEquals("where it plays from shows the queue", 2, panel(a));
            assertPanelShown("queue", a);
            shot(a, "redesign_phone_queue_w393dp");
            name.performClick(); idle(900);
            assertEquals("and hides it again", 0, panel(a));

            // (user 2026-12-01: the ☰ is gone, the text above is the way to the queue; + went into the … menu)
            assertTrue("no ☰ on the strip", ((View) field(a.np, "queueBtn")).getVisibility() == View.GONE);
            assertTrue("no + on the strip", ((View) field(a.np, "addBtn")).getVisibility() == View.GONE);
            name.performClick(); settle();
            assertTrue("the text: the queue, not the song info", panel(a) == 2 && !(boolean) field(a.np, "sheetInfo"));
            a.onBackPressed(); settle();
            assertEquals(0, panel(a));

            ((View) field(a.np, "more")).performClick(); idle(600);
            GlassMenu menu = glassMenu(a);
            assertNotNull("… opens a menu", menu);
            // (user 2026-12-02, "추가 버튼은 더보기에서 독립해서": add is its own button on the card, not in the … menu)
            assertNull("add is not in the … menu", findText(menu, a.getString(R.string.upl_add_track)));
            menu.dismiss(); idle(600);
            ((View) field(a.np, "plus")).performClick(); idle(600);
            GlassMenu addMenu = glassMenu(a);
            assertNotNull("+ opens the add menu", addMenu);
            assertNotNull("add to the shared playlist", findText(addMenu, a.getString(R.string.upl_add_track)));
            addMenu.dismiss(); idle(600);

            ((View) field(a.np, "outBtn")).performClick(); idle(600);
            assertTrue("output button with device music: still open, no crash", a.np.isOpen());
            GlassMenu m2 = glassMenu(a);
            if (m2 != null) { m2.dismiss(); idle(600); }

            // swipe the strip up: the queue (from a blank part of the strip and from the cover thumbnail)
            View art = (View) field(a.np, "fromArt");
            float y = (art.getTop() + art.getBottom()) / 2f;
            flingUp(a, a.np.getWidth() / 2f, y);
            assertEquals("strip swiped up: queue", 2, panel(a));
            // (round 2, user item M: the strip grows into the queue sheet, which springs all the way up)
            assertEquals("strip swiped up: the sheet is up", 1f, sheetK(a), 0.001f);
            a.onBackPressed(); idle(900);
            assertEquals(0, panel(a));
            flingUp(a, (art.getLeft() + art.getRight()) / 2f, y);
            assertEquals("swiped up from the thumbnail: queue", 2, panel(a));
            assertEquals("swiped up from the thumbnail: the sheet is up", 1f, sheetK(a), 0.001f);
            assertTrue("still open", a.np.isOpen());
        } finally {
            Player.playingSourceTitle = null; Player.playingSourceUri = null; Player.playingSourceCount = -1;
            // (LocalMusic.play kept its queue even though Robolectric cannot open the songs: leave none for later tests)
            LocalMusic.queue.clear(); LocalMusic.original.clear();
            c.pause().stop().destroy();
        }
    }

    /** A finger drag on the player from (x0, y0) to (x1, y1) over {@code ms}, then lifted. */
    static void drag(MainActivity a, float x0, float y0, float x1, float y1, long ms) {
        long t = android.os.SystemClock.uptimeMillis();
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x0, y0, 0));
        int n = 12;
        for (int i = 1; i <= n; i++) {
            float f = i / (float) n;
            a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + ms * i / n, android.view.MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, 0));
        }
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + ms + 8, android.view.MotionEvent.ACTION_UP, x1, y1, 0));
        idle(900);
    }

    static float mode(MainActivity a) throws Exception { return (float) field(a.np, "mode"); }

    /** Device songs 1..3 queued, the second playing: a swipe has a song on either side (U1 4.4). */
    static void queueThreeSongs(MainActivity a) {
        LocalMusic.queue.clear();
        for (int i = 0; i < 3; i++) LocalMusic.queue.add(LocalMusic.songs.get(i));
        LocalMusic.index = 1;
        Player.track = LocalMusic.songs.get(1);
        Player.notifyAll0();
        for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
        idle(300);
    }

    static float swipeX(MainActivity a) throws Exception { return (float) field(a.np, "swipeX"); }

    /** Where the page dots' row was (the player's coordinates): the mirror holds its strength down to there. */
    static float dotsRow(MainActivity a) throws Exception {
        return ((View) field(a.np, "content")).getTop() + (float) field(a.np, "dotsY0");
    }

    static boolean hasField(Object o, String name) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { k.getDeclaredField(name); return true; } catch (NoSuchFieldException ignored) {}
        }
        return false;
    }

    static float lyricsManual(MainActivity a) throws Exception {
        Object l = field(a.np, "lyrics");
        Field mf = l.getClass().getDeclaredField("manual");
        mf.setAccessible(true);
        return mf.getFloat(l);
    }

    /**
     * U1 4.4. Phone player: a swipe on the cover to the left asks for the next song, to the right for the previous one
     * (also past 3 s into the song, where ⏮ starts it again); the cover follows the finger, with the song coming in
     * beside it. Under the threshold it springs back. A swipe on the progress bar scrubs; on the lyrics page and the
     * queue a sideways swipe does nothing; the lyrics still scroll; a swipe down still closes the player.
     */
    @Test public void swipeCoverChangesTheSong() throws Exception {
        // (a swipe really plays the next song on the device player: give Robolectric's MediaPlayer a song to know)
        org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider(ds -> new org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(200_000, 0));
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", FOLDED}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            try {
                seedArt(LocalMusic.songs.get(0));
                seedArt(LocalMusic.songs.get(1));
                playFirstSong(a);
                a.np.open(); idle(1000);
                queueThreeSongs(a);
                drawFrame(a);
                int W = a.np.getWidth();
                android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                float cy = art.centerY();

                drag(a, W * 0.8f, cy, W * 0.2f, cy, 160);
                assertEquals(n + ": swiped left: the next song", 2, LocalMusic.index);
                assertEquals(n + ": still the cover page", 0, panel(a));
                idle(3200);
                assertEquals(n + ": the cover is back in its place", 0f, swipeX(a), 0.5f);

                queueThreeSongs(a);
                Player.progress = 60_000; Player.stamp = android.os.SystemClock.elapsedRealtime();
                drag(a, W * 0.2f, cy, W * 0.8f, cy, 160);
                assertEquals(n + ": swiped right past 3 s: the previous song, not this one again", 0, LocalMusic.index);
                idle(3200);

                queueThreeSongs(a);
                drag(a, W * 0.6f, cy, W * 0.45f, cy, 1200);
                assertEquals(n + ": a short slow drag changes nothing", 1, LocalMusic.index);
                assertEquals(n + ": and springs back", 0f, swipeX(a), 0.5f);
                drag(a, W * 0.75f, cy, W * 0.55f, cy, 60);
                assertEquals(n + ": a short fast flick changes the song", 2, LocalMusic.index);
                idle(3200);

                // half way: the cover follows the finger, the song coming in beside it; let go: back in place
                queueThreeSongs(a);
                long t = android.os.SystemClock.uptimeMillis();
                a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, W * 0.8f, cy, 0));
                for (int i = 1; i <= 10; i++) a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + i * 60, android.view.MotionEvent.ACTION_MOVE, W * (0.8f - 0.025f * i), cy, 0));
                idle(50);
                assertTrue(n + ": the finger has the cover", (boolean) field(a.np, "paging"));
                // (it takes the cover from where the swipe is recognised, past one and a half touch slops)
                float sx = swipeX(a);
                assertTrue(n + ": it follows the finger (" + sx + ")", sx <= -W * 0.15f && sx >= -W * 0.25f - 1f);
                if (n.equals("w393dp")) shot(a, "u1_phone_swipe_mid_" + n);
                if (n.equals("w393dp")) {
                    // (user 2026-12-01: the song coming in showed only its blurred background) a cover of its own colour:
                    // where it is drawn shows in the picture
                    seedSolidArt(LocalMusic.songs.get(2), 0xFF16A34A);
                    a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 700, android.view.MotionEvent.ACTION_CANCEL, W * 0.55f, cy, 0));
                    idle(900);
                    queueThreeSongs(a);
                    t = android.os.SystemClock.uptimeMillis();
                    a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, W * 0.9f, cy, 0));
                    for (int i = 1; i <= 10; i++) a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + i * 60, android.view.MotionEvent.ACTION_MOVE, W * (0.9f - 0.025f * i), cy, 0));
                    idle(50);
                    drawFrame(a);
                    shot(a, "u1_phone_swipe_mid_green_" + n);
                    android.graphics.Bitmap f = npFrame(a);
                    int inX = Math.round(W + swipeX(a) + Math.min(W * 0.1f, -swipeX(a) / 2f));
                    if (inX < W) {
                        int px = f.getPixel(Math.min(W - 1, inX), Math.round(art.top + art.height() * 0.5f));
                        assertTrue(n + ": the incoming song's cover is drawn where it comes in (" + Integer.toHexString(px) + ")",
                                android.graphics.Color.green(px) > 120 && android.graphics.Color.red(px) < 80);
                    }
                }
                a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 700, android.view.MotionEvent.ACTION_CANCEL, W * 0.55f, cy, 0));
                idle(900);
                assertEquals(n + ": let go short of the threshold: the same song", 1, LocalMusic.index);
                assertEquals(n + ": in its place", 0f, swipeX(a), 0.5f);

                // the seek bar scrubs, it does not change the song
                View seek = (View) field(a.np, "seek");
                float sy = seek.getTop() + seek.getHeight() / 2f;
                drag(a, seek.getLeft() + seek.getWidth() * 0.8f, sy, seek.getLeft() + seek.getWidth() * 0.2f, sy, 160);
                assertEquals(n + ": seek drag changes no song", 1, LocalMusic.index);
                // nor do the controls under the cover
                View play = (View) field(a.np, "play");
                float py = play.getTop() + play.getHeight() / 2f;
                drag(a, W * 0.8f, py, W * 0.2f, py, 160);
                assertEquals(n + ": a swipe on the controls changes no song", 1, LocalMusic.index);

                // the lyrics page: no sideways swipe; the lyrics scroll up and down
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(1, panel(a));
                android.graphics.RectF pane = (android.graphics.RectF) field(a.np, "panelRect");
                drag(a, W * 0.2f, pane.centerY(), W * 0.8f, pane.centerY(), 160);
                assertEquals(n + ": a swipe on the lyrics does not go back to the cover", 1, panel(a));
                drag(a, W * 0.8f, pane.centerY(), W * 0.2f, pane.centerY(), 160);
                assertEquals(n + ": nor change the song", 1, LocalMusic.index);
                if (n.equals("w393dp")) shot(a, "u1_phone_lyrics_page_" + n);
                float m0 = lyricsManual(a);
                drag(a, W * 0.5f, pane.centerY() + Ui.dp(80), W * 0.52f, pane.centerY() - Ui.dp(80), 300);
                assertTrue(n + ": vertical drag scrolls the lyrics (" + m0 + " -> " + lyricsManual(a) + ")", lyricsManual(a) != m0);
                assertEquals(n + ": and stays on them", 1, panel(a));
                assertTrue(n + ": player not closed", a.np.isOpen());
                // (U1 3.6: back leaves the lyrics for the cover page, the player stays open)
                a.onBackPressed(); idle(900);
                assertEquals(n + ": back: the cover page", 0, panel(a));
                assertTrue(n + ": still open", a.np.isOpen());

                // the queue: no swipe
                ((View) field(a.np, "fromName")).performClick(); idle(900);
                assertEquals(2, panel(a));
                // (on the sheet's header: a sideways drag along one of its rows is that row's tap, as anywhere in Android)
                // (user 2026-12-01: the strip's text is now the queue's own toggle, so the drag runs along the grabber,
                // above it, not across the text)
                float hy = ((View) field(a.np, "content")).getTop() + (float) field(a.np, "sheetTop") + Ui.dpf(6);
                drag(a, W * 0.8f, hy, W * 0.2f, hy, 160);
                // (a tap on the grabber may lower the sheet; sideways it must not turn to the lyrics or change the song)
                assertTrue(n + ": nothing sideways on the queue (" + panel(a) + ")", panel(a) != 1);
                if (panel(a) == 0) { ((View) field(a.np, "fromName")).performClick(); idle(900); }
                assertEquals(2, panel(a));
                assertEquals(n + ": no song change from the queue", 1, LocalMusic.index);
                ((View) field(a.np, "fromName")).performClick(); idle(900);
                assertEquals(0, panel(a));

                // swipe down on the cover still closes the player
                drag(a, W * 0.5f, cy, W * 0.52f, cy + a.np.getHeight() * 0.35f, 200);
                assertTrue(n + ": swipe down closes", !a.np.isOpen());

                if (q.equals(FOLDED)) {
                    a.np.open(); idle(1000);
                    ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                    assertEquals(1, panel(a));
                    resize(c, UNFOLDED_SIZE);
                    assertTrue("unfolded: stage 3 with the lyrics", a.np.wide && panel(a) == 1);
                    resize(c, FOLDED_SIZE);
                    assertSame("folded: same activity", a, c.get());
                    assertTrue("folded: the lyrics page of the full-bleed player", (boolean) field(a.np, "fullBleed") && panel(a) == 1);
                    assertEquals("folded: lyrics layout", 1f, mode(a), 0.001f);
                }
            } finally {
                LocalMusic.queue.clear(); LocalMusic.original.clear();
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * U1 4.4. A swipe that starts in the system back-gesture zone at either edge (24dp at least) is not the cover's; with
     * the cover turned over to its album there is no swipe; with nothing to go to, the cover gives a little and comes back.
     */
    @Test public void coverSwipeIgnoresEdgesTheTurnedCoverAndNothingToGoTo() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.np.open(); idle(1000);
            queueThreeSongs(a);
            drawFrame(a);
            int W = a.np.getWidth();
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            float cy = art.centerY();

            drag(a, Ui.dp(12), cy, W * 0.7f, cy, 160);
            assertEquals("from the left edge: not a swipe", 1, LocalMusic.index);
            drag(a, W - Ui.dp(12), cy, W * 0.3f, cy, 160);
            assertEquals("from the right edge: not a swipe", 1, LocalMusic.index);
            assertTrue("the player is still open", a.np.isOpen());
            drag(a, Ui.dp(30), cy, W * 0.8f, cy, 160);
            assertEquals("just inside the edge zone: a swipe", 0, LocalMusic.index);
            idle(3200);

            queueThreeSongs(a);
            longPress(a, W / 2f, cy);
            idleUntil(now() + 700);
            assertEquals("turned over", 1f, flipK(a), 0.001f);
            drag(a, W * 0.8f, art.top + Ui.dp(40), W * 0.2f, art.top + Ui.dp(40), 160);
            assertEquals("turned over: no song change", 1, LocalMusic.index);
            assertEquals("and still turned over", 1f, flipK(a), 0.001f);
            a.onBackPressed(); idleUntil(now() + 700);
            assertEquals(0f, flipK(a), 0.001f);

            // nothing to go to (no device list): a pull gives an eighth of the width at most, and comes back
            LocalMusic.queue.clear();
            long t = android.os.SystemClock.uptimeMillis();
            a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, W * 0.85f, cy, 0));
            for (int i = 1; i <= 10; i++) a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + i * 40, android.view.MotionEvent.ACTION_MOVE, W * (0.85f - 0.07f * i), cy, 0));
            float pulled = swipeX(a);
            assertTrue("it gives a little (" + pulled + ")", pulled < -Ui.dp(4) && pulled >= -W * 0.125f - 0.5f);
            a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 440, android.view.MotionEvent.ACTION_UP, W * 0.15f, cy, 0));
            idle(900);
            assertEquals("and comes back", 0f, swipeX(a), 0.5f);
            assertTrue("no hold for a song that was not asked for", !(boolean) field(a.np, "swipeHold"));
        } finally {
            LocalMusic.queue.clear(); LocalMusic.original.clear();
            c.pause().stop().destroy();
        }
    }

    static Widgets.Item spotifyTrackItem(String id, String name, String album) throws Exception {
        org.json.JSONObject al = new org.json.JSONObject().put("name", album).put("uri", "spotify:album:al_" + id).put("total_tracks", 12)
                .put("images", new org.json.JSONArray());
        org.json.JSONObject t = new org.json.JSONObject().put("type", "track").put("id", id).put("uri", "spotify:track:" + id).put("name", name)
                .put("duration_ms", 200_000).put("album", al)
                .put("artists", new org.json.JSONArray().put(new org.json.JSONObject().put("name", "Prism Band")));
        return Widgets.Item.of(t);
    }

    /**
     * "Playing from" names the list that plays, never the song that was tapped: a Spotify playlist page gives the
     * playlist and its song count (not an older source's name); a list without a name of its own (search results, a
     * single song) gives the song's album and the album's count; a device-music list without a name of its own does
     * not count its songs as the album's; a device album page gives the album and its songs.
     */
    @Test public void playingFromNamesTheListNotTheSong() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        try {
            List<Widgets.Item> sp = new java.util.ArrayList<>();
            sp.add(spotifyTrackItem("t0", "First Song", "Album Zero"));
            sp.add(spotifyTrackItem("t1", "Tapped Song", "Some Album"));
            sp.add(spotifyTrackItem("t2", "Third Song", "Album Two"));

            // a Spotify playlist page
            Player.playingSourceTitle = "Old Source"; Player.playingSourceCount = 7;
            Widgets.Item pl = Widgets.Item.of(new org.json.JSONObject().put("type", "playlist").put("id", "pl1").put("uri", "spotify:playlist:pl1")
                    .put("name", "Road Mix").put("tracks", new org.json.JSONObject().put("total", 42)));
            Pages.DetailPage d = new Pages.DetailPage(a, pl);
            Field tf = Pages.DetailPage.class.getDeclaredField("tracks");
            tf.setAccessible(true);
            @SuppressWarnings("unchecked") List<Widgets.Item> tracks = (List<Widgets.Item>) tf.get(d);
            tracks.addAll(sp);
            java.lang.reflect.Method playAt = Pages.DetailPage.class.getDeclaredMethod("playAt", int.class, boolean.class);
            playAt.setAccessible(true);
            try { playAt.invoke(d, 1, false); } catch (java.lang.reflect.InvocationTargetException ignored) {}
            idle(300);
            assertEquals("playlist page: the playlist", "Road Mix", Player.contextTitle());
            assertEquals("playlist page: its song count", 42, Player.contextCount());

            // a Spotify list with no name of its own (search results)
            try { a.playList(sp, 1, null); } catch (Throwable ignored) {}
            idle(300);
            assertEquals("search results: the tapped song's album, not its title", "Some Album", Player.contextTitle());
            assertEquals("search results: the album's count", 12, Player.contextCount());

            // device music: a list with no name of its own, then an album page
            List<Widgets.Item> loc = new java.util.ArrayList<>();
            for (int i = 0; i < 3; i++) loc.add(LocalMusic.item(LocalMusic.songs.get(i)));
            try { a.playList(loc, 0, null); } catch (Throwable ignored) {}
            idle(300);
            Player.track = LocalMusic.songs.get(0);   // (Robolectric cannot open the song: as if it had started)
            assertEquals("device list: the song's album", ALBUM, Player.contextTitle());
            assertEquals("device list: no count (the 3 listed songs are not the album's)", -1, Player.contextCount());
            List<Widgets.Item> album = new java.util.ArrayList<>();
            for (Player.Track t : LocalMusic.songs) album.add(LocalMusic.item(t));
            Widgets.Item group = new Widgets.Item();
            group.type = "lalbum"; group.uri = "lalbum:5"; group.title = ALBUM;
            Pages.LocalListPage lp = new Pages.LocalListPage(a, group);
            a.push(lp); idle(900);
            TextView row = findText(lp.content, "Song 03");
            assertNotNull("album page rows", row);
            View r = row;
            while (r != null && !r.hasOnClickListeners()) r = r.getParent() instanceof View ? (View) r.getParent() : null;
            assertNotNull("a tappable row", r);
            try { r.performClick(); } catch (Throwable ignored) {}
            idle(300);
            assertEquals("album page: the album", ALBUM, Player.contextTitle());
            assertEquals("album page: its songs", 40, Player.contextCount());
        } finally {
            LocalMusic.queue.clear();
            LocalMusic.original.clear();
            Player.playingSourceTitle = null; Player.playingSourceUri = null; Player.playingSourceCount = -1;
            c.pause().stop().destroy();
        }
    }

    @SuppressWarnings("unchecked")
    static void cacheLyrics(String trackId, Lyrics.Result r) throws Exception {
        Field cf = Lyrics.class.getDeclaredField("CACHE");
        cf.setAccessible(true);
        java.util.Map<String, Lyrics.Result> cache = (java.util.Map<String, Lyrics.Result>) cf.get(null);
        synchronized (cache) { cache.put(trackId, r); }
    }

    @SuppressWarnings("unchecked")
    static void noLyrics(String trackId) throws Exception {
        Field mf = Lyrics.class.getDeclaredField("MISSING");
        mf.setAccessible(true);
        java.util.Map<String, Long> missing = (java.util.Map<String, Long>) mf.get(null);
        Field cf = Lyrics.class.getDeclaredField("CACHE");
        cf.setAccessible(true);
        java.util.Map<String, Lyrics.Result> cache = (java.util.Map<String, Lyrics.Result>) cf.get(null);
        // (the cache outlives a test: a song an earlier test gave lyrics to has none here)
        synchronized (cache) { cache.remove(trackId); missing.put(trackId, System.currentTimeMillis()); }
    }

    static Lyrics.Result lyricsOf(boolean synced, String... lines) {
        Lyrics.Result r = new Lyrics.Result();
        r.synced = synced;
        for (int i = 0; i < lines.length; i++) r.lines.add(new Lyrics.Line(i * 5000L, lines[i]));
        return r;
    }

    static void playTrack(Player.Track t, long progress) {
        Player.track = t;
        Player.playing = false;
        Player.progress = progress;
        Player.stamp = android.os.SystemClock.elapsedRealtime();
        Player.notifyAll0();
        for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
        idle(500);
    }

    static String nowLineText(MainActivity a) throws Exception {
        View v = (View) field(a.np, "nowLine");
        if (!v.isShown() || v.getAlpha() < 0.99f) return null;
        Field tf = v.getClass().getDeclaredField("text");
        tf.setAccessible(true);
        return (String) tf.get(v);
    }

    /**
     * Phone player, before the lyrics are opened: the line being sung shows under the cover, line by line with the song
     * (and the song's own sync offset). Tapping it opens the lyrics. Nothing shows without synced lyrics, with online
     * lyrics off, or on the lyrics page; a cleared lyrics cache reloads it.
     */
    @Test public void currentLyricLineShowsBeforeOpeningLyrics() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        Player.Track t1 = LocalMusic.songs.get(0), t2 = LocalMusic.songs.get(1), t3 = LocalMusic.songs.get(2);
        // the songs here are put on Player directly, not played through LocalMusic: no device player of an earlier test may
        // report its position (0) into them when the player state is polled (every 22 s)
        LocalMusic.stopForOther();
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            cacheLyrics(t2.id, lyricsOf(false, "Plain words", "More plain words"));
            noLyrics(t3.id);
            playTrack(t1, 6000);
            a.np.open(); idle(1000);
            assertEquals("the line sung now", "Second line of the song", nowLineText(a));
            shot(a, "redesign_phone_now_line");
            Player.progress = 11_000; Player.stamp = android.os.SystemClock.elapsedRealtime();
            idle(600);
            assertEquals("the next line as the song goes on", "Third line of the song", nowLineText(a));
            Lyrics.setSyncOffsetMs(a, t1.id, -2000);
            Player.progress = 6_000; Player.stamp = android.os.SystemClock.elapsedRealtime();
            idle(600);
            assertEquals("the song's sync offset is honoured", "First line of the song", nowLineText(a));
            Lyrics.setSyncOffsetMs(a, t1.id, 0);
            idle(600);
            assertEquals("Second line of the song", nowLineText(a));

            ((View) field(a.np, "nowLine")).performClick(); idle(900);
            assertEquals("tapping it opens the lyrics", 1, panel(a));
            assertEquals("not on the lyrics page", null, nowLineText(a));
            ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
            assertEquals(0, panel(a));
            assertEquals("back on the cover page", "Second line of the song", nowLineText(a));

            playTrack(t2, 6000);
            assertEquals("unsynced lyrics: no line", null, nowLineText(a));
            // (U1 3.4: but a quiet way into them)
            assertEquals("unsynced lyrics: View lyrics", a.getString(R.string.np_view_lyrics), own(field(a.np, "nowLine"), "hint"));
            assertTrue("unsynced lyrics: the hint is shown", shown(a, "nowLine"));
            playTrack(t3, 6000);
            Object nl = field(a.np, "nowLine");
            assertEquals("no lyrics: no line (track " + Player.track.id + ", line for " + own(nl, "forId") + ", answered "
                    + own(nl, "answeredId") + ", has lyrics " + (own(nl, "res") != null) + ")", null, nowLineText(a));
            assertTrue("no lyrics: nothing shown", !shown(a, "nowLine"));
            assertTrue("no lyrics: known to be missing", a.np.lyricsMissing());

            playTrack(t1, 6000);
            assertEquals("Second line of the song", nowLineText(a));
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            Lyrics.settingsChanged(); idle(400);
            assertEquals("online lyrics off: no line", null, nowLineText(a));
            long posOff = Player.position();
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();

            // Settings clears the lyrics cache: the line is looked up again (here it is back in the cache at once)
            Lyrics.clearCache(a);
            long posCleared = Player.position();
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            idle(600);
            Object nlr = field(a.np, "nowLine");
            Lyrics.Result shownRes = (Lyrics.Result) own(nlr, "res");
            assertEquals("reloaded after the cache was cleared (position " + Player.position() + " [lyrics off " + posOff + ", cleared "
                    + posCleared + ", raw " + Player.progress + ", playing " + Player.playing + ", device player "
                    + (LocalMusic.mp != null) + ", local queue " + LocalMusic.queue.size() + "], offset "
                    + Lyrics.syncOffsetMs(a, t1.id) + ", idx " + own(nlr, "idx") + ", for " + own(nlr, "forId") + ", answered "
                    + own(nlr, "answeredId") + ", track " + Player.track.id + ", lines "
                    + (shownRes == null ? "none" : shownRes.lines.size() + " from " + shownRes.lines.get(0).time + "ms, synced "
                    + shownRes.synced + ", second at " + (shownRes.lines.size() > 1 ? shownRes.lines.get(1).time : -1)) + ")",
                    "Second line of the song", nowLineText(a));
            assertTrue("still open", a.np.isOpen());
            noLyrics(t3.id);
            playTrack(t3, 6000);
            idle(600);
            assertTrue("no lyrics again", a.np.lyricsMissing());
            // (user 2026-12-01, "가사 없어도 가사 나올부분 누르면 가사모드로 넘어가게")
            {
                View content = (View) field(a.np, "content");
                android.graphics.RectF lr = (android.graphics.RectF) field(a.np, "nowLineRect");
                tap(a.np, content.getLeft() + lr.centerX(), content.getTop() + lr.bottom - Ui.dpf(20));
                idle(900);
                assertEquals("no lyrics: a tap where the line goes opens the lyrics page", 1, panel(a));
                a.onBackPressed(); idle(900);
                assertEquals(0, panel(a));
            }
        } finally {
            Lyrics.setSyncOffsetMs(a, t1.id, 0);
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * A new song whose lyrics are still being looked up shows no line: the previous song's lyrics are not read by the new
     * song's clock (and cannot be tapped) until its own lookup answers.
     */
    @Test public void currentLyricLineClearsWhileTheNextSongsLyricsLoad() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        Player.Track t1 = LocalMusic.songs.get(0), t2 = LocalMusic.songs.get(7);   // (a song no other test has lyrics for)
        Field pf = Lyrics.class.getDeclaredField("PENDING");
        pf.setAccessible(true);
        @SuppressWarnings("unchecked") java.util.Map<String, java.util.List<java.util.function.Consumer<Lyrics.Result>>> pending =
                (java.util.Map<String, java.util.List<java.util.function.Consumer<Lyrics.Result>>>) pf.get(null);
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playTrack(t1, 6000);
            a.np.open(); idle(1000);
            assertEquals("Second line of the song", nowLineText(a));
            // the next song's lookup is still running (it never answers here)
            Field cf = Lyrics.class.getDeclaredField("CACHE");
            cf.setAccessible(true);
            @SuppressWarnings("unchecked") java.util.Map<String, Lyrics.Result> cache = (java.util.Map<String, Lyrics.Result>) cf.get(null);
            synchronized (cache) { cache.remove(t2.id); }
            pending.put(t2.id, new java.util.ArrayList<>());
            playTrack(t2, 11_000);
            idle(600);
            assertEquals("no line from the previous song while the new one's lyrics load", null, nowLineText(a));
            View line = (View) field(a.np, "nowLine");
            Field tf = line.getClass().getDeclaredField("text");
            tf.setAccessible(true);
            assertEquals("nothing kept to show either", null, tf.get(line));
            // its lookup answers: its own line
            java.util.List<java.util.function.Consumer<Lyrics.Result>> cbs = pending.remove(t2.id);
            assertTrue("the player waits for that lookup", cbs != null && !cbs.isEmpty());
            Lyrics.Result r2 = lyricsOf(true, "Other song one", "Other song two", "Other song three");
            cacheLyrics(t2.id, r2);
            for (java.util.function.Consumer<Lyrics.Result> cb : cbs) cb.accept(r2);
            idle(600);
            assertEquals("the new song's own line", "Other song three", nowLineText(a));
        } finally {
            pending.remove(t2.id);
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * Going back from the lyrics page to the cover shows the line being sung now as it fades in, not the one from when
     * the cover page was left.
     */
    @Test public void currentLyricLineIsCurrentWhenSwipingBack() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        Player.Track t1 = LocalMusic.songs.get(0);
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playTrack(t1, 6000);
            a.np.open(); idle(1000);
            assertEquals("Second line of the song", nowLineText(a));
            ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
            assertEquals(1, panel(a));
            Player.progress = 11_000; Player.stamp = android.os.SystemClock.elapsedRealtime();
            idle(600);
            // (U1 4.4 / 3.6: back, not a swipe, leaves the lyrics; caught part way through)
            a.onBackPressed();
            idle(16);
            View line = (View) field(a.np, "nowLine");
            Field tf = line.getClass().getDeclaredField("text");
            tf.setAccessible(true);
            assertTrue("the line shows as the cover comes back", line.getVisibility() == View.VISIBLE);
            assertEquals("the line sung now, from the cover's first frame", "Third line of the song", tf.get(line));
            idle(900);
            assertEquals(0, panel(a));
            assertEquals("Third line of the song", nowLineText(a));
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /** TalkBack reads the current lyric line (a tappable view drawn on its canvas) and what tapping it does. */
    @Test public void currentLyricLineReadsOutForTalkBack() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        Player.Track t1 = LocalMusic.songs.get(0);
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playTrack(t1, 6000);
            a.np.open(); idle(1000);
            View line = (View) field(a.np, "nowLine");
            assertEquals("Second line of the song", nowLineText(a));
            assertEquals("read out", "Second line of the song", String.valueOf(line.getContentDescription()));
            android.view.accessibility.AccessibilityNodeInfo info = line.createAccessibilityNodeInfo();
            boolean labelled = false;
            for (android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction act : info.getActionList()) {
                if (act.getId() == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK && act.getLabel() != null
                        && act.getLabel().toString().equals(a.getString(R.string.set_lyrics))) labelled = true;
            }
            assertTrue("its double-tap says it opens the lyrics", labelled);
            Player.progress = 11_000; Player.stamp = android.os.SystemClock.elapsedRealtime();
            idle(600);
            assertEquals("follows the line", "Third line of the song", String.valueOf(line.getContentDescription()));
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /** WCAG contrast ratio of two opaque colours. */
    static double contrast(int a, int b) {
        double la = lum(a), lb = lum(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double lum(int c) {
        double[] v = new double[3];
        int[] ch = {(c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF};
        for (int i = 0; i < 3; i++) { double x = ch[i] / 255.0; v[i] = x <= 0.03928 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4); }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    static boolean near(int a, int b, int tol) {
        for (int sh = 0; sh <= 16; sh += 8) if (Math.abs(((a >> sh) & 0xFF) - ((b >> sh) & 0xFF)) > tol) return false;
        return true;
    }

    static int stageColorFor(android.graphics.Bitmap b, float slotAspect) throws Exception {
        java.lang.reflect.Method m = NowPlaying.class.getDeclaredMethod("stageColorFor", android.graphics.Bitmap.class, float.class);
        m.setAccessible(true);
        return (int) m.invoke(null, b, slotAspect);
    }

    /**
     * Stage 3 (cover beside lyrics / queue): the whole cover at the top of the left half (round 2, user item D: under the
     * status-bar wash and the top band, no longer cropped to fill the half top to bottom), sharp, with its reflection
     * under it, fading only at the half's right edge; behind the right half a flat colour taken from the cover's right
     * edge, dark enough for white text, instead of the moving background (which then is not redrawn).
     */
    @Test public void infoStageCoverAndColourBackground() throws Exception {
        for (int white : new int[]{0xFFFFFFFF, 0xFF000000, 0xFFFFE600, 0xFFFF0000, 0xFF808080}) {
            int col = stageColorFor(solid(480, 480, white), 0.8f);
            assertTrue(Integer.toHexString(white) + " cover: white text on the stage colour " + Integer.toHexString(col) + " (" + contrast(0xFFFFFFFF, col) + ")",
                    contrast(0xFFFFFFFF, col) >= 4.5);
        }
        // (a light yellow right edge: the stage colour is a darkened yellow, so an unfaded edge would not pass for it)
        int yellow = 0xFFFDE047;
        android.graphics.Bitmap split = solid(480, 480, 0xFF1D4ED8);
        new android.graphics.Canvas(split).drawRect(288, 0, 480, 480, paint(yellow));
        int sc = stageColorFor(split, 0.8f);
        assertTrue("taken from the cover's right edge: yellow (" + Integer.toHexString(sc) + ")", isYellowish(sc));
        assertTrue("darkened for white text (" + Integer.toHexString(sc) + ")", !near(sc, yellow, 60));
        for (String q : new String[]{"w707dp-h700dp-420dpi", "w1280dp-h800dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            try {
                seedBitmap(LocalMusic.songs.get(0), split);
                playFirstSong(a);
                a.onMini(); idle(1000);
                a.np.expand(); idle(1000);
                assertTrue(n + ": stage 2: moving background", animatesBackground(a));
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 1); idle(1200);
                assertTrue(n + ": stage 3", a.np.wide && panel(a) == 1);
                assertTrue(n + ": stage 3 at rest: no moving background", !animatesBackground(a));
                int W = a.np.getWidth(), H = a.np.getHeight();
                android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
                // (round 2, user item D: the whole square cover, as wide as the half, under the wash and the top band)
                int s = Ui.statusInset;
                // (the fixed rule, user 2026-12-01: a share of the free height above the cover)
                float band = (float) field(a.np, "stageBandH");
                boolean onCard = stageCard(a);
                if (onCard) assertStageCard(n, a);
                else assertTrue(n + ": the whole cover at the top of the left half " + slot, Math.abs(slot.left) <= 2 && Math.abs(slot.top - (s + band)) <= 2
                        // (user 2026-12-02, "가로 앨범 4:6": the cover's column is stageHalf wide)
                        && Math.abs(slot.right - (float) field(a.np, "stageHalf")) <= 2 && Math.abs(slot.bottom - (s + band + (float) field(a.np, "stageHalf"))) <= 2);
                android.graphics.Bitmap f1 = npFrame(a);
                int stage = (int) field(a.np, "stageColor");
                int p1 = f1.getPixel((int) (W * 0.8f), (int) (H * 0.15f)), p2 = f1.getPixel((int) (W * 0.9f), (int) (H * 0.6f));
                // (U1 8.2 A, the user's pick: the right half is the cover's colours on the diagonal, dark enough for white text)
                // (user 2026-12-02, "가사 배경 걍 커버랑 동일하면 안됨?": no veil on the lyrics' side, see backgroundPictures)
                if (NowPlaying.SIDE_LYRICS_VEIL > 0f) assertTrue(n + ": white text reads on the right half (" + Integer.toHexString(p1) + ", " + Integer.toHexString(p2) + ")",
                        contrast(0xFFFFFFFF, p1 | 0xFF000000) >= 4.5 && contrast(0xFFFFFFFF, p2 | 0xFF000000) >= 4.5);
                assertTrue(n + ": white text reads on it", contrast(0xFFFFFFFF, stage | 0xFF000000) >= 4.5);
                assertTrue(n + ": yellow, from the cover's right edge", isYellowish(stage));
                android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
                int cy = (int) art.centerY();
                // (the cover's blue part, 30% into it: with the 4:6 column (user 2026-12-02) W / 4 fell on its yellow 60%+)
                int sharp = f1.getPixel((int) (art.left + art.width() * 0.3f), cy);
                assertTrue(n + ": the cover is sharp in the left half (" + Integer.toHexString(sharp) + ")", near(sharp, 0xFF1D4ED8, 12));
                if (!onCard) {
                // (the old stage: the cover edge to edge, melting into the background at the half's right edge)
                // (on its side, landStage: the whole cover up to its edge, then its last stretch mirrored and melting out past
                // it, user 2026-12-01 "앨범이 실제로 5를 잡고 블러가 그 밖으로": the melt ends 10% of the cover's width past it)
                // (user 2026-12-01 "반대로 가사쪽으로 블러를 보내. 앨범쪽은 가려지는거 없이 5를 모두 사용": upright too, the
                // melt goes past the cover over the right half; the cover keeps its whole half)
                java.lang.reflect.Method ob = NowPlaying.class.getDeclaredMethod("outBleed");
                ob.setAccessible(true);
                boolean land = (boolean) ob.invoke(a.np);
                float meltEnd = land ? art.right + art.width() * NowPlaying.LAND_BLEED_SHARE : W / 2f;
                int edge = f1.getPixel((int) meltEnd - 2, cy), beyond = f1.getPixel((int) meltEnd + Ui.dp(12), cy);
                assertTrue(n + ": the cover melts into the background at its right edge (" + Integer.toHexString(edge) + " vs " + Integer.toHexString(beyond) + ")",
                        near(edge, beyond, 40) && !near(edge, yellow, 60));
                // no seam where the cover ends, also when the half is not a whole pixel (707dp: 927.5px)
                int last = (int) Math.floor((land ? meltEnd : art.right) - 0.001f);
                for (float fy : new float[]{0.3f, 0.5f, 0.8f}) {
                    int y = (int) (H * fy);
                    int at = f1.getPixel(last, y), past = f1.getPixel(last + 2, y);
                    assertTrue(n + ": the cover's last column (x " + last + " of " + art.right + ") is the background at y " + y + " ("
                            + Integer.toHexString(at) + " vs " + Integer.toHexString(past) + ")", near(at, past, 8));
                    // (not where the card lies over the cover's foot: since the card is exactly the cover's width (user
                    // 2026-12-02 "플래토 작음") its own edge is on that column, a 707x700 window's lowest row)
                    View cardV = (View) field(a.np, "infoCard");
                    android.graphics.RectF cardB = cardV.isShown() ? boxOf(cardV) : new android.graphics.RectF();
                    if (land && !(y >= cardB.top - Ui.dp(24) && y <= cardB.bottom + Ui.dp(24 + 60))) {
                        // (user 2026-12-01 "좌우가 이어지도록": no thin line where the cover meets its mirrored melt, also on
                        // a half that is not a whole pixel)
                        int ex = (int) Math.floor(art.right - 0.001f);
                        int in = f1.getPixel(ex - 1, y), on = f1.getPixel(ex, y), out = f1.getPixel(ex + 1, y);
                        assertTrue(n + ": no line where the cover meets its melt (x " + ex + " of " + art.right + ", y " + y + ": "
                                + Integer.toHexString(in) + " " + Integer.toHexString(on) + " " + Integer.toHexString(out) + ")",
                                near(on, in, 16) && near(on, out, 16));
                    }
                }
                // the fade takes only the last quarter of the cover, and starts gently (no hard line where it starts)
                float cw = Math.min(480f, 480f * art.width() / art.height()), x0 = (480f - cw) / 2f;
                float[][] probes = {{0.70f, 12}, {0.775f, 8}};
                for (float[] pr : probes) {
                    float x = art.left + art.width() * pr[0];
                    float src = x0 + (x - art.left) / art.width() * cw;
                    if (Math.abs(src - 288f) < 4f) continue;
                    int want = src < 288f ? 0xFF1D4ED8 : yellow;
                    int px = f1.getPixel((int) x, cy);
                    assertTrue(n + ": the cover as it is at " + pr[0] + " of its width (" + Integer.toHexString(px) + ", want " + Integer.toHexString(want) + ")",
                            near(px, want, (int) pr[1]));
                }
                // only the right edge fades: the left, top and bottom edges are the cover as it is
                // (U1 6.5: in a short window the card with the controls lies over the cover's bottom: the edge just above it)
                View card = (View) field(a.np, "infoCard");
                android.graphics.RectF cardBox = boxOf(card);
                int bottomY = (int) Math.ceil(art.bottom) - 2;
                // (and where the card's shadow reaches below it: on its side the card ends 8px above the cover's foot)
                // (30% into the cover, its blue part: with the 4:6 column (user 2026-12-02) W / 4 fell on its yellow part)
                int qx = (int) (art.left + art.width() * 0.3f);
                if (card.isShown() && qx >= cardBox.left && qx <= cardBox.right && bottomY >= cardBox.top
                        && bottomY <= cardBox.bottom + Ui.dp(20)) bottomY = (int) cardBox.top - Ui.dp(24);
                int[][] edges = {{1, cy}, {qx, (int) art.top + 1}, {qx, bottomY}};
                for (int[] e : edges) {
                    int px = f1.getPixel(e[0], e[1]);
                    assertTrue(n + ": not faded at " + e[0] + "," + e[1] + " (" + Integer.toHexString(px) + ", cover " + art + ", card "
                            + (card.isShown() ? cardBox.toString() : "hidden") + ")", near(px, 0xFF1D4ED8, 16));
                }
                // (round 2, user item D) under the cover its reflection: the cover's blue bottom, mirrored, 24dp down
                // (U1 6.5: below the card with the controls where it lies there, as in infoStageShowsTheWholeCover)
                // (beside it, still short of the fade at the half's right edge, where it lies there)
                int reflY = (int) art.bottom + Ui.dp(24), reflX = qx;
                // (the strip docked under the card, user 2026-12-01, is part of the same glass block)
                View stripV = (View) field(a.np, "wideStrip");
                android.graphics.RectF block = new android.graphics.RectF(cardBox);
                if (card.isShown() && stripV.isShown()) block.union(boxOf(stripV));
                if (card.isShown() && block.contains(reflX, reflY)) reflX = (int) block.right + Ui.dp(16);
                // (no room beside the block either: the glass block lies over the whole mirror, nothing of it to see there)
                if (reflX < W - Ui.dp(8) && (!beside0(reflX, W) || reflX < art.right - Ui.dp(8))) {
                int refl = f1.getPixel(reflX, reflY);
                // (beside the card the cover is its light yellow part: the mirror shows that, not the darker stage colour)
                boolean beside = reflX != qx;
                assertTrue(n + ": the cover's reflection under it at " + reflX + "," + reflY + " (" + Integer.toHexString(refl) + ", card "
                        + (card.isShown() ? cardBox.toString() : "hidden") + ")", beside ? near(refl, yellow, 40) || (isYellowish(refl) && (refl & 0xFF) < 0x80 && ((refl >> 16) & 0xFF) > 0xA0) : blueish(refl));
                // (user 2026-12-02, "폭 좌든 우든 유지": on its side the card can be narrower than the cover now, so the point
                // beside it may lie on the mirror's darker run near the cover's right edge: the cover's yellow, darkened)
                }
                }
                idle(1000);
                android.graphics.Bitmap f2 = npFrame(a);
                assertEquals(n + ": not moving", Integer.toHexString(p1), Integer.toHexString(f2.getPixel((int) (W * 0.8f), (int) (H * 0.15f))));
                assertEquals(n + ": not moving", Integer.toHexString(p2), Integer.toHexString(f2.getPixel((int) (W * 0.9f), (int) (H * 0.6f))));
                f1.recycle(); f2.recycle();
                shot(a, "redesign_stage3_colour_" + n);
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /** Moved off the quarter mark (beside the card) rather than under the cover's middle. */
    static boolean beside0(int x, int W) { return x != W / 4; }

    /** Blue well above red and green. */
    static boolean blueish(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return b > r + 40 && b > g + 40;
    }

    /** Red well above green and blue. */
    static boolean reddish(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return r > g + 40 && r > b + 40;
    }

    /** Red and green well above blue (a yellow, light or dark). */
    static boolean isYellowish(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return r > b + 20 && g > b + 20;
    }

    /**
     * The stage 3 background is the colour of the whole cover's right edge (round 2, user item D: the cover is no longer
     * cropped to the left half's shape): the same after a window change that keeps the player (no re-creation) but gives
     * the left half another shape, and taken again for the next song's cover.
     */
    @Test public void stageColourComesFromTheWholeCover() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            // blue, a red band that was the right edge of the old tall crop, green: the whole cover's right edge
            android.graphics.Bitmap b = solid(480, 480, 0xFF1D4ED8);
            new android.graphics.Canvas(b).drawRect(300, 0, 343, 480, paint(0xFFDC2626));
            new android.graphics.Canvas(b).drawRect(343, 0, 480, 480, paint(0xFF16A34A));
            seedBitmap(LocalMusic.songs.get(0), b);
            playFirstSong(a);
            enterStage3(a);
            npFrame(a).recycle();
            int tall = (int) field(a.np, "stageColor");
            assertEquals("707dp: from the whole cover", Integer.toHexString(stageColorFor(b, 1f)), Integer.toHexString(tall));
            assertTrue("707dp: the green right edge (" + Integer.toHexString(tall) + ")", ((tall >> 8) & 0xFF) > ((tall >> 16) & 0xFF) + 30);
            resize(c, "+w900dp-h600dp");
            assertTrue("still stage 3", a.np.wide && panel(a) != 0);
            npFrame(a).recycle(); idle(600); npFrame(a).recycle();
            int now = (int) field(a.np, "stageColor");
            assertEquals("900x600dp: no crop, the same colour", Integer.toHexString(tall), Integer.toHexString(now));
            // the next song's cover: taken again
            android.graphics.Bitmap red = solid(480, 480, 0xFFDC2626);
            seedBitmap(LocalMusic.songs.get(1), red);
            Player.track = LocalMusic.songs.get(1);
            Player.notifyAll0();
            for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
            idle(1000);
            npFrame(a).recycle();
            int next = (int) field(a.np, "stageColor");
            assertEquals("the next cover: its own colour", Integer.toHexString(stageColorFor(red, 1f)), Integer.toHexString(next));
        } finally {
            c.pause().stop().destroy();
        }
    }

    static boolean shown(MainActivity a, String f) throws Exception {
        View v = (View) field(a.np, f);
        return v.isShown() && v.getAlpha() > 0.99f;
    }

    static boolean inside(View v, View box) {
        return boxOf(v).left >= box.getLeft() - 1 && boxOf(v).right <= box.getRight() + 1 && boxOf(v).top >= box.getTop() - 1 && boxOf(v).bottom <= box.getBottom() + 1;
    }

    /**
     * U1 6.5: stage 3's card always holds the song and every control (title, artist, like / more, progress bar, times
     * with the badge, transport, volume); nothing folds away after a while, and the card itself is not announced. The
     * output chip sits beside the lyrics / queue switch under the right half. The cover goes back to the full window.
     */
    @Test public void infoStageCardAlwaysHoldsTheControls() throws Exception {
        for (String q : new String[]{"w707dp-h700dp-420dpi", "w1280dp-h800dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(1, q.indexOf('d'));
            try {
            // (the volume bar is an option since 2026-12-01, off by default: these check the layout with it)
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_VOLUME, true).commit();
            a.np.playerOptionsChanged();
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                enterStage3(a);
                inlineInsteadOfStage3("infoStageCardAlwaysHoldsTheControls", a);
                int W = a.np.getWidth();
                View card = (View) field(a.np, "infoCard");
                // (user 2026-12-01, "볼륨 없애랬잖아": the full window's card has no volume row even with the option on)
                assertTrue(n + ": no volume in the full window's card", !shown(a, "vol"));
                // (user 2026-12-02, Spotify's layout: one + (like and add) where ⋮ was, ⋮ at the top, shuffle / repeat at the transport's ends; ♡ gone)
                // (user 2026-12-02 22:28 KST: on its side, with a pane open, the card is the folded one under the cover:
                // the song alone, no progress bar or transport)
                // (user 2026-12-03 01:35 KST: only a phone on its side folds it now)
                boolean folded = (boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap") && (boolean) field(a.np, "phoneSide");
                if (folded) {
                    // (user 2026-12-02 22:28 KST, "가사 확장되면 좌측에 축소 플래토")
                    assertSidePaneCardLeft(n, a);
                    for (String f : new String[]{"prev", "next"})
                        assertTrue(n + ": " + f + " not on the folded card", !shown(a, f));
                } else for (String f : new String[]{"infoTitle", "infoArtist", "plus", "play", "prev", "next", "seek"}) {
                    assertTrue(n + ": " + f + " shown", shown(a, f));
                    assertTrue(n + ": " + f + " in the card", inside((View) field(a.np, f), card));
                }
                assertTrue(n + ": the card is not announced", card.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                assertTrue(n + ": no hide timer left", !hasField(a.np, "CARD_HIDE_MS") && !hasField(a.np, "cardCtl"));
                // (user 2026-12-01: the output chip and the queue button went into the song info strip, which sits under
                // the right half with the lyrics button beside it)
                View chip = (View) field(a.np, "wideStrip");
                View outB = (View) field(a.np, "outBtn");
                assertTrue(n + ": the strip's output shown", chip.isShown() && outB.isShown() && outB.getAlpha() > 0.99f);
                assertTrue(n + ": the output in the strip", boxOf(chip).contains(boxOf(outB).centerX(), boxOf(outB).centerY()));
                // (user 2026-12-02, "재생목록 띠 ... 재생목록도 거기서 열리고 곡 정보도 거기서 열리잖아": the strip keeps the
                // preview's place and width when the pane opens, below the card)
                android.graphics.RectF prevStrip = (android.graphics.RectF) field(a.np, "wideStripRect");
                float halfS = (float) field(a.np, "stageHalf");
                if (!(boolean) field(a.np, "landStage")) {
                    // (user 2026-12-03 01:35 KST, the 폴드 울트라 upright: the strip docked under the whole card, in the
                    // cover's column)
                    android.graphics.RectF cb = boxOf(chip), kb = boxOf(card);
                    assertTrue(n + ": the strip under the card in the cover's column (" + cb + " / " + kb + ")",
                            cb.centerX() < halfS && cb.top >= kb.bottom - 1 && cb.top <= kb.bottom + Ui.dpf(24));
                } else if (prevStrip.left < halfS - 1 && prevStrip.right > halfS + 1) {
                    // (user 2026-12-02, pictures 17 and 51: a preview strip across the window goes to the right column)
                    // (user 2026-12-02: on its side the strip is the card's width and may reach a little past the half)
                    android.graphics.RectF cb = boxOf(chip);
                    boolean inRight = (boolean) field(a.np, "landStage") ? cb.centerX() > halfS && cb.right <= a.np.getWidth() : cb.left >= halfS;
                    assertTrue(n + ": the strip in the right column (" + cb + ")", inRight);
                } else {
                    // (user 2026-12-02, "플래토랑 재생중 바 정렬 아래로 맞추기": in the right column, bottoms lined up)
                    android.graphics.RectF cb0 = boxOf(card), sb0 = boxOf(chip);
                    // (user 2026-12-02 22:28 KST: the folded card under the cover, the strip stays in the right column)
                    if (folded) assertTrue(n + ": the strip in the right column " + sb0, sb0.centerX() > halfS);
                    else if (sb0.left >= halfS - 1 && cb0.centerX() <= halfS) assertEquals(n + ": the card's bottom on the strip's", sb0.bottom, cb0.bottom, Ui.dpf(2));
                    else assertTrue(n + ": the strip below the card", sb0.top >= cb0.bottom);
                    assertEquals(n + ": the strip as wide as the preview's", prevStrip.width(), boxOf(chip).width(), Ui.dpf(2));
                }
                for (String f : new String[]{"lyricsBtn"}) {
                    View b = (View) field(a.np, f);
                    assertTrue(n + ": strip beside " + f, !android.graphics.RectF.intersects(boxOf(chip), boxOf(b))
                            && Math.abs(boxOf(chip).centerY() - boxOf(b).centerY()) < Ui.dp(12));
                }
                assertTrue(n + ": output named", rowsText(a.np).contains(a.getString(R.string.this_device)));
                shot(a, "u1_f_stage3_card_" + n);

                // the play button takes its tap at once, and the controls stay
                // (on its side with LAND_SWAP the transport is on the preview's whole card in the right column)
                if (folded) {
                    java.lang.reflect.Method spF = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                    spF.setAccessible(true);
                    spF.invoke(a.np, 0); idle(1500);
                }
                View play = (View) field(a.np, "play");
                int[] taps = {0};
                play.setOnClickListener(v -> taps[0]++);
                tap(a.np, (play.getLeft() + play.getRight()) / 2f, (play.getTop() + play.getBottom()) / 2f);
                assertEquals(n + ": play takes the first tap", 1, taps[0]);
                idle(9000);
                assertTrue(n + ": still there after a while", shown(a, "play") && shown(a, "seek"));

                if (!folded) tapCover(a);
                assertEquals(n + ": the cover goes back to the full window", 0, panel(a));
                assertPlaybackControls(n + " stage 2", a);

                if (q.startsWith("w707")) {
                    showPane(a);
                    resize(c, FOLDED_SIZE);
                    assertTrue(n + ": folded: phone player", !a.np.wide && a.np.isOpen());
                    resize(c, UNFOLDED_SIZE);
                    assertTrue(n + ": unfolded: stage 3", a.np.wide && panel(a) != 0);
                    assertTrue(n + ": unfolded: the whole card", shown(a, "play"));
                }
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * User 2026-12-03 ("구분성 동작은 좋은데 애니메이션은 별로 ... 클로드 안드앱 핸들 움직임이 더 나아"): the grip swells under
     * the finger on a spring and settles back after it lets go, rather than switching between two looks.
     */
    @Test public void splitGripSwellsUnderTheFingerAndSettlesBack() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            SplitHandle h = new SplitHandle(a, new SplitHandle.Owner() {
                @Override public float clampX(float x) { return x; }
                @Override public void settle(float x) {}
                @Override public void dragChanged(boolean on) {}
                @Override public float snapTarget(float x, float vx) { return Float.NaN; }
            });
            h.setGrip(true);
            android.widget.FrameLayout box = new android.widget.FrameLayout(a);
            box.addView(h, new android.widget.FrameLayout.LayoutParams(Ui.dp(24), Ui.dp(400)));
            ((android.view.ViewGroup) a.getWindow().getDecorView()).addView(box);
            idle(100);
            assertEquals("resting", 0f, h.getPressAmount(), 0.01f);
            long t = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent d = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, Ui.dp(12), Ui.dp(200), 0);
            h.dispatchTouchEvent(d); d.recycle();
            // (right as the finger lands it has not jumped to its held size: it grows over the next frames)
            float early = h.getPressAmount();
            if (Motion.enabled()) assertTrue("swelling, not jumped (" + early + ")", early < 0.5f);
            idle(500);
            assertEquals("held: grown", 1f, h.getPressAmount(), 0.05f);
            android.view.MotionEvent u = android.view.MotionEvent.obtain(t, t + 600, android.view.MotionEvent.ACTION_UP, Ui.dp(12), Ui.dp(200), 0);
            h.dispatchTouchEvent(u); u.recycle();
            idle(700);
            assertEquals("let go: back to rest", 0f, h.getPressAmount(), 0.05f);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** Drags a {@link SplitHandle} by {@code dx} (its own events, raw coordinates as given) and lets go. */
    static void dragSplit(View h, float dx) {
        long t = android.os.SystemClock.uptimeMillis();
        float x0 = h.getWidth() / 2f, y = h.getHeight() / 2f;
        android.view.MotionEvent d = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x0, y, 0);
        h.dispatchTouchEvent(d); d.recycle();
        for (int i = 1; i <= 8; i++) {
            android.view.MotionEvent m = android.view.MotionEvent.obtain(t, t + i * 16, android.view.MotionEvent.ACTION_MOVE, x0 + dx * i / 8f, y, 0);
            h.dispatchTouchEvent(m); m.recycle();
        }
        android.view.MotionEvent u = android.view.MotionEvent.obtain(t, t + 160, android.view.MotionEvent.ACTION_UP, x0 + dx, y, 0);
        h.dispatchTouchEvent(u); u.recycle();
        idle(900);
    }

    /** No two of {@code names} overlap (their boxes in the player). */
    static void assertApart(String where, MainActivity a, String... names) throws Exception {
        for (int i = 0; i < names.length; i++) {
            View vi = (View) field(a.np, names[i]);
            if (!vi.isShown()) continue;
            for (int j = i + 1; j < names.length; j++) {
                View vj = (View) field(a.np, names[j]);
                if (!vj.isShown()) continue;
                assertTrue(where + ": " + names[i] + " clear of " + names[j] + " " + boxOf(vi) + " / " + boxOf(vj),
                        !android.graphics.RectF.intersects(boxOf(vi), boxOf(vj)));
            }
        }
    }

    /**
     * U1 6.5 (Galaxy Z Fold6 inner screen): in stage 3 the boundary between the cover side and the queue drags to 40%
     * and 60% of the window, snapping to the nearest of 40, 50 and 60 and remembered; at 40% the card's controls neither
     * overlap nor leave the card (smaller buttons, then no shuffle / repeat).
     */
    @Test public void infoStageBoundaryDragsTo40And60() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            // (the volume bar is an option since 2026-12-01, off by default: these check the layout with it)
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_VOLUME, true).commit();
            a.np.playerOptionsChanged();
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            enterStage3(a);
            inlineInsteadOfStage3("infoStageBoundaryDragsTo40And60", a);
            int W = a.np.getWidth();
            View h = (View) field(a.np, "stageSplitter");
            // (user 12-03 01:42 KST, "이거 세로에서도 5:5 고정할거니까 필요 없어": this upright window's two columns are fixed
            // half and half; there is no boundary to drag, and a kept 40 / 60 pick does not move them)
            assertTrue("no boundary to drag upright", !h.isShown());
            assertEquals("half and half", 0.5f, (float) field(a.np, "stageShare"), 0.001f);
            MainActivity.prefs(a).edit().putFloat("split_stage_707", 0.6f).commit();
            relayout(a);
            assertEquals("a kept 60% pick does not move them", 0.5f, (float) field(a.np, "stageShare"), 0.001f);
            String[] card = {"infoTitle", "infoArtist", "plus", "seek", "shuffleBtn", "prev", "play", "next", "repeatBtn", "vol"};
            View cardV = (View) field(a.np, "infoCard"), pane = (View) field(a.np, "panelHost");
            assertTrue("the card on the cover side", cardV.getRight() <= W * 0.5f + 1);
            assertTrue("the queue on its side", leftEdgeInWindow(pane) >= W * 0.5f - 1);
            for (String f : card) {
                View v = (View) field(a.np, f);
                if (v.isShown()) assertTrue(f + " in the card " + boxOf(v) + " / " + boxOf(cardV), inside(v, cardV));
            }
            assertApart("half", a, card);
            assertTrue("play, prev, next there", shown(a, "play") && shown(a, "prev") && shown(a, "next"));
            shot(a, "u1_f_stage3_50_707");
            centred(a);
            assertTrue("stage 2: no boundary to drag", !h.isShown());
        } finally {
            MainActivity.prefs(a).edit().remove("split_stage_707").commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * The stage 3 card holds the quality badge (the existing HI-RES chip) with the title, artist and more, inside
     * the card and clear of them, in both player styles and both window sizes.
     */
    @Test public void infoStageCardHoldsTheQualityBadge() throws Exception {
        AudioInfo.OutputSpec spec = new AudioInfo.OutputSpec();
        spec.deviceName = "USB DAC";
        spec.codec = "FLAC";
        spec.bits = 24;
        spec.khz = 96f;
        spec.external = true;
        AudioInfo.testSpec = spec;
        try {
            for (String q : new String[]{"w707dp-h700dp-420dpi", "w1280dp-h800dp-xhdpi"}) {
                for (String style : new String[]{"G"}) {
                    ActivityController<MainActivity> c = launch(q);
                    MainActivity a = c.get();
                    String n = q.substring(1, q.indexOf('d')) + " " + style;
                    try {
                        seedArt(LocalMusic.songs.get(0));
                        playFirstSong(a);
                        enterStage3(a);
                        idle(2500);
                        // (user 2026-12-03 01:35 KST: only a phone on its side still folds the card with a pane open)
                        if ((boolean) field(a.np, "landStage") && (boolean) field(a.np, "landSwap") && (boolean) field(a.np, "phoneSide")) {
                            // (user 2026-12-02 22:28 KST: on its side the card with a pane open is the folded one under the
                            // cover, the song alone; the whole card, with the badge, is the preview's in the right column)
                            assertTrue(n + ": no badge on the folded card", !shown(a, "audioBadge") || ((View) field(a.np, "audioBadge")).getAlpha() < 0.05f);
                            java.lang.reflect.Method spB = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                            spB.setAccessible(true);
                            spB.invoke(a.np, 0); idle(1500);
                            drawFrame(a); idle(300);
                        }
                        assertTrue(n + ": a hi-res tier", (int) field(a.np, "hiResTier") > AudioInfo.TIER_NONE);
                        View card = (View) field(a.np, "infoCard"), badge = (View) field(a.np, "audioBadge");
                        assertTrue(n + ": the whole card (U1 6.5)", shown(a, "play"));
                        assertTrue(n + ": the quality badge shown", badge.isShown() && badge.getAlpha() > 0.99f && badge.getWidth() > 0);
                        assertTrue(n + ": the badge in the card " + boxOf(badge) + " / " + boxOf(card), inside(badge, card));
                        for (String f : new String[]{"infoTitle", "infoArtist", "more"}) {
                            assertTrue(n + ": the badge clear of " + f, !android.graphics.RectF.intersects(boxOf(badge), boxOf((View) field(a.np, f))));
                        }
                        if (q.startsWith("w1280")) shot(a, "redesign_stage3_badge_g");
                    } finally {
                        c.pause().stop().destroy();
                    }
                }
            }
        } finally {
            AudioInfo.testSpec = null;
        }
    }

    /** The label of {@code v}'s click action for accessibility services (null: none). */
    static String clickLabel(View v) {
        android.view.accessibility.AccessibilityNodeInfo info = v.createAccessibilityNodeInfo();
        for (android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction act : info.getActionList()) {
            if (act.getId() == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) return act.getLabel() == null ? null : act.getLabel().toString();
        }
        return null;
    }

    static float lyricsTextSize(MainActivity a) throws Exception {
        Object l = field(a.np, "lyrics");
        npFrame(a).recycle();   // (sizes are applied as it lays out and draws)
        Field tf = l.getClass().getDeclaredField("tp");
        tf.setAccessible(true);
        return ((android.text.TextPaint) tf.get(l)).getTextSize();
    }

    /** Stage 3 shows the lyrics in large lines (like the reference); the side panel and the phone keep their size. */
    @Test public void infoStageLyricsAreLarge() throws Exception {
        for (String q : new String[]{"w707dp-h700dp-420dpi", "w1280dp-h800dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(1, q.indexOf('d'));
            Player.Track t1 = LocalMusic.songs.get(0);
            try {
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                seedArt(t1);
                cacheLyrics(t1.id, lyricsOf(true, "Glass rain over the quiet city", "Every window holds a little light",
                        "We walk until the morning finds us", "And the river keeps our names", "Hold on, hold on", "Till the colours come back"));
                playTrack(t1, 11_000);
                a.onMini(); idle(1000);
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(n + ": lyrics in the side panel", 1, panel(a));
                // (user 2026-12-01: the tablet's 70% panel has the full-screen layout, so its lyrics are the pane's size)
                boolean splitWide = a.np.wide;
                float inSplit = lyricsTextSize(a);
                if (splitWide) assertTrue(n + ": side panel: the pane's size", inSplit >= Ui.sp(22) - 0.5f && inSplit <= Ui.sp(26) + 0.5f);
                a.np.expand(); idle(1000);
                assertTrue(n + ": stage 3 with lyrics", a.np.wide && panel(a) == 1);
                float big = lyricsTextSize(a);
                // (user 12-03 14:31, "가사 고정은 개뿔": beside the pages on an unfolded screen the split's lyrics are the full
                // screen's lyrics, the same size, so nothing changes as the player widens; was the phone's 26sp)
                if (!splitWide) assertEquals(n + ": side panel: the full screen's size", big, inSplit, 0.5f);
                // (user 2026-12-01, round 2: more lines in view, each across the pane's width: 22 to 26sp, never above the phone's)
                assertTrue(n + ": lyric lines sized for the pane (" + big / Ui.sp(1) + "sp)", big >= Ui.sp(22) - 0.5f && big <= Ui.sp(26) + 0.5f);
                shot(a, "redesign_stage3_lyrics_big_" + n);
                // the notice keeps its size and still wraps inside the pane
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                Lyrics.settingsChanged(); idle(600);
                assertLyricsNoticeFits(n + " stage 3 notice", a);
                if (n.equals("707")) {
                    MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                    Lyrics.settingsChanged(); idle(600);
                    resize(c, FOLDED_SIZE);
                    assertTrue("folded: phone player with the lyrics", !a.np.wide && panel(a) == 1);
                    assertEquals("phone: the usual size", Ui.sp(26), lyricsTextSize(a), 0.5f);
                }
            } finally {
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * What the redesign leaves alone: the phone on its side. (Round 2: the side panel uses the new layout too; the One UI phone player uses the
     * full-bleed layout with its own buttons on the title row.) A style switch on the lyrics page keeps the lyrics.
     */
    @Test public void otherStylesAndLayoutsKeepTheirPlayer() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        android.content.SharedPreferences p = MainActivity.prefs(a);
        try {
            p.edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            a.np.applyStyle();
            seedBitmap(LocalMusic.songs.get(0), banded(640, 0xFFB0207F, 0xFF16C60C));
            playFirstSong(a);
            a.np.open(); idle(1000);
            drawFrame(a);
            assertTrue("G phone: the full-bleed layout", (boolean) field(a.np, "fullBleed"));
            android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
            // (the fixed rule, user 2026-12-01: a third of the free height over the cover, under the status bar)
            assertTrue("G phone: the cover from the left edge, under the status bar and the band " + slot, slot.left == 0
                    && Math.abs(slot.top - (Ui.statusInset + (float) field(a.np, "topBandH"))) <= 0.5f);
            // (U1 4.6: the strip's queue button replaces its lyrics button)
            // (user 2026-12-02, Spotify's layout: one + (like and add) where ⋮ was, ⋮ at the top, shuffle / repeat at the transport's ends; ♡ gone)
            assertTrue("G phone: shuffle on the screen, lyrics not", shown(a, "shuffleBtn") && !shown(a, "lyricsBtn"));
            assertTrue("G phone: reflection built", (int) field(a.np, "reflBuilds") > 0);
            View gt = (View) field(a.np, "title"), ga = (View) field(a.np, "artist");
            int rowMid = (gt.getTop() + ga.getBottom()) / 2;
            View gp = (View) field(a.np, "play");
            int ctrlMid = (gp.getTop() + gp.getBottom()) / 2;
            // (user 2026-12-02, Spotify's layout: one + where ⋮ was, ⋮ at the top, shuffle / repeat at the transport's ends; ♡ gone)
            for (String f : new String[]{"shuffleBtn", "repeatBtn"}) {
                View v = (View) field(a.np, f);
                // (U1 4.3: at the ends of the transport row)
                assertTrue("G phone: " + f + " on the transport row", v.isShown() && v.getTop() > ga.getBottom()
                        && Math.abs((v.getTop() + v.getBottom()) / 2 - ctrlMid) <= Ui.dp(2));
            }
            shot(a, "round2_g_phone_bleed");

            a.np.close(); idle(800);
        } finally {
            p.edit().remove("reflection").commit();
            c.pause().stop().destroy();
        }

        ActivityController<MainActivity> t = launch("w707dp-h700dp-420dpi");
        MainActivity b = t.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(b);
            b.onMini(); idle(1000);
            assertTrue("side panel", b.np.isSide());
            // (round 2, user item C: the side panel gets the new layout, with the strip's add / lyrics / output)
            assertTrue("side panel: the full-bleed layout", (boolean) field(b.np, "fullBleed"));
            int pl = playerLeft(b), W = b.root.getWidth();
            assertEquals("side panel: cover centred in the panel", pl + (W - pl) / 2f, artBig(b).centerX(), Ui.dpf(4));
            // (U1 4.6: the queue button where the lyrics button was)
            // (user 2026-12-01: ☰ and + gone from the strip; its text opens the queue)
            assertTrue("side panel: the text and output on the strip", shown(b, "fromName") && shown(b, "outBtn") && !shown(b, "addBtn") && !shown(b, "queueBtn"));
            // (user 2026-12-02, "버튼배치 스포티파이처럼": shuffle and repeat at the transport row's ends on every layout)
            assertTrue("side panel: shuffle on the transport row, lyrics not shown", shown(b, "shuffleBtn") && !shown(b, "lyricsBtn"));
            shot(b, "redesign_side_panel_unchanged_707");
        } finally {
            t.pause().stop().destroy();
        }

        ActivityController<MainActivity> l = launch("w905dp-h369dp-land-420dpi");
        MainActivity d = l.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(d);
            d.onMini(); idle(1000);
            drawFrame(d);
            assertTrue("on its side: not the full-bleed layout", !(boolean) field(d.np, "fullBleed"));
            // (user 2026-12-01: on its side the tablet's split player, see landscapePhonePlayerFitsTheWindow)
            assertTrue("on its side: the split player", d.np.wide);
        } finally {
            l.pause().stop().destroy();
        }
    }

    // ---------------------------------------------------------------- round 2

    /**
     * Round 2 (user: delete the A style): a stored player_style=prism from an older version is ignored. The whole app is
     * in the G style, the phone player is the full-bleed one with the G look (heart, wave, like and more at the transport's ends), and the
     * Appearance page no longer offers the A / G choice; the "keep tab bar expanded" row (A phone dock only) is gone.
     */
    @Test public void storedPrismStyleIsIgnored() throws Exception {
        for (String lang : new String[]{"en", "ko", "ja"}) {
            android.app.Application app = RuntimeEnvironment.getApplication();
            MainActivity.prefs(app).edit().putString("player_style", "prism").putBoolean("keep_expanded", true).commit();
            ActivityController<MainActivity> c = launch((lang.equals("en") ? "" : lang + "-") + FOLDED);
            MainActivity a = c.get();
            try {
                assertEquals(lang + ": G style app-wide (G card radius)", 26f, Ui.cardRadius(), 0.01f);
                playSpotifySong(a, "Glass Rain");
                a.np.open(); idle(1000);
                assertTrue(lang + ": full-bleed phone player", (boolean) field(a.np, "fullBleed"));
                // (user 2026-12-02, Spotify's layout: + likes and adds, a check once liked)
                int icon = ((Icons.IconView) field(a.np, "plus")).icon;
                assertTrue(lang + ": + for like and add", icon == Icons.PLUS || icon == Icons.CHECK);
                View seek = (View) field(a.np, "seek");
                Field thin = seek.getClass().getDeclaredField("thin");
                thin.setAccessible(true);
                assertTrue(lang + ": the wave seek bar", !thin.getBoolean(seek));
                View more = (View) field(a.np, "shuffleBtn"), play = (View) field(a.np, "play");
                int rowMid = (play.getTop() + play.getBottom()) / 2;
                // (user 2026-12-02, Spotify's layout: shuffle at the start of the transport row)
                assertTrue(lang + ": shuffle at the start of the transport row (U1 4.3)", more.isShown() && more.getRight() <= play.getLeft()
                        && Math.abs((more.getTop() + more.getBottom()) / 2 - rowMid) <= Ui.dp(2));
                if (lang.equals("en")) shot(a, "round2_g_phone_stored_prism");
                a.np.close(); idle(800);

                a.onTab(3, false); idle(500);
                a.push(new Settings.AppearancePage(a)); idle(900);
                String txt = rowsText(a.currentPage());
                assertTrue(lang + ": theme and accent shown:\n" + txt, txt.contains(a.getString(R.string.set_theme)) && txt.contains(a.getString(R.string.set_accent)));
                for (String gone : new String[]{"A style", "A 스타일", "A スタイル", "G style", "G 스타일", "G スタイル",
                        "Keep tab bar expanded", "탭바 항상 펼치기", "タブバーを常に展開"}) {
                    assertTrue(lang + ": no '" + gone + "':\n" + txt, !txt.contains(gone));
                }
                shot(a, "round2_settings_appearance_" + lang);
            } finally {
                MainActivity.prefs(app).edit().remove("player_style").remove("keep_expanded").commit();
                c.pause().stop().destroy();
            }
        }
    }

    /** Round 2 tests: the system bars of a real phone / tablet (Robolectric has none): status bar 32dp, gesture bar 24dp. */
    static void bars(MainActivity a) {
        Ui.statusInset = Ui.dp(32); Ui.navInset = Ui.dp(24);
        a.np.requestLayout();
        ((View) a.np.getParent()).requestLayout();
        idle(300);
    }

    /**
     * Round 2, user item C: the tablet side panel (stage 1) gets the new layout of the phone player at the panel's width:
     * the cover edge to edge in the panel (with its reflection), the page dots, the live lyric line and the "playing from"
     * strip, all inside the panel; the page beside it keeps its touches. Swiping in the panel turns to the lyrics; a drag
     * that starts beside it does not. Expanding gives the centred stage 2 as before, the side panel comes back the same,
     * and folding / unfolding swaps between the phone and side layouts with the same pane.
     */
    @Test public void sidePanelUsesTheNewLayout() throws Exception {
        for (String[] size : new String[][]{{"w707dp-h700dp-420dpi", "707"}, {"w1280dp-h800dp-xhdpi", "1280"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").commit();
                a.np.reflectionChanged();
                bars(a);
                a.onTab(2, false); idle(500);
                Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
                a.push(new Pages.LocalListPage(a, album)); idle(900);
                Page list = a.currentPage();
                seedBitmap(LocalMusic.songs.get(0), banded(640, 0xFFB0207F, 0xFF16C60C));
                playFirstSong(a);
                a.onMini(); idle(1000);
                bars(a);
                drawFrame(a);
                int W = a.root.getWidth(), pl = playerLeft(a), panelW = W - pl;
                if (n.equals("1280")) {
                    // (user 2026-12-01: the tablet's 70% panel takes the full-screen layout, not the phone's)
                    // (user 12-03 16:34, "탐색 3.3 플레이어 6.6일때 플레이어 내부 동작을 폴드 가로처럼": the tablet's 2/3 panel has the
                    // 폴드 울트라 split's one-column layout now, not the full screen's two columns)
                    assertTrue(n + ": side panel with the 폴드 울트라 split's layout", a.np.isOpen() && a.np.isSide() && !a.np.wide && (boolean) field(a.np, "fullBleed"));
                    shot(a, "round2_side_panel_" + n);
                    continue;
                }
                assertTrue(n + ": side panel", a.np.isOpen() && a.np.isSide() && !a.np.wide);
                assertEquals(n + ": panel width", NowPlaying.panelWidth(W), panelW);
                assertTrue(n + ": the side panel uses the new layout", (boolean) field(a.np, "fullBleed"));
                android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
                assertTrue(n + ": cover slot inside the panel (content coordinates) " + slot, slot.left >= 0 && slot.right <= panelW + 0.5f && slot.width() > panelW * 0.6f);
                android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
                assertTrue(n + ": cover drawn in the panel (window) " + art + " left of panel " + pl, art.left >= pl - 0.5f && art.right <= W + 0.5f);
                for (String f : new String[]{"actionPill", "nowLine", "fromName", "outBtn", "play"}) {
                    View v = (View) field(a.np, f);
                    if (f.equals("nowLine")) { int l = leftEdgeInWindow(v); assertTrue(n + ": " + f + " inside the panel", l >= pl && l + v.getWidth() <= W); continue; }
                    assertTrue(n + ": " + f + " shown", v.isShown());
                    int l = leftEdgeInWindow(v);
                    assertTrue(n + ": " + f + " inside the panel (" + l + ".." + (l + v.getWidth()) + " in " + pl + ".." + W + ")",
                            l >= pl - 1 && l + v.getWidth() <= W + 2);
                }
                // (user 2026-12-02, Spotify's layout: one + (like and add) where ⋮ was, ⋮ at the top, shuffle / repeat at the transport's ends; ♡ gone)
                for (String f : new String[]{"lyricsBtn", "vol"}) assertTrue(n + ": " + f + " not on the side panel", !shown(a, f));
                for (String f : new String[]{"shuffleBtn", "repeatBtn"}) assertTrue(n + ": " + f + " on the side panel", shown(a, f));
                assertTrue(n + ": page beside the panel", rightEdgeInWindow(list) <= pl);
                assertTrue(n + ": reflection shown", (float) field(a.np, "reflA") > 0.99f);
                // (user 12-03: no expand button on the side panel)
                assertTrue(n + ": no expand button", !shown(a, "expandBtn"));
                shot(a, "round2_side_panel_" + n);

                // a swipe in the panel changes the song (U1 4.4); back again
                float cy = art.centerY();
                org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider(ds -> new org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(200_000, 0));
                queueThreeSongs(a);
                drag(a, pl + panelW * 0.8f, cy, pl + panelW * 0.2f, cy, 160);
                assertEquals(n + ": swipe in the panel: the next song", 2, LocalMusic.index);
                assertEquals(n + ": still the cover", 0, panel(a));
                idle(3200);
                drag(a, pl + panelW * 0.2f, cy, pl + panelW * 0.8f, cy, 160);
                assertEquals(n + ": swipe back: the song before", 1, LocalMusic.index);
                idle(3200);
                // a sideways drag that starts beside the panel is the page's, not the player's
                drag(a, pl - Ui.dp(20), cy, pl - Ui.dp(200), cy, 160);
                assertEquals(n + ": a drag beside the panel does not turn the page", 0, panel(a));
                assertEquals(n + ": cover page", 0f, mode(a), 0.001f);
                int before = list.scroll.getScrollY();
                dragUp(a, (leftEdgeInWindow(list) + pl) / 2f);
                assertTrue(n + ": the page beside the panel scrolls", list.scroll.getScrollY() > before);
                assertTrue(n + ": still the side panel", a.np.isOpen() && a.np.isSide());

                // stage 2 as before, and back
                a.np.expand(); idle(1000);
                assertTrue(n + ": stage 2", a.np.wide && !a.np.isSide() && panel(a) == 0);
                assertTrue(n + ": stage 2 is not the new layout", !(boolean) field(a.np, "fullBleed"));
                assertEquals(n + ": stage 2 cover centred", stage2CoverX(a, W), artBig(a).centerX(), Ui.dpf(4));
                a.np.collapse(); idle(1000);
                bars(a);
                assertTrue(n + ": side panel again", a.np.isSide() && (boolean) field(a.np, "fullBleed"));
                assertEquals(n + ": same panel width", NowPlaying.panelWidth(W), W - playerLeft(a));

                // fold / unfold with the lyrics page open
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(n + ": lyrics", 1, panel(a));
                resize(c, FOLDED_SIZE);
                bars(a);
                assertTrue(n + ": folded: phone layout", a.np.isOpen() && !a.np.isSide() && (boolean) field(a.np, "fullBleed") && playerLeft(a) == 0);
                assertEquals(n + ": folded: lyrics kept", 1, panel(a));
                resize(c, UNFOLDED_SIZE);
                bars(a);
                // (user 2026-12-01: unfolded from the cover screen's player, the whole window first; the split is a tap away)
                assertTrue(n + ": unfolded: the whole window", a.np.isOpen() && !a.np.isSide() && a.np.wide);
                assertEquals(n + ": unfolded: lyrics kept in the whole window", 1, panel(a));
                a.np.collapse(); idle(1000);
                bars(a);
                assertTrue(n + ": unfolded: side layout", a.np.isOpen() && a.np.isSide() && (boolean) field(a.np, "fullBleed"));
                assertEquals(n + ": unfolded: lyrics kept", 1, panel(a));
                // (U1 4.4: the two swipes above change the song, each one's cover with its own mirror)
                assertTrue(n + ": reflection built a few times at most (" + field(a.np, "reflBuilds") + ")", (int) field(a.np, "reflBuilds") <= 3 + 2);
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().remove("reflection").commit();
                c.pause().stop().destroy();
            }
        }
    }

    /** A {@code px}-square cover of {@code sq}px squares in two strongly different colours. */
    static android.graphics.Bitmap checker(int px, int sq, int a, int b) {
        android.graphics.Bitmap bm = solid(px, px, a);
        android.graphics.Canvas c = new android.graphics.Canvas(bm);
        android.graphics.Paint p = paint(b);
        for (int y = 0; y < px; y += sq) for (int x = (y / sq) % 2 * sq; x < px; x += 2 * sq) c.drawRect(x, y, x + sq, y + sq, p);
        return bm;
    }

    /** Largest step between neighbouring pixels (per channel) and largest second difference in {@code f} inside the box, along rows and columns. */
    /** The largest second difference (per channel, across and down) of the 3x3 averages of {@code f} in the region. */
    static int roughnessOfAverages(android.graphics.Bitmap f, int x0, int y0, int x1, int y1) {
        int w = x1 - x0, h = y1 - y0;
        float[][] avg = new float[3][w * h];
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
            for (int ch = 0; ch < 3; ch++) {
                int sum = 0;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) sum += (f.getPixel(x0 + x + dx, y0 + y + dy) >> (ch * 8)) & 0xFF;
                avg[ch][y * w + x] = sum / 9f;
            }
        }
        float worst = 0;
        for (int ch = 0; ch < 3; ch++) for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
            if (x + 2 < w - 1) worst = Math.max(worst, Math.abs(avg[ch][y * w + x + 2] - 2 * avg[ch][y * w + x + 1] + avg[ch][y * w + x]));
            if (y + 2 < h - 1) worst = Math.max(worst, Math.abs(avg[ch][(y + 2) * w + x] - 2 * avg[ch][(y + 1) * w + x] + avg[ch][y * w + x]));
        }
        return Math.round(worst);
    }

    /** Where {@link #roughness}'s largest second difference lies (diagnostics only): "x,y dir channel v0/v1/v2". */
    static String worstSecond(android.graphics.Bitmap f, int x0, int y0, int x1, int y1) {
        int best = -1; String at = "";
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int c = f.getPixel(x, y);
            for (int[] d : new int[][]{{1, 0}, {0, 1}}) {
                int xb = x + 2 * d[0], yb = y + 2 * d[1];
                if (xb >= x1 || yb >= y1) continue;
                int ca = f.getPixel(x + d[0], y + d[1]), cb = f.getPixel(xb, yb);
                for (int sh = 0; sh <= 16; sh += 8) {
                    int v0 = (c >> sh) & 0xFF, v1 = (ca >> sh) & 0xFF, v2 = (cb >> sh) & 0xFF;
                    int sd = Math.abs(v2 - 2 * v1 + v0);
                    if (sd > best) { best = sd; at = x + "," + y + (d[0] == 1 ? " across " : " down ") + sh + " " + v0 + "/" + v1 + "/" + v2; }
                }
            }
        }
        return at;
    }

    static int[] roughness(android.graphics.Bitmap f, int x0, int y0, int x1, int y1) {
        int step = 0, second = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int c = f.getPixel(x, y);
            for (int[] d : new int[][]{{1, 0}, {0, 1}}) {
                int xa = x + d[0], ya = y + d[1], xb = x + 2 * d[0], yb = y + 2 * d[1];
                if (xb >= x1 || yb >= y1) continue;
                int ca = f.getPixel(xa, ya), cb = f.getPixel(xb, yb);
                for (int sh = 0; sh <= 16; sh += 8) {
                    int v0 = (c >> sh) & 0xFF, v1 = (ca >> sh) & 0xFF, v2 = (cb >> sh) & 0xFF;
                    step = Math.max(step, Math.abs(v1 - v0));
                    second = Math.max(second, Math.abs(v2 - 2 * v1 + v0));
                }
            }
        }
        return new int[]{step, second};
    }

    /**
     * The largest step between two neighbouring rows (per channel) across a horizontal edge at row {@code y} of {@code f}
     * (rows y-3 to y+3), over every 3rd column from {@code x0} to {@code x1}: {step, column, row above the step, columns
     * looked at}. A hard seam between the sharp cover and a blurred mirror is one big step in every column there; a soft
     * one spreads it over many rows. Columns at the cover's own vertical edges (just above and below the window a
     * neighbour 2px away differs by more than 8/255) are left out: there the cover and its mirrored rows are resampled
     * a little differently, a sub-pixel matter of single columns, not a line across.
     */
    static int[] seamStep(android.graphics.Bitmap f, int x0, int x1, int y) {
        int worst = 0, wx = -1, wy = -1, cols = 0;
        for (int x = Math.max(2, x0); x < Math.min(f.getWidth() - 2, x1); x += 3) {
            boolean edge = false;
            for (int row : new int[]{y - 4, y + 4})
                if (!near(f.getPixel(x - 2, row), f.getPixel(x + 2, row), 8)) edge = true;
            if (edge) continue;
            cols++;
            for (int yy = y - 3; yy < y + 3; yy++) {
                int p = f.getPixel(x, yy), q = f.getPixel(x, yy + 1);
                for (int sh = 0; sh <= 16; sh += 8) {
                    int d = Math.abs(((p >> sh) & 255) - ((q >> sh) & 255));
                    if (d > worst) { worst = d; wx = x; wy = yy; }
                }
            }
        }
        return new int[]{worst, wx, wy, cols};
    }

    /** Mean brightness difference of neighbouring pixels in row {@code y} of {@code b}, between x0 and x1. */
    static float rowSharpness(android.graphics.Bitmap b, int y, int x0, int x1) {
        long sum = 0;
        int prev = lum8(b.getPixel(x0, y));
        for (int x = x0 + 1; x < x1; x++) { int l = lum8(b.getPixel(x, y)); sum += Math.abs(l - prev); prev = l; }
        return sum / (float) Math.max(1, x1 - x0 - 1);
    }

    static int lum8(int c) { return (((c >> 16) & 0xFF) * 3 + ((c >> 8) & 0xFF) * 6 + (c & 0xFF)) / 10; }

    /**
     * U1 4.2 completion criteria. A cover of 8px black and white squares, drawn at its own size: its mirror (the near part
     * at full resolution and the far part, drawn as the player draws them, over black) is measured row by row; sharpness
     * is the mean brightness step between neighbouring pixels in a row, averaged over 16 rows (one period of the squares:
     * single rows swing with the squares' rows as the blur grows). (1) 2dp under the edge at least 80% as sharp as the
     * cover's last row; (2) it only gets softer going down (2% leeway); (3) two places 4dp apart differ by at most 20% of
     * the edge's value (no steps); (4) the first mirrored row is as bright as the cover's last row (within 3%); (5) at
     * the end at most 5% of the edge's. Also pictures of the phone player with a light, a dark and a busy cover.
     */
    @Test public void reflectionIsSharpAtTheEdgeAndBlursWithoutSteps() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.np.open(); idle(1000);
            bars(a);
            relayout(a);
            android.graphics.RectF slot = new android.graphics.RectF((android.graphics.RectF) field(a.np, "artBig"));
            int cw = Math.round(slot.width());
            android.graphics.Bitmap cover = checker(cw, 8, 0xFFFFFFFF, 0xFF000000);
            Player.Track t = LocalMusic.songs.get(1);
            seedBitmap(t, cover);
            playTrack(t, 0);
            npFrame(a).recycle(); idle(800); npFrame(a).recycle();
            // (since the Cider-style mirror the full-bleed player draws its mirror with drawImmRefl: the long, progressively
            // blurred strip and its sharp start; the old reflBmp + seamBmp pair is not built any more)
            boolean inline = NowPlaying.inlineBuilds;
            NowPlaying.inlineBuilds = true;
            android.graphics.Bitmap rb = (android.graphics.Bitmap) field(a.np, "reflBmp");
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            float immH = (float) field(a.np, "immReflH");
            float mirrorH = Math.max(0f, (a.np.getHeight() - slot.bottom) * immH) * art.height() / slot.height();
            assertTrue("a mirror long enough to measure (" + mirrorH + ")", mirrorH > Ui.dp(120));
            int W = a.np.getWidth(), H = a.np.getHeight();
            android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(out);
            cv.drawColor(0xFF000000);
            cv.drawBitmap(cover, null, art, new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
            java.lang.reflect.Method draw = NowPlaying.class.getDeclaredMethod("drawImmRefl", android.graphics.Canvas.class,
                    android.graphics.Bitmap.class, float.class);
            draw.setAccessible(true);
            try {
                draw.invoke(a.np, cv, field(a.np, "artBmp"), 1f);
            } finally {
                NowPlaying.inlineBuilds = inline;
            }
            assertNotNull("a mirror", rb);
            assertTrue("built for this cover", field(a.np, "reflFor") == field(a.np, "artBmp"));
            int x0 = Math.max(0, Math.round(art.left)) + 2, x1 = Math.min(W, Math.round(art.right)) - 2;
            int top = (int) Math.ceil(art.bottom), n = Math.min(H - top, (int) Math.floor(mirrorH)) - 1;
            float coverRow = rowSharpness(out, top - 2, x0, x1);
            float[] raw = new float[n];
            for (int y = 0; y < n; y++) raw[y] = rowSharpness(out, top + y, x0, x1);
            float[] sm = new float[n];
            // (one period of the squares as mirrored: since user 2026-12-01 ("이건 미러하니까 보기 좀 그런데") the mirror
            // shows the cover's rows stretched MIRROR_STRETCH times, so the 16-row period is that much longer)
            int hw = Math.round(8 * NowPlaying.MIRROR_STRETCH);
            for (int y = 0; y < n; y++) {
                float sum = 0; int k = 0;
                for (int j = Math.max(0, y - hw); j < Math.min(n, y + hw); j++) { sum += raw[j]; k++; }
                sm[y] = sum / k;
            }
            float edge = sm[0];
            assertTrue("the cover is sharp (" + coverRow + ")", coverRow > 20f);
            StringBuilder first = new StringBuilder();
            for (int j = 0; j < Math.min(n, 24); j += 2) first.append(j).append(':').append(Math.round(raw[j] * 10) / 10f).append(' ');
            // (the sharpest row within 1dp of 2dp under the edge: a mirrored row that falls on the squares' boundary is an
            // even grey whatever the sharpness, and with the cover now a whole square (no crop) one does at 2dp)
            float near2 = 0f;
            for (int j = Math.max(0, Ui.dp(1)); j <= Math.min(n - 1, Ui.dp(3)); j++) near2 = Math.max(near2, raw[j]);
            assertTrue("(1) 2dp under the edge: " + near2 + " vs the cover's last row " + coverRow + " (art " + art + ", slot " + slot
                    + ", window " + W + "x" + H + ", mirror " + mirrorH + "; rows " + first + ")", near2 >= coverRow * 0.8f);
            int step = Ui.dp(4);
            for (int y = 1; y < n; y++) {
                // (in the first 32dp, before the blur takes hold, the window of one period of the squares (rounded to
                // whole rows, MIRROR_STRETCH times 16) ripples by up to 3% with the grey rows on the squares' boundaries,
                // now that the cover is a whole square, user 2026-12-02 "앨범 최대로 보여줘")
                float tol = y < Ui.dp(32) ? 0.03f : 0.02f;
                assertTrue("(2) only softer going down: row " + y + " " + sm[y] + " after " + sm[y - 1], sm[y] <= sm[y - 1] + edge * tol);
            }
            // (user 2026-12-01, "이건 미러하니까 보기 좀 그런데": the blur comes in fast from the edge, so over the first
            // 24dp a 4dp stretch may lose up to 45% of the edge's sharpness; past them 20%, as before)
            for (int y = 0; y + step < n; y++) {
                // (user 2026-12-02, "미러 블러 관해서ㅡ 지금 너무 떠서 이어진다는 느낌은 아님": the blur comes in faster
                // still (BLUR_HOLD 0.04, SHARP_SHARE 0.2), so the fast stretch is the first 32dp)
                if (Math.abs(sm[y] - sm[y + step]) > edge * (y < Ui.dp(32) ? 0.45f : 0.2f)) {
                    StringBuilder prof = new StringBuilder();
                    for (int j = 0; j < Math.min(n, 160); j += 6) prof.append(j).append(':').append(Math.round(sm[j] * 10) / 10f).append(' ');
                    fail("(3) no step: rows " + y + " and " + (y + step) + " (" + sm[y] + ", " + sm[y + step] + ", edge " + edge
                            + "; sharp start " + Math.round(mirrorH * NowPlaying.SHARP_SHARE) + " rows; profile " + prof + ")");
                }
            }
            float bCover = 0, bMirror = 0;
            for (int x = x0; x < x1; x++) { bCover += lum8(out.getPixel(x, top - 1)); bMirror += lum8(out.getPixel(x, top)); }
            assertTrue("(4) the first mirrored row is as bright as the cover's last (" + bMirror / (x1 - x0) + " vs " + bCover / (x1 - x0) + ")",
                    Math.abs(bMirror - bCover) <= bCover * 0.03f);
            assertTrue("(5) soft at the end (" + sm[n - 1] + " of " + edge + ")", sm[n - 1] <= edge * 0.05f);
            out.recycle();
            shot(a, "u1_reflection_checker");

            // pictures: a light, a dark and a busy cover
            int[][] looks = {{0xFFF4F1EA, 0xFFE9C46A}, {0xFF14213D, 0xFF000000}};
            for (int i = 0; i < 3; i++) {
                Player.Track ti = LocalMusic.songs.get(2 + i);
                android.graphics.Bitmap b = i < 2 ? solid(480, 480, looks[i][0]) : checker(480, 6, 0xFFE63946, 0xFF1D3557);
                if (i < 2) {
                    android.graphics.Canvas bc = new android.graphics.Canvas(b);
                    android.graphics.Paint bp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    bp.setColor(looks[i][1]);
                    bc.drawCircle(240, 330, 120, bp);
                    bp.setColor(i == 0 ? 0xFF264653 : 0xFFF4A261);
                    bc.drawRect(40, 400, 440, 470, bp);
                }
                seedBitmap(ti, b);
                playTrack(ti, 0);
                npFrame(a).recycle(); idle(800);
                shot(a, "u1_reflection_" + (i == 0 ? "light" : i == 1 ? "dark" : "busy"));
            }
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }

    /**
     * Round 2, user item L ("the blur looks very unnatural"): the mirror under the cover is a smooth blur, not blocks. A
     * cover of 16px high-contrast squares is drawn; in the mirror (below its first 16dp, down to the page dots) no two
     * neighbouring pixels differ by more than 6/255 in a channel and no second difference is over 4 (blocks of a tiny
     * picture scaled up leave kinks), the seam at the cover's bottom edge is soft (rows +-2 within 24/255 of a straight
     * blend, and, round 2 review, no step over 6/255 between two rows next to the cover's bottom or top edge: a hard
     * one-row step like the one the user saw, 17-21/255, passes the blend check), and nothing is rebuilt over 60 frames.
     */
    @Test public void reflectionIsSmooth() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            bars(a);
            seedBitmap(LocalMusic.songs.get(0), checker(640, 16, 0xFFF4F1EA, 0xFF14213D));
            playFirstSong(a);
            a.np.open(); idle(1000);
            bars(a);
            android.graphics.Bitmap f = npFrame(a);
            int builds = (int) field(a.np, "reflBuilds");
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int W = a.np.getWidth();
            // (U1 4.2: the mirror is sharp at the cover's edge on purpose and blurs as it goes; smooth from half way down
            // to the page dots' row; the user's pick 2026-11-30: from three quarters of the way down, where the blur is
            // meant to be whole)
            int y1 = Math.round(dotsRow(a)) - Ui.dp(10 + 4), y0 = (int) Math.ceil(art.bottom) + Math.round((y1 - art.bottom) * 0.75f);
            assertTrue("a mirror region to look at (" + y0 + ".." + y1 + ")", y1 - y0 >= Ui.dp(12));
            int[] r = roughness(f, 0, y0, W, y1);
            if (r[0] > 6 || r[1] > 4) shot(a, "u1_debug_reflection_smooth");
            assertTrue("mirror: no visible steps (largest neighbour step " + r[0] + "/255, second difference " + r[1]
                    + ", region " + y0 + ".." + y1 + ")", r[0] <= 6);
            assertTrue("mirror: no blocks (largest second difference " + r[1] + " at " + worstSecond(f, 0, y0, W, y1)
                    + ", region " + y0 + ".." + y1 + ", art " + art + ")", r[1] <= 4);
            int sy = Math.round(art.bottom);
            int worst = 0;
            for (int x = 2; x < W - 2; x += 5) {
                int top = f.getPixel(x, sy - 2), bottom = f.getPixel(x, sy + 2);
                for (int k = -1; k <= 1; k++) {
                    int p = f.getPixel(x, sy + k);
                    float t = (k + 2) / 4f;
                    for (int sh = 0; sh <= 16; sh += 8) {
                        float lin = ((top >> sh) & 0xFF) * (1 - t) + ((bottom >> sh) & 0xFF) * t;
                        worst = Math.max(worst, Math.round(Math.abs(((p >> sh) & 0xFF) - lin)));
                    }
                }
            }
            assertTrue("a soft seam at the cover's bottom edge (worst " + worst + "/255 off a straight blend)", worst <= 24);
            // (round 2 review: a hard step of the size the user saw, 17-21/255 in one row, stays within 24 of a straight
            // blend over five rows; here no two rows next to the cover's bottom and top edges differ by more than the
            // 6/255 allowed between neighbours inside the mirror)
            // (user 2026-12-02, Spotify's layout: ⋮ sits at the top right, under the status bar, over the cover's top edge
            // on this screen; its own edges are not a seam: the columns under it are left out)
            android.graphics.RectF moreBox = boxOf((View) field(a.np, "more"));
            int topEnd = moreBox.top <= art.top + 2 && moreBox.bottom >= art.top - 2 ? Math.min(W - 2, (int) moreBox.left - 2) : W - 2;
            int[] seam = seamStep(f, 2, W - 2, sy), topSeam = seamStep(f, 2, topEnd, Math.round(art.top));
            assertTrue("most of both edges looked at (" + seam[3] + ", " + topSeam[3] + " columns)", seam[3] > W / 9 && topSeam[3] > W / 9);
            assertTrue("no hard seam where the cover meets its mirror (a step of " + seam[0] + "/255 at x=" + seam[1] + ", rows " + seam[2] + "-" + (seam[2] + 1) + ")", seam[0] <= 6);
            if (topSeam[0] > 6) shot(a, "u1_debug_reflection_top_seam");
            assertTrue("no hard seam where the cover meets the top band (a step of " + topSeam[0] + "/255 at x=" + topSeam[1] + ", rows " + topSeam[2] + "-" + (topSeam[2] + 1)
                    + "; views there: " + viewsAt(a.np, topSeam[1], topSeam[2] - 3) + ")", topSeam[0] <= 6);
            // (round 2, user item G) the top band mirrors the cover upward into the status-bar wash, as smoothly (left of
            // the grabber, above the sharp seam at the cover's top edge)
            // (U1 4.2: sharp next to the cover, deep by the wash: the part towards the wash)
            int s = Ui.statusInset, ty0 = s + Ui.dp(2), ty1 = ty0 + Math.round((art.top - ty0) * 0.4f);
            // (>= 10dp: with the ratio rule (cover screen 1:1, "상단 최소=상단바 두께") the band here is 25dp, so 40% of it
            // comes to exactly 10dp; the smoothness limits below are unchanged)
            // (user 2026-12-02, Cider-like, picked "Cider처럼 위로 (약 1:4)": the cover sits right under the status bar and
            // the band between is the cover's sharp flip, a few dp; where it is too short to look at, only the status
            // bar's soft wash above it is (topStackOrder))
            if (ty1 - ty0 >= Ui.dp(10)) {
                int[] tr = roughness(f, 0, ty0, W / 2 - Ui.dp(30), ty1);
                assertTrue("top band: no visible steps (" + tr[0] + "/255)", tr[0] <= 6);
                assertTrue("top band: no blocks (second difference " + tr[1] + ")", tr[1] <= 4);
            }
            f.recycle();
            for (int i = 0; i < 60; i++) npFrame(a).recycle();
            assertEquals("not rebuilt per frame", builds, (int) field(a.np, "reflBuilds"));
            shot(a, "round2_blur_mirror");
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * Round 2, user items B and G: the G phone player has the new layout and keeps the G look on the Fold6 cover screen,
     * a 393dp phone and a 16:10 cover screen, with real system bars: full-bleed, the heart, round backgrounds
     * behind prev / play / next, the wave in the accent colour, the HI-RES badge clear of the times, page dots and the live
     * lyric line; no shuffle / repeat / queue / volume. The status-bar area is a blurred wash (no sharp art) and the cover
     * starts below it. The reflection is built once.
     */
    /**
     * User 2026-12-02 ("aac256 저거 무지개 뭔가 촌스러... 좀 더 차분하게") asked for a calm shimmer; user 2026-12-03 ("음질표시
     * 무지개색 이거 적용안될때도 이씀 / 색도 별로 좀 더 눈에 띄는") reversed it: with the setting on, the quality text of an ordinary
     * song is a vivid rainbow, clearly coloured letters.
     */
    @Test public void vividQualityTextWithTheSettingOn() throws Exception {
        AudioInfo.OutputSpec spec = new AudioInfo.OutputSpec();
        spec.deviceName = "Buds"; spec.codec = "AAC"; spec.bits = 16; spec.khz = 44.1f; spec.external = true;
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        AudioInfo.testSpec = spec;
        try {
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_BADGE_RAINBOW, true).commit();
            Player.Track t = new Player.Track();
            t.id = "sp:calm"; t.uri = "spotify:track:calm"; t.name = "Je t'aime"; t.artist = "Prism Band";
            t.album = "Fixture Album"; t.art = "test:art/calm"; t.artSmall = "test:art/small/calm"; t.duration = 201_000L;
            android.graphics.Bitmap cover = solid(640, 640, 0xFF3B4C8C);
            new android.graphics.Canvas(cover).drawRect(80, 80, 560, 560, paint(0xFF9C7BD8));
            seedBitmap(t, cover);
            Player.track = t;
            Player.playing = true;
            Player.progress = 17_000L;
            Player.stamp = android.os.SystemClock.elapsedRealtime();
            Player.notifyAll0();
            for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
            idle(300);
            a.np.open(); idle(1000);
            a.np.badgeLookChanged();
            for (int i = 0; i < 20; i++) { npFrame(a).recycle(); idle(16); }
            idle(1500);
            View badge = (View) field(a.np, "audioBadge");
            assertTrue("the quality text shown", badge.isShown() && badge.getWidth() > 0);
            // (the plateau's glow flows while a song plays (user 12-03 12:42) and takes the cover's colours, bright and
            // saturated behind the letters; held still, and only the letters' pixels are looked at: those the rainbow
            // changes, against the same frame with the setting off)
            Player.playing = false;
            Player.notifyAll0();
            idle(300);
            android.graphics.Bitmap f = npFrame(a);
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_BADGE_RAINBOW, false).commit();
            a.np.badgeLookChanged();
            idle(300);
            android.graphics.Bitmap g = npFrame(a);
            android.graphics.RectF br = boxOf(badge);
            float maxSat = 0f;
            float[] hsv = new float[3], hsv0 = new float[3];
            int changed = 0;
            for (int y = (int) br.top; y < (int) br.bottom; y++) {
                for (int x = (int) br.left; x < (int) br.right; x++) {
                    if (x < 0 || y < 0 || x >= f.getWidth() || y >= f.getHeight()) continue;
                    int px = f.getPixel(x, y), px0 = g.getPixel(x, y);
                    android.graphics.Color.colorToHSV(px, hsv);
                    android.graphics.Color.colorToHSV(px0, hsv0);
                    // (the letters: the pixels the rainbow changes (nothing else differs between the two frames); the
                    // letters are a little see-through over the plateau's coloured glow, so what is measured is the colour
                    // the rainbow adds to them: their saturation with it less without it)
                    if (px != px0) { changed++; maxSat = Math.max(maxSat, hsv[1] - hsv0[1]); }
                }
            }
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_BADGE_RAINBOW, true).commit();
            a.np.badgeLookChanged();
            idle(300);
            shot(a, "u1_badge_vivid");
            // (user 12-03, "무지개보단 조금 톤 죽여달라고 했던거같앙": tinted, not the vivid rainbow of the earlier ask;
            // user 12-03 14:17, "아예 회색": a rainbow that shows, not grey (at 0.3 of the hue it measured 0.043))
            assertTrue("the setting changes the letters (" + changed + " pixels)", changed > 20);
            // (measured as saturation added to see-through 12sp letters over the glow, the 30% tint shows as a few hundredths;
            // the full rainbow of before added well over 0.3)
            assertTrue("rainbow letters, tinted (saturation added " + maxSat + ")", maxSat > 0.07f);
            assertTrue("rainbow letters, muted (saturation added " + maxSat + ")", maxSat < 0.3f);
        } finally {
            AudioInfo.testSpec = null;
            MainActivity.prefs(a).edit().remove(NowPlaying.PREF_BADGE_RAINBOW).commit();
            c.pause().stop().destroy();
        }
    }

    @Test public void gPhoneHasTheNewLayoutAndGLook() throws Exception {
        AudioInfo.OutputSpec spec = new AudioInfo.OutputSpec();
        spec.deviceName = "USB DAC"; spec.codec = "FLAC"; spec.bits = 24; spec.khz = 96f; spec.external = true;
        for (String q : new String[]{FOLDED, "w393dp-h852dp-xxhdpi", "w412dp-h659dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.indexOf('-'));
            int st = Ui.statusInset, nav = Ui.navInset;
            AudioInfo.testSpec = spec;
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").putBoolean("lyrics", true).commit();
                a.np.reflectionChanged();
                bars(a);
                Player.Track t = new Player.Track();
                t.id = "sp:gphone"; t.uri = "spotify:track:gphone"; t.name = "Glass Rain"; t.artist = "Prism Band";
                t.album = "Fixture Album"; t.art = "test:art/gphone"; t.artSmall = "test:art/small/gphone"; t.duration = 201_000L;
                // (busy at the top, for the wash; plain at the bottom, for the square corners check)
                android.graphics.Bitmap cover = checker(640, 16, 0xFFF4F1EA, 0xFF14213D);
                new android.graphics.Canvas(cover).drawRect(0, 320, 640, 640, paint(0xFF0F766E));
                seedBitmap(t, cover);
                cacheLyrics(t.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
                Player.track = t;
                Player.playing = true;
                Player.progress = 61_000L;
                Player.stamp = android.os.SystemClock.elapsedRealtime();
                Player.notifyAll0();
                for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
                idle(300);
                a.np.open(); idle(1000);
                for (int i = 0; i < 40; i++) { npFrame(a).recycle(); idle(16); }
                idle(2000);
                int W = a.np.getWidth(), s = Ui.statusInset;
                android.graphics.Bitmap f = npFrame(a);
                // the status bar area: a soft wash, not the sharp checkered cover
                // (user 2026-12-02, "공간이 정말 없을땐 상단바까지 앨범아트 표시. 투명하게 해서 블러 무시": the short
                // w412dp-h659dp screen has no room for a whole-width cover and the least reflection under the status bar,
                // so its cover starts at the top under the transparent status bar; the others keep the wash)
                boolean underBar = n.equals("w412dp");
                android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
                if (underBar) {
                    assertTrue(n + ": the cover runs up under the status bar " + art, art.top <= 0.5f);
                } else {
                    int[] wash = roughness(f, W / 4, s / 2 - 2, W * 3 / 4, s / 2 + 3);
                    assertTrue(n + ": the status-bar area is a blurred wash (largest step " + wash[0] + ")", wash[0] <= 8);
                    assertTrue(n + ": the sharp cover starts below the status bar " + art, art.top >= s);
                }
                assertBleedLayout(n, a);
                // (user 2026-12-02, Spotify's layout: the heart went into +)
                assertTrue(n + ": a Spotify song: + shown, no heart", shown(a, "plus") && !shown(a, "star"));
                // the G wave in the accent colour over the played part
                View seek = (View) field(a.np, "seek");
                int sx0 = leftIn(seek, a.np), sy0 = topIn(seek, a.np);
                float frac = 61f / 201f, pad = Ui.dpf(10), span = seek.getWidth() - pad * 2;
                int line = sy0 + seek.getHeight() - Ui.dp(7);
                int mx = (int) (sx0 + pad + span * frac / 2), ux = (int) (sx0 + pad + span * 0.85f);
                int onLine = f.getPixel(mx, line);
                assertTrue(n + ": the played line in the accent colour (" + Integer.toHexString(onLine) + " vs " + Integer.toHexString(Ui.ACCENT) + ")", near(onLine, Ui.ACCENT, 40));
                int ink = f.getPixel(mx, line - Ui.dp(6)), bare = f.getPixel(ux, line - Ui.dp(6));
                assertTrue(n + ": the wave rises above the line (" + Integer.toHexString(ink) + " vs " + Integer.toHexString(bare) + ")", !near(ink, bare, 30));
                f.recycle();
                // the HI-RES badge, clear of the times
                View badge = (View) field(a.np, "audioBadge");
                assertTrue(n + ": a hi-res tier", (int) field(a.np, "hiResTier") > AudioInfo.TIER_NONE);
                assertTrue(n + ": the quality badge shown", badge.isShown() && badge.getWidth() > 0);
                for (String tf : new String[]{"elapsed", "remain", "title"}) {
                    assertTrue(n + ": the badge clear of " + tf, !android.graphics.RectF.intersects(boxOf(badge), boxOf((View) field(a.np, tf))));
                }
                assertNotNull(n + ": the live lyric line", nowLineText(a));
                assertTrue(n + ": the live lyric line shown", shown(a, "nowLine"));
                // (U1 4.6: the strip has the queue button; the lyrics come from the live line)
                // (user 2026-12-02, Spotify's layout: shuffle and repeat at the transport's ends)
                for (String g : new String[]{"lyricsBtn", "vol"}) assertTrue(n + ": " + g + " not shown", !shown(a, g));
                for (String g : new String[]{"shuffleBtn", "repeatBtn"}) assertTrue(n + ": " + g + " shown", shown(a, g));
                // (user 2026-12-01: no ☰; the strip's text opens the queue)
                assertTrue(n + ": the text in the strip, no ☰", shown(a, "fromName") && !shown(a, "queueBtn"));
                assertEquals(n + ": the reflection built once", 1, (int) field(a.np, "reflBuilds"));
                shot(a, "round2_g_phone_" + n);
            } finally {
                AudioInfo.testSpec = null;
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().remove("reflection").putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    /** Left of {@code v} in the coordinates of {@code ancestor}. */
    static int leftIn(View v, View ancestor) {
        int x = 0;
        while (v != null && v != ancestor) { x += v.getLeft(); v = (View) v.getParent(); }
        return x;
    }

    /** Largest difference between any two pixels of {@code f} in row {@code y} from {@code x0} to {@code x1} (per channel). */
    static int rowSpread(android.graphics.Bitmap f, int y, int x0, int x1) {
        int[] lo = {255, 255, 255}, hi = {0, 0, 0};
        for (int x = x0; x < x1; x++) {
            int c = f.getPixel(x, y);
            for (int k = 0; k < 3; k++) { int v = (c >> (16 - 8 * k)) & 0xFF; lo[k] = Math.min(lo[k], v); hi[k] = Math.max(hi[k], v); }
        }
        return Math.max(hi[0] - lo[0], Math.max(hi[1] - lo[1], hi[2] - lo[2]));
    }

    static int red(int c) { return (c >> 16) & 0xFF; }
    static int blue(int c) { return c & 0xFF; }

    /**
     * Round 2, user item G: from the top, the status-bar area is a blurred wash of the cover (no sharp art), then a band
     * twice the status bar's height mirrors the cover's top upward (redder towards the cover), then the sharp cover (at
     * 3x the status bar on the Fold6 cover screen), then the downward mirror (bluish from the cover's blue bottom), blurred
     * more deeply where it reaches the controls.
     */
    /**
     * User 2026-12-01 ("기본은 C로 하고 인물 인식되면 B로"): where CoverFill has a fill for the cover (a person in it), the
     * band above the cover and the start of the room under it show the fill, not the mirrors; without one (C) they show
     * the mirrors as before. The fill here is handed out by the test hook: green, the cover rows red.
     */
    @Test public void coverFillReplacesTheMirrorsWhereThereIsOne() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        int GREEN = 0xFF16A34A, RED = 0xFFE11D2E;
        int[] asked = new int[2];
        CoverFill.setTestFill((cov, top, bottom) -> {
            asked[0] = top; asked[1] = bottom;
            android.graphics.Bitmap f = solid(CoverFill.SIZE, top + CoverFill.SIZE + bottom, GREEN);
            new android.graphics.Canvas(f).drawRect(0, top, CoverFill.SIZE, top + CoverFill.SIZE, paint(RED));
            return f;
        });
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            bars(a);
            seedBitmap(LocalMusic.songs.get(0), solid(640, 640, RED));
            playFirstSong(a);
            a.np.open(); idle(1000);
            bars(a);
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int W = a.np.getWidth(), x = W / 2;
            // (user 2026-12-03, "3:4비율로만 확장하고. 확장되는건 아래쪽만. 위쪽은 미러 로직 유지": one 3:4 fill, under the
            // cover only; above it the mirror, as without a fill)
            assertEquals("nothing asked for above the cover", 0, asked[0]);
            assertEquals("3:4: a third of the cover's width under it", Math.round(CoverFill.SIZE * 4f / 3f) - CoverFill.SIZE, asked[1]);
            int above = f.getPixel(x, (int) art.top - Ui.dp(4)), below = f.getPixel(x, (int) art.bottom + Ui.dp(8));
            assertTrue("the red cover mirrored above it (" + Integer.toHexString(above) + ")", red(above) > (above >> 8 & 0xFF) + 40);
            assertTrue("the fill under the cover (" + Integer.toHexString(below) + ")", (below >> 8 & 0xFF) > (below >> 16 & 0xFF) + 40);
            // (user 2026-12-03, "3바이4로 강하게 제한. 미러": past the 3:4 line it is the mirror, never the fill)
            int past = (int) (art.bottom + art.width() / 3f) + Ui.dp(4);
            if (past < f.getHeight()) {
                int p34 = f.getPixel(x, past);
                assertTrue("past 3:4 the mirror, not the fill (" + Integer.toHexString(p34) + ")", (p34 >> 8 & 0xFF) <= (p34 >> 16 & 0xFF) + 40);
            }
            f.recycle();
            shot(a, "u1_cover_fill_b");
            // (user 2026-12-02, "확장된 앨범인지 아닌지 구분법이 뭐지?" → "ㅇㅇ": the ⋮ menu's "Extended cover" shows only now)
            assertTrue("extended: the ⋮ menu offers Extended cover", (boolean) field(a.np, "fillOnCover"));

            CoverFill.setTestFill((cov, top, bottom) -> null);
            a.np.invalidate(); idle(300);
            android.graphics.Bitmap g = npFrame(a);
            int under = g.getPixel(x, (int) art.bottom + Ui.dp(8));
            assertTrue("C: the red cover mirrored under it (" + Integer.toHexString(under) + ")", red(under) > (under >> 8 & 0xFF) + 40);
            g.recycle();
            assertTrue("mirrors: no Extended cover in the ⋮ menu", !(boolean) field(a.np, "fillOnCover"));
        } finally {
            CoverFill.setTestFill(null);
            MainActivity.prefs(a).edit().remove("reflection").commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-01 ("폴드8같은 극단적 화면비 동작도 체크해줘"): the player on extreme shapes, both ways round: a 21:9 and a
     * 22:9 cover screen, a nearly square inner screen and a 4:3 one. The controls are all there, inside the window and not
     * on top of each other, the card is as wide as the cover where it lies under it, and pictures are kept to look at.
     */
    /**
     * User 2026-12-02 on the Fold6 (unfolded 750x873dp, density 2.475; "플래토 작음. 미러 오작동 ... 상단바쪽 좌우도 분리되고
     * 가사뜨는데도 분리되고"): upright it is the cover screen's player, the cover and the backdrop across the whole width with
     * no side bands; on its side the card under the cover is exactly the cover's width. Pictures of the preview, the
     * lyrics and the queue both ways round.
     */
    @Test public void fold6DeviceSizesKeepThePlayerRules() throws Exception {
        for (String q : new String[]{"w750dp-h873dp-396dpi", "w873dp-h750dp-396dpi", "w704dp-h933dp-420dpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.lastIndexOf('-'));
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                bars(a);
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                a.np.open(); idle(1200);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                drawFrame(a); idle(300);
                shot(a, "u1_fold6dev_" + n + "_preview");
                int W = a.np.getWidth();
                android.graphics.RectF cov = artBig(a);
                // (user 2026-12-02 "일반 폴드는 쪼개 봐야지": the Fold6 upright keeps the two-pane player; the cover screen's
                // player is checked on a tall Fold8-like inner screen below)
                boolean upright = q.startsWith("w704");
                if (!upright) assertTrue(n + ": the two-pane player", a.np.wide && !a.np.isSide());
                // (user 2026-12-02 "폴드8 메인같은 긴 비율에서 좌우 스플릿을 사용 안하는걸로. 전체화면은 사용": the tall inner
                // screen has no split beside the pages, the player opens full screen, the tablet's full-window player)
                // (then the decision "가사 전체화면": the phone's full-screen player, the cover across the width, lyrics on
                // the whole width under the small header)
                if (upright) {
                    assertTrue(n + ": the phone's full-screen player (full-bleed, not wide, not the side panel)",
                            (boolean) field(a.np, "fullBleed") && !a.np.wide && !a.np.isSide());
                    assertEquals(n + ": the cover across the width", W, cov.width(), 1f);
                }
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 1); idle(1500);
                drawFrame(a); idle(300);
                shot(a, "u1_fold6dev_" + n + "_lyrics");
                if (!upright) {
                    View card = (View) field(a.np, "infoCard");
                    android.graphics.RectF art = artBig(a);
                    if (card.isShown()) {
                        android.graphics.RectF cr = boxOf(card);
                        boolean under = cr.top >= art.bottom - Ui.dpf(2) && cr.centerX() > art.left && cr.centerX() < art.right;
                        // (user 12-03, "좌우 플래토 길이 왜 다름?": one card width in both columns on its side, the narrower
                        // right column's (past the melt, PLATEAU_FLOAT_DP from both ends) where it is the smaller)
                        float fl = Ui.dpf(NowPlaying.PLATEAU_FLOAT_DP), melt = meltW(a.np, art);
                        float wantW = art.width() + melt - 2f * fl;
                        if ((boolean) field(a.np, "landStage")) wantW = Math.min(wantW, a.np.getWidth() - (art.right + melt) - 2f * fl);
                        if (under) assertEquals(n + ": lyrics: the card as wide as the cover (" + cr + " under " + art + ")", wantW, cr.width(), Ui.dpf(3));
                    }
                }
                sp.invoke(a.np, 2); idle(1500);
                drawFrame(a); idle(300);
                shot(a, "u1_fold6dev_" + n + "_queue");
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                c.pause().stop().destroy();
            }
        }
    }

    @Test public void extremeAspectRatiosKeepThePlayerWhole() throws Exception {
        String[] sizes = {"w411dp-h960dp-420dpi", "w960dp-h411dp-420dpi", "w352dp-h880dp-420dpi", "w880dp-h352dp-420dpi",
                "w832dp-h749dp-420dpi", "w749dp-h832dp-420dpi", "w960dp-h720dp-420dpi", "w720dp-h960dp-420dpi"};
        StringBuilder bad = new StringBuilder();
        for (String q : sizes) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            String n = q.substring(0, q.lastIndexOf('-'));
            try {
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                a.np.open(); idle(1200);
                if (a.np.isSide()) { a.np.expand(); idle(1200); }
                drawFrame(a); idle(300);
                shot(a, "u1_aspect_" + n);
                int W = a.np.getWidth(), H = a.np.getHeight();
                java.util.List<android.graphics.RectF> boxes = new java.util.ArrayList<>();
                // (user 2026-12-02 22:28 KST: on a tall window on its side the preview's card is the whole one in the right
                // column; on a short window on its side (a phone) the preview keeps the folded card in the right column,
                // the song alone, as in Cider's PC player)
                boolean side = (boolean) field(a.np, "landStage"), swap = side && (boolean) field(a.np, "landSwap");
                String[] need = swap ? new String[]{"prev", "play", "next", "title", "seek"}
                        : side ? new String[]{"title"} : new String[]{"prev", "play", "next", "title", "seek"};
                for (String f : need) {
                    View v = (View) field(a.np, f);
                    android.graphics.RectF r = boxOf(v);
                    if (!v.isShown()) { bad.append(n).append(": ").append(f).append(" not shown; "); continue; }
                    if (r.left < -0.5f || r.top < -0.5f || r.right > W + 0.5f || r.bottom > H + 0.5f)
                        bad.append(n).append(": ").append(f).append(" outside the window ").append(r).append("; ");
                    if (!f.equals("title") && !f.equals("infoTitle") && !f.equals("seek")) boxes.add(r);
                }
                for (int i = 0; i < boxes.size(); i++) for (int j = i + 1; j < boxes.size(); j++)
                    if (android.graphics.RectF.intersects(boxes.get(i), boxes.get(j))) bad.append(n).append(": transport buttons overlap; ");
                View card = (View) field(a.np, "infoCard");
                android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                // (the paused cover shrinks to 0.86 about its middle (artScale, the original's "paused" look); the rule is
                // about the cover's place, so measure it at full size: the test's song is paused under Robolectric)
                float ps = ((Ui.Spring) field(a.np, "artScale")).value;
                if (ps > 0.5f && ps < 0.999f) {
                    float hw = art.width() / 2f / ps, hh = art.height() / 2f / ps, cx = art.centerX(), cy = art.centerY();
                    art.set(cx - hw, cy - hh, cx + hw, cy + hh);
                }
                if (card.isShown() && art.width() > 1f) {
                    android.graphics.RectF cr = boxOf(card);
                    // (the fixed rule, under the cover: as wide as it, less the margins from the window's edge)
                    boolean under = cr.top >= art.bottom - Ui.dpf(2) && cr.centerX() > art.left && cr.centerX() < art.right;
                    // (from the window's edge: 16dp on the full window's stage, 12dp on the phone layout, "12dp inside the
                    // window's sides")
                    float m = art.left <= 0.5f ? Ui.dpf(a.np.wide ? NowPlaying.CARD_SIDE_DP : 12f) : 0f;
                    if (under && Math.abs(cr.width() - (art.width() - 2 * m)) > Ui.dpf(2) && Math.abs(cr.width() - art.width()) > Ui.dpf(2)
                            && Math.abs(cr.width() - (art.width() - 2f * Ui.dpf(NowPlaying.PLATEAU_FLOAT_DP))) > Ui.dpf(2)
                            && Math.abs(cr.width() - (art.width() + meltW(a.np, art) - 2f * Ui.dpf(NowPlaying.PLATEAU_FLOAT_DP))) > Ui.dpf(2))
                        bad.append(n).append(": card ").append(cr.width()).append(" vs cover ").append(art.width()).append("; ");
                    if (cr.bottom > H + 0.5f) bad.append(n).append(": card past the bottom ").append(cr).append("; ");
                }
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 1); idle(1500);
                drawFrame(a); idle(300);
                shot(a, "u1_aspect_" + n + "_lyrics");
            } finally {
                c.pause().stop().destroy();
            }
        }
        assertTrue("extreme shapes: " + bad, bad.length() == 0);
    }

    @Test public void topStackOrder() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            bars(a);
            int RED = 0xFFE11D2E, BLUE = 0xFF1D4ED8;
            android.graphics.Bitmap cover = solid(640, 640, RED);
            android.graphics.Canvas cc = new android.graphics.Canvas(cover);
            // (the red top 24px of 640 (15dp here): the band (the fixed share rule) mirrors on past it into
            // the stripes, so it is less red towards the wash; with 128px the whole band mirrored only red)
            // (the blue bottom 4px (about 2dp here): since the mirror shows the cover's rows stretched MIRROR_STRETCH
            // times and blurs fast from its short sharp start (user 2026-12-01, "이건 미러하니까 보기 좀 그런데"), the
            // stripes have to start right at the edge to be seen sharp in it; with 64px the sharp part was all blue)
            // (user 2026-12-02, "이렇게 자연스럽게 만들어": the mirror shows the rows one for one again (MIRROR_STRETCH 1),
            // so the blue bottom is 10px (5dp) to be under the 4dp point, the stripes still within the 8dp point)
            for (int x = 0; x < 640; x += 80) cc.drawRect(x, 24, x + 40, 630, paint(0xFFF4F4F4));
            for (int x = 40; x < 640; x += 80) cc.drawRect(x, 24, x + 40, 630, paint(0xFF181818));
            cc.drawRect(0, 630, 640, 640, paint(BLUE));
            seedBitmap(LocalMusic.songs.get(0), cover);
            playFirstSong(a);
            a.np.open(); idle(1000);
            int s = Ui.statusInset, W = a.np.getWidth();
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            // (user 2026-12-01: the band follows the room left over, NowPlaying.autoTopBand, at most 3 status bars)
            float bandH = (float) field(a.np, "topBandH");
            assertTrue("the automatic band (" + bandH + ")", bandH > 0f);
            assertEquals("the cover under the wash and the band", s + bandH, art.top, 0.5f);
            int wash = f.getPixel(W / 2, s / 2);
            assertTrue("status bar: a soft wash (row spread " + rowSpread(f, s / 2, W / 4, W * 3 / 4) + ")", rowSpread(f, s / 2, W / 4, W * 3 / 4) <= 24);
            // (user 2026-12-01, "상단 최소=상단바 두께": with a thin band the status bar itself mirrors the cover's top, so the
            // wash is the cover's red softened rather than a mix of the whole cover: only "soft" is asked of it now)
            int nearCover = f.getPixel(W / 2, (int) art.top - Ui.dp(3)), nearWash = f.getPixel(W / 2, s + Ui.dp(4));
            assertTrue("top band: reddish next to the cover (" + Integer.toHexString(nearCover) + ")", red(nearCover) > blue(nearCover) + 40);
            if (bandH >= Ui.dp(16)) assertTrue("top band: redder towards the cover (" + Integer.toHexString(nearWash) + " -> " + Integer.toHexString(nearCover) + ")",
                    red(nearCover) - blue(nearCover) > red(nearWash) - blue(nearWash) + 40);
            assertTrue("the sharp cover below the band", near(f.getPixel(W / 2, (int) art.top + Ui.dp(4)), RED, 12));
            int under = f.getPixel(W / 2, (int) art.bottom + Ui.dp(4));
            assertTrue("below the cover: its blue bottom mirrored (" + Integer.toHexString(under) + ")", blue(under) > red(under) + 40);
            View prev = (View) field(a.np, "prev"), play = (View) field(a.np, "play");
            // (between the drawn icons, not the touch areas: since the buttons grew (user 2026-12-01) their touch areas
            // leave only a few dp between them on the cover screen; the icons, 30dp and 38dp, leave the stripes room)
            float pi = Ui.dpf(((Icons.IconView) prev).sizeDp) / 2f, yi = Ui.dpf(((Icons.IconView) play).sizeDp) / 2f;
            int gx0 = Math.round((prev.getLeft() + prev.getRight()) / 2f + pi) + Ui.dp(2), gx1 = Math.round((play.getLeft() + play.getRight()) / 2f - yi) - Ui.dp(2);
            // (U1 4.2: sharp at the cover's edge, fully blurred well before the controls: just past the mirrored blue
            // band, in the mirror's sharp start (8dp down; 44dp before the fast blur, user 2026-12-01), where the stripes show)
            int yUnder = (int) art.bottom + Ui.dp(8), yCtrl = (play.getTop() + play.getBottom()) / 2;
            int cUnder = rowSpread(f, yUnder, gx0, gx1), cCtrl = rowSpread(f, yCtrl, gx0, gx1);
            assertTrue("the mirror is sharper right under the cover than by the controls (" + cUnder + " vs " + cCtrl + ")", cUnder >= 20 && cCtrl * 2 < cUnder);
            f.recycle();
            shot(a, "round2_top_stack_always");

        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            c.pause().stop().destroy();
        }
    }

    /** A 480px cover: light grey, a green left column, and over it a red top band and a blue bottom band. */
    static android.graphics.Bitmap bandedCover() {
        android.graphics.Bitmap b = solid(480, 480, 0xFFD4D4D8);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        c.drawRect(0, 0, 72, 480, paint(0xFF16A34A));
        c.drawRect(0, 0, 480, 72, paint(0xFFDC2626));
        c.drawRect(0, 408, 480, 480, paint(0xFF1D4ED8));
        return b;
    }

    /**
     * Round 2, user item D ("no zoom; use the reflection to fill"): stage 3 shows the whole cover, never cropped, as wide
     * as the left half (or, when the half is wider than the window is tall under the status bar, as tall as that), at
     * its left edge under the status-bar wash and the top band. The rest of the half is the cover's reflection (Always),
     * smooth, or the stage colour (Never); beside a cover narrower than the half (1280x600dp) a soft fill, no sharp
     * pixels. The half's right edge still melts into the stage colour. The mirror is built once: not again while idle,
     * while the cover glides from stage 2 to 3, or after folding (the phone builds its own) and unfolding again.
     */
    @Test public void infoStageShowsTheWholeCover() throws Exception {
        for (String[] size : new String[][]{{"w707dp-h700dp-420dpi", "707"}, {"w1280dp-h800dp-xhdpi", "1280"}, {"w1280dp-h600dp-xhdpi", "1280x600"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").commit();
                a.np.reflectionChanged();
                bars(a);
                seedBitmap(LocalMusic.songs.get(0), bandedCover());
                playFirstSong(a);
                enterStage3(a);
                bars(a);
                npFrame(a).recycle();
                int W = a.np.getWidth(), H = a.np.getHeight(), s = Ui.statusInset;
                float half = W / 2f;
                android.graphics.RectF art3 = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art3"));
                float wantW = Math.min(half, H - s);
                // (the fixed rule, user 2026-12-01: a share of the free height above the cover, mirrored)
                float band = (float) field(a.np, "stageBandH");
                assertEquals(n + ": the whole cover, square like the picture " + art3, 1f, art3.width() / art3.height(), 0.01f);
                assertEquals(n + ": as wide as the half, or as tall as the window under the status bar " + art3, wantW, art3.width(), 1f);
                assertEquals(n + ": at the left edge " + art3, 0f, art3.left, 0.5f);
                assertEquals(n + ": under the status bar and the top band " + art3, s + band, art3.top, 1f);
                android.graphics.Bitmap f = npFrame(a);
                android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                assertTrue(n + ": drawn in that slot " + art, Math.abs(art.left - art3.left) <= 1 && Math.abs(art.top - art3.top) <= 1
                        && Math.abs(art.right - art3.right) <= 1 && Math.abs(art.bottom - art3.bottom) <= 1);
                int in = Ui.dp(6), cy = (int) art.centerY();
                int tl = f.getPixel((int) art.left + in, (int) art.top + in), bl = f.getPixel((int) art.left + in, (int) art.bottom - in);
                int left = f.getPixel((int) art.left + in, cy);
                assertTrue(n + ": the cover's top-left corner is there: red (" + Integer.toHexString(tl) + ")", reddish(tl));
                // (where the card, exactly the cover's width, lies over the cover's foot (a short split window, user
                // 2026-12-02 "앨범 최대로 보여줘") the corner is under it: then the card is what covers it)
                View card0 = (View) field(a.np, "infoCard");
                android.graphics.RectF cb0 = card0.isShown() ? boxOf(card0) : new android.graphics.RectF();
                if ((int) art.bottom - in >= cb0.top - Ui.dp(20) && art.left + in >= cb0.left - 1 && art.left + in <= cb0.right)
                    assertTrue(n + ": the card lies over the cover's lower part (" + cb0 + ", cover " + art + ")", cb0.top < art.bottom && cb0.top > art.top + art.height() * 0.3f);
                else assertTrue(n + ": its bottom-left corner: blue (" + Integer.toHexString(bl) + ")", blueish(bl));
                // (unless the card, lying over the cover's lower part, covers its middle there: 1280x600)
                if (!(cy >= cb0.top - Ui.dp(20) && art.left + in >= cb0.left - 1 && art.left + in <= cb0.right))
                    assertTrue(n + ": its left column: green, not cropped away (" + Integer.toHexString(left) + ")", greenDominant(left));
                else assertTrue(n + ": its top-left still shows above the card (" + cb0 + ")", cb0.top > art.top + Ui.dp(48));
                int stage = (int) field(a.np, "stageColor");
                // (user 2026-12-02, the landscape melt halved, LAND_BLEED_SHARE 0.10 -> 0.05 ("가운데 분할 블러가 좀 긴가?"): on its
                // side the pixel looked at is inside the narrower melt, 40% of the way across it, not 12dp past the edge)
                // (upright, user 12-03 "COVER VISIBILITY: the original cover always fully visible": the cover is whole up to
                // the half, nothing of it faded, and the blurred background runs on from its edge; no seam there: the first
                // pixels past the half carry the cover's edge on, looked at 2px past it)
                float meltDx = (boolean) field(a.np, "landStage") ? Math.min(Ui.dpf(12), meltW(a.np, art) * 0.4f) : 2f;
                int edge = f.getPixel((int) half - 2, cy), beyond = f.getPixel((int) (half + meltDx), cy);
                StringBuilder across = new StringBuilder();
                for (int x = (int) half - 6; x <= (int) (half + meltW(a.np, art) + 4) && x < W; x += 2) across.append(' ').append(Integer.toHexString(f.getPixel(x, cy)));
                assertTrue(n + ": the right edge melts into the background (" + Integer.toHexString(edge) + " vs " + Integer.toHexString(beyond) + "); land "
                        + field(a.np, "landStage") + ", half " + half + ", cover " + art + ", melt " + meltW(a.np, art) + ", stage " + Integer.toHexString(stage)
                        + ", across from " + ((int) half - 6) + " by 2:" + across, near(edge, beyond, 40));
                int ry = (int) art.bottom + Ui.dp(24);
                boolean mirror = ry + Ui.dp(8) < H;
                assertEquals(n + ": room for the reflection under the cover", !n.equals("1280x600"), mirror);
                if (mirror) {
                    int rp = f.getPixel(W / 4, ry);
                    // (where the card lies over the cover's foot and the mirror under it (707x700 since the fold-upright
                    // decision, the card exactly the cover's width), the glass card shows there, not the mirror)
                    View cardM = (View) field(a.np, "infoCard");
                    android.graphics.RectF cbM = cardM.isShown() ? boxOf(cardM) : new android.graphics.RectF();
                    if (!(cbM.contains(W / 4f, ry) || (cbM.left <= W / 4f && cbM.right >= W / 4f && ry >= cbM.top - Ui.dp(20) && ry <= cbM.bottom + Ui.dp(20))))
                    assertTrue(n + ": Always: the cover's blue bottom mirrored under it (" + Integer.toHexString(rp) + ")", blueish(rp));
                    // (below the info card where it lies over that part of the reflection: 1280x800)
                    View card = (View) field(a.np, "infoCard");
                    // (U1 4.2: sharp at the cover's edge on purpose, blurring as it goes: from half way down to the
                    // window's bottom, as reflectionIsSmooth looks from half way down)
                    // (U1 4.2, the user's pick 2026-11-30: sharp at the cover's edge on purpose, looked at from three
                    // quarters of the way down to what ends it, the card with the controls or the window's bottom)
                    // (the window's last 24dp darken for the navigation bar: not the mirror)
                    int end = card.isShown() && card.getTop() > art.bottom ? card.getTop() - Ui.dp(4) : H - Ui.dp(24);
                    int r0 = Math.max((int) Math.ceil(art.bottom) + Ui.dp(16), Math.round(art.bottom + (end - art.bottom) * 0.75f));
                    int r1 = Math.min(end, Math.max(ry + Ui.dp(32), r0 + Ui.dp(48)));
                    // (below the card past its shadow, Glass: 14dp blur 4dp down; U1 6.5: in the 1280x800 window the
                    // card always holds the controls and with its shadow reaches the window's bottom: nothing left to see)
                    // (where it is drawn: its layout moved by its translation)
                    android.graphics.RectF cb = boxOf(card);
                    // (with the strip docked under the card, user 2026-12-01: the two are one glass block over the mirror)
                    View stripV = (View) field(a.np, "wideStrip");
                    if (card.isShown() && stripV.isShown()) cb.union(boxOf(stripV));
                    boolean covered = card.isShown() && cb.top < r1 && cb.bottom + Ui.dp(20) > r0;
                    if (covered) r0 = (int) Math.ceil(cb.bottom) + Ui.dp(20);
                    // (and clear of the card's shadow above it too: the rows just over a card under the window's middle
                    // carry the shadow's edge, not the mirror)
                    boolean shadowAbove = !covered && card.isShown() && cb.top >= r1 && cb.top - Ui.dp(20) < r1;
                    if (shadowAbove) r1 = (int) Math.floor(cb.top) - Ui.dp(20);
                    if ((!covered && !shadowAbove) || r1 - r0 >= Ui.dp(12)) {
                        assertTrue(n + ": a reflection to look at (" + r0 + ".." + r1 + ")", r1 - r0 >= Ui.dp(12));
                        int[] r = roughness(f, Ui.dp(8), r0, (int) (half * 0.7f), r1);
                        if (r[0] > 6 || r[1] > 4) shot(a, "u1_debug_stage_mirror_" + n);
                        assertTrue(n + ": the reflection is smooth (step " + r[0] + ", second difference " + r[1] + "; rows " + r0 + ".." + r1
                                + ", cover " + art + ", card " + cb + (card.isShown() ? "" : " hidden") + ", window " + H + ")",
                                r[0] <= 6 && r[1] <= 4);
                    } else if (covered) {
                        assertTrue(n + ": the card and its shadow reach the window's dark bottom edge (" + cb.bottom + " of " + H + ")", cb.bottom + Ui.dp(20 + 12) > H - Ui.dp(24));
                    }
                    // (U1 8.2 A: the stage beside it is a gradient: the background just past the half)
                    // (the melt goes past the half when the cover takes the whole half, user 2026-12-01)
                    java.lang.reflect.Method se = NowPlaying.class.getDeclaredMethod("seamEndX");
                    se.setAccessible(true);
                    float meltEnd = Math.max(half, (float) se.invoke(a.np));
                    int re = f.getPixel((int) meltEnd - 2, ry), rb = f.getPixel((int) meltEnd + Ui.dp(12), ry);
                    assertTrue(n + ": the reflection melts into the stage colour at the right edge too (" + Integer.toHexString(re) + " vs " + Integer.toHexString(rb) + ")", near(re, rb, 40));
                } else if ((boolean) field(a.np, "landStage")) {
                    // (on its side, user 2026-12-01 "앨범이 실제로 5를 잡고 블러가 그 밖으로": past the cover its last stretch
                    // mirrored, melting out; the gap is that melt, which continues the cover at its edge without a seam)
                    // (above the card where it lies over the cover's lower part: the card is the cover's width, so its own
                    // edge is on the cover's edge there)
                    int my = (int) Math.max(art.top + Ui.dp(8), Math.min(art.centerY(), cb0.top - Ui.dp(24)));
                    int pin = f.getPixel((int) art.right - 3, my), pout = f.getPixel((int) art.right + 2, my);
                    assertTrue(n + ": the cover runs on mirrored past its edge (" + Integer.toHexString(pin) + " vs " + Integer.toHexString(pout) + ")", near(pin, pout, 24));
                } else {
                    // a landscape half: beside the cover a soft fill, no sharp pixels
                    int gx0 = (int) art.right + Ui.dp(4), gx1 = (int) half - Ui.dp(4);
                    assertTrue(n + ": a gap beside the cover (" + gx0 + ".." + gx1 + ")", gx1 - gx0 > Ui.dp(40));
                    // (above the window's dark bottom edge, and above the card with the controls and its shadow where it
                    // reaches into the gap: U1 6.5, always shown)
                    View gc = (View) field(a.np, "infoCard");
                    android.graphics.RectF gb = boxOf(gc);
                    int gy1 = H - Ui.dp(24);
                    if (gc.isShown() && gb.right > gx0 && gb.left < gx1) gy1 = Math.min(gy1, (int) gb.top - Ui.dp(20));
                    assertTrue(n + ": a gap to look at (" + (s + Ui.dp(8)) + ".." + gy1 + ")", gy1 - (s + Ui.dp(8)) > Ui.dp(40));
                    // (U1 8.2 A: the gap fades into the stage's dithered gradient, so two dithered layers meet there and
                    // their noise alone reaches second differences of 7/255: the second difference is taken over 3x3
                    // averages, which keeps a kink of blocks but not single-pixel dither; steps as before)
                    int[] g = roughness(f, gx0, s + Ui.dp(8), gx1, gy1);
                    g[1] = roughnessOfAverages(f, gx0, s + Ui.dp(8), gx1, gy1);
                    if (g[0] > 6 || g[1] > 4) {
                        shot(a, "u1_debug_stage_gap_" + n);
                        // (where the roughest rows are: each row's own largest second difference, every 8th row)
                        StringBuilder rows = new StringBuilder();
                        for (int y = s + Ui.dp(8); y < gy1; y += 8) rows.append(y).append(':').append(roughness(f, gx0, y, gx1, Math.min(gy1, y + 8))[1]).append(' ');
                        System.out.println("SirenGap " + n + " x " + gx0 + ".." + gx1 + " rows " + rows);
                    }
                    assertTrue(n + ": the gap is soft (step " + g[0] + ", second difference " + g[1] + ", x " + gx0 + ".." + gx1 + ", y " + (s + Ui.dp(8)) + ".." + gy1 + ")", g[0] <= 6 && g[1] <= 4);
                }
                f.recycle();
                shot(a, "round2_stage3_" + n + "_always");
                // built once: not again while idle
                int builds = (int) field(a.np, "reflBuilds");
                idle(1000);
                for (int i = 0; i < 10; i++) npFrame(a).recycle();
                assertEquals(n + ": not rebuilt while idle", builds, (int) field(a.np, "reflBuilds"));
                // nor while the cover glides between stage 2 and 3
                Field sk = NowPlaying.class.getDeclaredField("sideK");
                sk.setAccessible(true);
                View content = (View) field(a.np, "content");
                boolean glided = false, leftHalf = true;
                float leftEdge = Math.max(a.np.getWidth() / 2f, (float) field(a.np, "stageHalf")) + 1f;
                for (float k = 0.1f; k <= 1.001f; k += 0.15f) {
                    sk.setFloat(a.np, Math.min(1f, k));
                    content.requestLayout();
                    idle(16);
                    npFrame(a).recycle();
                    android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
                    glided |= Math.abs(slot.centerX() - art3.centerX()) > Ui.dp(20);
                    leftHalf &= slot.left >= -1f && slot.right <= leftEdge;
                }
                sk.setFloat(a.np, 1f);
                content.requestLayout();
                idle(16);
                npFrame(a).recycle();
                // (U1 7.1: two columns put the cover in the left half in stage 2 too: it moves a little between the two places but never leaves that half)
                if ((boolean) field(a.np, "twoCol")) assertTrue(n + ": two columns: the cover stays in the left half", leftHalf);
                else assertTrue(n + ": the cover glided", glided);
                assertEquals(n + ": not rebuilt while gliding from stage 2 to 3", builds, (int) field(a.np, "reflBuilds"));
                if (n.equals("707")) {
                    // fold (the phone builds its own mirror) and unfold: stage 3's is kept
                    java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                    sp.setAccessible(true);
                    resize(c, FOLDED_SIZE);
                    bars(a);
                    sp.invoke(a.np, 0); idle(1200);
                    npFrame(a).recycle();
                    int folded = (int) field(a.np, "reflBuilds");
                    assertTrue(n + ": folded: the phone built its mirror", folded > builds);
                    resize(c, UNFOLDED_SIZE);
                    bars(a);
                    sp.invoke(a.np, 2); idle(1200);
                    assertTrue(n + ": stage 3 again", a.np.wide && !a.np.isSide() && panel(a) == 2);
                    npFrame(a).recycle();
                    assertEquals(n + ": unfolded: stage 3's mirror was kept", folded, (int) field(a.np, "reflBuilds"));
                }

            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().remove("reflection").commit();
                // (the image cache outlives the test: leave the usual cover for the tests after this one)
                seedArt(LocalMusic.songs.get(0));
                c.pause().stop().destroy();
            }
        }
    }

    // ---------------------------------------------------------------- round 2, part HI

    static float chromeK(MainActivity a) throws Exception { return (float) field(a.np, "chromeK"); }

    static long now() { return android.os.SystemClock.uptimeMillis(); }

    /** Lets time pass until the clock reads {@code t}. */
    static void idleUntil(long t) {
        while (now() < t) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(Math.min(16, t - now())));
    }

    /** NowPlaying.LYRICS_HIDE_MS: sets it to {@code ms} (unless negative) and returns what it was. */
    static long lyricsHideMs(long ms) throws Exception {
        Field f;
        try { f = NowPlaying.class.getDeclaredField("LYRICS_HIDE_MS"); } catch (NoSuchFieldException e) { return 5000L; }
        f.setAccessible(true);
        long was = f.getLong(null);
        if (ms >= 0) f.setLong(null, ms);
        return was;
    }

    /** Bottom of the part of the lyrics view the lyrics are shown in, in the view's coordinates. */
    static float lyricsViewportBottom(MainActivity a) throws Exception {
        Object l = field(a.np, "lyrics");
        java.lang.reflect.Method m;
        try { m = l.getClass().getDeclaredMethod("vpBottom"); } catch (NoSuchMethodException e) { return ((View) l).getHeight(); }
        m.setAccessible(true);
        return (float) m.invoke(l);
    }

    static Lyrics.Result manyLines(int n) {
        String[] lines = new String[n];
        for (int i = 0; i < n; i++) lines[i] = "Line " + (i + 1) + " of the song that is sung";
        return lyricsOf(true, lines);
    }

    /**
     * An empty spot of the lyrics page: the top centre, where the grabber was before U1 3.2 removed it (the same
     * point: 7dp under the status bar, plus half its 5dp height and 4dp), which does nothing when tapped.
     */
    static void tapGrabber(MainActivity a) throws Exception {
        View content = (View) field(a.np, "content");
        float x = playerLeft(a) + content.getWidth() / 2f, y = Ui.statusInset + Ui.dpf(7) + Ui.dpf(2.5f) + Ui.dp(4);
        long t = now();
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 40, android.view.MotionEvent.ACTION_UP, x, y, 0));
        idleUntil(t + 400);
    }

    /**
     * Round 2, user item H: on the lyrics page of the phone player and of the side panel the title row, progress,
     * transport and strip fade out after 5 s without a touch and the lyrics run down to the bottom of the screen. A tap
     * brings them back and presses nothing; they hide again later. Scrolling the lyrics puts it off; with TalkBack
     * exploring by touch they never hide; a longer accessibility timeout ("Time to take action") is honoured.
     */
    /** User 2026-12-02, "왜 탐색기 뒤로 가는데 스플릿뷰가 닫히지?": in the split, back goes back in the explorer first. */
    @Test public void splitBackGoesBackInTheExplorerFirst() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            playTrack(t1, 6000);
            a.onTab(2, false); idle(500);
            Widgets.Item album = LocalMusic.group("lalbum:5", LocalMusic.tracksFor("lalbum:5"), true);
            a.push(new Pages.LocalListPage(a, album)); idle(900);
            a.onMini(); idle(1000);
            assertTrue("the split", a.np.isSide() && a.np.isOpen());
            // (user 2026-12-02 "끌고가는거에 맞출수 있나?": a drag down of the panel widens the pages with the finger)
            Field hf = MainActivity.class.getDeclaredField("pageHost");
            hf.setAccessible(true);
            View host = (View) hf.get(a);
            int inset = a.playerInsetPx();
            a.splitDrag(0.5f); idle(100);
            assertEquals("half a drag: the pages take half the panel's room", inset / 2f,
                    ((android.widget.FrameLayout.LayoutParams) host.getLayoutParams()).rightMargin, 2f);
            a.splitDrag(0f); idle(100);
            assertEquals("back: the panel's room again", inset, ((android.widget.FrameLayout.LayoutParams) host.getLayoutParams()).rightMargin);
            a.onBackPressed(); idle(900);
            assertTrue("back: the split stays", a.np.isSide() && a.np.isOpen());
            assertTrue("back: the explorer went back", !(a.currentPage() instanceof Pages.LocalListPage));
            a.onBackPressed(); idle(900);
            assertTrue("back from the explorer's first page: the split closes", !a.np.isOpen() || a.np.openP < 0.5f);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-02 on the Fold6 on its side, "5:5로 쪼개는데 하단바 왜이래": opening the 50:50 split, the tabs slid from
     * their place beside the music bar to the middle of the left half. They stay where they were, inside the pages' half.
     */
    @Test public void splitKeepsTheTabsInPlace() throws Exception {
        ActivityController<MainActivity> c = launch("w873dp-h750dp-396dpi");
        MainActivity a = c.get();
        try {
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            playTrack(t1, 6000);
            idle(1000);
            drawFrame(a);
            android.graphics.RectF before = new android.graphics.RectF(a.dock.pill);
            assertTrue("the music bar beside the tabs", a.dock.mini.width() > Ui.dpf(100) && a.dock.mini.left > before.right);
            a.onMini(); idle(1200);
            assertTrue("the split", a.np.isSide() && a.np.isOpen());
            drawFrame(a);
            android.graphics.RectF after = new android.graphics.RectF(a.dock.pill);
            shot(a, "u1_split_tabs_in_place");
            assertEquals("the tabs keep their place (" + before + " -> " + after + ")", before.left, after.left, Ui.dpf(2));
            assertEquals("and their size", before.width(), after.width(), Ui.dpf(2));
            assertTrue("inside the pages' half (" + after + ", pages " + (a.root.getWidth() - a.playerInsetPx()) + ")",
                    after.right <= a.root.getWidth() - a.playerInsetPx());
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-02 on the Fold6 on its side (recording), "곡 제목이 플래토 있는걸 데려가지 않고 어디선가 솟아옴": as the lyrics
     * open the card glides from the right column to under the cover; the song's title goes with it, on the card all the
     * way, never rising from the bottom-left corner.
     */
    @Test public void titleTravelsWithThePlateau() throws Exception {
        ActivityController<MainActivity> c = launch("w873dp-h750dp-396dpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playFirstSong(a);
            a.np.open(); idle(1000);
            if (a.np.isSide()) { a.np.expand(); idle(1200); }
            assertTrue("the wide player", a.np.wide);
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            sp.invoke(a.np, 1);
            StringBuilder bad = new StringBuilder();
            int seen = 0;
            for (int i = 0; i < 60; i++) {
                idle(16);
                View card = (View) field(a.np, "infoCard");
                android.graphics.RectF cb = boxOf(card);
                for (String f : new String[]{"title", "infoTitle"}) {
                    View v = (View) field(a.np, f);
                    if (!v.isShown() || v.getAlpha() < 0.05f) continue;
                    seen++;
                    android.graphics.RectF vb = boxOf(v);
                    if (!(vb.centerX() >= cb.left && vb.centerX() <= cb.right && vb.centerY() >= cb.top && vb.centerY() <= cb.bottom))
                        bad.append(i).append(' ').append(f).append(' ').append(vb).append(" card ").append(cb).append("; ");
                }
            }
            assertTrue("a title shown while it glides", seen > 20);
            assertTrue("the title is on the card all the way: " + bad, bad.length() == 0);
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-02 ("일반 폰 / 일반 폴더블 / 와이드 폴더블 / 태블릿에서 조합 가능한 모든 화면 비율 예를 스크린샷 만들고 내가
     * 응답할게"): every device's window, both ways round and as an Android split-screen half, with the pages and the music
     * bar, the player as the music bar opens it, its lyrics, and where that is the split beside the pages the full-screen
     * player and its lyrics too. Pictures u1_matrix_NN_*, numbered for the user's answers.
     */
    @Test public void screenMatrixPictures() throws Exception {
        String[][] wins = {
            {"phone", "w393dp-h852dp-xxhdpi"}, {"phone_land", "w852dp-h393dp-xxhdpi"},
            {"fold6_cover", "w369dp-h905dp-420dpi"}, {"fold6_cover_land", "w905dp-h369dp-420dpi"},
            {"fold6_inner", "w750dp-h873dp-396dpi"}, {"fold6_inner_land", "w873dp-h750dp-396dpi"},
            {"fold6_half_lr", "w373dp-h873dp-396dpi"}, {"fold6_half_tb", "w750dp-h434dp-396dpi"},
            {"fold8_cover", "w475dp-h751dp-420dpi"}, {"fold8_cover_land", "w751dp-h475dp-420dpi"},
            {"fold8_inner", "w704dp-h933dp-420dpi"}, {"fold8_inner_land", "w933dp-h704dp-420dpi"},
            {"fold8_half_lr", "w466dp-h704dp-420dpi"}, {"fold8_half_tb", "w704dp-h466dp-420dpi"},
            {"tab_land", "w1400dp-h876dp-xhdpi"}, {"tab_port", "w876dp-h1400dp-xhdpi"},
            {"tab_half_lr", "w698dp-h876dp-xhdpi"}, {"tab_half_tb", "w876dp-h698dp-xhdpi"},
        };
        int[] no = {1};
        // (the mirrors are built off the UI thread on the device; here at once, so every picture carries them, user
        // 2026-12-02 "미러 미적용은 예시라서?")
        boolean inline0 = NowPlaying.inlineBuilds;
        NowPlaying.inlineBuilds = true;
        try {
        for (String[] w : wins) {
            ActivityController<MainActivity> c = launch(w[1]);
            MainActivity a = c.get();
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                Player.Track t1 = LocalMusic.songs.get(0);
                seedArt(t1);
                cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song",
                        "Fourth line of the song", "Fifth line of the song", "Sixth line of the song", "Seventh line of the song"));
                playTrack(t1, 6000);
                bars(a);
                idle(900);
                drawFrame(a);
                matrixShot(a, no, w[0], "pages");
                a.onMini(); idle(1400);
                drawFrame(a);
                boolean side = a.np.isSide();
                matrixShot(a, no, w[0], side ? "split" : "player");
                java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
                sp.setAccessible(true);
                sp.invoke(a.np, 1); idle(1500);
                drawFrame(a);
                matrixShot(a, no, w[0], side ? "split_lyrics" : "lyrics");
                if (side) {
                    sp.invoke(a.np, 0); idle(1200);
                    a.np.expand(); idle(1400);
                    drawFrame(a);
                    matrixShot(a, no, w[0], "full");
                    sp.invoke(a.np, 1); idle(1500);
                    drawFrame(a);
                    matrixShot(a, no, w[0], "full_lyrics");
                }
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
        } finally {
            NowPlaying.inlineBuilds = inline0;
        }
    }

    private static void matrixShot(MainActivity a, int[] no, String win, String state) throws Exception {
        shot(a, String.format(java.util.Locale.ROOT, "u1_matrix_%02d_%s__%s", no[0]++, win, state));
    }

    @Test public void lyricsPageGoesFullScreen() throws Exception {
        for (String[] size : new String[][]{{FOLDED, "folded"}, {"w707dp-h700dp-420dpi", "side707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            Player.Track t1 = LocalMusic.songs.get(0);
            android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) a.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
            long hideMs = lyricsHideMs(-1);
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                // (user 12-03 20:50 "그 구분을 없애지고": the lyrics page has one look now (lyricsPageHasOneLookWithTheSmallPlateau);
                // the two looks it had (the controls hidden after a while, a tap bringing them back) stay checked here,
                // with our own lines (Accompanist off), as they are kept behind the switch)
                NowPlaying.LYRICS_ONE_MODE = false;
                PlayerLyricsAcc.ON = false;
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                seedArt(t1);
                cacheLyrics(t1.id, manyLines(40));
                playTrack(t1, 26_000);
                a.onMini();
                idle(1000);
                bars(a);
                assertTrue(n + ": the new layout", (boolean) field(a.np, "fullBleed") && a.np.isSide() == n.startsWith("side"));
                // (times are read from the clock: Robolectric's clock runs ahead of idle() while something animates)
                long t0 = now();
                ((View) field(a.np, "nowLine")).performClick(); idle(900);
                assertEquals(n + ": lyrics page", 1, panel(a));
                float vb0 = lyricsViewportBottom(a);
                // (user 2026-12-02, "가사 전체화면 진입 ... 3.5초": the wait is 3.5 s from the page settling, not 5)
                idleUntil(t0 + 2800);
                assertTrue(n + ": still there after 2.8 s", shown(a, "play") && shown(a, "seek"));
                idleUntil(t0 + 4900);
                // (user 2026-12-01, "가사 전체화면 띄웠을때 맨 아래 컨트롤 버튼 필요함" / "커버화면만": on the cover screen
                // previous / play / next stay; in the split's side panel too, user 2026-12-02 "스플릿 뷰에서도 가사 전체화면
                // 아래쪽 플레이어 추가"; elsewhere they hide with the rest)
                boolean keep = n.equals("folded") || n.equals("side707");
                // (the header (title, artist, …) stays at the top, user 2026-12-02 "스플릿뷰 가사모드 맨 위에 그거 없다")
                for (String f : keep ? new String[]{"seek", "actionPill", "fromName"} : new String[]{"seek", "prev", "play", "next", "actionPill", "fromName"}) {
                    View v = (View) field(a.np, f);
                    assertEquals(n + ": after 3.5 s without a touch " + f + " is hidden (takes no taps)", View.INVISIBLE, v.getVisibility());
                }
                for (String f : new String[]{"title", "more"}) assertTrue(n + ": the header's " + f + " stays", shown(a, f));
                if (keep) for (String f : new String[]{"prev", "play", "next"}) assertTrue(n + ": " + f + " stays at the foot", shown(a, f));
                assertEquals(n + ": controls gone", 0f, chromeK(a), 0.001f);
                float vb1 = lyricsViewportBottom(a);
                // (cover screen: the transport stays at the foot, so the lyrics gain the seek row and the pill only)
                assertTrue(n + ": the lyrics run down into the space (" + vb0 + " -> " + vb1 + ")", vb1 > vb0 + Ui.dp(keep ? 60 : 100));
                View lv = (View) field(a.np, "lyrics");
                // (cover screen: down to just above the transport that stays, user 2026-12-01; elsewhere the bottom of the
                // screen)
                View playV = (View) field(a.np, "play");
                // (where it is drawn: on the cover screen it came down to the foot, user 2026-12-01 "플레이어 버튼 맨 아래로")
                float playTopNow = topIn(playV, a.np) + playV.getTranslationY();
                if (keep) assertTrue(n + ": play down at the foot (" + (playTopNow + playV.getHeight()) + " of " + a.np.getHeight() + ")",
                        playTopNow + playV.getHeight() >= a.np.getHeight() - Ui.navInset - Ui.dp(24));
                // (the lines end above the lyrics' buttons' row there, user 2026-12-01: the buttons covered the last lines)
                float row = Ui.dpf(NowPlaying.SING_ROW_DP);
                if (keep) assertTrue(n + ": down to just above the buttons over the transport", topIn(lv, a.np) + vb1 >= playTopNow - Ui.dp(24) - row
                        && topIn(lv, a.np) + vb1 <= playTopNow - row + 1);
                else assertTrue(n + ": down to the bottom of the screen", topIn(lv, a.np) + vb1 >= a.np.getHeight() - Ui.navInset - Ui.dp(24));
                if (keep) {
                    // (user 2026-12-01 "sing 이랑 기타 버튼도 그 위에": the lyrics' buttons in a row just above the transport)
                    npFrame(a);   // (the buttons are placed as the lyrics are drawn)
                    android.graphics.RectF sr = (android.graphics.RectF) own(lv, "setRect");
                    float sTop = topIn(lv, a.np) + sr.top, sBot = topIn(lv, a.np) + sr.bottom, pTop = playTopNow;
                    assertTrue(n + ": the lyrics' buttons just above the transport (" + sTop + ".." + sBot + ", play at " + pTop + ")",
                            !sr.isEmpty() && sBot <= pTop && sBot >= pTop - Ui.dp(48));
                    assertTrue(n + ": the lines end above the buttons (" + (topIn(lv, a.np) + vb1) + ", buttons from " + sTop + ")", topIn(lv, a.np) + vb1 <= sTop);
                    // (user 2026-12-02 "이 상태에서 버튼 누르면 가사 전체화면 풀리는데 안그러게 수정. 버튼 위치에서 메뉴 나오게":
                    // Aa pressed while the rest is hidden keeps the full screen, and its menu opens at the button)
                    int[] npAt = new int[2], lvAt = new int[2];
                    a.np.getLocationInWindow(npAt); lv.getLocationInWindow(lvAt);
                    tap(a.np, lvAt[0] - npAt[0] + sr.centerX(), lvAt[1] - npAt[1] + sr.centerY());
                    assertEquals(n + ": Aa keeps the lyrics full screen", 0f, chromeK(a), 0.001f);
                    GlassMenu am0 = glassMenu(a);
                    assertNotNull(n + ": Aa opens its menu", am0);
                    android.graphics.RectF anc = (android.graphics.RectF) own(am0, "anchor");
                    assertEquals(n + ": the menu opens at the button (" + anc + ")", Glass.abs(lv)[1] + sr.top, anc.top, Ui.dp(2));
                    am0.dismiss(); idle(600);
                    idleUntil(now() + hideMs + 1500);
                    assertEquals(n + ": still full screen after the menu", 0f, chromeK(a), 0.001f);
                }
                if (n.equals("folded")) shot(a, "round2_lyrics_full");
                if (n.equals("side707")) shot(a, "round2_lyrics_full_side_707");

                // a tap brings them back, and only that: the play button under it is not pressed
                View play = (View) field(a.np, "play");
                int[] clicks = {0};
                play.setOnClickListener(v -> clicks[0]++);
                float bx = playerLeft(a) + (play.getLeft() + play.getRight()) / 2f, by = (play.getTop() + play.getBottom()) / 2f;
                // (the transport stays and takes its taps, so the tap that only brings the rest back lands on the lyrics'
                // empty middle, where the hidden seek bar was not)
                View seekV = (View) field(a.np, "seek");
                tap(a.np, bx, (seekV.getTop() + seekV.getBottom()) / 2f);
                assertEquals(n + ": a tap brings them back", 1f, chromeK(a), 0.001f);
                assertTrue(n + ": shown again", shown(a, "play") && shown(a, "seek") && shown(a, "actionPill"));
                assertEquals(n + ": that tap did not press play (or the hidden seek bar)", 0, clicks[0]);
                assertEquals(n + ": viewport back above the controls", vb0, lyricsViewportBottom(a), 1f);
                long t1u = now();
                long armBefore = (long) field(a.np, "chromeArmAt");
                tap(a.np, bx, by);
                long armAfter = (long) field(a.np, "chromeArmAt"), armWait = (long) field(a.np, "chromeArmWait");
                assertEquals(n + ": with the controls shown a tap presses play", 1, clicks[0]);
                // (where it went, if it went too soon: the first step the controls began to fade)
                long fadeAt = -1;
                // (user 2026-12-02, "가사 전체화면 진입 지금 6초인가? 3.5초": the wait is LYRICS_HIDE_MS, was 5 s here)
                long waitMs = NowPlaying.LYRICS_HIDE_MS;
                for (long u = 400; u <= waitMs - 600; u += 200) {
                    idleUntil(t1u + u);
                    if (fadeAt < 0 && chromeK(a) < 0.999f) fadeAt = u;
                }
                // (Robolectric's clock can jump ahead of idleUntil while playback starts (16630 here at the step for 4.4 s):
                // what is asked is that the controls did not begin to hide before 5 s after the last tap, read from when
                // the player itself began to hide them)
                long hidAt = (long) field(a.np, "chromeHideAt");
                assertTrue(n + ": not hidden before " + waitMs + " ms after the last tap (hid at " + hidAt + ", tap at " + t1u + ")", hidAt == 0 || hidAt < t1u || hidAt >= t1u + waitMs - 50);
                if (now() < t1u + waitMs - 100) assertEquals(n + ": shown " + (waitMs - 600) + " ms after the last tap (began to fade at " + fadeAt + " ms, wait "
                        + lyricsHideMs(-1) + " ms, hand scroll until " + (long) (Long) own(field(a.np, "lyrics"), "manualUntil")
                        + " now " + now() + ", tap at " + t1u + ", armed before " + armBefore + ", after " + armAfter + " for " + armWait
                        + ", last armed " + field(a.np, "chromeArmAt") + " for " + field(a.np, "chromeArmWait") + ", hid at " + field(a.np, "chromeHideAt")
                        + ")", 1f, chromeK(a), 0.001f);
                idleUntil(t1u + waitMs + 1400);
                assertEquals(n + ": and hidden again after " + waitMs + " ms", 0f, chromeK(a), 0.001f);

                // scrolling the lyrics by hand puts it off (here with a short wait, so the 3 s hand scroll is longer)
                lyricsHideMs(1500);
                tapGrabber(a);
                assertEquals(n + ": shown", 1f, chromeK(a), 0.001f);
                View pane = (View) field(a.np, "panelHost");
                float px = playerLeft(a) + pane.getWidth() / 2f, py = pane.getTop() + Ui.dp(200);
                long t2 = now();
                drag(a, px, py + Ui.dp(60), px + Ui.dp(2), py - Ui.dp(60), 300);
                assertEquals(n + ": still on the lyrics page", 1, panel(a));
                assertTrue(n + ": the lyrics were scrolled", lyricsManual(a) != 0f);
                idleUntil(t2 + 3000);
                assertEquals(n + ": scrolled by hand: not hidden after the short wait", 1f, chromeK(a), 0.001f);
                idleUntil(t2 + 5000);
                assertEquals(n + ": hidden once the hand scroll is over", 0f, chromeK(a), 0.001f);
                lyricsHideMs(hideMs);

                // TalkBack exploring by touch: shown at once, and never hidden
                Shadows.shadowOf(am).setTouchExplorationEnabled(true);
                idle(400);
                assertEquals(n + ": touch exploration brings them back", 1f, chromeK(a), 0.001f);
                assertTrue(n + ": shown for TalkBack", shown(a, "play"));
                tapGrabber(a);
                idle(12_000);
                assertEquals(n + ": never hidden while TalkBack explores", 1f, chromeK(a), 0.001f);
                Shadows.shadowOf(am).setTouchExplorationEnabled(false);
                idle(400);

                // a longer accessibility timeout: 10 s
                Shadows.shadowOf(am).setInteractiveUiTimeout(10_000);
                long t3 = now();
                tapGrabber(a);
                idleUntil(t3 + 6000);
                assertEquals(n + ": the user's 10 s timeout: still shown at 6 s", 1f, chromeK(a), 0.001f);
                idleUntil(t3 + 10_600);
                assertEquals(n + ": hidden after 10 s", 0f, chromeK(a), 0.001f);
                Shadows.shadowOf(am).setInteractiveUiTimeout(0);

                // back to the cover page: everything is there again at once, and stays
                tapGrabber(a);
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(0, panel(a));
                assertTrue(n + ": the cover page has its controls", shown(a, "play") && shown(a, "title"));
                idle(6000);
                assertTrue(n + ": the cover page never hides them", shown(a, "play") && shown(a, "seek"));
            } finally {
                NowPlaying.LYRICS_ONE_MODE = true;
                PlayerLyricsAcc.ON = true;
                lyricsHideMs(hideMs);
                Shadows.shadowOf(am).setTouchExplorationEnabled(false);
                Shadows.shadowOf(am).setInteractiveUiTimeout(0);
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }

    static float flipK(MainActivity a) throws Exception { return (float) field(a.np, "flipK"); }

    /** A tap on the player at (x, y) (its own coordinates), without letting time pass. */
    static void touch(MainActivity a, float x, float y) {
        long t = now();
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 40, android.view.MotionEvent.ACTION_UP, x, y, 0));
    }

    /**
     * A long press on the player at (x, y): down, held for the system's long-press time (the turn starts then), lifted
     * (U1 4.5).
     */
    static void longPress(MainActivity a, float x, float y) {
        long t = now();
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        long hold = android.view.ViewConfiguration.getLongPressTimeout();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(hold));
        a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + hold + 20, android.view.MotionEvent.ACTION_UP, x, y, 0));
    }

    static Object albumBack(MainActivity a) throws Exception { return field(a.np, "albumBack"); }

    /** The player's controls laid out again for the system bars {@link #bars} set, and a frame drawn. */
    static void relayout(MainActivity a) throws Exception {
        ((View) field(a.np, "content")).requestLayout();
        idle(300);
        drawFrame(a);
    }

    static Object backField(MainActivity a, String name) throws Exception {
        Object b = albumBack(a);
        Field f = b.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(b);
    }

    /** The song rows on the album side (not the spinner or a message). */
    static List<ViewGroup> albumRows(MainActivity a) throws Exception {
        ViewGroup rows = (ViewGroup) backField(a, "rows");
        List<ViewGroup> l = new java.util.ArrayList<>();
        for (int i = 0; i < rows.getChildCount(); i++) {
            View v = rows.getChildAt(i);
            if (v instanceof android.widget.LinearLayout && v.hasOnClickListeners()) l.add((ViewGroup) v);
        }
        return l;
    }

    /** The row is marked as playing: it holds the moving bars of the queue's playing row. */
    static boolean markedPlaying(ViewGroup row) {
        for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i).getClass().getSimpleName().equals("QueueWaveView")) return true;
        return false;
    }

    static TextView rowTitle(ViewGroup row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if (v instanceof android.widget.LinearLayout && ((ViewGroup) v).getChildCount() > 0 && ((ViewGroup) v).getChildAt(0) instanceof TextView)
                return (TextView) ((ViewGroup) v).getChildAt(0);
        }
        return null;
    }

    /** Waits (also for the network threads) until {@code done} holds, at most about 4 s. */
    static void waitFor(java.util.concurrent.Callable<Boolean> done) throws Exception {
        for (int i = 0; i < 80 && !done.call(); i++) { idle(50); Thread.sleep(20); }
    }

    /**
     * Round 2, user item I: on the phone player and the side panel a tap on the cover turns it over like a card (about
     * 400 ms, a 3D turn about the vertical axis) to the playing song's album. The whole top turns (the wash, the cover and
     * the mirror under it, down to just above the live lyric line); the line, the title row, the progress bar and the
     * transport stay where they are. The back shows the album and its songs with the playing one marked; a song plays
     * the album from it; a song change, another page, a window change, the thumbnail, an empty part and the back key turn
     * it back. Swipes on the back are its own. Spotify albums come from the album loader (here a fixture), and a missing
     * album says so.
     */
    @Test public void coverFlipsToTheAlbum() throws Exception {
        for (String[] size : new String[][]{{FOLDED, "folded"}, {"w707dp-h700dp-420dpi", "side707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                a.onMini();
                idle(1000);
                bars(a);
                relayout(a);
                assertTrue(n + ": the new layout", (boolean) field(a.np, "fullBleed") && a.np.isSide() == n.startsWith("side"));
                android.graphics.RectF slot = new android.graphics.RectF((android.graphics.RectF) field(a.np, "artBig"));
                View line = (View) field(a.np, "nowLine");
                int pl = playerLeft(a), W = ((View) field(a.np, "content")).getWidth();
                String[] still = {"nowLine", "title", "artist", "seek", "play", "prev", "next", "actionPill"};
                float[] before = new float[still.length * 2];
                for (int i = 0; i < still.length; i++) {
                    View v = (View) field(a.np, still[i]);
                    before[2 * i] = v.getTop(); before[2 * i + 1] = v.getTranslationY();
                }
                android.graphics.Bitmap rest = npFrame(a);
                // a tap in the mirror under the cover (above the live lyric line) turns it over too, where the layout
                // leaves room for mirror there
                float mirrorEnd = (float) field(a.np, "nowLineTapTop") - Ui.dp(4);
                boolean mirrorRoom = mirrorEnd - slot.bottom >= Ui.dp(10);
                if (n.equals("folded")) assertTrue(n + ": mirror under the cover above the line (" + slot.bottom + ".." + mirrorEnd + ")", mirrorRoom);
                float ty = mirrorRoom ? (slot.bottom + mirrorEnd) / 2f : slot.centerY();
                touch(a, pl + W / 2f, ty);
                assertEquals(n + ": a tap on the cover no longer opens the lyrics or the queue", 0, panel(a));
                idle(300);
                assertEquals(n + ": and does not turn it over either (U1 4.5)", 0f, flipK(a), 0.001f);
                assertEquals(n + ": not even starting to", 0f, (float) field(a.np, "flipTo"), 0.001f);
                // (held in short steps, so the turn is caught while it runs: the press fires part way through a step)
                long t0 = now();
                a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, pl + W / 2f, ty, 0));
                long hold = android.view.ViewConfiguration.getLongPressTimeout();
                for (long w = 0; w < hold + 200 && (float) field(a.np, "flipTo") <= 0f; w += 10) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10));
                a.np.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, now(), android.view.MotionEvent.ACTION_UP, pl + W / 2f, ty, 0));
                View back = (View) albumBack(a);
                android.graphics.RectF flip = new android.graphics.RectF((android.graphics.RectF) field(a.np, "flipRect"));
                assertTrue(n + ": the region holds the whole cover (" + flip + ", cover " + slot + ")", flip.top <= slot.top && flip.bottom >= slot.bottom - 0.5f);
                float lineTop = (float) field(a.np, "nowLineTapTop");
                assertTrue(n + ": and ends above the live lyric line (" + flip.bottom + " vs " + lineTop + ")",
                        flip.bottom <= Math.max(lineTop, slot.bottom) + 0.5f && flip.width() == W);
                android.animation.ValueAnimator anim = (android.animation.ValueAnimator) field(a.np, "flipAnim");
                java.lang.reflect.Method hit = NowPlaying.class.getDeclaredMethod("flipHit", float.class, float.class);
                hit.setAccessible(true);
                // (where the animator ran to its end within the hold, the turn is set back by hand below)
                boolean live = anim != null && anim.isRunning();
                assertTrue(n + ": a long press there turns the cover (at y " + ty + ", in the region " + hit.invoke(a.np, pl + W / 2f, ty)
                                + ", flipTo " + field(a.np, "flipTo") + ", flipK " + flipK(a) + ", mode " + field(a.np, "mode")
                                + ", panel " + panel(a) + ", swipeX " + field(a.np, "swipeX") + ", dragging " + field(a.np, "dragging")
                                + ", paging " + field(a.np, "paging") + ", openP " + field(a.np, "openP") + ")",
                        anim != null && (float) field(a.np, "flipTo") == 1f && (live || flipK(a) == 1f));
                // half way: the front still turning away (the back not shown yet), then the back turning in
                if (live) anim.pause();
                anim.setCurrentFraction(0.25f);
                float k = flipK(a);
                assertTrue(n + ": front half (" + k + ")", k > 0.05f && k < 0.5f);
                assertEquals(n + ": the back is not shown while the front turns away", View.GONE, back.getVisibility());
                android.graphics.Bitmap mid = npFrame(a);
                if (n.equals("folded")) shot(a, "round2_flip_mid");
                int ex = pl + Math.round(W * 0.06f), ey = Math.round(slot.centerY());
                int r0 = rest.getPixel(ex, ey), r1 = mid.getPixel(ex, ey);
                assertTrue(n + ": the front has turned away from the region's edge (" + Integer.toHexString(r0) + " -> " + Integer.toHexString(r1) + ")",
                        Math.abs(((r0 >> 16) & 0xFF) - ((r1 >> 16) & 0xFF)) + Math.abs(((r0 >> 8) & 0xFF) - ((r1 >> 8) & 0xFF)) + Math.abs((r0 & 0xFF) - (r1 & 0xFF)) > 40);
                rest.recycle(); mid.recycle();
                anim.setCurrentFraction(0.7f);
                k = flipK(a);
                assertTrue(n + ": back half (" + k + ")", k > 0.5f && k < 1f);
                assertEquals(n + ": the back turns in", View.VISIBLE, back.getVisibility());
                assertEquals(n + ": from edge-on to flat", (k - 1f) * 180f, back.getRotationY(), 0.5f);
                assertTrue(n + ": seen from the camera distance of the front (" + back.getCameraDistance() + ")", back.getCameraDistance() > W * 2f);
                if (live) anim.resume(); else anim.setCurrentFraction(1f);
                idleUntil(now() + 700);
                assertEquals(n + ": turned over", 1f, flipK(a), 0.001f);
                assertEquals(n + ": the album side", View.VISIBLE, back.getVisibility());
                assertEquals(n + ": flat", 0f, back.getRotationY(), 0.01f);
                assertEquals(n + ": still the cover page", 0, panel(a));
                assertTrue(n + ": the back covers the region (" + back.getTop() + ".." + back.getBottom() + ")", back.getTop() == 0 && Math.abs(back.getBottom() - flip.bottom) <= 1 && back.getWidth() == W);
                for (int i = 0; i < still.length; i++) {
                    View v = (View) field(a.np, still[i]);
                    assertEquals(n + ": " + still[i] + " stays where it was", before[2 * i], v.getTop(), 0.5f);
                    assertEquals(n + ": " + still[i] + " is not moved", before[2 * i + 1], v.getTranslationY(), 0.5f);
                    if (!still[i].equals("nowLine")) assertTrue(n + ": " + still[i] + " still shown", v.isShown());
                }
                // the device album, its songs in track order, the playing one marked
                assertEquals(n + ": album name", ALBUM, ((TextView) backField(a, "name")).getText().toString());
                assertEquals(n + ": artist", "Prism Band", ((TextView) backField(a, "artist")).getText().toString());
                assertEquals(n + ": no save for device music", View.GONE, ((View) backField(a, "heart")).getVisibility());
                List<ViewGroup> rows = albumRows(a);
                assertEquals(n + ": the album's songs", 40, rows.size());
                assertEquals("Song 01", rowTitle(rows.get(0)).getText().toString());
                assertEquals("Song 02", rowTitle(rows.get(1)).getText().toString());
                assertTrue(n + ": the playing song is marked", markedPlaying(rows.get(0)));
                assertEquals(n + ": in the accent colour", Ui.ACCENT, rowTitle(rows.get(0)).getCurrentTextColor());
                assertTrue(n + ": the others are not", !markedPlaying(rows.get(1)) && !markedPlaying(rows.get(5)));
                if (n.equals("folded")) shot(a, "round2_flip_local");
                else shot(a, "round2_flip_side_707");

                // swipes on the back are its own: no page turn, no closing drag; the list scrolls
                android.widget.ScrollView sc = (android.widget.ScrollView) backField(a, "scroll");
                float ry = flip.top + flip.height() * 0.6f;
                drag(a, pl + W * 0.8f, ry, pl + W * 0.2f, ry, 160);
                assertEquals(n + ": no page turn from the back", 0, panel(a));
                assertEquals(n + ": still turned over", 1f, flipK(a), 0.001f);
                drag(a, pl + W * 0.5f, ry, pl + W * 0.52f, ry - Ui.dp(200), 300);
                assertTrue(n + ": the album's songs scroll (" + sc.getScrollY() + ")", sc.getScrollY() > 0);
                drag(a, pl + W * 0.5f, flip.top + flip.height() * 0.3f, pl + W * 0.52f, flip.top + flip.height() * 0.3f + a.np.getHeight() * 0.35f, 200);
                assertTrue(n + ": a drag down on the back does not close the player", a.np.isOpen());
                assertEquals(1f, flipK(a), 0.001f);

                // a song plays the album from it, and the cover is shown again at once
                List<ViewGroup> rows2 = albumRows(a);
                try { rows2.get(1).performClick(); } catch (Throwable ignored) {}   // (Robolectric cannot open the songs)
                assertEquals(n + ": back to the cover at once", 0f, flipK(a), 0.001f);
                assertEquals(n + ": the album plays", "lalbum:5", Player.playingSourceUri);
                assertEquals(n + ": its name", ALBUM, Player.playingSourceTitle);
                assertEquals(n + ": the album's songs queued", 40, LocalMusic.queue.size());
                assertEquals(n + ": from the tapped song", LocalMusic.songs.get(1).id, LocalMusic.queue.get(LocalMusic.index).id);
                idle(300);

                // another song turns it back at once
                playFirstSong(a);
                drawFrame(a);
                longPress(a, pl + W / 2f, slot.centerY());
                idleUntil(now() + 700);
                assertEquals(n + ": turned over again", 1f, flipK(a), 0.001f);
                Player.track = LocalMusic.songs.get(2);
                Player.notifyAll0();
                for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
                assertEquals(n + ": a song change shows the cover at once", 0f, flipK(a), 0.001f);
                assertTrue(n + ": without a turn", !((android.animation.ValueAnimator) field(a.np, "flipAnim")).isRunning());
                assertEquals(View.GONE, back.getVisibility());
                idle(300);

                // the back key, the thumbnail, an empty part: animated back to the cover
                longPress(a, pl + W / 2f, slot.centerY()); idleUntil(now() + 700);
                assertEquals(1f, flipK(a), 0.001f);
                a.onBackPressed();
                assertTrue(n + ": back turns the cover back", ((android.animation.ValueAnimator) field(a.np, "flipAnim")).isRunning());
                idleUntil(now() + 700);
                assertEquals(n + ": back: the cover", 0f, flipK(a), 0.001f);
                assertTrue(n + ": and the player stays open", a.np.isOpen());
                longPress(a, pl + W / 2f, slot.centerY()); idleUntil(now() + 700);
                View thumb = (View) backField(a, "thumb");
                assertEquals(n + ": the thumbnail says what it does", a.getString(R.string.np_show_cover), String.valueOf(thumb.getContentDescription()));
                thumb.performClick(); idleUntil(now() + 700);
                assertEquals(n + ": the thumbnail turns it back", 0f, flipK(a), 0.001f);
                longPress(a, pl + W / 2f, slot.centerY()); idleUntil(now() + 700);
                ((View) backField(a, "body")).performClick(); idleUntil(now() + 700);
                assertEquals(n + ": an empty part turns it back", 0f, flipK(a), 0.001f);

                // TalkBack: the region says "Show album" and turns over with a double-tap
                View target = (View) field(a.np, "flipTarget");
                assertEquals(a.getString(R.string.np_show_album), String.valueOf(target.getContentDescription()));
                assertTrue(n + ": a double-tap turns it over", target.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null));
                idleUntil(now() + 700);
                assertEquals(1f, flipK(a), 0.001f);

                // the lyrics page (and a window change) show the cover again at once
                ((View) field(a.np, "lyricsBtn")).performClick();
                assertEquals(n + ": to the lyrics: the cover at once", 0f, flipK(a), 0.001f);
                idle(900);
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(0, panel(a));
                longPress(a, pl + W / 2f, slot.centerY()); idleUntil(now() + 700);
                assertEquals(1f, flipK(a), 0.001f);
                resize(c, n.equals("folded") ? UNFOLDED_SIZE : FOLDED_SIZE);
                assertEquals(n + ": a window change shows the cover", 0f, flipK(a), 0.001f);
                assertEquals(View.GONE, back.getVisibility());
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                LocalMusic.queue.clear(); LocalMusic.original.clear();
                Player.playingSourceTitle = null; Player.playingSourceUri = null; Player.playingSourceCount = -1;
                c.pause().stop().destroy();
            }
        }
    }

    /** Empties the album side's cache of Spotify albums (other tests' albums do not answer for this one). */
    static void clearAlbumCache() throws Exception {
        Class<?> k;
        try { k = Class.forName("com.oneuibook.prism.AlbumBack"); } catch (ClassNotFoundException e) { return; }
        Field f = k.getDeclaredField("CACHE");
        f.setAccessible(true);
        ((android.util.LruCache<?, ?>) f.get(null)).evictAll();
    }

    static org.json.JSONObject albumFixture() throws Exception {
        org.json.JSONArray artists = new org.json.JSONArray().put(new org.json.JSONObject().put("name", "Prism Band").put("uri", "spotify:artist:pb"));
        org.json.JSONArray items = new org.json.JSONArray();
        String[] names = {"Night Drive", "City Lights", "Last Train"};
        for (int i = 0; i < names.length; i++) {
            items.put(new org.json.JSONObject().put("type", "track").put("id", "s" + (i + 1)).put("uri", "spotify:track:s" + (i + 1))
                    .put("name", names[i]).put("track_number", i + 1).put("disc_number", 1).put("duration_ms", 201_000 + i * 17_000)
                    .put("artists", artists));
        }
        return new org.json.JSONObject().put("type", "album").put("id", "alb1").put("uri", "spotify:album:alb1").put("name", "Night Drive")
                .put("album_type", "single").put("release_date", "2025-06-13").put("genres", new org.json.JSONArray().put("synthpop"))
                .put("total_tracks", 3).put("artists", artists).put("images", new org.json.JSONArray())
                .put("tracks", new org.json.JSONObject().put("items", items));
    }

    /** The song info panel in the phone sheet. */
    static SongInfoPanel songInfo(MainActivity a) throws Exception { return (SongInfoPanel) field(a.np, "songInfo"); }

    /**
     * U1 4.6 and 5. Phone player: a tap on the strip raises the sheet with the song info; the strip's queue button switches
     * it to the queue and back (lit for the queue). The info's cards (from fixtures): artist, the song's other artists,
     * album, more albums (not the one playing), shows; each left out when its answer is missing; all missing: the message
     * with a retry. Nothing is asked while rate limited, nor while the sheet is down. Device music: the album's other songs
     * and the file, none of the Spotify cards.
     */
    @Test public void sheetShowsSongInfoAndTheQueueButtonSwitches() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        java.util.List<String> asked = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.Map<String, org.json.JSONObject> answers = new java.util.concurrent.ConcurrentHashMap<>();
        try {
            org.json.JSONObject artist = new org.json.JSONObject().put("id", "pb").put("uri", "spotify:artist:pb").put("name", "Prism Band")
                    .put("genres", new org.json.JSONArray().put("synthpop").put("city pop")).put("images", new org.json.JSONArray());
            org.json.JSONObject track = new org.json.JSONObject().put("id", "s2").put("artists", new org.json.JSONArray()
                    .put(new org.json.JSONObject().put("id", "pb").put("name", "Prism Band").put("uri", "spotify:artist:pb"))
                    .put(new org.json.JSONObject().put("id", "gx").put("name", "Guest Star").put("uri", "spotify:artist:gx")));
            org.json.JSONObject album = new org.json.JSONObject().put("id", "alb1").put("uri", "spotify:album:alb1").put("name", "Night Drive")
                    .put("album_type", "album").put("release_date", "2025-03-01").put("total_tracks", 12).put("images", new org.json.JSONArray());
            org.json.JSONArray more = new org.json.JSONArray();
            more.put(new org.json.JSONObject().put("uri", "spotify:album:alb1").put("name", "Night Drive").put("images", new org.json.JSONArray()));
            for (int i = 0; i < 3; i++) more.put(new org.json.JSONObject().put("uri", "spotify:album:o" + i).put("name", "Other " + i).put("images", new org.json.JSONArray()));
            org.json.JSONArray shows = new org.json.JSONArray();
            for (int i = 0; i < 5; i++) shows.put(new org.json.JSONObject().put("datetime", "2027-0" + (i + 1) + "-10T19:00:00")
                    .put("venue", new org.json.JSONObject().put("name", "Hall " + i).put("city", "Seoul").put("country", "South Korea")));
            answers.put("GET /artists/pb", artist);
            answers.put("GET /tracks/s2", track);
            answers.put("GET /albums/alb1", album);
            answers.put("GET /artists/pb/albums?include_groups=album,single&limit=10", new org.json.JSONObject().put("items", more));
            answers.put("EVENTS Prism Band", new org.json.JSONObject().put("items", shows));
            Spotify.fixtures = req -> { asked.add(req); return answers.get(req); };
            // (no listening history: the cards from your own history stay out here, songInfoShowsYourHistoryAndDetails)
            Recap.seedForTest(a, new java.util.ArrayList<>());
            Player.Track t = spotifyTrack("s2", "City Lights", "Night Drive", "spotify:album:alb1");
            seedArt(t);
            playTrack(t, 30_000);
            a.np.open(); idle(1000);
            assertTrue("the phone player", (boolean) field(a.np, "fullBleed"));
            assertTrue("nothing asked with the sheet down", asked.isEmpty());

            // (user 2026-12-01, "곡정보 터치로 올라와지는거 하지 말랬는데": a tap on the strip raises the queue, not the song info)
            ((View) field(a.np, "fromArt")).performClick(); settle();
            assertTrue("a tap: the queue", panel(a) == 2 && !(boolean) field(a.np, "sheetInfo"));
            a.onBackPressed(); settle();
            assertEquals(0, panel(a));
            ((View) field(a.np, "actionPill")).performClick(); settle();
            assertTrue("a tap on the strip: the queue too", panel(a) == 2 && !(boolean) field(a.np, "sheetInfo"));
            a.onBackPressed(); settle();
            assertEquals(0, panel(a));
            raiseSongInfo(a);
            assertEquals(2, panel(a));
            assertTrue("the song info", (boolean) field(a.np, "sheetInfo"));
            SongInfoPanel info = songInfo(a);
            waitFor(() -> info.shownCards(0, SongInfoPanel.SLOT_FILE + 1) == 5);
            assertEquals("artist, other artists, album, more albums, shows", 5, info.shownCards(0, SongInfoPanel.SLOT_FILE + 1));
            for (int i = 0; i < 5; i++) assertNotNull("card " + i, info.cardAt(i));
            assertNull("no file card for a Spotify song", info.cardAt(SongInfoPanel.SLOT_FILE));
            assertNotNull("the artist's name", findText(info.cardAt(SongInfoPanel.SLOT_ARTIST), "Prism Band"));
            assertNotNull("genres", findText(info.cardAt(SongInfoPanel.SLOT_ARTIST), "synthpop · city pop"));
            assertNotNull("the other artist", findText(info.cardAt(SongInfoPanel.SLOT_FEATURED), "Guest Star"));
            assertNull("not the main artist again", findText(info.cardAt(SongInfoPanel.SLOT_FEATURED), "Prism Band"));
            assertNotNull("album meta", findText(info.cardAt(SongInfoPanel.SLOT_ALBUM),
                    a.getString(R.string.np_type_album) + " · 2025 · " + a.getString(R.string.n_tracks, 12)));
            assertNull("more albums leave out the one playing", findText(info.cardAt(SongInfoPanel.SLOT_MORE), "Night Drive"));
            assertNotNull(findText(info.cardAt(SongInfoPanel.SLOT_MORE), "Other 2"));
            ViewGroup ev = (ViewGroup) info.cardAt(SongInfoPanel.SLOT_EVENTS);
            assertEquals("three shows at most (and the title)", 4, ev.getChildCount());
            assertTrue("shown in the sheet", info.isShown());
            shot(a, "u1_song_info");

            // (user 2026-12-01: the ☰ is gone, the strip's text is the way to the queue) the text: to the queue and down
            View qb = (View) field(a.np, "fromName");
            assertTrue("no ☰ on the strip", ((View) field(a.np, "queueBtn")).getVisibility() == View.GONE);
            qb.performClick(); idle(400);
            assertTrue("the queue", !(boolean) field(a.np, "sheetInfo") && ((View) field(a.np, "queueScroll")).isShown() && !info.isShown());
            shot(a, "u1_sheet_queue");
            qb.performClick(); settle();
            assertEquals("down", 0, panel(a));
            raiseSongInfo(a);
            assertTrue("the cover: the info again", info.isShown());
            ((View) field(a.np, "fromArt")).performClick(); settle();
            assertEquals("down", 0, panel(a));

            // down: the text raises it with the queue
            qb.performClick(); settle();
            assertEquals(2, panel(a));
            assertTrue("raised by the queue button: the queue", !(boolean) field(a.np, "sheetInfo"));
            a.onBackPressed(); settle();
            assertEquals("back lowers it", 0, panel(a));

            // missing answers: their cards stay out; none at all: the message and a retry
            Player.Track t2 = spotifyTrack("s3", "Quiet", "Gone Album", "spotify:album:gone");
            seedArt(t2);
            playTrack(t2, 0);
            answers.remove("EVENTS Prism Band");
            raiseSongInfo(a);
            waitFor(() -> info.shownCards(0, SongInfoPanel.SLOT_FILE + 1) == 2);
            assertEquals("artist and more albums only", 2, info.shownCards(0, SongInfoPanel.SLOT_FILE + 1));
            assertNull(info.cardAt(SongInfoPanel.SLOT_ALBUM));
            assertNull(info.cardAt(SongInfoPanel.SLOT_EVENTS));
            answers.clear();
            info.bind(t2, true);
            waitFor(() -> info.failed());
            assertTrue("nothing: the message", info.failed() && info.shownCards() == 0);
            assertNotNull(findText(info, a.getString(R.string.np_info_failed)));

            // rate limited: nothing asked, no cards
            asked.clear();
            Spotify.cooldownUntil = System.currentTimeMillis() + 60_000;
            info.bind(t, true);
            idle(600);
            assertTrue("nothing asked while rate limited " + asked, asked.isEmpty());
            assertEquals(0, info.shownCards());
            Spotify.cooldownUntil = 0;
            ((View) field(a.np, "fromArt")).performClick(); settle();

            // device music: the album's other songs and the file only
            SongInfoPanel.probe = (ctx, tr) -> java.util.Arrays.asList(new kotlin.Pair<>(R.string.np_file_format, "FLAC"),
                    new kotlin.Pair<>(R.string.np_file_rate, "96.0 kHz"), new kotlin.Pair<>(R.string.np_file_bits, "24 bit"));
            asked.clear();
            playFirstSong(a);
            raiseSongInfo(a);
            waitFor(() -> info.shownCards(0, SongInfoPanel.SLOT_FILE + 1) == 2);
            assertNotNull("the album's other songs", info.cardAt(SongInfoPanel.SLOT_SAME_ALBUM));
            assertNotNull("the file", info.cardAt(SongInfoPanel.SLOT_FILE));
            assertNotNull(findText(info.cardAt(SongInfoPanel.SLOT_FILE), "96.0 kHz"));
            for (int i = 0; i < 5; i++) assertNull("no Spotify card " + i, info.cardAt(i));
            assertTrue("nothing asked of Spotify for device music " + asked, asked.isEmpty());
            shot(a, "u1_song_info_local");
        } finally {
            Spotify.fixtures = null;
            Spotify.cooldownUntil = 0;
            SongInfoPanel.probe = SongInfoPanel::readFile;
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-01 ("곡 정보 패널 아래에 표시할 수 있는 정보", "다 넣고 빼보지 뭐"): under the song info cards, the song's
     * details and the album's label and rights (Spotify's public data), and from your own history (the on-device Recap,
     * which now counts Spotify songs too, once each when they start playing): you and this song with the last 12 months,
     * your rankings (the Recap's and Spotify's top lists), your most played songs by the artist, the album's progress.
     * The Local Recap still counts device songs only.
     */
    @Test public void songInfoShowsYourHistoryAndDetails() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        java.util.Map<String, org.json.JSONObject> answers = new java.util.concurrent.ConcurrentHashMap<>();
        try {
            Player.Track t = spotifyTrack("s2", "City Lights", "Night Drive", "spotify:album:alb1");
            Player.Track o = spotifyTrack("s9", "Other Song", "Night Drive", "spotify:album:alb1");
            Player.Track x = spotifyTrack("s10", "Elsewhere", "Far Album", "spotify:album:far");
            Recap.seedForTest(a, java.util.Arrays.asList(t, o, x));   // plays 18, 15, 12, this month
            org.json.JSONObject track = new org.json.JSONObject().put("id", "s2").put("track_number", 3).put("disc_number", 1)
                    .put("duration_ms", 218_000).put("explicit", true)
                    .put("album", new org.json.JSONObject().put("release_date", "2025-03-01").put("total_tracks", 12))
                    .put("artists", new org.json.JSONArray().put(new org.json.JSONObject().put("id", "pb").put("name", "Prism Band")));
            org.json.JSONArray names = new org.json.JSONArray();
            for (String n : new String[]{"City Lights", "Other Song", "Unheard One"}) names.put(new org.json.JSONObject().put("name", n));
            org.json.JSONObject album = new org.json.JSONObject().put("id", "alb1").put("uri", "spotify:album:alb1").put("name", "Night Drive")
                    .put("album_type", "album").put("release_date", "2025-03-01").put("total_tracks", 3).put("images", new org.json.JSONArray())
                    .put("label", "Prism Records").put("copyrights", new org.json.JSONArray()
                            .put(new org.json.JSONObject().put("text", "2025 Prism Records").put("type", "C")))
                    .put("tracks", new org.json.JSONObject().put("items", names));
            answers.put("GET /tracks/s2", track);
            answers.put("GET /albums/alb1", album);
            answers.put("GET /me/top/tracks?limit=50&time_range=short_term", new org.json.JSONObject().put("items", new org.json.JSONArray()
                    .put(new org.json.JSONObject().put("id", "zz")).put(new org.json.JSONObject().put("id", "s2"))));
            Spotify.fixtures = answers::get;
            seedArt(t);
            playTrack(t, 30_000);
            a.np.open(); idle(1000);
            raiseSongInfo(a);
            SongInfoPanel info = songInfo(a);
            waitFor(() -> info.cardAt(SongInfoPanel.SLOT_ALBUM_PROGRESS) != null && info.cardAt(SongInfoPanel.SLOT_RANK) != null);
            View mine = info.cardAt(SongInfoPanel.SLOT_MINE);
            assertNotNull("you and this song", mine);
            assertNotNull("its plays", findText(mine, a.getString(R.string.np_mine_plays, 18)));
            assertNotNull("the last 12 months", findText(mine, a.getString(R.string.np_mine_months)));
            View rank = info.cardAt(SongInfoPanel.SLOT_RANK);
            assertNotNull("first of your songs this month", findText(rank, a.getString(R.string.np_rank_song_month, 1)));
            assertNotNull("the artist first this month", findText(rank, a.getString(R.string.np_rank_artist_month, "Prism Band", 1)));
            assertNotNull("second in Spotify's 4 weeks", findText(rank, a.getString(R.string.np_rank_spotify_song, 2, a.getString(R.string.np_range_short))));
            View top = info.cardAt(SongInfoPanel.SLOT_ARTIST_TOP);
            assertNotNull("your most played by the artist", top);
            assertNotNull(findText(top, "Other Song"));
            View prog = info.cardAt(SongInfoPanel.SLOT_ALBUM_PROGRESS);
            assertNotNull("two of three heard", findText(prog, a.getString(R.string.np_album_heard, 2, 3)));
            assertNotNull("the one not heard", findText(prog, "Unheard One"));
            View det = info.cardAt(SongInfoPanel.SLOT_DETAILS);
            assertNotNull("song details", det);
            assertNotNull("track 3 of 12", findText(det, a.getString(R.string.np_detail_track_of, 3, 12)));
            assertNotNull("explicit", findText(det, a.getString(R.string.np_detail_explicit)));
            assertNotNull("length", findText(det, "3:38"));
            View cr = info.cardAt(SongInfoPanel.SLOT_CREDITS);
            assertNotNull("the label", findText(cr, "Prism Records"));
            assertNotNull("the rights", findText(cr, "© 2025 Prism Records"));
            shot(a, "u1_song_info_history");

            // Spotify songs are counted once when they start playing; the Local Recap leaves them out
            Recap.seedForTest(a, new java.util.ArrayList<>());
            Player.Track n = spotifyTrack("s11", "New One", "Far Album", "spotify:album:far");
            Recap.spotifyState(n, false);
            Recap.spotifyState(n, true);
            Recap.spotifyState(n, true);
            waitFor(() -> Recap.statsFor(a, n).plays > 0);
            idle(300);
            assertEquals("counted once", 1, Recap.statsFor(a, n).plays);
            assertEquals("not in the Local Recap", 0, Recap.localSummary(a, "all").totalPlays);
        } finally {
            Spotify.fixtures = null;
            Recap.seedForTest(a, new java.util.ArrayList<>());
            c.pause().stop().destroy();
        }
    }

    static Player.Track spotifyTrack(String id, String name, String album, String albumUri) {
        Player.Track t = new Player.Track();
        t.id = id; t.uri = "spotify:track:" + id; t.name = name; t.artist = "Prism Band"; t.album = album; t.albumUri = albumUri;
        t.artistUri = "spotify:artist:pb"; t.duration = 218_000;
        return t;
    }

    /**
     * Round 2, user item I, Spotify: the album side of a Spotify song is loaded through the album loader (here from a
     * fixture for /albums/{id}): its name, "year · type · genre", save and its songs with the playing one marked; turned
     * over again it is shown at once from the cache. An album that cannot be found, and a song without an album, say there
     * is no album info.
     */
    @Test public void coverFlipsToASpotifyAlbum() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        java.util.List<String> asked = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            org.json.JSONObject album = albumFixture();
            org.json.JSONObject saved = new org.json.JSONObject().put("items", new org.json.JSONArray().put(true));
            Spotify.fixtures = req -> {
                asked.add(req);
                if (req.equals("GET /albums/alb1")) return album;
                if (req.startsWith("GET /me/library/contains")) return saved;
                return null;
            };
            clearAlbumCache();
            Player.Track t = spotifyTrack("s2", "City Lights", "Night Drive", "spotify:album:alb1");
            seedArt(t);
            playTrack(t, 30_000);
            a.np.open(); idle(1000);
            bars(a);
            relayout(a);
            android.graphics.RectF slot = new android.graphics.RectF((android.graphics.RectF) field(a.np, "artBig"));
            longPress(a, a.np.getWidth() / 2f, slot.centerY());
            idleUntil(now() + 700);
            assertEquals("a long press on the cover does not open the lyrics or the queue", 0, panel(a));
            assertEquals("turned over", 1f, flipK(a), 0.001f);
            waitFor(() -> albumRows(a).size() == 3);
            assertTrue("asked the album loader", asked.contains("GET /albums/alb1"));
            assertEquals("album name", "Night Drive", ((TextView) backField(a, "name")).getText().toString());
            assertEquals("artist", "Prism Band", ((TextView) backField(a, "artist")).getText().toString());
            assertEquals("year, type and genre", "2025 · " + a.getString(R.string.np_type_single) + " · synthpop",
                    ((TextView) backField(a, "meta")).getText().toString());
            View heart = (View) backField(a, "heart");
            assertTrue("save shown for a Spotify album", heart.isShown());
            waitFor(() -> String.valueOf(heart.getContentDescription()).equals(a.getString(R.string.unlike)));
            assertEquals("the library says it is saved", a.getString(R.string.unlike), String.valueOf(heart.getContentDescription()));
            List<ViewGroup> rows = albumRows(a);
            assertEquals("Night Drive", rowTitle(rows.get(0)).getText().toString());
            assertEquals("City Lights", rowTitle(rows.get(1)).getText().toString());
            assertEquals("Last Train", rowTitle(rows.get(2)).getText().toString());
            assertTrue("the playing song is marked", markedPlaying(rows.get(1)) && !markedPlaying(rows.get(0)) && !markedPlaying(rows.get(2)));
            shot(a, "round2_flip_spotify");

            // turned over again: shown at once, from the cache (no second request)
            ((View) backField(a, "thumb")).performClick(); idleUntil(now() + 700);
            assertEquals(0f, flipK(a), 0.001f);
            int calls = 0;
            for (String r : new java.util.ArrayList<>(asked)) if (r.equals("GET /albums/alb1")) calls++;
            longPress(a, a.np.getWidth() / 2f, slot.centerY());
            assertEquals("from the cache at once", 3, albumRows(a).size());
            idleUntil(now() + 700);
            int calls2 = 0;
            for (String r : new java.util.ArrayList<>(asked)) if (r.equals("GET /albums/alb1")) calls2++;
            assertEquals("no second request for the album", calls, calls2);

            // an album the loader cannot find: no album info
            Player.Track gone = spotifyTrack("g1", "Lost Song", "Gone Album", "spotify:album:gone");
            seedArt(gone);
            playTrack(gone, 0);
            assertEquals("a song change shows the cover", 0f, flipK(a), 0.001f);
            drawFrame(a);
            longPress(a, a.np.getWidth() / 2f, slot.centerY());
            idleUntil(now() + 700);
            View backV = (View) albumBack(a);
            waitFor(() -> findText(backV, a.getString(R.string.np_album_none)) != null);
            assertNotNull("missing album: says so", findText(backV, a.getString(R.string.np_album_none)));
            assertEquals("and lists nothing", 0, albumRows(a).size());
            shot(a, "round2_flip_none");

            // a song without an album: says so at once
            ((View) backField(a, "thumb")).performClick(); idleUntil(now() + 700);
            Player.Track none = spotifyTrack("n1", "Single Song", "", null);
            seedArt(none);
            playTrack(none, 0);
            drawFrame(a);
            longPress(a, a.np.getWidth() / 2f, slot.centerY());
            idleUntil(now() + 700);
            assertNotNull("no album: says so (no lookup)", findText((View) albumBack(a), a.getString(R.string.np_album_none)));
        } finally {
            Spotify.fixtures = null;
            clearAlbumCache();
            Ui.statusInset = st; Ui.navInset = nav;
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }

    // ---------------------------------------------------------------- round 2, part M

    static float sheetK(MainActivity a) throws Exception { return (float) field(a.np, "sheetK"); }

    static void motion(MainActivity a, long down, long at, int action, float x, float y) {
        android.view.MotionEvent e = android.view.MotionEvent.obtain(down, at, action, x, y, 0);
        a.np.dispatchTouchEvent(e);
        e.recycle();
    }

    /** Where {@code v} is drawn (layout box, translation and scale about its pivot), in the controls' coordinates. */
    static android.graphics.RectF drawnBox(View v) {
        float l = v.getLeft() + v.getTranslationX() + v.getPivotX() * (1f - v.getScaleX());
        float t = v.getTop() + v.getTranslationY() + v.getPivotY() * (1f - v.getScaleY());
        return new android.graphics.RectF(l, t, l + v.getWidth() * v.getScaleX(), t + v.getHeight() * v.getScaleY());
    }

    /** Lets the queue sheet's spring (Choreographer frames) settle. */
    static void settle() { idleUntil(now() + 900); }

    /**
     * Round 2, user item M ("맨 아래 재생중 바 올렸을때 펼쳐지도록 애니메이션"): dragging the "playing from" strip up grows it
     * into the queue sheet, its top edge following the finger (moved, not laid out again), while the player above it
     * folds into a compact block (the live lyric line on top, title / artist with a small transport on one row, the
     * progress bar under them). A fling or the half-way mark decides where it springs to. A drag down on its header,
     * a pull down at the top of its list, a drag down on the compact block or the back key lower it; a tap on the strip
     * raises it. It stays up across a fold / unfold (in the right pane in the wide player) and does not get in the way
     * of the page swipe, the seek bar or the closing drag. Phone (Fold6 cover screen) and the tablet side panel.
     */
    @Test public void queueSheetFollowsTheFinger() throws Exception {
        for (String[] size : new String[][]{{FOLDED, "folded"}, {"w707dp-h700dp-420dpi", "side707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                seedArt(LocalMusic.songs.get(0));
                // (no media player left over from an earlier test: Robolectric's cannot seek a song it never opened)
                if (LocalMusic.mp != null) { try { LocalMusic.mp.release(); } catch (Throwable ignored) {} LocalMusic.mp = null; }
                // a whole album queued, so the sheet has a list to scroll (set directly: Robolectric cannot open the songs)
                LocalMusic.queue.clear(); LocalMusic.queue.addAll(LocalMusic.songs); LocalMusic.index = 0;
                Player.playingSourceUri = "lalbum:5"; Player.playingSourceTitle = ALBUM; Player.playingSourceCount = 40;
                playFirstSong(a);
                a.onMini();
                idle(1000);
                bars(a);
                relayout(a);
                assertTrue(n + ": the new layout", (boolean) field(a.np, "fullBleed") && a.np.isSide() == n.startsWith("side"));
                View content = (View) field(a.np, "content");
                int pl = playerLeft(a), W = content.getWidth(), H = content.getHeight();
                float stripTop = (float) field(a.np, "stripTop"), sheetTop = (float) field(a.np, "sheetTop"), travel = (float) field(a.np, "travel");
                float cRowCy = (float) field(a.np, "cRowCy"), cSeekY = (float) field(a.np, "cSeekY");
                assertEquals(n + ": closed", 0f, sheetK(a), 0.001f);
                assertEquals(n + ": the sheet's top under the compact block (status bar + 156dp)", Ui.statusInset + Ui.dpf(156), sheetTop, 0.5f);
                assertEquals(n + ": it travels from the strip", stripTop - sheetTop, travel, 0.5f);
                View pill = (View) field(a.np, "actionPill"), title = (View) field(a.np, "title"), artist = (View) field(a.np, "artist");
                View prev = (View) field(a.np, "prev"), play = (View) field(a.np, "play"), next = (View) field(a.np, "next");
                View seek = (View) field(a.np, "seek"), elapsed = (View) field(a.np, "elapsed"), remain = (View) field(a.np, "remain");
                View queue = (View) field(a.np, "queueScroll"), sheet = (View) field(a.np, "sheetBody");
                assertSame(n + ": the queue is the sheet's list", sheet, queue.getParent());
                String[] names = {"title", "artist", "prev", "play", "next", "seek", "actionPill", "fromName", "queueBtn"};
                int[] tops = new int[names.length];
                for (int i = 0; i < names.length; i++) tops[i] = ((View) field(a.np, names[i])).getTop();
                float titleRestTy = title.getTranslationY();
                float tyCompact = cRowCy - Ui.dpf((34 + 26) * 0.8f / 2f) - (title.getTop() - titleRestTy + 0f);

                // the strip dragged up by 30% of the way (the finger not lifted): the sheet's top follows it, the title is
                // part way to the compact row, and nothing is laid out again
                float x = pl + Ui.dpf(100), y0 = stripTop + Ui.dpf(30);
                long t = now();
                motion(a, t, t, android.view.MotionEvent.ACTION_DOWN, x, y0);
                float start = y0 - Ui.dpf(32);   // (past one and a half touch slops: the drag starts here)
                motion(a, t, t + 16, android.view.MotionEvent.ACTION_MOVE, x, start);
                assertTrue(n + ": the drag took the sheet", (boolean) field(a.np, "sheetDragging"));
                for (int i = 1; i <= 12; i++) {
                    motion(a, t, t + 16 + i * 20, android.view.MotionEvent.ACTION_MOVE, x, start - travel * 0.3f * i / 12f);
                    assertTrue(n + ": no layout while the sheet follows the finger (move " + i + ")", !content.isLayoutRequested() && !a.np.isLayoutRequested());
                }
                float k = sheetK(a);
                assertEquals(n + ": the sheet follows the finger", 0.3f, k, 0.05f);
                assertEquals(n + ": its top edge where the finger put it", stripTop - travel * k, pill.getTop() + pill.getTranslationY(), 1f);
                float ty = title.getTranslationY();
                assertTrue(n + ": the title part way to the compact row (" + ty + " between " + titleRestTy + " and " + tyCompact + ")",
                        ty < titleRestTy - Ui.dpf(4) && ty > tyCompact + Ui.dpf(4));
                assertTrue(n + ": the transport part way (" + play.getTranslationY() + ")", play.getTranslationY() < -Ui.dpf(4) && play.getScaleX() < 0.99f && play.getScaleX() > 0.62f);
                // (U1 4.6: raised from the strip it shows the song info)
                View infoV = (View) field(a.np, "songInfo");
                assertTrue(n + ": the song info comes in with it", infoV.isShown() && !queue.isShown() && sheet.getAlpha() > 0.3f);
                for (int i = 0; i < names.length; i++) assertEquals(n + ": " + names[i] + " not laid out again", tops[i], ((View) field(a.np, names[i])).getTop());
                if (n.equals("folded")) shot(a, "round2_sheet_mid");
                // a quick flick up and let go: open, though it is not half way
                for (int i = 1; i <= 3; i++) motion(a, t, t + 16 + 240 + i * 5, android.view.MotionEvent.ACTION_MOVE, x, start - travel * 0.3f - Ui.dpf(8) * i);
                assertTrue(n + ": still under half way when let go (" + sheetK(a) + ")", sheetK(a) < 0.45f);
                motion(a, t, t + 16 + 258, android.view.MotionEvent.ACTION_UP, x, start - travel * 0.3f - Ui.dpf(24));
                assertTrue(n + ": no layout when let go either", !content.isLayoutRequested());
                settle();
                assertEquals(n + ": a fling opens it", 2, panel(a));
                assertPanelShown(n + " flung open", a);
                assertEquals(n + ": over the cover page", 0f, mode(a), 0.001f);
                assertTrue(n + ": the song info", (boolean) field(a.np, "sheetInfo") && infoV.isShown());
                // the strip's text switches the sheet to the queue (user 2026-12-01: the ☰ is gone)
                View qb = (View) field(a.np, "fromName");
                qb.performClick(); idle(300);
                assertTrue(n + ": the queue now", !(boolean) field(a.np, "sheetInfo") && queue.isShown() && !infoV.isShown());
                assertEquals(n + ": still up", 1f, sheetK(a), 0.001f);
                assertTrue(n + ": the queue's rows", ((ViewGroup) field(a.np, "queueList")).getChildCount() > 10);
                drawFrame(a);

                // the compact block over the sheet: title and artist on the left of the row, prev / play / next small on its
                // right, the progress bar and times under them, all above the sheet; what has no place there is hidden
                android.graphics.RectF tb = drawnBox(title), ab = drawnBox(artist), pb = drawnBox(prev), yb = drawnBox(play), nb = drawnBox(next);
                assertEquals(n + ": title on the left", Ui.dpf(24), tb.left, 1f);
                assertEquals(n + ": title and artist centred on the row", cRowCy, (tb.top + ab.bottom) / 2f, Ui.dpf(3));
                assertTrue(n + ": artist under the title", ab.top >= tb.top + tb.height() * 0.6f);
                for (android.graphics.RectF r : new android.graphics.RectF[]{pb, yb, nb}) assertEquals(n + ": transport on the title row", cRowCy, r.centerY(), 1f);
                assertTrue(n + ": prev, play, next in a row at the right", pb.right <= yb.left + 1 && yb.right <= nb.left + 1 && nb.right <= W - Ui.dpf(20));
                assertTrue(n + ": small (" + yb.width() + ")", yb.width() <= Ui.dpf(44) && yb.width() >= Ui.dpf(36));
                assertTrue(n + ": the title clear of the transport (" + (title.getLeft() + title.getTranslationX() + title.getWidth() * title.getScaleX()) + " vs " + pb.left + ")",
                        title.getLeft() + title.getTranslationX() + title.getWidth() * title.getScaleX() <= pb.left);
                assertEquals(n + ": the progress line under them", cSeekY, seek.getTop() + seek.getTranslationY() + seek.getHeight() - Ui.dpf(7), 1f);
                android.graphics.RectF eb = boxOf(elapsed), rb = boxOf(remain);
                assertTrue(n + ": the times under the bar, above the sheet", eb.top > cSeekY && eb.bottom <= sheetTop && rb.bottom <= sheetTop);
                for (android.graphics.RectF r : new android.graphics.RectF[]{tb, ab, pb, yb, nb}) assertTrue(n + ": above the sheet " + r, r.bottom <= sheetTop && r.top >= Ui.statusInset);
                for (String f : new String[]{"more", "chip"}) assertTrue(n + ": " + f + " hidden over the sheet", !((View) field(a.np, f)).isShown());
                for (String f : new String[]{"title", "artist", "prev", "play", "next", "seek", "fromName", "outBtn"})
                    assertTrue(n + ": " + f + " shown", shown(a, f));
                assertTrue(n + ": no lyrics button in the phone strip (U1 4.6)", !shown(a, "lyricsBtn"));
                if (n.equals("folded")) shot(a, "round2_sheet_open");
                else shot(a, "round2_sheet_side_panel");
                // the compact controls take their taps (play, where it is drawn now)
                int[] taps = {0};
                play.setOnClickListener(v -> taps[0]++);
                tap(a.np, pl + yb.centerX(), yb.centerY());
                play.setOnClickListener(v -> Player.toggle());
                assertEquals(n + ": play takes a tap in the compact block", 1, taps[0]);
                assertEquals(n + ": and the sheet stays up", 1f, sheetK(a), 0.001f);
                // the seek bar scrubs there; the sheet does not move
                float sy = cSeekY;
                drag(a, pl + W * 0.3f, sy, pl + W * 0.7f, sy + Ui.dpf(30), 200);
                assertEquals(n + ": scrubbing does not move the sheet", 1f, sheetK(a), 0.001f);
                assertEquals(2, panel(a));
                // a sideways swipe above the sheet does not turn the page
                drag(a, pl + W * 0.8f, cSeekY - Ui.dpf(60), pl + W * 0.2f, cSeekY - Ui.dpf(60), 160);
                assertEquals(n + ": no page turn with the sheet up", 2, panel(a));
                assertEquals(n + ": still the cover under it", 0f, mode(a), 0.001f);

                // a drag down on its header lowers it, onto the page under it
                float hy = sheetTop + Ui.dpf(30);
                drag(a, pl + Ui.dpf(100), hy, pl + Ui.dpf(100), hy + travel * 0.7f, 300);
                settle();
                assertEquals(n + ": dragged down: the cover page again", 0, panel(a));
                assertEquals(n + ": down", 0f, sheetK(a), 0.001f);
                assertTrue(n + ": the strip at its place again", pill.getTranslationY() == 0f && title.getTranslationY() == titleRestTy);
                for (String f : new String[]{"more"}) assertTrue(n + ": " + f + " back", shown(a, f));
                assertTrue(n + ": the player stays open", a.np.isOpen());

                // a tap on where it plays from raises it, animated
                View name = (View) field(a.np, "fromName");
                name.performClick();
                Ui.Spring spring = (Ui.Spring) field(a.np, "sheetSpring");
                assertTrue(n + ": a tap raises it with the spring", spring.running && sheetK(a) < 0.02f);
                // (one frame at a time: Robolectric's frames come faster than the clock they report)
                for (int i = 0; i < 400 && sheetK(a) < 0.02f; i++) Shadows.shadowOf(Looper.getMainLooper()).runOneTask();
                float mid = sheetK(a);
                assertTrue(n + ": on its way up (" + mid + ")", mid > 0.02f && mid < 0.98f);
                settle();
                assertPanelShown(n + " tapped open", a);
                // (user 2026-12-01: the strip's text is the way to the queue)
                assertTrue(n + ": a tap on the text shows the queue", !(boolean) field(a.np, "sheetInfo"));
                assertPanelShown(n + " the queue", a);

                // the list scrolled down: a drag down scrolls it back (the sheet stays); at its top a pull down lowers it
                android.widget.ScrollView qs = (android.widget.ScrollView) queue;
                ViewGroup list = (ViewGroup) field(a.np, "queueList");
                qs.scrollTo(0, list.getChildAt(10).getTop());
                idle(100);
                int sy0 = qs.getScrollY();
                assertTrue(n + ": scrolled to row 10 (" + sy0 + ")", sy0 > 0);
                float ly = sheetTop + Ui.dpf(64 + 120);
                drag(a, pl + W * 0.5f, ly, pl + W * 0.5f, ly + Ui.dpf(150), 300);
                assertTrue(n + ": a drag down scrolls the list (" + sy0 + " -> " + qs.getScrollY() + ")", qs.getScrollY() < sy0);
                assertEquals(n + ": the sheet stays up", 1f, sheetK(a), 0.001f);
                qs.scrollTo(0, 0);
                idle(100);
                drag(a, pl + W * 0.5f, ly, pl + W * 0.5f, ly + travel * 0.6f, 200);
                settle();
                assertEquals(n + ": pulled down at the list's top: lowered", 0, panel(a));
                assertEquals(0f, sheetK(a), 0.001f);

                // a drag down on the compact block lowers it, and does not close the player
                name.performClick(); settle();
                assertEquals(2, panel(a));
                drag(a, pl + W * 0.5f, cRowCy - Ui.dpf(30), pl + W * 0.5f, cRowCy - Ui.dpf(30) + travel * 0.6f, 200);
                settle();
                assertEquals(n + ": a drag down on the compact block lowers it", 0, panel(a));
                assertTrue(n + ": not the player", a.np.isOpen());

                // from the lyrics page: raised over it, lowered onto it again
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(1, panel(a));
                name.performClick(); settle();
                assertPanelShown(n + " over the lyrics", a);
                assertEquals(n + ": the lyrics page under it", 1f, mode(a), 0.001f);
                assertTrue(n + ": the lyrics step away from the compact block", ((View) field(a.np, "panelHost")).getAlpha() < 0.01f);
                name.performClick(); settle();
                assertEquals(n + ": lowered onto the lyrics again", 1, panel(a));
                assertPanelShown(n + " lyrics again", a);
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(0, panel(a));

                // the back key lowers the sheet first, then closes the player
                name.performClick(); settle();
                assertEquals(2, panel(a));
                a.onBackPressed();
                settle();
                assertEquals(n + ": back lowers the sheet", 0, panel(a));
                assertEquals(0f, sheetK(a), 0.001f);
                assertTrue(n + ": and leaves the player open", a.np.isOpen());
                a.onBackPressed(); idle(900);
                assertTrue(n + ": back again closes the player", !a.np.isOpen());
                a.onMini();
                idle(1000);
                relayout(a);

                // TalkBack: the strip is the sheet's handle, with expand / collapse
                assertEquals(a.getString(R.string.np_info_handle), String.valueOf(pill.getContentDescription()));
                android.view.accessibility.AccessibilityNodeInfo info = pill.createAccessibilityNodeInfo();
                assertTrue(n + ": expand offered", info.getActionList().contains(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND));
                assertTrue(pill.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_EXPAND, null));
                settle();
                assertEquals(n + ": expanded", 2, panel(a));
                info = pill.createAccessibilityNodeInfo();
                assertTrue(n + ": collapse offered", info.getActionList().contains(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE));
                assertTrue(pill.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_COLLAPSE, null));
                settle();
                assertEquals(n + ": collapsed", 0, panel(a));

                if (n.equals("folded")) {
                    // the live lyric line is the compact block's top line, a pill over the cover
                    MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                    Player.Track t1 = LocalMusic.songs.get(0);
                    cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
                    playTrack(t1, 6000);
                    assertEquals("Second line of the song", nowLineText(a));
                    name.performClick(); settle();
                    assertEquals(2, panel(a));
                    assertEquals("the lyric line over the sheet", "Second line of the song", nowLineText(a));
                    // (the pill it draws, not its view: the view keeps the three lines' height of the cover page)
                    View nlv = (View) field(a.np, "nowLine");
                    drawFrame(a);
                    android.graphics.RectF vb = drawnBox(nlv), pr = (android.graphics.RectF) own(nlv, "pill"), tb2 = drawnBox(title);
                    android.graphics.RectF lb = new android.graphics.RectF(vb.left + pr.left * nlv.getScaleX(), vb.top + pr.top * nlv.getScaleY(),
                            vb.left + pr.right * nlv.getScaleX(), vb.top + pr.bottom * nlv.getScaleY());
                    assertTrue("on top of the compact block (" + lb + ", title " + tb2 + ")", lb.bottom <= tb2.top + 1 && lb.top >= Ui.statusInset);
                    shot(a, "round2_sheet_lyric_line");
                    name.performClick(); settle();
                    assertEquals("Second line of the song", nowLineText(a));
                    MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                }

                // the page swipe and the closing drag work with the sheet down
                android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider(ds -> new org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(200_000, 0));
                int i0 = LocalMusic.index;
                drag(a, pl + W * 0.8f, art.centerY(), pl + W * 0.2f, art.centerY(), 160);
                assertEquals(n + ": with the sheet down the cover swipes to the next song (U1 4.4)", i0 + 1, LocalMusic.index);
                assertEquals(0, panel(a));
                assertEquals(0f, sheetK(a), 0.001f);
                idle(3200);

                // fold / unfold with the sheet up: up again in each full-bleed layout, in the right pane in the wide one
                name.performClick(); settle();
                assertEquals(2, panel(a));
                if (n.equals("folded")) {
                    resize(c, UNFOLDED_SIZE);
                    assertTrue("unfolded: the wide player with the queue", a.np.wide && panel(a) == 2);
                    assertEquals("unfolded: no sheet there", 0f, sheetK(a), 0.001f);
                    assertPanelShown("unfolded", a);
                    resize(c, FOLDED_SIZE);
                    assertTrue("folded again: the phone player", !a.np.wide && (boolean) field(a.np, "fullBleed"));
                    assertEquals("folded again: the queue", 2, panel(a));
                    assertPanelShown("folded again", a);
                    idle(300);
                    assertTrue("folded again: its rows", ((ViewGroup) field(a.np, "queueList")).getChildCount() > 10);
                } else {
                    resize(c, FOLDED_SIZE);
                    assertTrue("folded: the phone player", !a.np.isSide() && (boolean) field(a.np, "fullBleed"));
                    assertEquals("folded: the queue", 2, panel(a));
                    assertPanelShown("folded", a);
                    resize(c, UNFOLDED_SIZE);
                    // (user 2026-12-01: unfolded from the cover screen's player, the player stays whole; back to the split)
                    assertTrue("unfolded: the whole window", a.np.isOpen() && !a.np.isSide());
                    a.np.collapse(); settle();
                    assertTrue("unfolded: the side panel again", a.np.isSide() && (boolean) field(a.np, "fullBleed"));
                    assertEquals("unfolded: the queue", 2, panel(a));
                    assertPanelShown("unfolded side", a);
                }
                a.onBackPressed(); settle();
                assertEquals(0, panel(a));
                // a drag down from the cover with the sheet down still closes the player
                relayout(a);
                art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                int pl2 = playerLeft(a), W2 = ((View) field(a.np, "content")).getWidth();
                drag(a, pl2 + W2 * 0.5f, art.centerY(), pl2 + W2 * 0.52f, art.centerY() + a.np.getHeight() * 0.35f, 200);
                assertTrue(n + ": the closing drag still closes the player", !a.np.isOpen());
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                Player.playingSourceTitle = null; Player.playingSourceUri = null; Player.playingSourceCount = -1;
                LocalMusic.queue.clear(); LocalMusic.original.clear();
                c.pause().stop().destroy();
            }
        }
    }

    // ---------------------------------------------------------------- round 2, part JK

    /** The Playback settings page, scrolled so that {@code v} is near the top. */
    static Page playbackSettings(MainActivity a) {
        a.onTab(3, false); idle(500);
        a.push(new Settings.PlaybackPage(a)); idle(900);
        return a.currentPage();
    }

    static void scrollTo(Page p, View v) {
        p.scroll.scrollTo(0, Math.max(0, topIn(v, p.content) - Ui.dp(120)));
        idle(300);
    }

    /** The player screen card of the Playback settings page. */
    static Widgets.Group playerScreenGroup(MainActivity a, Page page) {
        TextView header = findText(page.content, a.getString(R.string.set_player_screen));
        assertNotNull("player screen group", header);
        return (Widgets.Group) header.getParent();
    }

    /** The choice cards in the block of the card that holds the setting titled {@code title}. */
    static ViewGroup choiceCardsUnder(Widgets.Group g, TextView title) {
        int i = rowIndex(g.card, title);
        assertTrue("'" + title.getText() + "' is in the card", i >= 0);
        return (ViewGroup) findByClass(g.card.getChildAt(i), "ChoiceCards");
    }

    /** The colour on the left edge of card {@code i}, half way down (its outline), drawn on its own. */
    static int cardEdge(ViewGroup cards, int i) {
        View card = cards.getChildAt(i);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(card.getWidth(), card.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(Ui.card());
        card.draw(new android.graphics.Canvas(b));
        int px = b.getPixel(Math.max(1, Ui.dp(1)), card.getHeight() / 2);
        b.recycle();
        return px;
    }

    static boolean thin(MainActivity a) throws Exception {
        View seek = (View) field(a.np, "seek");
        Field f = seek.getClass().getDeclaredField("thin");
        f.setAccessible(true);
        return f.getBoolean(seek);
    }

    static void pick(ViewGroup cards, int i) {
        assertTrue("choice " + i + " is there", cards != null && cards.getChildCount() > i);
        cards.getChildAt(i).performClick();
        idle(600);
    }

    /**
     * Round 2, user item J, after user 2026-12-01 ("전체화면 미러 선택창이랑 컨트롤 위치 선택창도 제거"): Settings > Playback >
     * Player screen has no "Controls position" any more (nor the full window's mirror choice), only "Seek bar" (Wave /
     * Line) with its subtitle over choice cards with small pictures drawn in code, in English, Korean and Japanese, after
     * the switches and before the reflection. The chosen card is outlined in the accent colour, the others are not. A
     * pick is stored and the open player follows it at once (not opened again): Line draws the flat line in every player
     * layout (phone, side panel, stage 2, stage 3's card). The choice outlasts the activity being re-created.
     */
    @Test public void playerChoiceCards() throws Exception {
        for (String lang : new String[]{"en", "ko", "ja"}) {
            ActivityController<MainActivity> c = launch((lang.equals("en") ? "" : lang + "-") + FOLDED);
            MainActivity a = c.get();
            try {
                MainActivity.prefs(a).edit().remove("seek_style").remove(NowPlaying.PREF_VOLUME).commit();
                playFirstSong(a);
                Page page = playbackSettings(a);
                Widgets.Group g = playerScreenGroup(a, page);
                assertNull(lang + ": no controls position setting", findText(g.card, "Controls position"));
                TextView seekT = findText(g.card, a.getString(R.string.np_seek_bar));
                assertNotNull(lang + ": '" + a.getString(R.string.np_seek_bar) + "' in the player screen card", seekT);
                assertNotNull(lang + ": its subtitle", findText(g.card, a.getString(R.string.np_seek_bar_sub)));
                TextView total = findText(g.card, a.getString(R.string.show_total));
                assertTrue(lang + ": after the switches", rowIndex(g.card, total) < rowIndex(g.card, seekT));
                ViewGroup sk = choiceCardsUnder(g, seekT);
                assertNotNull(lang + ": seek bar choice cards", sk);
                String[] sl = {a.getString(R.string.np_seek_wave), a.getString(R.string.np_seek_line)};
                assertEquals(lang + ": two seek bars", 2, sk.getChildCount());
                for (int i = 0; i < 2; i++) {
                    assertNotNull(lang + ": card " + sl[i], findText(sk.getChildAt(i), sl[i]));
                    assertEquals(lang + ": " + sl[i] + " chosen by default only for Wave", i == 0, sk.getChildAt(i).isSelected());
                    assertEquals(lang + ": TalkBack reads " + sl[i], sl[i], String.valueOf(sk.getChildAt(i).getContentDescription()));
                    assertEquals(lang + ": a radio button for TalkBack", "android.widget.RadioButton", String.valueOf(sk.getChildAt(i).getAccessibilityClassName()));
                }
                for (int i = 0; i < 2; i++) assertEquals(lang + ": " + sl[i] + " outline", i == 0, near(cardEdge(sk, i), Ui.ACCENT, 10));
                scrollTo(page, seekT);
                shot(a, "round2_settings_player_" + lang);

                // picks reach the open player at once
                a.np.open(); idle(1000);
                NowPlaying np = a.np;
                View vol = (View) field(a.np, "vol");
                assertTrue(lang + ": no volume bar", !vol.isShown());
                assertTrue(lang + ": the phone: the wave by default", !thin(a));
                pick(sk, 1);
                assertEquals(lang + ": stored", "line", MainActivity.prefs(a).getString("seek_style", "wave"));
                assertTrue(lang + ": Line chosen", sk.getChildAt(1).isSelected() && !sk.getChildAt(0).isSelected());
                assertTrue(lang + ": Line outlined now", near(cardEdge(sk, 1), Ui.ACCENT, 10) && !near(cardEdge(sk, 0), Ui.ACCENT, 10));
                assertTrue(lang + ": the same open player", a.np == np && a.np.isOpen());
                assertTrue(lang + ": the phone: the flat line", thin(a));
                pick(sk, 0);
                assertTrue(lang + ": the phone: the wave again", !thin(a));
                if (lang.equals("en")) {
                    // the choice outlasts the activity being re-created
                    pick(sk, 1);
                    a.np.close(); idle(800);
                    c.recreate();
                    idle(800);
                    MainActivity b = c.get();
                    if (!b.root.isAttachedToWindow()) c.visible();
                    idle(800);
                    assertNotSame("re-created", a, b);
                    a = b;
                    playFirstSong(a);
                    a.np.open(); idle(1000);
                    assertTrue("after re-creation: the flat line", thin(a));
                    a.np.close(); idle(800);
                    Page p2 = playbackSettings(a);
                    Widgets.Group g2 = playerScreenGroup(a, p2);
                    ViewGroup sk2 = choiceCardsUnder(g2, findText(g2.card, a.getString(R.string.np_seek_bar)));
                    assertTrue("after re-creation: Line chosen", sk2.getChildAt(1).isSelected());
                }
            } finally {
                MainActivity.prefs(a).edit().remove("seek_style").commit();
                c.pause().stop().destroy();
            }
        }
        // the tablet: the side panel beside the settings, then stage 2 and stage 3's card
        ActivityController<MainActivity> t = launch("w707dp-h700dp-420dpi");
        MainActivity a = t.get();
        try {
            MainActivity.prefs(a).edit().remove("seek_style").commit();
            playFirstSong(a);
            Page page = playbackSettings(a);
            Widgets.Group g = playerScreenGroup(a, page);
            ViewGroup sk = choiceCardsUnder(g, findText(g.card, a.getString(R.string.np_seek_bar)));
            a.onMini(); idle(1000);
            assertTrue("side panel", a.np.isSide() && (boolean) field(a.np, "fullBleed"));
            View seek = (View) field(a.np, "seek");
            assertTrue("side panel: the wave", !thin(a));
            pick(sk, 1);
            assertTrue("side panel: the flat line", thin(a));
            a.np.expand(); idle(1000);
            assertTrue("stage 2", a.np.wide && panel(a) == 0);
            assertTrue("stage 2: the flat line", thin(a));
            showPane(a); idle(100);
            assertTrue("stage 3", a.np.wide && panel(a) != 0);
            tapCover(a);
            assertTrue("stage 3: the card's progress bar shown", seek.isShown());
            assertTrue("stage 3 card: the flat line", thin(a));
            pick(sk, 0);
            assertTrue("stage 3 card: the wave again, at once", !thin(a));
        } finally {
            MainActivity.prefs(a).edit().remove("seek_style").commit();
            t.pause().stop().destroy();
        }
    }

    /** The slider right under the row titled {@code title} in the card (the reflection size rows). */
    static View sliderUnder(Widgets.Group g, TextView title) {
        assertNotNull("the reflection size row is there", title);
        int i = rowIndex(g.card, title);
        assertTrue("'" + title.getText() + "' is in the card", i >= 0 && i + 1 < g.card.getChildCount());
        View s = g.card.getChildAt(i + 1);
        assertEquals("a slider under '" + title.getText() + "'", "GlassSlider", s.getClass().getSimpleName());
        return s;
    }

    /** The value shown at the right of the row titled {@code title}. */
    static String rowValue(Widgets.Group g, TextView title) {
        Object v = g.card.getChildAt(rowIndex(g.card, title)).getTag();
        return v instanceof TextView ? String.valueOf(((TextView) v).getText()) : null;
    }

    /** A finger on {@code slider} at the step {@code k} of {@code steps} (DOWN, or MOVE when {@code down} is false). */
    static void slideTo(View slider, int k, int steps, int action) {
        float pad = Ui.dpf(18), x = pad + (slider.getWidth() - pad * 2) * k / (float) steps;
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t, action, x, slider.getHeight() / 2f, 0);
        slider.dispatchTouchEvent(e);
        e.recycle();
    }

    static void slide(View slider, int k, int steps) {
        slideTo(slider, k, steps, android.view.MotionEvent.ACTION_DOWN);
        slideTo(slider, k, steps, android.view.MotionEvent.ACTION_UP);
    }

    /** A cover with a red top, black and white stripes, a blue bottom (as in topStackOrder). */
    static android.graphics.Bitmap stripedCover() {
        android.graphics.Bitmap cover = solid(640, 640, 0xFFE11D2E);
        android.graphics.Canvas cc = new android.graphics.Canvas(cover);
        for (int x = 0; x < 640; x += 80) cc.drawRect(x, 128, x + 40, 576, paint(0xFFF4F4F4));
        for (int x = 40; x < 640; x += 80) cc.drawRect(x, 128, x + 40, 576, paint(0xFF181818));
        cc.drawRect(0, 576, 640, 640, paint(0xFF1D4ED8));
        return cover;
    }

    /**
     * Round 2, user item K, changed by the user 2026-12-01 ("반사 비율 설정은 상하 여유공간을 보고 정해야 ... 상단 최소=상단바
     * 두께고 증감에 따른 비율 변화는 너한테 맡긴다"): the reflection's sizes follow the room around the cover, so under the
     * Reflection setting only "Reflection strength" stays (0 to 100%, 100% by default, "Off" at 0); "Top reflection",
     * "Bottom reflection" and "Reflection height" are gone (and the Never choice that greyed it out, user 2026-12-01),
     * in English, Korean and Japanese. On the open player (Fold6 cover screen): the band over the cover is the automatic
     * one ({@link NowPlaying#autoTopBand}: none without spare height, at most 3 status bars and 60% of the cover), and the
     * mirror under the cover gets more height than the band above it.
     */
    @Test public void reflectionSizesSettings() throws Exception {
        for (String lang : new String[]{"en", "ko", "ja"}) {
            ActivityController<MainActivity> c = launch((lang.equals("en") ? "" : lang + "-") + FOLDED);
            MainActivity a = c.get();
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").remove("imm_refl_alpha").commit();
                a.np.reflectionChanged();
                seedBitmap(LocalMusic.songs.get(0), stripedCover());
                playFirstSong(a);
                Page page = playbackSettings(a);
                Widgets.Group g = playerScreenGroup(a, page);
                // (user 2026-12-01: the reflection sliders were tuning aids and are gone; the defaults are used)
                for (int gone : new int[]{R.string.reflection, R.string.imm_refl_alpha, R.string.imm_bg_blur, R.string.swap_ms,
                        R.string.reflection_top, R.string.reflection_bottom, R.string.imm_refl_height}) {
                    assertNull(lang + ": '" + a.getString(gone) + "' is gone", findText(g.card, a.getString(gone)));
                }
                a.pop(); idle(400);
                if (!lang.equals("en")) continue;

                // the open player: the automatic sizes
                a.np.open(); idle(1000);
                bars(a);
                relayout(a);
                int s = Ui.statusInset, W = a.np.getWidth();
                android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
                float band = (float) field(a.np, "topBandH");
                assertEquals("the cover right under the wash and the band", s + band, slot.top, 0.5f);
                // (the fixed rule, user 2026-12-01: the cover screen 1:1, so no less mirrored under the cover than above it)
                float below = (float) field(a.np, "ctrlY") + Ui.dpf(24) - slot.bottom;
                assertTrue("no less mirrored under the cover (" + below + ") than above it (" + band + ")", band <= 0.001f || below >= band - 1f);
                shot(a, "reflection_auto_folded");
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().remove("reflection").remove("imm_refl_alpha").commit();
                c.pause().stop().destroy();
            }
        }
    }

    // ---------------------------------------------------------------- round 2, part E

    static Object dockField(MainActivity a, String name) throws Exception {
        Field f = Dock.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(a.dock);
    }

    /** Where the dock's bottom row ends: above the gesture bar and the "raise" setting, or above the keyboard. */
    static float dockBottomY(MainActivity a) throws Exception {
        java.lang.reflect.Method m = Dock.class.getDeclaredMethod("bottomY");
        m.setAccessible(true);
        return (float) m.invoke(a.dock);
    }

    /** The header made as tall as the status bar {@link #bars} set needs (as the window insets do on a device). */
    static void fitHeaderToBars(MainActivity a) throws Exception {
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("fitHeader");
        m.setAccessible(true);
        m.invoke(a);
        idle(300);
    }

    /** The whole window drawn into a bitmap. */
    static android.graphics.Bitmap windowFrame(MainActivity a) {
        View d = a.getWindow().getDecorView();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(d.getWidth(), d.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        d.draw(new android.graphics.Canvas(b));
        return b;
    }

    /** Where the search field is drawn in the dock (it is laid out once and moved to its host while drawing). */
    static android.graphics.RectF fieldBox(Dock d) {
        float l = d.field.getLeft() + d.field.getTranslationX(), t = d.field.getTop() + d.field.getTranslationY();
        return new android.graphics.RectF(l, t, l + d.field.getWidth(), t + d.field.getHeight());
    }

    /**
     * Round 2, user item E: on tablet-sized windows (since feedback 4 those at least 840dp wide, Android's Expanded class: a 1000x800 window, the Tab S10+ in landscape, a small 960x600 tablet)
     * one row at the bottom holds the tab pill (sidebar button and the four tabs), the search circle and the music bar
     * (cover, title, artist, play / pause, next and a hairline of progress), like the reference; the header's row keeps only
     * the title and its own pill. Every part works: a tab, the sidebar button, search (the field in the row, rising with the
     * keyboard), the music bar's tap, play / pause and next. Beside the player's side panel the row fits the area left and
     * the music bar hides (the player is open); it comes back when the panel closes. The phone's dock is unchanged.
     */
    @Test public void tabletBottomRowHoldsTabsSearchAndMusicBar() throws Exception {
        for (String[] size : new String[][]{{"w1000dp-h800dp-420dpi", "1000"}, {"w1280dp-h800dp-xhdpi", "1280"}, {"w960dp-h600dp-xhdpi", "960x600"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                // (no media player left over from an earlier test; the album queued directly: Robolectric cannot open songs)
                if (LocalMusic.mp != null) { try { LocalMusic.mp.release(); } catch (Throwable ignored) {} LocalMusic.mp = null; }
                LocalMusic.queue.clear(); LocalMusic.queue.addAll(LocalMusic.songs); LocalMusic.index = 0;
                Player.Track song = LocalMusic.songs.get(0);
                seedArt(song);
                playFirstSong(a);
                // 80% played (and standing still, so the hairline does not move during the test)
                Player.playing = false; Player.progress = song.duration * 4 / 5; Player.stamp = android.os.SystemClock.elapsedRealtime();
                Player.notifyAll0();
                idle(700);
                bars(a);
                fitHeaderToBars(a);
                drawFrame(a);
                Dock d = a.dock;
                int W = a.root.getWidth(), H = a.root.getHeight();
                assertTrue(n + ": tablet UI", a.tabletUi() && d.tablet);

                // one row at the bottom: tabs | search | music bar
                assertTrue(n + ": the tab pill at the bottom (top " + d.pill.top + " of " + H + ")", d.pill.top > H * 0.8f);
                assertEquals(n + ": the row ends above the gesture bar", dockBottomY(a), d.pill.bottom, 1f);
                assertEquals(n + ": the search circle in the same row", d.pill.centerY(), d.circle.centerY(), Ui.dpf(1));
                assertEquals(n + ": the music bar in the same row", d.circle.centerY(), d.mini.centerY(), Ui.dpf(1));
                // (user 2026-12-02, "검색이 바에서 독립하는데?": search is the pill's last slot, not a circle beside it)
                assertTrue(n + ": in order tabs, search, music bar (" + d.pill + " " + d.circle + " " + d.mini + ")",
                        searchInPill(d) && d.circle.right < d.mini.left);
                assertTrue(n + ": inside the 16dp margins", d.pill.left >= Ui.dpf(16) - 1 && d.mini.right <= W - Ui.dpf(16) + 1);
                assertTrue(n + ": the search slot as wide as a tab (" + d.circle.width() / Ui.density + "dp)", d.circle.width() >= Ui.dpf(68) - 1);
                assertTrue(n + ": the music bar has room for the title (" + d.mini.width() / Ui.density + "dp)", d.mini.width() >= Ui.dpf(220));
                // the header's row: no tab pill there, its own pill (source, account) on the right
                assertTrue(n + ": no tab pill in the header's row", d.pill.top > a.header.getBottom() && d.pill.top > a.header.barBottom());
                assertTrue(n + ": the header's pill at the top right", !a.header.pill.isEmpty() && a.header.pill.right > W - Ui.dpf(20)
                        && a.header.pill.bottom <= a.header.barBottom());
                // the music bar: the cover at its left end, the hairline of progress along its bottom (80%: the middle is the accent)
                android.graphics.RectF art = d.miniArtRect();
                assertTrue(n + ": the cover at the music bar's left end (" + (art.left - d.mini.left) / Ui.density + "dp)",
                        art.left - d.mini.left < Ui.dpf(24) && art.left > d.mini.left && art.centerY() == d.mini.centerY());
                android.graphics.Bitmap f = windowFrame(a);
                // (user 2026-12-02, "하단바 재생중 표기 얇은 줄이 아니라 재생바 전체를 채우는 스타일": the played part fills
                // the bar in an accent tint; at 80% the middle is played and the last tenth is not)
                int py = (int) (d.mini.bottom - Ui.dpf(4));
                int px = f.getPixel((int) d.mini.centerX(), py), un = f.getPixel((int) (d.mini.left + d.mini.width() * 0.93f), py);
                int ac = Ui.ACCENT;
                double dPlayed = colorDist(px, ac), dUn = colorDist(un, ac);
                assertTrue(n + ": the played part leans to the accent (" + Integer.toHexString(px) + " vs unplayed " + Integer.toHexString(un)
                        + ", accent " + Integer.toHexString(ac) + ")", dPlayed + 6 < dUn);
                f.recycle();
                shot(a, "round2_bottom_bar_" + n);

                // a tab: the library
                java.lang.reflect.Method sc = Dock.class.getDeclaredMethod("slotCenter", int.class);
                sc.setAccessible(true);
                tap(d, (float) sc.invoke(d, 2), d.pill.centerY());
                assertEquals(n + ": the library tab", 2, d.selected);
                assertSame(n + ": the library in front", stack(a, 2).get(0), a.currentPage());

                // (user 2026-12-01, "사이드 탭 완전삭제": no sidebar; the row starts at the window's left)
                drawFrame(a);
                // (user 2026-12-01 "지금 재생중 바 좌측으로 이동시키지 말고 우측 고정" was the right end; user 12-03 "이제 5:5라서
                // 하단바도 5:5": the music bar centred in the right half, the tabs and search left of it)
                assertEquals(n + ": the music bar centred in the right half (" + d.pill + " " + d.mini + ")", W * 0.75f, d.mini.centerX(), Ui.dpf(2));
                assertTrue(n + ": the tabs from the window's left, clear of the music bar (" + d.pill + " " + d.circle + " " + d.mini + ")",
                        d.pill.left >= Ui.dpf(Dock.ROW_M) - 1 && d.pill.left < W / 2f && d.circle.right < d.mini.left);

                // the search circle: the field opens in the row (the pill grows over the circle), the music bar stays
                float rowCy = d.pill.centerY();
                tap(d, d.circle.centerX(), d.circle.centerY());
                assertTrue(n + ": the circle starts search", d.inSearch());
                drawFrame(a);
                android.graphics.RectF fb = fieldBox(d);
                assertEquals(n + ": the search field in the row", rowCy, fb.centerY(), Ui.dpf(4));
                assertTrue(n + ": the field inside the grown pill (" + fb + " in " + d.pill.left + ".." + d.circle.right + ")",
                        fb.left >= d.pill.left && fb.right <= d.circle.right);
                assertTrue(n + ": the music bar stays right of it", d.mini.left > d.circle.right && d.mini.width() >= Ui.dpf(220));
                if (n.equals("1280")) shot(a, "round2_bottom_bar_search_1280");
                d.setImeOffset(Ui.dp(300));
                drawFrame(a);
                assertTrue(n + ": the row rides above the keyboard (" + d.pill.bottom + ")", d.pill.bottom <= H - Ui.dpf(300) + 1
                        && Math.abs(d.mini.centerY() - d.pill.centerY()) <= Ui.dpf(1));
                assertEquals(n + ": the field with it", d.pill.centerY(), fieldBox(d).centerY(), Ui.dpf(4));
                d.setImeOffset(0);
                a.onExitSearch(); idle(900);
                drawFrame(a);
                assertTrue(n + ": search closed", !d.inSearch());
                assertEquals(n + ": the row down again", rowCy, d.pill.centerY(), 1f);

                // the music bar: a swipe (the queue moves on), play / pause (a streamed song: it flips at once)
                // (U1 6.1: where the bar opens the split player, its full-screen button is at the right end, before next)
                java.lang.reflect.Method fullA = Dock.class.getDeclaredMethod("miniFullA");
                fullA.setAccessible(true);
                float shift = (float) fullA.invoke(d) > 0.5f ? Ui.dpf(40) : 0f;
                // (user 12-03, "여기도 다음곡 버튼 삭제ㅡ 스와이프는 되네": no next button on any music bar, a tablet's too; play /
                // pause at the right end, and a swipe to the left along the bar goes on to the next song)
                float playX = d.mini.right - Ui.dpf(14 + 20) - shift;
                {
                    float sx0 = d.mini.centerX() + Ui.dpf(60), sx1 = d.mini.centerX() - Ui.dpf(60), sy = d.mini.centerY();
                    long t0 = android.os.SystemClock.uptimeMillis();
                    d.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, sx0, sy, 0));
                    for (int i = 1; i <= 8; i++)
                        d.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 25 * i, android.view.MotionEvent.ACTION_MOVE, sx0 + (sx1 - sx0) * i / 8f, sy, 0));
                    d.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 208, android.view.MotionEvent.ACTION_UP, sx1, sy, 0));
                    idle(600);
                }
                assertEquals(n + ": a swipe to the left plays the next song", 1, LocalMusic.index);
                assertTrue(n + ": the swipe did not open the player", !a.np.isOpen());
                Player.Track stream = new Player.Track();
                stream.id = "stream1"; stream.uri = "spotify:track:stream1"; stream.name = "Stream Song"; stream.artist = "Prism Band"; stream.duration = 200_000L;
                Player.track = stream; Player.playing = true; Player.notifyAll0();
                idle(300);
                drawFrame(a);
                tap(d, playX, d.mini.centerY());
                assertTrue(n + ": play / pause takes the tap (paused)", !Player.playing);
                tap(d, playX, d.mini.centerY());
                assertTrue(n + ": and plays again", Player.playing);
                assertTrue(n + ": the buttons did not open the player", !a.np.isOpen());

                // a tap on the bar opens the player beside the pages; the row fits the area left and the music bar hides
                playFirstSong(a);
                Player.playing = false; Player.notifyAll0();
                idle(300);
                drawFrame(a);
                tap(d, d.mini.centerX(), d.mini.centerY());
                idle(600);
                assertTrue(n + ": a tap on the music bar opens the side panel", a.np.isOpen() && a.np.isSide());
                drawFrame(a);
                int pl = playerLeft(a);
                assertTrue(n + ": the music bar hides (the player is open)", d.miniHidden);
                // (user 2026-12-01 "태블릿 모드 하단바 크기변경하지 말고 큰채로 고정": a tablet window keeps its own row beside
                // the panel even where the area left is phone-sized, as assertBottomRowBesidePanel)
                if (d.tablet) {
                    assertTrue(n + ": the row beside the panel (circle ends at " + d.circle.right + ", panel at " + pl + ")",
                            // (its size kept, it can come closer to a wide panel than 16dp: clear of it, as there)
                            d.circle.right <= pl && d.pill.left >= Ui.dpf(16) - 1 && searchInPill(d));
                } else {
                    // (U1 6.2: a phone-sized area beside the panel has the phone's tab bar, no search circle)
                    assertTrue(n + ": the phone tab bar beside the panel (" + d.pill + ", panel at " + pl + ")",
                            // (user 2026-12-01, "하단바 ... 가운데로 더 늘려줘": 10dp from the side, was 16)
                            !d.tablet && d.circle.isEmpty() && d.pill.left >= Ui.dpf(Dock.PHONE_BAR_SIDE_DP) - 1 && d.pill.right <= pl - Ui.dpf(SplitRatio.BAND_DP) + 1);
                }
                assertTrue(n + ": still at the bottom", d.pill.top > H * 0.8f && Math.abs(d.pill.bottom - dockBottomY(a)) <= 1f);
                if (n.equals("1000")) shot(a, "round2_bottom_bar_side_1000");
                a.np.close(); idle(1200);
                drawFrame(a);
                assertTrue(n + ": closed: the music bar back (" + d.mini + ")", !d.miniHidden && d.mini.width() >= Ui.dpf(220) && d.mini.left > d.circle.right);
                assertEquals(n + ": in the row again", d.pill.centerY(), d.mini.centerY(), Ui.dpf(1));
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                LocalMusic.queue.clear(); LocalMusic.index = 0;
                c.pause().stop().destroy();
            }
        }
        // the phone (the Fold6 cover screen) keeps its one pill with the music bar above it
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            idle(600);
            drawFrame(a);
            Dock d = a.dock;
            int W = a.root.getWidth();
            assertTrue("phone: no search circle (one pill)", !d.tablet && d.circle.isEmpty());
            assertTrue("phone: the music bar above the pill", d.mini.bottom <= d.pill.top);
            // (user 2026-12-01, "하단바 ... 가운데로 더 늘려줘": 10dp margins, up to 460dp; was 16dp, 420dp)
            assertEquals("phone: the pill across the window", Math.min(W - Ui.dpf(Dock.PHONE_BAR_SIDE_DP * 2), Ui.dpf(Dock.PHONE_BAR_MAX_DP)), d.pill.width(), 1f);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** The queue's "Nothing queued" note, or null. */
    private static TextView queueNote(MainActivity a) throws Exception {
        ViewGroup list = (ViewGroup) field(a.np, "queueList");
        String want = a.getString(R.string.queue_empty);
        for (int i = 0; i < list.getChildCount(); i++)
            if (list.getChildAt(i) instanceof TextView && want.contentEquals(((TextView) list.getChildAt(i)).getText())) return (TextView) list.getChildAt(i);
        return null;
    }

    /**
     * Round 2, user item F (2): with nothing queued, the queue's note starts where the queue's toggles and header do (24dp
     * in), with room above and below it, and can wrap; in the queue sheet of the folded phone and in the right-hand pane
     * of stage 3.
     */
    @Test public void nothingQueuedLinesUpWithTheQueue() throws Exception {
        for (String[] size : new String[][]{{FOLDED, "w369dp"}, {"w707dp-h700dp-420dpi", "707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                // on-device music, playing a song with an empty queue
                LocalMusic.queue.clear(); LocalMusic.index = 0;
                playFirstSong(a);
                assertTrue(n + ": device music", Player.local() && !UnifiedPlaylist.isActive() && LocalMusic.fullQueue().isEmpty());
                a.onMini();
                idle(1000);
                bars(a);
                relayout(a);
                // (U1 4.6: the strip's queue button opens the sheet with the queue)
                ((View) field(a.np, "queueBtn")).performClick(); idle(900);
                assertEquals(n + ": the queue", 2, panel(a));
                if (n.equals("707")) {
                    a.np.expand(); idle(1000);
                    assertTrue(n + ": stage 3 with the queue", a.np.wide && !a.np.isSide() && panel(a) == 2);
                }
                assertPanelShown(n, a);
                drawFrame(a);
                ViewGroup list = (ViewGroup) field(a.np, "queueList");
                ViewGroup toggles = (ViewGroup) list.getChildAt(0), head = (ViewGroup) list.getChildAt(1);
                TextView note = queueNote(a);
                assertNotNull(n + ": the note", note);
                assertTrue(n + ": the note shown", note.isShown());
                assertEquals(n + ": the toggles start 24dp in", Ui.dp(24), toggles.getPaddingLeft());
                assertEquals(n + ": the note starts where the toggles do", toggles.getPaddingLeft(), note.getPaddingLeft());
                assertEquals(n + ": and where the header does", head.getPaddingLeft(), note.getPaddingLeft());
                assertEquals(n + ": as far from the right edge", toggles.getPaddingRight(), note.getPaddingRight());
                assertEquals(n + ": the note's text starts under the first toggle", leftEdgeInWindow(toggles.getChildAt(0)),
                        leftEdgeInWindow(note) + note.getTotalPaddingLeft());
                assertTrue(n + ": room above it (" + note.getPaddingTop() + ")", note.getPaddingTop() > 0 && note.getPaddingBottom() > 0);
                assertTrue(n + ": the whole width of the list", note.getWidth() == list.getWidth() - list.getPaddingLeft() - list.getPaddingRight());
                assertTrue(n + ": it can wrap", note.getMaxLines() > 1);
                shot(a, "round2_queue_empty_" + n);
                a.np.close(); idle(900);
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                c.pause().stop().destroy();
            }
        }
    }

    // ---------------------------------------------------------------- round 2 review fixes

    /**
     * Round 2 review (states, high): a slow drag up on the "playing from" strip that is let go under half way springs the
     * sheet back down onto the page it was raised over; it is not left part way up (where it blocked the page swipe, the
     * closing drag and the cover flip). The same from the lyrics page (which is not loaded again) and when a sheet that is
     * already springing down is caught and let go low.
     */
    @Test public void slowPartWaySheetDragSettlesDown() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            seedArt(LocalMusic.songs.get(0));
            if (LocalMusic.mp != null) { try { LocalMusic.mp.release(); } catch (Throwable ignored) {} LocalMusic.mp = null; }
            LocalMusic.queue.clear(); LocalMusic.queue.addAll(LocalMusic.songs); LocalMusic.index = 0;
            playFirstSong(a);
            a.np.open();
            idle(1000);
            bars(a);
            relayout(a);
            View content = (View) field(a.np, "content"), sheet = (View) field(a.np, "sheetBody");
            int pl = playerLeft(a), W = content.getWidth();
            float stripTop = (float) field(a.np, "stripTop"), travel = (float) field(a.np, "travel");
            float x = pl + Ui.dpf(100);
            for (int page = 0; page <= 1; page++) {
                String n = page == 0 ? "cover page" : "lyrics page";
                if (page == 1) { ((View) field(a.np, "lyricsBtn")).performClick(); idle(900); }
                assertEquals(n, page, panel(a));
                // slowly up by 30% (about 0.25 travels a second) and let go
                float y0 = stripTop + Ui.dpf(30);
                long t = now();
                motion(a, t, t, android.view.MotionEvent.ACTION_DOWN, x, y0);
                float start = y0 - Ui.dpf(32);
                motion(a, t, t + 16, android.view.MotionEvent.ACTION_MOVE, x, start);
                assertTrue(n + ": the drag took the sheet", (boolean) field(a.np, "sheetDragging"));
                for (int i = 1; i <= 12; i++) motion(a, t, t + 16 + i * 100, android.view.MotionEvent.ACTION_MOVE, x, start - travel * 0.3f * i / 12f);
                assertEquals(n + ": part way up", 0.3f, sheetK(a), 0.05f);
                // (a mark in the lyrics view: loading them again would replace it)
                if (page == 1) lyricsMessage(a).set(field(a.np, "lyrics"), "probe");
                motion(a, t, t + 16 + 1300, android.view.MotionEvent.ACTION_UP, x, start - travel * 0.3f);
                if (page == 1) assertEquals(n + ": not loaded again when let go", "probe", lyricsMessage(a).get(field(a.np, "lyrics")));
                settle();
                assertEquals(n + ": let go under half way, slowly: back down", 0f, sheetK(a), 0.001f);
                assertEquals(n + ": the page it was raised over", page, panel(a));
                assertTrue(n + ": the sheet's list hidden again", !sheet.isShown());
            }
            ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
            assertEquals(0, panel(a));
            // with it down again the cover swipes to the next song (U1 4.4)
            org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider(ds -> new org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(200_000, 0));
            int before = LocalMusic.index;
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            drag(a, pl + W * 0.8f, art.centerY(), pl + W * 0.2f, art.centerY(), 160);
            idle(900);
            assertEquals("the cover swipe works again", before + 1, LocalMusic.index);
            assertEquals(0, panel(a));

            // a sheet springing down, caught on its header and let go low: down, not stuck
            View name = (View) field(a.np, "fromName");
            name.performClick(); settle();
            assertEquals(2, panel(a));
            name.performClick();
            for (int i = 0; i < 400 && sheetK(a) > 0.4f; i++) Shadows.shadowOf(Looper.getMainLooper()).runOneTask();
            float k0 = sheetK(a);
            assertTrue("on its way down (" + k0 + ")", k0 > 0.05f && k0 <= 0.4f);
            float sheetTop = (float) field(a.np, "sheetTop");
            float top = sheetTop + travel * (1f - k0), hy = top + Ui.dpf(20);
            long t = now();
            motion(a, t, t, android.view.MotionEvent.ACTION_DOWN, x, hy);
            motion(a, t, t + 16, android.view.MotionEvent.ACTION_MOVE, x, hy - Ui.dpf(32));
            for (int i = 1; i <= 6; i++) motion(a, t, t + 16 + i * 100, android.view.MotionEvent.ACTION_MOVE, x, hy - Ui.dpf(32) - Ui.dpf(2) * i);
            float k1 = sheetK(a);
            assertTrue("caught (" + k1 + ")", (boolean) field(a.np, "sheetDragging") && k1 < 0.5f);
            motion(a, t, t + 16 + 700, android.view.MotionEvent.ACTION_UP, x, hy - Ui.dpf(44));
            settle();
            assertEquals("caught low and let go: down", 0f, sheetK(a), 0.001f);
            assertEquals(0, panel(a));
            assertTrue("the sheet's list hidden", !sheet.isShown());
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            LocalMusic.queue.clear(); LocalMusic.original.clear();
            c.pause().stop().destroy();
        }
    }

    /** The lyrics view's message field (what it says when it has no lines: loading, none, off). */
    static Field lyricsMessage(MainActivity a) throws Exception {
        Field f = field(a.np, "lyrics").getClass().getDeclaredField("message");
        f.setAccessible(true);
        return f;
    }
    /**
     * Round 2 review (visual): after a song change to a longer "playing from" name, the strip shows the whole name (laid
     * out at its new width), not the old width with the end cut off. Phone (Fold6 cover screen) and the 707dp side panel.
     */
    @Test public void playingFromNameFollowsASongChange() throws Exception {
        for (String[] size : new String[][]{{FOLDED, "folded"}, {"w707dp-h700dp-420dpi", "side707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            try {
                Player.playingSourceTitle = null; Player.playingSourceUri = null;
                Player.Track t1 = spotifyTrack("s1", "Short", "Abc", "spotify:album:abc");
                seedArt(t1);
                playTrack(t1, 0);
                a.onMini();
                idle(1000);
                relayout(a);
                TextView name = (TextView) field(a.np, "fromName");
                assertEquals(n + ": the first name", "Abc", name.getText().toString());
                for (String album : new String[]{"Gone Album", "Abc De"}) {
                    Player.Track t2 = spotifyTrack("s2" + album.length(), "Other", album, "spotify:album:x" + album.length());
                    seedArt(t2);
                    playTrack(t2, 0);
                    idle(400);
                    drawFrame(a);
                    assertEquals(n + ": the new name", album, name.getText().toString());
                    float want = name.getPaint().measureText(album);
                    assertTrue(n + ": laid out at its new width (" + name.getWidth() + " for " + want + ")", name.getWidth() >= want - 1f);
                    assertEquals(n + ": measured and laid out alike", name.getMeasuredWidth(), name.getWidth());
                    assertEquals(n + ": not ellipsized, it fits", 0, name.getLayout().getEllipsisCount(0));
                }
                if (n.equals("folded")) shot(a, "round2_fix_strip_name");
            } finally {
                Player.playingSourceTitle = null; Player.playingSourceUri = null;
                seedArt(LocalMusic.songs.get(0));
                c.pause().stop().destroy();
            }
        }
    }
    /**
     * Round 2 review (style): a row of choice cards shares one height, also when a label takes two lines ("Raised,
     * volume" in English on the Fold6 cover screen); the outline is drawn at that height. Three languages.
     */
    @Test public void choiceCardsShareOneHeight() throws Exception {
        for (String lang : new String[]{"en", "ko", "ja"}) {
            ActivityController<MainActivity> c = launch((lang.equals("en") ? "" : lang + "-") + FOLDED);
            MainActivity a = c.get();
            try {
                Page page = playbackSettings(a);
                Widgets.Group g = playerScreenGroup(a, page);
                // (the controls position row, whose "Raised, volume" took two lines, is gone (user 2026-12-01): the rows left)
                TextView seekT = findText(g.card, a.getString(R.string.np_seek_bar)), reflT = findText(g.card, a.getString(R.string.reflection));
                scrollTo(page, seekT);
                boolean twoLines = false;
                // (the reflection block is gone from Settings (user 2026-12-01: reflection always on, its sliders removed))
                for (ViewGroup cards : new ViewGroup[]{choiceCardsUnder(g, seekT), reflT == null ? null : choiceCardsUnder(g, reflT)}) {
                    if (cards == null) continue;
                    int h0 = cards.getChildAt(0).getHeight();
                    for (int i = 0; i < cards.getChildCount(); i++) {
                        Widgets.ChoiceCard card = (Widgets.ChoiceCard) cards.getChildAt(i);
                        if (card.label.getLineCount() > 1) twoLines = true;
                        assertEquals(lang + ": card " + i + " (" + card.label.getText() + ") as tall as the first", h0, card.getHeight());
                        assertEquals(lang + ": card " + i + " fills its row", cards.getHeight() - cards.getPaddingTop() - cards.getPaddingBottom(), card.getHeight());
                    }
                }
                if (lang.equals("en")) shot(a, "round2_fix_choice_cards_en");
            } finally {
                c.pause().stop().destroy();
            }
        }
    }
    /**
     * Round 2 review (visual): stage 3 shows the whole cover also with no reflection under it (Never, or Bottom reflection
     * 0): its lower part is drawn as with Always, not melted into the stage colour; under it is the stage colour.
     */
    @Test public void infoStageCoverStaysWholeWithoutReflection() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            bars(a);
            seedBitmap(LocalMusic.songs.get(0), bandedCover());
            playFirstSong(a);
            enterStage3(a);
            inlineInsteadOfStage3("infoStageCoverStaysWholeWithoutReflection", a);
            bars(a);
            npFrame(a).recycle();
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            int x = (int) (art.left + art.width() * 0.5f);
            // (the cover's grey middle 25% above its bottom, and its blue bottom band)
            int[] ys = {(int) (art.bottom - art.height() * 0.25f), (int) (art.bottom - art.height() * 0.12f), (int) art.bottom - Ui.dp(6)};
            android.graphics.Bitmap f = npFrame(a);
            int[] always = new int[ys.length];
            for (int i = 0; i < ys.length; i++) always[i] = f.getPixel(x, ys[i]);
            f.recycle();
            // (user 2026-12-02 "앨범 최대로 보여줘": the cover keeps the half's width and the card, exactly as wide, lies over
            // its foot where the window is short; since the fold-upright decision every split window is that short, so the
            // blue band is checked where it is not under the card and its shadow, else the card must be what covers it)
            View card = (View) field(a.np, "infoCard");
            android.graphics.RectF cb = card.isShown() ? boxOf(card) : new android.graphics.RectF();
            boolean underCard = ys[2] >= cb.top - Ui.dp(20) && x >= cb.left && x <= cb.right;
            if (underCard) assertTrue("the card lies over the cover's foot (" + cb + ", cover " + art + ")", cb.top < art.bottom && cb.top > art.centerY());
            else assertTrue("Always: the blue band (" + Integer.toHexString(always[2]) + ")", blueish(always[2]));
            // (user 2026-12-01, "반사 기본으로": the Never choice is gone, so its check of the cover drawn whole without a
            // mirror went with it)
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().remove("reflection").remove("refl_bottom").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }
    /** Top of the part of the lyrics view the lyrics are shown in, in the view's coordinates (0 before the fix). */
    static float lyricsViewportTop(MainActivity a) throws Exception {
        Object l = field(a.np, "lyrics");
        Field f = l.getClass().getDeclaredField("vpTop");
        f.setAccessible(true);
        return f.getFloat(l);
    }

    /**
     * Round 2 review (visual), user item H ("the lyrics fill the whole screen"): once the controls of the lyrics page have
     * faded, the lyrics are shown from just under the grabber (side panel: under the expand button) down to the bottom,
     * not only below where the title row was; a line is drawn in that top band. With the controls back the lyrics sit
     * between the title row and the progress bar again, and the title row's buttons take their taps.
     */
    @Test public void fullScreenLyricsReachTheTop() throws Exception {
        for (String[] size : new String[][]{{FOLDED, "folded"}, {"w707dp-h700dp-420dpi", "side707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            Player.Track t1 = LocalMusic.songs.get(0);
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                // (user 12-03 20:50 "그 구분을 없애지고": the lyrics page has one look now (lyricsPageHasOneLookWithTheSmallPlateau);
                // the two looks it had (the controls hidden after a while, a tap bringing them back) stay checked here,
                // with our own lines (Accompanist off), as they are kept behind the switch)
                NowPlaying.LYRICS_ONE_MODE = false;
                PlayerLyricsAcc.ON = false;
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                seedArt(t1);
                cacheLyrics(t1.id, manyLines(40));
                playTrack(t1, 26_000);
                a.onMini();
                idle(1000);
                bars(a);
                relayout(a);
                long t0 = now();
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(n + ": lyrics page", 1, panel(a));
                View lv = (View) field(a.np, "lyrics");
                android.graphics.RectF pr = (android.graphics.RectF) field(a.np, "panelRect");
                float top0 = topIn(lv, a.np) + lyricsViewportTop(a);
                assertEquals(n + ": with the controls the lyrics start under the title row", pr.top, top0, 1f);
                idleUntil(t0 + 6400);
                assertEquals(n + ": controls gone", 0f, chromeK(a), 0.001f);
                float top1 = topIn(lv, a.np) + lyricsViewportTop(a);
                // (user 2026-12-02 "스플릿뷰 가사모드 맨 위에 그거 없다": the header (title, artist, …) stays at the top, so
                // the lyrics keep starting under it while the rest of the controls are gone)
                assertEquals(n + ": the lyrics still start under the header (" + top1 + "; was " + top0 + ")", top0, top1, 1f);
                assertTrue(n + ": the header stays", shown(a, "title") && shown(a, "more"));
                // (cover screen: down to just above the transport that stays there, user 2026-12-01)
                View pv = (View) field(a.np, "play");
                // (and the split's side panel too, user 2026-12-02 "스플릿 뷰에서도 가사 전체화면 아래쪽 플레이어 추가")
                float foot = topIn(pv, a.np) + pv.getTranslationY() - Ui.dpf(NowPlaying.SING_ROW_DP);   // (the lyrics' buttons' row above the transport)
                assertTrue(n + ": still down to the bottom", topIn(lv, a.np) + lyricsViewportBottom(a) >= foot - Ui.dp(24));
                if (n.equals("folded")) shot(a, "round2_fix_lyrics_full_top");
                else shot(a, "round2_fix_lyrics_full_top_side_707");
                // the controls back: the lyrics under the title row again, and "…" takes a tap
                tapGrabber(a);
                assertEquals(n + ": back", 1f, chromeK(a), 0.001f);
                assertEquals(n + ": under the title row again", pr.top, topIn(lv, a.np) + lyricsViewportTop(a), 1f);
                // (user 2026-12-02, "가사 전체화면시 셔플 반복 플러스 남아있음": the lyrics page has no shuffle / repeat / +;
                // next on the transport row takes the tap)
                assertTrue(n + ": no shuffle, repeat or + on the lyrics page", !shown(a, "shuffleBtn") && !shown(a, "repeatBtn") && !shown(a, "plus"));
                View more = (View) field(a.np, "next");
                int[] taps = {0};
                more.setOnClickListener(v -> taps[0]++);
                android.graphics.RectF mb = drawnBox(more);
                int pl = playerLeft(a);
                tap(a.np, pl + mb.centerX(), mb.centerY());
                assertEquals(n + ": the transport's next takes its tap", 1, taps[0]);
            } finally {
                NowPlaying.LYRICS_ONE_MODE = true;
                PlayerLyricsAcc.ON = true;
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
                c.pause().stop().destroy();
            }
        }
    }
    /** Sets the Top reflection size and lays the open player out for it at once (what the slider does 150ms after it rests). */
    static void topReflection(MainActivity a, float x) throws Exception {
        MainActivity.prefs(a).edit().putFloat("refl_top", x).commit();
        java.lang.reflect.Method m = NowPlaying.class.getDeclaredMethod("reflectionSizesNow");
        m.setAccessible(true);
        m.invoke(a.np);
        idle(300);
        relayout(a);
    }

    /**
     * Round 2 review (visual), user items G and K, changed by the user 2026-12-01 (the sizes follow the room around the
     * cover, "상단 최소=상단바 두께"): on the Fold6 cover screen, an ordinary phone (393dp) and the 707dp side panel the
     * band over the cover is {@link NowPlaying#autoTopBand} of the spare height (a third of it, at most 3 status bars and
     * 60% of the cover, none without spare height); the cover keeps the width (cropped by 12% at most) or is a whole
     * square with gutters only when there is no band; where there is a band it shows the cover's top mirrored. The curve
     * itself: none at no spare, growing with it, a third of it, capped.
     */
    @Test public void topReflectionBandHasRoom() throws Exception {
        // (the fixed rule, user 2026-12-01 "그래 머": 1:2 phone and split, 1:1 cover screen and landscape, the split at
        // least 24dp above, nothing above under 48dp of free height)
        float third = NowPlaying.topShare(false), half = NowPlaying.topShare(true);
        assertEquals(0f, NowPlaying.autoTopBand(0f, third, 0f, 48f), 0.001f);
        assertEquals("under 48: all of it below", 0f, NowPlaying.autoTopBand(40f, third, 24f, 48f), 0.001f);
        assertEquals("1:2", 50f, NowPlaying.autoTopBand(150f, third, 0f, 48f), 0.01f);
        assertEquals("1:1", 75f, NowPlaying.autoTopBand(150f, half, 0f, 48f), 0.01f);
        assertEquals("the split: at least 24 above", 24f, NowPlaying.autoTopBand(60f, third, 24f, 48f), 0.01f);
        assertTrue("grows with the room", NowPlaying.autoTopBand(90f, third, 0f, 48f) > NowPlaying.autoTopBand(60f, third, 0f, 48f));
        // (user 2026-12-02, picked "Cider처럼 위로 (약 1:4)": every portrait phone, the Fold's cover screen too, 1:4 like Cider;
        // before, a bar phone 1:2 and a tall one towards 1:1)
        assertEquals("bar phone: 1:4", 0.2f, NowPlaying.phoneTopShare(150f, 1080f), 0.001f);
        assertEquals("tall phone: 1:4", 0.2f, NowPlaying.phoneTopShare(560f, 1080f), 0.001f);
        for (String[] size : new String[][]{{FOLDED, "folded"}, {"w393dp-h852dp-xxhdpi", "w393dp"}, {"w707dp-h700dp-420dpi", "side707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").commit();
                a.np.reflectionChanged();
                seedBitmap(LocalMusic.songs.get(0), bandedCover());
                playFirstSong(a);
                a.onMini();
                idle(1000);
                bars(a);
                relayout(a);
                assertTrue(n + ": the new layout", (boolean) field(a.np, "fullBleed"));
                int s = Ui.statusInset, W = ((View) field(a.np, "content")).getWidth();
                float band = (float) field(a.np, "topBandH");
                android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig");
                boolean gutters = (boolean) field(a.np, "gutters");
                String w = n + " (band " + band + ", slot " + slot + ", gutters " + gutters + ")";
                assertEquals(w + ": the cover under the band", s + band, slot.top, 0.5f);
                // (the fixed rule, user 2026-12-01: a share of the free height, never more than half of it)
                assertTrue(w + ": the band a share of the free height", band <= slot.height() * 0.6f + 0.5f);
                if (gutters) {
                    assertEquals(w + ": a whole square", slot.width(), slot.height(), 0.5f);
                    assertEquals(w + ": gutters only without a band", 0f, band, 0.5f);
                } else {
                    assertTrue(w + ": the whole width", slot.left == 0 && slot.right == W);
                    assertTrue(w + ": cropped by 12% at most", slot.height() >= W * 0.88f - 1f);
                }
                if (band >= Ui.dp(6)) {
                    android.graphics.Bitmap f = npFrame(a);
                    int pl = playerLeft(a);
                    int near = f.getPixel(pl + W / 2, (int) slot.top - Ui.dp(3));
                    f.recycle();
                    assertTrue(w + ": the cover's red top mirrored up next to it (" + Integer.toHexString(near) + ")", reddish(near));
                }
                if (!n.equals("folded")) shot(a, "reflection_auto_band_" + n);
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().remove("reflection").commit();
                seedArt(LocalMusic.songs.get(0));
                c.pause().stop().destroy();
            }
        }
    }
    /**
     * Round 2 review: a drag that starts beside the side panel is the page's from its first event to its last; the
     * player takes none of it (here the moves are still sent to the player after it refused the touch, as this test's
     * helper does), whatever the touch before it left behind (a swipe back from the lyrics page).
     */
    @Test public void dragBesideTheSidePanelStaysThePages() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.onMini(); idle(1000);
            assertTrue("side panel", a.np.isSide() && (boolean) field(a.np, "fullBleed"));
            int pl = playerLeft(a), panelW = ((View) field(a.np, "content")).getWidth();
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            float cy = art.centerY();
            // (U1 4.4: a swipe on the cover changes the song; one there and back leaves the swipe's state behind)
            org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider(ds -> new org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(200_000, 0));
            queueThreeSongs(a);
            drag(a, pl + panelW * 0.8f, cy, pl + panelW * 0.2f, cy, 160);
            assertEquals("swipe in the panel: the next song", 2, LocalMusic.index);
            idle(3200);
            drag(a, pl + panelW * 0.2f, cy, pl + panelW * 0.8f, cy, 160);
            assertEquals("swipe back: the song before", 1, LocalMusic.index);
            idle(3200);
            // a long drag beside the panel: while it moves, the player's page does not follow it
            long t = now();
            float x0 = pl - Ui.dp(20);
            motion(a, t, t, android.view.MotionEvent.ACTION_DOWN, x0, cy);
            for (int i = 1; i <= 12; i++) {
                motion(a, t, t + i * 16, android.view.MotionEvent.ACTION_MOVE, x0 - (x0 - Ui.dp(10)) * i / 12f, cy);
                assertTrue("move " + i + ": the player does not take it", !(boolean) field(a.np, "paging"));
                assertEquals("move " + i + ": the player's page stays", 0f, mode(a), 0.001f);
            }
            motion(a, t, t + 13 * 16, android.view.MotionEvent.ACTION_UP, Ui.dp(10), cy);
            idle(900);
            assertEquals("a drag beside the panel does not turn the player's page", 0, panel(a));
            assertTrue("the player is still open", a.np.isOpen() && a.np.isSide());
        } finally {
            c.pause().stop().destroy();
        }
    }
    /** The largest step between two neighbouring rows of column {@code x} of {@code f}, from {@code y0} to {@code y1} (summed over R, G, B). */
    static int columnStep(android.graphics.Bitmap f, int x, int y0, int y1) {
        int worst = 0;
        for (int y = Math.max(1, y0); y <= Math.min(f.getHeight() - 1, y1); y++) {
            int a = f.getPixel(x, y - 1), b = f.getPixel(x, y);
            int d = Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
            worst = Math.max(worst, d);
        }
        return worst;
    }

    /**
     * Round 2 review (visual), item L: where the cover is a whole square with blurred gutters beside it (the Tab S10+
     * side panel at 1280x800, a 16:10 cover screen), the status-bar wash runs into the gutters' backdrop with no line
     * across the width: the rows around the cover's top edge change smoothly in the gutters.
     */
    @Test public void washMeetsTheGuttersWithoutASeam() throws Exception {
        for (String[] size : new String[][]{{"w412dp-h659dp-xhdpi", "w412dp"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                MainActivity.prefs(a).edit().putString("reflection", "always").commit();
                a.np.reflectionChanged();
                seedBitmap(LocalMusic.songs.get(0), bandedCover());
                playFirstSong(a);
                a.onMini();
                idle(1000);
                bars(a);
                relayout(a);
                // (user 2026-12-02, "앨범이 좌우 꽉 차야" / "미러를 쪽 남기지 않아도 될거같은데": there are no gutters any more;
                // the cover spans the width, and the wash runs into the cover's top with no line beside it)
                assertTrue(n + ": no gutters, the cover spans the width", (boolean) field(a.np, "fullBleed") && !(boolean) field(a.np, "gutters"));
                android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                android.graphics.Bitmap f = npFrame(a);
                int pl = playerLeft(a), W = ((View) field(a.np, "content")).getWidth();
                int y0 = Ui.statusInset / 2, y1 = (int) art.top + Ui.dp(24);
                // (in the left gutter, and in the right one next to the cover: clear of the side panel's expand button)
                int[] xs = {(int) ((pl + art.left) / 2f), (int) art.right + Ui.dp(8)};   // (art: the player's coordinates)
                assertTrue(n + ": the cover spans the width (" + art + ")", art.left <= 1f && art.right >= W - 1f);
                xs = new int[0];
                for (int x : xs) {
                    int step = columnStep(f, x, y0, y1), at = -1;
                    for (int y = y0 + 1; y <= y1 && at < 0; y++) if (columnStep(f, x, y, y) == step) at = y;
                    assertTrue(n + ": the gutter at x=" + x + " runs from the wash on down with no line (largest row step " + step + " at row " + at + " of "
                            + y0 + ".." + y1 + ", cover top " + art.top + ": " + Integer.toHexString(f.getPixel(x, Math.max(0, at - 1))) + " -> "
                            + Integer.toHexString(f.getPixel(x, Math.max(0, at))) + ")", step <= 8);
                }
                f.recycle();
                shot(a, "round2_fix_gutter_wash_" + n);
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().remove("reflection").commit();
                seedArt(LocalMusic.songs.get(0));
                c.pause().stop().destroy();
            }
        }
    }
    /**
     * Round 2 review (perf/visual), item L: on a song change the gutters' blurred backdrop cross-fades with the cover and
     * its mirror instead of jumping to the new song's colours in one frame (16:10 cover screen, gutters).
     */
    @Test public void gutterBackdropCrossFadesOnASongChange() throws Exception {
        // (user 2026-12-02, "공간이 정말 없을땐 상단바까지 앨범아트 표시": the short w412dp-h659dp screen now draws its
        // cover under the status bar, so there is no wash there to measure; a tall phone keeps the status bar's wash)
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            seedBitmap(LocalMusic.songs.get(0), solid(480, 480, 0xFFDC2626));
            playFirstSong(a);
            a.np.open();
            idle(1000);
            bars(a);
            relayout(a);
            // (user 2026-12-02: no gutters any more, the cover spans the width; the blurred backdrop is measured in the
            // status bar's wash above the cover instead)
            assertTrue("no gutters", !(boolean) field(a.np, "gutters"));
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            int gx = (int) art.centerX(), gy = Math.max(1, Ui.statusInset / 2);
            android.graphics.Bitmap f = npFrame(a);
            int pa = f.getPixel(gx, gy);
            f.recycle();
            // the next song's cover comes in: half way through the swap
            Field ab = NowPlaying.class.getDeclaredField("artBmp"), sw = NowPlaying.class.getDeclaredField("swap");
            Field pb0 = NowPlaying.class.getDeclaredField("prevBmp");
            ab.setAccessible(true); sw.setAccessible(true); pb0.setAccessible(true);
            // (as a song change does now: the cover before stays as prevBmp while the swap runs, the blurred backdrop
            // cross-fading from it, user 2026-12-01 mirror directive)
            pb0.set(a.np, ab.get(a.np));
            ab.set(a.np, solid(480, 480, 0xFF1D4ED8));
            sw.setFloat(a.np, 0.5f);
            f = npFrame(a);
            int pm = f.getPixel(gx, gy);
            f.recycle();
            sw.setFloat(a.np, 1f);
            f = npFrame(a);
            int pb = f.getPixel(gx, gy);
            f.recycle();
            assertTrue("the two songs' gutters differ (" + Integer.toHexString(pa) + ", " + Integer.toHexString(pb) + ")", !near(pa, pb, 60));
            assertTrue("half way: not the new song's gutter yet (" + Integer.toHexString(pm) + " vs " + Integer.toHexString(pb) + ")", !near(pm, pb, 30));
            for (int sh = 0; sh <= 16; sh += 8) {
                int va = (pa >> sh) & 255, vb = (pb >> sh) & 255, vm = (pm >> sh) & 255;
                assertTrue("half way: between the two (" + Integer.toHexString(pa) + " / " + Integer.toHexString(pm) + " / " + Integer.toHexString(pb) + ")",
                        vm >= Math.min(va, vb) - 8 && vm <= Math.max(va, vb) + 8);
            }
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }
    /**
     * Round 2 review (visual), items D and L: in stage 3 on a window whose left half is wider than tall (1280x600dp) the
     * fill beside the cover starts as the cover's own right edge, row by row: no step and no vertical line where the
     * cover meets it, also at the cover's red / grey / blue boundaries.
     */
    @Test public void infoStageGapMeetsTheCoverWithoutASeam() throws Exception {
        // (user 2026-12-02, "가로 앨범 4:6": the cover's column is 40% of the window now, so 1280x600dp's (512dp) is no
        // longer wider than tall and has no gap; a wider window (1600x600dp, a 640dp column) still does)
        ActivityController<MainActivity> c = launch("w1600dp-h600dp-xhdpi");
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            bars(a);
            seedBitmap(LocalMusic.songs.get(0), bandedCover());
            playFirstSong(a);
            enterStage3(a);
            inlineInsteadOfStage3("infoStageGapMeetsTheCoverWithoutASeam", a);
            bars(a);
            npFrame(a).recycle();
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            android.graphics.RectF gap = (android.graphics.RectF) field(a.np, "stageGap");
            if (stageCard(a)) {
                // (user 2026-12-01: the cover above the card inside the half's margins: no gap beside it to carry the edge across)
                assertStageCard("1280x600", a);
                assertTrue("no gap beside the cover " + gap, gap.width() < 1f);
                shot(a, "round4_stage3_card_1280x600");
                return;
            }
            assertTrue("a gap beside the cover " + gap, gap.width() > Ui.dp(40));
            android.graphics.Bitmap f = npFrame(a);
            int xr = Math.round(art.right), worst = 0, at = -1;
            // (the card lies over the cover's lower part on its side, as wide as the cover (the fixed rule): its own edge is
            // not the seam, so the rows down to the card)
            float cardTop = (float) field(a.np, "cardY");
            int yEnd = (int) Math.min(art.bottom - Ui.dp(4), cardTop < art.bottom ? cardTop - Ui.dp(4) : art.bottom);
            assertTrue("rows beside the cover above the card", yEnd - art.top > Ui.dp(80));
            for (int y = (int) art.top + Ui.dp(4); y < yEnd; y++) {
                int p0 = f.getPixel(xr - 2, y), p1 = f.getPixel(xr + 1, y);
                int d = Math.abs(((p0 >> 16) & 255) - ((p1 >> 16) & 255)) + Math.abs(((p0 >> 8) & 255) - ((p1 >> 8) & 255)) + Math.abs((p0 & 255) - (p1 & 255));
                if (d > worst) { worst = d; at = y; }
            }
            StringBuilder around = new StringBuilder();
            for (int y = Math.max(0, at - 3); y <= at + 3 && y < f.getHeight(); y++) {
                around.append("\n row ").append(y).append(':');
                for (int x = xr - 4; x <= xr + 4; x++) around.append(' ').append(Integer.toHexString(f.getPixel(x, y)));
            }
            String w = "largest step across the cover's right edge " + worst + " at row " + at + " (" + Integer.toHexString(f.getPixel(xr - 2, Math.max(0, at)))
                    + " | " + Integer.toHexString(f.getPixel(xr + 1, Math.max(0, at))) + "); cover " + art + ", columns " + (xr - 4) + ".." + (xr + 4) + around;
            f.recycle();
            assertTrue(w, worst <= 24);
            shot(a, "round2_fix_stage3_gap_1280x600");
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }
    /**
     * Round 2 review (visual), item M: while the queue sheet rises the player morphs without anything left behind or drawn
     * across: the fading page dots never lie over prev / play / next, "…" rises with the transport row it belongs to,
     * and the output name rises with the times (never under the sheet's edge). From the cover page and from the lyrics
     * page, on the Fold6 cover screen and in the 707dp side panel, sampled along a slow drag.
     */
    @Test public void sheetMorphLeavesNothingBehind() throws Exception {
        for (String[] size : new String[][]{{FOLDED, "folded"}, {"w707dp-h700dp-420dpi", "side707"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                seedArt(LocalMusic.songs.get(0));
                if (LocalMusic.mp != null) { try { LocalMusic.mp.release(); } catch (Throwable ignored) {} LocalMusic.mp = null; }
                LocalMusic.queue.clear(); LocalMusic.queue.addAll(LocalMusic.songs); LocalMusic.index = 0;
                playFirstSong(a);
                a.onMini();
                idle(1000);
                bars(a);
                relayout(a);
                // (user 2026-12-02, Spotify's layout: the transport row's end button is shuffle now)
                View title = (View) field(a.np, "title"), more = (View) field(a.np, "shuffleBtn");
                View chip = (View) field(a.np, "chip");
                View[] tr = {(View) field(a.np, "prev"), (View) field(a.np, "play"), (View) field(a.np, "next")};
                float stripTop = (float) field(a.np, "stripTop"), travel = (float) field(a.np, "travel"), sheetTop = (float) field(a.np, "sheetTop");
                int pl = playerLeft(a);
                for (int page = 0; page <= 1; page++) {
                    String w = n + (page == 0 ? " cover page" : " lyrics page");
                    if (page == 1) { ((View) field(a.np, "lyricsBtn")).performClick(); idle(900); }
                    assertEquals(w, page, panel(a));
                    View playV = (View) field(a.np, "play");
                    float restGap = drawnBox(more).centerY() - drawnBox(playV).centerY();
                    float x = pl + Ui.dpf(100), y0 = stripTop + Ui.dpf(30);
                    long t = now();
                    motion(a, t, t, android.view.MotionEvent.ACTION_DOWN, x, y0);
                    float start = y0 - Ui.dpf(32);
                    motion(a, t, t + 16, android.view.MotionEvent.ACTION_MOVE, x, start);
                    for (int i = 1; i <= 24; i++) {
                        motion(a, t, t + 16 + i * 60, android.view.MotionEvent.ACTION_MOVE, x, start - travel * 0.6f * i / 24f);
                        float k = sheetK(a);
                        String at = w + " at " + String.format(java.util.Locale.ROOT, "%.2f", k);
                        if (page == 0) {
                            for (View v : new View[]{more}) {
                                if (v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.02f) continue;
                                float gap = drawnBox(v).centerY() - drawnBox(playV).centerY();
                                assertEquals(at + ": shuffle rises with the transport row it belongs to (U1 4.3)", restGap, gap, Ui.dpf(8));
                            }
                        }
                        if (chip.getVisibility() == View.VISIBLE && chip.getAlpha() > 0.02f) {
                            float edge = stripTop - travel * k;
                            android.graphics.RectF cb = drawnBox(chip);
                            assertTrue(at + ": the output name above the sheet's edge (" + cb.bottom + " vs " + edge + ")", cb.bottom <= edge);
                            for (View v : tr) assertTrue(at + ": the output name " + cb + " is not under the rising transport " + drawnBox(v),
                                    !android.graphics.RectF.intersects(cb, drawnBox(v)));
                        }
                        if (page == 0 && n.equals("folded") && Math.abs(k - 0.3f) < 0.02f) shot(a, "round2_fix_sheet_mid");
                    }
                    motion(a, t, t + 16 + 25 * 60 + 400, android.view.MotionEvent.ACTION_UP, x, start - travel * 0.6f);
                    settle();
                    assertEquals(w + ": open", 2, panel(a));
                    a.onBackPressed(); settle();
                    assertEquals(w + ": down again", page, panel(a));
                }
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                LocalMusic.queue.clear(); LocalMusic.original.clear();
                c.pause().stop().destroy();
            }
        }
    }
    /**
     * Round 2 review (states), item I: on a short 16:10 cover screen (412x659dp) the cover runs under the live lyric line;
     * turned over, the album's song list ends above the line (its scrolling area does not reach under it), so no row is
     * drawn under the line or loses its tap to it. The line still opens the lyrics.
     */
    @Test public void flippedAlbumEndsAboveTheLyricLine() throws Exception {
        ActivityController<MainActivity> c = launch("w412dp-h659dp-xhdpi");
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            Player.Track t1 = LocalMusic.songs.get(0);
            seedArt(t1);
            // (cached first: no lookup on the network)
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playFirstSong(a);
            a.np.open();
            idle(1000);
            bars(a);
            relayout(a);
            playTrack(t1, 6000);
            relayout(a);
            View line = (View) field(a.np, "nowLine");
            android.graphics.RectF slot = new android.graphics.RectF((android.graphics.RectF) field(a.np, "artBig"));
            assertTrue("the cover runs under the lyric line here (" + slot.bottom + " > " + line.getTop() + ")", slot.bottom > line.getTop());
            assertTrue("the line is shown", line.isShown());
            int pl = playerLeft(a), W = ((View) field(a.np, "content")).getWidth();
            longPress(a, pl + W / 2f, slot.centerY());
            idleUntil(now() + 800);
            assertEquals("turned over", 1f, flipK(a), 0.001f);
            View back = (View) albumBack(a);
            waitFor(() -> albumRows(a).size() > 5);
            View scroll = (View) backField(a, "scroll");
            int scrollBottom = back.getTop() + scroll.getBottom();
            // (the line's place: one line's tap area above its bottom; its view is taller, for three lines of text)
            float lineTop = (float) field(a.np, "nowLineTapTop");
            assertTrue("the album's list ends above the lyric line (" + scrollBottom + " vs " + lineTop + ")", scrollBottom <= lineTop);
            drawFrame(a);
            shot(a, "round2_fix_flip_short_cover");
            // the line keeps its own tap: the lyrics
            // (within the line's place: the view above it is the cover's)
            touch(a, pl + line.getLeft() + line.getWidth() / 2f, (lineTop + line.getBottom()) / 2f);
            idle(900);
            assertEquals("the lyric line opens the lyrics", 1, panel(a));
        } finally {
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }
    /**
     * Round 2 review (perf), item E: the tablet music bar's thin progress line moves with playback by itself (it is redrawn
     * on its own about once per pixel of progress while playing, without the dock and its glass being drawn again), and
     * stops ticking while paused.
     */
    @Test public void tabletMusicBarProgressMovesByItself() throws Exception {
        // (feedback 1: the unfolded Fold keeps the phone's bar; the tablet bar from a 960dp long side)
        ActivityController<MainActivity> c = launch("w1000dp-h800dp-420dpi");
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            Player.Track t = Player.track;
            assertNotNull("a song", t);
            t.duration = 200_000;
            Player.progress = 20_000;
            Player.stamp = android.os.SystemClock.elapsedRealtime();
            Player.playing = true;
            Player.notifyAll0();
            idle(800);
            View line = (View) dockField(a, "progressLine");
            assertSame("the progress line is the dock's own view", a.dock, line.getParent());
            windowFrame(a).recycle();
            Field tf = line.getClass().getDeclaredField("ticks");
            tf.setAccessible(true);
            int t0 = tf.getInt(line);
            long c0 = now();
            idleUntil(c0 + 3000);
            int t1 = tf.getInt(line);
            assertTrue("while playing it is redrawn by itself (" + t0 + " -> " + t1 + " in 3 s)", t1 - t0 >= 3);
            // (200 s over the line's width: about one redraw per pixel, not one per frame)
            assertTrue("not every frame (" + (t1 - t0) + " in 3 s)", t1 - t0 <= 3000 / 50);
            Player.playing = false;
            Player.notifyAll0();
            idle(300);
            int t2 = tf.getInt(line);
            idleUntil(now() + 3000);
            assertEquals("paused: no more redraws", t2, tf.getInt(line));
        } finally {
            Player.playing = false;
            c.pause().stop().destroy();
        }
    }
    /**
     * Round 2 review (perf), items G and L: the cover's mirrors and washes are built off the UI thread (no draw builds
     * them: a build took 25-90 ms inside a frame). On a song change the new cover waits for them (the old one stays fully
     * shown, the cross-fade has not started), they are built on the "siren-blur" thread, and then cover and mirrors
     * cross-fade together. Drawing meanwhile builds nothing.
     */
    @Test public void mirrorsAreBuiltOffTheUiThread() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        int st = Ui.statusInset, nav = Ui.navInset;
        boolean inline = NowPlaying.inlineBuilds;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            seedBitmap(LocalMusic.songs.get(0), bandedCover());
            playFirstSong(a);
            a.np.open();
            idle(1000);
            bars(a);
            relayout(a);
            Field af = NowPlaying.class.getDeclaredField("artBmp");
            af.setAccessible(true);
            android.graphics.Bitmap first = (android.graphics.Bitmap) af.get(a.np);
            assertSame("the first cover's mirror is there", first, field(a.np, "reflFor"));
            NowPlaying.inlineBuilds = false;
            // the next song's cover arrives
            Player.Track t2 = LocalMusic.songs.get(1);
            Player.track = t2;
            android.graphics.Bitmap next = solid(480, 480, 0xFF1D4ED8);
            java.lang.reflect.Method setArt = NowPlaying.class.getDeclaredMethod("setArt", android.graphics.Bitmap.class);
            setArt.setAccessible(true);
            int builds = (int) field(a.np, "reflBuilds"), washes = (int) field(a.np, "washBuilds");
            setArt.invoke(a.np, next);
            assertTrue("the change waits for the new mirrors", (boolean) field(a.np, "swapHeld"));
            assertEquals("the old cover still fully shown", 0f, (float) field(a.np, "swap"), 0.001f);
            for (int i = 0; i < 5; i++) npFrame(a).recycle();
            assertEquals("drawing built no mirror", builds, (int) field(a.np, "reflBuilds"));
            assertEquals("drawing built no wash", washes, (int) field(a.np, "washBuilds"));
            assertSame("the old mirror meanwhile", first, field(a.np, "reflFor"));
            // built on the blur thread, then put in place on the UI thread
            for (int i = 0; i < 300 && field(a.np, "reflFor") != next; i++) { Thread.sleep(10); Shadows.shadowOf(Looper.getMainLooper()).idle(); }
            assertSame("the new mirror", next, field(a.np, "reflFor"));
            // (user 12-03, "플래토 컬러 곡별 생성 맞아? 다 똑같은데": the plateau's glow takes each cover's own colours)
            idle(1000);
            java.lang.reflect.Method cp = NowPlaying.class.getDeclaredMethod("currentPalette");
            cp.setAccessible(true);
            assertArrayEquals("the glow's colours are the new cover's", Img.palette(next), (int[]) cp.invoke(a.np));
            // (the full-bleed player has no washes since its Cider-style redesign. Its background is MusicBackgroundEffect's
            // state for the cover (blur + glows + tint, 2026-12-02), made off the UI thread like the mirrors, at the
            // player's size, and the cross-fade waits for it: no plain blurred cover is made for it any more)
            npFrame(a).recycle();
            Object nm = ((java.util.Map<?, ?>) field(a.np, "imm")).get(next);
            assertNotNull("the new cover is kept", nm);
            BackgroundState fx = (BackgroundState) own(nm, "fx");
            assertNotNull("the new background", fx);
            assertNotNull("with its blurred cover", fx.getBlurredArtwork());
            assertEquals("made for the player's size", Math.round(((android.graphics.RectF) field(a.np, "rect")).width()), (int) own(nm, "fxW"));
            assertEquals("built on the blur thread", "siren-blur", field(a.np, "lastBuildThread"));
            assertEquals("once each", builds + 1, (int) field(a.np, "reflBuilds"));
            assertEquals("no wash: the background is the blurred cover", washes, (int) field(a.np, "washBuilds"));
            if ((boolean) field(a.np, "swapHeld")) {
                // (diagnosis: which of the waits holds it)
                java.lang.reflect.Method mr = NowPlaying.class.getDeclaredMethod("immMirrorsReady", android.graphics.Bitmap.class);
                mr.setAccessible(true);
                java.lang.reflect.Method fr = NowPlaying.class.getDeclaredMethod("fxReady", android.graphics.Bitmap.class);
                fr.setAccessible(true);
                android.graphics.RectF ab = (android.graphics.RectF) field(a.np, "artBig");
                java.util.Map<?, ?> strips = (java.util.Map<?, ?>) own(nm, "strips");
                fail("then the cross-fade starts (imm " + mr.invoke(a.np, next) + ", fx " + fr.invoke(a.np, next)
                        + ", artBig " + ab + ", strips " + strips.keySet() + ", pending " + field(a.np, "immPending") + ")");
            }
            idle(800);
            assertEquals("and ends", 1f, (float) field(a.np, "swap"), 0.001f);
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int under = f.getPixel((int) art.centerX(), (int) art.bottom + Ui.dp(24));
            f.recycle();
            assertTrue("the new cover's blue mirrored under it (" + Integer.toHexString(under) + ")", blueish(under));
        } finally {
            NowPlaying.inlineBuilds = inline;
            Ui.statusInset = st; Ui.navInset = nav;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }

    /**
     * A {@code px}-square checkered cover ({@code sq}px squares in {@code a} and {@code b}) shifted half a square to the
     * left, so its first column and its middle column are inside squares of the same colour in every row.
     */
    static android.graphics.Bitmap shiftedChecker(int px, int sq, int a, int b) {
        android.graphics.Bitmap bm = solid(px, px, a);
        android.graphics.Canvas c = new android.graphics.Canvas(bm);
        android.graphics.Paint p = paint(b);
        for (int y = 0; y < px; y += sq) for (int x = (y / sq + 1) % 2 * sq - sq / 2; x < px; x += 2 * sq) c.drawRect(Math.max(0, x), y, x + sq, y + sq, p);
        return bm;
    }

    /** Ink edges (neighbouring pixels differing by more than 45, summed over R, G, B) in the box of {@code f}. */
    static int textEdges(android.graphics.Bitmap f, int x0, int y0, int x1, int y1) {
        int edges = 0;
        for (int y = Math.max(0, y0); y < Math.min(f.getHeight(), y1); y++)
            for (int x = Math.max(0, x0); x < Math.min(f.getWidth() - 1, x1); x++) {
                int p0 = f.getPixel(x, y), p1 = f.getPixel(x + 1, y);
                int d = Math.abs(((p0 >> 16) & 255) - ((p1 >> 16) & 255)) + Math.abs(((p0 >> 8) & 255) - ((p1 >> 8) & 255)) + Math.abs((p0 & 255) - (p1 & 255));
                if (d > 45) edges++;
            }
        return edges;
    }

    /**
     * Round 2 review (tests), user items C, G and L in the tablet side panel, with a 32dp status bar: the 707dp window
     * (a 360dp panel, the cover across its width) and 1280x800dp (a 560dp panel, a whole square cover between gutters).
     * The panel has the phone's whole arrangement and G look at its width ({@link #assertBleedLayout}: the wash as tall
     * as the status bar, the top band, the cover under them, the title row, the wave, the round transport, the strip).
     * The status-bar area of the panel is a soft wash, not the sharp checkered cover; the top band over the cover (or,
     * beside a square between gutters, the gutters' backdrop) and the mirror under it are smooth (no steps over 6/255, no
     * blocks; a mirror made the old way, from a 32px copy, fails here), with soft seams at the cover's edges (no step over
     * 6/255 between two rows there); and with lyrics the live lyric line shows the line being sung, drawn, between the
     * cover and the title row inside the panel, and opens the lyrics.
     */
    @Test public void sidePanelHasTheTopStackSmoothMirrorsAndLyricLine() throws Exception {
        for (String[] size : new String[][]{{"w707dp-h700dp-420dpi", "side707"}, {"w1280dp-h800dp-xhdpi", "side1280"}}) {
            ActivityController<MainActivity> c = launch(size[0]);
            MainActivity a = c.get();
            String n = size[1];
            Player.Track t1 = LocalMusic.songs.get(0);
            int st = Ui.statusInset, nav = Ui.navInset;
            try {
                // (no lyrics at first: nothing drawn over the mirror where it is measured)
                MainActivity.prefs(a).edit().putString("reflection", "always").putBoolean("lyrics", false).commit();
                a.np.reflectionChanged();
                bars(a);
                // (32px squares: a mirror made the old way, a 32px copy scaled up, keeps them and shows its blocks here; 16px
                // squares average out to grey in so small a copy)
                seedBitmap(t1, shiftedChecker(640, 32, 0xFFF4F1EA, 0xFF14213D));
                playTrack(t1, 6000);
                a.onMini(); idle(1000);
                bars(a);
                relayout(a);
                if (n.equals("side1280")) {
                    // (user 2026-12-01, "3대7 플레이어 이상함 전체화면 스타일로": the tablet's 70% panel has the full window's
                    // layout inside it, not the phone's: its stage is checked by the full-window tests, here only that)
                    // (user 12-03 16:34: now the 폴드 울트라 split's one-column layout, see sidePanelUsesTheNewLayout)
                    assertTrue(n + ": the tablet's side panel with the fold's one-column layout (open " + a.np.isOpen() + ", side "
                            + a.np.isSide() + ", wide " + a.np.wide + ")", a.np.isOpen() && a.np.isSide() && !a.np.wide && (boolean) field(a.np, "fullBleed"));
                    continue;
                }
                assertTrue(n + ": the side panel with the new layout (open " + a.np.isOpen() + ", side " + a.np.isSide() + ", full-bleed "
                        + field(a.np, "fullBleed") + ", wide " + a.np.wide + ", tablet UI " + a.tabletUi() + ")",
                        a.np.isOpen() && a.np.isSide() && (boolean) field(a.np, "fullBleed"));
                int X0 = playerLeft(a), W = ((View) field(a.np, "content")).getWidth(), s = Ui.statusInset;
                assertTrue(n + ": the panel at the right " + X0 + " + " + W, X0 > 0 && X0 + W == a.np.getWidth());
                assertBleedLayout(n, a);
                android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
                float bandH = (float) field(a.np, "topBandH");
                boolean gutters = (boolean) field(a.np, "gutters");
                // (user 2026-12-02 "앨범이 좌우 꽉 차야하는데": the split's side panel never has a smaller cover between
                // gutters; it spans the panel, so its mirror and the plateau's width stay)
                assertTrue(n + ": the cover spans the side panel " + art, !gutters);
                assertTrue(n + ": the sharp cover starts under the status bar " + art, art.top >= s);
                android.graphics.Bitmap f = npFrame(a);
                // the panel's status-bar area: a soft wash, not the sharp checkered cover
                int[] wash = roughness(f, X0 + W / 4, s / 2 - 2, X0 + W * 3 / 4, s / 2 + 3);
                assertTrue(n + ": the status-bar area of the panel is a blurred wash (largest step " + wash[0] + ")", wash[0] <= 8);
                if (!gutters) {
                    // the band over the cover (left of the middle, above the sharp seam at the cover's top edge)
                    // (user 2026-12-01: the band follows the room left over (NowPlaying.autoTopBand), none without it)
                    assertTrue(n + ": the automatic band (" + bandH + ")", bandH >= 0f);
                    // (U1 4.2: sharp next to the cover, deep by the wash: the part towards the wash, as in reflectionIsSmooth)
                    int ty0 = s + Ui.dp(2), ty1 = ty0 + Math.round((art.top - ty0) * 0.4f);
                    if (ty1 - ty0 > Ui.dp(10)) {
                        int[] band = roughness(f, X0, ty0, X0 + W / 2 - Ui.dp(30), ty1);
                        assertTrue(n + ": top band: no visible steps (" + band[0] + "/255)", band[0] <= 6);
                        assertTrue(n + ": top band: no blocks (second difference " + band[1] + ")", band[1] <= 4);
                    }
                } else {
                    // (a whole square between gutters, which here leaves the band no room at the default 2x, coverFit): the
                    // gutters' blurred backdrop, from the top of the status bar down beside the cover
                    int[] gut = roughness(f, X0 + 2, 0, (int) art.left - 2, (int) art.bottom);
                    assertTrue(n + ": gutter: no visible steps (" + gut[0] + "/255)", gut[0] <= 6);
                    assertTrue(n + ": gutter: no blocks (second difference " + gut[1] + ")", gut[1] <= 4);
                }
                // the mirror under the cover, down to the page dots' row (U1 4.2, the user's pick 2026-11-30: sharp at the
                // cover's edge on purpose, looked at from three quarters of the way down, as in reflectionIsSmooth)
                int my1 = Math.round(dotsRow(a)) - Ui.dp(10 + 4), my0 = (int) Math.ceil(art.bottom) + Math.round((my1 - art.bottom) * 0.75f);
                // (with gutters: under the cover between its sides, which melt out over the backdrop; there two dithered
                // layers meet and the noise alone reaches second differences of 5/255, so the sides and gutters are held to
                // 6/255 both ways: blocks of a small picture scaled up kink by more)
                float fw = gutters ? art.width() * 0.14f : 0f;
                int mx0 = gutters ? (int) (art.left + fw) : X0, mx1 = gutters ? (int) (art.right - fw) : X0 + W;
                // (user 2026-12-02 "앨범 최대로 보여줘": in a short window (the 707x700 side panel) the whole cover reaches
                // down to the controls, so no mirror shows above them; then there is nothing to look at there)
                boolean mirrorShows = my1 - my0 >= Ui.dp(12);
                if (!mirrorShows) assertTrue(n + ": no mirror above the controls only where the cover reaches them (" + art + ", dots " + my1 + ")",
                        art.bottom >= my1 - Ui.dp(12) && art.height() >= art.width() - 2);
                int[] mirror = mirrorShows ? roughness(f, mx0, my0, mx1, my1) : new int[]{0, 0};
                assertTrue(n + ": mirror: no visible steps (largest neighbour step " + mirror[0] + "/255)", mirror[0] <= 6);
                assertTrue(n + ": mirror: no blocks (largest second difference " + mirror[1] + ")", mirror[1] <= 4);
                if (gutters && mirrorShows) {
                    for (int[] xs : new int[][]{{X0, mx0}, {mx1, X0 + W}}) {
                        int[] r = roughness(f, xs[0], my0, xs[1], my1);
                        assertTrue(n + ": the mirror's sides and the gutters at " + xs[0] + ".." + xs[1] + ": smooth (" + java.util.Arrays.toString(r) + ")", r[0] <= 6 && r[1] <= 6);
                    }
                }
                // soft seams where the cover meets its mirrors (finding 16): no hard step in the rows by its edges (with
                // gutters between the mirror's sides, as above: by the cover's corners the mirror has melted out and its
                // bottom edge is the square's outline, like its sides beside the gutters)
                int sx0 = gutters ? mx0 : (int) Math.ceil(art.left) + 2, sx1 = gutters ? mx1 : (int) art.right - 2;
                int[] seam = seamStep(f, sx0, sx1, Math.round(art.bottom));
                // (user 2026-12-02, "가사를 펼쳤을때의 배경을 플래토에 적용": the plateau is the lyrics' background, not glass
                // showing the mirror through; where it lies over the cover's bottom edge there is no seam to see)
                View pc = (View) field(a.np, "infoCard");
                android.graphics.RectF pcb = pc.isShown() && pc.getAlpha() > 0.5f ? boxOf(pc) : null;
                boolean underCard = pcb != null && NowPlaying.PLATEAU_LYRICS_BG && pcb.top <= art.bottom + 2 && pcb.bottom >= art.bottom - 2;
                assertTrue(n + ": most of the edge looked at (" + seam[3] + " columns)", underCard || seam[3] > (sx1 - sx0) / 9);
                assertTrue(n + ": no hard seam where the cover meets its mirror (a step of " + seam[0] + "/255 at x=" + seam[1] + ", rows " + seam[2] + "-" + (seam[2] + 1) + ")", underCard || seam[0] <= 6);
                if (bandH > 0f) {
                    int[] top = seamStep(f, sx0, sx1, Math.round(art.top));
                    assertTrue(n + ": most of the top edge looked at (" + top[3] + " columns)", top[3] > (sx1 - sx0) / 9);
                    assertTrue(n + ": no hard seam where the cover meets the top band (a step of " + top[0] + "/255 at x=" + top[1] + ", rows " + top[2] + "-" + (top[2] + 1) + ")", top[0] <= 6);
                }
                f.recycle();
                shot(a, "round2_fix_side_panel_stack_" + n);

                // with lyrics: the live lyric line
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
                cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
                Lyrics.settingsChanged(); idle(600);
                assertEquals(n + ": the line sung now", "Second line of the song", nowLineText(a));
                View line = (View) field(a.np, "nowLine"), title = (View) field(a.np, "title");
                android.graphics.RectF slot = (android.graphics.RectF) field(a.np, "artBig"), lb = boxOf(line);
                assertTrue(n + ": the line inside the panel " + lb, lb.left >= 0 && lb.right <= W);
                // (U1 10.3: the view is three lines tall over the cover; its place is one line's tap area above its bottom)
                float lineTop = (float) field(a.np, "nowLineTapTop");
                // (user 2026-12-02 "앨범 최대로 보여줘": in a short window the cover runs down under the line and the card; the
                // line is then over its lower half)
                assertTrue(n + ": the line under the cover, or over its lower half " + lb + " from " + lineTop + " " + slot,
                        lineTop >= slot.bottom - 1f || lineTop >= slot.centerY());
                assertTrue(n + ": the line over the title row " + lb, lb.bottom <= title.getTop());
                android.graphics.Bitmap g = npFrame(a);
                int ink = textEdges(g, X0 + (int) lb.left, (int) lb.top, X0 + (int) lb.right, (int) lb.bottom);
                g.recycle();
                assertTrue(n + ": the line is drawn (" + ink + " text edges)", ink > 40);
                shot(a, "round2_fix_side_panel_line_" + n);
                line.performClick(); idle(900);
                assertEquals(n + ": tapping the line opens the lyrics", 1, panel(a));
                assertEquals(n + ": no line on the lyrics page", null, nowLineText(a));
                ((View) field(a.np, "lyricsBtn")).performClick(); idle(900);
                assertEquals(n + ": back on the cover page", 0, panel(a));
                assertEquals(n + ": the line again", "Second line of the song", nowLineText(a));
                assertTrue(n + ": still the side panel", a.np.isOpen() && a.np.isSide());
            } finally {
                Ui.statusInset = st; Ui.navInset = nav;
                MainActivity.prefs(a).edit().remove("reflection").putBoolean("lyrics", false).commit();
                seedArt(t1);
                c.pause().stop().destroy();
            }
        }
    }

    // ---------------------------------------------------------------- U1 (docs/UI_DIRECTIVE_U1.md)

    /**
     * U1 3.5: right after a song starts the waves over the few played pixels are no taller than half of them (no thin
     * spike above the thumb). Drawn at 0.3%, 1% and 2% played with the waves full on and off: above half the played
     * length over the line, the two frames are the same.
     */
    @Test public void waveHasNoSpikeAtTheStart() throws Exception {
        assertEquals(0f, NowPlaying.Seek.waveAmp(30f, 0f), 0f);
        assertEquals(2f, NowPlaying.Seek.waveAmp(30f, 4f), 0f);
        assertEquals(30f, NowPlaying.Seek.waveAmp(30f, 200f), 0f);
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            Player.playing = true;
            int W = Ui.dp(321), H = Ui.dp(40);
            for (float frac : new float[]{0.003f, 0.01f, 0.02f}) {
                android.graphics.Bitmap[] frames = new android.graphics.Bitmap[2];
                for (int on = 0; on <= 1; on++) {
                    NowPlaying.Seek seek = new NowPlaying.Seek(a);
                    seek.frac = frac;
                    // (player Compose phase 1: the bar is drawn in Compose, which draws only in a window: the bar is put
                    // in one, and the waves' clock held so the strength set here stays as set)
                    a.root.addView(seek, new android.widget.FrameLayout.LayoutParams(W, H));
                    PlayerSeek.testMs = 50_000L;
                    seek.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
                    seek.layout(0, 0, W, H);
                    Field wk = NowPlaying.Seek.class.getDeclaredField("waveK");
                    wk.setAccessible(true);
                    wk.setFloat(seek, on);
                    Field wl = NowPlaying.Seek.class.getDeclaredField("waveLast");
                    wl.setAccessible(true);
                    wl.setLong(seek, PlayerSeek.testMs);
                    seek.invalidate();
                    idle(50);
                    wk.setFloat(seek, on);
                    android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
                    seek.draw(new android.graphics.Canvas(b));
                    a.root.removeView(seek);
                    frames[on] = b;
                }
                float pad = Ui.dpf(10), len = (W - pad * 2) * frac, line = H - Ui.dpf(7);
                int limit = (int) Math.floor(line - len / 2f) - 1;
                int diff = 0;
                for (int y = 0; y < limit; y++)
                    for (int x = 0; x < W; x++) if (frames[0].getPixel(x, y) != frames[1].getPixel(x, y)) diff++;
                assertEquals(String.format(java.util.Locale.ROOT, "%.1f%% played (%.1fpx): no wave above half of it", frac * 100, len), 0, diff);
                for (android.graphics.Bitmap b : frames) b.recycle();
            }
        } finally {
            PlayerSeek.testMs = -1L;
            Player.playing = false;
            c.pause().stop().destroy();
        }
    }

    /**
     * (user 2026-12-02, "좋아요 누르니까 이러네"): with Spotify's request limit used up, a like through + is not taken back
     * with "문제가 생겼어요": it stays, is kept to send later, and a second tap (unlike) replaces the waiting one.
     */
    @Test public void likeWaitsForTheRequestLimit() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        long cool = Spotify.cooldownUntil;
        try {
            Player.Track t = playSpotifySong(a, "Limit Song");
            Player.liked = false;
            Player.LIKED_CACHE.remove(t.id);
            Spotify.cooldownUntil = System.currentTimeMillis() + 3_600_000L;
            Player.toggleLike(); idle(200);
            assertTrue("the like stays", Player.liked);
            assertEquals("kept to send later", Boolean.TRUE, Player.pendingLike(t.id));
            Player.toggleLike(); idle(200);
            assertTrue("unliked", !Player.liked);
            assertEquals("the unlike waits instead", Boolean.FALSE, Player.pendingLike(t.id));
            Player.checkLiked(); idle(100);
            assertTrue("the waiting value counts", !Player.liked);
        } finally {
            Spotify.cooldownUntil = cool;
            if (Spotify.prefs != null) Spotify.prefs.edit().remove("pending_likes").commit();
            c.pause().stop().destroy();
        }
    }

    /**
     * (user 2026-12-02, "그거 어디서 받는데"): Settings > Storage shows the person-cover model's state, with a download and
     * a delete; with no model it says so, and a delete with none there leaves it so.
     */
    @Test public void storageShowsThePersonCoverModel() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            CoverFill.modelFile(a).delete();
            a.push(new Settings.StoragePage(a)); idle(800);
            View root = a.getWindow().getDecorView();
            assertNotNull("the group", findText(root, a.getString(R.string.cover_model_group)));
            assertNotNull("not downloaded", findText(root, a.getString(R.string.cover_model_none)));
            assertNotNull("a download", findText(root, a.getString(R.string.cover_model_download)));
            TextView del = findText(root, a.getString(R.string.cover_model_delete));
            assertNotNull("a delete", del);
            shot(a, "u1_storage_cover_model");
            // a model there: its size
            java.io.File f = CoverFill.modelFile(a);
            f.getParentFile().mkdirs();
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(new byte[3 * 1048576]); }
            assertEquals(a.getString(R.string.cover_model_ready, "3 MB"), Settings.StoragePage.modelState(a));
            CoverFill.deleteModel(a); idle(100);
            assertTrue("deleted", !CoverFill.hasModel(a));
            assertEquals(a.getString(R.string.cover_model_none), Settings.StoragePage.modelState(a));

            // (user 2026-12-02, "거기에 생성된 확장 인물커버 관리 넣고 재생성도 되게"): the fills made so far, each to make
            // again or to turn back to the mirrors
            java.io.File dir = CoverFill.dir(a);
            for (String n : new String[]{"-17-0-384.png", "42-32-128.png"}) {
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, n))) {
                    solid(CoverFill.SIZE, CoverFill.SIZE + 128, 0xFF336699).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
                }
            }
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, "-17.label"))) { o.write("Album · Artist".getBytes("UTF-8")); }
            assertEquals("two covers", 2, CoverFill.entries(a).size());
            assertEquals(a.getString(R.string.cover_fills_count, 2, Settings.StoragePage.mb(CoverFill.entries(a).get(0).bytes + CoverFill.entries(a).get(1).bytes)),
                    Settings.StoragePage.fillsSummary(a));
            Settings.CoverFillPage fp = new Settings.CoverFillPage(a);
            a.push(fp); idle(800);
            root = a.getWindow().getDecorView();
            // (the list is drawn in Compose since 2026-12-03: its Texts)
            assertTrue("named after its song", ComposeText.shows(root, "Album · Artist"));
            assertTrue("an unnamed one", ComposeText.shows(root, a.getString(R.string.cover_fills_unnamed)));
            assertTrue("make all again", ComposeText.shows(root, a.getString(R.string.cover_fills_redo_all)));
            shot(a, "u1_storage_cover_fills");
            // (user 2026-12-02, "재생성 로직이 왜 다음에 보일때야, 그러면 걍 삭제잖아"): made again now, from the cover in
            // the old fill, which stays listed until the new one replaces it
            int before = CoverFill.getBuilds();
            final int[] madeNow = {-1};
            CoverFill.setTestFill((cv, t, b) -> solid(CoverFill.SIZE, t + CoverFill.SIZE + b, 0xFFAA3322));
            try {
                CoverFill.redo(a, 42, new CoverFill.Made() { @Override public void run() { madeNow[0] = made; } });
                assertTrue("making it again", CoverFill.isRedoing(42));
                assertEquals("still listed while it is made", 2, CoverFill.entries(a).size());
                for (int i = 0; i < 100 && madeNow[0] < 0; i++) { Thread.sleep(20); idle(20); }
            } finally { CoverFill.setTestFill(null); }
            assertEquals("made again at once", 1, madeNow[0]);
            assertEquals("one fill made", before + 1, CoverFill.getBuilds());
            assertTrue("done", !CoverFill.isRedoing(42));
            android.graphics.Bitmap redone = android.graphics.BitmapFactory.decodeFile(new java.io.File(dir, "42-32-128.png").getAbsolutePath());
            assertEquals("the new fill in its place", 0xFFAA3322, redone.getPixel(5, 5));
            assertEquals("its full height", 32 + CoverFill.SIZE + 128, redone.getHeight());
            // turned back to the mirrors: no fill, still listed (by its name), to extend again
            CoverFill.forget(a, -17, true);
            CoverFill.Entry e = null;
            for (CoverFill.Entry x : CoverFill.entries(a)) if (x.id == -17) e = x;
            assertNotNull("still listed", e);
            assertTrue("mirrored now, no fill", e.off && e.files.isEmpty() && "Album · Artist".equals(e.label));
            // made again: listed no longer as off
            CoverFill.forget(a, -17, false);
            for (CoverFill.Entry x : CoverFill.entries(a)) assertTrue("not off any more", x.id != -17);
            CoverFill.forget(a, null, false);
            assertEquals("all gone", 0, CoverFill.entries(a).size());
        } finally {
            CoverFill.forget(a, null, false);
            CoverFill.modelFile(a).delete();
            c.pause().stop().destroy();
        }
    }

    /**
     * (user 2026-12-02, "aac 256부분, 블투 코덱(예상) 띄우기. 공간 여유 있으니 해상도도"): after the song's quality the badge
     * names the earbuds' codec, a guess marked as one, with the link's bits / rate where they are read; never a bare
     * "Bluetooth" once a codec is guessed.
     */
    @Test public void qualityBadgeNamesTheBluetoothCodec() {
        AudioInfo.OutputSpec bt = new AudioInfo.OutputSpec();
        bt.bits = 0; bt.khz = 0f; bt.isBt = true; bt.external = true;
        AudioInfo.guessBluetoothCodec(bt, true, true);
        assertEquals("Galaxy Buds on a Galaxy phone: Samsung's codec", "SSC", bt.codec);
        assertTrue(bt.codecGuess);
        AudioInfo.OutputSpec other = new AudioInfo.OutputSpec();
        other.bits = 0; other.khz = 0f; other.isBt = true; other.external = true;
        AudioInfo.guessBluetoothCodec(other, true, false);
        assertEquals("other earbuds: AAC", "AAC", other.codec);
        AudioInfo.OutputSpec named = new AudioInfo.OutputSpec();
        named.isBt = true; named.codec = "LDAC"; named.bits = 24; named.khz = 96f;
        AudioInfo.guessBluetoothCodec(named, true, false);
        assertEquals("a codec the link named stays", "LDAC", named.codec);
        assertTrue(!named.codecGuess);

        SourceQuality.Q web = new SourceQuality.Q("AAC", 256, 0, 44.1f, "web");
        String[] song = SourceQuality.steps(web);
        assertEquals("the song's resolution too", "AAC 256kbps 44.1kHz", song[0]);
        String[] st = NowPlaying.withLink(song, true, bt, "(est.)");
        assertEquals("AAC 256kbps 44.1kHz · SSC (est.)", st[0]);
        assertEquals("AAC 256kbps 44.1kHz · SSC (est.)", st[1]);
        assertEquals("AAC 256kbps 44.1kHz", st[2]);
        String[] ld = NowPlaying.withLink(song, true, named, "(est.)");
        assertEquals("a named codec: no mark, with the link's bits / rate", "AAC 256kbps 44.1kHz · LDAC 24bit/96kHz", ld[0]);
        assertEquals("AAC 256kbps 44.1kHz · LDAC", ld[1]);
        String[] out = NowPlaying.withLink(NowPlaying.badgeSteps(bt, AudioInfo.TIER_NONE), false, bt, "(est.)");
        for (String x : out) assertTrue("no bare Bluetooth: " + x, x.startsWith("SSC") && x.contains("(est.)"));
        // (user 2026-12-02, "ssc라고만 쓰고 예상은 떼": the player passes no mark)
        assertEquals("no mark when none is given", "AAC 256kbps 44.1kHz · SSC", NowPlaying.withLink(song, true, bt, "")[1]);
        AudioInfo.OutputSpec phone = new AudioInfo.OutputSpec();
        assertArrayEquals("the phone's own output: unchanged", NowPlaying.badgeSteps(phone, AudioInfo.TIER_NONE),
                NowPlaying.withLink(NowPlaying.badgeSteps(phone, AudioInfo.TIER_NONE), false, phone, "(est.)"));
    }

    /** U1 3.3: the quality badge's steps, longest first; it shows the longest that fits, never an ellipsis. */
    @Test public void qualityBadgeShortensInSteps() throws Exception {
        AudioInfo.OutputSpec spec = new AudioInfo.OutputSpec();
        spec.deviceName = "USB DAC"; spec.codec = "SSC-UHQ"; spec.bits = 24; spec.khz = 96f; spec.external = true;
        String[] st = NowPlaying.badgeSteps(spec, AudioInfo.TIER_MASTER);
        assertEquals("MASTER · SSC-UHQ 24bit/96kHz", st[0]);
        assertEquals("MASTER · 24bit/96kHz", st[1]);
        assertEquals("MASTER", st[2]);
        // (feedback 1: with Bit-Perfect Assist off the output's bits / rate still show; no badge only when they are unknown)
        assertEquals("plain output: its bits / rate", "16bit/48kHz", NowPlaying.badgeSteps(new AudioInfo.OutputSpec(), AudioInfo.TIER_NONE)[0]);
        AudioInfo.OutputSpec unknown = new AudioInfo.OutputSpec();
        unknown.bits = 0; unknown.khz = 0f;
        assertEquals("no badge", "", NowPlaying.badgeSteps(unknown, AudioInfo.TIER_NONE)[0]);
        // (user 2026-12-02 "음질표기 자꾸 실종됨": earbuds that report neither codec nor bits / rate keep a badge naming the
        // output's kind)
        AudioInfo.OutputSpec bt = new AudioInfo.OutputSpec();
        bt.bits = 0; bt.khz = 0f; bt.isBt = true; bt.external = true;
        assertEquals("Bluetooth with nothing reported", "Bluetooth", NowPlaying.badgeSteps(bt, AudioInfo.TIER_NONE)[0]);
        // (user 2026-12-01: NPU assist on an ordinary output keeps its bits / rate beside the grade)
        String[] npu = NowPlaying.badgeSteps(new AudioInfo.OutputSpec(), AudioInfo.TIER_GOLD);
        assertEquals("HI-RES · NPU · 16bit/48kHz", npu[0]);
        assertEquals("HI-RES · 16bit/48kHz", npu[1]);
        assertEquals("HI-RES", npu[2]);
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            View badge = (View) field(a.np, "audioBadge");
            java.lang.reflect.Method up = badge.getClass().getDeclaredMethod("update", String[].class, int.class);
            up.setAccessible(true);
            up.invoke(badge, st, AudioInfo.TIER_MASTER);
            Field tf = badge.getClass().getDeclaredField("text");
            tf.setAccessible(true);
            int[] widths = {Ui.dp(400), Ui.dp(140), Ui.dp(70)};
            for (int i = 0; i < 3; i++) {
                badge.measure(View.MeasureSpec.makeMeasureSpec(widths[i], View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(Ui.dp(22), View.MeasureSpec.EXACTLY));
                assertEquals("room " + widths[i] + "px: step " + i, st[i], tf.get(badge));
                assertTrue("fits", badge.getMeasuredWidth() <= widths[i]);
            }
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * U1 3.4: the lyric line on the phone cover page is 22sp and wraps to three lines growing upward from just above
     * the title (then smaller type, then an ellipsis); a break shows a note; a tap above the drawn text is the cover's.
     * A song with no lyrics has no line and no "Lyrics" entry in "…"; wide windows keep the line hidden here (6.4).
     */
    @Test public void lyricLineGrowsUpAndClosesTheDoorsWithoutLyrics() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        Player.Track t1 = LocalMusic.songs.get(0), t2 = LocalMusic.songs.get(1), t3 = LocalMusic.songs.get(2);
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            seedArt(t1);
            Lyrics.Result r = new Lyrics.Result();
            r.synced = true;
            r.lines.add(new Lyrics.Line(2000L, "Short line"));
            r.lines.add(new Lyrics.Line(6000L, ""));
            r.lines.add(new Lyrics.Line(9000L, "A very long sung line that keeps going on and on across the screen so that it has to wrap "
                    + "onto a second and then a third line of the preview, and then some more words still"));
            cacheLyrics(t1.id, r);
            noLyrics(t3.id);
            playTrack(t1, 1000);
            a.np.open(); idle(1000);
            View line = (View) field(a.np, "nowLine"), title = (View) field(a.np, "title");
            assertEquals("before the first line: a note", "♪", own(line, "hint"));
            assertTrue("the note shown", shown(a, "nowLine"));
            playTrack(t1, 3000); idle(400);
            assertEquals("Short line", nowLineText(a));
            android.text.StaticLayout cur = (android.text.StaticLayout) own(line, "cur");
            // (user 2026-12-02, "그러면 가사 미리보기 크기도 조금 조절": left-aligned and a step smaller, 20sp)
            // (user 2026-12-02, "조금 키워주지?": 22sp again, left-aligned)
            assertEquals("22sp", Ui.sp(22), cur.getPaint().getTextSize(), 0.5f);
            assertEquals("left-aligned", android.text.Layout.Alignment.ALIGN_NORMAL, cur.getAlignment());
            assertTrue("just above the title", line.getBottom() <= title.getTop() && title.getTop() - line.getBottom() <= Ui.dp(48));
            playTrack(t1, 7000); idle(400);
            assertEquals("a break: a note", "♪", own(line, "hint"));
            playTrack(t1, 10_000); idle(400);
            cur = (android.text.StaticLayout) own(line, "cur");
            assertTrue("three lines at most (" + cur.getLineCount() + ")", cur.getLineCount() <= 3);
            assertTrue("wrapped, not cut to one line", cur.getLineCount() >= 2);
            shot(a, "u1_now_line_long");
            // a tap above the drawn text is not the line's
            float th = cur.getHeight();
            long t = now();
            android.view.MotionEvent dn = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, Ui.dp(40), line.getHeight() - th - Ui.dp(20), 0);
            assertTrue("above the text: not taken", !line.onTouchEvent(dn));
            dn.recycle();
            // no lyrics
            playTrack(t3, 1000); idle(600);
            assertTrue("no lyrics: nothing shown", !shown(a, "nowLine"));
            assertTrue("no lyrics: known", a.np.lyricsMissing());
            ((View) field(a.np, "more")).performClick(); idle(600);
            assertNotNull("the menu is open", findText(a.getWindow().getDecorView(), a.getString(R.string.up_next)));
            assertEquals("no Lyrics entry", null, findText(a.getWindow().getDecorView(), a.getString(R.string.set_lyrics)));
            GlassMenu.dismissAny(a.root); idle(500);
            a.np.close(); idle(800);
        } finally {
            MainActivity.prefs(a).edit().putBoolean("lyrics", false).commit();
            c.pause().stop().destroy();
        }
    }

    // ------------------------------------------------------------ mirror directive 2026-12-01 (13)
    private static void switchSong(MainActivity a, Player.Track t) {
        Player.track = t;
        Player.notifyAll0();
        for (Runnable r : new java.util.ArrayList<>(Player.trackListeners)) r.run();
    }

    /** Red's share of red + blue at {@code (x, y)} of {@code f}: magenta covers ~0.6, blue ones ~0.13. */
    private static float redness(android.graphics.Bitmap f, int x, int y) {
        int p = f.getPixel(x, y);
        float r = (p >> 16) & 0xFF, b = p & 0xFF;
        return r / Math.max(1f, r + b);
    }

    /**
     * Mirror directive 13: first play, next and previous song, a fast run of changes, a late cover, no artwork and a seek.
     * The cover, its reflection right under it and the blurred background beside the controls are always the same song's
     * (also half way through the cross-fade: the reflection is as far through it as the cover above it), the last song
     * asked for is the one that stays, a song without artwork shows the default picture, and a seek builds nothing.
     */
    @Test public void immersiveCoverMirrorAndBackgroundChangeTogether() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            Player.Track s0 = LocalMusic.songs.get(0), s1 = LocalMusic.songs.get(1), s2 = LocalMusic.songs.get(2);
            seedBitmap(s0, solid(640, 640, 0xFFE0208F));
            seedBitmap(s1, solid(640, 640, 0xFF2050E0));
            seedBitmap(s2, solid(640, 640, 0xFFE02040));
            playFirstSong(a);
            a.np.open(); idle(1000);
            npFrame(a).recycle();
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int W = a.np.getWidth(), H = a.np.getHeight();
            int x = W / 2, yc = Math.round(art.bottom) - Ui.dp(8), ym = (int) Math.ceil(art.bottom) + Ui.dp(3);
            // (the reflection runs to the bottom, darkening: its colour is clearest a quarter of the way down)
            int xb = Ui.dp(3), yb = Math.round(art.bottom + (H - art.bottom) * 0.25f);

            android.graphics.Bitmap f = npFrame(a);
            assertTrue("first play: magenta cover", redness(f, x, yc) > 0.5f);
            assertTrue("first play: magenta reflection (" + redness(f, x, ym) + ")", redness(f, x, ym) > 0.5f);
            assertTrue("first play: magenta background (" + redness(f, xb, yb) + ")", redness(f, xb, yb) > 0.5f);
            int yd = a.np.getHeight() - Ui.dp(4);
            assertTrue("the reflection darkens towards the bottom", bright(f.getPixel(xb, yd)) < bright(f.getPixel(x, ym)));
            f.recycle();
            int builds = a.np.immBuilds;
            for (int i = 0; i < 30; i++) npFrame(a).recycle();
            assertEquals("nothing is built per frame", builds, a.np.immBuilds);

            // next song: half way through the change the reflection is as far through it as the cover
            switchSong(a, s1);
            idle(a.np.swapMs / 2);
            f = npFrame(a);
            float rc = redness(f, x, yc), rm = redness(f, x, ym);
            f.recycle();
            assertTrue("half way: cover " + rc + ", reflection " + rm, Math.abs(rc - rm) < 0.15f);
            idle(1000);
            f = npFrame(a);
            assertTrue("next: blue cover", redness(f, x, yc) < 0.25f);
            assertTrue("next: blue reflection (" + redness(f, x, ym) + ")", redness(f, x, ym) < 0.25f);
            assertTrue("next: blue background (" + redness(f, xb, yb) + ")", redness(f, xb, yb) < 0.25f);
            f.recycle();

            // previous song
            switchSong(a, s0);
            idle(1000);
            f = npFrame(a);
            assertTrue("previous: magenta cover, reflection and background", redness(f, x, yc) > 0.5f && redness(f, x, ym) > 0.5f
                    && redness(f, xb, yb) > 0.5f);
            f.recycle();

            // a fast run of changes ends on the last one asked for
            switchSong(a, s2); idle(40);
            switchSong(a, s0); idle(40);
            switchSong(a, s1);
            idle(1500);
            f = npFrame(a);
            assertTrue("fast changes: the last song's cover, reflection and background", redness(f, x, yc) < 0.25f
                    && redness(f, x, ym) < 0.25f && redness(f, xb, yb) < 0.25f);
            f.recycle();
            assertTrue("fast changes: no older cover kept fading", field(a.np, "prevBmp") == null);

            // a cover that is not loaded yet: the screen stays as it was (the old song's cover, reflection and background)
            Player.Track late = new Player.Track();
            late.id = "late"; late.name = "Late"; late.artist = "Artist"; late.art = "content://siren-test/late"; late.duration = 200000;
            switchSong(a, late);
            idle(1000);
            f = npFrame(a);
            assertTrue("late cover: the previous screen stays", redness(f, x, yc) < 0.25f && redness(f, x, ym) < 0.25f);
            f.recycle();

            // no artwork: the default picture, with its own reflection and background
            Player.Track none = new Player.Track();
            none.id = "none"; none.name = "No art"; none.artist = "Artist"; none.duration = 200000;
            switchSong(a, none);
            idle(1000);
            assertTrue("no artwork: the default picture", field(a.np, "artBmp") == NowPlaying.noArt());
            f = npFrame(a);
            int pc = f.getPixel(x, yc);
            assertTrue("no artwork: grey, no colour of the song before (" + Integer.toHexString(pc) + ")",
                    Math.abs(((pc >> 16) & 0xFF) - (pc & 0xFF)) < 24);
            f.recycle();

            // a seek redraws, builds nothing
            switchSong(a, s1); idle(1000);
            builds = a.np.immBuilds;
            Player.progress = 60000;
            Player.stamp = android.os.SystemClock.elapsedRealtime();
            Player.notifyAll0();
            idle(300);
            for (int i = 0; i < 10; i++) npFrame(a).recycle();
            assertEquals("a seek builds nothing", builds, a.np.immBuilds);
            shot(a, "mirror_directive_phone");
        } finally {
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }

    /**
     * Jank thread 2026-12-01 (frame report: 130-320 ms draws on the Fold): the full-bleed player's mirrors for a new cover
     * are built on the blur thread, not in a draw; the song change waits for them, then cover and mirror cross-fade
     * together, the new cover's colour under it.
     */
    @Test public void immersiveMirrorsAreBuiltOffTheUiThread() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        boolean inline = NowPlaying.inlineBuilds;
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            seedBitmap(LocalMusic.songs.get(0), solid(640, 640, 0xFFE0208F));
            playFirstSong(a);
            a.np.open();
            idle(1000);
            npFrame(a).recycle();
            NowPlaying.inlineBuilds = false;
            Player.track = LocalMusic.songs.get(1);
            android.graphics.Bitmap next = solid(480, 480, 0xFF1D4ED8);
            java.lang.reflect.Method setArt = NowPlaying.class.getDeclaredMethod("setArt", android.graphics.Bitmap.class);
            setArt.setAccessible(true);
            int builds = a.np.immBuilds;
            setArt.invoke(a.np, next);
            assertTrue("the change waits for the new mirrors", (boolean) field(a.np, "swapHeld"));
            for (int i = 0; i < 5; i++) npFrame(a).recycle();
            assertEquals("drawing built no mirror", builds, a.np.immBuilds);
            for (int i = 0; i < 300 && (boolean) field(a.np, "swapHeld"); i++) { Thread.sleep(10); Shadows.shadowOf(Looper.getMainLooper()).idle(); }
            assertTrue("built", a.np.immBuilds > builds);
            assertEquals("built on the blur thread", "siren-blur", field(a.np, "lastBuildThread"));
            idle(1000);
            assertEquals("the cross-fade ends", 1f, (float) field(a.np, "swap"), 0.001f);
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int under = f.getPixel((int) art.centerX(), (int) Math.ceil(art.bottom) + Ui.dp(3));
            f.recycle();
            assertTrue("the new cover's blue mirrored under it (" + Integer.toHexString(under) + ")", blueish(under));
        } finally {
            NowPlaying.inlineBuilds = inline;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }

    /**
     * User 12-03 19:11 (two recordings, "올릴때 탐색창 전환 애니메이션 그지 ... 버벅이네"): dragging the music bar up opens
     * the split with the finger, and the pages are not laid out again while it moves (no narrowing per move, no black
     * strip beside the header); let go past the middle, it opens and the pages narrow once.
     */
    @Test public void dragOpenLeavesThePagesStillUntilLetGo() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            resize(c, "+w1400dp-h876dp");
            idle(600);
            assertTrue("a split window", a.splitWindow());
            Field ph = MainActivity.class.getDeclaredField("pageHost");
            ph.setAccessible(true);
            View pages = (View) ph.get(a), header = a.header;
            int w0 = pages.getWidth(), hw0 = header.getWidth();
            assertTrue("the drag starts", a.onMiniDragStart());
            int layouts0 = layoutsOf(pages);
            float span = a.np.openDragSpan();
            for (int i = 1; i <= 10; i++) { a.onMiniDrag(span * i / 20f); idle(16); }
            assertEquals("half way open with the finger", 0.5f, (float) field(a.np, "openP"), 0.01f);
            assertEquals("the pages keep their width while it moves", w0, pages.getWidth());
            assertEquals("the header keeps its width (no black strip)", hw0, header.getWidth());
            assertEquals("the pages not laid out again while it moves", layouts0, layoutsOf(pages));
            // (it rises whole with the finger, as in Cider's split: half its travel up, nothing grown or faded)
            shot(a, "split_rise_half");
            android.graphics.RectF r = (android.graphics.RectF) field(a.np, "rect");
            assertEquals("the panel half way up its travel", span / 2f, r.top, Ui.dpf(2));
            assertEquals("whole: as wide as it will be", a.np.sidePanelW(a.np.getWidth()), r.width(), Ui.dpf(2));
            assertEquals("looks open all the way", 1f, a.np.lookP(), 0f);
            a.onMiniDragEnd(span * 0.5f, 0f);
            idle(1500);
            assertTrue("open as the split", a.np.isOpen() && a.np.isSide());
            assertTrue("the pages narrowed once it was let go", a.playerInsetPx() > 0 && pages.getWidth() < w0);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * Phase 4 (the directive's spring, 0.82 / 450): let go mid-flick, the rising panel goes on at the finger's pace (the
     * spring starts at the flick's speed), arrives within its time, and passes its place by at most a hair.
     */
    @Test public void letGoSpringCarriesTheFlick() {
        float from = 0.5f, to = 1f, v = 5f;   // (openP per second)
        android.animation.TimeInterpolator in = NowPlaying.springTo(from, to, v);
        float f1 = 0.004f, t1 = f1 * NowPlaying.SPRING_MS / 1000f;
        float speed = in.getInterpolation(f1) * (to - from) / t1;
        assertEquals("it starts at the finger's speed", v, speed, v * 0.15f);
        float max = 0f;
        for (int i = 0; i <= 100; i++) max = Math.max(max, in.getInterpolation(i / 100f));
        assertTrue("it passes its place by at most a hair (" + max + ")", max < 1.03f);
        assertEquals("at rest at the end", 1f, in.getInterpolation(1f), 0f);
        assertEquals("nearly there well before the end", 1f, in.getInterpolation(0.75f), 0.02f);
        // (still: from rest it starts slowly, no jump)
        assertTrue("from rest, no jump", NowPlaying.springTo(0f, 1f, 0f).getInterpolation(0.01f) < 0.01f);
    }

    /**
     * User 12-03 19:52 (a recording, "확장시킬때 끝에 가져다 놨을때 마지막에 다시 리프레시? 또잉"): the split's handle dragged
     * out to the window's edge, the panel is the whole window already; going full screen from there changes nothing on
     * screen: no frame without the plateau, no cover growing and settling back.
     */
    @Test public void expandFromTheEdgeChangesNothingOnScreen() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            resize(c, UNFOLDED_SIZE);
            idle(600);
            a.onMini(); idle(1000);
            assertTrue("the split", a.np.isOpen() && a.np.isSide());
            int W = ((View) a.np.getParent()).getWidth();
            a.np.setLivePanel(W);
            idle(300);
            android.graphics.Bitmap f0 = npFrame(a);
            // (the cover's place is worked out as it is drawn)
            android.graphics.RectF art0 = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            a.np.expand();
            for (int i = 0; i < 12; i++) {
                idle(50);
                npFrame(a).recycle();
                android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
                assertTrue("frame " + i + ": the cover stays where it was (" + art0 + " -> " + art + ")",
                        Math.abs(art.left - art0.left) <= 2 && Math.abs(art.top - art0.top) <= 2
                                && Math.abs(art.width() - art0.width()) <= 2 && Math.abs(art.height() - art0.height()) <= 2);
                assertEquals("frame " + i + ": full screen at once", 1f, (float) field(a.np, "fullK"), 0.001f);
            }
            android.graphics.Bitmap f1 = npFrame(a);
            int off = 0, n = 0;
            for (int y = f0.getHeight() / 2; y < f0.getHeight(); y += 16)
                for (int x = 8; x < f0.getWidth(); x += 16) {
                    n++;
                    if (!near(f0.getPixel(x, y), f1.getPixel(x, y), 24)) off++;
                }
            f0.recycle(); f1.recycle();
            assertTrue("the lower half (plateau, strip) looks as it did: " + off + " of " + n + " points differ", off <= n / 20);
            assertFalse("full screen", a.np.isSide());
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * User 12-03 19:53 (a recording, "끌어가는 화면에 아무것도 안뜨고 앨범커버, 플래토가 아무것도 없는것에사 나타남"): the split
     * dragged wider with the lyrics open shows the full screen right of the boundary, the cover's column coming out from
     * under the lyrics, which stay as they are; let go at the edge, the full screen is what was there.
     */
    @Test public void draggingTheSplitWiderWithLyricsShowsTheCoverComingOut() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            Player.Track t1 = LocalMusic.songs.get(0);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playFirstSong(a);
            resize(c, UNFOLDED_SIZE);
            idle(600);
            a.onMini(); idle(1000);
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            sp.invoke(a.np, 1); idle(1200);
            assertTrue("the split with the lyrics", a.np.isOpen() && a.np.isSide());
            int W = ((View) a.np.getParent()).getWidth();
            int p0 = a.np.sidePanelW(W);
            a.np.setLivePanel(p0 + Ui.dp(120));
            idle(300);
            assertTrue("still the split for the rest of the app", a.np.isSide());
            assertTrue("the full screen shown right of the boundary", (boolean) field(a.np, "revealing"));
            npFrame(a).recycle();
            android.graphics.RectF art = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            assertTrue("the cover is laid out in the full screen's left column " + art, art.width() > Ui.dp(100) && art.right <= W / 2f + Ui.dp(2));
            assertTrue("part of it shows past the boundary " + art, art.right > W - p0 - Ui.dp(120) + Ui.dp(20));
            shot(a, "split_widen_lyrics_reveal");
            a.np.setLivePanel(W);
            idle(200);
            npFrame(a).recycle();
            android.graphics.RectF art1 = new android.graphics.RectF((android.graphics.RectF) field(a.np, "art"));
            a.np.expand();
            idle(1500);
            assertFalse("full screen", a.np.isSide());
            npFrame(a).recycle();
            android.graphics.RectF art2 = (android.graphics.RectF) field(a.np, "art");
            assertEquals("the cover where it was at the edge " + art1 + " -> " + art2, art1.left, art2.left, 2f);
            assertEquals("the cover as big as it was at the edge", art1.width(), art2.width(), 2f);
            // (and back: dragged narrower than where it was taken, the side panel again)
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * User 12-03 20:29 (a recording, "sing, aa 버튼 순간이동. 플레이어 버튼이랑 재생중바도 순간이동"): the split with the lyrics
     * dragged a little wider: the play button is still about where the side panel had it, not at once in the full
     * screen's place; dragged all the way, it is in the full screen's place.
     */
    @Test public void draggingTheSplitWiderMovesTheControlsWithTheBoundary() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            Player.Track t1 = LocalMusic.songs.get(0);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song"));
            playFirstSong(a);
            resize(c, UNFOLDED_SIZE);
            idle(600);
            a.onMini(); idle(1000);
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            sp.invoke(a.np, 1); idle(1200);
            View play = (View) field(a.np, "play");
            int W = ((View) a.np.getParent()).getWidth();
            int p0 = a.np.sidePanelW(W);
            int[] l0 = new int[2];
            play.getLocationInWindow(l0);
            a.np.setLivePanel(p0 + Ui.dp(8));
            idle(300);
            assertTrue("the full screen shown right of the boundary", (boolean) field(a.np, "revealing"));
            int[] l1 = new int[2];
            play.getLocationInWindow(l1);
            float k = (Ui.dp(8)) / (float) (W - p0);
            assertTrue("a little wider: play about where it was " + l0[0] + "," + l0[1] + " -> " + l1[0] + "," + l1[1],
                    Math.abs(l1[0] - l0[0]) < Ui.dp(12) + k * W && Math.abs(l1[1] - l0[1]) < Ui.dp(12) + k * a.np.getHeight());
            a.np.setLivePanel(W);
            idle(300);
            assertEquals("all the way: no offset left", 0f, play.getTranslationX(), 1f);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * User 12-03 20:50-20:51 (one look for the lyrics page): no progress or strip, the small plateau with the controls only
     * at the foot, the way to the queue beside Aa at the top; and the same in the split's side panel. Pictures for the
     * user's preview ("예상 시안 표시").
     */
    @Test public void lyricsPageHasOneLookWithTheSmallPlateau() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            Player.Track t1 = LocalMusic.songs.get(0);
            cacheLyrics(t1.id, lyricsOf(true, "First line of the song", "Second line of the song", "Third line of the song",
                    "Fourth line of the song", "Fifth line of the song"));
            playFirstSong(a);
            a.onMini(); idle(1000);
            java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
            sp.setAccessible(true);
            sp.invoke(a.np, 1); idle(1500);
            View plate = (View) field(a.np, "miniPlate");
            View seek = (View) field(a.np, "seek");
            shot(a, "lyrics_one_phone");
            assertEquals("the small plateau shows", View.VISIBLE, plate.getVisibility());
            // (user 12-03 21:24: the small plateau is the plateau without its title rows: the progress bar (flat), the quality,
            // the five buttons)
            assertTrue("the progress bar on the small plateau", seek.getVisibility() == View.VISIBLE && seek.getAlpha() > 0.9f);
            for (String b : new String[]{"shuffleBtn", "prev", "play", "next", "repeatBtn"}) assertTrue(b + " on the small plateau", shown(a, b));
            View card = (View) field(a.np, "infoCard");
            assertTrue("the plateau's own surface", card.getVisibility() == View.VISIBLE && card.getAlpha() > 0.9f);
            assertEquals("as wide as the plateau", a.np.getWidth() - 2 * Ui.dpf(NowPlaying.PLATEAU_FLOAT_DP), card.getWidth(), Ui.dp(2));
            Object lv = field(a.np, "lyrics");
            npFrame(a);   // (the lyrics' buttons are placed as they are drawn)
            android.graphics.RectF q = (android.graphics.RectF) own(lv, "queueRect");
            assertFalse("the way to the queue beside Aa", q.isEmpty());
            // (user 12-03 21:02: Aa / Sing at the foot, just above the small plateau; ＋ beside ⋮ in the header)
            npFrame(a);
            android.graphics.RectF aa = (android.graphics.RectF) own((View) lv, "setRect");
            float aaBot = topIn((View) lv, a.np) + aa.bottom, plateTop = topIn(plate, a.np) + plate.getTranslationY();
            assertTrue("Aa just above the small plateau (" + aaBot + ", plateau from " + plateTop + ")", aaBot <= plateTop && aaBot >= plateTop - Ui.dp(24));
            View plus = (View) field(a.np, "plus"), more = (View) field(a.np, "more");
            float pcy = topIn(plus, a.np) + plus.getTranslationY() + plus.getHeight() / 2f, mcy = topIn(more, a.np) + more.getTranslationY() + more.getHeight() / 2f;
            float pr = plus.getLeft() + plus.getTranslationX() + plus.getWidth(), ml = more.getLeft() + more.getTranslationX();
            assertTrue("＋ shown", plus.getVisibility() == View.VISIBLE && plus.getAlpha() > 0.9f);
            assertEquals("＋ on ⋮'s line", mcy, pcy, Ui.dp(2));
            assertTrue("＋ just left of ⋮ (" + pr + " / " + ml + ")", pr <= ml + 1 && pr >= ml - Ui.dp(12));
            resize(c, UNFOLDED_SIZE);
            idle(1500);
            shot(a, "lyrics_one_split");
        } finally {
            c.pause().stop().destroy();
        }
    }

    private static final java.util.WeakHashMap<View, int[]> LAYOUTS = new java.util.WeakHashMap<>();

    /** How many times {@code v} has been laid out since it was first asked about (a listener counts them). */
    private static int layoutsOf(View v) {
        int[] n = LAYOUTS.get(v);
        if (n == null) {
            int[] m = {0};
            v.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) -> m[0]++);
            LAYOUTS.put(v, m);
            return 0;
        }
        return n[0];
    }

    /**
     * User 12-03 18:55 (a recording, items 1 and 2): after a song change the room under the new cover stayed the plain
     * background for 1 to 3 s until its mirror was built. With the blur thread held busy (a slow phone), the song changes
     * anyway after its wait, and the new cover's colour is already under it (a stand-in made at once); when the mirror is
     * built it takes over, the colour staying.
     */
    /**
     * User 12-03 20:25 (recordings on the phone, "미러! 로딩! 꼬라지"): the new song's title came at once and its cover, mirror
     * and background up to 2.5 s later, the new title over the old cover. The title waits for its cover and changes with
     * it; and the change does not wait for an extension the model is still making.
     */
    @Test public void titleChangesWithItsCover() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        boolean inline = NowPlaying.inlineBuilds;
        java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1);
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            seedBitmap(LocalMusic.songs.get(0), solid(640, 640, 0xFFE0208F));
            seedBitmap(LocalMusic.songs.get(1), solid(640, 640, 0xFF1D4ED8));
            playFirstSong(a);
            a.np.open();
            idle(1000);
            npFrame(a).recycle();
            TextView title = (TextView) field(a.np, "title");
            String first = LocalMusic.songs.get(0).name, second = LocalMusic.songs.get(1).name;
            assertEquals(first, title.getText().toString());
            NowPlaying.inlineBuilds = false;
            Field blurF = NowPlaying.class.getDeclaredField("BLUR");
            blurF.setAccessible(true);
            ((java.util.concurrent.ExecutorService) blurF.get(null)).execute(() -> { try { hold.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { } });
            Player.track = LocalMusic.songs.get(1);
            java.lang.reflect.Method onTrack = NowPlaying.class.getDeclaredMethod("onTrack");
            onTrack.setAccessible(true);
            onTrack.invoke(a.np);
            idle(300);
            assertTrue("the change waits for the new cover's mirror", (boolean) field(a.np, "swapHeld"));
            assertEquals("the title waits with its cover", first, title.getText().toString());
            idle((long) NowPlaying.SWAP_WAIT_MAX_MS + 800);
            assertEquals("the cover changed", 1f, (float) field(a.np, "swap"), 0.001f);
            assertEquals("the title changed with it", second, title.getText().toString());
            assertTrue("and it never waited past its longest wait", NowPlaying.SWAP_WAIT_MAX_MS <= 1000);
        } finally {
            hold.countDown();
            NowPlaying.inlineBuilds = inline;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            seedArt(LocalMusic.songs.get(1));
            c.pause().stop().destroy();
        }
    }

    @Test public void newCoverHasItsMirrorColourBeforeTheMirrorIsBuilt() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        boolean inline = NowPlaying.inlineBuilds;
        java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1);
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            seedBitmap(LocalMusic.songs.get(0), solid(640, 640, 0xFFE0208F));
            playFirstSong(a);
            a.np.open();
            idle(1000);
            npFrame(a).recycle();
            NowPlaying.inlineBuilds = false;
            Field blurF = NowPlaying.class.getDeclaredField("BLUR");
            blurF.setAccessible(true);
            ((java.util.concurrent.ExecutorService) blurF.get(null)).execute(() -> { try { hold.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { } });
            Player.track = LocalMusic.songs.get(1);
            android.graphics.Bitmap next = solid(480, 480, 0xFF1D4ED8);
            java.lang.reflect.Method setArt = NowPlaying.class.getDeclaredMethod("setArt", android.graphics.Bitmap.class);
            setArt.setAccessible(true);
            int quick = a.np.quickBuilds;
            setArt.invoke(a.np, next);
            idle((long) NowPlaying.SWAP_WAIT_MAX_MS + 1500);
            assertEquals("the change went on without its mirror", 1f, (float) field(a.np, "swap"), 0.001f);
            android.graphics.Bitmap f = npFrame(a);
            android.graphics.RectF art = (android.graphics.RectF) field(a.np, "art");
            int under = f.getPixel((int) art.centerX(), (int) Math.ceil(art.bottom) + Ui.dp(6));
            shot(a, "quick_mirror_before_build");
            f.recycle();
            assertTrue("a stand-in made", a.np.quickBuilds > quick);
            assertTrue("the new cover's blue under it before its mirror is built (" + Integer.toHexString(under) + ")", blueish(under));
            int builds = a.np.immBuilds;
            hold.countDown();
            for (int i = 0; i < 300 && a.np.immBuilds == builds; i++) {
                if (i % 20 == 0) npFrame(a).recycle();
                Thread.sleep(10);
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertTrue("the mirror built", a.np.immBuilds > builds);
            idle(600);
            f = npFrame(a);
            under = f.getPixel((int) art.centerX(), (int) Math.ceil(art.bottom) + Ui.dp(6));
            f.recycle();
            assertTrue("the mirror took over, still blue (" + Integer.toHexString(under) + ")", blueish(under));
        } finally {
            hold.countDown();
            NowPlaying.inlineBuilds = inline;
            MainActivity.prefs(a).edit().remove("reflection").commit();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-01 ("미러 반응속도", recording: after ⏭ the new cover stood without its mirror for a second or more): the
     * covers of the songs either side of the one playing get their full-bleed mirrors made ahead, so ⏭ / ⏮ finds them.
     */
    @Test public void neighboursGetTheirMirrorsAhead() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putString("reflection", "always").commit();
            a.np.reflectionChanged();
            android.graphics.Bitmap next = solid(480, 480, 0xFF1D4ED8), before = solid(480, 480, 0xFF15803D);
            seedBitmap(LocalMusic.songs.get(0), solid(640, 640, 0xFFE0208F));
            seedBitmap(LocalMusic.songs.get(1), next);
            seedBitmap(LocalMusic.songs.get(LocalMusic.songs.size() - 1), before);
            LocalMusic.queue.clear();
            LocalMusic.queue.addAll(LocalMusic.songs);
            LocalMusic.index = 0;
            playFirstSong(a);
            a.np.open();
            idle(1000);
            npFrame(a).recycle();
            java.lang.reflect.Method prefetch = NowPlaying.class.getDeclaredMethod("prefetchNeighbors");
            prefetch.setAccessible(true);
            prefetch.invoke(a.np);
            idle(500);
            java.lang.reflect.Method ready = NowPlaying.class.getDeclaredMethod("immMirrorsReady", android.graphics.Bitmap.class);
            ready.setAccessible(true);
            @SuppressWarnings("unchecked") java.util.Map<android.graphics.Bitmap, ?> imm = (java.util.Map<android.graphics.Bitmap, ?>) field(a.np, "imm");
            assertTrue("the next song's cover is kept", imm.containsKey(next));
            assertTrue("the song before's cover is kept", imm.containsKey(before));
            int builds = a.np.immBuilds;
            assertTrue("the next song's mirrors are there already", (boolean) ready.invoke(a.np, next));
            assertTrue("the song before's too", (boolean) ready.invoke(a.np, before));
            assertEquals("nothing left to build for them", builds, a.np.immBuilds);
            // (user 12-03 19:16, "미러 미리 만들어두는데 왜 자꾸 따로따로": the background is made ahead too, so a change
            // waits for nothing)
            java.lang.reflect.Method fx = NowPlaying.class.getDeclaredMethod("fxReady", android.graphics.Bitmap.class);
            fx.setAccessible(true);
            int asks = a.np.fxAsks;
            assertTrue("the next song's background is there already", (boolean) fx.invoke(a.np, next));
            assertTrue("the song before's too", (boolean) fx.invoke(a.np, before));
            assertEquals("nothing asked for them again", asks, a.np.fxAsks);
        } finally {
            MainActivity.prefs(a).edit().remove("reflection").commit();
            LocalMusic.queue.clear();
            seedArt(LocalMusic.songs.get(0));
            c.pause().stop().destroy();
        }
    }

    /**
     * Mirror directive 11: the rows in Settings with their defaults, and moving one reaches the player. (User 2026-12-01:
     * "Reflection height" is gone, the height follows the room under the cover: a value stored before is not read.)
     */
    @Test public void immersiveSettingsRows() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            assertEquals(1f, a.np.immReflA, 0.001f);
            assertEquals(1f, a.np.immReflH, 0.001f);
            assertEquals(40f, a.np.immBgBlur, 0.001f);
            assertEquals(350, a.np.swapMs);
            MainActivity.prefs(a).edit().putFloat("imm_refl_height", 0.5f).putFloat("imm_refl_alpha", 0.6f).putFloat("imm_bg_blur", 10f)
                    .putFloat("swap_ms", 600f).commit();
            a.np.reflectionSizeChanged();
            idle(400);
            // (user 2026-12-01: the sliders were tuning aids and are gone; a value stored before is not read)
            assertEquals("the old height setting is not read", 1f, a.np.immReflH, 0.001f);
            assertEquals("the old strength setting is not read", 1f, a.np.immReflA, 0.001f);
            assertEquals("the old blur setting is not read", 40f, a.np.immBgBlur, 0.001f);
            assertEquals("the old song change setting is not read", 350, a.np.swapMs);
        } finally {
            MainActivity.prefs(a).edit().remove("imm_refl_height").remove("imm_refl_alpha").remove("imm_bg_blur").remove("swap_ms").commit();
            c.pause().stop().destroy();
        }
    }

    // ------------------------------------------------------------ foldable directive 2026-12-01 (19)
    /**
     * Foldable directive 9, 10, 14 and 16: folding and unfolding with the player open morphs (the cover glides from its
     * old place, scaled into the new window, to its new one), keeps the same cover bitmap and song, and ends settled.
     */
    /**
     * User 12-03 12:25 (a recording turning the phone, "회전 애니메이션"): a turn of the device is laid out at once; no glide
     * from the old place scaled into the turned window, the controls not faded out.
     */
    @Test public void turningThePhoneLaysOutAtOnce() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            a.np.open(); idle(1200);
            npFrame(a).recycle();
            int morphs = a.np.morphs;
            resize(c, "+w905dp-h369dp");
            npFrame(a).recycle();
            idle(100);
            assertEquals("turned: no glide", morphs, a.np.morphs);
            npFrame(a).recycle();
            resize(c, FOLDED_SIZE);
            npFrame(a).recycle();
            idle(100);
            assertEquals("turned back: no glide", morphs, a.np.morphs);
            assertEquals("turned back: the controls are there", 1f, ((View) field(a.np, "content")).getAlpha(), 0.001f);
        } finally {
            c.pause().stop().destroy();
        }
    }

    @Test public void foldAndUnfoldMorphThePlayer() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            playFirstSong(a);
            a.np.open(); idle(1200);
            Object bmp = field(a.np, "artBmp");
            Player.Track t = Player.track;
            int morphs = a.np.morphs;
            npFrame(a).recycle();
            resize(c, UNFOLDED_SIZE);
            npFrame(a).recycle();
            idle(1200);
            assertTrue("unfold: morphed", a.np.morphs > morphs);
            assertEquals("unfold: settled", 1f, (float) field(a.np, "stageT"), 0.001f);
            assertEquals("unfold: controls shown again", 1f, ((View) field(a.np, "content")).getAlpha(), 0.001f);
            assertSame("unfold: the same cover bitmap", bmp, field(a.np, "artBmp"));
            morphs = a.np.morphs;
            npFrame(a).recycle();
            resize(c, FOLDED_SIZE);
            npFrame(a).recycle();
            idle(1200);
            assertTrue("fold: morphed", a.np.morphs > morphs);
            assertEquals("fold: settled", 1f, (float) field(a.np, "stageT"), 0.001f);
            assertSame("fold: the same cover bitmap", bmp, field(a.np, "artBmp"));
            assertSame("fold: the same song", t, Player.track);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * (user 2026-12-01 "추천곡 2페이지 이상 안넘어가짐") The made-for-you columns turn a page per swipe, page after page,
     * when each swipe starts on a song row (the row takes the touch down, the rail only hears of it once it scrolls).
     */
    @Test public void madeForYouPagesTurnPastTheSecond() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        try {
            MainActivity a = c.get();
            android.widget.LinearLayout parent = new android.widget.LinearLayout(a);
            parent.setOrientation(android.widget.LinearLayout.VERTICAL);
            parent.setBackgroundColor(0xFF000000);
            a.root.addView(parent, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            idle(100);
            java.util.List<Widgets.Item> songs = new java.util.ArrayList<>();
            for (int i = 0; i < 20; i++)
                songs.add(Widgets.Item.of(new org.json.JSONObject().put("type", "track").put("id", "t" + i).put("name", "Song " + i)));
            Widgets.trackColumns(parent, songs, i -> { });
            idle(300);
            // (the page dots under the title, then the columns)
            assertTrue(parent.getChildAt(0) instanceof Widgets.PageDots);
            android.widget.HorizontalScrollView hs = (android.widget.HorizontalScrollView) parent.getChildAt(1);
            int step = hs.getWidth();
            assertTrue(step > 0);
            for (int page = 1; page <= 4; page++) {
                int[] loc = new int[2];
                hs.getLocationInWindow(loc);
                float y = loc[1] + hs.getHeight() / 2f, x0 = loc[0] + step * 0.8f, x1 = loc[0] + step * 0.3f;
                long t = android.os.SystemClock.uptimeMillis();
                a.root.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x0, y, 0));
                for (int i = 1; i <= 10; i++) {
                    a.root.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + i * 16, android.view.MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 10f, y, 0));
                    idle(16);
                    hs.computeScroll();
                }
                a.root.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 200, android.view.MotionEvent.ACTION_UP, x1, y, 0));
                for (int f = 0; f < 80; f++) { idle(16); hs.computeScroll(); }
                assertEquals("after swipe " + page, page * step, hs.getScrollX());
            }
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** (user 2026-12-01 "탐색 앨범 크기 키우기(현재 5개 fit) 4개로 확대") Explore covers: four across a wide page, as before on a phone. */
    @Test public void exploreShelvesShowFourCoversOnAWidePage() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        try {
            assertEquals(Ui.dp(Pages.ExplorePage.SHELF_DP), Pages.ExplorePage.shelfPx(Ui.dp(369)));
            for (int pageDp : new int[]{707, 900, 1280}) {
                int s = Pages.ExplorePage.shelfPx(Ui.dp(pageDp)), gap = Ui.dp(Pages.ExplorePage.SHELF_GAP_DP + 4);
                int row = 4 * s + 3 * gap, between = Ui.dp(pageDp) - Ui.dp(Widgets.PAGE_MARGIN_DP * 2);
                assertTrue(pageDp + "dp: four covers fit between the margins", row <= between);
                assertTrue(pageDp + "dp: and fill the row", row > between - 4);
            }
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * The device shots of 12-03 (와이드 폴드 cover screen, upright): the song info in the sheet, opened after the queue,
     * stopped about 70px short of the right edge, its cards cut straight. Same steps as the shots: lyrics, the queue, then
     * the song info; every card reaches to the sheet's right margin and none is cut.
     */
    @Test public void sheetSongInfoReachesTheRightEdge() throws Exception {
        for (String q : new String[]{"w475dp-h751dp-420dpi", FOLDED}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                playFirstSong(a);
                a.np.open(); idle(1200);
                for (int p : new int[]{1, 2, NowPlaying.PANEL_INFO}) { a.np.ciPanel(p); idle(3500); }
                drawFrame(a);
                View si = (View) field(a.np, "songInfo");
                assertTrue(q + ": the song info shown", si.isShown());
                int W = a.getWindow().getDecorView().getWidth();
                int[] o = new int[2];
                si.getLocationInWindow(o);
                ViewGroup list = (ViewGroup) ((ViewGroup) si).getChildAt(0);
                StringBuilder cut = new StringBuilder();
                java.util.List<View> cards = new java.util.ArrayList<>();
                for (int i = 0; i < list.getChildCount(); i++) {
                    View slot = list.getChildAt(i);
                    if (slot instanceof android.widget.LinearLayout && ((ViewGroup) slot).getChildCount() > 0)
                        for (int k = 0; k < ((ViewGroup) slot).getChildCount(); k++) cards.add(((ViewGroup) slot).getChildAt(k));
                    else cards.add(slot);
                }
                for (int i = 0; i < cards.size(); i++) {
                    View card = cards.get(i);
                    if (card.getVisibility() != View.VISIBLE || card.getHeight() == 0) continue;
                    int[] co = new int[2];
                    card.getLocationInWindow(co);
                    int right = co[0] + card.getWidth();
                    if (right > o[0] + si.getWidth() + 1 || right < W - Ui.dp(32))
                        cut.append(" card ").append(i).append(" ").append(co[0]).append("..").append(right);
                }
                shot(a, "sheet_info_" + q.substring(0, q.indexOf('-', q.indexOf('-') + 1)));
                assertTrue(q + ": the cards reach the right margin inside the sheet (window " + W + ", info " + o[0] + ".."
                        + (o[0] + si.getWidth()) + ", list " + list.getWidth() + "):" + cut, cut.length() == 0);
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /**
     * (user 2026-12-02 "커버 위아래가 짧아서 탐색시 불편 ... 스크롤 내리면 하단바 접히고 재생바가 아래로", "전체 바형폰 적용")
     * on a bar phone and the Fold's cover, scrolling down folds the tabs into a search button at the bar's right end and
     * brings the music bar down beside it: one row; scrolling back up opens the bar again.
     */
    @Test public void phoneBarFoldsWhileScrolling() throws Exception {
        for (String q : new String[]{"w393dp-h852dp-xxhdpi", FOLDED, "w475dp-h751dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            Dock d = a.dock;
            try {
                playFirstSong(a);
                idle(600);
                drawFrame(a);
                float openTop = Math.min(d.pill.top, d.mini.top), barBottom = d.pill.bottom;
                assertTrue(q + ": music bar above the tabs when open", d.mini.bottom <= d.pill.top + 1f);
                Page p = a.currentPage();
                a.onPageScroll(p, Ui.dp(400), Ui.dp(40));
                idle(700);
                drawFrame(a);
                assertTrue(q + ": folded", d.isCollapsed());
                assertEquals(q + ": music bar down in the bar's row", barBottom, d.mini.bottom, 1f);
                assertEquals(q + ": the tabs a square button", d.pill.height(), d.pill.width(), 1f);
                assertTrue(q + ": the button right of the music bar", d.mini.right <= d.pill.left);
                // (user 2026-12-02 "왼쪽에 홈 탭 버튼도 남겨야 할듯") and the first tab, home, a square at the left end
                assertEquals(q + ": home button square", d.foldTab.height(), d.foldTab.width(), 1f);
                // (user 12-03 "좌우 버튼 작아지고 하단바는 길어져야할듯": the buttons are smaller than the music bar, centred
                // on its row)
                assertEquals(q + ": home button in the bar's row", d.mini.centerY(), d.foldTab.centerY(), 1f);
                assertEquals(q + ": search button in the bar's row", d.mini.centerY(), d.pill.centerY(), 1f);
                assertTrue(q + ": the buttons smaller than the music bar", d.foldTab.height() < d.mini.height() - Ui.dp(8));
                assertTrue(q + ": home button left of the music bar", d.foldTab.right <= d.mini.left);
                assertTrue(q + ": the bar takes one row: more of the page shows", Math.min(d.pill.top, d.mini.top) > openTop + Ui.dp(40));
                shot(a, "dock_folded_" + q.substring(0, q.indexOf('-', q.indexOf('-') + 1)));
                // the home button: home, and the bar opens
                a.onTab(1, false); idle(700);
                p = a.currentPage();
                a.onPageScroll(p, Ui.dp(400), Ui.dp(40)); idle(700); drawFrame(a);
                assertTrue(q + ": folded on explore", d.isCollapsed());
                tap(d, d.foldTab.centerX(), d.foldTab.centerY()); idle(900); drawFrame(a);
                assertEquals(q + ": the home button goes home", 0, d.selected);
                assertTrue(q + ": and opens the bar", !d.isCollapsed());
                p = a.currentPage();
                a.onPageScroll(p, Ui.dp(400), Ui.dp(40)); idle(700); drawFrame(a);
                a.onPageScroll(p, Ui.dp(380), -Ui.dp(20));
                idle(700);
                drawFrame(a);
                assertTrue(q + ": scrolling back up opens it", !d.isCollapsed());
                assertTrue(q + ": music bar above the tabs again", d.mini.bottom <= d.pill.top + 1f);
            } finally {
                c.pause().stop().destroy();
            }
        }
    }

    /** (user 2026-12-02 "장르 둘러보기 아트가 없네") each genre tile carries a tilted cover from the genre's song search. */
    @Test public void genreTilesHaveArt() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            assertEquals("the same search as Explore's genre row",
                    "/search?type=track&limit=10&offset=0&q=" + Spotify.enc(Pages.ExplorePage.GENRE_QUERY[1]),
                    Pages.SearchPage.genreSearchPath(Pages.ExplorePage.GENRE_QUERY[1]));
            org.json.JSONObject ans = new org.json.JSONObject("{\"tracks\":{\"items\":[{\"name\":\"x\",\"album\":{\"images\":[]}},"
                    + "{\"name\":\"y\",\"album\":{\"images\":[{\"url\":\"https://i.scdn.co/image/big\",\"width\":640},"
                    + "{\"url\":\"https://i.scdn.co/image/mid\",\"width\":300},{\"url\":\"https://i.scdn.co/image/small\",\"width\":64}]}}]}}");
            assertEquals("the first song with a cover, about 300px", "https://i.scdn.co/image/mid", Pages.SearchPage.genreArtUrl(ans));
            assertNull("no songs: no art", Pages.SearchPage.genreArtUrl(new org.json.JSONObject("{\"tracks\":{\"items\":[]}}")));
            android.widget.FrameLayout tile = Pages.SearchPage.genreTile(a, "K-POP", new int[]{0xFF5E5CE6, 0xFFBF5AF2});
            assertTrue("art first, under the name", tile.getChildAt(0) instanceof android.widget.ImageView && tile.getChildAt(1) instanceof TextView);
            assertEquals("tilted", Pages.SearchPage.GENRE_ART_TILT, tile.getChildAt(0).getRotation(), 0.01f);
            assertTrue("clipped to the tile", tile.getClipToOutline());
        } finally {
            c.pause().stop().destroy();
        }
    }

    /** One frame's layout and pre-draw, without running the animations it starts. */
    private static void layoutAndPreDraw(MainActivity a) {
        View d = a.getWindow().getDecorView();
        d.measure(View.MeasureSpec.makeMeasureSpec(d.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(d.getHeight(), View.MeasureSpec.EXACTLY));
        d.layout(0, 0, d.getWidth(), d.getHeight());
        d.getViewTreeObserver().dispatchOnPreDraw();
    }

    /**
     * User 12-03 (recordings, "플레이리스트 이미지 팅팅 튀는거 언제고쳐", "아티스트 페이지도 튀고"): the split opening and
     * closing rebuilds a playlist's or an artist's page for its new width; the cover (the artist's photo) and the titles
     * start where they were on screen and glide to their new places instead of jumping there.
     */
    @Test public void playlistAndArtistHeadersGlideWhenTheSplitOpensAndCloses() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            java.util.Map<String, org.json.JSONObject> answers = new java.util.HashMap<>();
            answers.put("GET /artists/pb", new org.json.JSONObject().put("id", "pb").put("uri", "spotify:artist:pb").put("name", "Prism Band")
                    .put("type", "artist").put("images", new org.json.JSONArray()));
            org.json.JSONObject pl = new org.json.JSONObject().put("id", "pl1").put("uri", "spotify:playlist:pl1").put("name", "Most Liked")
                    .put("type", "playlist").put("owner", new org.json.JSONObject().put("display_name", "Me")).put("images", new org.json.JSONArray());
            Spotify.fixtures = answers::get;
            String[][] cases = {{"playlist", "detail_art", "detail_title"}, {"artist", "artist_photo", "artist_name"}};
            for (String[] k : cases) {
                a.openItem(Widgets.Item.of("artist".equals(k[0]) ? answers.get("GET /artists/pb") : pl));
                idle(800);
                Page page = a.currentPage();
                assertTrue(k[0] + " page", page instanceof Pages.DetailPage);
                for (int inset : new int[]{Ui.screenW / 2, 0}) {
                    String when = k[0] + (inset > 0 ? ", split opening" : ", split closing");
                    android.graphics.RectF art = Page.windowRect(page.content.findViewWithTag(k[1]));
                    android.graphics.RectF title = Page.windowRect(page.content.findViewWithTag(k[2]));
                    assertNotNull(when + ": the picture is shown", art);
                    int glides = page.glides;
                    a.setPlayerInset(inset);
                    layoutAndPreDraw(a);
                    View art2 = page.content.findViewWithTag(k[1]);
                    assertEquals(when + ": one glide", glides + 1, page.glides);
                    // the first frame of the new layout draws the picture where it was
                    android.graphics.RectF first = Page.windowRect(art2);
                    assertEquals(when + ": starts at its old left", art.left, first.left, 3f);
                    assertEquals(when + ": starts at its old top", art.top, first.top, 3f);
                    assertEquals(when + ": starts at its old width", art.width(), first.width(), 3f);
                    if ("playlist".equals(k[0])) {
                        android.graphics.RectF t1 = Page.windowRect(page.content.findViewWithTag(k[2]));
                        assertEquals(when + ": the title starts at its old middle", title.centerX(), t1.centerX(), 3f);
                    }
                    idle(1200);
                    android.graphics.RectF end = Page.windowRect(page.content.findViewWithTag(k[1]));
                    assertEquals(when + ": then rests in its place", 0f, art2.getTranslationX(), 0.5f);
                    assertEquals(when + ": at its size", 1f, art2.getScaleX(), 0.01f);
                    assertTrue(when + ": its place is another one (" + art + " -> " + end + ")",
                            Math.abs(end.left - art.left) > 8f || Math.abs(end.width() - art.width()) > 8f);
                }
                a.onBackPressed();
                idle(600);
            }
        } finally {
            Spotify.fixtures = null;
            c.pause().stop().destroy();
        }
    }

    /** (user 2026-12-02 "탐색은 앨범 크기가 작아지네") the player's side panel opening leaves Explore's covers their size, as home's. */
    @Test public void exploreCoversKeepTheirSizeWhenTheSidePanelOpens() throws Exception {
        ActivityController<MainActivity> c = launch("w707dp-h700dp-420dpi");
        MainActivity a = c.get();
        try {
            int before = Pages.ExplorePage.shelfPx(Pages.ExplorePage.shelfPageW());
            int home = Ui.dp(Widgets.squareDp());
            int pageW = Widgets.contentW(a);
            a.setPlayerInset(Ui.screenW / 2);
            idle(300);
            assertTrue("the panel narrows the page", Widgets.contentW(a) < pageW);
            assertEquals("explore covers keep their size", before, Pages.ExplorePage.shelfPx(Pages.ExplorePage.shelfPageW()));
            assertEquals("home covers keep theirs", home, Ui.dp(Widgets.squareDp()));
            a.setPlayerInset(0);
            idle(300);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * (user 2026-12-01 "아티스트 들어가면 앨범만 보여주고 싱글 ep 안나오는데") an artist's singles and EPs go to their own rail by
     * what each release is, even when Spotify leaves out album_group, and the list is walked page by page.
     */
    @Test public void artistPageShowsSinglesAndEpsByTheirOwnType() throws Exception {
        ActivityController<MainActivity> c = launch(FOLDED);
        MainActivity a = c.get();
        try {
            org.json.JSONArray by = new org.json.JSONArray().put(new org.json.JSONObject().put("id", "pb").put("name", "Prism Band").put("uri", "spotify:artist:pb"));
            org.json.JSONArray p1 = new org.json.JSONArray(), p2 = new org.json.JSONArray();
            p1.put(new org.json.JSONObject().put("id", "al1").put("uri", "spotify:album:al1").put("name", "Long Player").put("album_type", "album").put("artists", by).put("images", new org.json.JSONArray()));
            for (int i = 0; i < 9; i++)
                p1.put(new org.json.JSONObject().put("id", "sg" + i).put("uri", "spotify:album:sg" + i).put("name", "Single " + i).put("album_type", "single").put("artists", by).put("images", new org.json.JSONArray()));
            p2.put(new org.json.JSONObject().put("id", "ep1").put("uri", "spotify:album:ep1").put("name", "Five Songs").put("album_type", "single").put("total_tracks", 5).put("artists", by).put("images", new org.json.JSONArray()));
            java.util.Map<String, org.json.JSONObject> answers = new java.util.HashMap<>();
            answers.put("GET /artists/pb", new org.json.JSONObject().put("id", "pb").put("uri", "spotify:artist:pb").put("name", "Prism Band").put("type", "artist").put("images", new org.json.JSONArray()));
            answers.put("GET /artists/pb/albums?include_groups=album,single&limit=10&offset=0", new org.json.JSONObject().put("items", p1).put("next", "more"));
            answers.put("GET /artists/pb/albums?include_groups=album,single&limit=10&offset=10", new org.json.JSONObject().put("items", p2));
            Spotify.fixtures = answers::get;
            a.openItem(Widgets.Item.of(answers.get("GET /artists/pb")));
            idle(300);
            Page page = a.currentPage();
            assertTrue("the artist page", page instanceof Pages.DetailPage);
            @SuppressWarnings("unchecked") java.util.List<java.util.LinkedHashMap<String, org.json.JSONObject>> b =
                    (java.util.List<java.util.LinkedHashMap<String, org.json.JSONObject>>) own(page, "discogBuckets");
            waitFor(() -> b.size() >= 2 && b.get(1).size() == 10);
            assertEquals("albums", 1, b.get(0).size());
            assertEquals("singles and EPs, the second page too", 10, b.get(1).size());
        } finally {
            Spotify.fixtures = null;
            c.pause().stop().destroy();
        }
    }

    /**
     * (2026-12-02, Fold8 emulator run: on the cover screen sideways the end of the Apple Music sign-in hint sat under the
     * bottom bar; the user saw the same in Settings > Lyrics) Every page scrolls its end clear of the bottom bar, on every
     * window and after every fold, unfold and turn: the page's bottom padding covers the bar, and Settings > Lyrics
     * scrolled to the end shows its last line above the bar.
     */
    @Test public void pagesScrollClearOfTheBottomBar() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-xxhdpi");
        try {
            MainActivity a = c.get();
            playFirstSong(a);
            a.onTab(3, false); idle(500);
            a.push(new Settings.LyricsPage(a)); idle(900);
            String[] windows = {null, "w475dp-h751dp", "w751dp-h475dp", "w475dp-h751dp", "w873dp-h750dp", "w750dp-h873dp",
                    "w704dp-h933dp", "w933dp-h704dp", "w1280dp-h800dp", "w800dp-h1280dp", "w393dp-h852dp", "w852dp-h393dp"};
            StringBuilder bad = new StringBuilder();
            for (String w : windows) {
                if (w != null) resize(c, "+" + w);
                a = c.get();
                idle(600);
                String name = w == null ? "w393dp-h852dp" : w;
                int H = a.root.getHeight();
                android.graphics.RectF bar = new android.graphics.RectF(a.dock.pill);
                if (!a.dock.mini.isEmpty() && a.dock.mini.width() > 1f) bar.union(a.dock.mini);
                Page p = a.currentPage();
                int[] at = new int[2], rootAt = new int[2];
                a.root.getLocationInWindow(rootAt);
                p.getLocationInWindow(at);
                // the page's padding: the scrolled-to-the-end content stops at least this far above the window's bottom
                int pageBottom = at[1] - rootAt[1] + p.getHeight();
                float need = bar.top - (at[1] - rootAt[1]);
                float clear = p.getHeight() - p.content.getPaddingBottom();
                if (clear > need + 0.5f)
                    bad.append(name).append(": page padding ").append(p.content.getPaddingBottom() / Ui.density)
                            .append("dp leaves content down to ").append(clear / Ui.density).append("dp, bar top at ")
                            .append(need / Ui.density).append("dp\n");
                // and the real thing: the last line of Settings > Lyrics, scrolled to the end
                p.scroll.fullScroll(View.FOCUS_DOWN);
                p.scroll.scrollTo(0, Math.max(0, p.content.getHeight() - p.scroll.getHeight()));
                idle(300);
                View last = null;
                for (int i = p.content.getChildCount() - 1; i >= 0 && last == null; i--)
                    if (p.content.getChildAt(i).getVisibility() == View.VISIBLE && p.content.getChildAt(i).getHeight() > 0) last = p.content.getChildAt(i);
                assertNotNull(name + ": the page has content", last);
                int[] la = new int[2];
                last.getLocationInWindow(la);
                float lastBottom = la[1] - rootAt[1] + last.getHeight();
                boolean overlapsX = true;
                if (lastBottom > bar.top + 0.5f && lastBottom <= pageBottom && overlapsX)
                    bad.append(name).append(": the last line ends at ").append(lastBottom / Ui.density)
                            .append("dp, under the bar from ").append(bar.top / Ui.density).append("dp\n");
                shot(a, "u1_bottom_clear_" + name);
            }
            assertTrue(bad.toString(), bad.length() == 0);
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * Every panel on every screen (user 2026-12-02, "검증할때 가사 켜보고 sing도 켜보고(모든 화면, 모든 방향)" and
     * "가사 뿐 아니라 재생중 곡정보 등 펼쳐지는 모든거"): on each screen, upright and on its side, split and full window,
     * the lyrics, the lyrics with Sing on, the queue and the song info open in turn; nothing they show leaves the window,
     * the transport buttons never cover each other, the lyrics' Aa / Sing chips cover no button, and no lyric line is
     * wider than the lyrics. A shot of each.
     */
    @Test public void everyPanelOnEveryScreenUprightAndOnItsSide() throws Exception {
        sweepScreens(new String[][]{{"ko-w411dp-h915dp-420dpi", "phone"}, {"ko-w915dp-h411dp-420dpi", "phone_side"},
                {"ko-" + FOLDED, "ultra_cover"}, {"ko-w905dp-h369dp-420dpi", "ultra_cover_side"}});
    }

    /** {@link #everyPanelOnEveryScreenUprightAndOnItsSide}, the unfolded 폴드 울트라 and the 와이드 폴드's cover screen. */
    @Test public void everyPanelOnTheFoldsUprightAndOnItsSide() throws Exception {
        sweepScreens(new String[][]{{"ko-w707dp-h700dp-420dpi", "ultra_main"}, {"ko-w700dp-h707dp-420dpi", "ultra_main_turned"},
                {"ko-w352dp-h880dp-420dpi", "wide_cover"}, {"ko-w880dp-h352dp-420dpi", "wide_cover_side"}});
    }

    /** {@link #everyPanelOnEveryScreenUprightAndOnItsSide}, the unfolded 와이드 폴드 and a tablet. */
    @Test public void everyPanelOnWideFoldAndTabletUprightAndOnItsSide() throws Exception {
        sweepScreens(new String[][]{{"ko-w749dp-h832dp-420dpi", "wide_main"}, {"ko-w832dp-h749dp-420dpi", "wide_main_side"},
                {"ko-w800dp-h1280dp-xhdpi", "tablet"}, {"ko-w1280dp-h800dp-xhdpi", "tablet_side"}});
    }

    private void sweepScreens(String[][] screens) throws Exception {
        StringBuilder bad = new StringBuilder();
        // (a quality line to show: user 2026-12-02, "이 플래토에서 음질 표기 안나오네", every card with the transport has it)
        AudioInfo.OutputSpec spec = new AudioInfo.OutputSpec();
        spec.deviceName = "USB DAC";
        spec.codec = "FLAC";
        spec.bits = 24;
        spec.khz = 96f;
        spec.external = true;
        AudioInfo.testSpec = spec;
        try {
        for (String[] sc : screens) {
            ActivityController<MainActivity> c = launch(sc[0]);
            MainActivity a = c.get();
            String n = sc[1];
            try {
                MainActivity.prefs(a).edit().putBoolean("lyrics", true).putBoolean(NowPlaying.SING_PREF, false).commit();
                Player.Track t = LocalMusic.songs.get(0);
                seedArt(t);
                Lyrics.Result r = lyricsOf(true, "夜空に光る星を数えて", "君の名前をそっと呼んだ", "明日の風が吹くまで",
                        "A very long sung line that keeps going on and on across the screen so that it has to wrap",
                        "涙の色は青いままで", "遠く離れても忘れない", "この歌が届くように", "最後の夜を抱きしめて");
                String[] pron = {"요조라니 히카루 호시오 카조에테", "키미노 나마에오 솟토 욘다", "아시타노 카제가 후쿠마데", null,
                        "나미다노 이로와 아오이 마마데", "토오쿠 하나레테모 와스레나이", "코노 우타가 토도쿠요오니", "사이고노 요루오 다키시메테"};
                for (int i = 0; i < pron.length; i++) r.lines.get(i).pron = pron[i];
                cacheLyrics(t.id, r);
                playTrack(t, 6000);
                // (from the mini player, as a tap on it does: wide windows open as the split beside the pages)
                a.onMini(); idle(1200);
                if (!a.np.isOpen()) { a.np.open(); idle(1200); }
                java.util.List<Boolean> passes = new java.util.ArrayList<>();
                passes.add(a.np.isSide());
                if (a.np.isSide()) passes.add(false);
                for (boolean split : passes) {
                    if (!split && a.np.isSide()) { a.np.expand(); idle(1200); }
                    String m = n + (split ? "_split" : "");
                    sweepPanel(a, m, "lyrics", 1, false, bad);
                    sweepPanel(a, m, "sing", 1, true, bad);
                    sweepPanel(a, m, "queue", 2, false, bad);
                    sweepPanel(a, m, "info", NowPlaying.PANEL_INFO, false, bad);
                    MainActivity.prefs(a).edit().putBoolean(NowPlaying.SING_PREF, false).commit();
                }
            } catch (Throwable e) {
                bad.append(n).append(": ").append(e).append("; ");
            } finally {
                c.pause().stop().destroy();
            }
        }
        } finally {
            AudioInfo.testSpec = null;
        }
        assertTrue("every panel on every screen: " + bad, bad.length() == 0);
    }

    /** One panel of {@link #everyPanelOnEveryScreenUprightAndOnItsSide}: opened from the cover page, checked, shot. */
    private static void sweepPanel(MainActivity a, String n, String what, int panel, boolean sing, StringBuilder bad) throws Exception {
        java.lang.reflect.Method sp = NowPlaying.class.getDeclaredMethod("setPanel", int.class);
        sp.setAccessible(true);
        sp.invoke(a.np, 0); idle(900);
        boolean fb = (boolean) field(a.np, "fullBleed");
        String w = n + " " + what;
        if (panel == NowPlaying.PANEL_INFO) {
            if (fb) {
                // (the phone sheet: the queue up first, then switched to the song info)
                java.lang.reflect.Method qb = NowPlaying.class.getDeclaredMethod("queueButton");
                qb.setAccessible(true);
                qb.invoke(a.np); idle(900);
                qb.invoke(a.np); idle(900);
            } else if (a.np.wide) {
                // (as the swipe up does)
                a.np.showWideInfo(true); idle(1500);
            } else return;   // (no song info pane in this layout)
        } else if (panel == 2 && fb) {
            // (the phone sheet: raised with the queue, as its button does; setPanel(2) alone keeps the sheet's last page)
            java.lang.reflect.Method qb = NowPlaying.class.getDeclaredMethod("queueButton");
            qb.setAccessible(true);
            qb.invoke(a.np); idle(1500);
        } else {
            sp.invoke(a.np, panel); idle(1500);
        }
        View lv = (View) field(a.np, "lyrics");
        if (sing) {
            drawFrame(a); idle(200);
            boolean offered = (boolean) callOwn(lv, "singOffered");
            if (!offered) bad.append(w).append(": Sing not offered for lyrics with a pronunciation; ");
            else if (!(boolean) callOwn(lv, "singOn")) { callOwn(lv, "toggleSing"); idle(800); }
            if (offered && !(boolean) callOwn(lv, "singOn")) bad.append(w).append(": Sing did not turn on; ");
        }
        drawFrame(a); idle(300);
        shot(a, "u1_sweep_" + n + "_" + what);
        int W = a.np.getWidth(), H = a.np.getHeight();
        int[] base = new int[2];
        a.np.getLocationInWindow(base);
        // the transport and ⋮, where they show
        java.util.List<android.graphics.RectF> buttons = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String f : new String[]{"prev", "play", "next", "more"}) {
            View v = (View) field(a.np, f);
            if (!seen(v)) continue;
            android.graphics.RectF b = winBox(v, base);
            if (b.left < -1 || b.top < -1 || b.right > W + 1 || b.bottom > H + 1) bad.append(w).append(": ").append(f).append(" outside the window ").append(b).append("; ");
            // (the drawn button, not its grown touch area; ⋮ is a narrow column of dots)
            float in = Math.min(Ui.dpf(6), Math.min(b.width(), b.height()) / 4f);
            b.inset(in, in);
            if (f.equals("more")) b.inset(Math.max(0f, b.width() / 2f - Ui.dpf(3)), 0f);
            buttons.add(b); names.add(f);
        }
        if (a.np.wide && names.contains("play") && !seen((View) field(a.np, "audioBadge")))
            bad.append(w).append(": the transport without the quality line (").append(why((View) field(a.np, "audioBadge")))
                    .append(", text ").append(callOwn(field(a.np, "audioBadge"), "hasText")).append(", side ").append(a.np.isSide())
                    .append(", fullBleed ").append(fb).append(", panel ").append(panel(a)).append("); ");
        for (int i = 0; i < buttons.size(); i++) for (int j = i + 1; j < buttons.size(); j++)
            if (android.graphics.RectF.intersects(buttons.get(i), buttons.get(j)))
                bad.append(w).append(": ").append(names.get(i)).append(" covers ").append(names.get(j)).append("; ");
        if (panel == 1) {
            if (!seen(lv)) { bad.append(w).append(": lyrics not shown; "); return; }
            android.graphics.RectF lb = winBox(lv, base);
            if (lb.left < -1 || lb.right > W + 1) bad.append(w).append(": lyrics past the window's sides ").append(lb).append("; ");
            @SuppressWarnings("unchecked")
            java.util.List<android.text.StaticLayout> ls = (java.util.List<android.text.StaticLayout>) own(lv, "layouts");
            for (android.text.StaticLayout l : ls)
                for (int k = 0; k < l.getLineCount(); k++)
                    if (l.getLineWidth(k) > lv.getWidth() + 1) { bad.append(w).append(": a lyric line wider than the lyrics; "); break; }
            for (String chip : new String[]{"setRect", "singRect", "startRect"}) {
                android.graphics.RectF cr = new android.graphics.RectF((android.graphics.RectF) own(lv, chip));
                if (cr.isEmpty()) continue;
                cr.offset(lb.left, lb.top);
                if (cr.left < -1 || cr.top < -1 || cr.right > W + 1 || cr.bottom > H + 1) bad.append(w).append(": ").append(chip).append(" outside the window ").append(cr).append("; ");
                for (int i = 0; i < buttons.size(); i++)
                    if (android.graphics.RectF.intersects(cr, buttons.get(i))) bad.append(w).append(": ").append(chip).append(" covers ").append(names.get(i)).append("; ");
            }
            if (sing && ((android.graphics.RectF) own(lv, "singRect")).isEmpty()) bad.append(w).append(": no Sing chip; ");
        } else {
            View pane = panel == 2 ? (View) field(a.np, "queueScroll") : fb ? (View) field(a.np, "songInfo") : (View) field(a.np, "wideInfo");
            if (pane == null || !seen(pane)) { bad.append(w).append(": not shown (").append(why(pane)).append("); "); return; }
            android.graphics.RectF pb = winBox(pane, base);
            if (pb.left < -1 || pb.right > W + 1) bad.append(w).append(": past the window's sides ").append(pb).append("; ");
            if (pb.top > H - Ui.dpf(48)) bad.append(w).append(": below the window ").append(pb).append("; ");
        }
    }

    /** Why {@link #seen} said no: the view's and its parents' visibility and alpha. */
    private static String why(View v) {
        if (v == null) return "none";
        StringBuilder b = new StringBuilder();
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) {
            View q = (View) p;
            b.append(q.getClass().getSimpleName()).append(q.getVisibility() == View.VISIBLE ? "" : q.getVisibility() == View.GONE ? ":G" : ":I")
                    .append(q.getAlpha() < 0.999f ? "@" + q.getAlpha() : "").append(' ');
        }
        return b.toString().trim();
    }

    /** Shown and not faded out (its own and its parents' alpha). */
    private static boolean seen(View v) {
        if (v == null || !v.isShown()) return false;
        float al = 1f;
        for (android.view.ViewParent p = v.getParent(); ; p = p.getParent()) {
            if (al <= 0.05f) return false;
            if (!(p instanceof View)) break;
            al *= ((View) p).getAlpha();
        }
        return al * v.getAlpha() > 0.05f;
    }

    /** {@code v}'s box in the player's coordinates (translations included). */
    private static android.graphics.RectF winBox(View v, int[] base) {
        int[] l = new int[2];
        v.getLocationInWindow(l);
        float x = l[0] - base[0], y = l[1] - base[1];
        return new android.graphics.RectF(x, y, x + v.getWidth() * v.getScaleX(), y + v.getHeight() * v.getScaleY());
    }

    /** Calls a no-argument method of the object's own class (NowPlaying's inner views). */
    private static Object callOwn(Object o, String name) throws Exception {
        java.lang.reflect.Method m = o.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(o);
    }

    /**
     * User 2026-12-02 ("반복, 셔플 활성화 구현 방식이 별로야"): shuffle / repeat off are a faint grey, shuffle slashed; on,
     * no circle behind them, white (or the accent, the alternative) and a little larger; repeat one's "1" in the accent.
     * Shots of both looks to choose from.
     */
    @Test public void shuffleAndRepeatLookOnAndOff() throws Exception {
        ActivityController<MainActivity> c = launch("w411dp-h915dp-420dpi");
        MainActivity a = c.get();
        boolean sh = Player.shuffle;
        String rp = Player.repeat;
        try {
            seedArt(LocalMusic.songs.get(0));
            playFirstSong(a);
            a.np.open(); idle(1200);
            java.lang.reflect.Method sync = NowPlaying.class.getDeclaredMethod("syncActionButtons", boolean.class);
            sync.setAccessible(true);
            Icons.IconView s = (Icons.IconView) field(a.np, "shuffleBtn"), r = (Icons.IconView) field(a.np, "repeatBtn");
            Player.shuffle = true; Player.repeat = "track";
            sync.invoke(a.np, false); idle(300); drawFrame(a);
            assertTrue("on: no circle behind", s.getBackground() == null && r.getBackground() == null);
            assertTrue("on: a little larger", s.grow > 1.05f && r.grow > 1.05f);
            assertEquals("on: white", a.np.ink(0xFFFFFFFF), s.color);
            assertEquals("on: no slash", -1, s.overlay);
            assertEquals("repeat one: its 1 over the arrows", Icons.ONE_MARK, r.overlay);
            assertEquals("repeat one: the 1 white like the arrows (user 12-03)", a.np.ink(0xFFFFFFFF), r.overlayColor);
            shot(a, "u1_toggles_on_white");
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_TOGGLE_ACCENT, true).commit();
            sync.invoke(a.np, false); idle(300); drawFrame(a);
            assertEquals("the alternative: the accent", Ui.ACCENT, s.color);
            shot(a, "u1_toggles_on_accent");
            MainActivity.prefs(a).edit().putBoolean(NowPlaying.PREF_TOGGLE_ACCENT, false).commit();
            Player.shuffle = false; Player.repeat = "off";
            sync.invoke(a.np, false); idle(300); drawFrame(a);
            assertEquals("off: shuffle slashed", Icons.SLASH_MARK, s.overlay);
            assertTrue("off: normal size", Math.abs(s.grow - 1f) < 0.01f && Math.abs(r.grow - 1f) < 0.01f);
            assertTrue("off: faint (alpha " + (s.color >>> 24) + ")", (s.color >>> 24) < 0x80);
            shot(a, "u1_toggles_off");
        } finally {
            Player.shuffle = sh; Player.repeat = rp;
            c.pause().stop().destroy();
        }
    }

    /** User 2026-12-02 ("가사 미리보기 번역도 두줄까지(총 네줄)"): a long sung line keeps two rows and its translation two. */
    @Test public void lyricPreviewTranslationTakesTwoRows() throws Exception {
        ActivityController<MainActivity> c = launch("ko-w411dp-h915dp-420dpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putBoolean("lyrics", true).commit();
            Player.Track t = LocalMusic.songs.get(0);
            seedArt(t);
            Lyrics.Result r = new Lyrics.Result();
            r.synced = true;
            r.lines.add(new Lyrics.Line(2000L, 0L, "あなたの言葉を胸に抱いて、yeah 僕はもう独りじゃないね 明日の風が吹くまで", 
                    "당신이 했던 말을 가슴에 품고, yeah 나는 이제 혼자가 아니야 내일의 바람이 불 때까지 계속 걸어갈게", null));
            r.lines.add(new Lyrics.Line(9000L, "Next line"));
            cacheLyrics(t.id, r);
            playTrack(t, 3000);
            a.np.open(); idle(1200);
            View line = (View) field(a.np, "nowLine");
            android.text.StaticLayout cur = (android.text.StaticLayout) own(line, "cur");
            android.text.StaticLayout tl = (android.text.StaticLayout) own(line, "transL");
            shot(a, "u1_now_line_translation_two_rows");
            assertTrue("the sung line shown", cur != null && cur.getLineCount() <= 2);
            assertTrue("its translation shown", tl != null);
            assertEquals("the translation in two rows", 2, tl.getLineCount());
        } finally {
            c.pause().stop().destroy();
        }
    }

    /**
     * User 2026-12-02 ("3:4로 확장하는거 인물만이 아니면 어떨까?" → "ㄱㄱ"): any picture cover is extended; one taken up by
     * big lettering is not (its letters would smear).
     */
    @Test public void coverExtensionSkipsBigLettering() {
        android.graphics.Bitmap pic = android.graphics.Bitmap.createBitmap(480, 480, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas pc = new android.graphics.Canvas(pic);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 480, 480, 0xFF1E3A8A, 0xFFF97316, android.graphics.Shader.TileMode.CLAMP));
        pc.drawRect(0, 0, 480, 480, p);
        p.setShader(new android.graphics.RadialGradient(240, 200, 160, 0xFFFDE047, 0x00FDE047, android.graphics.Shader.TileMode.CLAMP));
        pc.drawRect(0, 0, 480, 480, p);
        assertTrue("a soft picture (a sunset) is extended", CoverFill.suits(pic));
        android.graphics.Bitmap type = android.graphics.Bitmap.createBitmap(480, 480, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas tc = new android.graphics.Canvas(type);
        tc.drawColor(0xFFF4F4F4);
        android.graphics.Paint tp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        tp.setColor(0xFF111111);
        tp.setTextSize(120);
        tp.setFakeBoldText(true);
        tc.drawText("MAKE", 20, 140, tp);
        tc.drawText("ME", 20, 280, tp);
        tc.drawText("WONDER", 10, 420, tp);
        assertTrue("big lettering", CoverFill.mostlyLettering(type));
        assertTrue("not extended", !CoverFill.suits(type));
        // (user 2026-12-02, "3:4 확장기능에 실험적으로 모든 앨범 적용하는 기능 넣자"): off by default; on, lettering is extended too
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        MainActivity.prefs(ctx).edit().remove(CoverFill.PREF_ALL).commit();
        assertTrue("experimental: off by default", !CoverFill.allCovers(ctx) && !CoverFill.suits(ctx, type));
        MainActivity.prefs(ctx).edit().putBoolean(CoverFill.PREF_ALL, true).commit();
        try {
            assertTrue("experimental on: big lettering is extended too", CoverFill.suits(ctx, type));
        } finally {
            MainActivity.prefs(ctx).edit().remove(CoverFill.PREF_ALL).commit();
        }
    }

    /**
     * User 2026-12-02 ("아 그거 태블릿에서 분할 열면 밀리는 그거잖아", the bottom bar stays in place when the split opens):
     * on a tablet, opening the player beside the pages leaves the tab pill where it was: same left end, same width while
     * it fits in the pages' area (else only its right end comes in to the area's margin).
     */
    @Test public void tabletSplitLeavesTheBottomBarInPlace() throws Exception {
        for (String q : new String[]{"w1280dp-h800dp-xhdpi", "w1400dp-h876dp-xhdpi"}) {
            ActivityController<MainActivity> c = launch(q);
            MainActivity a = c.get();
            try {
                seedArt(LocalMusic.songs.get(0));
                playFirstSong(a);
                idle(900);
                android.graphics.RectF before = new android.graphics.RectF((android.graphics.RectF) own(a.dock, "pill"));
                a.onMini(); idle(1400);
                assertTrue(q + ": the split", a.np.isSide());
                android.graphics.RectF after = new android.graphics.RectF((android.graphics.RectF) own(a.dock, "pill"));
                assertEquals(q + ": the bar's left end stays " + before + " -> " + after, before.left, after.left, Ui.dpf(1));
                assertEquals(q + ": the bar's height stays", before.height(), after.height(), Ui.dpf(1));
                float pagesEnd = a.dock.getWidth() - (float) own(a.dock, "playerW") * (float) own(a.dock, "playerP") - Ui.dpf(Dock.ROW_M);
                // (user 2026-12-03 01:08 KST, "태블릿은 하단바 사이즈가 달라짐": one size with or without the player)
                assertEquals(q + ": the bar's width stays " + before + " -> " + after + " (pages end " + pagesEnd + ")",
                        before.width(), after.width(), Ui.dpf(1));
                assertTrue(q + ": the bar inside the pages' area " + after, after.right <= pagesEnd + Ui.dpf(1));
            } finally { c.pause().stop().destroy(); }
        }
    }
}
