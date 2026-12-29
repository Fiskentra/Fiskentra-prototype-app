package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.SeekBar;

import com.fiskentra.app.R;
import com.fiskentra.app.model.HsvColor;

import java.util.function.IntConsumer;

/** Marker colour: a round palette, a bar for darker shades and a circle for the colour of the point type. */
@SuppressLint("ViewConstructor")
final class ColorWheel extends LinearLayout {
    private static final float DISC = 200, THUMB = 13;

    private final IntConsumer changed;
    private final Disc disc;
    private final Shade shade;
    private final TypeCircle typeCircle;
    /** 0 is the colour of the type. A stored colour stays exactly as it is until the finger picks another. */
    private int selected, typeColor;
    private float hue, saturation, brightness = 1;
    private Bitmap typeIcon;

    ColorWheel(Context context, IntConsumer changed) {
        super(context);
        this.changed = changed;
        setOrientation(VERTICAL);
        FrameLayout top = new FrameLayout(context);
        top.addView(disc = new Disc(context), new FrameLayout.LayoutParams(px(DISC), px(DISC), Gravity.CENTER));
        top.addView(typeCircle = new TypeCircle(context), new FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP | Gravity.START));
        LayoutParams topLp = new LayoutParams(-1, px(DISC));
        topLp.topMargin = px(4);
        addView(top, topLp);
        LayoutParams shadeLp = new LayoutParams(-1, px(48));
        shadeLp.topMargin = px(4);
        addView(shade = new Shade(context), shadeLp);
    }

    int selected() { return selected; }

    void select(int color) {
        selected = color;
        place(color == 0 ? typeColor : color);
    }

    void type(int color, Bitmap icon) {
        boolean moved = color != typeColor;
        typeColor = color;
        typeIcon = icon;
        if (selected == 0 && moved) place(color);
        typeCircle.invalidate();
    }

    private void place(int color) {
        float[] hsv = HsvColor.fromColor(color);
        // Black and gray have no hue of their own: the mark keeps its direction.
        if (hsv[1] > 0) hue = hsv[0];
        saturation = hsv[1];
        brightness = hsv[2];
        refresh();
    }

    private void pick() {
        selected = HsvColor.toColor(hue, saturation, brightness);
        refresh();
        changed.accept(selected);
    }

    private void refresh() {
        disc.setContentDescription(getContext().getString(R.string.map_point_color_wheel, Math.round(hue)));
        shade.setContentDescription(getContext().getString(R.string.map_point_color_brightness, Math.round(brightness * 100)));
        disc.invalidate();
        shade.invalidate();
        typeCircle.invalidate();
    }

    private void drawThumb(Canvas canvas, Paint paint, float x, float y, int color) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99000000);
        canvas.drawCircle(x, y, dp(THUMB), paint);
        paint.setColor(0xffffffff);
        canvas.drawCircle(x, y, dp(THUMB - 1), paint);
        paint.setColor(color);
        canvas.drawCircle(x, y, dp(THUMB - 4), paint);
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
    private int px(float value) { return Math.round(dp(value)); }

    /** A part that is dragged, and is moved in steps by a screen reader. */
    private abstract class Slider extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean dragging;

        Slider(Context context) { super(context); setFocusable(true); }

        abstract boolean hit(float x, float y);
        abstract void moveTo(float x, float y, boolean first);
        abstract void step(int direction);
        abstract int range();
        abstract float position();

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (!hit(event.getX(), event.getY())) return false;
                    dragging = true;
                    // The form scrolls vertically and must not take the finger over.
                    getParent().requestDisallowInterceptTouchEvent(true);
                    moveTo(event.getX(), event.getY(), true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) moveTo(event.getX(), event.getY(), false);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) performClick();
                    dragging = false;
                    return true;
                default:
                    if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) dragging = false;
                    return true;
            }
        }

        @Override public CharSequence getAccessibilityClassName() { return SeekBar.class.getName(); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, range(), position()));
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }

        @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
            if (action != AccessibilityNodeInfo.ACTION_SCROLL_FORWARD && action != AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                return super.performAccessibilityAction(action, arguments);
            step(action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1);
            pick();
            return true;
        }
    }

    /** The direction is the hue; the colours run from white in the middle to full at the edge. */
    private final class Disc extends Slider {
        private Shader hues, white;

        Disc(Context context) { super(context); }

        private float radius() { return getWidth() / 2f - dp(THUMB); }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            float x = width / 2f, y = height / 2f;
            hues = new SweepGradient(x, y, new int[]{0xffff0000, 0xffffff00, 0xff00ff00, 0xff00ffff, 0xff0000ff, 0xffff00ff, 0xffff0000}, null);
            white = new RadialGradient(x, y, Math.max(1, radius()), 0xffffffff, 0x00ffffff, Shader.TileMode.CLAMP);
        }

        @Override boolean hit(float x, float y) {
            return Math.hypot(x - getWidth() / 2f, y - getHeight() / 2f) <= getWidth() / 2f;
        }

        @Override void moveTo(float x, float y, boolean first) {
            float dx = x - getWidth() / 2f, dy = y - getHeight() / 2f;
            float away = Math.min(1, (float) Math.hypot(dx, dy) / radius());
            // A finger hits neither the middle nor the edge exactly: near them it is pure white or full colour.
            saturation = away < .06f ? 0 : away > .96f ? 1 : away;
            if (saturation > 0) hue = ((float) Math.toDegrees(Math.atan2(dy, dx)) + 360) % 360;
            // On a black palette nothing would seem to happen.
            if (first && brightness < .2f) brightness = 1;
            pick();
        }

        @Override void step(int direction) {
            if (saturation == 0) saturation = 1;
            if (brightness < .2f) brightness = 1;
            hue = (hue + 15 * direction + 360) % 360;
        }

        @Override int range() { return 360; }
        @Override float position() { return hue; }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float x = getWidth() / 2f, y = getHeight() / 2f, radius = radius();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffffffff);
            paint.setShader(hues);
            canvas.drawCircle(x, y, radius, paint);
            paint.setShader(white);
            canvas.drawCircle(x, y, radius, paint);
            paint.setShader(null);
            paint.setColor(Math.round(255 * (1 - brightness)) << 24);
            canvas.drawCircle(x, y, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(Palette.LINE);
            canvas.drawCircle(x, y, radius, paint);
            double angle = Math.toRadians(hue);
            drawThumb(canvas, paint, x + (float) Math.cos(angle) * saturation * radius, y + (float) Math.sin(angle) * saturation * radius,
                    HsvColor.toColor(hue, saturation, brightness));
        }
    }

    /** From black to the full colour chosen in the palette. */
    private final class Shade extends Slider {
        private final RectF bar = new RectF();
        private Shader shader;
        private int shaderColor;

        Shade(Context context) { super(context); }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) { shader = null; }
        @Override boolean hit(float x, float y) { return true; }

        @Override void moveTo(float x, float y, boolean first) {
            float edge = dp(THUMB);
            brightness = Math.max(0, Math.min(1, (x - edge) / Math.max(1, getWidth() - 2 * edge)));
            pick();
        }

        @Override void step(int direction) { brightness = Math.max(0, Math.min(1, brightness + .1f * direction)); }
        @Override int range() { return 100; }
        @Override float position() { return brightness * 100; }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float edge = dp(THUMB), y = getHeight() / 2f, end = getWidth() - edge;
            int full = HsvColor.toColor(hue, saturation, 1);
            if (shader == null || shaderColor != full) {
                shader = new LinearGradient(edge, 0, end, 0, 0xff000000, full, Shader.TileMode.CLAMP);
                shaderColor = full;
            }
            bar.set(edge - dp(8), y - dp(8), end + dp(8), y + dp(8));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffffffff);
            paint.setShader(shader);
            canvas.drawRoundRect(bar, dp(8), dp(8), paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(Palette.LINE);
            canvas.drawRoundRect(bar, dp(8), dp(8), paint);
            drawThumb(canvas, paint, edge + brightness * (end - edge), y, HsvColor.toColor(hue, saturation, brightness));
        }
    }

    /** Back to the colour of the point type. */
    private final class TypeCircle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF box = new RectF();

        TypeCircle(Context context) {
            super(context);
            setFocusable(true);
            setContentDescription(context.getString(R.string.map_point_color_type));
            setOnClickListener(v -> { select(0); changed.accept(0); });
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float x = getWidth() / 2f, y = getHeight() / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(typeColor);
            canvas.drawCircle(x, y, dp(16), paint);
            if (typeIcon != null && !typeIcon.isRecycled()) {
                box.set(x - dp(10), y - dp(10), x + dp(10), y + dp(10));
                canvas.drawBitmap(typeIcon, null, box, paint);
            }
            boolean chosen = selected == 0;
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(chosen ? Palette.ACCENT : Palette.LINE);
            paint.setStrokeWidth(dp(chosen ? 3 : 1));
            canvas.drawCircle(x, y, dp(chosen ? 21 : 16), paint);
        }

        @Override public CharSequence getAccessibilityClassName() { return RadioButton.class.getName(); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);
            info.setChecked(selected == 0);
        }
    }
}
