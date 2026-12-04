package com.fiskentra.app.weather;

import com.fiskentra.app.model.GeomagneticForecast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/** NOAA SWPC planetary Kp index: the last week observed plus a 3-day forecast, for the whole planet. */
public final class NoaaKp {
    public static final String URL = "https://services.swpc.noaa.gov/products/noaa-planetary-k-index-forecast.json";

    private NoaaKp() { }

    /**
     * Parses the feed. It is a list of objects with time_tag (UTC), kp and observed; an older
     * version was a list of rows with a header row first, which is read too. Null when nothing is usable.
     */
    public static GeomagneticForecast parse(String body) {
        JSONArray rows;
        try {
            rows = new JSONArray(body);
        } catch (Exception invalid) {
            return null;
        }
        List<GeomagneticForecast.Block> blocks = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject item = rows.optJSONObject(i);
            JSONArray row = rows.optJSONArray(i);
            String time, kind;
            double kp;
            if (item != null) {
                time = item.optString("time_tag", "");
                kp = item.optDouble("kp", Double.NaN);
                kind = item.optString("observed", "");
            } else if (row != null && row.length() >= 3) {
                time = row.optString(0, "");
                kp = row.optDouble(1, Double.NaN);
                kind = row.optString(2, "");
            } else {
                continue;
            }
            long start = utcMillis(time);
            if (start > 0) blocks.add(new GeomagneticForecast.Block(start, kp, kind));
        }
        GeomagneticForecast forecast = new GeomagneticForecast(blocks);
        return forecast.blocks.isEmpty() ? null : forecast;
    }

    private static long utcMillis(String time) {
        if (time == null || time.length() < 16) return 0;
        try {
            return LocalDateTime.parse(time.replace(' ', 'T').substring(0, 16)).toInstant(ZoneOffset.UTC).toEpochMilli();
        } catch (DateTimeParseException invalid) {
            return 0;
        }
    }
}
