package com.oneuibook.prism;

import android.content.Context;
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
 * no light rim in the dark theme (only the light theme's dark hairline stays), and a soft gradient of the playing
 * cover's colours ({@link #setWash}) washed through every surface. (The grain asked for then was taken out again the
 * same day: "플래토 그레인 효과 뺘 그냥 이상해".)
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
        if (pal == null) { wash = null; return; }
        int[] w = AlbumTint.pick(pal);
        for (int i = 0; i < w.length; i++) w[i] = washColour(w[i]);
        wash = w;
    }

    /**
     * A cover colour made to show in the wash (user 2026-12-02, approved: the approach read from Morphe's glass, values
     * only): saturation held to 0.48-0.88 and brightness to 0.58-0.88, so a dark or muddy cover still tints the glass; a
     * grey stays grey.
     */
    static int washColour(int c) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(c, hsv);
        if (hsv[1] >= 0.12f) hsv[1] = Ui.clamp(hsv[1], 0.48f, 0.88f);
        hsv[2] = Ui.clamp(hsv[2], 0.58f, 0.88f);
        return android.graphics.Color.HSVToColor(hsv);
    }

    /**
     * Saturation and brightness lift (added to each of R, G, B, out of 255) of what shows through the blur: a blur alone
     * greys colours out. (User 2026-12-02, approved: Morphe's glass values, 1.5x and +15; was 1.25x.)
     */
    static final float BLUR_SATURATION = 1.5f, BLUR_LIFT = 15f;

    /**
     * Android 12 and 13 can crash re-rendering a blur RenderEffect on a surface that moves (the reason Morphe keeps its
     * in-app blur to Android 14+): there, a {@link Surface#moving} surface gets the flat fill instead.
     */
    static boolean movingBlurOk = Build.VERSION.SDK_INT >= 34;

    /** Wash strength (alpha of the cover's colour at its brightest corner). */
    static final float WASH_DARK = 0.30f, WASH_LIGHT = 0.20f;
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
        private RadialGradient washA, washB;
        private int washAC, washBC;
        /** It moves or morphs (bars, menus, the player's panels): no blur on Android 12 and 13 ({@link #movingBlurOk}). */
        boolean moving;
        /** How strong the cover's wash is here, times {@link #WASH_DARK} / {@link #WASH_LIGHT} (the plateau: stronger). */
        float washScale = 1f;
        /** The cover's wash inside (false: a plain frost). */
        boolean textured = true;
        private final Path path = new Path();
        private final RectF tmp = new RectF();
        private float lastBlur = -1;
        private RenderEffect blurEffect;
        int strokeColor = Ui.glassStroke();
        float shadowAlpha = 0.16f;

        Surface() {
            stroke.setStyle(Paint.Style.STROKE);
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
            boolean hw = canvas.isHardwareAccelerated() && Ui.glass && !powerSave && (!moving || movingBlurOk)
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
                        sat.postConcat(new android.graphics.ColorMatrix(new float[]{
                                1, 0, 0, 0, BLUR_LIFT,
                                0, 1, 0, 0, BLUR_LIFT,
                                0, 0, 1, 0, BLUR_LIFT,
                                0, 0, 0, 1, 0}));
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

        /**
         * The cover's colours washed from two corners, inside the outline. (User 2026-12-02, "플래토 그레인 효과 뺘 그냥
         * 이상해": no grain on any glass; the frost is blur, tint and this wash only.)
         */
        private void drawTexture(Canvas canvas) {
            tmp.set(a);
            if (!b.isEmpty()) tmp.union(b);
            if (!c.isEmpty()) tmp.union(c);
            if (tmp.width() < 2f || tmp.height() < 2f) return;
            int sv = canvas.save();
            canvas.clipPath(path);
            int[] wc = wash;
            if (wc != null && wc.length >= 2) {
                float wa = Math.min(0.85f, (Ui.dark ? WASH_DARK : WASH_LIGHT) * washScale) * alpha;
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
