package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import com.fiskentra.app.weather.ChartViewport;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.function.DoubleFunction;

/**
 * A full-size line chart of an hourly series. Pinch to show more or fewer hours, drag to move in time,
 * tap for the value at a point, double-tap to go back to the first view. The time labels and the value
 * axis follow the window on screen, like a trading chart. Built in code only, so it has no XML constructor.
 */
@SuppressLint("ViewConstructor")
final class ZoomChartView extends View {
    interface Listener { void changed(ZoomChartView chart); }

    private static final long MAX_GAP = 3 * ChartViewport.HOUR;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path line = new Path(), fill = new Path();
    private final DashPathEffect dash;
    private final RectF box = new RectF();
    private final long[] times;
    private final double[] values;
    private final int color;
    private final Typeface typeface;
    private final ZoneId zone;
    private final double minRange;
    private final DoubleFunction<String> valueText;
    private final long homeStart, homeEnd;
    private final ChartViewport view;
    private final ScaleGestureDetector scale;
    private final GestureDetector gestures;
    private final DateTimeFormatter hour = DateTimeFormatter.ofPattern("HH:mm", Locale.US),
            day = DateTimeFormatter.ofPattern("EEE d", Locale.US),
            full = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.US);
    private Listener listener;
    /** Index of the point under the crosshair, or -1. */
    private int picked = -1;
    private double[] axis;

    ZoomChartView(Context context, Typeface typeface, long[] times, double[] values, int color, ZoneId zone,
                  long homeStart, long homeEnd, double minRange, DoubleFunction<String> valueText) {
        super(context);
        this.typeface = typeface;
        this.times = times;
        this.values = values;
        this.color = color;
        this.zone = zone;
        this.minRange = minRange;
        this.valueText = valueText;
        long first = times.length == 0 ? homeStart : times[0], last = times.length == 0 ? homeEnd : times[times.length - 1];
        view = new ChartViewport(Math.min(first, homeStart), Math.max(last, homeEnd), homeStart, homeEnd);
        this.homeStart = view.start();
        this.homeEnd = view.end();
        dash = new DashPathEffect(new float[]{dp(4), dp(3)}, 0);
        scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                // Horizontal finger distance zooms time; the value axis refits by itself.
                float previous = detector.getPreviousSpanX(), current = detector.getCurrentSpanX();
                double factor = previous > dp(24) && current > dp(24) ? current / previous : detector.getScaleFactor();
                view.zoom(factor, (detector.getFocusX() - left()) / Math.max(1f, right() - left()));
                changed();
                return true;
            }
        });
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override public boolean onScroll(MotionEvent first, MotionEvent e, float dx, float dy) {
                if (scale.isInProgress() || e.getPointerCount() > 1) return false;
                view.pan(Math.round(dx / Math.max(1f, right() - left()) * view.span()));
                changed();
                return true;
            }

            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                performClick();
                long time = timeAt(e.getX());
                int index = ChartViewport.nearest(times, values, time);
                picked = index >= 0 && times[index] >= view.start() && times[index] <= view.end() ? index : -1;
                changed();
                return true;
            }

            @Override public boolean onDoubleTap(MotionEvent e) {
                reset();
                return true;
            }
        });
        setContentDescription("Zoomable chart. Pinch to zoom, drag to move, tap for a value, double-tap to reset.");
    }

    void setListener(Listener listener) { this.listener = listener; }

    long viewStart() { return view.start(); }
    long viewEnd() { return view.end(); }
    /** Lowest and highest value in the window, or null. */
    double[] range() {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < times.length; i++) {
            if (times[i] < view.start() || times[i] > view.end() || !Double.isFinite(values[i])) continue;
            min = Math.min(min, values[i]);
            max = Math.max(max, values[i]);
        }
        return Double.isFinite(min) ? new double[]{min, max} : null;
    }

    /** Crosshair text such as "Tue 22 Dec, 14:00 · 3.4 °C", or null when nothing is picked. */
    String picked() {
        if (picked < 0) return null;
        return Instant.ofEpochMilli(times[picked]).atZone(zone).format(full) + " · " + valueText.apply(values[picked]);
    }

    void zoomBy(double factor) {
        view.zoom(factor, 0.5);
        changed();
    }

    void reset() {
        view.set(homeStart, homeEnd);
        picked = -1;
        changed();
    }

    private void changed() {
        if (picked >= 0 && (times[picked] < view.start() || times[picked] > view.end())) picked = -1;
        invalidate();
        if (listener != null) listener.changed(this);
    }

    // Taps call performClick from the gesture listener; the zoom buttons give the same control without gestures.
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null)
            getParent().requestDisallowInterceptTouchEvent(true);
        boolean handled = scale.onTouchEvent(event);
        handled = gestures.onTouchEvent(event) || handled;
        return handled || super.onTouchEvent(event);
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    private float left() { return dp(8); }
    private float right() { return getWidth() - dp(52); }
    private float top() { return dp(12); }
    private float bottom() { return getHeight() - dp(38); }

    /** Centre for a time label at x, moved in so it is not cut at the chart edges. */
    private float label(String text, float x) {
        float half = paint.measureText(text) / 2;
        return Math.max(half, Math.min(getWidth() - half, x));
    }

    private long timeAt(float x) {
        return view.start() + Math.round((x - left()) / Math.max(1f, right() - left()) * view.span());
    }

    private float x(long time) {
        return left() + (right() - left()) * (float) ((time - view.start()) / (double) view.span());
    }

    private float y(double value) {
        return bottom() - (bottom() - top()) * (float) ((value - axis[0]) / (axis[1] - axis[0]));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float left = left(), right = right(), top = top(), bottom = bottom();
        paint.setTypeface(typeface);
        paint.setTextSize(dp(11));
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeWidth(dp(0.5f));
        int lineColor = DesignScreens.LINE, muted = DesignScreens.MUTED, ink = DesignScreens.INK;

        axis = ChartViewport.valueAxis(times, values, view.start(), view.end(), minRange, 5);
        if (axis != null) {
            int decimals = (int) Math.max(0, Math.ceil(-Math.log10(axis[2]) - 1e-9));
            paint.setTextAlign(Paint.Align.LEFT);
            for (double value = axis[0]; value <= axis[1] + axis[2] / 2; value += axis[2]) {
                float y = y(value);
                paint.setColor(lineColor);
                canvas.drawLine(left, y, right, y, paint);
                paint.setColor(muted);
                canvas.drawText(String.format(Locale.US, "%." + decimals + "f", value), right + dp(6), y + dp(4), paint);
            }
        }

        // Time labels: hours on the first line, the date under each midnight.
        long span = view.span();
        long step = ChartViewport.timeStep(span, Math.max(2, (int) ((right - left) / dp(58))));
        paint.setTextAlign(Paint.Align.CENTER);
        ZonedDateTime cursor = Instant.ofEpochMilli(view.start()).atZone(zone).truncatedTo(ChronoUnit.DAYS);
        int stepHours = (int) (step / ChartViewport.HOUR);
        float firstMidnight = Float.NaN;
        while (cursor.toInstant().toEpochMilli() <= view.end()) {
            long time = cursor.toInstant().toEpochMilli();
            boolean midnight = cursor.getHour() == 0;
            if (time >= view.start()) {
                float x = x(time);
                paint.setColor(midnight ? Color.argb(255, 90, 100, 106) : lineColor);
                canvas.drawLine(x, top, x, bottom, paint);
                paint.setColor(muted);
                if (stepHours < 24) canvas.drawText(cursor.format(hour), label(cursor.format(hour), x), bottom + dp(15), paint);
                if (midnight) {
                    if (!Float.isFinite(firstMidnight)) firstMidnight = x;
                    paint.setColor(ink);
                    canvas.drawText(cursor.format(day), label(cursor.format(day), x), bottom + dp(31), paint);
                }
            }
            ZonedDateTime next = stepHours >= 24 ? cursor.plusDays(stepHours / 24) : cursor.plusHours(stepHours);
            // Keep labels on round local hours across a daylight-saving change.
            if (stepHours < 24 && next.toLocalDate().isAfter(cursor.toLocalDate()))
                next = cursor.toLocalDate().plusDays(1).atStartOfDay(zone);
            cursor = next;
        }
        {
            // With no midnight on screen still say which day it is.
            ZonedDateTime first = Instant.ofEpochMilli(view.start()).atZone(zone);
            String name = first.format(day);
            // Only where it does not run into the label of the next midnight.
            boolean room = !Float.isFinite(firstMidnight) || left + paint.measureText(name) * 1.5f + dp(8) < firstMidnight;
            if ((first.getHour() != 0 || first.getMinute() != 0) && room) {
                paint.setTextAlign(Paint.Align.LEFT);
                paint.setColor(ink);
                canvas.drawText(name, left, bottom + dp(31), paint);
            }
        }

        if (axis == null) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(muted);
            canvas.drawText("No data in this part of the forecast", (left + right) / 2, (top + bottom) / 2, paint);
            return;
        }

        canvas.save();
        canvas.clipRect(left, top - dp(4), right, bottom);
        line.reset();
        fill.reset();
        long previous = Long.MIN_VALUE;
        float runStart = Float.NaN, lastX = Float.NaN;
        for (int i = 0; i < times.length; i++) {
            if (!Double.isFinite(values[i])) continue;
            boolean near = times[i] >= view.start() - MAX_GAP && times[i] <= view.end() + MAX_GAP;
            if (!near) { previous = Long.MIN_VALUE; continue; }
            float x = x(times[i]), y = y(values[i]);
            if (previous == Long.MIN_VALUE || times[i] - previous > MAX_GAP) {
                if (Float.isFinite(runStart)) { fill.lineTo(lastX, bottom); fill.lineTo(runStart, bottom); fill.close(); }
                line.moveTo(x, y);
                fill.moveTo(x, y);
                runStart = x;
            } else {
                line.lineTo(x, y);
                fill.lineTo(x, y);
            }
            lastX = x;
            previous = times[i];
        }
        if (Float.isFinite(runStart)) { fill.lineTo(lastX, bottom); fill.lineTo(runStart, bottom); fill.close(); }
        paint.setColor(Color.argb(46, Color.red(color), Color.green(color), Color.blue(color)));
        canvas.drawPath(fill, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.8f));
        paint.setColor(color);
        canvas.drawPath(line, paint);

        long now = System.currentTimeMillis();
        if (now >= view.start() && now <= view.end()) {
            float x = x(now);
            paint.setStrokeWidth(dp(1));
            paint.setColor(ink);
            paint.setPathEffect(dash);
            canvas.drawLine(x, top, x, bottom, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("now", x + dp(4), top + dp(10), paint);
        }
        canvas.restore();

        if (picked >= 0) {
            float x = x(times[picked]), y = y(values[picked]);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(muted);
            paint.setPathEffect(dash);
            canvas.drawLine(x, top, x, bottom, paint);
            canvas.drawLine(left, y, right, y, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(ink);
            canvas.drawCircle(x, y, dp(4), paint);
            // The value on the axis, boxed like a price tag.
            String label = valueText.apply(values[picked]);
            paint.setTextAlign(Paint.Align.LEFT);
            float width = paint.measureText(label);
            box.set(right + dp(2), y - dp(9), Math.min(getWidth(), right + dp(10) + width), y + dp(9));
            if (box.right - box.left < width + dp(8)) box.left = getWidth() - width - dp(8);
            paint.setColor(color);
            canvas.drawRoundRect(box, dp(3), dp(3), paint);
            paint.setColor(DesignScreens.BG);
            canvas.drawText(label, box.left + dp(4), y + dp(4), paint);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
