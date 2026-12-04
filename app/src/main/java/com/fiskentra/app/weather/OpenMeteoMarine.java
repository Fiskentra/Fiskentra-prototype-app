package com.fiskentra.app.weather;

import com.fiskentra.app.model.MarineForecast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Request and parsing for the Open-Meteo Marine API. */
public final class OpenMeteoMarine {
    /** A sea cell farther than this from the forecast location is not "the sea here". */
    public static final double MAX_DISTANCE_KM = 10;

    private OpenMeteoMarine() { }

    /** cell_selection=sea picks the nearest sea cell; {@link #parse} rejects one that is too far away. */
    public static String url(double latitude, double longitude) {
        return String.format(java.util.Locale.US, "https://marine-api.open-meteo.com/v1/marine"
                + "?latitude=%.6f&longitude=%.6f"
                + "&hourly=sea_surface_temperature,sea_level_height_msl,wave_height"
                + "&cell_selection=sea&timeformat=unixtime&timezone=auto&forecast_hours=168&past_hours=24",
                latitude, longitude);
    }

    /** Null when the sea cell is too far away or holds no values (an inland location). */
    public static MarineForecast parse(JSONObject root, double latitude, double longitude) {
        if (root == null) return null;
        double cellLatitude = root.optDouble("latitude", Double.NaN), cellLongitude = root.optDouble("longitude", Double.NaN);
        if (!Double.isFinite(cellLatitude) || !Double.isFinite(cellLongitude)) return null;
        double distance = WaterTemperature.distanceKm(latitude, longitude, cellLatitude, cellLongitude);
        if (distance > MAX_DISTANCE_KM) return null;
        JSONObject hourly = root.optJSONObject("hourly");
        JSONArray times = hourly == null ? null : hourly.optJSONArray("time");
        if (times == null) return null;
        List<MarineForecast.Hour> hours = new ArrayList<>();
        for (int i = 0; i < times.length(); i++) {
            long seconds = times.optLong(i, 0L);
            if (seconds <= 0 || seconds > Long.MAX_VALUE / 1_000L) continue;
            hours.add(new MarineForecast.Hour(seconds * 1_000L, number(hourly, "sea_surface_temperature", i),
                    number(hourly, "sea_level_height_msl", i), number(hourly, "wave_height", i)));
        }
        MarineForecast marine = new MarineForecast(cellLatitude, cellLongitude, distance, hours);
        return marine.hours.isEmpty() ? null : marine;
    }

    private static double number(JSONObject section, String key, int index) {
        JSONArray values = section.optJSONArray(key);
        return values == null || values.isNull(index) ? Double.NaN : values.optDouble(index, Double.NaN);
    }
}
