package com.fiskentra.app.weather;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

/**
 * Past years for the big charts, asked for only when somebody zooms out that far: first the last three
 * full years and the current one in detail, then ten years at a time as daily values. Each part is kept
 * on the phone. Weather and river values are model reanalysis, not readings from a station.
 */
public final class ChartHistory {
    public enum Kind {
        /** Open-Meteo Historical Weather (ERA5 and later models). */
        WEATHER(LocalDate.of(1940, 1, 1)),
        /** Open-Meteo Flood (GloFAS); a river may start later than this. */
        RIVER(LocalDate.of(1984, 1, 1)),
        /** GFZ Potsdam definitive and nowcast Kp. */
        KP(LocalDate.of(1932, 1, 1)),
        /** Open-Meteo Marine; it keeps no earlier sea level. */
        SEA(LocalDate.of(2025, 11, 8));

        public final LocalDate first;

        Kind(LocalDate first) { this.first = first; }
    }

    /** Columns of a part. Hourly weather has no lowest and highest columns; Kp and the rest use only VALUE. */
    public static final int VALUE = 0, TEMPERATURE = 0, PRESSURE = 3, WIND = 6, GUST = 9, CLOUD = 10, RAIN = 11, COLUMNS = 12;

    /** Values for a stretch of time. For a daily part the two columns after the first hold the lowest and highest. */
    public static final class Part {
        public final boolean daily;
        /** Length of each stretch: 0 for moments. */
        public final long length;
        public final long[] times;
        /** {@link #COLUMNS} columns, null where there is no such value. */
        public final double[][] columns;

        Part(boolean daily, long length, long[] times, double[][] columns) {
            this.daily = daily;
            this.length = length;
            this.times = times;
            this.columns = columns;
        }

        public long[] ends() {
            if (length == 0) return times;
            long[] ends = new long[times.length];
            for (int i = 0; i < ends.length; i++) {
                ends[i] = times[i] + length;
                // The day of a clock change has 23 or 25 hours and ends where the next one starts.
                if (daily && i + 1 < times.length && Math.abs(times[i + 1] - ends[i]) <= 2 * ChartViewport.HOUR) ends[i] = times[i + 1];
            }
            return ends;
        }

        /** Number of points at the start without any value. */
        int leadingEmpty() {
            for (int i = 0; i < times.length; i++)
                for (double[] column : columns) if (column != null && Double.isFinite(column[i])) return i;
            return times.length;
        }
    }

    /** The source is reachable but asks to wait: ten years count as hundreds of requests there. */
    public static final class BusyException extends IOException {
        BusyException() { super("HTTP 429"); }
    }

    interface Source { String read(String url) throws IOException; }

    private static final long DAY = 86_400_000L;
    private static final int FORMAT = 1, MOST_FILES = 40;

    private final File folder;
    private final Kind kind;
    private final double latitude, longitude;
    private final ZoneId zone;
    private final LocalDate today, recentFrom;
    private final Source source;
    /** First day of the part loaded last; the next part ends the day before. Null before the first part. */
    private LocalDate reached;
    private boolean finished;
    private volatile boolean cancelled;
    private volatile HttpURLConnection connection;

    /**
     * @param folder where parts are kept
     * @param zone zone of the forecast location, for whole days of weather
     */
    public ChartHistory(File folder, Kind kind, double latitude, double longitude, ZoneId zone, LocalDate today) {
        this(folder, kind, latitude, longitude, zone, today, null);
    }

    ChartHistory(File folder, Kind kind, double latitude, double longitude, ZoneId zone, LocalDate today, Source source) {
        this.folder = folder;
        this.kind = kind;
        // The weather models have cells of 9 km and more, so a rounded place gives the same values, keeps
        // the saved years when GPS moves a little, and tells the server less about where the phone is.
        this.latitude = kind == Kind.WEATHER ? Math.round(latitude * 20) / 20.0 : latitude;
        this.longitude = kind == Kind.WEATHER ? Math.round(longitude * 20) / 20.0 : longitude;
        this.zone = zone;
        this.today = today;
        this.source = source == null ? this::download : source;
        LocalDate from = LocalDate.of(today.getYear() - 3, 1, 1);
        recentFrom = from.isBefore(kind.first) ? kind.first : from;
    }

    /** Stops a download under way; nothing more is asked for or saved. Call it off the main thread. */
    public void cancel() {
        cancelled = true;
        HttpURLConnection current = connection;
        if (current != null) current.disconnect();
    }

    /** Whether there is nothing earlier to ask for. */
    public boolean finished() { return finished; }

    /**
     * The next earlier part, from the phone or the network; call it off the main thread. Null when there
     * is nothing earlier. After an error the same part is tried again.
     *
     * @param until the first part must reach this time, where the forecast data starts
     */
    public Part next(long until) throws IOException {
        if (finished || cancelled) return null;
        boolean recent = reached == null;
        LocalDate from, to;
        if (recent) {
            from = recentFrom;
            to = today.minusDays(1);
        } else {
            to = reached.minusDays(1);
            from = reached.minusYears(10);
            if (from.isBefore(kind.first)) from = kind.first;
        }
        if (to.isBefore(from)) { finished = true; return null; }
        File file = new File(folder, String.format(Locale.US, "%s_%.3f_%.3f_%s.bin", kind.name().toLowerCase(Locale.US),
                kind == Kind.KP ? 0 : latitude, kind == Kind.KP ? 0 : longitude, recent ? "recent-" + from.getYear() : from + "_" + to));
        Part saved = load(file);
        Part part = saved;
        if (saved == null || (recent && !reaches(saved, until))) {
            try {
                String body = source.read(url(from, to, recent));
                if (cancelled) return null;
                part = parse(body, recent);
                save(file, part);
            } catch (IOException | RuntimeException error) {
                // Last week's copy with a short gap is better than nothing without a connection.
                if (saved == null) throw error instanceof IOException ? (IOException) error : new IOException(error);
                part = saved;
            }
        }
        reached = from;
        int empty = part.leadingEmpty();
        // A part that starts empty reaches the beginning of what the source keeps for this place.
        if (!from.isAfter(kind.first) || empty > 31) finished = true;
        return empty == part.times.length ? null : part;
    }

    private static boolean reaches(Part part, long until) {
        return part.times.length > 0 && part.times[part.times.length - 1] + Math.max(part.length, 2 * ChartViewport.HOUR) >= until;
    }

    String url(LocalDate from, LocalDate to, boolean recent) {
        String place = String.format(Locale.US, "?latitude=%.3f&longitude=%.3f", latitude, longitude);
        String dates = "&start_date=" + from + "&end_date=" + to;
        switch (kind) {
            case KP:
                return "https://kp.gfz.de/app/json/?start=" + from + "T00:00:00Z&end=" + to + "T23:59:59Z&index=Kp";
            case RIVER:
                return "https://flood-api.open-meteo.com/v1/flood" + place + "&daily=river_discharge" + dates;
            case SEA:
                return "https://marine-api.open-meteo.com/v1/marine" + place
                        + "&hourly=sea_level_height_msl&cell_selection=sea&timeformat=unixtime&timezone=GMT" + dates;
            default:
                return "https://archive-api.open-meteo.com/v1/archive" + place + (recent
                        ? "&hourly=" + String.join(",", HOURLY) + "&timeformat=unixtime" : "&daily=" + String.join(",", DAILY))
                        + "&timezone=" + (zone.getId().contains("/") ? zone.getId() : "auto") + dates;
        }
    }

    private static final String[] HOURLY = {"temperature_2m", "pressure_msl", "wind_speed_10m", "wind_gusts_10m", "cloud_cover",
            "precipitation"};
    private static final int[] HOURLY_COLUMNS = {TEMPERATURE, PRESSURE, WIND, GUST, CLOUD, RAIN};
    private static final String[] DAILY = {"temperature_2m_mean", "temperature_2m_min", "temperature_2m_max", "pressure_msl_mean",
            "pressure_msl_min", "pressure_msl_max", "wind_speed_10m_mean", "wind_speed_10m_min", "wind_speed_10m_max",
            "wind_gusts_10m_max", "cloud_cover_mean", "precipitation_sum"};

    Part parse(String body, boolean recent) throws IOException {
        try {
            JSONObject root = new JSONObject(body);
            switch (kind) {
                case KP: return kp(root, recent);
                case RIVER: return days(root.getJSONObject("daily"), new String[]{"river_discharge"}, ZoneOffset.UTC, 0);
                case SEA: return hours(root.getJSONObject("hourly"), new String[]{"sea_level_height_msl"}, new int[]{VALUE});
                default: return recent ? hours(root.getJSONObject("hourly"), HOURLY, HOURLY_COLUMNS)
                        : days(root.getJSONObject("daily"), DAILY, zone, DAY);
            }
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Unexpected history data", error);
        }
    }

    private static Part hours(JSONObject section, String[] names, int[] places) throws Exception {
        JSONArray time = section.getJSONArray("time");
        long[] times = new long[time.length()];
        for (int i = 0; i < times.length; i++) times[i] = time.getLong(i) * 1_000L;
        double[][] columns = new double[COLUMNS][];
        for (int c = 0; c < names.length; c++) columns[places[c]] = column(section, names[c], times.length);
        return new Part(false, 0, times, columns);
    }

    private static Part days(JSONObject section, String[] names, ZoneId zone, long length) throws Exception {
        JSONArray time = section.getJSONArray("time");
        long[] times = new long[time.length()];
        for (int i = 0; i < times.length; i++)
            times[i] = LocalDate.parse(time.getString(i)).atStartOfDay(zone).toInstant().toEpochMilli();
        double[][] columns = new double[COLUMNS][];
        for (int c = 0; c < names.length; c++) columns[c] = column(section, names[c], times.length);
        return new Part(true, length, times, columns);
    }

    private static double[] column(JSONObject section, String name, int size) {
        JSONArray values = section.optJSONArray(name);
        double[] column = new double[size];
        for (int i = 0; i < size; i++)
            column[i] = values == null || values.isNull(i) ? Double.NaN : values.optDouble(i, Double.NaN);
        return column;
    }

    /** 3-hour blocks for the recent years, and for earlier ones the average, lowest and highest of each UTC day. */
    private static Part kp(JSONObject root, boolean recent) throws Exception {
        JSONArray time = root.getJSONArray("datetime"), kp = root.getJSONArray("Kp");
        int n = Math.min(time.length(), kp.length());
        long[] times = new long[n];
        double[] values = new double[n];
        for (int i = 0; i < n; i++) {
            times[i] = Instant.parse(time.getString(i)).toEpochMilli();
            double value = kp.isNull(i) ? Double.NaN : kp.optDouble(i, Double.NaN);
            values[i] = value >= 0 && value <= 9 ? value : Double.NaN;
        }
        double[][] columns = new double[COLUMNS][];
        long block = 3 * ChartViewport.HOUR;
        if (recent) {
            columns[VALUE] = values;
            return new Part(false, block, times, columns);
        }
        ChartData days = new ChartData(times, new Part(false, block, times, columns).ends(), values, null, null, null, null)
                .by(ChartData.Period.DAY, ZoneOffset.UTC, false);
        columns[VALUE] = days.values;
        columns[VALUE + 1] = days.low;
        columns[VALUE + 2] = days.high;
        return new Part(true, DAY, days.times, columns);
    }

    private String download(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        this.connection = connection;
        try {
            if (cancelled) throw new IOException("Cancelled");
            connection.setConnectTimeout(8_000);
            connection.setReadTimeout(40_000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "Fiskentra-Android/0.8");
            int status = connection.getResponseCode();
            if (status == 429) throw new BusyException();
            if (status < 200 || status >= 300) throw new IOException("HTTP " + status);
            try (InputStream input = new BufferedInputStream(connection.getInputStream())) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[16_384];
                for (int read; (read = input.read(buffer)) >= 0; ) {
                    output.write(buffer, 0, read);
                    if (output.size() > 24_000_000) throw new IOException("History data is too large");
                }
                return new String(output.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            this.connection = null;
            connection.disconnect();
        }
    }

    private static Part load(File file) {
        if (!file.isFile()) return null;
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 65_536))) {
            if (input.readInt() != FORMAT) return null;
            boolean daily = input.readBoolean();
            long length = input.readLong();
            int size = input.readInt();
            if (size < 0 || size > 1_000_000) return null;
            long[] times = new long[size];
            for (int i = 0; i < size; i++) times[i] = input.readLong();
            double[][] columns = new double[COLUMNS][];
            for (int c = 0; c < COLUMNS; c++) {
                if (!input.readBoolean()) continue;
                columns[c] = new double[size];
                for (int i = 0; i < size; i++) columns[c][i] = input.readFloat();
            }
            file.setLastModified(System.currentTimeMillis());
            return new Part(daily, length, times, columns);
        } catch (IOException damaged) {
            return null;
        }
    }

    /** Saving is a convenience: without space the chart still shows what was downloaded. */
    private void save(File file, Part part) {
        if (!folder.isDirectory() && !folder.mkdirs()) return;
        File draft = new File(folder, file.getName() + ".tmp");
        try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(draft), 65_536))) {
            output.writeInt(FORMAT);
            output.writeBoolean(part.daily);
            output.writeLong(part.length);
            output.writeInt(part.times.length);
            for (long time : part.times) output.writeLong(time);
            for (double[] column : part.columns) {
                output.writeBoolean(column != null);
                if (column != null) for (double value : column) output.writeFloat((float) value);
            }
        } catch (IOException full) {
            draft.delete();
            return;
        }
        if (file.exists()) file.delete();
        if (!draft.renameTo(file)) draft.delete();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".bin"));
        if (files == null || files.length <= MOST_FILES) return;
        // Oldest use first: places the owner has not looked at for long.
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < files.length - MOST_FILES; i++) files[i].delete();
    }
}
