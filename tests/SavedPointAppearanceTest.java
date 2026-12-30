import com.fiskentra.app.model.*;

public final class SavedPointAppearanceTest {
    private static int count;
    private static void check(boolean value, String name) { count++; if (!value) throw new AssertionError(name); }
    public static void main(String[] args) {
        SavedPoint old = new SavedPoint(1, 56.9, 24.1, 1234, "Catch", "notes");
        check(old.size == 18 && old.color == 0 && old.symbol.isEmpty(), "Old point defaults");
        SavedPoint point = old.withAppearance("My lake", "!", 0xfff67267, 26);
        check(point.id == old.id && point.latitude == old.latitude && point.timestamp == old.timestamp, "Appearance never moves a point");
        check(old.title.isEmpty(), "Original remains immutable");
        SavedPoint weather = point.withWeather(null);
        check(weather.color == point.color && weather.size == point.size && weather.symbol.equals("!"), "Weather enrichment preserves marker");
        SavedPoint catchPoint = point.withCatchDetails(new CatchDetails("Pike", 50, 2, "Lure", "Notes", true, ""));
        check(catchPoint.color == point.color && catchPoint.size == point.size, "Catch editing preserves appearance");
        SavedPoint metadata = catchPoint.withMetadata("Renamed", "Waypoint", "New note");
        check(metadata.symbol.equals("!") && metadata.title.equals("Renamed"), "Metadata editing preserves symbol");
        SavedPoint edited = metadata.withAppearance("Camp", "*", 0xff68c4ff, 12);
        check(edited.catchDetails == catchPoint.catchDetails && edited.note.equals("New note"), "Appearance preserves catch and notes");
        check(point.withAppearance("", null, 0, 200).size == 48, "Maximum size bounded");
        check(point.withAppearance("", null, 0, -1).size == 8, "Minimum size bounded");
        for (int percent = 0; percent <= 100; percent += SavedPoint.SIZE_STEP) {
            int size = SavedPoint.sizeFromPercent(percent);
            check(point.withAppearance("", null, 0, size).size == size, "Size is stored as chosen");
            check(SavedPoint.percentFromSize(size) == percent, "Size reads back as chosen");
        }
        check(SavedPoint.sizeFromPercent(25) == 18, "The usual size is 25");
        check(SavedPoint.percentFromSize(12) == 10 && SavedPoint.percentFromSize(26) == 45, "Earlier small and large sizes");
        java.util.Set<String> icons = new java.util.HashSet<>();
        for (String type : PointMetadata.TYPES) {
            check(PointIcons.forType(type).equals(PointIcons.icons(type).get(0)), "The row starts with the icon of the type: " + type);
            for (String icon : PointIcons.icons(type)) {
                check(icons.add(icon), "No other type offers the icon: " + icon);
                check(PointIcons.fromSymbol(PointIcons.symbol(icon)).equals(icon), "Icon reads back as chosen: " + icon);
            }
        }
        check(icons.size() == 47, "Forty-seven icons");
        for (String icon : new String[]{"flag", "dot", "big_fish", "baitfish", "parking", "buoy", "danger", "shallow", "nets", "keep_out"})
            check(!icons.contains(icon) && PointIcons.fromSymbol("icon:" + icon).equals(icon), "Icon of 0.30.65 stays on its point: " + icon);
        check(PointIcons.frequent(java.util.Collections.emptyList(), 5).equals(java.util.Arrays.asList("pin", "float", "fish", "rocks", "anchor")), "Common icons before any point is saved");
        check(PointIcons.frequent(java.util.Arrays.asList("fish", "hole", "", "hole", "", ""), 5).equals(java.util.Arrays.asList("hole", "fish", "pin", "float", "rocks")), "Most used icons first");
        java.util.List<String> none = java.util.Collections.emptyList();
        check(PointIcons.favorites("", none, 5).equals(PointIcons.frequent(none, 5)), "Icons used most until the user changes them");
        check(PointIcons.favorites("hole,later,hole,fish", none, 5).equals(java.util.Arrays.asList("hole", "fish", "pin", "float", "rocks")), "Unknown and repeated favorites are filled up");
        java.util.List<String> five = PointIcons.favorites("pin,fish,rocks,anchor,snag", none, 5);
        PointIcons.place(five, 2, "hole");
        check(String.join(",", five).equals("pin,fish,hole,anchor,snag"), "New icon takes the place");
        PointIcons.place(five, 0, "snag");
        check(String.join(",", five).equals("snag,fish,hole,anchor,pin"), "Favorites change places");
        PointIcons.place(five, 1, "fish");
        check(String.join(",", five).equals("snag,fish,hole,anchor,pin"), "Same icon in its own place");
        check(PointIcons.shown("Catch", "").equals("fish") && PointIcons.shown("Catch", "icon:hole").equals("hole") && PointIcons.shown("Catch", "\u2605").isEmpty(), "Icon on the marker");
        for (String symbol : new String[]{"", "\u2605", "!", "icon:later", null}) check(PointIcons.fromSymbol(symbol).isEmpty(), "No icon of ours: " + symbol);
        check(PointIcons.isIcon("icon:later") && !PointIcons.isIcon("\u2605"), "Only earlier characters are drawn as text");
        check(PointIcons.label("boat_ramp").equals("Boat ramp") && PointIcons.label("drop-off").equals("Drop-off") && PointIcons.label("car").equals("Parking"), "Captions");
        System.out.println("PASS: " + count + " saved point appearance checks");
    }
}
