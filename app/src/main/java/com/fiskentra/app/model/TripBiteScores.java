package com.fiskentra.app.model;

import org.json.JSONObject;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/**
 * The bite outlook (0–5) of every fish for each hour of a trip. Hours without a catch are kept too: without them
 * nobody can tell how often a good outlook came true.
 */
public final class TripBiteScores {
    public static final long HOUR = 3_600_000L;
    private static final char UNKNOWN = '-';

    /** When the forecast behind the scores was downloaded. */
    public final long forecastAt;
    /** Version of the scoring rules; scores from different versions are not comparable. */
    public final int rules;
    /** Start of the first hour. */
    public final long from;
    public final int hours;
    /** The fish chosen on the forecast page at that time. It is not necessarily the fish the angler was after. */
    public final String forecastFish;
    /** One character per hour for every fish: a digit, or '-' when the forecast did not cover the hour. */
    private final Map<String, String> scores;

    private TripBiteScores(long forecastAt, int rules, long from, String forecastFish, Map<String, String> scores) {
        this.forecastAt = forecastAt;
        this.rules = rules;
        this.from = from;
        this.forecastFish = forecastFish == null ? "" : forecastFish;
        this.scores = Collections.unmodifiableMap(new TreeMap<>(scores));
        this.hours = scores.values().iterator().next().length();
    }

    /** Joins the scores of single hours, keyed by the start of the hour; null when there are none. */
    public static TripBiteScores of(Map<Long, BiteScores> byHour, String forecastFish) {
        TreeMap<Long, BiteScores> sorted = new TreeMap<>(byHour);
        if (sorted.isEmpty()) return null;
        long from = sorted.firstKey();
        int hours = (int) ((sorted.lastKey() - from) / HOUR) + 1;
        Map<String, char[]> rows = new TreeMap<>();
        for (Map.Entry<Long, BiteScores> hour : sorted.entrySet()) {
            for (Map.Entry<String, Integer> score : hour.getValue().scores.entrySet()) {
                char[] row = rows.get(score.getKey());
                if (row == null) {
                    row = new char[hours];
                    java.util.Arrays.fill(row, UNKNOWN);
                    rows.put(score.getKey(), row);
                }
                row[(int) ((hour.getKey() - from) / HOUR)] = (char) ('0' + score.getValue());
            }
        }
        Map<String, String> scores = new TreeMap<>();
        for (Map.Entry<String, char[]> row : rows.entrySet()) scores.put(row.getKey(), new String(row.getValue()));
        BiteScores first = sorted.firstEntry().getValue();
        return scores.isEmpty() ? null : new TripBiteScores(first.forecastAt, first.rules, from, forecastFish, scores);
    }

    /** Score of a fish in one hour (0 is the first), or -1 when it is not known. */
    public int of(String species, int hour) {
        if (species == null || hour < 0 || hour >= hours) return -1;
        String name = species.trim();
        for (Map.Entry<String, String> entry : scores.entrySet())
            if (entry.getKey().equalsIgnoreCase(name)) {
                char score = entry.getValue().charAt(hour);
                return score == UNKNOWN ? -1 : score - '0';
            }
        return -1;
    }

    /** "3/5", "2–4/5", or "" when nothing is known about this fish. */
    public String range(String species) {
        int low = Integer.MAX_VALUE, high = -1;
        for (int hour = 0; hour < hours; hour++) {
            int score = of(species, hour);
            if (score < 0) continue;
            low = Math.min(low, score);
            high = Math.max(high, score);
        }
        return high < 0 ? "" : (low == high ? "" + high : low + "–" + high) + "/" + BiteScores.MAX;
    }

    public JSONObject toJson() throws Exception {
        JSONObject values = new JSONObject();
        for (Map.Entry<String, String> entry : scores.entrySet()) values.put(entry.getKey(), entry.getValue());
        return new JSONObject().put("forecast_at", forecastAt).put("rules", rules).put("from", from)
                .put("forecast_fish", forecastFish).put("scores", values);
    }

    /** Rejects a damaged backup record. Unknown fish and extra keys are fine: a later version may write them. */
    public static void validate(JSONObject value) {
        if (fromJson(value) == null) throw new IllegalArgumentException("Invalid trip bite outlook");
    }

    /** Null for a missing or damaged record: it is extra information and must never block a trip. */
    public static TripBiteScores fromJson(JSONObject value) {
        JSONObject values = value == null ? null : value.optJSONObject("scores");
        long from = value == null ? 0 : value.optLong("from", 0);
        if (values == null || from <= 0) return null;
        Map<String, String> scores = new TreeMap<>();
        int hours = -1;
        for (Iterator<String> names = values.keys(); names.hasNext(); ) {
            String name = names.next();
            Object row = values.opt(name);
            if (!(row instanceof String) || !((String) row).matches("[0-5-]+")) return null;
            if (hours >= 0 && ((String) row).length() != hours) return null;
            hours = ((String) row).length();
            scores.put(name, (String) row);
        }
        return scores.isEmpty() ? null : new TripBiteScores(value.optLong("forecast_at", 0), value.optInt("rules", 0),
                from, value.optString("forecast_fish"), scores);
    }
}
