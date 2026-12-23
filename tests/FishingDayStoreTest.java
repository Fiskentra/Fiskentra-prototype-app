package com.fiskentra.app.data;

import android.content.SharedPreferences;
import com.fiskentra.app.model.FishingDay;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A damaged fishing-day entry must never cost the user the other entries of the journal. */
public final class FishingDayStoreTest {
    private static int checks;
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }

    private static final class Prefs {
        final Map<String, Object> values = new HashMap<>();
        final SharedPreferences prefs;
        Prefs() {
            prefs = (SharedPreferences) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{SharedPreferences.class}, (proxy, method, args) -> {
                if (method.getName().equals("edit")) {
                    Map<String, Object> pending = new HashMap<>(values);
                    return Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{SharedPreferences.Editor.class}, (editor, edit, input) -> {
                        String n = edit.getName();
                        if (n.startsWith("put")) { pending.put((String) input[0], input[1]); return editor; }
                        if (n.equals("remove")) { pending.remove(input[0]); return editor; }
                        if (n.equals("commit") || n.equals("apply")) { values.clear(); values.putAll(pending); return n.equals("commit") ? true : null; }
                        throw new UnsupportedOperationException(n);
                    });
                }
                if (method.getName().startsWith("get")) return values.getOrDefault(args[0], args[1]);
                throw new UnsupportedOperationException(method.getName());
            });
        }
    }

    private static JSONObject day(long id, long start, long end) throws Exception {
        return new JSONObject().put("id", id).put("started_at", start).put("ended_at", end);
    }

    private static boolean has(List<FishingDay> days, long id) {
        for (FishingDay day : days) if (day.id == id) return true;
        return false;
    }

    private static void lateWeather() throws Exception {
        com.fiskentra.app.model.WeatherSnapshot cold = new com.fiskentra.app.model.WeatherSnapshot(1000, -3, -5, 90, 0, 1000, 5, 90, 71, "", "");
        com.fiskentra.app.model.WeatherSnapshot warm = new com.fiskentra.app.model.WeatherSnapshot(1000, 9, 8, 90, 0, 1000, 5, 90, 1, "", "");
        Prefs prefs = new Prefs();
        prefs.values.put("sessions", new JSONArray().put(day(1, 1_000L, 2_000L)).put(day(2, 3_000L, 0L)).toString());
        FishingDayStore store = new FishingDayStore(prefs.prefs);
        String before = (String) prefs.values.get("sessions");
        check(store.fillWeather(2, cold, true) == null && store.fillWeather(2, cold, false) == null
                && before.equals(prefs.values.get("sessions")), "a running trip is not written");
        FishingDay filled = store.fillWeather(1, cold, false);
        check(filled.endWeather.temperatureC == -3 && filled.startWeather == null && filled.startedAt == 1_000L
                && filled.endedAt == 2_000L, "only the weather of the end changes");
        check(store.fillWeather(1, warm, false) == null && store.all().get(1).endWeather.temperatureC == -3, "saved weather is not replaced");
        check(store.fillWeather(9, cold, true) == null && store.all().size() == 2, "a removed trip does not come back");
    }

    public static void main(String[] args) throws Exception {
        lateWeather();
        // A damaged entry in the middle: the entries after it stay visible.
        Prefs prefs = new Prefs();
        JSONObject broken = new JSONObject().put("id", 2L).put("started_at", "not a time");
        JSONArray stored = new JSONArray().put(day(1, 1_000L, 2_000L)).put(broken)
                .put(day(3, 3_000L, 4_000L)).put("garbage").put(day(4, 5_000L, 6_000L));
        prefs.values.put("sessions", stored.toString());
        FishingDayStore store = new FishingDayStore(prefs.prefs);
        List<FishingDay> all = store.all();
        check(all.size() == 3, "all readable entries are listed, not only those before the damaged one");
        check(has(all, 1) && has(all, 3) && has(all, 4), "entries after the damaged one are listed");
        check(all.get(0).id == 4 && all.get(2).id == 1, "newest first");

        // Writing (start, stop) keeps every readable entry and carries the damaged ones over unchanged.
        FishingDay started = store.start();
        check(store.active() != null && store.active().id == started.id, "a new day starts");
        FishingDay stopped = store.stop();
        check(stopped != null && !stopped.isActive(), "the day stops");
        all = store.all();
        check(all.size() == 4, "no readable entry is lost after writes");
        check(has(all, 1) && has(all, 3) && has(all, 4) && has(all, started.id), "every entry survives writes");
        JSONArray after = new JSONArray((String) prefs.values.get("sessions"));
        check(after.length() == 6, "the two unreadable entries are still stored");
        boolean brokenKept = false, garbageKept = false;
        for (int i = 0; i < after.length(); i++) {
            Object entry = after.get(i);
            if (entry instanceof JSONObject && ((JSONObject) entry).optLong("id") == 2L
                    && "not a time".equals(((JSONObject) entry).optString("started_at"))) brokenKept = true;
            if ("garbage".equals(entry)) garbageKept = true;
        }
        check(brokenKept && garbageKept, "unreadable entries are kept byte-for-byte");
        check(after.toString().equals(new JSONArray(after.toString()).toString()), "stored text stays a JSON array");

        // Updates of a single entry keep the damaged entries too.
        check(store.updateRoute(3, java.util.Arrays.asList(new double[]{56.9, 24.1, 3_500d, 0})) != null, "route update");
        check(new JSONArray((String) prefs.values.get("sessions")).length() == 6, "route update keeps all entries");
        check(store.sessionsOnDate(3_000L).size() >= 1, "sessions on a date still work");

        // Backup still refuses a store that needs recovery instead of publishing a partial journal.
        boolean refused = false;
        try { store.allForBackup(); } catch (IllegalStateException expected) { refused = true; }
        check(refused, "backup refuses a damaged store");

        // Completely unreadable text: the log opens empty and the original text is kept aside on the first write.
        Prefs corrupt = new Prefs();
        corrupt.values.put("sessions", "{broken");
        FishingDayStore damaged = new FishingDayStore(corrupt.prefs);
        check(damaged.all().isEmpty(), "unreadable store opens empty");
        damaged.start();
        String copy = null;
        for (Map.Entry<String, Object> entry : corrupt.values.entrySet()) {
            if (entry.getKey().startsWith(FishingDayStore.UNREADABLE_PREFIX)) copy = (String) entry.getValue();
        }
        check("{broken".equals(copy), "the unreadable original is kept aside");
        check(damaged.all().size() == 1, "the new day is saved");

        // A healthy store is written exactly as before.
        Prefs healthy = new Prefs();
        healthy.values.put("sessions", new JSONArray().put(day(10, 1_000L, 2_000L)).toString());
        FishingDayStore clean = new FishingDayStore(healthy.prefs);
        clean.start();
        check(clean.all().size() == 2, "healthy store keeps both days");
        check(new JSONArray((String) healthy.values.get("sessions")).length() == 2, "no extra entries in a healthy store");
        check(healthy.values.size() == 1, "no copy key in a healthy store");
        check(clean.allForBackup().size() == 2, "healthy store backs up");

        // Bite outlook of a trip: optional, filled once after the trip, kept by every other write.
        Prefs scored = new Prefs();
        JSONObject oldTrip = day(20, 1_000L, 2_000L).put("route", new JSONArray());
        oldTrip.remove("route");
        scored.values.put("sessions", new JSONArray().put(oldTrip).toString());
        FishingDayStore trips = new FishingDayStore(scored.prefs);
        com.fiskentra.app.model.BiteScores hour = new com.fiskentra.app.model.BiteScores(900, 1, java.util.Map.of("Pike", 4, "Roach", 2));
        com.fiskentra.app.model.TripBiteScores scores = com.fiskentra.app.model.TripBiteScores.of(java.util.Map.of(3_600_000L, hour, 10_800_000L, hour), "Pike");
        long active = trips.start().id;
        JSONArray rewritten = new JSONArray((String) scored.values.get("sessions"));
        for (int i = 0; i < 2; i++) if (rewritten.getJSONObject(i).getLong("id") == 20)
            check(rewritten.getJSONObject(i).toString().equals(oldTrip.toString()), "a trip without an outlook is written exactly as before");
        check(trips.fillBiteScores(active, scores) == null, "a running trip has no outlook yet");
        check(trips.fillBiteScores(20, null) == null && trips.fillBiteScores(99, scores) == null, "nothing to fill");
        check(trips.fillBiteScores(20, scores) != null, "a finished trip gets its outlook");
        check(trips.fillBiteScores(20, com.fiskentra.app.model.TripBiteScores.of(java.util.Map.of(3_600_000L, hour), "Roach")) == null, "and keeps the first one");
        trips.updateRoute(20, java.util.Arrays.asList(new double[]{56.9, 24.1, 1_500d, 0})); trips.stop();
        for (FishingDay trip : new FishingDay[]{trips.findForBackup(20), trips.all().get(1)}) {
            check(trip.id == 20 && trip.route.size() == 1 && trip.biteScores.hours == 3 && trip.biteScores.from == 3_600_000L, "the outlook survives other writes");
            check(trip.biteScores.of("pike", 0) == 4 && trip.biteScores.of("Pike", 1) == -1 && trip.biteScores.of("Roach", 2) == 2
                    && trip.biteScores.forecastFish.equals("Pike") && trip.biteScores.forecastAt == 900 && trip.biteScores.rules == 1, "with every value");
        }
        for (String bad : new String[]{"{}", "{\"from\":1,\"scores\":{\"Pike\":\"36\"}}", "{\"from\":1,\"scores\":{\"Pike\":\"33\",\"Roach\":\"3\"}}",
                "{\"from\":1,\"scores\":{\"Pike\":33}}", "{\"from\":1,\"scores\":{\"Pike\":\"\"}}", "{\"scores\":{\"Pike\":\"3\"}}"}) {
            JSONObject row = day(30, 1_000L, 2_000L).put("bite_outlook", new JSONObject(bad));
            scored.values.put("sessions", new JSONArray().put(row).toString());
            check(trips.all().size() == 1 && trips.all().get(0).biteScores == null, "a damaged outlook never hides the trip: " + bad);
        }

        // A recording gets its own day; a day forgotten open earlier never takes over its route.
        java.util.Calendar clock = java.util.Calendar.getInstance();
        clock.set(2026, java.util.Calendar.DECEMBER, 10, 16, 47, 50); clock.set(java.util.Calendar.MILLISECOND, 350);
        long forgotten = clock.getTimeInMillis();
        clock.set(2026, java.util.Calendar.DECEMBER, 22, 18, 8, 0);
        long track = clock.getTimeInMillis(), hours = 3_600_000L;
        Prefs journal = new Prefs();
        journal.values.put("sessions", new JSONArray().put(day(forgotten, forgotten, 0)).toString());
        FishingDayStore log = new FishingDayStore(journal.prefs);
        FishingDay own = log.openFor(track);
        check(own.id == track && own.startedAt == track && own.isActive(), "the recording opens its own day");
        FishingDay closed = log.findForBackup(forgotten);
        check(!closed.isActive() && closed.endedAt - forgotten < 8 * hours && closed.endedAt > forgotten, "the forgotten day closes on its own date");
        String once = (String) journal.values.get("sessions");
        check(log.openFor(track).id == track && once.equals(journal.values.get("sessions")), "asking again changes nothing");
        FishingDay done = log.stop();
        check(done.id == track && log.active() == null, "finishing ends the day of the recording");
        log.updateRoute(done.id, java.util.Arrays.asList(new double[]{56.9, 24.1, track + 1_000d, 0}));
        check(log.findForBackup(track).route.size() == 1 && log.findForBackup(forgotten).route.isEmpty(), "the route is in its own trip only");

        Prefs none = new Prefs();
        check(new FishingDayStore(none.prefs).openFor(track).id == track, "a recording without any day gets one");
        check(new FishingDayStore(none.prefs).all().size() == 1, "and only one");

        for (long before : new long[]{0, 2 * hours, 11 * hours, 17 * hours, -5_000}) {
            Prefs same = new Prefs();
            same.values.put("sessions", new JSONArray().put(day(7, track - before, 0)).toString());
            check(new FishingDayStore(same.prefs).openFor(track).id == 7, "a day of the same trip is kept: " + before);
        }
        clock.set(2026, java.util.Calendar.DECEMBER, 22, 22, 0, 0);
        check(FishingDayStore.sameTrip(clock.getTimeInMillis(), clock.getTimeInMillis() + 4 * hours), "a night trip stays together");
        check(!FishingDayStore.sameTrip(clock.getTimeInMillis(), clock.getTimeInMillis() + 13 * hours), "the next morning is a new trip");

        System.out.println("FishingDayStore checks: " + checks + "/" + checks + " PASS");
    }
}
