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
        check(PointIcons.shown("Catch", "").equals("fish") && PointIcons.shown("Catch", "icon:hole").equals("hole") && PointIcons.shown("Catch", "\u2605").isEmpty(), "Icon on the marker");
        for (String symbol : new String[]{"", "\u2605", "!", "icon:later", null}) check(PointIcons.fromSymbol(symbol).isEmpty(), "No icon of ours: " + symbol);
        check(PointIcons.isIcon("icon:later") && !PointIcons.isIcon("\u2605"), "Only earlier characters are drawn as text");
        check(PointIcons.label("boat_ramp").equals("Boat ramp") && PointIcons.label("drop-off").equals("Drop-off") && PointIcons.label("car").equals("Parking"), "Captions");
        check(HsvColor.toColor(0, 1, 1) == 0xffff0000 && HsvColor.toColor(120, 1, 1) == 0xff00ff00
                && HsvColor.toColor(240, 1, 1) == 0xff0000ff && HsvColor.toColor(60, 1, 1) == 0xffffff00, "Full colours of the palette");
        check(HsvColor.toColor(77, 0, 1) == 0xffffffff && HsvColor.toColor(77, 1, 0) == 0xff000000, "White and black");
        check(HsvColor.toColor(-120, 1, 1) == 0xff0000ff && HsvColor.toColor(480, 1, 1) == 0xff00ff00, "Hue goes round");
        for (int r = 0; r < 256; r += 15) for (int g = 0; g < 256; g += 15) for (int b = 0; b < 256; b += 15) {
            int color = 0xff000000 | r << 16 | g << 8 | b;
            float[] hsv = HsvColor.fromColor(color);
            check(HsvColor.toColor(hsv[0], hsv[1], hsv[2]) == color, "Every colour finds its place in the palette");
        }
        System.out.println("PASS: " + count + " saved point appearance checks");
    }
}
