package com.fiskentra.app.weather;

/**
 * The time window of a zoomable chart, and the axis maths that follows it: pinching changes how many
 * hours are shown, dragging moves the window, and the value axis always fits what is on screen.
 * Plain Java so the rules can be tested without a device.
 */
public final class ChartViewport {
    public static final long HOUR = 3_600_000L;
    /** Closest zoom for an hourly series: six hours across the chart. */
    public static final long MIN_SPAN = 6 * HOUR;

    private long dataStart;
    private final long dataEnd;
    private final long closest;
    private long viewStart, viewEnd;

    public ChartViewport(long dataStart, long dataEnd, long viewStart, long viewEnd) {
        this(dataStart, dataEnd, viewStart, viewEnd, MIN_SPAN);
    }

    /** {@code closest} is the shortest window to zoom in to, longer for daily or 3-hour data. */
    public ChartViewport(long dataStart, long dataEnd, long viewStart, long viewEnd, long closest) {
        this.closest = closest;
        if (dataEnd <= dataStart) dataEnd = dataStart + closest;
        this.dataStart = dataStart;
        this.dataEnd = dataEnd;
        this.viewStart = viewStart;
        this.viewEnd = viewEnd;
        set(viewStart, viewEnd);
    }

    public long start() { return viewStart; }
    public long end() { return viewEnd; }
    public long span() { return viewEnd - viewStart; }

    /** Whether the window already begins with the first value there is. */
    public boolean atStart() { return viewStart <= dataStart; }

    /** Earlier values have arrived; the window stays where it is. */
    public void extend(long start) { dataStart = Math.min(dataStart, start); }

    /** Smallest window the data allows: the closest zoom, or all the data when there is less. */
    public long minSpan() { return Math.min(closest, dataEnd - dataStart); }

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

    /** Time across a fraction of the chart width. In double: a float product rounds to an int, 25 days at most. */
    public long distance(double fraction) { return Math.round(fraction * span()); }

    /** Moves the window by {@code millis}; positive moves later in time. */
    public void pan(long millis) {
        set(viewStart + millis, viewEnd + millis);
    }

    /** Distance between time labels so that about {@code maxLabels} fit across the chart. */
    public static long timeStep(long span, int maxLabels) {
        long[] steps = {HOUR, 2 * HOUR, 3 * HOUR, 6 * HOUR, 12 * HOUR, 24 * HOUR, 48 * HOUR,
                72 * HOUR, 168 * HOUR};
        for (long step : steps) if (span / step <= Math.max(1, maxLabels)) return step;
        return steps[steps.length - 1];
    }

    /** Whether the window is too long for labels every week, so that they go by {@link #monthStep}. */
    public static boolean byMonths(long span, int maxLabels) {
        return span / (168 * HOUR) > Math.max(1, maxLabels);
    }

    /** Calendar months between labels: 1, 3 or 6, or whole years. */
    public static int monthStep(long span, int maxLabels) {
        int[] steps = {1, 3, 6, 12, 24, 60, 120, 240};
        double months = span / (730.5 * HOUR);
        for (int step : steps) if (months / step <= Math.max(1, maxLabels)) return step;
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
        return valueAxis(times, values, null, from, to, minRange, lines, Double.NaN, Double.NaN);
    }

    /** Lowest and highest value on screen, counting the points just outside that shape the line at the edges. */
    private static double[] visibleRange(long[] times, double[] values, long from, long to) {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < times.length && i < values.length; i++) {
            boolean inside = times[i] >= from && times[i] <= to;
            boolean edge = (i + 1 < times.length && times[i] < from && times[i + 1] >= from)
                    || (i > 0 && times[i] > to && times[i - 1] <= to);
            if (!(inside || edge) || !Double.isFinite(values[i])) continue;
            min = Math.min(min, values[i]);
            max = Math.max(max, values[i]);
        }
        return Double.isFinite(min) ? new double[]{min, max} : null;
    }

    private static double[] fit(double min, double max, double minRange, int lines, double floor, double ceiling) {
        double range = Math.max(max - min, Math.max(minRange, 1e-9));
        double from = (min + max) / 2 - range / 2, to = from + range;
        if (from < floor) { to += floor - from; from = floor; }
        if (to > ceiling) { from = Double.isFinite(floor) ? Math.max(floor, from - (to - ceiling)) : from - (to - ceiling); to = ceiling; }
        double step = niceStep(range, lines);
        double low = Math.floor(from / step + 1e-9) * step;
        double high = Math.ceil(to / step - 1e-9) * step;
        if (high - low < step) high = low + step;
        if (high > ceiling) high = ceiling;
        return new double[]{low, high, step};
    }

    /**
     * The same axis over two lines, moved so it never shows values below {@code floor} or above
     * {@code ceiling} that cannot exist (negative wind, more than 100%); NaN means no limit.
     */
    public static double[] valueAxis(long[] times, double[] values, double[] extra, long from, long to, double minRange,
                                     int lines, double floor, double ceiling) {
        return valueAxis(times, new double[][]{values, extra}, from, to, minRange, lines, floor, ceiling);
    }

    /** The same over any number of columns; null columns are skipped. */
    public static double[] valueAxis(long[] times, double[][] columns, long from, long to, double minRange,
                                     int lines, double floor, double ceiling) {
        double[] ends = {Double.NaN, Double.NaN};
        for (double[] series : columns) {
            if (series == null) continue;
            double[] range = visibleRange(times, series, from, to);
            if (range == null) continue;
            ends[0] = Double.isFinite(ends[0]) ? Math.min(ends[0], range[0]) : range[0];
            ends[1] = Double.isFinite(ends[1]) ? Math.max(ends[1], range[1]) : range[1];
        }
        if (!Double.isFinite(ends[0])) return null;
        return fit(ends[0], ends[1], minRange, lines, floor, ceiling);
    }

    /** Index of the block (starting at each time, {@code length} long) that holds {@code time}, or -1. */
    public static int block(long[] times, long length, long time) {
        for (int i = times.length - 1; i >= 0; i--) {
            if (times[i] <= time) return time < times[i] + length ? i : -1;
        }
        return -1;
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
