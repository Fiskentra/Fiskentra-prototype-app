package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.MarineForecast;
import com.fiskentra.app.model.RiverForecast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class WaterMovementTest {
    private static final long HOUR = 3_600_000L;
    private static final long START = Instant.parse("2026-12-04T00:00:00Z").toEpochMilli();
    private static final LocalDate DEC_4 = LocalDate.of(2026, 12, 4);
    private static int checks;

    public static void main(String[] args) {
        // A 12 h cycle with low water at 0, 12, 24… and high water at 6, 18, 30…
        MarineForecast tide = tide(1.0);

        // Flounder: the hours within 2 h of high water.
        check(hours("European flounder", tide, null).equals(List.of(16, 17, 18, 19)), "flounder near high water");
        // Sea trout: the incoming tide only.
        check(hours("Sea trout", tide, null).equals(List.of(12, 13, 14, 15, 16, 17)), "sea trout on the flood tide");
        check(hours("Sea trout", tide(0.1), null).isEmpty() && hours("European flounder", tide(0.1), null).isEmpty(),
                "a weak 20 cm swing is not a tide");
        check(hours("Sea trout", tide(0.16), null).size() == 6, "a 32 cm swing is");
        // Surge is not a tide: 60 cm over 36 h, and one fast 40 cm swing among weak ones.
        check(hours("Sea trout", sea(0.3, 72), null).isEmpty() && hours("European flounder", sea(0.3, 72), null).isEmpty(),
                "slow swings are surge, not a tide");
        List<MarineForecast.Hour> oneJump = new ArrayList<>(tide(0.08).hours);
        for (int i = 0; i < oneJump.size(); i++) {
            MarineForecast.Hour hour = oneJump.get(i);
            if (hour.timeMillis == START + 18 * HOUR)
                oneJump.set(i, new MarineForecast.Hour(hour.timeMillis, 8, 0.4, 0.4));
        }
        MarineForecast jump = new MarineForecast(57, 24, 3, oneJump);
        check(hours("Sea trout", jump, null).isEmpty() && hours("European flounder", jump, null).isEmpty(),
                "one big swing does not make a tide");
        check(WaterMovement.hasTide(tide) && !WaterMovement.hasTide(jump) && !WaterMovement.hasTide(null), "tide presence");
        check(hours("Sea trout", null, null).isEmpty(), "no sea data changes nothing");
        check(hours("European seabass", tide, rising()).isEmpty() && hours("Pike", tide, rising()).isEmpty(),
                "fish without a tide or river cue are left alone");
        check(WaterMovement.of("Sea trout", tide, null).reason(START + 500 * HOUR) == null, "outside the sea data");

        // Salmon: the whole day of a clear rise.
        check(hours("Atlantic salmon", tide, rising()).size() == 12, "salmon when the river rises");
        check(hours("Atlantic salmon", null, river(100, 100, 105, 110)).isEmpty(), "a 10% rise is too small");
        check(hours("Atlantic salmon", null, river(100, 180, 170, 130)).isEmpty(), "falling again after the peak");
        check(hours("Atlantic salmon", null, river(200, 150, 120, 100)).isEmpty(), "a falling river");
        check(hours("Atlantic salmon", null, null).isEmpty(), "no river data changes nothing");
        check(hours("Sea trout", null, rising()).isEmpty(), "sea trout do not use the river");

        // In the score: exactly one point more with a reason, the same score otherwise.
        List<ForecastHour> forecast = new ArrayList<>();
        for (int h = 0; h < 24; h++) forecast.add(new ForecastHour(START + h * HOUR, 8, 8, 3, 10, 1020));
        ZoneId zone = ZoneOffset.UTC;
        for (String species : FishingAdvisor.SPECIES) {
            List<BiteOutlook> plain = BiteOutlook.forHours(species, forecast, Collections.emptyList(), zone);
            List<BiteOutlook> moving = BiteOutlook.forHours(species, forecast, Collections.emptyList(), zone,
                    null, null, tide, rising());
            WaterMovement movement = WaterMovement.of(species, tide, rising());
            boolean same = true;
            for (int h = 0; h < 24; h++) {
                String reason = movement.reason(START + h * HOUR);
                int extra = moving.get(h).score - plain.get(h).score;
                same &= reason == null ? extra == 0 && moving.get(h).reasons.equals(plain.get(h).reasons)
                        : extra == 1 && moving.get(h).reasons.contains(reason);
            }
            check(same, species + " gets a point only with a reason");
        }

        // A thunderstorm still wins.
        List<ForecastHour> storm = List.of(new ForecastHour(START + 14 * HOUR, 8, 8, 95, 10, 1020));
        check(BiteOutlook.forHours("Sea trout", storm, Collections.emptyList(), zone, null, null, tide, null)
                .get(0).score == 0, "thunderstorms stay at 0");
        System.out.println("WaterMovement: " + checks + " checks passed");
    }

    /** Hours of 12:00–23:00 UTC on 4 December that get the extra point. */
    private static List<Integer> hours(String species, MarineForecast marine, RiverForecast river) {
        WaterMovement movement = WaterMovement.of(species, marine, river);
        List<Integer> result = new ArrayList<>();
        for (int h = 12; h < 24; h++) if (movement.reason(START + h * HOUR) != null) result.add(h);
        return result;
    }

    private static MarineForecast tide(double amplitude) {
        return sea(amplitude, 12);
    }

    private static MarineForecast sea(double amplitude, int cycleHours) {
        List<MarineForecast.Hour> hours = new ArrayList<>();
        for (int h = -24; h < 72; h++) {
            hours.add(new MarineForecast.Hour(START + h * HOUR, 8, -amplitude * Math.cos(2 * Math.PI * h / cycleHours), 0.4));
        }
        return new MarineForecast(53, -9, 3, hours);
    }

    private static RiverForecast rising() {
        return river(100, 110, 130, 160);
    }

    /** Discharge on 1, 2, 3 and 4 December. */
    private static RiverForecast river(double... discharge) {
        List<RiverForecast.Day> days = new ArrayList<>();
        for (int i = 0; i < discharge.length; i++)
            days.add(new RiverForecast.Day(DEC_4.minusDays(discharge.length - 1 - i), discharge[i]));
        return new RiverForecast(53, -9, 3, days);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
