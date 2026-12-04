package com.fiskentra.app.weather;

import com.fiskentra.app.model.ForecastHour;
import com.fiskentra.app.model.MarineForecast;
import com.fiskentra.app.model.WeatherForecast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class MarineForecastTest {
    private static final long HOUR = 3_600_000L;
    private static final long START = 1_796_000_000_000L - 1_796_000_000_000L % HOUR;
    private static int checks;

    public static void main(String[] args) throws Exception {
        // A semidiurnal tide: period 12.42 h, amplitude 0.5 m.
        List<MarineForecast.Hour> hours = new ArrayList<>();
        for (int i = 0; i < 48; i++) {
            double level = 0.5 * Math.cos(2 * Math.PI * i / 12.42);
            hours.add(new MarineForecast.Hour(START + i * HOUR, 6 + i * 0.01, level, 0.4));
        }
        MarineForecast tide = new MarineForecast(55.6, 12.6, 6, hours);
        List<MarineForecast.TurningPoint> points = tide.turningPoints(START, START + 48 * HOUR);
        check(points.size() == 7, "about two highs and two lows a day, got " + points.size());
        for (int i = 1; i < points.size(); i++) check(points.get(i).high != points.get(i - 1).high, "highs and lows alternate");
        check(!points.get(0).high && Math.abs(points.get(0).timeMillis - (START + 6 * HOUR)) <= HOUR, "first low near 6 h");
        check(points.get(1).high && points.get(1).seaLevelM > 0.45, "high water level");
        check(tide.turningPoints(START + 10 * HOUR, START + 20 * HOUR).size() == 2, "range filter");

        // A nearly flat Baltic-style curve with 1-2 cm wiggles has no tides.
        List<MarineForecast.Hour> flat = new ArrayList<>();
        for (int i = 0; i < 48; i++) flat.add(new MarineForecast.Hour(START + i * HOUR, 5, -0.2 + (i % 3) * 0.01, 0.1));
        MarineForecast baltic = new MarineForecast(60, 20, 3, flat);
        check(baltic.turningPoints(START, START + 48 * HOUR).size() <= 1, "small wiggles are not tides");

        // Gaps break the series instead of inventing turning points across them.
        List<MarineForecast.Hour> gappy = new ArrayList<>(hours);
        gappy.set(6, new MarineForecast.Hour(START + 6 * HOUR, 6, Double.NaN, 0.4));
        check(new MarineForecast(55.6, 12.6, 6, gappy).turningPoints(START, START + 12 * HOUR).isEmpty(),
                "no turning point next to a missing hour");

        check(tide.at(START + 90 * 60_000L).timeMillis == START + HOUR, "hour slot lookup");
        check(tide.at(START - 1) == null && tide.at(START + 48 * HOUR) == null, "outside the forecast");
        check(tide.hasSeaLevel() && !new MarineForecast(1, 1, 1, Collections.singletonList(
                new MarineForecast.Hour(START, 4, Double.NaN, Double.NaN))).hasSeaLevel(), "sea level presence");

        MarineForecast restored = MarineForecast.fromJson(new JSONObject(tide.toJson().toString()));
        check(restored.hours.size() == 48 && restored.distanceKm == 6
                && restored.hours.get(3).seaLevelM == tide.hours.get(3).seaLevelM, "cache round trip");
        check(MarineForecast.fromJson(null) == null && MarineForecast.fromJson(new JSONObject()) == null, "empty cache");

        // Parsing: a sea cell nearby is kept, a far one or an inland all-null answer is dropped.
        JSONObject near = response(55.625, 12.625, "[5.2,5.2]", "[-0.19,-0.2]", "[0.08,null]");
        MarineForecast parsed = OpenMeteoMarine.parse(near, 55.68, 12.60);
        check(parsed != null && parsed.hours.size() == 2 && parsed.distanceKm < 10, "nearby sea cell");
        check(parsed.hours.get(0).seaSurfaceC == 5.2 && Double.isNaN(parsed.hours.get(1).waveHeightM), "values and gaps");
        check(OpenMeteoMarine.parse(response(54.5, 13.4, "[5]", "[0]", "[0]"), 52.52, 13.40) == null, "far sea cell");
        check(OpenMeteoMarine.parse(response(52.54, 13.37, "[null]", "[null]", "[null]"), 52.52, 13.40) == null,
                "inland cell without values");
        check(OpenMeteoMarine.url(55.68, 12.6).contains("cell_selection=sea"), "request asks for the nearest sea cell");

        // The forecast carries the marine data through its cache.
        WeatherForecast forecast = new WeatherForecast(START, 55.68, 12.6, "Europe/Copenhagen", null,
                Collections.emptyList(), Collections.singletonList(new ForecastHour(START, 4, 10, 3, 0, 1012)));
        WeatherForecast cached = WeatherForecast.fromJson(new JSONObject(forecast.withMarine(tide).toJson().toString()));
        check(cached.marine != null && cached.marine.hours.size() == 48, "forecast cache keeps marine data");
        check(WeatherForecast.fromJson(forecast.toJson()).marine == null, "older caches have no marine data");

        // Sea surface temperature lines up with forecast hours and is labelled as such.
        List<ForecastHour> forecastHours = new ArrayList<>();
        for (int i = 0; i < 50; i++) forecastHours.add(new ForecastHour(START + i * HOUR, 3, 10, 3, 0, 1012));
        WaterTemperature[] sea = WaterTemperature.seaSurface(forecastHours, tide);
        check(sea.length == 50 && sea[10].celsius == 6.1 && sea[49] == null && sea[10].source.equals("sea surface"),
                "sea surface temperature per hour");
        check(WaterTemperature.seaSurface(forecastHours, null)[0] == null, "no marine data");
        check(FishingAdvisor.seaFish("Atlantic mackerel") && FishingAdvisor.seaFish("Sea trout")
                && !FishingAdvisor.seaFish("Carp") && !FishingAdvisor.seaFish("Unknown"), "sea fish from the guide");
        System.out.println("MarineForecast: " + checks + " checks passed");
    }

    private static JSONObject response(double latitude, double longitude, String sst, String level, String waves) throws Exception {
        JSONObject hourly = new JSONObject().put("time", new JSONArray(sst.split(",").length == 1
                        ? "[" + START / 1000 + "]" : "[" + START / 1000 + "," + (START + HOUR) / 1000 + "]"))
                .put("sea_surface_temperature", new JSONArray(sst))
                .put("sea_level_height_msl", new JSONArray(level))
                .put("wave_height", new JSONArray(waves));
        return new JSONObject().put("latitude", latitude).put("longitude", longitude).put("hourly", hourly);
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }
}
