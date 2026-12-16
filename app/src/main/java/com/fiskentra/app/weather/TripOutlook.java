package com.fiskentra.app.weather;

import com.fiskentra.app.model.BiteScores;
import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.TripBiteScores;
import com.fiskentra.app.model.WeatherForecast;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Takes the bite outlook of every fish for each hour of a finished trip from an already loaded forecast. */
public final class TripOutlook {
    /** The angler's own water temperature for a place and time, or null. */
    public interface Readings {
        WaterTemperature at(double latitude, double longitude, long millis);
    }

    private TripOutlook() { }

    /**
     * Every hour is judged like a catch, at the place where the angler was in that hour.
     * {@code positions} are {latitude, longitude, time}; null when the forecast covers no hour of the trip.
     */
    public static TripBiteScores of(WeatherForecast forecast, List<double[]> positions, long start, long end,
            Readings readings, String forecastFish) {
        if (forecast == null || positions.isEmpty() || start <= 0 || end <= start) return null;
        Map<Long, BiteScores> byHour = new TreeMap<>();
        for (ForecastHour hour : forecast.hours) {
            if (hour == null || hour.timeMillis >= end || hour.timeMillis + TripBiteScores.HOUR <= start) continue;
            long last = Math.min(end, hour.timeMillis + TripBiteScores.HOUR) - 1;
            double[] place = place(positions, last);
            BiteScores scores = CatchOutlook.at(forecast, place[0], place[1], last,
                    readings.at(place[0], place[1], last));
            if (scores != null) byHour.put(hour.timeMillis, scores);
        }
        return TripBiteScores.of(byHour, forecastFish);
    }

    /** The latest position up to this time, otherwise the earliest one. */
    private static double[] place(List<double[]> positions, long time) {
        double[] latest = null, earliest = positions.get(0);
        for (double[] position : positions) {
            if (position[2] <= time && (latest == null || position[2] >= latest[2])) latest = position;
            if (position[2] < earliest[2]) earliest = position;
        }
        return latest == null ? earliest : latest;
    }
}
