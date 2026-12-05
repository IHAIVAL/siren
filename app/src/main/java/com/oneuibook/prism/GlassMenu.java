package com.oneuibook.prism;

import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * glass context menu that grows out of the pill/button that opened it and shrinks back into it.
 *
 * <p>Placement follows Android's own popup menus (user 2026-12-02, "안드로이드 공식 가이드라인대로. 위치, 높이 제한, 스크롤"),
 * the way {@code PopupWindow}/{@code ListPopupWindow} place an overflow menu:
 * <ul>
 *   <li>It opens downward from its button, its top on the button's top (overflow menus overlap their anchor). When the rows
 *   do not fit below it opens upward, its bottom on the button's bottom; when they fit on neither side it takes the side
 *   with more room.</li>
 *   <li>It stays inside the window's safe area (status bar, navigation bar, display cutout) with {@link #EDGE_V_DP} above and
 *   below and {@link #EDGE_H_DP} (16dp, 24dp on screens 600dp and wider: Material's menu margins) at the sides. Its start
 *   edge lines up with the button's start edge, or its end with the button's end for a button on the end half.</li>
 *   <li>Its height is capped at the room on its side and never fills the whole window: at least one row's height
 *   ({@link #ROW_DP}) is left free to tap outside it (Material: a menu's maximum height is one row less than the view).</li>
 *   <li>Rows that do not fit scroll inside the card, with a scroll bar that stays visible; a popover's heading stays put.</li>
 * </ul>
 */
final class GlassMenu extends FrameLayout {
    static final class Entry {
        final String title;
        final int icon;
        final boolean checked;
        final Runnable run;
        boolean checkable;
        /** A tap runs it and leaves the menu open (fine adjustments: user 2026-12-01, the lyrics' sync offset). */
        boolean stays;
        /** With {@link #stays}: the title again after a tap (null: unchanged). */
        java.util.function.Supplier<String> retitle;

        Entry(String title, int icon, boolean checked, Runnable run) {
            this.title = title;
            this.icon = icon;
            this.checked = checked;
            this.run = run;
        }
    }

    private final MainActivity main;
    private final RectF anchor, target = new RectF(), cur = new RectF();
    private final Glass.Surface glass = new Glass.Surface();
    { glass.moving = true; }
    /** The rows (and nothing else). */
    private final LinearLayout list;
    /** The card that moves and scales: a popover's heading, then {@link #scroll} with {@link #list} in it. */
    private final LinearLayout card;
    private final ScrollView scroll;
    /** Where the card went (see the class comment): down from its button, or up from it. */
    private boolean openDown = true;
    /** Material menu metrics (dp): row height, the gap to the safe area's top and bottom, and the side margins. */
    static final int ROW_DP = 48, EDGE_V_DP = 8, EDGE_H_DP = 16, EDGE_H_WIDE_DP = 24;
    private final Ui.Spring p = new Ui.Spring(420f, 0.82f, 0.002f);
    private boolean closing;
    private final boolean dark;

    static GlassMenu show(MainActivity m, RectF anchor, List<Entry> entries) { return show(m, anchor, entries, false); }

    /** The sleep timer's choices (F1): Off while it runs, the minutes, End of this song (checked when chosen). */
    static List<Entry> sleepEntries(android.content.Context c, Runnable after) {
        List<Entry> e = new java.util.ArrayList<>();
        if (SleepTimer.active()) e.add(new Entry(c.getString(R.string.sleep_off), Icons.CLOSE, false, () -> { SleepTimer.cancel(c); if (after != null) after.run(); }));
        for (int m : SleepTimer.MINUTES) e.add(new Entry(c.getString(R.string.sleep_min, m), Icons.CLOCK, false, () -> { SleepTimer.start(c, m); if (after != null) after.run(); }));
        e.add(new Entry(c.getString(R.string.sleep_end_track), Icons.NOTE, SleepTimer.getEndOfSong(), () -> { SleepTimer.stopAtEndOfSong(c); if (after != null) after.run(); }));
        return e;
    }

    /** The player's dark glass popover that grows out of the button that opened it. */
    static GlassMenu sheet(MainActivity m, RectF anchor, String title, List<Entry> entries) { return sheet(m, anchor, title, entries, null); }

    /** Sources currently hidden because a sheet/menu morphed out of them; callers must not reset their alpha. */
    private static final java.util.Set<View> HIDDEN_SOURCES = new java.util.HashSet<>();

    static boolean isSourceHidden(View v) { return v != null && HIDDEN_SOURCES.contains(v); }

    /** As {@link #sheet}, but {@code source} (the tapped button) disappears into the sheet and reappears when it closes. */
    static GlassMenu sheet(MainActivity m, RectF anchor, String title, List<Entry> entries, View source) {
        GlassMenu g = new GlassMenu(m, anchor, entries, true);
        g.sheet = true;
        g.source = source;
        // the button itself is taken over by the drop: a copy of it sinks into the glass (see drawGlyph)
        if (source != null) {
            HIDDEN_SOURCES.add(source);
            source.animate().cancel();
            source.setAlpha(0f);
            source.setScaleX(1f);
            source.setScaleY(1f);
        }
        // (user 2026-12-01, "전체 톤이랑 안맞아. 해당 버튼 주변에서 팝업으로": no white bottom sheet with a grip any more,
        // a dark glass card over the button with a small heading lined up with the rows' text)
        TextView t = Ui.text(m, title, 13, Ui.semibold, popText2());
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(Ui.dp(g.textStartDp), 0, Ui.dp(18), 0);
        // the heading stays at the top while the rows scroll under it
        g.card.addView(t, 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(36)));
        g.card.setPadding(0, Ui.dp(6), 0, 0);
        g.list.setPadding(0, 0, 0, Ui.dp(6));
        m.root.addView(g, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return g;
    }

    private boolean sheet;
    private View source;
    /** Where a row's text starts (dp): after the check column when the menu has one. */
    private int textStartDp;
    /** The player's popovers: a dense glass card in the app's theme (not the bars' see-through frost). */
    private final boolean pop;
    // (user 2026-12-02, "팝업 색들은 왜 검정인지? 다크모드 라이트모드 설정 따라가게": the popovers follow the dark / light
    // theme like the plateau does; was dark glass in both themes)
    static int popText() { return Ui.dark ? 0xFFFFFFFF : 0xFF0A0A0C; }
    static int popText2() { return Ui.dark ? 0x99FFFFFF : 0x99000000; }
    static int popStroke() { return Ui.dark ? 0x33FFFFFF : 0x24000000; }
    // (user 2026-12-01, "색배치 이러면 하나도 안보여서 못씀": the glass's theme frost turned the tint pale under the text;
    // the tint is used as given (rawTint) and dense enough for the text over any cover, in either theme)
    static int popTint() {
        return Ui.dark ? Ui.glassBlend(0xF5161618, 0xE6161618, 0xD9161618) : Ui.glassBlend(0xF8FAFAFC, 0xEBFAFAFC, 0xE0FAFAFC);
    }

    /**
     * A menu with {@code header} (a view of its own, e.g. the account menu's service toggle) above its rows and a divider,
     * the card at least {@code minWidthDp} wide where the window allows.
     */
    static GlassMenu showWithHeader(MainActivity m, RectF anchor, View header, List<Entry> entries, int minWidthDp) {
        GlassMenu g = new GlassMenu(m, anchor, entries, false);
        g.minWDp = minWidthDp;
        g.card.addView(header, 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        View div = new View(m);
        div.setBackgroundColor(popStroke());
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(1) / 2));
        dl.leftMargin = Ui.dp(18); dl.rightMargin = Ui.dp(18);
        g.card.addView(div, 1, dl);
        m.root.addView(g, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return g;
    }

    /**
     * As {@link #showWithHeader}, with {@code footer} under the rows (the account menu's cards and tiles); with no rows
     * the empty list takes no room.
     */
    static GlassMenu showWithHeader(MainActivity m, RectF anchor, View header, List<Entry> entries, int minWidthDp, View footer) {
        GlassMenu g = showWithHeader(m, anchor, header, entries, minWidthDp);
        if (entries.isEmpty()) { g.list.setPadding(0, 0, 0, 0); g.scroll.setVisibility(GONE); }
        g.card.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return g;
    }

    /** The card's least width (dp; 0: the usual one). */
    private int minWDp;

    static GlassMenu show(MainActivity m, RectF anchor, List<Entry> entries, boolean darkStyle) {
        GlassMenu g = new GlassMenu(m, anchor, entries, darkStyle);
        m.root.addView(g, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return g;
    }

    /**
     * An item's action menu as a modal bottom sheet (user 2026-12-02, with a Spotify screenshot: "삼점메뉴도 작게 팝업이 아니라
     * 이런식 전체 메뉴로"): it rises from the bottom over a scrim, with a drag handle, the item (art, title, subtitle) on top,
     * a divider, and full-width rows with the icon in front of a large label. Material 3 modal bottom sheet: up to 640dp
     * wide (centred on wider windows), top corners 28dp, scrim 32%, rows 56dp, at least 72dp of the window left above it;
     * longer lists scroll under the item header. Drag the header down, tap the scrim or press back to close it.
     */
    static GlassMenu bottomSheet(MainActivity m, String title, String subtitle, String artUrl, List<Entry> entries) {
        GlassMenu g = new GlassMenu(m, new RectF(), entries, true, true);
        g.card.addView(g.sheetHeader(m, title, subtitle, artUrl), 0,
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        m.root.addView(g, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return g;
    }

    /** A bottom sheet (see {@link #bottomSheet}) rather than a menu at its button. */
    private boolean bottom;
    /** How far the sheet is dragged down by its header (px). */
    private float drag;
    static final int SHEET_ROW_DP = 56, SHEET_MAX_W_DP = 640, SHEET_TOP_GAP_DP = 72, SHEET_RADIUS_DP = 28;
    static final float SCRIM = 0.32f;

    /** Handle, the item's art / title / subtitle, and a divider; dragging it down closes the sheet. */
    private View sheetHeader(MainActivity m, String title, String subtitle, String artUrl) {
        LinearLayout h = new LinearLayout(m);
        h.setOrientation(LinearLayout.VERTICAL);
        View handle = new View(m);
        android.graphics.drawable.GradientDrawable hd = new android.graphics.drawable.GradientDrawable();
        hd.setCornerRadius(Ui.dpf(2));
        hd.setColor(popText2());
        handle.setBackground(hd);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(Ui.dp(32), Ui.dp(4));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.topMargin = Ui.dp(16);
        hl.bottomMargin = Ui.dp(12);
        h.addView(handle, hl);
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(16));
        if (artUrl != null) {
            Img.ArtView art = new Img.ArtView(m, 6);
            art.setUrl(artUrl);
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(Ui.dp(52), Ui.dp(52));
            al.rightMargin = Ui.dp(16);
            row.addView(art, al);
        }
        LinearLayout texts = new LinearLayout(m);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(m, title == null ? "" : title, 17, Ui.semibold, popText());
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView st = Ui.text(m, subtitle, 14, Ui.regular, popText2());
            st.setSingleLine(true);
            st.setEllipsize(android.text.TextUtils.TruncateAt.END);
            st.setPadding(0, Ui.dp(2), 0, 0);
            texts.addView(st);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(row);
        View div = new View(m);
        div.setBackgroundColor(Ui.dark ? 0x26FFFFFF : 0x1F000000);
        h.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(1))));
        h.setOnTouchListener(new OnTouchListener() {
            float y0; long t0;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (closing) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: y0 = e.getRawY(); t0 = e.getEventTime(); return true;
                    case MotionEvent.ACTION_MOVE: drag = Math.max(0f, e.getRawY() - y0); onProgress(); return true;
                    case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: {
                        float speed = (e.getRawY() - y0) / Math.max(1f, e.getEventTime() - t0) * 1000f;
                        if (drag > Math.min(Ui.dpf(96), target.height() / 3f) || (drag > Ui.dpf(16) && speed > Ui.dpf(800))) dismiss();
                        else settleDrag();
                        return true;
                    }
                }
                return false;
            }
        });
        return h;
    }

    /** A sheet row: the icon in front of a large label (the item's state, like a running timer, in the accent). */
    private View sheetRow(MainActivity m, Entry e, int fg) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        // one line is 56dp; a long label (a lyric line, a source's status) wraps to up to three lines
        r.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(24), Ui.dp(12));
        r.setMinimumHeight(Ui.dp(SHEET_ROW_DP));
        int col = e.checked ? Ui.ACCENT : fg;
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24));
        il.rightMargin = Ui.dp(20);
        Icons.IconView iv = new Icons.IconView(m, e.icon != 0 ? e.icon : Icons.NOTE, 22, col);
        if (e.icon == 0) iv.setVisibility(INVISIBLE);
        r.addView(iv, il);
        TextView t = Ui.text(m, e.title, 17, Ui.regular, col);
        t.setMaxLines(3);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.setBackground(Widgets.ripple());
        if (e.stays) {
            r.setOnClickListener(v -> { if (e.run != null) e.run.run(); if (e.retitle != null) t.setText(e.retitle.get()); });
        } else {
            r.setOnClickListener(v -> { dismiss(); if (e.run != null) postDelayed(e.run, 140); });
        }
        return r;
    }

    /** A drag that did not close the sheet springs back. */
    private void settleDrag() {
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(drag, 0f);
        a.setDuration(220);
        a.setInterpolator(new android.view.animation.DecelerateInterpolator());
        a.addUpdateListener(x -> { if (!closing) { drag = (float) x.getAnimatedValue(); onProgress(); } });
        a.start();
    }

    /** The sheet at progress k (0 hidden below the window, 1 up), moved down by the drag. */
    private void placeSheet(float k) {
        float dy = (1f - k) * target.height() + drag;
        cur.set(target);
        cur.offset(0, dy);
        blobRadius = Ui.dpf(SHEET_RADIUS_DP);
        applyMaterial(1f);
        glass.alpha = 1f;
        card.setAlpha(1f);
        card.setScaleX(1f);
        card.setScaleY(1f);
        card.setTranslationY(dy);
        invalidate();
    }

    private GlassMenu(MainActivity m, RectF anchor, List<Entry> entries, boolean darkStyle) { this(m, anchor, entries, darkStyle, false); }

    private GlassMenu(MainActivity m, RectF anchor, List<Entry> entries, boolean darkStyle, boolean bottomSheet) {
        super(m);
        main = m;
        bottom = bottomSheet;
        dark = Ui.dark;
        pop = darkStyle;
        this.anchor = new RectF(anchor);
        setWillNotDraw(false);
        // one material from the first frame to the last: the same blur as the bars, and every optical value
        // blended continuously from the button it grows out of (see onProgress) — no jump in frost or tint
        glass.blurDp = Ui.barBlur();
        glass.strokeColor = darkStyle ? popStroke() : Ui.glassStroke();
        glass.rawTint = darkStyle;
        int fg = darkStyle ? popText() : Ui.text();
        boolean anyCheck = false;
        for (Entry e : entries) anyCheck |= e.checked || e.checkable;
        textStartDp = anyCheck ? 12 + 22 + 8 : 18;

        list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
        if (bottomSheet) list.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        for (Entry e : entries) {
            if (bottomSheet) { list.addView(sheetRow(m, e, fg), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)); continue; }
            LinearLayout r = new LinearLayout(m);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.dp(anyCheck ? 12 : 18), 0, Ui.dp(18), 0);
            if (anyCheck) {
                Icons.IconView ck = new Icons.IconView(m, Icons.CHECK, 17, Ui.ACCENT);
                ck.setVisibility(e.checked ? VISIBLE : INVISIBLE);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22));
                cl.rightMargin = Ui.dp(8);
                r.addView(ck, cl);
            }
            TextView t = Ui.text(m, e.title, 16, Ui.regular, fg);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (e.icon != 0) {
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22));
                il.leftMargin = Ui.dp(14);
                r.addView(new Icons.IconView(m, e.icon, 19, fg), il);
            }
            r.setBackground(Widgets.ripple());
            if (e.stays) {
                r.setOnClickListener(v -> {
                    if (e.run != null) e.run.run();
                    if (e.retitle != null) t.setText(e.retitle.get());
                });
            } else {
                r.setOnClickListener(v -> { dismiss(); if (e.run != null) postDelayed(e.run, 140); });
            }
            list.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(46)));
        }
        scroll = new ScrollView(m);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card = new LinearLayout(m);
        card.setOrientation(LinearLayout.VERTICAL);
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setAlpha(0f);
        addView(card, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // (critically damped: it comes to rest once, with no overshoot that reads as a tremble; user 2026-12-01)
        p.stiffness = 520f;
        p.damping = 1f;
        p.onUpdate = this::onProgress;
        p.onEnd = () -> {
            if (closing) {
                restoreSource();
                main.root.removeView(this);
            }
        };
        cur.set(anchor);
        blobRadius = anchor.height() / 2f;
        // (the header pill stays visible while the One UI popup card scales cleanly from its corner)
    }

    /** The middle of the part of the window the menu stays in (the pages beside the split's player, or the window). */
    private float regionMid;

    /** The window's safe area insets (system bars and display cutout), px: left, top, right, bottom. */
    private int[] safeInsets() {
        int l = 0, t = Ui.statusInset, r = 0, b = Math.max(Ui.navInset, Ui.gestureInset);
        android.view.WindowInsets wi = getRootWindowInsets();
        if (wi != null) {
            android.graphics.Insets in = wi.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            l = Math.max(l, in.left); t = Math.max(t, in.top); r = Math.max(r, in.right); b = Math.max(b, in.bottom);
        }
        return new int[]{l, t, r, b};
    }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(w, h);
        float W = getMeasuredWidth(), H = getMeasuredHeight();
        int[] in = safeInsets();
        float edgeH = Ui.dpf(W >= Ui.dpf(600) ? EDGE_H_WIDE_DP : EDGE_H_DP), edgeV = Ui.dpf(EDGE_V_DP);
        float minX = in[0] + edgeH, maxX = W - in[2] - edgeH;
        float minY = in[1] + edgeV, maxY = H - in[3] - edgeV;
        // (user 12-03 15:55, 와이드 폴드 split, the account menu over the player: "스플릿 뷰에서 위젯 팝업 탐색메뉴 안에만"):
        // a menu from a button on the pages beside the split's player stays on the pages
        int pi = main != null ? main.playerInsetPx() : 0;
        regionMid = W / 2f;
        if (pi > 0 && !bottom && anchor != null && anchor.centerX() < W - pi) {
            maxX = Math.min(maxX, W - pi - edgeH);
            regionMid = (W - pi) / 2f;
        }
        if (bottom) { measureSheet(W, H, in); return; }
        int maxW = (int) Math.max(Ui.dp(112), Math.min(Ui.dp(Math.max(minWDp, sheet ? 340 : 280)), maxX - minX));
        card.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int cw = Math.min(maxW, Math.max(Ui.dp(Math.max(minWDp, sheet ? 248 : 200)), card.getMeasuredWidth()));
        card.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int natural = card.getMeasuredHeight();

        // vertical: down from the button if it fits, else up, else the side with more room (ListPopupWindow's rule)
        float aTop = Ui.clamp(anchor.top, minY, maxY), aBottom = Ui.clamp(anchor.bottom, minY, maxY);
        float below = maxY - aTop, above = aBottom - minY;
        if (natural <= below) openDown = true;
        else if (natural <= above) openDown = false;
        else openDown = below >= above;
        // never the whole window: one row's height stays free to tap outside
        float cap = Math.min(openDown ? below : above, (maxY - minY) - Ui.dpf(ROW_DP));
        int ch = (int) Math.max(Math.min(natural, cap), Math.min(natural, Ui.dpf(ROW_DP) * 2f));
        boolean scrolls = ch < natural;
        card.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
        // a list that scrolls says so: its scroll bar stays on
        scroll.setScrollbarFadingEnabled(!scrolls);
        float top = openDown ? aTop : aBottom - ch;
        top = Ui.clamp(top, minY, Math.max(minY, maxY - ch));

        // horizontal: start edge on the button's start edge, or end on its end for a button on the end half
        boolean alignEnd = anchor.centerX() > regionMid;
        float left = alignEnd ? anchor.right - cw : anchor.left;
        // a player popover from a button in the middle (the Hi-Res badge) opens centred on it
        if (sheet && Math.abs(anchor.centerX() - W / 2f) < W / 6f) left = anchor.centerX() - cw / 2f;
        left = Ui.clamp(left, minX, Math.max(minX, maxX - cw));
        target.set(left, top, left + cw, top + ch);
    }

    /**
     * The bottom sheet: full width up to {@link #SHEET_MAX_W_DP} (centred), its bottom past the window's bottom by its corner
     * radius so only the top corners are round, the rows kept clear of the navigation bar, and no higher than
     * {@link #SHEET_TOP_GAP_DP} below the status bar.
     */
    private void measureSheet(float W, float H, int[] in) {
        float R = Ui.dpf(SHEET_RADIUS_DP);
        int cw = (int) Math.min(W - in[0] - in[2], Ui.dpf(SHEET_MAX_W_DP));
        card.setPadding(0, 0, 0, in[3] + (int) R);
        card.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int natural = card.getMeasuredHeight();
        int ch = (int) Math.min(natural, H + R - in[1] - Ui.dpf(SHEET_TOP_GAP_DP));
        card.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
        scroll.setScrollbarFadingEnabled(ch >= natural);
        float left = in[0] + (W - in[0] - in[2] - cw) / 2f;
        target.set(left, H + R - ch, left + cw, H + R);
        openDown = false;
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        card.layout((int) target.left, (int) target.top, (int) target.left + card.getMeasuredWidth(), (int) target.top + card.getMeasuredHeight());
        if (!closing && p.target == 0f && p.value == 0f) p.to(1f);
    }

    /** One UI popup card: scales from the corner nearest its anchor and fades in. */
    private void onProgress() {
        float v = p.value;
        if (bottom) { placeSheet(Ui.clamp(v, 0f, 1f)); return; }
        if (closing) { onClosing(Ui.clamp(v, 0f, 1f)); return; }
        // One UI 8.5/9.x popup card: clean corner-anchored scale 0.78 -> 1.0 + alpha fade, no liquid blob
        float sc = Ui.lerp(0.9f, 1f, Ui.clamp(v, 0f, 1f));
        float px = pivotX();
        float py = openDown ? target.top : target.bottom;
        float l = px - (px - target.left) * sc, t = py - (py - target.top) * sc;
        cur.set(l, t, l + target.width() * sc, t + target.height() * sc);
        blobRadius = Ui.dpf(26f) * sc;
        applyMaterial(Ui.clamp(v, 0f, 1f));
        glass.alpha = Ui.clamp(v * 1.4f, 0f, 1f);
        float ca = Ui.clamp((v - 0.15f) / 0.65f, 0f, 1f);
        card.setAlpha(ca);
        card.setPivotX(px - target.left);
        card.setPivotY(py - target.top);
        card.setScaleX(sc);
        card.setScaleY(sc);
        invalidate();
    }

    /**
     * Closing: a short fade with a slight shrink toward the anchor corner. The glass and its rows leave together
     * (rows first), and the button it came from fades back in during the second half, so no empty pane lingers.
     */
    private void onClosing(float k) {
        float sc = Ui.lerp(0.9f, 1f, k);
        float px = pivotX();
        float py = openDown ? target.top : target.bottom;
        float l = px - (px - target.left) * sc, t = py - (py - target.top) * sc;
        cur.set(l, t, l + target.width() * sc, t + target.height() * sc);
        blobRadius = Ui.dpf(26f) * sc;
        applyMaterial(k);
        glass.alpha = Ui.clamp((k - 0.1f) / 0.6f, 0f, 1f);
        glass.shadowAlpha *= glass.alpha;
        card.setAlpha(Ui.clamp((k - 0.4f) / 0.6f, 0f, 1f));
        card.setPivotX(px - target.left);
        card.setPivotY(py - target.top);
        card.setScaleX(sc);
        card.setScaleY(sc);
        if (source != null && !restored) source.setAlpha(1f - Ui.clamp(k / 0.5f, 0f, 1f));
        invalidate();
    }

    /** The card grows from the side of its button: a corner, or the button's middle for a centred popover. */
    private float pivotX() {
        if (sheet) return Ui.clamp(anchor.centerX(), target.left, target.right);
        return anchor.centerX() > regionMid ? target.right : target.left;
    }

    private float blobRadius;
    private boolean restored;
    private final android.graphics.RenderNode extraNode = new android.graphics.RenderNode("menu-extra");

    /** Draws what the menu grew out of (header pill icons or the tapped button), riding along with the drop. */
    private void drawGlyph(Canvas c, float a) {
        if (a <= 0.01f) return;
        float s = Ui.clamp(Math.min(cur.width() / Math.max(1f, anchor.width()), cur.height() / Math.max(1f, anchor.height())), 0.7f, 1.12f);
        c.save();
        // a popover covers its button, so the button sinks into the glass where it stands
        if (!sheet) {
            c.translate(cur.centerX(), cur.centerY());
            c.scale(s, s);
            c.translate(-anchor.centerX(), -anchor.centerY());
        }
        if (source != null) {
            float[] o = Glass.abs(source), me = Glass.abs(this);
            int sc = c.saveLayerAlpha(null, (int) (255 * a));
            c.translate(o[0] - me[0], o[1] - me[1]);
            source.draw(c);
            c.restoreToCount(sc);
        }
        c.restore();
    }

    private void restoreSource() {
        if (restored || source == null) return;
        restored = true;
        HIDDEN_SOURCES.remove(source);
        // the drop has shrunk back onto the button with the button's copy inside it: swap in place
        source.animate().cancel();
        source.setAlpha(1f); source.setScaleX(1f); source.setScaleY(1f);
    }

    @Override protected void onDetachedFromWindow() {
        restoreSource();
        super.onDetachedFromWindow();
    }

    /** Over the player, rows sit on moving artwork, so the open sheet keeps a little more frost there. */
    private boolean overPlayer() { return main.np != null && main.np.getVisibility() == VISIBLE; }

    /**
     * k = 0: exactly the material of what it grew from (header pill = bar glass; a plain button = clear glass),
     * k = 1: the open menu. Everything in between is a straight blend, so the frost never jumps.
     */
    private void applyMaterial(float k) {
        // one material for the whole life of the menu: the same frost and tint folded, unfolding and open
        glass.tint = pop ? popTint() : overPlayer() ? Ui.menuTint() : Ui.barTint();
        glass.blurDp = Ui.barBlur();
        // header pill → menu: a little more room sampled around it as it grows
        glass.padDp = Ui.lerp(15f, 17f, k);
        glass.shadowAlpha = Ui.lerp(0f, 0.22f, k);
        float v = p.value;
        // full-strength glass at every size; a drop from a plain button only fades in over its first few frames
        glass.alpha = Ui.clamp(v / 0.1f, 0f, 1f);
    }

    @Override protected void dispatchDraw(Canvas c) {
        long t0 = FrameStats.begin("menu");
        try { drawMenu(c); } finally { FrameStats.end("menu", t0); }
    }

    private void drawMenu(Canvas c) {
        if (bottom) {
            // the scrim fades with the sheet's travel (and lightens as it is dragged down)
            float shown = target.height() <= 0 ? 0f : Ui.clamp(1f - (cur.top - target.top) / target.height(), 0f, 1f);
            c.drawColor(android.graphics.Color.argb((int) (255 * SCRIM * shown), 0, 0, 0));
        }
        glass.shapes(cur, Math.min(blobRadius, Math.min(cur.width(), cur.height()) / 2f), null, 0, null, 0);
        // what the glass frosts: the player (when open over it) plus the button's own glyphs, which blur away as the
        // menu grows and come back as it shrinks
        float v = p.value;
        float swell = Ui.clamp((v - 0.28f) / 0.72f, 0f, 1f);
        float inA = 1f - Ui.clamp(swell * 2.2f, 0f, 1f);
        boolean overNp = main.np != null && main.np.getVisibility() == VISIBLE && main.np.recorded;
        boolean glyph = !closing && inA > 0.01f && source != null && c.isHardwareAccelerated();
        if (glyph || overNp) {
            extraNode.setPosition(0, 0, getWidth(), getHeight());
            android.graphics.RecordingCanvas rc = extraNode.beginRecording(getWidth(), getHeight());
            try {
                if (overNp) rc.drawRenderNode(main.np.node);
                if (glyph) drawGlyph(rc, inA);
            } finally { extraNode.endRecording(); }
            glass.extra = extraNode;
        } else glass.extra = null;
        glass.draw(c, this, main.backdrop);
        // a crisp copy on top hands over to the frosted one within the first moments of the morph
        float topA = 1f - Ui.clamp(v / 0.3f, 0f, 1f);
        if (!closing && topA > 0.01f && source != null) drawGlyph(c, topA);
        c.save();
        c.clipRect(cur);
        super.dispatchDraw(c);
        c.restore();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !target.contains(e.getX(), e.getY())) {
            dismiss();
        }
        return true;
    }

    void dismiss() {
        if (closing) return;
        closing = true;
        // critically damped and quick (~200ms): no undershoot that would leave a faint pane behind
        p.stiffness = 900f;
        p.damping = 1f;
        p.to(0f);
    }

    static boolean dismissAny(ViewGroup root) {
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            View v = root.getChildAt(i);
            if (v instanceof GlassMenu) { ((GlassMenu) v).dismiss(); return true; }
        }
        return false;
    }
}
