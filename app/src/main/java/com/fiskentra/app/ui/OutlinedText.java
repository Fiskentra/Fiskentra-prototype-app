package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.*;
import android.text.Layout;
import android.text.TextPaint;
import android.widget.TextView;

/** Light text with a dark outline: readable straight on the map, on satellite and light maps alike. */
@SuppressLint("AppCompatCustomView")
final class OutlinedText extends TextView {
    OutlinedText(Context context) { super(context); }

    @Override protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (layout != null) {
            TextPaint paint = getPaint();
            canvas.save();
            canvas.translate(getTotalPaddingLeft(), getTotalPaddingTop());
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(4 * getResources().getDisplayMetrics().density);
            paint.setColor(0xdd101210);
            layout.draw(canvas);
            paint.setStyle(Paint.Style.FILL);
            canvas.restore();
        }
        super.onDraw(canvas);
    }
}
