package com.fiskentra.app.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class WindFieldTest {
    private static final long NOW = 1_800_000_000_000L;
    private static int checks;
    private static void check(boolean ok, String description) {
        checks++;
        if (!ok) throw new AssertionError(description);
    }
    private static JSONObject node(double speedKmh, double from) {
        return new JSONObject().put("current", new JSONObject().put("time", NOW / 1000).put("wind_speed_10m", speedKmh).put("wind_direction_10m", from));
    }
    private static JSONArray answer(WindField.Grid grid, double speedKmh, double from) {
        JSONArray all = new JSONArray();
        for (int i = 0; i < grid.rows * grid.columns; i++) all.put(node(speedKmh, from));
        return all;
    }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-6; }

    public static void main(String[] args) throws Exception {
        double[] wind = new double[2];
        WindField.Grid close = WindField.plan(57.00, 24.00, 57.03, 24.02);
        check(close.step == .1, "a harbour uses the finest grid");
        for (double span = .001; span < 170; span *= 1.3) {
            WindField.Grid grid = WindField.plan(Math.max(-85, 10 - span / 2), 20, Math.min(85, 10 + span / 2), 20 + span);
            if (grid == null) continue;
            check(grid.rows * grid.columns <= WindField.MAX_NODES && grid.rows > 1 && grid.columns > 1, "request budget");
            check(grid.covers(Math.max(-85, 10 - span / 2), 20, Math.min(85, 10 + span / 2), 20 + span), "the area is surrounded");
            WindField field = WindField.parse(grid, answer(grid, 36, 270));
            check(field.serves(Math.max(-85, 10 - span / 2), 20, Math.min(85, 10 + span / 2), 20 + span), "an answer ends the question");
        }
        check(WindField.plan(57, 24, 57, 24) == null && WindField.plan(Double.NaN, 24, 57, 25) == null, "no area, no request");
        check(WindField.plan(-85, -180, 85, 179.9) == null, "the whole world is too large");
        check(close.key().equals(WindField.plan(57.001, 24.001, 57.031, 24.021).key()), "a small move asks the same question");
        String url = close.url();
        check(url.split("latitude=")[1].split("&")[0].split(",").length == close.rows * close.columns, "one latitude per node");
        check(!url.contains(",,") && !url.contains("=,") && !url.contains("E"), "plain numbers");

        WindField west = WindField.parse(close, answer(close, 36, 270));
        check(west.sample(57.01, 24.01, wind) && near(wind[0], 10) && near(wind[1], 0), "west wind blows east, in m/s");
        check(WindField.parse(close, answer(close, 18, 0)).sample(57.01, 24.01, wind) && near(wind[0], 0) && near(wind[1], -5), "north wind blows south");
        check(!west.sample(60, 24.01, wind) && !west.sample(57.01, 30, wind), "nothing outside the grid");
        check(west.serves(57.0, 24.0, 57.03, 24.02) && !west.serves(58, 24, 58.03, 24.02), "another place needs new data");
        WindField wide = WindField.parse(WindField.plan(50, 10, 60, 30), answer(WindField.plan(50, 10, 60, 30), 36, 270));
        check(!wide.serves(57.0, 24.0, 57.03, 24.02), "closer zoom gets finer data");
        check(west.usable(NOW + 60 * 60_000L) && !west.usable(NOW + 61 * 60_000L), "old wind is not shown");

        JSONArray mixed = new JSONArray();
        for (int i = 0; i < close.rows * close.columns; i++) mixed.put(node(i % close.columns == 0 ? 0 : 36, 270));
        WindField change = WindField.parse(close, mixed);
        double edge = close.west * close.step;
        check(change.sample(57.01, edge + .05, wind) && near(wind[0], 5), "between two nodes the wind is in between");

        WindField.Grid pacific = WindField.plan(-18, 179.5, -17, 180.5);
        WindField crossing = WindField.parse(pacific, answer(pacific, 36, 270));
        check(!pacific.url().contains("180.5") && pacific.url().contains("-179."), "longitudes stay within 180");
        check(crossing.sample(-17.5, 180.2, wind) && crossing.sample(-17.5, -179.8, wind) && crossing.sample(-17.5, 179.8, wind), "both sides of the date line");
        check(crossing.serves(-18, -180.5, -17, -179.5), "the same place, counted the other way round");

        JSONArray gap = answer(close, 36, 270);
        for (int i = 0; i < gap.length(); i++) if (i != 0) gap.put(i, new JSONObject().put("current", new JSONObject().put("time", NOW / 1000).put("wind_speed_10m", JSONObject.NULL)));
        check(!WindField.parse(close, gap).sample(57.01, 24.01, wind), "missing data is not calm");
        for (JSONArray bad : new JSONArray[]{new JSONArray(), new JSONArray().put(node(1, 1)), allEmpty(close)}) {
            try { WindField.parse(close, bad); check(false, "a wrong answer is refused"); } catch (JSONException expected) { checks++; }
        }
        System.out.println("WindField: " + checks + " checks passed");
    }
    private static JSONArray allEmpty(WindField.Grid grid) {
        JSONArray all = new JSONArray();
        for (int i = 0; i < grid.rows * grid.columns; i++) all.put(new JSONObject());
        return all;
    }
}
