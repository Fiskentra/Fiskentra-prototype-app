package com.fiskentra.app.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Current conditions plus a seven-day forecast for one location. */
public final class WeatherForecast {
    public final long fetchedAt;
    public final double latitude;
    public final double longitude;
    public final String timezone;
    public final WeatherSnapshot current;
    public final List<ForecastDay> days;
    public final List<ForecastHour> hours;
    /** Nearby sea conditions, or null inland or when the marine request failed. */
    public final MarineForecast marine;
    /** Planet-wide Kp index, or null when NOAA could not be reached. */
    public final GeomagneticForecast geomagnetic;
    /** Largest nearby river's discharge, or null without one or when the request failed. */
    public final RiverForecast river;

    public WeatherForecast(long fetchedAt, double latitude, double longitude,
            String timezone, WeatherSnapshot current, List<ForecastDay> days) {
        this(fetchedAt, latitude, longitude, timezone, current, days, Collections.emptyList());
    }

    public WeatherForecast(long fetchedAt, double latitude, double longitude, String timezone,
            WeatherSnapshot current, List<ForecastDay> days, List<ForecastHour> hours) {
        this(fetchedAt, latitude, longitude, timezone, current, days, hours, null);
    }

    public WeatherForecast(long fetchedAt, double latitude, double longitude, String timezone,
            WeatherSnapshot current, List<ForecastDay> days, List<ForecastHour> hours, MarineForecast marine) {
        this(fetchedAt, latitude, longitude, timezone, current, days, hours, marine, null);
    }

    public WeatherForecast(long fetchedAt, double latitude, double longitude, String timezone, WeatherSnapshot current,
            List<ForecastDay> days, List<ForecastHour> hours, MarineForecast marine, GeomagneticForecast geomagnetic) {
        this(fetchedAt, latitude, longitude, timezone, current, days, hours, marine, geomagnetic, null);
    }

    public WeatherForecast(long fetchedAt, double latitude, double longitude, String timezone, WeatherSnapshot current,
            List<ForecastDay> days, List<ForecastHour> hours, MarineForecast marine, GeomagneticForecast geomagnetic,
            RiverForecast river) {
        this.river = river;
        this.geomagnetic = geomagnetic;
        this.marine = marine;
        this.fetchedAt = fetchedAt;
        this.latitude = latitude;
        this.longitude = longitude;
        this.timezone = timezone == null ? "" : timezone;
        this.current = current;
        this.days = Collections.unmodifiableList(new ArrayList<>(days));
        this.hours = Collections.unmodifiableList(new ArrayList<>(hours));
    }

    public WeatherForecast withMarine(MarineForecast marine) {
        return new WeatherForecast(fetchedAt, latitude, longitude, timezone, current, days, hours, marine, geomagnetic, river);
    }

    public WeatherForecast withGeomagnetic(GeomagneticForecast geomagnetic) {
        return new WeatherForecast(fetchedAt, latitude, longitude, timezone, current, days, hours, marine, geomagnetic, river);
    }

    public WeatherForecast withRiver(RiverForecast river) {
        return new WeatherForecast(fetchedAt, latitude, longitude, timezone, current, days, hours, marine, geomagnetic, river);
    }

    /** Slots still in progress or starting within the next 24 hours. */
    public List<ForecastHour> upcomingHours(long nowMillis) {
        final long hourMillis = 3_600_000L;
        List<ForecastHour> upcoming = new ArrayList<>();
        for (ForecastHour hour : hours) {
            if (hour.timeMillis > nowMillis - hourMillis && hour.timeMillis < nowMillis + 24 * hourMillis) {
                upcoming.add(hour);
                if (upcoming.size() == 24) break;
            }
        }
        return upcoming;
    }

    public JSONObject toJson() throws Exception {
        JSONObject value = new JSONObject();
        value.put("fetched_at", fetchedAt);
        value.put("latitude", latitude);
        value.put("longitude", longitude);
        value.put("timezone", timezone);
        if (current != null) value.put("current", current.toJson());
        JSONArray daily = new JSONArray();
        for (ForecastDay day : days) daily.put(day.toJson());
        value.put("days", daily);
        JSONArray hourly = new JSONArray();
        for (ForecastHour hour : hours) hourly.put(hour.toJson());
        value.put("hours", hourly);
        if (marine != null) value.put("marine", marine.toJson());
        if (geomagnetic != null) value.put("geomagnetic", geomagnetic.toJson());
        if (river != null) value.put("river", river.toJson());
        return value;
    }

    public static WeatherForecast fromJson(JSONObject value) {
        if (value == null) return null;
        try {
            ArrayList<ForecastDay> days = new ArrayList<>();
            JSONArray daily = value.optJSONArray("days");
            if (daily != null) {
                for (int i = 0; i < daily.length(); i++) {
                    ForecastDay day = ForecastDay.fromJson(daily.optJSONObject(i));
                    if (day != null) days.add(day);
                }
            }
            ArrayList<ForecastHour> hours = new ArrayList<>();
            JSONArray hourly = value.optJSONArray("hours");
            if (hourly != null) {
                for (int i = 0; i < hourly.length(); i++) {
                    ForecastHour hour = ForecastHour.fromJson(hourly.optJSONObject(i));
                    if (hour != null) hours.add(hour);
                }
            }
            return new WeatherForecast(
                    value.getLong("fetched_at"),
                    value.getDouble("latitude"),
                    value.getDouble("longitude"),
                    value.optString("timezone", ""),
                    WeatherSnapshot.fromJson(value.optJSONObject("current")),
                    days, hours, MarineForecast.fromJson(value.optJSONObject("marine")),
                    GeomagneticForecast.fromJson(value.optJSONObject("geomagnetic")),
                    RiverForecast.fromJson(value.optJSONObject("river")));
        } catch (Exception ignored) {
            return null;
        }
    }
}
