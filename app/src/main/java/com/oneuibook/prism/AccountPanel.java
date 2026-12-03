package com.oneuibook.prism;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

/**
 * The account menu's lower part under the service toggle (user 12-03, approved mock-up v4, "버튼 두께는 좋아 ... 설정이 맨
 * 오른쪽", picked "5,10"): the two accounts as widget cards side by side (Spotify, Apple Music: picture, name, service), and
 * a row of three thick tiles: sleep timer (its time left while it runs), check for updates (a dot when one is known),
 * settings on the right. No sign-out here: it is on each account's own page.
 */
final class AccountPanel extends View {
    interface Actions {
        void spotify();
        void apple();
        void sleep(RectF at);
        void update();
        void settings();
    }

    static final float PAD_DP = 12f, GAP_DP = 8f, CARD_H_DP = 132f, TILE_H_DP = 66f, AVATAR_DP = 58f, R_DP = 20f;

    private final Actions actions;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint sub = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    /** The boxes: 0 Spotify, 1 Apple Music, 2 sleep timer, 3 updates, 4 settings. */
    final RectF[] box = {new RectF(), new RectF(), new RectF(), new RectF(), new RectF()};
    private int pressed = -1;
    private Bitmap avatar;
    private String avatarUrl;
    private final Path clip = new Path();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();

    AccountPanel(android.content.Context c, Actions actions) {
        super(c);
        this.actions = actions;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Ui.dpf(1));
        name.setTypeface(Ui.semibold);
        name.setTextSize(Ui.sp(14));
        name.setTextAlign(Paint.Align.CENTER);
        sub.setTypeface(Ui.medium);
        sub.setTextSize(Ui.sp(11.5f));
        sub.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Ui.medium);
        label.setTextSize(Ui.sp(12));
        label.setTextAlign(Paint.Align.CENTER);
        setContentDescription(c.getString(R.string.tab_settings));
    }

    @Override protected void onMeasure(int w, int h) {
        int W = MeasureSpec.getSize(w) > 0 ? MeasureSpec.getSize(w) : Ui.dp(296);
        setMeasuredDimension(W, Ui.dp(PAD_DP - 2 + CARD_H_DP + GAP_DP + TILE_H_DP + PAD_DP));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float p = Ui.dpf(PAD_DP), g = Ui.dpf(GAP_DP), top = Ui.dpf(PAD_DP - 2);
        float cw = (w - 2 * p - g) / 2f;
        box[0].set(p, top, p + cw, top + Ui.dpf(CARD_H_DP));
        box[1].set(p + cw + g, top, w - p, top + Ui.dpf(CARD_H_DP));
        float ty = box[0].bottom + g, tw = (w - 2 * p - 2 * g) / 3f;
        for (int i = 0; i < 3; i++) box[2 + i].set(p + i * (tw + g), ty, p + i * (tw + g) + tw, ty + Ui.dpf(TILE_H_DP));
    }

    private boolean dark() { return GlassMenu.popText() == 0xFFFFFFFF; }

    @Override protected void onDraw(Canvas c) {
        android.content.Context ctx = getContext();
        int ink = GlassMenu.popText(), ink2 = GlassMenu.popText2();
        float r = Ui.dpf(R_DP);
        for (int i = 0; i < box.length; i++) {
            fill.setColor(dark() ? (pressed == i ? 0x2EFFFFFF : 0x1AFFFFFF) : (pressed == i ? 0x1F000000 : 0x0D000000));
            c.drawRoundRect(box[i], r, r, fill);
            stroke.setColor(dark() ? 0x14FFFFFF : 0x0F000000);
            c.drawRoundRect(box[i], r, r, stroke);
        }
        // the two accounts
        boolean sp = Spotify.loggedIn();
        drawAccount(c, box[0], sp ? spotifyAvatar() : null, Icons.SPOTIFY,
                sp ? Widgets.nonEmpty(Spotify.userName, ctx.getString(R.string.connected)) : ctx.getString(R.string.connect_spotify),
                sp ? "Spotify" : null, ink);
        boolean am = AppleMusic.getAuthorized();
        drawAccount(c, box[1], null, Icons.SOURCE_APPLE, am ? "Apple Music" : ctx.getString(R.string.apple_signin),
                am ? ctx.getString(R.string.connected) : null, ink);
        // the tiles: sleep timer, updates, settings
        String st = SleepTimer.status(ctx);
        drawTile(c, box[2], Icons.CLOCK, st != null ? st : ctx.getString(R.string.sleep_timer), st != null ? Ui.ACCENT : ink, false);
        drawTile(c, box[3], Icons.DOWNLOAD, ctx.getString(R.string.upd_check), ink, Updater.known != null);
        drawTile(c, box[4], Icons.SETTINGS, ctx.getString(R.string.tab_settings), ink, false);
        if (st != null) postInvalidateDelayed(1000);
    }

    private void drawAccount(Canvas c, RectF b, Bitmap pic, int icon, String title, String service, int ink) {
        float ar = Ui.dpf(AVATAR_DP) / 2f, cx = b.centerX(), cy = b.top + Ui.dpf(14) + ar;
        if (pic != null) {
            int side = Math.min(pic.getWidth(), pic.getHeight());
            src.set((pic.getWidth() - side) / 2, (pic.getHeight() - side) / 2, (pic.getWidth() + side) / 2, (pic.getHeight() + side) / 2);
            dst.set(cx - ar, cy - ar, cx + ar, cy + ar);
            int sv = c.save();
            clip.reset();
            clip.addCircle(cx, cy, ar, Path.Direction.CW);
            c.clipPath(clip);
            c.drawBitmap(pic, src, dst, bmpPaint);
            c.restoreToCount(sv);
        } else {
            fill.setColor(dark() ? 0xFF2C2C30 : 0xFFE9E7EB);
            c.drawCircle(cx, cy, ar, fill);
            Icons.draw(c, icon, cx, cy, Ui.dpf(26), 0xFF8E8C94);
        }
        float tw = b.width() - Ui.dpf(16);
        name.setColor(ink);
        String t = TextUtils.ellipsize(title, name, tw, TextUtils.TruncateAt.END).toString();
        float ny = cy + ar + Ui.dpf(service == null ? 26 : 22);
        c.drawText(t, cx, ny, name);
        if (service != null) {
            sub.setColor(Ui.ACCENT);
            c.drawText(TextUtils.ellipsize(service, sub, tw, TextUtils.TruncateAt.END).toString(), cx, ny + Ui.dpf(17), sub);
        }
    }

    private void drawTile(Canvas c, RectF b, int icon, String text, int ink, boolean dot) {
        float cx = b.centerX(), iy = b.top + Ui.dpf(22);
        Icons.draw(c, icon, cx, iy, Ui.dpf(22), ink);
        if (dot) {
            fill.setColor(Ui.ACCENT);
            c.drawCircle(cx + Ui.dpf(13), iy - Ui.dpf(10), Ui.dpf(4), fill);
        }
        label.setColor(ink);
        c.drawText(TextUtils.ellipsize(text, label, b.width() - Ui.dpf(10), TextUtils.TruncateAt.END).toString(), cx, b.bottom - Ui.dpf(13), label);
    }

    /** The Spotify profile picture (as the home header's button loads it), or null while there is none. */
    private Bitmap spotifyAvatar() {
        String url = Spotify.userImage;
        if (url == null || url.isEmpty()) return null;
        if (!url.equals(avatarUrl)) {
            avatarUrl = url;
            avatar = Img.cached(url);
            if (avatar == null) {
                final String want = url;
                Img.load(url, bm -> { if (want.equals(avatarUrl) && bm != null) { avatar = bm; invalidate(); } });
            }
        }
        return avatar == null || avatar.isRecycled() ? null : avatar;
    }

    private int at(float x, float y) {
        for (int i = 0; i < box.length; i++) if (box[i].contains(x, y)) return i;
        return -1;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = at(e.getX(), e.getY());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressed >= 0 && !box[pressed].contains(e.getX(), e.getY())) { pressed = -1; invalidate(); }
                return true;
            case MotionEvent.ACTION_UP:
                int i = pressed;
                pressed = -1;
                invalidate();
                if (i >= 0 && box[i].contains(e.getX(), e.getY())) { performClick(); tap(i); }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                invalidate();
                return true;
        }
        return true;
    }

    /** Runs box {@code i}'s action (0 Spotify, 1 Apple Music, 2 sleep timer, 3 updates, 4 settings). */
    void tap(int i) {
        if (actions == null) return;
        switch (i) {
            case 0: actions.spotify(); break;
            case 1: actions.apple(); break;
            case 2: {
                float[] o = Glass.abs(this);
                RectF b = new RectF(box[2]);
                b.offset(o[0], o[1]);
                actions.sleep(b);
                break;
            }
            case 3: actions.update(); break;
            case 4: actions.settings(); break;
        }
    }

    @Override public boolean performClick() { super.performClick(); return true; }
}
