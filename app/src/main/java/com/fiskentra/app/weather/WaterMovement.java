package com.fiskentra.app.weather;

import com.fiskentra.app.model.MarineForecast;
import com.fiskentra.app.model.RiverForecast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Tide and river-flow conditions that the species guide in {@link FishingAdvisor} itself ties to a fish:
 * flounder feed on flooded mudflats, sea trout enter estuaries with the incoming tide, and salmon run when
 * the river rises. Other fish are left alone. A match is worth one point in {@link BiteOutlook}; a miss
 * costs nothing, because the sources do not say how much worse the other hours are. The size limits below
 * are this app's own choice, to keep weak tides and model noise out of the score.
 */
public final class WaterMovement {
    /** A typical swing below this is too weak to count as a tide. */
    public static final double MIN_TIDE_M = 0.3;
    /** Europe's tides turn about every 6 h; slower swings (36 h and more off Riga) are wind and surge. */
    static final long MAX_TIDE_HOURS = 9;
    /** Rise in daily discharge over {@link #RIVER_DAYS} days that counts as a rising river. */
    public static final double MIN_RIVER_RISE = 0.2;
    public static final int RIVER_DAYS = 3;
    private static final long HOUR = 3_600_000L, NEAR_HIGH = 2 * HOUR;

    private final String species;
    private final List<MarineForecast.TurningPoint> tides;
    private final RiverForecast river;

    private WaterMovement(String species, List<MarineForecast.TurningPoint> tides, RiverForecast river) {
        this.species = species;
        this.tides = tides;
        this.river = river;
    }

    public static boolean usesTide(String species) {
        return "European flounder".equals(species) || "Sea trout".equals(species);
    }

    public static boolean usesRiver(String species) {
        return "Atlantic salmon".equals(species);
    }

    /** Null {@code marine} or {@code river} means no such data here, which leaves the score as it is. */
    static WaterMovement of(String species, MarineForecast marine, RiverForecast river) {
        return new WaterMovement(species,
                usesTide(species) ? tides(marine) : Collections.emptyList(),
                usesRiver(species) ? river : null);
    }

    /** Whether the sea here has a regular tide that the score can use. */
    public static boolean hasTide(MarineForecast marine) {
        return !tides(marine).isEmpty();
    }

    /** Highs and lows where the typical swing is a tide; empty in places like the Baltic, where surge dominates. */
    private static List<MarineForecast.TurningPoint> tides(MarineForecast marine) {
        if (marine == null) return Collections.emptyList();
        List<MarineForecast.TurningPoint> points = marine.turningPoints(0, Long.MAX_VALUE);
        if (points.size() < 3) return Collections.emptyList();
        double[] sizes = new double[points.size() - 1];
        for (int i = 0; i < sizes.length; i++) sizes[i] = Math.abs(points.get(i + 1).seaLevelM - points.get(i).seaLevelM);
        Arrays.sort(sizes);
        return sizes[sizes.length / 2] >= MIN_TIDE_M ? points : Collections.emptyList();
    }

    /** Why the water suits this fish in the hour starting at {@code hourMillis}, or null. */
    String reason(long hourMillis) {
        long middle = hourMillis + HOUR / 2;
        if ("European flounder".equals(species)) return nearHighWater(middle) ? "Near high water (modelled tide)" : null;
        if ("Sea trout".equals(species)) return rising(middle) ? "Tide coming in (modelled)" : null;
        return riverRising(middle) ? "River rising (modelled flow)" : null;
    }

    private boolean nearHighWater(long millis) {
        for (int i = 0; i < tides.size(); i++) {
            MarineForecast.TurningPoint point = tides.get(i);
            if (point.high && Math.abs(point.timeMillis - millis) <= NEAR_HIGH
                    && (swing(i - 1, i) || swing(i, i + 1))) return true;
        }
        return false;
    }

    private boolean rising(long millis) {
        for (int i = 0; i + 1 < tides.size(); i++) {
            if (!tides.get(i).high && tides.get(i).timeMillis <= millis && millis < tides.get(i + 1).timeMillis)
                return swing(i, i + 1);
        }
        return false;
    }

    private boolean swing(int from, int to) {
        return from >= 0 && to < tides.size()
                && tides.get(to).timeMillis - tides.get(from).timeMillis <= MAX_TIDE_HOURS * HOUR
                && Math.abs(tides.get(to).seaLevelM - tides.get(from).seaLevelM) >= MIN_TIDE_M;
    }

    /** Clearly more water than three days before, and still not falling since the day before. */
    private boolean riverRising(long millis) {
        if (river == null) return false;
        LocalDate date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(); // the model's days are UTC
        return river.change(date, RIVER_DAYS) >= MIN_RIVER_RISE && river.change(date, 1) >= 0;
    }
}
