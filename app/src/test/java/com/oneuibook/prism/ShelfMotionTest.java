package com.oneuibook.prism;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import androidx.compose.ui.platform.ComposeView;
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
import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Shelf motion (user 2026-12-02): the "titles under the artwork" setting, on by default, keeps the pages' own View
 * shelves; off, the shelves are Compose cards that grow toward the middle and lean while they move, flat at rest and
 * with animations off. Saves ON / OFF / OFF-while-scrolling shots for the user (ui-screens/shelf_*.png).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ShelfMotionTest {
    private static final File OUT = new File(System.getProperty("prism.output", "build/outputs/ui-screens"));

    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    private static ActivityController<MainActivity> launch(String qualifiers) {
        android.app.Application app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).commit();
        RuntimeEnvironment.setQualifiers(qualifiers);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        idle(600);
        return c;
    }

    @After public void tearDown() {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().remove(ShelfMotion.PREF).commit();
    }

    /** Covers in the image cache under made-up keys, so the cards draw pictures without loading anything. */
    @SuppressWarnings("unchecked")
    private static List<Widgets.Item> items(int n) throws Exception {
        java.lang.reflect.Field f = Img.class.getDeclaredField("MEM");
        f.setAccessible(true);
        android.util.LruCache<String, Bitmap> mem = (android.util.LruCache<String, Bitmap>) f.get(null);
        int[][] cols = {{0xFFE0533D, 0xFF5B2A86}, {0xFF2A9D8F, 0xFF264653}, {0xFFF4A261, 0xFFE76F51}, {0xFF457B9D, 0xFF1D3557}};
        List<Widgets.Item> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Bitmap b = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888);
            Paint p = new Paint();
            int[] c = cols[i % cols.length];
            p.setShader(new LinearGradient(0, 0, 200, 200, c[0], c[1], Shader.TileMode.CLAMP));
            new Canvas(b).drawRect(0, 0, 200, 200, p);
            String key = "test:shelf:" + i;
            mem.put(key, b);
            Widgets.Item it = new Widgets.Item();
            it.type = "album";
            it.id = "a" + i;
            it.title = "Album " + (i + 1);
            it.subtitle = "Artist " + (i + 1);
            it.image = key;
            l.add(it);
        }
        return l;
    }

    /** A test shelf (title + rail) over the page, on the app's background. */
    private static LinearLayout shelf(MainActivity a) {
        FrameLayout over = new FrameLayout(a);
        over.setBackgroundColor(Ui.bg());
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, Ui.dp(120), 0, 0);
        over.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        a.root.addView(over, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(Widgets.section(a, "Albums"));
        return Widgets.rail(col, 12);
    }

    private static ComposeView hostOf(LinearLayout rail) {
        ViewGroup p = (ViewGroup) ((View) rail.getParent()).getParent();
        for (int i = 0; i < p.getChildCount(); i++) if (p.getChildAt(i) instanceof ComposeView) return (ComposeView) p.getChildAt(i);
        return null;
    }

    private static void shot(MainActivity a, String name) throws Exception {
        View d = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(d.getWidth(), d.getHeight(), Bitmap.Config.ARGB_8888);
        d.draw(new Canvas(b));
        OUT.mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new File(OUT, name + ".png"))) {
            assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, o));
        }
        b.recycle();
    }

    @Test public void titlesUnderTheArtworkIsOnByDefaultAndKeepsTheViewShelf() throws Exception {
        ActivityController<MainActivity> c = launch("w411dp-h891dp-420dpi");
        MainActivity a = c.get();
        try {
            assertTrue("on by default", ShelfMotion.titlesBelow(a));
            LinearLayout rail = shelf(a);
            List<Widgets.Item> l = items(6);
            int sz = Ui.dp(Widgets.squareDp());
            assertFalse("on: the page fills its own row", ShelfMotion.fill(a, rail, l, sz));
            for (Widgets.Item it : l) Widgets.addToRail(rail, Widgets.squareCard(a, it, Widgets.squareDp(), v -> {}), sz, false);
            idle(400);
            assertEquals("the View row is shown", View.VISIBLE, ((View) rail.getParent()).getVisibility());
            assertNull("no Compose shelf", hostOf(rail));
            assertFalse(ShelfMotion.showing(rail));
            shot(a, "shelf_on_titles_below");
        } finally {
            c.pause().stop().destroy();
        }
    }

    @Test public void offShowsTheComposeShelfAndOnBringsTheRowBack() throws Exception {
        ActivityController<MainActivity> c = launch("w411dp-h891dp-420dpi");
        MainActivity a = c.get();
        try {
            MainActivity.prefs(a).edit().putBoolean(ShelfMotion.PREF, false).commit();
            LinearLayout rail = shelf(a);
            int sz = Ui.dp(Widgets.squareDp());
            assertTrue("off: a Compose shelf", ShelfMotion.fill(a, rail, items(8), sz));
            idle(600);
            ComposeView cv = hostOf(rail);
            assertNotNull(cv);
            assertTrue("shown", ShelfMotion.showing(rail));
            assertEquals("the View row steps aside", View.GONE, ((View) rail.getParent()).getVisibility());
            assertTrue("composed", cv.getChildCount() > 0 && cv.getHeight() >= sz * 0.88f);
            shot(a, "shelf_off_rest");

            // a slow drag to the left: the cards lean while it moves (shot mid-drag), then settle flat
            int[] at = new int[2];
            cv.getLocationInWindow(at);
            float y = cv.getHeight() / 2f, x0 = cv.getWidth() * 0.8f;
            long t = SystemClock.uptimeMillis();
            MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x0, y, 0);
            cv.dispatchTouchEvent(d); d.recycle();
            for (int i = 1; i <= 10; i++) {
                MotionEvent m = MotionEvent.obtain(t, t + i * 16, MotionEvent.ACTION_MOVE, x0 - Ui.dpf(26) * i, y, 0);
                cv.dispatchTouchEvent(m); m.recycle();
                idle(16);
            }
            shot(a, "shelf_off_scrolling");
            MotionEvent u = MotionEvent.obtain(t, t + 176, MotionEvent.ACTION_UP, x0 - Ui.dpf(260), y, 0);
            cv.dispatchTouchEvent(u); u.recycle();
            idle(2500);
            shot(a, "shelf_off_settled");

            MainActivity.prefs(a).edit().putBoolean(ShelfMotion.PREF, true).commit();
            assertFalse("on again: the page fills its row", ShelfMotion.fill(a, rail, items(8), sz));
            assertNull("the Compose shelf is gone", hostOf(rail));
            assertEquals(View.VISIBLE, ((View) rail.getParent()).getVisibility());
        } finally {
            c.pause().stop().destroy();
        }
    }

    @Test public void cardPoseIsFullSizeInTheMiddleSmallerAtTheEndsFlatAtRestAndClamped() {
        float dens = 2.625f, half = 500f, mid = 500f;
        ShelfMotion.CardPose c = ShelfMotion.pose(mid, mid, half, 0f, 0f, dens, true);
        assertEquals("middle: full size", 1f, c.getScale(), 1e-4f);
        assertEquals("at rest: no lean", 0f, c.getTiltY(), 1e-4f);
        assertEquals(0f, c.getTiltX(), 1e-4f);
        ShelfMotion.CardPose e = ShelfMotion.pose(mid + half * 3, mid, half, 0f, 0f, dens, true);
        assertEquals("far end: the smallest", ShelfMotion.MIN_SCALE, e.getScale(), 1e-4f);
        assertEquals("and lower", ShelfMotion.MAX_SINK_DP * dens, e.getSinkPx(), 1e-3f);
        assertEquals("at rest still flat", 0f, e.getTiltY(), 1e-4f);
        ShelfMotion.CardPose f = ShelfMotion.pose(mid + half, mid, half, -1e6f, 1e6f, dens, true);
        assertTrue("lean kept to its limit " + f.getTiltY(), Math.abs(f.getTiltY()) <= ShelfMotion.MAX_TILT_Y + 1e-4f && f.getTiltY() != 0f);
        assertEquals("page scroll lean at its limit", ShelfMotion.MAX_TILT_X, Math.abs(f.getTiltX()), 1e-4f);
        ShelfMotion.CardPose r = ShelfMotion.pose(mid - half, mid, half, 1e6f, 0f, dens, true);
        assertTrue("the other way leans the other way", Math.signum(r.getTiltY()) != Math.signum(f.getTiltY()) || r.getTiltY() == 0f);
        ShelfMotion.CardPose off = ShelfMotion.pose(mid + half, mid, half, 1e6f, 1e6f, dens, false);
        assertEquals("animations off: as laid out", 1f, off.getScale(), 0f);
        assertEquals(0f, off.getTiltX(), 0f);
        assertEquals(0f, off.getTiltY(), 0f);
        assertEquals(0f, off.getSinkPx(), 0f);
    }

    @Test public void aShelfCardOpensItsPageOutOfTheCardAndTheStepBackIsUndoneOnBack() throws Exception {
        ActivityController<MainActivity> c = launch("w411dp-h891dp-420dpi");
        MainActivity a = c.get();
        try {
            Page under = a.currentPage();
            Widgets.Item it = new Widgets.Item();
            it.type = "lalbum";
            it.uri = "lalbum:5";
            it.title = "Album";
            a.openItemFrom(it, new android.graphics.RectF(Ui.dp(20), Ui.dp(300), Ui.dp(180), Ui.dp(460)));
            idle(1000);
            Page p = a.currentPage();
            assertTrue("the album page is open", p instanceof Pages.LocalListPage);
            assertEquals("grown to the whole page", 1f, p.getScaleX(), 1e-4f);
            assertEquals(0f, p.getTranslationX(), 1e-3f);
            assertEquals(0f, p.getTranslationY(), 1e-3f);
            assertFalse("no card outline left", p.getClipToOutline());
            assertEquals("the page under it stepped back", 0.94f, under.getScaleX(), 1e-3f);
            a.onBackPressed();
            idle(1000);
            assertEquals("back: the page under it comes forward again", 1f, under.getScaleX(), 1e-3f);
            assertEquals(1f, under.getAlpha(), 1e-3f);
        } finally {
            c.pause().stop().destroy();
        }
    }
}
