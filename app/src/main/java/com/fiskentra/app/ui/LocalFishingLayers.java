package com.fiskentra.app.ui;

import android.content.Context;
import com.fiskentra.app.model.FishingDay;
import com.fiskentra.app.model.PastTripGeometry;
import com.fiskentra.app.model.PastTripPalette;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.gms.maps.model.RoundCap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lines of past trips, independent of point marker and current-track visibility. Call mutations on the UI thread. */
final class LocalFishingLayers implements AutoCloseable {
    static final int MAX_HISTORY_TRIPS = 12;
    private static final int MAX_POINTS_PER_TRIP = 8000;
    private static final int[] COLORS = {0xffffb74d, 0xffab8cff, 0xffef74b5, 0xff70bfff,
            0xff35dfd1, 0xff77d7ab, 0xffff8b71, 0xffc5a5ff, 0xff73d5df, 0xffeec96f, 0xffc78eb0, 0xff9fbe72};
    private final GoogleMap map;
    private final float density;
    private final List<Polyline> historyLines = new ArrayList<>();
    private long historySignature = Long.MIN_VALUE;
    private boolean historyEnabled, closed;
    private List<FishingDay> lastHistoryInput;

    LocalFishingLayers(Context context, GoogleMap map) {
        this.map = map;
        density = context.getResources().getDisplayMetrics().density;
    }

    /** Shows the latest completed trips. */
    void update(boolean history, List<FishingDay> days) {
        if (closed) return;
        boolean historyWasVisible = historyEnabled;
        historyEnabled = history;
        if (!history) {
            if (historyWasVisible) for (Polyline line : historyLines) line.setVisible(false);
            return;
        }
        if (days == lastHistoryInput) {
            if (!historyWasVisible) for (Polyline line : historyLines) line.setVisible(true);
            return;
        }
        lastHistoryInput = days;
        List<FishingDay> eligible = new ArrayList<>();
        if (days != null) for (FishingDay day : days) {
            if (day != null && !day.isActive() && PastTripGeometry.hasLine(day.route)) eligible.add(day);
        }
        eligible.sort(Comparator.comparingLong((FishingDay day) -> day.startedAt).reversed());
        if (eligible.size() > MAX_HISTORY_TRIPS) eligible = new ArrayList<>(eligible.subList(0, MAX_HISTORY_TRIPS));
        long[] ids = new long[eligible.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = eligible.get(i).id;
        int[] paletteSlots = PastTripPalette.slots(ids, COLORS.length);
        long nextSignature = 1;
        for (int i = 0; i < eligible.size(); i++) {
            FishingDay day = eligible.get(i);
            nextSignature = 31 * nextSignature + day.id;
            nextSignature = 31 * nextSignature + paletteSlots[i];
            for (double[] coordinate : day.route) {
                nextSignature = 31 * nextSignature + coordinate.length;
                for (double value : coordinate) nextSignature = 31 * nextSignature + Double.doubleToLongBits(value);
            }
        }
        if (historySignature != nextSignature) {
            removeHistory();
            historySignature = nextSignature;
            for (int i = 0; i < eligible.size(); i++) renderTrip(eligible.get(i), COLORS[paletteSlots[i]]);
        }
        for (Polyline line : historyLines) line.setVisible(true);
    }

    private void renderTrip(FishingDay day, int color) {
        for (List<double[]> coordinates : PastTripGeometry.parts(day.route, MAX_POINTS_PER_TRIP)) {
            List<LatLng> part = new ArrayList<>();
            for (double[] point : coordinates) part.add(new LatLng(point[0], point[1]));
            addHistoryPart(part, color);
        }
    }

    private void addHistoryPart(List<LatLng> part, int color) {
        if (part.size() < 2) return;
        Polyline casing = map.addPolyline(new PolylineOptions().addAll(part).color(0xdd101210).width(6 * density)
                .geodesic(true).startCap(new RoundCap()).endCap(new RoundCap()).zIndex(.9f));
        Polyline line = map.addPolyline(new PolylineOptions().addAll(part).color(color).width(3 * density)
                .geodesic(true).startCap(new RoundCap()).endCap(new RoundCap()).zIndex(1.1f));
        if (casing != null) historyLines.add(casing);
        if (line != null) historyLines.add(line);
    }

    private void removeHistory() { for (Polyline line : historyLines) line.remove(); historyLines.clear(); }
    @Override public void close() { if (closed) return; closed = true; removeHistory(); lastHistoryInput = null; }
}
