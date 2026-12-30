package com.fiskentra.app.model;

/** The drawn marker icons. A point stores its choice as "icon:name"; no choice means the icon of its type. */
public final class PointIcons {
    /** Sighting has an icon of its own that is not offered for other types. */
    public static final String SIGHTING = "sighting";
    private static final String PREFIX = "icon:";
    private static final String[] GROUPS = {"Fish", "Bottom", "Places", "Danger", "Marks"};
    private static final String[][] ICONS = {
            {"fish", "big_fish", "two_fish", "baitfish", "hook", "float"},
            {"rocks", "weeds", "snag", "drop-off", "hole", "hump"},
            {"anchor", "boat_ramp", "pier", "buoy", "bridge", "camp", "parking", "fuel"},
            {"danger", "shallow", "wreck", "nets", "keep_out"},
            {"pin", "flag", "star", "cross", "dot"}};

    private PointIcons() { }

    public static String[] groups() { return GROUPS.clone(); }

    public static String[] icons(int group) { return ICONS[group].clone(); }

    /** The group that offers the icon, or -1. */
    public static int groupOf(String icon) {
        for (int group = 0; group < ICONS.length; group++)
            for (String name : ICONS[group]) if (name.equals(icon)) return group;
        return -1;
    }

    public static String symbol(String icon) { return PREFIX + icon; }

    /** The icon a stored symbol names, or "" for no choice, a character from an earlier version or an unknown name. */
    public static String fromSymbol(String symbol) {
        if (symbol == null || !symbol.startsWith(PREFIX)) return "";
        String icon = symbol.substring(PREFIX.length());
        return groupOf(icon) >= 0 ? icon : "";
    }

    /** An icon name written by any version; it is never drawn as text. */
    public static boolean isIcon(String symbol) { return symbol != null && symbol.startsWith(PREFIX); }

    public static String forType(String type) {
        if (type == null) return "pin";
        switch (type) {
            case "Fishing spot": return "float";
            case "Catch": return "fish";
            case "Bottom": return "rocks";
            case "Launch": return "boat_ramp";
            case "Tackle change": return "hook";
            case "Camp": return "camp";
            case "Hazard": return "danger";
            case "Sighting": return SIGHTING;
            default: return "pin";
        }
    }

    /** The name for a screen reader: "Boat ramp". */
    public static String label(String icon) {
        return Character.toUpperCase(icon.charAt(0)) + icon.substring(1).replace('_', ' ');
    }
}
