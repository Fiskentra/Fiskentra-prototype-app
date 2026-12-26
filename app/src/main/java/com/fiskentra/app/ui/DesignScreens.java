package com.fiskentra.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import com.fiskentra.app.R;
import com.fiskentra.app.model.*;
import com.fiskentra.app.weather.ChartData;
import com.fiskentra.app.weather.ChartHistory;
import com.fiskentra.app.weather.ChartLevels;
import com.fiskentra.app.weather.ChartRequests;
import com.fiskentra.app.weather.BiteOutlook;
import com.fiskentra.app.weather.FishingAdvisor;
import com.fiskentra.app.weather.MoonCalc;
import com.fiskentra.app.weather.OpenMeteoMarine;
import com.fiskentra.app.weather.PressureTrend;
import com.fiskentra.app.weather.PressureUnit;
import com.fiskentra.app.weather.WindUnit;
import com.fiskentra.app.weather.SunCalc;
import com.fiskentra.app.weather.WaterMovement;
import com.fiskentra.app.weather.WaterTemperature;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Native, reference-led presentation. Persistence and integrations remain in the host. */
public final class DesignScreens {
    public static final int BG = Palette.BACKGROUND, PANEL = Palette.PANEL;
    public static final int LINE = Palette.LINE, INK = Palette.INK;
    public static final int MUTED = Palette.MUTED, ACCENT = Palette.ACCENT, SKY = Palette.SKY;
    public static final int LIME = Palette.ACCENT;
    public static final int AMBER = Color.rgb(255, 181, 0), PURPLE = Color.rgb(199, 139, 243);
    public static final int RED = Color.rgb(255, 75, 36);

    public static final class State {
        public List<SavedPoint> points = Collections.emptyList();
        public List<FishingDay> days = Collections.emptyList();
        /** The trip on the summary page, or null when it is not in the journal. */
        public FishingDay summaryTrip;
        public List<double[]> tripTrack = Collections.emptyList();
        public WeatherForecast forecast;
        public String forecastStatus = "";
        public boolean forecastLoading;
        public Location location;
        public SavedPoint selected;
        public String species = "Pike", device = "Flic 2", status = "", authMode = "landing";
        public String email = "", name = "", authStatus = "", cloudStatus = "", mapStyle = MapTilerMapView.STYLE_OUTDOOR;
        public boolean connected, bluetooth, gps, gpsEnabled, notifications, active, paused, signedIn, busy, authError, imperial;
        public boolean singleTest, doubleTest, holdTest;
        public boolean offlineDownloading, offlineComplete, offlineAvailable, offlineChecked;
        public int pending, setupStep, offlinePacks, offlineProgress;
        public long tripStarted, tripStopped, offlineBytes;
        public double distanceKm, offlineLatitude, offlineLongitude, offlineRadiusKm;
        public String offlineStatus = "Checking saved maps…", offlineStyle = "";
    }
    public interface Host {
        State read();
        void go(String screen);
        void command(String action);
        void species(String species);
        default void fishPickerClosed() { }
        MapTilerMapView map();
        void point(SavedPoint point, String action);
        void trip(FishingDay day);
        void savePoint(SavedPoint point, String title, String type, String note);
        void saveCatch(SavedPoint point, CatchDetails details);
        String syncLabel(SavedPoint point);
        int syncColor(SavedPoint point);
        void auth(boolean signup, boolean recover, EditText name, EditText email, EditText password, EditText confirm);
        View legacy(String screen);
    }
    private final Activity a;
    private final Host host;
    private final Typeface regular, medium, semibold;
    private State s;
    private String route = "home", savedFilter = "All", savedQuery = "", journalFilter = "All";
    private boolean journalFeed, showPoints = true, showTrack = true;
    private int offlineRadiusKm = 5;
    private int forecastHourRange;
    /** Forecast tab view (0 now, 1 bite summary, 2 charts) and the bite summary's day (0 today). */
    private int forecastView, summaryDay;
    /** Day shown in the Now view's 3-hour grid: 0 for the next 24 h, then days from today. */
    private int nowDay;
    private static final String[] FORECAST_VIEWS = {"Now", "Bite summary", "Charts"};
    private boolean showAllFishOutlook;
    private View fishFilterButton;
    private ListPopupWindow fishPopup;
    /** Journal calendar: the month on screen and the date picked in it, or null for the whole month. */
    private YearMonth journalMonth;
    private LocalDate journalDate;
    /** Dates listed in the journal feed at first and per "older" tap; points of a trip shown before "show all". */
    private static final int JOURNAL_PAGE = 30, TRIP_PREVIEW = 3;
    private int journalFeedDays = JOURNAL_PAGE;
    private final Set<Long> expandedTrips = new HashSet<>();
    private static final DateTimeFormatter MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US);
    private static final DateTimeFormatter DAY_TITLE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US);
    private static final DateTimeFormatter DAY_TITLE_YEAR = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US);
    private static final DateTimeFormatter DAY_SPOKEN = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US);
    private SavedPoint editing;

    public DesignScreens(Activity activity, Host host) {
        this.a = activity; this.host = host;
        regular = a.getResources().getFont(R.font.barlow_condensed_regular);
        medium = a.getResources().getFont(R.font.barlow_condensed_medium);
        semibold = a.getResources().getFont(R.font.barlow_condensed_semibold);
    }
    public void edit(SavedPoint p) { editing = p; }
    public View create(String screen) {
        dismissFishPicker();
        fishFilterButton = null;
        s = host.read();
        route = "species".equals(screen) ? "home" : screen;
        switch (route) {
            case "map": return mapScreen(false, false);
            case "offlineMaps": return offlineMaps();
            case "tripActive": return mapScreen(false, true);
            case "log": return journal();
            case "saved": return saved();
            case "device": return devices();
            case "forecastDetail": return detailedForecast();
            case "tripSetup": return tripSetup();
            case "tripSummary": return summary();
            case "pointEdit": return pointEditor();
            case "catchEdit": return catchEditor();
            case "profile": return account();
            case "profileSetup": return profileSetup();
            case "flicRequired": return flicRequired();
            case "flicSetup": return flicSetup();
            case "onboarding": return welcome();
            case "home": return today();
            default: return host.legacy(screen);
        }
    }
    public View navigation(String screen) {
        LinearLayout bar = row(); bar.setBackgroundColor(BG);
        int[] icons = {R.drawable.ic_map, R.drawable.ic_notebook, R.drawable.ic_bookmark, R.drawable.ic_bluetooth};
        String[] labels = {"Map", "Journal", "Saved", "Devices"};
        String[] routes = {"map", "log", "saved", "device"};
        int selected = screen.equals("saved") || screen.equals("pointEdit") || screen.equals("catchEdit") ? 2
                : screen.equals("log") || screen.equals("tripSummary") ? 1
                : Arrays.asList("device", "settings", "beta", "profile").contains(screen) ? 3 : 0;
        for (int n = 0; n < 4; n++) {
            final String target = routes[n];
            LinearLayout tab = col(); tab.setGravity(Gravity.CENTER); tab.setContentDescription(labels[n]);
            tab.addView(icon(icons[n], n == selected ? ACCENT : Palette.MUTED, 24));
            TextView label = text(labels[n], 11, n == selected ? ACCENT : Palette.MUTED, false); label.setTypeface(Typeface.DEFAULT);
            label.setGravity(Gravity.CENTER);label.setSingleLine(true);label.setHorizontallyScrolling(false);label.setPadding(dp(2),0,dp(2),0);
            label.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            tab.addView(label,new LinearLayout.LayoutParams(-1,dp(24)));
            View underline = new View(a); underline.setBackgroundColor(n == selected ? ACCENT : Color.TRANSPARENT);
            LinearLayout.LayoutParams underlineLp = new LinearLayout.LayoutParams(dp(28), dp(2)); underlineLp.topMargin = dp(3); tab.addView(underline, underlineLp);
            tab.setOnClickListener(v -> host.go(target));
            bar.addView(tab, new LinearLayout.LayoutParams(0, dp(56), 1));
        }
        return bar;
    }
    private LinearLayout base(boolean back, boolean tabs) {
        LinearLayout root = col(); root.setBackgroundColor(BG);
        root.addView(header(back), new LinearLayout.LayoutParams(-1, dp(48)));
        if (tabs) root.addView(topTabs(), new LinearLayout.LayoutParams(-1, dp(34)));
        return root;
    }
    private View header(boolean back) {
        LinearLayout bar = row(); bar.setGravity(Gravity.CENTER_VERTICAL); bar.setPadding(dp(10), 0, dp(6), 0);
        if (back) bar.addView(iconButton(R.drawable.ic_arrow_left, "Back", a::onBackPressed));
        else {
            ImageView brand = new ImageView(a); brand.setImageResource(R.drawable.fiskentra_wordmark);
            brand.setColorFilter(ACCENT); brand.setScaleType(ImageView.ScaleType.FIT_CENTER);
            brand.setContentDescription("Fiskentra home"); brand.setOnClickListener(v -> host.go("home"));
            bar.addView(brand, new LinearLayout.LayoutParams(dp(110), dp(36)));
        }
        String locationLabel = "Current location";
        if (route.equals("tripSummary")) {
            locationLabel = s.tripStarted == 0 ? "No recorded trip" : "Trip · " + date(s.tripStarted, "MMM d");
        } else if (isWeatherRoute()) {
            if (s.forecast != null) {
                locationLabel = s.gps && s.gpsEnabled && s.location != null ? "Current location" : "Saved location";
            }
            else if (!s.gps || !s.gpsEnabled || s.location == null) locationLabel = "Location needed";
        }
        if (isWeatherRoute() && s.forecast != null) {
            bar.addView(placeHeader(locationLabel), new LinearLayout.LayoutParams(0, -1, 1));
        } else {
            TextView location = text(locationLabel, 13, INK, false);
            location.setGravity(Gravity.CENTER); location.setMaxLines(1);
            location.setOnClickListener(v -> host.go("map"));
            bar.addView(location, new LinearLayout.LayoutParams(0, -1, 1));
        }
        View refresh = iconButton(R.drawable.ic_refresh, "Refresh weather", () -> host.command("refresh"));
        refresh.setEnabled(!s.forecastLoading);
        if (s.forecastLoading) refresh.setAlpha(0.45f);
        bar.addView(refresh);
        bar.addView(iconButton(R.drawable.ic_search, "Search saved items", () -> host.go("saved")));
        if (isWeatherRoute()) {
            fishFilterButton = iconButton(R.drawable.ic_fish, "Filter fish", this::openForecastFishPicker);
            fishFilterButton.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            bar.addView(fishFilterButton);
        }
        return bar;
    }
    private View topTabs() {
        LinearLayout tabs = row();
        String[] labels = {"Forecast", "Map"};
        for (int i = 0; i < labels.length; i++) {
            final int index = i; boolean selected = i == 0 ? route.equals("home") : i == 1 && !route.equals("home");
            LinearLayout cell = col(); TextView label = text(labels[i], 13, selected ? ACCENT : MUTED, false);
            label.setGravity(Gravity.CENTER); cell.addView(label, new LinearLayout.LayoutParams(-1, 0, 1));
            View underline = new View(a); underline.setBackgroundColor(selected ? ACCENT : LINE);
            cell.addView(underline, new LinearLayout.LayoutParams(-1, dp(selected ? 2 : 1)));
            cell.setOnClickListener(v -> host.go(index == 0 ? "home" : "map"));
            tabs.addView(cell, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return tabs;
    }
    private LinearLayout scrollBody(LinearLayout root, int padding) {
        ScrollView scroll = new ScrollView(a); scroll.setFillViewport(true);
        if (isWeatherRoute()) scroll.setTag("weatherScroll");
        LinearLayout body = col(); body.setPadding(dp(padding), dp(8), dp(padding), dp(12));
        scroll.addView(body); root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1)); return body;
    }
    private static final String PLACE_KEY = "place_key", PLACE_NAME = "place_name";
    /** Key of the place lookup in progress, so a redraw does not start a second one. */
    private String placeLookup;

    /**
     * Place name of the forecast location over the old label ("Current location"). The name comes from the
     * phone's geocoder, is cached per 0.01° cell and is looked up once in the background when missing.
     */
    private View placeHeader(String label) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        TextView name = text(label, 13, INK, false), detail = text("", 10, MUTED, false);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        detail.setGravity(Gravity.CENTER);
        detail.setSingleLine(true);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        detail.setVisibility(View.GONE);
        box.addView(name, new LinearLayout.LayoutParams(-1, -2));
        box.addView(detail, new LinearLayout.LayoutParams(-1, -2));
        box.setOnClickListener(v -> host.go("map"));
        box.setContentDescription(label);
        String key = String.format(Locale.US, "%.2f,%.2f", s.forecast.latitude, s.forecast.longitude);
        android.content.SharedPreferences prefs = a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE);
        if (key.equals(prefs.getString(PLACE_KEY, ""))) {
            showPlace(box, name, detail, prefs.getString(PLACE_NAME, ""), label);
        } else if (!key.equals(placeLookup) && android.location.Geocoder.isPresent()) {
            placeLookup = key;
            lookUpPlace(s.forecast.latitude, s.forecast.longitude, place -> {
                placeLookup = null;
                if (place == null) return;
                prefs.edit().putString(PLACE_KEY, key).putString(PLACE_NAME, place).apply();
                if (box.isAttachedToWindow()) showPlace(box, name, detail, place, label);
            });
        }
        return box;
    }

    /** {@code place} is "Name|Region" or "Name"; empty leaves the old label alone. */
    private void showPlace(View box, TextView name, TextView detail, String place, String label) {
        if (place.isEmpty()) return;
        String[] parts = place.split("[|]", 2);
        name.setText(parts[0]);
        detail.setText(parts.length > 1 ? parts[1] + " · " + label : label);
        detail.setVisibility(View.VISIBLE);
        box.setContentDescription(parts[0] + ", " + detail.getText());
    }

    /** Reverse geocoding off the main thread; the callback runs on it with "Name|Region", "" or null on error. */
    private void lookUpPlace(double latitude, double longitude, java.util.function.Consumer<String> done) {
        android.location.Geocoder geocoder = new android.location.Geocoder(a, Locale.ENGLISH);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            geocoder.getFromLocation(latitude, longitude, 1, new android.location.Geocoder.GeocodeListener() {
                @Override public void onGeocode(List<android.location.Address> addresses) {
                    String place = placeText(addresses);
                    a.runOnUiThread(() -> done.accept(place));
                }
                @Override public void onError(String message) {
                    a.runOnUiThread(() -> done.accept(null));
                }
            });
            return;
        }
        new Thread(() -> {
            String place;
            try {
                @SuppressWarnings("deprecation")
                List<android.location.Address> addresses = geocoder.getFromLocation(latitude, longitude, 1);
                place = placeText(addresses);
            } catch (Exception failed) {
                place = null;
            }
            String result = place;
            a.runOnUiThread(() -> done.accept(result));
        }, "place-name").start();
    }

    /** Town (or the nearest named area) and its region, e.g. "Gävle|Gävleborg County". */
    private static String placeText(List<android.location.Address> addresses) {
        if (addresses == null || addresses.isEmpty()) return "";
        android.location.Address address = addresses.get(0);
        String name = firstOf(address.getLocality(), address.getSubLocality(), address.getSubAdminArea(),
                address.getAdminArea(), address.getFeatureName());
        if (name.isEmpty()) return "";
        String region = firstOf(address.getAdminArea(), address.getCountryName());
        return region.isEmpty() || region.equals(name) ? name : name + "|" + region;
    }

    private static String firstOf(String... values) {
        for (String value : values) if (value != null && !value.trim().isEmpty()) return value.trim().replace("|", " ");
        return "";
    }

    private boolean isWeatherRoute() {
        return route.equals("home") || route.equals("forecastDetail");
    }

    private View detailedForecast() {
        LinearLayout root=base(true,false),body=scrollBody(root,10);
        LinearLayout heading=panel(5),range=row();range.setGravity(Gravity.CENTER_VERTICAL);
        range.addView(icon(R.drawable.ic_fish,LIME,26));
        TextView name=text(s.species,17,INK,true);name.setPadding(dp(6),0,dp(6),0);name.setOnClickListener(v->openForecastFishPicker());range.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        for (int hours : new int[]{3, 24, 0}) {
            String label = hours == 0 ? "5 days" : hours + " hours";
            View choice = chip(label, forecastHourRange == hours, () -> {
                forecastHourRange = hours;
                host.go("forecastDetail");
            });
            choice.setSelected(forecastHourRange == hours);
            range.addView(choice, new LinearLayout.LayoutParams(dp(58), dp(34)));
        }
        heading.addView(range);body.addView(heading,gap(8));
        addWindChart(body);
        addPressureChart(body);
        addSeaLevelChart(body);
        addRiverChart(body);
        section(body, "Weather by hour", s.forecast == null ? "Not loaded" : weatherTime(System.currentTimeMillis(), "z"));
        View hourly = hourlyStrip(true);
        body.addView(hourly, gap(6));
        String hourNote = hourly instanceof HorizontalScrollView
                ? "Hourly pressure change · swipe for more hours"
                : "Hourly pressure change · tap an hour for details";
        if (s.forecast == null) {
            hourNote = "Load the forecast to see hourly weather.";
        } else if (s.forecast.upcomingHours(System.currentTimeMillis()).isEmpty()) {
            hourNote = "No upcoming hours in the saved forecast.";
        }
        body.addView(text(hourNote, 11, MUTED, false), gap(4));
        body.addView(bestWindowLine(), gap(8));
        addAllFishOutlook(body);
        section(body, "7-day forecast", forecastCaption());
        body.addView(dailyStrip(true), gap(10));
        WeatherSnapshot current=s.forecast==null?null:s.forecast.current;
        section(body,"Factors",current==null?"Not loaded":weatherTime(current.observedAt, "MMM d, HH:mm"));
        LinearLayout factors=row(),left=panel(5),right=panel(5);
        View pressureFactor=factor(R.drawable.ic_gauge,"Pressure",current==null?"Not loaded":pressure(current.pressureHpa));pressureFactor.setOnClickListener(v->choosePressureUnit());left.addView(pressureFactor);
        left.addView(windFactor(current, "Not loaded"));
        left.addView(factor(R.drawable.ic_cloud_rain,"Precipitation",current==null?"Not loaded":rainAmount(current.precipitationMm)));
        View water=factor(R.drawable.ic_temperature,"Water temperature",waterTemperatureLabel());water.setOnClickListener(v->editWaterTemperature());left.addView(water);
        View daylight=factor(R.drawable.ic_sun,"Daylight",daylightLabel());daylight.setOnClickListener(v->showDaylight());left.addView(daylight);
        View moon=factor(R.drawable.ic_moon,"Moon",moonShort()+" · day "+MoonCalc.cycleDay(System.currentTimeMillis()));moon.setOnClickListener(v->showMoon());right.addView(moon);View geomagnetic=factor(R.drawable.ic_compass,"Geomagnetic activity",kpLabel());geomagnetic.setOnClickListener(v->showGeomagnetic());right.addView(geomagnetic);
        View seaFactor=factor(R.drawable.ic_waves,"Sea",seaLabel());seaFactor.setOnClickListener(v->showSea());right.addView(seaFactor);right.addView(factor(R.drawable.ic_droplet,"Humidity",current==null?"Not loaded":percent(current.humidityPercent)));
        factors.addView(left,weight());factors.addView(right,weight());body.addView(factors,gap(10));
        body.addView(text(s.species + " · " + todayOutlook(), 12, MUTED, false), gap(10));
        if (s.forecast == null) body.addView(forecastLoadAction(true), gap(8));
        LinearLayout actions = row();
        actions.addView(button("CHANGE VIEW", 0, false, () -> host.go("home")), weight());
        actions.addView(button("DATA SOURCE", R.drawable.ic_help, false, this::showForecastSource), weight());
        body.addView(actions, gap(0));
        return root;
    }
    private View factor(int id,String title,String value){
        LinearLayout item=row();item.setGravity(Gravity.CENTER_VERTICAL);item.addView(icon(id,MUTED,22));LinearLayout copy=col();copy.setPadding(dp(5),dp(5),0,dp(5));copy.addView(text(title,12,INK,false));copy.addView(text(value,11,MUTED,false));item.addView(copy,new LinearLayout.LayoutParams(0,-2,1));return item;
    }
    private View today(){
        LinearLayout root=base(false,false);root.addView(connectionStatus(),new LinearLayout.LayoutParams(-1,dp(28)));root.addView(forecastViewTabs(),new LinearLayout.LayoutParams(-1,dp(42)));
        LinearLayout body=scrollBody(root,10);
        if(forecastView==1)addBiteSummary(body);else if(forecastView==2)addCharts(body);else todayNow(body);
        LinearLayout footer=col();footer.setPadding(dp(10),dp(6),dp(10),dp(8));footer.addView(button("START TRIP",R.drawable.ic_navigation,true,()->host.go("tripSetup")));root.addView(footer);
        SwipeSwitchLayout swipe=new SwipeSwitchLayout(a);swipe.configure(false,new SwipeSwitchLayout.Listener(){public void onSwipeLeft(){host.go("map");}public void onSwipeRight(){host.go("map");}});swipe.addView(root,new FrameLayout.LayoutParams(-1,-1));return swipe;
    }

    /** Button, GPS and local saving at a glance, under the header of every forecast view. */
    private View connectionStatus() {
        LinearLayout status = row();
        status.setPadding(dp(10), 0, dp(10), 0);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.addView(tinyStatus(R.drawable.ic_bluetooth, s.connected ? "Flic connected" : "Flic offline", ACCENT));
        status.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
        status.addView(tinyStatus(R.drawable.ic_map_pin, gps(), MUTED));
        status.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
        status.addView(tinyStatus(R.drawable.ic_download, "Local capture", ACCENT));
        return status;
    }

    /** Views of the Forecast tab: the current weather, then the bite summary for every fish. */
    private View forecastViewTabs() {
        String[] labels = FORECAST_VIEWS;
        LinearLayout tabs = row();
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(dp(10), dp(5), dp(10), dp(3));
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            View tab = chip(labels[i], forecastView == i, () -> { forecastView = index; host.go("home"); });
            tab.setSelected(forecastView == i);
            tab.setContentDescription(labels[i] + (forecastView == i ? ", selected" : ""));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
            params.setMargins(i == 0 ? 0 : dp(3), 0, i == labels.length - 1 ? 0 : dp(3), 0);
            tabs.addView(tab, params);
        }
        return tabs;
    }

    /** Weather charts for the next 5 days, one under the other, plus sea level and river flow where there is data. */
    private void addCharts(LinearLayout body) {
        if (s.forecast == null) {
            section(body, "Charts", "Next 5 days");
            body.addView(text("Load the forecast to see the charts.", 12, MUTED, false), gap(8));
            body.addView(forecastLoadAction(true), gap(8));
            return;
        }
        java.time.ZoneId zone = weatherZone().toZoneId();
        LocalDate today = LocalDate.now(zone);
        long start = today.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = today.plusDays(5).atStartOfDay(zone).toInstant().toEpochMilli();
        List<ForecastHour> hours = new ArrayList<>();
        for (ForecastHour hour : s.forecast.hours) if (hour.timeMillis >= start && hour.timeMillis < end) hours.add(hour);
        int n = hours.size();
        long[] times = new long[n];
        double[] temperatures = new double[n], winds = new double[n], gusts = new double[n], rain = new double[n], clouds = new double[n];
        double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            ForecastHour hour = hours.get(i);
            times[i] = hour.timeMillis;
            temperatures[i] = Double.isFinite(hour.temperatureC) ? (s.imperial ? hour.temperatureC * 9 / 5 + 32 : hour.temperatureC) : Double.NaN;
            winds[i] = Double.isFinite(hour.windSpeedKmh) && hour.windSpeedKmh >= 0 ? displayWind(hour.windSpeedKmh) : Double.NaN;
            gusts[i] = Double.isFinite(hour.windGustKmh) && hour.windGustKmh >= 0 ? displayWind(hour.windGustKmh) : Double.NaN;
            rain[i] = hour.precipitationProbabilityPercent < 0 ? Double.NaN : hour.precipitationProbabilityPercent;
            clouds[i] = hour.cloudCoverPercent < 0 ? Double.NaN : hour.cloudCoverPercent;
            if (Double.isFinite(hour.temperatureC)) { low = Math.min(low, hour.temperatureC); high = Math.max(high, hour.temperatureC); }
        }

        addPressureChart(body);

        section(body, "Air temperature", "Next 5 days · " + (s.imperial ? "°F" : "°C"));
        String temperatureSummary = Double.isFinite(low) ? "From " + temperature(low) + " to " + temperature(high) : "No temperature data";
        Runnable openTemperature = () -> openTemperatureZoom(start, end);
        SeriesChart temperatureChart = new SeriesChart(times, temperatures, null, AMBER, start, end, Double.NaN, Double.NaN, Double.NaN, 3,
                "Air temperature, next 5 days. " + temperatureSummary);
        body.addView(!Double.isFinite(temperatureChart.low) ? temperatureChart : expandable(temperatureChart, "Open the air temperature chart full size", openTemperature),
                new LinearLayout.LayoutParams(-1, dp(110)));
        body.addView(text(temperatureSummary, 12, INK, false), gap(10));

        double strongest = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < n; i++) if (Double.isFinite(gusts[i])) strongest = Math.max(strongest, gusts[i]);
        boolean anyGust = Double.isFinite(strongest);
        section(body, "Wind", "Next 5 days · " + windUnit().symbol + (anyGust ? " · dashed: gusts" : ""));
        String windSummary = anyGust ? "Strongest gust " + Math.round(strongest) + " " + windUnit().symbol : "Hourly mean wind";
        SeriesChart windChart = new SeriesChart(times, winds, anyGust ? gusts : null, Color.rgb(24, 225, 196), start, end, 0, Double.NaN, Double.NaN, 3,
                "Wind, next 5 days. " + windSummary);
        body.addView(!Double.isFinite(windChart.low) ? windChart : expandable(windChart, "Open the wind chart full size", () -> openWindZoom(start, end)),
                new LinearLayout.LayoutParams(-1, dp(110)));
        body.addView(text(windSummary, 12, INK, false), gap(10));

        section(body, "Rain chance and cloud", "Next 5 days · % · dashed: cloud");
        SeriesChart rainChart = new SeriesChart(times, rain, clouds, SKY, start, end, 0, 100, 50, 3,
                "Precipitation probability and cloud cover, next 5 days");
        body.addView(!Double.isFinite(rainChart.low) ? rainChart : expandable(rainChart, "Open the rain chance and cloud chart full size", () -> openRainZoom(start, end)),
                new LinearLayout.LayoutParams(-1, dp(96)));
        body.addView(gapView(10));

        GeomagneticForecast kp = s.forecast.geomagnetic;
        if (kp != null && !kp.blocks.isEmpty()) {
            List<GeomagneticForecast.Block> blocks = new ArrayList<>();
            for (GeomagneticForecast.Block block : kp.blocks) {
                if (block.startMillis + 3 * 3_600_000L > start && block.startMillis < end) blocks.add(block);
            }
            long[] kpTimes = new long[blocks.size() * 2];
            double[] kpValues = new double[kpTimes.length];
            for (int i = 0; i < blocks.size(); i++) {
                // A flat step for each 3-hour block, as NOAA publishes it.
                kpTimes[2 * i] = Math.max(start, blocks.get(i).startMillis);
                kpTimes[2 * i + 1] = Math.min(end, blocks.get(i).startMillis + 3 * 3_600_000L);
                kpValues[2 * i] = kpValues[2 * i + 1] = blocks.get(i).kp;
            }
            GeomagneticForecast.Block peak = kp.max(System.currentTimeMillis(), end);
            String kpSummary = kpLabel() + (peak == null ? "" : String.format(Locale.US, " · peak Kp %.1f %s", peak.kp,
                    weatherTime(peak.startMillis, "EEE HH:mm")));
            section(body, "Geomagnetic activity", "NOAA Kp index · 3-day forecast");
            SeriesChart chart = new SeriesChart(kpTimes, kpValues, null, PURPLE, start, end, 0, 9, 3, 3,
                    "Geomagnetic Kp index. " + kpSummary);
            View shown = !Double.isFinite(chart.low) ? chart : expandable(chart, "Open the geomagnetic chart full size", () -> openGeomagneticZoom(start, end));
            // Tapping the chart itself keeps explaining it; only the button opens it full size.
            chart.setOnClickListener(v -> showGeomagnetic());
            body.addView(shown, new LinearLayout.LayoutParams(-1, dp(96)));
            body.addView(text(kpSummary, 12, INK, false), gap(10));
        }
        addSeaLevelChart(body);
        addRiverChart(body);
        body.addView(text("Open-Meteo weather model · charts show the forecast, not measurements.", 11, MUTED, false), gap(8));
    }

    private View gapView(int height) {
        View space = new View(a);
        space.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(height)));
        return space;
    }

    /** Every fish side by side for one day in 3-hour blocks, like a timetable; tap a fish to follow it. */
    private void addBiteSummary(LinearLayout body) {
        if (s.forecast == null || s.forecast.upcomingHours(System.currentTimeMillis()).isEmpty()) {
            section(body, "Bite summary", "All " + FishingAdvisor.SPECIES.length + " fish");
            body.addView(text("Load the forecast to compare fish.", 12, MUTED, false), gap(8));
            if (s.forecast == null) body.addView(forecastLoadAction(true), gap(8));
            return;
        }
        java.time.ZoneId zone = weatherZone().toZoneId();
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now(zone);
        long lastHour = s.forecast.hours.get(s.forecast.hours.size() - 1).timeMillis;
        LinearLayout days = row();
        days.setGravity(Gravity.CENTER_VERTICAL);
        int dayCount = 0;
        for (int i = 0; i < 5; i++) {
            long dayStart = now.toLocalDate().plusDays(i).atStartOfDay(zone).toInstant().toEpochMilli();
            if (i > 0 && dayStart > lastHour) break;
            final int index = i;
            String label = i == 0 ? "Today" : weatherTime(dayStart + 12 * 3_600_000L, "EEE d");
            View chip = chip(label, summaryDay == i, () -> { summaryDay = index; host.go("home"); });
            chip.setSelected(summaryDay == i);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(32), 1);
            params.setMargins(i == 0 ? 0 : dp(2), 0, dp(2), 0);
            days.addView(chip, params);
            dayCount++;
        }
        if (summaryDay >= dayCount) summaryDay = 0;
        long start = summaryDay == 0
                ? now.truncatedTo(java.time.temporal.ChronoUnit.HOURS).withHour(now.getHour() / 3 * 3).toInstant().toEpochMilli()
                : now.toLocalDate().plusDays(summaryDay).atStartOfDay(zone).toInstant().toEpochMilli();
        section(body, "Bite summary", summaryDay == 0 ? "Next 24 h · best fish first" : "Whole day · best fish first");
        body.addView(days, gap(6));
        Set<String> mine = myFish();
        LinearLayout choice = row();
        choice.setGravity(Gravity.CENTER_VERTICAL);
        choice.setMinimumHeight(dp(34));
        String count = mine.isEmpty() ? "All " + FishingAdvisor.SPECIES.length + " fish"
                : "My fish · " + mine.size() + " of " + FishingAdvisor.SPECIES.length;
        choice.addView(text(count, 13, INK, false), new LinearLayout.LayoutParams(0, -2, 1));
        choice.addView(icon(R.drawable.ic_list_check, ACCENT, 17));
        TextView edit = text("CHOOSE FISH", 12, ACCENT, false);
        edit.setPadding(dp(4), 0, 0, 0);
        choice.addView(edit);
        choice.setContentDescription(count + ". Choose which fish to show");
        choice.setOnClickListener(v -> chooseMyFish());
        body.addView(choice, gap(2));
        body.addView(biteTable(start, true, true, mine.isEmpty() ? null : mine), gap(4));
        body.addView(text("Indicative 0–5 score for each fish in 3-hour blocks, from time of day and weather. "
                + "It is a planning hint, not a promise. Tap a fish to follow it on the forecast.", 11, MUTED, false), gap(4));
        body.addView(bestWindowLine(), gap(8));
    }

    private static final String MY_FISH = "my_fish";

    /** Fish chosen for the bite summary; empty means all of them. */
    private Set<String> myFish() {
        String saved = a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE).getString(MY_FISH, "");
        Set<String> known = new HashSet<>(Arrays.asList(FishingAdvisor.SPECIES)), mine = new LinkedHashSet<>();
        for (String fish : saved.split("\\|")) if (known.contains(fish)) mine.add(fish);
        return mine;
    }

    private void chooseMyFish() {
        String[] names = FishingAdvisor.SPECIES.clone();
        Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
        Set<String> mine = myFish();
        boolean[] checked = new boolean[names.length];
        for (int i = 0; i < names.length; i++) checked[i] = mine.contains(names[i]);
        new AlertDialog.Builder(a).setTitle("Tick the fish to show")
                .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Save", (dialog, which) -> {
                    List<String> chosen = new ArrayList<>();
                    for (int i = 0; i < names.length; i++) if (checked[i]) chosen.add(names[i]);
                    // None or every fish ticked both mean "show all".
                    saveMyFish(chosen.size() == names.length ? Collections.emptyList() : chosen);
                })
                .setNeutralButton("Show all", (dialog, which) -> saveMyFish(Collections.emptyList()))
                .setNegativeButton("Cancel", null).show();
    }

    private void saveMyFish(List<String> fish) {
        a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE).edit()
                .putString(MY_FISH, android.text.TextUtils.join("|", fish)).apply();
        host.go("home");
    }

    /** The current weather in a simple layout: a summary card, six factors, the next 24 h in 3-hour steps and 5 days. */
    private void todayNow(LinearLayout body) {
        WeatherSnapshot now = s.forecast == null ? null : s.forecast.current;
        long time = System.currentTimeMillis();
        LinearLayout hero = panel(8), top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(hourIcon(now == null ? -1 : now.weatherCode, time, AMBER, 46));
        LinearLayout weather = col();
        weather.setPadding(dp(8), 0, dp(6), 0);
        weather.addView(text(now == null ? "—" : temperature(now.temperatureC), 30, INK, false));
        weather.addView(text(now == null ? "Not loaded" : weatherCondition(now.weatherCode), 12, MUTED, false));
        top.addView(weather, new LinearLayout.LayoutParams(0, -2, 1));
        BiteOutlook bite = biteNow(time);
        LinearLayout fish = col();
        fish.setGravity(Gravity.END);
        LinearLayout name = row();
        name.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        name.addView(text(s.species, 17, INK, false));
        ImageView fishIcon = icon(R.drawable.ic_fish, LIME, 18);
        fishIcon.setPadding(dp(5), 0, 0, 0);
        name.addView(fishIcon, new LinearLayout.LayoutParams(dp(23), dp(18)));
        fish.addView(name);
        if (bite != null) {
            fish.addView(biteFish(bite.score), gap(3));
            fish.addView(text("Bite now " + bite.score + "/" + BiteOutlook.MAX + " · indicative", 11, MUTED, false));
        } else {
            fish.addView(text("Change fish", 11, ACCENT, false), gap(3));
        }
        fish.setContentDescription(s.species + (bite == null ? "" : ", bite outlook now " + bite.score + " of " + BiteOutlook.MAX)
                + ". Change fish");
        fish.setOnClickListener(v -> openForecastFishPicker());
        top.addView(fish);
        hero.addView(top);
        TextView guide = text(todayOutlook(), 12, MUTED, false);
        guide.setPadding(0, dp(6), 0, 0);
        hero.addView(guide);
        body.addView(hero, gap(4));
        body.addView(bestWindowLine(), gap(4));

        ForecastHour hourNow = hourAt(time);
        String clouds = hourNow == null || hourNow.cloudCoverPercent < 0 ? "—" : hourNow.cloudCoverPercent + "%";
        LinearLayout factors = row(), left = col(), right = col();
        View pressureFactor = factor(R.drawable.ic_gauge, "Pressure", now == null ? "—" : pressure(now.pressureHpa));
        pressureFactor.setOnClickListener(v -> choosePressureUnit());
        pressureFactor.setContentDescription("Pressure, " + (now == null ? "not loaded" : pressure(now.pressureHpa)) + ". Change pressure unit");
        left.addView(pressureFactor);
        left.addView(windFactor(now, "—"));
        left.addView(factor(R.drawable.ic_droplet, "Humidity · Clouds", (now == null ? "—" : percent(now.humidityPercent)) + " · " + clouds));
        View kp = factor(R.drawable.ic_compass, "Geomagnetic activity", kpLabel());
        kp.setOnClickListener(v -> showGeomagnetic());
        right.addView(kp);
        View sun = factor(R.drawable.ic_sun, "Sun", sunTimes());
        sun.setOnClickListener(v -> showDaylight());
        right.addView(sun);
        String moonLine = moonShort() + (s.forecast == null ? "" : " · " + moonTimes(LocalDate.now(weatherZone().toZoneId()))
                .replace("Moonrise ", "↑").replace("Moonset ", "↓"));
        View moon = factor(R.drawable.ic_moon, "Moon", moonLine);
        moon.setOnClickListener(v -> showMoon());
        right.addView(moon);
        factors.addView(left, weight());
        factors.addView(right, weight());
        body.addView(factors, gap(4));

        addDayHours(body, time);
        section(body,"Next 5 days",forecastCaption());body.addView(dailyStrip(false),gap(5));
        if(s.forecast==null)body.addView(forecastLoadAction(false),gap(4));else body.addView(actionLink(R.drawable.ic_cloud_sun,"DETAILED FORECAST",ACCENT,()->host.go("forecastDetail")),gap(4));
    }

    /**
     * The 3-hour grid with a day switch: the next 24 h from the current hour, or one of the next days
     * from midnight. Past days are not shown here.
     */
    private void addDayHours(LinearLayout body, long time) {
        java.time.ZoneId zone = weatherZone().toZoneId();
        LocalDate today = LocalDate.now(zone);
        long lastHour = s.forecast == null || s.forecast.hours.isEmpty() ? 0 : s.forecast.hours.get(s.forecast.hours.size() - 1).timeMillis;
        int dayCount = 1;
        while (dayCount < 5 && today.plusDays(dayCount).atStartOfDay(zone).toInstant().toEpochMilli() <= lastHour) dayCount++;
        if (nowDay >= dayCount) nowDay = 0;
        List<ForecastHour> slots = new ArrayList<>();
        String title;
        if (nowDay == 0) {
            title = "Next 24 hours";
            List<ForecastHour> hours = s.forecast == null ? Collections.emptyList() : s.forecast.upcomingHours(time);
            for (int i = 0; i < 8; i++) slots.add(i * 3 < hours.size() ? hours.get(i * 3) : null);
        } else {
            long start = today.plusDays(nowDay).atStartOfDay(zone).toInstant().toEpochMilli();
            title = weatherTime(start + 12 * 3_600_000L, "EEEE, MMM d");
            // Hours by clock time from local midnight, so a daylight-saving change keeps 00, 03 ... 21.
            for (int i = 0; i < 8; i++) {
                long slot = today.plusDays(nowDay).atStartOfDay(zone).plusHours(i * 3L).toInstant().toEpochMilli();
                slots.add(hourAt(slot));
            }
        }
        section(body, title, s.forecast == null ? "Not loaded" : "Every 3 hours · tap for details");
        if (dayCount > 1) {
            LinearLayout days = row();
            days.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = 0; i < dayCount; i++) {
                final int index = i;
                String label = i == 0 ? "24 h" : weatherTime(today.plusDays(i).atStartOfDay(zone).toInstant().toEpochMilli()
                        + 12 * 3_600_000L, "EEE d");
                View chip = chip(label, nowDay == i, () -> { nowDay = index; host.go("home"); });
                chip.setSelected(nowDay == i);
                chip.setContentDescription((i == 0 ? "Next 24 hours" : label) + (nowDay == i ? ", selected" : ""));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(32), 1);
                params.setMargins(i == 0 ? 0 : dp(2), 0, dp(2), 0);
                days.addView(chip, params);
            }
            body.addView(days, gap(4));
        }
        body.addView(threeHourGrid(slots), gap(4));
    }

    /** Two rows of four cells; a null slot shows a dash. */
    private View threeHourGrid(List<ForecastHour> slots) {
        LinearLayout grid = col();
        List<BiteOutlook> outlooks = biteOutlooks();
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout line = row();
            for (int column = 0; column < 4; column++) {
                int offset = rowIndex * 4 + column;
                ForecastHour hour = offset < slots.size() ? slots.get(offset) : null;
                int index = hour == null ? -1 : s.forecast.hours.indexOf(hour);
                ForecastHour previous = index > 0 ? s.forecast.hours.get(index - 1) : null;
                BiteOutlook bite = index < 0 || outlooks.isEmpty() ? null : outlooks.get(index);
                line.addView(hourCell(hour, hour == null ? Double.NaN : FishingAdvisor.pressureChangeHpa(previous, hour), bite, false), weight());
            }
            grid.addView(line, gap(rowIndex == 0 ? 8 : 0));
        }
        return grid;
    }

    /** The forecast hour that contains {@code time}, or null. */
    private ForecastHour hourAt(long time) {
        if (s.forecast == null) return null;
        for (ForecastHour hour : s.forecast.hours) if (hour.timeMillis <= time && time < hour.timeMillis + 3_600_000L) return hour;
        return null;
    }

    private BiteOutlook biteNow(long time) {
        for (BiteOutlook bite : biteOutlooks()) if (bite.timeMillis <= time && time < bite.timeMillis + 3_600_000L) return bite;
        return null;
    }

    /** "08:12 – 15:46" today, or the polar case. */
    private String sunTimes() {
        SunCalc.Day day = sunDay(LocalDate.now(weatherZone().toZoneId()));
        if (day == null) return "Not loaded";
        if (day.polarNight) return "Polar night";
        if (day.midnightSun) return "Midnight sun";
        return weatherTime(day.sunrise, "HH:mm") + " – " + weatherTime(day.sunset, "HH:mm");
    }

    /** Before sunrise or after sunset at the forecast location; false without a location. */
    private boolean isNight(long time) {
        if (s.forecast == null) return false;
        SunCalc.Day day = sunDay(java.time.Instant.ofEpochMilli(time).atZone(weatherZone().toZoneId()).toLocalDate());
        if (day == null || day.midnightSun) return false;
        return day.polarNight || time < day.sunrise || time >= day.sunset;
    }

    /** Weather icon for a moment: a clear or partly cloudy night shows the moon or a cloud instead of the sun. */
    private ImageView hourIcon(int code, long time, int color, int size) {
        ImageView image = conditionIcon(code, color, size);
        if (code >= 0 && code <= 2 && isNight(time)) image.setImageResource(code == 2 ? R.drawable.ic_cloud : R.drawable.ic_moon);
        return image;
    }

    private View dailyStrip(boolean detailed) {
        LinearLayout days = row();
        List<ForecastDay> upcoming = remainingForecastDays(detailed ? 7 : 5);
        if (upcoming.isEmpty()) {
            TextView empty = text(s.forecast == null ? "Load the forecast for this location." : "No upcoming days in the saved forecast.", 14, MUTED, false);
            empty.setPadding(dp(8), dp(20), dp(8), dp(20)); days.addView(empty); return days;
        }
        List<BiteOutlook> outlooks = biteOutlooks();
        for (int i = 0; i < Math.min(detailed ? 7 : 5, upcoming.size()); i++) {
            ForecastDay d = upcoming.get(i);
            List<BiteOutlook> window = dayWindow(outlooks, d);
            LinearLayout cell = col(); cell.setGravity(Gravity.CENTER); cell.setPadding(dp(2), dp(5), dp(2), dp(5));
            cell.addView(text(shortDate(d.date), 12, i == 0 ? ACCENT : MUTED, false));
            cell.addView(conditionIcon(d.weatherCode, INK, 27));
            TextView temperatures=text(temperature(d.maxTemperatureC) + " / " + temperature(d.minTemperatureC),12,INK,false);
            temperatures.setSingleLine(true);temperatures.setGravity(Gravity.CENTER);
            temperatures.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            cell.addView(temperatures,new LinearLayout.LayoutParams(-1,dp(19)));
            hourValue(cell, R.drawable.ic_droplet, percent(d.precipitationProbabilityPercent));
            String bite = "";
            if (!window.isEmpty()) {
                int score = window.get(0).score;
                LinearLayout metric = row();
                metric.setGravity(Gravity.CENTER);
                metric.addView(icon(R.drawable.ic_fish, biteColor(score), 15));
                metric.addView(text(" " + score + "/" + BiteOutlook.MAX, 11, biteColor(score), score >= 4));
                cell.addView(metric, gap(3));
                bite = ", best bite outlook " + score + " of " + BiteOutlook.MAX;
            }
            cell.setContentDescription(shortDate(d.date) + ", " + weatherCondition(d.weatherCode)
                    + ", high " + temperature(d.maxTemperatureC) + ", low " + temperature(d.minTemperatureC)
                    + ", precipitation chance " + percent(d.precipitationProbabilityPercent) + bite);
            cell.setOnClickListener(v -> showForecastDay(d, window));
            days.addView(cell, weight());
        }
        return scrollColumns(days, 5);
    }
    public void openForecastFishPicker() {
        if (fishFilterButton != null) showFishPicker(fishFilterButton, s.species);
    }

    public void dismissFishPicker() {
        if (fishPopup != null) fishPopup.dismiss();
    }

    public boolean isFishPickerShowing() {
        return fishPopup != null && fishPopup.isShowing();
    }

    public void showFishPicker(View anchor, String selected) {
        if (isFishPickerShowing() || !anchor.isAttachedToWindow() || a.isFinishing() || a.isDestroyed()) return;
        String[] names = FishingAdvisor.SPECIES.clone();
        Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
        ListPopupWindow popup = new ListPopupWindow(a);
        fishPopup = popup;
        popup.setAnchorView(anchor);
        popup.setModal(true);
        popup.setDropDownGravity(Gravity.END);
        popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        int width = Math.round(anchor.getRootView().getWidth() * 0.76f);
        popup.setWidth(Math.min(dp(360), width));
        popup.setBackgroundDrawable(shape(PANEL, LINE, 6));
        popup.setAdapter(new ArrayAdapter<String>(a, android.R.layout.simple_list_item_single_choice, names) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                FishChoice choice = recycled != null ? (FishChoice) recycled : new FishChoice();
                String fish = getItem(position);
                choice.bind(fish, fish.equals(selected));
                return choice;
            }
        });
        popup.setOnItemClickListener((parent, item, position, id) -> {
            String fish = names[position];
            if (!fish.equals(selected)) host.species(fish);
            popup.dismiss();
        });
        View.OnAttachStateChangeListener attachment = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { }
            @Override public void onViewDetachedFromWindow(View v) { popup.dismiss(); }
        };
        anchor.addOnAttachStateChangeListener(attachment);
        popup.setOnDismissListener(() -> {
            anchor.removeOnAttachStateChangeListener(attachment);
            if (fishPopup == popup) {
                fishPopup = null;
                host.fishPickerClosed();
            }
        });
        popup.show();
        ListView list = popup.getListView();
        list.setContentDescription("Fish species");
        list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        int current = Arrays.asList(names).indexOf(selected);
        if (current >= 0) {
            list.setItemChecked(current, true);
            list.setSelection(current);
        }
    }

    private final class FishChoice extends LinearLayout implements Checkable {
        private final ImageView thumbnail;
        private final TextView label;
        private final ImageView check;
        private boolean checked;

        FishChoice() {
            super(a);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(52));
            setPadding(dp(10), dp(4), dp(10), dp(4));
            thumbnail = new ImageView(a);
            thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);
            thumbnail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(thumbnail, new LinearLayout.LayoutParams(dp(58), dp(40)));
            label = text("", 16, INK, false);
            label.setPadding(dp(10), 0, dp(6), 0);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            check = icon(R.drawable.ic_check, ACCENT, 18);
            addView(check);
        }

        void bind(String name, boolean selected) {
            thumbnail.setImageResource(fishThumbnail(name));
            label.setText(name);
            setContentDescription(name);
            setChecked(selected);
        }

        @Override public boolean isChecked() { return checked; }

        @Override public void setChecked(boolean value) {
            checked = value;
            check.setVisibility(value ? VISIBLE : INVISIBLE);
            setBackgroundColor(value ? Palette.SELECTED : Color.TRANSPARENT);
        }

        @Override public void toggle() { setChecked(!checked); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName(CheckedTextView.class.getName());
            info.setCheckable(true);
            info.setChecked(checked);
        }
    }

    private static int fishThumbnail(String name) {
        switch (name) {
            case "Asp": return R.drawable.fish_asp;
            case "Atlantic cod": return R.drawable.fish_atlantic_cod;
            case "Atlantic herring": return R.drawable.fish_atlantic_herring;
            case "Atlantic mackerel": return R.drawable.fish_atlantic_mackerel;
            case "Atlantic salmon": return R.drawable.fish_atlantic_salmon;
            case "Barbel": return R.drawable.fish_barbel;
            case "Burbot": return R.drawable.fish_burbot;
            case "Carp": return R.drawable.fish_carp;
            case "Chub": return R.drawable.fish_chub;
            case "Common bream": return R.drawable.fish_common_bream;
            case "Common dab": return R.drawable.fish_common_dab;
            case "Common dace": return R.drawable.fish_common_dace;
            case "Crucian carp": return R.drawable.fish_crucian_carp;
            case "European flounder": return R.drawable.fish_european_flounder;
            case "European grayling": return R.drawable.fish_european_grayling;
            case "European plaice": return R.drawable.fish_european_plaice;
            case "European seabass": return R.drawable.fish_european_seabass;
            case "Garfish": return R.drawable.fish_garfish;
            case "Perch": return R.drawable.fish_perch;
            case "Pike": return R.drawable.fish_pike;
            case "Pollack": return R.drawable.fish_pollack;
            case "Roach": return R.drawable.fish_roach;
            case "Rudd": return R.drawable.fish_rudd;
            case "Sea trout": return R.drawable.fish_sea_trout;
            case "Tench": return R.drawable.fish_tench;
            case "Trout": return R.drawable.fish_trout;
            case "Turbot": return R.drawable.fish_turbot;
            case "Wels catfish": return R.drawable.fish_wels_catfish;
            case "Zander": return R.drawable.fish_zander;
            default: return R.drawable.ic_fish;
        }
    }
    /** The selected fish's best run of hours on this forecast day, from now on; empty without hourly data. */
    private List<BiteOutlook> dayWindow(List<BiteOutlook> outlooks, ForecastDay day) {
        try {
            return BiteOutlook.bestOfDay(outlooks, LocalDate.parse(day.date), weatherZone().toZoneId(),
                    System.currentTimeMillis() - 3_600_000L);
        } catch (java.time.format.DateTimeParseException invalid) {
            return Collections.emptyList();
        }
    }

    private void showForecastDay(ForecastDay day, List<BiteOutlook> window) {
        StringBuilder details = new StringBuilder(weatherCondition(day.weatherCode));
        if (!window.isEmpty()) {
            BiteOutlook start = window.get(0), end = window.get(window.size() - 1);
            details.append("\n").append(s.species).append(" bite outlook ").append(start.score).append("/")
                    .append(BiteOutlook.MAX);
            String from = weatherTime(start.timeMillis, "HH:mm"), to = weatherTime(end.timeMillis + 3_600_000L, "HH:mm");
            // A flat day runs from midnight to midnight.
            details.append(from.equals(to) ? " all day" : " at best, " + from + "–" + to).append(" (indicative)");
        }
        details.append("\nLow ").append(temperature(day.minTemperatureC)).append(" · High ").append(temperature(day.maxTemperatureC));
        details.append("\nPrecipitation ").append(percent(day.precipitationProbabilityPercent)).append(" · ").append(rainAmount(day.precipitationMm));
        if (day.cloudCoverMeanPercent >= 0) details.append("\nCloud cover ").append(day.cloudCoverMeanPercent).append("% on average");
        details.append("\nMax wind ").append(windSpeed(day.maxWindSpeedKmh));
        if (Double.isFinite(day.maxWindGustKmh)) details.append(" · gusts ").append(windSpeed(day.maxWindGustKmh));
        if (day.dominantWindDirectionDegrees >= 0)
            details.append("\nMostly from ").append(WeatherSnapshot.compass(day.dominantWindDirectionDegrees));
        if (day.sunrise.length() >= 16) details.append("\nSunrise ").append(day.sunrise.substring(11, 16));
        if (day.sunset.length() >= 16) details.append("\nSunset ").append(day.sunset.substring(11, 16));
        try {
            String twilight = twilightLine(LocalDate.parse(day.date));
            if (!twilight.isEmpty()) details.append("\n").append(twilight);
        } catch (java.time.format.DateTimeParseException ignored) {
            // No twilight line for a date that cannot be read.
        }
        try {
            LocalDate date = LocalDate.parse(day.date);
            long noon = date.atTime(12, 0).atZone(weatherZone().toZoneId()).toInstant().toEpochMilli();
            details.append("\nMoon ").append(MoonCalc.phaseName(MoonCalc.phase(noon)).toLowerCase(Locale.US))
                    .append(", ").append(Math.round(MoonCalc.illumination(noon) * 100)).append("% lit");
            String times = moonTimes(date);
            if (!times.isEmpty()) details.append("\n").append(times);
        } catch (java.time.format.DateTimeParseException ignored) {
            // The day list keeps provider dates as text; skip the Moon line for one that cannot be read.
        }
        details.append("\n\n").append(s.species).append(" · Conditions guide\n").append(guidanceFor(day));
        message(shortDate(day.date), details.toString());
    }

    /** Sun times at the forecast location, or null without a forecast. */
    private SunCalc.Day sunDay(LocalDate date) {
        return s.forecast == null ? null : SunCalc.day(date, s.forecast.latitude, s.forecast.longitude);
    }

    private static String duration(long millis) {
        long minutes = Math.round(millis / 60_000d);
        return minutes / 60 + " h " + String.format(Locale.US, "%02d", minutes % 60) + " min";
    }

    private String daylightLabel() {
        SunCalc.Day day = sunDay(LocalDate.now(weatherZone().toZoneId()));
        if (day == null) return "Not loaded";
        if (day.polarNight) return "Polar night";
        if (day.midnightSun) return "Midnight sun";
        return duration(day.daylightMillis());
    }

    /** "Civil dawn 07:16 · dusk 16:36" plus the day length for a forecast day, or "". */
    private String twilightLine(LocalDate date) {
        SunCalc.Day day = sunDay(date);
        if (day == null) return "";
        String dawn = day.dawn < 0 ? (day.twilightAllNight ? "Light all night" : "No civil dawn")
                : "Civil dawn " + weatherTime(day.dawn, "HH:mm");
        String dusk = day.dusk < 0 ? "" : " · dusk " + weatherTime(day.dusk, "HH:mm");
        return dawn + dusk + "\nDay length " + duration(day.daylightMillis());
    }

    private void showDaylight() {
        LocalDate today = LocalDate.now(weatherZone().toZoneId());
        SunCalc.Day day = sunDay(today), yesterday = sunDay(today.minusDays(1));
        if (day == null) {
            message("Daylight", "Load the forecast first.");
            return;
        }
        StringBuilder body = new StringBuilder();
        if (day.polarNight) body.append("Polar night: the Sun stays below the horizon today.\n");
        if (day.midnightSun) body.append("Midnight sun: the Sun stays above the horizon all day.\n");
        if (day.twilightAllNight && !day.midnightSun) body.append("Twilight lasts all night.\n");
        body.append("Civil dawn ").append(day.dawn < 0 ? "—" : weatherTime(day.dawn, "HH:mm"))
                .append("\nSunrise ").append(day.sunrise < 0 ? "—" : weatherTime(day.sunrise, "HH:mm"))
                .append("\nSunset ").append(day.sunset < 0 ? "—" : weatherTime(day.sunset, "HH:mm"))
                .append("\nCivil dusk ").append(day.dusk < 0 ? "—" : weatherTime(day.dusk, "HH:mm"))
                .append("\n\nDay length ").append(duration(day.daylightMillis()));
        long change = Math.round((day.daylightMillis() - yesterday.daylightMillis()) / 60_000d);
        if (!day.polarNight && !day.midnightSun && !yesterday.polarNight && !yesterday.midnightSun)
            body.append(change == 0 ? " (same as yesterday)" : String.format(Locale.US, " (%+d min vs yesterday)", change));
        body.append("\n\nCivil twilight is when the Sun is less than 6° below the horizon: light enough to see without a lamp. "
                + "Dawn and dusk fish in the species guide are timed from sunrise and sunset.")
                .append("\n\nCalculated on this phone for the forecast location. Times can be a minute or two off.");
        message("Daylight", body.toString());
    }

    private String kpLabel() {
        GeomagneticForecast kp = s.forecast == null ? null : s.forecast.geomagnetic;
        GeomagneticForecast.Block now = kp == null ? null : kp.at(System.currentTimeMillis());
        if (now != null) return String.format(Locale.US, "Kp %.1f · %s", now.kp, GeomagneticForecast.level(now.kp));
        GeomagneticForecast.Block last = lastKp(kp);
        if (last == null) return s.forecast == null ? "Not loaded" : "No data · refresh";
        return String.format(Locale.US, "Kp %.1f · at %s", last.kp, kpTime(last));
    }

    /** NOAA's feed can miss a day, so a measured value up to 36 hours old is shown with its time. */
    private GeomagneticForecast.Block lastKp(GeomagneticForecast kp) {
        return kp == null ? null : kp.lastMeasured(System.currentTimeMillis(), 36 * 3_600_000L);
    }

    /** When a measured block ended: "21:00" today, "Sun 21:00" before that. */
    private String kpTime(GeomagneticForecast.Block block) {
        long end = block.startMillis + GeomagneticForecast.BLOCK_MILLIS;
        java.time.ZoneId zone = weatherZone().toZoneId();
        boolean today = java.time.Instant.ofEpochMilli(end).atZone(zone).toLocalDate().equals(LocalDate.now(zone));
        return weatherTime(end, today ? "HH:mm" : "EEE HH:mm");
    }

    private void showGeomagnetic() {
        GeomagneticForecast kp = s.forecast == null ? null : s.forecast.geomagnetic;
        if (kp == null) {
            message("Geomagnetic activity", "No Kp data yet. Refresh the forecast to load it from NOAA.");
            return;
        }
        long now = System.currentTimeMillis();
        StringBuilder body = new StringBuilder();
        GeomagneticForecast.Block current = kp.at(now);
        if (current != null) body.append(String.format(Locale.US, "Now Kp %.1f · %s (%s)", current.kp,
                GeomagneticForecast.level(current.kp), current.kind));
        GeomagneticForecast.Block last = current == null ? lastKp(kp) : null;
        if (last != null) body.append(String.format(Locale.US, "NOAA has no value for now. Last measured: Kp %.1f · %s at %s",
                last.kp, GeomagneticForecast.level(last.kp), kpTime(last)));
        java.time.ZoneId zone = weatherZone().toZoneId();
        LocalDate today = LocalDate.now(zone);
        for (int i = 0; i < 3; i++) {
            LocalDate date = today.plusDays(i);
            GeomagneticForecast.Block peak = kp.max(date.atStartOfDay(zone).toInstant().toEpochMilli(),
                    date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
            if (peak == null) continue;
            body.append("\n").append(i == 0 ? "Today" : shortDate(date.toString())).append(String.format(Locale.US,
                    ": up to Kp %.1f · %s", peak.kp, GeomagneticForecast.level(peak.kp)));
        }
        body.append("\n\nKp runs from 0 (calm) to 9 (extreme storm) for the whole planet. From Kp 5 NOAA calls it a "
                + "geomagnetic storm (G1–G5), and auroras may be seen farther from the poles.")
                .append("\n\nThe bite outlook does not use it: there is no reliable evidence that geomagnetic activity changes "
                        + "how fish feed.")
                .append("\n\nSource: NOAA Space Weather Prediction Center, updated with each forecast refresh.");
        message("Geomagnetic activity", body.toString());
    }

    /** Short phase label for a narrow metric, e.g. "Waxing 34%". */
    private String moonShort() {
        long now = System.currentTimeMillis();
        double phase = MoonCalc.phase(now);
        String name = MoonCalc.phaseName(phase);
        if (name.equals("New moon") || name.equals("Full moon")) return name;
        return (phase < 0.5 ? "Waxing " : "Waning ") + Math.round(MoonCalc.illumination(now) * 100) + "%";
    }

    /** Moonrise and moonset on a local date at the forecast location in time order, or "" without a location. */
    private String moonTimes(LocalDate date) {
        if (s.forecast == null) return "";
        long[] times = MoonCalc.riseSet(date, weatherZone().toZoneId(), s.forecast.latitude, s.forecast.longitude);
        String rise = times[0] < 0 ? "No moonrise" : "Moonrise " + weatherTime(times[0], "HH:mm");
        String set = times[1] < 0 ? "No moonset" : "Moonset " + weatherTime(times[1], "HH:mm");
        return times[1] >= 0 && (times[0] < 0 || times[1] < times[0]) ? set + " · " + rise : rise + " · " + set;
    }

    private void showMoon() {
        long now = System.currentTimeMillis();
        double phase = MoonCalc.phase(now);
        StringBuilder body = new StringBuilder(MoonCalc.phaseName(phase)).append(" · ")
                .append(Math.round(MoonCalc.illumination(now) * 100)).append("% lit")
                .append("\nDay ").append(MoonCalc.cycleDay(now)).append(" of the 29.5-day cycle");
        String times = moonTimes(LocalDate.now(weatherZone().toZoneId()));
        body.append("\n\n").append(times.isEmpty() ? "Load the forecast to see moonrise and moonset." : "Today: " + times);
        long full = MoonCalc.nextPhase(now, 0.5), fresh = MoonCalc.nextPhase(now, 0);
        if (full > 0) body.append("\nNext full moon ").append(weatherTime(full, "EEE, MMM d · HH:mm"));
        if (fresh > 0) body.append("\nNext new moon ").append(weatherTime(fresh, "EEE, MMM d · HH:mm"));
        body.append("\n\nCalculated on this phone for the forecast location. Times can be a few minutes off.")
                .append("\n\nThe bite outlook does not use the Moon: studies of its effect on catches disagree.");
        message("Moon", body.toString());
    }

    private View forecastLoadAction(boolean fullButton) {
        boolean needsLocation = !s.gps || !s.gpsEnabled;
        String label = needsLocation ? (s.gps ? "TURN ON LOCATION" : "ALLOW LOCATION")
                : (s.forecastLoading ? "LOADING…" : "LOAD FORECAST");
        Runnable action = () -> host.command(needsLocation ? "weatherLocation" : "refresh");
        View view = fullButton ? button(label, R.drawable.ic_refresh, true, action)
                : actionLink(R.drawable.ic_refresh, label, ACCENT, action);
        view.setEnabled(!s.forecastLoading);
        return view;
    }

    private String forecastCaption() {
        if (s.forecast == null) return s.forecastStatus.isEmpty() ? "Forecast not loaded" : s.forecastStatus;
        String stamp = weatherTime(s.forecast.fetchedAt, "MMM d, HH:mm");
        if (s.forecastLoading) return "Updating…";
        if (s.forecastStatus.startsWith("Offline")) return "Offline · " + stamp;
        return (s.forecastStatus.toLowerCase(Locale.US).contains("saved") ? "Saved · " : "Open-Meteo · ") + stamp;
    }

    private void showForecastSource() {
        String source = s.forecast == null ? "Open-Meteo forecast has not been loaded."
                : String.format(Locale.US, "Open-Meteo · %.3f°, %.3f°\nUpdated %s",
                        s.forecast.latitude, s.forecast.longitude, weatherTime(s.forecast.fetchedAt, "MMM d, yyyy · HH:mm z"));
        String notes = "Pressure change compares consecutive hourly forecasts. Times are local to the forecast location."
                + "\n\nPast years in the full-size charts: Open-Meteo Historical Weather (ERA5 and ECMWF models), GloFAS river model, "
                + "Open-Meteo Marine, and the Kp index of GFZ Potsdam (CC BY 4.0). They are model values, not readings from a station near you.";
        String guideSource = FishingAdvisor.guideSource(s.species);
        if (guideSource != null && !guideSource.isEmpty()) notes += "\n\n" + guideSource;
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Weather data")
                .setMessage(source + "\n" + s.forecastStatus + "\n\n" + notes)
                .setNeutralButton("IMAGE CREDITS", (d, button) -> showFishImageCredits())
                .setPositiveButton("OK", null).show();
        linkDialogUrls(dialog);
    }

    private void showFishImageCredits() {
        String credits;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                a.getAssets().open("fish-image-credits.txt"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) text.append(line).append('\n');
            credits = text.toString().trim();
        } catch (IOException unavailable) {
            credits = "Image credits are unavailable.";
        }
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Fish image credits")
                .setMessage(credits).setPositiveButton("OK", null).show();
        linkDialogUrls(dialog);
    }

    private static void linkDialogUrls(AlertDialog dialog) {
        TextView detail = dialog.findViewById(android.R.id.message);
        if (detail != null && Linkify.addLinks(detail, Linkify.WEB_URLS)) {
            detail.setMovementMethod(LinkMovementMethod.getInstance());
        }
    }

    private View hourlyStrip(boolean detailed) {
        long now = System.currentTimeMillis();
        List<ForecastHour> hours = s.forecast == null ? Collections.emptyList() : s.forecast.upcomingHours(now);
        int range = detailed ? (forecastHourRange == 0 ? 6 : forecastHourRange) : 4;
        LinearLayout strip = row();
        long slotMillis = 3_600_000L;
        long first = hours.isEmpty() ? now : now - Math.floorMod(now - hours.get(0).timeMillis, slotMillis);
        int firstIndex = hours.isEmpty() ? 0 : s.forecast.hours.indexOf(hours.get(0));
        ForecastHour previous = firstIndex > 0 ? s.forecast.hours.get(firstIndex - 1) : null;
        List<BiteOutlook> outlooks = biteOutlooks();
        for (int i = 0; i < hours.size(); i++) {
            ForecastHour hour = hours.get(i);
            if (hour.timeMillis >= first + range * slotMillis) break;
            BiteOutlook bite = outlooks.isEmpty() ? null : outlooks.get(firstIndex + i);
            strip.addView(hourCell(hour, FishingAdvisor.pressureChangeHpa(previous, hour), bite, detailed), weight());
            previous = hour;
        }
        if (strip.getChildCount() == 0) {
            for (int i = 0; i < Math.min(range, 6); i++) strip.addView(hourCell(null, Double.NaN, null, detailed), weight());
        }
        return scrollColumns(strip, 6);
    }

    private View hourCell(ForecastHour hour, double pressureChange, BiteOutlook bite, boolean detailed) {
        LinearLayout cell = col();
        cell.setGravity(Gravity.CENTER);
        cell.addView(text(hour == null ? "—" : weatherTime(hour.timeMillis, "HH:mm"), detailed ? 11 : 13, ACCENT, false));
        cell.addView(hourIcon(hour == null ? -1 : hour.weatherCode, hour == null ? 0 : hour.timeMillis, MUTED, detailed ? 26 : 28));
        String temperature = hour == null ? "—" : temperature(hour.temperatureC);
        String speed = hour == null ? "—" : windSpeed(hour.windSpeedKmh);
        if (detailed) {
            cell.addView(text(temperature, 16, INK, false));
            String direction = hour == null || hour.windDirectionDegrees < 0 ? "" : WeatherSnapshot.compass(hour.windDirectionDegrees) + " ";
            hourValue(cell, R.drawable.ic_wind, hour == null || !Double.isFinite(hour.windSpeedKmh) ? "—"
                    : direction + Math.round(displayWind(hour.windSpeedKmh)));
            hourValue(cell, R.drawable.ic_droplet, hour == null ? "—" : percent(hour.precipitationProbabilityPercent));
            hourValue(cell, R.drawable.ic_cloud, hour == null || hour.cloudCoverPercent < 0 ? "—" : hour.cloudCoverPercent + "%");
            hourValue(cell, R.drawable.ic_gauge, pressureDelta(pressureChange));
            if (bite != null) {
                LinearLayout metric = row();
                metric.setGravity(Gravity.CENTER);
                metric.addView(icon(R.drawable.ic_fish, biteColor(bite.score), 15));
                metric.addView(text(" " + bite.score + "/" + BiteOutlook.MAX, 11, biteColor(bite.score), false));
                cell.addView(metric, gap(3));
            }
        } else {
            TextView summary = text(hour == null ? "—" : temperature + " · " + speed, 11, MUTED, false);
            summary.setGravity(Gravity.CENTER);
            summary.setSingleLine(true);
            summary.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            cell.addView(summary, new LinearLayout.LayoutParams(-1, dp(19)));
            TextView pressure = text(hour == null || !Double.isFinite(hour.pressureHpa) ? "—" : pressure(hour.pressureHpa), 11, MUTED, false);
            pressure.setGravity(Gravity.CENTER);
            pressure.setSingleLine(true);
            cell.addView(pressure, new LinearLayout.LayoutParams(-1, -2));
            if (bite != null) cell.addView(biteFish(bite.score), gap(2));
        }
        if (hour != null) {
            String time = weatherTime(hour.timeMillis, "EEE, MMM d · HH:mm z");
            String details = weatherCondition(hour.weatherCode) + " · " + temperature
                    + "\nWind " + hourWind(hour) + "\nPrecipitation probability "
                    + percent(hour.precipitationProbabilityPercent)
                    + (Double.isFinite(hour.precipitationMm) ? " · " + rainAmount(hour.precipitationMm) : "")
                    + (hour.cloudCoverPercent < 0 ? "" : "\nCloud cover " + hour.cloudCoverPercent + "%")
                    + "\nPressure " + pressure(hour.pressureHpa)
                    + "\nPressure change over 1 hour " + pressureDelta(pressureChange)
                    + biteDetails(bite);
            cell.setContentDescription(time + ", " + details);
            cell.setOnClickListener(v -> message(time, details));
        }
        return cell;
    }

    /** "NW 9 km/h, gusts 20 km/h" with whatever parts the hour has. */
    private String hourWind(ForecastHour hour) {
        String text = (hour.windDirectionDegrees < 0 ? "" : WeatherSnapshot.compass(hour.windDirectionDegrees) + " ")
                + windSpeed(hour.windSpeedKmh);
        return Double.isFinite(hour.windGustKmh) ? text + ", gusts " + windSpeed(hour.windGustKmh) : text;
    }

    /** Bite outlooks aligned with s.forecast.hours; empty without a forecast. */
    private List<BiteOutlook> biteOutlooks() {
        return biteOutlooks(s.species, waterEstimates());
    }

    private List<BiteOutlook> biteOutlooks(String species, WaterTemperature[] estimates) {
        if (s.forecast == null) return Collections.emptyList();
        return BiteOutlook.forForecast(species, s.forecast, waterReading(), estimates);
    }

    /** Sea values for the current hour, or null inland or without marine data. */
    private MarineForecast.Hour seaNow() {
        return s.forecast == null || s.forecast.marine == null ? null : s.forecast.marine.at(System.currentTimeMillis());
    }

    private String seaLevel(double metres) {
        if (!Double.isFinite(metres)) return "—";
        return s.imperial ? String.format(Locale.US, "%+.1f ft", metres * 3.28084) : String.format(Locale.US, "%+.2f m", metres);
    }

    private String waveHeight(double metres) {
        if (!Double.isFinite(metres)) return "—";
        return s.imperial ? String.format(Locale.US, "%.1f ft", metres * 3.28084) : String.format(Locale.US, "%.1f m", metres);
    }

    private String seaLabel() {
        MarineForecast.Hour sea = seaNow();
        if (sea == null) return s.forecast == null ? "Not loaded" : "No sea nearby";
        String temperature = Double.isFinite(sea.seaSurfaceC) ? temperature(sea.seaSurfaceC) : "";
        String waves = Double.isFinite(sea.waveHeightM) ? "waves " + waveHeight(sea.waveHeightM) : "";
        return temperature.isEmpty() || waves.isEmpty() ? temperature + waves : temperature + " · " + waves;
    }

    /** Next high and low water within 24 h, e.g. "High 14:00 +0.30 m · Low 20:00 -0.21 m"; "" when none. */
    private String nextTides() {
        if (s.forecast == null || s.forecast.marine == null) return "";
        long now = System.currentTimeMillis();
        StringBuilder text = new StringBuilder();
        for (MarineForecast.TurningPoint point : s.forecast.marine.turningPoints(now, now + 24 * 3_600_000L)) {
            if (text.length() > 0) text.append(" · ");
            text.append(point.high ? "High " : "Low ").append(weatherTime(point.timeMillis, "HH:mm"))
                    .append(" ").append(seaLevel(point.seaLevelM));
            if (text.length() > 120) break;
        }
        return text.toString();
    }

    private void showSea() {
        MarineForecast marine = s.forecast == null ? null : s.forecast.marine;
        if (marine == null) {
            message("Sea", s.forecast == null ? "Load the forecast first."
                    : "No sea within " + Math.round(OpenMeteoMarine.MAX_DISTANCE_KM) + " km of this location, "
                    + "so there is no sea temperature, wave or tide data here.");
            return;
        }
        MarineForecast.Hour sea = seaNow();
        StringBuilder body = new StringBuilder();
        if (sea != null) {
            body.append("Sea surface ").append(Double.isFinite(sea.seaSurfaceC) ? temperature(sea.seaSurfaceC) : "—")
                    .append(Double.isFinite(sea.waveHeightM) ? "\nWaves " + waveHeight(sea.waveHeightM) : "\nNo wave data here")
                    .append("\nSea level ").append(seaLevel(sea.seaLevelM));
        }
        String tides = nextTides();
        body.append("\n\n").append(tides.isEmpty() ? "No clear high or low water in the next 24 h." : tides.replace(" · ", "\n"));
        body.append(String.format(Locale.US, "\n\nOpen-Meteo Marine model cell %.1f km away.", marine.distanceKm))
                .append(" Sea level includes tides and surge, relative to mean sea level. It is modelled at a coarse grid: "
                        + "do not use it for navigation, and check the official tide table for your harbour.")
                .append("\n\nFor sea fish the bite outlook uses this sea surface temperature when you have not entered a reading. "
                        + "Where there is a clear tide, it can add a point for flounder and sea trout.");
        message("Sea", body.toString());
    }

    private WaterTemperature[] waterEstimates() {
        return s.forecast == null ? new WaterTemperature[0] : WaterTemperature.estimates(s.forecast.hours);
    }

    private static final String WATER_C = "water_c", WATER_AT = "water_at", WATER_LAT = "water_lat", WATER_LON = "water_lon";

    /** The angler's reading when it is recent and near the forecast location, otherwise null. */
    private WaterTemperature waterReading() {
        return s.forecast == null ? null
                : waterReading(a, s.forecast.latitude, s.forecast.longitude, System.currentTimeMillis());
    }

    /** The angler's reading if it was entered before {@code atMillis}, recently and near this place, otherwise null. */
    public static WaterTemperature waterReading(android.content.Context context, double latitude, double longitude, long atMillis) {
        android.content.SharedPreferences prefs = context.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE);
        if (!prefs.contains(WATER_C)) return null;
        boolean applies = WaterTemperature.readingApplies(prefs.getLong(WATER_AT, 0),
                Double.longBitsToDouble(prefs.getLong(WATER_LAT, 0)), Double.longBitsToDouble(prefs.getLong(WATER_LON, 0)),
                atMillis, latitude, longitude);
        return applies ? WaterTemperature.measured(prefs.getFloat(WATER_C, 0)) : null;
    }

    private String waterTemperatureLabel() {
        WaterTemperature reading = waterReading();
        if (reading != null) return temperature(reading.celsius) + " measured";
        MarineForecast.Hour sea = seaNow();
        if (sea != null && Double.isFinite(sea.seaSurfaceC) && FishingAdvisor.seaFish(s.species))
            return temperature(sea.seaSurfaceC) + " sea surface";
        WaterTemperature estimate = s.forecast == null ? null
                : WaterTemperature.estimate(s.forecast.hours, System.currentTimeMillis());
        return estimate == null ? "Not measured" : "≈" + temperature(estimate.celsius) + " estimated";
    }

    private void editWaterTemperature() {
        if (s.forecast == null) {
            message("Water temperature", "Load the forecast first so the reading can be tied to this place.");
            return;
        }
        android.content.SharedPreferences prefs = a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE);
        EditText input = new EditText(a);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setHint(s.imperial ? "°F" : "°C");
        WaterTemperature reading = waterReading();
        if (reading != null) {
            double shown = s.imperial ? reading.celsius * 9 / 5 + 32 : reading.celsius;
            input.setText(String.format(Locale.US, "%.1f", shown));
        }
        LinearLayout box = col();
        box.setPadding(dp(20), dp(4), dp(20), 0);
        box.addView(input);
        AlertDialog.Builder builder = new AlertDialog.Builder(a).setTitle("Water temperature")
                .setMessage("Enter a reading from a thermometer or sonar in " + (s.imperial ? "°F" : "°C")
                        + ". It is used for 3 days within 25 km of here.\n\nWithout a reading, the app estimates it from "
                        + "the 7-day mean air temperature. Water lags the air, so that is only rough.")
                .setView(box)
                .setPositiveButton("SAVE", (dialog, which) -> {
                    try {
                        double value = Double.parseDouble(input.getText().toString().trim().replace(',', '.'));
                        double celsius = s.imperial ? (value - 32) * 5 / 9 : value;
                        if (celsius < -2 || celsius > 40) throw new NumberFormatException();
                        prefs.edit().putFloat(WATER_C, (float) celsius).putLong(WATER_AT, System.currentTimeMillis())
                                .putLong(WATER_LAT, Double.doubleToRawLongBits(s.forecast.latitude))
                                .putLong(WATER_LON, Double.doubleToRawLongBits(s.forecast.longitude)).apply();
                        host.go(route);
                    } catch (NumberFormatException invalid) {
                        message("Check the reading", "Enter a water temperature between "
                                + (s.imperial ? "28 and 104 °F." : "-2 and 40 °C."));
                    }
                })
                .setNegativeButton("Cancel", null);
        if (prefs.contains(WATER_C)) {
            builder.setNeutralButton("CLEAR", (dialog, which) -> {
                prefs.edit().remove(WATER_C).remove(WATER_AT).remove(WATER_LAT).remove(WATER_LON).apply();
                host.go(route);
            });
        }
        builder.show();
    }

    /** Every species' best score in each 3-hour block of the next 24 h; tap a row to pick that fish. */
    private void addAllFishOutlook(LinearLayout body) {
        section(body, "Bite outlook · all fish", "Next 24 h · best fish first");
        if (s.forecast == null || s.forecast.upcomingHours(System.currentTimeMillis()).isEmpty()) {
            body.addView(text("Load the forecast to compare fish.", 12, MUTED, false), gap(10));
            return;
        }
        java.time.ZoneId zone = weatherZone().toZoneId();
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now(zone);
        long start = now.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
                .withHour(now.getHour() / 3 * 3).toInstant().toEpochMilli();
        body.addView(biteTable(start, showAllFishOutlook, false, null), gap(4));
        String toggle = showAllFishOutlook ? "SHOW FEWER" : "SHOW ALL " + FishingAdvisor.SPECIES.length + " FISH";
        body.addView(actionLink(showAllFishOutlook ? R.drawable.ic_arrow_left : R.drawable.ic_list_check, toggle, ACCENT, () -> {
            showAllFishOutlook = !showAllFishOutlook;
            host.go("forecastDetail");
        }), gap(2));
        body.addView(text("Best indicative 0–5 score in each 3-hour block, from time of day and weather. Tap a fish to select it.", 11, MUTED, false), gap(10));
    }

    /**
     * Fish × 3-hour blocks from {@code start}: the selected fish first, then the best over the 24 h. With
     * {@code only}, just those fish and the selected one.
     */
    private View biteTable(long start, boolean all, boolean pictures, Set<String> only) {
        final int blocks = 8, shortList = 8;
        final long blockMillis = 3 * 3_600_000L;
        List<String> species = new ArrayList<>();
        for (String fish : FishingAdvisor.SPECIES) if (only == null || only.contains(fish) || fish.equals(s.species)) species.add(fish);
        Map<String, int[]> scores = new HashMap<>();
        Map<String, Integer> totals = new HashMap<>();
        WaterTemperature[] estimates = waterEstimates();
        for (String fish : species) {
            int[] row = BiteOutlook.blockScores(biteOutlooks(fish, estimates), start, blocks, blockMillis);
            int total = 0;
            for (int value : row) total += Math.max(0, value);
            scores.put(fish, row);
            totals.put(fish, total);
        }
        // Selected fish first, then the best over the whole 24 h; a stable sort keeps the guide's order on ties.
        species.sort((left, right) -> left.equals(s.species) ? -1 : right.equals(s.species) ? 1
                : Integer.compare(totals.get(right), totals.get(left)));

        LinearLayout table = panel(4);
        LinearLayout header = row();
        header.addView(text("", 11, MUTED, false), new LinearLayout.LayoutParams(dp(pictures ? 136 : 104), -2));
        for (int i = 0; i < blocks; i++) {
            TextView time = text(weatherTime(start + i * blockMillis, "HH"), 11, MUTED, false);
            time.setGravity(Gravity.CENTER);
            header.addView(time, weight());
        }
        header.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        table.addView(header, gap(2));
        int shown = all ? species.size() : Math.min(shortList, species.size());
        for (int i = 0; i < shown; i++) table.addView(allFishRow(species.get(i), scores.get(species.get(i)), start, blockMillis, pictures));
        return table;
    }

    private View allFishRow(String fish, int[] row, long start, long blockMillis, boolean pictures) {
        boolean selected = fish.equals(s.species);
        LinearLayout line = row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(pictures ? 38 : 30));
        if (pictures) {
            ImageView picture = new ImageView(a);
            picture.setImageResource(fishThumbnail(fish));
            picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            line.addView(picture, new LinearLayout.LayoutParams(dp(34), dp(24)));
        }
        TextView name = text(fish, 12, selected ? ACCENT : INK, selected);
        if (pictures) {
            name.setMaxLines(2);
            name.setPadding(dp(4), 0, dp(2), 0);
        } else {
            name.setSingleLine(true);
        }
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        line.addView(name, new LinearLayout.LayoutParams(dp(pictures ? 102 : 104), -2));
        StringBuilder description = new StringBuilder(fish).append(selected ? ", selected" : "").append(". Bite outlook");
        for (int i = 0; i < row.length; i++) {
            TextView cell = text(row[i] < 0 ? "—" : String.valueOf(row[i]), 12, row[i] < 0 ? MUTED : biteColor(row[i]), row[i] >= 4);
            cell.setGravity(Gravity.CENTER);
            if (row[i] >= 0) cell.setBackground(shape(Color.argb(28 + row[i] * 22, 171, 211, 35), Color.TRANSPARENT, 4));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(24), 1);
            params.setMargins(dp(1), dp(1), dp(1), dp(1));
            line.addView(cell, params);
            description.append(", ").append(weatherTime(start + i * blockMillis, "HH:mm")).append(" ")
                    .append(row[i] < 0 ? "no data" : row[i] + " of 5");
        }
        line.setContentDescription(description.toString());
        if (!selected) line.setOnClickListener(v -> host.species(fish));
        return line;
    }

    private int biteColor(int score) {
        return score >= 4 ? LIME : score >= 2 ? INK : MUTED;
    }

    private View biteFish(int score) {
        LinearLayout fish = row();
        fish.setGravity(Gravity.CENTER);
        for (int i = 0; i < BiteOutlook.MAX; i++) {
            fish.addView(icon(R.drawable.ic_fish, i < score ? biteColor(score) : LINE, 14));
        }
        fish.setContentDescription("Bite outlook " + score + " of " + BiteOutlook.MAX);
        return fish;
    }

    private String biteDetails(BiteOutlook bite) {
        if (bite == null) return "";
        StringBuilder text = new StringBuilder("\n\n").append(s.species).append(" bite outlook ")
                .append(bite.score).append("/").append(BiteOutlook.MAX).append(" (indicative)");
        for (String reason : bite.reasons) text.append("\n• ").append(reason);
        return text.toString();
    }

    private View bestWindowLine() {
        String label;
        List<BiteOutlook> window = null;
        if (s.forecast == null) {
            label = "Load the forecast to see the bite outlook.";
        } else {
            long now = System.currentTimeMillis();
            List<ForecastHour> upcoming = s.forecast.upcomingHours(now);
            List<BiteOutlook> all = biteOutlooks(), next = new ArrayList<>();
            for (ForecastHour hour : upcoming) next.add(all.get(s.forecast.hours.indexOf(hour)));
            window = BiteOutlook.bestWindow(next);
            if (next.isEmpty()) label = "No upcoming hours for a bite outlook.";
            else if (window == null) label = "No standout bite window in the next 24 h.";
            else if (window.size() == next.size()) {
                label = "Same bite outlook for the next " + next.size() + " h · " + window.get(0).score + "/" + BiteOutlook.MAX;
                window = null; // no hour stands out, so no highlight
            }
            else {
                BiteOutlook start = window.get(0), end = window.get(window.size() - 1);
                String today = weatherTime(now, "yyyy-MM-dd");
                String day = weatherTime(start.timeMillis, "yyyy-MM-dd").equals(today) ? "today"
                        : weatherTime(start.timeMillis, "EEE");
                label = "Best window " + day + " " + weatherTime(start.timeMillis, "HH:mm") + "–"
                        + weatherTime(end.timeMillis + 3_600_000L, "HH:mm") + " · " + start.score + "/" + BiteOutlook.MAX;
            }
        }
        LinearLayout line = row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(34));
        line.addView(icon(R.drawable.ic_fish, window == null ? MUTED : LIME, 18));
        TextView copy = text(label, 12, window == null ? MUTED : INK, false);
        copy.setPadding(dp(6), 0, dp(6), 0);
        line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        line.addView(icon(R.drawable.ic_help, MUTED, 16));
        line.setContentDescription(label + ". Bite outlook help");
        line.setOnClickListener(v -> message("Bite outlook",
                "An indicative 0–5 score for " + s.species + " in each forecast hour. It is a planning hint, not a promise of fish."
                        + "\n\nTime of day follows the species guide (see DATA SOURCE). Pressure, wind and rain adjustments are common angler rules of thumb, not measured effects."
                        + "\n\nCold water lowers carp (FAO: feeding practically stops below about 8 °C and slows below about 15 °C) and, by 1 point below 8 °C, tench, wels catfish and crucian carp, which feed little in winter. Those three have no published threshold here, so carp's is borrowed. Bream stayed active in water below 4 °C in a UK river study, so it is not lowered."
                        + warmWaterHelp()
                        + seaSeasonHelp()
                        + waterMovementHelp()
                        + "\n\nWater temperature is your reading from Detailed forecast › Water temperature, or an estimate from the 7-day mean air temperature."
                        + "\n\nGusts of " + windSpeed(50) + " or more (near gale) take a point for safety on open water."
                        + "\n\nThunderstorms always score 0. Tap an hour to see why it scored as it did."));
        return line;
    }

    /** How warm water enters the score of the selected fish; "" for fish without a limit. */
    private String warmWaterHelp() {
        if (!BiteOutlook.usesWarmWater(s.species)) return "";
        if ("Atlantic cod".equals(s.species)) return "\n\nWater at " + temperature(15)
                + " or more takes 1 point: tagged cod on the Norwegian Skagerrak coast then stayed out of the shallows (Freitas et al. 2015).";
        if ("Pike".equals(s.species)) return "\n\nWater at " + temperature(21)
                + " or more takes 1 point. The Pike Anglers' Club gives it as the most at which to fish for pike, because they recover poorly after release. It says little about whether they bite.";
        if ("European grayling".equals(s.species)) return "\n\nWarm water takes 1 point from " + temperature(18) + " and 2 from " + temperature(22)
                + ". The Swiss canton of Aargau puts the critical range for grayling at " + temperature(18) + " to " + temperature(24) + ", where fish stop feeding. A Swedish fishery closed its grayling waters at about " + temperature(22) + "."
                + " An estimated temperature takes 1 point at most.";
        if ("Burbot".equals(s.species)) return "\n\nWarm water takes 1 point from " + temperature(18) + " and 2 from " + temperature(23)
                + ". Studies put the water adult burbot prefer between " + temperature(12) + " and " + temperature(18) + ". At " + temperature(23) + " they ate about half as much as at " + temperature(11) + " in a Finnish experiment (Pääkkönen 2000). "
                + "Young burbot in the Tisza still fed above " + temperature(20) + ", and deep water stays cooler than the surface. An estimated temperature takes 1 point at most.";
        return "\n\nWarm water takes 1 point from " + temperature(18) + " and 2 from " + temperature(20)
                + ", when Inland Fisheries Ireland and Northern Ireland's DAERA ask anglers to stop fishing for salmon and trout. "
                + "An estimated temperature takes 1 point at most: measure the water on warm days.";
    }

    /** What is known about the months or temperatures at which the selected sea fish is inshore; "" when nothing is added. */
    private String seaSeasonHelp() {
        switch (s.species) {
            case "Atlantic mackerel": return "\n\nWater below " + temperature(8) + " takes 1 point, and below " + temperature(6)
                    + " the score is 1 at most: a US study found few mackerel in water that cold (Sette 1950). European trawlers have met them in colder water offshore, so the limit here is lower than in that study.";
            case "Garfish": return "\n\nIn Denmark and the Baltic the score is 1 at most from December to March: garfish arrive from mid-April and leave in August–November (netnatur.dk). "
                    + "Elsewhere no season is applied, because no dates for other coasts were checked.";
            case "European seabass": return "\n\nThe score has no season. Many adults move offshore when the water falls to about " + temperature(9)
                    + " in autumn (Pawson et al. 2007), but tagged bass also wintered in harbours.";
            case "Atlantic herring": return "\n\nThe score has no season, so check local reports: herring come inshore to spawn. In the western Baltic this starts when the water reaches about " + temperature(4) + ".";
            case "European plaice": case "Turbot": case "Pollack": return "\n\nThe score has no season. These fish tend to move deeper in winter, but no source gave a temperature for it. Check local reports.";
            default: return "";
        }
    }

    /** How the tide or river enters the score of the selected fish; "" for fish it does not affect. */
    private String waterMovementHelp() {
        String rule;
        if (WaterMovement.usesTide(s.species)) {
            rule = ("Sea trout".equals(s.species) ? "Hours with the tide coming in" : "Hours within 2 h of high water")
                    + " get 1 extra point, because the species guide ties this fish to the tide. Tides smaller than "
                    + (s.imperial ? "1 ft" : "0.3 m") + " are ignored. The tide is modelled: check the local tide table.";
            if (s.forecast != null && !WaterMovement.hasTide(s.forecast.marine))
                rule += " There is no clear tide in the data for this place, so the score leaves it out.";
        } else if (WaterMovement.usesRiver(s.species)) {
            rule = "Days when the river has risen by 20% or more in 3 days, and is not falling again, get 1 extra point, because the species guide ties "
                    + "salmon runs to rising water. The flow is modelled for the largest river nearby, which may not be yours.";
            if (s.forecast != null && s.forecast.river == null)
                rule += " There is no river data for this place, so the score leaves it out.";
        } else {
            return "";
        }
        return "\n\n" + rule + " The size limit is our own choice.";
    }

    private void hourValue(LinearLayout cell, int iconId, String value) {
        LinearLayout metric = row();
        metric.setGravity(Gravity.CENTER);
        metric.addView(icon(iconId, MUTED, 15));
        metric.addView(text(" " + value, 11, MUTED, false));
        cell.addView(metric, gap(3));
    }

    private View scrollColumns(LinearLayout columns, int visibleCount) {
        if (columns.getChildCount() <= visibleCount) return columns;
        HorizontalScrollView scroll = new HorizontalScrollView(a);
        scroll.setFillViewport(true);
        scroll.addView(columns);
        scroll.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            if (width == oldRight - oldLeft) return;
            for (int i = 0; i < columns.getChildCount(); i++) {
                columns.getChildAt(i).setLayoutParams(new LinearLayout.LayoutParams(
                        (width + visibleCount - 1) / visibleCount, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        });
        return scroll;
    }

    /** The wind factor; a tap changes the wind unit. */
    private View windFactor(WeatherSnapshot observation, String missing) {
        String value = observation == null ? missing : wind(observation);
        View factor = factor(R.drawable.ic_wind, "Wind", value);
        factor.setContentDescription("Wind, " + value + ". Change wind unit");
        factor.setOnClickListener(v -> chooseWindUnit());
        return factor;
    }

    private String wind(WeatherSnapshot observation) {
        String speed = windSpeed(observation.windSpeedKmh);
        return observation.windDirectionDegrees < 0 || !Double.isFinite(observation.windSpeedKmh)
                ? speed : observation.windDirection() + " " + speed;
    }

    private View tripSetup() {
        LinearLayout root = base(true, false), body = scrollBody(root, 12);
        body.addView(infoCard(R.drawable.ic_map_pin, "Selected spot", coords(), () -> host.go("map")), gap(7));
        body.addView(infoCard(R.drawable.ic_calendar, "Planned time", date(System.currentTimeMillis(), "EEE, MMM d, yyyy") + " · Start when ready", () -> soon("Scheduled trips")), gap(7));
        body.addView(infoCard(R.drawable.ic_route, "Route", "Choose on the map", () -> host.go("map")), gap(7));
        body.addView(infoCard(R.drawable.ic_cloud_sun, "Conditions guide", s.species, () -> host.go("forecastDetail")), gap(7));
        body.addView(infoCard(R.drawable.ic_list_check, "Gear checklist", "Review before leaving", () -> checklist()), gap(7));
        LinearLayout status = panel(5); status.addView(infoRow(R.drawable.ic_bluetooth, "Flic 2", s.connected ? "Connected" : "Not connected", () -> host.go("device")));
        status.addView(infoRow(R.drawable.ic_map_pin, "GPS & location", gps(), () -> host.command("permissions")));
        status.addView(infoRow(R.drawable.ic_cloud, a.getString(R.string.cloud_points_title), pointSyncStatus(), this::openPointSync));
        body.addView(status, gap(8));
        body.addView(infoRow(R.drawable.ic_route, "Track recording", "Enabled during trip", null), gap(10));
        body.addView(button("START TRIP", R.drawable.ic_navigation, true, () -> host.command("startTrip")), gap(8));
        body.addView(button("CHANGE ROUTE", R.drawable.ic_route, false, () -> host.go("map")), gap(0)); return root;
    }

    private View buildMapScreen(boolean tools, boolean active) {
        LinearLayout root=base(false,!active);
        if(active){LinearLayout stats=panel(7);LinearLayout line=row();line.addView(metric(R.drawable.ic_clock,"Trip",duration()),weight());line.addView(metric(R.drawable.ic_route,"Distance",String.format(Locale.US,"%.1f km",s.distanceKm)),weight());line.addView(metric(R.drawable.ic_bluetooth,"Flic 2",s.connected?"Connected":"Offline"),weight());stats.addView(line);stats.addView(infoRow(R.drawable.ic_map_pin,gps(),"Local capture",null));root.addView(stats,gap(4));}
        FrameLayout field=new FrameLayout(a);MapTilerMapView map=host.map();map.setOverlayVisibility(showPoints,showTrack);field.addView(map,new FrameLayout.LayoutParams(-1,-1));
        root.addView(field,new LinearLayout.LayoutParams(-1,0,1));
        if(!active&&!tools){LinearLayout legend=panel(6);String[] types={"Catch","Waypoint","Tackle change","Camp","Hazard"};for(String type:types){LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);line.addView(icon(pointIcon(type),pointColor(type),17));TextView t=text(type.equals("Tackle change")?"Tackle":type,12,INK,false);t.setPadding(dp(5),0,0,0);line.addView(t);legend.addView(line,new LinearLayout.LayoutParams(-1,dp(23)));}FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(106),-2,Gravity.TOP|Gravity.START);p.setMargins(dp(8),dp(10),0,0);field.addView(legend,p);}
        LinearLayout controls=col();
        View locate=iconButton(R.drawable.ic_current_location,"My location",()->host.command("recenter"));locate.setBackground(shape(BG,LINE,24));controls.addView(locate,gap(8));
        View north=iconButton(R.drawable.ic_compass,"North up",map::northUp);north.setBackground(shape(BG,LINE,24));controls.addView(north,gap(8));
        LinearLayout zoom=col();zoom.setBackground(shape(BG,LINE,24));zoom.addView(iconButton(R.drawable.ic_plus,"Zoom in",()->map.zoomBy(1)));zoom.addView(iconButton(R.drawable.ic_minus,"Zoom out",()->map.zoomBy(-1)));controls.addView(zoom,gap(8));
        View layers=iconButton(R.drawable.ic_layers,"Map layers",()->host.go("map"));layers.setBackground(shape(BG,LINE,24));controls.addView(layers);
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(dp(40),-2,Gravity.TOP|Gravity.END);cp.setMargins(0,dp(10),dp(8),0);field.addView(controls,cp);
        if(active){LinearLayout actions=col();actions.setPadding(dp(8),dp(6),dp(8),dp(6));actions.addView(fieldButton("WAYPOINT","1 PRESS",R.drawable.ic_map_pin,AMBER,()->host.command("save:Waypoint")),gap(5));actions.addView(fieldButton("CATCH","2 PRESSES",R.drawable.ic_fish,LIME,()->host.command("save:Catch")),gap(5));actions.addView(fieldButton(s.paused?"RESUME TRACK":"PAUSE TRACK","HOLD",R.drawable.ic_route,PURPLE,()->host.command("toggleTrack")),gap(5));TextView background=text(s.paused?"● Track recording paused":"● Route recording continues with the screen locked",11,s.paused?AMBER:LIME,false);background.setGravity(Gravity.CENTER);actions.addView(background,gap(5));LinearLayout bottom=row();bottom.addView(tool(R.drawable.ic_player_pause,s.paused?"Resume":"Pause",()->host.command("toggleTrack")),weight());bottom.addView(tool(R.drawable.ic_player_stop,"Finish",()->host.command("finishTrip")),weight());actions.addView(bottom);root.addView(actions);
        }else{LinearLayout destination=panel(8);LinearLayout detail=row();detail.addView(icon(R.drawable.ic_navigation,ACCENT,32));LinearLayout label=col();label.setPadding(dp(8),0,0,0);label.addView(text(s.selected!=null?"Selected point":s.location!=null?"Your position":"Recent saved area · "+gps(),13,MUTED,false));label.addView(text(coords(),17,INK,false));detail.addView(label);destination.addView(detail,gap(8));destination.addView(button(s.active?"ACTIVE TRIP":"START TRIP",R.drawable.ic_navigation,true,()->host.go(s.active?"tripActive":"tripSetup")),gap(6));destination.addView(button("SAVE POINT",R.drawable.ic_map_pin,false,()->host.command("save:Waypoint")));root.addView(destination,gap(0));}
        return root;
    }
    private View fieldButton(String title,String sub,int id,int color,Runnable action){LinearLayout b=row();b.setGravity(Gravity.CENTER_VERTICAL);b.setPadding(dp(12),dp(6),dp(12),dp(6));b.setBackground(shape(Color.argb(30,Color.red(color),Color.green(color),Color.blue(color)),color,5));b.addView(icon(id,color,38));LinearLayout copy=col();copy.setGravity(Gravity.CENTER);copy.addView(text(title,23,color,false));copy.addView(text(sub,13,color,false));b.addView(copy,new LinearLayout.LayoutParams(0,dp(48),1));b.setOnClickListener(v->action.run());return b;}
    private View tool(int id,String title,Runnable action){LinearLayout b=panel(5);b.setGravity(Gravity.CENTER);b.addView(icon(id,INK,24));TextView t=text(title,12,MUTED,false);t.setGravity(Gravity.CENTER);b.addView(t);b.setMinimumHeight(dp(50));b.setContentDescription(title);b.setOnClickListener(v->action.run());return b;}
    private View buildJournal() {
        LinearLayout root = base(false, false), body = scrollBody(root, 8);
        // The host keeps the scroll position of this tag when the same page is drawn again.
        ((View) body.getParent()).setTag("weatherScroll");
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        JournalIndex index = new JournalIndex(s.points, s.days, zone, System.currentTimeMillis());
        LocalDate today = LocalDate.now(zone);
        if (journalMonth == null) journalMonth = YearMonth.from(today);

        FishingDay running = null;
        for (FishingDay day : s.days) {
            if (day.isActive() && (running == null || day.startedAt > running.startedAt)) running = day;
        }
        LinearLayout heading = row();
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setMinimumHeight(dp(44));
        heading.addView(text("Fishing journal", 19, INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (running == null) {
            View start = actionLink(R.drawable.ic_plus, "START DAY", ACCENT, () -> host.command("startDay"));
            start.setContentDescription("Start fishing day");
            start.setMinimumHeight(dp(44));
            start.setPadding(dp(8), 0, dp(8), 0);
            heading.addView(start);
        }
        body.addView(heading, gap(4));
        if (running != null) {
            final FishingDay open = running;
            LinearLayout active = panel(4);
            active.setBackground(shape(PANEL, LIME, 4));
            active.addView(infoRow(R.drawable.ic_route, "Fishing day active",
                    "Since " + date(open.startedAt, dateOf(open.startedAt).equals(today) ? "HH:mm" : "MMM d · HH:mm"),
                    () -> host.trip(open)));
            body.addView(active, gap(6));
        }

        LinearLayout tabs = row();
        tabs.addView(journalChip("Calendar", !journalFeed, () -> journalFeed = false), weight());
        tabs.addView(journalChip("Feed", journalFeed, () -> { journalFeed = true; journalFeedDays = JOURNAL_PAGE; }), weight());
        body.addView(tabs, gap(5));

        List<JournalIndex.Day> shown = journalFeed ? index.days() : index.days(journalMonth);
        if (!journalFeed) body.addView(journalCalendar(index, today), gap(6));
        JournalIndex.Totals totals = index.totals(shown);
        LinearLayout metrics = panel(3), line = row();
        line.addView(summaryMetric(R.drawable.ic_route, "Trips", String.valueOf(totals.trips)), weight());
        line.addView(summaryMetric(R.drawable.ic_clock, "Fishing", journalDuration(totals.fishingMs)), weight());
        line.addView(summaryMetric(R.drawable.ic_fish, "Catches", String.valueOf(totals.catches)), weight());
        line.addView(summaryMetric(R.drawable.ic_bookmark, "Saved", String.valueOf(totals.moments)), weight());
        metrics.addView(line);
        body.addView(metrics, gap(6));

        LinearLayout filters = row();
        for (String filter : new String[]{"All", "Catches", "Trips", "Notes"}) {
            filters.addView(journalChip(filter, journalFilter.equals(filter), () -> journalFilter = filter), weight());
        }
        body.addView(filters, gap(2));

        if (journalFeed) addJournalFeed(body, shown, today);
        else if (journalDate != null) addJournalDate(body, index, today);
        else addJournalMonth(body, index, shown, today);
        return root;
    }

    private void addJournalFeed(LinearLayout body, List<JournalIndex.Day> days, LocalDate today) {
        int added = 0;
        for (JournalIndex.Day day : days) {
            if (added == journalFeedDays) {
                body.addView(button("SHOW OLDER DAYS", R.drawable.ic_calendar, false, () -> {
                    journalFeedDays += JOURNAL_PAGE;
                    host.go("log");
                }), gap(6));
                return;
            }
            if (addJournalDay(body, day, day.trips, false, today)) added++;
        }
        if (added == 0) addJournalEmpty(body, "Nothing here yet", null);
    }

    private void addJournalMonth(LinearLayout body, JournalIndex index, List<JournalIndex.Day> days, LocalDate today) {
        // A trip that began in an earlier month is listed once, on its first date in this one.
        Map<JournalIndex.Trip, LocalDate> carried = new HashMap<>();
        for (JournalIndex.Day day : days) {
            for (JournalIndex.Trip trip : day.continued) {
                if (!YearMonth.from(dateOf(trip.day.startedAt)).equals(journalMonth)) carried.put(trip, day.date);
            }
        }
        int added = 0;
        for (JournalIndex.Day day : days) {
            List<JournalIndex.Trip> trips = new ArrayList<>(day.trips);
            for (JournalIndex.Trip trip : day.continued) if (day.date.equals(carried.get(trip))) trips.add(trip);
            if (addJournalDay(body, day, trips, false, today)) added++;
        }
        if (added == 0) addJournalEmpty(body, "Nothing in " + monthTitle(journalMonth), index.nearestMonth(journalMonth));
    }

    private void addJournalDate(LinearLayout body, JournalIndex index, LocalDate today) {
        JournalIndex.Day day = index.day(journalDate);
        boolean added = false;
        if (day != null) {
            List<JournalIndex.Trip> trips = new ArrayList<>(day.trips);
            trips.addAll(day.continued);
            added = addJournalDay(body, day, trips, true, today);
        }
        if (!added) addJournalEmpty(body, "Nothing on " + dayTitle(journalDate, today), null);
        body.addView(button("SHOW WHOLE MONTH", R.drawable.ic_calendar, false, () -> {
            journalDate = null;
            host.go("log");
        }), gap(6));
    }

    private void addJournalEmpty(LinearLayout body, String title, YearMonth nearest) {
        boolean filtered = !journalFilter.equals("All");
        body.addView(infoCard(R.drawable.ic_notebook, title,
                filtered ? "Filter: " + journalFilter : s.points.isEmpty() && s.days.isEmpty()
                        ? "Save a catch or start a fishing day" : "", null), gap(6));
        if (nearest != null) body.addView(button("GO TO " + monthTitle(nearest).toUpperCase(Locale.US),
                R.drawable.ic_calendar, false, () -> { journalMonth = nearest; host.go("log"); }), gap(6));
    }

    /** One date of the journal: its trips with what was saved on them, then the rest. False when the filter hides all. */
    private boolean addJournalDay(LinearLayout body, JournalIndex.Day day, List<JournalIndex.Trip> trips,
            boolean dateOnly, LocalDate today) {
        boolean showTrips = journalFilter.equals("All") || journalFilter.equals("Trips");
        List<View> cards = new ArrayList<>();
        for (JournalIndex.Trip trip : trips) {
            List<SavedPoint> points = new ArrayList<>();
            for (SavedPoint point : trip.points) {
                if (journalMatches(point) && (!dateOnly || dateOf(point.timestamp).equals(day.date))) points.add(point);
            }
            if (showTrips || !points.isEmpty()) cards.add(journalTrip(trip, points, day.date));
        }
        for (SavedPoint point : day.loose) if (journalMatches(point)) {
            LinearLayout card = panel(4);
            card.addView(journalItem(point, day.date));
            cards.add(card);
        }
        if (cards.isEmpty()) return false;
        section(body, dayTitle(day.date, today), weatherWords(day.weather));
        for (View card : cards) body.addView(card, gap(5));
        return true;
    }

    private boolean journalMatches(SavedPoint point) {
        switch (journalFilter) {
            case "Catches": return "Catch".equals(point.type);
            case "Trips": return false;
            case "Notes": return !journalNote(point).isEmpty();
            default: return true;
        }
    }

    private String journalNote(SavedPoint point) {
        if (point.note != null && !point.note.trim().isEmpty()) return point.note.trim();
        return point.catchDetails == null || point.catchDetails.notes == null ? "" : point.catchDetails.notes.trim();
    }

    private View journalTrip(JournalIndex.Trip trip, List<SavedPoint> points, LocalDate listed) {
        FishingDay day = trip.day;
        LinearLayout card = panel(4), head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), dp(5), dp(2), dp(5));
        head.setMinimumHeight(dp(48));
        head.addView(icon(R.drawable.ic_route, day.isActive() ? LIME : SKY, 26));
        LinearLayout copy = col();
        copy.setPadding(dp(10), 0, dp(6), 0);
        copy.addView(text(day.isActive() ? "Fishing day · active" : "Fishing day", 16, INK, true));
        long end = day.effectiveEnd(System.currentTimeMillis());
        boolean oneDate = dateOf(day.startedAt).equals(dateOf(end));
        String pattern = oneDate ? "HH:mm" : "MMM d, HH:mm";
        String range = date(day.startedAt, pattern) + " – " + (day.isActive() ? "now" : date(end, pattern));
        copy.addView(text(range + " · " + journalDuration(end - day.startedAt), 12, MUTED, false));
        double km = FieldNavigation.distanceMeters(day.route) / 1000d;
        String facts = trip.points.isEmpty() ? "Nothing saved"
                : trip.catches() + (trip.catches() == 1 ? " catch" : " catches") + " · " + trip.points.size() + " saved";
        if (km >= 0.05) facts += String.format(Locale.US, " · %.1f %s", s.imperial ? km * .621371 : km, s.imperial ? "mi" : "km");
        copy.addView(text(facts, 12, MUTED, false));
        String conditions = tripWeather(day);
        if (!conditions.isEmpty()) copy.addView(text(conditions, 12, MUTED, false));
        head.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(icon(R.drawable.ic_chevron_right, INK, 18));
        head.setContentDescription("Fishing day, " + range + ", " + facts
                + (conditions.isEmpty() ? "" : ", " + conditions.replace("→", "to")) + ", open trip summary");
        head.setOnClickListener(v -> host.trip(day));
        card.addView(head);
        boolean all = points.size() <= TRIP_PREVIEW + 1 || expandedTrips.contains(day.id);
        for (int i = 0; i < (all ? points.size() : TRIP_PREVIEW); i++) {
            card.addView(divider());
            card.addView(journalItem(points.get(i), listed));
        }
        if (!all) {
            card.addView(divider());
            View more = actionLink(R.drawable.ic_chevron_down, "SHOW ALL " + points.size(), ACCENT, () -> {
                expandedTrips.add(day.id);
                host.go("log");
            });
            more.setMinimumHeight(dp(44));
            card.addView(more);
        }
        return card;
    }

    /** Saved weather of the start and end of a trip, once when both read the same. */
    private String tripWeather(FishingDay day) {
        String start = weatherWords(day.startWeather), end = day.isActive() ? "" : weatherWords(day.endWeather);
        return start.isEmpty() || start.equals(end) ? end.isEmpty() ? start : end
                : end.isEmpty() ? start : start + " → " + end;
    }

    private String weatherWords(WeatherSnapshot weather) {
        return weather == null ? "" : temperature(weather.temperatureC) + ", " + weather.condition();
    }

    private View journalCalendar(JournalIndex index, LocalDate today) {
        LinearLayout calendar = col(), title = row();
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.addView(iconButton(R.drawable.ic_arrow_left, "Previous month", () -> showJournalMonth(journalMonth.minusMonths(1))));
        TextView caption = text(monthTitle(journalMonth), 15, INK, true);
        caption.setGravity(Gravity.CENTER);
        title.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        if (!journalMonth.equals(YearMonth.from(today))) {
            View back = actionLink(R.drawable.ic_calendar, "TODAY", ACCENT, () -> showJournalMonth(YearMonth.from(today)));
            back.setContentDescription("Go to the current month");
            back.setMinimumHeight(dp(44));
            title.addView(back);
        }
        title.addView(iconButton(R.drawable.ic_arrow_right, "Next month", () -> showJournalMonth(journalMonth.plusMonths(1))));
        calendar.addView(title, new LinearLayout.LayoutParams(-1, dp(44)));

        LinearLayout week = row();
        for (String name : new String[]{"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}) {
            TextView label = text(name, 11, MUTED, false);
            label.setGravity(Gravity.CENTER);
            week.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        }
        calendar.addView(week, gap(3));

        int offset = journalMonth.atDay(1).getDayOfWeek().getValue() - 1;
        LocalDate date = journalMonth.atDay(1).minusDays(offset);
        int rows = (offset + journalMonth.lengthOfMonth() + 6) / 7;
        // The number and the temperature grow with the system font size.
        int cellHeight = dp(14 + 34 * journalTextScale());
        for (int r = 0; r < rows; r++) {
            LinearLayout days = row();
            for (int n = 0; n < 7; n++, date = date.plusDays(1)) {
                days.addView(journalCell(date, index.day(date), today), new LinearLayout.LayoutParams(0, cellHeight, 1));
            }
            calendar.addView(days);
        }
        LinearLayout legend = row();
        legend.setGravity(Gravity.CENTER);
        legend.setPadding(0, dp(4), 0, 0);
        legend.addView(journalLegend("Trip", SKY));
        legend.addView(journalLegend("Catch", LIME));
        legend.addView(journalLegend("Other", AMBER));
        calendar.addView(legend);
        return calendar;
    }

    private View journalCell(LocalDate date, JournalIndex.Day day, LocalDate today) {
        boolean inMonth = YearMonth.from(date).equals(journalMonth), selected = date.equals(journalDate);
        LinearLayout cell = col();
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(0, dp(3), 0, 0);
        if (selected) cell.setBackground(shape(Palette.SELECTED, ACCENT, 4));
        else if (date.equals(today)) cell.setBackground(shape(Color.TRANSPARENT, MUTED, 4));
        TextView number = text(String.valueOf(date.getDayOfMonth()), 13, inMonth ? INK : MUTED, selected || date.equals(today));
        number.setGravity(Gravity.CENTER);
        cell.addView(number);
        LinearLayout weather = row(), marks = row();
        weather.setGravity(Gravity.CENTER);
        marks.setGravity(Gravity.CENTER);
        StringBuilder spoken = new StringBuilder(DAY_SPOKEN.format(date));
        if (date.equals(today)) spoken.append(", today");
        if (day != null) {
            if (day.weather != null) {
                weather.addView(conditionIcon(day.weather.weatherCode, selected ? INK : MUTED, 12));
                TextView degrees = text(temperature(day.weather.temperatureC).replaceAll("[CF]$", ""), 8, selected ? INK : MUTED, false);
                degrees.setPadding(dp(1), 0, 0, 0);
                weather.addView(degrees);
                spoken.append(", ").append(temperature(day.weather.temperatureC)).append(' ').append(day.weather.condition());
            }
            int catches = day.catches(), other = day.points.size() - catches;
            if (day.hasTrip()) { marks.addView(journalDot(SKY)); spoken.append(", fishing day"); }
            if (catches > 0) { marks.addView(journalDot(LIME)); spoken.append(", catches: ").append(catches); }
            if (other > 0) { marks.addView(journalDot(AMBER)); spoken.append(", other saved: ").append(other); }
        }
        cell.addView(weather, new LinearLayout.LayoutParams(-1, dp(14 * journalTextScale())));
        cell.addView(marks, new LinearLayout.LayoutParams(-1, dp(9)));
        cell.setAlpha(inMonth ? 1f : .55f);
        cell.setSelected(selected);
        cell.setContentDescription(spoken);
        cell.setOnClickListener(v -> {
            journalDate = selected ? null : date;
            journalMonth = YearMonth.from(date);
            host.go("log");
        });
        return cell;
    }

    private float journalTextScale() { return Math.max(1f, a.getResources().getConfiguration().fontScale); }

    private void showJournalMonth(YearMonth month) {
        journalMonth = month;
        journalDate = null;
        host.go("log");
    }

    private View journalDot(int color) {
        View dot = new View(a);
        dot.setBackground(shape(color, BG, 4));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(7), dp(7));
        params.setMargins(dp(1), 0, dp(1), 0);
        dot.setLayoutParams(params);
        return dot;
    }

    private View journalLegend(String label, int color) {
        LinearLayout entry = row();
        entry.setGravity(Gravity.CENTER_VERTICAL);
        entry.setPadding(dp(8), 0, dp(8), 0);
        entry.addView(journalDot(color));
        TextView name = text(label, 9, MUTED, false);
        name.setPadding(dp(3), 0, 0, 0);
        entry.addView(name);
        return entry;
    }

    private View journalChip(String label, boolean selected, Runnable change) {
        View chip = chip(label, selected, () -> { change.run(); host.go("log"); });
        chip.setSelected(selected);
        chip.setContentDescription(label + (selected ? ", selected" : ""));
        return chip;
    }

    /** One saved point: picture or type icon, name, time with catch size and weather, note, cloud state. */
    private View journalItem(SavedPoint p, LocalDate listed) {
        LinearLayout line = row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(2), dp(5), dp(2), dp(5));
        line.setMinimumHeight(dp(48));
        boolean pictured = p.catchDetails != null && p.catchDetails.localPhotoPath != null && !p.catchDetails.localPhotoPath.isEmpty();
        if (pictured) line.addView(pointPhoto(p, 48), new LinearLayout.LayoutParams(dp(48), dp(48)));
        else {
            LinearLayout frame = row();
            frame.setGravity(Gravity.CENTER);
            frame.addView(icon(pointIcon(p.type), pointColor(p.type), 24));
            line.addView(frame, new LinearLayout.LayoutParams(dp(30), dp(38)));
        }
        LinearLayout copy = col();
        copy.setPadding(dp(8), 0, dp(6), 0);
        String name = pointName(p);
        copy.addView(text(name, 15, INK, true));
        List<String> facts = new ArrayList<>();
        // A long trip is listed under its first date, so its later points carry their own.
        facts.add(date(p.timestamp, dateOf(p.timestamp).equals(listed) ? "HH:mm" : "MMM d, HH:mm"));
        if (!name.equals(p.type)) facts.add(p.type);
        if (p.catchDetails != null) {
            if (p.catchDetails.lengthCm > 0) facts.add(Math.round(p.catchDetails.lengthCm) + " cm");
            if (p.catchDetails.weightKg > 0) facts.add(String.format(Locale.US, "%.2f kg", p.catchDetails.weightKg));
        }
        if (p.weather != null) facts.add(temperature(p.weather.temperatureC));
        copy.addView(text(String.join(" · ", facts), 12, MUTED, false));
        if (!p.hasLocation()) copy.addView(text(a.getString(R.string.data_no_location), 12, AMBER, false));
        String note = journalNote(p);
        if (!note.isEmpty()) {
            TextView words = text(note, 12, INK, false);
            words.setMaxLines(2);
            words.setEllipsize(android.text.TextUtils.TruncateAt.END);
            copy.addView(words);
        }
        line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView cloud = icon(R.drawable.ic_cloud_upload, host.syncColor(p), 16);
        cloud.setContentDescription(host.syncLabel(p));
        cloud.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        line.addView(cloud);
        line.setOnClickListener(v -> host.point(p, "open"));
        return line;
    }

    private static LocalDate dateOf(long time) {
        return java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
    }
    private static String monthTitle(YearMonth month) { return MONTH_TITLE.format(month); }
    private static String dayTitle(LocalDate date, LocalDate today) {
        if (date.equals(today)) return "Today";
        if (date.equals(today.minusDays(1))) return "Yesterday";
        return (date.getYear() == today.getYear() ? DAY_TITLE : DAY_TITLE_YEAR).format(date);
    }
    private static String journalDuration(long ms) {
        long minutes = Math.max(0, ms) / 60_000L, hours = minutes / 60, days = hours / 24;
        if (days > 0) return days + " d" + (hours % 24 == 0 ? "" : " " + hours % 24 + " h");
        if (hours > 0) return hours + " h" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + " min");
        return minutes + " min";
    }
    private boolean sameDay(long x,long y){return date(x,"yyyy-MM-dd").equals(date(y,"yyyy-MM-dd"));}
    private String pointName(SavedPoint p){return p.title!=null&&!p.title.isEmpty()?p.title:p.catchDetails!=null&&!p.catchDetails.species.isEmpty()?p.catchDetails.species:p.type;}
    private ImageView pointPhoto(SavedPoint p,int size) {
        ImageView photo=new ImageView(a);
        photo.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(size)));
        photo.setImageResource(pointIcon(p.type));photo.setColorFilter(pointColor(p.type));
        photo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);photo.setPadding(dp(15),dp(15),dp(15),dp(15));
        photo.setBackgroundColor(PANEL);photo.setContentDescription(p.type);
        String path=p.catchDetails==null?"":p.catchDetails.localPhotoPath;
        if(!path.isEmpty())LocalCatchPhoto.bind(photo,path,Math.max(dp(size),dp(120)));
        return photo;
    }
    private View chip(String label,boolean selected,Runnable action){TextView t=text(label,12,selected?Palette.ON_ACCENT:MUTED,false);t.setSingleLine(true);t.setAutoSizeTextTypeUniformWithConfiguration(10,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);t.setGravity(Gravity.CENTER);t.setPadding(dp(3),dp(5),dp(3),dp(5));t.setMinimumHeight(dp(30));t.setBackground(shape(selected?ACCENT:BG,selected?ACCENT:LINE,4));t.setOnClickListener(v->action.run());return t;}
    private View buildSaved(){LinearLayout root=base(false,false),body=scrollBody(root,8);section(body,"Saved",s.points.size()+" moments");EditText query=field("Search saved items",savedQuery,false);body.addView(query,gap(6));LinearLayout filters=row();for(String f:new String[]{"All","Catch","Waypoint","Tackle","Camp","Hazard"})filters.addView(chip(f,savedFilter.equals(f),()->{savedFilter=f;savedQuery=query.getText().toString();host.go("saved");}),weight());body.addView(filters,gap(6));LinearLayout sync=panel(5),syncRow=row();syncRow.setGravity(Gravity.CENTER_VERTICAL);syncRow.addView(icon(R.drawable.ic_cloud,INK,24));LinearLayout syncCopy=col();syncCopy.setPadding(dp(6),0,0,0);syncCopy.addView(text(a.getString(R.string.cloud_points_title),14,INK,false));syncCopy.addView(text(pointSyncSummary(),11,MUTED,false));syncRow.addView(syncCopy,new LinearLayout.LayoutParams(0,-2,1));syncRow.addView(button(a.getString(R.string.cloud_points_sync_action),0,true,this::openPointSync),new LinearLayout.LayoutParams(dp(76),dp(36)));sync.addView(syncRow);body.addView(sync,gap(6));LinearLayout items=col();body.addView(items);Runnable fill=()->{savedQuery=query.getText().toString();items.removeAllViews();int count=0;for(SavedPoint p:s.points){if(!savedFilter.equals("All")&&!p.type.startsWith(savedFilter))continue;String match=(pointName(p)+" "+p.note+" "+p.latitude+" "+p.longitude+" "+(p.catchDetails==null?"":p.catchDetails.notes)).toLowerCase(Locale.US);if(!match.contains(savedQuery.toLowerCase(Locale.US)))continue;items.addView(savedItem(p),gap(6));count++;}if(count==0)items.addView(infoCard(R.drawable.ic_search,"No saved items","Try another search or filter",null));};fill.run();watch(query,fill);return root;}
    private View savedItem(SavedPoint p){LinearLayout card=panel(7),head=row();head.setGravity(Gravity.TOP);head.addView(icon(pointIcon(p.type),pointColor(p.type),30));LinearLayout copy=col();copy.setPadding(dp(7),0,0,0);copy.addView(text(pointName(p),17,INK,true));copy.addView(text(date(p.timestamp,"MM.dd.yyyy HH:mm")+(p.catchDetails!=null&&p.catchDetails.weightKg>0?String.format(Locale.US," · %.2f kg",p.catchDetails.weightKg):""),12,MUTED,false));copy.addView(text(pointCoordinates(p),12,MUTED,false));if(p.title!=null&&!p.title.isEmpty())copy.addView(text("Custom name · this phone",11,MUTED,false));if(p.weather!=null)copy.addView(text(temperature(p.weather.temperatureC)+" · "+p.weather.condition(),12,MUTED,false));if(p.note!=null&&!p.note.isEmpty())copy.addView(text(p.note,12,INK,false));if(p.catchDetails!=null&&!p.catchDetails.notes.isEmpty()&&!p.catchDetails.notes.equals(p.note))copy.addView(text(p.catchDetails.notes,12,INK,false));copy.addView(text(host.syncLabel(p),12,host.syncColor(p),false));head.addView(copy,new LinearLayout.LayoutParams(0,-2,1));head.addView(iconButton(R.drawable.ic_dots,"Point actions",()->pointMenu(p)));card.addView(head);card.addView(divider());LinearLayout actions=row();actions.addView(actionLink(R.drawable.ic_map_pin,p.hasLocation()?"ON MAP":a.getString(R.string.data_set_location),ACCENT,()->host.point(p,"map")),weight());actions.addView(actionLink(R.drawable.ic_edit,"EDIT",ACCENT,()->host.point(p,"edit")),weight());actions.addView(actionLink(R.drawable.ic_trash,"DELETE",RED,()->host.point(p,"delete")),weight());card.addView(actions);return card;}
    private View actionLink(int id,String label,int color,Runnable run){LinearLayout r=row();r.setGravity(Gravity.CENTER);r.setMinimumHeight(dp(34));r.addView(icon(id,color,17));TextView t=text(label,12,color,false);t.setPadding(dp(4),0,0,0);r.addView(t);r.setContentDescription(label);r.setOnClickListener(v->run.run());return r;}
    private void pointMenu(SavedPoint p){List<String> labels=new ArrayList<>(),actions=new ArrayList<>();labels.add("Open map");actions.add("map");labels.add("Edit name, type & note");actions.add("edit");if("Catch".equals(p.type)){labels.add("Edit catch details");actions.add("catchEdit");labels.add("Add photo");actions.add("photo");}labels.add("Refresh weather");actions.add("weather");labels.add("Delete");actions.add("delete");new AlertDialog.Builder(a).setTitle(pointName(p)).setItems(labels.toArray(new String[0]),(d,w)->host.point(p,actions.get(w))).show();}

    private View buildOfflineMaps(){
        LinearLayout root=base(true,false),body=scrollBody(root,10);
        section(body,"Offline maps","Google Maps");
        body.addView(text("Map area downloads are unavailable with Google Maps in Fiskentra. Previously downloaded MapTiler areas cannot be displayed on this map.",15,MUTED,false),gap(10));
        body.addView(text("Saved points, GPS positions, trip recording and boat distance/bearing guidance work locally. The basemap may be unavailable without internet.",15,MUTED,false),gap(10));
        body.addView(button("BACK TO MAP",R.drawable.ic_map,true,()->host.go("map")),gap(8));
        return root;
    }
    private String formatBytes(long value){if(value<=0)return "0 MB";double mb=value/(1024d*1024d);return mb<1024?String.format(Locale.US,"%.1f MB",mb):String.format(Locale.US,"%.2f GB",mb/1024d);}

private View buildDevices(){LinearLayout root=base(false,false),body=scrollBody(root,10);LinearLayout device=panel(8);device.addView(infoRow(R.drawable.ic_bluetooth,s.device.isEmpty()?"Flic 2":s.device,s.connected?"Connected":"Not connected",null));LinearLayout buttons=row();buttons.addView(button("CONFIGURE",0,false,()->host.go("flicSetup")),weight());buttons.addView(button("ADD DEVICE",0,false,()->host.command("pair")),weight());device.addView(buttons);body.addView(device,gap(8));section(body,"Flic 2 button mapping","");LinearLayout mapping=panel(4);mapping.addView(infoRow(R.drawable.ic_map_pin,"1 press","Waypoint",()->soon("Button remapping")));mapping.addView(divider());mapping.addView(infoRow(R.drawable.ic_fish,"2 presses","Catch",()->soon("Button remapping")));mapping.addView(divider());mapping.addView(infoRow(R.drawable.ic_route,"Hold","Start / pause / resume track",null));mapping.addView(button("TEST PRESSES",0,false,()->host.command("testFlic")));body.addView(mapping,gap(7));section(body,"App settings","");LinearLayout settings=panel(3);settings.addView(infoRow(R.drawable.ic_map,"Offline maps","Unavailable with Google Maps",()->host.go("offlineMaps")));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_cloud,a.getString(R.string.cloud_points_title),pointSyncStatus(),this::openPointSync));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_user,"Profile & sign-in",s.signedIn?s.name:"Local mode",()->host.go("profile")));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_world,"Measurement units",s.imperial?"Imperial - mil/h":"Metric - km/h",()->unitDialog()));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_map_pin,"GPS / Bluetooth permissions",s.gps&&s.bluetooth?"Allowed":"Review",()->host.command("permissions")));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_sun,"Forecast providers","Open-Meteo",()->host.go("forecastDetail")));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_gauge,"Barometer offset","Coming soon",()->soon("Barometer calibration")));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_alert_triangle,"Safety & SOS","Configure",()->soon("Safety & SOS")));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_notebook,"News & offline library","Coming soon",()->soon("Offline library")));settings.addView(divider());settings.addView(infoRow(R.drawable.ic_help,"Help & tutorials","",()->host.go("flicSetup")));body.addView(settings,gap(8));body.addView(infoCard(R.drawable.ic_shield_check,"Field readiness",s.gps&&s.bluetooth?"Permissions ready":"Review permissions",()->host.go("beta")),gap(5));body.addView(text(s.status,12,MUTED,false));return root;}
    private void unitDialog(){new AlertDialog.Builder(a).setTitle("Measurement units").setSingleChoiceItems(new String[]{"Metric - km/h, km, °C","Imperial - mil/h, mi, °F"},s.imperial?1:0,(d,w)->{host.command(w==0?"metric":"imperial");d.dismiss();}).setNegativeButton("Cancel",null).show();}
    private List<SavedPoint> summaryCatches(){
        long end=s.active||s.tripStopped==0?System.currentTimeMillis():s.tripStopped;List<SavedPoint> catches=new ArrayList<>();
        for(SavedPoint point:s.points)if("Catch".equals(point.type)&&TripStatistics.includes(point.timestamp,s.tripStarted,end))catches.add(point);
        catches.sort(Comparator.comparingLong(point->point.timestamp));return catches;
    }
    private View buildSummary(){
        LinearLayout root=base(true,false),body=scrollBody(root,10);List<SavedPoint> catches=summaryCatches();
        List<Long> times=new ArrayList<>();List<String> lureNames=new ArrayList<>();for(SavedPoint point:catches){times.add(point.timestamp);lureNames.add(point.catchDetails==null?"":point.catchDetails.lure);}
        int[] buckets=TripStatistics.hourlyBuckets(times,TimeZone.getDefault());LinkedHashMap<String,Integer> lures=TripStatistics.lureCounts(lureNames);
        int peak=0;for(int i=1;i<buckets.length;i++)if(buckets[i]>buckets[peak])peak=i;
        LinearLayout stats=row();stats.addView(summaryMetric(R.drawable.ic_clock,"Duration",s.tripStarted==0?"—":duration()),weight());
        stats.addView(summaryMetric(R.drawable.ic_route,"Distance",String.format(Locale.US,"%.1f "+(s.imperial?"mi":"km"),s.distanceKm*(s.imperial?.621371:1))),weight());
        stats.addView(summaryMetric(R.drawable.ic_fish,"Catches",String.valueOf(catches.size())),weight());
        stats.addView(summaryMetric(R.drawable.ic_sun,"Peak time",catches.isEmpty()?"—":String.format(Locale.US,"%02d–%02d",peak*4,peak*4+4)),weight());body.addView(stats,gap(8));
        MapTilerMapView map=host.map();body.addView(map,new LinearLayout.LayoutParams(-1,dp(114)));
        section(body,"Catches ("+catches.size()+")","");
        if(catches.isEmpty())body.addView(text("No catches recorded for this trip.",14,MUTED,false),gap(14));
        else{
            HorizontalScrollView gallery=new HorizontalScrollView(a);LinearLayout photos=row();gallery.setHorizontalScrollBarEnabled(false);
            for(SavedPoint point:catches){ImageView photo=pointPhoto(point,82);photo.setOnClickListener(v->host.point(point,"catchEdit"));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(94),dp(82));lp.rightMargin=dp(4);photos.addView(photo,lp);}
            gallery.addView(photos);body.addView(gallery,gap(10));
            SavedPoint best=catches.get(0);for(SavedPoint point:catches)if(point.catchDetails!=null&&(best.catchDetails==null||point.catchDetails.weightKg>best.catchDetails.weightKg))best=point;
            final SavedPoint selected=best;CatchDetails details=best.catchDetails;LinearLayout card=panel(8);section(card,details==null||details.species.isEmpty()?"Catch":details.species,details!=null&&details.weightKg>0?"Heaviest recorded":"Recorded catch");
            LinearLayout measures=row();measures.addView(summaryValue("Weight",details==null||details.weightKg==0?"Not recorded":String.format(Locale.US,"%.2f "+(s.imperial?"lb":"kg"),details.weightKg*(s.imperial?2.20462:1))),weight());
            measures.addView(summaryValue("Length",details==null||details.lengthCm==0?"Not recorded":String.format(Locale.US,"%.1f "+(s.imperial?"in":"cm"),details.lengthCm*(s.imperial?1/2.54:1))),weight());
            measures.addView(summaryValue("Lure",details==null||details.lure.isEmpty()?"Not recorded":details.lure),weight());card.addView(measures,gap(8));card.addView(divider());
            LinearLayout conditions=row();conditions.addView(summaryValue("Depth","Not recorded"),weight());conditions.addView(summaryValue("Weather",best.weather==null?"Not captured":temperature(best.weather.temperatureC)+" · "+best.weather.condition()),weight());conditions.addView(summaryValue("Moon","Not recorded"),weight());card.addView(conditions,gap(8));card.addView(divider());
            LinearLayout position=row();position.addView(summaryValue("Location",pointCoordinates(best)),new LinearLayout.LayoutParams(0,-2,2));position.addView(summaryValue("Time",date(best.timestamp,"HH:mm")),weight());card.addView(position);
            card.setOnClickListener(v->host.point(selected,"catchEdit"));body.addView(card,gap(10));
        }
        if(s.summaryTrip!=null)body.addView(infoCard(R.drawable.ic_fish,"Bite outlook (auto)",tripOutlook(s.summaryTrip),()->showTripOutlook(s.summaryTrip,catches)),gap(10));
        body.addView(infoCard(R.drawable.ic_microphone,"Audio note","Coming soon",()->soon("Audio notes")),gap(10));
        LinearLayout graphs=row(),hours=panel(6),lurePanel=panel(6);section(hours,"Catches by time","");hours.addView(new CatchHistogram(buckets),new LinearLayout.LayoutParams(-1,dp(106)));section(lurePanel,"Catches by lure","");
        lurePanel.addView(new LureChart(lures,catches.size()),new LinearLayout.LayoutParams(-1,dp(76)));int index=0;int[] colors={SKY,LIME,AMBER,PURPLE};
        for(Map.Entry<String,Integer> entry:lures.entrySet()){LinearLayout legend=row();legend.addView(icon(R.drawable.ic_circle_check,colors[index++%colors.length],14));TextView label=text(entry.getKey()+" · "+Math.round(entry.getValue()*100f/catches.size())+"%",10,MUTED,false);label.setMaxLines(2);legend.addView(label,new LinearLayout.LayoutParams(0,-2,1));lurePanel.addView(legend);}
        graphs.addView(hours,new LinearLayout.LayoutParams(0,-1,1));LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-1,1);right.leftMargin=dp(6);graphs.addView(lurePanel,right);body.addView(graphs,gap(10));
        body.addView(button("EDIT",R.drawable.ic_edit,true,()->{if(catches.isEmpty())host.go("log");else{String[] names=new String[catches.size()];for(int i=0;i<names.length;i++){SavedPoint point=catches.get(i);names[i]=date(point.timestamp,"HH:mm")+" · "+pointName(point);}new AlertDialog.Builder(a).setTitle("Choose a catch").setItems(names,(dialog,which)->host.point(catches.get(which),"catchEdit")).show();}}),gap(8));
        body.addView(button("SHARE REPORT",R.drawable.ic_share,false,()->soon("Trip report sharing")),gap(8));body.addView(button("EXPORT GPX",R.drawable.ic_download,false,()->host.command("exportGpx")),gap(0));return root;
    }
    private View summaryValue(String label,String value){LinearLayout item=col();item.addView(text(label,12,MUTED,false));item.addView(text(value,14,INK,false));return item;}
    private View summaryMetric(int id,String label,String value){
        LinearLayout item=col(),line=row();item.setPadding(dp(3),dp(4),dp(3),dp(4));line.setGravity(Gravity.CENTER_VERTICAL);line.addView(icon(id,MUTED,14));
        TextView number=text(value,12,INK,false);number.setPadding(dp(3),0,0,0);number.setSingleLine(true);number.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);line.addView(number,new LinearLayout.LayoutParams(0,dp(20),1));item.addView(line);
        TextView caption=text(label,11,MUTED,false);caption.setSingleLine(true);caption.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);item.addView(caption,new LinearLayout.LayoutParams(-1,dp(18)));item.setContentDescription(label+": "+value);return item;
    }
    private final class CatchHistogram extends View {
        private final int[] counts;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        CatchHistogram(int[] counts){super(a);this.counts=counts;setContentDescription("Recorded catches in four-hour groups: "+Arrays.toString(counts));}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);int max=1,total=0;for(int count:counts){max=Math.max(max,count);total+=count;}float bottom=getHeight()-dp(20),top=dp(8),step=getWidth()/6f;paint.setTypeface(regular);paint.setTextSize(dp(10));paint.setStrokeWidth(dp(.5f));
            paint.setColor(LINE);for(int i=0;i<3;i++)canvas.drawLine(0,top+(bottom-top)*i/2,getWidth(),top+(bottom-top)*i/2,paint);
            for(int i=0;i<counts.length;i++){float x=i*step;paint.setColor(i%2==0?SKY:LIME);canvas.drawRect(x+dp(5),bottom-(bottom-top)*counts[i]/max,x+step-dp(5),bottom,paint);paint.setColor(MUTED);canvas.drawText(String.format(Locale.US,"%02d",i*4),x+dp(5),getHeight()-dp(5),paint);}
            if(total==0){paint.setColor(MUTED);canvas.drawText("No catches yet",dp(12),getHeight()/2f,paint);}
        }
    }
    private final class LureChart extends View {
        private final int total;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF bounds=new android.graphics.RectF();
        private final int[] colors={SKY,LIME,AMBER,PURPLE};
        private final float[] sweeps;private final String totalLabel;
        LureChart(Map<String,Integer> values,int total){super(a);this.total=total;sweeps=new float[values.size()];int index=0;for(int value:values.values())sweeps[index++]=total==0?0:value*360f/total;totalLabel=java.text.NumberFormat.getIntegerInstance().format(total);setContentDescription("Recorded catches by lure: "+values.toString());}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float size=Math.min(getWidth(),getHeight())-dp(18),left=(getWidth()-size)/2f,top=dp(9);bounds.set(left,top,left+size,top+size);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(13));float angle=-90;if(total==0){paint.setColor(LINE);canvas.drawArc(bounds,0,360,false,paint);}else for(int index=0;index<sweeps.length;index++){paint.setColor(colors[index%colors.length]);canvas.drawArc(bounds,angle,sweeps[index],false,paint);angle+=sweeps[index];}paint.setStyle(Paint.Style.FILL);paint.setColor(INK);paint.setTypeface(semibold);paint.setTextSize(dp(19));canvas.drawText(totalLabel,(getWidth()-paint.measureText(totalLabel))/2f,getHeight()/2f+dp(7),paint);}
    }
    private String duration(){if(s.tripStarted==0)return "00:00";long mins=(Math.max(s.tripStarted,s.active?System.currentTimeMillis():s.tripStopped)-s.tripStarted)/60000;return String.format(Locale.US,"%02d:%02d",mins/60,mins%60);}

    private LinearLayout authBase() { return authBase(false); }
    private LinearLayout authBase(boolean spacious) {
        LinearLayout root=col();root.setBackgroundColor(BG);
        if(spacious){FrameLayout header=new FrameLayout(a);header.addView(iconButton(R.drawable.ic_arrow_left,"Back",a::onBackPressed),new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.START));ImageView mark=new ImageView(a);mark.setImageResource(R.drawable.fiskentra_wordmark);mark.setColorFilter(ACCENT);mark.setScaleType(ImageView.ScaleType.FIT_CENTER);FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(dp(200),dp(60),Gravity.TOP|Gravity.CENTER_HORIZONTAL);mp.topMargin=dp(70);header.addView(mark,mp);root.addView(header,new LinearLayout.LayoutParams(-1,dp(150)));return root;}
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);top.addView(iconButton(R.drawable.ic_arrow_left,"Back",a::onBackPressed));
        ImageView logo=new ImageView(a);logo.setImageResource(R.drawable.fiskentra_wordmark);logo.setColorFilter(ACCENT);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(52),1);lp.setMargins(dp(24),0,dp(64),0);top.addView(logo,lp);
        root.addView(top,new LinearLayout.LayoutParams(-1,dp(70)));return root;
    }
    private View buildWelcome() {
        FrameLayout scene=new FrameLayout(a);scene.setBackgroundColor(BG);
        ImageView lake=new ImageView(a);lake.setImageResource(R.drawable.fiskentra_lake_hero);lake.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(lake,new FrameLayout.LayoutParams(-1,dp(280),Gravity.TOP));
        LinearLayout root=col();root.setPadding(dp(18),dp(110),dp(18),dp(18));
        ImageView logo=new ImageView(a);logo.setImageResource(R.drawable.fiskentra_wordmark);logo.setColorFilter(ACCENT);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(logo,new LinearLayout.LayoutParams(-1,dp(72)));
        root.addView(new View(a),new LinearLayout.LayoutParams(1,dp(42)));
        TextView title=text("Plan the water.\nRemember the moment.",30,INK,true);title.setGravity(Gravity.CENTER);root.addView(title,gap(18));
        TextView subtitle=text("Fishing forecast and one-press field logging.\nYour moments stay available offline.",16,MUTED,false);subtitle.setGravity(Gravity.CENTER);root.addView(subtitle,gap(12));
        root.addView(new View(a),new LinearLayout.LayoutParams(1,0,1));
        root.addView(button("CREATE ACCOUNT",0,true,()->host.go("auth:signup")),gap(10));
        root.addView(button("SIGN IN",0,false,()->host.go("auth:signin")),gap(10));
        root.addView(actionLink(R.drawable.ic_arrow_right,"EXPLORE FISKENTRA",ACCENT,()->host.command("continueLocal")),gap(10));
        root.addView(actionLink(R.drawable.ic_shield_check,"PRIVACY & TERMS",MUTED,()->soon("Public policies")));
        scene.addView(root,new FrameLayout.LayoutParams(-1,-1));return scene;
    }
    private View buildAccount() {
        if(!s.signedIn&&s.authMode.equals("landing"))return buildWelcome();
        if(s.authMode.equals("checkEmail"))return verifyEmail();
        if(s.authMode.equals("resetSent"))return emailSent();
        if(s.authMode.equals("reset"))return host.legacy("reset");
        LinearLayout root=authBase(!s.signedIn&&!s.authMode.equals("signup")),body=scrollBody(root,20);
        if(s.signedIn){section(body,"Your profile","");body.addView(infoCard(R.drawable.ic_user,s.name,s.email,null),gap(14));body.addView(text(s.authStatus,14,s.authError?RED:MUTED,false),gap(14));body.addView(infoCard(R.drawable.ic_bookmark,"This phone",s.points.size()+" saved moments",null),gap(14));body.addView(text("Signing out will not remove your saved moments or Flic pairing.",14,MUTED,false),gap(16));body.addView(button("EDIT DISPLAY NAME",R.drawable.ic_edit,true,()->host.command("editName")),gap(10));body.addView(button("PROFILE SETUP",R.drawable.ic_user,false,()->host.go("profileSetup")),gap(10));body.addView(button("SIGN OUT",R.drawable.ic_logout,false,()->host.command("signout")));return root;}
        boolean signup=s.authMode.equals("signup"),recover=s.authMode.equals("recover");
        body.addView(new View(a),new LinearLayout.LayoutParams(1,dp(signup?10:24)));
        body.addView(text(signup?"Create your account":recover?"Reset password":"Welcome back",30,INK,true),gap(24));
        if(signup||recover)body.addView(text(signup?"Keep your fishing memories in one place.":"Enter your email and we'll send you a reset link.",18,MUTED,false),gap(24));
        EditText name=field("Display name",s.name,false),email=field("you@example.com",s.email,false),password=field("Password","",false),confirm=field("Confirm password","",false);
        email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        confirm.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if(signup)labelField(body,"Display name",name);
        labelField(body,"Email",email);
        if(!recover){
            body.addView(text("Password",18,INK,false),gap(8));
            body.addView(passwordField(password),gap(24));
            if(signup){body.addView(text("Confirm password",18,INK,false),gap(8));body.addView(passwordField(confirm),gap(12));body.addView(text("Use at least 8 characters. Choose a unique password.",14,MUTED,false),gap(22));}
        }
        if(!signup&&!recover){
            LinearLayout options=row();options.setGravity(Gravity.CENTER_VERTICAL);
            TextView retained=text("Stay signed in",16,MUTED,false);
            options.addView(icon(R.drawable.ic_check,ACCENT,20));options.addView(retained,new LinearLayout.LayoutParams(0,-2,1));
            TextView forgot=text("Forgot password?",17,ACCENT,false);forgot.setPadding(dp(6),dp(10),0,dp(10));forgot.setOnClickListener(v->host.go("auth:recover"));options.addView(forgot);
            body.addView(options,gap(30));
        }
        if(!s.authStatus.isEmpty())body.addView(text(s.authStatus,16,s.authError?RED:MUTED,false),gap(14));
        if(recover)body.addView(new View(a),new LinearLayout.LayoutParams(1,0,1));
        View submit=button(s.busy?"PLEASE WAIT…":signup?"CREATE ACCOUNT":recover?"SEND RESET LINK":"SIGN IN",0,true,()->host.auth(signup,recover,name,email,password,confirm));
        submit.setMinimumHeight(dp(58));submit.setEnabled(!s.busy);submit.setAlpha(s.busy?.5f:1f);body.addView(submit,gap(20));
        if(!recover){
            LinearLayout or=row();or.setGravity(Gravity.CENTER_VERTICAL);View left=divider(),right=divider();or.addView(left,new LinearLayout.LayoutParams(0,dp(1),1));TextView middle=text("or",18,MUTED,false);middle.setPadding(dp(18),0,dp(18),0);or.addView(middle);or.addView(right,new LinearLayout.LayoutParams(0,dp(1),1));body.addView(or,gap(20));
            View google=button("CONTINUE WITH GOOGLE",0,false,()->soon("Google sign-in"));google.setMinimumHeight(dp(58));body.addView(google,gap(26));
        }
        TextView change=text(signup||recover?"Back to sign in":"New to Fiskentra? Create account",18,ACCENT,false);change.setGravity(Gravity.CENTER);change.setPadding(0,dp(10),0,dp(10));change.setOnClickListener(v->host.go(signup||recover?"auth:signin":"auth:signup"));body.addView(change,gap(22));
        LinearLayout privacy=row();privacy.setGravity(Gravity.CENTER);privacy.addView(icon(R.drawable.ic_lock,MUTED,18));TextView privacyText=text("Your fishing locations stay private.",16,MUTED,false);privacyText.setPadding(dp(8),0,0,0);privacy.addView(privacyText);body.addView(privacy);
        return root;
    }
    private View passwordField(EditText input){
        LinearLayout box=row();box.setGravity(Gravity.CENTER_VERTICAL);box.setBackground(shape(PANEL,LINE,4));input.setBackgroundColor(Color.TRANSPARENT);input.setTextSize(20);input.setMinimumHeight(dp(58));box.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        final boolean[] visible={false};View eye=iconButton(R.drawable.ic_eye,"Show or hide password",()->{visible[0]=!visible[0];int caret=input.getSelectionStart();input.setInputType(InputType.TYPE_CLASS_TEXT|(visible[0]?InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD:InputType.TYPE_TEXT_VARIATION_PASSWORD));input.setTypeface(regular);input.setSelection(Math.max(0,Math.min(caret,input.length())));});box.addView(eye);return box;
    }
    private void labelField(LinearLayout body,String label,EditText input){input.setMinimumHeight(dp(58));input.setTextSize(20);body.addView(text(label,18,INK,false),gap(8));body.addView(input,gap(24));}
    private View accessCard(int id,String title,String subtitle,boolean allowed){LinearLayout card=row();card.setPadding(dp(10),dp(12),dp(10),dp(12));card.setGravity(Gravity.CENTER_VERTICAL);card.setMinimumHeight(dp(68));card.setBackground(shape(PANEL,LINE,4));card.addView(icon(id,ACCENT,34));LinearLayout copy=col();copy.setPadding(dp(8),0,0,0);copy.addView(text(title,16,INK,false));copy.addView(text(subtitle,12,MUTED,false));card.addView(copy,new LinearLayout.LayoutParams(0,-2,1));card.addView(text(allowed?"Allowed":"Not allowed",12,allowed?LIME:MUTED,false));card.setOnClickListener(v->host.command("permissions"));return card;}
    private View verifyEmail(){
        LinearLayout root=authBase(),body=scrollBody(root,22);
        accountProgress(body,1);
        body.addView(text("Verify your email",28,INK,false),gap(14));
        body.addView(text("We sent a confirmation link to\n"+s.email,17,MUTED,false),gap(24));
        body.addView(text("Verification code",14,MUTED,false),gap(10));
        LinearLayout digits=row();
        for(int i=0;i<6;i++){TextView cell=text("",22,INK,true);cell.setBackground(shape(PANEL,LINE,4));cell.setContentDescription("Code entry coming soon");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),0,dp(3),0);digits.addView(cell,lp);}
        body.addView(digits,gap(14));
        body.addView(text("Code entry is coming soon. For now, open the secure confirmation link in your email.",14,MUTED,false),gap(22));
        if(!s.authStatus.isEmpty())body.addView(text(s.authStatus,14,s.authError?RED:LIME,false),gap(14));
        body.addView(button("OPEN VERIFICATION EMAIL",0,true,()->host.command("openEmail")),gap(14));
        body.addView(actionLink(R.drawable.ic_refresh,"RESEND EMAIL",ACCENT,()->host.command("resend")),gap(14));
        body.addView(actionLink(R.drawable.ic_edit,"CHANGE EMAIL",ACCENT,()->host.go("auth:signup")),gap(22));
        body.addView(text("After confirming your address, return to Fiskentra and sign in.",14,MUTED,false),gap(18));
        body.addView(new View(a),new LinearLayout.LayoutParams(1,0,1));
        body.addView(button("BACK TO SIGN IN",R.drawable.ic_arrow_left,false,()->host.go("auth:signin")));
        return root;
    }
    private View emailSent(){
        LinearLayout root=col();root.setBackgroundColor(BG);
        LinearLayout header=row();header.addView(iconButton(R.drawable.ic_arrow_left,"Back to sign in",()->host.go("auth:signin")));root.addView(header,new LinearLayout.LayoutParams(-1,dp(52)));
        LinearLayout body=scrollBody(root,22);body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.addView(new View(a),new LinearLayout.LayoutParams(1,dp(56)));
        FrameLayout badge=new FrameLayout(a);badge.setBackground(shape(BG,ACCENT,60));
        ImageView envelope=icon(R.drawable.ic_mail,ACCENT,64);envelope.setScaleType(ImageView.ScaleType.FIT_CENTER);
        badge.addView(envelope,new FrameLayout.LayoutParams(dp(64),dp(64),Gravity.CENTER));
        body.addView(badge,new LinearLayout.LayoutParams(dp(110),dp(110)));
        TextView title=text("Check your email",30,INK,true);title.setGravity(Gravity.CENTER);LinearLayout.LayoutParams titleLp=gap(18);titleLp.topMargin=dp(30);body.addView(title,titleLp);
        TextView copy=text("We sent a secure reset link to\n"+s.email,18,MUTED,false);copy.setGravity(Gravity.CENTER);body.addView(copy,gap(22));
        LinearLayout status=row();status.setGravity(Gravity.CENTER);status.addView(icon(s.authError?R.drawable.ic_alert_triangle:R.drawable.ic_circle_check,s.authError?RED:LIME,24));TextView message=text(s.authStatus.isEmpty()?"Email sent":s.authStatus,18,s.authError?RED:LIME,false);message.setPadding(dp(6),0,0,0);status.addView(message);body.addView(status,gap(32));
        body.addView(new View(a),new LinearLayout.LayoutParams(1,0,1));
        body.addView(button("OPEN EMAIL APP",0,true,()->host.command("openEmail")),gap(12));
        body.addView(button("RESEND LINK",0,false,()->host.command("resendReset")),gap(18));
        body.addView(actionLink(R.drawable.ic_arrow_left,"USE A DIFFERENT EMAIL",ACCENT,()->host.go("auth:recover")));
        return root;
    }
    private void accountProgress(LinearLayout body,int step){
        section(body,"Account setup","Step "+step+" of 3");LinearLayout progress=row();
        for(int i=0;i<3;i++){View segment=new View(a);segment.setBackground(shape(i<step?ACCENT:LINE,0,2));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(4),1);lp.rightMargin=i<2?dp(4):0;progress.addView(segment,lp);}body.addView(progress,gap(24));
    }
    private View profileSetup(){
        LinearLayout root=authBase(),body=scrollBody(root,20);accountProgress(body,2);body.addView(text("Set up your profile",30,INK,true),gap(22));
        LinearLayout avatar=col();avatar.setGravity(Gravity.CENTER);avatar.setBackground(shape(BG,ACCENT,60));ImageView camera=icon(R.drawable.ic_camera,INK,32);camera.setScaleType(ImageView.ScaleType.FIT_CENTER);avatar.addView(camera);
        TextView avatarLabel=text("ADD PHOTO",13,ACCENT,false);avatarLabel.setGravity(Gravity.CENTER);avatar.addView(avatarLabel);avatar.setContentDescription("Add profile photo");avatar.setOnClickListener(v->soon("Profile photos"));
        LinearLayout.LayoutParams avatarLp=new LinearLayout.LayoutParams(dp(108),dp(108));avatarLp.gravity=Gravity.CENTER_HORIZONTAL;avatarLp.bottomMargin=dp(22);body.addView(avatar,avatarLp);
        body.addView(text("Display name",17,INK,false),gap(6));EditText name=field("Set your display name",s.name,false);name.setFocusable(false);name.setContentDescription("Edit display name");name.setOnClickListener(v->{if(s.signedIn)host.command("editName");else host.go("auth:signin");});body.addView(name,gap(16));
        body.addView(text("Home region",17,INK,false),gap(6));LinearLayout region=row();region.setGravity(Gravity.CENTER_VERTICAL);region.setPadding(dp(10),dp(10),dp(6),dp(10));region.setBackground(shape(PANEL,LINE,4));region.addView(text("Coming soon",16,MUTED,false),new LinearLayout.LayoutParams(0,-2,1));region.addView(icon(R.drawable.ic_chevron_down,INK,22));region.setContentDescription("Home region");region.setOnClickListener(v->soon("Home region"));body.addView(region,gap(16));
        body.addView(text("Primary activity",17,INK,false),gap(7));LinearLayout activities=row();View fishing=tool(R.drawable.ic_fish,"Fishing",()->message("Fishing","Fishing is the supported activity for this Android release."));fishing.setBackground(shape(Palette.SELECTED,ACCENT,4));activities.addView(fishing,weight());activities.addView(tool(R.drawable.ic_route,"Hiking",()->soon("Hiking mode")),weight());activities.addView(tool(R.drawable.ic_current_location,"Hunting",()->soon("Hunting mode")),weight());body.addView(activities,gap(16));
        body.addView(infoRow(R.drawable.ic_world,"Measurement units",s.imperial?"Imperial - mil/h":"Metric - km/h",null),gap(5));
        body.addView(text("Change measurement units in App settings.",13,MUTED,false),gap(16));
        body.addView(infoRow(R.drawable.ic_lock,"Catch locations",a.getString(R.string.cloud_points_location_storage),this::openPointSync),gap(8));body.addView(infoRow(R.drawable.ic_cloud,a.getString(R.string.cloud_points_title),pointSyncStatus(),this::openPointSync),gap(20));
        View next=button("CONTINUE",0,true,()->host.go("flicRequired"));next.setMinimumHeight(dp(52));body.addView(next,gap(16));body.addView(actionLink(R.drawable.ic_arrow_left,"BACK",ACCENT,()->host.go("profile")));return root;
    }
    private View flicRequired(){LinearLayout root=authBase(),body=scrollBody(root,18);section(body,"Device setup","Flic 2");ImageView device=new ImageView(a);device.setImageResource(R.drawable.flic2_setup_hero);device.setScaleType(ImageView.ScaleType.FIT_CENTER);body.addView(device,new LinearLayout.LayoutParams(-1,dp(180)));body.addView(text("Connect your field button",27,INK,false),gap(12));body.addView(text("Pair and test Flic 2 for instant field capture on the water.",16,MUTED,false),gap(16));body.addView(infoCard(R.drawable.ic_map_pin,"1 press","Save a waypoint",null),gap(10));body.addView(infoCard(R.drawable.ic_fish,"2 presses","Log a catch",null),gap(10));body.addView(infoCard(R.drawable.ic_fish_hook,"Hold","Start / pause / resume track",null),gap(16));body.addView(text("Bluetooth and location access are needed for field capture.",13,MUTED,false),gap(16));body.addView(button("SET UP FLIC 2",0,true,()->host.go("flicSetup")),gap(10));body.addView(actionLink(R.drawable.ic_arrow_right,"SET UP LATER",ACCENT,()->host.command("continueLocal")));return root;}
    private View buildFlicSetup(){LinearLayout root=authBase(),body=scrollBody(root,18);section(body,"Set up your Flic 2","Step "+(s.setupStep+1)+" of 4");LinearLayout progress=row();for(int i=0;i<4;i++){View segment=new View(a);segment.setBackgroundColor(i<=s.setupStep?ACCENT:LINE);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(3),1);p.setMargins(dp(2),0,dp(2),dp(18));progress.addView(segment,p);}body.addView(progress);String[] titles={"Ready for the water","Connect your button","Test your Flic 2","You're ready to fish"};body.addView(text(titles[Math.max(0,Math.min(3,s.setupStep))],28,INK,true),gap(14));
        boolean ready;
        if(s.setupStep==0){body.addView(text("Allow the permissions Fiskentra needs to capture moments reliably.",16,MUTED,false),gap(16));body.addView(accessCard(R.drawable.ic_map_pin,"Precise location","Required for field events",s.gps),gap(12));body.addView(accessCard(R.drawable.ic_bluetooth,"Nearby devices","Required for Flic 2",s.bluetooth),gap(12));body.addView(accessCard(R.drawable.ic_bell,"Notifications","Background capture status",s.notifications),gap(16));body.addView(button("ALLOW PERMISSIONS",0,true,()->host.command("permissions")),gap(18));ready=s.gps&&s.bluetooth;}
        else if(s.setupStep==1){ImageView device=new ImageView(a);device.setImageResource(R.drawable.flic2_setup_hero);device.setScaleType(ImageView.ScaleType.FIT_CENTER);body.addView(device,new LinearLayout.LayoutParams(-1,dp(190)));body.addView(text("Keep Flic 2 close to your phone. Press and hold the button when pairing starts.",16,MUTED,false),gap(14));body.addView(infoCard(R.drawable.ic_bluetooth,s.device.isEmpty()?"Flic 2":s.device,s.connected?"Connected":"Not connected",null),gap(12));body.addView(text(s.status,13,MUTED,false),gap(12));body.addView(button("PAIR FLIC 2",R.drawable.ic_bluetooth,true,()->host.command("pair")),gap(16));ready=s.connected;}
        else if(s.setupStep==2){body.addView(text("Press the physical button. These test presses will not create journal entries.",16,MUTED,false),gap(20));testRow(body,R.drawable.ic_map_pin,"Single press","Waypoint",s.singleTest);testRow(body,R.drawable.ic_fish,"Double press","Catch",s.doubleTest);testRow(body,R.drawable.ic_fish_hook,"Press and hold","Track recording",s.holdTest);body.addView(text(s.connected?"Listening for your Flic 2…":"Reconnect Flic 2 to continue.",14,s.connected?ACCENT:AMBER,false),gap(18));ready=s.singleTest&&s.doubleTest&&s.holdTest;}
        else{ImageView readyImage=new ImageView(a);readyImage.setImageResource(R.drawable.flic2_setup_hero);readyImage.setScaleType(ImageView.ScaleType.FIT_CENTER);body.addView(readyImage,new LinearLayout.LayoutParams(-1,dp(170)));body.addView(icon(R.drawable.ic_circle_check,LIME,42),gap(12));body.addView(text(s.connected&&s.singleTest&&s.doubleTest&&s.holdTest?"Your button is connected and tested. Use one press for a waypoint, two for a catch, and hold to start, pause or resume track recording.":"Review the connection and test results below before heading out.",17,MUTED,false),gap(20));body.addView(infoCard(R.drawable.ic_bluetooth,"Flic 2",s.connected?"Connected":"Disconnected",null),gap(8));body.addView(infoCard(R.drawable.ic_map_pin,"Single press",s.singleTest?"Passed":"Not tested",null),gap(8));body.addView(infoCard(R.drawable.ic_fish,"Double press",s.doubleTest?"Passed":"Not tested",null),gap(8));body.addView(infoCard(R.drawable.ic_fish_hook,"Hold",s.holdTest?"Passed":"Not tested",null),gap(8));body.addView(infoCard(R.drawable.ic_current_location,"GPS",gps(),null),gap(8));ready=true;}
        body.addView(new View(a),new LinearLayout.LayoutParams(1,0,1));View next=button(s.setupStep==3?"ENTER FISKENTRA":"CONTINUE",R.drawable.ic_arrow_right,true,()->host.command("setupNext"));next.setEnabled(ready);next.setAlpha(ready?1f:.45f);body.addView(next,gap(12));if(s.setupStep>0)body.addView(actionLink(R.drawable.ic_arrow_left,"PREVIOUS STEP",MUTED,()->host.command("setupBack")),gap(8));body.addView(actionLink(R.drawable.ic_arrow_right,"SET UP LATER",MUTED,()->host.command("continueLocal")));return root;
    }
private void testRow(LinearLayout body,int id,String title,String value,boolean passed){int color=id==R.drawable.ic_fish?LIME:id==R.drawable.ic_map_pin?AMBER:PURPLE;LinearLayout card=row();card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(10),dp(14),dp(10),dp(14));card.setBackground(shape(PANEL,color,4));ImageView actionIcon=icon(id,color,42);actionIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);card.addView(actionIcon);LinearLayout copy=col();copy.setPadding(dp(10),0,0,0);copy.addView(text(title.toUpperCase(Locale.US),18,color,false));copy.addView(text(value,14,INK,false));card.addView(copy,new LinearLayout.LayoutParams(0,-2,1));LinearLayout result=col();result.setGravity(Gravity.CENTER);result.addView(icon(passed?R.drawable.ic_circle_check:R.drawable.ic_clock,passed?LIME:MUTED,28));TextView status=text(passed?"Passed":"Waiting",12,passed?LIME:MUTED,false);status.setGravity(Gravity.CENTER);result.addView(status);card.addView(result,new LinearLayout.LayoutParams(dp(64),-2));body.addView(card,gap(12));}

    private View buildPointEditor(){
        SavedPoint p=editing;if(p==null)return infoCard(R.drawable.ic_map_pin,"Choose a saved point","Open a saved item to edit it",()->host.go("saved"));
        LinearLayout root=base(false,false),body=scrollBody(root,10);section(body,"Edit saved point",date(p.timestamp,"MMM d · HH:mm"));
        body.addView(text("Update the details you will recognize later in the field.",15,MUTED,false),gap(10));
        EditText name=field("Optional custom name",p.title==null?"":p.title,false);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(PointMetadata.MAX_TITLE_LENGTH)});
        EditText note=field("What should you remember here?",p.note==null?"":p.note,false);note.setSingleLine(false);note.setMinLines(3);note.setGravity(Gravity.TOP|Gravity.START);note.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(PointMetadata.MAX_NOTE_LENGTH)});
        String currentType=PointMetadata.isAllowedType(p.type)?p.type:"Waypoint";String[] selectedType={currentType};
        LinearLayout form=panel(4);form.addView(editorRow(R.drawable.ic_edit,"Name",name));form.addView(divider());
        LinearLayout typeRow=row();typeRow.setGravity(Gravity.CENTER_VERTICAL);typeRow.setPadding(dp(4),dp(7),dp(4),dp(7));typeRow.addView(icon(pointIcon(currentType),pointColor(currentType),20));TextView typeLabel=text("Type",14,INK,false);typeLabel.setPadding(dp(8),0,0,0);typeRow.addView(typeLabel,new LinearLayout.LayoutParams(0,-2,1));TextView typeValue=text(currentType,14,ACCENT,false);typeValue.setGravity(Gravity.END);typeRow.addView(typeValue);typeRow.addView(icon(R.drawable.ic_chevron_down,INK,18));
        boolean catchLocked="Catch".equals(p.type)&&p.catchDetails!=null;typeRow.setContentDescription(catchLocked?"Type Catch. Catch type is locked while details exist":"Choose point type");typeRow.setOnClickListener(v->{if(catchLocked){message("Catch type is protected","Catch details are attached to this point. Editing or removing those details will be supported separately.");return;}int checked=Math.max(0,PointMetadata.TYPES.indexOf(selectedType[0]));String[] choices=PointMetadata.TYPES.toArray(new String[0]);new AlertDialog.Builder(a).setTitle("Point type").setSingleChoiceItems(choices,checked,(dialog,which)->{selectedType[0]=choices[which];typeValue.setText(choices[which]);dialog.dismiss();}).setNegativeButton("Cancel",null).show();});form.addView(typeRow);form.addView(divider());
        form.addView(infoRow(R.drawable.ic_map_pin,p.hasLocation()?"Location":a.getString(R.string.data_set_location),pointCoordinates(p),()->host.point(p,"map")));form.addView(divider());form.addView(infoRow(R.drawable.ic_cloud,"Weather",p.weather==null?"Not captured":temperature(p.weather.temperatureC)+", "+p.weather.condition(),()->host.point(p,"weather")));form.addView(divider());
        LinearLayout noteBox=col();noteBox.setPadding(dp(8),dp(8),dp(8),dp(8));noteBox.addView(text("NOTE",12,MUTED,true),gap(4));noteBox.addView(note,new LinearLayout.LayoutParams(-1,dp(88)));form.addView(noteBox);body.addView(form,gap(8));
        body.addView(infoCard(R.drawable.ic_cloud,a.getString(R.string.cloud_points_title),pointSyncSummary(),this::openPointSync),gap(6));
        body.addView(infoCard(R.drawable.ic_lock,"Custom name","Stored on this phone in v0.17",null),gap(10));
        if("Catch".equals(p.type))body.addView(button("EDIT CATCH DETAILS",R.drawable.ic_fish,false,()->host.point(p,"catchEdit")),gap(8));
        LinearLayout footer=col();footer.setPadding(dp(10),dp(4),dp(10),dp(8));footer.addView(button("SAVE CHANGES",R.drawable.ic_check,true,()->{String error=PointMetadata.validate(name.getText().toString(),selectedType[0],note.getText().toString());if(!error.isEmpty()){message("Check point details",error);return;}host.savePoint(p,name.getText().toString(),selectedType[0],note.getText().toString());}),gap(6));footer.addView(button("KEEP WITHOUT CHANGES",0,false,()->host.go("saved")));root.addView(footer);return root;
    }

    private View buildCatchEditor(){
        SavedPoint p=editing;if(p==null)return infoCard(R.drawable.ic_fish,"Choose a catch","Open a saved catch to edit it",()->host.go("saved"));
        LinearLayout root=base(false,false),body=scrollBody(root,10);CatchDetails d=p.catchDetails;
        body.addView(infoCard(R.drawable.ic_circle_check,"Catch saved via GPS",host.syncLabel(p),null),gap(8));
        LinearLayout photos=row();photos.addView(pointPhoto(p,92),new LinearLayout.LayoutParams(0,dp(92),1));
        View add=tool(R.drawable.ic_camera,"Add photo",()->host.point(p,"photo"));LinearLayout.LayoutParams addLp=new LinearLayout.LayoutParams(0,dp(92),1);addLp.leftMargin=dp(8);photos.addView(add,addLp);body.addView(photos,gap(8));
        EditText species=field("Species",d==null?"":d.species,false),length=field("cm",d==null||d.lengthCm==0?"":String.valueOf(d.lengthCm),true),weight=field("kg",d==null||d.weightKg==0?"":String.valueOf(d.weightKg),true),lure=field("Lure / bait",d==null?"":d.lure,false),depth=field("m",d==null||d.depthM==0?"":String.valueOf(d.depthM),true),tackle=field("Rod, line, rig",d==null?"":d.tackle,false),notes=field("Add a note…",d==null?"":d.notes,false);
        LinearLayout form=panel(4);form.addView(editorRow(R.drawable.ic_fish,"Species",species));form.addView(divider());form.addView(editorRow(R.drawable.ic_ruler,"Weight (kg)",weight));form.addView(divider());form.addView(editorRow(R.drawable.ic_ruler,"Length (cm)",length));form.addView(divider());form.addView(infoRow(R.drawable.ic_clock,"Time",date(p.timestamp,"HH:mm"),null));form.addView(divider());form.addView(infoRow(R.drawable.ic_map_pin,p.hasLocation()?"Location":a.getString(R.string.data_set_location),pointCoordinates(p),()->host.point(p,"map")));form.addView(divider());form.addView(editorRow(R.drawable.ic_droplet,"Depth (m)",depth));form.addView(divider());form.addView(editorRow(R.drawable.ic_fish_hook,"Lure",lure));form.addView(divider());form.addView(editorRow(R.drawable.ic_fish_hook,"Tackle",tackle));form.addView(divider());form.addView(infoRow(R.drawable.ic_cloud,"Weather (auto)",p.weather==null?"Not captured":temperature(p.weather.temperatureC)+", "+p.weather.condition(),()->host.point(p,"weather")));form.addView(divider());form.addView(infoRow(R.drawable.ic_fish,"Bite outlook (auto)",catchOutlook(p),()->showCatchOutlook(p)));form.addView(divider());form.addView(editorRow(R.drawable.ic_notebook,"Note",notes));body.addView(form,gap(8));
        CheckBox released=new CheckBox(a);released.setText(R.string.catch_released);released.setTextColor(INK);released.setTypeface(regular);released.setChecked(d!=null&&d.released);body.addView(released,gap(4));
        LinearLayout footer=col();footer.setPadding(dp(10),dp(4),dp(10),dp(8));
        footer.addView(button("SAVE CATCH",R.drawable.ic_check,true,()->{try{double cm=number(length),kg=number(weight),m=number(depth);if(cm>1000||kg>10000||m>12000)throw new IllegalArgumentException();host.saveCatch(p,new CatchDetails(species.getText().toString(),cm,kg,lure.getText().toString(),notes.getText().toString(),released.isChecked(),d==null?"":d.localPhotoPath,m,tackle.getText().toString()));}catch(Exception e){message("Check measurements","Use positive numbers for length, weight and depth.");}}),gap(6));
        footer.addView(button("KEEP WITHOUT CHANGES",0,false,()->host.go("saved")));root.addView(footer);return root;
    }
    /** The score saved with a catch, e.g. "Pike 3/5"; the species comes from the saved details. */
    private String catchOutlook(SavedPoint p) {
        if (p.biteScores == null) return "Not captured";
        String species = p.catchDetails == null ? "" : p.catchDetails.species;
        if (species.isEmpty()) return "Saved · add species";
        int score = p.biteScores.of(species);
        return score < 0 ? "No score for this fish" : species + " " + score + "/" + BiteScores.MAX;
    }

    /** The outlook saved with a trip for the fish that was chosen in the forecast, e.g. "Pike 2–4/5". */
    private String tripOutlook(FishingDay trip) {
        if (trip.isActive()) return "Saved after the trip";
        if (trip.biteScores == null) return "Not captured";
        String range = trip.biteScores.range(trip.biteScores.forecastFish);
        return range.isEmpty() ? "Saved" : trip.biteScores.forecastFish + " " + range;
    }

    private void showTripOutlook(FishingDay trip, List<SavedPoint> catches) {
        TripBiteScores scores = trip.biteScores;
        if (trip.isActive()) {
            message("Bite outlook", "The outlook for every hour is saved when the trip is finished.");
            return;
        }
        if (scores == null) {
            message("Bite outlook", "No bite outlook was saved for this trip. It needs a position and a forecast for this place "
                    + "loaded within 24 h of the trip. Older trips have none.");
            return;
        }
        StringBuilder text = new StringBuilder();
        if (!scores.range(scores.forecastFish).isEmpty()) {
            text.append(scores.forecastFish).append(", the fish chosen in the forecast:\n");
            boolean oneDay = sameDay(scores.from, scores.from + (scores.hours - 1) * TripBiteScores.HOUR);
            for (int hour = 0; hour < scores.hours; hour++) {
                long from = scores.from + hour * TripBiteScores.HOUR;
                int score = scores.of(scores.forecastFish, hour), caught = 0;
                for (SavedPoint point : catches) if (point.timestamp >= from && point.timestamp < from + TripBiteScores.HOUR) caught++;
                text.append('\n').append(date(from, oneDay ? "HH:mm" : "EEE HH:mm")).append(" · ").append(score < 0 ? "no data" : score + "/" + BiteScores.MAX);
                if (caught > 0) text.append(" · ").append(caught).append(caught == 1 ? " catch" : " catches");
            }
            text.append("\n\n");
        }
        text.append("Forecast loaded ").append(date(scores.forecastAt, "MMM d, HH:mm"))
                .append("\n\nSaved for all fish, with or without a catch, so the outlook can later be compared with real results. ")
                .append("One trip does not show whether the outlook is right.");
        message("Bite outlook", text.toString());
    }

    private void showCatchOutlook(SavedPoint p) {
        if (p.biteScores == null) {
            message("Bite outlook", "No bite outlook was saved for this catch. It needs a location and a forecast for this place "
                    + "loaded within 24 h of the catch. Older catches have none.");
            return;
        }
        boolean named = p.catchDetails != null && !p.catchDetails.species.isEmpty();
        message("Bite outlook", (named ? catchOutlook(p) + " in the hour of the catch" : "Add the species to see its score in the hour of the catch")
                + "\n\nForecast loaded " + date(p.biteScores.forecastAt, "MMM d, HH:mm")
                + "\n\nSaved so the outlook can later be compared with what was caught. The scores of all fish are kept, "
                + "so the species can be added or corrected later. One catch does not show whether the outlook is right.");
    }

    private View editorRow(int id,String label,EditText field){LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);r.addView(icon(id,MUTED,20));TextView t=text(label,14,INK,false);t.setPadding(dp(8),0,0,0);r.addView(t,new LinearLayout.LayoutParams(dp(93),-2));field.setBackgroundColor(Color.TRANSPARENT);field.setTextSize(14);field.setGravity(Gravity.END);field.setPadding(dp(4),dp(4),dp(4),dp(4));field.setMinimumHeight(dp(38));r.addView(field,new LinearLayout.LayoutParams(0,dp(40),1));return r;}
    private double number(EditText e){String v=e.getText().toString().trim().replace(',','.');double n=v.isEmpty()?0:Double.parseDouble(v);if(!Double.isFinite(n)||n<0)throw new IllegalArgumentException();return n;}

    // Remaining screens are grouped below to keep all design-only state outside persistence.
    private View mapScreen(boolean tools, boolean active) { View screen=buildMapScreen(tools,active);if(tools||active)return screen;SwipeSwitchLayout swipe=new SwipeSwitchLayout(a);swipe.configure(true,new SwipeSwitchLayout.Listener(){public void onSwipeLeft(){host.go("home");}public void onSwipeRight(){host.go("home");}});swipe.addView(screen,new FrameLayout.LayoutParams(-1,-1));return swipe; }
    private View journal() { return buildJournal(); }
    private View saved() { return buildSaved(); }
    private View offlineMaps() { return buildOfflineMaps(); }
    private View devices() { return buildDevices(); }
    private View summary() { return buildSummary(); }
    private View account() { return buildAccount(); }
    private View welcome() { return buildWelcome(); }
    private View flicSetup() { return buildFlicSetup(); }
    private View pointEditor() { return buildPointEditor(); }
    private View catchEditor() { return buildCatchEditor(); }

    private LinearLayout col() { LinearLayout v = new LinearLayout(a); v.setOrientation(LinearLayout.VERTICAL); return v; }
    private LinearLayout row() { LinearLayout v = new LinearLayout(a); v.setOrientation(LinearLayout.HORIZONTAL); return v; }
    private LinearLayout panel(int padding) { LinearLayout v = col(); v.setPadding(dp(padding),dp(padding),dp(padding),dp(padding)); v.setBackground(shape(PANEL, LINE, 4)); return v; }
    private TextView text(String value, int size, int color, boolean bold) { TextView t = new TextView(a); t.setText(value); t.setTextSize(size<18?size+3:size); t.setTextColor(color); t.setTypeface(bold ? semibold : regular); t.setIncludeFontPadding(false); return t; }
    private ImageView icon(int id, int color, int size) { ImageView v = new ImageView(a); v.setImageResource(id); v.setColorFilter(color); v.setScaleType(ImageView.ScaleType.CENTER_INSIDE); v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size))); v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); return v; }
    private View iconButton(int id, String label, Runnable action) { FrameLayout frame = new FrameLayout(a); frame.setLayoutParams(new LinearLayout.LayoutParams(dp(40),dp(44))); ImageView i = icon(id, INK, 22); frame.addView(i,new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER)); frame.setContentDescription(label); frame.setOnClickListener(v -> action.run()); return frame; }
    private View button(String title, int id, boolean primary, Runnable action) { LinearLayout b = row(); b.setGravity(Gravity.CENTER); b.setMinimumHeight(dp(44)); b.setPadding(dp(5),dp(7),dp(5),dp(7)); b.setBackground(shape(primary ? ACCENT : BG,ACCENT,4)); if(id!=0) { b.addView(icon(id, primary ? Palette.ON_ACCENT : ACCENT,22)); View gap=new View(a); b.addView(gap,new LinearLayout.LayoutParams(dp(8),1)); } TextView t=text(title,16,primary?Palette.ON_ACCENT:ACCENT,false); t.setGravity(Gravity.CENTER); b.addView(t); b.setContentDescription(title); b.setOnClickListener(v -> action.run()); return b; }
    private GradientDrawable shape(int fill, int border, int radius) { GradientDrawable d=new GradientDrawable(); d.setColor(fill); d.setCornerRadius(dp(radius)); if(border!=0)d.setStroke(dp(1),border);return d; }
    private LinearLayout.LayoutParams gap(int bottom) { LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(bottom);return p; }
    private LinearLayout.LayoutParams weight() { LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),0,dp(2),0);return p; }
    private void section(LinearLayout body,String title,String right) { LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(0,dp(8),0,dp(8));line.addView(text(title,15,INK,true),new LinearLayout.LayoutParams(0,-2,1));line.addView(text(right,11,MUTED,false));body.addView(line); }
    private View divider() { View v=new View(a);v.setBackgroundColor(LINE);v.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(1)));return v; }
    private View metric(int id,String label,String value) { LinearLayout box=col();box.setPadding(dp(4),dp(5),dp(4),dp(5));LinearLayout line=row();line.addView(icon(id,MUTED,16));line.addView(text(label,11,MUTED,false));box.addView(line);box.addView(text(value,13,INK,false));return box; }
    private View tinyStatus(int id,String value,int color) { LinearLayout box=row();box.setGravity(Gravity.CENTER_VERTICAL);box.addView(icon(id,color,14));TextView label=text(value,10,color,false);label.setSingleLine(true);label.setPadding(dp(3),0,0,0);box.addView(label);return box; }
    private View infoRow(int id,String title,String value,Runnable action) { LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(4),dp(7),dp(4),dp(7));r.setMinimumHeight(dp(36));r.addView(icon(id,MUTED,22));TextView l=text(title,14,INK,false);l.setPadding(dp(8),0,dp(6),0);r.addView(l,new LinearLayout.LayoutParams(0,-2,1));TextView detail=text(value,13,MUTED,false);detail.setMaxWidth(dp(165));detail.setGravity(Gravity.END);r.addView(detail);if(action!=null){r.addView(icon(R.drawable.ic_chevron_right,INK,18));r.setOnClickListener(v->action.run());}return r; }
    private View infoCard(int id,String title,String value,Runnable action) { LinearLayout p=panel(4);p.addView(infoRow(id,title,value,action));return p; }
    private View toggle(int id,String title,boolean enabled,Runnable action) { LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(5),dp(4),dp(5),dp(4));r.addView(icon(id,MUTED,22));TextView label=text(title,14,INK,false);label.setPadding(dp(8),0,0,0);r.addView(label,new LinearLayout.LayoutParams(0,-2,1));Switch sw=new Switch(a);sw.setChecked(enabled);sw.setContentDescription(title);sw.setButtonTintList(ColorStateList.valueOf(ACCENT));final boolean[] reverting={false};sw.setOnCheckedChangeListener((b,c)->{if(reverting[0])return;if(action==null){reverting[0]=true;sw.setChecked(enabled);reverting[0]=false;soon(title);}else action.run();});r.addView(sw);return r; }
    private EditText field(String hint,String value,boolean number) { EditText e=new EditText(a);e.setText(value);e.setHint(hint);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(16);e.setTypeface(regular);e.setSingleLine(true);e.setPadding(dp(10),dp(9),dp(10),dp(9));e.setBackground(shape(PANEL,LINE,4));e.setInputType(number?InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL:InputType.TYPE_CLASS_TEXT);e.setMinimumHeight(dp(44));return e; }
    private void watch(EditText edit,Runnable action) {edit.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence x,int st,int c,int af){}public void onTextChanged(CharSequence x,int st,int b,int c){action.run();}public void afterTextChanged(Editable e){}});}
    private void openPointSync() { host.command("sync"); }
    private String pointSyncStatus() { return s.cloudStatus.isEmpty()?a.getString(s.signedIn?R.string.cloud_points_ready:R.string.cloud_sign_in_to_sync):s.cloudStatus; }
    private String pointSyncSummary() { return a.getString(R.string.ui_two_lines,pointSyncStatus(),a.getString(R.string.cloud_points_scope_notice)); }
    private void message(String title,String body) {new AlertDialog.Builder(a).setTitle(title).setMessage(body).setPositiveButton("OK",null).show();}
    private void soon(String feature) {message(feature,"Coming soon. This feature is shown in the design but is not available yet.");}
    private void checklist() {String[] items={"Fishing licence","Rod & reel","Tackle","Landing net","Life jacket","First-aid kit","Water","Charged phone","Flic 2"};boolean[] checked=new boolean[items.length];new AlertDialog.Builder(a).setTitle("Gear checklist").setMultiChoiceItems(items,checked,(d,w,c)->checked[w]=c).setPositiveButton("Done",null).show();}
    private String gps(){return !s.gpsEnabled?"Location is off":s.location==null?"Waiting for GPS":"GPS ±"+Math.round(s.location.getAccuracy())+" m";}
    private String coords(){return s.selected==null&&s.location==null&&!s.points.isEmpty()?pointCoordinates(s.points.get(0)):s.selected!=null?pointCoordinates(s.selected):s.location==null?"Waiting for location":String.format(Locale.US,"%.5f, %.5f",s.location.getLatitude(),s.location.getLongitude());}
    private String temperature(double c) {
        if (!Double.isFinite(c)) return "—";
        return Math.round(s.imperial ? c * 9 / 5 + 32 : c) + (s.imperial ? "°F" : "°C");
    }

    private String windSpeed(double kmh) {
        return windUnit().format(kmh);
    }

    private double displayWind(double kmh) {
        return windUnit().fromKmh(kmh);
    }

    /** The unit chosen on the forecast page; until then mph for imperial and km/h for metric. */
    private WindUnit windUnit() {
        String saved = a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE).getString(WIND_UNIT, "");
        return WindUnit.parse(saved, s.imperial ? WindUnit.MPH : WindUnit.KMH);
    }

    private void chooseWindUnit() {
        WindUnit[] units = WindUnit.values();
        String[] labels = new String[units.length];
        for (int i = 0; i < units.length; i++) labels[i] = units[i].label;
        new AlertDialog.Builder(a).setTitle("Wind unit")
                .setSingleChoiceItems(labels, windUnit().ordinal(), (dialog, which) -> {
                    a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE).edit()
                            .putString(WIND_UNIT, units[which].name()).apply();
                    dialog.dismiss();
                    host.go(route);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private String rainAmount(double mm) {
        if (!Double.isFinite(mm) || mm < 0) return "—";
        return s.imperial ? String.format(Locale.US, "%.2f in", mm / 25.4) : String.format(Locale.US, "%.1f mm", mm);
    }

    private static final String FORECAST_PREFS = "forecast_display", PRESSURE_UNIT = "pressure_unit", WIND_UNIT = "wind_unit";

    /** The unit chosen on the forecast page; until then inHg for imperial and hPa for metric. */
    private PressureUnit pressureUnit() {
        String saved = a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE).getString(PRESSURE_UNIT, "");
        return PressureUnit.parse(saved, s.imperial ? PressureUnit.INHG : PressureUnit.HPA);
    }

    private void choosePressureUnit() {
        PressureUnit[] units = PressureUnit.values();
        String[] labels = new String[units.length];
        for (int i = 0; i < units.length; i++) labels[i] = units[i].label;
        new AlertDialog.Builder(a).setTitle("Pressure unit")
                .setSingleChoiceItems(labels, pressureUnit().ordinal(), (dialog, which) -> {
                    a.getSharedPreferences(FORECAST_PREFS, Activity.MODE_PRIVATE).edit()
                            .putString(PRESSURE_UNIT, units[which].name()).apply();
                    dialog.dismiss();
                    host.go(route);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private String pressure(double hpa) {
        return pressureUnit().format(hpa);
    }

    private String pressureDelta(double hpa) {
        return pressureUnit().formatDelta(hpa);
    }

    private String percent(int value) {
        return value < 0 || value > 100 ? "—" : value + "%";
    }

    private String weatherCondition(int code) {
        return code < 0 ? "Conditions unavailable" : WeatherSnapshot.conditionForCode(code);
    }

    private TimeZone weatherZone() {
        return s.forecast == null || s.forecast.timezone.isEmpty()
                ? TimeZone.getDefault() : TimeZone.getTimeZone(s.forecast.timezone);
    }

    private String weatherTime(long millis, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
        format.setTimeZone(weatherZone());
        return format.format(new Date(millis));
    }

    private List<ForecastDay> remainingForecastDays(int count) {
        List<ForecastDay> days = new ArrayList<>();
        if (s.forecast == null) return days;
        LocalDate today = LocalDate.now(weatherZone().toZoneId());
        String start = today.toString(), end = today.plusDays(count).toString();
        for (ForecastDay day : s.forecast.days) {
            if (day.date.compareTo(start) >= 0 && day.date.compareTo(end) < 0) days.add(day);
        }
        return days;
    }

    private ForecastDay forecastForToday() {
        if (s.forecast == null) return null;
        String today = weatherTime(System.currentTimeMillis(), "yyyy-MM-dd");
        for (ForecastDay day : s.forecast.days) {
            if (today.equals(day.date)) return day;
        }
        return null;
    }

    private String guidanceFor(ForecastDay day) {
        return FishingAdvisor.guidance(s.species, day, LocalDateTime.now(weatherZone().toZoneId()));
    }

    private String todayOutlook() {
        return guidanceFor(forecastForToday());
    }
    private String date(long time,String pattern){return new SimpleDateFormat(pattern,Locale.US).format(new Date(time));}
    private String shortDate(String iso){try{return new SimpleDateFormat("EEE d",Locale.US).format(new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(iso));}catch(Exception ignored){return iso;}}
    private int weatherIcon(int code) {
        if (code == 0 || code == 1) return R.drawable.ic_sun;
        if (code == 2) return R.drawable.ic_cloud_sun;
        if (code == 45 || code == 48) return R.drawable.ic_cloud_fog;
        if (code >= 95) return R.drawable.ic_cloud_storm;
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return R.drawable.ic_snowflake;
        if (code >= 51 && code <= 67 || code >= 80 && code <= 82) return R.drawable.ic_cloud_rain;
        return R.drawable.ic_cloud;
    }
    private ImageView conditionIcon(int code, int color, int size) {
        ImageView image = icon(weatherIcon(code), color, size);
        if (code < 0) image.setVisibility(View.INVISIBLE);
        return image;
    }
    private int pointIcon(String type){if("Catch".equals(type))return R.drawable.ic_fish;if("Tackle change".equals(type))return R.drawable.ic_fish_hook;if("Camp".equals(type))return R.drawable.ic_tent;if("Hazard".equals(type))return R.drawable.ic_alert_triangle;return R.drawable.ic_map_pin;}
    private int pointColor(String type){if("Catch".equals(type))return LIME;if("Tackle change".equals(type))return PURPLE;if("Hazard".equals(type))return RED;if("Camp".equals(type))return SKY;return AMBER;}
    private int dp(float v){return Math.round(v*a.getResources().getDisplayMetrics().density);}

    private void addWindChart(LinearLayout body) {
        List<ForecastDay> days = s.forecast == null ? Collections.emptyList() : s.forecast.days;
        WindChart chart = new WindChart(days);
        String caption = chart.hasGusts ? " · dashed: gusts" : "";
        section(body, "Daily max wind", "Next 5 days · " + windUnit().symbol + caption);
        body.addView(chart, new LinearLayout.LayoutParams(-1, dp(110)));
        if (Double.isFinite(chart.axisMax)) body.addView(chart.dailyValues(), gap(10));
    }

    private void addPressureChart(LinearLayout body) {
        PressureChart chart = new PressureChart();
        section(body, "Pressure", "Next 5 days · sea level · " + pressureUnit().symbol);
        View shown = chart.samples.isEmpty() ? chart
                : expandable(chart, "Open the pressure chart full size", () -> openPressureZoom(chart.start, chart.end));
        body.addView(shown, new LinearLayout.LayoutParams(-1, dp(110)));
        body.addView(text(chart.summary, 12, chart.samples.isEmpty() ? MUTED : INK, false), gap(10));
    }

    /**
     *  A chart with a full-size button in its top-right corner; tapping the chart opens it too, unless the caller
     *  gives the chart its own action afterwards. */
    private View expandable(View chart, String label, Runnable open) {
        FrameLayout frame = new FrameLayout(a);
        frame.addView(chart, new FrameLayout.LayoutParams(-1, -1));
        chart.setOnClickListener(v -> open.run());
        View button = iconButton(R.drawable.ic_maximize, label, open);
        GradientDrawable round = new GradientDrawable();
        round.setColor((PANEL & 0xffffff) | 0xc8000000);
        round.setStroke(dp(1), LINE);
        round.setCornerRadius(dp(8));
        ImageView glyph = (ImageView) ((FrameLayout) button).getChildAt(0);
        glyph.setLayoutParams(new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP | Gravity.END);
        place.setMargins(0, dp(2), dp(6), 0);
        button.setBackground(round);
        frame.addView(button, place);
        return frame;
    }

    private void openTemperatureZoom(long start, long end) {
        if (s.forecast == null) return;
        List<ForecastHour> hours = new ArrayList<>();
        for (ForecastHour hour : s.forecast.hours) if (Double.isFinite(hour.temperatureC)) hours.add(hour);
        long[] times = new long[hours.size()];
        double[] values = new double[times.length];
        for (int i = 0; i < times.length; i++) {
            times[i] = hours.get(i).timeMillis;
            double c = hours.get(i).temperatureC;
            values[i] = s.imperial ? c * 9 / 5 + 32 : c;
        }
        String unit = s.imperial ? "°F" : "°C";
        openZoomChart(zoomSeries("Air temperature", unit, ChartData.points(times, values, null, null), AMBER,
                s.imperial ? 7 : 4, v -> String.format(Locale.US, "%.1f %s", v, unit)), start, end, weatherPast(),
                part -> pastRange(part, ChartHistory.TEMPERATURE, c -> s.imperial ? c * 9 / 5 + 32 : c, null, null));
    }

    private void openPressureZoom(long start, long end) {
        if (s.forecast == null) return;
        PressureUnit unit = pressureUnit();
        List<ForecastHour> hours = PressureTrend.samples(s.forecast.hours, Long.MIN_VALUE, Long.MAX_VALUE);
        long[] times = new long[hours.size()];
        double[] values = new double[times.length];
        for (int i = 0; i < times.length; i++) {
            times[i] = hours.get(i).timeMillis;
            values[i] = unit.fromHpa(hours.get(i).pressureHpa);
        }
        double perHpa = unit.fromHpa(1);
        openZoomChart(zoomSeries("Pressure", "sea level · " + unit.symbol, ChartData.points(times, values, null, null), AMBER,
                unit.fromHpa(4), v -> unit.format(v / perHpa)), start, end, weatherPast(),
                part -> pastRange(part, ChartHistory.PRESSURE, unit::fromHpa, null, null));
    }

    private void openWindZoom(long start, long end) {
        if (s.forecast == null) return;
        WindUnit unit = windUnit();
        int n = s.forecast.hours.size();
        long[] times = new long[n];
        double[] winds = new double[n], gusts = new double[n];
        boolean anyGust = false;
        for (int i = 0; i < n; i++) {
            ForecastHour hour = s.forecast.hours.get(i);
            times[i] = hour.timeMillis;
            winds[i] = Double.isFinite(hour.windSpeedKmh) && hour.windSpeedKmh >= 0 ? unit.fromKmh(hour.windSpeedKmh) : Double.NaN;
            gusts[i] = Double.isFinite(hour.windGustKmh) && hour.windGustKmh >= 0 ? unit.fromKmh(hour.windGustKmh) : Double.NaN;
            anyGust |= Double.isFinite(gusts[i]);
        }
        double perKmh = unit.fromKmh(1);
        ZoomChartView.Series series = zoomSeries("Wind", unit.symbol + (anyGust ? " · dashed: gusts" : ""),
                ChartData.points(times, winds, anyGust ? gusts : null, null),
                Color.rgb(24, 225, 196), unit.fromKmh(10), v -> unit.format(v / perKmh));
        series.floor = 0;
        series.extraName = "gusts";
        series.extraHighest = true;
        openZoomChart(series, start, end, weatherPast(), part -> pastRange(part, ChartHistory.WIND, unit::fromKmh,
                ChartData.convert(part.columns[ChartHistory.GUST], unit::fromKmh), null));
    }

    private void openRainZoom(long start, long end) {
        if (s.forecast == null) return;
        int n = s.forecast.hours.size();
        long[] times = new long[n];
        double[] rain = new double[n], clouds = new double[n], fallen = new double[n];
        for (int i = 0; i < n; i++) {
            ForecastHour hour = s.forecast.hours.get(i);
            times[i] = hour.timeMillis;
            rain[i] = hour.precipitationProbabilityPercent < 0 ? Double.NaN : hour.precipitationProbabilityPercent;
            clouds[i] = hour.cloudCoverPercent < 0 ? Double.NaN : hour.cloudCoverPercent;
            fallen[i] = hour.precipitationMm;
        }
        ZoomChartView.Series series = zoomSeries("Rain chance and cloud", "% · dashed: cloud · bars: rain in " + (s.imperial ? "inches" : "mm"),
                ChartData.points(times, rain, clouds, fallen), SKY, 100,
                v -> Math.round(v) + "%");
        series.floor = 0;
        series.ceiling = 100;
        series.extraName = "cloud";
        series.valueName = "rain chance";
        series.barText = this::rainAmount;
        series.barMin = 2;
        series.pastFooter = "Open-Meteo weather models, not station data · past years have no rain chance, only how much fell.";
        // The archive has no chance of rain: only cloud and the amount that fell.
        openZoomChart(series, start, end, weatherPast(), part -> {
            double[] none = new double[part.times.length];
            java.util.Arrays.fill(none, Double.NaN);
            return new ChartData(part.times, part.ends(), none, null, null, part.columns[ChartHistory.CLOUD],
                    part.columns[ChartHistory.RAIN]);
        });
    }

    private void openGeomagneticZoom(long start, long end) {
        GeomagneticForecast kp = s.forecast == null ? null : s.forecast.geomagnetic;
        if (kp == null || kp.blocks.isEmpty()) return;
        int n = kp.blocks.size();
        long[] times = new long[n], ends = new long[n];
        double[] values = new double[n];
        for (int i = 0; i < n; i++) {
            times[i] = kp.blocks.get(i).startMillis;
            ends[i] = times[i] + 3 * 3_600_000L;
            values[i] = kp.blocks.get(i).kp;
        }
        ZoomChartView.Series series = zoomSeries("Geomagnetic activity", "Kp index, 0 to 9 · 3-hour values",
                new ChartData(times, ends, values, null, null, null, null),
                PURPLE, 3, v -> String.format(Locale.US, "Kp %.1f", v));
        series.floor = 0;
        series.ceiling = 9;
        series.blocks = true;
        series.dayZone = java.time.ZoneOffset.UTC;
        series.minSpan = 24 * 3_600_000L;
        series.footer = "NOAA · values after now are a forecast.";
        series.pastFooter = "NOAA forecast · past years: GFZ Potsdam, CC BY 4.0.";
        openZoomChart(series, start, end, past(ChartHistory.Kind.KP, 0, 0), part -> pastRange(part, ChartHistory.VALUE, v -> v, null, null));
    }

    private void openSeaLevelZoom(long start, long end) {
        MarineForecast marine = s.forecast == null ? null : s.forecast.marine;
        if (marine == null) return;
        List<MarineForecast.Hour> hours = new ArrayList<>();
        for (MarineForecast.Hour hour : marine.hours) if (Double.isFinite(hour.seaLevelM)) hours.add(hour);
        long[] times = new long[hours.size()];
        double[] values = new double[times.length];
        double perMetre = s.imperial ? 3.28084 : 1;
        for (int i = 0; i < times.length; i++) {
            times[i] = hours.get(i).timeMillis;
            values[i] = hours.get(i).seaLevelM * perMetre;
        }
        // At least 0.2 m, as on the small chart, so a near-flat Baltic curve does not look like tides.
        ZoomChartView.Series series = zoomSeries("Sea level", "modelled · " + (s.imperial ? "ft" : "m"),
                ChartData.points(times, values, null, null), SKY,
                0.2 * perMetre, v -> seaLevel(v / perMetre));
        series.footer = "Not for navigation · check the official tide table";
        series.pastFooter = "Open-Meteo sea model · not for navigation, check the official tide table.";
        openZoomChart(series, start, end, past(ChartHistory.Kind.SEA, marine.latitude, marine.longitude),
                part -> pastRange(part, ChartHistory.VALUE, v -> v * perMetre, null, null));
    }

    /** Daily values: whole days in UTC, as the river model gives them. */
    private void openRiverZoom(RiverForecast river) {
        int n = river.days.size();
        if (n == 0) return;
        long day = 86_400_000L;
        long[] times = new long[n];
        double[] values = new double[n];
        for (int i = 0; i < n; i++) {
            times[i] = river.days.get(i).date.toEpochDay() * day;
            values[i] = river.days.get(i).discharge;
        }
        ZoomChartView.Series series = zoomSeries("River flow", String.format(Locale.US,
                "Largest river %.0f km away · m³/s · dashed: forecast", river.distanceKm),
                ChartData.points(times, values, null, null), SKY, 1,
                DesignScreens::discharge);
        series.zone = java.time.ZoneOffset.UTC;
        series.floor = 0;
        series.daily = true;
        series.maxGap = 3 * day;
        series.minSpan = 5 * day;
        series.footer = "GloFAS river model via Open-Meteo · not for lakes or small streams.";
        series.pastFooter = "Past years are modelled too (GloFAS via Open-Meteo), not measured in the river.";
        openZoomChart(series, times[0], times[n - 1], past(ChartHistory.Kind.RIVER, river.latitude, river.longitude),
                part -> pastRange(part, ChartHistory.VALUE, v -> v, null, null));
    }

    private ZoomChartView.Series zoomSeries(String title, String unit, ChartData data, int color,
                                            double minRange, java.util.function.DoubleFunction<String> valueText) {
        ZoomChartView.Series series = new ZoomChartView.Series();
        series.title = title;
        series.unit = unit;
        series.data = data;
        series.color = color;
        series.minRange = minRange;
        series.valueText = valueText;
        series.zone = weatherZone().toZoneId();
        return series;
    }

    private ChartHistory weatherPast() {
        return past(ChartHistory.Kind.WEATHER, s.forecast.latitude, s.forecast.longitude);
    }

    private ChartHistory past(ChartHistory.Kind kind, double latitude, double longitude) {
        java.time.ZoneId zone = weatherZone().toZoneId();
        return new ChartHistory(new java.io.File(a.getNoBackupFilesDir(), "chart-history"), kind, latitude, longitude, zone,
                java.time.LocalDate.now(kind == ChartHistory.Kind.WEATHER ? zone : java.time.ZoneOffset.UTC));
    }

    /** One value column of a loaded part in the chart's unit; daily parts also have the lowest and highest value. */
    private static ChartData pastRange(ChartHistory.Part part, int column, java.util.function.DoubleUnaryOperator unit,
                                       double[] extra, double[] bars) {
        return new ChartData(part.times, part.ends(), ChartData.convert(part.columns[column], unit),
                part.daily ? ChartData.convert(part.columns[column + 1], unit) : null,
                part.daily ? ChartData.convert(part.columns[column + 2], unit) : null, extra, bars);
    }

    /**
     * Full-screen chart: pinch to zoom in time, drag to move, tap for a value. The line under the title
     * says which hours are on screen and the lowest and highest value among them.
     */
    private void openZoomChart(ZoomChartView.Series series, long start, long end, ChartHistory history,
                               java.util.function.Function<ChartHistory.Part, ChartData> convert) {
        android.app.Dialog dialog = new android.app.Dialog(a, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        LinearLayout heading = row();
        heading.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text(series.title, 17, INK, true));
        titles.addView(text(series.unit, 11, MUTED, false));
        heading.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        heading.addView(iconButton(R.drawable.ic_nav_close, "Close chart", dialog::dismiss));
        root.addView(heading, gap(6));
        TextView window = text("", 12, INK, false), hint = text("", 12, MUTED, false);
        // Two lines kept free where the text can need them, so the chart does not jump while zooming.
        window.setLines(2);
        hint.setLines(2);
        hint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(window, gap(2));
        root.addView(hint, gap(6));
        ZoomChartView chart = new ZoomChartView(a, regular, series, start, end);
        TextView footer = text(series.footer, 11, MUTED, false);
        // What is said about earlier years while nothing is picked.
        String[] note = {"Zoom out for past years."};
        ZoomChartView.Listener update = c -> {
            double[] range = c.range(), extra = c.extraRange(), bars = c.barRange();
            String shown = zoomTime(series, c.viewStart(), c) + " – " + zoomTime(series, c.viewEnd(), c)
                    + (range == null ? "" : " · " + (series.valueName.isEmpty() ? "" : series.valueName + " ") + c.fromTo(range[0], range[1]))
                    + (extra == null ? "" : " · " + series.extraName + " " + c.fromTo(extra[0], extra[1]))
                    + (bars == null ? "" : " · up to " + series.barText.apply(bars[1]) + " per " + c.levelName())
                    + (c.detailed() ? "" : " · line: average of each " + c.levelName());
            window.setText(shown);
            String picked = c.picked();
            hint.setText(picked != null ? picked : "Pinch to zoom · drag to move · tap for a value\n" + note[0]);
            hint.setTextColor(picked != null ? INK : MUTED);
        };
        chart.setListener(update);
        loadPast(dialog, chart, series, history, convert, text -> {
            note[0] = text;
            footer.setText(series.pastFooter);
            update.changed(chart);
        });
        update.changed(chart);
        root.addView(chart, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout buttons = row();
        buttons.addView(button("ZOOM OUT", R.drawable.ic_minus, false, () -> chart.zoomBy(0.5)), weight());
        buttons.addView(button("ZOOM IN", R.drawable.ic_plus, false, () -> chart.zoomBy(2)), weight());
        buttons.addView(button("RESET", R.drawable.ic_refresh, false, chart::reset), weight());
        LinearLayout.LayoutParams buttonPlace = gap(4);
        buttonPlace.topMargin = dp(8);
        root.addView(buttons, buttonPlace);
        root.addView(footer);
        int pad = dp(12);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(pad + insets.getSystemWindowInsetLeft(), pad + insets.getSystemWindowInsetTop(),
                    pad + insets.getSystemWindowInsetRight(), pad + insets.getSystemWindowInsetBottom());
            return insets;
        });
        root.setPadding(pad, pad, pad, pad);
        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));
        }
        dialog.show();
        root.requestApplyInsets();
    }

    /** Loads earlier years, one part at a time, whenever the chart has reached its first value. */
    private void loadPast(android.app.Dialog dialog, ZoomChartView chart, ZoomChartView.Series series, ChartHistory history,
                          java.util.function.Function<ChartHistory.Part, ChartData> convert, java.util.function.Consumer<String> note) {
        ChartRequests requests = new ChartRequests();
        // The detailed values and, for hourly charts, the daily ones before them.
        ChartData[] known = {series.data, null};
        dialog.setOnDismissListener(d -> {
            if (requests.close()) new Thread(history::cancel, "chart-history-cancel").start();
        });
        long until = series.data.size() == 0 ? 0 : series.data.times[0];
        java.time.ZoneId days = series.dayZone == null ? series.zone : series.dayZone;
        chart.setPast(() -> {
            if (history.finished() || !requests.start(android.os.SystemClock.elapsedRealtime())) return;
            note.accept("Loading earlier years…");
            new Thread(() -> {
                ChartLevels levels = null;
                Exception problem = null;
                try {
                    ChartHistory.Part part = history.next(until);
                    if (part != null) {
                        ChartData data = convert.apply(part).trimmed();
                        if (part.daily && !series.daily) known[1] = ChartData.join(data, known[1]);
                        else known[0] = ChartData.join(data, known[0]);
                        levels = new ChartLevels(known[0], known[1], series.daily, days, series.extraHighest);
                    }
                } catch (java.io.IOException | RuntimeException error) {
                    problem = error;
                }
                ChartLevels ready = levels;
                Exception failure = problem;
                a.runOnUiThread(() -> {
                    requests.done(android.os.SystemClock.elapsedRealtime(), failure);
                    if (requests.closed()) return;
                    if (ready != null) chart.setLevels(ready);
                    long first = ready == null ? chart.firstTime() : ready.start();
                    String since = java.time.Instant.ofEpochMilli(first).atZone(days)
                            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US));
                    note.accept(failure instanceof ChartHistory.BusyException ? "The archive needs a pause. Zoom out again in a minute."
                            : failure != null ? "Earlier years did not load. Check the internet."
                            : "Values since " + since + (history.finished() ? ", nothing earlier." : ". Zoom out for earlier years."));
                });
            }, "chart-history").start();
        });
    }

    /** An edge of the window rounded to the hour, or to the day over a long time; with the year when it is not close to today. */
    private static String zoomTime(ZoomChartView.Series series, long time, ZoomChartView chart) {
        boolean days = series.daily || !chart.detailed();
        long unit = days ? 86_400_000L : 3_600_000L;
        boolean years = chart.viewEnd() - chart.viewStart() > 90 * 86_400_000L
                || Math.abs(System.currentTimeMillis() - time) > 90 * 86_400_000L;
        boolean months = days || years || chart.viewEnd() - chart.viewStart() > 20 * 86_400_000L;
        return java.time.Instant.ofEpochMilli(Math.round(time / (double) unit) * unit).atZone(series.zone)
                .format(java.time.format.DateTimeFormatter.ofPattern((days ? "d" : "EEE d") + (months ? " MMM" : "") + (years ? " yyyy" : "")
                        + (days ? "" : " HH:mm"), Locale.US));
    }

    /** Discharge of the largest nearby river: the last 30 days and the next week; nothing without one. */
    private void addRiverChart(LinearLayout body) {
        RiverForecast river = s.forecast == null ? null : s.forecast.river;
        if (river == null) return;
        section(body, "River flow", String.format(Locale.US, "Largest river %.0f km away · m³/s", river.distanceKm));
        RiverChart chart = new RiverChart(river);
        View shown = expandable(chart, "Open the river flow chart full size", () -> openRiverZoom(river));
        // The forecast ends in the top corner and the scale starts at 0, so the free place is below the line.
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) ((FrameLayout) shown).getChildAt(1).getLayoutParams();
        place.gravity = Gravity.BOTTOM | Gravity.END;
        place.bottomMargin = dp(23);
        chart.setOnClickListener(v -> showRiver());
        body.addView(shown, new LinearLayout.LayoutParams(-1, dp(96)));
        TextView summary = text(riverSummary(river), 12, INK, false);
        summary.setOnClickListener(v -> showRiver());
        body.addView(summary, gap(2));
        body.addView(text("Modelled for rivers, not lakes or small streams · tap for details", 11, MUTED, false), gap(10));
    }

    /** "Now 62 m³/s · falling 8% in 3 days · low for the last 30 days". */
    private String riverSummary(RiverForecast river) {
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        RiverForecast.Day now = river.on(today);
        if (now == null) return "No discharge for today in the saved data. Refresh to update.";
        StringBuilder text = new StringBuilder("Now ").append(discharge(now.discharge));
        double change = river.change(today, 3);
        if (Double.isFinite(change)) {
            if (Math.abs(change) < 0.05) text.append(" · steady over 3 days");
            else text.append(change > 0 ? " · rising " : " · falling ").append(Math.round(Math.abs(change) * 100)).append("% in 3 days");
        }
        double rank = river.rank(today, 30);
        if (Double.isFinite(rank)) {
            text.append(rank >= 0.8 ? " · high for the last 30 days" : rank <= 0.2 ? " · low for the last 30 days"
                    : " · usual for the last 30 days");
        }
        return text.toString();
    }

    private static String discharge(double cubicMetres) {
        return cubicMetres >= 10 ? Math.round(cubicMetres) + " m³/s" : String.format(Locale.US, "%.1f m³/s", cubicMetres);
    }

    private void showRiver() {
        RiverForecast river = s.forecast == null ? null : s.forecast.river;
        if (river == null) return;
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        StringBuilder body = new StringBuilder(riverSummary(river).replace(" · ", "\n"));
        RiverForecast.Day peak = null;
        for (RiverForecast.Day day : river.days) {
            if (day.date.isAfter(today) && (peak == null || day.discharge > peak.discharge)) peak = day;
        }
        if (peak != null) body.append("\nNext 7 days: highest ").append(discharge(peak.discharge)).append(" on ")
                .append(shortDate(peak.date.toString()));
        body.append(String.format(Locale.US, "\n\nGloFAS river model via the Open-Meteo Flood API, for the river cell "
                        + "carrying the most water in a grid of points up to about 15 km around the forecast location "
                        + "(this one is %.1f km away, so it may not be the water you fish).", river.distanceKm))
                .append(" The 5 km grid resolves sizeable rivers only: it says nothing about a lake or a small stream, and "
                        + "it is not an official flood warning.")
                .append("\n\nRising, murky water after rain and very low water both change where fish hold; "
                        + "the bite outlook uses river flow for Atlantic salmon only: a clear rise can add a point.");
        message("River flow", body.toString());
    }

    private final class RiverChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path past = new Path(), future = new Path();
        private final android.graphics.DashPathEffect dash = new android.graphics.DashPathEffect(new float[]{dp(4), dp(3)}, 0);
        private final RiverForecast river;
        private final LocalDate first, last, today = LocalDate.now(java.time.ZoneOffset.UTC);
        private final double high;

        RiverChart(RiverForecast river) {
            super(a);
            this.river = river;
            first = river.days.get(0).date;
            last = river.days.get(river.days.size() - 1).date;
            double max = 0;
            for (RiverForecast.Day day : river.days) max = Math.max(max, day.discharge);
            high = max <= 0 ? 1 : max * 1.1;
            setContentDescription("River discharge, " + riverSummary(river));
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(40), right = getWidth() - dp(8), top = dp(8), bottom = getHeight() - dp(20);
            paint.setTypeface(regular);
            paint.setTextSize(dp(11));
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeWidth(dp(0.5f));
            paint.setPathEffect(null);
            paint.setTextAlign(Paint.Align.RIGHT);
            for (int i = 0; i < 3; i++) {
                float y = top + (bottom - top) * i / 2;
                paint.setColor(LINE);
                canvas.drawLine(left, y, right, y, paint);
                paint.setColor(MUTED);
                double value = high * (2 - i) / 2;
                canvas.drawText(value >= 10 ? String.valueOf(Math.round(value)) : String.format(Locale.US, "%.1f", value),
                        left - dp(4), y + dp(3), paint);
            }
            long span = Math.max(1, last.toEpochDay() - first.toEpochDay());
            paint.setTextAlign(Paint.Align.CENTER);
            float todayX = left + (right - left) * (today.toEpochDay() - first.toEpochDay()) / span;
            paint.setColor(MUTED);
            canvas.drawText(shortDate(first.toString()), left + dp(18), getHeight() - dp(4), paint);
            canvas.drawText("Today", Math.max(left, Math.min(right - dp(16), todayX)), getHeight() - dp(4), paint);
            canvas.drawText(shortDate(last.toString()), right - dp(18), getHeight() - dp(4), paint);
            past.reset();
            future.reset();
            boolean pastStarted = false, futureStarted = false;
            float nowY = Float.NaN;
            for (RiverForecast.Day day : river.days) {
                float x = left + (right - left) * (day.date.toEpochDay() - first.toEpochDay()) / span;
                float y = bottom - (bottom - top) * (float) (day.discharge / high);
                if (!day.date.isAfter(today)) {
                    if (pastStarted) past.lineTo(x, y); else { past.moveTo(x, y); pastStarted = true; }
                }
                if (!day.date.isBefore(today)) {
                    if (futureStarted) future.lineTo(x, y); else { future.moveTo(x, y); futureStarted = true; }
                }
                if (day.date.equals(today)) nowY = y;
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(SKY);
            canvas.drawPath(past, paint);
            paint.setPathEffect(dash);
            canvas.drawPath(future, paint);
            paint.setPathEffect(null);
            if (Float.isFinite(nowY)) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(INK);
                canvas.drawCircle(todayX, nowY, dp(3.5f), paint);
            }
        }
    }

    /** Modelled sea level for today and tomorrow; nothing inland. */
    private void addSeaLevelChart(LinearLayout body) {
        if (s.forecast == null || s.forecast.marine == null || !s.forecast.marine.hasSeaLevel()) return;
        SeaLevelChart chart = new SeaLevelChart(s.forecast.marine);
        section(body, "Sea level", "Today and tomorrow · modelled · " + (s.imperial ? "ft" : "m"));
        View shown = chart.samples.isEmpty() ? chart : expandable(chart, "Open the sea level chart full size", () -> openSeaLevelZoom(chart.start, chart.end));
        chart.setOnClickListener(v -> showSea());
        body.addView(shown, new LinearLayout.LayoutParams(-1, dp(96)));
        String tides = nextTides();
        body.addView(text(tides.isEmpty() ? "No clear high or low water in the next 24 h." : tides, 12, INK, false), gap(2));
        body.addView(text("Not for navigation · check the official tide table", 11, MUTED, false), gap(10));
    }

    private final class SeaLevelChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path line = new Path();
        private final List<MarineForecast.Hour> samples = new ArrayList<>();
        private final long start, end, now = System.currentTimeMillis();
        private final String[] dates = new String[2];
        private final double low, high;

        SeaLevelChart(MarineForecast marine) {
            super(a);
            java.time.ZoneId zone = weatherZone().toZoneId();
            LocalDate today = LocalDate.now(zone);
            start = today.atStartOfDay(zone).toInstant().toEpochMilli();
            end = today.plusDays(dates.length).atStartOfDay(zone).toInstant().toEpochMilli();
            for (int i = 0; i < dates.length; i++) dates[i] = shortDate(today.plusDays(i).toString());
            double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
            for (MarineForecast.Hour hour : marine.hours) {
                if (hour.timeMillis < start || hour.timeMillis >= end || !Double.isFinite(hour.seaLevelM)) continue;
                samples.add(hour);
                min = Math.min(min, hour.seaLevelM);
                max = Math.max(max, hour.seaLevelM);
            }
            // At least a 0.2 m span so a near-flat Baltic curve is not blown up into fake tides.
            double middle = (min + max) / 2, half = Math.max(0.1, (max - min) / 2 * 1.1);
            low = samples.isEmpty() ? Double.NaN : middle - half;
            high = samples.isEmpty() ? Double.NaN : middle + half;
            setContentDescription(samples.isEmpty() ? "No sea level data" : "Modelled sea level today and tomorrow, from "
                    + seaLevel(min) + " to " + seaLevel(max) + ". " + nextTides());
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(40), right = getWidth() - dp(8), top = dp(8), bottom = getHeight() - dp(20);
            paint.setTypeface(regular);
            paint.setTextSize(dp(11));
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeWidth(dp(0.5f));
            paint.setTextAlign(Paint.Align.RIGHT);
            for (int i = 0; i < 3; i++) {
                float y = top + (bottom - top) * i / 2;
                paint.setColor(LINE);
                canvas.drawLine(left, y, right, y, paint);
                if (Double.isFinite(low)) {
                    paint.setColor(MUTED);
                    canvas.drawText(seaLevel(high - (high - low) * i / 2), left - dp(4), y + dp(3), paint);
                }
            }
            float span = end - start;
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < dates.length; i++) {
                float dayLeft = left + (right - left) * i / dates.length;
                if (i > 0) {
                    paint.setColor(LINE);
                    canvas.drawLine(dayLeft, top, dayLeft, bottom, paint);
                }
                paint.setColor(MUTED);
                canvas.drawText(dates[i], dayLeft + (right - left) / dates.length / 2, getHeight() - dp(4), paint);
            }
            if (samples.isEmpty()) return;
            line.reset();
            MarineForecast.Hour previous = null;
            float nowX = Float.NaN, nowY = Float.NaN;
            for (MarineForecast.Hour hour : samples) {
                float x = left + (right - left) * ((hour.timeMillis - start) / span);
                float y = bottom - (bottom - top) * (float) ((hour.seaLevelM - low) / (high - low));
                if (previous == null || hour.timeMillis - previous.timeMillis > 3_600_000L) line.moveTo(x, y);
                else line.lineTo(x, y);
                if (hour.timeMillis <= now && now < hour.timeMillis + 3_600_000L) { nowX = x; nowY = y; }
                previous = hour;
            }
            paint.setColor(SKY);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            canvas.drawPath(line, paint);
            if (Float.isFinite(nowX)) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(INK);
                canvas.drawCircle(nowX, nowY, dp(3.5f), paint);
            }
        }
    }

    /**
     * A time series over whole days: a filled line, an optional dashed second line on the same axis, day labels
     * and a dot at the current time. Axis bounds and step are fixed when finite, otherwise rounded around the data.
     */
    private final class SeriesChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path line = new Path(), fill = new Path(), second = new Path();
        private final android.graphics.DashPathEffect dash = new android.graphics.DashPathEffect(new float[]{dp(4), dp(3)}, 0);
        private final long[] times;
        private final double[] values, extra;
        private final int color;
        private final long start, end, maxGap, now = System.currentTimeMillis();
        private final String[] dates;
        private final double low, high, step;

        SeriesChart(long[] times, double[] values, double[] extra, int color, long start, long end,
                    double fixedLow, double fixedHigh, double axisStep, int maxGapHours, String description) {
            super(a);
            this.times = times;
            this.values = values;
            this.extra = extra;
            this.color = color;
            this.start = start;
            this.end = end;
            this.maxGap = maxGapHours * 3_600_000L;
            int days = (int) Math.max(1, Math.round((end - start) / 86_400_000.0));
            dates = new String[days];
            java.time.ZoneId zone = weatherZone().toZoneId();
            LocalDate first = java.time.Instant.ofEpochMilli(start).atZone(zone).toLocalDate();
            for (int i = 0; i < days; i++) dates[i] = shortDate(first.plusDays(i).toString());
            double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
            for (double[] series : new double[][]{values, extra}) {
                if (series == null) continue;
                for (double value : series) if (Double.isFinite(value)) { min = Math.min(min, value); max = Math.max(max, value); }
            }
            if (!Double.isFinite(min)) {
                low = high = step = Double.NaN;
            } else {
                double from = Double.isFinite(fixedLow) ? fixedLow : min, to = Double.isFinite(fixedHigh) ? fixedHigh : max;
                double rough = Math.max((to - from) / 2, 1e-9), magnitude = Math.pow(10, Math.floor(Math.log10(rough)));
                double nice = rough / magnitude <= 1 ? 1 : rough / magnitude <= 2 ? 2 : rough / magnitude <= 5 ? 5 : 10;
                double unit = Double.isFinite(axisStep) ? axisStep : Math.max(1, nice * magnitude);
                step = unit;
                low = Double.isFinite(fixedLow) ? fixedLow : Math.floor(min / unit) * unit;
                double top = Double.isFinite(fixedHigh) ? fixedHigh : Math.ceil(max / unit) * unit;
                high = top > low ? top : low + unit;
            }
            setContentDescription(description);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(32), right = getWidth() - dp(8), top = dp(8), bottom = getHeight() - dp(20);
            paint.setTypeface(regular);
            paint.setTextSize(dp(11));
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeWidth(dp(0.5f));
            paint.setPathEffect(null);
            paint.setTextAlign(Paint.Align.RIGHT);
            if (Double.isFinite(low)) {
                int lines = (int) Math.round((high - low) / step);
                double labelStep = lines > 4 ? (high - low) / 2 : step;
                for (double value = low; value <= high + 1e-9; value += labelStep) {
                    float y = bottom - (bottom - top) * (float) ((value - low) / (high - low));
                    paint.setColor(LINE);
                    canvas.drawLine(left, y, right, y, paint);
                    paint.setColor(MUTED);
                    canvas.drawText(Math.abs(value - Math.round(value)) < 1e-6 ? String.valueOf(Math.round(value))
                            : String.format(Locale.US, "%.1f", value), left - dp(5), y + dp(3), paint);
                }
            }
            float span = end - start;
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < dates.length; i++) {
                float dayLeft = left + (right - left) * i / dates.length;
                if (i > 0) {
                    paint.setColor(LINE);
                    canvas.drawLine(dayLeft, top, dayLeft, bottom, paint);
                }
                paint.setColor(MUTED);
                canvas.drawText(dates[i], dayLeft + (right - left) / dates.length / 2, getHeight() - dp(4), paint);
            }
            if (!Double.isFinite(low)) {
                canvas.drawText("No data", (left + right) / 2, (top + bottom) / 2, paint);
                return;
            }
            line.reset();
            fill.reset();
            second.reset();
            float nowX = Float.NaN, nowY = Float.NaN, runStart = Float.NaN, lastX = Float.NaN;
            long previous = Long.MIN_VALUE;
            long previousExtra = Long.MIN_VALUE;
            for (int i = 0; i < times.length; i++) {
                float x = left + (right - left) * ((times[i] - start) / span);
                if (extra != null && Double.isFinite(extra[i])) {
                    float y = y(extra[i], top, bottom);
                    if (previousExtra == Long.MIN_VALUE || times[i] - previousExtra > maxGap) second.moveTo(x, y);
                    else second.lineTo(x, y);
                    previousExtra = times[i];
                }
                if (!Double.isFinite(values[i])) continue;
                float y = y(values[i], top, bottom);
                if (previous == Long.MIN_VALUE || times[i] - previous > maxGap) {
                    if (Float.isFinite(runStart)) { fill.lineTo(lastX, bottom); fill.lineTo(runStart, bottom); fill.close(); }
                    line.moveTo(x, y);
                    fill.moveTo(x, y);
                    runStart = x;
                } else {
                    line.lineTo(x, y);
                    fill.lineTo(x, y);
                }
                lastX = x;
                long next = i + 1 < times.length ? times[i + 1] : times[i] + 3_600_000L;
                if (times[i] <= now && now < Math.max(next, times[i] + 1)) { nowX = x; nowY = y; }
                previous = times[i];
            }
            if (Float.isFinite(runStart)) { fill.lineTo(lastX, bottom); fill.lineTo(runStart, bottom); fill.close(); }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(46, Color.red(color), Color.green(color), Color.blue(color)));
            canvas.drawPath(fill, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(color);
            canvas.drawPath(line, paint);
            if (extra != null) {
                paint.setColor(MUTED);
                paint.setPathEffect(dash);
                canvas.drawPath(second, paint);
                paint.setPathEffect(null);
            }
            if (Float.isFinite(nowX)) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(INK);
                canvas.drawCircle(nowX, nowY, dp(3.5f), paint);
            }
        }

        private float y(double value, float top, float bottom) {
            double clamped = Math.max(low, Math.min(high, value));
            return bottom - (bottom - top) * (float) ((clamped - low) / (high - low));
        }
    }

    private final class PressureChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path line = new Path();
        private final List<ForecastHour> samples;
        private final long start, end, now = System.currentTimeMillis();
        private final String[] dates = new String[5];
        private final PressureUnit unit = pressureUnit();
        /** Axis bounds in the display unit. */
        private final double low, high;
        final String summary;

        PressureChart() {
            super(a);
            java.time.ZoneId zone = weatherZone().toZoneId();
            LocalDate today = LocalDate.now(zone);
            start = today.atStartOfDay(zone).toInstant().toEpochMilli();
            end = today.plusDays(dates.length).atStartOfDay(zone).toInstant().toEpochMilli();
            for (int i = 0; i < dates.length; i++) dates[i] = shortDate(today.plusDays(i).toString());
            samples = PressureTrend.samples(s.forecast == null ? null : s.forecast.hours, start, end);
            double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
            for (ForecastHour hour : samples) {
                min = Math.min(min, hour.pressureHpa);
                max = Math.max(max, hour.pressureHpa);
            }
            double[] range = samples.isEmpty() ? null
                    : PressureUnit.axisRange(unit.fromHpa(min), unit.fromHpa(max), unit.axisStep);
            low = range == null ? Double.NaN : range[0];
            high = range == null ? Double.NaN : range[1];
            summary = describe(min, max);
            setContentDescription(samples.isEmpty() ? summary : "Sea-level pressure, next 5 days. " + summary
                    + ". Range " + pressure(min) + " to " + pressure(max));
        }

        private String describe(double min, double max) {
            if (s.forecast == null) return "Load the forecast to see pressure.";
            if (samples.isEmpty()) return "No hourly pressure in the saved forecast. Refresh to load it.";
            List<ForecastHour> hours = s.forecast.hours;
            ForecastHour current = PressureTrend.current(hours, now);
            double change = PressureTrend.change24h(hours, now);
            PressureTrend.Tendency tendency = PressureTrend.tendency(change);
            StringBuilder text = new StringBuilder();
            if (current != null) text.append("Now ").append(pressure(current.pressureHpa));
            if (tendency != null) {
                if (text.length() > 0) text.append(" · ");
                text.append(tendency.label);
                if (tendency != PressureTrend.Tendency.STEADY) text.append(" ").append(pressureDelta(change));
                text.append(" in 24 h");
            }
            if (text.length() == 0) text.append("Range ").append(pressure(min)).append(" to ").append(pressure(max));
            return text.toString();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(unit == PressureUnit.INHG ? 34 : 32), right = getWidth() - dp(8), top = dp(8), bottom = getHeight() - dp(20);
            paint.setTypeface(regular);
            paint.setTextSize(dp(11));
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeWidth(dp(0.5f));
            paint.setTextAlign(Paint.Align.RIGHT);
            for (int i = 0; i < 3; i++) {
                float y = top + (bottom - top) * i / 2;
                paint.setColor(LINE);
                canvas.drawLine(left, y, right, y, paint);
                if (Double.isFinite(low)) {
                    paint.setColor(MUTED);
                    canvas.drawText(unit.axisLabel(high - (high - low) * i / 2), left - dp(5), y + dp(3), paint);
                }
            }
            float span = end - start;
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < dates.length; i++) {
                float dayLeft = left + (right - left) * i / dates.length;
                if (i > 0) {
                    paint.setColor(LINE);
                    canvas.drawLine(dayLeft, top, dayLeft, bottom, paint);
                }
                paint.setColor(MUTED);
                canvas.drawText(dates[i], dayLeft + (right - left) / dates.length / 2, getHeight() - dp(4), paint);
            }
            if (!Double.isFinite(low)) {
                canvas.drawText("No pressure data", (left + right) / 2, (top + bottom) / 2, paint);
                return;
            }
            line.reset();
            ForecastHour previous = null;
            float nowX = Float.NaN, nowY = Float.NaN;
            for (ForecastHour hour : samples) {
                float x = left + (right - left) * ((hour.timeMillis - start) / span);
                float y = bottom - (bottom - top) * (float) ((unit.fromHpa(hour.pressureHpa) - low) / (high - low));
                if (previous == null || hour.timeMillis - previous.timeMillis > 3_600_000L) line.moveTo(x, y);
                else line.lineTo(x, y);
                if (hour.timeMillis <= now && now < hour.timeMillis + 3_600_000L) { nowX = x; nowY = y; }
                previous = hour;
            }
            paint.setColor(AMBER);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            canvas.drawPath(line, paint);
            if (Float.isFinite(nowX)) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(SKY);
                canvas.drawCircle(nowX, nowY, dp(3.5f), paint);
            }
        }
    }

    private final class WindChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path line = new Path();
        private final Path gustLine = new Path();
        private final android.graphics.DashPathEffect dash = new android.graphics.DashPathEffect(new float[]{dp(4), dp(3)}, 0);
        private final double[] speeds = new double[5];
        private final double[] gusts = new double[speeds.length];
        private final String[] dates = new String[speeds.length];
        private final double axisMax;
        private final boolean hasGusts;

        WindChart(List<ForecastDay> days) {
            super(a);
            LocalDate today = LocalDate.now(weatherZone().toZoneId());
            Map<String, ForecastDay> byDate = new HashMap<>();
            for (ForecastDay day : days) byDate.put(day.date, day);
            StringBuilder description = new StringBuilder("Daily maximum wind");
            double max = -1;
            boolean anyGust = false;
            for (int i = 0; i < speeds.length; i++) {
                String isoDate = today.plusDays(i).toString();
                dates[i] = shortDate(isoDate);
                ForecastDay day = byDate.get(isoDate);
                double kmh = day == null ? Double.NaN : day.maxWindSpeedKmh;
                speeds[i] = Double.isFinite(kmh) && kmh >= 0 ? displayWind(kmh) : Double.NaN;
                double gust = day == null ? Double.NaN : day.maxWindGustKmh;
                gusts[i] = Double.isFinite(gust) && Double.isFinite(speeds[i]) ? displayWind(gust) : Double.NaN;
                if (Double.isFinite(speeds[i])) max = Math.max(max, speeds[i]);
                if (Double.isFinite(gusts[i])) { max = Math.max(max, gusts[i]); anyGust = true; }
                description.append(", ").append(dates[i]).append(" ")
                        .append(Double.isFinite(speeds[i]) ? windSpeed(kmh) : "unavailable");
                if (Double.isFinite(gusts[i])) description.append(" gusts ").append(windSpeed(gust));
            }
            hasGusts = anyGust;
            axisMax = max < 0 ? Double.NaN : windUnit().axisMax(max);
            setContentDescription(Double.isFinite(axisMax) ? description.toString() : a.getString(R.string.forecast_wind_empty));
        }

        private View dailyValues() {
            LinearLayout values = row();
            for (int i = 0; i < speeds.length; i++) {
                String value = Double.isFinite(speeds[i]) ? Math.round(speeds[i]) + " " + windUnit().symbol : "—";
                String gust = Double.isFinite(gusts[i]) ? " / " + Math.round(gusts[i]) : "";
                TextView label = text(Double.isFinite(speeds[i]) ? Math.round(speeds[i]) + gust : value, 12, INK, false);
                label.setGravity(Gravity.CENTER);
                label.setContentDescription(dates[i] + ", maximum wind " + value
                        + (gust.isEmpty() ? "" : ", gusts " + Math.round(gusts[i]) + " " + windUnit().symbol));
                values.addView(label, weight());
            }
            return values;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(26), right = getWidth() - dp(8), top = dp(8), bottom = getHeight() - dp(20);
            paint.setTypeface(regular);
            paint.setTextSize(dp(11));
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeWidth(dp(0.5f));
            paint.setTextAlign(Paint.Align.RIGHT);
            for (int i = 0; i < 3; i++) {
                float y = top + (bottom - top) * i / 2;
                paint.setColor(LINE);
                canvas.drawLine(left, y, right, y, paint);
                if (Double.isFinite(axisMax)) {
                    paint.setColor(MUTED);
                    canvas.drawText(String.valueOf(Math.round(axisMax * (2 - i) / 2)), left - dp(5), y + dp(3), paint);
                }
            }
            paint.setColor(MUTED);
            paint.setTextAlign(Paint.Align.CENTER);
            if (!Double.isFinite(axisMax)) {
                canvas.drawText(a.getString(R.string.forecast_wind_empty), (left + right) / 2, (top + bottom) / 2, paint);
                return;
            }
            line.reset();
            gustLine.reset();
            for (int i = 0; i < speeds.length; i++) {
                float x = left + (right - left) * i / (speeds.length - 1);
                if (Double.isFinite(gusts[i])) {
                    float gy = bottom - (bottom - top) * (float) (gusts[i] / axisMax);
                    if (i == 0 || !Double.isFinite(gusts[i - 1])) gustLine.moveTo(x, gy);
                    else gustLine.lineTo(x, gy);
                }
                float halfLabel = paint.measureText(dates[i]) / 2;
                paint.setColor(MUTED);
                canvas.drawText(dates[i], Math.min(x, getWidth() - halfLabel), getHeight() - dp(4), paint);
                if (!Double.isFinite(speeds[i])) continue;
                float y = bottom - (bottom - top) * (float) (speeds[i] / axisMax);
                if (i == 0 || !Double.isFinite(speeds[i - 1])) line.moveTo(x, y);
                else line.lineTo(x, y);
                paint.setColor(Color.rgb(24, 225, 196));
                canvas.drawCircle(x, y, dp(2), paint);
            }
            paint.setColor(Color.rgb(24, 225, 196));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            canvas.drawPath(line, paint);
            if (hasGusts) {
                paint.setColor(AMBER);
                paint.setStrokeWidth(dp(1.2f));
                paint.setPathEffect(dash);
                canvas.drawPath(gustLine, paint);
                paint.setPathEffect(null);
            }
        }
    }
    private String pointCoordinates(SavedPoint point) {
        return point != null && point.hasLocation() ? String.format(Locale.US,"%.5f, %.5f",point.latitude,point.longitude) : a.getString(R.string.data_no_location);
    }

}
