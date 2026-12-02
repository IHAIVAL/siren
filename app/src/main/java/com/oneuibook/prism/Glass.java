package com.oneuibook.prism;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RadialGradient;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;

/**
 * Frosted glass (user 2026-12-01: "glass" means a frosted blur, not a refracting liquid glass).
 * <p>
 * {@link Backdrop} records everything behind the floating chrome into a {@link RenderNode}. Each glass
 * element re-draws that node blurred ({@link RenderEffect}, API 31+) and clipped to its rounded shape, under a frosted
 * tint and a One UI hairline: no refraction, lens, rim light or specular highlight. The blur runs on a copy
 * {@link Design#BLUR_DOWNSAMPLE} times smaller per side to keep GPU fill low. It is always on (no setting); software
 * canvases and battery saver get a flat, nearly opaque fill instead.
 * <p>
 * User 2026-12-02 ("아래 패널들 테두리 유광이 애플느낌을 계속 줌 / 내부 입자를 굵게하고 앨범 강조색 그라데이션 블러를 넣기"):
 * no light rim in the dark theme (only the light theme's dark hairline stays), a soft film grain inside every
 * surface, and a soft gradient of the playing cover's colours ({@link #setWash}) washed through it.
 */
final class Glass {
    private Glass() {}

    /** Hardware glass paths that sample other content through a node (API 33+, false in tests that check the fallback). */
    static boolean shadersOk = Build.VERSION.SDK_INT >= 33;

    /** Battery saver is on: glass is drawn as the flat fill (no backdrop re-render, no blur). */
    static volatile boolean powerSave;
    private static boolean watching;

    /** Follows battery saver for {@link #powerSave} (once per process). */
    static void watchPowerSave(Context c) {
        if (watching) return;
        watching = true;
        Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        android.os.PowerManager pm = (android.os.PowerManager) app.getSystemService(Context.POWER_SERVICE);
        powerSave = pm != null && pm.isPowerSaveMode();
        try {
            app.registerReceiver(new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context ctx, android.content.Intent i) {
                    powerSave = pm != null && pm.isPowerSaveMode();
                }
            }, new android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        } catch (RuntimeException ignored) {
            // (no receiver: the state read at start stays)
        }
    }

    /** Colours of the playing cover's wash ({@link AlbumTint#pick}: point, sub); null without a song. */
    static volatile int[] wash;

    /** The playing cover's colours changed (null: no cover). */
    static void setWash(int[] pal) {
        wash = pal == null ? null : AlbumTint.pick(pal);
    }

    /** Wash strength (alpha of the cover's colour at its brightest corner). */
    static final float WASH_DARK = 0.30f, WASH_LIGHT = 0.20f;
    /**
     * Grain. (User 2026-12-02: 1.6dp unfiltered square cells read as a cheap marble; now a soft film grain.)
     * User 2026-12-02 ("FROSTED GLASS 구현법 검색좀 해봐"): the usual recipe (Windows acrylic, Haze) is blur, a
     * translucent tint and a noise texture at its own resolution (never scaled up) at a few percent opacity. So one
     * texel per screen pixel; the samples peak at about 5% and average about 2%.
     */
    static final int GRAIN_MAX_A = 13;
    /** Grain strength (alpha of the grain layer). */
    static final float GRAIN_DARK = 1f, GRAIN_LIGHT = 0.8f;
    /** Saturation of what shows through the blur (a blur alone greys colours out; One UI and acrylic lift it). */
    static final float BLUR_SATURATION = 1.25f;

    private static Bitmap grainBmp;

    /**
     * A tileable patch of film grain: Gaussian noise softened by a small Gaussian kernel (wrapping, so the tile has no
     * seam), each sample a little lighter or darker by its value (fixed seed, so it never shimmers).
     */
    static Bitmap grain() {
        if (grainBmp == null) {
            int n = 128;
            float[] v = new float[n * n];
            java.util.Random rnd = new java.util.Random(0x51CE);
            for (int i = 0; i < v.length; i++) v[i] = (float) rnd.nextGaussian();
            // 3x3 Gaussian (1 2 1 / 2 4 2 / 1 2 1): soft round grains instead of single pixels
            float[] o = new float[n * n];
            int[] k = {1, 2, 1};
            double sq = 0;
            for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
                float t = 0;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++)
                    t += k[dy + 1] * k[dx + 1] * v[((y + dy + n) % n) * n + (x + dx + n) % n];
                o[y * n + x] = t / 16f;
                sq += (t / 16f) * (t / 16f);
            }
            float sd = (float) Math.sqrt(sq / o.length);
            int[] px = new int[n * n];
            for (int i = 0; i < px.length; i++) {
                float z = o[i] / sd;
                int a = Math.min(GRAIN_MAX_A, Math.round(Math.abs(z) * GRAIN_MAX_A / 2.5f));
                px[i] = (a << 24) | (z > 0 ? 0xFFFFFF : 0x000000);
            }
            grainBmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
        }
        return grainBmp;
    }

    /** Container whose drawing is mirrored into a RenderNode so glass can sample it. */
    static final class Backdrop extends FrameLayout {
        final RenderNode node = new RenderNode("backdrop");
        boolean recorded;

        Backdrop(Context c) { super(c); watchPowerSave(c); }

        @Override public void draw(Canvas canvas) {
            if (!canvas.isHardwareAccelerated()) { super.draw(canvas); recorded = false; return; }
            node.setPosition(0, 0, getWidth(), getHeight());
            long t0 = FrameStats.begin("page");
            RecordingCanvas rc = node.beginRecording(getWidth(), getHeight());
            try {
                super.draw(rc);
            } finally {
                node.endRecording();
                FrameStats.end("page", t0);
            }
            recorded = true;
            canvas.drawRenderNode(node);
        }
    }

    /** One glass surface made of up to three rounded rects (smooth-unioned). Coordinates are view-local. */
    static final class Surface {
        final RectF a = new RectF(), b = new RectF(), c = new RectF();
        float ra, rb, rc;
        float blurDp = 14f;
        /** Extra room around the shapes sampled from the backdrop, so the blur has real content at the edges. */
        float padDp = 9f;
        int tint = Ui.glassTint();
        /** Use {@link #tint} as given (a dark card over a light backdrop), not the theme's frosted glass colour. */
        boolean rawTint;
        float alpha = 1f;
        /** Optional node (in host-local coordinates) composited over the backdrop before the blur. */
        RenderNode extra;

        private final RenderNode node = new RenderNode("glass");
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint texture = new Paint();
        private final Matrix texM = new Matrix();
        private BitmapShader grainShader;
        private RadialGradient washA, washB;
        private int washAC, washBC;
        /** Grain and the cover's wash inside (false: a plain frost, e.g. a surface too small to show them). */
        boolean textured = true;
        private final Path path = new Path();
        private final RectF tmp = new RectF();
        private float lastBlur = -1;
        private RenderEffect blurEffect;
        int strokeColor = Ui.glassStroke();
        float shadowAlpha = 0.16f;

        Surface() {
            stroke.setStyle(Paint.Style.STROKE);
            texture.setFilterBitmap(false);   // (drawn one texel per pixel: nothing to filter)
            stroke.setStrokeWidth(Math.max(1f, Ui.dpf(0.6f)));
        }

        void shapes(RectF ra0, float r0, RectF rb0, float r1, RectF rc0, float r2) {
            a.set(ra0); ra = r0;
            if (rb0 != null) { b.set(rb0); rb = r1; } else b.setEmpty();
            if (rc0 != null) { c.set(rc0); rc = r2; } else c.setEmpty();
        }

        Path outline() {
            path.reset();
            if (!a.isEmpty()) path.addRoundRect(a, Math.min(ra, a.height() / 2), Math.min(ra, a.height() / 2), Path.Direction.CW);
            if (!b.isEmpty()) path.addRoundRect(b, Math.min(rb, b.height() / 2), Math.min(rb, b.height() / 2), Path.Direction.CW);
            if (!c.isEmpty()) path.addRoundRect(c, Math.min(rc, c.height() / 2), Math.min(rc, c.height() / 2), Path.Direction.CW);
            return path;
        }

        /** Draws the glass. {@code host} is the view whose canvas we draw into; {@code backdrop} supplies content. */
        void draw(Canvas canvas, View host, Backdrop backdrop) {
            if (alpha <= 0.001f || a.isEmpty()) return;
            outline();
            // soft drop shadow underneath (hidden inside because glass output is opaque there)
            if (shadowAlpha > 0) {
                fill.setColor(0x01FFFFFF);
                fill.setShadowLayer(Ui.dpf(14), 0, Ui.dpf(4), Ui.alpha(0xFF000000, shadowAlpha * alpha * (Ui.dark ? 2.2f : 1f)));
                canvas.drawPath(path, fill);
                fill.clearShadowLayer();
            }
            // a surface frosts the page (backdrop) and/or its own host content (extra), e.g. a slider thumb over its track
            boolean hw = canvas.isHardwareAccelerated() && Ui.glass && !powerSave
                    && ((backdrop != null && backdrop.recorded) || extra != null);
            if (hw) {
                float pad = Ui.dpf(blurDp) * 2f + Ui.dpf(padDp);
                tmp.set(a);
                if (!b.isEmpty()) tmp.union(b);
                if (!c.isEmpty()) tmp.union(c);
                float[] off = backdrop != null ? offsetIn(host, backdrop) : new float[]{0f, 0f};
                float ds = 1f / Design.BLUR_DOWNSAMPLE;
                float ox = tmp.left - pad, oy = tmp.top - pad;
                // the node (and the layer the blur renders into) is a quarter of the size on each side
                int w = (int) Math.ceil((tmp.width() + pad * 2) * ds), h = (int) Math.ceil((tmp.height() + pad * 2) * ds);
                node.setPosition(0, 0, Math.max(1, w), Math.max(1, h));
                RenderEffect fx = null;
                // frosted: a wide smooth blur under a clean tint (One UI's blur surfaces), nothing optical on top
                float br = Ui.dpf(Math.max(blurDp, 22f)) * ds;
                if (br > 0.5f) {
                    if (br != lastBlur || blurEffect == null) {
                        android.graphics.ColorMatrix sat = new android.graphics.ColorMatrix();
                        sat.setSaturation(BLUR_SATURATION);
                        blurEffect = RenderEffect.createChainEffect(
                                RenderEffect.createColorFilterEffect(new android.graphics.ColorMatrixColorFilter(sat)),
                                RenderEffect.createBlurEffect(br, br, Shader.TileMode.CLAMP));
                        lastBlur = br;
                    }
                    fx = blurEffect;
                }
                node.setRenderEffect(fx);
                RecordingCanvas rc = node.beginRecording(Math.max(1, w), Math.max(1, h));
                try {
                    rc.scale(ds, ds);
                    rc.translate(-ox, -oy);
                    if (backdrop != null && backdrop.recorded) {
                        rc.save();
                        rc.translate(-off[0], -off[1]);
                        rc.drawRenderNode(backdrop.node);
                        rc.restore();
                    }
                    if (extra != null) rc.drawRenderNode(extra);
                } finally {
                    node.endRecording();
                }
                canvas.save();
                canvas.clipPath(path);
                canvas.translate(ox, oy);
                canvas.scale(Design.BLUR_DOWNSAMPLE, Design.BLUR_DOWNSAMPLE);
                node.setAlpha(alpha);
                canvas.drawRenderNode(node);
                canvas.restore();
                fill.setColor(Ui.alpha(rawTint ? tint : Ui.gTint(tint), alpha));
                canvas.drawPath(path, fill);
            } else {
                // (One UI's non-blur surfaces: the frost colour, nearly opaque)
                int base = rawTint ? (tint | 0xFF000000) : Ui.mix(Ui.bg(), tint | 0xFF000000, 0.55f);
                fill.setColor(Ui.alpha(base, Design.NON_BLUR_LG * alpha));
                canvas.drawPath(path, fill);
            }
            if (textured) drawTexture(canvas);
            // (user 2026-12-02: a light rim reads as Apple's glass: the dark theme has none, the light theme keeps One
            // UI's faint dark hairline)
            if (strokeColor != 0 && !Ui.dark) {
                // One UI hairline around a floating surface; no top highlight (that read as liquid glass)
                stroke.setShader(null);
                stroke.setStrokeWidth(Math.max(1f, Ui.dpf(Design.HAIRLINE_DP)));
                stroke.setColor(Ui.alpha(Ui.gStroke(), alpha));
                canvas.drawPath(path, stroke);
            }
        }

        /** The cover's colours washed from two corners, then the grain, both inside the outline. */
        private void drawTexture(Canvas canvas) {
            tmp.set(a);
            if (!b.isEmpty()) tmp.union(b);
            if (!c.isEmpty()) tmp.union(c);
            if (tmp.width() < 2f || tmp.height() < 2f) return;
            int sv = canvas.save();
            canvas.clipPath(path);
            int[] wc = wash;
            if (wc != null && wc.length >= 2) {
                float wa = (Ui.dark ? WASH_DARK : WASH_LIGHT) * alpha;
                float rad = Math.max(tmp.width(), tmp.height());
                if (washA == null || washAC != wc[0]) {
                    washA = new RadialGradient(0, 0, 1f, new int[]{wc[0] | 0xFF000000, wc[0] & 0xFFFFFF}, null, Shader.TileMode.CLAMP);
                    washAC = wc[0];
                }
                if (washB == null || washBC != wc[1]) {
                    washB = new RadialGradient(0, 0, 1f, new int[]{wc[1] | 0xFF000000, wc[1] & 0xFFFFFF}, null, Shader.TileMode.CLAMP);
                    washBC = wc[1];
                }
                // point colour from the bottom left, the second colour from the top right
                texM.setScale(rad * 0.95f, rad * 0.95f);
                texM.postTranslate(tmp.left + tmp.width() * 0.12f, tmp.bottom);
                washA.setLocalMatrix(texM);
                texture.setShader(washA);
                texture.setAlpha(Math.round(255 * wa));
                canvas.drawRect(tmp, texture);
                texM.setScale(rad * 0.8f, rad * 0.8f);
                texM.postTranslate(tmp.right - tmp.width() * 0.1f, tmp.top);
                washB.setLocalMatrix(texM);
                texture.setShader(washB);
                texture.setAlpha(Math.round(255 * wa * 0.75f));
                canvas.drawRect(tmp, texture);
            }
            // film grain at the screen's own resolution (never scaled up into visible cells)
            if (grainShader == null) grainShader = new BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            texture.setShader(grainShader);
            texture.setAlpha(Math.round(255 * (Ui.dark ? GRAIN_DARK : GRAIN_LIGHT) * alpha));
            canvas.drawRect(tmp, texture);
            texture.setShader(null);
            canvas.restoreToCount(sv);
        }
    }

    /** Offset of {@code v}'s origin inside {@code backdrop}, accounting for translations and scrolls. */
    static float[] offsetIn(View v, View backdrop) {
        float[] a = abs(v), b = abs(backdrop);
        return new float[]{a[0] - b[0], a[1] - b[1]};
    }

    static float[] abs(View v) {
        float x = 0, y = 0;
        View cur = v;
        while (cur != null) {
            x += cur.getLeft() + cur.getTranslationX();
            y += cur.getTop() + cur.getTranslationY();
            ViewParent p = cur.getParent();
            if (!(p instanceof View)) break;
            View pv = (View) p;
            x -= pv.getScrollX();
            y -= pv.getScrollY();
            cur = pv;
        }
        return new float[]{x, y};
    }
}
