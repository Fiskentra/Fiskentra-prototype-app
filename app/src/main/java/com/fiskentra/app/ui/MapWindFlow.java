package com.fiskentra.app.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.fiskentra.app.weather.PastWeather;
import com.fiskentra.app.weather.WeatherClient;
import com.fiskentra.app.weather.WindField;

import java.util.LinkedHashMap;
import java.util.Map;

/** Loads the wind around the visible map for {@link WindFlowView}. Use it from the main thread. */
final class MapWindFlow implements AutoCloseable {
    private static final long SETTLE_MILLIS = 600, CHECK_MILLIS = 60_000L, OFFLINE_MILLIS = 10_000L;
    private static final long REFRESH_MILLIS = 15 * 60_000L, RETRY_MILLIS = 60_000L, BUSY_MILLIS = 10 * 60_000L;

    private static final class Loaded {
        final WindField field;
        final long at;
        Loaded(WindField field, long at) { this.field = field; this.at = at; }
        boolean fresh() { return SystemClock.elapsedRealtime() - at < REFRESH_MILLIS && field.usable(System.currentTimeMillis()); }
    }

    /** Recent areas outlive the page, so that returning to the map asks nothing again. */
    private static final Map<String, Loaded> RECENT = new LinkedHashMap<String, Loaded>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Loaded> eldest) { return size() > 12; }
    };
    private static long notBefore;
    /** The service asked for a pause; Retry respects it. */
    private static boolean busy;

    private final WindFlowView view;
    private final WeatherClient weather;
    private final Runnable changed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable check = this::check;
    private Loaded shown;
    private boolean enabled, fetching, closed, scheduled;
    private String status = "";

    MapWindFlow(Context context, WindFlowView view, Runnable onStatusChanged) {
        this.view = view;
        this.weather = new WeatherClient(context);
        this.changed = onStatusChanged;
    }

    void setEnabled(boolean value) {
        if (closed || enabled == value) return;
        enabled = value;
        view.setVisibility(value ? android.view.View.VISIBLE : android.view.View.GONE);
        if (value) areaChanged();
        else { main.removeCallbacks(check); scheduled = false; }
    }

    /** Waits a moment, so that a series of map movements costs one request. */
    void areaChanged() {
        if (closed || !enabled || scheduled) return;
        scheduled = true;
        main.removeCallbacks(check);
        main.postDelayed(check, SETTLE_MILLIS);
    }

    void retry() {
        if (!busy) notBefore = 0;
        areaChanged();
    }

    /** Empty while the streaks are up to date. */
    String status() { return status; }

    private void check() {
        scheduled = false;
        if (closed || !enabled) return;
        main.postDelayed(check, CHECK_MILLIS);
        double[] area = view.visibleArea();
        if (area == null) return;
        if (shown != null && !shown.field.usable(System.currentTimeMillis())) show(null);
        if (serves(shown, area) && shown.fresh()) { setStatus(""); return; }
        for (Loaded recent : RECENT.values()) {
            if (serves(recent, area) && recent.fresh()) { show(recent); setStatus(""); return; }
        }
        WindField.Grid grid = WindField.plan(area[0], area[1], area[2], area[3]);
        if (grid == null) { show(null); setStatus("Wind flow: zoom in"); return; }
        if (fetching || SystemClock.elapsedRealtime() < notBefore) return;
        fetching = true;
        if (shown == null) setStatus("Wind flow: loading");
        weather.fetchWindField(grid, (result, field) -> main.post(() -> {
            fetching = false;
            long now = SystemClock.elapsedRealtime();
            busy = result == PastWeather.Result.BUSY;
            boolean offline = result == PastWeather.Result.OFFLINE;
            if (field == null) notBefore = now + (busy ? BUSY_MILLIS : offline ? OFFLINE_MILLIS : RETRY_MILLIS);
            else RECENT.put(grid.key(), new Loaded(field, now));
            if (closed) return;
            if (field == null) {
                setStatus(offline ? "Wind flow: offline" : "Wind flow: unavailable, trying again later");
                // Looking for a connection costs no request.
                if (offline && enabled && !scheduled) { main.removeCallbacks(check); main.postDelayed(check, OFFLINE_MILLIS); }
                return;
            }
            // The map may have moved on; then this shows the new area or asks about it.
            if (field.usable(System.currentTimeMillis())) { show(RECENT.get(grid.key())); setStatus(""); areaChanged(); }
            else { notBefore = now + RETRY_MILLIS; setStatus("Wind flow: check the phone clock"); }
        }));
    }

    private static boolean serves(Loaded loaded, double[] area) {
        return loaded != null && loaded.field.serves(area[0], area[1], area[2], area[3]);
    }
    private void show(Loaded value) {
        shown = value;
        view.setField(value == null ? null : value.field);
    }
    private void setStatus(String value) {
        if (status.equals(value)) return;
        status = value;
        changed.run();
    }

    @Override public void close() {
        closed = true;
        main.removeCallbacksAndMessages(null);
        weather.close();
        view.setField(null);
    }
}
