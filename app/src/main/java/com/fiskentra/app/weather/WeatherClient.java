package com.fiskentra.app.weather;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import com.fiskentra.app.model.WeatherSnapshot;
import com.fiskentra.app.model.WeatherForecast;
import com.fiskentra.app.model.WindLayerPolicy;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Retrieves current conditions from Open-Meteo and keeps a short local cache. */
public final class WeatherClient {
    public interface Listener {
        void onResult(WeatherSnapshot weather, String message);
    }

    public interface ForecastListener {
        void onResult(WeatherForecast forecast, String message);
    }

    private static final String PREFS = "fiskentra_weather_cache";
    private static final String KEY_WEATHER = "weather";
    private static final String KEY_LATITUDE = "latitude";
    private static final String KEY_LONGITUDE = "longitude";
    private static final String KEY_FETCHED_AT = "fetched_at";
    private static final String KEY_FORECAST = "forecast";
    private static final long CACHE_MAX_AGE_MS = 15L * 60L * 1_000L;
    private static final float CACHE_MAX_DISTANCE_METERS = 5_000f;
    public static final long FORECAST_CACHE_MAX_AGE_MS = 30L * 60L * 1_000L;
    public static final float FORECAST_CACHE_MAX_DISTANCE_METERS = 10_000f;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ConnectivityManager connectivityManager;
    private final SharedPreferences prefs;

    public WeatherClient(Context context) {
        Context application = context.getApplicationContext();
        connectivityManager = (ConnectivityManager) application
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        prefs = application.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void fetch(double latitude, double longitude, Listener listener) {
        WeatherSnapshot cached = cached(latitude, longitude);
        if (cached != null) {
            listener.onResult(cached, "Weather loaded from recent cache");
            return;
        }
        if (!hasInternetRoute()) {
            listener.onResult(null, "Weather unavailable offline");
            return;
        }

        executor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                // Another queued request may have populated the shared cache while this one waited.
                WeatherSnapshot queuedCache = cached(latitude, longitude);
                if (queuedCache != null) {
                    listener.onResult(queuedCache, "Weather loaded from recent cache");
                    return;
                }
                String endpoint = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast"
                                + "?latitude=%.6f&longitude=%.6f"
                                + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,"
                                + "precipitation,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m"
                                + "&temperature_unit=celsius&wind_speed_unit=kmh"
                                + "&precipitation_unit=mm&timeformat=unixtime&timezone=auto&forecast_days=1",
                        latitude, longitude);
                connection = (HttpURLConnection) new URL(endpoint).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(5_000);
                connection.setReadTimeout(5_000);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    listener.onResult(null, "Weather: Open-Meteo HTTP " + status);
                    return;
                }
                JSONObject root = new JSONObject(read(connection.getInputStream()));
                WeatherSnapshot weather = OpenMeteoForecast.current(root);
                cache(latitude, longitude, weather);
                listener.onResult(weather, "Weather added from Open-Meteo");
            } catch (Exception error) {
                listener.onResult(null, failureMessage(error));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    /** Hourly weather of the date and place of an entry that has none; the answer is null unless ANSWERED. */
    public void fetchPast(PastWeather.Gap gap, java.util.function.BiConsumer<PastWeather.Result, JSONObject> listener) {
        if (!hasInternetRoute()) {
            listener.accept(PastWeather.Result.OFFLINE, null);
            return;
        }
        executor.execute(() -> {
            HttpURLConnection connection = null;
            JSONObject answer = null;
            PastWeather.Result result = PastWeather.Result.FAILED;
            try {
                connection = (HttpURLConnection) new URL(PastWeather.url(gap, System.currentTimeMillis())).openConnection();
                connection.setConnectTimeout(5_000);
                connection.setReadTimeout(5_000);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
                int status = connection.getResponseCode();
                if (status == 429) result = PastWeather.Result.BUSY;
                // 400 means that the service has nothing for this date; the other entries can still be asked about.
                else if (status == 400) answer = new JSONObject();
                else if (status / 100 == 2) answer = new JSONObject(read(connection.getInputStream()));
                if (answer != null) result = PastWeather.Result.ANSWERED;
            } catch (Exception unavailable) {
                // The entry stays without weather until the next attempt.
            } finally {
                if (connection != null) connection.disconnect();
            }
            listener.accept(result, answer);
        });
    }

    /** Current wind around the visible map; the answer is null unless ANSWERED. */
    public void fetchWindField(WindField.Grid grid, java.util.function.BiConsumer<PastWeather.Result, WindField> listener) {
        if (!hasInternetRoute()) {
            listener.accept(PastWeather.Result.OFFLINE, null);
            return;
        }
        executor.execute(() -> {
            HttpURLConnection connection = null;
            WindField answer = null;
            PastWeather.Result result = PastWeather.Result.FAILED;
            try {
                connection = (HttpURLConnection) new URL(grid.url()).openConnection();
                connection.setConnectTimeout(5_000);
                connection.setReadTimeout(8_000);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
                int status = connection.getResponseCode();
                if (status == 429) result = PastWeather.Result.BUSY;
                else if (status / 100 == 2) {
                    answer = WindField.parse(grid, new org.json.JSONArray(read(connection.getInputStream())));
                    result = PastWeather.Result.ANSWERED;
                }
            } catch (Exception unavailable) {
                // The map stays without streaks until the next attempt.
            } finally {
                if (connection != null) connection.disconnect();
            }
            listener.accept(result, answer);
        });
    }

    public void fetchForecast(double latitude, double longitude, boolean forceRefresh,
            ForecastListener listener) {
        if (!validCoordinate(latitude, longitude)) {
            listener.onResult(null, "Forecast location unavailable");
            return;
        }
        if (!hasInternetRoute()) {
            WeatherForecast saved = cachedForecast(latitude, longitude, Long.MAX_VALUE);
            listener.onResult(saved, saved == null
                    ? "Forecast unavailable offline" : "Offline · showing saved forecast");
            return;
        }
        WeatherForecast cached = forceRefresh ? null : cachedForecast(latitude, longitude);
        if (cached != null) {
            listener.onResult(cached, "Forecast loaded from recent cache");
            return;
        }

        executor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                if (!forceRefresh) {
                    WeatherForecast queued = cachedForecast(latitude, longitude);
                    if (queued != null) {
                        listener.onResult(queued, "Forecast loaded from recent cache");
                        return;
                    }
                }
                String endpoint = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast"
                                + "?latitude=%.6f&longitude=%.6f"
                                + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,"
                                + "precipitation,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m"
                                + "&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m,pressure_msl,"
                                + "wind_gusts_10m,wind_direction_10m,precipitation,cloud_cover"
                                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                                + "precipitation_probability_max,precipitation_sum,wind_speed_10m_max,"
                                + "wind_direction_10m_dominant,wind_gusts_10m_max,cloud_cover_mean,sunrise,sunset"
                                + "&temperature_unit=celsius&wind_speed_unit=kmh&precipitation_unit=mm"
                                + "&timeformat=unixtime&timezone=auto&forecast_days=7&forecast_hours=168&past_hours=168",
                        latitude, longitude);
                connection = (HttpURLConnection) new URL(endpoint).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(7_000);
                connection.setReadTimeout(7_000);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    forecastFailed(latitude, longitude, listener, "Open-Meteo HTTP " + status);
                    return;
                }
                JSONObject root = new JSONObject(read(connection.getInputStream()));
                WeatherForecast forecast = OpenMeteoForecast.parse(root, latitude, longitude,
                        System.currentTimeMillis());
                forecast = forecast.withMarine(marine(latitude, longitude)).withGeomagnetic(geomagnetic())
                        .withRiver(river(latitude, longitude));
                cacheForecast(forecast);
                if (forecast.current != null) cache(latitude, longitude, forecast.current);
                listener.onResult(forecast, "Forecast updated");
            } catch (Exception error) {
                forecastFailed(latitude, longitude, listener, failureMessage(error));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    /** Nearby sea conditions; null inland or on any failure, which must not fail the forecast. */
    private static com.fiskentra.app.model.MarineForecast marine(double latitude, double longitude) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(OpenMeteoMarine.url(latitude, longitude)).openConnection();
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(5_000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
            if (connection.getResponseCode() / 100 != 2) return null;
            return OpenMeteoMarine.parse(new JSONObject(read(connection.getInputStream())), latitude, longitude);
        } catch (Exception unavailable) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    /** Planet-wide Kp index from NOAA; null on any failure, which must not fail the forecast. */
    private static com.fiskentra.app.model.GeomagneticForecast geomagnetic() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(NoaaKp.URL).openConnection();
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(5_000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
            if (connection.getResponseCode() / 100 != 2) return null;
            return NoaaKp.parse(read(connection.getInputStream()));
        } catch (Exception unavailable) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    /** Largest nearby river's discharge; null without one or on any failure, which must not fail the forecast. */
    private static com.fiskentra.app.model.RiverForecast river(double latitude, double longitude) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(OpenMeteoFlood.url(latitude, longitude)).openConnection();
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(8_000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
            if (connection.getResponseCode() / 100 != 2) return null;
            return OpenMeteoFlood.parse(read(connection.getInputStream()), latitude, longitude);
        } catch (Exception unavailable) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void forecastFailed(double latitude, double longitude, ForecastListener listener,
            String message) {
        WeatherForecast saved = cachedForecast(latitude, longitude, Long.MAX_VALUE);
        listener.onResult(saved, saved == null ? message : "Update failed · showing saved forecast");
    }

    public void close() {
        executor.shutdownNow();
    }

    /** Saved wind may outlive the normal current-weather cache, but keeps its observation time/place. */
    public static final class CachedWind {
        public final WeatherSnapshot weather;
        public final double latitude, longitude;

        private CachedWind(WeatherSnapshot weather, double latitude, double longitude) {
            this.weather = weather; this.latitude = latitude; this.longitude = longitude;
        }
    }

    /** Read-only fallback for the map layer; never refreshes cache age or bypasses fetch freshness. */
    public CachedWind cachedWind(double latitude, double longitude) {
        try {
            double savedLatitude = Double.longBitsToDouble(prefs.getLong(KEY_LATITUDE, Double.doubleToLongBits(Double.NaN)));
            double savedLongitude = Double.longBitsToDouble(prefs.getLong(KEY_LONGITUDE, Double.doubleToLongBits(Double.NaN)));
            if (!validCoordinate(latitude, longitude) || !validCoordinate(savedLatitude, savedLongitude)) return null;
            JSONObject stored = new JSONObject(prefs.getString(KEY_WEATHER, ""));
            // Generic snapshots allow missing wind fields; this layer must not turn missing data into calm wind.
            if (!WindLayerPolicy.usable(stored.getLong("observed_at"), stored.getDouble("wind_speed_kmh"),
                    stored.getInt("wind_direction_degrees"), System.currentTimeMillis())) return null;
            WeatherSnapshot saved = WeatherSnapshot.fromJson(stored);
            if (saved == null) return null;
            float[] distance = new float[1];
            android.location.Location.distanceBetween(latitude, longitude, savedLatitude, savedLongitude, distance);
            return Float.isFinite(distance[0]) && distance[0] <= CACHE_MAX_DISTANCE_METERS
                    ? new CachedWind(saved, savedLatitude, savedLongitude) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean validCoordinate(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
                && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180;
    }

    private WeatherSnapshot cached(double latitude, double longitude) {
        long fetchedAt = prefs.getLong(KEY_FETCHED_AT, 0L);
        if (fetchedAt <= 0L || System.currentTimeMillis() - fetchedAt > CACHE_MAX_AGE_MS) return null;
        float[] distance = new float[1];
        android.location.Location.distanceBetween(
                latitude, longitude,
                Double.longBitsToDouble(prefs.getLong(KEY_LATITUDE, Double.doubleToLongBits(0d))),
                Double.longBitsToDouble(prefs.getLong(KEY_LONGITUDE, Double.doubleToLongBits(0d))),
                distance);
        if (distance[0] > CACHE_MAX_DISTANCE_METERS) return null;
        try {
            return WeatherSnapshot.fromJson(new JSONObject(prefs.getString(KEY_WEATHER, "")));
        } catch (Exception ignored) {
            return null;
        }
    }

    private void cache(double latitude, double longitude, WeatherSnapshot weather) {
        try {
            prefs.edit()
                    .putString(KEY_WEATHER, weather.toJson().toString())
                    .putLong(KEY_LATITUDE, Double.doubleToRawLongBits(latitude))
                    .putLong(KEY_LONGITUDE, Double.doubleToRawLongBits(longitude))
                    .putLong(KEY_FETCHED_AT, System.currentTimeMillis())
                    .apply();
        } catch (Exception ignored) { }
    }

    private WeatherForecast cachedForecast(double latitude, double longitude) {
        WeatherForecast forecast = cachedForecast(latitude, longitude, FORECAST_CACHE_MAX_AGE_MS);
        // On upgrade a fresh legacy cache can supply days offline and still acquire its first hours online.
        return forecast != null && !forecast.hours.isEmpty() ? forecast : null;
    }

    /** Last saved forecast, with its original location and retrieval time for display before a GPS fix. */
    public WeatherForecast lastSavedForecast() {
        try {
            WeatherForecast forecast = WeatherForecast.fromJson(new JSONObject(prefs.getString(KEY_FORECAST, "")));
            if (forecast == null || !validCoordinate(forecast.latitude, forecast.longitude)
                    || forecast.fetchedAt <= 0 || forecast.fetchedAt > System.currentTimeMillis()
                    || (forecast.current == null && forecast.days.isEmpty() && forecast.hours.isEmpty()))
                return null;
            return forecast;
        } catch (Exception ignored) {
            return null;
        }
    }

    private WeatherForecast cachedForecast(double latitude, double longitude, long maxAgeMs) {
        try {
            WeatherForecast forecast = lastSavedForecast();
            if (forecast == null || System.currentTimeMillis() - forecast.fetchedAt > maxAgeMs) return null;
            float[] distance = new float[1];
            android.location.Location.distanceBetween(latitude, longitude,
                    forecast.latitude, forecast.longitude, distance);
            return distance[0] <= FORECAST_CACHE_MAX_DISTANCE_METERS ? forecast : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void cacheForecast(WeatherForecast forecast) {
        try {
            prefs.edit().putString(KEY_FORECAST, forecast.toJson().toString()).apply();
        } catch (Exception ignored) { }
    }

    /**
     * Any network that claims internet may reach Open-Meteo. NET_CAPABILITY_VALIDATED is not
     * required: VPNs, Private DNS, ad blockers and some vendor builds never mark a working network
     * as validated, which previously blocked weather and wind on those phones without a request.
     */
    private boolean hasInternetRoute() {
        if (connectivityManager == null) return false;
        Network network = connectivityManager.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** Short, user-visible reason so a failing phone can be diagnosed from the map. */
    // Fiskentra does not use Timber; this single logcat line is the only weather diagnostic.
    @android.annotation.SuppressLint("LogNotTimber")
    static String failureMessage(Exception error) {
        try { android.util.Log.w("FiskentraWeather", "Open-Meteo request failed", error); }
        catch (RuntimeException ignored) { }
        if (error instanceof java.net.UnknownHostException) return "Weather: DNS lookup failed";
        if (error instanceof java.net.SocketTimeoutException) return "Weather: connection timed out";
        if (error instanceof javax.net.ssl.SSLException)
            return "Weather: secure connection failed. Check date & time";
        if (error instanceof org.json.JSONException) return "Weather: unexpected response";
        if (error instanceof java.io.IOException) return "Weather: connection failed";
        return "Weather service unavailable";
    }

    private static String read(InputStream input) throws Exception {
        try (InputStream source = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[2_048];
            int count;
            while ((count = source.read(buffer)) != -1) out.write(buffer, 0, count);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
