package com.fiskentra.app.weather;

import java.time.ZoneId;

/** One chart in several levels of detail, so that a window of years is as quick to draw as a window of days. */
public final class ChartLevels {
    /** More hourly points than this cannot be told apart on a phone; the days are shown instead. */
    static final int MOST_POINTS = 750;
    /** The same for averages, which jump more from one to the next; fewer still when two lines cross. */
    static final int MOST_AVERAGES = 370, MOST_WITH_TWO_LINES = 130;

    public enum Level { RAW, DAY, WEEK, MONTH, YEAR }

    /** Every value as it came: hourly, 3-hour or daily. */
    public final ChartData raw;
    private final ChartData day, week, month, year;
    private final int most;
    private final boolean dailyOnly;

    /**
     * @param raw the detailed points, newest years included
     * @param older days before {@code raw} starts, or null
     * @param dailyRaw whether {@code raw} already has one point per day
     */
    public ChartLevels(ChartData raw, ChartData older, boolean dailyRaw, ZoneId zone, boolean extraHighest) {
        this.raw = raw;
        dailyOnly = dailyRaw;
        most = raw.extra == null ? MOST_AVERAGES : MOST_WITH_TWO_LINES;
        day = dailyRaw ? raw : ChartData.join(older, raw.by(ChartData.Period.DAY, zone, extraHighest));
        week = day.by(ChartData.Period.WEEK, zone, extraHighest);
        month = day.by(ChartData.Period.MONTH, zone, extraHighest);
        year = day.by(ChartData.Period.YEAR, zone, extraHighest);
    }

    public long start() {
        return Math.min(first(raw), first(day));
    }

    public long end() {
        return raw.size() == 0 ? Long.MIN_VALUE : raw.ends[raw.size() - 1];
    }

    private static long first(ChartData data) { return data.size() == 0 ? Long.MAX_VALUE : data.times[0]; }

    /** The finest level that covers the window with a number of points a screen can show. */
    public Level level(long from, long to) {
        if (dailyOnly || first(day) >= first(raw) - 24 * ChartViewport.HOUR || from >= first(raw)) {
            if (raw.to(to) - raw.from(from) <= (dailyOnly ? most : MOST_POINTS)) return Level.RAW;
        }
        if (!dailyOnly && day.to(to) - day.from(from) <= most) return Level.DAY;
        if (week.to(to) - week.from(from) <= most) return Level.WEEK;
        // Years of the plain charts keep their summers and winters as long as those can be told apart.
        return month.to(to) - month.from(from) <= most || year.size() < 3 ? Level.MONTH : Level.YEAR;
    }

    public ChartData at(Level level) {
        return level == Level.RAW ? raw : level == Level.DAY ? day : level == Level.WEEK ? week : level == Level.MONTH ? month : year;
    }
}
