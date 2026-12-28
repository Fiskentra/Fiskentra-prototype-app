package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ToggleButton;

import com.fiskentra.app.R;

import java.util.function.Consumer;

/** What the map shows, as tiles that act at once, and the tools of the map below them. */
@SuppressLint("ViewConstructor")
final class MapMenuPanel extends LinearLayout {
    private final int columns;
    private LinearLayout tileRow;
    private int tiles;

    MapMenuPanel(Context context) {
        super(context);
        setOrientation(VERTICAL);
        // Large system text needs wider tiles.
        columns = getResources().getConfiguration().fontScale > 1.25f ? 3 : 4;
    }

    void group(String title) {
        tileRow = null;
        tiles = 0;
        TextView view = MapUi.text(getContext(), title, 14, true);
        view.setTextColor(Palette.ACCENT);
        if (getChildCount() > 0) view.setPadding(0, dp(12), 0, dp(4));
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        addView(view);
    }

    void tile(int icon, String label, String description, boolean on, Consumer<Boolean> action) {
        if (tiles % columns == 0) {
            tileRow = new LinearLayout(getContext());
            for (int i = 0; i < columns; i++) {
                LayoutParams params = new LayoutParams(0, -1, 1);
                if (i > 0) params.setMarginStart(dp(8));
                // Empty places keep the tiles of the last row as wide as the others.
                tileRow.addView(new View(getContext()), params);
            }
            LayoutParams rowParams = new LayoutParams(-1, -2);
            rowParams.topMargin = dp(tiles == 0 ? 4 : 8);
            addView(tileRow, rowParams);
        }
        int place = tiles++ % columns;
        LayoutParams params = (LayoutParams) tileRow.getChildAt(place).getLayoutParams();
        tileRow.removeViewAt(place);
        tileRow.addView(new Tile(icon, label, description, on, action), place, params);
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

    /** Lime while its layer is on the map. */
    private final class Tile extends LinearLayout {
        private final GradientDrawable shape = new GradientDrawable();
        private final ImageView image;
        private final TextView name;
        private boolean on;

        Tile(int icon, String label, String description, boolean initial, Consumer<Boolean> action) {
            super(MapMenuPanel.this.getContext());
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setMinimumHeight(dp(76));
            setPadding(dp(2), dp(10), dp(2), dp(6));
            shape.setCornerRadius(dp(14));
            setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.RIPPLE), shape, null));
            image = icon(icon, Palette.MUTED);
            addView(image, new LayoutParams(dp(24), dp(24)));
            name = MapUi.text(getContext(), label, 13, false);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            addView(name);
            setContentDescription(description);
            on = initial;
            paint();
            setOnClickListener(v -> {
                on = !on;
                paint();
                action.accept(on);
                sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
            });
        }

        private void paint() {
            int color = on ? Palette.ACCENT : Palette.MUTED;
            shape.setColor(on ? Palette.SELECTED : Palette.SURFACE);
            shape.setStroke(dp(1), on ? Palette.ACCENT : Palette.LINE);
            image.setColorFilter(color);
            name.setTextColor(color);
        }

        @SuppressWarnings("deprecation") // setChecked(boolean) is the only form below Android 16.
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName(ToggleButton.class.getName());
            info.setCheckable(true);
            info.setChecked(on);
        }
    }
}
