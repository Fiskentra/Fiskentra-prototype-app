package com.fiskentra.app.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Planetary Kp index in 3-hour blocks from NOAA SWPC: observed, estimated and predicted. */
public final class GeomagneticForecast {
    public static final long BLOCK_MILLIS = 3 * 3_600_000L;

    public final List<Block> blocks;

    public static final class Block {
        public final long startMillis;
        public final double kp;
        /** "observed", "estimated" or "predicted". */
        public final String kind;

        public Block(long startMillis, double kp, String kind) {
            this.startMillis = startMillis;
            this.kp = kp;
            this.kind = kind == null ? "" : kind;
        }
    }

    public GeomagneticForecast(List<Block> blocks) {
        List<Block> kept = new ArrayList<>();
        for (Block block : blocks) {
            if (block != null && block.startMillis > 0 && Double.isFinite(block.kp) && block.kp >= 0 && block.kp <= 9) {
                kept.add(block);
            }
        }
        kept.sort((left, right) -> Long.compare(left.startMillis, right.startMillis));
        this.blocks = Collections.unmodifiableList(kept);
    }

    /** The block covering {@code millis}, or null. */
    public Block at(long millis) {
        for (Block block : blocks) if (block.startMillis <= millis && millis < block.startMillis + BLOCK_MILLIS) return block;
        return null;
    }

    /**
     * The newest measured block that ended in the {@code maxAgeMillis} before {@code millis}, for gaps in
     * NOAA's feed. Predictions are skipped: an old prediction is not a known value. Null without one.
     */
    public Block lastMeasured(long millis, long maxAgeMillis) {
        Block last = null;
        for (Block block : blocks) {
            long end = block.startMillis + BLOCK_MILLIS;
            if (end <= millis && millis - end <= maxAgeMillis && !"predicted".equals(block.kind)) last = block;
        }
        return last;
    }

    /** Highest block starting in [fromMillis, toMillis), or null. */
    public Block max(long fromMillis, long toMillis) {
        Block best = null;
        for (Block block : blocks) {
            if (block.startMillis < fromMillis || block.startMillis >= toMillis) continue;
            if (best == null || block.kp > best.kp) best = block;
        }
        return best;
    }

    /**
     * NOAA space-weather scale: G1 (minor storm) at Kp 5 up to G5 (extreme) at Kp 9; "" below storm level.
     * Kp comes in thirds and NOAA counts 5- (4.67) as Kp 5, so values are rounded to the nearest whole.
     */
    public static String stormScale(double kp) {
        int level = (int) Math.round(kp) - 4;
        return level >= 1 ? "G" + Math.min(5, level) : "";
    }

    /** Plain-language level: quiet below 4-, active around 4, storm from 5- (G1). */
    public static String level(double kp) {
        if (!stormScale(kp).isEmpty()) return stormScale(kp) + " storm";
        if (Math.round(kp) >= 4) return "active";
        return "quiet";
    }

    public JSONObject toJson() throws Exception {
        JSONArray list = new JSONArray();
        for (Block block : blocks) {
            list.put(new JSONObject().put("start_ms", block.startMillis).put("kp", block.kp).put("kind", block.kind));
        }
        return new JSONObject().put("blocks", list);
    }

    public static GeomagneticForecast fromJson(JSONObject value) {
        JSONArray list = value == null ? null : value.optJSONArray("blocks");
        if (list == null) return null;
        List<Block> blocks = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null) {
                blocks.add(new Block(item.optLong("start_ms", 0), item.optDouble("kp", Double.NaN), item.optString("kind", "")));
            }
        }
        GeomagneticForecast forecast = new GeomagneticForecast(blocks);
        return forecast.blocks.isEmpty() ? null : forecast;
    }
}
