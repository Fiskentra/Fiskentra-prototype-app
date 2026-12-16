package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastHour;

import java.util.List;

/**
 * Water temperature for the bite outlook: a reading the angler entered, or a rough estimate.
 * Open-Meteo has no lake or river temperature, so the estimate is the mean air temperature
 * over the previous 7 days, not below 0 °C. Water lags the air, so it is only a coarse guide.
 */
public final class WaterTemperature {
    public static final long WINDOW_MILLIS = 7 * 24 * 3_600_000L;
    /** A reading counts for this long after it was entered. */
    public static final long READING_VALID_MILLIS = 3 * 24 * 3_600_000L;
    /** And only this close to where it was entered. */
    public static final double READING_RADIUS_KM = 25;
    private static final int MIN_SAMPLES = 72;

    public final double celsius;
    public final boolean measured;
    /** "measured", "estimated" or "sea surface", for reasons shown to the angler. */
    public final String source;

    private WaterTemperature(double celsius, boolean measured, String source) {
        this.celsius = celsius;
        this.measured = measured;
        this.source = source;
    }

    public static WaterTemperature measured(double celsius) {
        return new WaterTemperature(celsius, true, "measured");
    }

    /** Whether this is only the rough estimate from air temperature. */
    boolean estimated() {
        return "estimated".equals(source);
    }

    /** Modelled sea surface temperature from the Open-Meteo Marine API. */
    public static WaterTemperature seaSurface(double celsius) {
        return new WaterTemperature(celsius, false, "sea surface");
    }

    /** Estimate for the instant atMillis, or null with fewer than 72 hourly air temperatures in the window. */
    public static WaterTemperature estimate(List<ForecastHour> hours, long atMillis) {
        if (hours == null) return null;
        double sum = 0;
        int count = 0;
        for (ForecastHour hour : hours) {
            if (hour == null || !Double.isFinite(hour.temperatureC)) continue;
            if (hour.timeMillis > atMillis || hour.timeMillis <= atMillis - WINDOW_MILLIS) continue;
            sum += hour.temperatureC;
            count++;
        }
        if (count < MIN_SAMPLES) return null;
        return new WaterTemperature(Math.max(0, sum / count), false, "estimated");
    }

    /** Estimates for every hour of a time-ordered list, null where too few samples precede it. */
    public static WaterTemperature[] estimates(List<ForecastHour> hours) {
        WaterTemperature[] result = new WaterTemperature[hours == null ? 0 : hours.size()];
        double sum = 0;
        int count = 0, first = 0;
        for (int i = 0; i < result.length; i++) {
            ForecastHour hour = hours.get(i);
            if (hour != null && Double.isFinite(hour.temperatureC)) {
                sum += hour.temperatureC;
                count++;
            }
            if (hour == null) continue;
            while (first <= i) {
                ForecastHour old = hours.get(first);
                if (old != null && old.timeMillis > hour.timeMillis - WINDOW_MILLIS) break;
                if (old != null && Double.isFinite(old.temperatureC)) {
                    sum -= old.temperatureC;
                    count--;
                }
                first++;
            }
            result[i] = count < MIN_SAMPLES ? null : new WaterTemperature(Math.max(0, sum / count), false, "estimated");
        }
        return result;
    }

    /**
     * Sea surface temperature for every hour of {@code hours} (aligned), null where the marine
     * forecast has none.
     */
    public static WaterTemperature[] seaSurface(List<ForecastHour> hours, com.fiskentra.app.model.MarineForecast marine) {
        WaterTemperature[] result = new WaterTemperature[hours == null ? 0 : hours.size()];
        if (marine == null) return result;
        for (int i = 0; i < result.length; i++) {
            ForecastHour hour = hours.get(i);
            com.fiskentra.app.model.MarineForecast.Hour sea = hour == null ? null : marine.at(hour.timeMillis);
            if (sea != null && Double.isFinite(sea.seaSurfaceC)) result[i] = seaSurface(sea.seaSurfaceC);
        }
        return result;
    }

    /** Whether a reading taken at (readingLat, readingLon, readingMillis) still applies here and now. */
    public static boolean readingApplies(long readingMillis, double readingLat, double readingLon,
            long nowMillis, double latitude, double longitude) {
        if (readingMillis <= 0 || readingMillis > nowMillis || nowMillis - readingMillis > READING_VALID_MILLIS) {
            return false;
        }
        return distanceKm(readingLat, readingLon, latitude, longitude) <= READING_RADIUS_KM;
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double rad = Math.PI / 180;
        double dLat = (lat2 - lat1) * rad, dLon = (lon2 - lon1) * rad;
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1 * rad) * Math.cos(lat2 * rad) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
