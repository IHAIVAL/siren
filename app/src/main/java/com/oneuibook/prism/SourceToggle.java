package com.oneuibook.prism;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

/**
 * The music service chosen in the account menu itself (user 12-03, "재생 소스 선택을 이런식으로 2중으로 만들지 말고 첨부한
 * 애니메이션 스타일 토글바로", the Galaxy Buds noise-control bar): a round button per service on one track, the chosen one
 * filled with the accent colour and the fill gliding over to the one tapped, each service's name under its button.
 */
final class SourceToggle extends View {
    interface Pick { void picked(int i); }

    private final int[] icons;
    private final String[] names;
    private final Pick pick;
    private float at;          // where the fill is (index, gliding)
    private int chosen;
    private ValueAnimator glide;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    // (user 12-03, "조금 작아도 됨": a little smaller than the mock-up)
    static final float BTN_DP = 42f, HEIGHT_DP = 86f;

    SourceToggle(Context c, int[] icons, String[] names, int chosen, Pick pick) {
        super(c);
        this.icons = icons;
        this.names = names;
        this.chosen = chosen;
        this.at = chosen;
        this.pick = pick;
        label.setTextSize(Ui.sp(11.5f));
        label.setTypeface(Ui.medium);
        label.setTextAlign(Paint.Align.CENTER);
        setContentDescription(names[chosen]);
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w) > 0 ? MeasureSpec.getSize(w) : Ui.dp(320), Ui.dp(HEIGHT_DP));
    }

    private float cx(int i) {
        float pad = Ui.dpf(26) + Ui.dpf(BTN_DP) / 2f;
        int n = icons.length;
        return n == 1 ? getWidth() / 2f : pad + i * (getWidth() - 2f * pad) / (n - 1);
    }

    private float cy() { return Ui.dpf(10) + Ui.dpf(BTN_DP) / 2f; }

    @Override protected void onDraw(Canvas c) {
        float r = Ui.dpf(BTN_DP) / 2f, y = cy();
        int track = GlassMenu.popText() == 0xFFFFFFFF ? 0x1FFFFFFF : 0x14000000;
        fill.setColor(track);
        float th = Ui.dpf(13);
        c.drawRoundRect(cx(0), y - th / 2f, cx(icons.length - 1), y + th / 2f, th / 2f, th / 2f, fill);
        int base = GlassMenu.popText() == 0xFFFFFFFF ? 0xFF2C2C30 : 0xFFE9E7EB;
        for (int i = 0; i < icons.length; i++) {
            fill.setColor(base);
            c.drawCircle(cx(i), y, r, fill);
        }
        // the fill glides between the buttons
        int lo = (int) Math.floor(at), hi = Math.min(icons.length - 1, lo + 1);
        float fx = Ui.lerp(cx(lo), cx(hi), at - lo);
        fill.setColor(Ui.ACCENT);
        c.drawCircle(fx, y, r, fill);
        for (int i = 0; i < icons.length; i++) {
            float on = Math.max(0f, 1f - Math.abs(at - i));
            int ink = Ui.mix(0xFF8E8C94, 0xFFFFFFFF, on);
            Icons.draw(c, icons[i], cx(i), y, Ui.dpf(20), ink);
            label.setColor(Ui.mix(GlassMenu.popText(), Ui.ACCENT, on));
            c.drawText(names[i], cx(i), y + r + Ui.dpf(19), label);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        int best = 0;
        for (int i = 1; i < icons.length; i++) if (Math.abs(e.getX() - cx(i)) < Math.abs(e.getX() - cx(best))) best = i;
        if (best == chosen) return true;
        chosen = best;
        setContentDescription(names[best]);
        if (glide != null) glide.cancel();
        final int to = best;
        glide = Ui.animate(at, best, 280, Ui.EMPHASIZED, a -> { at = (float) a.getAnimatedValue(); invalidate(); });
        glide.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean canceled;
            @Override public void onAnimationCancel(android.animation.Animator a) { canceled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) { if (!canceled && pick != null) pick.picked(to); }
        });
        performClick();
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }
}
