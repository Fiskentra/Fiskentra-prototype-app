package com.fiskentra.app.model;

import org.json.JSONObject;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/** One local calendar day returned by the weather forecast provider. */
public final class ForecastDay {
    public final String date;
    public final int weatherCode;
    public final double minTemperatureC;
    public final double maxTemperatureC;
    public final int precipitationProbabilityPercent;
    public final double precipitationMm;
    public final double maxWindSpeedKmh;
    public final int dominantWindDirectionDegrees;
    /** Highest gust of the day, NaN when the provider sent none. */
    public final double maxWindGustKmh;
    /** Mean total cloud cover 0-100, or -1 when unknown. */
    public final int cloudCoverMeanPercent;
    public final String sunrise;
    public final String sunset;

    public ForecastDay(String date, int weatherCode, double minTemperatureC,
            double maxTemperatureC, int precipitationProbabilityPercent,
            double precipitationMm, double maxWindSpeedKmh,
            int dominantWindDirectionDegrees, String sunrise, String sunset) {
        this(date, weatherCode, minTemperatureC, maxTemperatureC, precipitationProbabilityPercent, precipitationMm,
                maxWindSpeedKmh, dominantWindDirectionDegrees, sunrise, sunset, Double.NaN);
    }

    public ForecastDay(String date, int weatherCode, double minTemperatureC,
            double maxTemperatureC, int precipitationProbabilityPercent,
            double precipitationMm, double maxWindSpeedKmh,
            int dominantWindDirectionDegrees, String sunrise, String sunset, double maxWindGustKmh) {
        this(date, weatherCode, minTemperatureC, maxTemperatureC, precipitationProbabilityPercent, precipitationMm,
                maxWindSpeedKmh, dominantWindDirectionDegrees, sunrise, sunset, maxWindGustKmh, -1);
    }

    public ForecastDay(String date, int weatherCode, double minTemperatureC,
            double maxTemperatureC, int precipitationProbabilityPercent,
            double precipitationMm, double maxWindSpeedKmh,
            int dominantWindDirectionDegrees, String sunrise, String sunset, double maxWindGustKmh,
            int cloudCoverMeanPercent) {
        this.cloudCoverMeanPercent = cloudCoverMeanPercent >= 0 && cloudCoverMeanPercent <= 100 ? cloudCoverMeanPercent : -1;
        this.maxWindGustKmh = maxWindGustKmh >= 0 ? maxWindGustKmh : Double.NaN;
        this.date = date == null ? "" : date;
        this.weatherCode = weatherCode >= 0 ? weatherCode : -1;
        this.minTemperatureC = minTemperatureC;
        this.maxTemperatureC = maxTemperatureC;
        this.precipitationProbabilityPercent = precipitationProbabilityPercent >= 0
                && precipitationProbabilityPercent <= 100 ? precipitationProbabilityPercent : -1;
        this.precipitationMm = precipitationMm >= 0 ? precipitationMm : Double.NaN;
        this.maxWindSpeedKmh = maxWindSpeedKmh >= 0 ? maxWindSpeedKmh : Double.NaN;
        this.dominantWindDirectionDegrees = dominantWindDirectionDegrees >= 0
                && dominantWindDirectionDegrees <= 360 ? dominantWindDirectionDegrees : -1;
        this.sunrise = localSolarTime(sunrise);
        this.sunset = localSolarTime(sunset);
    }

    private static String localSolarTime(String time) {
        if (time == null || time.isEmpty()) return "";
        try {
            LocalDateTime.parse(time);
            return time;
        } catch (DateTimeParseException invalid) {
            return "";
        }
    }

    public boolean hasValues() {
        return Double.isFinite(minTemperatureC) || Double.isFinite(maxTemperatureC)
                || Double.isFinite(maxWindSpeedKmh) || dominantWindDirectionDegrees >= 0
                || precipitationProbabilityPercent >= 0 || Double.isFinite(precipitationMm)
                || weatherCode >= 0 || !sunrise.isEmpty() || !sunset.isEmpty();
    }

    public double meanTemperatureC() {
        return (minTemperatureC + maxTemperatureC) / 2d;
    }

    public String condition() {
        return WeatherSnapshot.conditionForCode(weatherCode);
    }

    public String symbol() {
        return WeatherSnapshot.symbolForCode(weatherCode);
    }

    public JSONObject toJson() throws Exception {
        JSONObject value = new JSONObject();
        value.put("date", date);
        value.put("weather_code", weatherCode);
        if (Double.isFinite(minTemperatureC)) value.put("min_temperature_c", minTemperatureC);
        if (Double.isFinite(maxTemperatureC)) value.put("max_temperature_c", maxTemperatureC);
        value.put("precipitation_probability_percent", precipitationProbabilityPercent);
        if (Double.isFinite(precipitationMm)) value.put("precipitation_mm", precipitationMm);
        if (Double.isFinite(maxWindSpeedKmh)) value.put("max_wind_speed_kmh", maxWindSpeedKmh);
        if (Double.isFinite(maxWindGustKmh)) value.put("max_wind_gust_kmh", maxWindGustKmh);
        if (cloudCoverMeanPercent >= 0) value.put("cloud_cover_mean_percent", cloudCoverMeanPercent);
        value.put("dominant_wind_direction_degrees", dominantWindDirectionDegrees);
        value.put("sunrise", sunrise);
        value.put("sunset", sunset);
        return value;
    }

    public static ForecastDay fromJson(JSONObject value) {
        if (value == null || value.isNull("date") || value.optString("date", "").isEmpty()) return null;
        ForecastDay day = new ForecastDay(
                value.optString("date", ""),
                value.optInt("weather_code", -1),
                value.optDouble("min_temperature_c", Double.NaN),
                value.optDouble("max_temperature_c", Double.NaN),
                value.optInt("precipitation_probability_percent", -1),
                value.optDouble("precipitation_mm", Double.NaN),
                value.optDouble("max_wind_speed_kmh", Double.NaN),
                value.optInt("dominant_wind_direction_degrees", -1),
                value.optString("sunrise", ""),
                value.optString("sunset", ""),
                value.optDouble("max_wind_gust_kmh", Double.NaN),
                value.optInt("cloud_cover_mean_percent", -1));
        return day.hasValues() ? day : null;
    }
}
