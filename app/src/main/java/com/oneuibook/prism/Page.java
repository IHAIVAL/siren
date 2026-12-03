package com.oneuibook.prism;

import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A scrolling screen with an optional large title that collapses into the fixed header. */
abstract class Page extends FrameLayout {
    final MainActivity main;
    final Scroll scroll;
    final LinearLayout content;
    TextView bigTitle;
    /** The big title sits in the header pill's row ({@link #addBigTitle}). */
    boolean titleInHeaderRow;
    String title;
    int[] headerIcons = {Icons.QUEUE, Icons.PROFILE};
    boolean back;
    boolean grouped;
    private boolean started;
    Runnable onPullRefresh;
    private TextView pullBadge;

    final class Scroll extends ScrollView {
        private float pullStartY = -1f;
        private float pullDist = 0f;
        private boolean pulling = false;

        Scroll() {
            super(Page.this.getContext());
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
            setClipToPadding(false);
        }

        @Override protected void onScrollChanged(int l, int t, int ol, int ot) {
            super.onScrollChanged(l, t, ol, ot);
            main.onPageScroll(Page.this, t, t - ot);
            Page.this.onScrolled(t);
        }

        @Override public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
            if (onPullRefresh != null) {
                int act = ev.getActionMasked();
                if (act == android.view.MotionEvent.ACTION_DOWN) {
                    pullStartY = getScrollY() <= 2 ? ev.getRawY() : -1f;
                    pulling = false;
                    pullDist = 0f;
                } else if (act == android.view.MotionEvent.ACTION_MOVE) {
                    if (getScrollY() <= 2) {
                        if (pullStartY < 0f) pullStartY = ev.getRawY();
                        float dy = ev.getRawY() - pullStartY;
                        if (dy > Ui.dpf(14)) {
                            pulling = true;
                            pullDist = Math.min(Ui.dpf(104), (dy - Ui.dpf(14)) * 0.55f);
                            updatePullVisual(pullDist);
                        } else if (pulling) {
                            pullDist = 0f;
                            updatePullVisual(0f);
                        }
                    } else if (pulling) {
                        pulling = false;
                        pullDist = 0f;
                        updatePullVisual(0f);
                    }
                } else if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) {
                    if (pulling) {
                        boolean trigger = act == android.view.MotionEvent.ACTION_UP && pullDist >= Ui.dpf(56);
                        pulling = false;
                        pullStartY = -1f;
                        if (trigger) {
                            showRefreshingVisual();
                            onPullRefresh.run();
                        } else {
                            resetPullVisual();
                        }
                    }
                }
            }
            return super.dispatchTouchEvent(ev);
        }
    }

    private void ensurePullBadge() {
        if (pullBadge != null) return;
        pullBadge = Ui.text(getContext(), "당겨서 새로고침", 12.5f, Ui.semibold, Ui.ACCENT);
        pullBadge.setGravity(android.view.Gravity.CENTER);
        pullBadge.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(8));
        android.graphics.drawable.GradientDrawable bg = Ui.round(Ui.card(), 100);
        bg.setStroke(Math.max(1, Ui.dp(0.8f)), Ui.alpha(Ui.ACCENT, 0.35f));
        pullBadge.setBackground(bg);
        pullBadge.setElevation(Ui.dpf(4));
        pullBadge.setAlpha(0f);
        pullBadge.setVisibility(GONE);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
        lp.topMargin = Ui.statusInset + Ui.dp(56);
        addView(pullBadge, lp);
    }

    private void updatePullVisual(float dist) {
        ensurePullBadge();
        content.setTranslationY(dist * 0.65f);
        float frac = Ui.clamp(dist / Ui.dpf(56), 0f, 1f);
        pullBadge.setVisibility(frac > 0.05f ? VISIBLE : GONE);
        pullBadge.setAlpha(frac);
        pullBadge.setTranslationY(dist * 0.45f - Ui.dpf(12) * (1f - frac));
        pullBadge.setText(frac >= 1f ? "놓으면 새로고침" : "당겨서 새로고침");
    }

    private void showRefreshingVisual() {
        ensurePullBadge();
        pullBadge.setVisibility(VISIBLE);
        pullBadge.setAlpha(1f);
        pullBadge.setText("새로고침 중...");
        content.animate().translationY(Ui.dpf(36)).setDuration(180).setInterpolator(Ui.EMPHASIZED).start();
        pullBadge.postDelayed(this::resetPullVisual, 550);
    }

    private void resetPullVisual() {
        content.animate().translationY(0f).setDuration(240).setInterpolator(Ui.EMPHASIZED).start();
        if (pullBadge != null) {
            pullBadge.animate().alpha(0f).translationY(-Ui.dpf(10)).setDuration(200).setInterpolator(Ui.EMPHASIZED)
                    .withEndAction(() -> pullBadge.setVisibility(GONE)).start();
        }
    }

    Page(MainActivity m, String title, boolean largeTitle) {
        super(m);
        main = m;
        this.title = title;
        scroll = new Scroll();
        content = new LinearLayout(m);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyInsets();
        if (largeTitle) addBigTitle();
    }

    void applyInsets() {
        int top = Ui.statusInset + Ui.dp(largeTop() ? 64 : 60);
        content.setPadding(0, top, 0, main.bottomPadding());
    }

    boolean largeTop() { return true; }

    /** Moves the header-row title so its letters' ink, not its line box, is centred on the row. */
    void centreTitleInk() {
        if (bigTitle == null || !titleInHeaderRow || bigTitle.getLineCount() != 1) return;
        CharSequence t = bigTitle.getText();
        android.graphics.Rect ink = new android.graphics.Rect();
        bigTitle.getPaint().getTextBounds(t.toString(), 0, t.length(), ink);
        if (ink.height() <= 0) return;
        float line = bigTitle.getLayout() == null ? bigTitle.getLineHeight() / 2f
                : bigTitle.getTotalPaddingTop() + (bigTitle.getLayout().getLineTop(0) + bigTitle.getLayout().getLineBottom(0)) / 2f;
        float inkMid = bigTitle.getBaseline() + ink.exactCenterY();
        bigTitle.setTranslationY(line - inkMid);
    }

    void addBigTitle() {
        // G style sub-pages (except long-title detail lists like LocalListPage) show their title cleanly in the top bar
        boolean gRoot = !back;
        boolean gSubClean = back && !(this instanceof Pages.LocalListPage);
        bigTitle = Ui.text(getContext(), title, gRoot ? 34 : 36, Ui.bold, Ui.text());
        bigTitle.setLetterSpacing(-0.02f);
        if (gSubClean) {
            // keep bigTitle non-null for scroll helpers, collapsed invisibly so content starts right under "< Title"
            bigTitle.setVisibility(GONE);
            content.addView(bigTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
            return;
        }
        // long names (album titles…) shrink and wrap instead of being cut off: up to 3 lines, 36sp down to 24sp
        int avail = Ui.screenW - main.contentInsetPx() - Ui.dp(44);
        float size = Math.min(gRoot ? 34f : 36f, fitTitleSize(title, avail));
        bigTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size);
        bigTitle.setSingleLine(false);
        bigTitle.setMaxLines(3);
        bigTitle.setLineSpacing(0, 1.05f);
        titleInHeaderRow = false;
        if (gRoot && !(this instanceof Pages.LocalListPage)) {
            // (user 2026-12-01 "홈. 탐색 이 제목 글자들을 사용자 아이콘 열 좌측에 정렬해. 그러고 전체를 끌어올려", mock-up
            // approved: the title sits at the left of the header pill's row, centred on it, and the page starts right
            // under that row; it no longer centres on a phone page, so it doesn't move when the side panel opens)
            titleInHeaderRow = true;
            bigTitle.setGravity(android.view.Gravity.START);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            // (the header's pill: statusInset + 14dp, 46dp tall (Header.layoutRects); the content starts at its top padding)
            int top = Ui.dp(14 + 23) - bigTitle.getLineHeight() / 2 - Ui.dp(largeTop() ? 64 : 60);
            lp.setMargins(Ui.dp(24), top, Ui.dp(24), Ui.dp(10));
            content.addView(bigTitle, lp);
            // (user 2026-12-03 "홈이랑 계정 버튼이랑 정렬좀 맞추고": the line box was centred on the pill's row, but the
            // letters sit low in it; the letters' own ink is centred on the row instead)
            bigTitle.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> centreTitleInk());
            // (the title reaches up into the content's top padding: drawn there, not cut away by it)
            content.setClipToPadding(false);
            return;
        }
        if (gRoot) {
            boolean wideScreen = main.tabletUi();
            // One UI 8.5/9.x Expanding App Bar: comfortable breathing room in G style
            // (user 2026-12-01, "홈 글자 옮겨다니는거": beside the side panel the title stays at the left as on the
            // whole window, instead of centring and sliding across while the panel opens and closes)
            boolean left = wideScreen || main.playerInsetPx() > 0;
            bigTitle.setGravity(left ? android.view.Gravity.START : android.view.Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            int topM = Ui.dp(wideScreen ? 14 : (Ui.cover() ? 20 : 34));
            int botM = Ui.dp(wideScreen ? 10 : (Ui.cover() ? 14 : 20));
            lp.setMargins(Ui.dp(24), topM, Ui.dp(24), botM);
            content.addView(bigTitle, lp);
            return;
        }
        boolean oneLine = lines(title, avail, size) <= 1;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                oneLine ? Ui.dp(50) : ViewGroup.LayoutParams.WRAP_CONTENT);
        // short 16:10 cover screens: tighter title spacing so more content fits
        lp.setMargins(Ui.dp(24), Ui.dp(Ui.cover() ? 4 : 14), Ui.dp(20), Ui.dp(Ui.cover() ? 0 : 6));
        content.addView(bigTitle, lp);
    }

    /** How many lines {@code s} takes at {@code sp} in {@code width} px with the big-title font. */
    private static int lines(String s, int width, float sp) {
        if (s == null || s.isEmpty() || width <= 0) return 1;
        android.text.TextPaint p = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Ui.bold);
        p.setTextSize(Ui.sp(sp));
        p.setLetterSpacing(-0.01f);
        return android.text.StaticLayout.Builder.obtain(s, 0, s.length(), p, width).build().getLineCount();
    }

    /** Largest size (36 → 24sp) at which the title fits in one line, else in two, else three lines at 24sp. */
    static float fitTitleSize(String s, int width) {
        for (int maxLines = 1; maxLines <= 2; maxLines++)
            for (float sp = 36f; sp >= 26f; sp -= 2f) if (lines(s, width, sp) <= maxLines) return sp;
        return 24f;
    }

    void setGrouped(boolean g) {
        grouped = g;
        setBackgroundColor(g ? Ui.groupedBg() : Ui.bg());
    }

    /**
     * The playing album's colour wash ({@link AlbumTint}) behind a page opened from Explore (user 2026-12-02: "탐색메뉴
     * 앨범대표색 블러 이거 메뉴가 아니라 탐색창에서 하는 모든 인스턴스 배경에 적용": not only the Explore page itself but every
     * album, playlist, artist and category page opened from it). Null on other pages; Explore and Home keep their own.
     */
    AlbumTint wash;
    private final Runnable washListener = this::followWash;

    private void followWash() { if (wash != null) wash.onPlayer(main); }

    /** Puts the wash behind this page (fixed to the screen, as on Explore); it follows the song while the page shows. */
    void albumWash() {
        if (wash != null || scroll.getBackground() != null) return;
        wash = new AlbumTint();
        scroll.setBackground(wash);
        wash.onPlayer(main);
    }

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (wash == null) return;
        Player.listeners.remove(washListener);
        if (isVisible && isAttachedToWindow()) {
            Player.listeners.add(washListener);
            wash.onPlayer(main);
        }
    }

    @Override protected void onDetachedFromWindow() {
        Player.listeners.remove(washListener);
        super.onDetachedFromWindow();
    }

    /** Called when the page becomes visible; builds content once (again after a window size change, see {@link #stale}). */
    /** The page has been built at least once. */
    boolean isStarted() { return started; }

    void show() {
        if (stale && started) { rebuildInPlace(); return; }
        if (!started) {
            started = true;
            if (back && !(this instanceof Pages.LocalListPage) && bigTitle != null && bigTitle.getVisibility() == VISIBLE) {
                bigTitle.setVisibility(GONE);
                bigTitle.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
            }
            if (getBackground() == null) setBackgroundColor(grouped ? Ui.groupedBg() : Ui.bg());
            builds++;
            builtForW = pageW();
            builtScreenW = Ui.screenW;
            build();
        }
    }

    /**
     * Grid tiles that glide to their new cells when the side panel opens or closes (user 2026-12-01, the demo's "tiles
     * move in pairs"): each tile's key (its item) so the same tile is found again after the page is rebuilt.
     */
    static final java.util.WeakHashMap<android.view.View, String> TILES = new java.util.WeakHashMap<>();

    /** The tiles of this page now shown, by key. */
    java.util.Map<String, android.view.View> tiles() {
        java.util.Map<String, android.view.View> m = new java.util.HashMap<>();
        for (java.util.Map.Entry<android.view.View, String> e : TILES.entrySet()) {
            android.view.View v = e.getKey();
            if (v == null || !v.isAttachedToWindow() || v.getVisibility() != VISIBLE) continue;
            for (android.view.ViewParent q = v.getParent(); q != null; q = q.getParent()) {
                if (q == this) { m.put(e.getValue(), v); break; }
            }
        }
        return m;
    }

    /**
     * The page can be built again for a new width at once from what it already shows (no loading, no spinner): the side
     * panel's squeeze rebuilds such a page at its start so its tiles glide; any other page is rebuilt when it ends.
     */
    boolean rebuildsInstantly() { return false; }

    /**
     * The page's layout depends on its width (grids, two panes). One that is only rows and horizontal rails follows a
     * new width by itself, so the side panel's squeeze leaves it as it is (user 2026-12-01: explore "refreshing").
     */
    boolean rebuildsForWidth() { return true; }

    /** How many times the content was built (tests: a width change builds the page in front once). */
    int builds;

    /** Where {@link #slot()} puts new blocks (a side column in two-pane layouts); null = the page itself. */
    LinearLayout slotHost;

    void rebuild() {
        // (where the gliding views are now, when the page is rebuilt for a new width or while they still glide)
        String[] tags = glideTags();
        // (only the split beside the player: a fold, unfold or turn moves the whole window its own way)
        boolean widthChanged = builtForW >= 0 && pageW() != builtForW && builtScreenW == Ui.screenW;
        android.graphics.RectF[] was = null;
        if (tags != null && isAttachedToWindow() && isShown()
                && (widthChanged || android.os.SystemClock.uptimeMillis() < glideUntil)) {
            was = new android.graphics.RectF[tags.length];
            for (int i = 0; i < tags.length; i++) was[i] = windowRect(content.findViewWithTag(glideTag(tags[i])));
        }
        started = false;
        stale = false;
        slotHost = null;
        content.removeAllViews();
        if (bigTitle != null) addBigTitle();
        show();
        if (was != null) glideFrom(tags, was, widthChanged);
    }

    // ---- views that glide to their new places (user 2026-12-03, recordings: "플레이리스트 이미지 팅팅 튀는거 언제고쳐",
    // "아티스트 페이지도 튀고": the split opening or closing rebuilt the page for its new width and the cover, the artist's
    // photo and the titles jumped to their new places) ----

    /**
     * Tags of the views that move from where they were to their places in the page rebuilt for a new width (null: none).
     * A tag starting with "=" only moves (centred text keeps its size); the others also take their new size.
     */
    String[] glideTags() { return null; }

    /** The rest of the page fades in around the gliding views when the width changed (a layout of another kind). */
    boolean glideFadesRest() { return false; }

    /** How long the views take to their new places. */
    static final long GLIDE_MS = 420;

    /** The page width the content was last built for (-1: not built yet). */
    private int builtForW = -1, builtScreenW = -1;
    /** The views glide until then; a rebuild meanwhile goes on from where they are on screen. */
    private long glideUntil;
    /** How many glides were started (tests). */
    int glides;

    private int pageW() { return Ui.screenW - main.contentInsetPx(); }

    private static String glideTag(String t) { return t.startsWith("=") ? t.substring(1) : t; }

    /** Where {@code v} is drawn in the window now (its move and size included), or null. */
    static android.graphics.RectF windowRect(android.view.View v) {
        if (v == null || !v.isAttachedToWindow() || v.getWidth() <= 0) return null;
        int[] at = new int[2];
        v.getLocationInWindow(at);
        return new android.graphics.RectF(at[0], at[1], at[0] + v.getWidth() * v.getScaleX(), at[1] + v.getHeight() * v.getScaleY());
    }

    /** Once the rebuilt page is laid out: each tagged view starts where {@code was} has it and glides to its place. */
    private void glideFrom(String[] tags, android.graphics.RectF[] was, boolean widthChanged) {
        content.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                content.getViewTreeObserver().removeOnPreDrawListener(this);
                java.util.List<android.view.View> moving = new java.util.ArrayList<>();
                for (int i = 0; i < tags.length; i++) {
                    android.view.View v = content.findViewWithTag(glideTag(tags[i]));
                    android.graphics.RectF now = windowRect(v);
                    if (now == null || was[i] == null || now.width() < 1f || now.height() < 1f) continue;
                    boolean moveOnly = tags[i].startsWith("=");
                    float sx = moveOnly ? 1f : was[i].width() / now.width(), sy = moveOnly ? 1f : was[i].height() / now.height();
                    float dx = moveOnly ? was[i].centerX() - now.centerX() : was[i].left - now.left;
                    float dy = moveOnly ? was[i].centerY() - now.centerY() : was[i].top - now.top;
                    if (Math.abs(dx) < 1f && Math.abs(dy) < 1f && Math.abs(sx - 1f) < 0.01f && Math.abs(sy - 1f) < 0.01f) continue;
                    v.animate().cancel();
                    v.setPivotX(0f);
                    v.setPivotY(0f);
                    v.setTranslationX(dx);
                    v.setTranslationY(dy);
                    v.setScaleX(sx);
                    v.setScaleY(sy);
                    v.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
                            .setDuration(GLIDE_MS).setInterpolator(Ui.EMPHASIZED).start();
                    moving.add(v);
                }
                if (moving.isEmpty()) return true;
                glides++;
                glideUntil = android.os.SystemClock.uptimeMillis() + GLIDE_MS;
                if (widthChanged && glideFadesRest()) fadeInExcept(content, moving);
                return true;
            }
        });
    }

    /** Fades in every leaf under {@code g} that is not (inside) one of {@code keep}. */
    static void fadeInExcept(ViewGroup g, java.util.List<android.view.View> keep) {
        for (int i = 0; i < g.getChildCount(); i++) {
            android.view.View c = g.getChildAt(i);
            if (keep.contains(c)) continue;
            boolean holds = false;
            for (android.view.View k : keep) {
                for (android.view.ViewParent p = k.getParent(); p != null; p = p.getParent()) if (p == c) { holds = true; break; }
                if (holds) break;
            }
            if (holds && c instanceof ViewGroup) { fadeInExcept((ViewGroup) c, keep); continue; }
            c.setAlpha(0f);
            c.animate().alpha(1f).setStartDelay(120).setDuration(260).start();
        }
    }

    abstract void build();

    // ---- window size changes (fold / unfold, rotation, split-screen resizing; docs/PLAN.md M3 step 5) ----

    /** Built for an older window size: rebuilt the next time it is shown, at {@link #anchor}. */
    boolean stale;
    /** Where the reader was when the window size changed (null: at the top, or not built yet). */
    Anchor anchor;

    /**
     * The topmost visible row: its child-index path under {@link #content}, its text (to find it again after a
     * rebuild that changed the layout) and how far its top was from the top of the visible area.
     */
    static final class Anchor {
        final int[] path;
        final String text;
        /**
         * A row of cells side by side (a grid row): the text of its first cell, to find the row that holds that cell when
         * the new width has another number of columns (null for other rows).
         */
        final String cell;
        final int offset;

        Anchor(int[] path, String text, String cell, int offset) { this.path = path; this.text = text; this.cell = cell; this.offset = offset; }
    }

    /** Text of the first cell when {@code v} is a row of two or more cells that all hold text, else null. */
    private static String firstCell(android.view.View v) {
        if (!(v instanceof LinearLayout) || ((LinearLayout) v).getOrientation() != LinearLayout.HORIZONTAL) return null;
        LinearLayout g = (LinearLayout) v;
        String first = null;
        int cells = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            android.view.View c = g.getChildAt(i);
            if (c.getVisibility() != VISIBLE || c.getHeight() <= 0) continue;
            String t = textOf(c);
            if (t.isEmpty()) return null;
            if (first == null) first = t;
            cells++;
        }
        return cells >= 2 ? first : null;
    }

    /** Rows are found by going down through vertical lists (slots, groups, cards of rows) only. */
    private static boolean opensUp(android.view.View v) {
        return v instanceof LinearLayout && ((LinearLayout) v).getOrientation() == LinearLayout.VERTICAL
                && ((LinearLayout) v).getChildCount() > 0;
    }

    private static String textOf(android.view.View v) {
        StringBuilder sb = new StringBuilder();
        textOf(v, sb);
        return sb.length() > 400 ? sb.substring(0, 400) : sb.toString();
    }

    private static void textOf(android.view.View v, StringBuilder sb) {
        if (sb.length() > 400 || v.getVisibility() == GONE) return;
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) textOf(g.getChildAt(i), sb);
        }
    }

    /** The row at the top of the visible area (below the header), or null at the very top / before the first layout. */
    Anchor captureAnchor() {
        if (!started || content.getHeight() <= 0 || scroll.getScrollY() <= 0) return null;
        int viewTop = scroll.getScrollY() + content.getPaddingTop();
        java.util.List<Integer> path = new java.util.ArrayList<>();
        ViewGroup g = content;
        int gy = 0;
        android.view.View hit = null;
        int hitTop = 0;
        while (true) {
            android.view.View found = null;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.view.View c = g.getChildAt(i);
                if (c.getVisibility() != VISIBLE || c.getHeight() <= 0) continue;
                if (gy + c.getBottom() > viewTop) { found = c; path.add(i); break; }
            }
            if (found == null) break;
            hit = found;
            hitTop = gy + found.getTop();
            if (!opensUp(found)) break;
            g = (ViewGroup) found;
            gy = hitTop;
        }
        if (hit == null) return null;
        int[] p = new int[path.size()];
        for (int i = 0; i < p.length; i++) p[i] = path.get(i);
        return new Anchor(p, textOf(hit), firstCell(hit), hitTop - viewTop);
    }

    /** Remembers the reader's place before the window size changes (before the views are laid out at the new size). */
    void keepAnchor() {
        if (anchor == null) anchor = captureAnchor();
    }

    /** The window size changed: rebuild now (the page in front) or the next time it is shown. */
    /**
     * The width beside the player's side panel or the sidebar changed (not the window): by default as
     * {@link #screenChanged}; a page whose layout follows a new width by itself can just resize what it shows.
     */
    void insetChanged(boolean now) { screenChanged(now); }

    void screenChanged(boolean now) {
        if (!started) return;
        keepAnchor();
        if (now) rebuildInPlace(); else stale = true;
    }

    /** Rebuilds for the current window size and scrolls back to the row that was at the top. */
    void rebuildInPlace() {
        Anchor a = anchor != null ? anchor : captureAnchor();
        anchor = null;
        stale = false;
        rebuild();
        restoreAnchor(a);
    }

    /** Content top of the view at {@code path} if its text is {@code text} (or any text, if {@code text} is null). */
    private int[] atPath(int[] path, String text) {
        android.view.View v = content;
        int y = 0;
        for (int i : path) {
            if (!(v instanceof ViewGroup) || i >= ((ViewGroup) v).getChildCount()) return null;
            v = ((ViewGroup) v).getChildAt(i);
            y += v.getTop();
        }
        if (v.getVisibility() != VISIBLE || v.getHeight() <= 0) return null;
        if (text != null && !text.equals(textOf(v))) return null;
        return new int[]{y, v.getHeight()};
    }

    /** First row (same walk as {@link #captureAnchor()}) with this text: its content top and height. */
    private static int[] findText(ViewGroup g, int gy, String text) {
        for (int i = 0; i < g.getChildCount(); i++) {
            android.view.View c = g.getChildAt(i);
            if (c.getVisibility() != VISIBLE || c.getHeight() <= 0) continue;
            int top = gy + c.getTop();
            if (text.equals(textOf(c))) return new int[]{top, c.getHeight()};
            if (opensUp(c)) {
                int[] r = findText((ViewGroup) c, top, text);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** First row of cells (same walk as {@link #captureAnchor()}) with a cell of this text: its content top and height. */
    private static int[] findCell(ViewGroup g, int gy, String cell) {
        for (int i = 0; i < g.getChildCount(); i++) {
            android.view.View c = g.getChildAt(i);
            if (c.getVisibility() != VISIBLE || c.getHeight() <= 0) continue;
            int top = gy + c.getTop();
            if (opensUp(c)) {
                int[] r = findCell((ViewGroup) c, top, cell);
                if (r != null) return r;
            } else if (c instanceof LinearLayout && firstCell(c) != null) {
                ViewGroup row = (ViewGroup) c;
                for (int j = 0; j < row.getChildCount(); j++)
                    if (row.getChildAt(j).getVisibility() == VISIBLE && cell.equals(textOf(row.getChildAt(j)))) return new int[]{top, c.getHeight()};
            }
        }
        return null;
    }

    /**
     * Scrolls so the anchored row is back where it was. Content that loads later moves it, so this follows every
     * layout for 1.5 s and stops as soon as the user scrolls.
     */
    void restoreAnchor(Anchor a) {
        if (a == null) return;
        final long until = android.os.SystemClock.uptimeMillis() + 1500;
        content.addOnLayoutChangeListener(new OnLayoutChangeListener() {
            int set = -1;
            @Override public void onLayoutChange(android.view.View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (android.os.SystemClock.uptimeMillis() > until || (set >= 0 && scroll.getScrollY() != set)) {
                    content.removeOnLayoutChangeListener(this);
                    return;
                }
                boolean byText = !a.text.isEmpty();
                int[] row = byText ? atPath(a.path, a.text) : null;
                if (row == null && byText) row = findText(content, 0, a.text);
                // a grid with another number of columns: the row that now holds the first cell of the anchored row
                if (row == null && a.cell != null) row = findCell(content, 0, a.cell);
                // not (yet) there by its text: the same place in the list for now
                if (row == null) row = atPath(a.path, null);
                if (row == null) return;
                int offset = Math.max(-row[1] / 2, Math.min(a.offset, scroll.getHeight() / 2));
                scroll.scrollTo(0, Math.max(0, row[0] - content.getPaddingTop() - offset));
                set = scroll.getScrollY();
            }
        });
        content.requestLayout();
    }

    void onScrolled(int y) {}

    /** 0 → large title fully visible, 1 → small header title shown. */
    float titleProgress() {
        int y = scroll.getScrollY();
        if (back && !(this instanceof Pages.LocalListPage)) return 1f;
        if (bigTitle == null) return Ui.clamp((y - Ui.dp(140)) / (float) Ui.dp(24), 0f, 1f);
        // (a title in the header's row: the small one comes in as soon as the big one goes under the status bar)
        float start = bigTitle.getTop() - Ui.statusInset - (titleInHeaderRow ? 0 : Ui.dp(24));
        return Ui.clamp((y - start) / (float) Ui.dp(22), 0f, 1f);
    }

    float blurProgress() { return Ui.clamp(scroll.getScrollY() / (float) Ui.dp(20), 0f, 1f); }

    void scrollToTop() { scroll.smoothScrollTo(0, 0); }

    /** Adds a lazily-filled block so async sections keep their order. */
    LinearLayout slot() {
        LinearLayout s = new LinearLayout(getContext());
        s.setOrientation(LinearLayout.VERTICAL);
        (slotHost != null ? slotHost : content).addView(s,
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }
}
