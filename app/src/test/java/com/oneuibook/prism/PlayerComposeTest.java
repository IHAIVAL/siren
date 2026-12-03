package com.oneuibook.prism;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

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

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Duration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Player Compose migration (docs/PLAYER_COMPOSE.md): each part of the player moved to Compose must look the same as the
 * View it replaced (rebuilt here from the old code), on the dark plateau and the light one. Saves
 * player_*_views.png / player_*_compose.png side by side.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlayerComposeTest {
    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    /** The quality line as the View drew it until 2026-12-03 (NowPlaying.AudioBadge.onDraw before phase 1). */
    static final class ViewBadge extends View {
        NowPlaying np;
        String text = "";
        int tier;
        boolean rainbow;
        static final float[] RAINBOW_HUES = {0f, 30f, 55f, 130f, 190f, 225f, 275f, 320f, 360f};
        static final float RAINBOW_MIX = 0.8f;
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix m = new Matrix();

        ViewBadge(Context c) {
            super(c);
            tp.setTypeface(Ui.medium);
            tp.setTextSize(Ui.sp(12));
            tp.setTextAlign(Paint.Align.CENTER);
        }

        @Override protected void onDraw(Canvas c) {
            if (text.isEmpty() || getWidth() <= 0) return;
            float w = getWidth(), h = getHeight();
            tp.setTypeface(Ui.medium);
            tp.setTextSize(Ui.sp(12));
            if (rainbow) {
                double t = PlayerBadge.testMs / 1000.0; // (the old code read the clock; held here for both)
                float k = np != null ? Ui.clamp(np.ink, 0f, 1f) : 0f;
                float v = Ui.lerp(1f, 0.7f, k), sat = 0.5f;
                int base = np != null ? np.ink(0xD9FFFFFF) : 0xD9FFFFFF;
                int[] cols = new int[RAINBOW_HUES.length];
                for (int i = 0; i < cols.length; i++)
                    cols[i] = Ui.mix(base, android.graphics.Color.HSVToColor(0xE6, new float[]{RAINBOW_HUES[i], sat, v}), RAINBOW_MIX);
                LinearGradient lg = new LinearGradient(0, 0, Math.max(1f, w * 1.2f), 0, cols, null, Shader.TileMode.REPEAT);
                m.setTranslate((float) ((t * w * 0.35) % (w * 1.2f)), 0);
                lg.setLocalMatrix(m);
                tp.setShader(lg);
                tp.setColor(0xFFFFFFFF);
            } else if (tier > AudioInfo.TIER_NONE) {
                double t = PlayerBadge.testMs / 1000.0; // (the old code read the clock; held here for both)
                int base = np != null ? np.ink(0xD9FFFFFF) : 0xD9FFFFFF;
                int lit = np != null && np.ink > 0.5f ? 0xFF6B5A2E : 0xFFFFF4DC;
                LinearGradient lg = new LinearGradient(0, 0, w * 2f, 0,
                        new int[]{base, base, lit, base, base}, new float[]{0f, 0.38f, 0.5f, 0.62f, 1f}, Shader.TileMode.REPEAT);
                m.setTranslate((float) ((t * w * 0.25) % (w * 2f)), 0);
                lg.setLocalMatrix(m);
                tp.setShader(lg);
                tp.setColor(0xFFFFFFFF);
                tp.setShadowLayer(Ui.dpf(5), 0, 0, np != null && np.ink > 0.5f ? 0x00000000 : 0x55FFF4DC);
            } else {
                tp.setShader(null);
                tp.setColor(np != null ? np.ink(0x99FFFFFF) : 0x99FFFFFF);
            }
            String drawText = TextUtils.ellipsize(text, tp, Math.max(0, w - Ui.dpf(4)), TextUtils.TruncateAt.END).toString();
            Paint.FontMetrics fm = tp.getFontMetrics();
            float ty = h / 2f - (fm.ascent + fm.descent) / 2f;
            c.drawText(drawText, w / 2f, ty, tp);
            tp.setShader(null);
            tp.clearShadowLayer();
        }
    }

    /**
     * Phase 1, the quality line: the Compose letters look like the View's for a plain tier, a lossless tier (its band of
     * light) and the rainbow setting, on the dark plateau and the light one; the badge keeps its width steps and its tap.
     */
    @Test public void audioBadgeInComposeLooksTheSame() throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).commit();
        RuntimeEnvironment.setQualifiers("w369dp-h905dp-420dpi");
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        MainActivity a = c.get();
        try {
            idle(600);
            Class<?> cls = Class.forName("com.oneuibook.prism.NowPlaying$AudioBadge");
            Constructor<?> make = cls.getDeclaredConstructor(Context.class);
            make.setAccessible(true);
            View badge = (View) make.newInstance(a);
            Field npF = cls.getDeclaredField("np"), rbF = cls.getDeclaredField("rainbow"), textF = cls.getDeclaredField("text");
            npF.setAccessible(true); rbF.setAccessible(true); textF.setAccessible(true);
            npF.set(badge, a.np);
            Method up = cls.getDeclaredMethod("update", String[].class, int.class);
            up.setAccessible(true);
            int bw = Ui.dp(240), bh = Ui.dp(22);
            FrameLayout holder = new FrameLayout(a);
            holder.addView(badge, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, bh));
            a.root.addView(holder, new FrameLayout.LayoutParams(bw, bh));
            String[] steps = {"FLAC · 24bit/96kHz · 128 BPM", "FLAC · 24bit/96kHz", "FLAC"};

            // (the tap is the badge's: the Sound sheet)
            boolean[] tapped = {false};
            badge.setOnClickListener(v -> tapped[0] = true);

            PlayerBadge.testMs = 12_345L;
            String[][] looks = {{"plain", "0"}, {"lossless", "" + AudioInfo.TIER_MASTER}, {"rainbow", "0"}};
            for (float ink : new float[]{0f, 1f}) {
                for (String[] look : looks) {
                    String what = "player_badge_" + look[0] + (ink > 0.5f ? "_light" : "_dark");
                    a.np.ink = ink;
                    rbF.setBoolean(badge, look[0].equals("rainbow"));
                    up.invoke(badge, look[0].equals("plain") ? new String[]{"MP3 · 320kbps · 128 BPM", "MP3 · 320kbps", "MP3"} : steps,
                            Integer.parseInt(look[1]));
                    badge.invalidate();
                    idle(200);
                    assertTrue(what + ": laid out", badge.getWidth() > 0 && badge.getHeight() == bh);
                    // (the View and Compose drawn at the same instant: the moving light at the same place)
                    int w = badge.getWidth(), h = badge.getHeight();
                    int bg = ink > 0.5f ? 0xFFE6E1DA : 0xFF1E1B22;
                    Bitmap compose = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    compose.eraseColor(bg);
                    badge.draw(new Canvas(compose));
                    ViewBadge vb = new ViewBadge(a);
                    vb.np = a.np;
                    vb.text = (String) textF.get(badge);
                    vb.tier = Integer.parseInt(look[1]);
                    vb.rainbow = look[0].equals("rainbow");
                    vb.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                    vb.layout(0, 0, w, h);
                    Bitmap views = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    views.eraseColor(bg);
                    vb.draw(new Canvas(views));
                    save(what + "_views", views);
                    save(what + "_compose", compose);
                    assertSamePicture(what, views, compose, bg);
                }
            }
            // the width steps: the longest that fits
            up.invoke(badge, steps, AudioInfo.TIER_MASTER);
            int[] widths = {Ui.dp(400), Ui.dp(140), Ui.dp(70)};
            for (int i = 0; i < 3; i++) {
                badge.measure(View.MeasureSpec.makeMeasureSpec(widths[i], View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(bh, View.MeasureSpec.EXACTLY));
                assertEquals("room " + widths[i] + "px: step " + i, steps[i], textF.get(badge));
                assertTrue("fits", badge.getMeasuredWidth() <= widths[i]);
            }
            badge.layout(0, 0, badge.getMeasuredWidth(), bh);
            long now = SystemClock.uptimeMillis();
            badge.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, Ui.dp(20), Ui.dp(10), 0));
            badge.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now + 50, android.view.MotionEvent.ACTION_UP, Ui.dp(20), Ui.dp(10), 0));
            idle(100);
            assertTrue("a tap on the letters is the badge's", tapped[0]);
        } finally {
            PlayerBadge.testMs = -1L;
            a.np.ink = 0f;
            c.pause().stop().destroy();
        }
    }

    /** Same picture: no pixel more than a hair apart, and the letters really drawn (not two empty pictures). */
    private static void assertSamePicture(String what, Bitmap views, Bitmap compose, int bg) {
        assertEquals(views.getWidth(), compose.getWidth());
        assertEquals(views.getHeight(), compose.getHeight());
        int off = 0, ink = 0, total = 0;
        for (int y = 0; y < views.getHeight(); y++)
            for (int x = 0; x < views.getWidth(); x++) {
                total++;
                int p = views.getPixel(x, y), q = compose.getPixel(x, y);
                if (diff(p, bg) > 24) ink++;
                if (diff(p, q) > 16) off++;
            }
        System.out.println(what + ": " + off + " of " + total + " pixels differ, " + ink + " letter pixels");
        assertTrue(what + ": the View drew its letters", ink > 40);
        assertTrue(what + " in Compose looks like the View (" + off + " of " + ink + " letter pixels differ)", off <= ink / 100);
    }

    private static int diff(int p, int q) {
        return Math.max(Math.abs((p >> 16 & 255) - (q >> 16 & 255)),
                Math.max(Math.abs((p >> 8 & 255) - (q >> 8 & 255)), Math.abs((p & 255) - (q & 255))));
    }

    private static void save(String name, Bitmap b) throws Exception {
        java.io.File out = new java.io.File(System.getProperty("prism.output"));
        out.mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(out, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }
}
