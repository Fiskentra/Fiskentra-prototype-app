import com.fiskentra.app.model.FishingDay;
import com.fiskentra.app.model.JournalIndex;
import com.fiskentra.app.model.SavedPoint;
import com.fiskentra.app.model.WeatherSnapshot;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;

public final class JournalIndexTest {
    private static final ZoneId RIGA = ZoneId.of("Europe/Riga");
    private static int checks;
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static long at(int month, int day, int hour, int minute) {
        return LocalDateTime.of(2026, month, day, hour, minute).atZone(RIGA).toInstant().toEpochMilli();
    }
    private static WeatherSnapshot weather(long time, double celsius) {
        return new WeatherSnapshot(time, celsius, celsius, 80, 0, 1010, 10, 90, 3, "Europe/Riga", "test");
    }
    private static SavedPoint point(long id, long time, String type, long trip, WeatherSnapshot weather) {
        return new SavedPoint(id, 56.9, 24.1, time, type, "", weather).withTripId(trip);
    }

    public static void main(String[] args) {
        long now = at(12, 23, 12, 0);
        // 15 Nov 22:00 – 16 Nov 02:00, so its second catch falls on the next date.
        FishingDay night = new FishingDay(100, at(11, 15, 22, 0), at(11, 16, 2, 0),
                weather(at(11, 15, 22, 0), 4), weather(at(11, 16, 2, 0), 1));
        FishingDay bare = new FishingDay(200, at(10, 3, 8, 0), at(10, 3, 9, 30));
        SavedPoint early = point(1, at(11, 15, 23, 0), "Catch", 100, null);
        SavedPoint late = point(2, at(11, 16, 1, 0), "Catch", 100, weather(at(11, 16, 1, 0), 2));
        // Saved during the trip but taken out of it by the user.
        SavedPoint detached = point(3, at(11, 15, 23, 30), "Waypoint", 0, null);
        SavedPoint orphan = point(4, at(11, 20, 9, 0), "Hazard", 999, null);
        JournalIndex index = new JournalIndex(Arrays.asList(early, orphan, late, detached),
                Arrays.asList(bare, night), RIGA, now);

        JournalIndex.Day first = index.day(LocalDate.of(2026, 11, 15));
        JournalIndex.Day second = index.day(LocalDate.of(2026, 11, 16));
        check(first.trips.size() == 1 && first.continued.isEmpty(), "trip is listed on its start date");
        check(first.trips.get(0).points.size() == 2 && first.trips.get(0).points.get(0) == late, "trip keeps all points, newest first");
        check(first.trips.get(0).catches() == 2 && first.catches() == 1, "trip and date catches are counted separately");
        check(first.loose.size() == 1 && first.loose.get(0) == detached, "a detached point is not put back by time");
        check(second.trips.isEmpty() && second.continued.size() == 1 && second.hasTrip(), "a night trip continues on the next date");
        check(second.loose.isEmpty() && second.catches() == 1, "the later catch is not loose");
        check(first.weather.temperatureC == 4, "date weather ignores the next day's reading");
        check(second.weather.temperatureC == 2, "date weather is the earliest of that date");
        check(index.day(LocalDate.of(2026, 11, 20)).loose.get(0) == orphan, "a point of an unknown trip stays visible");
        check(index.day(LocalDate.of(2026, 10, 3)).hasTrip() && index.day(LocalDate.of(2026, 10, 3)).points.isEmpty(), "a trip without points marks its date");
        check(index.day(LocalDate.of(2026, 11, 17)) == null, "an empty date has no entries");

        check(index.days().size() == 4 && index.days().get(0).date.getDayOfMonth() == 20, "all days newest first");
        check(index.days(YearMonth.of(2026, 11)).size() == 3, "month days");
        check(index.days(YearMonth.of(2026, 12)).isEmpty(), "empty month");
        JournalIndex.Totals november = index.totals(index.days(YearMonth.of(2026, 11)));
        check(november.trips == 1 && november.catches == 2 && november.moments == 4, "month totals count each entry once");
        check(november.fishingMs == 4 * 3_600_000L, "time fishing");
        check(index.nearestMonth(YearMonth.of(2026, 12)).equals(YearMonth.of(2026, 11)), "nearest earlier month");
        check(index.nearestMonth(YearMonth.of(2026, 9)).equals(YearMonth.of(2026, 10)), "nearest later month");

        // Entries at both edges of a month, and the short day of the clock change.
        JournalIndex edges = new JournalIndex(Arrays.asList(point(5, at(3, 1, 0, 0), "Camp", 0, null),
                point(6, at(3, 31, 23, 59), "Camp", 0, null), point(7, at(3, 29, 4, 0), "Camp", 0, null),
                point(8, at(4, 1, 0, 0), "Camp", 0, null)), Collections.emptyList(), RIGA, now);
        check(edges.days(YearMonth.of(2026, 3)).size() == 3, "first and last day belong to their month");

        FishingDay open = new FishingDay(300, now - 3_600_000L, 0);
        JournalIndex active = new JournalIndex(Collections.emptyList(), Collections.singletonList(open), RIGA, now);
        check(active.totals(active.days()).fishingMs == 3_600_000L, "an active trip counts until now");
        // A recording left running for days marks every date it covered but is counted once.
        FishingDay lasting = new FishingDay(400, at(11, 28, 10, 0), at(12, 3, 0, 0));
        JournalIndex span = new JournalIndex(Collections.emptyList(), Collections.singletonList(lasting), RIGA, now);
        check(span.days().size() == 5 && span.day(LocalDate.of(2026, 12, 3)) == null, "a trip ending at midnight does not mark the next date");
        check(span.day(LocalDate.of(2026, 12, 2)).continued.size() == 1, "every covered date is marked");
        check(span.totals(span.days()).trips == 1, "a long trip is one trip");
        JournalIndex empty = new JournalIndex(Collections.emptyList(), Collections.emptyList(), RIGA, now);
        check(empty.days().isEmpty() && empty.nearestMonth(YearMonth.of(2026, 12)) == null, "empty journal");
        System.out.println("JournalIndex checks: " + checks + "/" + checks + " PASS");
    }
}
