package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class FishingAdvisorTest {
    private static int checks;
    private static final Pattern CLOCK = Pattern.compile("\\b[0-2]?[0-9]:[0-5][0-9]\\b");
    private static final Set<String> CONTEXT_GUIDES = Set.of("Chub", "Asp", "Barbel", "Crucian carp",
            "Atlantic herring", "European flounder", "Pollack", "Atlantic salmon", "Sea trout");

    public static void main(String[] args) {
        ForecastDay day = day("2026-10-25", "2026-10-25T16:45:00", 35);
        LocalDateTime sunset = LocalDateTime.parse(day.sunset);
        String future = FishingAdvisor.guidance("Pike", day, sunset.minusHours(1));
        check(future.contains("dusk") || future.contains("Dusk"), "offer a dusk planning cue");
        check(future.contains("16:45 on Oct 25"), "show supplied local sunset and date");
        check(FishingAdvisor.guidance("Pike", day).contains("16:45 on Oct 25"), "label day without device time");
        check(FishingAdvisor.guidance("Pike", day, sunset).contains("has passed"), "cue changes at sunset");
        check(FishingAdvisor.guidance("Pike", day, sunset.plusDays(1)).contains("day has passed"), "reject expired day");
        check(!FishingAdvisor.guidance("Pike", null).contains("Dusk"), "no day cannot suggest a dusk time");
        check(!FishingAdvisor.guidance("Pike", day("invalid", day.sunset, 35)).contains("16:45"), "unknown date");
        for (String invalid : new String[]{"", "2026-10-25T24:00", "2026-10-26T00:05", "not a time"}) {
            check(FishingAdvisor.guidance("Pike", day(day.date, invalid, 35)).contains("No local sunset"),
                    "omit unavailable, invalid and off-date sunsets");
        }
        verifyCatalogGroups();
        verifySpeciesGuides();

        // These two real instants have the same local wall-clock hour in Europe/Berlin.
        long first = Instant.parse("2026-10-25T00:00:00Z").toEpochMilli();
        ForecastHour previous = hour(first, 1004);
        ForecastHour current = hour(first + 3_600_000L, 1001.5);
        check(FishingAdvisor.pressureChangeHpa(previous, current) == -2.5, "DST fold preserves sign and interval");
        check(FishingAdvisor.pressureChangeHpa(previous, hour(current.timeMillis, 1004)) == 0,
                "a valid unchanged forecast has a zero delta");
        check(FishingAdvisor.pressureChangeHpa(previous, hour(current.timeMillis, 1005.5)) == 1.5,
                "a pressure rise has a positive delta");
        check(Double.isNaN(FishingAdvisor.pressureChangeHpa(null, current)), "no earlier sample");
        check(Double.isNaN(FishingAdvisor.pressureChangeHpa(previous, null)), "no later sample");
        check(Double.isNaN(FishingAdvisor.pressureChangeHpa(current, previous)), "wrong order");
        check(Double.isNaN(FishingAdvisor.pressureChangeHpa(previous, previous)), "duplicate timestamp");
        check(Double.isNaN(FishingAdvisor.pressureChangeHpa(previous, hour(first + 7_200_000L, 1004))),
                "never bridge a missing hour");
        check(Double.isNaN(FishingAdvisor.pressureChangeHpa(previous, hour(current.timeMillis, Double.NaN))),
                "older caches can have no pressure");
        check(Double.isNaN(FishingAdvisor.pressureChangeHpa(hour(first, 0), current)), "no false calm from invalid pressure");
        System.out.println("FishingAdvisor: " + checks + " checks passed");
    }

    private static void verifyCatalogGroups() {
        List<String> selectable = Arrays.asList(FishingAdvisor.SPECIES);
        check(selectable.size() == 29 && new HashSet<>(selectable).size() == 29,
                "the curated picker lists 29 distinct angling targets");
        checkGroup("Freshwater", "Pike", "Perch", "Zander", "Trout", "Carp", "Common bream",
                "Roach", "Tench", "Wels catfish", "Rudd", "Chub", "Common dace", "European grayling",
                "Burbot", "Asp", "Barbel", "Crucian carp");
        checkGroup("Sea & coast", "Atlantic mackerel", "Atlantic herring", "Garfish", "European plaice",
                "European flounder", "Common dab", "European seabass", "Atlantic cod", "Turbot", "Pollack");
        checkGroup("Freshwater & sea", "Atlantic salmon", "Sea trout");
    }

    private static void checkGroup(String group, String... names) {
        Set<String> members = new HashSet<>();
        for (String name : FishingAdvisor.SPECIES) {
            if (group.equals(FishingAdvisor.group(name))) members.add(name);
        }
        check(members.equals(Set.of(names)), group + " lists the intended English names");
    }

    private static void verifySpeciesGuides() {
        String date = "2026-10-25";
        String rise = date + "T07:12", set = date + "T16:45";
        ForecastDay complete = solarDay(date, rise, set);
        ForecastDay missing = solarDay(date, "", "");
        ForecastDay offDate = solarDay(date, "2026-10-24T05:31", "2026-10-26T21:19");
        LocalDateTime before = LocalDateTime.parse(date + "T05:00");
        LocalDateTime afternoon = LocalDateTime.parse(date + "T13:00");
        LocalDateTime after = LocalDateTime.parse(date + "T18:00");
        checkStudy("Pike", "10.1016/j.fishres.2010.03.011");
        checkStudy("Perch", "10.1046/j.1365-2427.2002.01005.x");
        checkStudy("Zander", "10.1007/s10750-008-9503-0");
        checkStudy("Trout", "10.1007/BF00345047");
        checkStudy("Carp", "10.1016/j.fishres.2021.106086");
        checkStudy("Common bream", "10.1111/j.1095-8649.1987.tb05245.x");
        checkStudy("Roach", "10.1111/j.0022-1112.2004.00436.x");
        checkStudy("Tench", "10.1111/j.1095-8649.1996.tb01481.x");
        checkStudy("Wels catfish", "10.1111/eff.12817");
        check(FishingAdvisor.guideSource(null).isEmpty() && FishingAdvisor.guideSource("Other").isEmpty(),
                "unknown fish cannot acquire a different species' citation");
        check(!CLOCK.matcher(FishingAdvisor.guidance("Other", complete, before)).find(),
                "an unrecognized saved name cannot acquire a different species' timing");
        for (String species : FishingAdvisor.SPECIES) {
            String source = FishingAdvisor.guideSource(species);
            check(source != null && source.contains("https://"), species + " has a verifiable source");
            String guidance = FishingAdvisor.guidance(species, complete, before.minusDays(1));
            if (CONTEXT_GUIDES.contains(species)) {
                check(!CLOCK.matcher(guidance).find(), species + " cannot derive a daily timing from the sun");
                check(guidance.equals(FishingAdvisor.guidance(species, missing, before.minusDays(1))),
                        species + " retains its habitat, season or tide advice without sun events");
                check(!guidance.isBlank() && !guidance.equals(FishingAdvisor.guidance("Other", complete, before.minusDays(1))),
                        species + " has specific advice for an available forecast day");
            } else {
                check(guidance.contains("07:12") || guidance.contains("16:45"),
                        species + " uses the future day's local solar time");
            }
            check(!guidance.contains("%") && !containsAny(guidance, "out of 5", "of 5", "precipitation"),
                    species + " uses a planning cue without a score or rain placeholder");
            check(!CLOCK.matcher(FishingAdvisor.guidance(species, missing, before)).find(),
                    species + " never supplies invented clocks when sun events are missing");
            check(!CLOCK.matcher(FishingAdvisor.guidance(species, offDate, before)).find(),
                    species + " never uses sun events from a different date");
            String expired = FishingAdvisor.guidance(species, complete, before.plusDays(1));
            check(containsAny(expired, "passed", "expired") && !CLOCK.matcher(expired).find(),
                    species + " cannot propose an expired day");
        }

        String flounder = FishingAdvisor.guidance("European flounder", complete, afternoon);
        check(containsAny(flounder, "high tide", "high water")
                        && containsAny(flounder, "tide table", "tide times", "tide chart")
                        && !CLOCK.matcher(flounder).find(),
                "the flounder guide names the tidal phase and requires local tide information");
        check(!FishingAdvisor.guideSource("Sea trout").equals(FishingAdvisor.guideSource("Trout")),
                "sea trout has its own evidence separate from stream trout");

        String perch = FishingAdvisor.guidance("Perch", complete, afternoon);
        check(containsAny(perch, "daylight", "daytime", "during the day"), "perch gets a daylight cue");
        check(perch.contains("07:12") || perch.contains("16:45"), "perch uses a local daylight boundary");
        String finishedDaylight = FishingAdvisor.guidance("Perch", complete, LocalDateTime.parse(set));
        check(containsAny(finishedDaylight, "ended", "passed") && finishedDaylight.contains("16:45")
                        && !containsAny(finishedDaylight, "try daylight"),
                "at sunset the elapsed perch daylight interval stops being a suggestion");

        String zander = FishingAdvisor.guidance("Zander", complete, before);
        check(zander.contains("07:12") && containsAny(zander, "dawn", "sunrise"), "zander can use the upcoming dawn");
        String zanderEvening = FishingAdvisor.guidance("Zander", complete, afternoon);
        check(zanderEvening.contains("16:45") && containsAny(zanderEvening, "dusk", "sunset"),
                "zander still has dusk after sunrise");
        check(FishingAdvisor.guidance("Zander", solarDay(date, "", set), before).contains("16:45"),
                "zander can use dusk alone");
        check(FishingAdvisor.guidance("Zander", solarDay(date, rise, ""), before).contains("07:12"),
                "zander can use dawn alone");
        for (String species : new String[]{"Zander", "Roach"}) {
            String history = FishingAdvisor.guidance(species, complete, after);
            check(history.contains("07:12") && history.contains("16:45")
                            && containsAny(history, "were", "was", "passed") && !containsAny(history, "try", "ended"),
                    species + " reports both past reference times without asserting the length of twilight");
        }

        String trout = FishingAdvisor.guidance("Trout", complete, afternoon);
        check(trout.contains("16:45") && containsAny(trout, "night", "after sunset", "after dark"),
                "trout cue is tied to early night and the supplied local sunset");
        String troutSource = FishingAdvisor.guideSource("Trout");
        check(containsAny(troutSource, "brown trout", "rainbow trout")
                        && containsAny(troutSource, "stream", "river"),
                "trout source identifies the fish and setting behind the guidance");

        String carpBefore = FishingAdvisor.guidance("Carp", complete, before);
        String carpAfter = FishingAdvisor.guidance("Carp", complete, after);
        check(carpBefore.contains("07:12") && containsAny(carpBefore, "night", "dark"), "carp before sunrise");
        check(carpAfter.contains("16:45") && containsAny(carpAfter, "night", "dark"), "carp after sunset");
        for (String species : new String[]{"Common bream", "Tench"}) {
            String evening = FishingAdvisor.guidance(species, complete, afternoon);
            check(containsAny(evening, "night", "dark") && evening.contains("16:45"),
                    species + " gets a night cue referenced to local sunset");
        }
        String wels = FishingAdvisor.guidance("Wels catfish", complete, afternoon);
        check(containsAny(wels, "dusk", "sunset") && wels.contains("16:45"), "wels catfish gets a dusk cue");
        check(FishingAdvisor.guidance("Roach", complete, before).contains("07:12")
                        && FishingAdvisor.guidance("Roach", complete, afternoon).contains("16:45"),
                "roach can use either twilight");
    }

    private static void checkStudy(String species, String doi) {
        check(Arrays.asList(FishingAdvisor.SPECIES).contains(species), species + " is selectable by its stored name");
        check(FishingAdvisor.guideSource(species).contains("https://doi.org/" + doi),
                species + " cites the study supporting its own timing");
    }

    private static boolean containsAny(String message, String... terms) {
        String lower = message.toLowerCase(Locale.ROOT);
        for (String term : terms) if (lower.contains(term)) return true;
        return false;
    }

    private static ForecastDay solarDay(String date, String sunrise, String sunset) {
        return new ForecastDay(date, 2, 1, 12, 35, 1, 18, 180, sunrise, sunset);
    }

    private static ForecastDay day(String date, String sunset, int precipitation) {
        return new ForecastDay(date, 2, 1, 12, precipitation, 1, 18, 180, "", sunset);
    }

    private static ForecastHour hour(long time, double pressure) {
        return new ForecastHour(time, 12, 18, 2, 35, pressure);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
