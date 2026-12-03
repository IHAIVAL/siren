package com.oneuibook.prism;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.os.Looper;
import android.view.View;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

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

/**
 * User 2026-12-02 ("탭 추가하기 최대 네 개, 로컬-스트리밍 전환 옵션도", with another player's navigation-bar settings as
 * the example): the bottom bar shows the places chosen in Settings → Bottom bar, in their order, with Search at the end
 * picked there, and a source switch that flips the device's music and the last streaming source.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class NavBarTest {
    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    @After public void tearDown() {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit()
                .remove(NavTabs.PREF).remove(NavTabs.PREF_SEARCH_LEFT).remove(NavTabs.PREF_COLLAPSE).remove(NavTabs.PREF_LAST_STREAM).commit();
        Player.track = null;
        Player.playing = false;
    }

    private static ActivityController<MainActivity> launch(String qualifiers, String tabs, boolean searchLeft) {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_AUDIO);
        MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false)
                .putString(NavTabs.PREF, tabs).putBoolean(NavTabs.PREF_SEARCH_LEFT, searchLeft).commit();
        RuntimeEnvironment.setQualifiers(qualifiers);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        idle(600);
        return c;
    }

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

    @Test public void settingsPageListsTheTabs() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-420dpi", "home,songs,library,source", false);
        MainActivity a = c.get();
        a.push(new NavBarPage(a));
        idle(900);
        assertTrue(a.currentPage() instanceof NavBarPage);
        shot(a, "nav_bar_settings");
        c.pause().stop().destroy();
    }

    private static float slotCenter(Dock d, int tab) throws Exception {
        java.lang.reflect.Method sc = Dock.class.getDeclaredMethod("slotCenter", int.class);
        sc.setAccessible(true);
        return (float) sc.invoke(d, tab);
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

    @Test public void listKeepsKnownKindsOnceAndAtMostFour() {
        assertEquals(NavTabs.DEFAULT, NavTabs.parse(null));
        assertEquals(NavTabs.DEFAULT, NavTabs.parse(""));
        assertEquals(Arrays.asList("songs", "home"), NavTabs.parse("songs,bogus,home,songs"));
        assertEquals(Arrays.asList("home", "explore", "library", "albums"), NavTabs.parse("home,explore,library,albums,artists"));
    }

    @Test public void barShowsTheChosenTabsInOrder() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-420dpi", "albums,home,source", false);
        MainActivity a = c.get();
        Dock d = a.dock;
        int[] slots = d.slots();
        assertEquals("three places", 3, slots.length);
        assertEquals("home is tab 0", 0, slots[1]);
        assertEquals("the source switch", Dock.SOURCE_TAB, slots[2]);
        assertTrue("albums got a tab of its own", slots[0] >= 4);
        assertEquals(NavTabs.ALBUMS, a.kindOfTab(slots[0]));
        // left to right in the chosen order, search last
        float albums = slotCenter(d, slots[0]), home = slotCenter(d, 0), source = slotCenter(d, Dock.SOURCE_TAB), search = slotCenter(d, Dock.SEARCH_TAB);
        assertTrue("albums, home, switch, search (" + albums + " " + home + " " + source + " " + search + ")",
                albums < home && home < source && source < search && search < d.pill.right);
        // the app starts on the bar's first place
        assertEquals("starts on the first place", slots[0], d.selected);
        assertTrue("the albums page in front", a.currentPage() instanceof Pages.LocalGroupsPage);

        tap(d, home, d.pill.centerY());
        assertEquals("home chosen", 0, d.selected);
        shot(a, "nav_bar_phone_albums_home_switch");

        // the switch flips to streaming and back, and leaves the selection where it is
        tap(d, source, d.pill.centerY());
        assertEquals("streaming now", "spotify", MainActivity.source(a));
        assertEquals("the selection stays on home", 0, d.selected);
        assertTrue("the albums tab shows the streaming library", ((Object) stackRoot(a, slots[0])) instanceof Pages.ListPage);
        tap(d, source, d.pill.centerY());
        assertEquals("back on the device", "local", MainActivity.source(a));
        assertTrue("the albums tab shows the device's albums", stackRoot(a, slots[0]) instanceof Pages.LocalGroupsPage);
        c.pause().stop().destroy();
    }

    @Test public void searchCanSitAtTheLeftEnd() throws Exception {
        ActivityController<MainActivity> c = launch("w393dp-h852dp-420dpi", "home,explore,library", true);
        Dock d = c.get().dock;
        assertTrue("search first", slotCenter(d, Dock.SEARCH_TAB) < slotCenter(d, 0));
        // folded, the search button is at the left end and the music bar beside it on the right
        // (user 12-03, "곡 없는데 하단바 축소": the bar folds only with a song, for the music bar beside the button)
        Player.Track t = new Player.Track();
        t.id = "x"; t.uri = "spotify:track:x"; t.name = "Song"; t.artist = "Artist"; t.duration = 192000;
        Player.track = t;
        d.setCollapsed(true);
        idle(800);
        assertTrue("folded to the left end (" + d.pill + ")", d.pill.left < d.getWidth() / 4f && d.pill.width() < d.getWidth() / 3f);
        assertTrue("the first tab's button at the right end (" + d.foldTab + ")", d.foldTab.right > d.getWidth() * 0.75f && d.foldTab.left > d.pill.right);
        shot(c.get(), "nav_bar_phone_search_left_folded");
        c.pause().stop().destroy();
    }

    @Test public void foldingCanBeSwitchedOff() throws Exception {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().putBoolean(NavTabs.PREF_COLLAPSE, false).commit();
        ActivityController<MainActivity> c = launch("w393dp-h852dp-420dpi", "home,explore,library", false);
        Dock d = c.get().dock;
        d.setCollapsed(true);
        idle(800);
        assertEquals("the bar stays open", 0f, d.collapse, 0.001f);
        c.pause().stop().destroy();
    }

    @Test public void noFoldWithNoSong() throws Exception {
        // (user 12-03, "곡 없는데 하단바 축소": with nothing playing there is no music bar to make room for)
        Player.track = null;
        ActivityController<MainActivity> c = launch("w393dp-h852dp-420dpi", "home,explore,library", false);
        Dock d = c.get().dock;
        d.setCollapsed(true);
        idle(800);
        assertEquals("the bar stays open", 0f, d.collapse, 0.001f);
        c.pause().stop().destroy();
    }

    @Test public void tabletRowTakesFourTabsAndMirrors() throws Exception {
        ActivityController<MainActivity> c = launch("w1280dp-h800dp-320dpi", "home,explore,library,songs", false);
        MainActivity a = c.get();
        Dock d = a.dock;
        assertTrue(d.tablet);
        int[] slots = d.slots();
        assertEquals(4, slots.length);
        float last = slotCenter(d, slots[3]);
        assertTrue("four tabs, then search (" + d.pill + " " + d.circle + ")", last < d.circle.left && slotCenter(d, 0) > d.pill.left);
        shot(a, "nav_bar_tablet_four_tabs");
        c.pause().stop().destroy();

        ActivityController<MainActivity> c2 = launch("w1280dp-h800dp-320dpi", "home,explore,library,songs", true);
        Dock d2 = c2.get().dock;
        assertTrue("search at the pill's left end (" + d2.pill + " " + d2.circle + ")",
                Math.abs(d2.circle.left - d2.pill.left) < 1f && d2.circle.right <= slotCenter(d2, 0));
        c2.pause().stop().destroy();
    }

    private static Page stackRoot(MainActivity a, int tab) throws Exception {
        java.lang.reflect.Field tf = MainActivity.class.getDeclaredField("tabs");
        tf.setAccessible(true);
        Object s = ((Object[]) tf.get(a))[tab];
        java.lang.reflect.Field sf = s.getClass().getDeclaredField("stack");
        sf.setAccessible(true);
        @SuppressWarnings("unchecked") List<Page> l = (List<Page>) sf.get(s);
        return l.get(0);
    }
}
