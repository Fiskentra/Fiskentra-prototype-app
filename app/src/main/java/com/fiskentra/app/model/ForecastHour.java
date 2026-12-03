package com.fiskentra.app.model;

import org.json.JSONObject;

/** A forecast hour anchored to an instant, including during local clock changes. */
public final class ForecastHour {
    public final long timeMillis;
    public final double temperatureC;
    public final double windSpeedKmh;
    public final int weatherCode;
    public final int precipitationProbabilityPercent;
    public final double pressureHpa;

    public ForecastHour(long timeMillis, double temperatureC, double windSpeedKmh,
            int weatherCode, int precipitationProbabilityPercent) {
        this(timeMillis, temperatureC, windSpeedKmh, weatherCode, precipitationProbabilityPercent, Double.NaN);
    }

    public ForecastHour(long timeMillis, double temperatureC, double windSpeedKmh,
            int weatherCode, int precipitationProbabilityPercent, double pressureHpa) {
        this.timeMillis = timeMillis;
        this.temperatureC = temperatureC;
        this.windSpeedKmh = windSpeedKmh;
        this.weatherCode = weatherCode;
        this.precipitationProbabilityPercent = precipitationProbabilityPercent;
        this.pressureHpa = Double.isFinite(pressureHpa) && pressureHpa > 0 ? pressureHpa : Double.NaN;
    }

    public boolean hasValues() {
        return Double.isFinite(temperatureC) || Double.isFinite(windSpeedKmh)
                || weatherCode >= 0 || precipitationProbabilityPercent >= 0 || Double.isFinite(pressureHpa);
    }

    JSONObject toJson() throws Exception {
        JSONObject value = new JSONObject();
        value.put("time_ms", timeMillis);
        if (Double.isFinite(temperatureC)) value.put("temperature_c", temperatureC);
        if (Double.isFinite(windSpeedKmh)) value.put("wind_speed_kmh", windSpeedKmh);
        if (Double.isFinite(pressureHpa)) value.put("pressure_hpa", pressureHpa);
        if (weatherCode >= 0) value.put("weather_code", weatherCode);
        if (precipitationProbabilityPercent >= 0)
            value.put("precipitation_probability_percent", precipitationProbabilityPercent);
        return value;
    }

    static ForecastHour fromJson(JSONObject value) {
        if (value == null) return null;
        long timeMillis = value.optLong("time_ms", 0L);
        if (timeMillis <= 0) return null;
        ForecastHour hour = new ForecastHour(timeMillis, value.optDouble("temperature_c", Double.NaN),
                value.optDouble("wind_speed_kmh", Double.NaN), value.optInt("weather_code", -1),
                value.optInt("precipitation_probability_percent", -1), value.optDouble("pressure_hpa", Double.NaN));
        return hour.hasValues() ? hour : null;
    }
}
