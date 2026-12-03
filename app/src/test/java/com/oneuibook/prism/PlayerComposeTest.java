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

    /** The progress bar as the View drew it until 2026-12-03 (NowPlaying.Seek.onDraw before phase 1), clock held. */
    static final class ViewSeek extends View {
        NowPlaying np;
        float frac, flat, thickK, waveK;
        boolean thin, scrubbing;
        long waveLast;
        final long waveT0;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();
        private final android.graphics.Path wavePath = new android.graphics.Path();

        ViewSeek(Context c, long t0) { super(c); waveT0 = t0; }

        @Override protected void onDraw(Canvas c) {
            if (thin) { drawThin(c); return; }
            drawOneUi(c);
        }

        private int ink(int white) { return np != null ? np.ink(white) : white; }

        private void drawThin(Canvas c) {
            float k = thickK;
            float pad = Ui.dpf(8);
            float h = Ui.lerp(Ui.dpf(3), Ui.dpf(6), k);
            float cy = Math.max(Ui.dpf(6), getHeight() - Ui.dpf(7));
            r.set(pad, cy - h / 2, getWidth() - pad, cy + h / 2);
            p.setColor(ink(0x3DFFFFFF));
            c.drawRoundRect(r, h / 2, h / 2, p);
            float x = r.left + r.width() * Ui.clamp(frac, 0f, 1f);
            c.save();
            c.clipRect(r.left, r.top, x, r.bottom);
            p.setColor(ink(scrubbing ? 0xFFFFFFFF : 0xE6FFFFFF));
            c.drawRoundRect(r, h / 2, h / 2, p);
            c.restore();
            if (k > 0.01f) {
                p.setColor(Ui.alpha(ink(0xFFFFFFFF), k));
                c.drawCircle(x, cy, Ui.dpf(7) * k, p);
            }
        }

        private static float waveHeight(double t, double phase, int layer, float[] slope) {
            double angle = Math.PI * t, frequency = Math.PI * (4.2 + layer * .6);
            double osc = frequency * t - phase * (1 + layer * .12) + layer * 1.8;
            double env = Math.sin(angle), level = .71 + .29 * Math.sin(osc);
            slope[0] = (float) (Math.PI * Math.sin(2 * angle) * level + env * env * .29 * frequency * Math.cos(osc));
            return (float) (env * env * level);
        }

        private void waveShape(android.graphics.Path out, float x0, float length, float base, float amp, double phase, int layer) {
            out.reset();
            int samples = Math.max(16, Math.min(64, (int) Math.ceil(length / Ui.dpf(20))));
            float step = 1f / samples;
            float[] s = new float[1];
            waveHeight(0, phase, layer, s);
            float prevSlope = s[0], px = x0, py = base;
            out.moveTo(px, py);
            for (int i = 1; i <= samples; i++) {
                float t = i * step;
                float lv = waveHeight(t, phase, layer, s);
                float nx = x0 + length * t, ny = base - amp * lv;
                float c1x = px + length * step / 3f, c1y = Ui.clamp(py - amp * prevSlope * step / 3f, base - amp, base);
                float c2x = nx - length * step / 3f, c2y = Ui.clamp(ny + amp * s[0] * step / 3f, base - amp, base);
                out.cubicTo(c1x, c1y, c2x, c2y, nx, ny);
                px = nx; py = ny; prevSlope = s[0];
            }
            out.close();
        }

        private void drawOneUi(Canvas c) {
            long now = PlayerSeek.testMs; // (the old code read the clock; held here for both)
            float dt = waveLast == 0 ? 0 : (now - waveLast) / 1000f;
            waveLast = now;
            float target = Player.playing && !scrubbing ? 1f : 0f;
            waveK += (target - waveK) * Math.min(1f, dt / 0.26f * 1.6f);
            if (Math.abs(target - waveK) < 0.002f) waveK = target;
            float pad = Ui.dpf(10);
            float span = Math.max(0, getWidth() - pad * 2);
            float y = Math.max(Ui.dpf(6), getHeight() - Ui.dpf(7));
            float len = span * Ui.clamp(frac, 0f, 1f), x = pad + len;
            int acc = Ui.ACCENT;
            int light = Ui.mix(acc, 0xFFFFFFFF, 0.5f);
            p.setColor(0x608E9695);
            r.set(pad, y - Ui.dpf(1.6f), pad + span, y + Ui.dpf(1.6f));
            c.drawRoundRect(r, Ui.dpf(1.6f), Ui.dpf(1.6f), p);
            if (waveK > 0.001f && len > 0) {
                double phase = (now - waveT0) / 1000.0 * 2.7;
                int[] cols = {Ui.alpha(light, 112 / 255f), Ui.alpha(0xFFFFFFFF, 144 / 255f), Ui.alpha(acc, 144 / 255f)};
                for (int layer = 0; layer < 3; layer++) {
                    float amp = NowPlaying.Seek.waveAmp(Math.max(0, y - Ui.dpf(3)) * (1 - layer * .14f) * waveK * (1f - 0.7f * flat), len);
                    waveShape(wavePath, pad, len, y, amp, phase, layer);
                    p.setColor(cols[layer]);
                    c.drawPath(wavePath, p);
                }
            }
            if (len > 0) {
                p.setColor(acc);
                r.set(pad, y - Ui.dpf(1.8f), x, y + Ui.dpf(1.8f));
                c.drawRoundRect(r, Ui.dpf(1.8f), Ui.dpf(1.8f), p);
            }
            float grow = 1f + 0.25f * thickK;
            for (int i = 0; i < 3; i++) {
                p.setColor(Ui.alpha(acc, (i == 0 ? 15 : i == 1 ? 36 : 64) / 255f));
                c.drawCircle(x, y, Ui.dpf(10 - i * 2) * grow, p);
            }
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, Ui.dpf(6) * grow, p);
            p.setColor(acc);
            c.drawCircle(x, y, Ui.dpf(4.4f) * grow, p);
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

    /**
     * Phase 1, the progress bar: the Compose bar looks like the View's: the G wave bar playing (waves full), paused, and
     * held low over the queue sheet; the flat line at rest and while scrubbing (its thumb), on the dark plateau and the
     * light one. A drag on it still scrubs.
     */
    @Test public void seekInComposeLooksTheSame() throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).commit();
        RuntimeEnvironment.setQualifiers("w369dp-h905dp-420dpi");
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        MainActivity a = c.get();
        boolean wasPlaying = Player.playing;
        try {
            idle(600);
            int W = Ui.dp(321), H = Ui.dp(40);
            NowPlaying.Seek seek = new NowPlaying.Seek(a);
            seek.np = a.np;
            a.root.addView(seek, new FrameLayout.LayoutParams(W, H));
            PlayerSeek.testMs = 50_000L;
            idle(100);
            assertTrue("laid out", seek.getWidth() == W && seek.getHeight() == H);
            // {look, playing, waveK, thin, thick, flat, scrubbing}
            String[] looks = {"wave_playing", "wave_paused", "wave_low", "line", "line_scrub"};
            for (float ink : new float[]{0f, 1f}) {
                for (String look : looks) {
                    String what = "player_seek_" + look + (ink > 0.5f ? "_light" : "_dark");
                    a.np.ink = ink;
                    boolean thin = look.startsWith("line"), scrub = look.equals("line_scrub");
                    Player.playing = !look.equals("wave_paused");
                    seek.frac = 0.42f;
                    seek.thin = thin;
                    seek.scrubbing = scrub;
                    seek.thick.value = scrub ? 1f : 0f;
                    seek.setFlat(look.equals("wave_low") ? 0.6f : 0f);
                    seek.waveK = Player.playing ? 1f : 0f;
                    seek.waveLast = PlayerSeek.testMs;
                    seek.invalidate();
                    idle(50);
                    seek.waveK = Player.playing ? 1f : 0f;
                    seek.waveLast = PlayerSeek.testMs;
                    int bg = ink > 0.5f ? 0xFFE6E1DA : 0xFF1E1B22;
                    Bitmap compose = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                    compose.eraseColor(bg);
                    seek.draw(new Canvas(compose));
                    ViewSeek vs = new ViewSeek(a, seek.waveT0);
                    vs.np = a.np;
                    vs.frac = 0.42f; vs.thin = thin; vs.scrubbing = scrub; vs.thickK = scrub ? 1f : 0f;
                    vs.flat = look.equals("wave_low") ? 0.6f : 0f;
                    vs.waveK = Player.playing ? 1f : 0f;
                    vs.waveLast = PlayerSeek.testMs;
                    vs.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
                    vs.layout(0, 0, W, H);
                    Bitmap views = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                    views.eraseColor(bg);
                    vs.draw(new Canvas(views));
                    save(what + "_views", views);
                    save(what + "_compose", compose);
                    assertSamePicture(what, views, compose, bg);
                }
            }
            // a drag scrubs: the share follows the finger and the thumb grows
            Player.playing = false;
            seek.thin = false;
            seek.thick.value = 0f;
            long now = SystemClock.uptimeMillis();
            float x0 = Ui.dpf(10) + (W - Ui.dpf(20)) * 0.25f, x1 = Ui.dpf(10) + (W - Ui.dpf(20)) * 0.75f;
            seek.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, x0, H / 2f, 0));
            assertTrue("scrubbing", seek.scrubbing);
            seek.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now + 30, android.view.MotionEvent.ACTION_MOVE, x1, H / 2f, 0));
            assertEquals("the share under the finger", 0.75f, seek.frac, 0.01f);
            seek.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now + 60, android.view.MotionEvent.ACTION_CANCEL, x1, H / 2f, 0));
            assertTrue("let go", !seek.scrubbing);
        } finally {
            PlayerSeek.testMs = -1L;
            Player.playing = wasPlaying;
            a.np.ink = 0f;
            c.pause().stop().destroy();
        }
    }

    /** The volume bar as the View drew it until 2026-12-03 (NowPlaying.VolumeBar.onDraw before phase 1). */
    static final class ViewVolume extends View {
        NowPlaying np;
        float value;
        boolean dragging;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();

        ViewVolume(Context c) { super(c); }

        private int ink(int white) { return np != null ? np.ink(white) : white; }
        private float left() { return Ui.dpf(34); }
        private float right() { return getWidth() - Ui.dpf(34); }

        @Override protected void onDraw(Canvas c) {
            float cy = getHeight() / 2f;
            boolean known = value >= 0;
            int dim = ink(known ? 0xB3FFFFFF : 0x4DFFFFFF);
            Icons.draw(c, Icons.VOLUME_LOW, Ui.dpf(12), cy, Ui.dpf(18), dim);
            Icons.draw(c, Icons.VOLUME, getWidth() - Ui.dpf(12), cy, Ui.dpf(20), dim);
            float h = Ui.dpf(dragging ? 7 : 5);
            r.set(left(), cy - h / 2, right(), cy + h / 2);
            p.setColor(ink(0x3DFFFFFF));
            c.drawRoundRect(r, h / 2, h / 2, p);
            if (!known) return;
            r.right = left() + (right() - left()) * value;
            p.setColor(Ui.ACCENT);
            c.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(ink(0xFFFFFFFF));
            c.drawCircle(r.right, cy, Ui.dpf(dragging ? 10 : 8), p);
        }
    }

    /**
     * Phase 1, the volume bar: the Compose bar looks like the View's with the volume unknown, at rest and while dragged,
     * on the dark plateau and the light one; a drag still sets the volume.
     */
    @Test public void volumeInComposeLooksTheSame() throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        MainActivity.prefs(app).edit().putString("source", "local").putBoolean("lyrics", false).commit();
        RuntimeEnvironment.setQualifiers("w369dp-h905dp-420dpi");
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup().visible();
        MainActivity a = c.get();
        try {
            idle(600);
            Class<?> cls = Class.forName("com.oneuibook.prism.NowPlaying$VolumeBar");
            Constructor<?> make = cls.getDeclaredConstructor(NowPlaying.class, Context.class);
            make.setAccessible(true);
            View vol = (View) make.newInstance(a.np, a);
            Field valueF = cls.getDeclaredField("value"), dragF = cls.getDeclaredField("dragging");
            valueF.setAccessible(true); dragF.setAccessible(true);
            int W = Ui.dp(321), H = Ui.dp(40);
            a.root.addView(vol, new FrameLayout.LayoutParams(W, H));
            idle(100);
            assertTrue("laid out", vol.getWidth() == W && vol.getHeight() == H);
            Object[][] looks = {{"unknown", -1f, false}, {"rest", 0.6f, false}, {"drag", 0.35f, true}};
            for (float ink : new float[]{0f, 1f}) {
                for (Object[] look : looks) {
                    String what = "player_volume_" + look[0] + (ink > 0.5f ? "_light" : "_dark");
                    a.np.ink = ink;
                    valueF.setFloat(vol, (float) look[1]);
                    dragF.setBoolean(vol, (boolean) look[2]);
                    vol.invalidate();
                    idle(50);
                    int bg = ink > 0.5f ? 0xFFE6E1DA : 0xFF1E1B22;
                    Bitmap compose = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                    compose.eraseColor(bg);
                    vol.draw(new Canvas(compose));
                    ViewVolume vv = new ViewVolume(a);
                    vv.np = a.np; vv.value = (float) look[1]; vv.dragging = (boolean) look[2];
                    vv.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
                    vv.layout(0, 0, W, H);
                    Bitmap views = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                    views.eraseColor(bg);
                    vv.draw(new Canvas(views));
                    save(what + "_views", views);
                    save(what + "_compose", compose);
                    assertSamePicture(what, views, compose, bg);
                }
            }
            // a drag sets the volume
            valueF.setFloat(vol, 0.5f);
            dragF.setBoolean(vol, false);
            long now = SystemClock.uptimeMillis();
            float x = Ui.dpf(34) + (W - Ui.dpf(68)) * 0.8f;
            vol.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, x, H / 2f, 0));
            assertTrue("dragging", dragF.getBoolean(vol));
            assertEquals("the volume under the finger", 0.8f, valueF.getFloat(vol), 0.01f);
            vol.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now + 40, android.view.MotionEvent.ACTION_UP, x, H / 2f, 0));
            assertTrue("let go", !dragF.getBoolean(vol));
        } finally {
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
