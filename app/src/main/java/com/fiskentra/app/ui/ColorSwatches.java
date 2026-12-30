package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.RadioButton;

import com.fiskentra.app.R;

import java.util.function.IntConsumer;

/** Marker colour: twelve circles in two rows. The first one is the colour of the point type and shows its icon. */
@SuppressLint("ViewConstructor")
final class ColorSwatches extends LinearLayout {
    /** 0 is the colour of the type. The names are in map_point_color_names, in the same order. */
    private static final int[] COLORS = {0, 0xffff3b30, 0xffff9500, 0xffffe600, 0xff34c759, 0xff2fd6c4,
            0xff2f7bff, 0xffa56aff, 0xffff5fa8, 0xffffffff, 0xff1c1c1e, 0xff9c6b45};
    private static final int COLUMNS = 6;

    private final IntConsumer changed;
    private final Swatch[] swatches = new Swatch[COLORS.length];
    private int selected, typeColor;
    private Bitmap typeIcon;

    ColorSwatches(Context context, IntConsumer changed) {
        super(context);
        this.changed = changed;
        setOrientation(VERTICAL);
        String[] names = getResources().getStringArray(R.array.map_point_color_names);
        LinearLayout row = null;
        for (int i = 0; i < COLORS.length; i++) {
            if (i % COLUMNS == 0) addView(row = new LinearLayout(context), new LayoutParams(-1, Math.round(dp(48))));
            row.addView(swatches[i] = new Swatch(context, COLORS[i], names[i]), new LayoutParams(0, -1, 1));
        }
    }

    int selected() { return selected; }

    void select(int color) {
        selected = color;
        boolean offered = false;
        for (int known : COLORS) offered |= known == color;
        // A colour chosen in an earlier version takes the last place and stays as it is.
        if (!offered) {
            Swatch last = swatches[COLORS.length - 1];
            last.color = color;
            last.setContentDescription(getContext().getString(R.string.map_point_color_own));
        }
        for (Swatch swatch : swatches) swatch.invalidate();
    }

    void type(int color, Bitmap icon) {
        typeColor = color;
        typeIcon = icon;
        swatches[0].invalidate();
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }

    private final class Swatch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF box = new RectF();
        private int color;

        Swatch(Context context, int color, String name) {
            super(context);
            this.color = color;
            setFocusable(true);
            setContentDescription(name);
            setOnClickListener(v -> { select(this.color); changed.accept(selected); });
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float x = getWidth() / 2f, y = getHeight() / 2f;
            boolean chosen = selected == color;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color == 0 ? typeColor : color);
            canvas.drawCircle(x, y, dp(16), paint);
            if (color == 0 && typeIcon != null && !typeIcon.isRecycled()) {
                box.set(x - dp(10), y - dp(10), x + dp(10), y + dp(10));
                canvas.drawBitmap(typeIcon, null, box, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(chosen ? Palette.ACCENT : Palette.LINE);
            paint.setStrokeWidth(dp(chosen ? 3 : 1));
            canvas.drawCircle(x, y, dp(chosen ? 20 : 16), paint);
        }

        @Override public CharSequence getAccessibilityClassName() { return RadioButton.class.getName(); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);
            info.setChecked(selected == color);
        }
    }
}
