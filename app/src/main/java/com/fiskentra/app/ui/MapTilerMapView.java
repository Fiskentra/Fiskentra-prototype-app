package com.fiskentra.app.ui;

import android.content.Context;
import android.graphics.*;
import android.location.Location;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import com.fiskentra.app.BuildConfig;
import com.fiskentra.app.R;
import com.fiskentra.app.model.HazardPolygonGeometry;
import com.fiskentra.app.model.MapHazard;
import com.fiskentra.app.model.SavedPoint;
import com.fiskentra.app.model.FishingDay;
import com.fiskentra.app.model.BacktrackRoute;
import com.fiskentra.app.model.FieldNavigation;
import com.fiskentra.app.model.MapFilterPolicy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import com.fiskentra.app.model.MapCameraPolicy;
import com.fiskentra.app.model.MapScalePolicy;
import com.fiskentra.app.model.LocationQualityPolicy;
import com.fiskentra.app.location.FiskentraLocationManager;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.Projection;
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polygon;
import com.google.android.gms.maps.model.PolygonOptions;
import java.util.*;

/** Google Maps host. The historical class name retains the existing screen contract. */
public final class MapTilerMapView extends FrameLayout {
    public static final String STYLE_OUTDOOR = "google-normal", STYLE_HYBRID = "google-satellite", STYLE_TOPO = "google-terrain", STYLE_OCEAN = "google-hybrid";
    public interface StyleListener { void onStyleLoading(String id); void onStyleLoaded(String id); void onStyleError(String id); }
    public static String normalizeStyleId(String id) {
        if (STYLE_HYBRID.equals(id) || "hybrid-v4".equals(id) || "hybrid".equals(id)) return STYLE_HYBRID;
        if (STYLE_TOPO.equals(id) || "topo-v4".equals(id)) return STYLE_TOPO;
        if (STYLE_OCEAN.equals(id)) return STYLE_OCEAN;
        return STYLE_OUTDOOR;
    }
    public static String normalizeOnlineStyleId(String id) {
        String style = normalizeStyleId(id);
        if (STYLE_HYBRID.equals(style) || STYLE_OCEAN.equals(style)) {
            return STYLE_HYBRID;
        }
        return STYLE_OUTDOOR;
    }
    public static String styleName(String id) { String style=normalizeStyleId(id); return STYLE_HYBRID.equals(style) ? "Satellite" : STYLE_TOPO.equals(style) ? "Terrain" : STYLE_OCEAN.equals(style) ? "Hybrid" : "Normal"; }
    public void setOverlayVisibility(boolean points, boolean track) { setLayers(points, track, showLabels); }
    public void recenter() { locate(); }
    public void northUp() { north(); }
    public void zoomBy(double amount) { overviewBounds=null;insetGeneration++;if (map != null) map.moveCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder(map.getCameraPosition()).zoom((float)Math.max(1, Math.min(20, map.getCameraPosition().zoom + amount))).build())); }
    public interface Listener {
        void onPlace(double latitude, double longitude);
        void onPoint(SavedPoint point);
        default void onHazard(MapHazard hazard) {}
        default void onHazardStroke(List<MapHazard.Vertex> samples) {}
        default void onCluster(List<SavedPoint> points) { onPoint(points.get(0)); }
        default void onCameraMode(MapCameraPolicy.Mode mode, boolean orientationAvailable) {}
        default void onCameraIdle() {}
        default void onCameraMove() {}
        /** The direction at the top of the map, in degrees from north. */
        default void onMapStatusChanged() {}
        default void onLayersChanged() {}
    }
    private final MapView mapView;
    private final MarkerOverlay overlay;
    private final HazardStrokeOverlay strokeOverlay;
    private final ExecutorService geometryWorker = Executors.newSingleThreadExecutor();
    private long geometryGeneration, overviewGeneration;
    private int styleGeneration;
    private boolean loadingStyle, neutralStyle, basemapLoaded;
    private final StyleListener styleListener;
    private GoogleMap map;
    private Listener listener;
    private Location location;
    private List<SavedPoint> points = Collections.emptyList();
    private List<MapHazard> hazards = Collections.emptyList();
    private final List<Marker> hazardMarkers = new ArrayList<>();
    private final List<Circle> hazardCircles = new ArrayList<>();
    private final List<Polygon> hazardPolygons = new ArrayList<>();
    private BitmapDescriptor hazardIcon;
    private List<MapHazard.Vertex> hazardDraft = Collections.emptyList();
    private Polygon hazardDraftPolygon;
    private List<double[]> track = Collections.emptyList();
    private SavedPoint selected, destination;
    private boolean directGuidance=true;
    private final MapCameraPolicy camera = new MapCameraPolicy();
    private GoogleMapFeatureRenderer renderer;
    private MarineTileLayers marineLayers;
    private LocalFishingLayers fishingLayers;
    private final MapWindLayer windLayer;
    private final WindFlowView windView;
    private final MapWindFlow windFlow;
    private boolean windVisible, depthsVisible, seamarksVisible, historyVisible, layerImperial;
    private List<FishingDay> historyTrips=Collections.emptyList();
    private List<double[]> backtrack=Collections.emptyList();
    private SavedPoint preview;
    private CameraPosition selectionCamera;
    private MapCameraPolicy.Mode selectionMode;
    private CameraPosition selectionRestore;
    private MapCameraPolicy.Mode selectionRestoreMode;
    private long selectionGeneration;
    private long pendingSelectedId=Long.MIN_VALUE;
    private double selectionZoom;
    private double orientation=Double.NaN, animatedBearing=Double.NaN;
    private long headingSampleMillis;
    private long animatedFix;
    /** Zoom that the camera still has to reach after locating; a new GPS fix may interrupt the animation. */
    private double followZoom=Double.NaN;
    private boolean navigating;
    private boolean positionLive=true;
    public void setPositionLive(boolean value){if(positionLive==value)return;positionLive=value;if(overlay!=null)overlay.invalidate();}
    private double[] coverage;
    private boolean coverageReady;
    private boolean started, resumed, destroyed, positioned, follow, tapToPlace;
    private boolean showPoints = true, showTrack = true, showLabels = true;
    private String baseStyle;
    private String mapStatus = "Loading map…";
    private double heading = Double.NaN;
    private long focusedId = -1;
    private LatLng pendingCenter;
    private LatLngBounds overviewBounds;
    private boolean overviewPending;
    private long insetGeneration;
    /** The view to keep until pending inset changes are committed; valid while no other camera action came after it. */
    private CameraPosition insetCamera;
    private long insetCameraGeneration;
    private boolean debugCamera,debugSavedPositioned;
    private CameraPosition debugSavedCamera;
    private MapCameraPolicy.Mode debugSavedMode;
    private LatLng debugSavedPendingCenter;
    private int controlTop, controlBottom;
    public void setControlInsets(int top, int bottom) {
        if (top == controlTop && bottom == controlBottom) return;
        // Changes come in quick succession at start. A position read between them is already shifted
        // by the new padding, and the map would creep a little at every start.
        if(insetCamera==null||insetCameraGeneration!=insetGeneration)insetCamera=map==null||destroyed?null:map.getCameraPosition();
        CameraPosition before=insetCamera;
        controlTop=top;controlBottom=bottom;animatedFix=0;applyControlInsets();queueSelectionCamera();
        long request=++insetGeneration;insetCameraGeneration=request;
        postOnAnimation(()->{
            if(request!=insetGeneration)return;
            insetCamera=null;
            if(destroyed||map==null||selectionCamera!=null||selectionRestore!=null)return;
            if(camera.mode()!=MapCameraPolicy.Mode.FREE){updateCamera();return;}
            if(overviewBounds!=null){fitOverview();return;}
            // setPadding caches insets until a camera transform. Commit them while keeping
            // a manually chosen geographic center and zoom, even when FREE has no GPS updates.
            if(before!=null)map.moveCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder(before).build()));
        });
    }
    private double[] cameraPadding(){
        int height=getHeight();int top=Math.max(0,controlTop),bottom=Math.max(0,controlBottom);
        int minimumViewport=(int)dp(80);
        if(height>0){
            // Keep native Google attribution above the sheet when the keyboard reduces map height.
            int availableInsets=Math.max(0,height-minimumViewport);
            bottom=Math.min(bottom,availableInsets);top=Math.min(top,availableInsets-bottom);
        }
        int ahead=navigating&&selected==null&&camera.mode()!=MapCameraPolicy.Mode.FREE
                ?Math.min(Math.max(0,(height-top-bottom)/3),Math.max(0,height-top-bottom-minimumViewport)):0;
        return new double[]{0,top+ahead,0,bottom};
    }
    private void applyControlInsets() {
        if (map == null||destroyed) return;
        double[] padding=cameraPadding();map.setPadding(0,(int)padding[1],0,(int)padding[3]);
    }
    private void queueSelectionCamera(){
        if(selectionCamera==null&&selectionRestore==null)return;
        final long request=++selectionGeneration;
        postOnAnimation(()->{
            if(destroyed||map==null||request!=selectionGeneration)return;
            if(selectionCamera!=null&&selected!=null&&selected.hasLocation()){
                map.stopAnimation();map.moveCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder(map.getCameraPosition()).target(new LatLng(selected.latitude,selected.longitude)).zoom((float)selectionZoom).build()));
            }else if(selectionRestore!=null){
                CameraPosition restore=selectionRestore;MapCameraPolicy.Mode mode=selectionRestoreMode;selectionRestore=null;
                map.stopAnimation();map.moveCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder(restore).build()));
                camera.restore(mode.name());animatedFix=0;animatedBearing=Double.NaN;notifyMode();
            }
            overlay.invalidate();
        });
    }

    public MapTilerMapView(Context context) { this(context, context.getSharedPreferences("field_map", 0).getString("style", STYLE_OUTDOOR), null); }
    public MapTilerMapView(Context context, String requestedStyle, StyleListener styleListener) {
        super(context);
        this.styleListener = styleListener;
        baseStyle = normalizeStyleId(requestedStyle);
        overlay = new MarkerOverlay(context);
        strokeOverlay = new HazardStrokeOverlay(context);
        windLayer = new MapWindLayer(context, this::notifyLayers);
        windView = new WindFlowView(context);
        windView.setVisibility(GONE);
        windFlow = new MapWindFlow(context, windView, this::notifyLayers);
        if (BuildConfig.GOOGLE_MAPS_API_KEY.trim().isEmpty()) {
            mapView = null;
            neutralStyle = true;
            mapStatus = "Google Maps API key is missing";
            android.widget.TextView message = new android.widget.TextView(context);
            message.setText("Google Maps is not configured yet.\nPlease install a build configured for Google Maps.");
            message.setTextColor(Color.WHITE); message.setGravity(android.view.Gravity.CENTER);
            message.setPadding((int)dp(24),(int)dp(24),(int)dp(24),(int)dp(24));
            setBackgroundColor(Palette.PANEL); addView(message,new LayoutParams(-1,-1));
            if (styleListener != null) post(() -> { if(!destroyed)styleListener.onStyleError(baseStyle); });
            return;
        }
        mapView = new MapView(context, new GoogleMapOptions().mapType(googleMapType())
                .compassEnabled(false).tiltGesturesEnabled(false).mapToolbarEnabled(false));
        mapView.onCreate(null);
        addView(mapView, new LayoutParams(-1, -1));
        addView(windView, new LayoutParams(-1, -1));
        addView(overlay, new LayoutParams(-1, -1));
        addView(strokeOverlay, new LayoutParams(-1, -1));
        mapView.getMapAsync(value -> {
            if (destroyed) return;
            map = value; renderer=new GoogleMapFeatureRenderer(context,map);
            marineLayers=new MarineTileLayers(context,map,this::notifyLayers);
            fishingLayers=new LocalFishingLayers(context,map);
            android.content.SharedPreferences saved=context.getSharedPreferences("field_map",0);
            camera.restore(saved.getString("camera_mode","FREE"));
            applyControlInsets();
            if(saved.contains("camera_lat"))try {
                double lat=Double.parseDouble(saved.getString("camera_lat","")),lon=Double.parseDouble(saved.getString("camera_lon",""));
                if(Double.isFinite(lat)&&Double.isFinite(lon)&&Math.abs(lat)<=85&&Math.abs(lon)<=180){movePosition(new CameraPosition.Builder().target(new LatLng(lat,lon)).zoom(saved.getFloat("camera_zoom",13)).bearing(saved.getFloat("camera_bearing",0)).build());positioned=true;}
            }catch(NumberFormatException ignored){}
            if(debugCamera&&debugSavedCamera==null){debugSavedCamera=map.getCameraPosition();debugSavedMode=camera.mode();debugSavedPositioned=positioned;}
            map.getUiSettings().setCompassEnabled(false);
            map.getUiSettings().setTiltGesturesEnabled(false);
            map.getUiSettings().setMapToolbarEnabled(false);
            map.getUiSettings().setIndoorLevelPickerEnabled(false);
            map.setIndoorEnabled(false);
            applyControlInsets();
            drawImportedRoutes();
            loadBaseStyle();
            map.setOnCameraMoveListener(() -> { moveWind(); overlay.invalidate(); if(listener!=null)listener.onCameraMove(); });
            map.setOnCameraIdleListener(() -> { renderer.refreshCamera();moveWind();overlay.invalidate(); persistCamera(); if(marineLayers!=null)marineLayers.refreshView();refreshWind(); if(listener!=null)listener.onCameraIdle(); });
            map.setOnCameraMoveStartedListener(reason -> {
                strokeOverlay.cancelStroke();
                if (reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) { follow = false; followZoom=Double.NaN; camera.gesture(); notifyMode(); selectionCamera=null;selectionRestore=null;pendingSelectedId=Long.MIN_VALUE;selectionGeneration++;overviewBounds=null;insetGeneration++;overviewGeneration++; positioned = true; }
            });
            map.setOnMapLongClickListener(coordinate -> {
                if (listener != null) listener.onPlace(coordinate.latitude, coordinate.longitude);
            });
            map.setOnMarkerClickListener(marker -> {
                if(listener==null)return true;
                if(tapToPlace){LatLng p=marker.getPosition();listener.onPlace(p.latitude,p.longitude);return true;}
                if (marker.getTag() instanceof MapHazard) {
                    listener.onHazard((MapHazard) marker.getTag());
                    return true;
                }
                return renderer.tapMarker(marker,listener);
            });
            map.setOnMapClickListener(coordinate -> {
                if (listener == null) return;
                if (tapToPlace) { listener.onPlace(coordinate.latitude,coordinate.longitude); return; }
                Hit hit = overlay.hit(toScreen(coordinate));
                if (hit != null) { if (hit.members.size() > 1) listener.onCluster(hit.members); else listener.onPoint(hit.point); return; }
                PointF tapped = toScreen(coordinate);
                if (preview != null) { PointF shown=toScreen(new LatLng(preview.latitude,preview.longitude));if(Math.hypot(tapped.x-shown.x,tapped.y-shown.y)<=dp(24))return; }
                if(renderer.tap(tapped, listener)){camera.gesture();notifyMode();}
            });
            renderData();
            renderHazards();
            renderHazardDraft();
            updateCamera();
        });
    }
    public void setListener(Listener value) { listener = value; notifyMode(); notifyMapStatus(); }
    private void notifyMapStatus() { if(listener!=null)listener.onMapStatusChanged(); }
    public void setHazardDrawing(boolean enabled) {
        if (destroyed || enabled == (strokeOverlay.getVisibility() == VISIBLE)) return;
        strokeOverlay.cancelStroke();
        strokeOverlay.setVisibility(enabled ? VISIBLE : GONE);
        if (enabled) {
            if (map != null) map.stopAnimation();
            camera.gesture();
            follow = false;
            positioned = true;
            notifyMode();
        }
    }
    public void setTapToPlace(boolean enabled) {
        tapToPlace = enabled;
        if (enabled) {
            follow = false;
            camera.gesture();
            notifyMode();
            positioned = true;
        }
    }
    public void setHazards(List<MapHazard> value) {
        if (destroyed) return;
        hazards = new ArrayList<>(value);
        renderHazards();overlay.invalidate();
    }
    private void renderHazards() {
        if (map == null) return;
        clearHazards();
        for (MapHazard hazard : hazards) {
            LatLng center = new LatLng(hazard.latitude, hazard.longitude);
            if (hazard.isPolygon()) {
                List<LatLng> boundary = new ArrayList<>();
                for (MapHazard.Vertex vertex : hazard.vertices) {
                    boundary.add(new LatLng(vertex.latitude, vertex.longitude));
                }
                hazardPolygons.add(map.addPolygon(new PolygonOptions().addAll(boundary).geodesic(true)
                        .strokeColor(0xffef5044).fillColor(0x30ef5044).strokeWidth(dp(2.5f)).zIndex(3)));
                center = boundary.get(0);
            } else if (hazard.isZone()) {
                hazardCircles.add(map.addCircle(new CircleOptions().center(center).radius(hazard.radiusMeters)
                        .strokeColor(0xffef5044).fillColor(0x30ef5044).strokeWidth(dp(2.5f))
                        .zIndex(3)));
            }
            Marker marker = map.addMarker(new MarkerOptions().position(center).title(hazard.name)
                    .icon(hazardIcon()).anchor(.5f, .5f).zIndex(6));
            if (marker != null) {
                marker.setTag(hazard);
                hazardMarkers.add(marker);
            }
        }
    }
    private BitmapDescriptor hazardIcon() {
        if (hazardIcon == null) {
            int size = Math.round(dp(32));
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
            paint.setColor(0xffb92f28);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - dp(1.5f), paint);
            android.graphics.drawable.Drawable icon = getContext().getDrawable(R.drawable.ic_alert_triangle).mutate();
            int inset = Math.round(dp(4));
            icon.setTint(Color.WHITE);
            icon.setBounds(inset, inset, size - inset, size - inset);
            icon.draw(canvas);
            hazardIcon = BitmapDescriptorFactory.fromBitmap(bitmap);
        }
        return hazardIcon;
    }
    private void clearHazards() {
        for (Marker marker : hazardMarkers) marker.remove();
        for (Circle circle : hazardCircles) circle.remove();
        for (Polygon polygon : hazardPolygons) polygon.remove();
        hazardMarkers.clear();
        hazardCircles.clear();
        hazardPolygons.clear();
    }
    public void setHazardDraft(List<MapHazard.Vertex> vertices) {
        if (destroyed) return;
        hazardDraft = new ArrayList<>(vertices);
        renderHazardDraft();
    }
    private void renderHazardDraft() {
        if (map == null) return;
        clearHazardDraft();
        List<LatLng> boundary = new ArrayList<>();
        for (MapHazard.Vertex vertex : hazardDraft) {
            boundary.add(new LatLng(vertex.latitude, vertex.longitude));
        }
        if (boundary.size() >= 3) {
            hazardDraftPolygon = map.addPolygon(new PolygonOptions().addAll(boundary).geodesic(true)
                    .strokeColor(0xffef5044).fillColor(0x40ef5044).strokeWidth(dp(2.5f)).zIndex(5));
        }
    }
    private void clearHazardDraft() {
        if (hazardDraftPolygon != null) { hazardDraftPolygon.remove(); hazardDraftPolygon = null; }
    }
    public void setHeading(double degrees) { if(destroyed)return;heading=degrees; headingSampleMillis=Double.isFinite(degrees)?android.os.SystemClock.elapsedRealtime():0; updateOrientation(); updateCamera(); overlay.invalidate(); }
    private void updateOrientation() {
        MapCameraPolicy.Mode before=camera.mode();boolean available=camera.orientationAvailable();
        boolean fresh=positionLive&&FiskentraLocationManager.isFresh(location);
        orientation=camera.orientation(fresh&&location.hasSpeed()?location.getSpeed():0,fresh&&location.hasBearing()?location.getBearing():Double.NaN,heading,Double.isFinite(heading),headingSampleMillis,android.os.SystemClock.elapsedRealtime());
        if(before!=camera.mode()||available!=camera.orientationAvailable())notifyMode();
    }
    public MapCameraPolicy.Mode cameraMode(){return camera.mode();}
    public boolean orientationAvailable(){return camera.orientationAvailable();}
    /** Where the arrow points: the course while moving, else the direction of the phone; NaN when unknown. */
    public double orientation(){return camera.orientationAvailable()?orientation:Double.NaN;}
    private void notifyMode(){if(listener!=null)listener.onCameraMode(camera.mode(),camera.orientationAvailable());}
    public void setPreview(SavedPoint value){preview=value;overlay.prepareMarkers();overlay.invalidate();}
    public void setNavigating(boolean value){if(navigating==value)return;navigating=value;applyControlInsets();}
    public void setCoverage(double n,double e,double s,double w,boolean ready){coverage=new double[]{n,e,s,w};coverageReady=ready;overlay.invalidate();}
    public void clearCoverage(){coverage=null;overlay.invalidate();}
    public double zoom(){return map==null?0:map.getCameraPosition().zoom;}
    private List<List<double[]>> importedSegments=Collections.emptyList();
    private final List<com.google.android.gms.maps.model.Polyline> importedLines=new java.util.ArrayList<>();
    private boolean positionCompassOn=getContext().getSharedPreferences("field_map",0).getBoolean("position_compass",true);
    /** Off leaves only the arrow of the position. */
    public void setPositionCompass(boolean on){positionCompassOn=on;overlay.invalidate();}
    /** Reference lines from imported GPX files, drawn under the recorded track. */
    private boolean rangeRingOn,rangeRingImperial;
    /** Scale ring around the live position: its radius follows the zoom and is labelled with the distance. */
    public void setRangeRing(boolean on,boolean imperial){rangeRingOn=on;rangeRingImperial=imperial;overlay.invalidate();}
    /** Outer ring radius in metres, then outer and inner (half) labels, both in the outer ring's unit. */
    static Object[] rangeRingStep(double wantedMeters,boolean imperial){
        if(imperial){double feet=wantedMeters/0.3048;if(feet<2640){double ft=Math.max(10,MapScalePolicy.niceDistance(feet));return new Object[]{ft*0.3048,MapScalePolicy.number(ft)+" ft",MapScalePolicy.number(ft/2)+" ft"};}
            double mi=MapScalePolicy.niceDistance(wantedMeters/1609.344);return new Object[]{mi*1609.344,MapScalePolicy.number(mi)+" mi",MapScalePolicy.number(mi/2)+" mi"};}
        double m=Math.max(10,MapScalePolicy.niceDistance(wantedMeters));
        if(m<1000)return new Object[]{m,MapScalePolicy.number(m)+" m",MapScalePolicy.number(m/2)+" m"};
        return new Object[]{m,MapScalePolicy.number(m/1000)+" km",m/2<1000?MapScalePolicy.number(m/2)+" m":MapScalePolicy.number(m/2000)+" km"};
    }
    public void setImportedRoutes(List<List<double[]>> segments){importedSegments=segments==null?Collections.emptyList():segments;drawImportedRoutes();}
    private void drawImportedRoutes(){
        for(com.google.android.gms.maps.model.Polyline line:importedLines)line.remove();importedLines.clear();
        if(destroyed||map==null)return;
        List<com.google.android.gms.maps.model.PatternItem> dash=java.util.Arrays.asList(new com.google.android.gms.maps.model.Dash(dp(10)),new com.google.android.gms.maps.model.Gap(dp(6)));
        for(List<double[]> segment:importedSegments){List<LatLng> part=new java.util.ArrayList<>();for(double[] p:segment)part.add(new LatLng(p[0],p[1]));if(part.size()<2)continue;
            importedLines.add(map.addPolyline(new com.google.android.gms.maps.model.PolylineOptions().addAll(part).color(0xffffa630).width(dp(3)).pattern(dash).geodesic(true).zIndex(0.5f)));}
    }
    private boolean pointDistancesOn,distancesImperial;
    /** Straight-line distance from the boat under every single point and at the destination. */
    public void setPointDistances(boolean on,boolean imperial){pointDistancesOn=on;distancesImperial=imperial;overlay.invalidate();}
    public void setBacktrack(List<double[]> line){geometryGeneration++;backtrack=line==null?Collections.emptyList():line;renderData();overlay.invalidate();}
    public void setBacktrackRoute(BacktrackRoute route) {
        if (destroyed) return; long request = ++geometryGeneration;
        if (route == null) { backtrack = Collections.emptyList(); renderData(); overlay.invalidate(); return; }
        geometryWorker.execute(() -> { List<double[]> copy = route.geometry(); post(() -> { if (destroyed || request != geometryGeneration) return; backtrack = copy; renderData(); overlay.invalidate(); }); });
    }
    public void showBacktrackRoute(BacktrackRoute route) {
        if (destroyed || route == null) return; long request = ++overviewGeneration;
        geometryWorker.execute(() -> {
            double north=-90, east=-180, south=90, west=180;
            for (BacktrackRoute.Segment segment : route.segments) for (BacktrackRoute.Point point : segment.points) { north=Math.max(north,point.latitude);south=Math.min(south,point.latitude);east=Math.max(east,point.longitude);west=Math.min(west,point.longitude); }
            double n=north,e=east,s=south,w=west;
            post(() -> { if (!destroyed && request == overviewGeneration) showBounds(n,e,s,w); });
        });
    }
    public void showTrack(List<double[]> line){if(destroyed||line==null||line.size()<2)return;LatLngBounds.Builder b=new LatLngBounds.Builder();int count=0;for(double[] p:line)if(p!=null&&p.length>=2&&FieldNavigation.validCoordinate(p[0],p[1])){b.include(new LatLng(p[0],p[1]));count++;}if(count>=2)showOverview(b.build());}
    public void showBounds(double n,double e,double s,double w){if(destroyed||!FieldNavigation.validCoordinate(n,e)||!FieldNavigation.validCoordinate(s,w)||n<s||e<w)return;showOverview(new LatLngBounds(new LatLng(s,w),new LatLng(n,e)));}
    private void showOverview(LatLngBounds bounds){
        overviewBounds=bounds;overviewPending=true;pendingCenter=null;pendingSelectedId=Long.MIN_VALUE;selectionCamera=null;selectionRestore=null;selectionGeneration++;insetGeneration++;
        follow=false;camera.gesture();notifyMode();positioned=true;fitOverview();
    }
    private void fitOverview(){
        if(destroyed||map==null||overviewBounds==null||getWidth()<=0||getHeight()<=0)return;
        overviewPending=false;
        applyControlInsets();
        map.stopAnimation();
        double[] padding=cameraPadding();
        // Google already applies the native map padding when fitting the bounds.
        int width=getWidth();
        int height=getHeight();
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(overviewBounds,width,height,(int)dp(24)));
        overlay.invalidate();
    }
    public void selectPoint(SavedPoint p){
        overviewBounds=null;insetGeneration++;
        selectionGeneration++;
        pendingSelectedId=map==null&&p!=null&&p.hasLocation()?p.id:Long.MIN_VALUE;
        pendingCenter=null;
        if(map!=null&&selectionCamera==null){selectionCamera=selectionRestore!=null?selectionRestore:map.getCameraPosition();selectionMode=selectionRestore!=null?selectionRestoreMode:camera.mode();selectionZoom=Math.max(15,map.getCameraPosition().zoom);}
        selectionRestore=null;selected=p;overlay.prepareMarkers();renderData();
        if(p!=null&&p.hasLocation()){follow=false;camera.gesture();notifyMode();positioned=true;applyControlInsets();queueSelectionCamera();}
    }
    public void closeSelection(){
        selectionGeneration++;pendingSelectedId=Long.MIN_VALUE;selected=null;focusedId=-1;overlay.prepareMarkers();renderData();overlay.invalidate();
        if(map!=null&&selectionCamera!=null){selectionRestore=selectionCamera;selectionRestoreMode=selectionMode;selectionCamera=null;map.stopAnimation();queueSelectionCamera();}
    }
    private void renderData(){if(!destroyed&&renderer!=null){renderer.visibility(showPoints,showTrack);renderer.data(points,track,selected,backtrack);refreshFishingLayers();}}
    public void setFishingLayers(boolean wind,boolean depths,boolean seamarks,boolean history,
            List<FishingDay> trips,boolean imperial){
        if(destroyed)return;
        windVisible=wind;depthsVisible=depths;seamarksVisible=seamarks;historyVisible=history;
        historyTrips=trips==null?Collections.emptyList():trips;
        layerImperial=imperial;
        refreshFishingLayers();
    }
    private void refreshFishingLayers(){
        refreshWind();
        if(destroyed||map==null)return;
        if(marineLayers!=null)marineLayers.setVisible(depthsVisible,seamarksVisible);
        if(fishingLayers!=null)fishingLayers.update(historyVisible,historyTrips);
        notifyLayers();
    }
    public View windIndicator(){return windLayer.indicator();}
    public String windStatus(){return windLayer==null?"":windLayer.status();}
    public void compactWindIndicator(boolean compact){if(windLayer!=null)windLayer.compact(compact);}
    /** Keeps the wind streaks on the map while it moves. */
    private void moveWind(){
        if(destroyed||map==null||!windVisible)return;
        CameraPosition position=map.getCameraPosition();PointF anchor=toScreen(position.target);
        windView.setCamera(position.target.latitude,position.target.longitude,position.zoom,position.bearing,anchor.x,anchor.y);
    }
    private void refreshWind(){
        if(destroyed)return;
        moveWind();windFlow.setEnabled(windVisible&&resumed);windFlow.areaChanged();
        LatLng target=map==null?null:map.getCameraPosition().target;
        if(selected!=null&&selected.hasLocation())target=new LatLng(selected.latitude,selected.longitude);
        else if(!debugCamera&&positionLive&&FiskentraLocationManager.isFresh(location))target=new LatLng(location.getLatitude(),location.getLongitude());
        windLayer.update(windVisible&&resumed,target==null?Double.NaN:target.latitude,target==null?Double.NaN:target.longitude,layerImperial);
    }
    private void notifyLayers(){if(!destroyed&&listener!=null)listener.onLayersChanged();}
    private void retryFishingLayers(){if(marineLayers!=null)marineLayers.retry();if(windLayer!=null)windLayer.retry();windFlow.retry();}
    public void beginDebugCamera(){
        if(!BuildConfig.DEBUG||debugCamera||destroyed)return;
        debugSavedCamera=map==null?null:map.getCameraPosition();debugSavedMode=camera.mode();
        debugSavedPositioned=positioned;debugSavedPendingCenter=pendingCenter;debugCamera=true;
    }
    public void endDebugCamera(){
        if(!BuildConfig.DEBUG||!debugCamera)return;
        if(map!=null){map.stopAnimation();if(debugSavedCamera!=null)movePosition(debugSavedCamera);}
        if(debugSavedMode!=null)camera.restore(debugSavedMode.name());
        positioned=debugSavedPositioned;pendingCenter=debugSavedPendingCenter;animatedFix=0;animatedBearing=Double.NaN;
        debugSavedCamera=null;debugSavedPendingCenter=null;debugCamera=false;notifyMode();
    }
    private void persistCamera(){if(map==null||destroyed||debugCamera)return;CameraPosition p=map.getCameraPosition();if(p.target==null)return;getContext().getSharedPreferences("field_map",0).edit().putString("camera_mode",camera.mode().name()).putString("camera_lat",Double.toString(p.target.latitude)).putString("camera_lon",Double.toString(p.target.longitude)).putFloat("camera_zoom",(float)p.zoom).putFloat("camera_bearing",(float)p.bearing).apply();}
    public void setDestination(SavedPoint point) { destination = point; overlay.prepareMarkers();overlay.invalidate(); }
    public void setDirectGuidance(boolean direct) { directGuidance=direct; overlay.invalidate(); }
    public void showRoute() {
        if(map==null) return;
        LatLngBounds.Builder bounds=new LatLngBounds.Builder();
        {
            if(destination==null||!destination.hasLocation())return;
            bounds.include(new LatLng(destination.latitude,destination.longitude));
            if(location!=null&&FieldNavigation.validCoordinate(location.getLatitude(),location.getLongitude()))bounds.include(new LatLng(location.getLatitude(),location.getLongitude()));
            else { lookAt(destination.latitude,destination.longitude);return; }
        }
        showOverview(bounds.build());
    }
    public void setLayers(boolean points, boolean track, boolean labels) {
        showPoints = points; showTrack = track; showLabels = labels; renderData(); overlay.invalidate();
    }
    public String getBaseStyle() { return baseStyle; }
    public String getMapStatus() { return mapStatus; }
    public String styleUrl() { return "https://api.maptiler.com/maps/" + baseStyle + "/style.json?key=" + BuildConfig.MAPTILER_API_KEY; }
    public static String styleUrl(String id) { return "https://api.maptiler.com/maps/" + normalizeStyleId(id) + "/style.json?key=" + BuildConfig.MAPTILER_API_KEY; }
    public void setBaseStyle(String style) {
        String requested = normalizeStyleId(style);
        if (requested.equals(baseStyle) && (basemapLoaded || loadingStyle)) return;
        baseStyle = requested;
        getContext().getSharedPreferences("field_map", 0).edit().putString("style", baseStyle).apply();
        if (map != null) loadBaseStyle();
    }
    public org.maplibre.android.geometry.LatLng center() { if(map==null)return null;LatLng p=map.getCameraPosition().target;return new org.maplibre.android.geometry.LatLng(p.latitude,p.longitude); }
    public boolean usingNeutralStyle() { return neutralStyle; }
    public void retryBaseStyle() { if (!destroyed && map != null) { loadBaseStyle(); retryFishingLayers(); } }
    private int googleMapType() {
        switch (baseStyle) {
            case STYLE_HYBRID:
            case STYLE_OCEAN: return GoogleMap.MAP_TYPE_HYBRID;
            case STYLE_TOPO: return GoogleMap.MAP_TYPE_TERRAIN;
            default: return GoogleMap.MAP_TYPE_NORMAL;
        }
    }
    /** A still picture of this map around a place, without points; null when Google Maps is not configured. The caller destroys it. */
    MapView still(double latitude, double longitude) {
        if (mapView == null) return null;
        CameraPosition now = map == null ? null : map.getCameraPosition();
        boolean known = Double.isFinite(latitude) && Double.isFinite(longitude);
        LatLng place = known ? new LatLng(latitude, longitude) : now == null ? new LatLng(0, 0) : now.target;
        MapView still = new MapView(getContext(), new GoogleMapOptions().liteMode(true).mapType(googleMapType()).mapToolbarEnabled(false)
                .camera(CameraPosition.fromLatLngZoom(place, now == null ? 13 : now.zoom)));
        still.onCreate(null);
        still.onResume();
        // A tap would open the Google Maps app.
        still.setClickable(false);
        still.getMapAsync(value -> value.setOnMapClickListener(tapped -> { }));
        return still;
    }
    private void loadBaseStyle() {
        if(destroyed||map==null)return;
        int token=++styleGeneration;
        basemapLoaded=false;loadingStyle=true;neutralStyle=false;
        mapStatus=getContext().getString(R.string.map_basemap_loading, styleName(baseStyle));
        if(styleListener!=null)styleListener.onStyleLoading(baseStyle);
        notifyMapStatus();
        map.setMapType(googleMapType());
        // Google delivers each requested load callback once. Request a new callback
        // after selecting the map type, including when retrying the existing type.
        map.setOnMapLoadedCallback(() -> {
            if(destroyed||token!=styleGeneration)return;
            basemapLoaded=true;loadingStyle=false;neutralStyle=false;mapStatus="";
            notifyMapStatus();
            if(styleListener!=null)styleListener.onStyleLoaded(baseStyle);
        });
        postDelayed(()->{
            if(destroyed||token!=styleGeneration||basemapLoaded)return;
            loadingStyle=false;neutralStyle=true;
            mapStatus=getContext().getString(R.string.map_basemap_load_failed, styleName(baseStyle));
            notifyMapStatus();
            if(styleListener!=null)styleListener.onStyleError(baseStyle);
        },15000);
    }
    public org.maplibre.android.geometry.LatLngBounds visibleBounds() {
        if(map==null)return null;
        LatLngBounds bounds=map.getProjection().getVisibleRegion().latLngBounds;
        return org.maplibre.android.geometry.LatLngBounds.from(bounds.northeast.latitude,bounds.northeast.longitude,bounds.southwest.latitude,bounds.southwest.longitude);
    }
    public void lookAt(double lat, double lon) {
        if (destroyed || !FieldNavigation.validCoordinate(lat, lon)) return;
        overviewBounds=null;insetGeneration++;
        pendingSelectedId=Long.MIN_VALUE;
        if (map == null) { pendingCenter = new LatLng(lat, lon); return; }
        selectionRestore=null;selectionCamera=null;selectionGeneration++;
        follow = false; camera.gesture(); notifyMode(); positioned = true;
        movePosition(new CameraPosition.Builder(map.getCameraPosition()).target(new LatLng(lat, lon)).zoom(15).build());
    }
    public void locate() {
        if (!positionLive || !FiskentraLocationManager.isFresh(location) || map==null)return;
        overviewBounds=null;insetGeneration++;
        pendingSelectedId=Long.MIN_VALUE;
        selectionRestore=null;selectionGeneration++;
        double zoom=map.getCameraPosition().zoom,wanted=MapCameraPolicy.locateZoom(zoom);
        // Coming closer is the whole step; only the next tap turns the map.
        if(wanted!=zoom)camera.gesture();
        followZoom=wanted;
        updateOrientation();camera.locate(camera.orientationAvailable());animatedFix=0;animatedBearing=Double.NaN;positioned=true;selectionCamera=null;notifyMode();updateCamera();
    }
    public void north() { overviewBounds=null;insetGeneration++;camera.north();notifyMode();if(map!=null){map.stopAnimation();map.animateCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder(map.getCameraPosition()).bearing(0).build()),350,null);} }
    public void setData(Location location, List<SavedPoint> points, List<double[]> track, SavedPoint selectedPoint) {
        this.location = location;
        this.points = points == null ? Collections.emptyList() : points;
        this.track = track == null ? Collections.emptyList() : track;
        selected = selectedPoint;
        overlay.prepareMarkers();overlay.prepareAccuracy();
        updateOrientation(); renderData(); updateCamera(); overlay.invalidate();
    }
    private void updateCamera() {
        if (map == null || destroyed || strokeOverlay.getVisibility() == VISIBLE) return;
        // Point sheets may open before Google Maps is ready; restore the saved viewport first,
        // then apply the still-current selection with measured sheet padding.
        if(pendingSelectedId!=Long.MIN_VALUE&&selected!=null&&selected.id==pendingSelectedId&&selected.hasLocation()){selectPoint(selected);return;}
        if(selectionRestore!=null)return;
        if(overviewBounds!=null&&camera.mode()==MapCameraPolicy.Mode.FREE){if(overviewPending)fitOverview();return;}
        if (pendingCenter != null) {
            LatLng center = pendingCenter; pendingCenter = null; positioned = true;
            lookAt(center.latitude, center.longitude); return;
        }
        boolean fresh=positionLive&&FiskentraLocationManager.isFresh(location);
        if(camera.mode()!=MapCameraPolicy.Mode.FREE && fresh){
            double bearing=camera.mode()==MapCameraPolicy.Mode.FOLLOW_HEADING&&Double.isFinite(orientation)?orientation:0;
            if(animatedFix==location.getElapsedRealtimeNanos()&&Double.isFinite(animatedBearing)&&Math.abs(MapCameraPolicy.delta(animatedBearing,bearing))<5)return;
            animatedFix=location.getElapsedRealtimeNanos();animatedBearing=bearing;map.stopAnimation();
            map.animateCamera(CameraUpdateFactory.newCameraPosition(new CameraPosition.Builder(map.getCameraPosition()).target(new LatLng(location.getLatitude(),location.getLongitude())).bearing((float)bearing)
                    .zoom(Double.isFinite(followZoom)?(float)followZoom:map.getCameraPosition().zoom).build()),450,new GoogleMap.CancelableCallback(){
                public void onFinish(){followZoom=Double.NaN;}
                public void onCancel(){}
            });
        } else if(!positioned){
            SavedPoint p=null;for(SavedPoint candidate:points)if(Double.isFinite(candidate.latitude)&&Double.isFinite(candidate.longitude)){p=candidate;break;}
            if(fresh||p!=null){map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(fresh?location.getLatitude():p.latitude,fresh?location.getLongitude():p.longitude),13));positioned=true;}
        }
    }
    public void start() { if (!destroyed && !started) { if(mapView!=null)mapView.onStart(); started = true; } }
    public void resume() { if (!destroyed && !resumed) { if(mapView!=null)mapView.onResume(); resumed = true; refreshWind(); } }
    public void pause() { if (!destroyed && resumed) { strokeOverlay.cancelStroke(); persistCamera(); if(mapView!=null)mapView.onPause(); resumed = false; refreshWind(); } }
    public void stop() { if (!destroyed && started) { if(mapView!=null)mapView.onStop(); started = false; } }
    public void destroy() { if (!destroyed) { pause(); stop();destroyed=true;loadingStyle=false;styleGeneration++;selectionGeneration++; if(marineLayers!=null)marineLayers.close();if(fishingLayers!=null)fishingLayers.close();if(windLayer!=null)windLayer.close();windFlow.close();if(renderer!=null)renderer.close();clearHazards();clearHazardDraft();hazardIcon=null;listener=null;geometryGeneration++;overviewGeneration++;geometryWorker.shutdownNow();if(mapView!=null)mapView.onDestroy(); } }
    public void onLowMemory() { if (!destroyed) if(mapView!=null)mapView.onLowMemory(); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); start(); resume(); }
    @Override protected void onDetachedFromWindow() { destroy(); super.onDetachedFromWindow(); }
    private void movePosition(CameraPosition position) { if(map!=null)map.moveCamera(CameraUpdateFactory.newCameraPosition(position)); }
    private PointF toScreen(LatLng coordinate) { android.graphics.Point p=map.getProjection().toScreenLocation(coordinate);return new PointF(p.x,p.y); }
    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }

    private final class HazardStrokeOverlay extends View {
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path trace = new Path();
        private final Point pixel = new Point();
        private final List<MapHazard.Vertex> samples = new ArrayList<>();
        private final float spacing = dp(2);
        private final int touchSlop;
        private final float closureRadius;
        private int pointerId = MotionEvent.INVALID_POINTER_ID;
        private float startX, startY, lastX, lastY;
        private int samplesThroughLastOutside;
        private double doubleArea, pathLength, farthestFromStart;
        private Projection projection;
        private boolean invalid;

        HazardStrokeOverlay(Context context) {
            super(context);
            setVisibility(GONE);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            closureRadius = Math.min(touchSlop, dp(10));
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeJoin(Paint.Join.ROUND);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeWidth(dp(3));
            ink.setColor(0xffef5044);
        }

        // A stroke is a continuous drawing gesture. A single tap has no drawing action.
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    cancelStroke();
                    if (map != null && !destroyed) {
                        pointerId = event.getPointerId(0);
                        projection = map.getProjection();
                        startX = event.getX();
                        startY = event.getY();
                        append(startX, startY, true);
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    cancelStroke();
                    return true;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if (pointerId == MotionEvent.INVALID_POINTER_ID) return true;
                    int index = event.findPointerIndex(pointerId);
                    if (index < 0) {
                        cancelStroke();
                        return true;
                    }
                    for (int h = 0; h < event.getHistorySize(); h++) {
                        append(event.getHistoricalX(index, h), event.getHistoricalY(index, h), false);
                    }
                    boolean finished = event.getActionMasked() == MotionEvent.ACTION_UP;
                    append(event.getX(index), event.getY(index), finished);
                    if (finished) {
                        List<MapHazard.Vertex> stroke = completedStroke(event.getX(index), event.getY(index));
                        cancelStroke();
                        if (listener != null) listener.onHazardStroke(stroke);
                    } else {
                        postInvalidateOnAnimation();
                    }
                    return true;
                default:
                    return true;
            }
        }

        private List<MapHazard.Vertex> completedStroke(float x, float y) {
            // A straight screen swipe can project to a slight geographic curve.
            double perimeter = pathLength + Math.hypot(lastX - startX, lastY - startY);
            if (invalid || farthestFromStart < touchSlop || Math.abs(doubleArea) <= dp(1) * perimeter) {
                return Collections.emptyList();
            }
            // On a return to the starting fingertip, discard just the final in-radius samples.
            // Leave small outlines and any earlier crossing in the trace for normal validation.
            if (Math.hypot(x - startX, y - startY) <= closureRadius
                    && farthestFromStart >= 3 * closureRadius && samplesThroughLastOutside >= 3) {
                return new ArrayList<>(samples.subList(0, samplesThroughLastOutside));
            }
            return new ArrayList<>(samples);
        }

        private void append(float x, float y, boolean endpoint) {
            if (invalid) return;
            if (x < 0 || y < 0 || x >= getWidth() || y >= getHeight()) {
                invalid = true;
                return;
            }
            if (!samples.isEmpty() && Math.hypot(x - lastX, y - lastY) < (endpoint ? 1 : spacing)) return;
            pixel.set(Math.round(x), Math.round(y));
            LatLng location = projection.fromScreenLocation(pixel);
            if (location == null || samples.size() == HazardPolygonGeometry.MAX_STROKE_SAMPLES) {
                invalid = true;
                return;
            }
            if (samples.isEmpty()) {
                trace.moveTo(x, y);
            } else {
                trace.lineTo(x, y);
                doubleArea += (lastX - startX) * (y - startY) - (lastY - startY) * (x - startX);
                pathLength += Math.hypot(x - lastX, y - lastY);
            }
            samples.add(new MapHazard.Vertex(location.latitude, location.longitude));
            double fromStart = Math.hypot(x - startX, y - startY);
            farthestFromStart = Math.max(farthestFromStart, fromStart);
            if (fromStart > closureRadius) samplesThroughLastOutside = samples.size();
            lastX = x;
            lastY = y;
        }

        void cancelStroke() {
            if (pointerId == MotionEvent.INVALID_POINTER_ID) return;
            pointerId = MotionEvent.INVALID_POINTER_ID;
            projection = null;
            samples.clear();
            trace.rewind();
            doubleArea = 0;
            pathLength = 0;
            invalid = false;
            farthestFromStart = 0;
            samplesThroughLastOutside = 0;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawPath(trace, ink);
        }
    }

    private final class MarkerOverlay extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Hit> hits = new ArrayList<>();
        private final MapMarkerImages markerImages;
        private final Map<Long,Bitmap> preparedMarkers=new HashMap<>();
        private final RectF markerBounds=new RectF();
        private final Path accuracyPath=new Path();
        private final Path coveragePath=new Path();
        private final PositionCompass positionCompass=new PositionCompass(getResources().getDisplayMetrics().density);
        private final DashPathEffect guidanceDash=new DashPathEffect(new float[]{dp(11),dp(7)},0);
        private final SavedPoint[] emphasizedPoints=new SavedPoint[3];
        private final Hit[] emphasizedHits=new Hit[3];
        private LatLng[] accuracyVertices;
        private final Paint ringPaint=new Paint(Paint.ANTI_ALIAS_FLAG),ringText=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final DashPathEffect ringDash=new DashPathEffect(new float[]{dp(10),dp(7)},0);
        /** The distance labels are below the position while the direction label is near the top. */
        private boolean ringLabelsBelow;
        private void placeRingLabels(double turn){
            double fromTop=Double.isFinite(turn)?Math.abs(Math.IEEEremainder(turn,360)):180;
            ringLabelsBelow=fromTop<(ringLabelsBelow?65:50);
        }
        private void drawRangeRing(Canvas canvas,PointF center){
            double[] east=LocationQualityPolicy.offset(location.getLatitude(),location.getLongitude(),100,90);
            PointF edge=project(east[0],east[1]);double pixelsPer100=Math.hypot(edge.x-center.x,edge.y-center.y);
            if(!(pixelsPer100>0.5)||!Double.isFinite(pixelsPer100))return;
            double metersPerPixel=100/pixelsPer100,wanted=Math.min(getWidth(),getHeight())*0.32*metersPerPixel;
            Object[] step=rangeRingStep(wanted,rangeRingImperial);float radius=(float)((double)step[0]/metersPerPixel);
            ringPaint.setStyle(Paint.Style.STROKE);ringPaint.setPathEffect(ringDash);
            for(float r:new float[]{radius,radius/2f}){ringPaint.setColor(0xaa101210);ringPaint.setStrokeWidth(dp(4.5f));canvas.drawCircle(center.x,center.y,r,ringPaint);
                ringPaint.setColor(Palette.ACCENT);ringPaint.setStrokeWidth(dp(2.5f));canvas.drawCircle(center.x,center.y,r,ringPaint);}
            ringPaint.setPathEffect(null);
            ringText.setTextSize(dp(13));ringText.setFakeBoldText(true);ringText.setColor(Color.WHITE);ringText.setTextAlign(Paint.Align.CENTER);
            float side=ringLabelsBelow?1:-1;
            ringLabel(canvas,center.x,center.y+side*radius,(String)step[1]);
            if(radius/2f>dp(58))ringLabel(canvas,center.x,center.y+side*radius/2f,(String)step[2]);
        }
        private void ringLabel(Canvas canvas,float x,float y,String label){
            float w=ringText.measureText(label)/2f+dp(8);
            ringPaint.setStyle(Paint.Style.FILL);ringPaint.setColor(0xee101210);canvas.drawRoundRect(x-w,y-dp(12),x+w,y+dp(12),dp(12),dp(12),ringPaint);
            ringPaint.setStyle(Paint.Style.STROKE);ringPaint.setStrokeWidth(dp(1.5f));ringPaint.setColor(Palette.ACCENT);canvas.drawRoundRect(x-w,y-dp(12),x+w,y+dp(12),dp(12),dp(12),ringPaint);
            canvas.drawText(label,x,y+dp(4.5f),ringText);
        }
        /** Names stand above the points, distances below them. */
        private void drawPointLabels(Canvas canvas){
            // Any fresh position gives a distance, with the rounding of the guidance panel; a rough one marks it as approximate.
            boolean measured=pointDistancesOn&&positionLive&&FiskentraLocationManager.isFresh(location);
            distancesAccurate=measured&&LocationQualityPolicy.guidance(location.getElapsedRealtimeNanos(),
                    android.os.SystemClock.elapsedRealtimeNanos(),location.hasAccuracy()?location.getAccuracy():Double.NaN);
            labelText.setTextAlign(Paint.Align.CENTER);labelText.setFakeBoldText(true);taken.clear();
            drawSingleLabels(canvas,measured);
            if(measured&&renderer!=null)drawClusterDistances(canvas);
        }
        /** Under a cluster: the distance to its nearest point. Where labels would overlap, the nearer cluster keeps its own. */
        private void drawClusterDistances(Canvas canvas){
            List<ClusterLabel> labels=new ArrayList<>();float radius=GoogleMapFeatureRenderer.CLUSTER_RADIUS;
            PointF boat=project(location.getLatitude(),location.getLongitude());
            renderer.eachCluster((position,members)->{
                PointF at=toScreen(position);double nearest=Double.MAX_VALUE;
                for(SavedPoint point:members)nearest=Math.min(nearest,metersTo(point));
                taken.add(new RectF(at.x-dp(radius),at.y-dp(radius),at.x+dp(radius),at.y+dp(radius)));
                // Under the compass or the arrow the circle is hidden, and so close the number says little.
                if(Math.hypot(at.x-boat.x,at.y-boat.y)>dp(positionCompassOn?PositionCompass.RING:radius))labels.add(new ClusterLabel(at,nearest));
            });
            labels.sort((a,b)->Double.compare(a.meters,b.meters));
            labelText.setTextSize(dp(21));
            for(ClusterLabel label:labels){
                String text=com.fiskentra.app.model.BoatArrivalPolicy.pointLabel(label.meters,distancesImperial,distancesAccurate);
                RectF place=labelPlace(text,label.at.x,label.at.y+dp(radius+22));boolean free=true;
                for(RectF other:taken)if(RectF.intersects(place,other)){free=false;break;}
                if(free)distanceUnder(canvas,label.at,radius,label.meters);
            }
        }
        private RectF labelPlace(String text,float x,float baseline){
            float half=labelText.measureText(text)/2f,size=labelText.getTextSize();
            return new RectF(x-half,baseline-size*.75f,x+half,baseline+size*.1f);
        }
        /** Places of the labels and circles drawn so far, for the clusters, which come last. */
        private final List<RectF> taken=new ArrayList<>();
        private void drawSingleLabels(Canvas canvas,boolean measured){
            if(measured)for(MapHazard hazard:hazards){
                // As in the warning: to the edge of a zone; inside it there is nothing to measure.
                double meters=hazard.distanceMeters(location.getLatitude(),location.getLongitude());
                if(meters>0||!hazard.isZone())distanceUnder(canvas,project(hazard.latitude,hazard.longitude),16,meters);
            }
            if(renderer!=null)renderer.eachSinglePoint(point->{
                if(destination==null||destination.id!=point.id)pointLabels(canvas,point,GoogleMapFeatureRenderer.pointRadius(point),measured);});
            if(selected!=null&&selected.hasLocation()&&(destination==null||destination.id!=selected.id))
                pointLabels(canvas,selected,Math.max(13,selected.size*.72f)+3,measured);
            if(measured&&preview!=null&&preview.hasLocation())
                distanceUnder(canvas,project(preview.latitude,preview.longitude),Math.max(13,preview.size*.72f)+3,metersTo(preview));
            if(destination==null||!destination.hasLocation())return;
            float ring=destinationRing();pointLabels(canvas,destination,ring,false);
            if(!measured)return;
            String label=com.fiskentra.app.model.BoatArrivalPolicy.pointLabel(metersTo(destination),distancesImperial,distancesAccurate);
            PointF at=project(destination.latitude,destination.longitude);
            labelText.setTextSize(dp(20.4f));float half=labelText.measureText(label)/2f+dp(10.4f),top=at.y+dp(ring+5),bottom=top+dp(30.4f);
            taken.add(new RectF(at.x-half,top,at.x+half,bottom));
            labelText.setStyle(Paint.Style.FILL);labelText.setColor(Palette.PANEL);
            canvas.drawRoundRect(at.x-half-dp(2),top-dp(2),at.x+half+dp(2),bottom+dp(2),dp(17.2f),dp(17.2f),labelText);
            labelText.setColor(Palette.ACCENT);canvas.drawRoundRect(at.x-half,top,at.x+half,bottom,dp(15.2f),dp(15.2f),labelText);
            labelText.setColor(Palette.PANEL);canvas.drawText(label,at.x,(top+bottom-labelText.ascent()-labelText.descent())/2f,labelText);
        }
        /** Radius of the circle around the destination: outside its marker, whatever size that has. */
        private float destinationRing(){return Math.max(28,destination.size*.72f+8);}
        private boolean distancesAccurate;
        private double metersTo(SavedPoint point){
            return com.fiskentra.app.model.FieldNavigation.distance(location.getLatitude(),location.getLongitude(),point.latitude,point.longitude);
        }
        private void pointLabels(Canvas canvas,SavedPoint point,float radius,boolean measured){
            PointF at=project(point.latitude,point.longitude);String name=showLabels?point.mapLabel():"";
            taken.add(new RectF(at.x-dp(radius),at.y-dp(radius),at.x+dp(radius),at.y+dp(radius)));
            if(!name.isEmpty()){
                if(name.length()>26)name=name.substring(0,25)+"\u2026";
                labelText.setTextSize(dp(16));outlined(canvas,name,at.x,at.y-dp(radius+7),Color.WHITE);
            }
            if(measured)distanceUnder(canvas,at,radius,metersTo(point));
        }
        private void distanceUnder(Canvas canvas,PointF at,float radius,double meters){
            labelText.setTextSize(dp(21));
            outlined(canvas,com.fiskentra.app.model.BoatArrivalPolicy.pointLabel(meters,distancesImperial,distancesAccurate),at.x,at.y+dp(radius+22),Palette.DISTANCE);
        }
        private void outlined(Canvas canvas,String label,float x,float y,int color){
            taken.add(labelPlace(label,x,y));
            labelText.setStyle(Paint.Style.STROKE);labelText.setStrokeJoin(Paint.Join.ROUND);labelText.setStrokeWidth(dp(3));labelText.setColor(Palette.PANEL);
            canvas.drawText(label,x,y,labelText);
            labelText.setStyle(Paint.Style.FILL);labelText.setColor(color);canvas.drawText(label,x,y,labelText);
        }
        private final Paint labelText=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        private double accuracyLat=Double.NaN,accuracyLon=Double.NaN,accuracyMeters=Double.NaN;
        MarkerOverlay(Context context) {
            super(context); setWillNotDraw(false); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            markerImages=new MapMarkerImages(context);
        }
        void prepareMarkers(){
            preparedMarkers.clear();hits.clear();emphasizedPoints[0]=selected;emphasizedPoints[1]=preview;emphasizedPoints[2]=destination;
            for(int i=0;i<emphasizedPoints.length;i++){
                SavedPoint point=emphasizedPoints[i];emphasizedHits[i]=null;
                if(point==null)continue;preparedMarkers.put(point.id,markerImages.get(point));
                if(point.id>0&&point.hasLocation()){Hit hit=new Hit(point,new PointF(Float.NaN,Float.NaN));emphasizedHits[i]=hit;hits.add(hit);}
            }
        }
        void prepareAccuracy(){
            if(location==null||!location.hasAccuracy()||!LocationQualityPolicy.accuracy(location.getAccuracy())){accuracyVertices=null;return;}
            double lat=location.getLatitude(),lon=location.getLongitude(),meters=location.getAccuracy();
            if(accuracyVertices!=null&&lat==accuracyLat&&lon==accuracyLon&&meters==accuracyMeters)return;
            accuracyLat=lat;accuracyLon=lon;accuracyMeters=meters;accuracyVertices=new LatLng[65];
            for(int i=0;i<=64;i++){double[] point=LocationQualityPolicy.offset(lat,lon,meters,i*360d/64);accuracyVertices[i]=new LatLng(point[0],point[1]);}
        }
        private PointF project(double lat, double lon) { return toScreen(new LatLng(lat, lon)); }
        Hit hit(PointF position) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (Math.hypot(hit.screen.x - position.x, hit.screen.y - position.y) <= dp(Math.max(22, hit.point.size))) return hit;
            }
            return null;
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (map == null || destroyed) return;
            paint.setStyle(Paint.Style.FILL); paint.setPathEffect(null);
            if(coverage!=null){
                PointF a=project(coverage[0],coverage[3]),b=project(coverage[0],coverage[1]),d=project(coverage[2],coverage[1]),e=project(coverage[2],coverage[3]);
                coveragePath.rewind();coveragePath.moveTo(a.x,a.y);coveragePath.lineTo(b.x,b.y);coveragePath.lineTo(d.x,d.y);coveragePath.lineTo(e.x,e.y);coveragePath.close();paint.setColor(0x22c6f135);canvas.drawPath(coveragePath,paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setColor(coverageReady?Palette.ACCENT:Palette.AMBER);canvas.drawPath(coveragePath,paint);paint.setStyle(Paint.Style.FILL);
            }
            if (destination != null) {
                PointF target = project(destination.latitude, destination.longitude);
                paint.setColor(Palette.ACCENT); paint.setStrokeWidth(dp(6.65f));
                if (location != null && positionLive && directGuidance
                        && LocationQualityPolicy.guidance(location.getElapsedRealtimeNanos(), android.os.SystemClock.elapsedRealtimeNanos(),
                        location.hasAccuracy() ? location.getAccuracy() : Double.NaN)) {
                    PointF start = project(location.getLatitude(), location.getLongitude());
                    paint.setPathEffect(guidanceDash);
                    canvas.drawLine(start.x, start.y, target.x, target.y, paint); paint.setPathEffect(null);
                }
                paint.setColor(Palette.DESTINATION); paint.setStrokeWidth(dp(3)); paint.setStyle(Paint.Style.STROKE); canvas.drawCircle(target.x, target.y, dp(destinationRing()), paint); paint.setStyle(Paint.Style.FILL);
            }
            for(int i=0;i<emphasizedPoints.length;i++){SavedPoint p=emphasizedPoints[i];if(p!=null&&p.hasLocation()){
                PointF origin=project(p.latitude,p.longitude);float radius=dp(Math.max(13,p.size*.72f));
                boolean target=p==destination;int fill=target?Palette.DESTINATION:p.color==0?colorFor(p.type):p.color;
                if(emphasizedHits[i]!=null)emphasizedHits[i].screen.set(origin);paint.setColor(target?Color.WHITE:Palette.ACCENT);canvas.drawCircle(origin.x,origin.y,radius+dp(3),paint);paint.setColor(fill);canvas.drawCircle(origin.x,origin.y,radius,paint);
                Bitmap glyph=preparedMarkers.get(p.id);if(glyph!=null&&!glyph.isRecycled()){float half=dp(12)*p.size/18f;markerBounds.set(origin.x-half,origin.y-half,origin.x+half,origin.y+half);paint.setFilterBitmap(true);canvas.drawBitmap(glyph,null,markerBounds,paint);}
            }}
            drawPointLabels(canvas);
            if(!backtrack.isEmpty()){double[] start=backtrack.get(backtrack.size()-1);if(start.length>=2&&Double.isFinite(start[0])){PointF p=project(start[0],start[1]);paint.setColor(Palette.PANEL);canvas.drawRoundRect(p.x-dp(28),p.y-dp(27),p.x+dp(28),p.y-dp(4),dp(5),dp(5),paint);paint.setColor(Palette.ACCENT);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(13));canvas.drawText(getContext().getString(com.fiskentra.app.R.string.map_track_start),p.x,p.y-dp(11),paint);}}
            if (location != null) {
                PointF current = project(location.getLatitude(), location.getLongitude());
                boolean fresh=positionLive&&FiskentraLocationManager.isFresh(location);
                if(rangeRingOn){
                    placeRingLabels(positionCompassOn&&fresh&&camera.orientationAvailable()?orientation-map.getCameraPosition().bearing:Double.NaN);
                    drawRangeRing(canvas,current);
                }
                if(accuracyVertices!=null){
                    accuracyPath.reset();for(int i=0;i<accuracyVertices.length;i++){PointF p=toScreen(accuracyVertices[i]);if(i==0)accuracyPath.moveTo(p.x,p.y);else accuracyPath.lineTo(p.x,p.y);}accuracyPath.close();
                    paint.setColor(fresh?0x33c6f135:0x33778899);canvas.drawPath(accuracyPath,paint);paint.setStyle(Paint.Style.STROKE);paint.setColor(fresh?Palette.ACCENT:0xff8899aa);paint.setStrokeWidth(dp(1.5f));canvas.drawPath(accuracyPath,paint);paint.setStyle(Paint.Style.FILL);
                }
                positionCompass.draw(canvas,current.x,current.y,map.getCameraPosition().bearing,
                        camera.orientationAvailable()?orientation:Double.NaN,fresh,positionCompassOn);
            }
        }
    }
    public static int colorFor(String type) {
        if ("Catch".equals(type)) return 0xff219975;
        if ("Tackle change".equals(type)) return 0xffa56aff;
        if ("Fishing spot".equals(type)) return 0xff2fd6c4;
        if ("Bottom".equals(type)) return 0xffb08968;
        if ("Launch".equals(type)) return 0xff4f8cff;
        if ("Sighting".equals(type)) return 0xffff8ac2;
        if ("Camp".equals(type)) return Color.rgb(104, 196, 255);
        if ("Hazard".equals(type)) return Color.rgb(246, 114, 103);
        return Color.rgb(244, 190, 85);
    }
    static int markerInk(int color) { double luminance=.2126*linear(Color.red(color)/255d)+.7152*linear(Color.green(color)/255d)+.0722*linear(Color.blue(color)/255d);return luminance>.18?Color.BLACK:Color.WHITE; }
    private static double linear(double value) { return value<=.04045?value/12.92:Math.pow((value+.055)/1.055,2.4); }
    private static final class ClusterLabel {
        final PointF at; final double meters;
        ClusterLabel(PointF at, double meters) { this.at = at; this.meters = meters; }
    }
    private static final class Hit {
        final SavedPoint point; final PointF screen;
        final List<SavedPoint> members = new ArrayList<>();
        Hit(SavedPoint point, PointF screen) { this.point = point; this.screen = screen; members.add(point); }
    }
}
