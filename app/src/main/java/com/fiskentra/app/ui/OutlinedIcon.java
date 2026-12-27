package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;

/** A line icon with a dark outline: readable straight on the map without a background. */
@SuppressLint("ViewConstructor")
final class OutlinedIcon extends View {
    private final Drawable icon;
    private int color = Palette.INK;

    OutlinedIcon(Context context, int resource) {
        super(context);
        icon = context.getDrawable(resource).mutate();
    }

    void setColor(int value) {
        if (value == color) return;
        color = value;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float outline = 1.2f * getResources().getDisplayMetrics().density;
        int inset = (int) Math.ceil(outline);
        icon.setBounds(inset, inset, getWidth() - inset, getHeight() - inset);
        icon.setTint(Palette.OUTLINE | 0xff000000);
        for (int step = 0; step < 8; step++) {
            double angle = step * Math.PI / 4;
            canvas.save();
            canvas.translate((float) Math.cos(angle) * outline, (float) Math.sin(angle) * outline);
            icon.draw(canvas);
            canvas.restore();
        }
        icon.setTint(color);
        icon.draw(canvas);
    }
}
