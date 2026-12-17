package com.fiskentra.app.weather;

import java.time.Month;

/**
 * Sea fish that are not inshore at all for part of the year. Such a fish cannot score above 1, however good the
 * hour is. A rule exists only where a source gives a temperature or months, and months only count in the region
 * they were written for. Every other sea fish keeps its score.
 */
final class SeaSeason {
    static final int MAX_SCORE = 1;

    private SeaSeason() { }

    /** Why this fish is away from the coast, or null when it may be there or nothing is known. */
    static String away(String species, WaterTemperature water, double latitude, double longitude, Month month) {
        // Sette (1950): only stragglers below 7 °C on the US coast. Trawlers met mackerel at 6–7 °C in the northern
        // North Sea, so the limit is 6 °C here. The estimate from air temperature is too rough for this.
        if ("Atlantic mackerel".equals(species) && water != null && !water.estimated() && water.celsius < 6)
            return "Water below 6 °C (" + water.source + "): mackerel are rarely near the coast";
        // Garfish reach Danish waters from mid-April and leave for the Atlantic in August–November.
        if ("Garfish".equals(species) && danishOrBaltic(latitude, longitude)
                && (month == Month.DECEMBER || month.getValue() <= Month.MARCH.getValue()))
            return "Out of season: garfish leave these waters in autumn and return in April";
        return null;
    }

    /** Danish waters and the Baltic Sea, roughly; false for an unknown position. */
    static boolean danishOrBaltic(double latitude, double longitude) {
        return latitude >= 53.3 && latitude <= 66 && longitude >= 7.5 && longitude <= 30.5;
    }
}
