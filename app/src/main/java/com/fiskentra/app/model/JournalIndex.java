package com.fiskentra.app.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Saved points and fishing days arranged by calendar date for the journal, built in one pass.
 * A point belongs to a trip only through its stored trip id: a point the user took out of a trip stays out.
 */
public final class JournalIndex {
    public static final class Trip {
        public final FishingDay day;
        /** Everything saved on the trip, newest first; may run past midnight. */
        public final List<SavedPoint> points = new ArrayList<>();
        Trip(FishingDay day) { this.day = day; }
        public int catches() { return count(points); }
    }

    public static final class Day {
        public final LocalDate date;
        /** Trips started on this date, newest first. */
        public final List<Trip> trips = new ArrayList<>();
        /** Trips started on another date that ran on this one or saved something on it. */
        public final List<Trip> continued = new ArrayList<>();
        /** Points of this date that belong to no trip, newest first. */
        public final List<SavedPoint> loose = new ArrayList<>();
        /** Every point of this date, in a trip or not. */
        public final List<SavedPoint> points = new ArrayList<>();
        /** Earliest weather saved on this date, or null. */
        public WeatherSnapshot weather;
        Day(LocalDate date) { this.date = date; }
        public int catches() { return count(points); }
        public boolean hasTrip() { return !trips.isEmpty() || !continued.isEmpty(); }
    }

    public static final class Totals {
        public int trips, catches, moments;
        public long fishingMs;
    }

    private final TreeMap<LocalDate, Day> days = new TreeMap<>(Collections.reverseOrder());
    private final ZoneId zone;
    private final long now;

    public JournalIndex(Collection<SavedPoint> points, Collection<FishingDay> sessions, ZoneId zone, long now) {
        this.zone = zone;
        this.now = now;
        List<FishingDay> newestTrips = new ArrayList<>(sessions);
        newestTrips.sort((x, y) -> Long.compare(y.startedAt, x.startedAt));
        List<SavedPoint> newestPoints = new ArrayList<>(points);
        newestPoints.sort((x, y) -> Long.compare(y.timestamp, x.timestamp));
        Map<Long, Trip> byId = new HashMap<>();
        for (FishingDay session : newestTrips) {
            Trip trip = new Trip(session);
            byId.put(session.id, trip);
            Day day = open(dateOf(session.startedAt));
            day.trips.add(trip);
            addWeather(day, session.startWeather);
            long lastMoment = session.effectiveEnd(now) - 1;
            LocalDate last = dateOf(Math.max(session.startedAt, lastMoment));
            for (LocalDate date = day.date.plusDays(1); !date.isAfter(last); date = date.plusDays(1)) {
                open(date).continued.add(trip);
            }
            addWeather(day, session.endWeather);
            addWeather(open(last), session.endWeather);
        }
        for (SavedPoint point : newestPoints) {
            Day day = open(dateOf(point.timestamp));
            day.points.add(point);
            addWeather(day, point.weather);
            Trip trip = point.tripId > 0 ? byId.get(point.tripId) : null;
            if (trip == null) { day.loose.add(point); continue; }
            trip.points.add(point);
            if (!day.trips.contains(trip) && !day.continued.contains(trip)) day.continued.add(trip);
        }
    }

    public LocalDate dateOf(long time) { return Instant.ofEpochMilli(time).atZone(zone).toLocalDate(); }

    /** The date's entries, or null when nothing was saved. */
    public Day day(LocalDate date) { return days.get(date); }

    /** Days with entries, newest first. */
    public List<Day> days() { return new ArrayList<>(days.values()); }

    public List<Day> days(YearMonth month) {
        // The map is ordered newest first, so the month runs from its last day to its first.
        return new ArrayList<>(days.subMap(month.atEndOfMonth(), true, month.atDay(1), true).values());
    }

    /** The month with entries closest before the given one, else closest after it, else null. */
    public YearMonth nearestMonth(YearMonth month) {
        LocalDate earlier = days.higherKey(month.atDay(1));
        if (earlier != null) return YearMonth.from(earlier);
        LocalDate later = days.lowerKey(month.atEndOfMonth());
        return later == null ? null : YearMonth.from(later);
    }

    public Totals totals(Collection<Day> source) {
        Totals totals = new Totals();
        for (Day day : source) {
            totals.moments += day.points.size();
            totals.catches += day.catches();
            totals.trips += day.trips.size();
            for (Trip trip : day.trips) {
                totals.fishingMs += Math.max(0L, trip.day.effectiveEnd(now) - trip.day.startedAt);
            }
        }
        return totals;
    }

    private Day open(LocalDate date) { return days.computeIfAbsent(date, Day::new); }

    private void addWeather(Day day, WeatherSnapshot weather) {
        // A trip past midnight ends with the next day's weather, which is not this date's.
        if (weather == null || !dateOf(weather.observedAt).equals(day.date)) return;
        if (day.weather == null || weather.observedAt < day.weather.observedAt) day.weather = weather;
    }

    private static int count(List<SavedPoint> points) {
        int catches = 0;
        for (SavedPoint point : points) if ("Catch".equals(point.type)) catches++;
        return catches;
    }
}
