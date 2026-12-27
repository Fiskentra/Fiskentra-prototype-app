package com.fiskentra.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.fiskentra.app.R;

import java.util.function.Consumer;

/** The tools of the map in groups; switches act at once and leave the menu open. */
final class MapToolsMenu {
    private final Activity activity;
    private final LinearLayout body;
    private AlertDialog dialog;

    MapToolsMenu(Activity activity) {
        this.activity = activity;
        body = MapUi.column(activity);
        body.setPadding(0, 0, 0, dp(8));
    }

    void group(String title) {
        TextView view = MapUi.text(activity, title, 13, true);
        view.setTextColor(Palette.ACCENT);
        view.setPadding(dp(24), dp(body.getChildCount() == 0 ? 8 : 16), dp(24), dp(2));
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        body.addView(view);
    }

    void item(int icon, String title, String detail, Runnable action) {
        LinearLayout row = row(icon, title);
        if (!detail.isEmpty()) {
            TextView value = MapUi.text(activity, detail, 14, false);
            value.setTextColor(Palette.ACCENT);
            row.addView(value);
        }
        row.setOnClickListener(v -> { dialog.dismiss(); action.run(); });
    }

    void toggle(int icon, String title, boolean on, Consumer<Boolean> action) {
        LinearLayout row = row(icon, title);
        Switch control = new Switch(activity);
        control.setChecked(on);
        control.setContentDescription(title);
        control.setOnCheckedChangeListener((view, checked) -> action.accept(checked));
        row.addView(control);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.setOnClickListener(v -> control.toggle());
    }

    void show() {
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);
        dialog = new AlertDialog.Builder(activity).setTitle(R.string.map_tools).setView(scroll)
                .setPositiveButton(R.string.map_done, null).show();
    }

    private LinearLayout row(int icon, String title) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(24), 0, dp(24), 0);
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Palette.RIPPLE), null, new android.graphics.drawable.ColorDrawable(0xffffffff)));
        ImageView image = new ImageView(activity);
        image.setImageResource(icon);
        image.setColorFilter(Palette.MUTED);
        row.addView(image, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView label = MapUi.text(activity, title, 16, false);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, -2, 1);
        labelLp.setMarginStart(dp(16));
        row.addView(label, labelLp);
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private int dp(int value) { return MapUi.dp(activity, value); }
}
