package com.oneuibook.prism;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen player. Opens with a container transform out of the glass mini player (the frosted card
 * grows, the artwork flies to its slot, the artwork-coloured mesh gradient fades in) and closes the same
 * way, including from an interactive swipe-down.
 */
final class NowPlaying extends FrameLayout {
    private final MainActivity main;
    private final Dock dock;

    // live geometry (root coordinates)
    private final RectF rect = new RectF(), art = new RectF(), miniR = new RectF(), miniArt = new RectF();
    /** The music bar cover's corner radius, where the open/close morph starts and ends (Dock.miniArtRadius). */
    private float miniArtR = Ui.dpf(10);
    /** Stage 3's left half where it is drawn (see {@link #art}). */
    private final RectF colRect = new RectF();
    private final RectF full = new RectF(), tmp = new RectF();
    float openP;          // 0 = collapsed into mini, 1 = fully open
    private float dragY;
    private float mode;   // 0 = artwork layout, 1 = panel (lyrics/queue) layout
    private int panel;    // 0 none, 1 lyrics, 2 queue
    private ValueAnimator openAnim, modeAnim, dragAnim;
    private final Ui.Spring artScale = new Ui.Spring(260f, 0.62f, 0.001f);

    // layout slots (full-screen coordinates)
    private final RectF artBig = new RectF(), artSmall = new RectF(), panelRect = new RectF();
    private float titleBigY, titleSmallY, ctrlY, seekY, timesY, bottomY;
    /** Phone: the … button's rise with the title to the lyrics page's header (see applyMode). */
    private float moreDy;
    /** ＋'s way up to the header beside ⋮ on the lyrics page (user 12-03 21:02). */
    private float plusDx, plusDy;

    private final Glass.Surface glass = new Glass.Surface();
    private final Paint artPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Matrix artM = new Matrix();
    private Bitmap artBmp;
    private String artUrl;
    private int[] pal = Img.palette(null), palFrom = Img.palette(null);
    private float palMix = 1f;
    private boolean lightArt;

    // children
    private final Content content;
    private final TextView title, artist, elapsed, remain, chipText;
    /** Phone strip (full-bleed): the output's name beside its icon (U1 3.3); not shown for this phone's own speaker. */
    private final TextView outName;
    private final GlassChip chip;
    private final GlassChip actionPill;
    private final AudioBadge audioBadge;
    private int hiResTier;
    private float masterBgP;
    private ValueAnimator masterBgAnim;
    private final Icons.IconView chipIcon;
    private final Icons.IconView star, more, plus, prev, play, next, lyricsBtn, shuffleBtn, repeatBtn, queueBtn;
    private final Seek seek;
    private final Icons.IconView outBtn;
    /** Tablet UI: side panel → whole window (top right of the panel). */
    private final Icons.IconView expandBtn;
    /** Full-window player (tablet UI), top left: side panel / centred / with lyrics or queue; the current one highlighted. */
    private final Icons.IconView modeSide;
    /** U1 6.5: stage 3's draggable boundary between the cover side and lyrics / queue. */
    private final SplitHandle stageSplitter;
    /** Stage 3: the cover side's share of the window (U1 6.5: 0.4, 0.5 or 0.6, remembered per window width). */
    float stageShare = 0.5f;
    /** The split's key for a near-square window on its side (the Fold). */
    static final String STAGE_LAND_KIND = "stage_land";
    /** Stage 3's card is too narrow for shuffle and repeat beside the transport (they stay in the queue screen). */
    private boolean cardTight;
    /** Least distance between the card's transport buttons' centres (prev and play clear of each other). */
    private float cardMinStep;
    /**
     * U1 7.1: stage 2 in two columns (wide landscape tablet windows): the cover in the left half, and in a column centred
     * in the right half the lyric line, title, progress bar, times, transport, like / more, volume and, at the bottom,
     * lyrics · queue with the output name. {@link #col2X} is the column's centre, the rows' tops are {@link #star2Y}…
     */
    boolean twoCol;
    private float col2X, star2Y, vol2Y, row2Y;
    /** Full-window player: small title and artist (bottom left, then in the info card beside lyrics / queue). */
    private final TextView infoTitle, infoArtist;
    /** Full window with lyrics / queue: floating card over the cover holding the song and every playback control. */
    private final GlassChip infoCard;
    /** The folded card on a phone on its side, drawn as the music bar (see FoldBar). */
    private final FoldBar foldBar;
    /** The labels over the lyrics page's small plateau (the output's name; see oneLookRows). */
    private final MiniPlate miniPlate;
    /** The preview line by Accompanist (user 12-03 21:20) and its view over {@link #nowLine}. */
    private final PlayerLineAcc accLine;
    private final View accLineView;
    /** Room under the controls' row for the output's name on the small plateau. */
    static final float MINI_PLATE_FOOT_DP = 34f;
    /** Full window: the collapsed song info at the foot (see {@link #wideStripRect}). */
    private final GlassChip wideStrip;
    private final RectF wideStripRect = new RectF(), wideStrip3 = new RectF();
    // (user 12-03, "하단바랑 지금 재생중 둘 다 높이 좀 키워야겠다", picked "+18%, 태블릿 제외": 66dp, the tablet keeps 56dp;
    // set per layout in wideSlots)
    static float WIDE_STRIP_H_DP = 66f;
    static final float WIDE_STRIP_H_TABLET_DP = 56f, WIDE_STRIP_H_TALL_DP = 66f;
    private final VolumeBar vol;
    /**
     * Portrait phone player: the cover fills the top edge to edge, the "playing from" strip ({@link #actionPill} as a
     * sheet) sits at the bottom. Also the tablet side panel, at the panel's width. Not on its side or wide.
     */
    boolean fullBleed;
    /** Bottom strip of {@link #fullBleed}: the playing context (thumbnail, "Playing from", its name and song count) and add. */
    private final Img.ArtView fromArt;
    private final TextView fromLabel, fromName, fromCount;
    private final Icons.IconView addBtn;
    /**
     * {@link #fullBleed} slots: top of the strip, and the row the page dots had (U1 4.4 took them out): the reflection
     * keeps its full strength down to there and the cover's size is measured from it, as before.
     */
    private float stripTop, dotsY0;
    /** Full-bleed phone player: the lyric line being sung, under the cover, before the lyrics page is opened. */
    private final NowLine nowLine;
    /** A sideways swipe has the cover (U1 4.4: to the next / previous song); {@link #swipeX} where it started. */
    private boolean paging;
    private float pageFrom;
    private final RectF nowLineRect = new RectF();
    /** Where the lyric line's own row starts (one or two lines tall); above it, the line may climb over the cover. */
    private float nowLineTapTop;
    /**
     * Full-bleed cover page: 0 = the cover, 1 = turned over to the playing song's album ({@link #albumBack}), between
     * = turning (a card turning about its vertical axis, 3D). What turns is the whole top: wash, band, cover and mirror,
     * down to just above the live lyric line ({@link #flipRect}, content coordinates; {@link #flipRoot} where it is drawn).
     */
    float flipK;
    private ValueAnimator flipAnim;
    private float flipTo;
    private final RectF flipRect = new RectF(), flipRoot = new RectF();
    /** The back of the cover: the album. A child of the controls, laid out once over {@link #flipRect}. */
    final AlbumBack albumBack;
    /** The region's accessibility node: "Show album" (the region is drawn, not a view). Takes no touches. */
    private final View flipTarget;
    /** The song the cover was turned over for (another song turns it back). */
    private String flipTrackId;
    /** Never shown: works out the front's turn exactly as a view's rotationY turns the back (same camera, same pivot). */
    private final View flipProbe;
    private final Matrix flipM = new Matrix();
    private final Paint bedPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint bedFadePaint = new Paint();
    private final Matrix bedM = new Matrix();
    private LinearGradient bedFade;
    private float bedFadeB = -1, bedFadeH = -1;
    private final FrameLayout panelHost;
    private final LyricsView lyrics;
    private final ScrollView queueScroll;
    private final LinearLayout queueList;
    /**
     * Full-bleed (phone, side panel): the "playing from" strip grown into the queue sheet. 0 = the strip at the bottom,
     * 1 = the sheet up under the compact player (its top at {@link #sheetTop}); between = following the finger or the
     * spring. {@link #panel} 2 still means "queue shown": here the sheet, over the page under it ({@link #pageUnder}).
     */
    float sheetK;
    private final Ui.Spring sheetSpring = new Ui.Spring(380f, 0.86f, 0.001f);
    /** Full-bleed: the page under the sheet (0 the cover, 1 the lyrics), shown again when it goes down; {@link #mode} keeps it. */
    private int pageUnder;
    /** The sheet's list holder (the queue), under its header row; it lays itself out when the list changes. */
    private final SheetBody sheetBody;
    /** U1 4.6: the sheet's other content, the song info (U1 5), and which one it shows (true: info, false: queue). */
    final SongInfoPanel songInfo;
    boolean sheetInfo = true;
    /** A finger is moving the sheet; {@link #sheetK} where it took it. */
    private boolean sheetDragging;
    private float sheetFrom;
    /** Where the touch went down, for the sheet: none, its header (or the closed strip), its list, the compact player above it. */
    private int sheetZone;
    private static final int ZONE_NONE = 0, ZONE_HEAD = 1, ZONE_LIST = 2, ZONE_ABOVE = 3, ZONE_PLATE = 4;
    /**
     * Compact player over the sheet (content coordinates): the live lyric pill's top, the title row's centre, the progress
     * line, the sheet's top; how far the strip travels up into the sheet.
     */
    private float cLineTop, cRowCy, cSeekY, sheetTop, travel;
    /** Views the sheet hid (INVISIBLE: no taps, TalkBack skips them); only these are shown again. */
    private final java.util.Set<View> sheetHidden = new java.util.HashSet<>();
    /** The transport's scale last set for the sheet (the press animation works from it). */
    private float transportScale = 1f;
    /** Some view still carries the sheet's transforms (cleared once when the layout leaves full-bleed). */
    private boolean sheetLook;

    private long lastElapsedSec = -1L, lastRemainSec = -1L;
    private String lastBadgeLabel = null;
    private int lastBadgeTier = -1;
    private boolean tickerRunning;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            tick();
            if (isOpen() || openP > 0f) {
                tickerRunning = true;
                postDelayed(this, 100);
            } else {
                tickerRunning = false;
            }
        }
    };

    private void ensureTicker() {
        if (!tickerRunning && (isOpen() || openP > 0f)) {
            tickerRunning = true;
            removeCallbacks(ticker);
            post(ticker);
        }
    }

    NowPlaying(MainActivity m, Dock dock) {
        super(m);
        main = m;
        this.dock = dock;
        setWillNotDraw(false);
        // the controls may be drawn outside the side panel's frame while it grows into the whole window and back
        setClipChildren(false);
        setVisibility(GONE);
        glass.blurDp = 16;
        glass.padDp = 10;
        glass.moving = true;
        glass.shadowAlpha = 0.18f;
        shadow.setColor(0x01000000);

        content = new Content(m);
        addView(content, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));


        title = Ui.text(m, "", 21, Ui.bold, 0xFFFFFFFF);
        artist = Ui.text(m, "", 19, Ui.regular, 0xB3FFFFFF);
        content.addView(title);
        content.addView(artist);
        // (user 12-03, plateau spacing mockup v2: a long title scrolling by fades out at the edges, no hard cut)
        for (TextView tv : new TextView[]{title, artist}) { tv.setHorizontalFadingEdgeEnabled(true); tv.setFadingEdgeLength(Ui.dp(16)); }
        artist.setOnClickListener(v -> goArtist());

        star = icon(Icons.HEART, 25, 0xFFFFFFFF, v -> Player.toggleLike());
        more = icon(Icons.MORE_V, 24, 0xFFFFFFFF, v -> moreMenu(v));
        // (user 2026-12-02, "추가 버튼은 더보기에서 독립해서", the layout then agreed: add at the transport row's left
        // end, like at its right end, more at the card's top right beside the title)
        // (user 2026-12-02, Spotify's layout, "+누르면 좋아요 하고 팝업으로 플리 추가 나오게 합쳐버려서 삼점 위치에": like
        // and add are one button where ⋮ was; ⋮ goes to the top of the player, shuffle and repeat to the transport's ends)
        plus = icon(Icons.PLUS, 24, 0xFFFFFFFF, v -> plusTap(v));
        plus.setContentDescription(m.getString(R.string.pl_add_track));

        seek = new Seek(m);
        seek.np = this;
        content.addView(seek);
        elapsed = Ui.text(m, "0:00", 12, Ui.medium, 0x99FFFFFF);
        remain = Ui.text(m, "-0:00", 12, Ui.medium, 0x99FFFFFF);
        remain.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        // tabular digits, so the times keep one width as they count (as the music bar's time does)
        elapsed.setFontFeatureSettings("tnum");
        remain.setFontFeatureSettings("tnum");
        content.addView(elapsed);
        content.addView(remain);
        chip = new GlassChip(m);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(Ui.dp(12), Ui.dp(5), Ui.dp(13), Ui.dp(5));
        chipIcon = new Icons.IconView(m, Icons.DEVICE, 13, chipFg());
        chip.addView(chipIcon, new LinearLayout.LayoutParams(Ui.dp(15), Ui.dp(15)));
        chipText = Ui.text(m, "Spotify", 12.5f, Ui.semibold, chipFg());
        LinearLayout.LayoutParams ctl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctl.leftMargin = Ui.dp(5);
        chip.addView(chipText, ctl);
        chip.setOnClickListener(v -> deviceMenu(v));
        content.addView(chip);
        audioBadge = new AudioBadge(m);
        audioBadge.np = this;
        audioBadge.setOnClickListener(v -> audioInfoSheet(v));
        audioBadge.setVisibility(GONE);
        content.addView(audioBadge);

        prev = icon(Icons.PREV, 40, 0xFFFFFFFF, v -> skipByButton(-1));
        play = icon(Icons.PAUSE, 46, 0xFFFFFFFF, v -> Player.toggle());
        next = icon(Icons.NEXT, 40, 0xFFFFFFFF, v -> skipByButton(1));
        actionPill = new GlassChip(m);
        actionPill.isActionPill = true;
        actionPill.setClickable(false);
        actionPill.setFocusable(false);
        content.addView(actionPill);
        lyricsBtn = icon(Icons.LYRICS, 23, 0xCCFFFFFF, v -> {
            actionPill.pulseAt(v);
            popButton(v);
            if (pickPane(1)) return;
            setPanel(panel == 1 ? 0 : 1);
        });
        shuffleBtn = icon(Icons.SHUFFLE, 23, 0xCCFFFFFF, v -> {
            popButton(v);
            Player.toggleShuffle();
        });
        repeatBtn = icon(Icons.REPEAT, 23, 0xCCFFFFFF, v -> {
            popButton(v);
            Player.cycleRepeat();
            Player.toast("track".equals(Player.repeat) ? R.string.repeat_one : ("context".equals(Player.repeat) ? R.string.repeat_all : R.string.repeat_off));
        });
        queueBtn = icon(Icons.LIST, 23, 0xCCFFFFFF, v -> {
            actionPill.pulseAt(v);
            popButton(v);
            if (fullBleed) { queueButton(); return; }
            if (pickPane(2)) return;
            setPanel(panel == 2 ? 0 : 2);
        });
        queueBtn.setContentDescription(m.getString(R.string.np_queue));
        // (pressed from the scale they have now: small in the compact player over the queue sheet)
        for (View v : new View[]{prev, play, next}) pressTransport(v);
        for (View v : new View[]{lyricsBtn, shuffleBtn, repeatBtn, queueBtn}) Ui.press(v, Ui.PRESS_ICON);
        // phone strip (full-bleed layout): the output device, beside lyrics
        outBtn = icon(Icons.OUTPUT, 24, 0xE6FFFFFF, v -> deviceMenu(fullBleed || wide ? v : chip));
        outBtn.setContentDescription(m.getString(R.string.devices));
        outBtn.setVisibility(GONE);
        outName = Ui.text(m, "", 13, Ui.semibold, 0xE6FFFFFF);
        outName.setSingleLine(true);
        outName.setEllipsize(TextUtils.TruncateAt.END);
        outName.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        outName.setOnClickListener(v -> deviceMenu(outBtn));
        // (TalkBack: the icon says "devices"; the name is read with it, not as a second button)
        outName.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        outName.setVisibility(GONE);
        content.addView(outName);
        expandBtn = icon(Icons.EXPAND, 20, 0xE6FFFFFF, v -> expand());
        expandBtn.setVisibility(GONE);
        modeSide = icon(Icons.COLLAPSE, 20, 0xE6FFFFFF, v -> collapse());
        // (U1 6.4: of the three layout buttons only "back to the split" stays, at the top right where "expand" is)
        for (View v : new View[]{expandBtn, modeSide}) Ui.press(v, Ui.PRESS_ICON);
        modeSide.setVisibility(GONE);
        infoTitle = Ui.text(m, "", 16, Ui.bold, 0xFFFFFFFF);
        infoArtist = Ui.text(m, "", 14, Ui.regular, 0xB3FFFFFF);
        for (TextView tv : new TextView[]{infoTitle, infoArtist}) {
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setVisibility(GONE);
            content.addView(tv);
        }
        infoArtist.setOnClickListener(v -> goArtist());
        // (user 2026-12-01, "곡 정보카드 글이 안뵌다": white type over a light cover's reflection: a soft dark shadow under
        // the song's lines and times keeps them readable however light the glass under them gets)
        for (TextView tv : new TextView[]{infoTitle, infoArtist, title, artist, elapsed, remain}) {
            tv.setShadowLayer(Ui.dpf(5), 0f, Ui.dpf(1), 0x8C000000);   // (see applyInk)
        }
        infoCard = new GlassChip(m);
        infoCard.card = true;
        infoCard.setClickable(true);   // taps on the card do not reach the cover under it
        // (a folded card opens on a tap: user 2026-12-01)
        infoCard.setOnClickListener(v -> { if (wide && foldAmt > 0.5f) { foldOpened = true; foldWant = false; animateFold(0f); armRefold(); } });
        // (U1 6.5: the stage 3 card always holds every control; it is only their background)
        infoCard.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        infoCard.setVisibility(GONE);
        content.addView(infoCard, 0);  // behind the controls it holds
        miniPlate = new MiniPlate(m);
        miniPlate.setVisibility(GONE);
        content.addView(miniPlate, content.indexOfChild(infoCard) + 1);   // (over the plateau: its output label takes a tap)
        foldBar = new FoldBar(m);
        foldBar.setVisibility(GONE);
        // (user 2026-12-01, "곡 정보 축소된 패널 전체화면에서 보이기", picked "맨 아래, 스플릿과 같게": the full window
        // has the side panel's strip at its foot too: the cover, "Playing from" and where; a tap opens the song info pane)
        wideStrip = new GlassChip(m);
        wideStrip.card = true;
        wideStrip.capsule = true;
        wideStrip.setClickable(true);
        wideStrip.setContentDescription(m.getString(R.string.np_song_info));
        // (user 2026-12-01, "재생띠 터치했을땐 재생중만 나오게. 곡 정보는 스크롤 업 했을때만": a tap shows what plays now (the
        // queue), only a swipe up brings the song info)
        wideStrip.setOnClickListener(v -> queueText());
        wideStrip.setVisibility(GONE);
        content.addView(wideStrip, 0);
        vol = new VolumeBar(m);
        content.addView(vol);
        // bottom strip of the phone player: where it plays from (tap / swipe up: the queue), add, lyrics, output
        fromArt = new Img.ArtView(m, 6);
        fromArt.holdWhileLoading = true;
        fromArt.setContentDescription(m.getString(R.string.np_song_info));
        content.addView(fromArt);
        fromLabel = Ui.text(m, m.getString(R.string.np_playing_from), 12, Ui.regular, 0x99FFFFFF);
        fromName = Ui.text(m, "", 16, Ui.semibold, 0xFFFFFFFF);
        fromCount = Ui.text(m, "", 14, Ui.regular, 0x99FFFFFF);
        for (TextView tv : new TextView[]{fromLabel, fromName, fromCount}) {
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            content.addView(tv);
        }
        // (a tap raises the queue sheet out of the strip, and lowers it onto the page it was raised over)
        // (user 2026-12-01: the text opens what plays now, the queue; the thumbnail and the strip the song info)
        fromArt.setOnClickListener(x -> { if (wide) queueText(); else toggleSheet(); });
        fromArt.setVisibility(GONE);
        for (View v : new View[]{fromLabel, fromName, fromCount}) {
            v.setOnClickListener(x -> queueText());
            v.setVisibility(GONE);
        }
        // (user 2026-12-01 11:30, "출력 기기이름 안잘리고 플레이리스트 이름도 안잘릴 방법", picked 12-02: the phone strip's top line
        // names the output in place of "Playing from"; a tap on it opens the device menu, as the icon does)
        fromLabel.setOnClickListener(x -> { if (stripNamesOutput()) deviceMenu(outBtn); else queueText(); });
        // (and a line too long for the strip scrolls slowly instead of being cut: setStripMarquee)
        for (TextView tv : new TextView[]{fromLabel, fromName}) tv.setMarqueeRepeatLimit(-1);
        // the strip is the sheet's handle: a tap or a drag raises / lowers it; TalkBack: expand / collapse
        actionPill.setOnClickListener(v -> toggleSheet());
        actionPill.setContentDescription(m.getString(R.string.np_info_handle));
        actionPill.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(panel == 2 ? android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE
                        : android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND);
            }

            @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_EXPAND && fullBleed && panel != 2) { sheetInfo = true; setPanel(2); return true; }
                if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_COLLAPSE && fullBleed && panel == 2) { setPanel(pageUnder); return true; }
                return super.performAccessibilityAction(host, action, args);
            }
        });
        nowLine = new NowLine(m);
        // (user 2026-12-01, "가사 없어도 가사 나올부분 누르면 가사모드로 넘어가게": a tap where the line would be opens the
        // lyrics page even with no line shown; it says when there are none)
        // (the lyrics expand spec: a tap while the lyrics unfold or fold is ignored, and so is one on lyrics already open)
        nowLine.setOnClickListener(v -> {
            if (lyricsChanging() || panel == 1) return;
            setPanel(1); lineEntry = nowLine.hasContent(); applyMode();
        });
        content.addView(nowLine);
        // (user 12-03 21:20: the preview line drawn by Accompanist, over the preview's place, see NowLine.syncAccLine)
        accLine = new PlayerLineAcc(() -> nowLine.effectivePos(Player.position()));
        accLineView = accLine.view(m);
        accLineView.setVisibility(GONE);
        accLineView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        content.addView(accLineView, content.indexOfChild(nowLine));   // (under the line view: its taps stay the line's)
        addBtn = icon(Icons.PLUS, 24, 0xE6FFFFFF, v -> addMenu(v));
        addBtn.setContentDescription(m.getString(R.string.pl_add_track));
        addBtn.setVisibility(GONE);
        Ui.press(addBtn, Ui.PRESS_ICON);
        Ui.press(outBtn, Ui.PRESS_ICON);

        panelHost = new FrameLayout(m) {
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                // (full-bleed: the pane reaches down to the screen's bottom for the lyrics' full-screen mode; below the
                // lyrics shown now, the controls under it take the touch)
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && paneTouchBottom >= 0f && e.getY() > paneTouchBottom) return false;
                // (and above them: the title row over the pane's top while the controls are shown)
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && paneTouchBottom >= 0f && e.getY() < paneTouchTop) return false;
                // (the queue sheet is up or coming: the page under it takes no touches, the compact player above it does)
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && fullBleed && (sheetK > 0.001f || sheetDragging)) return false;
                return super.dispatchTouchEvent(e);
            }
        };
        panelHost.setAlpha(0f);
        panelHost.setVisibility(INVISIBLE);
        content.addView(panelHost);
        // (the tablet's second pane, right of the first: see pickPane)
        pane2Host = new FrameLayout(m);
        pane2Host.setVisibility(INVISIBLE);
        content.addView(pane2Host);
        // the cover's back (under every control: the side panel's expand button stays on top of it)
        flipTarget = new View(m);
        flipTarget.setContentDescription(m.getString(R.string.np_show_album));
        flipTarget.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        flipTarget.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClickable(true);
                info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, host.getContext().getString(R.string.np_show_album)));
            }

            @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) { toggleFlip(); return true; }
                return super.performAccessibilityAction(host, action, args);
            }
        });
        flipTarget.setVisibility(GONE);
        content.addView(flipTarget, 0);
        flipProbe = new View(m);
        albumBack = new AlbumBack(m, this);
        albumBack.setVisibility(GONE);
        content.addView(albumBack, 1);
        lyrics = new LyricsView(m);
        panelHost.addView(lyrics, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        queueScroll = new ScrollView(m);
        queueScroll.setVerticalScrollBarEnabled(false);
        queueScroll.setVerticalFadingEdgeEnabled(true);
        queueScroll.setFadingEdgeLength(Ui.dp(24));
        queueList = new LinearLayout(m);
        queueList.setOrientation(LinearLayout.VERTICAL);
        queueScroll.addView(queueList);
        queueScroll.setVisibility(GONE);
        panelHost.addView(queueScroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // the queue sheet (full-bleed): the list under the strip's row, which becomes the sheet's header. The sheet (the
        // strip's surface, the list and the row) is drawn over everything else of the player, the page under it included.
        sheetBody = new SheetBody(m);
        sheetBody.setVisibility(GONE);
        content.addView(sheetBody);
        songInfo = new SongInfoPanel(m, this::leaveForPage);
        songInfo.setVisibility(GONE);
        sheetBody.addView(songInfo, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        for (View v : new View[]{actionPill, sheetBody, fromArt, fromLabel, fromName, fromCount, addBtn, lyricsBtn, queueBtn, outBtn, outName}) v.bringToFront();
        // (U1 6.5: the boundary between the cover side and lyrics / queue in stage 3, dragged to 40, 50 or 60%)
        SplitRatio.app = m.getApplicationContext();
        stageSplitter = new SplitHandle(m, new SplitHandle.Owner() {
            @Override public float clampX(float x) {
                float W = content.getWidth();
                return Ui.clamp(x, W * SplitRatio.STOPS[0], W * SplitRatio.STOPS[SplitRatio.STOPS.length - 1]);
            }

            @Override public void settle(float x) {
                float W = Math.max(1f, content.getWidth());
                float share = SplitRatio.nearest(SplitRatio.STOPS, x / W);
                SplitRatio.put(landStage ? STAGE_LAND_KIND : "stage", W / Ui.density, share);
                content.requestLayout();
                invalidate();
            }

            @Override public void dragChanged(boolean on) {}

            @Override public float snapTarget(float x, float vx) {
                float W = Math.max(1f, content.getWidth());
                float[] xs = new float[SplitRatio.STOPS.length];
                for (int i = 0; i < xs.length; i++) xs[i] = W * SplitRatio.STOPS[i];
                return SplitHandle.pick(xs, x, vx);
            }
        });
        stageSplitter.setVisibility(GONE);
        content.addView(stageSplitter);
        sheetSpring.onUpdate = () -> { sheetK = sheetSpring.value; applyMode(); };
        sheetSpring.onEnd = this::sheetSettled;

        artScale.value = artScale.target = 1f;
        artScale.onUpdate = this::invalidate;

        reflPref = REFLECTION_PREF;
        readReflSizes();
        // settings changes clear the lyrics cache: reload the live line and an open lyrics pane right away
        Lyrics.onCleared = () -> {
            if (!isAttachedToWindow()) return;
            reloadNowLine();
            if (panel == 1) loadLyrics();
        };
        LyricsVideoOcr.setOnProgress(() -> { if (isAttachedToWindow() && lyrics != null) lyrics.invalidate(); });

        Player.listeners.add(playerL);
        Player.trackListeners.add(trackL);
    }

    /**
     * The playing song was looked up and has no lyrics (U1 3.4): the ways into the lyrics close (the "…" entry, the
     * wide lyrics button, a cover tap opens the queue instead). An open lyrics page stays, saying there are none.
     */
    boolean lyricsMissing() {
        Player.Track t = Player.track;
        return t != null && t.id != null && t.id.equals(nowLine.answeredId) && nowLine.res == null
                && Settings.pref(getContext(), "lyrics", true);
    }

    /** What a cover tap opens: the lyrics, or the queue when they are off or the song has none. */
    private int lyricsOrQueue() {
        return Settings.pref(getContext(), "lyrics", true) && !lyricsMissing() ? 1 : 2;
    }

    /** The wide lyrics button: dimmed and inert for a song with no lyrics (still a way back while its page is open). */
    private void syncLyricsDoor() {
        boolean shut = !fullBleed && lyricsMissing() && panel != 1;
        lyricsBtn.setEnabled(!shut);
        lyricsBtn.setImportantForAccessibility(shut ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if (fullBleed) {
            // (the strip's lyrics button fades with the chrome there: only undo a wide window's dimming)
            if (lyricsBtn.getAlpha() == 0.35f) lyricsBtn.setAlpha(1f);
            return;
        }
        float a = shut ? 0.35f : 1f;
        if (lyricsBtn.getAlpha() != a) lyricsBtn.setAlpha(a);
    }

    /** Looks up the lyrics of the playing song (again) for the current line on the cover page. */
    private void reloadNowLine() {
        Player.Track t = Player.track;
        if (t == null || !Settings.pref(getContext(), "lyrics", true)) { nowLine.set(null); return; }
        // another song: drop the old one's lyrics now, not when the new lookup answers (it may take a while), so the old
        // lines are never read by the new song's clock
        if (!java.util.Objects.equals(t.id, nowLine.forId)) nowLine.set(null);
        syncLyricsDoor();
        // (fetch shares the cache and the running lookups with prefetch: no extra request)
        Lyrics.fetch(t, r -> {
            Player.Track now = Player.track;
            if (now == null || !java.util.Objects.equals(t.id, now.id)) return;
            nowLine.set(Lyrics.forDisplay(getContext(), t.id, r));
            nowLine.answered(t.id);
            syncLyricsDoor();
        });
    }

    // ---------------------------------------------------------------- cover reflection (setting "reflection")
    /**
     * Smallest artwork (shorter side, px) Automatic mirrors. In source pixels, not against the screen: the reflection is
     * blurred down from a 32px copy, so a 480px or 640px cover looks the same mirrored at 1080px and 1440px wide.
     */
    static final int REFLECT_MIN_PX = 300;
    /**
     * Always "always" (user 2026-12-01, "반사를 왜꺼 반사 기본으로 만들어": the Automatic / Always / Never choice is gone and
     * the mirrors are always on; a stored choice is not read).
     */
    String reflPref;
    static final String REFLECTION_PREF = "always";
    /** Battery saver is on (followed with {@link #powerRx}, never polled per frame). */
    boolean powerSave;
    /** Reflection shown: 0..1, faded in and out. */
    float reflA;
    private ValueAnimator reflAnim;
    /** The cover on screen is the full-size artwork, not the thumbnail shown until it has loaded. */
    private boolean artIsFull;

    /**
     * Whether the cover is mirrored under itself. Automatic: only for the full-size artwork (battery saver too), and only
     * when the picture has at least {@link #REFLECT_MIN_PX} on its shorter side (a tiny picture looks poor even blurred).
     */
    static boolean reflectionOn(String pref, boolean powerSave, int artMinPx, boolean fullArt) {
        if ("never".equals(pref)) return false;
        if ("always".equals(pref)) return true;
        // (user 2026-12-01, "절전모드 미러는 일부로 끄는건가? 이상하네": battery saver keeps it; the mirrors are built once per
        // cover off the UI thread and kept on disk, so drawing them costs a bitmap draw a frame)
        return fullArt && artMinPx >= REFLECT_MIN_PX;
    }

    /** Follows the reflection's setting again (always on: {@link #REFLECTION_PREF}). */
    void reflectionChanged() {
        reflPref = REFLECTION_PREF;
        updateReflection();
    }

    private void readPowerSave() {
        PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        powerSave = pm != null && pm.isPowerSaveMode();
    }

    /**
     * Fades the reflection in or out for the current setting, battery saver, cover and layout: the phone / side panel
     * cover, and stage 3's (the full window with lyrics or the queue beside the cover).
     */
    void updateReflection() {
        Bitmap b = artBmp;
        boolean want = (fullBleed || (wide && (panel != 0 || landStage))) && b != null
                && reflectionOn(reflPref, powerSave, Math.min(b.getWidth(), b.getHeight()), artIsFull);
        float to = want ? 1f : 0f;
        if (reflAnim != null && reflAnim.isRunning()) {
            if (reflTarget == to) return;
            reflAnim.cancel();
        }
        reflTarget = to;
        if (reflA == to) return;
        if (getVisibility() == VISIBLE && isAttachedToWindow()) {
            reflAnim = Ui.animate(reflA, to, want ? 300 : 200, Ui.STANDARD, a -> { reflA = (float) a.getAnimatedValue(); invalidate(); });
        } else {
            reflA = to;
        }
        invalidate();
    }
    private float reflTarget = -1f;

    /** Blurred, mirrored, fading copy of the cover's bottom, built once per cover and cover shape ({@link #reflect}). */
    Bitmap reflBmp;
    /** The previous song's reflection, cross-faded out with the cover ({@link #swap}). */
    private Bitmap prevRefl;
    private Bitmap reflFor;
    private int reflKey;
    /**
     * The song each mirror and wash was built for (mirror directive 2026-12-01: cover, mirror and background are always
     * the same song's; a layer built for another song than a cover on screen is not drawn, {@link #coverShare}).
     */
    private String reflSong, prevReflSong, washSong, prevWashSong, stageMirSong, prevStageMirSong;
    /** The cover's last rows, sharp, flipped and fading out: drawn right under the cover over the mirror (no hard line). */
    private Bitmap seamBmp, prevSeamBmp;
    /** Height of {@link #seamBmp} as a share of the cover's height. */
    private float seamShare, prevSeamShare;
    /** Reflections built so far (tests: never per frame). */
    int reflBuilds;
    // (no DITHER_FLAG: the strips are dithered once when built (Blur.dither); dithering their draw again laid a second
    // pattern over the first where the mirror melts into the backdrop, a 1-2 level checker the smoothness test reads)
    private final Paint reflPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final android.graphics.Rect reflSrc = new android.graphics.Rect();
    private final RectF reflDst = new RectF();
    /** Readability scrim of the full-bleed phone player, rebuilt only when the cover's bottom or the height changes. */
    private LinearGradient bottomScrim;
    private float bottomScrimKey = -1, bottomScrimH = -1;
    private final Paint scrimPaint = new Paint();

    // ---- mirror and wash builds: off the UI thread (round 2 review: 25-90 ms in a draw stalled the animations) ----
    /**
     * Where the mirrors and washes are built: one at a time, below the UI's priority. Each kind keeps drawing what it has
     * (the old song's, or the old size's, stretched to the new slots) until its new one is ready, then that is put in
     * place on the UI thread and drawn. A song change waits for them before it cross-fades (at most {@link #SWAP_WAIT_MS}).
     */
    private static final java.util.concurrent.ExecutorService BLUR = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "siren-blur");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    /** Build at once, on the calling thread (the unit tests, which look at a frame right after asking for it). */
    static boolean inlineBuilds = Boolean.getBoolean("siren.inlineBlur");
    private static final int BUILD_REFL = 0, BUILD_WASH = 1, BUILD_STAGE = 2;
    /** Per kind: the cover and slots of the build on its way (null: none). */
    private final Bitmap[] pendingFor = new Bitmap[3];
    private final int[] pendingKey = new int[3];
    /** The thread the last build ran on (tests). */
    String lastBuildThread;
    /** The longest a song change waits for its mirrors before it cross-fades anyway. */
    static final long SWAP_WAIT_MS = 450;
    /** ... and while they are still being built, at most this long (they are made ahead for the songs either side). */
    static final long SWAP_WAIT_MAX_MS = 900;
    /**
     * The longest a song change waits while the new cover's extension is being made (user 12-03, "곡 넘길때 미러 전체가
     * 아니라 순차로 바뀜": cover and background changed first, the extension under the cover seconds later); one that
     * comes later still fades in ({@link #FILL_IN_MS}) instead of popping in.
     */
    static final long FILL_WAIT_MS = 600;
    /**
     * A cover whose extension came only after its song change (the model was making it): not shown for this showing of
     * the song, so nothing changes under the cover mid-song; the mirror stays (user 12-03 20:25, recordings: the song
     * change waited 2.5 s for the model while the title had changed already).
     */
    private Bitmap fillLateFor;
    /** The song whose title and artist wait for its cover ({@link #showTrackText}); null: none waiting. */
    private String textHeldFor;
    /** The longest the title waits for its cover (a cover still coming over the network). */
    static final long TEXT_WAIT_MS = 1500;
    private final Runnable textLate = this::showTrackText;

    /**
     * The song's title and artist on the plateau (user 12-03 20:25, "미러! 로딩! 꼬라지": the title changed at once and the
     * cover up to 2.5 s later, the new title over the old cover): they change with the cover, in {@link #swapNow}, or
     * after {@link #TEXT_WAIT_MS} at the latest.
     */
    private void showTrackText() {
        removeCallbacks(textLate);
        textHeldFor = null;
        Player.Track t = Player.track;
        if (t == null) return;
        crossfade(title, t.name);
        crossfade(artist, t.artist);
    }
    /** The cover whose colours wait for its held song change ({@link #swapNow}). */
    private Bitmap palFor;
    static final long FILL_IN_MS = 320;
    /** When the held song change began (uptime), for {@link #FILL_WAIT_MS}. */
    private long swapHeldAt;
    /** The fill that came after its song change, fading in from this time (uptime; 0: none). */
    private Bitmap fillInFor;
    private long fillInAt;

    /**
     * Builds kind {@code kind} for {@code src} and slots {@code key} with {@code job}, then {@code apply} puts it in place
     * (on the UI thread). Asked again for the same cover and slots while it is on its way: nothing more.
     */
    private void build(int kind, Bitmap src, int key, java.util.function.Supplier<Object> job, java.util.function.Consumer<Object> apply) {
        if (inlineBuilds) {
            lastBuildThread = Thread.currentThread().getName();
            apply.accept(job.get());
            return;
        }
        if (pendingFor[kind] == src && pendingKey[kind] == key) return;
        pendingFor[kind] = src;
        pendingKey[kind] = key;
        BLUR.execute(() -> {
            Object r;
            try { r = job.get(); } catch (Throwable t) { r = null; }
            String th = Thread.currentThread().getName();
            Object res = r;
            post(() -> {
                // (a newer cover or other slots asked meanwhile: that build will put its own in place)
                if (pendingFor[kind] != src || pendingKey[kind] != key) return;
                pendingFor[kind] = null;
                if (res == null) return;
                lastBuildThread = th;
                apply.accept(res);
                invalidate();
                swapWhenReady();
            });
        });
    }

    /** A new song's cover waits for its mirrors and washes ({@link #setArt}); {@link #swapNow} after at most this long. */
    private boolean swapHeld;
    private final Runnable swapTimeout = () -> {
        // (the extension is still being made: wait for it a while longer, so it changes with the cover)
        long left = swapHeldAt + FILL_WAIT_MS - android.os.SystemClock.uptimeMillis();
        Bitmap b = artBmp;
        if (swapHeld && left > 16 && b != null && coverFill(b, true) == null && CoverFill.reading(b)) {
            postDelayed(this.swapTimeout, Math.min(left, 100));
            return;
        }
        // (user 12-03 19:16, "미러 미리 만들어두는데 왜 자꾸 따로따로 로딩하냐고": the mirrors and the background still on
        // their way: the change waits for them a while longer, so all of it changes at once; the stand-in under the
        // cover (drawImmRefl) is for a change that waited this long and still has none)
        long more = swapHeldAt + SWAP_WAIT_MAX_MS - android.os.SystemClock.uptimeMillis();
        if (swapHeld && more > 16 && !mirrorsReady()) {
            postDelayed(this.swapTimeout, Math.min(more, 50));
            return;
        }
        swapNow();
    };

    /** The cover's cross-fade to the new song starts (from where it is). */
    private void swapNow() {
        removeCallbacks(swapTimeout);
        if (!swapHeld) return;
        swapHeld = false;
        if (textHeldFor != null) showTrackText();
        if (palFor != null) { Bitmap pb = palFor; palFor = null; if (pb == artBmp) takePalette(pb); }
        if (swapAnim != null) swapAnim.cancel();
        if (swipeHold && Player.track != null && !java.util.Objects.equals(Player.track.id, swipeOutId)) {
            // (swiped in: the incoming cover is in place already, so the new one is simply there, with its mirrors)
            endSwipeHold();
            swap = 1f;
            dropPrevious();
            invalidate();
            return;
        }
        swapAnim = Ui.animate(swap, 1f, swapMs, Ui.EMPHASIZED, a -> {
            swap = (float) a.getAnimatedValue();
            if (swap >= 1f) dropPrevious();
            invalidate();
        });
    }

    /**
     * U1 9: the cross-fade is over: let go of the previous song's cover, mirrors and washes (they were kept until the
     * next song before). Not recycled: a display list may still hold them; dropping the references frees them.
     */
    private void dropPrevious() {
        prevBmp = null;
        prevPaint.setShader(null);
        prevRefl = null;
        prevReflSong = null;
        prevWashSong = null;
        prevStageMirSong = null;
        prevSeamBmp = null;
        prevTopBmp = null;
        prevWashBmp = null;
        prevGutterBmp = null;
        prevStageMir = null;
    }

    /** What the player draws now needs for the cover {@link #artBmp}: asked for, and true once all of it is there. */
    private boolean mirrorsReady() {
        Bitmap b = artBmp;
        if (b == null) return true;
        boolean ready = true;
        // (the full-bleed player's reflection: built off the UI thread for the slots, waited for like the others)
        ready &= immMirrorsReady(b);
        // (MusicBackgroundEffect: the new song's background too, so cover, mirrors and background change together)
        ready &= fxReady(b);
        // (user 12-03, "확장 커버 로딩이 한박자씩 느리고": the extended cover kept on disk comes with the cover, not after it)
        // (one the model is still making is not waited for: user 12-03 20:25, the change waited 2.5 s for it)
        if (coverFill(b, true) == null && CoverFill.reading(b)) ready = false;
        // (every mirror the two-column player draws, whatever stage it is at, so none changes after the others)
        if (wide && reflTarget > 0.5f && art3.width() > 0) { stageMirror(); ready &= stageMirFor == b; }
        return ready;
    }

    private void swapWhenReady() {
        if (swapHeld && mirrorsReady()) swapNow();
    }

    /**
     * The reflection for the phone / side panel cover on screen ({@link #buildMirror}): downward ({@link #reflBmp}, light
     * right under the cover, mid by the title, deep from 40dp above the progress bar and deepest at the transport, where it
     * hides behind the controls; its sharp seam {@link #seamBmp}) and upward over the status-bar wash ({@link #topBmp},
     * {@link #topSeamBmp}). Built only when the cover or the layout's slots change, never per frame.
     */
    private Bitmap reflect() {
        Bitmap src = artBmp;
        if (src == null || src.isRecycled() || artBig.width() <= 0 || artBig.height() <= 0) return null;
        // the fade starts at the page dots' row and the blur deepens past the title: the key holds the slots as well as the cover
        float hold = mirrorHold(), mh = mirrorSlotH();
        int key = java.util.Arrays.hashCode(new int[]{Math.round(artBig.width()), Math.round(artBig.height()), Math.round(hold * 50f),
                Math.round(mh), Math.round(titleBigY - artBig.bottom), Math.round(seekY - artBig.bottom), Math.round(ctrlY - artBig.bottom),
                Math.round(washH), Math.round(topBandH), gutters ? 1 : 0});
        if (reflBmp != null && reflFor == src && reflKey == key) return reflBmp;
        if (src == inFor && inMir != null && inMir.refl != null && (swipeHold || swipeX != 0f)) {
            // (the page a swipe brought in has this cover's mirrors already, for these slots: in use at once)
            applyRefl(inMir, src, key, artTrackId);
            return reflBmp;
        }
        // (Bottom reflection off: a token mirror that is never drawn, as the band over the cover is built with it)
        float mh2 = Math.max(2f, mh);
        float aw = artBig.width(), ah = artBig.height(), wH = washH, bH = topBandH;
        boolean g = gutters;
        // (off the UI thread: the old one is drawn until it is ready, see build)
        // (beside the pages, on a large screen: the blur deepens sooner, SIDE_BLUR_SPEED; not in the key: the side panel's
        // slots differ from the phone's anyway)
        float speed = mirrorSpeed(hold, mh);
        String song = artTrackId;
        build(BUILD_REFL, src, key, () -> timedMirror(src, aw, ah, mh2, hold, wH, bH, g, false, 0f, 0, speed), r -> applyRefl((Mirror) r, src, key, song));
        return reflBmp;
    }

    /** A phone / side panel mirror built for {@code src} and the slots {@code key}: in use from now on. */
    private void applyRefl(Mirror m, Bitmap src, int key, String song) {
        // (no recycle(): a display list may still hold the old bitmaps; they are small and freed with the objects)
        boolean songSwap = reflBmp != null && reflFor != src && swap < 1f;
        prevRefl = songSwap ? reflBmp : null;
        prevReflSong = songSwap ? reflSong : null;
        reflSong = song;
        prevSeamBmp = songSwap ? seamBmp : null;
        prevTopBmp = songSwap ? topBmp : null;
        prevSeamShare = seamShare;
        reflBmp = m.refl;
        seamBmp = m.seam;
        topBmp = m.top;
        topSeamBmp = m.topSeam;
        if (m.top != null) topSeamShare = m.topSeamShare;
        seamShare = m.seamShare;
        reflFor = src;
        reflKey = key;
        reflBuilds++;
    }

    /** A cover's mirrors, built together by {@link #buildMirror}. */
    private static final class Mirror {
        /** Downward mirror, its sharp seam under the cover, the wash with the upward mirror, its sharp seam over the cover. */
        Bitmap refl, seam, top, topSeam;
        /** (Stage 3 beside a landscape half) the cover's right edge carried on sideways, for the gap beside it. */
        Bitmap gap;
        /** Heights of the seams as a share of the cover's height. */
        float seamShare, topSeamShare;
    }

    /** {@link #buildMirror}, its time in the log (U1 4.2: at most 150ms on a Fold6 when the song changes). */
    private static Mirror timedMirror(Bitmap src, float slotW, float slotH, float mh, float hold, float washH, float bandH,
                                      boolean feather, boolean washAlways, float gapW, int outW, float speed) {
        long t0 = SystemClock.elapsedRealtime();
        Mirror m = buildMirror(src, slotW, slotH, mh, hold, washH, bandH, feather, washAlways, gapW, outW, speed);
        android.util.Log.i("SirenMirror", "built " + Math.round(slotW) + "x" + Math.round(mh) + " in " + (SystemClock.elapsedRealtime() - t0) + " ms");
        return m;
    }

    /**
     * The mirrors of {@code src} drawn in a slot {@code slotW} x {@code slotH} (centre-cropped to its shape; {@link Blur}),
     * U1 4.2. Downward: the cover's bottom rows, as many as the mirror is {@code mh} long, so it mirrors 1:1 (all of them
     * at most), flipped. Near the cover at the resolution it is drawn ({@link #nearStrip}), further on at a quarter of it
     * (96-256px wide); the blur grows continuously from nothing at the cover's edge ({@link Blur#progressive},
     * {@link #curve}), as do the darkening ({@link #mirrorDim}) and, from the share {@code hold} of its length, the fade
     * into the backdrop (smoothstep); dithered. Upward (with a band {@code bandH} tall): the cover's top rows mirrored over
     * the status-bar wash ({@code washH}), sharp next to the cover and deep by the wash, fading into it, the same way;
     * with no band and {@code washAlways}, the wash alone. {@code feather}: the sides melt out (gutters). {@code gapW}:
     * also the cover's right edge carried on sideways, for a gap this wide (pixels) beside it (0: none).
     * {@code outW}: the small copies' width (0: a quarter of the crop's, {@link Blur#outW}). Intermediate bitmaps are
     * let go as soon as their pixels are read (U1 9).
     */
    private static Mirror buildMirror(Bitmap src, float slotW, float slotH, float mh, float hold,
                                      float washH, float bandH, boolean feather, boolean washAlways, float gapW, int outW,
                                      float speed) {
        Mirror m = new Mirror();
        float aspect = slotW / slotH;
        int bw = src.getWidth(), bh = src.getHeight();
        int cw = bw, ch = Math.round(bw / aspect);
        if (ch > bh) { ch = bh; cw = Math.max(1, Math.round(bh * aspect)); }
        int x0 = (bw - cw) / 2, y0 = (bh - ch) / 2;
        int rows = Math.max(2, Math.min(ch, Math.round(mh / slotH * ch)));
        // (U1 4.2) far: the whole length at a quarter of the cover's resolution (96-256px wide), its blur growing from
        // nothing at the cover's edge to a fifth of its width at the end along MIRROR_CURVE
        Bitmap small = Blur.downscale(src, new android.graphics.Rect(x0, y0 + ch - rows, x0 + cw, y0 + ch), outW > 0 ? outW : mirrorOutW(cw, slotW));
        int w = small.getWidth(), h = small.getHeight();
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        small.recycle();
        px = Blur.flipped(px, w, h);
        // (user 2026-12-01, like the reference recording: a lake rather than frosted glass; shapes stay readable far down)
        float rMax = Math.max(3f, w / MIRROR_BLUR_DIV);
        // (the blur is full where the fade into the backdrop is 65% done: the part one sees blurs all the way, rather
        // than fading out while still nearly sharp)
        // (speed under 1, the phone: the blur deepens over more than the mirror's length, so past its end it is not full;
        // the plateau covers that part and blurs it itself)
        float reach = Ui.clamp(blurReach(hold) / Math.max(0.25f, speed), 0.05f, 4f);
        float[] fr = new float[h];
        for (int y = 0; y < h; y++) fr[y] = rMax * growth((y + 0.5f) / h / reach);
        int[] out = Blur.progressive(px, w, h, fr);
        Blur.dither(out, w);
        // with gutters the mirror melts into the backdrop beside it at its sides
        float[] side = sideFeather(w, feather);
        // alpha and brightness, baked in once and continuous from the cover's edge (1.0 there, no step): full strength down
        // to the page dots' row, then a smoothstep fade into the backdrop drawn under it (the cover's own colours) just
        // past the transport; a little darker further down, the same way for every colour (no grey film)
        for (int y = 0; y < h; y++) {
            float t = (y + 0.5f) / h;
            float u = Ui.clamp((t - hold) / (1f - hold), 0f, 1f);
            float al = 1f - u * u * (3f - 2f * u);
            float dim = mirrorDimBelow(t);
            for (int x = 0, i = y * w; x < w; x++, i++) {
                int c = out[i];
                int r = Math.round(((c >> 16) & 0xFF) * dim), g = Math.round(((c >> 8) & 0xFF) * dim), b = Math.round((c & 0xFF) * dim);
                out[i] = (Math.round(255f * al * side[x]) << 24) | (r << 16) | (g << 8) | b;
            }
        }
        Bitmap refl = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        refl.setPixels(out, 0, w, 0, 0, w, h);
        m.refl = refl;
        // near: the first rows at the resolution the cover is drawn, from sharp at its edge, over the far part until the
        // far part's blur is past its own coarser pixels (a radius of NEAR_RADIUS of them), fading into it
        int nRows = Math.max(1, Math.min(rows, Math.round(rows * reach * growthShare(NEAR_RADIUS / rMax))));
        m.seam = nearStrip(src, x0, y0 + ch - Math.min(rows, nRows * 2), cw, Math.min(rows, nRows * 2), nRows, rows, true, slotW, feather, rMax / w, reach);
        m.seamShare = nRows / (float) ch;
        // upward: the cover's top rows over the wash, sharp next to the cover and deep by the wash, the same way
        int bandRows = Math.min(ch, Math.round(bandH / slotH * ch));
        if (bandRows >= 1 && bandH >= 1f) {
            int tRows = Math.max(2, Math.round((washH + bandH) / slotW * w));
            int bRows = Math.max(1, Math.min(tRows, Math.round(bandH / slotW * w)));
            Bitmap bs = Blur.downscale(src, new android.graphics.Rect(x0, y0, x0 + cw, y0 + bandRows), w);
            Bitmap band = Bitmap.createScaledBitmap(bs, w, bRows, true);
            int[] bp = new int[w * bRows];
            band.getPixels(bp, 0, w, 0, 0, w, bRows);
            if (band != bs) band.recycle();
            bs.recycle();
            bp = Blur.flipped(bp, w, bRows);
            // (row 0 is by the wash, the last row next to the cover)
            float rTop = Math.max(3f, w / 8f);
            float[] br = new float[bRows];
            for (int y = 0; y < bRows; y++) br[y] = rTop * curve((bRows - y - 0.5f) / bRows);
            int[] bm = Blur.progressive(bp, w, bRows, br);
            int[] tp = new int[w * tRows];
            int[] wash = washRow(src, x0, y0, cw, ch, w);
            for (int y = 0; y < tRows; y++) System.arraycopy(wash, 0, tp, y * w, w);
            int off = tRows - bRows;
            if (feather) {
                // (gutters: the full-width wash and backdrop are drawn under it, so only the band, fading in towards the
                // cover and melting out at its sides like the mirror under it; above it nothing)
                java.util.Arrays.fill(tp, 0);
                for (int y = 0; y < bRows; y++) {
                    float u = (y + 0.5f) / bRows;
                    float al = u * u * (3f - 2f * u);
                    for (int x = 0; x < w; x++) tp[(off + y) * w + x] = (Math.round(255f * al * side[x]) << 24) | (bm[y * w + x] & 0xFFFFFF);
                }
            } else {
                for (int y = 0; y < bRows; y++) {
                    float u = (y + 0.5f) / bRows;
                    float al = u * u * (3f - 2f * u);
                    for (int x = 0; x < w; x++) tp[(off + y) * w + x] = Blur.mix(tp[(off + y) * w + x], bm[y * w + x] | 0xFF000000, al);
                }
            }
            Blur.dither(tp, w);
            Bitmap top = Bitmap.createBitmap(w, tRows, Bitmap.Config.ARGB_8888);
            top.setPixels(tp, 0, w, 0, 0, w, tRows);
            m.top = top;
            // (as below: full resolution until the band's blur passes NEAR_RADIUS of its own pixels)
            int tsRows = Math.max(1, Math.min(bandRows, Math.round(bandRows * nearShare(rTop))));
            m.topSeam = nearStrip(src, x0, y0, cw, Math.min(bandRows, tsRows * 2), tsRows, bandRows, false, slotW, feather, rTop / w, 1f);
            m.topSeamShare = tsRows / (float) ch;
        } else if (washAlways && washH >= 1f) {
            int[] row = washRow(src, x0, y0, cw, ch, w);
            int[] two = new int[row.length * 2];
            System.arraycopy(row, 0, two, 0, row.length);
            System.arraycopy(row, 0, two, row.length, row.length);
            Bitmap top = Bitmap.createBitmap(row.length, 2, Bitmap.Config.ARGB_8888);
            top.setPixels(two, 0, row.length, 0, 0, row.length, 2);
            m.top = top;
        }
        if (gapW >= 1f) {
            // the cover's right edge carried on across the gap, row by row (as many rows as it is drawn tall, from its very
            // last columns): at the cover exactly its edge, so there is no step at its colour boundaries; then blurred up
            // and down within 3.5dp (light), and deeply over the rest of the gap. One column per pixel of the gap
            int gw = Math.max(8, Math.min(512, Math.round(gapW))), gh = Math.max(2, Math.min(2048, Math.round(slotH))), ew = Math.max(1, cw / 256);
            Bitmap edge = Bitmap.createScaledBitmap(Bitmap.createBitmap(src, x0 + cw - ew, y0, ew, ch), 1, gh, true);
            int[] e = new int[gh];
            edge.getPixels(e, 0, 1, 0, 0, 1, gh);
            int[] em = e.clone(), ed = e.clone();
            Blur.box3(em, 1, gh, Math.max(2, gh / 40));
            Blur.box3(ed, 1, gh, Math.max(3, gh / 8));
            float colW = gapW / gw, sharpTo = Ui.dpf(0.5f), lightEnd = Ui.dpf(3.5f);
            int[] gp = new int[gw * gh];
            for (int x = 0; x < gw; x++) {
                float d = (x + 0.5f) * colW;
                float a1 = Ui.clamp((d - sharpTo) / (lightEnd - sharpTo), 0f, 1f);
                float a2 = Ui.clamp((d - lightEnd) / Math.max(1f, gapW - lightEnd), 0f, 1f);
                a1 = a1 * a1 * (3f - 2f * a1);
                a2 = a2 * a2 * (3f - 2f * a2);
                for (int y = 0; y < gh; y++) gp[y * gw + x] = Blur.mix(Blur.mix(e[y], em[y], a1), ed[y], a2) | 0xFF000000;
            }
            Blur.dither(gp, gw);
            Bitmap g = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888);
            g.setPixels(gp, 0, gw, 0, 0, gw, gh);
            m.gap = g;
        }
        return m;
    }

    /** How the mirror's blur grows with the distance from the cover's edge ({@code t}, share of its length): slowly, then faster. */
    static final float MIRROR_CURVE = 2f;
    static float curve(float t) { return (float) Math.pow(Ui.clamp(t, 0f, 1f), MIRROR_CURVE); }

    /**
     * The downward mirror's blur (share of its full radius) at {@code u}, the share of the way to where it is full: gently
     * next to the cover, where fine detail goes soft (no step in sharpness, U1 4.2), then quickly past {@link #GROW_KNEE},
     * where only coarse shapes are left, so the part one sees is smooth well before it fades.
     */
    static float growth(float u) {
        u = Ui.clamp(u, 0f, 1f);
        float k = Math.max(0f, u - GROW_KNEE);
        return Math.min(1f, 0.47f * u * u + 300f * k * k * k);
    }
    static final float GROW_KNEE = 0.15f;
    /**
     * How much sooner the blur deepens on a large screen (the side panel beside the pages, the lyrics/queue screen's half),
     * where the mirror is looked at beside other content rather than as the whole screen.
     */
    static final float SIDE_BLUR_SPEED = 1.6f;

    /**
     * How soon the mirror's blur deepens (1: as built for the whole length). Beside the pages: {@link #SIDE_BLUR_SPEED}.
     * The phone (user 2026-12-02, "플래토 위가 블러처리에 가려지는데?"): the blur came to full a third of the way down,
     * long before the plateau, so the mirror and the lyric preview above it sat on a smear; now it is only
     * {@link #MIRROR_BLUR_AT_CARD} of full where the plateau's top is (the plateau blurs what is behind it itself).
     */
    private float mirrorSpeed(float hold, float mh) {
        if (side) return SIDE_BLUR_SPEED;
        float cardTop = titleBigY - Ui.dpf(PHONE_CARD_PAD_TOP_DP);
        float pt = mh > 1f ? (cardTop - artBig.bottom) / mh : 0f;
        if (pt <= 0.05f) return 1f;
        return Ui.clamp(blurReach(hold) * growthShare(MIRROR_BLUR_AT_CARD) / pt, 0.25f, 1f);
    }
    /** The mirror's blur where the phone's plateau begins, a share of its full blur. */
    static final float MIRROR_BLUR_AT_CARD = 0.45f;
    /** About how far over the title the phone's plateau begins. */
    static final float PHONE_CARD_PAD_TOP_DP = 24f;

    /** Where {@link #growth} reaches {@code g} (share of the way). */
    static float growthShare(float g) {
        float lo = 0f, hi = 1f;
        for (int i = 0; i < 24; i++) { float m = (lo + hi) / 2f; if (growth(m) < g) lo = m; else hi = m; }
        return Ui.clamp(hi, 0.04f, 1f);
    }

    /** Share of the mirror's length where its blur is full: 65% through its fade (which starts at {@code hold}). */
    static float blurReach(float hold) { return Ui.clamp(hold + (1f - hold) * 0.65f, 0.1f, 1f); }

    /** Brightness of the mirror at {@code t} (share of its length): 1 at the cover's edge, 10% darker at its end. */
    static float mirrorDim(float t) { return 1f - 0.1f * Ui.clamp(t, 0f, 1f); }
    /** The downward mirror's brightness: darker towards its end, sinking into the backdrop (user 2026-12-01). */
    static float mirrorDimBelow(float t) { float u = Ui.clamp(t, 0f, 1f); return 1f - MIRROR_DARKEN * u * (0.4f + 0.6f * u); }
    /** How much darker the mirror is at its end (user 2026-12-01: it sinks into the backdrop, like the reference). */
    static final float MIRROR_DARKEN = 0.4f;
    /** The far blur's radius at its end: the mirror's width over this (it was 5: user 2026-12-01, less blur). */
    static final float MIRROR_BLUR_DIV = 40f;

    /**
     * The far mirror's width in pixels: half the width it is drawn at (user 2026-12-01, round 4: like the reference, a
     * clear reflection with only a little blur, which a quarter-resolution copy cannot show without looking coarse), no
     * wider than the cover's crop, 96 to 480.
     */
    static int mirrorOutW(int cropW, float drawW) {
        return Math.max(96, Math.min(480, Math.min(cropW, Math.round(drawW / 2f))));
    }
    /** The seam's sideways smear: over this share of the near strip, from this share of its width at the edge. */
    static final float SEAM_SMEAR_ROWS = 0.35f, SEAM_SMEAR_R = 1f / 90f;

    /**
     * Share of the mirror's length drawn at full resolution: until the far part's blur ({@code rMax} at its end, in its
     * own pixels) reaches {@link #NEAR_RADIUS}; at least 4%.
     */
    /** The far part's blur radius (its own pixels) where the near part hands over to it: well past its coarser pixels. */
    static final float NEAR_RADIUS = 4f;

    static float nearShare(float rMax) {
        return Ui.clamp((float) Math.pow(NEAR_RADIUS / Math.max(NEAR_RADIUS, rMax), 1f / MIRROR_CURVE), 0.04f, 1f);
    }

    /**
     * The mirror's start at the resolution the cover is drawn ({@code drawW} wide at most): {@code srcRows} rows of the
     * cover's crop from {@code y} (its last rows for {@code below}, else its first), flipped, blurred from nothing at the
     * cover's edge along {@link #curve} as the far part is at the same place ({@code rShare}: its end radius as a share of
     * the width; {@code wholeRows}: the mirror's whole length in the crop's rows), darkened by {@link #mirrorDim}, and
     * kept for {@code keepRows} (the rest is margin for the blur), fading out over its second half into the far part.
     */
    private static Bitmap nearStrip(Bitmap src, int x0, int y, int cw, int srcRows, int keepRows, int wholeRows, boolean below,
                                    float drawW, boolean feather, float rShare, float reach) {
        Bitmap b = Blur.downscale(src, new android.graphics.Rect(x0, y, x0 + cw, y + Math.max(1, srcRows)), Math.max(1, Math.min(cw, Math.round(drawW))));
        int sw = b.getWidth(), sh = b.getHeight();
        int[] sp = new int[sw * sh];
        b.getPixels(sp, 0, sw, 0, 0, sw, sh);
        b.recycle();
        // (the cover's edge as row 0: the bottom rows flipped; the top rows already start at the edge)
        if (below) sp = Blur.flipped(sp, sw, sh);
        float rowsPerPx = srcRows / (float) sh, rEnd = rShare * sw;
        float[] r = new float[sh];
        for (int j = 0; j < sh; j++) {
            float u = (j + 0.5f) * rowsPerPx / wholeRows / reach;
            r[j] = rEnd * (below ? growth(u) : curve(u));
        }
        sp = Blur.progressive(sp, sw, sh, r);
        if (below) seamSmear(sp, sw, sh);
        Blur.dither(sp, sw);
        int kh = Math.max(1, Math.min(sh, Math.round(keepRows / rowsPerPx)));
        float[] side = sideFeather(sw, feather);
        int[] kp = new int[sw * kh];
        for (int j = 0; j < kh; j++) {
            // (fading into the far part over its last three quarters: a long, gentle hand-over)
            float u = Ui.clamp(((j + 0.5f) / kh - 0.25f) / 0.75f, 0f, 1f);
            float al = 1f - u * u * (3f - 2f * u);
            float dt = (j + 0.5f) * rowsPerPx / wholeRows;
            float dim = below ? mirrorDimBelow(dt) : mirrorDim(dt);
            for (int x = 0; x < sw; x++) {
                int c = sp[j * sw + x];
                int rr = Math.round(((c >> 16) & 0xFF) * dim), gg = Math.round(((c >> 8) & 0xFF) * dim), bb = Math.round((c & 0xFF) * dim);
                kp[j * sw + x] = (Math.round(255f * al * side[x]) << 24) | (rr << 16) | (gg << 8) | bb;
            }
        }
        // (drawn with the cover's edge at its top below the cover, at its bottom above it)
        if (!below) kp = Blur.flipped(kp, sw, kh);
        Bitmap out = Bitmap.createBitmap(sw, kh, Bitmap.Config.ARGB_8888);
        out.setPixels(kp, 0, sw, 0, 0, sw, kh);
        return out;
    }

    /**
     * A little way under the cover's edge the mirror's first rows are smeared sideways a little (like water's surface in the
     * reference recording), fading to none over {@link #SEAM_SMEAR_ROWS} of the strip, so the edge is a soft line.
     */
    private static void seamSmear(int[] px, int w, int h) {
        int rows = Math.min(h, Math.round(h * SEAM_SMEAR_ROWS));
        int rad = Math.max(1, Math.round(w * SEAM_SMEAR_R));
        if (rows < 1 || w < 3) return;
        int[] row = new int[w];
        for (int y = 0; y < rows; y++) {
            // (none right at the edge, which stays as sharp as the cover; most a little way down; none again at the end)
            float u = (y + 0.5f) / rows;
            float sn = (float) Math.sin(Math.PI * u);
            float k = sn * sn;
            int base = y * w;
            long sr = 0, sg = 0, sb = 0;
            int n = 0;
            for (int x = -rad; x <= rad; x++) { int c = px[base + Math.max(0, Math.min(w - 1, x))]; sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF; n++; }
            for (int x = 0; x < w; x++) {
                int avg = 0xFF000000 | ((int) (sr / n) << 16) | ((int) (sg / n) << 8) | (int) (sb / n);
                row[x] = Blur.mix(px[base + x], avg, k * 0.85f);
                int out = px[base + Math.max(0, Math.min(w - 1, x - rad))], in = px[base + Math.max(0, Math.min(w - 1, x + rad + 1))];
                sr += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                sg += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                sb += (in & 0xFF) - (out & 0xFF);
            }
            System.arraycopy(row, 0, px, base, w);
        }
    }

    /** Per column of a mirror {@code w} wide: 1, or ({@code feather}: gutters) a smoothstep fade over its outer 12% on each side. */
    private static float[] sideFeather(int w, boolean feather) {
        float[] f = new float[w];
        for (int x = 0; x < w; x++) {
            float e = feather ? Ui.clamp(Math.min(x + 0.5f, w - x - 0.5f) / (w * 0.12f), 0f, 1f) : 1f;
            f[x] = e * e * (3f - 2f * e);
        }
        return f;
    }

    /**
     * The status-bar wash for a crop of the cover, {@code w} wide: each column's average colour after a deep blur of the
     * whole cover (so it is the same all the way down, a mix of the whole picture), with a 20% dark scrim for the status
     * bar's white icons.
     */
    private static int[] washRow(Bitmap src, int x0, int y0, int cw, int ch, int w) {
        Bitmap all = Blur.downscale(src, new android.graphics.Rect(x0, y0, x0 + cw, y0 + ch), w);
        int ww = all.getWidth(), hh = all.getHeight();
        int[] px = new int[ww * hh];
        all.getPixels(px, 0, ww, 0, 0, ww, hh);
        Blur.box3(px, ww, hh, Math.max(3, ww / 8));
        int[] row = new int[ww];
        for (int x = 0; x < ww; x++) {
            long r = 0, g = 0, b = 0;
            for (int y = 0; y < hh; y++) { int c = px[y * ww + x]; r += (c >> 16) & 0xFF; g += (c >> 8) & 0xFF; b += c & 0xFF; }
            row[x] = 0xFF000000 | ((int) (r * 0.8f / hh) << 16) | ((int) (g * 0.8f / hh) << 8) | (int) (b * 0.8f / hh);
        }
        return row;
    }

    /** The cover's whole crop deeply blurred: the backdrop of {@link #gutters} (20% darker). */
    private static int[] deepWhole(Bitmap src, int x0, int y0, int cw, int ch, int w, int[] size) {
        Bitmap all = Blur.downscale(src, new android.graphics.Rect(x0, y0, x0 + cw, y0 + ch), w);
        int ww = all.getWidth(), hh = all.getHeight();
        int[] px = new int[ww * hh];
        all.getPixels(px, 0, ww, 0, 0, ww, hh);
        Blur.box3(px, ww, hh, Math.max(3, ww / 8));
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            px[i] = 0xFF000000 | ((int) (((c >> 16) & 0xFF) * 0.8f) << 16) | ((int) (((c >> 8) & 0xFF) * 0.8f) << 8) | (int) ((c & 0xFF) * 0.8f);
        }
        Blur.dither(px, ww);
        size[0] = ww; size[1] = hh;
        return px;
    }

    /** Upward mirror over the wash ({@link #reflect}), its sharp seam, and the previous song's (cross-faded out). */
    private Bitmap topBmp, topSeamBmp, prevTopBmp;
    private float topSeamShare;
    /**
     * The status-bar wash (one row, stretched) and the gutters' backdrop, drawn with or without the reflection; built once
     * per cover and slot shape ({@link #washes}), and the previous song's.
     */
    private Bitmap washBmp, gutterBmp, prevWashBmp, prevGutterBmp, washFor;
    private int washKey;
    /** Washes built so far (tests: never per frame). */
    int washBuilds;

    private void washes() {
        Bitmap src = artBmp;
        if (src == null || src.isRecycled() || artBig.width() <= 0 || artBig.height() <= 0) return;
        float regionW = content.getWidth(), mh = mirrorSlotH(), hold = mirrorHold();
        float topH = washH + topBandH;
        int key = java.util.Arrays.hashCode(new int[]{Math.round(artBig.width()), Math.round(artBig.height()), gutters ? 1 : 0,
                gutters ? Math.round(regionW) : 0, gutters ? Math.round(mh) : 0, gutters ? Math.round(hold * 50f) : 0,
                gutters ? Math.round(topH) : 0});
        if (washBmp != null && washFor == src && washKey == key) return;
        if (src == inFor && inWash != null && inWash[0] != null && (swipeHold || swipeX != 0f)) {
            // (as reflect: the page a swipe brought in has them already)
            applyWashes(inWash, src, key, artTrackId);
            return;
        }
        float aw = artBig.width(), ah = artBig.height();
        boolean gut = gutters;
        // (off the UI thread: the old ones are drawn until they are ready, see build)
        String song = artTrackId;
        build(BUILD_WASH, src, key, () -> buildWashes(src, aw, ah, gut, regionW, mh, hold, topH), r -> applyWashes((Bitmap[]) r, src, key, song));
    }

    /** The status-bar wash (one row) and, with gutters, their backdrop for {@code src} in slots {@code aw} x {@code ah}. */
    private static Bitmap[] buildWashes(Bitmap src, float aw, float ah, boolean gut, float regionW, float mh, float hold, float topH) {
        float aspect = aw / ah;
        int bw = src.getWidth(), bh = src.getHeight();
        int cw = bw, ch = Math.round(bw / aspect);
        if (ch > bh) { ch = bh; cw = Math.max(1, Math.round(bh * aspect)); }
        int x0 = (bw - cw) / 2, y0 = (bh - ch) / 2;
        int w = Blur.outW(cw);
        int[] row = washRow(src, x0, y0, cw, ch, w);
        int[] two = new int[row.length * 2];
        System.arraycopy(row, 0, two, 0, row.length);
        System.arraycopy(row, 0, two, row.length, row.length);
        Bitmap wb = Bitmap.createBitmap(row.length, 2, Bitmap.Config.ARGB_8888);
        wb.setPixels(two, 0, row.length, 0, 0, row.length, 2);
        Bitmap gb = null;
        if (gut && regionW > 0) {
            // the backdrop: the deeply blurred cover, centre-cropped to the whole width from the status bar's top down to
            // the mirror's end, fading out below the cover the way the mirror does (round 2 review: from the top, so the
            // status-bar wash is this same picture and does not meet it in a line across the width)
            int[] size = new int[2];
            int[] px = deepWhole(src, x0, y0, cw, ch, w, size);
            Bitmap d = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
            d.setPixels(px, 0, size[0], 0, 0, size[0], size[1]);
            float regionH = topH + ah + mh;
            int gw = w, gh = Math.max(2, Math.round(gw * regionH / regionW));
            gb = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888);
            float sc = Math.max(gw / (float) size[0], gh / (float) size[1]);
            Matrix m = new Matrix();
            m.setScale(sc, sc);
            m.postTranslate((gw - size[0] * sc) / 2f, (gh - size[1] * sc) / 2f);
            new Canvas(gb).drawBitmap(d, m, new Paint(Paint.FILTER_BITMAP_FLAG));
            int[] gp = new int[gw * gh];
            gb.getPixels(gp, 0, gw, 0, 0, gw, gh);
            for (int y = 0; y < gh; y++) {
                float py = (y + 0.5f) / gh * regionH - topH - ah;
                float al = 1f;
                if (py > 0) {
                    float u = mh <= 0 ? 1f : Ui.clamp((py / mh - hold) / (1f - hold), 0f, 1f);
                    al = 1f - u * u * (3f - 2f * u);
                }
                int ai = Math.round(255f * al);
                for (int x = 0, i = y * gw; x < gw; x++, i++) gp[i] = (ai << 24) | (gp[i] & 0xFFFFFF);
            }
            gb.setPixels(gp, 0, gw, 0, 0, gw, gh);
        }
        return new Bitmap[]{wb, gb};
    }

    private void applyWashes(Bitmap[] r, Bitmap src, int key, String song) {
        Bitmap wb = r[0], gb = r[1];
        boolean songSwap = washFor != src && swap < 1f;
        prevWashSong = songSwap && washBmp != null ? washSong : null;
        washSong = song;
        prevWashBmp = washBmp != null && songSwap ? washBmp : null;
        // (the backdrop cross-fades with the cover and its mirror on a song change, as the wash does)
        prevGutterBmp = gutterBmp != null && gb != null && songSwap ? gutterBmp : null;
        washBmp = wb;
        gutterBmp = gb;
        washFor = src;
        washKey = key;
        washBuilds++;
    }

    /**
     * Full-bleed cover, above and beside it (drawn before it): the status-bar wash over the status bar and the band, the
     * gutters' blurred backdrop, and (with the reflection) the cover's top mirrored up into the wash.
     */
    private void drawTopStack(Canvas c, float bgMix) {
        float k = (1f - mode) * bgMix;
        if (k <= 0.01f) return;
        if (IMMERSIVE) { drawImmersiveBack(c, k); drawImmersiveTop(c, k); return; }
        washes();
        if (washBmp == null) return;
        float slotK = artBig.height() > 0 ? art.height() / artBig.height() : 1f;
        float topH = (washH + topBandH) * slotK;
        float l = gutters ? rect.left : art.left, r = gutters ? rect.right : art.right;
        float wOld = prevWashBmp != null ? coverShare(prevWashSong) : 0f, wNew = coverShare(washSong);
        boolean backdrop = gutters && gutterBmp != null;
        if (backdrop) {
            // (with gutters the backdrop is the wash too: from the status bar's top, one picture with no line across)
            float gh = (washH + topBandH + artBig.height() + mirrorSlotH()) * slotK;
            float gb = Math.min(getHeight(), art.top - topH + gh);
            // (a song change: the old one under the new one fading in)
            float gOld = prevGutterBmp != null ? coverShare(prevWashSong) : 0f;
            if (gOld > 0f) drawStretched(c, prevGutterBmp, rect.left, art.top - topH, rect.right, gb, k * (wNew > 0f ? 1f : gOld));
            if (wNew > 0f) drawStretched(c, gutterBmp, rect.left, art.top - topH, rect.right, gb, k * wNew);
        }
        if (topH > 0.5f) {
            if (!backdrop) {
                if (wOld > 0f) drawStretched(c, prevWashBmp, l, art.top - topH, r, art.top, k * (wNew > 0f ? 1f : wOld));
                if (wNew > 0f) drawStretched(c, washBmp, l, art.top - topH, r, art.top, k * wNew);
            }
            if (reflA > 0.01f && topBandH >= 1f) {
                Bitmap tb = reflTarget > 0.5f ? (reflect() != null ? topBmp : null) : topBmp;
                float a = reflA * k;
                float tOld = prevTopBmp != null ? coverShare(prevReflSong) : 0f, tNew = coverShare(reflSong);
                if (tOld > 0f) drawStretched(c, prevTopBmp, art.left, art.top - topH, art.right, art.top, a * tOld);
                if (tb != null && tNew > 0f) {
                    float ta = a * tNew;
                    drawStretched(c, tb, art.left, art.top - topH, art.right, art.top, ta);
                    if (topSeamBmp != null) {
                        float sh = Math.min(topBandH * slotK, topSeamShare * art.height());
                        drawStretched(c, topSeamBmp, art.left, art.top - sh, art.right, art.top, ta);
                    }
                }
            }
        }
    }

    // ---- mirror directive 2026-12-01: the immersive full-bleed player (phone, side panel) ----
    /**
     * The full-bleed player as the user's mirror directive asks (2026-12-01, modelled on the Cider screenshots): the cover,
     * its bottom mirrored straight under it for {@link #immReflH} of its height (strength {@link #immReflA} at the edge,
     * half of it half way, none at the end; about 1dp of blur), over the cover blurred {@link #immBgBlur}dp across the
     * whole player and darkened 8% at the top, 25% in the middle and 85% at the bottom. Both are made from the very bitmap
     * drawn as the cover, at once (no build on another thread to wait for), so cover, reflection and background always
     * change together; on a song change the old three fade out under the new three ({@link #swapMs}).
     */
    static final boolean IMMERSIVE = true;
    static final float IMM_REFL_BLUR_DP = 1f;
    static final float IMM_DARK_TOP = 0.08f, IMM_DARK_MID = 0.25f, IMM_DARK_BOTTOM = 0.85f;

    /** One cover's background and reflection (keyed on the cover bitmap itself: the same song by construction). */
    private static final class Imm {
        Bitmap bg;
        int bgKey;
        /**
         * Mirror strips {long, sharp start} by slots and direction ({@link #immStrips}): a few sizes at once (side panel,
         * whole window, the card's short mirror), so moving between them builds nothing again.
         */
        final java.util.LinkedHashMap<Integer, Bitmap[]> strips = new java.util.LinkedHashMap<Integer, Bitmap[]>(4, 0.75f, true) {
            @Override protected boolean removeEldestEntry(java.util.Map.Entry<Integer, Bitmap[]> e) { return size() > 4; }
        };
        /** The strips last put in place, down and up: drawn stretched while the ones for new slots are being built. */
        Bitmap[] lastDown, lastUp;
        /** v4 sides: the cover's two main colours (0 until worked out). */
        int c1, c2;
        LinearGradient sideV, sideV2;
        float sideKeyT = -1, sideKeyB = -1;
        /** MusicBackgroundEffect: this cover's background (blur, glows, tint) for size {@link #fxW} x {@link #fxH}. */
        BackgroundState fx;
        int fxW, fxH;
        boolean fxDark;
        /** The size and theme last asked for (asked once, not every frame while it is being made). */
        String fxAsk;
        /** {@link #quickMirror}: the stand-in drawn under the cover until its mirror is built, and its slot share. */
        Bitmap quick;
        int quickKey = -1;
        /** The stand-in was on screen; the time the real mirror came, which then fades in over it (0: not yet). */
        boolean quickShown;
        long realAt;
    }
    /** Strip builds on their way (cover and key). */
    private final java.util.HashSet<Long> immPending = new java.util.HashSet<>();
    /**
     * At most the cover on screen, the one fading out, the songs before and after it (made ahead, {@link #prefetchNeighbors})
     * and one spare: oldest dropped first.
     */
    private final java.util.LinkedHashMap<Bitmap, Imm> imm = new java.util.LinkedHashMap<Bitmap, Imm>(8, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Bitmap, Imm> e) { return size() > 5; }
    };
    /** The covers in {@link #imm}, for the blur thread: a build for a cover dropped meanwhile is skipped. */
    private volatile java.util.Set<Bitmap> immLive = java.util.Collections.emptySet();
    /** Writes the mirrors to disk, after they are in use: never in the way of the next build. */
    private static final java.util.concurrent.ExecutorService DISK = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "siren-mirror-disk");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    /** Immersive backgrounds and reflections made so far (tests: once per cover, never per frame). */
    int immBuilds;
    private LinearGradient immDark;
    private float immDarkT = -1, immDarkB = -1;
    private final Paint immPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Matrix immM = new Matrix();

    private Imm immOf(Bitmap cover) {
        Imm m = imm.get(cover);
        if (m == null) {
            m = new Imm();
            imm.put(cover, m);
            java.util.Set<Bitmap> live = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            live.addAll(imm.keySet());
            immLive = live;
        }
        return m;
    }

    /** The cover blurred for the whole player: small, so the blur is cheap and the bitmap scaled up smooths it. */
    private Bitmap immBg(Bitmap cover) {
        if (cover == null || cover.isRecycled()) return null;
        Imm m = immOf(cover);
        float W = Math.max(1f, rect.width()), H = Math.max(1f, rect.height());
        int key = Math.round(immBgBlur) * 31 + Math.round(Math.max(W, H) / 128f);
        if (m.bg != null && m.bgKey == key) return m.bg;
        // 128px across the cover; drawn cropped to fill the player, one of its pixels covers max(W, H) / 128 of the screen
        // (was 64: since the mirrors melt into this backdrop (C, 2026-12-01) it shows under the mirror's lower part, where a
        // 64px copy scaled up ~34x bends at every source pixel, read as faint lines on a busy cover)
        int outW = 128;
        float px = Math.max(W, H) / outW;
        int r = Math.max(0, Math.round(immBgBlur * Ui.density / px));
        m.bg = r > 0 ? Blur.soft(cover, outW, r) : Blur.downscale(cover, new android.graphics.Rect(0, 0, cover.getWidth(), cover.getHeight()), outW);
        m.bgKey = key;
        immBuilds++;
        return m.bg;
    }

    /**
     * The reflection as Cider draws it (user 2026-12-01, recordings): the cover mirrored straight down from its bottom
     * edge all the way to the bottom of the player ({@link #immReflH} of that way), at first as sharp as the cover, then
     * blurring more and more ({@link #immBgBlur}dp at the end) and darkening towards black, so title and controls sit on
     * it. User 2026-12-01 ("미러 상단 왜 빼냐고"): with {@code up}, the cover's top mirrored upward over the band and the
     * status bar, made the same way (shorter: it blurs to {@link #IMM_TOP_BLUR_SHARE} of the full blur and darkens a
     * little, for the status bar's icons). Two bitmaps ({@link #mirrorStrips}): the whole length small and progressively
     * blurred and darkened, and its first stretch at about a pixel per dp, sharp, fading out.
     * <p>
     * Jank thread 2026-12-01 (frame report: 130-320 ms draws on the Fold while the side panel opened or the player
     * changed size): they are built on the blur thread, not in a draw. Until the ones for new slots are there, the last
     * ones of this cover are drawn stretched to the new slots; a new song's cross-fade waits for its own
     * ({@link #mirrorsReady}), so cover, reflection and background still change together.
     */
    /** When each pending mirror build was last asked for by a draw (see immStrips). */
    private final java.util.concurrent.ConcurrentHashMap<Long, Long> immWanted = new java.util.concurrent.ConcurrentHashMap<>();
    /** The covers of the songs either side ({@link #prefetchNeighbors}): their builds are never dropped as stale. */
    private volatile java.util.Set<Bitmap> immAhead = java.util.Collections.emptySet();
    /** A queued mirror build not asked for by any draw this long is dropped. */
    static final long IMM_STALE_MS = 1500L;

    private Bitmap[] immStrips(Bitmap cover, float aw, float ah, float mh, boolean up) {
        if (cover == null || cover.isRecycled() || aw < 2f || ah < 2f || mh < 2f) return null;
        Imm m = immOf(cover);
        final int clearPct = up ? 0 : mirrorClearPct(mh);
        int key = immKey(aw, ah, mh, up, clearPct);
        Bitmap[] s = m.strips.get(key);
        if (s != null) return s;
        // (while the cover glides between its two places on the wide screen its slots change every frame: the last
        // strips are drawn stretched until it lands, instead of a build for every frame)
        Bitmap[] last = up ? m.lastUp : m.lastDown;
        // (nothing built yet: the caller's plain wash until it lands)
        // (built inline (tests) too: the last strips are kept while it moves, as before; only a first build is made inline)
        if (stageMoving() && (last != null || !inlineBuilds)) return last;
        final float blur = immBgBlur, share = up ? IMM_TOP_BLUR_SHARE : IMM_BOTTOM_BLUR_SHARE, dark = up ? IMM_TOP_DARK_END : IMM_DARK_END;
        if (inlineBuilds) {
            lastBuildThread = Thread.currentThread().getName();
            s = mirrorStrips(cover, aw, ah, mh, up, share, dark, blur, clearPct / 100f);
            putStrips(cover, key, up, s);
            return s;
        }
        long pk = ((long) System.identityHashCode(cover) << 32) ^ (key & 0xFFFFFFFFL);
        immWanted.put(pk, android.os.SystemClock.uptimeMillis());
        if (immPending.add(pk)) {
            // (the sizes this player builds mirrors in, so liked songs' mirrors can be made ahead in them, see Pregen)
            Pregen.noteMirror(aw, ah, mh, up, blur, clearPct, System.identityHashCode(cover));
            BLUR.execute(() -> {
                Bitmap[] r;
                // (user 2026-12-01, "미러 반응속도": skipping through songs queued a build for every cover passed over, and
                // the one on screen waited behind them: a cover no longer kept is not built)
                if (!immLive.contains(cover)) { post(() -> immPending.remove(pk)); return; }
                // (self test 12-03: siren-blur busy for a minute after the app went away, "하단미러 실종": builds for
                // sizes the player passed through and no longer draws are dropped; it asks again if it still wants one)
                Long at = immWanted.get(pk);
                // (the songs either side's are made ahead whatever the wait: they were dropped here when the thread was
                // busy at a song's start, and were then made only after the change, piece by piece, user 12-03 19:16)
                if (at == null || (android.os.SystemClock.uptimeMillis() - at > IMM_STALE_MS && !immAhead.contains(cover))) { post(() -> { immPending.remove(pk); invalidate(); }); return; }
                try {
                    // (user 2026-12-01: kept on disk too, so a song played before gets its mirrors at once next time)
                    String name = coverHash(cover) + "_" + Integer.toHexString(key);
                    r = MirrorDisk.load(name);
                    if (r != null && clearPct > 0 && r.length > 1 && r[1] != null) SHARP_SHARE_OF.put(r[1], sharpShareFor(clearPct / 100f));
                    if (r == null) {
                        r = mirrorStrips(cover, aw, ah, mh, up, share, dark, blur, clearPct / 100f);
                        // (written on its own thread: the PNGs took longer than building them, ahead of the next build)
                        Bitmap[] keep = r;
                        DISK.execute(() -> MirrorDisk.save(name, keep));
                    }
                } catch (Throwable t) { r = null; }
                String th = Thread.currentThread().getName();
                Bitmap[] res = r;
                post(() -> {
                    immPending.remove(pk);
                    immWanted.remove(pk);
                    if (res == null || !imm.containsKey(cover)) return;
                    lastBuildThread = th;
                    putStrips(cover, key, up, res);
                    invalidate();
                    swapWhenReady();
                });
            });
        }
        return up ? m.lastUp : m.lastDown;
    }

    /**
     * Worker thread (Pregen, user 2026-12-02 "가사랑 미러를 좋아요 표기한 노래들은 미리 생성"): the name of
     * {@code cover}'s mirrors in one size the player used, made now and kept in {@link MirrorDisk#likedDir} unless they
     * are on disk already; {@code made[0]} counts the ones made by this call. Null when they could not be made.
     */
    /** {@link #pregenMirror} for a mirror with no clear stretch. */
    static String pregenMirror(Bitmap cover, float aw, float ah, float mh, boolean up, float blur, int[] made) {
        return pregenMirror(cover, aw, ah, mh, up, blur, 0, made);
    }

    static String pregenMirror(Bitmap cover, float aw, float ah, float mh, boolean up, float blur, int clearPct, int[] made) {
        if (cover == null || cover.isRecycled() || aw < 2f || ah < 2f || mh < 2f) return null;
        String name = coverHash(cover) + "_" + Integer.toHexString(mirrorKey(aw, ah, mh, blur, up, clearPct));
        if (MirrorDisk.has(name)) return name;
        Bitmap[] s = mirrorStrips(cover, aw, ah, mh, up, up ? IMM_TOP_BLUR_SHARE : IMM_BOTTOM_BLUR_SHARE,
                up ? IMM_TOP_DARK_END : IMM_DARK_END, blur, clearPct / 100f);
        if (s == null || !MirrorDisk.saveLiked(name, s)) return null;
        for (Bitmap b : s) if (b != null) b.recycle();
        if (made != null) made[0]++;
        return name;
    }

    /**
     * A name for the picture in {@code cover} (its size and a 16 x 16 grid of its pixels): the same cover, whichever
     * song or bitmap it comes in, names the same mirrors on disk.
     */
    static String coverHash(Bitmap cover) {
        int w = cover.getWidth(), h = cover.getHeight();
        long x = 1125899906842597L ^ ((long) w << 20) ^ h;
        for (int j = 0; j < 16; j++) for (int i = 0; i < 16; i++) {
            x = 31 * x + cover.getPixel(Math.min(w - 1, (2 * i + 1) * w / 32), Math.min(h - 1, (2 * j + 1) * h / 32));
        }
        return Long.toHexString(x);
    }

    /**
     * The full-bleed player's mirror strips kept on disk (cache folder, {@link #DIR}): read back on the blur thread instead
     * of built again. Bump {@link #DIR}'s version when {@link #mirrorStrips} draws them differently.
     */
    static final class MirrorDisk {
        static final String DIR = "mirrors_v1";
        static final int MAX_FILES = 240;
        private static int writes;

        static java.io.File dir() {
            android.content.Context c = Img.appContext;
            if (c == null) return null;
            java.io.File d = new java.io.File(c.getCacheDir(), DIR);
            return d.isDirectory() || d.mkdirs() ? d : null;
        }

        /** Liked songs' mirrors made ahead (Pregen): kept apart, not trimmed with the ones made while playing. */
        static java.io.File likedDir() {
            android.content.Context c = Img.appContext;
            if (c == null) return null;
            java.io.File d = new java.io.File(c.getCacheDir(), DIR + "_liked");
            return d.isDirectory() || d.mkdirs() ? d : null;
        }

        /** True when the mirrors named {@code name} are on disk (made while playing or ahead). */
        static boolean has(String name) {
            for (java.io.File d : new java.io.File[]{dir(), likedDir()}) {
                if (d != null && new java.io.File(d, name + "_l.png").isFile() && new java.io.File(d, name + "_s.png").isFile()) return true;
            }
            return false;
        }

        static Bitmap[] load(String name) {
            java.io.File d = dir();
            if (d == null) return null;
            java.io.File a = new java.io.File(d, name + "_l.png"), b = new java.io.File(d, name + "_s.png");
            if (!a.isFile() || !b.isFile()) {
                java.io.File ld = likedDir();
                if (ld == null) return null;
                a = new java.io.File(ld, name + "_l.png");
                b = new java.io.File(ld, name + "_s.png");
            }
            if (!a.isFile() || !b.isFile()) return null;
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap l = android.graphics.BitmapFactory.decodeFile(a.getPath(), o), s = android.graphics.BitmapFactory.decodeFile(b.getPath(), o);
            if (l == null || s == null) return null;
            long now = System.currentTimeMillis();
            a.setLastModified(now);
            b.setLastModified(now);
            return new Bitmap[]{l, s};
        }

        static void save(String name, Bitmap[] strips) {
            java.io.File d = dir();
            if (d == null || strips == null || strips.length < 2) return;
            if (!write(new java.io.File(d, name + "_l.png"), strips[0]) || !write(new java.io.File(d, name + "_s.png"), strips[1])) return;
            if (++writes % 20 == 1) trim(d);
        }

        /** Saves liked songs' mirrors made ahead in {@link #likedDir}; false when they could not be written. */
        static boolean saveLiked(String name, Bitmap[] strips) {
            java.io.File d = likedDir();
            if (d == null || strips == null || strips.length < 2) return false;
            return write(new java.io.File(d, name + "_l.png"), strips[0]) && write(new java.io.File(d, name + "_s.png"), strips[1]);
        }

        private static boolean write(java.io.File f, Bitmap b) {
            java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
                if (!b.compress(Bitmap.CompressFormat.PNG, 100, out)) return false;
            } catch (java.io.IOException e) {
                tmp.delete();
                return false;
            }
            return tmp.renameTo(f);
        }

        /** The oldest used first out, past {@link #MAX_FILES}. */
        static void trim(java.io.File d) {
            java.io.File[] fs = d.listFiles();
            if (fs == null || fs.length <= MAX_FILES) return;
            java.util.Arrays.sort(fs, (x, y) -> Long.compare(x.lastModified(), y.lastModified()));
            for (int i = 0; i < fs.length - MAX_FILES; i++) fs[i].delete();
        }
    }

    private int immKey(float aw, float ah, float mh, boolean up, int clearPct) {
        return mirrorKey(aw, ah, mh, immBgBlur, up, clearPct);
    }

    /**
     * How much of the mirror under the cover, from the cover down to where the plateau begins, stays clear (percent of
     * its length {@code mh}): no blur and no darkening there (user 12-03, "플래토 위쪽 블러되는거 안고쳐짐": the mirror's
     * blur is the plateau's, it never spreads above it). 0 where no plateau lies on the mirror.
     */
    private int mirrorClearPct(float mh) {
        if (mh < 2f) return 0;
        // (user 12-03, "하단미러 실종": the clear stretch followed the card while it moved (it opens and folds back by
        // itself every few seconds), a new mirror key every frame of it; the single blur thread queued a full-size build
        // for each and the mirror for the place it came to rest waited behind them all, so none showed. While the card
        // or the stage moves, the last clear stretch stays)
        boolean moving = (foldAnim != null && foldAnim.isRunning()) || stageMoving() || livePanelPx > 0;
        if (moving && lastClearMh == Math.round(mh)) return lastClearPct;
        int pct = mirrorClearPctNow(mh);
        lastClearPct = pct;
        lastClearMh = Math.round(mh);
        return pct;
    }
    private int lastClearPct, lastClearMh = -1;

    /**
     * (user 12-03 01:45, "정확히는 cider에 맞추면": the bottom mirror starts blurring at the cover's edge as Cider's does,
     * a short sharp start fading into the blur, not clear all the way down to the plateau)
     */
    static final boolean MIRROR_CLEAR_TO_PLATEAU = false;

    private int mirrorClearPctNow(float mh) {
        if (!MIRROR_CLEAR_TO_PLATEAU) return 0;
        float top = -1f;
        if (fullBleed && cardPref && !land) top = titleBigY - Ui.dpf(sideCardPadTop());
        else if (wide && cardW > 0f && cardX < art.right && cardX + cardW > art.left && cardY > art.bottom) top = cardY;
        if (top <= art.bottom) return 0;
        // (in 4% steps: a layout a few px off reuses the mirrors it has)
        return Math.min(88, Math.round((top - art.bottom) / mh * 25f) * 4);
    }

    /** {@link #immKey} for a given blur (Pregen makes liked songs' mirrors ahead, off any player). */
    static int mirrorKey(float aw, float ah, float mh, float immBgBlur, boolean up) { return mirrorKey(aw, ah, mh, immBgBlur, up, 0); }

    static int mirrorKey(float aw, float ah, float mh, float immBgBlur, boolean up, int clearPct) {
        int[] k = {Math.round(aw), Math.round(ah), Math.round(mh), Math.round(immBgBlur), up ? 1 : 0,
                // (the bottom's blur share: mirrors kept on disk from before it changed are not used)
                Math.round(IMM_BOTTOM_BLUR_SHARE * 100), Math.round(IMM_TOP_BLUR_SHARE * 100), MIRROR_LOOK, Math.round(IMM_DARK_END * 100)};
        if (clearPct == 0) return java.util.Arrays.hashCode(k);
        int[] k2 = java.util.Arrays.copyOf(k, k.length + 1);
        k2[k.length] = clearPct;
        return java.util.Arrays.hashCode(k2);
    }

    private void putStrips(Bitmap cover, int key, boolean up, Bitmap[] s) {
        Imm m = immOf(cover);
        m.strips.put(key, s);
        if (up) m.lastUp = s; else m.lastDown = s;
        immBuilds++;
        // (the playing cover's reflection, under the names the player has always used for it)
        if (!up && cover == artBmp) { reflBmp = s[0]; reflFor = cover; reflBuilds++; }
    }

    /** True when {@code cover}'s strips for these slots are there (asked for when not). */
    private boolean immHas(Bitmap cover, float aw, float ah, float mh, boolean up) {
        if (cover == null || cover.isRecycled() || aw < 2f || ah < 2f || mh < 2f) return true;
        immStrips(cover, aw, ah, mh, up);
        return immOf(cover).strips.containsKey(immKey(aw, ah, mh, up, up ? 0 : mirrorClearPct(mh)));
    }

    /** The full-bleed player's mirrors for {@code cover} in the layout's slots are ready (asked for when not). */
    private boolean immMirrorsReady(Bitmap cover) {
        if (!IMMERSIVE || getVisibility() != VISIBLE || mode >= 0.99f || reflTarget <= 0.5f || immReflA <= 0.004f) return true;
        if (artBig.width() <= 1f || artBig.height() <= 1f) return true;
        float aw = artBig.width(), ah = artBig.height();
        boolean ready = immHas(cover, aw, ah, Math.max(0f, (getHeight() - artBig.bottom) * immReflH), false);
        // (the mirror above the cover is the cover itself turned over since 2026-12-02 (Cider): nothing to wait for; its
        // strip build was what held every song change before the cross-fade, CI "then the cross-fade starts")
        return ready;
    }

    /** The top mirror blurs to this share of the full blur at the window's top edge, and darkens by this much there. */
    static final float IMM_TOP_BLUR_SHARE = 1.2f, IMM_TOP_DARK_END = 0.35f;
    /** Bumped when the mirrors' look changes: mirrors kept on disk from an older look are not used. */
    static final int MIRROR_LOOK = 7;
    /**
     * How much of the background's blur the bottom mirror reaches at its far end (user 2026-12-01, Fold: "미러 이상함", the
     * bottom reflection blurred too heavily: it stays readable as the cover's mirror further down).
     */
    /** The wide card's margin from its column's edges (upright split) and its content's inset inside it. */
    static final float CARD_SIDE_DP = 16f, CARD_IN_DP = 12f;
    /**
     * (user 2026-12-02, "플래토 여유가 아예 없어지면 안돼지 떠 있어야지") The plateau floats: where it is as wide as the
     * cover it keeps this much from the cover's edges on each side (was 0 since "플래토 작음", 16 before that).
     */
    static final float PLATEAU_FLOAT_DP = 8f;
    // (user 2026-12-01, "이건 미러하니까 보기 좀 그런데": 0.55 left a person's shapes readable; the mirror is colour and light)
    // (user 2026-12-02, "이렇게 자연스럽게 만들어": with the rows one for one (no stretch) the far end has the cover's finer
    // rows; a little more blur there keeps it the even wash it was)
    // (user 12-03, next to Cider's screen, "아래 블러 강도": past the clear stretch the mirror blurs more and goes darker,
    // an even dark wash under the controls as Cider's)
    static final float IMM_BOTTOM_BLUR_SHARE = 2.6f;
    /** The bottom mirror darkens by this much at its far end (the title and controls sit on it). */
    static final float IMM_DARK_END = 0.7f;

    /**
     * A mirror of the cover ({@code aw} x {@code ah} on screen, centre-cropped) {@code mh} long, counted from the edge it
     * hangs off (row 0 at the edge): the cover's bottom rows mirrored down, or with {@code fromTop} its top rows mirrored
     * up. Two bitmaps: the whole length 120px across, blurred more and more along it (user 2026-12-01: a slow, even
     * curve from sharp at the edge to the full blur at the far end, not blurred only in the middle) and darkening by up
     * to {@code darkEnd}; and its first {@link #SHARP_SHARE} at about a pixel per dp, sharp, fading out along the same
     * curve.
     */
    private static Bitmap[] mirrorStrips(Bitmap cover, float aw, float ah, float mh, boolean fromTop, float blurShare, float darkEnd,
            float immBgBlur) {
        return mirrorStrips(cover, aw, ah, mh, fromTop, blurShare, darkEnd, immBgBlur, 0f);
    }

    /** Share of each mirror's length kept clear before its blur begins (see mirrorClearPct): the sharp strip's share by bitmap. */
    private static final java.util.Map<Bitmap, Float> SHARP_SHARE_OF = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** How much of the mirror's length {@code sharp} (the second strip) covers. */
    static float sharpShare(Bitmap sharp) {
        Float f = sharp == null ? null : SHARP_SHARE_OF.get(sharp);
        return f != null ? f : SHARP_SHARE;
    }
    static float sharpShareFor(float clear) {
        clear = Ui.clamp(clear, 0f, 0.9f);
        return clear <= 0f ? SHARP_SHARE : Math.min(1f, clear + SHARP_SHARE * (1f - clear));
    }
    /** Where the blur curve is at {@code t} of the length when the first {@code clear} of it stays clear. */
    private static float clearCurve(float t, float clear) {
        return blurCurve(clear <= 0f ? t : Math.max(0f, (t - clear) / Math.max(0.05f, 1f - clear)));
    }

    private static Bitmap[] mirrorStrips(Bitmap cover, float aw, float ah, float mh, boolean fromTop, float blurShare, float darkEnd,
            float immBgBlur, float clear) {
        clear = Ui.clamp(clear, 0f, 0.9f);
        // (the sharp strip, at the screen's own resolution, runs over the clear part and on past it by SHARP_SHARE of the rest)
        final float ss = sharpShareFor(clear);
        Matrix immM = new Matrix();   // (on the blur thread: not the one the draws use)
        int bw = cover.getWidth(), bh = cover.getHeight();
        float s = Math.max(aw / bw, ah / bh);
        float cw = aw / s, ch = ah / s, cl = (bw - cw) / 2f, ct = (bh - ch) / 2f, cb = (bh + ch) / 2f;
        // as many of the cover's rows as the mirror is long (1:1), all of them at most (then drawn a little stretched)
        // (user 2026-12-01, "이건 미러하니까 보기 좀 그런데": stretched, so no shapes read)
        float rows = Math.min(ch, mh / s / MIRROR_STRETCH);
        // (user 2026-12-02, "이렇게 자연스럽게 만들어": 160 across, the long strip was visibly coarser than the sharp start
        // where one handed over to the other, but a wider one bends at every source pixel when scaled up (CI 1035d38:
        // kinks in the smooth test); with the slower blur the hand-over is soft enough at 160)
        int outW = 160, outH = Math.max(4, Math.round(outW * mh / aw));
        Bitmap small = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(small);
        immM.reset();
        immM.postTranslate(-cl, fromTop ? -ct : -cb);
        immM.postScale(outW / cw, (fromTop ? 1f : -1f) * outH / rows);
        cv.drawBitmap(cover, immM, new Paint(Paint.FILTER_BITMAP_FLAG));
        int[] px = new int[outW * outH];
        small.getPixels(px, 0, outW, 0, 0, outW, outH);
        float pxDp = aw / outW / Ui.density;                       // dp per pixel of it
        float rMax = Math.max(1f, immBgBlur * blurShare / Math.max(0.1f, pxDp));
        float[] r = new float[outH];
        for (int y = 0; y < outH; y++) r[y] = rMax * clearCurve(y / (float) Math.max(1, outH - 1), clear);
        px = Blur.progressive(px, outW, outH, r);
        for (int y = 0; y < outH; y++) {
            float t = y / (float) Math.max(1, outH - 1);
            float d = 1f - darkEnd * clearCurve(t, clear);
            int row = y * outW;
            for (int x = 0; x < outW; x++) {
                int c = px[row + x];
                px[row + x] = 0xFF000000 | (Math.round(((c >> 16) & 0xFF) * d) << 16) | (Math.round(((c >> 8) & 0xFF) * d) << 8)
                        | Math.round((c & 0xFF) * d);
            }
        }
        Blur.dither(px, outW);
        small.setPixels(px, 0, outW, 0, 0, outW, outH);
        // the sharp start: the first SHARP_SHARE of it, a pixel per dp, fading out as the blur comes in
        float sharpH = mh * ss;
        // (user 2026-12-01, "전체화면 이음매들 눈에 안띄게": at a pixel per dp the sharp start was softer than the cover
        // it hangs off, so its first rows stood apart from the cover's last; at the screen's own resolution (up to
        // 1440px across) they continue it)
        int sw = Math.max(8, Math.min(1440, Math.round(aw))), sh = Math.max(2, Math.round(sw * sharpH / aw));
        Bitmap sharp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        Canvas sc = new Canvas(sharp);
        immM.reset();
        immM.postTranslate(-cl, fromTop ? -ct : -cb);
        immM.postScale(sw / cw, (fromTop ? 1f : -1f) * sh / (rows * ss));
        sc.drawBitmap(cover, immM, new Paint(Paint.FILTER_BITMAP_FLAG));
        // (user 2026-12-01, "미러 구현에 좀 더 공을 들여봐"): the sharp start follows the same blur and darkening curve at
        // its own resolution, so where it fades into the long one both are equally soft (no sharp copy ghosting over a
        // blurred one, no step where one hands over to the other)
        {
            int[] sp = new int[sw * sh];
            sharp.getPixels(sp, 0, sw, 0, 0, sw, sh);
            float sDp = aw / sw / Ui.density;
            float sMax = Math.max(0f, immBgBlur * blurShare / Math.max(0.1f, sDp));
            float[] sr = new float[sh];
            for (int y = 0; y < sh; y++) sr[y] = sMax * clearCurve(ss * y / (float) Math.max(1, sh - 1), clear);
            sp = Blur.progressive(sp, sw, sh, sr);
            for (int y = 0; y < sh; y++) {
                float d = 1f - darkEnd * clearCurve(ss * y / (float) Math.max(1, sh - 1), clear);
                int row = y * sw;
                for (int x = 0; x < sw; x++) {
                    int cc = sp[row + x];
                    sp[row + x] = (cc & 0xFF000000) | (Math.round(((cc >> 16) & 0xFF) * d) << 16) | (Math.round(((cc >> 8) & 0xFF) * d) << 8)
                            | Math.round((cc & 0xFF) * d);
                }
            }
            Blur.dither(sp, sw);
            sharp.setPixels(sp, 0, sw, 0, 0, sw, sh);
        }
        int n = 17;
        int[] fade = new int[n];
        float[] at = new float[n];
        // (whole over the part that is not blurred yet, BLUR_HOLD of the length, so it stays as sharp as the cover there)
        // (with a clear part: whole over it and over SHARP_HOLD of the rest of the sharp strip)
        float hold = clear <= 0f ? SHARP_HOLD : (clear + SHARP_HOLD * SHARP_SHARE * (1f - clear)) / ss;
        for (int i = 0; i < n; i++) {
            float u = i / (float) (n - 1);
            at[i] = u;
            // 1 - smoothstep: gone where the blur (at SHARP_SHARE of the length) has become plain to see
            float v = Math.max(0f, (u - hold) / (1f - hold));
            float k = 1f - v * v * (3f - 2f * v);
            fade[i] = Ui.alpha(0xFF000000, k);
        }
        Paint mask = new Paint();
        mask.setShader(new LinearGradient(0, 0, 0, sh, fade, at, Shader.TileMode.CLAMP));
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        sc.drawRect(0, 0, sw, sh, mask);
        if (clear > 0f) SHARP_SHARE_OF.put(sharp, ss);
        return new Bitmap[]{small, sharp};
    }

    /** How far the blur (and the darkening) has come at {@code t} of the mirror's length: fast at first, then levelling off. */
    static float blurCurve(float t) {
        t = Math.max(0f, Math.min(1f, t));
        // (user 2026-12-01, "이건 미러하니까 보기 좀 그런데": the blur comes in fast past the first dp at the edge, so the
        // mirror reads as colour and light, not as the cover's picture upside down)
        // (user 2026-12-01, "자연스러움이 너무 없어": 1-(1-t)^3 blurred so fast that the cover's edge read as a line;
        // 1-(1-t)^2 keeps the first stretch close to the cover while the far end still melts)
        // (U1 4.2: as sharp as the cover for its first few dp: the blur starts after BLUR_HOLD of the length)
        t = Math.max(0f, (t - BLUR_HOLD) / (1f - BLUR_HOLD));
        // (user 2026-12-02, comparing with another player, "이렇게 자연스럽게 만들어": the blur came in fast and read as a
        // soft band pasted under a short sharp strip; it now starts gently and grows along the mirror (a smoothstep),
        // so the cover runs on into its mirror and melts away further down; whole by 80% of the length, so the far end is
        // the even blur it was, with a little of the old fast curve in it so it never stands still near the edge)
        // (user 2026-12-03 00:55 KST, "아니 가려져..", the phone's mirror next to Cider's: about 100dp under the cover the
        // mirror was already a milky fog, so the stretch down to the plateau, where the lyric preview sits, showed no
        // mirror at all; the blur now waits through the first BLUR_WAIT of the length (the part above the plateau on a
        // phone) and grows over the rest, a small even share keeping it from standing still near the edge)
        // (a hard wait left the sharpness flat there, rippling with the cover's rows (CI f756d63): a smootherstep from
        // the edge instead, near flat over that first stretch (a tenth of the blur by BLUR_WAIT) but always growing)
        // (CI ed85f82, 43dba4e: any curve flat at the edge let the sharpness rise a little row to row there; the curve
        // from before 0.5.2 (a smoothstep plus a tenth of the fast curve), only reaching its whole a little further down)
        float u = Math.min(1f, t / BLUR_FULL_AT), q = 1f - u;
        return (1f - BLUR_EVEN) * u * u * (3f - 2f * u) + BLUR_EVEN * (1f - q * q);
    }
    // (user 2026-12-02, "미러 블러 관해서 지금 너무 떠서 이어진다는 느낌은 아님": a short sharp stretch then the blur at
    // once read as a separate thing under the cover; the sharp start is twice as long and the blur waits a little longer,
    // so the cover runs on into its mirror and softens along it)
    // (user 2026-12-02, "이렇게 자연스럽게 만들어": the gentle curve is near flat at the edge by itself, so the blur no
    // longer waits; a held stretch left the sharpness flat there, rippling with the cover's rows)
    static final float BLUR_HOLD = 0f;
    /** The mirror's blur grows from this share of its length, whole by {@link #BLUR_FULL_AT}; plus an even share. */
    static final float BLUR_WAIT = 0.2f, BLUR_FULL_AT = 0.9f, BLUR_EVEN = 0.1f;
    /** The sharp start stays whole over this share of its length before fading into the long strip. */
    static final float SHARP_HOLD = 0.2f;

    /** Share of the reflection's length that starts sharp (fading into the blurred one). */
    // (user 2026-12-02, "이렇게 자연스럽게 만들어": with the slower blur the sharp start covers twice the length, so the
    // fine detail is drawn at the screen's resolution for as long as it can be seen)
    // (CI e3d7990: twice as long, the sharp start took so long to build that a song change waited for it; back to 0.2,
    // the slower blur keeps the hand-over soft)
    static final float SHARP_SHARE = 0.2f;

    /**
     * Under the cover: the background over the whole player (the old one under the new one). User brief 2026-12-02
     * (Samsung Music-style background): {@link MusicBackgroundEffect}'s three layers, the cover blurred, the cover's
     * colours as several radial glows, and a tint worked out for each cover, in place of the plain blurred cover and the
     * black darkening. Until a cover's background is made (off the UI thread; a new song waits for it like its mirrors),
     * the plain blurred cover and darkening are drawn for it. The sharp cover and its mirrors are drawn over this,
     * untouched.
     */
    private void drawImmersiveBack(Canvas c, float k) {
        int clip = c.save();
        c.clipRect(rect);
        try { drawImmersiveBack0(c, k); } finally { c.restoreToCount(clip); }
    }

    private final RectF fxWindow = new RectF();

    /**
     * Where the album background is laid out: the player's rect, or on a split window the whole window, whatever part of
     * it the player covers (user 12-03, "전체화면으로 펼칠때 뭔가 색 바뀌는 효과 이거 없애줘 부자연 스러워": the side panel's
     * background, made for its narrow size, was stretched over the widening player and then made again for the whole
     * window, its glows and tint jumping as it went in; now the same background is only uncovered as the player widens).
     */
    private RectF fxRect() {
        if (tabletWindow() && getWidth() > 1 && getHeight() > 1) { fxWindow.set(0, 0, getWidth(), getHeight()); return fxWindow; }
        return rect;
    }

    private void drawImmersiveBack0(Canvas c, float k) {
        RectF rect = fxRect();
        boolean fading = prevBmp != null && swap < 1f;
        BackgroundState now = fxState(artBmp), was = fading ? fxState(prevBmp) : null;
        if (now == null) {
            if (fading) { if (was != null) bgFx.draw(c, rect, was, k); else drawImmBg(c, prevBmp, k); }
            drawImmBg(c, artBmp, fading ? k * swap : k);
            pourCover(c, k);
            drawImmDark(c, fading && was != null ? k * swap : k);
        } else {
            if (fading) { if (was != null) bgFx.drawLayers(c, rect, was, k); else { drawImmBg(c, prevBmp, k); drawImmDark(c, k * (1f - swap)); } }
            bgFx.drawLayers(c, rect, now, fading ? k * swap : k);
            pourCover(c, k);
            // (one tint, blended between the two songs' while they cross-fade: the darkening never doubles mid-way)
            if (fading && was != null) bgFx.drawTint(c, rect, was, now, swap, k);
            else bgFx.drawTint(c, rect, null, now, 1f, fading ? k * swap : k);
        }
        // (user 2026-12-01, "hires 무지개 복구": over the darkening, not under it, so the rainbow reads again)
        drawImmHiRes(c, k);
    }

    private final RectF wholeRect = new RectF();

    /** The album background (blur, glows and tint) stretched over the whole player, whatever {@link #rect} is now. */
    private void drawImmersiveBackWhole(Canvas c) {
        BackgroundState s = fxState(artBmp);
        wholeRect.set(0, 0, getWidth(), getHeight());
        if (s == null || wholeRect.width() < 2f) { drawImmersiveBack(c, 1f); return; }
        bgFx.drawLayers(c, wholeRect, s, 1f);
        bgFx.drawTint(c, wholeRect, null, s, 1f, 1f);
    }

    /**
     * (user 2026-12-02, "가사의 배경 블러를 끼얹기로 했는데 딱히 없는듯") The phone's lyrics / queue page: the cover page
     * itself, the cover and its mirror, blurred over the album background and under its darkening, coming in as the
     * page opens, so the cover is still seen behind the lines and they keep their contrast.
     */
    private void pourCover(Canvas c, float k) {
        if (fullBleed && !wide) drawPouredCover(c, k * Ui.clamp(mode, 0f, 1f));
    }

    // ---- MusicBackgroundEffect (user brief 2026-12-02): blur + multi-radial glow + tint behind the player ----
    private final MusicBackgroundRenderer bgFx = new MusicBackgroundRenderer();
    /** Backgrounds made so far for this player (tests: once per cover and size, never per frame). */
    int fxAsks;

    /**
     * The background of {@code cover} for the player's size now: asked for (once) when missing; until it is there,
     * the one made for another size (stretched to fit) or null. Made off the UI thread (at once with
     * {@link #inlineBuilds}); a cover no longer kept is skipped.
     */
    BackgroundState fxState(Bitmap cover) {
        if (cover == null || cover.isRecycled()) return null;
        RectF fr = fxRect();
        int w = Math.round(fr.width()), h = Math.round(fr.height());
        Imm m = immOf(cover);
        if (w < 2 || h < 2) return m.fx;
        boolean dark = Ui.dark;
        if (m.fx != null && m.fxW == w && m.fxH == h && m.fxDark == dark) return m.fx;
        // (user 2026-12-03, a recording of the panel opening and closing: "버벅이고 유동감 부족. 사진같은건 이동해두 되잖아":
        // the player's rect changes size every frame while it opens, closes, drags or changes stage, and each new size
        // asked for a background of its own; in motion the one there is is stretched over the rect as it moves, and the
        // right size is asked for once it rests)
        if (m.fx != null && m.fxDark == dark && inMotion()) return m.fx;
        String ask = w + "x" + h + (dark ? "d" : "l");
        if (ask.equals(m.fxAsk)) return m.fx;
        m.fxAsk = ask;
        fxAsks++;
        String song = cover == artBmp ? artTrackId : null;
        MusicBackgroundEffect.inline = inlineBuilds;
        boolean[] now = {true};
        MusicBackgroundEffect.request(song, cover, w, h, Ui.density, dark, s -> {
            Imm mm = imm.get(cover);
            if (s == null || mm == null || !ask.equals(mm.fxAsk)) return;
            mm.fx = s; mm.fxW = w; mm.fxH = h; mm.fxDark = dark;
            if (now[0]) return;   // (made at once, inside this call: drawn by it)
            invalidate();
            swapWhenReady();
        }, () -> immLive.contains(cover));
        now[0] = false;
        return m.fx;
    }

    /** {@code cover}'s background for the size now is there (a new song's cross-fade waits for it, as for its mirrors). */
    private boolean fxReady(Bitmap cover) {
        if (!IMMERSIVE || cover == null || rect.width() < 2f || rect.height() < 2f) return true;
        BackgroundState s = fxState(cover);
        Imm m = imm.get(cover);
        RectF fr = fxRect();
        return s != null && m != null && m.fxW == Math.round(fr.width()) && m.fxH == Math.round(fr.height());
    }

    /**
     * User 2026-12-01 ("hi-res 화면 ... 덜 화려해진"): the blurred-cover background had replaced the moving one, and with
     * it the spectrum wash, the light shafts and the Master aurora that a Hi-Res song (with the Hi-Res glow on) brought.
     * They come back over the blurred cover for those songs; an ordinary song keeps the plain blurred cover.
     */
    private void drawImmHiRes(Canvas c, float k) {
        if (k <= 0.01f || hiResTier <= AudioInfo.TIER_NONE || !AudioInfo.glowEnabled(getContext())) return;
        // (user 2026-12-01, the unfolded screen on its side: "배경 ... 너무 뜬금없고, 앨범까지 강한 블러": the full
        // window's background is the blurred cover alone; the Hi-Res colours stay on the badge)
        if (wide) return;
        // (user 2026-12-01, "가사 배경도 이거 그냥 강한 블러 주던가 하자": the phone's lyrics page too: the light streaks and
        // the spectrum wash go as the page turns to the lyrics)
        if (fullBleed) k *= 1f - Ui.clamp(mode, 0f, 1f);
        if (k <= 0.01f) return;
        int sc = c.saveLayerAlpha(rect.left, rect.top, rect.right, rect.bottom, (int) (255 * Ui.clamp(k, 0f, 1f)));
        c.clipRect(rect);
        drawPrismLight(c, bgClockMs() / 1000.0);
        c.restoreToCount(sc);
    }

    /** The same for one cover only (the song a swipe brings in). */
    private void drawImmersiveBack(Canvas c, float k, Bitmap cover) {
        BackgroundState s = fxState(cover);
        if (s != null) {
            int clip = c.save();
            c.clipRect(rect);
            try { bgFx.draw(c, fxRect(), s, k); } finally { c.restoreToCount(clip); }
            return;
        }
        drawImmBg(c, cover, k);
        drawImmDark(c, k);
    }

    /** v4: both sides the cover's two main colours (old and new cross-fading), then the phone's darkening. */
    private void drawSides(Canvas c, float k) {
        boolean fading = prevBmp != null && swap < 1f;
        if (fading) drawSideGradient(c, prevBmp, k);
        drawSideGradient(c, artBmp, fading ? k * swap : k);
        drawImmDark(c, k);
    }

    private final Paint sidePaint = new Paint(Paint.DITHER_FLAG);
    private static final int[] SIDE_MASK_COLS = new int[9];
    private static final float[] SIDE_MASK_POS = new float[9];
    static {
        for (int i = 0; i < 9; i++) {
            float t = i / 8f;
            SIDE_MASK_POS[i] = t;
            SIDE_MASK_COLS[i] = Ui.alpha(0xFF000000, t * t * (3f - 2f * t));
        }
    }

    /** Left column c1 → c2 top to bottom, right column c2 → c1, the two blended across the width along a smoothstep. */
    private void drawSideGradient(Canvas c, Bitmap cover, float a) {
        if (a <= 0.004f || cover == null || cover.isRecycled()) return;
        Imm m = immOf(cover);
        if (m.c1 == 0 && m.c2 == 0) {
            int[] two = twoColours(cover);
            m.c1 = two[0]; m.c2 = two[1];
        }
        float t = rect.top, b = rect.bottom;
        if (m.sideV == null || m.sideKeyT != t || m.sideKeyB != b) {
            m.sideKeyT = t; m.sideKeyB = b;
            m.sideV = new LinearGradient(0, t, 0, b, m.c1, m.c2, Shader.TileMode.CLAMP);
            m.sideV2 = new LinearGradient(0, t, 0, b, m.c2, m.c1, Shader.TileMode.CLAMP);
        }
        int al = (int) (255 * Ui.clamp(a, 0f, 1f));
        sidePaint.setShader(m.sideV);
        sidePaint.setAlpha(al);
        c.drawRect(rect, sidePaint);
        // the right column's gradient over it, coming in across the width
        LinearGradient mask = new LinearGradient(rect.left, 0, rect.right, 0, SIDE_MASK_COLS, SIDE_MASK_POS, Shader.TileMode.CLAMP);
        sidePaint.setShader(new android.graphics.ComposeShader(m.sideV2, mask, PorterDuff.Mode.DST_IN));
        c.drawRect(rect, sidePaint);
        sidePaint.setShader(null);
    }

    /**
     * The cover's two main colours (v4 mock-up): five clusters of a 48 x 48 copy, the biggest and most colourful first,
     * white / paper and near black held back; the second one clearly apart from the first (else a deeper shade of it).
     * Both made colourful enough (saturation at least 0.45 where there is colour) and neither too dark nor too light.
     */
    static int[] twoColours(Bitmap cover) {
        int n = 48;
        Bitmap sm;
        try { sm = Bitmap.createScaledBitmap(cover, n, n, true); } catch (Throwable t) { return new int[]{0xFF303038, 0xFF18181C}; }
        int[] px = new int[n * n];
        sm.getPixels(px, 0, n, 0, 0, n, n);
        if (sm != cover) sm.recycle();
        int k = 5;
        float[][] cent = new float[k][3];
        java.util.Random rnd = new java.util.Random(3);
        for (int i = 0; i < k; i++) {
            int p = px[rnd.nextInt(px.length)];
            cent[i][0] = (p >> 16) & 255; cent[i][1] = (p >> 8) & 255; cent[i][2] = p & 255;
        }
        int[] lab = new int[px.length];
        int[] cnt = new int[k];
        for (int it = 0; it < 20; it++) {
            float[][] sum = new float[k][3];
            java.util.Arrays.fill(cnt, 0);
            for (int j = 0; j < px.length; j++) {
                int p = px[j];
                float r = (p >> 16) & 255, g = (p >> 8) & 255, bl = p & 255;
                int best = 0; float bd = Float.MAX_VALUE;
                for (int i = 0; i < k; i++) {
                    float dr = r - cent[i][0], dg = g - cent[i][1], db = bl - cent[i][2];
                    float d = dr * dr + dg * dg + db * db;
                    if (d < bd) { bd = d; best = i; }
                }
                lab[j] = best; cnt[best]++;
                sum[best][0] += r; sum[best][1] += g; sum[best][2] += bl;
            }
            for (int i = 0; i < k; i++) if (cnt[i] > 0) for (int q = 0; q < 3; q++) cent[i][q] = sum[i][q] / cnt[i];
        }
        float[] score = new float[k];
        float[][] hsv = new float[k][3];
        for (int i = 0; i < k; i++) {
            android.graphics.Color.RGBToHSV(Math.round(cent[i][0]), Math.round(cent[i][1]), Math.round(cent[i][2]), hsv[i]);
            float ok = 1f;
            if (hsv[i][2] < 0.08f) ok = 0.3f;
            if (hsv[i][1] < 0.12f && hsv[i][2] > 0.85f) ok = 0.15f;
            score[i] = cnt[i] * (0.2f + hsv[i][1]) * ok;
        }
        Integer[] order = {0, 1, 2, 3, 4};
        java.util.Arrays.sort(order, (x, y) -> Float.compare(score[y], score[x]));
        int i1 = order[0], i2 = -1;
        for (int o = 1; o < k; o++) {
            int i = order[o];
            float dr = cent[i][0] - cent[i1][0], dg = cent[i][1] - cent[i1][1], db = cent[i][2] - cent[i1][2];
            if (Math.sqrt(dr * dr + dg * dg + db * db) > 70 && score[i] > 0.15f * score[i1]) { i2 = i; break; }
        }
        float[] h1 = hsv[i1].clone(), h2;
        if (i2 >= 0) h2 = hsv[i2].clone();
        else h2 = new float[]{(h1[0] + 14.4f) % 360f, Math.min(1f, h1[1] * 1.05f), h1[2] * 0.45f};
        return new int[]{sideColour(h1), sideColour(h2)};
    }

    private static int sideColour(float[] h) {
        float[] q = h.clone();
        if (q[1] > 0.12f) q[1] = Math.max(q[1], 0.45f);
        q[2] = Math.min(Math.max(q[2], 0.22f), 0.78f);
        return android.graphics.Color.HSVToColor(q);
    }

    /**
     * v4, user 2026-12-01 ("상하 미러는 커버 그대로 쓰고, 좌우로 반사하되 테두리부분만. 그후 앨범 주요컬러로 그라데이션 블러"): the
     * cover itself mirrored straight up to the top of the player and down to its foot, each melting out along its length;
     * at its sides only a thin border mirrored outward and melting out; beyond that the two-colour gradient. Fades with
     * stage 3.
     */
    private void drawWideMirrors(Canvas c, float k, float kV) {
        if (artBmp == null) return;
        // (user 12-03 20:33 KST, a recording of the split opening to the full screen and back: "왜 앨범커버 밑이 사이즈가
        // 달라지냐고. 걍 미러 붙인거 하나 통으로 움직이는거 아니야?": the full screen drew its own mirrors (the cover's
        // rows down to the window's foot, built for its size) and the split the stage's (built for the layout's slot, as
        // long as the cover is big), cross-fading over the change, so the picture under the cover changed length and blur
        // as it moved. One mirror now, above and below, the same as the split's and the phone's, drawn with the cover and
        // scaled with it: the stage draws it while it is up, this before)
        if (V4_UNIFIED && kV > 0.004f) { drawImmersiveTop(c, kV); drawImmersiveMirror(c, kV); }
        if (k <= 0.004f) return;
        boolean fading = prevBmp != null && swap < 1f;
        if (fading) drawV4Mirror(c, prevBmp, k * (1f - swap));
        drawV4Mirror(c, artBmp, fading ? k * swap : k);
    }

    private final android.graphics.Rect v4Src = new android.graphics.Rect();
    private final RectF v4Dst = new RectF();
    private final Paint v4Paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint v4Mask = new Paint();
    { v4Mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN)); }
    private LinearGradient v4Top, v4Bottom, v4Left, v4Right, v4SideL, v4SideR;
    private final RectF v4Key = new RectF(), v4RectKey = new RectF();

    /** The thin border mirrored at the cover's sides. */
    // (user 2026-12-01, "블러된 좌우 반사 좀 짧음. 그라데이션 더 자연스럽게": a fifth of the cover, up to 120dp, instead of
    // 6% up to 28dp)
    // (user 2026-12-02, "좌우 미러도 너무 티나고": a third of the cover, up to 200dp, so it melts over a longer run)
    // (user 12-03, 폴드 울트라 full screen, "상단바 좌우 아래미러 플래토 뒤 이상한 공간", picked "좌우는 흐린 커버 배경": the
    // cover's border stretched out sideways read as smears beside the cover, the status bar and behind the plateau; beside
    // the cover there is no side mirror any more, the album background (the cover deeply blurred) shows there)
    // (user 12-03 20:31 KST, the full screen's empty strips beside the cover, "좌측을 길게 반 잘라서 앨범에 붙은쪽에는
    // 미러를 해 / 가사 배경 만들듯이 그라데이션을 하고 연결부 블러를 넣어": the strip beside the cover is cut lengthwise
    // in half; the half against the cover is the cover's own columns mirrored (blurred more and more outward), the outer
    // half the blurred cover the lyrics stand on, and where they meet the mirror melts into it; the same on the right)
    private float v4SideW() {
        if (!V4_SIDE_MIRRORS) return 0f;
        float gap = Math.min(art.left - rect.left, rect.right - art.right);
        return gap < Ui.dpf(V4_SIDE_MIN_GAP_DP) ? 0f : gap * V4_SIDE_REACH;
    }
    static final boolean V4_SIDE_MIRRORS = true;
    /** The full screen's mirrors above and below are the stage's (drawImmTop / drawImmRefl), one picture in every layout. */
    static final boolean V4_UNIFIED = true;
    /** The side mirror's length, a share of the empty strip beside the cover: half of it and the melt past it. */
    static final float V4_SIDE_REACH = 0.62f;
    /** The side mirror's share (of its length) kept whole before it melts into the background: to ~a third of the strip. */
    static final float V4_SIDE_HOLD = 0.55f;
    /** No side mirror beside a cover with less room than this beside it. */
    static final float V4_SIDE_MIN_GAP_DP = 24f;
    private static final int[] SIDE_FADE_COLS = new int[10];
    private static final float[] SIDE_FADE_POS = new float[10];
    static {
        SIDE_FADE_COLS[0] = 0xFF000000; SIDE_FADE_POS[0] = 0f;
        for (int i = 0; i < 9; i++) {
            float t = i / 8f;
            SIDE_FADE_POS[i + 1] = V4_SIDE_HOLD + (1f - V4_SIDE_HOLD) * t;
            SIDE_FADE_COLS[i + 1] = Ui.alpha(0xFF000000, 1f - t * t * (3f - 2f * t));
        }
    }

    /** A small copy of the cover: drawn large it is the soft (blurred) side mirror. */
    private Bitmap v4SoftFor, v4Soft, v4SoftFor2, v4Soft2;
    private Bitmap v4Soft(Bitmap bm) {
        if (bm == v4SoftFor && v4Soft != null) return v4Soft;
        if (bm == v4SoftFor2 && v4Soft2 != null) return v4Soft2;
        Bitmap s;
        try {
            // (user 2026-12-01, "전체화면 이음매들": a plain 40px copy drawn large showed stair steps on diagonal edges;
            // blurred at 96px (radius 5px, about 12dp on the cover), it melts instead)
            s = Blur.soft(bm, 96, 5);
        } catch (Throwable t) { s = bm; }
        v4SoftFor2 = v4SoftFor; v4Soft2 = v4Soft;
        v4SoftFor = bm; v4Soft = s;
        return s;
    }

    /** A tiny copy of the cover (12px across): drawn large it is only the cover's colours and light. */
    private Bitmap v4WashFor, v4Wash;
    private Bitmap v4Wash(Bitmap bm) {
        if (bm == v4WashFor && v4Wash != null) return v4Wash;
        Bitmap s;
        try {
            // (averaged, not sampled: a sampled 12px copy of a striped cover kept stripes, uneven ones)
            s = Blur.downscale(bm, new android.graphics.Rect(0, 0, bm.getWidth(), bm.getHeight()), 12);
        } catch (Throwable t) { s = bm; }
        v4WashFor = bm; v4Wash = s;
        return s;
    }

    /** The cover's top or bottom edge band ({@link #MIRROR_BAND} of its height) averaged down to 12px across. */
    private Bitmap v4EdgeFor, v4EdgeTop, v4EdgeBot;
    static final float MIRROR_BAND = 0.06f;
    private Bitmap v4EdgeWash(Bitmap bm, boolean top) {
        if (bm != v4EdgeFor) { v4EdgeFor = bm; v4EdgeTop = null; v4EdgeBot = null; }
        Bitmap s = top ? v4EdgeTop : v4EdgeBot;
        if (s != null) return s;
        int bw = bm.getWidth(), bh = bm.getHeight(), band = Math.max(1, Math.round(bh * MIRROR_BAND));
        try {
            s = Blur.downscale(bm, top ? new android.graphics.Rect(0, 0, bw, band) : new android.graphics.Rect(0, bh - band, bw, bh), 12);
        } catch (Throwable t) { s = v4Wash(bm); }
        if (top) v4EdgeTop = s; else v4EdgeBot = s;
        return s;
    }

    private void v4Masks() {
        if (v4Top != null && v4Key.equals(art) && v4RectKey.equals(rect)) return;
        v4Key.set(art); v4RectKey.set(rect);
        float L = art.left, T = art.top, R = art.right, B = art.bottom, sw = Math.max(1f, v4SideW());
        v4Top = new LinearGradient(0, T, 0, Math.min(T - 1f, T - (T - rect.top) * MIRROR_FADE_K), SMOOTH_FADE_COLS, SMOOTH_FADE_POS, Shader.TileMode.CLAMP);
        v4Bottom = new LinearGradient(0, B, 0, Math.max(B + 1f, B + (rect.bottom - B) * MIRROR_FADE_K), SMOOTH_FADE_COLS, SMOOTH_FADE_POS, Shader.TileMode.CLAMP);
        v4Left = new LinearGradient(L, 0, L - sw, 0, SIDE_FADE_COLS, SIDE_FADE_POS, Shader.TileMode.CLAMP);
        v4Right = new LinearGradient(R, 0, R + sw, 0, SIDE_FADE_COLS, SIDE_FADE_POS, Shader.TileMode.CLAMP);
        // (the mirrors above and below melt into the sides the same way, so their corners have no edge either)
        v4SideL = new LinearGradient(L + sw, 0, L - sw, 0, SMOOTH_FADE_COLS, SMOOTH_FADE_POS, Shader.TileMode.CLAMP);
        v4SideR = new LinearGradient(R - sw, 0, R + sw, 0, SMOOTH_FADE_COLS, SMOOTH_FADE_POS, Shader.TileMode.CLAMP);
    }

    /** drawV4Fill: the rows the side mirrors run beside (NaN: the cover's own). */
    private float v4SideT = Float.NaN, v4SideB = Float.NaN;

    private void drawV4Mirror(Canvas c, Bitmap bm, float a) {
        if (bm == null || bm.isRecycled() || a <= 0.004f || art.width() < 2f || art.height() < 2f) return;
        v4Masks();
        // (user 2026-12-01, "전체화면 이음매들 눈에 안띄게": the mirrors start half a pixel inside the cover (they are drawn
        // after it, the cover's own edge row mirrored), so no line of background shows at its fractional edges)
        float L = art.left, T = art.top + 0.5f, R = art.right, B = art.bottom - 0.5f;
        float w = art.width(), h = art.height(), sw = v4SideW();
        int bw = bm.getWidth(), bh = bm.getHeight(), al = Math.round(255 * Ui.clamp(a, 0f, 1f));
        // above: the cover's top rows, flipped
        float th = Math.min(T - rect.top, h);
        if (V4_UNIFIED) {
            // (the stage's mirrors are drawn instead (drawWideMirrors); the sides run beside them)
            th = T - rect.top;
            // (user 12-03 20:43, a screenshot: the sides stopped where the mirror below was cut short, a box under the
            // plateau with hard edges; beside the mirror below they run on to the window's foot, melting out as it does)
            float bh2 = Math.min(rect.bottom - B, h);
            drawV4Sides(c, bm, w, h, sw, al, T, B, th, bh2);
            v4Mask.setShader(null);
            return;
        }
        if (th >= 1f) {
            int sc = c.saveLayerAlpha(L - sw, T - th, R + sw, T, al);
            int sv = c.save();
            c.scale(1f, -1f, 0f, T);
            drawV4Flip(c, bm, true, L, T, R, th, h);
            c.restoreToCount(sv);
            // (user 2026-12-03, "동그라미 미러 어색함": the mirror above was faded across the cover's edges over the side
            // mirror's own flip, and the corners faded out towards the top while the cover turned over above it (the
            // sharp one, drawImmTop) runs to the top whole, so the corners looked cut off with a light glow in them; the
            // mirror above is whole up to the cover's edges and the corners beside it run up whole, see drawV4Side)
            v4Mask.setShader(v4Top); c.drawRect(L, T - th, R, T, v4Mask);
            c.restoreToCount(sc);
        }
        // below: the cover's bottom rows, flipped, down to the player's foot (behind the card)
        float bh2 = Math.min(rect.bottom - B, h);
        if (bh2 >= 1f) {
            int sc = c.saveLayerAlpha(L - sw, B, R + sw, B + bh2, al);
            // (user 2026-12-02, unfolded Fold full screen: "아래쪽 미러가 이상한건 그대로네": the edge band's 12px wash
            // stretched down read as streaks; the full screen's mirror below is the cover's own rows, blurred more and
            // more along it, as the phone's and the split's are (mirrorStrips); the wash only until those are built)
            Bitmap[] st = immStrips(bm, w, h, bh2, false);
            if (st != null) {
                drawStretched(c, st[0], L, B, R, B + bh2, 1f);
                if (st[1] != null) drawStretched(c, st[1], L, B, R, B + bh2 * sharpShare(st[1]), 1f);
            } else {
                int sv = c.save();
                c.scale(1f, -1f, 0f, B);
                drawV4Flip(c, bm, false, L, B, R, bh2, h);
                c.restoreToCount(sv);
            }
            // (user 2026-12-03 00:57 KST, the 폴드 울트라's full window, "동그라미 미러 어색함": the mirror below was faded out
            // across the cover's edge and its edge column stretched out sideways under the side mirror's own flip, two
            // layers half there each, so a step ran along the cover's foot beside the plateau and a column edge down from
            // the cover's corner; below the cover it is whole up to the cover's edges, and the corners are blended in
            // drawV4Corners)
            v4Mask.setShader(v4Bottom); c.drawRect(L - sw, B, R + sw, B + bh2, v4Mask);
            c.restoreToCount(sc);
        }
        drawV4Sides(c, bm, w, h, sw, al, T, B, th, bh2);
        v4Mask.setShader(null);
        // (user 2026-12-03: the mirrors stay; only under the cover, where the turned-over picture looks wrong, the
        // extended cover lies over them and melts into them)
        drawFillBelow(c, bm, a);
    }

    /** The side mirrors and the corners at the cover's foot (drawV4Mirror), beside the mirrors above ({@code th}) and below ({@code bh2}). */
    private void drawV4Sides(Canvas c, Bitmap bm, float w, float h, float sw, int al, float T, float B, float th, float bh2) {
        float L = art.left, R = art.right;
        // the sides (user 2026-12-01, "앨범커버에만 먹힌 좌우 블러를 모두 먹이기"): the cover's border softened and mirrored
        // outward over the whole height, beside the cover and beside its mirrors above and below, melting into the
        // blurred background
        if (sw >= 1f) {
            float top = T - Math.max(0f, th), bot = B + Math.max(0f, bh2);
            // (user 12-03, "좌우 미러가 확장 기준이 아님": where the cover is extended to 3:4, the side mirrors are the
            // extended picture's columns, beside it from its top to its foot, and the corners sit at its foot)
            Bitmap side = bm;
            float footB = B;
            Bitmap ext = coverFill(bm, true);
            if (ext != null && fillBottomU > 0) {
                placeFill(ext);
                float fb = Math.min(bot, Math.min(fillDst.bottom, art.bottom + art.width() / 3f));
                if (fb > B + 1f) {
                    side = ext;
                    footB = fb - 0.5f;
                    v4SideT = T;
                    v4SideB = footB;
                }
            }
            Bitmap soft = v4Soft(side);
            v4SideCover = side;
            try {
                drawV4Side(c, soft, true, sw, top, bot, th, bh2, al);
                drawV4Side(c, soft, false, sw, top, bot, th, bh2, al);
            } finally { v4SideT = Float.NaN; v4SideB = Float.NaN; }
            float bh3 = bot - footB;
            // (V4_UNIFIED: the sides turned down below the cover's foot reach the window's foot; no corner pieces, which
            // ended in a hard top edge beside the plateau)
            if (bh3 >= 1f && !V4_UNIFIED) {
                Bitmap[] st = immStrips(bm, w, h, bh2, false);
                Bitmap low = st != null ? st[0] : null;
                drawV4Corner(c, low, true, L, footB, sw, bh3, al);
                drawV4Corner(c, low, false, R, footB, sw, bh3, al);
            }
        }
    }

    /**
     * A bottom corner beside the cover's foot (user 2026-12-03, "동그라미 미러 어색함"): the side mirror turned down
     * (drawn by drawV4Side) along the cover's foot, the mirror below's edge column stretched out sideways along the
     * cover's edge, and between the two a blend by angle about the corner, so each meets the one beside it unchanged
     * and no step or column edge shows; it melts outward and downward as the sides do.
     */
    private void drawV4Corner(Canvas c, Bitmap low, boolean left, float edge, float B, float sw, float bh2, int al) {
        if (low == null || low.isRecycled() || sw < 1f || bh2 < 1f) return;
        // (a pixel under the mirror below at the cover's edge: at a fractional edge both covered half of that column
        // and a faint line ran down from the cover's corner, user 12-03 screenshot)
        float x0 = left ? edge - sw : edge - 1f, x1 = left ? edge + 1f : edge + sw;
        int sc = c.saveLayerAlpha(x0, B, x1, B + bh2, al);
        int bw = low.getWidth(), bh = low.getHeight();
        reflPaint.setAlpha(255);
        if (left) reflSrc.set(0, 0, 1, bh); else reflSrc.set(bw - 1, 0, bw, bh);
        stretchDst.set(x0, B, x1, B + bh2);
        c.drawBitmap(low, reflSrc, stretchDst, reflPaint);
        // straight down from the corner (along the cover's edge): all of it; straight out (along the foot): none
        // (SweepGradient: 0° points right, angles grow clockwise, so straight down is 90°)
        float a0 = left ? 90f : 0f;
        int[] cols = new int[9];
        float[] pos = new float[9];
        for (int i = 0; i <= 8; i++) {
            // (u runs over the quarter clockwise: left 90° down → 180° out, right 0° out → 90° down)
            float u = i / 8f, sm = u * u * (3f - 2f * u);
            cols[i] = Ui.alpha(0xFF000000, left ? 1f - sm : sm);
            pos[i] = (a0 + 90f * u) / 360f;
        }
        // full circle stops: before / after the quarter take the end values
        int[] fc = new int[11];
        float[] fp = new float[11];
        fc[0] = cols[0]; fp[0] = 0f;
        System.arraycopy(cols, 0, fc, 1, 9); System.arraycopy(pos, 0, fp, 1, 9);
        fc[10] = cols[8]; fp[10] = 1f;
        if (fp[1] <= 0f) fp[1] = 0.0001f;
        if (fp[9] >= 1f) fp[9] = 0.9999f;
        v4Mask.setShader(new android.graphics.SweepGradient(edge, B, fc, fp));
        c.drawRect(x0, B, x1, B + bh2, v4Mask);
        v4Mask.setShader(left ? v4Left : v4Right); c.drawRect(x0, B, x1, B + bh2, v4Mask);
        v4Mask.setShader(v4Bottom); c.drawRect(x0, B, x1, B + bh2, v4Mask);
        v4Mask.setShader(null);
        c.restoreToCount(sc);
    }

    /**
     * User 2026-12-01 ("이건 미러하니까 보기 좀 그런데", a person's neck and chest upside down under the cover): a mirror
     * above / below the cover reads as colour and light, not as a picture. Only {@link #MIRROR_EDGE_DP} at the cover's
     * edge keep the sharp cover (fading out quickly); the rest is the soft cover, its rows stretched
     * {@link #MIRROR_STRETCH} times. Drawn in the flipped canvas: the edge is at {@code edge}, the mirror runs back
     * from it ({@code len} long) over the cover's own place.
     */
    private void drawV4Flip(Canvas c, Bitmap bm, boolean top, float L, float edge, float R, float len, float h) {
        // (user 2026-12-02, "전체화면 미러 이상함. 하단 미러 왜저래 좌우 미러도 너무 티나고": the wash of the whole cover's
        // bottom sixth brought the middle's colours (a red disc in a light frame: a brown band under a light frame, its
        // sides, mirrored from the frame, light: plain edges); the wash is made from the cover's edge band only, so the
        // mirror goes on in the edge's own colour, as the side mirrors do)
        Bitmap soft = v4EdgeWash(bm, top);
        int sbh = soft.getHeight(), sbw = soft.getWidth();
        v4Src.set(0, 0, sbw, sbh);
        if (top) v4Dst.set(L, edge, R, edge + len); else v4Dst.set(L, edge - len, R, edge);
        c.drawBitmap(soft, v4Src, v4Dst, v4Paint);
        float e = Math.min(len, Ui.dpf(MIRROR_EDGE_DP));
        if (e < 1f) return;
        int bw = bm.getWidth(), bh = bm.getHeight();
        int rows = Math.max(1, Math.round(bh * e / h));
        if (top) v4Src.set(0, 0, bw, rows); else v4Src.set(0, bh - rows, bw, bh);
        float a0 = top ? edge : edge - e, a1 = top ? edge + e : edge;
        int sc = c.saveLayer(L, a0, R, a1, null);
        v4Dst.set(L, a0, R, a1);
        c.drawBitmap(bm, v4Src, v4Dst, v4Paint);
        // (in the flipped canvas the edge is at {@code edge}: fully there at it, gone e away)
        v4Edge.setShader(new LinearGradient(0, edge, 0, top ? edge + e : edge - e, SMOOTH_FADE_COLS, SMOOTH_FADE_POS, Shader.TileMode.CLAMP));
        c.drawRect(L, a0, R, a1, v4Edge);
        v4Edge.setShader(null);
        c.restoreToCount(sc);
    }
    private final Paint v4Dark = new Paint();
    private LinearGradient v4DarkG;
    private float v4DarkB, v4DarkL;
    { v4Dark.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)); }
    private final Paint v4Edge = new Paint();
    { v4Edge.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN)); }

    /** {@code b}'s first and last columns stretched out {@code sw} beyond {@code l} and {@code r} (rows t to bt). */
    private void sideExtend(Canvas c, Bitmap b, float l, float t, float r, float bt, float sw) {
        if (b == null || b.isRecycled() || sw < 1f || bt - t < 0.5f) return;
        int bw = b.getWidth(), bh = b.getHeight();
        reflPaint.setAlpha(255);
        reflSrc.set(0, 0, 1, bh);
        stretchDst.set(l - sw, t, l + 0.5f, bt);
        c.drawBitmap(b, reflSrc, stretchDst, reflPaint);
        reflSrc.set(bw - 1, 0, bw, bh);
        stretchDst.set(r - 0.5f, t, r + sw, bt);
        c.drawBitmap(b, reflSrc, stretchDst, reflPaint);
    }

    /** The sharp start of a mirror under / over the cover (user 2026-12-01: colour and light, not a picture). */
    static final float MIRROR_EDGE_DP = 18f;
    /** The mirrors above / below fade out over this share of their room (user 2026-12-01: a faster fade). */
    static final float MIRROR_FADE_K = 0.7f;
    /** A mirror shows this many times fewer of the cover's rows than it is long (stretched: no recognisable shapes). */
    // (user 2026-12-02, comparing with another player, "이렇게 자연스럽게 만들어": the stretched rows read as streaks
    // smeared down from the cover's edge; the mirror is the cover's rows one for one, so it continues the cover)
    static final float MIRROR_STRETCH = 1f;

    /** One side of the v4 mirror: the soft cover's border flipped outward, beside the cover and its top / bottom mirrors. */
    private void drawV4Side(Canvas c, Bitmap soft, boolean left, float sw, float top, float bot, float th, float bh2, int al) {
        float L = art.left + 0.5f, R = art.right - 0.5f, T = art.top + 0.5f, B = art.bottom - 0.5f, w = art.width(), h = art.height();
        // (drawV4Fill: beside the whole filled cover, its top to its foot, not the cover's own rows)
        if (!Float.isNaN(v4SideT)) { T = v4SideT; B = v4SideB; h = B - T; }
        int bw = soft.getWidth(), bh = soft.getHeight();
        // (the strip mirrored is the cover's border only, at most 12% of it, stretched over the longer melt)
        int sws = Math.max(1, Math.round(bw * Math.min(sw, w * 0.12f) / w));
        float x0 = left ? L - sw : R, x1 = left ? L : R + sw, edge = left ? L : R;
        int sc = c.saveLayerAlpha(x0, top, x1, bot, al);
        if (left) v4Src.set(0, 0, sws, bh); else v4Src.set(bw - sws, 0, bw, bh);
        // beside the cover
        // (from T to B, the same rows the flips above and below mirror about: no gap between the three)
        v4Dst.set(left ? L : R - sw, T, left ? L + sw : R, B);
        // (user 2026-12-02, unfolded Fold full screen: "전체화면 미러 위아래는 나아졌는데 좌우 문제": beside the cover the
        // mirror is the cover's own columns, blurred more and more outward, as the one below it is (mirrorStrips on the
        // cover turned on its side); the soft border stretched out only until those are built, and beside the mirrors
        // above and below)
        Bitmap[] ss = v4SideStrips(v4SideCover, left, w, h, sw);
        if (ss != null) {
            // (user 2026-12-02, the Tab, "미러 상하좌우 전부 이상한걸": beside the mirrors above and below the soft border
            // was drawn instead of these strips, a hard cut where the cover ends; the same strips are flipped there)
            for (int f = 0; f < 3; f++) {
                if ((f == 1 && th < 1f) || (f == 2 && bh2 < 1f)) continue;
                int s1 = c.save();
                if (f == 1) c.scale(1f, -1f, 0f, T); else if (f == 2) c.scale(1f, -1f, 0f, B);
                if (left) { c.translate(L, T); c.rotate(90f); } else { c.translate(R, B); c.rotate(-90f); }
                // (user 12-03 screenshot, a thin dark line across the side at the cover's foot: the three pieces met
                // at a fractional row, each half covering it, so the background showed through; each runs a pixel past
                // its ends, under the next)
                drawStretched(c, ss[0], -1f, 0f, B - T + 1f, sw, 1f);
                if (ss[1] != null) drawStretched(c, ss[1], -1f, 0f, B - T + 1f, sw * SHARP_SHARE, 1f);
                c.restoreToCount(s1);
            }
        }
        int sv = c.save();
        c.scale(-1f, 1f, edge, 0f);
        if (ss == null) c.drawBitmap(soft, v4Src, v4Dst, v4Paint);
        // beside the mirror above and the one below: the same strip flipped up / down too
        if (ss == null && th >= 1f) {
            int s2 = c.save();
            c.scale(1f, -1f, 0f, T);
            c.drawBitmap(soft, v4Src, v4Dst, v4Paint);
            c.restoreToCount(s2);
        }
        if (ss == null && bh2 >= 1f) {
            int s2 = c.save();
            c.scale(1f, -1f, 0f, B);
            c.drawBitmap(soft, v4Src, v4Dst, v4Paint);
            c.restoreToCount(s2);
        }
        c.restoreToCount(sv);
        // melting outward, and along the mirrors' length as they do
        v4Mask.setShader(left ? v4Left : v4Right); c.drawRect(x0, top, x1, bot, v4Mask);
        // (above the cover the corners run up whole where the cover turned over above it does (IMMERSIVE, drawImmTop))
        if (th >= 1f && !IMMERSIVE) { v4Mask.setShader(v4Top); c.drawRect(x0, top, x1, T, v4Mask); }
        if (bh2 >= 1f) { v4Mask.setShader(v4Bottom); c.drawRect(x0, B, x1, bot, v4Mask); }
        v4Mask.setShader(null);
        // (darker along the way down, as the mirror below the cover is: no lighter columns beside it)
        if (V4_UNIFIED && bh2 >= 1f) {
            if (v4DarkG == null || v4DarkB != B || v4DarkL != bh2) {
                v4DarkB = B; v4DarkL = bh2;
                v4DarkG = new LinearGradient(0, B, 0, B + bh2, 0x00000000, Ui.alpha(0xFF000000, IMM_DARK_END), Shader.TileMode.CLAMP);
            }
            v4Dark.setShader(v4DarkG);
            c.drawRect(x0, B, x1, bot, v4Dark);
            v4Dark.setShader(null);
        }
        c.restoreToCount(sc);
    }

    /** The side mirrors beside the full screen's cover, by cover: [left, right] strips as {@link #mirrorStrips} makes them. */
    private final java.util.LinkedHashMap<Bitmap, Object[]> v4Sides = new java.util.LinkedHashMap<Bitmap, Object[]>(4, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Bitmap, Object[]> e) { return size() > 5; }
    };
    private void v4SidesDropped(Bitmap bm) { post(() -> v4Sides.remove(bm)); }
    /** How much the side mirrors darken at their outer end. */
    static final float V4_SIDE_DARK_END = 0.3f;
    /** On its side: the strip's width as the preview has it (the card's), kept while a pane is open. */
    private float landStripW = -1f;
    /** The cover whose side mirrors drawV4Side draws now. */
    private Bitmap v4SideCover;

    /** The cover's left or right columns mirrored outward {@code sw} long, or null until they are built (off the UI thread). */
    private Bitmap[] v4SideStrips(Bitmap bm, boolean left, float w, float h, float sw) {
        if (bm == null || bm.isRecycled() || w < 2f || h < 2f || sw < 2f) return null;
        String key = Math.round(w) + "x" + Math.round(h) + "/" + Math.round(sw);
        Object[] e = v4Sides.get(bm);
        if (e != null && key.equals(e[0])) return (Bitmap[]) e[left ? 1 : 2];
        // (user 2026-12-02, "스플릿뷰 애니메이션 개버벅": while the cover glides or the player opens its size changes every
        // frame, and every frame queued two whole-cover rotations and four blurred strips on the BLUR thread; the strips
        // built last are drawn stretched until it lands, and the one build then for the size it lands at)
        if (stageMoving() && (e != null || !inlineBuilds)) return e != null ? (Bitmap[]) e[left ? 1 : 2] : null;
        // (the old strips stay drawn, stretched, while the new size's are made)
        Object[] ne = {key, e != null ? e[1] : null, e != null ? e[2] : null};
        v4Sides.put(bm, ne);
        final float blur = immBgBlur;
        Runnable job = () -> {
            Bitmap[] l = null, r = null;
            try {
                Matrix m = new Matrix();
                m.setRotate(-90f);   // (the left column at the bottom)
                Bitmap rl = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
                m.setRotate(90f);    // (the right column at the bottom)
                Bitmap rr = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
                l = mirrorStrips(rl, h, w, sw, false, IMM_BOTTOM_BLUR_SHARE, V4_SIDE_DARK_END, blur);
                r = mirrorStrips(rr, h, w, sw, false, IMM_BOTTOM_BLUR_SHARE, V4_SIDE_DARK_END, blur);
                rl.recycle(); rr.recycle();
            } catch (Throwable t) { l = null; r = null; }
            ne[1] = l; ne[2] = r;
        };
        if (inlineBuilds) { job.run(); return (Bitmap[]) ne[left ? 1 : 2]; }
        // (a cover no longer kept is skipped, as for the other mirrors: stale side builds never hold up the next song's)
        immOf(bm);
        BLUR.execute(() -> { if (!immLive.contains(bm)) { v4SidesDropped(bm); return; } job.run(); post(this::invalidate); });
        return null;
    }

    private void drawImmDark(Canvas c, float k) {
        float t = rect.top, b = rect.bottom;
        if (immDark == null || immDarkT != t || immDarkB != b) {
            immDarkT = t; immDarkB = b;
            immDark = new LinearGradient(0, t, 0, b, new int[]{Ui.alpha(0xFF000000, IMM_DARK_TOP), Ui.alpha(0xFF000000, IMM_DARK_MID),
                    Ui.alpha(0xFF000000, IMM_DARK_BOTTOM)}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        }
        scrimPaint.setShader(immDark);
        scrimPaint.setAlpha((int) (255 * Ui.clamp(k, 0f, 1f)));
        c.drawRect(rect, scrimPaint);
        scrimPaint.setShader(null);
    }

    private void drawImmBg(Canvas c, Bitmap cover, float a) {
        if (a <= 0.004f) return;
        Bitmap bg = immBg(cover);
        if (bg == null) return;
        float W = rect.width(), H = rect.height();
        float s = Math.max(W / bg.getWidth(), H / bg.getHeight());
        immM.setScale(s, s);
        immM.postTranslate(rect.left + (W - bg.getWidth() * s) / 2f, rect.top + (H - bg.getHeight() * s) / 2f);
        immPaint.setAlpha((int) (255 * Ui.clamp(a, 0f, 1f)));
        c.drawBitmap(bg, immM, immPaint);
    }

    /** Under the cover's bottom edge: its reflection (old and new cross-fading with the covers). */
    private void drawImmersiveMirror(Canvas c, float k) {
        float a = reflA * k * immReflA;
        if (a <= 0.004f) return;
        boolean fading = prevBmp != null && swap < 1f;
        if (fading) drawImmRefl(c, prevBmp, a * (1f - swap));
        drawImmRefl(c, artBmp, fading ? a * swap : a);
    }

    /** Over the band and the status bar: the cover's top mirrored up (old and new cross-fading with the covers). */
    private void drawImmersiveTop(Canvas c, float k) {
        float a = reflA * k * immReflA;
        if (a <= 0.004f || reflTop() <= 0f) return;
        boolean fading = prevBmp != null && swap < 1f;
        if (fading) drawImmTop(c, prevBmp, a * (1f - swap));
        drawImmTop(c, artBmp, fading ? a * swap : a);
    }

    private void drawImmTop(Canvas c, Bitmap cover, float a) {
        if (a <= 0.004f) return;
        boolean slots = artBig.width() > 1f && artBig.height() > 1f;
        float aw = slots ? artBig.width() : art.width(), ah = slots ? artBig.height() : art.height();
        float th = slots ? artBig.top : art.top - rect.top;
        float slotK = ah > 0 ? art.height() / ah : 1f;
        float h = th * slotK;
        if (h < 0.5f || cover == null || cover.isRecycled() || cover.getWidth() <= 0 || cover.getHeight() <= 0) return;
        // (user 2026-12-02, Cider's screen of the same album: "미러 스타일이 CIDER처럼 자연스럽지 못하다": above the cover
        // the mirror is the cover itself turned over, as sharp as the cover, from its top edge up to the screen's top,
        // with no blur band and no dark gap between them; drawn from the very bitmap and crop the cover is drawn with)
        float b = art.top;
        float sc = Math.max(art.width() / cover.getWidth(), art.height() / cover.getHeight());
        topFlipM.setScale(sc, sc);
        topFlipM.postTranslate(art.left + (art.width() - cover.getWidth() * sc) / 2f, art.top + (art.height() - cover.getHeight() * sc) / 2f);
        int fl = featherMirrors() ? mirrorLayer(c, art.left, b - h, art.right, b) : -1;
        int sv = c.save();
        c.clipRect(art.left, b - h, art.right, b + 0.5f);
        c.scale(1f, -1f, 0f, b);
        topFlipP.setAlpha(Math.round(255 * Math.min(1f, a)));
        c.drawBitmap(cover, topFlipM, topFlipP);
        c.restoreToCount(sv);
        // (user 2026-12-02, "상단바에는 블러 들어간거 아님?": in Cider's screen the turned-over cover is sharp near the cover
        // and blurred under the status bar; a soft copy fades in over the status bar's height and a little under it)
        float bt = b - h, be = Math.min(b, bt + Ui.statusInset + Ui.dpf(16));
        // (user 12-03: not on the B / B-2 screen, where the status bar shows the mirror as it is)
        // (nor on the full screen with its side mirrors: a soft band over the cover's column only, beside the sides'
        // own mirrored edge, read as a box at the top, user 12-03 20:43)
        Bitmap soft = landB() || (V4_UNIFIED && wideCover() && !fullBleed && v4SideW() >= 1f) ? null : softCover(cover);
        if (soft != null && be > bt + 1f) {
            int ly = c.saveLayer(art.left, bt, art.right, be, null);
            int sv2 = c.save();
            c.clipRect(art.left, bt, art.right, be);
            c.scale(1f, -1f, 0f, b);
            softM.set(topFlipM);
            softM.preScale(cover.getWidth() / (float) soft.getWidth(), cover.getHeight() / (float) soft.getHeight());
            c.drawBitmap(soft, softM, topFlipP);
            c.restoreToCount(sv2);
            softMask.setShader(new LinearGradient(0, bt, 0, be, new int[]{0xFF000000, 0xFF000000, 0x00000000},
                    new float[]{0f, Math.min(0.99f, Ui.statusInset / Math.max(1f, be - bt)), 1f}, Shader.TileMode.CLAMP));
            c.drawRect(art.left, bt, art.right, be, softMask);
            c.restoreToCount(ly);
        }
        if (fl >= 0) mirrorEnd(c, fl, art.left, b - h, art.right, b, b, b - h, 0f);
    }
    private final Matrix topFlipM = new Matrix(), softM = new Matrix();
    private final Paint softMask = new Paint();
    { softMask.setBlendMode(android.graphics.BlendMode.DST_IN); }
    private Bitmap topSoftFor, topSoftBmp;
    /** A small, softened copy of [cover] (drawn enlarged it reads as a blur), kept for the cover shown. */
    private Bitmap softCover(Bitmap cover) {
        if (cover == null || cover.isRecycled()) return null;
        if (topSoftFor == cover && topSoftBmp != null) return topSoftBmp;
        // (halved step by step: one bilinear jump from the full cover to a few pixels samples a handful of its pixels
        // and keeps fine stripes as hard bands (CI: a striped cover gave a status bar of black and white blocks); each
        // halving averages, so the result is a true blur)
        Bitmap tiny = cover;
        while (tiny.getWidth() > 8) {
            Bitmap h = Bitmap.createScaledBitmap(tiny, Math.max(1, tiny.getWidth() / 2), Math.max(1, tiny.getHeight() / 2), true);
            if (tiny != cover) tiny.recycle();
            tiny = h;
        }
        int w0 = tiny.getWidth(), h0 = tiny.getHeight();
        topSoftBmp = Bitmap.createScaledBitmap(tiny, w0 * 8, h0 * 8, true);
        if (tiny != topSoftBmp && tiny != cover) tiny.recycle();
        topSoftFor = cover;
        return topSoftBmp;
    }
    private final Paint topFlipP = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

    /**
     * User 2026-12-01 ("폴드 돌린화면 앨범커버 어색함"): where the cover is narrower than the player (a whole square with
     * the blurred cover beside it), its mirrors above and below would stand as a lighter column; their sides fade into
     * the background instead.
     */
    private boolean featherMirrors() { return (fullBleed || wideCover()) && art.width() < rect.width() - Ui.dpf(8); }
    private final Paint featherPaint = new Paint();

    /**
     * User 2026-12-01 ("미러 이 세팅은 자연스러움이 너무 없어": the mirror read as a block pasted under the cover): a mirror
     * melts into the blurred cover behind it along its length (opaque at the cover's edge, gone by
     * {@link #MIRROR_MELT} of its length, a smooth ease), and at its sides where it is narrower than the player.
     */
    private int mirrorLayer(Canvas c, float l, float t, float r, float b) {
        if (r - l < 2f || b - t < 2f) return -1;
        return c.saveLayer(l, t, r, b, null);
    }

    private void mirrorEnd(Canvas c, int layer, float l, float t, float r, float b, float edgeY, float farY, float melt) {
        if (layer < 0) return;
        if (melt <= 0f) {
            if (featherMirrors()) featherEnd(c, -2, l, t, r, b);
            c.restoreToCount(layer);
            return;
        }
        // (a short mirror, where the card is close under the cover, melts over its whole length rather than 70% of it:
        // as in the mockup, which melts over about three quarters of the cover's width)
        float len = farY - edgeY, al = Math.abs(len);
        float meltLen = Math.max(al * melt, Math.min(al, (r - l) * 0.75f));
        float endY = edgeY + Math.signum(len) * meltLen;
        // (many stops: a smoothstep drawn with few straight pieces bends at each, which shows as faint lines)
        int n = 32;
        int[] cols = new int[n + 1];
        float[] at = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n;
            at[i] = u;
            float e = 1f - u * u * (3f - 2f * u);
            cols[i] = Ui.alpha(0xFF000000, e);
        }
        featherPaint.setBlendMode(android.graphics.BlendMode.DST_IN);
        featherPaint.setShader(new LinearGradient(0, edgeY, 0, endY, cols, at, Shader.TileMode.CLAMP));
        c.drawRect(l, t, r, b, featherPaint);
        featherPaint.setShader(null);
        if (featherMirrors()) featherEnd(c, -2, l, t, r, b);
        c.restoreToCount(layer);
    }

    /**
     * A mirror is gone (melted into the blurred cover behind it) at this share of its length (0: no melt). User
     * 2026-12-01, of the mockups (edge extension / AI outpaint / one blurred backdrop): "C" by default, one blurred
     * backdrop of the whole window with the mirror melting into it, as the mockup: gone at 70% of the way down; the
     * one above the cover over its whole (short) length.
     */
    static final float MIRROR_MELT = 0.7f, MIRROR_MELT_TOP = 1f, MIRROR_MELT_PHONE = 1f;

    /** On its side (landStage) the cover's share of the left column's width (user 2026-12-01: a little smaller). */
    static final float LAND_COVER_SCALE = 1f;

    private int featherLayer(Canvas c, float l, float t, float r, float b) {
        if (!featherMirrors() || r - l < 2f || b - t < 2f) return -1;
        return c.saveLayer(l, t, r, b, null);
    }

    private void featherEnd(Canvas c, int layer, float l, float t, float r, float b) {
        if (layer < 0 && layer != -2) return;
        // (user 2026-12-02, picture 17 of the screen examples: the cover filling the left column with lyrics beside it
        // had its mirror melting out at both sides, so the backdrop showed as light smudges left and right under the
        // cover) a side melts out only where the cover has a gutter beside it: not at the window's edge, and not on the
        // side where the cover's own melt runs on past it into the right column; it grows in with the gutter
        float g = Ui.dpf(24f);
        float kl = Ui.clamp((art.left - rect.left - Ui.dpf(8f)) / g, 0f, 1f);
        float kr = Ui.clamp((rect.right - art.right - Ui.dpf(8f)) / g, 0f, 1f);
        if (outBleed()) kr *= 1f - Ui.clamp(landStage ? 1f : sideK, 0f, 1f);
        // (V4_UNIFIED: beside the full screen's cover its side mirrors carry on from the mirrors' edges; they do not melt
        // there as well, or a lighter column ran between the two; in step with the side mirrors' own fade)
        if (V4_UNIFIED && wideCover() && !fullBleed && v4SideW() >= 1f) {
            float sk = Ui.clamp(sideK, 0f, 1f);
            kl *= sk; kr *= sk;
        }
        if (kl <= 0f && kr <= 0f) { if (layer >= 0) c.restoreToCount(layer); return; }
        float fl = (r - l) * 0.22f * kl / (r - l), fr = (r - l) * 0.22f * kr / (r - l);
        featherPaint.setBlendMode(android.graphics.BlendMode.DST_IN);
        featherPaint.setShader(new LinearGradient(l, 0, r, 0,
                new int[]{Ui.alpha(0xFF000000, 1f - kl), 0xFF000000, 0xFF000000, Ui.alpha(0xFF000000, 1f - kr)},
                new float[]{0f, Math.max(fl, 0.0001f), Math.min(1f - fr, 0.9999f), 1f},
                Shader.TileMode.CLAMP));
        c.drawRect(l, t, r, b, featherPaint);
        featherPaint.setShader(null);
        if (layer >= 0) c.restoreToCount(layer);
    }

    /** A mirror {@code share} of the cover's height long (the slots' cover), drawn under the cover where it is now. */
    /** How long the built mirror takes to fade in over its stand-in. */
    static final long QUICK_FADE_MS = 260;

    /**
     * A stand-in for {@code cover}'s mirror under it, made at once on the UI thread (well under a millisecond): the rows
     * of the cover's bottom the mirror reflects, as seen in the slot {@code aw} x {@code ah}, shrunk to 32px across (the
     * stretch smooths it like a blur), turned over and darkened towards its end as the mirror is. Once per cover and size.
     */
    private Bitmap quickMirror(Bitmap cover, float aw, float ah, float mh) {
        Imm m = immOf(cover);
        int key = Math.round(Ui.clamp(mh / Math.max(1f, ah), 0f, 4f) * 100f) * 1000 + Math.round(aw / Math.max(1f, ah) * 100f);
        if (m.quick != null && m.quickKey == key) return m.quick;
        int W = cover.getWidth(), H = cover.getHeight();
        // (centre-cropped to the slot's shape, as the cover is drawn)
        float slot = aw / Math.max(1f, ah);
        int cw = W, ch = Math.round(W / slot);
        if (ch > H) { ch = H; cw = Math.round(H * slot); }
        int cx = (W - cw) / 2, cy = (H - ch) / 2;
        int rows = Math.max(2, Math.min(ch, Math.round(ch * mh / Math.max(1f, ah))));
        // (user 12-03 20:26, a recording: 32 px across, drawn a phone wide, its cells showed as blocks under the cover
        // until the mirror came; a few colours, smoothed up four times here, read as the blurred mirror it stands for)
        Bitmap small = Blur.downscale(cover, new android.graphics.Rect(cx, cy + ch - rows, cx + cw, cy + ch), QUICK_CELLS);
        Bitmap out = Bitmap.createBitmap(small.getWidth() * 4, Math.max(2, small.getHeight() * 4), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Matrix flip = new Matrix();
        flip.setScale(out.getWidth() / (float) small.getWidth(), -1f * out.getHeight() / (float) small.getHeight());
        flip.postTranslate(0f, out.getHeight());
        cv.drawBitmap(small, flip, new Paint(Paint.FILTER_BITMAP_FLAG));
        Paint dark = new Paint();
        dark.setShader(new LinearGradient(0, 0, 0, out.getHeight(), 0x00000000, Ui.alpha(0xFF000000, IMM_DARK_END), Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, out.getWidth(), out.getHeight(), dark);
        m.quick = out;
        m.quickKey = key;
        quickBuilds++;
        return out;
    }
    /** Colours across the stand-in mirror before it is smoothed up. */
    static final int QUICK_CELLS = 10;
    /** Stand-ins made so far (tests). */
    int quickBuilds;

    private void drawImmReflLen(Canvas c, Bitmap cover, float a, float share) {
        if (a <= 0.004f) return;
        boolean slots = artBig.width() > 1f && artBig.height() > 1f;
        float aw = slots ? artBig.width() : art.width(), ah = slots ? artBig.height() : art.height();
        Bitmap[] st = immStrips(cover, aw, ah, ah * share, false);
        if (st == null) return;
        float t = (float) Math.floor(art.bottom), h = art.height() * share;
        drawStretched(c, st[0], art.left, t, art.right, t + h, a);
        Bitmap sharp = st[1];
        if (sharp != null) drawStretched(c, sharp, art.left, t, art.right, t + h * sharpShare(sharp), a);
    }

    private void drawImmRefl(Canvas c, Bitmap cover, float a) {
        if (a <= 0.004f) return;
        // (built for the layout's slots, drawn in the cover's place now: the same picture while it morphs)
        boolean slots = artBig.width() > 1f && artBig.height() > 1f;
        float aw = slots ? artBig.width() : art.width(), ah = slots ? artBig.height() : art.height();
        float mh = Math.max(0f, (getHeight() - (slots ? artBig.bottom : art.bottom)) * immReflH);
        Bitmap[] st = immStrips(cover, aw, ah, mh, false);
        // (user 12-03 18:55, a recording: after a song change, and on the page a swipe brings in, the room under the new
        // cover stayed the plain background for 1 to 3 s until its mirror was built, then the mirror popped in. A small
        // stand-in made at once from the cover's bottom rows is drawn until then, and the mirror fades in over it)
        Imm im = cover != null && !cover.isRecycled() && mh >= 2f ? immOf(cover) : null;
        float quickA = 0f, realK = 1f;
        if (im != null) {
            if (st == null) { im.quickShown = true; im.realAt = 0; quickA = 1f; realK = 0f; }
            else if (im.quickShown) {
                long now = SystemClock.uptimeMillis();
                if (im.realAt == 0) im.realAt = now;
                realK = Ui.clamp((now - im.realAt) / (float) QUICK_FADE_MS, 0f, 1f);
                if (realK >= 1f) im.quickShown = false; else { quickA = 1f - realK; postInvalidateOnAnimation(); }
            }
        }
        if (st == null && quickA <= 0f) return;
        float slotK = ah > 0 ? art.height() / ah : 1f;
        float h = mh * slotK;
        // (from the cover's last, half-covered row: no line of background between them)
        float t = (float) Math.floor(art.bottom);
        int fl = mirrorLayer(c, art.left, t, art.right, t + h);
        if (quickA > 0f) drawStretched(c, quickMirror(cover, aw, ah, mh), art.left, t, art.right, t + h, a * quickA);
        if (st != null) {
            drawStretched(c, st[0], art.left, t, art.right, t + h, a * realK);
            Bitmap sharp = st[1];
            if (sharp != null) drawStretched(c, sharp, art.left, t, art.right, t + h * sharpShare(sharp), a * realK);
        }
        // (user 2026-12-03, "아니 가려져..": on the phone the mirror fades over its whole length, so it is still plainly
        // there where the plateau begins, as in Cider)
        mirrorEnd(c, fl, art.left, t, art.right, t + h, t, t + h, fullBleed ? MIRROR_MELT_PHONE : MIRROR_MELT);
        drawFillBelow(c, cover, a);
    }

    // ---- cover fill B (user 2026-12-01: "기본은 C로 하고 인물 인식되면 B로", see CoverFill) ----

    /** The playing cover was last drawn extended (B), for the ⋮ menu's "Extended cover" (user 2026-12-02). */
    private boolean fillOnCover;
    /** Room above / below the cover filled by B, in CoverFill's units (32 at a time, so a moving layout reuses one). */
    private int fillTopU, fillBottomU;
    private float fillScale;

    /** The B fill for {@code cover} where the cover spans the player, or null (then C: the mirrors). */
    private Bitmap coverFill(Bitmap cover) { return coverFill(cover, false); }

    /** {@code narrow}: also where the cover is narrower than the player (the wide full screen's centred cover, drawV4Fill). */
    private Bitmap coverFill(Bitmap cover, boolean narrow) {
        if (cover != null && cover == fillLateFor) { if (cover == artBmp) fillOnCover = false; return null; }
        if (cover == null || art.width() < 2f || (!narrow && art.width() < rect.width() - Ui.dpf(8))) {
            if (cover == artBmp) fillOnCover = false;
            return null;
        }
        // (user 2026-12-03, "3:4비율로만 확장하고. 확장되는건 아래쪽만. 위쪽은 미러 로직 유지": one fill per cover, the
        // square cover made 3:4 by extending it downward only; above the cover is always the mirror, and under the fill
        // the mirror goes on, the fill melting into it)
        if (rect.bottom - art.bottom < 1f) { if (cover == artBmp) fillOnCover = false; return null; }
        fillTopU = 0;
        fillBottomU = FILL_34_U;
        fillScale = art.width() / CoverFill.SIZE;
        // (named after the song playing, for the list in Settings; only for the playing cover, not one fading out)
        Player.Track tr = Player.track;
        String label = cover == artBmp && tr != null ? Widgets.nonEmpty(tr.album, tr.name) + (TextUtils.isEmpty(tr.artist) ? "" : " · " + tr.artist) : null;
        Bitmap f = CoverFill.get(getContext(), cover, fillTopU, fillBottomU, label, fillLanded);
        if (cover == artBmp) fillOnCover = f != null;
        if (f == null) return null;
        // (the fill as made: its rows above the cover may be fewer than asked, where the room was past CoverFill.MAX_EXTRA,
        // or more or fewer where one made for another layout stands in)
        int madeTop = CoverFill.topOf(f);
        fillTopU = madeTop >= 0 ? madeTop : Math.min(fillTopU, CoverFill.MAX_EXTRA);
        int askedB = fillBottomU;
        fillBottomU = Math.min(askedB, f.getHeight() - CoverFill.SIZE - fillTopU);
        return f;
    }
    /** How the fill under the cover melts into the mirror over its last share {@link #FILL_FADE}. */
    static final float FILL_FADE = 0.45f;
    /** Model units under the cover that make it 3:4 (512 wide, 683 high). */
    static final int FILL_34_U = Math.round(CoverFill.SIZE * 4f / 3f) - CoverFill.SIZE;
    private final RectF fillDst = new RectF();
    /** A fill came (from disk or the model): drawn, and a song change held for it goes on. */
    private final Runnable fillLanded = () -> {
        // (after its song change: faded in, not popped in)
        if (!swapHeld && artBmp != null && !fillOnCover) fillLateFor = artBmp;
        invalidate();
        swapWhenReady();
    };
    /** How far a fill that came after its song change has faded in (1: fully). */
    private float fillInK(Bitmap cover) {
        if (fillInFor != cover || fillInAt == 0) return 1f;
        float k = (android.os.SystemClock.uptimeMillis() - fillInAt) / (float) FILL_IN_MS;
        if (k >= 1f) { fillInAt = 0; fillInFor = null; return 1f; }
        postInvalidateOnAnimation();
        return Math.max(0f, k);
    }
    private final Paint fillPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private void placeFill(Bitmap f) {
        float top = art.top - fillTopU * fillScale;
        fillDst.set(art.left, top, art.right, top + f.getHeight() * fillScale);
    }

    /** B under the cover, over the start of its mirror, melting into it. */
    private void drawFillBelow(Canvas c, Bitmap cover, float a) {
        Bitmap f = coverFill(cover, true);   // (user 2026-12-02: every layout with mirrors, not only a cover across the player)
        if (f == null || fillBottomU <= 0) return;
        placeFill(f);
        // (user 2026-12-03 "3바이4로 강하게 제한": never past the 3:4 line, the cover's width x 4/3, on any screen)
        float t = (float) Math.floor(art.bottom), b = Math.min(rect.bottom, art.bottom + Math.min(fillBottomU * fillScale, art.width() / 3f));
        if (b - t < 1f) return;
        int sl = c.saveLayer(art.left, t, art.right, b, null);
        c.clipRect(art.left, t, art.right, b);
        fillPaint.setAlpha((int) (255 * Ui.clamp(a * fillInK(cover), 0f, 1f)));
        c.drawBitmap(f, null, fillDst, fillPaint);
        float f0 = b - (b - t) * FILL_FADE;
        int n = 32;
        int[] cols = new int[n + 1];
        float[] at = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n;
            at[i] = u;
            cols[i] = Ui.alpha(0xFF000000, 1f - u * u * (3f - 2f * u));
        }
        featherPaint.setBlendMode(android.graphics.BlendMode.DST_IN);
        featherPaint.setShader(new LinearGradient(0, f0, 0, b, cols, at, Shader.TileMode.CLAMP));
        c.drawRect(art.left, f0, art.right, b, featherPaint);
        featherPaint.setShader(null);
        c.restoreToCount(sl);
    }

    private void drawStretched(Canvas c, Bitmap b, float l, float t, float r, float bt, float alpha) {
        if (b == null || alpha <= 0.004f || r - l < 0.5f || bt - t < 0.5f) return;
        reflSrc.set(0, 0, b.getWidth(), b.getHeight());
        stretchDst.set(l, t, r, bt);
        reflPaint.setAlpha((int) (255 * Ui.clamp(alpha, 0f, 1f)));
        c.drawBitmap(b, reflSrc, stretchDst, reflPaint);
    }
    private final RectF stretchDst = new RectF();

    /**
     * Height of the mirror under the cover in the layout's slots: from the cover's bottom down to just past the transport
     * (where it is blurred deeply and fades out behind the controls), times {@link #reflBottom()}.
     */
    private float mirrorSlotH() {
        return Math.max(0f, reflBottom() * (ctrlY + Ui.dpf(24) - artBig.bottom));
    }

    /** Share of the mirror's height above the page dots' row: it stays at full strength down to there, then fades out. */
    private float mirrorHold() {
        float mh = mirrorSlotH();
        return mh <= 0 ? 0.45f : Ui.clamp((dotsY0 - artBig.bottom) / mh, 0.2f, 0.8f);
    }

    /** Full-bleed phone cover: its reflection under it, and the scrims that keep the status bar and controls legible. */
    private void drawReflection(Canvas c, float bgMix) {
        float k = (1f - mode) * bgMix;
        if (k <= 0.01f) return;
        if (IMMERSIVE) { drawImmersiveMirror(c, k); return; }
        int H = getHeight();
        if (reflA > 0.01f) {
            // build only while it is wanted; a fading-out one keeps the bitmap it has
            Bitmap rb = reflTarget > 0.5f ? reflect() : reflBmp;
            // down to the progress bar (in the layout's slots, scaled with the cover while it morphs)
            float slotK = artBig.height() > 0 ? art.height() / artBig.height() : 1f;
            float mirrorH = Math.min(H - art.bottom, mirrorSlotH() * slotK);
            if (rb != null && mirrorH > 1f) {
                float a = reflA * k;
                // (each mirror with the cover of its own song, never under another song's cover)
                float po = prevRefl != null ? coverShare(prevReflSong) : 0f, pn = coverShare(reflSong);
                if (po > 0f) drawReflBitmap(c, prevRefl, prevSeamBmp, prevSeamShare, mirrorH, a * po);
                if (pn > 0f) drawReflBitmap(c, rb, seamBmp, seamShare, mirrorH, a * pn);
            }
        }
        // scrim: darker towards the bottom (controls over the reflection); the status bar has the wash (drawTopStack)
        float bTop = art.bottom - art.height() * 0.2f;
        if (bottomScrim == null || bottomScrimKey != bTop || bottomScrimH != H) {
            bottomScrimKey = bTop; bottomScrimH = H;
            bottomScrim = new LinearGradient(0, bTop, 0, H, 0x00000000, 0x80000000, Shader.TileMode.CLAMP);
        }
        scrimPaint.setShader(bottomScrim);
        scrimPaint.setAlpha((int) (255 * k));
        c.drawRect(rect.left, bTop, rect.right, H, scrimPaint);
        scrimPaint.setShader(null);
    }

    private void drawReflBitmap(Canvas c, Bitmap b, Bitmap seam, float seamH, float mirrorH, float alpha) {
        if (alpha <= 0.004f) return;
        // (from the cover's last, half-covered row, as in stage 3: the seam's first row is that row's colour, so no light
        // line shows where a cover edge between two pixels meets its mirror)
        float t = (float) Math.floor(art.bottom);
        reflDst.set(art.left, t, art.right, art.bottom + mirrorH);
        reflSrc.set(0, 0, b.getWidth(), b.getHeight());
        reflPaint.setAlpha((int) (255 * Ui.clamp(alpha, 0f, 1f)));
        c.drawBitmap(b, reflSrc, reflDst, reflPaint);
        if (seam != null) {
            float sh = Math.min(mirrorH, seamH * art.height());
            seamDst.set(art.left, t, art.right, art.bottom + sh);
            reflSrc.set(0, 0, seam.getWidth(), seam.getHeight());
            c.drawBitmap(seam, reflSrc, seamDst, reflPaint);
        }
    }
    private final RectF seamDst = new RectF();

    /**
     * The moving background needs redrawing (~15 fps): not behind the full-bleed phone / side panel cover on its cover page (the cover
     * and its reflection fill it; the lyrics and queue pages show the background and keep it moving), and not in stage 3
     * at rest (its background is a flat colour). Otherwise its clock stands still ({@link #bgClockMs()}).
     */
    private boolean animatesBackground() {
        if (fullBleed) return mode > 0.01f;
        return !stageAtRest();
    }
    /** {@link #bgClockMs()} stood still since then (-1: running), and the total time it stood still before. */
    private long bgFreezeAt = -1, bgPaused;

    private final BroadcastReceiver powerRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            readPowerSave();
            updateReflection();
        }
    };

    private final Runnable playerL = this::onPlayer;
    private final Runnable trackL = this::onTrack;

    private Icons.IconView icon(int ic, float size, int color, OnClickListener click) {
        Icons.IconView v = new Icons.IconView(getContext(), ic, size, color);
        v.setOnClickListener(click);
        content.addView(v);
        return v;
    }

    /** Press feedback on the bottom pill's icons: a short dip in scale, critically damped (no bounce). */
    private void popButton(View v) {
        if (v == null || !isAttachedToWindow()) return;
        v.animate().cancel();
        v.setScaleX(0.92f);
        v.setScaleY(0.92f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(Ui.EMPHASIZED).start();
    }

    boolean isOpen() { return getVisibility() == VISIBLE && (openAnim == null || !openAnim.isRunning() || openTarget > 0.5f); }
    private float openTarget;

    /**
     * Clock of the moving background. It stands still while the background is not animated ({@link #animatesBackground}),
     * so a redraw for another reason (a button, the lyric line) draws it exactly where it was, and it carries on from
     * there afterwards (no jump).
     */
    private long bgClockMs() {
        long now = SystemClock.uptimeMillis();
        if (!animatesBackground()) {
            if (bgFreezeAt < 0) bgFreezeAt = now;
            return bgFreezeAt - bgPaused;
        }
        if (bgFreezeAt >= 0) { bgPaused += now - bgFreezeAt; bgFreezeAt = -1; }
        return now - bgPaused;
    }

    // ---------------------------------------------------------------- open / close
    /** The full player: the whole window (on a tablet-sized window cover and controls centred until a pane opens). */
    void open() { openAs(false); }

    /** Tablet UI music bar: the player opens as a panel on the right; the pages beside it stay in use. */
    void openSide() { openAs(true); }

    private void openAs(boolean asSide) {
        if (Player.track == null) { Player.toast(R.string.nothing_playing); return; }
        // where it grows out of: the music bar at rest (before the side panel moves the chrome over)
        miniR.set(dock.miniRect());
        miniArt.set(dock.miniArtRect());
        miniArtR = dock.miniArtRadius();
        readPowerSave();
        if (getVisibility() != VISIBLE) {
            side = asSide && tabletWindow();
            sideOnWide = false;
            if (stageAnim != null) stageAnim.cancel();
            stageT = 1f;
            fullK = side ? 0f : 1f;
            // a pane open from before (fold / unfold) keeps the two-pane column on the left, otherwise it is centred
            if (sideAnim != null) sideAnim.cancel();
            setPaneK(panel != 0);
            setVisibility(VISIBLE);
            dragY = 0;
            onTrack();
            onPlayer();
            // (user 2026-12-01, the approved demo: the pages narrow along with the panel, the tiles glide)
            if (side) main.squeezePlayer(sideInset(((View) getParent()).getWidth()), SPLIT_OPEN_MS);
            requestLayout();
        }
        dock.setMiniHidden(true);
        Player.setFast(true);
        if (side) animateOpen(1f, SPLIT_OPEN_MS, MainActivity.FAST_OUT_SLOW_IN);
        else animateOpen(1f, 560, Ui.DECEL);
        tickerRunning = true;
        removeCallbacks(ticker);
        post(ticker);
    }

    // ---- opening the split by dragging the music bar up (user: "끌고가는거에 맞출수 있나?", the open as the close)
    private boolean openDragging, marginFollowsOpen;
    private int openDragInset;

    /** A drag up on the music bar starts opening the side panel; false where it cannot (the usual open then). */
    boolean beginOpenDrag() {
        if (Player.track == null || getVisibility() == VISIBLE || !tabletWindow() || !(getParent() instanceof View)) return false;
        miniR.set(dock.miniRect());
        miniArt.set(dock.miniArtRect());
        miniArtR = dock.miniArtRadius();
        readPowerSave();
        side = true;
        sideOnWide = false;
        if (stageAnim != null) stageAnim.cancel();
        stageT = 1f;
        fullK = 0f;
        if (sideAnim != null) sideAnim.cancel();
        setPaneK(panel != 0);
        if (openAnim != null) openAnim.cancel();
        openP = 0f;
        setVisibility(VISIBLE);
        dragY = 0;
        onTrack();
        onPlayer();
        openDragInset = sideInset(((View) getParent()).getWidth());
        requestLayout();
        dock.setMiniHidden(true);
        Player.setFast(true);
        openTarget = 1f;
        openDragging = true;
        marginFollowsOpen = true;
        setOpenP(0f);
        return true;
    }

    /** {@code k} of the way open, with the finger: the panel as a tap's open shows it there, the pages narrowing. */
    void openDrag(float k) {
        if (!openDragging) return;
        setOpenP(Ui.clamp(k, 0f, 1f));
    }

    /** Let go: on to open (the same motion as a tap's, from where it is) or back into the music bar. */
    void endOpenDrag(boolean open) { endOpenDrag(open, 0f); }

    /**
     * Let go with the finger moving at {@code vy} px/s (down positive). Rising as a sheet, the panel carries the finger's
     * speed on into a spring (Phase 4 directive: damping 0.82, stiffness 450), so a flick goes on at the flick's pace and
     * settles without a jolt; otherwise the timed motion as before.
     */
    void endOpenDrag(boolean open, float vy) {
        if (!openDragging) return;
        openDragging = false;
        boolean spring = sheetRise();
        // (in openP per second: up opens, and the panel's travel is the span)
        float v0 = -vy / Math.max(1f, openDragSpan());
        if (open) {
            long ms = spring ? SPRING_MS : Math.max(140L, Math.round(SPLIT_OPEN_MS * (1f - openP)));
            marginFollowsOpen = false;
            main.squeezePlayer(openDragInset, ms);
            animateOpen(1f, ms, spring ? springTo(openP, 1f, v0) : MainActivity.FAST_OUT_SLOW_IN);
            tickerRunning = true;
            removeCallbacks(ticker);
            post(ticker);
        } else {
            long ms = spring ? SPRING_MS : Math.max(140L, Math.round(SPLIT_CLOSE_MS * openP));
            Player.setFast(false);
            openTarget = 1f;   // (the pages keep following the panel on its way back)
            if (openAnim != null) openAnim.cancel();
            openAnim = Ui.animate(openP, 0f, ms, spring ? springTo(openP, 0f, v0) : MainActivity.FAST_OUT_SLOW_IN,
                    a -> setOpenP(Ui.clamp((float) a.getAnimatedValue(), 0f, 1f)));
            openAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                boolean canceled;
                @Override public void onAnimationCancel(android.animation.Animator a) { canceled = true; }
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    if (canceled) return;
                    marginFollowsOpen = false;
                    main.splitOpenDrag(0);
                    setVisibility(GONE);
                    dock.setMiniHidden(false);
                    side = false;
                    openTarget = 0f;
                    finishStage();
                }
            });
        }
    }

    /**
     * The music bar's full-screen button (user 2026-12-01): the same way as by hand, the split first and from there the
     * whole window, so opening it looks the same whichever way it is done. Windows without the split open full at once.
     */
    void openFullViaSide() {
        if (Player.track == null) { Player.toast(R.string.nothing_playing); return; }
        if (getVisibility() == VISIBLE || !tabletWindow()) { open(); return; }
        openSide();
        postDelayed(() -> { if (isOpen() && side) expand(); }, 600);
    }

    /** Tablet bar's lyrics / queue buttons: open the player straight onto that pane (1 = lyrics, 2 = queue). */
    void openPanel(int p) {
        boolean wasOpen = isOpen();
        open();
        if (Player.track == null) return;
        if (wasOpen) { setPanel(p); return; }
        // after the layout pass of the newly shown player (the two-pane column then starts on the left)
        post(() -> post(() -> setPanel(p)));
    }

    // ---------------------------------------------------------------- side panel / full window (tablet UI)
    /** The player is the panel on the right of the window (tablet UI) rather than filling it. */
    private boolean side;
    /** Became the full-screen phone player only because the window got narrow: a side panel again when it is wide. */
    private boolean sideOnWide;
    /** Where the open player sits: 0 = the side panel's place, 1 = the whole window. */
    private float fullK = 1f;
    /** Side panel ↔ whole window change in progress (1 = none): the card morphs, the controls fade in at their new place. */
    private float stageT = 1f;
    private ValueAnimator stageAnim;
    private final RectF stageFromArt = new RectF(), base = new RectF();

    /** The side panel (also while dragged wider showing the full screen right of the boundary, {@link #revealing}). */
    boolean isSide() { return side || revealing; }

    /** Still moving (opening, closing, dragged, side panel ↔ whole window): the glass behind it must keep re-sampling. */
    boolean morphing() { return openP < 1f || dragY > 0f || stageT < 1f; }

    /**
     * The cover is between two places (the split's slide, side panel ↔ whole window, opening, a drag): its mirror
     * sizes change every frame, so nothing new is built for them until it lands.
     */
    private boolean stageMoving() {
        // (the split's boundary under the finger: the slots change with every move; the last mirrors are stretched)
        return morphing() || livePanelPx > 0 || (wide && sideK > 0.001f && sideK < 0.999f) || (sideAnim != null && sideAnim.isRunning())
                || (pane2Anim != null && pane2Anim.isRunning());
    }

    /** A window with the split beside the pages (U1 7.2: not a tall one, e.g. Tab S10+ upright: full screen only). */
    private boolean tabletWindow() {
        View host = (View) getParent();
        return host != null && host.getWidth() > 0 && ScreenClass.splitPlayer(host.getWidth(), host.getHeight());
    }

    /**
     * Width of the side panel (U1 6.3): the share of the window, less the black band, that the user dragged it to (40, 50
     * or 60%, where both sides stay at least 320dp and the panel at most 560dp; by default 50%, or the allowed one nearest).
     */
    static int panelWidth(int W) { return Math.round((W - Ui.dpf(SplitRatio.BAND_DP)) * SplitRatio.panelShare(W)); }

    /** What the side panel takes from the pages: the panel and the band beside it. */
    /** The demo's timing for the side panel (user 2026-12-01: "완벽해"). */
    static final long SPLIT_OPEN_MS = 400, SPLIT_CLOSE_MS = 350;

    /**
     * The split's panel opens and closes as a sheet rising out of the bottom (user 12-03 19:15, Cider's split as the
     * example, after "올릴때 ... 전환 애니메이션 그지"): whole and laid out from the first frame, only moving; before, it
     * grew out of the music bar with its contents fading in.
     */
    static final boolean SPLIT_RISE = true;

    /** The side panel opening or closing on its own (not widening to the whole window): it rises ({@link #SPLIT_RISE}). */
    boolean sheetRise() { return SPLIT_RISE && side && fullK <= 0.001f && stageT >= 1f && openTarget >= 1f; }

    /** How far the rising panel travels: from just under the window's bottom to its place. */
    float riseSpan() {
        // (the window's height, not this view's: shown for the drag it is not laid out yet, 0 high, and the span the finger
        // is measured against must not change under it)
        float h = getParent() instanceof View && ((View) getParent()).getHeight() > 0 ? ((View) getParent()).getHeight() : getHeight();
        return Math.max(1f, h + Ui.dpf(8));
    }

    /** How open the player looks (its fades and growth): all the way while it rises, else {@link #openP}. */
    float lookP() { return sheetRise() ? 1f : openP; }

    /** The music bar's drag that opens the panel all the way: the panel's travel, so it moves with the finger. */
    float openDragSpan() { return sheetRise() ? riseSpan() : Ui.dpf(MainActivity.OPEN_DRAG_DP); }

    static int sideInset(int W) { return panelWidth(W) + Math.round(Ui.dpf(SplitRatio.BAND_DP)); }

    /** U1 6.3: the band was dragged to another place: the panel and the pages beside it are laid out once, again. */
    void sideRatioChanged() {
        if (!side || getVisibility() != VISIBLE) return;
        main.setPlayerInset(sideInset(((View) getParent()).getWidth()));
        requestLayout();
        content.requestLayout();
        invalidate();
    }

    /** How far a drag down has taken the side panel toward closing (0..1): the pages beside it follow (splitDrag). */
    private float sideDragK() { return Ui.clamp(dragY / Math.max(1f, getHeight() * 0.5f), 0f, 1f); }

    /** Side panel → the whole window, with cover and controls centred (or beside the open lyrics / queue). */
    void expand() {
        if (revealing && getVisibility() == VISIBLE) {
            // (dragged out with the lyrics open: it is the full screen already, shown right of the boundary; now all of it)
            glideEnd();
            revealing = false;
            sideOnWide = false;
            main.holdReflow(640);
            main.setPlayerInset(0);
            main.onPlayerProgress(openP);
            postDelayed(() -> { if (!side) setLivePanel(0); }, 560);
            requestLayout();
            invalidate();
            return;
        }
        if (!side || getVisibility() != VISIBLE) return;
        side = false;
        sideOnWide = false;
        main.holdReflow(640);
        main.setPlayerInset(0);
        if (sideAnim != null) sideAnim.cancel();
        setPaneK(panel != 0);
        int pw = getParent() instanceof View ? ((View) getParent()).getWidth() : getWidth();
        if (livePanelPx > 0 && livePanelPx >= pw - Ui.dp(2)) {
            // (user 12-03 19:52, a recording, "확장시킬때 끝에 가져다 놨을때 마지막에 다시 리프레시? 또잉": dragged out to the
            // edge the panel is the whole window already and looks as the full screen does; the 520ms side-to-full morph
            // that ran from there hid the plateau, the strip and the lyrics line and grew the cover for a moment before
            // putting them back. Nothing is left to move: it is the full screen at once)
            if (stageAnim != null) stageAnim.cancel();
            stageT = 1f;
            fullK = 1f;
            main.onPlayerProgress(openP);
            content.requestLayout();
            invalidate();
            content.invalidate();
        } else {
            animateStage(1f);
        }
        // (dragged out to the edge: the live width, the whole window by now, stays while the stage changes, so the panel
        // never falls back to its resting width for a frame; user 12-03 "끝까지 끌어 놨을때 리프레시 되는거")
        if (livePanelPx > 0) postDelayed(() -> { if (!side) setLivePanel(0); }, 560);
        requestLayout();
    }

    /** Full screen where the split is the way back: the split handle waits at the window's left edge (user 12-03). */
    boolean fullParked() { return isOpen() && !side && !revealing && tabletWindow(); }

    /** Whole window → back to the side panel, the page beside it usable again. */
    boolean collapse() {
        if (side || !isOpen() || !tabletWindow()) return false;
        side = true;
        main.setPlayerInsetUnderPlayer(sideInset(((View) getParent()).getWidth()));
        animateStage(0f);
        requestLayout();
        return true;
    }

    /**
     * The parked handle dragged out of the full screen (user 12-03, recording, "핸들따라 창 전체가 움직이는건 없네"): the
     * player becomes the side panel at once, as wide as the handle leaves it, and follows the finger from there.
     */
    boolean collapseLive() {
        if (side || !isOpen() || !tabletWindow()) return false;
        side = true;
        // (user 12-03, "출소할때만 있음. 그것도 잘 동작 안함": a 520ms morph ran under the finger, the card shrinking on
        // its own while the panel followed the drag; the side panel is there at once, as wide as the handle leaves it,
        // and the finger alone moves it)
        if (stageAnim != null) stageAnim.cancel();
        stageT = 1f;
        fullK = 0f;
        main.onPlayerProgress(0f);
        requestLayout();
        content.requestLayout();
        invalidate();
        return true;
    }

    /**
     * The side panel's width while the boundary is dragged (px; 0: the place SplitRatio keeps). User 2026-12-03, the
     * Claude app's split as the model ("클로드 안드앱 핸들 움직임이 더 나아"): both sides follow the finger as it drags,
     * not only the line.
     */
    private int livePanelPx;

    int sidePanelW(int W) { return livePanelPx > 0 ? Math.min(W, livePanelPx) : panelWidth(W); }
    /** The panel's width when the handle was taken (see onMeasure). */
    private int liveAnchorW;

    /** The boundary dragged to leave the panel {@code px} wide (0: back to SplitRatio's place). */
    void setLivePanel(int px) {
        if (px == livePanelPx) return;
        if (livePanelPx == 0 && px > 0) liveAnchorW = Math.min(getWidth(), panelWidth(getWidth()));
        boolean ended = px == 0 && livePanelPx > 0;
        livePanelPx = px;
        revealFor(px);
        if (revealing && (glideArtOn || !glide.isEmpty())) {
            int pw = getParent() instanceof View ? ((View) getParent()).getWidth() : getWidth();
            glideK = Ui.clamp((px - liveAnchorW) / (float) Math.max(1, pw - liveAnchorW), 0f, 1f);
            glideApply();
        }
        // (let go: the background and the plateau for the size it rests at)
        if (ended) post(() -> { invalidate(); if (infoCard != null) infoCard.invalidate(); });
        requestLayout();
        content.requestLayout();
        invalidate();
    }

    /**
     * The split dragged wider with the lyrics open (user 12-03 19:53, a recording, "끌어가는 화면에 아무것도 안뜨고 앨범커버,
     * 플래토가 아무것도 없는것에사 나타남 ... 왼쪽 화면이 가사 밑에서 나타나도 좋음"): the room opening at the left was empty
     * and the cover and the plateau came out of nothing at the end. Past the width it was taken at, the player is the
     * full screen already (the lyrics where it has them, the right half, as they were), shown from the boundary to the
     * right edge: the cover's column comes out from under the lyrics as the boundary moves, and going full screen at
     * the end changes nothing. Back to that width or less, the side panel again.
     */
    static final boolean LIVE_REVEAL = true;
    /** The full screen is shown right of the dragged boundary only ({@link #LIVE_REVEAL}). */
    private boolean revealing;

    private void revealFor(int px) {
        int pw = getParent() instanceof View ? ((View) getParent()).getWidth() : getWidth();
        // (user 12-03 20:42, a recording, third time: "확장끝내고 또잉 튀는 리프레쉬": without the lyrics too, the split
        // dragged to the edge was the side panel's layout at the window's width, and the full screen's took over at the
        // end, the cover growing and the plateau gone for a frame. Now past the width it was taken at it is the full
        // screen too, the cover and the controls gliding there with the boundary: at the edge nothing is left to change)
        // (user 12-03 22:01, "뭘 고쳐 이씨": moved to and fro across that width, the two layouts took turns at every
        // crossing; once over it, it stays the full screen until the handle is let go or moved well back)
        int edge = liveAnchorW + (revealing ? -Ui.dp(24) : Ui.dp(1));
        boolean want = LIVE_REVEAL && px > 0 && liveAnchorW > 0 && px > edge
                && pw > 0 && !SplitRatio.thirds(pw / Ui.density) && (revealing || side);
        if (want == revealing) return;
        // (user 12-03 20:29, a recording: "sing, aa 버튼 순간이동. 플레이어 버튼이랑 재생중바도 순간이동": going over to the
        // full screen's layout moved them at once; they now glide from where the side panel had them to the full screen's
        // places with the boundary, see glideCapture)
        if (want && REVEAL_GLIDE) glideCapture(); else glideEnd();
        revealing = want;
        if (stageAnim != null) stageAnim.cancel();
        stageT = 1f;
        side = !want;
        fullK = want ? 1f : 0f;
        // (the lyrics open: the page's state for the layout it goes to set now, not a frame later (keepPanelAcrossLayouts
        // is posted from the measure), when the lyrics were drawn at the other layout's state: gone, user 12-03 22:01)
        if (panel == 1) {
            if (modeAnim != null) modeAnim.cancel();
            if (sideAnim != null) sideAnim.cancel();
            mode = want ? 0f : 1f;
            setPaneK(true);
            panelHost.setAlpha(1f);
        }
        content.requestLayout();
        invalidate();
    }

    private void animateStage(float to) {
        stageFromArt.set(art);
        float from = fullK;
        if (stageAnim != null) stageAnim.cancel();
        stageT = 0f;
        stageAnim = Ui.animate(0f, 1f, 520, Ui.EMPHASIZED, a -> {
            stageT = (float) a.getAnimatedValue();
            fullK = Ui.lerp(from, to, stageT);
            main.onPlayerProgress(openP * fullK);
            invalidate();
            content.invalidate();
        });
    }

    /** Ends a running side panel ↔ whole window change at once (the window size changed under it). */
    private void finishStage() {
        if (stageAnim != null) stageAnim.cancel();
        // (a fold / unfold morph already on its way keeps going)
        if (morphAnim == null || !morphAnim.isRunning()) stageT = 1f;
        fullK = side ? 0f : 1f;
    }

    @Override protected void onMeasure(int ws, int hs) {
        int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
        setMeasuredDimension(W, H);
        // the controls are laid out for the place the player is in: the side panel, or the whole window
        int fw = side ? Math.min(W, sidePanelW(W)) : W;
        // (user 2026-12-03, "가사 열어놓고 땡길때 가사 거기 냅두고 왼쪽창만 나타나면 되잖아": the lyrics open, the panel
        // dragged wider keeps the lyrics as they were, at the right, and the new room at its left shows the background,
        // where the full screen's left column comes; no reflow of the lines under the finger)
        if (side && livePanelPx > 0 && panel == 1 && liveAnchorW > 0 && fw > liveAnchorW) fw = liveAnchorW;
        long t0 = FrameStats.begin("np.measure");
        content.measure(MeasureSpec.makeMeasureSpec(fw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY));
        FrameStats.end("np.measure", t0);
        // (user 2026-12-01, "전체화면에서 곡 정보 아직도 안 열린다": the full window's song info sheet and its tab are
        // children of the player too; measured and laid out nowhere, they stayed 0 x 0 on the device and nothing showed)
        if (wideInfo != null) {
            int iw = Math.min(W - Ui.dp(32), Ui.dp(760)), ih = Math.max(1, H - Ui.statusInset - Ui.dp(8));
            if (infoPane()) {
                // (the right pane of the split: beside the left column, down to the strip)
                // (in the content's own width: beside the split's list the player is only part of the window)
                iw = infoPaneW();
                ih = infoPaneH();
            }
            wideInfo.measure(MeasureSpec.makeMeasureSpec(iw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ih, MeasureSpec.EXACTLY));
        }
        for (View v : new View[]{wideHandle}) {
            if (v == null || v.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) v.getLayoutParams();
            v.measure(lp.width >= 0 ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(W, MeasureSpec.AT_MOST),
                    lp.height >= 0 ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(H, MeasureSpec.AT_MOST));
        }
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int W = r - l, H = b - t;
        content.layout(W - content.getMeasuredWidth(), 0, W, H);
        if (wideInfo != null) {
            int iw = wideInfo.getMeasuredWidth(), it = infoPane() ? infoPaneTop() : Ui.statusInset + Ui.dp(8);
            int il = infoPane() ? infoPaneLeft() : (W - iw) / 2;
            wideInfo.layout(il, it, il + iw, it + wideInfo.getMeasuredHeight());
            placeWideInfo();
        }
        // (the "Song info" tab: top right, across from "back to the split" at the top left; at the bottom it sat on the
        // output chip: user 2026-12-01, "이 기기랑 겹침")
        if (wideHandle != null && wideHandle.getVisibility() != GONE) {
            int w = wideHandle.getMeasuredWidth(), h = wideHandle.getMeasuredHeight();
            int x = W - Ui.dp(16) - w, y = Ui.statusInset + Ui.dp(10);
            wideHandle.layout(x, y, x + w, y + h);
        }
        // (a song change waiting for its mirrors: now for the slots just laid out)
        if (swapHeld) swapWhenReady();
        if (glideWant || (revealing && !glide.isEmpty())) glideMeasure();
    }

    /** The controls glide from the side panel's places to the full screen's as the boundary is dragged ({@link #LIVE_REVEAL}). */
    static final boolean REVEAL_GLIDE = true;
    /** Per child of {@link #content}: its place before (x, y in the player), then its offset and its own translation. */
    private final java.util.IdentityHashMap<View, float[]> glide = new java.util.IdentityHashMap<>();
    private boolean glideWant;
    /** How far the glide has come (0: the side panel's places, 1: the full screen's). */
    float glideK;
    /** The lyrics' buttons (Aa, Sing) before, in the window: their top and right edge (NaN: none). */
    float chipFromY = Float.NaN, chipFromR = Float.NaN;

    private void glideCapture() {
        glideRestore();
        glide.clear();
        int cl = content.getLeft(), ct = content.getTop();
        for (int i = 0; i < content.getChildCount(); i++) {
            View v = content.getChildAt(i);
            if (v.getVisibility() != VISIBLE || v.getWidth() <= 0 || v.getHeight() <= 0) continue;
            // (the lyrics hold still where they are, see lyricsHoldStillBetweenSplitAndFullScreen: not the glide's)
            if (v == panelHost) continue;
            glide.put(v, new float[]{cl + v.getLeft() + v.getTranslationX(), ct + v.getTop() + v.getTranslationY(), 0f, 0f, 0f, 0f, 1f, GLIDE_PLAIN, 0f});
        }
        chipFromY = Float.NaN; chipFromR = Float.NaN;
        if (lyrics != null && lyrics.isShown() && !lyrics.setRect.isEmpty()) {
            lyrics.getLocationInWindow(glideLoc);
            float r = lyrics.singRect.isEmpty() ? lyrics.setRect.right : lyrics.singRect.right;
            chipFromY = glideLoc[1] + lyrics.setRect.top;
            chipFromR = glideLoc[0] + r;
        }
        // (with the lyrics open the cover comes out from under them where the full screen has it, user 12-03 19:53)
        glideArtOn = panel == 0 && art.width() > 1f;
        glideFadeMode = panel != 0;
        glideArtFrom.set(art);
        // (the lyrics page's header cover fades where it is, user 12-03 21:02)
        glideHeadArt = glideFadeMode && fullBleed && art.width() > 1f;
        glideK = 0f;
        glideWant = !glide.isEmpty();
    }
    /** Out over the drag's first half, in over its second (smoothstep each way). */
    static float glideFade(float k) {
        float u = Ui.clamp(Math.abs(k - 0.5f) * 2f, 0f, 1f);
        return u * u * (3f - 2f * u);
    }
    private final Paint glideArtPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path glideArtClip = new Path();
    private final RectF glideArtSrc = new RectF();
    private final android.graphics.Matrix glideArtM = new android.graphics.Matrix();

    /** The lyrics page's small header cover, fading where it was over the drag's first half (user 12-03 21:02). */
    private void drawGlideHeadArt(Canvas c) {
        if (!revealing || !glideHeadArt || glideK >= 0.5f) return;
        Bitmap b = artBmp;
        if (b == null || b.isRecycled() || glideArtFrom.width() < 2f) return;
        float a = glideFade(glideK);
        if (a <= 0.004f) return;
        float side = Math.min(b.getWidth(), b.getHeight());
        glideArtSrc.set((b.getWidth() - side) / 2f, (b.getHeight() - side) / 2f, (b.getWidth() + side) / 2f, (b.getHeight() + side) / 2f);
        glideArtM.setRectToRect(glideArtSrc, glideArtFrom, android.graphics.Matrix.ScaleToFit.FILL);
        glideArtClip.rewind();
        float r = Ui.dpf(6);
        glideArtClip.addRoundRect(glideArtFrom, r, r, Path.Direction.CW);
        int sv = c.save();
        c.clipPath(glideArtClip);
        glideArtPaint.setAlpha(Math.round(255 * a));
        c.drawBitmap(b, glideArtM, glideArtPaint);
        c.restoreToCount(sv);
    }

    /** What a child does in the glide: [7] of its entry. */
    private static final int GLIDE_PLAIN = 0, GLIDE_NEW = 1, GLIDE_RISE = 2, GLIDE_SLIDE = 3, GLIDE_PLATE = 4;
    /** How far the plateau's controls lift half way (dp). */
    static final float GLIDE_LIFT_DP = 14f;
    /** The lyrics page's header cover is drawn fading where it was (user 12-03 21:02). */
    private boolean glideHeadArt;
    /** The cover's place in the side panel when the glide began. */
    private final RectF glideArtFrom = new RectF();
    private boolean glideArtOn;
    /** The lyrics open: the controls fade across instead of sliding over the lines. */
    private boolean glideFadeMode;
    private final int[] glideLoc = new int[2];

    /** After the full screen's layout: each child's way from its place before to its place now. */
    private void glideMeasure() {
        glideWant = false;
        int cl = content.getLeft(), ct = content.getTop();
        // (the lyrics open, user 12-03 21:02: what the full screen shows that the lyrics page did not comes in over the
        // drag's second half; the now-playing strip rises from the bottom as the page beside slides away; the controls
        // on the small plateau go with it to the full screen's plateau)
        if (glideFadeMode) {
            for (int i = 0; i < content.getChildCount(); i++) {
                View v = content.getChildAt(i);
                if (glide.containsKey(v) || v == panelHost || v.getVisibility() != VISIBLE || v.getWidth() <= 0) continue;
                boolean strip = v == actionPill || v == fromArt || v == fromLabel || v == fromName || v == fromCount;
                glide.put(v, new float[]{cl + v.getLeft(), ct + v.getTop(), 0f, 0f, 0f, 0f, 1f, strip ? GLIDE_RISE : GLIDE_NEW, 0f});
            }
        }
        // (worked out again after every layout while the glide lasts: the full screen's places can settle a pass later
        // than the first layout after the glide began, which left the controls at their new places at once)
        java.util.Iterator<java.util.Map.Entry<View, float[]>> it = glide.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<View, float[]> e = it.next();
            View v = e.getKey();
            float[] g = e.getValue();
            boolean first = g[8] == 0f;
            if (v.getParent() != content || (first && v.getVisibility() != VISIBLE && v != miniPlate)) { it.remove(); continue; }
            if (first) {
                if (glideFadeMode && (v == prev || v == play || v == next) && g[7] == GLIDE_PLAIN) g[7] = GLIDE_SLIDE;
                if (v == miniPlate) {
                    g[7] = GLIDE_PLATE;
                    // (its own offset (the foot's drop) stays under the glide)
                    g[4] = g[0] - (cl + v.getLeft());
                    g[5] = g[1] - (ct + v.getTop());
                    g[6] = 1f;
                } else {
                    // (offsets over none of the layout's own: those of the side panel's look are cleared as the full
                    // screen's is applied, see clearSheetLook)
                    g[4] = 0f;
                    g[5] = 0f;
                    g[6] = v.getAlpha();
                }
                g[8] = 1f;
            }
            if (g[7] == GLIDE_PLATE) continue;
            g[2] = g[7] == GLIDE_NEW || g[7] == GLIDE_RISE ? 0f : g[0] - (cl + v.getLeft());
            g[3] = g[7] == GLIDE_NEW ? 0f : g[7] == GLIDE_RISE ? Math.max(Ui.dpf(48), content.getHeight() - v.getTop()) : g[1] - (ct + v.getTop());
        }
        // (the small plateau has no place in the full screen: it goes where play goes, see glideViews)
        float[] pg = glide.get(play), mg = glide.get(miniPlate);
        if (mg != null) {
            mg[2] = pg != null ? -pg[2] : 0f;
            mg[3] = pg != null ? -pg[3] : 0f;
            if (miniPlate.getVisibility() != VISIBLE) miniPlate.setVisibility(VISIBLE);
        }
        glideApply();
    }

    private void glideApply() {
        if (glideWant) return;
        glideViews();
        if (lyrics != null) lyrics.invalidate();
        invalidate();
    }

    private void glideViews() {
        // (user 12-03 20:46, a recording of 0.18.11, "컨셉은 좋은데 이게...": the controls slid over the lyrics on their
        // way across; they fade out where they were over the first half of the drag and in at the full screen's place
        // over the second, nothing crossing the lines)
        // (no lyrics: nothing to cross; they glide with the cover)
        boolean before = glideK < 0.5f;
        float a = glideFadeMode ? glideFade(glideK) : 1f;
        float kk = Ui.clamp(glideK, 0f, 1f);
        float u = 1f - kk;
        // (eased; the plateau's controls lift a little on their way, user 12-03 21:02 "플래토 약간위로 이동하면서 제자리로
        // 따라가기")
        float e0 = kk * kk * (3f - 2f * kk), lift = -Ui.dpf(GLIDE_LIFT_DP) * (float) Math.sin(Math.PI * kk);
        for (java.util.Map.Entry<View, float[]> e : glide.entrySet()) {
            float[] g = e.getValue();
            View v = e.getKey();
            int kind = (int) g[7];
            if (kind == GLIDE_SLIDE) {
                v.setTranslationX(g[4] + g[2] * (1f - e0));
                v.setTranslationY(g[5] + g[3] * (1f - e0) + lift);
                v.setAlpha(g[6]);
            } else if (kind == GLIDE_PLATE) {
                // (from its place to play's new one, fading as the full screen's plateau takes over; its labels first)
                v.setTranslationX(g[4] + g[2] * e0);
                v.setTranslationY(g[5] + g[3] * e0 + lift);
                v.setAlpha(1f - kk);
                miniPlate.labelA = 1f - Ui.clamp(kk * 2.5f, 0f, 1f);
                miniPlate.invalidate();
            } else if (kind == GLIDE_RISE) {
                v.setTranslationX(g[4]);
                v.setTranslationY(g[5] + g[3] * (1f - e0));
                v.setAlpha(g[6] * kk);
            } else if (kind == GLIDE_NEW) {
                v.setTranslationX(g[4]);
                v.setTranslationY(g[5]);
                v.setAlpha(g[6] * (before ? 0f : a));
            } else {
                float m = glideFadeMode ? (before ? 1f : 0f) : u;
                v.setTranslationX(g[4] + g[2] * m);
                v.setTranslationY(g[5] + g[3] * m);
                v.setAlpha(g[6] * a);
            }
        }
    }

    private void glideRestore() {
        if (glideWant) { glideWant = false; return; }
        for (java.util.Map.Entry<View, float[]> e : glide.entrySet()) {
            e.getKey().setTranslationX(e.getValue()[4]);
            e.getKey().setTranslationY(e.getValue()[5]);
            e.getKey().setAlpha(e.getValue()[6]);
        }
    }

    /** The glide over: every child at its own place. */
    private void glideEnd() {
        boolean plate = glide.containsKey(miniPlate);
        glideRestore();
        glide.clear();
        glideK = 0f;
        glideArtOn = false;
        glideHeadArt = false;
        miniPlate.labelA = 1f;
        if (plate && !fullBleed) miniPlate.setVisibility(GONE);
        chipFromY = Float.NaN; chipFromR = Float.NaN;
        if (lyrics != null) lyrics.invalidate();
    }

    /** This gesture began beside the side panel: it is the page's, none of it is the player's. */
    private boolean besideGesture;

    /** How long an opened folded card stays open without a touch on it (user 12-03, "자동으로 안작아지네"). */
    static final long REFOLD_MS = 4000;

    /** The folded card opened by a tap goes back to the bar on its own. */
    private final Runnable refold = this::refoldNow;

    private void refoldNow() {
        if (!foldOpened) return;
        foldOpened = false;
        requestLayout();
        if (content != null) content.requestLayout();
    }

    private void armRefold() { removeCallbacks(refold); postDelayed(refold, REFOLD_MS); }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        // (an opened folded card: a touch on it keeps it open a while longer, a touch anywhere else (the lyrics) folds
        // it back at once)
        if (act == MotionEvent.ACTION_DOWN && foldOpened && infoCard != null && foldAmt < 0.5f) {
            float ex = e.getX() - content.getLeft(), ey = e.getY() - content.getTop();
            boolean onCard = ex >= infoCard.getLeft() && ex <= infoCard.getRight() && ey >= infoCard.getTop() && ey <= infoCard.getBottom();
            if (onCard) armRefold(); else { removeCallbacks(refold); post(refold); }
        }
        // side panel: touches beside it go to the pages, tabs and sidebar underneath (the whole gesture: events after a
        // refused down, as a test or an injector may still send them, change nothing here)
        if (act == MotionEvent.ACTION_DOWN) besideGesture = side && e.getX() < content.getLeft();
        if (besideGesture) return false;
        // (user 12-03 20:50, "그 구분을 없애지고": the lyrics page has one look; a touch no longer hides or brings back
        // its controls)
        if (flipPressGate(e)) return true;
        return super.dispatchTouchEvent(e);
    }

    /** A drag down of the side panel widened the pages already (see the touch handling). */
    private boolean widenedForDrag;

    void close() {
        widenedForDrag = false;
        if (getVisibility() != VISIBLE) return;
        if (wideInfoK > 0f) { if (wideInfoAnim != null) wideInfoAnim.cancel(); setWideInfoK(0f); }
        resetChrome();
        flipBack(false);
        resetSwipe();
        // the pages take the whole width back right away; the panel shrinks into the music bar at its usual place
        if (side) main.squeezePlayer(0, SPLIT_CLOSE_MS);
        miniR.set(dock.miniRect());
        miniArt.set(dock.miniArtRect());
        miniArtR = dock.miniArtRadius();
        Player.setFast(false);
        if (side) animateOpen(0f, SPLIT_CLOSE_MS, MainActivity.FAST_OUT_SLOW_IN);
        else animateOpen(0f, 460, new PathInterpolator(0.3f, 0f, 0.1f, 1f));
        main.syncSplitHandle();
    }

    /** The let-go spring (Phase 4 directive): damping ratio and stiffness, and how long it runs until it is at rest. */
    static final float SPRING_DAMPING = 0.82f, SPRING_STIFFNESS = 450f;
    static final long SPRING_MS = 420L;

    /**
     * A spring from {@code from} to {@code to} starting at {@code v} per second, as an interpolator over {@link #SPRING_MS}:
     * the fraction of the way there at each moment (it may pass 1 a little and come back), exactly 1 at the end.
     */
    static android.animation.TimeInterpolator springTo(float from, float to, float v) {
        float d = to - from;
        if (Math.abs(d) < 0.02f) return MainActivity.FAST_OUT_SLOW_IN;
        double w0 = Math.sqrt(SPRING_STIFFNESS), z = SPRING_DAMPING, wd = w0 * Math.sqrt(1 - z * z);
        // (in fractions of the way: starts 1 short of the end, moving at v / d)
        double u = Math.max(-40.0, Math.min(40.0, v / d));
        double b = (u - z * w0) / wd;
        return f -> {
            if (f >= 1f) return 1f;
            double t = f * SPRING_MS / 1000.0;
            return (float) (1.0 + Math.exp(-z * w0 * t) * (-Math.cos(wd * t) + b * Math.sin(wd * t)));
        };
    }

    private void animateOpen(float to, long ms, android.animation.TimeInterpolator in) {
        if (openAnim != null) openAnim.cancel();
        openTarget = to;
        openAnim = Ui.animate(openP, to, ms, in, a -> setOpenP(Ui.clamp((float) a.getAnimatedValue(), 0f, 1f)));
        openAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean canceled;
            @Override public void onAnimationCancel(android.animation.Animator a) { canceled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (canceled) return;
                // (at rest: the background for this size and the plateau's backdrop, held while it moved)
                if (to > 0f) { invalidate(); if (infoCard != null) infoCard.invalidate(); }
                if (to == 0f) {
                    setVisibility(GONE);
                    dock.setMiniHidden(false);
                    dragY = 0;
                    holdSheet(0f);
                    pageUnder = 0;
                    if (panel != 0) { panel = 0; mode = 0; updatePanelVisibility(); }
                    applyMode();
                    side = false;
                    sideOnWide = false;
                    finishStage();
                }
            }
        });
    }

    private void setOpenP(float v) {
        openP = v;
        // the side panel leaves the header and tabs on screen beside it (and its band slides in with it)
        main.onPlayerProgress(v * fullK);
        if (side && openTarget >= 1f) main.sideSlide(v);
        // (opening by a drag, or going back from one: the pages stay as they are under the panel, which grows over them
        // with the finger; they narrow once, when it is let go (squeezePlayer). User 12-03 19:11, two recordings, "올릴때
        // 탐색창 전환 애니메이션 그지 ... 존나 버벅이네": narrowing them with the finger laid the whole page out again on
        // every move (the stutter) and left a black strip at the top right beside the shrinking header)
        if (marginFollowsOpen) main.splitOpenDrag(0);
        invalidate();
        content.invalidate();
    }

    // ---------------------------------------------------------------- layout
    /** Unfolded foldable / tablet: artwork + controls on the left, lyrics or queue always on the right. */
    boolean wide;
    /**
     * One-column player in a phone-sized window on its side ({@link ScreenClass#landscapePlayer}): the cover on the left,
     * the controls in a column on the right ({@link #colX}, {@link #colW}); lyrics / the queue take the cover's place.
     */
    private boolean land;
    private float colX, colW;
    /**
     * Full-window player on a wide window: 0 = cover + controls centred (no lyrics / queue open), 1 = moved to the left
     * with the lyrics / queue pane beside them. Animated when a pane opens or closes.
     */
    private float sideK = 1f;
    /**
     * User 2026-12-01 ("가사도 오른쪽에 내지 말라고 ... 가사 미리보기에서 확장되는 애니메이션!", the Cider recording): in the full
     * window lyrics and the queue open in place, not in a right pane: the cover shrinks into a thumbnail on the card's
     * title row and they fill the room above the card (beside it in two columns). {@link #inlineK} runs 0 → 1 for that,
     * {@link #sideK} (the old stage 3) stays 0.
     */
    // (user 2026-12-01 evening, "앨범커버/플레이어 왼쪽 가사/재생중 오른쪽 분할은??": on the unfolded and tablet full window
    // the split comes back: the cover and the player card on the left, lyrics / the queue on the right, reached with the
    // same unfolding motion from the preview line. The in-place way stays here, off, for the phone-like look.)
    static final boolean WIDE_INLINE = false;
    /** The card's widest on the one-column full-window player (dp), user 2026-12-02 "플래토만 최대 560dp". */
    static final float V4_CARD_MAX_DP = 560f;
    private float inlineK;
    private final RectF thumbRect = new RectF();
    /** How far the title moves right for the thumbnail on its row. */
    static final float THUMB_DP = 48f, THUMB_SHIFT_DP = 52f;

    /**
     * User 2026-12-01 ("돌렸을때 앨범 왜 자꾸 작게 나와. 이거처럼 해줘 가사 안나올때도", a Cider landscape picture): a two-column
     * full window on its side always has the split's left column (the cover across the half from the top, the card over
     * its foot, the blurred cover behind everything); the right half holds lyrics, the queue or the song info, and with
     * none of them the live lyric lines. Set in {@link #wideSlots}.
     */
    boolean landStage;

    /**
     * User 2026-12-01 evening, the approved v4 mock-up ("플레이어 플래토를 조금 눌러서 짧게 만들고 좌우도 조금 줄이자. 그리고 앨범 커버는
     * 키우고 (가사가 약간 침범해도 ㄱㅊ) 상하 미러는 커버화면거 그대로, 좌우는 메인 컬러 두개쯤 그라데이션 블러", then "ㄱㄱ"): the
     * one-column full window (unfolded upright, the tablet's panel) with only the cover: a bigger square cover from under the
     * status bar to the lyric line, the phone's mirrors above and below it, the cover's two main colours as a gradient on
     * both sides under the phone's darkening, and a shorter, narrower card.
     */
    static final boolean WIDE_COVER_V4 = true;
    private boolean wideCover() { return WIDE_COVER_V4 && wide && !twoCol && !landStage && !WIDE_INLINE; }
    /** v4 card: its contents (buttons, title and artist) at 0.92 in the one-column stage; 1 elsewhere. */
    private float v4Scale = 1f;
    private float titleBaseSp = -1f, artistBaseSp = -1f;

    private void syncV4Scale() {
        float sc = wideCover() && sideK < 0.5f ? 0.92f : 1f;
        if (sc == v4Scale) return;
        float sd = getResources().getDisplayMetrics().scaledDensity;
        if (v4Scale == 1f) { titleBaseSp = title.getTextSize() / sd; artistBaseSp = artist.getTextSize() / sd; }
        v4Scale = sc;
        if (titleBaseSp > 0f) {
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, titleBaseSp * sc);
            artist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, artistBaseSp * sc);
        }
        content.requestLayout();
    }

    /** v4 card: top padding (dp) above the title. */
    private float cardPadT2 = 18f;

    private void setPaneK(boolean open) {
        sideK = !WIDE_INLINE && open ? 1f : 0f;
        inlineK = WIDE_INLINE && open ? 1f : 0f;
    }
    private ValueAnimator sideAnim;
    private int baseTitleW;

    // full-window (wide) slots: stage 2 = centred, stage 3 = the whole cover at the top left + info card + right pane
    private final RectF art2 = new RectF(), art3 = new RectF();
    /**
     * Stage 3's left half around the cover ({@link #art3}): below it, the reflection's place ({@link #stageFill}); beside a
     * cover narrower than the half (a landscape half), the gap ({@link #stageGap}, empty otherwise); the status-bar wash's
     * and the top band's heights over it; the half's width and the window's height.
     */
    private final RectF stageFill = new RectF(), stageGap = new RectF();
    private float stageWashH, stageBandH, stageHalf, stageH;
    /**
     * Stage 3 with the cover above the card (both the same width, user 2026-12-01): set when the whole cover at the
     * half's width would reach under the card. Rounded cover, no wash, band or gap around it.
     */
    boolean stageCard;
    /** Between the cover and the card (dp). */
    static final float STAGE_CARD_GAP_DP = 14f;
    /** The gap between the wide card and the strip docked under it. */
    static final float STRIP_DOCK_GAP_DP = 8f;
    static final float STAGE_CARD_MIN_W = 280f;
    /** Tablet on its side, stage 3: progress bar → transport row and transport → volume row in the tighter card. */
    static final float TIGHT_TRANSPORT_DP = 66f, TIGHT_VOLUME_DP = 50f;
    /** From the progress bar's line to the transport's centre in the card (was 74dp; user 2026-12-02 "얇게"). */
    static final float CARD_TRANSPORT_DP = 66f;
    /** A phone on its side: the opened card's transport and foot (dp; user 12-03 "너무 두껍고"). */
    static final float PHONE_SIDE_TRANSPORT_DP = 54f, PHONE_SIDE_FOOT_DP = 30f;
    static final float STAGE_CARD_RADIUS_DP = 16f;
    private float seekW2, volW2, ctrl2Y, seek2Y, title2Y, corner2Y;
    private float cardX, cardY, cardW, cardH, seek3Y, ctrl3Y, vol3Y;
    /** Stage 2's info card: behind the centred title, progress bar and transport. */
    private final RectF card2 = new RectF();
    /** Narrower full-window player: the corner controls get their own row under the transport. */
    private boolean cornersBelow;

    /** Stage 2's card: the title row to the progress bar (user 2026-12-01: a little closer than the 100dp it was). */
    static final float TITLE_TO_SEEK_DP = 82f;
    /** The right column's card height and its short-window cut (stage 2), for landB's card under the cover. */
    private float landCardH2, landCardCut2;
    /** Two columns on a short window: how much the card's rows close up (dp), title to bar and bar to transport. */
    static final float SHORT_CARD_CUT_DP = 30f;
    /** A phone on its side: the right column's card this much shorter again (user 12-03 22:41). */
    static final float PHONE_SIDE_CARD_CUT_DP = 16f;
    /** Two columns on a short window: the strip's height (dp) instead of {@link #WIDE_STRIP_H_DP}. */
    static final float SHORT_STRIP_H_DP = 54f;   // (46, +18%: user 12-03)

    private void wideSlots(int W, int H, float top) {
        WIDE_STRIP_H_DP = Dock.tabletFor(W, H) ? WIDE_STRIP_H_TABLET_DP : WIDE_STRIP_H_TALL_DP;
        float side = Ui.dpf(24);
        bottomY = H - Ui.navInset - Ui.dpf(20);
        cornersBelow = W < Ui.dpf(900);
        // ---- stage 2 (user 2026-12-01, "플레이어 안 구성요소 어디든 통일. 그게 플래토 디자인의 핵심"): one card as on the
        // lyrics card and in two columns: title · artist with ♡ · … on their row, the progress bar, the transport and
        // the volume. Under it the song info strip (where it plays from, the output) with the lyrics button beside it.
        seekW2 = Math.min(Ui.dpf(560), W - Ui.dpf(96));
        // (v4: about 38dp narrower on each side, the strip under it with it)
        boolean v4 = WIDE_COVER_V4 && !WIDE_INLINE && !ScreenClass.twoColumnPlayer(W, H);
        float seekFull = seekW2;
        if (v4) seekW2 = Math.max(Ui.dpf(280), seekW2 - Ui.dpf(76));
        volW2 = seekW2;
        float rowCy = bottomY - Ui.dpf(WIDE_STRIP_H_DP / 2f);
        vol2Y = rowCy - Ui.dpf(WIDE_STRIP_H_DP / 2f + 14 + 52);
        ctrl2Y = vol2Y - Ui.dpf(56);
        if (!volOn()) {
            // (no volume row: the card ends 44dp under the transport's middle; vol2Y + 52 stays the card's bottom)
            ctrl2Y = rowCy - Ui.dpf(WIDE_STRIP_H_DP / 2f + 14 + (v4 ? 40 : 44));
            vol2Y = ctrl2Y - Ui.dpf(v4 ? 12 : 8);
        }
        corner2Y = rowCy;
        // (v4: the rows closer and the paddings smaller, the bottom edge where it was: about 15% shorter)
        seek2Y = ctrl2Y - Ui.dpf(v4 ? 68 : 82);
        title2Y = seek2Y - Ui.dpf(v4 ? 72 : TITLE_TO_SEEK_DP);
        cardPadT2 = v4 ? 13f : 18f;
        star2Y = title2Y;
        twoCol = ScreenClass.twoColumnPlayer(W, H);
        boolean wasLand = landStage;
        landStage = !WIDE_INLINE && twoCol && W > H;
        // (user 2026-12-03 01:00 KST, a phone on its side, "플래토 동작 망가짐 / 가사 이상하게 나옴": the phone follows the
        // same rule as the tall windows, the whole card on the right with the lyric preview above it, the folded one under
        // the cover with a pane open; its cover is sized so the folded card fits under it, see phoneSide)
        landSwap = LAND_SWAP;
        phoneSide = landStage && H < Ui.dpf(LAND_FOLD_MAX_H_DP);
        if (wasLand != landStage) post(this::updateReflection);
        col2X = W / 2f;
        float stripH2 = Ui.dpf(WIDE_STRIP_H_DP);
        if (twoCol) {
            // (U1 7.1: the right half's column, centred top to bottom above the lyrics · queue row)
            float colW = Math.min(Ui.dpf(520), W / 2f - 2 * Ui.dpf(40));
            seekW2 = colW;
            volW2 = colW;
            col2X = W * 0.75f;
            row2Y = bottomY - Ui.dpf(WIDE_STRIP_H_DP / 2f);
            // (user 2026-12-01: up to three lines of the live lyric where there is room, above the card, not on it)
            float lineH = Ui.sp(22) * 1.3f * 3f;
            // (user 2026-12-01, "구성요소 언밸런스": the card as compact as the lyrics card, ♡ · … on the title's row, and
            // centred on the cover's middle; the lyric lines above it)
            // (+4dp: the progress bar's view (its wave rises above the line) cleared the artist line by -4dp)
            float cardH2 = Ui.dpf(18 + TITLE_TO_SEEK_DP + 4 + 82 + (volOn() ? 56 + 52 : 44));
            // (user 2026-12-02, Fold cover screen on its side: "가사 잘리고 하는데 플래토 축소. 가사 줄 수 제한 넣어줘": on a
            // short window the card's rows close up (title to bar, bar to transport) so the live lines keep room above it)
            float cut2 = 0f;
            if (row2Y - Ui.dpf(40) - cardH2 < top + Ui.dpf(24) + lineH + Ui.dpf(10)) {
                cut2 = Ui.dpf(SHORT_CARD_CUT_DP);
                cardH2 -= cut2;
                // (and the strip at the foot a little thinner: it stood nearly as tall as the card)
                stripH2 = Ui.dpf(SHORT_STRIP_H_DP);
                row2Y = bottomY - stripH2 / 2f;
            }
            landCardH2 = cardH2;
            landCardCut2 = cut2;
            float m2 = Ui.dpf(32);
            float cover2 = Math.max(Ui.dpf(120), Math.min(W / 2f - 2 * m2, bottomY - top - 2 * m2));
            float coverCy = (top + bottomY) / 2f;
            // (user 2026-12-01, "가사 미리보기 나오면 센터가 안맞음": with the preview, the lines and the card together are
            // centred on the cover's middle)
            float above = nowLine != null && nowLine.hasLines ? lineH + Ui.dpf(10) : 0f;
            float cardTop = coverCy - cardH2 / 2f + above / 2f;
            cardTop = Math.max(cardTop, top + Ui.dpf(24) + lineH + Ui.dpf(10));
            cardTop = Math.min(cardTop, row2Y - Ui.dpf(40) - cardH2);
            cardPadT2 = 18f;
            title2Y = cardTop + Ui.dpf(18);
            // (the cut comes out of the empty gap between the bar's times and the transport first)
            seek2Y = title2Y + Ui.dpf(TITLE_TO_SEEK_DP + 4);
            ctrl2Y = seek2Y + Ui.dpf(82) - cut2;
            star2Y = title2Y;
            vol2Y = ctrl2Y + Ui.dpf(volOn() ? 56 : -8);
            if (phoneSide) {
                // (user 12-03 22:41, a phone on its side: "플래토와 간격이 크고 플래토 높이도 높아서 상단바랑 붙고, 세줄표시는
                // 안됨": the card's rows a little closer (artist to the bar 10dp, the times to the transport 6dp), so the
                // preview over it has room for its rows under the status bar)
                seek2Y -= Ui.dpf(PHONE_SIDE_CARD_CUT_DP - 6);
                ctrl2Y -= Ui.dpf(PHONE_SIDE_CARD_CUT_DP);
                vol2Y -= Ui.dpf(PHONE_SIDE_CARD_CUT_DP);
            }
            corner2Y = row2Y;
        }
        // the strip and the lyrics button beside it, centred under the card ("좌우 조금 줄여서": the card's width, not
        // the window's)
        // (user 2026-12-01, "전체화면 가사버튼 필요없음": the lyrics open from the preview line or the cover; the strip takes
        // the card's whole width)
        float rowW = seekW2 + Ui.dpf(48), stripW = rowW;
        float rl = col2X - rowW / 2f, sh = stripH2;
        wideStripRect.set(rl, corner2Y - sh / 2f, rl + stripW, corner2Y + sh / 2f);
        // (U1 6.4 / 3.4: the live lyric line between the cover and the title, centred, up to two lines growing upward;
        // the cover keeps its size, a second line climbs onto it over a dark band)
        // (user 2026-12-01: the line sat on the top of the stage card; it ends above the card, card2's top less 10dp)
        float lineBottom2 = title2Y - Ui.dpf(cardPadT2 + 10);
        boolean tr3 = nowLine != null && nowLine.hasTrans;
        nowLineRect.set(col2X - seekW2 / 2f, lineBottom2 - (twoCol || tr3 ? NOW_LINE_ROOM_SP() : Ui.sp(22) * 1.3f * 2f), col2X + seekW2 / 2f, lineBottom2);
        // (user 2026-12-02, "가사 줄 수 제한": two columns, the lines never reach under the status bar; NowLine shows only
        // as many rows as its height holds, see rowRoom)
        if (twoCol) nowLineRect.top = Math.min(nowLineRect.bottom - Ui.sp(22) * 1.3f, Math.max(nowLineRect.top, top + Ui.dpf(4)));
        if (twoCol) {
            // (U1 7.1: a big square as tall as the window lets it be, in the middle of the left half)
            float m = Ui.dpf(32);
            float size = Math.max(Ui.dpf(120), Math.min(W / 2f - 2 * m, bottomY - top - 2 * m));
            float cy = (top + bottomY) / 2f;
            art2.set(W / 4f - size / 2f, cy - size / 2f, W / 4f + size / 2f, cy + size / 2f);
        } else {
        // (user 2026-12-01: the lyric lines get their own room between the cover and the card (two rows), the cover
        // moves up for it instead of the lines climbing onto it over a dark band)
        // (user 2026-12-01, "가사 띄우고 앨범아트 최대 안되는": as big as the room lets it be, up to the window's margins;
        // it starts 16dp under the status bar, or under the back-to-split button when it would reach that corner)
        boolean lines2 = nowLine != null && nowLine.hasLines;
        float coverBottom = lines2 ? lineBottom2 - Ui.sp(22) * 1.3f * (tr3 ? 3f : 2f) - Ui.dpf(8) : title2Y - Ui.dpf(18 + 24);
        float coverTop = top + Ui.dpf(16);
        if (v4) {
            // (v4: from just under the status bar down to the sung line's top; the line above it may lie on the cover)
            coverBottom = lines2 ? lineBottom2 - Ui.sp(22) * 1.3f * (tr3 ? 2f : 1f) : title2Y - Ui.dpf(cardPadT2 + 16);
            coverTop = top;
        }
        float size = Math.max(Ui.dpf(120), Math.min(W - Ui.dpf(48), coverBottom - coverTop));
        if ((W - size) / 2f < Ui.dpf(64)) {
            coverTop = top + Ui.dpf(56);
            size = Math.max(Ui.dpf(120), Math.min(W - Ui.dpf(48), coverBottom - coverTop));
        }
        float y0 = Math.max(coverTop, coverBottom - size - Math.max(0f, (coverBottom - coverTop - size) / 2f));
        // (v4, user 2026-12-01 "상단은 상단바만큼만 반사하고 하단 반사가 많아야해": the cover from just under the status bar,
        // the spare height to the reflection under it)
        if (v4) y0 = coverTop;
        // (user 2026-12-02, unfolded inner screen upright: "메인화면 세로도 동일하게. 앨범 최대로 보여줘": as on the cover
        // screen, the cover spans the window's width from under the status bar and runs on under the lyric line and the
        // card, whose glass shows its mirror through; no room kept for the mirror)
        if (v4) size = Math.max(Ui.dpf(120), Math.min(W, bottomY - coverTop));
        art2.set((W - size) / 2f, y0, (W + size) / 2f, y0 + size);
        {
            // (not only v4: user 2026-12-01, "플래토 너비 = 앨범 너비 외워", seen on upright 4:3 / square inner screens where
            // the card stood wider than the cover above it)
            // (user 2026-12-01, tablet: "플래토 정렬 안맞는건": the cover, the card and the strip share the same left and
            // right edges: one width, the cover's where the card can take it (up to the card's width before v4 narrowed
            // it), the cover cut down to the card's otherwise; the cover keeps its foot)
            float rw = Math.max(Ui.dpf(STAGE_CARD_MIN_W + 48), Math.min(size, seekFull + Ui.dpf(48)));
            // (v4: the card as wide as the full-width cover, "플래토 너비 = 앨범 너비")
            // (user 2026-12-02, decision "플래토만 최대 560dp": on a wide full screen the cover keeps the window's width
            // and the card stops at V4_CARD_MAX_DP, centred under it: the one exception to "플래토 = 앨범 폭")
            // (user 2026-12-02 on the Fold6, "전체화면 앨범커버 너어어무 큼. 상하좌우 미러는 어디?": the cover too stops at
            // V4_CARD_MAX_DP, centred, the mirrors round it; the card floats PLATEAU_FLOAT_DP inside its edges)
            if (v4) {
                float cov = Math.min(size, Ui.dpf(V4_CARD_MAX_DP));
                if (size > cov) art2.set((W - cov) / 2f, art2.top, (W + cov) / 2f, art2.top + cov);
                rw = cov - 2f * Ui.dpf(PLATEAU_FLOAT_DP);
            }
            if (size > rw && !v4) art2.set((W - rw) / 2f, art2.top, (W + rw) / 2f, art2.top + rw);
            seekW2 = rw - Ui.dpf(48);
            volW2 = seekW2;
            float rl2 = col2X - rw / 2f;
            wideStripRect.set(rl2, wideStripRect.top, rl2 + rw, wideStripRect.bottom);
            nowLineRect.set(col2X - seekW2 / 2f, nowLineRect.top, col2X + seekW2 / 2f, nowLineRect.bottom);
        }
        }
        // ---- stage 3: the whole cover (never cropped) at the top of the left half, under the status-bar wash and the top
        // band; its reflection fills the rest of the half (fading out at the half's right edge); a card holds song + controls
        // (user 2026-12-02, picked on a card: a near-square window on its side (the Fold) splits cover 4 : 6, so the right
        // column holds a card as wide as the one under the cover; its own key, so an older 50% pick does not hold it)
        // (user 2026-12-02, "탭 도 4:6": every screen on its side, the Tab too, not only the near-square Fold)
        stageShare = landStage
                ? SplitRatio.get(STAGE_LAND_KIND, W / Ui.density, SplitRatio.STOPS, 0.4f)
                : SplitRatio.get("stage", W / Ui.density, SplitRatio.STOPS);
        // (user 12-03, "이제 5:5라서 플래토 사이즈 동일해야": a tall window on its side (the 폴드 울트라, the tablet) is half
        // and half, the cover's column and the right one alike)
        if (landB()) stageShare = 0.5f;
        // (user 12-03 01:42 KST, the 폴드 울트라 upright with the lyrics open, cover column narrower than half: "세로에서도
        // 5:5 고정할거니까": upright the full window's two columns are half and half too, whatever ratio was kept)
        if (!landStage) stageShare = 0.5f;
        // (user 2026-12-02, the Tab on its side, "3.3 6.6 해놓고 3.3 3.3 3.3 되면 어떰": pages 1/3 beside the player's 2/3;
        // with lyrics / info open in that panel, cover and lyrics halve it, so all three are a third of the window)
        if (isSide() && getParent() instanceof View && SplitRatio.thirds(((View) getParent()).getWidth() / Ui.density)) stageShare = 0.5f;
        // (user 12-03 16:35 KST, the tablet's full window on its side: one pane open, cover 4 : pane 6 ("앨범 커버가 4"); two
        // panes, a third each ("두개 띄워서 1:1:1"); the preview keeps its half and half)
        if (tabletFull) stageShare = Ui.lerp(stageShare, Ui.lerp(TABLET_ONE_PANE_STAGE, 1f / 3f, pane2K), Ui.clamp(sideK, 0f, 1f));
        float half = W * stageShare, s = top;
        Bitmap ab = artBmp;
        float aspect = ab != null && !ab.isRecycled() && ab.getHeight() > 0 ? ab.getWidth() / (float) ab.getHeight() : 1f;
        float cw3 = half, ch3 = half / aspect;
        // (wide: only the status bar's height above the cover, the rest under it: user 2026-12-01)
        float band3 = 0f;
        float top3 = s + band3;
        if (top3 + ch3 > H) {
            // wider than the window is tall under the status bar (a landscape half): as tall as that, a gap beside it
            band3 = 0f;
            top3 = s;
            ch3 = Math.max(1f, H - s);
            cw3 = ch3 * aspect;
        }
        // (user 2026-12-01, "가운데 분할 블러 ... 지금은 앨범이 조금 넘어감. 약간 앨범이 작아지게(처음처럼 너무 작아지면
        // 안됨)": on its side the cover, with its melt, crossed the middle; 8% smaller, from the same top left corner)
        if (landStage) { cw3 *= LAND_COVER_SCALE; ch3 *= LAND_COVER_SCALE; }
        art3.set(0, top3, cw3, top3 + ch3);
        stageFill.set(0, art3.bottom, half, H);
        stageGap.set(Math.min(half, art3.right), 0, half, H);
        stageWashH = s;
        stageBandH = band3;
        stageHalf = half;
        stageH = H;
        {
            // stage 3: the strip and the lyrics button under the right pane
            float rowW3 = Math.min(W - half - 2 * side, Ui.dpf(520)), sw3 = rowW3;
            float l3 = (half + W) / 2f - rowW3 / 2f, cy3 = bottomY - Ui.dpf(WIDE_STRIP_H_DP / 2f);
            wideStrip3.set(l3, cy3 - Ui.dpf(WIDE_STRIP_H_DP / 2f), l3 + sw3, cy3 + Ui.dpf(WIDE_STRIP_H_DP / 2f));
        }
        // (user 2026-12-01, Fold split: "플래토 여백 너무 크지 않아? ... 좌우 ... 플래토 자체 크기도": 16dp from the column's
        // edges, not 24, with 12dp inside)
        float cardSide = landStage ? side : Ui.dpf(CARD_SIDE_DP);
        cardW = Math.min(half - cardSide * 2, Ui.dpf(420));
        cardX = cardSide;
        // (the quality badge's row; without it still room enough that the progress bar's view clears the artist line)
        // (user 2026-12-02, "플래토 전체 디자인을 좀 얇게 고치자. 지금은 이유 없이 위로 높다": the badge rides between the
        // times (U1 3.3) and keeps no row of its own; the transport sits closer under the times)
        float b = Ui.dpf(18);
        float g = Ui.dpf(10);   // One UI: the round play button needs more room under the output chip
        // (U1 6.5: always the whole card, song info and every control)
        // (user 12-03, a phone on its side, "컨트롤을 위해 플래토 키우는거. 일단 너무 두껍고": the card a tap opens out of
        // the bar there is ~10% thinner: the transport's room and the foot's a little less (the bar's touch area keeps
        // its room under the artist line))
        float trD = phoneSide ? PHONE_SIDE_TRANSPORT_DP : CARD_TRANSPORT_DP, footD = phoneSide ? PHONE_SIDE_FOOT_DP : 40f;
        float cardHf = Ui.dpf(62) + b + g + Ui.dpf(10 + trD + footD + (volOn() ? 58 : 6));
        // (user 12-03 11:53, 폴드 울트라 on its side, "플래토 폭은 같은데 높이가 다르다?": where the card is the same width in
        // both columns (landB) it is the right column's card under the cover too, its rows where they are there)
        if (landB() && landCardH2 > 0f) cardHf = landCardH2;
        cardH = cardHf;
        // (user 2026-12-01, "플래토 위치 조금만 올려서 밸런스": a little above the window's foot)
        // (user 2026-12-01: the strip docks under the card, so the card sits a strip and a gap above the foot)
        cardY = bottomY - Ui.dpf(WIDE_STRIP_H_DP + STRIP_DOCK_GAP_DP) - cardH;
        stageCard = art3.bottom > cardY - Ui.dpf(STAGE_CARD_GAP_DP);
        // (user 2026-12-01, tablet on its side, "미러 왜 안들어가 ... 앨범은 왜 작아져": on its side the cover fills the left
        // half whatever Settings > Full-screen mirror says (a device left on "Short" or "None" got the small cover above
        // the card and no mirror)
        boolean fullCol = IMMERSIVE && (landStage || WIDE_MIRROR_FULL.equals(wideMirror));
        boolean tightCard = false;
        if (fullCol) {
            // (user 2026-12-01, tablet on its side, "전체화면 앨범커버 이상함": where the column cannot hold the cover at
            // its full width (a smaller square cut by the top edge, its mirror showing through the card) the cover sits
            // whole above the card instead)
            float roomAll0 = cardY - Ui.dpf(STAGE_CARD_GAP_DP) - s;
            // (not on its side: there the cover keeps the column's width and the card lies over its foot, as in Cider)
            if (roomAll0 < half * 0.88f && !landStage) { fullCol = false; stageCard = true; }
        }
        if (fullCol) {
            // (Settings > Full-screen mirror, "Fill the left column": the cover from the top edge across the whole column,
            // under the status bar and its band mirrored up, the long mirror down behind the card; as on the phone, the
            // band gives way first, then a crop of up to 12%, then a whole square with blurred gutters)
            stageCard = false;
            float roomAll = cardY - Ui.dpf(STAGE_CARD_GAP_DP) - s;
            // (user 2026-12-01: only the status bar's height mirrored above the cover; the reflection takes the room below)
            // (user 2026-12-01, Fold: "앨범 너무 위로 가있네. 상단바 바로 아래 붙어있는거 아니야? 여유 있으니 좀 줘도": where
            // the column has height to spare, the cover comes down from the status bar the way the phone's does,
            // {@link #autoTopBand}, the band above it mirrored)
            // (user 12-03, the 폴드 울트라 upright with lyrics open, "이건 걍 커버랑 똑같으면 되겠지?": the phone-shaped left
            // column places its cover and mirrors exactly as the cover screen's player does: Cider's share above it, no
            // least band of its own)
            float band = (float) Math.floor(autoTopBand(Math.max(0f, roomAll - half), phoneTopShare(Math.max(0f, roomAll - half), half),
                    0f, Ui.dpf(TOP_SHARE_MIN_FREE_DP)));
            // (the fixed rule: on a wide split the cover fills the column's width and never shrinks for the card or the
            // mirror; where the room runs short the card lies over its foot, folding while the lyrics are open)
            float h = half;
            float w = half;
            float x = (half - w) / 2f;
            art3.set(x, s + band, x + w, s + band + h);
            if (landStage) {
                // (on its side, Cider-like: the whole cover, never cropped, as wide as the half where the window is tall
                // enough, from under the status bar's band; the card lies over its foot; a cover held by the window's
                // height leaves the blurred cover beside it)
                float hFull = half / aspect;
                // (user 2026-12-01, tablet on its side: "상단은 상단바만큼만 반사하고 하단 반사가 많아야해": the cover starts
                // right under the status bar, whose height alone is mirrored up; the room left goes to the reflection below)
                // (and a share of the height to spare above it, as upright: user 2026-12-01, "앨범 너무 위로")
                // (the rule: on its side 1:1; the cover keeps the half's width, never shrunk for the mirror)
                // (user 2026-12-02, Fold on its side, "상단 미러 줄이고 앨범을 위쪽으로": the free height is counted down to
                // the card, as the rule says, not to the window's bottom: where the card lies over the cover's foot there
                // is none, so the cover starts right under the status bar)
                // (LAND_SWAP: the card under the cover ends on the strip's bottom line (A), lower than cardY here: the free
                // height runs down to where it will be)
                float cardTop = landSwap && wideStripRect.height() > 0f ? Math.max(cardY, wideStripRect.bottom - cardH) : cardY;
                band = (float) Math.floor(autoTopBand(Math.max(0f, cardTop - Ui.dpf(STAGE_CARD_GAP_DP) - s - hFull), topShare(true), 0f,
                        Ui.dpf(TOP_SHARE_MIN_FREE_DP)));
                h = Math.max(Ui.dpf(96), Math.min(hFull, H - s - band));
                w = h * aspect;
                art3.set(0f, s + band, w, s + band + h);
                if (phoneSide) {
                    // (user 2026-12-03 01:00 KST, a phone on its side: "펀치홀 대응 없음 상단바에 이상한 블러(앨범 풀사이즈
                    // 아님)", "플래토 동작 망가짐": the whole cover from the window's top (under the status bar, no blurred band
                    // over it), clear of the camera's cutout at the left edge, and only as tall as leaves the folded card
                    // (lyrics / queue / song info open) room under it, so the card never lies over the cover)
                    float cH = Ui.dpf(WIDE_STRIP_H_DP);
                    // (user 12-03, a phone on its side, "가로 앨범크기...": the card's foot was taken before the card moved
                    // down onto the strip's line, so the cover was sized for a card ~65dp higher than it ends and left that
                    // room empty under it; the folded card ends on the strip's bottom line, the cover fills down to it)
                    float cardBot = cardY + cardH;
                    if (landSwap && wideStripRect.height() > 0f) cardBot = Math.max(cardBot, wideStripRect.bottom);
                    float foot = cardBot - cH - Ui.dpf(STAGE_CARD_GAP_DP);
                    // (user 12-03, a phone on its side, "커버 앨범아트는 왜저래": the cover sat in the top left corner under
                    // the status bar's icons; the whole cover is in view, clear of the status bar (as far below the window's
                    // foot), centred top to bottom, and centred in the column clear of the camera's cutout)
                    float sb = Math.max(s, Ui.dpf(8));
                    h = Math.max(Ui.dpf(96), Math.min(Math.min(foot - sb, H - 2f * sb), half / aspect));
                    w = h * aspect;
                    band = 0f;
                    float y0 = Math.max(sb, Math.min((H - h) / 2f, foot - h));
                    // (user 12-03 12:37, "걍 펀치홀 여백 없앨까?": no room kept for the camera's cutout, see below)
                    float x0 = Math.max(0f, (half - w) / 2f);
                    // (user 12-03 12:39, "이거 축소 플래토땜에 앨범 줄은거? 커버에선 그거 무시하고 걍 앨범크기 유지": with a
                    // pane open too the cover keeps this size; the folded card's bar lies over its foot)
                    {
                        // (user 12-03 11:55, a phone on its side, an edited screenshot, "이게 어렵냐": with no pane open the
                        // whole cover runs the window's full height, under the status bar, no mirror above or below it, flush
                        // with the column's right edge; only the leftover strip at the left edge shows the soft cover)
                        // (user 12-03 12:23, "위아래 블러 뭐야": the cover column (0.4 of the window) held the cover to its
                        // width, so it was shorter than the window and blurred bands showed above and below it; the cover
                        // takes the window's full height and reaches past the column where it must, never into the card)
                        // (user 12-03 12:37, "걍 펀치홀 여백 없앨까?": no room kept for the camera's cutout; the cover is
                        // placed the same whichever way the phone is turned, the punch hole over it where it is on the left)
                        h = Math.min(H, W * 0.5f / aspect);
                        w = h * aspect;
                        y0 = (H - h) / 2f;
                        x0 = Math.max(0f, half - w);
                        // (user 12-03 14:15, "바형은 펀치홀 띄워도 되지 않나": on a bar phone, where the cover runs the window's
                        // full height and the window is long enough, the cover steps right by the camera cutout's width; on
                        // narrower windows (a fold's cover screen) the cutout is still ignored)
                        if (Ui.cutL > 0 && h >= H - 0.5f && x0 < Ui.cutL && Ui.cutL + w <= W * 0.5f) x0 = Ui.cutL;
                    }
                    art3.set(x0, y0, x0 + w, y0 + h);
                    stageWashH = 0f;
                }
            }
            // (user 2026-12-01, tablet: "플레이어 정렬 이상": a cover narrower than the column sat centred over a card on the
            // left margin; the card is centred under it, as wide as the cover where that leaves its controls room)
            if (w < half - 0.5f && !landStage) {
                cardW = Math.min(half - cardSide * 2, Math.max(w, Ui.dpf(STAGE_CARD_MIN_W)));
                cardX = (half - cardW) / 2f;
            }
            stageFill.set(0, art3.bottom, half, H);
            stageGap.set(landStage ? Math.min(half, art3.right) : half, 0, half, H);
            stageBandH = band;
            // (user 12-03, "상단바 블러 없애 이 화면은": no blurred wash over the status bar on the B / B-2 screen)
            if (landB()) stageWashH = 0f;
        } else if (stageCard) {
            // (user 2026-12-01, tablet: the card covered the cover's lower part and neither lined up with the other)
            // the cover above the card, as wide as it and on the same left edge, both inside the half's margins; the
            // reflection runs on under the glass card, and no wash or gap beside the edges
            // (user 2026-12-01, tablet on its side: "앨범아트 크게, 그에 맞춰 플레이어 넓게": the cover is held by the
            // window's height, so the card's rows sit closer (the badge rides between the times, no row of its own) and the
            // cover starts nearer the top; the card follows the bigger cover's width)
            tightCard = true;
            cardH = Ui.dpf(62 + 18 + 10) + g + Ui.dpf(TIGHT_TRANSPORT_DP + (volOn() ? TIGHT_VOLUME_DP : 6) + 30);
            cardY = bottomY - Ui.dpf(WIDE_STRIP_H_DP + STRIP_DOCK_GAP_DP) - cardH;
            float availW = half - side * 2, availH = cardY - Ui.dpf(STAGE_CARD_GAP_DP) - (s + Ui.dpf(8));
            // ("Short reflection": room under the cover for a short mirror above the card)
            float shortK = IMMERSIVE && WIDE_MIRROR_SHORT.equals(wideMirror) ? SHORT_REFL : 0f;
            float h3 = Math.max(Ui.dpf(80), Math.min(availH / (1f + shortK), availW / aspect)), w3 = h3 * aspect;
            float cw = Math.min(availW, Math.max(w3, Ui.dpf(STAGE_CARD_MIN_W)));
            float x3 = (half - cw) / 2f;
            cardW = cw;
            cardX = x3;
            float cx = x3 + cw / 2f;
            float b3 = cardY - Ui.dpf(STAGE_CARD_GAP_DP) - h3 * shortK;
            art3.set(cx - w3 / 2f, b3 - h3, cx + w3 / 2f, b3);
            stageFill.set(art3.left, art3.bottom, art3.right, H);
            stageGap.set(half, 0, half, H);
            stageBandH = 0f;
        }
        if (landStage) {
            // (user 2026-12-01, tablet: "플래토 정렬 안맞는건": on its side the card in the split keeps the preview's width
            // and the same margins in the left column as it has in the right one; the strip, the queue and the song info
            // in the right column line up on those edges too)
            // (on the cover: a cover narrower than the half (a short window) has the card centred under it, inside it)
            float colR = Math.max(Ui.dpf(STAGE_CARD_MIN_W) + side * 2, Math.min(half, art3.right));
            float rw = Math.min(colR - side * 2, seekW2 + Ui.dpf(48));
            cardW = rw;
            cardX = (colR - rw) / 2f;
            float rr = Math.min(W - half - side * 2, seekW2 + Ui.dpf(48));
            float l3 = (half + W) / 2f - rr / 2f;
            wideStrip3.set(l3, wideStrip3.top, l3 + rr, wideStrip3.bottom);
        }
        {
            // (user 2026-12-01, a standing rule: "플래토 크기는 앨범 좌우폭에 맞추는거야 외워": the card is exactly as wide as
            // the cover above it, on its edges, on every layout; a cover narrower than the card's least width has the card
            // centred under it at that width)
            // (user 2026-12-02, "떠 있어야지": PLATEAU_FLOAT_DP inside the cover's edges, never touching the window's)
            float fl = Ui.dpf(PLATEAU_FLOAT_DP);
            // (user 2026-12-02, the Fold on its side with the lyrics open: "블러 기준 좌우 대칭 안맞지 않나? 블러 때문이면 블러도
            // 포함시키고" (the card in the left column): where the cover melts on past its right edge (outBleed), the cover
            // as seen runs to the melt's end; the card spans that, PLATEAU_FLOAT_DP in from both ends)
            float vis = landStage ? art3.width() * LAND_BLEED_SHARE : 0f;   // (on its side the melt is always there; upright it grows in with the pane)
            // (user 12-03, a phone on its side, "플래토 축소 이상해짐": the folded card ran past the cover over its melt; on a
            // phone it stays on the cover's own edges)
            if (phoneSide) vis = 0f;
            float lim = half + vis;
            float cw = Math.max(Ui.dpf(STAGE_CARD_MIN_W), art3.width() + vis - 2f * fl);
            // (user 2026-12-02, a phone on its side, "펀치홀이랑 조금 겹침": clear of the camera's cutout at the left edge)
            float flL = fl + Ui.cutL;
            cardW = Math.min(cw, lim - fl - flL);
            cardX = Ui.clamp((art3.left + art3.right + vis) / 2f - cardW / 2f, flL, Math.max(flL, lim - cardW - fl));
            if (landB()) {
                // (user 12-03, the 와이드 폴드 on its side, "좌우 플래토 길이 왜 다름? 좌측갈때 침범하는거 이제 고치기": one card
                // width in both columns, the narrower right one's (past the melt, PLATEAU_FLOAT_DP from both its ends); in
                // the left column it is centred under the cover and its melt, clear of the parked handle at the left edge)
                float seamB = art3.right + vis;
                float rAvail = W - Ui.cutR - seamB - 2f * fl;
                float lL = fullParked() ? Math.max(flL, Ui.dpf(MainActivity.PARKED_X_DP + 12)) : flL;
                cardW = Math.min(Math.max(Ui.dpf(STAGE_CARD_MIN_W), Math.min(cardW, rAvail)), lim - fl - lL);
                cardX = Ui.clamp((art3.left + art3.right + vis) / 2f - cardW / 2f, lL, Math.max(lL, lim - cardW - fl));
            }
            // (user 2026-12-01, "플래토 너무 붙었음. 여유공간은 줄것": where the cover runs to the window's edge, the card
            // keeps a margin on both sides of it, centred under the cover)
            // (user 2026-12-02 on the Fold6, "플래토 작음": the card is exactly the cover's width there too; the 16dp margins
            // it kept where the cover runs to the window's edge ("플래토 너무 붙었음") made it look too small)
            // (user 2026-12-02, landscape Fold6 with the lyrics open, "플래토 작음": on its side too the card under the cover
            // is exactly the cover's width; the earlier "폭 좌든 우든 유지" (one width in both columns) gave it the narrower
            // right column's width there; the preview's card in the right column keeps that column's width)
        }
        seek3Y = cardY + Ui.dpf(62) + (tightCard ? Ui.dpf(18) : b) + Ui.dpf(10);
        ctrl3Y = seek3Y + g + Ui.dpf(tightCard ? TIGHT_TRANSPORT_DP : phoneSide ? PHONE_SIDE_TRANSPORT_DP : CARD_TRANSPORT_DP);
        if (landB() && landCardH2 > 0f) {
            // (the right column's rows: see title2Y / seek2Y / ctrl2Y)
            seek3Y = cardY + Ui.dpf(18 + TITLE_TO_SEEK_DP + 4);
            ctrl3Y = seek3Y + Ui.dpf(82) - landCardCut2;
        }
        vol3Y = ctrl3Y + Ui.dpf(tightCard ? TIGHT_VOLUME_DP : 58);
        {
            // (the card over the cover folds while the lyrics are open: see animateFold)
            // (user 2026-12-02, "가로모드 플래토 확장축소에 의미가 없음 / 정보량 변동 없음": on its side the card never folds;
            // both forms carried the same rows and the open one hid nothing)
            // (user 2026-12-02, a phone on its side with the queue open, the card over most of the cover: "이럴땐 플래토
            // 축소를 쓰는거야": on its side the card folds after all where it would cover more than half the cover's height,
            // with the lyrics or the queue open; a tall window (tablet, Fold) keeps it whole)
            // (user 2026-12-02, the unfolded Fold on its side: "플래토 축소의 의미가 없음. 전체화면에선 굳이?": only a short
            // window (a phone on its side, under LAND_FOLD_MAX_H_DP) folds it)
            boolean shortSide = landStage && H < Ui.dpf(LAND_FOLD_MAX_H_DP) && cardH > art3.height() * LAND_FOLD_SHARE && (panel == 1 || panel == 2);
            // (user 2026-12-02, the unfolded Fold with the lyrics open: "플래토 축소의 의미가 없음. 전체화면에선 굳이?": an
            // upright wide window keeps the card whole; only the short window on its side folds it)
            // (user 2026-12-02 22:28 KST, "가사 확장되면 좌측에 축소 플래토": a tall window on its side folds the card under
            // the cover while the lyrics, the queue or the song info are open)
            // (user 2026-12-03 01:35 KST, "가사 띄울때. 플래토 좌측으로 옴. 축소 필요 없음": the 폴드 울트라 and the tablet on
            // their side keep the whole card under the cover; only a phone on its side still folds it)
            boolean tallOpen = landStage && landSwap && panel != 0 && phoneSide;
            boolean fw = !WIDE_INLINE && !foldOpened && (tallOpen
                    || (shortSide && cardY < art3.bottom - Ui.dpf(1) && cardX < art3.right - Ui.dpf(1)));
            if (fw != foldWant) { foldWant = fw; post(() -> animateFold(foldWant ? 1f : 0f)); }
            float f = foldAmt;
            if (f > 0.001f) {
                // (user 2026-12-02, a phone on its side with the card folded, "옆이랑 두께 다른건": as tall as the strip
                // beside it, their feet on one line)
                float bot = cardY + cardH, cH = wideStripRect.height() > 0f ? wideStripRect.height() : Ui.dpf(FOLD_CARD_DP);
                float nY = bot - Ui.lerp(cardH, cH, f);
                // (user 2026-12-02, Cider's PC player: "접하는건 ... 여유를 줄이는게 아니라 ... 정보량을 줄이는 식": folded,
                // the card is the song alone (title, artist, ＋); the progress bar, the times and the transport go with
                // the card's top as it folds and fade out (applyFoldAlpha), not squeezed into the smaller card)
                // (they gather into the folded card's foot as they fade, inside the window)
                float c3c = nY + cH - Ui.dpf(22), s3c = c3c - Ui.dpf(20);
                seek3Y = Ui.lerp(seek3Y, s3c, f);
                ctrl3Y = Ui.lerp(ctrl3Y, c3c, f);
                vol3Y = Ui.lerp(vol3Y, c3c, f);
                cardH = Ui.lerp(cardH, cH, f);
                cardY = nY;
            }
        }
        // (user 2026-12-01, "메인화면 넘어가면 하단 필 우측으로 붙이지 말고 플래토 아래에 계속 두지? ... 좀 정해줘": the strip
        // is docked right under the card in the left column, as wide as the card and the cover, a small gap between; when
        // the card folds over the cover it stays under the folded card, the two moving as one)
        wideStrip3.set(cardX, cardY + cardH + Ui.dpf(STRIP_DOCK_GAP_DP), cardX + cardW,
                cardY + cardH + Ui.dpf(STRIP_DOCK_GAP_DP + WIDE_STRIP_H_DP));
        // (user 2026-12-01: less margin beside the lyrics and the queue, more of them in view; the strip is not under
        // them any more, so they reach down to the foot)
        panelRect.set(half + Ui.dpf(8), top + Ui.dpf(30), W - Ui.dpf(8), bottomY);
        // (user 2026-12-02, "카바 가로 가사창에서 aa, sing 등 토글 위치를 위 삼점메뉴랑 같은 줄에 맞춰 가사 공간 확보"): on a
        // short window the lyrics reach up so their Aa / Sing row sits on ⋮'s row at the top right, not under it; on every
        // split since 2026-12-03 ("싱, aa 버튼 등 삼점메뉴랑 줄 맞추기", "삼점메뉴 실종": under the row, Sing lay over ⋮)
        if (lyricsChipsOnMoreRow()) {
            float mh = more.getMeasuredHeight() > 0 ? more.getMeasuredHeight() : Ui.dpf(48);
            float moreCy = Ui.statusInset + Ui.dpf(8) + mh / 2f;
            panelRect.top = Math.min(panelRect.top, moreCy - Ui.dpf(LYRICS_CHIP_TOP_DP + LYRICS_CHIP_H_DP / 2f));
        }
        // (the rows inside are 16dp in from the pane's edge: on its side they start where the preview's card in the right
        // column does)
        float paneRowW = Math.min(W - half - side * 2, seekW2 + Ui.dpf(48));
        paneInset = landStage ? Math.max(Ui.dp(8), Math.round((half + W) / 2f - paneRowW / 2f - half - Ui.dpf(16))) : Ui.dp(8);
        paneInsetR = paneInset;
        {
            // (user 2026-12-01, "뮤직 가사 등등 블러에 안가려지지? 우측 안전영역을 조금 희생해도 됨": nothing in the right
            // column starts under the cover's melt; past it by SEAM_CLEAR_DP, the right margin given up for it)
            float seam = outBleed() ? art3.right + art3.width() * LAND_BLEED_SHARE : half;
            int need = (int) Math.ceil(seam + Ui.dpf(SEAM_CLEAR_DP) - half);
            // (user 12-03 14:15, measured on the split with the lyrics open, "좌우 여백 너무 큼" / "니가 재봐": the left margin
            // past the melt was 1.6 times the right one; the left one is the right one's now, the lines starting a little
            // over the melt's outer end, lyrics, queue and song info alike)
            if (need > paneInset && !PANE_EVEN_MARGINS) { paneInset = need; paneInsetR = Ui.dp(8); }
        }
        panelRect.set(half + paneInset, panelRect.top, W - paneInsetR - (landStage ? Ui.cutR : 0), panelRect.bottom);
        if (landStage) {
            // (user 2026-12-01, "플래토 안 튀어나오게", option 1 picked: the card, the strip and the live lines stay inside
            // the right column, from past the cover's melt to the window's edge with the same margin on both sides,
            // the lyrics' rows on the same edges; the cover keeps its size. The rule "card as wide as the cover" is for
            // a card under the cover, not this one beside it)
            float seam = art3.right + art3.width() * LAND_BLEED_SHARE;
            float m = Ui.dpf(LAND_COL_MARGIN_DP);
            float l = seam + m, r = W - m - Ui.cutR;   // (clear of a camera cutout at the right edge)
            // (user 2026-12-02, "가로모드시 플래토 오른쪽으로 보냈을때 폭이 달라짐 - 폭 좌든 우든 유지": the card here is as
            // wide as the one under the cover in the left column, so it keeps its width wherever it goes)
            // (user 2026-12-02, "플래토가 앨범과 다름 화면으로 갔을땐 1차 앨범보다 여유가 작으면 앨범폭과 동일 2차 여유가
            // 앨범보다 크면 맞추기", option B "칸이 넓으면 칸에 맞춰 넓히기": a column wider than the cover-based card has the
            // card fill it; a narrower one keeps the cover-based width as far as the column allows)
            // (user 2026-12-02, the Fold on its side, "우측으로 보낼때 플래토 크기. 이거 왜 작아져": option B's first half
            // ("여유가 앨범보다 작으면 앨범폭과 동일") holds there too: a column narrower than the cover-based card no longer
            // narrows it; the card keeps that width on the column's right margin and reaches over the melt to the left)
            float rw = Math.min(W - 2f * m, Math.max(Ui.dpf(160), Math.max(r - l, cardW)));
            col2X = rw > r - l ? r - rw / 2f : (l + r) / 2f;
            seekW2 = rw - Ui.dpf(48);
            volW2 = seekW2;
            colW = seekW2;
            // (the live lines stay in the column; user 2026-12-02, "아래 재생바 폭도 플래토랑 똑같게": the strip is the
            // card's width, on its edges, and keeps the preview's width when a pane opens (it does not move then))
            float sw0 = Math.min(rw, Math.max(Ui.dpf(160), r - l)), sx0 = rw > r - l ? r - sw0 / 2f : col2X;
            if (panel == 0 && sideK < 0.001f) landStripW = rw;
            float stw = landStripW > 0f ? Math.min(landStripW, W - 2f * m) : rw;
            wideStripRect.set(r - stw, wideStripRect.top, r, wideStripRect.bottom);
            if (stw <= r - l) wideStripRect.offset(col2X - wideStripRect.centerX(), 0f);
            // (LAND_CARD_LEFT: the strip under the card, on its edges, in the cover's column)
            if (LAND_CARD_LEFT) wideStripRect.set(cardX, cardY + cardH + Ui.dpf(STRIP_DOCK_GAP_DP), cardX + cardW,
                    cardY + cardH + Ui.dpf(STRIP_DOCK_GAP_DP) + wideStripRect.height());
            nowLineRect.set(sx0 - sw0 / 2f + Ui.dpf(24), nowLineRect.top, sx0 + sw0 / 2f - Ui.dpf(24), nowLineRect.bottom);
            // (the lyrics' rows, 16dp in from the pane, on the card's edges where the card spans the column)
            // (a card wider than the column reaches over the melt; the lyrics' rows still start past it, at the column's edge)
            if (LAND_PREVIEW_FOLD) {
                // (user 2026-12-02, "축소 플래토로 넘기면 되잖아": the card in the right column is the folded one (the song
                // alone, Cider's PC player), as wide as the column, past the melt, never over the cover; the strip under it
                // on the same edges; the full card is the one under the cover once a pane opens)
                rw = r - l;
                col2X = (l + r) / 2f;
                // (user 12-03, a phone on its side, "재생바 과하게 김": the card and the strip no wider than a phone's)
                if (phoneSide && rw > Ui.dpf(PHONE_STRIP_MAX_DP)) { rw = Ui.dpf(PHONE_STRIP_MAX_DP); l = col2X - rw / 2f; r = col2X + rw / 2f; }
                seekW2 = rw - Ui.dpf(48);
                volW2 = seekW2;
                colW = seekW2;
                wideStripRect.set(l, wideStripRect.top, r, wideStripRect.bottom);
                landStripW = rw;
                nowLineRect.set(l + Ui.dpf(24), nowLineRect.top, r - Ui.dpf(24), nowLineRect.bottom);
                if (!landSwap) {
                    prevFoldB = wideStripRect.top - Ui.dpf(STRIP_DOCK_GAP_DP);
                    prevFoldT = prevFoldB - Ui.dpf(FOLD_CARD_DP);
                    cardPadT2 = 14f;
                    title2Y = prevFoldT + Ui.dpf(cardPadT2);
                    star2Y = title2Y;
                    // (the live lines stay clear above it)
                    if (nowLineRect.bottom > prevFoldT - Ui.dpf(12)) nowLineRect.offset(0f, prevFoldT - Ui.dpf(12) - nowLineRect.bottom);
                } else {
                    // (a tall window: the whole card in the right column, its foot a small gap over the strip, the live
                    // lines above it)
                    prevFoldT = prevFoldB = 0f;
                    float foot = wideStripRect.top - Ui.dpf(STRIP_DOCK_GAP_DP);
                    float cardBot2 = vol2Y + Ui.dpf(36 + 16);
                    float dy2 = foot - cardBot2;
                    title2Y += dy2; seek2Y += dy2; ctrl2Y += dy2; vol2Y += dy2; star2Y = title2Y; corner2Y += dy2;
                    float top2 = title2Y - Ui.dpf(cardPadT2);
                    // (user 2026-12-03, a phone on its side, "가사 이상하게 나옴": the preview sat at the column's top, far from
                    // the card; it sits right above the card, with it)
                    // (user 12-03 22:41, "플래토와 간격이 크고": a phone keeps 4dp, Accompanist's line leaves its own room)
                    nowLineRect.offset(0f, top2 - Ui.dpf(phoneSide ? 4 : 12) - nowLineRect.bottom);
                    if (phoneSide) nowLineRect.top = Math.max(nowLineRect.top, Math.min(nowLineRect.bottom - Ui.dpf(24), top + Ui.dpf(4)));
                }
            }
            landBlockBot = -1f;
            if (phoneSide && wideStripRect.width() > 0f) {
                // (user 12-03, a phone on its side, "하단바랑 옆 지금 재생중이랑 정렬/사이즈 맞나?": the folded card on the
                // left and the strip on the right are one width, each centred in its own column)
                float lw = Math.min(wideStripRect.width(), half - Ui.cutL - 2f * side);
                cardW = lw;
                cardX = (Ui.cutL + half) / 2f - lw / 2f;
            }
            if (landB()) {
                // (user 12-03, picked B "세로 가운데": the lyric preview, the whole card and the strip as one block, the
                // card as wide as the one under the cover in the left column ("플래토 사이즈 동일"), centred in the right
                // half and top to bottom; with a pane open the strip goes down to the foot, its bottom on the left card's)
                // (user 12-03, "우측 있을때 좌우 여백 다른거": centred between the melt's end and the window's edge, the
                // same width as the left column's card)
                float rw2 = Math.min(W - Ui.cutR - seam - 2f * Ui.dpf(PLATEAU_FLOAT_DP), cardW), cx2 = (seam + W - Ui.cutR) / 2f;
                // (user 12-03 01:39 KST, 폴드 울트라 on its side, "플래토 좌측, 우측일때 사이즈는 동일한거 같은데 여백 사용이
                // 다른듯?": the card in the right column is the left column's card mirrored about the window's middle, so
                // both keep the same margin at the window's edge and the same gap to the middle)
                if (rw2 >= cardW - 0.5f) {
                    float mx = W - (cardX + cardW / 2f);
                    cx2 = Ui.clamp(mx, seam + rw2 / 2f, Math.max(seam + rw2 / 2f, W - Ui.cutR - rw2 / 2f));
                }
                rw = rw2;
                col2X = cx2;
                seekW2 = rw2 - Ui.dpf(48);
                volW2 = seekW2;
                colW = seekW2;
                wideStripRect.set(cx2 - rw2 / 2f, wideStripRect.top, cx2 + rw2 / 2f, wideStripRect.bottom);
                landStripW = rw2;
                nowLineRect.set(cx2 - rw2 / 2f + Ui.dpf(24), nowLineRect.top, cx2 + rw2 / 2f - Ui.dpf(24), nowLineRect.bottom);
                float bt = nowLineRect.top, bb = wideStripRect.bottom;
                float dy = Math.min(0f, Math.max(top + Ui.dpf(8) - bt, (top + bottomY) / 2f - (bt + bb) / 2f));
                landBlockBot = bb + dy;
                landBlockMid = (bt + bb) / 2f + dy;
                dy *= 1f - sideK;
                wideStripRect.offset(0f, dy);
                nowLineRect.offset(0f, dy);
                title2Y += dy; seek2Y += dy; ctrl2Y += dy; vol2Y += dy; star2Y += dy; corner2Y += dy;
            }
            paneInset = Math.max(Ui.dp(8), Math.round(Math.max(l, col2X - rw / 2f) - Ui.dpf(16) - half));
            paneInsetR = Math.max(Ui.dp(8), Math.round(W - (col2X + rw / 2f) - Ui.dpf(16)));
            panelRect.set(half + paneInset, panelRect.top, W - paneInsetR, panelRect.bottom);
        }
        if (!WIDE_INLINE) {
            // (user 2026-12-02, "스플릿뷰 가사 띄우면 하단 재생바 옮기지 말랬잖아" → "재생목록 띠. 왜냐면 재생목록도 거기서
            // 열리고 곡 정보도 거기서 열리잖아": the strip stays where the preview has it when a pane opens; only the card
            // moves; the pane ends above the strip where the two would meet)
            // (user 2026-12-03 01:35 KST, the 폴드 울트라 upright, "가사등 띄워서 분할할때. 플래토 확장. 재생중바. 같이 앨범아트
            // 아래로": upright, the strip stays docked under the whole card in the cover's column (set above); on its side
            // it keeps the preview's place in the right column, the card's foot on its line)
            // (the tablet's full window: the strip keeps the preview's place and width while the cover's column goes to 4 : 6
            // or a third, the rule above)
            if (tabletFull && previewStripW == W && sideK > 0.001f && !previewStrip.isEmpty()) {
                float dy = wideStripRect.top - previewStrip.top;
                wideStripRect.set(previewStrip);
                wideStripRect.offset(0f, dy);
            } else if (tabletFull && sideK <= 0.001f) { previewStrip.set(wideStripRect); previewStripW = W; }
            if (landStage) wideStrip3.set(wideStripRect);
            if (wideStrip3.right > panelRect.left && wideStrip3.left < panelRect.right)
                panelRect.bottom = Math.min(panelRect.bottom, wideStrip3.top - Ui.dpf(8));
            // (LAND_SWAP: the unfolded lyrics end above the folded card that sits over the strip)
            if (landSwap && prevFold()) panelRect.bottom = Math.min(panelRect.bottom, prevFoldT - Ui.dpf(8));
            if (tabletFull) tabletPanes(W, half);
            else pane2Rect.setEmpty();
            // (user 2026-12-02, "플래토랑 재생중 바 정렬 아래로 맞추기": with the strip in the right column the card in the
            // left one ends where the strip does, its rows moving down with it)
            // (user 2026-12-02, picked A "아래 줄 맞춤": on its side the card reaches over the cover's melt, past the half, and
            // was left out; a card whose middle is in the left column counts)
            if (wideStrip3.left >= stageHalf - Ui.dpf(1) && cardX + cardW / 2f <= stageHalf) {
                float dy = wideStrip3.bottom - (cardY + cardH);
                if (Math.abs(dy) > 0.5f) {
                    cardY += dy; seek3Y += dy; ctrl3Y += dy; vol3Y += dy;
                }
            }
        }
        // (user 2026-12-01: on its side the preview keeps the split's big cover on the left; the card and the live lines
        // stay in the right column ("미리보기일때는 플래토 오른쪽"), and only the card moves over when a pane opens)
        // (the cover ends on a whole pixel where its melt runs on past it: on a half that is not a whole pixel (707dp:
        // 927.5px) its half-covered last column let the background through as a thin line, user 2026-12-01 "좌우가 이어지도록")
        if (outBleed()) { art3.right = (float) Math.floor(art3.right); art3.bottom = (float) Math.floor(art3.bottom); }
        if (landStage) art2.set(art3);
        if (landB() && landBlockBot > 0f) {
            // (user 12-03, picked B-2: with the lyrics closed the cover keeps the column's width and comes down so the
            // whole of it, the 3:4 extension too ("3:4 확장이어도 가운데정렬은 같고"), ends on the strip's bottom line,
            // never above the top; with a pane open it goes back up over the card (sideK glides it))
            float hc = art3.height() * (fillOnCover ? 4f / 3f : 1f);
            // (user 12-03, "플래토 오른쪽으로 보내면 앨범을 조금 아래로" then "앨범이 세로중앙이 맞는편이 더 낫지 않음?": the
            // cover, its 3:4 extension too, is centred on the right block's centre line, never above the top; the strip's
            // bottom line no longer decides (a 3:4 cover too tall to end on it stayed at the top))
            float dyc = Math.max(0f, landBlockMid - hc / 2f - art3.top);
            art2.offset(0f, dyc);
        }
        // the cover glides between its two places with the pane (sideK)
        float k = sideK;
        artBig.set(Ui.lerp(art2.left, art3.left, k), Ui.lerp(art2.top, art3.top, k), Ui.lerp(art2.right, art3.right, k), Ui.lerp(art2.bottom, art3.bottom, k));
        if (WIDE_INLINE) {
            // in place (Cider): the cover into a thumbnail at the left of the card's title row; lyrics / the queue fill
            // the room above the card (one column) or the cover's half (two columns)
            float cardL = col2X - seekW2 / 2f - Ui.dpf(24);
            float ty = title2Y + Ui.dpf(4);
            thumbRect.set(cardL + Ui.dpf(16), ty, cardL + Ui.dpf(16 + THUMB_DP), ty + Ui.dpf(THUMB_DP));
            if (twoCol) panelRect.set(Ui.dpf(16), top + Ui.dpf(56), W / 2f - Ui.dpf(16), bottomY - Ui.dpf(8));
            else {
                float pw = Math.min(W - Ui.dpf(48), Ui.dpf(760));
                panelRect.set((W - pw) / 2f, top + Ui.dpf(56), (W + pw) / 2f, title2Y - Ui.dpf(18 + 12));
            }
            float ik = inlineK;
            artBig.set(Ui.lerp(art2.left, thumbRect.left, ik), Ui.lerp(art2.top, thumbRect.top, ik),
                    Ui.lerp(art2.right, thumbRect.right, ik), Ui.lerp(art2.bottom, thumbRect.bottom, ik));
        }
        artSmall.set(artBig);
        colX = art2.left;
        colW = seekW2;
        titleBigY = titleSmallY = title2Y;
        // (the card's rows go with the card: layK, which on its side runs the other way (LAND_SWAP); with sideK they stayed
        // at the right column's place while the card stood under the cover, CI 0.9.233 "infoTitle shown")
        float lk = layK();
        seekY = Ui.lerp(seek2Y, seek3Y, lk);
        ctrlY = Ui.lerp(ctrl2Y, ctrl3Y, lk);
        timesY = seekY + Ui.dpf(14);
    }

    /**
     * User 12-03 16:34 (탭 S10+ on its side, "탐색 3.3 플레이어 6.6일때 플레이어 내부 동작을 폴드 가로처럼 하라고"): the
     * tablet keeps pages 1/3 : player 2/3, but the player beside the pages has the 폴드 울트라 split's one-column layout
     * (cover and card, lyrics under a small cover and title, the queue as a sheet), not the two columns it had.
     */
    static final boolean THIRDS_TWO_COLUMN = false;

    private void computeSlots(int W, int H) {
        float top = Ui.statusInset;
        boolean wasWide = wide;
        if (wideInfo != null) post(() -> { if (!wideInfoAllowed() && wideInfoK > 0f && !wideInfoDrag) setWideInfoK(0f); else placeWideInfo(); });
        // (the fold's side panel is narrower than the two-pane threshold: it gets the portrait phone layout; the tablet's
        // 70% panel is not, and gets the full-screen layout inside the panel: user 2026-12-01, "3대7 플레이어 이상함
        // 전체화면 스타일로")
        wide = ScreenClass.splitPlayerWindow(W, H)
                // (user 2026-12-02, decision "가사 전체화면" for the Fold8 upright: a tall upright inner screen has the phone's
                // full-screen player, so its lyrics take the whole width under a small header, as on the phone)
                && !ScreenClass.uprightSingle(W, H) && (!side || (THIRDS_TWO_COLUMN && getParent() instanceof View && SplitRatio.thirds(((View) getParent()).getWidth() / Ui.density)));
        // (user 2026-12-02, the 와이드 폴드 on its side, "탐색/전체화면 가사" — "이거 좋네": beside the pages a tablet split
        // narrower than the thirds' (pages 4 : player 6, a 560dp panel) keeps the phone's player in the panel, so lyrics
        // open there full height under a small cover / title row instead of a second 4 : 6 split; the Tab S10+ keeps thirds)
        land = !wide && !side && ScreenClass.landscapePlayer(W, H);
        tabletFull = TABLET_PANES && wide && !side && W > H && SplitRatio.thirds(W / Ui.density);
        if (!tabletFull && (panel2 != 0 || pane2K > 0f)) post(() -> { if (!tabletFull) dropPane2Now(); });
        boolean wasBleed = fullBleed;
        // portrait phone-sized windows and the tablet side panel (at the panel's width)
        fullBleed = !wide && !land;
        // shuffle / repeat leave the action pill in the two-pane layout: drop their pill highlights (else a stray ring stays)
        if (wasWide != wide) post(() -> { syncActionButtons(false); keepPanelAcrossLayouts(); if (!wide && panel == PANEL_INFO) setPanel(0); });
        if (wasBleed != fullBleed) {
            // the queue: the sheet's list here, the pane's elsewhere (moved before anything is measured); an open queue
            // stays open: as the sheet, up (over the cover), or in the pane with the sheet down
            placeQueue();
            if (!fullBleed) holdSheet(0f);
            else if (panel == 2) { pageUnder = 0; holdSheet(1f); }
            syncBleedLook();
            post(() -> { if (wasWide == wide) keepPanelAcrossLayouts(); syncActionButtons(false); updateReflection(); syncArtScale(); });
        }
        if (fullBleed) {
            bleedSlots(W, H, top);
            return;
        }
        if (wide) {
            wideSlots(W, H, top);
            return;
        }
        landSlots(W, H, top);
    }

    // ---- foldable directive 2026-12-01 (7-10, 14): fold / unfold morphs rather than jumps (user 2026-12-01: no hinge
    // postures; book / tabletop were taken out again) ----
    // (the window-size timeline shared with the dock and the header: Motion)
    static final long MORPH_MS = Motion.RESIZE_MS, MORPH_FADE_MS = Motion.RESIZE_FADE_MS;
    /** The cover's last drawn place and the player's size then (the morph starts from there, scaled to the new size). */
    private final RectF lastArt = new RectF();
    private int lastW, lastH;
    private ValueAnimator morphAnim;
    /** Morphs started (tests). */
    int morphs;
    /** Layouts that held the lyrics in place while the split's player widened (tests). */
    int lyricsPinned;

    /**
     * The layout changed under an open player (window size): the cover glides from where it was (scaled into
     * the new window) to its new place, with its reflection and background as they are drawn from it, and the controls
     * fade and slide in at their new places. The same bitmap throughout: nothing is loaded or built again. A new change
     * while one runs starts from where the cover is then; with animations off it is simply there.
     */
    private void morphLayout(RectF from) {
        if (getVisibility() != VISIBLE || from.width() <= 1f || openP < 0.999f || !ValueAnimator.areAnimatorsEnabled()) return;
        stageFromArt.set(from);
        if (morphAnim != null) morphAnim.cancel();
        if (stageAnim != null) stageAnim.cancel();
        morphs++;
        stageT = 0f;
        morphAnim = Ui.animate(0f, 1f, MORPH_MS, Motion.SPATIAL, a -> {
            stageT = (float) a.getAnimatedValue();
            invalidate();
            content.invalidate();
        });
        content.animate().cancel();
        content.setAlpha(0f);
        content.setTranslationY(Ui.dpf(12));
        content.animate().alpha(1f).translationY(0f).setStartDelay(MORPH_MS - MORPH_FADE_MS).setDuration(MORPH_FADE_MS)
                .setInterpolator(Motion.SPATIAL).start();
    }

    /** A size change waits for its first frame in the new layout; the cover then morphs from {@link #morphFrom}. */
    private boolean morphPending;
    private final RectF morphFrom = new RectF();

    /**
     * Portrait phone ({@link #fullBleed}), laid out from the bottom up: the strip, the transport, the times
     * with the quality badge, the thin progress bar, title / artist, the live lyric line;
     * the cover takes the top (behind the status bar), as tall as the window lets it be, up to square.
     */
    private void bleedSlots(int W, int H, float top) {
        boolean c = Ui.cover();
        STRIP_IN = Ui.dpf(STRIP_IN_DP);
        // (user 2026-12-01, "맨 하단 필 제스처랑 위치 겹치니 올리기": clear of the gesture handle too, which a Galaxy with
        // the gesture hint shown reports as a gesture area while the nav bar inset is 0)
        // (user 2026-12-01, cover screen: "플래토랑 필 바 조금 내리고 간격 좁히기": the whole gesture area was more than the
        // handle needs; clear of the handle (at most 18dp of it), and the card 6dp closer to the strip)
        stripTop = H - Math.max(Ui.navInset, Math.min(Ui.gestureInset, Ui.dpf(STRIP_GESTURE_MAX_DP))) - Ui.dpf(STRIP_GAP_DP + stripHDp());
        bottomY = stripTop + Ui.dpf(stripHDp() / 2f);
        // (Settings > Player screen > Controls position: Raised lifts the transport and everything above it; the strip
        // stays, and the cover makes room the way coverFit does, the top band first)
        // (user 2026-12-02, "두께 조금 늘려야겠네": the strip grew upward into the room under the transport; the transport
        // and everything above it stay where they were with the 64dp strip)
        // (user 2026-12-02, side panel "플래토 왜 저리 두꺼워": the split's side panel stacks its rows a little closer)
        // (user 12-03, split side panel, picked "B: 약 15% 얇게": the transport 8dp lower with the card's foot where it was,
        // the times 13dp closer over it, the title 5dp closer over the bar, the card's top 6dp closer over the title)
        ctrlY = stripTop + Ui.dpf(stripHDp() - 64f) - Ui.dpf(c ? 46 : side ? 52 : 68) - ctrlRaise();
        // (user 2026-12-02, "플래토 전체 디자인을 좀 얇게 고치자. 지금은 이유 없이 위로 높다": the transport closer under the
        // times and the title closer over the bar on the phone too; the cover screen's rows were already tight)
        timesY = ctrlY - Ui.dpf(c ? 62 : side ? 47 : 66);
        // (G style: the wave rises above its line, so the bar and everything above it sit 16dp higher)
        seekY = timesY - Ui.dpf(12 + 16);
        // (72: the bar's touch area starts right under the artist line, CI acfd4f9; the side panel's 67 put the bar's
        // touch area over the artist line, CI e0da25a, so it is 72 there too and the card's top takes 3dp more instead)
        titleBigY = seekY - Ui.dpf(72);
        dotsY0 = titleBigY - Ui.dpf(22);
        // (U1 3.4: room for three 22sp lines, growing upward from its bottom over the reflection and, when long, the
        // cover; the cover is not made smaller for it: its limit is where a two-line 17sp line used to start. U1 4.1:
        // with the page dots gone it sits right above the title)
        // (with the glass card option the card starts 16dp above the title: the line ends 8dp above the card, user
        // 2026-12-01 "노래가사 미리보기 겹침")
        float lineBottom = titleBigY - Ui.dpf(cardPref ? sideCardPadTop() + 8 : 10);
        // (room for three sung rows, or two and a two-row translation: user 2026-12-02 "번역도 두줄까지(총 네줄)")
        nowLineRect.set(Ui.dpf(24), lineBottom - NOW_LINE_ROOM_SP(), W - Ui.dpf(24), lineBottom);
        nowLineTapTop = lineBottom - Ui.dpf(48);
        coverFit(W, top, dotsY0 - Ui.dpf(c ? 40 : 64));
        // what turns over to the album: the whole top down to just above the live lyric line (and all of the cover)
        flipRect.set(0, 0, W, Math.max(nowLineTapTop - Ui.dpf(4), artBig.bottom));
        float sm = Ui.dpf(64), side = Ui.dpf(28);
        // (user 2026-12-02, phone lyrics page: "맨 위 곡 제목 올리면 한줄쯤 더 가능?": the header 10dp higher and the lyrics
        // 4dp closer under it)
        // (user 2026-12-02 on 0.9.218, "앨범커버랑 제목 좀 더 위로 올려도 되지 않을까": 12dp under the status bar, was 30)
        artSmall.set(side, top + Ui.dpf(12), side + sm, top + Ui.dpf(12) + sm);
        titleSmallY = artSmall.centerY() - Ui.dpf(23);
        panelRect.set(0, artSmall.bottom + Ui.dpf(14), W, seekY - Ui.dpf(40));
        // the compact player over the queue sheet, from the top: the live lyric pill, title / artist with a small
        // transport on one row, the progress bar with its times; then the sheet
        cLineTop = top + Ui.dpf(8);
        cRowCy = cLineTop + Ui.dpf(40 + 34);
        cSeekY = cRowCy + Ui.dpf(38);
        sheetTop = cSeekY + Ui.dpf(36);
        travel = Math.max(1f, stripTop - sheetTop);
    }

    /**
     * The top of the full-bleed layout, from the top down: the status-bar area ({@link #washH}, a blurred wash of the
     * cover), a band {@link #reflTop()} times as tall mirroring the cover upward ({@link #topBandH}), then the sharp cover,
     * square and as wide as the window, down to {@code limit} at most.
     * <p>
     * When there is not room for all of it (round 2 review: the band, not the cover's crop, gave way first, so it shrank
     * to a few dp on ordinary phones and the side panel and the Top reflection setting did nothing there):
     * <ul>
     * <li>up to the default 2x, the cover keeps the window's width and is centre-cropped by up to 12% to give the band its
     * room; the band takes what is left after that (none when even a 12% crop does not fit: then the cover is a whole
     * square with blurred gutters beside it, {@link #gutters});</li>
     * <li>above 2x (the person asked for a taller band) the band keeps its size and the cover gives way: cropped by up to
     * 12%, then a smaller whole square with gutters, never under 60% of the width.</li>
     * </ul>
     */
    private void coverFit(int W, float s, float limit) {
        float room = limit - s;
        washH = s;
        gutters = false;
        // (user 2026-12-02, cover screen upright: "공간이 정말 없을땐 상단바까지 앨범아트 표시. 투명하게 해서 블러 무시":
        // where the whole-width cover and the least reflection do not fit under the status bar, the cover starts at the
        // screen's top, under the transparent status bar, no blurred wash or band above it)
        if (Ui.cover() && s > 0f && room - W < Ui.dpf(MIN_REFLECTION_DP)) {
            washH = 0f;
            topBandH = 0f;
            artBig.set(0, 0, W, W);
            return;
        }
        // (user 2026-12-01, "반사 비율 설정은 상하 여유공간을 보고 ... 상단 최소=상단바 두께고 증감에 따른 비율 변화는
        // 너한테 맡긴다": no setting; the status bar's wash is the least mirrored above the cover, and of the height a
        // whole-width cover leaves free, a share goes to the band above it ({@link #autoTopBand}), the rest to the
        // mirror under it. No spare height: no band, the cover cropped by up to 12%, then a whole square with gutters)
        if (side) {
            // (user 12-03, the split's side panel: "균형을 맞출게 아니라 짧아서 앨범커버가 전부 보이는게 우선이야. 확장전 앨범영역만
            // 보이는거 보장하고. 아닌건 가려도 됨": the square cover, before its 3:4 extension, is never cropped, never under
            // the status bar and never under the card; where the panel's width does not fit between them it is a smaller
            // whole square, centred; the mirrors and the extension may run on under the card)
            float roomS = titleBigY - Ui.dpf(sideCardPadTop() + 8) - s;
            if (roomS < W) {
                float hs = Math.max(Ui.dpf(96), roomS);
                washH = s;
                topBandH = 0f;
                gutters = hs < W - 0.5f;
                artBig.set((W - hs) / 2f, s, (W + hs) / 2f, s + hs);
                return;
            }
            float bandS = (float) Math.floor(Math.min(roomS - W,
                    autoTopBand(Math.max(0f, room - W), phoneTopShare(Math.max(0f, room - W), W), 0f, Ui.dpf(TOP_SHARE_MIN_FREE_DP))));
            artBig.set(0, s + bandS, W, s + bandS + W);
            topBandH = bandS;
            return;
        }
        float band = autoTopBand(Math.max(0f, room - W), phoneTopShare(Math.max(0f, room - W), W), 0f, Ui.dpf(TOP_SHARE_MIN_FREE_DP));
        // (on whole pixels: where the band and the cover would share a half-covered row, the background shows through it
        // as a light line)
        band = (float) Math.floor(band);
        float h = Math.max(Ui.dpf(96), Math.min(W, room - band));
        // (the rule: the reflection keeps a least height; the cover gives way for it, by a crop of 12% at most)
        float minRefl = Ui.dpf(MIN_REFLECTION_DP);
        // (user 2026-12-02, cover screen: "미러를 쪽 남기지 않아도 될거같은데. 자리가 없기도 하고 플래토 아래로 비쳐보이잖어":
        // where the cover and the least reflection do not both fit, the cover stays a whole square at the full width and
        // runs on under the lyric line and the plateau, whose glass shows the mirror through)
        if (room - band - h < minRefl) h = W;
        // (user 2026-12-02, side panel: "미러 왜 자꾸 고장나는데 / 플래토 왜 저리 두꺼워", "앨범이 좌우 꽉 차야하는데",
        // "작아지니까 그런거고": in the split's side panel the cover always spans the panel's width, as the plateau does;
        // where the controls leave too little height it runs on under the lyric line and the card (cropped by 12% at
        // most), instead of turning into a smaller square between gutters, which took the mirror and the width rule away
        // every time something under it grew)
        // (user 2026-12-02, Fold8 cover screen 10:16 and the Fold8 split's 466dp column: a smaller square between gutters
        // broke "플래토 너비 = 앨범 너비" and "앨범이 좌우 꽉 차야": everywhere now, as in the side panel)
        if (h < W * 0.88f) h = W * 0.88f;
        if (h >= W * 0.88f - 0.01f) {
            artBig.set(0, s + band, W, s + band + h);
        } else {
            gutters = true;
            artBig.set((W - h) / 2f, s + band, (W + h) / 2f, s + band + h);
        }
        topBandH = band;
    }

    /**
     * The fixed rule for the room around the cover (user 2026-12-01, approved "그래 머"; docs/PROGRESS.md "반사 비율 규칙"):
     * the status bar is always kept; of the free height {@code free} left beside the cover (between the status bar and the
     * card / the controls under it), {@code share} goes above the cover (1/3 phone portrait and the wide split, 1/2 the
     * cover screen and landscape), at least {@code minTop}, the rest to the reflection under it. Under
     * {@code threshold} (48dp) of free height: nothing above, all of it below.
     */
    static float autoTopBand(float free, float share, float minTop, float threshold) {
        if (free < threshold || free <= 0f) return 0f;
        return Math.min(free, Math.max(minTop, free * share));
    }

    /** The free height under which the cover sits right under the status bar ({@link #autoTopBand}). */
    static final float TOP_SHARE_MIN_FREE_DP = 48f;
    /** The least reflection height under the cover; the cover gives up to 12% of its height (a crop) for it. */
    static final float MIN_REFLECTION_DP = 40f;
    /** The wide split's least room above the cover (beyond the status bar) once there is free height. */
    static final float SPLIT_TOP_MIN_DP = 24f;
    /** Share of the free height above the cover: phone portrait and the wide split 1:2, cover screen and landscape 1:1. */
    static float topShare(boolean coverScreenOrLandscape) { return coverScreenOrLandscape ? 0.5f : 1f / 3f; }

    /**
     * User 2026-12-02 ("앨범 아트의 위치를 보기 좋게 ... 폴더블은 꽤 긴 편이라 일반 바형 폰에는 참고가 안될듯", "폴드 기준으로
     * 말하면 조금 높은거같아"): a portrait phone's share above the cover follows how much free height there is for its
     * width. An ordinary bar phone (19.5:9, 20:9: free height up to a fifth of the width) keeps 1:2; a tall one (the Fold's
     * cover screen, about half the width free) moves towards 1:1, so the cover does not sit high over a long, empty mirror.
     */
    static float phoneTopShare(float free, float width) {
        // (user 2026-12-02, picked "Cider처럼 위로 (약 1:4)" over the rule above, Cider's screen of the same album: the cover
        // right under the status bar, most of the free height to the mirror under it, on every portrait phone and the
        // Fold's cover screen alike)
        return CIDER_TOP_SHARE;
    }
    /** Share of the free height above the cover in the portrait phone player (1:4, Cider). */
    static final float CIDER_TOP_SHARE = 0.2f;

    /** The Top reflection setting's default: 2x the status bar's height. */
    static final float REFL_TOP_DEFAULT = 2f;

    /**
     * Height of the upward mirror band over the cover, in status-bar heights (0 = only the wash): Settings > Top
     * reflection, 0 to 4 (2 by default).
     */
    float reflTop() { return reflTopX; }

    /**
     * How far the downward mirror reaches, as a share of the way from the cover to just past the transport (0 = no
     * mirror under the cover): Settings > Bottom reflection, 0 to 1 (1 by default). In stage 3, a share of the way down
     * the rest of the left half.
     */
    float reflBottom() { return reflBottomX; }

    /** The two reflection sizes in use: read when the player is made, and once a size slider rests ({@link #rebuildRefl}). */
    private float reflTopX = 2f, reflBottomX = 1f;

    // mirror directive 2026-12-01 (11): the immersive player's settings and their defaults
    static final float IMM_REFL_A_DEFAULT = 1f, IMM_REFL_H_DEFAULT = 1f, IMM_BG_BLUR_DEFAULT = 40f;
    static final int SWAP_MS_DEFAULT = 350;
    /** Reflection strength at the cover's edge, reflection height (share of the cover's), background blur (dp), song change (ms). */
    float immReflA = IMM_REFL_A_DEFAULT, immReflH = IMM_REFL_H_DEFAULT, immBgBlur = IMM_BG_BLUR_DEFAULT;
    int swapMs = SWAP_MS_DEFAULT;

    private void readReflSizes() {
        // (user 2026-12-01: the reflection strength, background blur and song change sliders were tuning aids and are gone
        // from Settings; the defaults are used and a value stored before is not read)
        immReflA = IMM_REFL_A_DEFAULT;
        immBgBlur = IMM_BG_BLUR_DEFAULT;
        swapMs = SWAP_MS_DEFAULT;
        // (user 2026-12-01: the sizes follow the room around the cover; "Top / Bottom reflection" and "Reflection height"
        // are gone from Settings, and a value stored before is not read)
        reflTopX = REFL_TOP_DEFAULT;
        reflBottomX = 1f;
        immReflH = IMM_REFL_H_DEFAULT;
    }

    /**
     * The sizes again, and the slots they shape laid out again ({@link #coverFit}, {@link #wideSlots}): the next frame
     * builds the reflection once, as its key has changed. Until then the old one keeps being drawn.
     */
    private final Runnable rebuildRefl = this::reflectionSizesNow;

    private void reflectionSizesNow() {
        readReflSizes();
        imm.clear();
        content.requestLayout();
        invalidate();
    }

    /** Settings moved a reflection size slider: follow it once the slider has rested 150ms (not on every step). */
    void reflectionSizeChanged() {
        removeCallbacks(rebuildRefl);
        postDelayed(rebuildRefl, 150);
    }

    /** Full-bleed slots ({@link #coverFit}): the status-bar wash's height, the upward mirror band's height. */
    float washH, topBandH;
    /** Full-bleed slots: the cover is a whole square narrower than the window, with blurred gutters beside it. */
    boolean gutters;

    /** Settings > Playback > Player screen > Controls position: "bottom" (default), "raised" or "raised_vol". */
    // (user 2026-12-01, "컨트롤 위치 선택창도 제거": the setting is gone; the controls sit at the bottom)
    String ctrlPos() { return "bottom"; }


    /** How far Raised lifts the full-bleed controls (0 at the bottom). */
    // (the volume bar needs the raised room under the transport: with it on, the controls are raised)
    private float ctrlRaise() { return "bottom".equals(ctrlPos()) && !volOn() ? 0f : Ui.dpf(72); }

    /** Full-bleed with Raised, volume: the volume bar sits under the transport. */
    private boolean bleedVolume() { return fullBleed && volOn(); }

    /** Settings changed the controls position or the seek bar: the open player follows at once. */
    /** Setting: the phone player's song info and controls on a glass card, as in the full window (user 2026-12-01). */
    /**
     * The phone's controls on the glass card ("plateau"). User 2026-12-01 ("플래토 이제 옵션이 아니라 기본으로 만들어서
     * 선택기능 빼"): always on; the setting is gone.
     */
    private final boolean cardPref = true;
    /** The phone-shaped card's room over the title: 16dp, 10 in the split's side panel (user 12-03, thinner there). */
    /** How much higher the bar's line sits in the plateau (user 12-03, spacing mockup v2). */
    static final int PLATEAU_SEEK_UP_DP = 7;
    /** Room above the title and under the transport in the plateau: the same at both ends (user 12-03, mockup v2). */
    private int sideCardPadTop() { return side ? 11 : 20; }
    private int sideCardPadBottom() { return side ? 32 : 40; }
    /** The full window's strip: the output's name folded away, its icon alone (too narrow for both on one row). */
    private boolean wideOutFolded;
    /** The wide strip's output icon (44dp box, 24dp glyph): its box this far from the strip's right end (was 8dp). */
    static final float WIDE_OUT_EDGE_DP = 2f;
    /** How far the output's name runs into the icon box's empty left padding (10dp), leaving a 2dp gap to the glyph. */
    static final float WIDE_OUT_INTO_ICON_DP = 8f;
    /** Setting (user 2026-12-01, "볼륨은 일괄 선택사항으로 바꿔. 난 필요없네"): the volume bar on every player layout; off by default. */
    static final String PREF_VOLUME = "player_volume";
    /** Read as it is now (as the controls position is): the setting, or 9.5's "Raised, volume" choice. */
    private boolean volOn() {
        // (user 2026-12-01, tablet: "볼륨 없애랬잖아 플래토 길어": the full window's card never has the volume row)
        if (wide) return false;
        android.content.SharedPreferences p = MainActivity.prefs(getContext());
        return p.getBoolean(PREF_VOLUME, false);
    }

        static final String WIDE_MIRROR_SHORT = "short", WIDE_MIRROR_NONE = "none", WIDE_MIRROR_FULL = "full";
    static final String[] WIDE_MIRRORS = {WIDE_MIRROR_SHORT, WIDE_MIRROR_NONE, WIDE_MIRROR_FULL};
    /** The short reflection's length, a share of the cover's height. */
    static final float SHORT_REFL = 0.25f;
    // (user 2026-12-01, "전체화면 미러 선택창 제거": the setting is gone; the full window keeps the long mirror)
    private final String wideMirror = WIDE_MIRROR_FULL;

    void playerOptionsChanged() {
        requestLayout();
        syncBleedLook();
        content.requestLayout();
        invalidate();
    }

    /** Title size, play button size and the like icon of the layout in use (full-bleed or not). */
    private void syncBleedLook() {
        boolean b = fullBleed;
        // (the v4 card's 0.92 is put on again by the next applyMode, from these sizes)
        if (v4Scale != 1f) { if (artistBaseSp > 0f) artist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, artistBaseSp); v4Scale = 1f; }
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, b ? 24 : 22);
        // (bigger: user 2026-12-01, and again "버튼 크기 좀 더 커도 되지 않아?")
        play.sizeDp = b ? (Ui.cover() ? 42 : 48) : 44;
        play.invalidate();
        // the G wave, or the flat line (Settings > Seek bar), in every layout
        seek.invalidate();
        star.set(likeIcon(), false);
        // the output name under the progress bar: a quiet label, no glass pill (the strip holds the output button)
        chip.flat = b;
        chipIcon.setColor(chipFg());
        chipText.setTextColor(chipFg());
        chip.invalidate();
    }

    /** Like: a heart. */
    private int likeIcon() {
        return Player.liked ? Icons.HEART_FILL : Icons.HEART;
    }

    /**
     * Phone on its side: the one-column stack does not fit the height. The cover fills the height on the left; title,
     * progress, output, transport, volume and the bottom buttons stack in a column on the right. With lyrics / the queue
     * open the pane takes the cover's place and the cover shrinks to a thumbnail beside the title.
     */
    private void landSlots(int W, int H, float top) {
        float bottom = H - Ui.navInset;
        float size = Math.max(Ui.dpf(96), Math.min(bottom - top - Ui.dpf(40), W * 0.42f));
        float ax = Ui.dpf(24), ay = top + (bottom - top - size) / 2f;
        artBig.set(ax, ay, ax + size, ay + size);
        colX = artBig.right + Ui.dpf(32);
        colW = W - Ui.dpf(28) - colX;
        bottomY = bottom - Ui.dpf(28);                   // lyrics · volume · queue
        // (user 2026-12-01, "커버화면 가로모드 통일성": a glass card holds the song and every control, as in the
        // full-window player; like / more sit on the title's row, so the title starts nearer the top)
        titleBigY = top + Ui.dpf(LAND_CARD_PAD_DP + 16);
        seekY = titleBigY + Ui.dpf(90);                  // (the wave rises above its line)
        timesY = seekY + Ui.dpf(12);
        ctrlY = timesY + Ui.dpf(16 + 8 + 29);
        float sm = Ui.dpf(54);
        artSmall.set(colX, titleBigY, colX + sm, titleBigY + sm);
        titleSmallY = titleBigY;
        panelRect.set(0, top + Ui.dpf(8), artBig.right + Ui.dpf(12), bottom - Ui.dpf(8));
    }

    /** Phone on its side: the glass card's top margin and its padding above the title. */
    static final float LAND_CARD_PAD_DP = 16f;

    /** Lays out the controls; positions depend on {@link #mode} so the lyrics/queue morph is animated. */
    private final class Content extends FrameLayout {
        Content(Context c) { super(c); setClipChildren(false); }

        @Override protected void onMeasure(int ws, int hs) {
            int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
            setMeasuredDimension(W, H);
            computeSlots(W, H);
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v == sheetBody) continue;   // (sized below only: its list is long)
                v.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(H, MeasureSpec.AT_MOST));
            }
            int side = Ui.dp(28);
            int colWi = wide || land ? (int) colW : W - side * 2;
            // (phone on its side: like / more at the right of the title's row)
            int titleW = land ? colWi - Ui.dp(44) : colWi;   // (only the one ＋ beside it since user 2026-12-02, Spotify's layout)
            baseTitleW = titleW;
            exact(title, titleW, Ui.dp(30));
            exact(artist, titleW, Ui.dp(24));
            for (View v : new View[]{star, more, plus}) exact(v, Ui.dp(38), Ui.dp(38));
            exact(seek, colWi + Ui.dp(16), Ui.dp(26));
            int timeW = Ui.dp(52);
            exact(elapsed, timeW, Ui.dp(16));
            exact(remain, timeW, Ui.dp(16));
            chip.measure(MeasureSpec.makeMeasureSpec(Ui.dp(200), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(32), MeasureSpec.EXACTLY));
            int badgeMaxW = Math.max(Ui.dp(40), colWi - timeW * 2 - Ui.dp(12));
            audioBadge.measure(MeasureSpec.makeMeasureSpec(badgeMaxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(22), MeasureSpec.EXACTLY));
            // round translucent buttons; scale down smoothly on narrower unfolded foldable columns so 5 buttons never collide
            int btnS = wide ? Math.min(Ui.dp(54), Math.max(Ui.dp(40), (int) (colWi * 0.20f))) : Ui.dp(land ? 48 : 60);
            int playS = wide ? Math.min(Ui.dp(62), Math.max(Ui.dp(46), (int) (colWi * 0.24f))) : Ui.dp(land ? 58 : 68);
            exact(prev, btnS, btnS);
            exact(play, playS, playS);
            exact(next, btnS, btnS);
            // the wave needs height above the line
            exact(seek, colWi + Ui.dp(16), Ui.dp(40));
            int rightBtnsW = Ui.dp(38) * (Player.local() ? 2 : 3) + Ui.dp(12);
            chip.measure(MeasureSpec.makeMeasureSpec(Math.max(Ui.dp(84), colWi - rightBtnsW), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(32), MeasureSpec.EXACTLY));
            exact(outBtn, Ui.dp(40), Ui.dp(40));
            exact(expandBtn, Ui.dp(36), Ui.dp(36));
            exact(vol, colWi, Ui.dp(36));
            int smallBtn = wide ? Math.min(Ui.dp(44), Math.max(Ui.dp(36), (int) (colWi * 0.16f))) : Ui.dp(44);
            for (View v : new View[]{lyricsBtn, shuffleBtn, repeatBtn, queueBtn}) exact(v, smallBtn, smallBtn);
            // phone on its side: the volume sits between lyrics and queue in the bottom row
            if (land) {
                // (U1 3.3: the output chip sits in the bottom row too, before the volume)
                chip.measure(MeasureSpec.makeMeasureSpec(Math.max(Ui.dp(84), (colWi - 2 * (smallBtn + Ui.dp(4))) / 2), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(32), MeasureSpec.EXACTLY));
                exact(vol, Math.max(Ui.dp(60), colWi - 2 * (smallBtn + Ui.dp(4)) - chip.getMeasuredWidth() - Ui.dp(8)), Ui.dp(36));
            }
            exact(actionPill, 0, 0);
            // (full-bleed: down to the screen's bottom, so the lyrics can take the space the controls leave on the lyrics
            // page without a new layout; the queue keeps the pane's height)
            int paneH = (int) panelRect.height();
            exact(panelHost, wide || land ? (int) panelRect.width() : W, fullBleed ? Math.max(paneH, H - (int) paneHostTop()) : paneH);
            exact(pane2Host, Math.max(0, (int) pane2Rect.width()), Math.max(0, (int) pane2Rect.height()));
            if (fullBleed) exact(queueScroll, W, paneH);
            exact(modeSide, Ui.dp(36), Ui.dp(36));
            if (wide) measureWide(W);
            else if (fullBleed) measureBleed(W, H);
            if (!fullBleed) exact(sheetBody, W, 0);
        }

        /** Portrait phone: the controls' column (the cover's, where it is a smaller square with gutters). */
        // (phones keep the window's width less 12dp: their gutters are slight and the row needs the room)
        private int bleedColW(int W) { return gutters && W >= Ui.dp(560) ? Math.min(W, Math.round(artBig.width()) + 2 * Ui.dp(12)) : W; }
        private int bleedColX(int W) { return (W - bleedColW(W)) / 2; }

        /** Portrait phone: sizes of {@link #bleedSlots}. */
        private void measureBleed(int WW, int H) {
            int W = bleedColW(WW);
            int side = Ui.dp(24);
            // (U1 4.3: the title row is the whole width between the margins; like and more sit at the transport's ends,
            // 48dp to touch)
            // (user 2026-12-02: the more button (⋮) at the top right on the title's row: the title and artist stop short of it)
            int titleW = Math.max(Ui.dp(80), W - side * 2 - Ui.dp(44));
            baseTitleW = titleW;
            exact(title, titleW, Ui.dp(34));
            exact(artist, titleW, Ui.dp(26));
            for (View v : new View[]{star, more, plus}) exact(v, Ui.dp(48), Ui.dp(48));
            // (the G wave needs height above its line)
            // (user 12-03, plateau spacing mockup v2 "ㅇㅇ": in the plateau the bar's line comes 7dp up under the artist (its
            // touch area keeps its top, clear of the artist line), the room going to the gap over the transport)
            exact(seek, W - side * 2 + Ui.dp(16), Ui.dp(cardPref ? 40 - PLATEAU_SEEK_UP_DP : 40));
            chip.measure(MeasureSpec.makeMeasureSpec(Ui.dp(200), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(28), MeasureSpec.EXACTLY));
            // (short 16:10 cover screens: a little smaller, so the transport keeps clear of the output chip; G style:
            // round backgrounds behind them)
            // (user 2026-12-01: bigger previous / play / next)
            // (and bigger again, user 2026-12-01 "버튼 크기 좀 더 커도 되지 않아?")
            int ps = Ui.dp(Ui.cover() ? 80 : 88);
            int ns = Ui.dp(Ui.cover() ? 64 : 72);
            // (a narrow side panel: prev / next a little smaller, down to 48dp, so they keep 8dp beside like / more and
            // beside play; see layoutBleed)
            // (and play too, down to its earlier 78dp, when even 48dp ones would not keep their 8dp)
            ps = Math.max(Ui.dp(Ui.cover() ? 72 : 78), Math.min(ps, 2 * (W / 2 - side - Ui.dp(48 + 16 + 48))));
            ns = Math.max(Ui.dp(48), Math.min(ns, W / 2 - side - Ui.dp(48 + 16) - ps / 2));
            exact(prev, ns, ns);
            exact(next, ns, ns);
            exact(play, ps, ps);
            // (Raised, volume: the volume bar under the transport)
            exact(vol, W - side * 2, Ui.dp(32));
            // (U1 3.3: the quality badge between the times, as wide as the room between them)
            audioBadge.measure(MeasureSpec.makeMeasureSpec(Math.max(Ui.dp(40), W - side * 2 - 2 * (elapsed.getMeasuredWidth() + Ui.dp(6))), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(22), MeasureSpec.EXACTLY));
            // the strip's surface is the whole sheet (sized once: it moves, it is never laid out again while it does):
            // from the sheet's top down past the window's bottom, where only its round top corners show; the list under
            // its header row (the strip's row, STRIP_H_DP)
            int sheetH = Math.max(Ui.dp(128), (int) (H - sheetTop));
            exact(actionPill, WW + 2, sheetH + Ui.dp(28));
            exact(sheetBody, WW, sheetH - Ui.dp(stripHDp()));
            int qb = Ui.navInset + Ui.dp(16);
            if (queueScroll.getParent() == sheetBody && (queueScroll.getPaddingBottom() != qb || queueScroll.getPaddingTop() != Ui.dp(4))) {
                queueScroll.setPadding(0, Ui.dp(4), 0, qb);
            }
            songInfo.setBottomInset(qb);
            exact(fromArt, Ui.dp(40), Ui.dp(40));
            exact(nowLine, (int) nowLineRect.width(), (int) nowLineRect.height());
            // (the back: over the status bar, and in the side panel the expand button)
            albumBack.setTopInset(Ui.statusInset + Ui.dp(NowPlaying.this.side ? 52 : 24));
            // (a short cover screen: the cover, and so the region, runs under the live lyric line; the album's list ends
            // above the line, which keeps its place and its tap)
            albumBack.setBottomInset(Math.max(0, (int) Math.ceil(flipRect.bottom - (nowLineTapTop - Ui.dpf(4)))));
            exact(albumBack, WW, (int) flipRect.height());
            exact(flipTarget, WW, (int) flipRect.height());
            for (View v : new View[]{addBtn, lyricsBtn, queueBtn, outBtn}) exact(v, Ui.dp(44), Ui.dp(44));
            // (the output's name is the strip's top line now, not beside its icon: user 2026-12-02)
            outName.measure(MeasureSpec.makeMeasureSpec(Ui.dp(96), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(44), MeasureSpec.EXACTLY));
            // (the strip card: thumbnail, text, then the output icon at its right end; the text takes all the room between)
            int textW = Math.max(Ui.dp(40), WW - (int) (STRIP_IN * 2) - Ui.dp(12 + 40 + 12 + 8 + 44 + 12));
            fromCount.measure(MeasureSpec.makeMeasureSpec(Ui.dp(60), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(22), MeasureSpec.AT_MOST));
            int countW = fromCount.getVisibility() == GONE ? 0 : fromCount.getMeasuredWidth() + Ui.dp(8);
            fromName.measure(MeasureSpec.makeMeasureSpec(Math.max(Ui.dp(30), textW - countW), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(24), MeasureSpec.AT_MOST));
            fromLabel.measure(MeasureSpec.makeMeasureSpec(textW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(18), MeasureSpec.AT_MOST));
        }

        /** Full window: sizes between the centred layout and the info card follow the pane slide (sideK). */
        private void measureWide(int W) {
            float k = layK();
            // (user 2026-12-02, "공간 충분한데 곡 제목 줄이려고 하는거 시정": only the one ＋ at its right now (Spotify's layout),
            // not room for three buttons)
            int titleW = (int) (seekW2 - Ui.dpf(38 + 8) - Ui.dpf(THUMB_SHIFT_DP) * inlineK);
            baseTitleW = titleW;
            exact(nowLine, (int) nowLineRect.width(), (int) nowLineRect.height());
            exact(title, titleW, Ui.dp(30));
            exact(artist, titleW, Ui.dp(24));
            int cin = (int) cardW - 2 * Ui.dp(CARD_IN_DP);
            int infoW = (int) Ui.lerp(Ui.dp(200), cin - Ui.dp(38 + 8), k);
            exact(infoTitle, Math.max(Ui.dp(60), infoW), Ui.dp(24));
            exact(infoArtist, Math.max(Ui.dp(60), infoW), Ui.dp(20));
            int sw = (int) Ui.lerp(seekW2, cin, k);
            exact(seek, sw + Ui.dp(16), Ui.dp(40));
            exact(vol, (int) Ui.lerp(volW2, cin, k), Ui.dp(36));
            // (U1 6.5: a narrow card (the cover side at 40%) first takes smaller buttons, then leaves out shuffle and
            // repeat, which the queue screen has)
            boolean small = sw < Ui.dpf(44 * 4 + 40);
            // (user 2026-12-01: bigger previous / play / next)
            int btnS = Ui.dp(small ? 46 : 54), playS = Ui.dp(small ? 56 : 66);
            // (v4 mock-up: the card's contents at 0.92 in the one-column stage)
            btnS = Math.round(btnS * v4Scale);
            playS = Math.round(playS * v4Scale);
            if (v4Scale < 1f) for (View v : new View[]{star, more, plus}) exact(v, Math.round(Ui.dp(38) * v4Scale), Math.round(Ui.dp(38) * v4Scale));
            // (the row needs prev and play apart: four such steps and an end button, or it drops shuffle and repeat)
            cardMinStep = (btnS + playS) / 2f + Ui.dpf(4);
            cardTight = k > 0.5f && sw < cardMinStep * 4 + Ui.dpf(small ? 36 : 40);
            exact(prev, btnS, btnS);
            exact(play, playS, playS);
            exact(next, btnS, btnS);
            int smallB = Math.round(Ui.dp(small ? 36 : 40) * v4Scale);
            for (View v : new View[]{lyricsBtn, shuffleBtn, repeatBtn, queueBtn}) exact(v, smallB, smallB);
            exact(stageSplitter, Ui.dp(48), (int) Math.max(1f, stageH - Ui.statusInset));
            // (user 2026-12-01, "가사 뜰때는 유리 안에 볼륨 들어가는데 전체화면에선 아니네": in two columns ♡ · … and the volume
            // are inside the glass too, as on the lyrics card)
            // (and with the strip at the foot, the row under the card (♡ · …, output, lyrics · queue, volume) is in it)
            card2.set(col2X - seekW2 / 2f - Ui.dpf(24), title2Y - Ui.dpf(cardPadT2), col2X + seekW2 / 2f + Ui.dpf(24), vol2Y + Ui.dpf(36 + 16));
            if (prevFold()) card2.set(col2X - seekW2 / 2f - Ui.dpf(24), prevFoldT, col2X + seekW2 / 2f + Ui.dpf(24), prevFoldB);
            // the strip: cover thumbnail, "Playing from" over where, the output at its right end (as on the phone strip)
            float stW = Ui.lerp(wideStripRect.width(), wideStrip3.width(), k);
            exact(wideStrip, (int) stW, (int) wideStripRect.height());
            exact(outBtn, Ui.dp(44), Ui.dp(44));
            // (user 2026-12-02, "버즈 아이콘을 조금 오른쪽으로 가도 공간확보는 되니까"): the icon sits WIDE_OUT_EDGE_DP from the
            // strip's end (its glyph about as far from the edge as the cover is on the left) and the name runs into the
            // icon's empty padding, so the room from the playlist's start to the name's end is the strip less the cover,
            // the icon and that edge
            int stw = Math.max(Ui.dp(40), (int) stW - Ui.dp(12 + 40 + 12) - Ui.dp(WIDE_OUT_EDGE_DP) - Ui.dp(44) + Ui.dp(WIDE_OUT_INTO_ICON_DP));
            // (user 2026-12-01, "재생 PILL 넓으니까 두줄 쓰지 말고 각각 쓰되 모자라면 뭐 하나 접는 식으로"): one row, the
            // playlist's title at the left and the output's name at the right, by its icon; when both do not fit, the
            // name folds away and the icon alone stays
            int gapW = Ui.dp(12), minOut = Ui.dp(72);
            outName.measure(MeasureSpec.makeMeasureSpec(stw, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(24), MeasureSpec.AT_MOST));
            fromName.measure(MeasureSpec.makeMeasureSpec(stw, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(24), MeasureSpec.AT_MOST));
            int ow = outName.length() == 0 ? 0 : outName.getMeasuredWidth(), fw = fromName.getMeasuredWidth();
            wideOutFolded = ow == 0;
            if (ow > 0 && fw + gapW + ow > stw) {
                int room = stw - fw - gapW;
                // (user 2026-12-02, "무조건 플리 우선이야"): the playlist's title is never cut for the output's name; the
                // name takes what is left, or folds away (icon alone) when that is too little
                if (room >= minOut) ow = room;
                else { ow = 0; wideOutFolded = true; }
            }
            outName.measure(MeasureSpec.makeMeasureSpec(Math.max(0, ow), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(outName.getMeasuredHeight(), MeasureSpec.EXACTLY));
            fromName.measure(MeasureSpec.makeMeasureSpec(Math.max(Ui.dp(30), Math.min(fw, stw - (ow > 0 ? ow + gapW : 0))), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(fromName.getMeasuredHeight(), MeasureSpec.EXACTLY));
            fromLabel.measure(MeasureSpec.makeMeasureSpec(stw, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(18), MeasureSpec.AT_MOST));
            exact(fromArt, Ui.dp(40), Ui.dp(40));
            exact(infoCard, (int) Ui.lerp(card2.width(), cardW, k), (int) Ui.lerp(card2.height(), cardH, k));
            // (U1 3.3: between the times under the progress bar)
            audioBadge.measure(MeasureSpec.makeMeasureSpec(Math.max(Ui.dp(40), sw - 2 * (elapsed.getMeasuredWidth() + Ui.dp(6))), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(22), MeasureSpec.EXACTLY));
        }

        private void exact(View v, int w, int h) {
            v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int W = r - l, H = b - t;
            computeSlots(W, H);
            if (!wide) {
                foldHide(false);
                // (the card folded on the wide layout: the other layouts have no fold, their controls whole)
                if (foldAnim != null) foldAnim.cancel();
                foldAmt = 0f; foldWant = false;
                if (foldFaded) { for (View v : new View[]{seek, shuffleBtn, prev, play, next, repeatBtn}) v.setAlpha(1f); foldFaded = false; }
            }
            // the phone strip (full-bleed layout) holds where it plays from, add, lyrics and output; elsewhere the
            // shuffle / repeat / queue buttons and the volume bar are used as before
            boolean fb = fullBleed;
            for (View v : new View[]{fromArt, fromName}) v.setVisibility(fb || wide ? VISIBLE : GONE);
            // (user 2026-12-01, "최근재생중이 올라갔으니 글자 숨김", "재생 디바이스가 아닌 재생목록 제목 아니면 작은 글씨로 아랫줄": the
            // full window's strip has no "Playing from" label: the playlist's title, the output's name small under it)
            fromLabel.setVisibility(fb ? VISIBLE : GONE);
            setStripMarquee(fb);
            String lab = stripLabel();
            if (!lab.contentEquals(fromLabel.getText())) fromLabel.setText(lab);
            fromLabel.setTextColor(stripInk(stripNamesOutput() ? 0xCCFFFFFF : 0x99FFFFFF));
            float onSz = wide ? 14f : 13f;
            if (outName.getTextSize() != Ui.sp(onSz)) outName.setTextSize(onSz);
            outName.setTextColor(stripInk(wide ? 0xB3FFFFFF : 0xE6FFFFFF));
            outBtn.setVisibility(fb || wide ? VISIBLE : GONE);
            wideStrip.setVisibility(wide ? VISIBLE : GONE);
            if (wide) fromCount.setVisibility(GONE);
            addBtn.setVisibility(GONE);
            // (full-bleed: the output's name is in the strip, the quality badge between the times: no output chip)
            // (full window: the strip holds the output too, user 2026-12-01 "커넥트 ... 거기에 통합되니 삭제")
            if (fb || wide) { chip.setVisibility(GONE); chromeHidden.remove(chip); }
            else if (chip.getVisibility() == GONE) chip.setVisibility(VISIBLE);
            if (!outShown().contentEquals(outName.getText())) outName.setText(outShown());
            if ((fb && !stripOneLine) || (!fb && !wide)) outName.setVisibility(GONE);
            else if (outName.getVisibility() == GONE && outName.length() > 0) outName.setVisibility(VISIBLE);
            fromCount.setVisibility(fb && Player.contextCount() > 0 ? VISIBLE : GONE);
            for (View v : new View[]{shuffleBtn, repeatBtn}) if (v.getVisibility() == GONE) v.setVisibility(VISIBLE);
            // (U1 4.6: the phone strip has the queue button where the lyrics button was; wide windows keep both)
            // (full window: the strip's text opens what plays now, the queue, as on the phone strip)
            if ((fb || wide) && queueBtn.getVisibility() != GONE) { queueBtn.setVisibility(GONE); chromeHidden.remove(queueBtn); sheetHidden.remove(queueBtn); }
            else if (!fb && !wide && queueBtn.getVisibility() == GONE) queueBtn.setVisibility(VISIBLE);
            if ((fb || wide) && lyricsBtn.getVisibility() != GONE) { lyricsBtn.setVisibility(GONE); chromeHidden.remove(lyricsBtn); sheetHidden.remove(lyricsBtn); }
            else if (!fb && !wide && lyricsBtn.getVisibility() == GONE) lyricsBtn.setVisibility(VISIBLE);
            if (!fb) songInfo.setVisibility(GONE);
            // (full-bleed: the volume bar only with Raised, volume; hidden by the lyrics page or the sheet, it stays hidden)
            if (fb && !bleedVolume()) { vol.setVisibility(GONE); chromeHidden.remove(vol); sheetHidden.remove(vol); }
            else if (fb && vol.getVisibility() == GONE) vol.setVisibility(VISIBLE);
            nowLine.sync();
            actionPill.sheet = fb;
            if (!fb) sheetBody.setVisibility(GONE);
            else if (sheetBody.getVisibility() == GONE) sheetBody.setVisibility(sheetK > 0.001f ? VISIBLE : INVISIBLE);
            // tablet UI: "expand" at the top right of the side panel, "back to the split" in the same corner of the full
            // player (U1 6.4)
            // (user 12-03 "스플릿에서도 확장 없애", "전체화면에서 버튼으로 나가지 말고 핸들을 쭉 왼쪽에 냅두자": neither
            // button shows; the split handle goes to full screen and back, parked at the window's left edge in full
            // screen, and Back returns to the split. The views stay for expand() / collapse() by name.)
            expandBtn.setVisibility(GONE);
            // (top left, where full screen's "back to the split" is: user 2026-12-01)
            place(expandBtn, Ui.dp(12), Ui.statusInset + Ui.dp(8));
            for (View v : new View[]{infoTitle, infoArtist}) v.setVisibility(wide ? VISIBLE : GONE);
            // (U1 7.2: no "back to the split" where there is no split)
            modeSide.setVisibility(GONE);
            if (!wide) stageSplitter.setVisibility(GONE);
            else if (stageSplitter.getVisibility() == GONE) stageSplitter.setVisibility(INVISIBLE);
            if (!wide && !land && !(cardPref && fb)) infoCard.setVisibility(GONE);
            if (!fb) { albumBack.setVisibility(GONE); flipTarget.setVisibility(GONE); }
            // (user 12-03, "회전 버그": the folded card's bar of a phone on its side stayed on screen, over the lyrics, once the
            // phone was turned upright; only the two-column layout placed or hid it)
            if (!wide) syncFoldBar();
            if (wide) { layoutWide(W); applyMode(); pinLyricsWhileExpanding(); syncLyricsPlace(); return; }
            if (land) { layoutLand(); applyMode(); pinLyricsWhileExpanding(); syncLyricsPlace(); return; }
            layoutBleed(W, H);
            applyMode();
            pinLyricsWhileExpanding();
            syncLyricsPlace();
        }

        /**
         * User 12-03 ("가사 켜놓고 확장할때 가사 오른쪽에 고정하고 다른게 따라오게", again 12:27 with a recording, "가사 위치는
         * 어차피 같으니까 거기 유지하라고"): while the split's player widens to the whole window with the lyrics open, the
         * lyrics stay where they are, the window's right half (where full screen has them too): same place, same width,
         * lines wrapped the same; only the left column comes in beside them. Not on the tablet's thirds.
         */
        private void pinLyricsWhileExpanding() {
            if (panel != 1 || main == null || main.root == null) return;
            View root = main.root;
            int rw = root.getWidth();
            if (rw <= 0 || SplitRatio.thirds(rw / Ui.density)) return;
            float npL = Glass.abs(NowPlaying.this)[0] - Glass.abs(root)[0];
            if (npL <= 1f || npL >= rw / 2f - 1f) return;
            int pw = rw - rw / 2, x = Math.round(rw / 2f - npL) - getLeft();
            lyricsPinned++;
            exact(panelHost, pw, panelHost.getMeasuredHeight());
            place(panelHost, x, panelHost.getTop());
        }

        /** Portrait phone: places what {@link #bleedSlots} and {@link #measureBleed} sized. */
        private void layoutBleed(int WW, int H) {
            // (user 2026-12-01, "플래토 너비 = 앨범 너비", checked on extreme shapes: where the cover is a smaller square with
            // gutters beside it, the card and its controls take the cover's column, not the window's width)
            int X0 = bleedColX(WW), W = bleedColW(WW);
            int side = Ui.dp(24);
            int ty = (int) titleBigY;
            place(title, X0 + side, ty);
            place(artist, X0 + side, ty + Ui.dp(34));
            // (the bar's line, the wave's or the flat one, runs near the bottom of its view, which starts 12dp above seekY;
            // the times row follows right under it)
            int seekTop = (int) seekY - Ui.dp(12);
            place(seek, X0 + side - Ui.dp(8), seekTop);
            int rowTop = seekTop + seek.getMeasuredHeight();   // the times row: right under the bar's touch area
            int rowH = Ui.dp(28);
            int tY = rowTop + (rowH - elapsed.getMeasuredHeight()) / 2;
            place(elapsed, X0 + side, tY);
            place(remain, X0 + W - side - remain.getMeasuredWidth(), tY);
            // U1 3.3: the quality badge in the middle of the times row (empty when there is none)
            place(audioBadge, X0 + (W - audioBadge.getMeasuredWidth()) / 2, rowTop + (rowH - audioBadge.getMeasuredHeight()) / 2);
            place(chip, X0 + (W - chip.getMeasuredWidth()) / 2, rowTop);
            int cy = (int) ctrlY;
            // (the split's thinner side panel, user 12-03 "B: 약 15% 얇게": play's touch box reached over the times row; the
            // box comes in to clear it (4dp of air at most shared), the icon keeps its size)
            int clear = 2 * (cy - (tY + elapsed.getMeasuredHeight() - Ui.dp(4)));
            if (play.getMeasuredHeight() > clear && clear >= Ui.dp(play.sizeDp + 12)) exact(play, clear, clear);
            // U1 4.3: like at the left margin, more at the right one, prev / play / next between them where they were;
            // narrower (the side panel): prev and next move in, keeping 8dp beside like / more and beside play
            int lw = shuffleBtn.getMeasuredWidth(), mw = repeatBtn.getMeasuredWidth();
            int maxGap = W / 2 - prev.getMeasuredWidth() / 2 - side - Math.max(lw, mw) - Ui.dp(8);
            int minGap = (prev.getMeasuredWidth() + play.getMeasuredWidth()) / 2 + Ui.dp(8);
            int gap = Math.max(minGap, Math.min(Math.min(Ui.dp(108), W / 4), maxGap));
            place(prev, X0 + W / 2 - gap - prev.getMeasuredWidth() / 2, cy - prev.getMeasuredHeight() / 2);
            place(play, X0 + W / 2 - play.getMeasuredWidth() / 2, cy - play.getMeasuredHeight() / 2);
            place(next, X0 + W / 2 + gap - next.getMeasuredWidth() / 2, cy - next.getMeasuredHeight() / 2);
            // (user 2026-12-02, Spotify's layout: shuffle at the left end, repeat at the right end, the one ＋ at the top
            // right on the title's row where ⋮ was, ⋮ at the top of the player)
            place(shuffleBtn, X0 + side - Ui.dp(8), cy - shuffleBtn.getMeasuredHeight() / 2);
            place(repeatBtn, X0 + W - side - repeatBtn.getMeasuredWidth() + Ui.dp(8), cy - repeatBtn.getMeasuredHeight() / 2);
            // (user 2026-12-02, "플래토 내부 플러스 정렬 맞나? 제목이랑 같은줄": centred on the title's capitals (baseline less
            // half the cap height), not a fixed 17dp under its top)
            place(plus, X0 + W - side - plus.getMeasuredWidth() + Ui.dp(8), Math.round(capMid(title, ty)) - plus.getMeasuredHeight() / 2);
            placeMoreTop(WW);
            // (Raised, volume) the volume bar between the transport and the strip
            place(vol, X0 + side, cy + Ui.dp(52));
            if (cardPref) {
                // (the option: a glass card behind the title down to the volume bar, 12dp inside the window's sides)
                // (user 2026-12-02 on the Fold6, "플래토 작음": the card spans the cover's width, the window's, no 12dp margins)
                // (user 2026-12-02, "떠 있어야지": never quite to the edges, PLATEAU_FLOAT_DP inside them)
                int cl = Ui.dp(PLATEAU_FLOAT_DP), ct = ty - Ui.dp(sideCardPadTop());
                int cb = Math.min(vol.getBottom() + Ui.dp(14), (int) stripTop - Ui.dp(8));
                if (vol.getVisibility() == GONE) cb = Math.min(cy + Ui.dp(sideCardPadBottom()), (int) stripTop - Ui.dp(8));
                exact(infoCard, W - cl * 2, Math.max(Ui.dp(40), cb - ct));
                place(infoCard, X0 + cl, ct);
                cardLayT = infoCard.getTop(); cardLayB = infoCard.getBottom();
                if (infoCard.getVisibility() == GONE) infoCard.setVisibility(VISIBLE);
            }
            // the strip: a sheet from its top edge down past the window's bottom (only its round top corners show)
            actionPill.setVisibility(VISIBLE);
            place(actionPill, -1, (int) stripTop);
            int by = (int) bottomY;
            int si = (int) STRIP_IN;
            place(fromArt, si + Ui.dp(12), by - fromArt.getMeasuredHeight() / 2);
            if (outName.getAlpha() != 1f) outName.setAlpha(1f);   // (folded only in the full window's strip)
            int bh = queueBtn.getMeasuredHeight();   // (the output's own box is shortened on the one-line strip)
            if (outBtn.getMeasuredHeight() != bh) exact(outBtn, outBtn.getMeasuredWidth(), bh);
            // (U1 3.3: the output icon, then its name, at the strip's right end)
            int nameW = 0;   // (the output's name is on the top line: user 2026-12-02)
            int ox = WW - si - Ui.dp(8) - nameW - outBtn.getMeasuredWidth();
            place(outBtn, ox, by - bh / 2);
            place(outName, ox + outBtn.getMeasuredWidth(), by - outName.getMeasuredHeight() / 2);
            // (user 2026-12-01: the strip's queue button is gone (its text opens the queue) and add is in the … menu)
            place(queueBtn, ox - Ui.dp(56), by - bh / 2);
            place(addBtn, ox - Ui.dp(112), by - bh / 2);
            int tx = si + Ui.dp(12 + 40 + 12);
            // (user 2026-12-02, "플리/재생 디바이스 ... 두개 다 합쳐서 한줄에 들어가면 한줄 안되면 디바이스가 작은 글씨"): the
            // playlist and the output on one line where both fit, the output at the right; else two lines, the output
            // small on top
            boolean one = false;
            int avail = ox - Ui.dp(8) - tx;
            if (stripNamesOutput()) {
                CharSequence nm = fromName.getText();
                float nw = fromName.getPaint().measureText(nm == null ? "" : nm.toString());
                if (fromCount.getVisibility() == VISIBLE) nw += fromCount.getMeasuredWidth() + Ui.dp(8);
                if (outName.getTextSize() != Ui.sp(13f)) outName.setTextSize(13f);
                float dw = outName.getPaint().measureText(outDisp());
                one = nw + Ui.dp(12) + dw <= avail;
            }
            stripOneLine = one;
            // (user 2026-12-03 01:02 KST, "재생 디바이스 텍스트 나오면 지금재생중 글자가 사라짐": "Playing from" stays on the
            // top line in both cases; where the output's name does not fit beside the playlist's it follows it there)
            String lab = stripLabelFor(one);
            if (!lab.contentEquals(fromLabel.getText())) fromLabel.setText(lab);
            if (one) {
                String od = outDisp();
                if (!od.contentEquals(outName.getText())) outName.setText(od);
                if (outName.getVisibility() != VISIBLE && !sheetHidden.contains(outName)) outName.setVisibility(VISIBLE);
                outName.setAlpha(1f);
                outName.measure(MeasureSpec.makeMeasureSpec(Math.max(1, avail), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Ui.dp(24), MeasureSpec.AT_MOST));
                if (fromLabel.getVisibility() == INVISIBLE) fromLabel.setVisibility(VISIBLE);
                int lh = fromLabel.getMeasuredHeight(), nh = fromName.getMeasuredHeight();
                int t0 = by - (lh + nh) / 2;
                place(fromLabel, tx, t0);
                place(fromName, tx, t0 + lh);
                // (user 12-03 "정렬 깨짐": the count on the playlist's baseline, and the output's icon on the playlist's
                // line with its name, not in the strip's middle a little above them)
                place(fromCount, tx + fromName.getMeasuredWidth() + Ui.dp(8), t0 + lh + fromName.getBaseline() - fromCount.getBaseline());
                int lineMid = t0 + lh + nh / 2;
                // (the touch box keeps its bottom where it was, so it does not reach under the navigation bar: centred on
                // the lower line it is that much shorter)
                int dLine = Math.max(0, lineMid - by);
                int obh = Math.max(Ui.dp(24), Ui.dp(44) - 2 * dLine);
                if (outBtn.getMeasuredHeight() != obh) exact(outBtn, outBtn.getMeasuredWidth(), obh);
                place(outBtn, ox, lineMid - obh / 2);
                // (user 2026-12-03, "디바이스 이름과 아이콘 사이 간격 조금 좁히기": into the icon's own padding, on the
                // playlist's line)
                place(outName, ox + Ui.dp(STRIP_OUT_INTO_ICON_DP) - outName.getMeasuredWidth(), lineMid - outName.getMeasuredHeight() / 2);
            } else {
                if (outName.getVisibility() != GONE) outName.setVisibility(GONE);
                if (fromLabel.getVisibility() == INVISIBLE) fromLabel.setVisibility(VISIBLE);
                int lh = fromLabel.getMeasuredHeight(), nh = fromName.getMeasuredHeight();
                int t0 = by - (lh + nh) / 2;
                place(fromLabel, tx, t0);
                place(fromName, tx, t0 + lh);
                place(fromCount, tx + fromName.getMeasuredWidth() + Ui.dp(8), t0 + lh + fromName.getBaseline() - fromCount.getBaseline());
            }
            // the sheet's list, under the strip's row (all of it moves up with the sheet: applySheetLook)
            place(sheetBody, 0, (int) stripTop + Ui.dp(stripHDp()));
            place(nowLine, (int) nowLineRect.left, (int) nowLineRect.top);
            // (from the top: the lyrics' full-screen mode shows them up there too, applyChrome)
            place(panelHost, 0, (int) paneHostTop());
            // (the pane moved since its window was worked out (the status bar's height changed): again from its new top)
            if (!Float.isNaN(chromeHost) && panelHost.getTop() != chromeHost && panelHost.getTop() != chromeRedoFor) {
                chromeRedoFor = panelHost.getTop();   // (once for each new top: never a layout loop)
                NowPlaying.this.post(NowPlaying.this::applyMode);
            }
            place(albumBack, 0, 0);
            place(flipTarget, 0, 0);
            // the back turns about the region's middle, seen from the same distance as the front (flipMatrix)
            albumBack.setPivotX(W / 2f);
            albumBack.setPivotY(flipRect.height() / 2f);
            albumBack.setCameraDistance(flipDistance());
            applyFlip();
        }

        private void place(View v, int x, int y) { v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight()); }

        /** The music bar over the folded card on a phone on its side, on the card's place and size. */
        private void syncFoldBar() {
            float fk = Ui.clamp(foldAmt * sideK * 1.6f, 0f, 1f);
            boolean on = wide && landStage && phoneSide && fk > 0.01f && infoCard.getVisibility() == VISIBLE;
            if (foldBar.getParent() == null) content.addView(foldBar);
            if (on) {
                exact(foldBar, infoCard.getMeasuredWidth(), infoCard.getMeasuredHeight());
                place(foldBar, infoCard.getLeft(), infoCard.getTop());
                foldBar.setAlpha(fk);
                foldBar.bringToFront();
            }
            int v = on ? VISIBLE : GONE;
            if (foldBar.getVisibility() != v) foldBar.setVisibility(v);
        }

        /** ⋮ at the top right of the player, under the status bar (user 2026-12-02, Spotify's layout). */
        /** The middle of a title's capitals when its top is at {@code top}: where a button on its row centres. */
        private float capMid(TextView t, float top) {
            int b = t.getBaseline();
            if (b <= 0) return top + t.getMeasuredHeight() / 2f;
            return top + b - t.getTextSize() * 0.35f;
        }

        private void placeMoreTop(int w) {
            place(more, w - Ui.dp(12) - Ui.cutR - more.getMeasuredWidth(), Ui.statusInset + Ui.dp(8));
        }


        /** Phone on its side ({@link #landSlots}): the cover on the left, the one-column controls in the right column. */
        private void layoutLand() {
            int cl = (int) colX, cw = (int) colW, cr = cl + cw, mid = cl + cw / 2;
            int cy = (int) ctrlY;
            // like / more, centred title, wave, shuffle · transport · repeat, lyrics · output · volume · queue
            // (U1 3.3: the output chip moved down to the bottom row)
            // (user 2026-12-01: like / more on the title's row at the card's right, as on the full-window card)
            int devY = (int) titleBigY + Ui.dp(26);
            int rightX = cr + Ui.dp(4);
            // (user 2026-12-02, Spotify's layout: the one ＋ where ⋮ was, ⋮ at the top of the player)
            place(plus, rightX - plus.getMeasuredWidth(), devY - plus.getMeasuredHeight() / 2);
            placeMoreTop(getWidth());
            place(title, cl, (int) titleBigY);
            place(artist, cl, (int) titleBigY + Ui.dp(32));
            place(seek, cl - Ui.dp(8), (int) seekY - seek.getMeasuredHeight() + Ui.dp(10));
            place(elapsed, cl, (int) timesY);
            place(remain, cr - remain.getMeasuredWidth(), (int) timesY);
            place(audioBadge, mid - audioBadge.getMeasuredWidth() / 2, (int) timesY - Ui.dp(3));
            // (never closer than the buttons' own halves and a little air: they grew, user 2026-12-01)
            int step = Math.max(Math.min(Ui.dp(86), cw / 4), (prev.getMeasuredWidth() + play.getMeasuredWidth()) / 2 + Ui.dp(2));
            place(shuffleBtn, cl - Ui.dp(4), cy - shuffleBtn.getMeasuredHeight() / 2);
            place(prev, mid - step - prev.getMeasuredWidth() / 2, cy - prev.getMeasuredHeight() / 2);
            place(play, mid - play.getMeasuredWidth() / 2, cy - play.getMeasuredHeight() / 2);
            place(next, mid + step - next.getMeasuredWidth() / 2, cy - next.getMeasuredHeight() / 2);
            place(repeatBtn, cr - repeatBtn.getMeasuredWidth() + Ui.dp(4), cy - repeatBtn.getMeasuredHeight() / 2);
            actionPill.setVisibility(GONE);
            int btnS = lyricsBtn.getMeasuredHeight();
            int by = (int) bottomY - btnS / 2;
            place(lyricsBtn, cl - Ui.dp(4), by);
            place(queueBtn, cr - queueBtn.getMeasuredWidth() + Ui.dp(4), by);
            int chipX = cl - Ui.dp(4) + btnS + Ui.dp(4);
            place(chip, chipX, (int) bottomY - chip.getMeasuredHeight() / 2);
            vol.setVisibility(volOn() ? VISIBLE : GONE);
            int volL = chipX + chip.getMeasuredWidth() + Ui.dp(8);
            place(vol, volL, (int) bottomY - vol.getMeasuredHeight() / 2);
            place(panelHost, (int) panelRect.left, (int) panelRect.top);
            place(pane2Host, (int) pane2Rect.left, (int) pane2Rect.top);
            // the glass card behind them all (user 2026-12-01, "커버화면 가로모드. 이것도 통일성있게"): from above the
            // title down past the bottom row, 16dp outside the column's edges and never past the window's side
            int pad = Ui.dp(16);
            int ct = (int) titleBigY - pad;
            int cb = Math.min(content.getHeight() - Ui.navInset - Ui.dp(6), (int) bottomY + btnS / 2 + Ui.dp(12));
            int cL = cl - pad, cR = Math.min(content.getWidth() - Ui.dp(10), cr + pad);
            exact(infoCard, cR - cL, Math.max(Ui.dp(40), cb - ct));
            place(infoCard, cL, ct);
            if (infoCard.getVisibility() == GONE) infoCard.setVisibility(mode < 0.7f ? VISIBLE : INVISIBLE);
        }

        /**
         * Full-window player (tablet UI). Stage 2 (no pane): big cover, title and artist centred, the progress bar and the
         * transport centred under them, song info / like / more at the bottom left, lyrics · queue and volume at the bottom
         * right. Stage 3 (lyrics or queue): the whole cover at the top of the left half with its reflection under it, a
         * floating card at its bottom holds the song and
         * every control, lyrics or the queue fill the right half with the lyrics · queue switch under them. Everything
         * glides between the two with the pane (sideK).
         */
        private void layoutWide(int W) {
            float k = layK();
            int side = Ui.dp(24);
            // "back to the split", top left (user 2026-12-01, round 2; U1 6.4 had it top right)
            int my = Ui.statusInset + Ui.dp(8);
            place(modeSide, Ui.dp(12), my);
            // big title + artist centred under the cover (stage 2 only)
            // (title and artist at the card's left, ♡ · … at the right of their row, as on the lyrics card: everywhere)
            // (user 12-03, "플래토 좌우 이동할때 제목 이상한 동작?": the big title stayed put in the right column while the
            // card it sits on slid to the cover's column; it rides with the card now, as its small one does)
            float cdx = Ui.lerp(card2.left, cardX, k) - card2.left, cdy = Ui.lerp(card2.top, cardY, k) - card2.top;
            place(title, (int) (col2X - seekW2 / 2f + cdx), (int) (title2Y + cdy));
            place(artist, (int) (col2X - seekW2 / 2f + cdx), (int) (title2Y + cdy) + Ui.dp(32));
            int tg = android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL;
            if (title.getGravity() != tg) { title.setGravity(tg); artist.setGravity(tg); }
            place(nowLine, (int) nowLineRect.left, (int) nowLineRect.top);
            // info card (stage 3)
            // (user 2026-12-01: "전체화면에서도 정보카드": in stage 2 too, behind the title, progress bar and transport;
            // it glides to its stage 3 place with the pane)
            place(infoCard, (int) Ui.lerp(card2.left, cardX, k), (int) Ui.lerp(card2.top, cardY, k));
            syncFoldBar();
            float cx0 = cardX + Ui.dpf(CARD_IN_DP), cin = cardW - 2 * Ui.dpf(CARD_IN_DP);
            // song info: bottom left → top of the card
            float it2x = side, it2y = corner2Y - Ui.dpf(23);
            // (user 2026-12-02, Fold6 on its side, "곡 제목이 플래토 있는걸 데려가지 않고 어디선가 솟아옴": where stage 2 shows
            // the song only as the card's big title, the card's small one starts from that title's place and goes with
            // the card, taking over from it at once, so the title travels with the plateau)
            if (cornersBelow || twoCol) {
                it2x = col2X - seekW2 / 2f;
                it2y = title2Y + (title.getMeasuredHeight() - infoTitle.getMeasuredHeight()) / 2f;
            }
            float it3x = cx0, it3y = cardY + Ui.dpf(14);
            // (landB: the title where the right column's card has it, user 12-03 "플래토 폭은 같은데 높이가 다르다?")
            if (landB() && landCardH2 > 0f) it3y = cardY + Ui.dpf(18) + (title.getMeasuredHeight() - infoTitle.getMeasuredHeight()) / 2f;
            // (folded to the strip's height: the title and artist centred in it)
            if (foldAmt > 0.001f && !prevFold()) it3y = Ui.lerp(it3y, cardY + (cardH - Ui.dpf(24) - infoArtist.getMeasuredHeight()) / 2f, foldAmt);
            // (both ends kept relative to the card, so the small title never drifts across it on the way)
            float ckx = Ui.lerp(card2.left, cardX, k), cky = Ui.lerp(card2.top, cardY, k);
            int itx = (int) (ckx + Ui.lerp(it2x - card2.left, it3x - cardX, k)), ity = (int) (cky + Ui.lerp(it2y - card2.top, it3y - cardY, k));
            // (user 12-03 01:39 KST, 폴드 울트라 on its side, "제목은 왜 작아지는거애 플래토가 같은데?": where the card is the
            // same size in both columns (landB), its title and artist under the cover are the right column's sizes too)
            boolean sameType = landB() && !phoneSide;
            float its = sameType ? title.getTextSize() : Ui.sp(16), ias = sameType ? artist.getTextSize() : Ui.sp(14);
            if (Math.abs(infoTitle.getTextSize() - its) > 0.5f) infoTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, its);
            if (Math.abs(infoArtist.getTextSize() - ias) > 0.5f) infoArtist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, ias);
            place(infoTitle, itx, ity);
            place(infoArtist, itx, ity + Ui.dp(sameType ? 32 : 24));
            // like / more: beside the song info → top right of the card
            float bs = Ui.dpf(38);
            float r2 = cornersBelow ? side + bs * 2 + Ui.dpf(4) : side + Ui.dpf(200) + Ui.dpf(8) + bs * 2;
            float r3 = cx0 + cin + Ui.dpf(4);
            // (U1 7.1: two columns: a row of their own under the transport, centred in the column)
            r2 = col2X + seekW2 / 2f + Ui.dpf(4);
            // (user 2026-12-01, Cider review: level with the title's line, not between the title and the artist)
            float star2 = title2Y + title.getMeasuredHeight() / 2f;
            float rr = Ui.lerp(r2, r3, k), ry = Ui.lerp(capMid(title, title2Y), capMid(infoTitle, it3y), k);
            // (user 2026-12-02, Spotify's layout: the one ＋ where ⋮ was, ⋮ at the top of the player)
            place(plus, (int) (rr - bs), (int) (ry - bs / 2f));
            placeMoreTop(getWidth());
            // progress bar with the times under its ends and the quality badge between them (U1 3.3)
            int sw = seek.getMeasuredWidth() - Ui.dp(16);
            float sx = Ui.lerp(col2X - seekW2 / 2f, cx0, k);
            // (One UI: the wave rises above its line, which sits near the bottom of the view)
            place(seek, (int) sx - Ui.dp(8), (int) (seekY - seek.getMeasuredHeight() + Ui.dpf(10)));
            place(elapsed, (int) sx, (int) timesY);
            place(remain, (int) sx + sw - remain.getMeasuredWidth(), (int) timesY);
            place(audioBadge, (int) (sx + (sw - audioBadge.getMeasuredWidth()) / 2f),
                    (int) timesY + (elapsed.getMeasuredHeight() - audioBadge.getMeasuredHeight()) / 2);
            // output chip (U1 3.3): beside the lyrics / queue buttons at the bottom right, in both stages (stage 2: left
            // of them by the volume; stage 3: left of the switch under the right half)
            int btnS0 = lyricsBtn.getMeasuredWidth();
            float pw0 = btnS0 * 2 + Ui.dpf(12);
            float v2x0 = W - side - volW2, p2x0 = v2x0 - Ui.dpf(14) - pw0;
            // (stage 2: as wide as the room left of the buttons, clear of like / more at the bottom left)
            float bs0 = Ui.dpf(38);
            float leftEnd = cornersBelow ? side + bs0 * 2 + Ui.dpf(4) : side + Ui.dpf(200) + Ui.dpf(8) + bs0 * 2;
            int chipRoom = (int) Math.max(Ui.dpf(40), p2x0 - Ui.dpf(12) - leftEnd - Ui.dpf(8));
            if (k < 1f && chip.getMeasuredWidth() > chipRoom) {
                chip.measure(MeasureSpec.makeMeasureSpec(chipRoom, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(chip.getMeasuredHeight(), MeasureSpec.EXACTLY));
            }
            int cw = chip.getMeasuredWidth(), chh = chip.getMeasuredHeight();
            float rowL = (stageHalf + W) / 2f - (cw + Ui.dpf(12) + pw0) / 2f, rowCy = bottomY - Ui.dpf(28);
            float c2x = p2x0 - Ui.dpf(12) - cw, c2y = corner2Y - chh / 2f;
            // (U1 7.1: two columns: the output name and lyrics · queue at the column's foot, centred together)
            float twoRowL = col2X - (cw + Ui.dpf(12) + pw0) / 2f;
            if (twoCol) c2x = twoRowL;
            place(chip, (int) Ui.lerp(c2x, rowL, k), (int) Ui.lerp(c2y, rowCy - chh / 2f, k));
            // transport, centred under the progress bar
            int cy = (int) ctrlY, mid = (int) (sx + sw / 2f);
            // (never closer than the buttons' own halves: they grew, user 2026-12-01)
            float minStep = Math.max(k > 0.5f ? cardMinStep : Ui.dpf(36), (prev.getMeasuredWidth() + play.getMeasuredWidth()) / 2f + Ui.dpf(2));
            int step = (int) Math.min(Math.max(Ui.dpf(84), minStep), Math.max(minStep, (sw - prev.getMeasuredWidth()) / (cardTight ? 2f : 4f)));
            for (View v : new View[]{shuffleBtn, repeatBtn}) {
                int want = cardTight ? INVISIBLE : VISIBLE;
                if (v.getVisibility() != want && v.getVisibility() != GONE) v.setVisibility(want);
            }
            place(shuffleBtn, mid - step * 2 - shuffleBtn.getMeasuredWidth() / 2, cy - shuffleBtn.getMeasuredHeight() / 2);
            place(prev, mid - step - prev.getMeasuredWidth() / 2, cy - prev.getMeasuredHeight() / 2);
            place(play, mid - play.getMeasuredWidth() / 2, cy - play.getMeasuredHeight() / 2);
            place(next, mid + step - next.getMeasuredWidth() / 2, cy - next.getMeasuredHeight() / 2);
            place(repeatBtn, mid + step * 2 - repeatBtn.getMeasuredWidth() / 2, cy - repeatBtn.getMeasuredHeight() / 2);
            // volume: bottom right → last row of the card
            float v2x = col2X - volW2 / 2f;
            float v2y = vol2Y + vol.getMeasuredHeight() / 2f;
            place(vol, (int) Ui.lerp(v2x, cx0, k), (int) (Ui.lerp(v2y, vol3Y, k) - vol.getMeasuredHeight() / 2f));
            // lyrics · queue: left of the volume → switch under the right pane
            int btnS = lyricsBtn.getMeasuredWidth();
            float pw = btnS * 2 + Ui.dpf(12);
            float p2x = twoCol ? twoRowL + cw + Ui.dpf(12) : v2x - Ui.dpf(14) - pw, p3x = rowL + cw + Ui.dpf(12);
            // (the strip and the lyrics button beside it: under the card → under the right pane)
            float stL = Ui.lerp(wideStripRect.left, wideStrip3.left, k), stT = Ui.lerp(wideStripRect.top, wideStrip3.top, k);
            float stR = stL + wideStrip.getMeasuredWidth(), stCy = stT + wideStrip.getMeasuredHeight() / 2f;
            float pl = stR + Ui.dpf(12) + (Ui.dpf(44) - btnS) / 2f, pcy = stCy;
            actionPill.setVisibility(GONE);
            place(lyricsBtn, (int) pl, (int) (pcy - btnS / 2f));
            place(queueBtn, (int) (pl + btnS + Ui.dpf(12)), (int) (pcy - btnS / 2f));
            boolean folded = foldAmt * k > 0.5f || prevFoldK() > 0.5f;
            vol.setVisibility(volOn() ? (folded ? INVISIBLE : VISIBLE) : GONE);
            // (folded: the song alone; the controls under it take no taps, the card's tap opens it again)
            foldHide(folded);
            applyFoldAlpha();
            place(panelHost, (int) panelRect.left, (int) panelRect.top);
            place(pane2Host, (int) pane2Rect.left, (int) pane2Rect.top);
            place(stageSplitter, (int) (stageHalf - Ui.dpf(24)), Ui.statusInset);
            // the collapsed song info at the foot
            place(wideStrip, (int) stL, (int) stT);
            int scy = (int) stCy, sx0 = (int) stL + Ui.dp(12);
            place(fromArt, sx0, scy - fromArt.getMeasuredHeight() / 2);
            // one row: the playlist's title at the left; the output's name by its icon (Spotify Connect) at the right end
            place(fromName, sx0 + Ui.dp(40 + 12), scy - fromName.getMeasuredHeight() / 2);
            int ox = (int) stR - Ui.dp(WIDE_OUT_EDGE_DP) - outBtn.getMeasuredWidth();
            place(outBtn, ox, scy - outBtn.getMeasuredHeight() / 2);
            place(outName, ox + Ui.dp(WIDE_OUT_INTO_ICON_DP) - outName.getMeasuredWidth(), scy - outName.getMeasuredHeight() / 2);
            outName.setAlpha(wideOutFolded ? 0f : 1f);
        }

        @Override protected void dispatchDraw(Canvas c) {
            long t0 = FrameStats.begin("np.controls");
            try { drawControls(c); } finally { FrameStats.end("np.controls", t0); }
        }

        private void drawControls(Canvas c) {
            // follow the container: uniform scale + translation (only visible when content alpha > 0), centred in the
            // place the player is heading to (side panel or whole window)
            float s = base.width() > 0 ? rect.width() / base.width() : 1f;
            float offX = liveLyricsRight() ? base.width() - getWidth() : base.centerX() - getWidth() / 2f - base.left;
            // (demo, approved 2026-12-01: text and controls fade in at their places in the growing panel from 45% of
            // the way, drifting up 24dp and growing from 92%)
            float lp = lookP();
            float fa = smoothstep(0.45f, 1f, lp);
            float a = fa * Ui.clamp((stageT - 0.35f) / 0.65f, 0f, 1f);
            boolean pinned = lyricsHeldOnStage();
            if (a <= 0.01f) { if (pinned) drawHeldLyrics(c); return; }
            View np = NowPlaying.this;
            // (jank thread, frame report 7: GPU-bound frames while the open player plays: this was an offscreen copy of the
            // whole window on every controls draw, also when fully shown; only a fade needs the layer)
            int sc = a >= 0.999f ? c.save()
                    : c.saveLayerAlpha(-getLeft(), -getTop(), np.getWidth() - getLeft(), np.getHeight() - getTop(), (int) (255 * a));
            if (stageT < 1f) c.clipRect(rect.left - getLeft(), rect.top - getTop(), rect.right - getLeft(), rect.bottom - getTop());
            c.translate(rect.left + offX * s - getLeft(), rect.top - getTop() + (1f - lp) * Ui.dpf(24));
            c.scale(s, s);
            if (lp < 1f) {
                float k = Ui.lerp(0.92f, 1f, lp);
                c.scale(k, k, getWidth() / 2f, getHeight() / 2f);
            }
            super.dispatchDraw(c);
            c.restoreToCount(sc);
            if (pinned) drawHeldLyrics(c);
        }

        /**
         * User 12-03 14:12 (a recording, "아니 시발 가사 오른쪽 고정"): while the player widens from the split to the whole
         * window or narrows back, the lyrics are not carried by the growing card (scaled, moved, faded with the controls);
         * they are drawn where they are laid out (the window's right half), whole, and stay there.
         */
        private boolean lyricsHeldOnStage() {
            // (user 12-03 14:31, a recording, "가사 고정은 개뿔": narrowing back to the split the player has the split's
            // own layout (lyrics under a small cover and title) from the first frame; those lyrics are held where they are
            // laid out, the window's right half, too, not faded in and slid across with the rest)
            if (panel != 1 || stageT >= 1f || !(wide || side || (stageAnim != null && stageAnim.isRunning())) || panelHost.getVisibility() != VISIBLE || main == null || main.root == null) return false;
            int rw = main.root.getWidth();
            return rw > 0 && !SplitRatio.thirds(rw / Ui.density);
        }
        private boolean drawingHeld;

        /**
         * User 12-03 14:31 (a recording, "가사 고정은 개뿔"): while the boundary is dragged with the lyrics open, the player
         * is laid out at the width it had (onMeasure) and kept against the window's right edge, the new room at its left
         * showing the background; it was centred in the growing panel, so the lyrics slid left at half the finger's pace.
         */
        private boolean liveLyricsRight() {
            return side && livePanelPx > 0 && panel == 1 && getWidth() < base.width() - 0.5f;
        }

        /**
         * Where the lyrics' lines are drawn this frame, in the window's pixels (tests, CI): the text's left and right
         * edges, the sung line's top, how opaque (0..1), and 1 where they are held in place (else 0).
         */
        float[] lyricsText() {
            float[] o = Glass.abs(this), ro = main != null && main.root != null ? Glass.abs(main.root) : new float[2];
            float ox = o[0] - ro[0], oy = o[1] - ro[1];
            float x0 = panelHost.getLeft() + lyrics.getLeft(), y0 = panelHost.getTop() + lyrics.getTop();
            float l = x0 + lyrics.pad, r = x0 + lyrics.getWidth() - lyrics.padR, y = y0 + lyrics.slotY;
            boolean held = lyricsHeldOnStage();
            float a = panelHost.getVisibility() == VISIBLE && lyrics.getVisibility() == VISIBLE ? getAlpha() : 0f;
            if (!held) {
                float s = base.width() > 0 ? rect.width() / base.width() : 1f;
                float offX = liveLyricsRight() ? base.width() - getWidth() : base.centerX() - getWidth() / 2f - base.left;
                float tx = rect.left + offX * s - getLeft(), ty = rect.top - getTop() + (1f - openP) * Ui.dpf(24);
                l = tx + l * s; r = tx + r * s; y = ty + y * s;
                a *= smoothstep(0.45f, 1f, openP) * Ui.clamp((stageT - 0.35f) / 0.65f, 0f, 1f);
            }
            return new float[]{ox + l, ox + r, oy + y, a, held ? 1f : 0f};
        }

        /** Where the lyrics are drawn this frame, in the window's pixels, and how opaque (CI's frame trace). */
        String ciLyricsDrawn() {
            int[] o = new int[2];
            getLocationOnScreen(o);
            float l = panelHost.getLeft(), r = panelHost.getRight(), a = panelHost.getVisibility() == VISIBLE ? 1f : 0f;
            if (!lyricsHeldOnStage()) {
                float s = base.width() > 0 ? rect.width() / base.width() : 1f;
                float offX = liveLyricsRight() ? base.width() - getWidth() : base.centerX() - getWidth() / 2f - base.left;
                float tx = rect.left + offX * s - getLeft();
                l = tx + l * s;
                r = tx + r * s;
                a *= smoothstep(0.45f, 1f, openP) * Ui.clamp((stageT - 0.35f) / 0.65f, 0f, 1f);
            }
            a *= getAlpha();
            return "lyr=" + Math.round(o[0] + l) + ".." + Math.round(o[0] + r) + " a=" + Math.round(a * 100) + " top=" + panelHost.getTop()
                + " content=" + o[0] + "+" + getWidth() + " stageT=" + Math.round(stageT * 100) + " wide=" + wide + " side=" + side
                + " live=" + livePanelPx + " held=" + lyricsHeldOnStage();
        }

        private void drawHeldLyrics(Canvas c) {
            drawingHeld = true;
            try { super.drawChild(c, panelHost, getDrawingTime()); } finally { drawingHeld = false; }
        }

        @Override protected boolean drawChild(Canvas c, View child, long t) {
            if (child == panelHost && !drawingHeld && lyricsHeldOnStage()) return false;
            return super.drawChild(c, child, t);
        }
    }

    /**
     * User 12-03 14:31 (a recording, "가사 고정은 개뿔", and before it "가사 오른쪽 고정"): on an unfolded screen the split's
     * player beside the pages shows its lyrics exactly where the full screen shows them, the window's right half: the
     * same left and right edges, the same size, the sung line at the same height in the window. The player widening to
     * the whole window or narrowing back then changes nothing in the lyrics; only the rest comes and goes beside them.
     */
    private boolean splitLyricsLikeFull() {
        View root = main != null ? main.root : null;
        int rw = root != null ? root.getWidth() : 0;
        return side && fullBleed && rw > 0 && tabletWindow() && !SplitRatio.thirds(rw / Ui.density);
    }

    /** The full screen's lyrics pane width at this window's width (its right half less 8dp each side). */
    private float fullLyricsPaneW() {
        int rw = main.root.getWidth();
        return rw - rw / 2f - 2f * Ui.dpf(8);
    }

    /**
     * The lyrics' edges and the sung line's height, in the window (px), worked out from the window alone, the same in
     * the full screen and in the split (the full screen's right half, its 8dp margins and the big look's 26dp inset).
     */
    private void syncLyricsPlace() {
        View root = main != null ? main.root : null;
        int rw = root != null ? root.getWidth() : 0, rh = root != null ? root.getHeight() : 0;
        boolean unfolded = rw > 0 && tabletWindow() && !SplitRatio.thirds(rw / Ui.density);
        if (!unfolded || lyrics.getParent() != panelHost || lyrics.getWidth() <= 0 || !((wide && !side) || splitLyricsLikeFull())) {
            lyrics.setFixedPlace(-1, -1, Float.NaN);
            return;
        }
        float[] lo = Glass.abs(lyrics), ro = Glass.abs(root);
        float lx = lo[0] - ro[0] - lyrics.getTranslationX(), ly = lo[1] - ro[1] - content.getTranslationY();
        float l = rw / 2f + Ui.dpf(8) + Ui.dp(26), r = rw - Ui.dpf(8) - Ui.dp(26);
        float a = Ui.statusInset + 0.30f * (rh - Ui.statusInset - Ui.navInset);
        lyrics.setFixedPlace(Math.max(0, Math.round(l - lx)), Math.max(0, Math.round(lx + lyrics.getWidth() - r)), a - ly);
    }

    /** Dynamically adjusts title/artist measured bounds so marquee text never overlaps the Like / More buttons. */
    private void applyTitleBoundsWidth(int targetW) {
        if (targetW <= 0) return;
        if (title.getWidth() != targetW) {
            int l = title.getLeft(), t = title.getTop(), h = Math.max(Ui.dp(30), title.getHeight());
            title.measure(MeasureSpec.makeMeasureSpec(targetW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            title.layout(l, t, l + targetW, t + h);
            title.setSelected(true);
        }
        if (artist.getWidth() != targetW) {
            int l = artist.getLeft(), t = artist.getTop(), h = Math.max(Ui.dp(24), artist.getHeight());
            artist.measure(MeasureSpec.makeMeasureSpec(targetW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            artist.layout(l, t, l + targetW, t + h);
            artist.setSelected(true);
        }
    }

    // ---------------------------------------------------------------- cover page: turn the cover over to the album
    /** Camera distance of the turn (px), the same for the drawn front and the back view: 12 times the region's width. */
    private float flipDistance() { return 12f * Math.max(1, content.getWidth()); }

    /** The settled cover page (no swipe, no pane, no sheet) and the touch is in the region: a long press turns it over. */
    private boolean flipHit(float x, float y) {
        return fullBleed && panel == 0 && mode < 0.01f && !paging && swipeX == 0f && sheetK <= 0.001f
                && flipRect.contains(x - content.getLeft(), y - content.getTop());
    }

    /** Turned over (or turning) and the touch is in the turned region: the back's, not the player's swipes. */
    private boolean flipHolds(float x, float y) {
        return fullBleed && (flipK > 0.001f || flipTo > 0f) && flipRect.contains(x - content.getLeft(), y - content.getTop());
    }

    /** Long press on the cover (or TalkBack's "album" action): over to the album; again: back to the cover. */
    void toggleFlip() {
        if (flipTo > 0.5f) { flipBack(true); return; }
        if (!fullBleed || panel != 0 || mode > 0.01f || paging) return;
        Player.Track t = Player.track;
        flipTrackId = t == null ? null : t.id;
        albumBack.bind(t);
        animateFlip(1f);
    }

    /** Turns the cover back: animated (a tap), or at once (another song, page, layout, window, closing). */
    void flipBack(boolean animate) {
        if (flipTo <= 0f && flipK <= 0f) return;
        if (animate && fullBleed && isOpen()) { animateFlip(0f); return; }
        if (flipAnim != null) flipAnim.cancel();
        flipTo = 0f;
        flipK = 0f;
        applyFlip();
    }

    private void animateFlip(float to) {
        if (flipAnim != null) flipAnim.cancel();
        flipTo = to;
        if (flipK == to) { applyFlip(); return; }
        // (a turn reversed half way takes the time that is left)
        long ms = Math.max(120L, Math.round(400 * Math.abs(to - flipK)));
        flipAnim = Ui.animate(flipK, to, ms, Ui.ONEUI_SINE_80, a -> { flipK = (float) a.getAnimatedValue(); applyFlip(); });
    }

    /** The back is shown for the second half of the turn, turning in from edge-on (-90 degrees) to flat. */
    private void applyFlip() {
        boolean back = fullBleed && flipK >= 0.5f;
        int v = back ? VISIBLE : GONE;
        if (albumBack.getVisibility() != v) albumBack.setVisibility(v);
        albumBack.setRotationY(back ? (flipK - 1f) * 180f : 0f);
        // TalkBack: the region says "show album" while the cover is shown; the back's thumbnail says "back to cover"
        // (INVISIBLE, not GONE, in the full-bleed layout: raising the queue sheet hides it without a new layout)
        int tv = fullBleed && panel == 0 && flipK < 0.5f ? VISIBLE : fullBleed ? INVISIBLE : GONE;
        if (flipTarget.getVisibility() != tv) flipTarget.setVisibility(tv);
        invalidate();
    }

    /**
     * The turning front's matrix: what {@link View#setRotationY} with the back's camera distance and pivot gives a view
     * the size of the region (taken from a view that is never shown), so front and back turn the same way.
     */
    private Matrix flipMatrix(float deg) {
        int w = Math.max(1, Math.round(flipRoot.width())), h = Math.max(1, Math.round(flipRoot.height()));
        if (flipProbe.getWidth() != w || flipProbe.getHeight() != h) flipProbe.layout(0, 0, w, h);
        flipProbe.setPivotX(w / 2f);
        flipProbe.setPivotY(h / 2f);
        flipProbe.setCameraDistance(flipDistance());
        flipProbe.setRotationY(deg);
        flipM.set(flipProbe.getMatrix());
        flipM.preTranslate(-flipRoot.left, -flipRoot.top);
        flipM.postTranslate(flipRoot.left, flipRoot.top);
        return flipM;
    }

    /** The darkening over the bed (and, fading out, under the region): the album side is white on it. */
    private static final int BED_DARK = 0xB8141416;
    { bedFadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN)); }

    /**
     * What the region turns over on (seen beside the turning front, and behind the back): the cover's deep blur,
     * darkened. It goes on under the region, fading out over the mirror there as the turn comes in, so there is no hard
     * line where the region ends.
     */
    private void drawFlipBed(Canvas c) {
        // (whole pixels where the region and the part under it meet, and past the fade's end: no seam, no half row)
        float th = Math.round(Ui.dpf(120)), bottom = Math.round(flipRoot.bottom);
        int sc = c.save();
        c.clipRect(flipRoot.left, flipRoot.top, flipRoot.right, bottom);
        drawBedImage(c, th);
        c.restoreToCount(sc);
        float t = Ui.clamp(flipK * 2f, 0f, 1f);
        if (t <= 0.004f) return;
        int layer = c.saveLayerAlpha(flipRoot.left, bottom, flipRoot.right, bottom + th, Math.round(255 * t));
        c.clipRect(flipRoot.left, bottom, flipRoot.right, bottom + th);
        drawBedImage(c, th);
        if (bedFade == null || bedFadeB != bottom || bedFadeH != th) {
            bedFadeB = bottom; bedFadeH = th;
            bedFade = new LinearGradient(0, bottom, 0, bottom + th - 1f, SMOOTH_FADE_COLS, SMOOTH_FADE_POS, Shader.TileMode.CLAMP);
        }
        bedFadePaint.setShader(bedFade);
        c.drawRect(flipRoot.left - 1f, bottom - 1f, flipRoot.right + 1f, bottom + th + 2f, bedFadePaint);
        c.restoreToCount(layer);
    }

    /** The bed's picture over the region and {@code tail} below it (drawn where the canvas is clipped to). */
    private void drawBedImage(Canvas c, float tail) {
        Bitmap b = soft();
        if (b != null) {
            float w = flipRoot.width(), h = flipRoot.height() + tail;
            float k = Math.max(w / b.getWidth(), h / b.getHeight());
            bedM.setScale(k, k);
            bedM.postTranslate(flipRoot.centerX() - b.getWidth() * k / 2f, flipRoot.top + h / 2f - b.getHeight() * k / 2f);
            bedPaint.setColorFilter(artBgPaint.getColorFilter());
            c.drawBitmap(b, bedM, bedPaint);
        } else {
            c.drawColor(pal[0]);
        }
        c.drawColor(BED_DARK);
    }

    // ---------------------------------------------------------------- stage 3 card
    private View[] cardControls() { return new View[]{seek, elapsed, remain, shuffleBtn, prev, play, next, repeatBtn, vol, star, plus}; }

    private boolean touchExploring() {
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        return am != null && am.isTouchExplorationEnabled();
    }

    /** U1 6.5: the stage 3 card always holds every control, fully there (it no longer folds to the song info). */
    private void applyCardControls() {
        for (View v : cardControls()) {
            if (v == star && Player.local()) continue;   // (no like for device music)
            if (!GlassMenu.isSourceHidden(v)) v.setAlpha(1f);
        }
    }

    // ---------------------------------------------------------------- lyrics page: the controls step aside
    /**
     * Full-bleed lyrics page (phone, side panel): 1 = the cover page's controls (title row, times, strip) shown; 0 = the
     * lyrics page's one look. It follows the page change itself ({@link #oneLyricsPage}), see applyModeInner.
     */
    float chromeK = 1f;
    /** The page change under way is the lyrics page's (to it or back from it): the one look's controls follow it. */
    private boolean oneLyricsPage;
    /** Controls the lyrics page hid (INVISIBLE: no taps, TalkBack skips them); only these are shown again. */
    private final java.util.Set<View> chromeHidden = new java.util.HashSet<>();

    /** The touch lands on previous / play / next (kept on the lyrics page's full screen: they take it as usual). */
    private boolean onTransport(MotionEvent e) {
        float x = e.getX() - content.getLeft() - content.getTranslationX(), y = e.getY() - content.getTop() - content.getTranslationY();
        for (View v : new View[]{shuffleBtn, prev, play, next, repeatBtn}) {
            float ty = v.getTranslationY();
            if (v.getVisibility() == VISIBLE && x >= v.getLeft() && x <= v.getRight() && y >= v.getTop() + ty && y <= v.getBottom() + ty) return true;
        }
        // (and the lyrics' buttons in the row just above them, user 2026-12-01: pressed at once, also while hidden)
        if (panel == 1 && lyrics != null && lyrics.isShown()) {
            int[] me = new int[2], lv = new int[2];
            getLocationInWindow(me); lyrics.getLocationInWindow(lv);
            float lx = e.getX() + me[0] - lv[0], ly = e.getY() + me[1] - lv[1];
            for (RectF r : new RectF[]{lyrics.singRect, lyrics.setRect, lyrics.startRect, lyrics.queueRect})
                if (!r.isEmpty() && r.contains(lx, ly)) return true;
        }
        return false;
    }
    /** Below this (in the pane's coordinates) touches on the pane go to the controls under it (-1: the whole pane). */
    private float paneTouchBottom = -1f, paneTouchTop;

    /**
     * Full-bleed: where the lyrics pane starts (the content's coordinates), above the lyrics' place under the title row:
     * just under the grabber (side panel: under the expand button), where the lyrics reach once the controls have faded.
     */
    private float paneHostTop() {
        return Math.min(panelRect.top, Ui.statusInset + Ui.dpf(side ? 52 : 24));
    }
    private final android.graphics.Rect paneClip = new android.graphics.Rect();

    private View[] chromeViews() {
        // (user 2026-12-02, "스플릿뷰 가사모드 맨 위에 그거 없다": the header (the small cover, title, artist and …) stays at
        // the top of the lyrics page while the rest of the controls step aside)
        if (keepTransport()) return new View[]{star, elapsed, remain, chip, vol,
                actionPill, fromArt, fromLabel, fromName, fromCount, addBtn, lyricsBtn, queueBtn, outBtn, outName};
        if (keepTransport()) return new View[]{star, plus, audioBadge, seek, elapsed, remain, chip, vol,
                actionPill, fromArt, fromLabel, fromName, fromCount, addBtn, lyricsBtn, queueBtn, outBtn, outName};
        return new View[]{star, plus, audioBadge, seek, elapsed, remain, chip, shuffleBtn, prev, play, next, repeatBtn, vol,
                actionPill, fromArt, fromLabel, fromName, fromCount, addBtn, lyricsBtn, queueBtn, outBtn, outName};
    }
    /**
     * The lyrics page's full screen keeps previous / play / next at its foot (user 2026-12-01), on the cover screen only
     * ("이거 커버화면만인거 알지? 전체에서는 아래에 필요없으니깐"), and in the split's side panel too (user 2026-12-02,
     * "스플릿 뷰에서도 가사 전체화면 아래쪽 플레이어 추가").
     */
    private boolean keepTransport() { return !wide || fullBleed; }
    // (user 12-03 20:50 KST, "가사 나올땐 모드가 두가지잖아 ... 그 구분을 없애지고": the lyrics page has one look: the header at
    // the top, the lyrics' buttons just above the small plateau (the plateau without its title rows, user 12-03 21:24) at the
    // foot; nothing waits to hide and a touch brings nothing back. The two looks before it are gone, not kept behind a switch)
    /** How far previous / play / next have come down to the foot while the lyrics page's controls hide (px). */
    private float transportDrop;
    /** The lyrics' buttons' row at the foot: 30dp buttons, 8dp above and below. */
    static final float SING_ROW_DP = 40f;

    /** Controls back at once (another page, layout or window, closing, TalkBack): nothing waits to hide them. */
    private void resetChrome() {
        if (chromeK == 1f && chromeHidden.isEmpty() && !chromeFaded) return;
        chromeK = 1f;
        for (View v : chromeHidden) v.setVisibility(VISIBLE);
        chromeHidden.clear();
        if (chromeFaded) {
            for (View v : chromeViews()) if (!GlassMenu.isSourceHidden(v)) v.setAlpha(1f);
            chromeFaded = false;
        }
        applyMode();
    }

    /**
     * Applies {@link #chromeK} to the controls {@link #applyMode} does not fade itself, hides what is (nearly) gone, and
     * lets the lyrics run down into the space they leave: only the lyrics' viewport and the pane's clip change, no layout.
     */
    private void applyChrome() {
        if (!fullBleed) {
            // (the pane is its own height in the other layouts)
            lyrics.setViewport(0f, -1f);
            // (the small plateau is the lyrics page's only; on its way out it goes with the glide)
            if (!glide.containsKey(miniPlate) && miniPlate.getVisibility() != GONE) miniPlate.setVisibility(GONE);
            paneTouchBottom = -1f;
            paneTouchTop = 0f;
            if (panelHost.getClipBounds() != null) { panelHost.setClipBounds(null); paneClip.setEmpty(); }
            return;
        }
        float k = chromeK;
        // (only while they are faded, or once on the way back: title / artist cross-fade on a song change by themselves)
        if (k < 1f || chromeFaded) {
            for (View v : new View[]{seek, elapsed, remain, vol, actionPill, fromArt, fromLabel, fromName,
                    fromCount, addBtn, lyricsBtn, queueBtn, outName}) {
                if (v == seek) continue;
                if (!GlassMenu.isSourceHidden(v)) v.setAlpha(k);
            }
            chromeFaded = k < 1f;
        }
        for (View v : chromeViews()) {
            if (k < 0.02f) {
                if (v.getVisibility() == VISIBLE) { v.setVisibility(INVISIBLE); chromeHidden.add(v); }
            } else if (chromeHidden.remove(v)) {
                v.setVisibility(VISIBLE);
            }
        }
        // the pane reaches from under the grabber down to the screen's bottom; the lyrics are shown between the title row
        // and the controls, or (hidden) over the whole of it (round 2 review: the top too, not only the bottom)
        // (user 2026-12-03 on the cover screen, "가사 사라지는게 빨라서 좁게 쓰네" then "?? 멀쩡해짐": the lyrics' window and
        // their buttons sat a status bar's height (36dp) too low until something redrew them. They were worked out from
        // where the pane would go with the status bar's height as it was at that moment, not from where the pane was laid
        // out; now from the pane's own top, and worked out again whenever a layout moves it, see chromeHost)
        float H = content.getHeight(), host = panelHost.isLaidOut() ? panelHost.getTop() : (int) paneHostTop();
        chromeHost = host;
        float normT = panelRect.top - host, normB = panelRect.bottom - host;
        float fullB = Math.max(normB, H - Ui.navInset - Ui.dpf(16) - host);
        // (user 2026-12-01, "가사 전체화면 띄웠을때 맨 아래 컨트롤 버튼 필요함": previous / play / next stay at the foot while
        // the rest hides, so the lyrics run down only to just above them)
        // (user 2026-12-01 "미리보기 상태에서 플레이어 버튼 맨 아래로 내리기": as the rest hides they glide down to the foot,
        // just above the gesture bar, and the lyrics follow them down)
        float drop = keepTransport() && play.getBottom() > 0 ? Math.max(0f, H - Ui.navInset - Ui.dpf(MINI_PLATE_FOOT_DP) - play.getBottom()) : 0f;
        // (user 12-03 21:24, the small plateau is the plateau without its title rows: its foot goes down to the screen's)
        if (keepTransport() && cardLayB > cardLayT) drop = Math.max(0f, H - Ui.navInset - Ui.dpf(PLATEAU_FLOAT_DP) - cardLayB);
        transportDrop = drop * (1f - k);
        transportDropFull = drop;
        if (!sheetLook || sheetK <= 0.001f) for (View v : new View[]{prev, play, next}) v.setTranslationY(transportDrop);
        if (!sheetLook || sheetK <= 0.001f) for (View v : new View[]{shuffleBtn, repeatBtn}) v.setTranslationY(transportDrop);
        oneLookRows(sheetLook ? Ui.clamp(sheetK, 0f, 1f) : 0f);
        placeMiniPlate(1f - k);
        if (keepTransport() && cardLayB > cardLayT) fullB = Math.max(normB, Math.min(fullB, miniTop() - Ui.dpf(8) - host));
        else if (keepTransport() && play.getTop() > 0) fullB = Math.max(normB, Math.min(fullB, play.getTop() + drop - Ui.dpf(8) - host));
        // (the header stays: the lyrics keep their top under it and run down only)
        float vt = normT, vb = Ui.lerp(fullB, normB, k);
        lyrics.setViewport(vt, vb);
        paneTouchTop = vt;
        paneTouchBottom = vb;
        int ct = (int) Math.floor(vt), cb = (int) Math.ceil(vb);
        if (paneClip.top != ct || paneClip.bottom != cb || paneClip.right != panelHost.getWidth()) {
            paneClip.set(0, ct, panelHost.getWidth(), cb);
            panelHost.setClipBounds(paneClip);
        }
    }
    private boolean chromeFaded;
    /** The pane's top {@link #applyChrome} worked the lyrics' window out from (px; NaN: not yet). */
    private float chromeHost = Float.NaN;
    /** The pane's top a fresh {@link #applyChrome} was last asked for. */
    private float chromeRedoFor = Float.NaN;

    /** Positions that interpolate between the artwork layout and the panel layout. */
    /**
     * User 2026-12-01 ("가사 미리보기에서 가사 전체로 넘어갈때 자연스러운 애니메이션, 펼쳐지는 애니메이션"): opened from the
     * live lyric line, the lyrics unfold out of it: the line glides up to where the sung line sits in the lyrics and grows
     * to its size, while the lyrics open up and down from that row (a vertical scale about it) and fade in.
     */
    private boolean lineEntry;
    /** Lyrics opening or closing (from the line or a button): they rise and fade in, see {@link #lyricsIn}. */
    private boolean lyricsFade;

    private void unfoldFromLine(float k) {
        // (phone page: the same Cider-like motion as the wide window, see lyricsIn)
        lyricsIn(k);
    }

    /**
     * Wide full window (user 2026-12-01, "커버화면 노래가사 미리보기<>전체화면 가사 전환 애니메이션 ... 펼쳐지는 애니메이션"):
     * stage 2 ↔ 3 from the lyric line under the cover. The line travels to the sung line's row in the right pane, its
     * text's left edge onto the lyrics' left edge, growing to their size, while the lyrics open up and down from the
     * row it is passing through and take over from it near the end. Closing runs the same way back (sideK 1 → 0).
     */
    private void unfoldWide(float k) {
        lyricsIn(k);
    }

    /**
     * User 2026-12-01, second look ("가사 애니메이션 CIDER 처럼", with a screen recording): no line flying across. The
     * preview line under the cover fades as it lifts a little in the first third of the way; the lyrics then come up
     * into their places from a short way below while they fade in, all lines together. Closing runs it backwards.
     */
    private void lyricsIn(float k) {
        k = Ui.clamp(k, 0f, 1f);
        if (wide && lineEntry) {
            // (the shared line on the wide window: the preview line under the cover travels to its row in the right
            // pane, growing, while the other lines unfold out of it; both ends are laid out the whole way)
            if (k > 0.001f && k < 0.999f) {
                if (shareK < 0f && !beginShare(false, false)) { lyricsFade(k); return; }
                shareK = k;
                lyrics.setUnfold(k, true);
                nowLine.setTranslationY(0f);
                nowLine.setAlpha(0f);
                panelHost.setScaleY(1f);
                panelHost.setTranslationX(0f);
                panelHost.setTranslationY(0f);
                panelHost.setAlpha(Ui.clamp(k / 0.15f, 0f, 1f));
                invalidate();
                return;
            }
            if (shareK >= 0f) { shareK = -1f; lyrics.setUnfold(1f, false); }
        }
        lyricsFade(k);
    }

    /** The plain way: the preview line lifts and fades, then the lyrics rise into place as they fade in. */
    private void lyricsFade(float k) {
        float out = Ui.clamp(k / 0.3f, 0f, 1f);
        nowLine.setPivotX(nowLine.getWidth() / 2f);
        nowLine.setScaleX(1f);
        nowLine.setScaleY(1f);
        nowLine.setTranslationX(0f);
        nowLine.setTranslationY(-Ui.dpf(14) * out);
        nowLine.setAlpha(1f - out);
        // (user 2026-12-01, "꼬였다": the lyrics / queue come in once the cover has mostly gone into the thumbnail, so it
        // never passes over them)
        float e = Ui.clamp((k - 0.5f) / 0.5f, 0f, 1f);
        e = 1f - (1f - e) * (1f - e) * (1f - e);   // (decelerating: quick in, settling into place)
        panelHost.setScaleY(1f);
        panelHost.setTranslationX(0f);
        panelHost.setTranslationY(Ui.dpf(LYRICS_RISE_DP) * (1f - e));
        panelHost.setAlpha(e);
    }

    /** How far below their places the lyrics start as they fade in. */
    static final float LYRICS_RISE_DP = 36f;

    private void resetUnfold() {
        if (panelHost.getScaleY() != 1f) panelHost.setScaleY(1f);
        if (nowLine.getTranslationX() != 0f) nowLine.setTranslationX(0f);
        if (!fullBleed || sheetK <= 0.001f) {
            if (nowLine.getScaleX() != 1f) { nowLine.setScaleX(1f); nowLine.setScaleY(1f); }
            if (sheetK <= 0.001f && nowLine.getTranslationY() != 0f) nowLine.setTranslationY(0f);
        }
    }

    void applyMode() {
        applyMode0();
        // (the layout's own transforms put the controls at their places; the glide's offsets go on over them)
        if (revealing && !glideWant && !glide.isEmpty()) glideViews();
    }

    private void applyMode0() {
        setStripMarquee(fullBleed);
        applyModeInner();
        // (the shared lyric line is drawn by the player while it travels: the preview line itself stays hidden)
        if (shareK >= 0f && nowLine.getAlpha() != 0f) nowLine.setAlpha(0f);
    }

    private void applyModeInner() {
        if (!wide && v4Scale != 1f) syncV4Scale();
        if (wide) {
            syncV4Scale();
            applyTitleBoundsWidth(baseTitleW);
            // centred under the cover; beside lyrics / queue the card's small title takes over
            // (user 2026-12-01, Cider review: at the card's left everywhere, one column too)
            int g = Gravity.START | Gravity.CENTER_VERTICAL;
            title.setGravity(g);
            artist.setGravity(g);
            float lk = layK();
            title.setVisibility(lk < 0.35f ? VISIBLE : INVISIBLE);
            artist.setVisibility(lk < 0.35f ? VISIBLE : INVISIBLE);
            // (U1 7.1: two columns show the song once, in the right column: the card's copy only in stage 3)
            float infoA = cornersBelow || twoCol ? (lk < 0.35f ? 0f : 1f)
                    : 1f;
            infoTitle.setAlpha(infoA);
            infoArtist.setAlpha(infoA);
            // hidden (narrower window, stage 2): like / more sit in its place, so it must not take their taps
            infoTitle.setVisibility(infoA > 0.01f ? VISIBLE : INVISIBLE);
            infoArtist.setVisibility(infoA > 0.01f ? VISIBLE : INVISIBLE);
            float cardA = IMMERSIVE ? 1f : sideK;
            infoCard.setAlpha(cardA);
            infoCard.setVisibility(cardA > 0.02f ? VISIBLE : INVISIBLE);
            // (U1 6.5: the boundary takes a drag once stage 3 has settled)
            // (user 12-03 01:42, "세로에서도 5:5 고정할거니까 필요 없어": where the columns are fixed half and half (upright, and
            // the tall window on its side) there is no boundary to drag)
            int sv = panel != 0 && sideK > 0.99f && landStage && !landB() ? VISIBLE : INVISIBLE;
            if (stageSplitter.getVisibility() != sv && stageSplitter.getVisibility() != GONE) stageSplitter.setVisibility(sv);
            for (View v : new View[]{title, artist, star, more, plus}) {
                v.setTranslationX(0); v.setTranslationY(0);
                if (!GlassMenu.isSourceHidden(v)) { v.setScaleX(1f); v.setScaleY(1f); }
            }
            if (!GlassMenu.isSourceHidden(chip)) { chip.setAlpha(1f); chip.setVisibility(GONE); }
            applyCardControls();
            float pk = WIDE_INLINE ? inlineK : sideK;
            if (WIDE_INLINE) for (View v : new View[]{title, artist}) v.setTranslationX(Ui.dpf(THUMB_SHIFT_DP) * inlineK);
            lyrics.setBig(pk > 0.5f, panel2 == 1 ? pane2Rect.width() : panelRect.width());
            panelHost.setTranslationY(0);
            boolean sliding = sideAnim != null && sideAnim.isRunning();
            if (sliding && (WIDE_INLINE || lineEntry || lyricsFade)) {
                // opened from the lyric line under the cover (or closing back to it): the lyrics unfold out of it
                unfoldWide(pk);
            } else if (sliding) {
                // the pane comes in from the right as the column glides over to the left (and back)
                resetUnfold();
                panelHost.setAlpha(Ui.clamp((sideK - 0.35f) / 0.65f, 0f, 1f));
                panelHost.setTranslationX(Ui.dpf(56) * (1f - sideK));
                nowLine.setAlpha(Ui.clamp(1f - 2f * sideK, 0f, 1f));
            } else {
                resetUnfold();
                panelHost.setAlpha(panel == 0 ? 0f : 1f);
                panelHost.setTranslationX(0f);
                nowLine.setAlpha(WIDE_INLINE && panel != 0 ? 0f : 1f);
            }
            nowLine.sync();
            if (WIDE_INFO_PANE && (panel == PANEL_INFO || panel2 == PANEL_INFO) && wideInfo != null) placeWideInfo();
            applyChrome();
            clearSheetLook();
            invalidate();
            return;
        }
        title.setVisibility(VISIBLE);
        artist.setVisibility(VISIBLE);
        // (user 12-03 14:31, "가사 고정은 개뿔": the split's lyrics beside the pages in the full screen's size, see
        // syncLyricsPlace)
        boolean likeFull = splitLyricsLikeFull();
        lyrics.setBig(likeFull, likeFull ? fullLyricsPaneW() : 0f);
        float k = mode;
        // (user 12-03 21:17, "가사모드 하나랬는데 구 가사모드 거치거 들어가고 있음": the one look's controls go with the page
        // itself, not with a fade of their own after it settled; the old look showed until then)
        if (fullBleed) chromeK = oneLyricsPage ? 1f - Ui.clamp(k, 0f, 1f) : 1f;
        // (full-bleed lyrics page: the controls fade out after a while without a touch, see chromeK)
        float ck = fullBleed ? chromeK : 1f;
        // (full-bleed: the queue sheet rises out of the strip and the player above it folds into a compact block: the
        // lyric line on top, title / artist with a small transport on one row, the progress bar; see applySheetLook)
        float sk = fullBleed ? Ui.clamp(sheetK, 0f, 1f) : 0f;
        float sa = 1f - Ui.clamp(sk * 2f, 0f, 1f);   // what has no place in the compact block fades out first
        // G style: the device/action row under the cover steps aside while lyrics / the queue are open
        float rowA = !fullBleed ? 1f - Ui.clamp(k * 1.6f, 0f, 1f) : ck;
        if (!fullBleed && !GlassMenu.isSourceHidden(chip)) {
            // (full-bleed has no output chip: the name is in the strip, U1 3.3)
            float ca = rowA * sa;
            chip.setAlpha(ca);
            chip.setVisibility(ca < 0.02f ? INVISIBLE : VISIBLE);
        }
        if (!GlassMenu.isSourceHidden(audioBadge) && audioBadge.hasText()) {
            // (full-bleed: between the times, where the rising play button passes: gone before it gets there)
            // (user rule "음질 배지는 플래토에 늘": it stays on the lyrics page too, between the times as on the cover page)
            float badgeA = !fullBleed ? 1f : (keepTransport() ? 1f : ck) * (1f - Ui.clamp(sk / chipGoneBy(), 0f, 1f));
            audioBadge.setAlpha(badgeA);
            audioBadge.setVisibility(badgeA < 0.02f ? INVISIBLE : VISIBLE);
        }
        if (!GlassMenu.isSourceHidden(outBtn)) outBtn.setAlpha(rowA);
        int curGrav = (!fullBleed && !land && k < 0.35f && !wide) ? Gravity.CENTER : (Gravity.START | Gravity.CENTER_VERTICAL);
        if (title.getGravity() != curGrav) {
            title.setGravity(curGrav);
            artist.setGravity(curGrav);
        }
        // (phone on its side: the title stays in its row and makes room for the cover thumbnail beside it)
        float tx = Ui.lerp(0, artSmall.right + Ui.dpf(14) - (land ? colX : Ui.dpf(fullBleed ? 24 : 28)), k);
        float ty = Ui.lerp(0, titleSmallY - titleBigY, k);
        float s = land ? 1f : Ui.lerp(1f, fullBleed ? 0.75f : 0.84f, k);
        float aty = ty - (land ? 0f : Ui.dpf(fullBleed ? 4 : 6) * k);
        int W = content.getWidth();
        if (baseTitleW > 0 && W > 0) {
            int targetW = baseTitleW;
            if (fullBleed && sk >= 0.5f) {
                // compact block: up to the small transport at the right of the row (only changes when the sheet passes
                // half way, so the title is not measured again while it moves)
                float availVisW = W - Ui.dpf(24 + 3 * 44 + 24);
                targetW = Math.min(baseTitleW, Math.max(Ui.dp(60), (int) Math.floor(availVisW / SHEET_TITLE_SCALE)));
            } else if (fullBleed) {
                // (U1 4.3: the whole row, up to the right margin)
                float rightLimit = W - Ui.dpf(24);
                // (the lyrics page's header: up to ＋ beside ⋮, user 12-03 21:02)
                if (k >= 0.5f && more.getWidth() > 0) rightLimit = Math.min(rightLimit, more.getLeft() - Ui.dpf(2) - plus.getWidth() - Ui.dpf(6));
                float visLeft = title.getLeft() + tx;
                float availVisW = Math.max(Ui.dpf(60), rightLimit - visLeft);
                targetW = Math.min(baseTitleW, Math.max(Ui.dp(60), (int) Math.floor(availVisW / Math.max(0.5f, s))));
            } else if (k >= 0.35f) {
                float rightLimit = W - Ui.dpf(20);
                float visLeft = title.getLeft() + tx;
                float availVisW = Math.max(Ui.dpf(80), rightLimit - visLeft);
                targetW = Math.min(baseTitleW, Math.max(Ui.dp(80), (int) Math.floor(availVisW / Math.max(0.5f, s))));
            }
            applyTitleBoundsWidth(targetW);
        }
        // the title rests, then folds into the compact row: left, centred on the row, a little smaller
        float tyPage = ty;
        if (sk > 0f) {
            float tyC = cRowCy - Ui.dpf(SHEET_ROW_HALF) - titleBigY;
            tx = Ui.lerp(tx, 0f, sk);
            ty = Ui.lerp(ty, tyC, sk);
            aty = Ui.lerp(aty, tyC - Ui.dpf(34) * (1f - SHEET_TITLE_SCALE), sk);
            s = Ui.lerp(s, SHEET_TITLE_SCALE, sk);
        }
        title.setPivotX(!fullBleed && k < 0.35f ? title.getWidth() / 2f : 0); title.setPivotY(0);
        artist.setPivotX(!fullBleed && k < 0.35f ? artist.getWidth() / 2f : 0); artist.setPivotY(0);
        title.setScaleX(s); title.setScaleY(s);
        artist.setScaleX(s); artist.setScaleY(s);
        title.setTranslationX(tx); title.setTranslationY(ty);
        artist.setTranslationX(tx); artist.setTranslationY(aty);
        // (user 2026-12-02, "삼점메뉴 겹침. 가사 전체에선 맨 위로 보내자": on the phone the … sits on the title's row, so on the
        // lyrics page it goes up with the title to the header, at its right end, clear of the Aa / Sing chips)
        // (user 2026-12-02, "가사화면에 삼점메뉴 안보임": ⋮ sits at the top right already (Spotify's layout), so it no longer
        // rises with the title; risen too, it left the screen)
        moreDy = 0f;
        // (user 2026-12-02, "이거 삼점메뉴 정렬 앨범아트랑 맞추자": on the lyrics page ⋮ comes down to the small cover's middle)
        if (fullBleed && more.getHeight() > 0) moreDy = Ui.clamp(k, 0f, 1f) * (artSmall.centerY() - (more.getTop() + more.getBottom()) / 2f);
        if (fullBleed) more.setTranslationY(Ui.lerp(moreDy, (cRowCy - (more.getTop() + more.getBottom()) / 2f), sk));
        // (user 12-03 21:02, "플러스 버튼 플래토에서 제목위로 올라갈때 같이 삼점메뉴 옆으로(정렬 맞추기)": on the lyrics page
        // ＋ goes up with the title to the header, just left of ⋮, on its line)
        plusDx = 0f; plusDy = 0f;
        if (fullBleed && plus.getWidth() > 0 && more.getWidth() > 0) {
            float kk = Ui.clamp(k, 0f, 1f);
            plusDx = kk * (more.getLeft() - Ui.dpf(2) - plus.getRight());
            plusDy = kk * (artSmall.centerY() - (plus.getTop() + plus.getBottom()) / 2f);
        }
        if (fullBleed) {
            plus.setTranslationX(plusDx * (1f - Ui.clamp(sk, 0f, 1f)));
            plus.setTranslationY(Ui.lerp(plusDy, (cRowCy - (plus.getTop() + plus.getBottom()) / 2f), sk));
        }
        // (the queue sheet coming up: how far the title row has risen towards the compact row; what sits on it or just
        // above it rises with it while it fades, so the transport rising under it never passes over it: round 2 review)
        float rise = ty - tyPage;
        if (fullBleed) {
            // (U1 4.3: like / more are at the transport's ends: they move with it as the sheet comes up and fade
            // (applySheetLook); the badge rises with the times there too)
            // (back from a layout that faded them with the device row)
            if (!GlassMenu.isSourceHidden(star)) star.setAlpha(ck * sa);
            if (!GlassMenu.isSourceHidden(more)) more.setAlpha(Ui.lerp(ck, 1f, Ui.clamp(mode, 0f, 1f)) * sa);
            // (the lyrics page keeps all five buttons on its small plateau and ＋ goes up beside ⋮, user 12-03 21:02 / 21:24)
            if (!GlassMenu.isSourceHidden(plus)) plus.setAlpha(sa);
            for (View v : new View[]{shuffleBtn, repeatBtn})
                if (!GlassMenu.isSourceHidden(v)) v.setAlpha(1f - Ui.clamp(sk, 0f, 1f));
        } else {
            if (!GlassMenu.isSourceHidden(star)) star.setAlpha(rowA);
            if (!GlassMenu.isSourceHidden(more)) more.setAlpha(rowA);
            if (!GlassMenu.isSourceHidden(plus)) plus.setAlpha(rowA);
            plus.setTranslationY(0);
            plus.setTranslationX(0);
            star.setTranslationY(0);
            more.setTranslationY(0);
            audioBadge.setTranslationY(0);
            audioBadge.setTranslationX(0);
        }
        // (the page under the sheet steps away from the compact block)
        panelHost.setAlpha(Ui.clamp((k - 0.35f) / 0.65f, 0f, 1f) * (1f - Ui.clamp(sk * 1.6f, 0f, 1f)));
        if (fullBleed) {
            // cover ↔ lyrics pages: the pane comes in from the right
            panelHost.setTranslationY(0f);
            panelHost.setTranslationX(lineEntry || lyricsFade ? 0f : (1f - k) * content.getWidth() * 0.35f);
            // (the live line rises into the compact block from either page)
            nowLine.setAlpha(Ui.lerp(Ui.clamp(1f - 2f * k, 0f, 1f), 1f, sk));
            if ((lineEntry || lyricsFade) && sk <= 0.001f) unfoldFromLine(k);
            else if (!lineEntry && !lyricsFade) resetUnfold();
            nowLine.sync();
        } else {
            // (wide: the line under the cover fades as the cover moves aside for lyrics / queue)
            if (wide) { nowLine.setAlpha(Ui.clamp(1f - 2f * sideK, 0f, 1f)); nowLine.sync(); }
            panelHost.setTranslationY((1f - k) * Ui.dpf(30));
            if (wide && lineEntry) unfoldFromLine(Ui.clamp(sideK, 0f, 1f));
            else resetUnfold();
        }
        applyChrome();
        // (after applyChrome: the sheet fades some of the same controls)
        if (fullBleed) applySheetLook(sk);
        else clearSheetLook();
        if (land) {
            // (the cover shrinks onto the card's title row while lyrics / the queue are open: the card, drawn over it,
            // steps aside the way the phone's card does)
            float ca = 1f - Ui.clamp(k * 1.4f, 0f, 1f);
            infoCard.setAlpha(ca);
            infoCard.setVisibility(ca > 0.02f ? VISIBLE : INVISIBLE);
        }
        if (fullBleed && cardPref && !land) {
            // the card belongs to the cover page: it goes with the lyrics / queue page, the sheet and the faded controls
            float ca = ck * (1f - Ui.clamp(k * 1.4f, 0f, 1f)) * sa;
            if (oneLyricsPage && cardLayB > cardLayT) {
                // (user 12-03 21:17, "플래토 폭이 안맞음 ... 구현방법 동일해야": the lyrics page's small plateau is this
                // plateau itself, its top coming down to just above the controls at the foot as the page comes)
                float m = Ui.clamp(k, 0f, 1f);
                int t = Math.round(Ui.lerp(cardLayT, miniTop(), m)), b = Math.round(Ui.lerp(cardLayB, miniBottom(), m));
                if (infoCard.getTop() != t || infoCard.getBottom() != b) { infoCard.setTop(t); infoCard.setBottom(b); infoCard.invalidate(); }
                ca = sa;
            } else if (cardLayB > cardLayT && (infoCard.getTop() != cardLayT || infoCard.getBottom() != cardLayB)) {
                infoCard.setTop(cardLayT); infoCard.setBottom(cardLayB);
            }
            infoCard.setAlpha(ca);
            infoCard.setVisibility(ca > 0.02f ? VISIBLE : INVISIBLE);
        }
        applyFoldAlpha();
        invalidate();
    }

    // ---------------------------------------------------------------- the card folds over the cover
    /**
     * (user 2026-12-01, "전체화면 가사 켜질땐 플래토 접자 ... 가릴때만 접자 ... 플래토가 앨범을 가려서 그래"): with the
     * lyrics open beside it, a card lying over the cover folds to its title row, the progress bar and the transport
     * (the times, the quality badge and the volume go), its foot where it was; a tap on it opens it again until the
     * pane changes. Where it does not lie on the cover it stays whole.
     */
    private float foldAmt;
    private boolean foldWant, foldOpened;
    private ValueAnimator foldAnim;
    static final float FOLD_CARD_DP = 62 + 8;
    /** On its side the card folds over a cover when it would cover more than this share of the cover's height. */
    static final float LAND_FOLD_SHARE = 0.5f;
    /** Taller windows on their side (the Fold, a tablet) never fold the card. */
    static final float LAND_FOLD_MAX_H_DP = 480f;
    /** Lines already sung (was 0x45, raised with the lighter lyrics background, user 2026-12-02). */
    static final int PAST_LINE_COLOR = 0x73FFFFFF;
    /** The lyrics' text shadow. */
    static final int LYRICS_SHADOW = 0x59000000;
    /** The lyrics' Aa / Sing chips: their height and their gap under the pane's top. */
    static final float LYRICS_CHIP_H_DP = 30f, LYRICS_CHIP_TOP_DP = 8f;

    /** A short wide window (the cover screen on its side) with the lyrics open: the chips go up on ⋮'s row. */
    /**
     * User 2026-12-02 (option 1 of three mockups, "1번이 역시 좋은데 플래토가 넘어가면 존나 못생김"): on its side the
     * card never crosses to the right column; it stays under the cover, with the strip under it, whether a pane is
     * open or not. The right column holds the live lines, or the lyrics / the queue.
     */
    static final boolean LAND_CARD_LEFT = false;
    /** On its side the card in the right column (no pane open) is the folded one (user 2026-12-02). */
    static final boolean LAND_PREVIEW_FOLD = true;
    /** The folded right-column card's top and bottom (set with {@link #LAND_PREVIEW_FOLD}). */
    private float prevFoldT, prevFoldB;
    private boolean prevFold() { return landStage && LAND_PREVIEW_FOLD && !LAND_CARD_LEFT && prevFoldB > prevFoldT; }
    /** How folded the controls are for the right-column card: whole at the preview, none once the card is under the cover. */
    private float prevFoldK() { return prevFold() ? Ui.clamp((1f - layK()) * 1.6f - 0.6f, 0f, 1f) : 0f; }

    /**
     * A tall window on its side (tablet, Fold; not a phone on its side). User 2026-12-02 22:28 KST ("가로화면 플래토 동작이
     * 반대라니까? 가사 확장되면 좌측에 축소 플래토. 아닐땐 우측에 가사 미리보기와 확대 플래토"), replacing the earlier
     * swap: lyrics not unfolded, the whole card in the right column under the live lines, above the strip; unfolded, the
     * card under the cover in the left column, folded (the song alone).
     */
    static final boolean LAND_SWAP = true;
    /** A phone on its side: the strip at most this wide (dp), about a portrait phone's width (user 12-03). */
    static final float PHONE_STRIP_MAX_DP = 420f;
    /** A tall window on its side (the 폴드 울트라, the tablet), not a phone: the 5:5 B / B-2 layout (user 12-03). */
    private boolean landB() { return landStage && landSwap && !phoneSide && !WIDE_INLINE; }
    /** B: the right block's foot with the lyrics closed (-1: not B). */
    private float landBlockBot = -1f;
    /** B: the right block's centre line with the lyrics closed (the cover on the left is centred on it). */
    private float landBlockMid = -1f;

    /** How far the card and its controls are towards their place in the split (stage 3): sideK, or 1 on its side. */
    private float layK() {
        if (!landStage) return sideK;
        if (LAND_CARD_LEFT) return 1f;
        // (user 2026-12-02, "가로화면 플래토 동작이 반대라니까? 가사 확장되면 좌측에 축소 플래토. 아닐땐 우측에 가사
        // 미리보기와 확대 플래토": the preview's card is in the right column, whole, and goes under the cover, folded,
        // as the lyrics unfold: no swap)
        return sideK;
    }
    /** LAND_SWAP where there is room for the whole card under the cover (not a phone on its side). */
    private boolean landSwap;
    /** A phone on its side (a short window, under LAND_FOLD_MAX_H_DP): the cover leaves room for the folded card. */
    private boolean phoneSide;

    /**
     * The lyrics' buttons (list, 지금 시작, Aa, Sing) sit on ⋮'s row, centred on it and ending at it, wherever the lyrics
     * open as the split's pane (user 2026-12-02 for a short window; 2026-12-03 "싱, aa 버튼 등 삼점메뉴랑 줄 맞추기" for
     * every split, the 폴드 울트라 / tablet included). Not with the lyrics full screen over a transport kept at the foot:
     * there they stay in a row just above it.
     */
    /** A short window (a phone on its side): under LAND_FOLD_MAX_H_DP. */
    private boolean shortWindow() {
        return getHeight() > 0 && getHeight() < Ui.dpf(LAND_FOLD_MAX_H_DP);
    }

    private boolean lyricsChipsOnMoreRow() {
        return wide && panel == 1 && getHeight() > 0 && !(fullBleed && keepTransport());
    }

    private void animateFold(float to) {
        if (foldAnim != null) foldAnim.cancel();
        if (Math.abs(foldAmt - to) < 0.001f) return;
        if (!isOpen() || getVisibility() != VISIBLE) {
            foldAmt = to;
            content.requestLayout();
            applyMode();
            return;
        }
        foldAnim = Ui.animate(foldAmt, to, 420, Ui.EMPHASIZED, a -> {
            foldAmt = (float) a.getAnimatedValue();
            applyMode();
            content.requestLayout();
        });
    }

    /** The controls the folded card hid (given back when it opens, or in any other layout: user 2026-12-02, "축소
     * 플래토인채 회전시키면 컨트롤버튼 실종되는 버그"). */
    private final java.util.Set<View> foldHidden = new java.util.HashSet<>();
    private boolean foldFaded;
    private void foldHide(boolean hide) {
        if (hide) {
            // (the times and the quality line too: CI pictures of the folded card had 0:06 / -3:15 over the artist, their
            // alpha set again by another pass after applyFoldAlpha)
            for (View v : new View[]{seek, prev, play, next, shuffleBtn, repeatBtn, elapsed, remain, audioBadge})
                if (v.getVisibility() == VISIBLE) { v.setVisibility(INVISIBLE); foldHidden.add(v); }
        } else if (!foldHidden.isEmpty()) {
            for (View v : foldHidden) {
                if (v.getVisibility() == INVISIBLE && !chromeHidden.contains(v)) v.setVisibility(VISIBLE);
                v.setAlpha(1f);
            }
            foldHidden.clear();
        }
    }

    private void applyFoldAlpha() {
        if (!wide) return;
        try { applyFoldAlpha0(); } finally { badgeWithTransport(); }
    }

    /**
     * The quality line shows wherever the transport does (user rule: the plateau holds the same controls on every
     * screen, the Hi-Res line among them). CI's panel sweep found the full window on the Fold with lyrics, queue or
     * song info open drawing play with the quality line still hidden by an earlier fold (INVISIBLE, alpha 0): the line
     * now follows play's own visibility and alpha whenever play is drawn.
     */
    private void badgeWithTransport() {
        if (GlassMenu.isSourceHidden(audioBadge) || !audioBadge.hasText() || audioBadge.getVisibility() == GONE) return;
        if (play.getVisibility() != VISIBLE || play.getAlpha() <= 0.05f) return;
        foldHidden.remove(audioBadge);
        if (audioBadge.getVisibility() != VISIBLE) audioBadge.setVisibility(VISIBLE);
        if (audioBadge.getAlpha() < play.getAlpha()) audioBadge.setAlpha(play.getAlpha());
    }

    private void applyFoldAlpha0() {
        float fk = Math.max(Ui.clamp(foldAmt * sideK * 1.6f, 0f, 1f), prevFoldK());
        // (folded, the controls too: set, not multiplied, so they come back whole when it opens)
        for (View v : new View[]{seek, shuffleBtn, prev, play, next, repeatBtn})
            if (!GlassMenu.isSourceHidden(v)) v.setAlpha(1f - fk);
        boolean was = foldFaded;
        foldFaded = fk > 0.001f;
        if (fk <= 0.001f && !was) return;
        // (user 2026-12-02, a phone on its side, "이 플래토에서 음질 표기 안나오네": set from their own level, not multiplied
        // into what they had: frame after frame of the fold the times and the quality line went on fading, and with
        // nothing in the wide layout setting the quality line back it stayed gone once the card opened again)
        for (View v : new View[]{elapsed, remain, audioBadge, vol}) {
            if (v.getVisibility() == GONE || GlassMenu.isSourceHidden(v)) continue;
            float base = v == audioBadge ? 1f : chromeFaded ? chromeK : 1f;
            v.setAlpha(base * (1f - fk));
        }
    }

    /** The phone strip as a card (user 2026-12-01): inset from the sides like the glass plateau, its height, and its gap
     * above the navigation bar (small: a larger gap takes the room the top band needs on ordinary phones). */
    // (user 2026-12-02 on the Fold6, "플래토 작음": the plateau spans the width now, so the strip, as wide as it, does too)
    // (user 2026-12-02, "아래 재생바 폭. 플래토랑 같아야해": the plateau floats PLATEAU_FLOAT_DP inside the sides, so the strip
    // does too; rising into the sheet it still widens to the window)
    static final float STRIP_IN_DP = PLATEAU_FLOAT_DP, STRIP_H_DP = 72f, STRIP_GAP_DP = 4f;

    /** The phone strip's height: 72dp (user 2026-12-02, "두께 조금"); the cover screen keeps 64dp, its transport has no room under it. */
    static float stripHDp() { return Ui.cover() ? 64f : STRIP_H_DP; }
    /** The most of the system gesture area the phone strip keeps clear of (the handle's own height and a margin). */
    static final float STRIP_GESTURE_MAX_DP = 18f;
    private static float STRIP_IN = Ui.dpf(STRIP_IN_DP);

    /** The compact block's title scale, and half the height of its title + artist (centred on the title row). */
    private static final float SHEET_TITLE_SCALE = 0.8f;
    private static final float SHEET_ROW_HALF = (34 + 26) * SHEET_TITLE_SCALE / 2f;
    /** The compact block's transport: its scale (round backgrounds included), spacing from the right edge. */
    private static final float SHEET_TRANSPORT_SCALE = 0.62f;

    // ---------------------------------------------------------------- the queue sheet (full-bleed)
    /** What rides up with the sheet: the strip's surface, its list and its row (which becomes the sheet's header). */
    private View[] sheetViews() {
        return new View[]{actionPill, sheetBody, fromArt, fromLabel, fromName, fromCount, addBtn, lyricsBtn, queueBtn, outBtn, outName};
    }

    /**
     * Applies {@link #sheetK}: the strip and its list move up into the sheet (translations only: nothing is laid out
     * again while the finger or the spring moves it), the player above it folds into the compact block (each value a
     * blend of where it rests and where it sits in the block), and what has no place there fades out.
     */
    private void applySheetLook(float sk) {
        int W = content.getWidth();
        if (W <= 0) return;
        sheetLook = true;
        float lift = -travel * sk;
        for (View v : sheetViews()) v.setTranslationY(lift);
        // (its grab handle, and the glass sampled under its new place)
        actionPill.invalidate();
        sheetBody.setAlpha(Ui.clamp(sk * 1.6f, 0f, 1f));
        int bv = sk > 0.001f || sheetDragging ? VISIBLE : INVISIBLE;
        if (sheetBody.getVisibility() != bv) sheetBody.setVisibility(bv);
        // the live lyric line rises to the top as a pill (drawn by the line itself, see NowLine)
        nowLine.setPivotX(nowLine.getWidth() / 2f);
        nowLine.setPivotY(nowLine.getHeight());
        nowLine.setTranslationY((cLineTop + Ui.dpf(42) - nowLine.getBottom()) * sk);
        float ls = Ui.lerp(1f, 0.9f, sk);
        nowLine.setScaleX(ls);
        nowLine.setScaleY(ls);
        if (sk > 0f || nowLine.compactDrawn) nowLine.invalidate();
        // prev / play / next: small, at the right of the title row (next nearest the edge)
        View[] tr = {next, play, prev};
        for (int i = 0; i < tr.length; i++) {
            View v = tr[i];
            float cx = W - Ui.dpf(24 + 22 + 44 * i);
            v.setTranslationX((cx - (v.getLeft() + v.getRight()) / 2f) * sk);
            v.setTranslationY((cRowCy - (v.getTop() + v.getBottom()) / 2f) * sk + transportDrop * (1f - sk));
        }
        // (the compact size stays what it was when the buttons grew, user 2026-12-01: about 40dp for play)
        float target = play.getWidth() > 0 ? Ui.dpf(Ui.cover() ? 64 : 68) * SHEET_TRANSPORT_SCALE / play.getWidth() : SHEET_TRANSPORT_SCALE;
        float ts = Ui.lerp(1f, target, sk);
        if (ts != transportScale) {
            transportScale = ts;
            for (View v : tr) { v.animate().cancel(); v.setScaleX(ts); v.setScaleY(ts); }
        }
        // like / more at the transport's ends rise with it while they fade (U1 4.3)
        for (View v : new View[]{star, more, plus, shuffleBtn, repeatBtn}) {
            v.setTranslationX(v == plus ? plusDx * (1f - Ui.clamp(sk, 0f, 1f)) : 0f);
            // (user 12-03 21:37, "셔플, 반복이 이탈함": shuffle and repeat sit on the transport row, which drops with the
            // plateau; their rest place is that drop, not 0)
            float base = v == more ? moreDy : v == plus ? plusDy : (v == shuffleBtn || v == repeatBtn) ? transportDrop : 0f;
            v.setTranslationY(Ui.lerp(base, cRowCy - (v.getTop() + v.getBottom()) / 2f, sk));
        }
        // the progress bar under the row (its waves lower), the times under it
        seek.setTranslationY((cSeekY - (seek.getTop() + seek.lineY())) * sk);
        seek.setFlat(sk);
        float tc = cSeekY + Ui.dpf(14);
        // (the quality badge between the times rises with them: never under the sheet's edge while it fades)
        for (View v : new View[]{elapsed, remain, chip, audioBadge}) v.setTranslationY((tc - (v.getTop() + v.getHeight() / 2f)) * sk);
        // what has no place in the compact block (like and more; the quality badge and the output name fade in
        // applyMode): faded, then INVISIBLE
        float sa = 1f - Ui.clamp(sk * 2f, 0f, 1f);
        for (View v : new View[]{star, more, plus, shuffleBtn, repeatBtn}) sheetFade(v, sa);
        // (in the side panel, "expand" gives way to the lyric pill)
        expandBtn.setAlpha(sa);
        sheetFade(expandBtn, sa);
        // (Raised, volume: the volume bar under the transport has no place in the compact block either)
        if (vol.getVisibility() != GONE && !GlassMenu.isSourceHidden(vol)) vol.setAlpha(chromeK * sa);
        sheetFade(vol, sa);
        oneLookRows(sk);
    }

    /**
     * How far up the queue sheet is (sheetK) when the rising play button's top would reach what sits between the times
     * (the quality badge, U1 3.3), which rises with them (both move in a straight line with sheetK); 80% of that, at most
     * 0.5.
     */
    private float chipGoneBy() {
        View mid = fullBleed ? audioBadge : chip;
        float halfH = (play.getBottom() - play.getTop()) / 2f, playC = (play.getTop() + play.getBottom()) / 2f;
        float chipC = (mid.getTop() + mid.getBottom()) / 2f, chipHalf = (mid.getBottom() - mid.getTop()) / 2f;
        float tc = cSeekY + Ui.dpf(14);
        // play's top minus the name's bottom: a + b * sheetK
        float a = playC - halfH - (chipC + chipHalf);
        float b = (cRowCy - playC) + halfH * (1f - SHEET_TRANSPORT_SCALE) - (tc - chipC);
        float cross = a <= 0f ? 0f : b >= 0f ? 1f : -a / b;
        return Ui.clamp(cross * 0.8f, 0.05f, 0.5f);
    }

    /** The sheet fades {@code v}: INVISIBLE (no taps, TalkBack skips it) once nearly gone; only views it hid come back. */
    private void sheetFade(View v, float a) {
        if (a < 0.02f) {
            if (v.getVisibility() == VISIBLE) { v.setVisibility(INVISIBLE); sheetHidden.add(v); }
        } else if (sheetHidden.remove(v)) {
            v.setVisibility(VISIBLE);
        }
    }

    /** Leaving the full-bleed layout: nothing keeps the sheet's transforms, what it hid comes back. */
    private void clearSheetLook() {
        if (!sheetLook && sheetHidden.isEmpty()) return;
        sheetLook = false;
        for (View v : sheetViews()) v.setTranslationY(0f);
        transportDrop = 0f;
        for (View v : new View[]{prev, play, next}) { v.setTranslationX(0f); v.setTranslationY(0f); }
        if (transportScale != 1f) {
            transportScale = 1f;
            for (View v : new View[]{prev, play, next}) { v.animate().cancel(); v.setScaleX(1f); v.setScaleY(1f); }
        }
        for (View v : new View[]{seek, elapsed, remain, chip, audioBadge, nowLine, star, more, plus, shuffleBtn, repeatBtn}) v.setTranslationY(0f);
        plus.setTranslationX(0f);
        audioBadge.setTranslationX(0f);
        nowLine.setScaleX(1f);
        nowLine.setScaleY(1f);
        seek.setFlat(0f);
        expandBtn.setAlpha(1f);
        if (!GlassMenu.isSourceHidden(vol)) vol.setAlpha(1f);
        for (View v : sheetHidden) v.setVisibility(VISIBLE);
        sheetHidden.clear();
    }

    /** The queue: the sheet's list in the full-bleed layout, the pane's elsewhere. Moved before the layout measures it. */
    private void placeQueue() {
        ViewGroup want = fullBleed ? sheetBody : panel2 == 2 ? pane2Host : panelHost;
        if (queueScroll.getParent() == want) return;
        // (out of the old parent first: a view has one parent)
        ViewGroup old = (ViewGroup) queueScroll.getParent();
        if (old != null) old.removeView(queueScroll);
        want.addView(queueScroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // (in the sheet the list runs on under the gesture bar)
        if (fullBleed) queueScroll.setPadding(0, Ui.dp(4), 0, Ui.navInset + Ui.dp(16));
        else queueScroll.setPadding(0, 0, 0, 0);
        queueScroll.setClipToPadding(!fullBleed);
        queueScroll.setVisibility(fullBleed ? (sheetInfo ? GONE : VISIBLE) : panel == 2 || panel2 == 2 ? VISIBLE : GONE);
        if (panel == 2 || panel2 == 2) post(this::loadQueue);
    }

    /** Sets the sheet to {@code k} with no animation and nothing applied yet (the next layout applies it). */
    private void holdSheet(float k) {
        if (sheetSpring.running) android.view.Choreographer.getInstance().removeFrameCallback(sheetSpring);
        sheetSpring.running = false;
        sheetSpring.value = sheetSpring.target = k;
        sheetSpring.velocity = 0f;
        sheetK = k;
        sheetDragging = false;
    }

    /** The sheet at {@code k} at once (a window change, closing): no animation. */
    private void snapSheet(float k) {
        holdSheet(k);
        applyMode();
        updatePanelVisibility();
    }

    /** Springs the sheet up (1) or down (0), from where it is and how fast it moves (a fling sets the speed first). */
    private void animateSheet(float to) {
        sheetDragging = false;
        if (!isOpen() || content.getWidth() <= 0) { snapSheet(to); sheetSettled(); return; }
        sheetSpring.to(to);
    }

    /** The strip (or its name, thumbnail): up to the song info (U1 4.6), or down onto the page it was raised over. */
    private void toggleSheet() {
        if (!fullBleed) { if (!pickPane(2)) setPanel(panel == 2 ? 0 : 2); return; }
        if (panel == 2) { setPanel(pageUnder); return; }
        // (user 2026-12-01, "곡정보 터치로 올라와지는거 하지 말랬는데": a tap raises what plays now, the queue; only a swipe
        // up out of the strip brings the song info)
        sheetInfo = false;
        setPanel(2);
    }

    /**
     * The phone strip's queue button (U1 4.6): with the sheet down it raises the sheet with the queue; with it up it
     * switches the sheet between the song info and the queue (lit while the queue is shown).
     */
    private void queueButton() {
        if (panel != 2) { sheetInfo = false; setPanel(2); return; }
        sheetInfo = !sheetInfo;
        showSheetContent();
    }

    /** The strip's text: the queue (sheet down, or up with the song info); with the queue up, the sheet goes down. */
    private void queueText() {
        if (!fullBleed) { if (!pickPane(2)) setPanel(panel == 2 ? 0 : 2); return; }
        if (panel == 2 && !sheetInfo) { setPanel(pageUnder); return; }
        queueButton();
    }

    /** The sheet shows what {@link #sheetInfo} says, loaded now (the song info only now that it is shown, U1 5.3). */
    private void showSheetContent() {
        boolean info = fullBleed && sheetInfo;
        songInfo.setVisibility(info ? VISIBLE : GONE);
        if (fullBleed) queueScroll.setVisibility(info ? GONE : VISIBLE);
        if (info) songInfo.bind(Player.track, false); else loadQueue();
        syncActionButtons(getVisibility() == VISIBLE && openP > 0.5f);
    }

    /** The spring came to rest: down, the page under it is the player's again (its wait to hide controls starts now). */
    private void sheetSettled() {
        sheetK = sheetSpring.value;
        if (sheetK <= 0.001f) {
            if (panel == 2) panel = pageUnder;
            updatePanelVisibility();
            syncActionButtons(true);
            applyMode();
        }
    }

    /**
     * Back key (U1 3.6): the sheet goes down if it is up; else a cover turned over to its album turns back; else the
     * lyrics or the queue close (to the cover page, or a wide window's full player) (true); else nothing (false, the
     * player closes).
     */
    boolean backStep() {
        if (wideInfoK > 0.001f) { showWideInfo(false); return true; }
        if (fullBleed && panel == 2) { setPanel(pageUnder); return true; }
        if (flipTo > 0f || flipK > 0f) { flipBack(true); return true; }
        // (the song info pane swiped up from the lyrics or the queue: back goes to that pane)
        if (panel2 != 0) { closePane2(); return true; }
        if (wide && panel == PANEL_INFO && infoFrom != 0 && infoFrom != PANEL_INFO) { setPanel(infoFrom); return true; }
        if (panel != 0) { setPanel(0); return true; }
        return false;
    }

    /** A press on prev / play / next scales it from the scale it has now (small over the queue sheet), and back. */
    private void pressTransport(View v) {
        v.setOnTouchListener((view, e) -> {
            float b = transportScale;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(b * 0.82f).scaleY(b * 0.82f).setDuration(100).setInterpolator(Ui.ONEUI_RECOIL_PRESS).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(b).scaleY(b).setDuration(350).setInterpolator(Ui.ONEUI_RECOIL_RELEASE).start();
                    break;
            }
            return false;
        });
    }

    /**
     * The sheet's list holder. Sized and placed by the controls; when its list changes (the queue loads, a row is added)
     * it lays only itself out, so a new queue never lays out the whole player (nor while the sheet moves).
     */
    private final class SheetBody extends FrameLayout {
        private boolean pending;
        private final Runnable selfLayout = () -> {
            pending = false;
            if (getWidth() <= 0 || !isLayoutRequested()) return;
            measure(MeasureSpec.makeMeasureSpec(getWidth(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(getHeight(), MeasureSpec.EXACTLY));
            layout(getLeft(), getTop(), getRight(), getBottom());
            invalidate();
        };

        SheetBody(Context c) { super(c); }

        @Override public void requestLayout() {
            android.view.ViewParent p = getParent();
            // (not laid out yet, or the controls are being laid out anyway: the usual way)
            if (getWidth() <= 0 || p == null || p.isLayoutRequested()) { super.requestLayout(); return; }
            forceLayout();
            if (!pending) { pending = true; post(selfLayout); }
        }
    }

    // ---------------------------------------------------------------- drawing
    /** Mirror of this screen, so glass menus opened over the player can frost it (like Backdrop). */
    final android.graphics.RenderNode node = new android.graphics.RenderNode("now-playing");
    boolean recorded;
    /** Background + artwork mirror (without controls) so floating glass chips inside the player frost it. */
    private final android.graphics.RenderNode bgNode = new android.graphics.RenderNode("np-bg");
    private boolean bgRecorded;

    @Override public void draw(Canvas canvas) {
        syncPlateauInk();
        long t0 = FrameStats.begin("np");
        int clip = -1;
        if (revealing && livePanelPx > 0) {
            // (the full screen right of the dragged boundary only: the pages stay on screen left of it)
            clip = canvas.save();
            canvas.clipRect(getWidth() - Math.min(getWidth(), livePanelPx), 0, getWidth(), getHeight());
        }
        try { drawRecorded(canvas); } finally { if (clip >= 0) canvas.restoreToCount(clip); FrameStats.end("np", t0); }
    }

    // ================================================================ plateau ink (light theme)
    /**
     * User 2026-12-02 ("지금은 플래토 색 검은 일변도인데 라이트 모드 쫓아가게 못해?"): in the light theme the plateau
     * ({@link #infoCard}) is light frosted glass and the controls on it turn dark. 0: white controls (dark theme, or no
     * plateau behind them: they stand on the player's dark mirror); 1: dark ink on the light plateau. It follows the
     * plateau's own fade, so the controls change colour with it.
     */
    float ink;
    /** The dark ink (One UI's near-black text). */
    static final int INK = 0xFF1C1C1E;
    /** The cover's wash on the plateau, times the other glass's (user 2026-12-02: "좀 세게"; then 15:04 KST "플래토 뒤 컬러
     * 그라데이션 더 세게": 2.2 → 3.4, about 0.68 of the colour on the light plateau). */
    static final float PLATEAU_WASH = 3.4f;
    /** The plateau's ground is the open lyrics' background (user 2026-12-02), not frosted glass over what is behind it. */
    /** The phone card shows the mirror behind it blurred, its top melting into it (user 2026-12-02, "깊이감있는 블러"). */
    static final boolean PLATEAU_MIRROR_BG = true;
    static final float PLATEAU_BLUR_DP = 22f, PLATEAU_FADE_DP = 36f;
    static final boolean PLATEAU_LYRICS_BG = true;
    /**
     * User 2026-12-03 ("플래토가 맨 위에 올라가고 미러위에 블러처리하지 말고 투과는 없애고 삼성뮤직 글로우를 넣어", then
     * "플래토 전체에 삼성뮤직 배경처럼 글로우를 주라고 투명도 있게"): on the phone the plateau no longer shows the mirror
     * blurred; its whole face is a soft glow of the cover's colours (as Samsung Music's player background), a little
     * see-through over the mirror as it is.
     */
    static final boolean PLATEAU_SOLID = true;
    /** How much of the cover's colour tints the plateau's ground under its glow. */
    static final float PLATEAU_SOLID_TINT = 0.12f;
    /** How opaque the plateau's glow is over the mirror (approved mockup: 0.8). */
    static final float PLATEAU_GLOW_ALPHA = 0.8f;

    /** The solid plateau's colour: One UI's card colour for the theme, a little of the cover's colour in it. */
    int plateauSolid() {
        int[] p = currentPalette();
        int r = 0, g = 0, b = 0;
        for (int c : p) { r += (c >> 16) & 0xFF; g += (c >> 8) & 0xFF; b += c & 0xFF; }
        int mean = 0xFF000000 | ((r / p.length) << 16) | ((g / p.length) << 8) | (b / p.length);
        return Ui.mix(Ui.dark ? 0xFF1C1C1E : 0xFFF4F2F6, mean, PLATEAU_SOLID_TINT);
    }
    /** The plateau's light frost in the light theme (the cover's wash comes on top, from Glass). */
    static final int LIGHT_PLATEAU = 0x8CF6F6F8;   // (user 2026-12-02, approved: about half the frost; was 0xB8)

    /** A white control colour ({@code white}, any alpha) mixed towards {@link #INK} as far as {@link #ink}. */
    int ink(int white) { return inkBy(white, ink); }

    /** {@code white} mixed towards {@link #INK} by {@code k}, its alpha kept. */
    static int inkBy(int white, float k) {
        if (k <= 0f) return white;
        return (white & 0xFF000000) | (Ui.mix(white | 0xFF000000, INK, k) & 0xFFFFFF);
    }

    /**
     * User 2026-12-02 ("지금 재생중 바도 라이트모드 적용되게"): the now-playing strip (the phone's strip at the foot, the
     * full window's strip) follows the light theme too: light frost and dark ink. The phone strip turns back into the dark
     * sheet as it is pulled up into the queue (its list is white on dark), so the ink goes as {@link #sheetK} rises.
     */
    float stripInk;

    /** {@code white} as the strip inks it. */
    int stripInk(int white) { return inkBy(white, stripInk); }

    private float stripInkNow() {
        if (Ui.dark) return 0f;
        return fullBleed ? 1f - Ui.clamp(sheetK * 2.5f, 0f, 1f) : 1f;
    }

    private void syncPlateauInk() {
        float sk = Math.round(stripInkNow() * 16f) / 16f;
        if (sk != stripInk) {
            stripInk = sk;
            applyStripInk();
        }
        float k = 0f;
        if (!Ui.dark && infoCard.getVisibility() == VISIBLE) k = Ui.clamp(infoCard.getAlpha(), 0f, 1f);
        k = Math.round(k * 16f) / 16f;
        if (k == ink) return;
        ink = k;
        applyInk();
    }

    private void applyInk() {
        title.setTextColor(ink(0xFFFFFFFF));
        artist.setTextColor(ink(0xB3FFFFFF));
        infoTitle.setTextColor(ink(0xFFFFFFFF));
        infoArtist.setTextColor(ink(0xB3FFFFFF));
        elapsed.setTextColor(ink(0x99FFFFFF));
        remain.setTextColor(ink(0x99FFFFFF));
        // (the dark shadow that keeps white type readable over a light reflection goes as the type turns dark)
        for (TextView tv : new TextView[]{infoTitle, infoArtist, title, artist, elapsed, remain}) {
            tv.setShadowLayer(Ui.dpf(5), 0f, Ui.dpf(1), Ui.alpha(0x8C000000, 0.55f * (1f - ink)));
        }
        for (Icons.IconView v : new Icons.IconView[]{prev, play, next, more}) v.setColor(ink(0xFFFFFFFF));
        star.setColor(Player.liked ? Ui.ACCENT : ink(0xFFFFFFFF));
        plus.setColor(localLiked() ? Ui.ACCENT : ink(0xFFFFFFFF));
        syncActionButtons(false);
        seek.invalidate();
        if (vol != null) vol.invalidate();
        audioBadge.invalidate();
    }

    private void applyStripInk() {
        fromLabel.setTextColor(stripInk(stripNamesOutput() ? 0xCCFFFFFF : 0x99FFFFFF));
        fromName.setTextColor(stripInk(0xFFFFFFFF));
        fromCount.setTextColor(stripInk(0x99FFFFFF));
        outName.setTextColor(stripInk(wide ? 0xB3FFFFFF : 0xE6FFFFFF));
        addBtn.setColor(stripInk(0xE6FFFFFF));
        outBtn.setColor(stripInk(0xE6FFFFFF));
        syncActionButtons(false);
        actionPill.invalidate();
        wideStrip.invalidate();
    }

    private void drawRecorded(Canvas canvas) {
        if (!canvas.isHardwareAccelerated()) { super.draw(canvas); recorded = false; return; }
        node.setPosition(0, 0, getWidth(), getHeight());
        android.graphics.RecordingCanvas rc = node.beginRecording(getWidth(), getHeight());
        try {
            Bitmap snap = slideSnap;
            if (snap != null && !snap.isRecycled() && slideExpand) {
                // (user 2026-12-01, "가사 애니메이션 어디. 확장형으로"): the lyrics page grows out of the live lyric line
                // (a rounded window opening from the line to the whole player) over the cover page, which sinks back a
                // little; closing runs it backwards, the lyrics folding into the line
                float t = slideT, k = slideDir > 0 ? t : 1f - t;
                float W0 = getWidth(), H0 = getHeight();
                // (user 2026-12-02, split, "스플릿뷰 가사 확장 애니메이션 이상한데서 나옴": the player view spans the whole
                // window there; the window grows to the side panel only, everything happens inside it, and the pages
                // beside it (in the copy too) are left alone)
                float P0 = side ? content.getLeft() + content.getTranslationX() : 0f;
                RectF from = expandFrom;
                expandCur.set(Ui.lerp(from.left, P0, k), Ui.lerp(from.top, 0f, k), Ui.lerp(from.right, W0, k), Ui.lerp(from.bottom, H0, k));
                int sp = rc.save();
                if (P0 > 0f) rc.clipRect(P0, 0f, W0, H0);
                float pivotX = (P0 + W0) / 2f;
                // (the lyrics expand spec: the corners square off over the first three quarters, the dim comes in over
                // the first 60%)
                float rad = Ui.lerp(Ui.dpf(20), 0f, Ui.clamp(k / 0.75f, 0f, 1f));
                float dim = Ui.clamp(k / 0.6f, 0f, 1f);
                float under = 1f - 0.06f * k;
                if (slideDir > 0) {
                    // the cover page (the copy) under, the lyrics page in the growing window
                    int s0 = rc.save();
                    rc.scale(under, under, pivotX, expandFrom.centerY());
                    rc.drawBitmap(snap, 0f, 0f, null);
                    rc.restoreToCount(s0);
                    rc.drawColor(((int) (0x66 * dim) << 24));
                    expandPath.reset();
                    expandPath.addRoundRect(expandCur, rad, rad, android.graphics.Path.Direction.CW);
                    int s1 = rc.save();
                    rc.clipPath(expandPath);
                    super.draw(rc);
                    rc.restoreToCount(s1);
                } else {
                    // the cover page (live) under, the lyrics (the copy) folding into the line and fading at the end
                    int s0 = rc.save();
                    rc.scale(under, under, pivotX, expandFrom.centerY());
                    super.draw(rc);
                    rc.restoreToCount(s0);
                    rc.drawColor(((int) (0x66 * dim) << 24));
                    expandPath.reset();
                    expandPath.addRoundRect(expandCur, rad, rad, android.graphics.Path.Direction.CW);
                    // (user 2026-12-02, a recording on 0.9.218: the copy stayed whole until the end, so the shrinking
                    // window showed the lines cut off over the card and a tinted box around the preview line; it fades
                    // out over the first half now, the sung line going back on its own)
                    int s1 = rc.saveLayerAlpha(null, (int) (255 * Ui.clamp((k - 0.5f) / 0.5f, 0f, 1f)));
                    rc.clipPath(expandPath);
                    rc.drawBitmap(snap, 0f, 0f, null);
                    rc.restoreToCount(s1);
                }
                rc.restoreToCount(sp);
            } else if (snap != null && !snap.isRecycled()) {
                // a page slide: the new page comes in from one side while the old one (a copy) goes out the other
                float x = slideDir * (1f - slideT) * getWidth();
                int sc = rc.save();
                rc.translate(x, 0f);
                super.draw(rc);
                rc.restoreToCount(sc);
                rc.drawBitmap(snap, x - slideDir * getWidth(), 0f, null);
            } else {
                super.draw(rc);
            }
            drawSharedLine(rc);
        } finally { node.endRecording(); }
        recorded = true;
        canvas.drawRenderNode(node);
    }

    /** The player is moving between places (opening, closing, dragged, changing stage or window size). */
    private boolean inMotion() {
        // (and while the split's boundary is dragged: the background is made once it rests, not on every frame)
        return openP < 0.999f || stageT < 1f || dragY != 0 || livePanelPx > 0 || (openAnim != null && openAnim.isRunning());
    }

    /** What the plateau last drew behind itself was laid over (see dispatchDraw). */
    private final RectF plateauBehindRect = new RectF();
    private Bitmap plateauBehindArt;
    private float plateauBehindRefl = -1f;

    @Override protected void dispatchDraw(Canvas c) {
        int W = getWidth(), H = getHeight();
        if (W == 0) return;
        syncWideHandle();
        float p = openP;
        // where it sits when open: the side panel's place, the whole window, or on its way between the two
        base.set(Ui.lerp(W - sidePanelW(W), 0f, fullK), 0, W, H);
        float fw = content.getWidth() > 0 ? content.getWidth() : W;
        // dragged rect
        float dragK = Ui.clamp(dragY / H, 0f, 1f);
        float s = 1f - 0.12f * dragK;
        full.set(base.centerX() - base.width() * s / 2f, base.top + dragY, base.centerX() + base.width() * s / 2f, base.top + dragY + base.height() * s);
        boolean rise = sheetRise();
        if (rise) {
            // (user 12-03 19:15, Cider's split as the example: the panel rises whole out of the bottom, laid out as it
            // will be, and nothing in it grows or fades on the way)
            float dy = (1f - p) * riseSpan();
            rect.set(full.left, full.top + dy, full.right, full.bottom + dy);
        } else rect.set(Ui.lerp(miniR.left, full.left, p), Ui.lerp(miniR.top, full.top, p),
                Ui.lerp(miniR.right, full.right, p), Ui.lerp(miniR.bottom, full.bottom, p));
        // (user 2026-12-03 00:54 KST, "하단 재생바 축소(가운데로 쏙 들어감) 상태에서 열면 플래토 좌우 블러 이상해": the plateau
        // draws what lies behind it, laid over the player's rect; it was last drawn while the player rose out of the
        // narrow bar, so it kept the bar's width with bands at its sides; it is drawn again whenever what lies behind
        // it moves)
        // (not every frame while the player moves: the plateau's blurred backdrop is costly; it is drawn again as soon
        // as the player rests, user 2026-12-03 "버벅이고")
        if (!inMotion() && (!rect.equals(plateauBehindRect) || plateauBehindArt != artBmp || plateauBehindRefl != reflA)) {
            plateauBehindRect.set(rect); plateauBehindArt = artBmp; plateauBehindRefl = reflA;
            if (infoCard != null) infoCard.invalidate();
        }
        float endRadius = Ui.clamp(dragY / Ui.dpf(40), 0f, 1f) * Ui.dpf(38);
        float radius = Ui.lerp(miniR.height() / 2f, Math.max(endRadius, Ui.dpf(38) * (1f - p) * 1.4f), Ui.clamp(p * 1.2f, 0f, 1f));
        if (p >= 0.999f) radius = endRadius;
        if (rise) radius = Ui.lerp(Ui.dpf(28), endRadius, p * p);
        // (user 2026-12-01: not from the side either. The music bar now sits where the panel opens, the right half, so the
        // panel rises straight up out of it, as wide as it, into the panel's place)

        // artwork target in full-screen coordinates, then mapped into the (possibly dragged) container
        float sc = base.width() > 0 ? rect.width() / base.width() : 1f;
        float offX = base.centerX() - fw / 2f - base.left;
        tmp.set(Ui.lerp(artBig.left, artSmall.left, mode), Ui.lerp(artBig.top, artSmall.top, mode),
                Ui.lerp(artBig.right, artSmall.right, mode), Ui.lerp(artBig.bottom, artSmall.bottom, mode));
        float ps = Ui.lerp(artScale.value, 1f, mode);
        if (wide) ps = Ui.lerp(ps, 1f, landStage ? 1f : Math.max(sideK, inlineK));   // full-bleed beside lyrics / queue: no "paused" shrink
        // (user 2026-12-02, "앨범아트 롱프레스로 넘어갈때 넘어가기 전에 살짝 들리는 애니메이션": held, the cover rises a little
        // towards the finger before it turns over)
        ps *= 1f + LIFT_GROW * liftK;
        float cx = tmp.centerX(), cy = tmp.centerY(), hw = tmp.width() / 2f * ps, hh = tmp.height() / 2f * ps;
        tmp.set(cx - hw, cy - hh, cx + hw, cy + hh);
        RectF mapped = new RectF(rect.left + (tmp.left + offX) * sc, rect.top + tmp.top * sc, rect.left + (tmp.right + offX) * sc, rect.top + tmp.bottom * sc);
        // the region that turns over to the album, in the same coordinates
        if (fullBleed) flipRoot.set(rect.left + (flipRect.left + offX) * sc, rect.top + flipRect.top * sc, rect.left + (flipRect.right + offX) * sc, rect.top + flipRect.bottom * sc);
        // stage 3's left half, in the same coordinates (what drawArt fills around the cover)
        if (wide) colRect.set(rect.left + offX * sc, rect.top, rect.left + (stageHalf + offX) * sc, rect.top + stageH * sc);
        float ap = rise ? 1f : Ui.clamp(p * 1.08f, 0f, 1f);
        art.set(Ui.lerp(miniArt.left, mapped.left, ap), Ui.lerp(miniArt.top, mapped.top, ap),
                Ui.lerp(miniArt.right, mapped.right, ap), Ui.lerp(miniArt.bottom, mapped.bottom, ap));
        // (the full window scrolled up for the song info: the cover goes up with the controls)
        if (wideInfoK > 0f) art.offset(0f, -wideInfoK * H);
        // (dragged out: from the side panel's place to the full screen's with the boundary, see glideCapture)
        if (revealing && glideArtOn) art.set(Ui.lerp(glideArtFrom.left, art.left, glideK), Ui.lerp(glideArtFrom.top, art.top, glideK),
                Ui.lerp(glideArtFrom.right, art.right, glideK), Ui.lerp(glideArtFrom.bottom, art.bottom, glideK));
        // side panel ↔ whole window: the cover flies from where it was to its slot in the new layout
        if (stageT < 1f) art.set(Ui.lerp(stageFromArt.left, art.left, stageT), Ui.lerp(stageFromArt.top, art.top, stageT),
                Ui.lerp(stageFromArt.right, art.right, stageT), Ui.lerp(stageFromArt.bottom, art.bottom, stageT));
        // (foldable directive: the window's size changed since the last frame: glide from there)
        // (user 12-03 12:25, a recording turning the phone, "회전 애니메이션": a turn of the device is animated by the
        // system already; the cover gliding from its old place scaled into the turned window, with the card faded out,
        // showed as a stretched strip and an empty half for several frames; a turn lays out at once, the folds keep
        // the glide)
        boolean turned = lastW > 0 && (W > H) != (lastW > lastH) && Math.abs(W - lastH) <= Ui.dp(64) && Math.abs(H - lastW) <= Ui.dp(64);
        if (turned) { lastW = W; lastH = H; morphPending = false; }
        if (lastW > 0 && (W != lastW || H != lastH) && lastArt.width() > 1f) {
            float sx = (float) W / lastW, sy = (float) H / lastH;
            morphFrom.set(lastArt.left * sx, lastArt.top * sy, lastArt.right * sx, lastArt.bottom * sy);
            morphPending = true;
        }
        if (morphPending) {
            morphPending = false;
            morphLayout(morphFrom);
            if (stageT < 1f) art.set(Ui.lerp(stageFromArt.left, art.left, stageT), Ui.lerp(stageFromArt.top, art.top, stageT),
                    Ui.lerp(stageFromArt.right, art.right, stageT), Ui.lerp(stageFromArt.bottom, art.bottom, stageT));
        }
        lastArt.set(art);
        lastW = W;
        lastH = H;
        float artRadius = Ui.lerp(miniArtR, Ui.dpf(mode > 0.5f ? 8 : (!wide ? 30 : 12)), ap);
        if (wide) artRadius *= landStage ? 0f : 1f - sideK;
        // (v4: a square cover with crisp edges between its mirrors)
        if (wideCover()) artRadius = 0f;
        // full-bleed phone cover: square corners at the edges (also when paused); rounded only as the panel thumbnail
        if (fullBleed) artRadius = Ui.lerp(miniArtR, Ui.lerp(0f, Ui.dpf(8), mode), ap);

        // soft shadow of the whole card while it is morphing
        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
        int save = c.save();
        c.clipPath(clip);
        float bgMix = Ui.clamp((lookP() - 0.12f) / 0.5f, 0f, 1f);
        if (bgMix < 1f) {
            glass.shapes(rect, radius, null, 0, null, 0);
            // starts as exactly the music bar's glass and thickens as it grows, instead of switching material
            float gk = Ui.clamp(p / 0.4f, 0f, 1f);
            gk = gk * gk * (3f - 2f * gk);
            glass.tint = Ui.mix(Ui.barTint(), Ui.dark ? 0xA61C1C1E : 0xB8FFFFFF, gk);
            glass.blurDp = Ui.lerp(Ui.barBlur(), 16f, gk);
            glass.padDp = Ui.lerp(17f, 10f, gk);
            glass.alpha = 1f;
            long tg = FrameStats.begin("np.glass");
            glass.draw(c, this, main.backdrop);
            FrameStats.end("np.glass", tg);
        }
        long tb = FrameStats.begin("np.bg");
        if (bgMix > 0f && c.isHardwareAccelerated()) {
            bgNode.setPosition(0, 0, W, H);
            android.graphics.RecordingCanvas brc = bgNode.beginRecording(W, H);
            try {
                int bsave = brc.save();
                brc.clipPath(clip);
                drawBackground(brc, bgMix);
                long ta = FrameStats.begin("np.bg.art");
                if (!artOnTop()) drawArt(brc, artRadius);
                FrameStats.end("np.bg.art", ta);
                drawSheetWash(brc, bgMix);
                brc.restoreToCount(bsave);
            } finally {
                bgNode.endRecording();
            }
            bgRecorded = true;
            c.drawRenderNode(bgNode);
        } else {
            bgRecorded = false;
            if (bgMix > 0f) drawBackground(c, bgMix);
            // artwork
            if (!artOnTop()) drawArt(c, artRadius);
            drawSheetWash(c, bgMix);
        }
        FrameStats.end("np.bg", tb);
        c.restoreToCount(save);
        super.dispatchDraw(c);
        drawGlideHeadArt(c);
        if (artOnTop()) {
            // (user 2026-12-01, "꼬였다": the cover on its way into the card's thumbnail is drawn over the card, not under
            // its frosted glass, where it was a blurred blob)
            int s2 = c.save();
            c.clipPath(clip);
            drawArt(c, artRadius);
            c.restoreToCount(s2);
        }
        if (!rise) drawBarTextFading(c, p);
        // morphing: every frame; fully open: gentle ~15 fps drift
        if (p > 0 && p < 1 || dragY > 0) postInvalidateOnAnimation();
        else if (bgMix > 0 && animatesBackground()) postInvalidateDelayed(66);
    }

    /**
     * The split's opening as approved in the foldable demo (user 2026-12-01, "완벽해": morph with part of the fade): the
     * music bar grows into the panel and its cover flies to its place, while the bar's title and artist stay where they
     * were and fade out over the first part of the way; the panel's own text and controls then fade in at their places.
     */
    private final TextPaint barTitleP = new TextPaint(Paint.ANTI_ALIAS_FLAG), barSubP = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private void drawBarTextFading(Canvas c, float p) {
        if (openTarget < 1f || p <= 0f || p >= BAR_TEXT_GONE || miniR.width() < 1f) return;
        Player.Track t = Player.track;
        if (t == null) return;
        float a = 1f - smoothstep(0f, BAR_TEXT_GONE, p);
        if (a <= 0.01f) return;
        boolean tablet = dock.tablet;
        barTitleP.setTypeface(Ui.semibold);
        barTitleP.setTextSize(Ui.sp(tablet ? 14.5f : 14f));
        barSubP.setTypeface(Ui.regular);
        barSubP.setTextSize(Ui.sp(tablet ? 12.5f : 12f));
        barTitleP.setColor(Ui.alpha(0xFFFFFFFF, a));
        barSubP.setColor(Ui.alpha(0xB3FFFFFF, a));
        float tx = miniArt.right + Ui.dpf(10);
        float avail = miniR.right - Ui.dpf(96) - tx;
        if (avail < Ui.dpf(20)) return;
        CharSequence ti = TextUtils.ellipsize(t.name, barTitleP, avail, TextUtils.TruncateAt.END);
        CharSequence ar = TextUtils.ellipsize(t.artist == null ? "" : t.artist, barSubP, avail, TextUtils.TruncateAt.END);
        c.drawText(ti, 0, ti.length(), tx, miniR.centerY() - Ui.dpf(tablet ? 3f : 2.5f), barTitleP);
        c.drawText(ar, 0, ar.length(), tx, miniR.centerY() + Ui.dpf(13.5f), barSubP);
    }

    /** Share of the opening by which the bar's text has faded out (the demo's FADE_SWAP). */
    static final float BAR_TEXT_GONE = 0.35f;

    static float smoothstep(float from, float to, float x) {
        float t = Ui.clamp((x - from) / (to - from), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private final Paint sheetWashPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint sheetVeilPaint = new Paint();
    private final Matrix sheetWashM = new Matrix();

    /**
     * Over the queue sheet the cover (and its reflection, or the page under it) goes deeply blurred behind the compact
     * player: the pre-blurred cover ({@link #soft}, built once per song) over the whole player at 85% of the sheet's
     * rise, with a light veil for the white text. Two bitmap draws a frame, no blur work.
     */
    private void drawSheetWash(Canvas c, float bgMix) {
        float k = fullBleed ? Ui.clamp(sheetK, 0f, 1f) : 0f;
        if (k <= 0.001f || bgMix <= 0.01f) return;
        Bitmap b = soft();
        float w = rect.width(), h = rect.height();
        if (b != null && w > 0 && h > 0) {
            float sc = Math.max(w / b.getWidth(), h / b.getHeight());
            sheetWashM.setScale(sc, sc);
            sheetWashM.postTranslate(rect.centerX() - b.getWidth() * sc / 2f, rect.centerY() - b.getHeight() * sc / 2f);
            sheetWashPaint.setAlpha(Math.round(255 * 0.85f * k * bgMix));
            c.drawBitmap(b, sheetWashM, sheetWashPaint);
        }
        sheetVeilPaint.setColor(Ui.alpha(0xFF000000, 0.28f * k * bgMix));
        c.drawRect(rect, sheetVeilPaint);
    }

    private final Paint artBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix artBgM = new Matrix();
    private Bitmap softArt;
    private Bitmap softFor;
    private RadialGradient vignette;
    private float vignetteW, vignetteH;

    /** Pre-blurred cover, built once per song: 96px wide, a smooth blur (radius 8) with dithering ({@link Blur}). */
    private Bitmap soft() {
        if (artBmp == null) return null;
        if (softFor == artBmp && softArt != null) return softArt;
        softArt = Blur.soft(artBmp, 96, 8);
        softFor = artBmp;
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
        cm.setSaturation(1.45f);
        float k = 1.12f, b = -0.06f * 255f;
        cm.postConcat(new android.graphics.ColorMatrix(new float[]{k, 0, 0, 0, b, 0, k, 0, 0, b, 0, 0, k, 0, b, 0, 0, 0, 1, 0}));
        artBgPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
        return softArt;
    }

    /**
     * Living artwork background: the cover, heavily zoomed and slowly rotating about an off-centre
     * pivot, made more vivid and vignetted. Only a matrix changes per frame.
     */
    private boolean drawArtBackground(Canvas c, float alpha) {
        Bitmap src = soft();
        if (src == null) return false;
        float w = rect.width(), h = rect.height();
        if (w <= 0 || h <= 0) return false;
        double time = bgClockMs() / 1000.0;
        int sc = c.saveLayerAlpha(rect.left, rect.top, rect.right, rect.bottom, (int) (255 * alpha));
        c.clipRect(rect);
        float cover = Math.max(w, h) / src.getWidth() * 1.9f;
        artBgM.reset();
        artBgM.postTranslate(-src.getWidth() / 2f, -src.getHeight() / 2f);
        artBgM.postScale(cover, cover);
        artBgM.postRotate((float) Math.toDegrees(time * 0.11));
        // off-centre pivot so the colours sweep across the screen rather than spin in place
        artBgM.postTranslate(rect.left + w * 0.42f + (float) Math.cos(time * 0.07) * w * 0.08f,
                rect.top + h * 0.4f + (float) Math.sin(time * 0.05) * h * 0.06f);
        c.drawColor(pal[0]);
        c.drawBitmap(src, artBgM, artBgPaint);
        drawPrismLight(c, time);
        if (vignette == null || vignetteW != w || vignetteH != h) {
            vignetteW = w; vignetteH = h;
            vignette = new RadialGradient(w / 2f, h / 2f, (float) Math.hypot(w, h) * 0.55f, new int[]{0x00000000, 0x00000000, 0x66000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        }
        c.save();
        c.translate(rect.left, rect.top);
        bgPaint.setColor(0xFF000000);
        bgPaint.setShader(vignette);
        c.drawRect(0, 0, w, h, bgPaint);
        c.restore();
        bgPaint.setShader(null);
        bgPaint.setColor(lightArt ? 0x40000000 : 0x1F000000);
        c.drawRect(rect, bgPaint);
        c.restoreToCount(sc);
        return true;
    }
    private void drawBackground(Canvas c, float alpha) {
        // (self test 0.9.53 on the Fold6: np.bg up to 72 ms; the parts are timed apart so the next report names the slow one)
        if (stageAtRest() || (wide && landStage)) {
            long t = FrameStats.begin("np.bg.stage");
            try { drawStage(c, alpha); } finally { FrameStats.end("np.bg.stage", t); }
            return;
        }
        long t = FrameStats.begin("np.bg.moving");
        try { drawMovingBackground(c, alpha); } finally { FrameStats.end("np.bg.moving", t); }
        // stage 2 → 3: the stage colour comes in over the moving background as the cover slides to the left
        if (wide && sideK > 0.001f) {
            long t2 = FrameStats.begin("np.bg.stage");
            try { drawStage(c, alpha * sideK); } finally { FrameStats.end("np.bg.stage", t2); }
        }
    }

    private final Paint stagePaintA = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader seamVeil;
    private float seamVeilX = -1f, seamVeilW = -1f;
    private int seamVeilC, seamVeilC2;
    private float seamVeilH;

    /** Where the cover's melt into the right column ends (on its side the mirrored edge past the cover, else the half). */
    private float seamEndX() {
        if (outBleed()) return art.right + landBleedW();
        return Math.max(art.right, colRect.right);
    }

    /** How wide the cover's melt is ({@link #seamEndX} minus where it starts). */
    private float seamFadeW() {
        if (outBleed()) return landBleedW();
        float bleed = wide ? Ui.clamp(sideK, 0f, 1f) : 0f;
        return Math.max(art.width(), colRect.width()) * 0.12f * bleed;
    }

    /** The cover's colour (its edge's, {@link #stageColorNow}) at a luminance near 0.012: a dark tint for the veil. */
    private int veilTint() {
        int sc = stageColorNow();
        if (sc == veilFor) return veilCol;
        veilFor = sc;
        veilCol = veilOf(sc);
        return veilCol;
    }
    private int veilFor = 1, veilCol = 0xFF000000;
    /** A colour as the veil: its hue, saturated where it has any, at {@link #VEIL_V}. */
    static int veilOf(int col) {
        float[] h = new float[3];
        android.graphics.Color.colorToHSV(col, h);
        h[1] = h[1] < 0.08f ? h[1] : Math.max(h[1], 0.55f);
        h[2] = VEIL_V;
        return android.graphics.Color.HSVToColor(h);
    }
    /**
     * The veil's second colour, toward the bottom (user 2026-12-02, "가사 배경 너무 어두워. 앨범색/보조색 블러 어디?"):
     * the cover's most vivid palette colour, so a cover whose edge is grey still tints the lyrics' side with its own colour.
     */
    private int veilTint2() {
        int best = stageColorNow();
        float bestK = -1f;
        float[] h = new float[3];
        for (int c : currentPalette()) {
            android.graphics.Color.colorToHSV(c, h);
            float k = h[1] * (0.35f + h[2]);
            if (k > bestK) { bestK = k; best = c; }
        }
        if (best == veil2For) return veil2Col;
        veil2For = best;
        veil2Col = veilOf(best);
        return veil2Col;
    }
    private int veil2For = 1, veil2Col = 0xFF000000;
    /**
     * The veil's value (HSV): the cover's colour made this dark. 0.18 (was 0.13, user 2026-12-02 "가사 배경 너무
     * 어두워"): a grey at this value is luminance 0.027, still under the 0.032 the next lines (white at 36%) need for 3:1.
     */
    static final float VEIL_V = 0.18f;
    /** The lyrics' veil in the cover's colour (flat) instead of black over the album-art blur (user 2026-12-02: black). */
    static final boolean LYRICS_VEIL_TINT = false;
    /**
     * The brightest the background behind the lyrics may be, luminance (user 2026-12-02, "너무 짙잖아, 좀 조절해 적어도
     * 보라색은 보여야지": was 0.016, which left a vivid cover nearly black). With the next lines brighter (white at 60%,
     * {@link Backdrops#DIM_LINE_ALPHA}) and a soft shadow under every line, 0.11 still gives the current line 4.5:1 and
     * the next lines 3:1.
     */
    static final double LYRICS_BG_MAX_L = 0.11;
    /** Share of the lyrics' veil kept over the wide player's right column while it shows the card only. */
    static final float PREVIEW_VEIL = 0.35f;
    /** The darkening veil over the wide window's lyrics / queue side, as a share of the one worked out for the lines (0: none, as on the phone). */
    static final float SIDE_LYRICS_VEIL = 0f;

    private void drawStage(Canvas c, float alpha) {
        if (IMMERSIVE && artBmp != null) {
            // (user 2026-12-01, "노래 가사 배경 버그": behind lyrics / the queue the cover blurred, as Cider does, darker
            // for the white lines, instead of a flat colour wash)
            drawImmersiveBack(c, alpha);
            float sa = stageScrim() * Ui.clamp(alpha, 0f, 1f);
            // (user brief 2026-12-02, Samsung Music-style background: "가로 화면에서 오른쪽 영역까지 색상이 자연스럽게
            // 이어진다": with no lyrics or queue in the right column (the card alone, on its own glass) the veil kept for
            // the lines is lighter there, so the glows reach across it; it comes back in full as the lyrics / queue open)
            // (a panel open: full veil at once; closing: down with the panel's fade)
            if (wide) sa *= Ui.lerp(PREVIEW_VEIL, 1f, panel != 0 ? 1f
                    : panelHost.getVisibility() == VISIBLE ? Ui.clamp(panelHost.getAlpha(), 0f, 1f) : 0f);
            // (user 2026-12-02, the Fold's split with the lyrics on a dark grey: "가사 배경 걍 커버랑 동일하면 안됨?": the
            // lyrics' side is the same blurred cover as the cover's side and the phone's lyrics page, no darkening veil;
            // the lines keep their shadows)
            if (wide) sa *= SIDE_LYRICS_VEIL;
            if (wide) {
                // (user 2026-12-01, "중간 블러 고칠거지?": the darkening for the lines comes in across the seam, from none
                // where the cover's edge melts out to the full veil a little past it, so the cover blends into the
                // blurred background instead of ending in a dark smear)
                // (user 2026-12-01, "뮤직 가사 등등 블러에 안가려지지?": the veil is whole by the end of the cover's melt,
                // the same span the cover fades out over, so no light unveiled band runs on past the seam into the right
                // column)
                float x0 = seamEndX() - seamFadeW();
                float ramp = Math.max(1f, seamFadeW());
                // (user 2026-12-01, "가사 펼침: 배경 색이 없으니까 이상함": the veil is the cover's own colour made very dark,
                // not black, so the lyrics' side keeps the cover's tint at the same darkness for the lines)
                // (user 2026-12-02, "앨범색/보조색 블러 어디?": from the cover's colour at the top to its most vivid one
                // toward the bottom)
                // (user 2026-12-02, the Fold with the lyrics open, a flat dark teal behind them: "가사 배경 컬러. 이거 아까 따온
                // 앨범아트 블러 사용할것": a tinted veil dark enough for the lines covered the blurred cover and its glows
                // almost whole (97% on a light cover); a black one darkens them by the same factor everywhere, so the
                // blur's own colours and light show through it at the same contrast for the lines)
                int col = Ui.alpha(LYRICS_VEIL_TINT ? veilTint() : 0xFF000000, sa), col2 = Ui.alpha(LYRICS_VEIL_TINT ? veilTint2() : 0xFF000000, sa);
                if (seamVeil == null || seamVeilX != x0 || seamVeilW != ramp || seamVeilC != col || seamVeilC2 != col2
                        || seamVeilH != rect.height()) {
                    seamVeilX = x0; seamVeilW = ramp; seamVeilC = col; seamVeilC2 = col2; seamVeilH = rect.height();
                    Shader down = new LinearGradient(0, rect.top, 0, rect.bottom, new int[]{col, col, col2},
                            new float[]{0f, 0.25f, 1f}, Shader.TileMode.CLAMP);
                    Shader across = new LinearGradient(x0, 0, x0 + ramp, 0, new int[]{0x00000000, 0xFF000000},
                            null, Shader.TileMode.CLAMP);
                    seamVeil = new android.graphics.ComposeShader(down, across, PorterDuff.Mode.DST_IN);
                }
                stagePaint.setShader(seamVeil);
                stagePaint.setColor(0xFF000000);
                c.drawRect(rect, stagePaint);
                stagePaint.setShader(null);
            } else {
                stagePaint.setColor(Ui.alpha(0xFF000000, sa));
                c.drawRect(rect, stagePaint);
            }
            stageColorNow();   // (kept current: the colour the cover's edge gives, for what still reads it)
            return;
        }
        if (wide) {
            // (U1 8.2 A: the cover's colours on the diagonal with a glow from the cover's side)
            // (frame report 7: no offscreen layer the size of the player when nothing fades)
            int sc = alpha >= 0.999f ? c.save()
                    : c.saveLayerAlpha(rect.left, rect.top, rect.right, rect.bottom, (int) (255 * Ui.clamp(alpha, 0f, 1f)));
            Backdrops.stage(c, stagePaintA, rect, rect.left + rect.width() * stageShare, currentPalette(), stageColorNow());
            c.restoreToCount(sc);
            return;
        }
        stagePaint.setColor(stageColorNow());
        stagePaint.setAlpha((int) (255 * Ui.clamp(alpha, 0f, 1f)));
        c.drawRect(rect, stagePaint);
    }

    private void drawMovingBackground(Canvas c, float alpha) {
        // (user 2026-12-01, "블러 어디감": the full window and the side panel have the cover blurred over the whole
        // player too, the same layer as the phone's, changing with the cover)
        // (user 2026-12-01, "맨 바깥 단색 아니고 블러 단색으로": past the side mirrors the blurred cover, not the flat
        // two-colour gradient)
        if (IMMERSIVE && artBmp != null && wideCover()) { drawImmersiveBack(c, alpha); return; }
        if (IMMERSIVE && artBmp != null) { drawImmersiveBack(c, alpha); return; }
        if (drawArtBackground(c, alpha)) return;
        long t = bgClockMs();
        int[] p = currentPalette();
        float W = rect.width(), H = rect.height();
        int sc = c.saveLayerAlpha(rect.left, rect.top, rect.right, rect.bottom, (int) (255 * alpha));
        bgPaint.setColor(0xFF000000); // paint alpha multiplies into shaders: reset after last frame's overlay
        bgPaint.setDither(true);   // (U1 8.1: no colour steps in the wide gradients)
        bgPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, p[0], p[3], Shader.TileMode.CLAMP));
        c.drawRect(rect, bgPaint);
        double time = t / 1000.0;
        float[][] blob = {{0.15f, 0.12f, 0.31f, 0f}, {0.85f, 0.3f, 0.23f, 1.7f}, {0.2f, 0.75f, 0.19f, 3.1f}, {0.8f, 0.88f, 0.27f, 4.4f}};
        for (int i = 0; i < 4; i++) {
            float bx = rect.left + W * (blob[i][0] + 0.18f * (float) Math.cos(time * blob[i][2] + blob[i][3]));
            float by = rect.top + H * (blob[i][1] + 0.12f * (float) Math.sin(time * blob[i][2] * 0.8 + blob[i][3]));
            float r = Math.max(W, H) * 0.62f;
            int col = p[(i + 1) % 4];
            bgPaint.setShader(new RadialGradient(bx, by, r, new int[]{Ui.alpha(col, 0.95f), Ui.alpha(col, 0.45f), Ui.alpha(col, 0f)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(rect, bgPaint);
        }
        bgPaint.setShader(null);
        drawPrismLight(c, time);
        bgPaint.setColor(lightArt ? 0x4D000000 : 0x29000000);
        c.drawRect(rect, bgPaint);
        c.restoreToCount(sc);
    }

    /** How strongly the blurred cover page shows behind the phone's lyrics (over the album background). */
    static final float POURED_A = 0.9f;
    /** The poured cover page's copy: this many px across, blurred POURED_BLUR_DIV of its width. */
    static final int POURED_W = 96;
    static final float POURED_BLUR_DIV = 22f;
    private Bitmap pouredBmp, pouredFor;
    private int pouredKey;
    private final Paint pouredPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF pouredDst = new RectF();

    /**
     * The phone's cover page (the cover at its full-bleed place and its mirror under it) as a small blurred copy, drawn
     * over the whole player at {@code k}: made once per cover and layout, so a frame only scales one small bitmap.
     */
    private void drawPouredCover(Canvas c, float k) {
        Bitmap src = artBmp;
        if (k <= 0.01f || src == null || src.isRecycled() || artBig.width() < 2f || rect.width() < 2f || rect.height() < 2f) return;
        int key = java.util.Arrays.hashCode(new int[]{System.identityHashCode(src), Math.round(artBig.left), Math.round(artBig.top),
                Math.round(artBig.width()), Math.round(artBig.height()), Math.round(rect.width()), Math.round(rect.height())});
        if (pouredBmp == null || pouredFor != src || pouredKey != key) {
            float sc = POURED_W / rect.width();
            int pw = POURED_W, ph = Math.max(2, Math.round(rect.height() * sc));
            Bitmap b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(b);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            RectF d = new RectF((artBig.left - rect.left) * sc, (artBig.top - rect.top) * sc, (artBig.right - rect.left) * sc, (artBig.bottom - rect.top) * sc);
            bc.drawBitmap(src, null, d, p);
            // the mirror under it, flipped, as long as the cover, fading out
            bc.save();
            bc.scale(1f, -1f, 0f, d.bottom);
            bc.drawBitmap(src, null, d, p);
            bc.restore();
            Paint fade = new Paint();
            fade.setShader(new LinearGradient(0, d.bottom, 0, d.bottom + d.height(), 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
            fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            bc.drawRect(0, d.bottom, pw, ph, fade);
            int[] px = new int[pw * ph];
            b.getPixels(px, 0, pw, 0, 0, pw, ph);
            Blur.box3(px, pw, ph, Math.max(1, Math.round(pw / POURED_BLUR_DIV)));
            Blur.dither(px, pw);
            b.setPixels(px, 0, pw, 0, 0, pw, ph);
            if (pouredBmp != null && pouredBmp != b) pouredBmp.recycle();
            pouredBmp = b; pouredFor = src; pouredKey = key;
        }
        pouredDst.set(rect);
        pouredPaint.setAlpha(Math.round(255f * Ui.clamp(k * POURED_A, 0f, 1f)));
        c.drawBitmap(pouredBmp, null, pouredDst, pouredPaint);
    }

    private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Opaque → clear along a smoothstep (flat at both ends), for the stage 3 cover's right-edge fade. */
    private static final int[] SMOOTH_FADE_COLS = new int[9];
    private static final float[] SMOOTH_FADE_POS = new float[9];
    static {
        for (int i = 0; i < 9; i++) {
            float t = i / 8f;
            SMOOTH_FADE_POS[i] = t;
            SMOOTH_FADE_COLS[i] = Ui.alpha(0xFF000000, 1f - t * t * (3f - 2f * t));
        }
    }
    private LinearGradient edgeFade;
    private float edgeFadeR = -1, edgeFadeW = -1;

    // ---- stage 3: the background behind the right half is one colour from the cover's right edge ----
    /** Stage 3 background (opaque), and the previous song's, cross-faded with the cover ({@link #swap}). */
    int stageColor = 0xFF202024;
    private int prevStageColor = 0xFF202024;
    private Bitmap stageFor;
    private final Paint stagePaint = new Paint();

    /**
     * The colour of the cover's right edge (the rightmost 12% of a 32px copy of its centre crop for a slot of
     * {@code slotAspect} = width / height), darkened in 4% lightness steps until white text on it has 4.5:1 contrast.
     */
    static int stageColorFor(Bitmap b, float slotAspect) {
        int bw = b.getWidth(), bh = b.getHeight();
        int cw = bw, ch = Math.round(bw / Math.max(0.05f, slotAspect));
        if (ch > bh) { ch = bh; cw = Math.max(1, Math.round(bh * slotAspect)); }
        Bitmap crop = Bitmap.createBitmap(b, (bw - cw) / 2, (bh - ch) / 2, cw, ch);
        int sw = 32, sh = Math.max(1, Math.round(32f * ch / cw));
        Bitmap small = Bitmap.createScaledBitmap(crop, sw, sh, true);
        int cols = Math.max(1, Math.round(sw * 0.12f));
        long r = 0, g = 0, bl = 0, n = 0;
        for (int y = 0; y < sh; y++) for (int x = sw - cols; x < sw; x++) {
            int p = small.getPixel(x, y);
            r += (p >> 16) & 0xFF; g += (p >> 8) & 0xFF; bl += p & 0xFF; n++;
        }
        int c = 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (bl / n);
        float[] hsl = toHsl(c);
        while (contrastWithWhite(c) < 4.5 && hsl[2] > 0f) {
            hsl[2] = Math.max(0f, hsl[2] - 0.04f);
            c = fromHsl(hsl);
        }
        return c;
    }

    private static double luminance(int c) {
        double[] v = new double[3];
        int[] ch = {(c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF};
        for (int i = 0; i < 3; i++) { double x = ch[i] / 255.0; v[i] = x <= 0.03928 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4); }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    static double contrastWithWhite(int c) { return 1.05 / (luminance(c) + 0.05); }

    private static float[] toHsl(int c) {
        float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), l = (max + min) / 2f, h = 0f, s = 0f;
        if (max > min) {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) h = (g - b) / d + (g < b ? 6f : 0f);
            else if (max == g) h = (b - r) / d + 2f;
            else h = (r - g) / d + 4f;
            h /= 6f;
        }
        return new float[]{h, s, l};
    }

    private static int fromHsl(float[] hsl) {
        float h = hsl[0], s = hsl[1], l = hsl[2];
        float r, g, b;
        if (s == 0f) { r = g = b = l; }
        else {
            float q = l < 0.5f ? l * (1f + s) : l + s - l * s, p = 2f * l - q;
            r = hue(p, q, h + 1f / 3f); g = hue(p, q, h); b = hue(p, q, h - 1f / 3f);
        }
        return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    private static float hue(float p, float q, float t) {
        if (t < 0) t += 1f;
        if (t > 1) t -= 1f;
        if (t < 1f / 6f) return p + (q - p) * 6f * t;
        if (t < 0.5f) return q;
        if (t < 2f / 3f) return p + (q - p) * (2f / 3f - t) * 6f;
        return p;
    }

    /**
     * {@link #stageColor} for the cover on screen, worked out once per cover: from the whole cover's right edge (stage 3
     * shows it uncropped, whatever the window's shape).
     */
    private int stageColorNow() {
        Bitmap b = artBmp;
        if (b != null && b != stageFor && !b.isRecycled()) {
            prevStageColor = stageColor;
            stageColor = stageColorFor(b, b.getWidth() / (float) Math.max(1, b.getHeight()));
            if (stageFor == null) prevStageColor = stageColor;
            stageFor = b;
        }
        return swap < 1f ? Ui.mix(prevStageColor, stageColor, swap) : stageColor;
    }

    private Bitmap scrimFor;
    private float scrimA = 0.38f;
    private double scrimCoverL, scrimFxL;

    /**
     * How dark the veil over the blurred cover behind lyrics / the queue is: 38%, or more for a light cover, so that
     * white lines keep 4.5:1 (the dimmed next lines 3:1) over its lightest part (its brightest cell of 8x8, darkened in sRGB): worked out once per cover.
     */
    private float stageScrim() {
        Bitmap b = artBmp;
        // (MusicBackgroundEffect: the glows can be lighter than the cover's own lightest part; the veil is worked out
        // for the brightest of the two)
        BackgroundState fx = b != null && IMMERSIVE ? fxState(b) : null;
        double fxL = fx != null ? fx.getTint().getMaxLum() : 0;
        if (b != null && (b != scrimFor || fxL != scrimFxL) && !b.isRecycled()) {
            if (b != scrimFor) {
                Bitmap t = Bitmap.createScaledBitmap(b, 8, 8, true);
                double l = 0;
                for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) l = Math.max(l, luminance(t.getPixel(x, y)));
                if (t != b) t.recycle();
                scrimCoverL = l;
            }
            scrimFor = b;
            scrimFxL = fxL;
            double maxL = Math.max(scrimCoverL, fxL);
            // (luminance 0.022 at most: the current line (white) 4.5:1 and the next lines (white at 36%) 3:1, U1 8.2; 0.03
            // left a vivid cover's blurred background at 2.8:1 for the next lines)
            // (in the sRGB values the veil is blended in, over the veil's own colour: wide, the cover's colour at value
            // VEIL_V, not black; the old formula took black and a gamma guess, and left 2.8:1 under the tinted veil)
            float bgS = (float) Math.pow(maxL, 1 / 2.2), targetS = (float) Math.pow(LYRICS_BG_MAX_L, 1 / 2.2), tS = wide && LYRICS_VEIL_TINT ? VEIL_V : 0f;
            // (wide, black veil over the coloured album background: a vivid red edge came out at 2.93:1 for the next
            // lines at 0.022 (ScreenChangeTest.backgroundPictures), the sRGB guess being rough for one strong channel)
            float need = bgS <= targetS ? 0f : (bgS - targetS) / Math.max(0.05f, bgS - tS);
            scrimA = Math.max(0.30f, Math.min(0.97f, need));
        }
        return scrimA;
    }

    /** Stage 3 is fully there and still: its background is only the stage colour. */
    private boolean stageAtRest() { return wide && sideK >= 0.999f && (sideAnim == null || !sideAnim.isRunning()); }
    { fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN)); }

    /** Full window, lyrics / queue open in place: the cover (the card's thumbnail) goes over the card. */
    private boolean artOnTop() { return wide && WIDE_INLINE && inlineK > 0.001f && wideInfoK < 0.001f; }

    private void drawArt(Canvas c, float radius) {
        if (art.width() <= 1) return;
        float bgMix = Ui.clamp((lookP() - 0.3f) / 0.5f, 0f, 1f);
        // full window with lyrics / queue: the cover and its reflection fill the left half and melt into the background at its right edge
        float bleed = wide ? (landStage ? 1f : Ui.clamp(sideK, 0f, 1f)) : 0f;
        // (full-bleed phone cover: no card edge for a shadow or halo, until it shrinks into the thumbnail)
        float edge = fullBleed ? Ui.clamp((mode - 0.5f) * 2f, 0f, 1f) : 1f;
        if (bgMix > 0.01f && mode < 0.99f && bleed < 0.99f && edge > 0.01f && !wideCover()) {
            if (hiResTier > AudioInfo.TIER_NONE && AudioInfo.glowEnabled(getContext())) {
                drawHiResAura(c, radius, bgMix * (1f - mode) * (1f - bleed) * edge);
            }
            shadow.setShadowLayer(Ui.dpf(26), 0, Ui.dpf(12), Ui.alpha(0xFF000000, 0.35f * bgMix * (1f - mode) * (1f - bleed) * edge));
            c.drawRoundRect(art, radius, radius, shadow);
            shadow.clearShadowLayer();
        }
        // stage 3: the whole left half is one layer (cover, wash, band, reflection, gap), so the fade at its right edge
        // runs over all of it together; while the cover glides from / to stage 2 the layer holds the cover too
        boolean stage = bleed > 0.01f;
        int fadeLayer = -1;
        if (stage) {
            layerR.set((float) Math.floor(Math.min(art.left, colRect.left)) - 1f, (float) Math.floor(Math.min(art.top, colRect.top)) - 1f,
                    (float) Math.ceil(Math.max(art.right, colRect.right)) + 1f, (float) Math.ceil(Math.max(art.bottom, colRect.bottom)) + 1f);
            // (on its side: room right of the cover for its edge running on past it)
            if (outBleed()) layerR.right = Math.max(layerR.right, (float) Math.ceil(art.right + landBleedW()) + 1f);
            fadeLayer = c.saveLayer(layerR, null);
        }
        float sk = bgMix * bleed;
        // (user 2026-12-01, "이건 미러하니까 보기 좀 그런데": where the wide cover's own mirrors (v4, drawWideMirrors) are
        // drawn, the stage's mirrors are not drawn over them as well (two mirrors, one with hard sides): they take over
        // as the v4 ones fade, with sideK)
        boolean v4m = wideCover() && !fullBleed && !"never".equals(reflPref);
        // (V4_UNIFIED: one mirror above and below in both places, at the cover's own strength, drawn by the stage while it
        // is up and by drawWideMirrors before; not two cross-fading)
        float kV = bgMix * (1f - Ui.clamp(mode, 0f, 1f));
        float skM = v4m ? (V4_UNIFIED ? kV : sk * Ui.clamp(sideK, 0f, 1f)) : sk;
        // (cover above the card: a rounded picture of its own on the stage colour)
        if (wide && stageCard) radius = Ui.lerp(radius, Ui.dpf(STAGE_CARD_RADIUS_DP), Ui.clamp(sideK, 0f, 1f));
        if (stage) drawStageTop(c, skM);
        if (fullBleed && flipK > 0.001f) {
            // turning over to the album (or turned): under the region everything stays; in it the front turns away
            // over the bed for the first half, and the back (a view) turns in for the second
            int s1 = c.save();
            c.clipRect(rect.left, flipRoot.bottom, rect.right, rect.bottom);
            drawFront(c, radius, bgMix);
            c.restoreToCount(s1);
            drawFlipBed(c);
            if (flipK < 0.5f) {
                int s2 = c.save();
                c.concat(flipMatrix(flipK * 180f));
                c.clipRect(flipRoot);
                drawFront(c, radius, bgMix);
                c.restoreToCount(s2);
            }
        } else if (fullBleed && (swipeX != 0f || swipeHold)) {
            // a sideways swipe: cover, band and reflection move as one, the song coming in beside them
            int s1 = c.save();
            c.clipRect(rect.left + Math.max(0f, swipeX), rect.top, rect.right + Math.min(0f, swipeX), rect.bottom);
            c.translate(swipeX, 0f);
            drawFront(c, radius, bgMix);
            c.restoreToCount(s1);
            drawSwipeIn(c, radius, bgMix);
        } else {
            drawFront(c, radius, bgMix);
        }
        // (Settings > Reflection > Never: no mirrors on any layout, user 2026-12-01)
        if (fadeLayer >= 0) {
            // (with no reflection under it, Never, Automatic off or Bottom reflection off, the whole cover is drawn and
            // the stage colour is under it: round 2 review, no melting of its lower part)
            drawStageBelow(c, skM);
            // the half's last quarter melts out, with a smoothstep ramp (no visible line where the fade starts); not
            // with the cover above the card, which keeps inside the half's margins
            float edgeR = Math.max(art.right, colRect.right);
            float landFw = -1f;
            if (outBleed()) {
                // (user 2026-12-01, "5:5인데 실제론 5:5 아님. 앨범이 실제로 5를 잡고 블러가 그 밖으로": the whole cover up to
                // its edge (the middle of the window); past it the cover's last stretch mirrored and melting out over the
                // other half, instead of the cover's own last part fading inside the half)
                landFw = landBleedW();
                drawLandBleed(c, landFw);
                // (user 2026-12-01, Fold on its side: "미러 이상함", the edge ran on past the cover only beside the cover, a
                // light block with a hard foot at the cover's bottom: the mirror under the cover runs on past the edge
                // the same way, so the melt is one piece from top to bottom)
                float px = bleedPivot();
                if (art.bottom < layerR.bottom - 1f) {
                    int sv = c.save();
                    c.clipRect(px, (float) Math.floor(art.bottom), px + landFw, layerR.bottom);
                    // (about one pixel further in: the mirror's own last column is the cover's half-covered edge)
                    c.scale(-1f, 1f, px - 1f, 0f);
                    drawStageBelow(c, skM);
                    c.restoreToCount(sv);
                }
                // (and the band mirrored above the cover the same way: else a dark notch beside it, over the right column)
                if (art.top > layerR.top + 1f) {
                    int sv = c.save();
                    c.clipRect(px, layerR.top, px + landFw, (float) Math.ceil(art.top));
                    c.scale(-1f, 1f, px - 1f, 0f);
                    drawStageTop(c, skM);
                    c.restoreToCount(sv);
                }
                edgeR = art.right + landFw;
            }
            // (user 2026-12-01, "앨범쪽이 약해서 5:5로 안보임": a shorter melt, so the cover's column holds to near the middle)
            float fw = landFw >= 0f ? landFw : Math.max(art.width(), colRect.width()) * 0.12f * bleed;
            // the fade reaches nothing one pixel before the edge and is drawn over whole pixels past it, so a half-covered
            // last column (the half of an odd width) is cleared too instead of showing as a thin seam
            float fEnd = edgeR - 1f;
            float fR = (float) Math.ceil(edgeR) + 1f;
            // (cached: rebuilt only while the edge or the fade's width changes, i.e. while it moves)
            if (edgeFade == null || edgeFadeR != edgeR || edgeFadeW != fw) {
                edgeFadeR = edgeR; edgeFadeW = fw;
                edgeFade = new LinearGradient(fEnd - fw, 0, fEnd, 0, SMOOTH_FADE_COLS, SMOOTH_FADE_POS, Shader.TileMode.CLAMP);
            }
            if (!stageCard) {
                fadePaint.setShader(edgeFade);
                c.drawRect(fEnd - fw, layerR.top, fR, layerR.bottom, fadePaint);
                fadePaint.setShader(null);
            }
            c.restoreToCount(fadeLayer);
        }
        // (after the stage's layer: its bounds and its fade at the column's edge would cut the side mirrors as the
        // stage comes up)
        if (v4m) drawWideMirrors(c, bgMix * (1f - Ui.clamp(sideK, 0f, 1f)) * (1f - Ui.clamp(mode, 0f, 1f)), V4_UNIFIED && !stage ? kV : 0f);
    }
    /** The cover (and, full-bleed, the wash and band over it and the mirror under it). */
    private void drawFront(Canvas c, float radius, float bgMix) {
        if (fullBleed) drawTopStack(c, bgMix);
        // (lyrics page: the thumbnail beside the title fades out with the title row, see chromeK)
        float thumbA = 1f;
        // (and gives the compact block over the queue sheet its place; the big cover stays, washed, as its background)
        if (fullBleed) thumbA *= Ui.lerp(1f, 1f - Ui.clamp(sheetK, 0f, 1f), Ui.clamp(mode, 0f, 1f));
        // (no picture yet, so no blurred one to wash it with: the placeholder note fades out instead)
        if (fullBleed && artBmp == null) thumbA *= 1f - Ui.clamp(sheetK, 0f, 1f);
        if (thumbA > 0.004f) {
            int ts = thumbA < 0.999f ? c.saveLayerAlpha(art.left - 1f, art.top - 1f, art.right + 1f, art.bottom + 1f, Math.round(255 * thumbA)) : -1;
            // (user 12-03, "가사화면 앨범 왼쪽 반사 의도인지?": landStage / phoneSide are only kept up to date by the wide
            // layout; turned upright they stayed from the phone on its side and the melt was drawn beside the lyrics
            // page's thumbnail)
            if (wide && landStage && phoneSide) drawLeftMelt(c, artBmp);
            drawCoverImage(c, radius);
            if (ts >= 0) c.restoreToCount(ts);
        }
        if (fullBleed) drawReflection(c, bgMix);
    }

    /**
     * User 12-03, a phone on its side: the cover stays clear of the camera's cutout at the left edge ("이건 잘됨"), but the
     * strip left beside it was the background ("블러같은거 채워서 자연스럽게 하기가 안됨"): it holds the cover's own left
     * edge turned over and softened, so the cover runs on to the window's edge.
     */
    private void drawLeftMelt(Canvas c, Bitmap cover) {
        if (cover == null || cover.isRecycled() || art.left < 1f || art.width() < 1f) return;
        Bitmap soft = softCover(cover);
        if (soft == null) return;
        int sv = c.save();
        // (user 12-03 11:55, "가로 앨범 커버 언제": the strip ended with the cover's top and bottom edges, a hard step
        // against the room above and under it; it runs the window's whole height, the softened cover mirrored up and
        // down past its edges too, so it is one continuous soft edge)
        c.clipRect(0f, 0f, art.left + 0.5f, getHeight());
        c.scale(-1f, 1f, art.left, 0f);
        landPaint.setAlpha(255);
        float h = art.height();
        for (int i = -2; i <= 2; i++) {
            float t = art.top + i * h;
            if (t > getHeight() || t + h < 0f) continue;
            int sv2 = c.save();
            if ((i & 1) != 0) c.scale(1f, -1f, 0f, t + h / 2f);
            landDst.set(art.left, t, art.right, t + h);
            c.drawBitmap(soft, null, landDst, landPaint);
            c.restoreToCount(sv2);
        }
        c.restoreToCount(sv);
    }

    private final RectF layerR = new RectF();
    private final android.graphics.Rect landSrc = new android.graphics.Rect();
    private final RectF landDst = new RectF();
    private final Paint landPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);

    /**
     * How far the cover's edge runs on past it (a tenth of its width): on its side, and (user 2026-12-01, "5대5여도 블러가
     * 앨범쪽으로 가니까 좁아 보이는거야. 반대로 가사쪽으로 블러를 보내. 앨범쪽은 가려지는거 없이 5를 모두 사용") upright too,
     * where the cover fills the left half: the whole cover up to the middle, the melt over the lyrics' side. While the
     * cover glides from stage 2 it grows with the glide.
     */
    private float landBleedW() { return art.width() * LAND_BLEED_SHARE * (landStage ? 1f : Ui.clamp(sideK, 0f, 1f)); }
    /** The melt past the cover's right edge, a share of the cover's width (user 2026-12-02, "가운데 분할 블러가 좀 긴가?": halved from 0.10). */
    static final float LAND_BLEED_SHARE = 0.05f;
    /** Of the melt past the cover, the share next to the edge where the sharp mirrored edge gives way to the soft one. */
    static final float LAND_BLEED_SHARP = 0.35f;
    /** Of that sharp stretch, the share right at the edge where it is whole (no soft cover blended in yet). */
    static final float LAND_BLEED_WHOLE = 0.4f;
    private final Paint landMask = new Paint();
    private Shader landMaskSh;
    private float landMaskX = -1f, landMaskW = -1f;
    private final android.graphics.Rect landSoftSrc = new android.graphics.Rect();

    /** The cover's melt runs on past its right edge (over the right column) instead of over its own last part. */
    /** Where the melt past the cover is mirrored: the cover's last whole pixel column's right edge. */
    private float bleedPivot() { return (float) Math.floor(art.right + 0.001f); }
    private boolean outBleed() { return landStage || (wide && !stageCard && !twoCol); }

    /** The cover's last {@code w} of width mirrored past its right edge (the fade over it is the stage layer's). */
    private void drawLandBleed(Canvas c, float w) {
        Bitmap bm = artBmp;
        if (bm == null || bm.isRecycled() || w < 1f || art.width() < 2f) return;
        int bw = bm.getWidth(), bh = bm.getHeight();
        landSrc.set(Math.max(0, Math.round(bw * (1f - w / art.width()))), 0, bw, bh);
        // (mirrored about the cover's last whole pixel: on a half that is not a whole pixel (707dp: 927.5px) the cover's
        // half-covered last column showed as a thin line through the melt, user 2026-12-01 "좌우가 이어지도록")
        float px = bleedPivot();
        landDst.set(px - w, art.top, px, art.bottom);
        int sv = c.save();
        c.scale(-1f, 1f, px, 0f);
        // (user 2026-12-02, the Tab on its side: the sharp mirrored edge showed pieces of the cover's letters past its
        // edge; the soft (blurred) cover is mirrored there instead, with the sharp one only right at the edge, fading
        // into it, so the cover still runs on without a seam)
        Bitmap soft = v4Soft(bm);
        if (soft != bm && soft != null && !soft.isRecycled()) {
            int sw = soft.getWidth(), sh = soft.getHeight();
            landSoftSrc.set(Math.max(0, Math.min(sw - 1, Math.round(sw * (1f - w / art.width())))), 0, sw, sh);
            c.drawBitmap(soft, landSoftSrc, landDst, landPaint);
            int ly = c.saveLayer(landDst.left, landDst.top, landDst.right, landDst.bottom, null);
            drawSharpBleed(c, bm);
            float mw = w * LAND_BLEED_SHARP;
            if (landMaskSh == null || landMaskX != px || landMaskW != mw) {
                landMaskX = px; landMaskW = mw;
                // (the sharp edge whole for its first stretch past the cover, then giving way: the soft cover blended in
                // from the first pixel showed a step at the cover's colour boundaries right at its edge, round 2 item L)
                landMaskSh = new LinearGradient(px - mw, 0, px, 0, new int[]{0x00000000, 0xFF000000, 0xFF000000},
                        new float[]{0f, 1f - LAND_BLEED_WHOLE, 1f}, Shader.TileMode.CLAMP);
                landMask.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
            }
            landMask.setShader(landMaskSh);
            c.drawRect(landDst, landMask);
            c.restoreToCount(ly);
        } else {
            drawSharpBleed(c, bm);
        }
        c.restoreToCount(sv);
    }

    /**
     * The sharp mirrored edge: the cover's own last stretch exactly as it was just drawn (its paint, its mapping), so each
     * row past the edge is that row of the cover; a picture scaled again here (another source rectangle) sampled its rows
     * a fraction of a pixel apart and showed a step at the cover's colour boundaries (round 2 item L).
     */
    private void drawSharpBleed(Canvas c, Bitmap bm) {
        if (artPaint.getShader() != null && bm == artBmp && artPaint.getAlpha() == 255) c.drawRect(landDst, artPaint);
        else c.drawBitmap(bm, landSrc, landDst, landPaint);
    }

    // ---- stage 3: the whole cover's mirrors in the left half, built once per cover and stage slots ----
    /** Length of stage 3's mirror in its slots: the rest of the left half, times {@link #reflBottom()}. */
    private float stageMirrorH() { return stageFill.height() * reflBottom(); }

    /** Stage 3's mirrors ({@link #stageMirror}), kept apart from the phone's so a fold / unfold builds neither again. */
    private Mirror stageMir, prevStageMir;
    private Bitmap stageMirFor;
    private int stageMirKey;

    /**
     * Stage 3's mirrors for the cover on screen ({@link #buildMirror}): down the rest of the left half ({@link #stageFill}),
     * light under the cover and deeper further down, fading into the stage colour over its last quarter; the status-bar
     * wash with the upward band over the cover; the cover's right edge carried on across a gap beside it. Keyed on the stage slots
     * ({@link #art3}), not on the cover gliding between stage 2 and 3, so the glide builds nothing; counted in
     * {@link #reflBuilds}.
     */
    private Mirror stageMirror() {
        Bitmap src = artBmp;
        if (src == null || src.isRecycled() || art3.width() <= 0 || art3.height() <= 0) return null;
        float mh = stageMirrorH(), gap = stageGap.width() >= 0.5f ? stageGap.width() : 0f;
        int key = java.util.Arrays.hashCode(new int[]{3, Math.round(art3.width()), Math.round(art3.height()), Math.round(mh),
                Math.round(stageWashH), Math.round(stageBandH), Math.round(gap)});
        if (stageMir != null && stageMirFor == src && stageMirKey == key) return stageMir;
        // (a quarter of the width it is drawn at, not of the picture's: a small picture is drawn very large here)
        float aw = art3.width(), ah = art3.height(), mh2 = Math.max(2f, mh), wH = stageWashH, bH = stageBandH;
        int outW = mirrorOutW(Math.round(art3.width()), art3.width());
        // (off the UI thread: the old one is drawn until it is ready, see build)
        String song = artTrackId;
        build(BUILD_STAGE, src, key, () -> timedMirror(src, aw, ah, mh2, 0.75f, wH, bH, false, true, gap, outW, SIDE_BLUR_SPEED),
                r -> applyStageMirror((Mirror) r, src, key, song));
        return stageMir;
    }

    private void applyStageMirror(Mirror m, Bitmap src, int key, String song) {
        // (the previous song's is cross-faded out with the cover)
        prevStageMir = stageMir != null && stageMirFor != src && swap < 1f ? stageMir : null;
        prevStageMirSong = prevStageMir != null ? stageMirSong : null;
        stageMirSong = song;
        stageMir = m;
        stageMirFor = src;
        stageMirKey = key;
        reflBuilds++;
    }

    /**
     * Stage 3 (times {@code k}), over the cover: the status-bar wash and the cover's top mirrored up into it (over a gap
     * beside the cover, the wash at its right edge).
     */
    private void drawStageTop(Canvas c, float k) {
        if (k <= 0.01f || reflA <= 0.01f || stageCard) return;
        // (user 2026-12-01, "펼친화면 미러 개선": the wide stage has the same mirrors as the phone, one even blur curve)
        if (IMMERSIVE) { drawImmersiveTop(c, k); return; }
        // build only while it is wanted; a fading-out one keeps what it has
        Mirror m = reflTarget > 0.5f ? stageMirror() : stageMir;
        float a = reflA * k;
        float slotK = art3.height() > 0 ? art.height() / art3.height() : 1f;
        float topH = (stageWashH + stageBandH) * slotK;
        if (topH <= 0.5f) return;
        float so = prevStageMir != null ? coverShare(prevStageMirSong) : 0f, sn = coverShare(stageMirSong);
        if (so > 0f) drawStageTop(c, prevStageMir, topH, slotK, a * so);
        if (sn > 0f) drawStageTop(c, m, topH, slotK, a * sn);
        // a light scrim over the wash and the band for the layout buttons and the grabber on them (a bright cover)
        float sTop = colRect.top, sBottom = (float) Math.ceil(art.top);
        if (sBottom - sTop > 1f) {
            if (stageScrim == null || stageScrimT != sTop || stageScrimB != sBottom) {
                stageScrimT = sTop; stageScrimB = sBottom;
                stageScrim = new LinearGradient(0, sTop, 0, sBottom, 0x40000000, 0x00000000, Shader.TileMode.CLAMP);
            }
            scrimPaint.setShader(stageScrim);
            scrimPaint.setAlpha((int) (255 * Ui.clamp(a, 0f, 1f)));
            c.drawRect(colRect.left, sTop, Math.max(art.right, colRect.right), sBottom, scrimPaint);
            scrimPaint.setShader(null);
        }
    }
    private LinearGradient stageScrim;
    private float stageScrimT = -1, stageScrimB = -1;

    private void drawStageTop(Canvas c, Mirror m, float topH, float slotK, float a) {
        if (m == null || m.top == null) return;
        // (down to the cover's first whole row: the cover's anti-aliased edge is drawn over it, so no background shows
        // through a half-covered row)
        float t = (float) Math.ceil(art.top);
        drawStretched(c, m.top, art.left, art.top - topH, art.right, t, a);
        if (colRect.right - art.right > 0.5f && a > 0.004f) {
            // over the gap beside a landscape half: the wash at the cover's right edge, carried on
            reflSrc.set(m.top.getWidth() - 1, 0, m.top.getWidth(), m.top.getHeight());
            stretchDst.set((float) Math.floor(art.right), art.top - topH, colRect.right, t);
            reflPaint.setAlpha((int) (255 * Ui.clamp(a, 0f, 1f)));
            c.drawBitmap(m.top, reflSrc, stretchDst, reflPaint);
        }
        if (m.topSeam != null) {
            float sh = Math.min(stageBandH * slotK, m.topSeamShare * art.height());
            drawStretched(c, m.topSeam, art.left, art.top - sh, art.right, t, a);
        }
    }

    /**
     * Stage 3 (times {@code k}), under and beside the cover: its reflection down to the window's bottom (with its sharp
     * seam under the cover), and beside a cover narrower than the half its right edge carried on across the gap, softer
     * further out. Both fade into the stage colour behind them at the half's right edge.
     */
    private void drawStageBelow(Canvas c, float k) {
        if (k <= 0.01f || reflA <= 0.01f) return;
        if (IMMERSIVE) {
            if (WIDE_MIRROR_NONE.equals(wideMirror) && stageCard) return;
            if (WIDE_MIRROR_SHORT.equals(wideMirror) && stageCard) { drawShortMirror(c, k); return; }
            drawStageImmMirror(c, k);
            return;
        }
        Mirror m = reflTarget > 0.5f ? stageMirror() : stageMir;
        float a = reflA * k;
        float slotK = art3.height() > 0 ? art.height() / art3.height() : 1f;
        float mirrorH = Math.min(colRect.bottom - art.bottom, stageMirrorH() * slotK);
        float so = prevStageMir != null ? coverShare(prevStageMirSong) : 0f, sn = coverShare(stageMirSong);
        if (mirrorH > 1f) {
            if (so > 0f) drawStageMirror(c, prevStageMir, mirrorH, a * so);
            if (sn > 0f) drawStageMirror(c, m, mirrorH, a * sn);
        }
        if (colRect.right - art.right > 0.5f && !stageCard) {
            if (so > 0f) drawStageGap(c, prevStageMir, a * so);
            if (sn > 0f) drawStageGap(c, m, a * sn);
        }
    }

    /**
     * The wide stage's mirror under the cover, as the phone's ({@link #drawImmersiveMirror}). Narrower than the half (the
     * cover above the card, or a landscape half), its sides melt into the blurred background instead of ending in a hard
     * edge (user 2026-12-01: a lighter column under the cover down the whole window).
     */
    private void drawStageImmMirror(Canvas c, float k) {
        boolean narrow = art.left - colRect.left > 0.5f || colRect.right - art.right > 0.5f;
        if (!narrow) { drawImmersiveMirror(c, k); return; }
        float t = (float) Math.floor(art.bottom), b = rect.bottom;
        if (b - t < 1f) return;
        int sl = c.saveLayer(art.left - 1f, t, art.right + 1f, b, null);
        drawImmersiveMirror(c, k);
        float w = art.width(), fw = w * 0.14f;
        if (stageSideFade == null || stageSideL != art.left || stageSideW != w) {
            stageSideL = art.left; stageSideW = w;
            stageSideFade = new LinearGradient(art.left, 0, art.right, 0,
                    new int[]{0x00000000, 0xFF000000, 0xFF000000, 0x00000000},
                    new float[]{0f, fw / w, 1f - fw / w, 1f}, Shader.TileMode.CLAMP);
        }
        fadePaint.setShader(stageSideFade);
        c.drawRect(art.left - 1f, t, art.right + 1f, b, fadePaint);
        fadePaint.setShader(null);
        c.restoreToCount(sl);
    }
    /** Under the cover card: a short mirror ({@link #SHORT_REFL} of its height), fading out fast. */
    private void drawShortMirror(Canvas c, float k) {
        float a = reflA * k * immReflA;
        if (a <= 0.004f) return;
        float t = (float) Math.floor(art.bottom), len = art.height() * SHORT_REFL;
        if (len < 1f) return;
        int sl = c.saveLayer(art.left - 1f, t, art.right + 1f, t + len, null);
        boolean fading = prevBmp != null && swap < 1f;
        if (fading) drawImmReflLen(c, prevBmp, a * (1f - swap), SHORT_REFL);
        drawImmReflLen(c, artBmp, fading ? a * swap : a, SHORT_REFL);
        if (shortFade == null || shortFadeT != t || shortFadeL != len) {
            shortFadeT = t; shortFadeL = len;
            shortFade = new LinearGradient(0, t, 0, t + len, new int[]{0x8C000000, 0x33000000, 0x00000000},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        }
        fadePaint.setShader(shortFade);
        c.drawRect(art.left - 1f, t, art.right + 1f, t + len, fadePaint);
        fadePaint.setShader(null);
        c.restoreToCount(sl);
    }
    private LinearGradient shortFade;
    private float shortFadeT = -1, shortFadeL = -1;

    private LinearGradient stageSideFade;
    private float stageSideL = -1, stageSideW = -1;

    private void drawStageMirror(Canvas c, Mirror m, float mirrorH, float a) {
        if (m == null || m.refl == null) return;
        // (from the cover's last, half-covered row: the seam's first row is that row's colour, so no line shows there)
        float t = (float) Math.floor(art.bottom);
        drawStretched(c, m.refl, art.left, t, art.right, art.bottom + mirrorH, a);
        if (m.seam != null) drawStretched(c, m.seam, art.left, t, art.right, art.bottom + Math.min(mirrorH, m.seamShare * art.height()), a);
    }

    private void drawStageGap(Canvas c, Mirror m, float a) {
        if (m == null || m.gap == null) return;
        // (from the cover's last, half-covered column, as under it)
        drawStretched(c, m.gap, (float) Math.floor(art.right), art.top, colRect.right, art.bottom, a);
    }

    private void drawCoverImage(Canvas c, float radius) {
        if (artBmp != null) {
            if (swap < 1f && prevBmp != null && prevPaint.getShader() != null) {
                // (edge to edge there is no card to sink back or settle in: the old cover stays put under the new one)
                // (user 2026-12-02, Fold6 on its side, "미러 버그" (recording): on the wide player the cover runs to its
                // column's edges too; the old cover shrinking to 0.88 while both were see-through showed a lighter frame
                // inside the new cover and the backdrop through both)
                if ((fullBleed && mode < 0.5f) || wide) {
                    drawCover(c, prevBmp, prevPaint, 1f, 1f, radius);
                    drawCover(c, artBmp, artPaint, 1f, swap, radius);
                } else {
                    drawCover(c, prevBmp, prevPaint, Ui.lerp(1f, 0.88f, swap), 1f - swap, radius);
                    drawCover(c, artBmp, artPaint, Ui.lerp(1.08f, 1f, swap), swap, radius);
                }
            } else {
                drawCover(c, artBmp, artPaint, 1f, 1f, radius);
            }
        } else {
            bgPaint.setShader(null);
            bgPaint.setColor(0x33FFFFFF);
            c.drawRoundRect(art, radius, radius, bgPaint);
            Icons.draw(c, Icons.NOTE, art.centerX(), art.centerY(), Math.min(art.width(), art.height()) * 0.4f, 0x99FFFFFF);
        }
        // One UI card: a soft dark fade at the bottom of the cover so the title on it stays readable
        float sh = 0f;   // G style: the title sits below the cover now, no shade on the art
        if (sh > 0.01f) {
            float top = art.top + art.height() * 0.5f;
            bgPaint.setShader(new LinearGradient(0, top, 0, art.bottom, 0x00000000, Ui.alpha(0xB3000000, sh), Shader.TileMode.CLAMP));
            c.save();
            c.clipRect(art.left, top, art.right, art.bottom);
            c.drawRoundRect(art, radius, radius, bgPaint);
            c.restore();
            bgPaint.setShader(null);
        }
    }

    private final Paint hiResPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF auraR = new RectF();
    private android.graphics.SweepGradient ultraSweep;
    private final Matrix ultraM = new Matrix();
    private static final int[] ULTRA_RING = {0xFFFFD56B, 0xFFFF6B9D, 0xFF7B61FF, 0xFF22D3EE, 0xFF34E89E, 0xFFFFD56B};

    /**
     * Hi-Res visual aura around the album cover:
     * every tier a rotating rainbow halo (Gold 80%, Blue 90%, Master full strength); Master (all 3 or USB Bit-Perfect)
     * adds the prism sparkles.
     */
    private void drawHiResAura(Canvas c, float radius, float alpha) {
        if (alpha <= 0.01f) return;
        double time = bgClockMs() / 1000.0;
        float pulse = 0.78f + 0.22f * (float) Math.sin(time * 1.9);
        hiResPaint.setStyle(Paint.Style.STROKE);

        // (user 2026-12-01, "하이래스 무지개 돌려줘": every Hi-Res tier gets the turning rainbow ring, not a flat gold or blue
        // one; the tier sets how strong it is, and only Master adds the sparkles)
        boolean master = hiResTier == AudioInfo.TIER_MASTER;
        float tierA = master ? 1f : (hiResTier == AudioInfo.TIER_BLUE ? 0.9f : 0.8f);
        {
            if (ultraSweep == null) ultraSweep = new android.graphics.SweepGradient(0, 0, ULTRA_RING, null);
            ultraM.setRotate((float) ((time * 36.0) % 360.0));
            ultraM.postTranslate(art.centerX(), art.centerY());
            ultraSweep.setLocalMatrix(ultraM);
            hiResPaint.setShader(ultraSweep);
            float[] spreads = {Ui.dpf(12), Ui.dpf(7.5f), Ui.dpf(3.8f), Ui.dpf(1.2f)};
            float[] widths  = {Ui.dpf(12), Ui.dpf(7f),   Ui.dpf(3.5f), Ui.dpf(1.6f)};
            float[] alphas  = {0.15f,      0.26f,        0.44f,        0.90f};
            for (int i = 0; i < spreads.length; i++) {
                float sp = spreads[i];
                auraR.set(art.left - sp, art.top - sp, art.right + sp, art.bottom + sp);
                hiResPaint.setStrokeWidth(widths[i]);
                hiResPaint.setAlpha((int) (255 * alpha * tierA * alphas[i] * (i == 3 ? 1f : pulse)));
                c.drawRoundRect(auraR, radius + sp, radius + sp, hiResPaint);
            }
            hiResPaint.setShader(null);
            hiResPaint.setStyle(Paint.Style.FILL);
            float hw = art.width() * 0.5f + Ui.dpf(12);
            float hh = art.height() * 0.5f + Ui.dpf(12);
            for (int i = 0; i < (master ? 12 : 0); i++) {
                double ang = (i * Math.PI * 2.0 / 12.0) + time * 0.16;
                float twinkle = 0.25f + 0.75f * (0.5f + 0.5f * (float) Math.sin(time * 2.6 + i * 1.7));
                float px = art.centerX() + (float) Math.cos(ang) * hw * (0.94f + 0.08f * (float) Math.sin(time + i));
                float py = art.centerY() + (float) Math.sin(ang) * hh * (0.94f + 0.08f * (float) Math.cos(time * 1.1 + i));
                hiResPaint.setColor(ULTRA_RING[i % (ULTRA_RING.length - 1)]);
                hiResPaint.setAlpha((int) (215 * alpha * twinkle));
                c.drawCircle(px, py, Ui.dpf(1.3f + 1.1f * twinkle), hiResPaint);
            }
        }
        hiResPaint.setShader(null);
        hiResPaint.setAlpha(255);
    }

    // ---------------------------------------------------------------- prism light
    private final Paint prismPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix prismM = new Matrix();
    private android.graphics.SweepGradient prismSweep;
    private static final int[] SPECTRUM = {0xFFFF3B6B, 0xFFFF9F0A, 0xFFFFE14D, 0xFF34E89E, 0xFF22C3FF, 0xFF5E5CE6, 0xFFC86BFF, 0xFFFF3B6B};

    /**
     * What makes the moving background look like light through a prism: a slowly turning spectrum wash, plus three
     * rainbow light shafts fanning out from one point and swinging gently, all added on top of the blurred cover.
     */
    private void drawPrismLight(Canvas c, double time) {
        float w = rect.width(), h = rect.height();
        if (w <= 0 || h <= 0) return;
        if (prismSweep == null) prismSweep = new android.graphics.SweepGradient(0, 0, SPECTRUM, null);
        prismPaint.setBlendMode(android.graphics.BlendMode.SCREEN);
        prismPaint.setDither(true);
        // (U1 8.1 A: the full window keeps the wash but has no light shafts)
        boolean shafts = !wide;
        // 1) spectrum wash, rotating about a point above the screen
        float cx = rect.left + w * (0.5f + 0.18f * (float) Math.cos(time * 0.09)), cy = rect.top - h * 0.15f;
        prismM.setRotate((float) Math.toDegrees(time * 0.12));
        prismM.postTranslate(cx, cy);
        prismSweep.setLocalMatrix(prismM);
        prismPaint.setShader(prismSweep);
        boolean glowOn = AudioInfo.glowEnabled(getContext());
        float boost = !glowOn ? 1f : (hiResTier == AudioInfo.TIER_MASTER ? 1.55f : (hiResTier == AudioInfo.TIER_BLUE ? 1.25f : (hiResTier == AudioInfo.TIER_GOLD ? 1.12f : 1f)));
        prismPaint.setAlpha(Math.min(255, (int) ((lightArt ? 40 : 56) * boost * (IMMERSIVE ? 1.35f : 1f))));
        c.drawRect(rect, prismPaint);
        // 3-condition / Bit-Perfect Master exclusive: smooth animated luxury royal velvet + champagne-gold aurora wash
        if (masterBgP > 0.01f) {
            float mp = Ui.clamp(masterBgP, 0f, 1f);
            float driftX = (float) Math.cos(time * 0.22) * w * 0.14f;
            float driftY = (float) Math.sin(time * 0.18) * h * 0.10f;
            // 1) Deep luxury sapphire -> royal amethyst -> warm obsidian-gold velvet wash (clearly visible!)
            prismPaint.setBlendMode(null);
            prismPaint.setShader(new LinearGradient(rect.left + driftX, rect.top, rect.right - driftX, rect.bottom,
                    new int[]{Ui.alpha(0xFF0A1238, 0.72f * mp), Ui.alpha(0xFF2E1254, 0.68f * mp), Ui.alpha(0xFF3E260C, 0.64f * mp)},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            prismPaint.setAlpha(255);
            c.drawRect(rect, prismPaint);
            // 2) Flowing champagne-gold & sapphire aurora radial blooms (Screen blend)
            prismPaint.setBlendMode(android.graphics.BlendMode.SCREEN);
            prismPaint.setShader(new RadialGradient(rect.left + w * 0.78f + driftX * 0.6f, rect.top + h * 0.20f + driftY,
                    Math.max(w, h) * 0.65f,
                    new int[]{Ui.alpha(0xFFFFD56B, 0.44f * mp), Ui.alpha(0xFFA855F7, 0.24f * mp), 0x00000000},
                    new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(rect, prismPaint);
            prismPaint.setShader(new RadialGradient(rect.left + w * 0.18f - driftX * 0.5f, rect.top + h * 0.78f - driftY,
                    Math.max(w, h) * 0.62f,
                    new int[]{Ui.alpha(0xFF38BDF8, 0.36f * mp), Ui.alpha(0xFF7B61FF, 0.22f * mp), 0x00000000},
                    new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(rect, prismPaint);
        }
        // 2) three dispersed beams leaving the "prism" at the upper left
        float ox = rect.left - w * 0.1f, oy = rect.top + h * 0.22f;
        float len = (float) Math.hypot(w, h) * 1.3f;
        for (int i = 0; i < (shafts ? 3 : 0); i++) {
            double ang = Math.toRadians(14 + i * 13 + 6 * Math.sin(time * 0.21 + i * 1.7));
            float spread = (float) Math.toRadians(5.5 + 1.5 * Math.sin(time * 0.33 + i));
            float ex1 = ox + (float) Math.cos(ang - spread) * len, ey1 = oy + (float) Math.sin(ang - spread) * len;
            float ex2 = ox + (float) Math.cos(ang + spread) * len, ey2 = oy + (float) Math.sin(ang + spread) * len;
            Path beam = new Path();
            beam.moveTo(ox, oy);
            beam.lineTo(ex1, ey1);
            beam.lineTo(ex2, ey2);
            beam.close();
            // colour runs across the beam (red edge → violet edge), fading out along its length
            float mx = (ex1 + ex2) / 2f, my = (ey1 + ey2) / 2f;
            prismPaint.setShader(new LinearGradient(ex1, ey1, ex2, ey2, SPECTRUM, null, Shader.TileMode.CLAMP));
            prismPaint.setAlpha((int) ((lightArt ? 36 : 54) * (0.75f + 0.25f * (float) Math.sin(time * 0.5 + i * 2.1))));
            c.save();
            c.clipPath(beam);
            Paint fade = prismPaint;
            c.drawRect(rect, fade);
            c.restore();
            beam.reset();
        }
        prismPaint.setShader(null);
        prismPaint.setBlendMode(null);
    }

    // ---------------------------------------------------------------- state
    /**
     * The next song is asked for once per song while the player is shown (Spotify's queue; Player.queue keeps the answer
     * for the song), so a swipe or ⏭ knows which cover comes in instead of showing a placeholder.
     */
    private void knowNextSong() {
        if (getVisibility() != VISIBLE || Player.track == null) return;
        prefetchNeighbors();
        prefetchNextLyrics();
        if (Player.local() || UnifiedPlaylist.isActive() || !Spotify.loggedIn()) return;
        if (Player.neighbor(1) != null) return;
        Player.queue(o -> { prefetchNeighbors(); prefetchNextLyrics(); });
    }

    /**
     * (User 2026-12-01: "전부 캐시해서 다음에는 잘되게") The next song's lyrics, translation and pronunciation are looked
     * up while this one plays (one lookup, kept in the lyrics cache), so they are there when it starts.
     */
    private void prefetchNextLyrics() {
        Player.Track n = Player.neighbor(1);
        if (n != null) Lyrics.prefetch(n);
    }

    /**
     * (User 2026-12-01: the mirror came back seconds after a song change.) The songs either side's full-size covers are
     * decoded ahead, so on ⏭ / ⏮ / a swipe / the song's end the new cover and its mirror are there at once instead of the
     * 120px thumbnail, which has no mirror, until the artwork arrives.
     */
    private void prefetchNeighbors() {
        // (user 12-03 20:41, recordings of quick skips: "블러 늦게 생성 일부": the song after next had nothing made when
        // ⏭ came before the next one's builds were done; it is made ahead too)
        Player.Track n1 = Player.neighbor(1);
        for (int dir : new int[]{1, -1, 2}) {
            Player.Track n = dir == 1 ? n1 : Player.neighbor(dir);
            if (n == null || n.art == null) continue;
            if (dir == 2 && (n1 == null || java.util.Objects.equals(n.id, n1.id) || (Player.track != null && java.util.Objects.equals(n.id, Player.track.id)))) continue;
            boolean nextOne = dir > 0;
            Img.load(n.art, b -> {
                if (b == null || getVisibility() != VISIBLE) return;
                // (user 2026-12-01, "미러 반응속도": the covers before and after this one get their mirrors now, so ⏭ / ⏮
                // finds them ready and the new cover comes in with its mirror; this used to build the old kind of
                // mirror, not drawn any more, on the same thread as the ones that are)
                // (user 12-03 14:13, a recording: the extension under the new cover came ~2s after it; the next song's is
                // made now, while this one plays, where this player shows extensions)
                if (nextOne && fillOnCover) CoverFill.get(getContext(), b, 0, FILL_34_U, null, () -> {});
                if (IMMERSIVE) {
                    java.util.Set<Bitmap> ahead = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
                    ahead.addAll(immAhead);
                    ahead.retainAll(imm.keySet());
                    ahead.add(b);
                    immAhead = ahead;
                    immMirrorsReady(b);
                    // (its background too: the change waits for it as for the mirrors, and it was made only then)
                    fxState(b);
                    return;
                }
                // (the next song's page, as a swipe or ⏭ brings it in, is built now rather than when it starts to move)
                if (nextOne && fullBleed && swipeX == 0f && !swipeHold) incomingMirrors(b);
            });
        }
    }

    private void onTrack() {
        Player.Track t = Player.track;
        if (t == null) return;
        knowNextSong();
        // another song: the cover (of the new song) is shown again at once
        if ((flipK > 0f || flipTo > 0f) && !java.util.Objects.equals(t.id, flipTrackId)) flipBack(false);
        reloadNowLine();
        if ((wideInfoK > 0.001f || panel == PANEL_INFO || panel2 == PANEL_INFO) && wideInfo != null) wideInfo.bind(t, false);
        // (another song: its title waits for its cover, see showTrackText)
        boolean another = artTrackId != null && !java.util.Objects.equals(t.id, artTrackId);
        if (another && getVisibility() == VISIBLE && openP > 0.5f) {
            if (!java.util.Objects.equals(textHeldFor, t.id)) { textHeldFor = t.id; removeCallbacks(textLate); postDelayed(textLate, TEXT_WAIT_MS); }
        } else if (!swapHeld || !another) {
            // (user 12-03 20:41, recordings of quick skips, "곡정보 가져오는게 느린": this song's cover came first (made
            // ahead), and its title waited behind a hold kept for the song before, up to 1.5 s; its cover is shown, so is
            // its title)
            showTrackText();
        }
        infoTitle.setText(t.name);
        infoArtist.setText(t.artist);
        syncStrip();
        // (the full-size cover when it is in memory, decoded ahead for the songs either side: prefetchNeighbors; else the
        // thumbnail until it loads)
        Bitmap full = Img.cached(t.art);
        Bitmap small = Img.cached(t.artSmall);
        if (artBmp == null || t.art == null || !t.art.equals(artUrl)) {
            if (full != null) {
                artIsFull = true;
                setArt(full);
            } else if (small != null) {
                // (device music uses the same picture for both)
                artIsFull = t.art != null && t.art.equals(t.artSmall);
                setArt(small);
            } else if (t.art == null && t.artSmall == null) {
                // (mirror directive 2026-12-01: a song with no artwork shows the default picture, not the last song's)
                artIsFull = true;
                setArt(noArt());
            }
        }
        final String u = t.art;
        artUrl = u;
        artTries = 0;
        loadArt(u);
        if (panel == 1 || panel2 == 1 || (fullBleed && panel == 2 && pageUnder == 1)) loadLyrics();
        if (panel2 == 2) loadQueue();
        if (panel == 2) {
            // (U1 5.3: the song info follows the song while it is up)
            if (fullBleed && sheetInfo) songInfo.bind(t, false); else loadQueue();
        }
    }

    /** Tries made at the current cover (see {@link #loadArt}). */
    private int artTries;
    static final int ART_RETRIES = 4;

    /**
     * The cover at {@code u}. User 2026-12-03 (screenshot: the note placeholder stayed, the cover never came): a download
     * that failed once was never tried again; it is tried again a few times, further apart each time, while that cover
     * is still the one wanted.
     */
    private void loadArt(String u) {
        Img.load(u, b -> {
            if (u == null || !u.equals(artUrl)) return;
            if (b == null) {
                if (artTries < ART_RETRIES) {
                    long wait = 1500L << artTries++;
                    postDelayed(() -> { if (u.equals(artUrl)) loadArt(u); }, wait);
                }
                return;
            }
            artIsFull = true;
            setArt(b);
            lightArt = !Img.isDark(b);
            invalidate();
        });
    }

    private int[] currentPalette() {
        if (palMix < 1f) {
            palMix = Ui.clamp((SystemClock.uptimeMillis() - palStart) / (float) PAL_BLEND_MS, 0f, 1f);
            if (palMix < 1f) { postInvalidateDelayed(16); if (infoCard != null) infoCard.postInvalidateDelayed(16); }
        }
        int[] p = new int[4];
        for (int i = 0; i < 4; i++) p[i] = Ui.mix(palFrom[i], pal[i], palMix);
        return p;
    }

    // ---- artwork swap when the song changes: old cover sinks back and fades, new one settles in ----
    private Bitmap prevBmp;
    private final Paint prevPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private float swap = 1f;
    private ValueAnimator swapAnim;
    private String artTrackId, prevArtSong;

    /**
     * How much of the cover of {@code song} is on screen now (0: none): a mirror, wash or backdrop is drawn with exactly
     * its own song's cover, so a song change never shows the new cover over the old song's mirror or background, however
     * late a build or however fast the songs change (mirror directive 2026-12-01, 6 and 8).
     */
    private float coverShare(String song) {
        boolean fading = prevBmp != null && swap < 1f;
        if (java.util.Objects.equals(song, artTrackId)) return fading ? swap : 1f;
        if (fading && java.util.Objects.equals(song, prevArtSong)) return 1f - swap;
        return 0f;
    }

    private void setArt(Bitmap b) {
        String id = Player.track == null ? null : Player.track.id;
        boolean newSong = artBmp != null && id != null && !id.equals(artTrackId);
        boolean fade = newSong && getVisibility() == VISIBLE && openP > 0.5f;
        if (fade) {
            // (while a change waits for its mirrors, the cover shown is still the one before it)
            if (!swapHeld) {
                prevBmp = artBmp;
                prevArtSong = artTrackId;
                prevPaint.setShader(artPaint.getShader());
            }
            if (swapAnim != null) swapAnim.cancel();
            swap = 0f;
            swapHeld = true;
            swapHeldAt = android.os.SystemClock.uptimeMillis();
        }
        artTrackId = id;
        Bitmap old = artBmp;
        artBmp = b;
        fillOnCover = false;
        if (b != fillLateFor) fillLateFor = null;
        // stage 3 shows the whole cover in a slot of its shape: a picture of another shape needs new slots
        if (wide && aspectOf(old) != aspectOf(b)) content.requestLayout();
        artPaint.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        // (user 12-03 14:13, a recording: the plateau took the new song's colours half a second before the cover changed,
        // while the change waited for its mirrors; held with it, the colours change as the cover does)
        if (b != old) { if (swapHeld) palFor = b; else { palFor = null; takePalette(b); } }
        invalidate();
        updateReflection();
        if (fade) {
            // the new cover's mirrors are built now (off the UI thread); its cross-fade starts once they are there, so
            // cover, wash, band and mirror change together and no draw builds anything (new slots first: after layout)
            removeCallbacks(swapTimeout);
            postDelayed(swapTimeout, SWAP_WAIT_MS);
            if (!content.isLayoutRequested()) swapWhenReady();
        }
        // (no change held (not shown, or the first cover): the title that waited for this cover comes with it)
        // (the playing song's cover is shown: its title too, whichever song the hold was kept for)
        if (!swapHeld && textHeldFor != null) showTrackText();
    }


    /**
     * The cover's colours for the plateau's glow, the glass wash and the backgrounds. User 12-03 ("플래토 컬러 곡별 생성
     * 맞아? 다 똑같은데"): the blend to a new palette only moved on in the plain gradient background, which the immersive
     * player never draws, so every cover kept the default palette; and a cover shown from memory never took its colours.
     * Every cover set takes its palette, blended in by an animator of its own.
     */
    private void takePalette(Bitmap b) {
        palFrom = currentPalette();
        pal = Img.palette(b);
        // (user 2026-12-02: every glass panel carries a wash of the cover's colours)
        Glass.setWash(pal);
        if (main != null && main.dock != null) main.dock.invalidate();
        // (by the clock, read as it is drawn: no animator of its own on the UI thread's frames)
        palStart = SystemClock.uptimeMillis();
        palMix = 0f;
        invalidate();
        // (user 12-03 12:43, "플래토 컬러 이거 지금 재생곡에 적용 안되고 다음 곡으로 넘어가는데": the plateau is a view of its
        // own whose drawing is kept; the player's redraw left it with the colours it last drew, so it showed the song
        // before's until something else redrew it; it is redrawn with the new colours, and on through the blend)
        if (infoCard != null) infoCard.invalidate();
    }

    private long palStart;
    static final long PAL_BLEND_MS = 600;

    /** A tap at {@code x, y} is on the cover: in stage 3 anywhere in the left half (cover, wash, band, reflection, gap). */
    private boolean coverHit(float x, float y) {
        return art.contains(x, y) || (wide && panel != 0 && sideK > 0.999f && colRect.contains(x, y));
    }

    private static Bitmap noArt;

    /** The picture of a song without artwork: a dark grey square with a note, one for all such songs. */
    static Bitmap noArt() {
        if (noArt != null && !noArt.isRecycled()) return noArt;
        int n = 480;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, n, n, 0xFF3A3D44, 0xFF1C1E22, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, n, n, p);
        p.setShader(null);
        p.setColor(0x66FFFFFF);
        p.setTextSize(n * 0.34f);
        p.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText("\u266A", n / 2f, n / 2f - (fm.ascent + fm.descent) / 2f, p);
        noArt = b;
        return b;
    }

    /** Width / height of {@code b} in hundredths (1 = square, also for none). */
    private static int aspectOf(Bitmap b) {
        return b == null || b.isRecycled() || b.getHeight() <= 0 ? 100 : Math.round(100f * b.getWidth() / b.getHeight());
    }

    private void drawCover(Canvas c, Bitmap bmp, Paint paint, float scale, float alpha, float radius) {
        float cx = art.centerX(), cy = art.centerY();
        tmp.set(cx - art.width() / 2f * scale, cy - art.height() / 2f * scale, cx + art.width() / 2f * scale, cy + art.height() / 2f * scale);
        float s = Math.max(tmp.width() / bmp.getWidth(), tmp.height() / bmp.getHeight());
        artM.setScale(s, s);
        // centre-crop: a slot that is not square shows the middle of the picture (square slots draw as before)
        artM.postTranslate(tmp.left + (tmp.width() - bmp.getWidth() * s) / 2f, tmp.top + (tmp.height() - bmp.getHeight() * s) / 2f);
        paint.getShader().setLocalMatrix(artM);
        paint.setAlpha((int) (255 * alpha));
        c.drawRoundRect(tmp, radius * scale, radius * scale, paint);
        paint.setAlpha(255);
    }

    /** The text each faded label is going to (the latest song's), read when its fade lands. */
    private final java.util.Map<TextView, String> fadeTo = new java.util.HashMap<>();
    private final java.util.Map<TextView, Long> fadeAt = new java.util.HashMap<>();

    /** A fade is under way on {@code v} (one cancelled elsewhere is forgotten after a second). */
    private boolean fadingLabel(TextView v) {
        Long at = fadeAt.get(v);
        if (at == null || SystemClock.uptimeMillis() - at > 1000L) { fadeTo.remove(v); fadeAt.remove(v); return false; }
        return true;
    }

    private void crossfade(TextView v, String s) {
        if (s == null) return;
        // (user 2026-12-01, a recording of quick skips: the title of one song over the artist of another. A fade that
        // landed late wrote the song it started for over a newer one set meanwhile; now every fade lands on the latest)
        if (fadingLabel(v)) { fadeTo.put(v, s); return; }
        if (s.contentEquals(v.getText())) return;
        // (not over the lyrics page's hidden controls: they would come back with the new song's title)
        if (getVisibility() != VISIBLE || openP < 0.5f || (fullBleed && chromeK < 1f)) { v.setText(s); v.setSelected(true); return; }
        fadeTo.put(v, s);
        fadeAt.put(v, SystemClock.uptimeMillis());
        v.animate().alpha(0f).setDuration(120).withEndAction(() -> {
            String to = fadeTo.remove(v);
            fadeAt.remove(v);
            if (to != null) v.setText(to);
            v.setSelected(true);
            v.animate().alpha(1f).setDuration(220).start();
        }).start();
    }

    /** Sets a label at once, unless a fade is taking it somewhere: then that fade lands on this text. */
    private void setLabel(TextView v, String s) {
        if (fadingLabel(v)) { if (s != null) fadeTo.put(v, s); return; }
        v.setText(s);
    }

    /** Foreground colour on the frosted device chip, keeping contrast across light/dark and glassT. */
    private int chipFg() {
        if (fullBleed) return 0xCCFFFFFF;   // a plain label on the phone player (no pill)
        if (Ui.dark) return 0xF2FFFFFF;
        return 0xFF1C1C1E;
    }

    /** Sets up the player's (G, One UI 9.5) look the first time; later calls refresh its colours. */
    void applyStyle() {
        boolean changed = outBtn.getTag() == null;
        outBtn.setTag(Boolean.TRUE);
        outBtn.setVisibility(fullBleed || wide ? VISIBLE : GONE);
        actionPill.setVisibility(fullBleed ? VISIBLE : GONE);   // (the phone strip)
        if (changed) {
            // One UI 9.5: prominent play circle, softer prev/next circles, pill output chip, centred marquee title/artist
            // (user 2026-12-01, "플레이어 버튼 뒤 동그란 배경 삭제": the transport's icons stand on their own, no discs)
            for (Icons.IconView v : new Icons.IconView[]{prev, next, play}) v.setBackground(null);
            // (user 2026-12-01: bigger previous / play / next)
            prev.sizeDp = next.sizeDp = 36;
            play.sizeDp = 44;
            chip.setBackground(null);
            chip.setPadding(Ui.dp(13), Ui.dp(5), Ui.dp(14), Ui.dp(5));
            chip.getChildAt(0).setVisibility(VISIBLE);
            chipText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);
            chipText.setTypeface(Ui.semibold);
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22);
            artist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16.5f);
            artist.setTextColor(ink(0xB3FFFFFF));
            for (TextView tv : new TextView[]{title, artist}) {
                tv.setSingleLine(true);
                tv.setGravity(Gravity.CENTER);
                tv.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
                tv.setMarqueeRepeatLimit(-1);
                tv.setHorizontalFadingEdgeEnabled(true);
                tv.setFadingEdgeLength(Ui.dp(18));
                tv.setSelected(true);
            }
            Player.Track t = Player.track;
            if (t != null) { setLabel(title, t.name); setLabel(artist, t.artist); }
            syncBleedLook();
            content.requestLayout();
        }
        int cfg = chipFg();
        chipIcon.setColor(cfg);
        chipText.setTextColor(cfg);
        chip.invalidate();
        star.setColor(Player.liked ? Ui.ACCENT : ink(0xFFFFFFFF));
        plus.setColor(localLiked() ? Ui.ACCENT : ink(0xFFFFFFFF));
        syncActionButtons(getVisibility() == VISIBLE && openP > 0.5f);
        seek.invalidate();
        if (vol != null) vol.invalidate();
        invalidate();
    }

    /**
     * Synchronizes colors & active backgrounds of the 4 action buttons (lyrics, shuffle, repeat, queue): they sit
     * directly over the dark backdrop with an accent circle when on; on the phone strip ({@link #actionPill}) the
     * lyrics button keeps the strip's palette and the strip draws its highlight.
     */
    private void syncActionButtons(boolean animate) {
        // actionPill is crystal-clear glass over dark blurred album art — always keep icons crisp white regardless of theme
        int pillActiveFg = stripInk(0xFFFFFFFF);
        int pillInactiveFg = stripInk(0xA6FFFFFF);
        int bgActiveTint = Ui.alpha(Ui.ACCENT, 0.34f);
        int bgActiveFg = Ui.mix(Ui.ACCENT, ink(0xFFFFFFFF), 0.45f);
        int bgInactiveFg = ink(0xB8FFFFFF);

        boolean rep = !"off".equals(Player.repeat);
        boolean lyrInPill = fullBleed;   // (the phone strip holds the queue button, U1 4.6)

        // (user 2026-12-02, "반복, 셔플 활성화 구현 방식이 별로야": off, a toned-down grey that hardly shows, shuffle with a
        // slash through it; on, no circle: white (or the accent, PREF_TOGGLE_ACCENT) and a little larger; repeat one has
        // its "1" in the accent)
        boolean accentOn = MainActivity.prefs(getContext()).getBoolean(PREF_TOGGLE_ACCENT, false);
        int onFg = accentOn ? Ui.ACCENT : ink(0xFFFFFFFF), offFg = ink(0x59FFFFFF);
        boolean anim = animate && getVisibility() == VISIBLE;
        shuffleBtn.setBackground(null);
        shuffleBtn.setColor(Player.shuffle ? onFg : offFg);
        shuffleBtn.setOverlay(Player.shuffle ? -1 : Icons.SLASH_MARK, offFg);
        shuffleBtn.setGrow(Player.shuffle ? TOGGLE_ON_GROW : 1f, anim);
        repeatBtn.setBackground(null);
        repeatBtn.setColor(rep ? onFg : offFg);
        repeatBtn.setOverlay("track".equals(Player.repeat) ? Icons.ONE_MARK : -1, onFg);
        repeatBtn.setGrow(rep ? TOGGLE_ON_GROW : 1f, anim);

        if (lyrInPill) {
            lyricsBtn.setColor(panel == 1 || panel2 == 1 ? pillActiveFg : pillInactiveFg);
            lyricsBtn.setBackground(null);
            queueBtn.setColor((panel == 2 || panel2 == 2) && !sheetInfo ? pillActiveFg : pillInactiveFg);
            queueBtn.setBackground(null);
        } else {
            lyricsBtn.setColor(panel == 1 || panel2 == 1 ? bgActiveFg : bgInactiveFg);
            lyricsBtn.setBackground(panel == 1 || panel2 == 1 ? Ui.round(bgActiveTint, 100) : null);
            queueBtn.setColor(panel == 2 || panel2 == 2 ? bgActiveFg : bgInactiveFg);
            queueBtn.setBackground(panel == 2 || panel2 == 2 ? Ui.round(bgActiveTint, 100) : null);
        }

        if (actionPill != null) {
            // (phone strip: only the lyrics button is in it)
            // (U1 4.6: the phone strip's queue button is lit while the sheet shows the queue)
            if (fullBleed) actionPill.updateTargets(false, false, false, panel == 2 && !sheetInfo, animate);
            else actionPill.updateTargets(panel == 1 || panel2 == 1, false, false, panel == 2 || panel2 == 2, animate);
        }
    }

    /** Immediately refreshes the volume bar from AudioManager / Spotify without waiting for the 250ms ticker. */
    void syncVolumeNow() {
        if (vol != null) vol.sync();
    }

    private void onPlayer() {
        applyStyle();
        play.set(Player.playing ? Icons.PAUSE : Icons.PLAY, getVisibility() == VISIBLE);
        star.set(likeIcon(), getVisibility() == VISIBLE);
        syncStrip();
        // (repeat one: the plain arrows, its "1" an overlay in the accent, see syncActionButtons)
        repeatBtn.set(Icons.REPEAT, false);
        syncActionButtons(false);
        // (the heart is gone: ＋ likes, user 2026-12-02)
        star.setVisibility(GONE);
        sheetHidden.remove(star);
        plus.set(plusIcon(), getVisibility() == VISIBLE);
        if (!wide && (mode > 0.01f || sheetK > 0f)) applyMode();
        else if (wide) applyCardControls();
        if (Player.track != null) {
            setLabel(artist, Player.track.artist);
            artist.setTextColor(ink(0xB3FFFFFF));
            infoTitle.setText(Player.track.name);
            infoArtist.setText(Player.track.artist);
            title.setSelected(true);
            artist.setSelected(true);
        }
        setOutputName(Player.outputName(getContext()));
        refreshAudioBadge();
        showTotal = Settings.pref(getContext(), "show_total", false);
        syncArtScale();
        lastElapsedSec = -1L;
        lastRemainSec = -1L;
        if (activeQueueWave != null) activeQueueWave.syncPlaying();
        albumBack.syncPlaying();
        tick();
        ensureTicker();
    }

    /**
     * "Shrink when paused": the cover shrinks a little while paused. Not the full-bleed phone cover, which stays edge to
     * edge with square corners (no inset card).
     */
    private void syncArtScale() {
        // (user 2026-12-01: the paused cover no longer shrinks; the setting is gone)
        artScale.to(1f);
    }

    /** The queue was asked for once to name the song Autoplay brings next. */
    private String nextAskedFor;
    /** The song whose queue could not be fetched: the strip shows what it knows (the song's own cover, "Autoplay"). */
    private String stripNextFailed;

    /** Bottom strip: where the song plays from and how many songs that has. */
    private void syncStrip() {
        Player.Track t = Player.track;
        Player.autoplayLabel = getContext().getString(R.string.np_autoplay);
        String name = Player.contextTitle();
        int n = Player.contextCount();
        // (user 12-03, Cider's bar: past the source, "Next from Autoplay" and the song coming next, its cover and
        // "title · artist"; a playlist shows its own cover, or the list icon where it has none; an album as before)
        String art = t == null ? null : (t.artSmall != null ? t.artSmall : t.art);
        fromArt.placeholderIcon = Icons.NOTE;
        if (Player.leftSource()) {
            org.json.JSONObject nx = Player.nextGuessed();
            if (t != null && t.id != null && !t.id.equals(nextAskedFor) && Player.nextQueued() == null) {
                nextAskedFor = t.id;
                Player.queue(new Spotify.Cb() {
                    @Override public void ok(org.json.JSONObject o) { syncStrip(); }
                    @Override public void err(int code, String message) { stripNextFailed = t.id; syncStrip(); }
                });
            }
            if ((nx == null || nx.optString("name").isEmpty()) && fromName.length() > 0 && t != null
                    && !java.util.Objects.equals(t.id, stripNextFailed)) {
                // (user 12-03 19:38: on a song change the strip showed this song's cover and "Autoplay" for a moment, a
                // note where the cover loads, before the next song came: it keeps what it shows until the next is known)
                return;
            }
            if (nx != null && !nx.optString("name").isEmpty()) {
                org.json.JSONArray ar = nx.optJSONArray("artists");
                String by = ar != null && ar.length() > 0 && ar.optJSONObject(0) != null ? ar.optJSONObject(0).optString("name") : nx.optJSONObject("show") != null ? nx.optJSONObject("show").optString("name") : "";
                name = by.isEmpty() ? nx.optString("name") : nx.optString("name") + " · " + by;
                org.json.JSONObject al = nx.optJSONObject("album");
                org.json.JSONArray im = al != null ? al.optJSONArray("images") : nx.optJSONArray("images");
                if (im != null && im.length() > 0) art = im.optJSONObject(im.length() > 1 ? im.length() - 2 : 0).optString("url", art);
            }
        } else if (Player.sourceIsPlaylist()) {
            String pa = Player.playingSourceArt;
            art = pa == null || pa.isEmpty() ? null : pa;
            if (art == null) fromArt.placeholderIcon = Icons.QUEUE;
        }
        fromArt.setUrl(art);
        fromArt.invalidate();
        boolean relayout = !name.contentEquals(fromName.getText()) || (n > 0) != (fromCount.getVisibility() != GONE);
        fromName.setText(name);
        fromCount.setText(n > 0 ? String.valueOf(n) : "");
        fromCount.setContentDescription(n > 0 ? getResources().getString(R.string.n_tracks, n) : null);
        if (fullBleed) fromCount.setVisibility(n > 0 ? VISIBLE : GONE);
        if (relayout) {
            // (a TextView that does not wrap its content only lays its text out again at its old width on setText and
            // asks for no layout: measured with the same spec it would keep the old width and cut the new name off)
            fromName.requestLayout();
            fromCount.requestLayout();
            content.requestLayout();
        }
    }

    /** Add: the playlists the song can go in, growing out of the button. */
    /** The one ＋: likes the song (when it is not liked yet), then the add menu, which can also take the like back. */
    private void plusTap(View v) {
        Player.Track t = Player.track;
        if (t == null) return;
        // (user 2026-12-02, "그럼 저거 로컬 플레이리스트, 좋아요만 동작하게 하자": the like is the app's own, no Spotify
        // call, for every source; the sheet adds to the app's playlists only; SpotifySync sends both later, in batches)
        if (!localLiked()) { UnifiedPlaylist.toggleLiked(getContext(), t); likeChanged(); }
        addMenu(v);
    }

    private boolean localLiked() { return UnifiedPlaylist.isLiked(getContext(), Player.track); }

    private void likeChanged() {
        plus.set(plusIcon(), getVisibility() == VISIBLE);
        plus.setColor(localLiked() ? Ui.ACCENT : ink(0xFFFFFFFF));
    }

    /** ＋ when the song is not liked (in the app), a check when it is. */
    private int plusIcon() { return localLiked() ? Icons.CHECK : Icons.PLUS; }

    private void addMenu(View v) {
        Player.Track t = Player.track;
        if (t == null) return;
        // (user 2026-12-02, "추가 버튼도 왜 혼자 색 다른지": the same popover as … and the Hi-Res badge, not the bars' frost)
        // (user 2026-12-02, "추천대로": the playlists rise from the bottom as a sheet, like Spotify's)
        GlassMenu.bottomSheet(main, getContext().getString(R.string.pl_add_track), t.name, t.artSmall != null ? t.artSmall : t.art, addEntries(t));
    }

    /** The app's own like (taken back here) and its playlists; SpotifySync sends them to Spotify in batches. */
    private List<GlassMenu.Entry> addEntries(Player.Track t) {
        Context c = getContext();
        List<GlassMenu.Entry> e = new ArrayList<>();
        if (UnifiedPlaylist.isLiked(c, t)) e.add(new GlassMenu.Entry(c.getString(R.string.unlike), Icons.HEART, false, () -> {
            UnifiedPlaylist.toggleLiked(c, t);
            likeChanged();
        }));
        e.add(new GlassMenu.Entry(c.getString(R.string.upl_add_track), Icons.LIST, false, () -> main.addToUnifiedPlaylistDialog(UnifiedPlaylist.Entry.fromTrack(t))));
        return e;
    }

    /** Player-screen setting: show the full length on the right instead of the time left. */
    private boolean showTotal;

    private void tick() {
        Player.Track t = Player.track;
        if (t == null) return;
        // hardware volume keys change the level too: follow it while the player is open
        if (vol != null) vol.sync();
        long pos = Player.position();
        if (!seek.scrubbing) {
            seek.frac = t.duration > 0 ? pos / (float) t.duration : 0f;
            seek.invalidate();
            long elSec = pos / 1000L;
            long remVal = showTotal ? t.duration : Math.max(0L, t.duration - pos);
            long remSec = remVal / 1000L;
            if (elSec != lastElapsedSec) {
                lastElapsedSec = elSec;
                elapsed.setText(Ui.time(pos));
            }
            if (remSec != lastRemainSec) {
                lastRemainSec = remSec;
                remain.setText(showTotal ? Ui.time(t.duration) : "-" + Ui.time(remVal));
            }
        }
        if (panel == 1 || panel2 == 1 || (fullBleed && panel == 2 && pageUnder == 1)) lyrics.setPosition(pos);
        // (kept current on the lyrics page too, so a swipe back to the cover fades in the line sung now, and over the
        // queue sheet, where it is the compact block's top line; it only lays out a line when it changes)
        if (fullBleed || wide) nowLine.setPosition(pos);
        if ((SystemClock.uptimeMillis() / 100) % 20 == 0) refreshAudioBadge();
    }

    /**
     * The output's name: in the output chip (side panel, wide and landscape layouts) and beside the strip's output icon
     * (full-bleed, U1 3.3), where this phone's own speaker shows the icon only.
     */
    /** The output is this phone's own speaker (the phone strip shows only its icon then). */
    private boolean outSpeaker = true;
    private String outRaw = "";

    /** Beside the output icon: the full window's strip only, always the name (the phone strip has it on its top line). */
    private String outShown() { return wide && !fullBleed ? outRaw : fullBleed && stripOneLine ? outDisp() : ""; }
    /**
     * The output's name on the phone's strip: this phone's own speaker is named too (user 2026-12-03 01:02 KST, "연결
     * 없을때는 이 휴대폰이라고 띄워줘").
     */
    private String outDisp() { return fullBleed && outSpeaker ? getContext().getString(R.string.this_phone) : outRaw; }
    /** The phone strip's output name sits this far into the output icon's own padding. */
    static final float STRIP_OUT_INTO_ICON_DP = 6f;
    /** The phone strip has the playlist and the output on one line (both fit): see layoutBleed. */
    private boolean stripOneLine;

    /** The phone strip's top line names the output (not this phone's own speaker): user 2026-12-02. */
    private boolean stripNamesOutput() { return fullBleed && (outSpeaker || !outRaw.isEmpty()); }

    /** The phone strip's top line: the output's name, or "Playing from" on this phone's own speaker. */
    private String stripLabel() { return stripLabelFor(stripOneLine); }
    /** "Playing from", and the output's name after it where it does not fit on the playlist's line. */
    private String stripLabelFor(boolean one) {
        String pf = getContext().getString(Player.leftSource() ? R.string.np_next_autoplay : R.string.np_playing_from);
        return stripNamesOutput() && !one ? pf + " · " + outDisp() : pf;
    }

    /** The phone strip's two lines scroll slowly when too long (user 2026-12-02); the full window's strip folds instead. */
    private void setStripMarquee(boolean on) {
        TextUtils.TruncateAt want = on ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END;
        // (they scroll only while the cover page is up: not behind the lyrics or under the queue sheet)
        if (fromLabel == null || fromName == null) return;   // (applyMode while the views are still being made)
        boolean run = on && panel == 0;
        for (TextView tv : new TextView[]{fromLabel, fromName}) {
            if (tv.getEllipsize() != want) tv.setEllipsize(want);
            if (tv.isSelected() != run) tv.setSelected(run);
        }
    }

    private void setOutputName(String n) {
        chipText.setText(n);
        Context c = getContext();
        boolean speaker = n == null || n.equals(c.getString(R.string.this_phone)) || n.equals(c.getString(R.string.this_device));
        // (full window: the strip names the output always, as the chip it replaced did; user 2026-12-01)
        outRaw = n == null ? "" : n;
        outSpeaker = speaker;
        String shown = outShown();
        if (!shown.contentEquals(outName.getText())) {
            outName.setText(shown);
            outName.requestLayout();
        }
        // (user 12-03 19:38: on the phone's strip the name beside the output icon is shown by its layout (layoutBleed) when
        // it fits on the playlist's line; hidden here on every song change it blinked off and on again)
        int v = (wide && !fullBleed) || (fullBleed && stripOneLine) ? VISIBLE : GONE;
        if (outName.getVisibility() != v && !sheetHidden.contains(outName)) outName.setVisibility(v);
        String lab = stripLabel();
        if (!lab.contentEquals(fromLabel.getText())) {
            fromLabel.setText(lab);
            fromLabel.requestLayout();
        }
    }

    private void refreshAudioBadge() {
        AudioInfo.OutputSpec spec = AudioInfo.current(getContext());
        int tier = AudioInfo.hiResTier(getContext(), spec);
        hiResTier = tier;
        float wantMasterBg = (tier == AudioInfo.TIER_MASTER && AudioInfo.glowEnabled(getContext())) ? 1f : 0f;
        if (Math.abs(wantMasterBg - masterBgP) > 0.01f && (masterBgAnim == null || !masterBgAnim.isRunning())) {
            if (getVisibility() == VISIBLE && openP > 0.5f) {
                masterBgAnim = Ui.animate(masterBgP, wantMasterBg, 750, Ui.ONEUI_SINE_80, a -> {
                    masterBgP = (float) a.getAnimatedValue();
                    invalidate();
                });
            } else {
                masterBgP = wantMasterBg;
            }
        }
        chipIcon.set(AudioInfo.deviceIcon(spec), false);
        outBtn.set(AudioInfo.deviceIcon(spec), false);
        // (user 2026-12-02, "음질 말인데 파일 음질 보여줘. 코덱이랑": the song's own codec and quality where they are
        // known (SourceQuality); the output's only where they are not)
        SourceQuality.Q sq = SourceQuality.of(getContext(), Player.track);
        String[] steps = sq != null ? SourceQuality.steps(sq) : badgeSteps(spec, tier);
        // (user 2026-12-02, "bpm도 코덱 옆에 표시. 블루투스 코덱은 지워": the earbuds' codec (withLink, "· SSC") is no longer
        // on the line; where the song's own quality is not known and the output is Bluetooth, the line holds no codec)
        if (sq == null && spec != null && spec.isBt) steps = new String[]{""};
        // (the song's tempo next to its codec, TrackBpm: tags for files, Deezer for streams; hidden when not known)
        Player.Track bt = Player.track;
        String bpm = bt != null ? TrackBpm.label(TrackBpm.cached(bt.id)) : null;
        if (bpm == null && bt != null) {
            final String forId = bt.id;
            TrackBpm.request(getContext(), bt, () -> { if (Player.track != null && forId.equals(Player.track.id)) refreshAudioBadge(); });
        }
        steps = withBpm(steps, bpm);
        boolean rb = MainActivity.prefs(getContext()).getBoolean(PREF_BADGE_RAINBOW, false);
        if (rb != audioBadge.rainbow) { audioBadge.rainbow = rb; audioBadge.invalidate(); }
        String label = steps[0];
        boolean show = !label.isEmpty();
        boolean changed = !label.equals(lastBadgeLabel) || tier != lastBadgeTier;
        lastBadgeLabel = label;
        lastBadgeTier = tier;
        if (changed) {
            audioBadge.update(steps, tier);
            if (!GlassMenu.isSourceHidden(audioBadge)) {
                audioBadge.setVisibility(show ? VISIBLE : GONE);
            }
            if (show) content.requestLayout();
        }
    }

    /** The quality text in moving rainbow letters whatever the quality (off by default). */
    static final String PREF_BADGE_RAINBOW = "badge_rainbow";
    /** The live line's room: three 22sp rows, or two and a two-row 15sp translation, whichever is taller. */
    static float NOW_LINE_ROOM_SP() { return Math.max(Ui.sp(22) * 1.3f * 3f, Ui.sp(22) * 1.3f * 2f + Ui.sp(15) * 1.3f * 2f); }
    /** Shuffle / repeat when on: the accent colour instead of white (user 2026-12-02, the alternative). */
    static final String PREF_TOGGLE_ACCENT = "toggle_accent";
    /** Shuffle / repeat grow this much when on. */
    static final float TOGGLE_ON_GROW = 1.12f;

    /** The rainbow setting changed: the badge redraws in its new look. */
    void badgeLookChanged() {
        audioBadge.rainbow = MainActivity.prefs(getContext()).getBoolean(PREF_BADGE_RAINBOW, false);
        audioBadge.invalidate();
    }

    /**
     * The badge's steps with the Bluetooth link's codec added (user 2026-12-02): after the song's quality the codec and,
     * where the link reports them, its bits / rate ("AAC 256kbps 44.1kHz → SSC (est.)"); on the output's own steps the
     * guessed codec is marked. {@code est}: the guess's mark, e.g. "(est.)".
     */
    /**
     * The badge's steps with the song's tempo after the quality ("AAC 256kbps 44.1kHz · 128 BPM"), longest first; the
     * steps without it come last so the quality alone still fits a narrow card. {@code bpm} null: unchanged.
     */
    static String[] withBpm(String[] steps, String bpm) {
        if (bpm == null || bpm.isEmpty()) return steps;
        java.util.ArrayList<String> r = new java.util.ArrayList<>();
        boolean any = false;
        for (String st : steps) if (st != null && !st.isEmpty()) { r.add(st + LINK_SEP + bpm); any = true; }
        if (!any) return new String[]{bpm};
        for (String st : steps) if (st != null && !st.isEmpty()) r.add(st);
        return r.toArray(new String[0]);
    }

    /** Between the song's quality and the link's codec (user 2026-12-02: a middle dot, not an arrow). */
    static final String LINK_SEP = " · ";
    static String[] withLink(String[] steps, boolean songKnown, AudioInfo.OutputSpec spec, String est) {
        if (spec == null || !spec.isBt || spec.codec == null || spec.codec.isEmpty()) return steps;
        String mark = spec.codecGuess && est != null && !est.isEmpty() ? " " + est : "";
        if (!songKnown) {
            if (!spec.codecGuess) return steps;
            String[] r = steps.clone();
            for (int i = 0; i < r.length; i++) {
                if (r[i] == null) continue;
                if (r[i].contains(spec.codec)) r[i] = r[i].replace(spec.codec, spec.codec + mark);
                else if (r[i].isEmpty() || r[i].equals("Bluetooth")) r[i] = spec.codec + mark;
            }
            return r;
        }
        String rate = spec.bits > 0 && spec.khz > 0 ? spec.bits + "bit/" + spec.khzText() : spec.khz > 0 ? spec.khzText() : "";
        String song = steps[0] == null ? "" : steps[0];
        if (song.isEmpty()) return steps;
        String full = song + LINK_SEP + spec.codec + (rate.isEmpty() ? "" : " " + rate) + mark;
        String mid = song + LINK_SEP + spec.codec + mark;
        return new String[]{full, mid, song};
    }

    /**
     * The quality badge's text, longest first (U1 3.3): the whole label (grade, codec, bits / rate), then grade and
     * bits / rate, then the grade alone. The badge shows the longest that fits its room, never an ellipsis.
     */
    static String[] badgeSteps(AudioInfo.OutputSpec spec, int tier) {
        String fmt = spec.formatLine();
        String shortFmt = fmt.replace(" · ", " ").replace(" / ", "/").replace("USB Bit-Perfect", "USB BP");
        // bits / rate only (the codec dropped)
        String rate = "";
        if (spec.bits > 0 && spec.khz > 0) rate = spec.bits + "bit/" + spec.khzText();
        else if (spec.bits > 0) rate = spec.bits + "bit";
        else if (spec.khz > 0) rate = spec.khzText();
        if (fmt.isEmpty()) rate = "";
        String grade;
        if (tier == AudioInfo.TIER_MASTER) grade = "MASTER";
        else if (tier == AudioInfo.TIER_BLUE) grade = "HI-RES+";
        else if (tier == AudioInfo.TIER_GOLD) grade = "HI-RES";
        else grade = null;
        if (grade != null) {
            if (shortFmt.isEmpty()) {
                String only = tier == AudioInfo.TIER_MASTER ? "HI-RES MASTER" : grade + " · NPU";
                // (user 2026-12-01, "비트레이트 표시도 사라지고": an ordinary output under NPU assist kept only the grade;
                // its bits / rate stay beside it as they did with the assist off)
                String plainRate = spec.bits > 0 && spec.khz > 0 ? spec.bits + "bit/" + spec.khzText() : spec.khz > 0 ? spec.khzText() : "";
                if (!plainRate.isEmpty()) return new String[]{only + " · " + plainRate, grade + " · " + plainRate, grade};
                return new String[]{only, only, grade};
            }
            String mid = rate.isEmpty() ? grade : grade + " · " + rate;
            return new String[]{grade + " · " + shortFmt, mid, grade};
        }
        if (!shortFmt.isEmpty()) {
            String mid = rate.isEmpty() ? shortFmt : rate;
            return new String[]{shortFmt, mid, mid};
        }
        // (user 2026-12-01: with Bit-Perfect Assist off the player showed nothing about the sound; the output's
        // bits / rate are shown whatever the device, as long as they are known)
        String plain = spec.bits > 0 && spec.khz > 0 ? spec.bits + "bit/" + spec.khzText() : spec.khz > 0 ? spec.khzText() : "";
        // (user 2026-12-02, "음질표기 자꾸 실종됨": the plateau always has its badge; where the system reports no bits / rate
        // (Bluetooth earbuds often do not), it names the kind of output, which is known, instead of going away)
        if (plain.isEmpty()) plain = spec.isBt ? "Bluetooth" : spec.isUsbDac ? "USB" : spec.isWired ? "Wired" : "";
        return new String[]{plain, plain, plain};
    }

    /**
     * Inline glass sheet on tapping the codec/Hi-Res badge (user 2026-12-01, "그거 누르면 Eq랑 잡다한 설정 나오고"): what the
     * output really is, then the sound settings gathered in one place: equalizer, bit-perfect USB output (with a USB DAC),
     * the Hi-Res glow, and the sound page for the rest. The NPU "Bit-Perfect Assist" and its profiles are gone.
     */
    private void audioInfoSheet(View v) {
        Context c = getContext();
        AudioInfo.OutputSpec spec = AudioInfo.current(c);
        int tier = AudioInfo.hiResTier(c, spec);
        String dev = spec.deviceName.isEmpty() ? c.getString(R.string.this_device) : spec.deviceName;
        String fmt = spec.formatLine();
        String sheetTitle = dev;

        List<GlassMenu.Entry> e = new ArrayList<>();
        // (user 2026-12-02, "소리 설정도 좀 자세하게 넣기": the song's own quality, the output, the phone's mixer and the
        // media volume as read, then the output switcher and the sound settings)
        {
            Player.Track t = Player.track;
            SourceQuality.Q q = SourceQuality.of(c, t);
            String song;
            if (q != null) {
                String[] st = SourceQuality.steps(q);
                song = c.getString(R.string.snd_song_fmt, st[0] + " · " + c.getString("file".equals(q.basis) ? R.string.snd_song_file : R.string.snd_song_web));
            } else if (t != null && LocalMusic.isLocal(t)) song = c.getString(R.string.snd_song_reading);
            else song = c.getString(R.string.snd_song_unknown);
            e.add(new GlassMenu.Entry(song, Icons.WAVE, false, () -> {}));
            String kind = spec.isBt ? c.getString(R.string.snd_kind_bt) : spec.isUsbDac ? c.getString(R.string.snd_kind_usb)
                    : spec.isWired ? c.getString(R.string.snd_kind_wired) : c.getString(R.string.snd_kind_speaker);
            String out = kind;
            if (spec.codec != null && !spec.codec.isEmpty() && !spec.codec.equals(kind)) out += " · " + c.getString(R.string.snd_codec_fmt, spec.codec);
            if (spec.bits > 0 && spec.khz > 0f && (spec.isBt || spec.isUsbDac)) out += " · " + spec.bits + "bit/" + spec.khzText();
            e.add(new GlassMenu.Entry(c.getString(R.string.snd_output_fmt, out), AudioInfo.deviceIcon(spec), false, () -> {}));
            android.media.AudioManager am = (android.media.AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                try {
                    String sr = am.getProperty(android.media.AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
                    String fb = am.getProperty(android.media.AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);
                    if (sr != null && fb != null) {
                        e.add(new GlassMenu.Entry(c.getString(R.string.snd_mixer_fmt, SourceQuality.khzText(Integer.parseInt(sr) / 1000f), Integer.parseInt(fb)),
                                Icons.SLIDERS, false, () -> {}));
                    }
                } catch (Throwable ignored) {}
                int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
                if (max > 0) {
                    int pct = Math.round(100f * am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) / max);
                    e.add(new GlassMenu.Entry(c.getString(R.string.snd_volume_fmt, pct), Icons.WAVE, false, () -> {}));
                }
            }
        }
        int tierRes = tier == AudioInfo.TIER_MASTER ? R.string.hires_master
                : (tier == AudioInfo.TIER_BLUE ? R.string.hires_blue
                : (tier == AudioInfo.TIER_GOLD ? R.string.hires_active : R.string.hires_none));
        e.add(new GlassMenu.Entry(c.getString(tierRes), Icons.WAVE, tier > AudioInfo.TIER_NONE, () -> {}));

        // (user 2026-12-03: the phone's own equalizer; no entry when the phone has none)
        if (Eq.available(c)) e.add(new GlassMenu.Entry(c.getString(R.string.eq_title), Icons.SLIDERS, false, () -> { close(); Eq.open(main); }));
        e.add(new GlassMenu.Entry(c.getString(R.string.snd_switch_output), AudioInfo.deviceIcon(spec), false, () -> {
            try {
                if (Build.VERSION.SDK_INT >= 34 && android.media.MediaRouter2.getInstance(c).showSystemOutputSwitcher()) return;
            } catch (Throwable ignored) {}
            try { main.startActivity(new android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (Throwable ignored) {}
        }));
        e.add(new GlassMenu.Entry(c.getString(R.string.snd_system), Icons.SETTINGS, false, () -> {
            try { main.startActivity(new android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)); } catch (Throwable ignored) {}
        }));
        e.add(new GlassMenu.Entry(c.getString(R.string.sound_more), Icons.SETTINGS, false, () -> {
            close();
            main.push(new Settings.BitPerfectAssistPage(main));
        }));
        GlassMenu.sheet(main, anchorOf(v), sheetTitle, e, v);
    }

    // ---------------------------------------------------------------- self test (Settings > Debug)
    /** Self test: the panel shown (0 cover, 1 lyrics, 2 queue, 3 song info). */
    int selfTestPanelShown() { return panel; }
    /** CI's frame trace: where the lyrics are drawn. */
    String ciLyricsDrawn() {
        float[] t = content.lyricsText();
        return "text=" + Math.round(t[0]) + ".." + Math.round(t[1]) + " sungY=" + Math.round(t[2]) + " a=" + Math.round(t[3] * 100) + " | " + content.ciLyricsDrawn();
    }
    /** {@link Content#lyricsText} (tests). */
    float[] lyricsText() { return content.lyricsText(); }

    /** Self test: shows a panel as its button would (0 cover, 1 lyrics, 2 queue, 3 song info). */
    void selfTestPanel(int p) { setPanel(p); }

    /**
     * CI screenshots: a pane opened the way its button or swipe opens it (user 12-03, "곡정보. 대기열은 다 버그나있고": the
     * shots set the pane number straight, which on a phone-style player put an empty song info page up (it is the sheet
     * there) and on the full window an unbound, empty song info pane). 0 closes them all.
     */
    void ciPanel(int p) {
        if (p == 0) { dropPane2Now(); if (fullBleed && panel == 2) { sheetInfo = false; setPanel(pageUnder); } if (panel != 0) setPanel(0); return; }
        if (p == PANEL_INFO) {
            if (wide) { showWideInfo(true); return; }
            if (fullBleed) { sheetInfo = true; if (panel != 2) setPanel(2); else showSheetContent(); }
            return;
        }
        if (p == 2 && fullBleed) { sheetInfo = false; if (panel != 2) setPanel(2); else showSheetContent(); return; }
        if (fullBleed && panel == 2) { sheetInfo = false; setPanel(pageUnder); }
        if (panel != p) setPanel(p);
    }

    /** CI screenshots: a pane's button pressed on the tablet's full window with a pane open (the second pane, see pickPane). */
    void ciPickPane(int p) { if (!pickPane(p)) ciPanel(p); }

    /** CI: the cover as drawn (the original picture, not its extension or mirror) and the plateau, in window pixels. */
    String ciArtAndCard() {
        int[] o = new int[2];
        content.getLocationInWindow(o);
        String r = "art=" + Math.round(artBig.left + o[0]) + "," + Math.round(artBig.top + o[1]) + "," + Math.round(artBig.right + o[0]) + "," + Math.round(artBig.bottom + o[1]);
        if (infoCard != null && infoCard.getVisibility() == VISIBLE && infoCard.getWidth() > 0) {
            int[] c = new int[2];
            infoCard.getLocationInWindow(c);
            r += " card=" + c[0] + "," + c[1] + "," + (c[0] + infoCard.getWidth()) + "," + (c[1] + infoCard.getHeight());
        }
        return r;
    }

    /**
     * CI (12-05, the 0.20.0 ↔ Siren Next comparison): where the things a finger presses are now, in screen pixels,
     * name=l,t,r,b for every one that is shown, so both apps are driven by real touches at the places they report.
     */
    String ciRects() {
        StringBuilder sb = new StringBuilder();
        ciRect(sb, "plateau", infoCard); ciRect(sb, "title", title); ciRect(sb, "artist", artist); ciRect(sb, "plus", plus);
        ciRect(sb, "like", star); ciRect(sb, "more", more); ciRect(sb, "seek", seek); ciRect(sb, "quality", audioBadge);
        ciRect(sb, "device", chip); ciRect(sb, "prev", prev); ciRect(sb, "play", play); ciRect(sb, "next", next);
        ciRect(sb, "shuffle", shuffleBtn); ciRect(sb, "repeat", repeatBtn); ciRect(sb, "preview", nowLine);
        ciRect(sb, "strip", actionPill); ciRect(sb, "wstrip", wideStrip); ciRect(sb, "strip_out", outBtn);
        ciRect(sb, "strip_art", fromArt); ciRect(sb, "strip_name", fromName); ciRect(sb, "queue_btn", queueBtn);
        ciRect(sb, "lyrics_btn", lyricsBtn); ciRect(sb, "lyrics", lyrics); ciRect(sb, "raised", miniPlate);
        ciRect(sb, "collapse_btn", modeSide); ciRect(sb, "info_handle", wideHandle);
        int[] o = new int[2];
        content.getLocationOnScreen(o);
        sb.append("cover=").append(Math.round(artBig.left + o[0])).append(',').append(Math.round(artBig.top + o[1])).append(',')
            .append(Math.round(artBig.right + o[0])).append(',').append(Math.round(artBig.bottom + o[1])).append(' ');
        if (lyrics != null && lyrics.isShown()) {
            lyrics.getLocationOnScreen(o);
            String[] names = {"chip_Sing", "chip_Aa", "chip_start", "chip_queue"};
            RectF[] rs = {lyrics.singRect, lyrics.setRect, lyrics.startRect, lyrics.queueRect};
            for (int i = 0; i < rs.length; i++) {
                if (rs[i].isEmpty()) continue;
                sb.append(names[i]).append('=').append(Math.round(rs[i].left + o[0])).append(',').append(Math.round(rs[i].top + o[1])).append(',')
                    .append(Math.round(rs[i].right + o[0])).append(',').append(Math.round(rs[i].bottom + o[1])).append(' ');
            }
        }
        return sb.toString();
    }

    private static void ciRect(StringBuilder sb, String name, View v) {
        if (v == null || !v.isShown() || v.getWidth() <= 0 || v.getAlpha() < 0.05f) return;
        int[] o = new int[2];
        v.getLocationOnScreen(o);
        sb.append(name).append('=').append(o[0]).append(',').append(o[1]).append(',')
            .append(o[0] + Math.round(v.getWidth() * v.getScaleX())).append(',').append(o[1] + Math.round(v.getHeight() * v.getScaleY())).append(' ');
    }

    /** CI: the pane shown (3: the song info, as the sheet too), and the tablet's second one. */
    String ciPanes() { return (fullBleed && panel == 2 && sheetInfo ? PANEL_INFO : panel) + (panel2 != 0 ? "+" + panel2 : ""); }

    /** CI screenshots ({@link CiHooks}, CI builds only): Sing on or off, as its button would. */
    void ciSing(boolean on) { if (lyrics.singOn() != on) lyrics.toggleSing(); }

    /**
     * Self test: where the cover, the plateau (the glass card) and the quality badge are now (window pixels) and the
     * layout's state, so a report can check the rules (plateau as wide as the cover, mirror, badge) on the device.
     */
    org.json.JSONObject selfTestLayout() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            int[] cl = new int[2];
            content.getLocationInWindow(cl);
            o.put("art", box(art.left + cl[0], art.top + cl[1], art.right + cl[0], art.bottom + cl[1]));
            o.put("column", box(cl[0], cl[1], cl[0] + content.getWidth(), cl[1] + content.getHeight()));
            int[] kl = new int[2];
            infoCard.getLocationInWindow(kl);
            o.put("plateau", box(kl[0], kl[1], kl[0] + infoCard.getWidth(), kl[1] + infoCard.getHeight()));
            o.put("plateauShown", infoCard.isShown() && infoCard.getAlpha() > 0.5f);
            // (the "Playing from" strip and the wide player's half, for the strip's rule: user 2026-12-02 "재생바 오른쪽으로
            // 붙이기", a whole-window preview's strip goes to the right column when a pane opens)
            int[] sl = new int[2];
            wideStrip.getLocationInWindow(sl);
            o.put("strip", box(sl[0], sl[1], sl[0] + wideStrip.getWidth(), sl[1] + wideStrip.getHeight()));
            o.put("stripShown", wideStrip.isShown() && wideStrip.getAlpha() > 0.5f);
            o.put("previewStrip", box(wideStripRect.left + cl[0], wideStripRect.top + cl[1], wideStripRect.right + cl[0], wideStripRect.bottom + cl[1]));
            o.put("half", (double) (cl[0] + stageHalf));
            o.put("badgeShown", audioBadge.isShown() && audioBadge.getAlpha() > 0.5f);
            o.put("badgeText", audioBadge.text);
            o.put("badgeFull", audioBadge.steps[0]);
            o.put("reflA", reflA);
            o.put("wide", wide).put("twoCol", twoCol).put("fullBleed", fullBleed).put("side", side).put("stageCard", stageCard);
            o.put("panel", panel).put("mode", mode).put("open", openP);
            o.put("density", Ui.density);
        } catch (Exception ignored) {}
        return o;
    }

    private static org.json.JSONArray box(float l, float t, float r, float b) {
        org.json.JSONArray a = new org.json.JSONArray();
        try { a.put(Math.round(l)).put(Math.round(t)).put(Math.round(r)).put(Math.round(b)); } catch (Exception ignored) {}
        return a;
    }

    // ---------------------------------------------------------------- panels
    private void setPanel(int p) {
        // (the tablet's second pane: everything closing takes it too; the one it shows asked for as the first moves over)
        if (p == 0 && panel2 != 0) closePane2();
        else if (p != 0 && p == panel2) dropPane2Now();
        int old = panel;
        if (old == PANEL_INFO && p != PANEL_INFO && wideInfo != null && wideInfoK <= 0.001f) {
            // (the song info pane leaves with the slide back: it fades, then goes)
            final View wi = wideInfo;
            wi.animate().alpha(0f).setDuration(200).withEndAction(() -> { if (panel != PANEL_INFO && wideInfoK <= 0.001f) wi.setVisibility(GONE); }).start();
        }
        lineEntry = false;
        // (the song info pane comes in the same way)
        lyricsFade = p == 1 || p == PANEL_INFO || ((old == 1 || old == PANEL_INFO) && p == 0);
        // (full-bleed: the queue is the sheet over the page under it)
        if (fullBleed && (p == 2 || old == 2)) { setSheetPanel(p, old); return; }
        panel = p;
        if (old != p) foldOpened = false;
        // (only the lyrics page hides its controls; only the cover page turns over to the album)
        if (p != 1) resetChrome();
        // (the lyrics page, or the cover page coming back from it: the one look's controls follow that page change)
        if (p == 1) oneLyricsPage = true; else if (p != 0) oneLyricsPage = false;
        if (p != 0) { flipBack(false); resetSwipe(); }
        // (stage 3 has a reflection, stage 2 none)
        updateReflection();
        syncActionButtons(getVisibility() == VISIBLE && openP > 0.5f);
        syncLyricsDoor();
        if (p == 1) loadLyrics();
        if (p == 2) loadQueue();
        if (p != 0) updatePanelVisibility();
        if (wide) {
            mode = 0f;
            boolean slide = (old == 0) != (p == 0);
            if (slide && isOpen() && openP > 0.95f) {
                // the centred cover + controls glide to the left as the pane comes in (and back to the centre)
                float to = p == 0 ? 0f : 1f;
                // (lyrics → cover: they fold back into the line under the cover, the way they came out of it)
                lineEntry = old == 1 && p == 0 && nowLine.hasContent() && Settings.pref(getContext(), "lyrics", true);
                if (sideAnim != null) sideAnim.cancel();
                sideAnim = Ui.animate(WIDE_INLINE ? inlineK : sideK, to, 520, Ui.EMPHASIZED, a -> {
                    if (WIDE_INLINE) inlineK = (float) a.getAnimatedValue(); else sideK = (float) a.getAnimatedValue();
                    applyMode();
                    content.requestLayout();
                });
                sideAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                    boolean canceled;
                    @Override public void onAnimationCancel(android.animation.Animator a) { canceled = true; }
                    @Override public void onAnimationEnd(android.animation.Animator a) {
                        if (canceled) return;
                        updatePanelVisibility();   // (kept on screen while it slid away)
                        applyMode();
                    }
                });
                applyMode();
                return;
            }
            // opening onto a pane, or switching panes: no slide, the right pane cross-fades between lyrics and the queue
            if (sideAnim != null) sideAnim.cancel();
            setPaneK(p != 0);
            content.requestLayout();
            updatePanelVisibility();
            panelHost.setAlpha(0f);
            panelHost.animate().alpha(p == 0 ? 0f : 1f).setDuration(260).start();
            applyMode();
            return;
        }
        float to = p == 0 ? 0f : 1f;
        if (modeAnim != null) modeAnim.cancel();
        if (old != 0 && p != 0 && old != p) {
            panelHost.setAlpha(0f);
            panelHost.animate().alpha(1f).setDuration(220).start();
            return;
        }
        // (user 2026-12-01: the phone's cover <-> lyrics change is a plain page slide, not the cover shrinking into the corner)
        pageWasLyrics = old == 1;
        // (user 12-03, "가사 화면 이제 배경은 공통인데 다른창으로 넘어가는듯한 애니메이션 필요한지?" → "ㄱㄱ": the background
        // is the same on both, so no page slide: it stays put, the cover glides into the title row's thumbnail and the
        // lyrics come in where they are, and back)
        if (fullBleed && PAGE_SLIDE && slidePage(to)) return;
        plainModeChange(to);
    }

    /** The phone's cover ↔ lyrics change as a page slide (off: in place, user 12-03). */
    static boolean PAGE_SLIDE = false;

    /** The cover ↔ lyrics change without a copy of the page: the mode glides (also when a copy fails or is late). */
    private void plainModeChange(float to) {
        if (modeAnim != null) modeAnim.cancel();
        modeAnim = Ui.animate(mode, to, 520, Ui.EMPHASIZED, a -> { mode = (float) a.getAnimatedValue(); applyMode(); });
        modeAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (panel == 0) updatePanelVisibility();
            }
        });
    }

    /** The page copy asked for and not answered yet (0: none); a late answer is dropped, see copyForSlide. */
    private int slideCopyReq;
    /** How long a page copy may take before the change goes ahead without it (ms). */
    static final long SLIDE_COPY_WAIT_MS = 200;

    /** The page as it looked when a slide began (null: no slide); it slides out as the new page slides in. */
    private Bitmap slideSnap;
    private float slideT = 1f;
    /** 1: the new page comes in from the right (to the lyrics), -1: from the left (back to the cover). */
    private int slideDir = 1;
    private ValueAnimator slideAnim;

    /**
     * Full-bleed cover <-> lyrics as a page slide: the screen as it is now is copied, the new page is laid out at once,
     * and the two slide sideways together. False when no copy can be taken (then the usual change runs).
     */
    private boolean slidePage(float to) {
        if (!isAttachedToWindow() || getWidth() <= 0 || getHeight() <= 0 || openP < 0.95f) return false;
        android.view.Window w = main.getWindow();
        if (w == null) return false;
        int[] at = new int[2];
        getLocationInWindow(at);
        Bitmap b;
        try {
            b = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        } catch (Throwable oom) {
            return false;
        }
        final int dir = to > mode ? 1 : -1;
        // (closing from the lyrics: the sung line is left out of the copy, the player draws it on its way back to the
        // preview line; the copy is taken a frame later, once the lyrics have drawn without it)
        boolean hideLine = dir < 0 && panel == 0 && pageWasLyrics && Settings.pref(getContext(), "lyrics", true) && lyrics.canShare();
        if (hideLine) {
            lyrics.setUnfold(1f, true);
            // (user 2026-12-02 screen recording, "가사 애니메이션 추가 조정": the sung line was gone for half a second before
            // the page jumped back; one frame's wait, and the usual glide when the copy fails or is late)
            postOnAnimation(() -> {
                if (copyForSlide(w, b, to, dir)) return;
                // (no copy: the usual change, as when slidePage says no)
                lyrics.setUnfold(1f, false);
                if ((to > 0.5f) != (panel != 0)) return;
                plainModeChange(to);
            });
            return true;
        }
        return copyForSlide(w, b, to, dir);
    }

    private boolean copyForSlide(android.view.Window w, Bitmap b, float to, int dir) {
        int[] at = new int[2];
        getLocationInWindow(at);
        final int req = ++slideCopyReq == 0 ? ++slideCopyReq : slideCopyReq;
        try {
            android.view.PixelCopy.request(w, new android.graphics.Rect(at[0], at[1], at[0] + getWidth(), at[1] + getHeight()), b, res -> {
                // (too late: the change went ahead without the copy)
                if (slideCopyReq != req) { b.recycle(); return; }
                slideCopyReq = 0;
                // (the page asked for changed again while the copy was taken: that change has its own way)
                if ((to > 0.5f) != (panel != 0) || !fullBleed) { b.recycle(); lyrics.setUnfold(1f, false); return; }
                if (res != android.view.PixelCopy.SUCCESS || !isAttachedToWindow()) {
                    b.recycle();
                    lyrics.setUnfold(1f, false);
                    plainModeChange(to);
                    return;
                }
                startSlide(b, to, dir);
            }, getHandler());
        } catch (Throwable t) {
            slideCopyReq = 0;
            b.recycle();
            return false;
        }
        postDelayed(() -> {
            if (slideCopyReq != req) return;
            slideCopyReq = 0;
            lyrics.setUnfold(1f, false);
            if ((to > 0.5f) != (panel != 0) || !fullBleed) return;
            plainModeChange(to);
        }, SLIDE_COPY_WAIT_MS);
        return true;
    }

    // ---- the shared lyric line (user 2026-12-01, "가사 펼치는 애니메이션 아직도 많이 아쉬운데. 이거 cider 재 참조"): the
    // preview line under the cover does not fade out while the lyrics fade in somewhere else; it is the sung line of the
    // lyrics, travelling and growing from its place to its row in the lyrics (and back), and the other lines unfold
    // out of it around it (LyricsView.unfold)

    /** 0 (the preview's place) .. 1 (its row in the lyrics); below 0: no shared line now. */
    private float shareK = -1f;
    /** Ends of the way, fixed when one of them is not laid out any more (the phone's page change): x, y, scale. */
    private final float[] shareA = new float[3], shareB = new float[3];
    private boolean shareAFixed, shareBFixed;
    /** The song the shared line belongs to: another song ends the shared line at once (spec 8, track guard). The
     * song's id, not the lyrics object: opening the lyrics loads them again for the same song. */
    private String shareTrack;
    private final int[] shareLoc = new int[2], shareLoc2 = new int[2];

    /** Where the preview line's text starts (x, y in this view) and its size against the lyrics'; false: nothing shown. */
    private boolean previewTextAt(float[] out) {
        StaticLayout l = nowLine.cur;
        if (l == null || nowLine.text == null || nowLine.getWidth() <= 0) return false;
        getLocationInWindow(shareLoc);
        nowLine.getLocationInWindow(shareLoc2);
        float ty = nowLine.getTranslationY();
        out[0] = shareLoc2[0] - shareLoc[0] + l.getLineLeft(0);
        out[1] = shareLoc2[1] - shareLoc[1] - ty + nowLine.getHeight() - nowLine.drawnHeight();
        out[2] = l.getPaint().getTextSize() / Math.max(1f, lyrics.lineTextSize());
        return true;
    }

    /** Where the lyrics' sung line rests (x, y in this view, scale 1.03 about its middle); false: not laid out. */
    private boolean lyricsSlotAt(float[] out) {
        if (Float.isNaN(lyrics.slotY) || lyrics.getWidth() <= 0) return false;
        getLocationInWindow(shareLoc);
        lyrics.getLocationInWindow(shareLoc2);
        float k = 1.03f;
        out[0] = shareLoc2[0] - shareLoc[0] + lyrics.slotX();
        out[1] = shareLoc2[1] - shareLoc[1] + lyrics.slotY - lyrics.lineTextSize() * 0.6f * (k - 1f);
        out[2] = k;
        return true;
    }

    /** Starts the shared line: {@code fixA} / {@code fixB} take that end as it is now and keep it. */
    private boolean beginShare(boolean fixA, boolean fixB) {
        if (!Settings.pref(getContext(), "lyrics", true) || !lyrics.canShare()) { shareK = -1f; return false; }
        shareAFixed = fixA && previewTextAt(shareA);
        shareBFixed = fixB && lyricsSlotAt(shareB);
        if ((fixA && !shareAFixed) || (fixB && !shareBFixed)) { shareK = -1f; return false; }
        shareK = 0f;
        shareTrack = Player.track == null ? null : Player.track.id;
        return true;
    }

    private void endShare() {
        if (shareK < 0f) return;
        shareK = -1f;
        lyrics.setUnfold(1f, false);
        applyMode();
        invalidate();
    }

    private void drawSharedLine(Canvas c) {
        if (shareK < 0f) return;
        if (!java.util.Objects.equals(shareTrack, Player.track == null ? null : Player.track.id)) { post(this::endShare); return; }
        if (!shareAFixed && !previewTextAt(shareA)) return;
        if (!shareBFixed && !lyricsSlotAt(shareB)) return;
        // (not while the lyrics still draw it themselves: one frame showed the sung line twice, a little apart)
        if (!lyrics.sharing) return;
        float k = Ui.clamp(shareK, 0f, 1f);
        float x = Ui.lerp(shareA[0], shareB[0], k), y = Ui.lerp(shareA[1], shareB[1], k), sc = Ui.lerp(shareA[2], shareB[2], k);
        lyrics.drawShared(c, x, y, sc, nowLine.getWidth());
        if (k > 0f && k < 1f) postInvalidateOnAnimation();
    }

    /** The lyrics are unfolding out of the preview line or folding back into it now. */
    private boolean lyricsChanging() {
        return shareK >= 0f || (slideAnim != null && slideAnim.isRunning()) || (sideAnim != null && sideAnim.isRunning());
    }

    /** The shared line's way between the preview and the lyrics. */
    static final long SHARE_MS = 420;

    /** The cover ↔ lyrics change grows out of / folds into the live lyric line instead of sliding (user 2026-12-01). */
    private boolean slideExpand;
    private final RectF expandFrom = new RectF(), expandCur = new RectF();
    private final android.graphics.Path expandPath = new android.graphics.Path();

    private boolean pageWasLyrics;

    private void startSlide(Bitmap snap, float to, int dir) {
        if (slideAnim != null) slideAnim.cancel();
        if (slideSnap != null) slideSnap.recycle();
        slideSnap = snap;
        slideDir = dir;
        // (cover ↔ lyrics: from the live lyric line; the line's room when it is empty, the title row's otherwise)
        slideExpand = panel == 1 || (to < 0.5f && pageWasLyrics);
        if (slideExpand) {
            if (nowLineRect.width() > 1f && nowLineRect.height() > 1f) expandFrom.set(nowLineRect);
            else expandFrom.set(Ui.dpf(24), titleBigY - Ui.dpf(8), getWidth() - Ui.dpf(24), titleBigY + Ui.dpf(56));
            // (only the line's last rows: where the sung line is)
            float rowH = Ui.sp(22) * 1.3f;
            if (expandFrom.height() > rowH * 1.6f) expandFrom.top = expandFrom.bottom - rowH * 1.6f;
            // (the shared line: opening, the preview's place is taken now, before the page changes; closing, the lyrics'
            // row is taken now and the preview's is followed as the cover page lays out)
            if (panel == 1) beginShare(true, false); else beginShare(false, true);
            if (shareK >= 0f && panel != 1) shareK = 1f;
            if (shareK < 0f) lyrics.setUnfold(1f, false);
        } else {
            shareK = -1f;
            lyrics.setUnfold(1f, false);
        }
        mode = to;
        applyMode();
        if (panel == 0) updatePanelVisibility();
        if (slideExpand && panel == 1) lyrics.settle();
        slideT = 0f;
        if (shareK >= 0f) lyrics.setUnfold(dir > 0 ? 0f : 1f, true);
        // (user 2026-12-01, the lyrics expand spec: the whole change 350–450 ms, the same way both ways)
        slideAnim = Ui.animate(0f, 1f, slideExpand ? SHARE_MS : 380, Ui.EMPHASIZED, a -> {
            slideT = (float) a.getAnimatedValue();
            if (shareK >= 0f) {
                shareK = slideDir > 0 ? slideT : 1f - slideT;
                lyrics.setUnfold(shareK, true);
            }
            invalidate();
        });
        slideAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { endSlide(); }
            @Override public void onAnimationCancel(android.animation.Animator a) { endSlide(); }
        });
        invalidate();
    }

    private void endSlide() {
        slideT = 1f;
        // (the lyrics stay where the opening window showed them: no catching up once it is open)
        if (slideExpand && panel == 1) lyrics.settle();
        slideExpand = false;
        endShare();
        if (slideSnap != null) { slideSnap.recycle(); slideSnap = null; }
        invalidate();
    }

    /**
     * Full-bleed: {@code p} = 2 raises the queue sheet over the page shown now (which stays under it, {@link #pageUnder});
     * another {@code p} lowers it onto that page, turning to it first if it is not the one under the sheet (the lyrics
     * button in the sheet's header, the live line). The spring takes the sheet from where it is (a released drag has set
     * its speed).
     */
    private void setSheetPanel(int p, int old) {
        boolean anim = getVisibility() == VISIBLE && openP > 0.5f;
        if (p == 2) {
            if (old != 2) pageUnder = old;
            panel = 2;
            // (the cover is the cover again under the sheet; the controls are all there while it is up)
            resetChrome();
            flipBack(false);
            resetSwipe();
            // (a drag that raised it loaded its content already)
            if (old != 2 && sheetK <= 0.001f && !sheetDragging) showSheetContent();
            updateReflection();
            syncActionButtons(anim);
            updatePanelVisibility();
            animateSheet(1f);
            return;
        }
        int from = pageUnder;
        panel = p;
        pageUnder = p;
        if (p != 1) resetChrome();
        updateReflection();
        syncActionButtons(anim);
        if (p == 1 && from != 1) loadLyrics();
        updatePanelVisibility();
        if (p != from) {
            // another page than the one under the sheet: it turns as the sheet goes down
            if (modeAnim != null) modeAnim.cancel();
            if (p == 1) panelHost.setAlpha(1f);
            modeAnim = Ui.animate(mode, p == 0 ? 0f : 1f, 520, Ui.EMPHASIZED, a -> { mode = (float) a.getAnimatedValue(); applyMode(); });
            modeAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    if (panel == 0) updatePanelVisibility();
                }
            });
        }
        animateSheet(0f);
    }

    /** The window size changed: lay out again, and "this phone" / "this device" follows the new width. */
    void screenChanged() {
        setOutputName(Player.outputName(getContext()));
        post(this::syncLyricsDoor);
        resetChrome();
        flipBack(false);
        resetSwipe();
        // (an open queue sheet stays open in the new window, a moving one settles at once; laid out for it below)
        if (fullBleed) holdSheet(panel == 2 ? 1f : 0f);
        // (still shown while closing: the inset close() took away stays away)
        if (isOpen()) {
            boolean tablet = tabletWindow();
            if (side && !tablet) {
                // folded (or a tablet turned upright): the full-screen player
                side = false;
                // (user 2026-12-01: unfolded again from the cover screen's player, the player stays whole on the big
                // screen; only a tablet turned back on its side gets its side panel back as before)
                sideOnWide = Ui.screenW / Ui.density >= ScreenClass.WIDE_MIN_W_DP;
                main.setPlayerInset(0);
            } else if (!side && tablet && sideOnWide) {
                side = true;
                sideOnWide = false;
            }
            if (side) main.setPlayerInset(sideInset(((View) getParent()).getWidth()));
            finishStage();
            main.onPlayerProgress(openP * fullK);
        }
        requestLayout();
    }

    /**
     * Fold / unfold while the player is open: the lyrics or queue panel stays up in the other layout. The two-pane
     * layout shows it in the right pane (mode 0), the one-column layout in its panel mode (mode 1).
     */
    private void keepPanelAcrossLayouts() {
        if (modeAnim != null) modeAnim.cancel();
        paging = false;
        // (full-bleed: the queue is the sheet, up over the page under it)
        mode = !wide && panel != 0 ? (fullBleed && panel == 2 ? pageUnder : 1f) : 0f;
        holdSheet(fullBleed && panel == 2 ? 1f : 0f);
        // two-pane: with no pane open the cover and controls sit centred (not beside an empty half), else on the left
        if (sideAnim != null) sideAnim.cancel();
        setPaneK(panel != 0);
        panelHost.setTranslationX(0f);
        panelHost.animate().cancel();
        updatePanelVisibility();
        if (wide) panelHost.setAlpha(panel == 0 ? 0f : 1f);
        resetChrome();
        flipBack(false);
        resetSwipe();
        applyMode();
        content.requestLayout();
    }

    private void updatePanelVisibility() {
        applyFlip();
        boolean fb = fullBleed;
        // (full-bleed: the queue is in the sheet; the pane holds the page under it)
        int page = fb && panel == 2 ? pageUnder : panel;
        nowLine.sync();
        panelHost.setVisibility(page == 0 ? INVISIBLE : VISIBLE);
        lyrics.setVisibility(page == 1 || panel2 == 1 ? VISIBLE : GONE);
        queueScroll.setVisibility(fb ? (sheetInfo ? GONE : VISIBLE) : panel == 2 || panel2 == 2 ? VISIBLE : GONE);
        songInfo.setVisibility(fb && sheetInfo ? VISIBLE : GONE);
        pane2Host.setVisibility(panel2 != 0 ? VISIBLE : INVISIBLE);
        if (WIDE_INFO_PANE && wideInfo != null && wideInfoK <= 0.001f) {
            if (wide && (panel == PANEL_INFO || panel2 == PANEL_INFO)) placeWideInfo();
            else if (wideInfo.getVisibility() != GONE) wideInfo.setVisibility(GONE);
        }
        if (fb) {
            int bv = sheetK > 0.001f || sheetDragging ? VISIBLE : INVISIBLE;
            if (sheetBody.getVisibility() != bv) sheetBody.setVisibility(bv);
        }
    }

    private void loadLyrics() {
        lyrics.set(null, getContext().getString(R.string.loading));   // cached lyrics replace this synchronously
        if (!Settings.pref(getContext(), "lyrics", true)) { lyrics.set(null, getContext().getString(R.string.lyrics_off)); return; }
        final Player.Track t = Player.track;
        Lyrics.fetch(t, r -> {
            // compare by id: the player replaces the Track object for the same song (state pushes), which
            // dropped the result and left the pane on "loading" for good
            Player.Track now = Player.track;
            if (now == null || t == null || !java.util.Objects.equals(t.id, now.id)) return;
            lyrics.set(Lyrics.forDisplay(getContext(), t.id, r), getContext().getString(R.string.no_lyrics));
            tick();
        });
    }

    private QueueWaveView activeQueueWave;

    /** Live animated 4-bar white equalizer shown at the right edge of the currently playing queue row. */
    static final class QueueWaveView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private boolean running;
        private final Runnable frame = new Runnable() {
            @Override public void run() {
                if (!running || !isAttachedToWindow()) { running = false; return; }
                invalidate();
                if (Player.playing) postDelayed(this, 33);
                else running = false;
            }
        };

        QueueWaveView(Context c) {
            super(c);
            p.setColor(0xFFFFFFFF);
        }

        void syncPlaying() {
            if (Player.playing && isAttachedToWindow()) {
                if (!running) {
                    running = true;
                    removeCallbacks(frame);
                    post(frame);
                }
            } else {
                running = false;
                removeCallbacks(frame);
                invalidate();
            }
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            syncPlaying();
        }

        @Override protected void onDetachedFromWindow() {
            running = false;
            removeCallbacks(frame);
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            int bars = 4;
            float bw = Ui.dpf(2.4f);
            float gap = Ui.dpf(2.2f);
            float totalW = bars * bw + (bars - 1) * gap;
            float x0 = (w - totalW) * 0.5f;
            float maxH = Math.min(h * 0.72f, Ui.dpf(15f));
            float minH = Ui.dpf(3.2f);
            float cy = h * 0.5f;
            double t = SystemClock.uptimeMillis() / 1000.0;
            float[] freqs = {5.4f, 7.1f, 6.2f, 4.9f};
            float[] phases = {0.0f, 1.4f, 2.7f, 0.8f};
            float[] idle = {0.32f, 0.55f, 0.42f, 0.28f};
            p.setColor(Player.playing ? 0xFFFFFFFF : 0xB8FFFFFF);
            for (int i = 0; i < bars; i++) {
                float k = Player.playing
                        ? (0.5f + 0.5f * (float) Math.sin(t * freqs[i] + phases[i]) * (0.78f + 0.22f * (float) Math.cos(t * 2.3 + i)))
                        : idle[i];
                float bh = minH + (maxH - minH) * Ui.clamp(k, 0f, 1f);
                float bx = x0 + i * (bw + gap);
                r.set(bx, cy - bh * 0.5f, bx + bw, cy + bh * 0.5f);
                c.drawRoundRect(r, bw * 0.5f, bw * 0.5f, p);
            }
        }
    }

    private View queueRow(Context c, String name, String artist, String art, boolean isCurrent) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
        Img.ArtView a = new Img.ArtView(c, 7);
        a.setUrl(art);
        r.addView(a, new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(44)));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(12), 0, Ui.dp(8), 0);
        col.addView(Ui.text(c, name, 15, isCurrent ? Ui.bold : Ui.medium, 0xFFFFFFFF), Widgets.MW);
        col.addView(Ui.text(c, artist, 13, isCurrent ? Ui.medium : Ui.regular, isCurrent ? 0xDDFFFFFF : 0x99FFFFFF), Widgets.MW);
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (isCurrent) {
            QueueWaveView wave = new QueueWaveView(c);
            activeQueueWave = wave;
            r.addView(wave, new LinearLayout.LayoutParams(Ui.dp(26), Ui.dp(26)));
        } else {
            r.addView(new Icons.IconView(c, Icons.DRAG, 20, 0x66FFFFFF),
                    new LinearLayout.LayoutParams(Ui.dp(26), Ui.dp(26)));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(16), Ui.dp(2), Ui.dp(16), Ui.dp(2));
        r.setLayoutParams(lp);
        if (isCurrent) {
            android.graphics.drawable.GradientDrawable border = Ui.round(0x1FFFFFFF, 14);
            border.setStroke(Math.max(2, Ui.dp(1.5f)), 0xEEFFFFFF);
            r.setBackground(border);
        }
        return r;
    }

    /** Queue rows are tappable: a soft highlight while pressed, then that song plays (preserving active selection border). */
    static void tapToPlay(View row, boolean isCurrent, Runnable play) {
        if (!isCurrent) {
            row.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x33FFFFFF), null, Ui.round(0xFFFFFFFF, 14)));
        }
        row.setClickable(true);
        row.setOnClickListener(v -> play.run());
    }

    private static boolean sameTrack(Player.Track a, Player.Track b) {
        if (a == null || b == null) return false;
        if (a.uri != null && !a.uri.isEmpty() && a.uri.equals(b.uri)) return true;
        if (a.id != null && !a.id.isEmpty() && a.id.equals(b.id)) return true;
        return a.name != null && a.name.equals(b.name) && a.artist != null && a.artist.equals(b.artist);
    }

    /** A note in the queue list ("Nothing queued", "Couldn't load"): lined up with the toggles and header, 24dp in. */
    private static TextView queueNote(Context c, int res) {
        TextView t = Ui.text(c, c.getString(res), 14, Ui.regular, 0x99FFFFFF);
        t.setSingleLine(false);
        t.setPadding(Ui.dp(24), Ui.dp(10), Ui.dp(24), Ui.dp(10));
        return t;
    }

    /** The queue pane's button over to the lyrics (wide split only; null otherwise). */
    View queueLyricsBtn;

    private void loadQueue() {
        Context c = getContext();
        queueList.removeAllViews();
        // row of wide translucent toggle capsules (shuffle / repeat / autoplay) queue view
        LinearLayout toggles = new LinearLayout(c);
        toggles.setPadding(Ui.dp(24), 0, Ui.dp(24), Ui.dp(14));
        boolean rep = !"off".equals(Player.repeat);
        boolean auto = Settings.pref(c, "autoplay", true);
        int[][] spec = {{Icons.SHUFFLE, Player.shuffle ? 1 : 0}, {"track".equals(Player.repeat) ? Icons.REPEAT_ONE : Icons.REPEAT, rep ? 1 : 0}, {Icons.INFINITY, auto ? 1 : 0}};
        for (int i = 0; i < spec.length; i++) {
            final int which = i;
            Icons.IconView b = new Icons.IconView(c, spec[i][0], 20, spec[i][1] == 1 ? 0xFF1C1C1E : 0xFFFFFFFF);
            b.setBackground(Ui.round(spec[i][1] == 1 ? 0xE6FFFFFF : 0x29FFFFFF, 100));
            b.setOnClickListener(v -> {
                if (which == 0) Player.toggleShuffle();
                else if (which == 1) Player.cycleRepeat();
                else MainActivity.prefs(c).edit().putBoolean("autoplay", !Settings.pref(c, "autoplay", true)).apply();
                loadQueue();
                onPlayer();
            });
            Ui.press(b, Ui.PRESS_ICON);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, Ui.dp(36), 1f);
            if (i > 0) bl.leftMargin = Ui.dp(10);
            toggles.addView(b, bl);
        }
        if (wide && !fullBleed) {
            // (user 2026-12-01, "다음 재생 표시중에는 가사로 넘어가는 버튼 표시": the queue beside the cover has the way over to
            // the lyrics in its row of capsules)
            Icons.IconView lb = new Icons.IconView(c, Icons.LYRICS, 20, 0xFFFFFFFF);
            lb.setBackground(Ui.round(0x29FFFFFF, 100));
            lb.setContentDescription(c.getString(R.string.np_view_lyrics));
            lb.setOnClickListener(v -> { if (panel == 2) setPanel(1); });
            Ui.press(lb, Ui.PRESS_ICON);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(0, Ui.dp(36), 1f);
            ll.leftMargin = Ui.dp(10);
            toggles.addView(lb, ll);
            queueLyricsBtn = lb;
        } else queueLyricsBtn = null;
        queueList.addView(toggles, Widgets.MW);

        // Unified header: "계속 재생" + source subtitle on left, "현재 재생목록으로 이동" pill on right (no separate Now Playing card!)
        Player.Track cur = Player.track;
        LinearLayout headRow = new LinearLayout(c);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.setPadding(Ui.dp(24), Ui.dp(2), Ui.dp(20), Ui.dp(10));
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.VERTICAL);
        head.addView(Ui.text(c, c.getString(R.string.continue_playing), 16.5f, Ui.bold, 0xFFFFFFFF), Widgets.MW);
        String subLabel = (Player.playingSourceTitle != null && !Player.playingSourceTitle.isEmpty())
                ? Player.playingSourceTitle
                : (cur != null && cur.album != null ? cur.album : "");
        if (!subLabel.isEmpty())
            head.addView(Ui.text(c, subLabel, 13, Ui.regular, 0x99FFFFFF), Widgets.MW);
        headRow.addView(head, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (cur != null) {
            boolean isPl = (Player.playingSourceUri != null && Player.playingSourceUri.contains(":playlist:"))
                    || (Player.contextUri != null && Player.contextUri.contains(":playlist:"));
            LinearLayout goBtn = new LinearLayout(c);
            goBtn.setOrientation(LinearLayout.HORIZONTAL);
            goBtn.setGravity(Gravity.CENTER_VERTICAL);
            goBtn.setPadding(Ui.dp(11), Ui.dp(6), Ui.dp(12), Ui.dp(6));
            android.graphics.drawable.GradientDrawable gbg = Ui.round(0x2EFFFFFF, 100);
            goBtn.setBackground(gbg);
            goBtn.addView(new Icons.IconView(c, Icons.PLAYLIST_GO, 14, 0xFFFFFFFF), new LinearLayout.LayoutParams(Ui.dp(16), Ui.dp(16)));
            TextView goTxt = Ui.text(c, c.getString(isPl ? R.string.go_current_playlist : R.string.go_current_album), 12f, Ui.semibold, 0xFFFFFFFF);
            LinearLayout.LayoutParams gtl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gtl.leftMargin = Ui.dp(5);
            goBtn.addView(goTxt, gtl);
            goBtn.setOnClickListener(v -> main.openCurrentPlayingContext());
            Ui.press(goBtn, Ui.PRESS_BUTTON);
            headRow.addView(goBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        queueList.addView(headRow, Widgets.MW);

        if (UnifiedPlaylist.isActive()) {
            List<Player.Track> all = UnifiedPlaylist.fullQueue();
            int curIdx = UnifiedPlaylist.currentIndex();
            if (all.isEmpty()) {
                queueList.addView(queueNote(c, R.string.queue_empty), Widgets.MW);
                return;
            }
            int from = Math.max(0, curIdx + QUEUE_FROM);
            int to = Math.min(all.size(), from + 60);
            if (from >= to) { queueList.addView(queueNote(c, R.string.queue_empty), Widgets.MW); return; }
            for (int i = from; i < to; i++) {
                Player.Track tr = all.get(i);
                final int absIdx = i;
                boolean isCur = (i == curIdx);
                LinearLayout row = (LinearLayout) queueRow(c, tr.name, tr.artist, tr.artSmall != null ? tr.artSmall : tr.art, isCur);
                String src = UnifiedPlaylist.sourceOf(tr);
                View badge = Pages.sourceBadgeView(c, src, true);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22));
                blp.rightMargin = Ui.dp(6);
                row.addView(badge, Math.max(0, row.getChildCount() - 1), blp);
                tapToPlay(row, isCur, () -> { UnifiedPlaylist.jumpTo(absIdx); Spotify.MAIN.postDelayed(this::loadQueue, 80); });
                queueList.addView(row);
            }
            return;
        }
        if (Player.local()) {
            List<Player.Track> all = LocalMusic.fullQueue();
            int curIdx = LocalMusic.currentIndex();
            if (all.isEmpty()) {
                queueList.addView(queueNote(c, R.string.queue_empty), Widgets.MW);
                return;
            }
            int from = Math.max(0, curIdx + QUEUE_FROM);
            int to = Math.min(all.size(), from + 60);
            if (from >= to) { queueList.addView(queueNote(c, R.string.queue_empty), Widgets.MW); return; }
            for (int i = from; i < to; i++) {
                Player.Track tr = all.get(i);
                final int absIdx = i;
                boolean isCur = (i == curIdx);
                View row = queueRow(c, tr.name, tr.artist, tr.artSmall != null ? tr.artSmall : tr.art, isCur);
                tapToPlay(row, isCur, () -> { LocalMusic.jumpTo(absIdx); Spotify.MAIN.postDelayed(this::loadQueue, 80); });
                queueList.addView(row);
            }
            return;
        }
        // Spotify: render immediately from preserved Player.activeQueue if populated so upcoming tracks NEVER disappear on tap!
        if (!Player.activeQueue.isEmpty()) {
            boolean curInActive = false;
            for (Player.Track t : Player.activeQueue) {
                if (sameTrack(t, cur)) { curInActive = true; break; }
            }
            if (curInActive) {
                renderSpotifyQueueList(c, new ArrayList<>(Player.activeQueue));
                return;
            }
        }
        View sp = Widgets.spinner(c, 80);
        queueList.addView(sp);
        Player.queue(new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                queueList.removeView(sp);
                List<Player.Track> merged = new ArrayList<>();
                java.util.HashSet<String> seen = new java.util.HashSet<>();
                Player.Track playing = Player.track;
                JSONObject curObj = o == null ? null : o.optJSONObject("currently_playing");
                Player.Track curItem = curObj != null ? Player.Track.from(curObj) : playing;
                if (curItem != null) {
                    merged.add(curItem);
                    if (curItem.uri != null && !curItem.uri.isEmpty()) seen.add(curItem.uri);
                    if (curItem.id != null && !curItem.id.isEmpty()) seen.add(curItem.id);
                }
                JSONArray q = o == null ? null : o.optJSONArray("queue");
                if (q != null) {
                    for (int i = 0; i < Math.min(35, q.length()); i++) {
                        JSONObject tr = q.optJSONObject(i);
                        if (tr == null) continue;
                        String uri = tr.optString("uri");
                        String id = tr.optString("id");
                        String key = !uri.isEmpty() ? uri : (!id.isEmpty() ? id : (tr.optString("name") + "\0" + Spotify.artists(tr)));
                        if (seen.contains(key) || (!id.isEmpty() && seen.contains(id))) break;
                        seen.add(key);
                        if (!id.isEmpty()) seen.add(id);
                        Player.Track pt = Player.Track.from(tr);
                        if (pt != null) merged.add(pt);
                    }
                }
                if (merged.size() > 1) {
                    Player.setActiveQueue(merged);
                } else if (!Player.activeQueue.isEmpty()) {
                    // Server queue momentarily returned empty right after track switch: keep preserved list!
                    merged = new ArrayList<>(Player.activeQueue);
                }
                if (merged.isEmpty()) {
                    queueList.addView(queueNote(c, R.string.queue_empty), Widgets.MW);
                    return;
                }
                renderSpotifyQueueList(c, merged);
            }
            @Override public void err(int code, String m) {
                queueList.removeView(sp);
                if (!Player.activeQueue.isEmpty()) {
                    renderSpotifyQueueList(c, new ArrayList<>(Player.activeQueue));
                    return;
                }
                queueList.addView(queueNote(c, R.string.load_failed), Widgets.MW);
            }
        });
    }

    /**
     * Songs shown above the one playing in the queue (user 12-03 12:44, "재생목록 펼쳤을때 맨 위부터 나오는거 지금 나오는
     * 노래가 나와야지 그 위에 지난곡 하나는 띄워도 되겠다": the list opened at its top, songs long played first; it starts with
     * the song just before, then the one playing), then 12:46 "시더처럼 하자": like Cider, only the songs to come, from
     * the next one; the one playing is in the player above it). Where the queue starts, from the song playing.
     */
    static final int QUEUE_FROM = 1;

    private void renderSpotifyQueueList(Context c, List<Player.Track> list) {
        Player.Track cur = Player.track;
        int curAt = -1;
        for (int i = 0; i < list.size() && curAt < 0; i++) if (sameTrack(list.get(i), cur)) curAt = i;
        int start = curAt < 0 ? 0 : curAt + QUEUE_FROM;
        if (start >= list.size()) { queueList.addView(queueNote(c, R.string.queue_empty), Widgets.MW); return; }
        for (int i = start; i < list.size(); i++) {
            Player.Track tr = list.get(i);
            final int at = i;
            boolean isCur = sameTrack(tr, cur);
            View r = queueRow(c, tr.name, tr.artist, tr.artSmall != null ? tr.artSmall : tr.art, isCur);
            tapToPlay(r, isCur, () -> {
                Player.playFromActiveQueue(list, at);
                loadQueue();
            });
            queueList.addView(r);
        }
    }

    // ---------------------------------------------------------------- menus
    private RectF anchorOf(View v) {
        float[] o = Glass.abs(v);
        return new RectF(o[0], o[1], o[0] + v.getWidth(), o[1] + v.getHeight());
    }

    private void moreMenu(View v) {
        Context c = getContext();
        List<GlassMenu.Entry> e = new ArrayList<>();
        Player.Track t = Player.track;
        if (t == null) return;
        // (user 2026-12-01: no "Go to album", "Go to artist" or like here: the title / artist and the heart do those)
        // (user 2026-12-02, "추가 버튼은 더보기에서 독립해서": add has its own button on the card now)
        if (!Player.local()) e.add(new GlassMenu.Entry(c.getString(R.string.open_in_spotify), Icons.LINK, false, () -> Player.openInSpotify(t.uri)));
        // (user 2026-12-02 pick: the song's radio, SpotifyRadio)
        if (!Player.local() && t.uri != null && t.uri.startsWith("spotify:track:"))
            e.add(new GlassMenu.Entry(c.getString(R.string.radio_song), Icons.INFINITY, false, () -> { close(); SpotifyRadio.start(main, t.uri, t.name, t.artist == null ? null : t.artist.split(", ")[0]); }));
        // (F1, user 2026-12-01: share the song's link)
        if (LyricsCard.webUrl(t.uri) != null) e.add(new GlassMenu.Entry(c.getString(R.string.share), Icons.LINK, false, () -> LyricsCard.shareLink(main, t.uri, t.name, t.artist)));
        e.add(new GlassMenu.Entry(c.getString(R.string.up_next), Icons.LIST, false, () -> { sheetInfo = false; setPanel(2); }));
        e.add(new GlassMenu.Entry(c.getString(R.string.queue_save), Icons.PLAYLIST_GO, false, main::saveQueueDialog));
        // (F1, user 2026-12-01: sleep timer; its time left beside the title while it runs)
        String sleep = SleepTimer.status(c);
        e.add(new GlassMenu.Entry(sleep == null ? c.getString(R.string.sleep_timer) : c.getString(R.string.sleep_timer) + " · " + sleep,
                Icons.CLOCK, SleepTimer.active(), () -> GlassMenu.sheet(main, anchorOf(v), c.getString(R.string.sleep_timer), GlassMenu.sleepEntries(c, null), v)));
        // (user 2026-12-01 "더보기에서 가사기능 빼야지": the lyrics' own actions are in the lyrics' Aa menu; only linking
        // lyrics by hand stays here while there are no lines, as there is no Aa button then)
        boolean hasLines = lyrics.res != null && lyrics.res.lines != null && !lyrics.res.lines.isEmpty();
        if (!hasLines && t.id != null && Settings.pref(c, "lyrics", true)) {
            e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_hook), Icons.LINK, false, () -> LyricsPick.show(main, t, lyrics.res)));
        }
        if (Eq.available(c)) e.add(new GlassMenu.Entry(c.getString(R.string.eq_title), Icons.WAVE, false, () -> { close(); Eq.open(main); }));
        // (user 2026-12-02, "확장된 앨범인지 아닌지 구분법이 뭐지?" → "ㄱㄱ"/"ㅇㅇ": shown only while the playing cover is drawn
        // extended; it offers making it again or the mirrors for this cover, as in Settings' list)
        Bitmap cov = artBmp;
        if (fillOnCover && cov != null) {
            int fid = CoverFill.coverId(cov);
            e.add(new GlassMenu.Entry(c.getString(R.string.cover_fill_this), Icons.ALBUM, false, () -> {
                List<GlassMenu.Entry> f = new ArrayList<>();
                f.add(new GlassMenu.Entry(c.getString(R.string.cover_fills_redo), Icons.REPEAT, false, () -> {
                    android.widget.Toast.makeText(c, R.string.cover_fills_redoing, android.widget.Toast.LENGTH_SHORT).show();
                    CoverFill.redo(c, fid, new CoverFill.Made() {
                        @Override public void run() {
                            android.widget.Toast.makeText(c, made > 0 ? R.string.cover_fills_redo_done : R.string.cover_fills_redo_failed,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            invalidate();
                        }
                    });
                }));
                f.add(new GlassMenu.Entry(c.getString(R.string.cover_fills_off), Icons.CLOSE, false, () -> {
                    CoverFill.forget(c, fid, true);
                    fillOnCover = false;
                    android.widget.Toast.makeText(c, R.string.cover_fills_off_done, android.widget.Toast.LENGTH_SHORT).show();
                    invalidate();
                }));
                GlassMenu.sheet(main, anchorOf(v), c.getString(R.string.cover_fill_this), f, v);
            }));
        }
        // (user 2026-12-02, Spotify screenshot, "삼점메뉴도 작게 팝업이 아니라 이런식 전체 메뉴로": the song's actions rise
        // from the bottom as a sheet with the song on top, not a small popover at the button)
        GlassMenu.bottomSheet(main, t.name, t.artist, t.artSmall != null ? t.artSmall : t.art, e);
    }

    /** Lyrics card: the lines around the sung one; the picked line and the few after it go on the card. */
    private void shareLyricsMenu(View v, Player.Track t) {
        Context c = getContext();
        Lyrics.Result r = lyrics.res;
        if (r == null || r.lines == null || r.lines.isEmpty()) return;
        List<String> texts = new ArrayList<>();
        for (Lyrics.Line l : r.lines) texts.add(l.text == null ? "" : l.text);
        int at = r.synced ? Math.max(0, Lyrics.lineAt(r, Player.position())) : 0;
        List<GlassMenu.Entry> e = new ArrayList<>();
        for (int i = Math.max(0, at - 2); i < texts.size() && e.size() < 10; i++) {
            String s = texts.get(i).trim();
            if (s.isEmpty()) continue;
            final int from = i;
            e.add(new GlassMenu.Entry(s.length() > 48 ? s.substring(0, 47) + "…" : s, Icons.LYRICS, i == at,
                    () -> LyricsCard.share(main, t.name, t.artist, Img.cached(t.art), LyricsCard.pick(texts, from))));
        }
        if (e.isEmpty()) return;
        // (user 2026-12-02, "추천대로": long lyric lines read better across a bottom sheet)
        GlassMenu.bottomSheet(main, c.getString(R.string.lyrics_share_pick), t.name, t.artSmall != null ? t.artSmall : t.art, e);
    }

    private void lyricsInfo(RectF anchor, Player.Track t) { lyricsInfo(anchor, t, false); }

    /** A web source's diagnostic first line says its lines were used. */
    private static boolean diagUsed(String first) {
        return first != null && (first.startsWith("asked: used") || first.startsWith("asked: lyrics used") || first.startsWith("used:")
                || first.contains("replaced the saved one"));
    }

    /**
     * Where the lyrics came from. (user 2026-12-02 "가사 출처 너무 길게 뜨는데 해결바람") By default one line per source: the
     * sources used, then one line naming those asked without a result; "자세히 보기" shows every source's log (the earlier
     * sheet), and the copy always takes the whole log.
     */
    private void lyricsInfo(RectF anchor, Player.Track t, boolean details) {
        Context c = getContext();
        Lyrics.Result r = lyrics.res;
        if (r == null) return;
        List<String> head = new ArrayList<>();
        // (user 2026-12-02, "가사 출처 블로그인데 안보여줌"): "Web" named by the page's site ("blog.naver.com/someone")
        String site = LyricsWeb.displayName(r);
        String src = r.source == null ? "?" : site == null ? r.source : r.source.replaceFirst("^Web(?= ·|$)", java.util.regex.Matcher.quoteReplacement(site));
        head.add(c.getString(R.string.lyrics_info_lyrics, src));
        String ts = Lyrics.translationSource(r);
        if (ts != null && site != null) ts = ts.replaceFirst("^Web(?= \\+|$)", java.util.regex.Matcher.quoteReplacement(site));
        head.add(c.getString(R.string.lyrics_info_trans, ts == null ? c.getString(R.string.lyrics_info_none) : ts));
        String linked = LyricsPick.describe(c, t);
        if (linked != null) head.add(c.getString(R.string.lyrics_info_pinned, linked));
        List<String> full = new ArrayList<>(head), brief = new ArrayList<>(head), missed = new ArrayList<>();
        String d = Lyrics.namuDiag(t.id);
        // (user 2026-12-01) not "not asked" while the lookup runs, nor for lyrics saved from Namuwiki in an earlier run
        if (Lyrics.namuBusy(t.id)) {
            String l = c.getString(R.string.lyrics_info_namu, c.getString(R.string.lyrics_info_namu_busy));
            full.add(l);
            brief.add(l);
        } else if (d == null && r.source != null && r.source.contains("Namuwiki")) {
            full.add(c.getString(R.string.lyrics_info_namu, c.getString(R.string.lyrics_info_namu_saved)));
            brief.add(c.getString(R.string.lyrics_info_namu, c.getString(R.string.lyrics_info_used_saved)));
        } else if (d == null) {
            full.add(c.getString(R.string.lyrics_info_namu, c.getString(R.string.lyrics_info_not_checked)));
        }
        // each web source: what it answered when it was asked in this run (Namuwiki, the web search, YouTube, the lyric
        // video's Korean lines read off its picture, Genius)
        int[] labels = {R.string.lyrics_info_namu, R.string.lyrics_info_web, R.string.lyrics_info_youtube,
                R.string.lyrics_info_video_ocr, R.string.lyrics_info_genius};
        String[] diags = {Lyrics.namuBusy(t.id) ? null : d, LyricsWeb.diag(t.id), LyricsYouTube.diag(t.id),
                LyricsVideoOcr.diag(t.id), LyricsGenius.diag(t.id)};
        String webLine = null;   // the web search's line: a tap opens the page
        for (int k = 0; k < labels.length; k++) {
            boolean web = labels[k] == R.string.lyrics_info_web;
            if (diags[k] == null) {
                // lyrics saved in an earlier run from a web page: still named before the details
                if (web && site != null && LyricsPick.describe(c, t) == null) {
                    webLine = c.getString(labels[k], c.getString(R.string.lyrics_info_used_saved) + " · " + site);
                    brief.add(webLine);
                    full.add(webLine);
                }
                continue;
            }
            String[] dl = diags[k].split("\n");
            full.add(c.getString(labels[k], dl[0]));
            for (int i = 1; i < dl.length && i < 12; i++) full.add("  " + dl[i]);
            if (diagUsed(dl[0])) {
                String l = c.getString(labels[k], c.getString(R.string.lyrics_info_used) + (web && site != null ? " · " + site : ""));
                if (web && site != null) webLine = l;
                brief.add(l);
            }
            else if (dl[0].startsWith("asked") || dl[0].startsWith("no answer")
                    || (dl[0].startsWith("not asked") && dl[0].contains("when last")))   // (a miss remembered from before)
                missed.add(c.getString(labels[k], "").replaceAll("[:：]\\s*$", "").trim());
            else if (!dl[0].startsWith("not asked")) brief.add(c.getString(labels[k], dl[0]));   // still working on it
        }
        if (!missed.isEmpty()) brief.add(c.getString(R.string.lyrics_info_missed, android.text.TextUtils.join(", ", missed)));
        StringBuilder all = new StringBuilder(t.name).append(" / ").append(t.artist).append('\n');
        for (String l : full) all.append(l).append('\n');
        List<GlassMenu.Entry> e = new ArrayList<>();
        final String page = r.webPage;
        for (String l : details ? full : brief) {
            String shown = l.length() > 60 ? l.substring(0, 59) + "…" : l;
            if (l.equals(webLine) && page != null) e.add(new GlassMenu.Entry(shown, Icons.GLOBE, false, () -> {
                try {
                    c.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(page)));
                } catch (Exception ignored) {}
            }));
            else e.add(new GlassMenu.Entry(shown, 0, false, null));
        }
        if (!details && full.size() > brief.size())
            e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_info_details), Icons.LYRICS, false, () -> lyricsInfo(anchor, t, true)));
        // (user 2026-12-02, "가사 웹 땡겨오기 또 안된다"): every source asked again for this song, misses forgotten
        if (!r.pinned) e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_info_search_again), Icons.REPEAT, false,
                () -> Lyrics.searchAgain(c, t.id)));
        e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_info_copy), Icons.LINK, false, () -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("lyrics", all.toString()));
        }));
        // (user 2026-12-02, "가사 출처 띄울때 번쩍임"): grows from where it was opened, and nothing is hidden for it (the
        // whole lyrics view was passed as the button that "goes into" the sheet, so the lyrics vanished while it was open)
        // (user 2026-12-02, "추천대로": the sources' long status lines read better across a bottom sheet)
        GlassMenu.bottomSheet(main, c.getString(R.string.lyrics_info), t.name, t.artSmall != null ? t.artSmall : t.art, e);
    }

    private void goArtist() {
        Player.Track t = Player.track;
        if (t == null) return;
        if (t.artistUri != null && !t.artistUri.isEmpty()) {
            leaveForPage();
            main.openUri(t.artistUri, t.artist);
        }
    }

    /**
     * Makes room for a page opened from the player (an album, an artist): on a window with the split (user 2026-12-01,
     * "전체화면에서 탐색기로 이동시 ... 스플릿 뷰로 바뀌면서 왼쪽에만 탐색기 띄울것") the whole window goes back to the split
     * and the page opens on the left, the player staying on the right; elsewhere the player closes as before.
     */
    void leaveForPage() {
        if (wide && !side && isOpen() && tabletWindow()) {
            if (panel != 0) setPanel(0);
            collapse();
            return;
        }
        if (side && isOpen()) return;   // (already beside the pages)
        close();
    }

    /** Output-device chip opens the same glass sheet, growing out of the chip itself. */
    void deviceMenu(View v) {
        if (Player.local()) { Player.toast(R.string.this_device); return; }
        RectF a = anchorOf(v);
        Player.devices(new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                List<GlassMenu.Entry> e = new ArrayList<>();
                JSONArray ds = o.optJSONArray("devices");
                if (ds != null) for (int i = 0; i < ds.length(); i++) {
                    JSONObject d = ds.optJSONObject(i);
                    GlassMenu.Entry en = new GlassMenu.Entry(DeviceNames.label(getContext(), d.optString("name")), DeviceNames.icon(d.optString("type"), d.optString("name")), d.optBoolean("is_active"), () -> Player.transfer(d.optString("id"), d.optString("name")));
                    en.checkable = true;
                    e.add(en);
                }
                e.add(new GlassMenu.Entry(getContext().getString(R.string.open_spotify_app), Icons.LINK, false, () -> Player.openInSpotify("spotify:")));
                GlassMenu.sheet(main, a, getContext().getString(R.string.devices), e, v);
            }
            @Override public void err(int c, String m) { Player.deviceFailed(c); }
        });
    }

    void deviceMenuAt(RectF a) { deviceMenuAt(a, false); }

    void deviceMenuAt(RectF a, boolean darkStyle) {
        Player.devices(new Spotify.Cb() {
            @Override public void ok(JSONObject o) {
                List<GlassMenu.Entry> e = new ArrayList<>();
                JSONArray ds = o.optJSONArray("devices");
                if (ds != null) for (int i = 0; i < ds.length(); i++) {
                    JSONObject d = ds.optJSONObject(i);
                    GlassMenu.Entry en = new GlassMenu.Entry(DeviceNames.label(getContext(), d.optString("name")), DeviceNames.icon(d.optString("type"), d.optString("name")), d.optBoolean("is_active"), () -> Player.transfer(d.optString("id"), d.optString("name")));
                    en.checkable = true;
                    e.add(en);
                }
                e.add(new GlassMenu.Entry(getContext().getString(R.string.open_spotify_app), Icons.LINK, false, () -> Player.openInSpotify("spotify:")));
                GlassMenu.show(main, a, e, darkStyle);
            }
            @Override public void err(int c, String m) { Player.deviceFailed(c); }
        });
    }

    // ---------------------------------------------------------------- swipe down to dismiss
    private float downX, downY;
    private boolean dragging;
    private VelocityTracker vt;
    private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

    /**
     * A sideways swipe on the full-bleed phone player's cover (from the top down to the live lyric line) takes the cover
     * and its reflection: left to the next song, right to the previous one (U1 4.4). Not on the lyrics page or the queue,
     * with the cover turned over, while scrubbing, from the controls under it, or from the system back-gesture zones.
     */
    private boolean startPaging(MotionEvent e, float dx, float dy) {
        if (paging) return true;
        if (!fullBleed || panel != 0 || mode > 0.01f || openP < 0.95f || seek.scrubbing || dragging || sheetDragging || sheetK > 0.001f
                || flipK > 0.001f || flipTo > 0f || swipeHold) return false;
        if (inBackZone(downX)) return false;
        boolean inPager = downY < nowLineRect.bottom + content.getTop();
        if (!inPager || Math.abs(dx) <= slop * 1.5f || Math.abs(dx) <= Math.abs(dy) * 1.3f) return false;
        paging = true;
        removeCallbacks(flipPress);
        // (a cover still springing back is caught where it is)
        if (swipeAnim != null) swipeAnim.cancel();
        pageFrom = swipeX;
        downX = e.getX();
        return true;
    }

    /**
     * A touch at {@code x} (the player's coordinates) went down in the system back-gesture zone at the window's left or
     * right edge: {@code getSystemGestureInsets()}, at least 24dp.
     */
    private boolean inBackZone(float x) {
        int l = 0, r = 0;
        android.view.WindowInsets wi = getRootWindowInsets();
        if (wi != null) { android.graphics.Insets g = wi.getSystemGestureInsets(); l = g.left; r = g.right; }
        getLocationInWindow(winLoc);
        float wx = winLoc[0] + x;
        float ww = getRootView().getWidth();
        float min = Ui.dpf(24);
        return wx < Math.max(min, l) || wx > ww - Math.max(min, r);
    }
    private final int[] winLoc = new int[2];

    // ---------------------------------------------------------------- cover swipe: next / previous song (U1 4.4)
    /** How far the cover and its reflection are pulled sideways (px, + = right); the song coming in follows beside it. */
    float swipeX;
    /** The way the finger pulls now: +1 the next song comes in (a pull to the left), -1 the previous one. */
    private int swipeDir;
    /** The song coming in and its cover when known (else the dimmed placeholder). */
    private Player.Track swipeIn;
    private Bitmap swipeInBmp;
    /** Let go past the threshold: the song is asked for and the incoming cover stays in place until its own is drawn. */
    private boolean swipeHold;
    private String swipeOutId;
    private ValueAnimator swipeAnim;
    private final Runnable swipeHoldTimeout = this::endSwipeHold;
    private final Paint swipePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final android.graphics.Rect swipeSrc = new android.graphics.Rect();
    private final RectF swipeDst = new RectF();

    /** The finger moved: the cover follows it, or (nothing that way) gives a little and no more. */
    private void dragSwipe(MotionEvent e) {
        float raw = pageFrom + (e.getX() - downX);
        int dir = raw < 0 ? 1 : -1;
        if (dir != swipeDir) incoming(dir);
        swipeX = Player.noNeighbor(dir) ? rubber(raw) : raw;
        invalidate();
    }

    /** The song that comes in from {@code dir} and its cover (asked for when it is not in memory). */
    private void incoming(int dir) {
        swipeDir = dir;
        swipeIn = Player.neighbor(dir);
        swipeInBmp = swipeIn == null ? null : Img.cached(swipeIn.art);
        if (swipeInBmp == null && swipeIn != null) swipeInBmp = Img.cached(swipeIn.artSmall);
        final Player.Track want = swipeIn;
        if (want != null && want.art != null && (swipeInBmp == null || !java.util.Objects.equals(want.art, want.artSmall))) {
            Img.load(want.art, b -> { if (b != null && swipeIn == want) { swipeInBmp = b; invalidate(); } });
        }
    }

    /**
     * ⏮ / ⏭ (user 2026-12-01): on the full-bleed cover page the song changes the way a swipe changes it, the cover
     * sliding out and the next one in (before: the old cover shrank and faded under the new one, which showed its edges
     * on an edge-to-edge cover). Elsewhere, and where ⏮ only starts the song again, the buttons act at once as before.
     */
    private void skipByButton(int dir) {
        boolean restarts = dir < 0 && (UnifiedPlaylist.isActive() || Player.local() || Player.position() > 3000);
        boolean slide = !restarts && fullBleed && panel == 0 && mode < 0.01f && openP >= 0.95f && getVisibility() == VISIBLE
                && sheetK <= 0.001f && flipK <= 0.001f && flipTo <= 0f && !swipeHold && !paging && !dragging && swipeX == 0f
                && !Player.noNeighbor(dir) && content.getWidth() > 0;
        if (!slide) {
            if (dir > 0) Player.next(); else Player.prev();
            return;
        }
        if (swipeAnim != null) swipeAnim.cancel();
        incoming(dir);
        float to = dir > 0 ? -content.getWidth() : content.getWidth();
        swipeAnim = Ui.animate(0f, to, 200, Ui.EMPHASIZED, a -> { swipeX = (float) a.getAnimatedValue(); invalidate(); });
        swipeAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) { if (!cancelled) changeSong(dir); }
        });
    }

    /** A pull toward nothing: it gives at most an eighth of the width, less and less the further the finger goes. */
    private float rubber(float raw) {
        float lim = Math.max(1f, content.getWidth()) * 0.125f;
        return Math.signum(raw) * lim * (1f - (float) Math.exp(-Math.abs(raw) / lim));
    }

    /** Let go: past 35% of the width or faster than 800dp/s that way, the song changes; else the cover springs back. */
    private void releaseSwipe() {
        float vx = 0;
        if (vt != null) { vt.computeCurrentVelocity(1000); vx = vt.getXVelocity(); }
        paging = false;
        float W = Math.max(1, content.getWidth());
        int dir = swipeX < 0 ? 1 : -1;
        boolean fast = Math.abs(vx) >= Ui.dpf(800) && Math.signum(vx) == Math.signum(swipeX);
        boolean go = swipeX != 0f && !Player.noNeighbor(dir) && (Math.abs(swipeX) >= W * 0.35f || fast);
        if (swipeAnim != null) swipeAnim.cancel();
        if (!go) {
            swipeAnim = Ui.animate(swipeX, 0f, 420, Ui.ONEUI_POPUP_ENTER, a -> { swipeX = (float) a.getAnimatedValue(); invalidate(); });
            return;
        }
        float to = dir > 0 ? -W : W;
        long ms = Math.max(100L, Math.round(200 * (1f - Math.abs(swipeX) / W)));   // (user 2026-12-01: quick, like the reference)
        swipeAnim = Ui.animate(swipeX, to, ms, Ui.EMPHASIZED, a -> { swipeX = (float) a.getAnimatedValue(); invalidate(); });
        swipeAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) { if (!cancelled) changeSong(dir); }
        });
    }

    /** The cover has gone: ask for the song; the incoming cover holds the place until the new song's own is drawn. */
    void changeSong(int dir) {
        swipeOutId = Player.track == null ? null : Player.track.id;
        swipeHold = true;
        removeCallbacks(swipeHoldTimeout);
        postDelayed(swipeHoldTimeout, 3000);
        if (dir > 0) Player.next(); else Player.prevTrack();
    }

    /** The new song's cover is there (its cross-fade would start), or it took too long: the cover is back in its place. */
    private void endSwipeHold() {
        removeCallbacks(swipeHoldTimeout);
        swipeHold = false;
        swipeX = 0f;
        swipeDir = 0;
        swipeIn = null;
        swipeInBmp = null;
        inFor = inPendingFor = null;
        inMir = null;
        inWash = null;
        invalidate();
    }

    /** Puts the swipe away at once (another layout, page, the player closing). */
    private void resetSwipe() {
        if (swipeAnim != null) swipeAnim.cancel();
        paging = false;
        if (swipeX != 0f || swipeHold) endSwipeHold();
    }

    // ---- the song coming in: its own wash and mirrors, built once when its cover is known ----
    private Bitmap inFor, inPendingFor;
    private int inKey, inPendingKey;
    private Mirror inMir;
    private Bitmap[] inWash;

    /**
     * The wash and mirrors of the song a swipe brings in ({@code src}: its cover), for the slots on screen: built off the
     * UI thread the same way as the playing song's ({@link #reflect}, {@link #washes}), so the page coming in looks as it
     * will once it is the playing song (user 2026-12-01: the incoming cover had no mirror).
     */
    private void incomingMirrors(Bitmap src) {
        if (src == null || src.isRecycled() || artBig.width() <= 0 || artBig.height() <= 0) return;
        float hold = mirrorHold(), mh = mirrorSlotH(), mh2 = Math.max(2f, mh);
        float aw = artBig.width(), ah = artBig.height(), wH = washH, bH = topBandH, regionW = content.getWidth(), topH = washH + topBandH;
        boolean g = gutters, refl = reflTarget > 0.5f;
        float speed = mirrorSpeed(hold, mh);
        int key = java.util.Arrays.hashCode(new int[]{Math.round(aw), Math.round(ah), Math.round(hold * 50f), Math.round(mh),
                Math.round(titleBigY - artBig.bottom), Math.round(seekY - artBig.bottom), Math.round(ctrlY - artBig.bottom),
                Math.round(wH), Math.round(bH), g ? 1 : 0, refl ? 1 : 0, Math.round(regionW), side ? 1 : 0});
        if ((inFor == src && inKey == key) || (inPendingFor == src && inPendingKey == key)) return;
        if (src == reflFor && src == washFor && reflBmp != null && washBmp != null && refl && !swapHeld && swap >= 1f) {
            // (the same picture as the song playing, as for the songs of one album: its mirrors and washes as they are)
            Mirror m = new Mirror();
            m.refl = reflBmp; m.seam = seamBmp; m.top = topBmp; m.topSeam = topSeamBmp;
            m.seamShare = seamShare; m.topSeamShare = topSeamShare;
            inPendingFor = null;
            inMir = m;
            inWash = new Bitmap[]{washBmp, gutterBmp};
            inFor = src;
            inKey = key;
            return;
        }
        inPendingFor = src;
        inPendingKey = key;
        Runnable job = () -> {
            Mirror m = null;
            Bitmap[] w = null;
            try {
                if (refl) m = timedMirror(src, aw, ah, mh2, hold, wH, bH, g, false, 0f, 0, speed);
                w = buildWashes(src, aw, ah, g, regionW, mh, hold, topH);
            } catch (Throwable ignored) { }
            final Mirror fm = m;
            final Bitmap[] fw = w;
            Runnable apply = () -> {
                if (inPendingFor != src || inPendingKey != key) return;
                inPendingFor = null;
                inMir = fm;
                inWash = fw;
                inFor = src;
                inKey = key;
                invalidate();
            };
            if (inlineBuilds) apply.run(); else post(apply);
        };
        if (inlineBuilds) job.run(); else BLUR.execute(job);
    }

    /**
     * The song coming in, beside the pulled cover, as a whole page like the one leaving: its wash and upward band, its
     * cover, its mirror and the scrim over it ({@link #incomingMirrors}; until they are built, the cover alone). A song
     * that is not known (or whose cover is not loaded yet) is a plain placeholder: the note on a dim tile.
     */
    private void drawSwipeIn(Canvas c, float radius, float bgMix) {
        float W = rect.width();
        float off = swipeX + (swipeX < 0 ? W : -W);
        Bitmap b = swipeInBmp;
        boolean known = b != null && !b.isRecycled();
        float k = (1f - mode) * bgMix;
        int save = c.save();
        c.clipRect(rect);
        art.offset(off, 0f);
        rect.offset(off, 0f);
        // (user 2026-12-01, "곡 넘길때 미러 동작 이상": the blurred background is scaled to fill the player's height, so on a
        // tall window it is wider than the player; unclipped it spread over the song going out. Only its own page.)
        c.clipRect(rect);
        try {
            if (!known) {
                bgPaint.setShader(null);
                bgPaint.setColor(0x24000000);
                c.drawRect(rect, bgPaint);
                bgPaint.setColor(0x33FFFFFF);
                c.drawRoundRect(art, radius, radius, bgPaint);
                Icons.draw(c, Icons.NOTE, art.centerX(), art.centerY(), Math.min(art.width(), art.height()) * 0.4f, 0x99FFFFFF);
                return;
            }
            if (IMMERSIVE) {
                // (the song coming in has the same layers as the playing one, made from its own cover: background with
                // its darkening, the cover, its reflection; nothing of the old mirrors' kind)
                if (k > 0.01f) drawImmersiveBack(c, k, b);
                if (k > 0.01f && reflTop() > 0f) drawImmTop(c, b, reflA * k * immReflA);
                drawSwipeCover(c, b, radius);
                if (k > 0.01f) drawImmRefl(c, b, reflA * k * immReflA);
                return;
            }
            incomingMirrors(b);
            boolean ready = inFor == b;
            float slotK = artBig.height() > 0 ? art.height() / artBig.height() : 1f;
            float topH = (washH + topBandH) * slotK;
            Bitmap wash = ready && inWash != null ? inWash[0] : null, gutter = ready && inWash != null ? inWash[1] : null;
            if (k > 0.01f) {
                if (gutters && gutter != null) {
                    float gh = (washH + topBandH + artBig.height() + mirrorSlotH()) * slotK;
                    drawStretched(c, gutter, rect.left, art.top - topH, rect.right, Math.min(getHeight(), art.top - topH + gh), k);
                } else if (topH > 0.5f && wash != null) {
                    drawStretched(c, wash, gutters ? rect.left : art.left, art.top - topH, gutters ? rect.right : art.right, art.top, k);
                }
                if (ready && inMir != null && topH > 0.5f && reflA > 0.01f && topBandH >= 1f && inMir.top != null) {
                    drawStretched(c, inMir.top, art.left, art.top - topH, art.right, art.top, reflA * k);
                    if (inMir.topSeam != null) {
                        float sh = Math.min(topBandH * slotK, inMir.topSeamShare * art.height());
                        drawStretched(c, inMir.topSeam, art.left, art.top - sh, art.right, art.top, reflA * k);
                    }
                }
            }
            drawSwipeCover(c, b, radius);
            if (k > 0.01f) {
                int H = getHeight();
                if (ready && inMir != null && inMir.refl != null && reflA > 0.01f) {
                    float mirrorH = Math.min(H - art.bottom, mirrorSlotH() * slotK);
                    if (mirrorH > 1f) drawReflBitmap(c, inMir.refl, inMir.seam, inMir.seamShare, mirrorH, reflA * k);
                }
                // the same scrim as over the playing song's mirror (drawReflection)
                float bTop = art.bottom - art.height() * 0.2f;
                if (bottomScrim == null || bottomScrimKey != bTop || bottomScrimH != H) {
                    bottomScrimKey = bTop; bottomScrimH = H;
                    bottomScrim = new LinearGradient(0, bTop, 0, H, 0x00000000, 0x80000000, Shader.TileMode.CLAMP);
                }
                scrimPaint.setShader(bottomScrim);
                scrimPaint.setAlpha((int) (255 * k));
                c.drawRect(rect.left, bTop, rect.right, H, scrimPaint);
                scrimPaint.setShader(null);
            }
        } finally {
            art.offset(-off, 0f);
            rect.offset(-off, 0f);
            c.restoreToCount(save);
        }
    }

    /** The incoming song's cover, centre-cropped in {@link #art} as the playing one. */
    private void drawSwipeCover(Canvas c, Bitmap b, float radius) {
        {
            swipeDst.set(art);
            swipePaint.setColorFilter(null);
            float s = Math.max(swipeDst.width() / b.getWidth(), swipeDst.height() / b.getHeight());
            float sw = swipeDst.width() / s, sh = swipeDst.height() / s;
            int sx = Math.round((b.getWidth() - sw) / 2f), sy = Math.round((b.getHeight() - sh) / 2f);
            swipeSrc.set(Math.max(0, sx), Math.max(0, sy), Math.min(b.getWidth(), sx + Math.round(sw)), Math.min(b.getHeight(), sy + Math.round(sh)));
            int cs = c.save();
            if (radius > 0.5f) { clip2.reset(); clip2.addRoundRect(swipeDst, radius, radius, Path.Direction.CW); c.clipPath(clip2); }
            c.drawBitmap(b, swipeSrc, swipeDst, swipePaint);
            c.restoreToCount(cs);
        }
    }
    private final Path clip2 = new Path();

    /**
     * Which part of the queue sheet a touch going down at (x, y) (the player's coordinates) is on: its header row (with
     * the sheet down: anywhere on the strip), its list, or the compact player above it. Decided once, at the touch.
     */
    /** (x, y) in the content's coordinates lies on the plateau, where it is drawn now. */
    boolean onPlateau(float x, float y) {
        View p = infoCard;
        if (p == null || p.getVisibility() != VISIBLE || p.getAlpha() < 0.05f) return false;
        float l = p.getLeft() + p.getTranslationX(), t = p.getTop() + p.getTranslationY();
        return x >= l && x <= l + p.getWidth() && y >= t && y <= t + p.getHeight();
    }

    private int sheetZoneAt(float x, float y) {
        if (!fullBleed || openP < 0.95f || x < content.getLeft()) return ZONE_NONE;
        float cy = y - content.getTop();
        float top = sheetTop + travel * (1f - sheetK);   // the sheet's top edge where it is now
        if (cy >= top && (cy < top + Ui.dpf(stripHDp()) || sheetK <= 0.001f)) return ZONE_HEAD;
        // (user 12-03 21:38, "곡 정보는 플래토를 스와이프 해야 나오게": a swipe up on the plateau is the way to the song info)
        if (sheetK <= 0.001f && (panel == 0 || panel == 1) && onPlateau(x - content.getLeft(), cy)) return ZONE_PLATE;
        if (sheetK <= 0.001f) return ZONE_NONE;
        return cy >= top ? ZONE_LIST : ZONE_ABOVE;
    }

    /**
     * A vertical drag takes the queue sheet: up from the strip; up or down on its header; down from its list when the
     * list is at its top (else the list scrolls); down on the compact player above it (it lowers the sheet, it does not
     * close the player). Not while scrubbing, paging or closing the player.
     */
    private boolean startSheetDrag(MotionEvent e, float dx, float dy) {
        if (sheetDragging) return true;
        if (sheetZone == ZONE_NONE || !fullBleed || openP < 0.95f || dragging || paging || seek.scrubbing) return false;
        // (the list takes a drag past one touch slop: the pull down at its top is caught at the same distance)
        float need = sheetZone == ZONE_LIST ? slop : slop * 1.5f;
        if (Math.abs(dy) <= need || Math.abs(dy) <= Math.abs(dx) * 1.3f) return false;
        switch (sheetZone) {
            case ZONE_HEAD:
                if (sheetK <= 0.001f && dy > 0) return false;
                if (sheetK >= 0.999f && dy < 0) return false;
                break;
            case ZONE_LIST:
                if (dy < 0 || queueScroll.canScrollVertically(-1)) return false;
                break;
            case ZONE_PLATE:
                if (dy > 0) return false;
                break;
            default:
                if (dy < 0) return false;
                break;
        }
        sheetDragging = true;
        // (the finger has the sheet now: a spring still running stops where it is)
        holdSheet(sheetK);
        sheetDragging = true;
        sheetFrom = sheetK;
        downY = e.getY();
        if (panel != 2) {
            // raising it out of the strip or up from the plateau (user 12-03 21:38, "곡 정보는 플래토를 스와이프 해야
            // 나오게"): the song info under it (U1 4.6), the page shown now stays under it
            pageUnder = panel;
            resetChrome();
            flipBack(false);
            sheetInfo = true;
            showSheetContent();
            updatePanelVisibility();
        }
        return true;
    }

    /** The finger moves the sheet: its top edge follows it. */
    private void dragSheet(MotionEvent e) {
        sheetK = Ui.clamp(sheetFrom - (e.getY() - downY) / travel, 0f, 1f);
        sheetSpring.value = sheetSpring.target = sheetK;
        applyMode();
    }

    /** Let go: a fling (over 1.2 sheet travels a second) goes its way, else the nearer end; the spring keeps its speed. */
    private void releaseSheet() {
        float vy = 0;
        if (vt != null) { vt.computeCurrentVelocity(1000); vy = vt.getYVelocity(); }
        float v = -vy / travel;
        int to = v > 1.2f ? 1 : v < -1.2f ? 0 : (sheetK > 0.5f ? 1 : 0);
        sheetSpring.velocity = Ui.clamp(v, -12f, 12f);
        sheetDragging = false;
        // (raised out of the strip, or caught on its way down: the page under it is the panel still, so only the sheet
        // goes back down; setPanel would see no change and leave it where the finger let go)
        if (to == 0 && panel != 2) { animateSheet(0f); return; }
        setPanel(to == 1 ? 2 : pageUnder);
    }

    // ---------------------------------------------------------------- long press on the cover: over to the album (U1 4.5)
    private final Runnable flipPress = this::flipPressed;
    /** This touch turned the cover over: the rest of it goes nowhere. */
    private boolean flipPressFired;
    private float pressX, pressY;

    /** Times the long press from {@link #dispatchTouchEvent}; true: this event is swallowed (the cover turned over). */
    private boolean flipPressGate(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            removeCallbacks(flipPress);
            flipPressFired = false;
            pressX = e.getX();
            pressY = e.getY();
            if (openP > 0.9f && flipHit(pressX, pressY)) {
                postDelayed(flipPress, ViewConfiguration.getLongPressTimeout());
                // (a quick tap does not lift it: the rise starts a moment in and reaches its height as the press counts)
                animateLift(1f, LIFT_DELAY_MS, Math.max(120L, ViewConfiguration.getLongPressTimeout() - LIFT_DELAY_MS));
            }
        } else if (flipPressFired) {
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) flipPressFired = false;
            return true;
        } else if (a == MotionEvent.ACTION_MOVE) {
            if (Math.hypot(e.getX() - pressX, e.getY() - pressY) > slop) { removeCallbacks(flipPress); animateLift(0f, 0L, 180L); }
        } else {
            removeCallbacks(flipPress);
            animateLift(0f, 0L, 180L);
        }
        return false;
    }

    /** How far the held cover has risen (0..1), see {@link #LIFT_GROW}. */
    private float liftK;
    private ValueAnimator liftAnim;
    /** The held cover grows this much at the top of its rise. */
    static final float LIFT_GROW = 0.035f;
    static final long LIFT_DELAY_MS = 110;

    private void animateLift(float to, long delay, long ms) {
        if (liftAnim != null) liftAnim.cancel();
        if (liftK == to) return;
        liftAnim = ValueAnimator.ofFloat(liftK, to);
        liftAnim.setDuration(ms);
        liftAnim.setStartDelay(delay);
        liftAnim.setInterpolator(to > liftK ? Ui.STANDARD : Ui.EMPHASIZED);
        liftAnim.addUpdateListener(a -> {
            liftK = (float) a.getAnimatedValue();
            invalidate();
        });
        liftAnim.start();
    }

    /** Held long enough without moving off: the cover turns over, with one tick; what was under the finger gets a cancel. */
    private void flipPressed() {
        if (!flipHit(pressX, pressY) || dragging || paging || sheetDragging || seek.scrubbing) return;
        flipPressFired = true;
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        // (lifted, it settles back as it turns over)
        animateLift(0f, 0L, 320L);
        toggleFlip();
        long t = SystemClock.uptimeMillis();
        MotionEvent c = MotionEvent.obtain(t, t, MotionEvent.ACTION_CANCEL, pressX, pressY, 0);
        super.dispatchTouchEvent(c);
        c.recycle();
    }

    // ---- full window, stage 2: the song info sheet a swipe up brings (user 2026-12-01, "전체화면 곡정보 스크롤") ----
    /** The song info cards over the full-window player (null until first wanted); its 0..1 rise and the drag on it. */
    private SongInfoPanel wideInfo;
    private float wideInfoK;
    private boolean wideInfoDrag;
    private float wideInfoFrom;
    private android.animation.ValueAnimator wideInfoAnim;

    /** Stage 2 of the full-window player (no lyrics or queue beside the cover): a swipe up raises the song info. */
    /**
     * User 2026-12-02 ("곡 정보 스크롤 아무데서나 막됨"): in a split the swipe up that opens the song info starts on the
     * cover, the card or the now-playing strip only, never on the lyrics or the queue beside them. The full-window
     * player (nothing beside it) keeps the swipe from anywhere.
     */
    private boolean infoSwipeFrom(float x, float y) {
        if (panel == 0) return true;
        x -= getWidth() - content.getMeasuredWidth();
        if (art3.contains(x, y) || wideStripRect.contains(x, y)) return true;
        return cardW > 0f && x >= cardX && x <= cardX + cardW && y >= cardY && y <= cardY + cardH;
    }

    private boolean wideInfoAllowed() { return wide && (panel == 0 ? sideK < 0.01f : WIDE_INFO_PANE && (panel == 1 || panel == 2) && sideK > 0.99f) && inlineK < 0.01f && openP > 0.95f && !seek.scrubbing; }

    /**
     * User 2026-12-01 evening ("곡 정보는 스플릿뷰로 보게 전체화면 말고"): the song info opens as the right pane of the split
     * (cover and card on the left), like lyrics and the queue, instead of scrolling the player away.
     */
    static final boolean WIDE_INFO_PANE = true;
    /** How far up a swipe must go before it opens the song info pane. */
    static final float INFO_SWIPE_DP = 72f;
    /** The song info pane's left edge in the player: the content's left (the split's list beside it) plus its half. */
    /**
     * Top of the song info pane: under the status bar, and (user 2026-12-02, "곡정보랑 삼점 겹침") under the ⋮ when it
     * sits over the pane, so the first card's header never runs under it.
     */
    private int infoPaneTop() {
        int t = Ui.statusInset + Ui.dp(8);
        if (more == null || more.getVisibility() != VISIBLE || more.getWidth() == 0) return t;
        android.graphics.Rect r = new android.graphics.Rect();
        more.getDrawingRect(r);
        try { offsetDescendantRectToMyCoords(more, r); } catch (IllegalArgumentException e) { return t; }
        int ty = Math.round(more.getTranslationY());
        int bottom = r.bottom + ty;
        if (r.right > infoPaneLeft() && bottom > t && r.top + ty < t + Ui.dp(64)) t = bottom + Ui.dp(4);
        return t;
    }

    private int infoPaneLeft() {
        int off = getWidth() - content.getMeasuredWidth();
        if (panel2 == PANEL_INFO) return off + Math.round(pane2Rect.left);
        if (tabletFull) return off + Math.round(panelRect.left);
        return off + Math.round(stageHalf) + paneInset;
    }

    /** The song info pane's height: from {@link #infoPaneTop()} down to its pane's foot, above the strip. */
    private int infoPaneH() {
        // (user 2026-12-02, "곡 정보 ... UI 겹침": never under the strip, wherever it is)
        float infoBot = panel2 == PANEL_INFO ? pane2Rect.bottom : panelRect.bottom;
        if (wideStrip3.height() > 0f && wideStrip3.right > stageHalf) infoBot = Math.min(infoBot, wideStrip3.top - Ui.dpf(8));
        // (user 12-03 12:30, the 폴드 울트라 on its side, "곡 정보 UI겹침. 커버화면처럼 올라가게": where the strip
        // stands in the right column (B), the song info ends above it too, as on the cover screen)
        if (wideStripRect.height() > 0f && wideStripRect.right > stageHalf) infoBot = Math.min(infoBot, wideStripRect.top - Ui.dpf(8));
        return Math.max(1, Math.round(infoBot) - infoPaneTop());
    }

    /** The song info pane's width: the right column's, or on the tablet the pane it is in. */
    private int infoPaneW() {
        if (panel2 == PANEL_INFO) return Math.max(1, Math.round(pane2Rect.width()));
        if (tabletFull) return Math.max(1, Math.round(panelRect.width()));
        return Math.max(1, content.getMeasuredWidth() - Math.round(stageHalf) - paneInset - paneInsetR);
    }
    /** The right column's side margin for the panes (lined up with the strip on a tablet on its side). */
    private int paneInset = Ui.dp(8);
    /** The right column's right margin: less than {@link #paneInset} where the left one clears the seam. */
    private int paneInsetR = Ui.dp(8);
    /**
     * The right column's content starts this far past the cover's melt (user 12-03, "좌측 화면 사용할때 좌우 여백 너무 큼":
     * 16dp more on top of the melt left the queue, lyrics and song info far in from the left, wider than on the right).
     */
    static final float SEAM_CLEAR_DP = 4f;
    /** The right column's margins are the same on both sides, its left one not widened for the cover's melt. */
    static final boolean PANE_EVEN_MARGINS = true;
    /** On its side (landStage): the right column's card keeps this margin from the cover's melt and from the window's edge. */
    // (32dp: the lyrics rows sit 16dp inside their pane, so the pane itself still clears the cover's melt by 16dp)
    static final float LAND_COL_MARGIN_DP = 32f;
    private boolean infoPane() { return WIDE_INFO_PANE && wide && (panel == PANEL_INFO || panel2 == PANEL_INFO) && wideInfoK <= 0.001f; }
    /** The rest of a swipe that opened the song info pane goes nowhere. */
    private boolean infoSwallow;
    /** The pane the song info was swiped up from (0: the preview, 1: lyrics, 2: the queue); back goes there. */
    private int infoFrom;

    /** Right pane of the full window: the song info (user 2026-12-01: "곡 정보 펼쳐지는거 가사처럼 사이드로"). */
    static final int PANEL_INFO = 3;

    // ---- the tablet's full window on its side: a second pane beside the first (user 12-03 16:35 KST: "10 전부 플레이어일때
    // 옆에 띄우는거 / 세가지 / 가사 곡정보 다음재생", "두개 띄워서 1:1:1도 되고", "두개만 띄울땐 4:6", "앨범 커버가 4",
    // "그거 전환 시스템도 고민해봐"). The switching, as proposed in the thread: another pane's button opens it on the right
    // (cover, first and second a third each); the same button again closes its pane (the second moves over into the
    // first's place); with two open a third kind replaces the second; the widths glide, the new pane comes in from the
    // right edge; back closes the second first; leaving the full window (the split, upright) keeps the first only.
    static final boolean TABLET_PANES = true;
    /** The cover's column with one pane open on the tablet (pane 6). */
    static final float TABLET_ONE_PANE_STAGE = 0.4f;
    static final long PANE2_MS = 420;
    /** The panes' margins on the tablet (each side). */
    static final float TABLET_PANE_INSET_DP = 16f;
    /** The tablet on its side with the player on the whole window (not beside the pages): two panes can be open. */
    private boolean tabletFull;
    /** The second pane (0 none, 1 lyrics, 2 queue, {@link #PANEL_INFO}), right of {@link #panel}'s. */
    private int panel2;
    /** How far the second pane is in: 0 out past the right edge, 1 a third of the window. */
    private float pane2K;
    private ValueAnimator pane2Anim;
    private final RectF pane2Rect = new RectF();
    private FrameLayout pane2Host;
    /** The tablet's preview strip (for the window {@link #previewStripW} wide): panes open beside it, it stays. */
    private final RectF previewStrip = new RectF();
    private int previewStripW;

    boolean tabletFullWindow() { return tabletFull; }
    int secondPane() { return panel2; }
    RectF secondPaneRect() { return new RectF(pane2Rect); }
    RectF firstPaneRect() { return new RectF(panelRect); }

    /**
     * A pane's button on the tablet's full window with a pane open: true when it was taken here (see TABLET_PANES), false
     * when the caller does what it always did (one pane: it closes, or none: it opens).
     */
    private boolean pickPane(int p) {
        if (!tabletFull || panel == 0 || openP < 0.95f || fullBleed) return false;
        // (the song info has no button: a swipe up asks for it again while it is up, and nothing changes)
        if (p == PANEL_INFO && (panel == p || panel2 == p)) return true;
        if (p == panel) {
            if (panel2 == 0) return false;
            // the first closes: the second moves over into its place, the cover's column back to 4 : 6
            int q = panel2;
            if (pane2Anim != null) pane2Anim.cancel();
            panel2 = 0;
            placePaneViews();
            if (q == PANEL_INFO) infoFrom = 0;
            setPanel(q);
            animatePane2(0f, null);
            return true;
        }
        if (p == panel2) { closePane2(); return true; }
        boolean replace = panel2 != 0;
        int old2 = panel2;
        if (pane2Anim != null) pane2Anim.cancel();
        panel2 = p;
        placePaneViews();
        if (p == 1) loadLyrics();
        if (p == 2) loadQueue();
        if (p == PANEL_INFO) wideInfo().bind(Player.track, false);
        if (old2 == PANEL_INFO && wideInfo != null) wideInfo.setVisibility(GONE);
        updatePanelVisibility();
        syncActionButtons(true);
        applyMode();
        if (replace && pane2K >= 0.999f) {
            // (another kind in the second pane: its content cross-fades, nothing moves)
            View in = p == PANEL_INFO ? wideInfo : pane2Host;
            in.setAlpha(0f);
            in.animate().alpha(1f).setDuration(260).start();
            requestLayout();
            content.requestLayout();
            return true;
        }
        animatePane2(1f, null);
        return true;
    }

    /** The second pane goes out to the right edge, the first and the cover widening back to 4 : 6. */
    private void closePane2() {
        if (panel2 == 0) return;
        animatePane2(0f, () -> { panel2 = 0; placePaneViews(); updatePanelVisibility(); syncActionButtons(true); });
    }

    /** No second pane, at once (the window is no longer the tablet's full one, or its pane became the first). */
    private void dropPane2Now() {
        if (pane2Anim != null) pane2Anim.cancel();
        boolean had = panel2 != 0 || pane2K != 0f;
        int was = panel2;
        panel2 = 0;
        pane2K = 0f;
        pane2Rect.setEmpty();
        if (!had) return;
        if (was == PANEL_INFO && wideInfo != null && panel != PANEL_INFO) wideInfo.setVisibility(GONE);
        placePaneViews();
        updatePanelVisibility();
        syncActionButtons(false);
        content.requestLayout();
        requestLayout();
    }

    private void animatePane2(float to, Runnable end) {
        if (pane2Anim != null) pane2Anim.cancel();
        pane2Anim = Ui.animate(pane2K, to, PANE2_MS, Ui.EMPHASIZED, a -> {
            pane2K = (float) a.getAnimatedValue();
            applyPane2Look();
            content.requestLayout();
            requestLayout();
        });
        pane2Anim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean canceled;
            @Override public void onAnimationCancel(android.animation.Animator a) { canceled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (canceled) return;
                if (end != null) end.run();
                applyPane2Look();
                updateReflection();
                content.requestLayout();
                requestLayout();
            }
        });
    }

    /** The second pane fades in over the first part of its way in (and out over the last of its way out). */
    private float pane2Alpha() { return Ui.clamp((pane2K - 0.3f) / 0.7f, 0f, 1f); }

    private void applyPane2Look() {
        if (pane2Host == null) return;
        if (pane2Anim != null && pane2Anim.isRunning()) { pane2Host.animate().cancel(); pane2Host.setAlpha(pane2Alpha()); }
        else pane2Host.setAlpha(panel2 != 0 ? 1f : 0f);
        if (panel2 == PANEL_INFO && wideInfo != null) placeWideInfo();
        invalidate();
    }

    /** Lyrics and the queue in the pane that shows them: the second pane's host, or the first's (the sheet on a phone). */
    private void placePaneViews() {
        ViewGroup lw = panel2 == 1 ? pane2Host : panelHost;
        if (lyrics.getParent() != lw) {
            ViewGroup old = (ViewGroup) lyrics.getParent();
            if (old != null) old.removeView(lyrics);
            lw.addView(lyrics, lw == panelHost ? 0 : lw.getChildCount(),
                    new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        placeQueue();
    }

    /**
     * The tablet's panes, in the content's coordinates: the first from past the cover's column to the second's edge (the
     * window's when there is none), the second a third of the window wide coming in from the right edge.
     */
    private void tabletPanes(int W, float half) {
        paneInset = paneInsetR = Ui.dp(TABLET_PANE_INSET_DP);
        // (nothing in the first pane starts under the cover's melt: user 2026-12-01, "뮤직 가사 등등 블러에 안가려지지?")
        float seam = outBleed() ? art3.right + art3.width() * LAND_BLEED_SHARE : half;
        paneInset = Math.max(paneInset, (int) Math.ceil(seam + Ui.dpf(8) - half));
        float edge = Ui.lerp(W, half + (W - half) / 2f, pane2K);
        panelRect.left = half + paneInset;
        panelRect.right = edge - paneInsetR;
        // (the second pane is clear of the cover: its margins are the even ones, not the first's widened left one)
        float w2 = W / 3f - 2f * paneInsetR;
        pane2Rect.set(edge + paneInsetR, panelRect.top, edge + paneInsetR + w2, panelRect.bottom);
        if (wideStrip3.height() > 0f && wideStrip3.right > pane2Rect.left && wideStrip3.left < pane2Rect.right)
            pane2Rect.bottom = Math.min(pane2Rect.bottom, wideStrip3.top - Ui.dpf(8));
        if (panelRect.right < panelRect.left + 1f) panelRect.right = panelRect.left + 1f;
    }

    private SongInfoPanel wideInfo() {
        if (wideInfo == null) {
            wideInfo = new SongInfoPanel(main, this::leaveForPage);
            wideInfo.setBottomInset(Ui.dp(16) + Ui.navInset);
            wideInfo.setVisibility(GONE);
            // (user 2026-12-01: not a pane beside the cover; the player scrolls up and the song info follows under it)
            addView(wideInfo, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return wideInfo;
    }

    /** The player scrolled up by k of the window's height, the song info following right under it. */
    private void placeWideInfo() {
        float H = getHeight(), k = wideInfoK;
        if (wideInfo != null && infoPane()) {
            // the right pane: beside the left column, from under the status bar down to the strip
            content.setTranslationY(0f);
            int want = infoPaneW();
            // (the device shots of 12-03, Tab S10+ on its side, song info and queue: the pane kept a height measured before
            // the strip took its place and ran on under it; its height is checked too)
            if (wideInfo.getWidth() != want || wideInfo.getLeft() != infoPaneLeft() || wideInfo.getHeight() != infoPaneH()) requestLayout();
            wideInfo.setTranslationY(0f);
            if (panel2 == PANEL_INFO) {
                // (the tablet's second pane: it rides in with the pane's edge, see pane2Alpha; a fade of its own runs on)
                wideInfo.setTranslationX(0f);
                if (pane2Anim != null && pane2Anim.isRunning()) { wideInfo.animate().cancel(); wideInfo.setAlpha(pane2Alpha()); }
            } else {
                wideInfo.animate().cancel();
                wideInfo.setTranslationX(Ui.dpf(56) * (1f - Ui.clamp(sideK, 0f, 1f)));
                wideInfo.setAlpha(Ui.clamp((sideK - 0.35f) / 0.65f, 0f, 1f));
            }
            if (wideInfo.getVisibility() != VISIBLE) wideInfo.setVisibility(VISIBLE);
            invalidate();
            return;
        }
        if (wideInfo != null && k > 0.001f) {
            if (wideInfo.getLeft() != (getWidth() - wideInfo.getWidth()) / 2) requestLayout();
            wideInfo.animate().cancel();
            wideInfo.setTranslationX(0f);
            wideInfo.setAlpha(1f);
        }
        content.setTranslationY(-k * H);
        // (the song info pane fading out after its slide back is left to its fade, see setPanel)
        if (wideInfo != null && (k > 0.001f || wideInfo.getAlpha() >= 0.999f || panel == PANEL_INFO)) {
            wideInfo.setTranslationY((1f - k) * H);
            int v = k > 0.001f ? VISIBLE : GONE;
            if (wideInfo.getVisibility() != v) wideInfo.setVisibility(v);
        }
        invalidate();
    }

    private void setWideInfoK(float k) {
        wideInfoK = Ui.clamp(k, 0f, 1f);
        if (wideInfoK > 0.001f && wideInfo == null) { wideInfo().bind(Player.track, false); requestLayout(); }
        placeWideInfo();
    }

    private void animateWideInfo(float to) {
        if (wideInfoAnim != null) wideInfoAnim.cancel();
        wideInfoAnim = Ui.animate(wideInfoK, to, 420, Ui.EMPHASIZED, a -> setWideInfoK((float) a.getAnimatedValue()));
    }

    void showWideInfo(boolean up) {
        if (!wide && up) return;
        if (WIDE_INFO_PANE && wide) {
            if (up && pickPane(PANEL_INFO)) { if (wideInfoK > 0f) animateWideInfo(0f); return; }
            if (up) { wideInfo().bind(Player.track, false); if (panel != PANEL_INFO) { infoFrom = panel; setPanel(PANEL_INFO); } }
            else if (panel2 == PANEL_INFO) closePane2();
            else if (panel == PANEL_INFO) setPanel(infoFrom);
            if (wideInfoK > 0f) animateWideInfo(0f);
            return;
        }
        if (up) wideInfo().bind(Player.track, false);
        animateWideInfo(up ? 1f : 0f);
    }

    boolean wideInfoUp() { return wide && (wideInfoK > 0.5f || panel == PANEL_INFO); }

    /**
     * User 2026-12-01 ("전체화면도 곡 정보 카드 보여달라고"): a glass "Song info" tab at the bottom of stage 2 shows that
     * the song info is there; a tap (or the swipe up) raises it.
     */
    private TextView wideHandle;

    private void syncWideHandle() {
        // (the strip at the foot opens it now: user 2026-12-01, "곡 정보 축소된 패널 전체화면에서 보이기")
        boolean want = false;
        if (wideHandle == null) {
            if (!want) return;
            wideHandle = Ui.text(main, main.getString(R.string.np_song_info), 13, Ui.semibold, 0xFFFFFFFF);
            android.graphics.drawable.GradientDrawable g = Ui.squircle(0x8C141418);
            wideHandle.setBackground(g);
            wideHandle.setGravity(android.view.Gravity.CENTER);
            wideHandle.setPadding(Ui.dp(18), Ui.dp(8), Ui.dp(18), Ui.dp(8));
            wideHandle.setCompoundDrawablePadding(Ui.dp(6));
            wideHandle.setOnClickListener(v -> showWideInfo(true));
            Ui.press(wideHandle, Ui.PRESS_ICON);
            LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL;
            addView(wideHandle, lp);
        }
        LayoutParams lp = (LayoutParams) wideHandle.getLayoutParams();
        if (lp.bottomMargin != 0) { lp.bottomMargin = 0; wideHandle.setLayoutParams(lp); }
        int v = want ? VISIBLE : GONE;
        if (wideHandle.getVisibility() != v) wideHandle.setVisibility(v);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); dragging = false; sheetDragging = false;
                infoSwallow = false;
                sheetZone = sheetZoneAt(downX, downY);
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                // (the song info up: a touch above it is for it, not for the stage's buttons under it)
                return wideInfoK > 0.99f && wideInfo != null && downY < getHeight() - wideInfo.getHeight();
            case MotionEvent.ACTION_MOVE: {
                if (vt != null) vt.addMovement(e);
                float dy = e.getY() - downY, dx = e.getX() - downX;
                if (wideInfoDrag) return true;
                if (wideInfoK > 0.99f && wideInfo != null) {
                    // up: its cards scroll; at their top a drag down lowers it
                    boolean onSheet = downY >= getHeight() - wideInfo.getHeight();
                    if (onSheet && dy > slop * 1.5f && dy > Math.abs(dx) * 1.3f && !wideInfo.canScrollVertically(-1)) {
                        wideInfoDrag = true; wideInfoFrom = wideInfoK; downY = e.getY(); return true;
                    }
                    return false;
                }
                // (user 2026-12-01, "곡 정보 스크롤 반응 너무 민감함": a clear swipe up, not a nudge: 72dp, mostly upward;
                // the finger is held until then, nothing else starts)
                if (WIDE_INFO_PANE && wideInfoAllowed() && dy < -slop * 1.5f && -dy > Math.abs(dx) * 2f
                        && infoSwipeFrom(downX, downY)
                        && !(panel == 2 && inPaneAt(downX, downY) && queueScroll.canScrollVertically(1))) {
                    if (-dy < Ui.dpf(INFO_SWIPE_DP)) return false;
                    showWideInfo(true);
                    infoSwallow = true;
                    return true;
                }
                if (!WIDE_INFO_PANE && wideInfoAllowed() && dy < -slop * 1.5f && -dy > Math.abs(dx) * 1.3f) {
                    // (the player scrolls up under the finger, the song info following it)
                    wideInfoDrag = true; wideInfoFrom = wideInfoK; downY = e.getY();
                    if (wideInfoAnim != null) wideInfoAnim.cancel();
                    wideInfo().bind(Player.track, false);
                    return true;
                }
                if (flipHolds(downX, downY)) {
                    if (Math.hypot(dx, dy) <= slop * 1.5f) return false;
                    // turned over: the album's songs scroll up and down there; any other drag goes nowhere (no page
                    // turn, no closing, and no song played by a finger lifted on its row)
                    boolean vertical = Math.abs(dy) > Math.abs(dx);
                    return !(vertical && albumBack.scroll.canScrollVertically(dy < 0 ? 1 : -1));
                }
                if (startSheetDrag(e, dx, dy)) return true;
                // (with the sheet up nothing else starts: its list scrolls, the compact player takes taps)
                if (sheetZone != ZONE_NONE && sheetK > 0.001f) return false;
                if (startPaging(e, dx, dy)) return true;
                boolean inPanel = panel != 0 && downY > panelRect.top && downY < panelRect.bottom && (!land || downX < panelRect.right);
                if (!dragging && !seek.scrubbing && !inPanel && closeDragAllowed() && dy > slop * 1.5f && dy > Math.abs(dx) * 1.3f && openP > 0.95f) {
                    dragging = true;
                    downY = e.getY();
                    return true;
                }
                return false;
            }
        }
        return false;
    }

    /** Is (x, y) where the live lyric line goes, with no line shown there (none yet, or the song has none)? */
    private boolean emptyLineHit(float x, float y) {
        if (nowLine.getVisibility() == VISIBLE || !Settings.pref(getContext(), "lyrics", true)) return false;
        if (!fullBleed && !wide) return false;
        if (nowLineRect.width() < 1f || nowLineRect.height() < 1f) return false;
        float cx = x - content.getLeft() - content.getTranslationX(), cy = y - content.getTop() - content.getTranslationY();
        // (the bottom two rows of it: where the line sits, not the cover above it)
        float top = Math.max(nowLineRect.top, nowLineRect.bottom - Ui.dpf(56));
        return cx >= nowLineRect.left && cx <= nowLineRect.right && cy >= top && cy <= nowLineRect.bottom;
    }

    /** Is (x, y) in the right pane (lyrics / the queue) of the wide split? */
    private boolean inPaneAt(float x, float y) {
        float ox = getWidth() - content.getMeasuredWidth();
        return panel != 0 && y > panelRect.top && y < panelRect.bottom && x - ox > panelRect.left;
    }

    /** A drag down closes the player: not while the queue sheet is up or moving, nor with the cover turned over. */
    private boolean closeDragAllowed() {
        // (user 2026-12-01: the full-window player on a window with the split does not close by dragging down; it
        // goes back to the split with its button, the way it came)
        if (!side && wide && tabletWindow()) return false;
        return !sheetDragging && sheetK <= 0.001f && flipK <= 0.001f && flipTo <= 0f;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (vt != null) vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); sheetDragging = false;
                sheetZone = sheetZoneAt(downX, downY);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (infoSwallow) return true;
                if (wideInfoDrag) { setWideInfoK(wideInfoFrom - (e.getY() - downY) / Math.max(1f, getHeight())); return true; }
                if (wideInfoK > 0.99f) return true;
                if (flipHolds(downX, downY)) return true;
                // (a touch on the bare stage comes here without the intercept: a swipe up raises the song info too)
                if (!paging && !dragging && !sheetDragging && wideInfoAllowed()) {
                    float dy = e.getY() - downY, dx = e.getX() - downX;
                    if (WIDE_INFO_PANE && dy < -Ui.dpf(INFO_SWIPE_DP) && -dy > Math.abs(dx) * 2f) {
                        showWideInfo(true);
                        infoSwallow = true;
                        return true;
                    }
                    // (the old way, the player scrolling away under the song info: only with the pane off; it was what
                    // still ran on a short swipe and drew the song info over the whole player, user 2026-12-01 "버그")
                    if (!WIDE_INFO_PANE && dy < -slop * 1.5f && -dy > Math.abs(dx) * 1.3f) {
                        wideInfoDrag = true; wideInfoFrom = wideInfoK; downY = e.getY();
                        if (wideInfoAnim != null) wideInfoAnim.cancel();
                        wideInfo().bind(Player.track, false);
                        return true;
                    }
                }
                if (sheetDragging || startSheetDrag(e, e.getX() - downX, e.getY() - downY)) {
                    if (sheetDragging) dragSheet(e);
                    return true;
                }
                if (sheetZone != ZONE_NONE && sheetK > 0.001f) return true;
                if (paging || startPaging(e, e.getX() - downX, e.getY() - downY)) {
                    dragSwipe(e);
                    return true;
                }
                if (!dragging && !paging && closeDragAllowed() && e.getY() - downY > slop) {
                    dragging = true; downY = e.getY();
                    // (user 12-03, recording, "내릴때 가운데 줄이 여전히": the pages widened with the finger by their margin
                    // only, their rows still laid out for the narrow width, so a hard edge showed in the middle as the panel
                    // came down; they take the whole width at once under a still as the drag starts, as closing does,
                    // and the panel comes down over the real pages)
                    if (side && !widenedForDrag) { widenedForDrag = true; main.squeezePlayer(0, SPLIT_CLOSE_MS); }
                }
                if (dragging) {
                    if (dragAnim != null) dragAnim.cancel();
                    dragY = Math.max(0, e.getY() - downY);
                    main.onPlayerProgress(openP * fullK * (1f - Ui.clamp(dragY / getHeight(), 0f, 1f) * 0.6f));
                    if (side) main.splitDrag(sideDragK());
                    invalidate();
                    content.invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (infoSwallow) { infoSwallow = false; return true; }
                if (wideInfoDrag) {
                    wideInfoDrag = false;
                    float vy = 0;
                    if (vt != null) { vt.computeCurrentVelocity(1000); vy = vt.getYVelocity(); }
                    // (a flick decides; else past a quarter of the way from where it started)
                    boolean up = vy < -900 || (vy <= 900 && (wideInfoFrom < 0.5f ? wideInfoK > 0.25f : wideInfoK > 0.75f));
                    animateWideInfo(up ? 1f : 0f);
                    return true;
                }
                if (wideInfoK > 0.99f) {
                    // up: a tap above it lowers it
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && Math.hypot(e.getX() - downX, e.getY() - downY) < slop) showWideInfo(false);
                    return true;
                }
                boolean sheetUp = fullBleed && (sheetK > 0.001f || panel == 2);
                if (sheetDragging) {
                    releaseSheet();
                } else if (paging) {
                    releaseSwipe();
                } else if (dragging) {
                    float vy = 0;
                    if (vt != null) { vt.computeCurrentVelocity(1000); vy = vt.getYVelocity(); }
                    dragging = false;
                    if (dragY > getHeight() * 0.16f || vy > 1400) {
                        close();
                    } else {
                        // (let go short: the pages make room for the panel again)
                        if (widenedForDrag && side) main.squeezePlayer(sideInset(((View) getParent()).getWidth()), SPLIT_OPEN_MS);
                        widenedForDrag = false;
                        dragAnim = Ui.animate(dragY, 0f, 380, Ui.EMPHASIZED, a -> {
                            dragY = (float) a.getAnimatedValue();
                            main.onPlayerProgress(openP * fullK);
                            if (side) main.splitDrag(sideDragK());
                            invalidate();
                            content.invalidate();
                        });
                    }
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP && openP > 0.9f && !sheetUp
                        && Math.hypot(e.getX() - downX, e.getY() - downY) < slop && flipHolds(downX, downY) && flipHolds(e.getX(), e.getY())) {
                    // a tap while it turns turns it back (turned over, the back's own views take the taps)
                    toggleFlip();
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP && openP > 0.9f && !sheetUp && panel == 0
                        && Math.hypot(e.getX() - downX, e.getY() - downY) < slop && emptyLineHit(downX, downY)) {
                    // (user 2026-12-01, "가사 없어도 가사 나올부분 누르면 가사모드로 넘어가게": where the live line would be,
                    // a tap opens the lyrics page though no line is shown; it says when the song has none)
                    setPanel(1);
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP && openP > 0.9f && !sheetUp
                        && Math.hypot(e.getX() - downX, e.getY() - downY) < slop && flipHit(downX, downY)) {
                    // full-bleed cover page: a tap on the cover does nothing (U1 4.5: a long press turns it over; the
                    // lyrics open from the live line, the menu or back's way out)
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP && openP > 0.9f && !sheetUp
                        && Math.hypot(e.getX() - downX, e.getY() - downY) < slop
                        && coverHit(downX, downY) && coverHit(e.getX(), e.getY())) {
                    // Tap album cover: open lyrics (or queue if lyrics are disabled); tap again to return (on a wide window
                    // the pane comes in beside the cover and controls, and they glide back to the centre)
                    if (wide) {
                        // stage 2 ↔ 3 (U1 6.4 / 6.5: in stage 3 the cover goes back to the full window)
                        setPanel(panel == 0 ? lyricsOrQueue() : 0);
                    } else if (panel == 0) {
                        // (full-bleed: the cover page's cover takes no tap, U1 4.5)
                        if (!fullBleed) setPanel(lyricsOrQueue());
                    } else {
                        setPanel(0);
                    }
                }
                if (vt != null) { vt.recycle(); vt = null; }
                return true;
            }
        }
        return true;
    }

    private final BroadcastReceiver volumeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            if (vol != null) vol.sync();
        }
    };
    private boolean volumeRxRegistered;

    /** TalkBack's touch exploration turned on: the lyrics page's controls come back and stay; off: they may hide again. */
    private final android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener exploreL = on -> {
        if (on) resetChrome();
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am != null) am.addTouchExplorationStateChangeListener(exploreL);
        if (!volumeRxRegistered) {
            try {
                IntentFilter f = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
                if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(volumeRx, f, Context.RECEIVER_EXPORTED);
                else getContext().registerReceiver(volumeRx, f);
                volumeRxRegistered = true;
            } catch (Throwable ignored) {}
        }
        readPowerSave();
        if (!powerRxRegistered) {
            try {
                IntentFilter f = new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
                if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(powerRx, f, Context.RECEIVER_NOT_EXPORTED);
                else getContext().registerReceiver(powerRx, f);
                powerRxRegistered = true;
            } catch (Throwable ignored) {}
        }
    }
    private boolean powerRxRegistered;

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (slideAnim != null) slideAnim.cancel();
        endSlide();
        // (U1 9: nothing of this window's player keeps running or holds it after it is gone)
        removeCallbacks(ticker);
        tickerRunning = false;
        for (Runnable r : new Runnable[]{rebuildRefl, swapTimeout, swipeHoldTimeout, flipPress}) removeCallbacks(r);
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am != null) am.removeTouchExplorationStateChangeListener(exploreL);
        if (volumeRxRegistered) {
            try { getContext().unregisterReceiver(volumeRx); } catch (Throwable ignored) {}
            volumeRxRegistered = false;
        }
        if (powerRxRegistered) {
            try { getContext().unregisterReceiver(powerRx); } catch (Throwable ignored) {}
            powerRxRegistered = false;
        }
        Player.listeners.remove(playerL);
        Player.trackListeners.remove(trackL);
    }

    /** Compact pill showing active BT/USB DAC codec + bit/kHz and Hi-Res / Master shimmer styling. */
    /**
     * The quality line (codec and BPM). Player Compose migration, phase 1: the letters are drawn by Compose
     * ({@link PlayerBadge}); this View keeps the size, the step of the text that fits and the tap (the Sound sheet).
     */
    private static final class AudioBadge extends FrameLayout {
        /** The player, for its ink on the light plateau. */
        NowPlaying np;
        /** The text drawn now: the longest of {@link #steps} that fits (chosen when measured). */
        private String text = "";
        private String[] steps = {"", "", ""};
        private int tier;
        /** Rainbow letters whatever the tier (the setting). */
        boolean rainbow;
        /** The letters, in Compose. */
        final PlayerBadge look = new PlayerBadge();

        AudioBadge(Context c) {
            super(c);
            addView(look.view(c), new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            sync();
        }

        boolean hasText() { return steps[0] != null && !steps[0].isEmpty(); }

        /** What the letters show, handed to Compose (the player calls invalidate after it changes the rainbow or its ink). */
        private void sync() {
            if (look == null) return;
            look.np = np;
            look.setText(text);
            look.setTier(tier);
            look.setRainbow(rainbow);
            look.redraw();
        }

        @Override public void invalidate() {
            super.invalidate();
            sync();
        }

        /** (the moving letters stop while hidden; shown again, they move again) */
        @Override public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            if (look != null) look.setShown(isVisible);
        }

        /** The tap is the badge's (the Sound sheet), not the letters'. */
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) { return true; }

        void update(String[] st, int newTier) {
            if (st == null || st.length == 0) st = new String[]{"", "", ""};
            if (st.length < 3) {
                // (fewer steps (the tempo alone): the last repeated)
                String[] p = new String[3];
                for (int i = 0; i < 3; i++) p[i] = st[Math.min(i, st.length - 1)];
                st = p;
            }
            if (java.util.Arrays.equals(st, steps) && newTier == tier) return;
            steps = st.clone();
            for (int i = 0; i < steps.length; i++) if (steps[i] == null) steps[i] = "";
            text = steps[0];
            tier = newTier;
            requestLayout();
            invalidate();
        }

        private int widthOf(String t) { return look.widthOf(t); }

        @Override protected void onMeasure(int ws, int hs) {
            int maxW = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(ws);
            int h = MeasureSpec.getSize(hs);
            // the longest step that fits the room (the shortest when none does)
            String pick = steps[steps.length - 1];
            for (String t : steps) if (widthOf(t) <= maxW) { pick = t; break; }
            text = pick;
            int tw = widthOf(pick);
            int w = Math.min(maxW, Math.max(Ui.dp(40), tw));
            setMeasuredDimension(w, h);
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            if (look != null && !pick.equals(look.getText())) look.setText(pick);
        }
    }

    // ================================================================ frosted device & 4-button action pill
    /**
     * Output-device pill ({@link #chip}) and 4-button action pill ({@link #actionPill}) on the same frosted glass as the
     * bars ({@link Ui#barTint()}, {@link Ui#glassT}). As {@link #actionPill} it also draws the spring-animated capsules
     * behind the buttons that are on. No lens, refraction, rim light or highlight (user 2026-12-02: no Apple-style glass).
     */
    // (user 2026-12-01, "유리 영역도 좀 꾸미고": the dark glass took a tint of the cover rising from the bottom, a light
    // along its top edge and a bright top rim; user 2026-12-02 found the rim Apple-like: the light and rim are gone, and
    // the cover's colours are now washed through every glass surface by Glass itself)

    private final class GlassChip extends LinearLayout {
        private final Glass.Surface pill = new Glass.Surface();
        private final RectF bounds = new RectF();
        private final RectF capRect = new RectF();
        private final Paint capFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RenderNode localBg = new android.graphics.RenderNode("chip-bg");
        boolean isActionPill;
        /** Full-window info card: rounded card of darker frosted glass, so white text stays legible over the cover. */
        boolean card;
        /** A full capsule (h / 2), as One UI's Now Bar: the full window's song strip (user 2026-12-01, "pill 곡률 one ui"). */
        boolean capsule;
        /** Phone strip (full-bleed layout): a dark sheet with round top corners and a grabber, past the window's bottom. */
        boolean sheet;
        /** No glass behind it: only its icon and text (the output name on the full-bleed phone player). */
        boolean flat;

        // critically damped (no bounce): the capsule behind a button that is on grows in and out
        private final Ui.Spring[] actSprings = {
                new Ui.Spring(420f, 1.0f, 0.002f),
                new Ui.Spring(420f, 1.0f, 0.002f),
                new Ui.Spring(420f, 1.0f, 0.002f),
                new Ui.Spring(420f, 1.0f, 0.002f)
        };

        GlassChip(Context c) {
            super(c);
            setWillNotDraw(false);
            pill.padDp = 12f;
            pill.shadowAlpha = 0.14f;
            pill.moving = true;
            for (Ui.Spring s : actSprings) s.onUpdate = this::invalidate;
        }

        /**
         * A button in the pill was pressed. (User 2026-12-02: the refracting drop that glided to it, stretched by its
         * speed, and the glass swelling under the finger were Apple's liquid glass; the press is now only the button's
         * own scale dip ({@link #popButton}) and its capsule.)
         */
        void pulseAt(View btn) {
            invalidate();
        }

        private final Path plateauClip = new Path();
        private final RectF plateauRim = new RectF();
        private final Paint plateauFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] plateauLocA = new int[2], plateauLocB = new int[2];

        /**
         * User 2026-12-02 ("가사를 펼쳤을때의 배경을 플래토에 적용"): the plateau's ground is the background the open
         * lyrics have, the album-art blur with its glows, at the place the card sits; dark theme with the lyrics' veil
         * over it, light theme with the light frost (dark ink stays).
         */
        private void drawPlateauLyricsBg(Canvas c, float r) {
            plateauClip.reset();
            plateauClip.addRoundRect(bounds, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(plateauClip);
            NowPlaying.this.getLocationInWindow(plateauLocA);
            getLocationInWindow(plateauLocB);
            float dx = plateauLocA[0] - plateauLocB[0], dy = plateauLocA[1] - plateauLocB[1];
            // (user 2026-12-02, "플레이어 플래토에 깊이감있는 블러" → "미러를 흐리게 보이게 하고 위쪽에 그라데이션": on the
            // phone the card shows what lies behind it, the background and the cover's mirror, blurred, and its top edge
            // melts into the mirror above it: the blur, the shade and the rim come in over its first PLATEAU_FADE_DP)
            boolean depth = PLATEAU_MIRROR_BG && fullBleed;
            float fadeB = bounds.top + Math.min(bounds.height() * 0.5f, Ui.dpf(PLATEAU_FADE_DP));
            if (depth && PLATEAU_SOLID) {
                // (user 2026-12-03, "플래토 전체에 삼성뮤직 배경처럼 글로우를 주라고 투명도 있게": the mirror behind it as it
                // is, no blur, and over it the cover's glow, PLATEAU_GLOW_ALPHA opaque)
                c.save();
                c.translate(dx, dy);
                drawImmersiveBack(c, 1f);
                drawImmersiveMirror(c, 1f);
                c.restore();
                int ly = c.saveLayerAlpha(bounds, Math.round(255 * PLATEAU_GLOW_ALPHA));
                drawPlateauGlowFace(c);
                c.restoreToCount(ly);
                c.restore();
                plateauFill.setShader(null);
                plateauFill.setStyle(Paint.Style.STROKE);
                plateauFill.setStrokeWidth(Ui.dpf(1));
                plateauFill.setColor(0x5CFFFFFF);
                plateauRim.set(bounds);
                plateauRim.inset(Ui.dpf(0.5f), Ui.dpf(0.5f));
                c.drawRoundRect(plateauRim, r, r, plateauFill);
                return;
            }
            if (depth) {
                // the sharp mirror at the very top, where the card begins
                c.save();
                c.translate(dx, dy);
                drawImmersiveBack(c, 1f);
                drawImmersiveMirror(c, 1f);
                c.restore();
                int ly = c.saveLayer(bounds, null);
                drawBehindBlurred(c, dx, dy);
                fadeIn(c, fadeB);
                c.restoreToCount(ly);
            } else {
                c.save();
                c.translate(dx, dy);
                // (user 2026-12-02 on the 폴드 울트라's full window, "전체화면 플래토 뒤에 이상한 블러 있음": the album
                // background is laid over the player's own rect, which on the wide full window does not start at its left
                // edge, so the card's left part showed a grey band past it; the card takes the background over the whole
                // player, as the screen shows it around the card)
                drawImmersiveBackWhole(c);
                c.restore();
                if (PLATEAU_SOLID) {
                    // (user 12-03 on the 폴드 울트라's full window, "플래토 뒤 이상한 블러": the plateau there is the same
                    // see-through glow of the cover as on the phone, over what is behind it)
                    int ly = c.saveLayerAlpha(bounds, Math.round(255 * PLATEAU_GLOW_ALPHA));
                    drawPlateauGlowFace(c);
                    c.restoreToCount(ly);
                    c.restore();
                    plateauFill.setShader(null);
                    plateauFill.setStyle(Paint.Style.STROKE);
                    plateauFill.setStrokeWidth(Ui.dpf(1));
                    plateauFill.setColor(0x5CFFFFFF);
                    plateauRim.set(bounds);
                    plateauRim.inset(Ui.dpf(0.5f), Ui.dpf(0.5f));
                    c.drawRoundRect(plateauRim, r, r, plateauFill);
                    return;
                }
            }
            plateauFill.setStyle(Paint.Style.FILL);
            plateauFill.setColor(Ui.dark ? Ui.alpha(0xFF000000, depth ? stageScrim() * 0.8f : stageScrim()) : LIGHT_PLATEAU);
            if (depth) {
                int ly = c.saveLayer(bounds, null);
                c.drawRect(bounds, plateauFill);
                fadeIn(c, fadeB);
                c.restoreToCount(ly);
            } else c.drawRect(bounds, plateauFill);
            c.restore();
            plateauFill.setStyle(Paint.Style.STROKE);
            plateauFill.setStrokeWidth(Ui.dpf(1));
            plateauFill.setColor(0x5CFFFFFF);
            plateauRim.set(bounds);
            plateauRim.inset(Ui.dpf(0.5f), Ui.dpf(0.5f));
            if (depth) {
                int ly = c.saveLayer(bounds, null);
                c.drawRoundRect(plateauRim, r, r, plateauFill);
                fadeIn(c, fadeB);
                c.restoreToCount(ly);
            } else c.drawRoundRect(plateauRim, r, r, plateauFill);
        }

        /** The glow's lights: how far they drift (share of the card), their speeds (radians a second), and the frame step. */
        static final float GLOW_DRIFT = 0.22f;
        private final double[] GLOW_SPEED = {0.31, 0.23, 0.27, 0.19};
        static final long GLOW_FRAME_MS = 50;

        /**
         * The plateau's glow (Samsung Music's player background): the theme's card colour, and over it a soft light of
         * each of the cover's four colours from its corner (top left, top right, bottom left, bottom right).
         */
        private void drawPlateauGlowFace(Canvas c) {
            plateauFill.setStyle(Paint.Style.FILL);
            plateauFill.setShader(null);
            plateauFill.setColor(plateauSolid());
            c.drawRect(bounds, plateauFill);
            int[] p = currentPalette();
            float w = bounds.width(), h = bounds.height(), rad = Math.max(w, h) * 0.62f;
            float[][] at = {{0.05f, 0.1f}, {0.95f, 0f}, {0.1f, 1f}, {0.9f, 0.95f}};
            // (user 12-03 12:42, "플래토 배경 고정이야? 움직이게 해줘": while the song plays the four lights drift slowly,
            // each on its own loop (Samsung Music's flowing colours), calm, ~20 frames a second; still while paused)
            boolean flow = Player.playing && isShown();
            double t = (flow ? android.os.SystemClock.uptimeMillis() : glowPausedAt) / 1000.0;
            if (flow) glowPausedAt = android.os.SystemClock.uptimeMillis();
            for (int i = 0; i < 4; i++) {
                float[] hsv = new float[3];
                android.graphics.Color.colorToHSV(p[i], hsv);
                hsv[1] = Math.min(1f, hsv[1] * 1.5f + 0.1f);
                hsv[2] = Ui.dark ? Ui.clamp(hsv[2], 0.35f, 0.6f) : Math.max(hsv[2], 0.85f);
                int col = android.graphics.Color.HSVToColor(hsv);
                if (!Ui.dark) col = Ui.mix(col, 0xFFF8F6FA, 0.2f);
                double ph = i * 1.7, sp = GLOW_SPEED[i];
                float fx = at[i][0] + GLOW_DRIFT * (float) Math.sin(t * sp + ph) * (at[i][0] < 0.5f ? 1f : -1f);
                float fy = at[i][1] + GLOW_DRIFT * 1.4f * (float) Math.cos(t * sp * 0.8 + ph * 1.3) * (at[i][1] < 0.5f ? 1f : -1f);
                float cx = bounds.left + w * fx, cy = bounds.top + h * fy;
                float rr = rad * (1f + 0.12f * (float) Math.sin(t * sp * 0.6 + ph * 0.7));
                plateauFill.setShader(new android.graphics.RadialGradient(cx, cy, rr,
                        new int[]{col, Ui.alpha(col, 0.55f), col & 0x00FFFFFF}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
                c.drawRect(bounds, plateauFill);
            }
            plateauFill.setShader(null);
            if (flow) postInvalidateDelayed(GLOW_FRAME_MS);
        }
        /** Where the glow's lights stood when the song was paused (uptime), so they rest there. */
        private long glowPausedAt;

        /** Keeps what was drawn in the current layer from nothing at the card's top to all of it at {@code endY}. */
        private void fadeIn(Canvas c, float endY) {
            plateauMask.setShader(new LinearGradient(0, bounds.top, 0, endY, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
            c.drawRect(bounds, plateauMask);
        }

        /** The background and the mirror behind the card, blurred (a hardware canvas; drawn as they are otherwise). */
        private void drawBehindBlurred(Canvas c, float dx, float dy) {
            int w = getWidth(), h = getHeight();
            if (!c.isHardwareAccelerated() || w <= 0 || h <= 0) {
                c.save();
                c.translate(dx, dy);
                drawImmersiveBack(c, 1f);
                drawImmersiveMirror(c, 1f);
                c.restore();
                return;
            }
            // (user 12-03 12:24, turned upright from the phone on its side: "그상태에서 회전하니까 플래토 안": the node kept the
            // blurred layer of the card's old size, a lighter block with a hard edge inside the card; a new size takes a
            // new node)
            int pad0 = Math.round(Ui.dpf(PLATEAU_BLUR_DP) * 3f);
            if (behindNode != null && (behindW != w + 2 * pad0 || behindH != h + 2 * pad0)) { behindNode.discardDisplayList(); behindNode = null; }
            behindW = w + 2 * pad0;
            behindH = h + 2 * pad0;
            if (behindNode == null) {
                behindNode = new android.graphics.RenderNode("plateau-behind");
                float rad = Ui.dpf(PLATEAU_BLUR_DP);
                behindNode.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(rad, rad, Shader.TileMode.CLAMP));
            }
            // (user 2026-12-02, "플래토 양옆 왜이러지?": a blur the card's own size had nothing past its sides to take in, so
            // a lighter band ran down each side; what is behind is recorded a few blur radii wider and taller and the
            // card's part of it shown)
            int pad = Math.round(Ui.dpf(PLATEAU_BLUR_DP) * 3f);
            behindNode.setPosition(0, 0, w + 2 * pad, h + 2 * pad);
            android.graphics.RecordingCanvas rc = behindNode.beginRecording(w + 2 * pad, h + 2 * pad);
            try {
                rc.translate(dx + pad, dy + pad);
                drawImmersiveBack(rc, 1f);
                drawImmersiveMirror(rc, 1f);
            } finally {
                behindNode.endRecording();
            }
            int sv = c.save();
            c.clipRect(0, 0, w, h);
            c.translate(-pad, -pad);
            c.drawRenderNode(behindNode);
            c.restoreToCount(sv);
        }
        private android.graphics.RenderNode behindNode;
        private int behindW, behindH;
        private final Paint plateauMask = new Paint();
        { plateauMask.setBlendMode(android.graphics.BlendMode.DST_IN); }

        void updateTargets(boolean b0, boolean b1, boolean b2, boolean b3, boolean animate) {
            boolean[] targets = {b0, b1, b2, b3};
            for (int i = 0; i < 4; i++) {
                float t = targets[i] ? 1f : 0f;
                if (animate && isAttachedToWindow()) actSprings[i].to(t);
                else actSprings[i].snap(t);
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (flat && !isActionPill && !card) return;
            bounds.set(0, 0, w, h);
            boolean sh = sheet && isActionPill;
            float r = capsule ? Ui.shapeR(bounds.width(), h) : card ? Ui.dpf(22) : sh ? Ui.dpf(24) : Ui.shapeR(bounds.width(), h);
            // the queue sheet reaches far past the window's bottom while it is down: only the part on screen (and the
            // round bottom corners just under it) is glass, so the glass costs no more than the strip did
            if (sh && getParent() instanceof View) {
                float onScreen = ((View) getParent()).getHeight() - (getTop() + getTranslationY());
                float sheetB = Math.max(r * 2f, Math.min(h, onScreen + r + 1f));
                // (user 2026-12-01, "하단바 카드 섹션으로, 폭 플레이어 플래토에 맞추기": down, the strip is a card as wide
                // as the glass plateau, round on all sides; rising, it widens into the sheet)
                float sk = Ui.clamp(sheetK, 0f, 1f);
                float in = STRIP_IN * (1f - sk);
                // (it is laid out 1px past each side of the window)
                bounds.left = in + Math.min(1f, in); bounds.right = w - in - Math.min(1f, in);
                bounds.bottom = Ui.lerp(Math.min(sheetB, Ui.dpf(stripHDp())), sheetB, sk);
            }
            if (this == infoCard && PLATEAU_LYRICS_BG && IMMERSIVE && artBmp != null && !artBmp.isRecycled()) {
                drawPlateauLyricsBg(c, r);
                return;
            }
            pill.shapes(bounds, r, null, 0, null, 0);
            pill.rawTint = card || sh;
            if (card || sh) {
                // (the card's text and controls are white: its glass stays dark in the light theme too, else the theme's
                // white frost behind white text over a light reflection leaves nothing to read)
                // (user 2026-12-01: the card read as a dark slab: less tint, more blur, so the reflection shows through)
                // (user 2026-12-01, "곡정보 눈에 안띈다 ... 플래토 디자인으로": the strip and its sheet are the plateau's
                // dark glass in both themes, so the song info's white text reads on it)
                // (light theme: the plateau and the strips are light frost; the phone strip darkens as it rises
                // into the queue sheet, see stripInk)
                pill.tint = Ui.dark ? 0x6B101014 : this == infoCard ? LIGHT_PLATEAU
                        : Ui.mix(0x6B101014, LIGHT_PLATEAU, stripInk);
                pill.blurDp = 28f;
                // (user 2026-12-01, "정보카드 눈에 안뵘": a clearer rim and shadow set the card off the background)
                pill.strokeColor = 0x5CFFFFFF;
                pill.padDp = 12f;
                pill.shadowAlpha = 0.30f;
            } else if (isActionPill) {
                // light frost over the player's blurred backdrop
                pill.tint = Ui.alpha(0xFFFFFFFF, Ui.dark ? 0.06f : 0.12f);
                pill.blurDp = 5.5f;
                pill.strokeColor = 0x58FFFFFF;
                pill.padDp = 16f;
                pill.shadowAlpha = 0.10f;
            } else {
                pill.tint = Ui.barTint();
                pill.blurDp = Ui.barBlur();
                pill.strokeColor = Ui.glassStroke();
                pill.padDp = 12f;
                pill.shadowAlpha = 0.14f;
            }
            // (user 2026-12-02, "플래토에 앨범 강조색 블러를 좀 세게 줘봐": the plateau carries the cover's colours strongly)
            pill.washScale = this == infoCard ? PLATEAU_WASH : 1f;
            pill.alpha = 1f;
            if (bgRecorded && c.isHardwareAccelerated()) {
                float pad = Ui.dpf(pill.blurDp) * 2f + Ui.dpf(pill.padDp);
                int rw = (int) Math.ceil(w + pad * 2), rh = (int) Math.ceil(h + pad * 2);
                localBg.setPosition((int) -pad, (int) -pad, (int) -pad + rw, (int) -pad + rh);
                android.graphics.RecordingCanvas brc = localBg.beginRecording(rw, rh);
                try {
                    // (where it is drawn: the queue sheet moves by translation)
                    brc.translate(-(getLeft() + getTranslationX()) + pad, -(getTop() + getTranslationY()) + pad);
                    brc.drawRenderNode(bgNode);
                } finally {
                    localBg.endRecording();
                }
                pill.extra = localBg;
            } else {
                pill.extra = null;
            }
            pill.draw(c, this, null);
            if (sh) {
                // the grab handle, brighter as the sheet comes up
                capFill.setColor(Ui.alpha(stripInk(0xCCFFFFFF), 0.35f + 0.65f * Ui.clamp(sheetK, 0f, 1f)));
                float gw = Ui.dpf(36), gh = Ui.dpf(5), gy = Ui.dpf(7);
                capRect.set(bounds.centerX() - gw / 2f, gy, bounds.centerX() + gw / 2f, gy + gh);
                c.drawRoundRect(capRect, gh / 2f, gh / 2f, capFill);
            }

            // capsules behind the buttons that are on (wide, never squeezed into ovals on the two-button tablet pill)
            if (isActionPill) {
                View[] btns = {lyricsBtn, shuffleBtn, repeatBtn, queueBtn};
                int visCount = 0;
                for (View b : btns) if (b != null && b.getVisibility() == VISIBLE) visCount++;
                // (a plain One UI selection fill: no white rim around it)
                int baseFill = stripInk(0x34FFFFFF);
                float insetY = Ui.dpf(5.5f);
                float capH = sh ? Ui.dpf(40) : Math.max(Ui.dpf(32), h - insetY * 2f);
                float segW = w / (float) Math.max(1, visCount);
                float capBaseW = Math.max(capH, Math.min(Ui.dpf(60), segW - Ui.dpf(8)));

                // (critically damped, no bounce)
                for (int i = 0; i < 4; i++) {
                    float k = Ui.clamp(actSprings[i].value, 0f, 1f);
                    if (k <= 0.01f) continue;
                    View b = btns[i];
                    if (b == null || b.getVisibility() != VISIBLE) continue;
                    float cx = (b.getLeft() + b.getRight()) * 0.5f - getLeft();
                    if (cx < 0 || cx > w) continue;   // button lives outside the pill (two-pane layout)
                    float cy = (b.getTop() + b.getBottom()) * 0.5f - getTop();
                    float cw = Math.max(capH * 0.92f, capBaseW * Ui.lerp(0.86f, 1.0f, k));
                    float ch = capH * Ui.lerp(0.88f, 1.0f, k);
                    float cr = ch * 0.5f;
                    capRect.set(cx - cw * 0.5f, cy - ch * 0.5f, cx + cw * 0.5f, cy + ch * 0.5f);
                    capFill.setColor(Ui.alpha(baseFill, ((baseFill >>> 24) / 255f) * k));
                    c.drawRoundRect(capRect, cr, cr, capFill);
                }
            }
        }
    }

    // ================================================================ live lyric line
    /**
     * The lyric line being sung, over the full-bleed phone cover's reflection just above the title (U1 3.4), until the
     * lyrics page is opened. 22sp, up to three lines growing upward (then 19sp, 17sp, then an ellipsis); where it climbs
     * onto the cover a soft dark band behind it keeps it readable. Between sung lines (intro, breaks) a note; for lyrics
     * without timing a quiet "View lyrics". Nothing while the lyrics are looked up, none were found or they are off. A
     * tap opens the lyrics. A new line rises in as the old one rises out and fades (240 ms); it redraws only then.
     */
    /** The phone preview line's soft band behind it (its middle). */
    static final int PREVIEW_SCRIM = 0x8C000000;

    private final class NowLine extends View {
        private Lyrics.Result res;
        /** The song {@link #res} belongs to (null: none yet, or still being looked up). */
        String forId;
        /** The song whose lookup has answered (null: none yet); with {@link #res} null, that song has no lyrics. */
        String answeredId;
        private int idx = -2;
        /** The sung line shown now (null: none, a break, or lyrics without timing). */
        String text;
        /** What stands in for a line: the note between sung lines, "View lyrics" for lyrics without timing (null: none). */
        String hint;
        private StaticLayout cur, old;
        private float swapK = 1f;
        private ValueAnimator swapAnim;
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        /** The compact block's single line (over the queue sheet: one line as before U1, 17sp). */
        private final TextPaint tpc = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private StaticLayout curC, oldC;
        private int laidW = -1;
        private boolean laidWide;
        private final Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);

        NowLine(Context c) {
            super(c);
            for (TextPaint p : new TextPaint[]{tp, tpc}) {
                p.setTypeface(Ui.semibold);
                p.setColor(0xFFFFFFFF);
                p.setShadowLayer(Ui.dpf(8), 0, Ui.dpf(1), 0x99000000);
            }
            tp.setTextSize(Ui.sp(20));
            tpc.setTextSize(Ui.sp(17));
            setVisibility(GONE);
            // TalkBack: it reads the line (drawn on the canvas, see setPosition) and says a double-tap opens the lyrics
            setAccessibilityDelegate(new AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, host.getContext().getString(R.string.set_lyrics)));
                }
            });
        }

        /** {@code r}: the playing song's lookup result (null: none found, or the lookup started over). */
        void set(Lyrics.Result r) {
            forId = null;
            res = r != null && !r.lines.isEmpty() ? r : null;
            if (accLine != null) {
                accLine.setRes(res != null && res.synced ? res : null);
                Player.Track tr = Player.track;
                accLine.setTitle(tr == null || tr.name == null ? "" : tr.name);
            }
            idx = -2;
            text = null;
            hint = null;
            setContentDescription(null);
            cur = old = curC = oldC = null;
            nextText = null; nextL = null;
            transText = null; transL = null;
            pronText = null; pronL = null;
            if (swapAnim != null) swapAnim.cancel();
            swapK = 1f;
            if (res != null && !res.synced) {
                // lyrics without timing: a quiet way into them
                hint = getContext().getString(R.string.np_view_lyrics);
                setContentDescription(hint);
                cur = layout(hint, true);
                curC = layoutCompact(hint);
            } else if (res != null) {
                setPosition(Player.position());
            }
            sync();
            invalidate();
            // (two columns: the card and the lines above it are centred together on the cover, so the card moves when
            // the song gets or loses its lines)
            boolean lines = res != null && res.synced;
            boolean tr = lines && Lyrics.showKoreanSubtitles(getContext()) && anyTrans(res);
            if (lines != hasLines || tr != hasTrans) { hasLines = lines; hasTrans = tr; NowPlaying.this.requestLayout(); }
        }

        /** The song has timed lines (the preview shows up to three rows). */
        boolean hasLines;
        /** Its lines carry translations, shown under the sung line (user 2026-12-01, "가사 미리보기 번역까지는 보여주기"). */
        boolean hasTrans;

        private boolean anyTrans(Lyrics.Result r) {
            for (Lyrics.Line l : r.lines) if (l.trans != null && !l.trans.trim().isEmpty()) return true;
            return false;
        }

        /** The sung line's translation, under it, quieter (null: none). */
        private String transText;
        private StaticLayout transL;

        private String transOf(int i) {
            if (res == null || i < 0 || !Lyrics.showKoreanSubtitles(getContext())) return null;
            Lyrics.Line l = res.lines.get(i);
            String t = l.trans == null ? "" : l.trans.trim();
            return t.isEmpty() || t.equalsIgnoreCase(l.text == null ? "" : l.text.trim()) ? null : t;
        }

        private StaticLayout layoutTrans() {
            if (transText == null || text == null) return null;
            // (user 2026-12-02, "가사 미리보기 번역도 두줄까지(총 네줄)": the translation's own 15sp rows in the height the
            // sung line leaves, up to two)
            float h = getHeight() > 0 ? getHeight() : nowLineRect.height();
            float used = cur != null ? cur.getHeight() + Ui.dpf(2) : 0f;
            int left = h <= 0f ? 2 : (int) ((h - used) / (Ui.sp(subSp()) * 1.05f * 1.2f));
            // (user 12-03, "번역보다 발음이 우선됨 / 싱 끄면 걍 원문만 나옴": with the bigger sung line the room counted here
            // came out empty and the translation was dropped while the pronunciation, not counted, still showed; the
            // translation always keeps one row, the pronunciation only gets what is left after it)
            if (left <= 0) left = 1;
            int w = Math.max(1, getWidth() > 0 ? getWidth() : (int) nowLineRect.width());
            TextPaint p = new TextPaint(tp);
            p.setTextSize(Ui.sp(subSp()));
            p.setTypeface(Ui.medium);
            p.setColor(0xE6FFFFFF);
            return StaticLayout.Builder.obtain(transText, 0, transText.length(), p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(Math.min(2, left)).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0, 1.05f).build();
        }

        /** Rows under the sung line: its translation, its pronunciation (Sing on), then (two columns) the lines coming. */
        private float belowH() {
            return (transL != null ? transL.getHeight() + Ui.dpf(2) : 0f) + (pronL != null ? pronL.getHeight() + Ui.dpf(2) : 0f)
                    + (nextL != null && previewNext() ? nextL.getHeight() : 0f);
        }

        /**
         * The sung line's size: on the wide player the full lyrics view's own (user 12-03, "가사 크기 걍 가사 전체화면이랑 같아도
         * 될듯"), on the phone 22sp.
         */
        private float lineSp() { return wide && !fullBleed && lyrics != null ? lyrics.baseSp : 22f; }
        /** The translation's and the pronunciation's size under it. */
        private float subSp() { return wide && !fullBleed && lyrics != null ? lyrics.baseSp * TRANS_SIZE_K : 15f; }

        /** The sung line's pronunciation, under its translation, only while Sing is on (user 12-03, "sing 켰을때 발음까지"). */
        private String pronText;
        private StaticLayout pronL;

        private String pronOf(int i) {
            if (res == null || i < 0 || lyrics == null || !LyricsPron.shown(getContext()) || !lyrics.singOn()) return null;
            String t = res.lines.get(i).pron;
            return t == null || t.trim().isEmpty() ? null : t.trim();
        }

        private StaticLayout layoutPron() {
            if (pronText == null || text == null) return null;
            // (the translation comes first: the pronunciation only in the rows left under it)
            float h = getHeight() > 0 ? getHeight() : nowLineRect.height();
            float used = (cur != null ? cur.getHeight() + Ui.dpf(2) : 0f) + (transL != null ? transL.getHeight() + Ui.dpf(2) : 0f);
            int left = h <= 0f ? 2 : (int) ((h - used) / (Ui.sp(subSp()) * 1.05f * 1.2f));
            if (transL != null && left <= 0) return null;
            int w = Math.max(1, getWidth() > 0 ? getWidth() : (int) nowLineRect.width());
            TextPaint p = new TextPaint(tp);
            p.setTextSize(Ui.sp(subSp()));
            p.setTypeface(Ui.medium);
            p.setColor(0xB3FFFFFF);
            return StaticLayout.Builder.obtain(pronText, 0, pronText.length(), p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(transL != null ? Math.max(1, Math.min(2, left)) : 2).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0, 1.05f).build();
        }

        /** Sing or the lyrics' size changed: the line laid out again. */
        void relayoutLine() {
            if (!hasContent()) return;
            String shown = text != null ? text : hint;
            cur = layout(shown, text == null && hint != null && !"♪".equals(hint));
            curC = layoutCompact(shown);
            transL = layoutTrans();
            pronText = pronOf(idx);
            pronL = layoutPron();
            nextL = layoutNext();
            old = oldC = null;
            invalidate();
        }

        /** The lookup for {@code id} answered (with or without lyrics). */
        void answered(String id) { answeredId = id; forId = id; }

        /** How far the sung line is along its words (user 2026-12-01: word sync on the cover page too); -1: no word timing. */
        float sung = -1f;

        void setPosition(long rawPos) {
            if (res == null || !res.synced) return;
            Player.Track t = Player.track;
            long off = t == null ? 0L : Lyrics.syncOffsetMs(getContext(), t.id);
            long at = Math.max(0L, rawPos + off);
            int i = Lyrics.lineAt(res, at);
            float k = i < 0 ? -1f : wordProgress(res.lines.get(i), at);
            // (user 2026-12-01, "단어 단위": lyrics timed by the line only fill along the line too, evenly by letters from
            // its start to its end, or the next line's start; a long gap is not sung through: at most 0.45 s a letter)
            if (k < 0f && i >= 0) k = estimatedProgress(res, i, at);
            if (i == idx) {
                // (forward only, unless the song jumped back: see onDraw)
                if (k > sung + 0.002f || sung - k > 0.15f) { sung = k; if (isShown()) invalidate(); }
                return;
            }
            sung = k;
            idx = i;
            String s = i < 0 ? null : res.lines.get(i).text.trim();
            text = s == null || s.isEmpty() || "♪".equals(s) ? null : s;
            // (before the first line and in the breaks between them: a note)
            hint = text == null ? "♪" : null;
            String shown = text != null ? text : hint;
            setContentDescription(text);
            old = cur;
            oldC = curC;
            cur = layout(shown, false);
            curC = layoutCompact(shown);
            transText = transOf(i);
            transL = layoutTrans();
            pronText = pronOf(i);
            pronL = layoutPron();
            nextText = upcoming(i);
            nextL = layoutNext();
            sync();
            if (swapAnim != null) swapAnim.cancel();
            if (isShown() && old != null) {
                swapK = 0f;
                swapAnim = Ui.animate(0f, 1f, 240, Ui.EMPHASIZED, a -> { swapK = (float) a.getAnimatedValue(); invalidate(); });
            } else {
                swapK = 1f;
            }
            invalidate();
        }

        /**
         * User 2026-12-01 ("전체화면 가사 미리보기 세줄 안뜸"): in the two-column full window the lines after the sung one
         * follow under it, quieter, up to three rows in all.
         */
        private String nextText;
        private StaticLayout nextL;
        // (user 12-03, "여유공간 최대 세줄이랬지만 다음 가사가 나오고 있음. 그건 아님": the room is for the sung line, its
        // translation and its pronunciation; the lines coming are not shown)
        private boolean previewNext() { return false; }

        private String upcoming(int i) {
            if (res == null || i < -1) return null;
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (int j = Math.max(0, i + 1); j < res.lines.size() && n < 2; j++) {
                String s = res.lines.get(j).text.trim();
                if (s.isEmpty() || "♪".equals(s)) continue;
                if (n > 0) b.append('\n');
                b.append(s);
                n++;
            }
            return n == 0 ? null : b.toString();
        }

        private StaticLayout layoutNext() {
            if (!previewNext() || nextText == null) return null;
            int left = rowRoom() - (cur != null ? cur.getLineCount() : 0) - (transL != null ? transL.getLineCount() : 0);
            if (left <= 0) return null;
            int w = Math.max(1, getWidth() > 0 ? getWidth() : (int) nowLineRect.width());
            TextPaint p = new TextPaint(tp);
            p.setColor(0x66FFFFFF);
            return StaticLayout.Builder.obtain(nextText, 0, nextText.length(), p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(left).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0, 1.05f).build();
        }

        /** Lines the line may wrap to: three in the phone layout, two on wide screens. */
        private int maxLines() {
            boolean tr = transText != null && text != null;
            // (the sung line and its translation first; the lines coming only where the height has room to spare)
            return Math.max(1, Math.min(rowRoom() - (tr ? 1 : 0), tr ? 2 : fullBleed || (wide && twoCol) ? 3 : 2));
        }

        /** Rows of the 22sp line that the view's height holds, at most 3 (user 2026-12-02, "가사 줄 수 제한 넣어줘"). */
        private int rowRoom() {
            float h = getHeight() > 0 ? getHeight() : nowLineRect.height();
            if (h <= 0f) return 3;
            return Math.max(1, Math.min(3, (int) (h / (Ui.sp(lineSp()) * 1.05f * 1.2f))));
        }

        /**
         * The line laid out: 22sp up to {@link #maxLines} lines; longer (phone layout), 19sp, then 17sp, and an ellipsis
         * only when even that does not fit. The "View lyrics" hint: 15sp, quieter.
         */
        private StaticLayout layout(String s, boolean quiet) {
            int w = Math.max(1, getWidth() > 0 ? getWidth() : (int) nowLineRect.width());
            laidW = w;
            laidWide = !fullBleed;
            // (user 2026-12-02, "가사를 중앙정렬하지 말까 그냥?" → "그래": left-aligned, as the lyrics are; the line opening
            // into the lyrics keeps its left edge)
            Layout.Alignment al = Layout.Alignment.ALIGN_NORMAL;
            int max = maxLines();
            if (quiet) {
                TextPaint q = new TextPaint(tp);
                q.setTextSize(Ui.sp(15));
                q.setTypeface(Ui.medium);
                q.setColor(0x99FFFFFF);
                return StaticLayout.Builder.obtain(s, 0, s.length(), q, w).setAlignment(al)
                        .setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).build();
            }
            // (user 2026-12-02, "그러면 가사 미리보기 크기도 조금 조절": left-aligned it reads as a caption over the card, a step
            // smaller: 20sp, then 18, 16)
            // (user 2026-12-02, "조금 키워주지?": a step back up, 22sp, then 20, 18)
            float[] sizes = fullBleed ? new float[]{22, 20, 18} : new float[]{lineSp()};
            for (float sz : sizes) {
                TextPaint p = new TextPaint(tp);
                p.setTextSize(Ui.sp(sz));
                StaticLayout l = StaticLayout.Builder.obtain(s, 0, s.length(), p, w).setAlignment(al)
                        .setLineSpacing(0, 1.05f).build();
                if (l.getLineCount() <= max) return l;
            }
            TextPaint p = new TextPaint(tp);
            p.setTextSize(Ui.sp(sizes[sizes.length - 1]));
            return StaticLayout.Builder.obtain(s, 0, s.length(), p, w).setAlignment(al)
                    .setMaxLines(max).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0, 1.05f).build();
        }

        private StaticLayout layoutCompact(String s) {
            int w = Math.max(1, getWidth() > 0 ? getWidth() : (int) nowLineRect.width());
            return StaticLayout.Builder.obtain(s, 0, s.length(), tpc, w).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).build();
        }

        /** Width of the widest line drawn now (0: nothing). */
        float textWidth() {
            StaticLayout l = cur != null ? cur : old;
            return l == null ? 0f : widthOf(l);
        }

        /** Something to show: a sung line, the note between them, or the "View lyrics" hint. */
        boolean hasContent() { return text != null || hint != null; }

        /**
         * Shown on the cover page of the full-bleed phone player when there is something to show (and between the cover
         * and the title of the wide full-window player, U1 6.4), and on top of the
         * compact player over the queue sheet (from either page). Hidden as INVISIBLE: showing it again lays nothing out.
         */
        private boolean strongShadow;

        void sync() {
            // (v4 mock-up: over a cover white at its foot the line needs a stronger, softer shadow)
            if (strongShadow != wide) {
                strongShadow = wide;
                for (TextPaint p : new TextPaint[]{tp, tpc}) {
                    if (wide) p.setShadowLayer(Ui.dpf(12), 0, Ui.dpf(1), 0xB3000000);
                    else p.setShadowLayer(Ui.dpf(8), 0, Ui.dpf(1), 0x99000000);
                }
                invalidate();
            }
            boolean show = hasContent() && Settings.pref(getContext(), "lyrics", true)
                    && (fullBleed ? sheetK > 0.001f || (panel != 2 && (mode < 0.5f || (lineEntry && mode < 0.95f)))
                    : wide && (lineEntry ? sideK < 0.95f : mode < 0.5f && sideK < 0.5f));
            int v = show ? VISIBLE : INVISIBLE;
            if (getVisibility() != v) setVisibility(v);
            if (v != VISIBLE) hideAccLine();
        }

        /** The preview's line is Accompanist's ({@link PlayerLyricsAcc#ON}, timed lyrics). */
        boolean accPreview() { return PlayerLyricsAcc.ON && res != null && res.synced && accLineView != null; }

        long effectivePos(long rawPos) {
            Player.Track t = Player.track;
            return Math.max(0L, rawPos + (t == null ? 0L : Lyrics.syncOffsetMs(getContext(), t.id)));
        }

        void hideAccLine() {
            if (accLineView != null && accLineView.getVisibility() != GONE) accLineView.setVisibility(GONE);
        }

        /** Puts Accompanist's line over this view, as this view is placed and shown, at {@code a}. */
        private void syncAccLine(float a) {
            View v = accLineView;
            // (user 12-03 22:24, "세줄이면 아래 조금 잘림": room above for a line that wraps; the text sits at the bottom)
            // (user 12-03 22:41, a phone on its side, the preview "상단바랑 붙고": that room stops at the status bar)
            int l = getLeft(), r = getRight(), b = getBottom(), t = Math.min(b - 1, Math.max(getTop() - Ui.dp(96), Ui.statusInset));
            if (v.getLeft() != l || v.getTop() != t || v.getRight() != r || v.getBottom() != b || v.isLayoutRequested()) {
                v.measure(MeasureSpec.makeMeasureSpec(r - l, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(b - t, MeasureSpec.EXACTLY));
                v.layout(l, t, r, b);
            }
            v.setTranslationX(getTranslationX());
            v.setTranslationY(getTranslationY());
            v.setPivotX(getPivotX()); v.setPivotY(getPivotY());
            v.setScaleX(getScaleX()); v.setScaleY(getScaleY());
            v.setAlpha(getAlpha() * a);
            accLine.setLineSp(fullBleed ? 22f : lineSp());
            accLine.setSubSp(subSp());
            accLine.setPhonetic(lyrics != null && lyrics.singOn() && lyrics.singOffered());
            if (v.getVisibility() != VISIBLE) v.setVisibility(VISIBLE);
        }

        /** The compact block's pill was drawn last frame (one more frame clears it). */
        boolean compactDrawn;
        private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pill = new RectF();

        /** The widest line of {@code l}. */
        private float widthOf(StaticLayout l) {
            float w = 0f;
            for (int i = 0; i < l.getLineCount(); i++) w = Math.max(w, l.getLineWidth(i));
            return w;
        }

        /** Height of what is drawn now (0: nothing), from the view's bottom up. */
        float drawnHeight() {
            StaticLayout l = cur != null ? cur : old;
            return l == null ? 0f : l.getHeight() + belowH();
        }

        /**
         * User 12-03 22:41 ("가로 회전했을때 ... 미리보기가 안나옴. 누르다 보면 나오긴", "세로로 돌아오면 미리보기가 실종됨"):
         * Accompanist's line followed this view only when this view drew; moved, shown again or turned with nothing to
         * redraw, it stayed hidden or where it was. It follows every frame now.
         */
        private final android.view.ViewTreeObserver.OnPreDrawListener accFollow = () -> {
            if (accLineView == null) return true;
            float ck = fullBleed ? Ui.clamp(sheetK, 0f, 1f) : 0f;
            if (isShown() && getWidth() > 0 && accPreview() && 1f - ck > 0.001f) syncAccLine(1f - ck);
            else hideAccLine();
            return true;
        };

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(accFollow);
        }

        @Override protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnPreDrawListener(accFollow);
            super.onDetachedFromWindow();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            if ((w != laidW || laidWide == fullBleed) && hasContent()) {
                String shown = text != null ? text : hint;
                cur = layout(shown, text == null && hint != null && !"♪".equals(hint));
                curC = layoutCompact(shown);
                transL = layoutTrans();
                pronL = layoutPron();
                nextL = layoutNext();
                old = oldC = null;
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            // (the view is three lines tall over the reflection and the cover: only where something is drawn opens the
            // lyrics, the rest is the cover's)
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && e.getY() < getHeight() - drawnHeight() - Ui.dpf(8)) return false;
            return super.onTouchEvent(e);
        }

        /** {@link #sung} for the line shown now at {@code rawPos} (-1: no fill), as {@link #setPosition} works it out. */
        private float sungAt(long rawPos) {
            if (res == null || !res.synced || idx < 0 || idx >= res.lines.size()) return -1f;
            Player.Track t = Player.track;
            long at = Math.max(0L, rawPos + (t == null ? 0L : Lyrics.syncOffsetMs(getContext(), t.id)));
            float k = wordProgress(res.lines.get(idx), at);
            return k < 0f ? estimatedProgress(res, idx, at) : k;
        }

        @Override protected void onDraw(Canvas c) {
            // L1 (user 2026-12-01, "단어단위 미리보기 조금 버벅임"): the 100 ms ticker moved the fill in steps; while a line is
            // being sung it follows the clock every frame, as the lyrics page does. Small steps back (the position being
            // corrected from the player) are not drawn, so the fill does not shiver
            if (sung >= 0f && sung < 1f && text != null && Player.playing && isShown()) {
                float k = sungAt(Player.position());
                if (k >= 0f && (k > sung || sung - k > 0.15f)) sung = k;
                if (sung < 1f) postInvalidateOnAnimation();
            }
            float h = getHeight(), rise = Ui.dpf(8);
            // over the queue sheet: a dark pill behind the single compact line, centred in it (only an offset)
            float ck = fullBleed ? Ui.clamp(sheetK, 0f, 1f) : 0f;
            compactDrawn = ck > 0f;
            StaticLayout refC = curC != null ? curC : oldC;
            if (ck > 0f && refC != null) {
                float lw = widthOf(refC), th = refC.getHeight();
                float dx = (getWidth() - lw) / 2f, dy = -Ui.dpf(10);
                float pad = Ui.dpf(16), padV = Ui.dpf(8.5f);
                pill.set(dx - pad, h + dy - th - padV, dx + lw + pad, h + dy + padV);
                pillPaint.setColor(Ui.alpha(0x52000000, ck));
                c.drawRoundRect(pill, Ui.shapeR(pill.width(), pill.height()), Ui.shapeR(pill.width(), pill.height()), pillPaint);
                int sc = c.save();
                c.translate(dx, dy);
                drawSwap(c, curC, oldC, tpc, h, rise, ck);
                c.restoreToCount(sc);
            }
            float fa = 1f - ck;
            if (accPreview() && fa > 0.001f) {
                // (user 12-03 21:20: the sung line is Accompanist's, as on the lyrics page; only a hint is drawn here)
                syncAccLine(fa);
                // (user 12-03 22:47, "음표랑 저 맨위 작사작곡 이런게 겹침": the break's ♪ is Accompanist's dots too; nothing
                // of the old line is drawn over it)
                return;
            } else hideAccLine();
            if (fa <= 0.001f) return;
            // where the line climbs onto the cover: a dark band behind it, fading out above and below
            float th = drawnHeight();
            if ((fullBleed || wide) && th > 0f) {
                float textTop = getTop() + h - th;
                // the cover where it is drawn now (paused it is smaller than its slot: user 2026-12-01, a band hanging
                // under the cover and off to one side), in this view's parent's coordinates
                // (in the controls' own coordinates, as the container draws them: user 2026-12-01, the wide stage drew the
                // band off to the left by the controls' centring offset)
                float cs = base.width() > 0 ? rect.width() / base.width() : 1f;
                float ox = rect.left + (base.centerX() - content.getWidth() / 2f - base.left) * cs;
                float cl = (art.left - ox) / cs, cr = (art.right - ox) / cs, cb = (art.bottom - rect.top) / cs;
                // (wide: only where the line actually lies over the cover, and only across the cover)
                // (two columns: the line is in the right column, never over the cover: user 2026-12-01, a dark block
                // beside the line)
                // (user 2026-12-01: the full window keeps the lines under the cover, so no band there: it was drawn off the
                // cover's edges)
                // (user 2026-12-01, "플레이어-미러 효과 이상한 블러(가사 강조때문에 생긴거) 원복": the dark band behind the
                // preview line read as an odd blur over the mirror; gone again, the line keeps its text shadow)
                boolean overCover = false;
                // (user 2026-12-01, "이거 가사 생각보다 안보임": the line mostly lies over the bright mirror under the cover,
                // where no band was drawn; a soft band wherever it is on the phone, a little deeper, feathered wider)
                if (overCover) {
                    // (user 2026-12-01, "가사배경 겁나 이상함": a 30dp ramp up to a 55% black read as a hard-edged band over the
                    // light mirror; now a long, eased feather (an ease-in-out curve in 8 stops) from 90dp above the line to
                    // the text, fading out again 40dp under it (behind the card), so no edge shows)
                    float t0 = h - th - Ui.dpf(90), t1 = h + Ui.dpf(40);
                    int sa = Ui.alpha(PREVIEW_SCRIM, fa);
                    float tx = (h - th - t0) / (t1 - t0), tb = (h - t0) / (t1 - t0);
                    int n = 6;
                    int[] cols = new int[n + 3];
                    float[] at = new float[n + 3];
                    for (int i = 0; i <= n; i++) {
                        float u = i / (float) n;
                        at[i] = tx * u;
                        cols[i] = Ui.alpha(sa, u * u * (3f - 2f * u));
                    }
                    at[n + 1] = tb; cols[n + 1] = sa;
                    at[n + 2] = 1f; cols[n + 2] = 0x00000000;
                    scrim.setShader(new LinearGradient(0, t0, 0, t1, cols, at, Shader.TileMode.CLAMP));
                    if (wide) c.drawRect(Math.max(0f, cl - getLeft()), t0, Math.min(getWidth(), cr - getLeft()), Math.min(t1, cb - getTop()), scrim);
                    else c.drawRect(-getLeft(), t0, getWidth() + getLeft(), t1, scrim);
                }
            }
            float bh = belowH();
            if (bh > 0f && text != null) {
                // the sung line above its translation and the ones coming, the block bottom-aligned
                int sc = c.save();
                c.translate(0, -bh);
                drawSwap(c, cur, old, tp, h, rise, fa);
                c.restoreToCount(sc);
                float y = h - bh + rise * (1f - swapK);
                for (StaticLayout l : new StaticLayout[]{transL, pronL, previewNext() ? nextL : null}) {
                    if (l == null) continue;
                    if (l == transL || l == pronL) y += Ui.dpf(2);
                    sc = c.save();
                    c.translate(0, y);
                    int base = l.getPaint().getColor() >>> 24;
                    l.getPaint().setAlpha((int) (base * swapK * fa));
                    fadeShadow((TextPaint) l.getPaint(), swapK * fa);
                    l.draw(c);
                    fadeShadow((TextPaint) l.getPaint(), 1f);
                    l.getPaint().setAlpha(base);
                    c.restoreToCount(sc);
                    y += l.getHeight();
                }
                return;
            }
            drawSwap(c, cur, old, tp, h, rise, fa);
        }

        /** The old line rising out and the new one rising in, bottom-aligned, at {@code a} opacity. */
        private void drawSwap(Canvas c, StaticLayout now, StaticLayout before, TextPaint p, float h, float rise, float a) {
            if (before != null && swapK < 1f) {
                c.save();
                c.translate(0, h - before.getHeight() - rise * swapK);
                int base0 = before.getPaint().getColor() >>> 24;
                before.getPaint().setAlpha((int) (Math.max(base0, 1) * (1f - swapK) * a));
                // (user 2026-12-01, "가사 미리보기 사라질때 그림자? 이상한거 지나가는거": a see-through shadow colour keeps
                // its own alpha whatever the paint's, so the outgoing line's shadow rose away at full strength, a dark
                // ghost of the line; the shadow fades with the line now)
                fadeShadow(before.getPaint(), (1f - swapK) * a);
                before.draw(c);
                fadeShadow(before.getPaint(), 1f);
                before.getPaint().setAlpha(base0);
                c.restore();
            }
            if (now != null) {
                c.save();
                c.translate(0, h - now.getHeight() + rise * (1f - swapK));
                int base = now.getPaint().getColor() >>> 24;
                boolean fill = sung >= 0f && text != null && (now == cur || now == curC);
                fadeShadow(now.getPaint(), swapK * a);
                if (fill) {
                    // the words not yet sung dimmer, the sung ones full white, row by row with a soft edge
                    now.getPaint().setAlpha((int) (0x80 * swapK * a));
                    now.draw(c);
                    drawSung(c, now, sung, (int) (Math.max(base, 1) * swapK * a));
                } else {
                    now.getPaint().setAlpha((int) (Math.max(base, 1) * swapK * a));
                    now.draw(c);
                }
                now.getPaint().setAlpha(base);
                fadeShadow(now.getPaint(), 1f);
                c.restore();
            }
        }

        /** The line's shadow at {@code k} of its strength (a shadow colour with its own alpha ignores the paint's). */
        private void fadeShadow(TextPaint p, float k) {
            float r = strongShadow ? Ui.dpf(12) : Ui.dpf(8);
            int col = strongShadow ? 0xB3000000 : 0x99000000;
            p.setShadowLayer(r, 0, Ui.dpf(1), Ui.alpha(col, k));
        }

        /** The sung part of {@code l} ({@code k} of its rows' total width, row after row) at {@code alpha}. */
        private void drawSung(Canvas c, StaticLayout l, float k, int alpha) {
            if (k <= 0.001f) return;
            TextPaint p = l.getPaint();
            int rows = l.getLineCount();
            float total = 0f;
            for (int r = 0; r < rows; r++) total += Math.max(1f, l.getLineWidth(r));
            float filled = total * Ui.clamp(k, 0f, 1f), acc = 0f, feather = Ui.dpf(14);
            p.setAlpha(alpha);
            for (int r = 0; r < rows && filled > acc; r++) {
                float rw = Math.max(1f, l.getLineWidth(r)), left = l.getLineLeft(r);
                c.save();
                if (filled >= acc + rw) {
                    c.clipRect(left - Ui.dpf(4), l.getLineTop(r), left + rw + Ui.dpf(4), l.getLineBottom(r));
                    l.draw(c);
                } else {
                    float edge = left + (filled - acc);
                    c.clipRect(left - Ui.dpf(4), l.getLineTop(r), edge + feather * 0.45f, l.getLineBottom(r));
                    p.setShader(new LinearGradient(edge - feather, 0, edge + feather * 0.45f, 0,
                            new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                    l.draw(c);
                    p.setShader(null);
                }
                c.restore();
                acc += rw;
            }
        }
    }

    /** 0..1 along {@code line}'s words at {@code pos} (by characters, as the lyrics page fills); -1 without word timing. */
    static float estimatedProgress(Lyrics.Result r, int i, long pos) {
        Lyrics.Line line = r.lines.get(i);
        String t = line.text == null ? "" : line.text.trim();
        if (t.isEmpty() || "♪".equals(t)) return -1f;
        long end = line.explicitEnd ? line.endTime : i + 1 < r.lines.size() ? r.lines.get(i + 1).time : line.time + 5000L;
        int letters = t.replaceAll("\\s", "").length();
        long span = Math.min(end - line.time, Math.max(800L, letters * 450L));
        if (span <= 0) return -1f;
        return Ui.clamp((pos - line.time) / (float) span, 0f, 1f);
    }

    static float wordProgress(Lyrics.Line line, long pos) {
        if (line.words == null || line.words.isEmpty()) return -1f;
        int total = 0;
        for (Lyrics.Word w : line.words) total += Math.max(1, w.text.length());
        if (total <= 0) return -1f;
        float filled = 0f;
        for (Lyrics.Word w : line.words) {
            int len = Math.max(1, w.text.length());
            if (pos >= w.start + w.duration) filled += len;
            else {
                if (pos > w.start) filled += len * Ui.clamp((pos - w.start) / (float) Math.max(1L, w.duration), 0f, 1f);
                break;
            }
        }
        return Ui.clamp(filled / total, 0f, 1f);
    }

    // ================================================================ seek bar
    /**
     * The progress bar. Player Compose migration, phase 1: the bar is drawn by Compose ({@link PlayerSeek}); this View
     * keeps its place, the played share, the scrub under the finger, the thumb's spring and the waves' strength.
     */
    static final class Seek extends FrameLayout {
        float frac;
        boolean scrubbing;
        final Ui.Spring thick = new Ui.Spring(600f, 0.8f, 0.002f);
        NowPlaying np;
        /** The bar, in Compose. */
        final PlayerSeek look;

        Seek(Context c) {
            super(c);
            look = new PlayerSeek(this);
            addView(look.view(c), new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            thick.onUpdate = this::invalidate;
        }

        /** 1 = in the compact player over the queue sheet: the waves keep low, under the title row. */
        float flat;

        void setFlat(float f) {
            if (f == flat) return;
            flat = f;
            invalidate();
        }

        /** Where the bar's line runs, from the view's top: near its bottom (the wave rises above it), for both bars. */
        float lineY() { return Math.max(Ui.dpf(6), getHeight() - Ui.dpf(7)); }

        /** Every change the player makes (the share, the look, the ink) is drawn again in Compose. */
        @Override public void invalidate() {
            super.invalidate();
            if (look != null) look.redraw();
        }

        @Override public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            if (look != null) look.setShown(isVisible);
        }

        /** The touch is the bar's (the scrub), not the picture's. */
        @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }

        @Override protected void onMeasure(int ws, int hs) {
            super.onMeasure(ws, hs);
            // (the size the player gives it, as the View had: the picture fills it)
            int w = getDefaultSize(getSuggestedMinimumWidth(), ws), h = getDefaultSize(getSuggestedMinimumHeight(), hs);
            setMeasuredDimension(w, h);
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        /** {@code white} as the player inks it ({@link NowPlaying#ink}). */
        int ink(int white) { return np != null ? np.ink(white) : white; }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float pad = Ui.dpf(10);
            float f = Ui.clamp((e.getX() - pad) / (getWidth() - pad * 2), 0f, 1f);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    scrubbing = true;
                    thick.to(1f);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    frac = f;
                    if (Player.track != null) updateTimes();
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    frac = f;
                    if (Player.track != null) Player.seek((long) (f * Player.track.duration));
                    // fall through
                case MotionEvent.ACTION_CANCEL:
                    scrubbing = false;
                    thick.to(0f);
                    return true;
            }
            return true;
        }

        // ---- G style: wave seek bar (port of OneTaskBar 9.0 MediaWave); drawn by PlayerSeek ----
        /** Wave strength 0..1, eases with play / pause (0.26 s). */
        float waveK;
        long waveLast;
        final long waveT0 = SystemClock.uptimeMillis();

        /** Height of one wave layer at t (0..1 along the played part) and its slope, as in MediaWave.Height. */
        static float waveHeight(double t, double phase, int layer, float[] slope) {
            double angle = Math.PI * t, frequency = Math.PI * (4.2 + layer * .6);
            double osc = frequency * t - phase * (1 + layer * .12) + layer * 1.8;
            double env = Math.sin(angle), level = .71 + .29 * Math.sin(osc);
            slope[0] = (float) (Math.PI * Math.sin(2 * angle) * level + env * env * .29 * frequency * Math.cos(osc));
            return (float) (env * env * level);
        }

        /**
         * The waves' height over a played part {@code len} px long (U1 3.5): never more than half of it, so right after a
         * song starts the few played pixels do not carry a full-height wave (a thin spike above the thumb); from
         * {@code len = 2 * amp} on, the full height.
         */
        static float waveAmp(float amp, float len) { return Math.max(0f, Math.min(amp, len * 0.5f)); }

        private void updateTimes() {
            ViewGroup parent = (ViewGroup) getParent();
            if (parent == null || !(parent.getParent() instanceof NowPlaying)) return;
            NowPlaying owner = (NowPlaying) parent.getParent();
            long pos = (long) (frac * Player.track.duration);
            owner.elapsed.setText(Ui.time(pos));
            owner.remain.setText(owner.showTotal ? Ui.time(Player.track.duration) : "-" + Ui.time(Player.track.duration - pos));
        }
    }

    // ================================================================ volume bar
    /**
     * Media volume: this phone's media stream (device music, in-app Spotify) or the Spotify Connect device's volume.
     * Quiet speaker · bar · loud speaker, drag or tap anywhere on it.
     */
    /**
     * Media volume (see above). Player Compose migration, phase 1: the bar is drawn by Compose ({@link PlayerVolume});
     * this View keeps its place, the volume it shows and the drag.
     */
    private final class VolumeBar extends FrameLayout implements PlayerVolume.Source {
        private float value = -1f;
        boolean dragging;
        /** The bar, in Compose. */
        private final PlayerVolume look;

        VolumeBar(Context c) {
            super(c);
            look = new PlayerVolume(this);
            addView(look.view(c), new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        @Override public float volume() { return value; }
        @Override public boolean dragging() { return dragging; }
        @Override public int inked(int white) { return ink(white); }

        /** Every change (the volume, the drag, the player's ink) is drawn again in Compose. */
        @Override public void invalidate() {
            super.invalidate();
            if (look != null) look.redraw();
        }

        /** The touch is the bar's (the drag), not the picture's. */
        @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }

        @Override protected void onMeasure(int ws, int hs) {
            int w = getDefaultSize(getSuggestedMinimumWidth(), ws), h = getDefaultSize(getSuggestedMinimumHeight(), hs);
            setMeasuredDimension(w, h);
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        void sync() {
            if (dragging) return;
            float v = Player.volume01(getContext());
            if (v != value) { value = v; invalidate(); }
        }

        private float left() { return PlayerVolume.left(); }
        private float right() { return PlayerVolume.right(getWidth()); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (value < 0) return false;
            float v = Ui.clamp((e.getX() - left()) / (right() - left()), 0f, 1f);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    dragging = true;
                    // fall through
                case MotionEvent.ACTION_MOVE:
                    value = v;
                    Player.setVolume01(getContext(), v, false);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    value = v;
                    Player.setVolume01(getContext(), v, true);
                    dragging = false;
                    invalidate();
                    return true;
            }
            return true;
        }
    }

    // ================================================================ lyrics
    /** Settings key: Sing (the pronunciation lines under the lyrics), off by default. */
    static final String SING_PREF = "lyr_sing";

    /** The translation's and the pronunciation's size, a share of the lyric line's. */
    static final float TRANS_SIZE_K = 0.7f;

    /** Unfolding lyrics: each line this much of the way later per line away from the sung one, at most the max. */
    static final float UNFOLD_STAGGER = 0.07f, UNFOLD_STAGGER_MAX = 0.4f;
    /** The share of the unfold the other lines wait for the shared line to come near its row. */
    static final float UNFOLD_WAIT = 0.45f;
    /** How far the lines start towards the sung line as they unfold. */
    // (user 2026-12-02 screen recording, "가사 애니메이션 추가 조정": at 34dp the line under the sung one ran over its
    // translation while it unfolded; 12dp keeps them apart)
    static final float UNFOLD_SLIDE_DP = 12f;

    /** The lyrics page's scroll spring (critically damped): about 0.75 s from line to line. */
    static final float LYRIC_SCROLL_STIFFNESS = 55f;

    /** F1: the "Lyrics size" setting (Settings > Lyrics), 0.8–1.5 of the usual size. */
    static final String PREF_LYRICS_SCALE = "lyrics_scale";
    static final float LYRICS_SCALE_MIN = 0.8f, LYRICS_SCALE_MAX = 1.5f;

    static float lyricsScale(Context c) {
        return Ui.clamp(MainActivity.prefs(c).getFloat(PREF_LYRICS_SCALE, 1f), LYRICS_SCALE_MIN, LYRICS_SCALE_MAX);
    }

    /** Settings: the lyric size changed. */
    void lyricsSizeChanged() { if (lyrics != null) lyrics.rescale(); }

    /**
     * The lyrics' own settings, opened from the button beside Sing (user 2026-12-01): size, the Korean translation and
     * the sync offset tuned in place (the menu stays open), and the whole lyrics settings page.
     */
    private void lyricsQuickMenu(RectF anchor) {
        Context c = getContext();
        Player.Track t = Player.track;
        List<GlassMenu.Entry> e = new ArrayList<>();
        java.util.function.Supplier<String> size = () -> " (" + Math.round(lyricsScale(c) * 100) + "%)";
        for (int d : new int[]{-1, 1}) {
            String name = c.getString(R.string.lyrics_size) + (d < 0 ? " −" : " +");
            GlassMenu.Entry s = new GlassMenu.Entry(name + size.get(), Icons.LYRICS, false, () -> {
                float x = Math.round((lyricsScale(c) + d * 0.05f) * 20f) / 20f;
                x = Math.max(LYRICS_SCALE_MIN, Math.min(LYRICS_SCALE_MAX, x));
                MainActivity.prefs(c).edit().putFloat(PREF_LYRICS_SCALE, x).apply();
                lyricsSizeChanged();
            });
            s.stays = true;
            s.retitle = () -> name + size.get();
            e.add(s);
        }
        if (Lyrics.isKoreanApp(c)) {
            boolean on = MainActivity.prefs(c).getBoolean(Lyrics.PREF_KO_TRANS, true);
            GlassMenu.Entry tr = new GlassMenu.Entry(c.getString(R.string.lyrics_ko_trans), Icons.GLOBE, on, () -> {
                MainActivity.prefs(c).edit().putBoolean(Lyrics.PREF_KO_TRANS, !on).apply();
                Lyrics.clearCache(c);
                loadLyrics();
                reloadNowLine();
            });
            tr.checkable = true;
            e.add(tr);
        }
        if (t != null && t.id != null) {
            java.util.function.Supplier<String> cur = () -> " (" + String.format(java.util.Locale.US, "%+.2fs", Lyrics.syncOffsetMs(c, t.id) / 1000f) + ")";
            for (int d : new int[]{-1, 1}) {
                String name = c.getString(R.string.lyrics_sync_offset) + (d < 0 ? " -0.25s" : " +0.25s");
                GlassMenu.Entry s = new GlassMenu.Entry(name + cur.get(), Icons.CLOCK, false, () -> {
                    Lyrics.setSyncOffsetMs(c, t.id, Lyrics.syncOffsetMs(c, t.id) + d * 250L);
                    lyrics.invalidate();
                });
                s.stays = true;
                s.retitle = () -> name + cur.get();
                e.add(s);
            }
        }
        // (moved from the player's more menu, user 2026-12-01 "더보기에서 가사기능 빼야지")
        if (t != null) {
            View v = lyrics;
            // (F1: a card of a few lyric lines, from the line the user picks)
            if (lyrics.res != null && lyrics.res.lines != null && !lyrics.res.lines.isEmpty())
                e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_share), Icons.LYRICS, false, () -> shareLyricsMenu(v, t)));
            // (user 2026-12-01, "시작부만 맞추면"): lyrics borrowed from another version start where the user says the
            // singing starts; the lines after it follow at the other version's spacing (LyricsBorrow)
            // ("the singing starts now": also its own button beside Aa for another version's lyrics; here always, user
            // 2026-12-03 "aa 확장메뉴에서는 가사 여기서 시작 무조건 보여줘")
            if (t.id != null && lyrics.res != null && lyrics.res.synced && LyricsBorrow.firstSung(lyrics.res) >= 0)
                e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_start_here), Icons.CLOCK, false, lyrics::startHere));
            if (t.id != null && LyricsBorrow.applies(lyrics.res)) {
                if (LyricsBorrow.savedStart(c, t.id) >= 0) {
                    e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_start_guess), Icons.CLOCK, false, () -> {
                        LyricsBorrow.clearStart(c, t.id);
                        loadLyrics();
                        reloadNowLine();
                    }));
                }
            }
            // (L1-H; user 2026-12-01, "일부 못찾아오는 노래들 내가 직접 후크할수 있게 해줘"): pick or link this song's lyrics by hand
            if (t.id != null && Settings.pref(c, "lyrics", true))
                e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_hook), Icons.LINK, false, () -> LyricsPick.show(main, t, lyrics.res)));
            // (Prism 9.5 A1A6: write or edit this song's lyrics; saved lyrics win over every online source)
            if (t.id != null && Settings.pref(c, "lyrics", true))
                e.add(new GlassMenu.Entry(c.getString(LyricsEdit.has(c, t) ? R.string.lyrics_edit_saved_entry : R.string.lyrics_edit), Icons.LYRICS, false,
                        () -> LyricsEdit.show(main, t, lyrics.res, null)));
            // (user 2026-12-01, "이거 나무위키라고? 그럴리 없는데"): where the lyrics, translation and pronunciation came from
            if (t.id != null && lyrics.res != null)
                e.add(new GlassMenu.Entry(c.getString(R.string.lyrics_info), Icons.INFO, false, () -> lyricsInfo(anchor, t)));
        }
        e.add(new GlassMenu.Entry(c.getString(R.string.set_lyrics), Icons.LYRICS, false, () -> { close(); main.push(new Settings.LyricsPage(main)); }));
        GlassMenu.sheet(main, anchor, c.getString(R.string.set_lyrics), e, null);
    }

    private final class LyricsView extends android.widget.FrameLayout {
        private Lyrics.Result res;
        private String message = "";
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint transTp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final List<StaticLayout> layouts = new ArrayList<>();
        private final List<StaticLayout> transLayouts = new ArrayList<>();
        /** L1: the Hangul pronunciation under a Japanese line (LyricsPron), below its translation. */
        private final TextPaint pronTp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final List<StaticLayout> pronLayouts = new ArrayList<>();
        private int laidW = -1;
        /** Text inset from the pane's left and right edges. */
        private int pad = Ui.dp(28), padR = Ui.dp(28);
        /**
         * User 12-03 14:31 ("가사 고정은 개뿔"): the split's lyrics beside the pages are the full screen's lyrics, same
         * edges, size and sung line's height in the window, so nothing moves when the player widens or narrows. Insets
         * (px, -1: the look's own) and the sung line's place in this view (px, NaN: its share of the height).
         */
        private int fixL = -1, fixR = -1;
        private float anchorPx = Float.NaN;

        void setFixedPlace(int l, int r, float anchorY) {
            if (l == fixL && r == fixR && (anchorY == anchorPx || (Float.isNaN(anchorY) && Float.isNaN(anchorPx)))) return;
            fixL = l;
            fixR = r;
            anchorPx = anchorY;
            int pl = fixL >= 0 ? fixL : Ui.dp(big ? 26 : 28), pr = fixR >= 0 ? fixR : pl;
            if (pl != pad || pr != padR) { pad = pl; padR = pr; laidW = -1; ensureLayouts(); nowLine.relayoutLine(); }
            if (res != null && SystemClock.uptimeMillis() > manualUntil) offset.snap(targetOffset());
            invalidate();
        }

        private float anchorY() { return Float.isNaN(anchorPx) ? vpTop + (vpBottom() - vpTop) * anchor : anchorPx; }
        private int current = -1;
        // (user 2026-12-01, "가사 전체화면시 다음 가사로 넘어갈때 너무 훅훅 넘어감": a softer spring, about 0.75 s with an
        // eased start and no overshoot, instead of 0.35 s; the lines below the sung one follow a little later, see lagY)
        private final Ui.Spring offset = new Ui.Spring(LYRIC_SCROLL_STIFFNESS, 1f, 0.5f);

        /** 0..1: the lines unfolding out of the preview line (1: at rest); see drawShared. */
        float unfold = 1f;
        /** The sung line is drawn by the player while unfolding (it is the preview line on its way), not here. */
        boolean sharing;
        /** Top of the sung line's block as last drawn, in this view (NaN: none yet). */
        float slotY = Float.NaN;

        // (sharing at 1 too: closing, the sung line is the player's from the first frame, so the copy of the page taken
        // for the fold has no second one of it, user 2026-12-02 "가사 확장 축소 할때 한글 이상하게 움직임")
        boolean unfolding() { return (unfold < 0.999f || sharing) && res != null && res.synced && current >= 0 && current < layouts.size(); }

        void setUnfold(float u, boolean share) {
            u = Ui.clamp(u, 0f, 1f);
            if (u == unfold && share == sharing) return;
            unfold = u;
            sharing = share;
            invalidate();
        }

        /** The sung line can be shared with the preview line (timed lyrics, a sung line, laid out). */
        boolean canShare() {
            // (the lyrics may not have been drawn yet when they open from the preview line: lay the lines out now)
            ensureLayouts();
            if (res == null || !res.synced || layouts.isEmpty()) return false;
            int i = Lyrics.lineAt(res, effectivePos(Player.position()));
            return i >= 0 && i < layouts.size();
        }

        /** The lyric size the sung line is laid out at. */
        float lineTextSize() { return tp.getTextSize(); }

        /** The sung line's left / top in this view, where it rests (the 1.03 of the sung line included). */
        float slotX() { return pad; }

        /**
         * The sung line and its translation with their top-left at {@code x, y} (the canvas's coordinates), at {@code s}
         * of their size: the preview line growing into the lyrics' sung line, or shrinking back.
         */
        void drawShared(Canvas c, float x, float y, float s, int previewW) {
            if (res == null || !res.synced || layouts.isEmpty()) return;
            long pos = effectivePos(Player.position());
            int i = current >= 0 && current < layouts.size() ? current : Lyrics.lineAt(res, pos);
            if (i < 0 || i >= layouts.size()) return;
            StaticLayout l = layouts.get(i);
            StaticLayout tl = i < transLayouts.size() ? transLayouts.get(i) : null;
            // (user 2026-12-02, "원어가 두줄이면 번역이 튐": the lyrics wrap the line at their width, the preview at its own,
            // so a line on two rows here was one there and the translation jumped up when the preview took over; on its
            // way the line wraps at a width going from the preview's (at its size) to the lyrics', so both ends match)
            float uw = Ui.clamp(unfold, 0f, 1f);
            if (previewW > 0 && s > 0.01f && uw < 0.999f) {
                int w0 = Math.max(1, Math.round(previewW / s));
                int ww = Math.max(1, Math.round(Ui.lerp(w0, l.getWidth(), uw)));
                if (ww != l.getWidth()) {
                    l = rewrap(l, ww);
                    if (tl != null) tl = rewrap(tl, ww);
                }
            }
            int sc = c.save();
            c.translate(x, y);
            c.scale(s, s);
            // (user 2026-12-02, "가사 확장 축소 할때 한글 이상하게 움직임": the sung line on its way is drawn as the lyrics
            // draw it at rest, more so the further it has come: its 1.03 focus size (the translation under it scaled with
            // it, as there), the translation's colour, and the pronunciation under it fading in (it popped in when the
            // lyrics took over, pushing nothing but jumping into view; the translation stepped by the 3%))
            float u = Ui.clamp(unfold, 0f, 1f);
            float fs = Ui.lerp(1f, Ui.lerp(1f, 1.03f, focusOf(i)), u);
            c.scale(fs, fs, 0f, l.getHeight() * 0.5f);
            drawFillingLine(c, l, lineProgress(res.lines.get(i), i, pos));
            tp.setShader(null);
            int subColor = Ui.mix(0x80FFFFFF, 0xE6FFFFFF, Math.max(focusOf(i), 0.35f));
            float below = l.getHeight();
            if (tl != null) {
                c.translate(0, below + transGap);
                transTp.setColor(Ui.mix(0xE6FFFFFF, subColor, u));
                tl.draw(c);
                below = tl.getHeight();
            }
            StaticLayout pl = i < pronLayouts.size() ? pronLayouts.get(i) : null;
            if (pl != null && u > 0.004f) {
                c.translate(0, below + transGap);
                pronTp.setColor(Ui.alpha(subColor, u * u));
                pl.draw(c);
            }
            c.restoreToCount(sc);
        }

        /** {@code l}'s text and paint wrapped at {@code w} (the last one is kept: the shared line asks every frame). */
        private StaticLayout rewrap(StaticLayout l, int w) {
            CharSequence t = l.getText();
            if (rewrapSrc == l && rewrapW == w && rewrapOut != null) return rewrapOut;
            if (rewrapSrc2 == l && rewrapW2 == w && rewrapOut2 != null) return rewrapOut2;
            StaticLayout out = StaticLayout.Builder.obtain(t, 0, t.length(), l.getPaint(), w)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0, 1.05f).build();
            rewrapSrc2 = rewrapSrc; rewrapW2 = rewrapW; rewrapOut2 = rewrapOut;
            rewrapSrc = l; rewrapW = w; rewrapOut = out;
            return out;
        }
        private StaticLayout rewrapSrc, rewrapOut, rewrapSrc2, rewrapOut2;
        private int rewrapW = -1, rewrapW2 = -1;

        /** Lines below the sung one trail the scroll a little more each (up to 30% of what is left), a soft wave. */
        private float lagY(int i) {
            if (!offset.running || manual != 0f) return 0f;
            int d = i - current;
            if (d <= 0) return 0f;
            return (offset.target - offset.value) * Math.min(0.07f * d, 0.3f);
        }
        private float manual;
        private long manualUntil;
        private float lastY, startY;
        // (user 2026-12-03, "가사 화면 스크롤 반응성 조금 개선 바람"): a swipe let go while moving glides on and slows down,
        // as lists do, instead of stopping where the finger left; a touch catches it (and is not a tap)
        private VelocityTracker scrollVt;
        /** The glide's speed in px/s (positive: the lines move up), 0 when not gliding. */
        float flingV;
        private long flingLast;
        private boolean caught;
        /** The glide loses this share of its speed per second (e^-k): about a third of a second to slow down. */
        static final float FLING_DECAY = 4.2f;
        /** How far a swipe pulled on past the last line. */
        private float over;

        /** The last line has scrolled up to where the current line sits (or above): no more to scroll. */
        boolean pastEnd() {
            if (layouts.isEmpty()) return true;
            float y = -offset.value - manual + Ui.dpf(16);
            for (int i = 0; i < layouts.size(); i++) y += blockHeight(i) + (i + 1 < layouts.size() ? gap : 0);
            return y <= anchorY() + Ui.dpf(1);
        }
        private final Paint fade = new Paint();
        private LinearGradient fadeShader;
        private float fadeT = -1, fadeB = -1;
        private float gap = Ui.dpf(22);
        private final float transGap = Ui.dpf(4);
        /** Lyric line size (sp), and where the current line sits (share of the height): larger in stage 3. */
        private float baseSp = 26f, anchor = 0.22f;
        private boolean big;
        /**
         * The part of the view the lyrics are shown in (bottom -1: down to the view's bottom). The full-bleed lyrics page
         * is laid out down to the screen's bottom and shows the lyrics only above the controls until they step aside.
         */
        private float vpTop, vpBottom = -1f;

        private float vpBottom() { return rawBottom() - footRow(); }
        /** The pane's bottom, the buttons' row included. */
        private float rawBottom() { return vpBottom < 0f ? getHeight() : Math.min(vpBottom, getHeight()); }
        /**
         * The row the lyrics' buttons take at the foot (user 2026-12-01, phone screenshot: Aa / Sing lay over the last
         * lines): where they sit at the foot, the lines end above that row.
         */
        private float footRow() {
            return fullBleed && keepTransport() && res != null && res.lines != null && !res.lines.isEmpty() ? Ui.dpf(SING_ROW_DP) : 0f;
        }

        void setViewport(float top, float bottom) {
            if (top == vpTop && bottom == vpBottom) return;
            vpTop = top;
            vpBottom = bottom;
            placeAcc();
            // the current line moves to its place in the taller (or shorter) viewport, unless the lyrics are scrolled by hand;
            // the lyrics just coming on screen (not drawn a moment ago) start there, instead of sliding into place after
            // they appear (user 2026-12-01: the lines jumped up over each other as the lyrics page came in)
            if (res != null && SystemClock.uptimeMillis() > manualUntil) {
                // (nor while the page grows out of the live line: the lines sat still in the window and then slid down
                // after it opened, user 2026-12-01 "뭐가 들썩이는 느낌")
                if (slideExpand || SystemClock.uptimeMillis() - lastDrawnMs > 250) offset.snap(targetOffset()); else offset.to(targetOffset());
            }
            invalidate();
        }
        private long lastDrawnMs;
        /** New lyrics not yet placed at the current line ({@link #set}). */
        private boolean placePending;

        /** Stage 3: large lines for the pane's width (30–42sp), a wider gap, the current line a little lower. */
        void setBig(boolean b, float paneWpx) {
            lastPaneW = paneWpx;
            // (user 2026-12-01, round 2: more of the lyrics in view and each line across the pane's whole width:
            // a size that puts about 22 Latin letters on a line, never bigger than the phone's 26sp)
            // (F1: times the "Lyrics size" setting)
            float sp = (b ? Ui.clamp(paneWpx / Ui.density / 22f, 22f, 26f) : 26f) * lyricsScale(getContext());
            if (b == big && sp == baseSp) return;
            big = b;
            baseSp = sp;
            gap = Ui.dpf(b ? 24 : 22);
            // (user 2026-12-01, "가운데 블러때문에 가사 가려짐 약간 오른쪽으로": clear of the blur at the split's seam)
            pad = fixL >= 0 ? fixL : Ui.dp(b ? 26 : 28);
            padR = fixR >= 0 ? fixR : pad;
            anchor = b ? 0.30f : 0.22f;
            tp.setTextSize(Ui.sp(baseSp));
            transTp.setTextSize(Ui.sp(baseSp * TRANS_SIZE_K));
            pronTp.setTextSize(Ui.sp(baseSp * TRANS_SIZE_K));
            if (acc != null) accSizes();
            laidW = -1;
            ensureLayouts();
            nowLine.relayoutLine();
            if (SystemClock.uptimeMillis() > manualUntil) offset.snap(targetOffset());
            invalidate();
        }

        private float lastPaneW;

        /** The "Lyrics size" setting changed: lay the lines out again at the new size. */
        void rescale() { setBig(big, lastPaneW); }

        LyricsView(Context c) {
            super(c);
            baseSp = 26f * lyricsScale(c);
            tp.setTypeface(Ui.heavy);
            tp.setTextSize(Ui.sp(baseSp));
            tp.setColor(0xFFFFFFFF);
            // (user 2026-12-02, the lighter lyrics background: a soft shadow under the lines keeps them off it)
            for (TextPaint p : new TextPaint[]{tp, transTp, pronTp}) p.setShadowLayer(Ui.dpf(8), 0f, Ui.dpf(1), LYRICS_SHADOW);
            transTp.setTypeface(Ui.medium);
            // (user 2026-12-01, "번역 글씨 좀 키워줘 안보임": the translation and the pronunciation at 70% of the line's size,
            // not a fixed 14.5sp, and brighter, see subColor)
            transTp.setTextSize(Ui.sp(baseSp * TRANS_SIZE_K));
            transTp.setColor(0xB3FFFFFF);
            pronTp.setTypeface(Ui.medium);
            pronTp.setTextSize(Ui.sp(baseSp * TRANS_SIZE_K));
            pronTp.setColor(0xB3FFFFFF);
            fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            offset.onUpdate = this::invalidate;
            setWillNotDraw(false);
            setClipChildren(true);
            acc = new PlayerLyricsAcc(() -> effectivePos(Player.position()), t -> {
                Player.Track tr = Player.track;
                long off = tr == null ? 0L : Lyrics.syncOffsetMs(getContext(), tr.id);
                Player.seek(Math.max(0L, t - off));
                return kotlin.Unit.INSTANCE;
            });
            accView = acc.view(c);
            accView.setVisibility(GONE);
            addView(accView, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            accSizes();
        }

        // ---- Accompanist (user 12-03 20:37 KST, "accompanist 자막 좋네 ... 적용해줘", see PlayerLyricsAcc) ----
        final PlayerLyricsAcc acc;
        final android.view.View accView;
        /** Synced lyrics: the lines are Accompanist's; this view draws what is around them. */
        boolean accOn() { return PlayerLyricsAcc.ON && res != null && res.synced && res.lines != null && !res.lines.isEmpty(); }

        private void accSizes() {
            // (the split's size kept while the handle is held and in the full screen it leads to, as the width is: a new
            // size laid the lines out again, user 12-03 22:01)
            float sp = keptSize() ? accKeepSp : baseSp;
            acc.setLineSp(sp);
            acc.setSubSp(sp * TRANS_SIZE_K);
        }

        private float accKeepSp;

        private boolean keptSize() {
            return accKeepSp > 0f && accKeepWin == NowPlaying.this.getWidth() && (livePanelPx > 0 || (!side && accKeepW > 0));
        }

        /** The split's width for the lines, and the window it was taken in (see placeAcc). */
        private int accKeepW, accKeepWin;

        /** The lines' view over the viewport, under the buttons' band. */
        private void placeAcc() {
            boolean on = accOn();
            int vis = on ? VISIBLE : GONE;
            if (accView.getVisibility() != vis) accView.setVisibility(vis);
            if (!on || getWidth() <= 0) return;
            int top = Math.round(vpTop + chipBand()), bot = Math.round(vpBottom());
            if (bot <= top) bot = top + 1;
            // (user 12-03 21:51, a recording, "가사를 확장할때": with the split's handle held, every new width made Accompanist
            // lay all its lines out again, fading them in each frame, a wash that snapped back when let go. While the
            // handle is held the lines keep the width they had, at the right; they are laid out once more when let go)
            // (user 12-03 21:53, "가사 칸 폭은 똑같은데 왜 재배치를해?": the lines keep the split's width in the full screen
            // too, at the right, so going between the two never lays them out again; another window size starts afresh)
            int w = getWidth(), win = NowPlaying.this.getWidth();
            // (the width kept is the one taken before the drag: this view's own layout has already given the lines its
            // new width by now, so theirs cannot be read back; narrower, they keep their place at the right edge)
            boolean kept = accKeepW > 0 && accKeepWin == win;
            if (livePanelPx > 0 && kept) w = accKeepW;
            else if (side && !revealing && livePanelPx == 0) { accKeepW = w; accKeepWin = win; accKeepSp = baseSp; }
            else if (kept && accKeepW < w) w = accKeepW;
            int l0 = getWidth() - w;
            // (the place in its layout params too, so this view's own layout puts the lines there and never at its full
            // size for a moment, which made Accompanist lay them out twice in a pass)
            android.widget.FrameLayout.LayoutParams alp = (android.widget.FrameLayout.LayoutParams) accView.getLayoutParams();
            if (alp.width != w || alp.height != bot - top || alp.leftMargin != l0 || alp.topMargin != top
                    || alp.gravity != (android.view.Gravity.TOP | android.view.Gravity.LEFT)) {
                alp.width = w; alp.height = bot - top; alp.leftMargin = l0; alp.topMargin = top;
                alp.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
                accView.setLayoutParams(alp);
            }
            if (accView.getLeft() != l0 || accView.getTop() != top || accView.getRight() != l0 + w || accView.getBottom() != bot
                    || accView.isLayoutRequested()) {
                accView.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bot - top, MeasureSpec.EXACTLY));
                accView.layout(l0, top, l0 + w, bot);
            }
            accSizes();
            acc.setAnchorPx(Math.max(0f, anchorY() - top));
            acc.setPhonetic(singOn() && singOffered());
            // (coming out of the preview line: the other lines fade in as ours did)
            float a = unfolding() ? Ui.clamp(unfold, 0f, 1f) : 1f;
            if (accView.getAlpha() != a) accView.setAlpha(a);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            placeAcc();
        }

        @Override protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            // (the buttons over the lines)
            if (accOn()) drawSing(c, vpTop, rawBottom());
        }

        /** On a button of this view (the lines under it are Accompanist's). */
        private boolean onOwnButton(float x, float y) {
            return singRect.contains(x, y) || setRect.contains(x, y) || startRect.contains(x, y) || queueRect.contains(x, y)
                    || hookRect.contains(x, y);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (!accOn()) return true;
            return e.getActionMasked() == MotionEvent.ACTION_DOWN && onOwnButton(e.getX(), e.getY());
        }

        /** The current line straight to its place (not scrolled by hand): nothing slides in after a page change. */
        void settle() {
            if (res != null && SystemClock.uptimeMillis() > manualUntil) offset.snap(targetOffset());
            invalidate();
        }

        // ---- the source line above the first lyric (user 2026-12-02, "가사 맨 위에 출처 표기하게 하자" / "스플릿뷰 가사모드 맨
        // 위에 그거 없다"): "가사 LRCLIB · 번역 …", small and quiet, scrolling with the lyrics; a tap opens the lyrics' info
        private String srcText;
        private Lyrics.Result srcFor;
        private int srcProgress = -1;
        private StaticLayout srcL;
        private int srcW = -1;
        private final TextPaint srcPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        final RectF srcRect = new RectF();
        /** "가사 직접 연결 ›" under the no-lyrics notice (empty while not drawn). */
        final RectF hookRect = new RectF();

        private void drawSourceLine(Canvas c, float firstTop) {
            srcRect.setEmpty();
            // (user 2026-12-02, "영상읽기 진도 정도는 알려줬으면 좋겠네"): a lyric video being read shows how far it is
            int vp = Player.track == null ? -1 : LyricsVideoOcr.progress(Player.track.id);
            if (res != srcFor || vp != srcProgress) {
                srcFor = res;
                srcProgress = vp;
                srcText = Lyrics.sourceLine(getContext(), res);
                if (vp >= 0) srcText = (srcText == null || srcText.isEmpty() ? "" : srcText + " · ") + getContext().getString(R.string.lyrics_video_progress, vp);
                srcL = null;
            }
            int w = getWidth() - pad - padR;
            if (srcText == null || srcText.isEmpty() || w <= 0) return;
            if (srcL == null || srcW != w) {
                srcPaint.setTextSize(Ui.sp(13));
                srcPaint.setTypeface(Ui.medium);
                srcPaint.setColor(0x80FFFFFF);
                srcL = StaticLayout.Builder.obtain(srcText, 0, srcText.length(), srcPaint, w).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).build();
                srcW = w;
            }
            float top = firstTop - Ui.dpf(14) - srcL.getHeight();
            if (top + srcL.getHeight() < vpTop || top > vpBottom()) return;
            float a = unfolding() ? Ui.clamp(unfold, 0f, 1f) : 1f;
            int sv = a < 0.999f ? c.saveLayerAlpha(0f, top, getWidth(), top + srcL.getHeight(), Math.round(255 * a)) : c.save();
            c.translate(pad, top);
            srcL.draw(c);
            c.restoreToCount(sv);
            srcRect.set(pad, top - Ui.dpf(8), pad + srcL.getLineWidth(0), top + srcL.getHeight() + Ui.dpf(8));
        }

        // (user 2026-12-02, "가사 끝날때도 출처 표기"): the same line under the last lyric, wrapped to two lines at most
        private StaticLayout endL;
        private String endFor;
        private int endW = -1;
        final RectF endRect = new RectF();

        private void drawEndSource(Canvas c, float top) {
            endRect.setEmpty();
            String text = res == null ? null : Lyrics.sourceLine(getContext(), res);
            int w = getWidth() - pad - padR;
            if (text == null || text.isEmpty() || w <= 0) return;
            if (endL == null || endW != w || !text.equals(endFor)) {
                srcPaint.setTextSize(Ui.sp(13));
                srcPaint.setTypeface(Ui.medium);
                srcPaint.setColor(0x80FFFFFF);
                endL = StaticLayout.Builder.obtain(text, 0, text.length(), srcPaint, w).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
                endW = w;
                endFor = text;
            }
            if (top + endL.getHeight() < vpTop || top > vpBottom()) return;
            float a = unfolding() ? Ui.clamp(unfold, 0f, 1f) : 1f;
            int sv = a < 0.999f ? c.saveLayerAlpha(0f, top, getWidth(), top + endL.getHeight(), Math.round(255 * a)) : c.save();
            c.translate(pad, top);
            endL.draw(c);
            c.restoreToCount(sv);
            float lw = 0f;
            for (int i = 0; i < endL.getLineCount(); i++) lw = Math.max(lw, endL.getLineWidth(i));
            endRect.set(pad, top - Ui.dpf(8), pad + lw, top + endL.getHeight() + Ui.dpf(8));
        }

        void set(Lyrics.Result r, String msg) {
            // (a translation kept from a source that left HTML entities in it, user 2026-12-01: "&lsquo;…&rsquo;")
            if (r != null && r.lines != null) for (Lyrics.Line l : r.lines)
                if (l.trans != null && l.trans.indexOf('&') >= 0 && l.trans.indexOf(';') > 0) l.trans = Lyrics.decodeHtmlEntities(l.trans);
            // (user 2026-12-02, "가사+간주를 합쳐놔서 가사 진도가 엄청 길어지는"): lines end where their singing does
            if (r != null && r.synced) Lyrics.fitEnds(r, Player.track == null ? 0L : Player.track.duration);
            res = r;
            message = msg;
            acc.setRes(r);
            acc.setTitle(Player.track == null || Player.track.name == null ? "" : Player.track.name);
            laidW = -1;
            current = -1;
            manual = 0;
            offset.snap(0);
            // (user 2026-12-02, "곡이 아직 시작 안했는데 가사가 중간에 가있음"): before the first line is sung nothing moved
            // the lyrics from 0, which put the first lines under the header (the small cover row) so the page looked
            // scrolled into the song; they are placed once laid out, at the current line's place (the first line's
            // when none is sung yet)
            placePending = true;
            invalidate();
        }

        private long effectivePos(long rawPos) {
            Player.Track t = Player.track;
            long off = t == null ? 0L : Lyrics.syncOffsetMs(getContext(), t.id);
            return Math.max(0L, rawPos + off);
        }

        void setPosition(long rawPos) {
            if (res == null || !res.synced) return;
            long pos = effectivePos(rawPos);
            int idx = Lyrics.lineAt(res, pos);
            if (idx != current) {
                current = idx;
                ensureLayouts();
                if (SystemClock.uptimeMillis() > manualUntil) { manual = 0; offset.to(targetOffset()); }
            }
            invalidate();
        }

        /** Computes 0..1 progress along {@code line} at {@code pos}, using word timestamps when available. */
        private float lineProgress(Lyrics.Line line, int idx, long pos) {
            if (line.words != null && !line.words.isEmpty()) {
                int totalChars = 0;
                for (Lyrics.Word w : line.words) totalChars += Math.max(1, w.text.length());
                if (totalChars <= 0) return 1f;
                float filled = 0f;
                for (Lyrics.Word w : line.words) {
                    int len = Math.max(1, w.text.length());
                    if (pos >= w.start + w.duration) {
                        filled += len;
                    } else if (pos > w.start) {
                        filled += len * Ui.clamp((pos - w.start) / (float) Math.max(1L, w.duration), 0f, 1f);
                        break;
                    } else {
                        break;
                    }
                }
                return Ui.clamp(filled / totalChars, 0f, 1f);
            }
            long start = line.time;
            long end = line.endTime > start ? line.endTime
                    : (idx + 1 < res.lines.size() ? res.lines.get(idx + 1).time : start + 4000L);
            return Ui.clamp((pos - start) / (float) Math.max(250L, end - start), 0f, 1f);
        }

        /** Draws the active lyric line filling smoothly left-to-right across all wrapped rows with a soft gradient edge. */
        private void drawFillingLine(Canvas c, StaticLayout l, float progress) {
            // Base unfilled layer
            tp.setShader(null);
            tp.setColor(0x54FFFFFF);
            l.draw(c);
            if (progress <= 0.001f) return;

            int rows = l.getLineCount();
            float totalW = 0f;
            for (int r = 0; r < rows; r++) totalW += Math.max(1f, l.getLineWidth(r));
            float filledW = totalW * Ui.clamp(progress, 0f, 1f);
            float acc = 0f;
            float feather = Ui.dpf(20);

            for (int r = 0; r < rows; r++) {
                float rw = Math.max(1f, l.getLineWidth(r));
                float rTop = l.getLineTop(r);
                float rBot = l.getLineBottom(r);
                float rLeft = l.getLineLeft(r);
                if (filledW >= acc + rw) {
                    c.save();
                    c.clipRect(rLeft - Ui.dpf(4), rTop, rLeft + rw + Ui.dpf(4), rBot);
                    tp.setShader(null);
                    tp.setColor(0xFFFFFFFF);
                    l.draw(c);
                    c.restore();
                } else if (filledW > acc) {
                    float edge = rLeft + (filledW - acc);
                    c.save();
                    c.clipRect(rLeft - Ui.dpf(4), rTop, rLeft + rw + Ui.dpf(4), rBot);
                    tp.setColor(0xFFFFFFFF);
                    tp.setShader(new LinearGradient(edge - feather, 0, edge + feather * 0.45f, 0,
                            new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0x00FFFFFF},
                            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                    l.draw(c);
                    tp.setShader(null);
                    c.restore();
                    break;
                } else {
                    break;
                }
                acc += rw;
            }
        }

        private void ensureLayouts() {
            int w = getWidth() - pad - padR;
            if (w <= 0 || w == laidW || res == null) return;
            laidW = w;
            layouts.clear();
            transLayouts.clear();
            pronLayouts.clear();
            boolean showKoTrans = Lyrics.showKoreanSubtitles(getContext());
            // (user 2026-12-01, "발음은 sing 버튼 만들어서 눌렀을때만": the pronunciation only with Sing on)
            boolean showPron = LyricsPron.shown(getContext()) && singOn();
            for (Lyrics.Line l : res.lines) {
                String s = l.text.isEmpty() ? "♪" : l.text;
                layouts.add(StaticLayout.Builder.obtain(s, 0, s.length(), tp, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0, 1.05f).build());
                pronLayouts.add(showPron && l.pron != null && !l.pron.isEmpty()
                        ? StaticLayout.Builder.obtain(l.pron, 0, l.pron.length(), pronTp, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0, 1.05f).build()
                        : null);
                if (showKoTrans && l.trans != null && !l.trans.isEmpty()) {
                    transLayouts.add(StaticLayout.Builder.obtain(l.trans, 0, l.trans.length(), transTp, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0, 1.05f).build());
                } else {
                    transLayouts.add(null);
                }
            }
        }

        private float blockHeight(int i) {
            float h = layouts.get(i).getHeight();
            StaticLayout pl = i < pronLayouts.size() ? pronLayouts.get(i) : null;
            if (pl != null) h += transGap + pl.getHeight();
            StaticLayout tl = i < transLayouts.size() ? transLayouts.get(i) : null;
            if (tl != null) h += transGap + tl.getHeight();
            return h;
        }

        private float targetOffset() {
            float y = 0;
            for (int i = 0; i < Math.max(0, current) && i < layouts.size(); i++) y += blockHeight(i) + gap;
            return y - anchorY();
        }

        /**
         * How much each line has of the sung line's look (0..1): it eases toward 1 for the sung line and back to 0 for
         * the others (time constant {@link #FOCUS_TAU_MS}), so a line coming in and the line before it going out cross
         * over smoothly (user 2026-12-02).
         */
        private float[] focus = new float[0];
        private long focusAt;
        private final float FOCUS_TAU_MS = 120f;

        private void stepFocus() {
            int n = layouts.size();
            long now = SystemClock.uptimeMillis();
            if (focus.length != n) {
                focus = new float[n];
                if (current >= 0 && current < n) focus[current] = 1f;
                focusAt = now;
                return;
            }
            float dt = Math.min(250f, now - focusAt);
            focusAt = now;
            float k = 1f - (float) Math.exp(-dt / FOCUS_TAU_MS);
            boolean moving = false;
            for (int i = 0; i < n; i++) {
                float target = i == current ? 1f : 0f;
                float f = focus[i] + (target - focus[i]) * k;
                if (Math.abs(target - f) < 0.004f) f = target;
                focus[i] = f;
                if (f != target) moving = true;
            }
            if (moving) postInvalidateOnAnimation();
        }

        private float focusOf(int i) { return i >= 0 && i < focus.length ? focus[i] : (i == current ? 1f : 0f); }

        @Override protected void onDraw(Canvas c) {
            long t0 = FrameStats.begin("lyrics");
            try { drawLyrics(c); } finally { FrameStats.end("lyrics", t0); }
        }

        private void drawLyrics(Canvas c) {
            lastDrawnMs = SystemClock.uptimeMillis();
            if (res == null) {
                tp.setShader(null);
                tp.setTextSize(Ui.sp(18));
                tp.setColor(0x99FFFFFF);
                // a single notice (lyrics off / loading / none): wrapped to the pane, same place and look as before
                int w = getWidth() - pad - padR;
                hookRect.setEmpty();
                if (w > 0 && message != null && !message.isEmpty()) {
                    StaticLayout l = StaticLayout.Builder.obtain(message, 0, message.length(), tp, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
                    float top = vpTop + Ui.dpf(40) - l.getLineBaseline(0);
                    c.save();
                    c.translate(pad, top);
                    l.draw(c);
                    c.restore();
                    // (user 2026-12-02, "가사 없으면 버튼도 안보임"): with no lyrics, linking them by hand right under the notice
                    if (message.equals(getContext().getString(R.string.no_lyrics)) && Player.track != null && Player.track.id != null) {
                        String hook = getContext().getString(R.string.lyrics_hook) + "  \u203A";
                        tp.setTextSize(Ui.sp(16));
                        tp.setColor(0xE6FFFFFF);
                        android.graphics.Typeface was = tp.getTypeface();
                        tp.setTypeface(Ui.medium);
                        float hy = top + l.getHeight() + Ui.dpf(18);
                        float hw = tp.measureText(hook);
                        c.drawText(hook, pad, hy - tp.ascent(), tp);
                        tp.setTypeface(was);
                        hookRect.set(pad - Ui.dpf(8), hy - Ui.dpf(10), pad + hw + Ui.dpf(8), hy - tp.ascent() + tp.descent() + Ui.dpf(10));
                    }
                }
                tp.setTextSize(Ui.sp(baseSp));
                return;
            }
            ensureLayouts();
            long pos = effectivePos(Player.position());
            if (res.synced) {
                int idx = Lyrics.lineAt(res, pos);
                if (idx != current) {
                    current = idx;
                    if (SystemClock.uptimeMillis() > manualUntil) { manual = 0; offset.to(targetOffset()); }
                }
            }
            stepFling();
            float vt = vpTop, vb = vpBottom();
            if (vb - vt < 1f) return;
            if (placePending && !layouts.isEmpty()) {
                placePending = false;
                if (SystemClock.uptimeMillis() > manualUntil) offset.snap(targetOffset());
            }
            stepFocus();
            placeAcc();
            if (accOn()) {
                // (the lines are Accompanist's, a child drawn over this; the buttons over it, see dispatchDraw)
                slotY = anchorY();
                if (Player.playing && isShown()) postInvalidateOnAnimation();
                return;
            }
            int sc = c.saveLayer(0, vt, getWidth(), vb, null);
            float y = -offset.value - manual + Ui.dpf(16);
            drawSourceLine(c, y + (layouts.isEmpty() ? 0f : lagY(0)));
            for (int i = 0; i < layouts.size(); i++) {
                StaticLayout l = layouts.get(i);
                StaticLayout tl = i < transLayouts.size() ? transLayouts.get(i) : null;
                float bh = blockHeight(i);
                float ly = y + lagY(i);
                // (user 2026-12-01, "가사 펼치는 애니메이션 ... cider 재 참조": unfolding out of the preview line, the sung
                // line is the preview line itself, drawn by the player on its way (drawShared); the others come out of
                // it, each a little later the further it is, sliding apart from it as they fade in)
                float ua = 1f;
                if (i == current) slotY = ly;
                if (unfolding()) {
                    int d = i - current;
                    if (d == 0) {
                        if (sharing) ua = 0f;
                    } else {
                        // (user 2026-12-02, a recording on 0.9.218, "또 찾은 애니메이션 버그": the shared line, still on
                        // its way up, ran over the lines around its row; they come out only in the second half now, once
                        // it is nearly there, and on the way back they are gone before it leaves)
                        float delay = UNFOLD_WAIT + Math.min(Math.abs(d) * UNFOLD_STAGGER, UNFOLD_STAGGER_MAX) * (1f - UNFOLD_WAIT);
                        float e = Ui.clamp((unfold - delay) / (1f - delay), 0f, 1f);
                        e = 1f - (1f - e) * (1f - e) * (1f - e);
                        ua = e;
                        ly -= Math.signum(d) * Ui.dpf(UNFOLD_SLIDE_DP) * (1f - e);
                    }
                }
                if (ua > 0.004f && ly + bh > vt && ly < vb) {
                    int lsc = ua < 0.999f
                            ? c.saveLayerAlpha(0f, ly - Ui.dpf(12), getWidth(), ly + bh + Ui.dpf(12), Math.round(255 * ua))
                            : c.save();
                    c.translate(pad, ly);
                    if (!res.synced) {
                        tp.setShader(null);
                        tp.setColor(0xE6FFFFFF);
                        l.draw(c);
                    } else if (i == current) {
                        Lyrics.Line curLine = res.lines.get(i);
                        boolean inInterlude = (i + 1 < res.lines.size())
                                && curLine.endTime > curLine.time
                                && pos > curLine.endTime + 150L
                                && (res.lines.get(i + 1).time - curLine.endTime) >= 1800L;
                        if (inInterlude) {
                            // Vocal line already finished on tempo; settle to soft past tint while showing interlude dots below!
                            tp.setShader(null);
                            tp.setColor(0x78FFFFFF);
                            l.draw(c);
                        } else {
                            float fs = Ui.lerp(1f, 1.03f, focusOf(i));
                            c.scale(fs, fs, 0f, l.getHeight() * 0.5f);
                            drawFillingLine(c, l, lineProgress(curLine, i, pos));
                        }
                    } else {
                        // (user 2026-12-02, "끝난 가사 포커스 빠지는게 부자연 스러운건 그대로네": a line that was just sung
                        // lets go of its focus over a moment, its size and brightness easing back while the next line
                        // takes over, instead of dropping at once)
                        float fk = focusOf(i);
                        if (fk > 0.002f) c.scale(Ui.lerp(1f, 1.03f, fk), Ui.lerp(1f, 1.03f, fk), 0f, l.getHeight() * 0.5f);
                        tp.setShader(null);
                        tp.setColor(Ui.mix(i < current ? PAST_LINE_COLOR : (Backdrops.DIM_LINE_ALPHA << 24) | 0xFFFFFF, 0xFFFFFFFF, fk));
                        l.draw(c);
                    }
                    int subRest = i < current ? 0x59FFFFFF : 0x80FFFFFF;
                    int subColor = !res.synced ? 0xBFFFFFFF
                            : Ui.mix(subRest, 0xE6FFFFFF, i == current ? Math.max(focusOf(i), 0.35f) : focusOf(i));
                    // (user 2026-12-01: the line, its Korean translation, then how it sounds)
                    float below = l.getHeight();
                    if (tl != null) {
                        c.translate(0, below + transGap);
                        transTp.setColor(subColor);
                        tl.draw(c);
                        below = tl.getHeight();
                    }
                    StaticLayout pl = i < pronLayouts.size() ? pronLayouts.get(i) : null;
                    if (pl != null) {
                        c.translate(0, below + transGap);
                        pronTp.setColor(subColor);
                        pl.draw(c);
                    }
                    c.restoreToCount(lsc);
                }
                y += bh + gap;
                // Animated 3-dot instrumental interlude indicator (• • •) between sung line and next line
                if (res.synced && i == current && i + 1 < res.lines.size() && !unfolding()) {
                    Lyrics.Line curLine = res.lines.get(i);
                    long nextTime = res.lines.get(i + 1).time;
                    long gapLen = nextTime - curLine.endTime;
                    if (curLine.endTime > curLine.time && pos >= curLine.endTime && pos < nextTime && gapLen >= 1800L) {
                        float interP = Ui.clamp((pos - curLine.endTime) / (float) gapLen, 0f, 1f);
                        float dotY = y - gap * 0.45f;
                        double tSec = SystemClock.uptimeMillis() / 1000.0;
                        tp.setShader(null);
                        for (int d = 0; d < 3; d++) {
                            float seg = Ui.clamp((interP * 3f) - d, 0f, 1f);
                            float breathe = 0.85f + 0.15f * (float) Math.sin(tSec * 3.2 - d * 0.9);
                            float rad = Ui.dpf(3.6f + 1.6f * seg) * breathe;
                            int alpha = Math.round(Ui.lerp(72f, 240f, seg));
                            tp.setColor((alpha << 24) | 0xFFFFFF);
                            c.drawCircle(Ui.dpf(34 + d * 15), dotY, rad, tp);
                        }
                    }
                }
            }
            if (!layouts.isEmpty()) drawEndSource(c, y - gap + lagY(layouts.size() - 1) + Ui.dpf(28));
            // (cached while the viewport stays: it only changes while the controls fade in or out)
            // (user 2026-12-02, the Tab upright: the lines scrolled on under the list / Aa / Sing buttons at the top; where
            // the buttons sit at the top the lines fade out just under them instead)
            float ft = vt + chipBand();
            if (fadeShader == null || fadeT != ft || fadeB != vb) {
                fadeT = ft; fadeB = vb;
                fadeShader = new LinearGradient(0, ft, 0, vb, new int[]{0, 0xFF000000, 0xFF000000, 0},
                        new float[]{0f, 0.08f, 0.85f, 1f}, Shader.TileMode.CLAMP);
            }
            fade.setShader(fadeShader);
            c.drawRect(0, vt, getWidth(), vb, fade);
            c.restoreToCount(sc);
            drawSing(c, vt, rawBottom());
            if (res.synced && Player.playing && isShown()) postInvalidateOnAnimation();
        }

        // ---- Sing (user 2026-12-01, "가사 번역 규칙 추가. 발음은 sing 버튼 만들어서 눌렀을때만. sing은 노래가사 전체확장 모드에서만
        // 표시되는 버튼"): the pronunciation lines show only while Sing is on; the button is on the lyrics page only (this
        // view), at its top right, and only for lyrics that have a pronunciation
        final RectF singRect = new RectF();
        /** The lyrics' settings button, left of Sing. */
        final RectF setRect = new RectF();
        /**
         * Lyrics of another version (borrowed timing): "the singing starts now" in one tap, left of the settings button
         * (user 2026-12-03, "그거는 aa옆에 버튼으로 빼라. 찾아들어가기보단"; it was in Aa's menu).
         */
        final RectF startRect = new RectF();
        /** Beside the cover: the way over to the queue, left of the settings button (and of the start button). */
        final RectF queueRect = new RectF();
        private final Paint singBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] locA = new int[2], locB = new int[2];
        private final TextPaint singTp = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        boolean singOn() { return MainActivity.prefs(getContext()).getBoolean(SING_PREF, false); }

        /** The lyrics have a pronunciation line anywhere and the setting allows it: Sing is offered. */
        boolean singOffered() {
            if (res == null || !LyricsPron.shown(getContext())) return false;
            for (Lyrics.Line l : res.lines) if (l.pron != null && !l.pron.isEmpty()) return true;
            return false;
        }

        /** How much of the viewport's top the buttons take where they sit there (not at the foot, not on ⋮'s row). */
        private float chipBand() {
            if (res == null || res.lines == null || res.lines.isEmpty()) return 0f;
            // (on ⋮'s row the band is still the lyrics' own top, except on a short window, where the lines reach up
            // beside the buttons for room: user 2026-12-02 "가사 공간 확보")
            if ((fullBleed && keepTransport()) || (lyricsChipsOnMoreRow() && shortWindow())) return 0f;
            return Ui.dpf(LYRICS_CHIP_TOP_DP + LYRICS_CHIP_H_DP + 2f);
        }

        private void drawSing(Canvas c, float vt, float vb) {
            // (user 12-03 20:46, a recording of 0.18.11: "컨셉은 좋은데": the buttons slid across the lines on their way;
            // they fade out where they were over the first half of the drag and in at their new place over the second)
            float a = 1f;
            if (revealing && !Float.isNaN(chipFromY)) a = glideFade(glideK);
            if (a <= 0.004f) return;
            int la = a < 0.999f ? c.saveLayerAlpha(0f, 0f, getWidth(), getHeight(), Math.round(255 * a)) : -1;
            try { drawSing0(c, vt, vb); } finally { if (la >= 0) c.restoreToCount(la); }
        }

        private void drawSing0(Canvas c, float vt, float vb) {
            // (user 2026-12-01: a button beside Sing that opens the lyrics' settings (size, translation, sync) in place;
            // shown on the lyrics page whether Sing is offered or not)
            // (not over a notice: no lyrics, nothing to set or sing)
            if (res == null || res.lines == null || res.lines.isEmpty()) { singRect.setEmpty(); setRect.setEmpty(); startRect.setEmpty(); queueRect.setEmpty(); return; }
            float h = Ui.dpf(LYRICS_CHIP_H_DP), t = Math.max(0f, vt) + Ui.dpf(LYRICS_CHIP_TOP_DP);
            // (cover screen, user 2026-12-01 "최 하단에 플레이어 생기는거면 sing 이랑 기타 버튼도 그 위에": where previous /
            // play / next stay at the foot, the buttons sit in a row at the lyrics' foot, just above them)
            // (user 2026-12-02, "aa, sing 조금 내리고": 2dp over the transport's row, not 8)
            // (user 12-03 21:02, "aa, 싱 등 버튼은 계속 원래 하단 위치에": in the one look too, just above the small plateau)
            if (fullBleed && keepTransport()) t = Math.min(getHeight(), vb) - Ui.dpf(2) - h;
            // (on the lyrics' own right margin, so the buttons line up with the lines' ends)
            float r = getWidth() - Math.max(Ui.dpf(12), pad + Ui.dpf(1));
            if (lyricsChipsOnMoreRow() && more.getVisibility() == VISIBLE && more.getWidth() > 0) {
                // (on ⋮'s row, left of it)
                getLocationInWindow(locA);
                more.getLocationInWindow(locB);
                t = locB[1] - locA[1] + more.getHeight() / 2f - h / 2f;
                r = Math.min(r, locB[0] - locA[0] + Ui.dpf(4));
            }
            // (dragged out to the full screen: from where the side panel had them, with the boundary, see glideCapture)
            if (revealing && !Float.isNaN(chipFromY)) {
                getLocationInWindow(locA);
                if (glideK < 0.5f) { t = chipFromY - locA[1]; r = chipFromR - locA[0]; }
            }
            if (!singOffered()) {
                singRect.setEmpty();
            } else {
                singTp.setTypeface(Ui.semibold);
                singTp.setTextSize(Ui.sp(13));
                float tw0 = singTp.measureText(getContext().getString(R.string.lyrics_sing));
                singRect.set(r - tw0 - Ui.dpf(28), t, r, t + h);
                r = singRect.left - Ui.dpf(8);
            }
            setRect.set(r - h, t, r, t + h);
            singBg.setColor(0x33FFFFFF);
            c.drawRoundRect(setRect, h * 0.32f, h * 0.32f, singBg);
            singTp.setTypeface(Ui.semibold);
            singTp.setTextSize(Ui.sp(13));
            singTp.setColor(0xFFFFFFFF);
            Paint.FontMetrics fm0 = singTp.getFontMetrics();
            float aw = singTp.measureText("Aa");
            c.drawText("Aa", setRect.centerX() - aw / 2f, setRect.centerY() - (fm0.ascent + fm0.descent) / 2f, singTp);
            float left = setRect.left;
            if (startOffered()) {
                String sl = getContext().getString(R.string.lyrics_start_chip);
                float sw = singTp.measureText(sl);
                float sr = left - Ui.dpf(8);
                startRect.set(sr - sw - Ui.dpf(28), t, sr, t + h);
                singBg.setColor(0x33FFFFFF);
                c.drawRoundRect(startRect, h * 0.32f, h * 0.32f, singBg);
                singTp.setColor(0xFFFFFFFF);
                c.drawText(sl, startRect.centerX() - sw / 2f, startRect.centerY() - (fm0.ascent + fm0.descent) / 2f, singTp);
                left = startRect.left;
            } else startRect.setEmpty();
            // (user 2026-12-01: beside the cover, the lyrics' way over to what plays next, as the queue has its way to
            // the lyrics)
            if (wide || fullBleed) {
                float qr = left - Ui.dpf(8);
                queueRect.set(qr - h, t, qr, t + h);
                singBg.setColor(0x33FFFFFF);
                c.drawRoundRect(queueRect, h * 0.32f, h * 0.32f, singBg);
                Icons.draw(c, Icons.LIST, queueRect.centerX(), queueRect.centerY(), Ui.dpf(18), 0xFFFFFFFF);
            } else queueRect.setEmpty();
            if (singRect.isEmpty()) return;
            boolean on = singOn();
            String label = getContext().getString(R.string.lyrics_sing);
            float tw = singTp.measureText(label);
            singBg.setColor(on ? 0xEBFFFFFF : 0x33FFFFFF);
            c.drawRoundRect(singRect, h * 0.32f, h * 0.32f, singBg);
            singTp.setColor(on ? 0xFF1C1C1E : 0xFFFFFFFF);
            Paint.FontMetrics fm = singTp.getFontMetrics();
            c.drawText(label, singRect.centerX() - tw / 2f, singRect.centerY() - (fm.ascent + fm.descent) / 2f, singTp);
        }

        /** The lyrics shown are another version's, timed for this recording: the start button is offered. */
        boolean startOffered() {
            Player.Track t = Player.track;
            return t != null && t.id != null && LyricsBorrow.applies(res);
        }

        /**
         * "The singing starts now": the first sung line moves to this moment (a little before, for the reaction). Another
         * version's lyrics keep that start ({@link LyricsBorrow#setStartHere}); this recording's own lyrics get the nudge
         * that puts their first sung line here (user 2026-12-03, "aa 확장메뉴에서는 가사 여기서 시작 무조건 보여줘").
         */
        void startHere() {
            Player.Track t = Player.track;
            if (t == null || t.id == null || res == null) return;
            long at = Math.max(0L, Player.position() - LyricsBorrow.REACTION_MS);
            if (LyricsBorrow.applies(res)) {
                if (LyricsBorrow.setStartHere(getContext(), t.id, at)) {
                    loadLyrics();
                    reloadNowLine();
                }
                return;
            }
            Long nudge = LyricsBorrow.nudgeToStartAt(res, at);
            if (nudge == null) return;
            Lyrics.setSyncOffsetMs(getContext(), t.id, nudge);
            manual = 0;
            manualUntil = 0;
            invalidate();
            reloadNowLine();
        }

        /** Turns Sing on or off: the lines are laid out again with or without their pronunciation. */
        void toggleSing() {
            // (user 2026-12-01, "sing을 누르면 현재 가사의 위치가 바뀜": the current line stays where it is on screen while
            // the lines above it grow or lose their pronunciation; the tap's own small move also counted as a manual
            // scroll, which kept the old offset over the new heights)
            int keep = Math.max(0, current);
            float before = lineTop(keep) - offset.value - manual;
            MainActivity.prefs(getContext()).edit().putBoolean(SING_PREF, !singOn()).apply();
            nowLine.relayoutLine();
            laidW = -1;
            ensureLayouts();
            float after = lineTop(keep) - offset.value - manual;
            offset.snap(offset.value + (after - before));
            invalidate();
        }

        /** Top of line {@code i} in the scrolled content (no offset applied). */
        private float lineTop(int i) {
            float y = 0;
            for (int k = 0; k < i && k < layouts.size(); k++) y += blockHeight(k) + gap;
            return y;
        }

        /** One frame of the glide: moves the lines on, slows down, stops at either end of the lyrics. */
        private void stepFling() {
            if (flingV == 0f) return;
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, Math.max(0f, (now - flingLast) / 1000f));
            flingLast = now;
            manual += flingV * dt;
            flingV *= (float) Math.exp(-FLING_DECAY * dt);
            manualUntil = now + 3000;
            float firstTop = -offset.value - manual + Ui.dpf(16);
            float anchorY = anchorY();
            if (Math.abs(flingV) < Ui.dpf(40) || (flingV > 0f && pastEnd()) || (flingV < 0f && firstTop >= anchorY)) flingV = 0f;
            if (flingV != 0f) postInvalidateOnAnimation();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            // (Accompanist's lines take their own touches; here only the buttons, intercepted for this)
            if (accOn() && e.getActionMasked() == MotionEvent.ACTION_DOWN && !onOwnButton(e.getX(), e.getY())) return false;
            if (scrollVt == null) scrollVt = VelocityTracker.obtain();
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) scrollVt.clear();
            scrollVt.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastY = startY = e.getY();
                    over = 0;
                    caught = flingV != 0f;
                    flingV = 0f;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    caught = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    // (user 2026-12-01, "가사/다음 재생 나와있을때 똑같이 스크롤로 곡 정보로": in the wide split, pulled up
                    // past its last line, the swipe goes on to the song info)
                    if (WIDE_INFO_PANE && wideInfoAllowed() && panel == 1 && res != null && lastY > e.getY() && pastEnd()) {
                        over += lastY - e.getY();
                        lastY = e.getY();
                        if (over >= Ui.dpf(INFO_SWIPE_DP)) { over = 0; showWideInfo(true); }
                        return true;
                    }
                    // (U1 4.4: a sideways swipe here goes nowhere; back and the small cover leave the lyrics)
                    manual += lastY - e.getY();
                    lastY = e.getY();
                    manualUntil = SystemClock.uptimeMillis() + 3000;
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (Math.abs(e.getY() - startY) >= Ui.dpf(8) && res != null) {
                        scrollVt.computeCurrentVelocity(1000, android.view.ViewConfiguration.get(getContext()).getScaledMaximumFlingVelocity());
                        float v = -scrollVt.getYVelocity();
                        if (Math.abs(v) >= android.view.ViewConfiguration.get(getContext()).getScaledMinimumFlingVelocity() * 2f) {
                            flingV = v;
                            flingLast = SystemClock.uptimeMillis();
                            manualUntil = flingLast + 3000;
                            postInvalidateOnAnimation();
                        }
                        return true;
                    }
                    if (caught) { caught = false; return true; }   // (the touch only caught the glide)
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && !singRect.isEmpty()
                            && singRect.contains(e.getX(), e.getY()) && singRect.contains(e.getX(), startY)) {
                        toggleSing();
                        return true;
                    }
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && !startRect.isEmpty()
                            && startRect.contains(e.getX(), e.getY()) && startRect.contains(e.getX(), startY)) {
                        startHere();
                        return true;
                    }
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && !queueRect.isEmpty()
                            && queueRect.contains(e.getX(), e.getY()) && queueRect.contains(e.getX(), startY)) {
                        // (user 12-03 21:38: this is the way to what plays next, never the song info)
                        if (panel == 1) { sheetInfo = false; setPanel(2); }
                        return true;
                    }
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && !setRect.isEmpty()
                            && setRect.contains(e.getX(), e.getY()) && setRect.contains(e.getX(), startY)) {
                        float[] o = Glass.abs(this);
                        lyricsQuickMenu(new RectF(o[0] + setRect.left, o[1] + setRect.top, o[0] + setRect.right, o[1] + setRect.bottom));
                        return true;
                    }
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && res == null && !hookRect.isEmpty()
                            && hookRect.contains(e.getX(), e.getY()) && hookRect.contains(e.getX(), startY) && Player.track != null) {
                        LyricsPick.show(main, Player.track, null);
                        return true;
                    }
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && !srcRect.isEmpty()
                            && srcRect.contains(e.getX(), e.getY()) && srcRect.contains(e.getX(), startY)) {
                        float[] o = Glass.abs(this);
                        lyricsInfo(new RectF(o[0] + srcRect.left, o[1] + srcRect.top, o[0] + srcRect.right, o[1] + srcRect.bottom), Player.track);
                        return true;
                    }
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && !endRect.isEmpty()
                            && endRect.contains(e.getX(), e.getY()) && endRect.contains(e.getX(), startY)) {
                        float[] o = Glass.abs(this);
                        lyricsInfo(new RectF(o[0] + endRect.left, o[1] + endRect.top, o[0] + endRect.right, o[1] + endRect.bottom), Player.track);
                        return true;
                    }
                    if (Math.abs(e.getY() - startY) < Ui.dpf(8) && res != null && res.synced) {
                        float y = -offset.value - manual + Ui.dpf(16);
                        for (int i = 0; i < layouts.size(); i++) {
                            float h = blockHeight(i);
                            if (e.getY() >= y && e.getY() <= y + h) {
                                manualUntil = 0;
                                Player.seek(res.lines.get(i).time);
                                break;
                            }
                            y += h + gap;
                        }
                    }
                    return true;
            }
            return true;
        }
    }

    static String ellipsize(String s, TextPaint p, float w) { return TextUtils.ellipsize(s, p, w, TextUtils.TruncateAt.END).toString(); }

    /**
     * The folded plateau on a phone on its side (user 12-03, "축소 플래토 너무 볼품없잖아" → "아예 하단바 디자인을 가져와" →
     * "C안인데 하단바처럼 스퀘어클. 내부에 시간 진행바 들어가고. 걍 렌더 규칙을 거기서 가져와 위아래 폭만 지금 재생중이랑
     * 맞추고"): the music bar's look (Dock.drawMini): its squircle, the cover's middle band blurred under a dark film, the
     * small cover, title and artist with the time left on the artist's line, play / pause (a swipe skips), and the played part
     * filling the bar from its left end; as tall as the now-playing strip beside it.
     */
    /** The folded card's bar on a phone on its side shows the cover's thumbnail (off: user 12-03). */
    static final boolean FOLD_BAR_ART = false;

    /** The plateau's place as laid out (its top and bottom; the lyrics page draws it shorter, see applyModeInner). */
    private int cardLayT, cardLayB;
    /** The transport's whole way down to the lyrics page's foot (px). */
    private float transportDropFull;
    /** The lyrics page's small plateau: from just above the controls at the foot to just under them (content px). */
    private float miniTop() { return seek.getTop() + seek.lineY() + transportDropFull - Ui.dpf(MINI_PLATE_TOP_DP); }
    private float miniBottom() { return cardLayB + transportDropFull; }
    /** The small plateau's top above its progress line (dp). */
    static final float MINI_PLATE_TOP_DP = 24f;

    /**
     * The small plateau's rows (user 12-03 21:24, "1줄: 물결효과지운 진행바 / 2줄: 시간 지우고 음질/재생디바이스 / 3줄: 버튼5개
     * 유지"): the progress bar flat, the quality where the elapsed time was (the times go), the output's name where the
     * remaining time was (drawn by {@link #miniPlate}), the five buttons; all down with the transport. {@code sk}: the
     * queue sheet, which takes them over.
     */
    private void oneLookRows(float sk) {
        if (!fullBleed || !keepTransport()) return;
        float m = oneLyricsPage ? Ui.clamp(mode, 0f, 1f) : 0f, u = 1f - sk;
        if (sk <= 0.001f) seek.setTranslationY(transportDrop);
        seek.setFlat(Math.max(sk, m));
        // (the compact player over the queue sheet and the song info keeps its progress line under the title row: user
        // 12-03 21:38, the song info's gap was this line gone)
        if (!GlassMenu.isSourceHidden(seek) && !chromeHidden.contains(seek)) seek.setAlpha(1f);
        if (sk <= 0.001f && audioBadge.getWidth() > 0) {
            audioBadge.setTranslationX((elapsed.getLeft() - audioBadge.getLeft()) * m);
            audioBadge.setTranslationY(transportDrop);
        }
    }

    /**
     * Places the small plateau's labels (the quality at the bottom left, the output at the bottom right) over the plateau
     * where the lyrics page has it, shown by {@code a}.
     */
    private void placeMiniPlate(float a) {
        boolean on = fullBleed && panel == 1 && a > 0.01f && play.getWidth() > 0 && infoCard.getWidth() > 0;
        if (!on) { if (miniPlate.getVisibility() != GONE) miniPlate.setVisibility(GONE); return; }
        int x0 = infoCard.getLeft(), x1 = infoCard.getRight();
        int y0 = Math.round(miniTop() - transportDropFull), y1 = Math.round(miniBottom() - transportDropFull);
        if (miniPlate.getLeft() != x0 || miniPlate.getTop() != y0 || miniPlate.getWidth() != x1 - x0 || miniPlate.getHeight() != y1 - y0) {
            miniPlate.measure(MeasureSpec.makeMeasureSpec(x1 - x0, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(y1 - y0, MeasureSpec.EXACTLY));
            miniPlate.layout(x0, y0, x1, y1);
        }
        miniPlate.setTranslationY(transportDrop);
        miniPlate.setAlpha(a);
        if (miniPlate.getVisibility() != VISIBLE) miniPlate.setVisibility(VISIBLE);
        miniPlate.invalidate();
    }

    /**
     * The small plateau (user 12-03 20:50-20:51): the plateau's surface in the cover's colours under the lyrics page's
     * controls, no title (it is at the top), and the output's name small at its bottom right, a tap on it the device list.
     */
    private final class MiniPlate extends View {
        /** Its two small labels' share (they fade first as the full screen comes out, user 12-03 21:02). */
        float labelA = 1f;
        private final RectF r = new RectF(), outR = new RectF();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private LinearGradient g;
        private int gA, gB;
        private float gW;

        MiniPlate(Context c) {
            super(c);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Ui.dpf(1));
            edge.setColor(0x29FFFFFF);
            tp.setTypeface(Ui.medium);
            tp.setTextSize(Ui.sp(11));
            tp.setTextAlign(Paint.Align.RIGHT);
        }

        @Override protected void onDraw(Canvas c) {
            r.set(0, 0, getWidth(), getHeight());
            if (r.width() < 2f) return;
            // (the surface is the plateau's own (infoCard), user 12-03 21:17; this view holds the labels only)
            int la = Math.round(0xB3 * Ui.clamp(labelA, 0f, 1f));
            CharSequence name = outName.getText();
            if (name != null && name.length() > 0 && la > 0) {
                // (user 12-03 21:24: on the second row, where the remaining time was; the quality is the badge itself at
                // the left, see oneLookRows)
                Paint.FontMetrics fm = tp.getFontMetrics();
                float x = remain.getRight() - getLeft(), y = (remain.getTop() + remain.getBottom()) / 2f - getTop() - (fm.ascent + fm.descent) / 2f;
                String t = TextUtils.ellipsize(name, tp, getWidth() * 0.45f, TextUtils.TruncateAt.END).toString();
                tp.setTextAlign(Paint.Align.RIGHT);
                tp.setColor((la << 24) | 0xFFFFFF);
                c.drawText(t, x, y, tp);
                float w = tp.measureText(t);
                outR.set(x - w - Ui.dpf(10), y - Ui.dpf(18), x + Ui.dpf(10), y + Ui.dpf(10));
            } else outR.setEmpty();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (outR.isEmpty() || !outR.contains(e.getX(), e.getY() )) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_UP) deviceMenu(outBtn);
            return true;
        }
    }

    private final class FoldBar extends View {
        private final RectF r = new RectF(), tmp = new RectF();
        private final android.graphics.Path clip = new android.graphics.Path();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint washPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final Paint artPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG), sub = new TextPaint(Paint.ANTI_ALIAS_FLAG),
                timeP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Rect washSrc = new android.graphics.Rect();
        private final android.graphics.Matrix artM = new android.graphics.Matrix();
        private Bitmap wash, washFor;
        private int downOn;

        FoldBar(Context c) {
            super(c);
            title.setTypeface(Ui.semibold);
            sub.setTypeface(Ui.regular);
            timeP.setTypeface(Ui.regular);
            timeP.setTextAlign(Paint.Align.RIGHT);
            timeP.setFontFeatureSettings("tnum");
            setContentDescription(c.getString(R.string.np_playing_from));
        }

        private float btnCx(float before) { return r.right - Ui.dpf(14) - Ui.dpf(40) * (0.5f + before); }

        @Override protected void onDraw(Canvas c) {
            r.set(0, 0, getWidth(), getHeight());
            if (r.width() < 2f || r.height() < 2f) return;
            float mr = Math.min(r.height() / 2f, Ui.dpf(Dock.CARD_R_DP));
            int sv = c.save();
            clip.rewind();
            clip.addRoundRect(r, mr, mr, android.graphics.Path.Direction.CW);
            c.clipPath(clip);
            Bitmap a = artBmp;
            if (a != null && !a.isRecycled() && washFor != a) { wash = Dock.washOf(a); washFor = a; }
            boolean onArt = wash != null && !wash.isRecycled();
            if (onArt) {
                int ww = wash.getWidth(), wh = wash.getHeight();
                int bandH = Math.max(1, Math.round(ww * r.height() / Math.max(1f, r.width())));
                int y0 = Math.max(0, (wh - bandH) / 2);
                washSrc.set(0, y0, ww, Math.min(wh, y0 + bandH));
                c.drawBitmap(wash, washSrc, r, washPaint);
                fill.setColor(Ui.alpha(0xFF101012, 0.42f));
                c.drawRect(r, fill);
            } else {
                fill.setColor(0xFF1C1C1F);
                c.drawRect(r, fill);
            }
            int fg = 0xFFFFFFFF, fg2 = 0xB3FFFFFF;
            Player.Track t = Player.track;
            long pos = Player.position();
            if (t != null && t.duration > 0) {
                float frac = Ui.clamp(pos / (float) t.duration, 0f, 1f);
                fill.setColor(Ui.alpha(Ui.ACCENT, Ui.dark ? 0.22f : 0.18f));
                if (frac > 0.002f) c.drawRect(r.left, r.top, r.left + r.width() * frac, r.bottom, fill);
            }
            float artS = r.height() - Ui.dpf(20), ax = r.left + Ui.dpf(15), ay = r.centerY() - artS / 2f;
            float artR = Math.max(Ui.dpf(6), mr - (r.height() - artS) / 2f);
            // (user 12-03, "하단바 앨범아트 빼도 될듯": the cover is right above it; the bar holds the song alone)
            if (FOLD_BAR_ART && a != null && !a.isRecycled()) {
                float sc = Math.max(artS / a.getWidth(), artS / a.getHeight());
                artM.setScale(sc, sc);
                artM.postTranslate(ax, ay);
                BitmapShader bs = new BitmapShader(a, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                bs.setLocalMatrix(artM);
                artPaint.setShader(bs);
                tmp.set(ax, ay, ax + artS, ay + artS);
                c.drawRoundRect(tmp, artR, artR, artPaint);
                artPaint.setShader(null);
            }
            float btnW = Ui.dpf(40);
            // (user 12-03, "다음 버튼 삭제. 좌우 슬라이드로 다음 이전", for every music bar: play / pause alone; a swipe skips)
            float playCx = btnCx(0f);
            Icons.draw(c, Player.playing ? Icons.PAUSE : Icons.PLAY, playCx, r.centerY(), Ui.dpf(Player.playing ? 22 : 21), fg);
            float tx = FOLD_BAR_ART ? ax + artS + Ui.dpf(10) : r.left + Ui.dpf(20);
            float avail = playCx - btnW / 2f - tx - Ui.dpf(4);
            boolean timed = t != null && t.duration > 0 && avail > Ui.dpf(120);
            float timeW = timed ? Ui.dpf(58) : 0f;
            if (t != null && avail > Ui.dpf(20)) {
                title.setTextSize(Ui.sp(14f));
                sub.setTextSize(Ui.sp(12f));
                title.setColor(fg);
                sub.setColor(fg2);
                CharSequence tt = TextUtils.ellipsize(t.name == null ? "" : t.name, title, avail, TextUtils.TruncateAt.END);
                CharSequence ss = TextUtils.ellipsize(t.artist == null ? "" : t.artist, sub, avail - timeW, TextUtils.TruncateAt.END);
                c.drawText(tt, 0, tt.length(), tx, r.centerY() - Ui.dpf(2.5f), title);
                c.drawText(ss, 0, ss.length(), tx, r.centerY() + Ui.dpf(13.5f), sub);
                if (timed) {
                    timeP.setTextSize(Ui.sp(12.5f));
                    timeP.setColor(fg2);
                    c.drawText("-" + Ui.time(Math.max(0L, t.duration - pos)), playCx - btnW / 2f - Ui.dpf(6), r.centerY() + Ui.dpf(13.5f), timeP);
                }
            }
            c.restoreToCount(sv);
            if (Player.playing && isShown()) postInvalidateDelayed(250);
        }

        private float downX, downY;

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX();
            float btnW = Ui.dpf(40);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    r.set(0, 0, getWidth(), getHeight());
                    downX = x;
                    downY = e.getY();
                    downOn = x >= btnCx(0f) - btnW / 2f && x <= btnCx(0f) + btnW / 2f ? 1 : 0;
                    return true;
                case MotionEvent.ACTION_UP:
                    float dx = x - downX, dy = e.getY() - downY;
                    // (a swipe along the bar, as on the music bar: left for the next song, right for the previous one)
                    if (Math.abs(dx) > Ui.dpf(48) && Math.abs(dx) > Math.abs(dy) * 1.5f) { if (dx < 0) Player.next(); else Player.prev(); }
                    else if (Math.hypot(dx, dy) > Ui.dpf(12)) { }
                    else if (downOn == 1) play.performClick();
                    // (user 12-03 12:38, "축소 커버 확대 기능 빼고 다음버츤 빼고 스와이프 넣기": a tap on the folded bar no longer
                    // unfolds the card; the bar stays as it is)
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }
    }
}
