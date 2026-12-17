package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.MarineForecast;
import com.fiskentra.app.model.RiverForecast;
import com.fiskentra.app.model.WeatherForecast;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Indicative 0–5 bite outlook for one forecast hour. Timing follows the species guide in
 * {@link FishingAdvisor}; pressure, wind and storm adjustments are angler rules of thumb.
 * It is a planning hint, not a prediction of catches.
 */
public final class BiteOutlook {
    public static final int MAX = 5;
    /** Stored with every catch. Raise it whenever a change here can give the same hour another score. */
    public static final int RULES = 2;
    private static final long HOUR = 3_600_000L;

    public final long timeMillis;
    public final int score;
    /** Short reasons, most important first. */
    public final List<String> reasons;

    private BiteOutlook(long timeMillis, int score, List<String> reasons) {
        this.timeMillis = timeMillis;
        this.score = score;
        this.reasons = Collections.unmodifiableList(reasons);
    }

    /**
     * Outlooks aligned with the hours of a forecast, using its sea and river data. {@code reading} is the
     * angler's own water temperature or null; {@code estimates} is {@link WaterTemperature#estimates}.
     */
    public static List<BiteOutlook> forForecast(String species, WeatherForecast forecast, WaterTemperature reading,
            WaterTemperature[] estimates) {
        WaterTemperature[] water = estimates;
        if (reading == null && forecast.marine != null && FishingAdvisor.seaFish(species)) {
            // Sea fish: modelled sea surface temperature where the marine forecast has it, else the air estimate.
            water = WaterTemperature.seaSurface(forecast.hours, forecast.marine);
            for (int i = 0; i < water.length; i++) if (water[i] == null && i < estimates.length) water[i] = estimates[i];
        }
        ZoneId zone = (forecast.timezone.isEmpty() ? java.util.TimeZone.getDefault()
                : java.util.TimeZone.getTimeZone(forecast.timezone)).toZoneId();
        return forHours(species, forecast.hours, forecast.days, zone, reading, water, forecast.marine, forecast.river,
                forecast.latitude, forecast.longitude);
    }

    /** One outlook per entry of {@code hours}; a null entry where the score cannot be formed. */
    public static List<BiteOutlook> forHours(String species, List<ForecastHour> hours,
            List<ForecastDay> days, ZoneId zone) {
        return forHours(species, hours, days, zone, null, null);
    }

    /**
     * As above with water temperature: {@code measured} applies to every hour when set; otherwise
     * {@code estimates} (aligned with {@code hours}, see {@link WaterTemperature#estimates}) is used.
     */
    public static List<BiteOutlook> forHours(String species, List<ForecastHour> hours, List<ForecastDay> days,
            ZoneId zone, WaterTemperature measured, WaterTemperature[] estimates) {
        return forHours(species, hours, days, zone, measured, estimates, null, null);
    }

    /** As above with the tide and river flow, for the few fish {@link WaterMovement} covers; either may be null. */
    public static List<BiteOutlook> forHours(String species, List<ForecastHour> hours, List<ForecastDay> days,
            ZoneId zone, WaterTemperature measured, WaterTemperature[] estimates,
            MarineForecast marine, RiverForecast river) {
        return forHours(species, hours, days, zone, measured, estimates, marine, river, Double.NaN, Double.NaN);
    }

    /** As above with the place, for fish that leave a region for part of the year (see {@link SeaSeason}). */
    static List<BiteOutlook> forHours(String species, List<ForecastHour> hours, List<ForecastDay> days,
            ZoneId zone, WaterTemperature measured, WaterTemperature[] estimates,
            MarineForecast marine, RiverForecast river, double latitude, double longitude) {
        WaterMovement movement = WaterMovement.of(species, marine, river);
        List<BiteOutlook> result = new ArrayList<>(hours.size());
        for (int i = 0; i < hours.size(); i++) {
            ForecastHour earlier = i >= 3 ? hours.get(i - 3) : null;
            WaterTemperature water = measured != null ? measured
                    : estimates != null && i < estimates.length ? estimates[i] : null;
            result.add(forHour(species, hours.get(i), earlier, days, zone, water, movement, latitude, longitude));
        }
        return result;
    }

    public static BiteOutlook forHour(String species, ForecastHour hour, ForecastHour threeHoursEarlier,
            List<ForecastDay> days, ZoneId zone) {
        return forHour(species, hour, threeHoursEarlier, days, zone, null);
    }

    /** {@code threeHoursEarlier} must be exactly three hours before {@code hour} or it is ignored. */
    public static BiteOutlook forHour(String species, ForecastHour hour, ForecastHour threeHoursEarlier,
            List<ForecastDay> days, ZoneId zone, WaterTemperature water) {
        return forHour(species, hour, threeHoursEarlier, days, zone, water, null, Double.NaN, Double.NaN);
    }

    private static BiteOutlook forHour(String species, ForecastHour hour, ForecastHour threeHoursEarlier,
            List<ForecastDay> days, ZoneId zone, WaterTemperature water, WaterMovement movement,
            double latitude, double longitude) {
        FishingAdvisor.Period period = FishingAdvisor.periodFor(species);
        if (hour == null || hour.timeMillis <= 0 || period == null || zone == null) return null;
        List<String> reasons = new ArrayList<>();
        LocalDateTime middle = LocalDateTime.ofInstant(Instant.ofEpochMilli(hour.timeMillis + HOUR / 2), zone);
        int score = 1 + timing(period, middle, dayFor(days, middle.toLocalDate()), reasons);
        String moving = movement == null ? null : movement.reason(hour.timeMillis);
        if (moving != null) {
            score++;
            reasons.add(moving);
        }
        score -= coldWater(species, water, reasons);
        score -= warmWater(species, water, reasons);

        double change = pressureChange3h(threeHoursEarlier, hour);
        if (Double.isFinite(change)) {
            if (Math.abs(change) >= 3) {
                score--;
                reasons.add("Pressure changing fast over 3 h");
            } else if (change <= 1) {
                score++;
                reasons.add("Pressure steady or easing");
            } else {
                reasons.add("Pressure rising");
            }
        }

        if (Double.isFinite(hour.windSpeedKmh)) {
            if (hour.windSpeedKmh > 45) {
                score -= 2;
                reasons.add("Very strong wind");
            } else if (hour.windSpeedKmh > 30) {
                score--;
                reasons.add("Strong wind");
            }
        }
        // Near-gale gusts (Beaufort 7 starts at 50 km/h) are a safety cut, not a fish-behaviour effect;
        // a very strong mean wind has already taken two points, so gusts add nothing more then.
        if (Double.isFinite(hour.windGustKmh) && hour.windGustKmh >= 50
                && !(Double.isFinite(hour.windSpeedKmh) && hour.windSpeedKmh > 45)) {
            score--;
            reasons.add("Strong gusts — take care on open water");
        }
        String away = SeaSeason.away(species, water, latitude, longitude, middle.getMonth());
        if (away != null) {
            score = Math.min(score, SeaSeason.MAX_SCORE);
            reasons.add(0, away);
        }
        if (hour.weatherCode >= 95) {
            score = 0;
            reasons.add(0, "Thunderstorm risk — stay off the water");
        } else if (hour.weatherCode == 65 || hour.weatherCode == 82 || hour.weatherCode == 67) {
            score--;
            reasons.add("Heavy rain");
        }
        return new BiteOutlook(hour.timeMillis, Math.max(0, Math.min(MAX, score)), reasons);
    }

    /**
     * Longest run of consecutive hours sharing the best score among the outlooks, or null when no
     * hour scores at least 3. Outlooks must be in time order.
     */
    public static List<BiteOutlook> bestWindow(List<BiteOutlook> outlooks) {
        int best = -1;
        for (BiteOutlook outlook : outlooks) if (outlook != null) best = Math.max(best, outlook.score);
        if (best < 3) return null;
        return longestRun(outlooks, best);
    }

    /**
     * Longest run of consecutive hours with the day's top score among the outlooks that fall on
     * {@code date} in {@code zone} and start at or after {@code fromMillis}; empty when there are none.
     * Unlike {@link #bestWindow}, a low top score is still returned, so every day can be compared.
     */
    public static List<BiteOutlook> bestOfDay(List<BiteOutlook> outlooks, LocalDate date, ZoneId zone, long fromMillis) {
        List<BiteOutlook> day = new ArrayList<>();
        int best = -1;
        if (outlooks == null || date == null || zone == null) return day;
        for (BiteOutlook outlook : outlooks) {
            if (outlook == null || outlook.timeMillis < fromMillis) continue;
            if (!Instant.ofEpochMilli(outlook.timeMillis).atZone(zone).toLocalDate().equals(date)) continue;
            day.add(outlook);
            best = Math.max(best, outlook.score);
        }
        return day.isEmpty() ? day : longestRun(day, best);
    }

    private static List<BiteOutlook> longestRun(List<BiteOutlook> outlooks, int best) {
        List<BiteOutlook> longest = new ArrayList<>(), run = new ArrayList<>();
        for (BiteOutlook outlook : outlooks) {
            if (outlook == null || outlook.score != best) {
                run = new ArrayList<>();
                continue;
            }
            if (!run.isEmpty() && outlook.timeMillis - run.get(run.size() - 1).timeMillis != HOUR) {
                run = new ArrayList<>();
            }
            run.add(outlook);
            if (run.size() > longest.size()) longest = run;
        }
        return longest;
    }

    /**
     * Best score in each of {@code blocks} consecutive periods of {@code blockMillis} from
     * {@code startMillis}; -1 for a period with no outlook.
     */
    public static int[] blockScores(List<BiteOutlook> outlooks, long startMillis, int blocks, long blockMillis) {
        int[] scores = new int[Math.max(0, blocks)];
        java.util.Arrays.fill(scores, -1);
        if (outlooks == null || blockMillis <= 0) return scores;
        for (BiteOutlook outlook : outlooks) {
            if (outlook == null || outlook.timeMillis < startMillis) continue;
            long index = (outlook.timeMillis - startMillis) / blockMillis;
            if (index >= scores.length) continue;
            scores[(int) index] = Math.max(scores[(int) index], outlook.score);
        }
        return scores;
    }

    /**
     * Points removed for cold water. Carp follow FAO's feeding notes (practically no feeding below
     * about 8 °C, less intensive below about 15 °C). Tench, wels catfish and crucian carp feed little in
     * winter, but no study here gives them a threshold, so carp's 8 °C is borrowed for a 1-point cut.
     * Mackerel: Sette (1950) calls water below 7–8 °C a barrier to their spring advance on the US coast; see
     * {@link SeaSeason} for colder water. Other sea fish have no limit: herring come inshore in cold water,
     * flounder and dab are caught from the shore all winter, and tagged bass wintered in harbours at 3–7 °C.
     * Bream stayed active below 4 °C in the River Severn and studies of barbel disagree, so they get no cut.
     */
    static int coldWater(String species, WaterTemperature water, List<String> reasons) {
        if (water == null || !Double.isFinite(water.celsius) || species == null) return 0;
        String kind = water.source;
        switch (species) {
            case "Carp":
                if (water.celsius < 8) {
                    reasons.add("Water below 8 °C (" + kind + "): carp practically stop feeding");
                    return 2;
                }
                if (water.celsius < 15) {
                    reasons.add("Water below 15 °C (" + kind + "): carp feed less");
                    return 1;
                }
                return 0;
            case "Tench":
            case "Wels catfish":
            case "Crucian carp":
                if (water.celsius < 8) {
                    reasons.add("Cold water (" + kind + "): this fish feeds little in winter");
                    return 1;
                }
                return 0;
            case "Atlantic mackerel":
                if (water.celsius < 8) {
                    reasons.add("Water below 8 °C (" + kind + "): few mackerel come inshore");
                    return 1;
                }
                return 0;
            default:
                return 0;
        }
    }

    /** Whether {@link #warmWater} has a limit for this fish. */
    public static boolean usesWarmWater(String species) {
        return warmLimit(species) < Double.POSITIVE_INFINITY;
    }

    /** Water temperature in °C from which this fish loses points; infinite without a source for one. */
    private static double warmLimit(String species) {
        if (species == null) return Double.POSITIVE_INFINITY;
        switch (species) {
            case "Trout":
            case "Sea trout":
            case "Atlantic salmon":
            case "European grayling":
            case "Burbot": return 18;
            case "Pike": return 21;
            case "Atlantic cod": return 15;
            default: return Double.POSITIVE_INFINITY;
        }
    }

    /**
     * Points removed for warm water. Salmon and trout: Inland Fisheries Ireland and DAERA ask anglers to
     * take extra care from 18 °C and to stop at 20 °C. Pike: the Pike Anglers' Club calls 21 °C the most at
     * which to fish for them. Both are about fish surviving release as much as about feeding. Cod: tagged
     * fish on the Skagerrak coast stayed out of the shallows above about 15 °C (Freitas et al. 2015).
     * Grayling: the canton of Aargau (2023) puts their critical range at 18–24 °C, where fish stop feeding;
     * a Swedish fishery closed its grayling waters at 22–23 °C. Burbot: sources put the water adults prefer between
     * 12 and 18 °C, so 18 °C is the careful end; at 23.4 °C they ate about half as much as at 10.8 °C
     * (Pääkkönen 2000), with nothing measured in between.
     * The estimate from air temperature is too rough for more than one point. Other fish have no limit
     * here because no source with a figure was found, not because heat never matters to them.
     */
    static int warmWater(String species, WaterTemperature water, List<String> reasons) {
        if (water == null || !(water.celsius >= warmLimit(species))) return 0;
        String kind = " (" + water.source + "): ";
        if ("Atlantic cod".equals(species)) {
            reasons.add("Water at 15 °C or more" + kind + "cod keep to deeper, cooler water");
            return 1;
        }
        if ("Pike".equals(species)) {
            reasons.add("Water at 21 °C or more" + kind + "too warm to fish for pike safely");
            return 1;
        }
        if ("European grayling".equals(species)) {
            boolean stop = water.celsius >= 22 && !water.estimated();
            reasons.add(stop ? "Water at 22 °C or more" + kind + "grayling stop feeding, let them rest"
                    : "Water at 18 °C or more" + kind + "grayling are stressed and feed less");
            return stop ? 2 : 1;
        }
        if ("Burbot".equals(species)) {
            boolean hot = water.celsius >= 23 && !water.estimated();
            reasons.add(hot ? "Water at 23 °C or more" + kind + "burbot eat about half as much"
                    : "Water at 18 °C or more" + kind + "burbot keep to deeper, cooler water");
            return hot ? 2 : 1;
        }
        if (water.celsius < 20) {
            reasons.add("Water at 18 °C or more" + kind + "salmon and trout are stressed, take extra care");
            return 1;
        }
        if (water.estimated()) {
            reasons.add("Water may be 20 °C or more" + kind + "measure it, and do not fish for salmon or trout if it is");
            return 1;
        }
        reasons.add("Water at 20 °C or more" + kind + "fishery agencies ask anglers to stop fishing for salmon and trout");
        return 2;
    }

    static double pressureChange3h(ForecastHour earlier, ForecastHour current) {
        if (earlier == null || current == null || current.timeMillis - earlier.timeMillis != 3 * HOUR)
            return Double.NaN;
        return current.pressureHpa - earlier.pressureHpa;
    }

    private static int timing(FishingAdvisor.Period period, LocalDateTime t, ForecastDay day, List<String> reasons) {
        if (period == FishingAdvisor.Period.LOCAL_CONDITIONS) {
            reasons.add("Timing depends on local water, not the clock");
            return 1; // unknown timing must not outrank a fish at its known best time
        }
        LocalDateTime rise = solar(day == null ? "" : day.sunrise, t.toLocalDate());
        LocalDateTime set = solar(day == null ? "" : day.sunset, t.toLocalDate());
        if (rise == null || set == null || !rise.isBefore(set)) {
            reasons.add("No sunrise/sunset for this hour");
            return 1;
        }
        double toRise = hoursBetween(rise, t), toSet = hoursBetween(set, t);
        boolean light = !t.isBefore(rise) && t.isBefore(set);
        switch (period) {
            case DUSK:
                return near(Math.abs(toSet), "around sunset", "close to sunset", "Outside the dusk window", reasons);
            case TWILIGHT:
                return near(Math.min(Math.abs(toRise), Math.abs(toSet)), "at dawn or dusk",
                        "close to dawn or dusk", "Outside dawn and dusk", reasons);
            case DAYLIGHT:
                if (light && toRise >= 1 && toSet <= -1) return add(reasons, "Full daylight suits this fish", 3);
                if (light) return add(reasons, "Early or late daylight", 2);
                return add(reasons, "Dark — this fish is mainly active in daylight", 0);
            case EARLY_NIGHT:
                if (toSet >= 0 && toSet <= 4) return add(reasons, "Early night suits this fish", 3);
                if (toSet >= -1 && toSet < 0) return add(reasons, "Just before dark", 2);
                return add(reasons, "Outside the early-night window", 1);
            case NIGHT:
            default:
                if (!light) return add(reasons, "Dark hours suit this fish", 3);
                if (toRise < 1 || toSet > -1) return add(reasons, "Close to dark", 2);
                return add(reasons, "Daylight — this fish is mainly active after dark", 1);
        }
    }

    private static int near(double hours, String atLabel, String closeLabel, String outside, List<String> reasons) {
        if (hours <= 1) return add(reasons, "Best time of day: " + atLabel, 3);
        if (hours <= 2) return add(reasons, "Good time of day: " + closeLabel, 2);
        return add(reasons, outside, 1);
    }

    private static int add(List<String> reasons, String reason, int points) {
        reasons.add(reason);
        return points;
    }

    private static double hoursBetween(LocalDateTime from, LocalDateTime to) {
        return Duration.between(from, to).toMinutes() / 60d;
    }

    private static ForecastDay dayFor(List<ForecastDay> days, LocalDate date) {
        if (days == null) return null;
        String key = date.toString();
        for (ForecastDay day : days) if (key.equals(day.date)) return day;
        return null;
    }

    private static LocalDateTime solar(String value, LocalDate date) {
        if (value == null || value.isEmpty()) return null;
        try {
            LocalDateTime time = LocalDateTime.parse(value);
            return time.toLocalDate().equals(date) ? time : null;
        } catch (DateTimeParseException invalid) {
            return null;
        }
    }
}
