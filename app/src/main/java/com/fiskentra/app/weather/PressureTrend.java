package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastHour;

import java.util.ArrayList;
import java.util.List;

/** Sea-level pressure samples for a time range and a plain-language 24 h tendency. */
public final class PressureTrend {
    private static final long HOUR = 3_600_000L;

    public enum Tendency {
        RISING_FAST("Rising fast"), RISING("Rising"), STEADY("Steady"), FALLING("Falling"), FALLING_FAST("Falling fast");

        public final String label;

        Tendency(String label) { this.label = label; }
    }

    private PressureTrend() { }

    /** Hours with a pressure value whose start lies in [startMillis, endMillis], in time order. */
    public static List<ForecastHour> samples(List<ForecastHour> hours, long startMillis, long endMillis) {
        List<ForecastHour> result = new ArrayList<>();
        if (hours == null) return result;
        for (ForecastHour hour : hours) {
            if (hour == null || !Double.isFinite(hour.pressureHpa)) continue;
            if (hour.timeMillis < startMillis || hour.timeMillis > endMillis) continue;
            if (!result.isEmpty() && hour.timeMillis <= result.get(result.size() - 1).timeMillis) continue;
            result.add(hour);
        }
        return result;
    }

    /** The forecast hour in progress at nowMillis, or null when it has no pressure value. */
    public static ForecastHour current(List<ForecastHour> hours, long nowMillis) {
        if (hours == null) return null;
        for (ForecastHour hour : hours) {
            if (hour != null && hour.timeMillis <= nowMillis && nowMillis < hour.timeMillis + HOUR
                    && Double.isFinite(hour.pressureHpa)) return hour;
        }
        return null;
    }

    /** Change from the current hour to 24 h later, or NaN when either sample is missing. */
    public static double change24h(List<ForecastHour> hours, long nowMillis) {
        ForecastHour now = current(hours, nowMillis);
        if (now == null) return Double.NaN;
        for (ForecastHour hour : hours) {
            if (hour != null && hour.timeMillis == now.timeMillis + 24 * HOUR && Double.isFinite(hour.pressureHpa)) {
                return hour.pressureHpa - now.pressureHpa;
            }
        }
        return Double.NaN;
    }

    /** Within ±2 hPa is steady; 6 hPa or more in 24 h is fast. Null for NaN. */
    public static Tendency tendency(double change24hHpa) {
        if (!Double.isFinite(change24hHpa)) return null;
        if (change24hHpa >= 6) return Tendency.RISING_FAST;
        if (change24hHpa > 2) return Tendency.RISING;
        if (change24hHpa <= -6) return Tendency.FALLING_FAST;
        if (change24hHpa < -2) return Tendency.FALLING;
        return Tendency.STEADY;
    }
}
