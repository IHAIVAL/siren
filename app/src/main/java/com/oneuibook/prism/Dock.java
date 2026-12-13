package com.oneuibook.prism;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.text.Editable;
import android.text.InputType;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;

/**
 * Floating bottom chrome. Phones: one glass pill with the tabs and search, the music bar above it. Tablet-sized windows: one
 * row at the bottom with the tab pill (tabs, then search as its last slot) and the music bar. Search mode morphs the
 * search slot over the whole pill into a field.
 */
final class Dock extends FrameLayout {
    interface Listener {
        void onTab(int index, boolean reselect);
        void onMini();
        /** Unfolded / wide windows: the music bar's full-screen button opens the player full screen (no split). */
        default void onMiniFull() {}
        /**
         * User 2026-12-01/02 (drag to open the split, following the finger): a drag up on the music bar starts; true when
         * the player follows it ({@link #onMiniDrag}, {@link #onMiniDragEnd}), false for the usual open.
         */
        default boolean onMiniDragStart() { return false; }
        /** The drag is {@code dy} px above where it went down. */
        default void onMiniDrag(float dy) {}
        /** Let go {@code dy} px up, moving up at {@code vy} px/s (negative: up). */
        default void onMiniDragEnd(float dy, float vy) {}
        void onSearch();
        void onExitSearch();
        void onQuery(String q, boolean submit);
        /** The bar's source switch ({@link NavTabs#SOURCE}) was tapped. */
        default void onSourceSwitch() {}
        /** The glyph and the name of tab {@code tab} ({@link #SOURCE_TAB}: the source switch). */
        default int tabIcon(int tab) { return tab >= 0 && tab < 4 ? TAB_ICONS[tab] : Icons.HOME; }
        default String tabLabel(int tab) { return ""; }
    }

    /** (user 2026-12-01: no sidebar any more; the tablet row starts at the window's left) */
    private float contentLeft() { return 0f; }

    // ---- player side panel (tablet): it takes the right-hand part, the chrome stays in the rest ----
    /** Width of the player's side panel and its 0..1 progress (content area = [left, W - playerW·playerP]). */
    private float playerW, playerP, playerTarget;
    private ValueAnimator playerAnim;

    /** The player opened (px > 0) or closed (0) its side panel: the chrome slides over to the area left beside it. */
    void setPlayerInset(int px) {
        boolean wasTablet = tablet;
        float[] g = getWidth() > 0 ? snapshot() : null;
        float to = px > 0 ? 1f : 0f;
        if (px > 0) playerW = px;
        if (to == playerTarget && (px == 0 || playerP == to)) { kindFollows(wasTablet, g); requestLayout(); invalidate(); return; }
        playerTarget = to;
        if (playerAnim != null) playerAnim.cancel();
        // (user 2026-12-02, "사이드 바 쪼그라듬" on 0.9.201: the pages take their new width at once (STILL_SPLIT), but the
        // bar still narrowed over 460 ms and re-shaped itself in front of the panel; it takes its place at once too)
        if (MainActivity.STILL_SPLIT) {
            playerAnim = null;
            playerP = to;
            layoutGeometry();
            if (!lensX.running && lift.value < 0.01f) lensX.snap(slotCenter(selected));
            requestLayout();
            invalidate();
            return;
        }
        playerAnim = Ui.animate(playerP, to, 460, Ui.EMPHASIZED, a -> {
            playerP = (float) a.getAnimatedValue();
            layoutGeometry();
            if (!lensX.running && lift.value < 0.01f) lensX.snap(slotCenter(selected));
            invalidate();
        });
        kindFollows(wasTablet, g);
        requestLayout();   // the search field's width follows the area
    }

    /**
     * U1 6.2: the side panel made the pages' area phone-sized (or tablet-sized again): the bar re-shapes itself into the
     * other kind, growing out of where it was (as on fold / unfold).
     */
    private void kindFollows(boolean wasTablet, float[] g) {
        if (getWidth() <= 0) return;
        layoutGeometry();
        if (tablet != wasTablet && g != null) morphFrom(g);
    }

    private float contentRight() { return tablet ? playerW * playerP : 0f; }

    /** Tablet tab pill: no button before the tabs (user 2026-12-01: the sidebar is gone). */
    private float lead() { return 0f; }

    static final int[] TAB_ICONS = {Icons.HOME, Icons.EXPLORE, Icons.LIBRARY, Icons.SETTINGS};

    private final Glass.Backdrop backdrop;
    private Listener listener;
    int selected;
    /**
     * The tabs the bar shows, left to right (user 2026-12-02, "탭 추가하기 최대 네 개": chosen in Settings, see
     * {@link NavTabs}): the activity's tab numbers, or {@link #SOURCE_TAB} for the source switch. Search is not among
     * them: it is a slot of its own at the end {@link #searchLeft} says.
     */
    private int[] slotTabs = {0, 1, 2};
    /** Search (and the tablet's music bar) at the bar's left end (user 2026-12-02, the bar's "button side"). */
    private boolean searchLeft;
    /** The search slot's and the source switch's places among the tabs (not tabs of the activity). */
    static final int SEARCH_TAB = -2, SOURCE_TAB = -3;

    // geometry state
    float search;          // 0..1 animated
    private ValueAnimator searchAnim;
    private int imeOffset;
    final RectF pill = new RectF(), circle = new RectF(), lens = new RectF(), mini = new RectF();
    private final RectF tmp = new RectF();

    private final Glass.Surface barGlass = new Glass.Surface();
    private final Glass.Surface miniGlass = new Glass.Surface();

    private final Ui.Spring lensX = new Ui.Spring(420f, 0.72f, 0.4f);
    private final Ui.Spring lift = new Ui.Spring(560f, 0.78f, 0.002f);
    private final Ui.Spring miniPress = new Ui.Spring(700f, 0.9f, 0.002f);
    private final Ui.Spring searchPress = new Ui.Spring(700f, 0.9f, 0.002f);
    private final Ui.Spring barPress = new Ui.Spring(520f, 0.85f, 0.002f);
    private VelocityTracker vt;
    private float lensVel;
    /**
     * One UI 9.5 tabs (user 2026-12-01, "하단 바 애니메이션 좀 맞춰봐" with a One UI 9 / 9.5 Phone app recording): a tap
     * moves the selection to the tab within one frame, no slide, no fade, no press mark (as the recording shows, and as
     * SESL's bottom navigation does: its transition runs for 0 ms). The search morph is quick too ({@link #SEARCH_MS}).
     */
    static final long SEARCH_MS = 280;

    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint sub = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint art = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix artM = new Matrix();
    private Bitmap artBmp;
    private float artPop = 1f;
    private String artUrl;
    /** The song the bar names: the one playing, once its cover is there (see onPlayer). */
    private Player.Track shownTrack;
    private boolean artLoading;
    /** The longest the bar keeps naming the song before while the new cover loads. */
    static final long SHOW_WAIT_MS = 900L;
    private final Runnable showTrackLate = () -> { shownTrack = Player.track; invalidate(); };

    final EditText field;
    private boolean miniVisible;
    private float miniShow;          // animated 0..1
    private ValueAnimator miniShowAnim;

    // touch
    private static final int T_NONE = 0, T_TAB = 1, T_SEARCH = 2, T_MINI = 3, T_MINI_PLAY = 4, T_MINI_NEXT = 5, T_HOME_CIRCLE = 6, T_MINI_FULL = 7, T_MINI_DRAG = 8, T_FOLD_TAB = 9;
    private int touch = T_NONE;
    /** The tab a finger went down on (it chooses that tab only if it comes up there). */
    private int pressTab = -1;
    private float downX, downY;
    private boolean dragging;

    Dock(Context c, Glass.Backdrop backdrop) {
        super(c);
        this.backdrop = backdrop;
        setWillNotDraw(false);
        setClipChildren(false);
        label.setTypeface(Ui.semibold);
        label.setTextSize(Ui.sp(12f));
        label.setTextAlign(Paint.Align.CENTER);
        title.setTypeface(Ui.semibold);
        title.setTextSize(Ui.sp(14f));
        sub.setTypeface(Ui.regular);
        sub.setTextSize(Ui.sp(12f));

        // the tab pill is mostly white glass with only a light frost, so text behind stays legible
        barGlass.blurDp = 2.5f;
        barGlass.padDp = 17f;
        // the music bar is far clearer and lets the colours behind come through vividly
        miniGlass.blurDp = 2f;
        miniGlass.padDp = 17f;
        barGlass.moving = miniGlass.moving = true;

        Runnable inv = this::invalidate;
        lensX.onUpdate = inv;
        lift.onUpdate = inv;
        miniPress.onUpdate = inv;
        searchPress.onUpdate = inv;
        barPress.onUpdate = inv;

        field = new EditText(c);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setHint(R.string.search_hint);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        field.setTextColor(Ui.text());
        field.setHintTextColor(Ui.text2());
        field.setTypeface(Ui.regular);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(0, 0, 0, 0);
        field.setVisibility(GONE);
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable e) { if (listener != null) listener.onQuery(e.toString(), false); }
        });
        field.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                if (listener != null) listener.onQuery(field.getText().toString(), true);
                hideIme();
                return true;
            }
            return false;
        });
        progressLine = new ProgressLine(c);
        addView(progressLine, 0, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addView(field, new LayoutParams(1, 1));
        Player.listeners.add(playerListener);
        onPlayer();
    }

    private final Runnable playerListener = this::onPlayer;

    void setListener(Listener l) { listener = l; }

    /** The tabs to show, left to right, and the end search sits at (see {@link #slotTabs}). */
    void setSlots(int[] tabs, boolean searchAtLeft) {
        slotTabs = tabs.clone();
        searchLeft = searchAtLeft;
        layoutGeometry();
        lensX.snap(slotCenter(selected));
        requestLayout();
        invalidate();
    }

    int[] slots() { return slotTabs.clone(); }

    void select(int i, boolean animate) {
        selected = i;
        layoutGeometry();
        lensX.snap(slotCenter(i));
        invalidate();
    }

    void setImeOffset(int px) {
        if (px == imeOffset) return;
        imeOffset = px;
        invalidate();
    }

    // ---- state animations ----
    /** True while the dock's own animations run (redraw needed even when the page is idle). */
    boolean animating() {
        return (morphAnim != null && morphAnim.isRunning()) || lensX.running || lift.running || miniPress.running || searchPress.running || barPress.running
                || (searchAnim != null && searchAnim.isRunning()) || (collapseAnim != null && collapseAnim.isRunning())
                || (miniShowAnim != null && miniShowAnim.isRunning()) || (playerAnim != null && playerAnim.isRunning()) || artPop < 1f;
    }

    /**
     * User 2026-12-01 ("하단바 설정버튼 우상단 이미지에 통합"): Settings left the tabs for the profile menu at the top
     * right; its page is still tab 3. The slots show home, explore, library (and search on the phone).
     */
    private int slotCount() { return slotTabs.length + (tablet ? 0 : 1); }
    /**
     * Tabs in the tablet row's pill (home, explore, library). Search is a fourth slot at the pill's right end, as wide as a
     * tab (user 2026-12-02, "검색이 바에서 독립하는데?": no longer a circle of its own beside the pill); {@link #circle} is
     * that slot.
     */
    private float rowTabs() { return Math.max(1, slotTabs.length); }
    /** The tab a slot shows ({@link #SEARCH_TAB}: search, on phones a slot of the pill). */
    private int tabOfSlot(int s) {
        int n = slotTabs.length;
        if (!tablet) {
            if (searchLeft) { if (s == 0) return SEARCH_TAB; s--; }
            else if (s >= n) return SEARCH_TAB;
        }
        return slotTabs[Math.max(0, Math.min(n - 1, s))];
    }
    /** The slot that shows tab {@code t} (-1: a tab not in the bar, such as Settings when it is not chosen). */
    private int slotOfTab(int t) {
        int n = slotTabs.length, lead = !tablet && searchLeft ? 1 : 0;
        if (t == SEARCH_TAB) return tablet ? -1 : (searchLeft ? 0 : n);
        for (int i = 0; i < n; i++) if (slotTabs[i] == t) return i + lead;
        return -1;
    }

    /**
     * The phone's bar folds while a page scrolls down (user 2026-12-02 "커버 위아래가 짧아서 탐색시 불편. 원본 prism에서는
     * 스크롤 내리면 하단바 접히고 재생바가 아래로 들어갔는데 ... one ui 9.5 ... 검색창만 남기고 하단바가 접히는", for every bar
     * phone and the Fold's cover): the tabs fold into a search button at the bar's right end and the music bar comes down
     * beside it, so one row is left instead of two. Scrolling back up, a tab change, a new page or search unfold it.
     * Tablets and the wide phone row (music bar already beside the tabs) never fold.
     */
    void setCollapsed(boolean c) {
        // (user 2026-12-02: the folding can be switched off in Settings → Bottom bar)
        // (user 12-03, "곡 없는데 하단바 축소": the fold makes room for the music bar beside the search button; with no
        // song there is no music bar, so the tabs stay whole)
        float target = c && folds() && search < 0.01f && Player.track != null && NavTabs.collapses(getContext()) ? 1f : 0f;
        // slow scrolls call this on every scroll event: never restart an animation already heading there
        if (target == collapseTarget && ((collapseAnim != null && collapseAnim.isRunning()) || Math.abs(collapse - target) < 0.001f)) return;
        collapseTarget = target;
        if (collapseAnim != null) collapseAnim.cancel();
        collapseAnim = Ui.animate(collapse, target, COLLAPSE_MS, Ui.EMPHASIZED, a -> {
            collapse = (float) a.getAnimatedValue();
            keepLensOnTab();
            invalidate();
        });
    }

    /** How far the phone's bar is folded (0 open, 1 folded), and where it is heading. */
    float collapse;
    private float collapseTarget;
    private ValueAnimator collapseAnim;
    static final long COLLAPSE_MS = 340;

    /** Only the phone's two-tier bar folds (not tablets, not the wide phone row). */
    private boolean folds() {
        int W = getWidth() > 0 ? getWidth() : Ui.screenW, H = getHeight() > 0 ? getHeight() : Ui.screenH;
        return !tabletFor(W, H) && W / Ui.density < PHONE_ROW_MIN_W;
    }

    /**
     * The tab pill folds or unfolds (search): the selection follows the selected tab's slot of the pill as it is
     * now, so a tab changed while the pill was folded is the one highlighted when it unfolds (not where the lens was aimed
     * inside the folded pill).
     */
    private void keepLensOnTab() {
        if (lift.value >= 0.01f || touch == T_TAB) return;
        layoutGeometry();
        lensX.snap(slotCenter(selected));
    }

    boolean isCollapsed() { return collapse > 0.5f; }

    void setSearchMode(boolean on) {
        if (on) setCollapsed(false);
        if (searchAnim != null) searchAnim.cancel();
        if (on) {
            field.setVisibility(VISIBLE);
            field.requestFocus();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            postDelayed(() -> imm.showSoftInput(field, 0), 120);
        } else {
            hideIme();
            field.setText("");
        }
        searchAnim = Ui.animate(search, on ? 1f : 0f, SEARCH_MS, Ui.EMPHASIZED, a -> {
            search = (float) a.getAnimatedValue();
            // only hide the field once the closing morph has finished (not on the opening's first frame)
            if (!on && search <= 0.001f) field.setVisibility(GONE);
            keepLensOnTab();
            invalidate();
        });
    }

    boolean inSearch() { return search > 0.5f; }

    void hideIme() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(field.getWindowToken(), 0);
        field.clearFocus();
    }

    private void onPlayer() {
        // (play / pause, a new song: the progress line starts or stops moving)
        progressLine.invalidate();
        progressLine.sync();
        boolean vis = Player.track != null;
        if (vis != miniVisible) {
            miniVisible = vis;
            if (miniShowAnim != null) miniShowAnim.cancel();
            // (on a tablet the row makes room for the music bar as it comes)
            miniShowAnim = Ui.animate(miniShow, vis ? 1f : 0f, 420, Ui.EMPHASIZED, a -> { miniShow = (float) a.getAnimatedValue(); keepLensOnTab(); invalidate(); });
        }
        Player.Track tr = Player.track;
        String u = tr == null ? null : tr.artSmall;
        if (u != null && !u.equals(artUrl)) {
            artUrl = u;
            // (user 12-03 19:38: the bar's title changed before its cover did; the song shown changes as one, title, artist
            // and cover together, once the cover is there, or after a short wait without it)
            if (artBmp == null) shownTrack = tr;
            removeCallbacks(showTrackLate);
            postDelayed(showTrackLate, SHOW_WAIT_MS);
            artLoading = true;
            Img.load(u, b -> {
                if (!u.equals(artUrl)) return;
                artLoading = false;
                if (artBmp != null && b != null) {
                    // brief scale-through so the mini cover visibly changes with the song
                    Ui.animate(0f, 1f, 360, Ui.EMPHASIZED, an -> { artPop = (float) an.getAnimatedValue(); invalidate(); });
                }
                if (b != null || artBmp == null) {
                    artBmp = b;
                    if (b != null) art.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                    miniWash = b == null ? null : washOf(b);
                }
                removeCallbacks(showTrackLate);
                shownTrack = Player.track;
                invalidate();
            });
        } else if (!artLoading) {
            shownTrack = tr;
        }
        invalidate();
    }

    /** Height of the chrome above the bottom edge, for page bottom padding. */
    /**
     * Where the bar's parts are now, in window pixels, for the self test (user 2026-12-02, "하단바 쏠림·순간이동"): the
     * tab pill, the search circle, the music bar, and the area the bar lives in (the window less the player's panel).
     */
    org.json.JSONObject selfTestLayout() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            int[] l = new int[2];
            getLocationInWindow(l);
            o.put("pill", box(pill, l)).put("circle", box(circle, l)).put("mini", box(mini, l));
            o.put("area", new org.json.JSONArray().put(l[0] + Math.round(contentLeft())).put(l[0] + Math.round(getWidth() - contentRight())));
            o.put("tablet", tablet).put("search", search).put("density", Ui.density);
        } catch (Exception ignored) {}
        return o;
    }

    /** CI (12-05, the 0.20.0 ↔ Siren Next comparison): the tab pill, the search circle and the music bar, in screen pixels. */
    String ciRects() {
        if (!isShown() || getAlpha() < 0.05f) return "";
        int[] l = new int[2];
        getLocationOnScreen(l);
        StringBuilder sb = new StringBuilder();
        String[] names = {"dock", "dock_search", "mini"};
        RectF[] rs = {pill, circle, mini};
        for (int i = 0; i < rs.length; i++) {
            if (rs[i].isEmpty() || rs[i].width() <= 1f) continue;
            sb.append(names[i]).append('=').append(Math.round(rs[i].left + l[0])).append(',').append(Math.round(rs[i].top + l[1])).append(',')
                .append(Math.round(rs[i].right + l[0])).append(',').append(Math.round(rs[i].bottom + l[1])).append(' ');
        }
        return sb.toString() + "dock_collapsed=" + isCollapsed() + " ";
    }

    private static org.json.JSONArray box(RectF r, int[] l) {
        org.json.JSONArray a = new org.json.JSONArray();
        if (r.isEmpty()) return a;
        a.put(Math.round(r.left + l[0])).put(Math.round(r.top + l[1])).put(Math.round(r.right + l[0])).put(Math.round(r.bottom + l[1]));
        return a;
    }

    int chromeHeight() {
        int W = getWidth() > 0 ? getWidth() : Ui.screenW, H = getHeight() > 0 ? getHeight() : Ui.screenH;
        int row = areaTablet(W, H) ? Ui.dp(ROW_H + ROW_M) : W / Ui.density >= PHONE_ROW_MIN_W ? Ui.dp(64 + 16) : Ui.dp(64 + 7 + 50 + 16);
        int est = Ui.navInset + (int) raise() + row;
        // laid out: never less than what the bar really covers (the tabs, and the music bar where it shows)
        if (getHeight() > 0 && pill.height() > 0f) {
            float top = pill.top;
            if (mini.width() > 1f && mini.height() > 0f) top = Math.min(top, mini.top);
            est = Math.max(est, (int) Math.ceil(getHeight() - top));
        }
        return est;
    }

    // ---- geometry (proportions tuned by hand) ----
    /** Tablet-sized window: one bottom row (tab pill, search circle, music bar) instead of the phone's pill and bar. */
    boolean tablet;

    /**
     * Tablet bottom row: its height, the gap between its parts and the margin to the content area's edges (dp).
     * (user 2026-12-01, "태블릿 모드 하단바 크기변경하지 말고 큰채로 고정": as tall as the phone's tab bar, the big one the
     * row used to turn into beside the player's side panel, and it stays this row and size when the panel opens)
     */
    static final float ROW_H = 66f, ROW_GAP = 8f, ROW_M = 16f;
    /** Tablet music bar: the most it takes, and below what width it shows only the cover and play / pause (dp). */
    static final float MINI_MAX = 560f, MINI_FULL = 220f;
    /** The tablet music bar is too narrow for the title: cover and play / pause only. */
    private boolean miniCompact;

    /**
     * Width of one tab in the tablet pill, in a content area {@code cw} wide with a sidebar button {@code ld} wide: 9% of
     * the row (56-96dp), narrower (down to 52dp) when the music bar ({@code mv} = how far it is shown) is short of room.
     */
    private static float rowTabW(float cw, float ld, float mv, float tabs) {
        float m = Ui.dpf(ROW_M), gap = Ui.dpf(ROW_GAP), h = Ui.dpf(ROW_H), full = Ui.dpf(MINI_FULL);
        float tw = Ui.clamp((cw - 2f * m) * 0.09f, Ui.dpf(76), Ui.dpf(112));
        float room = cw - 2f * m - ld - (tabs + 1f) * tw - gap;
        if (room < full) tw = Math.max(Ui.dpf(68), tw - mv * (full - room) / (tabs + 1f));
        return tw;
    }

    /**
     * The tablet row's tab width: as in the whole window without the player ({@code W - cl}, the music bar as shown
     * there), so opening the player beside the pages moves nothing; where that pill would not fit in the pages' area
     * {@code cw}, the widest that does (the tabs' left end stays put).
     */
    private float keptTabW(float W, float cl, float cw, float ld, float mv) {
        float cw0 = W - cl;
        float tw0 = rowTabW(cw0, ld, miniShow, rowTabs());
        // (user 2026-12-03 01:08 KST, the Tab, "태블릿은 하단바 사이즈가 달라짐": the tabs were the whole window's width
        // without the player and narrower beside it; they take the width that fits beside the panel in both, so the bar
        // keeps one size and place whether or not the player is open)
        float panel = playerW > 0f ? playerW : NowPlaying.sideInset(Math.round(W));
        float split = Math.min(cw, W - cl - panel);
        float fit = (split - 2f * Ui.dpf(ROW_M) - ld) / (rowTabs() + 1f);
        return Math.min(tw0, Math.max(Ui.dpf(52), fit));
    }

    static boolean tabletFor(int wPx, int hPx) { return ScreenClass.tabletBrowseWindow(wPx, hPx); }

    /**
     * The tablet row in a tablet-sized window, whether or not the player's side panel is open (user 2026-12-01,
     * "태블릿 모드 하단바 크기변경하지 말고 큰채로 고정"; was U1 6.2: the phone's bar where the pages' area beside the panel
     * is phone-sized, so the bar changed shape and size as the panel opened). The pages still follow their own area.
     */
    private boolean areaTablet(int wPx, int hPx) { return tabletFor(wPx, hPx); }

    /** The pages' width now (the window less the side panel as far as it has come in). */
    private float areaW(float W) { return W - playerW * playerP; }


    /** "Raise bottom floating controls" setting (default 8dp above the navigation area). */
    static final int RAISE_DEFAULT = 18;
    private float raise() { return Ui.dpf(MainActivity.prefs(getContext()).getInt("raise_dp", RAISE_DEFAULT)); }
    private float bottomY() { return getHeight() - Math.max(Ui.navInset + raise(), imeOffset + Ui.dpf(10)); }

    // ---- fold / unfold: the new screen's chrome grows out of where it was on the previous screen ----
    private float[] morphFrom;
    private float morph = 1f;
    private ValueAnimator morphAnim;

    /** Geometry in screen fractions, saved across the activity re-creation that a fold/unfold causes. */
    float[] snapshot() {
        float W = Math.max(1, getWidth()), H = Math.max(1, getHeight());
        return new float[]{W, H, pill.left / W, pill.top / H, pill.right / W, pill.bottom / H,
                circle.left / W, circle.top / H, circle.right / W, circle.bottom / H,
                mini.left / W, mini.top / H, mini.right / W, mini.bottom / H};
    }

    /** Starts the bar → tablet (or tablet → bar, cover ↔ tablet…) morph from a {@link #snapshot()} of the other screen. */
    void morphFrom(float[] g) {
        if (g == null || g.length < 14) return;
        morphFrom = g;
        if (morphAnim != null) morphAnim.cancel();
        morph = 0f;
        // (one timeline with the player's cover and the header: Motion, user 2026-12-02 foldable motion)
        morphAnim = Ui.animate(0f, 1f, Motion.RESIZE_MS, Motion.SPATIAL, a -> { morph = (float) a.getAnimatedValue(); invalidate(); });
        morphAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { morph = 1f; morphFrom = null; layoutGeometry(); lensX.snap(slotCenter(selected)); invalidate(); }
        });
        invalidate();
    }

    private void morphRect(RectF r, int i) {
        float W = getWidth(), H = getHeight();
        float l = morphFrom[i] * W, t = morphFrom[i + 1] * H, rr = morphFrom[i + 2] * W, b = morphFrom[i + 3] * H;
        if (rr - l < 1 || b - t < 1) return;   // wasn't on screen before (e.g. no music bar)
        r.set(Ui.lerp(l, r.left, morph), Ui.lerp(t, r.top, morph), Ui.lerp(rr, r.right, morph), Ui.lerp(b, r.bottom, morph));
    }

    private void layoutGeometry() {
        layoutGeometry0();
        if (morphFrom != null && morph < 1f) {
            morphRect(pill, 2);
            morphRect(circle, 6);
            morphRect(mini, 10);
        }
    }

    private void layoutGeometry0() {
        foldTab.setEmpty();
        float W = getWidth(), H = getHeight();
        if (W <= 0) return;
        tablet = areaTablet((int) W, (int) H);
        float gap = Ui.dpf(8);
        if (tablet) {
            // one row at the bottom of the content area (right of the sidebar, left of the player's side panel):
            // [sidebar button + tabs] [search] [music bar]
            float cl = contentLeft(), cr = contentRight(), cw = W - cl - cr;
            float h = Ui.dpf(ROW_H), m = Ui.dpf(ROW_M);
            float bottom = bottomY(), top = bottom - h;   // (bottomY rides above the keyboard)
            float ld = lead();
            // the music bar: with a song, and not while the player is open beside the pages (it is the player)
            float mv = miniShow * (1f - playerP);
            // (user 2026-12-02, "태블릿에서 분할 열면 밀리는 그거": the tabs shrank to the pages' area as the player opened
            // beside them, so the bar slid and narrowed; they keep the width they have in the whole window while that
            // still fits beside the panel)
            float tw = keptTabW(W, cl, cw, ld, mv);
            float pw = ld + rowTabs() * tw;
            // (user 12-03 "이제 5:5라서 하단바도 5:5": the row is split as the screen is, like the unfolded phone's row:
            // the tabs and search centred in the left half, the music bar centred in the right half, where the player
            // opens; the halves are the window's without the player, so opening it moves nothing on the left)
            float half = (W - cl) / 2f;
            float mw = Math.max(0f, Math.min(half - 2f * m, Ui.dpf(MINI_MAX)));
            float mc = cl + half + half / 2f;
            float mLeft = mc - mw / 2f * mv, mRight = mc + mw / 2f * mv;
            if (mv <= 0.001f) { mLeft = mRight = mc; }
            float group = pw + tw;
            float lc = Ui.lerp(cl + cw / 2f, cl + half / 2f, Math.max(miniShow, playerP));
            // (never past where the pages end once the player opens beside them (the tablet's panel is wider than half):
            // measured with the open panel's width even while it is closed, so opening it moves nothing)
            float panelW = playerW > 0f ? playerW : NowPlaying.sideInset(Math.round(W));
            float pagesEnd = W - panelW - m;
            float left = Math.max(cl + m, Math.min(lc - group / 2f, pagesEnd - group));
            float cRight = left + group;
            // the pill holds the tabs and, at its right end, the search slot; in search the slot spreads over the
            // whole pill as the field; the music bar stays on the right
            pill.set(left, top, cRight, bottom);
            searchSlotW = tw;
            circle.set(Ui.lerp(left + pw, left, search), top, cRight, bottom);
            mini.set(mLeft, top, mRight, bottom);
            miniCompact = mw < Ui.dpf(MINI_FULL);
            // (user 2026-12-02, the bar's button side: search and the music bar at the left end, the row mirrored in
            // the content area)
            if (searchLeft) { float ax = 2f * cl + cw; mirror(pill, ax); mirror(circle, ax); mirror(mini, ax); }
            return;
        }
        // phones: one centred floating pill holding tabs + search (One UI 8.5/9.x); search morphs the pill itself into
        // a search bar
        float bottom = bottomY();
        // (U1 6.2: beside the player's side panel, centred in the pages' area)
        float aw = areaW(W);
        // (user 2026-12-01, "하단바 둘 다 조금 더 두께 주고, 가운데로 더 늘려줘. 화면 최대 활용": 10dp from the
        // window's sides instead of 16, up to 460dp, and a little taller)
        float barW = Math.min(aw - Ui.dpf(PHONE_BAR_SIDE_DP * 2), Ui.dpf(PHONE_BAR_MAX_DP));
        // (user 2026-12-02, "검색 들어갈때 바 작아지려고 함": the bar keeps its height in search; it was 58dp there)
        float h = Ui.dpf(PHONE_TABS_H_DP);
        float gmh = Ui.dpf(PHONE_MINI_H_DP);
        circle.setEmpty();
        if (phoneRow((int) W)) {
            // (user 2026-12-01: a wide window with the phone's bar, the unfolded Fold, has the music bar beside the tabs
            // in one row, not above them; it gives its room up as the player's side panel opens)
            // (user 2026-12-01: laid out as the 50:50 split already, so opening the side panel does not shrink it: the
            // tabs centred in the left half, the music bar as wide and tall in the right half, where the panel opens)
            float half = (W - Ui.dpf(SplitRatio.BAND_DP)) / 2f;
            float bw = Math.min(half - Ui.dpf(PHONE_BAR_SIDE_DP * 2), Ui.dpf(PHONE_BAR_MAX_DP));
            float top = bottom - h;
            // without a song the tabs stay in the middle; beside the open panel they are centred in the pages' area
            // (user 2026-12-01: the tabs twitched as the panel opened: the music bar hides while the player is open, so
            // miniShow fell as playerP rose and the centre swung right and back; the open panel holds the left-half place)
            // (and both ends of the slide are measured on the area the panel leaves when it is open, not on the area
            // as far as the panel has come: that one swells in the middle of the slide and the tabs bulged right and back)
            float awEnd = playerW > 0f ? W - playerW : aw;
            float lc = Ui.lerp(Ui.lerp(W / 2f, half / 2f, Math.max(miniShow, playerP)), awEnd / 2f, playerP);
            float pw = Ui.lerp(bw, Math.min(awEnd - Ui.dpf(PHONE_BAR_SIDE_DP * 2), Ui.dpf(PHONE_BAR_MAX_DP)), playerP);
            pill.set(lc - pw / 2f, top, lc + pw / 2f, bottom);
            float mc = W - half / 2f;
            mini.set(mc - bw / 2f, top, mc + bw / 2f, bottom);
            return;
        }
        float left = (aw - barW) / 2f, top = bottom - h;
        pill.set(left, top, left + barW, bottom);
        float expBottom = top - Ui.dpf(8);
        mini.set(left, expBottom - gmh, left + barW, expBottom);
        float k = collapse;
        foldTab.setEmpty();
        if (k > 0f) {
            // folded: the tab pill parts into two squares, the first tab at the left end and search at the right end
            // (user 2026-12-02 "왼쪽에 홈 탭 버튼도 남겨야 할듯"), and the music bar comes down between them
            // (user 12-03, "정보량 너무 적다 좌우 버튼 작아지고 하단바는 길어져야할듯": the two buttons are smaller and
            // sit centred on the music bar's height, the music bar takes the room they give up)
            // (user 12-03 11:51, "축소할때 하단바 높이도 같이 줄여주기": the folded music bar is thinner too)
            float fmh = Ui.lerp(gmh, Ui.dpf(PHONE_FOLD_MINI_H_DP), k);
            float right = left + barW, sq = Ui.dpf(PHONE_FOLD_BTN_DP), fg = Ui.dpf(6);
            float sb = bottom - (fmh - sq) / 2f;
            float st = Ui.lerp(top, sb - sq, k), sbk = Ui.lerp(bottom, sb, k);
            pill.set(Ui.lerp(left, right - sq, k), st, right, sbk);
            foldTab.set(left, st, Ui.lerp(right, left + sq, k), sbk);
            float mb = Ui.lerp(expBottom, bottom, k);
            mini.set(Ui.lerp(left, left + sq + fg, k), mb - fmh, Ui.lerp(right, right - sq - fg, k), mb);
            // (search at the left end, user 2026-12-02: it folds into the button there and the first tab's button sits
            // at the right end)
            if (searchLeft) { mirror(pill, aw); mirror(foldTab, aw); mirror(mini, aw); }
        }
    }

    /** Mirrors {@code r} across the vertical line at {@code ax / 2}. */
    private static void mirror(RectF r, float ax) {
        if (r.isEmpty()) return;
        float l = ax - r.right, rr = ax - r.left;
        r.left = l;
        r.right = rr;
    }

    /** The folded bar's first-tab button (empty while the bar is open). */
    final RectF foldTab = new RectF();
    /** The tab the folded bar keeps beside search: the bar's first tab (the source switch when that is first). */
    private int foldTabIndex() { return slotTabs[0]; }

    /** The phone's bar in a window wide enough for the music bar beside the tabs (dp): the window's width, panel or not. */
    static final float PHONE_ROW_MIN_W = 700f, PHONE_ROW_MINI = 300f;
    /** Phone bars: side margin, widest, the tabs' and the music bar's heights (dp). */
    /** The folded phone bar's home and search buttons (dp; were as tall as the music bar, 71). */
    static final float PHONE_FOLD_BTN_DP = 48f, PHONE_FOLD_MINI_H_DP = 58f;
    static final float PHONE_BAR_SIDE_DP = 10f, PHONE_BAR_MAX_DP = 460f, PHONE_TABS_H_DP = 71f, PHONE_MINI_H_DP = 71f;   // (music bar 60 → 71, +18%: user 12-03, not the tablet's; the tabs as thick as it, user 12-03 "똑같이 맞추고")
    private boolean phoneRow(int W) { return !tablet && W / Ui.density >= PHONE_ROW_MIN_W; }

    private float slotPadPx() { return Ui.dpf(5f); }
    private float axisStart() { return pill.left + lead() + (tablet && searchLeft ? searchSlotW : 0f); }
    private float axisLen() { return pill.width() - lead() - (tablet ? searchSlotW : 0f); }
    /** Width of the tablet pill's search slot (its right end). */
    private float searchSlotW;
    private float slotW() { return (axisLen() - slotPadPx() * 2f) / (float) slotCount(); }
    /** Centre of the slot that shows tab {@code i} (Settings: off the pill's right end, so no slot looks chosen). */
    private float slotCenter(int i) {
        int sl = slotOfTab(i);
        if (sl < 0) return axisStart() + axisLen() + slotW();
        return axisStart() + slotPadPx() + slotW() * (sl + 0.5f);
    }

    /** The tab whose slot is at {@code a}. */
    private int slotAt(float a) {
        int i = (int) ((a - axisStart() - slotPadPx()) / slotW());
        return tabOfSlot(Math.max(0, Math.min(slotCount() - 1, i)));
    }

    private void computeLens() {
        float k = search;
        float sw = slotW();
        float l = lift.value;
        float thick = pill.height();
        // capsule matches one exact slot width so every tab sits dead-centre with symmetric margins
        // (user 2026-12-01, frosted glass, not Apple's: the capsule no longer swells out of the bar or stretches like a
        // liquid drop while dragged; it slides at its resting size)
        float len = sw;
        float th = thick - Ui.dpf(10);
        // the selection rides along with the morphing bar
        float a = morph < 1f && lift.value < 0.01f ? slotCenter(selected) : lensX.value;
        float cy = pill.centerY();
        if (k > 0) { a = Ui.lerp(a, pill.centerX(), k); len = Ui.lerp(len, pill.height() - Ui.dpf(8), k); }
        lens.set(a - len / 2f, cy - th / 2f, a + len / 2f, cy + th / 2f);
        if (l < 0.5f) clampInside(lens, pill, Ui.dpf(5));
        // (Settings in front: it has no slot, so no slot is lit)
        if (slotOfTab(selected) < 0 && l < 0.01f && k <= 0f) lens.setEmpty();
    }

    private static void clampInside(RectF r, RectF bounds, float inset) {
        float dx = 0, dy = 0;
        if (r.left < bounds.left + inset) dx = bounds.left + inset - r.left;
        else if (r.right > bounds.right - inset) dx = bounds.right - inset - r.right;
        if (r.top < bounds.top + inset) dy = bounds.top + inset - r.top;
        else if (r.bottom > bounds.bottom - inset) dy = bounds.bottom - inset - r.bottom;
        r.offset(dx, dy);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layoutGeometry();
        lensX.snap(slotCenter(selected));
        // (2026-12-02, Fold8 cover screen sideways: the pages took their bottom padding while the bar still had the old
        // window's size, and the end of a page sat under the bar) the pages pad again for the bar at its new size
        int ch = chromeHeight();
        if (ch != paddedFor && getContext() instanceof MainActivity) {
            paddedFor = ch;
            MainActivity a = (MainActivity) getContext();
            post(a::padPagesForDock);
        }
    }
    /** The chrome height the pages were last padded for from here. */
    private int paddedFor = -1;

    /**
     * Tablet search field: the span of the row's tab pill grown over the search circle (no sidebar button in search), in the
     * content area beside the sidebar / the player's side panel, as {@link #layoutGeometry0} lays it out.
     */
    private float tabletFieldSpan(int W) {
        float cw = W - (playerTarget > 0f ? playerW : 0f);
        float mv = miniVisible && playerTarget <= 0f ? 1f : 0f;
        // (the tabs keep the width that fits beside the panel with or without it, keptTabW; the field grows over them)
        return (rowTabs() + 1f) * keptTabW(W, 0f, cw, 0f, mv);
    }
    private int fieldLeft(int W, int H) {
        if (areaTablet(W, H)) return Ui.dp(ROW_M + 46);
        int aw = (int) areaW(W);
        int barW = Math.min(aw - Ui.dp(32), Ui.dp(420));
        return (aw - barW) / 2 + Ui.dp(46);
    }
    private int fieldWidth(int W, int H) {
        if (areaTablet(W, H)) return Math.max(1, (int) tabletFieldSpan(W) - Ui.dp(46 + 18));
        int barW = Math.min((int) areaW(W) - Ui.dp(32), Ui.dp(420));
        return Math.max(1, barW - Ui.dp(46 + 44));
    }

    @Override protected void onMeasure(int ws, int hs) {
        int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
        setMeasuredDimension(W, H);
        progressLine.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY));
        field.measure(MeasureSpec.makeMeasureSpec(fieldWidth(W, H), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Ui.dp(48), MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int W = r - l, H = b - t;
        int top = H - Ui.navInset - Ui.dp(8) - Ui.dp(48);
        int left = fieldLeft(W, H);
        field.layout(left, top, left + field.getMeasuredWidth(), top + field.getMeasuredHeight());
        progressLine.layout(0, 0, W, H);
        // (a window that no longer folds its bar, a tablet or the wide row, opens it at once)
        if (collapse > 0f && !folds()) { if (collapseAnim != null) collapseAnim.cancel(); collapse = collapseTarget = 0f; }
        layoutGeometry();
        if (!lensX.running && lift.value < 0.01f) lensX.snap(slotCenter(selected));
    }

    // ---- drawing ----
    /** True while {@link #drawMini} draws the progress under the bar's text ({@link #drawChild}). */
    private boolean drawingProgress;

    @Override protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
        // (the progress is drawn inside the music bar, under its text, not over everything with the other children)
        if (child == progressLine && !drawingProgress) return false;
        return super.drawChild(canvas, child, drawingTime);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        long t0 = FrameStats.begin("dock");
        try { drawDock(canvas); } finally { FrameStats.end("dock", t0); }
    }

    private void drawDock(Canvas canvas) {
        layoutGeometry();
        computeLens();
        float k = search;
        // field follows the morphing bubble (or the unified pill in G style)
        if (field.getVisibility() == VISIBLE) {
            RectF host = tablet ? circle : pill;
            field.setTranslationY(host.centerY() - (field.getTop() + field.getHeight() / 2f));
            field.setTranslationX(host.left + Ui.dpf(46) - field.getLeft());
            field.setAlpha(Ui.clamp((search - 0.4f) / 0.6f, 0f, 1f));
        }

        drawMini(canvas);

        drawBarAndLens(canvas, k);
        super.dispatchDraw(canvas);
    }

    private void drawBarAndLens(Canvas canvas, float k) {
        boolean hw = canvas.isHardwareAccelerated();
        float l = lift.value * (1f - k);
        // no lens: the selection capsule just grows and springs with the same lift (drawBar)
        drawBar(canvas, k, l);
    }

    private final Glass.Surface navGlass = new Glass.Surface();
    private final RectF navBand = new RectF();

    /**
     * User 12-03, the Tab with the button navigation bar ("반투명으로 떠서 뒤는 보이니까, 자꾸 하단바도 붕 떠보이고"): the
     * see-through system bar showed the pages scrolling under it and the floating bar hung over that strip. Where the
     * navigation bar has buttons, its strip gets the bar's own frosted glass, so the pages end there; the gesture handle
     * stays as it is.
     */
    private void drawNavBand(Canvas c) {
        if (!Ui.buttonNav || Ui.navInset <= 0 || getWidth() <= 0) return;
        navBand.set(0, getHeight() - Ui.navInset, getWidth(), getHeight());
        navGlass.shapes(navBand, 0f, null, 0, null, 0);
        navGlass.tint = Ui.barTint();
        navGlass.blurDp = Ui.barBlur();
        navGlass.draw(c, this, backdrop);
    }

    private void drawBar(Canvas c, float k, float l) {
        drawNavBand(c);
        // frosted glass: the pill and the search bubble
        // (the tablet's search slot is inside the pill: one glass shape on phones and tablets alike)
        if (!tablet && !foldTab.isEmpty()) barGlass.shapes(pill, cardR(pill), foldTab, cardR(foldTab), null, 0);
        else barGlass.shapes(pill, cardR(pill), null, 0, null, 0);
        barGlass.tint = Ui.barTint();
        barGlass.blurDp = Ui.barBlur();
        barGlass.draw(c, this, backdrop);

        // resting selection capsule
        float restA = (1f - k) * Ui.clamp(1f - collapse * 2.2f, 0f, 1f);
        if (slotOfTab(selected) < 0 && lift.value < 0.01f) restA = 0f;
        if (restA > 0.01f) {
            // G style: One UI 8.5/9.x crisp pill capsule (soft accent tint); A style: light-grey capsule
            int capCol = Ui.alpha(Ui.ACCENT, Ui.dark ? 0.24f : 0.14f);
            fill.setColor(Ui.alpha(capCol, restA));
            float lr = Math.min(lens.height() / 2f, Ui.dpf(CARD_R_DP - 6f));
            c.drawRoundRect(lens, lr, lr, fill);
        }

        drawTabs(c, k, Ui.text(), false);
        // accent copy of the tab glyphs, visible only under the lens / selection capsule
        if (1f - k > 0.01f) {
            c.save();
            c.clipRect(lens);
            drawTabs(c, k, Ui.ACCENT, true);
            c.restore();
        }

        if (!tablet && collapse > 0.01f) {
            // folded: the search button left of the tabs
            float fa = Ui.clamp((collapse - 0.35f) / 0.65f, 0f, 1f);
            if (fa > 0.01f) {
                Icons.draw(c, Icons.SEARCH, pill.centerX(), pill.centerY(), Ui.dpf(24) * (1f - 0.08f * searchPress.value), Ui.alpha(Ui.text(), fa));
                if (!foldTab.isEmpty()) {
                    int ft = foldTabIndex();
                    Icons.draw(c, tabIcon(ft), foldTab.centerX(), foldTab.centerY(), Ui.dpf(24),
                            Ui.alpha(selected == ft ? Ui.ACCENT : Ui.text(), fa));
                }
            }
        }
        if (!tablet) {
            // G style search mode: search icon on the left + close (X) on the right inside the unified pill
            float sa = Ui.clamp((search - 0.25f) / 0.75f, 0f, 1f);
            if (sa > 0.01f) {
                Icons.draw(c, Icons.SEARCH, pill.left + Ui.dpf(25), pill.centerY(), Ui.dpf(20), Ui.alpha(Ui.text2(), sa));
                Icons.draw(c, Icons.CLOSE, pill.right - Ui.dpf(24), pill.centerY(), Ui.dpf(18), Ui.alpha(Ui.text2(), sa));
            }
            return;
        }

        // search slot glyph (tablet: the pill's right end)
        if (circle.isEmpty()) return;
        float sp = searchPress.value;
        float iconCx = Ui.lerp(circle.centerX(), circle.left + Ui.dpf(26), search);
        // (its label under it like the tabs beside it, user 12-03: "검색" was missing; gone as the field opens)
        float la = Ui.clamp(1f - k * 2.2f, 0f, 1f) * Ui.clamp(1f - search * 2.4f, 0f, 1f);
        float iconCy = circle.centerY() - Ui.dpf(7.5f) * (1f - k) * Ui.clamp(1f - search * 2.4f, 0f, 1f);
        Icons.draw(c, Icons.SEARCH, iconCx, iconCy, Ui.dpf(23) * (1f - 0.08f * sp) * Ui.lerp(1f, 0.82f, search),
                search > 0.5f ? Ui.text2() : Ui.text());
        if (la > 0.01f) {
            label.setColor(Ui.alpha(Ui.text(), la));
            label.setTypeface(Ui.medium);
            c.drawText(getContext().getString(R.string.search), iconCx, circle.centerY() + Ui.dpf(17f), label);
        }
        if (sp > 0.01f && !Glass.shadersOk) {
            fill.setColor(Ui.alpha(Ui.pressed(), sp));
            float pr = Math.min(circle.height() / 2f, Ui.dpf(CARD_R_DP - 6f));
            c.drawRoundRect(circle, pr, pr, fill);
        }
    }

    private void drawTabs(Canvas c, float k, int color, boolean accentPass) {
        int count = slotCount();
        float iconSize = Ui.dpf(23);
        float labelA = Ui.clamp(1f - k * 2.2f, 0f, 1f);
        fitTabLabels();
        for (int si = 0; si < count; si++) {
            int i = tabOfSlot(si);
            float cx = slotCenter(i);
            float cy = pill.centerY();
            float a = Ui.clamp(1f - search * 2.4f, 0f, 1f) * Ui.clamp(1f - collapse * 2.2f, 0f, 1f);
            // while the bar re-shapes itself for the other screen, its glyphs dip out and come back in place
            if (morph < 1f) a *= Ui.clamp(Math.abs(morph * 2f - 1f) * 1.3f - 0.15f, 0f, 1f);
            if (a <= 0.01f) continue;
            int iconId = i == SEARCH_TAB ? Icons.SEARCH : tabIcon(i);
            String text = i == SEARCH_TAB ? getContext().getString(R.string.search) : tabLabel(i);
            float iy = cy - Ui.dpf(7.5f) * (1f - k);
            int col = Ui.alpha(color, a);
            Icons.draw(c, iconId, cx, iy, iconSize * Ui.lerp(1f, 0.92f, k), col);
            if (labelA > 0.01f) {
                label.setColor(Ui.alpha(color, a * labelA));
                label.setTypeface(accentPass ? Ui.bold : Ui.medium);
                c.drawText(text, cx, cy + Ui.dpf(tablet ? 17f : 18.5f), label);
            }
        }
    }

    private int tabIcon(int t) { return listener != null ? listener.tabIcon(t) : (t >= 0 && t < 4 ? TAB_ICONS[t] : Icons.HOME); }
    private String tabLabel(int t) { return listener != null ? listener.tabLabel(t) : ""; }

    /** Tab labels at 12sp (the size floor); on a tablet smaller when a tab is too narrow for them (the row beside the side panel). */
    private void fitTabLabels() {
        float size = Ui.sp(12f);
        label.setTextSize(size);
        if (!tablet) return;
        android.graphics.Typeface keep = label.getTypeface();
        label.setTypeface(Ui.bold);   // (the selected tab's, the widest)
        float widest = 0;
        for (int t : slotTabs) widest = Math.max(widest, label.measureText(tabLabel(t)));
        label.setTypeface(keep);
        float room = slotW() - Ui.dpf(6);
        if (widest > room && widest > 0) label.setTextSize(Math.max(Ui.sp(10.5f), size * room / widest));
    }

    /** Left edge of the cover in the music bar — the player opens out of / closes into exactly this square. */
    private float miniArtX() { return mini.left + Ui.dpf(tablet ? 8 : 15); }
    /** Side of the music bar's cover for a bar {@code h} tall. */
    private float miniArtSize(float h) { return h - Ui.dpf(tablet ? 16 : 20); }
    /** How far the next button shows: phones fold it away with the bar, a compact tablet bar has none. */
    // (user 12-03 11:51, "다음 버튼 삭제. 좌우 슬라이드로 다음 이전": the folded phone bar keeps only play / pause; a
    // swipe along the bar skips)
    // (user 12-03 12:36, "여기도 다음곡 버튼 삭제ㅡ 스와이프는 되네": the unfolded bar too; play / pause alone, everywhere)
    private float miniNextA() { return 0f; }
    /** The full-screen button at the bar's right end: only where the bar's tap opens the split player (U1 6.1). */
    /**
     * The music bar's full-screen button: none any more (user 12-03 "스플릿에서도 확장 없애"). Full screen is the split
     * handle dragged across, or the bar's cover held for {@link #ART_HOLD_MS} where the bar opens the split player.
     */
    private float miniFullA() { return 0f; }
    /** The bar's cover held this long opens the player full screen (user 12-03: "앨범아트 2초 꾹"). */
    static final long ART_HOLD_MS = 2000L;
    private boolean artHoldOpens() { return (tablet || phoneRow(getWidth())) && ScreenClass.splitPlayer(getWidth(), getHeight()); }
    private boolean artHeld;
    private final Runnable artHold = () -> {
        if (touch != T_MINI) return;
        artHeld = true;
        miniPress.to(0f);
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        if (listener != null) listener.onMiniFull();
    };
    /** Centre of the music bar's {@code i}-th button counted from the right end, after {@code before} buttons. */
    private float miniBtnCx(float before) { return mini.right - Ui.dpf(14) - Ui.dpf(40) * (0.5f + before); }

    /**
     * User 2026-12-01: the bottom bar in the look of the player's glass card (card corners instead of capsules; the music
     * bar over its song's cover, deeply blurred and darkened, with white text).
     */
    static final float CARD_R_DP = 20f;
    private float cardR(RectF r) { return Math.min(r.height() / 2f, Ui.dpf(CARD_R_DP)); }
    /** The song's cover, tiny and blurred: the music bar's background (null: none). */
    private Bitmap miniWash;
    private final Paint washPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final android.graphics.Rect washSrc = new android.graphics.Rect();
    private final android.graphics.Path miniClip = new android.graphics.Path();

    static Bitmap washOf(Bitmap b) {
        try {
            Bitmap small = Blur.downscale(b, new android.graphics.Rect(0, 0, b.getWidth(), b.getHeight()), 32);
            int w = small.getWidth(), h = small.getHeight();
            int[] px = new int[w * h];
            small.getPixels(px, 0, w, 0, 0, w, h);
            small.recycle();
            Blur.box3(px, w, h, Math.max(2, w / 6));
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            out.setPixels(px, 0, w, 0, 0, w, h);
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private void drawMini(Canvas c) {
        float show = miniShow;
        if (show <= 0.01f || miniHidden || mini.width() < 1f) { progressLine.hide(); return; }
        float mr = cardR(mini);
        miniGlass.shapes(mini, mr, null, 0, null, 0);
        miniGlass.alpha = show;
        miniGlass.tint = Ui.barTint();
        // (user 12-03, "하단 재생바 디자인도 플래토처럼 테두리. 블러 적용": the bar is glass like the plateau, what is behind
        // it blurred and showing through the cover's colours, with the plateau's thin light rim)
        miniGlass.blurDp = Math.max(Ui.barBlur(), MINI_BLUR_DP);
        miniGlass.draw(c, this, backdrop);
        int save = c.save();
        miniClip.reset();
        miniClip.addRoundRect(mini, mr, mr, android.graphics.Path.Direction.CW);
        c.clipPath(miniClip);
        Bitmap wash = miniWash;
        boolean onArt = wash != null && !wash.isRecycled();
        if (onArt) {
            // the cover's middle band across the bar, blurred, under a dark film for the white text
            int ww = wash.getWidth(), wh = wash.getHeight();
            int bandH = Math.max(1, Math.round(ww * mini.height() / Math.max(1f, mini.width())));
            int y0 = Math.max(0, (wh - bandH) / 2);
            washSrc.set(0, y0, ww, Math.min(wh, y0 + bandH));
            washPaint.setAlpha((int) (255 * show * MINI_WASH_A));
            c.drawBitmap(wash, washSrc, mini, washPaint);
            fill.setColor(Ui.alpha(0xFF101012, 0.3f * show));
            c.drawRect(mini, fill);
        }
        int fg = onArt ? 0xFFFFFFFF : Ui.text(), fg2 = onArt ? 0xB3FFFFFF : Ui.text2();
        float artS = miniArtSize(mini.height());
        float ax = miniArtX(), ay = mini.centerY() - artS / 2f;
        float nextA = miniNextA(), fullA = miniFullA();
        float btnW = Ui.dpf(40);
        float playCx = miniBtnCx(fullA + nextA);
        float nextCx = miniBtnCx(fullA);
        boolean playing = Player.playing;
        float tx = ax + artS + Ui.dpf(10);
        float avail = playCx - btnW / 2f - tx - Ui.dpf(4);
        // (user 2026-12-01: the remaining time beside the artist, and the progress line, on the music bar)
        boolean timed = Player.track != null && Player.track.duration > 0 && !(tablet && miniCompact) && avail > Ui.dpf(120);
        float timeW = timed ? Ui.dpf(58) : 0f;
        if (Player.track != null && Player.track.duration > 0 && true) {
            // hairline of playback progress along the bar's bottom edge (its own view, see ProgressLine), and the time
            // left at the right end of the artist's line (drawn by the same view, so it ticks without the dock)
            // (user 2026-12-02, "하단바 재생중 표기 얇은 줄이 아니라 재생바 전체를 채우는 스타일": the played part fills the
            // whole bar from its left end, a light wash in the accent, instead of a hairline at its foot)
            tmp.set(mini);
            progressLine.radius = mr;
            // (user 2026-12-02, "하단바 남은 시간 이제 아래 붙이지 말고 가운데줄에, 글자 크기 조금 키우기": on the bar's
            // middle line, a little larger)
            // (user 12-03: on the second line, the artist's, so the title has the whole width and is not cut short)
            float tSize = Ui.sp(tablet ? 13f : 12.5f);
            progressLine.time(timed ? playCx - btnW / 2f - Ui.dpf(6) : -1f, mini.centerY() + Ui.dpf(13.5f), tSize,
                    Ui.alpha(fg2, show));
            progressLine.set(tmp, show);
        } else {
            progressLine.hide();
        }
        // (user 2026-12-02, "진행바 색 채우기에 내부 글자 색은 안바뀌게": the played part is drawn here, under the cover, the
        // text and the buttons, so they keep one colour as it passes under them; it is still its own view, redrawn by
        // itself as it moves, only drawn at this point of the bar instead of over it, see drawChild)
        if (progressLine.getVisibility() == VISIBLE) {
            drawingProgress = true;
            try { drawChild(c, progressLine, getDrawingTime()); } finally { drawingProgress = false; }
        }
        // concentric with the bar (better-ui: outer radius = inner radius + inset): the bar's corner less the cover's
        // inset from its top and bottom, 10dp on a phone (bar 20dp, inset 10dp); was a fixed 7dp / 8dp
        float artR = miniArtR(mini, artS);
        if (artBmp != null) {
            float pop = 0.82f + 0.18f * artPop;
            float ps = artS * pop, pax = ax + (artS - ps) / 2f, pay = ay + (artS - ps) / 2f;
            float sc = Math.max(ps / artBmp.getWidth(), ps / artBmp.getHeight());
            artM.setScale(sc, sc);
            artM.postTranslate(pax, pay);
            art.getShader().setLocalMatrix(artM);
            art.setAlpha((int) (255 * show * Math.min(1f, 0.3f + artPop)));
            tmp.set(pax, pay, pax + ps, pay + ps);
            c.drawRoundRect(tmp, artR, artR, art);
        } else {
            fill.setColor(Ui.alpha(Ui.placeholder(), show));
            tmp.set(ax, ay, ax + artS, ay + artS);
            c.drawRoundRect(tmp, artR, artR, fill);
            Icons.draw(c, Icons.NOTE, tmp.centerX(), tmp.centerY(), artS * 0.5f, Ui.alpha(Ui.text3(), show));
        }
        Icons.draw(c, playing ? Icons.PAUSE : Icons.PLAY, playCx, mini.centerY(), Ui.dpf(playing ? 22 : 21), Ui.alpha(fg, show));
        if (nextA > 0.01f) Icons.draw(c, Icons.NEXT, nextCx, mini.centerY(), Ui.dpf(25), Ui.alpha(fg, show * nextA));
        if (fullA > 0.01f) Icons.draw(c, Icons.EXPAND, miniBtnCx(0f), mini.centerY(), Ui.dpf(20), Ui.alpha(fg, show * fullA));
        Player.Track named = shownTrack != null && Player.track != null ? shownTrack : Player.track;
        if (avail > Ui.dpf(20) && named != null && !(tablet && miniCompact)) {
            title.setTextSize(Ui.sp(tablet ? 14.5f : 14f));
            sub.setTextSize(Ui.sp(tablet ? 12.5f : 12f));
            title.setColor(Ui.alpha(fg, show));
            sub.setColor(Ui.alpha(fg2, show));
            CharSequence t = TextUtils.ellipsize(named.name, title, avail, TextUtils.TruncateAt.END);
            CharSequence s = TextUtils.ellipsize(named.artist, sub, avail - timeW, TextUtils.TruncateAt.END);
            c.drawText(t, 0, t.length(), tx, mini.centerY() - Ui.dpf(tablet ? 3f : 2.5f), title);
            c.drawText(s, 0, s.length(), tx, mini.centerY() + Ui.dpf(13.5f), sub);
        }
        if (miniPress.value > 0.01f && !Glass.shadersOk) {
            fill.setColor(Ui.alpha(Ui.pressed(), miniPress.value));
            c.drawRoundRect(mini, mr, mr, fill);
        }
        c.restoreToCount(save);
        // the plateau's rim: 1dp, light, just inside the edge
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(Ui.dpf(1));
        rimPaint.setColor(Ui.alpha(MINI_RIM, show));
        miniRim.set(mini);
        miniRim.inset(Ui.dpf(0.5f), Ui.dpf(0.5f));
        c.drawRoundRect(miniRim, mr, mr, rimPaint);
    }

    /** The music bar's look as the plateau's (user 12-03): its blur, how much of the cover's band shows, its rim. */
    static final float MINI_BLUR_DP = 24f, MINI_WASH_A = 0.62f;
    static final int MINI_RIM = 0x5CFFFFFF;
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF miniRim = new RectF();

    // ---- touch ----
    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                touch = hit(x, y);
                if (touch == T_NONE) return false;
                downX = x; downY = y;
                dragging = false;
                if (touch == T_TAB || touch == T_SEARCH || touch == T_HOME_CIRCLE || touch == T_FOLD_TAB) barPress.to(1f);
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                if (touch == T_TAB) {
                    pressTab = slotAt(x);
                } else if (touch == T_MINI) {
                    miniPress.to(1f);
                    artHeld = false;
                    float as = miniArtSize(mini.height()), ax = miniArtX();
                    if (artHoldOpens() && x >= ax - Ui.dpf(4) && x <= ax + as + Ui.dpf(4)) postDelayed(artHold, ART_HOLD_MS);
                } else if (touch == T_SEARCH) {
                    searchPress.to(1f);
                }
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (vt != null) vt.addMovement(e);
                if (touch == T_TAB) {
                    // (One UI: the finger leaving the tab it went down on lets the press go; nothing slides)
                    if (slotAt(x) != pressTab || Math.abs(y - downY) > Ui.dpf(40)) dragging = true;
                    invalidate();
                } else if (touch == T_MINI_DRAG) {
                    if (listener != null) listener.onMiniDrag(Math.max(0f, downY - y));
                } else if (touch == T_MINI && downY - y > Ui.dpf(12) && listener != null && listener.onMiniDragStart()) {
                    miniPress.to(0f);
                    touch = T_MINI_DRAG;
                    // (the drag runs from here: no jump by the 12dp it took to tell it from a tap)
                    downY = y;
                    listener.onMiniDrag(0f);
                } else if (touch == T_MINI && downY - y > Ui.dpf(24)) {
                    miniPress.to(0f);
                    touch = T_NONE;
                    if (listener != null) listener.onMini();
                } else if (touch == T_MINI && Math.hypot(x - downX, y - downY) > Ui.dpf(12)) {
                    miniPress.to(0f);
                }
                if (touch != T_MINI || Math.hypot(x - downX, y - downY) > Ui.dpf(12)) removeCallbacks(artHold);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean up = e.getActionMasked() == MotionEvent.ACTION_UP;
                removeCallbacks(artHold);
                if (artHeld) { artHeld = false; touch = T_NONE; miniPress.to(0f); barPress.to(0f); return true; }
                int t = touch;
                touch = T_NONE;
                lensVel = 0;
                barPress.to(0f);
                if (t == T_TAB) {
                    int target = up && !dragging ? slotAt(x) : selected;
                    if (!tablet && target == SEARCH_TAB) {
                        if (up && listener != null) listener.onSearch();
                    } else if (target == SOURCE_TAB) {
                        // (the source switch is a button: it flips the source, the selection stays where it is)
                        if (up && !dragging && listener != null) listener.onSourceSwitch();
                    } else if (up && !dragging) {
                        boolean re = target == selected;
                        if (!re) { selected = target; lensX.snap(slotCenter(target)); }
                        if (listener != null) listener.onTab(target, re);
                    }
                } else if (t == T_MINI) {
                    miniPress.to(0f);
                    float sdx = x - downX, sdy = y - downY;
                    if (up && Math.abs(sdx) > Ui.dpf(48) && Math.abs(sdx) > Math.abs(sdy) * 1.5f) {
                        // (a swipe along the music bar: left for the next song, right for the previous one; on a tablet too,
                        // its next button being gone as well)
                        if (sdx < 0) Player.next(); else Player.prev();
                    } else if (up && Math.hypot(sdx, sdy) < Ui.dpf(12) && listener != null) listener.onMini();
                } else if (t == T_MINI_DRAG) {
                    float vy = 0f;
                    if (vt != null) { vt.addMovement(e); vt.computeCurrentVelocity(1000); vy = vt.getYVelocity(); }
                    if (listener != null) listener.onMiniDragEnd(up ? Math.max(0f, downY - y) : 0f, up ? vy : 0f);
                } else if (t == T_MINI_PLAY && up) {
                    Player.toggle();
                } else if (t == T_MINI_NEXT && up) {
                    Player.next();
                } else if (t == T_MINI_FULL && up && listener != null) {
                    listener.onMiniFull();
                } else if (t == T_SEARCH) {
                    searchPress.to(0f);
                    if (up && !inSearch() && listener != null) listener.onSearch();
                } else if (t == T_FOLD_TAB && up) {
                    int ft = foldTabIndex();
                    if (ft == SOURCE_TAB) {
                        // (the source switch first in the bar: its button flips the source and the bar stays folded)
                        if (listener != null) listener.onSourceSwitch();
                    } else {
                        boolean re = ft == selected;
                        if (!re) { selected = ft; lensX.snap(slotCenter(ft)); }
                        setCollapsed(false);
                        if (listener != null) listener.onTab(ft, re);
                    }
                } else if (t == T_HOME_CIRCLE && up) {
                    if (inSearch()) { if (listener != null) listener.onExitSearch(); }
                    else { if (listener != null) listener.onTab(selected, false); }
                }
                if (vt != null) { vt.recycle(); vt = null; }
                invalidate();
                return true;
            }
        }
        return touch != T_NONE;
    }

    private float clampLens(float x) {
        float half = slotW() * 0.5f;
        return Ui.clamp(x, axisStart() + half - Ui.dpf(6), axisStart() + axisLen() - half + Ui.dpf(6));
    }

    private int hit(float x, float y) {
        float slop = Ui.dpf(4);
        if (miniShow > 0.5f && !miniHidden && mini.width() > 1f && x >= mini.left - slop && x <= mini.right + slop && y >= mini.top - slop && y <= mini.bottom + slop) {
            float btnW = Ui.dpf(40);
            float nextA = miniNextA(), fullA = miniFullA();
            float fullL = miniBtnCx(0f) - btnW / 2f;
            float nextL = miniBtnCx(fullA) - btnW / 2f;
            float playL = miniBtnCx(fullA + nextA) - btnW / 2f;
            if (fullA > 0.5f && x >= fullL) return T_MINI_FULL;
            if (nextA > 0.5f && x >= nextL) return T_MINI_NEXT;
            if (x >= playL && x < playL + btnW) return T_MINI_PLAY;
            return T_MINI;
        }
        if (!tablet && inSearch() && (pill.contains(x, y) || (y >= pill.top - slop && y <= pill.bottom + slop && x >= pill.left && x <= pill.right))) {
            return x >= pill.right - Ui.dpf(48) ? T_HOME_CIRCLE : T_NONE;
        }
        if (!circle.isEmpty() && circle.contains(x, y) && !inSearch()) return T_SEARCH;
        if (!circle.isEmpty() && inSearch() && circle.contains(x, y)) return T_NONE;
        if (!tablet && collapse > 0.5f && search < 0.5f && !foldTab.isEmpty()
                && x >= foldTab.left - slop && x <= foldTab.right + slop && y >= foldTab.top - slop && y <= foldTab.bottom + slop) return T_FOLD_TAB;
        if (pill.contains(x, y) || (y >= pill.top - slop && y <= pill.bottom + slop && x >= pill.left && x <= pill.right)) {
            if (!tablet && collapse > 0.5f && search < 0.5f) return T_SEARCH;
            return search > 0.5f ? T_HOME_CIRCLE : T_TAB;
        }
        return T_NONE;
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Player.listeners.remove(playerListener);
    }

    /** The tablet music bar's progress hairline. */
    final ProgressLine progressLine;

    /**
     * The tablet music bar's progress hairline, a view of its own over the dock (its size, placed by {@link #drawMini}):
     * while a song plays it is redrawn by itself about once per pixel of progress (50ms to 1s), so it moves with
     * playback without the dock, and its two glass blurs, being drawn again. Paused, hidden or detached, it stops.
     */
    static final class ProgressLine extends View {
        private final RectF line = new RectF(), tmp = new RectF();
        /** The bar's corner radius: the played part fills the whole bar, clipped to its shape. */
        float radius;
        private final android.graphics.Path clip = new android.graphics.Path();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float show;
        /** Right end and baseline of the time left (x negative: none). */
        private float timeX = -1f, timeY;
        private boolean scheduled;
        /** Redraws it asked for by itself (tests). */
        int ticks;
        private final Runnable tick = () -> {
            scheduled = false;
            if (!moving()) return;
            ticks++;
            invalidate();
            schedule();
        };

        ProgressLine(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        /** Where the line is (the dock's coordinates) and how much the music bar is shown. */
        void set(RectF r, float a) {
            if (!r.equals(line) || a != show) {
                line.set(r);
                show = a;
                invalidate();
            }
            sync();
        }

        void time(float x, float y, float size, int color) {
            if (x != timeX || y != timeY || tp.getTextSize() != size || tp.getColor() != color) {
                timeX = x;
                timeY = y;
                tp.setTextSize(size);
                tp.setColor(color);
                tp.setTextAlign(Paint.Align.RIGHT);
                tp.setFontFeatureSettings("tnum");
                invalidate();
            }
        }

        void hide() {
            if (show == 0f) return;
            show = 0f;
            invalidate();
        }

        private boolean moving() {
            Player.Track t = Player.track;
            return Player.playing && t != null && t.duration > 0 && show > 0.01f && line.width() >= 1f && isAttachedToWindow()
                    && getWindowVisibility() == VISIBLE;
        }

        /** Starts the redraws when it should move and they are not running. */
        void sync() {
            if (!scheduled && moving()) schedule();
        }

        private void schedule() {
            Player.Track t = Player.track;
            long ms = t == null ? 1000 : Math.max(50, Math.min(1000, Math.round(t.duration / (double) Math.max(1f, line.width()))));
            scheduled = true;
            postDelayed(tick, ms);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(tick);
            scheduled = false;
        }

        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            if (v == VISIBLE) sync();
        }

        @Override protected void onDraw(Canvas c) {
            Player.Track t = Player.track;
            if (show <= 0.01f || line.width() < 1f || t == null || t.duration <= 0) return;
            long pos = Player.position();
            float frac = Ui.clamp(pos / (float) t.duration, 0f, 1f);
            if (timeX >= 0f) c.drawText("-" + Ui.time(Math.max(0L, t.duration - pos)), timeX, timeY, tp);
            if (frac > 0.002f) {
                int sv = c.save();
                clip.rewind();
                clip.addRoundRect(line, radius, radius, android.graphics.Path.Direction.CW);
                c.clipPath(clip);
                p.setColor(Ui.alpha(Ui.ACCENT, show * (Ui.dark ? 0.22f : 0.18f)));
                c.drawRect(line.left, line.top, line.left + line.width() * frac, line.bottom, p);
                c.restoreToCount(sv);
            }
        }
    }

    /** Top of what the dock draws (tabs, music bar), in the window's coordinates; its height when it draws nothing. */
    int contentTop() {
        float t = getHeight();
        for (RectF r : new RectF[]{pill, circle, mini}) if (r.height() > 0f) t = Math.min(t, r.top);
        return Math.round(getTop() + getTranslationY() + t);
    }

    /** The music bar where it comes to rest (after a side-panel slide that is still running). */
    RectF miniRect() { return miniRects()[0]; }
    RectF miniArtRect() { return miniRects()[1]; }
    /** The music bar cover's corner radius where the bar comes to rest (the player's open/close morph starts and ends there). */
    float miniArtRadius() { RectF[] r = miniRects(); return miniArtR(r[0], r[1].height()); }
    private float miniArtR(RectF bar, float artS) { return Math.max(Ui.dpf(6), cardR(bar) - (bar.height() - artS) / 2f); }

    private RectF[] miniRects() {
        float keep = playerP;
        playerP = playerTarget;
        layoutGeometry();
        RectF m = new RectF(mini);
        float s = miniArtSize(m.height());
        float ax = miniArtX(), ay = m.centerY() - s / 2f;
        playerP = keep;
        layoutGeometry();
        return new RectF[]{m, new RectF(ax, ay, ax + s, ay + s)};
    }

    void setMiniHidden(boolean hidden) {
        miniHidden = hidden;
        invalidate();
    }

    boolean miniHidden;
}
