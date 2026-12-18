package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public final class WaterTemperatureTest {
    private static final long HOUR = 3_600_000L;
    private static final long START = 1_796_000_000_000L - 1_796_000_000_000L % HOUR;
    private static int checks;

    public static void main(String[] args) {
        List<ForecastHour> hours = new ArrayList<>();
        for (int i = 0; i < 14 * 24; i++) hours.add(hour(START + i * HOUR, i < 7 * 24 ? 2 : 12));

        check(WaterTemperature.estimate(hours, START + 10 * HOUR) == null, "too few hours for an estimate");
        WaterTemperature week = WaterTemperature.estimate(hours, START + (7 * 24 - 1) * HOUR);
        check(week != null && week.celsius == 2 && !week.measured, "7-day mean air temperature");
        WaterTemperature later = WaterTemperature.estimate(hours, START + (7 * 24 + 83) * HOUR);
        check(later != null && Math.abs(later.celsius - 2 - 10 * 84 / 168d) < 1e-9, "window slides with time");
        List<ForecastHour> frost = new ArrayList<>();
        for (int i = 0; i < 100; i++) frost.add(hour(START + i * HOUR, -6));
        check(WaterTemperature.estimate(frost, START + 99 * HOUR).celsius == 0, "liquid water is not below 0 °C");

        WaterTemperature[] all = WaterTemperature.estimates(hours);
        check(all.length == hours.size() && all[10] == null, "aligned estimates start empty");
        for (int i = 0; i < hours.size(); i += 7) {
            WaterTemperature direct = WaterTemperature.estimate(hours, hours.get(i).timeMillis);
            check(direct == null ? all[i] == null : all[i] != null && Math.abs(all[i].celsius - direct.celsius) < 1e-9,
                    "sliding estimates match direct ones at hour " + i);
        }
        List<ForecastHour> gaps = new ArrayList<>(hours);
        gaps.set(200, null);
        gaps.set(201, hour(START + 201 * HOUR, Double.NaN));
        WaterTemperature[] withGaps = WaterTemperature.estimates(gaps);
        check(withGaps[200] == null && withGaps[250] != null, "missing hours and values are skipped");

        long now = START + 10 * 24 * HOUR;
        check(WaterTemperature.readingApplies(now - HOUR, 60.67, 17.14, now, 60.70, 17.20), "recent nearby reading");
        check(!WaterTemperature.readingApplies(now - 4 * 24 * HOUR, 60.67, 17.14, now, 60.67, 17.14), "old reading");
        check(!WaterTemperature.readingApplies(now - HOUR, 60.67, 17.14, now, 59.33, 18.07), "reading from another lake");
        check(!WaterTemperature.readingApplies(now + HOUR, 60.67, 17.14, now, 60.67, 17.14), "reading from the future");
        check(Math.abs(WaterTemperature.distanceKm(52.52, 13.405, 48.8566, 2.3522) - 878) < 10, "Berlin–Paris distance");

        // Cold water lowers carp most, tench by one point, and leaves bream and pike alone.
        ZoneId zone = ZoneId.of("Europe/Berlin");
        List<ForecastDay> days = List.of(new ForecastDay("2026-12-04", 3, 0, 6, 0, 0, 15, 225,
                "2026-12-04T08:05", "2026-12-04T15:46"));
        ForecastHour noon = new ForecastHour(java.time.LocalDateTime.parse("2026-12-04T12:00")
                .atZone(zone).toInstant().toEpochMilli(), 2, 8, 3, 0, 1020);
        ForecastHour night = new ForecastHour(java.time.LocalDateTime.parse("2026-12-04T22:00")
                .atZone(zone).toInstant().toEpochMilli(), 2, 8, 3, 0, 1020);
        int carpWarm = score("Carp", night, days, zone, WaterTemperature.measured(20));
        check(score("Carp", night, days, zone, WaterTemperature.measured(4)) == carpWarm - 2, "carp below 8 °C");
        check(score("Carp", night, days, zone, WaterTemperature.measured(12)) == carpWarm - 1, "carp below 15 °C");
        check(score("Carp", night, days, zone, null) == carpWarm, "unknown water changes nothing");
        check(score("Tench", night, days, zone, WaterTemperature.measured(4))
                == score("Tench", night, days, zone, WaterTemperature.measured(20)) - 1, "tench in cold water");
        check(score("Common bream", night, days, zone, WaterTemperature.measured(2))
                == score("Common bream", night, days, zone, WaterTemperature.measured(20)), "bream stays active");
        check(score("Pike", night, days, zone, WaterTemperature.measured(2))
                == score("Pike", night, days, zone, null), "pike has no cold-water cut");
        BiteOutlook estimated = BiteOutlook.forHour("Carp", night, null, days, zone,
                WaterTemperature.estimate(frost, START + 99 * HOUR));
        check(estimated.reasons.contains("Water below 8 °C (estimated): carp practically stop feeding"),
                "reason says the water temperature is estimated");
        // Warm water: salmon and trout from 18 °C, more from 20 °C; pike from 21 °C; cod from 15 °C.
        for (String fish : new String[]{"Trout", "Sea trout", "Atlantic salmon"}) {
            int cool = score(fish, night, days, zone, WaterTemperature.measured(17.9));
            check(cool == score(fish, night, days, zone, null), fish + " below 18 °C");
            check(score(fish, night, days, zone, WaterTemperature.measured(18)) == cool - 1, fish + " at 18 °C");
            check(score(fish, night, days, zone, WaterTemperature.measured(20)) == Math.max(0, cool - 2), fish + " at 20 °C");
            check(score(fish, night, days, zone, WaterTemperature.seaSurface(20)) == Math.max(0, cool - 2), fish + " in a 20 °C sea");
        }
        List<ForecastHour> heat = new ArrayList<>();
        for (int i = 0; i < 100; i++) heat.add(hour(START + i * HOUR, 24));
        WaterTemperature guess = WaterTemperature.estimate(heat, START + 99 * HOUR);
        check(guess.celsius > 20 && score("Trout", night, days, zone, guess) == score("Trout", night, days, zone, null) - 1,
                "an estimate takes one point at most");
        int pike = score("Pike", night, days, zone, null), cod = score("Atlantic cod", night, days, zone, null);
        check(score("Pike", night, days, zone, WaterTemperature.measured(20.9)) == pike
                && score("Pike", night, days, zone, WaterTemperature.measured(21)) == pike - 1, "pike from 21 °C");
        check(score("Atlantic cod", night, days, zone, WaterTemperature.seaSurface(14.9)) == cod
                && score("Atlantic cod", night, days, zone, WaterTemperature.seaSurface(15)) == cod - 1, "cod from 15 °C");
        // Grayling from 18 and 22 °C, burbot from 18 and 23 °C; an estimate takes one point at most.
        for (String fish : new String[]{"European grayling", "Burbot"}) {
            ForecastHour hour = fish.equals("Burbot") ? night : noon;
            double second = fish.equals("Burbot") ? 23 : 22;
            int cool = score(fish, hour, days, zone, null);
            check(cool >= 3 && score(fish, hour, days, zone, WaterTemperature.measured(17.9)) == cool, fish + " below 18 °C");
            check(score(fish, hour, days, zone, WaterTemperature.measured(18)) == cool - 1, fish + " from 18 °C");
            check(score(fish, hour, days, zone, WaterTemperature.measured(second - 0.1)) == cool - 1
                    && score(fish, hour, days, zone, WaterTemperature.measured(second)) == cool - 2, fish + " second step");
            check(score(fish, hour, days, zone, guess) == cool - 1, fish + " with an estimate");
        }
        // Mackerel: one point below 8 °C, away from the coast below 6 °C unless that is only an estimate.
        ForecastHour dusk = new ForecastHour(java.time.LocalDateTime.parse("2026-12-04T15:00")
                .atZone(zone).toInstant().toEpochMilli(), 2, 8, 3, 0, 1020);
        int mackerel = score("Atlantic mackerel", dusk, days, zone, WaterTemperature.seaSurface(8));
        check(mackerel == score("Atlantic mackerel", dusk, days, zone, null) && mackerel == 4, "mackerel at 8 °C");
        check(score("Atlantic mackerel", dusk, days, zone, WaterTemperature.seaSurface(7.9)) == mackerel - 1
                && score("Atlantic mackerel", dusk, days, zone, WaterTemperature.seaSurface(6)) == mackerel - 1, "mackerel below 8 °C");
        check(score("Atlantic mackerel", dusk, days, zone, WaterTemperature.seaSurface(5.9)) == 1, "mackerel below 6 °C");
        check(score("Atlantic mackerel", dusk, days, zone, WaterTemperature.estimate(frost, START + 99 * HOUR)) == mackerel - 1,
                "an estimate never sends mackerel away");
        for (String fish : new String[]{"European seabass", "Atlantic herring", "Garfish", "European plaice", "European flounder",
                "Common dab", "Turbot", "Pollack", "Atlantic cod", "Sea trout"})
            check(score(fish, dusk, days, zone, WaterTemperature.seaSurface(3)) == score(fish, dusk, days, zone, null),
                    fish + " has no cold limit");
        garfish();
        for (String fish : FishingAdvisor.SPECIES) {
            boolean lower = score(fish, night, days, zone, WaterTemperature.measured(25))
                    < score(fish, night, days, zone, null);
            check(lower == BiteOutlook.usesWarmWater(fish), fish + " loses points in warm water only with a limit");
        }
        System.out.println("WaterTemperature: " + checks + " checks passed");
    }

    /** Garfish are away from Denmark and the Baltic from December to March, and nowhere else by this rule. */
    private static void garfish() {
        check(garfish("2026-11-30", 56.95, 24.1) == 4 && garfish("2026-12-01", 56.95, 24.1) == 1, "they are gone by December");
        check(garfish("2026-03-31", 55.7, 12.6) == 1 && garfish("2026-04-01", 55.7, 12.6) == 4, "and back in April");
        check(garfish("2026-01-15", 50.4, -4.1) == 4 && garfish("2026-01-15", 41.0, 29.0) == 4, "no season in England or Turkey");
        check(garfish("2026-01-15", Double.NaN, Double.NaN) == 4, "no season without a place");
    }

    private static int garfish(String date, double latitude, double longitude) {
        ZoneId zone = ZoneId.of("Europe/Copenhagen");
        List<ForecastDay> days = List.of(new ForecastDay(date, 3, 0, 6, 0, 0, 15, 225, date + "T08:05", date + "T15:46"));
        ForecastHour noon = new ForecastHour(java.time.LocalDateTime.parse(date + "T12:00").atZone(zone).toInstant().toEpochMilli(), 5, 8, 3, 0, 1020);
        return BiteOutlook.forHours("Garfish", List.of(noon), days, zone, null, null, null, null, latitude, longitude).get(0).score;
    }

    private static int score(String species, ForecastHour hour, List<ForecastDay> days, ZoneId zone,
            WaterTemperature water) {
        return BiteOutlook.forHour(species, hour, null, days, zone, water).score;
    }

    private static ForecastHour hour(long time, double temperature) {
        return new ForecastHour(time, temperature, 10, 3, 0, 1015);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
