package com.oneuibook.prism;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Card / row / chip builders shared by the pages. */
final class Widgets {
    private Widgets() {}

    static final LinearLayout.LayoutParams MW = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

    /** Generic list entity (playlist / album / artist / track / custom). */
    static final class Item {
        String type, id, uri, title, subtitle, caption, image, contextUri;
        int count = -1;
        int icon;
        int color;
        JSONObject raw;
        Runnable action;
        /** Set for on-device songs (no Spotify JSON). */
        Player.Track track;

        static Item of(JSONObject o) {
            if (o == null) return null;
            Item i = new Item();
            i.raw = o;
            i.type = o.optString("type");
            i.id = o.optString("id");
            i.uri = o.optString("uri");
            if ((i.id == null || i.id.isEmpty()) && i.uri != null && i.uri.startsWith("spotify:")) {
                String[] parts = i.uri.split(":");
                if (parts.length >= 3) {
                    if (i.type == null || i.type.isEmpty()) i.type = parts[1];
                    i.id = parts[2];
                }
            }
            if ((i.uri == null || i.uri.isEmpty()) && i.id != null && !i.id.isEmpty() && i.type != null && !i.type.isEmpty()) {
                i.uri = "spotify:" + i.type + ":" + i.id;
            }
            i.title = o.optString("name");
            i.image = Spotify.image(o, 300);
            switch (i.type) {
                case "playlist": {
                    JSONObject ow = o.optJSONObject("owner");
                    String desc = android.text.Html.fromHtml(o.optString("description", ""), 0).toString();
                    i.subtitle = desc.length() > 0 ? desc : (ow == null ? "" : ow.optString("display_name"));
                    i.count = Spotify.total(o);
                    break;
                }
                case "album":
                    i.subtitle = Spotify.artists(o);
                    i.count = o.optInt("total_tracks", -1);
                    break;
                case "artist":
                    i.subtitle = "";
                    break;
                case "track":
                    i.subtitle = Spotify.artists(o);
                    break;
                case "episode":
                case "chapter": {
                    // podcast episode / audiobook chapter (F1 #25): the show's name, else its date
                    JSONObject sh = o.optJSONObject("show");
                    if (sh == null) sh = o.optJSONObject("audiobook");
                    String a = Spotify.artists(o);
                    i.subtitle = sh != null ? sh.optString("name") : !a.isEmpty() ? a : o.optString("release_date", "");
                    break;
                }
                case "show":
                    i.subtitle = o.optString("publisher", "");
                    break;
                case "audiobook": {
                    JSONArray au = o.optJSONArray("authors");
                    StringBuilder b = new StringBuilder();
                    for (int k = 0; au != null && k < au.length(); k++) {
                        String n = au.optJSONObject(k) == null ? "" : au.optJSONObject(k).optString("name");
                        if (n.isEmpty()) continue;
                        if (b.length() > 0) b.append(", ");
                        b.append(n);
                    }
                    i.subtitle = b.length() > 0 ? b.toString() : o.optString("publisher", "");
                    break;
                }
            }
            return i;
        }
    }

    static TextView section(Context c, String title) {
        TextView t = Ui.text(c, title, 20.5f, Ui.bold, Ui.text());
        t.setLetterSpacing(-0.022f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int side = Ui.dp(22);
        lp.setMargins(side, Ui.dp(28), side, Ui.dp(14));
        t.setLayoutParams(lp);
        return t;
    }

    static TextView caption(Context c, String text) {
        TextView t = Ui.text(c, text, 13, Ui.regular, Ui.text2());
        t.setSingleLine(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int side = Ui.dp(24);
        lp.setMargins(side, Ui.dp(8), side, Ui.dp(12));
        t.setLayoutParams(lp);
        return t;
    }

    /** Horizontal rail: returns the inner LinearLayout (already wrapped in a scroller added to parent). */
    static LinearLayout rail(LinearLayout parent, int spacingDp) {
        int gap = spacingDp + 4;
        int pad = 20;
        HorizontalScrollView hs = new HorizontalScrollView(parent.getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.setClipToPadding(false);
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.dp(pad), 0, Ui.dp(Math.max(4, pad - gap)), 0);
        hs.addView(row);
        parent.addView(hs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setTag(gap);
        return row;
    }

    private static LinearLayout.LayoutParams railLp(LinearLayout row, int w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Ui.dp(row.getTag() instanceof Integer ? (Integer) row.getTag() : 8);
        return lp;
    }

    /** Card sizes: poster ~58% of the width, squares ~38%. */
    /** Width pages can actually use: the screen minus the tablet sidebar's inset. */
    static int contentW(MainActivity m) { return Ui.screenW - (m == null ? 0 : m.contentInsetPx()); }

    /** Never taller than ~40% of the screen: on short-and-wide screens (unfolded foldable, landscape tablet) the rows below stay in view. */
    static int posterW() {
        boolean desktopTablet = Ui.screenW / Ui.density >= 840f;
        // (user 2026-12-01, "홈화면 ... 조금 작게": about two and a half cards in view on a phone, was under two)
        float ratioW = Ui.cover() ? 0.42f : (desktopTablet ? 0.27f : 0.46f);
        int capW = desktopTablet ? Ui.dp(200) : Ui.dp(240);
        return Math.min((int) (Ui.screenH * 0.40f / 1.33f), Math.min(capW, (int) (Math.min(Ui.screenW, Ui.dp(760)) * ratioW)));
    }
    static int squareDp() {
        boolean desktopTablet = Ui.screenW / Ui.density >= 840f;
        float ratioW = Ui.cover() ? 0.36f : (desktopTablet ? 0.22f : 0.38f);
        int capDp = desktopTablet ? 156 : 184;
        return (int) (Math.min(Ui.screenH * 0.25f, Math.min(Ui.dp(capDp), Math.min(Ui.screenW, Ui.dp(760)) * ratioW)) / Ui.density);
    }

    /** Small song tiles on home (about three and a half across a phone page). */
    static int smallSquareDp() {
        return Math.max(96, Math.round(squareDp() * 0.72f));
    }

    /** Tall poster card with cinematic multi-stop bottom gradient, translucent date pill, and crisp rim (home "greeting" row). */
    static View posterCard(Context c, Item it, View.OnClickListener click) {
        int w = posterW(), h = (int) (w * (Ui.cover() ? 1.08f : 1.30f));
        float rad = 24f;
        FrameLayout f = new FrameLayout(c);
        f.setElevation(Ui.dpf(Ui.dark ? 2f : 4f));
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dpf(rad));
            }
        });
        f.setClipToOutline(true);
        Img.ArtView art = new Img.ArtView(c, rad);
        art.setUrl(it.raw != null ? Spotify.image(it.raw, 640) : it.image);
        f.addView(art, new FrameLayout.LayoutParams(w, h));
        View shade = new View(c) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF r = new RectF();
            @Override protected void onDraw(Canvas cv) {
                float radPx = Ui.dpf(rad);
                p.setShader(new LinearGradient(0, getHeight() * 0.38f, 0, getHeight(),
                        new int[]{0x00000000, 0x1A000000, 0x70000000, 0xBF000000},
                        new float[]{0f, 0.36f, 0.72f, 1f}, Shader.TileMode.CLAMP));
                r.set(0, 0, getWidth(), getHeight());
                cv.drawRoundRect(r, radPx, radPx, p);
                rim.setStyle(Paint.Style.STROKE);
                rim.setStrokeWidth(Math.max(1f, Ui.dpf(0.85f)));
                rim.setColor(0x2EFFFFFF);
                float half = rim.getStrokeWidth() * 0.5f;
                r.inset(half, half);
                cv.drawRoundRect(r, Math.max(0f, radPx - half), Math.max(0f, radPx - half), rim);
            }
        };
        f.addView(shade, new FrameLayout.LayoutParams(w, h));
        LinearLayout txt = new LinearLayout(c);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(Ui.dp(15), 0, Ui.dp(14), Ui.dp(15));
        if (it.caption != null && !it.caption.isEmpty()) {
            LinearLayout capRow = new LinearLayout(c);
            capRow.setGravity(Gravity.CENTER_VERTICAL);
            capRow.setPadding(Ui.dp(8), Ui.dp(3.5f), Ui.dp(9), Ui.dp(3.5f));
            capRow.setBackground(Ui.round(0x40000000, 100));
            Icons.IconView ic = new Icons.IconView(c, it.icon != 0 ? it.icon : Icons.CLOCK, 11, 0xE6FFFFFF);
            capRow.addView(ic, new LinearLayout.LayoutParams(Ui.dp(13), Ui.dp(13)));
            TextView cap = Ui.text(c, it.caption, 12f, Ui.semibold, 0xEBFFFFFF);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = Ui.dp(4);
            capRow.addView(cap, clp);
            txt.addView(capRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView t = Ui.text(c, it.title, 17f, Ui.bold, 0xFFFFFFFF);
        t.setLetterSpacing(-0.018f);
        t.setSingleLine(false);
        t.setMaxLines(2);
        t.setLineSpacing(0f, 1.08f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(6);
        txt.addView(t, tlp);
        f.addView(txt, new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        f.setLayoutParams(new LinearLayout.LayoutParams(w, h));
        f.setOnClickListener(click);
        Ui.press(f, Ui.PRESS_ROW);
        return f;
    }

    /** Square artwork with subtle framed border & refined title / subtitle / count (playlist & album rails). */
    /**
     * A square cover with its title and second line on it, over a dark fade at its foot, and nothing under it (user
     * 2026-12-01, home: "앨범아트로 ... 앨범안에 글자넣어 정보압축"). Artists keep their round picture with the name under
     * it ({@link #squareCard}). {@code it == null}: an empty card of the same size, held while a row loads.
     */
    static View coverCard(Context c, Item it, int sizePx, View.OnClickListener click) {
        if (it != null && ("artist".equals(it.type) || "lartist".equals(it.type)))
            return squareCard(c, it, Math.round(sizePx / Ui.density), click);
        final float rad = 16f;
        FrameLayout f = new FrameLayout(c);
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dpf(rad));
            }
        });
        f.setClipToOutline(true);
        if (it == null) {
            f.setBackground(Ui.round(Ui.chip(), rad));
            f.addView(new View(c), new FrameLayout.LayoutParams(sizePx, sizePx));
            return f;
        }
        Img.ArtView art = new Img.ArtView(c, rad);
        art.setUrl(it.image);
        f.addView(art, new FrameLayout.LayoutParams(sizePx, sizePx));
        View shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x00000000, 0x59000000, 0xD9000000}));
        f.addView(shade, new FrameLayout.LayoutParams(sizePx, sizePx));
        View border = new View(c);
        GradientDrawable bd = Ui.round(0x00000000, rad);
        bd.setStroke(Math.max(1, Ui.dp(0.7f)), Ui.dark ? 0x1EFFFFFF : 0x12000000);
        border.setBackground(bd);
        f.addView(border, new FrameLayout.LayoutParams(sizePx, sizePx));
        boolean small = sizePx < Ui.dp(130);
        LinearLayout txt = new LinearLayout(c);
        txt.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(small ? 8 : 11);
        txt.setPadding(pad, 0, pad, pad - Ui.dp(1));
        TextView t = Ui.text(c, it.title, small ? 12f : 13.5f, Ui.bold, 0xFFFFFFFF);
        t.setSingleLine(false);
        t.setMaxLines(2);
        t.setLetterSpacing(-0.01f);
        t.setShadowLayer(Ui.dpf(3), 0, Ui.dpf(0.5f), 0x66000000);
        txt.addView(t, MW);
        String sub = it.subtitle == null ? "" : it.subtitle;
        if (!sub.isEmpty()) {
            TextView st = Ui.text(c, sub, 12f, Ui.medium, 0xCCFFFFFF);
            st.setShadowLayer(Ui.dpf(3), 0, Ui.dpf(0.5f), 0x66000000);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = Ui.dp(2);
            txt.addView(st, sl);
        }
        f.addView(txt, new FrameLayout.LayoutParams(sizePx, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        if (click != null) {
            f.setOnClickListener(click);
            Ui.press(f, Ui.PRESS_BUTTON);
        }
        f.setContentDescription(it.title + (sub.isEmpty() ? "" : ", " + sub));
        return f;
    }

    static View squareCard(Context c, Item it, int sizeDp, View.OnClickListener click) {
        int s = Ui.dp(sizeDp);
        float rad = 20f;
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        FrameLayout frame = new FrameLayout(c);
        Img.ArtView art = new Img.ArtView(c, rad);
        art.circle = "artist".equals(it.type) || "lartist".equals(it.type);
        if (art.circle) art.placeholderIcon = Icons.ARTIST;
        art.setUrl(it.image);
        frame.addView(art, new FrameLayout.LayoutParams(s, s));
        if (!art.circle) {
            View border = new View(c);
            GradientDrawable bd = Ui.round(0x00000000, rad);
            bd.setStroke(Math.max(1, Ui.dp(0.7f)), Ui.dark ? 0x1EFFFFFF : 0x12000000);
            border.setBackground(bd);
            frame.addView(border, new FrameLayout.LayoutParams(s, s));
        }
        v.addView(frame, new LinearLayout.LayoutParams(s, s));
        TextView t = Ui.text(c, it.title, 13.5f, Ui.semibold, Ui.text());
        t.setLetterSpacing(-0.012f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(8);
        if (art.circle) t.setGravity(Gravity.CENTER);
        v.addView(t, lp);
        if (it.subtitle != null && it.subtitle.length() > 0) {
            TextView st = Ui.text(c, it.subtitle, 12f, Ui.regular, Ui.text2());
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(s, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = Ui.dp(2);
            v.addView(st, sl);
        }
        if (it.count >= 0) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(new Icons.IconView(c, Icons.HEADPHONES, 10, Ui.text2()), new LinearLayout.LayoutParams(Ui.dp(12), Ui.dp(12)));
            TextView n = Ui.text(c, c.getString(R.string.n_tracks, it.count), 12, Ui.regular, Ui.text2());
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nl.leftMargin = Ui.dp(3);
            row.addView(n, nl);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(s, ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.topMargin = Ui.dp(2);
            v.addView(row, rl);
        }
        v.setOnClickListener(click);
        Ui.press(v, Ui.PRESS_ROW);
        return v;
    }

    static void addToRail(LinearLayout row, View card, int widthPx) {
        addToRail(row, card, widthPx, true);
    }

    /** A rail's cards made at once (more than fit on a tablet row), then this many a frame ({@link #addCardsGradually}). */
    static final int RAIL_FIRST = 10, RAIL_STEP = 6;
    private static final java.util.WeakHashMap<View, int[]> RAIL_GEN = new java.util.WeakHashMap<>();

    /**
     * Jank thread 2026-12-01 (frame reports: 30-80 ms on the main thread while a page's rows filled): {@code n} cards
     * made by {@code card} go into {@code row}: as many as a screen width holds (at most {@link #RAIL_FIRST}) at once,
     * the rest {@link #RAIL_STEP} a frame. Filling the row again stops what is left of the last fill.
     */
    static void addCardsGradually(LinearLayout row, int n, java.util.function.IntFunction<View> card, int widthPx, boolean animate) {
        int[] gen = RAIL_GEN.get(row);
        if (gen == null) { gen = new int[1]; RAIL_GEN.put(row, gen); }
        final int[] g = gen;
        final int my = ++g[0];
        final int[] next = {0};
        // (frame report 6: the cards a screen width holds, and one more, at once; never more than RAIL_FIRST)
        final int first = Math.max(1, Math.min(RAIL_FIRST, Ui.screenW / Math.max(1, widthPx) + 2));
        Runnable batch = new Runnable() {
            @Override public void run() {
                if (g[0] != my) return;
                int end = Math.min(n, next[0] + (next[0] == 0 ? first : RAIL_STEP));
                for (; next[0] < end; next[0]++) addToRail(row, card.apply(next[0]), widthPx, animate);
                if (next[0] < n) row.postOnAnimation(this);
            }
        };
        batch.run();
    }

    static void addToRail(LinearLayout row, View card, int widthPx, boolean animate) {
        row.addView(card, railLp(row, widthPx));
        // cards rise in one after another; done per card so a row can't be left half-animated
        int i = row.getChildCount() - 1;
        if (animate && i < 8) {
            card.setAlpha(0f);
            card.setTranslationY(Ui.dpf(18));
            card.animate().alpha(1f).translationY(0f).setStartDelay(i * 35L).setDuration(380)
                    .setInterpolator(Ui.ONEUI_SINE_80)
                    .withEndAction(() -> { card.setAlpha(1f); card.setTranslationY(0f); }).start();
        }
    }

    /** Colourful gradient tile with subtle corner watermark & refined label (charts row). */
    static View gradientTile(Context c, String label, String caption, int c1, int c2, int sizeDp, View.OnClickListener click) {
        int s = Ui.dp(sizeDp);
        float rad = 20f;
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        FrameLayout tile = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(Ui.dpf(rad));
        g.setStroke(Math.max(1, Ui.dp(0.8f)), 0x2EFFFFFF);
        tile.setBackground(g);
        tile.setClipToOutline(true);
        Icons.IconView wm = new Icons.IconView(c, Icons.WAVE, 44, 0x24FFFFFF);
        FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(Ui.dp(52), Ui.dp(52), Gravity.TOP | Gravity.END);
        wlp.setMargins(0, Ui.dp(6), Ui.dp(6), 0);
        tile.addView(wm, wlp);
        TextView t = Ui.text(c, label, 16, Ui.heavy, 0xFFFFFFFF);
        t.setLetterSpacing(-0.015f);
        t.setSingleLine(false);
        t.setMaxLines(2);
        t.setGravity(Gravity.START | Gravity.BOTTOM);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        flp.setMargins(Ui.dp(12), 0, Ui.dp(12), Ui.dp(12));
        tile.addView(t, flp);
        v.addView(tile, new LinearLayout.LayoutParams(s, s));
        if (caption != null && !caption.isEmpty() && !caption.equals(label)) {
            TextView cap = Ui.text(c, caption, 13f, Ui.semibold, Ui.text());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(8);
            v.addView(cap, lp);
        }
        v.setOnClickListener(click);
        Ui.press(v, Ui.PRESS_BUTTON);
        return v;
    }

    /** Whether the song of {@code it} is among the app's liked songs (the plateau's ✓). */
    static boolean likedItem(Context c, Item it) {
        if (c == null || it == null) return false;
        Player.Track t = it.track;
        if (t == null) {
            boolean song = "track".equals(it.type) || (it.uri != null && it.uri.startsWith("spotify:track:"));
            if (!song) return false;
            t = new Player.Track();
            t.uri = it.uri;
            t.id = it.id;
        }
        try { return UnifiedPlaylist.isLiked(c, t); } catch (Throwable e) { return false; }
    }

    /** Track row: artwork, title, artist and a trailing "more" glyph. */
    static View trackRow(Context c, Item it, int index, View.OnClickListener click, View.OnClickListener more) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = Ui.dp(20);
        int vPad = Ui.dp(10);
        r.setPadding(hPad, vPad, Ui.dp(10), vPad);
        if (index > 0) {
            TextView n = Ui.text(c, String.valueOf(index), 14, Ui.semibold, Ui.text2());
            n.setGravity(Gravity.CENTER);
            r.addView(n, new LinearLayout.LayoutParams(Ui.dp(28), Ui.dp(46)));
        } else {
            Img.ArtView art = new Img.ArtView(c, 13);
            art.setUrl(it.image);
            r.addView(art, new LinearLayout.LayoutParams(Ui.dp(46), Ui.dp(46)));
        }
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(15), 0, Ui.dp(6), 0);
        TextView t = Ui.text(c, it.title, 15, Ui.medium, Ui.text());
        t.setLetterSpacing(-0.01f);
        col.addView(t, MW);
        TextView s = Ui.text(c, it.subtitle, 12.5f, Ui.regular, Ui.text2());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Ui.dp(3.5f);
        col.addView(s, sl);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // (user 12-03, "좋아요 한 노래는 탐색창에서도 보이게": a liked song shows the plateau's ✓ in lists too)
        if (likedItem(c, it)) {
            Icons.IconView lk = new Icons.IconView(c, Icons.CHECK, 16, Ui.ACCENT);
            lk.setContentDescription(c.getString(R.string.local_liked));
            r.addView(lk, new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24)));
        }
        if (more != null) {
            Icons.IconView m = new Icons.IconView(c, Icons.MORE, 18, Ui.text2());
            r.addView(m, new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
            m.setOnClickListener(more);
        } else {
            r.setPadding(hPad, vPad, hPad, vPad);
        }
        r.setBackground(ripple());
        r.setOnClickListener(click);
        Ui.press(r, Ui.PRESS_ROW);
        return r;
    }

    /**
     * A ranked artist row for Recap (from Prism 9.5 A1A4): rank (1–3 in the accent), round photo, name and line under it,
     * chevron; the same paddings and type as {@link #trackRow}.
     */
    static View rankedArtistRow(Context c, Item it, int rank, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = Ui.dp(20), vPad = Ui.dp(10);
        r.setPadding(hPad, vPad, Ui.dp(14), vPad);
        TextView n = Ui.text(c, String.valueOf(rank), 14, rank <= 3 ? Ui.bold : Ui.semibold, rank <= 3 ? Ui.ACCENT : Ui.text2());
        n.setGravity(Gravity.CENTER);
        r.addView(n, new LinearLayout.LayoutParams(Ui.dp(28), Ui.dp(46)));
        Img.ArtView art = new Img.ArtView(c, 23);
        art.circle = true;
        art.placeholderIcon = Icons.ARTIST;
        art.setUrl(it.image);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(46), Ui.dp(46));
        alp.leftMargin = Ui.dp(6);
        r.addView(art, alp);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(15), 0, Ui.dp(6), 0);
        TextView t = Ui.text(c, it.title, 15, Ui.medium, Ui.text());
        t.setLetterSpacing(-0.01f);
        col.addView(t, MW);
        String sub = it.subtitle != null && !it.subtitle.isEmpty() ? it.subtitle : c.getString(R.string.artist);
        TextView s = Ui.text(c, sub, 12.5f, Ui.regular, Ui.text2());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Ui.dp(3.5f);
        col.addView(s, sl);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(new Icons.IconView(c, Icons.CHEVRON, 16, Ui.text3()), new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24)));
        r.setBackground(ripple());
        r.setOnClickListener(click);
        Ui.press(r, Ui.PRESS_ROW);
        return r;
    }

    /** Card-framed columns of three track rows ("made for you" list; denser PC-like columns on wide tablets). */
    static void trackColumns(LinearLayout parent, List<Item> items, java.util.function.Consumer<Integer> play) {
        LinearLayout row = rail(parent, 10);
        HorizontalScrollView hs = (HorizontalScrollView) row.getParent();
        int pw = parent.getWidth() > 0 ? parent.getWidth() : Ui.screenW;
        LinearLayout col = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % 3 == 0) {
                col = new LinearLayout(parent.getContext());
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
                GradientDrawable bg = Ui.round(Ui.card(), 22f);
                bg.setStroke(Math.max(1, Ui.dp(0.6f)), Ui.dark ? 0x18FFFFFF : 0x0E000000);
                col.setBackground(bg);
                col.setClipToOutline(true);
                row.addView(col, new LinearLayout.LayoutParams(Ui.dp(100), ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            final int idx = i;
            if (i % 3 != 0) {
                View sep = new View(parent.getContext());
                sep.setBackgroundColor(Ui.separator());
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.5f)));
                sl.leftMargin = Ui.dp(74);
                sl.rightMargin = Ui.dp(14);
                col.addView(sep, sl);
            }
            col.addView(trackRow(parent.getContext(), items.get(i), 0, v -> play.accept(idx), null), MW);
        }
        // (user 2026-12-01: "페이지 표시 추가", then "스크롤 바 좌측에 붙이기 ... 최대 FIT ... 다음 페이지 힌트 안보여줘도
        // 됨": the columns fill the page between its margins, as many as fit at about the folded page's width, nothing of
        // the next page showing; they turn a page at a time, with dots at the left under them)
        // (user 2026-12-01 "추천곡 스크롤바 추천곡 텍스트 아래 목록 위로 옮기기": the dots sit under the title, above the columns)
        PageDots dots = new PageDots(parent.getContext(), 1);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(18));
        dl.bottomMargin = Ui.dp(4);
        parent.addView(dots, parent.indexOfChild(hs), dl);
        final int[] perPage = {1};
        Runnable fit = () -> {
            int w = parent.getWidth() > 0 ? parent.getWidth() : pw;
            int[] f = trackPaging(w, row.getChildCount());
            perPage[0] = f[0];
            boolean changed = false;
            for (int i = 0; i < row.getChildCount(); i++) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams();
                // (inside a page the gap between columns; after its last column the margins on both sides of the page)
                int rm = (i + 1) % f[0] == 0 ? w - f[0] * f[1] - (f[0] - 1) * Ui.dp(COL_GAP_DP) : Ui.dp(COL_GAP_DP);
                if (lp.width != f[1] || lp.rightMargin != rm) { lp.width = f[1]; lp.rightMargin = rm; changed = true; }
            }
            dots.setCount(f[2]);
            dots.setVisibility(f[2] > 1 ? View.VISIBLE : View.GONE);
            if (changed) row.requestLayout();
        };
        fit.run();
        // (in split screen and beside the player the page is narrower than the screen: the columns follow its own width)
        parent.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l <= 0 || r - l == or - ol) return;
            v.post(fit);
        });
        hs.setOnScrollChangeListener((v, x, y, ox, oy) -> dots.setPosition(hs.getWidth() > 0 ? x / (float) hs.getWidth() : 0f));
        // (user 2026-12-01 "추천곡 2페이지 이상 안넘어가짐": a drag that starts on a song row gives ACTION_DOWN to that row,
        // and the scroll view's listener first hears of it at the move it takes over, so the start is taken from the first
        // event of each touch, whichever it is, not from ACTION_DOWN)
        final float[] start = {0f};
        final boolean[] touching = {false};
        hs.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (!touching[0] || a == android.view.MotionEvent.ACTION_DOWN) { start[0] = hs.getScrollX(); touching[0] = true; }
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                touching[0] = false;
                float step = hs.getWidth();
                if (step > 0) {
                    float moved = hs.getScrollX() - start[0];
                    int from = Math.round(start[0] / step);
                    int pages = (row.getChildCount() + perPage[0] - 1) / perPage[0];
                    int to = Math.abs(moved) > step * 0.15f ? from + (moved > 0 ? 1 : -1) : from;
                    to = Math.max(0, Math.min(pages - 1, to));
                    final int target = Math.round(to * step);
                    // (after the scroll view's own fling has started: this one replaces it)
                    hs.post(() -> hs.smoothScrollTo(target, 0));
                }
            }
            return false;
        });
    }

    static final int COL_GAP_DP = 10;
    /** The page's side margin (the rail's left padding). */
    static final int PAGE_MARGIN_DP = 20;

    /**
     * {@link #trackColumns} on a page {@code pagePx} wide with {@code cols} columns: {columns per page, column width,
     * pages}. As many columns as fit at about the folded page's width, stretched to fill the page between its margins.
     */
    static int[] trackPaging(int pagePx, int cols) {
        int avail = Math.max(Ui.dp(120), pagePx - Ui.dp(PAGE_MARGIN_DP * 2));
        int base = Ui.dp(FOLDED_PAGE_DP - PAGE_MARGIN_DP * 2), gap = Ui.dp(COL_GAP_DP);
        int n = Math.max(1, (avail + gap) / (base + gap));
        int w = (avail - (n - 1) * gap) / n;
        return new int[]{n, w, Math.max(1, (cols + n - 1) / n)};
    }

    /** One dot per page; the one in view is long and accent-coloured. Drawn from the page's left margin. */
    static final class PageDots extends View {
        private int count;
        private float pos;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();

        PageDots(android.content.Context c, int count) {
            super(c);
            this.count = count;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setCount(int n) {
            if (n == count) return;
            count = n;
            pos = Math.max(0f, Math.min(count - 1, pos));
            invalidate();
        }

        void setPosition(float p) {
            p = Math.max(0f, Math.min(count - 1, p));
            if (Math.abs(p - pos) < 0.001f) return;
            pos = p;
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            if (count <= 1) return;
            float d = Ui.dpf(6), gap = Ui.dpf(6), longW = Ui.dpf(16);
            float x = Ui.dpf(PAGE_MARGIN_DP), cy = getHeight() / 2f;
            for (int i = 0; i < count; i++) {
                float k = Math.max(0f, 1f - Math.abs(pos - i));
                float w = d + (longW - d) * k;
                r.set(x, cy - d / 2f, x + w, cy + d / 2f);
                paint.setColor(k > 0.5f ? Ui.ACCENT : (Ui.dark ? 0x40FFFFFF : 0x33000000));
                c.drawRoundRect(r, d / 2f, d / 2f, paint);
                x += w + gap;
            }
        }
    }

    /** The folded Fold's page width the columns are sized for. */
    static final int FOLDED_PAGE_DP = 369;

    static GradientDrawable chipBg(int color) {
        GradientDrawable g = Ui.round(color, 100);
        if (color != Ui.ACCENT) g.setStroke(Math.max(1, Ui.dp(0.8f)), Ui.dark ? 0x29FFFFFF : 0x1A000000);
        return g;
    }

    /** Selectable pill chips (explore filter row). */
    static final class Chips extends HorizontalScrollView {
        interface OnPick { void pick(int i); }
        final LinearLayout row;
        final List<TextView> views = new ArrayList<>();
        int selected;

        Chips(Context c, String[] labels, OnPick pick) {
            super(c);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            row = new LinearLayout(c);
            row.setPadding(Ui.dp(16), 0, Ui.dp(8), 0);
            addView(row);
            for (int i = 0; i < labels.length; i++) {
                TextView t = Ui.text(c, labels[i], 14, Ui.medium, Ui.text());
                t.setGravity(Gravity.CENTER);
                t.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
                t.setMinWidth(Ui.dp(62));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(37));
                lp.rightMargin = Ui.dp(8);
                final int idx = i;
                t.setOnClickListener(v -> { set(idx, true); pick.pick(idx); });
                Ui.press(t, Ui.PRESS_BUTTON);
                row.addView(t, lp);
                views.add(t);
            }
            set(0, false);
        }

        void set(int i, boolean animate) {
            int prev = selected;
            selected = i;
            for (int k = 0; k < views.size(); k++) {
                TextView t = views.get(k);
                boolean on = k == i;
                if (animate && (k == i || k == prev)) {
                    final int from = k == prev ? Ui.ACCENT : Ui.chip(), to = on ? Ui.ACCENT : Ui.chip();
                    final int tf = k == prev ? 0xFFFFFFFF : Ui.text(), tt = on ? 0xFFFFFFFF : Ui.text();
                    Ui.animate(0f, 1f, 220, Ui.STANDARD, a -> {
                        float f = (float) a.getAnimatedValue();
                        t.setBackground(chipBg(Ui.mix(from, to, f)));
                        t.setTextColor(Ui.mix(tf, tt, f));
                    });
                } else {
                    t.setBackground(chipBg(on ? Ui.ACCENT : Ui.chip()));
                    t.setTextColor(on ? 0xFFFFFFFF : Ui.text());
                }
                t.setTypeface(on ? Ui.semibold : Ui.medium);
            }
        }
    }

    /**
     * Equal-width segmented choice inside a settings card (e.g. Automatic / Always / Never): the labels side by side, one
     * pill behind the selected one that slides over when another is chosen.
     */
    static final class Segmented extends FrameLayout {
        final List<TextView> cells = new ArrayList<>();
        private final View pill;
        private final LinearLayout row;
        int selected;
        private android.animation.ValueAnimator slide;

        Segmented(Context c, String[] labels, int selected, java.util.function.IntConsumer pick) {
            super(c);
            setPadding(Ui.dp(12), 0, Ui.dp(12), Ui.dp(10));
            pill = new View(c);
            // (Ui.chip() is the card colour itself in the dark Prism theme: a placeholder grey stays visible on both)
            pill.setBackground(chipBg(Ui.placeholder()));
            addView(pill, new LayoutParams(0, Ui.dp(48)));
            row = new LinearLayout(c);
            addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(48)));
            for (int i = 0; i < labels.length; i++) {
                TextView t = Ui.text(c, labels[i], 15, Ui.medium, Ui.text());
                t.setGravity(Gravity.CENTER);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setContentDescription(labels[i]);
                final int idx = i;
                t.setOnClickListener(v -> { if (idx == this.selected) return; set(idx, true); pick.accept(idx); });
                Ui.press(t, Ui.PRESS_BUTTON);
                row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
                cells.add(t);
            }
            set(selected, false);
        }

        private float cellW() { return cells.isEmpty() ? 0 : (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) cells.size(); }

        void set(int i, boolean animate) {
            selected = i;
            for (int k = 0; k < cells.size(); k++) {
                TextView t = cells.get(k);
                t.setSelected(k == i);
                t.setTypeface(k == i ? Ui.semibold : Ui.medium);
            }
            if (slide != null) slide.cancel();
            float to = i * cellW();
            if (animate && isAttachedToWindow() && getWidth() > 0) {
                slide = Ui.animate(pill.getTranslationX(), to, 220, Ui.STANDARD, a -> pill.setTranslationX((float) a.getAnimatedValue()));
            } else {
                pill.setTranslationX(to);
            }
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            int cw = Math.round(cellW());
            pill.layout(getPaddingLeft(), getPaddingTop(), getPaddingLeft() + cw, getPaddingTop() + Ui.dp(48));
            if (slide == null || !slide.isRunning()) pill.setTranslationX(selected * cellW());
        }
    }

    /**
     * Equal-width choice cards inside a settings card (e.g. where the player's controls sit): side by side, each a small
     * card-coloured card with a picture drawn in code ({@link Preview}) over its label. The chosen one is outlined in the
     * accent colour and its label is in the accent colour. TalkBack reads them as radio buttons.
     */
    static final class ChoiceCards extends LinearLayout {
        /** Draws a choice's picture into {@code r} (the card's top, inset); {@code selected}: this card is the chosen one. */
        interface Preview { void draw(Canvas c, RectF r, boolean selected, int accent); }

        final List<ChoiceCard> cards = new ArrayList<>();
        int selected;

        ChoiceCards(Context c, String[] labels, Preview[] previews, int selected, java.util.function.IntConsumer onPick) {
            this(c, labels, previews, selected, 72, onPick);
        }

        /** {@code previewDp}: the height of the cards' picture area (72dp for a wide, low picture). */
        ChoiceCards(Context c, String[] labels, Preview[] previews, int selected, int previewDp, java.util.function.IntConsumer onPick) {
            super(c);
            setOrientation(HORIZONTAL);
            setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(16));
            for (int i = 0; i < labels.length; i++) {
                ChoiceCard card = new ChoiceCard(c, labels[i], previews[i], previewDp);
                final int idx = i;
                card.setOnClickListener(v -> {
                    if (idx == this.selected) return;
                    setSelected(idx);
                    onPick.accept(idx);
                });
                // (match parent: the row measures them again at the tallest one's height, so a label on two lines does
                // not leave its card taller than the others)
                LayoutParams lp = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (i > 0) lp.leftMargin = Ui.dp(10);
                addView(card, lp);
                cards.add(card);
            }
            setSelected(selected);
        }

        /** Marks choice {@code i} as the chosen one (outline, label colour, checked state) and draws the cards again. */
        void setSelected(int i) {
            selected = i;
            for (int k = 0; k < cards.size(); k++) cards.get(k).setOn(k == i);
        }

        @Override public CharSequence getAccessibilityClassName() { return android.widget.RadioGroup.class.getName(); }
    }

    /** One card of {@link ChoiceCards}: its picture on top, its label under it. */
    static final class ChoiceCard extends LinearLayout {
        final TextView label;
        final View picture;
        boolean on;
        private final ChoiceCards.Preview preview;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF(), area = new RectF();

        ChoiceCard(Context c, String text, ChoiceCards.Preview preview, int previewDp) {
            super(c);
            this.preview = preview;
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setPadding(0, 0, 0, Ui.dp(12));
            picture = new View(c) {
                @Override protected void onDraw(Canvas cv) {
                    float in = Ui.dpf(10);
                    area.set(in, in, getWidth() - in, getHeight() - in);
                    if (ChoiceCard.this.preview != null) ChoiceCard.this.preview.draw(cv, area, on, Ui.ACCENT);
                }
            };
            picture.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(picture, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(previewDp)));
            label = Ui.text(c, text, 13, Ui.medium, Ui.text2());
            label.setSingleLine(false);
            label.setMaxLines(2);
            label.setGravity(Gravity.CENTER);
            label.setPadding(Ui.dp(6), 0, Ui.dp(6), 0);
            label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(label, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            setContentDescription(text);
            setFocusable(true);
            Ui.press(this, Ui.PRESS_BUTTON);
        }

        void setOn(boolean on) {
            this.on = on;
            setSelected(on);
            label.setTextColor(on ? Ui.ACCENT : Ui.text2());
            label.setTypeface(on ? Ui.semibold : Ui.medium);
            invalidate();
            picture.invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            // a card-coloured card with a hairline edge; the chosen one outlined in the accent colour (drawn here, so it
            // follows an accent change)
            float sw = on ? Ui.dpf(2) : Math.max(1f, Ui.dpf(1));
            float rad = Ui.dpf(18);
            box.set(sw / 2f, sw / 2f, getWidth() - sw / 2f, getHeight() - sw / 2f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.card());
            c.drawRoundRect(box, rad, rad, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setColor(on ? Ui.ACCENT : (Ui.dark ? 0x26FFFFFF : 0x1A000000));
            c.drawRoundRect(box, rad, rad, p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override public CharSequence getAccessibilityClassName() { return android.widget.RadioButton.class.getName(); }

        @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);
            info.setChecked(on);
        }
    }

    /** Grouped (inset) list section like the settings screen. */
    static final class Group extends LinearLayout {
        final LinearLayout card;
        int rows;

        Group(Context c, String header) {
            super(c);
            setOrientation(VERTICAL);
            if (header != null) {
                TextView h = Ui.text(c, header, 13.5f, Ui.semibold, Ui.text2());
                h.setPadding(Ui.dp(28), Ui.dp(26), Ui.dp(28), Ui.dp(10));
                addView(h, MW);
            } else {
                View sp = new View(c);
                addView(sp, new LayoutParams(1, Ui.dp(20)));
            }
            card = new LinearLayout(c);
            card.setOrientation(VERTICAL);
            card.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
            GradientDrawable cardBg = Ui.round(Ui.card(), Ui.cardRadius());
            cardBg.setStroke(Math.max(1, Ui.dp(0.6f)), Ui.dark ? 0x18FFFFFF : 0x0E000000);
            card.setBackground(cardBg);
            card.setClipToOutline(true);
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = lp.rightMargin = Ui.dp(18);
            addView(card, lp);
        }

        /** Adds a block of its own (not a row) to the card, with a separator above it like the rows. */
        void addBlock(View v) {
            if (rows++ > 0) {
                View sep = new View(getContext());
                sep.setBackgroundColor(Ui.separator());
                LayoutParams sl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.5f)));
                sl.leftMargin = Ui.dp(22);
                sl.rightMargin = Ui.dp(22);
                card.addView(sep, sl);
            }
            card.addView(v, MW);
        }

        View row(int icon, int iconColor, String title, String value, boolean chevron, View.OnClickListener click) {
            Context c = getContext();
            // One UI (user 2026-12-01 picked B): no line above a row with an icon (the coloured circles keep the rows
            // apart); lists without icons keep their lines
            if (rows++ > 0 && icon == 0) {
                View sep = new View(c);
                sep.setBackgroundColor(Ui.separator());
                LayoutParams sl = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.5f)));
                sl.leftMargin = Ui.dp(22);
                sl.rightMargin = Ui.dp(22);
                card.addView(sep, sl);
            }
            LinearLayout r = new LinearLayout(c);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.dp(20), Ui.dp(6), Ui.dp(18), Ui.dp(6));
            r.setMinimumHeight(Ui.dp(60));
            if (icon != 0) {
                // One UI (user 2026-12-01 picked B): a full circle in the item's own colour with a white icon
                FrameLayout badge = new FrameLayout(c);
                badge.setBackground(Ui.round(Icons.settingsColor(icon), 100));
                Icons.IconView iv = new Icons.IconView(c, icon, 18, 0xFFFFFFFF);
                badge.addView(iv, new FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20), Gravity.CENTER));
                LayoutParams il = new LayoutParams(Ui.dp(34), Ui.dp(34));
                il.rightMargin = Ui.dp(12);
                r.addView(badge, il);
            }
            TextView t = Ui.text(c, title, 16.5f, Ui.medium, Ui.text());
            if (value != null && click != null) {
                // One UI (user 2026-12-01 picked B): the current value under the title in the accent colour, no chevron
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(VERTICAL);
                col.addView(t, MW);
                TextView v = Ui.text(c, value, 14, Ui.regular, Ui.ACCENT);
                v.setPadding(0, Ui.dp(2), 0, 0);
                col.addView(v, MW);
                r.addView(col, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                r.setTag(v);
            } else {
                r.addView(t, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (value != null) {   // (a slider's number stays at the right, where it is read while sliding)
                    TextView v = Ui.text(c, value, 15, Ui.regular, Ui.text2());
                    v.setMaxWidth(Ui.dp(180));
                    LayoutParams vl = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    vl.leftMargin = Ui.dp(8);
                    r.addView(v, vl);
                    r.setTag(v);
                }
            }
            // (no chevron: One UI's lists have none; the parameter is kept for the callers)
            if (click != null) {
                r.setBackground(ripple());
                r.setOnClickListener(click);
                Ui.press(r, Ui.PRESS_ROW);
            }
            card.addView(r, MW);
            return r;
        }

        /** Row with a trailing checkmark (radio-style option). */
        View option(String title, boolean checked, View.OnClickListener click) {
            View r = row(0, 0, title, null, false, click);
            Icons.IconView ck = new Icons.IconView(getContext(), Icons.CHECK, 18, Ui.ACCENT);
            ck.setVisibility(checked ? VISIBLE : INVISIBLE);
            ((LinearLayout) r).addView(ck, new LayoutParams(Ui.dp(22), Ui.dp(22)));
            return r;
        }
    }

    static android.graphics.drawable.Drawable ripple() {
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Ui.pressed()), null,
                new android.graphics.drawable.ColorDrawable(0xFFFFFFFF));
    }

    /**
     * The One UI switch (user 2026-12-01, "원ui 실제 토글 사용", with a One UI 8 settings screenshot): a 32 × 20dp capsule
     * track (accent when on; #636368 dark / #A3A3A7 light when off) and a plain 16dp light thumb 2dp inside it, no ring,
     * no shadow. Sizes from SESL (`sesl_switch_track_*`, `sesl_switch_thumb_*`, tribalfs/sesl-androidx, values only) and
     * matched to the screenshot (track 79 × 50px, thumb 40px at 2.5x). The view stays 64 × 36dp so it is easy to hit.
     * (A capsule although other elements are squircles: the person asked for the real One UI switch.)
     */
    static final class Toggle extends View {
        boolean on;
        float pos;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF(), knob = new RectF();
        java.util.function.Consumer<Boolean> change;
        private final Ui.Spring press = new Ui.Spring(460f, 1.0f, 0.002f);
        private final Ui.Spring move = new Ui.Spring(380f, 1.0f, 0.002f);
        private float downX;
        private boolean dragged;

        Toggle(Context c, boolean on) {
            super(c);
            this.on = on;
            pos = on ? 1f : 0f;
            move.snap(pos);
            press.snap(0f);
            press.onUpdate = this::invalidate;
            move.onUpdate = () -> { pos = move.value; invalidate(); };
        }

        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(Ui.dp(64), Ui.dp(36)); }

        void setChecked(boolean checked, boolean animate) {
            on = checked;
            if (animate) move.to(on ? 1f : 0f);
            else { pos = on ? 1f : 0f; move.snap(pos); }
            invalidate();
        }

        /** Test seam: a frame at thumb position {@code fraction} with the finger down by {@code pressProgress}. */
        void setPreviewState(float fraction, float pressProgress) {
            pos = Ui.clamp(fraction, 0f, 1f);
            move.snap(pos);
            press.snap(Ui.clamp(pressProgress, 0f, 1f));
            invalidate();
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            float dragWidth = Math.max(1f, travel());
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    downX = e.getX();
                    dragged = false;
                    press.to(1f);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE: {
                    float dx = e.getX() - downX;
                    if (Math.abs(dx) > Ui.dpf(3)) dragged = true;
                    if (dragged) move.to(Ui.clamp((on ? 1f : 0f) + dx / dragWidth, 0f, 1f));
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL: {
                    boolean next = dragged ? pos >= 0.5f : !on;
                    if (e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) next = on;
                    boolean changed = next != on;
                    on = next;
                    move.to(on ? 1f : 0f);
                    postDelayed(() -> press.to(0f), 110);
                    if (changed && change != null) change.accept(on);
                    return true;
                }
            }
            return true;
        }

        static final float TRACK_W_DP = 32f, TRACK_H_DP = 20f, THUMB_DP = 16f, INSET_DP = 2f;

        private float travel() { return Ui.dpf(TRACK_W_DP - THUMB_DP - INSET_DP * 2f); }

        @Override protected void onDraw(Canvas c) {
            float k = Ui.clamp(pos, 0f, 1f);
            float tw = Ui.dpf(TRACK_W_DP), th = Ui.dpf(TRACK_H_DP);
            float right = getWidth() - Ui.dpf(2), top = (getHeight() - th) / 2f;
            r.set(right - tw, top, right, top + th);
            int offTrack = Ui.dark ? 0xFF636368 : 0xFFA3A3A7;
            p.setColor(Ui.mix(offTrack, Ui.ACCENT, k));
            c.drawRoundRect(r, th / 2f, th / 2f, p);
            float ts = Ui.dpf(THUMB_DP), in = Ui.dpf(INSET_DP);
            float cx = r.left + in + ts / 2f + travel() * k, cy = r.centerY();
            float fr = ts / 2f * (1f - 0.08f * Ui.clamp(press.value, 0f, 1f));   // a press dips the thumb a little
            knob.set(cx - fr, cy - fr, cx + fr, cy + fr);
            p.setColor(0xFFFCFCFF);
            c.drawCircle(cx, cy, fr, p);
        }
    }

    /** One UI seek bar: the track and the white thumb (accent ring) grow a little while it is dragged. */
    static final class GlassSlider extends View {
        float value;
        int steps;
        java.util.function.Consumer<Float> change;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF(), knob = new RectF();
        private final Ui.Spring drag = new Ui.Spring(520f, 0.72f, 0.002f);

        GlassSlider(Context c, float value, int steps) {
            super(c);
            this.value = value;
            this.steps = steps;
            drag.onUpdate = this::invalidate;
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(40));
        }

        private float pad() { return Ui.dpf(18); }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            // (greyed out with its row: no taps, no drags)
            if (!isEnabled()) return false;
            float v = Ui.clamp((e.getX() - pad()) / (getWidth() - pad() * 2), 0f, 1f);
            if (steps > 0) v = Math.round(v * steps) / (float) steps;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    drag.to(1f);
                    // fall through
                case android.view.MotionEvent.ACTION_MOVE:
                    if (v != value) { value = v; if (change != null) change.accept(value); }
                    invalidate();
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    drag.to(0f);
                    return true;
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float l = drag.value;
            float cx = pad() + (getWidth() - pad() * 2) * value, cy = getHeight() / 2f;
            // One UI 9.x SESL expand seekbar: track expands 5dp -> 13dp while dragging, thumb 9dp -> 12dp with 2dp accent stroke
            float half = Ui.dpf(Ui.lerp(2.5f, 6.5f, l));
            r.set(pad(), cy - half, getWidth() - pad(), cy + half);
            p.setColor(Ui.dark ? 0xFF3A3A3D : 0xFFE4E4E7);
            c.drawRoundRect(r, half, half, p);
            r.right = Math.max(pad() + half * 2f, cx);
            p.setColor(Ui.ACCENT);
            c.drawRoundRect(r, half, half, p);
            float rad = Ui.lerp(Ui.dpf(9.5f), Ui.dpf(12.5f), l);
            p.setColor(0xFFFFFFFF);
            p.setShadowLayer(Ui.dpf(4), 0, Ui.dpf(1.5f), 0x33000000);
            c.drawCircle(cx, cy, rad, p);
            p.clearShadowLayer();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dpf(2f));
            p.setColor(Ui.ACCENT);
            c.drawCircle(cx, cy, rad - Ui.dpf(1f), p);
            p.setStyle(Paint.Style.FILL);
        }
    }
    /** Accent arc spinner. */
    static final class Spinner extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        Spinner(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Ui.dpf(2.6f));
            p.setColor(Ui.ACCENT);
        }
        @Override protected void onDraw(Canvas c) {
            p.setColor(Ui.ACCENT);
            float s = Ui.dpf(22);
            r.set(getWidth() / 2f - s / 2, getHeight() / 2f - s / 2, getWidth() / 2f + s / 2, getHeight() / 2f + s / 2);
            long t = android.os.SystemClock.uptimeMillis();
            float start = (t % 900) / 900f * 360f;
            float sweep = 40 + 200 * (float) Math.abs(Math.sin(t / 600.0));
            c.drawArc(r, start, sweep, false, p);
            if (isShown()) postInvalidateOnAnimation();
        }
    }

    static View spinner(Context c, int heightDp) {
        Spinner s = new Spinner(c);
        s.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(heightDp)));
        return s;
    }

    /** Centred message card with an icon and optional button (sign-in prompts, errors). */
    static View messageCard(Context c, int icon, String message, String button, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(22), Ui.dp(26), Ui.dp(22), Ui.dp(24));
        GradientDrawable boxBg = Ui.round(Ui.card(), 26);
        boxBg.setStroke(Math.max(1, Ui.dp(0.75f)), Ui.dark ? 0x1AFFFFFF : 0x10000000);
        box.setBackground(boxBg);
        box.setElevation(Ui.dpf(1.5f));
        FrameLayout iconBadge = new FrameLayout(c);
        iconBadge.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, Ui.dark ? 0.18f : 0.10f), 100));
        Icons.IconView iv = new Icons.IconView(c, icon, 26, Ui.ACCENT);
        iconBadge.addView(iv, new FrameLayout.LayoutParams(Ui.dp(28), Ui.dp(28), Gravity.CENTER));
        box.addView(iconBadge, new LinearLayout.LayoutParams(Ui.dp(52), Ui.dp(52)));
        TextView t = Ui.text(c, message, 14.5f, Ui.medium, Ui.text());
        t.setSingleLine(false);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(Ui.dpf(2), 1f);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = Ui.dp(14);
        box.addView(t, tl);
        if (button != null) {
            TextView b = Ui.text(c, button, 15, Ui.semibold, 0xFFFFFFFF);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(22), 0, Ui.dp(22), 0);
            b.setBackground(Ui.round(Ui.ACCENT, 100));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(42));
            bl.topMargin = Ui.dp(16);
            box.addView(b, bl);
            b.setOnClickListener(click);
            Ui.press(b, Ui.PRESS_BUTTON);
        }
        FrameLayout wrap = new FrameLayout(c);
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(Math.min(Ui.dp(300), Ui.screenW - Ui.dp(64)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
        wrap.addView(box, wl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(24);
        wrap.setLayoutParams(lp);
        return wrap;
    }

    static String nonEmpty(String s, String alt) { return TextUtils.isEmpty(s) ? alt : s; }
}
