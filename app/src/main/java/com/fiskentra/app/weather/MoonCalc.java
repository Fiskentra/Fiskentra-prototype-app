package com.fiskentra.app.weather;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Offline Moon phase and rise/set times from low-precision lunar and solar series
 * (accurate to a few minutes, enough for trip planning).
 */
public final class MoonCalc {
    public static final double SYNODIC_DAYS = 29.530588853;
    private static final double RAD = Math.PI / 180;
    private static final double J2000_MILLIS = 946_728_000_000L; // 2000-01-01T12:00Z
    private static final double DAY_MILLIS = 86_400_000d;
    private static final double OBLIQUITY = 23.4397 * RAD;
    /** Apparent altitude of the Moon's centre at rise and set, in degrees. */
    private static final double RISE_ALTITUDE = 0.133;
    private static final long STEP_MILLIS = 10 * 60_000L;

    private MoonCalc() { }

    /** Phase as a fraction of the cycle: 0 new, 0.25 first quarter, 0.5 full, 0.75 last quarter. */
    public static double phase(long millis) {
        double d = days(millis);
        double elongation = moonLongitude(d) - sunLongitude(d);
        double turns = elongation / (2 * Math.PI);
        return turns - Math.floor(turns);
    }

    /** Illuminated fraction of the disc, 0..1. */
    public static double illumination(long millis) {
        return (1 - Math.cos(phase(millis) * 2 * Math.PI)) / 2;
    }

    /** Day of the lunar cycle, 1 at new moon up to 30. */
    public static int cycleDay(long millis) {
        return (int) Math.floor(phase(millis) * SYNODIC_DAYS) + 1;
    }

    public static String phaseName(double phase) {
        double p = phase - Math.floor(phase);
        if (p < 0.0339 || p >= 0.9661) return "New moon";
        if (p < 0.2161) return "Waxing crescent";
        if (p < 0.2839) return "First quarter";
        if (p < 0.4661) return "Waxing gibbous";
        if (p < 0.5339) return "Full moon";
        if (p < 0.7161) return "Waning gibbous";
        if (p < 0.7839) return "Last quarter";
        return "Waning crescent";
    }

    /** First instant after {@code fromMillis} when the phase reaches {@code target} (0 new, 0.5 full). */
    public static long nextPhase(long fromMillis, double target) {
        long step = 3_600_000L;
        long t = fromMillis;
        double previous = offset(phase(t), target);
        for (int i = 0; i < 24 * 31; i++) {
            long next = t + step;
            double current = offset(phase(next), target);
            if (previous < 0 && current >= 0) return refine(t, next, target);
            t = next;
            previous = current;
        }
        return -1;
    }

    /** Moonrise and moonset during the local calendar day, -1 when the Moon does not rise or set that day. */
    public static long[] riseSet(LocalDate date, ZoneId zone, double latitude, double longitude) {
        long start = date.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long rise = -1, set = -1;
        double previous = altitude(start, latitude, longitude) - RISE_ALTITUDE;
        for (long t = start + STEP_MILLIS; t <= end; t += STEP_MILLIS) {
            double current = altitude(t, latitude, longitude) - RISE_ALTITUDE;
            if (previous < 0 && current >= 0 && rise < 0) rise = cross(t - STEP_MILLIS, previous, t, current);
            if (previous >= 0 && current < 0 && set < 0) set = cross(t - STEP_MILLIS, previous, t, current);
            previous = current;
        }
        return new long[]{rise, set};
    }

    /** Topocentric altitude of the Moon's centre in degrees, with refraction. */
    public static double altitude(long millis, double latitude, double longitude) {
        double d = days(millis);
        double meanAnomaly = RAD * (134.963 + 13.064993 * d);
        double argument = RAD * (93.272 + 13.229350 * d);
        double l = moonLongitude(d);
        double b = RAD * 5.128 * Math.sin(argument);
        double distanceKm = 385001 - 20905 * Math.cos(meanAnomaly);
        double ra = Math.atan2(Math.sin(l) * Math.cos(OBLIQUITY) - Math.tan(b) * Math.sin(OBLIQUITY), Math.cos(l));
        double dec = Math.asin(Math.sin(b) * Math.cos(OBLIQUITY) + Math.cos(b) * Math.sin(OBLIQUITY) * Math.sin(l));
        double siderealTime = RAD * (280.16 + 360.9856235 * d) + longitude * RAD;
        double hourAngle = siderealTime - ra;
        double phi = latitude * RAD;
        double h = Math.asin(Math.sin(phi) * Math.sin(dec) + Math.cos(phi) * Math.cos(dec) * Math.cos(hourAngle));
        h -= Math.asin(6378.14 / distanceKm) * Math.cos(h); // parallax
        double hd = h / RAD;
        double refraction = hd < -1 ? 0 : 1.02 / Math.tan(RAD * (hd + 10.3 / (hd + 5.11))) / 60;
        return hd + refraction;
    }

    private static double days(long millis) {
        return (millis - J2000_MILLIS) / DAY_MILLIS;
    }

    private static double moonLongitude(double d) {
        double meanLongitude = RAD * (218.316 + 13.176396 * d);
        double meanAnomaly = RAD * (134.963 + 13.064993 * d);
        double elongation = RAD * (297.850 + 12.190749 * d);
        double sunAnomaly = RAD * (357.5291 + 0.98560028 * d);
        return meanLongitude + RAD * (6.289 * Math.sin(meanAnomaly)
                + 1.274 * Math.sin(2 * elongation - meanAnomaly) // evection
                + 0.658 * Math.sin(2 * elongation)                // variation
                + 0.214 * Math.sin(2 * meanAnomaly)               // second-order equation of centre
                - 0.186 * Math.sin(sunAnomaly)                    // annual equation
                - 0.114 * Math.sin(2 * RAD * (93.272 + 13.229350 * d)) // reduction to the ecliptic
                - 0.059 * Math.sin(2 * elongation - 2 * meanAnomaly)
                - 0.057 * Math.sin(2 * elongation - sunAnomaly - meanAnomaly)
                + 0.053 * Math.sin(2 * elongation + meanAnomaly)
                + 0.046 * Math.sin(2 * elongation - sunAnomaly)
                + 0.041 * Math.sin(meanAnomaly - sunAnomaly)
                - 0.035 * Math.sin(elongation)
                - 0.031 * Math.sin(meanAnomaly + sunAnomaly));
    }

    private static double sunLongitude(double d) {
        double m = RAD * (357.5291 + 0.98560028 * d);
        double center = RAD * (1.9148 * Math.sin(m) + 0.02 * Math.sin(2 * m) + 0.0003 * Math.sin(3 * m));
        // Fixed perihelion gives a J2000 longitude; add general precession to match the Moon's equinox of date.
        return m + center + RAD * (102.9372 + 3.8246e-5 * d) + Math.PI;
    }

    /** Signed distance in turns from target, in [-0.5, 0.5). */
    private static double offset(double phase, double target) {
        double value = phase - target + 0.5;
        return value - Math.floor(value) - 0.5;
    }

    private static long refine(long low, long high, double target) {
        while (high - low > 60_000L) {
            long middle = low + (high - low) / 2;
            if (offset(phase(middle), target) < 0) low = middle;
            else high = middle;
        }
        return high;
    }

    private static long cross(long t0, double v0, long t1, double v1) {
        return t0 + Math.round((t1 - t0) * (v0 / (v0 - v1)));
    }
}
