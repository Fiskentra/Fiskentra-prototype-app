package com.fiskentra.app.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Daily river discharge from the GloFAS model (Open-Meteo Flood API) for the largest river cell
 * near the forecast location: the past weeks plus a short forecast. The 5 km grid only resolves
 * sizeable rivers, so it says nothing about lakes or small streams.
 */
public final class RiverForecast {
    public final double latitude, longitude;
    /** Distance from the forecast location to the chosen river cell. */
    public final double distanceKm;
    /** Days in date order. */
    public final List<Day> days;

    public static final class Day {
        public final LocalDate date;
        /** Cubic metres per second. */
        public final double discharge;

        public Day(LocalDate date, double discharge) {
            this.date = date;
            this.discharge = discharge;
        }
    }

    public RiverForecast(double latitude, double longitude, double distanceKm, List<Day> days) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.distanceKm = distanceKm;
        List<Day> kept = new ArrayList<>();
        for (Day day : days) {
            if (day != null && day.date != null && Double.isFinite(day.discharge) && day.discharge >= 0) kept.add(day);
        }
        kept.sort((left, right) -> left.date.compareTo(right.date));
        this.days = Collections.unmodifiableList(kept);
    }

    public Day on(LocalDate date) {
        for (Day day : days) if (day.date.equals(date)) return day;
        return null;
    }

    /** Relative change from {@code daysBack} days before {@code date} to {@code date}, or NaN. */
    public double change(LocalDate date, int daysBack) {
        Day now = on(date), before = on(date.minusDays(daysBack));
        if (now == null || before == null || before.discharge <= 0) return Double.NaN;
        return now.discharge / before.discharge - 1;
    }

    /**
     * Share of the days in the {@code window} days before {@code date} that had less water than
     * on {@code date}, 0 to 1, or NaN with fewer than 10 of those days.
     */
    public double rank(LocalDate date, int window) {
        Day now = on(date);
        if (now == null) return Double.NaN;
        int below = 0, count = 0;
        for (Day day : days) {
            if (!day.date.isBefore(date) || day.date.isBefore(date.minusDays(window))) continue;
            count++;
            if (day.discharge < now.discharge) below++;
        }
        return count < 10 ? Double.NaN : below / (double) count;
    }

    public JSONObject toJson() throws Exception {
        JSONArray list = new JSONArray();
        for (Day day : days) list.put(new JSONObject().put("date", day.date.toString()).put("discharge", day.discharge));
        return new JSONObject().put("latitude", latitude).put("longitude", longitude)
                .put("distance_km", distanceKm).put("days", list);
    }

    public static RiverForecast fromJson(JSONObject value) {
        JSONArray list = value == null ? null : value.optJSONArray("days");
        if (list == null) return null;
        List<Day> days = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;
            try {
                days.add(new Day(LocalDate.parse(item.optString("date", "")), item.optDouble("discharge", Double.NaN)));
            } catch (DateTimeParseException invalid) {
                // Skip a day that cannot be read.
            }
        }
        RiverForecast river = new RiverForecast(value.optDouble("latitude", Double.NaN),
                value.optDouble("longitude", Double.NaN), value.optDouble("distance_km", Double.NaN), days);
        return river.days.isEmpty() ? null : river;
    }
}
