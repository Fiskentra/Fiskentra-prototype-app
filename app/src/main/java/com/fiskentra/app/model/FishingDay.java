package com.fiskentra.app.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class FishingDay {
    public final long id;
    public final long startedAt;
    public final long endedAt;
    public final WeatherSnapshot startWeather;
    public final WeatherSnapshot endWeather;
    public final List<double[]> route;
    /** Portable restore identity; separate from the device-local numeric ID. */
    public final String cloudIdentity;
    /** An interrupted/active source is restored as an archive, never as an auto-started service. */
    public final boolean recoveredActive;
    public final boolean recoveredPaused;
    /** Bite outlook for each hour of the trip, or null when no forecast covered it. */
    public final TripBiteScores biteScores;

    public FishingDay(long id, long startedAt, long endedAt) {
        this(id, startedAt, endedAt, null, null);
    }

    public FishingDay(
            long id,
            long startedAt,
            long endedAt,
            WeatherSnapshot startWeather,
            WeatherSnapshot endWeather) {
        this(id, startedAt, endedAt, startWeather, endWeather, Collections.emptyList());
    }

    public FishingDay(
            long id,
            long startedAt,
            long endedAt,
            WeatherSnapshot startWeather,
            WeatherSnapshot endWeather,
            List<double[]> route) {
        this(id, startedAt, endedAt, startWeather, endWeather, route, "", false, false);
    }

    public FishingDay(long id, long startedAt, long endedAt, WeatherSnapshot startWeather,
            WeatherSnapshot endWeather, List<double[]> route, String cloudIdentity,
            boolean recoveredActive, boolean recoveredPaused) {
        this(id, startedAt, endedAt, startWeather, endWeather, route, cloudIdentity, recoveredActive, recoveredPaused, null);
    }

    public FishingDay(long id, long startedAt, long endedAt, WeatherSnapshot startWeather,
            WeatherSnapshot endWeather, List<double[]> route, String cloudIdentity,
            boolean recoveredActive, boolean recoveredPaused, TripBiteScores biteScores) {
        this.biteScores = biteScores;
        this.id = id;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.startWeather = startWeather;
        this.endWeather = endWeather;
        this.cloudIdentity = cloudIdentity == null ? "" : cloudIdentity;
        this.recoveredActive = recoveredActive;
        this.recoveredPaused = recoveredPaused;
        ArrayList<double[]> copy = new ArrayList<>();
        if (route != null) {
            for (double[] point : route) {
                if (point != null && point.length >= 3) {
                    copy.add(point.clone());
                }
            }
        }
        this.route = Collections.unmodifiableList(copy);
    }

    public boolean isActive() {
        return endedAt <= 0L;
    }

    public long effectiveEnd(long now) {
        return isActive() ? now : endedAt;
    }

    public FishingDay withStartWeather(WeatherSnapshot weather) {
        return new FishingDay(id, startedAt, endedAt, weather, endWeather, route, cloudIdentity, recoveredActive, recoveredPaused, biteScores);
    }

    public FishingDay withEndWeather(WeatherSnapshot weather) {
        return new FishingDay(id, startedAt, endedAt, startWeather, weather, route, cloudIdentity, recoveredActive, recoveredPaused, biteScores);
    }

    public FishingDay withRoute(List<double[]> points) {
        return new FishingDay(id, startedAt, endedAt, startWeather, endWeather, points, cloudIdentity, recoveredActive, recoveredPaused, biteScores);
    }

    public FishingDay withBiteScores(TripBiteScores scores) {
        return new FishingDay(id, startedAt, endedAt, startWeather, endWeather, route, cloudIdentity, recoveredActive, recoveredPaused, scores);
    }
}
