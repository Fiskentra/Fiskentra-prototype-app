package com.fiskentra.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.Button;

/** A line icon with a dark outline: readable straight on the map without a background. */
@SuppressLint("ViewConstructor")
final class OutlinedIcon extends View {
    private Drawable icon;
    private int resource;
    private int color = Palette.INK, disc;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    OutlinedIcon(Context context, int resource) {
        super(context);
        setIcon(resource);
    }

    /** A map button without a background. */
    static OutlinedIcon button(Context context, int resource, String label, Runnable action) {
        OutlinedIcon button = new OutlinedIcon(context, resource);
        int padding = MapUi.dp(context, 9);
        button.setPadding(padding, padding, padding, padding);
        button.setColor(Palette.ACCENT);
        button.setContentDescription(label);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.RIPPLE), null, null));
        button.setFocusable(true);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    void setIcon(int value) {
        if (value == resource) return;
        resource = value;
        icon = getContext().getDrawable(value).mutate();
        invalidate();
    }

    @Override public CharSequence getAccessibilityClassName() {
        return isClickable() ? Button.class.getName() : super.getAccessibilityClassName();
    }

    void setColor(int value) {
        if (value == color) return;
        color = value;
        invalidate();
    }

    /** A round background; the icon on it needs no outline and is drawn bolder instead. */
    void setDisc(int value) {
        disc = value;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float outline = 1.2f * getResources().getDisplayMetrics().density;
        if (disc != 0) {
            float x = getWidth() / 2f, y = getHeight() / 2f, radius = Math.min(x, y) - outline;
            paint.setColor(Palette.OUTLINE | 0xff000000);
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(disc);
            canvas.drawCircle(x, y, radius - outline, paint);
        }
        int inset = (int) Math.ceil(outline);
        icon.setBounds(getPaddingLeft() + inset, getPaddingTop() + inset,
                getWidth() - getPaddingRight() - inset, getHeight() - getPaddingBottom() - inset);
        icon.setTint(disc != 0 ? color : Palette.OUTLINE | 0xff000000);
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
