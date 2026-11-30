package com.oneuibook.prism;

import android.graphics.Bitmap;
import android.graphics.Rect;

/**
 * Smooth CPU blur for the player's cached pictures (the cover's reflection, the status-bar wash, the moving background,
 * the side gutters): the picture is scaled down in halving steps with filtering to a moderate size (96-256px wide, not a
 * few dozen pixels, so nothing shows as blocks when it is drawn large again), then blurred with three passes of a
 * separable box blur (close to a Gaussian), with ordered dithering against banding. Built once per picture, size and
 * setting by the callers and kept; never per frame. Software only (no RenderEffect), so tests can see the result.
 */
final class Blur {
    private Blur() {}

    /** Width of the small copy for a crop {@code cropW} pixels wide: a quarter of it, 96 to 256px. */
    static int outW(int cropW) { return Math.max(96, Math.min(256, cropW / 4)); }

    /**
     * {@code crop} of {@code src} scaled to {@code outW} wide (height in proportion), in halving steps while it is more
     * than twice that, each with filtering (one big step would skip source pixels and alias).
     */
    static Bitmap downscale(Bitmap src, Rect crop, int outW) {
        int cw = Math.max(1, crop.width()), ch = Math.max(1, crop.height());
        int outH = Math.max(1, Math.round(outW * ch / (float) cw));
        Bitmap b = crop.left == 0 && crop.top == 0 && cw == src.getWidth() && ch == src.getHeight()
                ? src : Bitmap.createBitmap(src, crop.left, crop.top, cw, ch);
        while (b.getWidth() > 2 * outW && b.getHeight() > 2 * outH) {
            b = Bitmap.createScaledBitmap(b, Math.max(outW, b.getWidth() / 2), Math.max(outH, b.getHeight() / 2), true);
        }
        Bitmap out = Bitmap.createScaledBitmap(b, outW, outH, true);
        // (createScaledBitmap hands back its source when the size is already right: never return the caller's picture)
        return out == src ? src.copy(Bitmap.Config.ARGB_8888, true) : out;
    }

    /**
     * Three passes of a separable box blur of radius {@code r} (horizontal, then vertical, each pass), clamped at the
     * edges (so the edges do not darken), on premultiplied channels kept with 8 extra bits; about a Gaussian with
     * sigma ~ r. {@code px} holds ARGB colours as {@link Bitmap#getPixels} gives them.
     */
    static void box3(int[] px, int w, int h, int r) {
        if (r < 1 || w < 1 || h < 1) return;
        int n = w * h;
        int[][] ch = new int[4][n];
        for (int i = 0; i < n; i++) {
            int c = px[i], a = c >>> 24;
            ch[0][i] = a << 8;
            ch[1][i] = ((c >> 16) & 0xFF) * a;   // premultiplied (c * a), alpha kept as a * 256
            ch[2][i] = ((c >> 8) & 0xFF) * a;
            ch[3][i] = (c & 0xFF) * a;
        }
        int[] tmp = new int[n];
        for (int[] p : ch) {
            for (int pass = 0; pass < 3; pass++) {
                boxH(p, tmp, w, h, r);
                boxV(tmp, p, w, h, r);
            }
        }
        for (int i = 0; i < n; i++) {
            int a16 = ch[0][i], a = Math.min(255, (a16 + 128) >> 8);
            int rr = 0, gg = 0, bb = 0;
            if (a16 > 0) {
                // un-premultiply: a channel is c * a and alpha a * 256, so c = 256 * channel / alpha
                float k = 256f / a16;
                rr = Math.min(255, Math.round(ch[1][i] * k));
                gg = Math.min(255, Math.round(ch[2][i] * k));
                bb = Math.min(255, Math.round(ch[3][i] * k));
            }
            px[i] = (a << 24) | (rr << 16) | (gg << 8) | bb;
        }
    }

    private static void boxH(int[] src, int[] dst, int w, int h, int r) {
        int div = 2 * r + 1, half = div / 2;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            long sum = 0;
            for (int i = -r; i <= r; i++) sum += src[row + Math.max(0, Math.min(w - 1, i))];
            for (int x = 0; x < w; x++) {
                dst[row + x] = (int) ((sum + half) / div);
                sum += src[row + Math.min(w - 1, x + r + 1)] - src[row + Math.max(0, x - r)];
            }
        }
    }

    private static void boxV(int[] src, int[] dst, int w, int h, int r) {
        int div = 2 * r + 1, half = div / 2;
        for (int x = 0; x < w; x++) {
            long sum = 0;
            for (int i = -r; i <= r; i++) sum += src[Math.max(0, Math.min(h - 1, i)) * w + x];
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = (int) ((sum + half) / div);
                sum += src[Math.min(h - 1, y + r + 1) * w + x] - src[Math.max(0, y - r) * w + x];
            }
        }
    }

    /** A blurred copy of {@code small} (radius {@code r}, see {@link #box3}). */
    static Bitmap blurred(Bitmap small, int r) {
        int w = small.getWidth(), h = small.getHeight();
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        box3(px, w, h, r);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    /** +-1 step of ordered (4x4 Bayer) noise on the colour channels of {@code px} ({@code w} wide), against banding. */
    static void dither(int[] px, int w) {
        for (int i = 0; i < px.length; i++) {
            int x = i % w, y = i / w;
            int d = Math.round((BAYER[(y & 3) * 4 + (x & 3)] - 7.5f) / 7.5f);
            if (d == 0) continue;
            int c = px[i];
            int r = Math.max(0, Math.min(255, ((c >> 16) & 0xFF) + d));
            int g = Math.max(0, Math.min(255, ((c >> 8) & 0xFF) + d));
            int b = Math.max(0, Math.min(255, (c & 0xFF) + d));
            px[i] = (c & 0xFF000000) | (r << 16) | (g << 8) | b;
        }
    }

    /**
     * {@code levels} (same size, increasingly blurred) blended row by row from the top down, so the blur grows smoothly:
     * {@code stops} holds, for each level after the first, where (as a share of the height) the blend into it starts and
     * where it is complete: {start1, end1, start2, end2, ...}, smoothstep in between. Returns the colours.
     */
    static int[] ramp(int[][] levels, int w, int h, float[] stops) {
        int[] out = levels[0].clone();
        for (int y = 0; y < h; y++) {
            float t = h <= 1 ? 0f : y / (float) (h - 1);
            int row = y * w;
            for (int l = 1; l < levels.length; l++) {
                float s0 = stops[(l - 1) * 2], s1 = stops[(l - 1) * 2 + 1];
                float u = s1 <= s0 ? (t >= s1 ? 1f : 0f) : Math.max(0f, Math.min(1f, (t - s0) / (s1 - s0)));
                u = u * u * (3f - 2f * u);
                if (u <= 0f) continue;
                int[] lv = levels[l];
                for (int x = 0; x < w; x++) out[row + x] = mix(out[row + x], lv[row + x], u);
            }
        }
        return out;
    }

    /** {@link #ramp} on bitmaps: light, then mid, then deep. */
    static Bitmap ramp(Bitmap light, Bitmap mid, Bitmap deep, float[] stops) {
        int w = light.getWidth(), h = light.getHeight();
        int[][] lv = new int[3][w * h];
        light.getPixels(lv[0], 0, w, 0, 0, w, h);
        mid.getPixels(lv[1], 0, w, 0, 0, w, h);
        deep.getPixels(lv[2], 0, w, 0, 0, w, h);
        int[] px = ramp(lv, w, h, stops);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    static int mix(int a, int b, float t) {
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    /**
     * A blur that grows row by row (U1 4.2): row {@code y} of {@code px} ({@code w} x {@code h}) is blurred with radius
     * {@code r[y]} (pixels, any fraction). Built from copies blurred with whole radii 0, 1, 2, 3, 5, 8, ... up to the
     * largest asked for (at least 6 of them when it is large enough), each row mixed from the two copies around its radius,
     * so the blur grows without steps. Only two copies are held at a time. Returns the colours.
     */
    static int[] progressive(int[] px, int w, int h, float[] r) {
        float rMax = 0f;
        for (float v : r) rMax = Math.max(rMax, v);
        int[] out = px.clone();
        if (rMax <= 0.01f) return out;
        int[] radii = levelRadii(rMax);
        int[] prev = px;
        for (int l = 1; l < radii.length; l++) {
            int r0 = radii[l - 1], r1 = radii[l];
            int[] cur = px.clone();
            box3(cur, w, h, r1);
            for (int y = 0; y < h; y++) {
                float ry = r[y];
                // (the last copy also takes every row past its radius)
                if (ry <= r0 || (ry > r1 && l < radii.length - 1)) continue;
                float u = Math.min(1f, (ry - r0) / (float) (r1 - r0));
                int row = y * w;
                for (int x = 0; x < w; x++) out[row + x] = mix(prev[row + x], cur[row + x], u);
            }
            prev = cur;
        }
        return out;
    }

    /** Whole radii from 0 up to (at least) {@code rMax}: 0, 1, 2, 3, then growing by half each time. */
    static int[] levelRadii(float rMax) {
        java.util.List<Integer> l = new java.util.ArrayList<>();
        l.add(0);
        int r = 1;
        while (true) {
            l.add(r);
            if (r >= rMax) break;
            r = r < 3 ? r + 1 : Math.round(r * 1.5f);
        }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }

    /** {@code px} ({@code w} x {@code h}) upside down. */
    static int[] flipped(int[] px, int w, int h) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) System.arraycopy(px, y * w, out, (h - 1 - y) * w, w);
        return out;
    }

    /** A soft copy of the whole picture: {@link #outW}-ish (here {@code outW}) wide, radius {@code r}, dithered. */
    static Bitmap soft(Bitmap src, int outW, int r) {
        Bitmap small = downscale(src, new Rect(0, 0, src.getWidth(), src.getHeight()), outW);
        int w = small.getWidth(), h = small.getHeight();
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        box3(px, w, h, r);
        dither(px, w);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }
}
