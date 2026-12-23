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
 * A full-size line chart of a forecast series: hourly, daily or in blocks of hours. Pinch to show more or fewer hours, drag to move in time,
 * tap for the value at a point, double-tap to go back to the first view. The time labels and the value
 * axis follow the window on screen, like a trading chart. Built in code only, so it has no XML constructor.
 */
@SuppressLint("ViewConstructor")
final class ZoomChartView extends View {
    interface Listener { void changed(ZoomChartView chart); }

    /** What to draw. Only times, values, color, minRange, valueText and zone are required. */
    static final class Series {
        String title = "", unit = "", footer = "Open-Meteo weather model · the forecast, not measurements.";
        long[] times;
        double[] values;
        /** A second, dashed line in the same unit, with its name for the text above the chart. */
        double[] extra;
        String extraName = "";
        /** Name before the main value, only where the title does not make it clear. */
        String valueName = "";
        int color;
        ZoneId zone;
        /** The value axis is never narrower than this, and stays between floor and ceiling. */
        double minRange, floor = Double.NaN, ceiling = Double.NaN;
        DoubleFunction<String> valueText;
        /** Above 0: each value holds for this long from its time and is drawn as a flat step. */
        long blockMillis;
        /** One value per day: dates without hours, and the forecast part dashed. */
        boolean daily;
        /** Longest pause between points that the line still crosses, and the closest zoom. */
        long maxGap = 3 * ChartViewport.HOUR, minSpan = ChartViewport.MIN_SPAN;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path line = new Path(), fill = new Path(), second = new Path();
    private final Series series;
    /** The marker for the present: this moment, or the start of today for daily values. */
    private final long now;
    private final DashPathEffect dash;
    private final RectF box = new RectF();
    private final long[] times;
    private final double[] values;
    private final int color;
    private final Typeface typeface;
    private final ZoneId zone;
    private final DoubleFunction<String> valueText;
    private final long homeStart, homeEnd;
    private final ChartViewport view;
    private final ScaleGestureDetector scale;
    private final GestureDetector gestures;
    private final DateTimeFormatter hour = DateTimeFormatter.ofPattern("HH:mm", Locale.US),
            day = DateTimeFormatter.ofPattern("EEE d", Locale.US),
            month = DateTimeFormatter.ofPattern("d MMM", Locale.US),
            date = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US);
    private Listener listener;
    /** Index of the point under the crosshair, or -1. */
    private int picked = -1;
    private double[] axis;

    ZoomChartView(Context context, Typeface typeface, Series series, long homeStart, long homeEnd) {
        super(context);
        this.typeface = typeface;
        this.series = series;
        times = series.times;
        values = series.values;
        color = series.color;
        zone = series.zone;
        valueText = series.valueText;
        long current = System.currentTimeMillis();
        now = series.daily ? Instant.ofEpochMilli(current).atZone(zone).truncatedTo(ChronoUnit.DAYS).toInstant().toEpochMilli()
                : current;
        long first = times.length == 0 ? homeStart : times[0];
        long last = times.length == 0 ? homeEnd : times[times.length - 1] + series.blockMillis;
        view = new ChartViewport(Math.min(first, homeStart), Math.max(last, homeEnd), homeStart, homeEnd, series.minSpan);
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
                picked = series.blockMillis > 0 ? ChartViewport.block(times, series.blockMillis, time)
                        : ChartViewport.nearest(times, values, time);
                if (!onScreen(picked)) picked = -1;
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
    double[] range() { return range(values); }

    /** The same for the second line, or null without one. */
    double[] extraRange() { return series.extra == null ? null : range(series.extra); }

    private double[] range(double[] of) {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < times.length; i++) {
            if (!onScreen(i) || !Double.isFinite(of[i])) continue;
            min = Math.min(min, of[i]);
            max = Math.max(max, of[i]);
        }
        return Double.isFinite(min) ? new double[]{min, max} : null;
    }

    /** Whether a point, or some of its block, is in the window. */
    private boolean onScreen(int index) {
        if (index < 0) return false;
        return times[index] <= view.end() && (series.blockMillis > 0 ? times[index] + series.blockMillis > view.start()
                : times[index] >= view.start());
    }

    /** Crosshair text such as "Tue 22 Dec, 14:00 · 3.4 °C", or null when nothing is picked. */
    String picked() {
        if (picked < 0) return null;
        ZonedDateTime at = Instant.ofEpochMilli(times[picked]).atZone(zone);
        String text = at.format(date);
        if (!series.daily) text += ", " + at.format(hour);
        if (series.blockMillis > 0)
            text += "–" + Instant.ofEpochMilli(times[picked] + series.blockMillis).atZone(zone).format(hour);
        text += " · " + (series.valueName.isEmpty() ? "" : series.valueName + " ") + valueText.apply(values[picked]);
        if (series.extra != null && Double.isFinite(series.extra[picked]))
            text += " · " + series.extraName + " " + valueText.apply(series.extra[picked]);
        return text;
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
        if (!onScreen(picked)) picked = -1;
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

        axis = ChartViewport.valueAxis(times, values, series.extra, view.start(), view.end(), series.minRange, 5,
                series.floor, series.ceiling);
        if (axis != null) {
            int decimals = (int) Math.max(0, Math.ceil(-Math.log10(axis[2]) - 1e-9));
            paint.setTextAlign(Paint.Align.LEFT);
            for (double value = axis[0]; value <= axis[1] + axis[2] * 1e-6; value += axis[2]) {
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
        if (series.daily) step = Math.max(step, 24 * ChartViewport.HOUR);
        int stepHours = (int) (step / ChartViewport.HOUR);
        // Several days between labels: count from a fixed day so the labels do not jump while dragging.
        if (stepHours > 24) cursor = cursor.minusDays(Math.floorMod(cursor.toLocalDate().toEpochDay(), (long) stepHours / 24));
        DateTimeFormatter dayLabel = stepHours > 48 ? month : day;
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
                    canvas.drawText(cursor.format(dayLabel), label(cursor.format(dayLabel), x), bottom + dp(31), paint);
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
            String name = first.format(dayLabel);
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
        trace(values, line, fill, bottom);
        paint.setColor(Color.argb(46, Color.red(color), Color.green(color), Color.blue(color)));
        canvas.drawPath(fill, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.8f));
        paint.setColor(color);
        if (series.daily && now < view.end()) {
            // Solid up to today, dashed after it.
            float today = Math.max(left, x(now));
            canvas.save();
            canvas.clipRect(left, top - dp(4), today, bottom);
            canvas.drawPath(line, paint);
            canvas.restore();
            canvas.save();
            canvas.clipRect(today, top - dp(4), right, bottom);
            paint.setPathEffect(dash);
            canvas.drawPath(line, paint);
            paint.setPathEffect(null);
            canvas.restore();
        } else {
            canvas.drawPath(line, paint);
        }
        if (series.extra != null) {
            trace(series.extra, second, null, bottom);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(muted);
            paint.setPathEffect(dash);
            canvas.drawPath(second, paint);
            paint.setPathEffect(null);
        }

        if (now >= view.start() && now <= view.end()) {
            float x = x(now);
            paint.setStrokeWidth(dp(1));
            paint.setColor(ink);
            paint.setPathEffect(dash);
            canvas.drawLine(x, top, x, bottom, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(series.daily ? "today" : "now", x + dp(4), top + dp(10), paint);
        }
        canvas.restore();

        if (picked >= 0) {
            // A block is marked in its middle, or in the middle of the part on screen.
            float x = series.blockMillis == 0 ? x(times[picked])
                    : (Math.max(left, x(times[picked])) + Math.min(right, x(times[picked] + series.blockMillis))) / 2;
            float y = y(values[picked]);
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

    /** Builds the line, and the area under it when {@code area} is given, for the part near the window. */
    private void trace(double[] of, Path path, Path area, float bottom) {
        path.reset();
        if (area != null) area.reset();
        long block = series.blockMillis, gap = block > 0 ? 0 : series.maxGap, margin = Math.max(block, series.maxGap);
        long previous = Long.MIN_VALUE;
        float runStart = Float.NaN, lastX = Float.NaN;
        for (int i = 0; i < times.length; i++) {
            if (!Double.isFinite(of[i])) continue;
            if (times[i] < view.start() - margin || times[i] > view.end() + margin) continue;
            float x = x(times[i]), y = y(of[i]);
            if (previous == Long.MIN_VALUE || times[i] - previous > gap) {
                close(area, runStart, lastX, bottom);
                path.moveTo(x, y);
                if (area != null) area.moveTo(x, y);
                runStart = x;
            } else {
                path.lineTo(x, y);
                if (area != null) area.lineTo(x, y);
            }
            if (block > 0) {
                x = x(times[i] + block);
                path.lineTo(x, y);
                if (area != null) area.lineTo(x, y);
            }
            lastX = x;
            previous = times[i] + block;
        }
        close(area, runStart, lastX, bottom);
    }

    private static void close(Path area, float from, float to, float bottom) {
        if (area == null || !Float.isFinite(from)) return;
        area.lineTo(to, bottom);
        area.lineTo(from, bottom);
        area.close();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
