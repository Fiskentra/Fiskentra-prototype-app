package com.fiskentra.app.weather;

import com.fiskentra.app.model.WindLayerPolicy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/** Current wind on a small regular grid around the visible map, with values between its nodes interpolated. */
public final class WindField {
    /** Open-Meteo counts every node as one call. */
    static final int MAX_NODES = 36;
    /** Weather models are not finer than this, so closer zooms share one grid. */
    private static final double[] STEPS = {.1, .2, .5, 1, 2, 5, 10, 20, 30};
    private static final double MARGIN = .25;

    /** The nodes to ask for. The grid is fixed to the globe, so nearby views ask the same question. */
    public static final class Grid {
        public final double step;
        final long south, west;
        final int rows, columns;

        private Grid(double step, long south, long west, int rows, int columns) {
            this.step = step;
            this.south = south;
            this.west = west;
            this.rows = rows;
            this.columns = columns;
        }

        public String key() { return step + "/" + south + "/" + west + "/" + rows + "/" + columns; }

        String url() {
            StringBuilder latitudes = new StringBuilder(), longitudes = new StringBuilder();
            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < columns; column++) {
                    String comma = row + column == 0 ? "" : ",";
                    double latitude = Math.max(-89, Math.min(89, (south + row) * step));
                    latitudes.append(comma).append(String.format(Locale.US, "%.1f", latitude));
                    longitudes.append(comma).append(String.format(Locale.US, "%.1f", wrap((west + column) * step)));
                }
            }
            return "https://api.open-meteo.com/v1/forecast?latitude=" + latitudes + "&longitude=" + longitudes
                    + "&current=wind_speed_10m,wind_direction_10m&wind_speed_unit=kmh&timeformat=unixtime&timezone=GMT"
                    + "&forecast_days=1";
        }

        /** Whether the area lies inside; its east may exceed 180 when it crosses the date line. */
        boolean covers(double areaSouth, double areaWest, double areaNorth, double areaEast) {
            double left = offset(areaWest);
            return areaSouth >= south * step && areaNorth <= (south + rows - 1) * step
                    && left + (areaEast - areaWest) <= (columns - 1) * step;
        }

        /** Degrees east of the western edge, from 0 to 360. */
        private double offset(double longitude) {
            double degrees = (longitude - west * step) % 360;
            return degrees < 0 ? degrees + 360 : degrees;
        }
    }

    public final Grid grid;
    public final long observedAt;
    private final double[] east, north;

    private WindField(Grid grid, long observedAt, double[] east, double[] north) {
        this.grid = grid;
        this.observedAt = observedAt;
        this.east = east;
        this.north = north;
    }

    /** The finest grid within the request budget that surrounds the area; null for an unusable or too large area. */
    public static Grid plan(double south, double west, double north, double east) {
        if (!Double.isFinite(south + west + north + east) || north <= south || east <= west || east - west >= 360) return null;
        double rowMargin = (north - south) * MARGIN, columnMargin = (east - west) * MARGIN;
        for (double step : STEPS) {
            long bottom = (long) Math.floor((south - rowMargin) / step), top = (long) Math.ceil((north + rowMargin) / step);
            long left = (long) Math.floor((west - columnMargin) / step), right = (long) Math.ceil((east + columnMargin) / step);
            long rows = top - bottom + 1, columns = right - left + 1;
            if (rows * columns <= MAX_NODES) return new Grid(step, bottom, left, (int) rows, (int) columns);
        }
        return null;
    }

    /** Whether this field still serves the area: it surrounds it and a new one would not be finer. */
    public boolean serves(double south, double west, double north, double east) {
        Grid ideal = plan(south, west, north, east);
        return ideal != null && ideal.step >= grid.step && grid.covers(south, west, north, east);
    }

    public boolean usable(long now) { return WindLayerPolicy.usable(observedAt, 0, 0, now); }

    /** Reads the answer, one entry per node in the order of the request; nodes without wind stay empty. */
    static WindField parse(Grid grid, JSONArray answer) throws JSONException {
        int count = grid.rows * grid.columns;
        if (answer.length() != count) throw new JSONException("Unexpected number of places");
        double[] east = new double[count], north = new double[count];
        long oldest = Long.MAX_VALUE;
        int known = 0;
        for (int i = 0; i < count; i++) {
            east[i] = north[i] = Double.NaN;
            JSONObject current = answer.getJSONObject(i).optJSONObject("current");
            if (current == null) continue;
            double speed = current.optDouble("wind_speed_10m"), from = current.optDouble("wind_direction_10m");
            long time = current.optLong("time") * 1_000L;
            if (!Double.isFinite(speed) || speed < 0 || !Double.isFinite(from) || time <= 0) continue;
            // The direction says where wind comes from; the vector points where it goes.
            double to = Math.toRadians(WindLayerPolicy.flowBearing((int) Math.round(from)));
            east[i] = speed / 3.6 * Math.sin(to);
            north[i] = speed / 3.6 * Math.cos(to);
            oldest = Math.min(oldest, time);
            known++;
        }
        if (known == 0) throw new JSONException("No wind");
        return new WindField(grid, oldest, east, north);
    }

    /** Writes metres per second towards east and north; false where the wind is unknown. */
    public boolean sample(double latitude, double longitude, double[] result) {
        double y = latitude / grid.step - grid.south, x = grid.offset(longitude) / grid.step;
        if (!(y >= 0 && x >= 0 && y <= grid.rows - 1 && x <= grid.columns - 1)) return false;
        int row = Math.min((int) y, grid.rows - 2), column = Math.min((int) x, grid.columns - 2);
        double up = y - row, right = x - column;
        int node = row * grid.columns + column;
        result[0] = between(east, node, right, up);
        result[1] = between(north, node, right, up);
        return Double.isFinite(result[0]) && Double.isFinite(result[1]);
    }

    private double between(double[] values, int node, double right, double up) {
        double lower = values[node] * (1 - right) + values[node + 1] * right;
        double upper = values[node + grid.columns] * (1 - right) + values[node + grid.columns + 1] * right;
        return lower * (1 - up) + upper * up;
    }

    private static double wrap(double longitude) {
        double degrees = (longitude + 180) % 360;
        return (degrees < 0 ? degrees + 360 : degrees) - 180;
    }
}
