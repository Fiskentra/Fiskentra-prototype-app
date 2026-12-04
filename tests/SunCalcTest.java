package com.fiskentra.app.weather;

import java.time.Instant;
import java.time.LocalDate;

public final class SunCalcTest {
    private static int checks;

    public static void main(String[] args) {
        // Open-Meteo sunrise/sunset for these places, converted to UTC (minute precision).
        near(LocalDate.of(2026, 12, 4), 52.52, 13.405, "2026-12-04T06:58:00Z", "2026-12-04T14:54:00Z", "Berlin, December");
        near(LocalDate.of(2026, 6, 21), 52.52, 13.405, "2026-06-21T02:42:00Z", "2026-06-21T19:33:00Z", "Berlin, June");
        near(LocalDate.of(2026, 12, 4), 60.17, 24.94, "2026-12-04T07:02:00Z", "2026-12-04T13:18:00Z", "Helsinki, December");
        near(LocalDate.of(2026, 6, 21), 60.17, 24.94, "2026-06-21T00:53:00Z", "2026-06-21T19:50:00Z", "Helsinki, June");
        near(LocalDate.of(2026, 12, 4), 40.71, -74.01, "2026-12-04T12:03:00Z", "2026-12-04T21:28:00Z", "New York");
        near(LocalDate.of(2026, 6, 21), 40.71, -74.01, "2026-06-21T09:25:00Z", "2026-06-22T00:30:00Z", "New York, sunset after UTC midnight");
        near(LocalDate.of(2026, 12, 4), -0.18, -78.47, "2026-12-04T11:00:00Z", "2026-12-04T23:08:00Z", "Quito");
        near(LocalDate.of(2026, 6, 21), -33.92, 18.42, "2026-06-21T05:51:00Z", "2026-06-21T15:44:00Z", "Cape Town, winter");

        SunCalc.Day berlin = SunCalc.day(LocalDate.of(2026, 12, 4), 52.52, 13.405);
        check(berlin.dawn < berlin.sunrise && berlin.sunset < berlin.dusk, "twilight surrounds the day");
        long civil = (berlin.sunrise - berlin.dawn) / 60_000;
        check(civil >= 38 && civil <= 48, "civil dawn in Berlin in December lasts about 43 min, got " + civil);
        check(Math.abs(berlin.daylightMillis() / 60_000 - (7 * 60 + 56)) <= 3, "Berlin day length 7 h 56 min");
        check(!berlin.midnightSun && !berlin.polarNight && !berlin.twilightAllNight, "ordinary day");

        SunCalc.Day tromsoWinter = SunCalc.day(LocalDate.of(2026, 12, 4), 69.65, 18.96);
        check(tromsoWinter.polarNight && tromsoWinter.sunrise < 0 && tromsoWinter.daylightMillis() == 0, "polar night");
        check(tromsoWinter.dawn > 0 && tromsoWinter.dusk > tromsoWinter.dawn, "polar night still has civil twilight at noon");
        SunCalc.Day tromsoSummer = SunCalc.day(LocalDate.of(2026, 6, 21), 69.65, 18.96);
        check(tromsoSummer.midnightSun && tromsoSummer.sunset < 0 && tromsoSummer.daylightMillis() == 86_400_000L,
                "midnight sun");
        // Oulu (65°N): the Sun sets but stays within 6° of the horizon. Helsinki (60°N) dips just below 6°.
        SunCalc.Day ouluSummer = SunCalc.day(LocalDate.of(2026, 6, 21), 65.01, 25.47);
        check(ouluSummer.twilightAllNight && ouluSummer.dusk < 0 && ouluSummer.sunset > 0,
                "white night: twilight all night after sunset");
        SunCalc.Day helsinkiSummer = SunCalc.day(LocalDate.of(2026, 6, 21), 60.17, 24.94);
        check(!helsinkiSummer.twilightAllNight && helsinkiSummer.dusk > helsinkiSummer.sunset, "short civil night");
        System.out.println("SunCalc: " + checks + " checks passed");
    }

    private static void near(LocalDate date, double latitude, double longitude, String rise, String set, String place) {
        SunCalc.Day day = SunCalc.day(date, latitude, longitude);
        long riseError = Math.abs(day.sunrise - Instant.parse(rise).toEpochMilli()) / 60_000;
        long setError = Math.abs(day.sunset - Instant.parse(set).toEpochMilli()) / 60_000;
        check(riseError <= 2 && setError <= 2, place + ": sunrise off by " + riseError + " min, sunset by " + setError);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
