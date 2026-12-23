package com.fiskentra.app.weather;

import com.fiskentra.app.model.FishingDay;
import com.fiskentra.app.model.SavedPoint;
import com.fiskentra.app.model.WeatherSnapshot;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PastWeatherTest {
    private static int checks;
    private static final long NOW = at("2026-12-23T12:00:00Z"), MINUTE = 60_000L;
    private static final WeatherSnapshot SAVED = new WeatherSnapshot(NOW, 1, 1, 1, 0, 1000, 1, 1, 3, "", "");

    public static void main(String[] args) throws Exception {
        points();
        trips();
        requests();
        answers();
        schedule();
        System.out.println("PastWeather: " + checks + " checks passed");
    }

    private static void points() {
        List<SavedPoint> all = new ArrayList<>();
        String[] types = {"Waypoint", "Camp", "Hazard", "Sighting", "Tackle change", "Catch"};
        for (int i = 0; i < types.length; i++) all.add(point(i + 1, NOW - (i + 5) * MINUTE, types[i], null));
        check(gaps(all).size() == types.length, "every type of point gets weather");
        check(gaps(all).get(0).id == 1, "newest first");
        check(gaps(Collections.singletonList(point(1, NOW - 9 * MINUTE, "Camp", SAVED))).isEmpty(), "saved weather is kept");
        check(gaps(Collections.singletonList(point(1, NOW - MINUTE, "Camp", null))).isEmpty(), "its own request may still run");
        SavedPoint nowhere = new SavedPoint(1, Double.NaN, Double.NaN, NOW - 9 * MINUTE, "Camp", "", null);
        check(gaps(Collections.singletonList(nowhere)).isEmpty(), "no place, no weather");
        SavedPoint imported = new SavedPoint(1, 57, 24, NOW - 9 * MINUTE, "Waypoint", "", null, null, "", "", 0, 0, "e", 0,
                false, 1, "located", NOW, 5, "gpx", null);
        check(gaps(Collections.singletonList(imported)).isEmpty(), "imported points have no known time");
        check(PastWeather.justSaved(point(1, NOW, "Camp", null), NOW), "a new point gets the current weather");
        check(!PastWeather.justSaved(point(1, NOW, "Camp", SAVED), NOW), "but only when it has none");
        check(!PastWeather.justSaved(nowhere, NOW) && !PastWeather.justSaved(imported, NOW), "and a known place and time");
        check(!PastWeather.justSaved(new SavedPoint(1, Double.NaN, Double.NaN, NOW, "Camp", "", null), NOW), "new, but no place");
        check(!PastWeather.justSaved(point(1, NOW + MINUTE, "Camp", null), NOW), "a time ahead is not now");
        for (long age : new long[]{0, MINUTE, 2 * MINUTE - 1, 2 * MINUTE, 60 * MINUTE}) {
            SavedPoint aged = point(1, NOW - age, "Camp", null);
            check(PastWeather.justSaved(aged, NOW) == gaps(Collections.singletonList(aged)).isEmpty(),
                    "asked about either now or as a past hour, never both");
        }
    }

    private static void trips() {
        long start = at("2026-12-10T14:47:00Z"), end = at("2026-12-22T18:15:00Z");
        List<double[]> route = Arrays.asList(new double[]{57.1, 24.1, start + MINUTE, 0}, new double[]{57.9, 24.9, end - MINUTE, 0});
        List<PastWeather.Gap> both = PastWeather.gaps(Collections.emptyList(),
                Collections.singletonList(new FishingDay(7, start, end, null, null, route)), NOW);
        check(both.size() == 2 && !both.get(0).start && both.get(1).start, "start and end");
        check(both.get(0).latitude == 57.9 && both.get(1).latitude == 57.1, "each from the closest place in time");
        check(PastWeather.gaps(Collections.emptyList(), Collections.singletonList(
                new FishingDay(7, start, end, SAVED, SAVED, route)), NOW).isEmpty(), "saved trip weather is kept");
        FishingDay active = new FishingDay(7, start, 0, null, null, route);
        check(PastWeather.gaps(Collections.emptyList(), Collections.singletonList(active), NOW).isEmpty(), "a running trip is left alone");
        FishingDay bare = new FishingDay(7, start, end);
        check(PastWeather.gaps(Collections.emptyList(), Collections.singletonList(bare), NOW).isEmpty(), "place unknown");
        SavedPoint own = point(1, start + MINUTE, "Camp", SAVED).withTripId(7);
        check(PastWeather.gaps(Collections.singletonList(own), Collections.singletonList(bare), NOW).size() == 2,
                "a point of the trip gives the place");
        check(PastWeather.gaps(Collections.singletonList(point(1, start, "Camp", SAVED)), Collections.singletonList(bare), NOW)
                .isEmpty(), "a point outside the trip does not");
    }

    private static void requests() {
        PastWeather.Gap a = gap("2026-12-22T16:33:00Z"), b = gap("2026-12-22T16:34:00Z"), c = gap("2026-12-21T16:34:00Z");
        check(a.sameRequest(b) && !a.sameRequest(c), "one request for a date and place");
        String recent = PastWeather.url(a, NOW), old = PastWeather.url(gap("2026-06-01T10:00:00Z"), NOW);
        check(recent.startsWith("https://api.open-meteo.com/v1/forecast?") && recent.contains("start_date=2026-12-22&end_date=2026-12-22"),
                "recent dates");
        check(old.startsWith("https://archive-api.open-meteo.com/v1/archive?") && old.contains("start_date=2026-06-01"), "old dates");
    }

    private static void answers() throws Exception {
        long day = at("2026-12-22T00:00:00Z") / 1000;
        JSONObject hourly = new JSONObject();
        String[] keys = {"temperature_2m", "apparent_temperature", "relative_humidity_2m", "precipitation", "weather_code",
                "pressure_msl", "wind_speed_10m", "wind_direction_10m"};
        JSONArray times = new JSONArray();
        for (int h = 0; h < 24; h++) times.put(day + h * 3600L);
        hourly.put("time", times);
        for (int k = 0; k < keys.length; k++) {
            JSONArray values = new JSONArray();
            for (int h = 0; h < 24; h++) values.put(h == 20 && k == 0 ? JSONObject.NULL : (Object) (double) (h + k));
            hourly.put(keys[k], values);
        }
        JSONObject root = new JSONObject().put("hourly", hourly);
        WeatherSnapshot weather = PastWeather.at(root, at("2026-12-22T16:34:00Z"));
        check(weather.temperatureC == 16 && weather.weatherCode == 20 && weather.windDirectionDegrees == 23, "values of the hour");
        check(weather.observedAt == at("2026-12-22T16:00:00Z"), "time of the hour, not of the request");
        check(PastWeather.at(root, at("2026-12-22T23:59:59Z")).temperatureC == 23
                && PastWeather.at(root, at("2026-12-22T00:00:00Z")).temperatureC == 0, "edges of the date");
        PastWeather.Gap missing = gap("2026-12-22T20:10:00Z");
        check(!missing.finalAnswer(root, NOW) && missing.finalAnswer(root, NOW + 8 * 24 * 60 * MINUTE)
                && !missing.finalAnswer(new JSONObject(), NOW + 8 * 24 * 60 * MINUTE), "only old hours are given up for good");
        // Both are 03:30 in Riga, an hour apart, on the night when summer time ends.
        long night = at("2026-10-25T00:00:00Z") / 1000;
        for (int h = 0; h < 24; h++) times.put(h, night + h * 3600L);
        check(PastWeather.at(root, at("2026-10-25T00:30:00Z")).temperatureC == 0
                && PastWeather.at(root, at("2026-10-25T01:30:00Z")).temperatureC == 1, "a repeated local hour is not mixed up");
        for (int h = 0; h < 24; h++) times.put(h, day + h * 3600L);
        check(PastWeather.at(root, at("2026-12-22T20:10:00Z")) == null, "a missing value is not zero");
        check(PastWeather.at(root, at("2026-12-23T01:00:00Z")) == null, "another date");
        check(PastWeather.at(new JSONObject(), NOW) == null, "an empty answer");
    }

    private static void schedule() {
        PastWeather.Schedule plan = new PastWeather.Schedule();
        check(plan.start(0) && !plan.start(1), "one pass at a time");
        plan.done(1000, PastWeather.Result.ANSWERED);
        check(!plan.start(1000 + 9 * MINUTE) && plan.start(1000 + 10 * MINUTE), "a pause after every pass");
        plan.done(0, PastWeather.Result.BUSY);
        check(!plan.start(59 * MINUTE) && plan.start(60 * MINUTE), "a long pause after too many requests");
        plan.done(0, PastWeather.Result.FAILED);
        check(!plan.start(9 * MINUTE) && plan.start(10 * MINUTE), "a pause after a failure");
        plan.abandon(0);
        check(!plan.start(MINUTE) && plan.start(10 * MINUTE), "a closed screen does not block later passes");
        plan.done(0, PastWeather.Result.OFFLINE);
        check(plan.start(MINUTE), "being offline costs no requests");
        check(PastWeather.Schedule.mayAsk(9) && !PastWeather.Schedule.mayAsk(10), "ten requests in a pass");
    }

    private static PastWeather.Gap gap(String time) {
        return PastWeather.gaps(Collections.singletonList(point(1, at(time), "Camp", null)), Collections.emptyList(), NOW).get(0);
    }

    private static List<PastWeather.Gap> gaps(List<SavedPoint> points) {
        return PastWeather.gaps(points, Collections.emptyList(), NOW);
    }

    private static SavedPoint point(long id, long time, String type, WeatherSnapshot weather) {
        return new SavedPoint(id, 57, 24, time, type, "", weather);
    }

    private static long at(String time) { return Instant.parse(time).toEpochMilli(); }

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
}
