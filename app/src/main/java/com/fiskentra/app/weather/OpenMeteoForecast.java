package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.WeatherForecast;
import com.fiskentra.app.model.WeatherSnapshot;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

final class OpenMeteoForecast {
    private OpenMeteoForecast() { }

    static WeatherSnapshot current(JSONObject root) throws JSONException {
        JSONObject current = root.getJSONObject("current");
        long observedSeconds = current.getLong("time");
        if (observedSeconds <= 0) throw new JSONException("Missing observation time");
        return new WeatherSnapshot(Math.multiplyExact(observedSeconds, 1_000L),
                current.getDouble("temperature_2m"), current.getDouble("apparent_temperature"),
                current.getInt("relative_humidity_2m"), current.getDouble("precipitation"),
                current.getDouble("pressure_msl"), current.getDouble("wind_speed_10m"),
                current.getInt("wind_direction_10m"), current.getInt("weather_code"),
                root.optString("timezone", ""), WeatherSnapshot.PROVIDER_OPEN_METEO);
    }

    static WeatherForecast parse(JSONObject root, double latitude, double longitude, long fetchedAt)
            throws JSONException {
        String timezone = root.getString("timezone");
        ZoneId zone = ZoneId.of(timezone);
        // The API groups daily values at a fixed request-time offset, even across a DST change.
        ZoneOffset dailyOffset = ZoneOffset.ofTotalSeconds(root.getInt("utc_offset_seconds"));
        WeatherSnapshot observation = null;
        try {
            observation = current(root);
        } catch (JSONException missingCurrent) {
            // Other independently supplied forecast periods can still be shown.
        }
        List<ForecastDay> days = days(root.optJSONObject("daily"), zone, dailyOffset);
        List<ForecastHour> hours = hours(root.optJSONObject("hourly"));
        if (observation == null && days.isEmpty() && hours.isEmpty())
            throw new JSONException("Forecast contains no weather");
        return new WeatherForecast(fetchedAt, latitude, longitude, timezone, observation, days, hours);
    }

    private static List<ForecastDay> days(JSONObject daily, ZoneId zone, ZoneOffset dailyOffset) {
        List<ForecastDay> days = new ArrayList<>();
        if (daily == null) return days;
        JSONArray times = daily.optJSONArray("time");
        if (times == null) return days;
        for (int i = 0; i < times.length(); i++) {
            long time = times.optLong(i, 0);
            if (time <= 0 || time > Long.MAX_VALUE / 1_000L) continue;
            String date = Instant.ofEpochSecond(time).atOffset(dailyOffset).toLocalDate().toString();
            ForecastDay day = new ForecastDay(date, integer(daily, "weather_code", i),
                    number(daily, "temperature_2m_min", i), number(daily, "temperature_2m_max", i),
                    integer(daily, "precipitation_probability_max", i),
                    number(daily, "precipitation_sum", i), number(daily, "wind_speed_10m_max", i),
                    integer(daily, "wind_direction_10m_dominant", i),
                    solarTime(daily, "sunrise", i, zone), solarTime(daily, "sunset", i, zone),
                    number(daily, "wind_gusts_10m_max", i), integer(daily, "cloud_cover_mean", i));
            if (day.hasValues()) days.add(day);
        }
        return days;
    }

    private static String solarTime(JSONObject daily, String key, int index, ZoneId zone) {
        JSONArray values = daily.optJSONArray(key);
        long seconds = values == null ? 0 : values.optLong(index, 0);
        if (seconds <= 0 || seconds > Long.MAX_VALUE / 1_000L) return "";
        return Instant.ofEpochSecond(seconds).atZone(zone).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    private static List<ForecastHour> hours(JSONObject hourly) {
        List<ForecastHour> hours = new ArrayList<>();
        if (hourly == null) return hours;
        JSONArray times = hourly.optJSONArray("time");
        if (times == null) return hours;
        for (int i = 0; i < times.length(); i++) {
            long seconds = times.optLong(i, 0L);
            if (seconds <= 0 || seconds > Long.MAX_VALUE / 1_000L) continue;
            ForecastHour hour = new ForecastHour(seconds * 1_000L, number(hourly, "temperature_2m", i),
                    number(hourly, "wind_speed_10m", i), integer(hourly, "weather_code", i),
                    integer(hourly, "precipitation_probability", i), number(hourly, "pressure_msl", i),
                    number(hourly, "wind_gusts_10m", i), integer(hourly, "wind_direction_10m", i),
                    number(hourly, "precipitation", i), integer(hourly, "cloud_cover", i));
            if (hour.hasValues()) hours.add(hour);
        }
        return hours;
    }

    private static double number(JSONObject section, String key, int index) {
        JSONArray values = section.optJSONArray(key);
        return values == null ? Double.NaN : values.optDouble(index, Double.NaN);
    }

    private static int integer(JSONObject section, String key, int index) {
        JSONArray values = section.optJSONArray(key);
        return values == null ? -1 : values.optInt(index, -1);
    }
}
