package com.oneuibook.prism;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;

/**
 * glass rendering.
 * <p>
 * {@link Backdrop} records everything behind the floating chrome into a {@link RenderNode}. Each glass
 * element re-draws that node blurred and clipped to its rounded shape, under a clean frosted tint (the G look;
 * round 2 removed the A style's AGSL refraction). Falls back to a flat frosted fill.
 */
final class Glass {
    private Glass() {}

    /** Hardware glass paths that sample other content through a node (API 33+, false in tests that check the fallback). */
    static boolean shadersOk = Build.VERSION.SDK_INT >= 33;

    /** Container whose drawing is mirrored into a RenderNode so glass can sample it. */
    static final class Backdrop extends FrameLayout {
        final RenderNode node = new RenderNode("backdrop");
        boolean recorded;

        Backdrop(Context c) { super(c); }

        @Override public void draw(Canvas canvas) {
            if (!canvas.isHardwareAccelerated()) { super.draw(canvas); recorded = false; return; }
            node.setPosition(0, 0, getWidth(), getHeight());
            RecordingCanvas rc = node.beginRecording(getWidth(), getHeight());
            try {
                super.draw(rc);
            } finally {
                node.endRecording();
            }
            recorded = true;
            canvas.drawRenderNode(node);
        }
    }

    /** One glass surface made of up to three rounded rects (smooth-unioned). Coordinates are view-local. */
    static final class Surface {
        final RectF a = new RectF(), b = new RectF(), c = new RectF();
        float ra, rb, rc;
        float smoothK;
        float blurDp = 14f;
        float refractDp = 9f, edgeDp = 16f, chroma = 0.0f, rim = 0.18f;
        float mag = 1f, magX, magY;
        // edgeDark / shadow keep glass visible even over a pure-white page
        float outerDp = 5f, outerRefractDp = 5f, edgeDark = 0.32f, vibrance = 1.25f;
        float lightX = -0.45f, lightY = -0.89f;
        /** Touch glow in host-local px; strength 0 = off. */
        float pressX, pressY, pressR, pressAmt;
        int tint = Ui.glassTint();
        float alpha = 1f;
        boolean blur = true;
        /** Optional node (in host-local coordinates) composited over the backdrop before refraction. */
        RenderNode extra;

        private final RenderNode node = new RenderNode("glass");
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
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
            // a surface may refract the page (backdrop) and/or its own host content (extra), e.g. a slider thumb over its track
            boolean hw = canvas.isHardwareAccelerated() && Ui.glass && ((backdrop != null && backdrop.recorded) || extra != null);
            if (hw) {
                float pad = Ui.dpf(blurDp) * 2f + Ui.dpf(refractDp);
                tmp.set(a);
                if (!b.isEmpty()) tmp.union(b);
                if (!c.isEmpty()) tmp.union(c);
                float[] off = backdrop != null ? offsetIn(host, backdrop) : new float[]{0f, 0f};
                int w = (int) Math.ceil(tmp.width() + pad * 2), h = (int) Math.ceil(tmp.height() + pad * 2);
                float ox = tmp.left - pad, oy = tmp.top - pad;
                node.setPosition(0, 0, w, h);
                RenderEffect fx = null;
                // no refraction, rim or lens: a One UI 9.5 frosted translucent pill (smooth blur + clean tint)
                float br = Ui.dpf(Math.max(blurDp, 22f));
                if (br > 0.5f) {
                    if (br != lastBlur || blurEffect == null) {
                        blurEffect = RenderEffect.createBlurEffect(br, br, Shader.TileMode.CLAMP);
                        lastBlur = br;
                    }
                    fx = blurEffect;
                }
                node.setRenderEffect(fx);
                RecordingCanvas rc = node.beginRecording(w, h);
                try {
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
                node.setAlpha(alpha);
                canvas.drawRenderNode(node);
                canvas.restore();
                fill.setColor(Ui.alpha(Ui.gTint(tint), alpha));
                canvas.drawPath(path, fill);
            } else {
                int base = Ui.mix(Ui.bg(), tint | 0xFF000000, 0.55f);
                fill.setColor(Ui.alpha(base, 0.96f * alpha));
                canvas.drawPath(path, fill);
            }
            if (strokeColor != 0) {
                // One UI 9.x blur component outline: subtle neutral border + top-to-bottom specular gradient highlight
                stroke.setShader(null);
                stroke.setStrokeWidth(Math.max(1f, Ui.dpf(0.75f)));
                stroke.setColor(Ui.alpha(Ui.gStroke(), alpha));
                canvas.drawPath(path, stroke);
                tmp.set(a);
                if (!b.isEmpty()) tmp.union(b);
                if (!c.isEmpty()) tmp.union(c);
                stroke.setStrokeWidth(Math.max(1.2f, Ui.dpf(1.1f)));
                stroke.setShader(new android.graphics.LinearGradient(0, tmp.top, 0, tmp.bottom,
                        Ui.alpha(Ui.gOutlineTop(), alpha), 0x00FFFFFF, Shader.TileMode.CLAMP));
                canvas.drawPath(path, stroke);
                stroke.setShader(null);
                stroke.setStrokeWidth(Math.max(1f, Ui.dpf(0.6f)));
            }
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
