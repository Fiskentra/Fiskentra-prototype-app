package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public final class BiteOutlookTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final long HOUR = 3_600_000L;
    private static int checks;

    public static void main(String[] args) {
        List<ForecastDay> days = List.of(new ForecastDay("2026-12-04", 3, 0, 6, 0, 0, 15, 225,
                "2026-12-04T08:05", "2026-12-04T15:46"));

        // Pike is a dusk fish: the hour that spans sunset beats midday.
        int dusk = score("Pike", "2026-12-04T15:00", 1020, 8, 3, days);
        int noon = score("Pike", "2026-12-04T11:00", 1020, 8, 3, days);
        check(dusk == 3 + 1 - 0 && dusk > noon, "pike peaks around sunset (" + dusk + " vs " + noon + ")");
        check(score("Perch", "2026-12-04T11:00", 1020, 8, 3, days) == 4, "perch scores in full daylight");
        check(score("Perch", "2026-12-04T22:00", 1020, 8, 3, days) == 1, "perch scores low in the dark");
        check(score("Carp", "2026-12-04T22:00", 1020, 8, 3, days) == 4, "carp scores well after dark");
        check(score("Chub", "2026-12-04T11:00", 1020, 8, 3, days) == 2, "local-conditions fish get a low neutral timing");

        // Pressure adjustments need an hour exactly three hours earlier.
        check(scoreWithTrend("Pike", 1019, 1020.5, days) == dusk + 1, "steady or easing pressure adds a point");
        check(scoreWithTrend("Pike", 1016, 1020.5, days) == dusk - 1, "fast pressure change removes a point");
        check(scoreWithTrend("Pike", 1022, 1020, days) == dusk, "a moderate rise is neutral");

        check(score("Pike", "2026-12-04T15:00", 1020, 35, 3, days) == dusk - 1, "strong wind lowers the score");
        check(score("Pike", "2026-12-04T15:00", 1020, 50, 3, days) == dusk - 2, "very strong wind lowers it more");
        ForecastHour gusty = new ForecastHour(millis("2026-12-04T15:00"), 2, 20, 3, 10, 1020, 55, 270);
        BiteOutlook gusts = BiteOutlook.forHour("Pike", gusty, null, days, ZONE);
        check(gusts.score == dusk - 1 && gusts.reasons.contains("Strong gusts — take care on open water"),
                "near-gale gusts lower the score");
        ForecastHour gale = new ForecastHour(millis("2026-12-04T15:00"), 2, 50, 3, 10, 1020, 80, 270);
        check(BiteOutlook.forHour("Pike", gale, null, days, ZONE).score == dusk - 2,
                "gusts add nothing when the mean wind already took two points");
        ForecastHour breezy = new ForecastHour(millis("2026-12-04T15:00"), 2, 8, 3, 10, 1020, 30, 270);
        check(BiteOutlook.forHour("Pike", breezy, null, days, ZONE).score == dusk, "moderate gusts change nothing");
        BiteOutlook storm = BiteOutlook.forHour("Pike", hour("2026-12-04T15:00", 1020, 8, 95), null, days, ZONE);
        check(storm.score == 0 && storm.reasons.get(0).contains("Thunderstorm"), "thunderstorms zero the score");
        check(score("Pike", "2026-12-04T15:00", 1020, 8, 65, days) == dusk - 1, "heavy rain lowers the score");

        check(BiteOutlook.forHour("Unknown fish", hour("2026-12-04T15:00", 1020, 8, 3), null, days, ZONE) == null,
                "unknown species has no score");
        check(score("Pike", "2026-12-09T15:00", 1020, 8, 3, days) == 2, "no solar times gives a low neutral timing");
        for (int value = 0; value < 30; value++) {
            int s = score("Carp", "2026-12-04T22:00", 1020, value * 3, value % 2 == 0 ? 3 : 65, days);
            check(s >= 0 && s <= BiteOutlook.MAX, "scores stay in 0..5");
        }

        // forHours lines up with the hour list and uses the 3 h trend.
        List<ForecastHour> hours = new ArrayList<>();
        for (int h = 10; h <= 20; h++) hours.add(hour(String.format("2026-12-04T%02d:00", h), 1020, 8, 3));
        List<BiteOutlook> outlooks = BiteOutlook.forHours("Pike", hours, days, ZONE);
        check(outlooks.size() == hours.size(), "one outlook per hour");
        List<BiteOutlook> best = BiteOutlook.bestWindow(outlooks);
        check(best != null && best.size() == 2, "best window covers the hours around sunset");
        check(best.get(0).timeMillis == millis("2026-12-04T14:00") || best.get(0).timeMillis == millis("2026-12-04T15:00"),
                "best window starts at dusk");
        List<BiteOutlook> low = new ArrayList<>();
        low.add(BiteOutlook.forHour("Perch", hour("2026-12-04T22:00", 1020, 8, 3), null, days, ZONE));
        check(BiteOutlook.bestWindow(low) == null, "no window when nothing scores 3 or more");
        List<BiteOutlook> gap = new ArrayList<>(outlooks);
        gap.set(5, null);
        check(BiteOutlook.bestWindow(gap) != null, "gaps split windows without failing");

        // 3-hour blocks keep the best hour of each block; blocks without data are -1.
        int[] blocks = BiteOutlook.blockScores(outlooks, millis("2026-12-04T09:00"), 5, 3 * HOUR);
        check(java.util.Arrays.equals(blocks, new int[]{2, 4, 5, 3, -1}),
                "block scores " + java.util.Arrays.toString(blocks));
        check(BiteOutlook.blockScores(gap, millis("2026-12-04T15:00"), 1, 3 * HOUR)[0] == 5, "gaps inside a block");
        check(BiteOutlook.blockScores(null, 0, 2, HOUR)[1] == -1, "no outlooks gives empty blocks");
        check(BiteOutlook.blockScores(outlooks, millis("2026-12-05T00:00"), 2, 3 * HOUR)[0] == -1,
                "hours before the start are ignored");
        // Best run of a calendar day, from a start time on; low days are kept for comparison.
        java.time.LocalDate dec4 = java.time.LocalDate.of(2026, 12, 4);
        List<BiteOutlook> day = BiteOutlook.bestOfDay(outlooks, dec4, ZONE, 0);
        check(day.equals(best), "a whole day matches the best window");
        List<BiteOutlook> evening = BiteOutlook.bestOfDay(outlooks, dec4, ZONE, millis("2026-12-04T17:00"));
        check(!evening.isEmpty() && evening.get(0).timeMillis >= millis("2026-12-04T17:00")
                && evening.get(0).score < best.get(0).score, "past hours are left out");
        check(BiteOutlook.bestOfDay(outlooks, dec4.plusDays(1), ZONE, 0).isEmpty(), "a day without hours is empty");
        check(BiteOutlook.bestOfDay(low, dec4, ZONE, 0).size() == 1, "a low day still has its best hour");
        check(BiteOutlook.bestOfDay(gap, dec4, ZONE, 0).get(0).score == best.get(0).score, "gaps inside a day");
        System.out.println("BiteOutlook: " + checks + " checks passed");
    }

    private static int score(String species, String time, double pressure, double wind, int code, List<ForecastDay> days) {
        return BiteOutlook.forHour(species, hour(time, pressure, wind, code), null, days, ZONE).score;
    }

    private static int scoreWithTrend(String species, double pressure, double pressureEarlier, List<ForecastDay> days) {
        return BiteOutlook.forHour(species, hour("2026-12-04T15:00", pressure, 8, 3),
                hour("2026-12-04T12:00", pressureEarlier, 8, 3), days, ZONE).score;
    }

    private static ForecastHour hour(String time, double pressure, double wind, int code) {
        return new ForecastHour(millis(time), 2, wind, code, 10, pressure);
    }

    private static long millis(String time) {
        return LocalDateTime.parse(time).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
