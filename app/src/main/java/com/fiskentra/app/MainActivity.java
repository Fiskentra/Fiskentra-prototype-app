package com.fiskentra.app;

import android.Manifest;
import android.app.Activity;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.fiskentra.app.ui.Palette;
import com.fiskentra.app.backend.SupabaseConnection;
import com.fiskentra.app.backend.SupabaseAuthManager;
import com.fiskentra.app.backend.SupabaseConfig;
import com.fiskentra.app.backend.PointSyncQueue;
import com.fiskentra.app.backend.CloudDataPolicy;
import com.fiskentra.app.backend.AccountBackupManager;
import com.fiskentra.app.data.FishingDayStore;
import com.fiskentra.app.data.MapHazardStore;
import com.fiskentra.app.data.PointStore;
import com.fiskentra.app.data.TrackStore;
import com.fiskentra.app.data.UserPreferences;
import com.fiskentra.app.export.GpxExporter;
import com.fiskentra.app.flic.FiskentraFlic2Manager;
import com.fiskentra.app.location.FiskentraLocationManager;
import com.fiskentra.app.location.HazardAlerts;
import com.fiskentra.app.model.FishingDay;
import com.fiskentra.app.model.FieldAccessPolicy;
import com.fiskentra.app.model.CatchDetails;
import com.fiskentra.app.model.ForecastDay;
import com.fiskentra.app.model.SavedPoint;
import com.fiskentra.app.model.TripBiteScores;
import com.fiskentra.app.model.WeatherForecast;
import com.fiskentra.app.model.WeatherSnapshot;
import com.fiskentra.app.service.FiskentraFlicService;
import com.fiskentra.app.ui.MapTilerMapView;
import com.fiskentra.app.ui.BoatMapPanel;
import com.fiskentra.app.location.ConnectionAlerts;
import com.fiskentra.app.ui.DesignScreens;
import com.fiskentra.app.ui.SwipeSwitchLayout;
import com.fiskentra.app.weather.FishingAdvisor;
import com.fiskentra.app.weather.CatchOutlook;
import com.fiskentra.app.weather.TripOutlook;
import com.fiskentra.app.weather.PastWeather;
import com.fiskentra.app.weather.WeatherClient;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

public final class MainActivity extends ComponentActivity implements
        FiskentraLocationManager.Listener, FiskentraFlic2Manager.Listener {

    private static final int REQUEST_PERMISSIONS = 1001;
    private static final int REQUEST_CATCH_PHOTO = 1002;
    private static final int REQUEST_CREATE_GPX = 1003;
    private static final int REQUEST_HAZARD_PERMISSIONS = 1004;
    private static final int REQUEST_WEATHER_LOCATION = 1005;
    private static final int REQUEST_IMPORT_GPX = 1006;
    private static final int REQUEST_ENABLE_BLUETOOTH = 1007;
    private static final int BG = Palette.BACKGROUND;
    private static final int SURFACE = Palette.PANEL;
    private static final int SURFACE_2 = Palette.SURFACE;
    private static final int BORDER = Palette.LINE;
    private static final int TEXT = Palette.INK;
    private static final int MUTED = Palette.MUTED;
    private static final int ACCENT = Palette.ACCENT;
    private static final int SUCCESS = Palette.ACCENT;
    private static final int WARNING = Color.rgb(255, 176, 0);
    private static final int DANGER = Color.rgb(255, 69, 58);
    private static final String SYNC_PREFS = PointSyncQueue.PREFS;
    private static final String SYNC_SYNCING = PointSyncQueue.STATE_SYNCING;
    private static final String SYNC_SYNCED = PointSyncQueue.STATE_SYNCED;
    private static final String SYNC_FAILED = PointSyncQueue.STATE_FAILED;
    private static final String SYNC_DELETING = PointSyncQueue.STATE_DELETING;
    private static final String SYNC_DELETE_FAILED = PointSyncQueue.STATE_DELETE_FAILED;
    private static final String POINT_TYPE_CATCH = "Catch";
    private static final String POINT_TYPE_WAYPOINT = "Waypoint";
    private static final String POINT_TYPE_TACKLE_CHANGE = "Tackle change";
    private static final String WEATHER_PREFS = "fiskentra_weather_preferences";
    private static final String WEATHER_SPECIES = "selected_species";
    private static final String MAP_PREFS = "fiskentra_map_preferences";
    private static final String MAP_STYLE = "selected_map_style";

    private FrameLayout content;
    private OnBackPressedCallback appBackCallback;
    private DesignScreens design;
    private LinearLayout nav;
    private PointStore pointStore;
    private FishingDayStore fishingDayStore;
    private TrackStore trackStore;
    private FiskentraLocationManager locationManager;
    private HazardAlerts hazardAlerts;
    private boolean hazardPermissionsRequested;
    private boolean fieldLocationEnabled;
    private FiskentraFlic2Manager flicManager;
    private SupabaseConnection supabaseConnection;
    private SupabaseAuthManager authManager;
    private PointSyncQueue syncQueue;
    private AccountBackupManager backupManager;
    private final AccountBackupManager.Observer backupObserver = () -> runOnUiThread(() -> {
        if (!this.destroyed && ("saved".equals(this.screen) || "device".equals(this.screen) || "profile".equals(this.screen) || "beta".equals(this.screen))) render(this.screen);
    });
    private WeatherClient weatherClient;
    private com.fiskentra.app.debug.MapFrameProfiler mapFrameProfiler;
    private String debugMapDataset="off";
    private SharedPreferences syncPrefs;
    private SharedPreferences weatherPrefs;
    private SharedPreferences mapPrefs;
    private UserPreferences userPreferences;
    private Location lastLocation;
    private String screen = "map";
    private String bleStatus = "No device connected";
    private String connectedDevice = "";
    private boolean flicConnected = false;
    private boolean cloudConnected = false;
    private String cloudStatus = "Local beta · cloud transfer off";
    private String cloudSyncStatus = "Saved on this phone · no cloud backup";
    private TextView deviceStatusText;
    private TextView buttonEventText;
    private String lastButtonEvent = "No button event yet";
    private long selectedMapPointId = -1L;
    private long selectedLogDateMillis;
    private FishingDay designSummaryDay;
    private long calendarMonthMillis;
    private MapTilerMapView activeMapView;
    private BoatMapPanel fieldPanel;
    private Location offlineMapCenter;
    private ConnectionAlerts connectionAlerts;
    private final android.os.Handler fieldHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable fieldTick = new Runnable() {
        @Override public void run() {
            boolean enabled = locationManager.isEnabled();
            if (fieldLocationEnabled != enabled) {
                fieldLocationEnabled = enabled;
                if (enabled && hazardAlerts.isMonitoringNeeded()) ensureBackgroundService();
                else if (!enabled) stopBackgroundServiceIfIdle();
            }
            updateField();
            if (isForecastScreen(screen)) updateVisibleForecast();
            fieldHandler.postDelayed(this, 3000);
        }
    };
    private void updateField() {
        if (locationManager == null || flicManager == null) return;
        boolean fresh = locationManager.hasPermission() && locationManager.isEnabled()
                && FiskentraLocationManager.isFresh(lastLocation);
        if (connectionAlerts == null) connectionAlerts = ConnectionAlerts.get(this);
        String signals = FiskentraFlicService.isRunning() ? connectionAlerts.describe(fresh, flicConnected, flicManager.pairedButtonCount() > 0)
                : connectionAlerts.update(fresh, flicConnected, flicManager.pairedButtonCount() > 0);
        if (fieldPanel != null) { fieldPanel.setFlicState(flicManager.connectionState()); fieldPanel.setFlicBattery(flicManager.batteryPercent()); fieldPanel.update(lastLocation, signals); }
    }
    private final Runnable flicAsleep = this::flicDidNotAnswer;
    private void flicDidNotAnswer() {
        if (resumedForTests && "map".equals(screen) && flicManager.bluetoothOn()
                && flicManager.connectionState() == com.fiskentra.app.model.FlicConnectionPolicy.State.DISCONNECTED) {
            updateField();
            Toast.makeText(this, R.string.flic_asleep, Toast.LENGTH_LONG).show();
        }
    }
    /** The red Bluetooth icon of the map: removes whatever stands between the app and the button. */
    @android.annotation.SuppressLint("MissingPermission") // hasPermissions() is checked first.
    private void reconnectFlicButton() {
        if (flicManager.pairedButtonCount() == 0) {
            new AlertDialog.Builder(this).setTitle(R.string.flic_none_title).setMessage(R.string.flic_none_message)
                    .setNegativeButton(R.string.map_cancel, null)
                    .setPositiveButton(R.string.flic_none_open, (dialog, which) -> render("device")).show();
        } else if (!flicManager.hasPermissions()) {
            requestNeededPermissions(); // The answer starts the connection.
        } else if (!flicManager.bluetoothOn()) {
            startActivityForResult(new Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE), REQUEST_ENABLE_BLUETOOTH);
        } else {
            flicManager.reconnect();
            updateField();
            Toast.makeText(this, R.string.flic_reconnecting, Toast.LENGTH_SHORT).show();
            fieldHandler.removeCallbacks(flicAsleep);
            fieldHandler.postDelayed(flicAsleep, com.fiskentra.app.model.FlicConnectionPolicy.ATTEMPT_MS + 500);
        }
    }
    private View fieldMapScreen() {
        SharedPreferences fieldPrefs = getSharedPreferences("field_map", MODE_PRIVATE);
        if (!fieldPrefs.getBoolean("blue_map_design", false)) {
            SharedPreferences.Editor editor = fieldPrefs.edit().putBoolean("blue_map_design", true);
            if (!fieldPrefs.contains("style")) {
                editor.putString("style", MapTilerMapView.STYLE_HYBRID);
            }
            editor.apply();
        }
        fieldPanel = new BoatMapPanel(this, selectedMapPoint(), new BoatMapPanel.Actions() {
            @Override public void saved(SavedPoint point) {
                syncPoint(point);
                // Also called after a change of appearance: an older point must not get the weather of today.
                if (PastWeather.justSaved(point, System.currentTimeMillis())) try { enrichWeatherThenSync(point); }
                catch (RuntimeException ignored) { /* The point itself is already saved. */ }
                fillCatchBiteScores();
            }
            @Override public void sync(SavedPoint point) { if (syncQueue.transferEnabled()) syncPoint(point); else syncPendingPoints(); }
            @Override public void details(SavedPoint point) { showPointDetails(point); }
            @Override public void editDetails(SavedPoint point) { showCatchDetailsDialog(point); }
            @Override public void delete(SavedPoint point) { deletePoint(point); }
            @Override public void setLocation(SavedPoint point) { setPointLocation(point); }
            @Override public void requestLocation() { requestNeededPermissions(); locationManager.start(); }
            @Override public void reconnectFlic() { reconnectFlicButton(); }
            @Override public void toggleTrip() {
                if (trackStore.isActive()) finishActiveTrip();
                else if (!locationManager.hasPermission()) requestNeededPermissions();
                else { startPlannedTrip(); render("map"); }
            }
            @Override public void history() { render("log"); }
            @Override public void forecast() { render("home"); }
            @Override public void offline() {
                org.maplibre.android.geometry.LatLng center = fieldPanel.map().center();
                if (center != null) { offlineMapCenter = new Location("map"); offlineMapCenter.setLatitude(center.getLatitude()); offlineMapCenter.setLongitude(center.getLongitude()); }
                selectedMapStyle = fieldPanel.map().getBaseStyle();
                mapPrefs.edit().putString(MAP_STYLE, selectedMapStyle).apply();
                render("offlineMaps");
            }
            @Override public void export() { exportGpx(); }
            @Override public void navigationChanged() { ensureBackgroundService(); stopBackgroundServiceIfIdle(); }
            @Override public void hazardsChanged() { updateHazardMonitoring(); }
            @Override public void importGpx() { chooseGpxFile(); }
        });
        fieldPanel.refreshImportedRoutes(0L);
        activeMapView = fieldPanel.map();
        if(BuildConfig.DEBUG&&!"off".equals(debugMapDataset))fieldPanel.setDebugDataset(debugMapDataset);
        updateField();
        SwipeSwitchLayout swipe = new SwipeSwitchLayout(this);
        swipe.configure(true, new SwipeSwitchLayout.Listener() {
            @Override public void onSwipeLeft() { render("home"); }
            @Override public void onSwipeRight() { render("home"); }
        });
        swipe.addView(fieldPanel, new FrameLayout.LayoutParams(-1, -1));
        return swipe;
    }
    private boolean showingWeatherPage;
    private boolean forecastLoading;
    private boolean forecastRestored;
    private boolean forecastOnline;
    private boolean forecastHasLocation;
    private long forecastDisplayHour;
    private long lastForecastAttempt;
    private Location forecastRequestLocation;
    private WeatherForecast weatherForecast;
    private String forecastStatus = "";
    private String selectedSpecies = FishingAdvisor.SPECIES[0];
    private boolean redrawAfterFishPicker;
    private String selectedMapStyle = MapTilerMapView.STYLE_OUTDOOR;
    private boolean authBusy;
    private String authStatus = "Local mode · sign in is optional";
    private boolean authStatusError;
    private String authFormMode = "landing";
    private String authEmailDraft = "";
    private String authNameDraft = "";
    private int onboardingStep;
    private boolean onboardingReplay;
    private int flicSetupStep;
    private boolean flicSingleTested;
    private boolean flicDoubleTested;
    private boolean flicHoldTested;
    private boolean resumedForTests;
    private long pendingCatchPhotoPointId = -1L;
    private String pendingGpxDocument;
    private volatile boolean destroyed;
    private final PointSyncQueue.Observer syncObserver = (pointId, state, message, pending) -> {
        if (destroyed) return;
        runOnUiThread(() -> {
            if (destroyed) return;
            if (CloudDataPolicy.accountSyncAvailable()) {
                cloudSyncStatus = message == null || message.isEmpty() ? syncQueue.accountStatus() : message;
            } else if (CloudDataPolicy.isLocalOnlyBeta()) {
                cloudSyncStatus = "deleted_local".equals(state) ? message : getString(R.string.data_local_beta);
            } else if (PointSyncQueue.STATE_SYNCED.equals(state)) {
                cloudSyncStatus = pending == 0
                        ? getString(R.string.data_no_cloud_operations)
                        : "Point synced · " + pending + " still queued";
            } else if (PointSyncQueue.STATE_SYNCING.equals(state)) {
                cloudSyncStatus = "Automatic sync in progress…";
            } else if (PointSyncQueue.STATE_FAILED.equals(state)) {
                cloudSyncStatus = "Saved locally · automatic retry queued";
            } else if (pointId < 0L && pending == 0) {
                cloudSyncStatus = getString(R.string.data_no_cloud_operations);
            }
            if ("home".equals(screen) || "saved".equals(screen) || "device".equals(screen)
                    || "beta".equals(screen)) {
                render(screen);
            }
        });
    };

    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(AppLanguage.english(base));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appBackCallback = new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { handleBackNavigation(); }
        };
        getOnBackPressedDispatcher().addCallback(this, appBackCallback);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);

        pointStore = new PointStore(this);
        fishingDayStore = new FishingDayStore(this);
        trackStore = new TrackStore(this);
        locationManager = new FiskentraLocationManager(this, this);
        hazardAlerts = HazardAlerts.get(this);
        supabaseConnection = new SupabaseConnection();
        authManager = ((FiskentraApplication) getApplication()).getAuthManager();
        syncQueue = PointSyncQueue.get(this);
        backupManager = AccountBackupManager.get(this);
        weatherClient = new WeatherClient(this);
        syncPrefs = getSharedPreferences(SYNC_PREFS, MODE_PRIVATE);
        weatherPrefs = getSharedPreferences(WEATHER_PREFS, MODE_PRIVATE);
        mapPrefs = getSharedPreferences(MAP_PREFS, MODE_PRIVATE);
        userPreferences = new UserPreferences(this);
        flicManager = ((FiskentraApplication) getApplication()).getFlicManager();

        selectedSpecies = weatherPrefs.getString(WEATHER_SPECIES, FishingAdvisor.SPECIES[0]);
        selectedMapStyle = MapTilerMapView.normalizeOnlineStyleId(
                mapPrefs.getString(MAP_STYLE, MapTilerMapView.STYLE_OUTDOOR));
        showingWeatherPage = false;
        selectedLogDateMillis = System.currentTimeMillis();
        calendarMonthMillis = firstDayOfMonth(selectedLogDateMillis);
        design = new DesignScreens(this, new DesignHost());

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        content = new FrameLayout(this);
        page.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(0, 0, 0, 0);
        nav.setBackground(roundRect(BG, BORDER, 1, 0));
        page.addView(nav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        setContentView(page);

        page.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, insets.getSystemWindowInsetTop(),
                    0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        page.requestApplyInsets();

        boolean authRedirect = isAuthRedirect(getIntent());
        boolean showOnboarding = !authRedirect && userPreferences.shouldShowOnboarding(
                hasExistingLocalState());
        render(showOnboarding ? "onboarding" : "map");
        applyDebugUiOptions(getIntent());
        if (authRedirect) {
            userPreferences.completeOnboarding();
            handleAuthRedirect(getIntent());
        } else {
            authManager.restore((success, message) -> runOnUiThread(() -> {
                if (destroyed) return;
                authStatus = message;
                authStatusError = !success;
                if ("home".equals(screen) || "profile".equals(screen)) render(screen);
            }));
        }
        if (CloudDataPolicy.allowsPersonalDataRequests()) supabaseConnection.check((connected, message) -> runOnUiThread(() -> {
            cloudConnected = connected;
            cloudStatus = message;
            if ("home".equals(screen) || "beta".equals(screen)) render(screen);
        }));
        if (!showOnboarding) requestNeededPermissions();
    }

    @Override public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyDebugUiOptions(intent);
        if (isAuthRedirect(intent)) handleAuthRedirect(intent);
        if (HazardAlerts.ACTION_OPEN_MAP.equals(intent.getAction()) && !"map".equals(screen)) render("map");
    }
    private void applyDebugUiOptions(Intent intent) {
        if(!BuildConfig.DEBUG||intent==null)return;
        if(intent.hasExtra("qa_keep_awake")){
            if(intent.getBooleanExtra("qa_keep_awake",false))getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        String target=intent.getStringExtra("qa_route");
        if(target!=null&&java.util.Arrays.asList("home","map","mapTools","offlineMaps","saved","log","device","tripSetup","forecastDetail","species").contains(target))render(target);
        if(intent.hasExtra("qa_map_dataset")){debugMapDataset=intent.getStringExtra("qa_map_dataset");if(fieldPanel!=null)fieldPanel.setDebugDataset(debugMapDataset);}
        if(intent.hasExtra("qa_point_id")&&fieldPanel!=null)fieldPanel.openPointForQa(intent.getLongExtra("qa_point_id",0));
        if(intent.hasExtra("qa_map_zoom")&&fieldPanel!=null)fieldPanel.debugZoomBy(intent.getFloatExtra("qa_map_zoom",0));
        String profile=intent.getStringExtra("qa_map_profile");
        if(profile!=null){if(mapFrameProfiler==null)mapFrameProfiler=new com.fiskentra.app.debug.MapFrameProfiler(this);if("start".equals(profile))mapFrameProfiler.start(intent.hasExtra("qa_map_profile_label")?intent.getStringExtra("qa_map_profile_label"):debugMapDataset);else if("stop".equals(profile))mapFrameProfiler.stop();}
    }

    @Override protected void onStart() {
        super.onStart();
        flicManager.addListener(this);
        syncQueue.addObserver(syncObserver);
        backupManager.addObserver(backupObserver);


        syncQueue.retryPending();
        if (activeMapView != null) activeMapView.start();
    }

    @Override protected void onResume() {
        super.onResume();
        resumedForTests=true;
        updateFlicTestMode();
        if (activeMapView != null) activeMapView.resume();
        if (fieldPanel != null) fieldPanel.resumeSensors();
        fieldLocationEnabled = locationManager.isEnabled();
        fieldHandler.removeCallbacks(fieldTick); fieldHandler.post(fieldTick);
        if (locationManager.hasPermission()) locationManager.start();
        ensureBackgroundService();
        stopBackgroundServiceIfIdle();
        fillCatchBiteScores(); // Catches made with the button while the app was closed.
        fillTripBiteScores();
        fillMissingWeather();
        if ("saved".equals(screen) || "log".equals(screen) || "beta".equals(screen)
                || isForecastScreen(screen)) {
            render(screen);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        resumedForTests=false;
        flicManager.setTestListener(null);
        if (activeMapView != null) activeMapView.pause();
        if (fieldPanel != null) fieldPanel.pauseSensors();
        fieldHandler.removeCallbacks(fieldTick);
        locationManager.stop();
    }

    @Override protected void onStop() {
        super.onStop();
        if(mapFrameProfiler!=null)mapFrameProfiler.stop();
        if (activeMapView != null) activeMapView.stop();
        flicManager.removeListener(this);
        syncQueue.removeObserver(syncObserver);
        backupManager.removeObserver(backupObserver);

    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (design != null) design.dismissFishPicker();
        if(mapFrameProfiler!=null)mapFrameProfiler.close();
        super.onDestroy();
        if (activeMapView != null) activeMapView.destroy();
        supabaseConnection.close();
        weatherClient.close();
        WEATHER_FILL.abandon(android.os.SystemClock.elapsedRealtime());
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        if (activeMapView != null) activeMapView.onLowMemory();
    }

    private void requestNeededPermissions() {
        ArrayList<String> permissions = new ArrayList<>();
        for (String permission : FieldAccessPolicy.locationPermissionsToRequest(
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)) {
            permissions.add(permission);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!permissions.isEmpty()) {
            requestPermissions(permissions.toArray(new String[0]), REQUEST_PERMISSIONS);
        }
    }
    private void handleBackNavigation() {
        if ("map".equals(screen) && fieldPanel != null && fieldPanel.handleBack()) return;
        switch(screen){
            case "home":if (Build.VERSION.SDK_INT >= 31 && isTaskRoot()) moveTaskToBack(true); else finish();break;
            case "tripActive":render("map");break;
            case "offlineMaps":render("device");break;
            case "pointEdit":case "catchEdit":render("saved");break;
            case "tripSummary":render("log");break;
            case "profile":if(!authManager.isSignedIn()&&!"landing".equals(authFormMode)){openAuthForm("landing");break;}
            case "flicSetup":case "settings":case "beta":case "profileSetup":case "flicRequired":render("device");break;
            default:render("home");break;
        }
    }

    private boolean hasExistingLocalState() {
        if (!pointStore.all().isEmpty() || !fishingDayStore.all().isEmpty()
                || trackStore.isActive() || !trackStore.points().isEmpty()) return true;
        if (authManager.isSignedIn() || flicManager.pairedButtonCount() > 0) return true;
        if (mapPrefs.contains(MAP_STYLE) || weatherPrefs.contains(WEATHER_SPECIES)) return true;
        return !getSharedPreferences("fiskentra_cloud", MODE_PRIVATE).getAll().isEmpty();
    }

    private void ensureBackgroundService() {
        boolean trackNeeded = trackStore != null && trackStore.isActive();
        boolean buttonNeeded = flicManager != null && flicManager.pairedButtonCount() > 0;
        boolean navigationNeeded = getSharedPreferences("field_map", MODE_PRIVATE).contains("nav_lat");
        boolean hazardsNeeded = hazardAlerts.isMonitoringNeeded() && locationManager.isEnabled();
        if (!trackNeeded && !buttonNeeded && !navigationNeeded && !hazardsNeeded) return;
        int capabilities = FieldAccessPolicy.backgroundCapabilities(
                locationManager.hasPermission(), locationManager.isEnabled(),
                flicManager.hasPermissions(), buttonNeeded);
        if (capabilities == 0) return;
        if (FiskentraFlicService.isRunning()
                && (!hazardsNeeded || FiskentraFlicService.hasForegroundLocation())) return;
        try {
            FiskentraFlicService.start(this);
        } catch (RuntimeException error) {
            bleStatus = "Background service could not start · reopen Fiskentra";
        }
    }

    private void updateHazardMonitoring() {
        if (!hazardPermissionsRequested && !MapHazardStore.get(this).snapshot().isEmpty()) {
            ArrayList<String> requested = new ArrayList<>();
            for (String permission : FieldAccessPolicy.locationPermissionsToRequest(
                    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)) {
                requested.add(permission);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requested.add(Manifest.permission.POST_NOTIFICATIONS);
            }
            if (!requested.isEmpty()) {
                hazardPermissionsRequested = true;
                requestPermissions(requested.toArray(new String[0]), REQUEST_HAZARD_PERMISSIONS);
            }
        }
        ensureBackgroundService();
        stopBackgroundServiceIfIdle();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_WEATHER_LOCATION) {
            if (locationManager.hasPermission()) {
                locationManager.start();
            } else if (!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
                    && grantResults.length > 0 && isForecastScreen(screen)) {
                new AlertDialog.Builder(this).setTitle("Location access")
                        .setMessage("Allow location in app settings to get a forecast for this place.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Open settings", (dialog, which) -> startActivity(new Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", getPackageName(), null)))).show();
            }
            if (isForecastScreen(screen)) render(screen);
            return;
        }
        if (requestCode == REQUEST_HAZARD_PERMISSIONS) {
            if (locationManager.hasPermission()) locationManager.start();
            ensureBackgroundService();
            return;
        }
        if (requestCode == REQUEST_PERMISSIONS && locationManager.hasPermission()) locationManager.start();
        if (requestCode == REQUEST_PERMISSIONS) {
            flicManager.attachAndConnectPairedButtons();
            ensureBackgroundService();
            render(screen);
        }
    }

    private void render(String next) {
        // The old design map tools sheet duplicated the live map; its entry points open the map itself.
        if ("mapTools".equals(next)) next = "map";
        boolean openFishPicker = "species".equals(next);
        if (openFishPicker) next = "home";
        if (next.equals(screen) && design.isFishPickerShowing()) {
            // Keep the list and its scroll position while weather or the selected fish changes.
            redrawAfterFishPicker = true;
            return;
        }
        redrawAfterFishPicker = false;
        design.dismissFishPicker();
        String scrollTag = "settings".equals(next) ? "settingsScroll" : "weatherScroll";
        ScrollView previousScroll = next.equals(screen) ? content.findViewWithTag(scrollTag) : null;
        int scrollY = previousScroll == null ? 0 : previousScroll.getScrollY();
        if (fieldPanel != null) { selectedMapStyle = fieldPanel.map().getBaseStyle(); mapPrefs.edit().putString(MAP_STYLE, selectedMapStyle).apply(); }
        if ("log".equals(next) && !next.equals(screen)) fillMissingWeather();
        screen = next;
        if (isForecastScreen(next)) {
            if (!forecastRestored) {
                forecastRestored = true;
                weatherForecast = weatherClient.lastSavedForecast();
                if (weatherForecast != null) forecastStatus = "Showing saved forecast";
            }
            updateForecastContext();
        }
        // Leave the root screen to the system so predictive back-to-home remains available.
        if (appBackCallback != null) appBackCallback.setEnabled(!"home".equals(screen));
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        updateFlicTestMode();
        content.removeAllViews();
        deviceStatusText = null;
        buttonEventText = null;
        activeMapView = null;
        fieldPanel = null;
        content.addView("map".equals(screen) ? fieldMapScreen() : design.create(screen));
        if (openFishPicker) content.post(() -> {
            if (!destroyed && "home".equals(screen)) design.openForecastFishPicker();
        });
        renderNav();
        ScrollView scroll = content.findViewWithTag(scrollTag);
        if (scrollY > 0 && scroll != null) scroll.post(() -> scroll.scrollTo(0, scrollY));
        if (isForecastScreen(next)) {
            if (forecastRefreshDue()) content.post(() -> {
                if (!destroyed && isForecastScreen(screen) && forecastRefreshDue()) loadForecast(false);
            });
        }
    }

    private void renderNav() {
        nav.removeAllViews();
        if ("onboarding".equals(screen) || "flicSetup".equals(screen) || "profileSetup".equals(screen) || "flicRequired".equals(screen)
                || ("profile".equals(screen) && !authManager.isSignedIn())) {
            nav.setVisibility(View.GONE);
            return;
        }
        nav.setVisibility(View.VISIBLE);
        nav.addView(design.navigation(screen), new LinearLayout.LayoutParams(-1, -1));
    }

    private void updateFlicTestMode() {
        if (flicManager != null) flicManager.setTestListener(resumedForTests && "flicSetup".equals(screen) && flicSetupStep == 2 ? this : null);
    }
    @Override public void onTestAction(FiskentraFlic2Manager.Action action) {
        runOnUiThread(() -> {
            if (action == FiskentraFlic2Manager.Action.WAYPOINT) flicSingleTested = true;
            if (action == FiskentraFlic2Manager.Action.CATCH) flicDoubleTested = true;
            if (action == FiskentraFlic2Manager.Action.TRACK_TOGGLE) flicHoldTested = true;
            if ("flicSetup".equals(screen)) render(screen);
        });
    }
    private final class DesignHost implements DesignScreens.Host {
        public DesignScreens.State read() {
            DesignScreens.State s = new DesignScreens.State();
            s.points=pointStore.all();s.days=fishingDayStore.all();s.forecast=weatherForecast;
            s.location="offlineMaps".equals(screen) && offlineMapCenter != null ? offlineMapCenter : lastLocation;s.selected=selectedMapPoint();s.species=selectedSpecies;s.device=connectedDevice;
            if (isForecastScreen(screen)) {
                s.location = forecastHasLocation ? lastLocation : null;
                s.forecastStatus = visibleForecastStatus();
                s.forecastLoading = forecastLoading;
            }
            s.status=bleStatus;s.authMode=authFormMode;s.authStatus=authStatus;s.authError=authStatusError;s.busy=authBusy;
            s.email=authManager.session()==null?authEmailDraft:authManager.session().email;
            s.name=authManager.session()==null?authNameDraft:authManager.session().displayName;
            s.signedIn=authManager.isSignedIn();s.connected=flicConnected;s.bluetooth=flicManager.hasPermissions();
            s.gps=locationManager.hasPermission();s.notifications=Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
            android.location.LocationManager gpsManager=(android.location.LocationManager)getSystemService(LOCATION_SERVICE);
            s.gpsEnabled=gpsManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)||gpsManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER);
            s.active=trackStore.isActive();s.paused=trackStore.isPaused();s.tripStarted=trackStore.startedAt();s.tripStopped=trackStore.stoppedAt();
            if("tripSummary".equals(screen)&&designSummaryDay!=null){s.summaryTrip=designSummaryDay;s.tripStarted=designSummaryDay.startedAt;s.tripStopped=designSummaryDay.effectiveEnd(System.currentTimeMillis());s.active=designSummaryDay.isActive();}
            FishingDay summaryDay="tripSummary".equals(screen)?designSummaryDay:null;List<double[]> track=routeFor(summaryDay,s.tripStarted,s.active?0L:s.tripStopped);s.tripTrack=track;float[] distance=new float[1];for(int i=1;i<track.size();i++){double[] p=track.get(i-1),q=track.get(i);if(!com.fiskentra.app.model.FieldNavigation.segmentBreak(p,q)){Location.distanceBetween(p[0],p[1],q[0],q[1],distance);s.distanceKm+=distance[0]/1000d;}}
            s.pending=syncQueue.pendingCount();s.cloudStatus=getString(R.string.cloud_sync_and_backup_status,syncQueue.accountStatus(),backupManager.status());s.mapStyle=selectedMapStyle;s.imperial=userPreferences.usesImperialUnits();
            s.offlineStatus="Area downloads are unavailable with Google Maps";s.offlineChecked=true;
            s.setupStep=flicSetupStep;s.singleTest=flicSingleTested;s.doubleTest=flicDoubleTested;s.holdTest=flicHoldTested;return s;
        }
        public void go(String target) {if(target.startsWith("auth:"))openAuthForm(target.substring(5));else render(target);}
        public void species(String value) {
            selectedSpecies = value;
            weatherPrefs.edit().putString(WEATHER_SPECIES, value).apply();
            render(screen);
        }
        @Override public void fishPickerClosed() {
            if (redrawAfterFishPicker && !destroyed) render(screen);
        }
        public void trip(FishingDay day){designSummaryDay=day;selectedLogDateMillis=day.startedAt;render("tripSummary");}
        public MapTilerMapView map(){MapTilerMapView map=new MapTilerMapView(MainActivity.this,selectedMapStyle,null);activeMapView=map;List<SavedPoint> points=new ArrayList<>(pointStore.all());List<double[]> track=new ArrayList<>(trackStore.points());if("tripSummary".equals(screen)){DesignScreens.State s=read();points.removeIf(p->p.timestamp<s.tripStarted||(!s.active&&s.tripStopped>0&&p.timestamp>s.tripStopped));track=new ArrayList<>(s.tripTrack);map.setData(null,points,track,null);}else map.setData(lastLocation,points,track,selectedMapPoint());return map;}
        public void command(String action){
            if(action.startsWith("save:")){saveCurrentMoment(action.substring(5));return;}
            if(action.startsWith("style:")){selectedMapStyle=MapTilerMapView.normalizeOnlineStyleId(action.substring(6));mapPrefs.edit().putString(MAP_STYLE,selectedMapStyle).apply();render(screen);return;}
            if(action.startsWith("offline")){render("offlineMaps");return;}
            switch(action){
                case "refresh":loadForecast(true);break;
                case "weatherLocation":enableWeatherLocation();break;
                case "sync":syncPendingPoints();break;
                case "startTrip":startPlannedTrip();break;
                case "toggleTrack":toggleTrackRecording();break;
                case "finishTrip":finishActiveTrip();break;
                case "startDay":startFishingDay();break;
                case "pair":requestNeededPermissions();flicManager.pairNewButton();break;
                case "permissions":requestNeededPermissions();break;
                case "recenter":selectedMapPointId=-1;if(lastLocation!=null&&activeMapView!=null)activeMapView.recenter();else Toast.makeText(MainActivity.this,"Turn on Location and wait for a GPS fix",Toast.LENGTH_LONG).show();break;
                case "exportGpx":exportGpx();break;
                case "testFlic":flicSetupStep=2;flicSingleTested=false;flicDoubleTested=false;flicHoldTested=false;render("flicSetup");break;
                case "setupNext":if(flicSetupStep<3){flicSetupStep++;render("flicSetup");}else{userPreferences.completeOnboarding();render("map");}break;
                case "setupBack":flicSetupStep=Math.max(0,flicSetupStep-1);render("flicSetup");break;
                case "continueLocal":userPreferences.completeOnboarding();render("map");break;
                case "metric":case "imperial":
                    if(!"device".equals(screen)&&!"settings".equals(screen))break;
                    userPreferences.setUsesImperialUnits(action.equals("imperial"));render(screen);break;
                case "editName":showDisplayNameDialog(read().name);break;
                case "signout":confirmSignOut();break;
                case "resend":EditText email=new EditText(MainActivity.this);email.setText(authEmailDraft);resendConfirmation(email);break;
                case "resendReset":authFormMode="recover";startAuthAction("Sending reset email…");authManager.requestPasswordReset(authEmailDraft,MainActivity.this::finishAuthAction);break;
                case "openEmail":try{startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_EMAIL));}catch(Exception e){Toast.makeText(MainActivity.this,"Open your email app to continue",Toast.LENGTH_LONG).show();}break;
            }
        }
        public void point(SavedPoint p,String action){switch(action){case "open":case "map":openPointOnMap(p);break;case "edit":design.edit(p);render("pointEdit");break;case "catchEdit":design.edit(p);render("catchEdit");break;case "photo":if(POINT_TYPE_CATCH.equals(p.type))chooseCatchPhoto(p);else comingSoon("Photos for this point type");break;case "weather":refreshPointWeather(p);break;case "delete":new AlertDialog.Builder(MainActivity.this).setTitle(R.string.data_delete_from_phone).setMessage(syncQueue.deleteNotice(p)).setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->deletePoint(p)).show();break;}}
        public void savePoint(SavedPoint p,String title,String type,String note){try{SavedPoint updated=pointStore.updateMetadata(p.id,title,type,note);if(updated!=null){syncPoint(updated);fillCatchBiteScores();}render("saved");}catch(IllegalArgumentException error){new AlertDialog.Builder(MainActivity.this).setTitle("Check point details").setMessage(error.getMessage()).setPositiveButton("OK",null).show();}}
        public void saveCatch(SavedPoint p,CatchDetails details){SavedPoint updated=pointStore.updateCatchDetails(p.id,details);if(updated!=null)syncPoint(updated);render("saved");}
        public String syncLabel(SavedPoint p){return MainActivity.this.syncLabel(p.id);}
        public int syncColor(SavedPoint p){return MainActivity.this.syncColor(p.id);}
        public void auth(boolean signup,boolean recover,EditText name,EditText email,EditText password,EditText confirm){submitAuthForm(signup,recover,name,email,password,confirm);}
        public View legacy(String target){if(target.equals("reset"))return passwordResetCard();if(target.equals("beta"))return betaScreen();return settingsScreen();}
    }

    private void addNav(int icon, String label, String target) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(4), 0, dp(4), 0);
        boolean selected = ("map".equals(target) && ("map".equals(screen) || "home".equals(screen)
                || "forecastDetail".equals(screen)
                || "tripSetup".equals(screen) || "tripActive".equals(screen)
                || "tripSummary".equals(screen) || "mapTools".equals(screen)))
                || screen.equals(target)
                || ("device".equals(target) && ("profile".equals(screen)
                || "settings".equals(screen) || "beta".equals(screen)));
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setColorFilter(selected ? ACCENT : MUTED);
        i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        i.setContentDescription(label);
        TextView l = text(label, 9, selected ? ACCENT : MUTED, Typeface.BOLD);
        l.setGravity(Gravity.CENTER);
        item.addView(i, new LinearLayout.LayoutParams(dp(25), dp(25)));
        item.addView(spacer(3));
        item.addView(l);
        item.setOnClickListener(v -> {
            if ("map".equals(target) && !"map".equals(screen)) {
                showingWeatherPage = userPreferences.defaultWeatherPage();
            }
            render(target);
        });
        nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    }





    private void toggleTrackRecording() {
        boolean starting = !trackStore.isActive();
        String status = trackStore.toggleRecording();
        openTripDay();
        ensureBackgroundService();
        if (starting) captureTripWeather(true, trackStore.startedAt());
        onActionResult(FiskentraFlic2Manager.Action.TRACK_TOGGLE, true, status);
        Toast.makeText(this, status, Toast.LENGTH_SHORT).show();
    }

    private void startPlannedTrip() {
        if (!trackStore.isActive()) {
            trackStore.start();
            if (lastLocation != null) trackStore.add(lastLocation);
            ensureBackgroundService();
            captureTripWeather(true, trackStore.startedAt());
        }
        FishingDay day = fishingDayStore.openFor(trackStore.startedAt());
        selectedLogDateMillis = day.startedAt;
        calendarMonthMillis = firstDayOfMonth(day.startedAt);
        if (day.startWeather == null) captureFishingDayWeather(day, true);
        Toast.makeText(this, "Trip started · offline capture is ready", Toast.LENGTH_SHORT).show();
        render("tripActive");
    }


    /** Gives the recording its own journal day. Finishing the trip repeats this, so a failure here loses nothing. */
    private void openTripDay() {
        if (!trackStore.isActive()) return;
        try { fishingDayStore.openFor(trackStore.startedAt()); }
        catch (RuntimeException ignored) { /* The recording itself is already running and saved. */ }
    }

    private void finishActiveTrip() {
        designSummaryDay=null;
        long tripId = trackStore.startedAt();
        List<double[]> completedRoute = new ArrayList<>(trackStore.points());
        if (trackStore.isActive()) {
            // Before the recording is closed: its day must exist, and must not be one left open earlier.
            FishingDay own = fishingDayStore.openFor(tripId);
            if (own.startWeather == null && trackStore.startWeather() != null)
                fishingDayStore.updateStartWeather(own.id, trackStore.startWeather());
            trackStore.stop();
            stopBackgroundServiceIfIdle();
            captureTripWeather(false, tripId);
        }
        FishingDay day = fishingDayStore.active();
        if (day != null) {
            FishingDay finished = fishingDayStore.stop();
            if (finished != null) {
                // A day ended without a recording of its own keeps its route; the last track is another trip.
                boolean ownTrack = FishingDayStore.sameTrip(finished.startedAt, tripId)
                        && trackStore.stoppedAt() > finished.startedAt;
                FishingDay archived = ownTrack ? fishingDayStore.updateRoute(finished.id, completedRoute)
                        : finished;
                designSummaryDay = archived == null ? finished : archived;
                selectedLogDateMillis = finished.startedAt;
                calendarMonthMillis = firstDayOfMonth(finished.startedAt);
                captureFishingDayWeather(finished, false);
            }
        } else {
            FishingDay matching = fishingDayForTrip(tripId);
            if (matching != null) {
                FishingDay archived = fishingDayStore.updateRoute(matching.id, completedRoute);
                designSummaryDay = archived == null ? matching : archived;
                selectedLogDateMillis = matching.startedAt;
            }
        }
        Toast.makeText(this, "Trip saved to your journal", Toast.LENGTH_SHORT).show();
        render("tripSummary");
        fillTripBiteScores();
    }





    private View calendarCard() {
        LinearLayout calendarCard = card();
        Calendar month = Calendar.getInstance();
        month.setTimeInMillis(calendarMonthMillis);

        LinearLayout monthHeader = row();
        monthHeader.setGravity(Gravity.CENTER_VERTICAL);
        Button previous = smallButton("‹");
        previous.setOnClickListener(v -> shiftCalendarMonth(-1));
        monthHeader.addView(previous, new LinearLayout.LayoutParams(dp(42), dp(38)));
        TextView monthTitle = text(new SimpleDateFormat("MMMM yyyy", Locale.US)
                .format(month.getTime()), 17, TEXT, Typeface.BOLD);
        monthTitle.setGravity(Gravity.CENTER);
        monthHeader.addView(monthTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button next = smallButton("›");
        next.setOnClickListener(v -> shiftCalendarMonth(1));
        monthHeader.addView(next, new LinearLayout.LayoutParams(dp(42), dp(38)));
        calendarCard.addView(monthHeader);
        calendarCard.addView(spacer(12));

        LinearLayout weekdayRow = row();
        String[] weekdays = {"M", "T", "W", "T", "F", "S", "S"};
        for (String weekday : weekdays) {
            TextView label = text(weekday, 10, MUTED, Typeface.BOLD);
            label.setGravity(Gravity.CENTER);
            weekdayRow.addView(label, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        calendarCard.addView(weekdayRow);
        calendarCard.addView(spacer(6));

        int firstWeekday = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int maxDay = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        List<FishingDay> allSessions = fishingDayStore.all();
        int day = 1;
        for (int week = 0; week < 6; week++) {
            LinearLayout weekRow = row();
            for (int weekday = 0; weekday < 7; weekday++) {
                int slot = week * 7 + weekday;
                if (slot < firstWeekday || day > maxDay) {
                    weekRow.addView(new View(this), new LinearLayout.LayoutParams(0, dp(54), 1f));
                    continue;
                }

                Calendar date = (Calendar) month.clone();
                date.set(Calendar.DAY_OF_MONTH, day);
                long dateMillis = date.getTimeInMillis();
                boolean selected = isSameDay(dateMillis, selectedLogDateMillis);
                boolean hasLog = hasSessionOnDate(allSessions, dateMillis);
                WeatherSnapshot dayWeather = weatherForDate(allSessions, dateMillis);
                String cellLabel = String.valueOf(day);
                if (dayWeather != null) {
                    cellLabel += "\n" + dayWeather.symbol() + " "
                            + formatTemperature(dayWeather.temperatureC);
                } else if (hasLog) {
                    cellLabel += " •";
                }
                TextView cell = text(cellLabel, dayWeather == null ? 12 : 10,
                        selected ? Palette.ON_ACCENT : (hasLog ? TEXT : MUTED),
                        hasLog || selected ? Typeface.BOLD : Typeface.NORMAL);
                cell.setGravity(Gravity.CENTER);
                cell.setBackground(roundRect(selected ? ACCENT : (hasLog ? SURFACE_2 : SURFACE), 10));
                cell.setOnClickListener(v -> {
                    selectedLogDateMillis = dateMillis;
                    render("log");
                });
                weekRow.addView(cell, new LinearLayout.LayoutParams(0, dp(54), 1f));
                day++;
            }
            calendarCard.addView(weekRow);
            if (day > maxDay) break;
        }
        calendarCard.addView(spacer(8));
        calendarCard.addView(text("• Journal day · weather icon and temperature are saved observations",
                10, MUTED, Typeface.NORMAL));
        return calendarCard;
    }


    private void startFishingDay() {
        FishingDay day = fishingDayStore.start();
        selectedLogDateMillis = day.startedAt;
        calendarMonthMillis = firstDayOfMonth(day.startedAt);
        Toast.makeText(this, "Fishing day started", Toast.LENGTH_SHORT).show();
        captureFishingDayWeather(day, true);
        render("log");
    }


    private void shiftCalendarMonth(int amount) {
        Calendar month = Calendar.getInstance();
        month.setTimeInMillis(calendarMonthMillis);
        month.add(Calendar.MONTH, amount);
        calendarMonthMillis = firstDayOfMonth(month.getTimeInMillis());
        selectedLogDateMillis = calendarMonthMillis;
        render("log");
    }



    @Override public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ENABLE_BLUETOOTH) {
            if (resultCode == RESULT_OK) reconnectFlicButton();
            return;
        }
        if (requestCode == REQUEST_CREATE_GPX) {
            String document = pendingGpxDocument;
            pendingGpxDocument = null;
            if (resultCode != RESULT_OK || data == null || data.getData() == null
                    || document == null) return;
            writeGpx(data.getData(), document);
            return;
        }
        if (requestCode == REQUEST_IMPORT_GPX) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) importGpx(data.getData());
            return;
        }
        if (requestCode != REQUEST_CATCH_PHOTO) return;
        long pointId = pendingCatchPhotoPointId;
        pendingCatchPhotoPointId = -1L;
        if (resultCode != RESULT_OK || data == null || data.getData() == null || pointId < 0L) return;
        saveSelectedCatchPhoto(pointId, data.getData());
    }

    private void exportGpx() {
        long start = trackStore.startedAt();
        long end = trackStore.isActive() ? 0L : trackStore.stoppedAt();
        FishingDay day = "tripSummary".equals(screen) ? designSummaryDay : null;
        if (day != null) {
            start = day.startedAt;
            end = day.isActive() ? 0L : day.endedAt;
        }
        if (start <= 0L) {
            Toast.makeText(this, "Record a trip before exporting GPX", Toast.LENGTH_LONG).show();
            return;
        }

        List<double[]> route = routeFor(day, start, end);
        List<GpxExporter.Waypoint> waypoints = new ArrayList<>();
        long effectiveEnd = end <= 0L ? System.currentTimeMillis() : end;
        for (SavedPoint point : pointStore.all()) {
            if (point.timestamp < start || point.timestamp > effectiveEnd) continue;
            String name = point.title;
            if ((name == null || name.isEmpty()) && point.catchDetails != null
                    && !point.catchDetails.species.isEmpty()) name = point.catchDetails.species;
            waypoints.add(new GpxExporter.Waypoint(point.latitude, point.longitude,
                    point.timestamp, name, point.type, point.note));
        }
        if (route.isEmpty() && waypoints.isEmpty()) {
            Toast.makeText(this, "This trip has no route or saved points to export",
                    Toast.LENGTH_LONG).show();
            return;
        }

        SimpleDateFormat titleDate = new SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US);
        SimpleDateFormat fileDate = new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US);
        pendingGpxDocument = GpxExporter.create("Fiskentra trip · " + titleDate.format(new Date(start)),
                start, effectiveEnd, route, waypoints);
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        save.addCategory(Intent.CATEGORY_OPENABLE);
        save.setType("application/gpx+xml");
        save.putExtra(Intent.EXTRA_TITLE, "Fiskentra-trip-" + fileDate.format(new Date(start)) + ".gpx");
        try {
            startActivityForResult(save, REQUEST_CREATE_GPX);
        } catch (RuntimeException error) {
            pendingGpxDocument = null;
            Toast.makeText(this, "No file app is available for GPX export", Toast.LENGTH_LONG).show();
        }
    }

    private void chooseGpxFile() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        // Many file apps report GPX as octet-stream or XML, so the content is checked after picking.
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/gpx+xml", "application/gpx", "application/xml", "text/xml", "application/octet-stream"});
        try {
            startActivityForResult(picker, REQUEST_IMPORT_GPX);
        } catch (RuntimeException error) {
            Toast.makeText(this, "No file app is available for GPX import", Toast.LENGTH_LONG).show();
        }
    }

    private void importGpx(Uri source) {
        Toast.makeText(this, "Importing GPX…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message;
            long frame = 0L;
            List<SavedPoint> imported = new ArrayList<>();
            try (java.io.InputStream input = getContentResolver().openInputStream(source)) {
                if (input == null) throw new IllegalArgumentException("The file could not be opened");
                java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[16384];
                for (int read; (read = input.read(chunk)) != -1; ) {
                    buffer.write(chunk, 0, read);
                    if (buffer.size() > com.fiskentra.app.export.GpxImporter.MAX_BYTES) throw new IllegalArgumentException("The file is larger than 10 MB");
                }
                byte[] bytes = buffer.toByteArray();
                com.fiskentra.app.export.GpxImporter.Result result = com.fiskentra.app.export.GpxImporter.parse(bytes);
                if (result.isEmpty()) throw new IllegalArgumentException("The file has no waypoints, tracks or routes");
                String digest = sha256(bytes);
                int added = 0;
                for (int i = 0; i < result.waypoints.size(); i++) {
                    com.fiskentra.app.export.GpxImporter.Waypoint w = result.waypoints.get(i);
                    String note = w.description.isEmpty() ? "Imported from GPX" : w.description;
                    SavedPoint saved = pointStore.importWaypoint("gpx:" + digest + ":" + i, w.latitude, w.longitude, w.timestamp, w.type, w.name, note);
                    if (saved != null) { added++; imported.add(saved); }
                }
                int routes = 0;
                if (!result.lines.isEmpty()) {
                    List<String> names = new ArrayList<>(), keys = new ArrayList<>();
                    List<List<List<double[]>>> lines = new ArrayList<>();
                    for (int i = 0; i < result.lines.size(); i++) {
                        com.fiskentra.app.export.GpxImporter.Line line = result.lines.get(i);
                        names.add(line.name); keys.add("gpx:" + digest + ":line:" + i); lines.add(line.segments);
                    }
                    com.fiskentra.app.data.ImportedRouteStore store = new com.fiskentra.app.data.ImportedRouteStore(this);
                    routes = store.add(names, keys, lines);
                    for (com.fiskentra.app.data.ImportedRouteStore.Route route : store.all()) if (keys.get(0).equals(route.sourceKey)) frame = route.id;
                }
                int repeated = result.waypoints.size() - added + result.lines.size() - routes;
                message = "Imported " + added + (added == 1 ? " point" : " points") + " and " + routes + (routes == 1 ? " route" : " routes")
                        + (repeated > 0 ? " · " + repeated + " already imported" : "")
                        + (result.skipped > 0 ? " · " + result.skipped + " invalid or over the limit skipped" : "");
            } catch (IllegalArgumentException invalid) {
                message = "GPX not imported: " + invalid.getMessage();
            } catch (Exception error) {
                message = "GPX not imported: the file could not be read";
            }
            final String text = message;
            final long frameId = frame;
            runOnUiThread(() -> {
                if (destroyed) return;
                for (SavedPoint point : imported) syncPoint(point);
                Toast.makeText(this, text, Toast.LENGTH_LONG).show();
                if (fieldPanel != null) fieldPanel.refreshImportedRoutes(frameId);
            });
        }, "fiskentra-gpx-import").start();
    }

    private static String sha256(byte[] bytes) throws java.security.NoSuchAlgorithmException {
        StringBuilder hex = new StringBuilder(64);
        for (byte b : java.security.MessageDigest.getInstance("SHA-256").digest(bytes)) hex.append(String.format(Locale.US, "%02x", b));
        return hex.toString();
    }

    private void writeGpx(Uri destination, String document) {
        new Thread(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new IllegalStateException("No output stream");
                output.write(document.getBytes(StandardCharsets.UTF_8));
                output.flush();
                runOnUiThread(() -> Toast.makeText(this, "GPX file saved",
                        Toast.LENGTH_LONG).show());
            } catch (Exception error) {
                runOnUiThread(() -> Toast.makeText(this, "GPX file could not be saved",
                        Toast.LENGTH_LONG).show());
            }
        }, "fiskentra-gpx-export").start();
    }

    private List<double[]> routeFor(FishingDay day, long start, long end) {
        List<double[]> source = day != null && !day.route.isEmpty()
                ? day.route : trackStore.points();
        long effectiveEnd = end <= 0L ? Long.MAX_VALUE : end;
        ArrayList<double[]> route = new ArrayList<>();
        for (double[] point : source) {
            if (point == null || point.length < 3 || point[2] < start || point[2] > effectiveEnd) continue;
            route.add(point.clone());
        }
        route.sort((left, right) -> Double.compare(left[2], right[2]));
        return route;
    }

    private FishingDay fishingDayForTrip(long startedAt) {
        if (startedAt <= 0L) return null;
        long now = System.currentTimeMillis();
        for (FishingDay day : fishingDayStore.all()) {
            if (startedAt >= day.startedAt && startedAt <= day.effectiveEnd(now)) return day;
        }
        return null;
    }

    private static boolean hasSessionOnDate(List<FishingDay> sessions, long date) {
        for (FishingDay session : sessions) {
            if (isSameDay(session.startedAt, date)) return true;
        }
        return false;
    }

    private static WeatherSnapshot weatherForDate(List<FishingDay> sessions, long date) {
        WeatherSnapshot result = null;
        for (FishingDay session : sessions) {
            if (!isSameDay(session.startedAt, date)) continue;
            if (session.startWeather != null
                    && (result == null || session.startWeather.observedAt < result.observedAt)) {
                result = session.startWeather;
            }
            if (result == null && session.endWeather != null) result = session.endWeather;
        }
        return result;
    }

    private static boolean isSameDay(long first, long second) {
        Calendar a = Calendar.getInstance();
        Calendar b = Calendar.getInstance();
        a.setTimeInMillis(first);
        b.setTimeInMillis(second);
        return a.get(Calendar.ERA) == b.get(Calendar.ERA)
                && a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private static long firstDayOfMonth(long time) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(time);
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        calendar.set(Calendar.HOUR_OF_DAY, 12);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    private static final class DayStats {
        final List<SavedPoint> points = new ArrayList<>();
        long durationMs;
        int catches;
        int waypoints;
        int tackleChanges;
        WeatherSnapshot firstWeather;
        WeatherSnapshot lastWeather;
    }










    private static boolean isForecastScreen(String route) {
        return "home".equals(route) || "forecastDetail".equals(route);
    }

    private void enableWeatherLocation() {
        if (!locationManager.hasPermission()) {
            requestPermissions(FieldAccessPolicy.locationPermissionsToRequest(false), REQUEST_WEATHER_LOCATION);
        } else if (!locationManager.isEnabled()) {
            startActivity(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        } else {
            locationManager.start();
        }
    }

    private String visibleForecastStatus() {
        if (forecastLoading) return forecastStatus;
        if (!forecastOnline) return weatherForecast == null
                ? "Offline · no saved forecast here" : "Offline · showing saved forecast";
        if (!forecastHasLocation) {
            String locationStatus = !locationManager.hasPermission() ? "Location permission needed"
                    : !locationManager.isEnabled() ? "Device location is off" : "Waiting for a location fix";
            return weatherForecast == null ? locationStatus : "Saved forecast · " + locationStatus;
        }
        return forecastStatus;
    }

    private boolean updateForecastContext() {
        boolean online = syncQueue.hasValidatedInternet();
        boolean hasLocation = locationManager.hasPermission() && locationManager.isEnabled()
                && FiskentraLocationManager.isFresh(lastLocation);
        long displayHour = System.currentTimeMillis() / 3_600_000L;
        boolean changed = online != forecastOnline || hasLocation != forecastHasLocation
                || displayHour != forecastDisplayHour;
        if (online && !forecastOnline) forecastRequestLocation = null;
        forecastOnline = online;
        forecastHasLocation = hasLocation;
        forecastDisplayHour = displayHour;
        if (hasLocation && weatherForecast != null && !forecastCovers(lastLocation)) {
            weatherForecast = null;
            forecastStatus = "";
            if (!forecastLoading) forecastRequestLocation = null;
            changed = true;
        }
        return changed;
    }

    private boolean forecastRefreshDue() {
        return !forecastLoading && forecastHasLocation && (forecastRequestLocation == null
                || forecastRequestLocation.distanceTo(lastLocation) > WeatherClient.FORECAST_CACHE_MAX_DISTANCE_METERS
                || android.os.SystemClock.elapsedRealtime() - lastForecastAttempt >= WeatherClient.FORECAST_CACHE_MAX_AGE_MS);
    }

    private void updateVisibleForecast() {
        boolean changed = updateForecastContext();
        if (forecastRefreshDue()) loadForecast(false);
        else if (changed) render(screen);
    }

    private void loadForecast(boolean forceRefresh) {
        if (forecastLoading) return;
        updateForecastContext();
        if (!forecastHasLocation) {
            if (forceRefresh && isForecastScreen(screen)) enableWeatherLocation();
            if (isForecastScreen(screen)) render(screen);
            return;
        }
        Location requested = new Location(lastLocation);
        forecastRequestLocation = requested;
        lastForecastAttempt = android.os.SystemClock.elapsedRealtime();
        forecastLoading = true;
        forecastStatus = forceRefresh ? "Refreshing forecast…" : "Loading forecast…";
        if (isForecastScreen(screen)) render(screen);
        weatherClient.fetchForecast(requested.getLatitude(), requested.getLongitude(), forceRefresh,
                (forecast, message) -> runOnUiThread(() -> {
                    if (destroyed) return;
                    forecastLoading = false;
                    if (lastLocation != null && requested.distanceTo(lastLocation)
                            > WeatherClient.FORECAST_CACHE_MAX_DISTANCE_METERS) {
                        forecastRequestLocation = null;
                        forecastStatus = "";
                    } else {
                        weatherForecast = forecast;
                        forecastStatus = message;
                        fillCatchBiteScores();
                        fillTripBiteScores();
                    }
                    if (isForecastScreen(screen)) render(screen);
                }));
    }






    private void showCatchDetailsDialog(SavedPoint point) {
        if (!POINT_TYPE_CATCH.equals(point.type)) return;
        CatchDetails existing = point.catchDetails;
        LinearLayout form = vertical();
        form.setPadding(dp(18), dp(8), dp(18), dp(4));

        EditText species = catchField("Fish species", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        boolean imperial = userPreferences.usesImperialUnits();
        EditText length = catchField(imperial ? "Length (in)" : "Length (cm)", InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText weight = catchField(imperial ? "Weight (lb)" : "Weight (kg)", InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText lure = catchField("Lure or bait", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText depth = catchField(imperial ? "Depth (ft)" : "Depth (m)", InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText tackle = catchField("Tackle: rod, line, rig", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText notes = catchField("Notes", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        notes.setMinLines(2);
        CheckBox released = new CheckBox(this);
        released.setText(R.string.catch_released_label);
        released.setTextColor(TEXT);

        if (existing != null) {
            species.setText(existing.species);
            if (existing.lengthCm > 0d) length.setText(decimalInput(displayLength(existing.lengthCm)));
            if (existing.weightKg > 0d) weight.setText(decimalInput(displayWeight(existing.weightKg)));
            lure.setText(existing.lure);
            if (existing.depthM > 0d) depth.setText(decimalInput(imperial ? existing.depthM / 0.3048d : existing.depthM));
            tackle.setText(existing.tackle);
            notes.setText(existing.notes);
            released.setChecked(existing.released);
        }
        form.addView(species, matchWrap());
        form.addView(length, matchWrap());
        form.addView(weight, matchWrap());
        form.addView(lure, matchWrap());
        form.addView(depth, matchWrap());
        form.addView(tackle, matchWrap());
        form.addView(notes, matchWrap());
        form.addView(released, matchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Add catch details" : "Edit catch details")
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String photoPath = existing == null ? "" : existing.localPhotoPath;
                    CatchDetails details = new CatchDetails(
                            species.getText().toString(),
                            storedLength(positiveNumber(length.getText().toString())),
                            storedWeight(positiveNumber(weight.getText().toString())),
                            lure.getText().toString(),
                            notes.getText().toString(),
                            released.isChecked(),
                            photoPath,
                            positiveNumber(depth.getText().toString()) * (imperial ? 0.3048d : 1d),
                            tackle.getText().toString());
                    SavedPoint updated = pointStore.updateCatchDetails(point.id, details);
                    if (updated == null) return;
                    Toast.makeText(this, "Catch details saved", Toast.LENGTH_SHORT).show();
                    syncPoint(updated);
                    render("saved");
                })
                .show();
    }

    private EditText catchField(String hint, int inputType) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setHintTextColor(MUTED);
        field.setTextColor(TEXT);
        field.setInputType(inputType);
        field.setSingleLine((inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0);
        field.setPadding(dp(4), dp(10), dp(4), dp(10));
        return field;
    }

    private void chooseCatchPhoto(SavedPoint point) {
        if (point.catchDetails == null) {
            SavedPoint initialized=pointStore.updateCatchDetails(point.id,new CatchDetails("",0,0,"","",false,""));
            if(initialized==null)return;
        }
        pendingCatchPhotoPointId = point.id;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("image/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(picker, REQUEST_CATCH_PHOTO);
    }

    private void saveSelectedCatchPhoto(long pointId, Uri source) {
        Toast.makeText(this, "Saving photo locally…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            File target = null;
            try {
                File directory = new File(getFilesDir(), "catch_photos");
                if (!directory.exists() && !directory.mkdirs()) throw new IllegalStateException("photo directory");
                target = File.createTempFile("catch-" + pointId + "-", ".img", directory);
                try (InputStream input = getContentResolver().openInputStream(source);
                     FileOutputStream output = new FileOutputStream(target)) {
                    if (input == null) throw new IllegalStateException("photo input");
                    byte[] buffer = new byte[8_192];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    output.getFD().sync();
                }
                java.io.FileDescriptor photoDirectory = android.system.Os.open(directory.getAbsolutePath(),
                        android.system.OsConstants.O_RDONLY, 0);
                try { android.system.Os.fsync(photoDirectory); } finally { android.system.Os.close(photoDirectory); }
                SavedPoint latest = pointStore.find(pointId);
                if (latest == null || latest.catchDetails == null) throw new IllegalStateException("catch missing");
                String previous = latest.catchDetails.localPhotoPath;
                String newPhotoPath = target.getAbsolutePath();
                SavedPoint updated = pointStore.ledger().editIfRevision(pointId, latest.revision,
                        point -> point.withCatchDetails(point.catchDetails.withLocalPhotoPath(newPhotoPath)));
                if (updated == null) throw new IllegalStateException("catch update");
                if (!previous.isEmpty() && !previous.equals(target.getAbsolutePath())) {
                    deleteLocalCatchPhoto(previous);
                }
                syncQueue.enqueue(updated);
                runOnUiThread(() -> {
                    if (destroyed) return;
                    Toast.makeText(this, "Catch photo saved on this device", Toast.LENGTH_SHORT).show();
                    if ("saved".equals(screen)) render("saved");
                });
            } catch (Exception error) {
                if (target != null) deleteLocalCatchPhoto(target.getAbsolutePath());
                runOnUiThread(() -> {
                    if (!destroyed) Toast.makeText(this, "Could not save this photo", Toast.LENGTH_SHORT).show();
                });
            }
        }, "fiskentra-catch-photo").start();
    }



    private void deleteLocalCatchPhoto(String path) {
        if (path == null || path.isEmpty()) return;
        try {
            pointStore.ledger().deleteUnreferencedPhoto(new File(getFilesDir(), "catch_photos"), path);
        } catch (Exception ignored) { }
    }

    private static double positiveNumber(String value) {
        try {
            return Math.max(0d, Double.parseDouble(value.trim().replace(',', '.')));
        } catch (Exception ignored) {
            return 0d;
        }
    }

    private static String decimalInput(double value) {
        return String.format(Locale.US, "%s", value);
    }











    private View settingsScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setTag("settingsScroll");
        LinearLayout body = vertical();
        body.setPadding(dp(20), dp(20), dp(20), dp(28));
        scroll.addView(body);

        body.addView(pageTitle("Settings", "FISKENTRA · THIS PHONE"));
        body.addView(spacer(18));

        LinearLayout units = card();
        units.addView(text("MEASUREMENT UNITS", 11, ACCENT, Typeface.BOLD));
        units.addView(text("Speed: km/h or mil/h. Also changes displayed distance, temperature and catch entry units.",
                12, MUTED, Typeface.NORMAL));
        units.addView(spacer(12));
        LinearLayout unitChoices = row();
        boolean imperial = userPreferences.usesImperialUnits();
        Button metric = settingsChoice("METRIC · km/h", !imperial);
        metric.setOnClickListener(v -> {
            userPreferences.setUsesImperialUnits(false);
            render("settings");
        });
        unitChoices.addView(metric, new LinearLayout.LayoutParams(0, dp(48), 1f));
        unitChoices.addView(spaceWide());
        Button imperialChoice = settingsChoice("IMPERIAL · mil/h", imperial);
        imperialChoice.setOnClickListener(v -> {
            userPreferences.setUsesImperialUnits(true);
            render("settings");
        });
        unitChoices.addView(imperialChoice, new LinearLayout.LayoutParams(0, dp(48), 1f));
        units.addView(unitChoices);
        body.addView(units, cardMargins());

        LinearLayout explore = card();
        explore.addView(text("EXPLORE START PAGE", 11, ACCENT, Typeface.BOLD));
        explore.addView(text("Choose what opens when you enter Explore from another tab.",
                12, MUTED, Typeface.NORMAL));
        explore.addView(spacer(12));
        LinearLayout pageChoices = row();
        boolean weatherDefault = userPreferences.defaultWeatherPage();
        Button mapChoice = settingsChoice("MAP", !weatherDefault);
        mapChoice.setOnClickListener(v -> {
            userPreferences.setDefaultWeatherPage(false);
            render("settings");
        });
        pageChoices.addView(mapChoice, new LinearLayout.LayoutParams(0, dp(46), 1f));
        pageChoices.addView(spaceWide());
        Button weatherChoice = settingsChoice("WEATHER", weatherDefault);
        weatherChoice.setOnClickListener(v -> {
            userPreferences.setDefaultWeatherPage(true);
            render("settings");
        });
        pageChoices.addView(weatherChoice, new LinearLayout.LayoutParams(0, dp(46), 1f));
        explore.addView(pageChoices);
        explore.addView(spacer(16));
        explore.addView(text("DEFAULT MAP LAYER", 10, MUTED, Typeface.BOLD));
        explore.addView(spacer(8));
        addSettingsMapLayerRow(explore, new String[] {
                MapTilerMapView.STYLE_OUTDOOR, MapTilerMapView.STYLE_HYBRID
        }, new String[] {"NORMAL", "SATELLITE"});
        body.addView(explore, cardMargins());

        LinearLayout fish = card();
        fish.addView(text("FISHING OUTLOOK", 11, ACCENT, Typeface.BOLD));
        fish.addView(text("Default target fish for the seven-day weather outlook.",
                12, MUTED, Typeface.NORMAL));
        fish.addView(spacer(12));
        fish.addView(text(selectedSpecies, 15, TEXT, Typeface.BOLD));
        fish.addView(spacer(8));
        addSpeciesPickerButton(fish);
        body.addView(fish, cardMargins());

        LinearLayout safety = card();
        safety.addView(text("SAFETY", 11, ACCENT, Typeface.BOLD));
        CheckBox confirmDelete = new CheckBox(this);
        confirmDelete.setText(R.string.ui_confirm_delete);
        confirmDelete.setTextColor(TEXT);
        confirmDelete.setTextSize(13);
        confirmDelete.setChecked(userPreferences.confirmDelete());
        confirmDelete.setOnCheckedChangeListener((button, checked) ->
                userPreferences.setConfirmDelete(checked));
        safety.addView(confirmDelete, matchWrap());
        safety.addView(text("Turning this off deletes the local record immediately. Any server copy sent by an earlier version remains unchanged.",
                11, MUTED, Typeface.NORMAL));
        body.addView(safety, cardMargins());

        LinearLayout future = card();
        future.addView(text("FIELD SERVICES", 11, ACCENT, Typeface.BOLD));
        future.addView(settingLine("GPS / Bluetooth permissions", locationManager.hasPermission()
                && flicManager.hasPermissions() ? "Ready" : "Review"));
        future.addView(settingLine("Forecast providers", "Open-Meteo"));
        future.addView(settingLine("Barometer offset", "0 m"));
        future.addView(settingLine("Safety & SOS", "Coming soon"));
        future.addView(settingLine("News & offline library", "Coming soon"));
        future.addView(settingLine("Help & tutorials", "Quick Start"));
        future.addView(spacer(10));
        LinearLayout fieldActions = row();
        Button maps = smallButton("MAP TOOLS");
        maps.setOnClickListener(v -> render("mapTools"));
        fieldActions.addView(maps, new LinearLayout.LayoutParams(0, dp(44), 1f));
        fieldActions.addView(spaceWide());
        Button permissions = smallButton("PERMISSIONS");
        permissions.setOnClickListener(v -> requestNeededPermissions());
        fieldActions.addView(permissions, new LinearLayout.LayoutParams(0, dp(44), 1f));
        future.addView(fieldActions);
        body.addView(future, cardMargins());

        List<SavedPoint> points = pointStore.all();
        int pending = pendingSyncCount(points);
        LinearLayout data = card();
        data.addView(text("LOCAL DATA", 11, ACCENT, Typeface.BOLD));
        data.addView(spacer(7));
        data.addView(text(points.size() + " saved moments on this phone", 18, TEXT, Typeface.BOLD));
        data.addView(text(syncQueue.accountStatus(), 12, MUTED, Typeface.NORMAL));
        data.addView(text("Point details sync separately. Enable full backup to recover original photos, trips and point links on another phone.", 12, MUTED, Typeface.NORMAL));
        data.addView(text(getString(R.string.data_previous_cloud_notice), 12, MUTED, Typeface.NORMAL));
        data.addView(spacer(12));
        Button sync = smallButton("POINT SYNC");
        sync.setOnClickListener(v -> syncPendingPoints());
        data.addView(sync, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        body.addView(data, cardMargins());

        LinearLayout beta = card();
        beta.addView(text("CLOSED BETA", 11, WARNING, Typeface.BOLD));
        beta.addView(spacer(7));
        beta.addView(text("Check field readiness and share a privacy-safe support report.",
                13, TEXT, Typeface.NORMAL));
        beta.addView(spacer(12));
        Button openBeta = smallButton("OPEN BETA CENTER");
        openBeta.setOnClickListener(v -> render("beta"));
        beta.addView(openBeta, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        body.addView(beta, cardMargins());

        LinearLayout about = card();
        about.addView(text("ABOUT", 11, MUTED, Typeface.BOLD));
        about.addView(text("Fiskentra v" + BuildConfig.VERSION_NAME, 16, TEXT, Typeface.BOLD));
        about.addView(text("Settings are stored only on this phone and work without an account or internet connection.",
                12, MUTED, Typeface.NORMAL));
        about.addView(spacer(12));
        Button quickStart = smallButton("VIEW QUICK START");
        quickStart.setOnClickListener(v -> {
            onboardingReplay = true;
            onboardingStep = 0;
            render("onboarding");
        });
        about.addView(quickStart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        about.addView(spacer(10));
        Button back = smallButton("BACK TO PROFILE");
        back.setOnClickListener(v -> render("profile"));
        about.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        body.addView(about, cardMargins());
        return scroll;
    }

    private View betaScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = vertical();
        body.setPadding(dp(20), dp(20), dp(20), dp(28));
        scroll.addView(body);

        body.addView(pageTitle("Beta Center", "FISKENTRA · CLOSED BETA"));
        body.addView(spacer(10));
        body.addView(text("Use this page before a field test and attach its safe report when something does not work.",
                13, MUTED, Typeface.NORMAL));
        body.addView(spacer(18));

        List<SavedPoint> points = pointStore.all();
        int pending = pendingSyncCount(points);
        boolean locationReady = locationManager.hasPermission();
        boolean bluetoothReady = flicManager.hasPermissions();
        boolean notificationsReady = notificationPermissionReady();
        boolean buttonReady = flicManager.pairedButtonCount() > 0;
        boolean backgroundReady = buttonReady && FiskentraFlicService.isRunning();
        boolean[] checks = new boolean[] {
                locationReady, bluetoothReady, notificationsReady, buttonReady,
                backgroundReady
        };
        int readyCount = 0;
        for (boolean ready : checks) if (ready) readyCount++;

        LinearLayout readiness = card();
        readiness.addView(text("FIELD READINESS", 11, ACCENT, Typeface.BOLD));
        readiness.addView(spacer(7));
        readiness.addView(text(readyCount + " / " + checks.length + " checks ready", 21,
                readyCount == checks.length ? SUCCESS : WARNING, Typeface.BOLD));
        readiness.addView(spacer(8));
        readiness.addView(checkRow(locationReady, "Precise location permission"));
        readiness.addView(checkRow(bluetoothReady, "Nearby devices permission"));
        readiness.addView(checkRow(notificationsReady, "Notification permission"));
        readiness.addView(checkRow(buttonReady, "Flic 2 paired"));
        readiness.addView(checkRow(backgroundReady, "Screen-off capture service active"));
        readiness.addView(text(syncQueue.accountStatus(), 12, MUTED, Typeface.NORMAL));
        readiness.addView(text("Cloud sync and full backup are optional. Full backups include original photos and recorded trips.", 12, MUTED, Typeface.NORMAL));
        readiness.addView(text(getString(R.string.data_previous_cloud_notice), 12, MUTED, Typeface.NORMAL));
        readiness.addView(spacer(14));
        LinearLayout readinessActions = row();
        Button recheck = smallButton("RECHECK NOW");
        recheck.setOnClickListener(v -> runBetaChecks());
        readinessActions.addView(recheck, new LinearLayout.LayoutParams(0, dp(46), 1f));
        readinessActions.addView(spaceWide());
        Button device = smallButton("OPEN DEVICE");
        device.setOnClickListener(v -> render("device"));
        readinessActions.addView(device, new LinearLayout.LayoutParams(0, dp(46), 1f));
        readiness.addView(readinessActions);
        body.addView(readiness, cardMargins());

        LinearLayout report = card();
        report.addView(text("SAFE SUPPORT REPORT", 11, ACCENT, Typeface.BOLD));
        report.addView(spacer(7));
        report.addView(text("Includes app/Android version, permission states, Flic status and item counts.",
                13, TEXT, Typeface.NORMAL));
        report.addView(spacer(7));
        report.addView(text("Never includes coordinates, notes, catches, account email, passwords, tokens, API keys or the phone’s install ID.",
                12, SUCCESS, Typeface.NORMAL));
        report.addView(spacer(14));
        Button share = primaryButton("SHARE BETA REPORT");
        share.setOnClickListener(v -> shareBetaReport());
        report.addView(share, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        body.addView(report, cardMargins());

        LinearLayout expectations = card();
        expectations.addView(text("BETA EXPECTATIONS", 11, WARNING, Typeface.BOLD));
        expectations.addView(spacer(7));
        expectations.addView(text("• Use a completed full backup to restore original photos and trips.\n"
                        + "• Do not clear app data if the journal has not been backed up.\n"
                        + "• Open Fiskentra once after restarting the phone.\n"
                        + "• Force Stop disables background Flic capture until the app is opened again.",
                13, TEXT, Typeface.NORMAL));
        body.addView(expectations, cardMargins());

        LinearLayout privacy = card();
        privacy.addView(text("PRIVACY", 11, MUTED, Typeface.BOLD));
        privacy.addView(text("Fiskentra has no analytics or automatic diagnostic upload in this beta. Sharing a report always requires your action through Android’s share screen.",
                12, MUTED, Typeface.NORMAL));
        privacy.addView(spacer(12));
        Button back = smallButton("BACK TO SETTINGS");
        back.setOnClickListener(v -> render("settings"));
        privacy.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        body.addView(privacy, cardMargins());
        return scroll;
    }

    private void runBetaChecks() {
        if (CloudDataPolicy.accountSyncAvailable()) {
            syncQueue.retryPending(); cloudSyncStatus = syncQueue.accountStatus(); render("beta"); return;
        }
        if (CloudDataPolicy.isLocalOnlyBeta()) {
            cloudConnected = false;
            cloudStatus = getString(R.string.data_cloud_transfer_disabled);
            cloudSyncStatus = getString(R.string.data_local_beta);
            render("beta");
            return;
        }
        cloudConnected = false;
        cloudStatus = "Checking Fiskentra cloud…";
        syncQueue.retryPending();
        render("beta");
        supabaseConnection.check((connected, message) -> runOnUiThread(() -> {
            if (destroyed) return;
            cloudConnected = connected;
            cloudStatus = message;
            if ("beta".equals(screen)) render("beta");
        }));
    }

    private void shareBetaReport() {
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT,
                "Fiskentra v" + BuildConfig.VERSION_NAME + " beta report");
        share.putExtra(Intent.EXTRA_TEXT, betaReport());
        try {
            startActivity(Intent.createChooser(share, "Share Fiskentra beta report"));
        } catch (RuntimeException error) {
            Toast.makeText(this, "No app is available to share the report",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void stopBackgroundServiceIfIdle() {
        if (getSharedPreferences("field_map", MODE_PRIVATE).contains("nav_lat")) return;
        if (trackStore != null && trackStore.isActive()) return;
        if (flicManager != null && flicManager.pairedButtonCount() > 0) return;
        if (hazardAlerts.isMonitoringNeeded() && locationManager.isEnabled()) return;
        FiskentraFlicService.stop(this);
    }

    private String betaReport() {
        List<SavedPoint> points = pointStore.all();
        SimpleDateFormat time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US);
        time.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        StringBuilder report = new StringBuilder();
        report.append("Fiskentra closed beta report\n");
        report.append("Generated: ").append(time.format(new Date())).append('\n');
        report.append("App: ").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(") ")
                .append(BuildConfig.BUILD_TYPE).append('\n');
        report.append("Android: ").append(Build.VERSION.SDK_INT).append('\n');
        report.append("Device: ").append(safeDiagnostic(Build.MANUFACTURER)).append(' ')
                .append(safeDiagnostic(Build.MODEL)).append('\n');
        report.append("Locale: ").append(Locale.getDefault().toLanguageTag()).append("\n\n");
        report.append("Location permission: ").append(locationManager.hasPermission()).append('\n');
        report.append("Nearby devices permission: ").append(flicManager.hasPermissions()).append('\n');
        report.append("Notification permission: ").append(notificationPermissionReady()).append('\n');
        report.append("Flic paired: ").append(flicManager.pairedButtonCount() > 0).append('\n');
        report.append("Flic connected: ").append(flicConnected).append('\n');
        report.append("Background capture: ").append(FiskentraFlicService.isRunning()).append('\n');
        report.append("Account point sync: ").append(syncQueue.transferEnabled() ? "connected" : "not connected").append('\n');
        report.append("Cloud backup verified: false\n");
        report.append("Signed in: ").append(authManager.isSignedIn()).append('\n');
        report.append("Saved moments: ").append(points.size()).append('\n');
        report.append("Pending sync: ").append(pendingSyncCount(points)).append('\n');
        report.append("Fishing sessions: ").append(fishingDayStore.all().size()).append('\n');
        report.append("Track active: ").append(trackStore.isActive()).append('\n');
        report.append("Track points: ").append(trackStore.points().size()).append("\n\n");
        report.append("Excluded: coordinates, notes, catch details, email, credentials, tokens, API keys and install ID.\n");
        return report.toString();
    }

    private boolean notificationPermissionReady() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static String safeDiagnostic(String value) {
        return value == null ? "unknown" : value.replace('\n', ' ').replace('\r', ' ').trim();
    }

    private Button settingsChoice(String label, boolean selected) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(10);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        button.setTextColor(selected ? Palette.ON_ACCENT : TEXT);
        button.setBackground(roundRect(selected ? ACCENT : SURFACE_2, BORDER, 1, 7));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(8), 0, dp(8), 0);
        return button;
    }

    private void addSettingsMapLayerRow(LinearLayout parent, String[] styles, String[] labels) {
        LinearLayout choices = row();
        for (int index = 0; index < styles.length; index++) {
            if (index > 0) choices.addView(spaceWide());
            String style = styles[index];
            Button choice = settingsChoice(labels[index], style.equals(selectedMapStyle));
            choice.setOnClickListener(v -> {
                selectedMapStyle = style;
                mapPrefs.edit().putString(MAP_STYLE, style).apply();
                render("settings");
            });
            choices.addView(choice, new LinearLayout.LayoutParams(0, dp(44), 1f));
        }
        parent.addView(choices);
    }

    private void addSpeciesPickerButton(LinearLayout parent) {
        Button choice = settingsChoice("CHOOSE SPECIES", false);
        choice.setOnClickListener(v -> design.showFishPicker(v, selectedSpecies));
        parent.addView(choice, new LinearLayout.LayoutParams(-1, dp(44)));
    }



    private void submitAuthForm(boolean signup, boolean recover, EditText name,
                                EditText email, EditText password, EditText confirm) {
        String emailValue = email.getText().toString().trim();
        authEmailDraft = emailValue;
        if (!validEmail(emailValue)) {
            email.setError("Enter a valid email address");
            return;
        }
        if (recover) {
            startAuthAction("Sending reset email…");
            authManager.requestPasswordReset(emailValue, this::finishAuthAction);
            return;
        }
        String passwordValue = password.getText().toString();
        if (passwordValue.length() < 8) {
            password.setError("Use at least 8 characters");
            return;
        }
        String nameValue = name == null ? "" : name.getText().toString().trim();
        authNameDraft = nameValue;
        if (signup && (nameValue.isEmpty() || nameValue.length() > 50)) {
            name.setError("Use 1–50 characters");
            return;
        }
        if (signup && !passwordValue.equals(confirm.getText().toString())) {
            confirm.setError("Passwords do not match");
            return;
        }
        startAuthAction(signup ? "Creating account…" : "Signing in…");
        if (signup) authManager.signUp(emailValue, passwordValue, nameValue, this::finishAuthAction);
        else authManager.signIn(emailValue, passwordValue, this::finishAuthAction);
    }

    private void resendConfirmation(EditText email) {
        String value = email.getText().toString().trim();
        authEmailDraft = value;
        if (!validEmail(value)) {
            email.setError("Enter your account email first");
            return;
        }
        startAuthAction("Sending confirmation email…");
        authManager.resendConfirmation(value, this::finishAuthAction);
    }

    private View passwordResetCard() {
        LinearLayout form = card();
        form.addView(text("SET A NEW PASSWORD", 11, ACCENT, Typeface.BOLD));
        form.addView(spacer(7));
        form.addView(text("Your reset link is verified. Choose a new password for this account.",
                13, TEXT, Typeface.NORMAL));
        form.addView(spacer(14));
        EditText password = authField("New password · at least 8 characters",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText confirm = authField("Confirm new password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(password, matchWrap());
        form.addView(spacer(10));
        form.addView(confirm, matchWrap());
        form.addView(spacer(14));
        Button save = primaryButton(authBusy ? "SAVING…" : "SAVE NEW PASSWORD");
        save.setEnabled(!authBusy);
        save.setOnClickListener(v -> {
            String value = password.getText().toString();
            if (value.length() < 8) {
                password.setError("Use at least 8 characters");
                return;
            }
            if (!value.equals(confirm.getText().toString())) {
                confirm.setError("Passwords do not match");
                return;
            }
            startAuthAction("Changing password…");
            authManager.updatePassword(value, (success, message) -> {
                if (success) authFormMode = "landing";
                finishAuthAction(success, message);
            });
        });
        form.addView(save, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        return form;
    }

    private void openAuthForm(String mode) {
        authFormMode = mode;
        authStatusError = false;
        authStatus = "landing".equals(mode) ? "Local mode · sign in is optional" : "";
        render("profile");
    }

    private void startAuthAction(String message) {
        authBusy = true;
        authStatusError = false;
        authStatus = message;
        render("profile");
    }

    private void showDisplayNameDialog(String currentName) {
        EditText name = authField("Display name", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setText(currentName);
        name.setSelection(name.length());
        LinearLayout form = vertical();
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(name, matchWrap());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Edit profile")
                .setView(form)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("SAVE", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String value = name.getText().toString().trim();
                    if (value.isEmpty() || value.length() > 50) {
                        name.setError("Use 1–50 characters");
                        return;
                    }
                    dialog.dismiss();
                    authBusy = true;
                    authStatus = "Updating profile…";
                    render("profile");
                    authManager.updateDisplayName(value, this::finishAuthAction);
                }));
        dialog.show();
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setTitle("Sign out?")
                .setMessage("Local saved points, the journal and Flic pairing will remain on this phone.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("SIGN OUT", (dialog, which) -> {
                    authBusy = true;
                    authStatus = "Signing out…";
                    render("profile");
                    authManager.signOut(this::finishAuthAction);
                })
                .show();
    }

    private void finishAuthAction(boolean success, String message) {
        runOnUiThread(() -> {
            if (destroyed) return;
            authBusy = false;
            authStatus = message;
            authStatusError = !success;
            if (success) syncQueue.retryPending();
            if (success && "signup".equals(authFormMode) && authManager.session() == null) {
                authFormMode = "checkEmail";
            } else if (success && "recover".equals(authFormMode)) {
                authFormMode = "resetSent";
            } else if (success && "reset".equals(authFormMode)) {
                authFormMode = "landing";
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            render("profile");
        });
    }

    private static boolean isAuthRedirect(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        return data != null && "com.fiskentra.app".equalsIgnoreCase(data.getScheme())
                && "auth".equalsIgnoreCase(data.getHost());
    }

    private void handleAuthRedirect(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        if (data == null) return;
        Intent consumed = new Intent(intent);
        consumed.setData(null);
        setIntent(consumed);
        boolean recovery = "recovery".equalsIgnoreCase(authLinkValue(data, "type"));
        authFormMode = recovery ? "reset" : "landing";
        authBusy = true;
        authStatusError = false;
        authStatus = recovery ? "Verifying reset link…" : "Verifying email…";
        render("profile");
        authManager.completeAuthRedirect(data, (success, message) -> runOnUiThread(() -> {
            if (destroyed) return;
            authBusy = false;
            authStatus = message;
            authStatusError = !success;
            if (!success && recovery) authFormMode = "recover";
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            render("profile");
        }));
    }

    private static String authLinkValue(Uri uri, String key) {
        String query = uri.getQueryParameter(key);
        if (query != null && !query.isEmpty()) return query;
        String fragment = uri.getFragment();
        if (fragment == null || fragment.isEmpty()) return "";
        for (String part : fragment.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && key.equals(Uri.decode(pair[0]))) return Uri.decode(pair[1]);
        }
        return "";
    }

    private EditText authField(String hint, int inputType) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setHintTextColor(MUTED);
        field.setTextColor(TEXT);
        field.setTextSize(14);
        field.setSingleLine(true);
        field.setInputType(inputType);
        field.setPadding(dp(13), dp(11), dp(13), dp(11));
        field.setBackground(roundRect(SURFACE_2, BORDER, 1, 7));
        return field;
    }

    private static boolean validEmail(String value) {
        int at = value.indexOf('@');
        return at > 0 && at < value.length() - 3 && value.indexOf('.', at) > at + 1;
    }



    private View checkRow(boolean ready, String label) {
        LinearLayout row = row(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dp(8), 0, dp(8));
        TextView icon = text(ready ? "✓" : "→", 14, ready ? ACCENT : MUTED, Typeface.BOLD);
        row.addView(icon, new LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(text(label, 13, ready ? TEXT : MUTED, Typeface.NORMAL));
        return row;
    }

    public boolean saveCurrentMoment(String source) {
        Location location = lastLocation != null ? lastLocation : locationManager.getLastLocation();
        try {
            SavedPoint point = pointStore.capture(java.util.UUID.randomUUID().toString(),
                    System.currentTimeMillis(), pointStore.currentTripId(), source, "",
                    locationManager.hasPermission() && locationManager.isEnabled() ? location : null);
            Toast.makeText(this, getString(point.hasLocation() ? R.string.data_saved_device : R.string.data_no_location), Toast.LENGTH_SHORT).show();
            syncPoint(point);
            fillCatchBiteScores();
            if (point.hasLocation()) try { enrichWeatherThenSync(point); }
            catch (RuntimeException ignored) { /* Enrichment cannot change the successful capture result. */ }
            if ("map".equals(screen)) updateField(); else if ("saved".equals(screen) || "log".equals(screen)) render(screen);
            return true;
        } catch (RuntimeException error) {
            Toast.makeText(this, R.string.data_save_failed, Toast.LENGTH_LONG).show();
            return false;
        }
    }

    /** Main thread only; it outlives this screen so that its pauses do too. */
    private static final PastWeather.Schedule WEATHER_FILL = new PastWeather.Schedule();
    private static final java.util.Set<String> WEATHER_ASKED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private void enrichWeatherThenSync(SavedPoint point) {
        if (point == null || !point.hasLocation()) return;
        weatherClient.fetch(point.latitude, point.longitude, (weather, weatherMessage) -> {
            SavedPoint updated;
            // Nothing is written when the point was moved, deleted or given weather in the meantime.
            try { updated = weather == null ? pointStore.find(point.id)
                    : pointStore.fillWeather(point.id, point.latitude, point.longitude, weather); }
            catch (RuntimeException failure) { return; }
            if (updated == null) return;
            if (destroyed) return;
            SavedPoint ready = updated;
            runOnUiThread(() -> {
                syncPoint(ready);
                if (weather != null && "map".equals(screen)) { updateField(); return; }
                if (weather != null && ("saved".equals(screen) || "map".equals(screen)
                        || "log".equals(screen) || "home".equals(screen))) {
                    render(screen);
                }
            });
        });
    }

    /**
     * Saves the bite outlook with recent catches that have none, from the forecast that is already on the phone.
     * It never loads anything, and a failure only leaves the catch without an outlook.
     */
    private void fillCatchBiteScores() {
        WeatherForecast shown = weatherForecast;
        dataIo.execute(() -> {
            try {
                long oldest = System.currentTimeMillis() - CatchOutlook.MAX_AGE_MILLIS;
                WeatherForecast forecast = shown;
                boolean changed = false;
                for (SavedPoint point : pointStore.all()) {
                    // A GPX file may carry no time, and its points then get the time of the import.
                    if (!POINT_TYPE_CATCH.equals(point.type) || point.biteScores != null || !point.hasLocation()
                            || point.timestamp < oldest || "gpx".equals(point.locationSource)) continue;
                    if (forecast == null) forecast = weatherClient.lastSavedForecast();
                    if (forecast == null) return;
                    SavedPoint updated = pointStore.fillBiteScores(point.id, CatchOutlook.at(forecast,
                            point.latitude, point.longitude, point.timestamp, DesignScreens.waterReading(this,
                                    point.latitude, point.longitude, point.timestamp)));
                    if (updated == null) continue;
                    syncQueue.enqueue(updated);
                    changed = true;
                }
                if (changed) runOnUiThread(() -> {
                    if (!destroyed && ("saved".equals(screen) || "log".equals(screen))) render(screen);
                });
            } catch (RuntimeException ignored) { /* The catch itself is already saved. */ }
        });
    }

    /**
     * Saves the bite outlook of every hour with recently finished trips that have none, whether or not anything was
     * caught. Like for catches, it uses only the forecast on the phone and never recomputes a saved outlook.
     */
    private void fillTripBiteScores() {
        WeatherForecast shown = weatherForecast;
        String fish = selectedSpecies;
        dataIo.execute(() -> {
            try {
                long oldest = System.currentTimeMillis() - CatchOutlook.MAX_AGE_MILLIS;
                WeatherForecast forecast = shown;
                for (FishingDay day : fishingDayStore.all()) {
                    if (day.isActive() || day.biteScores != null || !day.cloudIdentity.isEmpty() || day.endedAt < oldest) continue;
                    if (forecast == null) forecast = weatherClient.lastSavedForecast();
                    if (forecast == null) return;
                    List<double[]> positions = day.route.isEmpty() ? savedPositions(day) : day.route;
                    TripBiteScores scores = TripOutlook.of(forecast, positions, day.startedAt, day.endedAt,
                            (latitude, longitude, millis) -> DesignScreens.waterReading(this, latitude, longitude, millis), fish);
                    FishingDay updated = fishingDayStore.fillBiteScores(day.id, scores);
                    if (updated == null) continue;
                    runOnUiThread(() -> {
                        if (destroyed || designSummaryDay == null || designSummaryDay.id != updated.id) return;
                        designSummaryDay = updated;
                        if ("tripSummary".equals(screen)) render(screen);
                    });
                }
            } catch (RuntimeException ignored) { /* The trip itself is already saved. */ }
        });
    }

    /**
     * Adds weather to saved points and finished trips whose own request failed when they were saved: a few requests,
     * one at a time, when the app or the journal is opened. Only the weather of an entry changes.
     */
    private void fillMissingWeather() {
        if (!WEATHER_FILL.start(android.os.SystemClock.elapsedRealtime())) return;
        dataIo.execute(() -> {
            List<PastWeather.Gap> gaps = new ArrayList<>();
            try {
                List<SavedPoint> points = new ArrayList<>();
                for (SavedPoint point : pointStore.all()) if (!syncQueue.belongsToOther(point)) points.add(point);
                List<FishingDay> trips = new ArrayList<>();
                for (FishingDay day : fishingDayStore.all())
                    if (!trackStore.isActive() || !FishingDayStore.sameTrip(day.startedAt, trackStore.startedAt())) trips.add(day);
                java.util.Set<String> unanswered = unansweredWeather().getStringSet("questions", java.util.Collections.emptySet());
                for (PastWeather.Gap gap : PastWeather.gaps(points, trips, System.currentTimeMillis()))
                    if (!unanswered.contains(gap.question()) && !WEATHER_ASKED.contains(gap.question())) gaps.add(gap);
            } catch (RuntimeException ignored) { /* The entries themselves are already saved. */ }
            fillWeather(gaps, 0, false);
        });
    }

    private void fillWeather(List<PastWeather.Gap> gaps, int requests, boolean changed) {
        if (gaps.isEmpty() || destroyed || !PastWeather.Schedule.mayAsk(requests)) {
            weatherFilled(PastWeather.Result.ANSWERED, changed);
            return;
        }
        PastWeather.Gap first = gaps.get(0);
        try {
            weatherClient.fetchPast(first, (result, answer) -> {
                if (answer == null) { weatherFilled(result, changed); return; }
                dataIo.execute(() -> {
                    boolean added = changed;
                    List<PastWeather.Gap> rest = new ArrayList<>();
                    for (PastWeather.Gap gap : gaps) {
                        if (gap.sameRequest(first)) added |= fillWeather(gap, answer);
                        else rest.add(gap);
                    }
                    fillWeather(rest, requests + 1, added);
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException closed) {
            weatherFilled(PastWeather.Result.FAILED, changed);
        }
    }

    private boolean fillWeather(PastWeather.Gap gap, org.json.JSONObject answer) {
        try {
            WeatherSnapshot weather = PastWeather.at(answer, gap.time);
            if (weather == null) {
                // An hour without data is not asked about again: for good when it is old, else until the next start.
                WEATHER_ASKED.add(gap.question());
                if (gap.finalAnswer(answer, System.currentTimeMillis())) {
                    java.util.Set<String> questions = new java.util.HashSet<>(
                            unansweredWeather().getStringSet("questions", java.util.Collections.emptySet()));
                    questions.add(gap.question());
                    unansweredWeather().edit().putStringSet("questions", questions).apply();
                }
                return false;
            }
            if (gap.trip) return fishingDayStore.fillWeather(gap.id, weather, gap.start) != null;
            SavedPoint updated = pointStore.fillWeather(gap.id, gap.latitude, gap.longitude, weather);
            if (updated != null) syncQueue.refresh(updated);
            return updated != null;
        } catch (RuntimeException ignored) { return false; /* The entry stays as it was. */ }
    }

    private SharedPreferences unansweredWeather() { return getSharedPreferences("fiskentra_past_weather", MODE_PRIVATE); }

    private void weatherFilled(PastWeather.Result last, boolean changed) {
        runOnUiThread(() -> {
            WEATHER_FILL.done(android.os.SystemClock.elapsedRealtime(), last);
            if (changed && !destroyed && ("saved".equals(screen) || "log".equals(screen))) render(screen);
        });
    }

    /** A fishing day started without track recording has no route, but its saved points show where it was. */
    private List<double[]> savedPositions(FishingDay day) {
        List<double[]> positions = new ArrayList<>();
        for (SavedPoint point : pointStore.all())
            if (point.hasLocation() && !"gpx".equals(point.locationSource)
                    && point.timestamp >= day.startedAt && point.timestamp <= day.endedAt)
                positions.add(new double[]{point.latitude, point.longitude, point.timestamp});
        return positions;
    }

    private void refreshPointWeather(SavedPoint point) {
        if (!point.hasLocation()) { setPointLocation(point); return; }
        Toast.makeText(this, "Getting weather for this point…", Toast.LENGTH_SHORT).show();
        weatherClient.fetch(point.latitude, point.longitude, (weather, message) -> {
            if (destroyed) return;
            if (weather == null) {
                runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show());
                return;
            }
            SavedPoint updated = pointStore.updateWeather(point.id, weather);
            runOnUiThread(() -> {
                Toast.makeText(this, "Weather updated · " + weatherSummary(weather),
                        Toast.LENGTH_SHORT).show();
                if (updated != null && shouldSync(updated.id)) syncPoint(updated);
                render("saved");
            });
        });
    }

    private void captureFishingDayWeather(FishingDay day, boolean start) {
        Location location = lastLocation != null ? lastLocation : locationManager.getLastLocation();
        if (location == null) {
            Toast.makeText(this, "Weather needs a GPS fix", Toast.LENGTH_SHORT).show();
            return;
        }
        weatherClient.fetch(location.getLatitude(), location.getLongitude(), (weather, message) -> {
            if (destroyed) return;
            if (weather == null) {
                runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show());
                return;
            }
            if (start) fishingDayStore.updateStartWeather(day.id, weather);
            else fishingDayStore.updateEndWeather(day.id, weather);
            runOnUiThread(() -> {
                if ("log".equals(screen) || "home".equals(screen)) render(screen);
            });
        });
    }

    private void captureTripWeather(boolean start, long tripId) {
        Location location = lastLocation != null ? lastLocation : locationManager.getLastLocation();
        if (location == null) return;
        weatherClient.fetch(location.getLatitude(), location.getLongitude(), (weather, message) -> {
            if (destroyed) return;
            if (weather == null) return;
            if (trackStore.startedAt() != tripId) return;
            if (start) trackStore.updateStartWeather(weather);
            else trackStore.updateEndWeather(weather);
            runOnUiThread(() -> {
                if ("home".equals(screen)) render("home");
            });
        });
    }

    private void syncPoint(SavedPoint point) {
        if (CloudDataPolicy.accountSyncAvailable()) {
            cloudSyncStatus = syncQueue.pointStatus(point);
            syncQueue.enqueue(point);
            if ("home".equals(screen) || "saved".equals(screen) || "device".equals(screen)) render(screen);
            return;
        }
        if (CloudDataPolicy.isLocalOnlyBeta()) {
            cloudSyncStatus = getString(R.string.data_local_beta);
            syncQueue.enqueue(point);
            if ("home".equals(screen) || "saved".equals(screen) || "device".equals(screen)) render(screen);
            return;
        }
        boolean online = syncQueue.hasValidatedInternet();
        cloudSyncStatus = online
                ? "Latest point queued for automatic sync"
                : "Latest point saved locally · automatic retry queued";
        syncQueue.enqueue(point);
        if ("home".equals(screen) || "saved".equals(screen) || "device".equals(screen)) render(screen);
    }

    private void syncPendingPoints() {
        if (CloudDataPolicy.accountSyncAvailable()) {
            if (!syncQueue.hasAccount()) {
                Toast.makeText(this, "Sign in to sync or restore points and details", Toast.LENGTH_LONG).show();
                render("profile");
                return;
            }
            LinearLayout actions = vertical(); actions.setPadding(dp(20), dp(12), dp(20), dp(8));
            actions.addView(text(backupManager.status(), 14, TEXT, Typeface.NORMAL));
            actions.addView(text(getString(R.string.backup_scope_notice), 13, MUTED, Typeface.NORMAL));
            Button fullBackup = primaryButton(getString(R.string.backup_all_action));
            Button fullRestore = smallButton(getString(R.string.backup_restore_action));
            actions.addView(fullBackup, matchWrap()); actions.addView(fullRestore, matchWrap());
            Button pauseBackup = smallButton(getString(R.string.backup_pause_action));
            if (backupManager.enabled()) actions.addView(pauseBackup, matchWrap());
            actions.addView(text(getString(R.string.backup_point_sync_notice), 12, MUTED, Typeface.NORMAL));
            Button upload = smallButton(getString(R.string.backup_points_upload));
            upload.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_cloud_upload, 0, 0, 0);
            Button restore = smallButton(getString(R.string.backup_points_restore));
            restore.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_cloud_download, 0, 0, 0);
            actions.addView(upload, matchWrap()); actions.addView(restore, matchWrap());
            ScrollView actionScroll = new ScrollView(this); actionScroll.addView(actions);
            AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.backup_dialog_title).setView(actionScroll)
                    .setNegativeButton("CANCEL", null)
                    .setNeutralButton(R.string.data_retry, (d, w) -> { syncQueue.retryPending(); if (backupManager.enabled()) backupManager.backup(backupResult()); })
                    .create();
            com.fiskentra.app.backend.SupabasePointSync.Listener result = (ok, message) -> runOnUiThread(() -> {
                if (destroyed) return; cloudSyncStatus = message; Toast.makeText(this, message, Toast.LENGTH_LONG).show(); render(screen);
            });
            upload.setOnClickListener(v -> { dialog.dismiss(); syncQueue.syncWithCurrentAccount(result); });
            restore.setOnClickListener(v -> { dialog.dismiss(); syncQueue.restoreFromCurrentAccount(result); });
            fullBackup.setOnClickListener(v -> { dialog.dismiss(); backupManager.backup(backupResult()); });
            fullRestore.setOnClickListener(v -> { dialog.dismiss(); showCloudBackups("", ""); });
            pauseBackup.setOnClickListener(v -> { dialog.dismiss(); backupManager.pause(backupResult()); });
            dialog.show();
            return;
        }
        if (CloudDataPolicy.isLocalOnlyBeta()) {
            cloudSyncStatus = getString(R.string.data_local_beta);
            new AlertDialog.Builder(this).setTitle(R.string.data_local_storage_title)
                    .setMessage(getString(R.string.data_cloud_transfer_disabled) + "\n\n"
                            + getString(R.string.data_previous_cloud_notice) + "\n\n"
                            + getString(R.string.data_local_account_notice))
                    .setPositiveButton("OK", null).show();
            return;
        }
        List<SavedPoint> points = pointStore.all();
        int pending = pendingSyncCount(points);
        if (pending == 0) {
            cloudSyncStatus = getString(R.string.data_no_cloud_operations);
            Toast.makeText(this, R.string.data_no_cloud_operations, Toast.LENGTH_LONG).show();
            render("saved");
            return;
        }
        if (!syncQueue.hasValidatedInternet()) {
            cloudSyncStatus = pending + (pending == 1
                    ? " local point queued · waiting for internet"
                    : " local points queued · waiting for internet");
            Toast.makeText(this, "Offline · automatic retry is ready", Toast.LENGTH_SHORT).show();
        } else {
            cloudSyncStatus = "Syncing " + pending
                    + (pending == 1 ? " local point…" : " local points…");
            Toast.makeText(this, "Automatic sync started", Toast.LENGTH_SHORT).show();
            syncQueue.retryPending();
        }
        render("saved");
    }

    private AccountBackupManager.Listener backupResult() {
        return (complete, message) -> runOnUiThread(() -> {
            if (destroyed) return;
            cloudSyncStatus = message;
            new AlertDialog.Builder(this).setTitle(complete ? R.string.backup_result_title : R.string.backup_attention_title)
                    .setMessage(message).setPositiveButton(android.R.string.ok, null).show();
            render(screen);
        });
    }

    private void showCloudBackups(String beforeTime, String beforeId) {
        AlertDialog loading = new AlertDialog.Builder(this).setTitle(R.string.backup_restore_action)
                .setMessage(R.string.backup_loading_history).setNegativeButton(android.R.string.cancel, null).create();
        loading.show();
        backupManager.list(beforeTime, beforeId, (rows, error) -> runOnUiThread(() -> {
            if (destroyed || !loading.isShowing()) return;
            loading.dismiss();
            if (!error.isEmpty()) { new AlertDialog.Builder(this).setTitle(R.string.backup_attention_title).setMessage(error).setPositiveButton(android.R.string.ok, null).show(); return; }
            LinearLayout list = vertical(); list.setPadding(dp(18), dp(12), dp(18), dp(8));
            if (rows.length() == 0) list.addView(text(getString(R.string.backup_no_history), 14, TEXT, Typeface.NORMAL));
            AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(R.string.backup_choose_copy);
            ScrollView scroll = new ScrollView(this); scroll.addView(list); builder.setView(scroll).setNegativeButton(android.R.string.cancel, null);
            AlertDialog choices = builder.create();
            for (int i = 0; i < rows.length(); i++) {
                org.json.JSONObject row = rows.optJSONObject(i); if (row == null) continue;
                String id = row.optString("backup_id"), created = row.optString("created_at");
                org.json.JSONObject counts = row.optJSONObject("counts");
                int points = counts == null ? 0 : counts.optInt("points"), photos = counts == null ? 0 : counts.optInt("photos"), trips = counts == null ? 0 : counts.optInt("trips");
                String date;
                try { date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                        .format(new Date(java.time.OffsetDateTime.parse(created).toInstant().toEpochMilli())); }
                catch (Exception invalidTime) { date = getString(R.string.backup_saved_copy); }
                String summary = getString(R.string.backup_counts,
                        getResources().getQuantityString(R.plurals.backup_point_count, points, points),
                        getResources().getQuantityString(R.plurals.backup_photo_count, photos, photos),
                        getResources().getQuantityString(R.plurals.backup_trip_count, trips, trips));
                String label = getString(R.string.backup_copy_label, date, row.optString("device_label", getString(R.string.backup_other_phone)), summary);
                Button choose = smallButton(label); choose.setAllCaps(false); choose.setSingleLine(false); choose.setMinHeight(dp(80));
                list.addView(choose, matchWrap());
                choose.setOnClickListener(v -> {
                    choices.dismiss();
                    new AlertDialog.Builder(this).setTitle(R.string.backup_restore_confirm_title)
                            .setMessage(getString(R.string.backup_restore_confirm, label))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.backup_restore_confirm_action, (d, w) -> backupManager.restore(id, backupResult())).show();
                });
            }
            if (rows.length() == 30) {
                org.json.JSONObject last = rows.optJSONObject(rows.length() - 1);
                if (last != null) {
                    Button older = smallButton(getString(R.string.backup_older_copies)); list.addView(older, matchWrap());
                    older.setOnClickListener(v -> { choices.dismiss(); showCloudBackups(last.optString("created_at"), last.optString("backup_id")); });
                }
            }
            choices.show();
        }));
    }

    private void deletePoint(SavedPoint point) {
        String requestedScreen = screen;
        syncQueue.delete(point, (deleted, message) -> runOnUiThread(() -> {
            if (destroyed) return;
            if (deleted) {
                if (selectedMapPointId == point.id) selectedMapPointId = -1L;
                cloudSyncStatus = message;
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            if ("map".equals(screen)) updateField(); else if (screen.equals(requestedScreen)) render(screen);
        }));
    }

    private int pendingSyncCount(List<SavedPoint> points) { return syncQueue.pendingCount(); }
    private boolean shouldSync(long pointId) {
        String value = syncQueue.state(pointId);
        return !"synced".equals(value) && !"local".equals(value);
    }

    private void showPointDetails(SavedPoint point) {
        SavedPoint latest = pointStore.find(point.id);
        if (latest == null) return;
        String location = latest.hasLocation() ? formatCoords(latest.latitude, latest.longitude)
                + "\n" + latest.locationSource + " · " + new java.util.Date(latest.locatedAtUtc)
                : getString(R.string.data_no_location);
        String details = (latest.title.isEmpty() ? latest.type : latest.title) + "\n"
                + new java.util.Date(latest.timestamp) + "\n" + location + "\n\n"
                + (latest.note == null ? "" : latest.note) + "\n"
                + (latest.catchDetails == null ? "" : latest.catchDetails.summary()) + "\n\n"
                + syncQueue.pointStatus(latest);
        new AlertDialog.Builder(this).setTitle(R.string.data_details).setMessage(details)
                .setPositiveButton(R.string.data_edit, (d, w) -> new DesignHost().point(latest, "edit"))
                .setNeutralButton(R.string.data_trip, (d, w) -> choosePointTrip(latest))
                .setNegativeButton(R.string.data_cancel, null).show();
    }

    private void choosePointTrip(SavedPoint point) {
        List<FishingDay> trips = fishingDayStore.all();
        String[] labels = new String[trips.size() + 1]; labels[0] = getString(R.string.data_unassigned);
        for (int i = 0; i < trips.size(); i++) labels[i + 1] = new java.util.Date(trips.get(i).startedAt).toString();
        new AlertDialog.Builder(this).setTitle(R.string.data_trip).setItems(labels, (d, index) -> {
            dataIo.execute(() -> {
                try {
                    pointStore.setTripId(point.id, index == 0 ? 0 : trips.get(index - 1).id);
                    runOnUiThread(() -> { if (!destroyed) { if ("map".equals(screen)) updateField(); else render(screen); } });
                } catch (RuntimeException error) { runOnUiThread(() -> Toast.makeText(this, R.string.data_save_failed, Toast.LENGTH_LONG).show()); }
            });
        }).setNegativeButton(R.string.data_cancel, null).show();
    }

    private void setPointLocation(SavedPoint point) {
        EditText coordinates = new EditText(this);
        coordinates.setHint("Latitude, longitude");
        coordinates.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.data_set_location)
                .setMessage(R.string.data_location_help).setView(coordinates)
                .setPositiveButton(R.string.data_save, null)
                .setNeutralButton(R.string.data_use_current_fix, (d, w) -> {
                    Location fix = lastLocation == null ? null : new Location(lastLocation);
                    if (!FiskentraLocationManager.isFresh(fix)) { Toast.makeText(this, R.string.data_no_location, Toast.LENGTH_LONG).show(); return; }
                    new AlertDialog.Builder(this).setTitle(R.string.data_set_location).setMessage(R.string.data_late_fix_confirm)
                            .setPositiveButton(R.string.data_save, (confirm, which) -> persistPointLocation(point,
                                    fix.getLatitude(), fix.getLongitude(), fix.getTime(), fix.hasAccuracy() ? fix.getAccuracy() : Double.NaN, "confirmed_later_gps"))
                            .setNegativeButton(R.string.data_cancel, null).show();
                }).setNegativeButton(R.string.data_cancel, null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String[] values = coordinates.getText().toString().trim().split("[,;\\s]+");
                if (values.length != 2) throw new IllegalArgumentException();
                double lat = Double.parseDouble(values[0]), lon = Double.parseDouble(values[1]);
                if (!com.fiskentra.app.model.FieldNavigation.validCoordinate(lat, lon)) throw new IllegalArgumentException();
                persistPointLocation(point, lat, lon, System.currentTimeMillis(), Double.NaN, "manual"); dialog.dismiss();
            } catch (RuntimeException error) { coordinates.setError(getString(R.string.data_invalid_coordinates)); }
        }));
        dialog.show();
    }

    private void persistPointLocation(SavedPoint point, double lat, double lon, long time, double accuracy, String source) {
        dataIo.execute(() -> {
            try {
                SavedPoint updated = pointStore.setLocation(point.id, lat, lon, time, accuracy, source);
                if (updated != null) syncQueue.enqueue(updated);
                fillCatchBiteScores();
                runOnUiThread(() -> { if (!destroyed) { if ("map".equals(screen)) updateField(); else render(screen); } });
            } catch (RuntimeException error) { runOnUiThread(() -> Toast.makeText(this, R.string.data_save_failed, Toast.LENGTH_LONG).show()); }
        });
    }

    private void openPointOnMap(SavedPoint point) {
        if (!point.hasLocation()) { setPointLocation(point); return; }
        selectedMapPointId = point.id;
        showingWeatherPage = false;
        Toast.makeText(this, "Opening saved point on map", Toast.LENGTH_SHORT).show();
        render("map");
    }

    private SavedPoint selectedMapPoint() {
        if (selectedMapPointId < 0) { return null; }
        for (SavedPoint point : pointStore.all()) {
            if (point.id == selectedMapPointId) return point;
        }
        selectedMapPointId = -1L;
        return null;
    }


    private void clearSyncState(long pointId) {
        syncPrefs.edit()
                .remove(syncKey(pointId, "state"))
                .remove(syncKey(pointId, "message"))
                .remove(syncKey(pointId, "updated_at"))
                .apply();
    }


    private String syncLabel(long pointId) { return syncQueue.pointStatus(pointStore.find(pointId)); }

    private int syncColor(long pointId) {
        String value = syncQueue.state(pointId);
        if ("synced".equals(value)) return SUCCESS;
        if ("failed".equals(value) || "auth".equals(value) || "delete_failed".equals(value)) return DANGER;
        if ("pending".equals(value) || "syncing".equals(value) || "deleting".equals(value)) return WARNING;
        return MUTED;
    }



    private String syncKey(long pointId, String field) {
        return pointId + "_" + field;
    }


    @Override public void onLocation(Location location) {
        runOnUiThread(() -> {
            lastLocation = location;
            hazardAlerts.onLocation(location);
            if (trackStore.isActive() && !FiskentraFlicService.isRunning()) dataIo.execute(() -> trackStore.add(new Location(location)));
            if (activeMapView != null && !"tripSummary".equals(screen)) {
                if (fieldPanel != null) updateField(); else activeMapView.setData(lastLocation, pointStore.all(), trackStore.points(), selectedMapPoint());
            }
            if (isForecastScreen(screen)) updateVisibleForecast();
        });
    }

    @Override public void onStatus(String status) {
        runOnUiThread(() -> {
            bleStatus = status;
            if (deviceStatusText != null) deviceStatusText.setText(status);
            if("flicSetup".equals(screen)&&design!=null&&content!=null)render(screen);
        });
    }

    @Override public void onButtonChanged(String name, String address, boolean connected) {
        runOnUiThread(() -> {
            flicConnected = connected;
            ConnectionAlerts.get(this).bluetooth(connected); updateField();
            String suffix = address == null ? "" : address.substring(Math.max(0, address.length() - 5));
            connectedDevice = suffix.isEmpty() ? name : name + " · " + suffix;
            if (connected && content != null) content.post(this::ensureBackgroundService);
            if ("device".equals(screen) || "home".equals(screen) || "flicSetup".equals(screen)) render(screen);
        });
    }

    private static final java.util.concurrent.ExecutorService dataIo = java.util.concurrent.Executors.newSingleThreadExecutor();
    @Override public void onAction(FiskentraFlic2Manager.Action action) {
        onCapture(action, java.util.UUID.randomUUID().toString(), System.currentTimeMillis());
    }
    @Override public void onCapture(FiskentraFlic2Manager.Action action, String eventId, long occurredAtUtc) {
        if (FiskentraFlicService.isRunning()) return;
        if (action == FiskentraFlic2Manager.Action.TRACK_TOGGLE) {
            dataIo.execute(() -> {
                try {
                    String status = trackStore.toggleRecording(eventId, occurredAtUtc);
                    openTripDay();
                    onActionResult(action, true, status);
                }
                catch (RuntimeException error) { onActionResult(action, false, getString(R.string.data_save_failed)); }
            }); return;
        }
        Location last = lastLocation != null ? lastLocation : locationManager.getLastLocation();
        Location captured = last == null ? null : new Location(last);
        dataIo.execute(() -> {
            try {
                SavedPoint point = pointStore.capture(eventId, occurredAtUtc, pointStore.tripIdAt(occurredAtUtc),
                        action == FiskentraFlic2Manager.Action.CATCH ? POINT_TYPE_CATCH : POINT_TYPE_WAYPOINT,
                        "Captured by Flic 2", captured);
                if (point == null) return;
                syncQueue.enqueue(point);
                if (point.hasLocation()) try { enrichWeatherThenSync(point); }
                catch (RuntimeException ignored) { /* Capture was persisted before optional weather. */ }
                onActionResult(action, true, getString(point.hasLocation() ? R.string.data_saved_device : R.string.data_no_location));
            } catch (RuntimeException error) { onActionResult(action, false, getString(R.string.data_save_failed)); }
        });
    }

    @Override public void onActionResult(
            FiskentraFlic2Manager.Action action, boolean saved, String message) {
        if (saved && action == FiskentraFlic2Manager.Action.CATCH) fillCatchBiteScores();
        runOnUiThread(() -> {
            bleStatus = message;
            lastButtonEvent = message + " · " + nowTime();
            if (deviceStatusText != null) deviceStatusText.setText(bleStatus);
            if (buttonEventText != null) buttonEventText.setText(lastButtonEvent);
            if (saved && "map".equals(screen)) { updateField(); return; }
            if (saved && ("home".equals(screen) || "map".equals(screen)
                    || "log".equals(screen) || "saved".equals(screen) || "tripActive".equals(screen))) {
                render(screen);
            }
        });
    }

    @Override public void onStaleEventIgnored() {
        runOnUiThread(() -> {
            bleStatus = "Old queued Flic press ignored safely";
            lastButtonEvent = "Ignored a queued press older than 15 seconds · " + nowTime();
            if (deviceStatusText != null) deviceStatusText.setText(bleStatus);
            if (buttonEventText != null) buttonEventText.setText(lastButtonEvent);
        });
    }

    private View pageTitle(String title, String eyebrow) {
        LinearLayout box = vertical();
        LinearLayout brandRow = row();
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView wordmark = new ImageView(this);
        wordmark.setImageResource(R.drawable.fiskentra_wordmark);
        wordmark.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        wordmark.setContentDescription("Fiskentra home");
        wordmark.setOnClickListener(v -> render("home"));
        brandRow.addView(wordmark, new LinearLayout.LayoutParams(dp(132), dp(42)));
        TextView version = text("v" + BuildConfig.VERSION_NAME, 9, MUTED, Typeface.BOLD);
        version.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        brandRow.addView(version, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        box.addView(brandRow);
        box.addView(spacer(6));
        box.addView(text(eyebrow, 11, ACCENT, Typeface.BOLD));
        box.addView(text(title, 30, TEXT, Typeface.BOLD));
        return box;
    }



    private View settingLine(String label, String value) {
        LinearLayout line = row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(11), 0, dp(11));
        TextView labelView = text(label, 13, TEXT, Typeface.NORMAL);
        line.addView(labelView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = text(value, 12, MUTED, Typeface.BOLD);
        valueView.setGravity(Gravity.END);
        line.addView(valueView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));
        return line;
    }








    private void comingSoon(String feature) {
        Toast.makeText(this, feature + " · coming soon", Toast.LENGTH_SHORT).show();
    }


    private LinearLayout vertical() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v;
    }

    private LinearLayout row() {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL); return v;
    }

    private LinearLayout card() {
        LinearLayout v = vertical();
        v.setPadding(dp(16), dp(15), dp(16), dp(15));
        v.setBackground(roundRect(SURFACE, BORDER, 1, 9));
        return v;
    }


    private TextView text(String value, int sp, int color, int style) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(sp); t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif-condensed", style));
        t.setIncludeFontPadding(false); t.setLineSpacing(dp(2), 1.12f);
        return t;
    }

    private Button primaryButton(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextColor(Palette.ON_ACCENT); b.setTextSize(12); b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        b.setBackground(roundRect(ACCENT, 7)); b.setGravity(Gravity.CENTER);
        return b;
    }

    private Button smallButton(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextColor(TEXT); b.setTextSize(10); b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        b.setBackground(roundRect(SURFACE_2, BORDER, 1, 7)); b.setGravity(Gravity.CENTER);
        b.setPadding(dp(8), 0, dp(8), 0);
        return b;
    }




    private GradientDrawable roundRect(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radiusDp)); return d;
    }

    private GradientDrawable roundRect(int color, int strokeColor, int strokeDp, int radiusDp) {
        GradientDrawable d = roundRect(color, radiusDp);
        d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    private View spacer(int height) {
        View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(height))); return v;
    }

    private View spaceWide() {
        View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1)); return v;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams cardMargins() {
        LinearLayout.LayoutParams lp = matchWrap(); lp.setMargins(0, 0, 0, dp(12)); return lp;
    }


    private static String formatCoords(double lat, double lon) {
        if (!Double.isFinite(lat) || !Double.isFinite(lon)) return "Saved without location";
        return String.format(Locale.US, "%.5f, %.5f", lat, lon);
    }

    private String weatherSummary(WeatherSnapshot weather) {
        return weather.condition() + " · " + formatTemperature(weather.temperatureC)
                + " · " + weather.windDirection() + " " + formatWind(weather.windSpeedKmh);
    }



    private String formatTemperature(double celsius) {
        double value = userPreferences.usesImperialUnits()
                ? celsius * 9d / 5d + 32d : celsius;
        return Math.round(value) + (userPreferences.usesImperialUnits() ? "°F" : "°C");
    }


    private String formatWind(double kmh) {
        if (!Double.isFinite(kmh) || kmh < 0) return "—";
        if (userPreferences.usesImperialUnits()) {
            return Math.round(kmh * 0.6213711922d) + " mph";
        }
        return Math.round(kmh) + " km/h";
    }


    private double displayLength(double centimetres) {
        return userPreferences.usesImperialUnits() ? centimetres / 2.54d : centimetres;
    }

    private double displayWeight(double kilograms) {
        return userPreferences.usesImperialUnits() ? kilograms * 2.2046226218d : kilograms;
    }

    private double storedLength(double displayedValue) {
        return userPreferences.usesImperialUnits() ? displayedValue * 2.54d : displayedValue;
    }

    private double storedWeight(double displayedValue) {
        return userPreferences.usesImperialUnits() ? displayedValue / 2.2046226218d : displayedValue;
    }

    private static String nowTime() {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
    }




    private boolean forecastCovers(Location location) {
        if (weatherForecast == null || location == null) return false;
        float[] distance = new float[1];
        Location.distanceBetween(location.getLatitude(), location.getLongitude(),
                weatherForecast.latitude, weatherForecast.longitude, distance);
        return distance[0] <= WeatherClient.FORECAST_CACHE_MAX_DISTANCE_METERS;
    }




    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
