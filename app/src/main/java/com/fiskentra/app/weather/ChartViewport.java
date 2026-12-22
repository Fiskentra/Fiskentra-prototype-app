package com.fiskentra.app.weather;

/**
 * The time window of a zoomable chart, and the axis maths that follows it: pinching changes how many
 * hours are shown, dragging moves the window, and the value axis always fits what is on screen.
 * Plain Java so the rules can be tested without a device.
 */
public final class ChartViewport {
    public static final long HOUR = 3_600_000L;
    /** Closest zoom: six hours across the chart. */
    public static final long MIN_SPAN = 6 * HOUR;

    public final long dataStart, dataEnd;
    private long viewStart, viewEnd;

    public ChartViewport(long dataStart, long dataEnd, long viewStart, long viewEnd) {
        if (dataEnd <= dataStart) dataEnd = dataStart + MIN_SPAN;
        this.dataStart = dataStart;
        this.dataEnd = dataEnd;
        this.viewStart = viewStart;
        this.viewEnd = viewEnd;
        set(viewStart, viewEnd);
    }

    public long start() { return viewStart; }
    public long end() { return viewEnd; }
    public long span() { return viewEnd - viewStart; }

    /** Smallest window the data allows: six hours, or all the data when there is less. */
    public long minSpan() { return Math.min(MIN_SPAN, dataEnd - dataStart); }

    /** Sets the window, keeping it inside the data and between the closest and widest zoom. */
    public void set(long start, long end) {
        long span = Math.max(minSpan(), Math.min(dataEnd - dataStart, end - start));
        long from = Math.max(dataStart, Math.min(dataEnd - span, start));
        viewStart = from;
        viewEnd = from + span;
    }

    /**
     * Zooms by {@code factor} (above 1 shows fewer hours, below 1 more) around the point at
     * {@code focus}, a fraction 0..1 of the chart width, which stays under the fingers.
     */
    public void zoom(double factor, double focus) {
        if (!(factor > 0) || !Double.isFinite(factor)) return;
        focus = Math.max(0, Math.min(1, focus));
        double anchor = viewStart + span() * focus;
        double span = span() / factor;
        span = Math.max(minSpan(), Math.min(dataEnd - dataStart, span));
        long start = Math.round(anchor - span * focus);
        set(start, start + Math.round(span));
    }

    /** Moves the window by {@code millis}; positive moves later in time. */
    public void pan(long millis) {
        set(viewStart + millis, viewEnd + millis);
    }

    /** Distance between time labels so that about {@code maxLabels} fit across the chart. */
    public static long timeStep(long span, int maxLabels) {
        long[] steps = {HOUR, 2 * HOUR, 3 * HOUR, 6 * HOUR, 12 * HOUR, 24 * HOUR, 48 * HOUR};
        for (long step : steps) if (span / step <= Math.max(1, maxLabels)) return step;
        return steps[steps.length - 1];
    }

    /** A round grid step (1, 2 or 5 times a power of ten) giving about {@code lines} lines over {@code range}. */
    public static double niceStep(double range, int lines) {
        if (!(range > 0) || !Double.isFinite(range)) return 1;
        double rough = range / Math.max(1, lines), magnitude = Math.pow(10, Math.floor(Math.log10(rough)));
        double ratio = rough / magnitude;
        double nice = ratio <= 1 ? 1 : ratio <= 2 ? 2 : ratio <= 5 ? 5 : 10;
        return nice * magnitude;
    }

    /**
     * Value axis {low, high, step} for the points between {@code from} and {@code to}, padded to whole
     * steps and never narrower than {@code minRange} so a flat stretch is not blown up into noise.
     * Null when no point in the window has a value.
     */
    public static double[] valueAxis(long[] times, double[] values, long from, long to, double minRange, int lines) {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < times.length && i < values.length; i++) {
            // The points just outside the window still shape the line at the edges.
            boolean inside = times[i] >= from && times[i] <= to;
            boolean edge = (i + 1 < times.length && times[i] < from && times[i + 1] >= from)
                    || (i > 0 && times[i] > to && times[i - 1] <= to);
            if (!(inside || edge) || !Double.isFinite(values[i])) continue;
            min = Math.min(min, values[i]);
            max = Math.max(max, values[i]);
        }
        if (!Double.isFinite(min)) return null;
        double range = Math.max(max - min, Math.max(minRange, 1e-9));
        double middle = (min + max) / 2;
        double step = niceStep(range, lines);
        double low = Math.floor((middle - range / 2) / step + 1e-9) * step;
        double high = Math.ceil((middle + range / 2) / step - 1e-9) * step;
        if (high - low < step) high = low + step;
        return new double[]{low, high, step};
    }

    /** Index of the point nearest to {@code time}, or -1 when none has a value. */
    public static int nearest(long[] times, double[] values, long time) {
        int best = -1;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < times.length && i < values.length; i++) {
            if (!Double.isFinite(values[i])) continue;
            long distance = Math.abs(times[i] - time);
            if (distance < bestDistance) { best = i; bestDistance = distance; }
        }
        return best;
    }
}
