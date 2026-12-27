package com.fiskentra.app.ui;

import android.content.Context;
import android.graphics.*;
import android.util.TypedValue;
import android.view.View;

import com.fiskentra.app.R;
import com.fiskentra.app.model.MapScalePolicy;

/** A ruler over the whole width of the map; its marks stand at round distances and follow the zoom. */
final class MapScaleBar extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private MapScalePolicy.Ruler ruler;

    MapScaleBar(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics()));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void show(double latitude, double zoom, boolean imperial) {
        // Room for a label such as "1.5 km" and a gap, also with large text.
        double label = (paint.measureText("1.5 km") / density) + 24;
        MapScalePolicy.Ruler next = MapScalePolicy.ruler(latitude, zoom, label, imperial);
        if (next != null && (ruler == null || !next.label(1).equals(ruler.label(1)))) {
            setContentDescription(getContext().getString(R.string.map_scale, next.label(1)));
        }
        ruler = next;
        invalidate();
    }

    @Override protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width), Math.round(paint.getTextSize() + 14 * density));
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (ruler == null) return;
        float left = 3 * density, right = getWidth() - left, step = (float) ruler.stepDp * density;
        float bottom = getHeight() - 3 * density, tick = bottom - 6 * density;
        for (int pass = 0; pass < 2; pass++) {
            boolean outline = pass == 0;
            paint.setColor(outline ? Palette.OUTLINE : Palette.INK);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((outline ? 5 : 2) * density);
            c.drawLine(left, bottom, right, bottom, paint);
            for (int i = 0; left + i * step <= right; i++) c.drawLine(left + i * step, tick, left + i * step, bottom, paint);
            paint.setStrokeWidth(3 * density);
            if (!outline) paint.setStyle(Paint.Style.FILL);
            for (int i = 0; left + i * step <= right; i++) {
                String label = ruler.label(i);
                float half = paint.measureText(label) / 2 + 2 * density;
                c.drawText(label, Math.max(half, Math.min(getWidth() - half, left + i * step)), tick - 3 * density, paint);
            }
        }
    }
}
