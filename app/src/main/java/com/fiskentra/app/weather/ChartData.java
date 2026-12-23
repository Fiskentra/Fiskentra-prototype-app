package com.fiskentra.app.weather;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.function.DoubleUnaryOperator;

/**
 * Points of one chart in time order. A point is a moment ({@code ends[i] == times[i]}) or a stretch of
 * time: a 3-hour block, a day, a week or a month, which then also has its lowest and highest value.
 */
public final class ChartData {
    public enum Period { DAY, WEEK, MONTH, YEAR }

    private static final long MOST_OF_YEAR = 350L * 24 * ChartViewport.HOUR;

    public final long[] times, ends;
    public final double[] values;
    /** Lowest and highest value inside each stretch; null when the points are single values. */
    public final double[] low, high;
    /** A second line (gusts, cloud) and amounts drawn as bars (rain); null without them. */
    public final double[] extra, bars;

    public ChartData(long[] times, long[] ends, double[] values, double[] low, double[] high, double[] extra, double[] bars) {
        this.times = times;
        this.ends = ends == null ? times : ends;
        this.values = values;
        this.low = low;
        this.high = high;
        this.extra = extra;
        this.bars = bars;
    }

    public static ChartData points(long[] times, double[] values, double[] extra, double[] bars) {
        return new ChartData(times, null, values, null, null, extra, bars);
    }

    public int size() { return times.length; }

    /** Whether point {@code i} has anything to show. */
    public boolean has(int i) {
        return Double.isFinite(values[i]) || (extra != null && Double.isFinite(extra[i])) || (bars != null && Double.isFinite(bars[i]));
    }

    /** Middle of the stretch, where the line passes; the moment itself for single values. */
    public long middle(int i) { return times[i] + (ends[i] - times[i]) / 2; }

    /** Index of the first point that ends at or after {@code time}. */
    public int from(long time) {
        int low = 0, high = ends.length;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (ends[middle] < time) low = middle + 1; else high = middle;
        }
        return low;
    }

    /** Index after the last point that starts at or before {@code time}. */
    public int to(long time) {
        int low = 0, high = times.length;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (times[middle] <= time) low = middle + 1; else high = middle;
        }
        return low;
    }

    /** The point holding {@code time}, or the nearest one with a value for single moments; -1 without one. */
    public int at(long time) {
        int best = -1;
        long distance = Long.MAX_VALUE;
        int middle = to(time) - 1;
        for (int i = middle; i >= 0; i--) {
            if (!has(i)) continue;
            if (ends[i] > times[i]) return time < ends[i] ? i : -1;
            best = i;
            distance = time - times[i];
            break;
        }
        for (int i = middle + 1; i < times.length; i++) {
            if (!has(i)) continue;
            if (ends[i] == times[i] && times[i] - time < distance) best = i;
            break;
        }
        return best;
    }

    /** The same without points at the start that have nothing to show. */
    public ChartData trimmed() {
        int skip = 0, n = size();
        while (skip < n && !has(skip)) skip++;
        if (skip == 0) return this;
        return new ChartData(Arrays.copyOfRange(times, skip, n), Arrays.copyOfRange(ends, skip, n), Arrays.copyOfRange(values, skip, n),
                low == null ? null : Arrays.copyOfRange(low, skip, n), high == null ? null : Arrays.copyOfRange(high, skip, n),
                extra == null ? null : Arrays.copyOfRange(extra, skip, n), bars == null ? null : Arrays.copyOfRange(bars, skip, n));
    }

    /** {@code older} followed by {@code newer}; where they overlap the newer points win. Either may be null. */
    public static ChartData join(ChartData older, ChartData newer) {
        if (older == null || older.size() == 0) return newer;
        if (newer == null || newer.size() == 0) return older;
        int keep = 0;
        while (keep < older.size() && older.times[keep] < newer.times[0] && older.ends[keep] <= newer.times[0]) keep++;
        if (keep == 0) return newer;
        boolean range = older.low != null || newer.low != null;
        return new ChartData(join(older.times, newer.times, keep), join(older.ends, newer.ends, keep),
                join(older.values, newer.values, keep, newer.size()),
                range ? join(older.low == null ? older.values : older.low, newer.low == null ? newer.values : newer.low, keep, newer.size()) : null,
                range ? join(older.high == null ? older.values : older.high, newer.high == null ? newer.values : newer.high, keep, newer.size()) : null,
                join(older.extra, newer.extra, keep, newer.size()), join(older.bars, newer.bars, keep, newer.size()));
    }

    private static long[] join(long[] a, long[] b, int keep) {
        long[] result = Arrays.copyOf(a, keep + b.length);
        System.arraycopy(b, 0, result, keep, b.length);
        return result;
    }

    private static double[] join(double[] a, double[] b, int keep, int size) {
        if (a == null && b == null) return null;
        double[] result = new double[keep + size];
        Arrays.fill(result, Double.NaN);
        if (a != null) System.arraycopy(a, 0, result, 0, keep);
        if (b != null) System.arraycopy(b, 0, result, keep, size);
        return result;
    }

    /**
     * Days, weeks (from Monday), months or nearly complete years: the average with the lowest and highest value, the bars added
     * up, and the second line as its highest value ({@code extraHighest}) or its average.
     */
    public ChartData by(Period period, ZoneId zone, boolean extraHighest) {
        int n = size(), count = 0;
        long[] starts = new long[n], stops = new long[n];
        double[] mean = new double[n], min = new double[n], max = new double[n];
        double[] second = extra == null ? null : new double[n], sums = bars == null ? null : new double[n];
        int i = 0;
        while (i < n) {
            LocalDate date = Instant.ofEpochMilli(times[i]).atZone(zone).toLocalDate(), next;
            if (period == Period.DAY) next = date.plusDays(1);
            else if (period == Period.WEEK) {
                date = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                next = date.plusWeeks(1);
            } else if (period == Period.MONTH) {
                date = date.withDayOfMonth(1);
                next = date.plusMonths(1);
            } else {
                date = date.withDayOfYear(1);
                next = date.plusYears(1);
            }
            long start = date.atStartOfDay(zone).toInstant().toEpochMilli(), stop = next.atStartOfDay(zone).toInstant().toEpochMilli();
            double sum = 0, lowest = Double.POSITIVE_INFINITY, highest = Double.NEGATIVE_INFINITY, extraSum = 0,
                    extraMost = Double.NEGATIVE_INFINITY, amount = 0;
            int values = 0, extras = 0, amounts = 0, first = i;
            for (; i < n && times[i] < stop; i++) {
                // A chart with amounts has a chance of rain as its value, known for a few days only: no averages of it.
                double value = bars == null ? this.values[i] : Double.NaN;
                if (Double.isFinite(value)) {
                    sum += value;
                    values++;
                    lowest = Math.min(lowest, low != null && Double.isFinite(low[i]) ? low[i] : value);
                    highest = Math.max(highest, high != null && Double.isFinite(high[i]) ? high[i] : value);
                }
                if (extra != null && Double.isFinite(extra[i])) {
                    extraSum += extra[i];
                    extraMost = Math.max(extraMost, extra[i]);
                    extras++;
                }
                if (bars != null && Double.isFinite(bars[i])) { amount += bars[i]; amounts++; }
            }
            if (values == 0 && extras == 0 && amounts == 0) continue;
            // A few winter days are not the average of a year.
            if (period == Period.YEAR && ends[i - 1] - times[first] < MOST_OF_YEAR) continue;
            starts[count] = start;
            stops[count] = stop;
            mean[count] = values == 0 ? Double.NaN : sum / values;
            min[count] = values == 0 ? Double.NaN : lowest;
            max[count] = values == 0 ? Double.NaN : highest;
            if (second != null) second[count] = extras == 0 ? Double.NaN : extraHighest ? extraMost : extraSum / extras;
            if (sums != null) sums[count] = amounts == 0 ? Double.NaN : amount;
            count++;
        }
        return new ChartData(Arrays.copyOf(starts, count), Arrays.copyOf(stops, count), Arrays.copyOf(mean, count),
                Arrays.copyOf(min, count), Arrays.copyOf(max, count), second == null ? null : Arrays.copyOf(second, count),
                sums == null ? null : Arrays.copyOf(sums, count));
    }

    /** A copy of {@code column} in another unit; null stays null. */
    public static double[] convert(double[] column, DoubleUnaryOperator unit) {
        if (column == null) return null;
        double[] result = new double[column.length];
        for (int i = 0; i < result.length; i++) result[i] = unit.applyAsDouble(column[i]);
        return result;
    }
}
