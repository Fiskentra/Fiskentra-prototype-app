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

/** Marker colours as circles. The first one, with the icon in it, is the colour of the point type. */
@SuppressLint("ViewConstructor")
final class ColorSwatches extends LinearLayout {
    private static final int COLUMNS = 6;
    /** 0 is the colour of the type; the others are stored with the point, so a value must not change later. */
    private static final int[] COLORS = {
            0, 0xffffc455, 0xffffe94a, 0xffff9f1c, 0xffff6b35, 0xfff67267,
            0xffd62839, 0xffff9ecb, 0xffc59bff, 0xff7b4dff, 0xff2f6bff, 0xff68c4ff,
            0xff19c9c0, 0xff53d689, 0xff1f8a4c, 0xffa7e34b, 0xff9a6236, 0xffffffff,
            0xffe8d3a2, 0xff8a8f2a, 0xff1d3a7a, 0xff9aa39a, 0xff4a4f4a, 0xff000000};

    private final Swatch[] swatches = new Swatch[COLORS.length];
    private int selected, typeColor;
    private Bitmap typeIcon;

    ColorSwatches(Context context, IntConsumer changed) {
        super(context);
        setOrientation(VERTICAL);
        String[] names = getResources().getStringArray(R.array.map_point_colors);
        LinearLayout row = null;
        int cells = (COLORS.length + COLUMNS - 1) / COLUMNS * COLUMNS;
        for (int i = 0; i < cells; i++) {
            if (i % COLUMNS == 0) {
                row = new LinearLayout(context);
                addView(row, new LayoutParams(-1, MapUi.dp(context, 44)));
            }
            View cell;
            if (i < COLORS.length) {
                int color = COLORS[i];
                cell = swatches[i] = new Swatch(context, color);
                cell.setContentDescription(names[i]);
                cell.setOnClickListener(v -> { select(color); changed.accept(color); });
            } else cell = new View(context);
            row.addView(cell, new LayoutParams(0, -1, 1));
        }
    }

    int selected() { return selected; }

    /** A colour that is not offered here stays selected until another one is tapped. */
    void select(int color) {
        selected = color;
        for (Swatch swatch : swatches) swatch.invalidate();
    }

    void type(int color, Bitmap icon) {
        typeColor = color;
        typeIcon = icon;
        swatches[0].invalidate();
    }

    private final class Swatch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF box = new RectF();
        private final int color;

        Swatch(Context context, int color) {
            super(context);
            this.color = color;
            setFocusable(true);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float density = getResources().getDisplayMetrics().density, x = getWidth() / 2f, y = getHeight() / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color == 0 ? typeColor : color);
            canvas.drawCircle(x, y, 14 * density, paint);
            if (color == 0 && typeIcon != null && !typeIcon.isRecycled()) {
                box.set(x - 9 * density, y - 9 * density, x + 9 * density, y + 9 * density);
                canvas.drawBitmap(typeIcon, null, box, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            boolean chosen = color == selected;
            // A thin edge keeps the dark colours visible on the dark form.
            paint.setColor(chosen ? Palette.ACCENT : Palette.LINE);
            paint.setStrokeWidth((chosen ? 3 : 1) * density);
            canvas.drawCircle(x, y, (chosen ? 18.5f : 14) * density, paint);
        }

        @Override public CharSequence getAccessibilityClassName() { return RadioButton.class.getName(); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);
            info.setChecked(color == selected);
        }
    }
}
