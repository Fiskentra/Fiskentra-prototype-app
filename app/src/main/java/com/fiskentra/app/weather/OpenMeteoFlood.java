package com.fiskentra.app.weather;

import com.fiskentra.app.model.RiverForecast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Open-Meteo Flood API (GloFAS river discharge). The nearest 5 km cell is often a side stream
 * rather than the river itself, so a 5 × 5 grid of points around the location is requested in one
 * call and the cell carrying the most water is kept.
 */
public final class OpenMeteoFlood {
    static final double STEP_DEGREES = 0.05;
    /** A "river" smaller than this mean discharge is a ditch at this resolution; it is not shown. */
    static final double MIN_MEAN_DISCHARGE = 1;

    private OpenMeteoFlood() { }

    public static String url(double latitude, double longitude) {
        StringBuilder lats = new StringBuilder(), lons = new StringBuilder();
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (lats.length() > 0) { lats.append(','); lons.append(','); }
                lats.append(String.format(Locale.US, "%.3f", latitude + dy * STEP_DEGREES));
                lons.append(String.format(Locale.US, "%.3f", longitude + dx * STEP_DEGREES));
            }
        }
        return "https://flood-api.open-meteo.com/v1/flood?latitude=" + lats + "&longitude=" + lons
                + "&daily=river_discharge&past_days=30&forecast_days=7";
    }

    /** The cell with the highest mean discharge, or null when there is no sizeable river nearby. */
    public static RiverForecast parse(String body, double latitude, double longitude) {
        List<JSONObject> cells = new ArrayList<>();
        try {
            String trimmed = body.trim();
            if (trimmed.startsWith("[")) {
                JSONArray list = new JSONArray(trimmed);
                for (int i = 0; i < list.length(); i++) if (list.optJSONObject(i) != null) cells.add(list.optJSONObject(i));
            } else {
                cells.add(new JSONObject(trimmed));
            }
        } catch (Exception invalid) {
            return null;
        }
        RiverForecast best = null;
        double bestMean = MIN_MEAN_DISCHARGE;
        for (JSONObject cell : cells) {
            RiverForecast river = cell(cell, latitude, longitude);
            if (river == null) continue;
            double sum = 0;
            for (RiverForecast.Day day : river.days) sum += day.discharge;
            double mean = sum / river.days.size();
            if (mean >= bestMean) {
                best = river;
                bestMean = mean;
            }
        }
        return best;
    }

    private static RiverForecast cell(JSONObject cell, double latitude, double longitude) {
        double cellLatitude = cell.optDouble("latitude", Double.NaN), cellLongitude = cell.optDouble("longitude", Double.NaN);
        JSONObject daily = cell.optJSONObject("daily");
        JSONArray times = daily == null ? null : daily.optJSONArray("time");
        JSONArray values = daily == null ? null : daily.optJSONArray("river_discharge");
        if (!Double.isFinite(cellLatitude) || !Double.isFinite(cellLongitude) || times == null || values == null) return null;
        List<RiverForecast.Day> days = new ArrayList<>();
        for (int i = 0; i < times.length(); i++) {
            if (values.isNull(i)) continue;
            try {
                days.add(new RiverForecast.Day(LocalDate.parse(times.optString(i, "")), values.optDouble(i, Double.NaN)));
            } catch (DateTimeParseException invalid) {
                // Skip a day that cannot be read.
            }
        }
        RiverForecast river = new RiverForecast(cellLatitude, cellLongitude,
                WaterTemperature.distanceKm(latitude, longitude, cellLatitude, cellLongitude), days);
        return river.days.isEmpty() ? null : river;
    }
}
