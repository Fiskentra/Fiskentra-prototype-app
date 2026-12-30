package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fiskentra.app.R;
import com.fiskentra.app.model.PointIcons;
import com.fiskentra.app.model.PointMetadata;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The point type of a new point as a row of circles, then five marker icons with an arrow that opens all of them. There the user can change the five. */
@SuppressLint("ViewConstructor")
final class PointLookPicker extends LinearLayout {
    interface Listener {
        void changed(boolean typeChanged);
    }

    static final int OFFERED = 5;
    private static final int COLUMNS = OFFERED + 1;
    private final Listener listener;
    private final HorizontalScrollView typeScroll;
    private final List<String> favorites;
    private final Consumer<List<String>> favoritesChanged;
    /** The favorites, with the chosen icon in the last place when it is not one of them. */
    private List<String> offered;
    private final LinearLayout typeRow, iconRow;
    private String type, symbol = "";

    PointLookPicker(Context context, String type, boolean offerType, List<String> favorites, Consumer<List<String>> favoritesChanged, Listener listener) {
        super(context);
        this.type = type;
        this.favorites = favorites;
        this.favoritesChanged = favoritesChanged;
        offered = new ArrayList<>(favorites);
        this.listener = listener;
        setOrientation(VERTICAL);
        typeScroll = scroll(typeRow = new LinearLayout(context));
        if (offerType) {
            addView(heading(R.string.map_point_type));
            addView(typeScroll);
        }
        addView(heading(R.string.map_point_icon));
        addView(iconRow = new LinearLayout(context), new LayoutParams(-1, -2));
        for (String name : PointMetadata.TYPES) typeRow.addView(typeCell(name));
        show(type, "");
    }

    String type() { return type; }

    /** "" is the icon of the type. A character stored by an earlier version stays until another icon is picked. */
    String symbol() { return symbol; }

    void show(String type, String symbol) {
        this.type = type;
        this.symbol = symbol;
        refreshTypes();
        refreshIcons();
    }

    private void pickType(String name) {
        // The type that is already chosen brings its own icon back.
        boolean other = !name.equals(type);
        show(name, "");
        listener.changed(other);
    }

    private void pickIcon(String name) {
        symbol = name.equals(PointIcons.forType(type)) ? "" : PointIcons.symbol(name);
        refreshIcons();
        listener.changed(false);
    }

    private void refreshTypes() {
        for (int i = 0; i < typeRow.getChildCount(); i++) {
            LinearLayout cell = (LinearLayout) typeRow.getChildAt(i);
            String name = (String) cell.getTag();
            boolean chosen = name.equals(type);
            cell.setSelected(chosen);
            GradientDrawable ring = oval(Color.TRANSPARENT, chosen ? Palette.ACCENT : Color.TRANSPARENT, 2);
            GradientDrawable fill = oval(MapTilerMapView.colorFor(name), chosen ? Color.TRANSPARENT : Color.WHITE, 1.5f);
            cell.getChildAt(0).setBackground(new LayerDrawable(new Drawable[]{ring, new InsetDrawable(fill, dp(3))}));
            // The inset background brings a padding of its own.
            cell.getChildAt(0).setPadding(dp(9), dp(9), dp(9), dp(9));
            ((TextView) cell.getChildAt(1)).setTextColor(chosen ? Palette.ACCENT : Palette.INK);
        }
        reveal(typeScroll, typeRow);
    }

    private void refreshIcons() {
        String icon = PointIcons.shown(type, symbol);
        // The chosen icon is always in sight.
        if (!icon.isEmpty() && !offered.contains(icon)) offered.set(OFFERED - 1, icon);
        iconRow.removeAllViews();
        for (String name : offered) iconRow.addView(iconCell(name, () -> pickIcon(name)), new LayoutParams(0, -2, 1));
        View all = cell(R.drawable.ic_chevron_down, getContext().getString(R.string.map_point_icon_all), false);
        all.setOnClickListener(v -> openAll());
        iconRow.addView(all, new LayoutParams(0, -2, 1));
    }

    private void openAll() { new AllIcons().open(); }

    /**
     * All icons under the names of their types. A tap chooses the icon of this point; the type of the point stays.
     * After CHANGE a tap on one of the five favorites and then on an icon below puts that icon in its place.
     */
    private final class AllIcons {
        private final Context context = getContext();
        private final TextView title = new TextView(context), edit = new TextView(context), hint = new TextView(context);
        private final LinearLayout mine = new LinearLayout(context), mineRow = new LinearLayout(context), list = new LinearLayout(context);
        private AlertDialog dialog;
        private boolean editing;
        private int place = -1;

        void open() {
            LinearLayout top = new LinearLayout(context);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setPadding(dp(24), dp(10), dp(10), 0);
            title.setText(R.string.map_point_icon);
            title.setTextSize(20);
            title.setTextColor(Palette.INK);
            top.addView(title, new LayoutParams(0, -2, 1));
            edit.setText(R.string.map_point_icons_edit);
            edit.setGravity(Gravity.CENTER);
            edit.setMinHeight(dp(48));
            edit.setMinWidth(dp(64));
            edit.setOnClickListener(v -> startEditing());
            top.addView(edit);

            mine.setOrientation(VERTICAL);
            mine.setVisibility(GONE);
            mine.setPadding(dp(8), dp(6), dp(8), dp(6));
            GradientDrawable box = new GradientDrawable();
            box.setColor(0xff2a2d24);
            box.setCornerRadius(dp(10));
            mine.setBackground(box);
            mine.addView(heading(R.string.map_point_icons_mine));
            LayoutParams rowLp = new LayoutParams(-1, -2);
            rowLp.topMargin = dp(4);
            mine.addView(mineRow, rowLp);
            hint.setTextColor(Palette.ACCENT);
            mine.addView(hint);

            list.setOrientation(VERTICAL);
            list.setPadding(dp(16), dp(4), dp(16), dp(8));
            ScrollView scroll = new ScrollView(context);
            scroll.addView(list);
            LinearLayout content = new LinearLayout(context);
            content.setOrientation(VERTICAL);
            LayoutParams mineLp = new LayoutParams(-1, -2);
            mineLp.setMargins(dp(12), dp(4), dp(12), dp(2));
            content.addView(mine, mineLp);
            content.addView(scroll, new LayoutParams(-1, 0, 1));
            fill();
            dialog = new AlertDialog.Builder(context).setCustomTitle(top).setView(content).setNegativeButton(R.string.map_cancel, null).create();
            dialog.show();
            // CHANGE looks exactly like the button at the bottom.
            Button button = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            edit.setTextSize(TypedValue.COMPLEX_UNIT_PX, button.getTextSize());
            edit.setTypeface(button.getTypeface());
            edit.setLetterSpacing(button.getLetterSpacing());
            edit.setTextColor(button.getTextColors());
            edit.setAllCaps(true);
        }

        private void startEditing() {
            editing = true;
            title.setText(R.string.map_point_icons_change);
            edit.setVisibility(INVISIBLE);
            mine.setVisibility(VISIBLE);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(R.string.map_point_icons_done);
            fill();
        }

        private void fill() {
            mineRow.removeAllViews();
            for (int i = 0; i < favorites.size(); i++) {
                int at = i;
                View cell = cell(drawable(favorites.get(i)), PointIcons.label(favorites.get(i)), i == place);
                cell.setOnClickListener(v -> { place = place == at ? -1 : at; fill(); });
                mineRow.addView(cell, new LayoutParams(0, -2, 1));
            }
            hint.setText(place < 0 ? R.string.map_point_icons_tap_mine : R.string.map_point_icons_tap_new);
            list.removeAllViews();
            // Until a place is chosen the icons below wait.
            list.setAlpha(editing && place < 0 ? .4f : 1);
            for (String group : PointMetadata.TYPES) {
                TextView name = new TextView(context);
                name.setText(typeName(group));
                name.setPadding(dp(3), dp(8), 0, dp(4));
                list.addView(name);
                List<String> icons = PointIcons.icons(group);
                for (int from = 0; from < icons.size(); from += COLUMNS) {
                    LinearLayout row = new LinearLayout(context);
                    for (int i = from; i < from + COLUMNS; i++) {
                        View cell = i < icons.size() ? icon(icons.get(i)) : new View(context);
                        row.addView(cell, new LayoutParams(0, i < icons.size() ? -2 : 0, 1));
                    }
                    list.addView(row);
                }
            }
        }

        private View icon(String name) {
            if (!editing) return iconCell(name, () -> { pickIcon(name); dialog.dismiss(); });
            View cell = cell(drawable(name), PointIcons.label(name), false);
            cell.setOnClickListener(v -> {
                if (place < 0) return;
                PointIcons.place(favorites, place, name);
                place = -1;
                favoritesChanged.accept(favorites);
                offered = new ArrayList<>(favorites);
                refreshIcons();
                fill();
            });
            return cell;
        }
    }

    private void reveal(HorizontalScrollView scroll, LinearLayout row) {
        scroll.post(() -> {
            for (int i = 0; i < row.getChildCount(); i++) {
                View cell = row.getChildAt(i);
                if (!cell.isSelected()) continue;
                if (cell.getLeft() < scroll.getScrollX() || cell.getRight() > scroll.getScrollX() + scroll.getWidth())
                    scroll.scrollTo(cell.getLeft() - (scroll.getWidth() - cell.getWidth()) / 2, 0);
                return;
            }
            scroll.scrollTo(0, 0);
        });
    }

    private View typeCell(String name) {
        LinearLayout cell = new LinearLayout(getContext());
        cell.setOrientation(VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setTag(name);
        cell.setMinimumWidth(dp(50));
        cell.setPadding(dp(2), dp(4), dp(2), dp(4));
        ImageView circle = new ImageView(getContext());
        circle.setImageResource(drawable(PointIcons.forType(name)));
        circle.setImageTintList(ColorStateList.valueOf(MapTilerMapView.markerInk(MapTilerMapView.colorFor(name))));
        cell.addView(circle, new LayoutParams(dp(38), dp(38)));
        TextView label = new TextView(getContext());
        label.setText(typeName(name));
        label.setTextSize(11);
        label.setSingleLine(true);
        cell.addView(label, new LayoutParams(-2, -2));
        cell.setContentDescription(name);
        cell.setOnClickListener(v -> pickType(name));
        return cell;
    }

    private View iconCell(String name, Runnable picked) {
        View cell = cell(drawable(name), PointIcons.label(name), name.equals(PointIcons.shown(type, symbol)));
        cell.setOnClickListener(v -> picked.run());
        return cell;
    }

    private View cell(int icon, String caption, boolean chosen) {
        LinearLayout cell = new LinearLayout(getContext());
        cell.setOrientation(VERTICAL);
        cell.setPadding(0, 0, 0, dp(4));
        cell.setSelected(chosen);
        ImageView image = new ImageView(getContext());
        image.setImageResource(icon);
        image.setImageTintList(ColorStateList.valueOf(Palette.INK));
        GradientDrawable box = new GradientDrawable();
        box.setColor(Palette.PANEL);
        box.setCornerRadius(dp(8));
        if (chosen) box.setStroke(dp(2), Palette.ACCENT);
        image.setBackground(box);
        image.setPadding(0, dp(7), 0, dp(7));
        LayoutParams imageLp = new LayoutParams(-1, dp(44));
        imageLp.setMargins(dp(3), 0, dp(3), 0);
        cell.addView(image, imageLp);
        TextView label = new TextView(getContext());
        label.setText(caption);
        label.setTextSize(11);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setTextColor(chosen ? Palette.ACCENT : Palette.INK);
        cell.addView(label, new LayoutParams(-1, -2));
        cell.setContentDescription(caption);
        return cell;
    }

    static String typeName(String type) { return "Tackle change".equals(type) ? "Tackle" : type; }

    private TextView heading(int text) {
        TextView heading = new TextView(getContext());
        heading.setText(text);
        return heading;
    }

    private HorizontalScrollView scroll(LinearLayout row) {
        HorizontalScrollView scroll = new HorizontalScrollView(getContext());
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row);
        return scroll;
    }

    private GradientDrawable oval(int color, int edge, float width) {
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(color);
        oval.setStroke(dp(width), edge);
        return oval;
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    static int drawable(String icon) {
        switch (icon) {
            case "fish": return R.drawable.ic_fish;
            case "big_fish": return R.drawable.ic_point_big_fish;
            case "two_fish": return R.drawable.ic_point_two_fish;
            case "baitfish": return R.drawable.ic_point_baitfish;
            case "hook": return R.drawable.ic_fish_hook;
            case "float": return R.drawable.ic_point_float;
            case "rocks": return R.drawable.ic_point_rocks;
            case "weeds": return R.drawable.ic_point_weeds;
            case "snag": return R.drawable.ic_point_snag;
            case "drop-off": return R.drawable.ic_point_drop_off;
            case "hole": return R.drawable.ic_point_hole;
            case "hump": return R.drawable.ic_point_hump;
            case "anchor": return R.drawable.ic_point_anchor;
            case "boat_ramp": return R.drawable.ic_point_boat_ramp;
            case "pier": return R.drawable.ic_point_pier;
            case "buoy": return R.drawable.ic_point_buoy;
            case "bridge": return R.drawable.ic_point_bridge;
            case "camp": return R.drawable.ic_tent;
            case "parking": return R.drawable.ic_point_parking;
            case "fuel": return R.drawable.ic_point_fuel;
            case "danger": return R.drawable.ic_alert_triangle;
            case "shallow": return R.drawable.ic_point_shallow;
            case "wreck": return R.drawable.ic_point_wreck;
            case "nets": return R.drawable.ic_point_nets;
            case "keep_out": return R.drawable.ic_point_keep_out;
            case "flag": return R.drawable.ic_point_flag;
            case "star": return R.drawable.ic_point_star;
            case "circle": return R.drawable.ic_point_circle;
            case "diamond": return R.drawable.ic_point_diamond;
            case "favorite": return R.drawable.ic_point_favorite;
            case "school": return R.drawable.ic_point_school;
            case "flag_buoy": return R.drawable.ic_point_flag_buoy;
            case "dam": return R.drawable.ic_point_dam;
            case "panfish": return R.drawable.ic_point_panfish;
            case "pike": return R.drawable.ic_point_pike;
            case "boat": return R.drawable.ic_point_boat;
            case "car": return R.drawable.ic_point_car;
            case "tools": return R.drawable.ic_point_tools;
            case "store": return R.drawable.ic_point_store;
            case "table": return R.drawable.ic_point_table;
            case "house": return R.drawable.ic_point_house;
            case "food": return R.drawable.ic_point_food;
            case "toilet": return R.drawable.ic_point_toilet;
            case "warning": return R.drawable.ic_point_warning;
            case "skull": return R.drawable.ic_point_skull;
            case "stop": return R.drawable.ic_point_stop;
            case "divers": return R.drawable.ic_point_divers;
            case "swimmers": return R.drawable.ic_point_swimmers;
            case "photo": return R.drawable.ic_point_photo;
            case "birds": return R.drawable.ic_point_birds;
            case "tree": return R.drawable.ic_point_tree;
            case "mountains": return R.drawable.ic_point_mountains;
            case "tracks": return R.drawable.ic_point_tracks;
            case "cross": return R.drawable.ic_point_cross;
            case "dot": return R.drawable.ic_point_dot;
            case "sighting": return R.drawable.ic_eye;
            default: return R.drawable.ic_map_pin;
        }
    }
}
