package com.fiskentra.app.weather;

import com.fiskentra.app.model.FishingDay;
import com.fiskentra.app.model.SavedPoint;
import com.fiskentra.app.model.WeatherSnapshot;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Weather for entries whose own request failed when they were saved, for example without a connection.
 * It is the weather of the hour of the entry, never the current one.
 */
public final class PastWeather {
    /** The request made while saving gets this long before the entry counts as having no weather. */
    static final long SETTLE_MILLIS = 2 * 60_000L;
    private static final long HOUR = 3_600_000L;
    /** The forecast service, which also supplies the weather of new entries, keeps about three months. */
    private static final int RECENT_DAYS = 80;

    public enum Result { ANSWERED, OFFLINE, FAILED, BUSY }

    /** Lets one pass run at a time, with few requests and a pause after it. Use it from one thread. */
    public static final class Schedule {
        static final int REQUESTS = 10;
        static final long PAUSE = 10 * 60_000L, OFFLINE_PAUSE = 60_000L, BUSY_PAUSE = 60 * 60_000L;
        private boolean running;
        private long notBefore = Long.MIN_VALUE;

        /** Times are of a clock that only goes forward. */
        public boolean start(long now) {
            if (running || now < notBefore) return false;
            running = true;
            return true;
        }

        public void done(long now, Result last) {
            running = false;
            notBefore = now + (last == Result.BUSY ? BUSY_PAUSE : last == Result.OFFLINE ? OFFLINE_PAUSE : PAUSE);
        }

        /** The screen that ran the pass is gone and may never report its end. */
        public void abandon(long now) { if (running) done(now, Result.FAILED); }

        public static boolean mayAsk(int requestsMade) { return requestsMade < REQUESTS; }
    }

    /** One saved point, or the start or end of one trip, that has no weather. */
    public static final class Gap {
        public final long id, time;
        public final boolean trip, start;
        public final double latitude, longitude;

        private Gap(long id, long time, boolean trip, boolean start, double latitude, double longitude) {
            this.id = id;
            this.time = time;
            this.trip = trip;
            this.start = start;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        /** Gaps with the same key are answered by one request: the same UTC date within about a kilometre. */
        String key() {
            return date(time) + String.format(Locale.US, "/%.2f/%.2f", latitude, longitude);
        }

        /** Identifies the question, so that a moved point is asked about again. */
        public String question() {
            return (trip ? start ? "start/" : "end/" : "point/") + id + "/" + time
                    + String.format(Locale.US, "/%.5f/%.5f", latitude, longitude);
        }

        /** Data for older hours will not appear any more; recent ones may still be missing for a while. */
        public boolean finalAnswer(JSONObject root, long now) {
            return root.has("hourly") && now - time > 7 * 24 * HOUR;
        }

        public boolean sameRequest(Gap other) { return key().equals(other.key()); }
    }

    private PastWeather() { }

    /** A new point without weather, for which the current weather is right. Later it is a gap instead. */
    public static boolean justSaved(SavedPoint point, long now) {
        return point.weather == null && point.hasLocation() && !"gpx".equals(point.locationSource)
                && point.timestamp > 0 && point.timestamp <= now && !settled(point.timestamp, now);
    }

    /** Entries without weather whose place and time are known, newest first. */
    public static List<Gap> gaps(List<SavedPoint> points, List<FishingDay> trips, long now) {
        List<Gap> gaps = new ArrayList<>();
        for (SavedPoint point : points) {
            // A GPX file may carry no time, and its points then get the time of the import.
            if (point.weather != null || !point.hasLocation() || "gpx".equals(point.locationSource)
                    || !settled(point.timestamp, now)) continue;
            gaps.add(new Gap(point.id, point.timestamp, false, false, point.latitude, point.longitude));
        }
        for (FishingDay trip : trips) {
            // A running trip is left alone; its start is filled once it has ended.
            if (trip.isActive() || !trip.cloudIdentity.isEmpty()) continue;
            if (trip.startWeather == null) addTrip(gaps, trip, points, trip.startedAt, true, now);
            if (trip.endWeather == null) addTrip(gaps, trip, points, trip.endedAt, false, now);
        }
        gaps.sort((a, b) -> Long.compare(b.time, a.time));
        return gaps;
    }

    private static void addTrip(List<Gap> gaps, FishingDay trip, List<SavedPoint> points, long time, boolean start, long now) {
        if (!settled(time, now)) return;
        double[] nearest = null;
        double best = Double.MAX_VALUE;
        for (double[] fix : trip.route) {
            if (fix.length < 3 || fix[2] <= 0 || Math.abs(fix[2] - time) >= best) continue;
            best = Math.abs(fix[2] - time);
            nearest = fix;
        }
        for (SavedPoint point : points) {
            if (point.tripId != trip.id || !point.hasLocation() || "gpx".equals(point.locationSource)
                    || Math.abs(point.timestamp - time) >= best) continue;
            best = Math.abs(point.timestamp - time);
            nearest = new double[]{point.latitude, point.longitude};
        }
        if (nearest != null) gaps.add(new Gap(trip.id, time, true, start, nearest[0], nearest[1]));
    }

    private static boolean settled(long time, long now) { return time > 0 && now - time >= SETTLE_MILLIS; }

    private static LocalDate date(long time) { return Instant.ofEpochMilli(time).atOffset(ZoneOffset.UTC).toLocalDate(); }

    static String url(Gap gap, long now) {
        LocalDate date = date(gap.time);
        String service = date.isBefore(date(now).minusDays(RECENT_DAYS))
                ? "https://archive-api.open-meteo.com/v1/archive" : "https://api.open-meteo.com/v1/forecast";
        return service + String.format(Locale.US, "?latitude=%.6f&longitude=%.6f", gap.latitude, gap.longitude)
                + "&start_date=" + date + "&end_date=" + date
                + "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,"
                + "pressure_msl,wind_speed_10m,wind_direction_10m"
                + "&temperature_unit=celsius&wind_speed_unit=kmh&precipitation_unit=mm&timeformat=unixtime&timezone=GMT";
    }

    /** The weather of the hour that contains the time; null when the answer has no complete values for it. */
    public static WeatherSnapshot at(JSONObject root, long time) {
        try {
            JSONObject hourly = root.getJSONObject("hourly");
            JSONArray times = hourly.getJSONArray("time");
            long hour = Math.floorDiv(time, HOUR) * HOUR;
            for (int i = 0; i < times.length(); i++) {
                if (times.getLong(i) * 1_000L != hour) continue;
                return new WeatherSnapshot(hour, value(hourly, "temperature_2m", i), value(hourly, "apparent_temperature", i),
                        (int) Math.round(value(hourly, "relative_humidity_2m", i)), value(hourly, "precipitation", i),
                        value(hourly, "pressure_msl", i), value(hourly, "wind_speed_10m", i),
                        (int) Math.round(value(hourly, "wind_direction_10m", i)), (int) value(hourly, "weather_code", i),
                        "", WeatherSnapshot.PROVIDER_OPEN_METEO);
            }
        } catch (JSONException incomplete) { /* Better no weather than a made-up zero. */ }
        return null;
    }

    private static double value(JSONObject hourly, String key, int index) throws JSONException {
        return hourly.getJSONArray(key).getDouble(index);
    }
}
