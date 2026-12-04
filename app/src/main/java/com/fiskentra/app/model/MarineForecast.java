package com.fiskentra.app.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Modelled sea conditions from the nearest sea grid cell: sea surface temperature, sea level
 * (tides plus surge) and wave height. Coarse model output, not for navigation.
 */
public final class MarineForecast {
    private static final long HOUR = 3_600_000L;
    /** Turning points closer than this to the previous one are treated as noise. */
    static final double MIN_TIDE_RANGE_M = 0.05;

    /** Centre of the sea grid cell the values come from. */
    public final double latitude, longitude;
    /** Distance from the forecast location to that cell. */
    public final double distanceKm;
    public final List<Hour> hours;

    public static final class Hour {
        public final long timeMillis;
        /** NaN when unknown. */
        public final double seaSurfaceC, seaLevelM, waveHeightM;

        public Hour(long timeMillis, double seaSurfaceC, double seaLevelM, double waveHeightM) {
            this.timeMillis = timeMillis;
            this.seaSurfaceC = seaSurfaceC;
            this.seaLevelM = seaLevelM;
            this.waveHeightM = Double.isFinite(waveHeightM) && waveHeightM >= 0 ? waveHeightM : Double.NaN;
        }

        boolean hasValues() {
            return Double.isFinite(seaSurfaceC) || Double.isFinite(seaLevelM) || Double.isFinite(waveHeightM);
        }
    }

    /** A local high or low of the sea level. */
    public static final class TurningPoint {
        public final long timeMillis;
        public final double seaLevelM;
        public final boolean high;

        TurningPoint(long timeMillis, double seaLevelM, boolean high) {
            this.timeMillis = timeMillis;
            this.seaLevelM = seaLevelM;
            this.high = high;
        }
    }

    public MarineForecast(double latitude, double longitude, double distanceKm, List<Hour> hours) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.distanceKm = distanceKm;
        List<Hour> kept = new ArrayList<>();
        for (Hour hour : hours) if (hour != null && hour.timeMillis > 0 && hour.hasValues()) kept.add(hour);
        this.hours = Collections.unmodifiableList(kept);
    }

    /** The hour whose slot contains {@code millis}, or null. */
    public Hour at(long millis) {
        for (Hour hour : hours) if (hour.timeMillis <= millis && millis < hour.timeMillis + HOUR) return hour;
        return null;
    }

    public boolean hasSeaLevel() {
        for (Hour hour : hours) if (Double.isFinite(hour.seaLevelM)) return true;
        return false;
    }

    /**
     * Alternating highs and lows of the hourly sea level in [fromMillis, toMillis). A turning point
     * must differ from the previous one by at least 5 cm; flat or noisy stretches give none.
     */
    public List<TurningPoint> turningPoints(long fromMillis, long toMillis) {
        List<Hour> series = new ArrayList<>();
        for (Hour hour : hours) if (Double.isFinite(hour.seaLevelM)) series.add(hour);
        List<TurningPoint> points = new ArrayList<>();
        for (int i = 1; i + 1 < series.size(); i++) {
            Hour previous = series.get(i - 1), current = series.get(i), next = series.get(i + 1);
            if (current.timeMillis - previous.timeMillis != HOUR || next.timeMillis - current.timeMillis != HOUR) continue;
            boolean high = current.seaLevelM > previous.seaLevelM && current.seaLevelM >= next.seaLevelM;
            boolean low = current.seaLevelM < previous.seaLevelM && current.seaLevelM <= next.seaLevelM;
            if (!high && !low) continue;
            TurningPoint point = new TurningPoint(current.timeMillis, current.seaLevelM, high);
            TurningPoint last = points.isEmpty() ? null : points.get(points.size() - 1);
            if (last != null && last.high == high) {
                // Two highs (or lows) in a row: keep the more extreme one.
                if (high ? point.seaLevelM > last.seaLevelM : point.seaLevelM < last.seaLevelM) points.set(points.size() - 1, point);
                continue;
            }
            if (last != null && Math.abs(point.seaLevelM - last.seaLevelM) < MIN_TIDE_RANGE_M) continue;
            points.add(point);
        }
        List<TurningPoint> inRange = new ArrayList<>();
        for (TurningPoint point : points) if (point.timeMillis >= fromMillis && point.timeMillis < toMillis) inRange.add(point);
        return inRange;
    }

    public JSONObject toJson() throws Exception {
        JSONObject value = new JSONObject();
        value.put("latitude", latitude);
        value.put("longitude", longitude);
        value.put("distance_km", distanceKm);
        JSONArray list = new JSONArray();
        for (Hour hour : hours) {
            JSONObject item = new JSONObject().put("time_ms", hour.timeMillis);
            if (Double.isFinite(hour.seaSurfaceC)) item.put("sea_surface_c", hour.seaSurfaceC);
            if (Double.isFinite(hour.seaLevelM)) item.put("sea_level_m", hour.seaLevelM);
            if (Double.isFinite(hour.waveHeightM)) item.put("wave_height_m", hour.waveHeightM);
            list.put(item);
        }
        value.put("hours", list);
        return value;
    }

    public static MarineForecast fromJson(JSONObject value) {
        if (value == null) return null;
        JSONArray list = value.optJSONArray("hours");
        if (list == null) return null;
        List<Hour> hours = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;
            hours.add(new Hour(item.optLong("time_ms", 0), item.optDouble("sea_surface_c", Double.NaN),
                    item.optDouble("sea_level_m", Double.NaN), item.optDouble("wave_height_m", Double.NaN)));
        }
        MarineForecast marine = new MarineForecast(value.optDouble("latitude", Double.NaN),
                value.optDouble("longitude", Double.NaN), value.optDouble("distance_km", Double.NaN), hours);
        return marine.hours.isEmpty() ? null : marine;
    }
}
