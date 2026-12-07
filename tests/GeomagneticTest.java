package com.fiskentra.app.weather;

import com.fiskentra.app.model.GeomagneticForecast;
import com.fiskentra.app.model.WeatherForecast;

import org.json.JSONObject;

import java.time.Instant;
import java.util.Collections;

public final class GeomagneticTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        String feed = "[{\"time_tag\":\"2026-12-04T15:00:00\",\"kp\":2.33,\"observed\":\"observed\",\"noaa_scale\":null},"
                + "{\"time_tag\":\"2026-12-04T18:00:00\",\"kp\":4.67,\"observed\":\"estimated\",\"noaa_scale\":\"G1\"},"
                + "{\"time_tag\":\"2026-12-04T21:00:00\",\"kp\":5.67,\"observed\":\"predicted\",\"noaa_scale\":\"G1\"},"
                + "{\"time_tag\":\"2026-12-05T00:00:00\",\"kp\":null,\"observed\":\"predicted\"},"
                + "{\"time_tag\":\"bad\",\"kp\":3}]";
        GeomagneticForecast kp = NoaaKp.parse(feed);
        check(kp != null && kp.blocks.size() == 3, "valid blocks kept, missing values and bad times dropped");
        long evening = Instant.parse("2026-12-04T19:30:00Z").toEpochMilli();
        check(kp.at(evening).kp == 4.67 && kp.at(evening).kind.equals("estimated"), "block covering an instant");
        check(kp.at(Instant.parse("2026-12-05T03:00:00Z").toEpochMilli()) == null, "no block after the feed");
        check(kp.max(Instant.parse("2026-12-04T00:00:00Z").toEpochMilli(),
                Instant.parse("2026-12-05T00:00:00Z").toEpochMilli()).kp == 5.67, "daily peak");

        String legacy = "[[\"time_tag\",\"kp\",\"observed\",\"noaa_scale\"],[\"2026-12-04 15:00:00\",\"2.33\",\"observed\",null]]";
        GeomagneticForecast old = NoaaKp.parse(legacy);
        check(old != null && old.blocks.size() == 1 && old.blocks.get(0).kp == 2.33, "older row format with a header");
        check(NoaaKp.parse("not json") == null && NoaaKp.parse("[]") == null, "unusable feeds");

        check(GeomagneticForecast.level(2).equals("quiet") && GeomagneticForecast.level(3.67).equals("active")
                && GeomagneticForecast.level(4.33).equals("active") && GeomagneticForecast.level(5).equals("G1 storm")
                && GeomagneticForecast.level(7.33).equals("G3 storm") && GeomagneticForecast.level(9).equals("G5 storm"),
                "NOAA G scale");
        check(GeomagneticForecast.stormScale(4.67).equals("G1") && GeomagneticForecast.stormScale(4.33).isEmpty(),
                "NOAA counts 5- (4.67) as a G1 storm, as its feed's noaa_scale does");

        GeomagneticForecast restored = GeomagneticForecast.fromJson(new JSONObject(kp.toJson().toString()));
        check(restored.blocks.size() == 3 && restored.blocks.get(2).kind.equals("predicted"), "cache round trip");
        WeatherForecast forecast = new WeatherForecast(1, 1, 1, "UTC", null, Collections.emptyList());
        WeatherForecast cached = WeatherForecast.fromJson(new JSONObject(forecast.withGeomagnetic(kp).toJson().toString()));
        check(cached.geomagnetic != null && cached.geomagnetic.blocks.size() == 3, "forecast cache keeps Kp");
        check(WeatherForecast.fromJson(forecast.toJson()).geomagnetic == null, "older caches have no Kp");
        System.out.println("Geomagnetic: " + checks + " checks passed");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
