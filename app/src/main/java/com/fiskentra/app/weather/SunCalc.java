package com.fiskentra.app.weather;

import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Sunrise, sunset and civil twilight computed on the phone with the NOAA low-precision solar
 * formulas (about a minute of error away from the poles). Civil twilight is when the Sun's centre
 * is between 0.833° and 6° below the horizon: there is enough light outdoors without lamps.
 */
public final class SunCalc {
    /** Sunrise/sunset: refraction plus the Sun's radius. */
    public static final double HORIZON = -0.833;
    public static final double CIVIL = -6;
    private static final double RAD = Math.PI / 180;
    private static final long MINUTE = 60_000L;

    private SunCalc() { }

    /** One local solar day. Times are epoch millis, or -1 when the event does not happen. */
    public static final class Day {
        public final long dawn, sunrise, sunset, dusk;
        /** The Sun stays above the horizon all day / below it all day. */
        public final boolean midnightSun, polarNight;
        /** The Sun never gets 6° below the horizon: twilight lasts all night. */
        public final boolean twilightAllNight;

        Day(long dawn, long sunrise, long sunset, long dusk, boolean midnightSun, boolean polarNight,
                boolean twilightAllNight) {
            this.dawn = dawn;
            this.sunrise = sunrise;
            this.sunset = sunset;
            this.dusk = dusk;
            this.midnightSun = midnightSun;
            this.polarNight = polarNight;
            this.twilightAllNight = twilightAllNight;
        }

        /** Time between sunrise and sunset; a full day under the midnight sun, 0 in polar night. */
        public long daylightMillis() {
            if (midnightSun) return 24 * 60 * MINUTE;
            if (sunrise < 0 || sunset < 0) return 0;
            return sunset - sunrise;
        }
    }

    /** The solar day around local noon of {@code date} at the given longitude. */
    public static Day day(LocalDate date, double latitude, double longitude) {
        double noonAltitude = altitudeAtNoon(date, latitude, longitude);
        double midnightAltitude = altitudeAtMidnight(date, latitude, longitude);
        boolean midnightSun = midnightAltitude > HORIZON;
        boolean polarNight = noonAltitude < HORIZON;
        boolean twilightAllNight = midnightAltitude > CIVIL;
        return new Day(event(date, latitude, longitude, CIVIL, true), event(date, latitude, longitude, HORIZON, true),
                event(date, latitude, longitude, HORIZON, false), event(date, latitude, longitude, CIVIL, false),
                midnightSun, polarNight, twilightAllNight);
    }

    /** When the Sun's centre crosses {@code altitude} rising (morning) or setting, or -1 if it does not. */
    static long event(LocalDate date, double latitude, double longitude, double altitude, boolean rising) {
        long midnightUtc = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        double minutes = 720 - 4 * longitude; // first guess: solar noon
        for (int i = 0; i < 4; i++) {
            double[] sun = sun(midnightUtc + Math.round(minutes * MINUTE));
            double noon = 720 - 4 * longitude - sun[1];
            double cosH = (Math.sin(altitude * RAD) - Math.sin(latitude * RAD) * Math.sin(sun[0]))
                    / (Math.cos(latitude * RAD) * Math.cos(sun[0]));
            if (cosH > 1 || cosH < -1 || Double.isNaN(cosH)) return -1;
            double hourAngle = Math.acos(cosH) / RAD;
            minutes = noon + (rising ? -4 : 4) * hourAngle;
        }
        return midnightUtc + Math.round(minutes * MINUTE);
    }

    private static double altitudeAtNoon(LocalDate date, double latitude, double longitude) {
        long midnightUtc = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        double[] sun = sun(midnightUtc + Math.round((720 - 4 * longitude) * MINUTE));
        return 90 - Math.abs(latitude - sun[0] / RAD);
    }

    private static double altitudeAtMidnight(LocalDate date, double latitude, double longitude) {
        long midnightUtc = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        double[] sun = sun(midnightUtc + Math.round((1440 - 4 * longitude) * MINUTE));
        return Math.abs(latitude + sun[0] / RAD) - 90;
    }

    /** {declination in radians, equation of time in minutes} at an instant. */
    static double[] sun(long millis) {
        double n = millis / 86_400_000d + 2440587.5 - 2451545.0;
        double meanLongitude = normalize(280.460 + 0.9856474 * n);
        double anomaly = (357.528 + 0.9856003 * n) * RAD;
        double eclipticLongitude = (meanLongitude + 1.915 * Math.sin(anomaly) + 0.020 * Math.sin(2 * anomaly)) * RAD;
        double obliquity = (23.439 - 0.0000004 * n) * RAD;
        double declination = Math.asin(Math.sin(obliquity) * Math.sin(eclipticLongitude));
        double rightAscension = normalize(Math.atan2(Math.cos(obliquity) * Math.sin(eclipticLongitude),
                Math.cos(eclipticLongitude)) / RAD);
        double difference = meanLongitude - rightAscension;
        if (difference > 180) difference -= 360;
        if (difference < -180) difference += 360;
        return new double[]{declination, 4 * difference};
    }

    private static double normalize(double degrees) {
        double value = degrees % 360;
        return value < 0 ? value + 360 : value;
    }
}
