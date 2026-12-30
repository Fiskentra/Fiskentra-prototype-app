package com.fiskentra.app.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The drawn marker icons, grouped by point type. No icon is in two groups; the first one is the icon
 * of the type. A point stores its choice as "icon:name"; no choice means the icon of its type.
 */
public final class PointIcons {
    private static final String PREFIX = "icon:";
    private static final List<String> WAYPOINT = Arrays.asList("pin", "circle", "diamond", "cross", "star", "favorite");
    /** Offered by 0.30.64 and 0.30.65; a point saved with one of them keeps it. */
    private static final List<String> EARLIER = Arrays.asList(
            "flag", "dot", "big_fish", "baitfish", "parking", "buoy", "danger", "shallow", "nets", "keep_out");

    private static final List<String> COMMON = Arrays.asList("pin", "float", "fish", "rocks", "anchor", "snag", "boat_ramp", "warning");

    private PointIcons() { }

    /** The icons used most, most used first; common ones fill the places that are left. At most eight. */
    public static List<String> frequent(List<String> used, int count) {
        List<String> ranked = new ArrayList<>();
        for (String icon : used) if (!icon.isEmpty() && !ranked.contains(icon)) ranked.add(icon);
        ranked.sort((a, b) -> Collections.frequency(used, b) - Collections.frequency(used, a));
        for (String icon : COMMON) if (!ranked.contains(icon)) ranked.add(icon);
        return new ArrayList<>(ranked.subList(0, count));
    }

    /** The user's own icons as stored ("pin,fish,hole"). Without a stored choice, or in places it leaves open, the icons used most. */
    public static List<String> favorites(String stored, List<String> used, int count) {
        List<String> icons = new ArrayList<>();
        if (stored != null) for (String icon : stored.split(","))
            if (icons.size() < count && !icons.contains(icon) && !fromSymbol(PREFIX + icon).isEmpty()) icons.add(icon);
        for (String icon : frequent(used, count)) if (icons.size() < count && !icons.contains(icon)) icons.add(icon);
        return icons;
    }

    /** Puts the icon in the place. An icon that already has a place changes places with the one it replaces. */
    public static void place(List<String> icons, int place, String icon) {
        int other = icons.indexOf(icon);
        if (other >= 0) icons.set(other, icons.get(place));
        icons.set(place, icon);
    }

    /** The icon a marker shows, or "" for a character from an earlier version. */
    public static String shown(String type, String symbol) {
        return symbol == null || symbol.isEmpty() ? forType(type) : fromSymbol(symbol);
    }

    /** The group of the type, its own icon first. */
    public static List<String> icons(String type) {
        if (type == null) return WAYPOINT;
        switch (type) {
            case "Fishing spot": return Arrays.asList("float", "school", "two_fish", "anchor", "flag_buoy", "bridge", "dam");
            case "Catch": return Arrays.asList("fish", "panfish", "pike");
            case "Bottom": return Arrays.asList("rocks", "weeds", "snag", "drop-off", "hole", "hump");
            case "Launch": return Arrays.asList("boat_ramp", "boat", "pier", "car", "fuel");
            case "Tackle change": return Arrays.asList("hook", "tools", "store");
            case "Camp": return Arrays.asList("camp", "table", "house", "food", "toilet");
            case "Hazard": return Arrays.asList("warning", "skull", "wreck", "stop", "divers", "swimmers");
            case "Sighting": return Arrays.asList("sighting", "photo", "birds", "tree", "mountains", "tracks");
            default: return WAYPOINT;
        }
    }

    public static String forType(String type) { return icons(type).get(0); }

    public static String symbol(String icon) { return PREFIX + icon; }

    /** The icon a stored symbol names, or "" for no choice, a character from an earlier version or an unknown name. */
    public static String fromSymbol(String symbol) {
        if (!isIcon(symbol)) return "";
        String icon = symbol.substring(PREFIX.length());
        if (EARLIER.contains(icon)) return icon;
        for (String type : PointMetadata.TYPES) if (icons(type).contains(icon)) return icon;
        return "";
    }

    /** An icon name written by any version; it is never drawn as text. */
    public static boolean isIcon(String symbol) { return symbol != null && symbol.startsWith(PREFIX); }

    /** The caption under the icon: "Boat ramp". */
    public static String label(String icon) {
        if ("car".equals(icon)) return "Parking";
        if ("skull".equals(icon)) return "High risk";
        return Character.toUpperCase(icon.charAt(0)) + icon.substring(1).replace('_', ' ');
    }
}
