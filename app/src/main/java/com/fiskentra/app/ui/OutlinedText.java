package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.*;
import android.text.Layout;
import android.text.TextPaint;
import android.widget.TextView;

/** Light text with a dark outline: readable straight on the map, on satellite and light maps alike. */
@SuppressLint({"AppCompatCustomView", "ViewConstructor"})
final class OutlinedText extends TextView {
    private final float outline;

    /** @param outlineDp full width of the outline stroke; half of it shows around the letters. */
    OutlinedText(Context context, float outlineDp) {
        super(context);
        outline = outlineDp * getResources().getDisplayMetrics().density;
    }

    @Override protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (layout != null) {
            TextPaint paint = getPaint();
            canvas.save();
            canvas.translate(getTotalPaddingLeft(), getTotalPaddingTop());
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(outline);
            paint.setColor(Palette.OUTLINE);
            layout.draw(canvas);
            paint.setStyle(Paint.Style.FILL);
            canvas.restore();
        }
        super.onDraw(canvas);
    }
}
