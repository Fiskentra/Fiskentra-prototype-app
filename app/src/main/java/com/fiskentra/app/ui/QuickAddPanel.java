package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fiskentra.app.R;
import com.fiskentra.app.model.SavedPoint;

/** Large buttons that save a point at the live position with one tap. */
@SuppressLint("ViewConstructor")
final class QuickAddPanel extends LinearLayout {
    interface Actions { void save(String type); void other(); }

    // The panel opens over the "+" button: the second tap of a double tap must not save a point.
    private static final long OPENING_MS = 500;

    private final long openedAt = android.os.SystemClock.uptimeMillis();
    private final Actions actions;
    private final TextView position;

    QuickAddPanel(Context context, Actions actions) {
        super(context);
        this.actions = actions;
        setOrientation(VERTICAL);
        TextView title = MapUi.text(context, context.getString(R.string.map_quick_title), 20, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        addView(title);
        position = MapUi.text(context, "", 14, false);
        position.setTextColor(Palette.MUTED);
        addView(position);
    }

    /** Two buttons side by side; each shows the marker the point will have on the map. */
    void row(SavedPoint left, String leftLabel, SavedPoint right, String rightLabel, MapMarkerImages images) {
        LinearLayout row = new LinearLayout(getContext());
        LayoutParams first = new LayoutParams(0, -1, 1);
        first.setMarginEnd(dp(10));
        row.addView(tile(left, leftLabel, images), first);
        row.addView(tile(right, rightLabel, images), new LayoutParams(0, -1, 1));
        LayoutParams rowParams = new LayoutParams(-1, -2);
        rowParams.topMargin = dp(10);
        addView(row, rowParams);
    }

    void finish() {
        Button other = MapUi.button(getContext(), R.string.map_quick_other, actions::other, false);
        LayoutParams params = new LayoutParams(-1, -2);
        params.topMargin = dp(10);
        addView(other, params);
    }

    void bind(boolean ready, float accuracyMeters, boolean imperial) {
        String text = !ready ? getContext().getString(R.string.map_quick_waiting)
                : accuracyMeters < 0 ? getContext().getString(R.string.map_quick_here)
                : getContext().getString(R.string.map_quick_here_accuracy, MapUi.distance(accuracyMeters, imperial));
        if (!text.contentEquals(position.getText())) position.setText(text);
        position.setTextColor(ready ? Palette.MUTED : Palette.AMBER);
    }

    private LinearLayout tile(SavedPoint look, String label, MapMarkerImages images) {
        LinearLayout tile = new LinearLayout(getContext());
        tile.setOrientation(VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(dp(104));
        tile.setPadding(dp(8), dp(12), dp(8), dp(8));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Palette.SURFACE);
        shape.setCornerRadius(dp(14));
        shape.setStroke(dp(1), Palette.LINE);
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.RIPPLE), shape, null));
        ImageView marker = new ImageView(getContext());
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(look.color == 0 ? MapTilerMapView.colorFor(look.type) : look.color);
        marker.setBackground(circle);
        marker.setImageBitmap(images.get(look));
        marker.setPadding(dp(8), dp(8), dp(8), dp(8));
        marker.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(marker, new LayoutParams(dp(48), dp(48)));
        TextView name = MapUi.text(getContext(), label, 17, true);
        name.setGravity(Gravity.CENTER);
        tile.addView(name);
        tile.setContentDescription(getContext().getString(R.string.map_quick_save, label));
        tile.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(android.view.View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        tile.setOnClickListener(v -> {
            if (android.os.SystemClock.uptimeMillis() - openedAt >= OPENING_MS) actions.save(look.type);
        });
        return tile;
    }

    private int dp(int value) { return MapUi.dp(getContext(), value); }
}
