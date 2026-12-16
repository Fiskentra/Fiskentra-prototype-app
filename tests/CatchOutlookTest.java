package com.fiskentra.app.weather;

import com.fiskentra.app.model.BiteScores;
import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.MarineForecast;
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
        System.out.println("CatchOutlook: " + checks + " checks passed");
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
