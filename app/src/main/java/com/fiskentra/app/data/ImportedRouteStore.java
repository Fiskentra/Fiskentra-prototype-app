package com.fiskentra.app.data;

import android.content.Context;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

/** Reference lines imported from GPX files. They are shown on the map and never become trips. */
public final class ImportedRouteStore {
    public static final int MAX_ROUTES = 50;

    public static final class Route {
        public final long id, importedAt;
        public final String name, sourceKey;
        public final List<List<double[]>> segments;
        Route(long id, long importedAt, String name, String sourceKey, List<List<double[]>> segments) {
            this.id = id; this.importedAt = importedAt; this.name = name; this.sourceKey = sourceKey; this.segments = segments;
        }
        public int pointCount() { int n = 0; for (List<double[]> s : segments) n += s.size(); return n; }
    }

    private final AtomicFile file;

    public ImportedRouteStore(Context context) {
        file = new AtomicFile(new File(context.getFilesDir(), "imported_routes.json"));
    }

    public synchronized List<Route> all() {
        List<Route> out = new ArrayList<>();
        try {
            byte[] bytes = file.getBaseFile().exists() ? file.readFully() : null;
            if (bytes == null) return out;
            JSONArray array = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                JSONObject value = array.optJSONObject(i);
                if (value == null) continue;
                List<List<double[]>> segments = new ArrayList<>();
                JSONArray segs = value.optJSONArray("segments");
                for (int s = 0; segs != null && s < segs.length(); s++) {
                    JSONArray points = segs.optJSONArray(s);
                    List<double[]> segment = new ArrayList<>();
                    for (int p = 0; points != null && p + 1 < points.length(); p += 2)
                        segment.add(new double[]{points.getDouble(p), points.getDouble(p + 1)});
                    if (segment.size() >= 2) segments.add(segment);
                }
                if (!segments.isEmpty())
                    out.add(new Route(value.getLong("id"), value.optLong("imported_at"), value.optString("name", "Imported route"), value.optString("source"), segments));
            }
        } catch (Exception unreadable) {
            // An unreadable file only hides reference lines; it never blocks the map.
        }
        return out;
    }

    /**
     * Adds the lines and returns how many were new. A line whose source key is already stored
     * (same file content and position) is skipped; the oldest routes give way past the limit.
     */
    public synchronized int add(List<String> names, List<String> sourceKeys, List<List<List<double[]>>> lines) {
        List<Route> routes = new ArrayList<>(all());
        java.util.Set<String> known = new java.util.HashSet<>();
        long now = System.currentTimeMillis(), next = now;
        for (Route route : routes) { next = Math.max(next, route.id + 1); if (!route.sourceKey.isEmpty()) known.add(route.sourceKey); }
        int added = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (!known.add(sourceKeys.get(i))) continue;
            routes.add(new Route(next++, now, names.get(i), sourceKeys.get(i), lines.get(i)));
            added++;
        }
        while (routes.size() > MAX_ROUTES) routes.remove(0);
        if (added > 0) write(routes);
        return added;
    }

    public synchronized void delete(long id) {
        List<Route> routes = new ArrayList<>(all());
        routes.removeIf(route -> route.id == id);
        write(routes);
    }

    public synchronized void clear() { write(Collections.emptyList()); }

    private void write(List<Route> routes) {
        FileOutputStream out = null;
        try {
            JSONArray array = new JSONArray();
            for (Route route : routes) {
                JSONArray segments = new JSONArray();
                for (List<double[]> segment : route.segments) {
                    JSONArray points = new JSONArray();
                    for (double[] p : segment) { points.put(p[0]); points.put(p[1]); }
                    segments.put(points);
                }
                array.put(new JSONObject().put("id", route.id).put("imported_at", route.importedAt)
                        .put("name", route.name).put("source", route.sourceKey).put("segments", segments));
            }
            out = file.startWrite();
            out.write(array.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (Exception error) {
            if (out != null) file.failWrite(out);
            throw new IllegalStateException("Could not save imported routes", error);
        }
    }
}
