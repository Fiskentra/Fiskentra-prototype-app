package com.fiskentra.app.weather;

import com.fiskentra.app.model.BiteScores;
import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.WeatherForecast;

import java.util.Map;
import java.util.TreeMap;

/** Takes the bite outlook of every fish for the hour of a catch from an already loaded forecast. */
public final class CatchOutlook {
    private static final long HOUR = 3_600_000L;
    /** The forecast must have been downloaded within this time of the catch, before or after it. */
    public static final long MAX_AGE_MILLIS = 24 * HOUR;
    /** And for a place no further away than the forecast page itself accepts. */
    public static final double MAX_DISTANCE_KM = 10;

    private CatchOutlook() { }

    /** Null when the forecast is for another place or time; {@code reading} may be null. */
    public static BiteScores at(WeatherForecast forecast, double latitude, double longitude, long millis,
            WaterTemperature reading) {
        if (forecast == null || Math.abs(forecast.fetchedAt - millis) > MAX_AGE_MILLIS) return null;
        if (!(WaterTemperature.distanceKm(latitude, longitude, forecast.latitude, forecast.longitude) <= MAX_DISTANCE_KM))
            return null;
        int index = -1;
        for (int i = 0; i < forecast.hours.size(); i++) {
            ForecastHour hour = forecast.hours.get(i);
            if (hour != null && hour.timeMillis <= millis && millis < hour.timeMillis + HOUR) index = i;
        }
        if (index < 0) return null;
        // The sea data reaches back one day only: without it the score of a tide fish could be a point too low.
        boolean tideUnknown = WaterMovement.hasTide(forecast.marine) && forecast.marine.at(millis) == null;
        WaterTemperature[] estimates = WaterTemperature.estimates(forecast.hours);
        Map<String, Integer> scores = new TreeMap<>();
        for (String species : FishingAdvisor.SPECIES) {
            if (tideUnknown && WaterMovement.usesTide(species)) continue;
            BiteOutlook outlook = BiteOutlook.forForecast(species, forecast, reading, estimates).get(index);
            if (outlook != null) scores.put(species, outlook.score);
        }
        return scores.isEmpty() ? null : new BiteScores(forecast.fetchedAt, BiteOutlook.RULES, scores);
    }
}
