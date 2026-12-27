package com.fiskentra.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fiskentra.app.R;

/** Boat guidance over the whole width at the bottom of the map; a tap opens its actions. */
final class BoatNavigationHud {
    interface Actions {
        void destination();
        void options();
        void stop();
    }

    final LinearLayout turnPanel;
    private final Context context;
    private final TextView statusTitle, statusDetail;
    private boolean compact;
    private String secondaryStatus = "";
    private static final int INK = Palette.INK, ACCENT = Palette.ACCENT;
    /** The panel colour, clear enough to see the map and dark enough for white text on a bright map. */
    private static final int BACKGROUND = 0xa6000000 | Palette.PANEL & 0xffffff;

    BoatNavigationHud(Context context, Actions actions) {
        this.context = context;

        turnPanel = panel();
        turnPanel.addView(icon(R.drawable.ic_navigation, ACCENT), iconSpace(34, 14));
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setGravity(Gravity.CENTER_VERTICAL);
        statusTitle = text(23, true, INK);
        statusDetail = text(16, false, INK);
        statusTitle.setMaxLines(2);
        statusDetail.setMaxLines(2);
        copy.addView(statusTitle, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams detail = new LinearLayout.LayoutParams(-1, -2);
        detail.topMargin = dp(4);
        copy.addView(statusDetail, detail);
        turnPanel.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        turnPanel.setOnClickListener(v -> actions.options());

        status("Boat guidance");
    }

    void status(String message) {
        String value = message == null ? "" : message.trim();
        String[] lines = value.split("\\r?\\n", 2);
        setText(statusTitle, lines[0].isEmpty() ? "Boat guidance" : lines[0]);
        secondaryStatus = lines.length > 1 ? lines[1].replace('\n', ' ').trim() : "";
        setText(statusDetail, secondaryStatus);
        statusDetail.setVisibility(compact || secondaryStatus.isEmpty() ? View.GONE : View.VISIBLE);
        turnPanel.setContentDescription(value.isEmpty() ? "Boat guidance options" : value + ". Guidance options");
    }

    void compact(boolean value) {
        compact = value;
        statusDetail.setVisibility(value || secondaryStatus.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setMinimumHeight(dp(76));
        panel.setPadding(dp(18), dp(12), dp(18), dp(12));
        panel.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.RIPPLE), new ColorDrawable(BACKGROUND), null));
        panel.setFocusable(true);
        panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return panel;
    }

    private LinearLayout.LayoutParams iconSpace(int size, int after) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(size), dp(size));
        params.setMarginEnd(dp(after));
        return params;
    }

    private ImageView icon(int drawable, int color) {
        ImageView image = new ImageView(context);
        image.setImageResource(drawable);
        image.setColorFilter(color);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private TextView text(int size, boolean bold, int color) {
        TextView text = new TextView(context);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        text.setIncludeFontPadding(false);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return text;
    }

    private void setText(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
