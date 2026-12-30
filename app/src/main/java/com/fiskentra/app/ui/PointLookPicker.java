package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fiskentra.app.R;
import com.fiskentra.app.model.PointIcons;
import com.fiskentra.app.model.PointMetadata;

/** Point type as a row of circles and the marker icon as five groups; both rows are swiped sideways. */
@SuppressLint("ViewConstructor")
final class PointLookPicker extends LinearLayout {
    interface Listener {
        void changed(boolean typeChanged);
        void locked();
    }

    private final Listener listener;
    private final boolean typeLocked;
    private final HorizontalScrollView typeScroll, iconScroll;
    private final LinearLayout typeRow, tabRow, iconRow;
    private String type, symbol = "";
    private int group;

    PointLookPicker(Context context, String type, boolean typeLocked, Listener listener) {
        super(context);
        this.type = type;
        this.typeLocked = typeLocked;
        this.listener = listener;
        setOrientation(VERTICAL);
        addView(heading(R.string.map_point_type));
        addView(typeScroll = scroll(typeRow = new LinearLayout(context)));
        addView(heading(R.string.map_point_icon));
        addView(scroll(tabRow = new LinearLayout(context)));
        addView(iconScroll = scroll(iconRow = new LinearLayout(context)));
        for (String name : PointMetadata.TYPES) typeRow.addView(typeCell(name));
        String[] groups = PointIcons.groups();
        for (int i = 0; i < groups.length; i++) tabRow.addView(tab(groups[i], i));
        show(type, "");
    }

    String type() { return type; }

    /** "" is the icon of the type. A character stored by an earlier version stays until another icon is picked. */
    String symbol() { return symbol; }

    void show(String type, String symbol) {
        this.type = type;
        this.symbol = symbol;
        int shown = PointIcons.groupOf(icon());
        group = Math.max(0, shown >= 0 ? shown : PointIcons.groupOf(PointIcons.forType(type)));
        refreshTypes();
        refreshIcons();
    }

    /** The icon the marker shows now, or "" for a character from an earlier version. */
    private String icon() {
        return symbol.isEmpty() ? PointIcons.forType(type) : PointIcons.fromSymbol(symbol);
    }

    private void pickType(String name) {
        if (typeLocked && !name.equals(type)) { listener.locked(); return; }
        // The type that is already chosen brings its own icon back.
        boolean other = !name.equals(type);
        show(name, "");
        listener.changed(other);
    }

    private void pickIcon(String name) {
        symbol = name.equals(PointIcons.forType(type)) ? "" : PointIcons.symbol(name);
        for (int i = 0; i < iconRow.getChildCount(); i++) markIcon(iconRow.getChildAt(i));
        listener.changed(false);
    }

    private void refreshTypes() {
        for (int i = 0; i < typeRow.getChildCount(); i++) {
            LinearLayout cell = (LinearLayout) typeRow.getChildAt(i);
            String name = (String) cell.getTag();
            boolean chosen = name.equals(type);
            cell.setSelected(chosen);
            cell.setAlpha(chosen || !typeLocked ? 1 : .4f);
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
        for (int i = 0; i < tabRow.getChildCount(); i++) {
            TextView tab = (TextView) tabRow.getChildAt(i);
            boolean chosen = i == group;
            tab.setSelected(chosen);
            tab.setTextColor(chosen ? Color.BLACK : Palette.INK);
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(chosen ? Palette.ACCENT : Palette.PANEL);
            pill.setCornerRadius(dp(16));
            tab.setBackground(new InsetDrawable(pill, 0, dp(6), 0, dp(6)));
            tab.setPadding(dp(10), 0, dp(10), 0);
        }
        iconRow.removeAllViews();
        String[] names = PointIcons.icons(group);
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            ImageView cell = new ImageView(getContext());
            cell.setTag(name);
            cell.setImageResource(drawable(name));
            cell.setImageTintList(ColorStateList.valueOf(Palette.INK));
            cell.setPadding(dp(10), dp(7), dp(10), dp(7));
            cell.setContentDescription(PointIcons.label(name));
            cell.setOnClickListener(v -> pickIcon(name));
            markIcon(cell);
            LayoutParams lp = new LayoutParams(dp(48), dp(44));
            if (i > 0) lp.setMarginStart(dp(6));
            iconRow.addView(cell, lp);
        }
        reveal(iconScroll, iconRow);
    }

    private void markIcon(View cell) {
        boolean chosen = cell.getTag().equals(icon());
        cell.setSelected(chosen);
        GradientDrawable box = new GradientDrawable();
        box.setColor(Palette.PANEL);
        box.setCornerRadius(dp(8));
        if (chosen) box.setStroke(dp(2), Palette.ACCENT);
        cell.setBackground(box);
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
        label.setText("Tackle change".equals(name) ? "Tackle" : name);
        label.setTextSize(11);
        label.setSingleLine(true);
        cell.addView(label, new LayoutParams(-2, -2));
        cell.setContentDescription(name);
        cell.setOnClickListener(v -> pickType(name));
        return cell;
    }

    private View tab(String name, int index) {
        TextView tab = new TextView(getContext());
        tab.setText(name);
        tab.setTextSize(13);
        tab.setGravity(Gravity.CENTER);
        tab.setOnClickListener(v -> { group = index; refreshIcons(); });
        LayoutParams lp = new LayoutParams(-2, dp(40));
        lp.setMarginEnd(dp(5));
        tab.setLayoutParams(lp);
        return tab;
    }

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
            case "cross": return R.drawable.ic_point_cross;
            case "dot": return R.drawable.ic_point_dot;
            case PointIcons.SIGHTING: return R.drawable.ic_eye;
            default: return R.drawable.ic_map_pin;
        }
    }
}
