package com.fiskentra.app.weather;

import android.content.Context;
import android.content.SharedPreferences;

import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.WeatherForecast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public final class OpenMeteoForecastTest {
    private static final long HOUR = 3_600L;
    private static int checks;

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        checks++;
    }

    private static long seconds(String iso) { return Instant.parse(iso).getEpochSecond(); }

    private static void partialDays() throws Exception {
        long start = seconds("2026-11-01T00:00:00Z");
        JSONArray dates = new JSONArray();
        for (int i = 0; i < 10; i++) dates.put(start + i * 24 * HOUR);
        JSONObject daily = new JSONObject().put("time", dates)
                .put("sunset", new JSONArray().put(start + 17 * HOUR))
                .put("sunrise", new JSONArray().put(1, start + 30 * HOUR))
                .put("wind_speed_10m_max", new JSONArray().put(2, 0))
                .put("wind_direction_10m_dominant", new JSONArray().put(3, 0))
                .put("weather_code", new JSONArray().put(4, 0))
                .put("temperature_2m_min", new JSONArray().put(5, -2))
                .put("temperature_2m_max", new JSONArray().put(6, 1))
                .put("precipitation_probability_max", new JSONArray().put(7, 0))
                .put("precipitation_sum", new JSONArray().put(8, 0));
        JSONObject source = new JSONObject().put("timezone", "UTC").put("utc_offset_seconds", 0)
                .put("daily", daily);
        WeatherForecast forecast = OpenMeteoForecast.parse(source, 52, 13, start * 1000);
        JSONObject cache = forecast.toJson();
        cache.getJSONArray("days").put(new JSONObject().put("date", "2026-11-10")
                .put("sunset", JSONObject.NULL).put("sunrise", "unavailable"));
        WeatherForecast restored = WeatherForecast.fromJson(new JSONObject(cache.toString()));
        for (WeatherForecast sample : new WeatherForecast[]{forecast, restored}) {
            List<ForecastDay> days = sample.days;
            check(days.size() == 9 && days.get(8).date.equals("2026-11-09"),
                    "preserve each populated daily period and skip empty dates");
            ForecastDay sunsetOnly = days.get(0);
            check(sunsetOnly.sunset.startsWith("2026-11-01T17:00") && sunsetOnly.sunrise.isEmpty()
                    && Double.isNaN(sunsetOnly.minTemperatureC) && Double.isNaN(sunsetOnly.maxTemperatureC)
                    && Double.isNaN(sunsetOnly.maxWindSpeedKmh) && sunsetOnly.weatherCode == -1,
                    "sunset-only day retains solar timing and unknown weather");
            check(days.get(1).sunrise.startsWith("2026-11-02T06:00") && days.get(1).sunset.isEmpty(),
                    "sunrise alone preserves the day");
            check(days.get(2).maxWindSpeedKmh == 0 && days.get(2).dominantWindDirectionDegrees == -1
                    && days.get(3).dominantWindDirectionDegrees == 0 && Double.isNaN(days.get(3).maxWindSpeedKmh),
                    "calm and northerly wind are distinct from missing data");
            check(days.get(4).weatherCode == 0 && days.get(4).precipitationProbabilityPercent == -1,
                    "clear sky alone preserves the day");
            check(days.get(5).minTemperatureC == -2 && Double.isNaN(days.get(5).maxTemperatureC)
                    && days.get(6).maxTemperatureC == 1 && Double.isNaN(days.get(6).minTemperatureC),
                    "each temperature extreme survives independently");
            check(days.get(7).precipitationProbabilityPercent == 0 && Double.isNaN(days.get(7).precipitationMm)
                    && days.get(8).precipitationMm == 0 && days.get(8).precipitationProbabilityPercent == -1,
                    "zero rain chance and amount survive independently");
        }
    }

    public static void main(String[] args) throws Exception {
        partialDays();
        // Berlin sees 02:00 twice on this morning. Both provider samples are distinct instants.
        long first = seconds("2026-10-25T00:00:00Z");
        JSONObject root = new JSONObject().put("timezone", "Europe/Berlin").put("utc_offset_seconds", 7200);
        JSONObject hourly = new JSONObject();
        JSONArray times = new JSONArray(), temperatures = new JSONArray();
        for (int i = 0; i < 24; i++) {
            times.put(first + i * HOUR);
            temperatures.put(i == 1 ? JSONObject.NULL : 5.0);
        }
        hourly.put("time", times).put("temperature_2m", temperatures)
                .put("precipitation_probability", new JSONArray("[0,55]"))
                .put("weather_code", new JSONArray("[0]"))
                .put("pressure_msl", new JSONArray("[1007.5,null]"))
                .put("wind_speed_10m", new JSONArray("[0]"))
                .put("wind_gusts_10m", new JSONArray("[31.5]"))
                .put("wind_direction_10m", new JSONArray("[315,400]"))
                .put("precipitation", new JSONArray("[0.4,-1]"))
                .put("cloud_cover", new JSONArray("[85,120]"));
        root.put("hourly", hourly);

        JSONObject daily = new JSONObject();
        long dayStart = seconds("2026-10-24T22:00:00Z");
        JSONArray dates = new JSONArray(), lows = new JSONArray(), highs = new JSONArray(), winds = new JSONArray();
        for (int i = 0; i < 7; i++) {
            dates.put(dayStart + i * 24 * HOUR);
            lows.put(1); highs.put(7); winds.put(12);
        }
        daily.put("time", dates).put("temperature_2m_min", lows).put("temperature_2m_max", highs)
                .put("wind_speed_10m_max", winds)
                .put("wind_gusts_10m_max", new JSONArray().put(40))
                .put("cloud_cover_mean", new JSONArray().put(62))
                .put("sunrise", new JSONArray().put(seconds("2026-10-25T07:00:00Z")));
        root.put("daily", daily);
        JSONObject current = new JSONObject().put("time", first + 900).put("temperature_2m", 8)
                .put("apparent_temperature", 5).put("relative_humidity_2m", 70).put("precipitation", 0)
                .put("pressure_msl", 1010).put("wind_speed_10m", 12).put("wind_direction_10m", 200)
                .put("weather_code", 2);
        root.put("current", current);
        long fetchedAt = (first + 1200) * 1000;
        WeatherForecast forecast = OpenMeteoForecast.parse(root, 52.52, 13.41, fetchedAt);
        check(forecast.current.observedAt == (first + 900) * 1000, "use provider observation time");
        check(forecast.fetchedAt == fetchedAt, "preserve fetch time independently");
        check(forecast.hours.size() == 24 && forecast.days.size() == 7, "retain supplied forecast periods");
        ForecastHour firstHour = forecast.hours.get(0), secondHour = forecast.hours.get(1);
        check(firstHour.pressureHpa == 1007.5 && Double.isNaN(secondHour.pressureHpa),
                "hourly sea-level pressure keeps the provider value and missing samples");
        check(firstHour.precipitationProbabilityPercent == 0 && firstHour.windSpeedKmh == 0
                && firstHour.weatherCode == 0, "keep actual zero values");
        check(Double.isNaN(secondHour.temperatureC) && Double.isNaN(secondHour.windSpeedKmh)
                && secondHour.weatherCode == -1 && secondHour.precipitationProbabilityPercent == 55,
                "missing fields remain unknown without discarding other measurements");
        var firstLocal = Instant.ofEpochMilli(firstHour.timeMillis).atZone(ZoneId.of(forecast.timezone));
        var secondLocal = Instant.ofEpochMilli(secondHour.timeMillis).atZone(ZoneId.of(forecast.timezone));
        check(firstLocal.toLocalDateTime().equals(secondLocal.toLocalDateTime())
                && !firstLocal.getOffset().equals(secondLocal.getOffset()), "repeated DST hour is preserved");
        check(forecast.upcomingHours(fetchedAt).size() == 24, "current hour included");
        List<ForecastHour> withPrevious = new ArrayList<>(forecast.hours);
        withPrevious.add(0, new ForecastHour(firstHour.timeMillis - HOUR * 1000, 4, 8, 0, 0, 1008));
        WeatherForecast withHistory = new WeatherForecast(fetchedAt, forecast.latitude, forecast.longitude,
                forecast.timezone, forecast.current, forecast.days, withPrevious);
        List<ForecastHour> displayed = withHistory.upcomingHours(fetchedAt);
        check(displayed.size() == 24 && displayed.get(0) == firstHour
                && FishingAdvisor.pressureChangeHpa(withHistory.hours.get(0), displayed.get(0)) == -0.5,
                "one past sample supplies the current pressure trend without using a display slot");
        List<ForecastHour> later = forecast.upcomingHours(secondHour.timeMillis);
        check(later.size() == 23 && later.get(0) == secondHour, "period closing exactly now expires");
        check(forecast.upcomingHours((first + 24 * HOUR) * 1000).isEmpty(), "old hours expire offline");
        check(forecast.days.get(1).date.equals("2026-10-26"), "fixed provider boundary retains daily date across DST");
        ForecastDay day = forecast.days.get(0);
        check(day.sunrise.startsWith("2026-10-25T08:00") && day.sunset.isEmpty(), "use solar instant in local zone");
        check(day.precipitationProbabilityPercent == -1 && Double.isNaN(day.precipitationMm),
                "missing daily rain does not become zero");

        check(firstHour.windGustKmh == 31.5 && firstHour.windDirectionDegrees == 315, "hourly gusts and direction");
        check(Double.isNaN(secondHour.windGustKmh) && secondHour.windDirectionDegrees == -1,
                "missing gust and out-of-range direction stay unknown");
        check(firstHour.precipitationMm == 0.4 && firstHour.cloudCoverPercent == 85, "hourly rain amount and clouds");
        check(Double.isNaN(secondHour.precipitationMm) && secondHour.cloudCoverPercent == -1,
                "negative rain and cloud cover over 100% stay unknown");
        check(day.cloudCoverMeanPercent == 62 && forecast.days.get(1).cloudCoverMeanPercent == -1, "daily mean clouds");
        check(day.maxWindGustKmh == 40 && Double.isNaN(forecast.days.get(1).maxWindGustKmh), "daily max gust");

        JSONObject saved = forecast.toJson();
        WeatherForecast restored = WeatherForecast.fromJson(new JSONObject(saved.toString()));
        check(restored.hours.get(0).windGustKmh == 31.5 && restored.hours.get(0).windDirectionDegrees == 315
                && restored.days.get(0).maxWindGustKmh == 40, "gusts and direction survive the cache");
        check(restored.hours.get(0).precipitationMm == 0.4 && restored.hours.get(0).cloudCoverPercent == 85
                && restored.days.get(0).cloudCoverMeanPercent == 62, "rain amount and clouds survive the cache");
        check(restored.hours.size() == 24 && Double.isNaN(restored.hours.get(1).temperatureC),
                "sparse hourly cache round trip");
        check(restored.hours.get(1).timeMillis == secondHour.timeMillis, "round trip retains second DST hour");
        check(restored.hours.get(0).pressureHpa == 1007.5 && Double.isNaN(restored.hours.get(1).pressureHpa),
                "pressure survives cache round trip alongside missing samples");
        saved.getJSONArray("hours").getJSONObject(0).remove("pressure_hpa");
        WeatherForecast legacyHours = WeatherForecast.fromJson(saved);
        check(legacyHours.hours.size() == 24 && Double.isNaN(legacyHours.hours.get(0).pressureHpa),
                "pre-pressure hourly cache remains usable");
        saved.remove("hours");
        WeatherForecast legacy = WeatherForecast.fromJson(saved);
        check(legacy != null && legacy.hours.isEmpty() && legacy.days.size() == 7 && legacy.current != null,
                "read pre-hourly cache");

        long savedAt = System.currentTimeMillis() - 4 * HOUR * 1_000;
        AtomicReference<String> stored = new AtomicReference<>(saved.put("fetched_at", savedAt).toString());
        SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (proxy, method, arguments) -> {
                    if ("getString".equals(method.getName()) && "forecast".equals(arguments[0]))
                        return stored.get();
                    throw new AssertionError("Cache reads must not rewrite location or age");
                });
        WeatherClient client = new WeatherClient(new Context(prefs));
        try {
            check(client.lastSavedForecast().fetchedAt == savedAt, "restart before GPS keeps saved time");
            client.fetchForecast(52.52, 13.41, true, (result, message) ->
                    check(result != null && result.fetchedAt == savedAt && message.contains("Offline"),
                            "forced refresh offline falls back to nearby original data"));
            client.fetchForecast(47, 7, false, (result, message) ->
                    check(result == null && message.contains("offline"), "distant place never reuses forecast"));
            stored.set(saved.put("latitude", 91).toString());
            check(client.lastSavedForecast() == null, "reject invalid cached coordinates");
            stored.set(saved.put("latitude", 52.52).put("fetched_at", 0).toString());
            check(client.lastSavedForecast() == null, "reject missing fetch time");
        } finally {
            client.close();
        }
        current.remove("time");
        check(OpenMeteoForecast.parse(root, 52.52, 13.41, fetchedAt).current == null,
                "missing observation time does not fabricate a current reading or hide the forecast");
        System.out.println("OpenMeteoForecast: " + checks + " checks passed");
    }
}
