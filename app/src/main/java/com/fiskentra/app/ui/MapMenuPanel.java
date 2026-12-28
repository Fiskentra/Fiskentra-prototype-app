package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fiskentra.app.R;

/** The tools of the map in a list. */
@SuppressLint("ViewConstructor")
final class MapMenuPanel extends LinearLayout {
    MapMenuPanel(Context context) {
        super(context);
        setOrientation(VERTICAL);
        TextView view = MapUi.text(context, context.getString(R.string.map_menu_title), 20, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        addView(view);
    }

    void item(int icon, String title, String detail, Runnable action) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.RIPPLE), null, new ColorDrawable(0xffffffff)));
        row.addView(icon(icon, Palette.MUTED), new LayoutParams(dp(24), dp(24)));
        LayoutParams labelParams = new LayoutParams(0, -2, 1);
        labelParams.setMarginStart(dp(16));
        row.addView(MapUi.text(getContext(), title, 16, false), labelParams);
        if (!detail.isEmpty()) {
            TextView value = MapUi.text(getContext(), detail, 14, false);
            value.setTextColor(Palette.ACCENT);
            row.addView(value);
        }
        LayoutParams arrowParams = new LayoutParams(dp(20), dp(20));
        arrowParams.setMarginStart(dp(8));
        row.addView(icon(R.drawable.ic_chevron_right, Palette.MUTED), arrowParams);
        row.setOnClickListener(v -> action.run());
        row.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        addView(row, new LayoutParams(-1, -2));
    }

    private ImageView icon(int resource, int color) {
        ImageView image = new ImageView(getContext());
        image.setImageResource(resource);
        image.setColorFilter(color);
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private int dp(int value) { return MapUi.dp(getContext(), value); }
}
