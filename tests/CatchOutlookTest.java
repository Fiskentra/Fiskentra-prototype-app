package com.fiskentra.app.weather;

import com.fiskentra.app.model.BiteScores;
import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.MarineForecast;
import com.fiskentra.app.model.TripBiteScores;
import com.fiskentra.app.model.WeatherForecast;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class CatchOutlookTest {
    private static final long HOUR = 3_600_000L;
    private static final long START = Instant.parse("2026-12-01T00:00:00Z").toEpochMilli();
    /** The forecast is downloaded on 4 December at 12:00 UTC. */
    private static final long FETCHED = START + 84 * HOUR;
    private static int checks;

    public static void main(String[] args) {
        WeatherForecast inland = forecast(null);
        long dusk = START + 87 * HOUR + 20 * 60_000L; // 4 December, 15:20 UTC
        BiteScores scores = CatchOutlook.at(inland, 53, -1, dusk, null);
        check(scores != null && scores.scores.size() == FishingAdvisor.SPECIES.length, "every fish is scored");
        check(scores.forecastAt == FETCHED && scores.rules == BiteOutlook.RULES, "the forecast time and rules are kept");
        WaterTemperature[] estimates = WaterTemperature.estimates(inland.hours);
        for (String species : FishingAdvisor.SPECIES) {
            check(scores.of(species) == BiteOutlook.forForecast(species, inland, null, estimates).get(87).score,
                    species + " gets the score the forecast page shows");
        }
        check(scores.of("pike ") == scores.of("Pike") && scores.of("Dragon") == -1 && scores.of(null) == -1, "lookup by name");

        // Right place and time only.
        check(CatchOutlook.at(null, 53, -1, dusk, null) == null, "no forecast");
        check(CatchOutlook.at(inland, 53.05, -1, dusk, null) != null && CatchOutlook.at(inland, 53.2, -1, dusk, null) == null, "10 km around the forecast");
        check(CatchOutlook.at(inland, Double.NaN, Double.NaN, dusk, null) == null, "a catch without a position");
        check(CatchOutlook.at(inland, 53, -1, FETCHED - 23 * HOUR, null) != null
                && CatchOutlook.at(inland, 53, -1, FETCHED + 23 * HOUR, null) != null, "a day before and after the download");
        check(CatchOutlook.at(inland, 53, -1, FETCHED - 25 * HOUR, null) == null
                && CatchOutlook.at(inland, 53, -1, FETCHED + 25 * HOUR, null) == null, "not longer");

        // The angler's reading changes the result like on the page.
        check(CatchOutlook.at(inland, 53, -1, dusk, WaterTemperature.measured(22)).of("Trout") < scores.of("Trout"), "own water temperature counts");

        // Tide fish are left out when the sea data does not reach the catch; other fish are not.
        WeatherForecast coast = forecast(tide());
        check(CatchOutlook.at(coast, 53, -1, dusk, null).of("Sea trout") >= 0, "tide fish within the sea data");
        BiteScores early = CatchOutlook.at(coast, 53, -1, FETCHED - 20 * HOUR, null);
        check(early.of("Sea trout") == -1 && early.of("European flounder") == -1 && early.of("Pike") >= 0, "tide fish before the sea data");
        trips(inland, coast);
        System.out.println("CatchOutlook: " + checks + " checks passed");
    }

    /** A trip keeps what a catch would have got in each of its hours. */
    private static void trips(WeatherForecast inland, WeatherForecast coast) {
        TripOutlook.Readings none = (latitude, longitude, millis) -> null;
        List<double[]> here = java.util.Collections.singletonList(new double[]{53, -1, START + 80 * HOUR});
        long start = START + 84 * HOUR + HOUR / 2, end = START + 89 * HOUR + HOUR / 4;
        TripBiteScores trip = TripOutlook.of(inland, here, start, end, none, "Pike");
        check(trip.hours == 6 && trip.from == START + 84 * HOUR && trip.forecastAt == FETCHED && trip.rules == BiteOutlook.RULES, "every started hour is kept");
        for (String species : FishingAdvisor.SPECIES)
            for (int hour = 0; hour < 6; hour++)
                check(trip.of(species, hour) == CatchOutlook.at(inland, 53, -1, START + (84 + hour) * HOUR + 60_000L, null).of(species),
                        species + " has the score of a catch in hour " + hour);
        check(trip.of("Pike", 6) == -1 && trip.of("Pike", -1) == -1 && trip.of("Dragon", 0) == -1, "nothing outside the trip");
        int low = 5, high = 0;
        for (int hour = 0; hour < 6; hour++) { low = Math.min(low, trip.of("Pike", hour)); high = Math.max(high, trip.of("Pike", hour)); }
        check(trip.forecastFish.equals("Pike") && trip.range("pike").equals((low == high ? "" + low : low + "–" + high) + "/5"), "range of the trip");
        check(trip.range("Dragon").isEmpty(), "no range for an unknown fish");
        check(TripOutlook.of(inland, here, START + 85 * HOUR, START + 86 * HOUR, none, "Pike").hours == 1, "an hour that only touches the end is left out");

        // The place of each hour counts: the boat leaves the 10 km around the forecast after two hours.
        List<double[]> away = java.util.Arrays.asList(new double[]{53, -1, start}, new double[]{53.5, -1, START + 86 * HOUR});
        check(TripOutlook.of(inland, away, start, end, none, "Pike").hours == 2, "hours far from the forecast are not scored");
        List<double[]> back = java.util.Arrays.asList(new double[]{53, -1, start}, new double[]{53.5, -1, START + 86 * HOUR},
                new double[]{53, -1, START + 88 * HOUR});
        TripBiteScores gap = TripOutlook.of(inland, back, start, end, none, "Pike");
        check(gap.hours == 6 && gap.of("Pike", 1) >= 0 && gap.of("Pike", 2) == -1 && gap.of("Pike", 3) == -1 && gap.of("Pike", 4) >= 0, "a gap stays unknown");

        check(TripOutlook.of(null, here, start, end, none, "Pike") == null, "no forecast");
        check(TripOutlook.of(inland, java.util.Collections.emptyList(), start, end, none, "Pike") == null, "no position");
        check(TripOutlook.of(inland, here, start, start, none, "Pike") == null, "no duration");
        check(TripOutlook.of(inland, here, FETCHED + 30 * HOUR, FETCHED + 33 * HOUR, none, "Pike") == null, "a forecast older than a day");
        check(TripOutlook.of(inland, here, FETCHED + 22 * HOUR, FETCHED + 27 * HOUR, none, "Pike").hours == 2, "only the hours within a day of the forecast");
        TripBiteScores night = TripOutlook.of(inland, here, START + 94 * HOUR, START + 98 * HOUR, none, "Pike");
        check(night.hours == 4 && night.of("Pike", 2) == CatchOutlook.at(inland, 53, -1, START + 96 * HOUR, null).of("Pike"), "a trip over midnight");
        check(TripOutlook.of(inland, here, start, start + 30_000L, none, "Pike").hours == 1, "a very short trip");
        TripBiteScores week = TripOutlook.of(inland, here, START, START + 167 * HOUR, none, "Pike");
        check(week.hours <= 49 && week.from >= FETCHED - 25 * HOUR, "a week-long trip keeps only the hours near the forecast");
        try { check(week.toJson().toString().length() < 4_000, "and stays small"); }
        catch (Exception error) { throw new AssertionError(error); }
        TripOutlook.Readings warm = (latitude, longitude, millis) -> millis < START + 86 * HOUR ? null : WaterTemperature.measured(22);
        TripBiteScores measured = TripOutlook.of(inland, here, start, end, warm, "Trout");
        check(measured.of("Trout", 0) == trip.of("Trout", 0) && measured.of("Trout", 3) < trip.of("Trout", 3), "own water temperature counts from its time");
        TripBiteScores sea = TripOutlook.of(coast, here, START + 72 * HOUR, START + 76 * HOUR, none, "Sea trout");
        check(sea.of("Sea trout", 0) == -1 && sea.of("Sea trout", 3) >= 0 && sea.of("Pike", 0) >= 0, "tide fish start with the sea data");
    }

    private static WeatherForecast forecast(MarineForecast marine) {
        List<ForecastHour> hours = new ArrayList<>();
        for (int h = 0; h < 168; h++) hours.add(new ForecastHour(START + h * HOUR, 12, 8, 3, 10, 1020 - h % 5));
        List<ForecastDay> days = new ArrayList<>();
        for (int d = 1; d <= 7; d++) days.add(new ForecastDay("2026-12-0" + d, 3, 8, 14, 0, 0, 15, 225,
                "2026-12-0" + d + "T08:00", "2026-12-0" + d + "T15:45"));
        return new WeatherForecast(FETCHED, 53, -1, "UTC", null, days, hours, marine);
    }

    /** Sea data from 10 hours before the download. */
    private static MarineForecast tide() {
        List<MarineForecast.Hour> hours = new ArrayList<>();
        for (int h = 74; h < 168; h++) hours.add(new MarineForecast.Hour(START + h * HOUR, 8, -Math.cos(Math.PI * h / 6), 0.4));
        return new MarineForecast(53, -1, 2, hours);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
