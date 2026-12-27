package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.fiskentra.app.BuildConfig;
import com.fiskentra.app.R;
import com.fiskentra.app.data.UserPreferences;
import com.fiskentra.app.model.FieldNavigation;
import com.fiskentra.app.model.SavedPoint;
import com.fiskentra.app.search.GooglePlaceSearch;
import com.fiskentra.app.search.LocalPointSearch;
import com.fiskentra.app.search.PlaceResult;
import com.fiskentra.app.search.PlaceSearchController;
import com.fiskentra.app.search.PlaceSearchProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;

/** Reusable content for the map's SEARCH overlay; the map owner controls camera and temporary markers. */
// The map owner supplies search data and camera actions; framework XML inflation is unsupported.
@SuppressLint("ViewConstructor")
public final class BoatPlaceSearchPanel extends LinearLayout implements AutoCloseable, MapSheet.FooterContent {
    public interface Actions {
        void selectPoint(SavedPoint point);
        void previewPlace(PlaceResult place);
        void clearPreview();
        void savePlace(PlaceResult place);
        void navigatePlace(PlaceResult place, String profile);
        void chooseOnMap(PlaceResult place);
        void close();
    }
    private static final int NAVY = Palette.PANEL, INK = Palette.INK, MUTED = Palette.MUTED, ACCENT = Palette.ACCENT, LINE = Palette.LINE;
    private final Actions actions;
    private final List<SavedPoint> filtered, all;
    private final double centerLat, centerLon;
    private final double[] bounds;
    private final PlaceSearchController controller;
    private final ExecutorService localWorker = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile long localGeneration;
    private List<SavedPoint> localMatches = java.util.Collections.emptyList();
    private int localPage;
    private final SharedPreferences history;
    private final EditText input;
    private final boolean externalQuery;
    private final TextWatcher queryWatcher;
    // A replacement panel can be created before the previous overlay detaches.
    // Weak ownership lets the old close() leave the new editor callback intact.
    private static final java.util.WeakHashMap<EditText, java.lang.ref.WeakReference<BoatPlaceSearchPanel>> EXTERNAL_INPUTS = new java.util.WeakHashMap<>();
    private final CheckBox scope;
    private final TextView status, attribution;
    private final LinearLayout results, footer;
    private final ScrollView resultScroll;
    private final Button myPoints, places, retry;
    private boolean online, closed;
    private PlaceResult selected;
    private List<PlaceResult> lastPlaces=java.util.Collections.emptyList();
    private long lastPlacesGeneration=-1;
    private String lastPlacesQuery="";
    private boolean lastPlacesScope;
    public BoatPlaceSearchPanel(Context context, List<SavedPoint> filtered, List<SavedPoint> all,
            double centerLat, double centerLon, double[] bounds, Actions actions) {
        this(context, filtered, all, centerLat, centerLon, bounds, actions, null);
    }
    public BoatPlaceSearchPanel(Context context, List<SavedPoint> filtered, List<SavedPoint> all,
            double centerLat, double centerLon, double[] bounds, Actions actions, EditText externalInput) {
        super(context); this.actions = actions; this.filtered = new ArrayList<>(filtered); this.all = new ArrayList<>(all);
        this.centerLat = centerLat; this.centerLon = centerLon; this.bounds = PlaceResult.validBounds(bounds) ? bounds.clone() : null;
        history = context.getSharedPreferences("map_search_history", Context.MODE_PRIVATE);
        Handler main = new Handler(Looper.getMainLooper());
        controller = new PlaceSearchController(new GooglePlaceSearch(BuildConfig.GOOGLE_MAPS_API_KEY, context.getPackageName(), signingSha1(context)), main::post);
        setOrientation(VERTICAL); setPadding(dp(14), dp(10), dp(14), dp(14)); setBackground(surface(NAVY));
        externalQuery = externalInput != null;
        input = externalQuery ? externalInput : new EditText(context);
        if (!externalQuery) {
            LinearLayout heading = row(); TextView title = text(context.getString(R.string.map_search_title), 22); title.setTypeface(Typeface.DEFAULT_BOLD);
            heading.addView(title, new LayoutParams(0, -2, 1)); addView(heading);
            input.setTextColor(INK); input.setHintTextColor(MUTED); input.setHint(R.string.map_search_hint);
            input.setSingleLine(true); input.setImeOptions(EditorInfo.IME_ACTION_SEARCH); input.setMinHeight(dp(48)); input.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)}); addView(input, new LayoutParams(-1, -2));
        }
        LinearLayout tabs = row(); myPoints = button(R.string.map_search_my_points, () -> source(false), false); places = button(R.string.map_search_places, () -> source(true), false);
        tabs.addView(myPoints, new LayoutParams(0, -2, 1)); tabs.addView(places, new LayoutParams(0, -2, 1)); addView(tabs);
        scope = new CheckBox(context); scope.setTextColor(MUTED); scope.setButtonTintList(ColorStateList.valueOf(ACCENT)); scope.setMinHeight(dp(48)); addView(scope);
        status = text("", 13); status.setTextColor(MUTED); status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); addView(status);
        retry = button(R.string.map_search_retry, this::refresh, false); addView(retry);
        resultScroll = new ScrollView(context); resultScroll.setFillViewport(false);
        results = new LinearLayout(context); results.setOrientation(VERTICAL); resultScroll.addView(results); addView(resultScroll, new LayoutParams(-1, dp(190)));
        attribution = text("", 12); attribution.setTextColor(MUTED); attribution.setLinkTextColor(ACCENT); attribution.setMovementMethod(LinkMovementMethod.getInstance()); addView(attribution);
        footer = new LinearLayout(context); footer.setVisibility(GONE); footer.setPadding(0,dp(8),0,0);
        if (externalQuery) {
            java.lang.ref.WeakReference<BoatPlaceSearchPanel> previous = EXTERNAL_INPUTS.get(input);
            BoatPlaceSearchPanel previousPanel = previous == null ? null : previous.get();
            if (previousPanel != null) previousPanel.close();
            EXTERNAL_INPUTS.put(input, new java.lang.ref.WeakReference<>(this));
        }
        queryWatcher = new TextWatcher() { public void beforeTextChanged(CharSequence s, int start, int count, int after) { } public void onTextChanged(CharSequence s, int start, int before, int count) { refresh(); } public void afterTextChanged(Editable e) { } };
        input.addTextChangedListener(queryWatcher);
        input.setOnEditorActionListener((v, action, event) -> { if (action == EditorInfo.IME_ACTION_SEARCH) { hideKeyboard(); refresh(); return true; } return false; });
        scope.setOnCheckedChangeListener((button, checked) -> refresh()); source(true);
    }
    /** Lets the Google key be limited to this app: SHA-1 of the signing certificate, or empty. */
    @android.annotation.SuppressLint("PackageManagerGetSignatures")
    @SuppressWarnings("deprecation")
    private static String signingSha1(Context context) {
        try {
            android.content.pm.PackageManager packages = context.getPackageManager();
            android.content.pm.Signature[] signatures;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                signatures = packages.getPackageInfo(context.getPackageName(), android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.getApkContentsSigners();
            } else {
                signatures = packages.getPackageInfo(context.getPackageName(), android.content.pm.PackageManager.GET_SIGNATURES).signatures;
            }
            StringBuilder hex = new StringBuilder();
            for (byte part : java.security.MessageDigest.getInstance("SHA-1").digest(signatures[0].toByteArray())) hex.append(String.format(java.util.Locale.ROOT, "%02X", part));
            return hex.toString();
        } catch (Exception unavailable) { return ""; }
    }
    private void source(boolean usePlaces) {
        online = usePlaces; selected = null; controller.cancel();
        myPoints.setBackground(surface(online ? NAVY : Palette.SELECTED)); places.setBackground(surface(online ? Palette.SELECTED : NAVY));
        input.setHint(online ? R.string.map_search_address_hint : R.string.map_search_hint);
        scope.setOnCheckedChangeListener(null); scope.setChecked(false);
        scope.setText(online ? R.string.map_search_area : R.string.map_search_all_points); scope.setEnabled(!online || bounds != null);
        scope.setOnCheckedChangeListener((button, checked) -> refresh()); refresh();
    }
    private void refresh() {
        if (closed) return; long localToken=++localGeneration; selected = null; clearFooter(); actions.clearPreview(); retry.setVisibility(GONE); results.removeAllViews(); attribution.setText("");
        lastPlaces=java.util.Collections.emptyList();lastPlacesGeneration=-1;
        String query = input.getText().toString().trim();
        if (!online) {
            controller.cancel(); status.setText(localSourceLabel());
            List<SavedPoint> values = scope.isChecked() ? all : filtered;
            localWorker.execute(() -> {
                List<SavedPoint> matches = new ArrayList<>();
                for (SavedPoint point : values) { if(localToken!=localGeneration)return;if(LocalPointSearch.matches(query,point.title,point.type,point.note))matches.add(point); }
                ui.post(() -> { if(closed||online||localToken!=localGeneration)return;localMatches=matches;localPage=0;renderLocal(query); });
            });
            return;
        }
        controller.search(new PlaceSearchProvider.Request(query, centerLat, centerLon, scope.isChecked() ? bounds : null), state->{if(!closed&&online&&localToken==localGeneration)searchState(state);});
    }
    private void renderLocal(String query) {
        results.removeAllViews(); int first=localPage*50, end=Math.min(localMatches.size(),first+50);
        if(localMatches.isEmpty()){results.addView(text(getContext().getString(R.string.map_search_points_empty),15));return;}
        String page=getResources().getQuantityString(R.plurals.map_search_page,localMatches.size(),first+1,end,localMatches.size());
        status.setText(getContext().getString(R.string.ui_two_lines,localSourceLabel(),page));
        for(int i=first;i<end;i++){SavedPoint point=localMatches.get(i);String label=point.title.isEmpty()?point.type:point.title;
            Button item=button(label+"\n"+point.type,()->{remember(query);actions.selectPoint(point);},false);item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);results.addView(item,new LayoutParams(-1,-2));}
        if(localPage>0)results.addView(button(R.string.map_search_previous,()->{localPage--;renderLocal(query);},false),new LayoutParams(-1,-2));
        if(end<localMatches.size())results.addView(button(R.string.map_search_next,()->{localPage++;renderLocal(query);},false),new LayoutParams(-1,-2));
    }
    private void searchState(PlaceSearchController.State state) {
        if (closed || !online) return; results.removeAllViews(); retry.setVisibility(GONE);
        if (state.status == PlaceSearchController.Status.IDLE) { status.setText(R.string.map_search_minimum); showHistory(); return; }
        if (state.status == PlaceSearchController.Status.WAITING || state.status == PlaceSearchController.Status.LOADING) { status.setText(R.string.map_search_loading); return; }
        if (state.status == PlaceSearchController.Status.ERROR) {
            PlaceSearchProvider.Error error = state.failure.category; int label;
            switch (error) {
                case OFFLINE: label = R.string.map_search_offline; break;
                case TIMEOUT: label = R.string.map_search_timeout; break;
                case CONFIGURATION: label = R.string.map_search_configuration; break;
                case MALFORMED: label = R.string.map_search_malformed; break;
                case RATE_LIMIT:
                    long seconds=Math.max(1, (state.failure.retryAfterMillis + 999) / 1000);
                    status.setText(getResources().getQuantityString(R.plurals.map_search_rate_limit,(int)Math.min(Integer.MAX_VALUE,seconds),seconds));
                    retry.setVisibility(VISIBLE); return;
                default: label = R.string.map_search_service;
            }
            status.setText(label); retry.setVisibility(error == PlaceSearchProvider.Error.CONFIGURATION ? GONE : VISIBLE); return;
        }
        lastPlaces=new ArrayList<>(state.results);lastPlacesGeneration=localGeneration;lastPlacesQuery=input.getText().toString().trim();lastPlacesScope=scope.isChecked();
        renderPlaces(lastPlaces);
    }
    private String localSourceLabel(){return scope.isChecked()?getContext().getString(R.string.map_search_local):getContext().getString(R.string.ui_label_value,getContext().getString(R.string.map_search_local),getContext().getString(R.string.map_search_filtered));}
    private void renderPlaces(List<PlaceResult> values){
        resultScroll.scrollTo(0,0);
        results.removeAllViews();retry.setVisibility(GONE);attribution.setText("");
        status.setText(values.isEmpty() ? R.string.map_search_empty : R.string.map_search_online);
        for (PlaceResult place : values) {
            String distance = FieldNavigation.validCoordinate(centerLat, centerLon) ? " · " + getContext().getString(R.string.map_search_from_center, distance(FieldNavigation.distance(centerLat, centerLon, place.latitude, place.longitude))) : "";
            String label = place.name + "\n" + (place.context.isEmpty() ? place.type : place.context) + distance;
            Button item = button(label, () -> select(place), false); item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL); results.addView(item, new LayoutParams(-1, -2));
        }
        if (!values.isEmpty()) attribution.setText(Html.fromHtml(values.get(0).attribution, Html.FROM_HTML_MODE_LEGACY));
    }
    private void backToPlaces(long request){
        if(closed||!online||request!=localGeneration||request!=lastPlacesGeneration||!lastPlacesQuery.equals(input.getText().toString().trim())||lastPlacesScope!=scope.isChecked())return;
        selected=null;clearFooter();actions.clearPreview();renderPlaces(lastPlaces);
    }
    private void select(PlaceResult place) {
        resultScroll.scrollTo(0,0);
        hideKeyboard(); selected = place; clearFooter(); remember(input.getText().toString().trim()); actions.previewPlace(place); results.removeAllViews();
        long request=localGeneration;results.addView(button(R.string.map_search_back_results,()->backToPlaces(request),false),new LayoutParams(-1,-2));
        TextView label = text(place.name, 20); label.setTypeface(Typeface.DEFAULT_BOLD); results.addView(label); results.addView(text(place.context, 14));
        results.addView(button(R.string.map_search_show, () -> actions.previewPlace(place), true), new LayoutParams(-1, -2));
        results.addView(button(R.string.map_search_save, () -> actions.savePlace(place), false), new LayoutParams(-1, -2));
        if (place.areaDestination()) {
            results.addView(text(getContext().getString(R.string.map_search_area_destination), 13));
            footer.addView(button(R.string.map_search_choose_destination, () -> actions.chooseOnMap(place), true));
        } else {
            footer.addView(button(R.string.map_search_boat, () -> actions.navigatePlace(place,"direct"), true));
        }
        footer.setVisibility(VISIBLE); prepareWidth(getWidth()); footer.requestLayout();
        attribution.setText(Html.fromHtml(place.attribution, Html.FROM_HTML_MODE_LEGACY));
    }
    private void hideKeyboard() {
        InputMethodManager keyboard=(InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        input.clearFocus();
    }
    private void clearFooter() { footer.removeAllViews(); footer.setVisibility(GONE); }
    @Override public View footer() { return footer; }
    @Override public void prepareWidth(int widthPx) {
        boolean stack=getResources().getConfiguration().fontScale>1.3f || widthPx<dp(280);
        int orientation=stack?VERTICAL:HORIZONTAL;
        if(footer.getOrientation()!=orientation)footer.setOrientation(orientation);
        for(int i=0;i<footer.getChildCount();i++) {
            View child=footer.getChildAt(i); LayoutParams old=(LayoutParams)child.getLayoutParams();
            int width=stack?-1:0, gap=i==0?0:dp(6); float weight=stack?0:1;
            if(old.width==width&&old.weight==weight&&old.topMargin==(stack?gap:0)&&old.leftMargin==(stack?0:gap))continue;
            LayoutParams lp=new LayoutParams(width,-2,weight); lp.topMargin=stack?gap:0; lp.leftMargin=stack?0:gap; child.setLayoutParams(lp);
        }
    }
    private void remember(String query) {
        if (query.isEmpty()) return;
        try { JSONArray old = new JSONArray(history.getString("queries", "[]")), next = new JSONArray().put(query);
            for (int i = 0; i < old.length() && next.length() < 8; i++) if (!query.equals(old.optString(i))) next.put(old.optString(i));
            history.edit().putString("queries", next.toString()).apply();
        } catch (Exception ignored) { }
    }
    private void showHistory() {
        try { JSONArray values = new JSONArray(history.getString("queries", "[]"));
            if (values.length() == 0) return; results.addView(text(getContext().getString(R.string.map_search_recent), 14));
            for (int i = 0; i < values.length(); i++) { String value = values.optString(i); results.addView(button(value, () -> input.setText(value), false), new LayoutParams(-1, -2)); }
            results.addView(button(R.string.map_search_clear_history, () -> { history.edit().remove("queries").apply(); results.removeAllViews(); }, false));
        } catch (Exception ignored) { }
    }
    private String distance(double meters) {
        if (new UserPreferences(getContext()).usesImperialUnits()) return meters < 1609.344 ? getContext().getString(R.string.map_search_feet, Math.round(meters * 3.28084)) : getContext().getString(R.string.map_search_miles, meters / 1609.344);
        return meters < 1000 ? getContext().getString(R.string.map_search_meters, Math.round(meters)) : getContext().getString(R.string.map_search_kilometers, meters / 1000);
    }
    public PlaceResult selectedPlace() { return selected; }
    @Override public void close() {
        if (closed) return;
        closed = true;
        input.removeTextChangedListener(queryWatcher);
        if (externalQuery) {
            java.lang.ref.WeakReference<BoatPlaceSearchPanel> owner = EXTERNAL_INPUTS.get(input);
            if (owner != null && owner.get() == this) {
                EXTERNAL_INPUTS.remove(input);
                input.setOnEditorActionListener(null);
            }
        } else input.setOnEditorActionListener(null);
        localGeneration++;lastPlaces=java.util.Collections.emptyList();lastPlacesGeneration=-1;localWorker.shutdownNow();ui.removeCallbacksAndMessages(null);controller.close();
    }
    @Override protected void onDetachedFromWindow() { close(); super.onDetachedFromWindow(); }
    private LinearLayout row() { LinearLayout view = new LinearLayout(getContext()); view.setGravity(Gravity.CENTER_VERTICAL); return view; }
    private TextView text(String value, int size) { TextView view = new TextView(getContext()); view.setText(value); view.setTextSize(size); view.setTextColor(INK); view.setPadding(0, dp(4), 0, dp(4)); return view; }
    private Button button(int label, Runnable action, boolean primary) { return button(getContext().getString(label), action, primary); }
    private Button button(String label, Runnable action, boolean primary) {
        Button view = new Button(getContext()); view.setAllCaps(false); view.setText(label); view.setTextColor(INK); view.setTextSize(15); view.setMinHeight(dp(48)); view.setMinimumHeight(dp(48));
        view.setPadding(dp(10), dp(10), dp(10), dp(10)); view.setBackground(surface(primary ? ACCENT : NAVY)); if (primary) view.setTextColor(Palette.ON_ACCENT); view.setOnClickListener(v -> action.run()); return view;
    }
    private GradientDrawable surface(int color) { GradientDrawable shape = new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(14)); shape.setStroke(dp(1), LINE); return shape; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
