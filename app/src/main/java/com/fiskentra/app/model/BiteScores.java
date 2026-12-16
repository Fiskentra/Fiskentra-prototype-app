package com.fiskentra.app.model;

import org.json.JSONObject;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/**
 * The bite outlook (0–5) of every fish in the hour of a catch, so the forecast can later be compared with
 * what was caught. All fish are kept because the species is often entered, or corrected, after the catch.
 */
public final class BiteScores {
    public static final int MAX = 5;

    /** When the forecast behind the scores was downloaded. */
    public final long forecastAt;
    /** Version of the scoring rules; scores from different versions are not comparable. */
    public final int rules;
    /** Score by species name. */
    public final Map<String, Integer> scores;

    public BiteScores(long forecastAt, int rules, Map<String, Integer> scores) {
        this.forecastAt = forecastAt;
        this.rules = rules;
        this.scores = Collections.unmodifiableMap(new TreeMap<>(scores));
    }

    /** Score of the fish with this name, ignoring case, or -1 when there is none. */
    public int of(String species) {
        if (species == null) return -1;
        String name = species.trim();
        for (Map.Entry<String, Integer> entry : scores.entrySet())
            if (entry.getKey().equalsIgnoreCase(name)) return entry.getValue();
        return -1;
    }

    public JSONObject toJson() throws Exception {
        JSONObject values = new JSONObject();
        for (Map.Entry<String, Integer> entry : scores.entrySet()) values.put(entry.getKey(), entry.getValue().intValue());
        return new JSONObject().put("forecast_at", forecastAt).put("rules", rules).put("scores", values);
    }

    /** Rejects a damaged backup record. Unknown fish and extra keys are fine: a later version may write them. */
    public static void validate(JSONObject value) throws Exception {
        JSONObject values = value.getJSONObject("scores");
        for (Iterator<String> names = values.keys(); names.hasNext(); )
            if (score(values.get(names.next())) < 0) throw new IllegalArgumentException("Invalid bite outlook");
    }

    /** A whole number from 0 to 5, or -1 for anything else. */
    private static int score(Object value) {
        if (!(value instanceof Number)) return -1;
        double number = ((Number) value).doubleValue();
        return number >= 0 && number <= MAX && number == Math.rint(number) ? (int) number : -1;
    }

    /** Null for a missing or unreadable record: it is extra information and must never block a catch. */
    public static BiteScores fromJson(JSONObject value) {
        JSONObject values = value == null ? null : value.optJSONObject("scores");
        if (values == null) return null;
        Map<String, Integer> scores = new TreeMap<>();
        for (Iterator<String> names = values.keys(); names.hasNext(); ) {
            String name = names.next();
            int score = score(values.opt(name));
            if (score >= 0) scores.put(name, score);
        }
        return scores.isEmpty() ? null : new BiteScores(value.optLong("forecast_at", 0), value.optInt("rules", 0), scores);
    }
}
