package com.oneuibook.prism;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public final class MainActivity extends Activity implements Dock.Listener, Header.Listener {
    static final String VERSION = BuildConfig.VERSION_NAME;

    FrameLayout root;
    Glass.Backdrop backdrop;
    private FrameLayout pageHost;
    Header header;
    Dock dock;
    NowPlaying np;
    /**
     * The tabs' page stacks: home, explore, library, settings, then the ones made for the bottom bar's other places
     * (user 2026-12-02, {@link NavTabs}), in the order they were first chosen ({@link #extraKinds}).
     */
    private NavStack[] tabs = new NavStack[4];
    /** What tab 4 onwards show ({@link NavTabs} kinds). */
    private final List<String> extraKinds = new ArrayList<>();
    private int tab;
    private Pages.SearchPage searchPage;
    private float playerP;

    private static boolean serviceHooked;

    static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("prism", MODE_PRIVATE); }

    @Override protected void attachBaseContext(Context base) {
        String lang = prefs(base).getString("lang", "system");
        if (!"system".equals(lang)) {
            Configuration cfg = new Configuration(base.getResources().getConfiguration());
            cfg.setLocale(new Locale(lang));
            base = base.createConfigurationContext(cfg);
        }
        super.attachBaseContext(base);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        SelfTest.activityCreated(this, state != null);
        LyricsGoogle.host(this);
        Lyrics.forgetRemoved(this);
        // (U1 9: debug builds log leaked activities, closables and registrations; release builds are unchanged)
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder().detectActivityLeaks()
                    .detectLeakedClosableObjects().detectLeakedRegistrationObjects().penaltyLog().build());
        }
        SharedPreferences p = prefs(this);
        // YouTube Music was removed: a saved "ytm" source starts on on-device music
        if ("ytm".equals(p.getString("source", null))) p.edit().putString("source", "local").apply();
        // the always-on display screen was removed (U1 3.1): its saved settings go
        if (p.contains("aod_on_screen_off") || p.contains("aod_auto_bright") || p.contains("aod_dim"))
            p.edit().remove("aod_on_screen_off").remove("aod_auto_bright").remove("aod_dim").apply();
        Ui.init(this, p);
        // (accent "Album": the accent follows the playing cover)
        AlbumAccent.attach(this);
        Spotify.init(p);
        Scrobbler.init(this);   // (F1: Last.fm / ListenBrainz, when connected)
        AudioInfo.init(this);
        if (android.os.Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !p.getBoolean("asked_bt_perm", false)) {
            p.edit().putBoolean("asked_bt_perm", true).apply();
            requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, 42);
        }
        Img.init(this);
        // (liked songs made ready ahead: the background job, lost on a reboot or an update, set up again)
        if (Pregen.enabled(this)) Pregen.schedule(this);
        Player.activity = this;
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);

        Window w = getWindow();
        w.setDecorFitsSystemWindows(false);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setNavigationBarContrastEnforced(false);
        w.getDecorView().setBackgroundColor(Ui.bg());

        root = new FrameLayout(this);
        backdrop = new Glass.Backdrop(this);
        backdrop.setBackgroundColor(Ui.bg());
        root.addView(backdrop, match());
        pageHost = new FrameLayout(this);
        backdrop.addView(pageHost, match());

        header = new Header(this, backdrop);
        header.setListener(this);
        root.addView(header, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, headerHeight()));

        dock = new Dock(this, backdrop);
        dock.setListener(this);
        root.addView(dock, match());
        // (user 12-03: Settings' last row sat under the bar. A page's bottom room was set once, from the bar's estimate
        // before it was laid out; it follows what the bar really covers whenever that changes.)
        dock.addOnLayoutChangeListener((dv, dl, dt, dr, db, dol, dot, dor, dob) -> {
            int pad = bottomPadding();
            if (pad == lastBottomPad) return;
            lastBottomPad = pad;
            for (NavStack ns : tabs) if (ns != null) for (Page pg : ns.stack) {
                android.view.View pc = pg.content;
                if (pc != null && pc.getPaddingBottom() != pad && pc.getPaddingBottom() > 0) pc.setPadding(pc.getPaddingLeft(), pc.getPaddingTop(), pc.getPaddingRight(), pad);
            }
        });

        np = new NowPlaying(this, dock);
        root.addView(np, match());
        // (U1 6.3: the black band between the pages and the player's side panel, and the handle that drags it)
        splitBand = new SplitBand(this);
        root.addView(splitBand, match());
        splitter = new SplitHandle(this, new SplitHandle.LiveOwner() {
            @Override public void live(float x) {
                // (parked in full screen: the drag brought the split back at its start, dragChanged; the panel is as
                // wide as the handle leaves it, not held at the widest stop, so nothing jumps)
                if (playerInset <= 0 && !dragFromParked) return;
                // (user 2026-12-03, the Claude app's split: both sides follow the finger; past the widest place the
                // player stops growing here and goes to the whole window when let go far enough)
                int W = root.getWidth();
                float[] st = SplitRatio.panelStops(W / Ui.density);
                float band = Ui.dpf(SplitRatio.BAND_DP);
                // (user 12-03, "핸들 끌어서 확장할땐 애니메이션 없고": past the widest stop the player went on standing still
                // while the line alone moved; it follows the finger all the way toward the edge now)
                float cx = x;
                int inset = Math.round(W - cx + band / 2f);
                np.setLivePanel(Math.max(1, inset - Math.round(band)));
                // (user 12-03, on the device "핸들이랑 구분선만 움직임": every move rebuilt the pages under a still copy of
                // them, so they stood still; while the finger drags they are only laid out at the new width, and rebuilt
                // for it once, where the boundary rests)
                liveSplit = true;
                try { setPagesBeside(inset); } finally { liveSplit = false; }
            }

            @Override public float clampX(float x) {
                float[] st = SplitRatio.panelStops(root.getWidth() / Ui.density);
                if (playerInset <= 0) return Ui.clamp(x, Ui.dpf(PARKED_X_DP), bandCentre(st[0]));
                // (user 2026-12-02, "중간 끌어서 놓는걸로 전체화면 전환": past the widest stop it may go on toward the
                // left edge; let go far enough there, the player takes the whole window)
                return Ui.clamp(x, Ui.dpf(24), bandCentre(st[0]));
            }

            @Override public void settle(float x) {
                int W = root.getWidth();
                if (playerInset <= 0) {
                    if (x > Ui.dpf(PARKED_X_DP) + Math.max(Ui.dpf(72), W * 0.12f)) np.collapse();
                    else syncSplit(playerInset);
                    return;
                }
                float[] st0 = SplitRatio.panelStops(W / Ui.density);
                float widest = bandCentre(st0[st0.length - 1]);
                if (x < widest - fullDragAt(W, st0.length)) {
                    // (the rest of the way to the edge glides on from where the finger let go, then the full screen)
                    final float fx = x, band0 = Ui.dpf(SplitRatio.BAND_DP);
                    if (expandGlide != null) expandGlide.cancel();
                    expandGlide = Ui.animate(0f, 1f, 220, FAST_OUT_SLOW_IN, a -> {
                        float t = (float) a.getAnimatedValue();
                        float cx = Ui.lerp(fx, -band0 / 2f, t);
                        int inset = Math.min(W, Math.round(W - cx + band0 / 2f));
                        np.setLivePanel(Math.max(1, inset - Math.round(band0)));
                        liveSplit = true;
                        try { setPagesBeside(inset); } finally { liveSplit = false; }
                    });
                    expandGlide.addListener(new android.animation.AnimatorListenerAdapter() {
                        boolean canceled;
                        @Override public void onAnimationCancel(android.animation.Animator a) { canceled = true; }
                        @Override public void onAnimationEnd(android.animation.Animator a) {
                            if (canceled) return;
                            dragPagesInset = -1;
                            splitBand.invalidate();
                            // (user 12-03, "끝까지 끌어 놨을때 리프레시 되는거": the panel went back to its resting width
                            // for a frame before the full screen came, the pages flashing beside it; the player takes the
                            // window while it is still as wide as the glide left it, and lets the live width go after)
                            np.expand();
                        }
                    });
                    return;
                }
                dragPagesInset = -1;
                x = Math.max(x, widest);
                float band = Ui.dpf(SplitRatio.BAND_DP);
                float[] st = SplitRatio.panelStops(W / Ui.density);
                SplitRatio.put("panel", W / Ui.density, SplitRatio.nearest(st, (W - band / 2f - x) / Math.max(1f, W - band)));
                splitBand.invalidate();
                np.setLivePanel(0);
                np.sideRatioChanged();
            }

            @Override public void dragChanged(boolean on) {
                splitBand.invalidate();
                if (on) dragPagesInset = playerInset > 0 ? playerInset : -1;
                if (on && expandGlide != null) expandGlide.cancel();
                if (on && playerInset <= 0 && np != null && np.fullParked() && np.collapseLive()) {
                    dragFromParked = true;
                    splitter.setBandPx(Ui.dpf(SplitRatio.BAND_DP));
                    live(splitter.getLeft() + splitter.getWidth() / 2f + splitter.getTranslationX());
                } else if (!on) dragFromParked = false;
            }

            @Override public float snapTarget(float x, float vx) {
                int W = root.getWidth();
                // (parked: no glide; settle decides between the split and staying)
                if (playerInset <= 0) return Float.NaN;
                float[] st = SplitRatio.panelStops(W / Ui.density);
                float widest = bandCentre(st[st.length - 1]);
                // (far enough past the widest stop: the player takes the whole window, no glide)
                if (x < widest - fullDragAt(W, st.length)) return Float.NaN;
                float[] xs = new float[st.length];
                for (int i = 0; i < st.length; i++) xs[i] = bandCentre(st[i]);
                return SplitHandle.pick(xs, Math.max(x, widest), vx);
            }
        });
        splitter.setBandPx(Ui.dpf(SplitRatio.BAND_DP));
        splitter.setGrip(true);
        splitter.setVisibility(View.GONE);
        splitBand.setHandle(splitter);
        root.addView(splitter, new FrameLayout.LayoutParams(Ui.dp(24), ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        // (user 2026-12-02: Compose for the album shelf motion inside the View pages; ComposeViews need these owners)
        ComposeHost.install(this, root);
        FrameStats.install(this);   // debug builds: Settings > About > Frame report

        // fold / unfold, rotation and split-screen resizing reach this window without a re-creation (configChanges in the
        // manifest): once it is laid out at its new size, the pages follow
        densityDpi = getResources().getConfiguration().densityDpi;
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int rw = r - l, rh = b - t;
            if (rw <= 0 || rh <= 0) return;
            if (builtW == 0) { builtW = rw; builtH = rh; return; }
            if ((rw != builtW || rh != builtH) && !resizePosted) { resizePosted = true; root.post(this::onWindowResized); }
            // (user 12-03 22:00, "커버 전체화면에서 메인 전체화면으로 넘어가면 좌측 핸들 안뜸": unfolded with the full screen
            // player, the inset stays 0 and nothing placed the parked handle; any new window size places it)
            if (rw != or - ol || rh != ob - ot) root.post(this::syncSplitHandle);
        });

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int st = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int nav = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
            boolean changed = st != Ui.statusInset || nav != Ui.navInset;
            Ui.statusInset = st;
            Ui.navInset = nav;
            Ui.imeInset = ime;
            int gest = insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom;
            if (gest != Ui.gestureInset) { Ui.gestureInset = gest; changed = true; }
            boolean btn = insets.getInsets(WindowInsets.Type.tappableElement()).bottom > 0;
            if (btn != Ui.buttonNav) { Ui.buttonNav = btn; dock.invalidate(); }
            // (user 2026-12-02, a phone on its side, "펀치홀이랑 조금 겹침": the camera's cutout at the left or right edge)
            // (user 12-03 22:41, "가로화면 걍 펀치홀 무시하자": no room is kept for it anywhere; the cover, the cards and
            // the buttons are placed as if there were none)
            if (Ui.cutL != 0 || Ui.cutR != 0) { Ui.cutL = 0; Ui.cutR = 0; changed = true; }
            dock.setImeOffset(ime);
            fitHeader();
            if (changed) {
                for (NavStack s : tabs) if (s != null) s.applyInsets();
                if (searchPage != null) searchPage.applyInsets();
                np.requestLayout();
            }
            return WindowInsets.CONSUMED;
        });

        // glass surfaces re-sample the backdrop every frame something changed underneath them
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                long t0 = FrameStats.begin("predraw");
                try { return preDraw(); } finally { FrameStats.end("predraw", t0); }
            }

            private boolean preDraw() {
                if (FrameStats.enabled) FrameStats.mark(sceneTag());
                noteFrameForRate(android.os.SystemClock.uptimeMillis());
                updateScrollChrome(currentPage());
                // heat fix: glass re-samples the page only on frames where the page actually changed
                // (or while chrome is animating), instead of every frame anything on screen moves
                boolean pageChanged = backdrop.isDirty();
                if (pageChanged || header.animating()) header.invalidate();
                if (dock.getVisibility() == View.VISIBLE && (pageChanged || dock.animating())) dock.invalidate();
                for (int i = 0; i < root.getChildCount(); i++) {
                    View c = root.getChildAt(i);
                    if (c instanceof GlassMenu) c.invalidate();
                }
                if (np.getVisibility() == View.VISIBLE && np.morphing()) np.invalidate();
                return true;
            }
        });

        LocalMusic.app = getApplicationContext();
        tabs[0] = new NavStack(new Pages.HomePage(this));
        tabs[1] = new NavStack(new Pages.ExplorePage(this));
        tabs[2] = new NavStack(new Pages.LibraryPage(this));
        tabs[3] = new NavStack(new Settings.SettingsPage(this));
        for (NavStack s : tabs) { s.setVisibility(View.GONE); pageHost.addView(s, match()); }
        applyNavTabs();
        // (a bottom-bar place by its kind: the extra tabs are numbered in the order they are made)
        int start = state == null ? firstTab() : state.getString("tab_kind") != null ? tabFor(state.getString("tab_kind")) : state.getInt("tab", 0);
        if (start < 0 || start >= tabs.length) start = firstTab();
        tab = start;
        tabs[tab].setVisibility(View.VISIBLE);
        tabs[tab].top().show();
        dock.select(tab, false);
        syncHeader();
        setLightStatus(true);

        // (user 2026-12-01: the account picture at the top right: the profile is read again once per start, so a picture
        // added since, or one an older version did not keep, shows)
        if (Spotify.loggedIn() && !profileRead) { profileRead = true; Spotify.loadProfile(() -> { if (header != null) header.invalidate(); }); }
        // pre-warm OAuth token off-thread right away, and defer WebView creation past the first home frame
        // so Chromium init never stalls the initial cover/track reveal
        if (Spotify.loggedIn()) Spotify.prewarm();
        // on-device library is read once in the background even while Spotify is the source, so switching is instant
        if (!LocalMusic.loaded && LocalMusic.hasPermission(this)) LocalMusic.load(this, () -> { if (isLocalSource()) reloadAll(); });
        root.postDelayed(this::startSpotifyPlayer, 220);
        // Apple Music's web player only once it has been chosen as a source (it loads a whole web app)
        if (isAppleSource() || AppleMusic.used(this)) root.postDelayed(() -> AppleMusic.start(this, root), 600);
        // keep the media session / foreground service in step with every playback change
        LocalMusic.app = getApplicationContext();
        LocalMusic.artChanged = this::onAlbumArtChanged;
        // once per process: the notification must follow playback even after this window is gone
        if (!serviceHooked) {
            serviceHooked = true;
            Context app = getApplicationContext();
            Player.listeners.add(() -> LocalMusic.PlaybackService.update(app));
            // (F1 / M5: the home screen widget follows too, also for Spotify played elsewhere; it redraws only on a change)
            Player.listeners.add(() -> NowPlayingWidget.update(app));
            Player.trackListeners.add(() -> NowPlayingWidget.update(app));
        }
        // A re-created window (fold / unfold / rotation) or a launch from Recents gets the original intent again.
        // Only a fresh launch may handle the one-time Spotify callback: its PKCE state is already used up, so a
        // second pass would only show "state mismatch".
        if (state == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) handleIntent(getIntent());
        // new release on GitHub? (at most once a day, can be turned off in Settings → About)
        if (state == null) root.postDelayed(() -> Updater.autoCheck(this), 3000);
        if (state == null) root.postDelayed(() -> AppShortcuts.publish(this), 2500);
        // first launch: a short tour of the main features, then the Spotify setup guide (alpha for friends, 2026-12-02)
        if (state == null && Settings.TourPage.shouldAutoShow(this)) root.postDelayed(() -> {
            if (!isFinishing() && !(currentPage() instanceof Settings.TourPage)) push(new Settings.TourPage(this));
        }, 400);
        if (state != null) {
            final Bundle st0 = state;
            root.post(() -> {
                screenChangeTransition(st0);
                if (st0.getBoolean("np_open") && Player.track != null) root.postDelayed(st0.getBoolean("np_side") ? np::openSide : np::open, 180);
            });
        }
    }

    // ------------------------------------------------------------------ window size changes
    /** Density every pixel size was made for. Not in configChanges: a new density still re-creates the activity. */
    private int densityDpi;
    /** Root size the pages were last built for. */
    private int builtW, builtH;
    private boolean resizePosted;
    /** In {@link #onWindowResized}: the pages are rebuilt there, not by every inset change on the way. */
    private boolean resizing;
    /** Dock and header shapes on the previous window size, for their morph into the new one. */
    private float[] dockFrom, headerFrom;

    @Override public void onConfigurationChanged(Configuration nc) {
        super.onConfigurationChanged(nc);
        if (nc.densityDpi != densityDpi) { recreate(); return; }
        // the base context may carry a copied configuration (app language), so its resources can report an old size
        android.graphics.Rect b = getWindowManager().getCurrentWindowMetrics().getBounds();
        if (b.width() > 0 && b.height() > 0) { Ui.screenW = b.width(); Ui.screenH = b.height(); }
        if (root == null || builtW == 0) return;
        // still laid out at the old size: remember the chrome shapes and where every page was scrolled to
        if (root.getWidth() == builtW && root.getHeight() == builtH) {
            if (dock.getWidth() > 0) dockFrom = dock.snapshot();
            headerFrom = header.snapshot();
            for (NavStack s : tabs) for (Page p : s.stack) if (!p.stale) p.anchor = p.captureAnchor();
            if (searchPage != null && !searchPage.stale) searchPage.anchor = searchPage.captureAnchor();
        }
        root.requestLayout();
    }

    /**
     * The window has its new size: insets, sidebar and player follow; the page in front is rebuilt for the new size at
     * the row that was at the top, the other pages when they are shown again. Search results stay as they are.
     */
    private void onWindowResized() {
        resizePosted = false;
        int w = root.getWidth(), h = root.getHeight();
        if (w <= 0 || h <= 0 || (w == builtW && h == builtH)) return;
        int ow = builtW, oh = builtH;
        builtW = w;
        builtH = h;
        SelfTest.windowResized(this, ow, oh, w, h);
        Ui.screenW = w;
        Ui.screenH = h;
        for (NavStack s : tabs) for (Page p : s.stack) p.keepAnchor();
        if (searchPage != null) searchPage.keepAnchor();
        // a glass menu points at a spot on the old layout
        for (int i = root.getChildCount() - 1; i >= 0; i--) if (root.getChildAt(i) instanceof GlassMenu) ((GlassMenu) root.getChildAt(i)).dismiss();
        fitHeader();
        // (from here the sidebar and the player only change the insets: the pages are rebuilt once, at the end)
        resizing = true;
        try {
            for (NavStack s : tabs) s.applyInsets();
            if (searchPage != null) searchPage.applyInsets();
            // the player first: its stage (side panel or not) sets the width the pages are rebuilt for
            np.screenChanged();
        } finally { resizing = false; }
        Page front = tabs[tab].top();
        for (NavStack s : tabs) for (Page p : s.stack) p.screenChanged(p == front);
        if (searchPage != null && !searchPage.hasQuery()) searchPage.screenChanged(searching);
        insetDirty = false;
        syncHeader();
        float[] g = dockFrom, hg = headerFrom;
        dockFrom = headerFrom = null;
        if (g != null && (Math.abs(w - ow) > ow * 0.08f || Math.abs(h - oh) > oh * 0.08f)) {
            dock.morphFrom(g);
            if (hg != null) header.morphFrom(hg);
        }
    }

    private int headerHeight() { return Ui.statusInset + Ui.dp(88); }

    private void fitHeader() {
        if (header == null) return;
        int h = headerHeight();
        if (header.getLayoutParams().height == h) return;
        header.getLayoutParams().height = h;
        header.post(header::requestLayout);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        out.putString("tab_kind", kindOfTab(tab));
        // a re-creation (density, theme or language change; fold / unfold no longer re-creates): remember where the chrome was
        if (dock != null && dock.getWidth() > 0) out.putFloatArray("dock_geo", dock.snapshot());
        if (np != null) out.putBoolean("np_open", np.isOpen());
        if (np != null) out.putBoolean("np_side", np.isOpen() && np.isSide());
        if (header != null) { float[] hg = header.snapshot(); if (hg != null) out.putFloatArray("hdr_geo", hg); }
        // the last frame of this screen, faded out over the new one if the re-created window has another size
        lastFrame = isChangingConfigurations() ? captureFrame() : null;
    }

    /** Last frame before a re-creation (same process, so a static hand-over is enough). */
    private static android.graphics.Bitmap lastFrame;

    private android.graphics.Bitmap captureFrame() {
        try {
            int w = root.getWidth(), h = root.getHeight();
            if (w <= 0 || h <= 0) return null;
            float s = 0.5f;   // half resolution: it is only on screen for a quarter of a second while fading
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap((int) (w * s), (int) (h * s), android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(b);
            c.scale(s, s);
            root.draw(c);   // software canvas: glass falls back to its frosted fill for this one frame
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Re-created at another size (a density change): old frame fades away, the page settles in, header and dock morph from their old shapes. */
    private void screenChangeTransition(Bundle state) {
        android.graphics.Bitmap frame = lastFrame;
        lastFrame = null;
        float[] g = state.getFloatArray("dock_geo");
        boolean grew = g != null && Ui.screenW > g[0] * 1.08f;
        boolean shrank = g != null && Ui.screenW < g[0] * 0.92f;
        boolean reshaped = g != null && Math.abs(Ui.screenH - g[1]) > g[1] * 0.08f;
        if (!grew && !shrank && !reshaped) {
            // same size (theme / language re-creation): no transition, and the frame is not needed
            if (frame != null) frame.recycle();
            return;
        }
        if (frame != null) {
            android.widget.ImageView old = new android.widget.ImageView(this);
            old.setImageBitmap(frame);
            old.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            root.addView(old, match());
            old.animate().alpha(0f).scaleX(grew ? 1.06f : 0.96f).scaleY(grew ? 1.06f : 0.96f).setDuration(280).setInterpolator(Ui.DECEL)
                    .withEndAction(() -> { root.removeView(old); frame.recycle(); }).start();
        }
        float from = grew ? 0.92f : 1.06f;
        pageHost.setAlpha(0f);
        pageHost.setScaleX(from); pageHost.setScaleY(from);
        pageHost.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(520).setInterpolator(Ui.EMPHASIZED).start();
        float[] hg = state.getFloatArray("hdr_geo");
        if (hg != null) header.morphFrom(hg);
        else {
            header.setAlpha(0f);
            header.animate().alpha(1f).setStartDelay(140).setDuration(380).setInterpolator(Ui.DECEL).start();
        }
        dock.morphFrom(g);
    }

    // (the self test's CPU-in-the-background figure, user 2026-12-02: the battery complaint)
    @Override protected void onStart() { super.onStart(); PlayWatch.foreground(); }

    @Override protected void onStop() { super.onStop(); PlayWatch.background(); }

    @Override protected void onResume() {
        super.onResume();
        Player.activity = this;
        Player.start(this);
        SpotifySync.onAppEvent(this);   // (likes and playlist songs that waited an hour go to Spotify; once, the old ones)
    }

    @Override protected void onPause() {
        super.onPause();
        AppleMusic.persist();   // (the Apple sign-in's cookies on disk before the app can be closed)
        LocalMusic.saveState(false);   // (F1: where the on-device song is, for the next start)
        if (Player.playing && Player.track != null && Player.onThisPhone()) {
            LocalMusic.PlaybackService.claimControl(getApplicationContext());
        }
        Player.stop();
        SpotifySync.onAppEvent(this);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        // (CI builds only: the emulator screenshots' steps, see CiHooks)
        if (CiHooks.handle(this, i)) return;
        // (F1) the app icon's long-press shortcuts
        if (i != null && AppShortcuts.ACTION.equals(i.getAction())) {
            String what = i.getStringExtra(AppShortcuts.EXTRA);
            i.setAction(Intent.ACTION_MAIN);   // handled once (a re-created window gets the intent again)
            if (AppShortcuts.SEARCH.equals(what)) root.post(this::onSearch);
            else if (AppShortcuts.LIKED.equals(what)) root.post(() -> openLibrarySection("liked"));
            else if (AppShortcuts.LOCAL_SHUFFLE.equals(what)) {
                Runnable go = () -> {
                    if (LocalMusic.songs.isEmpty()) return;
                    List<Player.Track> l = new ArrayList<>(LocalMusic.songs);
                    java.util.Collections.shuffle(l);
                    LocalMusic.play(l, 0, null, getString(R.string.shortcut_local_shuffle));
                };
                if (LocalMusic.loaded) go.run(); else if (LocalMusic.hasPermission(this)) LocalMusic.load(this, go);
            }
            return;
        }
        Uri d = i == null ? null : i.getData();
        if (d == null || !BuildConfig.REDIRECT_SCHEME.equals(d.getScheme())) return;
        Spotify.handleRedirect(d, () -> {
            Toast.makeText(this, getString(R.string.connected_as, Widgets.nonEmpty(Spotify.userName, "Spotify")), Toast.LENGTH_SHORT).show();
            reloadAll();
            startSpotifyPlayer();
            Player.refresh();
        }, err -> Toast.makeText(this, getString(R.string.login_failed, err), Toast.LENGTH_LONG).show());
    }

    // ------------------------------------------------------------------ navigation
    /** Per-tab stack of pages with slide-in push/pop and an edge swipe-back gesture. */
    final class NavStack extends FrameLayout {
        final List<Page> stack = new ArrayList<>();
        private float edgeDownX, edgeDownY;
        private boolean edgeDrag;
        private VelocityTracker vt;

        NavStack(Page rootPage) {
            super(MainActivity.this);
            stack.add(rootPage);
            addView(rootPage, match());
        }

        Page top() { return stack.get(stack.size() - 1); }

        void applyInsets() { for (Page p : stack) p.applyInsets(); }

        void push(Page p) {
            Page prev = top();
            // (every page opened on any tab has the album-colour wash, as Home: user 12-03 "여기여기여기 배경 그라데이션 안먹넹")
            if (AlbumTint.enabled(MainActivity.this)) p.albumWash();
            stack.add(p);
            addView(p, match());
            p.show();
            int W = getWidth() > 0 ? getWidth() : Ui.screenW;
            p.setTranslationX(W);
            p.setElevation(Ui.dpf(1));
            android.animation.TimeInterpolator interp = Ui.ONEUI_SINE_90;
            p.animate().translationX(0).setDuration(400).setInterpolator(interp).start();
            prev.animate().translationX(-W * 0.28f).alpha(0.9f).setDuration(400).setInterpolator(interp).start();
            syncHeader();
        }

        /**
         * Shelf motion's card-style opening (user 2026-12-02 directive): the page grows out of the card at {@code from}
         * (this stack's coordinates) to the whole page, its corners rounding off as it comes, while the page under it
         * steps back a little. Only transforms and the outline change per frame (no layout). Without a size, as push.
         */
        void pushFrom(Page p, android.graphics.RectF from) {
            final int W = getWidth(), H = getHeight();
            if (W <= 0 || H <= 0 || from == null || from.width() < 2f || !Motion.enabled()) { push(p); return; }
            Page prev = top();
            if (AlbumTint.enabled(MainActivity.this)) p.albumWash();
            stack.add(p);
            addView(p, match());
            p.show();
            p.setElevation(Ui.dpf(1));
            final float s0 = from.width() / W, l0 = from.left, t0 = from.top, h0 = from.height() / s0;
            final float r0 = Ui.dpf(16) / s0;
            final float[] k = {0f};
            final android.view.ViewOutlineProvider was = p.getOutlineProvider();
            final boolean clipWas = p.getClipToOutline();
            p.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    float e = k[0];
                    o.setRoundRect(0, 0, W, Math.round(Ui.lerp(h0, H, e)), Ui.lerp(r0, 0f, e));
                }
            });
            p.setClipToOutline(true);
            p.setPivotX(0f);
            p.setPivotY(0f);
            final java.util.function.Consumer<Float> at = e -> {
                k[0] = e;
                float sc = Ui.lerp(s0, 1f, e);
                p.setScaleX(sc);
                p.setScaleY(sc);
                p.setTranslationX(Ui.lerp(l0, 0f, e));
                p.setTranslationY(Ui.lerp(t0, 0f, e));
                p.setAlpha(Math.min(1f, e * 4f));
                p.invalidateOutline();
            };
            at.accept(0f);
            android.animation.ValueAnimator a = Ui.animate(0f, 1f, Motion.OPEN_MS, Motion.SPATIAL, v -> at.accept((float) v.getAnimatedValue()));
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator an) {
                    p.setOutlineProvider(was);
                    p.setClipToOutline(clipWas);
                    p.resetPivot();
                    p.setScaleX(1f);
                    p.setScaleY(1f);
                    p.setTranslationX(0f);
                    p.setTranslationY(0f);
                    p.setAlpha(1f);
                }
            });
            prev.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.6f).setDuration(Motion.OPEN_MS).setInterpolator(Motion.SPATIAL).start();
            syncHeader();
        }

        boolean pop() {
            if (stack.size() <= 1) return false;
            Page p = stack.remove(stack.size() - 1);
            Page prev = top();
            prev.show();
            int W = getWidth();
            android.animation.TimeInterpolator interp = Ui.ONEUI_SINE_80;
            p.animate().translationX(W).setDuration(350).setInterpolator(interp).withEndAction(() -> removeView(p)).start();
            // (scale: a page a shelf card opened over stepped back; it comes forward again)
            prev.animate().translationX(0).alpha(1f).scaleX(1f).scaleY(1f).setDuration(350).setInterpolator(interp).start();
            syncHeader();
            return true;
        }

        void popToRoot() { while (stack.size() > 1) pop(); }

        /** Puts {@code p} in place of every page here (a bottom-bar tab's page for another source). */
        void replaceRoot(Page p) {
            for (Page q : stack) { q.animate().cancel(); removeView(q); }
            stack.clear();
            stack.add(p);
            addView(p, match());
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (stack.size() <= 1) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    edgeDownX = e.getX(); edgeDownY = e.getY();
                    edgeDrag = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (edgeDownX < Ui.dpf(28) && e.getX() - edgeDownX > Ui.dpf(12) && Math.abs(e.getY() - edgeDownY) < Ui.dpf(30)) {
                        edgeDrag = true;
                        if (vt != null) vt.recycle();
                        vt = VelocityTracker.obtain();
                        return true;
                    }
            }
            return false;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!edgeDrag) return false;
            if (vt != null) vt.addMovement(e);
            Page p = top(), prev = stack.get(stack.size() - 2);
            int W = getWidth();
            float dx = Math.max(0, e.getX() - edgeDownX);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    p.setTranslationX(dx);
                    prev.setTranslationX(-W * 0.28f * (1f - dx / W));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float v = 0;
                    if (vt != null) { vt.computeCurrentVelocity(1000); v = vt.getXVelocity(); vt.recycle(); vt = null; }
                    edgeDrag = false;
                    if (dx > W / 3f || v > 1000) pop();
                    else {
                        p.animate().translationX(0).setDuration(300).setInterpolator(Ui.EMPHASIZED).start();
                        prev.animate().translationX(-W * 0.28f).setDuration(300).setInterpolator(Ui.EMPHASIZED).start();
                    }
                    return true;
                }
            }
            return true;
        }
    }

    private boolean searching;

    // ------------------------------------------------------------------ refresh rate while animating
    /**
     * User 2026-12-01 ("애니메이션들 120프레임 기준 맞아?"): the animations step by real frame time, so they follow the
     * display, but the phone's adaptive refresh ran the app at 30-60 Hz much of the time (frame report 7: frame deadlines
     * 16-33 ms). While frames come one after another (an animation, a drag, a scroll) the screen's views ask for the
     * high frame-rate category (Android 15+); once they stop for {@link #RATE_IDLE_MS} they ask for nothing again, so a
     * still screen and the player's slow background drift (one frame in 66 ms) still let the display slow down.
     */
    static final long RATE_GAP_MS = 45L, RATE_IDLE_MS = 400L;
    private long rateLastFrameMs, rateBusyMs;
    boolean rateFast;
    private final Runnable rateIdle = new Runnable() {
        @Override public void run() {
            long idleMs = android.os.SystemClock.uptimeMillis() - rateBusyMs;
            if (idleMs >= RATE_IDLE_MS) setFastRate(false);
            else root.postDelayed(this, RATE_IDLE_MS - idleMs);
        }
    };

    /** Each frame ({@code now}: uptime ms): two frames less than {@link #RATE_GAP_MS} apart mean something is moving. */
    void noteFrameForRate(long now) {
        if (rateLastFrameMs != 0 && now - rateLastFrameMs < RATE_GAP_MS) {
            rateBusyMs = now;
            if (!rateFast) setFastRate(true);
        }
        rateLastFrameMs = now;
    }

    private void setFastRate(boolean on) {
        if (on) rateBusyMs = Math.max(rateBusyMs, android.os.SystemClock.uptimeMillis());
        rateFast = on;
        // (a vote on the views that draw, not a window setting: changing the window's attributes lays the window out
        // and hands out its insets again, which is the very hitch this is meant to avoid)
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            float want = on ? View.REQUESTED_FRAME_RATE_CATEGORY_HIGH : View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT;
            root.setRequestedFrameRate(want);
            for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setRequestedFrameRate(want);
            if (pageHost != null) for (int i = 0; i < pageHost.getChildCount(); i++) pageHost.getChildAt(i).setRequestedFrameRate(want);
        }
        root.removeCallbacks(rateIdle);
        if (on) root.postDelayed(rateIdle, RATE_IDLE_MS);
    }

    /**
     * Jank thread 2026-12-01 (frame report 6: 432 janky frames with no heavy section, RenderThread-bound): what is on
     * screen, recorded with every frame so the report says which screen those frames were on.
     */
    private String sceneTag() {
        String where = np == null || np.getVisibility() != View.VISIBLE ? "@pages" : (np.isSide() ? "@side" : "@player");
        if (np != null && np.getVisibility() == View.VISIBLE && !np.isSide()) return where + (Player.playing ? " playing" : " paused");
        Page p = currentPage();
        return where + (p == null ? "" : " " + p.getClass().getSimpleName()) + (Player.playing ? " playing" : " paused");
    }

    Page currentPage() {
        if (searchPage != null && searching) return searchPage;
        return tabs[tab].top();
    }

    void push(Page p) {
        if (searching) { onExitSearch(); }
        tabs[tab].push(p);
        dock.setCollapsed(false);
    }

    void pop() { tabs[tab].pop(); dock.setCollapsed(false); }

    /** Pages pad again for the bottom bar (its size changed with the window). */
    void padPagesForDock() {
        if (tabs == null) return;
        for (NavStack st : tabs) if (st != null) st.applyInsets();
        if (searchPage != null) searchPage.applyInsets();
    }

    private int lastBottomPad = -1;
    int bottomPadding() { return dock == null ? Ui.dp(200) : dock.chromeHeight() + Ui.dp(12); }

    /** Monochrome header source icon matching the currently active music source (Local=Prism, Spotify). */
    int sourceIcon() {
        if (isLocalSource()) return Icons.PRISM;
        if (isAppleSource()) return Icons.SOURCE_APPLE;
        return Icons.SPOTIFY;
    }

    void syncHeader() {
        Page p = currentPage();
        int[] src = p.headerIcons;
        int[] resolved = src;
        // (user 2026-12-03 "서비스 스위칭 하는거 계정 버튼 안으로 숨겨. 계정 누르면 설정 아래 들어가게": no source button
        // in the header; the account menu holds the switch, under Settings)
        if (src != null && src.length > 0) {
            int keep = 0;
            for (int ic : src) if (ic != Icons.QUEUE) keep++;
            if (keep != src.length) {
                resolved = new int[keep];
                int j = 0;
                for (int ic : src) if (ic != Icons.QUEUE) resolved[j++] = ic;
            }
        }
        header.configure(p.title, resolved, p.back);
        updateScrollChrome(p);
    }

    private void updateScrollChrome(Page p) {
        float t = p.titleProgress();
        header.setScroll(t, p.blurProgress());
        if (p.bigTitle != null) p.bigTitle.setAlpha(1f - t);
    }

    void onPageScroll(Page p, int y, int dy) {
        if (p != currentPage()) return;
        updateScrollChrome(p);
        if (dock.inSearch()) { dock.hideIme(); return; }
        // (user 2026-12-02, as the original Prism: the phone's bar folds while the page scrolls down and unfolds when it
        // scrolls back up or reaches the top; a short drag either way does not flip it)
        if ((dy > 0) != (collapseAcc > 0)) collapseAcc = 0;
        collapseAcc += dy;
        if (y < Ui.dp(60)) dock.setCollapsed(false);
        else if (collapseAcc > Ui.dp(28)) dock.setCollapsed(true);
        else if (collapseAcc < -Ui.dp(14)) dock.setCollapsed(false);
    }

    private float collapseAcc;

    private void switchTab(int i) {
        if (i == tab) return;
        final NavStack from = tabs[tab], to = tabs[i];
        tab = i;
        if (dock.selected != i) dock.select(i, true);
        from.animate().cancel();
        to.animate().cancel();
        // (Prism 9.5 A1A6, faster tab switches: a tab already built is left INVISIBLE, not GONE, so coming back to it
        // needs no new measure and layout; both fades run on a GPU layer; a built page that must be rebuilt (stale after a
        // window change) is rebuilt after the fade has started, not before its first frame)
        final boolean wasStarted = to.top().isStarted();
        final boolean deferRebuild = wasStarted && to.top().stale;
        from.animate().alpha(0f).setDuration(140).withLayer()
                .withEndAction(() -> { from.setVisibility(from.top().isStarted() ? View.INVISIBLE : View.GONE); from.setAlpha(1f); }).start();
        to.setVisibility(View.VISIBLE);
        to.setAlpha(0f);
        to.setScaleX(0.985f);
        to.setScaleY(0.985f);
        if (!deferRebuild) to.top().show();
        to.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(40).setDuration(280).setInterpolator(Ui.EMPHASIZED).withLayer().start();
        if (deferRebuild) {
            to.postDelayed(() -> { if (!isFinishing() && !isDestroyed() && tab == i && to.top().stale) to.top().show(); }, 240);
        }
        dock.setCollapsed(false);
        syncHeader();
    }

    // ------------------------------------------------------------------ Dock.Listener
    @Override public void onTab(int index, boolean reselect) {
        if (searching) { onExitSearch(); dock.select(index, true); }
        if (reselect) {
            NavStack s = tabs[index];
            if (s.stack.size() > 1) s.popToRoot(); else s.top().scrollToTop();
            return;
        }
        switchTab(index);
    }

    /** Phone-sized window: the full-screen player. Tablet UI: the player opens as a panel on the right. */
    /** The music bar: the split where the window has one, else full screen (U1 7.2: a tall tablet window has none). */
    @Override public void onMini() { if (splitWindow()) np.openSide(); else np.open(); }

    boolean splitWindow() { return ScreenClass.splitPlayer(root.getWidth() > 0 ? root.getWidth() : Ui.screenW, root.getHeight() > 0 ? root.getHeight() : Ui.screenH); }
    @Override public void onMiniFull() { np.openFullViaSide(); }

    // (user: drag the music bar up to open the split, the panel and the pages following the finger; let go, it runs on
    // the same way a tap opens it)
    @Override public boolean onMiniDragStart() { return splitWindow() && np.beginOpenDrag(); }
    @Override public void onMiniDrag(float dy) { np.openDrag(dy / Math.max(1f, np.openDragSpan())); }
    @Override public void onMiniDragEnd(float dy, float vy) {
        float k = dy / Math.max(1f, np.openDragSpan());
        np.endOpenDrag(vy < -Ui.dpf(400) || (vy <= Ui.dpf(400) && k > 0.35f), vy);
    }

    /** How far up the music bar is dragged for the split to be all the way open. */
    static final float OPEN_DRAG_DP = 280f;

    /** The split opening with the finger: the pages beside it narrow to {@code m} px from the right. */
    void splitOpenDrag(int m) {
        if (squeezing) return;
        int W = root.getWidth();
        setSqueezeMargin(Math.max(0, m));
        splitter.setVisibility(View.GONE);
        // (user 2026-12-02, recording, "애니메이션에 띠 따라다녀 자꾸": the band followed the pages' edge over the moving
        // panel; it shows only where the split rests (syncSplit), none while the panel moves with the finger)
        splitBand.setBandLeft(-1f);
    }

    // (user 2026-12-01, "사이드 탭 완전삭제": the tablet's left sidebar is gone; the bottom row holds the tabs)
    /** The Spotify profile was read in this process (name, picture). */
    private static boolean profileRead;

    /**
     * The pages' screen kind (U1 6.2): the area beside the player's side panel decides, so a narrow area beside it is
     * the phone UI (as on the cover screen); with the panel closed it is the window's.
     */
    boolean tabletUi() {
        return ScreenClass.browseTablet(root.getWidth() > 0 ? root.getWidth() : Ui.screenW, root.getHeight() > 0 ? root.getHeight() : Ui.screenH, playerInset);
    }


    /** Inside {@link #setPlayerInset}: the reflow waits for the end of the batch. */
    private int insetBatch;
    /** The content width changed while the reflow waited (inside {@link #setPlayerInset} or a window resize). */
    private boolean insetDirty;

    /**
     * The content width changed (sidebar, side panel): every page remembers the row at its top, the page in front is
     * rebuilt for the new width at that row, the others when they are shown again. Search results stay as they are.
     */
    private void reflowPagesForInsets() {
        long t0 = FrameStats.begin("reflow");
        try { reflowPages(); } finally { FrameStats.end("reflow", t0); }
    }

    private void reflowPages() {
        for (NavStack s : tabs) for (Page p : s.stack) p.keepAnchor();
        if (searchPage != null && !searchPage.hasQuery()) searchPage.keepAnchor();
        Page front = tabs[tab].top();
        // (a new inset, not a new window: pages that follow a width by themselves only resize, user 2026-12-01
        // "스플릿 뷰 펼칠때마다 탐색탭 리프레쉬 되는건")
        for (NavStack s : tabs) for (Page p : s.stack) p.insetChanged(p == front);
        if (searchPage != null && !searchPage.hasQuery()) searchPage.insetChanged(searching);
    }

    /** Width the content area gives up: the player's side panel on the right. */
    int contentInsetPx() { return playerInset; }

    // ------------------------------------------------------------------ player side panel (tablet UI)
    /** Width of the player's side panel on the right (0 = none): pages, header and tabs stay in the area beside it. */
    private int playerInset;
    /** The split's boundary follows the finger now (setPlayerInset lays the pages out, the rebuild waits). */
    private boolean liveSplit;

    /** U1 6.3: the band between the pages and the player's side panel, and its handle. */
    SplitBand splitBand;
    SplitHandle splitter;

    /** Centre of the band where the player panel takes {@code share} of the window (less the band). */
    /** How far past the widest stop (share of the window) the band is let go for the player to go full window. */
    static final float FULL_DRAG_SHARE = 0.10f;
    /**
     * With one place only (a nearly square screen, 5:5 fixed, user 2026-12-03 01:08 KST) the old 40% / 60% places are
     * gone; a drag as far as one of them still comes back to half, and only one well past it takes the whole window.
     */
    static final float FULL_DRAG_SHARE_ONE_STOP = 0.18f;

    /** How far past the widest place a let-go takes the player to the whole window (px). */
    static float fullDragAt(int W, int stops) {
        return Math.max(Ui.dpf(72), W * (stops <= 1 ? FULL_DRAG_SHARE_ONE_STOP : FULL_DRAG_SHARE));
    }

    private float bandCentre(float share) {
        int W = root.getWidth();
        float band = Ui.dpf(SplitRatio.BAND_DP);
        return W - (W - band) * share - band / 2f;
    }

    /** Where the handle waits in full screen: its centre this far from the window's left edge (dp). */
    static final int PARKED_X_DP = 14;

    /** The parked handle is being dragged out of the full screen: both sides follow it (SplitHandle's live owner). */
    private boolean dragFromParked;

    /** The handle let go far enough left: the rest of the way to the edge before the full screen. */
    private android.animation.ValueAnimator expandGlide;
    /** The split's grip waits at the full screen's left edge (off since user 12-03: Back returns to the split). */
    static final boolean PARK_HANDLE = true;
    /** The side panel's width when the handle was taken (-1: none): the pages keep at least the room they had then. */
    private int dragPagesInset = -1;

    /**
     * The split's boundary at a side panel {@code inset} wide while the handle moves. User 2026-12-03 ("탐색메뉴 쪼그라들지
     * 않아도 됨. 탐색메뉴 그대로 두고 위로 덮게"): as the player grows past where it was taken, the pages and their tab
     * bar keep their width and the player slides over them; given room back, they widen as before.
     */
    private void setPagesBeside(int inset) {
        int pages = dragPagesInset > 0 ? Math.min(inset, dragPagesInset) : inset;
        setPlayerInset(pages);
        if (pages != inset) syncSplit(inset);
    }

    /** The handle as the player is now (full screen parks it, a closed player hides it). */
    void syncSplitHandle() { syncSplit(playerInset); }

    /** The band (and, where there is more than one place for it, its handle) beside a side panel {@code px} wide. */
    private void syncSplit(int px) {
        int W = root.getWidth();
        if (px <= 0 || W <= 0) {
            endSideSlide();
            splitBand.setBandLeft(-1f);
            // (user 12-03 "핸들을 쭉 왼쪽에 냅두자": in full screen the handle waits at the window's left edge; dragged
            // right and let go it brings the split back)
            // (user 12-03 01:42 KST, "가로에서는 움직이진 않는데 핸들은 남아있음" / "세로에서도 5:5 고정": the split is fixed
            // half and half, so the grip parked at the full screen's left edge is gone; Back brings the split back)
            if (PARK_HANDLE && W > 0 && np != null && np.fullParked()) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) splitter.getLayoutParams();
                int ml = PARKED_X_DP == 0 ? 0 : Ui.dp(PARKED_X_DP) - lp.width / 2;
                if (lp.leftMargin != ml && !splitter.getDragging()) { lp.leftMargin = ml; splitter.requestLayout(); }
                // (user 12-03 "펼치면 핸들만 남아야지. 바는 왜남아": parked, the grip alone, no black band under it)
                splitter.setBandPx(0f);
                splitter.setVisibility(View.VISIBLE);
                splitter.bringToFront();
                // (at the edge the system's back swipe would take it: the grip's middle 200dp is kept for the handle)
                int h = root.getHeight();
                if (android.os.Build.VERSION.SDK_INT >= 29 && h > 0)
                    splitter.setSystemGestureExclusionRects(java.util.Collections.singletonList(
                            new android.graphics.Rect(0, h / 2 - Ui.dp(100), lp.width, h / 2 + Ui.dp(100))));
                return;
            }
            splitter.setVisibility(View.GONE);
            return;
        }
        float band = Ui.dpf(SplitRatio.BAND_DP);
        float left = W - px;
        // (sliding in with the panel: the slide places the band, the handle shows when it is there)
        if (slideTo >= 0f) { slideTo = left; splitter.setVisibility(View.GONE); return; }
        splitBand.setBandLeft(left);
        // (user 2026-12-02, "태블릿에서 해보는데 그거 안되는데?": with one place only (the tablet) the handle was hidden,
        // so the drag to the whole window could not start; it shows wherever there is a band)
        boolean drag = true;
        splitter.setBandPx(band);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) splitter.getLayoutParams();
        int ml = Math.round(left + band / 2f - lp.width / 2f);
        // (not while the handle is held or gliding: it follows the finger itself, by translation, as both sides move)
        if (lp.leftMargin != ml && !splitter.getDragging()) { lp.leftMargin = ml; splitter.requestLayout(); }
        splitter.setVisibility(drag ? View.VISIBLE : View.GONE);
    }

    /**
     * User 2026-12-01 (option A): the band does not fade in at its place while the panel is still rising (a black gap
     * beside it until the panel arrives); it comes in from the window's right edge with the panel, and the pages, as
     * they were on screen at full width, are cut back with it. Where the band ends up while the slide runs, or -1.
     */
    private float slideTo = -1f;
    /** The pages at full width over the narrowed ones while the band slides in (null: none). */
    private android.widget.ImageView slideCover;
    private int slideClipTop, slideClipBottom;

    /**
     * The side panel opens: the pages give it {@code px} (as {@link #setPlayerInset}), the band slides in with it
     * ({@link #sideSlide}). Without a copy of the pages (tests, no window) the inset is set at once, as before.
     */
    void slideInPlayer(int px) {
        android.view.Window w = getWindow();
        int pw = pageHost.getWidth(), ph = pageHost.getHeight(), W = root.getWidth();
        if ("robolectric".equals(android.os.Build.FINGERPRINT) || px <= 0 || playerInset == px || w == null || pw <= 0
                || ph <= 0 || W <= 0 || !pageHost.isAttachedToWindow()) {
            setPlayerInset(px);
            return;
        }
        endSideSlide();
        slideTo = W - px;
        int[] at = new int[2];
        pageHost.getLocationInWindow(at);
        final int left = pageHost.getLeft(), top = pageHost.getTop();
        slideClipTop = Math.max(0, header.getBottom() - top);
        slideClipBottom = Math.min(ph, dock.contentTop() - top);
        android.graphics.Bitmap b;
        try {
            b = android.graphics.Bitmap.createBitmap(pw, ph, android.graphics.Bitmap.Config.ARGB_8888);
        } catch (Throwable oom) {
            slideTo = -1f;
            setPlayerInset(px);
            return;
        }
        // the band at its place, not shown yet
        splitBand.slideTo(slideTo, 0f);
        final java.util.Map<String, float[]> tilesWere = tilesNow();
        try {
            android.view.PixelCopy.request(w, new android.graphics.Rect(at[0], at[1], at[0] + pw, at[1] + ph), b, res -> {
                boolean ok = res == android.view.PixelCopy.SUCCESS && !isFinishing() && slideClipBottom > slideClipTop
                        && slideTo >= 0f;
                if (ok) {
                    android.widget.ImageView cover = new android.widget.ImageView(this);
                    cover.setImageBitmap(b);
                    cover.setScaleType(android.widget.ImageView.ScaleType.MATRIX);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(pw, ph);
                    lp.leftMargin = left;
                    lp.topMargin = top;
                    backdrop.addView(cover, backdrop.indexOfChild(pageHost) + 1, lp);
                    slideCover = cover;
                    clipSlideCover(slideTo, left);
                } else b.recycle();
                // (now the pages narrow, under the copy, and are rebuilt for it there)
                underStill = ok;
                try { setPlayerInset(px); } finally { underStill = false; }
                if (!ok) endSideSlide();
                glideTilesFrom(tilesWere, Motion.RESIZE_MS);
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Throwable t) {
            b.recycle();
            slideTo = -1f;
            setPlayerInset(px);
        }
    }

    /** The side panel is {@code p} of the way open: the band (and the cut of the pages' copy) follows it. */
    void sideSlide(float p) {
        if (slideTo < 0f) return;
        int W = root.getWidth();
        if (W <= 0) { endSideSlide(); return; }
        // (user 2026-12-01: the panel rises out of the music bar in the right half; the pages stay as they were on screen
        // (the copy, whole) until it is there, and the band comes in at its place over the last stretch)
        // (user 2026-12-02, "구분 바 우측에서 나오는거 거슬림 그냥 분할 후 나타나기만 하면 되잖아": no band while the panel
        // comes in; it fades in at its place once the split is there, endSideSlide)
        splitBand.slideTo(slideTo, 0f);
        if (slideCover != null) clipSlideCover(slideTo, pageHost.getLeft());
        if (p >= 1f) endSideSlide();
    }

    /**
     * User 2026-12-01 ("아티스트 화면 전환 개 븅신같은거", recording: the artist page's left half of the wide layout stayed
     * until the panel was there, then jumped to the narrow layout): the pages take their new layout at once where they
     * will be; only the part the panel is coming over keeps the copy of the old pages, until the panel covers it.
     */
    private void clipSlideCover(float bandX, int coverLeft) {
        int l = Math.max(0, Math.round(bandX) - coverLeft);
        slideCover.setClipBounds(new android.graphics.Rect(l, slideClipTop, Math.max(l + 1, root.getWidth()), slideClipBottom));
    }

    /**
     * User 12-03 ("쟤들이 움직이는 애니메이션이 없어...폴더블 데모 앱 만들어서 할땐 있던건데"): the demo's tiles gliding to
     * their new cells as the split opens or closes, without laying the pages out on every frame (the reason the moving
     * split was given up): where each tile of the page in front is on screen now, by its key.
     */
    private java.util.Map<String, float[]> tilesNow() {
        java.util.Map<String, float[]> m = new java.util.HashMap<>();
        Page front = searching && searchPage != null ? searchPage : tabs[tab].top();
        if (front == null) return m;
        int[] at = new int[2];
        for (java.util.Map.Entry<String, View> e : front.tiles().entrySet()) {
            View v = e.getValue();
            if (v.getWidth() <= 0) continue;
            v.getLocationInWindow(at);
            m.put(e.getKey(), new float[]{at[0], at[1], v.getWidth() * v.getScaleX()});
        }
        return m;
    }

    /**
     * The page in front was laid out for its new width at once: its tiles start where {@code old} has them and glide to
     * their new cells (translation and scale only, one layout), new ones fade in.
     */
    private void glideTilesFrom(java.util.Map<String, float[]> old, long ms) {
        if (old == null || old.isEmpty() || !Motion.enabled()) return;
        root.post(() -> {
            Page front = searching && searchPage != null ? searchPage : tabs[tab].top();
            if (front == null) return;
            int[] at = new int[2];
            for (java.util.Map.Entry<String, View> e : front.tiles().entrySet()) {
                View v = e.getValue();
                if (v.getWidth() <= 0) continue;
                float[] o = old.get(e.getKey());
                v.animate().cancel();
                if (o == null) {
                    v.setAlpha(0f);
                    v.animate().alpha(1f).setDuration(ms).setInterpolator(FAST_OUT_SLOW_IN).start();
                    continue;
                }
                v.setTranslationX(0f); v.setTranslationY(0f); v.setScaleX(1f); v.setScaleY(1f);
                v.getLocationInWindow(at);
                float sc = o[2] / v.getWidth();
                if (Math.abs(o[0] - at[0]) < 1f && Math.abs(o[1] - at[1]) < 1f && Math.abs(sc - 1f) < 0.01f) continue;
                v.setPivotX(0f); v.setPivotY(0f);
                v.setTranslationX(o[0] - at[0]); v.setTranslationY(o[1] - at[1]);
                v.setScaleX(sc); v.setScaleY(sc);
                v.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(ms)
                        .setInterpolator(Motion.SPATIAL).start();
            }
        });
    }

    /**
     * The player goes from the whole window back to the split (Back, the parked handle): the pages are under it, out of
     * sight, so they are rebuilt for their width now, before the motion starts, not under a copy of them (61ms) as it
     * ends (user 12-03, "전체화면에서 뒤로가기 하면 분할로 갈 때 버벅임").
     */
    void setPlayerInsetUnderPlayer(int px) {
        root.removeCallbacks(reflowRelease);
        reflowHeld = false;
        reflowOwed = false;
        underStill = true;
        try { setPlayerInset(px); } finally { underStill = false; }
    }

    /** The slide is over (or given up): the band sits at its place, the copy goes, the handle comes back. */
    private void endSideSlide() {
        android.widget.ImageView c = slideCover;
        slideCover = null;
        if (c != null && STILL_SPLIT && slideTo >= 0f && !isFinishing()) {
            // (the panel is there and covers what is left of the copy: it goes)
            dropReflowCover();
            reflowCover = c;
            fadeThrough(c);
            c = null;
        }
        if (c != null) {
            backdrop.removeView(c);
            android.graphics.drawable.Drawable d = c.getDrawable();
            c.setImageDrawable(null);
            if (d instanceof android.graphics.drawable.BitmapDrawable) {
                android.graphics.Bitmap bm = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
                if (bm != null) bm.recycle();
            }
        }
        if (slideTo < 0f) return;
        slideTo = -1f;
        if (playerInset > 0) {
            splitBand.slideTo(root.getWidth() - playerInset, 0f);
            syncSplit(playerInset);
        }
    }

    // ------------------------------------------------------------------ split motion (user 2026-12-01, the demo)
    /**
     * The side panel opens or closes like the approved demo: the pages narrow (or widen) along with the panel instead
     * of jumping, and the grid tiles glide from their old cells to their new ones (two at a time, there is no
     * in-between column count). Margins and the band follow {@link #squeezeFrame}; tests set the inset at once.
     */
    private boolean squeezing;
    private int squeezeFrom, squeezeTo;
    private android.animation.ValueAnimator squeezeAnim;
    /** Tiles by key: where they were on screen (x, y, width) before the pages took the new width. */
    private final java.util.Map<String, float[]> squeezeOld = new java.util.HashMap<>();
    /** The rebuilt tiles that glide (found once they are laid out). */
    private final java.util.Map<String, View> squeezeTiles = new java.util.HashMap<>();
    private boolean squeezeTilesFound, squeezeReflowOwed;

    /** Every page but {@code front} is rebuilt for the new width when it is shown again. */
    private void markOthersStale(Page front) {
        for (NavStack st : tabs) for (Page p : st.stack) if (p != front) p.insetChanged(false);
        if (searchPage != null && searchPage != front && !searchPage.hasQuery()) searchPage.insetChanged(false);
    }

    private Page squeezeFront() { return searching && searchPage != null ? searchPage : tabs[tab].top(); }

    static final android.view.animation.PathInterpolator FAST_OUT_SLOW_IN =
            new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f);

    void squeezePlayer(int px, long ms) {
        int W = root.getWidth();
        if ("robolectric".equals(android.os.Build.FINGERPRINT) || W <= 0 || !pageHost.isAttachedToWindow()) {
            setPlayerInset(px);
            return;
        }
        if (squeezeAnim != null) squeezeAnim.cancel();
        endSqueeze();
        squeezeGen++;   // (a still still being taken for an earlier squeeze does nothing when it arrives)
        if (px == playerInset) { syncSplit(px); return; }
        // (user 2026-12-01, "스플릿뷰 애니메이션 2종 이상함", recordings: opening, the pages narrowed under a crossfade that
        // showed both layouts at once; closing, the pages stayed narrow beside a black gap until the panel was gone, then
        // jumped: now the pages as they are stay still while the panel opens over them and give way to the new layout
        // once it is there; closing, the pages take the whole width at once under a still that gives way right away.
        // Both hand over through black, never two layouts at once.)
        if (STILL_SPLIT) {
            endSideSlide();
            dropReflowCover();
            root.removeCallbacks(reflowRelease);
            reflowHeld = false;
            reflowOwed = false;
            if (px > 0) slideInPlayer(px); else widenUnderStill(ms);
            return;
        }
        endSideSlide();
        dropReflowCover();
        root.removeCallbacks(reflowRelease);
        reflowHeld = false;
        reflowOwed = false;
        squeezeOld.clear();
        Page front = searching && searchPage != null ? searchPage : tabs[tab].top();
        int[] at = new int[2];
        for (java.util.Map.Entry<String, View> e : front.tiles().entrySet()) {
            View v = e.getValue();
            v.getLocationInWindow(at);
            squeezeOld.put(e.getKey(), new float[]{at[0], at[1], v.getWidth() * v.getScaleX()});
        }
        // (from where the pages are now: a drag of the panel may have widened them part of the way already)
        squeezeFrom = ((FrameLayout.LayoutParams) pageHost.getLayoutParams()).rightMargin;
        squeezeTo = px;
        squeezing = true;
        squeezeTilesFound = false;
        squeezeReflowOwed = false;
        squeezeTiles.clear();
        setPlayerInset(px);
        // (the pages start at the old width and follow the panel)
        setSqueezeMargin(squeezeFrom);
        splitter.setVisibility(View.GONE);
        squeezeFrame(0f);
        final android.animation.ValueAnimator a = Ui.animate(0f, 1f, ms, FAST_OUT_SLOW_IN, v -> squeezeFrame((float) v.getAnimatedValue()));
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (squeezeAnim == a) { squeezeAnim = null; endSqueeze(); }
            }
        });
        squeezeAnim = a;
    }

    /**
     * User 2026-12-02 ("열고 닫을때 누르면 자동이 아니라 끌고가는거에 맞출수 있나?", "탐색이 실시간으로 안움직임"): while the
     * side panel is dragged down to close, the pages beside it widen with the finger, {@code k} of the way (0: the
     * panel's place, 1: the whole width); let go, the close or the way back runs on from there. Nothing is rebuilt.
     */
    void splitDrag(float k) {
        if (squeezing || playerInset <= 0) return;
        int W = root.getWidth();
        int m = Math.round(playerInset * (1f - Math.max(0f, Math.min(1f, k))));
        setSqueezeMargin(m);
        if (m >= playerInset) { syncSplit(playerInset); return; }
        splitter.setVisibility(View.GONE);
        // (user 2026-12-02, recording, "애니메이션에 띠 따라다녀 자꾸": the band followed the pages' edge over the moving
        // panel; it shows only where the split rests (syncSplit), none while the panel moves with the finger)
        splitBand.setBandLeft(-1f);
    }

    private void setSqueezeMargin(int m) {
        FrameLayout.LayoutParams pl = (FrameLayout.LayoutParams) pageHost.getLayoutParams();
        if (pl.rightMargin != m) { pl.rightMargin = m; pageHost.requestLayout(); }
        FrameLayout.LayoutParams hl = (FrameLayout.LayoutParams) header.getLayoutParams();
        if (hl.rightMargin != m) { hl.rightMargin = m; header.requestLayout(); }
    }

    /** {@code e} of the way from the old width to the new one. */
    private void squeezeFrame(float e) {
        if (!squeezing) return;
        int W = root.getWidth();
        int m = Math.round(squeezeFrom + (squeezeTo - squeezeFrom) * e);
        setSqueezeMargin(m);
        // (no band while it moves: it appears where the split rests)
        splitBand.setBandLeft(e >= 1f && m > 0 && W > 0 ? W - m : -1f);
        if (!squeezeTilesFound) {
            Page front = searching && searchPage != null ? searchPage : tabs[tab].top();
            java.util.Map<String, View> now = front.tiles();
            boolean laidOut = !now.isEmpty();
            for (View v : now.values()) if (!v.isLaidOut()) { laidOut = false; break; }
            if (laidOut || squeezeOld.isEmpty()) {
                squeezeTilesFound = true;
                for (java.util.Map.Entry<String, View> t : now.entrySet()) {
                    if (squeezeOld.containsKey(t.getKey())) squeezeTiles.put(t.getKey(), t.getValue());
                }
            }
        }
        int[] at = new int[2];
        for (java.util.Map.Entry<String, View> t : squeezeTiles.entrySet()) {
            View v = t.getValue();
            float[] o = squeezeOld.get(t.getKey());
            if (o == null || v.getWidth() <= 0) continue;
            v.getLocationInWindow(at);
            // (where the tile rests in the layout of this frame: its place less what this squeeze moved it)
            float rx = at[0] - v.getTranslationX(), ry = at[1] - v.getTranslationY();
            float f = 1f - e;
            v.setPivotX(0f);
            v.setPivotY(0f);
            v.setTranslationX((o[0] - rx) * f);
            v.setTranslationY((o[1] - ry) * f);
            float s = 1f + (o[2] / v.getWidth() - 1f) * f;
            v.setScaleX(s);
            v.setScaleY(s);
        }
    }

    /** The squeeze is over (or cut short): the tiles sit in their cells, the pages and the band at the new width. */
    private void endSqueeze() {
        if (!squeezing) return;
        squeezing = false;
        for (View v : squeezeTiles.values()) {
            v.setTranslationX(0f);
            v.setTranslationY(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
        }
        squeezeTiles.clear();
        squeezeOld.clear();
        setSqueezeMargin(playerInset);
        syncSplit(playerInset);
        if (squeezeReflowOwed) {
            squeezeReflowOwed = false;
            if (!resizing) reflowUnderCover();
        }
    }

    /** Width the player's side panel and its band take from the right now (0: none). */
    int playerInsetPx() { return playerInset; }

    void setPlayerInset(int px) {
        syncSplit(px);
        // (U1 6.2: the pages' own kind may change with the area the panel leaves them)
        boolean wasTabletUi = tabletUi();
        float[] headerWas = header != null && header.getWidth() > 0 ? header.snapshot() : null;
        boolean changed = px != playerInset;
        if (changed) {
            playerInset = px;
            ((FrameLayout.LayoutParams) pageHost.getLayoutParams()).rightMargin = px;
            pageHost.requestLayout();
            ((FrameLayout.LayoutParams) header.getLayoutParams()).rightMargin = px;
            header.requestLayout();
            // the reader's place, before the new margin (and a sidebar parked or brought back) is laid out
            if (!resizing) {
                for (NavStack s : tabs) for (Page p : s.stack) p.keepAnchor();
                if (searchPage != null && !searchPage.hasQuery()) searchPage.keepAnchor();
            }
        }
        insetBatch++;
        try {
            dock.setPlayerInset(px);
        } finally { insetBatch--; }
        if (tabletUi() != wasTabletUi && !resizing) {
            // phone pages beside the panel (or tablet ones again): header and page insets as on a fold / unfold; the pages
            // themselves are rebuilt once, below
            fitHeader();
            for (NavStack s : tabs) s.applyInsets();
            if (searchPage != null) searchPage.applyInsets();
            syncHeader();
            if (headerWas != null) header.morphFrom(headerWas);
            insetDirty = true;
        }
        // the pages are built for the content width (titles, grids, two-pane layouts): as after a window size change, the
        // page in front is rebuilt for the new width (once the sidebar has followed), the others when shown again; once
        // for both insets. (A window size change rebuilds them itself, after the player has set its inset.)
        if (liveSplit) { if (changed) insetDirty = true; return; }
        if ((changed || insetDirty) && !resizing) {
            // (squeezing: rebuilt at once for the new width; the tiles glide there from where they were)
            if (squeezing) {
                // (user 2026-12-01, "스플릿 전환 버벅임": a page that would load again (spinners, blank rows) is rebuilt
                // under a still when the squeeze is over; one that redraws at once is rebuilt now so its tiles glide)
                Page f = squeezeFront();
                // (user 2026-12-01 "움직이는 애니메이션들 다 어디가고": every page is rebuilt at the start and moves with
                // the panel; nothing waits for a still at the end)
                if (!f.rebuildsForWidth() && tabletUi() == wasTabletUi) { markOthersStale(f); f.insetChanged(true); }
                else reflowPagesForInsets();
            }
            else if (underStill) reflowPagesForInsets();
            else if (reflowHeld) reflowOwed = true; else reflowUnderCover();
        }
        insetDirty = false;
    }

    /** The pages' rebuild for a new width waits ({@link #holdReflow}); one is owed when the wait ends. */
    private boolean reflowHeld, reflowOwed;
    private final Runnable reflowRelease = this::releaseReflow;

    /**
     * The player is about to move for {@code ms} (side panel opening / closing, side panel and whole window): the pages
     * take their new width at once (one layout pass) but are rebuilt for it only when the move is over, so the rebuild
     * (new views, pictures) costs the animation no frames (user 2026-12-01: stutter, the pages "refreshing"). Tests
     * rebuild at once, as before.
     */
    void holdReflow(long ms) {
        if ("robolectric".equals(android.os.Build.FINGERPRINT)) return;
        if (FrameStats.enabled) FrameStats.mark("player-move");
        reflowHeld = true;
        root.removeCallbacks(reflowRelease);
        root.postDelayed(reflowRelease, ms);
    }

    private void releaseReflow() {
        root.removeCallbacks(reflowRelease);
        reflowHeld = false;
        if (!reflowOwed) return;
        reflowOwed = false;
        if (!resizing) reflowUnderCover();
    }

    /** A still of the pages over them while they are rebuilt for the side panel's new width (null: none). */
    private android.widget.ImageView reflowCover;

    /**
     * User 2026-12-01 (like Spotify): the pages change width beside the side panel without a blank page or a loading
     * spinner. The pages as they are on screen are copied, the copy is laid over them, the pages are rebuilt under it,
     * and the copy fades away once they have had time to fill in. Without a copy (tests, no window) they are rebuilt
     * at once, as before.
     */
    private void reflowUnderCover() {
        android.view.Window w = getWindow();
        int pw = pageHost.getWidth(), ph = pageHost.getHeight();
        // (the player over the whole window: nothing of the pages on screen to copy, and nobody sees them rebuilt)
        boolean hidden = np != null && np.getVisibility() == View.VISIBLE && !np.isSide();
        if ("robolectric".equals(android.os.Build.FINGERPRINT) || hidden || w == null || pw <= 0 || ph <= 0 || !pageHost.isAttachedToWindow()) {
            reflowPagesForInsets();
            return;
        }
        int[] at = new int[2];
        pageHost.getLocationInWindow(at);
        final int left = pageHost.getLeft(), top = pageHost.getTop();
        // (only the part between the header and the tabs: those two stay live glass over the pages)
        final int clipTop = Math.max(0, header.getBottom() - top), clipBottom = Math.min(ph, dock.contentTop() - top);
        android.graphics.Bitmap b;
        try {
            b = android.graphics.Bitmap.createBitmap(pw, ph, android.graphics.Bitmap.Config.ARGB_8888);
        } catch (Throwable oom) {
            reflowPagesForInsets();
            return;
        }
        try {
            android.view.PixelCopy.request(w, new android.graphics.Rect(at[0], at[1], at[0] + pw, at[1] + ph), b, res -> {
                if (res != android.view.PixelCopy.SUCCESS || isFinishing() || clipBottom <= clipTop) {
                    b.recycle();
                    reflowPagesForInsets();
                    return;
                }
                dropReflowCover();
                android.widget.ImageView cover = new android.widget.ImageView(this);
                cover.setImageBitmap(b);
                cover.setScaleType(android.widget.ImageView.ScaleType.MATRIX);
                cover.setClipBounds(new android.graphics.Rect(0, clipTop, pw, clipBottom));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(pw, ph);
                lp.leftMargin = left;
                lp.topMargin = top;
                backdrop.addView(cover, backdrop.indexOfChild(pageHost) + 1, lp);
                reflowCover = cover;
                reflowPagesForInsets();
                cover.animate().alpha(0f).setStartDelay(140).setDuration(160).withEndAction(() -> {
                    if (reflowCover == cover) dropReflowCover();
                }).start();
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Throwable t) {
            b.recycle();
            reflowPagesForInsets();
        }
    }

    /**
     * User 2026-12-01 ("the browse page stutters as it changes"): a still of the old layout fading over pages the reader
     * already scrolls shows both at once; a touch takes the still away at once.
     */
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && reflowCover != null) dropReflowCover();
        return super.dispatchTouchEvent(e);
    }

    /** Split motion with a still of the pages (see {@link #squeezePlayer}); false: the tile glide of the demo. */
    // (user 2026-12-01 "아니 움직이는 애니메이션들 다 어디가고 이런거만 남았니?": the moving split is back, the pages
    // narrowing and widening along with the panel and their tiles gliding; the still-based handover is kept for reference)
    // (user 2026-12-02, recording "사이드바 옆으로 쪼그라듬" and the pick "한 번에 폭 변경, 패널이 덮기": the moving split
    // laid the pages out every frame and scaled their tiles; the pages take their new width once and the panel comes over
    // them)
    static final boolean STILL_SPLIT = true;
    /** setPlayerInset is called with a still of the pages over them: they are rebuilt at once, under it. */
    private boolean underStill;

    /** The still gives way: it fades out, then the pages (rebuilt under it) fade in; never both at once. */
    private void fadeThrough(android.widget.ImageView still) {
        // (user 2026-12-01 "스플릿 뷰 펼칠때마다 탐색탭 리프레쉬 되는건": through black the pages looked reloaded each
        // time; now the still gives way to the rebuilt pages in one frame, no black and no fade in)
        pageHost.animate().cancel();
        pageHost.setAlpha(1f);
        still.postOnAnimation(() -> {
            if (reflowCover == still) dropReflowCover();
        });
    }

    /**
     * The side panel closes: the pages take the whole width at once (rebuilt for it) under a still of them as they were,
     * which gives way right away, while the panel shrinks into the music bar over them.
     */
    /** Counts squeezes, so a still asked for by an earlier one is dropped (a drag down let go short re-opens at once). */
    private int squeezeGen;

    private void widenUnderStill(long ms) {
        android.view.Window w = getWindow();
        int pw = pageHost.getWidth(), ph = pageHost.getHeight();
        if (w == null || pw <= 0 || ph <= 0) { setPlayerInset(0); return; }
        int[] at = new int[2];
        pageHost.getLocationInWindow(at);
        final int left = pageHost.getLeft(), top = pageHost.getTop();
        final int clipTop = Math.max(0, header.getBottom() - top), clipBottom = Math.min(ph, dock.contentTop() - top);
        final java.util.Map<String, float[]> tilesWere = tilesNow();
        final int gen = squeezeGen;
        android.graphics.Bitmap b;
        try {
            b = android.graphics.Bitmap.createBitmap(pw, ph, android.graphics.Bitmap.Config.ARGB_8888);
        } catch (Throwable oom) {
            setPlayerInset(0);
            return;
        }
        try {
            android.view.PixelCopy.request(w, new android.graphics.Rect(at[0], at[1], at[0] + pw, at[1] + ph), b, res -> {
                if (gen != squeezeGen) { b.recycle(); return; }
                boolean ok = res == android.view.PixelCopy.SUCCESS && !isFinishing() && clipBottom > clipTop;
                if (!ok) {
                    b.recycle();
                    setPlayerInset(0);
                    return;
                }
                dropReflowCover();
                android.widget.ImageView still = new android.widget.ImageView(this);
                still.setImageBitmap(b);
                still.setScaleType(android.widget.ImageView.ScaleType.MATRIX);
                still.setClipBounds(new android.graphics.Rect(0, clipTop, pw, clipBottom));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(pw, ph);
                lp.leftMargin = left;
                lp.topMargin = top;
                backdrop.addView(still, backdrop.indexOfChild(pageHost) + 1, lp);
                reflowCover = still;
                underStill = true;
                try { setPlayerInset(0); } finally { underStill = false; }
                fadeThrough(still);
                glideTilesFrom(tilesWere, Math.max(ms, Motion.RESIZE_MS));
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Throwable t) {
            b.recycle();
            setPlayerInset(0);
        }
    }

    private void dropReflowCover() {
        android.widget.ImageView c = reflowCover;
        if (c == null) return;
        reflowCover = null;
        c.animate().cancel();
        pageHost.animate().cancel();
        pageHost.setAlpha(1f);
        backdrop.removeView(c);
        android.graphics.drawable.Drawable d = c.getDrawable();
        c.setImageDrawable(null);
        if (d instanceof android.graphics.drawable.BitmapDrawable) {
            android.graphics.Bitmap bm = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
            if (bm != null) bm.recycle();
        }
    }

    /** Library shortcuts: library tab, back to its root, then that list. */
    void openLibrarySection(String kind) {
        if (tab != 2) onTab(2, false);
        tabs[2].popToRoot();
        Page p;
        switch (kind) {
            case "all": { Widgets.Item all = new Widgets.Item(); all.title = getString(R.string.all_songs); p = new Pages.LocalListPage(this, all); break; }
            case "lalbums": p = new Pages.LocalGroupsPage(this, true); break;
            case "lartists": p = new Pages.LocalGroupsPage(this, false); break;
            default: {
                if (!Spotify.loggedIn()) { Player.toast(R.string.login_needed); return; }
                int title = "liked".equals(kind) ? R.string.lib_liked : "playlists".equals(kind) ? R.string.lib_playlists
                        : "albums".equals(kind) ? R.string.lib_albums : "artists".equals(kind) ? R.string.lib_artists : R.string.lib_recent;
                p = new Pages.ListPage(this, getString(title), kind);
            }
        }
        push(p);
    }

    @Override public void onSearch() {
        if (searchPage == null) {
            searchPage = new Pages.SearchPage(this);
            pageHost.addView(searchPage, match());
        }
        searching = true;
        searchPage.setVisibility(View.VISIBLE);
        searchPage.show();
        searchPage.setAlpha(0f);
        searchPage.setTranslationY(Ui.dp(16));
        searchPage.animate().alpha(1f).translationY(0).setDuration(320).setInterpolator(Ui.EMPHASIZED).start();
        dock.setSearchMode(true);
        syncHeader();
    }

    @Override public void onExitSearch() {
        searching = false;
        dock.setSearchMode(false);
        if (searchPage != null) {
            Pages.SearchPage s = searchPage;
            s.animate().alpha(0f).setDuration(200).withEndAction(() -> s.setVisibility(View.GONE)).start();
        }
        header.post(this::syncHeader);
    }

    @Override public void onQuery(String q, boolean submit) {
        if (searchPage != null) searchPage.query(q, submit);
    }

    // ------------------------------------------------------------------ Header.Listener
    @Override public void onHeaderButton(int icon, RectF anchor) {
        if (icon == Icons.QUEUE || icon == Icons.SPOTIFY || icon == Icons.PRISM || icon == Icons.SOURCE_APPLE) {
            sourceMenu(anchor);
        } else if (icon == Icons.PROFILE) {
            // (user 12-03, approved mock-up v4: under the service toggle the two accounts as cards and a row of tiles,
            // sleep timer · updates · settings; sign-out is on each account's own page, not in this menu)
            // (user 12-03, "재생 소스 선택을 이런식으로 2중으로 만들지 말고 ... 토글바로": the service is chosen on a toggle
            // at the menu's top (SourceToggle), not in a second menu)
            // (user 12-03, "재생기기 전환은 하단 재생바로": the output is picked from the strip's device button, not here)
            final String[] keys = {"local", "spotify", "apple"};
            int cur = isLocalSource() ? 0 : isAppleSource() ? 2 : 1;
            final GlassMenu[] menu = new GlassMenu[1];
            SourceToggle tg = new SourceToggle(this, new int[]{Icons.PRISM, Icons.SPOTIFY, Icons.SOURCE_APPLE},
                    new String[]{getString(R.string.source_local), "Spotify", "Apple Music"}, cur, i -> {
                        if (menu[0] != null) menu[0].dismiss();
                        root.postDelayed(() -> setSource(keys[i]), 140);
                    });
            Runnable close = () -> { if (menu[0] != null) menu[0].dismiss(); };
            AccountPanel panel = new AccountPanel(this, new AccountPanel.Actions() {
                @Override public void spotify() {
                    close.run();
                    if (Spotify.loggedIn()) push(new Settings.AccountPage(MainActivity.this));
                    else if (Spotify.configured()) Spotify.login(MainActivity.this);
                    else push(new Settings.SetupGuidePage(MainActivity.this));
                }
                @Override public void apple() {
                    close.run();
                    if (AppleMusic.getAuthorized()) appleAccountMenu(anchor);
                    else AppleMusic.signIn(MainActivity.this);
                }
                @Override public void sleep(RectF at) {
                    close.run();
                    root.postDelayed(() -> GlassMenu.sheet(MainActivity.this, at, getString(R.string.sleep_timer),
                            GlassMenu.sleepEntries(MainActivity.this, null)), 160);
                }
                @Override public void update() {
                    Updater.check((r, err) -> {
                        Updater.known = r;
                        if (r != null) { close.run(); Updater.offer(MainActivity.this, r); }
                        else Player.toast(err != null ? R.string.upd_failed : R.string.upd_latest);
                    });
                }
                @Override public void settings() { close.run(); openSettingsTab(); }
            });
            menu[0] = GlassMenu.showWithHeader(this, anchor, tg, new ArrayList<>(), SOURCE_MENU_W_DP, panel);
        } else if (icon == Icons.MORE) {
            Page p = currentPage();
            if (p instanceof Pages.DetailPage) ((Pages.DetailPage) p).openMenu(anchor);
            else if (p instanceof Pages.UnifiedPlaylistDetailPage) ((Pages.UnifiedPlaylistDetailPage) p).openMenu(anchor);
        }
    }

    /** Apple Music signed in: its account's menu (sign out). */
    private void appleAccountMenu(RectF anchor) {
        List<GlassMenu.Entry> e = new ArrayList<>();
        e.add(new GlassMenu.Entry(getString(R.string.apple_signout), Icons.LOGOUT, false, AppleMusic::signOut));
        root.postDelayed(() -> GlassMenu.show(this, anchor, e), 160);
    }

    /** The account menu's width with the service toggle in it (dp). */
    static final int SOURCE_MENU_W_DP = 296;

    /** The music service in use, by name (the account menu's entry for switching). */
    String sourceName() {
        if (isLocalSource()) return getString(R.string.source_local);
        if (isAppleSource()) return "Apple Music";
        return "Spotify";
    }

    /** Music source picker: Local / Spotify / Apple Music. */
    void sourceMenu(RectF anchor) {
        {
            List<GlassMenu.Entry> e = new ArrayList<>();
            e.add(new GlassMenu.Entry(getString(R.string.source_local), Icons.PRISM, isLocalSource(), () -> setSource("local")));
            e.add(new GlassMenu.Entry("Spotify", Icons.SPOTIFY, isSpotifySource(), () -> setSource("spotify")));
            e.add(new GlassMenu.Entry("Apple Music", Icons.SOURCE_APPLE, isAppleSource(), () -> setSource("apple")));
            if (isAppleSource() && AppleMusic.getAuthorized())
                e.add(new GlassMenu.Entry(getString(R.string.apple_signout), Icons.LOGOUT, false, AppleMusic::signOut));
            if (isSpotifySource() && Spotify.loggedIn())
                e.add(new GlassMenu.Entry(getString(R.string.choose_device), Icons.DEVICE, false, () -> np.deviceMenuAt(anchor)));
            GlassMenu.show(this, anchor, e);
        }
    }

    /** Settings (tab 3, without a slot in the tabs): from the profile menu. */
    void openSettingsTab() {
        if (searching) onExitSearch();
        if (tab == 3) { NavStack s = tabs[3]; if (s.stack.size() > 1) s.popToRoot(); return; }
        dock.select(3, true);
        switchTab(3);
    }

    @Override public void onBack() { onBackPressed(); }

    /** Starts the in-app Spotify player, or asks to reconnect once if the old login lacks "streaming". */
    void startSpotifyPlayer() {
        if (!Spotify.loggedIn()) return;
        if (!Spotify.hasScope("streaming")) {
            if (!prefs(this).getBoolean("asked_streaming", false)) {
                prefs(this).edit().putBoolean("asked_streaming", true).apply();
                Toast.makeText(this, R.string.relogin_streaming, Toast.LENGTH_LONG).show();
            }
            return;
        }
        SpotifyWeb.start(this, root);
    }

    @Override protected void onDestroy() {
        FrameStats.uninstall(this);
        if (Player.activity == this) Player.activity = null;
        // closing the app (Recents swipe / back) while Spotify plays in-app: the player keeps running in this process
        // under the media service, like any music app. Paused, or a re-creation: just let go of this window.
        if (isFinishing() && !(Player.playing && LocalMusic.PlaybackService.inApp())) {
            SpotifyWeb.stop();
            if (!Player.playing) LocalMusic.PlaybackService.stopNow();
        } else {
            SpotifyWeb.detach(this);
        }
        // the Apple page lives on while it plays (the media service holds it), like the in-app Spotify player
        if (isFinishing() && !(Player.playing && AppleMusic.owns())) AppleMusic.stop();
        else AppleMusic.detach(this);
        super.onDestroy();
    }

    // ------------------------------------------------------------------ music source
    static String source(Context c) {
        return prefs(c).getString("source", Spotify.loggedIn() ? "spotify" : "local");
    }

    /** On-device music is the default until a Spotify account is connected. */
    static boolean isLocalSource(Context c) { return "local".equals(source(c)); }

    boolean isLocalSource() { return isLocalSource(this); }
    /** Apple Music through Apple's web player (AppleMusic). */
    static boolean isAppleSource(Context c) { return "apple".equals(source(c)); }
    boolean isAppleSource() { return isAppleSource(this); }
    boolean isSpotifySource() { return !isLocalSource() && !isAppleSource(); }

    // ------------------------------------------------------------------ custom album & playlist covers
    private String coverAlbum;
    private java.util.function.Consumer<Uri> playlistCoverCb;

    void pickCover(String albumKey) {
        coverAlbum = albumKey;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try { startActivityForResult(i, 77); } catch (Exception e) { Toast.makeText(this, R.string.action_failed, Toast.LENGTH_SHORT).show(); }
    }

    void pickPlaylistCover(java.util.function.Consumer<Uri> cb) {
        playlistCoverCb = cb;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try { startActivityForResult(i, 78); } catch (Exception e) { Toast.makeText(this, R.string.action_failed, Toast.LENGTH_SHORT).show(); }
    }

    private java.util.function.Consumer<Uri> lyricsFileCb;

    /** A .lrc / .txt file for the lyrics editor (LyricsEdit). */
    void pickLyricsFile(java.util.function.Consumer<Uri> cb) {
        lyricsFileCb = cb;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, 81); } catch (Exception e) { Toast.makeText(this, R.string.action_failed, Toast.LENGTH_SHORT).show(); }
    }

    @SuppressWarnings("deprecation")
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        // (several pictures come back in the clip data, with no single data Uri)
        if (code == Feedback.REQ_PICK) { if (result == RESULT_OK) Feedback.picked(this, data); return; }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (code == 81 && lyricsFileCb != null) {
            java.util.function.Consumer<Uri> cb = lyricsFileCb;
            lyricsFileCb = null;
            cb.accept(data.getData());
            return;
        }
        if (code == 78 && playlistCoverCb != null) {
            java.util.function.Consumer<Uri> cb = playlistCoverCb;
            playlistCoverCb = null;
            cb.accept(data.getData());
            return;
        }
        if (code == SettingsBackup.REQ_EXPORT) { SettingsBackup.write(this, data.getData()); return; }
        if (code == SettingsBackup.REQ_IMPORT) { SettingsBackup.read(this, data.getData()); return; }
        if (code != 77 || coverAlbum == null) return;
        String album = coverAlbum;
        Uri img = data.getData();
        Spotify.IO.execute(() -> {
            // decode + save off the main thread; the swap on screen happens through LocalMusic.artChanged
            boolean ok = LocalMusic.setCover(album, img);
            if (!ok) Spotify.MAIN.post(() -> Toast.makeText(this, R.string.action_failed, Toast.LENGTH_SHORT).show());
        });
    }

    /**
     * An album's cover changed: swap the images in place on every page (home, library, album, mini bar…) and redo
     * only the page in front (its cover buttons change). Rebuilding every page at once is what froze the home screen.
     */
    void onAlbumArtChanged(String from, String to) {
        Img.replaceArt(root, from, to);
        Page p = currentPage();
        if (p instanceof Pages.LocalListPage) p.rebuild();
    }

    void setSource(String s) {
        prefs(this).edit().putString("source", s).apply();
        // (the bottom bar's source switch comes back to the streaming source used last)
        if (!"local".equals(s)) prefs(this).edit().putString(NavTabs.PREF_LAST_STREAM, s).apply();
        if ("local".equals(s) && !LocalMusic.hasPermission(this)) LocalMusic.requestPermission(this);
        // not read yet (e.g. permission granted after start): read it now and show it as soon as it is in
        else if ("local".equals(s) && !LocalMusic.loaded) LocalMusic.load(this, () -> { if (isLocalSource()) reloadAll(); });
        if ("apple".equals(s)) AppleMusic.start(this, root);
        reloadAll();
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == 41) LocalMusic.load(this, this::reloadAll);
        if (code == 42) AudioInfo.init(this, true);
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        int code = event.getKeyCode();
        if (code == android.view.KeyEvent.KEYCODE_VOLUME_UP || code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
                || code == android.view.KeyEvent.KEYCODE_VOLUME_MUTE) {
            boolean handled = super.dispatchKeyEvent(event);
            if (np != null) {
                np.syncVolumeNow();
                root.post(np::syncVolumeNow);
            }
            return handled;
        }
        return super.dispatchKeyEvent(event);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (GlassMenu.dismissAny(root)) return;
        // (an open queue sheet goes down first, a cover turned over to its album turns back first, then the lyrics or the
        // queue close: U1 3.6)
        if (np.isOpen() && np.backStep()) return;
        // (user 2026-12-02, "왜 탐색기 뒤로 가는데 스플릿뷰가 닫히지?": in the split, back goes back in the explorer beside
        // the player first; the split closes only from the explorer's first page)
        if (np.isSide() && np.getVisibility() == View.VISIBLE && np.openP > 0.5f) {
            if (searching) { onExitSearch(); return; }
            if (tabs[tab].pop()) return;
        }
        // (user 2026-12-03, "전체화면에서 뒤로가기 하면 자동으로 분할모드로 붙게": the whole window's player goes back into
        // the split first, where the window has one; the split closes on the next back)
        if (np.getVisibility() == View.VISIBLE && np.openP > 0.5f && !np.isSide() && np.collapse()) return;
        if (np.getVisibility() == View.VISIBLE && np.openP > 0.5f) { np.close(); return; }
        if (searching) { onExitSearch(); return; }
        if (tabs[tab].pop()) return;
        int first = firstTab();
        if (tab != first) { dock.select(first, true); switchTab(first); return; }
        super.onBackPressed();
    }

    // ------------------------------------------------------------------ player chrome
    void onPlayerProgress(float p) {
        playerP = p;
        header.setContentAlpha(Ui.clamp(1f - p * 1.6f, 0f, 1f));
        float da = Ui.clamp(1f - p * 1.8f, 0f, 1f);
        dock.setAlpha(da);
        dock.setTranslationY(Ui.dpf(30) * Ui.clamp(p * 1.4f, 0f, 1f));
        dock.invalidate(); // moved: its glass must re-sample at the new offset
        header.invalidate();
        dock.setVisibility(p >= 0.999f ? View.INVISIBLE : View.VISIBLE);
        header.setVisibility(p >= 0.999f ? View.INVISIBLE : View.VISIBLE);
        setLightStatus(p < 0.45f);
    }

    private Boolean lightStatus;

    private void setLightStatus(boolean light) {
        boolean want = light && !Ui.dark;
        if (lightStatus != null && want == lightStatus && getWindow().getInsetsController() != null) return;
        lightStatus = want;
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        c.setSystemBarsAppearance(want ? mask : 0, mask);
    }

    void invalidateChrome() {
        header.invalidate();
        dock.invalidate();
    }

    /**
     * The accent changed on its own (accent "Album", a new cover): the player, the bars and the chrome take it now; the
     * pages take it the next time they are shown (rebuilding the page in front on every song would jolt it).
     */
    void accentChanged() {
        // (a cover answered before the window was built: it is built with the new accent anyway)
        if (np == null || dock == null || header == null) return;
        np.applyStyle();
        invalidateChrome();
        Page cur = currentPage();
        for (NavStack s : tabs) {
            if (s == null) continue;
            for (Page p : s.stack) if (p != cur) p.screenChanged(false);
        }
        if (searchPage != null && searchPage != cur) searchPage.screenChanged(false);
    }

    /** Re-applies style (A / G) or accent color across all chrome, player, and pages without losing position. */
    void refreshAppearance() {
        getWindow().getDecorView().setBackgroundColor(Ui.bg());
        backdrop.setBackgroundColor(Ui.bg());
        np.applyStyle();
        dock.select(tab, false);
        dock.requestLayout();
        invalidateChrome();
        Page cur = currentPage();
        int keepY = cur == null ? 0 : cur.scroll.getScrollY();
        for (NavStack s : tabs) {
            if (s == null) continue;
            for (Page p : s.stack) {
                p.setGrouped(p.grouped);
                p.rebuild();
            }
        }
        if (searchPage != null) {
            searchPage.setGrouped(searchPage.grouped);
            searchPage.rebuild();
        }
        if (cur != null && keepY > 0) cur.scroll.post(() -> cur.scroll.scrollTo(0, keepY));
    }

    // ------------------------------------------------------------------ bottom bar places (NavTabs)
    /** The tab that shows {@code kind}, made the first time it is asked for (-1: the source switch, or nothing to show). */
    int tabFor(String kind) {
        int fixed = NavTabs.fixedTab(kind);
        if (fixed >= 0) return fixed;
        int i = extraKinds.indexOf(kind);
        if (i >= 0) return 4 + i;
        Page p = (Page) NavTabs.rootPage(this, kind);
        if (p == null) return -1;
        NavStack s = new NavStack(p);
        s.setVisibility(View.GONE);
        pageHost.addView(s, match());
        s.applyInsets();
        extraKinds.add(kind);
        tabs = java.util.Arrays.copyOf(tabs, tabs.length + 1);
        tabs[tabs.length - 1] = s;
        return tabs.length - 1;
    }

    /** The kind of place tab {@code t} is ({@link Dock#SOURCE_TAB}: the source switch). */
    String kindOfTab(int t) {
        switch (t) {
            case 0: return NavTabs.HOME;
            case 1: return NavTabs.EXPLORE;
            case 2: return NavTabs.LIBRARY;
            case 3: return NavTabs.SETTINGS;
            case Dock.SOURCE_TAB: return NavTabs.SOURCE;
            default: return t >= 4 && t - 4 < extraKinds.size() ? extraKinds.get(t - 4) : NavTabs.HOME;
        }
    }

    /** Lays the bottom bar out with the places chosen in Settings → Bottom bar (user 2026-12-02). */
    void applyNavTabs() {
        List<Integer> l = new ArrayList<>();
        for (String k : NavTabs.list(this)) {
            int t = NavTabs.SOURCE.equals(k) ? Dock.SOURCE_TAB : tabFor(k);
            if (t != -1) l.add(t);
        }
        if (l.isEmpty()) l.add(0);
        int[] slots = new int[l.size()];
        for (int i = 0; i < slots.length; i++) slots[i] = l.get(i);
        dock.setSlots(slots, NavTabs.searchLeft(this));
        if (dock.selected != tab) dock.select(tab, false);
    }

    /** The bar's first page tab (back from another tab goes there); home when the bar has only the source switch. */
    int firstTab() {
        for (int t : dock.slots()) if (t >= 0) return t;
        return 0;
    }

    @Override public int tabIcon(int t) { return NavTabs.icon(this, kindOfTab(t)); }
    @Override public String tabLabel(int t) { return NavTabs.label(this, kindOfTab(t)); }

    @Override public void onSourceSwitch() {
        setSource(NavTabs.nextSource(this));
        dock.invalidate();
    }

    void reloadAll() {
        // the bottom bar's library places show another source's library: their first pages are made again for it
        for (int i = 0; i < extraKinds.size(); i++) {
            Page p = (Page) NavTabs.rootPage(this, extraKinds.get(i));
            if (p != null) tabs[4 + i].replaceRoot(p);
        }
        for (NavStack s : tabs) {
            while (s.stack.size() > 1) { Page p = s.stack.remove(s.stack.size() - 1); s.removeView(p); }
            s.top().setTranslationX(0);
            s.top().setAlpha(1f);
            s.top().rebuild();
        }
        syncHeader();
    }

    /** Refreshes the content tabs but leaves any stack showing settings where it is (a settings toggle must not throw
     *  the user back to the settings root). */
    void reloadContent() {
        for (NavStack s : tabs) {
            boolean inSettings = false;
            for (Page p : s.stack) if (p instanceof Settings.SettingsPage || p instanceof Settings.Sub) { inSettings = true; break; }
            if (inSettings) continue;
            while (s.stack.size() > 1) { Page p = s.stack.remove(s.stack.size() - 1); s.removeView(p); }
            s.top().setTranslationX(0);
            s.top().setAlpha(1f);
            s.top().rebuild();
        }
        syncHeader();
    }

    // ------------------------------------------------------------------ actions
    /**
     * A shelf card at {@code at} (window coordinates) was tapped: an album, playlist or artist page grows out of the
     * card ({@link NavStack#pushFrom}); anything else (a song, an action) as {@link #openItem}.
     */
    void openItemFrom(Widgets.Item it, android.graphics.RectF at) {
        if (it == null) return;
        boolean song = "track".equals(it.type) || "ltrack".equals(it.type) || "episode".equals(it.type) || "chapter".equals(it.type);
        if (it.action != null || song || searching || at == null || at.width() < 2f) { openItem(it); return; }
        Page p = "lalbum".equals(it.type) || "lartist".equals(it.type) ? new Pages.LocalListPage(this, it) : new Pages.DetailPage(this, it);
        int[] w = new int[2];
        tabs[tab].getLocationInWindow(w);
        android.graphics.RectF local = new android.graphics.RectF(at);
        local.offset(-w[0], -w[1]);
        tabs[tab].pushFrom(p, local);
        dock.setCollapsed(false);
    }

    void openItem(Widgets.Item it) {
        if (it == null) return;
        if (it.action != null) { it.action.run(); return; }
        if ("lalbum".equals(it.type) || "lartist".equals(it.type)) { push(new Pages.LocalListPage(this, it)); return; }
        if ("track".equals(it.type) || "ltrack".equals(it.type) || "episode".equals(it.type) || "chapter".equals(it.type)) {
            List<Widgets.Item> one = new ArrayList<>();
            one.add(it);
            playList(one, 0, null);
            return;
        }
        push(new Pages.DetailPage(this, it));
    }

    /** Navigates directly to the currently playing playlist / album / source list (from Expanded Player Queue). */
    void openCurrentPlayingContext() {
        Player.Track t = Player.track;
        if (t == null) return;
        if (np != null && np.isOpen()) np.close();
        String src = Player.playingSourceUri;
        if ((src == null || src.isEmpty()) && Player.contextUri != null && !Player.contextUri.isEmpty()) {
            src = Player.contextUri;
        }
        if (src != null && src.startsWith("upl:")) {
            UnifiedPlaylist.Playlist upl = UnifiedPlaylist.get(this, src.substring(4));
            if (upl != null) { push(new Pages.UnifiedPlaylistDetailPage(this, upl.id)); return; }
        }
        if (Player.local()) {
            if (src != null && (src.startsWith("lalbum") || src.startsWith("lartist:"))) {
                openUri(src, Player.playingSourceTitle != null ? Player.playingSourceTitle : t.album);
            } else if (t.albumUri != null && !t.albumUri.isEmpty()) {
                openUri(t.albumUri, t.album);
            } else {
                Widgets.Item all = new Widgets.Item();
                all.title = getString(R.string.all_songs);
                push(new Pages.LocalListPage(this, all));
            }
            return;
        }
        if ("liked".equals(src)) {
            openLibrarySection("liked");
            return;
        }
        if (src != null && src.startsWith("spotify:")) {
            openUri(src, Player.playingSourceTitle != null ? Player.playingSourceTitle : t.album);
            return;
        }
        if (t.albumUri != null && !t.albumUri.isEmpty()) {
            openUri(t.albumUri, t.album);
            return;
        }
        openLibrarySection("playlists");
    }

    /** Opens spotify:album:… / spotify:artist:… / spotify:playlist:… / lalbum:… */
    void openUri(String uri, String name) {
        if (uri == null) return;
        if (uri.startsWith("lalbum") || uri.startsWith("lartist:")) {
            List<Player.Track> l = LocalMusic.tracksFor(uri);
            if (!l.isEmpty()) openItem(LocalMusic.group(uri, l, uri.startsWith("lalbum")));
            return;
        }
        String[] p = uri.split(":");
        if (p.length < 3) return;
        String type = p[1], id = p[2];
        Spotify.get("/" + type + "s/" + id, new Spotify.Cb() {
            @Override public void ok(JSONObject o) { openItem(Widgets.Item.of(o)); }
            @Override public void err(int c, String m) {
                try { openItem(Widgets.Item.of(new JSONObject().put("type", type).put("id", id).put("uri", uri).put("name", name))); } catch (Exception ignored) {}
            }
        });
    }

    void playList(List<Widgets.Item> items, int idx, String ctx) { playList(items, idx, ctx, null, -1); }

    /**
     * Plays {@code items} from {@code idx}. {@code ctxTitle} / {@code ctxCount}: the name and song count of the list
     * (album, artist, playlist page) for "Playing from"; null / -1 for lists without a name of their own, which then show
     * the song's album.
     */
    void playList(List<Widgets.Item> items, int idx, String ctx, String ctxTitle, int ctxCount) {
        if (items == null || items.isEmpty()) return;
        idx = Math.max(0, Math.min(idx, items.size() - 1));
        Widgets.Item tapped = items.get(idx);
        if (tapped != null && tapped.track != null) {
            List<Player.Track> l = new ArrayList<>();
            int target = 0;
            for (int i = 0; i < items.size(); i++) {
                Widgets.Item it = items.get(i);
                if (it != null && it.track != null) {
                    if (i == idx) target = l.size();
                    l.add(it.track);
                }
            }
            // (the list's own name only: not the tapped song's album paired with this list's length)
            LocalMusic.play(l, target, ctx, ctxTitle);
            if (ctxTitle != null && ctxCount >= 0) Player.playingSourceCount = ctxCount;
            return;
        }
        Widgets.Item cur = items.get(idx);
        Player.setSource(ctx, ctxTitle, ctxCount);
        int from = Math.max(0, idx - 15), to = Math.min(items.size(), idx + 50);
        List<String> uris = new ArrayList<>();
        List<Player.Track> trackSnap = new ArrayList<>();
        int targetPos = -1;
        for (int i = from; i < to; i++) {
            Widgets.Item it = items.get(i);
            String u = it == null ? null : it.uri;
            // Only send valid Spotify playable URIs: a single local/null URI makes PUT /me/player/play fail with 400!
            if (u == null || !(u.startsWith("spotify:track:") || u.startsWith("spotify:episode:"))) continue;
            if (i == idx) targetPos = uris.size();
            uris.add(u);
            Player.Track tr = it.raw != null ? Player.Track.from(it.raw) : null;
            if (tr == null) {
                tr = new Player.Track();
                tr.id = it.id; tr.uri = it.uri; tr.name = it.title; tr.artist = it.subtitle; tr.art = it.image; tr.artSmall = it.image;
            }
            trackSnap.add(tr);
        }
        if (targetPos < 0) {
            String cu = cur == null ? null : cur.uri;
            if (cu != null && (cu.startsWith("spotify:track:") || cu.startsWith("spotify:episode:"))) {
                uris.clear();
                uris.add(cu);
                trackSnap.clear();
                Player.Track tr = cur.raw != null ? Player.Track.from(cur.raw) : null;
                if (tr != null) trackSnap.add(tr);
                targetPos = 0;
            }
        }
        if (uris.isEmpty()) { Player.toast(R.string.playback_failed); return; }
        Player.setActiveQueue(trackSnap);
        Player.playUris(uris, Math.max(0, targetPos), Player.Track.from(cur.raw));
    }

    void shuffleList(List<Widgets.Item> items) {
        List<Widgets.Item> l = new ArrayList<>(items);
        Collections.shuffle(l, new Random());
        Spotify.send("PUT", "/me/player/shuffle?state=true", null, null);
        Player.shuffle = true;
        playList(l, 0, null);
    }

    void trackMenu(Widgets.Item it, View anchor) {
        if (it == null || anchor == null) return;
        float[] o = Glass.abs(anchor);
        RectF a = new RectF(o[0], o[1], o[0] + anchor.getWidth(), o[1] + anchor.getHeight());
        List<GlassMenu.Entry> e = new ArrayList<>();
        boolean isLoc = "ltrack".equals(it.type) || LocalMusic.isLocal(it.track);
        e.add(new GlassMenu.Entry(getString(R.string.play), Icons.PLAY_SMALL, false, () -> {
            List<Widgets.Item> one = new ArrayList<>();
            one.add(it);
            playList(one, 0, null);
        }));
        if (isLoc) {
            Player.Track tr = it.track;
            if (tr != null) {
                e.add(new GlassMenu.Entry(getString(R.string.upl_add_track), Icons.QUEUE, false, () -> addToUnifiedPlaylistDialog(UnifiedPlaylist.Entry.fromTrack(tr))));
            }
            if (tr != null && tr.albumUri != null && !tr.albumUri.isEmpty()) {
                e.add(new GlassMenu.Entry(getString(R.string.go_album), Icons.ALBUM, false, () -> openUri(tr.albumUri, tr.album)));
            }
            if (tr != null && tr.artistUri != null && !tr.artistUri.isEmpty()) {
                e.add(new GlassMenu.Entry(getString(R.string.go_artist), Icons.ARTIST, false, () -> openUri(tr.artistUri, tr.artist)));
            }
            GlassMenu.bottomSheet(this, it.title, it.subtitle, it.image, e);
            return;
        }
        e.add(new GlassMenu.Entry(getString(R.string.add_to_queue), Icons.LIST, false, () ->
                Spotify.send("POST", "/me/player/queue?uri=" + Spotify.enc(it.uri), null, new Spotify.Cb() {
                    @Override public void ok(JSONObject o2) { Player.toast(R.string.added_to_queue); }
                    @Override public void err(int c, String m) { Player.toast(R.string.action_failed); }
                })));
        if (it.uri != null && it.uri.startsWith("spotify:track:")) {
            e.add(new GlassMenu.Entry(getString(R.string.pl_add_track), Icons.QUEUE, false, () -> addToPlaylistDialog(it.uri)));
            e.add(new GlassMenu.Entry(getString(R.string.upl_add_track), Icons.LIST, false, () -> addToUnifiedPlaylistDialog(UnifiedPlaylist.Entry.fromItem(it))));
        }
        JSONObject al = it.raw == null ? null : it.raw.optJSONObject("album");
        if (al != null && al.optString("uri", null) != null)
            e.add(new GlassMenu.Entry(getString(R.string.go_album), Icons.ALBUM, false, () -> openUri(al.optString("uri"), al.optString("name"))));
        org.json.JSONArray ar = it.raw == null ? null : it.raw.optJSONArray("artists");
        if (ar != null && ar.length() > 0)
            e.add(new GlassMenu.Entry(getString(R.string.go_artist), Icons.ARTIST, false, () -> openUri(ar.optJSONObject(0).optString("uri"), ar.optJSONObject(0).optString("name"))));
        addRadioEntry(e, it);
        e.add(new GlassMenu.Entry(getString(R.string.open_in_spotify), Icons.LINK, false, () -> Player.openInSpotify(it.uri)));
        if (LyricsCard.webUrl(it.uri) != null) e.add(new GlassMenu.Entry(getString(R.string.share), Icons.LINK, false, () -> LyricsCard.shareLink(this, it.uri, it.title, it.subtitle)));
        GlassMenu.bottomSheet(this, it.title, it.subtitle, it.image, e);
    }

    /** "Go to song radio" for a Spotify song (user 2026-12-02 pick, {@link SpotifyRadio}). */
    void addRadioEntry(List<GlassMenu.Entry> e, Widgets.Item it) {
        if (it == null || it.uri == null || !it.uri.startsWith("spotify:track:")) return;
        org.json.JSONArray ar = it.raw == null ? null : it.raw.optJSONArray("artists");
        String artist = ar != null && ar.length() > 0 && ar.optJSONObject(0) != null ? ar.optJSONObject(0).optString("name") : it.subtitle;
        e.add(new GlassMenu.Entry(getString(R.string.radio_song), Icons.INFINITY, false, () -> SpotifyRadio.start(this, it.uri, it.title, artist)));
    }

    /** Builds the clickable cover-image picker row shared by createPlaylistDialog & editPlaylistDialog. */
    private android.widget.LinearLayout playlistCoverRow(String existingUrl, Uri[] pickedOut) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(4), 0, Ui.dp(12));

        android.widget.FrameLayout thumbBox = new android.widget.FrameLayout(this);
        thumbBox.setBackground(Ui.round(Ui.chip(), 14));
        thumbBox.setClipToOutline(true);
        Img.ArtView artPrev = new Img.ArtView(this, 14);
        artPrev.placeholderIcon = Icons.ALBUM;
        if (existingUrl != null && !existingUrl.isEmpty()) artPrev.setUrl(existingUrl);
        android.widget.ImageView localPrev = new android.widget.ImageView(this);
        localPrev.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        localPrev.setVisibility(View.GONE);
        thumbBox.addView(artPrev, new FrameLayout.LayoutParams(Ui.dp(68), Ui.dp(68)));
        thumbBox.addView(localPrev, new FrameLayout.LayoutParams(Ui.dp(68), Ui.dp(68)));
        row.addView(thumbBox, new android.widget.LinearLayout.LayoutParams(Ui.dp(68), Ui.dp(68)));

        android.widget.LinearLayout col = new android.widget.LinearLayout(this);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(14), 0, 0, 0);
        android.widget.TextView btn = Ui.text(this, getString(existingUrl != null && !existingUrl.isEmpty()
                ? R.string.pl_cover_change : R.string.pl_cover_pick), 14, Ui.semibold, Ui.ACCENT);
        btn.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
        btn.setBackground(Ui.round(Ui.alpha(Ui.ACCENT, 0.12f), 100));
        col.addView(btn, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        android.widget.TextView sub = Ui.text(this, getString(R.string.pl_cover_hint), 12, Ui.regular, Ui.text2());
        sub.setSingleLine(false);
        android.widget.LinearLayout.LayoutParams sl = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Ui.dp(5);
        col.addView(sub, sl);
        row.addView(col, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View.OnClickListener pickClick = v -> pickPlaylistCover(uri -> {
            pickedOut[0] = uri;
            localPrev.setImageURI(uri);
            localPrev.setVisibility(View.VISIBLE);
            sub.setText(getString(R.string.pl_cover_selected));
            btn.setText(getString(R.string.pl_cover_change));
        });
        thumbBox.setOnClickListener(pickClick);
        btn.setOnClickListener(pickClick);
        return row;
    }

    /** Creates a new Spotify playlist (with optional custom cover image upload), then calls {@code onCreated}. */
    void createPlaylistDialog(Runnable onCreated) {
        if (!Spotify.loggedIn()) { Player.toast(R.string.login_needed); return; }
        final Uri[] pickedCover = {null};
        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        form.setPadding(Ui.dp(22), Ui.dp(12), Ui.dp(22), Ui.dp(4));
        form.addView(playlistCoverRow(null, pickedCover), Widgets.MW);
        android.widget.EditText nameIn = new android.widget.EditText(this);
        nameIn.setHint(R.string.pl_name_hint);
        nameIn.setSingleLine(true);
        form.addView(nameIn, Widgets.MW);
        android.widget.EditText descIn = new android.widget.EditText(this);
        descIn.setHint(R.string.pl_desc_hint);
        form.addView(descIn, Widgets.MW);
        android.widget.CheckBox pub = new android.widget.CheckBox(this);
        pub.setText(R.string.pl_public);
        pub.setChecked(false);
        form.addView(pub, Widgets.MW);
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.pl_create)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.create, (d, w) -> {
                    String name = nameIn.getText().toString().trim();
                    if (name.isEmpty()) return;
                    String desc = descIn.getText().toString().trim();
                    Spotify.createPlaylist(name, desc, pub.isChecked(), new Spotify.Cb() {
                        @Override public void ok(JSONObject o) {
                            String newId = o == null ? "" : o.optString("id", "");
                            if (pickedCover[0] != null && !newId.isEmpty()) {
                                Spotify.uploadPlaylistImage(MainActivity.this, newId, pickedCover[0], new Spotify.Cb() {
                                    @Override public void ok(JSONObject r) {
                                        Player.toast(R.string.pl_created);
                                        if (onCreated != null) onCreated.run();
                                    }
                                    @Override public void err(int c, String m) {
                                        Player.toast(c == 401 || c == 403 ? R.string.pl_cover_relogin : R.string.pl_cover_failed);
                                        if (onCreated != null) onCreated.run();
                                    }
                                });
                            } else {
                                Player.toast(R.string.pl_created);
                                if (onCreated != null) onCreated.run();
                            }
                        }
                        @Override public void err(int c, String m) {
                            Player.toast(c == 403 ? R.string.pl_relogin_scope : R.string.action_failed);
                        }
                    });
                }).show();
    }

    /** Edits an existing Spotify playlist's name, description, and optional custom cover image. */
    void editPlaylistDialog(String playlistId, String curName, String curDesc, String curImage, java.util.function.BiConsumer<String, String> onUpdated) {
        if (!Spotify.loggedIn()) { Player.toast(R.string.login_needed); return; }
        final Uri[] pickedCover = {null};
        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        form.setPadding(Ui.dp(22), Ui.dp(12), Ui.dp(22), Ui.dp(4));
        form.addView(playlistCoverRow(curImage, pickedCover), Widgets.MW);
        android.widget.EditText nameIn = new android.widget.EditText(this);
        nameIn.setHint(R.string.pl_name_hint);
        nameIn.setSingleLine(true);
        if (curName != null) nameIn.setText(curName);
        form.addView(nameIn, Widgets.MW);
        android.widget.EditText descIn = new android.widget.EditText(this);
        descIn.setHint(R.string.pl_desc_hint);
        if (curDesc != null) descIn.setText(curDesc);
        form.addView(descIn, Widgets.MW);
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.pl_edit)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String name = nameIn.getText().toString().trim();
                    if (name.isEmpty()) return;
                    String desc = descIn.getText().toString().trim();
                    Spotify.editPlaylist(playlistId, name, desc, new Spotify.Cb() {
                        @Override public void ok(JSONObject o) {
                            if (pickedCover[0] != null) {
                                Spotify.uploadPlaylistImage(MainActivity.this, playlistId, pickedCover[0], new Spotify.Cb() {
                                    @Override public void ok(JSONObject r) {
                                        Player.toast(R.string.pl_updated);
                                        if (onUpdated != null) onUpdated.accept(name, desc);
                                    }
                                    @Override public void err(int c, String m) {
                                        Player.toast(c == 401 || c == 403 ? R.string.pl_cover_relogin : R.string.pl_cover_failed);
                                        if (onUpdated != null) onUpdated.accept(name, desc);
                                    }
                                });
                            } else {
                                Player.toast(R.string.pl_updated);
                                if (onUpdated != null) onUpdated.accept(name, desc);
                            }
                        }
                        @Override public void err(int c, String m) {
                            Player.toast(c == 403 ? R.string.pl_relogin_scope : R.string.action_failed);
                        }
                    });
                }).show();
    }

    // ------------------------------------------------------------------ save the queue as a playlist (F1)
    /** The playing song and what follows it, as far as Siren knows the queue (Spotify tells the next 20 or so). */
    void currentQueue(java.util.function.Consumer<List<Player.Track>> done) {
        List<Player.Track> l = new ArrayList<>();
        if (UnifiedPlaylist.isActive()) {
            List<Player.Track> q = UnifiedPlaylist.fullQueue();
            for (int i = Math.max(0, UnifiedPlaylist.currentIndex()); i < q.size() && l.size() < 500; i++) l.add(q.get(i));
            done.accept(l);
            return;
        }
        if (Player.local()) {
            List<Player.Track> q = LocalMusic.fullQueue();
            for (int i = Math.max(0, LocalMusic.currentIndex()); i < q.size() && l.size() < 500; i++) l.add(q.get(i));
            done.accept(l);
            return;
        }
        Player.queue(new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                java.util.HashSet<String> seen = new java.util.HashSet<>();
                JSONObject cur = o == null ? null : o.optJSONObject("currently_playing");
                Player.Track ct = cur != null ? Player.Track.from(cur) : Player.track;
                if (ct != null && ct.uri != null) { l.add(ct); seen.add(ct.uri); }
                org.json.JSONArray q = o == null ? null : o.optJSONArray("queue");
                if (q != null) for (int i = 0; i < q.length(); i++) {
                    Player.Track t = Player.Track.from(q.optJSONObject(i));
                    // (Spotify repeats the context to fill the list: stop at the first song seen again)
                    if (t == null || t.uri == null || !seen.add(t.uri)) break;
                    l.add(t);
                }
                if (l.size() <= 1 && !Player.activeQueue.isEmpty()) { l.clear(); l.addAll(Player.activeQueue); }
                done.accept(l);
            }
            @Override public void err(int c, String m) {
                if (!Player.activeQueue.isEmpty()) l.addAll(Player.activeQueue); else if (Player.track != null) l.add(Player.track);
                done.accept(l);
            }
        });
    }

    /** Asks a name and saves the queue: as a Spotify playlist when it's all Spotify, else as a shared playlist. */
    void saveQueueDialog() {
        currentQueue(list -> {
            if (list.isEmpty()) { Player.toast(R.string.queue_empty); return; }
            boolean allSpotify = Spotify.loggedIn();
            for (Player.Track t : list) if (t.uri == null || !(t.uri.startsWith("spotify:track:") || t.uri.startsWith("spotify:episode:"))) allSpotify = false;
            android.widget.LinearLayout form = new android.widget.LinearLayout(this);
            form.setOrientation(android.widget.LinearLayout.VERTICAL);
            form.setPadding(Ui.dp(22), Ui.dp(12), Ui.dp(22), Ui.dp(4));
            android.widget.EditText nameIn = new android.widget.EditText(this);
            nameIn.setHint(R.string.pl_name_hint);
            nameIn.setSingleLine(true);
            String src = Player.playingSourceTitle;
            nameIn.setText(src != null && !src.isEmpty() ? src : getString(R.string.queue_save_name,
                    java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new java.util.Date())));
            form.addView(nameIn, Widgets.MW);
            android.widget.CheckBox toSpotify = new android.widget.CheckBox(this);
            toSpotify.setText(R.string.queue_save_spotify);
            toSpotify.setChecked(allSpotify);
            if (allSpotify) form.addView(toSpotify, Widgets.MW);
            new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.queue_save)
                    .setView(form)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.save, (d, w) -> {
                        String name = nameIn.getText().toString().trim();
                        if (name.isEmpty()) return;
                        if (toSpotify.isChecked() && toSpotify.getParent() != null) saveQueueToSpotify(name, list);
                        else {
                            UnifiedPlaylist.Playlist pl = UnifiedPlaylist.create(this, name, "");
                            if (pl == null) { Player.toast(R.string.action_failed); return; }
                            List<UnifiedPlaylist.Entry> es = new ArrayList<>();
                            for (Player.Track t : list) es.add(UnifiedPlaylist.Entry.fromTrack(t));
                            int n = UnifiedPlaylist.addEntries(this, pl.id, es);
                            Toast.makeText(this, getString(R.string.queue_saved, n, name), Toast.LENGTH_SHORT).show();
                        }
                    }).show();
        });
    }

    private void saveQueueToSpotify(String name, List<Player.Track> list) {
        List<String> uris = new ArrayList<>();
        for (Player.Track t : list) uris.add(t.uri);
        Spotify.createPlaylist(name, "", false, new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                String id = o == null ? "" : o.optString("id", "");
                if (id.isEmpty()) { Player.toast(R.string.action_failed); return; }
                addInBatches(id, uris, 0, name);
            }
            @Override public void err(int c, String m) {
                Player.toast(c == 401 || c == 403 ? R.string.pl_relogin_scope : R.string.action_failed);
            }
        });
    }

    /** Spotify takes 100 songs per request: one batch after another, in order. */
    private void addInBatches(String playlistId, List<String> uris, int from, String name) {
        if (from >= uris.size()) {
            Toast.makeText(this, getString(R.string.queue_saved, uris.size(), name), Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> part = new ArrayList<>(uris.subList(from, Math.min(uris.size(), from + 100)));
        Spotify.addTracksToPlaylist(playlistId, part, new Spotify.Cb() {
            @Override public void ok(JSONObject r) { addInBatches(playlistId, uris, from + 100, name); }
            @Override public void err(int c, String m) {
                Player.toast(c == 401 || c == 403 ? R.string.pl_relogin_scope : R.string.action_failed);
            }
        });
    }

    /** Shows the user's Spotify playlists to add {@code trackUri} (with a shortcut to create a new playlist). */
    void addToPlaylistDialog(String trackUri) {
        if (!Spotify.loggedIn() || trackUri == null || trackUri.isEmpty()) { Player.toast(R.string.login_needed); return; }
        Spotify.IO.execute(() -> {
            JSONObject res = null;
            try { res = Spotify.call("GET", "/me/playlists?limit=50", null); }
            catch (Exception e) {
                try { res = Spotify.callCached("/me/playlists?limit=50"); } catch (Exception ignored) {}
            }
            final JSONObject o = res;
            Spotify.MAIN.post(() -> {
                if (o == null) { Player.toast(R.string.load_failed); return; }
                org.json.JSONArray arr = o.optJSONArray("items");
                List<String> names = new ArrayList<>();
                List<String> ids = new ArrayList<>();
                names.add("+ " + getString(R.string.pl_create));
                ids.add(null);
                String myUid = Spotify.userId();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject pl = arr.optJSONObject(i);
                        if (pl == null) continue;
                        JSONObject owner = pl.optJSONObject("owner");
                        String oid = owner == null ? "" : owner.optString("id", "");
                        boolean collab = pl.optBoolean("collaborative", false);
                        if (!myUid.isEmpty() && !oid.isEmpty() && !oid.equals(myUid) && !collab) continue;
                        names.add(pl.optString("name"));
                        ids.add(pl.optString("id"));
                    }
                }
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.pl_add_track)
                        .setItems(names.toArray(new String[0]), (d, which) -> {
                            String pid = ids.get(which);
                            if (pid == null) {
                                createPlaylistDialog(() -> addToPlaylistDialog(trackUri));
                                return;
                            }
                            List<String> uris = new ArrayList<>();
                            uris.add(trackUri);
                            Spotify.addTracksToPlaylist(pid, uris, new Spotify.Cb() {
                                @Override public void ok(JSONObject r) { Player.toast(R.string.pl_added); }
                                @Override public void err(int c, String m) {
                                    Player.toast(c == 401 || c == 403 ? R.string.pl_relogin_scope : R.string.action_failed);
                                }
                            });
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            });
        });
    }

    /** Creates a cross-platform Unified Playlist (Spotify + Local). */
    void createUnifiedPlaylistDialog(java.util.function.Consumer<UnifiedPlaylist.Playlist> onCreated) {
        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        form.setPadding(Ui.dp(22), Ui.dp(12), Ui.dp(22), Ui.dp(4));
        android.widget.EditText nameIn = new android.widget.EditText(this);
        nameIn.setHint(R.string.pl_name_hint);
        nameIn.setSingleLine(true);
        form.addView(nameIn, Widgets.MW);
        android.widget.EditText descIn = new android.widget.EditText(this);
        descIn.setHint(R.string.pl_desc_hint);
        form.addView(descIn, Widgets.MW);
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.upl_create)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.create, (d, w) -> {
                    String name = nameIn.getText().toString().trim();
                    if (name.isEmpty()) return;
                    UnifiedPlaylist.Playlist pl = UnifiedPlaylist.create(this, name, descIn.getText().toString().trim());
                    if (pl != null) {
                        Player.toast(R.string.pl_created);
                        if (onCreated != null) onCreated.accept(pl);
                    }
                }).show();
    }

    void editUnifiedPlaylistDialog(UnifiedPlaylist.Playlist pl, Runnable onUpdated) {
        if (pl == null) return;
        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        form.setPadding(Ui.dp(22), Ui.dp(12), Ui.dp(22), Ui.dp(4));
        android.widget.EditText nameIn = new android.widget.EditText(this);
        nameIn.setHint(R.string.pl_name_hint);
        nameIn.setSingleLine(true);
        nameIn.setText(pl.name);
        form.addView(nameIn, Widgets.MW);
        android.widget.EditText descIn = new android.widget.EditText(this);
        descIn.setHint(R.string.pl_desc_hint);
        descIn.setText(pl.desc);
        form.addView(descIn, Widgets.MW);
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.pl_edit)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String name = nameIn.getText().toString().trim();
                    if (name.isEmpty()) return;
                    if (UnifiedPlaylist.rename(this, pl.id, name, descIn.getText().toString().trim())) {
                        Player.toast(R.string.pl_updated);
                        if (onUpdated != null) onUpdated.run();
                    }
                }).show();
    }

    /** Lets the user add any Spotify or Local track to a cross-platform Unified Playlist. */
    void addToUnifiedPlaylistDialog(UnifiedPlaylist.Entry entry) {
        if (entry == null || entry.uri == null || entry.uri.isEmpty()) { Player.toast(R.string.action_failed); return; }
        List<UnifiedPlaylist.Entry> one = new ArrayList<>();
        one.add(entry);
        addToUnifiedPlaylistDialog(one);
    }

    /**
     * Adds songs to a shared (all-source) playlist picked from a list, or a new one (user 2026-12-01, approved plan: the
     * shared playlist becomes the main list, songs go in from anywhere: a song, a whole album or playlist page).
     */
    void addToUnifiedPlaylistDialog(List<UnifiedPlaylist.Entry> entries) {
        List<UnifiedPlaylist.Entry> es = new ArrayList<>();
        if (entries != null) for (UnifiedPlaylist.Entry x : entries) if (x != null && x.uri != null && !x.uri.isEmpty()) es.add(x);
        if (es.isEmpty()) { Player.toast(R.string.action_failed); return; }
        // (user 2026-12-02, "이미 있는 플리에 추가할수 있어야해. 그거는 요청 늘어나도 어쩔수 없고": the user's own Spotify
        // playlists are listed under the app's; their list is asked of Spotify, or the saved one is used)
        if (!Spotify.loggedIn()) { showAddToPlaylist(es, null); return; }
        Spotify.IO.execute(() -> {
            JSONObject res = null;
            try { res = Spotify.callCached("/me/playlists?limit=50"); } catch (Exception ignored) {}
            final JSONObject o = res;
            Spotify.MAIN.post(() -> showAddToPlaylist(es, o));
        });
    }

    private void showAddToPlaylist(List<UnifiedPlaylist.Entry> es, JSONObject spotifyLists) {
        if (isFinishing()) return;
        List<UnifiedPlaylist.Playlist> pls = UnifiedPlaylist.list(this);
        List<String> names = new ArrayList<>();
        names.add("+ " + getString(R.string.upl_create));
        for (UnifiedPlaylist.Playlist p : pls) {
            names.add(p.name + "  (" + p.tracks.size() + ")");
        }
        // the user's own (or shared) Spotify playlists, but not the copies made of the app's playlists
        List<String> spIds = new ArrayList<>();
        org.json.JSONArray arr = spotifyLists == null ? null : spotifyLists.optJSONArray("items");
        if (arr != null) {
            String myUid = Spotify.userId();
            java.util.Set<String> linked = SpotifySync.linkedSpotifyIds(this);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject pl = arr.optJSONObject(i);
                if (pl == null) continue;
                String pid = pl.optString("id", "");
                if (pid.isEmpty() || linked.contains(pid)) continue;
                JSONObject owner = pl.optJSONObject("owner");
                String oid = owner == null ? "" : owner.optString("id", "");
                boolean collab = pl.optBoolean("collaborative", false);
                if (!myUid.isEmpty() && !oid.isEmpty() && !oid.equals(myUid) && !collab) continue;
                names.add(getString(R.string.sync_spotify_playlist, pl.optString("name")));
                spIds.add(pid);
            }
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.upl_add_track)
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        createUnifiedPlaylistDialog(created -> {
                            if (created != null && UnifiedPlaylist.addEntries(this, created.id, es) > 0) {
                                Player.toast(R.string.upl_added);
                            }
                        });
                        return;
                    }
                    if (which - 1 >= pls.size()) {
                        addToSpotifyPlaylist(spIds.get(which - 1 - pls.size()), es);
                        return;
                    }
                    UnifiedPlaylist.Playlist target = pls.get(which - 1);
                    if (UnifiedPlaylist.addEntries(this, target.id, es) > 0) {
                        Player.toast(R.string.upl_added);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Songs for a Spotify playlist: written down and sent with the next batch; files on the phone cannot go. */
    private void addToSpotifyPlaylist(String spotifyId, List<UnifiedPlaylist.Entry> es) {
        List<String> uris = new ArrayList<>();
        for (UnifiedPlaylist.Entry e : es) uris.add(e.uri);
        int n = SpotifySync.addToSpotifyPlaylist(this, spotifyId, uris);
        int skipped = es.size() - n;
        if (n == 0) { Player.toast(R.string.sync_local_only); return; }
        String msg = getString(R.string.sync_queued, n);
        if (skipped > 0) msg += " " + getString(R.string.sync_skipped_files, skipped);
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
