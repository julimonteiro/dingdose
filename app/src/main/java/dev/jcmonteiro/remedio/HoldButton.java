package dev.jcmonteiro.remedio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

/** A pill that only acts after being held for two seconds, so a dose is not confirmed by accident. */
final class HoldButton extends TextView {
    private final Paint fill = new Paint();
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator hold = ValueAnimator.ofFloat(0, 1).setDuration(2000);
    private float progress;
    private Runnable action = () -> { };

    HoldButton(Context c) {
        super(c);
        setGravity(Gravity.CENTER);
        setTextSize(20);
        setTextColor(c.getColor(R.color.ink));
        fill.setAlpha(120);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getHeight() / 2f);
            }
        });
        setClickable(true);
        hold.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
            if (progress >= 1) {
                release();
                performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
                action.run();
            }
        });
    }

    void onHeld(Runnable r) { action = r; }

    private void release() {
        hold.cancel();
        progress = 0;
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true); // a wobbly finger must not scroll the page
            hold.start();
        }
        if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) release();
        return true;
    }

    // TalkBack users cannot hold: their long-press gesture confirms instead
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
    }

    @Override public boolean performAccessibilityAction(int id, android.os.Bundle args) {
        if (id != AccessibilityNodeInfo.ACTION_LONG_CLICK) return super.performAccessibilityAction(id, args);
        action.run();
        return true;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        fill.setShader(Brand.across(0, 0, w, 0));
        fill.setAlpha(120);
        outline.setShader(Brand.across(0, 0, w, 0));
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawRect(0, 0, getWidth() * progress, getHeight(), fill);
        float inset = outline.getStrokeWidth() / 2, radius = getHeight() / 2f;
        canvas.drawRoundRect(inset, inset, getWidth() - inset, getHeight() - inset, radius, radius, outline);
        super.onDraw(canvas);
    }
}
