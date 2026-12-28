package com.fiskentra.app.ui;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.*;
import android.location.Location;
import android.view.*;
import android.widget.*;
import android.text.InputFilter;
import com.fiskentra.app.data.*;
import com.fiskentra.app.location.*;
import com.fiskentra.app.model.HazardPolygonGeometry;
import com.fiskentra.app.model.MapHazard;
import com.fiskentra.app.model.SavedPoint;
import com.fiskentra.app.model.FieldNavigation;
import com.fiskentra.app.R;
import com.fiskentra.app.model.MapFilterPolicy;
import com.fiskentra.app.model.MapCameraPolicy;
import com.fiskentra.app.model.LocationQualityPolicy;
import com.fiskentra.app.model.BoatArrivalPolicy;
import com.fiskentra.app.model.BoatSpeedPolicy;
import com.fiskentra.app.model.FishingDay;
import com.fiskentra.app.model.FlicConnectionPolicy;
import com.fiskentra.app.search.PlaceResult;
import com.fiskentra.app.backend.PointSyncQueue;
import com.fiskentra.app.backend.CloudDataPolicy;
import java.util.concurrent.*;
import org.maplibre.android.geometry.LatLng;
import java.util.*;

/** Compact field workspace; dialogs contain secondary controls so the map stays usable. */
// Constructed programmatically with its Activity and action owner; never inflated by Android.
@android.annotation.SuppressLint("ViewConstructor")
public final class BoatMapPanel extends LinearLayout implements SensorEventListener {
    public interface Actions {
        void saved(SavedPoint point);
        default void sync(SavedPoint point) { saved(point); }
        void details(SavedPoint point);void editDetails(SavedPoint point);void delete(SavedPoint point);void setLocation(SavedPoint point);
        void requestLocation();
        default void reconnectFlic() {}
        void toggleTrip(); void history(); void offline(); void export(); void navigationChanged(); void forecast();
        default void hazardsChanged() {}
        default void importGpx() {}
    }
    private final Activity activity;
    private final Actions actions;
    private final PointStore points;
    private FrameLayout stage;
    private final LinearLayout searchBar, information, backtrackDock;
    private final FrameLayout statusChip;
    private final TextView speed;
    private String speedValue="";
    private int flicBattery=-1;
    private final EditText searchInput;
    private MapSheet sheet;
    private PointSheet pointSheet;
    private QuickAddPanel quickAdd;
    private LinearLayout savedBar;
    private TextView savedText;
    private Button savedUndo;
    private final Runnable hideSaved = this::hideSaved;
    private String overlayMode="NONE";
    private View overlayFocus;
    private OutlinedIcon locateButton;
    private MapScaleBar scaleBar;
    private TextView windLine;
    private Location lastPosition;
    private MapFilterPolicy filter;
    private List<SavedPoint> allPoints=Collections.emptyList(),filteredPoints=Collections.emptyList(),mapPoints=Collections.emptyList();
    private List<double[]> trackSnapshot=Collections.emptyList();
    private List<FishingDay> historyTrips=Collections.emptyList();
    private long historyRevision=Long.MIN_VALUE;
    private long dataRevision=-1;
    private String currentTrip="0", appliedTrip="";
    private List<SavedPoint> tripEvents=Collections.emptyList();
    private MapFilterPolicy appliedFilter;
    private boolean disposed, windCompact, windPanelFits=true;
    private int windFullHeight;
    private final ExecutorService dataWorker=Executors.newSingleThreadExecutor();
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private int dataGeneration;
    private boolean imperial;
    private boolean compact;
    private LinearLayout tripMetrics;
    private double trackDistance;
    private BacktrackMapController backtrack;
    private String backtrackTitle="",backtrackDetail="";
    private com.fiskentra.app.debug.MapDebugFixture debugFixture;
    private MapFilterPolicy realFilter;
    private String realMode;
    private int debugDatasetGeneration;

    private final TrackStore tracks;
    private final SharedPreferences prefs;
    private final MapTilerMapView map;
    private final MapHazardDialogs hazardDialogs;
    private final LinearLayout hazardPlacementBanner;
    private final TextView hazardPlacementHint;
    private final Button redrawHazardZone, finishHazardZone;
    private List<MapHazard.Vertex> hazardBoundary = Collections.emptyList();
    private Boolean placeHazardZone;

    private final TextView gps, mapNotice, navigation, tripInfo, title, subtitle, state, metricOne, metricTwo, metricThree;
    private final TextView metricOneLabel, metricTwoLabel, metricThreeLabel;
    private final LinearLayout card, thirdMetric, tools, guidance;
    private final Button primary, secondary;
    private final FrameLayout windHud;
    private final OutlinedIcon bluetoothIcon;
    private final OutlinedIcon searchButton, menuButton, mapTypeButton;
    private FlicConnectionPolicy.State flicState=FlicConnectionPolicy.State.DISCONNECTED;
    private final BatteryIcon batteryIcon;
    private final MapMarkerImages previewImages;
    private final LinearLayout flicSignal;
    private String mode;
    private final BoatNavigationHud hud;
    private final SensorManager sensors;
    private final Sensor rotation;
    private Location location;
    private SavedPoint selected, destination;

    private double heading = Double.NaN;
    private long lastSensorUpdate;
    private final Runnable headingExpired=this::invalidateHeading;
    private String lastSignals = "";
    private boolean listening, arrived, nearDestination;
    private final BoatArrivalPolicy arrivalPolicy=new BoatArrivalPolicy();
    private final BoatSpeedPolicy.Measurement speedMeasurement=new BoatSpeedPolicy.Measurement();
    private final boolean[] layers;
    /** Room at the right edge for the two buttons, the speed and the wind panel. */
    private static final int RIGHT_CLEARANCE_DP = 124, STATUS_TOP_DP = 2;
    private static final String[] LAYER_KEYS={"points","track","labels","layer_wind","layer_depths","layer_seamarks","layer_heatmap","layer_history"};
    private static final String[] LAYER_NAMES={"Saved points","Trip track","Point labels","Wind","Depth contours","Sea marks","Catch heatmap","Past trips"};
    private static final String[] LAYER_LABELS={"Points","Track","Labels","Wind","Depth","Sea marks","Heatmap","Past trips"};
    private static final int[] LAYER_ICONS={R.drawable.ic_map_pin,R.drawable.ic_route,R.drawable.ic_eye,R.drawable.ic_wind,R.drawable.ic_waves,R.drawable.ic_navigation,R.drawable.ic_fish,R.drawable.ic_clock};
    private Toast mapTypeToast;
    private float depthOpacity,heatOpacity;
    private String heatSpecies;
    private Set<String> historyIds;
    private static final int DEPTH_CREDIT = 1, SEA_MARKS_CREDIT = 2;
    // The map panel is recreated on tab changes. Show each credit once per app session.
    private static int shownMarineCredits;
    private TextView marineCredits;
    private final Runnable hideMarineCredits=()->marineCredits.setVisibility(GONE);
    private TextView layerDialogStatus;
    private AlertDialog layerOptionsDialog;
    private static final int INK = Palette.INK, MUTED = Palette.MUTED, NAVY = Palette.PANEL,
            ACCENT = Palette.ACCENT, LINE = Palette.LINE;
    public BoatMapPanel(Activity activity, SavedPoint selected, Actions actions) {
        super(activity); this.activity = activity; this.actions = actions; this.selected = selected;
        points = new PointStore(activity); tracks = new TrackStore(activity);
        prefs = activity.getSharedPreferences("field_map", 0);
        previewImages = new MapMarkerImages(activity);
        // Previously selected walking/driving destinations resume with offline boat guidance.
        prefs.edit().putString("route_profile", "direct").apply();
        layers = new boolean[LAYER_KEYS.length];for(int i=0;i<layers.length;i++)layers[i]=prefs.getBoolean(LAYER_KEYS[i],i<=3); // Wind (index 3) is on by default
        depthOpacity=Math.max(.2f,Math.min(1f,prefs.getFloat("depth_opacity",.60f)));heatOpacity=Math.max(.2f,Math.min(1f,prefs.getFloat("heat_opacity",.70f)));
        heatSpecies=prefs.getString("heat_species","");historyIds=new HashSet<>(prefs.getStringSet("history_ids",Collections.emptySet()));
        mode = prefs.getString("panel_mode", "Trip");
        imperial=new UserPreferences(activity).usesImperialUnits();compact=prefs.getBoolean("compact_hud",true);
        filter=new MapFilterPolicy(prefs.getString("filter_scope","all"),prefs.getString("filter_trip",""),prefs.getLong("filter_from",0),prefs.getLong("filter_to",Long.MAX_VALUE),prefs.getStringSet("filter_types",new HashSet<>(Arrays.asList(MapFilterPolicy.TYPES))),prefs.getBoolean("filter_favorite",false));
        setOrientation(VERTICAL); setBackgroundColor(NAVY); setFocusableInTouchMode(true);
        stage = new FrameLayout(activity); addView(stage, new LayoutParams(-1, 0, 1));
        String savedStyle = prefs.getString("style", MapTilerMapView.STYLE_OUTDOOR);
        String baseStyle = MapTilerMapView.normalizeOnlineStyleId(savedStyle);
        if (!baseStyle.equals(savedStyle)) {
            prefs.edit().putString("style", baseStyle).apply();
        }
        map = new MapTilerMapView(activity, baseStyle, null);
        stage.addView(map, new FrameLayout.LayoutParams(-1, -1));
        map.setDirectGuidance(true);map.setRangeRing(prefs.getBoolean("range_ring",false),imperial);
        hazardDialogs = new MapHazardDialogs(activity, map, actions::hazardsChanged);

        searchBar=row();searchBar.setMinimumHeight(dp(52));searchBar.setPadding(dp(14),dp(2),dp(14),dp(2));
        searchBar.setBackground(surface(NAVY,24,LINE));searchBar.setElevation(dp(4));
        ImageView searchIcon=new ImageView(activity);searchIcon.setImageResource(R.drawable.ic_search);searchIcon.setColorFilter(ACCENT);
        searchIcon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBar.addView(searchIcon,new LayoutParams(dp(24),dp(24)));
        searchInput=new EditText(activity);searchInput.setSingleLine(true);searchInput.setTextSize(14);searchInput.setTextColor(INK);searchInput.setHintTextColor(MUTED);
        searchInput.setHint("Search places");searchInput.setContentDescription("Search places");
        searchInput.setBackgroundColor(Color.TRANSPARENT);searchInput.setPadding(dp(10),0,dp(4),0);searchInput.setMinHeight(dp(48));
        searchInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT);searchInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        searchBar.addView(searchInput,new LayoutParams(0,-2,1));
        FrameLayout.LayoutParams searchLp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);searchLp.setMargins(dp(14),dp(12),dp(14),0);stage.addView(searchBar,searchLp);
        // At rest the map keeps three buttons; the text field opens with the search.
        searchBar.setVisibility(GONE);
        searchButton=OutlinedIcon.button(activity,R.drawable.ic_search,"Search places",this::search);searchButton.setColor(ACCENT);
        FrameLayout.LayoutParams searchButtonLp=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.END);searchButtonLp.setMargins(0,dp(12),dp(126),0);stage.addView(searchButton,searchButtonLp);
        menuButton=OutlinedIcon.button(activity,R.drawable.ic_adjustments,activity.getString(R.string.map_menu_open),this::toggleMenu);
        FrameLayout.LayoutParams menuLp=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.END);menuLp.setMargins(0,dp(12),dp(70),0);stage.addView(menuButton,menuLp);
        mapTypeButton=OutlinedIcon.button(activity,R.drawable.ic_layers,"",this::switchMapType);describeMapType();
        FrameLayout.LayoutParams mapTypeLp=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.END);mapTypeLp.setMargins(0,dp(12),dp(14),0);stage.addView(mapTypeButton,mapTypeLp);
        searchInput.setOnFocusChangeListener((v,focused)->{if(focused&&!disposed&&!"SEARCH".equals(overlayMode))search();});
        searchInput.setOnClickListener(v->search());

        information=new LinearLayout(activity);information.setOrientation(VERTICAL);
        FrameLayout.LayoutParams informationLp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.START);informationLp.setMargins(dp(14),dp(STATUS_TOP_DP),dp(RIGHT_CLEARANCE_DP),0);stage.addView(information,informationLp);
        statusChip=new FrameLayout(activity);statusChip.setMinimumHeight(dp(48));statusChip.setOnClickListener(v->signalDetails());
        statusChip.setContentDescription("Flic and GPS connection details");
        LinearLayout signals=row();signals.setPadding(0,0,dp(4),0);
        bluetoothIcon=new OutlinedIcon(activity,R.drawable.ic_bluetooth);bluetoothIcon.setColor(Palette.DISCONNECTED);
        // The icon and the battery are one touch target: both are about the Flic button.
        flicSignal=row();flicSignal.setMinimumWidth(dp(40));flicSignal.setMinimumHeight(dp(48));flicSignal.setOnClickListener(v->flicPressed());
        flicSignal.addView(bluetoothIcon,new LayoutParams(dp(22),dp(22)));signals.addView(flicSignal,new LayoutParams(-2,dp(48)));
        batteryIcon=new BatteryIcon(activity);batteryIcon.setVisibility(GONE);
        LayoutParams batteryLp=new LayoutParams(dp(11),dp(19));batteryLp.setMarginStart(dp(4));flicSignal.addView(batteryIcon,batteryLp);describeFlic();
        OutlinedIcon gpsIcon=new OutlinedIcon(activity,R.drawable.ic_satellite);gpsIcon.setColor(INK);
        LayoutParams gpsIconLp=new LayoutParams(dp(22),dp(22));gpsIconLp.setMargins(dp(4),0,dp(2),0);signals.addView(gpsIcon,gpsIconLp);
        gps=new OutlinedText(activity,2.5f);gps.setTextSize(11);gps.setTypeface(Typeface.DEFAULT_BOLD);gps.setSingleLine(true);gps.setEllipsize(android.text.TextUtils.TruncateAt.END);gps.setTextColor(INK);signals.addView(gps);
        statusChip.addView(signals,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_VERTICAL|Gravity.START));
        // The status shares its height with the three buttons; what follows starts below them.
        LayoutParams statusLp=new LayoutParams(-2,-2);statusLp.setMargins(0,0,dp(56),dp(12));information.addView(statusChip,statusLp);
        mapNotice=text("Loading map.",12);mapNotice.setPadding(dp(10),dp(6),dp(10),dp(6));mapNotice.setMaxLines(2);mapNotice.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mapNotice.setBackground(surface(NAVY,12,LINE));mapNotice.setOnClickListener(v->signalDetails());information.addView(mapNotice,new LayoutParams(-1,-2));
        // One-line Wind fallback for maps too short for the Wind panel on the right.
        windLine=text("",12);windLine.setBackground(surface(NAVY,12,LINE));windLine.setPadding(dp(10),dp(6),dp(10),dp(6));windLine.setMaxLines(2);windLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        windLine.setOnClickListener(v->map.windIndicator().performClick());windLine.setVisibility(GONE);information.addView(windLine,new LayoutParams(-1,-2));
        tripInfo=text("",12);tripInfo.setBackground(surface(NAVY,12,LINE));tripInfo.setPadding(dp(8),dp(6),dp(8),dp(6));tripInfo.setMinHeight(dp(40));tripInfo.setOnClickListener(v->trips());tripInfo.setVisibility(GONE);information.addView(tripInfo,new LayoutParams(-2,-2));
        hazardPlacementBanner = row();
        hazardPlacementBanner.setOrientation(VERTICAL);
        hazardPlacementBanner.setBackground(surface(NAVY, 12, LINE));
        hazardPlacementBanner.setPadding(dp(8), dp(8), dp(8), 0);
        hazardPlacementHint = text("", 13);
        hazardPlacementHint.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        hazardPlacementBanner.addView(hazardPlacementHint, new LayoutParams(-1, -2));
        LinearLayout hazardControls = row();
        redrawHazardZone = button(activity.getString(R.string.map_hazard_redraw), this::redrawHazardZone);
        hazardControls.addView(redrawHazardZone, new LayoutParams(0, dp(48), 1));
        Button cancelPlacement = button(activity.getString(R.string.map_cancel), this::cancelHazardPlacement);
        hazardControls.addView(cancelPlacement, new LayoutParams(0, dp(48), 1));
        finishHazardZone = button(activity.getString(R.string.map_hazard_finish), this::finishHazardZone);
        hazardControls.addView(finishHazardZone, new LayoutParams(0, dp(48), 1));
        hazardPlacementBanner.addView(hazardControls, new LayoutParams(-1, -2));
        hazardPlacementBanner.setVisibility(GONE);
        information.addView(hazardPlacementBanner, new LayoutParams(-1, -2));

        // Fixed size: the large number must fit beside the status chip at any system font size.
        speed=new OutlinedText(activity,4);speed.setTypeface(Typeface.DEFAULT_BOLD);speed.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,42);
        speed.setIncludeFontPadding(false);speed.setGravity(Gravity.END);speed.setPadding(dp(4),dp(2),dp(4),dp(2));speed.setMaxLines(2);
        FrameLayout.LayoutParams speedLp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);speedLp.setMargins(0,dp(72),dp(12),0);stage.addView(speed,speedLp);
        updateSpeed(null);
        speed.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(b-t!=ob-ot)updateMapInsets();});
        windHud=new FrameLayout(activity);windHud.addView(map.windIndicator(),new FrameLayout.LayoutParams(-1,-2));
        FrameLayout.LayoutParams windLp=new FrameLayout.LayoutParams(dp(76),-2,Gravity.TOP|Gravity.END);windLp.setMargins(0,dp(76),dp(8),0);stage.addView(windHud,windLp);
        windHud.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateMapInsets());
        hud=new BoatNavigationHud(activity,new BoatNavigationHud.Actions(){
            public void destination(){showDestination();}
            public void options(){routeOptions();}
            public void stop(){if(backtrack!=null&&backtrack.active())backtrack.stop();else navigate(null);}
        });
        guidance=hud.turnPanel;navigation=text("Choose a destination",14);

        tools=new LinearLayout(activity);tools.setOrientation(VERTICAL);
        locateButton=OutlinedIcon.button(activity,R.drawable.ic_current_location,"Locate me",this::locate);
        LayoutParams locateLp=new LayoutParams(dp(48),dp(48));locateLp.bottomMargin=dp(8);tools.addView(locateButton,locateLp);
        OutlinedIcon add=OutlinedIcon.button(activity,R.drawable.ic_plus,"Add point",this::addMenu);add.setColor(ACCENT);
        tools.addView(add,new LayoutParams(dp(48),dp(48)));
        FrameLayout.LayoutParams toolsLp=new FrameLayout.LayoutParams(dp(48),-2,Gravity.BOTTOM|Gravity.END);toolsLp.setMargins(0,0,dp(14),dp(12));stage.addView(tools,toolsLp);
        scaleBar=new MapScaleBar(activity);
        FrameLayout.LayoutParams scaleLp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);scaleLp.setMargins(dp(14),0,dp(14),dp(8));stage.addView(scaleBar,scaleLp);
        // Above the Google logo, which must stay visible.
        marineCredits=text("",12);marineCredits.setPadding(dp(12),dp(8),dp(12),dp(8));marineCredits.setBackground(surface(NAVY,12,LINE));
        marineCredits.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);marineCredits.setVisibility(GONE);
        FrameLayout.LayoutParams creditsLp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);creditsLp.setMargins(dp(14),0,dp(14),dp(44));stage.addView(marineCredits,creditsLp);

        savedBar=row();savedBar.setBackground(surface(NAVY,14,LINE));savedBar.setElevation(dp(6));savedBar.setPadding(dp(16),dp(4),dp(6),dp(4));savedBar.setMinimumHeight(dp(56));
        savedText=text("",15);savedText.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);savedBar.addView(savedText,new LayoutParams(0,-2,1));
        savedUndo=button(activity.getString(R.string.map_quick_undo),this::hideSaved);savedUndo.setTextColor(ACCENT);savedUndo.setTextSize(16);savedUndo.setMinHeight(dp(48));savedUndo.setMinWidth(dp(88));savedBar.addView(savedUndo,new LayoutParams(-2,-2));
        savedBar.setVisibility(GONE);
        FrameLayout.LayoutParams savedLp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);savedLp.setMargins(dp(14),0,dp(14),dp(48));stage.addView(savedBar,savedLp);

        // Trip details remain available on demand, rather than covering the map at rest.
        card=new LinearLayout(activity);card.setOrientation(VERTICAL);card.setPadding(dp(8),dp(8),dp(8),dp(8));
        LinearLayout cardHeader=row();title=text("Current trip",19);title.setTypeface(Typeface.DEFAULT_BOLD);cardHeader.addView(title,new LayoutParams(0,-2,1));
        state=text("Ready",11);state.setTextColor(ACCENT);cardHeader.addView(state);card.addView(cardHeader);
        cardHeader.setMinimumHeight(dp(48));cardHeader.setOnClickListener(v->{compact=!compact;prefs.edit().putBoolean("compact_hud",compact).apply();renderPanel();});
        subtitle=text("Start a fishing trip",13);subtitle.setTextColor(MUTED);card.addView(subtitle);
        tripMetrics=row();tripMetrics.setPadding(0,dp(12),0,dp(10));
        metricOne=text("0 min",23);metricTwo=text("0",23);metricThree=text("0",23);
        metricOneLabel=text("Duration",12);metricTwoLabel=text("Catches",12);metricThreeLabel=text("Points",12);
        tripMetrics.addView(metric(metricOne,metricOneLabel),new LayoutParams(0,-2,1));tripMetrics.addView(rule(),new LayoutParams(dp(1),dp(38)));
        tripMetrics.addView(metric(metricTwo,metricTwoLabel),new LayoutParams(0,-2,1));thirdMetric=metric(metricThree,metricThreeLabel);tripMetrics.addView(thirdMetric,new LayoutParams(0,-2,1));card.addView(tripMetrics);card.addView(rule());
        LinearLayout cardActions=row();cardActions.setPadding(0,dp(8),0,0);
        secondary=button("Events",this::secondaryAction);primary=button("Start trip",this::primaryAction);
        LayoutParams leftAction=new LayoutParams(0,-2,1);leftAction.rightMargin=dp(10);secondary.setMinHeight(dp(48));cardActions.addView(secondary,leftAction);primary.setMinHeight(dp(48));cardActions.addView(primary,new LayoutParams(0,-2,1));card.addView(cardActions);

        backtrack=new BacktrackMapController(activity,new BacktrackMapController.Actions(){
            public void started(com.fiskentra.app.model.BacktrackRoute route){navigate(null);mode="Track";map.setBacktrackRoute(route);renderPanel();}
            public void changed(com.fiskentra.app.model.BacktrackRoute route,com.fiskentra.app.model.BacktrackProgress.Snapshot snapshot,String title,String detail){backtrackTitle=title;backtrackDetail=detail.equals(title)?"":detail.startsWith(title+" ")?detail.substring(title.length()).trim():detail;updateNavigation();updateMapInsets();}
            public void stopped(){map.setBacktrack(null);renderPanel();updateNavigation();}
            public void preview(com.fiskentra.app.model.BacktrackRoute.Point p){map.lookAt(p.latitude,p.longitude);}
            public void overview(com.fiskentra.app.model.BacktrackRoute route){map.showBacktrackRoute(route);}
        });
        backtrackDock=new LinearLayout(activity);backtrackDock.setOrientation(VERTICAL);backtrackDock.setPadding(dp(14),0,dp(14),dp(12));backtrackDock.addView(backtrack.panel,new LayoutParams(-1,-2));backtrackDock.setVisibility(GONE);
        stage.addView(backtrackDock,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        stage.addView(guidance,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));guidance.setVisibility(GONE);
        guidance.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(b-t!=ob-ot)updateMapInsets();});
        tools.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateMapInsets());
        information.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateMapInsets());
        scaleBar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(b-t!=ob-ot)updateMapInsets();});
        searchBar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateMapInsets());
        backtrackDock.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateMapInsets());

        map.setLayers(layers[0],layers[1],layers[2]);
        map.setListener(new MapTilerMapView.Listener(){
            public void onLayersChanged(){updateLayerDialogStatus();post(()->{if(!disposed)updateWindLine();});}
            public void onMapStatusChanged(){post(()->{if(!disposed)updateGps(lastPosition);});}
            public void onPlace(double latitude, double longitude) {
                if (placeHazardZone != null) {
                    if (!placeHazardZone) {
                        cancelHazardPlacement();
                        hazardDialogs.addPoint(latitude, longitude);
                    }
                } else {
                    map.setTapToPlace(false);
                    place(latitude, longitude);
                }
            }
            @Override public void onHazardStroke(List<MapHazard.Vertex> samples) {
                acceptHazardStroke(samples);
            }
            public void onPoint(SavedPoint point){pointMenu(point);}
            public void onHazard(MapHazard hazard) { if (!debugReadOnly()) hazardDialogs.showDetails(hazard); }
            public void onCameraMode(MapCameraPolicy.Mode value,boolean available){updateLocate(value,available);}
            public void onCameraIdle(){updateOfflineCoverage();updateScale();}
            public void onCameraMove(){updateScale();}
            public void onCluster(List<SavedPoint> group){
                String[] labels=new String[group.size()];java.text.SimpleDateFormat time=new java.text.SimpleDateFormat("dd MMM - HH:mm",Locale.getDefault());
                for(int i=0;i<group.size();i++){SavedPoint p=group.get(i);labels[i]=(p.title.isEmpty()?p.type:p.title)+" - "+time.format(new Date(p.timestamp));}
                new AlertDialog.Builder(activity).setTitle(group.size()+" points here").setItems(labels,(d,w)->pointMenu(group.get(w))).setNegativeButton("Close",null).show();
            }
        });
        hazardDialogs.refresh();
        applyFishingLayers();
        sensors = activity.getSystemService(SensorManager.class); rotation = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (prefs.contains("nav_lat")) {
            try { destination = new SavedPoint(prefs.getLong("nav_id",-2), Double.parseDouble(prefs.getString("nav_lat", "0")), Double.parseDouble(prefs.getString("nav_lon", "0")), 0, "Waypoint", "", null, null, prefs.getString("nav_label", "Destination")); }
            catch (NumberFormatException ignored) { }
        }
        map.setDestination(destination);
        renderPanel(); updateNavigation();
        backtrack.restore();
        if(selected!=null)post(()->{
            if(!disposed)pointMenu(selected);
        });
    }
    public MapTilerMapView map() { return map; }
    /** Percent, or -1 when the button has not reported its battery. */
    public void setFlicBattery(int percent) {
        if (percent == flicBattery) return;
        flicBattery = percent;
        batteryIcon.setPercent(percent);
        showBattery();
    }
    /** Without a connection the last known charge would look like a live value. */
    private void showBattery() {
        batteryIcon.setVisibility(flicBattery >= 0 && flicState == FlicConnectionPolicy.State.CONNECTED ? VISIBLE : GONE);
    }
    /** Green while the button is connected, blue while it is being connected, red otherwise. */
    public void setFlicState(FlicConnectionPolicy.State value) {
        flicState = value;
        bluetoothIcon.setColor(value == FlicConnectionPolicy.State.CONNECTED ? Palette.CONNECTED
                : value == FlicConnectionPolicy.State.CONNECTING ? Palette.CONNECTING : Palette.DISCONNECTED);
        showBattery();
        describeFlic();
    }
    private void describeFlic() {
        String description = activity.getString(flicState == FlicConnectionPolicy.State.CONNECTED ? R.string.flic_state_connected
                : flicState == FlicConnectionPolicy.State.CONNECTING ? R.string.flic_state_connecting : R.string.flic_state_disconnected);
        if (!description.contentEquals(flicSignal.getContentDescription() == null ? "" : flicSignal.getContentDescription())) flicSignal.setContentDescription(description);
    }
    private void flicPressed() {
        if (flicState == FlicConnectionPolicy.State.DISCONNECTED) actions.reconnectFlic(); else signalDetails();
    }
    public void update(Location current, String signalText) {
        if(disposed)return;lastPosition=current;
        imperial=new UserPreferences(activity).usesImperialUnits();map.setRangeRing(prefs.getBoolean("range_ring",false),imperial);
        lastSignals = signalText;
        location = FiskentraLocationManager.isFresh(current) ? current : null;
        updateGps(current);bindQuickAdd();
        updateScale();
        backtrack.update(location);
        refreshData();
        renderPanel();
        updateNavigation();
    }
    private void updateScale() {
        LatLng center = map.center();
        if (!disposed && center != null) scaleBar.show(center.getLatitude(), map.zoom(), imperial);
    }
    private void locate() {
        if (!fresh()) { map.north(); requestGps(); toast("Waiting for a fresh location"); } else map.locate();
    }
    private void requestGps(){android.location.LocationManager manager=activity.getSystemService(android.location.LocationManager.class);boolean enabled=manager!=null&&(manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)||manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER));if(!enabled)activity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS));else actions.requestLocation();}
    private String signalsWithBattery() {
        String signals = flicState == FlicConnectionPolicy.State.CONNECTING
                ? lastSignals.replace("Flic · disconnected", "Flic · connecting…") : lastSignals;
        return flicBattery < 0 ? signals : signals + "\nFlic battery · about " + flicBattery + "%";
    }
    private void signalDetails() {
        new AlertDialog.Builder(activity).setTitle("Connections & map").setMessage(signalsWithBattery() + "\n" + map.getMapStatus())
                .setPositiveButton("Done", null).setNeutralButton("Request GPS", (d,w) -> requestGps()).setNegativeButton(R.string.map_basemap_retry,(d,w)->map.retryBaseStyle()).show();
    }
    private void renderPanel() {
        boolean active = tracks.isActive(), paused = tracks.isPaused(), trackMode = "Track".equals(mode), navMode = "Navigation".equals(mode);
        boolean returning=backtrack!=null&&backtrack.active();
        card.setVisibility(VISIBLE);
        backtrackDock.setVisibility(sheet==null&&returning?VISIBLE:GONE);tools.setVisibility(sheet==null?VISIBLE:GONE);
        String distance = MapUi.distance(trackDistance,imperial);
        title.setText(navMode ? "Navigation" : trackMode ? (active ? "Recording track" : "Track") : tracks.startedAt() > 0 && !active ? "Last trip" : "Current trip");
        state.setText(navMode ? (destination == null ? "Ready" : "● Active") : active ? (paused ? "Ⅱ Paused" : "● Active") : tracks.startedAt() > 0 ? "Saved" : "Ready");
        long start = tracks.startedAt(), end = active ? System.currentTimeMillis() : tracks.stoppedAt();
        long seconds = start > 0 ? Math.max(0, end - start) / 1000 : 0;
        setTextIfChanged(tripInfo,active?(paused?"Paused · ":"Track · ")+duration(seconds)+" · "+distance:"");tripInfo.setVisibility(active?VISIBLE:GONE);
        int catches = 0, count = 0;
        for (SavedPoint p : tripEvents) { count++; if ("Catch".equals(p.type)) catches++; }
        subtitle.setText(navMode ? "Boat guidance - direct distance and bearing" : compact&&start>0?duration(seconds)+" · "+(trackMode?distance:getResources().getQuantityString(R.plurals.map_catch_count,catches,catches)):trackMode ? "Saved locally · " + (paused ? "recording paused" : "GPS track") : start > 0 ? new java.text.SimpleDateFormat("EEE, d MMM · HH:mm", Locale.getDefault()).format(new Date(start)) : "Your next fishing trip");
        metricOne.setText(trackMode ? distance : duration(seconds)); metricOneLabel.setText(trackMode ? "Distance" : "Duration");
        metricTwo.setText(trackMode ? String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60) : String.format(Locale.getDefault(),"%d",catches));
        metricTwoLabel.setText(trackMode ? "Trip elapsed" : "Catches");
        metricThree.setText(String.format(Locale.getDefault(),"%d",count)); thirdMetric.setVisibility(trackMode || navMode ? GONE : VISIBLE);
        secondary.setText(navMode ? "Show point" : trackMode ? (paused ? "▶ Resume" : "Ⅱ Pause") : "☷ Events · " + count);
        secondary.setEnabled(!navMode || destination != null); secondary.setAlpha(secondary.isEnabled() ? 1f : .45f);
        if (trackMode) { secondary.setEnabled(active); secondary.setAlpha(active ? 1f : .45f); }
        secondary.setBackground(surface(trackMode && active ? Palette.SELECTED : NAVY, 12, trackMode && active ? ACCENT : LINE));
        primary.setText(navMode ? (destination == null ? "Choose point" : "Stop") : active ? (trackMode ? "■ Stop & save" : "End trip") : "Start trip");
        primary.setTextColor(ACCENT); primary.setBackground(surface(NAVY, 12, ACCENT));
        tripMetrics.setVisibility(compact?GONE:VISIBLE);
        updateNavigation();
    }
    private String duration(long seconds) { return seconds >= 3600 ? (seconds / 3600) + "h " + (seconds / 60 % 60) + "m" : (seconds / 60) + " min"; }
    private void primaryAction() {
        if(debugReadOnly())return;
        if ("Navigation".equals(mode)) { if (destination != null) navigate(null); else search(); }
        else if (tracks.isActive()) confirmStop(); else actions.toggleTrip();
    }
    private void secondaryAction() {
        if(debugReadOnly())return;
        if ("Navigation".equals(mode)) showDestination();
        else if ("Track".equals(mode)) { if (tracks.isActive()) { tracks.setPaused(!tracks.isPaused()); update(lastPosition, lastSignals); } }
        else events();
    }
    private void events() {
        List<SavedPoint> items = tripEvents;
        String[] labels = new String[items.size()];
        java.text.SimpleDateFormat time = new java.text.SimpleDateFormat("HH:mm", Locale.getDefault());
        for (int i = 0; i < items.size(); i++) { SavedPoint p = items.get(i); labels[i] = time.format(new Date(p.timestamp)) + "   " + (p.title.isEmpty() ? p.type : p.title); }
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity).setTitle("Trip events · " + items.size()).setNegativeButton("Close", null);
        if (items.isEmpty()) dialog.setMessage("Points saved during this trip will appear here.");
        else dialog.setItems(labels, (d,w) -> pointMenu(items.get(w)));
        dialog.show();
    }
    private void search() {
        if(sheet!=null&&"SEARCH".equals(overlayMode)){searchInput.requestFocus();return;}
        if(sheet!=null)closeOverlay();
        LatLng center=map.center();org.maplibre.android.geometry.LatLngBounds b=map.visibleBounds();
        double[] bounds=b==null?null:new double[]{b.getLonWest(),b.getLatSouth(),b.getLonEast(),b.getLatNorth()};
        BoatPlaceSearchPanel panel=new BoatPlaceSearchPanel(activity,filteredPoints,allPoints,center==null?Double.NaN:center.getLatitude(),center==null?Double.NaN:center.getLongitude(),bounds,new BoatPlaceSearchPanel.Actions(){
            public void selectPoint(SavedPoint p){pointMenu(p);}
            public void previewPlace(PlaceResult p){map.setPreview(placePoint(p));double[] b=p.bounds();if(p.areaDestination()&&b!=null)map.showBounds(b[3],b[2],b[1],b[0]);else map.lookAt(p.latitude,p.longitude);}
            public void clearPreview(){map.setPreview(null);}
            public void savePlace(PlaceResult p){closeOverlay();edit(null,p.latitude,p.longitude);}
            public void navigatePlace(PlaceResult p,String profile){closeOverlay();navigate(placePoint(p));}
            public void chooseOnMap(PlaceResult p){closeOverlay();map.lookAt(p.latitude,p.longitude);map.setTapToPlace(true);toast(activity.getString(R.string.map_choose_destination_on_map));}
            public void close(){closeOverlay();}
        },searchInput);showOverlay("SEARCH",panel);
    }
    private SavedPoint placePoint(PlaceResult p){return new SavedPoint(-3,p.latitude,p.longitude,0,"Waypoint","",null,null,p.name);}
    private boolean fresh() { return FiskentraLocationManager.isFresh(location); }
    private boolean guidanceReady() {
        return location != null && LocationQualityPolicy.guidance(location.getElapsedRealtimeNanos(),
                android.os.SystemClock.elapsedRealtimeNanos(), location.hasAccuracy() ? location.getAccuracy() : Double.NaN);
    }
    private String guidanceWaitMessage() { return fresh() ? "Waiting for accurate GPS" : "Waiting for fresh GPS"; }
    /** One tap on a large button saves the point here; every other way is one button further. */
    private void addMenu() {
        if (debugReadOnly()) return;
        quickAdd = new QuickAddPanel(activity, new QuickAddPanel.Actions() {
            public void save(String type) { saveHere(type); }
            public void other() { closeOverlay(); otherPoint(); }
        });
        quickAdd.row(look("Waypoint"), "Waypoint", look("Catch"), "Catch", previewImages);
        quickAdd.row(look("Camp"), "Camp", new SavedPoint(-1, 0, 0, 0, "Hazard", ""), activity.getString(R.string.map_quick_danger), previewImages);
        quickAdd.finish();
        showOverlay("ADD", quickAdd);
        bindQuickAdd();
    }
    /** The look a new point of this type gets. */
    private SavedPoint look(String type) {
        return new SavedPoint(-1, 0, 0, 0, type, "", null, null, "", prefs.getString(type + "_symbol", ""), prefs.getInt(type + "_color", 0), prefs.getInt(type + "_size", 18));
    }
    private void bindQuickAdd() {
        if (quickAdd != null) quickAdd.bind(fresh(), location != null && location.hasAccuracy() ? location.getAccuracy() : -1, imperial);
    }
    private void saveHere(String type) {
        if (!fresh()) { bindQuickAdd(); actions.requestLocation(); toast("Waiting for a fresh location"); return; }
        Location here = location;
        closeOverlay();
        if ("Hazard".equals(type)) {
            // A danger marker warns on the next approach; a plain point of this type would not.
            com.fiskentra.app.model.MapHazard hazard = hazardDialogs.addHere(here.getLatitude(), here.getLongitude());
            if (hazard != null) showSaved(activity.getString(R.string.map_quick_danger_saved, com.fiskentra.app.model.MapHazard.WARNING_DISTANCE_METERS), () -> hazardDialogs.remove(hazard));
            return;
        }
        SavedPoint point;
        try { point = points.addAt(here, type); }
        catch (RuntimeException failure) { toast(activity.getString(R.string.map_save_failed)); return; }
        actions.saved(point);
        update(lastPosition, lastSignals);
        showSaved(activity.getString(R.string.map_quick_saved, type), () -> {
            if (selected != null && selected.id == point.id) closeOverlay();
            actions.delete(point);
        });
    }
    private void showSaved(String message, Runnable undo) {
        ui.removeCallbacks(hideSaved);
        savedText.setText(message);
        savedUndo.setOnClickListener(v -> { hideSaved(); undo.run(); });
        savedBar.setVisibility(VISIBLE); updateMapInsets();
        int timeout = 8000;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.view.accessibility.AccessibilityManager accessibility = activity.getSystemService(android.view.accessibility.AccessibilityManager.class);
            if (accessibility != null) timeout = accessibility.getRecommendedTimeoutMillis(timeout,
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT | android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS);
        }
        ui.postDelayed(hideSaved, timeout);
    }
    private void hideSaved() { ui.removeCallbacks(hideSaved); savedBar.setVisibility(GONE); }
    private void otherPoint() {
        if(debugReadOnly())return;
        cancelHazardPlacement();
        new AlertDialog.Builder(activity).setTitle(R.string.map_quick_other).setItems(new String[]{"At my GPS position", "At map center", "Tap anywhere on map", "Enter coordinates",
                activity.getString(R.string.map_hazard_add_point), activity.getString(R.string.map_hazard_add_zone)}, (d, which) -> {
            if (which == 0) { if (fresh()) edit(null, location.getLatitude(), location.getLongitude()); else { actions.requestLocation(); toast("Waiting for a fresh location"); } }
            if (which == 1) { LatLng center = map.center(); if (center != null) place(center.getLatitude(), center.getLongitude()); }
            if (which == 2) { map.setTapToPlace(true); toast("Tap map to place a point · long press also works"); }
            if (which == 3) coordinates();
            if (which == 4 || which == 5) beginHazardPlacement(which == 5);
        }).show();
    }
    private void showHazards() {
        if (debugReadOnly()) return;
        closeOverlay();
        hazardDialogs.showList(this::beginHazardPlacement);
    }
    private void beginHazardPlacement(boolean zone) {
        closeOverlay();
        placeHazardZone = zone;
        map.setTapToPlace(true);
        updateHazardDraft();
        hazardPlacementBanner.setVisibility(VISIBLE);
    }
    private void acceptHazardStroke(List<MapHazard.Vertex> samples) {
        if (!Boolean.TRUE.equals(placeHazardZone) || !hazardBoundary.isEmpty()) return;
        try {
            hazardBoundary = HazardPolygonGeometry.fromFreehandStroke(samples);
        } catch (IllegalArgumentException invalid) {
            hazardPlacementHint.setText(R.string.map_hazard_invalid_boundary);
            return;
        }
        updateHazardDraft();
    }
    private void redrawHazardZone() {
        hazardBoundary = Collections.emptyList();
        updateHazardDraft();
    }
    private void updateHazardDraft() {
        boolean zone = Boolean.TRUE.equals(placeHazardZone);
        boolean ready = !hazardBoundary.isEmpty();
        int hint = R.string.map_hazard_place_point;
        if (zone) hint = ready ? R.string.map_hazard_review_zone : R.string.map_hazard_draw_zone;
        hazardPlacementHint.setText(hint);
        redrawHazardZone.setVisibility(ready ? VISIBLE : GONE);
        finishHazardZone.setVisibility(zone ? VISIBLE : GONE);
        finishHazardZone.setEnabled(ready);
        map.setHazardDrawing(zone && !ready);
        map.setHazardDraft(hazardBoundary);
    }
    private void finishHazardZone() {
        if (!hazardBoundary.isEmpty()) hazardDialogs.addPolygon(hazardBoundary, this::cancelHazardPlacement);
    }
    private void cancelHazardPlacement() {
        if (placeHazardZone == null) return;
        placeHazardZone = null;
        hazardBoundary = Collections.emptyList();
        map.setHazardDrawing(false);
        map.setHazardDraft(hazardBoundary);
        map.setTapToPlace(false);
        hazardPlacementBanner.setVisibility(GONE);
    }
    private void coordinates() {
        LinearLayout form = form(); EditText lat = input(form, "Latitude −90…90", ""), lon = input(form, "Longitude −180…180", "");
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Coordinates · decimal degrees").setView(form).setNegativeButton("Cancel", null).setPositiveButton("Show", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                double latitude = Double.parseDouble(lat.getText().toString().replace(',', '.')), longitude = Double.parseDouble(lon.getText().toString().replace(',', '.'));
                if (!Double.isFinite(latitude) || !Double.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) throw new NumberFormatException();
                dialog.dismiss(); map.lookAt(latitude, longitude); place(latitude, longitude);
            } catch (NumberFormatException e) { lat.setError("Enter valid latitude and longitude"); }
        })); dialog.show();
    }
    private void place(double lat, double lon) {
        if(debugReadOnly())return;
        new AlertDialog.Builder(activity).setTitle(String.format(Locale.US, "%.5f, %.5f", lat, lon))
                .setItems(new String[]{"Save point…", "Navigate here", activity.getString(R.string.map_hazard_add_point),
                        activity.getString(R.string.map_hazard_add_zone)}, (d, which) -> {
                    if (which == 0) edit(null, lat, lon);
                    else if (which == 1) navigate(new SavedPoint(-2, lat, lon, 0, "Waypoint", ""));
                    else if (which == 2) hazardDialogs.addPoint(lat, lon);
                    else beginHazardPlacement(true);
                }).setNegativeButton("Cancel", null).show();
    }
    private void pointMenu(SavedPoint point) {
        closeOverlay();selected=point;
        pointSheet=new PointSheet(activity,new PointSheet.Actions(){
            public void navigate(){if(selected==null||debugReadOnly())return;if(selected.hasLocation()){SavedPoint target=selected;closeOverlay();BoatMapPanel.this.navigate(target);}else actions.setLocation(selected);}
            public void edit(){if(!debugReadOnly())editSelected();}
            public void details(){if(selected!=null&&!debugReadOnly())actions.details(selected);}
            public void favorite(){if(selected!=null&&!debugReadOnly()){long id=selected.id;boolean value=!selected.favorite;dataWorker.execute(()->{try{points.setFavorite(id,value);ui.post(()->update(lastPosition,lastSignals));}catch(Exception e){ui.post(()->toast(activity.getString(R.string.map_save_failed)));}});}}
            public void more(){if(!debugReadOnly())pointMore();}
        });showOverlay("POINT",pointSheet);map.selectPoint(point);bindPoint();
    }
    private void editSelected(){if(selected==null)return;SavedPoint p=selected;ArrayList<String> labels=new ArrayList<>();labels.add(activity.getString(R.string.map_point_appearance));labels.add(activity.getString(R.string.map_trip_binding));if("Catch".equals(p.type))labels.add(activity.getString(R.string.map_catch_editor));new AlertDialog.Builder(activity).setTitle(R.string.map_point_editor).setItems(labels.toArray(new String[0]),(d,w)->{if(w==0)edit(p,p.latitude,p.longitude);else if(w==1)assignTrip(p);else actions.editDetails(p);}).show();}
    private void assignTrip(SavedPoint p){List<FishingDay> trips=new FishingDayStore(activity).all();ArrayList<String> labels=new ArrayList<>();labels.add(activity.getString(R.string.map_unassigned));for(FishingDay trip:trips)labels.add(java.text.DateFormat.getDateTimeInstance().format(new Date(trip.startedAt)));new AlertDialog.Builder(activity).setTitle(R.string.map_trip_binding).setItems(labels.toArray(new String[0]),(d,w)->dataWorker.execute(()->{try{points.setTripId(p.id,w==0?0:trips.get(w-1).id);ui.post(()->update(lastPosition,lastSignals));}catch(Exception e){ui.post(()->toast(activity.getString(R.string.map_save_failed)));}})).show();}
    private void pointMore(){
        if(selected==null)return;SavedPoint p=selected;
        boolean localOnly=CloudDataPolicy.isLocalOnlyBeta();
        int deleteLabel=localOnly?R.string.data_delete_from_phone:R.string.map_delete;
        new AlertDialog.Builder(activity).setItems(new String[]{activity.getString(R.string.map_set_location),
                activity.getString(localOnly?R.string.data_storage_info:R.string.map_retry_sync),activity.getString(deleteLabel)},(d,w)->{
            if(w==0)actions.setLocation(p);
            else if(w==1){
                if(localOnly)new AlertDialog.Builder(activity).setTitle(R.string.data_local_storage_title)
                        .setMessage(activity.getString(R.string.data_local_storage_summary)+"\n\n"+activity.getString(R.string.data_previous_cloud_notice))
                        .setPositiveButton(android.R.string.ok,null).show();
                else actions.sync(p);
            }else new AlertDialog.Builder(activity).setTitle(deleteLabel)
                    .setMessage(PointSyncQueue.get(activity).deleteNotice(p))
                    .setNegativeButton(R.string.map_cancel,null).setPositiveButton(deleteLabel,(q,n)->{
                        closeOverlay();if(destination!=null&&destination.id==p.id){navigate(null);toast(activity.getString(R.string.map_target_deleted));}actions.delete(p);
                    }).show();
        }).show();
    }
    private void bindPoint(){if(pointSheet!=null&&selected!=null)pointSheet.bind(selected,location,imperial,debugFixture==null?PointSyncQueue.get(activity).pointStatus(selected):activity.getString(R.string.map_debug_readonly));}
    public void openPointForQa(long id){if(com.fiskentra.app.BuildConfig.DEBUG){SavedPoint p=points.find(id);if(p!=null){pointMenu(p);sheet.setExpanded(true);}}}
    private void edit(SavedPoint existing, double lat, double lon) {
        LinearLayout form = form();
        EditText label = input(form, "Point name / designation", existing == null ? "" : existing.title); label.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        String[] types = {"Waypoint", "Catch", "Tackle change", "Camp", "Hazard", "Sighting"};
        Spinner type = spinner(form, "Point type", types);
        if (existing != null) { for (int i = 0; i < types.length; i++) if (types[i].equals(existing.type)) type.setSelection(i); type.setEnabled(false); }
        // The first choice follows the point type: a fish for a catch, a tent for a camp.
        String[] symbols = {"", "●", "⚑", "🐟", "⛺", "!", "★", "◆", "✚"}, symbolNames = symbols.clone(); symbolNames[0] = "By type";
        Spinner icon = spinner(form, "Marker icon", symbolNames);
        String[] colorNames = {"By type", "Gold", "Green", "Blue", "Purple", "Red", "White"};
        int[] colors = {0, 0xffffc455, 0xff53d689, 0xff68c4ff, 0xffc59bff, 0xfff67267, 0xffffffff};
        Spinner color = spinner(form, "Color", colorNames);
        Spinner size = spinner(form, "Size", new String[]{"Small", "Medium", "Large"});
        int[] sizes = {12, 18, 26};
        ImageView preview = new ImageView(activity); preview.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout previewBox = new FrameLayout(activity); form.addView(previewBox, new LayoutParams(-1, dp(72)));
        previewBox.addView(preview, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        Runnable update = () -> {
            SavedPoint sample = new SavedPoint(-1, 0, 0, 0, types[type.getSelectedItemPosition()], "", null, null, "",
                    symbols[icon.getSelectedItemPosition()], colors[color.getSelectedItemPosition()], sizes[size.getSelectedItemPosition()]);
            GradientDrawable circle = new GradientDrawable(); circle.setShape(GradientDrawable.OVAL);
            circle.setColor(sample.color == 0 ? MapTilerMapView.colorFor(sample.type) : sample.color);
            preview.setBackground(circle); preview.setImageBitmap(previewImages.get(sample));
            int side = dp(sample.size * 2), inset = side / 6; preview.setPadding(inset, inset, inset, inset);
            android.view.ViewGroup.LayoutParams box = preview.getLayoutParams(); box.width = side; box.height = side; preview.setLayoutParams(box);
        };
        java.util.function.Consumer<SavedPoint> show = style -> {
            icon.setSelection(Math.max(0, Arrays.asList(symbols).indexOf(style.symbol)));
            int found = 0; for (int i = 0; i < colors.length; i++) if (colors[i] == style.color) found = i;
            color.setSelection(found); size.setSelection(style.size <= 12 ? 0 : style.size >= 24 ? 2 : 1);
        };
        if (existing != null) show.accept(existing);
        AdapterView.OnItemSelectedListener changed = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                // A new point starts with the look saved for its type.
                if (parent == type && existing == null) show.accept(new SavedPoint(-1, 0, 0, 0, types[pos], "", null, null, "",
                        prefs.getString(types[pos] + "_symbol", ""), prefs.getInt(types[pos] + "_color", 0), prefs.getInt(types[pos] + "_size", 18)));
                update.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        };
        type.setOnItemSelectedListener(changed); icon.setOnItemSelectedListener(changed); color.setOnItemSelectedListener(changed); size.setOnItemSelectedListener(changed);
        CheckBox defaults = new CheckBox(activity); defaults.setText(R.string.map_ui_default_appearance); form.addView(defaults);
        ScrollView scroll = new ScrollView(activity); scroll.addView(form);
        new AlertDialog.Builder(activity).setTitle(existing == null ? "New point" : "Point appearance").setView(scroll).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    SavedPoint point = existing == null ? points.add(lat, lon, types[type.getSelectedItemPosition()], "") : existing;
                    int chosenColor = colors[color.getSelectedItemPosition()], chosenSize = sizes[size.getSelectedItemPosition()]; String symbol = symbols[icon.getSelectedItemPosition()];
                    point = points.style(point.id, label.getText().toString().trim(), symbol, chosenColor, chosenSize);
                    if (point == null) { toast("Point no longer exists"); return; }
                    selected = point;
                    if (defaults.isChecked()) prefs.edit().putInt(point.type + "_color", chosenColor).putInt(point.type + "_size", chosenSize).putString(point.type + "_symbol", symbol).apply();
                    if (destination != null && destination.id == point.id) { destination=point;map.setDestination(point);prefs.edit().putString("nav_label",point.title).apply(); }
                    actions.saved(point);
                    update(lastPosition, lastSignals); toast("Point saved on this device");
                }).show();
    }
    private void navigate(SavedPoint point) {
        if(point!=null&&!point.hasLocation()){actions.setLocation(point);return;}
        if(point!=null&&backtrack!=null&&backtrack.active()){
            new AlertDialog.Builder(activity).setTitle(R.string.backtrack_replace_title).setMessage(R.string.map_replace_backtrack).setNegativeButton(R.string.map_cancel,null).setPositiveButton(R.string.map_navigate,(d,w)->{backtrack.stop();navigate(point);}).show();return;
        }
        map.setDirectGuidance(true);
        destination = point; arrived = false;nearDestination=false;arrivalPolicy.reset();map.setDestination(point);
        SharedPreferences.Editor edit = prefs.edit().putString("route_profile","direct");
        if (point == null) edit.remove("nav_lat").remove("nav_lon").remove("nav_label").remove("nav_id");
        else edit.putString("nav_lat", Double.toString(point.latitude)).putString("nav_lon", Double.toString(point.longitude)).putString("nav_label", point.title).putLong("nav_id",point.id);
        if (point != null) { mode = "Navigation"; edit.putString("panel_mode", mode); }
        edit.apply(); actions.navigationChanged(); renderPanel(); updateNavigation();
    }
    private void showDestination() {
        if(destination==null)search();
        else map.lookAt(destination.latitude,destination.longitude);
    }
    private void routeOptions() {
        if(backtrack!=null&&backtrack.active()){
            new AlertDialog.Builder(activity).setTitle("Return guidance").setItems(new String[]{"Full track","Trip & recording","Stop guidance"},(d,w)->{
                if(w==0)map.showBacktrackRoute(backtrack.route());else if(w==1)trips();else backtrack.stop();
            }).show();return;
        }
        if(destination==null){search();return;}
        new AlertDialog.Builder(activity).setTitle("Boat guidance")
                .setItems(new String[]{"Guidance overview","Show destination","Change destination","Stop guidance","Guidance information"},(d,w)->{
                    if(w==0)map.showRoute();
                    else if(w==1)showDestination();
                    else if(w==2)search();
                    else if(w==3)navigate(null);
                    else new AlertDialog.Builder(activity).setTitle("Boat guidance").setMessage("Offline GPS distance and bearing to your selected point. The line shows the direction; it does not calculate a navigable water route. Return along a recorded track is available from Trip tools.").setPositiveButton("Close",null).show();
                }).show();
    }
    private void updateNavigation() {
        boolean returning=backtrack!=null&&backtrack.active();
        if(returning){
            // The card of the return has the same title and its own buttons.
            map.setNavigating(true);guidance.setVisibility(GONE);hud.status(backtrackTitle);
            backtrackDock.setVisibility(sheet==null?VISIBLE:GONE);updateMapInsets();return;
        }
        boolean ready=guidanceReady();
        updateNavigationState(ready);
        hud.status(navigation.getText().toString());
        updateMapInsets();
    }
    private void updateNavigationState(boolean ready) {
        nearDestination=false;
        map.setNavigating(destination!=null);guidance.setVisibility(destination!=null&&sheet==null?VISIBLE:GONE);
        if(destination==null){setTextIfChanged(navigation,"Choose a point on the water");return;}
        String name=destination.title.isEmpty()?"Destination":destination.title;
        if(!ready){setTextIfChanged(navigation,guidanceWaitMessage()+"\n"+name);return;}
        double meters=FieldNavigation.distance(location.getLatitude(),location.getLongitude(),destination.latitude,destination.longitude);
        double bearing=(FieldNavigation.bearing(location.getLatitude(),location.getLongitude(),destination.latitude,destination.longitude)+360)%360;
        nearDestination=arrivalPolicy.update(meters,location.hasAccuracy()?location.getAccuracy():Double.NaN);
        if(nearDestination&&!arrived){toast("Destination reached");arrived=true;}
        // The same direction as the arrow on the map, so that both agree while the boat moves.
        double facing=map.orientation();
        String direction=!nearDestination&&Double.isFinite(facing)?" - turn "+Math.round(FieldNavigation.turn(bearing,facing))+"\u00b0":"";
        setTextIfChanged(navigation,(nearDestination?"Destination reached":BoatArrivalPolicy.distanceLabel(meters,imperial)+" to destination")+"\n"+name+direction);
    }
    /** Normal and Satellite in turn. */
    private void switchMapType() {
        map.setBaseStyle(nextMapType());
        describeMapType();
        if (mapTypeToast != null) mapTypeToast.cancel();
        mapTypeToast = Toast.makeText(activity, activity.getString(R.string.map_type_shown, MapTilerMapView.styleName(map.getBaseStyle())), Toast.LENGTH_SHORT);
        mapTypeToast.show();
    }
    private String nextMapType() {
        return MapTilerMapView.STYLE_HYBRID.equals(map.getBaseStyle()) ? MapTilerMapView.STYLE_OUTDOOR : MapTilerMapView.STYLE_HYBRID;
    }
    private void describeMapType() {
        mapTypeButton.setContentDescription(activity.getString(R.string.map_type_switch,
                MapTilerMapView.styleName(map.getBaseStyle()), MapTilerMapView.styleName(nextMapType())));
    }
    private void setLayer(int index, boolean on) {
        layers[index] = on;
        map.setLayers(layers[0], layers[1], layers[2]);
        prefs.edit().putBoolean(LAYER_KEYS[index], on).apply();
        applyFishingLayers();
    }
    private void applyFishingLayers(){
        List<SavedPoint> catches=mapPoints;
        if(!heatSpecies.isEmpty()){
            ArrayList<SavedPoint> chosen=new ArrayList<>();
            for(SavedPoint point:mapPoints){String species=point.catchDetails==null?"":point.catchDetails.species;if(heatSpecies.equals(species))chosen.add(point);}catches=chosen;
        }
        map.setFishingLayers(layers[3],layers[4],layers[5],layers[6],layers[7],catches,historyTrips,historyIds,depthOpacity,heatOpacity,imperial);
    }
    private void showMarineCredits() {
        if (disposed || !isShown() || !hasWindowFocus()) {
            return;
        }
        int activeCredits = (layers[4] ? DEPTH_CREDIT : 0) | (layers[5] ? SEA_MARKS_CREDIT : 0);
        int newCredits = activeCredits & ~shownMarineCredits;
        if (newCredits == 0) {
            return;
        }
        List<String> credits = new ArrayList<>(2);
        if ((newCredits & DEPTH_CREDIT) != 0) {
            credits.add(activity.getString(R.string.map_depth_attribution));
        }
        if ((newCredits & SEA_MARKS_CREDIT) != 0) {
            credits.add(activity.getString(R.string.map_sea_marks_attribution));
        }
        marineCredits.setText(android.text.TextUtils.join("\n", credits));
        marineCredits.setVisibility(VISIBLE);
        shownMarineCredits |= newCredits;
        int timeout = 5000;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.view.accessibility.AccessibilityManager accessibility =
                    activity.getSystemService(android.view.accessibility.AccessibilityManager.class);
            if (accessibility != null) {
                timeout = accessibility.getRecommendedTimeoutMillis(timeout,
                        android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
            }
        }
        ui.removeCallbacks(hideMarineCredits);
        ui.postDelayed(hideMarineCredits, timeout);
    }
    private void updateLayerDialogStatus() {
        if (disposed || layerDialogStatus == null) {
            return;
        }
        String status = map.fishingLayerStatus();
        setTextIfChanged(layerDialogStatus, status.isEmpty()
                ? activity.getString(R.string.map_additional_layers_off) : status);
    }
    private void layerOptions(){
        if(disposed)return;if(layerOptionsDialog!=null){layerOptionsDialog.dismiss();layerOptionsDialog=null;}
        LinearLayout body=new LinearLayout(activity);body.setOrientation(VERTICAL);body.setPadding(dp(20),dp(4),dp(20),dp(12));
        layerDialogStatus=MapUi.text(activity,"",13,false);body.addView(layerDialogStatus);updateLayerDialogStatus();
        addOpacityControl(body,"Depth opacity",depthOpacity,value->{depthOpacity=value;prefs.edit().putFloat("depth_opacity",value).apply();applyFishingLayers();});
        addOpacityControl(body,"Catch heatmap opacity",heatOpacity,value->{heatOpacity=value;prefs.edit().putFloat("heat_opacity",value).apply();applyFishingLayers();});
        Button species=MapUi.button(activity,R.string.map_filter_types,()->{layerOptionsDialog.dismiss();chooseHeatSpecies();},false);species.setText(activity.getString(R.string.map_ui_catch_species,heatSpecies.isEmpty()?activity.getString(R.string.map_ui_all_species):heatSpecies));body.addView(species);
        Button history=MapUi.button(activity,R.string.map_return_saved,()->{layerOptionsDialog.dismiss();chooseHistoryTrips();},false);history.setText(activity.getString(R.string.map_ui_past_trips,historyIds.isEmpty()?activity.getString(R.string.map_ui_all_recent):historyIds.contains("__none__")?activity.getString(R.string.map_ui_none):getResources().getQuantityString(R.plurals.map_ui_selected_trips,historyIds.size(),historyIds.size())));body.addView(history);
        Button pointFilters=MapUi.button(activity,R.string.map_filter_title,()->{layerOptionsDialog.dismiss();filters();},false);pointFilters.setText(R.string.map_ui_point_filters);body.addView(pointFilters);
        TextView legendTitle=MapUi.text(activity,"Depth colour legend · metres relative to Lowest Astronomical Tide (LAT). The colour scale is non-linear.",13,true);legendTitle.setPadding(0,dp(14),0,dp(8));body.addView(legendTitle);
        ImageView legend=new ImageView(activity);legend.setImageResource(R.drawable.depth_legend);legend.setScaleType(ImageView.ScaleType.FIT_CENTER);legend.setBackgroundColor(Color.WHITE);legend.setContentDescription("EMODnet depth scale: red at zero to ten metres, yellow near fifty, green near one hundred fifty to four hundred fifty, cyan near one thousand, blue at two to three thousand five hundred, dark at six thousand metres");LayoutParams legendLp=new LayoutParams(dp(198),dp(275));legendLp.gravity=Gravity.CENTER_HORIZONTAL;body.addView(legend,legendLp);
        TextView details=MapUi.text(activity,"Wind applies at the selected point, otherwise your fresh GPS location or the map centre. The arrow points downwind.\n\nThe moving lines show where the wind of the last hour blows around the visible map: pale up to 2 m/s, turquoise to 5, green to 8, yellow to 11, orange to 15 and red above. Between the points of the weather model the wind is estimated.\n\nThe heatmap shows your recorded catches and follows point filters; it does not predict fish. Past trips show up to 12 completed routes, each in a different colour.\n\nDepth contours cover marine areas; inland and near-shore coverage may be missing. Depths and sea marks are reference information and do not check boat-route clearance.",13,false);details.setPadding(0,dp(12),0,dp(12));body.addView(details);
        TextView sources=MapUi.text(activity,"",12,false);sources.setText(android.text.Html.fromHtml("Weather data by <a href=\"https://open-meteo.com/\">Open-Meteo.com</a> · <a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a><br><br>Depths: <a href=\"https://emodnet.ec.europa.eu/en/bathymetry\">EMODnet Bathymetry</a> · <a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a><br><br>Sea marks: © <a href=\"https://www.openseamap.org/\">OpenSeaMap</a> and © <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap contributors</a> · underlying data ODbL; rendered tiles <a href=\"https://creativecommons.org/licenses/by-sa/2.0/\">CC BY-SA 2.0</a>",android.text.Html.FROM_HTML_MODE_LEGACY));sources.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());sources.setLinkTextColor(ACCENT);body.addView(sources);
        ScrollView scroll=new ScrollView(activity);scroll.addView(body);
        layerOptionsDialog=new AlertDialog.Builder(activity).setTitle("Layer options & sources").setView(scroll).setPositiveButton("Done",null).setNeutralButton("Retry online layers",(d,w)->map.retryFishingLayers()).create();
        layerOptionsDialog.setOnDismissListener(d->{layerDialogStatus=null;layerOptionsDialog=null;});layerOptionsDialog.show();
    }
    private void addOpacityControl(LinearLayout body,String title,float initial,java.util.function.Consumer<Float> changed){
        TextView label=MapUi.text(activity,title+" · "+Math.round(initial*100)+"%",14,true);label.setPadding(0,dp(14),0,0);body.addView(label);
        SeekBar slider=new SeekBar(activity);slider.setMax(80);slider.setProgress(Math.round(initial*100)-20);slider.setContentDescription(title);slider.setMinimumHeight(dp(48));body.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar view,int progress,boolean user){label.setText(activity.getString(R.string.map_ui_opacity,title,progress+20));if(user)changed.accept((progress+20)/100f);}public void onStartTrackingTouch(SeekBar view){}public void onStopTrackingTouch(SeekBar view){}});
    }
    private void chooseHeatSpecies(){
        TreeSet<String> found=new TreeSet<>();for(SavedPoint point:allPoints)if("Catch".equals(point.type)&&point.catchDetails!=null&&!point.catchDetails.species.isEmpty())found.add(point.catchDetails.species);
        ArrayList<String> values=new ArrayList<>();values.add("");values.addAll(found);String[] labels=new String[values.size()];labels[0]="All species";for(int i=1;i<labels.length;i++)labels[i]=values.get(i);
        new AlertDialog.Builder(activity).setTitle("Catch heatmap species").setSingleChoiceItems(labels,Math.max(0,values.indexOf(heatSpecies)),(d,w)->{heatSpecies=values.get(w);prefs.edit().putString("heat_species",heatSpecies).apply();applyFishingLayers();d.dismiss();}).setNegativeButton("Done",null).setOnDismissListener(d->{if(!disposed)layerOptions();}).show();
    }
    private void chooseHistoryTrips(){
        ArrayList<FishingDay> available=new ArrayList<>();for(FishingDay day:historyTrips)if(!day.isActive()&&com.fiskentra.app.model.PastTripGeometry.hasLine(day.route))available.add(day);
        available.sort((a,b)->Long.compare(b.startedAt,a.startedAt));
        if(available.isEmpty()){new AlertDialog.Builder(activity).setTitle("Past trips").setMessage("No completed trips with recorded tracks yet. Completed recorded trips will appear here.").setPositiveButton("Done",null).setOnDismissListener(d->{if(!disposed)layerOptions();}).show();return;}
        String[] labels=new String[available.size()+1];boolean[] checked=new boolean[labels.length];labels[0]="All recent trips (up to 12)";checked[0]=historyIds.isEmpty();
        java.text.DateFormat date=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT);
        for(int i=0;i<available.size();i++){FishingDay day=available.get(i);labels[i+1]=date.format(new Date(day.startedAt));checked[i+1]=historyIds.isEmpty()||historyIds.contains(Long.toString(day.id));}
        new AlertDialog.Builder(activity).setTitle("Choose past trips").setMultiChoiceItems(labels,checked,(dialog,index,on)->{
            AlertDialog chooser=(AlertDialog)dialog;
            if(index==0){historyIds.clear();if(!on)historyIds.add("__none__");for(int i=1;i<checked.length;i++){checked[i]=on;chooser.getListView().setItemChecked(i,on);}}
            else {if(historyIds.isEmpty())for(FishingDay day:available)historyIds.add(Long.toString(day.id));historyIds.remove("__none__");String id=Long.toString(available.get(index-1).id);if(on)historyIds.add(id);else historyIds.remove(id);if(historyIds.isEmpty())historyIds.add("__none__");checked[0]=false;chooser.getListView().setItemChecked(0,false);}
            prefs.edit().putStringSet("history_ids",new HashSet<>(historyIds)).apply();applyFishingLayers();
        }).setPositiveButton("Done",null).setOnDismissListener(d->{if(!disposed)layerOptions();}).show();
    }
    /** One tap must not end a recording on the water. */
    private void confirmStop() {
        new AlertDialog.Builder(activity).setTitle("Stop and save the trip?").setMessage("Recording stops and the trip goes to your journal.")
                .setNegativeButton("Keep recording", null).setPositiveButton("Stop & save", (d, w) -> { if (tracks.isActive()) actions.toggleTrip(); }).show();
    }
    private void trips() {
        if(debugReadOnly())return;
        ArrayList<String> labels = new ArrayList<>(); ArrayList<Runnable> choices = new ArrayList<>();
        java.util.function.BiConsumer<String, Runnable> choice = (label, action) -> { labels.add(label); choices.add(action); };
        if (tracks.isActive()) {
            choice.accept(tracks.isPaused() ? "Resume recording" : "Pause recording", () -> { tracks.setPaused(!tracks.isPaused()); update(lastPosition, lastSignals); });
            choice.accept("Stop & save trip", this::confirmStop);
        } else choice.accept("Start new trip", actions::toggleTrip);
        choice.accept("Trip details", this::tripDetails);
        choice.accept(activity.getString(R.string.map_return), () -> startBacktrack(Long.toString(tracks.startedAt()), trackSnapshot));
        choice.accept(activity.getString(R.string.map_return_saved), this::savedBacktrack);
        choice.accept("Trip history", actions::history);
        choice.accept("Export GPX", actions::export);
        new AlertDialog.Builder(activity).setTitle(String.format(Locale.US, "Trip · %.2f km", com.fiskentra.app.model.FieldNavigation.distanceMeters(trackSnapshot) / 1000))
            .setItems(labels.toArray(new String[0]), (d, which) -> choices.get(which).run()).show();
    }
    public void resumeSensors() {
        if(!listening)invalidateHeading();
        if (!listening && rotation != null) listening = sensors.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI);
    }
    public void pauseSensors() { sensors.unregisterListener(this); listening = false; invalidateHeading(); }
    private void invalidateHeading(){ui.removeCallbacks(headingExpired);heading=Double.NaN;map.setHeading(heading);if(!disposed)updateNavigation();}
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        resumeSensors();
        ui.post(this::showMarineCredits);
    }
    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) {
            ui.post(this::showMarineCredits);
        }
    }
    @Override protected void onDetachedFromWindow() {
        cancelHazardPlacement();
        hazardDialogs.close();
        disposed = true;
        if (layerOptionsDialog != null) {
            layerOptionsDialog.dismiss();
        }
        dataGeneration++;
        dataWorker.shutdownNow();
        ui.removeCallbacksAndMessages(null);
        if (backtrack != null) {
            backtrack.close();
        }
        pauseSensors();
        super.onDetachedFromWindow();
    }
    @Override public void onSensorChanged(SensorEvent event) {
        long now = android.os.SystemClock.elapsedRealtime();
        if(!listening)return;
        if(event.accuracy==SensorManager.SENSOR_STATUS_UNRELIABLE||!MapCameraPolicy.sensorFresh(event.timestamp/1000000L,now)){invalidateHeading();return;}
        if (now - lastSensorUpdate < 100) return;
        lastSensorUpdate = now;
        float[] matrix = new float[9], angles = new float[3]; SensorManager.getRotationMatrixFromVector(matrix, event.values); SensorManager.getOrientation(matrix, angles);
        double declination = location == null ? 0 : new android.hardware.GeomagneticField((float)location.getLatitude(), (float)location.getLongitude(), (float)location.getAltitude(), System.currentTimeMillis()).getDeclination();
        heading = (Math.toDegrees(angles[0]) + declination + 360) % 360;
        ui.removeCallbacks(headingExpired);ui.postDelayed(headingExpired,Math.max(1,MapCameraPolicy.HEADING_MAX_AGE_MILLIS-(now-event.timestamp/1000000L)));
        // True bearing navigation requires a location for magnetic declination correction.
        map.setHeading(location == null ? Double.NaN : heading);
        updateNavigation();
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { if(accuracy==SensorManager.SENSOR_STATUS_UNRELIABLE)invalidateHeading(); }

    private void refreshData(){
        final int request=++dataGeneration;final MapFilterPolicy selectedFilter=filter;
        final com.fiskentra.app.debug.MapDebugFixture fixture=debugFixture;
        dataWorker.execute(()->{
            PointLedger.Snapshot snapshot=points.snapshot();List<SavedPoint> source=fixture==null?snapshot.points:fixture.points;String trip=Long.toString(fixture==null?points.currentTripId():fixture.tripId);List<double[]> line=fixture==null?tracks.points():fixture.track;double distance=FieldNavigation.distanceMeters(line);
            List<FishingDay> days=fixture!=null&&"layers".equals(fixture.name)?fixture.pastTrips:new FishingDayStore(activity).all();
            long nextHistoryRevision=historySignature(days);
            List<SavedPoint> events=com.fiskentra.app.model.TripEventPolicy.forTrack(source,days,tracks.startedAt(),tracks.isActive()?Long.MAX_VALUE:tracks.stoppedAt());
            List<SavedPoint> filtered=selectedFilter.apply(source,trip);ArrayList<SavedPoint> placed=new ArrayList<>();for(SavedPoint p:filtered)if(p.hasLocation())placed.add(p);
            ui.post(()->{if(disposed||request!=dataGeneration)return;
                if(dataRevision!=snapshot.revision||appliedFilter!=selectedFilter||!appliedTrip.equals(trip)||allPoints!=source){dataRevision=snapshot.revision;allPoints=source;filteredPoints=filtered;mapPoints=Collections.unmodifiableList(placed);appliedFilter=selectedFilter;appliedTrip=trip;}
                currentTrip=trip;tripEvents=events;if(historyRevision!=nextHistoryRevision){historyTrips=days;historyRevision=nextHistoryRevision;}if(!sameTrack(trackSnapshot,line))trackSnapshot=line;trackDistance=distance;
                if(selected!=null){SavedPoint latest=fixture!=null?selected:points.find(selected.id);if(latest==null){closeOverlay();}else if(!selectedFilter.matches(latest,trip)){closeOverlay();toast(activity.getString(R.string.map_filter_hidden));}else selected=latest;}
                if(destination!=null&&destination.id>0&&points.find(destination.id)==null){navigate(null);toast(activity.getString(R.string.map_target_deleted));}
                if(destination!=null&&destination.id>0){SavedPoint latest=points.find(destination.id);if(latest!=null&&latest.hasLocation()){if(latest.latitude!=destination.latitude||latest.longitude!=destination.longitude)navigate(latest);else{destination=latest;map.setDestination(latest);}}}
                map.setData(lastPosition,mapPoints,trackSnapshot,selected);applyFishingLayers();bindPoint();
                renderPanel();updateMapInsets();
            });
        });
    }
    public void setDebugDataset(String name){
        if(!com.fiskentra.app.BuildConfig.DEBUG||disposed)return;
        final int request=++debugDatasetGeneration;++dataGeneration;
        closeOverlay();if("off".equals(name)){debugFixture=null;if(realFilter!=null)filter=realFilter;if(realMode!=null)mode=realMode;realFilter=null;realMode=null;map.endDebugCamera();dataRevision=-1;update(lastPosition,lastSignals);return;}
        if(!"standard".equals(name)&&!"stress".equals(name)&&!"layers".equals(name))return;
        dataWorker.execute(()->{try{com.fiskentra.app.debug.MapDebugFixture fixture=com.fiskentra.app.debug.MapDebugFixture.create(name);ui.post(()->{if(disposed||request!=debugDatasetGeneration)return;if(realFilter==null){realFilter=filter;realMode=mode;map.beginDebugCamera();}debugFixture=fixture;filter=MapFilterPolicy.all();dataRevision=-1;mode="Map";map.lookAt(fixture.centerLatitude,fixture.centerLongitude);if("layers".equals(name))map.showBounds(54.215,12.16,54.145,12.04);update(lastPosition,lastSignals);});}catch(IllegalArgumentException ignored){}});
    }
    public void debugZoomBy(double delta){if(com.fiskentra.app.BuildConfig.DEBUG&&Double.isFinite(delta))map.zoomBy(Math.max(-1,Math.min(1,delta)));}
    private boolean debugReadOnly(){if(debugFixture==null)return false;toast(activity.getString(R.string.map_debug_readonly));return true;}
    private void startBacktrack(String id,List<double[]> line){Runnable start=()->{closeOverlay();updateGps(lastPosition);backtrack.update(location);backtrack.start(id,System.currentTimeMillis(),line);};if(destination!=null||backtrack.active())new AlertDialog.Builder(activity).setTitle(R.string.backtrack_replace_title).setMessage(R.string.backtrack_replace_message).setNegativeButton(R.string.map_cancel,null).setPositiveButton(R.string.map_return,(d,w)->start.run()).show();else start.run();}
    private void savedBacktrack(){List<FishingDay> trips=new FishingDayStore(activity).all();String[] names=new String[trips.size()];for(int i=0;i<trips.size();i++)names[i]=java.text.DateFormat.getDateTimeInstance().format(new Date(trips.get(i).startedAt));new AlertDialog.Builder(activity).setTitle(R.string.map_return_saved).setItems(names,(d,w)->{FishingDay trip=trips.get(w);startBacktrack(Long.toString(trip.id),trip.route);}).setNegativeButton(R.string.map_cancel,null).show();}
    private boolean sameTrack(List<double[]> a,List<double[]> b){if(a==b)return true;if(a.size()!=b.size())return false;return a.isEmpty()||Arrays.equals(a.get(0),b.get(0))&&Arrays.equals(a.get(a.size()-1),b.get(b.size()-1));}
    private static long historySignature(List<FishingDay> trips){long hash=1;for(FishingDay day:trips){hash=31*hash+day.id;hash=31*hash+day.startedAt;hash=31*hash+day.endedAt;for(double[] point:day.route){hash=31*hash+point.length;for(double value:point)hash=31*hash+Double.doubleToLongBits(value);}}return hash;}
    private void updateSpeed(Location fix){
        if(fix==null)speedMeasurement.clear();
        double measured=fix!=null&&fix.hasSpeed()?fix.getSpeed():Double.NaN;
        double uncertainty=fix!=null&&fix.hasSpeedAccuracy()?fix.getSpeedAccuracyMetersPerSecond():Double.NaN;
        String value=speedMeasurement.update(measured,uncertainty,fix==null?0:fix.getElapsedRealtimeNanos(),android.os.SystemClock.elapsedRealtimeNanos(),imperial);
        if (!value.equals(speedValue)) {
            speedValue = value;
            int unit = value.lastIndexOf(' ');
            android.text.SpannableString large = new android.text.SpannableString(value.substring(0, unit) + "\n" + value.substring(unit + 1));
            large.setSpan(new android.text.style.RelativeSizeSpan(.4f), unit + 1, large.length(), 0);
            speed.setText(large);
            speed.setContentDescription(activity.getString(R.string.map_boat_speed, value));
        }
        speed.setTextColor(value.startsWith("--") ? MUTED : INK);
    }
    private void updateGps(Location fix){
        boolean fine=activity.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED;
        boolean permission=fine||activity.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED;
        android.location.LocationManager manager=activity.getSystemService(android.location.LocationManager.class);boolean enabled=manager!=null&&(android.os.Build.VERSION.SDK_INT>=28?manager.isLocationEnabled():manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)||manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER));
        LocationQualityPolicy.State state=LocationQualityPolicy.state(permission,enabled,fix!=null,fix==null?0:fix.getElapsedRealtimeNanos(),android.os.SystemClock.elapsedRealtimeNanos());String label;
        if(state!=LocationQualityPolicy.State.FRESH)location=null;map.setPositionLive(state==LocationQualityPolicy.State.FRESH);
        switch(state){case PERMISSION_REQUIRED:label=activity.getString(R.string.map_gps_permission);break;case LOCATION_DISABLED:label=activity.getString(R.string.map_gps_disabled);break;case STALE:label=activity.getString(R.string.map_gps_stale,Math.max(0,(android.os.SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos())/1000000000L));break;case FRESH:label=fix.hasAccuracy()?activity.getString(R.string.map_gps_accuracy,MapUi.distance(fix.getAccuracy(),imperial)):activity.getString(R.string.map_gps_unknown);break;default:label=activity.getString(R.string.map_gps_locating);}
        String compactGps=state==LocationQualityPolicy.State.FRESH?(fix.hasAccuracy()?"\u00b1"+MapUi.distance(fix.getAccuracy(),imperial):"GPS"):state==LocationQualityPolicy.State.LOCATION_DISABLED?"GPS off":state==LocationQualityPolicy.State.PERMISSION_REQUIRED?"GPS!":"GPS...";
        setTextIfChanged(gps,compactGps);gps.setTextColor(state==LocationQualityPolicy.State.FRESH?INK:Palette.AMBER);
        updateSpeed(state==LocationQualityPolicy.State.FRESH?fix:null);
        String signalDescription=signalsWithBattery()+". "+label+". "+activity.getString(R.string.map_boat_speed,speedValue);if(!android.text.TextUtils.equals(statusChip.getContentDescription(),signalDescription))statusChip.setContentDescription(signalDescription);
        String gpsNotice="";if(state!=LocationQualityPolicy.State.FRESH)gpsNotice=label;else if(!fine)gpsNotice=activity.getString(R.string.map_gps_approximate);
        String notice=map.getMapStatus();
        if(!gpsNotice.isEmpty())notice=notice.isEmpty()?gpsNotice:notice+"\n"+gpsNotice;
        setTextIfChanged(mapNotice,notice);mapNotice.setVisibility(notice.isEmpty()?GONE:VISIBLE);updateOfflineCoverage();
    }
    private void updateLocate(MapCameraPolicy.Mode value,boolean available){if(locateButton==null)return;locateButton.setIcon(value==MapCameraPolicy.Mode.FOLLOW_HEADING?R.drawable.ic_navigation:R.drawable.ic_current_location);locateButton.setColor(value==MapCameraPolicy.Mode.FREE?INK:ACCENT);locateButton.setContentDescription(activity.getString(value==MapCameraPolicy.Mode.FREE?R.string.map_camera_free:value==MapCameraPolicy.Mode.FOLLOW_HEADING?R.string.map_camera_heading:available?R.string.map_camera_position:R.string.map_heading_unavailable));}
    private void showOverlay(String kind,View content){
        cancelHazardPlacement();
        if(sheet!=null)removeSheet(true);
        hideSaved();overlayMode=kind;overlayFocus=activity.getCurrentFocus();sheet=new MapSheet(activity,this::closeOverlay);sheet.content(content);
        if("SEARCH".equals(kind))sheet.setExpanded(true);
        FrameLayout.LayoutParams sheetLp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);sheetLp.topMargin=dp(148);stage.addView(sheet,sheetLp);
        sheet.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateMapInsets());tools.setVisibility(GONE);backtrackDock.setVisibility(GONE);guidance.setVisibility(GONE);hud.compact(true);
        if("SEARCH".equals(kind)){
            showSearchField(true);
            searchInput.requestFocus();searchInput.post(()->{if(!disposed&&"SEARCH".equals(overlayMode))activity.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(searchInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);});
        }else{hideSearchKeyboard();content.setFocusableInTouchMode(true);content.requestFocus();}
        updateMapInsets();
    }
    private void removeSheet(boolean restore){
        boolean wasSearch="SEARCH".equals(overlayMode);
        if(sheet!=null){stage.removeView(sheet);sheet=null;}pointSheet=null;quickAdd=null;overlayMode="NONE";hud.compact(false);
        if(wasSearch){searchInput.clearFocus();searchInput.setText("");searchInput.setHint("Search places");hideSearchKeyboard();requestFocus();showSearchField(false);}
        if(restore){selected=null;map.closeSelection();map.setPreview(null);}
        if(!wasSearch&&overlayFocus!=null&&overlayFocus!=searchInput)overlayFocus.requestFocus();overlayFocus=null;
        renderPanel();updateMapInsets();
    }
    private void closeOverlay(){cancelHazardPlacement();removeSheet(true);map.setTapToPlace(false);updateOfflineCoverage();}
    private void showSearchField(boolean show){
        searchBar.setVisibility(show?VISIBLE:GONE);
        for(View button:new View[]{searchButton,menuButton,mapTypeButton})button.setVisibility(show?GONE:VISIBLE);
    }
    private void hideSearchKeyboard(){activity.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(searchInput.getWindowToken(),0);}
    public boolean handleBack(){
        if (placeHazardZone != null) { cancelHazardPlacement(); return true; }
        if(sheet==null)return false;
        View focus=activity.getCurrentFocus();
        if(focus instanceof EditText){focus.clearFocus();hideSearchKeyboard();if(focus==searchInput)closeOverlay();return true;}
        if(sheet.collapse())return true;closeOverlay();return true;
    }
    private void updateWindLine(){
        if(windLine==null)return;
        String text=map.windStatus();
        boolean show=layers[3]&&sheet==null&&!windPanelFits&&text!=null&&!text.isEmpty();
        if(show&&!android.text.TextUtils.equals(windLine.getText(),text))windLine.setText(text);
        int visibility=show?VISIBLE:GONE;if(windLine.getVisibility()!=visibility)windLine.setVisibility(visibility);
    }
    private void updateMapInsets(){
        if(disposed||stage==null||information==null||backtrackDock==null)return;
        int top=Math.max(dp(72),(searchBar.getVisibility()==VISIBLE?searchBar:searchButton).getBottom()+dp(8));
        FrameLayout.LayoutParams infoLp=(FrameLayout.LayoutParams)information.getLayoutParams();
        // The status icons take the corner; the open search field pushes them below itself.
        int infoTop=searchBar.getVisibility()==VISIBLE?top:dp(STATUS_TOP_DP);if(infoLp.topMargin!=infoTop){infoLp.topMargin=infoTop;information.setLayoutParams(infoLp);}
        int dock=backtrack!=null&&backtrack.active()?backtrackDock.getHeight():0;
        int bottom=sheet!=null?sheet.getHeight():guidance.getVisibility()==VISIBLE?guidance.getHeight():dock;
        int gap = dp(8);
        FrameLayout.LayoutParams speedLp=(FrameLayout.LayoutParams)speed.getLayoutParams();if(speedLp.topMargin!=top){speedLp.topMargin=top;speed.setLayoutParams(speedLp);}
        int speedBottom = top + speed.getHeight();
        int windTop = speedBottom + gap;
        FrameLayout.LayoutParams windLp=(FrameLayout.LayoutParams)windHud.getLayoutParams();if(windLp.topMargin!=windTop){windLp.topMargin=windTop;windHud.setLayoutParams(windLp);}
        // The buttons stand a quarter of the map above its bottom edge, unless the wind panel needs that room.
        int highest = stage.getHeight() - windTop - Math.max(windFullHeight, windHud.getHeight()) - tools.getMeasuredHeight() - 2 * gap;
        int toolsBottom = Math.max(bottom + dp(12) + scaleBar.getHeight(), Math.min(stage.getHeight() / 4, highest));
        int rightClearance = toolsBottom + tools.getMeasuredHeight() + gap;
        // Previously the whole Wind panel went invisible when it did not fit (short screens, large
        // display/font size). Fall back to a compact panel first so the layer never silently vanishes.
        if(!windCompact&&windHud.getHeight()>0)windFullHeight=windHud.getHeight();
        boolean wantCompact=sheet==null&&windFullHeight>0&&!com.fiskentra.app.model.WindLayerPolicy.indicatorFits(windTop,windFullHeight,stage.getHeight(),rightClearance,false);
        // Runs inside a layout pass: post view changes so Android actually re-lays them out.
        if(wantCompact!=windCompact){windCompact=wantCompact;post(()->{if(!disposed)map.compactWindIndicator(windCompact);});}
        boolean windFits=com.fiskentra.app.model.WindLayerPolicy.indicatorFits(windTop,windHud.getHeight(),stage.getHeight(),rightClearance,sheet!=null);
        windHud.setVisibility(windFits?VISIBLE:INVISIBLE);
        if(windPanelFits!=windFits){windPanelFits=windFits;post(()->{if(!disposed)updateWindLine();});}
        int safeTop=Math.max(windFits?windTop+windHud.getHeight():speedBottom,information.getBottom())+gap;
        if(sheet!=null){FrameLayout.LayoutParams sheetLp=(FrameLayout.LayoutParams)sheet.getLayoutParams();int minimumTop=top+dp(72);if(sheetLp.topMargin!=minimumTop){sheetLp.topMargin=minimumTop;sheet.setLayoutParams(sheetLp);}}
        int toolsEnd = dp(14);
        FrameLayout.LayoutParams toolLp = (FrameLayout.LayoutParams) tools.getLayoutParams();
        if (toolLp.bottomMargin != toolsBottom || toolLp.getMarginEnd() != toolsEnd) {
            toolLp.bottomMargin = toolsBottom;
            toolLp.setMarginEnd(toolsEnd);
            tools.setLayoutParams(toolLp);
        }
        // The Google logo and the credits stand above the scale, which takes the whole width.
        int scaleTop=bottom+dp(8)+(sheet==null?scaleBar.getHeight():0);moveAbove(scaleBar,bottom+dp(8));moveAbove(marineCredits,scaleTop+dp(36));moveAbove(savedBar,scaleTop+dp(36));
        tools.setVisibility(sheet==null?VISIBLE:GONE);scaleBar.setVisibility(sheet==null?VISIBLE:GONE);map.setControlInsets(safeTop,scaleTop);
    }
    private void moveAbove(View view,int bottom){
        FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)view.getLayoutParams();
        if(params.bottomMargin!=bottom){params.bottomMargin=bottom;view.setLayoutParams(params);}
    }
    private void toggleMenu(){
        if("MENU".equals(overlayMode))closeOverlay();else openMenu();
    }
    private void openMenu(){
        MapMenuPanel menu=new MapMenuPanel(activity);
        menu.group(activity.getString(R.string.map_menu_show));
        for(int i=0;i<LAYER_NAMES.length;i++){int index=i;menu.tile(LAYER_ICONS[i],LAYER_LABELS[i],LAYER_NAMES[i],layers[i],on->setLayer(index,on));}
        menu.tile(R.drawable.ic_compass,"Compass","Compass",prefs.getBoolean("position_compass",true),this::setCompass);
        menu.tile(R.drawable.ic_current_location,"Ring","Distance ring",prefs.getBoolean("range_ring",false),this::setRangeRing);
        menu.group(activity.getString(R.string.map_menu_tools));
        menuItem(menu,R.drawable.ic_route,"Trip & recording","",this::trips);
        menuItem(menu,R.drawable.ic_cloud_sun,"Weather & forecast","",actions::forecast);
        menuItem(menu,R.drawable.ic_list_check,"Point filters",filter.active()?"On":"",this::filters);
        menuItem(menu,R.drawable.ic_alert_triangle,activity.getString(R.string.map_hazards),"",this::showHazards);
        menuItem(menu,R.drawable.ic_download,"GPX routes","",this::importedRoutes);
        menuItem(menu,R.drawable.ic_layers,"Layer options & sources","",this::layerOptions);
        menuItem(menu,R.drawable.ic_bluetooth,"Connections & GPS","",this::signalDetails);
        showOverlay("MENU",menu);
    }
    private void menuItem(MapMenuPanel menu,int icon,String title,String detail,Runnable action){
        menu.item(icon,title,detail,()->{closeOverlay();action.run();});
    }
    private void tripDetails(){
        mode=tracks.isActive()?"Track":"Trip";renderPanel();
        if(card.getParent() instanceof ViewGroup)((ViewGroup)card.getParent()).removeView(card);
        showOverlay("TRIP",card);
    }
    private void setCompass(boolean on){prefs.edit().putBoolean("position_compass",on).apply();map.setPositionCompass(on);}
    /** Scale ring around the live position; its distance follows the zoom. */
    private void setRangeRing(boolean on){
        prefs.edit().putBoolean("range_ring",on).apply();map.setRangeRing(on,imperial);
        if(on&&lastPosition==null)Toast.makeText(activity,"The ring appears when GPS finds your position",Toast.LENGTH_SHORT).show();
    }
    /** Reloads the imported GPX reference lines; pass a route to frame it once it is drawn. */
    public void refreshImportedRoutes(long frameRouteId){
        dataWorker.execute(()->{
            List<com.fiskentra.app.data.ImportedRouteStore.Route> routes=new com.fiskentra.app.data.ImportedRouteStore(activity).all();
            List<List<double[]>> segments=new ArrayList<>();List<double[]> frame=new ArrayList<>();
            for(com.fiskentra.app.data.ImportedRouteStore.Route route:routes){segments.addAll(route.segments);if(route.id==frameRouteId)for(List<double[]> s:route.segments)frame.addAll(s);}
            ui.post(()->{if(disposed)return;map.setImportedRoutes(segments);if(frame.size()>=2)map.showTrack(frame);});
        });
    }
    private void importedRoutes(){
        dataWorker.execute(()->{
            List<com.fiskentra.app.data.ImportedRouteStore.Route> routes=new com.fiskentra.app.data.ImportedRouteStore(activity).all();
            ui.post(()->{
                if(disposed)return;
                if(routes.isEmpty()){new AlertDialog.Builder(activity).setTitle("GPX routes").setMessage("No imported routes yet. Use Import GPX to add tracks or routes from a GPX file.").setPositiveButton("Import GPX",(d,w)->actions.importGpx()).setNegativeButton("Close",null).show();return;}
                String[] labels=new String[routes.size()];
                for(int i=0;i<routes.size();i++){com.fiskentra.app.data.ImportedRouteStore.Route r=routes.get(i);labels[i]=r.name+" · "+r.pointCount()+" points";}
                new AlertDialog.Builder(activity).setTitle("GPX routes").setItems(labels,(d,w)->routeMenu(routes.get(w))).setPositiveButton("Import GPX",(d,w)->actions.importGpx())
                        .setNegativeButton("Close",null).setNeutralButton("Delete all",(d,w)->new AlertDialog.Builder(activity).setTitle("Delete all imported routes?")
                                .setMessage("The lines are removed from the map. Your GPX files and saved points stay unchanged.")
                                .setPositiveButton("Delete",(x,y)->dataWorker.execute(()->{new com.fiskentra.app.data.ImportedRouteStore(activity).clear();ui.post(()->{if(!disposed)refreshImportedRoutes(0);});}))
                                .setNegativeButton("Cancel",null).show()).show();
            });
        });
    }
    private void routeMenu(com.fiskentra.app.data.ImportedRouteStore.Route route){
        new AlertDialog.Builder(activity).setTitle(route.name).setItems(new String[]{"Show on map","Delete route"},(d,w)->{
            if(w==0){List<double[]> all=new ArrayList<>();for(List<double[]> s:route.segments)all.addAll(s);map.showTrack(all);}
            else dataWorker.execute(()->{new com.fiskentra.app.data.ImportedRouteStore(activity).delete(route.id);ui.post(()->{if(!disposed)refreshImportedRoutes(0);});});
        }).setNegativeButton("Close",null).show();
    }
    private void filters(){MapFilterPanel body=new MapFilterPanel(activity,filter,allPoints,currentTrip,new FishingDayStore(activity).all(),new MapFilterPanel.Actions(){public void apply(MapFilterPolicy value){applyFilter(value);}public void list(){visiblePoints();}});showOverlay("FILTERS",body);}
    private void applyFilter(MapFilterPolicy value){filter=value;if(debugFixture==null)prefs.edit().putString("filter_scope",value.scope).putString("filter_trip",value.tripId).putLong("filter_from",value.fromUtc).putLong("filter_to",value.toUtc).putStringSet("filter_types",value.types).putBoolean("filter_favorite",value.favorite).apply();closeOverlay();update(lastPosition,lastSignals);}
    private void visiblePoints(){
        LinearLayout body=MapUi.column(activity);body.addView(MapUi.text(activity,getResources().getQuantityString(R.plurals.map_visible_count,filteredPoints.size()-mapPoints.size(),mapPoints.size(),filteredPoints.size()-mapPoints.size()),18,true));
        if(filteredPoints.isEmpty())body.addView(MapUi.button(activity,R.string.map_filter_reset,()->{filter=MapFilterPolicy.all();filters();},true));
        List<SavedPoint> listing=filteredPoints;ArrayAdapter<SavedPoint> adapter=new ArrayAdapter<SavedPoint>(activity,android.R.layout.simple_list_item_1,listing){
            @Override public View getView(int position,View convert,android.view.ViewGroup parent){TextView row=(TextView)super.getView(position,convert,parent);SavedPoint p=getItem(position);String name=p.title.isEmpty()?p.type:p.title;row.setText(p.hasLocation()?name:activity.getString(R.string.map_ui_point_without_location,name,activity.getString(R.string.map_no_location)));row.setTextColor(INK);row.setMinHeight(dp(48));return row;}
        };
        ListView list=new ListView(activity);list.setAdapter(adapter);list.setOnItemClickListener((p,v,index,id)->pointMenu(listing.get(index)));body.addView(list,new LayoutParams(-1,dp(240)));showOverlay("FILTERS",body);
    }
    private void updateOfflineCoverage(){map.clearCoverage();}

    private LinearLayout form() { LinearLayout layout = new LinearLayout(activity); layout.setOrientation(VERTICAL); layout.setPadding(dp(20), dp(8), dp(20), dp(8)); return layout; }
    private EditText input(LinearLayout form, String hint, String value) { EditText field = new EditText(activity); field.setHint(hint); field.setSingleLine(true); field.setText(value); form.addView(field); return field; }
    private Spinner spinner(LinearLayout form, String title, String[] items) {
        TextView label = new TextView(activity); label.setText(title); form.addView(label);
        Spinner spinner = new Spinner(activity); ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, items); adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); spinner.setAdapter(adapter); form.addView(spinner); return spinner;
    }
    private TextView text(String value, int size) { TextView text = new TextView(activity); text.setText(value); text.setTextColor(INK); text.setTextSize(size); text.setGravity(Gravity.CENTER_VERTICAL); text.setFontFeatureSettings("tnum"); return text; }
    private GradientDrawable surface(int color, int radius, int stroke) { GradientDrawable bg = new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(radius)); bg.setStroke(dp(1), stroke); return bg; }
    private LinearLayout row() { LinearLayout row = new LinearLayout(activity); row.setGravity(Gravity.CENTER_VERTICAL); return row; }
    private View rule() { View v = new View(activity); v.setBackgroundColor(Palette.LINE); v.setLayoutParams(new LayoutParams(-1, dp(1))); return v; }
    private LinearLayout metric(TextView value, TextView label) { LinearLayout col = new LinearLayout(activity); col.setOrientation(VERTICAL); col.setGravity(Gravity.CENTER); value.setGravity(Gravity.CENTER); value.setTypeface(Typeface.DEFAULT_BOLD); value.setSingleLine(true); value.setAutoSizeTextTypeUniformWithConfiguration(14,23,1,android.util.TypedValue.COMPLEX_UNIT_SP); label.setTextColor(MUTED); label.setGravity(Gravity.CENTER); col.addView(value, new LayoutParams(-1, dp(32))); col.addView(label); return col; }
    private Button button(String label, Runnable action) { Button button = new Button(activity); button.setText(label); button.setTextSize(13); button.setTextColor(INK); button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Palette.RIPPLE), surface(NAVY,12,LINE), null)); button.setAllCaps(false); button.setMinHeight(0); button.setMinimumHeight(0); button.setMinWidth(0); button.setMinimumWidth(0); button.setPadding(dp(6), 0, dp(6), 0); button.setOnClickListener(v -> action.run()); return button; }
    private void setTextIfChanged(TextView view,CharSequence value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void toast(String message) { Toast.makeText(activity, message, Toast.LENGTH_LONG).show(); }
}
