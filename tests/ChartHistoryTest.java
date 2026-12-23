package com.fiskentra.app.weather;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

public final class ChartHistoryTest {
    private static int checks;
    private static final long H = ChartViewport.HOUR, DAY = 24 * H;
    private static final ZoneId RIGA = ZoneId.of("Europe/Riga");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private static final double NONE = Double.NaN;

    public static void main(String[] args) throws Exception {
        joining();
        averaging();
        levels();
        weather();
        others();
        pauses();
        System.out.println("ChartHistory: " + checks + " checks passed");
    }

    private static void joining() {
        ChartData old = ChartData.points(new long[]{0, H, 2 * H, 3 * H}, new double[]{1, 2, 3, 4}, null, null);
        ChartData fresh = ChartData.points(new long[]{2 * H, 3 * H, 4 * H}, new double[]{30, 40, 50}, new double[]{7, 8, 9}, null);
        ChartData both = ChartData.join(old, fresh);
        check(both.size() == 5 && both.values[1] == 2 && both.values[2] == 30, "forecast wins where both have values");
        check(Double.isNaN(both.extra[0]) && both.extra[4] == 9, "a missing second line stays empty");
        check(ChartData.join(null, fresh) == fresh && ChartData.join(old, null) == old, "joining with nothing");
        ChartData days = new ChartData(new long[]{0, DAY}, new long[]{DAY, 2 * DAY}, new double[]{5, 6}, new double[]{1, 2},
                new double[]{9, 9}, null, null);
        ChartData hours = ChartData.points(new long[]{DAY + H, DAY + 2 * H}, new double[]{3, 4}, null, null);
        ChartData mixed = ChartData.join(days, hours);
        check(mixed.size() == 3 && mixed.low[0] == 1 && mixed.high[2] == 4, "a day overlapping the newer hours is dropped");
        check(ChartData.points(new long[]{0, 1, 2}, new double[]{NONE, NONE, 4}, null, null).trimmed().times[0] == 2, "empty start cut");
        check(days.at(DAY + 5) == 1 && days.at(2 * DAY + 5) == -1, "a day holds its whole length");
        check(old.at(H + H / 3) == 1 && old.at(H + 2 * H / 3) == 2 && old.at(-99) == 0, "nearest moment");
        check(ChartData.points(new long[]{0, H, 2 * H}, new double[]{1, NONE, 3}, null, null).at(H + 5) == 2, "gaps are skipped");
    }

    private static void averaging() {
        // 23 hours on the day the clock goes forward in Riga (29 March 2026).
        long start = LocalDate.of(2026, 3, 28).atStartOfDay(RIGA).toInstant().toEpochMilli();
        int n = 24 + 23 + 24;
        long[] times = new long[n];
        double[] values = new double[n], gusts = new double[n], rain = new double[n];
        for (int i = 0; i < n; i++) {
            times[i] = start + i * H;
            values[i] = i;
            gusts[i] = 100 + i;
            rain[i] = 0.5;
        }
        ChartData hours = ChartData.points(times, values, gusts, null), wet = ChartData.points(times, values, gusts, rain);
        ChartData days = hours.by(ChartData.Period.DAY, RIGA, true);
        check(days.size() == 3 && days.ends[1] - days.times[1] == 23 * H, "clock change makes a 23-hour day");
        check(days.values[0] == 11.5 && days.low[0] == 0 && days.high[0] == 23, "average, lowest and highest of a day");
        check(days.extra[0] == 123 && near(wet.by(ChartData.Period.DAY, RIGA, true).bars[1], 11.5), "highest gust, and rain added up");
        check(hours.by(ChartData.Period.DAY, RIGA, false).extra[0] == 111.5, "cloud is averaged");
        ChartData month = days.by(ChartData.Period.MONTH, RIGA, true);
        check(month.size() == 1 && month.low[0] == 0 && month.high[0] == 70, "a month keeps the extremes of its days");
        check(near(wet.by(ChartData.Period.MONTH, RIGA, true).bars[0], n * 0.5) && Double.isNaN(wet
                .by(ChartData.Period.DAY, RIGA, false).values[0]), "a chance of rain is not averaged");
        ChartData weeks = days.by(ChartData.Period.WEEK, RIGA, true);
        check(weeks.size() == 2 && Instant.ofEpochMilli(weeks.times[1]).atZone(RIGA).toLocalDate().equals(LocalDate.of(2026, 3, 30)),
                "weeks begin on Monday");
        ChartData none = ChartData.points(new long[]{0, H}, new double[]{NONE, NONE}, null, null).by(ChartData.Period.DAY, RIGA, false);
        check(none.size() == 0, "no day without values");
    }

    private static void levels() {
        int n = 4 * 365 * 24;
        long[] times = new long[n];
        double[] values = new double[n];
        for (int i = 0; i < n; i++) { times[i] = i * H; values[i] = i % 24; }
        ChartData raw = ChartData.points(times, values, null, null);
        ChartLevels levels = new ChartLevels(raw, null, false, ZoneOffset.UTC, false);
        long end = levels.end();
        check(levels.level(end - 14 * DAY, end) == ChartLevels.Level.RAW, "two weeks stay hourly");
        check(levels.level(end - 365 * DAY, end) == ChartLevels.Level.DAY, "a year by days");
        check(levels.level(0, end) == ChartLevels.Level.WEEK, "four years by weeks");
        int old = 60 * 365;
        long[] dayStart = new long[old], dayEnd = new long[old];
        double[] mean = new double[old];
        for (int i = 0; i < old; i++) { dayStart[i] = (i - old) * DAY; dayEnd[i] = dayStart[i] + DAY; }
        ChartLevels far = new ChartLevels(raw, new ChartData(dayStart, dayEnd, mean, mean, mean, null, null), false, ZoneOffset.UTC, false);
        check(far.start() == -old * DAY, "starts with the oldest day");
        check(far.level(far.start(), end) == ChartLevels.Level.YEAR, "sixty years by years");
        check(far.level(end - 20L * 365 * DAY, end) == ChartLevels.Level.MONTH, "twenty years by months");
        check(new ChartLevels(ChartData.points(times, values, values, null), null, false, ZoneOffset.UTC, false)
                .level(end - 200 * DAY, end) == ChartLevels.Level.WEEK, "two lines change to weeks sooner");
        check(far.at(ChartLevels.Level.YEAR).size() == 64, "years with nearly all their days");
        check(ChartData.points(new long[]{0, 100 * DAY}, new double[]{1, 2}, null, null).by(ChartData.Period.YEAR, ZoneOffset.UTC, false).size() == 0,
                "no average of a year from its first months");
        check(far.level(-20 * DAY, -10 * DAY) == ChartLevels.Level.DAY, "no hours before the detailed years");
        check(far.level(10 * DAY, 20 * DAY) == ChartLevels.Level.RAW, "hours inside the detailed years");
        for (long from = far.start(); from < end; from += 900 * DAY) {
            ChartData shown = far.at(far.level(from, end));
            check(shown.to(end) - shown.from(from) <= 1000, "never too many points");
        }
        ChartLevels daily = new ChartLevels(raw.by(ChartData.Period.DAY, ZoneOffset.UTC, false), null, true, ZoneOffset.UTC, false);
        check(daily.level(0, 300 * DAY) == ChartLevels.Level.RAW, "daily values are detailed already");
        check(daily.level(0, 400 * DAY) == ChartLevels.Level.WEEK, "and go on to weeks");

        check(!ChartViewport.byMonths(30 * DAY, 5) && ChartViewport.byMonths(90 * DAY, 5), "month labels past five weeks of labels");
        check(ChartViewport.monthStep(90 * DAY, 5) == 1 && ChartViewport.monthStep(365 * DAY, 5) == 3
                && ChartViewport.monthStep(3 * 365 * DAY, 5) == 12 && ChartViewport.monthStep(86L * 365 * DAY, 5) == 240, "month and year steps");
        ChartViewport view = new ChartViewport(0, 10 * DAY, 0, 10 * DAY);
        check(view.atStart(), "at the first value");
        ChartViewport years = new ChartViewport(0, 9000 * DAY, 0, 9000 * DAY);
        check(years.distance(0.5f) == 4500 * DAY, "half of 25 years is not cut to 25 days");
        view.extend(-100 * DAY);
        check(!view.atStart() && view.start() == 0, "window stays when years are added");
        view.zoom(0.5, 1);
        check(view.start() == -10 * DAY && view.end() == 10 * DAY, "and then grows into them");
    }

    private static void weather() throws Exception {
        File folder = Files.createTempDirectory("chart-history").toFile();
        List<String> urls = new ArrayList<>();
        long until = LocalDate.of(2026, 12, 15).atStartOfDay(RIGA).toInstant().toEpochMilli();
        ChartHistory.Source source = url -> { urls.add(url); return url.contains("hourly=") ? hourly(until) : daily(url); };
        ChartHistory history = history(folder, ChartHistory.Kind.WEATHER, source, TODAY);
        ChartHistory.Part recent = history.next(until);
        check(!recent.daily && recent.columns[ChartHistory.TEMPERATURE][0] == 1.5 && recent.columns[ChartHistory.RAIN][1] == 0.25, "hourly values read");
        check(Double.isNaN(recent.columns[ChartHistory.TEMPERATURE][1]), "null is unknown, not zero");
        check(urls.get(0).contains("start_date=2023-01-01&end_date=2026-12-21") && urls.get(0).contains("timezone=Europe/Riga"), "three full years first");
        check(urls.get(0).contains("latitude=56.950&longitude=24.100"), "place rounded");
        ChartHistory.Part older = history.next(until);
        check(older.daily && older.columns[ChartHistory.TEMPERATURE + 1][0] == -3.5 && older.columns[ChartHistory.RAIN][0] == 2, "daily values read");
        check(older.times[0] == LocalDate.of(2013, 1, 1).atStartOfDay(RIGA).toInstant().toEpochMilli(), "local midnights");
        check(urls.get(1).contains("start_date=2013-01-01&end_date=2022-12-31"), "ten years at a time without gaps");
        int parts = 2;
        while (history.next(until) != null) parts++;
        check(history.finished() && urls.get(urls.size() - 1).contains("start_date=1940-01-01"), "down to 1940");
        check(parts == urls.size() && parts == 10, "every part asked for once");

        ChartHistory offline = history(folder, ChartHistory.Kind.WEATHER, url -> { throw new IOException("offline"); }, TODAY);
        ChartHistory.Part saved = offline.next(until);
        check(saved.times.length == recent.times.length && near(saved.columns[ChartHistory.PRESSURE][0], 1013.4) && saved.columns[ChartHistory.CLOUD + 1] != null, "read back without internet");
        check(offline.next(until).daily, "older parts too");
        ChartHistory stale = history(folder, ChartHistory.Kind.WEATHER, url -> { throw new IOException("offline"); }, TODAY.plusDays(3));
        check(stale.next(until + 20 * DAY) != null, "an old copy is better than nothing");
        int before = urls.size();
        history(folder, ChartHistory.Kind.WEATHER, source, TODAY).next(until + 20 * DAY);
        check(urls.size() == before + 1, "an old copy is refreshed");

        ChartHistory.Part change = new ChartHistory.Part(true, DAY, new long[]{0, 23 * H, 47 * H, 72 * H}, new double[0][]);
        check(change.ends()[0] == 23 * H && change.ends()[2] == 72 * H && change.ends()[3] == 96 * H, "days of a clock change touch");
        File closed = Files.createTempDirectory("chart-history").toFile();
        ChartHistory[] stopped = {null};
        stopped[0] = history(closed, ChartHistory.Kind.WEATHER, url -> { stopped[0].cancel(); return hourly(until); }, TODAY);
        check(stopped[0].next(until) == null && closed.list().length == 0, "nothing kept after the chart is closed");
        check(stopped[0].next(until) == null, "and nothing more asked for");

        File empty = Files.createTempDirectory("chart-history").toFile();
        boolean[] broken = {true};
        ChartHistory retry = history(empty, ChartHistory.Kind.WEATHER, url -> broken[0] ? "<html>" : hourly(until), TODAY);
        boolean failed = false;
        try { retry.next(until); } catch (IOException expected) { failed = true; }
        String[] left = empty.list();
        check(failed && !retry.finished() && (left == null || left.length == 0), "a broken answer is not kept");
        broken[0] = false;
        check(retry.next(until) != null, "and is asked for again");
        for (File file : empty.listFiles()) Files.write(file.toPath(), new byte[]{0, 0, 0, 1, 1});
        check(history(empty, ChartHistory.Kind.WEATHER, url -> hourly(until), TODAY).next(until) != null, "a damaged file is replaced");
    }

    private static void others() throws Exception {
        File folder = Files.createTempDirectory("chart-history").toFile();
        List<String> urls = new ArrayList<>();
        ChartHistory kp = history(folder, ChartHistory.Kind.KP, url -> { urls.add(url); return kp(); }, TODAY);
        ChartHistory.Part recent = kp.next(0);
        check(!recent.daily && recent.ends()[0] - recent.times[0] == 3 * H && recent.columns[0][1] == 4, "Kp in 3-hour blocks");
        check(Double.isNaN(recent.columns[0][2]), "a missing Kp of -1 is unknown");
        ChartHistory.Part older = kp.next(0);
        check(older.daily && older.times.length == 2 && older.columns[0][0] == 3 && older.columns[1][0] == 2 && older.columns[2][0] == 4, "older Kp by days");
        check(urls.get(0).startsWith("https://kp.gfz.de/") && !urls.get(0).contains("56."), "Kp needs no place");

        ChartHistory sea = history(folder, ChartHistory.Kind.SEA, url -> {
            urls.add(url);
            return "{\"hourly\":{\"time\":[1000,4600],\"sea_level_height_msl\":[0.1,null]}}";
        }, TODAY);
        check(sea.next(0) != null && sea.finished() && urls.get(urls.size() - 1).contains("start_date=2025-11-08"), "sea level only since its first day");
        check(sea.next(0) == null, "nothing before it");

        ChartHistory river = history(folder, ChartHistory.Kind.RIVER, url -> riverBody(url, LocalDate.of(1997, 1, 1)), TODAY);
        int parts = 0;
        LocalDate first = null;
        for (ChartHistory.Part part; (part = river.next(0)) != null; parts++) {
            ChartData data = ChartData.points(part.times, part.columns[0], null, null).trimmed();
            first = Instant.ofEpochMilli(data.times[0]).atZone(ZoneOffset.UTC).toLocalDate();
        }
        check(parts == 4 && LocalDate.of(1997, 1, 1).equals(first), "river stops where its values begin");
        ChartHistory dry = history(Files.createTempDirectory("chart-history").toFile(), ChartHistory.Kind.RIVER,
                url -> riverBody(url, LocalDate.of(2099, 1, 1)), TODAY);
        check(dry.next(0) == null && dry.finished(), "a place without values");
    }

    /** A pinch reports a step about every 16 ms and each one wants earlier years, as the chart does it. */
    private static void pauses() throws Exception {
        int[] asked = {0};
        boolean[] works = {false};
        Exception[] failure = {new ChartHistory.BusyException()};
        File folder = Files.createTempDirectory("chart-pause").toFile();
        ChartHistory history = history(folder, ChartHistory.Kind.WEATHER, url -> {
            asked[0]++;
            if (!works[0]) throw (IOException) failure[0];
            return hourly(TODAY.atStartOfDay(RIGA).toInstant().toEpochMilli());
        }, TODAY);
        ChartRequests requests = new ChartRequests();
        long now = 1_000;
        pinch(history, requests, now, now + 59_900);
        check(asked[0] == 1, "one request a minute after a refusal, not one for each step: " + asked[0]);
        pinch(history, requests, now + ChartRequests.BUSY_PAUSE, now + ChartRequests.BUSY_PAUSE + 1_000);
        check(asked[0] == 2, "asked again when the minute is over");
        now += 2 * ChartRequests.BUSY_PAUSE;
        failure[0] = new IOException("no connection");
        pinch(history, requests, now, now + 4_900);
        check(asked[0] == 3, "one request in five seconds without a connection");
        works[0] = true;
        now += ChartRequests.ERROR_PAUSE;
        check(requests.start(now) && !requests.start(now + 90_000), "never two at a time, however long the first takes");
        check(history.next(0) != null && asked[0] == 4, "the same part loads after the pause");
        requests.done(now + 90_000, null);
        check(requests.start(now + 90_000), "no pause after a success");
        check(!requests.closed() && requests.close() && requests.closed(), "closing tells that a request is running");
        requests.done(now + 90_001, null);
        check(!requests.start(now + 900_000) && !requests.close(), "a closed chart asks for nothing");
    }

    private static void pinch(ChartHistory history, ChartRequests requests, long from, long to) {
        for (long now = from; now <= to; now += 16) {
            if (!requests.start(now)) continue;
            Exception failure = null;
            try {
                history.next(0);
            } catch (IOException error) {
                failure = error;
            }
            requests.done(now, failure);
        }
    }

    private static ChartHistory history(File folder, ChartHistory.Kind kind, ChartHistory.Source source, LocalDate today) {
        return new ChartHistory(folder, kind, 56.9496, 24.1052, RIGA, today, source);
    }

    private static String hourly(long until) {
        long last = until / 1000;
        return "{\"hourly\":{\"time\":[1672524000,1672527600," + last + "],\"temperature_2m\":[1.5,null,2],\"pressure_msl\":[1013.4,1013,1012],"
                + "\"wind_speed_10m\":[5,6,7],\"wind_gusts_10m\":[9,9,9],\"cloud_cover\":[50,60,70],\"precipitation\":[0,0.25,0]}}";
    }

    private static String daily(String url) {
        String from = url.substring(url.indexOf("start_date=") + 11).substring(0, 10);
        return "{\"daily\":{\"time\":[\"" + from + "\"],\"temperature_2m_mean\":[-2.7],\"temperature_2m_min\":[-3.5],\"temperature_2m_max\":[-1.5],"
                + "\"precipitation_sum\":[2]}}";
    }

    private static String kp() {
        return "{\"datetime\":[\"2022-01-01T00:00:00Z\",\"2022-01-01T03:00:00Z\",\"2022-01-01T06:00:00Z\",\"2022-01-02T00:00:00Z\"],\"Kp\":[2,4,-1,5]}";
    }

    private static String riverBody(String url, LocalDate begins) {
        LocalDate from = LocalDate.parse(url.substring(url.indexOf("start_date=") + 11).substring(0, 10));
        LocalDate to = LocalDate.parse(url.substring(url.indexOf("end_date=") + 9).substring(0, 10));
        StringBuilder time = new StringBuilder(), values = new StringBuilder();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            time.append(time.length() == 0 ? "\"" : ",\"").append(day).append('"');
            values.append(values.length() == 0 ? "" : ",").append(day.isBefore(begins) ? "null" : "12.5");
        }
        return "{\"daily\":{\"time\":[" + time + "],\"river_discharge\":[" + values + "]}}";
    }

    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-3; }

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }
}
