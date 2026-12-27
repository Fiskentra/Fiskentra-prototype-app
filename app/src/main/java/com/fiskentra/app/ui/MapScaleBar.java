package com.fiskentra.app.ui;

import android.content.Context;
import android.graphics.*;
import android.util.TypedValue;
import android.view.View;

import com.fiskentra.app.R;
import com.fiskentra.app.model.MapScalePolicy;

/** The length of the line on the ground; it follows the zoom of the map. */
final class MapScaleBar extends View {
    static final int MAX_WIDTH_DP = 176;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private MapScalePolicy.Scale scale;

    MapScaleBar(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics()));
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void show(double latitude, double zoom, boolean imperial) {
        MapScalePolicy.Scale next = MapScalePolicy.scale(latitude, zoom, MAX_WIDTH_DP, imperial);
        if (next != null && (scale == null || !next.label.equals(scale.label))) {
            setContentDescription(getContext().getString(R.string.map_scale, next.label));
        }
        scale = next;
        invalidate();
    }

    @Override protected void onMeasure(int width, int height) {
        setMeasuredDimension(Math.round((MAX_WIDTH_DP + 6) * density), Math.round(paint.getTextSize() + 14 * density));
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (scale == null) return;
        float right = getWidth() - 3 * density, left = right - (float) scale.widthDp * density;
        float bottom = getHeight() - 3 * density, tick = bottom - 6 * density;
        for (int pass = 0; pass < 2; pass++) {
            boolean outline = pass == 0;
            paint.setColor(outline ? Palette.OUTLINE : Palette.INK);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((outline ? 5 : 2) * density);
            c.drawLine(left, bottom, right, bottom, paint);
            c.drawLine(left, tick, left, bottom, paint);
            c.drawLine(right, tick, right, bottom, paint);
            paint.setStrokeWidth(3 * density);
            if (!outline) paint.setStyle(Paint.Style.FILL);
            c.drawText(scale.label, right - 5 * density, tick, paint);
        }
    }
}
