import com.fiskentra.app.model.PastTripGeometry;
import com.fiskentra.app.model.PastTripPalette;
import java.util.ArrayList;
import java.util.Arrays;

public final class PastTripsTest {
    private static int checks;
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        java.util.List<double[]> route = Arrays.asList(new double[]{10, 10, 1}, new double[]{11, 11, 2},
                new double[]{20, 20, 3, 1}, new double[]{21, 21, 4}, new double[]{Double.NaN, 0, 5},
                new double[]{30, 30, 6}, new double[]{31, 31, 7});
        java.util.List<java.util.List<double[]>> parts = PastTripGeometry.parts(route, 100);
        check(parts.size() == 3, "recording pause and unusable fix both split history lines");
        check(parts.get(0).get(1)[0] == 11 && parts.get(1).get(0)[0] == 20, "no invented connection across recording pause");
        check(parts.get(1).get(1)[0] == 21 && parts.get(2).get(0)[0] == 30, "no invented connection across unusable fix");
        check(!PastTripGeometry.hasLine(Arrays.asList(new double[]{10,10}, new double[]{20,20,3,1})), "isolated fixes do not count as a historical track");
        check(PastTripGeometry.hasLine(route), "real recorded line is eligible");
        ArrayList<double[]> longRoute = new ArrayList<>();
        for (int i = 0; i < 10000; i++) longRoute.add(new double[]{10 + i * .00001, 10, i});
        java.util.List<double[]> reduced = PastTripGeometry.parts(longRoute, 1000).get(0);
        check(reduced.size() <= 1001, "long historical tracks have bounded rendering detail");
        check(reduced.get(0) == longRoute.get(0) && reduced.get(reduced.size() - 1) == longRoute.get(9999), "track simplification preserves endpoints");
        check(longRoute.size() == 10000, "display simplification never edits the stored route");
        long[] tripIds = new long[12];
        for (int i = 0; i < tripIds.length; i++) tripIds[i] = 1788220800000L - i * 86400000L;
        int[] palette = PastTripPalette.slots(tripIds, 12);
        java.util.Set<Integer> unique = new java.util.HashSet<>(); for (int slot : palette) unique.add(slot);
        check(unique.size() == 12, "daily timestamp trip IDs receive distinct colors across the displayed selection");
        check(Arrays.equals(palette, PastTripPalette.slots(tripIds, 12)), "palette assignments are stable for unchanged selected trips");
        for (int slot : palette) check(slot >= 0 && slot < 12, "assigned trip color stays inside palette");
        System.out.println("PASS " + checks + " past trip checks");
    }
}
