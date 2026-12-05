package com.oneuibook.prism;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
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
import org.robolectric.shadows.ShadowToast;

import java.time.Duration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** First-run guide for friends (alpha, 2026-12-02): own Spotify developer app, redirect URI, Client ID paste check. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SetupGuideTest {
    static final String ID = "0123456789abcdef0123456789abcdef";

    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    @After public void tearDown() {
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().remove("client_id").remove("source").commit();
    }

    @Test public void findsTheClientIdInPastedText() {
        assertEquals(ID, Settings.findClientId(ID));
        assertEquals(ID, Settings.findClientId("Client ID\n" + ID.toUpperCase() + "  "));
        assertEquals(ID, Settings.findClientId("https://developer.spotify.com/dashboard/" + ID + "/settings"));
        assertNull(Settings.findClientId("hello"));
        assertNull(Settings.findClientId(ID.substring(1)));          // 31 characters
        assertNull(Settings.findClientId(ID + "0"));                  // 33: part of something longer
        assertNull(Settings.findClientId(null));
    }

    @Test public void guideWalksThroughSetupAndChecksThePastedId() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().remove("client_id").putString("source", "local").putBoolean("lyrics", false).commit();
        RuntimeEnvironment.setQualifiers("ko-w393dp-h852dp-xxhdpi");
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        MainActivity a = c.get();
        idle(600);
        assertTrue(!Spotify.configured());

        a.push(new Settings.SetupGuidePage(a)); idle(700);
        String t = allText(a.currentPage());
        for (int id : new int[]{R.string.guide_step1, R.string.guide_step2, R.string.guide_step3, R.string.guide_step4,
                R.string.guide_quota, R.string.guide_trouble, R.string.guide_paste})
            assertTrue(a.getString(id) + " is shown:\n" + t, t.contains(a.getString(id)));
        assertTrue("redirect URI is shown", t.contains(Spotify.REDIRECT));
        shot(a, "guide_setup_top");
        ScrollView sv = find(a.currentPage(), ScrollView.class);
        if (sv != null) { sv.scrollTo(0, 100_000); idle(300); shot(a, "guide_setup_bottom"); sv.scrollTo(0, 0); idle(200); }

        // tapping the redirect URI copies it
        click(a, Spotify.REDIRECT);
        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals(Spotify.REDIRECT, cm.getPrimaryClip().getItemAt(0).getText().toString());

        // something that is not a Client ID is refused
        cm.setPrimaryClip(ClipData.newPlainText("x", "my secret is hello"));
        click(a, a.getString(R.string.guide_paste));
        assertEquals("", Spotify.clientId());
        assertEquals(a.getString(R.string.guide_id_invalid), ShadowToast.getTextOfLatestToast());

        // the ID copied with its label around it is found and saved
        cm.setPrimaryClip(ClipData.newPlainText("x", "Client ID " + ID.toUpperCase()));
        click(a, a.getString(R.string.guide_paste));
        assertEquals(ID, Spotify.clientId());
        assertEquals(a.getString(R.string.guide_id_saved), ShadowToast.getTextOfLatestToast());
        idle(400);
        assertTrue("the guide shows the saved ID", allText(a.currentPage()).contains("0123…cdef"));
        shot(a, "guide_setup_saved");

        // "Set up Spotify" on an unconfigured screen opens this guide
        a.pop(); idle(300);
        Spotify.switchClient("");
        LinearLayoutHolder h = new LinearLayoutHolder(a);
        Pages.connectPrompt(a.currentPage(), h.l);
        h.clickButton(a.getString(R.string.setup_spotify));
        idle(500);
        assertTrue("prompt opens the guide, not " + a.currentPage().getClass().getSimpleName(), a.currentPage() instanceof Settings.SetupGuidePage);
        c.pause().stop().destroy();
    }

    /** A detached holder for the connect prompt card. */
    static final class LinearLayoutHolder {
        final android.widget.LinearLayout l;
        LinearLayoutHolder(Context c) { l = new android.widget.LinearLayout(c); }
        void clickButton(String text) {
            View v = findText(l, text);
            assertTrue("button " + text, v != null);
            clickable(v).performClick();
        }
    }

    private static void click(MainActivity a, String text) {
        View v = findText(a.currentPage(), text);
        if (v != null) clickable(v).performClick();
        else {
            // (the guide is drawn in Compose since 2026-12-03: tap its row)
            View compose = ComposeText.find(a.currentPage());
            assertTrue("row " + text + " is on the page", compose != null && ComposeText.of(compose).contains(text));
            ComposeText.tapText(compose, text);
        }
        idle(200);
    }

    private static View clickable(View v) {
        View x = v;
        while (x != null && !x.hasOnClickListeners()) x = x.getParent() instanceof View ? (View) x.getParent() : null;
        assertTrue("clickable parent", x != null);
        return x;
    }

    private static View findText(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { View r = findText(g.getChildAt(i), text); if (r != null) return r; }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends View> T find(View v, Class<T> k) {
        if (k.isInstance(v)) return (T) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { T r = find(g.getChildAt(i), k); if (r != null) return r; }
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
