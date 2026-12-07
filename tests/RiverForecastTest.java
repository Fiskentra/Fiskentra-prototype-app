package com.fiskentra.app.weather;

import com.fiskentra.app.model.RiverForecast;
import com.fiskentra.app.model.WeatherForecast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class RiverForecastTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);
    private static int checks;

    public static void main(String[] args) throws Exception {
        // The request covers a 5 x 5 grid around the place in one call.
        String url = OpenMeteoFlood.url(51.05, 13.74);
        check(url.split("latitude=")[1].split("&")[0].split(",").length == 25, "25 latitudes");
        check(url.contains("51.150") && url.contains("13.640") && url.contains("past_days=30&forecast_days=7"), "grid and days");

        // The cell carrying the most water wins over the nearest side stream.
        JSONArray cells = new JSONArray()
                .put(cell(51.025, 13.725, 0.2, 0.25))
                .put(cell(51.025, 13.775, 60, 70))
                .put(cell(51.075, 13.725, 0.5, 0.6))
                .put(new JSONObject().put("latitude", 55).put("longitude", 5).put("daily",
                        new JSONObject().put("time", new JSONArray().put("2026-12-04")).put("river_discharge", new JSONArray().put(JSONObject.NULL))));
        RiverForecast river = OpenMeteoFlood.parse(cells.toString(), 51.05, 13.74);
        check(river != null && river.longitude == 13.775 && river.distanceKm < 5, "largest river cell kept");
        check(river.days.size() == 37 && river.days.get(0).date.equals(TODAY.minusDays(30)), "days in order");
        check(OpenMeteoFlood.parse(new JSONArray().put(cell(51, 13, 0.2, 0.3)).toString(), 51, 13) == null,
                "a trickle is not a river");
        check(OpenMeteoFlood.parse(cell(51.025, 13.775, 60, 70).toString(), 51.05, 13.74) != null, "single-cell answer");
        check(OpenMeteoFlood.parse("oops", 1, 1) == null, "invalid body");

        // Change and rank against the last 30 days: discharge grew from 60 to 70 over the month.
        double change = river.change(TODAY, 3);
        check(Math.abs(change - (river.on(TODAY).discharge / river.on(TODAY.minusDays(3)).discharge - 1)) < 1e-12
                && change > 0, "3-day change");
        check(river.rank(TODAY, 30) == 1.0, "highest of the last 30 days");
        check(Double.isNaN(river.change(TODAY.minusDays(40), 3)) && Double.isNaN(river.rank(TODAY.minusDays(25), 30)),
                "too little history gives no figure");

        RiverForecast restored = RiverForecast.fromJson(new JSONObject(river.toJson().toString()));
        check(restored.days.size() == 37 && restored.on(TODAY).discharge == river.on(TODAY).discharge, "cache round trip");
        WeatherForecast forecast = new WeatherForecast(1, 51.05, 13.74, "UTC", null, Collections.emptyList());
        WeatherForecast cached = WeatherForecast.fromJson(new JSONObject(forecast.withRiver(river).toJson().toString()));
        check(cached.river != null && cached.river.days.size() == 37, "forecast cache keeps the river");
        check(WeatherForecast.fromJson(forecast.toJson()).river == null, "older caches have no river");
        System.out.println("RiverForecast: " + checks + " checks passed");
    }

    /** 30 past days, today and 6 more, rising linearly from {@code first} to {@code last}. */
    private static JSONObject cell(double latitude, double longitude, double first, double last) throws Exception {
        JSONArray times = new JSONArray(), values = new JSONArray();
        List<Double> series = new ArrayList<>();
        for (int i = 0; i < 37; i++) series.add(first + (last - first) * i / 36);
        for (int i = 0; i < 37; i++) {
            times.put(TODAY.minusDays(30).plusDays(i).toString());
            values.put(series.get(i));
        }
        return new JSONObject().put("latitude", latitude).put("longitude", longitude)
                .put("daily", new JSONObject().put("time", times).put("river_discharge", values));
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
