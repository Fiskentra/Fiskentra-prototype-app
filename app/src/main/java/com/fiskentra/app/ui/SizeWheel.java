package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.OverScroller;
import android.widget.SeekBar;

import com.fiskentra.app.R;
import com.fiskentra.app.model.SavedPoint;

import java.util.function.IntConsumer;

/** A horizontal wheel from 0 to 100: the scale turns under a fixed mark. */
@SuppressLint("ViewConstructor")
final class SizeWheel extends View {
    private static final int STEP = SavedPoint.SIZE_STEP, LAST = 100 / STEP;
    private static final float SPACING = 18;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final OverScroller scroller;
    private final IntConsumer changed;
    private final int slop;
    private VelocityTracker velocity;
    /** Position on the scale in pixels from 0. */
    private float offset, downX, lastX;
    private boolean dragging;
    private int index;

    SizeWheel(Context context, IntConsumer changed) {
        super(context);
        this.changed = changed;
        scroller = new OverScroller(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        paint.setTextAlign(Paint.Align.CENTER);
        setFocusable(true);
    }

    int value() { return index * STEP; }

    void setValue(int percent) {
        scroller.forceFinished(true);
        offset = clampIndex(Math.round(percent / (float) STEP)) * spacing();
        settle(false);
        invalidate();
    }

    private static int clampIndex(int value) { return Math.max(0, Math.min(LAST, value)); }
    private float spacing() { return dp(SPACING); }

    private void settle(boolean byHand) {
        int now = clampIndex(Math.round(offset / spacing()));
        if (now == index) return;
        index = now;
        if (byHand) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        describe();
        changed.accept(value());
    }

    private void describe() {
        setContentDescription(getContext().getString(R.string.map_point_size, value()));
    }

    private void glideTo(int target) {
        int from = Math.round(offset), to = Math.round(clampIndex(target) * spacing());
        scroller.startScroll(from, 0, to - from, 0, 200);
        postInvalidateOnAnimation();
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                downX = lastX = event.getX();
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(event.getX() - downX) > slop) {
                    dragging = true;
                    lastX = event.getX();
                    // The form around the wheel scrolls vertically and must not take the gesture over.
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    offset = Math.max(0, Math.min(LAST * spacing(), offset + lastX - event.getX()));
                    lastX = event.getX();
                    settle(true);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    velocity.computeCurrentVelocity(1000);
                    // Ends on a mark, wherever the turn would have run out.
                    glideTo(Math.round((offset - velocity.getXVelocity() * .12f) / spacing()));
                } else {
                    glideTo(Math.round((offset + event.getX() - getWidth() / 2f) / spacing()));
                    performClick();
                }
                release();
                return true;
            case MotionEvent.ACTION_CANCEL:
                glideTo(index);
                release();
                return true;
            default:
                return true;
        }
    }

    private void release() { dragging = false; velocity.recycle(); velocity = null; }

    @Override public void computeScroll() {
        if (!scroller.computeScrollOffset()) return;
        offset = scroller.getCurrX();
        settle(true);
        postInvalidateOnAnimation();
    }

    @Override protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Math.round(dp(64)));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float middle = getWidth() / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Palette.PANEL);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), dp(12), dp(12), paint);
        paint.setTextSize(dp(13));
        for (int i = 0; i <= LAST; i++) {
            float x = middle + i * spacing() - offset, away = Math.abs(x - middle) / middle;
            if (away >= 1) continue;
            boolean numbered = i % 2 == 0;
            paint.setColor(Palette.INK);
            paint.setAlpha(Math.round(255 * (1 - away * away)));
            paint.setStrokeWidth(dp(numbered ? 2 : 1.5f));
            canvas.drawLine(x, dp(10), x, dp(numbered ? 30 : 23), paint);
            if (numbered) canvas.drawText(Integer.toString(i * STEP), x, dp(50), paint);
        }
        paint.setColor(Palette.ACCENT);
        paint.setStrokeWidth(dp(4));
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(middle, dp(6), middle, dp(34), paint);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    @Override public CharSequence getAccessibilityClassName() { return SeekBar.class.getName(); }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, 100, value()));
        if (index < LAST) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        if (index > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            int next = clampIndex(index + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1));
            if (next == index) return false;
            setValue(next * STEP);
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
}
