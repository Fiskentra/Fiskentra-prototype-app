package com.fiskentra.app.search;

import com.fiskentra.app.model.FieldNavigation;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Google Places text search. No provider responses, names, keys or requests are persisted or logged. */
public final class GooglePlaceSearch implements PlaceSearchProvider {
    private static final String ENDPOINT = "https://places.googleapis.com/v1/places:searchText";
    /** The requested fields decide the price of a call; ask only for what the app shows. */
    private static final String FIELDS = "places.id,places.displayName,places.formattedAddress,places.location,places.viewport,places.types";
    private static final String ATTRIBUTION = "Google Maps";
    private static final int LIMIT = 10;
    /** Largest circle Google accepts. It only prefers near places, far ones are still found. */
    private static final double BIAS_METERS = 50_000;
    private final String key, packageName, certificate;

    /** @param certificateSha1 SHA-1 of the app signing certificate, hex without separators */
    public GooglePlaceSearch(String key, String packageName, String certificateSha1) {
        this.key = key == null ? "" : key.trim();
        this.packageName = packageName; certificate = certificateSha1;
    }

    public static String requestBody(Request request) throws Failure {
        try {
            JSONObject body = new JSONObject().put("textQuery", request.query).put("languageCode", "en").put("pageSize", LIMIT);
            double[] bounds = request.bounds();
            if (bounds != null) {
                body.put("locationRestriction", new JSONObject().put("rectangle", new JSONObject()
                        .put("low", coordinate(bounds[1], bounds[0])).put("high", coordinate(bounds[3], bounds[2]))));
            } else if (FieldNavigation.validCoordinate(request.centerLatitude, request.centerLongitude)) {
                body.put("locationBias", new JSONObject().put("circle", new JSONObject()
                        .put("center", coordinate(request.centerLatitude, request.centerLongitude)).put("radius", BIAS_METERS)));
            }
            return body.toString();
        } catch (JSONException error) { throw new Failure(Error.SERVICE); }
    }

    private static JSONObject coordinate(double latitude, double longitude) throws JSONException {
        return new JSONObject().put("latitude", latitude).put("longitude", longitude);
    }

    @Override public List<PlaceResult> search(Request request, Cancellation cancellation) throws Failure {
        if (cancellation.cancelled()) throw new Failure(Error.CANCELLED);
        HttpURLConnection connection = null;
        try {
            if (key.isEmpty()) throw new Failure(Error.CONFIGURATION);
            byte[] body = requestBody(request).getBytes(StandardCharsets.UTF_8);
            connection = (HttpURLConnection) new URL(ENDPOINT).openConnection(); HttpURLConnection active = connection;
            cancellation.onCancel(active::disconnect);
            connection.setConnectTimeout(4000); connection.setReadTimeout(6000); connection.setRequestMethod("POST"); connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false); connection.setRequestProperty("Accept", "application/json"); connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("X-Goog-Api-Key", key); connection.setRequestProperty("X-Goog-FieldMask", FIELDS);
            // Google checks these two when the key is limited to this Android app.
            connection.setRequestProperty("X-Android-Package", packageName); connection.setRequestProperty("X-Android-Cert", certificate);
            connection.setDoOutput(true); connection.setFixedLengthStreamingMode(body.length);
            long deadline = System.nanoTime() + 10_000_000_000L;
            try (OutputStream out = connection.getOutputStream()) { out.write(body); }
            int status = connection.getResponseCode();
            if (status != 200) throw httpFailure(status, connection.getHeaderField("Retry-After"), System.currentTimeMillis());
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = in.read(buffer)) != -1) {
                    if (cancellation.cancelled()) throw new Failure(Error.CANCELLED);
                    if (System.nanoTime() > deadline) throw new Failure(Error.TIMEOUT);
                    if (bytes.size() + count > 1_000_000) throw new Failure(Error.MALFORMED);
                    bytes.write(buffer, 0, count);
                }
            }
            if (cancellation.cancelled()) throw new Failure(Error.CANCELLED);
            return parse(bytes.toString("UTF-8"), System.currentTimeMillis());
        } catch (Failure error) { throw error; }
        catch (SocketTimeoutException error) { throw new Failure(Error.TIMEOUT); }
        catch (UnknownHostException | ConnectException error) { throw new Failure(Error.OFFLINE); }
        catch (IOException error) { throw new Failure(cancellation.cancelled() ? Error.CANCELLED : Error.SERVICE); }
        finally { cancellation.onCancel(null); if (connection != null) connection.disconnect(); }
    }
    public static Failure httpFailure(int status, String retryAfter, long now) {
        if (status == 401 || status == 403 || status == 400) return new Failure(Error.CONFIGURATION);
        if (status == 429) return new Failure(Error.RATE_LIMIT, retryMillis(retryAfter, now));
        return new Failure(Error.SERVICE);
    }
    public static long retryMillis(String value, long now) {
        long millis = 30000;
        if (value != null) try { millis = Math.multiplyExact(Long.parseLong(value.trim()), 1000); }
        catch (Exception ignored) { try { millis = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - now; } catch (Exception ignoredAgain) { } }
        return Math.max(1000, Math.min(24 * 60 * 60 * 1000L, millis));
    }

    public static List<PlaceResult> parse(String payload, long fetchedAt) throws Failure {
        try {
            JSONObject root = new JSONObject(payload);
            if (root.has("error")) throw new Failure(Error.MALFORMED);
            // Google answers with an empty object when nothing was found.
            if (!root.has("places")) return Collections.emptyList();
            JSONArray places = root.getJSONArray("places");
            List<PlaceResult> results = new ArrayList<>();
            for (int i = 0; i < places.length() && results.size() < LIMIT; i++) {
                try { results.add(place(places.getJSONObject(i), fetchedAt)); }
                catch (JSONException | IllegalArgumentException invalid) { /* A broken place cannot become a marker at 0,0. */ }
            }
            if (places.length() > 0 && results.isEmpty()) throw new Failure(Error.MALFORMED);
            return Collections.unmodifiableList(results);
        } catch (JSONException error) { throw new Failure(Error.MALFORMED); }
    }

    private static PlaceResult place(JSONObject place, long fetchedAt) throws JSONException {
        JSONObject location = place.getJSONObject("location"), title = place.optJSONObject("displayName");
        String context = place.optString("formattedAddress", "").trim();
        String name = title == null ? "" : title.optString("text", "").trim();
        if (name.isEmpty()) name = context;
        if (context.startsWith(name + ", ")) context = context.substring(name.length() + 2);
        else if (context.equals(name)) context = "";
        double[] bounds = null;
        JSONObject view = place.optJSONObject("viewport");
        JSONObject low = view == null ? null : view.optJSONObject("low"), high = view == null ? null : view.optJSONObject("high");
        if (low != null && high != null) {
            bounds = new double[]{low.optDouble("longitude"), low.optDouble("latitude"), high.optDouble("longitude"), high.optDouble("latitude")};
        }
        return new PlaceResult("google", place.getString("id"), name, context, type(place.optJSONArray("types")),
                location.getDouble("latitude"), location.getDouble("longitude"), bounds, ATTRIBUTION, false, fetchedAt);
    }

    /** Google gives several types per place; keep the one that tells an exact spot from an area. */
    private static String type(JSONArray values) {
        Set<String> types = new HashSet<>();
        for (int i = 0; values != null && i < values.length(); i++) types.add(values.optString(i));
        if (any(types, "street_address", "premise", "subpremise")) return "address";
        if (any(types, "route", "intersection")) return "road";
        if (types.contains("lake")) return "lake";
        if (types.contains("river")) return "river";
        if (any(types, "park", "national_park", "state_park")) return "park";
        if (any(types, "natural_feature", "island", "archipelago", "continent")) return "major_landform";
        if (types.contains("country")) return "country";
        if (types.contains("postal_code")) return "postal_code";
        if (types.contains("neighborhood")) return "neighbourhood";
        for (String type : types) {
            if (type.startsWith("administrative_area_level")) return "region";
            if (type.startsWith("sublocality")) return "locality";
        }
        if (any(types, "locality", "postal_town", "colloquial_area", "political")) return "locality";
        return "poi";
    }

    private static boolean any(Set<String> types, String... wanted) { return !Collections.disjoint(types, Arrays.asList(wanted)); }
}
