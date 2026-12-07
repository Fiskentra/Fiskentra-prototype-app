package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastHour;

import java.util.ArrayList;
import java.util.List;

public final class PressureTrendTest {
    private static final long HOUR = 3_600_000L;
    private static final long START = 1_796_000_000_000L - 1_796_000_000_000L % HOUR;
    private static int checks;

    public static void main(String[] args) {
        List<ForecastHour> hours = new ArrayList<>();
        for (int i = 0; i < 48; i++) hours.add(hour(START + i * HOUR, 1020 - i * 0.25));
        hours.set(5, hour(START + 5 * HOUR, Double.NaN));

        List<ForecastHour> samples = PressureTrend.samples(hours, START + 2 * HOUR, START + 10 * HOUR);
        check(samples.size() == 8, "range is inclusive and skips missing pressure (" + samples.size() + ")");
        check(samples.get(0).timeMillis == START + 2 * HOUR, "samples start at the range start");
        List<ForecastHour> unsorted = new ArrayList<>(hours);
        unsorted.add(3, hour(START + HOUR, 1000));
        check(PressureTrend.samples(unsorted, START, START + 4 * HOUR).size() == 5, "out-of-order samples are dropped");
        check(PressureTrend.samples(null, 0, 1).isEmpty(), "no hours gives no samples");

        long now = START + 3 * HOUR + 20 * 60_000L;
        check(PressureTrend.current(hours, now).timeMillis == START + 3 * HOUR, "current hour is the one in progress");
        check(PressureTrend.current(hours, START + 5 * HOUR + 1) == null, "current hour without pressure is unknown");
        check(PressureTrend.change24h(hours, now) == -6, "24 h change from the current hour");
        check(Double.isNaN(PressureTrend.change24h(hours, START + 30 * HOUR)), "no sample 24 h ahead");

        check(PressureTrend.tendency(-6) == PressureTrend.Tendency.FALLING_FAST, "6 hPa fall is fast");
        check(PressureTrend.tendency(-3) == PressureTrend.Tendency.FALLING, "3 hPa fall");
        check(PressureTrend.tendency(1.9) == PressureTrend.Tendency.STEADY, "small change is steady");
        check(PressureTrend.tendency(-2) == PressureTrend.Tendency.STEADY, "2 hPa is still steady");
        check(PressureTrend.tendency(4) == PressureTrend.Tendency.RISING, "4 hPa rise");
        check(PressureTrend.tendency(7) == PressureTrend.Tendency.RISING_FAST, "7 hPa rise is fast");
        check(PressureTrend.tendency(Double.NaN) == null, "unknown change has no tendency");
        System.out.println("PressureTrend: " + checks + " checks passed");
    }

    private static ForecastHour hour(long time, double pressure) {
        return new ForecastHour(time, 5, 10, 3, 0, pressure);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
