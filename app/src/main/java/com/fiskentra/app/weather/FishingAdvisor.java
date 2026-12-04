package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.ForecastHour;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** Angling guidance with a source for each target and local solar times where relevant. */
public final class FishingAdvisor {
    enum Period { DUSK, DAYLIGHT, TWILIGHT, EARLY_NIGHT, NIGHT, LOCAL_CONDITIONS }

    private enum Water {
        FRESH("Freshwater"), COAST("Sea & coast"), BOTH("Freshwater & sea");

        final String label;

        Water(String label) { this.label = label; }
    }

    private static final String DANISH_SHOALS =
            "https://fishingindenmark.info/en/fishing-guide/garfish-mackerel-and-herring";
    private static final String DANISH_FLATFISH =
            "https://fishingindenmark.info/en/fishing-guide/flatfish-from-coast-pier-and-harbor";

    private enum Guide {
        PIKE("Pike", Period.DUSK, "Dusk is a time to try for pike.",
                "Anglers caught more northern pike per hour at dusk in one German lake. "
                        + "Kuparinen et al. (2010)\nhttps://doi.org/10.1016/j.fishres.2010.03.011"),
        PERCH("Perch", Period.DAYLIGHT, "Try daylight for European perch.",
                "Radio-tagged European perch in a shallow Danish lake generally moved more during daylight. "
                        + "The peak varied. Jacobsen et al. (2002)\nhttps://doi.org/10.1046/j.1365-2427.2002.01005.x"),
        ZANDER("Zander", Period.TWILIGHT, "Try dawn or dusk for zander.",
                "Adult zander tracked in the Elbe River were most active at twilight. "
                        + "The study measured movement. Horký et al. (2008)\nhttps://doi.org/10.1007/s10750-008-9503-0"),
        TROUT("Trout", Period.EARLY_NIGHT, "Try early night for stream brown or rainbow trout.",
                "Brown and rainbow trout in one Pyrenean stream fed most in the early hours of the night, "
                        + "when drifting prey were available. Elliott (1973)\nhttps://doi.org/10.1007/BF00345047"),
        CARP("Carp", Period.NIGHT, "Try after dark for common carp.",
                "The largest number of common carp landed in 14 angling competitions across four European countries "
                        + "was recorded at night. Žák (2021)\nhttps://doi.org/10.1016/j.fishres.2021.106086"),
        BREAM("Common bream", Period.NIGHT, "Try lake shallows after dark for bream.",
                "A May–October study on Lake Constance reported adult common bream feeding near the bottom "
                        + "in shallow water at night. Schulz & Berg (1987)\nhttps://doi.org/10.1111/j.1095-8649.1987.tb05245.x"),
        ROACH("Roach", Period.TWILIGHT, "Try dawn or dusk for roach.",
                "Radio-tagged roach in two shallow lakes generally moved most at dawn and dusk. "
                        + "Daytime activity differed between the lakes. Jacobsen et al. (2004)\nhttps://doi.org/10.1111/j.0022-1112.2004.00436.x"),
        TENCH("Tench", Period.NIGHT, "Try fishing near the bottom after dark for tench.",
                "In a shallow lake, tagged tench generally foraged on bottom-dwelling prey at night. "
                        + "Perrow et al. (1996)\nhttps://doi.org/10.1111/j.1095-8649.1996.tb01481.x"),
        WELS("Wels catfish", Period.DUSK, "Try dusk for wels catfish in reservoirs.",
                "Tagged European catfish in Portugal’s Belver Reservoir showed frequent bursts of movement at dusk. "
                        + "Activity varied with season and individual fish. Santos et al. (2025)\nhttps://doi.org/10.1111/eff.12817"),
        RUDD("Rudd", Period.DUSK, "On summer evenings, watch for rudd taking insects at the surface.",
                "An Irish angling guide describes surface feeding on summer evenings, when small rises reveal the shoal. "
                        + "Inland Fisheries Ireland\nhttps://fishinginireland.info/2024/coarse-reports/the-river-whispers-13-fly-fishing-for-rudd/"),
        CHUB("Chub", Period.LOCAL_CONDITIONS, "On a canal, look for cover along the far bank, especially tree roots and overhanging branches.",
                "Canal & River Trust describes bankside cover used by chub in English canals.\n"
                        + "https://canalrivertrust.org.uk/things-to-do/fishing/caring-for-our-fish/freshwater-fish-species/chub"),
        DACE("Common dace", Period.TWILIGHT, "Try dawn or dusk for dace in a lowland river.",
                "Tagged dace moved farther at dawn and dusk in an impounded Irish river from late summer into autumn. "
                        + "Barry et al. (2020)\nhttps://doi.org/10.1007/s00027-020-00737-9"),
        GRAYLING("European grayling", Period.DAYLIGHT, "Try daylight for adult grayling in rivers.",
                "England’s species assessment describes adult grayling as generally more active in daylight. "
                        + "JNCC (2019)\nhttps://jncc.gov.uk/jncc-assets/Art17/S1109-EN-Habitats-Directive-Art17-2019.pdf"),
        BURBOT("Burbot", Period.NIGHT, "Try after dark for burbot in lakes.",
                "In Lake Opeongo, Canada, tagged adult burbot typically moved from dusk into the night in the open-water seasons. "
                        + "Carl (1995)\nhttps://www.harkness.ca/PDFs/Contributions%201990s/carl%201995.pdf"),
        ASP("Asp", Period.LOCAL_CONDITIONS, "In summer and autumn, try daylight or twilight on large rivers.",
                "Asp tracked in the Elbe showed seasonal changes in daily movement. Summer and autumn had daytime or twilight peaks. "
                        + "Elbe telemetry study\nhttps://doi.org/10.1080/03949370.2016.1230560"),
        BARBEL("Barbel", Period.LOCAL_CONDITIONS, "For a summer river trip, try early morning or late evening.",
                "Radio-tracked barbel in England’s River Nidd often had two summer activity peaks. Their pattern changed with season. "
                        + "Lucas & Batley (1996)\nhttps://umesc.usgs.gov/data_library/fisheries/fish_passage/lucas.html"),
        CRUCIAN("Crucian carp", Period.LOCAL_CONDITIONS, "Look for shallow water in ponds and slow-flowing rivers.",
                "Canal & River Trust identifies shallow ponds and slow-flowing waters as typical crucian carp habitat.\n"
                        + "https://canalrivertrust.org.uk/things-to-do/fishing/caring-for-our-fish/rare-and-protected-fish/crucian-carp"),

        MACKEREL("Atlantic mackerel", Water.COAST, Period.TWILIGHT, "When shoals are inshore, try first light or sunset from the coast.",
                "Fishing in Denmark recommends early morning and sunset for inshore mackerel when shoals arrive.\n" + DANISH_SHOALS),
        HERRING("Atlantic herring", Water.COAST, Period.LOCAL_CONDITIONS, "In early spring, check piers where herring shoals come within casting range.",
                "Fishing in Denmark describes the spring inshore run and catches from piers throughout the day during the season.\n" + DANISH_SHOALS),
        GARFISH("Garfish", Water.COAST, Period.DAYLIGHT, "In late spring, try sunny daylight hours over shallow coastal weed beds.",
                "Fishing in Denmark describes daytime garfish angling over shallow coastal vegetation during their spring arrival.\n" + DANISH_SHOALS),
        PLAICE("European plaice", Water.COAST, Period.DAYLIGHT, "Try daylight and fish close to the seabed.",
                "ICES describes North Sea plaice feeding on bottom-dwelling prey during daylight. ICES FishMap\n"
                        + "https://www.ices.dk/about-ICES/projects/EU-RFP/EU%20Repository/ICES%20FishMap/ICES%20FishMap%20species%20factsheet-plaice.pdf"),
        FLOUNDER("European flounder", Water.COAST, Period.LOCAL_CONDITIONS, "In a tidal estuary, try flooded mudflats around high water. Check the local tide table.",
                "In Scotland’s Ythan estuary, flounder fed as the tide covered the mudflats, by day and by night. "
                        + "Summers (1980)\nhttps://www.sciencedirect.com/science/article/pii/S0302352480800429"),
        DAB("Common dab", Water.COAST, Period.DAYLIGHT, "Try the seabed in daylight when dab move inshore after spawning.",
                "Fishing in Denmark reports daytime hunting by dab and an inshore feeding migration after spring spawning.\n" + DANISH_FLATFISH),
        SEABASS("European seabass", Water.COAST, Period.TWILIGHT, "Try first light or dusk. Check the tide at your fishing spot.",
                "Inland Fisheries Ireland’s bass angling guide highlights dawn and dusk when the local tide is suitable.\n"
                        + "https://www.fisheriesireland.ie/sites/default/files/migrated/docman/Eng%20Bass%20Web.pdf"),
        COD("Atlantic cod", Water.COAST, Period.NIGHT, "For smaller coastal cod, try shallower water after dark.",
                "Tagged cod on the Norwegian Skagerrak coast used shallower water at night, especially smaller fish. "
                        + "Freitas et al. (2015)\nhttps://doi.org/10.1002/ece3.1496"),
        TURBOT("Turbot", Water.COAST, Period.DAYLIGHT, "Try fishing for turbot in daylight where small fish gather near shore.",
                "Fishing in Denmark describes turbot hunting by day and pursuing fish above the seabed.\n" + DANISH_FLATFISH),
        POLLACK("Pollack", Water.COAST, Period.LOCAL_CONDITIONS, "From shore, look for rocky headlands with deep water within casting range.",
                "Ireland’s North Western Regional Fisheries Board identifies rocky shorelines beside deep water for shore-based pollack fishing.\n"
                        + "https://www.fishinginireland.info/publications/ballina/NWRRFBSeaAnglingGuideSpread.pdf"),

        SALMON("Atlantic salmon", Water.BOTH, Period.LOCAL_CONDITIONS, "On rivers that rise quickly after rain, check the local river gauge for a rise in water level.",
                "Inland Fisheries Ireland describes salmon fishing on western spate rivers where runs depend on increased flows.\n"
                        + "https://fishinginireland.info/wp-content/uploads/2021/11/WAW-WEB-pub.pdf"),
        SEA_TROUT("Sea trout", Water.BOTH, Period.LOCAL_CONDITIONS, "For an estuary trip, check the tide table for your spot. Sea trout can move upriver with the incoming tide.",
                "Ireland’s northwestern sea angling guide describes sea trout shoals moving up estuaries with the tidal flow.\n"
                        + "https://www.fishinginireland.info/publications/ballina/NWRRFBSeaAnglingGuideSpread.pdf");

        final Water water;
        final String nameInApp;
        final Period period;
        final String cue;
        final String source;

        Guide(String nameInApp, Period period, String cue, String source) {
            this(nameInApp, Water.FRESH, period, cue, source);
        }

        Guide(String nameInApp, Water water, Period period, String cue, String source) {
            this.water = water;
            this.nameInApp = nameInApp;
            this.period = period;
            this.cue = cue;
            this.source = source;
        }
    }

    public static final String[] SPECIES;
    static {
        Guide[] guides = Guide.values();
        SPECIES = new String[guides.length];
        for (int i = 0; i < guides.length; i++) SPECIES[i] = guides[i].nameInApp;
    }

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.US);
    private static final DateTimeFormatter DATED_CLOCK = DateTimeFormatter.ofPattern("HH:mm 'on' MMM d", Locale.US);

    private FishingAdvisor() { }

    private static Guide findGuide(String species) {
        for (Guide guide : Guide.values()) {
            if (guide.nameInApp.equals(species)) return guide;
        }
        return null;
    }

    /** Activity period from the species guide, or null for an unknown species. */
    static Period periodFor(String species) {
        Guide guide = findGuide(species);
        return guide == null ? null : guide.period;
    }

    public static String group(String species) {
        Guide guide = findGuide(species);
        return guide == null ? "" : guide.water.label;
    }

    /** Whether the species guide lists the fish for the sea or coast (including fish found in both). */
    public static boolean seaFish(String species) {
        Guide guide = findGuide(species);
        return guide != null && guide.water != Water.FRESH;
    }

    public static String guideSource(String species) {
        Guide guide = findGuide(species);
        return guide == null ? "" : guide.source;
    }

    public static String guidance(String species, ForecastDay day) {
        return guidance(species, day, null);
    }

    /** localNow, when supplied, is in the forecast location's timezone. */
    public static String guidance(String species, ForecastDay day, LocalDateTime localNow) {
        if (day == null) return "No daily forecast for this date.";
        LocalDate date;
        try {
            date = LocalDate.parse(day.date);
        } catch (DateTimeParseException invalidDate) {
            return "Forecast date unavailable.";
        }
        if (localNow != null && date.isBefore(localNow.toLocalDate())) {
            return "This forecast day has passed.";
        }

        Guide guide = findGuide(species);
        if (guide == null) return "Choose a target fish to see its fishing guide.";
        if (guide.period == Period.LOCAL_CONDITIONS) return guide.cue;
        LocalDateTime rise = solarTimeOn(day.sunrise, date);
        LocalDateTime set = solarTimeOn(day.sunset, date);
        return timing(guide.period, guide.cue, rise, set, date, localNow);
    }

    private static String timing(Period period, String cue, LocalDateTime rise, LocalDateTime set,
            LocalDate date, LocalDateTime localNow) {
        if (period == Period.DUSK || period == Period.EARLY_NIGHT) {
            if (set == null) return "No local sunset time for this day. Check the hourly conditions.";
            if (period == Period.DUSK && hasPassed(set, localNow)) {
                return "Local sunset has passed (" + DATED_CLOCK.format(set) + ").";
            }
            return cue + " " + reference("Local sunset", set, localNow, DATED_CLOCK);
        }

        if (rise == null && set == null) return "No local sunrise or sunset for this day. Check the hourly conditions.";
        if (period == Period.NIGHT) {
            // A trip after midnight can still target the night preceding today's sunrise.
            if (rise != null && localNow != null && date.equals(localNow.toLocalDate()) && localNow.isBefore(rise)) {
                return cue + " " + reference("Local sunrise", rise, localNow, CLOCK);
            }
            if (set != null) return cue + " " + reference("Local sunset", set, localNow, CLOCK);
            return cue + " " + reference("Local sunrise", rise, localNow, CLOCK) + " Sunset unavailable.";
        }

        if (rise != null && set != null && rise.isBefore(set)) {
            if (period == Period.DAYLIGHT && hasPassed(rise, localNow)) {
                if (hasPassed(set, localNow)) return "Daylight has ended. " + reference("Local sunset", set, localNow, CLOCK);
                return cue + " Daylight until " + CLOCK.format(set) + ".";
            }
            if (period == Period.TWILIGHT && hasPassed(set, localNow)) {
                return "Today's dawn and dusk reference times were " + CLOCK.format(rise) + " and " + CLOCK.format(set) + ".";
            }
        }
        StringBuilder result = new StringBuilder(cue);
        if (rise != null) result.append(' ').append(reference("Sunrise", rise, localNow, CLOCK));
        if (set != null) result.append(' ').append(reference("Sunset", set, localNow, CLOCK));
        return result.toString();
    }

    private static LocalDateTime solarTimeOn(String value, LocalDate date) {
        if (value.isEmpty()) return null;
        try {
            LocalDateTime time = LocalDateTime.parse(value);
            return time.toLocalDate().equals(date) ? time : null;
        } catch (DateTimeParseException invalidTime) {
            return null;
        }
    }

    private static boolean hasPassed(LocalDateTime time, LocalDateTime now) {
        return now != null && !now.isBefore(time);
    }

    private static String reference(String event, LocalDateTime time, LocalDateTime now, DateTimeFormatter format) {
        return event + (hasPassed(time, now) ? " was at " : " is at ") + format.format(time) + ".";
    }

    /** Signed change between adjacent forecast hours, using actual elapsed time across DST. */
    public static double pressureChangeHpa(ForecastHour previous, ForecastHour current) {
        if (previous == null || current == null || previous.timeMillis <= 0
                || current.timeMillis <= previous.timeMillis
                || current.timeMillis - previous.timeMillis != 3_600_000L) return Double.NaN;
        return current.pressureHpa - previous.pressureHpa;
    }
}
