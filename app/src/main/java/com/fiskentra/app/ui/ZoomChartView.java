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

import com.fiskentra.app.weather.ChartData;
import com.fiskentra.app.weather.ChartLevels;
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
 * axis follow the window on screen, like a trading chart. Zoomed out over months and years it shows the average
 * of each day, week, month or year with a band from the lowest to the highest value, and asks for earlier years
 * when the window reaches the first value. Built in code only, so it has no XML constructor.
 */
@SuppressLint("ViewConstructor")
final class ZoomChartView extends View {
    interface Listener { void changed(ZoomChartView chart); }

    /** Asked for earlier values when the window has reached the first one. */
    interface Past { void wanted(); }

    /** What to draw. Only times, values, color, minRange, valueText and zone are required. */
    static final class Series {
        String title = "", unit = "", footer = "Open-Meteo weather model · the forecast, not measurements.",
                pastFooter = "Open-Meteo weather models · past years are modelled too, not measured at a station.";
        /** The detailed values; blocks of hours have an end of their own. */
        ChartData data;
        /** Whether the second line shows the highest value of a day or month (gusts) and not the average. */
        boolean extraHighest;
        String extraName = "";
        /** Name before the main value, only where the title does not make it clear. */
        String valueName = "";
        int color;
        ZoneId zone;
        /** The value axis is never narrower than this, and stays between floor and ceiling. */
        double minRange, floor = Double.NaN, ceiling = Double.NaN;
        DoubleFunction<String> valueText;
        /** Text for an amount drawn as a bar, and the amount below which bars do not fill their full height. */
        DoubleFunction<String> barText;
        double barMin;
        /** The detailed values hold until their end and are drawn as flat steps. */
        boolean blocks;
        /** Zone whose days are averaged, when it is not {@link #zone}. */
        ZoneId dayZone;
        /** One value per day: dates without hours, and the forecast part dashed. */
        boolean daily;
        /** Longest pause between points that the line still crosses, and the closest zoom. */
        long maxGap = 3 * ChartViewport.HOUR, minSpan = ChartViewport.MIN_SPAN;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path line = new Path(), fill = new Path(), second = new Path(), band = new Path();
    private final Series series;
    /** The marker for the present: this moment, or the start of today for daily values. */
    private final long now;
    private final DashPathEffect dash;
    private final RectF box = new RectF();
    private ChartLevels levels;
    /** What the window shows now. */
    private ChartLevels.Level level;
    private ChartData data;
    private final double[][] columns = new double[4][];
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
            date = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US),
            dateYear = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.US),
            monthName = DateTimeFormatter.ofPattern("MMM", Locale.US),
            monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US);
    private Listener listener;
    private Past past;
    /** Index of the point under the crosshair, or -1, and its time, which stays when the level changes. */
    private int picked = -1;
    private long pickedTime;
    /** Set while the last gesture asked for more time than there are values. */
    private boolean widen;
    private double[] axis;

    ZoomChartView(Context context, Typeface typeface, Series series, long homeStart, long homeEnd) {
        super(context);
        this.typeface = typeface;
        this.series = series;
        color = series.color;
        zone = series.zone;
        valueText = series.valueText;
        long current = System.currentTimeMillis();
        now = series.daily ? Instant.ofEpochMilli(current).atZone(zone).truncatedTo(ChronoUnit.DAYS).toInstant().toEpochMilli()
                : current;
        levels = new ChartLevels(series.data, null, series.daily, series.dayZone == null ? zone : series.dayZone, series.extraHighest);
        long first = Math.min(levels.start(), homeStart), last = Math.max(levels.end(), homeEnd);
        view = new ChartViewport(first, last, homeStart, homeEnd, series.minSpan);
        this.homeStart = view.start();
        this.homeEnd = view.end();
        chooseLevel();
        dash = new DashPathEffect(new float[]{dp(4), dp(3)}, 0);
        scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                // Horizontal finger distance zooms time; the value axis refits by itself.
                float previous = detector.getPreviousSpanX(), current = detector.getCurrentSpanX();
                double factor = previous > dp(24) && current > dp(24) ? current / previous : detector.getScaleFactor();
                view.zoom(factor, (detector.getFocusX() - left()) / Math.max(1f, right() - left()));
                changed();
                if (factor < 1) wantPast(true);
                return true;
            }
        });
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override public boolean onScroll(MotionEvent first, MotionEvent e, float dx, float dy) {
                if (scale.isInProgress() || e.getPointerCount() > 1) return false;
                view.pan(view.distance(dx / Math.max(1f, right() - left())));
                changed();
                if (dx < 0) wantPast(false);
                return true;
            }

            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                performClick();
                picked = data.at(timeAt(e.getX()));
                if (!onScreen(picked)) picked = -1;
                if (picked >= 0) pickedTime = data.middle(picked);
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

    void setPast(Past past) { this.past = past; }

    /** Shows values with earlier ones added; after zooming out the window grows into them. */
    void setLevels(ChartLevels levels) {
        this.levels = levels;
        boolean grow = widen && view.atStart();
        view.extend(levels.start());
        if (grow) view.set(view.end() - 2 * view.span(), view.end());
        widen = false;
        changed();
    }

    private void wantPast(boolean zoomedOut) {
        if (past == null || !view.atStart()) return;
        widen = zoomedOut;
        past.wanted();
    }

    private void chooseLevel() {
        level = levels.level(view.start(), view.end());
        data = levels.at(level);
        columns[0] = data.values;
        columns[1] = data.low;
        columns[2] = data.high;
        columns[3] = data.extra;
    }

    /** Whether each point is one value and not the average of a day, week or month. */
    boolean detailed() { return level == ChartLevels.Level.RAW; }

    /** "day", "week", "month" or "year" for averages; "hour" for detailed values. */
    String levelName() {
        return level == ChartLevels.Level.RAW ? "hour" : level.name().toLowerCase(Locale.US);
    }

    long firstTime() { return levels.start(); }
    long viewStart() { return view.start(); }
    long viewEnd() { return view.end(); }

    /** Lowest and highest value in the window, or null. */
    double[] range() {
        double[] low = range(data.low == null ? data.values : data.low), high = data.high == null ? low : range(data.high);
        return low == null || high == null ? null : new double[]{low[0], high[1]};
    }

    /** The same for the second line and for the bars, or null without them. */
    double[] extraRange() { return data.extra == null ? null : range(data.extra); }
    double[] barRange() { return data.bars == null ? null : range(data.bars); }

    private double[] range(double[] of) {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int i = data.from(view.start()), end = data.to(view.end()); i < end; i++) {
            if (!Double.isFinite(of[i])) continue;
            min = Math.min(min, of[i]);
            max = Math.max(max, of[i]);
        }
        return Double.isFinite(min) ? new double[]{min, max} : null;
    }

    /** Whether a point, or some of its stretch, is in the window. */
    private boolean onScreen(int index) {
        return index >= 0 && data.times[index] <= view.end() && data.ends[index] >= view.start();
    }

    /** Crosshair text such as "Tue 22 Dec, 14:00 · 3.4 °C", or null when nothing is picked. */
    String picked() {
        if (picked < 0) return null;
        boolean single = detailed();
        ZoneId of = single || series.dayZone == null ? zone : series.dayZone;
        ZonedDateTime at = Instant.ofEpochMilli(data.times[picked]).atZone(of);
        boolean thisYear = at.getYear() == Instant.ofEpochMilli(now).atZone(of).getYear();
        String text = level == ChartLevels.Level.YEAR ? "Year " + at.getYear() : level == ChartLevels.Level.MONTH ? at.format(monthYear) : at.format(thisYear ? date : dateYear);
        if (level == ChartLevels.Level.WEEK) text = "Week from " + text;
        if (single && !series.daily) {
            text += ", " + at.format(hour);
            if (series.blocks) text += "–" + Instant.ofEpochMilli(data.ends[picked]).atZone(of).format(hour);
        }
        String name = series.valueName.isEmpty() ? "" : series.valueName + " ";
        if (Double.isFinite(data.values[picked])) {
            text += " · " + name + (single ? "" : "average ") + valueText.apply(data.values[picked]);
            if (!single) text += ", " + fromTo(data.low[picked], data.high[picked]);
        }
        if (data.extra != null && Double.isFinite(data.extra[picked]))
            text += " · " + series.extraName + (single ? " " : series.extraHighest ? " up to " : " average ")
                    + valueText.apply(data.extra[picked]);
        if (data.bars != null && Double.isFinite(data.bars[picked])) text += " · rain " + series.barText.apply(data.bars[picked]);
        return text;
    }

    /** "from 2 to 4 m/s": the unit once when both have the same. */
    String fromTo(double low, double high) {
        String from = valueText.apply(low), to = valueText.apply(high);
        int unit = to.lastIndexOf(' ');
        if (unit > 0 && from.endsWith(to.substring(unit))) from = from.substring(0, from.length() - (to.length() - unit));
        return "from " + from + " to " + to;
    }

    void zoomBy(double factor) {
        // Zoom in on the picked point, so a day found in another year is not lost on the way.
        double focus = picked < 0 ? 0.5 : (data.middle(picked) - view.start()) / (double) view.span();
        view.zoom(factor, factor > 1 ? focus : 0.5);
        changed();
        if (factor < 1) wantPast(true);
    }

    void reset() {
        view.set(homeStart, homeEnd);
        picked = -1;
        changed();
    }

    private void changed() {
        ChartData before = data;
        chooseLevel();
        if (picked >= 0 && before != data) picked = data.at(pickedTime);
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
        return view.start() + view.distance((x - left()) / Math.max(1f, right() - left()));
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

        axis = ChartViewport.valueAxis(data.times, columns, view.start(), view.end(), series.minRange, 5,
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
        int most = Math.max(2, (int) ((right - left) / dp(58)));
        if (ChartViewport.byMonths(span, most)) monthLabels(canvas, ChartViewport.monthStep(span, most));
        else dayLabels(canvas, ChartViewport.timeStep(span, most));

        if (axis == null) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(muted);
            canvas.drawText("No values in this part", (left + right) / 2, (top + bottom) / 2, paint);
            return;
        }

        canvas.save();
        canvas.clipRect(left, top - dp(4), right, bottom);
        if (data.bars != null) drawBars(canvas, bottom);
        boolean averages = data.low != null;
        trace(data.values, line, averages ? null : fill, bottom);
        paint.setColor(Color.argb(averages ? 80 : 46, Color.red(color), Color.green(color), Color.blue(color)));
        if (averages) {
            traceBand();
            canvas.drawPath(band, paint);
        } else {
            canvas.drawPath(fill, paint);
        }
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
        if (data.extra != null) {
            trace(data.extra, second, null, bottom);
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
            String present = series.daily ? "today" : "now";
            boolean room = x + dp(8) + paint.measureText(present) < right;
            paint.setTextAlign(room ? Paint.Align.LEFT : Paint.Align.RIGHT);
            canvas.drawText(present, x + dp(room ? 4 : -4), top + dp(10), paint);
        }
        canvas.restore();

        if (picked >= 0) {
            // A block is marked in its middle, or in the middle of the part on screen.
            float x = (Math.max(left, x(data.times[picked])) + Math.min(right, x(data.ends[picked]))) / 2;
            // Past years have no rain chance: the mark goes to the second line, or stays off the value axis.
            boolean main = Double.isFinite(data.values[picked]);
            double value = main ? data.values[picked] : data.extra == null ? Double.NaN : data.extra[picked];
            float y = y(value);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(muted);
            paint.setPathEffect(dash);
            canvas.drawLine(x, top, x, bottom, paint);
            if (Double.isFinite(value)) canvas.drawLine(left, y, right, y, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            if (!Double.isFinite(value)) return;
            paint.setColor(ink);
            canvas.drawCircle(x, y, dp(4), paint);
            // The value on the axis, boxed like a price tag.
            String label = valueText.apply(value);
            paint.setTextAlign(Paint.Align.LEFT);
            float width = paint.measureText(label);
            box.set(right + dp(2), y - dp(9), Math.min(getWidth(), right + dp(10) + width), y + dp(9));
            if (box.right - box.left < width + dp(8)) box.left = getWidth() - width - dp(8);
            paint.setColor(main ? color : muted);
            canvas.drawRoundRect(box, dp(3), dp(3), paint);
            paint.setColor(DesignScreens.BG);
            canvas.drawText(label, box.left + dp(4), y + dp(4), paint);
        }
    }

    /** Labels under hours, days or weeks. */
    private void dayLabels(Canvas canvas, long step) {
        float left = left(), top = top(), bottom = bottom();
        int lineColor = DesignScreens.LINE, muted = DesignScreens.MUTED, ink = DesignScreens.INK;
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
    }

    /** Labels at the first day of months or years, with the year under each January. */
    private void monthLabels(Canvas canvas, int months) {
        float top = top(), bottom = bottom();
        paint.setTextAlign(Paint.Align.CENTER);
        ZonedDateTime cursor = Instant.ofEpochMilli(view.start()).atZone(zone).truncatedTo(ChronoUnit.DAYS).withDayOfMonth(1);
        cursor = cursor.minusMonths(Math.floorMod(cursor.getYear() * 12L + cursor.getMonthValue() - 1, (long) months));
        boolean yearShown = false;
        for (; cursor.toInstant().toEpochMilli() <= view.end(); cursor = cursor.plusMonths(months)) {
            long time = cursor.toInstant().toEpochMilli();
            if (time < view.start()) continue;
            float x = x(time);
            boolean january = cursor.getMonthValue() == 1;
            String year = String.valueOf(cursor.getYear());
            paint.setColor(january ? Color.argb(255, 90, 100, 106) : DesignScreens.LINE);
            canvas.drawLine(x, top, x, bottom, paint);
            if (months < 12) {
                paint.setColor(DesignScreens.MUTED);
                String name = cursor.format(monthName);
                canvas.drawText(name, label(name, x), bottom + dp(15), paint);
            }
            if (months >= 12 || january || !yearShown) {
                paint.setColor(DesignScreens.INK);
                canvas.drawText(year, label(year, x), bottom + dp(months < 12 ? 31 : 15), paint);
                yearShown = true;
            }
        }
    }

    /** Amounts from the bottom up, at most a third of the chart, so they do not hide the lines. */
    private void drawBars(Canvas canvas, float bottom) {
        double[] range = barRange();
        if (range == null) return;
        double most = Math.max(range[1], series.barMin);
        float height = (bottom - top()) / 3;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(150, 120, 190, 255));
        for (int i = data.from(view.start()), end = data.to(view.end() + ChartViewport.HOUR); i < end; i++) {
            if (!(data.bars[i] > 0)) continue;
            // An hourly amount is what fell in the hour before its time.
            float from = x(data.ends[i] == data.times[i] ? data.times[i] - ChartViewport.HOUR : data.times[i]), to = x(data.ends[i]);
            if (to - from > dp(3)) to -= dp(1);
            canvas.drawRect(from, bottom - height * (float) (data.bars[i] / most), Math.max(to, from + 1), bottom, paint);
        }
    }

    private int traceFrom() { return Math.max(0, data.from(view.start()) - 3); }
    private int traceTo() { return Math.min(data.size(), data.to(view.end()) + 3); }

    /** Longest distance between two points that the line still crosses. */
    private long gap(int i) {
        return Math.max(series.maxGap, 5 * (data.ends[i] - data.times[i]) / 2);
    }

    /** The area between the lowest and the highest value of each day, week or month. */
    private void traceBand() {
        band.reset();
        int start = -1, last = -1;
        for (int i = traceFrom(), end = traceTo(); i < end; i++) {
            if (!Double.isFinite(data.low[i]) || !Double.isFinite(data.high[i])) continue;
            if (start >= 0 && data.middle(i) - data.middle(last) > gap(i)) {
                bandRun(start, last);
                start = -1;
            }
            if (start < 0) start = i;
            last = i;
        }
        if (start >= 0) bandRun(start, last);
    }

    private void bandRun(int start, int last) {
        band.moveTo(x(data.middle(start)), y(data.high[start]));
        for (int i = start + 1; i <= last; i++)
            if (Double.isFinite(data.high[i])) band.lineTo(x(data.middle(i)), y(data.high[i]));
        for (int i = last; i >= start; i--)
            if (Double.isFinite(data.low[i])) band.lineTo(x(data.middle(i)), y(data.low[i]));
        band.close();
    }

    /** Builds the line, and the area under it when {@code area} is given, for the part near the window. */
    private void trace(double[] of, Path path, Path area, float bottom) {
        path.reset();
        if (area != null) area.reset();
        boolean steps = series.blocks && detailed();
        long previous = Long.MIN_VALUE;
        float runStart = Float.NaN, lastX = Float.NaN;
        for (int i = traceFrom(), end = traceTo(); i < end; i++) {
            if (!Double.isFinite(of[i])) continue;
            long time = steps ? data.times[i] : data.middle(i);
            float x = x(time), y = y(of[i]);
            if (previous == Long.MIN_VALUE || time - previous > (steps ? 0 : gap(i))) {
                close(area, runStart, lastX, bottom);
                path.moveTo(x, y);
                if (area != null) area.moveTo(x, y);
                runStart = x;
            } else {
                path.lineTo(x, y);
                if (area != null) area.lineTo(x, y);
            }
            if (steps) {
                time = data.ends[i];
                x = x(time);
                path.lineTo(x, y);
                if (area != null) area.lineTo(x, y);
            }
            lastX = x;
            previous = time;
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
