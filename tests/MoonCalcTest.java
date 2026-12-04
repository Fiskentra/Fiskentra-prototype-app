package com.fiskentra.app.weather;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public final class MoonCalcTest {
    private static final long HOUR = 3_600_000L;
    private static int checks;

    public static void main(String[] args) {
        // Eclipses pin the phase: total solar eclipse at new moon, total lunar eclipses at full moon.
        long newMoon = millis("2024-04-08T18:21:00Z");
        long fullMoon = millis("2024-04-23T23:49:00Z");
        long eclipseFull = millis("2025-03-14T06:55:00Z");
        long foundNew = MoonCalc.nextPhase(millis("2024-04-01T00:00:00Z"), 0);
        long foundFull = MoonCalc.nextPhase(millis("2024-04-10T00:00:00Z"), 0.5);
        check(Math.abs(foundNew - newMoon) < HOUR, "new moon of 8 Apr 2024 (" + Instant.ofEpochMilli(foundNew) + ")");
        check(Math.abs(foundFull - fullMoon) < HOUR, "full moon of 23 Apr 2024 (" + Instant.ofEpochMilli(foundFull) + ")");
        check(Math.abs(MoonCalc.nextPhase(millis("2025-03-01T00:00:00Z"), 0.5) - eclipseFull) < HOUR,
                "full moon of 14 Mar 2025");
        check(MoonCalc.illumination(newMoon) < 0.01, "dark at new moon");
        check(MoonCalc.illumination(fullMoon) > 0.99, "fully lit at full moon");
        check(MoonCalc.phaseName(MoonCalc.phase(newMoon)).equals("New moon"), "new moon name");
        check(MoonCalc.phaseName(MoonCalc.phase(fullMoon)).equals("Full moon"), "full moon name");
        check(MoonCalc.phaseName(MoonCalc.phase(newMoon + 4 * 24 * HOUR)).equals("Waxing crescent"), "waxing crescent");
        check(MoonCalc.phaseName(MoonCalc.phase(fullMoon + 4 * 24 * HOUR)).equals("Waning gibbous"), "waning gibbous");
        check(MoonCalc.phaseName(0.25).equals("First quarter") && MoonCalc.phaseName(0.75).equals("Last quarter"),
                "quarter names");
        check(MoonCalc.cycleDay(newMoon + HOUR) == 1, "cycle starts on day 1");
        check(MoonCalc.cycleDay(fullMoon) >= 15 && MoonCalc.cycleDay(fullMoon) <= 16, "full moon is mid-cycle");
        for (long t = newMoon; t < newMoon + 60 * 24 * HOUR; t += 7 * HOUR) {
            double p = MoonCalc.phase(t);
            int day = MoonCalc.cycleDay(t);
            check(p >= 0 && p < 1 && day >= 1 && day <= 30, "phase and day stay in range");
        }

        // A full moon rises near sunset and sets near sunrise (Berlin, sunset ~20:15, sunrise ~05:50 CEST).
        ZoneId berlin = ZoneId.of("Europe/Berlin");
        long[] full = MoonCalc.riseSet(LocalDate.parse("2024-04-23"), berlin, 52.52, 13.405);
        check(full[0] > 0 && Math.abs(full[0] - local("2024-04-23T20:15", berlin)) < 2 * HOUR,
                "full moon rises around sunset (" + Instant.ofEpochMilli(full[0]).atZone(berlin) + ")");
        check(full[1] > 0 && Math.abs(full[1] - local("2024-04-23T05:50", berlin)) < 2 * HOUR,
                "full moon sets around sunrise (" + Instant.ofEpochMilli(full[1]).atZone(berlin) + ")");
        long[] dark = MoonCalc.riseSet(LocalDate.parse("2024-04-08"), berlin, 52.52, 13.405);
        check(dark[0] > 0 && Math.abs(dark[0] - local("2024-04-08T06:30", berlin)) < 2 * HOUR,
                "new moon rises around sunrise (" + Instant.ofEpochMilli(dark[0]).atZone(berlin) + ")");
        check(Math.abs(MoonCalc.altitude(full[0], 52.52, 13.405) - 0.133) < 0.2, "rise time is on the horizon");

        // The Moon rises about 50 minutes later each day, so roughly one day per cycle has no rise.
        int rises = 0, sets = 0;
        LocalDate day = LocalDate.parse("2024-04-01");
        for (int i = 0; i < 30; i++) {
            long[] times = MoonCalc.riseSet(day.plusDays(i), berlin, 52.52, 13.405);
            if (times[0] > 0) rises++;
            if (times[1] > 0) sets++;
        }
        check(rises >= 28 && rises <= 30 && sets >= 28 && sets <= 30, "about one day a cycle without a rise or set");
        long[] polar = MoonCalc.riseSet(LocalDate.parse("2024-04-23"), ZoneId.of("UTC"), 89.9, 0);
        check(polar.length == 2, "polar days return a result without failing");
        System.out.println("MoonCalc: " + checks + " checks passed");
    }

    private static long millis(String instant) {
        return Instant.parse(instant).toEpochMilli();
    }

    private static long local(String time, ZoneId zone) {
        return ZonedDateTime.of(java.time.LocalDateTime.parse(time), zone).toInstant().toEpochMilli();
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
